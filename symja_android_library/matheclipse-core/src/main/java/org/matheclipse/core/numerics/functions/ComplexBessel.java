package org.matheclipse.core.numerics.functions;

import org.hipparchus.complex.Complex;

/**
 * The Bessel functions <code>J</code>, <code>Y</code>, <code>I</code> and <code>K</code> for
 * complex order and complex <code>double</code> argument.
 *
 * <p>
 * The Apfloat route costs about 25 ms for <code>K</code> and 4 to 8 ms for the others.
 *
 * <p>
 * <b>What is covered.</b> <code>J</code> and <code>I</code> come from their ascending series, which
 * converge for every argument and every order - the coefficients need a complex <code>Gamma</code>,
 * taken from {@link ComplexGamma}. <code>Y</code> and <code>K</code> are then reached by
 * reflection,
 * 
 * <pre>
 *   Y_v = (J_v cos(v Pi) - J_-v) / sin(v Pi)
 *   K_v = (Pi/2) (I_-v - I_v) / sin(v Pi)
 * </pre>
 * 
 * which divides by <code>sin(v Pi)</code> and therefore fails at an integer order. An integer order
 * takes the logarithmic series instead. <code>J</code> and <code>I</code> cover every order.
 *
 * <p>
 * The series terms grow like <code>exp(|z|)</code> before they decay, so for a large argument the
 * result is a small difference of large sums; the cancellation guard measures that and withdraws
 * the point rather than returning noise.
 */
public final class ComplexBessel {

  private static final double EPS = 1.0e-16;

  private static final int MAX_TERMS = 500;

  /**
   * Largest <code>|z|</code> offered. The ascending series loses roughly <code>|z|</code> nepers to
   * cancellation, so this is where a double still has digits left; past it the guard rejects and
   * Apfloat takes over.
   */
  private static final double MAX_NORM = 20.0;

  /** Largest <code>|v|</code> offered; beyond this the leading factor underflows anyway. */
  private static final double MAX_ORDER = 100.0;

  /**
   * How close to an integer an order may be before the reflection is refused. At a distance
   * <code>d</code> the division by <code>sin(v Pi)</code> costs about <code>-log10(d)</code>
   * digits, so 1e-8 caps the loss at eight and keeps four in hand.
   */
  private static final double MIN_DISTANCE_TO_INTEGER = 1.0e-8;

  /**
   * How much cancellation the reflection may suffer before the point is withdrawn.
   *
   * <p>
   * Tighter than the guard inside the series, and measured rather than chosen: <code>K</code>
   * decays like <code>exp(-|z|)</code> while the two <code>I</code> it is built from both grow like
   * <code>exp(|z|)</code>, so the difference is where the digits go. At <code>z = 3.54+3.54i</code>
   * a ratio of about 600 already produced 1.2e-12 - more than the naive <code>ratio * eps</code>
   * would suggest, because the two series carry their own error into the subtraction - so the bound
   * sits an order of magnitude below that.
   */
  private static final double REFLECTION_MAX_CANCELLATION = 50.0;

  private ComplexBessel() {}

  /** Whether {@link #besselJ} and {@link #besselI} are trusted here. */
  public static boolean isSupported(Complex v, Complex z) {
    if (v == null || z == null) {
      return false;
    }
    if (Double.isNaN(v.getReal()) || Double.isNaN(v.getImaginary()) || Double.isNaN(z.getReal())
        || Double.isNaN(z.getImaginary())) {
      return false;
    }
    if (z.getReal() == 0.0 && z.getImaginary() == 0.0) {
      return false; // J and I are fine at 0 but Y and K are singular; leave all four to the caller
    }
    return z.norm() <= MAX_NORM && v.norm() <= MAX_ORDER;
  }

  /**
   * Whether {@link #besselY} and {@link #besselK} are trusted here - additionally requiring the
   * order to stay clear of the integers, where the reflection they use breaks down.
   */
  public static boolean isSupportedSecondKind(Complex v, Complex z) {
    if (!isSupported(v, z)) {
      return false;
    }
    if (v.getImaginary() != 0.0) {
      return true; // only a real integer order is a problem
    }
    final double distance = Math.abs(v.getReal() - Math.rint(v.getReal()));
    return distance >= MIN_DISTANCE_TO_INTEGER;
  }

