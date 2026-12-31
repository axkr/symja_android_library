package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.ode.DenseOutputModel;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.OrdinaryDifferentialEquation;
import org.hipparchus.ode.nonstiff.AdaptiveStepsizeIntegrator;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Systems of evolution equations in one space variable by the method of lines: the space
 * derivatives become differences between the points of a grid, and the resulting system of
 * ordinary differential equations is integrated with a controlled step size.
 *
 * <p>
 * It takes what {@link NDSolvePDE} and {@link NDSolvePDESystem} leave: equations which are
 * nonlinear in the unknowns and their space derivatives, like
 * <code>u_t == u_xx/100 - u*u_x</code>, unknowns of the first and of the second order in time in
 * one system, space derivatives up to the fourth order, periodic domains of all of these, and ends
 * where a relation between the unknown and its space derivatives is given. The number of
 * conditions at both ends together is the space order of an unknown; an end without a condition,
 * the outflow of a transport equation, is stepped like an inner point.
 */
final class NDSolveLines {

  /** The highest space derivative. */
  private static final int MAX_SPACE_ORDER = 4;

  /** The numbers of grid points which are tried until two solutions agree. */
  private static final int[] GRID_POINTS = {51, 101, 201, 401};

  /** The largest system of ordinary differential equations. */
  private static final int MAX_DIMENSION = 820;

  /**
   * The largest relative difference of the solutions on two grids which is accurate enough: the
   * error of the finer one is about a sixteenth of it.
   */
  private static final double GRID_TOLERANCE = 1.0e-5;

  /** The largest difference of the solutions on the two finest grids for an answer. */
  private static final double GRID_MAX_ERROR = 1.0e-2;

  private static final double TIME_TOLERANCE = 1.0e-7;

  private static final int MAX_EVALUATIONS = 100_000;

  /** The number of times the solution is sampled at. */
  private static final int TIME_ROWS = 400;

  /** One unknown function. */
  private static final class Field {
    final IExpr head;
    /** <code>u, u_x, u_xx, ...</code> */
    final ISymbol[] u = new ISymbol[MAX_SPACE_ORDER + 1];
    /** <code>u_t, u_tx, u_txx, ...</code> */
    final ISymbol[] ut = new ISymbol[MAX_SPACE_ORDER + 1];
    final ISymbol utt = F.Dummy("pdeUtt");
    int timeOrder = 1;
    int spaceOrder = 0;
    IExpr rate = F.NIL;
    IExpr initial = F.NIL;
    IExpr initialSpeed = F.NIL;
    boolean periodic = false;
    /** the expressions which vanish at the two ends, in the symbols {@link #u} */
    @SuppressWarnings("unchecked")
    final List<IExpr>[] ends = new List[] {new ArrayList<IExpr>(), new ArrayList<IExpr>()};

    Field(IExpr head) {
      this.head = head;
      for (int k = 0; k <= MAX_SPACE_ORDER; k++) {
        u[k] = F.Dummy("pdeU" + k);
        ut[k] = F.Dummy("pdeUt" + k);
      }
    }
  }

  private final List<Field> fields;
  private final ISymbol t;
  private final ISymbol x;
  private final double t0;
  private final double t1;
  private final double x0;
  private final double x1;
  private final EvalEngine engine;
  private final NDSolvePDE.Ranges ranges;

  private NDSolveLines(List<Field> fields, NDSolvePDE.Ranges ranges, EvalEngine engine) {
    this.fields = fields;
    this.t = ranges.t;
    this.x = ranges.x;
    this.t0 = ranges.t0;
    this.t1 = ranges.t1;
    this.x0 = ranges.x0;
    this.x1 = ranges.x1;
    this.engine = engine;
    this.ranges = ranges;
  }

