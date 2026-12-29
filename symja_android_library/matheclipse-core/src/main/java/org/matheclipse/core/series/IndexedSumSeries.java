package org.matheclipse.core.series;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import jakarta.annotation.Nullable;

/**
 * The power series at <code>x = 0</code> of a sum <code>Sum(f(k, x), {k, a, b})</code> whose
 * terms vanish to an order which grows with <code>k</code>, like the generating functions
 * <code>Sum(x^(k^2)/(1-x)^k, {k, 0, Infinity})</code> or
 * <code>Sum(E^(x^k/(1-x))-1, {k, 1, Infinity})</code>, and of a product
 * <code>Product(f(k, x), {k, a, b})</code> whose factors are <code>1</code> up to such an order,
 * like <code>Product((1-x^k)^2/(1-3*x^k+x^(2*k)), {k, 1, Infinity})</code>.
 *
 * <p>
 * The summand is split into its value at <code>x = 0</code> and a lower bound of the order of the
 * remaining terms. The bound is derived from the structure of the summand as a minimum of
 * polynomials in <code>k</code>: <code>x^p(k)</code> has the order <code>p(k)</code>, a function
 * which is analytic at the value <code>c</code> of its argument <code>c + u</code> differs from its
 * value at <code>c</code> by a term of at least the order of <code>u</code>. Once every polynomial
 * exceeds the expansion order <code>n</code> for all larger <code>k</code>, the remaining terms are
 * <code>O(x^(n+1))</code>, so only the terms before are expanded and added.
 */
public final class IndexedSumSeries {

  /** The most polynomials in the minimum describing a lower bound. */
  private static final int MAX_BOUNDS = 16;

  /** The most terms which are expanded. */
  private static final long MAX_TERMS = 10000L;

  /**
   * The most leading terms which are added one by one because the structure of the term only
   * determines its order for larger indices, like <code>QPochhammer(a, q, k)</code> for
   * <code>k &lt; 0</code> or <code>E^(x^k)-1</code> for <code>k == 0</code>.
   */
  private static final long MAX_SHIFT = 8L;

  /** The largest distance of the first index beyond the order from the lower summation limit. */
  private static final long MAX_SEARCH = 1L << 20;

  /** The largest exponent of a power in a lower bound: enough for every order of a series. */
  private static final int MAX_BOUND_EXPONENT = 100;

  /** The largest index of a prime number in a lower bound. */
  private static final long MAX_PRIME_INDEX = 10000L;

  /** The limit in milliseconds for the closed form of a product of constants. */
  private static final long PRODUCT_LIMIT = 1000L;

  /**
   * An expression as the sum of its value at <code>x = 0</code> and of terms whose order is at
   * least the minimum of <code>bounds</code>, for all indices <code>k</code> from the start index.
   * If <code>constant</code> isn't <code>0</code>, all bounds are at least <code>1</code>. An empty
   * list of bounds means that there are no further terms.
   */
  private static final class Split {
    final IExpr constant;
    final List<IExpr> bounds;

    Split(IExpr constant, List<IExpr> bounds) {
      this.constant = constant;
      this.bounds = bounds;
    }

    /** Lower bounds of the order of the whole expression. */
    List<IExpr> orderBounds() {
      if (constant.isZero()) {
        return bounds;
      }
      return single(F.C0);
    }
  }

  private final IExpr x;
  private final ISymbol k;
  private final int n;
  private final int direction;
  private final EvalEngine engine;

  /** The analysis for the index of the enclosing sum or product, <code>null</code> if none. */
  @Nullable
  private final IndexedSumSeries outer;

  /** Products of constants whose factors are all known to be nonzero. */
  private final Set<IExpr> nonZeroProducts = new HashSet<IExpr>();

  /** The splits of the subexpressions which are free of the index. */
  private final Map<IExpr, Split> indexFreeSplits = new HashMap<IExpr, Split>();

  /** The first index for which the splits have to hold. */
  private long from;

  /** A condition on a polynomial in the index failed: it may hold from a later index. */
  private boolean laterIndexMayHold;

  private IndexedSumSeries(IExpr x, ISymbol k, long from, int n, int direction,
      EvalEngine engine) {
    this(x, k, from, n, direction, engine, null);
  }

