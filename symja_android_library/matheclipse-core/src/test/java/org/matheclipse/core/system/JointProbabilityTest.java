package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Probabilities of several variables and transformed distributions. */
public class JointProbabilityTest extends ExprEvaluatorTestCase {

  @Test
  public void testContinuous() {
    check("Probability(Abs(x-y)<1/4, {Distributed(x,UniformDistribution()),Distributed(y," //
        + "UniformDistribution())})", //
        "7/16");
    check("Probability(x+2*y<z, {Distributed(x,UniformDistribution()),Distributed(y," //
        + "UniformDistribution()),Distributed(z,UniformDistribution({0,2}))})", //
        "7/24");
    check("Probability(2*x-y>1, {Distributed(x,NormalDistribution(1,2)),Distributed(y," //
        + "NormalDistribution(3,4))})", //
        "1/2-Erf(1/4)/2");
    check("Probability(x>0&&y>0&&x<1, {Distributed(x,NormalDistribution()),Distributed(y," //
        + "NormalDistribution())})", //
        "Erf(1/Sqrt(2))/4");
    check("Probability(x<2*y, {Distributed(x,ExponentialDistribution(a)),Distributed(y," //
        + "ExponentialDistribution(b))})", //
        "(2*a)/(2*a+b)");
  }

  @Test
  public void testDiscrete() {
    check("Probability(x<y, {Distributed(x,GeometricDistribution(1/4)),Distributed(y," //
        + "GeometricDistribution(1/3))})", //
        "1/3");
    check("Probability(x>=y, {Distributed(x,GeometricDistribution(1/4)),Distributed(y," //
        + "GeometricDistribution(1/3))})", //
        "2/3");
    check("Probability(x!=y, {Distributed(x,GeometricDistribution(1/4)),Distributed(y," //
        + "GeometricDistribution(1/3))})", //
        "5/6");
    check("Probability(x<=y, {Distributed(x,BinomialDistribution(2,1/3)),Distributed(y," //
        + "BinomialDistribution(3,1/2))})", //
        "8/9");
    check("Probability(x+y==4, {Distributed(x,PoissonDistribution(a)),Distributed(y," //
        + "PoissonDistribution(b))})", //
        "(a+b)^4/(24*E^(a+b))");
  }

  @Test
  public void testSymbolicBounds() {
    check("Probability(x<=a, Distributed(x,ExponentialDistribution(l)))", //
        "Piecewise({{1-1/E^(a*l),a>=0}},0)");
    check("Probability(a<x, Distributed(x,NormalDistribution()))", //
        "Erfc(a/Sqrt(2))/2");
    check("Probability(x==k, Distributed(x,PoissonDistribution(m)))", //
        "Piecewise({{m^k/(E^m*k!),k==Floor(k)&&k>=0}},0)");
    check("Probability(x==a, Distributed(x,NormalDistribution()))", //
        "0");
  }

  @Test
  public void testNamedTransformations() {
    check("TransformedDistribution(E^x, Distributed(x,NormalDistribution(m,s)))", //
        "LogNormalDistribution(m,s)");
    check("TransformedDistribution(-2*Log(x), Distributed(x,UniformDistribution()))", //
        "ExponentialDistribution(1/2)");
    check("TransformedDistribution(1/x, Distributed(x,GammaDistribution(a,b)))", //
        "InverseGammaDistribution(a,1/b)");
    check("TransformedDistribution(x+y, {Distributed(x,ExponentialDistribution(2)),Distributed(y," //
        + "ExponentialDistribution(3))})", //
        "HypoexponentialDistribution({2,3})");
    check("TransformedDistribution(x+y, {Distributed(x,UniformDistribution({1,2})),Distributed(y," //
        + "UniformDistribution({1,2}))})", //
        "TriangularDistribution({2,4})");
  }

  @Test
  public void testTransformedDensity() {
    check("PDF(TransformedDistribution(1/x,Distributed(x,UniformDistribution({1,2}))),y)", //
        "Piecewise({{1/y^2,1/2<=y<=1}},0)");
    check("PDF(TransformedDistribution(2*x^3+1,Distributed(x,UniformDistribution({0,2}))),y)", //
        "Piecewise({{1/(6*2^(1/3)*(-1+y)^(2/3)),y>1&&y<=17}},0)");
    check("PDF(TransformedDistribution(x^2,Distributed(x,NormalDistribution(1,1))),y)", //
        "Piecewise({{(E^(-(1+Sqrt(y))^2/2)+E^(-1/2+Sqrt(y)-y/2))/(2*Sqrt(2*Pi)*Sqrt(y))," //
            + "y>\n0}},0)");
    check("CDF(TransformedDistribution(x^2,Distributed(x,UniformDistribution())),y)", //
        "Piecewise({{Sqrt(y),0<y<1},{1,y>=1}},0)");
    check("CDF(TransformedDistribution(1/x,Distributed(x,UniformDistribution({1,2}))),3/4)", //
        "2/3");
    check("CDF(TransformedDistribution(3-2*x,Distributed(x,ExponentialDistribution(2))),y)", //
        "Piecewise({{E^(-3+y),y<3},{1,y>=3}},0)");
  }

