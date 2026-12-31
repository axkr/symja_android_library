package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.FlatModel.Reaction;
import org.matheclipse.model.FlatModel.Relation;
import org.matheclipse.model.FlatModel.Variable;

/**
 * The parts of a model whose variables only get values when a clock ticks.
 *
 * <p>
 * The equations and variables which are connected without one of the {@link ClockOperators} between
 * them have the same clock. The clocks of parts which are connected by <code>subSample</code> and
 * the like follow from each other, and all of them become one event, which happens at each time when
 * one of these clocks ticks. The new values of the variables are the ones of a
 * {@link ClockFunction}.
 */
final class ClockedPartitions {

  /** Equations with the same clock and the variables in them. */
  static final class Partition {
    final List<Relation> equations = new ArrayList<>();
    /** The equations which replace the ones for the derivatives at the first tick, if possible. */
    final List<Relation> initialEquations = new ArrayList<>();
    /** The equations for a step of the method which integrates the derivatives. */
    final List<Relation> steps = new ArrayList<>();
    final Set<Variable> variables = new LinkedHashSet<>();
    /** The interval as a multiple of the one of the unit, <code>null</code> if it isn't known yet. */
    IRational interval = null;
    /** The time of the first tick, as a multiple of the interval of the unit. */
    IRational shift = null;
    /** The clocks which the equations give. */
    final List<Clock> clocks = new ArrayList<>();
    String solver = null;
    /** Whether the clock ticks at the numbers <code>first + i*period</code> of the event. */
    int period = 1;
    int first = 0;
    /** The time since the last tick, and whether there was none. */
    final ISymbol sinceLast = F.Dummy("interval");
    final ISymbol isFirst = F.Dummy("isFirst");
    /** The value of {@link #sinceLast}. */
    IExpr elapsed = null;
  }

  /**
   * A clock which doesn't depend on other ones.
   *
   * @param interval the time between two ticks, <code>null</code> for an event
   * @param condition the condition of the event
   * @param start the value of <code>interval()</code> at the first event
   */
  private record Clock(IExpr interval, IExpr condition, IExpr start) {
    boolean isPeriodic() {
      return interval != null && interval.isRealResult();
    }
  }

  /** The nodes <code>result</code> and <code>argument</code> of an operator between two clocks. */
  private record Conversion(int result, int argument, IAST operator) {
  }

  /** The heads for the inner form of <code>Clock(c, solverMethod)</code> and of the clock of an event. */
  private static final ISymbol SOLVER = F.Dummy("solver");
  private static final ISymbol EVENT = F.Dummy("event");

  private final FlatModel model;
  private final Map<Relation, IExpr> whens;
  private final EvalEngine engine;

  private final List<Relation> equations = new ArrayList<>();

  /** The union of the equations, by their numbers, and of the variables. */
  private final List<Integer> parents = new ArrayList<>();
  private final Map<Variable, Integer> nodes = new HashMap<>();
  private final Set<Integer> clocked = new HashSet<>();
  private final List<Conversion> conversions = new ArrayList<>();
  private final Map<Integer, List<Clock>> clocks = new HashMap<>();
  /** The values of an expression outside of the clocked parts, by the symbols for them. */
  private final Map<ISymbol, IExpr> samples = new LinkedHashMap<>();

  /** @param whens the clocks of the equations in <code>when</code> clauses, by these equations */
  ClockedPartitions(FlatModel model, Map<Relation, IExpr> whens, EvalEngine engine) {
    this.model = model;
    this.whens = whens;
    this.engine = engine;
  }

  /** Replace the clocked equations of the model by events. */
  void replace() {
    List<Relation> read = List.copyOf(model.equations);
    // the equations of a clause have the same clock
    Map<IExpr, Variable> clockVariables = new IdentityHashMap<>();
    Map<Integer, Variable> whenClocks = new HashMap<>();
    for (int i = 0; i < read.size(); i++) {
      IExpr clock = whens.get(read.get(i));
      if (clock != null) {
        whenClocks.put(i, clockVariables.computeIfAbsent(clock, x -> variableFor(chosen(x))));
      }
      equations.add(normal(read.get(i)));
    }
    model.reactions.replaceAll(
        branches -> branches.stream().map(r -> Simulation.map(r, this::normal)).toList());
    model.initialEquations.replaceAll(this::normal);
    equations.addAll(added);
    for (int i = 0; i < equations.size(); i++) {
      parents.add(i);
    }
    for (int i = 0; i < equations.size(); i++) {
      if (whenClocks.containsKey(i)) {
        mark(i);
        union(i, node(whenClocks.get(i)));
      }
      visit(equations.get(i).lhs(), i);
      visit(equations.get(i).rhs(), i);
    }
    model.reactions.forEach(branches -> branches.forEach(r -> Simulation.map(r, x -> {
      visitOutside(x);
      return x;
    })));
    List<Partition> partitions = partitions();
    for (List<Partition> base : bases(partitions)) {
      findClocks(base);
    }
  }

