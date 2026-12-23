package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatTaylorModel;

/**
 * The integrator of <code>NDSolve</code> for a <code>WorkingPrecision</code> of more digits than
 * machine numbers have. Every step expands the solution of <code>x_i'(t) == f_i(t, x)</code> in a
 * Taylor series, whose order grows with the number of digits: the coefficients follow one after
 * the other from recurrences for the operations in <code>f</code>.
 */
final class NDSolveTaylor {

  /** The digits beyond the requested precision which the calculation carries. */
  private static final int GUARD_DIGITS = 14;

  /** The digits beyond the requested precision which a step is accurate to. */
  private static final int STEP_DIGITS = 5;

  /** The largest number of factors a power is written as. */
  private static final int MAX_EXPANDED_POWER = 64;

  /**
   * Functions of one argument whose derivatives are built from the operations with recurrences:
   * their coefficients follow from the ones of the derivative.
   */
  private static final Set<IExpr> INTEGRALS = Set.of(S.ArcTan, S.ArcCot, S.ArcSin, S.ArcCos,
      S.ArcSinh, S.ArcCosh, S.ArcTanh, S.ArcCoth, S.Erf, S.Erfc, S.Erfi, S.SinIntegral,
      S.CosIntegral, S.SinhIntegral, S.CoshIntegral, S.ExpIntegralEi, S.LogIntegral, S.FresnelS,
      S.FresnelC);

  /** Thrown for an expression which has no recurrence. */
  static final class UnsupportedFunction extends ArithmeticException {
    private static final long serialVersionUID = 3376180240963842019L;

    UnsupportedFunction(IExpr expr) {
      super("NDSolve: no Taylor series for " + expr.topHead());
    }
  }

  /** The Taylor coefficients of one subexpression at the current point. */
  private abstract class Node {
    final Apfloat[] c = new Apfloat[order + 1];

    /** Compute the coefficient <code>k</code> from the ones before it and those of the operands. */
    abstract void compute(int k);
  }

  private final class Constant extends Node {
    Constant(Apfloat value) {
      java.util.Arrays.fill(c, Apfloat.ZERO);
      c[0] = value;
    }

    @Override
    void compute(int k) {}
  }

  /** A component of the state or the variable: the integrator sets the coefficients. */
  private final class Variable extends Node {
    @Override
    void compute(int k) {}
  }

  private final class Sum extends Node {
    final Node a;
    final Node b;

    Sum(Node a, Node b) {
      this.a = a;
      this.b = b;
    }

    @Override
    void compute(int k) {
      c[k] = h.add(a.c[k], b.c[k]);
    }
  }

  private final class Product extends Node {
    final Node a;
    final Node b;

    Product(Node a, Node b) {
      this.a = a;
      this.b = b;
    }

    @Override
    void compute(int k) {
      c[k] = a instanceof Constant ? h.multiply(a.c[0], b.c[k]) : convolution(a.c, b.c, 0, k, k);
    }
  }

  /** <code>a^r</code> with a number <code>r</code>. */
  private final class ConstantPower extends Node {
    final Node a;
    final Apfloat r;
    final IExpr power;

    ConstantPower(Node a, Apfloat r, IExpr power) {
      this.a = a;
      this.r = r;
      this.power = power;
    }

    @Override
    void compute(int k) {
      final Apfloat a0 = a.c[0];
      if (k == 0) {
        if (a0.signum() == 0 || (a0.signum() < 0 && !power.isInteger())) {
          throw new ArithmeticException("NDSolve: branch point or pole");
        }
        c[0] = r.equals(MINUS_ONE) ? h.divide(Apfloat.ONE, a0) : h.pow(a0, r);
        return;
      }
      // a*p' == r*a'*p
      Apfloat sum = Apfloat.ZERO;
      for (int j = 1; j <= k; j++) {
        if (a.c[j].signum() != 0 && c[k - j].signum() != 0) {
          final Apfloat factor =
              h.subtract(h.multiply(r, new Apfloat(j)), new Apfloat(k - j));
          sum = h.add(sum, h.multiply(factor, h.multiply(a.c[j], c[k - j])));
        }
      }
      c[k] = h.divide(sum, h.multiply(a0, new Apfloat(k)));
    }
  }

  private final class Exponential extends Node {
    final Node a;

    Exponential(Node a) {
      this.a = a;
    }

