package org.matheclipse.external.apfloat;

import org.apfloat.ApfloatRuntimeException;
import org.apfloat.LossOfPrecisionException;
import static org.matheclipse.external.apfloat.ApfloatNumbers.isZero;
import static org.matheclipse.external.apfloat.ApfloatNumbers.isInteger;
import java.math.BigDecimal;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;

/**
 * Elementary and special functions at the arguments where the functions of the apfloat library need
 * more digits, another formula or a check.
 */
public final class ApfloatFunctions {

  /** <code>1/Sqrt(Pi)</code> */
  private static final double SQRTPI_INV = 0.56418958354775628695;

  private ApfloatFunctions() {}

  public static Apcomplex jacobiPart(char letter, Apcomplex[] functions) {
    switch (letter) {
      case 'S':
        return functions[0];
      case 'C':
        return functions[1];
      case 'D':
        return functions[2];
      default:
        return new Apfloat(1, functions[0].precision());
    }
  }

  /**
   * The Riemann-Siegel function <code>Z(t) == E^(I*RiemannSiegelTheta(t))*Zeta(1/2+I*t)</code>,
   * with the Riemann-Siegel formula for a large real <code>t</code>.
   */
  public static Apcomplex riemannSiegelZ(Apcomplex t) {
    return riemannSiegelZ(t, t.precision());
  }

  /**
   * The Riemann-Siegel function <code>Z(t)</code>, see {@link #riemannSiegelZ(Apcomplex)}.
   *
   * @param precision the precision of the value, for an exact <code>t</code> like <code>0</code>
   * @throws InfiniteExpansionException if the precision is infinite
   */
  public static Apcomplex riemannSiegelZ(Apcomplex t, long precision) {
    if (precision == Apfloat.INFINITE) {
      throw new InfiniteExpansionException("Cannot calculate Z(t) to infinite precision");
    }
    if (t.imag().signum() == 0 && ApfloatMath.abs(t.real()).compareTo(new Apfloat(500)) > 0) {
      try {
        return ApfloatRiemannSiegelMath.riemannSiegelZ(t.real().precision(precision));
      } catch (ArithmeticException ae) {
        // the asymptotic formula does not reach the precision at this argument
      }
    }
    final long working = precision + ApfloatHelperShim.EXTRA_PRECISION;
    Apcomplex value = zetaWithPhase(t, working);
    // next to a zero the digits behind the decimal point are the ones of the calculation
    final long lost = -value.scale();
    if (lost > ApfloatHelperShim.EXTRA_PRECISION / 2 && lost <= working) {
      value = zetaWithPhase(t, working + lost);
    }
    return value.precision(precision);
  }

  private static Apcomplex zetaWithPhase(Apcomplex t, long precision) {
    final Apfloat half = new Apfloat("0.5", precision);
    if (ApfloatNumbers.isZeroValue(t)) {
      return ZetaWorkaround.zeta(half);
    }
    final Apcomplex tw = ApfloatNumbers.precisionOfParts(t, precision);
    final Apcomplex i = new Apcomplex(Apfloat.ZERO, new Apfloat(1, precision));
    final Apcomplex value = ApcomplexMath.exp(i.multiply(ApcomplexZetaMath.riemannSiegelTheta(tw)))
        .multiply(ZetaWorkaround.zeta(half.add(i.multiply(tw))));
    return t.imag().signum() == 0 ? value.real() : value;
  }

  /**
   * The principal value <code>Log(z+Sqrt(z-1)*Sqrt(z+1))</code> of the inverse hyperbolic cosine,
   * next to the branch points <code>1</code> and <code>-1</code> with the digits which the
   * distance to them takes from the argument.
   */
  public static Apcomplex arcCosh(Apcomplex z) {
    final long precision = z.precision();
    if (precision == Apfloat.INFINITE) {
      return arcCoshValue(z);
    }
    return ApcomplexTrigMath.withLostDigits(
        digits -> arcCoshValue(ApfloatNumbers.precisionOfParts(z, digits)), precision,
        ApfloatHelperShim.extendPrecision(precision));
  }

