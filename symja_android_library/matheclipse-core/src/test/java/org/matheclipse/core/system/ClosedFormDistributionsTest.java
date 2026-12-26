package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests for the distributions of {@code ClosedFormDistributions}: closed forms, the round trip of
 * <code>CDF</code> and <code>InverseCDF</code>, and the moments against numeric expectations.
 */
public class ClosedFormDistributionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testChiDistribution() {
    check("PDF(ChiDistribution(3), x)", //
        "Piecewise({{(Sqrt(2/Pi)*x^2)/E^(x^2/2),x>0}},0)");
    check("{Mean(ChiDistribution(3)), Simplify(Variance(ChiDistribution(3)))}", //
        "{2*Sqrt(2/Pi),3-8/Pi}");
    check("CDF(ChiDistribution(3), InverseCDF(ChiDistribution(3), 0.3))", //
        "0.3");
    check("DistributionParameterQ(ChiDistribution(-1))", //
        "False");
    check("ChiDistribution(1, 2)", //
        "ChiDistribution(1,2)");
  }

  @Test
  public void testNegativeBinomialDistribution() {
    // 1/64 + 9/256 + 27/512
    check("CDF(NegativeBinomialDistribution(3, 1/4), 2)", //
        "53/512");
    check("Probability(x <= 2, x \\[Distributed] NegativeBinomialDistribution(3, 1/4))", //
        "53/512");
    check("PDF(NegativeBinomialDistribution(3, 1/4), 5/2)", //
        "0");
    // n == 0 is allowed, p must be a probability
    check("{DistributionParameterQ(NegativeBinomialDistribution(0, 1/2)), DistributionParameterQ(NegativeBinomialDistribution(2, 3/2))}", //
        "{True,False}");
    check("{Mean(NegativeBinomialDistribution(n, p)), Variance(NegativeBinomialDistribution(n, p))}", //
        "{(n*(1-p))/p,(n*(1-p))/p^2}");
    // the smallest k with CDF(k) >= q
    check("InverseCDF(NegativeBinomialDistribution(3, 1/4), 0.6)", //
        "9");
    check("{CDF(NegativeBinomialDistribution(3, 1/4), 8) < 0.6, CDF(NegativeBinomialDistribution(3, 1/4), 9) >= 0.6}", //
        "{True,True}");
    check("NExpectation((x - 9)^2, x \\[Distributed] NegativeBinomialDistribution(3, 1/4))", //
        "36.0");
    check("Length(Union(RandomVariate(NegativeBinomialDistribution(3, 1/4), 50), Range(0, 1000)))", //
        "1001");
  }

  @Test
  public void testPascalDistribution() {
    // the trials up to the third success: the negative binomial shifted by 3
    check("PDF(PascalDistribution(3, 1/4), 5) == PDF(NegativeBinomialDistribution(3, 1/4), 2)", //
        "True");
    check("CDF(PascalDistribution(3, 1/4), 5)", //
        "53/512");
    check("PDF(PascalDistribution(3, 1/4), 2)", //
        "0");
    check("InverseCDF(PascalDistribution(3, 1/4), 1/2)", //
        "11");
    check("Mean(PascalDistribution(n, p))", //
        "n/p");
    // n is a positive integer
    check("{DistributionParameterQ(PascalDistribution(5/2, 1/3)), DistributionParameterQ(PascalDistribution(2, 1/3))}", //
        "{False,True}");
  }

  @Test
  public void testBetaNegativeBinomialDistribution() {
    check("PDF(BetaNegativeBinomialDistribution(3, 2, 4), 1)", //
        "4/21");
    check("{Mean(BetaNegativeBinomialDistribution(5, 2, 4)), Variance(BetaNegativeBinomialDistribution(5, 2, 4))}", //
        "{2,8}");
    check("NExpectation((x - 2)^2, x \\[Distributed] BetaNegativeBinomialDistribution(5, 2, 4))", //
        "8.0");
    // the moments diverge for small alpha
    check("{Mean(BetaNegativeBinomialDistribution(1/2, 2, 4)), Variance(BetaNegativeBinomialDistribution(3/2, 2, 4))}", //
        "{Infinity,Infinity}");
    // the CDF adds the probabilities up to Floor(x)
    check("{CDF(BetaNegativeBinomialDistribution(4, 3, 2), 2), CDF(BetaNegativeBinomialDistribution(4, 3, 2), 5/2), CDF(BetaNegativeBinomialDistribution(4, 3, 2), -1)}", //
        "{31/42,31/42,0}");
  }

  @Test
  public void testExtremeValueDistribution() {
    check("PDF(ExtremeValueDistribution(), x)", //
        "E^(-1/E^x-x)");
    check("{Mean(ExtremeValueDistribution(1, 2)), Median(ExtremeValueDistribution(1, 2))}", //
        "{1+2*EulerGamma,1-2*Log(Log(2))}");
    check("InverseCDF(ExtremeValueDistribution(1, 2), 1/3)", //
        "1-2*Log(Log(3))");
    // the defaults or both parameters
    check("ExtremeValueDistribution(1)", //
        "ExtremeValueDistribution(1)");
    check("Chop(N(Skewness(ExtremeValueDistribution(1, 2))) - NExpectation((x - N(Mean(ExtremeValueDistribution(1, 2))))^3, x \\[Distributed] ExtremeValueDistribution(1, 2))/N(Variance(ExtremeValueDistribution(1, 2)))^(3/2), 10^-6)", //
        "0");
  }

  @Test
  public void testLevyDistribution() {
    check("CDF(LevyDistribution(1, 2), 3)", //
        "Erfc(1/Sqrt(2))");
    check("CDF(LevyDistribution(1, 2), InverseCDF(LevyDistribution(1, 2), 0.25))", //
        "0.25");
    check("{Mean(LevyDistribution(1, 2)), Variance(LevyDistribution(1, 2))}", //
        "{Infinity,Infinity}");
  }

  @Test
  public void testArcSinDistribution() {
    check("PDF(ArcSinDistribution({0, 2}), 1/2)", //
        "2/(Sqrt(3)*Pi)");
    check("CDF(ArcSinDistribution(), 1/2)", //
        "1/2");
    check("{InverseCDF(ArcSinDistribution({1, 3}), 1/2), Variance(ArcSinDistribution({1, 3}))}", //
        "{2,1/2}");
  }

  @Test
  public void testPowerDistribution() {
    check("PDF(PowerDistribution(2, 3), x)", //
        "Piecewise({{24*x^2,0<x<=1/2}},0)");
    check("{Mean(PowerDistribution(2, 3)), Variance(PowerDistribution(2, 3))}", //
        "{3/8,3/320}");
    check("InverseCDF(PowerDistribution(2, 3), 1/8)", //
        "1/4");
  }

  @Test
  public void testPERTDistribution() {
    check("{Mean(PERTDistribution({0, 10}, 3)), Variance(PERTDistribution({0, 10}, 3))}", //
        "{11/3,209/63}");
    // a smaller shape parameter spreads it out
    check("Mean(PERTDistribution({0, 10}, 3, 2))", //
        "4");
    check("CDF(PERTDistribution({0, 10}, 3), InverseCDF(PERTDistribution({0, 10}, 3), 0.7))", //
        "0.7");
    check("PERTDistribution(0, 10, 3)", //
        "PERTDistribution(0,10,3)");
  }

  @Test
  public void testBeniniDistribution() {
    check("N(Mean(BeniniDistribution(1, 2, 3)))", //
        "4.87997");
    check("NExpectation(x, x \\[Distributed] BeniniDistribution(1, 2, 3))", //
        "4.87997");
    check("N(Variance(BeniniDistribution(1, 2, 3)))", //
        "2.86204");
    // the support starts at sigma
    check("{CDF(BeniniDistribution(2, 1, 3), 3), PDF(BeniniDistribution(2, 1, 3), 3)}", //
        "{0,2/3}");
    check("CDF(BeniniDistribution(1, 2, 3), InverseCDF(BeniniDistribution(1, 2, 3), 0.9))", //
        "0.9");
  }

  @Test
  public void testLindleyDistribution() {
    check("{Mean(LindleyDistribution(2)), Variance(LindleyDistribution(2))}", //
        "{2/3,7/18}");
    check("CDF(LindleyDistribution(2), InverseCDF(LindleyDistribution(2), 0.5))", //
        "0.5");
    check("InverseCDF(LindleyDistribution(2), 0)", //
        "0");
  }

  @Test
  public void testBirnbaumSaundersDistribution() {
    // the median is 1/lambda
    check("CDF(BirnbaumSaundersDistribution(1/2, 2), 1/2)", //
        "1/2");
    check("{Mean(BirnbaumSaundersDistribution(1/2, 2)), Variance(BirnbaumSaundersDistribution(1/2, 2))}", //
        "{9/16,21/256}");
    check("NExpectation(x, x \\[Distributed] BirnbaumSaundersDistribution(1/2, 2))", //
        "0.5625");
  }

  @Test
  public void testDagumDistribution() {
    check("CDF(DagumDistribution(2, 3, 1), 1)", //
        "1/4");
    check("N(Mean(DagumDistribution(2, 3, 1)))", //
        "1.61227");
    check("NExpectation(x, x \\[Distributed] DagumDistribution(2, 3, 1))", //
        "1.61227");
    check("Mean(DagumDistribution(2, 1/2, 1))", //
        "Indeterminate");
  }

  @Test
  public void testLogGammaDistribution() {
    check("{Mean(LogGammaDistribution(2, 1/3, 1)), Mean(LogGammaDistribution(2, 2, 1))}", //
        "{9/4,Infinity}");
    check("NExpectation(x, x \\[Distributed] LogGammaDistribution(2, 1/3, 1))", //
        "2.25");
    check("CDF(LogGammaDistribution(2, 1/3, 1), InverseCDF(LogGammaDistribution(2, 1/3, 1), 0.4))", //
        "0.4");
  }

  @Test
  public void testExpGammaDistribution() {
    check("{Mean(ExpGammaDistribution(2, 1, 0)), Variance(ExpGammaDistribution(2, 1, 0))}", //
        "{1-EulerGamma,-1+Pi^2/6}");
    check("NExpectation(x, x \\[Distributed] ExpGammaDistribution(2, 1, 0))", //
        "0.422784");
    check("CDF(ExpGammaDistribution(2, 1, 0), InverseCDF(ExpGammaDistribution(2, 1, 0), 0.4))", //
        "0.4");
  }

  @Test
  public void testHyperbolicDistribution() {
    check("NIntegrate(PDF(HyperbolicDistribution(3, 1, 2, 1), x), {x, -Infinity, Infinity})", //
        "1.0");
    check("N(Mean(HyperbolicDistribution(3, 1, 2, 1)))", //
        "1.90169");
    check("NExpectation(x, x \\[Distributed] HyperbolicDistribution(3, 1, 2, 1))", //
        "1.90169");
    check("N(Variance(HyperbolicDistribution(3, 1, 2, 1)))", //
        "1.03949");
    check("DistributionParameterQ(HyperbolicDistribution(1, 2, 1, 0))", //
        "False");
  }

  @Test
  public void testVarianceGammaDistribution() {
    check("{Mean(VarianceGammaDistribution(2, 3, 1, 1)), Variance(VarianceGammaDistribution(2, 3, 1, 1))}", //
        "{3/2,5/8}");
    // the finite value at mu for lambda > 1/2
    check("PDF(VarianceGammaDistribution(2, 3, 1, 1), 1)", //
        "16/27");
    check("PDF(VarianceGammaDistribution(1/3, 3, 1, 1), 1)", //
        "Infinity");
    check("NExpectation((x - 3/2)^2, x \\[Distributed] VarianceGammaDistribution(2, 3, 1, 1))", //
        "0.625");
  }

  @Test
  public void testTsallisQGaussianDistribution() {
    // q == 1: the normal distribution with the standard deviation sigma
    check("PDF(TsallisQGaussianDistribution(2, 3, 1), x)", //
        "1/(3*E^((2-x)^2/18)*Sqrt(2*Pi))");
    // q < 1: a compact support
    check("PDF(TsallisQGaussianDistribution(2, 3, 1/3), {2, 12})", //
        "{8/(9*Sqrt(3)*Pi),0}");
    check("{Variance(TsallisQGaussianDistribution(2, 3, 1/3)), Variance(TsallisQGaussianDistribution(2, 3, 9/5)), Mean(TsallisQGaussianDistribution(2, 3, 5/2)), Variance(TsallisQGaussianDistribution(2, 3, 5/2))}", //
        "{9/2,Infinity,Indeterminate,Indeterminate}");
    check("NIntegrate(PDF(TsallisQGaussianDistribution(1, 2, 3/2), x), {x, -Infinity, Infinity})", //
        "1.0");
    check("NExpectation((x - 2)^2, x \\[Distributed] TsallisQGaussianDistribution(2, 3, 1/3))", //
        "4.5");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHoytDistribution() {
    // q == 1 is the Rayleigh distribution with sigma == 1
    check("Mean(HoytDistribution(1, 2)) == Sqrt(Pi/2)", //
        "True");
    check("N(Mean(HoytDistribution(1/2, 2)))", //
        "1.22226");
    check("NExpectation(x, x \\[Distributed] HoytDistribution(1/2, 2))", //
        "1.22226");
  }

  @Test
  public void testNoncentralFRatioDistribution() {
    check("{Mean(NoncentralFRatioDistribution(3, 7, 2)), Variance(NoncentralFRatioDistribution(3, 7, 2))}", //
        "{7/3,392/45}");
    check("NExpectation(x, x \\[Distributed] NoncentralFRatioDistribution(3, 7, 2))", //
        "2.33333");
    check("Mean(NoncentralFRatioDistribution(3, 2, 2))", //
        "Indeterminate");
  }

  @Test
  public void testHotellingTSquareDistribution() {
    check("{Mean(HotellingTSquareDistribution(2, 9)), Variance(HotellingTSquareDistribution(2, 9))}", //
        "{3,18}");
    check("CDF(HotellingTSquareDistribution(2, 9), 3.0)", //
        "0.683594");
    check("NIntegrate(PDF(HotellingTSquareDistribution(2, 9), x), {x, 0, 3})", //
        "0.683594");
  }

  @Test
  public void testTukeyLambdaDistribution() {
    check("InverseCDF(TukeyLambdaDistribution(1/2), 4/5)", //
        "2/Sqrt(5)");
    // the CDF and the PDF of a number, from the quantile
    check("CDF(TukeyLambdaDistribution(1/2), 0.894427)", //
        "0.8");
    check("NIntegrate(PDF(TukeyLambdaDistribution(1/2), x), {x, -2, 2})", //
        "1.0");
    check("CDF(TukeyLambdaDistribution(1/2), x)", //
        "CDF(TukeyLambdaDistribution(1/2),x)");
    // an exact number outside the support
    check("{CDF(TukeyLambdaDistribution(1/3), 5), CDF(TukeyLambdaDistribution(1/3), -5)}", //
        "{1,0}");
    check("Variance(TukeyLambdaDistribution(-3/4))", //
        "Indeterminate");
    check("TukeyLambdaDistribution(1/3, 2)", //
        "TukeyLambdaDistribution(1/3,2)");
    check("{Simplify(Variance(TukeyLambdaDistribution(1/2))), Variance(TukeyLambdaDistribution(0, 1, 2))}", //
        "{4-Pi,4/3*Pi^2}");
  }

  @Test
  public void testWakebyDistribution() {
    check("CDF(WakebyDistribution(2, 3, 1, 1/4, 0), InverseCDF(WakebyDistribution(2, 3, 1, 1/4, 0), 0.6))", //
        "0.6");
    check("Mean(WakebyDistribution(2, 3, 1, 1/4, 0))", //
        "11/6");
    check("Mean(WakebyDistribution(2, 3, 1, 2, 0))", //
        "Indeterminate");
    check("PDF(WakebyDistribution(2, 3, 1, 1/4, 0), -1)", //
        "0.0");
  }

  @Test
  public void testStableDistribution() {
    // alpha == 1, beta == 0: the Cauchy distribution
    check("PDF(StableDistribution(1, 0, 2, 3), x) == PDF(CauchyDistribution(2, 3), x)", //
        "True");
    // alpha == 2: the normal distribution with the standard deviation Sqrt(2)*sigma
    check("CDF(StableDistribution(2, 0, 0, 1), 1.0) == CDF(NormalDistribution(0, Sqrt(2)), 1.0)", //
        "True");
    check("{Mean(StableDistribution(3/2, 1/2, 1, 2)), Variance(StableDistribution(3/2, 1/2, 1, 2)), Mean(StableDistribution(1, 0, 1, 2))}", //
        "{1,Indeterminate,Indeterminate}");
    // alpha == 1/2, beta == 1: the Levy distribution
    check("PDF(StableDistribution(1/2, 1, 2, 5), x) == PDF(LevyDistribution(2, 5), x)", //
        "True");
    // the form of type 1
    check("PDF(StableDistribution(1, 2, 0, 2, 5), x) == PDF(StableDistribution(2, 0, 2, 5), x)", //
        "True");
    check("PDF(StableDistribution(3/2, 1/2, 1, 2), 0.5)", //
        "PDF(StableDistribution(3/2,1/2,1,2),0.5)");
  }

  @Test
  public void testJohnsonDistribution() {
    // SN: a normal distribution
    check("{Mean(JohnsonDistribution(\"SN\", 1, 2, 3, 4)), Variance(JohnsonDistribution(\"SN\", 1, 2, 3, 4))}", //
        "{1,4}");
    check("N(Mean(JohnsonDistribution(\"SL\", 1, 2, 3, 4)))", //
        "5.74916");
    check("NExpectation(x, x \\[Distributed] JohnsonDistribution(\"SL\", 1, 2, 3, 4))", //
        "5.74916");
    check("N(Variance(JohnsonDistribution(\"SU\", 1, 2, 3, 4)))", //
        "6.77424");
    check("NExpectation((x - 0.638087)^2, x \\[Distributed] JohnsonDistribution(\"SU\", 1, 2, 3, 4))", //
        "6.77424");
    // SB: bounded, without closed moments
    check("NIntegrate(PDF(JohnsonDistribution(\"SB\", 1, 2, 3, 4), x), {x, 3, 7})", //
        "1.0");
    check("Mean(JohnsonDistribution(\"SB\", 1, 2, 3, 4))", //
        "Mean(JohnsonDistribution(SB,1,2,3,4))");
    check("CDF(JohnsonDistribution(\"SB\", 1, 2, 3, 4), InverseCDF(JohnsonDistribution(\"SB\", 1, 2, 3, 4), 0.3))", //
        "0.3");
  }

  @Test
  public void testNoncentralStudentTDistribution() {
    // delta == 0 is the StudentTDistribution
    check("PDF(NoncentralStudentTDistribution(5, 0), 1.0) == PDF(StudentTDistribution(5), 1.0)", //
        "True");
    check("NIntegrate(PDF(NoncentralStudentTDistribution(5, 1), x), {x, -Infinity, Infinity})", //
        "1.0");
    check("N(Mean(NoncentralStudentTDistribution(5, 1)))", //
        "1.18942");
    check("NExpectation(x, x \\[Distributed] NoncentralStudentTDistribution(5, 1))", //
        "1.18942");
    check("Variance(NoncentralStudentTDistribution(2, 1))", //
        "Indeterminate");
  }

  @Test
  public void testPolyaAeppliDistribution() {
    check("{PDF(PolyaAeppliDistribution(2, 1/3), 3), CDF(PolyaAeppliDistribution(2, 1/3), 3)}", //
        "{92/(81*E^2),389/(81*E^2)}");
    check("{Mean(PolyaAeppliDistribution(2, 1/3)), Variance(PolyaAeppliDistribution(2, 1/3))}", //
        "{3,6}");
    check("NExpectation((x - 3)^2, x \\[Distributed] PolyaAeppliDistribution(2, 1/3))", //
        "6.0");
    check("InverseCDF(PolyaAeppliDistribution(2, 1/3), 0.5)", //
        "3");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSkellamDistribution() {
    check("{PDF(SkellamDistribution(3, 2), 1), PDF(SkellamDistribution(3, 2), x)}", //
        "{(Sqrt(3/2)*BesselI(1,2*Sqrt(6)))/E^5,((3/2)^(x/2)*BesselI(x,2*Sqrt(6)))/E^5}");
    // a number which is no integer has probability 0
    check("PDF(SkellamDistribution(3, 2), {1/2, 2.0})", //
        "{0,0.160071}");
    // for x >= 0 the order of MarcumQ is an integer <= 0
    check("CDF(SkellamDistribution(3, 2), x)", //
        "1-MarcumQ(-Floor(x),Sqrt(6),2)");
    check("{CDF(SkellamDistribution(3, 2), -3/2), CDF(SkellamDistribution(3, 2), 5/2)}", //
        "{1-MarcumQ(2,Sqrt(6),2),1-MarcumQ(-2,Sqrt(6),2)}");
    check("N(CDF(SkellamDistribution(3, 2), {-1, 0, 2}))", //
        "{0.246989,0.414711,0.757805}");
    check("CDF(SkellamDistribution(2.5, 4.0), {-2, 0.5})", //
        "{0.493347,0.787172}");
    check("Probability(x <= 0, x \\[Distributed] SkellamDistribution(3, 2))", //
        "1-MarcumQ(0,Sqrt(6),2)");
    // the reflection MarcumQ(m, a, b) = 1 - MarcumQ(1-m, b, a) for integers m <= 0
    check("{MarcumQ(-1, 1.5, 0.75) + MarcumQ(2, 0.75, 1.5), MarcumQ(0, -2.0, 1.0, 3.0), "
        + "MarcumQ(0, 2.0, 1.0) - MarcumQ(0, 2.0, 3.0), MarcumQ(-1/2, 1.0, 2.0)}", //
        "{1.0,0.617709,0.617709,MarcumQ(-0.5,1.0,2.0)}");
    check("N(Sum(PDF(SkellamDistribution(3, 2), k), {k, -40, 2}))", //
        "0.757805");
    // X and -Y have the same distribution for Y ~ SkellamDistribution(mu2, mu1)
    check("N(CDF(SkellamDistribution(3, 2), 1) + CDF(SkellamDistribution(2, 3), -2))", //
        "1.0");
    check("{Mean(SkellamDistribution(a, b)), Variance(SkellamDistribution(a, b)), "
        + "Skewness(SkellamDistribution(a, b)), Kurtosis(SkellamDistribution(a, b))}", //
        "{a-b,a+b,(a-b)/(a+b)^(3/2),3+1/(a+b)}");
    check("{Moment(SkellamDistribution(3, 2), 6), NExpectation(x^6, x \\[Distributed] "
        + "SkellamDistribution(3, 2)), CentralMoment(SkellamDistribution(3, 2), 4)}", //
        "{3867,3867.0,80}");
    check("CharacteristicFunction(SkellamDistribution(a, b), t)", //
        "E^(b*(-1+E^(-I*t))+a*(-1+E^(I*t)))");
    // the support is all the integers
    check("InverseCDF(SkellamDistribution(3, 2), {0, 0.1, 1/2, 0.9, 1})", //
        "{-Infinity,-2,1,4,Infinity}");
    check("InverseCDF(SkellamDistribution(40, 70), 0.25)", //
        "-37");
    check("NProbability(x > 2, x \\[Distributed] SkellamDistribution(3, 2))", //
        "0.242195");
    check("Union(IntegerQ /@ RandomVariate(SkellamDistribution(3, 2), 20))", //
        "{True}");
    check("{Median(SkellamDistribution(3, 2)), Median(SkellamDistribution(a, b))}", //
        "{1,Median(SkellamDistribution(a,b))}");
    check("{DistributionParameterQ(SkellamDistribution(3, -1)), PDF(SkellamDistribution(3, -1), 1)}", //
        "{False,PDF(SkellamDistribution(3,-1),1)}");
    // SkellamDistribution::posprm and SkellamDistribution::argr
    check("{Check(DistributionParameterQ(SkellamDistribution(3, 0)), failed), "
        + "Check(PDF(SkellamDistribution(-1, 2), 1), failed), "
        + "Check(SkellamDistribution(3), failed)}", //
        "{failed,failed,failed}");
  }

  @Test
  public void testHyperexponentialDistribution() {
    check("{Mean(HyperexponentialDistribution({1/3, 2/3}, {1, 4})), Variance(HyperexponentialDistribution({1/3, 2/3}, {1, 4}))}", //
        "{1/2,1/2}");
    check("CDF(HyperexponentialDistribution({1/3, 2/3}, {1, 4}), x)", //
        "Piecewise({{1-2/(3*E^(4*x))-1/(3*E^x),x>=0}},0)");
    // the quantile by bisection of the CDF
    check("CDF(HyperexponentialDistribution({1/3, 2/3}, {1, 4}), InverseCDF(HyperexponentialDistribution({1/3, 2/3}, {1, 4}), 0.5))", //
        "0.5");
    check("HyperexponentialDistribution({1/3, 2/3}, {1})", //
        "HyperexponentialDistribution({1/3,2/3},{1})");
  }

  @Test
  public void testCoxianDistribution() {
    // after the rate 2 phase, the rate 3 phase follows with probability 1/2
    check("{Mean(CoxianDistribution({1/2}, {2, 3})), Variance(CoxianDistribution({1/2}, {2, 3}))}", //
        "{2/3,1/3}");
    check("NIntegrate(PDF(CoxianDistribution({1/2, 1/3}, {2, 3, 5}), x), {x, 0, Infinity})", //
        "1.0");
    check("NExpectation(x, x \\[Distributed] CoxianDistribution({1/2, 1/3}, {2, 3, 5}))", //
        "0.7");
    check("CDF(CoxianDistribution({1/2}, {2, 3}), InverseCDF(CoxianDistribution({1/2}, {2, 3}), 0.5))", //
        "0.5");
  }

  @Test
  public void testOrderDistribution() {
    // the median of three uniform values
    check("Simplify(CDF(OrderDistribution({UniformDistribution({0, 1}), 3}, 2), 1/3))", //
        "7/27");
    check("NExpectation(x, x \\[Distributed] OrderDistribution({UniformDistribution({0, 1}), 3}, 2))", //
        "0.5");
    // the smallest of five exponential values is exponential with five times the rate
    check("Chop(N(InverseCDF(OrderDistribution({ExponentialDistribution(2), 5}, 1), 1/2) - InverseCDF(ExponentialDistribution(10), 1/2)))", //
        "0");
    // a discrete distribution: the probabilities add up to 1
    check("Sum(PDF(OrderDistribution({BinomialDistribution(4, 1/2), 3}, 3), k), {k, 0, 4})", //
        "1");
    check("DistributionParameterQ(OrderDistribution({UniformDistribution({0, 1}), 3}, 4))", //
        "False");
    // the pieces are combined, the moments integrated
    check("PDF(OrderDistribution({UniformDistribution({0, 3}), 3}, 2), x)", //
        "Piecewise({{2/3*(1-x/3)*x,0<=x<=3}},0)");
    check("Table(Mean(OrderDistribution({NormalDistribution(m, s), 3}, k)), {k, 3})", //
        "{m-3/2*s/Sqrt(Pi),m,m+3/2*s/Sqrt(Pi)}");
    check("Mean(OrderDistribution({NormalDistribution(0, 1), 2}, 2))", //
        "1/Sqrt(Pi)");
    check("{Mean(OrderDistribution({UniformDistribution({0, 3}), 3}, 2)), Variance(OrderDistribution({UniformDistribution({0, 3}), 3}, 2))}", //
        "{3/2,9/20}");
    check("{PDF(OrderDistribution({ExponentialDistribution(2), 5}, 1), x), Mean(OrderDistribution({ExponentialDistribution(2), 5}, 1))}", //
        "{Piecewise({{10/E^(10*x),x>=0}},0),1/10}");
    check("InverseCDF(OrderDistribution({ExponentialDistribution(2), 5}, 1), q)", //
        "ConditionalExpression(Piecewise({{-Log(1-q)/10,(1-q)^(1/5)>0}},Infinity),0<=q<=1)");
  }

  @Test
  public void testNumericCDFAndMoments() {
    // without a CDF formula the PDF is integrated for an inexact number
    check("Chop(CDF(NoncentralStudentTDistribution(5, 1), 0.5) - NIntegrate(PDF(NoncentralStudentTDistribution(5, 1), t), {t, -Infinity, 0.5}))", //
        "0");
    check("CDF(NoncentralStudentTDistribution(5, 1), 1/2)", //
        "CDF(NoncentralStudentTDistribution(5,1),1/2)");
    // the bounded Johnson type has numeric moments only
    check("Mean(JohnsonDistribution(\"SB\", 1, 2, 0, 4))", //
        "Mean(JohnsonDistribution(SB,1,2,0,4))");
    check("Chop(N(Mean(JohnsonDistribution(\"SB\", 1, 2, 0, 4))) - NIntegrate(x*PDF(JohnsonDistribution(\"SB\", 1, 2, 0, 4), x), {x, 0, 4}))", //
        "0");
    // an unknown type and invalid parameters leave the PDF unevaluated
    check("{DistributionParameterQ(JohnsonDistribution(\"SQ\", 1, 2, 0, 4)), PDF(JohnsonDistribution(\"SQ\", 1, 2, 0, 4), 1)}", //
        "{False,PDF(JohnsonDistribution(SQ,1,2,0,4),1)}");
    check("PDF(PolyaAeppliDistribution(2, 0), 3)", //
        "PDF(PolyaAeppliDistribution(2,0),3)");
    // the largest of three uniform values
    check("InverseCDF(OrderDistribution({UniformDistribution({0, 1}), 3}, 3), q)", //
        "ConditionalExpression(Piecewise({{q^(1/3),0<q^(1/3)<1},{0,q^(1/3)<=0}},1),0<=q<=\n1)");
  }

  @Test
  public void testMultinomialDistribution() {
    check("PDF(MultinomialDistribution(4, {1/2, 1/3, 1/6}), {2, 1, 1})", //
        "1/6");
    check("PDF(MultinomialDistribution(n, {p, q}), {x, y})", //
        "Piecewise({{(p^x*q^y*n!)/(x!*y!),x+y==n&&Min(x,y)>=0}},0)");
    check("Sum(PDF(MultinomialDistribution(3, {1/2, 1/3, 1/6}), {i, j, 3 - i - j}), {i, 0, 3}, {j, 0, 3 - i})", //
        "1");
    check("{Mean(MultinomialDistribution(4, {1/2, 1/3, 1/6})), Covariance(MultinomialDistribution(4, {1/2, 1/3, 1/6}))}", //
        "{{2,4/3,2/3},{{1,-2/3,-1/3},{-2/3,8/9,-2/9},{-1/3,-2/9,5/9}}}");
    // every sample is a vector of counts adding up to n
    check("Union(Total /@ RandomVariate(MultinomialDistribution(4, {1/2, 1/3, 1/6}), 20))", //
        "{4}");
    check("Dimensions(RandomVariate(MultinomialDistribution(4, {1/2, 1/3, 1/6}), 5))", //
        "{5,3}");
    // the points {3,1,0}, {3,0,1}, {2,2,0}, {2,1,1}, {1,2,1}: 1/6+1/12+1/6+1/6+1/9
    check("CDF(MultinomialDistribution(4, {1/2, 1/3, 1/6}), {3, 2, 1})", //
        "25/36");
    check("CDF(MultinomialDistribution(4, {1/2, 1/3, 1/6}), {3, -1, 1})", //
        "0");
  }

  @Test
  public void testNegativeMultinomialDistribution() {
    check("PDF(NegativeMultinomialDistribution(3, {1/4, 1/5}), {1, 2})", //
        "3993/80000");
    check("{Mean(NegativeMultinomialDistribution(3, {1/4, 1/5})), Covariance(NegativeMultinomialDistribution(3, {1/4, 1/5}))}", //
        "{{15/11,12/11},{{240/121,60/121},{60/121,180/121}}}");
    check("Dimensions(RandomVariate(NegativeMultinomialDistribution(3, {1/4, 1/5}), 4))", //
        "{4,2}");
  }

  @Test
  public void testDirichletDistribution() {
    // the points {x1, x2}; the third coordinate is 1 - x1 - x2
    check("PDF(DirichletDistribution({2, 3, 4}), {1/4, 1/2})", //
        "105/32");
    check("PDF(DirichletDistribution({2, 3, 4}), {1/2, 2/3})", //
        "0");
    check("NIntegrate(PDF(DirichletDistribution({2, 3, 4}), {x, y}), {x, 0, 1}, {y, 0, 1})", //
        "1.0");
    check("{Mean(DirichletDistribution({2, 3, 4})), Covariance(DirichletDistribution({2, 3, 4}))}", //
        "{{2/9,1/3},{{7/405,-1/135},{-1/135,1/45}}}");
    check("Length(RandomVariate(DirichletDistribution({2, 3, 4})))", //
        "2");
  }

  @Test
  public void testWishartMatrixDistribution() {
    check("N(PDF(WishartMatrixDistribution(4, {{2, 1}, {1, 3}}), {{3, 1}, {1, 4}}))", //
        "0.00117781");
    check("{Mean(WishartMatrixDistribution(4, {{2, 1}, {1, 3}})), Variance(WishartMatrixDistribution(4, {{2, 1}, {1, 3}}))}", //
        "{{{8,4},{4,12}},{{32,28},{28,72}}}");
    // the samples are symmetric 2 x 2 matrices
    check("Union(Map(SymmetricMatrixQ, RandomVariate(WishartMatrixDistribution(4, {{2, 1}, {1, 3}}), 5)))", //
        "{True}");
    check("DistributionParameterQ(WishartMatrixDistribution(1, {{2, 1}, {1, 3}}))", //
        "False");
    // the scale matrix is not positive definite
    check("DistributionParameterQ(WishartMatrixDistribution(4, {{1, 3}, {3, 2}}))", //
        "False");
  }

  @Test
  public void testCompoundPoissonDistribution() {
    // geometric values have a closed PDF, which agrees with Panjer's recursion
    check("PDF(CompoundPoissonDistribution(4, GeometricDistribution(1/2)), k)", //
        "Piecewise({{1/E^2,k==0},{(2^(1-k)*Hypergeometric1F1(1-k,2,-2))/E^2,k>0}},0)");
    check("Table(Simplify((PDF(CompoundPoissonDistribution(4, GeometricDistribution(1/2)), k) /. k->j) - PDF(CompoundPoissonDistribution(4, GeometricDistribution(1/2)), j)), {j, 0, 3})", //
        "{0,0,0,0}");
    // a Poisson number of Bernoulli values is a thinned Poisson value
    check("PDF(CompoundPoissonDistribution(2, BernoulliDistribution(1/3)), 1) == PDF(PoissonDistribution(2/3), 1)", //
        "True");
    check("{CDF(CompoundPoissonDistribution(2, GeometricDistribution(1/2)), 2), Sum(PDF(CompoundPoissonDistribution(2, GeometricDistribution(1/2)), k), {k, 0, 2})}", //
        "{15/(8*E),15/(8*E)}");
    check("{Mean(CompoundPoissonDistribution(2, GeometricDistribution(1/2))), Variance(CompoundPoissonDistribution(2, GeometricDistribution(1/2)))}", //
        "{2,6}");
    check("{Mean(CompoundPoissonDistribution(3, ExponentialDistribution(2))), Variance(CompoundPoissonDistribution(3, ExponentialDistribution(2)))}", //
        "{3/2,3/2}");
    check("Length(RandomVariate(CompoundPoissonDistribution(3, ExponentialDistribution(2)), 4))", //
        "4");
  }

  @Test
  public void testParametersNamedLikeIndices() {
    // k and j are also the indices of sums and products in the formulas
    check("(CDF(BetaNegativeBinomialDistribution(z, 2, 3), 2) /. z -> k) - CDF(BetaNegativeBinomialDistribution(k, 2, 3), 2)", //
        "0");
    check("(CDF(PolyaAeppliDistribution(z, 1/2), 2) /. z -> k) - CDF(PolyaAeppliDistribution(k, 1/2), 2)", //
        "0");
    check("PDF(WishartMatrixDistribution(j, {{1, 0}, {0, 1}}), {{2, 0}, {0, 2}})", //
        "1/(8*E^2*Sqrt(Pi)*Gamma(-1/2+j/2)*Gamma(j/2))");
  }

  @Test
  public void testInvalidValuesAndParameters() {
    // Panjer's recursion needs inner values >= 0
    check("PDF(CompoundPoissonDistribution(1, DiscreteUniformDistribution({-1, 1})), 0)", //
        "PDF(CompoundPoissonDistribution(1,DiscreteUniformDistribution({-1,1})),0)");
    check("PDF(MultinomialDistribution(2, {9/10, 9/10}), {1, 1})", //
        "PDF(MultinomialDistribution(2,{9/10,9/10}),{1,1})");
    check("RandomVariate(NegativeMultinomialDistribution(2, {3/5, 3/5}), 3)", //
        "RandomVariate(NegativeMultinomialDistribution(2,{3/5,3/5}),3)");
  }

  @Test
  public void testInvalidArgumentsOfEveryProperty() {
    check("Head /@ {CDF(OrderDistribution({ExponentialDistribution(1), 3}, 5), 1.0), "
        + "PDF(OrderDistribution({ExponentialDistribution(1), 3}, 5), 1.0), "
        + "Mean(OrderDistribution({ExponentialDistribution(1), 3}, 5)), "
        + "InverseCDF(OrderDistribution({ExponentialDistribution(1), 3}, 5), 1/2)}", //
        "{CDF,PDF,Mean,InverseCDF}");
    check("DistributionParameterQ(OrderDistribution({ExponentialDistribution(1), 3}, 5))", //
        "False");
    check("Head /@ {PDF(CompoundPoissonDistribution(-1, PoissonDistribution(2)), 1), "
        + "Mean(CompoundPoissonDistribution(-1, PoissonDistribution(2)))}", //
        "{PDF,Mean}");
    check("Head /@ {PDF(HypoexponentialDistribution({-1, 2}), x), "
        + "CDF(HypoexponentialDistribution({0, 2}), x), "
        + "Mean(HypoexponentialDistribution({-1, 2}))}", //
        "{PDF,CDF,Mean}");
  }

  @Test
  public void testEqualRatesAndZeroShapes() {
    // rates equal in value are one rate of the multiplicity 2
    check("PDF(HypoexponentialDistribution({3, 3.0}), x)", //
        "Piecewise({{(9.0*x)/E^(3.0*x),x>0}},0)");
    check("CDF(HypoexponentialDistribution({2, 2.0}), 1.0) "
        + "- CDF(HypoexponentialDistribution({2, 2}), 1.0) // Chop", //
        "0");
    check("InverseCDF(WakebyDistribution(1, 2, 1, 0, 0), 1/2)", //
        "3/8+Log(2)");
    check("InverseCDF(WakebyDistribution(1, 0, 1, 0, 0), q)", //
        "ConditionalExpression(-2*Log(1-q),0<=q<=1)");
    // machine numbers for alpha
    check("{PDF(StableDistribution(2.0, 0, 0, 1), 0.5), "
        + "PDF(StableDistribution(0.5, 1, 0, 1), 0.5)}", //
        "{0.265004,0.415107}");
  }

  @Test
  public void testValuesOutsideOfTheSupport() {
    // a sum of values of both signs can be negative
    check("Head /@ {CDF(CompoundPoissonDistribution(2, DiscreteUniformDistribution({-2, 2})), -1), "
        + "PDF(CompoundPoissonDistribution(2, DiscreteUniformDistribution({-2, 2})), -1)}", //
        "{CDF,PDF}");
    check("CDF(CompoundPoissonDistribution(2, PoissonDistribution(3)), -1)", //
        "0");
    // points which are no counts
    check("{PDF(MultinomialDistribution(3, {1/3, 2/3}), {3/2, 3/2}), "
        + "PDF(NegativeMultinomialDistribution(3, {1/5, 1/5}), {1/2, 2}), "
        + "PDF(OrderDistribution({PoissonDistribution(3), 4}, 2), 5/2)}", //
        "{0,0,0}");
    // matrices which are not symmetric positive definite
    check("{PDF(WishartMatrixDistribution(6, {{2, 0}, {0, 3}}), {{-1, 0}, {0, -2}}), "
        + "PDF(WishartMatrixDistribution(6, {{2, 0}, {0, 3}}), {{3, 1}, {0, 3}})}", //
        "{0,0}");
    // machine integers are integers
    check("PDF(PascalDistribution(2, 1/2), 3.0)", //
        "0.25");
  }

  @Test
  public void testBeniniWithoutTheSecondShape() {
    // beta == 0 is the Pareto distribution
    check("{Mean(BeniniDistribution(3, 0, 2)), Variance(BeniniDistribution(3, 0, 2)), "
        + "InverseCDF(BeniniDistribution(2, 0, 5), 3/4)}", //
        "{3,3,10}");
    check("{Mean(BeniniDistribution(1, 0, 2)), DistributionParameterQ(BeniniDistribution(0, 0, 1))}", //
        "{Infinity,False}");
  }

  @Test
  public void testRatesOfMixedPrecision() {
    check("CDF(HypoexponentialDistribution({3, N(3, 30)}), 1) "
        + "- N(CDF(HypoexponentialDistribution({3, 3}), 1), 30) // Chop", //
        "0");
    check("CDF(HypoexponentialDistribution({Pi, N(Pi)}), 1.0) "
        + "- N(CDF(HypoexponentialDistribution({Pi, Pi}), 1)) // Chop", //
        "0");
    // a tiny rate is positive
    check("IntegerLength(Mean(HypoexponentialDistribution({1/10^400, 1})))", //
        "401");
  }

  @Test
  public void testListsOfValuesAndPoints() {
    check("PDF(PascalDistribution(3, 1/2), {7/2, 3})", //
        "{0,1/8}");
    // a matrix is a list of points
    check("PDF(MultinomialDistribution(3, {1/3, 2/3}), {{1, 2}, {3, 0}})", //
        "{4/9,1/27}");
    check("PDF(DirichletDistribution({2, 2, 2}), {{1/4, 1/4}, {1/3, 1/3}}) // Length", //
        "2");
  }

  @Test
  public void testMachineArgumentsAndLargeClusterNumbers() {
    check("Head /@ {CDF(CompoundPoissonDistribution(2, PoissonDistribution(1)), 3.0), "
        + "CDF(OrderDistribution({PoissonDistribution(3), 4}, 2), 3.0)}", //
        "{Real,Real}");
    // the quantile agrees with the CDF formula
    check("c = N(CDF(PolyaAeppliDistribution(4, 0.25), 6)); "
        + "{InverseCDF(PolyaAeppliDistribution(4, 0.25), c - 1/10^9), "
        + "InverseCDF(PolyaAeppliDistribution(4, 0.25), c + 1/10^9)}", //
        "{6,7}");
    // close exact rates are one rate in machine arithmetic
    check("CDF(HypoexponentialDistribution({2, 2 + 1/10^18}), 1.0) "
        + "- CDF(HypoexponentialDistribution({2, 2}), 1.0) // Chop", //
        "0");
    check("InverseCDF(HypoexponentialDistribution({2, 2 + 1/10^18}), 0.5) "
        + "- InverseCDF(HypoexponentialDistribution({2, 2}), 0.5) // Chop", //
        "0");
  }

  @Test
  public void testNumericMeanOfOrderDistribution() {
    // the mean of inexact parameters by numeric integration, if the parent has a finite mean
    check("Mean(OrderDistribution({GammaDistribution(2.0,1.0),4},3))", //
        "2.21036");
    check("Mean(OrderDistribution({LogisticDistribution(0.0,1.0),4},3))", //
        "0.5");
    check("Mean(OrderDistribution({UniformDistribution({1.0,3.0}),5},4))", //
        "2.33333");
    check("Mean(OrderDistribution({ParetoDistribution(1.0,0.5),4},4))", //
        "Mean(OrderDistribution({ParetoDistribution(1.0,0.5),4},4))");
  }

  @Test
  public void testNumericMeanOfNarrowOrderDistribution() {
    // a narrow density far from 0
    check("Mean(OrderDistribution({LogisticDistribution(1000.0,0.01),4},2))", //
        "999.995");
    check("Mean(OrderDistribution({LogisticDistribution(100.0,1.0),4},2))", //
        "99.5");
    check("Mean(OrderDistribution({GumbelDistribution(1000.0,0.1),4},2))", //
        "999.9187");
    check("Mean(OrderDistribution({LogNormalDistribution(0.0,3.0),50},1))", //
        "0.00254886");
  }
}
