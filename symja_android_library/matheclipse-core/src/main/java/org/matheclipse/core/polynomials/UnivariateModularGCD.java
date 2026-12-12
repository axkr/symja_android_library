package org.matheclipse.core.polynomials;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.arith.BigRational;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.PolyUtil;

/**
 * The greatest common divisor of two polynomials in one variable with integer coefficients, by the
 * modular algorithm: the Euclidean algorithm on dense arrays modulo primes below
 * <code>2^31</code>, the Chinese remainder theorem, and a trial division over the integers which
 * proves the result.
 *
 * <p>
 * A prime which doesn't divide both leading coefficients gives a degree at least that of the GCD, so
 * a constant GCD modulo one prime proves that the polynomials are coprime, and a smaller degree
 * discards the primes before it.
 *
 * <p>
 * A polynomial is an array of coefficients, the constant term first and the last one not zero.
 */
public final class UnivariateModularGCD {

  /** More primes than this are not tried. */
  private static final int MAX_PRIMES = 200000;

  /**
   * Polynomials of a larger degree are not held in dense arrays: they are first reduced by sparse
   * remainders over the rationals.
   */
  public static final long DENSE_DEGREE_LIMIT = 1L << 20;

  /**
   * A divisor of at most this degree reduces a sparse polynomial term by term, with the powers
   * <code>x^(2^k)</code> modulo the divisor.
   */
  private static final long POWER_REDUCTION_DEGREE = 1L << 8;

  /** Coprimality modulo a prime is tested for a divisor of at most this degree. */
  private static final int MODULAR_POWER_DEGREE = 1 << 10;

  /** The number of primes coprimality is tested with. */
  private static final int COPRIMALITY_PRIMES = 3;

  /** A sparse long division takes at most this many steps. */
  private static final int MAX_DIVISION_STEPS = 1 << 12;

  /** A sparse remainder or quotient has at most this many terms. */
  private static final int MAX_SPARSE_TERMS = 1 << 16;

  /** The coefficients of a sparse remainder have at most this many bits. */
  private static final int MAX_COEFFICIENT_BITS = 1 << 16;

  private UnivariateModularGCD() {}

  /**
   * @param a a polynomial without a common factor of its coefficients
   * @param b a polynomial without a common factor of its coefficients
   * @return the GCD with a positive leading coefficient, or <code>null</code> if none was found
   *         with {@link #MAX_PRIMES} primes
   */
  public static BigInteger[] gcd(BigInteger[] a, BigInteger[] b, EvalEngine engine) {
    if (a.length == 1 || b.length == 1) {
      return new BigInteger[] {BigInteger.ONE};
    }
    final BigInteger leading = a[a.length - 1].gcd(b[b.length - 1]);
    int degree = Math.min(a.length, b.length);
    BigInteger[] lifted = null;
    BigInteger modulus = BigInteger.ONE;
    long p = (1L << 31) + 1L;
    for (int i = 0; i < MAX_PRIMES; i++) {
      engine.checkTimeLimit();
      p = previousPrime(p);
      BigInteger prime = BigInteger.valueOf(p);
      long scale = leading.mod(prime).longValue();
      if (scale == 0L) {
        continue;
      }
      long[] image = gcdModulo(reduce(a, prime), reduce(b, prime), p, engine);
      int imageDegree = image.length - 1;
      if (imageDegree == 0) {
        return new BigInteger[] {BigInteger.ONE};
      }
      if (imageDegree > degree) {
        continue;
      }
      if (imageDegree < degree) {
        degree = imageDegree;
        lifted = null;
      }
      if (lifted == null) {
        lifted = new BigInteger[image.length];
        Arrays.fill(lifted, BigInteger.ZERO);
        modulus = BigInteger.ONE;
      }
      boolean changed = false;
      BigInteger inverse = BigInteger.valueOf(inverse(modulus.mod(prime).longValue(), p));
      BigInteger half = modulus.multiply(prime).shiftRight(1);
      BigInteger nextModulus = modulus.multiply(prime);
      for (int k = 0; k < image.length; k++) {
        long value = image[k] * scale % p;
        BigInteger step = BigInteger.valueOf(value).subtract(lifted[k]).multiply(inverse).mod(prime);
        if (step.signum() != 0) {
          changed = true;
          BigInteger next = lifted[k].add(modulus.multiply(step));
          lifted[k] = next.compareTo(half) > 0 ? next.subtract(nextModulus) : next;
        }
      }
      modulus = nextModulus;
      if (!changed) {
        BigInteger[] candidate = primitive(lifted);
        if (divides(candidate, a, engine) && divides(candidate, b, engine)) {
          return candidate;
        }
      }
    }
    return null;
  }

