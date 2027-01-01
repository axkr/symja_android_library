package org.matheclipse.core.numerics.series;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.hipparchus.util.ArithmeticUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApcomplexZetaMath;
import org.matheclipse.external.apfloat.PrimeLogarithmSum;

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
 * A term with roots of the primes, like <code>1 - p^(-3/2)</code>, is a rational function of
 * <code>p^(1/m)</code>. With <code>x = p^(-1/m)</code> all of the above holds for the zeta
 * functions of the orders <code>n/m</code>, and the product or sum converges if the coefficients of
 * <code>x, ..., x^m</code> vanish.
 * <p>
 * The terms <code>R(p)*Log(p)</code> of a sum have the factor <code>Log(p)</code> of
 * <code>-Zeta'(n)/Zeta(n) == Sum(Log(p)/(p^n-1))</code>: their sum is
 * <code>Sum(v(m)*L(m), {m, 2, ...})</code> with <code>v(m) == Sum(MoebiusMu(k)*c(m/k))</code> and
 * this logarithmic derivative without the primes below <code>Q</code> as <code>L(m)</code>.
 * <p>
 * Another factor or term, which is a power series in <code>x</code> with rational coefficients like
 * <code>Sqrt(1-1/p^2)</code> or <code>Log(1-1/p)/p</code>, is summed in the same way with the
 * coefficients of {@link ReciprocalSeries}.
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

  /** The largest <code>m</code> of the roots <code>p^(1/m)</code> of the primes. */
  private static final int MAX_ROOT = 12;

  /**
   * The largest number of factors with roots of the primes which are divided out of an exact
   * product. They don't combine to one number, unlike rational factors.
   */
  private static final int MAX_ROOT_FACTORS = 100;

  /** A rational function of <code>Prime(k)^(1/m)</code> and the primes of the product or sum. */
  private static final class PrimeFunction {
    /** The function of the variable {@link #p}. */
    final IExpr function;
    final ISymbol p;
    /** The coefficients of the numerator and the denominator in <code>p^(1/m)</code>, ascending. */
    final IRational[] num;
    final IRational[] den;
    /** The <code>m</code> of the roots <code>p^(1/m)</code>. */
    final int root;
    /** All the primes below the bound <code>Q</code>. */
    long[] primes;
    /** The bound <code>Q</code>: the zeta functions have no factors of the primes below it. */
    long q;
    /** The first prime of the product or sum. */
    final long firstPrime;
    /**
     * The bound for the absolute values of the reciprocal roots in <code>x == p^(-1/m)</code>.
     */
    double bound;

    PrimeFunction(IExpr function, ISymbol p, IRational[] num, IRational[] den, int root,
        long firstPrime) {
      this.function = function;
      this.p = p;
      this.root = root;
      this.num = num;
      this.den = den;
      this.firstPrime = firstPrime;
    }

    /**
     * Set the primes below <code>Q == Max(firstPrime, 4*bound^2)</code>, or below
     * <code>Q == Max(firstPrime, (4*bound)^m)</code> for the roots <code>p^(1/m)</code>.
     *
     * @return <code>false</code> if the bound is too large
     */
    boolean setPrimes() {
      q = Math.max(firstPrime, (long) Math.ceil(
          root == 1 ? 4.0 * bound * bound : Math.pow(4.0 * bound, root)));
      if (q > MAX_BOUND) {
        return false;
      }
      primes = primesBelow(q);
      return true;
    }

    /** The value of the function at <code>prime</code>, or <code>null</code> at a pole. */
    Apfloat value(long prime, long precision) {
      final IRational[] n = atPrime(num, prime);
      final IRational[] d = atPrime(den, prime);
      if (isZero(d)) {
        return null;
      }
      if (isZero(n)) {
        return Apfloat.ZERO;
      }
      if (root == 1) {
        return apfloat(n[0].divideBy(d[0]), precision);
      }
      final Apfloat r = ApfloatMath.root(new Apfloat(prime, precision), root);
      return valueAt(n, r, precision).divide(valueAt(d, r, precision));
    }

    /** Is <code>prime</code> a zero of the function? */
    boolean isZeroAt(long prime) {
      return isZero(atPrime(num, prime));
    }

    /** Is <code>prime</code> a pole of the function? */
    boolean isPoleAt(long prime) {
      return isZero(atPrime(den, prime));
    }

    /**
     * The coefficients of <code>1, r, ..., r^(m-1)</code> of the polynomial at
     * <code>r == prime^(1/m)</code>. These powers are linearly independent over the rational
     * numbers, so the value is <code>0</code> only if all coefficients are.
     */
    private IRational[] atPrime(IRational[] poly, long prime) {
      final BigInteger x = BigInteger.valueOf(prime);
      IRational[] result = new IRational[root];
      for (int j = 0; j < root; j++) {
        IRational[] part = new IRational[(Math.max(poly.length - j, 0) + root - 1) / root];
        for (int i = 0; i < part.length; i++) {
          part[i] = poly[i * root + j];
        }
        result[j] = horner(part, x);
      }
      return result;
    }

    private static boolean isZero(IRational[] coefficients) {
      for (IRational c : coefficients) {
        if (!c.isZero()) {
          return false;
        }
      }
      return true;
    }

    private static Apfloat valueAt(IRational[] coefficients, Apfloat r, long precision) {
      Apfloat value = Apfloat.ZERO;
      for (int i = coefficients.length - 1; i >= 0; i--) {
        value = value.multiply(r);
        if (!coefficients[i].isZero()) {
          value = value.add(apfloat(coefficients[i], precision));
        }
      }
      return value;
    }
  }

  private EulerProduct() {}

  /** The value with exact numbers, also inside of <code>N(...)</code>. */
  static IExpr exact(EvalEngine engine, IExpr x) {
    return engine.withQuietMode(() -> engine.evaluateNonNumeric(x));
  }

  /**
   * The product of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code>.
   *
   * @param function the factor, a rational function of <code>Prime(k)</code> and its roots, or a
   *        function with a {@link ReciprocalSeries}
   * @param k the index
   * @param start the first index, at least 1
   * @param precision the number of digits of the result
   * @return <code>null</code> if the factor isn't such a function, isn't
   *         <code>1 + O(1/p^s)</code> with <code>s &gt; 1</code>, has a pole at one of the primes or
   *         its roots are too large
   */
  public static Apfloat product(IExpr function, ISymbol k, long start, long precision,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      if (function.isPower() && function.base().equals(F.Prime(k))) {
        // p^g(p) is E^(g(p)*Log(p))
        final Apfloat log = sum(F.Times(function.exponent(), F.Log(function.base())), k, start,
            precision + 5L, engine);
        return log == null ? null : ApfloatMath.exp(log).precision(precision);
      }
      return analyticValue(function, k, start, precision, true, false, engine);
    }
    IRational[][] ab = reciprocalFactor(f);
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
    Apfloat logSum = zetaSum(f, precision, n -> exponents(a, b, n), false, engine);
    if (logSum == null) {
      return null;
    }
    final long workingPrecision = precision + 10L;
    Apfloat value = ApfloatMath.exp(logSum.precision(workingPrecision));
    // the factors of the primes from the first one to the bound Q
    for (long p : f.primes) {
      if (p >= f.firstPrime) {
        engine.checkTimeLimit();
        Apfloat factor = f.value(p, workingPrecision);
        if (factor == null) {
          return null;
        }
        if (factor.signum() == 0) {
          return Apfloat.ZERO;
        }
        value = value.multiply(factor);
      }
    }
    return value.precision(precision);
  }

  /**
   * The factor <code>num/den</code> as <code>A(x)/B(x)</code> in <code>x == p^(-1/m)</code> with
   * <code>A(0) == B(0) == 1</code>.
   *
   * @return <code>{A, B}</code>, or <code>null</code> if the factor isn't
   *         <code>1 + O(x^(m+1))</code>, so that the product diverges
   */
  private static IRational[][] reciprocalFactor(PrimeFunction f) {
    final IRational[] num = f.num;
    final IRational[] den = f.den;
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
    for (int i = 1; i <= Math.min(f.root, degree); i++) {
      if (!a[i].subtract(b[i]).isZero()) {
        return null;
      }
    }
    return new IRational[][] {a, b};
  }

  /**
   * The product of <code>function</code> over <code>Prime(k)</code> for
   * <code>k = start, start+1, ...</code> as a product of powers of <code>Zeta(n)</code>: the factor
   * is <code>Product((1-p^(-n))^(-e(n)), {n, 2, m})</code> with finitely many integer exponents,
   * and the product over all primes is <code>Product(Zeta(n)^e(n), {n, 2, m})</code>. With roots of
   * the primes <code>n</code> is a rational number greater than <code>1</code>. The factors
   * of the primes before <code>Prime(start)</code> are divided out.
   *
   * @return {@link F#NIL} if the factor isn't a rational function of <code>Prime(k)</code> of this
   *         form, or if there are too many factors with roots before <code>Prime(start)</code>
   */
  public static @AllowNIL IExpr zetaProduct(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null || (f.root > 1 && start - 1L > MAX_ROOT_FACTORS)) {
      return F.NIL;
    }
    IRational[][] ab = reciprocalFactor(f);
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
        result.append(F.Power(F.Zeta(F.QQ(n, f.root)), e[n].numerator()));
      }
    }
    // the factors are A(x)/B(x), which is neither 0 nor a pole at a prime
    for (long p : primesBelow(f.firstPrime)) {
      result.append(F.Power(F.subst(f.function, f.p, F.ZZ(p)), F.CN1));
    }
    return exact(engine, result.oneIdentity1());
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
   * <code>1</code> or <code>-1</code>, or are <code>1 + c/p^s</code> with <code>c != 0</code> and
   * <code>s &lt;= 1</code> up to smaller terms, which makes the product grow or decrease at least
   * like the product of <code>1 + 1/p</code> or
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
        // num/den == 1 + c*x^i + O(x^(i+1)) with x == p^(-1/m): divergent for i <= m
        growth = 0;
        for (int i = 1; i <= Math.min(f.root, degreeNum) && growth == 0; i++) {
          growth = num[degreeNum - i].subtract(den[degreeDen - i]).divideBy(den[degreeDen])
              .complexSign();
        }
        if (growth == 0) {
          return F.NIL;
        }
      }
    }
    // the zeros and poles at the primes: below the root bound of the polynomials
    double bound = Math.pow(Math.max(rootBound(num), rootBound(den)), f.root);
    if (bound > MAX_BOUND) {
      return F.NIL;
    }
    boolean zero = false;
    for (long p : primesBelow((long) bound + 2L)) {
      if (p >= f.firstPrime) {
        if (f.isPoleAt(p)) {
          return F.NIL;
        }
        zero |= f.isZeroAt(p);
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
   * @param function the term, a rational function of <code>Prime(k)</code> and its roots, a function
   *        with a {@link ReciprocalSeries}, or <code>A + B*Log(Prime(k))</code> with such a function
   *        <code>A</code> and a function <code>B</code> without roots of <code>Prime(k)</code>
   * @param k the index
   * @param start the first index, at least 1
   * @param precision the number of digits of the result
   * @return <code>null</code> if the term isn't such a function, isn't
   *         <code>O(1/p^s)</code> with <code>s &gt; 1</code>, has a pole at one of the primes or its
   *         roots are too large
   */
  public static Apfloat sum(IExpr function, ISymbol k, long start, long precision,
      EvalEngine engine) {
    final IExpr log = F.Log(F.Prime(k));
    if (function.isFree(log, true)) {
      return sum(function, k, start, precision, false, engine);
    }
    final ISymbol l = F.Dummy("l");
    final IExpr linear = exact(engine, F.ExpandAll(F.subst(function, log, l)));
    if (!linear.isPolynomial(l)) {
      return null;
    }
    final IExpr list = exact(engine, F.CoefficientList(linear, l));
    if (!list.isList2()) {
      return null;
    }
    // more digits for the case that the two parts cancel
    final long digits = precision + 5L;
    final Apfloat logPart = sum(list.second(), k, start, digits, true, engine);
    if (logPart == null || list.first().isZero()) {
      return logPart == null ? null : logPart.precision(precision);
    }
    final Apfloat rationalPart = sum(list.first(), k, start, digits, false, engine);
    return rationalPart == null ? null : logPart.add(rationalPart).precision(precision);
  }

  /**
   * The sum of the rational function <code>function</code> over the primes.
   *
   * @param timesLog multiply each term by the logarithm of its prime
   */
  private static Apfloat sum(IExpr function, ISymbol k, long start, long precision,
      boolean timesLog, EvalEngine engine) {
    PrimeFunction f = primeFunction(function, k, start, engine);
    if (f == null) {
      return analyticValue(function, k, start, precision, false, timesLog, engine);
    }
    if (timesLog && f.root > 1) {
      return null;
    }
    final IRational[] num = f.num;
    final IRational[] den = f.den;
    final int degreeNum = num.length - 1;
    final int degreeDen = den.length - 1;
    if (degreeDen <= degreeNum + f.root) {
      // the terms don't decrease faster than 1/p: the sum diverges
      return null;
    }
    final IRational lc = den[degreeDen];
    // with x == p^(-1/m) the term is x^(degreeDen-degreeNum)*N(x)/D(x), D(0) == 1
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
        n -> weights(powerSeries(numerator, denominator, shift, n), n, timesLog), timesLog,
        engine);
    if (value == null) {
      return null;
    }
    final long workingPrecision = precision + 10L;
    value = value.precision(workingPrecision);
    // the terms of the primes from the first one to the bound Q
    for (long p : f.primes) {
      if (p >= f.firstPrime) {
        engine.checkTimeLimit();
        Apfloat term = f.value(p, workingPrecision);
        if (term == null) {
          return null;
        }
        if (timesLog) {
          term = term.multiply(ApfloatMath.log(new Apfloat(p, workingPrecision)));
        }
        value = value.add(term);
      }
    }
    return value.precision(precision);
  }

  /** The number of coefficients which show the growth of all of them. */
  private static final int GROWTH_TERMS = 48;

  /** The primes below this bound are evaluated one by one, which leaves few zeta functions. */
  private static final double MIN_ANALYTIC_BOUND = 200.0;

  /**
   * The product or sum over the primes of a function with a {@link ReciprocalSeries}: the sum of
   * this series, or of the one of the logarithm of a factor.
   *
   * @param timesLog multiply each term of a sum by the logarithm of its prime
   * @return <code>null</code> if there is no such series, if a factor isn't
   *         <code>1+O(1/p^2)</code> or a term <code>O(1/p^2)</code>, or if the function has no real
   *         value at one of the primes
   */
  private static Apfloat analyticValue(IExpr function, ISymbol k, long start, long precision,
      boolean isProduct, boolean timesLog, EvalEngine engine) {
    final IExpr prime = F.Prime(k);
    if (start < 1L || start > 100_000L || function.isFree(prime, true)) {
      return null;
    }
    final ISymbol p = F.Dummy("p");
    final IExpr r = F.subst(function, prime, p);
    if (!r.isFree(k, true)) {
      return null;
    }
    final java.util.function.IntFunction<IRational[]> seriesUpTo = n -> {
      // never fewer terms than in the first call, which finds the leading term: that of
      // Log(1+1/p^30) is beyond the number of terms which the sum needs
      ReciprocalSeries s = ReciprocalSeries.of(r, p, Math.max(n, GROWTH_TERMS) + 8, engine);
      if (s != null && isProduct) {
        s = s.log();
      }
      return s == null || s.isZero() || s.valuation() < 2 ? null : s.coefficients(n);
    };
    final IRational[] first = seriesUpTo.apply(GROWTH_TERMS);
    if (first == null) {
      return null;
    }
    final long firstPrime = exact(engine, F.Prime(F.ZZ(start))).toLongDefault();
    if (!F.isPresent(firstPrime)) {
      return null;
    }
    final PrimeFunction f = new PrimeFunction(r, p, null, null, 1, firstPrime);
    double growth = 1.0;
    for (int n = GROWTH_TERMS / 4; n <= GROWTH_TERMS; n++) {
      if (!first[n].isZero()) {
        growth = Math.max(growth, Math.pow(10.0, log10(first[n]) / n));
      }
    }
    f.bound = Math.max(1.25 * growth, Math.sqrt(MIN_ANALYTIC_BOUND / 4.0));
    if (!f.setPrimes()) {
      return null;
    }
    f.bound = 1.25 * growth;
    // a sum is about as small as the leading term at the first prime, a product is about 1
    final long sumPrecision =
        precision + (isProduct ? 0L : leadingZeros(first, firstPrime));
    final Apfloat tail = zetaSum(f, sumPrecision, n -> {
      final IRational[] c = seriesUpTo.apply(n);
      return c == null ? null : weights(c, n, timesLog);
    }, timesLog, engine);
    if (tail == null) {
      return null;
    }
    final long workingPrecision = sumPrecision + 10L;
    Apfloat value = tail.precision(workingPrecision);
    if (isProduct) {
      value = ApfloatMath.exp(value);
    }
    for (long q : f.primes) {
      if (q < firstPrime) {
        continue;
      }
      engine.checkTimeLimit();
      Apfloat at = valueAt(r, p, q, workingPrecision, engine);
      if (at == null) {
        return null;
      }
      if (isProduct) {
        if (at.signum() == 0) {
          return Apfloat.ZERO;
        }
        value = value.multiply(at);
      } else {
        if (timesLog) {
          at = at.multiply(ApfloatMath.log(new Apfloat(q, workingPrecision)));
        }
        value = value.add(at);
      }
    }
    return value.precision(precision);
  }

  /**
   * The number of zeros after the decimal point of the leading term of the series with the
   * coefficients <code>c</code> of <code>1, 1/p, 1/p^2, ...</code> at <code>prime</code>.
   */
  private static long leadingZeros(IRational[] c, long prime) {
    int n = 0;
    while (n < c.length && c[n].isZero()) {
      n++;
    }
    final double log = n < c.length ? log10(c[n]) : 0.0;
    return Math.max(0L, (long) Math.ceil(n * Math.log10(prime) - log));
  }

  /**
   * The value of <code>function</code> at a prime.
   *
   * @return <code>null</code> if it isn't a real number
   */
  private static Apfloat valueAt(IExpr function, ISymbol p, long prime, long precision,
      EvalEngine engine) {
    final IExpr exact = exact(engine, F.subst(function, p, F.ZZ(prime)));
    if (exact.isRational()) {
      return exact.isZero() ? Apfloat.ZERO : apfloat((IRational) exact, precision);
    }
    // the significant figures of the output are the ones of the caller
    final int significantFigures = engine.getSignificantFigures();
    try {
      final IExpr value =
          engine.withQuietMode(() -> engine.evalN(exact, precision + 10L));
      return value.isReal() ? ((IReal) value).apfloatValue() : null;
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
  }

  /**
   * The rational function <code>function</code> of <code>Prime(k)^(1/m)</code>, with its first
   * prime.
   *
   * @return <code>null</code> if <code>function</code> isn't a rational function of
   *         <code>Prime(k)</code> and its roots with rational coefficients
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
    IExpr rational = r;
    int root = 1;
    if (!r.isFree(x -> isRootOf(x, p), false)) {
      // the primes are positive: Sqrt(p^3) == p^(3/2)
      boolean[] otherRoot = new boolean[1];
      rational = exact(engine, F.subst(r, x -> {
        if (!isRootOf(x, p)) {
          return F.NIL;
        }
        IExpr power = rootOfPrime(x, p, engine);
        otherRoot[0] |= power.isNIL();
        return power;
      }));
      if (otherRoot[0]) {
        return null;
      }
      int[] lcm = new int[] {1};
      rational.isFree(x -> {
        if (isRootOf(x, p) && x.base().equals(p) && lcm[0] <= MAX_ROOT) {
          int d = ((IRational) x.exponent()).denominator().toIntDefault();
          lcm[0] = d > 0 && d <= MAX_ROOT ? ArithmeticUtils.lcm(lcm[0], d)
              : MAX_ROOT + 1;
        }
        return false;
      }, false);
      root = lcm[0];
      if (root > MAX_ROOT) {
        return null;
      }
      // in terms of s == p^(1/m), which is the variable p of the polynomials below
      final IExpr m = F.ZZ(root);
      final ISymbol s = F.Dummy("s");
      rational = F.subst(rational,
          x -> x.isPower() && x.base().equals(p) && x.exponent().isRational()
              ? F.Power(s, x.exponent().times(m))
              : x.equals(p) ? F.Power(s, m) : F.NIL);
      rational = F.subst(rational, s, p);
    }
    IExpr together = exact(engine, F.Together(rational));
    IRational[] num = coefficients(exact(engine, F.Numerator(together)), p, engine);
    IRational[] den = coefficients(exact(engine, F.Denominator(together)), p, engine);
    if (num == null || den == null) {
      return null;
    }
    long firstPrime = exact(engine, F.Prime(F.ZZ(start))).toLongDefault();
    if (!F.isPresent(firstPrime)) {
      return null;
    }
    return new PrimeFunction(r, p, num, den, root, firstPrime);
  }

  /**
   * The root <code>(c*p^q)^e</code> as <code>c^e*p^(q*e)</code>, for a positive rational number
   * <code>c</code> and <code>p &gt; 0</code>.
   *
   * @param root a power of an expression in <code>p</code> with a fractional exponent
   * @return {@link F#NIL} if the base isn't of this form. The root of any other base can't be
   *         written as a rational function of the roots of <code>p</code> without its sign:
   *         <code>Sqrt((1-p)^2)</code> is <code>p-1</code>.
   */
  private static @AllowNIL IExpr rootOfPrime(IExpr root, ISymbol p, EvalEngine engine) {
    IExpr coefficient = F.C1;
    IRational exponent = F.C0;
    final IExpr base = root.base();
    final IAST factors = base.isTimes() ? (IAST) base : F.Times(base);
    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr factor = factors.get(i);
      if (isRootOf(factor, p)) {
        factor = rootOfPrime(factor, p, engine);
        if (factor.isNIL()) {
          return F.NIL;
        }
      }
      // a nested root has a coefficient itself
      final IAST parts = factor.isTimes() ? (IAST) factor : F.Times(factor);
      for (int j = 1; j <= parts.argSize(); j++) {
        IExpr part = parts.get(j);
        if (part.equals(p)) {
          exponent = exponent.add(F.C1);
        } else if (part.isPower() && part.base().equals(p) && part.exponent().isRational()) {
          exponent = exponent.add((IRational) part.exponent());
        } else if (part.isRational() && part.isPositive()) {
          coefficient = coefficient.times(part);
        } else {
          return F.NIL;
        }
      }
    }
    return exact(engine, F.Times(F.Power(coefficient, root.exponent()),
        F.Power(p, exponent.multiply((IRational) root.exponent()))));
  }

  /** Is <code>x</code> a power of an expression in <code>p</code> with a fractional exponent? */
  private static boolean isRootOf(IExpr x, ISymbol p) {
    return x.isPower() && x.exponent().isFraction() && !x.base().isFree(p);
  }

  /**
   * <code>Sum(w(n)*Log(zetaQ(n)), {n, 2, terms})</code> with the weights <code>w</code> and as
   * many terms as the digits need: the terms are below <code>|w(n)|*2*Q^(1-n)</code>, with
   * <code>n/m</code> for <code>n</code> if there are roots <code>p^(1/m)</code>. The absolute
   * error of <code>Log(zetaQ(n))</code> is multiplied by <code>w(n)</code>, which sets the working
   * precision.
   *
   * @param timesLog the sum of <code>w(n)</code> times the logarithmic derivative of
   *        <code>zetaQ(n)</code> with the opposite sign, which is about as large as the logarithm
   * @return <code>null</code> if the terms don't decrease within the largest number of terms
   */
  private static Apfloat zetaSum(PrimeFunction f, long precision,
      java.util.function.IntFunction<IRational[]> weightsUpTo, boolean timesLog,
      EvalEngine engine) {
    final long q = f.q;
    final double logQ = Math.log10(q) / f.root;
    final double ratio = logQ - Math.log10(f.bound);
    int terms = Math.max(4 * f.root, (int) Math.ceil((precision + 12) / ratio) + 4);
    while (terms <= MAX_TERMS) {
      engine.checkTimeLimit();
      IRational[] w = weightsUpTo.apply(terms);
      if (w == null) {
        return null;
      }
      double largest = 0.0;
      double tail = Double.NEGATIVE_INFINITY;
      for (int n = 2; n <= terms; n++) {
        if (!w[n].isZero()) {
          double log = log10(w[n]);
          largest = Math.max(largest, log);
          if (2 * n > terms) {
            tail = Math.max(tail, log + Math.log10(2.0) + (f.root - n) * logQ);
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
        if (timesLog) {
          return PrimeLogarithmSum.sum(weights, f.primes, workingPrecision,
              engine::checkTimeLimit);
        }
        if (f.root > 1) {
          return ApcomplexZetaMath.zetaRootLogSum(weights, f.root, f.primes, workingPrecision,
              engine::checkTimeLimit);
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
    IExpr list = exact(engine, F.CoefficientList(poly, p));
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

  /**
   * The weights <code>w(m) == Sum(MoebiusMu(k)/k*c(m/k), {k divides m})</code>, for terms with the
   * factor <code>Log(p)</code> without the denominators <code>k</code>.
   */
  private static IRational[] weights(IRational[] c, int terms, boolean timesLog) {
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
          w[n * k] = w[n * k].add(c[n].multiply(F.QQ(mu, timesLog ? 1 : k)));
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
