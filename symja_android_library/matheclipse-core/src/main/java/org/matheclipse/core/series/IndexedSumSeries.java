package org.matheclipse.core.series;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import jakarta.annotation.Nullable;

/**
 * The power series at <code>x = 0</code> of a sum <code>Sum(f(k, x), {k, a, b})</code> whose
 * terms vanish to an order which grows with <code>k</code>, like the generating functions
 * <code>Sum(x^(k^2)/(1-x)^k, {k, 0, Infinity})</code> or
 * <code>Sum(x^k/(1-x^k), {k, 1, Infinity})</code>.
 *
 * <p>
 * A lower bound of the order of the term is derived from its structure as a minimum of
 * polynomials in <code>k</code>: <code>x^p(k)</code> has the order <code>p(k)</code>, a factor free
 * of <code>x</code> the order <code>0</code>, a power of a unit (an expression which doesn't vanish
 * at <code>x = 0</code> for every <code>k</code>) the order <code>0</code>. Once every polynomial
 * exceeds the expansion order <code>n</code> for all larger <code>k</code>, the remaining terms are
 * <code>O(x^(n+1))</code>, so only the terms before are expanded and added.
 */
public final class IndexedSumSeries {

  /** The most polynomials in the minimum describing a lower bound. */
  private static final int MAX_BOUNDS = 16;

  /** The most terms which are expanded. */
  private static final long MAX_TERMS = 10000L;

  /**
   * The most leading terms which are added one by one because a factor isn't a unit for them,
   * like <code>QPochhammer(a, q, k)</code> for <code>k &lt; 0</code>.
   */
  private static final long MAX_SHIFT = 8L;

  /** The largest distance of the first index beyond the order from the lower summation limit. */
  private static final long MAX_SEARCH = 1L << 20;

  private IndexedSumSeries() {}

  /**
   * The series of <code>sum</code> at <code>x0 == 0</code> up to the order <code>n</code>.
   *
   * @param sum a <code>Sum(f, {k, a, b})</code> with an integer <code>a</code> and an integer or
   *        infinite <code>b</code>
   * @return <code>null</code> if the orders of the terms can't be bounded
   */
  @Nullable
  public static ASTSeriesData sumSeries(IAST sum, IExpr x, IExpr x0, int n, int direction,
      EvalEngine engine) {
    if (!x0.isZero() || n < 0 || !sum.isAST(S.Sum, 3) || !sum.arg2().isList()) {
      return null;
    }
    IAST iterator = (IAST) sum.arg2();
    IExpr index;
    IExpr lower;
    IExpr upper;
    if (iterator.isList2()) {
      index = iterator.arg1();
      lower = F.C1;
      upper = iterator.arg2();
    } else if (iterator.isList3()) {
      index = iterator.arg1();
      lower = iterator.arg2();
      upper = iterator.arg3();
    } else {
      return null;
    }
    if (!(index instanceof ISymbol) || index.isBuiltInSymbol() || index.equals(x)) {
      return null;
    }
    if (lower.isNegativeInfinity() && (upper.isInfinity() || upper.isInteger())) {
      // Sum(f(k), {k, -Infinity, b}) == Sum(f(-k), {k, -b, Infinity}), split at 0 for b == Infinity
      IExpr reflected = engine.evaluate(F.subst(sum.arg1(), index, F.Negate(index)));
      if (upper.isInteger()) {
        return sumSeries(F.Sum(reflected, F.list(index, upper.negate(), F.CInfinity)), x, x0, n,
            direction, engine);
      }
      ASTSeriesData nonNegative =
          sumSeries(F.Sum(sum.arg1(), F.list(index, F.C0, F.CInfinity)), x, x0, n, direction,
              engine);
      ASTSeriesData negative = nonNegative == null ? null
          : sumSeries(F.Sum(reflected, F.list(index, F.C1, F.CInfinity)), x, x0, n, direction,
              engine);
      return negative == null ? null : nonNegative.plusPS(negative);
    }
    if (!lower.isInteger()) {
      return null;
    }
    final boolean infinite = upper.isInfinity();
    if (!infinite && !upper.isInteger()) {
      return null;
    }
    long from = lower.toLongDefault();
    if (from == Long.MIN_VALUE || Math.abs(from) > Integer.MAX_VALUE) {
      return null;
    }
    ISymbol k = (ISymbol) index;
    IExpr summand = sum.arg1();
    long start = from;
    List<IExpr> bounds = lowerBounds(summand, x, k, start, n, direction, engine);
    if (bounds == null && summand.has(y -> y.isAST(S.QPochhammer, 4) || y.isAST(S.Product), true)) {
      // a factor like QPochhammer(a, q, k-2) is a unit only where its count isn't negative: the
      // terms before are added one by one
      for (long later = from + 1; bounds == null && later <= from + MAX_SHIFT; later++) {
        engine.checkTimeLimit();
        start = later;
        bounds = lowerBounds(summand, x, k, start, n, direction, engine);
      }
    }
    if (bounds == null) {
      return null;
    }
    long stop = start;
    for (IExpr bound : bounds) {
      long beyond = firstIndexBeyond(bound, k, start, n + 1, engine);
      if (beyond == Long.MIN_VALUE) {
        return null;
      }
      stop = Math.max(stop, beyond);
    }
    long last = stop - 1;
    if (!infinite) {
      long upperValue = upper.toLongDefault();
      if (upperValue == Long.MIN_VALUE) {
        return null;
      }
      last = Math.min(last, upperValue);
    }
    if (last - from + 1 > MAX_TERMS) {
      return null;
    }
    ASTSeriesData result = ASTSeriesData.seriesDataRecursive(F.C0, x, x0, n, direction, engine);
    if (result == null) {
      return null;
    }
    for (long i = from; i <= last; i++) {
      engine.checkTimeLimit();
      IExpr term = engine.evaluate(F.subst(summand, k, F.ZZ(i)));
      if (!term.isSpecialsFree()) {
        // a term like 1/QPochhammer(x, x, -1) == 1/0
        return null;
      }
      ASTSeriesData termSeries =
          ASTSeriesData.seriesDataRecursive(term, x, x0, n, direction, engine);
      if (termSeries == null) {
        return null;
      }
      result = result.plusPS(termSeries);
    }
    return result;
  }

