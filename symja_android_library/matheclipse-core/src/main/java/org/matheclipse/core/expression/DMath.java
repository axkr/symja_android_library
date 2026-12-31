package org.matheclipse.core.expression;

import static org.matheclipse.core.expression.NumberUtil.apfloatOf;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.external.apfloat.ApcomplexAsymptoticMath;
import org.matheclipse.external.apfloat.ApcomplexBesselMath;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.external.apfloat.ApcomplexBetaMath;
import java.util.function.BinaryOperator;
import org.matheclipse.parser.client.ParserConfig;
import org.apfloat.LossOfPrecisionException;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.hipparchus.complex.Complex;
import org.hipparchus.special.elliptic.carlson.CarlsonEllipticIntegral;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.numerics.functions.BesselIK;
import org.matheclipse.core.numerics.functions.BesselJY;
import org.matheclipse.core.numerics.functions.ComplexGamma;
import org.matheclipse.core.numerics.functions.RealAiry;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

public class DMath {

  // --- Missing Arc- and Hyperbolic Trig Functions ---

  public static double acosh(double x) {
    return Math.log(x + Math.sqrt(x * x - 1.0));
  }

  public static double asinh(double x) {
    return Math.log(x + Math.sqrt(x * x + 1.0));
  }

  public static double atanh(double x) {
    return 0.5 * Math.log((1.0 + x) / (1.0 - x));
  }

  public static double csc(double x) {
    return 1.0 / Math.sin(x);
  }

  public static double sec(double x) {
    return 1.0 / Math.cos(x);
  }

  public static double cot(double x) {
    return 1.0 / Math.tan(x);
  }

  public static double csch(double x) {
    return 1.0 / Math.sinh(x);
  }

  public static double sech(double x) {
    return 1.0 / Math.cosh(x);
  }

  public static double coth(double x) {
    return 1.0 / Math.tanh(x);
  }

  public static double acsc(double x) {
    return Math.asin(1.0 / x);
  }

  public static double asec(double x) {
    return Math.acos(1.0 / x);
  }

  public static double acot(double x) {
    // the branch cut runs from -I to I, so the function is odd
    return x == 0.0 ? Math.PI / 2.0 : Math.atan(1.0 / x);
  }

  public static double acsch(double x) {
    return asinh(1.0 / x);
  }

  public static double asech(double x) {
    return acosh(1.0 / x);
  }

  public static double acoth(double x) {
    return atanh(1.0 / x);
  }

  // --- Existing Special Functions ---

  public static double agm(double a, double b) {
    return EvalEngine.getApfloatDouble().agm(apfloatOf(a), apfloatOf(b)).doubleValue();
  }

  /**
   * <code>AiryAi(x)</code> as a machine double.
   *
   * <p>
   * For a positive <code>x</code> the function decays like <code>exp(-2/3*x^(3/2))</code> and is
   * <code>0.0</code> beyond the range of a double - it is already <code>2.6*10^-291</code> at
   * <code>x = 100</code>. For a negative <code>x</code> it oscillates with the amplitude
   * <code>|x|^(-1/4)/sqrt(Pi)</code> and the phase <code>2/3*|x|^(3/2)</code>, which
   * {@link #airyOscillating(double, boolean, boolean)} reduces with as many digits as the size of
   * the argument takes.
   */
  /**
   * From this argument on the asymptotic series of the Airy functions reach the precision of a
   * double: their smallest term is about <code>exp(-4/3*x^(3/2))</code>.
   */
  private static final double AIRY_ASYMPTOTIC = 12.0;

  /**
   * The asymptotic series of an Airy function of a large positive argument,
   * <code>Sum(s^k*u(k)/zeta^k)</code> or the one with the coefficients <code>v(k)</code> of the
   * derivatives, where <code>zeta = 2/3*x^(3/2)</code>.
   *
   * @param sign -1 for AiryAi and its derivative, 1 for AiryBi and its derivative
   * @see <a href="https://dlmf.nist.gov/9.7">DLMF 9.7</a>
   */
  private static double airySeries(double zeta, int sign, boolean derivative) {
    double sum = 1.0;
    double u = 1.0;
    double power = 1.0;
    double last = Double.MAX_VALUE;
    for (int k = 1; k < 200; k++) {
      // u(k) = u(k-1)*(6k-5)*(6k-3)*(6k-1)/(216*k*(2k-1))
      u *= (6.0 * k - 5.0) * (6.0 * k - 3.0) * (6.0 * k - 1.0) / (216.0 * k * (2.0 * k - 1.0));
      power *= sign / zeta;
      // v(k) = (6k+1)/(1-6k)*u(k)
      double term = power * (derivative ? u * (6.0 * k + 1.0) / (1.0 - 6.0 * k) : u);
      double size = Math.abs(term);
      if (size >= last) {
        break;
      }
      sum += term;
      last = size;
      if (size < 1.0e-17 * Math.abs(sum)) {
        break;
      }
    }
    return sum;
  }

  /**
   * The phase <code>2/3*x^(3/2)</code> of the Airy functions of <code>-x</code>, modulo
   * <code>2*Pi</code>. The digits in front of its decimal point are no part of the result, so the
   * power is calculated with as many more: a double has no digit of the phase left from
   * <code>x = 10^10</code> on.
   */
  private static double airyPhase(double x) {
    final long digits = 25 + (long) (0.5 * 0.30103 * Math.max(0, Math.getExponent(x)));
    final Apfloat exact = apfloatOf(x, digits);
    final long precision = exact.precision();
    final Apfloat zeta = exact.multiply(ApfloatMath.sqrt(exact)).multiply(new Apfloat(2, precision))
        .divide(new Apfloat(3, precision));
    final Apfloat twoPi = ApfloatMath.pi(precision).multiply(new Apfloat(2, precision));
    return ApfloatMath.fmod(zeta, twoPi).doubleValue();
  }

  /**
   * <code>Hypergeometric0F1(b, x)</code> for a large negative <code>x</code> as a machine double:
   * <code>Gamma(b)*(-x)^((1-b)/2)*BesselJ(b-1, 2*Sqrt(-x))</code> with the expansion of the Bessel
   * function for a large argument. The phase is the one of <code>2*Sqrt(-x)</code> with all its
   * digits, of which the square root as a double has none left from <code>x = -10^30</code> on.
   *
   * @return {@link Double#NaN} where the expansion doesn't apply or the value leaves the range of
   *         a double
   */
  public static double hypergeometric0F1OfLargeNegative(double b, double x) {
    if (!(x < -2500.0) || Double.isInfinite(x) || !Double.isFinite(b)
        || (b <= 0.0 && b == Math.rint(b))) {
      return Double.NaN;
    }
    final double z = -x;
    final Apfloat exact = apfloatOf(z, 25);
    final long precision = exact.precision();
    final Apfloat argument = ApfloatMath.sqrt(exact).multiply(new Apfloat(2, precision));
    final double phase = ApfloatMath
        .fmod(argument, ApfloatMath.pi(precision).multiply(new Apfloat(2, precision)))
        .doubleValue();
    final double root = Math.sqrt(z);
    final double[] bessel = BesselJY.hankel(b - 1.0, 2.0 * root, Math.sin(phase), Math.cos(phase));
    if (bessel == null) {
      return Double.NaN;
    }
    final double value = gamma(b) * Math.pow(root, 1.0 - b) * bessel[0];
    return Double.isFinite(value) ? hypergeometric0F1NextToZero(b, x, value) : Double.NaN;
  }

