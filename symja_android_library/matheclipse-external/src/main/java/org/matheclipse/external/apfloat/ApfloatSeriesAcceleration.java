package org.matheclipse.external.apfloat;

import java.math.BigInteger;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Convergence acceleration of series of arbitrary precision terms.
 */
public final class ApfloatSeriesAcceleration {

  private ApfloatSeriesAcceleration() {}

  /** <code>angle</code> minus the multiple of <code>2*Pi</code> which leaves (-Pi, Pi]. */
  public static Apfloat reduceAngle(Apfloat angle, long precision) {
    Apfloat pi = ApfloatMath.pi(precision);
    Apfloat full = pi.multiply(new Apfloat(2));
    Apfloat turns = new Apfloat(ApfloatMath.floor(angle.divide(full)).toBigInteger());
    Apfloat rest = angle.subtract(full.multiply(turns));
    // Pi itself, up to its last digits, belongs to the upper end
    return rest.compareTo(pi) > 0 && !isRoundingError(rest.subtract(pi)) ? rest.subtract(full)
        : rest;
  }

  /** Is an angle calculated with more than 30 digits <code>0</code> up to its rounding error. */
  public static boolean isRoundingError(Apfloat x) {
    return x.signum() == 0 || x.scale() < -25L;
  }

  /** {@link #levinU(Apcomplex[], int, double, FixedPrecisionApcomplexHelper, long)} of real terms. */
  public static Apfloat levinU(Apfloat[] terms, int k, double beta,
      FixedPrecisionApfloatHelper h) {
    Apcomplex value = levinU(terms, k, beta, h, h.precision());
    return value == null ? null : value.real();
  }

  /**
   * The Levin u-transform of order <code>k</code> of the partial sums of <code>terms</code>; the
   * remainder estimate of the term with index <code>j</code> is <code>(start + j) a(j)</code>, with
   * the index <code>start</code> of the first term.
   *
   * @return <code>null</code> if the transform has no value
   */
  public static Apcomplex levinU(Apcomplex[] terms, int k, double start,
      FixedPrecisionApcomplexHelper h, long precision) {
    Apcomplex partial = Apcomplex.ZERO;
    Apcomplex numerator = Apcomplex.ZERO;
    Apcomplex denominator = Apcomplex.ZERO;
    Apfloat binomial = new Apfloat(1, precision);
    final Apfloat first = new Apfloat(start, precision);
    final Apfloat last = h.add(first, new Apfloat(k, precision)).real();
    for (int j = 0; j <= k; j++) {
      partial = h.add(partial, terms[j]);
      Apfloat beta = h.add(first, new Apfloat(j, precision)).real();
      // (-1)^j C(k, j) ((start + j)/(start + k))^(k - 1) / ((start + j) a_j)
      Apcomplex weight = h.divide(
          h.multiply(binomial, h.pow(h.divide(beta, last), (long) k - 1L)),
          h.multiply(beta, terms[j]));
      if ((j & 1) == 1) {
        weight = h.negate(weight);
      }
      numerator = h.add(numerator, h.multiply(weight, partial));
      denominator = h.add(denominator, weight);
      binomial = h.divide(h.multiply(binomial, new Apfloat(k - j, precision)),
          new Apfloat(j + 1, precision)).real();
    }
    if (denominator.real().signum() == 0 && denominator.imag().signum() == 0) {
      return null;
    }
    return h.divide(numerator, denominator);
  }

  /**
   * <code>0</code> if the real terms of the probe alternate in sign, <code>1</code> if they all
   * have the same sign, <code>-1</code> otherwise. A zero term is neither.
   */
  public static int signPattern(Apcomplex[] probe) {
    boolean alternating = true;
    boolean same = true;
    for (int i = 1; i < probe.length; i++) {
      int a = probe[i - 1].real().signum();
      int b = probe[i].real().signum();
      if (a == 0 || b == 0) {
        return -1;
      }
      alternating &= a == -b;
      same &= a == b;
    }
    return alternating ? 0 : same ? 1 : -1;
  }

  /**
   * The Levin u transformation <code>L(k, 0)</code> of the partial sums
   * <code>s[0], ..., s[k]</code>, with the remainder estimates <code>(m+1)*(s[m]-s[m-1])</code>.
   *
   * @return <code>null</code> if a term is <code>0</code>
   */
  public static Apcomplex levinUOfPartialSums(Apcomplex[] s, int k, long precision) {
    Apcomplex numerator = Apcomplex.ZERO;
    Apcomplex denominator = Apcomplex.ZERO;
    BigInteger binomial = BigInteger.ONE;
    final Apfloat last = new Apfloat(k + 1, precision);
    for (int j = 0; j <= k; j++) {
      Apcomplex term = j == 0 ? s[0] : s[j].subtract(s[j - 1]);
      if (term.real().signum() == 0 && term.imag().signum() == 0) {
        return null;
      }
      Apcomplex omega = term.multiply(new Apfloat(j + 1));
      Apfloat factor = new Apfloat(binomial)
          .multiply(ApfloatMath.pow(new Apfloat(j + 1, precision).divide(last), k - 1));
      Apcomplex weight = new Apcomplex(factor).divide(omega);
      if ((j & 1) != 0) {
        weight = weight.negate();
      }
      numerator = numerator.add(weight.multiply(s[j]));
      denominator = denominator.add(weight);
      // exact: Binomial(k, j)*(k-j) is divisible by j+1
      binomial = binomial.multiply(BigInteger.valueOf(k - j)).divide(BigInteger.valueOf(j + 1));
    }
    return numerator.divide(denominator);
  }

  /**
   * The Cohen-Rodriguez Villegas-Zagier acceleration with the first <code>n</code> terms of
   * <code>Sum((-1)^k*a[k], {k, 0, Infinity})</code>. The error is about <code>5.8^(-n)</code>.
   */
  public static Apfloat alternatingSum(Apfloat[] a, int n, FixedPrecisionApfloatHelper h) {
    final long precision = h.precision();
    Apfloat d = h.pow(h.add(new Apfloat(3, precision), h.sqrt(new Apfloat(8, precision))), n);
    d = h.divide(h.add(d, h.divide(Apfloat.ONE, d)), new Apfloat(2, precision));
    Apfloat b = new Apfloat(-1, precision);
    Apfloat c = h.negate(d);
    Apfloat s = Apfloat.ZERO;
    for (int k = 0; k < n; k++) {
      c = h.subtract(b, c);
      s = h.add(s, h.multiply(c, a[k]));
      // b = 2 (k + n) (k - n) b / ((2 k + 1) (k + 1))
      b = h.divide(h.multiply(b, new Apfloat(2L * (k + n) * (k - n), precision)),
          new Apfloat((2L * k + 1L) * (k + 1L), precision));
    }
    return h.divide(s, d);
  }
}