  /**
   * The solution of the problem in <code>ast</code>, or {@link F#NIL} where it is not one this
   * class solves.
   *
   * @param ast the whole <code>NDSolve(...)</code> or <code>NDSolveValue(...)</code> expression
   * @param engine the evaluation engine
   * @param ruleForm <code>true</code> for <code>{{u -&gt; f, ...}}</code>, <code>false</code> for
   *        the functions themselves
   */
  static @AllowNIL IExpr solve(IAST ast, EvalEngine engine, boolean ruleForm) {
    NDSolvePDE.Ranges ranges = NDSolvePDE.parseRanges(ast);
    if (ranges == null) {
      return F.NIL;
    }
    IAST unknowns = ast.arg2().makeList();
    List<Field> fields = new ArrayList<Field>();
    int timeArgument = 0;
    for (IExpr unknown : unknowns) {
      IExpr head = unknown.isSymbol() ? unknown : unknown.isAST2() ? unknown.head() : F.NIL;
      if (!head.isSymbol()) {
        return F.NIL;
      }
      fields.add(new Field(head));
    }
    NDSolveLines problem = new NDSolveLines(fields, ranges, engine);
    IAST equations = ast.arg1().makeList();
    for (int argument = 1; argument <= 2; argument++) {
      final IExpr first = argument == 1 ? problem.t : problem.x;
      final IExpr second = argument == 1 ? problem.x : problem.t;
      if (equations.has(e -> e.isAST2() && e.first().equals(first) && e.second().equals(second)
          && problem.field(e.head()) != null, true)) {
        timeArgument = timeArgument == 0 ? argument : -1;
      }
    }
    if (timeArgument <= 0 || !problem.read(equations, timeArgument)) {
      return F.NIL;
    }
    double[] ts = new double[TIME_ROWS + 1];
    for (int k = 0; k <= TIME_ROWS; k++) {
      ts[k] = k == TIME_ROWS ? problem.t1
          : problem.t0 + k * (problem.t1 - problem.t0) / TIME_ROWS;
    }
    Grid grid = null;
    double[][][] values = null;
    double error = Double.POSITIVE_INFINITY;
    for (int points : GRID_POINTS) {
      Grid finer = problem.new Grid(points);
      if (finer.dimension > MAX_DIMENSION) {
        break;
      }
      double[][][] finerValues = finer.solve(ts);
      if (finerValues == null) {
        if (values == null) {
          continue;
        }
        break;
      }
      error = values == null ? Double.POSITIVE_INFINITY : difference(values, finerValues);
      grid = finer;
      values = finerValues;
      if (error <= GRID_TOLERANCE) {
        break;
      }
    }
    if (values == null || !(error <= GRID_MAX_ERROR)) {
      return F.NIL;
    }
    IASTAppendable functions = F.ListAlloc(fields.size());
    for (double[][] fieldValues : values) {
      IExpr function = timeArgument == 1 //
          ? ListInterpolation.grid(ts, grid.xs, fieldValues, 3)
          : ListInterpolation.grid(grid.xs, ts, transpose(fieldValues), 3);
      if (function.isNIL()) {
        return F.NIL;
      }
      functions.append(function);
    }
    if (!ruleForm) {
      return ast.arg2().isList() ? functions : functions.arg1();
    }
    IASTAppendable solution = F.ListAlloc(fields.size());
    for (int f = 1; f <= fields.size(); f++) {
      IExpr unknown = unknowns.get(f);
      solution.append(F.Rule(unknown, unknown.isSymbol() ? functions.get(f)
          : F.binaryAST2(functions.get(f), unknown.first(), unknown.second())));
    }
    return F.list(solution);
  }

  /** The largest relative difference at the points of the coarser of two grids. */
  private static double difference(double[][][] coarse, double[][][] fine) {
    double result = 0.0;
    for (int f = 0; f < coarse.length; f++) {
      double scale = 0.0;
      double difference = 0.0;
      for (int k = 0; k < coarse[f].length; k++) {
        for (int i = 0; i < coarse[f][k].length; i++) {
          scale = Math.max(scale, Math.abs(fine[f][k][2 * i]));
          difference = Math.max(difference, Math.abs(fine[f][k][2 * i] - coarse[f][k][i]));
        }
      }
      result = Math.max(result, scale == 0.0 ? 0.0 : difference / scale);
    }
    return result;
  }

  private static double[][] transpose(double[][] values) {
    double[][] result = new double[values[0].length][values.length];
    for (int i = 0; i < values.length; i++) {
      for (int j = 0; j < values[0].length; j++) {
        result[j][i] = values[i][j];
      }
    }
    return result;
  }

  /** The field whose function or derivative <code>head</code> is, or <code>null</code>. */
  private Field field(IExpr head) {
    if (head.isAST1() && head.head().isAST(S.Derivative, 3)) {
      head = head.first();
    }
    for (Field field : fields) {
      if (field.head.equals(head)) {
        return field;
      }
    }
    return null;
  }

