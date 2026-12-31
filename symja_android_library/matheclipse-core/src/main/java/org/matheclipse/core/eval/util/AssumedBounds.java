package org.matheclipse.core.eval.util;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * Bounds for the values of a real expression which follow from the bounds of its parts:
 * <code>x^2</code> is greater than <code>1</code> for <code>x&gt;1</code>, <code>E^a</code> is
 * smaller than <code>1</code> for <code>a&lt;0</code>, and <code>Re(z)</code> is between
 * <code>-1</code> and <code>1</code> for <code>Abs(z)&lt;1</code>.
 *
 * <p>
 * Every part is bounded on its own. The bounds are correct, but the best ones are only found if no
 * variable occurs twice.
 */
public final class AssumedBounds {

  /** The deepest nesting of functions which is looked at. */
  private static final int MAX_DEPTH = 8;

  /** <code>lower &lt;= x &lt;= upper</code>, where <code>null</code> is no bound. */
  private static final class Range {
    IExpr lower;
    boolean lowerOpen;
    IExpr upper;
    boolean upperOpen;

    Range(IExpr lower, boolean lowerOpen, IExpr upper, boolean upperOpen) {
      this.lower = lower;
      this.lowerOpen = lowerOpen;
      this.upper = upper;
      this.upperOpen = upperOpen;
    }

    boolean isNonNegative() {
      return lower != null && lower.isNonNegativeResult();
    }

    boolean isPositive() {
      return lower != null
          && (lower.isPositiveResult() || lowerOpen && lower.isNonNegativeResult());
    }
  }

  private final IAssumptions assumptions;
  private final EvalEngine engine;

  private AssumedBounds(IAssumptions assumptions, EvalEngine engine) {
    this.assumptions = assumptions;
    this.engine = engine;
  }

  /**
   * The sign of <code>x</code> under the assumptions: <code>2</code> if it is positive,
   * <code>1</code> if it isn't negative, <code>-1</code> if it isn't positive, <code>-2</code> if it
   * is negative, and <code>0</code> if nothing is known.
   */
  public static int sign(IExpr x, IAssumptions assumptions, EvalEngine engine) {
    if (!assumptions.hasRelations()) {
      return 0;
    }
    final Range range = new AssumedBounds(assumptions, engine).range(x, 0);
    if (range == null) {
      return 0;
    }
    if (range.isNonNegative()) {
      return range.isPositive() ? 2 : 1;
    }
    if (range.upper != null && range.upper.isNonPositiveResult()) {
      return range.upperOpen || range.upper.isNegativeResult() ? -2 : -1;
    }
    return 0;
  }

  /** @return <code>null</code> if <code>x</code> isn't known to be real */
  private Range range(IExpr x, int depth) {
    if (x.isNumericFunction(true)) {
      return x.isRealResult() ? new Range(x, false, x, false) : null;
    }
    if (depth > MAX_DEPTH) {
      return null;
    }
    Range assumed = assumedRange(x);
    if (assumed != null || x.isAST(S.Re, 2) || x.isAST(S.Im, 2)) {
      // Abs(x) < 3 is -3 < x < 3 for a real x
      final Range modulus = assumedRange(F.Abs(x));
      if (modulus != null && modulus.upper != null) {
        final Range symmetric = new Range(value(F.Negate(modulus.upper)), modulus.upperOpen,
            modulus.upper, modulus.upperOpen);
        assumed = assumed == null ? symmetric : intersection(assumed, symmetric);
      }
    }
    final Range derived = derivedRange(x, depth + 1);
    if (assumed == null || derived == null) {
      return assumed == null ? derived : assumed;
    }
    return intersection(assumed, derived);
  }

  private Range intersection(Range a, Range b) {
    final boolean isLower = b.lower == null
        || a.lower != null && (isLess(b.lower, a.lower) || !isLess(a.lower, b.lower) && a.lowerOpen);
    final boolean isUpper = b.upper == null
        || a.upper != null && (isLess(a.upper, b.upper) || !isLess(b.upper, a.upper) && a.upperOpen);
    final Range lower = isLower ? a : b;
    final Range upper = isUpper ? a : b;
    return new Range(lower.lower, lower.lowerOpen, upper.upper, upper.upperOpen);
  }

  private boolean isLess(IExpr x, IExpr y) {
    return engine.evalTrue(F.Less(x, y));
  }

  /** The bounds which are assumed for <code>x</code> itself. */
  private Range assumedRange(IExpr x) {
    final IAST intervals = assumptions.intervalData(x);
    if (intervals.isNIL() || intervals.isEmpty()
        || !intervals.forAll(interval -> interval.isList4())) {
      return x.isVariable() && x.isRealResult() ? new Range(null, true, null, true) : null;
    }
    // the hull of the intervals
    final IAST first = (IAST) intervals.first();
    final IAST last = (IAST) intervals.last();
    final boolean isBelow = isNumber(first.arg1());
    final boolean isAbove = isNumber(last.arg4());
    return new Range(isBelow ? first.arg1() : null, first.arg2() == S.Less,
        isAbove ? last.arg4() : null, last.arg3() == S.Less);
  }

