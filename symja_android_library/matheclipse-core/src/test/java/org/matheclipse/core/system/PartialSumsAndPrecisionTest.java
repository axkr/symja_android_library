package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Partial sums with a factorial or a geometric term, their limits, and numeric functions which keep
 * the digits of their arguments.
 */
public class PartialSumsAndPrecisionTest extends ExprEvaluatorTestCase {

  @Test
  public void testExponentialPartialSum() {
    check("Sum(1/j!,{j,0,m})", //
        "(E*Gamma(1+m,1))/m!");
    check("Sum(j^2/j!,{j,0,m})", //
        "-2/m!-m/m!+(2*E*Gamma(1+m,1))/m!");
    check("Sum(3^j/(j+1)!,{j,0,m})", //
        "-1/3+3^m/(1+m)!+(E^3*Gamma(1+m,3))/(3*m!)");
    check("Table(Sum(j^3*2^j/(j+2)!,{j,1,m})-Sum(j^3*2^j/(j+2)!,{j,1,5})/.m->5,{1})//N//Chop", //
        "{0}");
  }

  @Test
  public void testLerchPartialSum() {
    check("Sum(y^j/j,{j,1,m})", //
        "-y^(1+m)*LerchPhi(y,1,1+m)-Log(1-y)");
    check("N((Sum((1/4)^j/(2*j+1)^2,{j,0,m})/.m->6)-Sum((1/4)^j/(2*j+1)^2,{j,0,6}))//Chop", //
        "0");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testIncompleteGammaLimit() {
    check("Limit(Gamma(1+m,3)/m!,m->Infinity)", //
        "1");
    check("Limit((Gamma(1+m,2)-5)/m!,m->Infinity)", //
        "1");
    check("Limit(m*(1-Gamma(1+m,3)/m!),m->Infinity)", //
        "0");
    check("Limit((Gamma(m,4)-Gamma(m,3))/4^m,m->Infinity)", //
        "0");
    check("Limit(Sum(j/j!,{j,0,m}),m->Infinity)", //
        "E");
  }

  @Test
  public void testExponentialsLimit() {
    check("Limit(b^m,m->Infinity,Assumptions->Abs(b)<1)", //
        "0");
    check("Limit((a^m-3*b^m)/(2*a^m+b^m),m->Infinity,Assumptions->0<b<a)", //
        "1/2");
    check("Limit(Hypergeometric1F1(2,m,5),m->Infinity)", //
        "1");
  }

  @Test
  public void testDigitsOfArguments() {
    check("z=SetPrecision(4/3,24);Precision(Gudermannian(z))", //
        "24");
    check("Precision(KelvinBer(0,z))", //
        "24");
    check("Precision(EllipticK(z/5))", //
        "24");
    check("Abs(Gudermannian(z)-N(Gudermannian(4/3),30))<10^-22", //
        "True");
  }

  @Test
  public void testWrongNumberOfArguments() {
    check("MarcumQ(1/4,0.7`9)", //
        "MarcumQ(0.25,0.7)");
    check("LegendreP(0.3)", //
        "LegendreP(0.3)");
  }

  @Test
  public void testRandomInteger() {
    check("Union(Table(Random(Integer,{2.5,4.5}),{60}))", //
        "{3,4}");
    check("Union(Table(Random(Integer,{1/3,5/2}),{60}))", //
        "{1,2}");
    check("Union(Table(Random(Integer,-7/2),{90}))", //
        "{-3,-2,-1,0}");
    check("Random(Integer,-0.25)", //
        "0");
  }

  @Test
  public void testSmallerTermsOfASum() {
    check("Limit((1+3/n+(-1/3)^n)^n,n->Infinity)", //
        "E^3");
    check("Limit((1+5/n+q^n)^n,n->Infinity,Assumptions->0<q<1)", //
        "E^5");
    check("Limit(n*(Log(p^n+q^n+2*q^n/n)-n*Log(q)),n->Infinity,Assumptions->0<p<q)", //
        "2");
    check("Limit(n*(Log(n*5^n+4*5^n+(-3)^n)-n*Log(5)-Log(n)),n->Infinity)", //
        "4");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testPowersOfIncompleteGamma() {
    check("Limit((Gamma(n,3)/Gamma(n))^n,n->Infinity)", //
        "1");
    check("Limit(Sign(Gamma(n,3)-Gamma(n)),n->Infinity)", //
        "-1");
  }

  @Test
  public void testInverseErf() {
    check("{InverseErf(-1/3),InverseErf(-y)}", //
        "{-InverseErf(1/3),InverseErf(-y)}");
  }

  @Test
  public void testTeXForm() {
    check("TeXForm(2.5`20-3.5`20*I)", //
        "2.5 - 3.5\\,i ");
  }

  @Test
  public void testHankelSeries() {
    check("Series(HankelH1(0,y),{y,0,2})", //
        "1+(I*(2*EulerGamma-2*Log(2)+2*Log(y)))/Pi+(-1/4+(I*1/2*(1-EulerGamma+Log(2)-Log(y)))/Pi)*y^\n" //
            + "2+O(y)^3");
    check("Series(HankelH2(1/3,y),{y,0,0})", //
        "(I*2*2^(1/3))/(Sqrt(3)*Gamma(2/3)*y^(1/3))+O(y)^(1/3)");
  }

  @Test
  public void testSymbolicLowerLimit() {
    check("Sum(2^j/j!,{j,m,Infinity})", //
        "E^2+(-E^2*Gamma(m,2))/(-1+m)!");
    check("Sum(1/j!,{j,m+2,Infinity})", //
        "E+(-E*Gamma(2+m,1))/(1+m)!");
    check("N((Sum(2^j/j!,{j,m,Infinity})/.m->4)-Sum(2^j/j!,{j,4,Infinity}))//Chop", //
        "0");
  }

  @Test
  public void testSeriesWithoutItsTail() {
    check("Sum(4^j/(2*j)!,{j,0,m})", //
        "Cosh(2)+(-4^(1+m)*HypergeometricPFQ({1},{2+m,1/2*(3+2*m)},1))/(2*(1+m))!");
    check("Sum((-1)^j/j!^2,{j,0,m})", //
        "BesselJ(0,2)+(-(-1)^(1+m)*HypergeometricPFQ({1},{2+m,2+m},-1))/((1+m)!)^2");
    check("N((Sum(4^j/(2*j)!,{j,0,m})/.m->3)-Sum(4^j/(2*j)!,{j,0,3}))//Chop", //
        "0");
  }

  @Test
  public void testIntegralsOverRealIntervals() {
    check("Integrate(E^Re(3*x),{x,0,2})", //
        "-1/3+E^6/3");
    check("Integrate(Abs(Conjugate(x)-2*I)^2,{x,0,1})", //
        "13/3");
    check("Integrate(Im(x)+Conjugate(x)^3,{x,0,2})", //
        "4");
    check("Integrate(Re(c*x^2),{x,0,1})", //
        "Re(c)/3");
  }

  @Test
  public void testFibonacciPolynomial() {
    check("FunctionExpand(Fibonacci(k,2*x))", //
        "((2*x+Sqrt(4+4*x^2))^k/2^k+(-2^k*Cos(k*Pi))/(2*x+Sqrt(4+4*x^2))^k)/Sqrt(4+4*x^2)");
    // the formula has a pole, the polynomials for an integer k are finite
    check("FunctionExpand(Fibonacci(k,2*I))", //
        "Fibonacci(k,I*2)");
    check("FunctionExpand(Fibonacci(k,-2*I))", //
        "Fibonacci(k,-I*2)");
    check("N(FunctionExpand(Fibonacci(3/2,2)))", //
        "1.32623");
  }

  @Test
  public void testSimplifyBounds() {
    check("Simplify(x>-1&&x<=4&&x>=0)", //
        "x>=0&&x<=4");
    check("Simplify(x<5||x<=7)", //
        "x<=7");
    check("Simplify(x<1&&x>3)", //
        "False");
  }

  @Test
  public void testPowerSeriesAtASingularPointOfTheBesselForm() {
    check("DSolve({y''(x)+x^2*y(x)==0,y(0)==0,y'(0)==3},y(x),x)", //
        "{{y(x)->3*x*Hypergeometric0F1(5/4,-x^4/16)}}");
    check("DSolve({y''(x)-4*x^2*y(x)==0,y(0)==2,y'(0)==0},y(x),x)", //
        "{{y(x)->2*Hypergeometric0F1(3/4,x^4/4)}}");
  }
}
