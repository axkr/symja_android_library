package org.matheclipse.core.sympy.series;

import java.util.TreeMap;
import java.util.TreeSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.sympy.exception.ValueError;

/**
 * Fourier series. Ported from
 * <a href="https://github.com/sympy/sympy/blob/master/sympy/series/fourier.py">sympy/series/fourier.py</a>
 *
 * <p>
 * The lazy <code>FourierSeries</code> sequence object of sympy isn't ported. The coefficients and
 * the truncated series are returned as expressions.
 */
public class Fourier {

  private Fourier() {}

  /**
   * Integrate <code>function</code> from <code>lower</code> to <code>upper</code>.
   *
   * @return {@link F#NIL} if the integral can't be evaluated in closed form
   */
  private static IExpr integrate(IExpr function, IExpr x, IExpr lower, IExpr upper, IExpr n,
      EvalEngine engine) {
    IExpr integral = engine.evaluate(F.Integrate(function, F.List(x, lower, upper)));
    if (!integral.isFree(S.Integrate, true) || integral.isIndeterminate()
        || integral.isDirectedInfinity()) {
      return F.NIL;
    }
    if (!n.isNumber()) {
      // n is assumed to be an integer
      integral = engine.evaluate(F.Simplify(integral, F.Element(n, S.Integers)));
    }
    return integral;
  }

  private static void checkLimits(IExpr x, IExpr lower, IExpr upper) {
    if (!x.isVariable()) {
      throw new ValueError("Invalid limits given: " + x);
    }
    if (lower.isDirectedInfinity() || upper.isDirectedInfinity()) {
      throw new ValueError("Both the start and end value should be bounded");
    }
  }