  private static Apcomplex arcCoshValue(Apcomplex z) {
    if (z.imag().signum() == 0 && ApfloatMath.abs(z.real()).compareTo(Apfloat.ONE) < 0) {
      // imaginary, without the rounding error of the logarithm in the real part
      return new Apcomplex(Apfloat.ZERO, ApfloatMath.acos(z.real()));
    }
    return ApcomplexMath.log(z.add(ApcomplexMath.sqrt(z.subtract(Apfloat.ONE))
        .multiply(ApcomplexMath.sqrt(z.add(Apfloat.ONE)))));
  }

  public static Apfloat marcumQ(Apfloat m, Apfloat a, Apfloat b, Apfloat b1, long precision) {
    if (b1 == null) {
      return ApfloatMarcumMath.marcumQ(m, a, b, precision);
    }
    return ApfloatMarcumMath.marcumQ(m, a, b, b1, precision);
  }

  /**
   * Whether <code>Pochhammer(a, n) == Gamma(a+n)/Gamma(a)</code> has a pole: <code>a+n</code> is a
   * non-positive integer and <code>a</code> is not.
   */
  public static boolean isPochhammerPole(Apcomplex a, Apcomplex n) {
    Apcomplex sum = a.add(n);
    return sum.imag().signum() == 0 && sum.real().signum() <= 0 && sum.real().isInteger()
        && !(a.imag().signum() == 0 && a.real().signum() <= 0 && a.real().isInteger());
  }

  /**
   * Gamma of a real number. The relative error of a large argument is multiplied by about
   * <code>x*Log(x)</code>: the digits which the argument has before its radix point are added to
   * the working precision, with the argument as the exact number it reads -
   * <code>N(Gamma(10^6), 30)</code> had 24 digits.
   */
  public static Apfloat gammaOfLarge(Apfloat x, FixedPrecisionApfloatHelper h) {
    final long scale = x.scale();
    final long precision = h.precision();
    if (scale <= 1 || precision >= Apfloat.INFINITE - scale - 5) {
      return h.gamma(x);
    }
    return ApfloatMath.gamma(x.precision(precision + scale + 5)).precision(precision);
  }

  /**
   * ArcSin or ArcCos of a number between -1 and 1. Next to 1 and -1 the functions behave like the
   * square root of the distance to them, and apfloat calculates them from that distance with the
   * digits which the number has left of it: <code>1-10^-30</code> at 48 digits gave 20. The
   * digits which the distance starts later than the number are added to the working precision,
   * with the argument as the exact number it reads.
   *
   * @param arcCos <code>true</code> for ArcCos, <code>false</code> for ArcSin
   */
  public static Apfloat inverseCircular(Apfloat x, boolean arcCos, FixedPrecisionApfloatHelper h) {
    final long precision = x.precision();
    if (x.signum() != 0 && precision != Apfloat.INFINITE) {
      final Apfloat distance = Apfloat.ONE.subtract(ApfloatMath.abs(x));
      if (distance.signum() > 0 && distance.scale() < 0) {
        final long working = precision - distance.scale() + 3;
        final Apfloat extended = x.precision(working);
        return (arcCos ? ApfloatMath.acos(extended) : ApfloatMath.asin(extended))
            .precision(precision);
      }
    }
    return arcCos ? h.acos(x) : h.asin(x);
  }

  /** <code>Pochhammer(a, n)</code> of numbers which are padded to the precision. */
  public static Apcomplex pochhammer(Apcomplex a, Apcomplex n, long precision) {
    a = ApfloatNumbers.precisionOfParts(a, precision);
    n = ApfloatNumbers.precisionOfParts(n, precision);
    return ApcomplexBetaMath.pochhammer(a, n);
  }

