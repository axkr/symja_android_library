package org.matheclipse.core.interfaces.statistics;

import org.hipparchus.distribution.RealDistribution;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Any distribution for which an analytic expression of the mean exists should implement
 * {@link IDistribution}.
 *
 * <p>
 * The function is used in {@link S#Expectation} to provide the mean of a given
 * {@link IDistribution}.
 */
public interface IDistribution {
  /** {@link #kind(IAST)} of a continuous distribution. */
  int CONTINUOUS = 1;
  /** {@link #kind(IAST)} of a discrete distribution. */
  int DISCRETE = 2;
  /** {@link #kind(IAST)} of a distribution which is neither continuous nor discrete. */
  int MIXED = 3;

  /**
   * Whether this particular distribution is {@link #CONTINUOUS}, {@link #DISCRETE} or
   * {@link #MIXED}, for a distribution built from other ones whose kind it takes; <code>0</code>
   * where the class of the evaluator decides.
   *
   * @param distribution the distribution expression
   */
  default int kind(IAST distribution) {
    return 0;
  }

  /**
   * The {@link #kind(IAST)} of a distribution built from <code>components</code>.
   *
   * @param components a list of distributions
   */
  static int commonKind(IAST components) {
    if (components.forAll(IExpr::isContinuousDistribution)) {
      return CONTINUOUS;
    }
    return components.forAll(IExpr::isDiscreteDistribution) ? DISCRETE : MIXED;
  }

  /** Whether <code>distribution</code> is one of the {@link #MIXED} kind. */
  static boolean isMixed(IExpr distribution) {
    if (!distribution.isAST()) {
      return false;
    }
    final IDistribution evaluator =
        ((IAST) distribution).headInstanceOf(IDistribution.class);
    return evaluator != null && evaluator.kind((IAST) distribution) == MIXED;
  }

  default RealDistribution dist() {
    return null;
  }

  /**
   * Test if the parameters are consistent.
   *
   * @param distribution
   * @return the distribution or otherwise {@link F#NIL} if the parameters are not consistent
   */
  default IAST checkParameters(IAST distribution) {
    return distribution;
  }

  /**
   * The assumptions the parameters of this distribution have to fulfill, as a single boolean
   * expression (typically an {@link S#And} of inequalities).
   *
   * <p>
   * Used by {@link S#DistributionParameterQ}: the expression is evaluated and only an explicit
   * {@link S#False} makes the distribution invalid, so symbolic parameters are considered valid.
   *
   * @return {@link F#NIL} if no assumptions are known for this distribution
   */
  default IExpr parameterAssumptions(IAST distribution) {
    return ParameterConditions.of(distribution);
  }

  IExpr mean(IAST distribution);

  IExpr median(IAST distribution);
}
