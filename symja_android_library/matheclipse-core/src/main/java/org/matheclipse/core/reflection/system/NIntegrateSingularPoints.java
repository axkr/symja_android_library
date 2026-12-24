package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.hipparchus.analysis.integration.gauss.GaussIntegrator;
import org.hipparchus.analysis.integration.gauss.GaussIntegratorFactory;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.integral.GaussKronrod;
import org.matheclipse.core.numerics.integral.Quadrature.QuadratureResult;

/**
 * <code>NIntegrate</code> over a finite box in two or three dimensions whose integrand is singular
 * at single points, like <code>(x^2+y^2)^(-7/8)</code> at the origin.
 *
 * <p>
 * The box is cut into cells with the singular points at their corners, and a cell into pyramids
 * with the singular corner <code>c</code> as apex: <code>x = c1 + a*u, y = c2 + b*u*v</code> (the
 * Duffy transformation). The singularity is then a power <code>u^-s</code> of <code>u</code> alone,
 * and the integrand is smooth in <code>v</code>. The substitution <code>u = t^(1/(1-s))</code>
 * removes the power. An integral with <code>s >= 1</code> diverges.
 */
final class NIntegrateSingularPoints {

  /** The most singular points of a box. */
  private static final int MAX_POINTS = 4;

  /** The points per variable of the Gauss-Legendre rules across the pyramids. */
  private static final int[] RULE_POINTS = {10, 16, 24, 36, 54};

  /** The relative difference of two rules across a pyramid. */
  private static final double SLICE_TOLERANCE = 1.0e-11;

  /** The relative goal of the integral towards the apex. */
  private static final double GOAL = 1.0e-11;

  /** The heights over the apex at which the growth of the slices is measured. */
  private static final double AWAY = 1.0e-10;
  private static final double NEAR = 1.0e-20;
  private static final double NEARER = 1.0e-30;

  /** Below this height the slices are continued by their power. */
  private static final double SMALLEST = 1.0e-60;

  /**
   * For a smaller power <code>s</code> the part of the integral below {@link #SMALLEST} is
   * negligible, whatever stands beside the power.
   */
  private static final double NEGLIGIBLE_POWER = 0.85;

  /** Two measures of a power <code>s</code> differ more if a logarithm stands beside it. */
  private static final double MAX_DRIFT = 1.0e-4;

  /** The relative difference of a machine number from the precise value which is no rounding. */
  private static final double NOISE = 1.0e-9;

  /**
   * The side of the small cell at a singular corner, relative to the whole cell. In three
   * dimensions the adaptive integrals close to the singular point would take long.
   */
  private static final IExpr SMALL_CELL_2D = F.QQ(1, 8);
  private static final IExpr SMALL_CELL_3D = F.QQ(1, 2);

  /** The relative difference which shows that a feature of the integrand was missed. */
  private static final double CHECK_TOLERANCE = 1.0e-6;

