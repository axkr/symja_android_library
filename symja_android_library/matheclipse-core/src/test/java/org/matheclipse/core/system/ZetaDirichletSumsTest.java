package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Closed forms of sums with the zeta function and with arithmetic functions, and further values. */
public class ZetaDirichletSumsTest extends ExprEvaluatorTestCase {

  @Test
  public void testZetaMinusOne() {
    check("Sum(Zeta(k)-1,{k,2,Infinity})", //
        "1");
    check("Sum(Zeta(2*k)-1,{k,1,Infinity})", //
        "3/4");
    check("Sum((-1)^k*(Zeta(k)-1),{k,2,Infinity})", //
        "1/2");
    check("Sum(k*(Zeta(2*k)-1),{k,1,Infinity})", //
        "1/48*(3+4*Pi^2)");
    check("Sum(3^k*(Zeta(2*k)-1),{k,1,Infinity})", //
        "1/2*(4-Sqrt(3)*Pi*Cot(Sqrt(3)*Pi))");
  }

  @Test
  public void testZetaMinusOneDivergent() {
    // (4/m^2)^k doesn't fall for m == 2
    check("Sum(4^k*(Zeta(2*k)-1),{k,1,Infinity})", //
        "Sum(4^k*(-1+Zeta(2*k)),{k,1,Infinity})");
    check("Sum((-5)^k*(Zeta(2*k)-1),{k,1,Infinity})", //
        "Sum((-5)^k*(-1+Zeta(2*k)),{k,1,Infinity})");
    // Zeta(1) is a pole
    check("Sum(Zeta(k)-1,{k,1,Infinity})", //
        "Sum(-1+Zeta(k),{k,1,Infinity})");
  }

  @Test
  public void testDivisorSigmaProducts() {
    check("Sum(DivisorSigma(1,n)^2/n^4,{n,1,Infinity})", //
        "7/4*Zeta(3)^2");
    check("Sum(DivisorSigma(0,n)^2/n^2,{n,1,Infinity})", //
        "5/72*Pi^4");
    check("Sum(DivisorSigma(1,n)*DivisorSigma(2,n)/n^5,{n,1,Infinity})", //
        "(Pi^6*Zeta(3)*Zeta(5))/(540*Zeta(7))");
    check("Sum(DivisorSigma(1,n)^2/n^3,{n,1,Infinity})", //
        "Sum(DivisorSigma(1,n)^2/n^3,{n,1,Infinity})");
    check("Sum(2^PrimeNu(n)/n^2,{n,1,Infinity})", //
        "5/2");
  }

  @Test
  public void testHurwitzLerchPhiAtZero() {
    check("Table(HurwitzLerchPhi(1/2,-n,0),{n,1,5})", //
        "{2,6,26,150,1082}");
  }

  @Test
  public void testGegenbauerNegativeDegree() {
    check("{GegenbauerC(-1,-1,-1/2),GegenbauerC(-2,3/4,1/3),GegenbauerC(-3,2,x)}", //
        "{0,0,0}");
    // the poles cancel: GegenbauerC(-2.000001,-3/2,0.4) is near 0.10584
    check("GegenbauerC(-2,-3/2,2/5)", //
        "1323/12500");
    check("GegenbauerC(-1,-5/2,x)-GegenbauerC(6,-5/2,x)", //
        "0");
    check("Expand(GegenbauerC(-2,-1/2,x))", //
        "x/2-x^3/2");
    check("{GegenbauerC(-1,-1/2,0),GegenbauerC(-1,-1/2,1),GegenbauerC(-1,-1/2,-1)}", //
        "{1/2,0,0}");
    check("GegenbauerC(-4,-1,2/5)", //
        "0");
    check("{GegenbauerC(-2,1,x),GegenbauerC(-1,1/2,x)}", //
        "{-1,1}");
  }

  @Test
  public void testGegenbauerNegativeIntegerParameter() {
    check("{GegenbauerC(-3/2,-2,x),GegenbauerC(5/3,-1,1/4),GegenbauerC(2*I,-4,y)}", //
        "{0,0,0}");
    check("GegenbauerC(-3/2,-2,0.7)", //
        "0.0");
    // a polynomial for an integer degree
    check("GegenbauerC(3,-2,x)", //
        "-4*x");
    check("GegenbauerC(n,-2,x)", //
        "GegenbauerC(n,-2,x)");
  }

  @Test
  public void testGegenbauerSpecialValues() {
    check("Table(GegenbauerC(n,l,z)-(GegenbauerC(n,l,x)/.x->z),"//
        + "{n,1,4},{l,{-5,-5/2,-2/5,3/2,4}},{z,-1,1})//Flatten//Union", //
        "{0}");
    check("{GegenbauerC(3,-2,1),GegenbauerC(4,-3/2,0),GegenbauerC(5,3,-1)}", //
        "{-4,3/8,-252}");
  }

  @Test
  public void testReplacePartAssociation() {
    check("ReplacePart({a,b,c,d},<|2->x,4->y|>)", //
        "{a,x,c,y}");
    check("ReplacePart({{a,b},{c,d}},<|{1,2}->x,{2,1}->y|>)", //
        "{{a,x},{y,d}}");
    check("ReplacePart({a,b},<||>)", //
        "{a,b}");
  }

  @Test
  public void testFunctionExpandGammaPowers() {
    check("FunctionExpand(z!*(z-1)!^2/(z-2)!^3)", //
        "(-1+z)^3*z");
    check("FunctionExpand(Gamma(z+3)^2/(Gamma(z)*Gamma(z+1)))", //
        "z*(1+z)^2*(2+z)^2");
    // the exponents have the sum 1
    check("FunctionExpand(Gamma(z+3)^2/Gamma(z))", //
        "Gamma(3+z)^2/Gamma(z)");
  }

  @Test
  public void testNSolveWorkingPrecision() {
    check("NSolve(Cos(x)==x,x,Reals,WorkingPrecision->30)", //
        "{{x->0.739085133215160641655312087674}}");
  }

  @Test
  public void testBinaryDigits() {
    check("With({d=RealDigits(Pi,2,250)},Abs(FromDigits(d,2)-Pi)<2^(-247))", //
        "True");
    check("Length(First(RealDigits(Pi,2,250)))", //
        "250");
  }
}
