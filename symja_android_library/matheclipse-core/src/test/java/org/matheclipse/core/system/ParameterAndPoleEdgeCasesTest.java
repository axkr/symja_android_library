package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Closed forms at the edges of their range: the start of a recurrence, a parameter with the value
 * <code>0</code>, a pole of the integrand, degenerate data.
 */
public class ParameterAndPoleEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumFromNegativeCatalanIndex() {
    // CatalanNumber(-1) is -1: the ratio of consecutive numbers doesn't hold for the next step
    check("Table(Sum(CatalanNumber(k-1),{k,0,n})/.n->j,{j,0,4})", //
        "{-1,0,1,3,8}");
    check("Table(Sum(CatalanNumber(k),{k,0,n})/.n->j,{j,0,4})", //
        "{1,2,4,9,23}");
    check("Sum(CatalanNumber(k-1)*(k-1)/(k+1),{k,0,n})", //
        "Sum(((-1+k)*CatalanNumber(-1+k))/(1+k),{k,0,n})");
    check("Sum(CatalanNumber(k-1)*(k-1)/(k+1),{k,1,n})", //
        "-1/3+CatalanNumber(n)/3");
  }

  @Test
  public void testSumWithSymbolicFactor() {
    check("Sum((k+a)/(k!)^2,{k,0,Infinity})", //
        "a*BesselI(0,2)+BesselI(1,2)");
    check("Sum((k+a)/(k!)^2,{k,0,Infinity})/.a->0", //
        "BesselI(1,2)");
    check("Sum((2*k+a)/(k!)^2,{k,0,Infinity})/.a->0", //
        "2*BesselI(1,2)");
    check("Sum((k+a)*(k+b)/(k!)^2,{k,0,Infinity})/.{a->0,b->0}", //
        "BesselI(1,2)+BesselI(2,2)");
    check("Sum((k+a)*(k+a+1)/(k!)^2,{k,0,Infinity})/.a->0", //
        "2*BesselI(1,2)+BesselI(2,2)");
    check("Sum((k+a)/(k!)^3,{k,0,Infinity})", //
        "a*HypergeometricPFQ({},{1,1},1)+HypergeometricPFQ({},{2,2},1)");
  }

  @Test
  public void testRealValueForConjugateParameters() {
    check("HypergeometricPFQ({I,-I,1.0},{1+I,1-I},0.5)", //
        "1.31806");
    check("Head(N(Sum(1/((k^2+1)*k!),{k,0,Infinity})))", //
        "Real");
    check("Head(HypergeometricPFQ({I,1+I,1.0},{1+I/2,1-I},0.5))", //
        "Complex");
  }

  @Test
  public void testHypergeometric2F1Polynomial() {
    check("Hypergeometric2F1(-2,3,3/2,x)", //
        "1/5*(5-20*x+16*x^2)");
    check("Hypergeometric2F1(4,-3,3/2,x)", //
        "1/7*(7-56*x+112*x^2-64*x^3)");
    check("Hypergeometric2F1(-2,3,3/2,1/3)", //
        "1/45");
    check("Hypergeometric2F1(1/3,2/3,3/2,x)", //
        "(3*Sin(ArcSin(Sqrt(x))/3))/Sqrt(x)");
  }

  @Test
  public void testDiscreteLimitOnResidueClasses() {
    check("DiscreteLimit(Sin(Pi*n/2),n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit(Cos(Pi*n/3),n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit(Cos(Pi*n/100),n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit((-1)^n+Sin(1)^n,n->Infinity)", //
        "Indeterminate");
    // constant on the integers
    check("DiscreteLimit(Cos(2*Pi*n+1),n->Infinity)", //
        "Cos(1)");
    check("DiscreteLimit(n*Sin(2*Pi*n+1/n),n->Infinity)", //
        "1");
    check("DiscreteLimit(Sin(Pi*n/2)^2+Mod(n+1,2),n->Infinity)", //
        "1");
    check("DiscreteLimit(Sin(Pi*n/2)/n,n->Infinity)", //
        "0");
  }

  @Test
  public void testAsymptoticIntegrateWithPole() {
    check("AsymptoticIntegrate(Exp(-x*t)*Tan(t),{t,0,2},{x,Infinity,2})", //
        "AsymptoticIntegrate(Tan(t)/E^(t*x),{t,0,2},{x,Infinity,2})");
    check("AsymptoticIntegrate(Exp(-x*t)*Tan(t),{t,0,Pi/2},{x,Infinity,2})//Head", //
        "AsymptoticIntegrate");
    check("AsymptoticIntegrate(Exp(-x*t)*Cot(t-1),{t,0,3},{x,Infinity,2})//Head", //
        "AsymptoticIntegrate");
    check("AsymptoticIntegrate(Exp(-x*t)*Gamma(t-1/2),{t,0,2},{x,Infinity,2})//Head", //
        "AsymptoticIntegrate");
    check("AsymptoticIntegrate(Exp(-x*t)/(1-t),{t,0,1},{x,Infinity,2})//Head", //
        "AsymptoticIntegrate");
    // no pole on the range, a removable one, or an integrable singularity
    check("AsymptoticIntegrate(Exp(-x*t)*Tan(t),{t,0,1},{x,Infinity,2})", //
        "1/x^2");
    check("AsymptoticIntegrate(Exp(-x*t^2)*t*Cot(t),{t,-1,1},{x,Infinity,2})", //
        "Sqrt(Pi)*Sqrt(1/x)");
    check("AsymptoticIntegrate(Exp(-x*t)/Sqrt(1-t),{t,0,1},{x,Infinity,2})", //
        "1/(2*x^2)+1/x");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAsymptoticSolveThreeRealRoots() {
    check("AsymptoticSolve(y^3-y==x,y,{x,0,1},Reals)", //
        "{{y->-1+x/2},{y->-x},{y->1+x/2}}");
    check("AsymptoticSolve(y^3-4*y+x==0,y,{x,0,2},Reals)", //
        "{{y->-2-x/8+3/256*x^2},{y->x/4},{y->2-x/8-3/256*x^2}}");
    check("AsymptoticSolve(y^3+3*y+x==0,y,{x,0,2},Reals)", //
        "{{y->-x/3}}");
    check("AsymptoticSolve(y^2+1==x,y,{x,0,2},Reals)", //
        "{}");
  }

  @Test
  public void testScaleEstimateOfZeros() {
    check("FindDistributionParameters({0,0},MaxwellDistribution(t))", //
        "FindDistributionParameters({0,0},MaxwellDistribution(t))");
    check("EstimatedDistribution({0,0},RayleighDistribution(t))", //
        "EstimatedDistribution({0,0},RayleighDistribution(t))");
    check("FindDistributionParameters({1,2},RayleighDistribution(m))", //
        "{m->1.11803}");
  }
}
