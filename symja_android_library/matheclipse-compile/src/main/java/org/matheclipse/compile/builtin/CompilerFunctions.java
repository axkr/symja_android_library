package org.matheclipse.compile.builtin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.lang.model.element.Modifier;
import org.codehaus.commons.compiler.CompileException;
import org.codehaus.janino.SimpleCompiler;
import org.hipparchus.complex.Complex;
import org.matheclipse.compile.CompilationOptions;
import org.matheclipse.compile.CompileAnalyzer;
import org.matheclipse.compile.CompileFactory;
import org.matheclipse.compile.CompileRewrites;
import org.matheclipse.compile.CompiledFunctionArg;
import org.matheclipse.compile.CompoundAssignment;
import org.matheclipse.compile.ConstantHoisting;
import org.matheclipse.compile.InlineDefinitions;
import org.matheclipse.compile.RuntimeOptions;
import org.matheclipse.compile.SymbolicFormWriter;
import org.matheclipse.compile.VariableManager;
import org.matheclipse.compile.expression.CompiledFunctionExpr;
import org.matheclipse.compile.runtime.CompiledMath;
import org.matheclipse.compile.runtime.Tensors;
import org.matheclipse.compile.typed.TypedCompiler;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.expression.Blank;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.ExprTrie;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.reflection.system.CompiledFunctionForm;
import com.squareup.javapoet.ArrayTypeName;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

public class CompilerFunctions {

  /**
   * The package of the class
   * {@link #compilePrint(IAST, CompiledFunctionArg[], RuntimeOptions, EvalEngine)} generates and
   * {@link #compile(IAST, CompiledFunctionArg[], IExpr, RuntimeOptions, CompilationOptions, EvalEngine)}
   * loads back.
   *
   * <p>
   * This name is written into the generated source and read again by
   * {@link ClassLoader#loadClass(String)}, so the two uses must stay in step: a mismatch is a
   * {@link ClassNotFoundException} which is only reported as a message, and <code>Compile</code>
   * then silently stops working.
   */
  private static final String GENERATED_PACKAGE = "org.matheclipse.compile.generated";

  /** The simple name of the generated class. See {@link #GENERATED_PACKAGE}. */
  private static final String GENERATED_CLASS = "CompiledFunction";

  /**
   * The options of <code>Compile</code> and <code>CompilePrint</code>, in the order their values
   * are handed to the evaluators: <code>options[i]</code> holds the value of
   * <code>OPTION_SYMBOLS[i]</code>, so this array, {@link #OPTION_DEFAULTS} and the
   * <code>OPTION_</code> indices below have to stay in step.
   *
   * <p>
   * {@link S#RuntimeAttributes}, {@link S#RuntimeOptions} and {@link S#CompilationOptions} are
   * read; the remaining two are declared so that code parses and evaluates here instead of failing
   * with an argument count message - a trailing option is only recognized as an option if the
   * symbol names one, and is counted as an ordinary argument otherwise. Their values are accepted
   * unchecked and ignored; they are deliberately not validated, because deciding which settings
   * count as supported is part of implementing them.
   */
  private static final IBuiltInSymbol[] OPTION_SYMBOLS = {S.RuntimeAttributes, S.RuntimeOptions,
      S.CompilationOptions, S.CompilationTarget, S.Parallelization};

  /**
   * The default value of each option in {@link #OPTION_SYMBOLS}.
   *
   */
  private static final IExpr[] OPTION_DEFAULTS =
      {F.CEmptyList, S.Automatic, S.Automatic, F.stringx("WVM"), S.Automatic};

  /** Index of the {@link S#RuntimeAttributes} value. See {@link #OPTION_SYMBOLS}. */
  private static final int OPTION_RUNTIME_ATTRIBUTES = 0;

  /** Index of the {@link S#RuntimeOptions} value. See {@link #OPTION_SYMBOLS}. */
  private static final int OPTION_RUNTIME_OPTIONS = 1;

  /** Index of the {@link S#CompilationOptions} value. See {@link #OPTION_SYMBOLS}. */
  private static final int OPTION_COMPILATION_OPTIONS = 2;

  private static final Context COMPILE_CONTEXT = new Context("Compile`");

  private static class Initializer {
    private static void init() {
      // Belt and braces since matheclipse-compile left matheclipse-core: the only two modules
      // which set Config.FUZZY_PARSER are matheclipse-api and matheclipse-discord, and neither
      // depends on this module any more, so this branch is not reached today. It stays because
      // the guard is about untrusted input, not about who happens to be on the classpath - a new
      // fuzzy-parsing front end must not get a runtime Java compiler by default.
      if (!Config.FUZZY_PARSER) {
        S.Compile.setEvaluator(new Compile());
        S.CompiledFunction.setEvaluator(new CompiledFunction());
      }
      S.CompilePrint.setEvaluator(new CompilePrint());

      define("CompilerFunctions", x -> x.isAST0() ? compilerFunctions() : F.NIL);
      define("GetElement", x -> {
        if (x.argSize() < 2) {
          return F.NIL;
        }
        IASTAppendable part = F.ast(S.Part, x.argSize());
        part.appendArgs(x);
        return part;
      });
      define("Mod1", x -> x.isAST1() ? F.Mod(x.arg1(), F.C1) : F.NIL);
    }

