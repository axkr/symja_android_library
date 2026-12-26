package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Power series sums, asymptotic integrals and roots. */
public class SeriesSumAndAsymptoticTest extends ExprEvaluatorTestCase {

  @Test
  public void testWrongHypergeometricRows() {
    check("N(Hypergeometric2F1(1,3/2,-5/2,1/3))-Hypergeometric2F1(1.0,1.5,-2.5,1/3)//Chop", //
        "0");
    check("N(Hypergeometric2F1(1,3/2,-3/2,1/3))-Hypergeometric2F1(1.0,1.5,-1.5,1/3)//Chop", //
        "0");
    check("Hypergeometric2F1(1,3/2,2,z)", //
        "(2*(1-Sqrt(1-z)))/(Sqrt(1-z)*z)");
  }

  @Test
  public void testHypergeometricCancellation() {
    check("HypergeometricPFQ({a,b,c},{c,d},z)", //
        "HypergeometricPFQ({a,b},{d},z)");
    check("HypergeometricPFQ({1,1,1},{3/2,2},z)", //
        "ArcSin(Sqrt(z))^2/z");
  }

  @Test
  public void testSums() {
    check("Sum(Binomial(2*n,n)*x^n,{n,1,Infinity})", //
        "(1-Sqrt(1-4*x))/Sqrt(1-4*x)");
    check("Sum(x^k/(k^2+3*k+2),{k,0,Infinity})", //
        "(x+Log(1-x)-x*Log(1-x))/x^2");
    check("Sum(1/(k^2+4)^2,{k,1,Infinity})", //
        "1/32*(-1+Pi*Coth(2*Pi)+2*Pi^2*Csch(2*Pi)^2)");
    check("GeneratingFunction(1/(n+2),n,x)", //
        "(-1-Log(1-x)/x)/x");
  }

  @Test
  public void testAsymptoticSolve() {
    check("AsymptoticSolve(y^2-x*y+1==0,y,{x,Infinity,3})", //
        "{{y->1/x^3+1/x},{y->-1/x+x}}");
    check("AsymptoticSolve(y^2+x*y-2==0,y,{x,0,2})", //
        "{{y->-Sqrt(2)-x/2-x^2/(8*Sqrt(2))},{y->Sqrt(2)-x/2+x^2/(8*Sqrt(2))}}");
    check("AsymptoticSolve(x*y^2-y+1==0,{y,1},{x,0,3})", //
        "{{y->1+x+2*x^2+5*x^3}}");
  }

  @Test
  public void testAsymptoticIntegrate() {
    // a growing amplitude: the terms from x^4 down to x^0
    check("AsymptoticIntegrate(t^4*E^(-t),{t,x,Infinity},{x,Infinity,1})", //
        "(24+24*x+12*x^2+4*x^3+x^4)/E^x");
    check("AsymptoticIntegrate(E^(-x*t)/(1+t),{t,0,Infinity},{x,Infinity,3})", //
        "2/x^3-1/x^2+1/x");
    check("AsymptoticIntegrate(E^(-x*t^2),{t,-1,2},{x,Infinity,2})", //
        "Sqrt(Pi)*Sqrt(1/x)");
  }

  @Test
  public void testEllipticClosedForms() {
    check("EllipticPi(1,Pi/4,0)", //
        "1");
    check("EllipticPi(1/2,Pi/6,1/2)", //
        "2*(-Sqrt(3/14)/2+EllipticE(Pi/6,1/2))");
    check("N(EllipticPi(1,Pi/4,1/3))-" //
        + "NIntegrate(1/((1-Sin(t)^2)*Sqrt(1-Sin(t)^2/3)),{t,0,Pi/4})//Chop", //
        "0");
    check("EllipticPi(0,m)", //
        "EllipticK(m)");
    check("EllipticPi(n,0)", //
        "Pi/(2*Sqrt(1-n))");
  }

