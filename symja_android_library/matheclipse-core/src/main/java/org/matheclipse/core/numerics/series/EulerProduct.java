package org.matheclipse.core.numerics.series;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApcomplexZetaMath;

/**
 * The values of an Euler product <code>Product(R(Prime(k)), {k, a, Infinity})</code> and of a sum
 * <code>Sum(R(Prime(k)), {k, a, Infinity})</code> over the primes, for a rational function
 * <code>R</code> with rational coefficients.
 * <p>
 * With <code>x = 1/p</code> the factor of a product is <code>A(x)/B(x)</code> with
 * <code>A(0) == B(0) == 1</code> and equal linear coefficients (else the product diverges). As a
 * formal power series it is <code>Product((1-x^n)^(-e(n)), {n, 2, Infinity})</code>, whose
 * exponents follow from the coefficients <code>d(n)</code> of <code>x*(A'/A - B'/B)</code> by
 * <code>n*e(n) == d(n) - Sum(m*e(m), {m divides n, m &lt; n})</code>. The product of the factors of
 * the primes from a bound <code>Q</code> on is then
 * <code>Exp(Sum(e(n)*Log(zetaQ(n)), {n, 2, ...}))</code>, where <code>zetaQ(n)</code> is the zeta
 * function without the factors of the primes below <code>Q</code>.
 * <p>
 * The term of a sum is a power series <code>Sum(c(n)*x^n, {n, 2, Infinity})</code> (else the sum
 * diverges). The prime zeta function without the primes below <code>Q</code> is
 * <code>Sum(MoebiusMu(k)/k*Log(zetaQ(k*n)), {k, 1, Infinity})</code>, so the sum over the primes
 * from <code>Q</code> on is <code>Sum(w(m)*Log(zetaQ(m)), {m, 2, ...})</code> with the weights
 * <code>w(m) == Sum(MoebiusMu(k)/k*c(m/k), {k divides m})</code>.
 * <p>
 * The bound <code>Q</code> is beyond the roots of the polynomials, so that the terms decrease
 * geometrically; the factors or terms of the primes below it are multiplied or added as they are.
 */
public final class EulerProduct {

  /** The largest bound <code>Q</code> for the primes whose factors are multiplied one by one. */
  private static final long MAX_BOUND = 200_000L;

  /** The largest order <code>n</code> of a factor <code>Zeta(n)</code> of an exact product. */
  private static final int MAX_ZETA_ORDER = 200;

  /** The largest degree of the polynomial identity which proves an exact product. */
  private static final long MAX_IDENTITY_DEGREE = 2_000L;

  /** The largest number of terms of the sum over the zeta functions. */
  private static final int MAX_TERMS = 20_000;

  /** A rational function of <code>Prime(k)</code> and the primes of the product or sum. */
  private static final class PrimeFunction {
    /** The coefficients of the numerator and the denominator in <code>p</code>, ascending. */
    final IRational[] num;
    final IRational[] den;
    /** All the primes below the bound <code>Q</code>. */
    long[] primes;
    /** The bound <code>Q</code>: the zeta functions have no factors of the primes below it. */
    long q;
    /** The first prime of the product or sum. */
    final long firstPrime;
    /** The bound for the absolute values of the reciprocal roots in <code>x == 1/p</code>. */
    double bound;

    PrimeFunction(IRational[] num, IRational[] den, long firstPrime) {
      this.num = num;
      this.den = den;
      this.firstPrime = firstPrime;
    }

    /**
     * Set the primes below <code>Q == Max(firstPrime, 4*bound^2)</code>.
     *
     * @return <code>false</code> if the bound is too large
     */
    boolean setPrimes() {
      q = Math.max(firstPrime, (long) Math.ceil(4.0 * bound * bound));
      if (q > MAX_BOUND) {
        return false;
      }
      primes = primesBelow(q);
      return true;
    }

