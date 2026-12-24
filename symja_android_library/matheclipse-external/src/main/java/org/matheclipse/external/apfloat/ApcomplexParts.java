package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;

/** Products and quotients of complex numbers by parts, without a rounding error for a zero part. */
public final class ApcomplexParts {

  private ApcomplexParts() {}

  /** The product <code>value*that</code> with the digits of <code>h</code>. */
  public static Apcomplex product(final Apcomplex value, final Apcomplex that,
      final FixedPrecisionApfloatHelper h) {
    final Apfloat a = value.real();
    final Apfloat b = value.imag();
    final Apfloat c = that.real();
    final Apfloat d = that.imag();
    if (d.signum() == 0) {
      return new Apcomplex(h.multiply(a, c), h.multiply(b, c));
    }
    if (b.signum() == 0) {
      return new Apcomplex(h.multiply(a, c), h.multiply(a, d));
    }
    return new Apcomplex(h.subtract(h.multiply(a, c), h.multiply(b, d)),
        h.add(h.multiply(a, d), h.multiply(b, c)));
  }

  /** The quotient <code>value/that</code> with the digits of <code>h</code>. */
  public static Apcomplex quotient(final Apcomplex value, final Apcomplex that,
      final FixedPrecisionApfloatHelper h) {
    final Apfloat a = value.real();
    final Apfloat b = value.imag();
    final Apfloat c = that.real();
    final Apfloat d = that.imag();
    if (d.signum() == 0) {
      return new Apcomplex(h.divide(a, c), h.divide(b, c));
    }
    if (c.signum() == 0) {
      // (a+b*I)/(d*I) = b/d - a/d*I
      return new Apcomplex(h.divide(b, d), h.divide(a, d).negate());
    }
    final Apfloat norm = h.add(h.multiply(c, c), h.multiply(d, d));
    return new Apcomplex(h.divide(h.add(h.multiply(a, c), h.multiply(b, d)), norm),
        h.divide(h.subtract(h.multiply(b, c), h.multiply(a, d)), norm));
  }
}