    @Override
    void compute(int k) {
      c[k] = k == 0 ? h.exp(a.c[0]) : integral(a.c, c, k);
    }
  }

  private final class Logarithm extends Node {
    final Node a;

    Logarithm(Node a) {
      this.a = a;
    }

    @Override
    void compute(int k) {
      if (k == 0) {
        if (a.c[0].signum() <= 0) {
          throw new ArithmeticException("NDSolve: logarithm of a number which isn't positive");
        }
        c[0] = h.log(a.c[0]);
        return;
      }
      // a*l' == a'
      Apfloat sum = Apfloat.ZERO;
      for (int j = 1; j < k; j++) {
        sum = h.add(sum, h.multiply(new Apfloat(j), h.multiply(c[j], a.c[k - j])));
      }
      c[k] = h.divide(h.subtract(a.c[k], h.divide(sum, new Apfloat(k))), a.c[0]);
    }
  }

  /**
   * <code>Sin(a)</code> or <code>Sinh(a)</code>, and with them <code>Cos(a)</code> or
   * <code>Cosh(a)</code> as a second node, whose coefficients are computed here.
   */
  private final class Sine extends Node {
    final Node a;
    final boolean hyperbolic;
    final Variable cosine = new Variable();

    Sine(Node a, boolean hyperbolic) {
      this.a = a;
      this.hyperbolic = hyperbolic;
    }

    @Override
    void compute(int k) {
      if (k == 0) {
        c[0] = hyperbolic ? h.sinh(a.c[0]) : h.sin(a.c[0]);
        cosine.c[0] = hyperbolic ? h.cosh(a.c[0]) : h.cos(a.c[0]);
        return;
      }
      c[k] = integral(a.c, cosine.c, k);
      final Apfloat minus = integral(a.c, c, k);
      cosine.c[k] = hyperbolic ? minus : h.negate(minus);
    }
  }

  /**
   * <code>AiryAi(a)</code> or <code>AiryBi(a)</code>, and with it the derivative as a second node,
   * whose coefficients are computed here: <code>w' == p*a', p' == a*w*a'</code>.
   */
  private final class Airy extends Node {
    final Node a;
    final boolean second;
    final Variable prime = new Variable();
    /** The coefficients of <code>a*w</code>. */
    final Apfloat[] product = new Apfloat[order + 1];

    Airy(Node a, boolean second) {
      this.a = a;
      this.second = second;
    }

    @Override
    void compute(int k) {
      if (k == 0) {
        final IExpr x = F.num(a.c[0]);
        c[0] = number(second ? F.AiryBi(x) : F.AiryAi(x));
        prime.c[0] = number(second ? F.AiryBiPrime(x) : F.AiryAiPrime(x));
      } else {
        c[k] = integral(a.c, prime.c, k);
        prime.c[k] = integral(a.c, product, k);
      }
      product[k] = convolution(a.c, c, 0, k, k);
    }
  }

  /** <code>g(a)</code>, whose derivative <code>g'(a)</code> is another node. */
  private final class Integral extends Node {
    final IExpr function;
    final Node a;
    final Node derivative;

    Integral(IExpr function, Node a, Node derivative) {
      this.function = function;
      this.a = a;
      this.derivative = derivative;
    }

    @Override
    void compute(int k) {
      c[k] = k == 0 ? number(F.unaryAST1(function, F.num(a.c[0]))) : integral(a.c, derivative.c, k);
    }
  }

  private static final Apfloat MINUS_ONE = new Apfloat(-1);

  private final long digits;
  private final int order;
  private final FixedPrecisionApfloatHelper h;
  private final EvalEngine engine;
  private final ISymbol time;
  private final Variable timeNode;
  private final Variable[] state;
  private final Node[] rates;
  /** All nodes, every one after its operands. */
  private final List<Node> nodes = new ArrayList<Node>();
  private final Map<IExpr, Node> nodeOf = new HashMap<IExpr, Node>();
  /** The sines and hyperbolic sines by their arguments. */
  private final Map<Node, Sine> sines = new HashMap<Node, Sine>();
  private final Map<Node, Sine> hyperbolicSines = new HashMap<Node, Sine>();
  /** The Airy functions by the arguments. */
  private final Map<Node, Airy> airyAi = new HashMap<Node, Airy>();
  private final Map<Node, Airy> airyBi = new HashMap<Node, Airy>();
  private final List<ApfloatTaylorModel.Piece> pieces;
  /** The functions whose first zero ends an integration. */
  private final Node[] watched;
  /** <code>true</code> for the ones which may touch zero and go on. */
  private final boolean[] mayTouch;
  /** Which of these functions ended the last integration, or <code>-1</code>. */
  private int fired = -1;
  /** <code>true</code> until the first step of an integration was taken. */
  private boolean starts;

