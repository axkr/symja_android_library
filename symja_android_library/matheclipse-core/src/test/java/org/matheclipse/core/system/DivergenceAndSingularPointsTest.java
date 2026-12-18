package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Divergent numerical products, powers of 0 with a symbolic exponent, extra roots of radical
 * equations, impulses at the initial point, poles of hypergeometric functions and limits,
 * integrals and sums at singular points.
 */
public class DivergenceAndSingularPointsTest extends ExprEvaluatorTestCase {

  @Test
  public void testDivergentNumericalProduct() {
    check("NProduct(3/2,{k,1,Infinity})", //
        "ComplexInfinity");
    check("NProduct(1-2/(k+3),{k,1,Infinity})", //
        "0.0");
    check("NProduct(1+(-1)^k*2/Sqrt(k),{k,5,Infinity})", //
        "0.0");
    // the argument of the partial products has no limit
    check("NProduct(1+3*I/k,{k,1,Infinity})", //
        "NProduct(1+3*I/k,{k,1,Infinity})");
    // an arithmetic function without a majorant is not extrapolated
    check("NProduct(1+1/Prime(Prime(k))^3,{k,1,Infinity})", //
        "NProduct(1+1/Prime(Prime(k))^3,{k,1,Infinity})");
    // a rational function of the primes is an Euler product: Zeta(3)/Zeta(6)
    check("NProduct(1+1/Prime(k)^3,{k,1,Infinity})", //
        "1.18156");
    check("NProduct(1+MoebiusMu(k)/3^k,{k,1,Infinity})", //
        "1.13764");
    check("NProduct(1+4/k^2,{k,1,Infinity})", //
        "42.61292");
    // the factor 0 for k==3 decides the product, not the growth of the later ones
    check("NProduct(k-3,{k,1,Infinity})", //
        "0.0");
  }

  @Test
  public void testTermsWhichVanishAtTheIntegers() {
    check("NSum(Sin(3*Pi*k)/k^2,{k,1,Infinity})", //
        "0.0");
    // there is no term for k==0
    check("NSum(Sin(Pi*k)/k,{k,0,Infinity})", //
        "NSum(Sin(Pi*k)/k,{k,0,Infinity})");
  }

  @Test
  public void testPowerOfZero() {
    check("Together(0^(2-b)/(b-2)+d)", //
        "(0^(2-b)-2*d+b*d)/(-2+b)");
    check("Factor(0^(3+b)*y+y)", //
        "(1+0^(3+b))*y");
    check("Cancel(0^(1-b)/(b+1))", //
        "0^(1-b)/(1+b)");
    check("Limit(0^(x-2),x->2)", //
        "Indeterminate");
    check("Limit(0^(x-2),x->2,Direction->-1)", //
        "0");
    check("Limit(3*0^(x^4),x->0)", //
        "0");
  }

  @Test
  public void testExtraRootsOfRadicalEquations() {
    // each root is valid for some c: for c == 2*I only the one with the minus sign
    check("Solve(y/Sqrt(4-y^2)==c,y)", //
        "{{y->(-2*c)/Sqrt(1+c^2)},{y->(2*c)/Sqrt(1+c^2)}}");
    check("Solve(x+Sqrt(x)==2*a,x)", //
        "{{x->1/2*(1+4*a-Sqrt(1+8*a))}}");
    // both roots solve the equation for some values of a
    check("Solve(Sqrt(x+a)==x,x)", //
        "{{x->1/2*(1-Sqrt(1+4*a))},{x->1/2*(1+Sqrt(1+4*a))}}");
    // the second root only for a<=-100
    check("Length(Solve(x-Sqrt(x)==a+100,x))", //
        "2");
  }

  @Test
  public void testRemovableSingularityOfARootQuotient() {
    // 0/0 at x == 9, and a root in the denominator is not cancelled
    check("Solve((x-9)/(Sqrt(x)-3)==6,x)", //
        "{}");
    check("Solve((x^2-9)/(x-3)==6,x)", //
        "{{x->3}}");
  }