  // ------------------------------------------------------------------------------- operators

  /** The equations of the variables which stand for the arguments of operators. */
  private final List<Relation> added = new ArrayList<>();

  private Relation normal(Relation equation) {
    if (!ClockOperators.contains(equation.lhs()) && !ClockOperators.contains(equation.rhs())) {
      return equation;
    }
    return new Relation(normal(equation.lhs()), normal(equation.rhs()));
  }

  /** The expression without the branches whose conditions are false for the parameters. */
  private IExpr chosen(IExpr expr) {
    return FlatModel.replace(expr, x -> {
      if (x.isAST(S.If, 4)) {
        IExpr condition = model.decided(x.first());
        return condition.isTrue() ? chosen(x.second())
            : condition.isFalse() ? chosen(((IAST) x).arg3()) : F.NIL;
      }
      if (x.isAST(S.Piecewise, 3) && x.first().isListOfLists()) {
        for (IExpr branch : (IAST) x.first()) {
          IExpr condition = model.decided(branch.second());
          if (condition.isTrue()) {
            return chosen(branch.first());
          }
          if (!condition.isFalse()) {
            return F.NIL;
          }
        }
        return chosen(x.second());
      }
      return F.NIL;
    });
  }

  /** The expression in which the operators only have variables as their first arguments. */
  private IExpr normal(IExpr expr) {
    return ClockOperators.contains(expr) ? withVariables(chosen(expr)) : expr;
  }

  private IExpr withVariables(IExpr expr) {
    if (!expr.isAST() || model.variableOf(expr) != null) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (!ClockOperators.isOperator(ast)) {
      IASTMutable result = ast.copy();
      for (int i = 1; i < ast.size(); i++) {
        result.set(i, withVariables(ast.get(i)));
      }
      return result;
    }
    if (ast.isAST0()) {
      return ast;
    }
    IExpr first = withVariables(ast.arg1());
    if (ast.isAST(ClockOperators.CLOCK)) {
      if (model.isClock(first)) {
        return ast.argSize() == 1 ? first
            : F.binaryAST2(SOLVER, value(variableFor(first)), ast.arg2());
      }
      return FlatModel.isTruthValue(first)
          ? F.binaryAST2(EVENT, first, ast.argSize() == 1 ? F.C0 : ast.arg2())
          : F.unaryAST1(ClockOperators.CLOCK,
              ast.argSize() == 1 ? first : F.Divide(first, ast.arg2()));
    }
    boolean isTruthValue = FlatModel.isTruthValue(first)
        && !ast.isAST(ClockOperators.INTERVAL) && !ast.isAST(ClockOperators.FIRST_TICK);
    IExpr number = model.number(first);
    IASTMutable result;
    if (ast.isAST(ClockOperators.SAMPLED)) {
      // the derivative belongs to the part without a clock, as the value of a variable there
      boolean hasDerivative = !number.isFree(x -> differentiated(x) != null, false);
      result = ast.setAtCopy(1, hasDerivative ? value(variableFor(number)) : number);
      if (ast.argSize() == 2) {
        result.set(2, value(variableFor(withVariables(ast.arg2()))));
      }
    } else if (number.isFree(x -> model.variableOf(x) != null, false)
        && !ClockOperators.contains(number)) {
      // the value of a parameter
      return first;
    } else {
      result = ast.setAtCopy(1, value(variableFor(number)));
    }
    return isTruthValue ? F.Greater(result, F.C1D2) : result;
  }

  private IExpr value(Variable variable) {
    return model.valueOf(variable);
  }

  /** The variable with this value, which may be a new one. */
  private Variable variableFor(IExpr value) {
    Variable variable = model.variableOf(value);
    return variable != null ? variable : variable(value);
  }

  private Variable variable(IExpr value) {
    boolean isClock = model.isClock(value) || value.isAST(EVENT) || value.isAST(SOLVER);
    Variable variable = model.addHidden(isClock ? "clock" : "clocked",
        isClock ? "Clock" : value.isAST(S.Boole) ? "Boolean" : "Real");
    added.add(new Relation(value(variable), withVariables(value)));
    return variable;
  }

  // ------------------------------------------------------------------------------ partitions

  private int root(int node) {
    int result = node;
    while (parents.get(result) != result) {
      parents.set(result, parents.get(parents.get(result)));
      result = parents.get(result);
    }
    return result;
  }

  private void union(int a, int b) {
    parents.set(root(a), root(b));
  }

  private int node(Variable variable) {
    return nodes.computeIfAbsent(variable, v -> {
      parents.add(parents.size());
      if (v.isClock()) {
        clocked.add(parents.size() - 1);
      }
      return parents.size() - 1;
    });
  }

  private void mark(int node) {
    clocked.add(node);
  }