    /** The value of the function at <code>p</code>, or <code>null</code> at a pole. */
    IRational value(long p) {
      BigInteger x = BigInteger.valueOf(p);
      IRational d = horner(den, x);
      return d.isZero() ? null : horner(num, x).divideBy(d);
    }
  }

  private EulerProduct() {}

  /**
   * The product of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code>.
   *
   * @param function the factor, a rational function of <code>Prime(k)</code> only
   * @param k the index
   * @param start the first index, at least 1
   * @param precision the number of digits of the result
   * @return <code>null</code> if the factor isn't such a rational function, isn't
   *         <code>1 + O(1/p^2)</code>, has a pole at one of the primes or its roots are too large
   */
  public static Apfloat product(IExpr function, ISymbol k, long start, long precision,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      return null;
    }
    IRational[][] ab = reciprocalFactor(f.num, f.den);
    if (ab == null) {
      return null;
    }
    final IRational[] a = ab[0];
    final IRational[] b = ab[1];
    f.bound = 1.0;
    for (int i = 1; i < a.length; i++) {
      f.bound = Math.max(f.bound,
          1.0 + Math.max(Math.abs(a[i].doubleValue()), Math.abs(b[i].doubleValue())));
    }
    if (!f.setPrimes()) {
      return null;
    }
    Apfloat logSum = zetaSum(f, precision, n -> exponents(a, b, n), engine);
    if (logSum == null) {
      return null;
    }
    final long workingPrecision = precision + 10L;
    Apfloat value = ApfloatMath.exp(logSum.precision(workingPrecision));
    // the factors of the primes from the first one to the bound Q
    for (long p : f.primes) {
      if (p >= f.firstPrime) {
        engine.checkTimeLimit();
        IRational factor = f.value(p);
        if (factor == null) {
          return null;
        }
        if (factor.isZero()) {
          return Apfloat.ZERO;
        }
        value = value.multiply(apfloat(factor, workingPrecision));
      }
    }
    return value.precision(precision);
  }

  /**
   * The factor <code>num(p)/den(p)</code> as <code>A(x)/B(x)</code> in <code>x == 1/p</code> with
   * <code>A(0) == B(0) == 1</code>.
   *
   * @return <code>{A, B}</code>, or <code>null</code> if the factor isn't
   *         <code>1 + O(1/p^2)</code>, so that the product diverges
   */
  private static IRational[][] reciprocalFactor(IRational[] num, IRational[] den) {
    if (num.length != den.length || num.length < 2
        || !num[num.length - 1].subtract(den[den.length - 1]).isZero()) {
      return null;
    }
    final int degree = num.length - 1;
    final IRational lc = num[degree];
    IRational[] a = new IRational[degree + 1];
    IRational[] b = new IRational[degree + 1];
    for (int i = 0; i <= degree; i++) {
      a[i] = num[degree - i].divideBy(lc);
      b[i] = den[degree - i].divideBy(lc);
    }
    return a[1].subtract(b[1]).isZero() ? new IRational[][] {a, b} : null;
  }

  /**
   * The product of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code> as a product of powers of <code>Zeta(n)</code>: the factor
   * is <code>Product((1-p^(-n))^(-e(n)), {n, 2, m})</code> with finitely many integer exponents,
   * and the product over all primes is <code>Product(Zeta(n)^e(n), {n, 2, m})</code>. The factors
   * of the primes before <code>Prime(start)</code> are divided out.
   *
   * @return {@link F#NIL} if the factor isn't a rational function of <code>Prime(k)</code> of this
   *         form
   */
  public static @AllowNIL IExpr zetaProduct(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      return F.NIL;
    }
    IRational[][] ab = reciprocalFactor(f.num, f.den);
    if (ab == null) {
      return F.NIL;
    }
    final IRational[] a = ab[0];
    final IRational[] b = ab[1];
    final int degree = a.length - 1;
    // a root of unity of order n is a root of a factor of degree EulerPhi(n) >= Sqrt(n/2)
    final int terms = Math.min(2 * degree * degree + 2, MAX_ZETA_ORDER);
    IRational[] e = exponents(a, b, terms);
    IRational[] left = a;
    IRational[] right = b;
    long size = 0L;
    for (int n = 2; n <= terms; n++) {
      if (e[n].isZero()) {
        continue;
      }
      if (!e[n].denominator().isOne()) {
        return F.NIL;
      }
      int power = e[n].numerator().toIntDefault();
      size += (long) n * Math.abs(power);
      if (power == Integer.MIN_VALUE || size > MAX_IDENTITY_DEGREE) {
        return F.NIL;
      }
      engine.checkTimeLimit();
      for (int i = 0; i < Math.abs(power); i++) {
        if (power > 0) {
          left = timesOneMinusPower(left, n);
        } else {
          right = timesOneMinusPower(right, n);
        }
      }
    }
    // A*Product((1-x^n)^e(n), e(n) > 0) == B*Product((1-x^n)^(-e(n)), e(n) < 0)
    if (!samePolynomial(left, right)) {
      return F.NIL;
    }
    IASTAppendable result = F.TimesAlloc(terms + 4);
    for (int n = 2; n <= terms; n++) {
      if (!e[n].isZero()) {
        result.append(F.Power(F.Zeta(F.ZZ(n)), e[n].numerator()));
      }
    }
    // the factors are A(1/p)/B(1/p), which is neither 0 nor a pole at a prime
    for (long p : primesBelow(f.firstPrime)) {
      result.append(f.value(p).inverse());
    }
    return engine.evaluate(result.oneIdentity1());
  }

  /** <code>(1-x^n)*poly(x)</code> */
  private static IRational[] timesOneMinusPower(IRational[] poly, int n) {
    IRational[] result = new IRational[poly.length + n];
    for (int i = 0; i < result.length; i++) {
      IRational c = i < poly.length ? poly[i] : F.C0;
      result[i] = i >= n ? c.subtract(poly[i - n]) : c;
    }
    return result;
  }

  /** The polynomials with the ascending coefficients are equal; trailing zeros are ignored. */
  private static boolean samePolynomial(IRational[] u, IRational[] v) {
    for (int i = 0; i < Math.max(u.length, v.length); i++) {
      IRational x = i < u.length ? u[i] : F.C0;
      IRational y = i < v.length ? v[i] : F.C0;
      if (!x.subtract(y).isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The product of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code> if it diverges: the factors tend to a limit other than
   * <code>1</code> or <code>-1</code>, or to <code>1 + c/p</code> with <code>c != 0</code>, which
   * makes the product grow or decrease like the product of <code>1 + 1/p</code> or
   * <code>1 - 1/p</code>. A factor 0 at one of the primes gives 0.
   *
   * @return <code>0.0</code>, <code>ComplexInfinity</code>, or {@link F#NIL} if the product
   *         converges, the factor has a pole at one of the primes or isn't a rational function of
   *         <code>Prime(k)</code>
   */
  public static @AllowNIL IExpr divergentProduct(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      return F.NIL;
    }
    final IRational[] num = f.num;
    final IRational[] den = f.den;
    final int degreeNum = num.length - 1;
    final int degreeDen = den.length - 1;
    int growth;
    if (degreeNum != degreeDen) {
      growth = degreeNum > degreeDen ? 1 : -1;
    } else {
      IRational limit = num[degreeNum].divideBy(den[degreeDen]);
      int cmp = limit.abs().compareTo(F.C1);
      if (cmp != 0) {
        growth = cmp;
      } else if (limit.isMinusOne() || degreeNum == 0) {
        return F.NIL;
      } else {
        // num(p)/den(p) == 1 + c/p + O(1/p^2)
        IRational c = num[degreeNum - 1].subtract(den[degreeDen - 1]).divideBy(den[degreeDen]);
        growth = c.complexSign();
        if (growth == 0) {
          return F.NIL;
        }
      }
    }
    // the zeros and poles at the primes: below the root bound of the polynomials
    double bound = Math.max(rootBound(num), rootBound(den));
    if (bound > MAX_BOUND) {
      return F.NIL;
    }
    boolean zero = false;
    for (long p : primesBelow((long) bound + 2L)) {
      if (p >= f.firstPrime) {
        IRational factor = f.value(p);
        if (factor == null) {
          return F.NIL;
        }
        zero |= factor.isZero();
      }
    }
    return zero || growth < 0 ? F.CD0 : F.CComplexInfinity;
  }

  /** <code>1 + Max(|c(i)/c(degree)|)</code>, a bound for the absolute values of the roots. */
  private static double rootBound(IRational[] poly) {
    final int degree = poly.length - 1;
    double bound = 1.0;
    for (int i = 0; i < degree; i++) {
      bound = Math.max(bound, 1.0 + Math.abs(poly[i].divideBy(poly[degree]).doubleValue()));
    }
    return bound;
  }

  /**
   * The sum of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code>.
   *
   * @param function the term, a rational function of <code>Prime(k)</code> only
   * @param k the index
   * @param start the first index, at least 1
   * @param precision the number of digits of the result
   * @return <code>null</code> if the term isn't such a rational function, isn't
   *         <code>O(1/p^2)</code>, has a pole at one of the primes or its roots are too large
   */
  public static Apfloat sum(IExpr function, ISymbol k, long start, long precision,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      return null;
    }
    final IRational[] num = f.num;
    final IRational[] den = f.den;
    final int degreeNum = num.length - 1;
    final int degreeDen = den.length - 1;
    if (degreeDen < degreeNum + 2) {
      // the terms don't decrease like 1/p^2: the sum diverges
      return null;
    }
    final IRational lc = den[degreeDen];
    // with x == 1/p the term is x^(degreeDen-degreeNum)*N(x)/D(x), D(0) == 1
    IRational[] numerator = new IRational[degreeNum + 1];
    IRational[] denominator = new IRational[degreeDen + 1];
    f.bound = 1.0;
    for (int i = 0; i <= degreeDen; i++) {
      denominator[i] = den[degreeDen - i].divideBy(lc);
      if (i > 0) {
        f.bound = Math.max(f.bound, 1.0 + Math.abs(denominator[i].doubleValue()));
      }
    }
    for (int i = 0; i <= degreeNum; i++) {
      numerator[i] = num[degreeNum - i].divideBy(lc);
    }
    if (!f.setPrimes()) {
      return null;
    }
    final int shift = degreeDen - degreeNum;
    Apfloat value = zetaSum(f, precision,
        n -> weights(powerSeries(numerator, denominator, shift, n), n), engine);
    if (value == null) {
      return null;
    }
    final long workingPrecision = precision + 10L;
    value = value.precision(workingPrecision);
    // the terms of the primes from the first one to the bound Q
    for (long p : f.primes) {
      if (p >= f.firstPrime) {
        engine.checkTimeLimit();
        IRational term = f.value(p);
        if (term == null) {
          return null;
        }
        value = value.add(apfloat(term, workingPrecision));
      }
    }
    return value.precision(precision);
  }

  /**
   * The rational function <code>function</code> of <code>Prime(k)</code>, with its first prime.
   *
   * @return <code>null</code> if <code>function</code> isn't a rational function of
   *         <code>Prime(k)</code> with rational coefficients
   */
  private static PrimeFunction primeFunction(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    if (start < 1L || start > 100_000L) {
      return null;
    }
    final IExpr prime = F.Prime(k);
    if (function.isFree(prime, true)) {
      return null;
    }
    final ISymbol p = F.Dummy("p");
    final IExpr r = F.subst(function, prime, p);
    if (!r.isFree(k, true)) {
      return null;
    }
    IExpr together = engine.evalQuiet(F.Together(r));
    IRational[] num = coefficients(engine.evalQuiet(F.Numerator(together)), p, engine);
    IRational[] den = coefficients(engine.evalQuiet(F.Denominator(together)), p, engine);
    if (num == null || den == null) {
      return null;
    }
    long firstPrime = engine.evaluate(F.Prime(F.ZZ(start))).toLongDefault();
    if (!F.isPresent(firstPrime)) {
      return null;
    }
    return new PrimeFunction(num, den, firstPrime);
  }

  /**
   * <code>Sum(w(n)*Log(zetaQ(n)), {n, 2, terms})</code> with the weights <code>w</code> and as
   * many terms as the digits need: the terms are below <code>|w(n)|*2*Q^(1-n)</code>. The absolute
   * error of <code>Log(zetaQ(n))</code> is multiplied by <code>w(n)</code>, which sets the working
   * precision.
   *
   * @return <code>null</code> if the terms don't decrease within the largest number of terms
   */
  private static Apfloat zetaSum(PrimeFunction f, long precision,
      java.util.function.IntFunction<IRational[]> weightsUpTo, EvalEngine engine) {
    final long q = f.q;
    final double logQ = Math.log10(q);
    final double ratio = Math.log10(q / f.bound);
    int terms = Math.max(4, (int) Math.ceil((precision + 12) / ratio) + 4);
    while (terms <= MAX_TERMS) {
      engine.checkTimeLimit();
      IRational[] w = weightsUpTo.apply(terms);
      double largest = 0.0;
      double tail = Double.NEGATIVE_INFINITY;
      for (int n = 2; n <= terms; n++) {
        if (!w[n].isZero()) {
          double log = log10(w[n]);
          largest = Math.max(largest, log);
          if (2 * n > terms) {
            tail = Math.max(tail, log + Math.log10(2.0) + (1 - n) * logQ);
          }
        }
      }
      if (tail < -(precision + 12)) {
        long workingPrecision = precision + 12L + (long) Math.ceil(largest);
        Apfloat[] weights = new Apfloat[terms + 1];
        for (int n = 2; n <= terms; n++) {
          if (!w[n].isZero()) {
            weights[n] = apfloat(w[n], workingPrecision);
          }
        }
        return ApcomplexZetaMath.zetaLogSum(weights, f.primes, workingPrecision, 10);
      }
      terms *= 2;
    }
    return null;
  }

  /** <code>Log10(|r|)</code> of a rational number which isn't zero. */
  private static double log10(IRational r) {
    return log10(r.toBigNumerator().abs()) - log10(r.toBigDenominator());
  }

  /** <code>Log10(v)</code> of a positive integer. */
  private static double log10(BigInteger v) {
    int shift = Math.max(0, v.bitLength() - 60);
    return Math.log10(v.shiftRight(shift).doubleValue()) + shift * Math.log10(2.0);
  }

  /**
   * The coefficients of the polynomial <code>poly</code> in <code>p</code>, ascending.
   *
   * @return <code>null</code> if it isn't a polynomial with rational coefficients
   */
  private static IRational[] coefficients(IExpr poly, ISymbol p, EvalEngine engine) {
    if (!poly.isPolynomial(p)) {
      return null;
    }
    IExpr list = engine.evalQuiet(F.CoefficientList(poly, p));
    if (!list.isList() || list.argSize() < 1) {
      return null;
    }
    IAST coefficients = (IAST) list;
    IRational[] result = new IRational[coefficients.argSize()];
    for (int i = 1; i <= coefficients.argSize(); i++) {
      IExpr c = coefficients.get(i);
      if (!c.isRational()) {
        return null;
      }
      result[i - 1] = (IRational) c;
    }
    return result;
  }

  /**
   * The exponents <code>e(n)</code> of <code>A(x)/B(x) == Product((1-x^n)^(-e(n)))</code> for
   * <code>n &lt;= terms</code>.
   */
  private static IRational[] exponents(IRational[] a, IRational[] b, int terms) {
    IRational[] u = logarithmicDerivative(a, terms);
    IRational[] v = logarithmicDerivative(b, terms);
    IRational[] e = new IRational[terms + 1];
    e[0] = F.C0;
    for (int n = 1; n <= terms; n++) {
      IRational t = u[n].subtract(v[n]);
      for (int m = 1; m <= n / 2; m++) {
        if (n % m == 0) {
          t = t.subtract(e[m].multiply(m));
        }
      }
      e[n] = t.divideBy(n);
    }
    return e;
  }

  /**
   * The coefficients of <code>x*A'(x)/A(x)</code> for <code>A(0) == 1</code>:
   * <code>u(n) == n*a(n) - Sum(a(j)*u(n-j), {j, 1, n-1})</code>.
   */
  private static IRational[] logarithmicDerivative(IRational[] a, int terms) {
    IRational[] u = new IRational[terms + 1];
    u[0] = F.C0;
    for (int n = 1; n <= terms; n++) {
      IRational t = n < a.length ? a[n].multiply(n) : F.C0;
      for (int j = 1; j < n && j < a.length; j++) {
        t = t.subtract(a[j].multiply(u[n - j]));
      }
      u[n] = t;
    }
    return u;
  }

  /**
   * The coefficients <code>c(0), ..., c(terms)</code> of
   * <code>x^shift*numerator(x)/denominator(x)</code> for <code>denominator(0) == 1</code>.
   */
  private static IRational[] powerSeries(IRational[] numerator, IRational[] denominator,
      int shift, int terms) {
    IRational[] c = new IRational[terms + 1];
    for (int n = 0; n <= terms; n++) {
      // the coefficient of x^(n-shift) of the quotient
      int m = n - shift;
      if (m < 0) {
        c[n] = F.C0;
        continue;
      }
      IRational t = m < numerator.length ? numerator[m] : F.C0;
      for (int j = 1; j <= m && j < denominator.length; j++) {
        t = t.subtract(denominator[j].multiply(c[n - j]));
      }
      c[n] = t;
    }
    return c;
  }

  /** The weights <code>w(m) == Sum(MoebiusMu(k)/k*c(m/k), {k divides m})</code>. */
  private static IRational[] weights(IRational[] c, int terms) {
    IRational[] w = new IRational[terms + 1];
    for (int m = 0; m <= terms; m++) {
      w[m] = F.C0;
    }
    for (int k = 1; k <= terms; k++) {
      int mu = moebius(k);
      if (mu == 0) {
        continue;
      }
      for (int n = 1; n * k <= terms; n++) {
        if (!c[n].isZero()) {
          w[n * k] = w[n * k].add(c[n].multiply(F.QQ(mu, k)));
        }
      }
    }
    return w;
  }

  private static int moebius(int k) {
    int result = 1;
    for (int p = 2; p * p <= k; p++) {
      if (k % p == 0) {
        k /= p;
        if (k % p == 0) {
          return 0;
        }
        result = -result;
      }
    }
    return k > 1 ? -result : result;
  }

  /** The value of the polynomial with the ascending coefficients at <code>x</code>. */
  private static IRational horner(IRational[] coefficients, BigInteger x) {
    IRational value = F.C0;
    IRational xr = F.ZZ(x);
    for (int i = coefficients.length - 1; i >= 0; i--) {
      value = value.multiply(xr).add(coefficients[i]);
    }
    return value;
  }

  private static Apfloat apfloat(IRational r, long precision) {
    Apfloat n = new Apfloat(r.toBigNumerator(), precision);
    return r.isInteger() ? n : n.divide(new Apfloat(r.toBigDenominator(), precision));
  }

  /** All the primes below <code>bound</code>, increasing. */
  private static long[] primesBelow(long bound) {
    final int n = (int) bound;
    boolean[] composite = new boolean[Math.max(n, 2)];
    List<Long> primes = new ArrayList<>();
    for (int i = 2; i < n; i++) {
      if (!composite[i]) {
        primes.add((long) i);
        for (long j = (long) i * i; j < n; j += i) {
          composite[(int) j] = true;
        }
      }
    }
    long[] result = new long[primes.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = primes.get(i);
    }
    return result;
  }
}