  /**
   * <code>Hypergeometric0F1(b, x)</code> for a negative <code>x</code> oscillates with the amplitude
   * <code>Gamma(b)/Sqrt(Pi)*(-x)^((1-2*b)/4)</code>. A machine value is accurate relative to this
   * amplitude, so next to a zero it has lost as many digits as it is smaller. Such a value is
   * calculated again with more digits, everything else is returned as it is.
   *
   * @param value the machine value of <code>Hypergeometric0F1(b, x)</code>
   */
  public static double hypergeometric0F1NextToZero(double b, double x, double value) {
    if (!(x < -16.0) || !Double.isFinite(value) || !Double.isFinite(x)
        || (b <= 0.0 && b == Math.rint(b))) {
      return value;
    }
    final double z = -x;
    if (b - 1.0 > 2.0 * Math.sqrt(z)) {
      // the first zero of BesselJ(b-1, 2*Sqrt(z)) lies beyond 2*Sqrt(z) == b-1
      return value;
    }
    final double amplitude =
        Math.abs(gamma(b)) / Math.sqrt(Math.PI) * Math.pow(z, (1.0 - 2.0 * b) / 4.0);
    if (!Double.isFinite(amplitude) || Math.abs(value) >= amplitude * 0x1p-5) {
      return value;
    }
    // the asymptotic expansion of the Bessel function where its smallest term is far below 40
    // digits, otherwise the series, which cancels E^(2*Sqrt(z)). The digits in front of the decimal
    // point of the phase 2*Sqrt(z) are lost, so the expansion gets as many more
    final boolean asymptotic = z > 2500.0 && Math.abs(b) < 0.1 * Math.sqrt(z);
    final long digits = asymptotic ? 40 + (long) (0.5 * 0.30103 * Math.max(0, Math.getExponent(z)))
        : 40 + (long) (2.0 * Math.sqrt(z) / Math.log(10.0));
    if (digits > 1000) {
      return value;
    }
    try {
      final double refined;
      if (asymptotic) {
        final Apfloat argument = ApfloatMath.sqrt(ApfloatNumbers.exactApfloat(z, digits))
            .multiply(new Apfloat(2, digits));
        final double bessel = ApcomplexAsymptoticMath
            .besselJY(ApfloatNumbers.exactApfloat(b, digits).subtract(new Apfloat(1, digits)),
                argument)[0].real().doubleValue();
        refined = gamma(b) * Math.pow(Math.sqrt(z), 1.0 - b) * bessel;
      } else {
        refined = new FixedPrecisionApfloatHelper(digits)
            .hypergeometric0F1(ApfloatNumbers.exactApfloat(b, digits),
                ApfloatNumbers.exactApfloat(x, digits))
            .doubleValue();
      }
      return Double.isFinite(refined) ? refined : value;
    } catch (ArithmeticException | ApfloatRuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return value;
    }
  }

  /**
   * An Airy function or its derivative of the negative argument <code>-x</code> with
   * <code>x &gt;= 12</code>, from the asymptotic series: with <code>zeta = 2/3*x^(3/2)</code> and
   * <code>t = zeta - Pi/4</code>
   * <code>AiryAi(-x) = (Cos(t)*P + Sin(t)*Q)/(Sqrt(Pi)*x^(1/4))</code> and
   * <code>AiryBi(-x) = (-Sin(t)*P + Cos(t)*Q)/(Sqrt(Pi)*x^(1/4))</code>, where <code>P</code> has
   * the terms <code>u(k)/zeta^k</code> with an even <code>k</code>, <code>Q</code> those with an odd
   * one, and the sign changes every two terms. The error is below <code>10^-15</code> of the
   * amplitude.
   *
   * @param second <code>AiryBi</code> instead of <code>AiryAi</code>
   * @see <a href="https://dlmf.nist.gov/9.7#E9">DLMF 9.7.9 - 9.7.12</a>
   */
  private static double airyOscillating(double x, boolean second, boolean derivative) {
    final double zeta = 2.0 / 3.0 * x * Math.sqrt(x);
    double even = 1.0;
    double odd = 0.0;
    double u = 1.0;
    double power = 1.0;
    double last = Double.MAX_VALUE;
    for (int k = 1; k < 200; k++) {
      u *= (6.0 * k - 5.0) * (6.0 * k - 3.0) * (6.0 * k - 1.0) / (216.0 * k * (2.0 * k - 1.0));
      power /= zeta;
      final double term = power * (derivative ? u * (6.0 * k + 1.0) / (1.0 - 6.0 * k) : u);
      final double size = Math.abs(term);
      if (size >= last) {
        break;
      }
      final double signed = ((k >> 1) & 1) == 0 ? term : -term;
      if ((k & 1) == 0) {
        even += signed;
      } else {
        odd += signed;
      }
      last = size;
      if (size < 1.0e-17 * Math.max(Math.abs(even), Math.abs(odd))) {
        break;
      }
    }
    final double t = airyPhase(x) - Math.PI / 4.0;
    final double sin = Math.sin(t);
    final double cos = Math.cos(t);
    final double root = Math.sqrt(Math.sqrt(x));
    if (derivative) {
      return root / Math.sqrt(Math.PI) * (second ? cos * even + sin * odd : sin * even - cos * odd);
    }
    return (second ? cos * odd - sin * even : cos * even + sin * odd) / (Math.sqrt(Math.PI) * root);
  }

  public static double airyAi(double value) {
    if (value <= -AIRY_ASYMPTOTIC && value != Double.NEGATIVE_INFINITY) {
      return airyOscillating(-value, false, false);
    }
    if (value >= AIRY_ASYMPTOTIC) {
      // E^(-zeta)/(2*Sqrt(Pi)*x^(1/4)) times the series; apfloat needs minutes at x = 300
      double zeta = 2.0 / 3.0 * value * Math.sqrt(value);
      return Math.exp(-zeta) / (2.0 * Math.sqrt(Math.PI) * Math.sqrt(Math.sqrt(value)))
          * airySeries(zeta, -1, false);
    }
    if (Math.abs(value) <= RealAiry.MAX_ARGUMENT) {
      return RealAiry.value(value, false, false);
    }
    try {
      return EvalEngine.getApfloatDouble().airyAi(apfloatOf(value)).doubleValue();
    } catch (LossOfPrecisionException lpe) {
      return 0.0;
    }
  }

  /**
   * <code>AiryAi'(x)</code> as a machine double, with the two ends of the range as
   * {@link #airyAi(double)}.
   */
  public static double airyAiPrime(double value) {
    if (value <= -AIRY_ASYMPTOTIC && value != Double.NEGATIVE_INFINITY) {
      return airyOscillating(-value, false, true);
    }
    if (value >= AIRY_ASYMPTOTIC) {
      double zeta = 2.0 / 3.0 * value * Math.sqrt(value);
      return -Math.sqrt(Math.sqrt(value)) * Math.exp(-zeta) / (2.0 * Math.sqrt(Math.PI))
          * airySeries(zeta, -1, true);
    }
    if (Math.abs(value) <= RealAiry.MAX_ARGUMENT) {
      return RealAiry.value(value, false, true);
    }
    try {
      return EvalEngine.getApfloatDouble().airyAiPrime(apfloatOf(value)).doubleValue();
    } catch (LossOfPrecisionException lpe) {
      return 0.0;
    }
  }

  /**
   * <code>AiryBi(x)</code> as a machine double.
   *
   * <p>
   * For a positive <code>x</code> the function grows like <code>exp(2/3*x^(3/2))</code> and leaves
   * the range of a double at <code>x = 104</code>: an infinity is the answer, which the caller
   * turns into <code>Overflow()</code>. For a negative <code>x</code> it oscillates as
   * {@link #airyAi(double)} does.
   */
  public static double airyBi(double value) {
    if (value <= -AIRY_ASYMPTOTIC && value != Double.NEGATIVE_INFINITY) {
      return airyOscillating(-value, true, false);
    }
    if (value >= AIRY_ASYMPTOTIC && value < 104.0) {
      // below the argument where the result leaves the range of a double
      double zeta = 2.0 / 3.0 * value * Math.sqrt(value);
      return Math.exp(zeta) / (Math.sqrt(Math.PI) * Math.sqrt(Math.sqrt(value)))
          * airySeries(zeta, 1, false);
    }
    if (Math.abs(value) <= RealAiry.MAX_ARGUMENT) {
      return RealAiry.value(value, true, false);
    }
    try {
      return EvalEngine.getApfloatDouble().airyBi(apfloatOf(value)).doubleValue();
    } catch (LossOfPrecisionException lpe) {
      return value > 0.0 ? Double.POSITIVE_INFINITY : 0.0;
    }
  }