  /** The variable whose derivative an expression is, or <code>null</code>. */
  private Variable differentiated(IExpr expr) {
    return expr.isAST1() && expr.head().isAST1() && expr.head().head().isAST(S.Derivative, 2)
        ? model.variableOf(F.unaryAST1(expr.head().first(), expr.first()))
        : null;
  }

  /** Find out what an equation has to do with the clocks of the variables in it. */
  private void visit(IExpr expr, int node) {
    Variable variable = model.variableOf(expr);
    if (variable == null) {
      variable = differentiated(expr);
    }
    if (variable != null) {
      if (!variable.isHeld) {
        union(node, node(variable));
      }
      return;
    }
    if (!expr.isAST()) {
      return;
    }
    IAST ast = (IAST) expr;
    if (ast.isAST(ClockOperators.HOLD)) {
      mark(node(model.variableOf(ast.arg1())));
      return;
    }
    boolean isConversion = ClockOperators.CONVERSIONS.contains(ast.head()) || ast.isAST(SOLVER);
    if (isConversion) {
      int argument = node(model.variableOf(ast.arg1()));
      mark(node);
      mark(argument);
      conversions.add(new Conversion(node, argument, ast));
      return;
    }
    if (ast.isAST(ClockOperators.SAMPLED)) {
      mark(node);
      visitOutside(ast.arg1());
      if (ast.argSize() == 2) {
        union(node, node(model.variableOf(ast.arg2())));
      }
      return;
    }
    if (ast.isAST(EVENT)) {
      mark(node);
      visitOutside(ast.arg1());
      clocks.computeIfAbsent(node, x -> new ArrayList<>())
          .add(new Clock(null, held(ast.arg1()), ast.arg2()));
      return;
    }
    if (ClockOperators.isOperator(ast)) {
      mark(node);
      if (ast.isAST(ClockOperators.CLOCK, 2)) {
        IExpr interval = ast.arg1();
        if (interval.isFree(x -> model.variableOf(x) != null, false)) {
          interval = model.knownValue(interval);
          if (interval.isNegativeResult() || !interval.isRealResult()) {
            throw FlatModel.unsupported("not the interval of a clock: " + interval);
          }
        }
        if (!interval.isZero()) {
          clocks.computeIfAbsent(node, x -> new ArrayList<>())
              .add(new Clock(interval, null, null));
        }
      }
    }
    for (IExpr argument : ast) {
      visit(argument, node);
    }
  }

  /** Mark the clocked variables whose last values an expression without a clock uses. */
  private void visitOutside(IExpr expr) {
    if (!ClockOperators.contains(expr)) {
      return;
    }
    IAST ast = (IAST) expr;
    if (ast.isAST(ClockOperators.HOLD)) {
      mark(node(model.variableOf(ast.arg1())));
      return;
    }
    if (ClockOperators.isOperator(ast)) {
      throw FlatModel.unsupported("a part of " + model.name + " without a clock uses "
          + ast.head() + ": " + expr);
    }
    for (IExpr argument : ast) {
      visitOutside(argument);
    }
  }

  /** The expression with the last values of the clocked variables. */
  private static IExpr held(IExpr expr) {
    return F.subst(expr, x -> x.isAST(ClockOperators.HOLD, 2) ? x.first() : F.NIL);
  }

  private static Relation held(Relation relation) {
    return new Relation(held(relation.lhs()), held(relation.rhs()));
  }

  /** The clocked parts by the roots of their nodes. */
  private final Map<Integer, Partition> byRoot = new LinkedHashMap<>();

  private Partition partition(int node) {
    return byRoot.get(root(node));
  }

