package org.matheclipse.model;

import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Finds values near which the solution of a system of equations is searched. The values follow one
 * after the other from equations with a single unknown, as the density, the mass and the energy in a
 * volume from its pressure and temperature. The start value of a variable, which often is only a
 * usual one of its type, is used if there is no such equation.
 */
final class StartValues {

  private static final int MAX_STEPS = 30;

  private final IExpr[] equations;
  private final IExpr[] variables;
  private final double[] values;
  private final boolean[] hasStart;
  private final boolean[] isKnown;
  private final EvalEngine engine;
  /** The numbers of the variables in each equation. */
  private final int[][] uses;

  private StartValues(IExpr[] equations, IExpr[] variables, double[] values, boolean[] hasStart,
      EvalEngine engine) {
    this.equations = equations;
    this.variables = variables;
    this.values = values;
    this.hasStart = hasStart;
    this.isKnown = new boolean[values.length];
    this.engine = engine;
    this.uses = new int[equations.length][];
    for (int i = 0; i < uses.length; i++) {
      int[] numbers = new int[variables.length];
      int count = 0;
      for (int k = 0; k < variables.length; k++) {
        if (!equations[i].isFree(variables[k])) {
          numbers[count++] = k;
        }
      }
      uses[i] = Arrays.copyOf(numbers, count);
    }
  }

  /**
   * Find values which satisfy many of the equations.
   *
   * @param equations expressions which are zero
   * @param values the values of the variables, which are changed
   * @param keepsStarts whether no start value is replaced by the solution of an equation
   * @param hasStart whether the value is a start value, and not only an arbitrary one
   */
  static void improve(IExpr[] equations, IExpr[] variables, double[] values, boolean[] hasStart,
      boolean keepsStarts, EvalEngine engine) {
    StartValues start = new StartValues(equations, variables, values, hasStart, engine);
    if (keepsStarts) {
      System.arraycopy(hasStart, 0, start.isKnown, 0, hasStart.length);
    }
    start.improve();
  }

  private void improve() {
    boolean[] isUsed = new boolean[equations.length];
    while (true) {
      engine.checkTimeLimit();
      if (step(isUsed, true) || step(isUsed, false)) {
        continue;
      }
      int next = nextStart();
      if (next < 0) {
        return;
      }
      isKnown[next] = true;
    }
  }

  /** The unknown which keeps its value: one in an equation with few unknowns, or -1. */
  private int nextStart() {
    int best = -1;
    int fewest = Integer.MAX_VALUE;
    int[] frequency = new int[variables.length];
    for (int[] numbers : uses) {
      for (int k : numbers) {
        frequency[k]++;
      }
    }
    for (int i = 0; i < equations.length; i++) {
      int count = unknowns(i);
      for (int k : uses[i]) {
        // a value without a start comes last
        int weight = hasStart[k] ? count : count + variables.length;
        // the other values follow from the ones which most equations contain
        if (!isKnown[k]
            && (weight < fewest || weight == fewest && frequency[k] > frequency[best])) {
          fewest = weight;
          best = k;
        }
      }
    }
    return best;
  }

  private int unknowns(int equation) {
    int count = 0;
    for (int k : uses[equation]) {
      count += isKnown[k] ? 0 : 1;
    }
    return count;
  }

  private int firstUnknown(int equation) {
    return Arrays.stream(uses[equation]).filter(k -> !isKnown[k]).findFirst().getAsInt();
  }

  /** Solve the equations with a single unknown, only the linear ones or all. */
  private boolean step(boolean[] isUsed, boolean isLinear) {
    boolean isChanged = false;
    for (int i = 0; i < equations.length; i++) {
      if (isUsed[i] || unknowns(i) != 1) {
        continue;
      }
      int k = firstUnknown(i);
      double value = solution(function(i, k), values[k], isLinear);
      if (!Double.isNaN(value)) {
        values[k] = value;
        isKnown[k] = true;
        isChanged = true;
      }
      isUsed[i] = !Double.isNaN(value) || !isLinear;
    }
    return isChanged;
  }

  private DoubleUnaryOperator function(int equation, int variable) {
    IASTAppendable rules = F.ListAlloc(uses[equation].length);
    for (int k : uses[equation]) {
      if (k != variable) {
        rules.append(F.Rule(variables[k], F.num(values[k])));
      }
    }
    IExpr expr = F.subst(equations[equation], rules);
    return x -> {
      try {
        return engine.evalN(F.subst(expr, F.Rule(variables[variable], F.num(x)))).evalfNaN();
      } catch (ArgumentTypeException noValue) {
        return Double.NaN;
      }
    };
  }

  /** The zero of a function, or <code>NaN</code>. */
  private static double solution(DoubleUnaryOperator f, double start, boolean isLinear) {
    double a = start;
    double b = start + Math.max(1.0, Math.abs(start) * 0.001);
    double above = f.applyAsDouble(a);
    double below = f.applyAsDouble(b);
    if (isLinear) {
      double slope = (below - above) / (b - a);
      double middle = 3.0 * b - 2.0 * a;
      double left = f.applyAsDouble(middle) - (above + slope * (middle - a));
      return slope != 0.0
          && Math.abs(left) <= 1.0e-9 * (Math.abs(above) + Math.abs(slope * (middle - a)))
              ? a - above / slope
              : Double.NaN;
    }
    for (int i = 0; i < MAX_STEPS; i++) {
      double next = b - below * (b - a) / (below - above);
      if (!Double.isFinite(next)) {
        return Double.NaN;
      }
      a = b;
      above = below;
      b = next;
      below = f.applyAsDouble(b);
      if (below == 0.0 || Math.abs(b - a) <= 1.0e-6 * Math.max(1.0e-3, Math.abs(b))) {
        return b;
      }
    }
    return Double.NaN;
  }
}
