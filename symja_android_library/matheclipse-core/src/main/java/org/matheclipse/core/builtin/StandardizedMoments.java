package org.matheclipse.core.builtin;

import java.util.function.IntFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Closed forms of the skewness and the kurtosis of distributions which don't define their own, and
 * the central moments of order 3 and 4 which follow from them.
 */
final class StandardizedMoments {

  private StandardizedMoments() {}

  /**
   * The kurtosis of a distribution with valid parameters.
   *
   * @return {@link F#NIL} if there is no closed form for the distribution
   */
  static @AllowNIL IExpr kurtosis(IAST dist) {
    final int n = dist.argSize();
    if (dist.isAST(S.StudentTDistribution) && (n == 1 || n == 3)) {
      final IExpr df = dist.last();
      return piecewise(F.Plus(F.C3, F.Divide(F.C6, F.Plus(F.CN4, df))), F.Greater(df, F.C4));
    }
    if (dist.isAST(S.DiscreteUniformDistribution, 2) && dist.arg1().isList2()) {
      final IExpr size = F.Plus(F.C1, F.Negate(dist.arg1().first()), dist.arg1().second());
      return F.Times(F.QQ(3, 5),
          F.Subtract(F.C3, F.Divide(F.C4, F.Plus(F.CN1, F.Sqr(size)))));
    }
    if (dist.isAST(S.ArcSinDistribution)) {
      return F.C3D2;
    }
    if (dist.isAST(S.WignerSemicircleDistribution)) {
      return F.C2;
    }
    if (dist.isAST(S.TriangularDistribution)) {
      return F.QQ(12, 5);
    }
    if (dist.isAST(S.LevyDistribution)) {
      return S.Indeterminate;
    }
    if (dist.isAST(S.MoyalDistribution)) {
      return F.C7;
    }
    if (dist.isAST(S.PoissonDistribution, 2)) {
      return F.Plus(F.C3, F.Power(dist.arg1(), F.CN1));
    }
    if (dist.isAST(S.LaplaceDistribution)) {
      return F.C6;
    }
    if (dist.isAST(S.ExtremeValueDistribution)) {
      return F.QQ(27, 5);
    }
    if (dist.isAST(S.UniformDistribution, 2) && dist.arg1().isList2()
        && !dist.arg1().first().isList()) {
      return F.QQ(9, 5);
    }
    if (dist.isAST(S.RayleighDistribution)) {
      // (32-3*Pi^2)/(4-Pi)^2
      return F.Times(F.Plus(F.ZZ(32), F.Times(F.CN3, F.Sqr(S.Pi))),
          F.Power(F.Subtract(F.C4, S.Pi), F.CN2));
    }
    if (dist.isAST(S.NegativeBinomialDistribution, 3)) {
      // 3+(6+p^2/(1-p))/n
      final IExpr p = dist.arg2();
      return F.Plus(F.C3, F.Divide(F.Plus(F.C6, F.Divide(F.Sqr(p), F.Subtract(F.C1, p))),
          dist.arg1()));
    }
    if (dist.isAST(S.BetaDistribution, 3)) {
      final IExpr a = dist.arg1();
      final IExpr b = dist.arg2();
      final IExpr sum = F.Plus(a, b);
      // 3*(1+a+b)*(a*b*(a+b-6)+2*(a+b)^2)/(a*b*(2+a+b)*(3+a+b))
      return F.Times(F.C3, F.Plus(F.C1, a, b),
          F.Plus(F.Times(a, b, F.Plus(F.ZZ(-6), a, b)), F.Times(F.C2, F.Sqr(sum))),
          F.Power(F.Times(a, b, F.Plus(F.C2, a, b), F.Plus(F.C3, a, b)), F.CN1));
    }
    if (dist.isAST(S.JohnsonDistribution) && dist.arg1().isString("SN")) {
      return F.C3;
    }
    if (dist.isAST(S.MaxwellDistribution)) {
      // (-192+16*Pi+15*Pi^2)/(8-3*Pi)^2
      return F.Times(F.Plus(F.ZZ(-192), F.Times(F.ZZ(16), S.Pi), F.Times(F.ZZ(15), F.Sqr(S.Pi))),
          F.Power(F.Plus(F.C8, F.Times(F.CN3, S.Pi)), F.CN2));
    }
    if (dist.isAST(S.WeibullDistribution) && (n == 2 || n == 3)) {
      return kurtosisOfMoments(k -> gammaMoment(dist.arg1(), k));
    }
    if (dist.isAST(S.KumaraswamyDistribution, 3)) {
      return kurtosisOfMoments(k -> F.Times(dist.arg2(),
          F.Beta(dist.arg2(), F.Plus(F.C1, F.Divide(F.ZZ(k), dist.arg1())))));
    }
    if (dist.isAST(S.LogLogisticDistribution, 3)) {
      return piecewise(kurtosisOfMoments(k -> cosecantMoment(dist.arg1(), k)),
          F.Greater(dist.arg1(), F.C4));
    }
    return F.NIL;
  }