  /**
   * Test if the summand of <code>sum</code> has a power of an expression in <code>x</code> (which
   * is no unit) whose exponent depends on the summation index <code>k</code>, like
   * <code>x^(k^2)</code> or <code>(1-x^k)^(-1)</code>. The series of such a term depends on the
   * value of <code>k</code> and can't be computed with a symbolic <code>k</code>.
   */
  public static boolean hasIndexedPower(IAST sum, IExpr x, int n, int direction,
      EvalEngine engine) {
    if (!sum.isAST(S.Sum, 3) || !sum.arg2().isList() || ((IAST) sum.arg2()).argSize() < 2) {
      return false;
    }
    IExpr k = sum.arg2().first();
    IExpr summand = sum.arg1();
    if (!(k instanceof ISymbol) || summand.isFree(x)) {
      return false;
    }
    return summand.has(y -> {
      if (y.isPower()) {
        return !y.base().isFree(x) && !y.exponent().isFree(k)
            && !isUnit(y.base(), x, (ISymbol) k, 0, n, direction, engine);
      }
      return y.isAST(S.QPochhammer) && !y.isFree(x) && !y.isFree(k);
    }, true);
  }

  /**
   * Lower bounds of the order of <code>expr</code> at <code>x = 0</code> for all integers
   * <code>k &gt;= from</code>: the order is at least the minimum of the returned polynomials in
   * <code>k</code>.
   *
   * @return <code>null</code> if no bound is known
   */
  @Nullable
  private static List<IExpr> lowerBounds(IExpr expr, IExpr x, ISymbol k, long from, int n,
      int direction, EvalEngine engine) {
    if (expr.isFree(x)) {
      return single(F.C0);
    }
    if (expr.equals(x)) {
      return single(F.C1);
    }
    if (expr.isFree(k)) {
      int order = leadingOrder(expr, x, n, direction, engine);
      return order == Integer.MIN_VALUE ? null : single(F.ZZ(order));
    }
    if (expr.isTimes()) {
      List<IExpr> result = single(F.C0);
      for (IExpr factor : (IAST) expr) {
        List<IExpr> factorBounds = lowerBounds(factor, x, k, from, n, direction, engine);
        if (factorBounds == null || result.size() * factorBounds.size() > MAX_BOUNDS) {
          return null;
        }
        List<IExpr> sums = new ArrayList<IExpr>(result.size() * factorBounds.size());
        for (IExpr a : result) {
          for (IExpr b : factorBounds) {
            sums.add(engine.evaluate(F.Plus(a, b)));
          }
        }
        result = sums;
      }
      return result;
    }
    if (expr.isPlus()) {
      List<IExpr> result = new ArrayList<IExpr>();
      for (IExpr term : (IAST) expr) {
        List<IExpr> termBounds = lowerBounds(term, x, k, from, n, direction, engine);
        if (termBounds == null || result.size() + termBounds.size() > MAX_BOUNDS) {
          return null;
        }
        result.addAll(termBounds);
      }
      return result;
    }
    if (expr.isPower()) {
      IExpr base = expr.base();
      IExpr exponent = expr.exponent();
      if (!exponent.isFree(x)) {
        return null;
      }
      if (base.equals(x)) {
        return exponent.isPolynomial(k) ? single(exponent) : null;
      }
      if (exponent.isInteger() && exponent.isPositive()) {
        List<IExpr> baseBounds = lowerBounds(base, x, k, from, n, direction, engine);
        if (baseBounds == null) {
          return null;
        }
        List<IExpr> result = new ArrayList<IExpr>(baseBounds.size());
        for (IExpr bound : baseBounds) {
          result.add(engine.evaluate(F.Times(exponent, bound)));
        }
        return result;
      }
      return isUnit(base, x, k, from, n, direction, engine) ? single(F.C0) : null;
    }
    if ((expr.isAST(S.QPochhammer, 4) || expr.isAST(S.Product, 3))
        && isUnit(expr, x, k, from, n, direction, engine)) {
      return single(F.C0);
    }
    return null;
  }

