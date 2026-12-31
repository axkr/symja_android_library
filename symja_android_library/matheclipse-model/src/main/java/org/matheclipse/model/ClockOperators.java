package org.matheclipse.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The operators for clocks, such as <code>previous(x)</code> and <code>subSample(u, 2)</code>, as
 * expressions which {@link ClockedPartitions} replaces before the simulation.
 */
final class ClockOperators {

  /** The clock <code>Clock(interval, resolution)</code>, or an inferred one without arguments. */
  static final ISymbol CLOCK = F.Dummy("Clock");
  /** The value of an expression when the clock ticks, with the clock as an optional argument. */
  static final ISymbol SAMPLED = F.Dummy("sample");
  static final ISymbol HOLD = F.Dummy("hold");
  static final ISymbol PREVIOUS = F.Dummy("previous");
  /** The factor <code>0</code> has to be inferred. */
  static final ISymbol SUB = F.Dummy("subSample");
  static final ISymbol SUPER = F.Dummy("superSample");
  static final ISymbol SHIFT = F.Dummy("shiftSample");
  static final ISymbol BACK = F.Dummy("backSample");
  static final ISymbol NO_CLOCK = F.Dummy("noClock");
  static final ISymbol INTERVAL = F.Dummy("interval");
  static final ISymbol FIRST_TICK = F.Dummy("firstTick");

  private static final Map<String, ISymbol> OPERATORS =
      Map.ofEntries(Map.entry("Clock", CLOCK), Map.entry("sample", SAMPLED),
          Map.entry("hold", HOLD), Map.entry("previous", PREVIOUS), Map.entry("subSample", SUB),
          Map.entry("superSample", SUPER), Map.entry("shiftSample", SHIFT),
          Map.entry("backSample", BACK), Map.entry("noClock", NO_CLOCK),
          Map.entry("interval", INTERVAL), Map.entry("firstTick", FIRST_TICK));

  /** The operators whose value has the clock of the equation and another one than the argument. */
  static final Set<ISymbol> CONVERSIONS = Set.of(SUB, SUPER, SHIFT, BACK, NO_CLOCK);

  /** The positions of the arguments with a name. */
  private static final Map<String, Integer> POSITIONS = Map.ofEntries(Map.entry("u", 1),
      Map.entry("y", 1), Map.entry("clock", 2), Map.entry("factor", 2),
      Map.entry("shiftCounter", 2), Map.entry("backCounter", 2), Map.entry("resolution", 3),
      Map.entry("c", 1), Map.entry("solverMethod", 2), Map.entry("interval", 1),
      Map.entry("intervalCounter", 1), Map.entry("condition", 1), Map.entry("startInterval", 2));

  private ClockOperators() {}

  /** Whether one of the operators has this name. */
  static boolean isName(String name) {
    return OPERATORS.containsKey(name);
  }

  /**
   * The expression for the call of an operator.
   *
   * @return <code>null</code> if it isn't one, or if it is <code>sample</code> with two arguments
   *         without a name, whose second one may be an interval
   */
  static IExpr of(String name, List<IExpr> arguments, Map<String, IExpr> named) {
    ISymbol head = OPERATORS.get(name);
    if (head == null || head.equals(SAMPLED) && arguments.size() == 2) {
      return null;
    }
    Map<Integer, IExpr> values = new HashMap<>();
    for (int i = 0; i < arguments.size(); i++) {
      values.put(i + 1, arguments.get(i));
    }
    named.forEach((key, value) -> {
      Integer position = POSITIONS.get(key);
      if (position != null && head.equals(CLOCK) && key.equals("resolution")) {
        position = 2;
      }
      if (position == null || values.put(position, value) != null) {
        throw new ArgumentTypeException("not an argument of " + name + ": " + key);
      }
    });
    boolean isShift = head.equals(SHIFT) || head.equals(BACK);
    if (isShift) {
      values.putIfAbsent(3, F.C1);
    }
    if (head.equals(SUB) || head.equals(SUPER)) {
      values.putIfAbsent(2, F.C0);
    }
    int most = isShift ? 3
        : Set.of(CLOCK, SAMPLED, SUB, SUPER).contains(head) ? 2 : 1;
    int least = Set.of(CLOCK, INTERVAL, FIRST_TICK).contains(head) ? 0 : 1;
    int count = values.size();
    if (count < least || count > most || count > 0 && !values.containsKey(count)
        || count > 1 && !values.containsKey(1)) {
      throw new ArgumentTypeException("not the arguments of " + name);
    }
    IASTAppendable result = F.ast(head, count);
    for (int i = 1; i <= count; i++) {
      result.append(values.get(i));
    }
    if (count == 0) {
      return result;
    }
    return elementwise(result);
  }

  /** The value of an expression, or of the elements of an array, when a clock ticks. */
  static IExpr sampled(IExpr value, IExpr clock) {
    return elementwise(F.binaryAST2(SAMPLED, value, clock));
  }

  private static IExpr elementwise(IAST call) {
    return ModelicaArrays.map(call.arg1(),
        x -> ModelicaComplex.mapParts(x, part -> call.setAtCopy(1, part)));
  }

  static boolean isOperator(IExpr expr) {
    return expr.isAST() && expr.head().isSymbol() && OPERATORS.containsValue(expr.head());
  }

  /** Whether one of the operators is in an expression. */
  static boolean contains(IExpr expr) {
    return !expr.isFree(ClockOperators::isOperator, false);
  }

  /** @param isVariable whether an expression is the value of a variable whose type is Clock */
  static boolean isClock(IExpr expr, Predicate<IExpr> isVariable) {
    if (expr.isAST(S.Piecewise, 3) && expr.first().isListOfLists()) {
      return isClock(expr.second(), isVariable);
    }
    if (expr.isAST(S.If, 4)) {
      return isClock(expr.second(), isVariable);
    }
    return isVariable.test(expr) || expr.isAST(CLOCK)
        || expr.isAST() && CONVERSIONS.contains(expr.head()) && isClock(expr.first(), isVariable);
  }

  /** Whether an operator has a value of the same kind as its first argument. */
  static boolean isValue(IExpr expr) {
    return expr.isAST() && !expr.isAST0() && (CONVERSIONS.contains(expr.head())
        || expr.isAST(SAMPLED) || expr.isAST(HOLD) || expr.isAST(PREVIOUS));
  }

  static boolean isTruthValue(IExpr expr) {
    return expr.isAST(FIRST_TICK) || isValue(expr) && FlatModel.isTruthValue(expr.first());
  }
}