  @Test
  public void testCoefficientsOfRadicalRoots() {
    check("Solve(x-Sqrt(x)==a/2+b,x)", //
        "{{x->1/2*(1+a+2*b-Sqrt(1+2*a+4*b))},{x->1/2*(1+a+2*b+Sqrt(1+2*a+4*b))}}");
    check("Solve(x-Sqrt(x)==3*a+50,x)", //
        "{{x->1/2*(101+6*a+Sqrt(3)*Sqrt(67+4*a))},{x->1/2*(101+6*a-Sqrt(3)*Sqrt(67+4*a))}}");
  }

  @Test
  public void testZeroTestAwayFromTheRealAxis() {
    // Log(E^x) is x only for Abs(Im(x)) < Pi
    check("PossibleZeroQ(Log(E^x)-x)", //
        "False");
    check("PossibleZeroQ(Sqrt(E^(4*y))-E^(2*y))", //
        "False");
    check("PossibleZeroQ(Log(x^2)-Log(x*x))", //
        "True");
  }

  @Test
  public void testTwoSidedLimitOfExponentialIntegrals() {
    check("Limit(ExpIntegralEi(2*x)-Log(x),x->0)", //
        "Indeterminate");
    check("Limit(ExpIntegralE(1,3*x^2)+2*Log(x),x->0)", //
        "Indeterminate");
  }

  @Test
  public void testMachineValuesOfSpecialFunctions() {
    check("Abs(Gamma(3/7,-80000.0)/N(Gamma(3/7,-80000),30)-1)<10^(-14)", //
        "True");
    check("HarmonicNumber(1.5+2.0*I,3.0)", //
        "1.20012+I*0.0623616");
  }

  @Test
  public void testImpulseAtTheInitialPoint() {
    check("DSolve({y'(x)+2*y(x)==DiracDelta(x),y(0)==3},y(x),x)", //
        "{{y(x)->(3+HeavisideTheta(x))/E^(2*x)}}");
    check("DSolve({y''(x)+9*y(x)==DiracDelta(x),y(0)==0,y'(0)==0},y(x),x)", //
        "{{y(x)->1/3*HeavisideTheta(x)*Sin(3*x)}}");
    check("DSolve({y'(x)==5*DiracDelta(x),y(0)==-1},y(x),x)", //
        "{{y(x)->-1+5*HeavisideTheta(x)}}");
  }

  @Test
  public void testInexactLowerPole() {
    check("Hypergeometric2F1(2,3,-2.0,0.25)", //
        "ComplexInfinity");
    check("Hypergeometric0F1(-3.0,2.0)", //
        "ComplexInfinity");
    check("HypergeometricPFQ({1,2,5},{-2.0,3},0.25)", //
        "ComplexInfinity");
    // the series ends before the pole
    check("Hypergeometric2F1(-1,2,-2.0,0.5)", //
        "1.5");
  }

