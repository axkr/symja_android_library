package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.IDistribution;

/**
 * <code>DistributionDomain(dist)</code> - the set of values of the random variable of
 * <code>dist</code>.
 *
 * <p>
 * The domain of a univariate distribution is read from its density <code>PDF(dist, x)</code>: the
 * conditions of its <code>Piecewise</code> and <code>Boole</code> parts with a non-zero value give
 * the bounds, a density without conditions is positive everywhere. A continuous distribution gives
 * <code>Interval({lo, hi})</code>; a discrete one the span <code>lo ;; hi</code> of its integer
 * values; an empirical one the sorted list of its values; a distribution of categories the list of
 * its categories. A truncation cuts the domain of its distribution to the truncation range, a
 * transformation of a continuous distribution gives the range of the function on its domain. A
 * multivariate distribution gives the list of the domains of its components.
 */
public class DistributionDomain extends AbstractFunctionEvaluator {

  /**
   * The bounds <code>lo &lt;= x &lt;= hi</code> of a set of reals, each one open or closed; the
   * empty set is {@link #EMPTY}. Bounds may be symbolic.
   */
  private static final class Bounds {
    static final Bounds EMPTY = new Bounds(F.CInfinity, F.CNInfinity, true, true);
    static final Bounds ALL = new Bounds(F.CNInfinity, F.CInfinity, true, true);

    final IExpr lo;
    final IExpr hi;
    final boolean loOpen;
    final boolean hiOpen;

    Bounds(IExpr lo, IExpr hi, boolean loOpen, boolean hiOpen) {
      this.lo = lo;
      this.hi = hi;
      this.loOpen = loOpen;
      this.hiOpen = hiOpen;
    }

    boolean isEmpty() {
      return this == EMPTY;
    }

    /** The smallest set of these bounds which contains both. */
    Bounds union(Bounds other, EvalEngine engine) {
      if (isEmpty()) {
        return other;
      }
      if (other.isEmpty()) {
        return this;
      }
      // adjacent pieces such as a <= x < c and c <= x <= b, also with symbolic bounds
      if (hi.equals(other.lo)) {
        return new Bounds(lo, other.hi, loOpen, other.hiOpen);
      }
      if (other.hi.equals(lo)) {
        return new Bounds(other.lo, hi, other.loOpen, hiOpen);
      }
      IExpr newLo = engine.evaluate(F.Min(lo, other.lo));
      IExpr newHi = engine.evaluate(F.Max(hi, other.hi));
      return new Bounds(newLo, newHi, openAt(newLo, lo, loOpen, other.lo, other.loOpen, false),
          openAt(newHi, hi, hiOpen, other.hi, other.hiOpen, false));
    }

    /** The common part of both bounds. */
    Bounds intersect(Bounds other, EvalEngine engine) {
      if (isEmpty() || other.isEmpty()) {
        return EMPTY;
      }
      IExpr newLo = engine.evaluate(F.Max(lo, other.lo));
      IExpr newHi = engine.evaluate(F.Min(hi, other.hi));
      return new Bounds(newLo, newHi, openAt(newLo, lo, loOpen, other.lo, other.loOpen, true),
          openAt(newHi, hi, hiOpen, other.hi, other.hiOpen, true));
    }

