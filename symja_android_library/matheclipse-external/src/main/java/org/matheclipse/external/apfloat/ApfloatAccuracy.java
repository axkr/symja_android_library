package org.matheclipse.external.apfloat;

import java.util.function.LongFunction;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * How many digits of an arbitrary precision number are correct, and the size of a number, which
 * decides it.
 */
public final class ApfloatAccuracy {

  /** The working digits of {@link #roundedLog10Abs(Apfloat)}. */
  private static final long ZERO_PRECISION_LOG_DIGITS = 30;

  /** The most digits of the argument {@link #roundedLog10Abs(Apfloat)} works with. */
  private static final long MAX_LOG_DIGITS = 110;

  /** With more zeros than these in the distance of a number to 1 its logarithm is a series. */
  private static final long MAX_LOST_LOG_DIGITS = 20;

  private ApfloatAccuracy() {}

  /**
   * The exponent <code>e</code> with <code>b^(e-1) &lt;= x &lt; b^e</code>.
   *
   * <p>
   * A power of the base comes out of the working precision a few units off; a mantissa that
   * close to <code>1</code> is a power and is taken as <code>1/b</code>.
   *
   * @param x a positive number
   * @param b a base greater than 1
   * @param toleranceDigits a mantissa closer to <code>1</code> than
   *        <code>10^(-toleranceDigits)</code> is taken as <code>1</code>
   * @param mantissa receives <code>x/b^e</code>
   */
  public static long locateExponent(Apfloat x, Apfloat b, long toleranceDigits,
      Apfloat[] mantissa) {
    long e = ApfloatMath.floor(ApfloatMath.log(x).divide(ApfloatMath.log(b))).longValue() + 1L;
    Apfloat m = x.divide(ApfloatMath.pow(b, e));
    final Apfloat almostOne =
        new Apfloat(1).subtract(ApfloatMath.scale(new Apfloat(1), -Math.max(1L, toleranceDigits)));
    if (m.compareTo(almostOne) >= 0) {
      m = m.divide(b);
      e++;
    } else if (m.multiply(b).compareTo(almostOne) < 0) {
      m = m.multiply(b);
      e--;
    }
    if (m.multiply(b).compareTo(almostOne) >= 0 && m.multiply(b).compareTo(new Apfloat(1)) < 0) {
      // a power of the base just below 1/b
      m = new Apfloat(1).divide(b);
    }
    mantissa[0] = m;
    return e;
  }

  /** Arithmetic with guard digits beyond machine precision, and rounding only. */
  public static FixedPrecisionApcomplexHelper guardedArithmetic(long guardDigits) {
    return new FixedPrecisionApcomplexHelper(
        ApfloatNumbers.MACHINE_PRECISION + guardDigits);
  }

  /** The digits of a part which are known to the accuracy, or <code>0</code> if none is. */
  public static Apfloat knownPart(final Apfloat part, final double accuracy10) {
    if (part.signum() == 0) {
      return Apfloat.ZERO;
    }
    final double precision = accuracy10 + ApfloatSignificance.log10Abs(part);
    return precision <= 0.0 ? Apfloat.ZERO : part.precision(Math.max(1L, Math.round(precision)));
  }

  /**
   * <code>Log10(Abs(x))</code> of a nonzero number rounded once to a double: taken from the stored
   * digits with guard digits, not from the logarithm of <code>x</code> already rounded to a machine
   * number, which can be an ulp off. Next to <code>1</code> the logarithm has the digits of the
   * distance to <code>1</code> only.
   *
   * @param x a nonzero number
   */
  public static double roundedLog10Abs(final Apfloat x) {
    // an exact number has all its digits
    final Apfloat size =
        ApfloatMath.abs(x.precision(Math.max(x.precision(), ZERO_PRECISION_LOG_DIGITS)));
    final boolean nextToOne = size.scale() == 0L || size.scale() == 1L;
    final Apfloat distance = nextToOne ? size.subtract(Apfloat.ONE) : size;
    if (distance.signum() == 0) {
      return 0.0;
    }
    final long lost = nextToOne ? Math.max(0L, -distance.scale()) : 0L;
    if (lost > MAX_LOST_LOG_DIGITS) {
      // Log(1+d) = d-d^2/2+..., the next term has the relative size d^2/3
      final Apfloat d = distance.precision(ZERO_PRECISION_LOG_DIGITS);
      final Apfloat ln = d.subtract(d.multiply(d).divide(new Apfloat(2)));
      return ApfloatNumbers
          .nearestDouble(ln.divide(ApfloatMath.log(new Apfloat(10, ZERO_PRECISION_LOG_DIGITS))));
    }
    final long precision = x.precision() == Apfloat.INFINITE ? ZERO_PRECISION_LOG_DIGITS
        : Math.min(Math.max(x.precision(), ZERO_PRECISION_LOG_DIGITS), MAX_LOG_DIGITS);
    // the integer part of the logarithm needs digits of its own beyond the ones of the fraction
    final long digits = precision + lost
        + Math.max(1L, (long) Math.ceil(Math.log10(Math.abs(size.scale()) + 1.0)));
    return ApfloatNumbers
        .nearestDouble(ApfloatMath.log(size.precision(digits), new Apfloat(10, digits)));
  }