  /** <code>J_v(z)</code>, or null where the value is not trusted. */
  public static Complex besselJ(Complex v, Complex z) {
    Integer n = integerOrder(v);
    if (n != null && n < 0) {
      // J_-n = (-1)^n J_n
      Complex positive = besselJ(new Complex(-n), z);
      return positive == null || (n & 1) == 0 ? positive : positive.negate();
    }
    return isSupported(v, z) ? ascendingSeries(v, z, true) : null;
  }

  /** <code>I_v(z)</code>, or null where the value is not trusted. */
  public static Complex besselI(Complex v, Complex z) {
    Integer n = integerOrder(v);
    if (n != null && n < 0) {
      // I_-n = I_n
      return besselI(new Complex(-n), z);
    }
    return isSupported(v, z) ? ascendingSeries(v, z, false) : null;
  }

  /** The largest integer order of {@link #integerOrderSecondKind}. */
  private static final int MAX_INTEGER_ORDER = 60;

  /**
   * How much the terms of {@link #integerOrderSecondKind} may cancel: their norms summed may be at
   * most this multiple of the result, an error near <code>1e-14</code>.
   */
  private static final double INTEGER_ORDER_MAX_CANCELLATION = 50.0;

  /** Euler's constant. */
  private static final double EULER_GAMMA = 0.57721566490153286061;

  /**
   * <code>Y_n(z)</code> or <code>K_n(z)</code> for an integer <code>n</code> by the logarithmic
   * series (DLMF 10.8.1, 10.31.1), with <code>psi(k+1) = -EulerGamma + HarmonicNumber(k)</code>:
   *
   * <pre>
   *   K_n(z) = 1/2 (z/2)^-n Sum((n-k-1)!/k! (-z^2/4)^k, {k,0,n-1}) + (-1)^(n+1) log(z/2) I_n(z)
   *          + (-1)^n 1/2 (z/2)^n Sum((psi(k+1)+psi(n+k+1)) (z^2/4)^k/(k! (n+k)!), {k,0,Infinity})
   *   Y_n(z) = -1/Pi (z/2)^-n Sum((n-k-1)!/k! (z^2/4)^k, {k,0,n-1}) + 2/Pi log(z/2) J_n(z)
   *          - 1/Pi (z/2)^n Sum((psi(k+1)+psi(n+k+1)) (-z^2/4)^k/(k! (n+k)!), {k,0,Infinity})
   * </pre>
   *
   * on the principal branch of the logarithm. The norms of all terms are summed, and a value
   * whose terms cancel by more than {@link #INTEGER_ORDER_MAX_CANCELLATION} is withdrawn.
   *
   * @return the value or <code>null</code> if it isn't trusted
   */
  private static Complex integerOrderSecondKind(final int order, final Complex z,
      final boolean modified) {
    if (!isSupported(new Complex(order), z)) {
      return null;
    }
    final int n = Math.abs(order);
    if (n > MAX_INTEGER_ORDER) {
      return null;
    }
    final Complex half = z.divide(2.0);
    final Complex quarter = half.multiply(half);
    final Complex logHalf = half.log();
    // the finite sum of the negative powers
    Complex finite = Complex.ZERO;
    double finiteNorm = 0.0;
    if (n > 0) {
      final Complex step = modified ? quarter.negate() : quarter;
      // (n-1)!/0!
      double coefficient = 1.0;
      for (int i = 2; i < n; i++) {
        coefficient *= i;
      }
      Complex power = Complex.ONE;
      for (int k = 0; k < n; k++) {
        Complex term = power.multiply(coefficient);
        finite = finite.add(term);
        finiteNorm += term.norm();
        // (n-k-2)!/(k+1)! from (n-k-1)!/k!
        coefficient = n - k - 1 > 0 ? coefficient / ((n - k - 1) * (double) (k + 1)) : 0.0;
        power = power.multiply(step);
      }
      final Complex leading = integerPower(half, -n);
      if (!Double.isFinite(leading.getReal()) || !Double.isFinite(leading.getImaginary())) {
        return null;
      }
      finite = finite.multiply(leading);
      finiteNorm *= leading.norm();
    }
    // the series of J_n or I_n and the series with the digamma weights
    final Complex step = modified ? quarter : quarter.negate();
    double nFactorial = 1.0;
    for (int i = 2; i <= n; i++) {
      nFactorial *= i;
    }
    Complex term = new Complex(1.0 / nFactorial);
    double harmonicK = 0.0;
    double harmonicNK = 0.0;
    for (int i = 1; i <= n; i++) {
      harmonicNK += 1.0 / i;
    }
    Complex bessel = Complex.ZERO;
    double besselNorm = 0.0;
    Complex digamma = Complex.ZERO;
    double digammaNorm = 0.0;
    int k;
    for (k = 0; k <= MAX_TERMS; k++) {
      bessel = bessel.add(term);
      besselNorm += term.norm();
      Complex weighted = term.multiply(harmonicK + harmonicNK - 2.0 * EULER_GAMMA);
      digamma = digamma.add(weighted);
      digammaNorm += weighted.norm();
      if (k > 0 && term.norm() < EPS * Math.max(bessel.norm(), 1.0e-300)
          && weighted.norm() < EPS * Math.max(digamma.norm(), 1.0e-300)) {
        break;
      }
      term = term.multiply(step).divide((k + 1.0) * (n + k + 1.0));
      harmonicK += 1.0 / (k + 1);
      harmonicNK += 1.0 / (n + k + 1);
    }
    if (k > MAX_TERMS) {
      return null;
    }
    final Complex positive = integerPower(half, n);
    final double logNorm = logHalf.norm();
    final Complex result;
    final double norm;
    if (modified) {
      final double sign = (n & 1) == 0 ? 1.0 : -1.0;
      result = finite.multiply(0.5)
          .add(logHalf.multiply(positive).multiply(bessel).multiply(-sign))
          .add(positive.multiply(digamma).multiply(0.5 * sign));
      norm = 0.5 * finiteNorm + positive.norm() * (logNorm * besselNorm + 0.5 * digammaNorm);
    } else {
      result = finite.multiply(-1.0 / Math.PI)
          .add(logHalf.multiply(positive).multiply(bessel).multiply(2.0 / Math.PI))
          .subtract(positive.multiply(digamma).multiply(1.0 / Math.PI));
      norm = (finiteNorm + positive.norm() * (2.0 * logNorm * besselNorm + digammaNorm))
          / Math.PI;
    }
    if (!Double.isFinite(result.getReal()) || !Double.isFinite(result.getImaginary())
        || norm > INTEGER_ORDER_MAX_CANCELLATION * result.norm()) {
      return null;
    }
    // K_-n = K_n, Y_-n = (-1)^n Y_n
    return !modified && order < 0 && (n & 1) == 1 ? result.negate() : result;
  }