  private NDSolveTaylor(ISymbol time, IExpr[] stateExpressions, IExpr[] derivatives, long digits,
      EvalEngine engine) {
    this(time, stateExpressions, derivatives, new IExpr[0], new boolean[0], digits,
        new ArrayList<ApfloatTaylorModel.Piece>(), engine);
  }

  /**
   * @param watched functions of the state which are positive, or zero at the start; the first one
   *        which gets negative ends the integration
   * @param mayTouch <code>true</code> for the ones which may touch zero and go on
   * @param pieces receives the steps
   */
  NDSolveTaylor(ISymbol time, IExpr[] stateExpressions, IExpr[] derivatives, IExpr[] watched,
      boolean[] mayTouch, long digits, List<ApfloatTaylorModel.Piece> pieces, EvalEngine engine) {
    this.pieces = pieces;
    this.mayTouch = mayTouch;
    this.time = time;
    this.engine = engine;
    this.digits = digits + GUARD_DIGITS;
    this.h = new FixedPrecisionApfloatHelper(this.digits);
    // the order which needs the least work for an accuracy eps is -Log(eps)/2
    this.order = (int) Math.ceil(0.5 * Math.log(10.0) * (digits + STEP_DIGITS)) + 2;
    this.timeNode = new Variable();
    this.state = new Variable[stateExpressions.length];
    nodeOf.put(time, timeNode);
    for (int i = 0; i < state.length; i++) {
      state[i] = new Variable();
      nodeOf.put(stateExpressions[i], state[i]);
    }
    this.rates = new Node[derivatives.length];
    for (int i = 0; i < rates.length; i++) {
      rates[i] = compile(derivatives[i]);
    }
    this.watched = new Node[watched.length];
    for (int i = 0; i < watched.length; i++) {
      this.watched[i] = compile(watched[i]);
    }
  }

  /**
   * Integrate from <code>x0</code> at <code>t0</code> to <code>end</code>, or to the first zero of
   * a watched function.
   *
   * @param maxSteps the most steps
   * @return where the integration ended
   * @throws UnsupportedFunction if it stopped somewhere else
   */
  Apfloat advance(Apfloat t0, Apfloat[] x0, Apfloat end, int direction, int maxSteps) {
    final Apfloat reached = integrate(t0, x0, end, direction, maxSteps);
    if (reached != null && fired < 0) {
      throw new UnsupportedFunction(time);
    }
    return reached == null ? end : reached;
  }

  /** The state at the end of the last {@link #advance}. */
  Apfloat[] endState() {
    return endState;
  }

  /** The number of the function whose zero ended the last {@link #advance}, or <code>-1</code>. */
  int fired() {
    return fired;
  }

  /** The digits the calculation carries for solutions of <code>digits</code> digits. */
  static long workingDigits(long digits) {
    return digits + GUARD_DIGITS;
  }

  /**
   * Integrate <code>stateExpressions'(t) == derivatives</code> from <code>start</code> to both
   * ends of the range.
   *
   * @param initial the values of the state at <code>start</code>, exact or of the precision
   * @param digits the digits of the solution
   * @param reached receives the ends of the interval which was integrated where they are before
   *        the ones of the range, <code>null</code> otherwise
   * @return <code>null</code> if the equations have functions without a recurrence, or no step was
   *         possible
   */
  static ApfloatTaylorModel solve(ISymbol time, IExpr[] stateExpressions, IExpr[] derivatives,
      IExpr start, IExpr[] initial, IExpr tMin, IExpr tMax, long digits, int maxSteps,
      Apfloat[] reached, EvalEngine engine) {
    try {
      final NDSolveTaylor integrator =
          new NDSolveTaylor(time, stateExpressions, derivatives, digits, engine);
      final Apfloat t0 = integrator.number(start);
      final Apfloat[] x0 = new Apfloat[initial.length];
      for (int i = 0; i < x0.length; i++) {
        x0[i] = integrator.number(initial[i]);
      }
      reached[0] = integrator.integrate(t0, x0, integrator.number(tMin), -1, maxSteps);
      reached[1] = integrator.integrate(t0, x0, integrator.number(tMax), 1, maxSteps);
      return integrator.pieces.isEmpty() ? null
          : new ApfloatTaylorModel(integrator.pieces, integrator.digits, digits);
    } catch (UnsupportedFunction ex) {
      return null;
    }
  }

