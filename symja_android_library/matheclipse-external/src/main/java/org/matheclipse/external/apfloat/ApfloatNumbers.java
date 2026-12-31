package org.matheclipse.external.apfloat;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;

/**
 * Conversions of arbitrary precision numbers from and to other number types and texts, tests of their
 * value, and changes of their precision.
 */
public final class ApfloatNumbers {

  /** The decimal digits of a machine number. */
  static final long MACHINE_PRECISION = 16L;

  /** The decimal digits from which a machine number is rounded. */
  public static final long MACHINE_ROUNDING_DIGITS = 30;

  /** From this many bits beyond the precision on, an integer is cut before it is converted. */
  private static final int LONG_INTEGER_BITS = 4096;

  private ApfloatNumbers() {}

  /**
   * The text of an arbitrary precision real which is read back with the same precision: the
   * significant digits are padded with zeros to the precision, and the text always has a decimal
   * point, so <code>N(1/4, 30)</code> is written as <code>2.50000000000000000000000000000e-1</code>.
   */
  public static String numberText(Apfloat value) {
    String text = value.toString();
    long precision = value.precision();
    if (value.signum() == 0 || precision == Apfloat.INFINITE) {
      return text;
    }
    int exponentStart = text.indexOf('e');
    String mantissa = exponentStart < 0 ? text : text.substring(0, exponentStart);
    String exponent = exponentStart < 0 ? "" : text.substring(exponentStart);
    long significantDigits = 0;
    for (int i = 0; i < mantissa.length(); i++) {
      char ch = mantissa.charAt(i);
      if (ch >= '1' && ch <= '9' || (ch == '0' && significantDigits > 0)) {
        significantDigits++;
      }
    }
    StringBuilder buf = new StringBuilder(mantissa);
    if (mantissa.indexOf('.') < 0) {
      buf.append('.');
    }
    for (long i = significantDigits; i < precision; i++) {
      buf.append('0');
    }
    return buf.append(exponent).toString();
  }

  public static boolean isZeroValue(final Apcomplex z) {
    return isZero(z);
  }

  /** Test for the exact zero, not within a tolerance as {@link ApfloatTolerance#isZero(Apcomplex)}. */
  public static boolean isZero(Apcomplex z) {
    return z.real().signum() == 0 && z.imag().signum() == 0;
  }

  static boolean isReal(Apcomplex z) {
    return z.imag().signum() == 0;
  }

  static boolean isInteger(Apcomplex z) {
    return isReal(z) && z.real().isInteger();
  }

  static boolean isNonPositiveInteger(Apcomplex z) {
    return isInteger(z) && z.real().signum() <= 0;
  }

  /** The absolute value as a double, infinite or <code>0</code> beyond the range of a double. */
  static double magnitude(Apcomplex z) {
    return Math.hypot(z.real().doubleValue(), z.imag().doubleValue());
  }

  /**
   * A number with the precision for each of its parts. <code>Apcomplex.precision()</code> gives
   * the two parts one accuracy, the one of the larger part.
   */
  public static Apcomplex precisionOfParts(Apcomplex z, long precision) {
    final Apfloat re = z.real();
    final Apfloat im = z.imag();
    return new Apcomplex(re.signum() == 0 ? re : re.precision(precision),
        im.signum() == 0 ? im : im.precision(precision));
  }

  /** <code>z</code> with {@link #MACHINE_ROUNDING_DIGITS} digits, taken as exact. */
  public static Apcomplex wide(final Apcomplex z) {
    return new Apcomplex(wide(z.real()), wide(z.imag()));
  }

  /**
   * An integer as an arbitrary precision number of the given precision. A very long integer is cut
   * to that precision first: apfloat would build all its digits, and beyond its memory limit ask
   * for file storage, which is disabled - <code>N(3^(10^6), 20)</code>.
   *
   * @param value the integer
   * @param precision the precision of the result
   */
  public static Apfloat apfloatOf(final BigInteger value, final long precision) {
    if (precision == Apfloat.INFINITE || precision > Integer.MAX_VALUE / 8) {
      return new Apfloat(value, precision);
    }
    final long bits = value.bitLength();
    if (bits <= Math.ceil(precision * 3.3219280948873626) + LONG_INTEGER_BITS) {
      return new Apfloat(value, precision);
    }
    // The leading decimal digits, some more than the precision, are the quotient by a power of
    // ten: cutting bits instead would turn 10^(10^6)+1 into 9.99...
    final long digits = (long) (bits * 0.30102999566398120);
    final int drop = (int) (digits - precision - 20);
    Apfloat leading = new Apfloat(value.divide(BigInteger.TEN.pow(drop)), precision);
    return ApfloatMath.scale(leading, drop);
  }