  /**
   * <code>AiryBi'(x)</code> as a machine double, with the two ends of the range as
   * {@link #airyBi(double)}.
   */
  public static double airyBiPrime(double value) {
    if (value <= -AIRY_ASYMPTOTIC && value != Double.NEGATIVE_INFINITY) {
      return airyOscillating(-value, true, true);
    }
    if (value >= AIRY_ASYMPTOTIC && value < 104.0) {
      double zeta = 2.0 / 3.0 * value * Math.sqrt(value);
      return Math.sqrt(Math.sqrt(value)) * Math.exp(zeta) / Math.sqrt(Math.PI)
          * airySeries(zeta, 1, true);
    }
    if (Math.abs(value) <= RealAiry.MAX_ARGUMENT) {
      return RealAiry.value(value, true, true);
    }
    try {
      return EvalEngine.getApfloatDouble().airyBiPrime(apfloatOf(value)).doubleValue();
    } catch (LossOfPrecisionException lpe) {
      return value > 0.0 ? Double.POSITIVE_INFINITY : 0.0;
    }
  }

  public static double angerJ(double v, double z) {
    return EvalEngine.getApfloatDouble().angerJ(apfloatOf(v), apfloatOf(z)).doubleValue();
  }

  private static boolean isInteger(double v) {
    return !Double.isInfinite(v) && v == Math.rint(v);
  }