  /**
   * The monic GCD modulo the prime <code>p</code> below <code>2^31</code>.
   *
   * @param a a polynomial, each coefficient in <code>[0, p)</code>
   * @param b a polynomial, each coefficient in <code>[0, p)</code>
   * @return the coefficients, the constant term first
   */
  public static long[] gcdModulo(long[] a, long[] b, long p, EvalEngine engine) {
    long[] u = a;
    int du = degree(u, u.length - 1);
    long[] v = b;
    int dv = degree(v, v.length - 1);
    if (du < dv) {
      long[] t = u;
      u = v;
      v = t;
      int d = du;
      du = dv;
      dv = d;
    }
    u = u.clone();
    v = v.clone();
    while (dv >= 0) {
      engine.checkTimeLimit();
      long inverse = inverse(v[dv], p);
      for (int i = du; i >= dv; i--) {
        long c = u[i];
        if (c == 0L) {
          continue;
        }
        long factor = p - c * inverse % p;
        int shift = i - dv;
        for (int j = 0; j <= dv; j++) {
          u[j + shift] = (u[j + shift] + factor * v[j]) % p;
        }
      }
      long[] t = u;
      u = v;
      v = t;
      du = dv;
      dv = degree(v, dv - 1);
    }
    if (du < 0) {
      return new long[] {0L};
    }
    long inverse = inverse(u[du], p);
    long[] monic = new long[du + 1];
    for (int i = 0; i <= du; i++) {
      monic[i] = u[i] * inverse % p;
    }
    return monic;
  }

  /** The largest index up to <code>from</code> of a coefficient which isn't 0, or -1. */
  private static int degree(long[] polynomial, int from) {
    int degree = from;
    while (degree >= 0 && polynomial[degree] == 0L) {
      degree--;
    }
    return degree;
  }

  private static long[] reduce(BigInteger[] polynomial, BigInteger prime) {
    long[] result = new long[polynomial.length];
    for (int i = 0; i < result.length; i++) {
      result[i] = polynomial[i].mod(prime).longValue();
    }
    return result;
  }

  /** The polynomial without the common factor of its coefficients, its leading one positive. */
  private static BigInteger[] primitive(BigInteger[] polynomial) {
    BigInteger content = BigInteger.ZERO;
    for (BigInteger coefficient : polynomial) {
      content = content.gcd(coefficient);
      if (content.equals(BigInteger.ONE)) {
        break;
      }
    }
    if (polynomial[polynomial.length - 1].signum() < 0) {
      content = content.negate();
    }
    BigInteger[] result = new BigInteger[polynomial.length];
    for (int i = 0; i < result.length; i++) {
      result[i] = polynomial[i].divide(content);
    }
    return result;
  }

  private static boolean divides(BigInteger[] divisor, BigInteger[] polynomial,
      EvalEngine engine) {
    return quotient(polynomial, divisor, engine) != null;
  }

  /**
   * The exact quotient over the integers.
   *
   * @return <code>null</code> if <code>divisor</code> doesn't divide <code>polynomial</code>
   */
  private static BigInteger[] quotient(BigInteger[] polynomial, BigInteger[] divisor,
      EvalEngine engine) {
    if (divisor.length > polynomial.length) {
      return null;
    }
    BigInteger[] rest = polynomial.clone();
    BigInteger leading = divisor[divisor.length - 1];
    int degree = divisor.length - 1;
    BigInteger[] result = new BigInteger[polynomial.length - degree];
    Arrays.fill(result, BigInteger.ZERO);
    for (int i = rest.length - 1; i >= degree; i--) {
      engine.checkTimeLimit();
      if (rest[i].signum() == 0) {
        continue;
      }
      BigInteger[] quotientRemainder = rest[i].divideAndRemainder(leading);
      if (quotientRemainder[1].signum() != 0) {
        return null;
      }
      int shift = i - degree;
      result[shift] = quotientRemainder[0];
      for (int j = 0; j <= degree; j++) {
        if (divisor[j].signum() != 0) {
          rest[j + shift] = rest[j + shift].subtract(quotientRemainder[0].multiply(divisor[j]));
        }
      }
    }
    for (int i = 0; i < degree; i++) {
      if (rest[i].signum() != 0) {
        return null;
      }
    }
    return result;
  }

