package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The functions with a fixed precision, with the exponential function, the logarithm and the power
 * of {@link ApfloatFastExpLog}: up to 40 times faster than the ones of the library at 20 to 100
 * digits. The digits which an argument doesn't have are zeros, as in the library.
 */
public class ApfloatFastHelper extends FixedPrecisionApfloatHelper {

  /** The library has the result as fast above this precision. */
  private static final long MAX_FAST_PRECISION = 1900;

  /** The most digits of an exponent in front of the radix point. */
  private static final long MAX_FAST_SCALE = 15;

  /** The scale of an argument of the logarithm is a number of at most this size. */
  private static final long MAX_LOGARITHM_SCALE = 1_000_000_000_000L;

  /** The digits of a power which are lost by the rounding of the logarithm and the product. */
  private static final long POWER_GUARD_DIGITS = 5;

  /** The digits of the exponential function in addition to the precision. */
  private static final long GUARD_DIGITS = 3;

  private static final Apfloat ONE = new Apfloat(1);

  public ApfloatFastHelper(long precision) {
    super(precision);
  }

  private boolean isFast(Apcomplex z) {
    return precision() <= MAX_FAST_PRECISION && z.radix() == 10
        && isFastPart(z.real()) && isFastPart(z.imag());
  }

  private static boolean isFastPart(Apfloat x) {
    return x.signum() == 0 || x.scale() <= MAX_FAST_SCALE && x.scale() >= -MAX_LOGARITHM_SCALE;
  }

  /**
   * The logarithm of the power of the radix is added: a large scale costs no digits. The digits
   * which are lost next to 1 are calculated in addition, up to as many as the precision.
   */
  private boolean isFastLogarithm(Apcomplex z) {
    if (precision() > MAX_FAST_PRECISION || z.radix() != 10 || ApfloatNumbers.isZero(z)
        || Math.abs(z.scale()) > MAX_LOGARITHM_SCALE) {
      return false;
    }
    final Apcomplex difference = z.subtract(ONE);
    return !ApfloatNumbers.isZero(difference) && difference.scale() >= -precision();
  }

  /** <code>E^z</code> with guard digits: the last digit isn't cut twice. */
  private Apcomplex exponential(Apcomplex z) {
    return ApfloatFastExpLog.exp(z, precision() + GUARD_DIGITS);
  }

  /**
   * The value of a calculation with {@link #GUARD_DIGITS} guard digits. It is cut to the precision,
   * as in the library: a number is compared with the <code>E</code> of the library. But an exact
   * value is rounded, for example <code>256^(1/2)</code>, which is calculated as
   * <code>15.99999...</code>
   */
  private Apfloat rounded(Apfloat x) {
    return valueOf(exactValue(x));
  }

  private Apcomplex rounded(Apcomplex z) {
    // 1 instead of 0.9999... must not cost the other part a digit
    final Apcomplex value = valueOf(z);
    final Apfloat re = exactValue(z.real());
    final Apfloat im = exactValue(z.imag());
    return new Apcomplex(re == z.real() ? value.real() : re.precision(value.real().precision()),
        im == z.imag() ? value.imag() : im.precision(value.imag().precision()));
  }

  /** The rounded value if it has few digits and only the guard digits differ, else <code>x</code>. */
  private Apfloat exactValue(Apfloat x) {
    if (x.signum() == 0) {
      return x;
    }
    final Apfloat rounded =
        ApfloatNumbers.roundHalfEven(x, precision()).precision(Apfloat.INFINITE);
    if (rounded.size() > precision() - GUARD_DIGITS) {
      return x;
    }
    final Apfloat error = x.subtract(rounded);
    return error.signum() == 0 || error.scale() <= rounded.scale() - precision() - 1
        ? rounded.precision(x.precision())
        : x;
  }

  @Override
  public Apfloat exp(Apfloat x) throws ApfloatRuntimeException {
    return isFast(x) ? rounded(exponential(x).real()) : super.exp(x);
  }