  /**
   * @param direction <code>1</code> for a forward and <code>-1</code> for a backward integration
   * @return the time which was reached before <code>end</code> at a singularity, <code>null</code>
   *         at <code>end</code>
   */
  private Apfloat integrate(Apfloat t0, Apfloat[] x0, Apfloat end, int direction, int maxSteps) {
    Apfloat t = t0;
    Apfloat[] x = x0;
    final double range = Math.abs(h.subtract(end, t0).doubleValue());
    fired = -1;
    starts = true;
    for (int step = 0; step < maxSteps; step++) {
      final Apfloat left = h.subtract(end, t);
      if (left.signum() != direction) {
        endState = x;
        return null;
      }
      engine.checkTimeLimit();
      final double size;
      try {
        expand(t, x);
        size = stepSize();
      } catch (UnsupportedFunction ex) {
        throw ex;
      } catch (ArithmeticException ex) {
        // the right hand sides have a pole or a branch point here
        return t;
      }
      if (!(size > MIN_STEP * Math.max(range, Math.abs(t.doubleValue())))) {
        return t;
      }
      final boolean last = size >= Math.abs(left.doubleValue());
      Apfloat dt = last ? left : new Apfloat(direction * size, digits);
      if (watched.length > 0) {
        final Apfloat zero = firstZero(dt);
        dt = zero != null ? zero : dt;
        starts = false;
      }
      final Apfloat[][] coefficients = new Apfloat[state.length][];
      final Apfloat[] next = new Apfloat[state.length];
      for (int i = 0; i < state.length; i++) {
        coefficients[i] = state[i].c.clone();
        Apfloat sum = Apfloat.ZERO;
        for (int k = order; k >= 0; k--) {
          sum = h.add(h.multiply(sum, dt), coefficients[i][k]);
        }
        next[i] = sum;
      }
      final Apfloat to = last && fired < 0 ? end : h.add(t, dt);
      pieces.add(new ApfloatTaylorModel.Piece((direction > 0 ? t : to).doubleValue(), t, coefficients));
      t = to;
      x = next;
      if (fired >= 0) {
        endState = x;
        return t;
      }
    }
    return t;
  }

  /** The closest to zero a function starts which is neither zero nor certainly away from it. */
  private static final double NEARLY_ZERO = 1.0e-9;

  /**
   * The logarithm by which the first correction of a zero is smaller than the step: a zero found in
   * machine numbers is right to more digits than this unless another one is next to it.
   */
  private static final double NEWTON_START = 12.0;

  /** The most bisections which isolate a zero. */
  private static final int MAX_BISECTIONS = 50;

  /**
   * The first point within the step <code>dt</code> where a watched function gets negative; sets
   * {@link #fired}.
   *
   * @return <code>null</code> if there is none
   */
  private Apfloat firstZero(Apfloat dt) {
    Apfloat first = null;
    for (int w = 0; w < watched.length; w++) {
      final Apfloat[] c = watched[w].c.clone();
      final double[] q = new double[c.length];
      Apfloat power = Apfloat.ONE;
      double size = 0.0;
      for (int k = 0; k < q.length; k++) {
        q[k] = h.multiply(c[k], power).doubleValue();
        size = Math.max(size, Math.abs(q[k]));
        power = h.multiply(power, dt);
      }
      final double accuracy = Math.pow(10.0, GUARD_DIGITS - digits);
      if (size <= accuracy) {
        // zero all along the step, up to rounding
        continue;
      }
      int low = 0;
      if (starts) {
        // a function which starts on zero has this zero divided out
        final double zero = Math.max(1.0, size) * accuracy;
        while (low < q.length && Math.abs(q[low]) <= zero) {
          c[low++] = Apfloat.ZERO;
        }
        if (low == q.length) {
          continue;
        }
        if (q[low] < 0.0 || (low == 0 && q[0] <= NEARLY_ZERO)) {
          throw new UnsupportedFunction(time);
        }
      }
      touch = Double.POSITIVE_INFINITY;
      touchedValue = TOUCH * size;
      final double u = zero(bernstein(java.util.Arrays.copyOfRange(q, low, q.length)), 0.0, 1.0, 0);
      if (!mayTouch[w] && touch < (Double.isNaN(u) ? 1.0 : u) - SAME_POINT
          && !(starts && touch == 0.0)) {
        // whether the solution goes on beyond this point like before isn't decided by its series
        throw new UnsupportedFunction(time);
      }
      if (Double.isNaN(u)) {
        continue;
      }
      final Apfloat zero = refine(c, h.multiply(dt, new Apfloat(u, digits)), dt, size);
      if (first == null || ApfloatMath.abs(zero).compareTo(ApfloatMath.abs(first)) < 0) {
        first = zero;
        fired = w;
      }
    }
    return first;
  }