  private static boolean isNumber(IExpr bound) {
    return bound.isNumericFunction(true) && !bound.isDirectedInfinity() && bound.isRealResult();
  }

  private Range derivedRange(IExpr x, int depth) {
    if (x.isPlus()) {
      Range sum = new Range(F.C0, false, F.C0, false);
      for (IExpr term : (IAST) x) {
        final Range r = range(term, depth);
        if (r == null) {
          return null;
        }
        sum = new Range(plus(sum.lower, r.lower), sum.lowerOpen || r.lowerOpen,
            plus(sum.upper, r.upper), sum.upperOpen || r.upperOpen);
      }
      return sum;
    }
    if (x.isTimes()) {
      Range product = new Range(F.C1, false, F.C1, false);
      IExpr number = F.C1;
      for (IExpr factor : (IAST) x) {
        if (factor.isNumericFunction(true)) {
          number = F.Times(number, factor);
          continue;
        }
        product = productOfNonNegative(product, range(factor, depth));
        if (product == null) {
          return null;
        }
      }
      number = engine.evaluate(number);
      return number.isOne() ? product : multiple(number, product);
    }
    if (x.isPower()) {
      return x.base().isNumericFunction(true) ? exponential(x.base(), range(x.exponent(), depth))
          : power(range(x.base(), depth), x.exponent());
    }
    if (x.isLog()) {
      final Range r = range(x.first(), depth);
      return r == null || !r.isPositive() ? null
          : new Range(r.lower.isZero() ? null : value(F.Log(r.lower)), r.lowerOpen,
              r.upper == null ? null : value(F.Log(r.upper)), r.upperOpen);
    }
    if (x.isAbs()) {
      return absoluteValue(x.first(), depth);
    }
    if (x.isAST(S.Re, 2) || x.isAST(S.Im, 2)) {
      final IExpr z = x.first();
      if (z.isPlus()) {
        // Re(x+y) is Re(x)+Re(y)
        return range(((IAST) z).mapThread(F.unaryAST1(x.head(), F.Slot1), 1), depth);
      }
      final Range modulus = assumedRange(F.Abs(z));
      if (modulus != null && modulus.upper != null) {
        return new Range(value(F.Negate(modulus.upper)), modulus.upperOpen, modulus.upper,
            modulus.upperOpen);
      }
    }
    return null;
  }

  private Range absoluteValue(IExpr z, int depth) {
    if (z.isTimes()) {
      Range product = new Range(F.C1, false, F.C1, false);
      for (IExpr factor : (IAST) z) {
        product = productOfNonNegative(product, range(engine.evaluate(F.Abs(factor)), depth));
        if (product == null) {
          break;
        }
      }
      return product == null ? new Range(F.C0, false, null, true) : product;
    }
    final Range real = range(z, depth);
    if (real != null) {
      return modulus(real);
    }
    // Abs(z) isn't smaller than Abs(Re(z)) and Abs(Im(z))
    Range result = new Range(F.C0, false, null, true);
    for (IExpr part : new IExpr[] {F.Re(z), F.Im(z)}) {
      Range r = assumedRange(part);
      if (r != null && !r.isNonNegative()) {
        r = multiple(F.CN1, r);
      }
      if (r != null && r.isNonNegative()) {
        result = intersection(result, new Range(r.lower, r.lowerOpen, null, true));
      }
    }
    return result;
  }

  /** The bounds of <code>Abs(x)</code> for a real <code>x</code>. */
  private Range modulus(Range real) {
    if (real.isNonNegative()) {
      return real;
    }
    final Range negative = multiple(F.CN1, real);
    if (negative.isNonNegative()) {
      return negative;
    }
    final Range bounds = new Range(F.C0, false, null, true);
    if (real.lower != null && real.upper != null) {
      final boolean isLower = isLess(real.upper, negative.upper);
      bounds.upper = isLower ? negative.upper : real.upper;
      bounds.upperOpen = isLower ? real.lowerOpen
          : real.upperOpen && (real.lowerOpen || isLess(negative.upper, real.upper));
    }
    return bounds;
  }

  /** <code>number*x</code> for a real number other than 0. */
  private Range multiple(IExpr number, Range x) {
    if (!number.isRealResult() || number.isZero()) {
      return null;
    }
    final IExpr lower = x.lower == null ? null : value(F.Times(number, x.lower));
    final IExpr upper = x.upper == null ? null : value(F.Times(number, x.upper));
    return number.isNegativeResult() ? new Range(upper, x.upperOpen, lower, x.lowerOpen)
        : number.isPositiveResult() ? new Range(lower, x.lowerOpen, upper, x.upperOpen) : null;
  }

