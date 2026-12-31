package org.matheclipse.external.apfloat;

import java.util.ArrayList;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;

/**
 * The poles and zeros of the elliptic lowpass filter of the order <code>n</code>, whose passband
 * ends at the frequency <code>1</code>.
 *
 * <p>
 * The parameter <code>m</code> of the Jacobi elliptic functions is so near to <code>1</code> for a
 * high order that <code>1 - m</code> has no correct digit left. The nome <code>q</code> has no such
 * limit, so that the functions are computed as quotients of the products of the theta functions
 * <code>P1(z) = Product((1-q^(2k))^2 + 4*q^(2k)*Sin(z)^2)</code> with <code>Cos</code> in
 * <code>P2</code> and the odd powers <code>q^(2k-1)</code> in <code>P3</code> (<code>Cos</code>) and
 * <code>P4</code> (<code>Sin</code>).
 */
public final class ApfloatEllipticFilterMath {

  private final int n;
  private final int precision;
  private final Apfloat one;
  private final Apfloat four;
  /** the powers <code>q^k</code>, <code>k = 1, 2, ..</code>, and <code>(1-q^k)^2</code> */
  private final List<Apfloat> powers = new ArrayList<Apfloat>();
  private final List<Apfloat> squares = new ArrayList<Apfloat>();
  private final Apfloat p2;
  private final Apfloat p3;
  private final Apfloat p4;
  /** <code>1/m</code> */
  private final Apfloat inverseM;
  /** the elliptic functions of the complementary parameter which the real parts depend on */
  private final Apfloat snV;
  private final Apfloat cnV;
  private final Apfloat dnV;

  /**
   * @param n the order, at least <code>2</code>
   * @param passRatio <code>1/H^2 - 1</code> at the end of the passband
   * @param stopRatio <code>1/H^2 - 1</code> of the ripples in the stopband, larger than
   *        <code>passRatio</code>
   * @param precision the working precision
   */
  public ApfloatEllipticFilterMath(int n, Apfloat passRatio, Apfloat stopRatio, int precision)
      throws ArithmeticException, ApfloatRuntimeException {
    this.n = n;
    this.precision = precision;
    this.one = new Apfloat(1, precision);
    this.four = new Apfloat(4, precision);
    final Apfloat pass = ApfloatHelperShim.ensurePrecision(passRatio, precision);
    final Apfloat stop = ApfloatHelperShim.ensurePrecision(stopRatio, precision);
    if (pass.signum() <= 0 || stop.compareTo(pass) <= 0) {
      throw new ArithmeticException("Ripples of the elliptic filter");
    }
    final Apfloat m1 = pass.divide(stop);
    // Pi/(2*K(m1)) and Pi/(2*K(1-m1))
    final Apfloat mean = ApfloatMath.agm(one, ApfloatMath.sqrt(stop.subtract(pass).divide(stop)));
    final Apfloat complementaryMean = ApfloatMath.agm(one, ApfloatMath.sqrt(m1));
    final Apfloat order = new Apfloat(n, precision);
    // the degree equation n*K(1-m)/K(m) == K(1-m1)/K(m1)
    final Apfloat logQ =
        ApfloatMath.pi(precision).multiply(mean).divide(order.multiply(complementaryMean)).negate();
    final Apfloat q = ApfloatMath.exp(logQ);
    Apfloat power = q;
    while (power.scale() > -precision) {
      final Apfloat difference = one.subtract(power);
      powers.add(power);
      squares.add(difference.multiply(difference));
      power = power.multiply(q);
    }
    this.p2 = product(2, one);
    this.p3 = product(1, one);
    this.p4 = product(1, Apfloat.ZERO);
    final Apfloat ratio = p3.divide(p2);
    final Apfloat ratioSquared = ratio.multiply(ratio);
    this.inverseM = ratioSquared.multiply(ratioSquared)
        .divide(new Apfloat(16, precision).multiply(q));

    // EllipticF(ArcTan(1/Sqrt(pass)), 1-m1) as a symmetric integral
    final Apfloat integral =
        ApfloatEllipticMath.carlsonRF(pass, pass.add(m1), one.add(pass));
    final Apfloat exponential = ApfloatMath.exp(integral.multiply(mean).divide(order));
    final Apfloat inverse = one.divide(exponential);
    final Apfloat two = new Apfloat(2, precision);
    final Apfloat sinh = exponential.subtract(inverse).divide(two);
    final Apfloat cosh = exponential.add(inverse).divide(two);
    final Apfloat sinhSquared = sinh.multiply(sinh);
    final Apfloat coshSquared = cosh.multiply(cosh);
    // the theta functions of an imaginary argument
    final Apfloat denominator = cosh.multiply(product(2, coshSquared));
    this.snV = p3.multiply(sinh).multiply(product(2, sinhSquared.negate()))
        .divide(p4.multiply(denominator));
    this.cnV = p2.multiply(product(1, sinhSquared.negate())).divide(p4.multiply(denominator));
    this.dnV = p2.multiply(product(1, coshSquared)).divide(p3.multiply(denominator));
  }

  /**
   * <code>Product((1-q^k)^2 + 4*q^k*square, {k, first, Infinity, 2})</code>
   */
  private Apfloat product(int first, Apfloat square) {
    final Apfloat factor = four.multiply(square);
    Apfloat result = one;
    for (int k = first; k <= powers.size(); k += 2) {
      result = result.multiply(squares.get(k - 1).add(powers.get(k - 1).multiply(factor)));
    }
    return result;
  }

  /**
   * One pair of poles <code>-(re +- I*im)</code> and the zeros <code>+-I*Sqrt(z)</code>.
   *
   * @param j an integer from <code>0</code> to <code>n-1</code> with the parity of
   *        <code>n-1</code>
   * @return <code>{re, im, z}</code>; for <code>j = 0</code> only <code>{re}</code>, the single real
   *         pole
   */
  public Apfloat[] pair(int j) throws ApfloatRuntimeException {
    if (j == 0) {
      return new Apfloat[] {snV.divide(cnV)};
    }
    final Apfloat angle = ApfloatMath.pi(precision).multiply(new Apfloat(j, precision))
        .divide(new Apfloat(2L * n, precision));
    final Apfloat sin = ApfloatMath.sin(angle);
    final Apfloat cos = ApfloatMath.cos(angle);
    final Apfloat sinSquared = sin.multiply(sin);
    final Apfloat cosSquared = cos.multiply(cos);
    final Apfloat theta4 = product(1, sinSquared);
    final Apfloat sn =
        p3.multiply(sin).multiply(product(2, sinSquared)).divide(p2.multiply(theta4));
    final Apfloat cn =
        p4.multiply(cos).multiply(product(2, cosSquared)).divide(p2.multiply(theta4));
    final Apfloat dn = p4.multiply(product(1, cosSquared)).divide(p3.multiply(theta4));
    final Apfloat mSnSquared = sn.multiply(sn).divide(inverseM);
    // 1 - dn^2*snV^2 without a difference
    final Apfloat denominator =
        cnV.multiply(cnV).add(mSnSquared.multiply(snV).multiply(snV));
    return new Apfloat[] {
        cn.multiply(dn).multiply(snV).multiply(cnV).divide(denominator),
        sn.multiply(dnV).divide(denominator), one.divide(mSnSquared)};
  }
}
