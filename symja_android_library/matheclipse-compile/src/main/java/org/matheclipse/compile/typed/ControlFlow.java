package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import org.matheclipse.compile.CompileRewrites;
import org.matheclipse.compile.typed.TypedCompiler.Block;
import org.matheclipse.compile.typed.TypedCompiler.Exit;
import org.matheclipse.compile.typed.TypedCompiler.Labels;
import org.matheclipse.compile.typed.TypedCompiler.Loop;
import org.matheclipse.compile.typed.TypedCompiler.Variable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** Sequences, conditionals, loops, scopes and assignments. */
final class ControlFlow {

  private ControlFlow() {}

  static void register() {
    TypedCompiler.register(S.CompoundExpression, ControlFlow::compoundExpression);
    TypedCompiler.register(S.If, ControlFlow::ifThenElse);
    TypedCompiler.register(S.Which, (c, ast, discard) -> which(c, ast, 1, discard));
    TypedCompiler.register(S.Switch, ControlFlow::switchCase);
    TypedCompiler.register(S.Piecewise, ControlFlow::piecewise);
    TypedCompiler.register(S.While, ControlFlow::whileLoop);
    TypedCompiler.register(S.For, ControlFlow::forLoop);
    TypedCompiler.register(S.Do, ControlFlow::doLoop);
    TypedCompiler.register(S.Break, (c, ast, discard) -> {
      if (c.loops.isEmpty() || ast.argSize() != 0) {
        throw notCompilable(ast);
      }
      return c.emitJump(c.loops.peek().breakStatement());
    });
    TypedCompiler.register(S.Continue, (c, ast, discard) -> {
      if (c.loops.isEmpty() || ast.argSize() != 0) {
        throw notCompilable(ast);
      }
      return c.emitJump(c.loops.peek().continueStatement());
    });
    TypedCompiler.register(S.Return, (c, ast, discard) -> {
      if (ast.argSize() > 1) {
        throw notCompilable(ast);
      }
      return jumpTo(c, c.returnExit, ast);
    });
    TypedCompiler.register(S.Throw, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      return jumpTo(c, c.catches.peek(), ast);
    });
    TypedCompiler.register(S.Catch, ControlFlow::catchBlock);
    TypedCompiler.register(S.Goto, ControlFlow::gotoLabel);
    TypedCompiler.register(S.Module, ControlFlow::scope);
    TypedCompiler.register(S.Block, ControlFlow::scope);
    TypedCompiler.register(S.With, ControlFlow::with);
    TypedCompiler.register(S.Set, ControlFlow::set);
    TypedCompiler.register(S.SetDelayed, (c, ast, discard) -> {
      if (!discard || CompileRewrites.isDelayed(ast)) {
        throw notCompilable(ast);
      }
      return set(c, ast, true);
    });
    registerOperator(S.AddTo, F::Plus);
    registerOperator(S.SubtractFrom, F::Subtract);
    registerOperator(S.TimesBy, F::Times);
    registerOperator(S.DivideBy, F::Divide);
    registerOperator(S.AppendTo, F::Append);
    registerOperator(S.PrependTo, (list, item) -> F.binaryAST2(S.Prepend, list, item));
    registerStep(S.Increment, 1, true);
    registerStep(S.Decrement, -1, true);
    registerStep(S.PreIncrement, 1, false);
    registerStep(S.PreDecrement, -1, false);
  }

  // --- sequences ---

  private static Operand compoundExpression(TypedCompiler c, IAST ast, boolean discard) {
    Map<IExpr, Integer> positions = new HashMap<>();
    for (int i = 1; i < ast.size(); i++) {
      if (ast.get(i).isAST(S.Label, 2)) {
        positions.put(ast.get(i).first(), i);
      }
    }
    if (positions.isEmpty()) {
      return sequence(c, ast, 1, ast.size(), discard);
    }
    return stateMachine(c, ast, positions, discard);
  }

  private static Operand sequence(TypedCompiler c, IAST ast, int from, int to, boolean discard) {
    Operand result = Operand.VOID;
    for (int i = from; i < to; i++) {
      result = c.compile(ast.get(i), discard || i < ast.argSize());
      if (result.type().kind() == CompiledType.Kind.NEVER) {
        return result;
      }
    }
    return to == ast.size() ? result : Operand.VOID;
  }

  /**
   * A compound expression with labels: the statements behind every label are a case of a
   * <code>switch</code> in a loop, and <code>Goto</code> selects the case and continues the loop.
   */
  private static Operand stateMachine(TypedCompiler c, IAST ast, Map<IExpr, Integer> positions,
      boolean discard) {
    String label = c.name("labels");
    String state = c.name("state");
    Exit exit = new Exit(label, discard ? null : c.newVariable("value"));
    c.labels.push(new Labels(label, state, positions));
    Block block = c.capture(() -> {
      int from = 1;
      for (int i = 1; i <= ast.size(); i++) {
        if (i < ast.size() && !positions.containsValue(i)) {
          continue;
        }
        int start = from;
        int end = i;
        c.emit("case " + (start == 1 ? 0 : start - 1) + ": {");
        Block part = c.capture(() -> {
          Operand value = sequence(c, ast, start, end, discard);
          if (end == ast.size()) {
            leave(c, exit, value);
          }
          return value;
        });
        c.emitBlock(part.text());
        c.emit("}");
        from = i + 1;
      }
      return Operand.VOID;
    });
    c.labels.pop();
    Operand result = declareResult(c, exit);
    c.emit("int " + state + " = 0;");
    c.emit(label + ": while (true) {");
    c.emitTick();
    c.emit("switch (" + state + ") {");
    c.emitBlock(block.text());
    c.emit("}");
    c.emit("break;");
    c.emit("}");
    return result;
  }

  private static Operand gotoLabel(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() == 1) {
      for (Labels labels : c.labels) {
        Integer position = labels.positions().get(ast.arg1());
        if (position != null) {
          c.emit(labels.state() + " = " + position + ";");
          return c.emitJump("continue " + labels.label() + ";");
        }
      }
    }
    throw notCompilable(ast);
  }

  // --- leaving a block with a value ---

  private static void leave(TypedCompiler c, Exit exit, Operand value) {
    CompiledType.Kind kind = value.type().kind();
    if (kind == CompiledType.Kind.VOID) {
      exit.isVoid = true;
    } else if (kind != CompiledType.Kind.NEVER && exit.result != null) {
      c.assign(exit.result, value);
    }
  }

  /** Declare the variable of an exit in front of the block, whose code was captured. */
  private static Operand declareResult(TypedCompiler c, Exit exit) {
    if (exit.result == null || exit.result.type == null) {
      return Operand.VOID;
    }
    if (exit.isVoid) {
      throw notCompilable("a branch without a value");
    }
    c.emitDeclaration(exit.result);
    return new Operand(exit.result.type, exit.result.name, true);
  }

  private static Operand jumpTo(TypedCompiler c, Exit exit, IAST ast) {
    if (exit == null) {
      throw notCompilable(ast);
    }
    if (ast.argSize() == 0) {
      exit.isVoid = true;
    } else {
      c.value(ast.arg1(), exit.result == null, exit);
    }
    return c.emitJump("break " + exit.label + ";");
  }

  private static Operand catchBlock(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() != 1) {
      throw notCompilable(ast);
    }
    Exit exit = new Exit(c.name("catch"), discard ? null : c.newVariable("caught"));
    c.catches.push(exit);
    Block block = c.capture(() -> c.value(ast.arg1(), discard, exit));
    c.catches.pop();
    Operand result = declareResult(c, exit);
    c.emit(exit.label + ": {");
    c.emitBlock(block.text());
    c.emit("}");
    return result;
  }

  // --- conditionals ---

  private static Operand ifThenElse(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 2 || ast.argSize() > 4) {
      throw notCompilable(ast);
    }
    return c.conditional(c.bool(ast.arg1()), () -> c.compile(ast.arg2(), discard),
        ast.argSize() == 2 ? null : () -> c.compile(ast.arg3(), discard), discard);
  }

  /** The value of a conditional without a branch which applies. */
  private static Operand noBranch(TypedCompiler c, boolean discard) {
    if (discard) {
      return Operand.VOID;
    }
    c.emit("CompiledMath.noValue();");
    return Operand.NEVER;
  }

  private static Operand which(TypedCompiler c, IAST ast, int i, boolean discard) {
    if (ast.argSize() == 0 || (ast.argSize() & 1) == 1) {
      throw notCompilable(ast);
    }
    if (i > ast.argSize()) {
      return noBranch(c, discard);
    }
    if (ast.get(i).isTrue()) {
      return c.compile(ast.get(i + 1), discard);
    }
    return c.conditional(c.bool(ast.get(i)), () -> c.compile(ast.get(i + 1), discard),
        () -> which(c, ast, i + 2, discard), discard);
  }

  private static Operand switchCase(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 3 || (ast.argSize() & 1) == 0) {
      throw notCompilable(ast);
    }
    Operand value = c.value(ast.arg1());
    boolean sideEffects = TypedCompiler.hasSideEffects(ast);
    return switchCase(c, ast, sideEffects ? c.snapshot(value) : c.atom(value), 2, discard);
  }

  private static Operand switchCase(TypedCompiler c, IAST ast, Operand value, int i,
      boolean discard) {
    if (i > ast.argSize()) {
      return noBranch(c, discard);
    }
    c.openScope();
    try {
      Operand condition = Patterns.matches(c, value, ast.get(i));
      if (condition.code().equals("true")) {
        return c.compile(ast.get(i + 1), discard);
      }
      return c.conditional(condition, () -> c.compile(ast.get(i + 1), discard),
          () -> switchCase(c, ast, value, i + 2, discard), discard);
    } finally {
      c.closeScope();
    }
  }

  private static Operand piecewise(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 1 || ast.argSize() > 2 || !ast.arg1().isList()) {
      throw notCompilable(ast);
    }
    return piecewise(c, ast, 1, discard);
  }

  private static Operand piecewise(TypedCompiler c, IAST ast, int i, boolean discard) {
    IAST cases = (IAST) ast.arg1();
    if (i > cases.argSize()) {
      return ast.argSize() == 2 ? c.compile(ast.arg2(), discard) : TypedCompiler.integer(0);
    }
    if (!cases.get(i).isList2()) {
      throw notCompilable(ast);
    }
    IAST pair = (IAST) cases.get(i);
    if (pair.arg2().isTrue()) {
      return c.compile(pair.arg1(), discard);
    }
    return c.conditional(c.bool(pair.arg2()), () -> c.compile(pair.arg1(), discard),
        () -> piecewise(c, ast, i + 1, discard), discard);
  }

  // --- loops ---

  private static void emitCondition(TypedCompiler c, IExpr condition) {
    if (!condition.isTrue()) {
      c.emit("if (!" + c.bool(condition).code() + ") {");
      c.emit("break;");
      c.emit("}");
    }
  }

  private static Operand whileLoop(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 1 || ast.argSize() > 2) {
      throw notCompilable(ast);
    }
    String label = c.name("while");
    c.loops.push(new Loop("break " + label + ";", "continue " + label + ";"));
    Block block = c.capture(() -> {
      emitCondition(c, ast.arg1());
      c.emitTick();
      return ast.argSize() == 2 ? c.compile(ast.arg2(), true) : Operand.VOID;
    });
    c.loops.pop();
    c.emit(label + ": while (true) {");
    c.emitBlock(block.text());
    c.emit("}");
    return Operand.VOID;
  }

  /** <code>For(start, test, step, body)</code>; <code>Continue</code> goes on with the step. */
  private static Operand forLoop(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 3 || ast.argSize() > 4) {
      throw notCompilable(ast);
    }
    c.compile(ast.arg1(), true);
    String label = c.name("for");
    String bodyLabel = c.name("body");
    c.loops.push(new Loop("break " + label + ";", "break " + bodyLabel + ";"));
    Block block = c.capture(() -> {
      emitCondition(c, ast.arg2());
      c.emitTick();
      if (ast.argSize() == 4) {
        Block body = c.capture(() -> c.compile(ast.arg4(), true));
        c.emit(bodyLabel + ": {");
        c.emitBlock(body.text());
        c.emit("}");
      }
      return c.compile(ast.arg3(), true);
    });
    c.loops.pop();
    c.emit(label + ": while (true) {");
    c.emitBlock(block.text());
    c.emit("}");
    return Operand.VOID;
  }

  private static Operand doLoop(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 2) {
      throw notCompilable(ast);
    }
    doLoop(c, ast, 2, c.name("do"));
    return Operand.VOID;
  }

  /** @param outer the label of the first loop, which <code>Break</code> leaves */
  private static void doLoop(TypedCompiler c, IAST ast, int i, String outer) {
    if (i > ast.argSize()) {
      c.compile(ast.arg1(), true);
      return;
    }
    Iterator iterator = Iterator.of(c, ast.get(i));
    String label = i == 2 ? outer : c.name("do");
    c.loops.push(new Loop("break " + outer + ";", "continue " + label + ";"));
    iterator.loop(c, label, index -> doLoop(c, ast, i + 1, outer));
    c.loops.pop();
  }

  // --- scopes ---

  private static Operand scope(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() != 2 || !ast.arg1().isList()) {
      throw notCompilable(ast);
    }
    IAST locals = (IAST) ast.arg1();
    // the initial values are evaluated outside of the scope
    List<Operand> values = new ArrayList<>();
    IExpr body = ast.arg2();
    boolean sideEffects = TypedCompiler.hasSideEffects(initialValues(locals));
    List<IExpr> functions = new ArrayList<>();
    for (int i = 1; i < locals.size(); i++) {
      IExpr local = locals.get(i);
      if (local.isSymbol()) {
        values.add(null);
      } else if (local.isAST(S.Set, 3) && local.first().isSymbol()) {
        if (local.second().isFunction()) {
          functions.add(local);
          values.add(null);
          continue;
        }
        Operand value = c.value(local.second());
        values.add(sideEffects ? c.snapshot(value) : value);
      } else {
        throw notCompilable(local);
      }
    }
    for (IExpr function : functions) {
      if (assigns(body, function.first())) {
        throw notCompilable(function);
      }
      body = F.subst(body, function.first(), function.second());
    }
    c.openScope();
    for (int i = 1; i < locals.size(); i++) {
      IExpr local = locals.get(i);
      if (local.isSymbol()) {
        c.declare((ISymbol) local);
      } else if (!functions.contains(local)) {
        c.declare((ISymbol) local.first(), values.get(i - 1));
      }
    }
    Operand result = c.compile(body, discard);
    c.closeScope();
    return result;
  }

  private static IExpr initialValues(IAST locals) {
    IExpr result = F.CEmptyList;
    for (int i = 1; i < locals.size(); i++) {
      if (locals.get(i).isAST(S.Set, 3)) {
        result = F.list(result, locals.get(i).second());
      }
    }
    return result;
  }

  /** Whether an expression assigns the symbol. */
  private static boolean assigns(IExpr expr, IExpr symbol) {
    return !expr.isFree(x -> x.isAST() && x.argSize() > 0 && x.first().equals(symbol)
        && TypedCompiler.hasSideEffects(x), false);
  }

  private static Operand with(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() != 2 || !ast.arg1().isList()) {
      throw notCompilable(ast);
    }
    IAST locals = (IAST) ast.arg1();
    IExpr body = ast.arg2();
    boolean sideEffects = TypedCompiler.hasSideEffects(ast);
    List<Operand> values = new ArrayList<>();
    List<ISymbol> symbols = new ArrayList<>();
    for (int i = 1; i < locals.size(); i++) {
      IExpr local = locals.get(i);
      if (!local.isAST(S.Set, 3) || !local.first().isSymbol()) {
        throw notCompilable(local);
      }
      if (local.second().isFunction()) {
        body = F.subst(body, local.first(), local.second());
        continue;
      }
      Operand value = c.value(local.second());
      values.add(sideEffects ? c.snapshot(value) : c.atom(value));
      symbols.add((ISymbol) local.first());
    }
    c.openScope();
    for (int i = 0; i < symbols.size(); i++) {
      c.bind(symbols.get(i), values.get(i));
    }
    Operand result = c.compile(body, discard);
    c.closeScope();
    return result;
  }

  // --- assignments ---

  private static Operand set(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() != 2) {
      throw notCompilable(ast);
    }
    IExpr lhs = ast.arg1();
    IExpr rhs = ast.arg2();
    if (lhs.isSymbol()) {
      Variable variable = c.variable(lhs);
      Operand result = c.assign(variable, c.value(rhs));
      return discard ? Operand.VOID : result;
    }
    if (lhs.isAST(S.Part) && lhs.argSize() >= 2) {
      Operand value = c.value(rhs);
      if (TypedCompiler.hasSideEffects(lhs)) {
        value = c.snapshot(value);
      }
      return setPart(c, (IAST) lhs, value, discard);
    }
    if (lhs.isList() && lhs.argSize() > 0) {
      if (!discard && TypedCompiler.hasSideEffects(lhs)) {
        // the value is read from the parts, whose indices would be computed again
        throw notCompilable(ast);
      }
      setList(c, (IAST) lhs, rhs);
      return discard ? Operand.VOID : c.value(lhs);
    }
    throw notCompilable(ast);
  }

  /** <code>{a, b} = {x, y}</code>, where the values are computed before the first assignment. */
  private static void setList(TypedCompiler c, IAST targets, IExpr rhs) {
    List<Operand> values = new ArrayList<>();
    if (rhs.isList()) {
      if (rhs.argSize() != targets.argSize()) {
        throw notCompilable(targets);
      }
      for (Operand value : c.values((IAST) rhs)) {
        values.add(c.snapshot(value));
      }
    } else {
      Operand list = c.tensor(rhs);
      c.emit("Tensors.requireLength(" + list.code() + ", " + targets.argSize() + ");");
      for (int i = 0; i < targets.argSize(); i++) {
        values.add(c.snapshot(c.item(list, Integer.toString(i), 1)));
      }
    }
    for (int i = 1; i < targets.size(); i++) {
      IExpr target = targets.get(i);
      Operand value = values.get(i - 1);
      if (target.isAST(S.Part) && target.argSize() >= 2) {
        setPart(c, (IAST) target, value, true);
      } else {
        c.assign(c.variable(target), value);
      }
    }
  }

  private static Operand setPart(TypedCompiler c, IAST part, Operand rhs, boolean discard) {
    Variable variable = c.variable(part.arg1());
    Operand tensor = c.read(variable);
    if (!tensor.type().isTensor()) {
      throw notCompilable(part);
    }
    c.requireNumeric(rhs);
    ElementType element = ElementType.widen(tensor.element(), rhs.element());
    if (element != tensor.element()) {
      c.widen(variable, tensor.type().withElement(element));
      tensor = c.read(variable);
    }
    Operand value = c.atom(c.convert(rhs, element));
    PartSpecification specification = PartSpecification.of(c, part, tensor.rank());
    if (value.rank() != 0 && value.rank() != specification.rank()) {
      throw notCompilable(part);
    }
    if (specification.isElement()) {
      c.emit(tensor.code() + ".data[" + specification.position(tensor) + "] = " + value.code()
          + ";");
    } else {
      c.emit("Tensors.setPart(" + tensor.code() + ", " + TypedCompiler.asTensor(value) + ", "
          + specification.source() + ");");
    }
    return discard ? Operand.VOID : value.shared();
  }

  /** The target of an assignment which reads and writes it. */
  private static IExpr target(IExpr lhs) {
    if (TypedCompiler.hasSideEffects(lhs)) {
      // p[[i++]] += x computes the index more than once
      throw notCompilable(lhs);
    }
    return lhs;
  }

  private static void registerOperator(IBuiltInSymbol symbol, BinaryOperator<IExpr> operator) {
    TypedCompiler.register(symbol,
        (c, ast, discard) -> {
          if (ast.argSize() != 2) {
            throw notCompilable(ast);
          }
          IExpr lhs = target(ast.arg1());
          return set(c, F.Set(lhs, operator.apply(lhs, ast.arg2())), discard);
        });
  }

  /** <code>x++</code> and its relatives. */
  private static void registerStep(IBuiltInSymbol symbol, int step, boolean returnsOldValue) {
    TypedCompiler.register(symbol,
        (c, ast, discard) -> {
          if (ast.argSize() != 1) {
            throw notCompilable(ast);
          }
          IExpr lhs = target(ast.arg1());
          Operand old = discard || !returnsOldValue ? null : c.snapshot(c.value(lhs));
          Operand result = set(c, F.Set(lhs, F.Plus(lhs, F.ZZ(step))), discard);
          return old == null ? result : old;
        });
  }
}
