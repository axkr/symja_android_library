package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MinimumNormNewton;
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
  /** The equations as functions of the variables, <code>null</code> for one without. */
  private final MachineExpression[] machine;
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
    this.uses = MinimumNormNewton.variablesOf(equations, variables);
    this.machine = new MachineExpression[equations.length];
    for (int i = 0; i < machine.length; i++) {
      machine[i] = MachineExpression.compile(equations[i], variables, engine);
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

  /**
   * Solve the equations one after the other, or a few of them together where they need each other.
   * An equation which can't be used follows from the other ones or contradicts them.
   *
   * @param equations expressions which are zero
   * @param values the values near which the solution is searched, which are changed
   * @param hasStart whether the value is a start value, and not only an arbitrary one
   * @return <code>false</code> if some of them have no solution
   */
  static boolean solve(IExpr[] equations, IExpr[] variables, double[] values, boolean[] hasStart,
      EvalEngine engine) {
    return new StartValues(equations, variables, values, hasStart, engine).solveBlocks();
  }

  private boolean solveBlocks() {
    int[] variableOf = new int[equations.length];
    int[] equationOf = new int[variables.length];
    Arrays.fill(variableOf, -1);
    Arrays.fill(equationOf, -1);
    int[][] equationsWith = new int[variables.length][0];
    for (int i = 0; i < uses.length; i++) {
      for (int k : uses[i]) {
        equationsWith[k] = Arrays.copyOf(equationsWith[k], equationsWith[k].length + 1);
        equationsWith[k][equationsWith[k].length - 1] = i;
      }
    }
    // if some variables are left open, they keep a start value
    for (boolean isFirst : new boolean[] {true, false}) {
      for (int k = 0; k < variables.length; k++) {
        if (hasStart[k] != isFirst) {
          match(k, equationsWith, variableOf, equationOf, new BitSet());
        }
      }
    }
    List<int[]> next = new ArrayList<>();
    for (int i = 0; i < equations.length; i++) {
      int own = variableOf[i];
      next.add(own < 0 ? new int[0] : Arrays.stream(uses[i])
          .filter(k -> k != own && equationOf[k] >= 0).map(k -> equationOf[k]).toArray());
    }
    for (List<Integer> block : StronglyConnected.components(next)) {
      engine.checkTimeLimit();
      int[] rows = block.stream().mapToInt(i -> i).filter(i -> variableOf[i] >= 0).toArray();
      if (rows.length > 0) {
        if (!solveBlock(rows, Arrays.stream(rows).map(i -> variableOf[i]).toArray())) {
          return false;
        }
      }
    }
    return true;
  }

  /** Find an equation for a variable; other variables may get another one. */
  private static boolean match(int variable, int[][] equationsWith, int[] variableOf,
      int[] equationOf, BitSet seen) {
    for (int i : equationsWith[variable]) {
      if (!seen.get(i)) {
        seen.set(i);
        if (variableOf[i] < 0
            || match(variableOf[i], equationsWith, variableOf, equationOf, seen)) {
          variableOf[i] = variable;
          equationOf[variable] = i;
          return true;
        }
      }
    }
    return false;
  }

  /** Solve an equation for a variable, if it is linear or with the secants of its values. */
  private boolean solveSingle(int row, int column, boolean isLinear) {
    double solved = solution(function(row, column), values[column], isLinear);
    if (Double.isNaN(solved)) {
      return false;
    }
    values[column] = solved;
    return true;
  }

  /** The distance of a solution, relative to the start values, which needs a second search. */
  private static final double FAR = 1000.0;

  /** The greatest step from a start value other than zero, relative to this value. */
  private static double distance(double[] start, double[] solved, boolean[] isStart) {
    return IntStream.range(0, start.length).filter(i -> isStart[i] && start[i] != 0.0)
        .mapToDouble(i -> Math.abs(solved[i] / start[i] - 1.0)).max().orElse(0.0);
  }

  /**
   * The solution which a search with the size of the start values finds. Large steps lead to a
   * solution far away, such as two equal time constants of an impulse, which then is zero.
   *
   * @param isStart whether a value in <code>start</code> is given
   * @param solved the known solution or <code>null</code>; one near the start values is kept
   * @return the nearer one of the two solutions, <code>null</code> if there is none
   */
  static double[] nearer(IExpr[] equations, IExpr[] unknown, double[] start, boolean[] isStart,
      double[] solved, EvalEngine engine) {
    for (int k = 0; k < 3
        && (solved == null || distance(start, solved, isStart) > FAR); k++) {
      double[] first = start.clone();
      if (k > 0) {
        improve(equations, unknown, first, isStart, k == 2, engine);
      }
      double[] size = new double[first.length];
      for (int i = 0; i < size.length; i++) {
        size[i] =
            isStart[i] && first[i] != 0.0 ? Math.abs(first[i]) : Math.max(1.0, Math.abs(first[i]));
      }
      double[] nearer = MinimumNormNewton.solveDamped(equations, unknown, first, size, true, engine);
      if (nearer != null && (solved == null
          || distance(start, nearer, isStart) < distance(start, solved, isStart))) {
        solved = nearer;
      }
    }
    return solved;
  }

  /** Solve some equations for as many variables, near their values. */
  private boolean solveBlock(int[] rows, int[] columns) {
    if (rows.length == 1 && solveSingle(rows[0], columns[0], true)) {
      return true;
    }
    Set<Integer> own = Arrays.stream(columns).boxed().collect(Collectors.toSet());
    IExpr[] block = new IExpr[rows.length];
    for (int i = 0; i < rows.length; i++) {
      Map<IExpr, IExpr> known = new HashMap<>();
      for (int k : uses[rows[i]]) {
        if (!own.contains(k)) {
          known.put(variables[k], F.num(values[k]));
        }
      }
      block[i] = F.subst(equations[rows[i]], known);
    }
    IExpr[] unknown = Arrays.stream(columns).mapToObj(k -> variables[k]).toArray(IExpr[]::new);
    double[] near = Arrays.stream(columns).mapToDouble(k -> values[k]).toArray();
    double[] solved = null;
    try {
      solved = MinimumNormNewton.solve(block, unknown, near, engine);
    } catch (ArgumentTypeException noValue) {
      // the steps may be too large
    }
    if (solved == null && rows.length == 1 && solveSingle(rows[0], columns[0], false)) {
      // the way to this solution may lead across others which are nearer
      return true;
    }
    boolean[] isStart = new boolean[columns.length];
    for (int k = 0; k < columns.length; k++) {
      isStart[k] = hasStart[columns[k]];
    }
    // near the values, and near the ones which follow from some of them
    for (int k = 0; k < (rows.length == 1 ? 1 : 3) && solved == null; k++) {
      double[] first = near.clone();
      if (k > 0) {
        improve(block, unknown, first, isStart, k == 2, engine);
      }
      double[] size = Arrays.stream(first).map(x -> Math.max(1.0, Math.abs(x))).toArray();
      solved = MinimumNormNewton.solveDamped(block, unknown, first, size, false, engine);
      if (solved == null) {
        solved = MinimumNormNewton.solveDamped(block, unknown, first, size, true, engine);
      }
    }
    if (rows.length > 1) {
      solved = nearer(block, unknown, near, isStart, solved, engine);
    }
    for (int k = 0; solved != null && k < columns.length; k++) {
      values[columns[k]] = solved[k];
    }
    return solved != null;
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
    DoubleUnaryOperator evaluated = evaluated(equation, variable);
    if (machine[equation] == null) {
      return evaluated;
    }
    double[] numbers = values.clone();
    return x -> {
      numbers[variable] = x;
      double value = machine[equation].value(numbers);
      return Double.isNaN(value) ? evaluated.applyAsDouble(x) : value;
    };
  }

  private DoubleUnaryOperator evaluated(int equation, int variable) {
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
    double above = f.applyAsDouble(a);
    // a small step doesn't change the value of <code>x - 10^17</code>
    double b = start + Math.max(1.0,
        Math.max(Math.abs(start) * 0.001, isLinear ? Math.abs(above) * 1.0e-6 : 0.0));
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