  /**
   * An arbitrary precision evaluation for a machine result whose series cancels: the working
   * precision is raised by 20 digits until two evaluations agree to the digits of a double (the
   * cancellation of a value next to a zero isn't known in advance).
   *
   * @param evaluation the value at the given number of digits
   * @param digits the first working precision
   * @return <code>null</code> if no two evaluations up to 300 digits agree
   */
  public static Apcomplex agreeingEvaluation(LongFunction<Apcomplex> evaluation,
      long digits) {
    // compared as arbitrary precision numbers: both can be beyond the range of a double
    final Apfloat tolerance = new Apfloat("1e-17");
    Apcomplex previous = evaluation.apply(digits);
    for (long d = digits + 20; d <= 300; d += 20) {
      ApfloatHelperShim.checkInterrupted();
      Apcomplex next = evaluation.apply(d);
      if (ApcomplexMath.abs(next.subtract(previous))
          .compareTo(ApcomplexMath.abs(next).multiply(tolerance)) <= 0) {
        return next;
      }
      previous = next;
    }
    return null;
  }

  public static boolean negligible(Apcomplex term, Apcomplex sum,
      FixedPrecisionApfloatHelper h) {
    Apfloat size = ApcomplexMath.abs(term);
    if (size.signum() == 0) {
      return true;
    }
    Apfloat total = ApcomplexMath.abs(sum);
    return total.signum() != 0 && size.scale() < total.scale() - h.precision();
  }

  /** <code>Log(Abs(x))</code> as a double, also beyond the range of a double. */
  public static double logAbs(Apfloat x) {
    final long scale = x.scale();
    // the mantissa in [0.1, 1)
    final double mantissa = Math.abs(ApfloatMath.scale(x, -scale).doubleValue());
    return Math.log(mantissa) + scale * Math.log(10.0);
  }

  /** Test if the ratio of two magnitudes is below the range of a double. */
  public static boolean tiny(Apfloat size, Apfloat previous) {
    return size.scale() - previous.scale() < -300L;
  }

  /**
   * A part with the digits it has to an accuracy, at most the precision; the part itself if it
   * has all of them, zero if none.
   */
  public static Apfloat agreedPart(Apfloat part, double accuracy, long precision) {
    if (part.signum() == 0) {
      return part;
    }
    final long digits = (long) Math.floor(accuracy + log10AbsOfLeadingDigits(part));
    if (digits >= precision) {
      return part;
    }
    return digits <= 0 ? Apfloat.ZERO : part.precision(digits);
  }

  /** The decimal logarithm of the absolute value of a number other than zero. */
  public static double log10AbsOfLeadingDigits(Apcomplex z) {
    return ApfloatSignificance
        .log10Abs(ApcomplexMath.abs(z.precision(Math.min(z.precision(), 20L))));
  }

  /**
   * Test if a part of two complex results agrees in the digits of the precision at its own size,
   * or both are below the last digit of the larger number.
   */
  public static boolean partAgrees(Apfloat a, Apfloat b, Apfloat difference, long last,
      long precision) {
    final long scale = Math.max(a.signum() == 0 ? Long.MIN_VALUE : a.scale(),
        b.signum() == 0 ? Long.MIN_VALUE : b.scale());
    if (scale <= last) {
      return true;
    }
    return withinUnits(ApfloatMath.abs(difference.precision(10)), scale - precision);
  }

  /** Test if a difference is less than two units of the digit at <code>10^last</code>. */
  public static boolean withinUnits(Apfloat size, long last) {
    return size.signum() == 0 || size.scale() < last + 1
        || (size.scale() == last + 1 && ApfloatMath.scale(size, -last).doubleValue() <= 2.0);
  }

  /** A fraction like <code>1/2</code> leaves at least so many of the digits unused. */
  private static final long EXACT_FREE_DIGITS = 8L;

  /**
   * The accuracy of a value of an exact number which isn't the number itself, but rounded to the
   * digits of its precision; <code>Infinity</code> for every other value.
   *
   * @param rounded <code>true</code> if also an integer <code>value</code> is a rounded one
   */
  public static double roundingAccuracy(final Apfloat value, final boolean rounded) {
    final long precision = value.precision();
    if (value.signum() == 0 || precision == Apfloat.INFINITE
        || (!rounded && (value.isInteger() || value.size() <= precision - EXACT_FREE_DIGITS))) {
      return Double.POSITIVE_INFINITY;
    }
    return precision - ApfloatSignificance.log10Abs(value);
  }
}
