package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Relations which follow from the bounds of the parts of an expression, alternatives of several
 * ranges in <code>Reduce</code>, and series with inexact, symbolic or logarithmic terms.
 */
public class AssumedBoundsAndSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testBoundsOfPowersAndProducts() {
    check("Refine(y^2<4,y>2)", //
        "False");
    check("Refine(y^2<=4,-2<y<=2)", //
        "True");
    check("Refine(E^(-y)<1,y>0)", //
        "True");
    check("Refine(2/(y*z)<1,y>=2&&z>1)", //
        "True");
    check("Refine(y^3<-27,y<-3)", //
        "True");
    check("Refine(y^2>9,y>-3)", //
        "y^2>9");
    check("Refine(Log(y)>1,y>E)", //
        "True");
  }

  @Test
  public void testBoundsOfComplexParts() {
    check("Refine(Re(z)<2,Abs(z)<2)", //
        "True");
    check("Refine(Abs(z)>3,Im(z)<-3)", //
        "True");
    check("Refine(Abs(y*z)<6,Abs(y)<2&&Abs(z)<3)", //
        "True");
    check("Refine(Re(y+z)>1,Re(y)>1&&Re(z)>0)", //
        "True");
    check("Refine(Re(z)<4,Abs(Re(z))<4)", //
        "True");
    check("Refine(Im(z)>=-1,Abs(Im(z))<=1)", //
        "True");
    check("Simplify(Abs(y)<3,y>4)", //
        "False");
  }

  @Test
  public void testAlternativesOfRanges() {
    check("Reduce((E^x>1/3&&E^x<1)||(E^x>2&&E^x<5),x,Reals)", //
        "(x>-Log(3)&&x<0)||(x>Log(2)&&x<Log(5))");
    check("Reduce((E^x>1/3&&E^x<1)||x>7,x,Reals)", //
        "(x>-Log(3)&&x<0)||x>7");
    check("Reduce(Abs(Log(x))<2,x,Reals)", //
        "x>1/E^2&&x<E^2");
    check("Reduce((E^x>3&&E^x<1)||x>7,x,Reals)", //
        "x>7");
    check("Reduce(Abs(Cos(x))<1,x,Reals)", //
        "(Cos(x)>-1&&Cos(x)<0)||(Cos(x)>=0&&Cos(x)<1)");
  }

  @Test
  public void testLargeRootIndex() {
    check("RootReduce(12^(1/10^7))", //
        "2^(1/5000000)*3^(1/10000000)");
    check("RootReduce(1+3^(1/4))", //
        "Root(-2-4*#1+6*#1^2-4*#1^3+#1^4&,2,0)");
    check("Cancel((2+x)^(10^6)/(2+x)^(10^6-1))", //
        "2+x");
  }

  @Test
  public void testSumWithIntegerIndexOfBinomial() {
    check("Sum(Binomial(n,k)*Binomial(k,j)*3^k,{k,0,n},Assumptions->Element(j,Integers)&&j>=0)", //
        "(3^j*Binomial(n,j))/4^(j-n)");
    check("Sum(Binomial(k,j)*y^k,{k,0,Infinity},Assumptions->Element(j,Integers)&&j>=0)", //
        "y^j/(1-y)^(1+j)");
  }

  @Test
  public void testInexactRationalSeries() {
    check("Abs(Sum(3/(k^2-10.^-11),{k,1,Infinity})-(Pi^2/2+Pi^4/30*10^-11))<10^-14", //
        "True");
    check("Head(Sum(1/(k^2+10.^-18),{k,1,Infinity}))", //
        "Real");
    check("Sum(1/(k^2+3.),{k,1,Infinity})", //
        "0.740267");
  }

  @Test
  public void testSeriesWithParameters() {
    check("Sum(E^(2*b*k),{k,0,Infinity},Assumptions->b>0)", //
        "Sum(E^(2*b*k),{k,0,Infinity},Assumptions->b>0)");
    check("Sum((-1)^k/k^z,{k,1,Infinity})", //
        "(-1+2^(1-z))*Zeta(z)");
    check("Sum(1/(k*(k+3)),{k,m,Infinity})", //
        "(2+6*m+3*m^2)/(3*m*(1+m)*(2+m))");
    check("Sum(1/(k^3*(k+1)),{k,m,Infinity})", //
        "1/m-PolyGamma(1,m)-PolyGamma(2,m)/2");
  }

  @Test
  public void testLogarithmicTerms() {
    check("Sum(Log(k)^3/k^2,{k,1,Infinity})", //
        "-Derivative(3)[Zeta][2]");
    check("Sum(Log(k)/k^(5/2),{k,1,Infinity})", //
        "-Zeta'(5/2)");
  }

  @Test
  public void testRootsWithoutRadicals() {
    check("Sum(1/(k^5+k+3),{k,1,Infinity})", //
        "RootSum(3+#1+#1^5&,-PolyGamma(0,1-#1)/(1+5*#1^4)&)");
  }

  @Test
  public void testBoundsOfLargePowers() {
    // the powers themselves have more than 10^8 digits
    check("Refine(x^(10^9)>7,x>4/3)", //
        "True");
    check("Refine(x^(10^9)<7,0<x<2/3)", //
        "True");
    check("Refine(x^(10^9+1)<-7,x<-4/3)", //
        "True");
    check("Refine(3^(3^x)>1,x>50)", //
        "True");
    check("Simplify(x^(10^6)>5,x>7/5)", //
        "True");
    check("Refine(x^(10^9)<7,x>4/3)", //
        "False");
  }

  @Test
  public void testAbsoluteIndex() {
    check("Sum(y^Abs(k),{k,-Infinity,Infinity})", //
        "(-1-y)/(-1+y)");
    check("Sum(1/3^Abs(k),{k,-2,Infinity})", //
        "35/18");
    check("Sum(k/3^Abs(k),{k,-Infinity,Infinity})", //
        "0");
  }

  @Test
  public void testAlternatingLogarithms() {
    check("Sum((-1)^k*Log(k)/k,{k,1,Infinity})", //
        "EulerGamma*Log(2)-Log(2)^2/2");
    // the average of the partial sums is 0.193289
    check("Sum((-1)^k*Log(k)/Sqrt(k),{k,1,Infinity})//N", //
        "0.193289");
  }

  @Test
  public void testRootOfLargeDegree() {
    check("RootReduce(3^(1/131))", //
        "Root(-3+#1^131&,1,0)");
    check("RootReduce(1+3^(1/131))", //
        "1+3^(1/131)");
  }
}
