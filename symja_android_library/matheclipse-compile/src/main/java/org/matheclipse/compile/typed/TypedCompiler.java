package org.matheclipse.compile.typed;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import org.hipparchus.complex.Complex;
import org.matheclipse.compile.CompiledFunctionArg;
import org.matheclipse.compile.RuntimeOptions;
import org.matheclipse.compile.SymbolicFormWriter;
import org.matheclipse.compile.expression.CompiledFunctionExpr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Compiles an expression to Java code which works on machine numbers and packed arrays only.
 *
 * <p>
 * The type of every subexpression - a truth value, an integer, a real or a complex number, or an
 * array of them with a fixed number of dimensions - is known when its code is written. Loops, pure
 * functions, <code>Table</code>, <code>Map</code>, <code>Fold</code>, ... are expanded in place, so
 * that the whole expression becomes one Java method without a call of the evaluator, unless the
 * expression asks for one: a statement like <code>Print(x)</code>, whose value isn't used, and a
 * function whose result type is known, but which has no code of its own, are evaluated with the
 * values the variables have.
 *
 * <p>
 * An expression with a subexpression which has no type is not compiled here at all:
 * {@link #compile(CompiledFunctionArg[], IExpr, RuntimeOptions, String, String)} returns
 * <code>null</code> and the caller uses {@link org.matheclipse.compile.CompileFactory}, which
 * evaluates such parts symbolically.
 *
 * <p>
 * The type of a local variable is the widest one of the values which are assigned to it. It is
 * found by compiling repeatedly: a pass which assigns a value to a variable of a narrower type
 * widens the variable and is followed by another one. As a type is only ever widened, this ends.
 */
public final class TypedCompiler {

  /** Compiles the calls of one function. */
  @FunctionalInterface
  interface Handler {
    /**
     * @param ast the call
     * @param discard <code>true</code> if the value isn't used, so that the result may be
     *        {@link Operand#VOID}
     */
    Operand compile(TypedCompiler compiler, IAST ast, boolean discard);
  }

  /** The number of passes after which a function is given up. */
  private static final int MAX_PASSES = 64;

  /** A constant list with more elements is written as text, since Java code is limited in size. */
  private static final int MAX_ARRAY_LITERAL = 500;

  private static final Map<ISymbol, Handler> HANDLERS = new IdentityHashMap<>();

  /** The handlers of the functions which are not in the <code>System`</code> context. */
  private static final Map<String, Handler> CONTEXT_HANDLERS = new HashMap<>();

  private static final Set<String> CONTEXT_NAMES = new TreeSet<>();

  static {
    ControlFlow.register();
    ScalarFunctions.register();
    ListFunctions.register();
    FunctionalFunctions.register();
  }

  static void register(IBuiltInSymbol symbol, Handler handler) {
    HANDLERS.put(symbol, handler);
  }

  /** Register a function by its complete name, like <code>Compile`GetElement</code>. */
  static void register(String name, Handler handler) {
    CONTEXT_NAMES.add(name);
    // the parser reads a name in lower case if the syntax ignores the case
    CONTEXT_HANDLERS.put(name.toLowerCase(Locale.ENGLISH), handler);
  }

  /** The names of the functions which are compiled to typed code, sorted. */
  public static List<String> functionNames() {
    Set<String> names = new TreeSet<>(CONTEXT_NAMES);
    for (ISymbol symbol : HANDLERS.keySet()) {
      names.add(symbol.toString());
    }
    return new ArrayList<>(names);
  }

  /** A local variable of the generated method. */
  static final class Variable {
    final String name;
    /** The number of the variable, which is the same in every pass. */
    private final int id;
    /** The type, or <code>null</code> as long as nothing was assigned. */
    CompiledType type;
    /** A variable without an initial value; a second Java variable tells if it has one. */
    private final boolean checked;

    private Variable(String name, int id, CompiledType type, boolean checked) {
      this.name = name;
      this.id = id;
      this.type = type;
      this.checked = checked;
    }

    String flag() {
      return name + "_set";
    }
  }

  /** What a symbol stands for: a variable, or a value which doesn't change. */
  private record Binding(Variable variable, Operand value) {
  }

  /** The code of an expression which is compiled apart from the current code. */
  record Block(String text, Operand result) {
  }

  /** Where <code>Throw</code> or <code>Return</code> continue. */
  static final class Exit {
    final String label;
    /** The variable which takes the value, or <code>null</code> if it isn't used. */
    final Variable result;
    /** Whether the code is left without a value somewhere. */
    boolean isVoid = false;

    Exit(String label, Variable result) {
      this.label = label;
      this.result = result;
    }
  }

  /** The labels of a compound expression, see {@link ControlFlow}. */
  record Labels(String label, String state, Map<IExpr, Integer> positions) {
  }

  /** A loop which <code>Break</code> and <code>Continue</code> refer to. */
  record Loop(String breakStatement, String continueStatement) {
  }

  private final CompiledFunctionArg[] args;
  private final IExpr body;
  private final RuntimeOptions options;
  /** Whether the value of a symbol may be compiled into the code if it is a compiled function. */
  private final boolean isInlining;

  /** The types of the variables found so far, by number. */
  private final Map<Integer, CompiledType> variableTypes = new HashMap<>();

  // --- the state of a pass ---

  private boolean widened;
  private boolean unknownType;
  private int variableCounter;
  private int nameCounter;
  private int level;
  private StringBuilder out;
  private List<String> constantFields;
  private Map<IExpr, Operand> constants;
  private Deque<Map<ISymbol, Binding>> scopes;

  /** The compiled functions whose bodies are being compiled into this one. */
  private final Deque<CompiledFunctionExpr> applied = new ArrayDeque<>();
  /** The variables which have a value for sure, for every enclosing block. */
  private Deque<Set<Variable>> assigned;
  Deque<Loop> loops;
  Deque<Exit> catches;
  Deque<Labels> labels;
  /** Where <code>Return</code> continues, or <code>null</code> inside of a pure function. */
  Exit returnExit;

  private TypedCompiler(CompiledFunctionArg[] args, IExpr body, RuntimeOptions options,
      boolean isInlining) {
    this.args = args;
    this.body = body;
    this.options = options;
    this.isInlining = isInlining;
  }

  /**
   * The Java source of a class which computes <code>body</code>.
   *
   * @param args the arguments of the compiled function
   * @param body the expression
   * @param options the options of the compiled function
   * @param isInlining whether a call of another compiled function by its name is replaced by the
   *        body it has now
   * @param packageName the package of the class
   * @param className the name of the class, which extends
   *        {@link org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator}
   * @return <code>null</code> if a part of the expression has no typed code
   */
  public static String compile(CompiledFunctionArg[] args, IExpr body, RuntimeOptions options,
      boolean isInlining, String packageName, String className) {
    try {
      return new TypedCompiler(args, body, options, isInlining).compile(packageName, className);
    } catch (NotCompilableException ncex) {
      return null;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  static NotCompilableException notCompilable(Object what) {
    return new NotCompilableException(String.valueOf(what));
  }

  private String compile(String packageName, String className) {
    for (int pass = 0; pass < MAX_PASSES; pass++) {
      String method = null;
      try {
        method = compilePass();
      } catch (NotCompilableException ncex) {
        if (!widened) {
          throw ncex;
        }
      }
      if (!widened) {
        if (unknownType) {
          break;
        }
        return toSource(packageName, className, method);
      }
    }
    throw notCompilable(body);
  }

  private String toSource(String packageName, String className, String method) {
    StringBuilder source = new StringBuilder();
    source.append("// Compile with Janino compiler\n// Typed code without symbolic evaluation\n");
    source.append("package ").append(packageName).append(";\n\n");
    for (String name : new String[] {"org.hipparchus.complex.Complex",
        "org.hipparchus.util.FastMath", "org.matheclipse.compile.runtime.Bag",
        "org.matheclipse.compile.runtime.CompiledMath",
        "org.matheclipse.compile.runtime.ComplexTensor",
        "org.matheclipse.compile.runtime.IntegerTensor",
        "org.matheclipse.compile.runtime.PartSpec", "org.matheclipse.compile.runtime.RealTensor",
        "org.matheclipse.compile.runtime.Tensor", "org.matheclipse.compile.runtime.Tensors",
        "org.matheclipse.core.eval.EvalEngine",
        "org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator",
        "org.matheclipse.core.expression.CMath", "org.matheclipse.core.expression.DMath",
        "org.matheclipse.core.expression.F", "org.matheclipse.core.expression.S",
        "org.matheclipse.core.interfaces.IAST", "org.matheclipse.core.interfaces.IExpr"}) {
      source.append("import ").append(name).append(";\n");
    }
    source.append("\npublic class ").append(className)
        .append(" extends AbstractFunctionEvaluator {\n");
    for (String field : constantFields) {
      source.append("  ").append(field).append("\n");
    }
    source.append("\n  @Override\n")
        .append("  public IExpr evaluate(final IAST ast, final EvalEngine engine) {\n")
        .append("    if (ast.argSize() != ").append(args.length).append(") {\n")
        .append("      return print(ast, ").append(args.length).append(", engine);\n    }\n")
        .append("    int ticks = 0;\n").append(method).append("  }\n}\n");
    return source.toString();
  }

  private String compilePass() {
    widened = false;
    unknownType = false;
    variableCounter = 0;
    nameCounter = 0;
    level = 2;
    out = new StringBuilder();
    constantFields = new ArrayList<>();
    constants = new HashMap<>();
    scopes = new ArrayDeque<>();
    assigned = new ArrayDeque<>();
    loops = new ArrayDeque<>();
    catches = new ArrayDeque<>();
    labels = new ArrayDeque<>();

    openScope();
    assigned.push(new HashSet<>());
    for (int i = 0; i < args.length; i++) {
      if (!args[i].argument().isSymbol()) {
        throw notCompilable(args[i].argument());
      }
      declareArgument(args[i], i + 1);
    }

    returnExit = new Exit(name("body"), newVariable("result", null, true));
    Block block = capture(() -> value(body, false, returnExit));
    CompiledType type = returnExit.result.type;
    if (type != null) {
      emitDeclaration(returnExit.result);
    }
    emit(returnExit.label + ": {");
    out.append(block.text());
    emit("}");
    if (type == null) {
      emit("return F.Null;");
    } else {
      if (returnExit.isVoid) {
        emit("if (!" + returnExit.result.flag() + ") {");
        emit("return F.Null;");
        emit("}");
      }
      emit("return " + toExpression(checkedResult(returnExit.result)) + ";");
    }
    return out.toString();
  }

  /** The value of a variable, tested for being a machine number. */
  private Operand checkedResult(Variable result) {
    CompiledType type = result.type;
    if (type.kind() == CompiledType.Kind.BAG) {
      throw notCompilable(body);
    }
    String code = result.name;
    if (type.element() == ElementType.REAL || type.element() == ElementType.COMPLEX) {
      code = type.rank() == 0 ? "CompiledMath.finite(" + code + ")" : code + ".finite()";
    }
    return Operand.of(type, code);
  }

  private void declareArgument(CompiledFunctionArg arg, int position) {
    ElementType element;
    IExpr argType = arg.type();
    if (argType == S.Real) {
      element = ElementType.REAL;
    } else if (argType == S.Integer) {
      element = ElementType.INTEGER;
    } else if (argType == S.Complex) {
      element = ElementType.COMPLEX;
    } else if (argType == S.Booleans && arg.depth() == 0) {
      element = ElementType.BOOLEAN;
    } else {
      throw notCompilable(argType);
    }
    CompiledType type = CompiledType.tensor(element, arg.depth());
    String value = "ast.get(" + position + ")";
    String code;
    if (arg.depth() > 0) {
      code = "Tensors." + element.name().toLowerCase(Locale.ENGLISH) + "Tensor(" + value
          + ", " + arg.depth() + ", engine)";
    } else {
      code = switch (element) {
        case BOOLEAN -> "engine.evalBoolean(" + value + ")";
        case INTEGER -> "CompiledMath.integerArgument(" + value + ", engine)";
        case REAL -> "engine.evalDouble(" + value + ")";
        case COMPLEX -> "engine.evalComplex(" + value + ")";
      };
    }
    declare((ISymbol) arg.argument(), Operand.of(type, code));
  }

  // --- writing code ---

  boolean isOverflowChecked() {
    return options.isCatchMachineIntegerOverflow();
  }

  boolean isCompareWithTolerance() {
    return options.isCompareWithTolerance();
  }

  void emit(String line) {
    if (line.startsWith("}")) {
      level--;
    }
    for (int i = 0; i < level; i++) {
      out.append("  ");
    }
    out.append(line).append('\n');
    if (line.endsWith("{")) {
      level++;
    }
  }

  /** Append code which {@link #capture(Supplier)} returned. */
  void emitBlock(String text) {
    out.append(text);
  }

  /** A Java name which wasn't used before. */
  String name(String prefix) {
    return prefix + "_" + (++nameCounter);
  }

  /** Compile something apart from the current code, one level deeper. */
  Block capture(Supplier<Operand> supplier) {
    StringBuilder saved = out;
    out = new StringBuilder();
    level++;
    assigned.push(new HashSet<>());
    try {
      Operand result = supplier.get();
      return new Block(out.toString(), result);
    } finally {
      assigned.pop();
      level--;
      out = saved;
    }
  }

  /** The value in a Java variable of its own. */
  Operand temporary(Operand operand) {
    String name = name("t");
    emit(operand.type().javaType() + " " + name + " = " + operand.code() + ";");
    return new Operand(operand.type(), name, operand.fresh());
  }

  /** The value as source which can be repeated without computing it again. */
  Operand atom(Operand operand) {
    return operand.isSimple() ? operand : temporary(operand);
  }

  /** The value in a Java variable of its own, unless it is written as a number. */
  Operand temporaryUnlessLiteral(Operand operand) {
    return operand.isSimple() && !Character.isLetter(operand.code().charAt(0)) ? operand
        : temporary(operand);
  }

  /** The value as it is now, even if a variable it was read from is changed. */
  Operand snapshot(Operand operand) {
    if (operand.type().isTensor() && !operand.fresh()) {
      return temporary(Operand.of(operand.type(), operand.code() + ".copy()"));
    }
    return operand.type().isValue() ? temporary(operand) : operand;
  }

  /** Test the time limit from time to time; to be called once in every loop. */
  void emitTick() {
    emit("if ((++ticks & 63) == 0) {");
    emit("engine.checkTimeLimit();");
    emit("}");
  }

  /** Leave the current code. Java rejects statements behind an unconditional jump. */
  Operand emitJump(String statement) {
    emit("if (true) {");
    emit(statement);
    emit("}");
    return Operand.NEVER;
  }

  // --- types ---

  /** The source of the value converted to a wider type. */
  Operand convert(Operand operand, CompiledType type) {
    CompiledType from = operand.type();
    if (from.equals(type)) {
      return operand;
    }
    String code = operand.code();
    if (from.kind() == CompiledType.Kind.EMPTY && type.isTensor()) {
      return Operand.of(type,
          "new " + type.javaType() + "(new int[" + type.rank() + "])");
    }
    if (from.kind() == CompiledType.Kind.BAG && from.element() == null
        && type.kind() == CompiledType.Kind.BAG) {
      if (!code.equals("null")) {
        // both variables stand for the same bag, but only one of them has a type
        throw notCompilable("a second name for a bag");
      }
      return Operand.of(type, "new Bag(new " + type.element().tensorClass + "(0))");
    }
    if (!from.isValue() || !type.isValue() || from.rank() != type.rank()
        || !type.element().equals(ElementType.widen(from.element(), type.element()))) {
      throw notCompilable("conversion of " + from + " to " + type);
    }
    if (from.rank() > 0) {
      return Operand.of(type,
          code + (type.element() == ElementType.REAL ? ".toReal()" : ".toComplex()"));
    }
    if (from.element() == ElementType.INTEGER) {
      code = code.matches("\\(?-?[0-9]+L\\)?") ? code.replace("L", ".0")
          : "((double) " + code + ")";
    }
    if (type.element() == ElementType.COMPLEX) {
      code = "CompiledMath.complex(" + code + ")";
    }
    return Operand.of(type, code);
  }

  Operand convert(Operand operand, ElementType element) {
    return operand.element() == element ? operand
        : convert(operand, operand.type().withElement(element));
  }

  /** The common type of some values. */
  CompiledType unify(List<Operand> operands) {
    CompiledType type = null;
    for (Operand operand : operands) {
      CompiledType merged = CompiledType.unify(type, operand.type());
      if (merged == null) {
        throw notCompilable("no common type");
      }
      type = merged;
    }
    return type;
  }

  /** The widest element type of some numbers and arrays, whose ranks may differ. */
  ElementType widest(List<Operand> operands) {
    ElementType element = ElementType.INTEGER;
    for (Operand operand : operands) {
      requireNumeric(operand);
      element = ElementType.widen(element, operand.element());
    }
    return element;
  }

  Operand requireNumeric(Operand operand) {
    if (!operand.type().isValue() || !operand.element().isNumber()) {
      throw notCompilable("a number is needed");
    }
    return operand;
  }

  // --- variables ---

  void openScope() {
    scopes.push(new HashMap<>());
  }

  void closeScope() {
    scopes.pop();
  }

  private Binding binding(ISymbol symbol) {
    for (Map<ISymbol, Binding> scope : scopes) {
      Binding binding = scope.get(symbol);
      if (binding != null) {
        return binding;
      }
    }
    return null;
  }

  boolean isBound(ISymbol symbol) {
    return binding(symbol) != null;
  }

  /** The variable a symbol stands for, which can be assigned. */
  Variable variable(IExpr symbol) {
    Binding binding = symbol.isSymbol() ? binding((ISymbol) symbol) : null;
    if (binding == null || binding.variable() == null) {
      throw notCompilable(symbol);
    }
    return binding.variable();
  }

  private Variable newVariable(String prefix, CompiledType type, boolean checked) {
    int id = variableCounter++;
    CompiledType known = CompiledType.unify(variableTypes.get(id), type);
    if (known == null && type != null) {
      throw notCompilable(prefix);
    }
    return new Variable(name(prefix), id, known, checked);
  }

  /** A variable without a declaration; its type is the one of the values assigned to it. */
  Variable newVariable(String prefix) {
    return newVariable(prefix, null, false);
  }

  private static String javaName(ISymbol symbol) {
    String name = symbol.getSymbolName().replaceAll("[^A-Za-z0-9]", "");
    return name.isEmpty() || Character.isDigit(name.charAt(0)) ? "v" + name : name;
  }

  /** Declare a variable for a symbol in the innermost scope. */
  Variable declare(ISymbol symbol, Operand initial) {
    Variable variable = declareVariable(javaName(symbol), initial);
    scopes.peek().put(symbol, new Binding(variable, null));
    return variable;
  }

  /** Declare a variable with an initial value. */
  Variable declareVariable(String prefix, Operand initial) {
    Variable variable = newVariable(prefix, initial.type(), false);
    Operand value = convert(initial, variable.type);
    emit(variable.type.javaType() + " " + variable.name + " = " + ownedCode(value) + ";");
    return variable;
  }

  /** Declare a variable without a value. */
  void declare(ISymbol symbol) {
    Variable variable = newVariable(javaName(symbol), null, true);
    if (variable.type != null) {
      emitDeclaration(variable);
    }
    scopes.peek().put(symbol, new Binding(variable, null));
  }

  /** Declare the Java variable of a variable whose type is known, without a value. */
  void emitDeclaration(Variable variable) {
    emit(variable.type.javaType() + " " + variable.name + " = " + variable.type.initialValue()
        + ";");
    if (variable.checked) {
      emit("boolean " + variable.flag() + " = false;");
    }
  }

  /** Let a symbol stand for a value in the innermost scope. */
  void bind(ISymbol symbol, Operand value) {
    scopes.peek().put(symbol, new Binding(null, value.shared()));
  }

  /** The source of a value which nothing else refers to. */
  private static String ownedCode(Operand value) {
    return value.type().isTensor() && !value.fresh() ? value.code() + ".copy()" : value.code();
  }

  /** Widen a variable so that it can take values of this type. */
  void widen(Variable variable, CompiledType type) {
    CompiledType merged = CompiledType.unify(variable.type, type);
    if (merged == null) {
      throw notCompilable(variable.name);
    }
    if (!merged.equals(variable.type)) {
      variableTypes.put(variable.id, merged);
      variable.type = merged;
      widened = true;
    }
  }

  /** Assign a value to a variable. */
  Operand assign(Variable variable, Operand value) {
    if (value.type().kind() == CompiledType.Kind.VOID) {
      throw notCompilable(variable.name);
    }
    if (value.type().kind() == CompiledType.Kind.NEVER) {
      return value;
    }
    widen(variable, value.type());
    emit(variable.name + " = " + ownedCode(convert(value, variable.type)) + ";");
    if (variable.checked) {
      emit(variable.flag() + " = true;");
      assigned.peek().add(variable);
    }
    return read(variable);
  }

  Operand read(Variable variable) {
    if (variable.type == null) {
      // nothing was assigned yet; a later assignment in a loop decides the type
      unknownType = true;
      return Operand.integer("0L");
    }
    if (variable.checked) {
      boolean hasValue = false;
      for (Set<Variable> set : assigned) {
        hasValue |= set.contains(variable);
      }
      if (!hasValue) {
        emit("if (!" + variable.flag() + ") {");
        emit("CompiledMath.noValue();");
        emit("}");
      }
    }
    return new Operand(variable.type, variable.name, false);
  }

  // --- expressions ---

  /** Compile an expression whose value is used. */
  Operand value(IExpr expr) {
    Operand result = compile(expr, false);
    CompiledType.Kind kind = result.type().kind();
    if (kind == CompiledType.Kind.VOID || kind == CompiledType.Kind.NEVER) {
      throw notCompilable(expr);
    }
    return result;
  }

  Operand number(IExpr expr) {
    Operand result = value(expr);
    if (!result.type().isNumber()) {
      throw notCompilable(expr);
    }
    return result;
  }

  Operand integer(IExpr expr) {
    Operand result = value(expr);
    if (!result.type().isInteger()) {
      throw notCompilable(expr);
    }
    return result;
  }

  Operand real(IExpr expr) {
    return convert(number(expr), CompiledType.REAL);
  }

  Operand bool(IExpr expr) {
    Operand result = value(expr);
    if (!result.type().isBoolean()) {
      throw notCompilable(expr);
    }
    return result;
  }

  /** An array, in a Java variable. */
  Operand tensor(IExpr expr) {
    return tensor(value(expr), expr);
  }

  /**
   * An array, in a Java variable.
   *
   * @param result the value of <code>expr</code>
   */
  Operand tensor(Operand result, IExpr expr) {
    if (result.type().kind() == CompiledType.Kind.EMPTY) {
      result = convert(result, CompiledType.tensor(ElementType.INTEGER, 1));
    }
    if (!result.type().isTensor()) {
      throw notCompilable(expr);
    }
    return atom(result);
  }

  /** The values of all arguments, which are computed from left to right. */
  List<Operand> values(IAST ast) {
    return values(ast, 1);
  }

  /** The values of the arguments beginning with <code>from</code>. */
  List<Operand> values(IAST ast, int from) {
    List<Operand> result = new ArrayList<>();
    for (int i = from; i < ast.size(); i++) {
      Operand operand = value(ast.get(i));
      for (int j = i + 1; j < ast.size(); j++) {
        if (hasSideEffects(ast.get(j))) {
          operand = snapshot(operand);
          break;
        }
      }
      result.add(operand);
    }
    return result;
  }

  /**
   * Compile an expression.
   *
   * @param discard <code>true</code> if the value isn't used
   */
  Operand compile(IExpr expr, boolean discard) {
    if (expr.isNumber()) {
      return literal((INumber) expr);
    }
    if (expr.isSymbol()) {
      return symbol((ISymbol) expr);
    }
    if (!expr.isAST()) {
      throw notCompilable(expr);
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head.isAST(S.Function)) {
      return apply(head, values(ast), discard);
    }
    Handler handler = head.isSymbol() ? handler((ISymbol) head) : null;
    if (handler == null) {
      return external(ast, discard);
    }
    if (!discard || hasSideEffects(ast)) {
      return handler.compile(this, ast, discard);
    }
    // a statement without typed code is evaluated; what was written for it is taken back
    StringBuilder savedOut = out;
    int length = out.length();
    int savedLevel = level;
    int variables = variableCounter;
    int scopeCount = scopes.size();
    int loopCount = loops.size();
    int catchCount = catches.size();
    int labelCount = labels.size();
    Exit savedExit = returnExit;
    try {
      return handler.compile(this, ast, true);
    } catch (NotCompilableException ncex) {
      out = savedOut;
      out.setLength(length);
      level = savedLevel;
      variableCounter = variables;
      returnExit = savedExit;
      truncate(scopes, scopeCount);
      truncate(loops, loopCount);
      truncate(catches, catchCount);
      truncate(labels, labelCount);
      return external(ast, true);
    }
  }

  private static void truncate(Deque<?> stack, int size) {
    while (stack.size() > size) {
      stack.pop();
    }
  }

  private static Handler handler(ISymbol symbol) {
    Handler handler = HANDLERS.get(symbol);
    if (handler == null) {
      String name = symbol.getContext().getContextName() + symbol.getSymbolName();
      handler = CONTEXT_HANDLERS.get(name.toLowerCase(Locale.ENGLISH));
    }
    return handler != null || !symbol.isBuiltInSymbol() ? handler
        : ScalarFunctions.numericFunction((IBuiltInSymbol) symbol);
  }

  /**
   * Compile two branches, one of which is evaluated.
   *
   * @param otherwise the second branch; <code>null</code> if it has no value
   */
  Operand conditional(Operand condition, Supplier<Operand> then, Supplier<Operand> otherwise,
      boolean discard) {
    Block first = capture(then);
    Block second = otherwise == null ? new Block("", Operand.VOID) : capture(otherwise);
    CompiledType type = null;
    boolean isVoid = discard;
    if (!discard) {
      CompiledType firstType = first.result().type();
      CompiledType secondType = second.result().type();
      if (firstType.kind() == CompiledType.Kind.VOID
          || secondType.kind() == CompiledType.Kind.VOID) {
        type = firstType.kind() == CompiledType.Kind.VOID ? secondType : firstType;
        if (type.kind() != CompiledType.Kind.VOID && type.kind() != CompiledType.Kind.NEVER) {
          throw notCompilable("a branch without a value");
        }
        isVoid = true;
      } else {
        type = CompiledType.unify(firstType, secondType);
        if (type == null) {
          throw notCompilable("branches of different types");
        }
        if (type.kind() == CompiledType.Kind.NEVER) {
          isVoid = true;
        }
      }
    }
    boolean fresh = first.result().fresh() && second.result().fresh();
    String name = null;
    if (!isVoid) {
      if (first.text().isEmpty() && second.text().isEmpty()
          && type.kind() == CompiledType.Kind.VALUE) {
        return new Operand(type, "(" + condition.code() + " ? "
            + convert(first.result(), type).code() + " : " + convert(second.result(), type).code()
            + ")", fresh);
      }
      name = name("if");
      emit(type.javaType() + " " + name + " = " + type.initialValue() + ";");
    } else if (first.text().isEmpty() && second.text().isEmpty()) {
      return Operand.VOID;
    }
    emit("if (" + condition.code() + ") {");
    emitBranch(first, name, type);
    if (!second.text().isEmpty() || name != null
        && second.result().type().kind() != CompiledType.Kind.NEVER) {
      emit("} else {");
      emitBranch(second, name, type);
    }
    emit("}");
    if (first.result().type().kind() == CompiledType.Kind.NEVER
        && second.result().type().kind() == CompiledType.Kind.NEVER) {
      return Operand.NEVER;
    }
    return name == null ? Operand.VOID : new Operand(type, name, fresh);
  }

  private void emitBranch(Block block, String name, CompiledType type) {
    emitBlock(block.text());
    if (name != null && block.result().type().kind() != CompiledType.Kind.NEVER) {
      emit(name + " = " + convert(block.result(), type).code() + ";");
    }
  }

  /**
   * Apply a function to the corresponding elements of numbers and arrays.
   *
   * @param function gets one number for every operand
   */
  Operand elementwise(List<Operand> operands, Function<List<Operand>, Operand> function) {
    Operand shape = null;
    for (Operand operand : operands) {
      if (operand.rank() > 0 && (shape == null || operand.rank() > shape.rank())) {
        shape = operand;
      }
    }
    if (shape == null) {
      return function.apply(operands);
    }
    List<Operand> atoms = new ArrayList<>();
    for (Operand operand : operands) {
      if (operand.rank() > 0 && operand.element() == ElementType.BOOLEAN) {
        throw notCompilable("a list of truth values");
      }
      atoms.add(atom(operand));
    }
    Operand dims = atoms.get(operands.indexOf(shape));
    String index = name("i");
    List<Operand> elements = new ArrayList<>();
    for (Operand atom : atoms) {
      if (atom.rank() == 0) {
        elements.add(atom);
        continue;
      }
      String position = index;
      if (!atom.code().equals(dims.code())) {
        String stride = "Tensors.stride(" + dims.code() + ".dims, " + atom.code() + ".dims)";
        if (atom.rank() == shape.rank()) {
          emit(stride + ";");
        } else {
          String name = name("stride");
          emit("int " + name + " = " + stride + ";");
          position = index + " / " + name;
        }
      }
      elements.add(Operand.of(CompiledType.scalar(atom.element()),
          atom.code() + ".data[" + position + "]"));
    }
    Block block = capture(() -> function.apply(elements));
    CompiledType type = block.result().type();
    if (!type.isNumber()) {
      throw notCompilable("a list of truth values");
    }
    CompiledType resultType = type.withRank(shape.rank());
    Operand result = temporary(Operand.of(resultType,
        "new " + resultType.javaType() + "(" + dims.code() + ".dims)"));
    emit("for (int " + index + " = 0; " + index + " < " + result.code() + ".data.length; " + index
        + "++) {");
    emitBlock(block.text());
    emit(result.code() + ".data[" + index + "] = " + block.result().code() + ";");
    emit("}");
    return result;
  }

  /**
   * Compile an expression and assign its value to the variable of an exit.
   *
   * @param discard <code>true</code> if the value isn't used
   */
  Operand value(IExpr expr, boolean discard, Exit exit) {
    Operand result = compile(expr, discard);
    CompiledType.Kind kind = result.type().kind();
    if (kind == CompiledType.Kind.VOID) {
      exit.isVoid = true;
    } else if (kind != CompiledType.Kind.NEVER && exit.result != null) {
      assign(exit.result, result);
    }
    return result;
  }

  private Operand symbol(ISymbol symbol) {
    Binding binding = binding(symbol);
    if (binding != null) {
      return binding.variable() == null ? binding.value() : read(binding.variable());
    }
    if (symbol == S.True || symbol == S.False) {
      return Operand.bool(symbol == S.True ? "true" : "false");
    }
    if (symbol == S.Null) {
      return Operand.VOID;
    }
    if (symbol == S.I) {
      return Operand.complex("Complex.I");
    }
    if (symbol.isRealConstant() || symbol == S.$MachineEpsilon || symbol == S.$MaxMachineNumber
        || symbol == S.$MinMachineNumber) {
      return real(EvalEngine.get().evalDouble(symbol));
    }
    throw notCompilable(symbol);
  }

  static Operand real(double value) {
    if (Double.isNaN(value) || Double.isInfinite(value)) {
      throw notCompilable(value);
    }
    String code = Double.toString(value);
    return Operand.real(code.startsWith("-") ? "(" + code + ")" : code);
  }

  static Operand integer(long value) {
    return Operand.integer(value < 0 ? "(" + value + "L)" : value + "L");
  }

  private static Operand literal(INumber number) {
    if (number.isInteger()) {
      IInteger integer = (IInteger) number;
      if (integer.bitLength() > 63) {
        throw notCompilable(number);
      }
      return integer(integer.longValue());
    }
    if (number.isReal()) {
      return real(number.evalf());
    }
    Complex z = number.evalfc();
    return Operand.complex(
        "new Complex(" + real(z.getReal()).code() + ", " + real(z.getImaginary()).code() + ")");
  }

  // --- lists ---

  /** Compile a list. */
  Operand list(IAST list) {
    if (list.isEmpty()) {
      return Operand.of(CompiledType.EMPTY, "new IntegerTensor(0)");
    }
    Operand constant = constant(list);
    if (constant != null) {
      return constant;
    }
    return list(values(list));
  }

  /** The list of some values. */
  Operand list(List<Operand> items) {
    CompiledType type = unify(items);
    if (!type.isValue() || !type.element().isNumber()) {
      throw notCompilable("a list of numbers is needed");
    }
    List<String> codes = new ArrayList<>();
    for (Operand item : items) {
      codes.add(convert(item, type).code());
    }
    CompiledType listType = type.withRank(type.rank() + 1);
    String arguments = "(" + String.join(", ", codes) + ")";
    if (type.rank() == 0) {
      return Operand.of(listType, listType.javaType() + ".of" + arguments);
    }
    return Operand.of(listType, cast(listType, "Tensors.stack" + arguments));
  }

  /** The source of a call which returns a <code>Tensor</code>, as one of this type. */
  static String cast(CompiledType type, String code) {
    return "((" + type.javaType() + ") " + code + ")";
  }

  /** A static field for a rectangular list of numbers, or <code>null</code> if it isn't one. */
  private Operand constant(IAST list) {
    Operand known = constants.get(list);
    if (known != null) {
      return known;
    }
    List<Integer> dims = new ArrayList<>();
    IExpr first = list;
    while (first.isList() && first.argSize() > 0) {
      dims.add(first.argSize());
      first = first.first();
    }
    List<INumber> numbers = new ArrayList<>();
    if (!collectNumbers(list, dims, 0, numbers)) {
      return null;
    }
    ElementType element = ElementType.INTEGER;
    for (INumber number : numbers) {
      element = ElementType.widen(element, literal(number).element());
    }
    CompiledType type = CompiledType.tensor(element, dims.size());
    String field = name("const");
    StringBuilder buf = new StringBuilder("private static final ");
    buf.append(type.javaType()).append(' ').append(field).append(" = new ").append(type.javaType())
        .append("(new int[] {");
    for (int i = 0; i < dims.size(); i++) {
      buf.append(i == 0 ? "" : ", ").append(dims.get(i));
    }
    buf.append("}, ");
    if (numbers.size() > MAX_ARRAY_LITERAL && element != ElementType.COMPLEX) {
      appendText(buf, numbers, element);
    } else {
      buf.append("new ").append(element.javaType).append("[] {");
      for (int i = 0; i < numbers.size(); i++) {
        buf.append(i == 0 ? "" : ", ").append(convert(literal(numbers.get(i)), element).code());
      }
      buf.append('}');
    }
    constantFields.add(buf.append(");").toString());
    Operand result = new Operand(type, field, false);
    constants.put(list, result);
    return result;
  }

  /** Write the numbers as text, in parts which fit in a string of a class file. */
  private static void appendText(StringBuilder buf, List<INumber> numbers, ElementType element) {
    boolean integer = element == ElementType.INTEGER;
    buf.append(integer ? "Tensors.parseIntegers(\"" : "Tensors.parseReals(\"");
    int length = 0;
    for (int i = 0; i < numbers.size(); i++) {
      String number = integer ? Long.toString(((IInteger) numbers.get(i)).longValue())
          : Double.toString(numbers.get(i).evalf());
      if (length + number.length() > 60000) {
        buf.append("\", \"");
        length = 0;
      }
      buf.append(number);
      length += number.length() + 1;
      if (i < numbers.size() - 1) {
        buf.append(',');
      }
    }
    buf.append("\")");
  }

  private static boolean collectNumbers(IExpr expr, List<Integer> dims, int depth,
      List<INumber> numbers) {
    if (depth == dims.size()) {
      return expr.isNumber() && numbers.add((INumber) expr);
    }
    if (!expr.isList() || expr.argSize() != dims.get(depth)) {
      return false;
    }
    IAST list = (IAST) expr;
    for (int i = 1; i < list.size(); i++) {
      if (!collectNumbers(list.get(i), dims, depth + 1, numbers)) {
        return false;
      }
    }
    return true;
  }

  /** The number or part at a zero-based position. */
  Operand item(Operand tensor, String position, int depth) {
    CompiledType type = tensor.type().withRank(tensor.rank() - depth);
    if (type.rank() == 0) {
      return Operand.of(type, tensor.code() + ".data[" + position + "]");
    }
    String arguments = depth == 1 ? position : position + ", " + depth;
    return Operand.of(type, cast(type, tensor.code() + ".item(" + arguments + ")"));
  }

  /** The source of a number or an array as a <code>Tensor</code>. */
  static String asTensor(Operand operand) {
    return operand.rank() > 0 ? operand.code()
        : operand.element().tensorClass + ".scalar(" + operand.code() + ")";
  }

  // --- pure functions ---

  /** Compile the application of a function to values. */
  Operand apply(IExpr function, List<Operand> values, boolean discard) {
    CompiledFunctionExpr compiled = compiledFunction(function);
    if (compiled != null) {
      return apply(compiled, values, discard);
    }
    if (function.isSymbol()) {
      ISymbol[] parameters = parameters(values.size());
      return applyBody(F.ast(parameters, function), parameters, values, discard);
    }
    if (!function.isAST(S.Function) || function.argSize() < 1 || function.argSize() > 2) {
      throw notCompilable(function);
    }
    IAST ast = (IAST) function;
    if (ast.argSize() == 1) {
      ISymbol[] parameters = parameters(values.size());
      return applyBody(replaceSlots(ast.arg1(), parameters), parameters, values, discard);
    }
    IAST names = ast.arg1().makeList();
    if (names.argSize() > values.size()) {
      throw notCompilable(function);
    }
    ISymbol[] parameters = new ISymbol[names.argSize()];
    for (int i = 0; i < parameters.length; i++) {
      if (!names.get(i + 1).isSymbol() || names.get(i + 1) == S.Null) {
        throw notCompilable(function);
      }
      parameters[i] = (ISymbol) names.get(i + 1);
    }
    return applyBody(ast.arg2(), parameters, values, discard);
  }

  /**
   * The compiled function which <code>function</code> is or has as its value, or <code>null</code>.
   */
  private CompiledFunctionExpr compiledFunction(IExpr function) {
    if (function instanceof CompiledFunctionExpr) {
      return (CompiledFunctionExpr) function;
    }
    if (isInlining && function.isSymbol() && !function.isBuiltInSymbol()
        && !isBound((ISymbol) function)) {
      IExpr value = ((ISymbol) function).assignedValue();
      if (value instanceof CompiledFunctionExpr) {
        return (CompiledFunctionExpr) value;
      }
    }
    return null;
  }

  /** The body of another compiled function, with the values converted to its argument types. */
  private Operand apply(CompiledFunctionExpr function, List<Operand> values, boolean discard) {
    IAST variables = function.getVariables();
    int[] ranks = function.getRanks();
    if (variables.argSize() != values.size() || applied.contains(function)) {
      throw notCompilable(function);
    }
    List<Operand> arguments = new ArrayList<>();
    ISymbol[] parameters = new ISymbol[values.size()];
    for (int i = 0; i < parameters.length; i++) {
      parameters[i] = (ISymbol) variables.get(i + 1);
      IExpr type = function.getTypes().get(i + 1);
      ElementType element = type == S.Integer ? ElementType.INTEGER
          : type == S.Real ? ElementType.REAL
              : type == S.Complex ? ElementType.COMPLEX : ElementType.BOOLEAN;
      arguments.add(convert(values.get(i), CompiledType.tensor(element, ranks.length > i ? ranks[i] : 0)));
    }
    // the body doesn't see the variables of the caller
    Deque<Map<ISymbol, Binding>> callerScopes = scopes;
    scopes = new ArrayDeque<>();
    applied.push(function);
    try {
      return applyBody(function.getExpr(), parameters, arguments, discard);
    } finally {
      applied.pop();
      scopes = callerScopes;
    }
  }

  private ISymbol[] parameters(int count) {
    ISymbol[] parameters = new ISymbol[count];
    for (int i = 0; i < count; i++) {
      parameters[i] = F.Dummy(name("slot$"));
    }
    return parameters;
  }

  private Operand applyBody(IExpr functionBody, ISymbol[] parameters, List<Operand> values,
      boolean discard) {
    boolean changesVariables = hasSideEffects(functionBody);
    List<Operand> bound = new ArrayList<>();
    for (int i = 0; i < parameters.length; i++) {
      bound.add(changesVariables ? snapshot(values.get(i)) : atom(values.get(i)));
    }
    Exit savedExit = returnExit;
    returnExit = null;
    openScope();
    try {
      for (int i = 0; i < parameters.length; i++) {
        bind(parameters[i], bound.get(i));
      }
      Operand result = compile(functionBody, discard);
      return result;
    } finally {
      closeScope();
      returnExit = savedExit;
    }
  }

  private static IExpr replaceSlots(IExpr expr, ISymbol[] parameters) {
    if (!expr.isAST()) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (ast.isAST(S.Slot, 2)) {
      int n = ast.arg1().toIntDefault();
      if (n < 1 || n > parameters.length) {
        throw notCompilable(expr);
      }
      return parameters[n - 1];
    }
    if (ast.isAST(S.Function, 2)) {
      // the slots of a nested function are its own
      return ast;
    }
    IASTAppendable result = F.ast(replaceSlots(ast.head(), parameters), ast.argSize());
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isAST(S.SlotSequence, 2)) {
        int n = arg.first().toIntDefault();
        if (n < 1) {
          throw notCompilable(expr);
        }
        for (int k = n - 1; k < parameters.length; k++) {
          result.append(parameters[k]);
        }
      } else {
        result.append(replaceSlots(arg, parameters));
      }
    }
    return result;
  }

  // --- calls of the evaluator ---

  /** The source of a value as an <code>IExpr</code>. */
  static String toExpression(Operand operand) {
    return operand.rank() > 0 ? operand.code() + ".toExpr()" : "F.symjify(" + operand.code() + ")";
  }

  /** Let the evaluator compute a function of compiled values. */
  Operand external(IExpr head, List<Operand> values, CompiledType type) {
    StringBuilder call = new StringBuilder("F.function(S.").append(head);
    for (Operand value : values) {
      call.append(", ").append(toExpression(value));
    }
    return externalValue(call.append(')').toString(), type);
  }

  /** Let the evaluator compute an expression, whose type is known. */
  Operand external(IAST ast, CompiledType type) {
    return externalValue(symbolicSource(ast), type);
  }

  private Operand externalValue(String source, CompiledType type) {
    String value = "F.eval(" + source + ")";
    String method = type.element().name().toLowerCase(Locale.ENGLISH) + "Value(";
    if (type.rank() > 0) {
      return temporary(
          Operand.of(type, "Tensors." + method + value + ", " + type.rank() + ", engine)"));
    }
    boolean exact = type.element() == ElementType.INTEGER || type.element() == ElementType.BOOLEAN;
    return temporary(
        Operand.of(type, "CompiledMath." + method + value + (exact ? ")" : ", engine)")));
  }

  /** Let the evaluator run a statement, whose value isn't used. */
  private Operand external(IAST ast, boolean discard) {
    if (!discard || hasSideEffects(ast)) {
      throw notCompilable(ast);
    }
    emit("F.eval(" + symbolicSource(ast) + ");");
    return Operand.VOID;
  }

  /** The source which builds an expression, with the values of the variables in it. */
  private String symbolicSource(IAST ast) {
    requireNoLocalNames(ast);
    return new SymbolicFormWriter(symbol -> {
      Binding binding = binding(symbol);
      if (binding == null) {
        return null;
      }
      Operand operand = binding.variable() == null ? binding.value() : read(binding.variable());
      if (operand.type().kind() == CompiledType.Kind.BAG) {
        throw notCompilable(symbol);
      }
      return toExpression(operand);
    }).write(ast);
  }

  /**
   * An expression which declares a variable with the name of one of the compiled function can't be
   * written with the values in place of the variables.
   */
  private void requireNoLocalNames(IAST ast) {
    if (ast.argSize() > 0 && ast.head().isBuiltInSymbol()) {
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        boolean names = i == 1 && ast.argSize() > 1 && ast.isAST(S.Function) && arg.isSymbol();
        if (names && isBound((ISymbol) arg)) {
          throw notCompilable(ast);
        }
        if (arg.isList()) {
          for (int k = 1; k <= arg.argSize(); k++) {
            IExpr element = ((IAST) arg).get(k);
            boolean first = k == 1 && i > 1 || i == 1 && ast.isAST(S.Function, 3);
            if (element.isAST(S.Set, 3)) {
              element = element.first();
              first = true;
            }
            if (first && element.isSymbol() && isBound((ISymbol) element)
                && isScoping(ast.head())) {
              throw notCompilable(ast);
            }
          }
        }
      }
    }
    for (int i = 1; i < ast.size(); i++) {
      if (ast.get(i).isAST()) {
        requireNoLocalNames((IAST) ast.get(i));
      }
    }
  }

  private static boolean isScoping(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    // every function with held arguments may declare names in lists
    return (((ISymbol) head).getAttributes() & ISymbol.HOLDALL) != 0;
  }

  /** Whether an expression assigns a variable or leaves the code around it. */
  static boolean hasSideEffects(IExpr expr) {
    if (!expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Set:
        case ID.SetDelayed:
        case ID.Unset:
        case ID.Increment:
        case ID.Decrement:
        case ID.PreIncrement:
        case ID.PreDecrement:
        case ID.AddTo:
        case ID.SubtractFrom:
        case ID.TimesBy:
        case ID.DivideBy:
        case ID.AppendTo:
        case ID.PrependTo:
        case ID.Break:
        case ID.Continue:
        case ID.Return:
        case ID.Throw:
        case ID.Goto:
          return true;
        default:
          break;
      }
    } else if (head.isSymbol() && head.toString().toLowerCase(Locale.ENGLISH).endsWith("stuffbag")) {
      return true;
    }
    if (head.isAST() && hasSideEffects(head)) {
      return true;
    }
    for (int i = 1; i < ast.size(); i++) {
      if (hasSideEffects(ast.get(i))) {
        return true;
      }
    }
    return false;
  }

  static List<Operand> listOf(Operand... operands) {
    List<Operand> result = new ArrayList<>();
    Collections.addAll(result, operands);
    return result;
  }
}
