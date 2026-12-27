package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Exact p-values with ties, dependence of a vector on itself, hazard functions of discrete
 * distributions, densities off the support.
 */
public class StatisticsEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testMannWhitneyWithTies() {
    check("MannWhitneyTest({{2,4,4},{2,3,4,5}})", //
        "0.857143");
    check("MannWhitneyTest({{2,4,4},{2,3,4,5}},0,AlternativeHypothesis->\"Less\")", //
        "0.428571");
    check("MannWhitneyTest({{2,4,4},{2,3,4,5}},0,AlternativeHypothesis->\"Greater\")", //
        "0.428571");
    check("MannWhitneyTest({{2,6,7},{3,4,5,6}},0,AlternativeHypothesis->\"Greater\")", //
        "0.2");
    check("MannWhitneyTest({{4,5,6},{4,5,6}})", //
        "0.7");
    check("MannWhitneyTest({{1,2,3},{7,8,9}})", //
        "0.0");
  }

  @Test
  public void testDependenceOnItself() {
    check("Correlation({3,5,9})", //
        "1");
    check("Correlation({3.0,5,9})", //
        "1.0");
    check("KendallTau({3,5,9})", //
        "1");
    check("SpearmanRho({3,5,9.5})", //
        "1.0");
    check("BlomqvistBeta({3,5,9})", //
        "1");
    check("GoodmanKruskalGamma({3,5,9})", //
        "1");
  }

  @Test
  public void testLogLikelihoodOutsideOfTheSupport() {
    check("LogLikelihood(BernoulliDistribution(p),{1,0,3})", //
        "-Infinity");
    check("LogLikelihood(ExponentialDistribution(s),{2,-1})", //
        "-Infinity");
    check("LogLikelihood(BinomialDistribution(4,p),{1,6})", //
        "-Infinity");
    check("LogLikelihood(PoissonDistribution(m),{1,3,3/2})", //
        "-Infinity");
  }

  @Test
  public void testDensityOffTheIntegers() {
    check("PDF(PoissonDistribution(4),Pi)", //
        "0");
    check("PDF(BinomialDistribution(5,1/3),E)", //
        "0");
    check("PDF(NormalDistribution(),2+I)", //
        "0");
    check("PDF(NormalDistribution(),\"q\")", //
        "PDF(NormalDistribution(0,1),q)");
    check("CDF(ExponentialDistribution(2),\"q\")", //
        "CDF(ExponentialDistribution(2),q)");
  }

  @Test
  public void testDiscreteHazard() {
    check("HazardFunction(BernoulliDistribution(p),t)", //
        "Piecewise({{1-p,t==0},{1,t==1}},0)");
    check("HazardFunction(DiscreteUniformDistribution({2,6}),t)", //
        "Piecewise({{1/(7-t),2<=t&&t<=6}},0)");
    check("HazardFunction(DiscreteUniformDistribution({2,6}),4)", //
        "1/3");
    check("HazardFunction(GeometricDistribution(1/3),4)", //
        "1/3");
    check("HazardFunction(PoissonDistribution(3),2)", //
        "9/(-8+2*E^3)");
  }

  @Test
  public void testMedians() {
    check("Median(SinghMaddalaDistribution(q,a,b))", //
        "(-1+2^(1/q))^(1/a)*b");
    check("Quantile(SinghMaddalaDistribution(2,3,5),3/4)", //
        "5");
    check("Median(BenktanderWeibullDistribution(a,1))", //
        "1+Log(2)/a");
  }

  @Test
  public void testAround() {
    check("Around({2.5})", //
        "2.5");
    check("Around(3)", //
        "3");
    check("Around({1,3})", //
        "Around(2.0,1.41421)");
    check("Around(20,Scaled(1/10))", //
        "Around(20.0,2.0)");
    check("Re(Around(4,1))", //
        "Around(4.0,1.0)");
    check("Im(Around(4,1))", //
        "0");
    check("Conjugate(Around(4,1))", //
        "Around(4.0,1.0)");
  }

  @Test
  public void testSurvivalFunctionAtInfinity() {
    // an invalid parameter prints a message
    check("SurvivalFunction(NormalDistribution(0,-2),Infinity)", //
        "SurvivalFunction(NormalDistribution(0,-2),Infinity)");
    check("SurvivalFunction(BinormalDistribution({0,0},{1,1},1/3),Infinity)", //
        "1-CDF(BinormalDistribution({0,0},{1,1},1/3),Infinity)");
    check("SurvivalFunction(NormalDistribution(m,s),Infinity)", //
        "0");
    check("SurvivalFunction(PoissonDistribution(4),-Infinity)", //
        "1");
  }
}
