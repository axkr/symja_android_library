package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Closed forms of moments, quantiles and distribution functions. */
public class DistributionClosedFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testQuantilesOfContinuousDistributions() {
    check("Quantile(SechDistribution(1, 3), 1/4)", //
        "1+(6*Log(-1+Sqrt(2)))/Pi");
    check("Quantile(SechDistribution(m, s), q)", //
        "ConditionalExpression(Piecewise({{m+(2*s*Log(Tan(1/2*Pi*q)))/Pi,0<q<1},{-Infinity,"
            + "q<=\n0}},Infinity),0<=q<=1)");
    check("Quantile(ExponentialPowerDistribution(2, 0, 1), 1/4) // N", //
        "-0.67449");
    check("Quantile(ExponentialPowerDistribution(3, 5, 2), 1/2)", //
        "5");
    check("CDF(ExponentialPowerDistribution(3, 5, 2), Quantile(ExponentialPowerDistribution(3, 5,"
        + " 2), 0.8))", //
        "0.8");
    check("Quantile(MaxStableDistribution(1, 2, 3), 1/3)", //
        "1+2/3*(-1+1/Log(3)^3)");
    check("CDF(MaxStableDistribution(1, 2, 3), Quantile(MaxStableDistribution(1, 2, 3), 0.35))", //
        "0.35");
    check("Median(MaxStableDistribution(1, 2, 0))", //
        "1-2*Log(Log(2))");
    check("Median(TriangularDistribution({0, 5}, 1))", //
        "5-Sqrt(10)");
  }

  @Test
  public void testQuantileOfCensoredDistribution() {
    check("Quantile(CensoredDistribution({1, 4}, ExponentialDistribution(1/3)), 1/10)", //
        "1");
    check("Median(CensoredDistribution({1, 4}, ExponentialDistribution(1/3)))", //
        "3*Log(2)");
    check("Quantile(CensoredDistribution({1, 4}, ExponentialDistribution(1/3)), 9/10)", //
        "4");
  }

  @Test
  public void testMarchenkoPasturDistribution() {
    check("CDF(MarchenkoPasturDistribution(4), 1/2)", //
        "3/4");
    check("CDF(MarchenkoPasturDistribution(1/5, 2), 3.)", //
        "0.358299");
    check("CDF(MarchenkoPasturDistribution(4, 2), 20.)", //
        "0.923467");
    check("CDF(MarchenkoPasturDistribution(1/5), 9)", //
        "1");
    check("CDF(MarchenkoPasturDistribution(1/5), -2)", //
        "0");
  }

  @Test
  public void testSkewness() {
    check("Skewness(BetaPrimeDistribution(2, 9))", //
        "2*Sqrt(7/5)");
    check("Skewness(LogSeriesDistribution(1/4)) // N", //
        "3.46959");
    check("Skewness(BetaBinomialDistribution(2, 3, 7))", //
        "19/(14*Sqrt(21))");
    check("Skewness(PolyaAeppliDistribution(3, 1/4))", //
        "11/10*Sqrt(3/5)");
    check("Skewness(BorelTannerDistribution(1/5, 2))", //
        "7/(2*Sqrt(2))");
    check("Skewness(WaringYuleDistribution(12, 5)) // N", //
        "3.09588");
    check("Skewness(StableDistribution(1, 2, 0, 0, 1))", //
        "0");
    check("Skewness(KumaraswamyDistribution(2, 5)) // N", //
        "0.259981");
  }

  @Test
  public void testKurtosis() {
    check("Kurtosis(SechDistribution(m, s))", //
        "5");
    check("Kurtosis(PowerDistribution(2, 5))", //
        "21/5");
    check("Kurtosis(UniformSumDistribution(5))", //
        "69/25");
    check("Kurtosis(UniformSumDistribution(n))", //
        "3-6/(5*n)");
    check("Kurtosis(PERTDistribution({0, 5}, 2))", //
        "525/221");
    check("Kurtosis(BirnbaumSaundersDistribution(1/3, 2))", //
        "7761/1681");
    check("Kurtosis(HypergeometricDistribution(4, 6, 15))", //
        "4627/1716");
    check("Kurtosis(WaringYuleDistribution(12, 5)) // N", //
        "19.05729");
    check("Kurtosis(FrechetDistribution(9, 2)) // N", //
        "12.2289");
  }

  @Test
  public void testTailOfTruncatedNormalDistribution() {
    check("Mean(TruncatedDistribution({9, Infinity}, NormalDistribution())) // N", //
        "9.10852");
    check("Mean(TruncatedDistribution({12, Infinity}, NormalDistribution(2, 1))) // N", //
        "12.09809");
  }

  @Test
  public void testCorrelationWithConstantColumn() {
    check("Correlation({{4, 1}, {4, 5}, {4, 9}})", //
        "{{Indeterminate,Indeterminate},{Indeterminate,1}}");
    check("CorrelationFunction({3, 7, 1, 5}, {2, 1})", //
        "{3/10,-3/4}");
    check("CorrelationFunction({3, 7, 1, 5}, {-2})", //
        "{3/10,-3/4,1}");
  }

  @Test
  public void testKurtosisOfSmallPopulation() {
    check("Kurtosis(HypergeometricDistribution(1, 1, 3))", //
        "3/2");
    check("Kurtosis(HypergeometricDistribution(2, 1, 3))", //
        "3/2");
    check("Kurtosis(HypergeometricDistribution(1, 1, 2))", //
        "1");
  }

  @Test
  public void testStableDistributionWithoutType() {
    check("Kurtosis(StableDistribution(2, 0, 5, 3))", //
        "3");
    check("Skewness(StableDistribution(2, 0, 5, 3))", //
        "0");
    check("Skewness(StableDistribution(3/2, 0, 5, 3))", //
        "Indeterminate");
  }

  @Test
  public void testStableQuantile() {
    check("Quantile(MaxStableDistribution(1,2,0), q)", //
        "ConditionalExpression(Piecewise({{1-2*Log(-Log(q)),0<q<1},{-Infinity,q<=0}},Infinity),\n" //
            + "0<=q<=1)");
    check("Quantile(MinStableDistribution(1,2,0), 1/4)", //
        "1+2*Log(Log(4/3))");
    check("Quantile(MinStableDistribution(1,2,1/3), 1)", //
        "7");
    check("Quantile(MinStableDistribution(1,2,-1/3), 0)", //
        "-5");
    check("CDF(MinStableDistribution(1.,2.,1/3), Quantile(MinStableDistribution(1.,2.,1/3), 0.25))", //
        "0.25");
    check("Median(MinStableDistribution(m,s,0))", //
        "m+s*Log(Log(2))");
    check("Quantile(MinStableDistribution(m,s,x), q)", //
        "ConditionalExpression(Piecewise({{m+s*Log(-Log(1-q)),x==0&&0<q<1},{m+(s*(1-1/(-Log(\n" //
            + "1-q))^x))/x,x!=0&&0<q<1},{m+s/x,(q>=1&&x>0)||(q<=0&&x<0)},{-Infinity,q<=0&&x>=0}},Infinity),\n" //
            + "0<=q<=1)");
  }

  @Test
  public void testFrechetMoments() {
    check("Moment(FrechetDistribution(a,b), 4)", //
        "Piecewise({{b^4*Gamma(1-4/a),4<a}},Infinity)");
    check("CentralMoment(FrechetDistribution(a,b), 3)", //
        "Piecewise({{b^3*Gamma(1-3/a)-3*b^3*Gamma(1-2/a)*Gamma(1-1/a)+2*b^3*Gamma(1-1/a)^\n" //
            + "3,a>3}},Infinity)");
    check("CentralMoment(FrechetDistribution(2,b), 3)", //
        "Infinity");
  }

  @Test
  public void testLandauShape() {
    check("Skewness(LandauDistribution(m,s))", //
        "Indeterminate");
    check("Kurtosis(LandauDistribution(m,s))", //
        "Indeterminate");
  }

  @Test
  public void testConstantColumn() {
    check("Correlation({{3,1},{3,4},{3,9}})", //
        "{{Indeterminate,Indeterminate},{Indeterminate,1}}");
  }

  @Test
  public void testRawMoments() {
    check("Moment(FrechetDistribution(a, b), 2)", //
        "Piecewise({{b^2*Gamma(1-2/a),2<a}},Infinity)");
    check("Moment(WeibullDistribution(a, b), 4)", //
        "b^4*Gamma(1+4/a)");
    check("Moment(WeibullDistribution(1, 2, 3), 2)", //
        "29");
    check("Moment(ParetoDistribution(k, a), 5)", //
        "Piecewise({{(a*k^5)/(-5+a),5<a}},Infinity)");
    check("CentralMoment(ParetoDistribution(2, 4), 3)", //
        "160/27");
    check("CentralMoment(FrechetDistribution(3, 2), 5)", //
        "Infinity");
    check("{Mean(LandauDistribution(2, 3)), Variance(LandauDistribution(2, 3))}", //
        "{Indeterminate,Indeterminate}");
  }

  @Test
  public void testFlatEllipsoid() {
    check("RegionDimension(Disk({1, 1}, {3, 0}))", //
        "1");
    check("RegionDimension(Ellipsoid({1, 1, 0}, {3, 0, 2}))", //
        "2");
    check("RegionMeasure(Ellipsoid({1, 1, 0}, {3, 0, 2}))", //
        "Undefined");
    check("BrayCurtisDistance({2, 5}, {-2, -5})", //
        "Infinity");
  }

  @Test
  public void testDistributionFunctionOfTruncatedNormalTail() {
    check("CDF(TruncatedDistribution({10, Infinity}, NormalDistribution()), 21/2) // N", //
        "0.994332");
    check("SurvivalFunction(TruncatedDistribution({10, Infinity}, NormalDistribution()), 11)" //
        + " // N", //
        "0.0000250748");
    check("AllTrue(RandomVariate(TruncatedDistribution({10, Infinity}, NormalDistribution()), 50)," //
        + " 10 <= # < 13 &)", //
        "True");
    check("CDF(SplicedDistribution({1, 1}, {-Infinity, 10, Infinity}, " //
        + "{NormalDistribution(), NormalDistribution()}), 21/2) // N", //
        "0.997166");
  }

  @Test
  public void testParetoMoments() {
    check("Kurtosis(ParetoDistribution(3, 6))", //
        "116/3");
    check("Moment(ParetoDistribution(k, a, m), 2)", //
        "Piecewise({{(2*k^2)/((-2+a)*(-1+a))+(2*k*m)/(-1+a)+m^2,a>2}},Indeterminate)");
    // the integral of x^3*PDF
    check("Moment(ParetoDistribution(2, 6, 1), 3)", //
        "21/5");
    check("CentralMoment(ParetoDistribution(k, a, m), 3)-CentralMoment(ParetoDistribution(k, a), 3)", //
        "0");
  }

  @Test
  public void testRegionDimensionOfPoint() {
    check("RegionDimension /@ {Disk({2, 1}, 0), Ball({1, 2, 3}, 0), Circle({2, 1}, 0)}", //
        "{0,0,0}");
  }
}
