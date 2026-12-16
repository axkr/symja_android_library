package org.matheclipse.external.apfloat;

import java.math.BigInteger;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Values and roots of polynomials in arbitrary precision.
 */
public final class ApfloatPolynomials {

  private ApfloatPolynomials() {}

  /**
   * The root of the polynomial <code>c[0]*x^e[0] + c[1]*x^e[1] + ...</code> between <code>a</code>
   * and <code>b</code>.
   *
   * @param signA the sign of the polynomial at <code>a</code>, the one at <code>b</code> is the
   *        opposite
   * @param precision the working precision
   * @param guardDigits the digits of the working precision which the root doesn't need
   */
  public static Apfloat bisect(long[] e, BigInteger[] c, Apfloat a, Apfloat b, int signA,
      long precision, long guardDigits) {
    Apfloat two = new Apfloat(2, precision);
    Apfloat tolerance = ApfloatMath.pow(new Apfloat(10, precision), -(precision - guardDigits));
    for (int i = 0; i < 4 * precision; i++) {
      Apfloat mid = a.add(b).divide(two);
      if (b.subtract(a).compareTo(tolerance.multiply(ApfloatMath.abs(mid))) <= 0) {
        return mid;
      }
      int s = sign(e, c, mid, false, precision);
      if (s == 0) {
        return mid;
      }
      if (s == signA) {
        a = mid;
      } else {
        b = mid;
      }
    }
    return a.add(b).divide(two);
  }

  /** <code>1 + max|c_i/c_m|</code>, above every root. */
  public static Apfloat cauchyBound(BigInteger[] c, long precision) {
    Apfloat lead = new Apfloat(c[c.length - 1].abs(), precision);
    Apfloat max = Apfloat.ZERO;
    for (int i = 0; i < c.length - 1; i++) {
      Apfloat q = new Apfloat(c[i].abs(), precision).divide(lead);
      if (q.compareTo(max) > 0) {
        max = q;
      }
    }
    return max.add(new Apfloat(1, precision));
  }

  /**
   * The sign of the polynomial at <code>x &gt; 0</code>, or <code>2</code> at a critical point
   * where it vanishes within the working precision.
   */
  public static int sign(long[] e, BigInteger[] c, Apfloat x, boolean critical,
      long precision) {
    Apfloat sum = Apfloat.ZERO;
    Apfloat scale = Apfloat.ZERO;
    for (int i = 0; i < e.length; i++) {
      Apfloat term = new Apfloat(c[i], precision).multiply(ApfloatMath.pow(x, e[i]));
      sum = sum.add(term);
      scale = scale.add(ApfloatMath.abs(term));
    }
    if (critical && ApfloatMath.abs(sum)
        .compareTo(scale.multiply(ApfloatMath.pow(new Apfloat(10, precision), -(precision - 15))))
        <= 0) {
      return 2;
    }
    return sum.signum();
  }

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