  /** @return <code>null</code> if one of the factors may be negative */
  private Range productOfNonNegative(Range x, Range y) {
    if (x == null || y == null || !x.isNonNegative() || !y.isNonNegative()) {
      return null;
    }
    final IExpr lower = value(F.Times(x.lower, y.lower));
    final boolean lowerOpen = lower.isPositiveResult() ? x.lowerOpen || y.lowerOpen
        : x.isPositive() && y.isPositive();
    if (x.upper == null || y.upper == null) {
      return new Range(lower, lowerOpen, null, true);
    }
    final IExpr upper = value(F.Times(x.upper, y.upper));
    return new Range(lower, lowerOpen, upper,
        upper.isPositiveResult() && (x.upperOpen || y.upperOpen));
  }

  /** <code>base^x</code> for a positive number <code>base</code>. */
  private Range exponential(IExpr base, Range x) {
    if (x == null || !base.isPositiveResult() || base.isOne()) {
      return null;
    }
    if (isLess(F.C1, base)) {
      return new Range(x.lower == null ? F.C0 : powerBound(base, x.lower, true),
          x.lower == null || x.lowerOpen, powerBound(base, x.upper, false), x.upperOpen);
    }
    return isLess(base, F.C1)
        ? new Range(x.upper == null ? F.C0 : powerBound(base, x.upper, true),
            x.upper == null || x.upperOpen, powerBound(base, x.lower, false), x.lowerOpen)
        : null;
  }

  /** The largest binary logarithm of a power which is computed. */
  private static final double MAX_BITS = 4096.0;

  /**
   * A lower or upper bound of the power <code>base^exponent</code> of two real numbers: the power
   * itself, or one with a smaller exponent if it is very large or very small.
   *
   * @param base a number which is only negative for an odd integer <code>exponent</code>
   * @return <code>null</code> if there is no bound
   */
  private IExpr powerBound(IExpr base, IExpr exponent, boolean isLower) {
    if (base == null || exponent == null) {
      return null;
    }
    if (base.isZero() || base.isOne() || base.isMinusOne()) {
      return value(F.Power(base, exponent));
    }
    if (base.isNegativeResult()) {
      final IExpr bound = powerBound(value(F.Negate(base)), exponent, !isLower);
      return bound == null ? null : value(F.Negate(bound));
    }
    final double e = Math.abs(toDouble(exponent));
    final double b = toDouble(base);
    double bits = Math.abs(Math.log(b) / Math.log(2.0));
    if (base.isRational()) {
      final IRational r = (IRational) base;
      bits = Math.max(bits, Math.max(r.numerator().bitLength(), r.denominator().bitLength()));
    }
    if (Double.isNaN(e) || Double.isNaN(bits)) {
      return null;
    }
    if (e <= 1.0 || e * bits <= MAX_BITS) {
      return value(F.Power(base, exponent));
    }
    final boolean isLarge = isLess(F.C1, base) == exponent.isPositiveResult();
    if (isLarge != isLower) {
      return isLower ? F.C0 : null;
    }
    // the exponent is larger than k
    final long k = Math.max(1L, (long) (MAX_BITS / bits));
    return value(F.Power(base, F.ZZ(exponent.isPositiveResult() ? k : -k)));
  }

  /** The machine number, which may be infinite, or NaN if <code>x</code> has no such value. */
  private double toDouble(IExpr x) {
    try {
      return x.isInteger() ? ((IInteger) x).toBigNumerator().doubleValue() : x.evalf();
    } catch (ArgumentTypeException | ArithmeticException e) {
      return Double.NaN;
    }
  }

  /** <code>x^exponent</code> for a rational number <code>exponent</code>. */
  private Range power(Range x, IExpr exponent) {
    if (x == null || !exponent.isRational() || exponent.isZero()) {
      return null;
    }
    if (exponent.isNegative()) {
      final Range r = power(x, engine.evaluate(F.Negate(exponent)));
      if (r == null || !r.isPositive()) {
        return null;
      }
      return new Range(r.upper == null ? F.C0 : value(F.Power(r.upper, F.CN1)),
          r.upper == null || r.upperOpen,
          r.lower.isZero() ? null : value(F.Power(r.lower, F.CN1)), r.lowerOpen);
    }
    final boolean isEven = exponent.isInteger() && engine.evalTrue(F.EvenQ(exponent));
    if (!x.isNonNegative()) {
      if (!exponent.isInteger()) {
        return null;
      }
      if (isEven) {
        return power(modulus(x), exponent);
      }
    }
    return new Range(powerBound(x.lower, exponent, true), x.lowerOpen,
        powerBound(x.upper, exponent, false), x.upperOpen);
  }

  private IExpr plus(IExpr x, IExpr y) {
    return x == null || y == null ? null : value(F.Plus(x, y));
  }

  private IExpr value(IExpr x) {
    return engine.evaluate(x);
  }
}