  @Test
  public void testExpectations() {
    check("Expectation(Abs(x), Distributed(x,NormalDistribution(0,s)))", //
        "Sqrt(2/Pi)*s");
    check("Expectation(Sin(2*x+1), Distributed(x,NormalDistribution(m,s)))", //
        "Sin(1+2*m)/E^(2*s^2)");
    check("Expectation(x^(1/3), Distributed(x,LogNormalDistribution(m,s)))", //
        "E^(m/3+s^2/18)");
    check("Mean(ParameterMixtureDistribution(ExponentialDistribution(l),Distributed(l," //
        + "GammaDistribution(3,1))))", //
        "1/2");
    check("Variance(ParameterMixtureDistribution(PoissonDistribution(m),Distributed(m," //
        + "ExponentialDistribution(2))))", //
        "3/4");
    check("Cumulant(PoissonDistribution(m),r)", //
        "Piecewise({{m,r>=1}},0)");
    check("PDF(BinormalDistribution(r),{x,y})", //
        "E^((-x^2+2*r*x*y-y^2)/(2*(1-r^2)))/(2*Pi*Sqrt(1-r^2))");
  }

  @Test
  public void testTwoRootsOfASquare() {
    check("CDF(TransformedDistribution((x+1)^2,Distributed(x,NormalDistribution(0,1))),4.0)" //
        + "-(CDF(NormalDistribution(0,1),1.0)-CDF(NormalDistribution(0,1),-3.0))//Chop", //
        "0");
    check("PDF(TransformedDistribution((x+1)^2,Distributed(x,NormalDistribution(0,1))),4.0)" //
        + "-(PDF(NormalDistribution(0,1),1.0)+PDF(NormalDistribution(0,1),-3.0))/4//Chop", //
        "0");
    check("CDF(TransformedDistribution((1-2*x)^2,Distributed(x,NormalDistribution(0,1))),4.0)" //
        + "-(CDF(NormalDistribution(0,1),1.5)-CDF(NormalDistribution(0,1),-0.5))//Chop", //
        "0");
    // the two slopes differ
    check("PDF(TransformedDistribution(Log(x)^2,Distributed(x,LogNormalDistribution(0,1))),1.0)" //
        + "-PDF(ChiSquareDistribution(1),1.0)//Chop", //
        "0");
  }

  @Test
  public void testDataDistributions() {
    check("Probability(x==y,{Distributed(x,EmpiricalDistribution({1/2,3/2}))," //
        + "Distributed(y,EmpiricalDistribution({1/2,5/2}))})", //
        "1/4");
    check("Probability(x<=y,{Distributed(x,EmpiricalDistribution({1/2,3/2}))," //
        + "Distributed(y,EmpiricalDistribution({1/2,3/2}))})", //
        "3/4");
    check("Probability(x==a,Distributed(x,EmpiricalDistribution({1/2,2})))===0", //
        "False");
  }

  @Test
  public void testMarginalOfRepeatedFactors() {
    check("MarginalDistribution(ProductDistribution({NormalDistribution(0,1),2}," //
        + "ExponentialDistribution(1)),2)", //
        "NormalDistribution(0,1)");
    check("MarginalDistribution(ProductDistribution({NormalDistribution(0,1),2}," //
        + "ExponentialDistribution(1)),3)", //
        "ExponentialDistribution(1)");
  }

  @Test
  public void testDataAndDimensionLimits() {
    check("FindDistributionParameters(SparseArray({1,2,3}),PoissonDistribution(m))", //
        "{m->2.0}");
    check("UniformDistribution(2000000000)", //
        "UniformDistribution(2000000000)");
  }

  @Test
  public void testBoundsOfDiscreteValues() {
    check("Probability(x<k,Distributed(x,PoissonDistribution(m)))", //
        "Piecewise({{GammaRegularized(Ceiling(k),m),Ceiling(k)>=1}},0)");
    check("Probability(x>=k,Distributed(x,GeometricDistribution(1/3)))", //
        "Piecewise({{(2/3)^Ceiling(k),Ceiling(k)>=1}},1)");
    check("Probability(x>=5/2,Distributed(x,GeometricDistribution(1/3)))", //
        "8/27");
  }

  @Test
  public void testMonotoneSinesAndClosedEnds() {
    check("PDF(TransformedDistribution(Cos(x),Distributed(x,UniformDistribution({0,1}))),y)", //
        "Piecewise({{1/Sqrt(1-y^2),y>=Cos(1)&&y<1}},0)");
    check("PDF(TransformedDistribution(Tan(x),Distributed(x,UniformDistribution({-1,1}))),y)", //
        "Piecewise({{1/(2+2*y^2),-Tan(1)<=y<=Tan(1)}},0)");
    check("PDF(TransformedDistribution(4-x,Distributed(x,UniformDistribution({1,3}))),y)", //
        "Piecewise({{1/2,1<=y<=3}},0)");
    check("Expectation(Abs(x),Distributed(x,NormalDistribution(0,s)))", //
        "Sqrt(2/Pi)*s");
    check("Expectation(E^(2*x),Distributed(x,LaplaceDistribution(m,b)))", //
        "ConditionalExpression(E^(2*m)/(1-4*b^2),b<1/2)");
    check("StandardDeviation(UniformDistribution({a,b}))", //
        "(-a+b)/(2*Sqrt(3))");
  }
}