  /** A value, relative to the largest term of the series, which can't be told from zero. */
  private static final double TOUCH = 1.0e-13;

  /** Points of a step closer than this are the same zero. */
  private static final double SAME_POINT = 1.0e-6;

  /** The first point of the step at which the function of {@link #zero} touches zero. */
  private double touch;
  private double touchedValue;

  /** The coefficients in the Bernstein basis of <code>[0, 1]</code> of a polynomial. */
  private static double[] bernstein(double[] q) {
    final int n = q.length - 1;
    final double[] b = q.clone();
    // q[k]/Binomial(n, k), and the sums of the columns of a difference table
    double binomial = 1.0;
    for (int k = 0; k <= n; k++) {
      b[k] /= binomial;
      binomial = binomial * (n - k) / (k + 1);
    }
    for (int level = 1; level <= n; level++) {
      for (int k = n; k >= level; k--) {
        b[k] += b[k - 1];
      }
    }
    return b;
  }

  /**
   * The first point where the polynomial with the Bernstein coefficients <code>b</code> on
   * <code>[low, high]</code> gets negative, {@link Double#NaN} if it doesn't.
   */
  private double zero(double[] b, double low, double high, int depth) {
    boolean positive = true;
    boolean touches = true;
    for (double value : b) {
      positive &= value >= 0.0;
      touches &= Math.abs(value) <= touchedValue;
    }
    if (touches) {
      touch = Math.min(touch, low);
      return Double.NaN;
    }
    final int n = b.length - 1;
    if (positive) {
      if (b[0] <= touchedValue) {
        touch = Math.min(touch, low);
      }
      if (b[n] <= touchedValue) {
        touch = Math.min(touch, high);
      }
      return Double.NaN;
    }
    if (b[0] < 0.0) {
      return low;
    }
    if (depth >= MAX_BISECTIONS) {
      return b[n] < 0.0 ? high : Double.NaN;
    }
    final double[] left = new double[n + 1];
    final double[] right = b.clone();
    for (int k = 0; k <= n; k++) {
      left[k] = right[0];
      for (int j = 0; j < n - k; j++) {
        right[j] = 0.5 * (right[j] + right[j + 1]);
      }
    }
    final double middle = 0.5 * (low + high);
    final double zero = zero(left, low, middle, depth + 1);
    return Double.isNaN(zero) ? zero(right, middle, high, depth + 1) : zero;
  }

  /**
   * The slope over the step, relative to the largest term of the series, below which a zero may be
   * one where the function only touches zero.
   */
  private static final double FLAT = 1.0e-6;

  /**
   * The zero of the polynomial <code>c</code> next to <code>x</code>, by Newton's method.
   *
   * @param size the largest term of the polynomial in the step
   */
  private Apfloat refine(Apfloat[] c, Apfloat x, Apfloat dt, double size) {
    final double accuracy = ApfloatTaylorModel.logarithm(dt)
        - (digits - GUARD_DIGITS + STEP_DIGITS) * Math.log(10.0);
    for (int iteration = 0; iteration < MAX_CORRECTIONS; iteration++) {
      Apfloat value = Apfloat.ZERO;
      Apfloat slope = Apfloat.ZERO;
      for (int k = c.length - 1; k >= 0; k--) {
        slope = h.add(h.multiply(slope, x), value);
        value = h.add(h.multiply(value, x), c[k]);
      }
      if (Math.abs(h.multiply(slope, dt).doubleValue()) <= FLAT * size) {
        break;
      }
      final Apfloat correction = h.divide(value, slope);
      if (ApfloatTaylorModel.logarithm(correction) > ApfloatTaylorModel.logarithm(dt)
          - NEWTON_START) {
        // not next to a simple zero
        break;
      }
      x = h.subtract(x, correction);
      if (ApfloatTaylorModel.logarithm(correction) <= accuracy) {
        return x;
      }
    }
    throw new UnsupportedFunction(time);
  }