  private boolean isClockEquation(Relation equation) {
    for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
      Variable variable = model.variableOf(side);
      if (variable != null && variable.isClock()) {
        return true;
      }
    }
    return false;
  }

  /** Move the clocked equations of the model into partitions. */
  private List<Partition> partitions() {
    clocked.forEach(node -> byRoot.computeIfAbsent(root(node), x -> new Partition()));
    model.equations.clear();
    for (int i = 0; i < equations.size(); i++) {
      Partition partition = partition(i);
      if (partition == null) {
        model.equations.add(held(equations.get(i)));
      } else if (!isClockEquation(equations.get(i))) {
        partition.equations.add(equations.get(i));
      }
    }
    clocks.forEach((node, list) -> partition(node).clocks.addAll(list));
    nodes.forEach((variable, node) -> {
      Partition partition = partition(node);
      if (partition != null && !variable.isClock() && !variable.isInput) {
        partition.variables.add(variable);
      }
    });
    model.variables.values().stream().filter(Variable::isClock).toList().forEach(model::remove);
    model.reactions.replaceAll(
        branches -> branches.stream().map(r -> Simulation.map(r, ClockedPartitions::held)).toList());
    for (List<Reaction> branches : model.reactions) {
      for (Reaction reaction : branches) {
        reaction.assignments().forEach(a -> checkUnclocked(a.lhs()));
        reaction.reinits().forEach(a -> checkUnclocked(a.lhs()));
      }
    }
    for (Relation equation : List.copyOf(model.initialEquations)) {
      Set<Partition> used = new HashSet<>();
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        side.has(x -> {
          Variable variable = model.variableOf(x) != null ? model.variableOf(x) : differentiated(x);
          Integer node = variable == null ? null : nodes.get(variable);
          if (node != null && partition(node) != null) {
            used.add(partition(node));
          }
          return false;
        }, true);
      }
      if (!used.isEmpty()) {
        model.initialEquations.remove(equation);
        used.iterator().next().initialEquations.add(equation);
      }
    }
    model.initialEquations.replaceAll(ClockedPartitions::held);
    return new ArrayList<>(byRoot.values());
  }

  private void checkUnclocked(IExpr value) {
    Variable variable = model.variableOf(value);
    if (variable != null && nodes.containsKey(variable)
        && partition(nodes.get(variable)) != null) {
      throw FlatModel.unsupported("an event of " + model.name
          + " without a clock changes the clocked variable " + variable.name);
    }
  }

  /** The partitions whose clocks depend on each other. */
  private List<List<Partition>> bases(List<Partition> partitions) {
    List<List<Partition>> result = new ArrayList<>();
    Set<Partition> known = new HashSet<>();
    for (Partition partition : partitions) {
      if (!known.add(partition)) {
        continue;
      }
      List<Partition> base = new ArrayList<>();
      Deque<Partition> open = new ArrayDeque<>(List.of(partition));
      while (!open.isEmpty()) {
        Partition next = open.pop();
        base.add(next);
        for (Conversion conversion : conversions) {
          Partition a = partition(conversion.result);
          Partition b = partition(conversion.argument);
          if (a == next && known.add(b)) {
            open.push(b);
          } else if (b == next && known.add(a)) {
            open.push(a);
          }
        }
      }
      result.add(base);
    }
    return result;
  }

  // ----------------------------------------------------------------------------------- clocks

  /** The greatest difference of the ratio of two intervals from a fraction. */
  private static final double RATIO = 1.0e-10;

  private IRational rational(IExpr value) {
    IExpr known = model.knownValue(value);
    if (!known.isRealResult()) {
      throw FlatModel.unsupported("not a factor of a clock: " + value);
    }
    return known.isRational() ? (IRational) known : F.fraction(known.evalf(), RATIO);
  }

  /** Find the times when the clocks of parts which depend on each other tick, and add the event. */
  private void findClocks(List<Partition> base) {
    List<Conversion> own = conversions.stream().filter(c -> base.contains(partition(c.result)))
        .toList();
    Clock unit = null;
    for (boolean isPeriodic : new boolean[] {false, true}) {
      for (Partition partition : base) {
        for (Clock clock : partition.clocks) {
          if (clock.isPeriodic() != isPeriodic) {
            continue;
          }
          if (unit == null) {
            unit = clock;
            partition.interval = F.C1;
            partition.shift = F.C0;
          } else if (!unit.isPeriodic() && !unit.equals(clock)) {
            throw FlatModel.unsupported(
                "different clocks in " + model.name + ", which depend on each other");
          } else if (partition.interval == null) {
            partition.interval = unit.equals(clock) ? F.C1
                : rational(F.Divide(clock.interval, unit.interval));
            partition.shift = F.C0;
          }
        }
      }
    }
    if (unit == null) {
      base.get(0).interval = F.C1;
      base.get(0).shift = F.C0;
    }
    propagate(own);
    if (unit == null) {
      // the fastest clock has the interval of one second
      IRational least = base.stream().map(p -> p.interval).min((a, b) -> a.compareTo(b)).get();
      unit = new Clock(least.inverse(), null, null);
    }
    for (Partition partition : base) {
      for (Clock clock : partition.clocks) {
        if (clock.isPeriodic() && !isSame(partition.interval,
            rational(F.Divide(clock.interval, unit.interval)))) {
          throw FlatModel.unsupported("two clocks of " + model.name
              + " for the same variables have different intervals");
        }
      }
    }
    schedule(base, unit);
    findSolvers(base, own);
    new Tick(base, unit).add();
  }

  private static boolean isSame(IRational a, IRational b) {
    return Math.abs(a.evalf() / b.evalf() - 1.0) <= RATIO;
  }

  private static boolean isEqual(IRational a, IRational b) {
    return a.subtract(b).isZero();
  }

  /** Find the clocks which follow from the known ones. A factor which nothing gives is one. */
  private void propagate(List<Conversion> own) {
    boolean isGuess = false;
    boolean isOpen = true;
    while (isOpen) {
      engine.checkTimeLimit();
      isOpen = false;
      boolean isChanged = false;
      for (Conversion conversion : own) {
        Partition result = partition(conversion.result);
        Partition argument = partition(conversion.argument);
        if ((result.interval == null) == (argument.interval == null)) {
          isOpen |= result.interval == null;
          continue;
        }
        IAST operator = conversion.operator;
        boolean isScaled =
            operator.isAST(ClockOperators.SUB) || operator.isAST(ClockOperators.SUPER);
        IRational factor = isScaled ? rational(operator.arg2()) : F.C1;
        if (factor.isZero() || operator.isAST(ClockOperators.NO_CLOCK)) {
          if (!isGuess) {
            isOpen = true;
            continue;
          }
          factor = F.C1;
          isGuess = false;
        }
        if (operator.isAST(ClockOperators.SUPER)) {
          factor = factor.inverse();
        }
        IRational delay = delay(operator);
        if (result.interval == null) {
          result.interval = argument.interval.multiply(factor);
          result.shift = argument.shift.add(delay.multiply(argument.interval));
        } else {
          argument.interval = result.interval.divideBy(factor);
          argument.shift = result.shift.subtract(delay.multiply(argument.interval));
        }
        isChanged = true;
      }
      if (isOpen && !isChanged) {
        if (isGuess) {
          throw FlatModel.unsupported("the clocks of " + model.name + " aren't known");
        }
        isGuess = true;
      }
    }
    for (Conversion conversion : own) {
      check(conversion);
    }
  }

  /** The time by which an operator shifts a clock, as a part of its interval. */
  private IRational delay(IAST operator) {
    boolean isBack = operator.isAST(ClockOperators.BACK);
    if (!isBack && !operator.isAST(ClockOperators.SHIFT)) {
      return F.C0;
    }
    IRational delay = rational(F.Divide(operator.arg2(), operator.arg3()));
    return isBack ? delay.negate() : delay;
  }

  private void check(Conversion conversion) {
    Partition result = partition(conversion.result);
    Partition argument = partition(conversion.argument);
    IAST operator = conversion.operator;
    if (operator.isAST(ClockOperators.NO_CLOCK)) {
      return;
    }
    IRational ratio = operator.isAST(ClockOperators.SUPER)
        ? argument.interval.divideBy(result.interval)
        : result.interval.divideBy(argument.interval);
    boolean isScaled = operator.isAST(ClockOperators.SUB) || operator.isAST(ClockOperators.SUPER);
    IRational factor = isScaled ? rational(operator.arg2()) : F.C1;
    boolean isPossible = factor.isZero() ? ratio.normalize().isInteger() : isEqual(ratio, factor);
    IRational shift = argument.shift.add(delay(operator).multiply(argument.interval));
    if (!isPossible || !isEqual(result.shift, shift)) {
      throw FlatModel.unsupported("the clocks of " + model.name + " contradict each other in "
          + operator);
    }
  }

  /** The interval of the event and its first time, as multiples of the ones of the unit. */
  private IRational step;
  private IRational start;

  /** Find the numbers of the events at which each clock ticks. */
  private void schedule(List<Partition> base, Clock unit) {
    step = base.get(0).interval;
    start = base.get(0).shift;
    for (Partition partition : base) {
      if (partition.shift.isNegative()) {
        throw FlatModel.unsupported("a clock of " + model.name + " ticks before the start");
      }
      start = start.min(partition.shift);
      step = step.gcd(partition.interval);
    }
    for (Partition partition : base) {
      IRational later = partition.shift.subtract(base.get(0).shift);
      if (!later.isZero()) {
        step = step.gcd(later.abs());
      }
    }
    if (!unit.isPeriodic()) {
      // the event itself has the numbers 0, 1, 2, ...
      if (base.stream().anyMatch(p -> !p.shift.normalize().isInteger()
          || !p.interval.normalize().isInteger())) {
        throw FlatModel.unsupported("a clock of " + model.name
            + " ticks between the events of another clock, whose times aren't known before");
      }
      step = F.C1;
      start = F.C0;
    }
    for (Partition partition : base) {
      partition.period = integer(partition.interval.divideBy(step));
      partition.first = integer(partition.shift.subtract(start).divideBy(step));
    }
  }

  private int integer(IRational value) {
    int result = value.normalize().toIntDefault();
    if (F.isNotPresent(result)) {
      throw FlatModel.unsupported("the intervals of the clocks of " + model.name
          + " are too different");
    }
    return result;
  }

  /** Find the methods which integrate the derivatives; a part without one takes it from others. */
  private void findSolvers(List<Partition> base, List<Conversion> own) {
    for (Conversion conversion : own) {
      if (conversion.operator.isAST(SOLVER)) {
        String method = model.knownValue(conversion.operator.arg2()).toString();
        Partition partition = partition(conversion.result);
        if (method.isEmpty()) {
          continue;
        }
        if (partition.solver != null && !partition.solver.equals(method)) {
          throw FlatModel.unsupported("different methods for the same variables of " + model.name
              + ": " + partition.solver + " and " + method);
        }
        partition.solver = method;
      }
    }
    boolean isChanged = true;
    while (isChanged) {
      isChanged = false;
      for (Conversion conversion : own) {
        Partition a = partition(conversion.result);
        Partition b = partition(conversion.argument);
        if (conversion.operator.isAST(SOLVER) || (a.solver == null) == (b.solver == null)) {
          continue;
        }
        if (a.solver == null) {
          a.solver = b.solver;
        } else {
          b.solver = a.solver;
        }
        isChanged = true;
      }
    }
  }

  // ------------------------------------------------------------------------------- the event

  /** The event for the ticks of clocks which depend on each other. */
  private final class Tick {
    private final List<Partition> base;
    private final Clock unit;
    /** The equal variables of which only one is computed. */
    private final Map<IExpr, IExpr> same = new HashMap<>();
    private final Set<Variable> all = new LinkedHashSet<>();

    Tick(List<Partition> base, Clock unit) {
      this.base = base;
      this.unit = unit;
    }

    void add() {
      for (Partition partition : base) {
        findSame(partition);
        all.addAll(partition.variables);
      }
      base.removeIf(partition -> partition.variables.isEmpty() && partition.equations.isEmpty());
      if (base.isEmpty()) {
        return;
      }
      for (Partition partition : base) {
        discretize(partition);
        partition.equations.replaceAll(this::local);
        partition.steps.replaceAll(this::local);
        partition.initialEquations.replaceAll(this::local);
        findElapsed(partition);
      }
      IExpr condition;
      if (unit.condition != null) {
        condition = model.triggers(unit.condition);
      } else if (unit.isPeriodic()) {
        condition = F.binaryAST2(FlatModel.SAMPLE,
            F.Plus(FlatModel.START_TIME, engine.evaluate(F.Times(start, unit.interval))),
            engine.evaluate(F.Times(step, unit.interval)));
      } else {
        condition = nextTick();
      }
      Variable count = model.addHidden("ticks", "Integer");
      count.start = F.CN1;
      count.isFixed = true;
      base.forEach(partition -> all.addAll(partition.variables));
      ClockFunction function =
          new ClockFunction(model, base, count, List.copyOf(all), samples, engine);
      List<Relation> assignments = new ArrayList<>();
      assignments.add(new Relation(value(count),
          F.Plus(F.unaryAST1(FlatModel.PRE, value(count)), F.C1)));
      assignments.addAll(function.assignments());
      model.reactions.add(List.of(new Reaction(condition, assignments, List.of(), false)));
    }

    /** The equations <code>a = b</code> of connected variables hold at any time. */
    private void findSame(Partition partition) {
      partition.equations.removeIf(equation -> {
        Variable a = model.variableOf(representative(equation.lhs()));
        Variable b = model.variableOf(representative(equation.rhs()));
        if (a == null || b == null || a == b || a.isInput || b.isInput || a.isHeld || b.isHeld
            || a.isInteger() != b.isInteger() || a.isFixed != b.isFixed
            || !Objects.equals(a.start, b.start)) {
          return false;
        }
        same.put(value(a), value(b));
        partition.variables.remove(a);
        model.equations.add(new Relation(value(a), value(b)));
        return true;
      });
    }

    private IExpr representative(IExpr value) {
      IExpr result = value;
      while (same.containsKey(result)) {
        result = same.get(result);
      }
      return result;
    }

    private Relation local(Relation equation) {
      return new Relation(local(equation.lhs()), local(equation.rhs()));
    }

    /**
     * An expression with the new values <code>x(t)</code> of the variables and the ones
     * <code>pre(x)</code> before the tick.
     */
    private IExpr local(IExpr expr) {
      return FlatModel.replace(expr, x -> {
        if (same.containsKey(x)) {
          return representative(x);
        }
        if (model.variableOf(x) != null) {
          return x;
        }
        if (!ClockOperators.isOperator(x)) {
          return F.NIL;
        }
        if (x.isAST(ClockOperators.SAMPLED)) {
          return sample(x.first());
        }
        if (x.isAST(ClockOperators.INTERVAL) || x.isAST(ClockOperators.FIRST_TICK)) {
          Partition partition = partitionOf(expr, x);
          return x.isAST(ClockOperators.INTERVAL) ? partition.sinceLast
              : F.Greater(partition.isFirst, F.C1D2);
        }
        IExpr value = representative(x.first());
        return x.isAST(ClockOperators.PREVIOUS) ? F.unaryAST1(FlatModel.PRE, value) : value;
      });
    }

    private Partition current;

    private Partition partitionOf(IExpr expr, IExpr operator) {
      if (operator.isAST0()) {
        return current;
      }
      return partition(nodes.get(model.variableOf(operator.first())));
    }

    /** The symbol for the value of an expression without a clock at the time of the tick. */
    private IExpr sample(IExpr expr) {
      IExpr value = held(expr);
      if (value.isFree(x -> model.variableOf(x) != null || x.equals(model.time), false)) {
        return value;
      }
      for (Map.Entry<ISymbol, IExpr> entry : samples.entrySet()) {
        if (entry.getValue().equals(value)) {
          return entry.getKey();
        }
      }
      ISymbol symbol = F.Dummy("sample" + samples.size());
      samples.put(symbol, unit.condition == null ? F.unaryAST1(FlatModel.PRE, value)
          : F.subst(value, x -> {
            Variable variable = model.variableOf(x);
            return variable == null ? F.NIL
                : isDiscrete(variable) && !dependsOnThis(variable) ? x
                    : F.unaryAST1(FlatModel.PRE, x);
          }));
      return symbol;
    }

    /** An event sees the values which events at the same time gave to these variables. */
    private boolean isDiscrete(Variable variable) {
      IExpr value = value(variable);
      return variable.isInteger() || model.reactions.stream().flatMap(List::stream)
          .flatMap(r -> r.assignments().stream()).anyMatch(a -> a.lhs().equals(value));
    }

    /** Whether the equations of a variable without a clock lead to one of this event. */
    private boolean dependsOnThis(Variable variable) {
      Set<Variable> seen = new HashSet<>();
      Deque<Variable> open = new ArrayDeque<>(List.of(variable));
      while (!open.isEmpty()) {
        Variable next = open.pop();
        if (all.contains(next)) {
          return true;
        }
        if (!seen.add(next)) {
          continue;
        }
        IExpr value = value(next);
        for (Relation equation : model.equations) {
          if (equation.lhs().equals(value) || equation.rhs().equals(value)) {
            for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
              side.has(x -> {
                if (model.variableOf(x) != null) {
                  open.push(model.variableOf(x));
                }
                return false;
              }, false);
            }
          }
        }
      }
      return false;
    }

    /** The variable whose value is the time of the last tick, if it is needed. */
    private void findElapsed(Partition partition) {
      if (unit.isPeriodic()) {
        partition.elapsed = engine.evaluate(F.Times(partition.interval, unit.interval));
        return;
      }
      boolean isNeeded = base.stream().flatMap(p -> Stream
          .of(p.equations, p.steps, p.initialEquations).flatMap(List::stream))
          .anyMatch(e -> !e.lhs().isFree(partition.sinceLast)
              || !e.rhs().isFree(partition.sinceLast));
      if (!isNeeded) {
        partition.elapsed = F.C0;
        return;
      }
      Variable last = hidden(partition, "lastTick");
      partition.equations.add(new Relation(value(last), model.time));
      IExpr first = unit.condition != null ? model.knownValue(unit.start)
          : before(local(unit.interval));
      partition.elapsed = F.If(F.Greater(partition.isFirst, F.C1D2), first,
          F.Subtract(model.time, F.unaryAST1(FlatModel.PRE, value(last))));
    }

    /** An expression with the values before the tick. */
    private IExpr before(IExpr expr) {
      return FlatModel.replace(expr, x -> x.isAST(FlatModel.PRE, 2) ? x
          : model.variableOf(x) != null ? F.unaryAST1(FlatModel.PRE, x) : F.NIL);
    }

    private Variable hidden(Partition partition, String id) {
      Variable variable = model.addHidden(id, "Real");
      partition.variables.add(variable);
      return variable;
    }

    /** The condition of a clock whose interval is the value of clocked variables. */
    private IExpr nextTick() {
      Partition partition =
          base.stream().filter(p -> p.clocks.contains(unit)).findFirst().orElse(base.get(0));
      Variable next = hidden(partition, "nextTick");
      next.start = FlatModel.START_TIME;
      partition.equations
          .add(new Relation(value(next), F.Plus(model.time, local(unit.interval))));
      return F.List(FlatModel.INITIAL, F.GreaterEqual(model.time, value(next)));
    }

    // ------------------------------------------------------------------------ derivatives

    /** Replace the derivatives by variables, and add the equations of the integration method. */
    private void discretize(Partition partition) {
      current = partition;
      Map<IExpr, Variable> rates = new LinkedHashMap<>();
      Map<Variable, Variable> byState = new LinkedHashMap<>();
      for (List<Relation> list : List.of(partition.equations, partition.initialEquations)) {
        list.replaceAll(equation -> {
          return new Relation(withRates(partition, equation.lhs(), rates, byState),
              withRates(partition, equation.rhs(), rates, byState));
        });
      }
      if (byState.isEmpty()) {
        return;
      }
      if (partition.solver == null) {
        throw FlatModel.unsupported("a clocked part of " + model.name + " with the derivative of "
            + byState.keySet().iterator().next().name + " has no solver method");
      }
      variablesOfStages = List.copyOf(partition.variables);
      equationsOfStages = List.copyOf(partition.equations);
      IExpr h = F.If(F.Greater(partition.isFirst, F.C1D2), F.C0, partition.sinceLast);
      switch (partition.solver) {
        case "ExplicitEuler" -> byState.forEach((x, rate) -> partition.steps
            .add(step(x, F.Times(h, before(value(rate))))));
        case "ImplicitEuler" -> byState
            .forEach((x, rate) -> partition.steps.add(step(x, F.Times(h, value(rate)))));
        case "ExplicitMidPoint2" -> {
          Map<Variable, IExpr> middle = stage(partition, byState, F.Times(F.C1D2, h),
              null, F.C1D2);
          byState.forEach((x, rate) -> partition.steps.add(step(x, F.Times(h, middle.get(x)))));
        }
        case "ExplicitRungeKutta4" -> {
          Map<Variable, IExpr> second =
              stage(partition, byState, F.Times(F.C1D2, h), null, F.C1D2);
          Map<Variable, IExpr> third =
              stage(partition, byState, F.Times(F.C1D2, h), second, F.C1D2);
          Map<Variable, IExpr> last = stage(partition, byState, h, third, F.C1);
          byState.forEach((x, rate) -> partition.steps.add(step(x,
              F.Times(F.QQ(1, 6), h, F.Plus(before(value(rate)), F.Times(F.C2, second.get(x)),
                  F.Times(F.C2, third.get(x)), last.get(x))))));
        }
        // the environment chooses the method for "External"
        case "ImplicitTrapezoid", "External" -> byState.forEach((x, rate) -> partition.steps
            .add(step(x, F.Times(F.C1D2, h, F.Plus(value(rate), before(value(rate)))))));
        default -> throw FlatModel.unsupported("not a solver method: " + partition.solver);
      }
    }

    private Relation step(Variable state, IExpr change) {
      return new Relation(value(state), F.Plus(before(value(state)), change));
    }

    private IExpr withRates(Partition partition, IExpr expr, Map<IExpr, Variable> rates,
        Map<Variable, Variable> byState) {
      return FlatModel.replace(expr, x -> {
        Variable state = differentiated(x);
        if (state == null) {
          return F.NIL;
        }
        IExpr value = representative(value(state));
        return value(rates.computeIfAbsent(value, v -> {
          Variable rate = hidden(partition, "rate");
          byState.put(model.variableOf(value), rate);
          return rate;
        }));
      });
    }

    /**
     * The derivatives between two ticks, for which the equations of the partition are repeated.
     *
     * @param step the time since the last tick
     * @param slopes the derivatives with which the states go on from the last tick,
     *        <code>null</code> for the ones there
     * @param weight the weight of the new samples, the other ones are the last ones
     */
    private Map<Variable, IExpr> stage(Partition partition, Map<Variable, Variable> byState,
        IExpr step, Map<Variable, IExpr> slopes, IExpr weight) {
      Map<IExpr, IExpr> copies = new HashMap<>();
      byState.forEach((x, rate) -> copies.put(value(x), F.Plus(before(value(x)),
          F.Times(step, slopes == null ? before(value(rate)) : slopes.get(x)))));
      Map<Variable, IExpr> result = new HashMap<>();
      for (Variable variable : variablesOfStages) {
        if (!copies.containsKey(value(variable))) {
          Variable copy = hidden(partition, "stage");
          copies.put(value(variable), value(copy));
        }
      }
      byState.forEach((x, rate) -> result.put(x, copies.get(value(rate))));
      IExpr rest = F.If(F.Greater(partition.isFirst, F.C1D2), F.C0, F.Subtract(F.C1, weight));
      for (Relation equation : equationsOfStages) {
        partition.equations.add(new Relation(copied(partition, equation.lhs(), copies, rest),
            copied(partition, equation.rhs(), copies, rest)));
      }
      return result;
    }

    /** The equations of a partition which are repeated, and the variables in them. */
    private List<Relation> equationsOfStages;
    private List<Variable> variablesOfStages;

    /** The variables with the samples at the last tick. */
    private final Map<IExpr, Variable> kept = new HashMap<>();

    private IExpr copied(Partition partition, IExpr expr, Map<IExpr, IExpr> copies, IExpr rest) {
      return FlatModel.replace(expr, x -> {
        if (copies.containsKey(x)) {
          return copies.get(x);
        }
        if (x.isAST(ClockOperators.PREVIOUS)) {
          return x;
        }
        if (x.isAST(ClockOperators.SAMPLED) || ClockOperators.CONVERSIONS.contains(x.head())) {
          IExpr now = local(x);
          Variable last = kept.computeIfAbsent(x, y -> {
            Variable variable = hidden(partition, "lastSample");
            partition.equations.add(new Relation(value(variable), now));
            return variable;
          });
          return F.Plus(now, F.Times(rest, F.Subtract(before(value(last)), now)));
        }
        return F.NIL;
      });
    }
  }
}