  /**
   * The skewness of a distribution with valid parameters.
   *
   * @return {@link F#NIL} if there is no closed form for the distribution
   */
  static @AllowNIL IExpr skewness(IAST dist) {
    if (dist.isAST(S.TriangularDistribution, 3) && dist.arg1().isList2()) {
      final IExpr a = dist.arg1().first();
      final IExpr b = dist.arg1().second();
      final IExpr c = dist.arg2();
      // Sqrt(2)*(a+b-2*c)*(2*a-b-c)*(a-2*b+c)/(5*(a^2+b^2+c^2-a*b-a*c-b*c)^(3/2))
      return F.Times(F.C1D5, F.CSqrt2, F.Plus(a, b, F.Times(F.CN2, c)),
          F.Plus(F.Times(F.C2, a), F.Negate(b), F.Negate(c)),
          F.Plus(a, F.Times(F.CN2, b), c),
          F.Power(F.Plus(F.Sqr(a), F.Sqr(b), F.Sqr(c), F.Times(F.CN1, a, b), F.Times(F.CN1, a, c),
              F.Times(F.CN1, b, c)), F.QQ(-3, 2)));
    }
    if (dist.isAST(S.MoyalDistribution)) {
      return F.Times(F.ZZ(28), F.CSqrt2, F.Zeta(F.C3), F.Power(S.Pi, F.CN3));
    }
    if (dist.isAST(S.JohnsonDistribution) && dist.arg1().isString("SN")) {
      return F.C0;
    }
    if (dist.isAST(S.LogLogisticDistribution, 3)) {
      final IExpr m1 = cosecantMoment(dist.arg1(), 1);
      final IExpr m2 = cosecantMoment(dist.arg1(), 2);
      final IExpr m3 = cosecantMoment(dist.arg1(), 3);
      return piecewise(
          F.Times(F.Plus(F.Times(F.C2, F.Power(m1, F.C3)), F.Times(F.CN3, m1, m2), m3),
              F.Power(F.Subtract(m2, F.Sqr(m1)), F.QQ(-3, 2))),
          F.Greater(dist.arg1(), F.C3));
    }
    return F.NIL;
  }

  /** The moment <code>Gamma(1+k/a)</code> of a Weibull distribution with the scale 1. */
  private static IExpr gammaMoment(IExpr shape, int k) {
    return F.Gamma(F.Plus(F.C1, F.Divide(F.ZZ(k), shape)));
  }

  /** The moment <code>(k*Pi/g)*Csc(k*Pi/g)</code> of a log-logistic distribution with scale 1. */
  private static IExpr cosecantMoment(IExpr shape, int k) {
    final IExpr angle = F.Times(F.ZZ(k), S.Pi, F.Power(shape, F.CN1));
    return F.Times(angle, F.Csc(angle));
  }

  /** The kurtosis from the first four moments about zero. */
  private static IExpr kurtosisOfMoments(IntFunction<IExpr> moment) {
    final IExpr m1 = moment.apply(1);
    final IExpr m2 = moment.apply(2);
    return F.Times(
        F.Plus(F.Times(F.CN3, F.Power(m1, F.C4)), F.Times(F.C6, F.Sqr(m1), m2),
            F.Times(F.CN4, m1, moment.apply(3)), moment.apply(4)),
        F.Power(F.Subtract(m2, F.Sqr(m1)), F.CN2));
  }

  private static IExpr piecewise(IExpr value, IExpr condition) {
    return F.Piecewise(F.list(F.list(value, condition)), S.Indeterminate);
  }

  /**
   * The central moment <code>ratio*variance^exponent</code>. A moment of higher order exists only
   * if the variance exists, so the condition of a piecewise ratio includes the one of the variance.
   */
  static IExpr scaled(IExpr ratio, IExpr variance, IExpr exponent) {
    if (isSinglePiece(ratio)) {
      final IAST piece = (IAST) ratio.first().first();
      return piecewise(scaled(piece.arg1(), variance, exponent), piece.arg2());
    }
    final IExpr value = isSinglePiece(variance) ? variance.first().first().first() : variance;
    return F.Times(ratio, F.PowerExpand(F.Power(value, exponent)));
  }

  /** <code>Piecewise({{value, condition}}, Indeterminate)</code> */
  private static boolean isSinglePiece(IExpr expr) {
    return expr.isAST(S.Piecewise, 3) && expr.second().isIndeterminate() && expr.first().isList1()
        && expr.first().first().isList2();
  }

  /**
   * The product of powers of single pieces with bounds of the same variable, like
   * <code>Piecewise({{0,n&gt;3}},Indeterminate)*Piecewise({{v,n&gt;2}},Indeterminate)^(3/2)</code>,
   * as one piece with the strongest bound.
   *
   * @return <code>expr</code> itself if it has another form
   */
  static IExpr mergePieces(IExpr expr) {
    if (!expr.isTimes()) {
      return expr;
    }
    final IASTAppendable values = F.TimesAlloc(expr.argSize());
    IExpr strongest = null;
    for (IExpr factor : (IAST) expr) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      if (!isSinglePiece(base)) {
        values.append(factor);
        continue;
      }
      final IExpr value = base.first().first().first();
      final IExpr condition = base.first().first().second();
      if (!condition.isAST(S.Greater, 3) || !condition.second().isReal()
          || factor.isPower() && !factor.exponent().isPositive()) {
        return expr;
      }
      if (strongest == null) {
        strongest = condition;
      } else if (!strongest.first().equals(condition.first())) {
        return expr;
      } else if (condition.second().greater(strongest.second()).isTrue()) {
        strongest = condition;
      }
      values.append(factor.isPower() ? F.PowerExpand(F.Power(value, factor.exponent())) : value);
    }
    return strongest == null ? expr : piecewise(values.oneIdentity1(), strongest);
  }
}