    /** Define a function in the context <code>Compile`</code>. */
    private static void define(String name, Function<IAST, IExpr> function) {
      ContextPath.registerSystemAlias(COMPILE_CONTEXT.getContextName() + name,
          F.contextFunction(COMPILE_CONTEXT, name, new AbstractCoreFunctionEvaluator() {
            @Override
            public IExpr evaluate(IAST ast, EvalEngine engine) {
              return function.apply(ast);
            }
          }));
    }

    /** The functions which are compiled without a call of the evaluator. */
    private static IExpr compilerFunctions() {
      EvalEngine engine = EvalEngine.get();
      IASTAppendable result = F.ListAlloc(TypedCompiler.functionNames().size());
      for (String name : TypedCompiler.functionNames()) {
        result.append(engine.parse(name));
      }
      return result;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private static class Compile extends AbstractCoreFunctionOptionEvaluator {
    @Override
    protected IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {
      if (!ToggleFeature.COMPILE) {
        return F.NIL;
      }
      try {
        CompiledFunctionArg[] args = checkIsVariableOrVariableList(ast, ast.arg2(), engine);
        if (args == null) {
          return F.NIL;
        }
        IExpr runtimeAttributes = options[OPTION_RUNTIME_ATTRIBUTES];
        RuntimeOptions runtimeOptions =
            RuntimeOptions.parse(options[OPTION_RUNTIME_OPTIONS], ast, engine);
        CompilationOptions compilationOptions =
            CompilationOptions.parse(options[OPTION_COMPILATION_OPTIONS], ast, engine);
        CompiledFunctionExpr compiled =
            compile(ast, args, runtimeAttributes, runtimeOptions, compilationOptions, engine);
        if (compiled != null) {
          return compiled;
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.JVM_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, OPTION_SYMBOLS, OPTION_DEFAULTS);
    }
  }

  private static final class CompiledFunction extends AbstractCoreFunctionEvaluator {
    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      final IExpr head = ast.head();
      if (head instanceof CompiledFunctionExpr) {

        CompiledFunctionExpr compiledFunction = (CompiledFunctionExpr) head;
        RuntimeOptions runtimeOptions = compiledFunction.getRuntimeOptions();
        IAST variables = compiledFunction.getVariables();
        if (ast.argSize() != variables.argSize()) {
          if (runtimeOptions.isWarningMessages()) {
            // The number of arguments `1` does not match the length `2` of the argument template.
            Errors.printMessage(S.CompiledFunction, "cfct",
                F.List(F.ZZ(ast.argSize()), F.ZZ(variables.argSize())), engine);
          }
          return F.CompiledFunction(variables);
        }

        int attributes = compiledFunction.getAttributes();
        if (attributes != ISymbol.NOATTRIBUTE) {
          // Listable is handled below, not by the engine: the engine threads over every list
          // argument, and so would take an array-typed argument apart down to its scalars
          IASTMutable copy = (ast instanceof IASTMutable) ? (IASTMutable) ast : ast.copy();
          IExpr temp = engine.evalAttributes(copy, copy.size(), S.None,
              Attribute.LISTABLE.clearIn(attributes));
          if (temp.isAST()) {
            if (!(temp.head() instanceof CompiledFunctionExpr)) {
              return temp;
            }
            ast = (IAST) temp;
          }
          if (Attribute.LISTABLE.isSetIn(attributes)) {
            IExpr threaded = threadOverExcessRank(compiledFunction, ast, engine);
            if (threaded == ast) {
              // the threaded arguments have different lengths: after CompiledFunction::tdlen the
              // uncompiled expression is evaluated instead
              if (!runtimeOptions.isEvaluateSymbolically()) {
                return F.NIL;
              }
              IExpr uncompiled = engine.evaluate(
                  F.subst(compiledFunction.getExpr(), Functors.equalRules(variables, ast)));
              printArgumentTypeMessage(compiledFunction, ast, runtimeOptions, engine);
              return uncompiled;
            }
            if (threaded.isPresent()) {
              return threaded;
            }
          }
        }

        IExpr result = F.NIL;
        try {
          result = compiledFunction.evaluate(ast, engine);
        } catch (ArgumentTypeException atex) {
          // a non-numeric (e.g. symbolic) argument was passed: fall back to uncompiled evaluation
          if (!runtimeOptions.isEvaluateSymbolically()) {
            // leave the call unevaluated instead - the compiled code is all the caller asked for
            return F.NIL;
          }
          printArgumentError(compiledFunction, ast, runtimeOptions, engine);
          return engine
              .evaluate(F.subst(compiledFunction.getExpr(), Functors.equalRules(variables, ast)));
        } catch (ArithmeticException aex) {
          // integer overflow or division by zero in compiled code: fall back to uncompiled
          // evaluation which can widen to arbitrary precision
          if (!runtimeOptions.isEvaluateSymbolically()) {
            return F.NIL;
          }
          printNumericalError(runtimeOptions, engine);
          return engine
              .evaluate(F.subst(compiledFunction.getExpr(), Functors.equalRules(variables, ast)));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return handleRuntimeError(runtimeOptions, ast, rex, engine);
        }
        if (result.isPresent()) {
          result = engine.evaluate(result);
          if (result.isIndeterminate()) {
            if (!runtimeOptions.isEvaluateSymbolically()) {
              // the indeterminate value the compiled code computed is the answer
              return result;
            }
            printNumericalError(runtimeOptions, engine);
            IExpr expr = compiledFunction.getExpr();
            return F.subst(expr, Functors.equalRules(variables, ast));
          }
          return result;
        }
      }
      // the serialized form CompiledFunction(version, argumentTypes, ..., Function(...), Evaluate)
      return CompiledFunctionForm.evaluateForm(ast, engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.JVM_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      // General::tdlen reads "Objects of unequal length ..."
      newSymbol.putMessage(IPatternMatcher.SET, "tdlen",
          F.stringx("Arguments of unequal length in `1` cannot be combined."));
    }
  }

  public static class CompilePrint extends AbstractCoreFunctionOptionEvaluator {
    @Override
    protected IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {
      if (!ToggleFeature.COMPILE_PRINT) {
        return F.NIL;
      }
      CompiledFunctionArg[] args = checkIsVariableOrVariableList(ast, ast.arg2(), engine);
      if (args == null) {
        return F.NIL;
      }
      RuntimeOptions runtimeOptions =
          RuntimeOptions.parse(options[OPTION_RUNTIME_OPTIONS], ast, engine);
      CompilationOptions compilationOptions =
          CompilationOptions.parse(options[OPTION_COMPILATION_OPTIONS], ast, engine);
      String source = compilePrint(ast, args, runtimeOptions, compilationOptions, engine);
      if (source != null) {
        return F.stringx(source, IStringX.APPLICATION_JAVA);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, OPTION_SYMBOLS, OPTION_DEFAULTS);
    }
  }

  /**
   * The array depth of <code>expr</code>: 0 for anything but a list, otherwise 1 plus the depth of
   * its first element. The arguments of a compiled function are rectangular in practice, so the
   * first element stands for all of them.
   */
  private static int arrayDepth(IExpr expr) {
    int depth = 0;
    while (expr.isList()) {
      depth++;
      if (expr.argSize() == 0) {
        break;
      }
      expr = expr.first();
    }
    return depth;
  }

  /**
   * Thread a <code>RuntimeAttributes -> {Listable}</code> compiled function over the outermost
   * dimension of every argument which is deeper than the rank its argument template declares.
   *
   * <p>
   * The other arguments are broadcast. Each element of the returned list is again a call of the
   * compiled function, so an argument which exceeds its declared rank by more than one dimension is
   * threaded over the remaining dimensions when those calls are evaluated, one dimension at a time
   * - which is what <code>Listable</code> means for an array-typed argument. An argument of exactly
   * its declared rank, or of a smaller one, is passed through unchanged.
   *
   * @return the list of threaded calls; {@link F#NIL} if no argument exceeds its rank; or
   *         <code>ast</code> itself, after the <code>CompiledFunction::tdlen</code> message, if the
   *         threaded arguments do not all have the same length
   */
  private static IExpr threadOverExcessRank(CompiledFunctionExpr compiledFunction, IAST ast,
      EvalEngine engine) {
    int[] ranks = compiledFunction.getRanks();
    int argSize = ast.argSize();
    boolean[] threads = new boolean[argSize + 1];
    int length = -1;
    for (int i = 1; i <= argSize; i++) {
      IExpr arg = ast.get(i);
      int rank = i <= ranks.length ? ranks[i - 1] : 0;
      if (arg.isList() && arrayDepth(arg) > rank) {
        threads[i] = true;
        if (length < 0) {
          length = arg.argSize();
        } else if (length != arg.argSize()) {
          // Arguments of unequal length in `1` cannot be combined.
          Errors.printMessage(S.CompiledFunction, "tdlen", F.list(ast), engine);
          return ast;
        }
      }
    }
    if (length < 0) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(length);
    for (int j = 1; j <= length; j++) {
      IASTAppendable call = F.ast(ast.head(), argSize);
      for (int i = 1; i <= argSize; i++) {
        call.append(threads[i] ? ((IAST) ast.get(i)).get(j) : ast.get(i));
      }
      result.append(call);
    }
    return result;
  }

  /**
   * Report why the compiled code could not take this call, naming the argument which is at fault
   * where one can be found.
   *
   * <p>
   * The compiled code reads each argument as a machine number and throws if it is not one, but it
   * does not say which argument that was - and a call which quietly falls back to evaluating the
   * uncompiled expression instead is easy to miss until it turns a fast function into a slow one.
   * Naming the argument and its position is what makes the difference between "something went
   * numerically wrong" and "argument 3 is not a real number".
   *
   * <p>
   * The arguments are checked in order, the same way the generated code reads them, and the first
   * one which does not fit its declared type and rank is reported. If no argument is at fault - the
   * call failed somewhere inside the body - the general message is reported instead.
   */
  private static void printArgumentError(CompiledFunctionExpr compiledFunction, IAST ast,
      RuntimeOptions runtimeOptions, EvalEngine engine) {
    if (!printArgumentTypeMessage(compiledFunction, ast, runtimeOptions, engine)) {
      printNumericalError(runtimeOptions, engine);
    }
  }

  /**
   * Report the first argument which does not fit its declared type and rank as
   * <code>CompiledFunction::cfsa</code> or <code>CompiledFunction::cfta</code>.
   *
   * @return <code>true</code> if an argument was at fault (whether or not
   *         <code>"WarningMessages" -> False</code> silenced the message)
   */
  private static boolean printArgumentTypeMessage(CompiledFunctionExpr compiledFunction, IAST ast,
      RuntimeOptions runtimeOptions, EvalEngine engine) {
    boolean warn = runtimeOptions.isWarningMessages();
    IAST types = compiledFunction.getTypes();
    int[] ranks = compiledFunction.getRanks();
    for (int i = 1; i < types.size() && i <= ast.argSize(); i++) {
      IExpr argument = ast.get(i);
      int rank = i <= ranks.length ? ranks[i - 1] : 0;
      if (rank > 0) {
        String expected = expectedTensorKind(types.get(i), rank, argument);
        if (expected != null) {
          if (warn) {
            // Argument `1` at position `2` should be a rank `3` tensor of machine-size `4`.
            Errors.printMessage(S.CompiledFunction, "cfta",
                F.List(argument, F.ZZ(i), F.ZZ(rank), F.stringx(expected)), engine);
          }
          return true;
        }
        continue;
      }
      // a scalar position: now that ranks are recorded, a list here is at fault too
      String expected = expectedNumberKind(types.get(i), argument, engine);
      if (expected != null) {
        if (warn) {
          // Argument `1` at position `2` should be a machine-size `3`.
          Errors.printMessage(S.CompiledFunction, "cfsa",
              F.list(argument, F.ZZ(i), F.stringx(expected)), engine);
        }
        return true;
      }
    }
    return false;
  }

  /**
   * The plural kind of number a rank <code>rank</code> array of <code>type</code> holds, if
   * <code>argument</code> cannot be read as such an array, and <code>null</code> if it can - the
   * same conversions the generated code uses to read it.
   */
  private static String expectedTensorKind(IExpr type, int rank, IExpr argument) {
    if (!type.isBuiltInSymbol()) {
      return null;
    }
    EvalEngine engine = EvalEngine.get();
    try {
      if (type == S.Integer) {
        Tensors.integerTensor(argument, rank, engine);
      } else if (type == S.Complex) {
        Tensors.complexTensor(argument, rank, engine);
      } else {
        Tensors.realTensor(argument, rank, engine);
      }
      return null;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return type == S.Integer ? "integers" : type == S.Complex ? "complex numbers"
          : "real numbers";
    }
  }

  /**
   * The kind of number <code>type</code> asks for, if <code>argument</code> cannot be read as one,
   * and <code>null</code> if it can.
   */
  private static String expectedNumberKind(IExpr type, IExpr argument, EvalEngine engine) {
    if (!type.isBuiltInSymbol()) {
      return null;
    }
    int ordinal = ((IBuiltInSymbol) type).ordinal();
    try {
      switch (ordinal) {
        case ID.Real:
          engine.evalDouble(argument);
          return null;
        case ID.Integer:
          CompiledMath.integerArgument(argument, engine);
          return null;
        case ID.Complex:
          engine.evalComplex(argument);
          return null;
        default:
          return null;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    switch (ordinal) {
      case ID.Real:
        return "real number";
      case ID.Integer:
        return "integer";
      case ID.Complex:
        return "complex number";
      default:
        return null;
    }
  }

  /**
   * Report that the compiled code could not produce a number, unless
   * <code>"WarningMessages" -> False</code> asked for silence.
   */
  private static void printNumericalError(RuntimeOptions runtimeOptions, EvalEngine engine) {
    if (runtimeOptions.isWarningMessages()) {
      // Numerical error encountered, proceeding with uncompiled evaluation.
      Errors.printMessage(S.CompiledFunction, "cfn", F.CEmptyList, engine);
    }
  }

  /**
   * Deal with an exception thrown out of the compiled code, as <code>"RuntimeErrorHandler"</code>
   * asks for.
   *
   * <p>
   * The default handler <code>Evaluate</code> reports the exception and leaves the call
   * unevaluated. Any other handler is applied to the call which failed, and its result becomes the
   * result of the call.
   *
   * <p>
   * The call is handed to the handler wrapped in <code>HoldForm</code>. Without it, evaluating
   * <code>handler(compiledCall)</code> would run the compiled code again, throw the same exception
   * again and call the handler again, so any handler which does not hold its argument would not
   * return - which is a poor answer to "tell me what to do when this fails".
   */
  private static IExpr handleRuntimeError(RuntimeOptions runtimeOptions, IAST ast,
      RuntimeException rex, EvalEngine engine) {
    if (runtimeOptions.isWarningMessages()) {
      // `1`.
      Errors.printMessage(S.CompiledFunction, rex, engine);
    }
    IExpr handler = runtimeOptions.getRuntimeErrorHandler();
    if (handler.equals(S.Evaluate)) {
      return F.NIL;
    }
    return engine.evaluate(F.unaryAST1(handler, F.HoldForm(ast)));
  }

  private CompilerFunctions() {}

  private static CompiledFunctionArg[] checkIsVariableOrVariableList(IAST ast, IExpr body,
      EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isList()) {
      IAST list = (IAST) arg1;
      CompiledFunctionArg[] result = new CompiledFunctionArg[list.argSize()];
      for (int i = 1; i <= list.argSize(); i++) {
        CompiledFunctionArg arg = checkVariable(list.get(i), body, engine);
        if (arg == null) {
          Errors.printMessage(ast.topHead(), "ivar", F.list(list.get(i)), engine);
          return null;
        }
        result[i - 1] = arg;
      }
      return result;
    }

    CompiledFunctionArg arg = checkVariable(arg1, body, engine);
    if (arg == null) {
      Errors.printMessage(ast.topHead(), "ivar", F.list(arg1), engine);
      return null;
    }
    return new CompiledFunctionArg[] {arg};
  }

  /**
   * Whether <code>body</code> uses the bare parameter <code>symbol</code> in a fixed count
   * <i>position</i> - the 3rd argument of <code>Nest</code>/<code>NestList</code>/
   * <code>FixedPointList</code>, the 2nd of <code>Array</code>, or a bare <code>{symbol}</code>
   * iterator spec of a <code>Do</code>/<code>Table</code>/<code>Sum</code>/<code>Product</code>.
   *
   * <p>
   * A parameter with no declared type defaults to <code>_Real</code>, unless it is only ever used
   * this way, in which case real <code>Compile</code>'s usage-based type inference settles on
   * <code>_Integer</code> instead. Without this, a bare argument driving one of these reaches the
   * compiled body as e.g. <code>100.</code> instead of <code>100</code>, and <code>NestList</code>
   * (which insists on an exact integer count) throws rather than compute anything.
   */
  private static boolean isUsedAsIntegerCount(ISymbol symbol, IExpr body) {
    if (!body.isAST()) {
      return false;
    }
    IAST ast = (IAST) body;
    IExpr head = ast.head();
    if (head.isBuiltInSymbol()) {
      boolean isCountPosition;
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Nest:
        case ID.NestList:
        case ID.FixedPointList:
          isCountPosition = ast.argSize() == 3 && ast.arg3() == symbol;
          break;
        case ID.Array:
          isCountPosition = ast.argSize() >= 2 && ast.arg2() == symbol;
          break;
        case ID.Do:
        case ID.Table:
        case ID.Sum:
        case ID.Product:
          isCountPosition = false;
          for (int i = 2; i <= ast.argSize() && !isCountPosition; i++) {
            IExpr iter = ast.get(i);
            isCountPosition = iter.isList1() && iter.first() == symbol;
          }
          break;
        default:
          isCountPosition = false;
      }
      if (isCountPosition) {
        return true;
      }
    }
    for (int i = 1; i <= ast.argSize(); i++) {
      if (isUsedAsIntegerCount(symbol, ast.get(i))) {
        return true;
      }
    }
    return false;
  }

  /** Whether this is the pattern <code>True | False</code>. */
  private static boolean isTruthValue(IExpr pattern) {
    return pattern.isAST(S.Alternatives, 3)
        && ((pattern.first().isTrue() && pattern.second().isFalse())
            || (pattern.first().isFalse() && pattern.second().isTrue()));
  }

  private static CompiledFunctionArg checkVariable(IExpr arg, IExpr body, EvalEngine engine) {
    IExpr sym = arg;
    IExpr headTest = S.Real;
    int rank = 0;

    if (arg.isList1() || arg.isList2() || arg.isList3()) {
      sym = arg.first();
      if (arg.isList2() || arg.isList3()) {
        headTest = null;
        if (arg.second().isBlank()) {
          Blank blank = (Blank) arg.second();
          headTest = blank.getHeadTest();
          if (headTest == null) {
            return null;
          }
          if (headTest.isBuiltInSymbol()) {
            switch (((IBuiltInSymbol) headTest).ordinal()) {
              case ID.Integer:
              case ID.Complex:
              case ID.Real:
                if (arg.isList3()) {
                  rank = ((IAST) arg).get(3).toIntDefault();
                  if (rank < 0) {
                    return null;
                  }
                }
                break;
              default:
                headTest = null;
                break;
            }
          } else {
            headTest = null;
          }
        } else if (arg.isList2() && isTruthValue(arg.second())) {
          headTest = S.Booleans;
        }
        if (headTest == null) {
          return null;
        }
      }
    }

    if (headTest == S.Real && sym.isSymbol() && isUsedAsIntegerCount((ISymbol) sym, body)) {
      // no declared type - infer _Integer from usage, the same as Wolfram's real Compile
      headTest = S.Integer;
    }

    return new CompiledFunctionArg(sym, headTest, rank);
  }

  public static CompiledFunctionExpr compile(final IAST ast, CompiledFunctionArg[] args,
      IExpr runtimeAttributes, RuntimeOptions runtimeOptions, CompilationOptions compilationOptions,
      EvalEngine engine) {
    try {
      IASTAppendable variables = F.ListAlloc(args.length);
      IASTAppendable types = F.ListAlloc(args.length);
      int[] ranks = new int[args.length];
      for (int i = 0; i < args.length; i++) {
        variables.append(args[i].argument());
        types.append(args[i].type());
        ranks[i] = args[i].depth();
      }
      if (!isDistinct(ast, args, engine)) {
        return null;
      }
      IExpr body = inlined(ast, compilationOptions, engine);
      Class<?> clazz = loadTyped(args, body, runtimeOptions, compilationOptions);
      if (clazz == null) {
        String source = symbolicSource(ast, args, body, runtimeOptions, engine);
        if (source != null) {
          clazz = load(source);
        }
      }
      if (clazz != null) {
        return CompiledFunctionExpr.newInstance(variables, types, ranks, ast.arg2(), clazz,
            runtimeAttributes, runtimeOptions);
      }
    } catch (CompileException | ClassNotFoundException | RuntimeException e) {
      Errors.printMessage(S.Compile, e, engine);
    }
    return null;
  }

  /** The expression to compile, with the bodies of the compiled functions it calls. */
  private static IExpr inlined(IAST ast, CompilationOptions compilationOptions,
      EvalEngine engine) {
    return CompileRewrites.renameCaptured(
        InlineDefinitions.inline(ast.arg2(), compilationOptions, ast, engine));
  }

  /**
   * Compile the source of the generated class.
   *
   * <p>
   * A GraalVM native image has only the classes it was built with, and defining another one throws
   * an {@link Error} there, which the callers don't catch. The function stays uncompiled instead.
   */
  private static Class<?> load(String source) throws CompileException, ClassNotFoundException {
    if ("runtime".equals(System.getProperty("org.graalvm.nativeimage.imagecode"))) {
      throw new ClassNotFoundException("A native image can't load a compiled class.");
    }
    SimpleCompiler comp = new SimpleCompiler();
    comp.cook(source);
    return comp.getClassLoader().loadClass(GENERATED_PACKAGE + "." + GENERATED_CLASS);
  }

  /**
   * Compile the expression to code which uses machine numbers and packed arrays only.
   *
   * @return <code>null</code> if a part of the expression can't be compiled this way
   */
  private static Class<?> loadTyped(CompiledFunctionArg[] args, IExpr body,
      RuntimeOptions runtimeOptions, CompilationOptions compilationOptions) {
    String source = TypedCompiler.compile(args, body, runtimeOptions,
        compilationOptions.isInlineCompiledFunctions(), GENERATED_PACKAGE, GENERATED_CLASS);
    if (source == null) {
      return null;
    }
    try {
      return load(source);
    } catch (CompileException | ClassNotFoundException | RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // for example a method which is larger than the class file format allows
      return null;
    }
  }

  /** Report a symbol which is declared twice as an argument. */
  private static boolean isDistinct(IAST ast, CompiledFunctionArg[] args, EvalEngine engine) {
    Set<IExpr> variables = new HashSet<>();
    for (CompiledFunctionArg arg : args) {
      if (!variables.add(arg.argument())) {
        Errors.printMessage(ast.topHead(), "fdup", F.list(arg.argument(), ast.arg1()), engine);
        return false;
      }
    }
    return true;
  }

  private static boolean isInexact(CompileAnalyzer.VarType type) {
    return type == CompileAnalyzer.VarType.REAL || type == CompileAnalyzer.VarType.COMPLEX;
  }

  public static String compilePrint(final IAST ast, CompiledFunctionArg[] args,
      RuntimeOptions runtimeOptions, CompilationOptions compilationOptions, EvalEngine engine) {
    if (!isDistinct(ast, args, engine)) {
      return null;
    }
    IExpr body = inlined(ast, compilationOptions, engine);
    String source = TypedCompiler.compile(args, body, runtimeOptions,
        compilationOptions.isInlineCompiledFunctions(), GENERATED_PACKAGE, GENERATED_CLASS);
    return source != null ? source : symbolicSource(ast, args, body, runtimeOptions, engine);
  }

  /**
   * The source of a class which evaluates the parts of <code>body</code> without native code
   * symbolically.
   */
  private static String symbolicSource(final IAST ast, CompiledFunctionArg[] args, IExpr body,
      RuntimeOptions runtimeOptions, EvalEngine engine) {
    for (CompiledFunctionArg arg : args) {
      if (arg.rank() == null) {
        // this code has vectors and matrices only
        Errors.printMessage(ast.topHead(), "ivar", F.list(arg.argument()), engine);
        return null;
      }
    }
    Map<IExpr, String> symbolicVariables = new HashMap<>();
    Map<IExpr, String> numericVariables = new HashMap<>();
    IBuiltInSymbol domain = S.Reals;

    TypeSpec.Builder classBuilder = TypeSpec.classBuilder(GENERATED_CLASS)
        .addModifiers(Modifier.PUBLIC).superclass(AbstractFunctionEvaluator.class);

    classBuilder.addField(EvalEngine.class, "engine", Modifier.PRIVATE);
    classBuilder.addField(IASTAppendable.class, "stack", Modifier.PRIVATE);
    classBuilder.addField(ExprTrie.class, "vars", Modifier.PRIVATE);
    classBuilder.addField(
        FieldSpec.builder(TypeName.INT, "top", Modifier.PRIVATE).initializer("1").build());

    // Force TYPE imports for all dynamically generated references so Janino recognizes "F.xxx()"
    classBuilder.addMethod(MethodSpec.methodBuilder("dummyImports").addModifiers(Modifier.PRIVATE)
        .returns(void.class).addParameter(org.matheclipse.core.expression.CMath.class, "c")
        .addParameter(org.matheclipse.core.expression.DMath.class, "d")
        .addParameter(org.matheclipse.core.expression.F.class, "f")
        .addParameter(org.matheclipse.core.expression.S.class, "s")
        .addParameter(org.hipparchus.complex.Complex.class, "cmp")
        .addParameter(org.matheclipse.core.interfaces.ISymbol.class, "isy")
        .addParameter(org.matheclipse.core.interfaces.IExpr.class, "iex")
        .addParameter(org.matheclipse.core.expression.ExprTrie.class, "et").build());

    MethodSpec.Builder evalMethod = MethodSpec.methodBuilder("evaluate")
        .addAnnotation(Override.class).addModifiers(Modifier.PUBLIC).returns(IExpr.class)
        .addParameter(IAST.class, "ast", Modifier.FINAL).addParameter(EvalEngine.class, "engine");

    evalMethod.beginControlFlow("if (ast.argSize() != $L)", args.length);
    evalMethod.addStatement("return print(ast, $L, engine)", args.length);
    evalMethod.endControlFlow();

    evalMethod.addStatement("this.engine = engine");

    evalMethod.addStatement("this.stack = $T.ast($T.List, 100, true)", F.class, S.class);
    evalMethod.addStatement("this.vars = new $T()", ExprTrie.class);

    for (int j = 0; j < args.length; j++) {
      IExpr variable = args[j].argument();
      TypeName baseTypeName = null;
      String suffix = "", evalName = "";
      IExpr argType = args[j].type();

      if (argType.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) argType).ordinal()) {
          case ID.Real:
            baseTypeName = TypeName.DOUBLE;
            suffix = "d";
            evalName = "Double";
            break;
          case ID.Integer:
            baseTypeName = TypeName.INT;
            suffix = "i";
            evalName = "Int";
            break;
          case ID.Complex:
            domain = S.Complexes;
            baseTypeName = ClassName.get(Complex.class);
            suffix = "c";
            evalName = "Complex";
            break;
          case ID.Booleans:
            baseTypeName = TypeName.BOOLEAN;
            suffix = "b";
            evalName = "Boolean";
            break;
          default:
            continue;
        }
      } else {
        continue;
      }

      TypeName finalTypeName = baseTypeName;
      String evalRankStr = "";
      switch (args[j].rank) {
        case VECTOR:
          finalTypeName = ArrayTypeName.of(baseTypeName);
          evalRankStr = "Vector";
          break;
        case MATRIX:
          finalTypeName = ArrayTypeName.of(ArrayTypeName.of(baseTypeName));
          evalRankStr = "Matrix";
          break;
        case SCALAR:
          break;
      }

      String fieldName = "arg_" + (j + 1) + "_" + suffix;

      classBuilder.addField(finalTypeName, fieldName, Modifier.PRIVATE);
      evalMethod.addStatement("this.$L = engine.eval$L$L(ast.get($L))", fieldName, evalName,
          evalRankStr, j + 1);
      if (args[j].rank != CompiledFunctionArg.Rank.SCALAR) {
        // the vector and matrix conversions answer null rather than throw for an argument which
        // is not an array of that rank; without this the null reached the body as a silent Null or
        // a NullPointerException instead of taking the uncompiled fallback
        evalMethod.beginControlFlow("if (this.$L == null)", fieldName);
        evalMethod.addStatement("throw new $T($S)", ArgumentTypeException.class,
            "argument " + (j + 1) + " is not a rank " + args[j].rank().ordinal() + " array");
        evalMethod.endControlFlow();
      }

      symbolicVariables.put(variable, variable.toString());
      numericVariables.put(variable, "this." + fieldName);
    }