  /**
   * Test if every lower bound of the order of <code>expr</code> is at least <code>minimum</code>
   * for all <code>k &gt;= from</code>.
   */
  private static boolean positiveFrom(IExpr expr, IExpr x, ISymbol k, long from, int minimum,
      int n, int direction, EvalEngine engine) {
    List<IExpr> bounds = lowerBounds(expr, x, k, from, n, direction, engine);
    if (bounds == null) {
      return false;
    }
    for (IExpr bound : bounds) {
      if (!isAtLeastFrom(bound, k, from, minimum, engine)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if <code>u</code> has the order <code>0</code> at <code>x = 0</code> for all integers
   * <code>k &gt;= from</code>: a nonzero number plus terms which vanish there.
   */
  private static boolean isUnit(IExpr u, IExpr x, ISymbol k, long from, int n, int direction,
      EvalEngine engine) {
    if (u.isFree(x)) {
      return false;
    }
    if (u.isFree(k)) {
      return leadingOrder(u, x, n, direction, engine) == 0;
    }
    if (u.isAST(S.QPochhammer, 4)) {
      // Product(1 - a*q^i, {i, 0, m-1}): units if a vanishes, q doesn't have a pole and the count m
      // isn't negative (then the q-Pochhammer symbol is the reciprocal of such a product)
      return ((IAST) u).arg3().isFree(x) && isAtLeastFrom(((IAST) u).arg3(), k, from, 0, engine)
          && positiveFrom(u.first(), x, k, from, 1, n, direction, engine)
          && positiveFrom(u.second(), x, k, from, 0, n, direction, engine);
    }
    if (u.isAST(S.Product, 3)) {
      return isUnitProduct((IAST) u, x, k, from, n, direction, engine);
    }
    if (u.isTimes()) {
      for (IExpr factor : (IAST) u) {
        if (!factor.isFree(x) && !isUnit(factor, x, k, from, n, direction, engine)) {
          return false;
        }
      }
      return true;
    }
    if (u.isPower()) {
      return u.exponent().isFree(x) && isUnit(u.base(), x, k, from, n, direction, engine);
    }
    if (!u.isPlus()) {
      return false;
    }
    IExpr constant = F.C0;
    for (IExpr term : (IAST) u) {
      if (term.isFree(x)) {
        if (!term.isNumber()) {
          return false;
        }
        constant = constant.plus(term);
      } else if (!positiveFrom(term, x, k, from, 1, n, direction, engine)) {
        return false;
      }
    }
    return constant.isNumber() && !constant.isZero();
  }

  /**
   * Test if <code>Product(f, {j, j0, m})</code> is a unit: every factor <code>f</code> is a unit
   * for <code>j &gt;= j0</code>, <code>m</code> is free of <code>x</code> and the range isn't
   * negative (<code>m &gt;= j0 - 1</code>) for the summation indices <code>k &gt;= from</code>.
   */
  private static boolean isUnitProduct(IAST product, IExpr x, ISymbol k, long from, int n,
      int direction, EvalEngine engine) {
    if (!product.arg2().isList3()) {
      return false;
    }
    IAST productIterator = (IAST) product.arg2();
    IExpr j = productIterator.arg1();
    IExpr j0 = productIterator.arg2();
    if (!(j instanceof ISymbol) || j.isBuiltInSymbol() || j.equals(x) || j.equals(k)
        || !j0.isInteger() || !productIterator.arg3().isFree(x)) {
      return false;
    }
    long jFrom = j0.toLongDefault();
    return jFrom != Long.MIN_VALUE
        && isAtLeastFrom(productIterator.arg3(), k, from, jFrom - 1, engine)
        && isUnit(product.arg1(), x, (ISymbol) j, jFrom, n, direction, engine);
  }

  /**
   * The order of the first nonzero term of the series of <code>expr</code> (which is free of the
   * summation index), or the truncation order of its series if it vanishes up to there.
   *
   * @return {@link Integer#MIN_VALUE} if the series isn't a power series
   */
  private static int leadingOrder(IExpr expr, IExpr x, int n, int direction, EvalEngine engine) {
    ASTSeriesData series = ASTSeriesData.seriesDataRecursive(expr, x, F.C0, n, direction, engine);
    if (series == null || series.puiseuxDenominator() != 1) {
      return Integer.MIN_VALUE;
    }
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      if (!series.coefficient(i).isZero()) {
        return i;
      }
    }
    // only the computed terms are known to vanish
    return series.truncateOrder();
  }

  /**
   * Test if the polynomial <code>p(k) &gt;= minimum</code> for all integers
   * <code>k &gt;= from</code>: the coefficients of <code>p(from + t) - minimum</code> are
   * nonnegative rational numbers.
   */
  private static boolean isAtLeastFrom(IExpr p, ISymbol k, long from, long minimum,
      EvalEngine engine) {
    if (p.isFree(k)) {
      return p.isRational() && !p.minus(F.ZZ(minimum)).isNegative();
    }
    ISymbol t = F.Dummy("t");
    IExpr shifted = engine.evaluate(F.Expand(
        F.Subtract(F.subst(p, k, F.Plus(F.ZZ(from), t)), F.ZZ(minimum))));
    IExpr coefficients = engine.evaluate(F.CoefficientList(shifted, t));
    if (!coefficients.isList()) {
      return false;
    }
    for (IExpr c : (IAST) coefficients) {
      if (!c.isRational() || c.isNegative()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The smallest index <code>K &gt;= from</code> with <code>p(k) &gt;= minimum</code> for all
   * <code>k &gt;= K</code>, as shown by {@link #isAtLeastFrom(IExpr, ISymbol, long, long, EvalEngine)}.
   *
   * @return {@link Long#MIN_VALUE} if there is none near <code>from</code>
   */
  private static long firstIndexBeyond(IExpr p, ISymbol k, long from, long minimum,
      EvalEngine engine) {
    if (isAtLeastFrom(p, k, from, minimum, engine)) {
      return from;
    }
    if (p.isFree(k)) {
      return Long.MIN_VALUE;
    }
    // the test holds for every index after the first one where it holds: search by doubling, then
    // bisect
    long failing = from;
    long step = 1;
    while (!isAtLeastFrom(p, k, from + step, minimum, engine)) {
      engine.checkTimeLimit();
      failing = from + step;
      step *= 2;
      if (step > MAX_SEARCH) {
        return Long.MIN_VALUE;
      }
    }
    long holding = from + step;
    while (holding - failing > 1) {
      long middle = failing + (holding - failing) / 2;
      if (isAtLeastFrom(p, k, middle, minimum, engine)) {
        holding = middle;
      } else {
        failing = middle;
      }
    }
    return holding;
  }

  private static List<IExpr> single(IExpr bound) {
    List<IExpr> result = new ArrayList<IExpr>(1);
    result.add(bound);
    return result;
  }
}
