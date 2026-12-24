package org.matheclipse.core.interfaces.statistics;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Cumulative distribution function
 *
 */
public interface ICDF extends IDistribution {
  static final IExpr CDF_NUMERIC_THRESHOLD = F.num(1e-14);

  public IExpr cdf(IAST dist, IExpr x, EvalEngine engine);

  public IExpr inverseCDF(IAST dist, IExpr x, EvalEngine engine);

  /**
   * The survival function <code>1 - CDF(dist, x)</code>.
   *
   * <p>
   * Implement this only if the distribution has a closed form which is simpler than the literal
   * <code>1 - CDF(dist, x)</code>; otherwise
   * {@link org.matheclipse.core.builtin.StatisticsFunctions} falls back to that difference.
   *
   * @return {@link F#NIL} if no dedicated closed form is available
   */
  default IExpr survivalFunction(IAST dist, IExpr x, EvalEngine engine) {
    return F.NIL;
  }

  /**
   * The probability <code>P(X &lt; x)</code> of the values below <code>x</code>, which differs from
   * <code>CDF(dist, x)</code> by the probability of <code>x</code> itself.
   *
   * @return {@link F#NIL} if it isn't known
   */
  default @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
    if (dist.isContinuousDistribution()) {
      return F.CDF(dist, x);
    }
    return dist.isDiscreteDistribution() ? F.Subtract(F.CDF(dist, x), F.PDF(dist, x)) : F.NIL;
  }

  /**
   * {@link #cdfBelow(IAST, IExpr, EvalEngine)} of any expression.
   *
   * @return {@link F#NIL} if <code>dist</code> is no distribution with a CDF, or if the
   *         probability isn't known
   */
  static @AllowNIL IExpr below(IExpr dist, IExpr x, EvalEngine engine) {
    ICDF evaluator = dist.isAST() ? ((IAST) dist).headInstanceOf(ICDF.class) : null;
    return evaluator == null ? F.NIL : evaluator.cdfBelow((IAST) dist, x, engine);
  }

  /**
   * The inverse of the survival function, <code>InverseCDF(dist, 1 - q)</code>.
   *
   * <p>
   * Implement this only if the quantile of the upper tail can be computed without the difference
   * <code>1 - q</code>, which is rounded to <code>1.0</code> for a small machine number
   * <code>q</code>.
   *
   * @return {@link F#NIL} if there is no dedicated form for <code>q</code>
   */
  default @AllowNIL IExpr inverseSurvivalFunction(IAST dist, IExpr q, EvalEngine engine) {
    return F.NIL;
  }

}