  /**
   * A power with a real exponent. An integer exponent - which arrives as an inexact number from
   * <code>N(10^6, 30)</code> - is a product, not <code>Exp(n*Log(x))</code>, whose last digit is
   * cut: <code>N(10, 30)^6</code> was <code>999999.999...</code>.
   */
  public static Apfloat pow(Apfloat base, Apfloat exponent, FixedPrecisionApfloatHelper h) {
    if (exponent.scale() <= 18 && exponent.isInteger()) {
      final long n = exponent.longValue();
      final long precision = h.precision();
      if (Math.abs(n) < 1000 || base.precision() == Apfloat.INFINITE) {
        return h.pow(base, n);
      }
      // the relative error of the base is multiplied by n: digits for that, with the base as the
      // exact number it reads
      return ApfloatMath.pow(base.precision(precision + exponent.scale() + 3), n)
          .precision(precision);
    }
    // Exp(e*Log(x)) has the absolute error of e*Log(x) as its relative one: digits for the ones in
    // front of the decimal point of that product
    final long precision = h.precision();
    final long digits = Math.max(0L, exponent.scale())
        + (long) Math.ceil(Math.log10(Math.abs((double) base.scale()) + 10.0));
    if (precision == Apfloat.INFINITE || base.signum() <= 0 || exponent.scale() <= 1
        || exponent.scale() > precision) {
      return h.pow(base, exponent);
    }
    return ApfloatMath.pow(base.precision(precision + digits + 3),
        exponent.precision(precision + digits + 3)).precision(precision);
  }

  /**
   * <code>radians * (180 / Pi)</code>
   *
   * @param radians
   * @param h
   * @return
   */
  public static Apfloat toDegrees(Apfloat radians, FixedPrecisionApfloatHelper h) {
    return h.divide(h.multiply(radians, new Apfloat(180)), h.pi());
  }

  /**
   * <code>degrees * (Pi / 180)</code>
   *
   * @param degrees
   * @param h
   * @return
   */
  public static Apfloat toRadians(Apfloat degrees, FixedPrecisionApfloatHelper h) {
    return h.divide(h.multiply(degrees, h.pi()), new Apfloat(180));
  }

  /** The most digits which are added for the terms that cancel. */
  private static final long MAX_GAMMA_GUARD_DIGITS = 5000;

  /**
   * The upper incomplete gamma function with the precision of the <code>helper</code>.
   * <code>E^(-z)</code> of a large <code>z</code> loses as many digits as <code>z</code> has before
   * the decimal point, so these are carried in addition. The arguments are taken as they are
   * written; pass the numbers of a machine value with all their digits.
   */
  public static Apcomplex incompleteGamma(Apcomplex a, Apcomplex z,
      FixedPrecisionApfloatHelper helper) {
    if (isInteger(a) && a.real().signum() < 0 && !isZero(z)) {
      // the finite sum and the exponential integral cancel
      return GuardDigitsHelper.evaluate(digits -> {
        try {
          return new FixedPrecisionApfloatHelper(digits)
              .gamma(ApfloatHelperShim.ensurePrecision(a, digits),
                  ApfloatHelperShim.ensurePrecision(z, digits));
        } catch (ApfloatRuntimeException are) {
          throw are;
        } catch (ArithmeticException ae) {
          // a division by a difference without a correct digit
          throw new LossOfPrecisionException(ae.getMessage(), "lossOfPrecision");
        }
      }, helper.precision(), ApfloatHelperShim.EXTRA_PRECISION, MAX_GAMMA_GUARD_DIGITS);
    }
    final double magnitude =
        Math.max(Math.abs(z.real().doubleValue()), Math.abs(z.imag().doubleValue()));
    if (magnitude > 100.0 && Double.isFinite(magnitude)) {
      final long digits = helper.precision() + 4L + (long) Math.ceil(Math.log10(magnitude));
      return new FixedPrecisionApfloatHelper(digits)
          .gamma(a.precision(digits), z.precision(digits)).precision(helper.precision());
    }
    return helper.gamma(a, z);
  }

