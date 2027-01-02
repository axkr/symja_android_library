package org.matheclipse.core.builtin.graphics;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The range <code>Element({x, y, ...}, region)</code> of a plot, which takes the place of one range
 * per variable: the plot is drawn over the bounding box of the region, restricted to the region.
 *
 * <p>
 * A direction without bounds gets a finite range: <code>-1</code> to <code>1</code> if the region has
 * no bound in any direction, otherwise a range as long as the longest bounded one, which starts at
 * the finite bound or has its middle at <code>0</code>.
 */
public final class RegionDomain {

  /** The time for the bounds of a region which are derived from its condition. */
  private static final long BOUNDS_MILLIS = 5_000L;

  private final ISymbol[] variables;
  private final IExpr membership;
  private final IAST bounds;

  private RegionDomain(ISymbol[] variables, IExpr membership, IAST bounds) {
    this.variables = variables;
    this.membership = membership;
    this.bounds = bounds;
  }

  /** Whether the second argument of a plot is of the form <code>Element(variables, region)</code>. */
  public static boolean isRangeOf(IAST plot) {
    return plot.argSize() >= 2 && plot.arg2().isAST(S.Element, 3);
  }

  /**
   * @param range the second argument of a plot
   * @param dimension the number of variables of the plot
   * @return <code>null</code> if <code>range</code> is no region over that many variables, or if
   *         the region has no known bounds
   */
  public static RegionDomain of(IExpr range, int dimension, EvalEngine engine) {
    if (!range.isAST(S.Element, 3) || !range.first().isList()
        || range.first().argSize() != dimension) {
      return null;
    }
    final IAST names = (IAST) range.first();
    final ISymbol[] variables = new ISymbol[dimension];
    for (int i = 0; i < dimension; i++) {
      if (!names.get(i + 1).isVariable()) {
        return null;
      }
      variables[i] = (ISymbol) names.get(i + 1);
    }
    final IExpr region = engine.evaluate(range.second());
    // evaluated with the variables of the plot, because a region can have bound variables with the
    // same names
    final IExpr membership = engine.evaluate(F.RegionMember(region, names));
    final IExpr bounds = bounds(region, membership, names, engine);
    return bounds.isPresent() ? new RegionDomain(variables, membership, finite((IAST) bounds))
        : null;
  }

  /** The pairs of bounds of a region, or {@link F#NIL} if they aren't known. */
  @AllowNIL
  private static IExpr bounds(IExpr region, IExpr membership, IAST names, EvalEngine engine) {
    final IExpr bounds = engine.evaluate(F.unaryAST1(S.RegionBounds, region));
    if (isBounds(bounds, names.argSize())) {
      return bounds;
    }
    // a region without bounds of its own has the ones of its condition
    if (!membership.isFree(S.RegionMember, true)) {
      return F.NIL;
    }
    final IExpr derived = TimeLimits.evaluateOrNil(
        F.unaryAST1(S.RegionBounds, F.binaryAST2(S.ImplicitRegion, membership, names)),
        BOUNDS_MILLIS);
    return isBounds(derived, names.argSize()) ? derived : F.NIL;
  }

  private static boolean isBounds(IExpr bounds, int dimension) {
    return bounds.isList() && bounds.argSize() == dimension && ((IAST) bounds)
        .forAll(pair -> pair.isList2() && isBound(pair.first()) && isBound(pair.second()));
  }

  private static boolean isBound(IExpr bound) {
    return !isFinite(bound) || bound.isNumericFunction();
  }

  private static boolean isFinite(IExpr bound) {
    return !bound.isInfinity() && !bound.isNegativeInfinity();
  }