  /** The state at the end of the last integration which reached it. */
  private Apfloat[] endState = null;

  /** The most corrections of the initial state of a boundary value problem. */
  private static final int MAX_CORRECTIONS = 40;

  /**
   * The initial state of the boundary value problem <code>system</code> at its start, which its
   * initial state in machine numbers is corrected to by Newton's method.
   *
   * @return <code>null</code> if the equations have functions without a recurrence, or the
   *         corrections don't converge
   */
  static IExpr[] shoot(ISymbol time, NDSolve.FirstOrderSystem system, long digits, int maxSteps,
      EvalEngine engine) {
    try {
      final NDSolveTaylor integrator =
          new NDSolveTaylor(time, system.stateExpressions, system.derivatives, digits, engine);
      final Apfloat[] x = integrator.shoot(system, maxSteps);
      if (x == null) {
        return null;
      }
      final IExpr[] result = new IExpr[x.length];
      for (int i = 0; i < x.length; i++) {
        result[i] = F.num(x[i]);
      }
      return result;
    } catch (UnsupportedFunction ex) {
      return null;
    }
  }

  private Apfloat[] shoot(NDSolve.FirstOrderSystem system, int maxSteps) {
    final int dimension = state.length;
    final Apfloat t0 = number(system.exactStart);
    final Apfloat[] x = new Apfloat[dimension];
    final boolean[] given = new boolean[dimension];
    final List<Integer> conditions = new ArrayList<Integer>();
    final Apfloat[] points = new Apfloat[system.boundaryPoints.length];
    final Apfloat[] values = new Apfloat[points.length];
    for (int j = 0; j < points.length; j++) {
      points[j] = number(system.boundaryPoints[j]);
      values[j] = number(system.boundaryValues[j]);
      if (h.subtract(points[j], t0).signum() == 0) {
        x[system.boundaryComponents[j]] = values[j];
        given[system.boundaryComponents[j]] = true;
      } else {
        conditions.add(j);
      }
    }
    final List<Integer> unknowns = new ArrayList<Integer>();
    for (int i = 0; i < dimension; i++) {
      if (!given[i]) {
        unknowns.add(i);
        x[i] = new Apfloat(system.initialState[i], digits);
      }
    }
    final int n = unknowns.size();
    if (n != conditions.size()) {
      return null;
    }
    Apfloat[] residual = residuals(system, t0, x, conditions, points, values, maxSteps);
    if (residual == null) {
      return null;
    }
    // the matrix of the derivatives is accurate to half of the digits, and kept
    final Apfloat delta = ApfloatMath.scale(Apfloat.ONE, -digits / 2);
    final Apfloat[][] matrix = new Apfloat[n][n + 1];
    for (int k = 0; k < n; k++) {
      final Apfloat[] moved = x.clone();
      moved[unknowns.get(k)] = h.add(moved[unknowns.get(k)], delta);
      final Apfloat[] other = residuals(system, t0, moved, conditions, points, values, maxSteps);
      if (other == null) {
        return null;
      }
      for (int j = 0; j < n; j++) {
        matrix[j][k] = h.divide(h.subtract(other[j], residual[j]), delta);
      }
    }
    final double accuracy = -(digits - GUARD_DIGITS) * Math.log(10.0);
    double last = Double.POSITIVE_INFINITY;
    for (int step = 0; step < MAX_CORRECTIONS; step++) {
      for (int j = 0; j < n; j++) {
        matrix[j][n] = residual[j];
      }
      final Apfloat[] correction = FindRoot.solveLinear(matrix, digits, engine);
      if (correction == null) {
        return null;
      }
      double size = Double.NEGATIVE_INFINITY;
      for (int k = 0; k < n; k++) {
        final int i = unknowns.get(k);
        x[i] = h.subtract(x[i], correction[k]);
        size = Math.max(size, ApfloatTaylorModel.logarithm(correction[k])
            - Math.max(0.0, ApfloatTaylorModel.logarithm(x[i])));
      }
      if (size < accuracy) {
        return x;
      }
      if (size > last - 1.0) {
        return null;
      }
      last = size;
      residual = residuals(system, t0, x, conditions, points, values, maxSteps);
      if (residual == null) {
        return null;
      }
    }
    return null;
  }