    /**
     * Whether the new bound is open: as the bound it equals; if it equals both, open if one of them
     * is open for an intersection, or both for a union.
     */
    private static boolean openAt(IExpr bound, IExpr first, boolean firstOpen, IExpr second,
        boolean secondOpen, boolean intersection) {
      boolean isFirst = bound.equals(first);
      boolean isSecond = bound.equals(second);
      if (isFirst && isSecond) {
        return intersection ? firstOpen || secondOpen : firstOpen && secondOpen;
      }
      return isFirst ? firstOpen : isSecond ? secondOpen : false;
    }
  }

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    return domain(ast.arg1(), engine);
  }

  /** The domain of <code>dist</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr domain(IExpr dist, EvalEngine engine) {
    IExpr empirical = empiricalDomain(dist);
    if (empirical.isPresent()) {
      return empirical;
    }
    if (dist.isAST(S.TransformedDistribution, 3)) {
      return transformedDomain((IAST) dist, engine);
    }
    IDistribution evaluator = distributionEvaluator(dist);
    if (evaluator == null) {
      return F.NIL;
    }
    IAST distribution = (IAST) dist;
    if (evaluator.checkParameters(distribution).isNIL()) {
      return F.NIL;
    }
    if (distribution.isAST(S.CategoricalDistribution) && distribution.arg1().isList()) {
      // the categories in their given order
      return distribution.arg1();
    }
    IExpr multivariate = multivariateDomain(distribution, engine);
    if (multivariate.isPresent()) {
      return multivariate;
    }
    if (distribution.isAST(S.TruncatedDistribution, 3) && distribution.arg1().isList2()) {
      return truncatedDomain(distribution, engine);
    }
    IExpr assumptions = evaluator.parameterAssumptions(distribution);
    IExpr domain = univariateDomain(distribution, engine);
    if (domain.isNIL() || assumptions.isNIL()
        || domain.isFree(x -> x.isAST(S.Min) || x.isAST(S.Max), true)) {
      return domain;
    }
    // the parameter assumptions order the bounds, as a < c < b of TriangularDistribution({a,b},c)
    return engine.evaluate(F.Refine(domain, assumptions));
  }

  /** The domain of a univariate distribution from its density, or {@link F#NIL}. */
  private static @AllowNIL IExpr univariateDomain(IAST distribution, EvalEngine engine) {
    ISymbol x = F.Dummy("x");
    IExpr pdf = engine.evaluate(F.PDF(distribution, x));
    if (pdf.isAST(S.PDF)) {
      return F.NIL;
    }
    IExpr categories = categories(pdf, x);
    if (categories.isPresent()) {
      return categories;
    }
    Bounds bounds = bounds(pdf, x, engine);
    if (bounds == null) {
      return F.NIL;
    }
    if (isDiscrete(distribution)) {
      return discreteDomain(bounds, engine);
    }
    if (bounds.isEmpty()) {
      return F.CEmptyList;
    }
    return F.unaryAST1(S.Interval, F.list(bounds.lo, bounds.hi));
  }

  /**
   * The list of the domains of the components of a multivariate distribution; {@link F#NIL} for
   * other distributions.
   */
  private static @AllowNIL IExpr multivariateDomain(IAST dist, EvalEngine engine) {
    IAST reals = F.unaryAST1(S.Interval, F.list(F.CNInfinity, F.CInfinity));
    if (dist.isAST(S.ProductDistribution) && dist.argSize() > 0) {
      IASTAppendable result = F.ListAlloc(dist.argSize());
      for (int i = 1; i < dist.size(); i++) {
        IExpr component = domain(engine.evaluate(dist.get(i)), engine);
        if (component.isNIL()) {
          return F.NIL;
        }
        result.append(component);
      }
      return result;
    }
    if (dist.isAST(S.BinormalDistribution)) {
      return F.list(reals, reals);
    }
    if (dist.isAST(S.MultinormalDistribution) && dist.argSize() >= 1) {
      IExpr mean = dist.argSize() == 2 ? dist.arg1() : F.NIL;
      int n = mean.isList() ? mean.argSize() : dist.last().isList() ? dist.last().argSize() : -1;
      return n > 0 ? F.constantArray(reals, n) : F.NIL;
    }
    if (dist.isAST(S.MultinomialDistribution, 3) && dist.arg2().isList()
        && dist.arg2().argSize() > 0) {
      // each count of n trials is one of 0, 1, ..., n
      return F.constantArray(F.binaryAST2(S.Span, F.C0, dist.arg1()), dist.arg2().argSize());
    }
    if (dist.isAST(S.DirichletDistribution, 2) && dist.arg1().isList()
        && dist.arg1().argSize() > 1) {
      // k-1 independent coordinates of a point of the unit simplex
      return F.constantArray(F.unaryAST1(S.Interval, F.list(F.C0, F.C1)),
          dist.arg1().argSize() - 1);
    }
    return F.NIL;
  }

  /**
   * The domain of <code>TruncatedDistribution({min, max}, dist)</code>: the domain of
   * <code>dist</code> cut to <code>min .. max</code>; {@link F#NIL} if it has no interval or span
   * domain.
   */
  private static @AllowNIL IExpr truncatedDomain(IAST dist, EvalEngine engine) {
    IExpr min = dist.arg1().first();
    IExpr max = dist.arg1().second();
    IExpr base = domain(dist.arg2(), engine);
    if (base.isAST(S.Interval, 2) && base.first().isList2()) {
      return F.unaryAST1(S.Interval,
          F.list(engine.evaluate(F.Max(base.first().first(), min)),
              engine.evaluate(F.Min(base.first().second(), max))));
    }
    if (base.isAST(S.Span, 3)) {
      IExpr lo = integerBound(min, false, true, engine);
      IExpr hi = integerBound(max, false, false, engine);
      return F.binaryAST2(S.Span, engine.evaluate(F.Max(base.first(), lo)),
          engine.evaluate(F.Min(base.second(), hi)));
    }
    return F.NIL;
  }

  /**
   * The domain of <code>TransformedDistribution(f, Distributed(x, dist))</code> for a continuous
   * <code>dist</code>: the range of <code>f</code> on the domain of <code>dist</code> as an
   * interval; else {@link F#NIL}.
   */
  private static @AllowNIL IExpr transformedDomain(IAST dist, EvalEngine engine) {
    if (!dist.arg2().isAST(S.Distributed, 3)) {
      return F.NIL;
    }
    IExpr x = dist.arg2().first();
    IExpr inner = dist.arg2().second();
    // the image of a set of integers is no interval or span
    if (!x.isSymbol() || !inner.isContinuousDistribution()) {
      return F.NIL;
    }
    IExpr base = domain(inner, engine);
    if (!base.isAST(S.Interval, 2) || !base.first().isList2()) {
      return F.NIL;
    }
    IExpr lo = base.first().first();
    IExpr hi = base.first().second();
    IExpr function = dist.arg1();
    if (!lo.isNegativeInfinity() || !hi.isInfinity()) {
      IExpr condition = lo.isNegativeInfinity() ? F.LessEqual(x, hi)
          : hi.isInfinity() ? F.GreaterEqual(x, lo) : F.LessEqual(lo, x, hi);
      function = F.list(function, condition);
    }
    ISymbol y = F.Dummy("y");
    IExpr range = engine.evaluate(F.FunctionRange(function, x, y));
    if (range.isAST(S.FunctionRange)) {
      return F.NIL;
    }
    Bounds bounds = condition(range, y, engine);
    if (bounds == null || bounds.isEmpty()) {
      return F.NIL;
    }
    return F.unaryAST1(S.Interval, F.list(bounds.lo, bounds.hi));
  }

  /**
   * The sorted values of a univariate empirical distribution
   * <code>DataDistribution("Empirical", {weights, values, ...}, 1, n)</code>, or {@link F#NIL}.
   */
  private static @AllowNIL IExpr empiricalDomain(IExpr dist) {
    if (dist.isAST(S.DataDistribution) && dist.argSize() >= 3 && dist.first() == S.Empirical
        && dist.second().isList() && dist.second().argSize() >= 2
        && dist.second().second().isList() && dist.getAt(3).isOne()) {
      return dist.second().second();
    }
    return F.NIL;
  }

  /** A discrete distribution, or a mixture of discrete distributions. */
  private static boolean isDiscrete(IAST dist) {
    if (dist.isAST(S.MixtureDistribution, 3) && dist.arg2().isList()) {
      return ((IAST) dist.arg2()).forAll(IExpr::isDiscreteDistribution);
    }
    return dist.isDiscreteDistribution();
  }

  /**
   * The list of categories of a density <code>Piecewise({{p1, x == c1}, ...}, 0)</code> with a
   * category which isn't a real number; else {@link F#NIL}.
   */
  private static @AllowNIL IExpr categories(IExpr pdf, ISymbol x) {
    if (!pdf.isAST(S.Piecewise, 3) || !pdf.first().isList() || !pdf.second().isZero()) {
      return F.NIL;
    }
    IAST pieces = (IAST) pdf.first();
    IASTAppendable result = F.ListAlloc(pieces.argSize());
    boolean category = false;
    for (IExpr piece : pieces) {
      if (!piece.isList2()) {
        return F.NIL;
      }
      // x == c, or x == c1 || x == c2 for categories with the same probability
      IExpr condition = piece.second();
      IAST equations = condition.isOr() ? (IAST) condition : F.list(condition);
      for (IExpr equation : equations) {
        if (!equation.isAST(S.Equal, 3)) {
          return F.NIL;
        }
        IAST equal = (IAST) equation;
        IExpr value = equal.arg1().equals(x) ? equal.arg2()
            : equal.arg2().equals(x) ? equal.arg1() : F.NIL;
        if (value.isNIL()) {
          return F.NIL;
        }
        category |= !value.isRealResult();
        result.append(value);
      }
    }
    return category ? result : F.NIL;
  }

  /** The integers within the bounds as the span <code>lo ;; hi</code>. */
  private static IExpr discreteDomain(Bounds bounds, EvalEngine engine) {
    if (bounds.isEmpty()) {
      return F.CEmptyList;
    }
    IExpr lo = integerBound(bounds.lo, bounds.loOpen, true, engine);
    IExpr hi = integerBound(bounds.hi, bounds.hiOpen, false, engine);
    return F.binaryAST2(S.Span, lo, hi);
  }

  /** The smallest or the largest integer within an open or closed bound. */
  private static IExpr integerBound(IExpr bound, boolean open, boolean lower, EvalEngine engine) {
    if (bound.isInfinity() || bound.isNegativeInfinity()) {
      return bound;
    }
    if (bound.isRealResult() && bound.isNumericFunction(true)) {
      IExpr integer = lower ? F.Ceiling(bound) : F.Floor(bound);
      if (open) {
        integer = lower ? F.Plus(F.Floor(bound), F.C1) : F.Plus(F.Ceiling(bound), F.CN1);
      }
      return engine.evaluate(integer);
    }
    return open ? engine.evaluate(lower ? F.Plus(bound, F.C1) : F.Plus(bound, F.CN1)) : bound;
  }

  /** The bounds of the set where <code>pdf</code> isn't zero, or <code>null</code>. */
  private static Bounds bounds(IExpr pdf, ISymbol x, EvalEngine engine) {
    if (pdf.isFree(x)) {
      return pdf.isZero() ? Bounds.EMPTY : Bounds.ALL;
    }
    if (pdf.isAST(S.Piecewise) && pdf.argSize() >= 1 && pdf.first().isList()) {
      IExpr otherwise = pdf.argSize() >= 2 ? pdf.second() : F.C0;
      if (!otherwise.isZero()) {
        return Bounds.ALL;
      }
      Bounds result = Bounds.EMPTY;
      for (IExpr piece : (IAST) pdf.first()) {
        if (!piece.isList2()) {
          return null;
        }
        if (piece.first().isZero()) {
          continue;
        }
        Bounds condition = condition(piece.second(), x, engine);
        Bounds value = bounds(piece.first(), x, engine);
        if (condition == null || value == null) {
          return null;
        }
        result = result.union(condition.intersect(value, engine), engine);
      }
      return result;
    }
    if (pdf.isAST(S.Boole, 2)) {
      return condition(pdf.first(), x, engine);
    }
    if (pdf.isTimes() || pdf.isPlus()) {
      boolean times = pdf.isTimes();
      Bounds result = times ? Bounds.ALL : Bounds.EMPTY;
      for (IExpr arg : (IAST) pdf) {
        Bounds part = bounds(arg, x, engine);
        if (part == null) {
          return null;
        }
        result = times ? result.intersect(part, engine) : result.union(part, engine);
      }
      return result;
    }
    // a function of x without conditions
    return Bounds.ALL;
  }

  /** The bounds of the values of <code>x</code> which satisfy a condition, or <code>null</code>. */
  private static Bounds condition(IExpr condition, ISymbol x, EvalEngine engine) {
    if (condition.isTrue()) {
      return Bounds.ALL;
    }
    if (condition.isFalse()) {
      return Bounds.EMPTY;
    }
    if (condition.isFree(x)) {
      // a condition on the parameters only
      return Bounds.ALL;
    }
    if (condition.isAnd() || condition.isOr()) {
      boolean and = condition.isAnd();
      Bounds result = and ? Bounds.ALL : Bounds.EMPTY;
      for (IExpr arg : (IAST) condition) {
        Bounds part = condition(arg, x, engine);
        if (part == null) {
          return null;
        }
        result = and ? result.intersect(part, engine) : result.union(part, engine);
      }
      return result;
    }
    if (condition.isAST(S.Inequality) && condition.argSize() >= 3 && (condition.argSize() & 1) != 0) {
      // Inequality(a, op1, b, op2, c, ...)
      IAST inequality = (IAST) condition;
      Bounds result = Bounds.ALL;
      for (int i = 1; i + 2 <= inequality.argSize(); i += 2) {
        IExpr op = inequality.get(i + 1);
        if (!op.isBuiltInSymbol()) {
          return null;
        }
        Bounds part = relation((IBuiltInSymbol) op, inequality.get(i), inequality.get(i + 2), x);
        if (part == null) {
          return null;
        }
        result = result.intersect(part, engine);
      }
      return result;
    }
    if (condition.isAST() && condition.argSize() >= 2 && condition.head().isBuiltInSymbol()) {
      // a chain like 0 <= x <= 1
      IAST chain = (IAST) condition;
      IBuiltInSymbol op = (IBuiltInSymbol) chain.head();
      Bounds result = Bounds.ALL;
      for (int i = 1; i < chain.argSize(); i++) {
        Bounds part = relation(op, chain.get(i), chain.get(i + 1), x);
        if (part == null) {
          return null;
        }
        result = result.intersect(part, engine);
      }
      return result;
    }
    return null;
  }

  /** The bounds of <code>lhs op rhs</code>, or <code>null</code>. */
  private static Bounds relation(IBuiltInSymbol op, IExpr lhs, IExpr rhs, ISymbol x) {
    if (lhs.isFree(x) && rhs.isFree(x)) {
      return Bounds.ALL;
    }
    boolean xLeft = lhs.equals(x) && rhs.isFree(x);
    boolean xRight = rhs.equals(x) && lhs.isFree(x);
    if (!xLeft && !xRight) {
      return null;
    }
    IExpr other = xLeft ? rhs : lhs;
    if (op == S.Equal) {
      return new Bounds(other, other, false, false);
    }
    boolean less = op == S.Less || op == S.LessEqual;
    boolean greater = op == S.Greater || op == S.GreaterEqual;
    if (!less && !greater) {
      return null;
    }
    boolean open = op == S.Less || op == S.Greater;
    // x < c or c > x gives an upper bound
    boolean upper = less == xLeft;
    return upper ? new Bounds(F.CNInfinity, other, true, open)
        : new Bounds(other, F.CInfinity, open, true);
  }

  /**
   * The {@link IDistribution} evaluator of the built-in head of <code>dist</code>, or
   * <code>null</code>.
   */
  private static IDistribution distributionEvaluator(IExpr dist) {
    if (!dist.isAST() || !dist.head().isBuiltInSymbol()) {
      return null;
    }
    IEvaluator evaluator = ((IBuiltInSymbol) dist.head()).getEvaluator();
    return evaluator instanceof IDistribution ? (IDistribution) evaluator : null;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(ISymbol.NOATTRIBUTE);
  }
}