  /** Thrown if the integrand isn't smooth across a pyramid. */
  private static final class NotSmooth extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NotSmooth() {
      super(null, null, false, false);
    }
  }

  private final IExpr integrand;
  private final IAST variables;
  private final int n;
  private final EvalEngine engine;

  private NIntegrateSingularPoints(IExpr integrand, IAST variables, EvalEngine engine) {
    this.integrand = integrand;
    this.variables = variables;
    this.n = variables.argSize();
    this.engine = engine;
  }

  /**
   * The integral of <code>integrand</code> over the box of the <code>iterators</code>.
   *
   * @param call the call of <code>NIntegrate</code> for a message
   * @return {@link F#NIL} if no isolated singular point is found or the integrand isn't smooth
   *         besides it; {@link NIntegrateBoxes#FAILED} after a message if the integral diverges
   */
  static @AllowNIL IExpr integrate(IAST call, IExpr integrand, IAST variables, IAST[] iterators,
      EvalEngine engine) {
    final int n = variables.argSize();
    if (n < 2 || n > 3) {
      return F.NIL;
    }
    List<IExpr> bases = new ArrayList<IExpr>();
    collectBases(integrand, variables, bases);
    if (bases.isEmpty()) {
      return F.NIL;
    }
    double sign = 1.0;
    IExpr[] lower = new IExpr[n];
    IExpr[] upper = new IExpr[n];
    for (int i = 0; i < n; i++) {
      lower[i] = engine.evalQuiet(exact(iterators[i].arg2()));
      upper[i] = engine.evalQuiet(exact(iterators[i].arg3()));
      double a = lower[i].evalfNaN();
      double b = upper[i].evalfNaN();
      if (!Double.isFinite(a) || !Double.isFinite(b) || a == b) {
        return F.NIL;
      }
      if (a > b) {
        IExpr swap = lower[i];
        lower[i] = upper[i];
        upper[i] = swap;
        sign = -sign;
      }
    }
    // with exact numbers the shift to a singular point leaves no rounding error there
    NIntegrateSingularPoints box =
        new NIntegrateSingularPoints(exact(integrand), variables, engine);
    List<IExpr[]> points = new ArrayList<IExpr[]>();
    for (IExpr base : bases) {
      box.isolatedZeros(engine.evalQuiet(exact(base)), lower,
          upper, points);
      if (points.size() > MAX_POINTS) {
        return F.NIL;
      }
    }
    if (points.isEmpty()) {
      return F.NIL;
    }
    try {
      double sum = 0.0;
      for (IExpr[][] cell : box.cells(points, lower, upper)) {
        double value = box.cellIntegral(points, cell[0], cell[1], 0);
        if (value == Double.POSITIVE_INFINITY) {
          // Integral of `1` does not converge on `2`.
          Errors.printMessage(S.NIntegrate, "idiv",
              F.List(call.arg1(), F.mapRange(0, n, i -> iterators[i])), engine);
          return NIntegrateBoxes.FAILED;
        }
        sum += value;
      }
      return Double.isFinite(sum) ? F.num(sign * sum) : F.NIL;
    } catch (NotSmooth ex) {
      return F.NIL;
    }
  }

  /** <code>expr</code> with its inexact numbers replaced by fractions. */
  private static IExpr exact(IExpr expr) {
    return AbstractFractionSym.rationalize(expr, false).orElse(expr);
  }

  /**
   * The expressions with all variables whose zeros make <code>expr</code> infinite: the bases of
   * negative powers and the arguments of <code>Log</code>.
   */
  private static void collectBases(IExpr expr, IAST variables, List<IExpr> bases) {
    if (!expr.isAST()) {
      return;
    }
    IExpr base = F.NIL;
    if (expr.isPower() && expr.exponent().isNegativeResult()) {
      base = expr.base();
    } else if (expr.isLog()) {
      base = expr.first();
    }
    if (base.isPresent()) {
      while (base.isPower() && base.exponent().isPositiveResult()) {
        base = base.base();
      }
      final IExpr b = base;
      if (variables.forAll(v -> !b.isFree(v)) && !bases.contains(b)) {
        bases.add(b);
      }
    }
    for (IExpr arg : (IAST) expr) {
      collectBases(arg, variables, bases);
    }
  }

  /** <code>expr</code> with the coordinates of <code>point</code> for the variables. */
  private IExpr at(IExpr expr, IExpr[] point) {
    IASTAppendable rules = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      rules.append(F.Rule(variables.get(i + 1), point[i]));
    }
    return F.subst(expr, rules);
  }

  /**
   * Add the zeros of <code>base</code> in the box which are alone in their neighbourhood: corners
   * of the box, and the critical point of a quadratic polynomial.
   */
  private void isolatedZeros(IExpr base, IExpr[] lower, IExpr[] upper, List<IExpr[]> points) {
    List<IExpr[]> candidates = new ArrayList<IExpr[]>();
    IExpr[] critical = criticalPoint(base);
    if (critical != null) {
      candidates.add(critical);
    }
    for (int mask = 0; mask < (1 << n); mask++) {
      IExpr[] corner = new IExpr[n];
      for (int i = 0; i < n; i++) {
        corner[i] = (mask & (1 << i)) == 0 ? lower[i] : upper[i];
      }
      candidates.add(corner);
    }
    for (IExpr[] point : candidates) {
      if (points.stream().noneMatch(p -> java.util.Arrays.equals(p, point))
          && isInside(point, lower, upper) && engine.evalQuiet(at(base, point)).isZero()
          && isAlone(base, point, lower, upper)) {
        points.add(point);
      }
    }
  }

  private boolean isInside(IExpr[] point, IExpr[] lower, IExpr[] upper) {
    for (int i = 0; i < n; i++) {
      double p = point[i].evalfNaN();
      if (!(p >= lower[i].evalfNaN() && p <= upper[i].evalfNaN())) {
        return false;
      }
    }
    return true;
  }

  /** The point where the gradient of a quadratic polynomial vanishes, else <code>null</code>. */
  private IExpr[] criticalPoint(IExpr base) {
    IExpr expanded = engine.evalQuiet(F.Expand(base));
    if (!expanded.isPolynomial(variables)) {
      return null;
    }
    IASTAppendable matrix = F.ListAlloc(n);
    IASTAppendable right = F.ListAlloc(n);
    IExpr[] origin = new IExpr[n];
    java.util.Arrays.fill(origin, F.C0);
    for (int i = 1; i <= n; i++) {
      IExpr slope = engine.evalQuiet(F.D(expanded, variables.get(i)));
      IASTAppendable row = F.ListAlloc(n);
      for (int j = 1; j <= n; j++) {
        IExpr entry = engine.evalQuiet(F.D(slope, variables.get(j)));
        if (!entry.isNumericFunction(true)) {
          return null;
        }
        row.append(entry);
      }
      matrix.append(row);
      right.append(F.Negate(at(slope, origin)));
    }
    if (engine.evalQuiet(F.Det(matrix)).isZero()) {
      return null;
    }
    IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, right));
    if (!solution.isList() || solution.argSize() != n) {
      return null;
    }
    IExpr[] point = new IExpr[n];
    for (int i = 0; i < n; i++) {
      point[i] = ((IAST) solution).get(i + 1);
    }
    return point;
  }

  /**
   * Whether <code>base</code> has one sign in the box around its zero <code>point</code>, also on
   * the edges and faces of the box through the point: <code>x*y</code> is zero on whole edges.
   */
  private boolean isAlone(IExpr base, IExpr[] point, IExpr[] lower, IExpr[] upper) {
    double expected = 0.0;
    for (int k = 0; k < 40 + 2 * n; k++) {
      double height = n == 3 ? 2.0 * ((k * 0.6180339887498949) % 1.0) - 1.0 : 0.0;
      double angle = 0.1 + 2.0 * Math.PI * k / 40.0;
      double across = Math.sqrt(1.0 - height * height);
      double[] direction = {across * Math.cos(angle), across * Math.sin(angle), height};
      if (k >= 40) {
        // along an axis
        direction = new double[3];
        direction[(k - 40) / 2] = (k & 1) == 0 ? 1.0 : -1.0;
      }
      IExpr[] near = new IExpr[n];
      boolean inside = true;
      for (int i = 0; i < n && inside; i++) {
        double a = lower[i].evalfNaN();
        double b = upper[i].evalfNaN();
        double coordinate = point[i].evalfNaN() + 1.0e-3 * (b - a) * direction[i];
        inside = coordinate >= a && coordinate <= b;
        near[i] = F.num(coordinate);
      }
      if (!inside) {
        continue;
      }
      double sign = Math.signum(at(base, near).evalfNaN());
      if (Double.isNaN(sign) || sign == 0.0 || (expected != 0.0 && sign != expected)) {
        return false;
      }
      expected = sign;
    }
    return expected != 0.0;
  }

  /** The box cut along every coordinate of the <code>points</code>. */
  private List<IExpr[][]> cells(List<IExpr[]> points, IExpr[] lower, IExpr[] upper) {
    List<IExpr[][]> cells = new ArrayList<IExpr[][]>();
    cells.add(new IExpr[][] {lower, upper});
    for (IExpr[] point : points) {
      for (int i = 0; i < n; i++) {
        List<IExpr[][]> next = new ArrayList<IExpr[][]>();
        for (IExpr[][] cell : cells) {
          double cut = point[i].evalfNaN();
          if (cut > cell[0][i].evalfNaN() && cut < cell[1][i].evalfNaN()) {
            next.addAll(halves(cell[0], cell[1], i, point[i]));
          } else {
            next.add(cell);
          }
        }
        cells = next;
      }
    }
    return cells;
  }

  /** The two parts of a cell on both sides of <code>cut</code> on an axis. */
  private static List<IExpr[][]> halves(IExpr[] lower, IExpr[] upper, int axis, IExpr cut) {
    IExpr[] below = upper.clone();
    IExpr[] above = lower.clone();
    below[axis] = cut;
    above[axis] = cut;
    return List.of(new IExpr[][] {lower, below}, new IExpr[][] {above, upper});
  }

  /**
   * The integral over a cell with singular points at some corners only.
   *
   * @return {@link Double#POSITIVE_INFINITY} if the integral diverges
   */
  private double cellIntegral(List<IExpr[]> points, IExpr[] lower, IExpr[] upper, int depth) {
    List<IExpr[]> corners = new ArrayList<IExpr[]>();
    for (IExpr[] point : points) {
      boolean corner = true;
      for (int i = 0; i < n && corner; i++) {
        corner = point[i].equals(lower[i]) || point[i].equals(upper[i]);
      }
      if (corner) {
        corners.add(point);
      }
    }
    if (corners.isEmpty()) {
      return regularIntegral(lower, upper);
    }
    if (corners.size() == 1) {
      double value = cornerIntegral(corners.get(0), lower, upper);
      return Double.isFinite(value) ? checked(value, corners.get(0), lower, upper) : value;
    }
    if (depth > 6) {
      throw new NotSmooth();
    }
    for (int i = 0; i < n; i++) {
      final int axis = i;
      if (corners.stream().anyMatch(c -> !c[axis].equals(corners.get(0)[axis]))) {
        IExpr middle = engine.evalQuiet(F.Times(F.C1D2, F.Plus(lower[i], upper[i])));
        double sum = 0.0;
        for (IExpr[][] half : halves(lower, upper, i, middle)) {
          sum += cellIntegral(points, half[0], half[1], depth + 1);
        }
        return sum;
      }
    }
    throw new NotSmooth();
  }

  /** The integral over a cell without a singular point. */
  private double regularIntegral(IExpr[] lower, IExpr[] upper) {
    IASTAppendable part = F.ast(S.NIntegrate, n + 1);
    part.append(integrand);
    for (int i = 0; i < n; i++) {
      part.append(F.List(variables.get(i + 1), lower[i], upper[i]));
    }
    double value = engine.evalQuiet(part).evalfNaN();
    if (!Double.isFinite(value)) {
      throw new NotSmooth();
    }
    return value;
  }

  /**
   * The integral <code>value</code> over a cell, if it agrees with the integral over a small cell
   * at the singular corner and the adaptive integrals over the other parts; else the sum of these.
   * The rules across the pyramids all miss a narrow peak away from the corner.
   */
  private double checked(double value, IExpr[] corner, IExpr[] lower, IExpr[] upper) {
    IExpr[] restLower = lower.clone();
    IExpr[] restUpper = upper.clone();
    double sum = 0.0;
    double size = 0.0;
    for (int i = 0; i < n; i++) {
      final boolean below = corner[i].equals(lower[i]);
      IExpr width = F.Times(n == 2 ? SMALL_CELL_2D : SMALL_CELL_3D, F.Subtract(upper[i], lower[i]));
      IExpr cut = engine.evalQuiet(below ? F.Plus(lower[i], width) : F.Subtract(upper[i], width));
      // the cell without the slab next to the corner, which the next variables cut further
      IExpr[][] parts =
          halves(restLower, restUpper, i, cut).get(below ? 1 : 0);
      double part = regularIntegral(parts[0], parts[1]);
      sum += part;
      size += Math.abs(part);
      if (below) {
        restUpper[i] = cut;
      } else {
        restLower[i] = cut;
      }
    }
    double part = cornerIntegral(corner, restLower, restUpper);
    sum += part;
    size += Math.abs(part);
    return Math.abs(sum - value) <= CHECK_TOLERANCE * size ? value : sum;
  }

  /**
   * The integral over a cell which is singular at its corner <code>corner</code> only.
   *
   * @return {@link Double#POSITIVE_INFINITY} if the integral diverges
   */
  private double cornerIntegral(IExpr[] corner, IExpr[] lower, IExpr[] upper) {
    IExpr[] shift = new IExpr[n];
    double[] sides = new double[n];
    double volume = 1.0;
    for (int i = 0; i < n; i++) {
      shift[i] = engine.evalQuiet(F.Plus(corner[i], variables.get(i + 1)));
      double side = engine.evalQuiet(F.Subtract(upper[i], lower[i])).evalfNaN();
      sides[i] = corner[i].equals(lower[i]) ? side : -side;
      volume *= side;
    }
    final Slices slices = new Slices(engine.evaluate(at(integrand, shift)), sides);
    // the power u^-s with which the integrand over the slice at height u grows
    final double[] precise = slices.preciseValues(AWAY, NEAR, NEARER);
    final double away = precise == null ? slices.value(AWAY) : precise[0];
    final double near = precise == null ? slices.value(NEAR) : precise[1];
    final double nearer = precise == null ? slices.value(NEARER) : precise[2];
    if (away == 0.0 || near == 0.0 || nearer == 0.0 || Math.signum(near) != Math.signum(nearer)
        || Math.signum(near) != Math.signum(away)) {
      throw new NotSmooth();
    }
    final double before = Math.log(near / away) / Math.log(AWAY / NEAR);
    final double s = Math.log(nearer / near) / Math.log(NEAR / NEARER);
    if (s > 1.0 - 1.0e-9 && before > 1.0 - 1.0e-9) {
      return Double.POSITIVE_INFINITY;
    }
    if (precise != null) {
      // machine numbers would add rounding errors near the apex
      throw new NotSmooth();
    }
    if (s > 0.98 || (s > NEGLIGIBLE_POWER && Math.abs(s - before) > MAX_DRIFT)) {
      // a logarithm beside the power, or a range of u beyond machine numbers
      throw new NotSmooth();
    }
    final double power = Math.max(s, 0.0);
    final double q = 1.0 / (1.0 - power);
    DoubleUnaryOperator regular = t -> {
      double u = Math.max(Math.pow(t, q), SMALLEST);
      return Math.pow(u, power) * slices.value(u);
    };
    QuadratureResult result = new GaussKronrod(0.0, GOAL, 2000).integrate(regular, 0.0, 1.0);
    if (result.status != QuadratureResult.STATUS_OK || !Double.isFinite(result.estimate)) {
      throw new NotSmooth();
    }
    return volume * q * result.estimate;
  }

  /** The integrals over the slices <code>u == const</code> through all pyramids of a cell. */
  private final class Slices {
    private final IExpr shifted;
    private final double[] sides;
    private final double[] point;
    /** the index of the coarser of the two rules in use */
    private int level = 0;
    /** the digits of the samples, <code>0</code> for machine numbers */
    private long digits = 0L;

    Slices(IExpr shifted, double[] sides) {
      this.shifted = shifted;
      this.sides = sides;
      this.point = new double[n];
    }

    /**
     * Precise values at three heights close to the apex, if the machine numbers there differ from
     * them: the difference in <code>(Exp(x)-1-x)/(x^2+y^2)^(3/2)</code> is only a rounding error.
     *
     * @return <code>null</code> if the machine numbers are right, or if there are no precise values
     */
    double[] preciseValues(double... heights) {
      double[] values = new double[heights.length];
      boolean cancels = false;
      for (int i = 0; i < heights.length; i++) {
        engine.checkTimeLimit();
        final double u = heights[i];
        double precise;
        try {
          digits = digitsAt(u);
          precise = rule(u, RULE_POINTS[0]);
        } catch (NotSmooth ex) {
          return null;
        } finally {
          digits = 0L;
        }
        try {
          cancels |=
              Math.abs(rule(u, RULE_POINTS[0]) - precise) > NOISE * Math.abs(precise);
        } catch (NotSmooth ex) {
          cancels = true;
        }
        values[i] = Math.pow(u, n - 1) * precise;
      }
      return cancels ? values : null;
    }

    /** The digits which leave a machine number after a cancellation down to <code>u^4</code>. */
    private long digitsAt(double u) {
      return 20L + (long) Math.ceil(-4.0 * Math.log10(u));
    }

    /** <code>u^(n-1)</code> times the integral of the integrand over the slice at height u. */
    double value(double u) {
      engine.checkTimeLimit();
      final int last = n == 2 ? RULE_POINTS.length - 1 : RULE_POINTS.length - 2;
      double coarse = rule(u, RULE_POINTS[level]);
      while (level < last) {
        double fine = rule(u, RULE_POINTS[level + 1]);
        if (Math.abs(fine - coarse) <= SLICE_TOLERANCE * Math.abs(fine)) {
          return Math.pow(u, n - 1) * fine;
        }
        level++;
        coarse = fine;
      }
      throw new NotSmooth();
    }

    private double rule(double u, int points) {
      GaussIntegrator gauss = FACTORY.legendre(points, 0.0, 1.0);
      double sum = 0.0;
      for (int apex = 0; apex < n; apex++) {
        point[apex] = sides[apex] * u;
        int i = apex == 0 ? 1 : 0;
        for (int j = 0; j < points; j++) {
          point[i] = sides[i] * u * gauss.getPoint(j);
          if (n == 2) {
            sum += gauss.getWeight(j) * sample();
            continue;
          }
          int k = 3 - apex - i;
          double inner = 0.0;
          for (int m = 0; m < points; m++) {
            point[k] = sides[k] * u * gauss.getPoint(m);
            inner += gauss.getWeight(m) * sample();
          }
          sum += gauss.getWeight(j) * inner;
        }
      }
      return sum;
    }

    private double sample() {
      double value = digits > 0L ? preciseSample() : shifted.evalfNaN(x -> {
        int i = x.isSymbol() ? variables.indexOf((ISymbol) x) : -1;
        return i > 0 ? F.num(point[i - 1]) : F.NIL;
      });
      if (!Double.isFinite(value)) {
        throw new NotSmooth();
      }
      return value;
    }

    private double preciseSample() {
      IExpr[] coordinates = new IExpr[n];
      for (int i = 0; i < n; i++) {
        coordinates[i] = F.num(new Apfloat(point[i], digits));
      }
      try {
        return engine.evalN(at(shifted, coordinates), digits).evalfNaN();
      } catch (ApfloatRuntimeException | ArithmeticException ex) {
        return Double.NaN;
      }
    }
  }

  private static final GaussIntegratorFactory FACTORY = new GaussIntegratorFactory();
}
