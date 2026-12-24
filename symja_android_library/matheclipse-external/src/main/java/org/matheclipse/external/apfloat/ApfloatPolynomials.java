package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Values and roots of polynomials in arbitrary precision.
 */
public final class ApfloatPolynomials {

  private ApfloatPolynomials() {}

  /**
   * Test if <code>roots[i]</code> is a real root of a polynomial with real coefficients: its
   * imaginary part is tiny, and no other root is close to its conjugate - the roots which aren't
   * real come in conjugate pairs, while a real root has only the noise of the working precision.
   */
  public static boolean isRealRoot(Apcomplex[] roots, int i, FixedPrecisionApfloatHelper h) {
    final double im = Math.abs(roots[i].imag().doubleValue());
    if (im == 0.0) {
      return true;
    }
    if (!(im <= 1.0e-20 * Math.max(1.0, h.abs(roots[i]).doubleValue()))) {
      return false;
    }
    final Apcomplex conjugate = roots[i].conj();
    for (int j = 0; j < roots.length; j++) {
      if (j != i && h.abs(h.subtract(roots[j], conjugate)).doubleValue() < im) {
        return false;
      }
    }
    return true;
  }

  /**
   * The value and the derivative of the polynomial <code>a[0] + a[1]*z + ... + a[n]*z^n</code> at
   * <code>z</code> by Horner's scheme.
   */
  public static Apcomplex[] valueWithDerivative(Apcomplex[] a, Apcomplex z,
      FixedPrecisionApfloatHelper h) {
    Apcomplex value = a[a.length - 1];
    Apcomplex derivative = Apcomplex.ZERO;
    for (int k = a.length - 2; k >= 0; k--) {
      derivative = h.add(h.multiply(derivative, z), value);
      value = h.add(h.multiply(value, z), a[k]);
    }
    return new Apcomplex[] {value, derivative};
  }
}