  private IndexedSumSeries(IExpr x, ISymbol k, long from, int n, int direction, EvalEngine engine,
      @Nullable IndexedSumSeries outer) {
    this.x = x;
    this.k = k;
    this.from = from;
    this.n = n;
    this.direction = direction;
    this.engine = engine;
    this.outer = outer;
  }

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
    return indexedSeries(sum, S.Sum, x, x0, n, n, direction, engine);
  }

  /**
   * The series of <code>product</code> at <code>x0 == 0</code> up to the order <code>n</code>.
   *
   * @param product a <code>Product(f, {k, a, b})</code> with an integer <code>a</code> and an
   *        integer or infinite <code>b</code>
   * @return <code>null</code> if the factors aren't <code>1</code> up to an order which grows with
   *         <code>k</code>
   */
  @Nullable
  public static ASTSeriesData productSeries(IAST product, IExpr x, IExpr x0, int n, int direction,
      EvalEngine engine) {
    return indexedSeries(product, S.Product, x, x0, n, n, direction, engine);
  }

  /**
   * The series of a sum or product up to the order <code>order</code>, from the series of its terms
   * up to the order <code>n &gt;= order</code>.
   */
  @Nullable
  private static ASTSeriesData indexedSeries(IAST ast, IBuiltInSymbol head, IExpr x, IExpr x0,
      int n, int order, int direction, EvalEngine engine) {
    if (!x0.isZero() || n < 0 || !ast.isAST(head, 3) || !ast.arg2().isList()) {
      return null;
    }
    final boolean isSum = head == S.Sum;
    IAST iterator = (IAST) ast.arg2();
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
      // with a new symbol without a value, the index may have one
      ISymbol j = F.Dummy("k");
      IExpr reflected = engine.evaluate(F.subst(ast.arg1(), index, F.Negate(j)));
      if (upper.isInteger()) {
        return indexedSeries(
            F.binaryAST2(head, reflected, F.list(j, upper.negate(), F.CInfinity)), head, x, x0, n,
            order, direction, engine);
      }
      IAST nonNegativePart = F.binaryAST2(head, ast.arg1(), F.list(index, F.C0, F.CInfinity));
      ASTSeriesData nonNegative =
          indexedSeries(nonNegativePart, head, x, x0, n, order, direction, engine);
      if (nonNegative == null) {
        return null;
      }
      IAST negativePart = F.binaryAST2(head, reflected, F.list(j, F.C1, F.CInfinity));
      if (isSum) {
        ASTSeriesData negative =
            indexedSeries(negativePart, head, x, x0, n, order, direction, engine);
        return negative == null ? null : nonNegative.plusPS(negative);
      }
      // the pole of one half lowers the order of the product: the other half is needed to a
      // higher one
      int higher = higherOrder(n, nonNegative);
      ASTSeriesData negative =
          indexedSeries(negativePart, head, x, x0, higher, higher, direction, engine);
      if (negative == null) {
        return null;
      }
      higher = higherOrder(n, negative);
      if (higher > n) {
        nonNegative =
            indexedSeries(nonNegativePart, head, x, x0, higher, higher, direction, engine);
        if (nonNegative == null) {
          return null;
        }
      }
      return nonNegative.timesPS(negative);
    }
    if (!lower.isInteger()) {
      return null;
    }
    final boolean infinite = upper.isInfinity();
    if (!infinite && !upper.isInteger()) {
      return null;
    }
    final long first = lower.toLongDefault();
    if (first == Long.MIN_VALUE || Math.abs(first) > Integer.MAX_VALUE) {
      return null;
    }
    // a new symbol without a value: the term is evaluated for a symbolic index
    ISymbol k = F.Dummy("k");
    IExpr term = F.subst(ast.arg1(), index, k);
    IndexedSumSeries analysis = new IndexedSumSeries(x, k, first, n, direction, engine);
    long stop = analysis.firstTermBeyond(term, isSum);
    // the terms before the first index where the bounds hold are added one by one
    for (long later = first + 1; stop == Long.MIN_VALUE && analysis.laterIndexMayHold
        && later <= first + MAX_SHIFT; later++) {
      engine.checkTimeLimit();
      analysis.from = later;
      analysis.laterIndexMayHold = false;
      stop = analysis.firstTermBeyond(term, isSum);
    }
    if (stop == Long.MIN_VALUE) {
      return null;
    }
    long last = stop - 1;
    if (!infinite) {
      long upperValue = upper.toLongDefault();
      if (upperValue == Long.MIN_VALUE) {
        return null;
      }
      last = Math.min(last, upperValue);
    }
    if (last - first + 1 > MAX_TERMS) {
      return null;
    }
    ASTSeriesData result =
        ASTSeriesData.seriesDataRecursive(isSum ? F.C0 : F.C1, x, x0, n, direction, engine);
    if (result == null) {
      return null;
    }
    long poleOrders = 0;
    for (long i = first; i <= last; i++) {
      engine.checkTimeLimit();
      IExpr value = engine.evaluate(F.subst(term, k, F.ZZ(i)));
      if (!isFiniteTerm(value, x)) {
        // a term like 1/QPochhammer(x, x, -1) == 1/0
        return null;
      }
      ASTSeriesData series =
          ASTSeriesData.seriesDataRecursive(value, x, x0, n, direction, engine);
      if (series != null && !value.isFreeAST(S.EllipticTheta)
          && series.truncateOrder() < (n + 1L) * series.puiseuxDenominator()) {
        // a factor q^(-1/4) of a theta function lowers the order of the product
        final int missing = Math.floorDiv(
            (n + 1) * series.puiseuxDenominator() - series.truncateOrder() - 1,
            series.puiseuxDenominator()) + 1;
        series =
            ASTSeriesData.seriesDataRecursive(value, x, x0, n + missing, direction, engine);
      }
      if (series == null) {
        return null;
      }
      if (isSum) {
        result = result.plusPS(series);
      } else {
        poleOrders -= Math.min(series.minExponent(), 0);
        result = result.timesPS(series);
      }
    }
    if (poleOrders > 0 && n == order) {
      // the poles of some factors lower the order: the other factors are needed to a higher one
      return n + poleOrders > Integer.MAX_VALUE / 2 ? null
          : indexedSeries(ast, head, x, x0, (int) (n + poleOrders), order, direction, engine);
    }
    return result;
  }

  /**
   * The order to which a series is needed, whose product with <code>factor</code> is needed to the
   * order <code>n</code>: larger than <code>n</code> if <code>factor</code> has a pole.
   */
  private static int higherOrder(int n, ASTSeriesData factor) {
    final int leading = Math.floorDiv(factor.minExponent(), factor.puiseuxDenominator());
    return leading >= 0 ? n : (int) Math.min(n - (long) leading, Integer.MAX_VALUE / 2);
  }

  /**
   * Test if the summand of <code>sum</code> (or the factor of a product) has a power of an
   * expression in <code>x</code> (which is no unit) whose exponent depends on the summation index
   * <code>k</code>, like <code>x^(k^2)</code> or <code>(1-x^k)^(-1)</code>. The series of such a
   * term depends on the value of <code>k</code> and can't be computed with a symbolic
   * <code>k</code>.
   */
  public static boolean hasIndexedPower(IAST sum, IExpr x, int n, int direction,
      EvalEngine engine) {
    if (!(sum.isAST(S.Sum, 3) || sum.isAST(S.Product, 3)) || !sum.arg2().isList()
        || ((IAST) sum.arg2()).argSize() < 2) {
      return false;
    }
    if (!(sum.arg2().first() instanceof ISymbol) || sum.arg1().isFree(x)) {
      return false;
    }
    // a new symbol without a value: the summand is evaluated for a symbolic index
    ISymbol k = F.Dummy("k");
    IExpr summand = F.subst(sum.arg1(), sum.arg2().first(), k);
    IndexedSumSeries analysis = new IndexedSumSeries(x, k, 0, n, direction, engine);
    return summand.has(y -> {
      if (y.isPower()) {
        return !y.base().isFree(x) && !y.exponent().isFree(k) && !analysis.isUnit(y.base());
      }
      return (y.isAST(S.QPochhammer) || y.isAST(S.EllipticTheta)) && !y.isFree(x)
          && !y.isFree(k);
    }, true);
  }

  /**
   * Test if <code>term</code> has no infinite or indeterminate part; the bound of an inner sum or
   * product may be infinite if its terms depend on <code>x</code>. Without <code>x</code> it is a
   * number which isn't known, and may diverge.
   */
  private static boolean isFiniteTerm(IExpr term, IExpr x) {
    IExpr result = term;
    while (true) {
      IExpr withoutRanges = result.replaceAll(
          y -> (y.isAST(S.Sum, 3) || y.isAST(S.Product, 3))
              && (!y.first().isFree(x) || y.second().isSpecialsFree()) ? y.first() : F.NIL);
      if (withoutRanges.isNIL()) {
        return result.isSpecialsFree();
      }
      result = withoutRanges;
    }
  }

  /**
   * The first index not less than {@link #from} with all following summands
   * <code>O(x^(n+1))</code>, or all following factors <code>1+O(x^(n+1))</code>.
   *
   * @return {@link Long#MIN_VALUE} if it isn't known
   */
  private long firstTermBeyond(IExpr term, boolean isSum) {
    Split split = split(term);
    if (split == null || !isSum && !split.constant.isOne()) {
      return Long.MIN_VALUE;
    }
    long result = from;
    for (IExpr bound : isSum ? split.orderBounds() : split.bounds) {
      long beyond = firstIndexBeyond(bound, n + 1);
      if (beyond == Long.MIN_VALUE) {
        return Long.MIN_VALUE;
      }
      result = Math.max(result, beyond);
    }
    return result;
  }

  /**
   * Split <code>expr</code> for all integers <code>k &gt;= from</code>.
   *
   * @return <code>null</code> if no bound is known
   */
  @Nullable
  private Split split(IExpr expr) {
    if (expr.isFree(x)) {
      return new Split(expr, new ArrayList<IExpr>(0));
    }
    if (expr.equals(x)) {
      return new Split(F.C0, single(F.C1));
    }
    if (expr.isFree(k)) {
      if (!indexFreeSplits.containsKey(expr)) {
        indexFreeSplits.put(expr, splitIndexFree(expr));
      }
      return indexFreeSplits.get(expr);
    }
    if (expr.isTimes()) {
      Split triangular = splitTriangularTheta((IAST) expr);
      return triangular != null ? triangular : splitTimes((IAST) expr);
    }
    if (expr.isAST(S.EllipticTheta, 4) && expr.second().isZero()
        && (expr.first().equals(F.C3) || expr.first().equals(F.C4))) {
      // 1 + 2*q + 2*q^4 + ... or with alternating signs
      Split q = split(((IAST) expr).arg3());
      return q != null && q.constant.isZero() && isPositiveOrder(q.bounds)
          ? new Split(F.C1, q.bounds)
          : null;
    }
    if (expr.isPlus()) {
      return splitPlus((IAST) expr);
    }
    if (expr.isPower()) {
      return splitPower(expr.base(), expr.exponent());
    }
    if (expr.isAST1()) {
      return splitFunction((IAST) expr);
    }
    if (expr.isAST(S.Binomial, 3) || expr.isAST(S.Pochhammer, 3)
        || expr.isAST(S.FactorialPower, 3)) {
      return splitFactorialPower((IAST) expr);
    }
    if (expr.isAST(S.QPochhammer, 4)) {
      return splitQPochhammer((IAST) expr);
    }
    if (expr.isAST(S.QPochhammer, 3)) {
      // Product(1 - a*q^i, {i, 0, Infinity}), where both arguments vanish
      Split q = split(expr.second());
      Split a = q == null ? null : split(expr.first());
      return a != null && a.constant.isZero() && isPositiveOrder(a.bounds) && q.constant.isZero()
          && isPositiveOrder(q.bounds) ? new Split(F.C1, a.bounds) : null;
    }
    if (expr.isAST(S.Sum, 3) || expr.isAST(S.Product, 3)) {
      // the arguments of the outer sum are held: a finite sum isn't added yet
      IExpr value = engine.evaluate(expr);
      if (value.topHead() != expr.topHead()) {
        return split(value);
      }
    }
    if (expr.isAST(S.Product, 3)) {
      return splitProduct((IAST) expr);
    }
    if (expr.isAST(S.Sum, 3)) {
      return splitSum((IAST) expr);
    }
    return null;
  }

  /** The split of an expression which is free of the index, from its series. */
  @Nullable
  private Split splitIndexFree(IExpr expr) {
    ASTSeriesData series = ASTSeriesData.seriesDataRecursive(expr, x, F.C0, n, direction, engine);
    if (series == null || series.puiseuxDenominator() != 1) {
      return null;
    }
    IExpr constant = F.C0;
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      IExpr coefficient = series.coefficient(i);
      if (!coefficient.isZero()) {
        if (i != 0) {
          return new Split(constant, single(F.ZZ(i)));
        }
        if (!coefficient.isFree(x)) {
          return new Split(F.C0, single(F.C0));
        }
        constant = coefficient;
      }
    }
    // only the computed terms are known to vanish
    return new Split(constant, single(F.ZZ(series.truncateOrder())));
  }

  /**
   * <code>c*EllipticTheta(2, 0, q)/q^(1/4)</code>, which is
   * <code>2*c*(1 + q^2 + q^6 + ...)</code>.
   */
  @Nullable
  private Split splitTriangularTheta(IAST times) {
    final int i = times.indexOf(factor -> factor.isAST(S.EllipticTheta, 4)
        && factor.first().equals(F.C2) && factor.second().isZero());
    if (i < 1) {
      return null;
    }
    final IExpr nome = ((IAST) times.get(i)).arg3();
    final IExpr rest = engine.evaluate(F.Times(F.C2, times.splice(i), F.Power(nome, F.C1D4)));
    final Split q = rest.isFree(x) ? split(nome) : null;
    return q != null && q.constant.isZero() && isPositiveOrder(q.bounds)
        ? new Split(rest, q.bounds)
        : null;
  }

  @Nullable
  private Split splitTimes(IAST times) {
    IASTAppendable constants = F.TimesAlloc(times.argSize());
    List<IExpr> constantBounds = new ArrayList<IExpr>();
    // the factors which vanish at x = 0
    List<IExpr> zeroBounds = null;
    for (IExpr factor : times) {
      Split split = split(factor);
      if (split == null) {
        return null;
      }
      if (!split.constant.isZero()) {
        constants.append(split.constant);
        constantBounds.addAll(split.bounds);
      } else if (zeroBounds == null) {
        zeroBounds = split.bounds;
      } else {
        List<IExpr> bounds = split.bounds;
        if (zeroBounds.size() * bounds.size() > MAX_BOUNDS) {
          zeroBounds = leastBounds(zeroBounds);
          bounds = leastBounds(bounds);
          if (zeroBounds.size() * bounds.size() > MAX_BOUNDS) {
            return null;
          }
        }
        List<IExpr> sums = new ArrayList<IExpr>(zeroBounds.size() * bounds.size());
        for (IExpr a : zeroBounds) {
          for (IExpr b : bounds) {
            sums.add(engine.evaluate(F.Plus(a, b)));
          }
        }
        zeroBounds = sums;
      }
    }
    if (zeroBounds != null) {
      return new Split(F.C0, zeroBounds);
    }
    if (constantBounds.size() > MAX_BOUNDS) {
      constantBounds = leastBounds(constantBounds);
      if (constantBounds.size() > MAX_BOUNDS) {
        return null;
      }
    }
    return new Split(engine.evaluate(constants.oneIdentity1()), constantBounds);
  }

  @Nullable
  private Split splitPlus(IAST plus) {
    IASTAppendable constants = F.PlusAlloc(plus.argSize());
    List<IExpr> bounds = new ArrayList<IExpr>();
    for (IExpr term : plus) {
      Split split = split(term);
      if (split == null) {
        return null;
      }
      constants.append(split.constant);
      bounds.addAll(split.bounds);
      if (bounds.size() >= MAX_BOUNDS) {
        bounds = leastBounds(bounds);
        if (bounds.size() >= MAX_BOUNDS) {
          return null;
        }
      }
    }
    IExpr constant = engine.evaluate(constants.oneIdentity0());
    if (!constant.isZero() && !isPositiveOrder(bounds)) {
      bounds.add(F.C0);
      constant = F.C0;
    }
    return new Split(constant, bounds);
  }

  @Nullable
  private Split splitPower(IExpr base, IExpr exponent) {
    if (!exponent.isFree(x)) {
      // c^(e+u) == c^e*E^(u*Log(c))
      if (!base.isFree(x) || !isNonZero(base)) {
        return null;
      }
      Split split = split(exponent);
      return split == null || !isPositiveOrder(split.bounds) ? null
          : new Split(engine.evaluate(F.Power(base, split.constant)), split.bounds);
    }
    if (base.equals(x)) {
      return hasLowerBound(exponent) ? new Split(F.C0, single(exponent)) : null;
    }
    Split split = split(base);
    if (split == null) {
      return null;
    }
    final boolean isNonNegativeInteger = isIntegerPolynomial(exponent) && isAtLeast(exponent, 0);
    if (!split.constant.isZero()) {
      return isNonNegativeInteger || isNonZero(split.constant)
          ? new Split(engine.evaluate(F.Power(split.constant, exponent)), split.bounds)
          : null;
    }
    if (!isNonNegativeInteger) {
      return null;
    }
    List<IExpr> bounds = new ArrayList<IExpr>(split.bounds.size());
    for (IExpr bound : split.bounds) {
      bounds.add(engine.evaluate(F.Times(exponent, bound)));
    }
    return new Split(F.C0, bounds);
  }

  /**
   * Test if <code>exponent</code> is a sum of products of polynomials in <code>k</code>, powers
   * <code>c^e(k)</code> and increasing functions like <code>Fibonacci(e(k))</code>, for which
   * {@link #lowerBound(IExpr, long, ISymbol)} may find a bound.
   */
  private boolean hasLowerBound(IExpr exponent) {
    if (exponent.isPolynomial(k) || isExponential(exponent) || isIncreasing(exponent)) {
      return true;
    }
    return (exponent.isPlus() || exponent.isTimes())
        && ((IAST) exponent).forAll(this::hasLowerBound);
  }

  /**
   * Test if <code>p</code> is <code>c^e</code> for an integer <code>c &gt;= 2</code> and a
   * polynomial <code>e</code> in the index with integer coefficients.
   */
  private boolean isExponential(IExpr p) {
    return p.isPower() && p.base().isInteger() && p.base().isPositive() && !p.base().isOne()
        && !p.exponent().isFree(k) && isIntegerPolynomial(p.exponent());
  }

  /**
   * Test if <code>p</code> is a function of a polynomial in the index with integer coefficients,
   * whose value grows by at least <code>1</code> from each integer to the next one, from
   * {@link #increasingFrom(IExpr)} on.
   */
  private boolean isIncreasing(IExpr p) {
    return p.isAST1() && increasingFrom(p.head()) >= 0 && !p.first().isFree(k)
        && isIntegerPolynomial(p.first());
  }

  /**
   * The integer <code>m</code> with <code>f(i+1) &gt;= f(i)+1</code> for all integers
   * <code>i &gt;= m</code>, or <code>-1</code> if it isn't known for <code>f</code>.
   */
  private static int increasingFrom(IExpr f) {
    if (f == S.Fibonacci) {
      // Fibonacci(1) == Fibonacci(2)
      return 2;
    }
    return f == S.CatalanNumber || f == S.Factorial || f == S.LucasL || f == S.PartitionsP
        || f == S.Prime ? 1 : -1;
  }

  /**
   * A polynomial in <code>t</code> which isn't greater than <code>p(start + t)</code> for all
   * integers <code>t &gt;= 0</code>, and equal to it for a polynomial <code>p</code>. A power
   * <code>c^e</code> is <code>c^e(start)*c^r</code> for <code>r = e(start+t) - e(start)</code>, and
   * the first terms of the binomial expansion give
   * <code>c^r &gt;= 1 + r*(c-1) + m*r*(r-1)/2</code> for <code>m &lt;= (c-1)^2</code>. With
   * <code>m &lt;= 2*(c-1)</code> no coefficient is negative. An increasing function
   * <code>f(e)</code> of integers isn't less than <code>f(e(start)) + r</code>.
   *
   * @return {@link F#NIL} if there is no such polynomial, like for <code>-2^k</code>
   */
  @AllowNIL
  private IExpr lowerBound(IExpr p, long start, ISymbol t) {
    final IExpr shift = F.Plus(F.ZZ(start), t);
    if (p.isPolynomial(k)) {
      return engine.evaluate(F.Expand(F.subst(p, k, shift)));
    }
    final IExpr expanded = engine.evaluate(F.Expand(p));
    final IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    final IASTAppendable sum = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      if (term.isPolynomial(k)) {
        sum.append(F.subst(term, k, shift));
        continue;
      }
      final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      final IASTAppendable product = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        IExpr bound = F.NIL;
        if (factor.isPolynomial(k)) {
          bound = F.subst(factor, k, shift);
        } else if (isExponential(factor)) {
          final IExpr e = factor.exponent();
          final IExpr e0 = engine.evaluate(F.subst(e, k, F.ZZ(start)));
          final IExpr r = engine.evaluate(F.Expand(F.Subtract(F.subst(e, k, shift), e0)));
          if (e0.isInteger() && hasNonNegativeCoefficients(r, t)) {
            final IExpr c = factor.base();
            final IExpr c1 = F.Subtract(c, F.C1);
            final IExpr m = c.equals(F.C2) ? F.C1 : F.Times(F.C2, c1);
            // a smaller power is a lower bound as well
            final IExpr value = F.Power(c, F.Min(e0, F.ZZ(MAX_BOUND_EXPONENT)));
            bound = F.Times(value, F.Plus(F.C1, F.Times(r, c1),
                F.Times(F.C1D2, m, r, F.Subtract(r, F.C1))));
          }
        } else if (isIncreasing(factor)) {
          final IExpr e = factor.first();
          final long e0 = engine.evaluate(F.subst(e, k, F.ZZ(start))).toLongDefault();
          if (F.isPresent(e0) && e0 >= increasingFrom(factor.head())) {
            // beyond the limit the function grows by at least 1 with every step
            final long limited =
                Math.min(e0, factor.head() == S.Prime ? MAX_PRIME_INDEX : MAX_BOUND_EXPONENT);
            bound = F.Plus(F.unaryAST1(factor.head(), F.ZZ(limited)), F.ZZ(-limited),
                F.subst(e, k, shift));
          }
        }
        if (bound.isNIL() || !hasNonNegativeCoefficients(engine.evaluate(F.Expand(bound)), t)) {
          return F.NIL;
        }
        product.append(bound);
      }
      sum.append(product);
    }
    return engine.evaluate(F.ExpandAll(sum));
  }

  /**
   * Test if <code>p</code> is a polynomial in <code>t</code> whose coefficients are rational numbers
   * <code>&gt;= 0</code>, or polynomials in the index of the enclosing sum or product which are
   * <code>&gt;= 0</code> for all of its values, like <code>k</code> in <code>x^(j*k)</code>.
   */
  private boolean hasNonNegativeCoefficients(IExpr p, ISymbol t) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(p, t));
    return coefficients.isList() && ((IAST) coefficients)
        .forAll(c -> c.isRational() ? !c.isNegative() : isAtLeastInOuterIndex(c, 0));
  }

  /**
   * Test if <code>p</code>, which is free of the index {@link #k}, is at least <code>minimum</code>
   * for all values of the index of the enclosing sum or product.
   */
  private boolean isAtLeastInOuterIndex(IExpr p, long minimum) {
    return outer != null && !p.isRational() && outer.isAtLeast(p, minimum);
  }

  /** A function <code>f(c + u)</code> which is analytic at <code>c</code>. */
  @Nullable
  private Split splitFunction(IAST function) {
    if (!function.head().isBuiltInSymbol()) {
      return null;
    }
    final boolean isEntire;
    switch (((IBuiltInSymbol) function.head()).ordinal()) {
      case ID.Cos:
      case ID.Cosh:
      case ID.Erf:
      case ID.Erfc:
      case ID.Erfi:
      case ID.Sin:
      case ID.Sinh:
        isEntire = true;
        break;
      case ID.ArcSin:
      case ID.ArcSinh:
      case ID.ArcTan:
      case ID.ArcTanh:
      case ID.Log:
      case ID.Sec:
      case ID.Sech:
      case ID.Tan:
      case ID.Tanh:
        isEntire = false;
        break;
      default:
        return null;
    }
    Split split = split(function.arg1());
    if (split == null || !isPositiveOrder(split.bounds)) {
      return null;
    }
    if (function.isLog() ? !isPositive(split.constant) : !isEntire && !split.constant.isZero()) {
      return null;
    }
    return new Split(engine.evaluate(F.unaryAST1(function.head(), split.constant)), split.bounds);
  }

  /**
   * <code>Binomial(u, m)</code>, <code>Pochhammer(u, m)</code> or
   * <code>FactorialPower(u, m)</code> for an integer <code>m &gt;= 0</code>: a polynomial in
   * <code>u</code>.
   */
  @Nullable
  private Split splitFactorialPower(IAST function) {
    final IExpr m = function.arg2();
    if (!m.isFree(x) || !isIntegerPolynomial(m) || !isAtLeast(m, 0)) {
      return null;
    }
    Split split = split(function.arg1());
    if (split == null || !isPositiveOrder(split.bounds)) {
      return null;
    }
    final IExpr c = split.constant;
    final boolean vanishes;
    if (function.isAST(S.Pochhammer)) {
      // c*(c+1)*...*(c+m-1)
      vanishes = isIntegerPolynomial(c) && isAtLeast(engine.evaluate(F.Negate(c)), 0)
          && isAtLeast(engine.evaluate(F.Plus(c, m)), 1);
    } else {
      // c*(c-1)*...*(c-m+1)
      vanishes = isIntegerPolynomial(c) && isAtLeast(c, 0)
          && isAtLeast(engine.evaluate(F.Subtract(m, c)), 1);
    }
    return new Split(
        vanishes ? F.C0 : engine.evaluate(F.binaryAST2(function.head(), c, m)), split.bounds);
  }

  /**
   * <code>QPochhammer(a, q, m) == Product(1 - a*q^i, {i, 0, m-1})</code> if <code>a</code>
   * vanishes, <code>q</code> doesn't have a pole and the count <code>m</code> isn't negative (then
   * the q-Pochhammer symbol is the reciprocal of such a product).
   */
  @Nullable
  private Split splitQPochhammer(IAST function) {
    if (!function.arg3().isFree(x) || !isAtLeast(function.arg3(), 0)) {
      return null;
    }
    Split a = split(function.arg1());
    if (a == null || !a.constant.isZero() || !isPositiveOrder(a.bounds)) {
      return null;
    }
    Split q = split(function.arg2());
    if (q == null) {
      return null;
    }
    for (IExpr bound : q.bounds) {
      if (!isAtLeast(bound, 0)) {
        return null;
      }
    }
    return new Split(F.C1, a.bounds);
  }

  /**
   * <code>Product(f, {j, j0, m})</code> if every factor <code>f</code> is nonzero at
   * <code>x = 0</code> for <code>j &gt;= j0</code>, <code>m</code> is free of <code>x</code> and
   * the range isn't negative (<code>m &gt;= j0 - 1</code>). The factors of an infinite product have
   * to be <code>1</code> at <code>x = 0</code> and differ from it by an order which grows with
   * <code>j</code>.
   */
  @Nullable
  private Split splitProduct(IAST product) {
    if (!product.arg2().isList3()) {
      return null;
    }
    if (!((IAST) product.arg2()).arg2().isInteger()) {
      final IAST shifted = fromZero(product);
      return shifted.isPresent() ? splitProduct(shifted) : null;
    }
    IAST iterator = (IAST) product.arg2();
    IExpr index = iterator.arg1();
    IExpr j0 = iterator.arg2();
    if (!(index instanceof ISymbol) || index.isBuiltInSymbol() || index.equals(x) || index.equals(k)
        || !iterator.arg3().isFree(x)) {
      return null;
    }
    final boolean infinite = iterator.arg3().isInfinity();
    long jFrom = j0.toLongDefault();
    if (jFrom == Long.MIN_VALUE || !infinite && !isAtLeast(iterator.arg3(), jFrom - 1)) {
      return null;
    }
    // a new symbol without a value, the index may have one
    ISymbol j = F.Dummy("j");
    IndexedSumSeries factorAnalysis =
        new IndexedSumSeries(x, j, jFrom, n, direction, engine, this);
    Split factor = factorAnalysis.split(F.subst(product.arg1(), index, j));
    if (factor == null || factor.constant.isZero()
        || !factorAnalysis.isNonZero(factor.constant)) {
      return null;
    }
    if (infinite && (!factor.constant.isOne() || factor.bounds.stream()
        .anyMatch(bound -> factorAnalysis.firstIndexBeyond(bound, n + 1) == Long.MIN_VALUE))) {
      return null;
    }
    IExpr constant = F.C1;
    if (!factor.constant.isOne()) {
      constant = F.Product(factor.constant, F.list(j, j0, iterator.arg3()));
      IExpr closedForm = TimeLimits.evaluateOrNil(constant, PRODUCT_LIMIT);
      if (closedForm.isPresent()) {
        constant = closedForm;
      }
      nonZeroProducts.add(constant);
    }
    List<IExpr> bounds = new ArrayList<IExpr>(factor.bounds.size());
    for (IExpr bound : factor.bounds) {
      // a bound which doesn't decrease with j is the least for the first factor
      bounds.add(factorAnalysis.isAtLeastFrom(bound, jFrom, 1)
          ? engine.evaluate(F.subst(bound, j, j0))
          : F.C1);
    }
    return new Split(constant, bounds);
  }

  /**
   * An inner sum or product <code>{j, j0, m}</code> whose range starts at a polynomial
   * <code>j0</code> in the index {@link #k}, like <code>Product(1-x^j, {j, k+1, Infinity})</code>,
   * with the range <code>{j, 0, m-j0}</code>.
   *
   * @return {@link F#NIL} if <code>j0</code> isn't such a polynomial
   */
  private @AllowNIL IAST fromZero(IAST sumOrProduct) {
    final IAST iterator = (IAST) sumOrProduct.arg2();
    final IExpr j0 = iterator.arg2();
    if (j0.isFree(k) || !isIntegerPolynomial(j0) || !iterator.arg1().isSymbol()
        || iterator.arg1().isBuiltInSymbol()) {
      return F.NIL;
    }
    // a new symbol without a value, the index may have one
    final ISymbol j = F.Dummy("j");
    final IExpr upper = iterator.arg3().isInfinity() ? F.CInfinity
        : engine.evaluate(F.Expand(F.Subtract(iterator.arg3(), j0)));
    return F.binaryAST2(sumOrProduct.head(),
        F.subst(sumOrProduct.arg1(), iterator.arg1(), F.Plus(j, j0)), F.list(j, F.C0, upper));
  }

  /**
   * <code>Sum(f, {j, j0, Infinity})</code> whose terms vanish at <code>x = 0</code> from some index
   * on and have an order which grows with <code>j</code>: the terms before that index are split one
   * by one.
   */
  @Nullable
  private Split splitSum(IAST sum) {
    if (!sum.arg2().isList3()) {
      return null;
    }
    if (!((IAST) sum.arg2()).arg2().isInteger()) {
      final IAST shifted = fromZero(sum);
      return shifted.isPresent() ? splitSum(shifted) : null;
    }
    IAST iterator = (IAST) sum.arg2();
    IExpr index = iterator.arg1();
    IExpr j0 = iterator.arg2();
    if (!(index instanceof ISymbol) || index.isBuiltInSymbol() || index.equals(x) || index.equals(k)
        || !iterator.arg3().isInfinity()) {
      return null;
    }
    long jFrom = j0.toLongDefault();
    if (jFrom == Long.MIN_VALUE || Math.abs(jFrom) > Integer.MAX_VALUE) {
      return null;
    }
    // a new symbol without a value, the index may have one
    ISymbol j = F.Dummy("j");
    IExpr term = F.subst(sum.arg1(), index, j);
    IndexedSumSeries termAnalysis = new IndexedSumSeries(x, j, jFrom, n, direction, engine, this);
    Split split = termAnalysis.split(term);
    if (split == null || !split.constant.isZero()) {
      return null;
    }
    long first = jFrom;
    for (IExpr bound : split.bounds) {
      long positive = termAnalysis.firstIndexBeyond(bound, 1);
      if (positive == Long.MIN_VALUE
          || termAnalysis.firstIndexBeyond(bound, n + 1) == Long.MIN_VALUE) {
        return null;
      }
      first = Math.max(first, positive);
    }
    if (first - jFrom > MAX_SHIFT) {
      return null;
    }
    IExpr constant = F.C0;
    List<IExpr> bounds = new ArrayList<IExpr>();
    if (first > jFrom) {
      IASTAppendable leading = F.PlusAlloc((int) (first - jFrom));
      for (long i = jFrom; i < first; i++) {
        leading.append(F.subst(term, j, F.ZZ(i)));
      }
      IExpr value = engine.evaluate(leading.oneIdentity0());
      Split leadingSplit = isFiniteTerm(value, x) ? split(value) : null;
      if (leadingSplit == null) {
        return null;
      }
      constant = leadingSplit.constant;
      bounds.addAll(leadingSplit.bounds);
    }
    for (IExpr bound : split.bounds) {
      // the bounds don't decrease with j
      bounds.add(engine.evaluate(F.subst(bound, j, F.ZZ(first))));
    }
    if (!constant.isZero() && !isPositiveOrder(bounds)) {
      bounds.add(F.C0);
      constant = F.C0;
    }
    return new Split(constant, bounds);
  }

  /**
   * Test if <code>u</code> has the order <code>0</code> at <code>x = 0</code> for all integers
   * <code>k &gt;= from</code>: a nonzero value plus terms which vanish there.
   */
  private boolean isUnit(IExpr u) {
    if (u.isFree(x)) {
      return false;
    }
    Split split = split(u);
    return split != null && !split.constant.isZero() && isNonZero(split.constant);
  }

  /**
   * The bounds without those which are at least another one for all <code>k &gt;= from</code>: they
   * don't change the minimum.
   */
  private List<IExpr> leastBounds(List<IExpr> bounds) {
    List<IExpr> result = new ArrayList<IExpr>();
    for (IExpr bound : bounds) {
      engine.checkTimeLimit();
      if (result.stream().noneMatch(y -> isAtLeastFrom(bound.subtract(y), from, 0))) {
        result.removeIf(y -> isAtLeastFrom(y.subtract(bound), from, 0));
        result.add(bound);
      }
    }
    return result;
  }

  /** Test if every bound is at least <code>1</code> for all <code>k &gt;= from</code>. */
  private boolean isPositiveOrder(List<IExpr> bounds) {
    for (IExpr bound : bounds) {
      if (!isAtLeast(bound, 1)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if <code>c</code>, which is free of <code>x</code>, is nonzero for all integers
   * <code>k &gt;= from</code>: it has to be known for a constant which depends on an index, a
   * constant with other symbols is nonzero for almost all of their values.
   */
  private boolean isNonZero(IExpr c) {
    if (c.isNumber()) {
      return !c.isZero();
    }
    if (nonZeroProducts.contains(c)) {
      return true;
    }
    if (c.isFree(k)) {
      return outer != null ? outer.isNonZero(c) : c.isSpecialsFree() && !c.isPossibleZero(true);
    }
    if (c.isTimes()) {
      return ((IAST) c).forAll(this::isNonZero);
    }
    if (c.isPower() && isNonZero(c.base())) {
      return true;
    }
    return isPositive(c) || isPositive(engine.evaluate(F.Negate(c)));
  }

  /**
   * Test if <code>c</code>, which is free of <code>x</code>, is known to be positive for all
   * integers <code>k &gt;= from</code>.
   */
  private boolean isPositive(IExpr c) {
    if (c.isFree(k)) {
      return c.isPositiveResult();
    }
    if (c.isTimes() || c.isPlus()) {
      if (((IAST) c).forAll(this::isPositive)) {
        return true;
      }
    } else if (c.isPower()) {
      IExpr exponent = c.exponent();
      if ((exponent.isRealResult() || isIntegerPolynomial(exponent)) && isPositive(c.base())) {
        return true;
      }
    } else if (c.isAST(S.Factorial, 2)) {
      return isIntegerPolynomial(c.first()) && isAtLeast(c.first(), 0);
    }
    return c.isPolynomial(k) && isAtLeast(c, 1);
  }

  /** Test if <code>p</code> is a polynomial in the index with integer coefficients. */
  private boolean isIntegerPolynomial(IExpr p) {
    if (p.isFree(k)) {
      return p.isInteger();
    }
    if (!p.isPolynomial(k)) {
      return false;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(p, k));
    return coefficients.isList() && ((IAST) coefficients).forAll(IExpr::isInteger);
  }

  /**
   * Test if the polynomial <code>p(k) &gt;= minimum</code> for all integers
   * <code>k &gt;= from</code>.
   */
  private boolean isAtLeast(IExpr p, long minimum) {
    if (isAtLeastFrom(p, from, minimum)) {
      return true;
    }
    if (!p.isFree(k)) {
      laterIndexMayHold = true;
    }
    return false;
  }

  /**
   * Test if <code>p(k) &gt;= minimum</code> for all integers <code>k &gt;= start</code>: the
   * coefficients of the polynomial <code>p(start + t) - minimum</code>, or of a lower bound of it,
   * are nonnegative rational numbers.
   */
  private boolean isAtLeastFrom(IExpr p, long start, long minimum) {
    if (p.isFree(k)) {
      return p.isRational() ? !p.minus(F.ZZ(minimum)).isNegative()
          : isAtLeastInOuterIndex(p, minimum);
    }
    ISymbol t = F.Dummy("t");
    IExpr bound = lowerBound(p, start, t);
    return bound.isPresent()
        && hasNonNegativeCoefficients(engine.evaluate(F.Subtract(bound, F.ZZ(minimum))), t);
  }

  /**
   * The smallest index <code>K &gt;= from</code> with <code>p(k) &gt;= minimum</code> for all
   * <code>k &gt;= K</code>, as shown by {@link #isAtLeastFrom(IExpr, long, long)}.
   *
   * @return {@link Long#MIN_VALUE} if there is none near <code>from</code>
   */
  private long firstIndexBeyond(IExpr p, long minimum) {
    if (isAtLeastFrom(p, from, minimum)) {
      return from;
    }
    if (p.isFree(k)) {
      return Long.MIN_VALUE;
    }
    // the test holds for every index after the first one where it holds: search by doubling, then
    // bisect
    long failing = from;
    long step = 1;
    while (!isAtLeastFrom(p, from + step, minimum)) {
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
      if (isAtLeastFrom(p, middle, minimum)) {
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