  private static BigInteger[] product(BigInteger[] a, BigInteger[] b, EvalEngine engine) {
    BigInteger[] result = new BigInteger[a.length + b.length - 1];
    Arrays.fill(result, BigInteger.ZERO);
    for (int i = 0; i < a.length; i++) {
      engine.checkTimeLimit();
      if (a[i].signum() == 0) {
        continue;
      }
      for (int j = 0; j < b.length; j++) {
        if (b[j].signum() != 0) {
          result[i + j] = result[i + j].add(a[i].multiply(b[j]));
        }
      }
    }
    return result;
  }

  private static BigInteger[] dense(GenPolynomial<edu.jas.arith.BigInteger> polynomial) {
    BigInteger[] result = new BigInteger[(int) polynomial.degree(0) + 1];
    Arrays.fill(result, BigInteger.ZERO);
    for (Monomial<edu.jas.arith.BigInteger> term : polynomial) {
      result[(int) term.exponent().getVal(0)] = term.coefficient().getVal();
    }
    return result;
  }

  private static GenPolynomial<edu.jas.arith.BigInteger> sparse(BigInteger[] polynomial,
      GenPolynomialRing<edu.jas.arith.BigInteger> ring) {
    GenPolynomial<edu.jas.arith.BigInteger> result = ring.getZERO().copy();
    for (int i = 0; i < polynomial.length; i++) {
      if (polynomial[i].signum() != 0) {
        result.doPutToMap(ExpVector.create(1, 0, i), new edu.jas.arith.BigInteger(polynomial[i]));
      }
    }
    return result;
  }

  private static boolean isUnivariate(GenPolynomial<edu.jas.arith.BigInteger> a,
      GenPolynomial<edu.jas.arith.BigInteger> b) {
    return a.ring.nvar == 1 && !a.isZERO() && !b.isZERO();
  }

  /**
   * The GCD of two polynomials in one variable without a common factor of their coefficients.
   * Polynomials of a degree above {@link #DENSE_DEGREE_LIMIT}, like <code>x^3000000000-1</code>,
   * are first replaced by sparse remainders, <code>gcd(a, b) == gcd(b, a mod b)</code>. If the
   * exact remainders get too large, like <code>x^3000000000 mod (x+2)</code>, a constant GCD
   * modulo a prime still proves that the polynomials are coprime.
   *
   * @return <code>null</code> if they are no such polynomials, or no GCD was found
   * @throws ArithmeticException if the degrees are too large for the dense arrays and the sparse
   *         remainders don't reduce them
   */
  public static GenPolynomial<edu.jas.arith.BigInteger> gcd(
      GenPolynomial<edu.jas.arith.BigInteger> a, GenPolynomial<edu.jas.arith.BigInteger> b,
      EvalEngine engine) {
    if (!isUnivariate(a, b)) {
      return null;
    }
    if (a.degree(0) > DENSE_DEGREE_LIMIT || b.degree(0) > DENSE_DEGREE_LIMIT) {
      GenPolynomialRing<BigRational> rationalRing =
          new GenPolynomialRing<BigRational>(BigRational.ZERO, a.ring);
      GenPolynomial<BigRational> u = PolyUtil.fromIntegerCoefficients(rationalRing, a);
      GenPolynomial<BigRational> v = PolyUtil.fromIntegerCoefficients(rationalRing, b);
      try {
        while (true) {
          engine.checkTimeLimit();
          if (u.degree(0) < v.degree(0)) {
            GenPolynomial<BigRational> t = u;
            u = v;
            v = t;
          }
          if (v.isZERO()) {
            return primitive(u, a.ring);
          }
          if (u.degree(0) <= DENSE_DEGREE_LIMIT) {
            break;
          }
          u = remainder(u, v, engine);
        }
      } catch (ArithmeticException ae) {
        if (isCoprimeModuloPrime(a, b, engine)) {
          return a.ring.getONE();
        }
        throw ae;
      }
      a = primitive(u, a.ring);
      b = primitive(v, a.ring);
    }
    BigInteger[] gcd = gcd(dense(a), dense(b), engine);
    return gcd == null ? null : sparse(gcd, a.ring);
  }