    if (CompileRewrites.containsDelayed(body)) {
      // the evaluator has to know the definitions, so it gets the expression as a whole
      String source = new SymbolicFormWriter(symbol -> {
        String field = numericVariables.get(symbol);
        return field == null ? null : "F.symjify(" + field + ")";
      }).write(body);
      return toSource(classBuilder, evalMethod,
          CodeBlock.of("return $T.eval($L)", F.class, source));
    }

    // rewrite `x += y` and its relatives into the `Set` they stand for, before anything looks at
    // the expression: the analyzer keys the types it infers on node identity, so the analyzer and
    // the code generator have to see the same nodes
    // the calls to other compiled functions are expanded already - the bodies they paste in may
    // themselves contain compound assignments, which the next line has to see
    IExpr expression = CompileRewrites.rewrite(CompoundAssignment.normalize(body));

    // lift the large constant lists into fields, before the analyzer records a type for every node
    // it sees: it keys those on node identity, so it and the code generator have to see the same
    // expression
    ConstantHoisting.Result hoisted = ConstantHoisting.hoist(expression);
    expression = hoisted.expression();
    Map<ISymbol, String> constantFields = new HashMap<>();
    Map<ISymbol, CompileFactory.ConstantArray> constantArrays = new HashMap<>();
    Map<ISymbol, CompileAnalyzer.VarType> constantElementTypes = new HashMap<>();
    int constantId = 1;
    for (Map.Entry<ISymbol, IExpr> constant : hoisted.constants().entrySet()) {
      String fieldName = "const_" + constantId++;
      // a lifted constant contains numbers and lists only, so it needs no variable substitution
      CharSequence source = constant.getValue()
          .internalJavaString(SourceCodeProperties.JAVA_FORM_PROPERTIES, -1, x -> null);
      classBuilder.addField(FieldSpec
          .builder(IExpr.class, fieldName, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
          .initializer("$L", source.toString()).build());
      constantFields.put(constant.getKey(), fieldName);

      // a table of numbers is emitted a second time as a primitive array, so that reading it
      // compiles to an array access rather than to an evaluation of Part
      int rank = ConstantHoisting.numericArrayRank(constant.getValue());
      if (rank > 0) {
        String arrayName = fieldName + "_a";
        TypeName arrayType = ArrayTypeName.of(TypeName.DOUBLE);
        if (rank == 2) {
          arrayType = ArrayTypeName.of(arrayType);
        }
        classBuilder.addField(FieldSpec
            .builder(arrayType, arrayName, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
            .initializer("$L", ConstantHoisting.arrayInitializer(constant.getValue())).build());
        constantArrays.put(constant.getKey(), new CompileFactory.ConstantArray(arrayName, rank));
        constantElementTypes.put(constant.getKey(),
            ConstantHoisting.isIntegerArray(constant.getValue()) ? CompileAnalyzer.VarType.INTEGER
                : CompileAnalyzer.VarType.REAL);
      }
    }
    VariableManager numericVars = new VariableManager(numericVariables);
    VariableManager symbolicVars = new VariableManager(symbolicVariables);

    CompileAnalyzer analyzer = new CompileAnalyzer();
    for (Map.Entry<ISymbol, CompileAnalyzer.VarType> constant : constantElementTypes.entrySet()) {
      analyzer.declareConstantArray(constant.getKey(), constant.getValue());
    }
    // seed the analyzer with the declared argument types, so downstream type inference can
    // propagate them (e.g. so that `a*b-b` on integer arguments infers an integer result)
    boolean allIntegerScalarArgs = args.length > 0;
    for (CompiledFunctionArg arg : args) {
      CompileAnalyzer.VarType varType = CompileAnalyzer.VarType.UNKNOWN;
      IExpr argType = arg.type();
      if (argType.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) argType).ordinal()) {
          case ID.Integer:
            varType = CompileAnalyzer.VarType.INTEGER;
            break;
          case ID.Real:
            varType = CompileAnalyzer.VarType.REAL;
            break;
          case ID.Complex:
            varType = CompileAnalyzer.VarType.COMPLEX;
            break;
          case ID.Booleans:
            varType = CompileAnalyzer.VarType.BOOLEAN;
            break;
          default:
            break;
        }
      }
      if (arg.argument().isSymbol() && varType != CompileAnalyzer.VarType.UNKNOWN) {
        analyzer.declareVariable((ISymbol) arg.argument(), varType);
      }
      if (varType != CompileAnalyzer.VarType.INTEGER
          || arg.rank() != CompiledFunctionArg.Rank.SCALAR) {
        allIntegerScalarArgs = false;
      }
    }
    CompileAnalyzer.VarType resultType = analyzer.analyze(expression);

