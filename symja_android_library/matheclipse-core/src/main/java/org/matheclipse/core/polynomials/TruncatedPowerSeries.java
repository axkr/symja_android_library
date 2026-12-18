package org.matheclipse.core.polynomials;

import java.util.HashMap;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;

/**
 * Coefficients of the power series at <code>0</code> of rational functions with rational
 * coefficients, computed with every term above the requested degree dropped, so that unexpanded
 * products and powers of high degree are cheap.
 */
public final class TruncatedPowerSeries {

  private TruncatedPowerSeries() {}

  /** The largest order computed term by term by {@link #rationalDivisionCoefficient}. */
  private static final int MAX_DIVISION_ORDER = 100_000;

  /**
   * The largest number of terms {@link #rationalDivisionCoefficient} expands a numerator or a
   * denominator to.
   */
  private static final long MAX_DIVISION_TERMS = 10_000L;

  /**
   * The coefficient of <code>x^n</code> in the expansion of the rational function
   * <code>function</code> around <code>0</code>, by power series division of the expanded
   * numerator by the expanded denominator. The denominator is not factored, so a sparse one of
   * high degree such as <code>1-4*(x+x^8+x^27+x^64)</code> costs <code>n</code> steps. A quotient
   * whose order is above <code>n</code> gives <code>0</code> without any expansion:
   * <code>(x/(1-x))^1000</code> at <code>n=10</code>.
   *
   * @return {@link F#NIL} if <code>function</code> is no quotient of polynomials in
   *         <code>x</code>, or if it is too large to expand
   */
  public static @AllowNIL IExpr rationalDivisionCoefficient(IExpr function, IExpr x, int n,
      EvalEngine engine) {
    if (n == Integer.MIN_VALUE || n > MAX_DIVISION_ORDER) {
      return F.NIL;
    }
    IExpr den = engine.evaluate(F.Denominator(function));
    if (den.isFree(x)) {
      // no single quotient, like the product of 1+x^2/(1-x) and 1+x^4/(1-x^2)
      return truncatedSeriesCoefficient(function, x, n, engine);
    }
    IExpr num = engine.evaluate(F.Numerator(function));
    IAST variables = F.list(x);
    if (!num.isPolynomial(variables) || !den.isPolynomial(variables)) {
      // a nested quotient like 1/(1+x/(1-x)^3): sums, products and powers truncated at x^n
      return truncatedSeriesCoefficient(function, x, n, engine);
    }
    int numOrder = lowerOrder(num, x);
    int denOrder = exactOrder(den, x, engine);
    if (numOrder >= 0 && denOrder >= 0 && (long) numOrder - denOrder > n) {
      return F.C0;
    }
    if (denOrder >= 0) {
      // the products and powers are expanded only up to the degrees which can reach x^n:
      // (1-x)*(1-x^2)*...*(1-x^30) has about 2^30 terms but only 31 up to the degree 30
      long top = (long) n + denOrder;
      if (top < 0) {
        return F.C0;
      }
      if (top + denOrder <= MAX_DIVISION_ORDER) {
        IRational[] denCoefficients =
            truncatedCoefficients(den, x, (int) (top + denOrder), engine);
        IRational[] numCoefficients =
            denCoefficients == null ? null : truncatedCoefficients(num, x, (int) top, engine);
        if (numCoefficients != null && !denCoefficients[denOrder].isZero()) {
          return divisionCoefficient(numCoefficients, denCoefficients, denOrder, (int) top,
              engine);
        }
      }
    }
    if (termEstimate(num, x) > MAX_DIVISION_TERMS || termEstimate(den, x) > MAX_DIVISION_TERMS) {
      return F.NIL;
    }
    Map<Integer, IExpr> numMap = sparseCoefficients(engine.evaluate(F.Expand(num)), x);
    Map<Integer, IExpr> denMap = sparseCoefficients(engine.evaluate(F.Expand(den)), x);
    if (numMap == null || denMap == null || denMap.isEmpty()) {
      return F.NIL;
    }
    int v = java.util.Collections.min(denMap.keySet());
    long top = (long) n + v;
    if (top < 0) {
      return F.C0;
    }
    if (top > MAX_DIVISION_ORDER) {
      return F.NIL;
    }
    if (!denMap.values().stream().allMatch(IExpr::isRational)
        || !numMap.values().stream().allMatch(IExpr::isRational)) {
      // symbolic coefficients keep the closed forms of the partial fractions
      return F.NIL;
    }
    final int last = (int) top;
    // den = x^v*(q0 + q1*x + ...)
    final IRational q0 = (IRational) denMap.get(v);
    final int[] shifts = new int[denMap.size()];
    final IRational[] qs = new IRational[denMap.size()];
    int size = 0;
    for (Map.Entry<Integer, IExpr> entry : denMap.entrySet()) {
      int j = entry.getKey() - v;
      if (j > 0 && j <= last) {
        shifts[size] = j;
        qs[size++] = (IRational) entry.getValue();
      }
    }
    int maxShift = 0;
    for (int i = 0; i < size; i++) {
      maxShift = Math.max(maxShift, shifts[i]);
    }
    // only the last maxShift coefficients are needed for the next one
    final int window = maxShift + 1;
    final IRational[] c = new IRational[window];
    IRational ck = F.C0;
    for (int k = 0; k <= last; k++) {
      if ((k & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      IRational sum = (IRational) numMap.getOrDefault(k, F.C0);
      for (int i = 0; i < size; i++) {
        if (shifts[i] <= k) {
          sum = subtractProduct(sum, qs[i], c[(k - shifts[i]) % window]);
        }
      }
      ck = q0.isOne() ? sum : sum.divideBy(q0);
      c[k % window] = ck;
    }
    return ck;
  }

  /**
   * The coefficient of <code>x^(last-v)</code> in <code>num/den</code> by power series division:
   * <code>den = x^v*(q0 + q1*x + ...)</code> with <code>q0 != 0</code>.
   *
   * @param num the coefficients of the numerator up to the degree <code>last</code>
   * @param den the coefficients of the denominator up to the degree <code>last+v</code>
   */
  private static IRational divisionCoefficient(IRational[] num, IRational[] den, int v,
      int last, EvalEngine engine) {
    final IRational q0 = den[v];
    int[] shifts = new int[last + 1];
    int size = 0;
    for (int j = 1; j <= last && v + j < den.length; j++) {
      if (!den[v + j].isZero()) {
        shifts[size++] = j;
      }
    }
    // only the last shifts[size-1] coefficients are needed for the next one
    final int window = (size == 0 ? 0 : shifts[size - 1]) + 1;
    final IRational[] c = new IRational[window];
    IRational ck = F.C0;
    for (int k = 0; k <= last; k++) {
      if ((k & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      IRational sum = k < num.length ? num[k] : F.C0;
      for (int i = 0; i < size && shifts[i] <= k; i++) {
        sum = subtractProduct(sum, den[v + shifts[i]], c[(k - shifts[i]) % window]);
      }
      ck = q0.isOne() ? sum : sum.divideBy(q0);
      c[k % window] = ck;
    }
    return ck;
  }

  /** <code>sum - q*c</code> without a multiplication by <code>1</code> or <code>-1</code>. */
  private static IRational subtractProduct(IRational sum, IRational q, IRational c) {
    if (q.isOne()) {
      return sum.subtract(c);
    }
    if (q.isMinusOne()) {
      return sum.add(c);
    }
    return sum.subtract(q.multiply(c));
  }

  /**
   * The coefficients of the polynomial <code>poly</code> in <code>x</code> up to the degree
   * <code>top</code>. The factors of a product and the base of a power are expanded on their own
   * and multiplied with every term above <code>top</code> dropped.
   *
   * @return <code>null</code> if <code>poly</code> is no polynomial in <code>x</code> with
   *         rational coefficients, or a part of it is too large to expand
   */
  private static IRational[] truncatedCoefficients(IExpr poly, IExpr x, int top,
      EvalEngine engine) {
    if (poly.isFree(x)) {
      if (!poly.isRational()) {
        return null;
      }
      IRational[] result = zeroCoefficients(top);
      result[0] = (IRational) poly;
      return result;
    }
    if (poly.isTimes()) {
      IRational[] result = null;
      for (IExpr factor : (IAST) poly) {
        IRational[] coefficients = truncatedCoefficients(factor, x, top, engine);
        if (coefficients == null) {
          return null;
        }
        result = result == null ? coefficients
            : multiplyTruncated(result, coefficients, top, engine);
      }
      return result;
    }
    if (poly.isPower() && poly.exponent().isInteger() && poly.exponent().isPositive()) {
      IRational[] base = truncatedCoefficients(poly.base(), x, top, engine);
      if (base == null) {
        return null;
      }
      return powerTruncated(base, ((IInteger) poly.exponent()).toBigNumerator(), top, engine);
    }
    if (termEstimate(poly, x) > MAX_DIVISION_TERMS) {
      return null;
    }
    Map<Integer, IExpr> map = sparseCoefficients(engine.evaluate(F.Expand(poly)), x);
    if (map == null) {
      return null;
    }
    IRational[] result = zeroCoefficients(top);
    for (Map.Entry<Integer, IExpr> entry : map.entrySet()) {
      if (!entry.getValue().isRational()) {
        return null;
      }
      int k = entry.getKey();
      if (k <= top) {
        result[k] = (IRational) entry.getValue();
      }
    }
    return result;
  }

  /** The largest order computed by {@link #truncatedSeriesCoefficient}. */
  private static final int MAX_TRUNCATED_SERIES_ORDER = 5_000;

  /**
   * The coefficient of <code>x^n</code> in the power series of <code>function</code> at
   * <code>0</code>, for a sum, product or integer power of rational functions with rational
   * coefficients which has no pole at <code>0</code>, like
   * <code>(1+x^2/(1-x))*(1+x^4/(1-x^2))</code>. The series of the parts are computed up to the
   * degree <code>n</code> only.
   *
   * @return {@link F#NIL} if <code>function</code> isn't of this form
   */
  private static @AllowNIL IExpr truncatedSeriesCoefficient(IExpr function, IExpr x, int n,
      EvalEngine engine) {
    if (n < 0 || n > MAX_TRUNCATED_SERIES_ORDER || !function.has(
        p -> p.isPower() && p.exponent().isNegative() && !p.base().isFree(x), true)) {
      return F.NIL;
    }
    IRational[] series = truncatedSeries(function, x, n, engine);
    return series == null ? F.NIL : series[n];
  }

  /**
   * The coefficients of the power series at <code>0</code> of a rational function
   * <code>f</code> of <code>x</code> with rational coefficients, up to the degree
   * <code>top</code>: sums, products and integer powers are multiplied out truncated at that
   * degree, so the degree of the unexpanded numerator and denominator doesn't matter.
   *
   * @return <code>null</code> if <code>f</code> isn't of this form, a denominator of it vanishes
   *         at <code>0</code>, or <code>top</code> is negative or larger than
   *         {@link #MAX_TRUNCATED_SERIES_ORDER}
   */
  public static IRational[] truncatedPowerSeries(IExpr f, IExpr x, int top, EvalEngine engine) {
    if (top < 0 || top > MAX_TRUNCATED_SERIES_ORDER) {
      return null;
    }
    return truncatedSeries(f, x, top, engine);
  }

  /**
   * The coefficients of the power series of <code>f</code> at <code>0</code> up to the degree
   * <code>top</code>; see {@link #truncatedSeriesCoefficient(IExpr, IExpr, int, EvalEngine)}.
   *
   * @return <code>null</code> if <code>f</code> isn't a rational function of <code>x</code> with
   *         rational coefficients or a denominator of it vanishes at <code>0</code>
   */
  private static IRational[] truncatedSeries(IExpr f, IExpr x, int top, EvalEngine engine) {
    if (f.isPlus()) {
      IRational[] result = zeroCoefficients(top);
      for (IExpr term : (IAST) f) {
        IRational[] series = truncatedSeries(term, x, top, engine);
        if (series == null) {
          return null;
        }
        for (int i = 0; i <= top; i++) {
          if (!series[i].isZero()) {
            result[i] = result[i].add(series[i]);
          }
        }
      }
      return result;
    }
    if (f.isTimes()) {
      IRational[] result = null;
      for (IExpr factor : (IAST) f) {
        IRational[] series = truncatedSeries(factor, x, top, engine);
        if (series == null) {
          return null;
        }
        result = result == null ? series : multiplyTruncated(result, series, top, engine);
      }
      return result;
    }
    if (f.isPower() && f.exponent().isInteger() && !f.base().isFree(x)) {
      final java.math.BigInteger e = ((IInteger) f.exponent()).toBigNumerator();
      if (e.signum() == 0) {
        return null;
      }
      IRational[] base = truncatedSeries(f.base(), x, top, engine);
      if (base == null) {
        return null;
      }
      if (e.signum() < 0) {
        base = inverseTruncated(base, top, engine);
        if (base == null) {
          return null;
        }
      }
      return powerTruncated(base, e.abs(), top, engine);
    }
    if (f.isFree(x) || f.equals(x)) {
      return truncatedCoefficients(f, x, top, engine);
    }
    return null;
  }

  /**
   * The coefficients of <code>a^e</code> up to the degree <code>top</code> for a positive
   * exponent <code>e</code> of any size, by repeated squaring over its bits.
   */
  private static IRational[] powerTruncated(IRational[] a, java.math.BigInteger e, int top,
      EvalEngine engine) {
    IRational[] base = a;
    IRational[] result = null;
    final int bits = e.bitLength();
    for (int bit = 0; bit < bits; bit++) {
      if (e.testBit(bit)) {
        result = result == null ? base : multiplyTruncated(result, base, top, engine);
      }
      if (bit + 1 < bits) {
        base = multiplyTruncated(base, base, top, engine);
      }
    }
    return result;
  }

  /**
   * The coefficients of <code>1/a</code> up to the degree <code>top</code>.
   *
   * @return <code>null</code> if the constant term of <code>a</code> is <code>0</code>
   */
  private static IRational[] inverseTruncated(IRational[] a, int top, EvalEngine engine) {
    if (a[0].isZero()) {
      return null;
    }
    final IRational a0 = a[0];
    int[] shifts = new int[top + 1];
    int size = 0;
    for (int j = 1; j <= top; j++) {
      if (!a[j].isZero()) {
        shifts[size++] = j;
      }
    }
    IRational[] b = new IRational[top + 1];
    b[0] = F.C1.divideBy(a0);
    for (int k = 1; k <= top; k++) {
      if ((k & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      IRational sum = F.C0;
      for (int i = 0; i < size && shifts[i] <= k; i++) {
        sum = sum.subtract(a[shifts[i]].multiply(b[k - shifts[i]]));
      }
      b[k] = sum.divideBy(a0);
    }
    return b;
  }

  private static IRational[] zeroCoefficients(int top) {
    IRational[] result = new IRational[top + 1];
    java.util.Arrays.fill(result, F.C0);
    return result;
  }

  /** The product of two coefficient arrays with the terms above the degree <code>top</code> dropped. */
  private static IRational[] multiplyTruncated(IRational[] a, IRational[] b, int top,
      EvalEngine engine) {
    IRational[] result = zeroCoefficients(top);
    for (int i = 0; i <= top; i++) {
      if ((i & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      if (a[i].isZero()) {
        continue;
      }
      for (int j = 0; i + j <= top; j++) {
        if (!b[j].isZero()) {
          result[i + j] = result[i + j].add(a[i].multiply(b[j]));
        }
      }
    }
    return result;
  }

  /**
   * The exponents and coefficients of the expanded polynomial <code>poly</code> in
   * <code>x</code>, or <code>null</code> if an exponent is no non-negative machine integer.
   */
  private static Map<Integer, IExpr> sparseCoefficients(IExpr poly, IExpr x) {
    Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
    IASTAppendable rest = F.ListAlloc(4);
    try {
      ExprPolynomialRing.create(poly, x, coefficientMap, rest);
    } catch (ArithmeticException ae) {
      return null;
    }
    if (rest.argSize() > 0) {
      return null;
    }
    Map<Integer, IExpr> result = new HashMap<Integer, IExpr>();
    for (Map.Entry<IExpr, IExpr> entry : coefficientMap.entrySet()) {
      int exponent = entry.getKey().toIntDefault();
      if (exponent < 0) {
        return null;
      }
      if (!entry.getValue().isZero()) {
        result.put(exponent, entry.getValue());
      }
    }
    return result;
  }

  /**
   * A lower bound of the order of the polynomial <code>poly</code> in <code>x</code> at
   * <code>0</code>, or <code>-1</code>.
   */
  private static int lowerOrder(IExpr poly, IExpr x) {
    if (poly.equals(x)) {
      return 1;
    }
    if (poly.isFree(x)) {
      return 0;
    }
    if (poly.isTimes()) {
      long sum = 0;
      for (IExpr factor : (IAST) poly) {
        int order = lowerOrder(factor, x);
        if (order < 0) {
          return -1;
        }
        sum += order;
      }
      return sum > Integer.MAX_VALUE ? -1 : (int) sum;
    }
    if (poly.isPlus()) {
      int min = Integer.MAX_VALUE;
      for (IExpr term : (IAST) poly) {
        int order = lowerOrder(term, x);
        if (order < 0) {
          return -1;
        }
        min = Math.min(min, order);
      }
      return min;
    }
    if (poly.isPower() && poly.exponent().isInteger() && !poly.exponent().isNegative()) {
      int order = lowerOrder(poly.base(), x);
      return powerOrder(order, (IInteger) poly.exponent());
    }
    return -1;
  }

  /**
   * The order <code>e*order</code> of a power with the non-negative exponent <code>e</code> of a
   * base of the order <code>order</code>; <code>-1</code> if the base order is unknown or the
   * product is beyond the int range. A base of order <code>0</code> gives <code>0</code> for an
   * exponent of any size.
   */
  private static int powerOrder(int order, IInteger e) {
    if (order <= 0) {
      return order;
    }
    long exponent = e.toLongDefault();
    if (exponent < 0L || exponent > Integer.MAX_VALUE) {
      return -1;
    }
    long product = exponent * order;
    return product > Integer.MAX_VALUE ? -1 : (int) product;
  }

  /**
   * The order of the polynomial <code>poly</code> in <code>x</code> at <code>0</code>, if it is a
   * product of powers of <code>x</code> and of factors which don't vanish at <code>0</code>,
   * otherwise <code>-1</code>.
   */
  private static int exactOrder(IExpr poly, IExpr x, EvalEngine engine) {
    if (poly.equals(x)) {
      return 1;
    }
    if (poly.isTimes()) {
      long sum = 0;
      for (IExpr factor : (IAST) poly) {
        int order = exactOrder(factor, x, engine);
        if (order < 0) {
          return -1;
        }
        sum += order;
      }
      return sum > Integer.MAX_VALUE ? -1 : (int) sum;
    }
    if (poly.isPower() && poly.exponent().isInteger() && poly.exponent().isPositive()) {
      int order = exactOrder(poly.base(), x, engine);
      return powerOrder(order, (IInteger) poly.exponent());
    }
    IExpr atZero = engine.evaluate(F.subst(poly, x, F.C0));
    return atZero.isNumber() && !atZero.isZero() ? 0 : -1;
  }

  /**
   * An upper bound of the number of terms of the expanded polynomial <code>poly</code>, capped
   * near <code>Long.MAX_VALUE</code>.
   */
  private static long termEstimate(IExpr poly, IExpr x) {
    if (poly.isFree(x) || !poly.isAST()) {
      return 1L;
    }
    if (poly.isPlus()) {
      long sum = 0L;
      for (IExpr term : (IAST) poly) {
        sum = saturatedAdd(sum, termEstimate(term, x));
      }
      return sum;
    }
    if (poly.isTimes()) {
      long product = 1L;
      for (IExpr factor : (IAST) poly) {
        product = saturatedMultiply(product, termEstimate(factor, x));
      }
      return product;
    }
    if (poly.isPower() && poly.exponent().isInteger()) {
      long base = termEstimate(poly.base(), x);
      if (base <= 1L) {
        return 1L;
      }
      if (base > MAX_DIVISION_TERMS) {
        // a positive power has at least as many terms as its base
        return Long.MAX_VALUE;
      }
      int e = poly.exponent().toIntDefault();
      if (e < 0) {
        return Long.MAX_VALUE;
      }
      // the number of monomials of degree e in base variables: Binomial(e+base-1, base-1)
      double count = 1.0;
      for (long i = 1; i < base && count < 1e18; i++) {
        count = count * (e + i) / i;
      }
      return count >= 1e18 ? Long.MAX_VALUE : Math.round(count);
    }
    return 1L;
  }

  private static long saturatedAdd(long a, long b) {
    long sum = a + b;
    return sum < 0L ? Long.MAX_VALUE : sum;
  }

  private static long saturatedMultiply(long a, long b) {
    if (a != 0L && b > Long.MAX_VALUE / a) {
      return Long.MAX_VALUE;
    }
    return a * b;
  }
}