  /**
   * The least common multiple of two polynomials in one variable: <code>a*(b/gcd)</code>.
   *
   * @param gcd the GCD of <code>a</code> and <code>b</code>
   * @throws ArithmeticException if the degrees are too large for the dense arrays and the sparse
   *         quotient <code>b/gcd</code> has too many terms
   */
  public static GenPolynomial<edu.jas.arith.BigInteger> lcm(
      GenPolynomial<edu.jas.arith.BigInteger> a, GenPolynomial<edu.jas.arith.BigInteger> b,
      GenPolynomial<edu.jas.arith.BigInteger> gcd, EvalEngine engine) {
    if (a.degree(0) > DENSE_DEGREE_LIMIT || b.degree(0) > DENSE_DEGREE_LIMIT) {
      GenPolynomialRing<BigRational> rationalRing =
          new GenPolynomialRing<BigRational>(BigRational.ZERO, a.ring);
      GenPolynomial<BigRational> cofactor =
          sparseQuotient(PolyUtil.fromIntegerCoefficients(rationalRing, b),
              PolyUtil.fromIntegerCoefficients(rationalRing, gcd), engine);
      return PolyUtil.integerFromRationalCoefficients(a.ring,
          PolyUtil.fromIntegerCoefficients(rationalRing, a).multiply(cofactor));
    }
    return sparse(product(dense(a), quotient(dense(b), dense(gcd), engine), engine), a.ring);
  }

  /**
   * The exact quotient of two polynomials in one variable by a sparse long division, for degrees
   * too large for dense arrays: <code>(x^3000000000-1)/(x^1000000000-1)</code> is
   * <code>x^2000000000+x^1000000000+1</code>.
   *
   * @throws ArithmeticException if <code>divisor</code> doesn't divide <code>dividend</code>, or
   *         the division takes more than {@link #MAX_DIVISION_STEPS} steps
   */
  public static GenPolynomial<BigRational> sparseQuotient(GenPolynomial<BigRational> dividend,
      GenPolynomial<BigRational> divisor, EvalEngine engine) {
    GenPolynomial<BigRational> rest = dividend;
    GenPolynomial<BigRational> quotient = dividend.ring.getZERO();
    BigRational inverse = divisor.leadingBaseCoefficient().inverse();
    long divisorDegree = divisor.degree(0);
    int steps = 0;
    while (!rest.isZERO() && rest.degree(0) >= divisorDegree) {
      engine.checkTimeLimit();
      if (++steps > MAX_DIVISION_STEPS) {
        throw new ArithmeticException("degree too large");
      }
      BigRational factor = rest.leadingBaseCoefficient().multiply(inverse);
      ExpVector shift = rest.leadingExpVector().subtract(divisor.leadingExpVector());
      quotient = quotient.sum(factor, shift);
      rest = checkSize(rest.subtractMultiple(factor, shift, divisor));
    }
    if (!rest.isZERO()) {
      throw new ArithmeticException("no divisor");
    }
    return quotient;
  }

