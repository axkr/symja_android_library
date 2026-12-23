package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The derivatives of the Bessel functions with respect to their order, by the power series
 * <code>d/dnu ((z/2)^nu Sum(s^k (z^2/4)^k/(k! Gamma(k+nu+1)))) = Log(z/2) f - (z/2)^nu Sum(s^k (z^2/4)^k PolyGamma(k+nu+1)/(k! Gamma(k+nu+1)))</code>,
 * <code>s = -1</code> for <code>J</code> and <code>1</code> for <code>I</code>.
 *
 * <p>
 * The arithmetic has the digits of the helper: the terms grow like <code>Exp(|z|)</code> before
 * they decrease, the caller adds guard digits for that. The <code>checkpoint</code> is called in
 * the long loops; it may throw to stop the computation, for a time limit.
 */
public final class ApcomplexBesselOrderMath {

  /** The largest number of terms of a series. */
  private static final int MAX_TERMS = 100_000;

  private ApcomplexBesselOrderMath() {}

  /**
   * <code>dJ_nu(z)/dnu</code> (<code>bessel</code>) or <code>dI_nu(z)/dnu</code>.
   *
   * @return <code>null</code> at a negative integer order, where the terms have poles, or if the
   *         series doesn't converge
   */
  public static Apcomplex firstKind(Apcomplex nu, Apcomplex z, boolean bessel,
      FixedPrecisionApfloatHelper h, Runnable checkpoint) {
    Apcomplex[] values = series(nu, z, bessel, h, checkpoint);
    return values == null ? null : values[1];
  }

  /**
   * The function <code>{J_nu(z), dJ_nu(z)/dnu}</code> (<code>bessel</code>) or
   * <code>{I_nu(z), dI_nu(z)/dnu}</code>.
   *
   * @return <code>null</code> at a negative integer order, where the terms have poles
   */
  private static Apcomplex[] series(Apcomplex nu, Apcomplex z, boolean bessel,
      FixedPrecisionApfloatHelper h, Runnable checkpoint) {
    Apfloat re = nu.real();
    if (nu.imag().signum() == 0 && re.signum() < 0 && re.isInteger()) {
      return null;
    }
    Apfloat one = new Apfloat(1, h.precision());
    Apcomplex half = h.divide(z, new Apfloat(2, h.precision()));
    Apcomplex quarter = h.multiply(half, half);
    if (bessel) {
      quarter = h.negate(quarter);
    }
    // t_k = s^k (z^2/4)^k/(k! Gamma(k+nu+1)), psi_k = PolyGamma(k+nu+1)
    Apcomplex shifted = h.add(nu, one);
    Apcomplex t = h.divide(one, h.gamma(shifted));
    Apcomplex psi = h.digamma(shifted);
    Apcomplex sum = t;
    Apcomplex weighted = h.multiply(t, psi);
    for (int k = 1; k < MAX_TERMS; k++) {
      if ((k & 255) == 0) {
        checkpoint.run();
      }
      Apcomplex index = h.add(nu, new Apfloat(k, h.precision()));
      t = h.divide(h.multiply(t, quarter), h.multiply(new Apfloat(k, h.precision()), index));
      psi = h.add(psi, h.divide(one, index));
      Apcomplex term = h.multiply(t, psi);
      sum = h.add(sum, t);
      weighted = h.add(weighted, term);
      if (k > 2.0 * ApcomplexMath.abs(half).doubleValue() && ApfloatAccuracy.negligible(t, sum, h)
          && ApfloatAccuracy.negligible(term, weighted, h)) {
        Apcomplex power = h.pow(half, nu);
        Apcomplex value = h.multiply(power, sum);
        Apcomplex derivative =
            h.subtract(h.multiply(h.log(half), value), h.multiply(power, weighted));
        return new Apcomplex[] {value, derivative};
      }
    }
    return null;
  }

  /**
   * The order derivative of
   * <code>Y_nu = (J_nu Cos(nu Pi) - J_-nu)/Sin(nu Pi)</code> (<code>bessel</code>) or of
   * <code>K_nu = Pi/2 (I_-nu - I_nu)/Sin(nu Pi)</code>.
   *
   * @return <code>null</code> at an integer order
   */
  public static Apcomplex secondKind(Apcomplex nu, Apcomplex z, boolean bessel,
      FixedPrecisionApfloatHelper h, Runnable checkpoint) {
    if (nu.imag().signum() == 0 && nu.real().isInteger()) {
      return null;
    }
    Apfloat pi = h.pi();
    Apcomplex angle = h.multiply(nu, pi);
    Apcomplex c = h.cos(angle);
    Apcomplex s = h.sin(angle);
    Apcomplex[] plus = series(nu, z, bessel, h, checkpoint);
    Apcomplex[] minus = series(h.negate(nu), z, bessel, h, checkpoint);
    if (plus == null || minus == null) {
      return null;
    }
    Apcomplex numerator;
    Apcomplex dNumerator;
    if (bessel) {
      // N = J_nu c - J_-nu, dN = J'_nu c - Pi s J_nu + J'(-nu)
      numerator = h.subtract(h.multiply(plus[0], c), minus[0]);
      dNumerator = h.add(h.subtract(h.multiply(plus[1], c), h.multiply(pi, h.multiply(s, plus[0]))),
          minus[1]);
    } else {
      // M = Pi/2 (I_-nu - I_nu), dM = Pi/2 (-I'(-nu) - I'_nu)
      Apfloat halfPi = h.divide(pi, new Apfloat(2, h.precision()));
      numerator = h.multiply(halfPi, h.subtract(minus[0], plus[0]));
      dNumerator = h.multiply(halfPi, h.negate(h.add(minus[1], plus[1])));
    }
    // (dN s - N Pi c)/s^2
    return h.divide(h.subtract(h.multiply(dNumerator, s), h.multiply(numerator, h.multiply(pi, c))),
        h.multiply(s, s));
  }
}