  @Test
  public void testHypergeometricAtZero() {
    check("Hypergeometric2F1(1,3/2,2,0)", //
        "1");
    check("N(Hypergeometric2F1(1,3/2,2,1/4))-Hypergeometric2F1(1.0,1.5,2.0,0.25)//Chop", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDivergentPolynomialSeries() {
    // |3+Sqrt(8)|/2 > 1
    check("Sum(ChebyshevT(k,3)/2^k,{k,0,Infinity})", //
        "Sum(ChebyshevT(k,3)/2^k,{k,0,Infinity})");
    check("Sum(LegendreP(k,2)/2^k,{k,0,Infinity})", //
        "Sum(LegendreP(k,2)/2^k,{k,0,Infinity})");
    check("Sum(ChebyshevT(k,3)/10^k,{k,0,Infinity})", //
        "70/41");
  }

  @Test
  public void testHarmonicExponentialSeries() {
    check("Sum(HarmonicNumber(k)*x^k/k!,{k,0,Infinity})", //
        "E^x*(EulerGamma+Gamma(0,x)+Log(x))");
    check("Sum(HarmonicNumber(k)*(-1)^k/k!,{k,0,Infinity})", //
        "(EulerGamma-ExpIntegralEi(1))/E");
    check("N(Sum(HarmonicNumber(k)*(-1)^k/k!,{k,0,Infinity}))", //
        "-0.484829");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAsymptoticIntegrateDivergent() {
    check("AsymptoticIntegrate(E^t/t,{t,0,x},{x,Infinity,1})", //
        "AsymptoticIntegrate(E^t/t,{t,0,x},{x,Infinity,1})");
    check("AsymptoticIntegrate(E^(t^2),{t,-Infinity,x},{x,Infinity,1})", //
        "AsymptoticIntegrate(E^t^2,{t,-Infinity,x},{x,Infinity,1})");
    check("AsymptoticIntegrate(E^t/(1+t),{t,0,x},{x,Infinity,1})", //
        "E^x/x");
    // the exponent is largest at infinity
    check("AsymptoticIntegrate(E^(-t+x*(t^2-t)/(1+t^2)),{t,0,Infinity},{x,Infinity,1})", //
        "AsymptoticIntegrate(E^(-t+((-t+t^2)*x)/(1+t^2)),{t,0,Infinity},{x,Infinity,1})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAsymptoticSolveOverReals() {
    check("Length(AsymptoticSolve(y^3+y==x,y,{x,Infinity,3},Reals))", //
        "1");
    check("Chop(N(y/.AsymptoticSolve(y^3+y==x,y,{x,Infinity,3},Reals)/.x->1000))", //
        "{9.96667}");
    check("Chop(N(y/.AsymptoticSolve(y^3+y==x,y,{x,-Infinity,3},Reals)/.x->-1000))", //
        "{-9.96667}");
    check("{Length(AsymptoticSolve(y^2+y==-x,y,{x,-Infinity,2},Reals))," //
        + "AsymptoticSolve(y^2+y==-x,y,{x,Infinity,2},Reals)}", //
        "{2,{}}");
    check("Length(AsymptoticSolve(y^3+y==x,y,{x,Infinity,3}))", //
        "3");
  }

  @Test
  public void testRealClosedForms() {
    check("HypergeometricPFQ({},{1/3,2/3},-8)>6", //
        "True");
    check("Sign(HypergeometricPFQ({},{1/3,2/3},-8))", //
        "1");
    check("EllipticPi(2,Pi/6,2)<1", //
        "True");
    check("EllipticE(0.5,2.0)", //
        "0.456992");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRepeatedQuadraticDenominator() {
    check("Sum(1/(k^2+9)^2,{k,1,Infinity})", //
        "1/324*(-2+3*Pi*Coth(3*Pi)+9*Pi^2*Csch(3*Pi)^2)");
    check("Sum(1/(k^2+3)^3,{k,1,Infinity})//FreeQ(#,PolyGamma)&", //
        "True");
    check("Abs(N(Sum((k+2)/(k^2+3)^2,{k,1,Infinity})-NSum((k+2)/(k^2+3)^2,{k,1,Infinity})))<10^(-9)", //
        "True");
    check("Abs(N(Sum(1/(k^2+k+5)^2,{k,2,Infinity})-NSum(1/(k^2+k+5)^2,{k,2,Infinity})))<10^(-9)", //
        "True");
  }

  @Test
  public void testAsymptoticSolveFirstOrder() {
    check("AsymptoticSolve(x^2-7*x+12+e==0,x,e->0)", //
        "{{x->3+e},{x->4-e}}");
    check("AsymptoticSolve(y^2+5*x==0,y,{x,0,1},Reals)", //
        "{}");
    check("AsymptoticSolve(y^2+5*x==0,y,{x,0,1},Reals,Direction->\"FromBelow\")//Length", //
        "2");
  }
}