  /**
   * The remainder of <code>u</code> divided by <code>v</code>: term by term with the powers
   * <code>x^(2^k)</code> modulo a divisor of a small degree, else by a sparse long division.
   *
   * @throws ArithmeticException if the division takes too many steps, or the remainder gets too
   *         many terms or too large coefficients
   */
  private static GenPolynomial<BigRational> remainder(GenPolynomial<BigRational> u,
      GenPolynomial<BigRational> v, EvalEngine engine) {
    long divisorDegree = v.degree(0);
    GenPolynomial<BigRational> result = u.ring.getZERO();
    if (divisorDegree <= POWER_REDUCTION_DEGREE) {
      // powers.get(k) is x^(2^k) modulo v
      ArrayList<GenPolynomial<BigRational>> powers = new ArrayList<>();
      for (Monomial<BigRational> term : u) {
        long exponent = term.exponent().getVal(0);
        if (exponent < divisorDegree) {
          result = result.sum(term.coefficient(), term.exponent());
          continue;
        }
        GenPolynomial<BigRational> power = u.ring.getONE();
        for (int k = 0; exponent >> k != 0L; k++) {
          engine.checkTimeLimit();
          if (k == powers.size()) {
            powers.add(k == 0 ? u.ring.univariate(0, 1L).remainder(v)
                : checkSize(powers.get(k - 1).multiply(powers.get(k - 1)).remainder(v)));
          }
          if (((exponent >> k) & 1L) != 0L) {
            power = checkSize(power.multiply(powers.get(k)).remainder(v));
          }
        }
        result = checkSize(result.sum(power.multiply(term.coefficient())));
      }
      return result;
    }
    BigRational inverse = v.leadingBaseCoefficient().inverse();
    GenPolynomial<BigRational> rest = u;
    int steps = 0;
    while (!rest.isZERO() && rest.degree(0) >= divisorDegree) {
      engine.checkTimeLimit();
      if (++steps > MAX_DIVISION_STEPS) {
        throw new ArithmeticException("degree too large");
      }
      BigRational factor = rest.leadingBaseCoefficient().multiply(inverse);
      ExpVector shift = rest.leadingExpVector().subtract(v.leadingExpVector());
      rest = checkSize(rest.subtractMultiple(factor, shift, v));
    }
    return rest;
  }

  /**
   * Whether the GCD of <code>a</code> and <code>b</code> is constant modulo one of a few primes
   * which divide neither leading coefficient: the GCD over the integers reduces to a divisor of the
   * same degree, so <code>a</code> and <code>b</code> are coprime. The polynomial of the larger
   * degree is reduced term by term with the powers <code>x^(2^k)</code> modulo the other one and
   * the prime.
   *
   * @return <code>false</code> if the smaller degree is above {@link #MODULAR_POWER_DEGREE}, or the
   *         GCD isn't constant modulo the primes tried
   */
  private static boolean isCoprimeModuloPrime(GenPolynomial<edu.jas.arith.BigInteger> a,
      GenPolynomial<edu.jas.arith.BigInteger> b, EvalEngine engine) {
    GenPolynomial<edu.jas.arith.BigInteger> u = a;
    GenPolynomial<edu.jas.arith.BigInteger> v = b;
    if (u.degree(0) < v.degree(0)) {
      u = b;
      v = a;
    }
    int d = (int) Math.min(v.degree(0), Integer.MAX_VALUE);
    if (d == 0) {
      return true;
    }
    if (d > MODULAR_POWER_DEGREE) {
      return false;
    }
    BigInteger[] divisor = dense(v);
    long p = (1L << 31) + 1L;
    for (int i = 0; i < COPRIMALITY_PRIMES; i++) {
      p = previousPrime(p);
      BigInteger prime = BigInteger.valueOf(p);
      if (u.leadingBaseCoefficient().getVal().mod(prime).signum() == 0
          || divisor[d].mod(prime).signum() == 0) {
        continue;
      }
      long[] monic = reduce(divisor, prime);
      long inverse = inverse(monic[d], p);
      for (int k = 0; k <= d; k++) {
        monic[k] = monic[k] * inverse % p;
      }
      // powers.get(k) is x^(2^k) modulo the monic divisor and p
      ArrayList<long[]> powers = new ArrayList<>();
      long[] rest = new long[d];
      for (Monomial<edu.jas.arith.BigInteger> term : u) {
        long exponent = term.exponent().getVal(0);
        long coefficient = term.coefficient().getVal().mod(prime).longValue();
        long[] power = new long[d];
        power[0] = 1L;
        for (int k = 0; exponent >> k != 0L; k++) {
          if (k == powers.size()) {
            long[] square;
            if (k == 0) {
              square = new long[d];
              if (d == 1) {
                square[0] = (p - monic[0]) % p;
              } else {
                square[1] = 1L;
              }
            } else {
              square = multiplyModulo(powers.get(k - 1), powers.get(k - 1), monic, p, engine);
            }
            powers.add(square);
          }
          if (((exponent >> k) & 1L) != 0L) {
            power = multiplyModulo(power, powers.get(k), monic, p, engine);
          }
        }
        for (int k = 0; k < d; k++) {
          rest[k] = (rest[k] + coefficient * power[k]) % p;
        }
      }
      if (gcdModulo(monic, rest, p, engine).length == 1) {
        return true;
      }
    }
    return false;
  }