  /** Whether <code>x</code> is Euler's number <code>E</code> to its precision. */
  public static boolean isEulerE(Apfloat x) {
    final long precision = x.precision();
    if (precision == Apfloat.INFINITE || x.compareTo(new Apfloat(2)) <= 0
        || x.compareTo(new Apfloat(3)) >= 0) {
      return false;
    }
    if (precision > 15 && Math.abs(x.doubleValue() - Math.E) > 1.0e-13) {
      return false;
    }
    // the last digit depends on the rounding
    return x.equalDigits(ApfloatMath.exp(new Apfloat(1, precision))) >= precision - 1;
  }

  /**
   * Test if the double <code>d</code> nearest to <code>value</code> is a machine number of it: a
   * normal double, or a zero of a zero.
   */
  public static boolean isMachineValue(final double d, final Apfloat value) {
    return Double.isFinite(d)
        && (d == 0.0 ? value.signum() == 0 : Math.abs(d) >= Double.MIN_NORMAL);
  }

  /**
   * The double nearest to <code>value</code>. {@link Apfloat#doubleValue()} drops the digits beyond
   * the double, so that the exact <code>1*10^50</code> would become
   * <code>9.999999999999999*10^49</code>.
   */
  public static double nearestDouble(final Apfloat value) {
    if (value.signum() == 0) {
      return 0.0;
    }
    // a number of a lower precision keeps more digits than it shows: they decide too
    return Double.parseDouble(value.precision(MACHINE_ROUNDING_DIGITS).toString(false));
  }

  /** <code>value</code> with {@link #MACHINE_ROUNDING_DIGITS} digits, its digits taken as exact. */
  public static Apfloat wide(final Apfloat value) {
    return value.signum() == 0 ? value : value.precision(MACHINE_ROUNDING_DIGITS);
  }

  /** The double as an arbitrary precision number with all its binary digits. */
  public static Apfloat exactApfloat(double d, long digits) {
    return new Apfloat(new BigDecimal(d), digits);
  }

  /**
   * Replacement of {@link org.apfloat.ApfloatMath#round(Apfloat, long, RoundingMode)} This is
   * trivial implementation and poor performance.
   */
  public static BigInteger roundToBigInteger(Apfloat apfloat, RoundingMode roundingMode) {
    String s = apfloat.toString(true);
    BigDecimal bigDecimal = new BigDecimal(s);
    return bigDecimal.setScale(0, roundingMode).toBigInteger();
  }

  public static String timesPowerOfTen(Apfloat num) {
    String str = num.toString();
    int index = str.indexOf('e');
    if (index > 0) {
      String exponentStr = str.substring(index + 1);
      String result = str.substring(0, index);
      return result + "*10^" + exponentStr;
    }
    return str;
  }

  public static Apfloat withPrecision(Apfloat x, int digits) {
    return x.signum() == 0 ? x : x.precision(digits);
  }

  public static Apfloat roundHalfEven(Apfloat x, long precision) {
    return x.signum() == 0 || x.precision() <= precision ? x
        : ApfloatMath.roundToPrecision(x, precision, RoundingMode.HALF_EVEN);
  }

  public static Apfloat cutToPrecision(Apfloat x, long precision) {
    if (x.signum() == 0 || precision <= 0) {
      return precision <= 0 ? Apfloat.ZERO : x;
    }
    if (x.precision() <= precision) {
      return x;
    }
    return x.precision(precision);
  }

  /** The binary value of a machine number, which <code>SetPrecision</code> fills up with zeros. */
  public static Apfloat exactBinaryValue(double d) {
    return Double.isFinite(d) ? new Apfloat(new BigDecimal(d)) : new Apfloat(d);
  }

  /**
   * The Gaussian rationals <code>(re[i] + I*im[i])/den[i]</code> at the given precision.
   *
   * @param re the real parts of the numerators
   * @param im the imaginary parts of the numerators
   * @param den the denominators
   * @param precision the precision of the results
   */
  public static Apcomplex[] gaussianRationals(BigInteger[] re, BigInteger[] im, BigInteger[] den,
      long precision) {
    Apcomplex[] result = new Apcomplex[re.length];
    for (int i = 0; i < re.length; i++) {
      Apfloat d = new Apfloat(den[i], precision);
      result[i] = new Apcomplex(new Apfloat(re[i], precision).divide(d),
          new Apfloat(im[i], precision).divide(d));
    }
    return result;
  }

  /**
   * <code>Log10(Abs(x))</code> in machine precision, also beyond the range of doubles;
   * <code>-Infinity</code> for zero.
   */
  public static double log10Abs(Apcomplex x) {
    Apfloat r = ApcomplexMath.abs(x);
    if (r.signum() == 0) {
      return Double.NEGATIVE_INFINITY;
    }
    return ApfloatSignificance.log10Abs(r);
  }
}