    // an integer-typed pure numeric result (all integer scalar arguments) should be returned as an
    // exact machine integer instead of a real, to match `Compile` semantics
    boolean coerceToInteger =
        allIntegerScalarArgs && domain == S.Reals && resultType == CompileAnalyzer.VarType.INTEGER
            && (expression.isNumericFunction(numericVars) || ConstantHoisting
                .isNumericWithConstantReads(expression, hoisted.constants(), numericVars));

    CompileFactory cf = new CompileFactory(numericVars, symbolicVars, args, domain,
        analyzer.getNodeTypes(), classBuilder, constantFields, constantArrays, runtimeOptions);

    StringBuilder expressionBuf = new StringBuilder();
    cf.convert(expressionBuf, expression, false, true);

    String exprStr = expressionBuf.toString();
    CodeBlock statement;
    if (exprStr.startsWith("throw ")) {
      statement = CodeBlock.of("$L", exprStr);
    } else if (coerceToInteger) {
      // "CatchMachineIntegerOverflow" decides whether the result is tested for leaving the range
      // an exact integer can represent, or is cast and handed back whatever came out
      String wrapper = runtimeOptions.isCatchMachineIntegerOverflow() ? "symjifyInteger"
          : "symjifyIntegerUnchecked";
      statement = CodeBlock.of("return $T.$L($L)", CompiledFunctionExpr.class, wrapper, exprStr);
    } else if (isInexact(analyzer.tensorResultType(expression))) {
      // a real or complex result tensor is packed: an exact element which came from a literal in
      // the body, such as the 1 in {x, 1} or the bound Clip returns, is a machine number too
      statement = CodeBlock.of("return engine.evalN($T.symjify($L))", F.class, exprStr);
    } else {
      statement = CodeBlock.of("return $T.symjify($L)", F.class, exprStr);
    }
    return toSource(classBuilder, evalMethod, statement);
  }

  /** The source of the generated class, whose method runs a statement which returns the result. */
  private static String toSource(TypeSpec.Builder classBuilder, MethodSpec.Builder evalMethod,
      CodeBlock statement) {
    // a `Return(...)` anywhere in the expression - whether generated directly here or reached
    // through a nested method the expression above calls - throws a ReturnException that has to
    // be caught at the top, since nothing inside the generated methods catches it: they are
    // ordinary Java methods, not the loop bodies that catch Break/Continue.
    evalMethod.beginControlFlow("try");
    evalMethod.addStatement(statement);
    evalMethod.nextControlFlow("catch ($T returnException)",
        org.matheclipse.core.eval.exception.ReturnException.class);
    evalMethod.addStatement("return returnException.getValue()");
    evalMethod.endControlFlow();

    classBuilder.addMethod(evalMethod.build());

    // Build the File without trying to use .addStaticImport()
    JavaFile javaFile = JavaFile.builder(GENERATED_PACKAGE, classBuilder.build())
        .addFileComment("Compile with Janino compiler\nDynamically generated by JavaPoet")
        .skipJavaLangImports(true).build();

    return javaFile.toString();
  }
}