  /**
   * <code>BesselI(v, x)</code> as a machine double. Same split as {@link #besselJ(double, double)}:
   * {@link BesselIK} where it is validated, Apfloat elsewhere and whenever BesselIK reports NaN.
   */
  public static double besselI(double v, double x) {
    if (BesselIK.isSupported(v, x)) {
      double result = BesselIK.besselI(v, x);
      if (!Double.isNaN(result)) {
        return result;
      }
    }
    if (x > 0.0) {
      return besselGuarded(ApcomplexBesselMath::besselI, v, x);
    }
    if (x < 0.0 && isInteger(v)) {
      return v % 2.0 == 0.0 ? besselI(v, -x) : -besselI(v, -x);
    }
    return EvalEngine.getApfloatDouble().besselI(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  /**
   * A Bessel function of a positive machine number by the arbitrary precision routine. The two
   * doubles are taken as the binary numbers they are, and the routine adds the digits which the
   * function cancels, or which the size of the argument takes from the phase:
   * {@link EvalEngine#getApfloatDouble()} alone gave 5 digits of <code>BesselY(0, 1.0*^12)</code>
   * and no number for <code>BesselJ(0, 1.0*^10)</code>.
   *
   * @throws ArithmeticException if the value is not real
   */
  private static double besselGuarded(BinaryOperator<Apcomplex> function, double v, double x) {
    final int digits = (int) ParserConfig.MACHINE_PRECISION + 1;
    Apcomplex value =
        function.apply(apfloatOf(v, digits), apfloatOf(x, digits));
    if (value.imag().signum() != 0) {
      throw new ArithmeticException("Bessel function with a complex value");
    }
    return value.real().doubleValue();
  }

  /**
   * <code>head(nu, z)</code> for one of the heads <code>BesselI, BesselJ, BesselK, BesselY</code>
   * by {@link #besselComplex(BinaryOperator, BinaryOperator, INumber, INumber)}.
   */
  static Apcomplex besselComplex(ISymbol head, INumber nu, INumber z) {
    if (head == S.BesselI) {
      return besselComplex(ApcomplexBesselMath::besselI,
          (n, x) -> EvalEngine.getApfloatDouble().besselI(n, x), nu, z);
    }
    if (head == S.BesselJ) {
      return besselComplex(ApcomplexBesselMath::besselJ,
          (n, x) -> EvalEngine.getApfloatDouble().besselJ(n, x), nu, z);
    }
    if (head == S.BesselK) {
      return besselComplex(ApcomplexBesselMath::besselK,
          (n, x) -> EvalEngine.getApfloatDouble().besselK(n, x), nu, z);
    }
    return besselComplex(ApcomplexBesselMath::besselY,
        (n, x) -> EvalEngine.getApfloatDouble().besselY(n, x), nu, z);
  }

  /**
   * A Bessel function with a complex value by the arbitrary precision routine, as
   * {@link #besselGuarded(BinaryOperator, double, double)}: the series of the library at the
   * precision of a double gave <code>-97+23*I</code> for <code>BesselI(100.5, 60.0+20.0*I)</code>,
   * which is <code>10^-5</code>.
   *
   * @param function the routine which adds the digits the function cancels
   * @param library the function of the library, for the argument zero
   */
  public static Apcomplex besselComplex(BinaryOperator<Apcomplex> function,
      BinaryOperator<Apcomplex> library, INumber nu, INumber z) {
    final int digits = (int) ParserConfig.MACHINE_PRECISION + 1;
    final Apcomplex order = WorkingPrecision.apcomplex(nu, digits);
    final Apcomplex argument = WorkingPrecision.apcomplex(z, digits);
    if (argument.real().signum() == 0 && argument.imag().signum() == 0) {
      return library.apply(nu.apcomplexValue(), z.apcomplexValue());
    }
    return function.apply(order, argument);
  }

  /**
   * <code>BesselJ(v, x)</code> as a machine double.
   *
   * <p>
   * Uses {@link BesselJY} where that is validated and falls back to Apfloat everywhere else. The
   * fall-back is not a formality: Apfloat needs milliseconds for a single evaluation - enough to
   * make a Bessel-zero root find take a second - while the double implementation needs well under a
   * microsecond, so the split is what makes numeric Bessel work usable at all. {@link BesselJY}
   * reports NaN when its own conditioning check fails, which routes those points here too.
   */
  public static double besselJ(double v, double x) {
    if (BesselJY.isSupported(v, x)) {
      double result = BesselJY.besselJ(v, x);
      if (!Double.isNaN(result)) {
        return result;
      }
    }
    if (x > 0.0) {
      // beyond the validated domain: the expansion for a large argument, which keeps the phase
      double[] hankel = BesselJY.hankel(v, x);
      return hankel != null ? hankel[0] : besselGuarded(ApcomplexBesselMath::besselJ, v, x);
    }
    if (x < 0.0 && isInteger(v)) {
      // an even or odd function: the series below takes milliseconds for each value
      return v % 2.0 == 0.0 ? besselJ(v, -x) : -besselJ(v, -x);
    }
    return EvalEngine.getApfloatDouble().besselJ(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  /**
   * <code>BesselK(v, x)</code> as a machine double. See {@link #besselI(double, double)}. Note that
   * {@code BesselJS.besselK} is NOT used: it is wrong by 8e-7 against Apfloat at 40 digits.
   */
  public static double besselK(double v, double x) {
    if (BesselIK.isSupported(v, x)) {
      double result = BesselIK.besselK(v, x);
      if (!Double.isNaN(result)) {
        return result;
      }
    }
    if (x > 0.0) {
      return besselGuarded(ApcomplexBesselMath::besselK, v, x);
    }
    return EvalEngine.getApfloatDouble().besselK(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  /**
   * <code>BesselY(v, x)</code> as a machine double. See {@link #besselJ(double, double)} for how
   * the double implementation and the Apfloat fall-back divide the domain.
   */
  public static double besselY(double v, double x) {
    if (BesselJY.isSupported(v, x)) {
      double result = BesselJY.besselY(v, x);
      if (!Double.isNaN(result)) {
        return result;
      }
    }
    if (x > 0.0) {
      double[] hankel = BesselJY.hankel(v, x);
      return hankel != null ? hankel[1] : besselGuarded(ApcomplexBesselMath::besselY, v, x);
    }
    return EvalEngine.getApfloatDouble().besselY(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  /**
   * <code>StruveH(v, x)</code> as a machine double for an argument beyond 100, where
   * {@link #besselY(double, double)} keeps the phase of a large argument:
   * <code>BesselY(v, x)</code> plus the expansion of the difference of the two functions,
   * <code>1/Pi*Sum(Gamma(k+1/2)/Gamma(v+1/2-k)*(x/2)^(v-2*k-1))</code>.
   *
   * @return {@link Double#NaN} where the expansion doesn't apply or doesn't reach the precision of
   *         a double, an infinity where the value leaves the range of one
   * @see <a href="https://dlmf.nist.gov/11.6#E1">DLMF 11.6.1</a>
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "exact test for a pole of Gamma(v+1/2) at a non-positive integer")
  public static double struveHLargeArgument(double v, double x) {
    if (!(x > 100.0) || Double.isInfinite(x) || !(4.0 * x > 5.0 * Math.abs(v))) {
      return Double.NaN;
    }
    final double half = x / 2.0;
    final double order = v + 0.5;
    double sum = 0.0;
    double smallest = 0.0;
    // every term vanishes at a pole of Gamma(v+1/2): StruveH is BesselY there
    if (!(order <= 0.0 && order == Math.rint(order))) {
      final double gamma = gamma(order);
      // k = 0: (x/2)^(v-1)/(Sqrt(Pi)*Gamma(v+1/2))
      double term = Math.pow(half, v - 1.0) / (Math.sqrt(Math.PI) * gamma);
      if (Double.isNaN(term) || Double.isInfinite(gamma) || gamma == 0.0) {
        return Double.NaN;
      }
      if (Double.isInfinite(term)) {
        return term;
      }
      for (int k = 0; k < 200; k++) {
        sum += term;
        smallest = Math.abs(term);
        // term(k+1)/term(k) = (k+1/2)*(v-1/2-k)/(x/2)^2
        final double ratio = (k + 0.5) * (v - 0.5 - k) / half / half;
        if (!(Math.abs(ratio) < 1.0)) {
          // an asymptotic series says nothing behind its smallest term
          break;
        }
        term *= ratio;
        if (Math.abs(term) <= 1.0e-17 * Math.abs(sum)) {
          smallest = Math.abs(term);
          break;
        }
      }
    }
    final double bessel = besselY(v, x);
    final double value = bessel + sum;
    if (!(smallest <= Math.ulp(1.0) * Math.max(Math.abs(value), Math.abs(bessel)))) {
      return Double.NaN;
    }
    return value;
  }

  /** The nodes of the 20 point Gauss-Legendre rule on <code>[-1, 1]</code>. */
  private static final double[] LEGENDRE_NODES;

  /** The weights of the 20 point Gauss-Legendre rule. */
  private static final double[] LEGENDRE_WEIGHTS;

  static {
    org.hipparchus.analysis.integration.gauss.GaussIntegrator rule =
        new org.hipparchus.analysis.integration.gauss.GaussIntegratorFactory().legendre(20);
    LEGENDRE_NODES = new double[rule.getNumberOfPoints()];
    LEGENDRE_WEIGHTS = new double[rule.getNumberOfPoints()];
    for (int i = 0; i < LEGENDRE_NODES.length; i++) {
      LEGENDRE_NODES[i] = rule.getPoint(i);
      LEGENDRE_WEIGHTS[i] = rule.getWeight(i);
    }
  }

  /**
   * <code>StruveH(v, x)</code> as a machine double for a real order and <code>x &gt; 0</code>:
   * the power series where its terms do not cancel, <code>BesselY(v, x)</code> plus the integral
   * of DLMF 11.5.2 above, the expansion of {@link #struveHLargeArgument(double, double)} beyond
   * 100. The arbitrary precision series, which the arguments below 100 needed before, takes
   * milliseconds for one value.
   *
   * An order of at most <code>-1/2</code>, where the series cancels, comes from the two orders
   * above <code>-1/2</code> by the recurrence in the order.
   *
   * @return {@link Double#NaN} where none of these reaches the precision of a double - a value
   *         of a size the factors leave, an order below <code>-60</code>
   * @see <a href="https://dlmf.nist.gov/11.5#E2">DLMF 11.5.2</a>
   */
  public static double struveH(double v, double x) {
    if (!(x > 0.0) || !Double.isFinite(v) || Double.isInfinite(x)) {
      return Double.NaN;
    }
    if (x > 100.0) {
      return struveHLargeArgument(v, x);
    }
    final double series = struveSeries(v, x, true);
    if (!Double.isNaN(series)) {
      return series;
    }
    if (!(v > -0.5)) {
      return struveHDownward(v, x);
    }
    // H(v,x) - Y(v,x) = 2*(x/2)^v/(Sqrt(Pi)*Gamma(v+1/2))*Integrate(E^(-x*t)*(1+t^2)^(v-1/2),
    // {t,0,Infinity}), with u = x*t
    final double exponent = v - 0.5;
    final double integral = laplaceIntegral(u -> Math.pow(1.0 + (u / x) * (u / x), exponent),
        Math.max(0.0, 2.0 * exponent)) / x;
    final double factor = 2.0 * Math.pow(0.5 * x, v) / (Math.sqrt(Math.PI) * gamma(v + 0.5));
    final double correction = factor * integral;
    final double bessel = besselY(v, x);
    final double value = bessel + correction;
    // the two terms cancel where BesselY is large, for an order above the argument; next to a
    // zero of the function the absolute error stays that of the size sqrt(2/(Pi*x)) of the waves
    final double size = Math.max(Math.abs(value), Math.sqrt(2.0 / (Math.PI * x)));
    if (!Double.isFinite(value) || Math.max(Math.abs(bessel), Math.abs(correction)) > 100.0 * size) {
      return Double.NaN;
    }
    return value;
  }

  /** The lowest order which {@link #struveHDownward(double, double)} reaches. */
  private static final double MIN_STRUVE_ORDER = -60.0;

  /**
   * <code>StruveH(v, x)</code> for <code>v &lt;= -1/2</code> by the recurrence
   * <code>H(m-1,x) = 2*m/x*H(m,x) - H(m+1,x) + (x/2)^m/(Sqrt(Pi)*Gamma(m+3/2))</code> from the two
   * orders above <code>-1/2</code> which differ from <code>v</code> by an integer. Towards lower
   * orders the functions of negative order grow like <code>BesselY</code>, which is the direction
   * in which the recurrence is stable.
   *
   * @see <a href="https://dlmf.nist.gov/11.4#E23">DLMF 11.4.23</a>
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "exact test for a half-integer order")
  private static double struveHDownward(double v, double x) {
    if (!(v >= MIN_STRUVE_ORDER)) {
      return Double.NaN;
    }
    if (v + 0.5 == Math.rint(v + 0.5)) {
      // H(-n-1/2,x) = (-1)^n*BesselJ(n+1/2,x): the solution of the recurrence which decreases
      // towards lower orders, which the recurrence cannot follow
      final int n = (int) Math.rint(-0.5 - v);
      final double bessel = besselJ(-v, x);
      return (n & 1) == 0 ? bessel : -bessel;
    }
    // the smallest order v+steps above -1/2
    final int steps = (int) Math.floor(-0.5 - v) + 1;
    final double upper = struveH(v + steps + 1, x);
    final double start = struveH(v + steps, x);
    if (Double.isNaN(upper) || Double.isNaN(start)) {
      return Double.NaN;
    }
    final double value = struveHRecurrence(v, x, steps, start, upper);
    if (!Double.isFinite(value)) {
      return Double.NaN;
    }
    // The condition of the recurrence: the starting values have rounding errors, and the change
    // of each by the relative amount delta changes the result by at most 100*delta of its size -
    // next to a half-integer order the function is mostly the solution which decreases towards
    // lower orders, whose digits the recurrence loses.
    final double delta = 1.0e-8;
    final double scale = Math.max(Math.abs(value), Math.sqrt(2.0 / (Math.PI * x)));
    final double changed1 = struveHRecurrence(v, x, steps, start * (1.0 + delta), upper);
    final double changed2 = struveHRecurrence(v, x, steps, start, upper * (1.0 + delta));
    if (!(Math.abs(changed1 - value) <= 100.0 * delta * scale)
        || !(Math.abs(changed2 - value) <= 100.0 * delta * scale)) {
      return Double.NaN;
    }
    return value;
  }

  /**
   * The recurrence of {@link #struveHDownward(double, double)} from <code>H(v+steps, x)</code> and
   * <code>H(v+steps+1, x)</code> down to <code>H(v, x)</code>.
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "exact test for a pole of the gamma function")
  private static double struveHRecurrence(double v, double x, int steps, double start,
      double above) {
    final double half = 0.5 * x;
    double upper = above;
    double value = start;
    for (double m = v + steps; m > v + 0.5; m -= 1.0) {
      // (x/2)^m/(Sqrt(Pi)*Gamma(m+3/2)), which is 0 at a pole of the gamma function
      final double argument = m + 1.5;
      final double inhomogeneous = argument <= 0.0 && argument == Math.rint(argument) ? 0.0
          : Math.pow(half, m) / (Math.sqrt(Math.PI) * gamma(argument));
      final double lower = 2.0 * m / x * value - upper + inhomogeneous;
      upper = value;
      value = lower;
    }
    return value;
  }

  /**
   * <code>StruveL(v, x)</code> as a machine double for a real order above <code>-3/2</code> and
   * <code>x &gt; 0</code>: the power series, whose terms are all positive and do not cancel.
   *
   * @return {@link Double#NaN} for another order, or a value beyond the range of a double
   * @see <a href="https://dlmf.nist.gov/11.2#E2">DLMF 11.2.2</a>
   */
  public static double struveL(double v, double x) {
    if (!(x > 0.0) || !Double.isFinite(v) || Double.isInfinite(x)) {
      return Double.NaN;
    }
    return struveSeries(v, x, false);
  }

  /**
   * The power series <code>(x/2)^(v+1)*Sum((-+1)^k*(x/2)^(2*k)/(Gamma(k+3/2)*Gamma(k+v+3/2)))</code>
   * of <code>StruveH</code> (alternating) or <code>StruveL</code>.
   *
   * @return {@link Double#NaN} if an argument of a gamma function is not positive, the first term
   *         is no normal double, the sum is not finite, or the alternating terms cancel more than
   *         two digits
   */
  private static double struveSeries(double v, double x, boolean alternating) {
    final double order = v + 1.5;
    if (!(order > 0.0)) {
      return Double.NaN;
    }
    final double half = 0.5 * x;
    // Gamma(3/2) = Sqrt(Pi)/2
    double term = Math.pow(half, v + 1.0) / (0.5 * Math.sqrt(Math.PI) * gamma(order));
    if (!Double.isFinite(term) || !(term >= Double.MIN_NORMAL)) {
      return Double.NaN;
    }
    final double square = (alternating ? -half : half) * half;
    double sum = term;
    double largest = term;
    for (int k = 0; k < 5000; k++) {
      term *= square / ((k + 1.5) * (k + order));
      sum += term;
      largest = Math.max(largest, Math.abs(term));
      if (Math.abs(term) <= 1.0e-17 * Math.abs(sum)) {
        if (!Double.isFinite(sum) || largest > 100.0 * Math.abs(sum)) {
          return Double.NaN;
        }
        return sum;
      }
    }
    return Double.NaN;
  }

  /**
   * <code>Integrate(E^(-u)*f(u), {u,0,Infinity})</code> for a smooth <code>f</code> which grows at
   * most like a power, by the 20 point Gauss-Legendre rule on intervals of length 4, until an
   * interval beyond <code>peak</code> adds nothing.
   *
   * @param peak a point behind which <code>E^(-u)*f(u)</code> decreases
   */
  private static double laplaceIntegral(java.util.function.DoubleUnaryOperator f, double peak) {
    final double width = 4.0;
    double sum = 0.0;
    for (int panel = 0; panel < 2000; panel++) {
      final double lower = panel * width;
      final double middle = lower + 0.5 * width;
      double part = 0.0;
      for (int i = 0; i < LEGENDRE_NODES.length; i++) {
        final double u = middle + 0.5 * width * LEGENDRE_NODES[i];
        part += LEGENDRE_WEIGHTS[i] * Math.exp(-u) * f.applyAsDouble(u);
      }
      part *= 0.5 * width;
      sum += part;
      if (lower > peak && Math.abs(part) <= 1.0e-17 * Math.abs(sum)) {
        break;
      }
    }
    return sum;
  }

  /**
   * <code>Beta(a, b)</code> as a machine double.
   *
   * <p>
   * Routed through the complex log-gamma form rather than the real quotient
   * <code>Gamma(a)Gamma(b)/Gamma(a+b)</code>: the quotient loses the answer next to the poles at
   * the non-positive integers, where Beta is legitimately enormous rather than undefined. Beta of
   * real arguments is real, so the imaginary part is only rounding residue - a result carrying more
   * than that is not trusted and falls back.
   */
  public static double beta(double a, double b) {
    if (a > 0.0 && b > 0.0 && Math.max(a, b) >= 20.0 && Double.isFinite(a) && Double.isFinite(b)) {
      return a <= b ? betaOfLarge(a, b) : betaOfLarge(b, a);
    }
    Complex beta = ComplexGamma.beta(new Complex(a, 0.0), new Complex(b, 0.0));
    if (beta != null) {
      double re = beta.getReal();
      double im = beta.getImaginary();
      if (Math.abs(im) <= 1.0e-12 * Math.abs(re)) {
        return re;
      }
    }
    return EvalEngine.getApfloatDouble().beta(apfloatOf(a), apfloatOf(b)).doubleValue();
  }

  /** The coefficients <code>B(2k)/(2k*(2k-1))</code> of the Stirling series of the logarithm. */
  private static final double[] STIRLING = {1.0 / 12.0, -1.0 / 360.0, 1.0 / 1260.0, -1.0 / 1680.0,
      1.0 / 1188.0, -691.0 / 360360.0, 1.0 / 156.0, -3617.0 / 122400.0};

  /**
   * The Stirling series <code>LogGamma(z) - (z-1/2)*Log(z) + z - Log(2*Pi)/2</code> for an argument
   * of at least 20, where its 8 terms reach the precision of a double.
   */
  private static double stirling(double z) {
    final double w = 1.0 / z / z;
    double sum = 0.0;
    for (int i = STIRLING.length - 1; i >= 0; i--) {
      sum = sum * w + STIRLING[i];
    }
    return sum / z;
  }

  /**
   * <code>Beta(a, b)</code> for <code>0 &lt; a &lt;= b</code> and <code>b &gt;= 20</code>:
   * <code>Gamma(a)*Gamma(b)/Gamma(a+b)</code> with the Stirling series of the two gamma functions
   * of a large argument, whose logarithms are subtracted term by term.
   *
   * <p>
   * The difference of the two logarithms themselves has the error of one of them, which is the
   * precision times <code>b*Log(b)</code>: it left 9 digits of <code>Beta(0.5, 1.0*^6)</code>, and
   * none beyond <code>b = 10^16</code>.
   */
  private static double betaOfLarge(double a, double b) {
    final double c = a + b;
    // Log(Gamma(b)/Gamma(a+b)) + a*Log(a+b)
    final double rest = -(b - 0.5) * Math.log1p(a / b) + a + stirling(b) - stirling(c);
    if (a <= 170.0) {
      final double power = Math.pow(c, -a);
      final double gamma = gamma(a) * Math.exp(rest);
      if (power > 1.0e-290 && gamma < 1.0e300) {
        return gamma * power;
      }
    }
    // next to the ends of the range of a double: the logarithm, with the error of its size
    return Math.exp(org.hipparchus.special.Gamma.logGamma(a) - a * Math.log(c) + rest);
  }

  /**
   * <code>{Sin(Pi*x), Cos(Pi*x)}</code> from the argument modulo 2, which is exact for a double of
   * any size, with the exact values at the multiples of 1/2.
   */
  private static double[] sinCosPi(double x) {
    final double r = x % 2.0;
    final double n = Math.rint(2.0 * r);
    final double t = Math.PI * (r - n / 2.0);
    final double sin = Math.sin(t);
    final double cos = Math.cos(t);
    switch (((int) n) & 3) {
      case 0:
        return new double[] {sin, cos};
      case 1:
        return new double[] {cos, -sin};
      case 2:
        return new double[] {-sin, -cos};
      default:
        return new double[] {-cos, sin};
    }
  }

  /**
   * <code>Binomial(n, k)</code> of machine numbers where the quotient
   * <code>Gamma(n+1)/(Gamma(k+1)*Gamma(n-k+1))</code> has a gamma function beyond the range of a
   * double, or one of a negative argument of a large size: <code>Binomial(1.0*^20, 3.0)</code> and
   * <code>Binomial(-0.5, 1.0*^20)</code> were <code>0.0</code>.
   *
   * @return {@link Double#NaN} if the quotient is left to the gamma functions: small arguments, a
   *         value beyond the range of a double, or a case this method has no formula for
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "exact tests for integer arguments and an integer difference")
  public static double binomial(double n, double k) {
    if (!Double.isFinite(n) || !Double.isFinite(k) || Math.max(Math.abs(n), Math.abs(k)) < 20.0) {
      return Double.NaN;
    }
    final double j = n - k;
    if (k <= -1.0 && k != Math.rint(k) && j > -1.0) {
      // Binomial(n, n-k): the formulas below have none for a lower index below -1, and the
      // gamma functions of the quotient leave the range - Binomial(0.5, -700.5)
      return binomial(n, j);
    }
    // whether n-k is an integer, which the difference of a small and a large double doesn't show
    final boolean integerDifference = n - Math.floor(n) == k - Math.floor(k);
    double value = Double.NaN;
    if (k == Math.rint(k) && k >= 0.0 && k <= 64.0) {
      // (n-k+1)*(n-k+2)*...*n/k!
      value = 1.0;
      for (int i = 1; i <= k; i++) {
        value = value * (j + i) / i;
      }
    } else if (integerDifference && j >= 0.0 && j <= 64.0) {
      // Binomial(n, n-k)
      value = 1.0;
      for (int i = 1; i <= j; i++) {
        value = value * (k + i) / i;
      }
    } else if (n > -1.0 && k > -1.0) {
      if (j > -1.0) {
        // the three gamma functions have positive arguments
        value = 1.0 / ((n + 1.0) * beta(k + 1.0, j + 1.0));
      } else if (!integerDifference) {
        // 1/Gamma(n-k+1) is Gamma(k-n)*Sin(Pi*(k-n))/Pi
        final double[] ofK = sinCosPi(k);
        final double[] ofN = sinCosPi(n);
        value = (ofK[0] * ofN[1] - ofK[1] * ofN[0]) / Math.PI * beta(n + 1.0, k - n);
      } else {
        // a pole of Gamma(n-k+1)
        value = 0.0;
      }
    } else if (n < 0.0 && n != Math.rint(n) && k > -1.0) {
      // Gamma(n+1) and 1/Gamma(n-k+1) by the reflection formula:
      // Sin(Pi*(k-n))/Sin(Pi*(n+1))/((k-n)*Beta(-n, k+1))
      final double[] ofK = sinCosPi(k);
      final double[] ofN = sinCosPi(n);
      value = (ofK[0] * ofN[1] - ofK[1] * ofN[0]) / -ofN[0] / ((k - n) * beta(-n, k + 1.0));
    }
    return Double.isFinite(value) ? value : Double.NaN;
  }

  /**
   * Whether <code>Gamma(a+n)</code> has a pole and <code>Gamma(a)</code> has none, where
   * <code>Pochhammer(a, n)</code> is infinite. The sum of the two fractional parts tells whether
   * <code>a+n</code> is an integer, which the sum of a small and a large double doesn't.
   */
  public static boolean isPochhammerPole(double a, double n) {
    if (!Double.isFinite(a) || !Double.isFinite(n) || !(a + n <= 0.0)) {
      return false;
    }
    final double fractions = (a - Math.floor(a)) + (n - Math.floor(n));
    return (fractions == 0.0 || fractions == 1.0) && !(a <= 0.0 && a == Math.rint(a));
  }

  /**
   * <code>Pochhammer(a, n)</code> of machine numbers where the quotient
   * <code>Gamma(a+n)/Gamma(a)</code> has a gamma function beyond the range of a double, or the
   * two cancel: <code>Pochhammer(1.0*^20, 3.0)</code> was <code>0.0</code>, and
   * <code>Pochhammer(1.0*^6, 0.001)</code> had 9 digits.
   *
   * @return {@link Double#NaN} if the quotient is left to the gamma functions: small arguments, a
   *         pole, a value beyond the range of a double, or a case this method has no formula for
   */
  public static double pochhammerOfLarge(double a, double n) {
    if (!Double.isFinite(a) || !Double.isFinite(n) || n == 0.0
        || Math.max(Math.abs(a), Math.abs(n)) < 20.0) {
      return Double.NaN;
    }
    // whether a+n is an integer, which the sum of a small and a large double doesn't show
    final double fractions = (a - Math.floor(a)) + (n - Math.floor(n));
    final boolean integerSum = fractions == 0.0 || fractions == 1.0;
    final boolean integerA = a == Math.rint(a);
    final double sum = a + n;
    double value = Double.NaN;
    if (n == Math.rint(n) && Math.abs(n) <= 64.0) {
      // a*(a+1)*...*(a+n-1), or 1/((a-1)*(a-2)*...*(a+n))
      value = 1.0;
      if (n > 0.0) {
        for (int i = 0; i < n; i++) {
          value *= a + i;
        }
      } else {
        for (int i = 1; i <= -n; i++) {
          value /= a - i;
        }
      }
    } else if (a > 0.0 && sum > 0.0 && Math.abs(n) <= 170.0) {
      // Gamma(n)/Beta(a, n), or Beta(a+n, -n)/Gamma(-n)
      value = n > 0.0 ? gamma(n) / beta(a, n) : beta(sum, -n) / gamma(-n);
    } else if (integerSum && sum <= 0.0) {
      // a pole of Gamma(a+n)
      return Double.NaN;
    } else if (a > 0.0 && sum < 0.0) {
      // Gamma(a+n) = Pi/(Sin(Pi*(a+n))*Gamma(1-a-n)): the quotient is below the range of a double
      // with a large 1-a-n
      if (-n > 170.0) {
        value = 0.0;
      } else {
        final double[] ofA = sinCosPi(a);
        final double[] ofN = sinCosPi(n);
        final double sin = ofA[0] * ofN[1] + ofA[1] * ofN[0];
        value = Math.PI / (sin * beta(a, 1.0 - sum) * gamma(1.0 - n));
      }
    } else if (a < 0.0 && !integerA && sum < 0.0 && Math.abs(n) <= 170.0) {
      // Sin(Pi*a)/Sin(Pi*(a+n))*Gamma(1-a)/Gamma(1-a-n)
      final double[] ofA = sinCosPi(a);
      final double[] ofN = sinCosPi(n);
      final double sin = ofA[0] * ofN[1] + ofA[1] * ofN[0];
      final double upper = 1.0 - sum;
      final double quotient = n > 0.0 ? gamma(n) / beta(upper, n) : beta(1.0 - a, -n) / gamma(-n);
      value = ofA[0] / sin * quotient;
    } else if (a < 0.0 && !integerA && sum > 0.0 && n <= 170.0) {
      // Gamma(a) = Pi/(Sin(Pi*a)*Gamma(1-a))
      value = sinCosPi(a)[0] / Math.PI * beta(sum, 1.0 - a) * gamma(n + 1.0);
    }
    return Double.isFinite(value) ? value : Double.NaN;
  }

  public static double beta(double x, double a, double b) {
    // with guard digits: at machine precision the series cancels for large parameters
    long precision = EvalEngine.getApfloatDouble().precision();
    Apcomplex beta = ApcomplexBetaMath.beta(apfloatOf(x).precision(precision),
        apfloatOf(a).precision(precision), apfloatOf(b).precision(precision));
    if (beta.imag().signum() != 0) {
      throw new ArithmeticException("Result would be complex");
    }
    return beta.real().doubleValue();
  }

  public static double beta(double x1, double x2, double a, double b) {
    return EvalEngine.getApfloatDouble()
        .beta(apfloatOf(x1), apfloatOf(x2), apfloatOf(a), apfloatOf(b)).doubleValue();
  }

  public static double chebyshevT(double v, double x) {
    return EvalEngine.getApfloatDouble().chebyshevT(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  public static double chebyshevU(double v, double x) {
    return EvalEngine.getApfloatDouble().chebyshevU(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  public static double ellipticE(double value) {
    if (value >= 0.5 && value < 1.0) {
      // 1-m is exact in double for m >= 1/2; a decimal conversion of m would round it away
      // close to the logarithmic singularity at m == 1
      final double m1 = 1.0 - value;
      return m1 / 3.0 * (CarlsonEllipticIntegral.rD(0.0, m1, 1.0)
          + CarlsonEllipticIntegral.rD(0.0, 1.0, m1));
    }
    return EvalEngine.getApfloatDouble().ellipticE(apfloatOf(value)).doubleValue();
  }

  public static double ellipticK(double value) {
    if (value >= 0.5 && value < 1.0) {
      // 1-m is exact in double for m >= 1/2; a decimal conversion of m would round it away
      // close to the logarithmic singularity at m == 1
      return CarlsonEllipticIntegral.rF(0.0, 1.0 - value, 1.0);
    }
    return EvalEngine.getApfloatDouble().ellipticK(apfloatOf(value)).doubleValue();
  }

  public static double erf(double value) {
    if (Math.abs(value) < 1.0e-10) {
      // 2/Sqrt(Pi)*x: the square of the argument, which the incomplete gamma function takes,
      // is below the range of a double from 10^-162 on, and the result was 0
      return 1.1283791670955126 * value;
    }
    double x = Math.abs(value);
    if (x >= ERFC_UNDERFLOW || Double.isNaN(value)) {
      return org.hipparchus.special.Erf.erf(value);
    }
    if (x <= ERFC_SERIES_LIMIT) {
      double[] erf = erfSeries(value);
      return erf[0] + erf[1];
    }
    // 1-Erfc(x) with Erfc(x) < 2*10^-8: the subtraction keeps all digits
    double erf = 1.0 - erfcContinuedFraction(x);
    return value > 0.0 ? erf : -erf;
  }

  /**
   * The generalized error function <code>Erf(x1)-Erf(x0)</code>: the difference is taken from
   * double-double values of <code>Erfc()</code> on one side of the origin and of <code>Erf()</code>
   * across it. It is correctly rounded up to rare halfway cases for <code>|x0|, |x1| &lt;= 4</code>;
   * beyond, the tails have double precision and close arguments cancel digits.
   */
  public static double erf(double x0, double x1) {
    if (Double.isNaN(x0) || Double.isNaN(x1)) {
      return Double.NaN;
    }
    double[] difference;
    if (x0 >= 0.0 && x1 >= 0.0) {
      double[] erfc0 = erfcDoubleDouble(x0);
      double[] erfc1 = erfcDoubleDouble(x1);
      difference = add(erfc0[0], erfc0[1], -erfc1[0], -erfc1[1]);
    } else if (x0 <= 0.0 && x1 <= 0.0) {
      double[] erfc0 = erfcDoubleDouble(-x0);
      double[] erfc1 = erfcDoubleDouble(-x1);
      difference = add(erfc1[0], erfc1[1], -erfc0[0], -erfc0[1]);
    } else {
      double[] erf0 = erfDoubleDouble(x0);
      double[] erf1 = erfDoubleDouble(x1);
      difference = add(erf1[0], erf1[1], -erf0[0], -erf0[1]);
    }
    return difference[0] + difference[1];
  }

  /** <code>Erfc(x)</code> for <code>x &gt;= 0</code> as a double-double number. */
  private static double[] erfcDoubleDouble(double x) {
    if (x <= ERFC_SERIES_LIMIT) {
      double[] erf = erfSeries(x);
      return add(1.0, 0.0, -erf[0], -erf[1]);
    }
    if (x >= ERFC_UNDERFLOW) {
      return new double[] {0.0, 0.0};
    }
    return new double[] {erfcContinuedFraction(x), 0.0};
  }

  /** <code>Erf(x)</code> as a double-double number. */
  private static double[] erfDoubleDouble(double value) {
    double x = Math.abs(value);
    if (x <= ERFC_SERIES_LIMIT) {
      return erfSeries(value);
    }
    double[] erfc = erfcDoubleDouble(x);
    double[] erf = add(1.0, 0.0, -erfc[0], -erfc[1]);
    return value > 0.0 ? erf : new double[] {-erf[0], -erf[1]};
  }

  /** The absolute value below which the error function is summed in double-double arithmetic. */
  private static final double ERFC_SERIES_LIMIT = 4.0;

  /** The argument from which on the complementary error function is below the double range. */
  private static final double ERFC_UNDERFLOW = 27.3;

  /**
   * The complementary error function, correctly rounded up to rare halfway cases below
   * <code>|x|=4</code> and within an ulp beyond. The incomplete gamma functions of the library lose
   * the last two digits.
   */
  public static double erfc(double value) {
    double x = Math.abs(value);
    if (x >= ERFC_UNDERFLOW || Double.isNaN(value)) {
      return org.hipparchus.special.Erf.erfc(value);
    }
    if (x <= ERFC_SERIES_LIMIT) {
      return erfcSeries(value);
    }
    double tail = erfcContinuedFraction(x);
    return value > 0.0 ? tail : 2.0 - tail;
  }

  /** The continued fraction of the tail of the error function for <code>x &gt;= 4</code>. */
  private static double erfcContinuedFraction(double x) {
    double denominator = x;
    for (int k = 80; k >= 1; k--) {
      denominator = x + 0.5 * k / denominator;
    }
    double square = x * x;
    // Math.exp of the rounded square, corrected by the rounding error of the square
    double exponential = Math.exp(-square) * (1.0 - Math.fma(x, x, -square));
    return exponential / (denominator * 1.772453850905516);
  }

  /**
   * <code>1-Erf(x)</code> with about 32 digits for the error function of {@link #erfSeries}: the
   * cancellation against the small result costs less than 15 of them.
   */
  private static double erfcSeries(double x) {
    double[] erf = erfSeries(x);
    double[] result = add(1.0, 0.0, -erf[0], -erf[1]);
    return result[0] + result[1];
  }

  /**
   * <code>2/Sqrt(Pi)*Sum((-1)^n*x^(2n+1)/(n!*(2n+1)))</code> as a double-double number with about
   * 32 digits: the terms of at most <code>|x|=4</code> cost less than 15 of them.
   */
  private static double[] erfSeries(double x) {
    // twoOverSqrtPi = 2/Sqrt(Pi) as a double-double number
    final double twoOverSqrtPiHigh = 1.1283791670955126;
    final double twoOverSqrtPiLow = 1.533545961316588E-17;
    double x2High = x * x;
    double x2Low = Math.fma(x, x, -x2High);
    double termHigh = x;
    double termLow = 0.0;
    double sumHigh = x;
    double sumLow = 0.0;
    for (int n = 1; n < 200; n++) {
      // term = -term*x^2/n
      double productHigh = termHigh * x2High;
      double productLow =
          Math.fma(termHigh, x2High, -productHigh) + termHigh * x2Low + termLow * x2High;
      double[] quotient = divide(productHigh, productLow, n);
      termHigh = -quotient[0];
      termLow = -quotient[1];
      // sum += term/(2n+1)
      double[] part = divide(termHigh, termLow, 2.0 * n + 1.0);
      double[] sum = add(sumHigh, sumLow, part[0], part[1]);
      sumHigh = sum[0];
      sumLow = sum[1];
      if (Math.abs(part[0]) < 1.0e-34) {
        break;
      }
    }
    double high = sumHigh * twoOverSqrtPiHigh;
    double low = Math.fma(sumHigh, twoOverSqrtPiHigh, -high) + sumHigh * twoOverSqrtPiLow
        + sumLow * twoOverSqrtPiHigh;
    return add(high, low, 0.0, 0.0);
  }

  /** The double-double number <code>(aHigh+aLow)/b</code>. */
  private static double[] divide(double aHigh, double aLow, double b) {
    double q1 = aHigh / b;
    double remainder = Math.fma(-q1, b, aHigh) + aLow;
    double q2 = remainder / b;
    double high = q1 + q2;
    return new double[] {high, q2 - (high - q1)};
  }

  /** The double-double number <code>(aHigh+aLow)+(bHigh+bLow)</code>. */
  private static double[] add(double aHigh, double aLow, double bHigh, double bLow) {
    double sum = aHigh + bHigh;
    double virtual = sum - aHigh;
    double error = (aHigh - (sum - virtual)) + (bHigh - virtual) + aLow + bLow;
    double high = sum + error;
    return new double[] {high, error - (high - sum)};
  }

  public static double erfi(double value) {
    if (Math.abs(value) < 1.0e-10) {
      // 2/Sqrt(Pi)*x
      return 1.1283791670955126 * value;
    }
    return EvalEngine.getApfloatDouble().erfi(apfloatOf(value)).doubleValue();
  }

  public static double fibonacci(double n, double x) {
    return EvalEngine.getApfloatDouble().fibonacci(apfloatOf(n), apfloatOf(x)).doubleValue();
  }

  public static double fresnelC(double value) {
    return EvalEngine.getApfloatDouble().fresnelC(apfloatOf(value)).doubleValue();
  }

  public static double fresnelS(double value) {
    return EvalEngine.getApfloatDouble().fresnelS(apfloatOf(value)).doubleValue();
  }

  public static double gamma(double value) {
    return org.hipparchus.special.Gamma.gamma(value);
  }

  public static double gamma(double a, double x) {
    return EvalEngine.getApfloatDouble().gamma(apfloatOf(a), apfloatOf(x)).doubleValue();
  }

  public static double gamma(double a, double x0, double x1) {
    return EvalEngine.getApfloatDouble().gamma(apfloatOf(a), apfloatOf(x0), apfloatOf(x1))
        .doubleValue();
  }

  public static double gegenbauerC(double n, double x) {
    return EvalEngine.getApfloatDouble().gegenbauerC(apfloatOf(n), apfloatOf(x)).doubleValue();
  }

  public static double gegenbauerC(double n, double m, double x) {
    return EvalEngine.getApfloatDouble().gegenbauerC(apfloatOf(n), apfloatOf(m), apfloatOf(x))
        .doubleValue();
  }

  /** <code>Zeta(2), ..., Zeta(11)</code>: the coefficients of the series of the harmonic number at 0. */
  private static final double[] ZETA = {1.6449340668482264, 1.2020569031595943, 1.0823232337111382,
      1.0369277551433699, 1.0173430619844491, 1.0083492773819228, 1.0040773561979443,
      1.0020083928260822, 1.0009945751278181, 1.0004941886041195};

  /**
   * <code>HarmonicNumber(x)</code> as a machine double. Next to 0 it is the series
   * <code>Zeta(2)*x - Zeta(3)*x^2 + Zeta(4)*x^3 - ...</code>: the digamma function of
   * <code>1+x</code> has the digits of <code>x</code> which the sum with 1 leaves, and none below
   * <code>10^-16</code>.
   */
  public static double harmonicNumber(double value) {
    if (Math.abs(value) <= 0.01) {
      double sum = 0.0;
      for (int i = ZETA.length - 1; i >= 0; i--) {
        sum = ZETA[i] - value * sum;
      }
      return value * sum;
    }
    return EvalEngine.getApfloatDouble().harmonicNumber(apfloatOf(value)).doubleValue();
  }

  public static double harmonicNumber(double value, double r) {
    return EvalEngine.getApfloatDouble().harmonicNumber(apfloatOf(value), apfloatOf(r))
        .doubleValue();
  }

  public static double hermiteH(double v, double x) {
    return EvalEngine.getApfloatDouble().hermiteH(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  public static double hypergeometric0F1Regularized(double a, double b) {
    return EvalEngine.getApfloatDouble()
        .hypergeometric0F1Regularized(apfloatOf(a), apfloatOf(b)).doubleValue();
  }

  public static double hypergeometric1F1Regularized(double a, double b, double c) {
    return EvalEngine.getApfloatDouble()
        .hypergeometric1F1Regularized(apfloatOf(a), apfloatOf(b), apfloatOf(c)).doubleValue();
  }

  public static double hypergeometric2F1(double a, double b, double c, double d) {
    return EvalEngine.getApfloatDouble()
        .hypergeometric2F1(apfloatOf(a), apfloatOf(b), apfloatOf(c), apfloatOf(d))
        .doubleValue();
  }

  public static double hypergeometric2F1Regularized(double a, double b, double c, double d) {
    return EvalEngine.getApfloatDouble().hypergeometric2F1Regularized(apfloatOf(a),
        apfloatOf(b), apfloatOf(c), apfloatOf(d)).doubleValue();
  }

  public static double inverseErf(double value) {
    return org.hipparchus.special.Erf.erfInv(value);
  }

  /** The value below which the steps of {@link #inverseErfcTail} would run into subnormal numbers. */
  private static final double INVERSE_ERFC_TAIL_LIMIT = 1.0e-290;

  /**
   * The inverse of <code>Erfc</code> for <code>0 &lt; value &lt; 2</code>. Near the ends the
   * equation is solved for <code>Erfc</code> itself, since <code>erfInv(1 - value)</code> would lose
   * the digits of a small <code>value</code>.
   */
  public static double inverseErfc(double value) {
    if (value > 1.5 && value < 2.0) {
      // 2 - value is exact here
      return -inverseErfc(2.0 - value);
    }
    if (value >= INVERSE_ERFC_TAIL_LIMIT && value < 0.5) {
      return inverseErfcTail(value);
    }
    if (value > 0.0 && value < INVERSE_ERFC_TAIL_LIMIT) {
      return EvalEngine.getApfloatDouble().inverseErfc(new Apfloat(value)).doubleValue();
    }
    return org.hipparchus.special.Erf.erfcInv(value);
  }

  /**
   * The solution <code>y</code> of <code>Erfc(y) == value</code> for a <code>value</code> below
   * <code>1/2</code>: a rational approximation of the normal quantile (Abramowitz and Stegun,
   * 26.2.23, absolute error below <code>4.5*10^-4</code>), improved by Halley's method. A step cubes
   * the error, so three of them reach the machine precision everywhere.
   */
  private static double inverseErfcTail(double value) {
    double t = Math.sqrt(-2.0 * Math.log(0.5 * value));
    double y = (t - (2.515517 + t * (0.802853 + t * 0.010328))
        / (1.0 + t * (1.432788 + t * (0.189269 + t * 0.001308)))) / Math.sqrt(2.0);
    for (int i = 0; i < 3; i++) {
      // the Newton step (Erfc(y)-value)/Erfc'(y), with Erfc''(y)/Erfc'(y) == -2*y
      double step = (erfc(y) - value) / (-1.1283791670955126 * Math.exp(-y * y));
      y -= step / (1.0 + y * step);
    }
    return y;
  }

  public static double jacobiP(double n, double a, double b, double x) {
    return EvalEngine.getApfloatDouble()
        .jacobiP(apfloatOf(n), apfloatOf(a), apfloatOf(b), apfloatOf(x)).doubleValue();
  }

  public static double laguerreL(double n, double x) {
    return EvalEngine.getApfloatDouble().laguerreL(apfloatOf(n), apfloatOf(x)).doubleValue();
  }

  public static double laguerreL(double n, double a, double x) {
    return EvalEngine.getApfloatDouble().laguerreL(apfloatOf(n), apfloatOf(a), apfloatOf(x))
        .doubleValue();
  }

  public static double legendreP(double v, double x) {
    return EvalEngine.getApfloatDouble().legendreP(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  public static double legendreP(double v, double m, double x) {
    return EvalEngine.getApfloatDouble().legendreP(apfloatOf(v), apfloatOf(m), apfloatOf(x))
        .doubleValue();
  }

  public static double legendreQ(double v, double x) {
    return EvalEngine.getApfloatDouble().legendreQ(apfloatOf(v), apfloatOf(x)).doubleValue();
  }

  public static double legendreQ(double v, double m, double x) {
    return EvalEngine.getApfloatDouble().legendreQ(apfloatOf(v), apfloatOf(m), apfloatOf(x))
        .doubleValue();
  }

  public static double logGamma(double value) {
    return org.hipparchus.special.Gamma.logGamma(value);
  }

  public static double logisticSigmoid(double value) {
    return EvalEngine.getApfloatDouble().logisticSigmoid(apfloatOf(value)).doubleValue();
  }

  public static double pochhammer(double x, double n) {
    return EvalEngine.getApfloatDouble().pochhammer(apfloatOf(x), apfloatOf(n)).doubleValue();
  }

  public static double polyGamma(double value) {
    return org.hipparchus.special.Gamma.digamma(value);
  }

  public static double polyGamma(long n, double x) {
    return EvalEngine.getApfloatDouble().polygamma(n, apfloatOf(x)).doubleValue();
  }

  public static double polyLog(double n, double x) {
    return EvalEngine.getApfloatDouble().polylog(apfloatOf(n), apfloatOf(x)).doubleValue();
  }

  private DMath() {}
}