  /**
   * <code>Erfc(x + I*y)</code> for <code>x &gt; 0</code> and <code>|z| &gt; 10^150</code>:
   * <code>Exp(-z^2)/(z*Sqrt(Pi))</code>, the next term of the asymptotic series is below
   * <code>10^-300</code>. <code>-z^2 = (y^2 - x^2) - 2*I*x*y</code>: the real part decides the
   * size, and the phase <code>2*x*y</code>, up to <code>10^616</code>, is reduced modulo
   * <code>2*Pi</code> from the exact product with as many digits of <code>Pi</code> as it needs.
   * A double can't hold the phase, and the tiny result lost its imaginary part.
   *
   * @return <code>{re, im}</code>, or <code>null</code> if the result under- or overflows or
   *         <code>x &lt;= 0</code>
   */
  public static double[] erfcHuge(double x, double y) {
    if (!(x > 0.0)) {
      return null;
    }
    final BigDecimal bx = new BigDecimal(x);
    final BigDecimal by = new BigDecimal(y);
    final double size = by.multiply(by).subtract(bx.multiply(bx)).doubleValue();
    if (Math.abs(size) > 745.0) {
      // Exp(size) is no double (or the result is 0 or 2 next to 1)
      return null;
    }
    final BigDecimal phase = bx.multiply(by).multiply(BigDecimal.valueOf(2));
    final long digits = phase.precision() - phase.scale() + 40;
    final Apfloat twoPi = ApfloatMath.pi(Math.max(digits, 40)).multiply(new Apfloat(2));
    final Apfloat t = new Apfloat(phase, Math.max(digits, 40));
    final double reduced = t.subtract(twoPi.multiply(t.divide(twoPi).floor())).doubleValue();
    final double m = Math.exp(size);
    // Exp(-z^2) = m*(Cos(phase) - I*Sin(phase)), divided by z/s and then by s
    final double wr = m * Math.cos(reduced);
    final double wi = -m * Math.sin(reduced);
    final double s = Math.max(Math.abs(x), Math.abs(y));
    final double zr = x / s;
    final double zi = y / s;
    final double d = zr * zr + zi * zi;
    final double qr = (wr * zr + wi * zi) / d;
    final double qi = (wi * zr - wr * zi) / d;
    final double re = qr / s * SQRTPI_INV;
    final double im = qi / s * SQRTPI_INV;
    return Double.isFinite(re) && Double.isFinite(im) ? new double[] {re, im} : null;
  }

  /**
   * <code>Zeta(s) = 2^s*Pi^(s-1)*Sin(Pi*s/2)*Gamma(1-s)*Zeta(1-s)</code> for a large negative real
   * part, where the series of the library doesn't return a value. The sine of a large argument
   * needs as many extra digits as the argument has in front of the decimal point.
   *
   * @return the value with <code>precision</code> digits, or <code>null</code>
   */
  public static Apcomplex reflectedZeta(Apcomplex s, long precision) {
    final double size = Math.max(1.0, Math.abs(s.real().doubleValue()) + Math.abs(s.imag().doubleValue()));
    final long workingPrecision = precision + (long) Math.ceil(Math.log10(size)) + 10;
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
    // the digits of s are exact: a shorter s would cost Sin(Pi*s/2) the digits in front of the
    // decimal point
    final Apcomplex sw = s.precision(workingPrecision);
    final Apcomplex oneMinus = h.subtract(Apcomplex.ONE, sw);
    Apcomplex zetaOneMinus = ApcomplexZetaMath.zetaOfLargeRealPart(oneMinus);
    if (zetaOneMinus == null) {
      zetaOneMinus = h.zeta(oneMinus);
    }
    final Apfloat pi = h.pi();
    final Apcomplex factor = h.multiply(h.pow(new Apfloat(2, workingPrecision), sw),
        h.pow(pi, h.subtract(sw, Apcomplex.ONE)));
    final Apcomplex sine = h.sin(h.divide(h.multiply(pi, sw), new Apfloat(2, workingPrecision)));
    final Apcomplex value = h.multiply(h.multiply(factor, sine), h.multiply(h.gamma(oneMinus), zetaOneMinus));
    return value.precision(precision);
  }
}