  /**
   * The differences of the trajectory from <code>x</code> to the conditions, <code>null</code> if
   * it doesn't reach one of the points.
   */
  private Apfloat[] residuals(NDSolve.FirstOrderSystem system, Apfloat t0, Apfloat[] x,
      List<Integer> conditions, Apfloat[] points, Apfloat[] values, int maxSteps) {
    final Map<Apfloat, Apfloat[]> states = new HashMap<Apfloat, Apfloat[]>();
    final Apfloat[] result = new Apfloat[conditions.size()];
    for (int k = 0; k < result.length; k++) {
      final int j = conditions.get(k);
      Apfloat[] end = states.get(points[j]);
      if (end == null) {
        final Apfloat stopped =
            integrate(t0, x, points[j], h.subtract(points[j], t0).signum(), maxSteps);
        pieces.clear();
        if (stopped != null) {
          return null;
        }
        end = endState;
        states.put(points[j], end);
      }
      result[k] = h.subtract(end[system.boundaryComponents[j]], values[j]);
    }
    return result;
  }

  /** The smallest step relative to the range or the time. */
  private static final double MIN_STEP = 1.0e-13;

  /** Compute the Taylor coefficients of the state <code>x</code> at <code>t</code>. */
  private void expand(Apfloat t, Apfloat[] x) {
    java.util.Arrays.fill(timeNode.c, Apfloat.ZERO);
    timeNode.c[0] = t;
    timeNode.c[1] = Apfloat.ONE;
    for (int i = 0; i < state.length; i++) {
      state[i].c[0] = x[i];
    }
    for (int k = 0; k < order; k++) {
      for (Node node : nodes) {
        node.compute(k);
      }
      final Apfloat divisor = new Apfloat(k + 1);
      for (int i = 0; i < state.length; i++) {
        state[i].c[k + 1] = h.divide(rates[i].c[k], divisor);
      }
    }
    if (watched.length > 0) {
      for (Node node : nodes) {
        node.compute(order);
      }
    }
  }

  /**
   * The step whose neglected terms are below the accuracy: the radius of convergence is estimated
   * from the last third of the coefficients, all of them because every second may be zero.
   */
  private double stepSize() {
    double scale = Double.NEGATIVE_INFINITY;
    for (Variable component : state) {
      scale = Math.max(scale, ApfloatTaylorModel.logarithm(component.c[0]));
    }
    double size = Double.POSITIVE_INFINITY;
    for (Variable component : state) {
      for (int k = 1; k <= order; k++) {
        final double coefficient = ApfloatTaylorModel.logarithm(component.c[k]);
        if (coefficient == Double.NEGATIVE_INFINITY) {
          continue;
        }
        if (scale == Double.NEGATIVE_INFINITY) {
          // the state is zero at the start
          scale = coefficient;
        }
        if (k >= order - order / 3) {
          size = Math.min(size, (scale - coefficient) / k);
        }
      }
    }
    final double accuracy = (digits - GUARD_DIGITS + STEP_DIGITS) * Math.log(10.0);
    return Math.exp(size - accuracy / order);
  }

  /** The coefficient <code>k</code> of <code>a*b</code> from the terms <code>from..to</code>. */
  private Apfloat convolution(Apfloat[] a, Apfloat[] b, int from, int to, int k) {
    Apfloat sum = Apfloat.ZERO;
    for (int j = from; j <= to; j++) {
      if (a[j].signum() != 0 && b[k - j].signum() != 0) {
        sum = h.add(sum, h.multiply(a[j], b[k - j]));
      }
    }
    return sum;
  }

  /** The coefficient <code>k</code> of the integral of <code>a'*b</code>. */
  private Apfloat integral(Apfloat[] a, Apfloat[] b, int k) {
    Apfloat sum = Apfloat.ZERO;
    for (int j = 1; j <= k; j++) {
      if (a[j].signum() != 0 && b[k - j].signum() != 0) {
        sum = h.add(sum, h.multiply(new Apfloat(j), h.multiply(a[j], b[k - j])));
      }
    }
    return h.divide(sum, new Apfloat(k));
  }