  /**
   * Returns the coefficient <code>a(n)</code> of the term <code>Cos(2*n*Pi*x/L)</code> in the
   * Fourier series of <code>function</code> over the interval <code>(lower, upper)</code> with
   * <code>L = upper - lower</code>:
   *
   * <pre>
   * a(n) = 2/L * Integrate(function * Cos(2*n*Pi*x/L), {x, lower, upper})
   * </pre>
   *
   * <p>
   * <b>Note:</b> the constant term of the Fourier series is <code>a(0)/2</code>.
   *
   * @param n an integer or a symbol, which is assumed to be an integer
   * @return {@link F#NIL} if the integral can't be evaluated in closed form
   */
  public static IExpr fourierCosCoefficient(IExpr function, IExpr x, IExpr lower, IExpr upper,
      IExpr n, EvalEngine engine) {
    // x, L = limits[0], limits[2] - limits[1]
    // cos_term = cos(2*n*pi*x / L)
    // formula = 2 * cos_term * integrate(func * cos_term, limits) / L
    checkLimits(x, lower, upper);
    IExpr L = engine.evaluate(F.Subtract(upper, lower));
    IExpr cosTerm = F.Cos(F.Times(F.C2, n, S.Pi, x, F.Power(L, F.CN1)));
    IExpr integral = integrate(F.Times(function, cosTerm), x, lower, upper, n, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C2, integral, F.Power(L, F.CN1)));
  }

  /**
   * Returns the coefficient <code>b(n)</code> of the term <code>Sin(2*n*Pi*x/L)</code> in the
   * Fourier series of <code>function</code> over the interval <code>(lower, upper)</code> with
   * <code>L = upper - lower</code>:
   *
   * <pre>
   * b(n) = 2/L * Integrate(function * Sin(2*n*Pi*x/L), {x, lower, upper})
   * </pre>
   *
   * @param n an integer or a symbol, which is assumed to be an integer
   * @return {@link F#NIL} if the integral can't be evaluated in closed form
   */
  public static IExpr fourierSinCoefficient(IExpr function, IExpr x, IExpr lower, IExpr upper,
      IExpr n, EvalEngine engine) {
    // x, L = limits[0], limits[2] - limits[1]
    // sin_term = sin(2*n*pi*x / L)
    // 2 * sin_term * integrate(func * sin_term, limits) / L
    checkLimits(x, lower, upper);
    IExpr L = engine.evaluate(F.Subtract(upper, lower));
    IExpr sinTerm = F.Sin(F.Times(F.C2, n, S.Pi, x, F.Power(L, F.CN1)));
    IExpr integral = integrate(F.Times(function, sinTerm), x, lower, upper, n, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C2, integral, F.Power(L, F.CN1)));
  }

  /**
   * Returns the coefficient <code>c(n)</code> of the term <code>E^(2*I*n*Pi*x/L)</code> in the
   * exponential Fourier series of <code>function</code> over the interval
   * <code>(lower, upper)</code> with <code>L = upper - lower</code>:
   *
   * <pre>
   * c(n) = 1/L * Integrate(function * E^(-2*I*n*Pi*x/L), {x, lower, upper})
   * </pre>
   *
   * @param n an integer or a symbol, which is assumed to be an integer
   * @return {@link F#NIL} if the integral can't be evaluated in closed form
   */
  public static IExpr fourierExpCoefficient(IExpr function, IExpr x, IExpr lower, IExpr upper,
      IExpr n, EvalEngine engine) {
    checkLimits(x, lower, upper);
    IExpr L = engine.evaluate(F.Subtract(upper, lower));
    IExpr expTerm = F.Exp(F.Times(F.CN2, F.CI, n, S.Pi, x, F.Power(L, F.CN1)));
    IExpr integral = integrate(F.Times(function, expTerm), x, lower, upper, n, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(integral, F.Power(L, F.CN1)));
  }

  /**
   * Computes the Fourier trigonometric series expansion of <code>function</code> over the interval
   * <code>(lower, upper)</code> up to the harmonic <code>order</code>:
   *
   * <pre>
   * a(0)/2 + Sum(a(n)*Cos(2*n*Pi*x/L) + b(n)*Sin(2*n*Pi*x/L), {n, 1, order})
   * </pre>
   *
   * @return {@link F#NIL} if the integrals can't be evaluated in closed form
   */
  public static IExpr fourierSeries(IExpr function, IExpr x, IExpr lower, IExpr upper, int order,
      EvalEngine engine) {
    // >>> s = fourier_series(x**2, (x, -pi, pi))
    // >>> s.truncate(n=3)
    // -4*cos(x) + cos(2*x) + pi**2/3
    if (order < 0) {
      throw new ValueError("Non-negative order expected.");
    }
    checkLimits(x, lower, upper);
    IExpr L = engine.evaluate(F.Subtract(upper, lower));
    if (function.isFree(x)) {
      // if x not in f.free_symbols: return f
      return function;
    }
    IExpr a0 = fourierCosCoefficient(function, x, lower, upper, F.C0, engine);
    if (a0.isNIL()) {
      return F.NIL;
    }
    IASTAppendable series = F.PlusAlloc(2 * order + 1);
    series.append(F.Times(F.C1D2, a0));
    for (int k = 1; k <= order; k++) {
      IExpr n = F.ZZ(k);
      IExpr arg = F.Times(F.C2, n, S.Pi, x, F.Power(L, F.CN1));
      IExpr an = fourierCosCoefficient(function, x, lower, upper, n, engine);
      if (an.isNIL()) {
        return F.NIL;
      }
      IExpr bn = fourierSinCoefficient(function, x, lower, upper, n, engine);
      if (bn.isNIL()) {
        return F.NIL;
      }
      series.append(F.Times(an, F.Cos(arg)));
      series.append(F.Times(bn, F.Sin(arg)));
    }
    return engine.evaluate(series);
  }

  /**
   * Computes the exponential Fourier series expansion of <code>function</code> over the interval
   * <code>(lower, upper)</code>:
   *
   * <pre>
   * Sum(c(n)*E^(2*I*n*Pi*x/L), {n, -order, order})
   * </pre>
   *
   * @return {@link F#NIL} if the integrals can't be evaluated in closed form
   */
  public static IExpr fourierExpSeries(IExpr function, IExpr x, IExpr lower, IExpr upper,
      int order, EvalEngine engine) {
    if (order < 0) {
      throw new ValueError("Non-negative order expected.");
    }
    checkLimits(x, lower, upper);
    IExpr L = engine.evaluate(F.Subtract(upper, lower));
    IASTAppendable series = F.PlusAlloc(2 * order + 1);
    for (int k = -order; k <= order; k++) {
      IExpr n = F.ZZ(k);
      IExpr cn = fourierExpCoefficient(function, x, lower, upper, n, engine);
      if (cn.isNIL()) {
        return F.NIL;
      }
      series.append(F.Times(cn, F.Exp(F.Times(F.C2, F.CI, n, S.Pi, x, F.Power(L, F.CN1)))));
    }
    return engine.evaluate(series);
  }

  /**
   * Computes the Fourier cosine series (i.e. the Fourier series of the even extension) of
   * <code>function</code> given on the interval <code>(0, upper)</code>.
   *
   * @return {@link F#NIL} if the integrals can't be evaluated in closed form
   */
  public static IExpr fourierCosSeries(IExpr function, IExpr x, IExpr upper, int order,
      EvalEngine engine) {
    return halfRangeSeries(function, x, upper, order, true, engine);
  }

  /**
   * Computes the Fourier sine series (i.e. the Fourier series of the odd extension) of
   * <code>function</code> given on the interval <code>(0, upper)</code>.
   *
   * @return {@link F#NIL} if the integrals can't be evaluated in closed form
   */
  public static IExpr fourierSinSeries(IExpr function, IExpr x, IExpr upper, int order,
      EvalEngine engine) {
    return halfRangeSeries(function, x, upper, order, false, engine);
  }

  /**
   * The coefficient of the term <code>Cos(n*Pi*x/upper)</code> (or <code>Sin(n*Pi*x/upper)</code>)
   * in the half range expansion of <code>function</code> given on the interval
   * <code>(0, upper)</code>:
   *
   * <pre>
   * 2/upper * Integrate(function * Cos(n*Pi*x/upper), {x, 0, upper})
   * </pre>
   *
   * @return {@link F#NIL} if the integral can't be evaluated in closed form
   */
  public static IExpr halfRangeCoefficient(IExpr function, IExpr x, IExpr upper, IExpr n,
      boolean cosine, EvalEngine engine) {
    checkLimits(x, F.C0, upper);
    IExpr arg = F.Times(n, S.Pi, x, F.Power(upper, F.CN1));
    IExpr term = cosine ? F.Cos(arg) : F.Sin(arg);
    IExpr integral = integrate(F.Times(function, term), x, F.C0, upper, n, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C2, integral, F.Power(upper, F.CN1)));
  }

  private static IExpr halfRangeSeries(IExpr function, IExpr x, IExpr upper, int order,
      boolean cosine, EvalEngine engine) {
    if (order < 0) {
      throw new ValueError("Non-negative order expected.");
    }
    IASTAppendable series = F.PlusAlloc(order + 1);
    if (cosine) {
      IExpr a0 = halfRangeCoefficient(function, x, upper, F.C0, true, engine);
      if (a0.isNIL()) {
        return F.NIL;
      }
      series.append(F.Times(F.C1D2, a0));
    }
    for (int k = 1; k <= order; k++) {
      IExpr n = F.ZZ(k);
      IExpr coefficient = halfRangeCoefficient(function, x, upper, n, cosine, engine);
      if (coefficient.isNIL()) {
        return F.NIL;
      }
      IExpr arg = F.Times(n, S.Pi, x, F.Power(upper, F.CN1));
      series.append(F.Times(coefficient, cosine ? F.Cos(arg) : F.Sin(arg)));
    }
    return engine.evaluate(series);
  }

  /** The largest degree in <code>x</code> and the largest number of terms of a harmonic sum. */
  private static final int MAX_HARMONIC_DEGREE = 64;

  private static final int MAX_HARMONIC_TERMS = 256;

  /**
   * A sum of terms <code>c*x^m*E^(I*k*b*x)</code> with integers <code>m>=0</code> and
   * <code>k</code>, for example every polynomial in <code>x, Sin(k*b*x), Cos(k*b*x)</code>.
   */
  public static final class HarmonicSum {
    /** <code>k -> (m -> c)</code> */
    private final TreeMap<Integer, TreeMap<Integer, IExpr>> terms = new TreeMap<>();
    /** Half of the period */
    private final IExpr halfPeriod;

    private HarmonicSum(IExpr b) {
      this.halfPeriod = F.Divide(S.Pi, b);
    }

    /**
     * Write <code>function</code> as a harmonic sum.
     *
     * @param b a positive real number, the base frequency
     * @return <code>null</code> if the function isn't a harmonic sum
     */
    public static HarmonicSum of(IExpr function, IExpr x, IExpr b, EvalEngine engine) {
      if (!isCandidate(function, x)) {
        return null;
      }
      final IExpr expanded = engine.evaluate(F.Expand(F.TrigToExp(function)));
      final IAST summands = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
      if (summands.argSize() > MAX_HARMONIC_TERMS) {
        return null;
      }
      final HarmonicSum result = new HarmonicSum(b);
      for (IExpr summand : summands) {
        if (!result.add(summand, x, b, engine)) {
          return null;
        }
      }
      return result;
    }

    private static boolean isCandidate(IExpr f, IExpr x) {
      if (f.isFree(x, true) || f.equals(x)) {
        return true;
      }
      if (f.isPlus() || f.isTimes()) {
        return ((IAST) f).forAll(arg -> isCandidate(arg, x));
      }
      if (f.isPower() && f.exponent().isInteger() && f.exponent().isPositive()) {
        return f.exponent().toIntDefault() > 0
            && f.exponent().toIntDefault() <= MAX_HARMONIC_DEGREE && isCandidate(f.base(), x);
      }
      final IExpr argument = f.isExp() ? f.exponent()
          : f.isSin() || f.isCos() ? f.first() : F.NIL;
      return argument.isPresent() && argument.isPolynomialOfMaxDegree(x, 1);
    }

    private boolean add(IExpr summand, IExpr x, IExpr b, EvalEngine engine) {
      final IASTAppendable factor = F.TimesAlloc(4);
      int degree = 0;
      IExpr exponent = F.C0;
      for (IExpr arg : summand.isTimes() ? (IAST) summand : F.Times(summand)) {
        if (arg.isFree(x, true)) {
          factor.append(arg);
        } else if (arg.equals(x)) {
          degree++;
        } else if (arg.isPower() && arg.base().equals(x) && arg.exponent().toIntDefault() > 0) {
          degree += arg.exponent().toIntDefault();
        } else if (arg.isExp()) {
          exponent = engine.evaluate(F.Plus(exponent, arg.exponent()));
        } else {
          return false;
        }
      }
      if (degree > MAX_HARMONIC_DEGREE) {
        return false;
      }
      final IExpr frequency = engine.evaluate(F.D(exponent, x));
      final int k = engine
          .evaluate(F.Simplify(F.Divide(frequency, F.Times(F.CI, b)))).toIntDefault();
      if (F.isNotPresent(k)) {
        return false;
      }
      factor.append(F.Exp(F.subst(exponent, x, F.C0)));
      terms.computeIfAbsent(k, key -> new TreeMap<>()).merge(degree, engine.evaluate(factor),
          (c1, c2) -> engine.evaluate(F.Plus(c1, c2)));
      return true;
    }

    /** The frequencies <code>k</code> of the terms and <code>0</code>. */
    public TreeSet<Integer> frequencies() {
      final TreeSet<Integer> result = new TreeSet<>(terms.keySet());
      result.add(0);
      return result;
    }

    /** Whether no term has a power of <code>x</code>. */
    public boolean isTrigonometric() {
      return terms.values().stream().allMatch(m -> m.lastKey() == 0);
    }

    /** The mean of <code>f(x)*E^(-I*n*b*x)</code> over a period for the integer <code>n</code>. */
    public IExpr coefficient(int n, EvalEngine engine) {
      final IASTAppendable sum = F.PlusAlloc(8);
      terms.forEach((k, monomials) -> monomials.forEach((m, c) -> sum.append(
          F.Times(c, n == k ? meanOfPower(m) : meanOfHarmonic(m, F.ZZ(n - k)),
              n == k || ((n - k) & 1) == 0 ? F.C1 : F.CN1))));
      return engine.evaluate(F.Expand(sum));
    }

    /**
     * The mean value of <code>f(x)*E^(-I*n*b*x)</code> over a period for an integer variable
     * <code>n</code> which is none of the {@link #frequencies()}, without the factor
     * <code>(-1)^n</code>.
     */
    public IExpr genericCoefficient(IExpr n, EvalEngine engine) {
      final IASTAppendable sum = F.PlusAlloc(8);
      terms.forEach((k, monomials) -> monomials.forEach((m, c) -> sum.append(F.Times(c,
          meanOfHarmonic(m, F.Subtract(n, F.ZZ(k))), (k & 1) == 0 ? F.C1 : F.CN1))));
      return engine.evaluate(F.Factor(sum));
    }

    /** The mean value of <code>x^m</code> over a period. */
    private IExpr meanOfPower(int m) {
      return (m & 1) == 1 ? F.C0 : F.Times(F.QQ(1, m + 1), F.Power(halfPeriod, m));
    }

    /**
     * The mean value of <code>x^m*E^(-I*j*b*x)</code> over a period for an integer
     * <code>j!=0</code>, without the factor <code>(-1)^j</code>. Integration by parts gives
     * <code>M(m) = (h^(m-1)*(1-(-1)^m)/2 - m*M(m-1)) / (-I*j*b)</code> with the half period
     * <code>h</code>.
     */
    private IExpr meanOfHarmonic(int m, IExpr j) {
      IExpr mean = F.C0;
      final IExpr reciprocal =
          F.Divide(F.Times(F.CI, halfPeriod), F.Times(j, S.Pi));
      for (int i = 1; i <= m; i++) {
        final IExpr boundary = (i & 1) == 1 ? F.Power(halfPeriod, i - 1) : F.C0;
        mean = F.Times(reciprocal, F.Subtract(boundary, F.Times(F.ZZ(i), mean)));
      }
      return mean;
    }
  }
}