  /**
   * The placeholder of <code>application</code>, a function or a derivative of a field in any
   * arguments, or {@link F#NIL} if there is none.
   */
  private @AllowNIL IExpr placeholder(IExpr application, int timeArgument) {
    Field field = field(application.head());
    if (field == null) {
      return F.NIL;
    }
    int time = 0;
    int space = 0;
    if (application.head().isAST()) {
      IExpr orders = application.head().head();
      time = (timeArgument == 1 ? orders.first() : orders.second()).toIntDefault();
      space = (timeArgument == 1 ? orders.second() : orders.first()).toIntDefault();
    }
    if (time < 0 || space < 0 || space > MAX_SPACE_ORDER) {
      return F.NIL;
    }
    if (time == 0) {
      return field.u[space];
    }
    if (time == 1) {
      return field.ut[space];
    }
    return time == 2 && space == 0 ? field.utt : F.NIL;
  }

  private boolean read(IAST equations, int timeArgument) {
    IASTAppendable evolution = F.ListAlloc(fields.size());
    for (IExpr equation : equations) {
      if (!equation.isEqual() || equation.argSize() != 2) {
        return false;
      }
      // where the unknowns are applied: to t and x, to the start and x, or to t and an end
      boolean[] places = new boolean[4];
      List<IExpr> endTerms = new ArrayList<IExpr>();
      boolean[] valid = {true};
      equation.has(e -> {
        if (e.isAST2() && field(e.head()) != null) {
          IExpr time = timeArgument == 1 ? e.first() : e.second();
          IExpr space = timeArgument == 1 ? e.second() : e.first();
          if (time.equals(t) && space.equals(x)) {
            places[0] = true;
          } else if (space.equals(x) && near(time, t0, t1 - t0)) {
            places[1] = true;
          } else if (time.equals(t) && near(space, x0, x1 - x0)) {
            places[2] = true;
            endTerms.add(e);
          } else if (time.equals(t) && near(space, x1, x1 - x0)) {
            places[3] = true;
            endTerms.add(e);
          } else {
            valid[0] = false;
          }
        }
        return false;
      }, true);
      if (!valid[0]) {
        return false;
      }
      IExpr replaced = F.subst(F.Subtract(equation.first(), equation.second()),
          e -> e.isAST2() ? placeholder(e, timeArgument) : F.NIL);
      if (places[0]) {
        if (places[1] || places[2] || places[3]) {
          return false;
        }
        evolution.append(replaced);
      } else if (places[1]) {
        if (places[2] || places[3] || !readInitial(equation)) {
          return false;
        }
      } else if (places[2] && places[3]) {
        // u(t, x0) == u(t, x1), and the same for the derivatives
        if (endTerms.size() != 2 || !endTerms.get(0).head().equals(endTerms.get(1).head())
            || !engine.evaluate(replaced).isZero()) {
          return false;
        }
        field(endTerms.get(0).head()).periodic = true;
      } else if (places[2] || places[3]) {
        Field field = field(endTerms.get(0).head());
        for (IExpr term : endTerms) {
          if (field(term.head()) != field) {
            // ends which depend on several unknowns
            return false;
          }
        }
        field.ends[places[2] ? 0 : 1].add(engine.evaluate(replaced));
      } else {
        return false;
      }
    }
    return solveForRates(evolution) && checkConditions();
  }

  private static boolean near(IExpr value, double at, double length) {
    return value.isNumericFunction(true)
        && Math.abs(value.evalfNaN() - at) <= 1.0e-12 * Math.max(length, Math.abs(at));
  }

  /** <code>u(t0, x) == f(x)</code> or <code>u_t(t0, x) == g(x)</code>, either way round. */
  private boolean readInitial(IExpr equation) {
    IExpr application = equation.first();
    IExpr value = equation.second();
    if (field(application.head()) == null) {
      application = value;
      value = equation.first();
    }
    Field field = field(application.head());
    if (field == null || !value.isFree(e -> field(e) != null, true)) {
      return false;
    }
    if (application.head().isSymbol()) {
      if (field.initial.isPresent()) {
        return false;
      }
      field.initial = value;
      return true;
    }
    IExpr orders = application.head().head();
    if (orders.first().toIntDefault() + orders.second().toIntDefault() != 1
        || field.initialSpeed.isPresent()) {
      return false;
    }
    field.initialSpeed = value;
    return true;
  }