  @Override
  public Apcomplex exp(Apcomplex z) throws ApfloatRuntimeException {
    return isFast(z) ? rounded(exponential(z)) : super.exp(z);
  }

  @Override
  public Apfloat log(Apfloat x) throws ArithmeticException, ApfloatRuntimeException {
    return x.signum() > 0 && isFastLogarithm(x) ? valueOf(logarithm(x, precision())) : super.log(x);
  }

  /** <code>Log(x)</code> with a relative error of about <code>10^-digits</code>. */
  private static Apfloat logarithm(Apfloat x, long digits) {
    if (x.equals(ONE)) {
      return Apfloat.ZERO;
    }
    // the logarithm of a number next to 1 has the zeros behind the radix point of the difference
    return ApfloatFastExpLog.log(x, digits + 1 + x.equalDigits(ONE)).real();
  }

  @Override
  public Apcomplex log(Apcomplex z) throws ArithmeticException, ApfloatRuntimeException {
    return isFastLogarithm(z) ? valueOf(logarithm(onSideOfCut(z), precision())) : super.log(z);
  }

  /**
   * <code>z</code>, on the negative real axis if its imaginary part is below the precision: such a
   * part is noise, whose sign must not choose the side of the branch cut.
   */
  private Apcomplex onSideOfCut(Apcomplex z) {
    if (z.real().signum() >= 0 || z.imag().signum() == 0) {
      return z;
    }
    final long digits =
        ApfloatHelperShim.extendPrecision(ApcomplexMath.abs(z).equalDigits(ONE), precision());
    return z.precision(digits).imag().signum() == 0 ? z.real() : z;
  }

  /** <code>Log(z)</code> with an error of about <code>10^-digits</code> relative to its size. */
  private static Apcomplex logarithm(Apcomplex z, long digits) {
    if (z.imag().signum() == 0) {
      return z.real().signum() > 0 ? logarithm(z.real(), digits)
          : new Apcomplex(logarithm(z.real().negate(), digits), ApfloatMath.pi(digits + 2));
    }
    if (z.real().signum() < 0 && z.imag().signum() < 0) {
      // the side of the branch cut, if the imaginary part is below the digits of the calculation
      return logarithm(z.conj(), digits).conj();
    }
    // Log(z) is about z-1 next to 1
    final long scale = z.subtract(ONE).scale();
    return ApfloatFastExpLog.log(z, digits + 2 + Math.max(0L, -scale));
  }

  @Override
  public Apcomplex pow(Apcomplex z, Apcomplex w)
      throws ArithmeticException, ApfloatRuntimeException {
    if (ApfloatNumbers.isZero(w) || w.equals(ONE) || !isFastLogarithm(z) || !isFast(w)) {
      return super.pow(z, w);
    }
    final long digits = powerDigits(z, w);
    final Apcomplex base = ApfloatNumbers.precisionOfParts(onSideOfCut(z), digits);
    final Apcomplex product = logarithm(base, digits).multiply(ApfloatNumbers.precisionOfParts(w, digits));
    return isFast(product) ? rounded(exponential(product)) : super.pow(z, w);
  }

  /**
   * The digits for <code>w*Log(z)</code>, whose absolute error is the relative one of the power.
   */
  private long powerDigits(Apcomplex z, Apcomplex w) {
    return precision() + Math.max(0L, w.scale())
        + (long) Math.ceil(Math.log10(3.0 * Math.abs((double) z.scale()) + 10.0))
        + POWER_GUARD_DIGITS;
  }

  @Override
  public Apfloat pow(Apfloat x, Apfloat y) throws ArithmeticException, ApfloatRuntimeException {
    if (x.signum() <= 0 || y.signum() == 0 || y.equals(ONE) || !isFastLogarithm(x)
        || !isFast(y)) {
      return super.pow(x, y);
    }
    final long digits = powerDigits(x, y);
    final Apfloat product = logarithm(x.precision(digits), digits).multiply(y.precision(digits));
    return isFast(product) ? rounded(exponential(product).real()) : super.pow(x, y);
  }
}