  /** <code>z^n</code> by repeated squaring. */
  private static Complex integerPower(Complex z, int n) {
    Complex result = Complex.ONE;
    Complex base = n < 0 ? z.reciprocal() : z;
    for (int m = Math.abs(n); m > 0; m >>= 1) {
      if ((m & 1) == 1) {
        result = result.multiply(base);
      }
      base = base.multiply(base);
    }
    return result;
  }

  /** The integer value of a real order, or <code>null</code>. */
  private static Integer integerOrder(Complex v) {
    if (v == null || v.getImaginary() != 0.0 || !Double.isFinite(v.getReal())) {
      return null;
    }
    double order = v.getReal();
    if (order != Math.rint(order) || Math.abs(order) > MAX_INTEGER_ORDER) {
      return null;
    }
    return (int) order;
  }

  /** <code>Y_v(z)</code>, or null where the value is not trusted. */
  public static Complex besselY(Complex v, Complex z) {
    Integer n = integerOrder(v);
    if (n != null) {
      return integerOrderSecondKind(n, z, false);
    }
    if (!isSupportedSecondKind(v, z)) {
      return null;
    }
    final Complex jPositive = ascendingSeries(v, z, true);
    final Complex jNegative = ascendingSeries(v.negate(), z, true);
    if (jPositive == null || jNegative == null) {
      return null;
    }
    final Complex vPi = v.multiply(Math.PI);
    final Complex numerator = jPositive.multiply(vPi.cos()).subtract(jNegative);
    return reflectionChecked(numerator.divide(vPi.sin()), jPositive, jNegative,
        v.getImaginary() == 0.0);
  }