  /** The <code>bounds</code> with a finite range in every direction. */
  private static IAST finite(IAST bounds) {
    double longest = 0.0;
    for (IExpr pair : bounds) {
      if (isFinite(pair.first()) && isFinite(pair.second())) {
        longest = Math.max(longest, pair.second().evalf() - pair.first().evalf());
      }
    }
    final IExpr length = longest > 0.0 ? F.num(longest) : F.C2;
    final IExpr half = longest > 0.0 ? F.num(longest / 2.0) : F.C1;
    return bounds.map(pair -> {
      final boolean lower = isFinite(pair.first());
      final boolean upper = isFinite(pair.second());
      if (lower && upper) {
        return pair;
      }
      if (lower) {
        return F.list(pair.first(), F.Plus(pair.first(), length));
      }
      return upper ? F.list(F.Subtract(pair.second(), length), pair.second())
          : F.list(half.negate(), half);
    }, 1);
  }

  /** The condition for a point of the variables to lie in the region. */
  public IExpr membership() {
    return membership;
  }

  /** The <code>call</code> with the ranges of the bounding box in place of its second argument. */
  public IAST withRanges(IAST call) {
    final IASTAppendable result = F.ast(call.head(), call.argSize() + variables.length);
    result.append(call.arg1());
    for (int i = 0; i < variables.length; i++) {
      final IExpr bound = bounds.get(i + 1);
      result.append(F.List(variables[i], bound.first(), bound.second()));
    }
    for (int i = 3; i < call.size(); i++) {
      result.append(call.get(i));
    }
    return result;
  }

  /**
   * Whether the region is its bounding box: each part of its condition bounds one variable by
   * numbers.
   */
  private boolean isBox() {
    if (membership.isAnd()) {
      return ((IAST) membership).forAll(this::isBoundOfVariable);
    }
    return membership.isTrue() || isBoundOfVariable(membership);
  }

  /** Whether <code>condition</code> is like <code>0 <= x</code> or <code>0 <= x <= 1</code>. */
  private boolean isBoundOfVariable(IExpr condition) {
    if (!condition.isAST(S.LessEqual) && !condition.isAST(S.Less)
        && !condition.isAST(S.GreaterEqual) && !condition.isAST(S.Greater)) {
      return false;
    }
    int count = 0;
    for (IExpr arg : (IAST) condition) {
      if (arg.isVariable()) {
        count++;
      } else if (!arg.isNumericFunction(true)) {
        return false;
      }
    }
    return count == 1;
  }

  /**
   * The <code>RegionFunction</code> of a plot: a point has to lie in the region and to satisfy the
   * <code>RegionFunction</code> given. A region which is its bounding box adds no condition, because
   * the rounded coordinates of the last samples can lie outside of it.
   *
   * @param offset the number of arguments which the plot hands over before the variables
   * @param given the value of the option, or {@link F#NIL}
   * @return <code>given</code> if the region adds no condition
   */
  public IExpr regionFunction(int offset, IExpr given) {
    return isBox() ? given
        : DependentRange.regionFunction(membership(), variables, offset, given);
  }

  /**
   * The <code>call</code> as a plot over the bounding box with a <code>RegionFunction</code>.
   *
   * @param offset the number of arguments of the <code>RegionFunction</code> before the variables,
   *        or {@link DependentRange#PREDICATE} for the plot of a predicate, which is drawn in the
   *        whole box
   */
  public IAST rewrite(IAST call, int offset) {
    final IAST ranges = withRanges(call);
    if (offset == DependentRange.PREDICATE) {
      return ranges;
    }
    final IASTAppendable result = F.ast(call.head(), ranges.argSize() + 1);
    IExpr given = F.NIL;
    for (int i = 1; i < ranges.size(); i++) {
      final IExpr arg = ranges.get(i);
      // the options can be in a list
      final boolean optionList = i > variables.length + 1 && arg.isListOfRules(true);
      for (IExpr option : optionList ? (IAST) arg : F.list(arg)) {
        if (option.isRuleAST() && option.first() == S.RegionFunction) {
          given = given.orElse(option.second());
        } else {
          result.append(option);
        }
      }
    }
    final IExpr region = regionFunction(offset, given);
    if (region.isPresent()) {
      result.append(F.Rule(S.RegionFunction, region));
    }
    return result;
  }
}
