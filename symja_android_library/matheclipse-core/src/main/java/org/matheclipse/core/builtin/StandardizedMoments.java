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
    if (dist.isAST(S.LevyDistribution) || dist.isAST(S.LandauDistribution)) {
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
    if (dist.isAST(S.ParetoDistribution) && (n == 2 || n == 3)) {
      // 3*(a-2)*(3*a^2+a+2)/(a*(a-3)*(a-4))
      final IExpr a = dist.arg2();
      return piecewise(F.Divide(
          F.Times(F.C3, F.Plus(F.CN2, a), F.Plus(F.C2, a, F.Times(F.C3, F.Sqr(a)))),
          F.Times(a, F.Plus(F.CN3, a), F.Plus(F.CN4, a))), F.Greater(a, F.C4));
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
    if (dist.isAST(S.SechDistribution)) {
      return F.C5;
    }
    if (dist.isAST(S.FrechetDistribution) && (n == 2 || n == 3)) {
      return F.Piecewise(
          F.list(F.list(kurtosisOfMoments(k -> reciprocalGammaMoment(dist.arg1(), k)),
              F.Greater(dist.arg1(), F.C4))),
          F.CInfinity);
    }
    if (dist.isAST(S.StableDistribution)) {
      return stableMoment(dist, F.C3);
    }
    if (dist.isAST(S.UniformSumDistribution)) {
      return F.Subtract(F.C3, F.Divide(F.QQ(6, 5), dist.arg1()));
    }
    if (dist.isAST(S.PowerDistribution, 3)) {
      final IExpr a = dist.arg2();
      return F.Times(F.C3, F.Plus(F.C4, F.Times(F.C5, F.Sqr(a)), F.Times(F.C3, F.Power(a, F.C3))),
          F.Power(F.Times(a, F.Plus(F.C3, a), F.Plus(F.C4, a)), F.CN1));
    }
    if (dist.isAST(S.BirnbaumSaundersDistribution, 3)) {
      // (48+360*a^2+633*a^4)/(4+5*a^2)^2
      final IExpr square = F.Sqr(dist.arg1());
      return F.Times(
          F.Plus(F.ZZ(48), F.Times(F.ZZ(360), square), F.Times(F.ZZ(633), F.Sqr(square))),
          F.Power(F.Plus(F.C4, F.Times(F.C5, square)), F.CN2));
    }
    if (dist.isAST(S.SuzukiDistribution, 3)) {
      return kurtosisOfMoments(k -> suzukiMoment(dist.arg2(), k));
    }
    if (dist.isAST(S.PERTDistribution, 3) && dist.arg1().isList2()) {
      // 21*(b-a)^2/((5*b-a-4*c)*(b-5*a+4*c)) of the beta distribution with a+b=6
      final IExpr a = dist.arg1().first();
      final IExpr b = dist.arg1().second();
      final IExpr c = F.Times(F.C4, dist.arg2());
      return F.Times(F.ZZ(21), F.Sqr(F.Subtract(b, a)),
          F.Power(F.Times(F.Plus(F.Times(F.C5, b), F.Negate(a), F.Negate(c)),
              F.Plus(b, F.Times(F.CN5, a), c)), F.CN1));
    }
    if (dist.isAST(S.WaringYuleDistribution)) {
      return waringYuleKurtosis(dist.arg1(), n == 1 ? F.C1 : dist.arg2());
    }
    if (dist.isAST(S.HypergeometricDistribution, 4)) {
      return hypergeometricKurtosis(dist.arg1(), dist.arg2(), dist.arg3());
    }
    return F.NIL;
  }

  /**
   * The skewness of a distribution with valid parameters.
   *
   * @return {@link F#NIL} if there is no closed form for the distribution
   */
  static @AllowNIL IExpr skewness(IAST dist) {
    if (dist.isAST(S.LandauDistribution)) {
      return S.Indeterminate;
    }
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
      return piecewise(skewnessOfMoments(k -> cosecantMoment(dist.arg1(), k)),
          F.Greater(dist.arg1(), F.C3));
    }
    final int n = dist.argSize();
    if (dist.isAST(S.FrechetDistribution) && (n == 2 || n == 3)) {
      return F.Piecewise(
          F.list(F.list(skewnessOfMoments(k -> reciprocalGammaMoment(dist.arg1(), k)),
              F.Greater(dist.arg1(), F.C3))),
          F.CInfinity);
    }
    if (dist.isAST(S.StableDistribution)) {
      return stableMoment(dist, F.C0);
    }
    if (dist.isAST(S.SuzukiDistribution, 3)) {
      return skewnessOfMoments(k -> suzukiMoment(dist.arg2(), k));
    }
    if (dist.isAST(S.KumaraswamyDistribution, 3)) {
      return skewnessOfMoments(k -> F.Times(dist.arg2(),
          F.Beta(dist.arg2(), F.Plus(F.C1, F.Divide(F.ZZ(k), dist.arg1())))));
    }
    if (dist.isAST(S.TukeyLambdaDistribution, 2)) {
      return piecewise(F.C0, F.Greater(dist.arg1(), F.QQ(-1, 3)));
    }
    if (dist.isAST(S.PolyaAeppliDistribution, 3)) {
      // (1+4*p+p^2)/((1+p)*Sqrt(t*(1+p)))
      final IExpr p = dist.arg2();
      final IExpr next = F.Plus(F.C1, p);
      return F.Times(F.Plus(F.C1, F.Times(F.C4, p), F.Sqr(p)), F.Power(next, F.CN1),
          F.Power(F.Times(dist.arg1(), next), F.CN1D2));
    }
    if (dist.isAST(S.BorelTannerDistribution, 3)) {
      // (1+2*a)/Sqrt((1-a)*a*n)
      final IExpr a = dist.arg1();
      return F.Times(F.Plus(F.C1, F.Times(F.C2, a)),
          F.Power(F.Times(F.Subtract(F.C1, a), a, dist.arg2()), F.CN1D2));
    }
    if (dist.isAST(S.BetaPrimeDistribution, 3)) {
      final IExpr a = dist.arg1();
      final IExpr b = dist.arg2();
      return piecewise(
          F.Times(F.C2, F.Plus(F.CN1, F.Times(F.C2, a), b), F.Power(F.Plus(F.CN3, b), F.CN1),
              F.Power(F.Times(a, F.Plus(F.CN1, a, b), F.Power(F.Plus(F.CN2, b), F.CN1)),
                  F.CN1D2)),
          F.Greater(b, F.C3));
    }
    if (dist.isAST(S.BetaBinomialDistribution, 4)) {
      final IExpr a = dist.arg1();
      final IExpr b = dist.arg2();
      final IExpr m = dist.arg3();
      return F.Times(F.Subtract(b, a), F.Plus(a, b, F.Times(F.C2, m)),
          F.Power(F.Plus(F.C2, a, b), F.CN1),
          F.Power(F.Times(a, b, m, F.Plus(a, b, m), F.Power(F.Plus(F.C1, a, b), F.CN1)),
              F.CN1D2));
    }
    if (dist.isAST(S.LogSeriesDistribution, 2)) {
      return logSeriesSkewness(dist.arg1());
    }
    if (dist.isAST(S.WaringYuleDistribution)) {
      // (1+a)*(a-1+2*b)/((a-3)*Sqrt(a*b*(a+b-1)/(a-2)))
      final IExpr a = dist.arg1();
      final IExpr b = n == 1 ? F.C1 : dist.arg2();
      return piecewise(
          F.Times(F.Plus(F.C1, a), F.Plus(F.CN1, a, F.Times(F.C2, b)),
              F.Power(F.Plus(F.CN3, a), F.CN1),
              F.Power(F.Times(a, b, F.Plus(F.CN1, a, b), F.Power(F.Plus(F.CN2, a), F.CN1)),
                  F.CN1D2)),
          F.Greater(a, F.C3));
    }
    return F.NIL;
  }

  /** The value for the index <code>2</code>, a normal distribution; there is no other. */
  private static @AllowNIL IExpr stableMoment(IAST dist, IExpr normal) {
    if (dist.argSize() < 2) {
      return F.NIL;
    }
    // the type of the parameters may stand in front of the index
    final IExpr index = dist.argSize() == 4 ? dist.arg1() : dist.arg2();
    return piecewise(normal, F.Equal(index, F.C2));
  }

  private static IExpr logSeriesSkewness(IExpr c) {
    // -(2*c^2+3*c*L+(1+c)*L^2)/((c+L)*Sqrt(-c*(c+L))) with L=Log(1-c)
    final IExpr log = F.Log(F.Subtract(F.C1, c));
    final IExpr sum = F.Plus(c, log);
    return F.Times(F.CN1,
        F.Plus(F.Times(F.C2, F.Sqr(c)), F.Times(F.C3, c, log),
            F.Times(F.Plus(F.C1, c), F.Sqr(log))),
        F.Power(sum, F.CN1), F.Power(F.Times(F.CN1, c, sum), F.CN1D2));
  }

  private static IExpr waringYuleKurtosis(IExpr a, IExpr b) {
    final IExpr a1 = F.Plus(F.CN1, a);
    final IExpr factor =
        F.Times(F.C3, F.Plus(F.C2, a, F.Times(F.C3, F.Sqr(a))));
    return piecewise(
        F.Times(F.Plus(F.CN2, a),
            F.Plus(F.Times(F.Sqr(a1), a, F.Plus(F.C5, a)), F.Times(a1, factor, b),
                F.Times(factor, F.Sqr(b))),
            F.Power(F.Times(F.Plus(F.CN4, a), F.Plus(F.CN3, a), a, b, F.Plus(a1, b)), F.CN1)),
        F.Greater(a, F.C4));
  }

  /** The kurtosis for <code>n</code> of <code>m</code> elements, <code>s</code> of one kind. */
  private static IExpr hypergeometricKurtosis(IExpr n, IExpr s, IExpr m) {
    final IExpr rest = F.Times(n, F.Subtract(m, n));
    final IExpr other = F.Times(s, F.Subtract(m, s));
    if (n.isZero() || s.isZero() || n.equals(m) || s.equals(m)) {
      // a constant
      return S.Indeterminate;
    }
    if (m.isNumEqualInteger(F.C2) || m.isNumEqualInteger(F.C3)) {
      // two values with the probabilities 1/m and 1-1/m
      return F.Plus(F.CN3, F.Times(F.Sqr(m), F.Power(F.Plus(F.CN1, m), F.CN1)));
    }
    return F.Times(F.Plus(F.CN1, m), F.Sqr(m),
        F.Plus(F.Times(m, F.Plus(F.C1, m)), F.Times(F.CN6, rest),
            F.Times(F.C3, other, F.Power(m, F.CN2),
                F.Plus(F.Times(F.Sqr(m), F.Plus(F.CN2, n)), F.Times(F.C6, rest),
                    F.Times(F.CN1, m, F.Sqr(n))))),
        F.Power(F.Times(F.Plus(F.CN3, m), F.Plus(F.CN2, m), rest, other), F.CN1));
  }

  /**
   * The central moment of order <code>r</code> of <code>FrechetDistribution(a, b)</code> from the
   * moments <code>b^k*Gamma(1-k/a)</code>.
   */
  static IExpr frechetCentralMoment(IAST dist, int r) {
    final IExpr shape = dist.arg1();
    final IExpr negatedMean = F.Negate(reciprocalGammaMoment(shape, 1));
    final IASTAppendable sum = F.PlusAlloc(r + 1);
    for (int k = 2; k <= r; k++) {
      sum.append(F.Times(F.Binomial(F.ZZ(r), F.ZZ(k)), F.Power(dist.arg2(), F.ZZ(r)),
          reciprocalGammaMoment(shape, k), F.Power(negatedMean, F.ZZ(r - k))));
    }
    // the terms of order 0 and 1 have the same power of the mean
    sum.append(F.Times(F.ZZ(1 - r), F.Power(dist.arg2(), F.ZZ(r)),
        F.Power(negatedMean, F.ZZ(r))));
    return F.Piecewise(F.list(F.list(sum, F.Greater(shape, F.ZZ(r)))), F.CInfinity);
  }

  /**
   * The third central moment <code>2*a*(1+a)*k^3/((a-1)^3*(a-2)*(a-3))</code> of
   * <code>ParetoDistribution(k, a)</code> for <code>a&gt;3</code>, also with a location as third
   * parameter.
   */
  static IExpr paretoThirdCentralMoment(IAST dist) {
    final IExpr a = dist.arg2();
    final IExpr numerator = F.Times(F.C2, a, F.Plus(F.C1, a), F.Power(dist.arg1(), F.C3));
    final IExpr denominator =
        F.Times(F.Power(F.Plus(F.CN1, a), F.C3), F.Plus(F.CN2, a), F.Plus(F.CN3, a));
    return piecewise(F.Divide(numerator, denominator), F.Greater(a, F.C3));
  }

  /**
   * The moment of order <code>n</code> of <code>ParetoDistribution(k, a, m)</code> for
   * <code>a&gt;n</code>: <code>Sum(Binomial(n,j)*m^(n-j)*k^j*j!/((a-1)*(a-2)*...*(a-j)),
   * {j,0,n})</code>.
   */
  static IExpr paretoMoment(IAST dist, int n) {
    final IExpr a = dist.arg2();
    final IASTAppendable sum = F.PlusAlloc(n + 1);
    IExpr falling = F.C1;
    for (int j = 0; j <= n; j++) {
      if (j > 0) {
        falling = F.Times(falling, F.Plus(F.ZZ(-j), a));
      }
      sum.append(F.Times(F.Binomial(F.ZZ(n), F.ZZ(j)), F.Factorial(F.ZZ(j)),
          j == n ? F.C1 : F.Power(dist.arg3(), F.ZZ(n - j)),
          j == 0 ? F.C1 : F.Power(dist.arg1(), F.ZZ(j)), F.Power(falling, F.CN1)));
    }
    return piecewise(sum, F.Greater(a, F.ZZ(n)));
  }

  /** The moment <code>Gamma(1-k/a)</code> of a Frechet distribution with the scale 1. */
  private static IExpr reciprocalGammaMoment(IExpr shape, int k) {
    return F.Gamma(F.Plus(F.C1, F.Divide(F.ZZ(-k), shape)));
  }

  /**
   * The moment <code>2^(k/2)*Gamma(1+k/2)*E^(k^2*n^2/2)</code> of a Suzuki distribution with the
   * location 0.
   */
  private static IExpr suzukiMoment(IExpr n, int k) {
    return F.Times(F.Power(F.C2, F.QQ(k, 2)), F.Gamma(F.Plus(F.C1, F.QQ(k, 2))),
        F.Exp(F.Times(F.QQ(k * k, 2), F.Sqr(n))));
  }

  /** The skewness from the first three moments about zero. */
  private static IExpr skewnessOfMoments(IntFunction<IExpr> moment) {
    final IExpr m1 = moment.apply(1);
    final IExpr m2 = moment.apply(2);
    return F.Times(
        F.Plus(F.Times(F.C2, F.Power(m1, F.C3)), F.Times(F.CN3, m1, m2), moment.apply(3)),
        F.Power(F.Subtract(m2, F.Sqr(m1)), F.QQ(-3, 2)));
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
      return F.Piecewise(
          F.list(F.list(scaled(piece.arg1(), variance, exponent), piece.arg2())), ratio.second());
    }
    final IExpr value = isSinglePiece(variance) ? variance.first().first().first() : variance;
    return F.Times(ratio, F.PowerExpand(F.Power(value, exponent)));
  }

  /**
   * <code>Piecewise({{value, condition}}, Indeterminate)</code> or the same with the default
   * <code>Infinity</code>
   */
  private static boolean isSinglePiece(IExpr expr) {
    return expr.isAST(S.Piecewise, 3)
        && (expr.second().isIndeterminate() || expr.second().isInfinity())
        && expr.first().isList1() && expr.first().first().isList2();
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
    IExpr elsewhere = S.Indeterminate;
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
        elsewhere = base.second();
      } else if (!elsewhere.equals(base.second())) {
        return expr;
      } else if (!strongest.first().equals(condition.first())) {
        return expr;
      } else if (condition.second().greater(strongest.second()).isTrue()) {
        strongest = condition;
      }
      values.append(factor.isPower() ? F.PowerExpand(F.Power(value, factor.exponent())) : value);
    }
    return strongest == null ? expr
        : F.Piecewise(F.list(F.list(values.oneIdentity1(), strongest)), elsewhere);
  }
}