  /**
   * The product of two polynomials of a degree below that of the monic <code>divisor</code>,
   * modulo the divisor and the prime <code>p</code>.
   */
  private static long[] multiplyModulo(long[] a, long[] b, long[] divisor, long p,
      EvalEngine engine) {
    engine.checkTimeLimit();
    int d = divisor.length - 1;
    long[] product = new long[2 * d - 1];
    for (int i = 0; i < d; i++) {
      if (a[i] == 0L) {
        continue;
      }
      for (int j = 0; j < d; j++) {
        product[i + j] = (product[i + j] + a[i] * b[j]) % p;
      }
    }
    // x^d == -(divisor[0] + ... + divisor[d-1]*x^(d-1))
    for (int k = 2 * d - 2; k >= d; k--) {
      long c = product[k];
      if (c == 0L) {
        continue;
      }
      long factor = p - c;
      for (int j = 0; j < d; j++) {
        product[k - d + j] = (product[k - d + j] + factor * divisor[j]) % p;
      }
    }
    return Arrays.copyOf(product, d);
  }

  /**
   * @throws ArithmeticException if the polynomial has more than {@link #MAX_SPARSE_TERMS} terms or
   *         a coefficient with more than {@link #MAX_COEFFICIENT_BITS} bits
   */
  private static GenPolynomial<BigRational> checkSize(GenPolynomial<BigRational> polynomial) {
    if (polynomial.length() > MAX_SPARSE_TERMS) {
      throw new ArithmeticException("too many terms");
    }
    for (BigRational coefficient : polynomial.getMap().values()) {
      if (coefficient.numerator().bitLength() > MAX_COEFFICIENT_BITS
          || coefficient.denominator().bitLength() > MAX_COEFFICIENT_BITS) {
        throw new ArithmeticException("coefficients too large");
      }
    }
    return polynomial;
  }

  /**
   * The polynomial without the denominators and the common factor of its coefficients, its leading
   * coefficient positive.
   */
  private static GenPolynomial<edu.jas.arith.BigInteger> primitive(
      GenPolynomial<BigRational> polynomial, GenPolynomialRing<edu.jas.arith.BigInteger> ring) {
    GenPolynomial<edu.jas.arith.BigInteger> integral =
        PolyUtil.integerFromRationalCoefficients(ring, polynomial);
    BigInteger content = BigInteger.ZERO;
    for (edu.jas.arith.BigInteger coefficient : integral.getMap().values()) {
      content = content.gcd(coefficient.getVal());
      if (content.equals(BigInteger.ONE)) {
        break;
      }
    }
    if (integral.leadingBaseCoefficient().signum() < 0) {
      content = content.negate();
    }
    return content.equals(BigInteger.ONE) ? integral
        : integral.divide(new edu.jas.arith.BigInteger(content));
  }

  /** The largest odd prime below an odd number. */
  static long previousPrime(long candidate) {
    long p = candidate - 2L;
    while (!BigInteger.valueOf(p).isProbablePrime(30)) {
      p -= 2L;
    }
    return p;
  }

  /** The inverse of <code>a</code> modulo the prime <code>p</code>. */
  static long inverse(long a, long p) {
    long t = 0L;
    long newT = 1L;
    long r = p;
    long newR = a;
    while (newR != 0L) {
      long q = r / newR;
      long temp = t - q * newT;
      t = newT;
      newT = temp;
      temp = r - q * newR;
      r = newR;
      newR = temp;
    }
    return t < 0L ? t + p : t;
  }
}