  /** <code>K_v(z)</code>, or null where the value is not trusted. */
  public static Complex besselK(Complex v, Complex z) {
    Integer n = integerOrder(v);
    if (n != null) {
      return integerOrderSecondKind(n, z, true);
    }
    if (!isSupportedSecondKind(v, z)) {
      return null;
    }
    final Complex iPositive = ascendingSeries(v, z, false);
    final Complex iNegative = ascendingSeries(v.negate(), z, false);
    if (iPositive == null || iNegative == null) {
      return null;
    }
    final Complex vPi = v.multiply(Math.PI);
    final Complex numerator = iNegative.subtract(iPositive).multiply(Math.PI / 2.0);
    return reflectionChecked(numerator.divide(vPi.sin()), iPositive, iNegative,
        v.getImaginary() == 0.0);
  }

  /**
   * The ascending series <code>(z/2)^v sum (-1)^k (z/2)^(2k) / (k! Gamma(v+k+1))</code> for
   * <code>J</code>, and the same without the alternating sign for <code>I</code>.
   *
   * <p>
   * The leading <code>(z/2)^v</code> is a complex power, so it is taken as
   * <code>exp(v log(z/2))</code> on the principal branch - which is where <code>J</code> and
   * <code>I</code> have their cut for a non-integer order, so this places it correctly rather than
   * by accident.
   */
  private static Complex ascendingSeries(final Complex v, final Complex z,
      final boolean alternate) {
    final Complex half = z.divide(2.0);
    // an integer order by multiplications: exp(v*log(z/2)) has a rounding error in the imaginary
    // part of a real value, J_3(-2.0) would get 4.7*10^-17*I
    final Complex leading = v.getImaginary() == 0.0 && v.getReal() == Math.rint(v.getReal())
        && Math.abs(v.getReal()) <= MAX_ORDER ? integerPower(half, (int) v.getReal())
            : half.log().multiply(v).exp();
    if (!Double.isFinite(leading.getReal()) || !Double.isFinite(leading.getImaginary())) {
      return null;
    }
    final Complex quarter = half.multiply(half);
    final Complex step = alternate ? quarter.negate() : quarter;

    // term_k = (z/2)^(2k) / (k! Gamma(v+k+1)); start from 1/Gamma(v+1)
    final Complex gammaV1 = ComplexGamma.gamma(v.add(1.0));
    if (gammaV1 == null || (gammaV1.getReal() == 0.0 && gammaV1.getImaginary() == 0.0)) {
      return null;
    }
    Complex term = gammaV1.reciprocal();
    Complex sum = term;
    double largest = term.norm();
    int k;
    for (k = 1; k <= MAX_TERMS; k++) {
      // term_k = term_(k-1) * step / (k (v+k))
      term = term.multiply(step).divide(v.add(k).multiply(k));
      sum = sum.add(term);
      largest = Math.max(largest, term.norm());
      if (term.norm() < EPS * sum.norm()) {
        break;
      }
    }
    if (k > MAX_TERMS) {
      return null;
    }
    if (largest > 1.0e3 * Math.max(sum.norm(), 1.0e-300)) {
      return null; // the series cancelled away its significant digits
    }
    final Complex result = leading.multiply(sum);
    return Double.isFinite(result.getReal()) && Double.isFinite(result.getImaginary()) ? result
        : null;
  }

  /**
   * Withdraw a reflected value that cancelled. Near an integer order the two series above approach
   * one another and their difference is what survives, so the loss has to be measured on the same
   * scale the guard inside the series uses.
   */
  private static Complex reflectionChecked(final Complex result, final Complex first,
      final Complex second, boolean realOrder) {
    if (!Double.isFinite(result.getReal()) || !Double.isFinite(result.getImaginary())) {
      return null;
    }
    final double largest = Math.max(first.norm(), second.norm());
    // a real order has the accurate Apfloat fall-back of the machine functions: 2*10^-15 instead of
    // 3.5*10^-14 for K(0.7, 2.0-3.0*I)
    final double bound = realOrder ? REAL_ORDER_MAX_CANCELLATION : REFLECTION_MAX_CANCELLATION;
    return largest > bound * Math.max(result.norm(), 1.0e-300) ? null : result;
  }

  /** {@link #REFLECTION_MAX_CANCELLATION} for a real order. */
  private static final double REAL_ORDER_MAX_CANCELLATION = 4.0;
}
