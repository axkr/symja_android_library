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
 * digits. The digits which an argument doesn't have are zeros, as in the library. Lambert's W
 * function has its own iteration next to the branch cut of the principal branch.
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

  private static final Apfloat TWO = new Apfloat(2);

  /** The additional digits for the principal branch of Lambert's W function. */
  private static final long LAMBERT_GUARD_DIGITS = 6;

  /** Next to the branch point <code>-1/E</code> the library has a series. */
  private static final double MIN_BRANCH_POINT_DISTANCE = 0.9e-4;

  /** The library is right if the distance to the branch point is larger. */
  private static final double MAX_BRANCH_POINT_DISTANCE = 0.7;

  /** The convergence of the iteration is cubic: it needs a few steps. */
  private static final int MAX_LAMBERT_ITERATIONS = 100;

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

  @Override
  public Apcomplex w(Apcomplex z) throws ArithmeticException, ApfloatRuntimeException {
    return isLeftOfBranchPoint(z) ? valueOf(principalLambertW(z)) : super.w(z);
  }

  @Override
  public Apcomplex w(Apcomplex z, long k) throws ArithmeticException, ApfloatRuntimeException {
    return k == 0 ? w(z) : super.w(z, k);
  }

  /**
   * Whether <code>z</code> is next to the branch cut of the principal branch of Lambert's W
   * function, not far from the branch point <code>-1/E</code>. The library starts its iteration
   * with a real number there, and ends at another branch or at a number which isn't a solution.
   */
  private static boolean isLeftOfBranchPoint(Apcomplex z) {
    if (z.radix() != 10 || z.real().signum() >= 0 || z.scale() > 1) {
      return false;
    }
    final double re = z.real().doubleValue() + 1.0 / Math.E;
    final double distance = Math.hypot(re, z.imag().doubleValue());
    return re < 0.0 && distance > MIN_BRANCH_POINT_DISTANCE
        && distance < MAX_BRANCH_POINT_DISTANCE;
  }

  /**
   * The principal branch of Lambert's W function by Halley's iteration for
   * <code>w*E^w == z</code>. The first terms of the series at the branch point
   * <code>-1/E</code> give a start on the right side of the cut.
   */
  private Apcomplex principalLambertW(Apcomplex z) {
    if (z.imag().signum() < 0) {
      return principalLambertW(z.conj()).conj();
    }
    final long digits = precision() + LAMBERT_GUARD_DIGITS;
    final Apcomplex argument = ApfloatNumbers.precisionOfParts(z, digits);
    final Apcomplex p = ApcomplexMath
        .sqrt(argument.multiply(ApfloatMath.e(digits)).add(ONE).multiply(TWO));
    // w = -1 + p - p^2/3 + (11*p^3)/72
    Apcomplex w = p.multiply(new Apfloat(11)).divide(new Apfloat(72, digits))
        .subtract(ONE.precision(digits).divide(new Apfloat(3))).multiply(p).add(ONE).multiply(p)
        .subtract(ONE);
    for (int i = 0; i < MAX_LAMBERT_ITERATIONS; i++) {
      w = ApfloatNumbers.precisionOfParts(w, digits);
      final Apcomplex exponential = ApfloatFastExpLog.exp(w, digits);
      final Apcomplex difference = w.multiply(exponential).subtract(argument);
      if (ApfloatNumbers.isZeroValue(difference)) {
        break;
      }
      final Apcomplex next = w.add(ONE);
      final Apcomplex correction = difference.divide(exponential.multiply(next)
          .subtract(next.add(ONE).multiply(difference).divide(next.multiply(TWO))));
      w = w.subtract(correction);
      if (correction.scale() * 3 < -digits) {
        break;
      }
    }
    return w;
  }
}
