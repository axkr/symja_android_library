package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Limits of terms with a factor which oscillates between known bounds, of terms whose growth depends
 * on a parameter, and limits at a branch cut or at <code>ComplexInfinity</code>.
 */
public class LimitOfOscillatingAndParametricTermsTest extends ExprEvaluatorTestCase {

  @Test
  public void testOscillatingFactors() {
    check("Limit(1/(3+Cos(x)^2),x->Infinity)", //
        "Indeterminate");
    check("Limit(E^x*(Cos(x)-3),x->Infinity)", //
        "-Infinity");
    check("Limit(E^x*(3+2*Cos(x))/x^2,x->Infinity)", //
        "Infinity");
    // 1-Sin(x) is 0 again and again
    check("Limit(E^(2*x)*(1-Sin(x))/x,x->Infinity)", //
        "Indeterminate");
    check("Limit(1/(3^n*Sin(x/3^n)^2),n->Infinity)", //
        "Limit(Csc(x/3^n)^2/3^n,n->Infinity)");
  }

  @Test
  public void testComplexInfinity() {
    check("Limit(x*Tan(3/x),x->ComplexInfinity)", //
        "3");
    check("Limit(x*Log(1-4/x),x->ComplexInfinity)", //
        "-4");
    check("Limit(x^3-x,x->ComplexInfinity)", //
        "ComplexInfinity");
    check("Limit(Cos(x)/x,x->ComplexInfinity)", //
        "Indeterminate");
    check("Limit(Log(x)/x,x->ComplexInfinity)", //
        "0");
  }

  @Test
  public void testComplexPartsOnRealApproach() {
    check("Limit(Re(x+I)/x,x->Infinity)", //
        "1");
    check("Limit(Abs(x-2*I)-x,x->Infinity)", //
        "0");
    check("Limit(x*DiracDelta(x-2),x->5)", //
        "0");
  }

  @Test
  public void testSidesOfBranchCuts() {
    check("Limit(ArcSin(3+I*h),h->0,Direction->-1)", //
        "Pi/2+I*ArcCosh(3)");
    check("Limit(ArcCosh(-2-I*h),h->0,Direction->-1)", //
        "-I*Pi+ArcCosh(2)");
  }

  @Test
  public void testParametricExponents() {
    // the exponent decides which term grows faster
    check("Limit(n^2*E^(-n^p),n->Infinity,Assumptions->Element(p,Reals))", //
        "ConditionalExpression(0,p>0)");
    check("Limit(n^2-n^p,n->Infinity)", //
        "Limit(n^2-n^p,n->Infinity)");
    check("Limit(n^2-n^p,n->Infinity,Assumptions->p>2)", //
        "-Infinity");
    check("Limit(n*E^(-a*n),n->Infinity,Assumptions->a>0)", //
        "0");
    check("Limit(E^n-n^p,n->Infinity)", //
        "Infinity");
  }

  @Test
  public void testDecayUnderAssumptions() {
    // Cosh(b*y) grows faster than E^(-2*y) decays for Re(b)>2
    check("Limit(Cosh(b*y)*E^(-2*y),y->Infinity)", //
        "Limit(Cosh(b*y)/E^(2*y),y->Infinity)");
    check("Limit(Cosh(b*y)*E^(-2*y),y->Infinity,Assumptions->Abs(Re(b))<2)", //
        "0");
    check("Limit(E^((c-5)*y)*y^3,y->Infinity,Assumptions->Re(c)<5)", //
        "0");
    check("Limit(x^(a-2),x->Infinity,Assumptions->Re(a)<2)", //
        "0");
  }

  @Test
  public void testComplementaryErrorFunction() {
    check("Limit(E^(x^2)*(Erf(x)-1),x->Infinity)", //
        "0");
  }

  @Test
  public void testSymbolicFactorAtComplexInfinity() {
    check("Limit(c*x,x->ComplexInfinity)", //
        "ComplexInfinity");
    check("Limit(c*x+d,x->ComplexInfinity)", //
        "ComplexInfinity");
    check("Limit((c*x^2+3)/x,x->ComplexInfinity)", //
        "ComplexInfinity");
    check("Limit(c/x,x->ComplexInfinity)", //
        "0");
  }

  @Test
  public void testLargePowersUnderAssumptions() {
    // the expanded power has thousands of terms
    check("Limit((2+Cos(3*x)+Cos(c*x)+Sin(x))^25/E^x,x->Infinity,Assumptions->c>0)", //
        "0");
    check("Limit((x+Sin(c*x))^40/E^(2*x),x->Infinity,Assumptions->c>0)", //
        "0");
  }

  @Test
  public void testPhaseOfVanishingPower() {
    // x*(((-2)^x)^(1/x)-2) oscillates
    check("Limit(x*(((-2)^x)^(1/x)-2),x->Infinity)", //
        "Limit((-2+((-2)^x)^(1/x))*x,x->Infinity)");
    check("Limit(((-2)^x)^(1/x)+1/x,x->Infinity)", //
        "2");
    check("Limit(5*((-2)^x)^(1/x),x->Infinity)", //
        "10");
    check("Limit(Abs(((-2)^x)^(1/x)),x->Infinity)", //
        "2");
    check("Limit(Log(((-2)^x)^(1/x)),x->Infinity)", //
        "Log(2)");
  }

  @Test
  public void testDiracDelta() {
    check("Limit(DiracDelta(2*x-Abs(2*x)),x->Infinity)", //
        "Limit(DiracDelta(-x+Abs(x))/2,x->Infinity)");
    check("Limit(DiracDelta(Cos(x)),x->Infinity)", //
        "Limit(DiracDelta(Cos(x)),x->Infinity)");
    check("Limit(DiracDelta(Sin(2/x)),x->0)", //
        "Limit(DiracDelta(Sin(2/x)),x->0)");
    check("Limit(DiracDelta(Sin(2*x)),x->0)", //
        "0");
    check("Limit(DiracDelta(x^2-9),x->3)", //
        "0");
    check("Limit(DiracDelta(E^x),x->Infinity)", //
        "0");
  }

  @Test
  public void testDominatedParametricExponent() {
    check("Limit(x^(2*x)/E^(c*x),x->Infinity)", //
        "Infinity");
    check("Limit(E^(c*x)/x^(2*x),x->Infinity)", //
        "0");
    check("Limit(Log(E^(c*x)+E^(3*x^2))/x^2,x->Infinity)", //
        "3");
  }

  @Test
  public void testConvergentArgumentOfSine() {
    check("Limit(E^x*x^2*Sin(3/x),x->Infinity)", //
        "Infinity");
    check("Limit(E^x*x*Tan(Pi+1/x),x->Infinity)", //
        "Infinity");
    check("Limit(E^x*x*Sin(Cos(x)/x),x->Infinity)", //
        "Indeterminate");
  }
}