  @Test
  public void testHarmonicNumberCancellation() {
    check("Abs(HarmonicNumber(1.0*10^(-12),3.5)/N(HarmonicNumber(10^(-12),7/2),30)-1)<10^(-13)", //
        "True");
    check("Head(HarmonicNumber(-0.25,2.5))", //
        "Real");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLimitOfRootQuotient() {
    // the squeeze theorem took an upper bound of the denominator for a bound of the quotient
    check("Limit(x/Sqrt(1-Cos(3*x)),x->0,Direction->-1)", //
        "Sqrt(2)/3");
    check("Limit(Sin(2*x)/Sqrt(1-Cos(x)),x->0,Direction->1)", //
        "-2*Sqrt(2)");
    check("Integrate(Sqrt(1-Cos(3*x)),{x,0,1})", //
        "2/3*Sqrt(2)-2/3*Sin(3)/Sqrt(1-Cos(3))");
  }

  @Test
  public void testLimitOfExponentialIntegrals() {
    check("Limit(Gamma(0,2*x)+Log(x),x->0)", //
        "-EulerGamma-Log(2)");
    check("Limit(Gamma(-1,x)-1/x-Log(x),x->0,Direction->-1)", //
        "-1+EulerGamma");
    check("Limit(Gamma(-2,x)-1/(2*x^2)+1/x+Log(x)/2,x->0,Direction->-1)", //
        "3/4-EulerGamma/2");
  }

  @Test
  public void testDigammaSums() {
    check("Sum(1/(k*(2*k+3)),{k,1,Infinity})", //
        "8/9-Log(4)/3");
    check("FunctionExpand(PolyGamma(0,7/2))", //
        "46/15-EulerGamma-Log(4)");
  }

  @Test
  public void testInverseFunctionOfExpAndSqrt() {
    check("InverseFunction(Exp)[3]", //
        "Log(3)");
    check("InverseFunction(Sqrt)[y]", //
        "y^2");
  }

  @Test
  public void testIntegralOfBoxFunctions() {
    check("Integrate(UnitBox(x/3)*x^2,{x,-5,5})", //
        "9/4");
    check("Integrate(UnitTriangle(x-2)*x,{x,0,5})", //
        "2");
    check("Integrate(Clip(2*x)*x,{x,0,2})", //
        "47/24");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegralOfTrigPowers() {
    check("Integrate(Sin(x)^2/(1+x^2),{x,0,Infinity})", //
        "Pi/4-Pi/(4*E^2)");
    check("Integrate(Cos(3*x)^2/(4+x^2),{x,-Infinity,Infinity})", //
        "Pi/4+Pi/(4*E^12)");
  }

  @Test
  public void testIntegralByReflectionAtAPole() {
    check("Integrate(x^2/(1-E^(3*x)),{x,-2,2})", //
        "8/3");
    // the pole at 0 is not cancelled
    check("Integrate(1/(1-E^(3*x)),{x,-2,2})", //
        "Integrate(1/(1-E^(3*x)),{x,-2,2})");
  }

  @Test
  public void testIntegralByReflection() {
    check("Integrate(Cos(2*x)^2/(1+E^(5*x)),{x,-Pi,Pi})", //
        "Pi/2");
    check("Integrate(x^4/(1+E^(3*x)),{x,-2,2})", //
        "32/5");
  }

  @Test
  public void testParametersOfASumAreNotPowerExpanded() {
    // Sqrt(c^2) is not c, and Log(d^2) is not 2*Log(d)
    check("FreeQ(Sum((Sqrt(c^2)+k*Log(d^2))/(k^2*(6*k+5)),{k,1,Infinity})" //
        + " /. {Sqrt(c^2)->u,Log(d^2)->v}, c|d)", //
        "True");
  }

  @Test
  public void testPowerOfZeroWithALateSignChange() {
    check("Limit(0^(x-10^5),x->Infinity)", //
        "0");
    check("Limit(0^(10^6-x),x->Infinity)", //
        "ComplexInfinity");
    check("Limit(0^(x-10^(-8)),x->0,Direction->-1)", //
        "ComplexInfinity");
  }

  @Test
  public void testRemovableSingularityWithAConstantRoot() {
    check("Solve((x^2-25)/((x-5)*(1+Sqrt(3)))==10/(1+Sqrt(3)),x)", //
        "{{x->5}}");
  }

  @Test
  public void testZeroFactorFarOutInAProduct() {
    check("NProduct(k-3000,{k,1,Infinity})", //
        "0.0");
    check("NProduct((4000-k)/3,{k,1,Infinity})", //
        "0.0");
    check("NProduct(k+3000,{k,1,Infinity})", //
        "ComplexInfinity");
  }

  @Test
  public void testStepAtZeroWrittenInACondition() {
    check("DSolve({y'(x)==0,y(2)==3*HeavisideTheta(0)+1},y(x),x)", //
        "{{y(x)->1+3*HeavisideTheta(0)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInverseQuadratureAsAFunction() {
    check("Head(y /. First(DSolve(5*(1-y(x))*y(x)*y''(x)==2*(1-2*y(x))*y'(x)^2,y,x)))", //
        "Function");
  }
}