  /** The value of a numeric expression. */
  Apfloat number(IExpr expr) {
    final IExpr value = engine.evalN(expr, digits);
    if (!(value instanceof IReal) || value.isIndeterminate() || value.isInfinity()) {
      throw new UnsupportedFunction(expr);
    }
    return ((IReal) value).apfloatValue();
  }

  private Node add(Node node) {
    nodes.add(node);
    return node;
  }

  private Node compile(IExpr expr) {
    final Node known = nodeOf.get(expr);
    if (known != null) {
      return known;
    }
    final Node node = newNode(expr);
    nodeOf.put(expr, node);
    return node;
  }

  private boolean isConstant(IExpr expr) {
    return expr.isFree(x -> nodeOf.get(x) instanceof Variable, true) && expr.isFree(time);
  }

  private Node newNode(IExpr expr) {
    if (isConstant(expr)) {
      return new Constant(number(expr));
    }
    if (expr.isPlus() || expr.isTimes()) {
      final IAST ast = (IAST) expr;
      Node result = compile(ast.arg1());
      for (int i = 2; i < ast.size(); i++) {
        final Node next = compile(ast.get(i));
        result = add(expr.isPlus() ? new Sum(result, next) : product(result, next));
      }
      return result;
    }
    if (expr.isPower()) {
      return power(expr.base(), expr.exponent());
    }
    if (!expr.isAST1()) {
      throw new UnsupportedFunction(expr);
    }
    final IExpr head = expr.head();
    final Node a = compile(expr.first());
    if (head == S.Sin || head == S.Sinh) {
      return sine(a, head == S.Sinh);
    }
    if (head == S.Cos || head == S.Cosh) {
      return sine(a, head == S.Cosh).cosine;
    }
    if (head == S.Log) {
      return add(new Logarithm(a));
    }
    if (head == S.Exp) {
      return add(new Exponential(a));
    }
    if (head == S.Tan || head == S.Tanh) {
      final Sine sine = sine(a, head == S.Tanh);
      return add(product(sine, reciprocal(sine.cosine)));
    }
    if (head == S.Cot || head == S.Coth) {
      final Sine sine = sine(a, head == S.Coth);
      return add(product(sine.cosine, reciprocal(sine)));
    }
    if (head == S.Sec || head == S.Sech) {
      return reciprocal(sine(a, head == S.Sech).cosine);
    }
    if (head == S.Csc || head == S.Csch) {
      return reciprocal(sine(a, head == S.Csch));
    }
    if (head == S.AiryAi || head == S.AiryAiPrime || head == S.AiryBi || head == S.AiryBiPrime) {
      final boolean second = head == S.AiryBi || head == S.AiryBiPrime;
      final Airy airy = (second ? airyBi : airyAi).computeIfAbsent(a,
          x -> (Airy) add(new Airy(x, second)));
      return head == S.AiryAi || head == S.AiryBi ? airy : airy.prime;
    }
    if (INTEGRALS.contains(head)) {
      final ISymbol x = F.Dummy();
      final IExpr derivative = engine.evaluate(F.D(F.unaryAST1(head, x), x));
      return add(new Integral(head, a, compile(F.subst(derivative, x, expr.first()))));
    }
    throw new UnsupportedFunction(expr);
  }

  private Node product(Node a, Node b) {
    return b instanceof Constant ? new Product(b, a) : new Product(a, b);
  }

  private Node reciprocal(Node a) {
    return add(new ConstantPower(a, MINUS_ONE, F.CN1));
  }

  private Sine sine(Node a, boolean hyperbolic) {
    return (hyperbolic ? hyperbolicSines : sines).computeIfAbsent(a,
        x -> (Sine) add(new Sine(x, hyperbolic)));
  }

  private Node power(IExpr base, IExpr exponent) {
    if (!isConstant(exponent)) {
      if (base == S.E) {
        return add(new Exponential(compile(exponent)));
      }
      return add(new Exponential(
          add(product(compile(exponent), compile(F.Log(base))))));
    }
    final Node a = compile(base);
    final int n = exponent.toIntDefault();
    if (n > 0 && n <= MAX_EXPANDED_POWER) {
      // also valid where the base is zero
      Node result = null;
      Node square = a;
      for (int rest = n; rest > 0; rest >>= 1) {
        if ((rest & 1) == 1) {
          result = result == null ? square : add(new Product(result, square));
        }
        if (rest > 1) {
          square = add(new Product(square, square));
        }
      }
      return result;
    }
    return add(new ConstantPower(a, number(exponent), exponent));
  }
}