  /** Solve the equations, linear in the highest time derivatives, for them. */
  private boolean solveForRates(IASTAppendable evolution) {
    final int n = fields.size();
    if (evolution.argSize() != n) {
      return false;
    }
    IASTAppendable highest = F.ListAlloc(n);
    for (Field field : fields) {
      field.timeOrder = evolution.isFree(field.utt) ? 1 : 2;
      highest.append(field.timeOrder == 2 ? field.utt : field.ut[0]);
      for (int k = 1; k <= MAX_SPACE_ORDER; k++) {
        if (field.timeOrder == 1 && !evolution.isFree(field.ut[k])) {
          // u_txx in an equation of the first order in time
          return false;
        }
      }
    }
    IASTAppendable zero = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      IExpr equation = evolution.get(i);
      for (IExpr symbol : highest) {
        IExpr coefficient = engine.evaluate(F.D(equation, symbol));
        if (!coefficient.isFree(e -> highest.indexOf(e) > 0, true)) {
          return false;
        }
      }
      zero.append(F.Equal(equation, F.C0));
    }
    IExpr solution = engine.evalQuiet(F.SolveDistinct(zero, highest));
    if (!solution.isListOfLists() || solution.argSize() != 1 || solution.first().argSize() != n) {
      return false;
    }
    IAST rules = (IAST) solution.first();
    for (int i = 0; i < n; i++) {
      Field field = fields.get(i);
      field.rate = engine.evaluate(F.subst(highest.get(i + 1), rules));
      if (!field.rate.isFree(e -> highest.indexOf(e) > 0, true)
          || NDSolvePDE.hasPoleOnDomain(field.rate, ranges, engine)) {
        return false;
      }
    }
    for (Field field : fields) {
      for (int k = MAX_SPACE_ORDER; k > 0 && field.spaceOrder == 0; k--) {
        for (Field other : fields) {
          if (!other.rate.isFree(field.u[k]) || !other.rate.isFree(field.ut[k])) {
            field.spaceOrder = k;
          }
        }
      }
    }
    return true;
  }

  private boolean checkConditions() {
    boolean periodic = fields.get(0).periodic;
    for (Field field : fields) {
      final int conditions = field.ends[0].size() + field.ends[1].size();
      if (field.initial.isNIL() || (field.timeOrder == 2) != field.initialSpeed.isPresent()
          || field.periodic != periodic || (periodic && conditions > 0)
          || (!periodic && conditions != field.spaceOrder)
          || Math.max(field.ends[0].size(), field.ends[1].size()) > 2) {
        return false;
      }
      if (!periodic && field.spaceOrder == 2 && field.ends[0].size() != 1) {
        // both conditions at one end: no evolution from the start
        return false;
      }
    }
    return true;
  }

  /** The differences on a grid of evenly spaced points. */
  private final class Grid
      implements OrdinaryDifferentialEquation, RosenbrockIntegrator.Jacobian {
    /** The largest distance of two points one of which the rate at the other depends on. */
    private static final int REACH = 14;

    final int n;
    final double[] xs;
    final boolean periodic = fields.get(0).periodic;
    /** The number of points of the grid which are different. */
    private final int distinct;
    /** The weights of the derivatives <code>1, 2, ...</code> at every point. */
    private final double[][][] weights;
    /** The first point of the weights. */
    private final int[][] first;
    /**
     * The positions of <code>u</code> and of <code>u_t</code> of a field among the numbers of one
     * point. The numbers of a point lie together, so that the partial derivatives of the rates
     * form a band.
     */
    private final int[] offset = new int[fields.size()];
    private final int[] speedOffset = new int[fields.size()];
    /** The numbers of one point. */
    private final int width;
    /** Where the points lie: on a periodic domain folded, the neighbours of the first point too. */
    private final int[] place;
    final int dimension;
    private final MachineExpression[] rates = new MachineExpression[fields.size()];
    private final MachineExpression[][][] endConditions =
        new MachineExpression[fields.size()][2][];
    private final IExpr[] variables;

    Grid(int n) {
      this.n = n;
      this.distinct = periodic ? n - 1 : n;
      this.xs = new double[n];
      final double h = (x1 - x0) / (n - 1);
      for (int i = 0; i < n; i++) {
        xs[i] = i == n - 1 ? x1 : x0 + i * h;
      }
      weights = new double[MAX_SPACE_ORDER + 1][n][];
      first = new int[MAX_SPACE_ORDER + 1][n];
      for (int k = 1; k <= MAX_SPACE_ORDER; k++) {
        // differences of the fourth order: symmetric ones, and at the ends with one more point
        final int half = (k + 1) / 2 + 1;
        for (int i = 0; i < n; i++) {
          int from = i - half;
          int to = i + half;
          if (!periodic) {
            if (from < 0) {
              from = 0;
              to = k + 3;
            } else if (to > n - 1) {
              to = n - 1;
              from = n - 1 - (k + 3);
            }
            from = Math.min(from, Math.max(0, i - half));
            to = Math.max(to, Math.min(n - 1, i + half));
          }
          double[] offsets = new double[to - from + 1];
          for (int j = 0; j < offsets.length; j++) {
            offsets[j] = from + j - i;
          }
          double[] w = differenceWeights(offsets, k);
          for (int j = 0; j < w.length; j++) {
            w[j] /= Math.pow(h, k);
          }
          weights[k][i] = w;
          first[k][i] = from;
        }
      }
      int size = 0;
      for (int f = 0; f < offset.length; f++) {
        offset[f] = size++;
        speedOffset[f] = size;
        if (fields.get(f).timeOrder == 2) {
          size++;
        }
      }
      width = size;
      dimension = width * distinct;
      place = new int[distinct];
      for (int i = 0; i < distinct; i++) {
        final int fold = i < (distinct + 1) / 2 ? 2 * i : 2 * (distinct - 1 - i) + 1;
        place[i] = width * (periodic ? fold : i);
      }
      // t, x and the derivatives of all fields
      List<IExpr> symbols = new ArrayList<IExpr>();
      symbols.add(t);
      symbols.add(x);
      for (Field field : fields) {
        symbols.addAll(Arrays.asList(field.u));
        symbols.addAll(Arrays.asList(field.ut));
      }
      variables = symbols.toArray(new IExpr[0]);
      for (int f = 0; f < rates.length; f++) {
        rates[f] = MachineExpression.compile(fields.get(f).rate, variables, engine);
        for (int end = 0; end < 2; end++) {
          List<IExpr> conditions = fields.get(f).ends[end];
          endConditions[f][end] = new MachineExpression[conditions.size()];
          for (int c = 0; c < conditions.size(); c++) {
            endConditions[f][end][c] =
                MachineExpression.compile(conditions.get(c), variables, engine);
          }
        }
      }
    }

    /** The values of all fields at the times <code>ts</code>, or <code>null</code>. */
    double[][][] solve(double[] ts) {
      double[] state = new double[dimension];
      boolean stiff = false;
      for (int f = 0; f < rates.length; f++) {
        Field field = fields.get(f);
        if (rates[f] == null || Arrays.asList(endConditions[f][0]).contains(null)
            || Arrays.asList(endConditions[f][1]).contains(null)) {
          return null;
        }
        // explicit steps are bounded by the square of the distance of two points, or a higher power
        stiff |= field.spaceOrder > 2 || (field.timeOrder == 1 ? field.spaceOrder == 2
            : !field.rate.isFree(field.ut[1]) || !field.rate.isFree(field.ut[2]));
        for (int i = 0; i < distinct; i++) {
          state[place[i] + offset[f]] = initialValue(field.initial, xs[i]);
          if (field.timeOrder == 2) {
            state[place[i] + speedOffset[f]] = initialValue(field.initialSpeed, xs[i]);
          }
        }
      }
      for (double value : state) {
        if (!Double.isFinite(value)) {
          return null;
        }
      }
      final double length = t1 - t0;
      AdaptiveStepsizeIntegrator integrator = stiff
          ? new RosenbrockIntegrator(1.0e-13 * length, length / 10.0, TIME_TOLERANCE,
              TIME_TOLERANCE, this, engine::checkTimeLimit, null)
          : new DormandPrince853Integrator(1.0e-10 * length, length / 10.0, TIME_TOLERANCE,
              TIME_TOLERANCE);
      integrator.setMaxEvaluations(MAX_EVALUATIONS);
      DenseOutputModel model = new DenseOutputModel();
      integrator.addStepHandler(model);
      try {
        integrator.integrate(this, new ODEState(t0, state), t1);
      } catch (MathRuntimeException mre) {
        return null;
      }
      double[][][] values = new double[rates.length][ts.length][];
      for (int k = 0; k < ts.length; k++) {
        double[] at = model.getInterpolatedState(ts[k]).getPrimaryState().clone();
        for (int f = 0; f < rates.length; f++) {
          if (!complete(f, ts[k], at)) {
            return null;
          }
          values[f][k] = new double[n];
          for (int i = 0; i < n; i++) {
            values[f][k][i] = at[place[i % distinct] + offset[f]];
          }
        }
      }
      return values;
    }

    private double initialValue(IExpr expr, double at) {
      return engine
          .evalN(F.subst(expr, F.List(F.Rule(x, F.num(at)), F.Rule(t, F.num(t0))))).evalfNaN();
    }

    @Override
    public int getDimension() {
      return dimension;
    }

    /**
     * The derivative <code>k</code> at point <code>i</code> of the numbers at the position
     * <code>position</code> of the points.
     */
    private double derivative(double[] state, int position, int k, int i) {
      if (k == 0) {
        return state[place[i] + position];
      }
      final double[] w = weights[k][i];
      final int from = first[k][i];
      double sum = 0.0;
      for (int j = 0; j < w.length; j++) {
        int at = from + j;
        if (periodic) {
          at = at < 0 ? at + distinct : at >= distinct ? at - distinct : at;
        }
        sum += w[j] * state[place[at] + position];
      }
      return sum;
    }

    /**
     * Store the values which the conditions at the ends determine: those of as many points next to
     * an end as it has conditions.
     *
     * @return <code>false</code> if they can't be found
     */
    private boolean complete(int f, double time, double[] state) {
      for (int end = 0; end < 2; end++) {
        MachineExpression[] conditions = endConditions[f][end];
        final int m = conditions.length;
        if (m == 0) {
          continue;
        }
        final int point = end == 0 ? 0 : n - 1;
        final int[] unknown = new int[m];
        for (int c = 0; c < m; c++) {
          unknown[c] = place[end == 0 ? c : n - 1 - c] + offset[f];
        }
        boolean solved = false;
        for (int step = 0; step < 20 && !solved; step++) {
          double[] residual = endResidual(f, end, point, time, state);
          double[][] jacobian = new double[m][m];
          for (int c = 0; c < m; c++) {
            final double saved = state[unknown[c]];
            final double delta = 1.0e-4 * Math.max(1.0, Math.abs(saved));
            state[unknown[c]] = saved + delta;
            double[] up = endResidual(f, end, point, time, state);
            state[unknown[c]] = saved - delta;
            double[] down = endResidual(f, end, point, time, state);
            state[unknown[c]] = saved;
            for (int r = 0; r < m; r++) {
              jacobian[r][c] = (up[r] - down[r]) / (2.0 * delta);
            }
          }
          double[] correction;
          if (m == 1) {
            correction = new double[] {residual[0] / jacobian[0][0]};
          } else {
            try {
              correction = new LUDecomposition(new Array2DRowRealMatrix(jacobian, false))
                  .getSolver().solve(new ArrayRealVector(residual, false)).toArray();
            } catch (MathRuntimeException mre) {
              return false;
            }
          }
          solved = true;
          for (int c = 0; c < m; c++) {
            state[unknown[c]] -= correction[c];
            if (!Double.isFinite(state[unknown[c]])) {
              return false;
            }
            solved &= Math.abs(correction[c]) <= 1.0e-13 * Math.max(1.0, Math.abs(state[unknown[c]]));
          }
        }
        if (!solved) {
          return false;
        }
      }
      return true;
    }

    private double[] endResidual(int f, int end, int point, double time, double[] state) {
      double[] arguments = new double[variables.length];
      arguments[0] = time;
      arguments[1] = xs[point];
      final int block = 2 + 2 * f * (MAX_SPACE_ORDER + 1);
      for (int k = 0; k <= MAX_SPACE_ORDER; k++) {
        arguments[block + k] = derivative(state, offset[f], k, point);
      }
      MachineExpression[] conditions = endConditions[f][end];
      double[] result = new double[conditions.length];
      for (int c = 0; c < result.length; c++) {
        result[c] = conditions[c].value(arguments);
      }
      return result;
    }

    /** Whether the value of field <code>f</code> at point <code>i</code> follows from an end. */
    private boolean isDetermined(int f, int i) {
      return i < endConditions[f][0].length || i >= n - endConditions[f][1].length;
    }

    @Override
    public double[] computeDerivatives(double time, double[] y) {
      engine.checkTimeLimit();
      double[] state = y.clone();
      double[] result = new double[dimension];
      for (int f = 0; f < rates.length; f++) {
        if (!complete(f, time, state)) {
          Arrays.fill(result, Double.NaN);
          return result;
        }
      }
      double[] arguments = new double[variables.length];
      arguments[0] = time;
      for (int i = 0; i < distinct; i++) {
        arguments[1] = xs[i];
        int at = 2;
        for (int f = 0; f < rates.length; f++) {
          final Field field = fields.get(f);
          for (int k = 0; k <= field.spaceOrder; k++) {
            arguments[at + k] = derivative(state, offset[f], k, i);
            if (field.timeOrder == 2) {
              arguments[at + MAX_SPACE_ORDER + 1 + k] = derivative(state, speedOffset[f], k, i);
            }
          }
          at += 2 * (MAX_SPACE_ORDER + 1);
        }
        for (int f = 0; f < rates.length; f++) {
          if (!periodic && isDetermined(f, i)) {
            // the end condition gives the value at every time, its component stands still
            continue;
          }
          final double rate = rates[f].value(arguments);
          if (fields.get(f).timeOrder == 2) {
            result[place[i] + offset[f]] = state[place[i] + speedOffset[f]];
            result[place[i] + speedOffset[f]] = rate;
          } else {
            result[place[i] + offset[f]] = rate;
          }
        }
      }
      return result;
    }

    /** The differences of the rates, of several unknowns at once which are far from each other. */
    @Override
    public boolean compute(double time, double[] y, double[][] dfdy, double[] dfdt) {
      final double root = Math.sqrt(Math.ulp(1.0));
      final double[] rate = computeDerivatives(time, y);
      final int spacing = 2 * REACH + 1;
      final int colours = Math.min(distinct, spacing);
      final int regular = distinct / colours * colours;
      for (double[] row : dfdy) {
        Arrays.fill(row, 0.0);
      }
      for (int position = 0; position < width; position++) {
        for (int colour = 0; colour < colours + distinct - regular; colour++) {
          double[] shifted = y.clone();
          double[] delta = new double[distinct];
          final int start = colour < colours ? colour : regular + colour - colours;
          final int step = colour < colours ? colours : distinct;
          final int stop = colour < colours ? regular : distinct;
          for (int i = start; i < stop; i += step) {
            final int j = place[i] + position;
            shifted[j] = y[j] + root * Math.max(1.0e-3, Math.abs(y[j]));
            delta[i] = shifted[j] - y[j];
          }
          final double[] moved = computeDerivatives(time, shifted);
          for (int i = 0; i < distinct; i++) {
            // the changed point next to this one
            for (int distance = -REACH; distance <= REACH; distance++) {
              int at = i + distance;
              if (periodic) {
                at = at < 0 ? at + distinct : at >= distinct ? at - distinct : at;
              }
              if (at >= start && at < stop && (at - start) % step == 0) {
                for (int row = place[i]; row < place[i] + width; row++) {
                  dfdy[row][place[at] + position] = (moved[row] - rate[row]) / delta[at];
                }
                break;
              }
            }
          }
        }
      }
      final double h = root * Math.max(1.0e-3, t1 - t0);
      final double[] later = computeDerivatives(time + h, y);
      for (int row = 0; row < dimension; row++) {
        dfdt[row] = (later[row] - rate[row]) / h;
        if (!Double.isFinite(dfdt[row])) {
          return false;
        }
      }
      return true;
    }
  }

  /**
   * The weights <code>w</code> with which <code>Sum(w_j*f(s_j))</code> is the derivative of the
   * order <code>k</code> of <code>f</code> at <code>0</code> for polynomials of a degree below the
   * number of the points <code>s_j</code>.
   */
  private static double[] differenceWeights(double[] s, int k) {
    final int n = s.length;
    double[][] powers = new double[n][n];
    double[] right = new double[n];
    double factorial = 1.0;
    for (int i = 0; i < n; i++) {
      if (i > 0) {
        factorial *= i;
      }
      for (int j = 0; j < n; j++) {
        powers[i][j] = Math.pow(s[j], i) / factorial;
      }
      right[i] = i == k ? 1.0 : 0.0;
    }
    return new LUDecomposition(new Array2DRowRealMatrix(powers, false)).getSolver()
        .solve(new ArrayRealVector(right, false)).toArray();
  }
}
