package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;

/**
 * Tests for zero and for equality of arbitrary precision numbers within a tolerance.
 *
 * <p>
 * The test of two numbers of the same precision without a tolerance is
 * <code>F.isFuzzyEquals(Apfloat, Apfloat)</code>: it counts the equal digits.
 */
public final class ApfloatTolerance {

  private ApfloatTolerance() {}

  /**
   * Compute the default &quot;is zero&quot; tolerance for {@link Apfloat} /
   * {@link Apcomplex} values at the given working precision.
   *
   * <p>
   * The precision of an {@link Apfloat} counts <i>significant digits</i>; it says nothing about the
   * magnitude of the value. The tolerance is therefore anchored at unit scale: it is one unit in
   * the last place of a number of magnitude <code>1</code>, i.e. {@code 10^-precision}. Widening
   * the tolerance beyond that would declare every value of small enough magnitude to be zero even
   * when that value is known to full precision &ndash; a physical constant such as
   * {@code 8.854187817`21*10^-12} is a perfectly well determined non-zero number, not numerical
   * noise.
   *
   * <p>
   * The exponent is floored at the digits of a machine number so that a low precision
   * {@link Apfloat} never gets a more permissive tolerance than the corresponding
   * <code>double</code> test with its fixed tolerance. Exact values
   * (of {@link Apfloat#INFINITE} precision) get a tolerance of <code>0</code>, i.e. the test
   * degenerates to an exact comparison against zero. The result is computed statelessly &ndash; no
   * caching is performed.
   *
   * @param precision the Apfloat working precision (number of significant digits)
   * @return the default tolerance used by {@link #isZero(Apfloat)} and {@link #isZero(Apcomplex)}
   */
  public static Apfloat defaultZeroEpsilon(long precision) {
    if (precision >= Apfloat.INFINITE) {
      return Apfloat.ZERO;
    }
    long digits = Math.max(precision, ApfloatNumbers.MACHINE_PRECISION);
    return new Apfloat("1e-" + digits, digits);
  }

  /**
   * Returns {@code true} if the Euclidean distance between the complex Apfloat numbers {@code x}
   * and {@code y} is less than or equal to the tolerance of its precision, see
   * {@link #defaultZeroEpsilon(long)}.
   */
  public static boolean isFuzzyEquals(Apcomplex x, Apcomplex y) {
    Apcomplex diff = x.subtract(y);
    return isZero(diff, defaultZeroEpsilon(diff.precision()));
  }

  public static boolean isFuzzyEquals(Apcomplex x, Apcomplex y, double tolerance) {
    return isFuzzyEquals(x, y, new Apfloat(tolerance, x.precision()));
  }

  /**
   * Returns {@code true} if the Euclidean distance between the complex Apfloat numbers {@code x}
   * and {@code y} is less than or equal to {@code tolerance}, i.e. {@code |x - y| <= tolerance}.
   *
   * <p>
   * Implemented via {@code re*re + im*im <= tolerance*tolerance} on the difference, to avoid an
   * Apfloat square root.
   */
  public static boolean isFuzzyEquals(Apcomplex x, Apcomplex y, Apfloat tolerance) {
    return isZero(x.subtract(y), tolerance);
  }

  public static boolean isFuzzyEquals(Apfloat x, Apfloat y, double tolerance) {
    return isFuzzyEquals(x, y, new Apfloat(tolerance, x.precision()));
  }

  /**
   * Returns {@code true} if the Euclidean distance between the real Apfloat numbers {@code x} and
   * {@code y} is less than or equal to {@code tolerance}, i.e. {@code |x - y| <= tolerance}.
   *
   * @param x first value
   * @param y second value
   * @param tolerance the (non-negative) tolerance
   */
  public static boolean isFuzzyEquals(Apfloat x, Apfloat y, Apfloat tolerance) {
    return isZero(x.subtract(y), tolerance);
  }

  /**
   * Test if the Euclidean distance of the complex number <code>x</code> to <code>0</code> is less
   * than or equal to the tolerance of its precision, see
   * {@link #defaultZeroEpsilon(long)}.
   *
   * @param x the complex value to test
   */
  public static boolean isZero(Apcomplex x) {
    return isZero(x, defaultZeroEpsilon(x.precision()));
  }

  public static boolean isZero(Apcomplex x, double epsilon) {
    return isZero(x, new Apfloat(epsilon, x.precision()));
  }

  /**
   * Test if the Euclidean distance of the complex number <code>x</code> to <code>0</code> is less
   * than or equal to <code>epsilon</code>, i.e. {@code |x| <= epsilon}.
   *
   * <p>
   * Implemented as {@code re*re + im*im <= epsilon*epsilon} to avoid an Apfloat square root.
   *
   * @param x the complex value to test
   * @param epsilon the (non-negative) tolerance
   */
  public static boolean isZero(Apcomplex x, Apfloat epsilon) {
    if (x.isZero()) {
      return true;
    }
    Apfloat re = x.real();
    Apfloat im = x.imag();
    Apfloat sqrRePlusSqrIm = re.multiply(re).add(im.multiply(im));
    Apfloat sqrEpsilon = epsilon.multiply(epsilon);
    return sqrRePlusSqrIm.compareTo(sqrEpsilon) <= 0;
  }

  /**
   * Test if the absolute value of the real number <code>x</code> is less than or equal to the
   * tolerance of its precision, see
   * {@link #defaultZeroEpsilon(long)}.
   *
   * @param x the real value to test
   */
  public static boolean isZero(Apfloat x) {
    return isZero(x, defaultZeroEpsilon(x.precision()));
  }

  public static boolean isZero(Apfloat x, double epsilon) {
    return isZero(x, new Apfloat(epsilon, x.precision()));
  }

  /**
   * Test if the absolute value of the real number <code>x</code> is less than or equal to
   * <code>epsilon</code>, i.e. {@code |x| <= epsilon} (Euclidean distance to <code>0</code>).
   *
   * @param x the real value to test
   * @param epsilon the (non-negative) tolerance
   */
  public static boolean isZero(Apfloat x, Apfloat epsilon) {
    if (x.isZero()) {
      return true;
    }
    Apfloat abs = x.signum() < 0 ? x.negate() : x;
    return abs.compareTo(epsilon) <= 0;
  }
}
