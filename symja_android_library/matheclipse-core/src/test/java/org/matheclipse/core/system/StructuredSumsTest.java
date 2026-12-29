package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Infinite sums of terms with a quadratic exponent, periodic factors, reciprocals of linear
 * functions and central binomials, and products of quotients of geometric terms.
 */
public class StructuredSumsTest extends ExprEvaluatorTestCase {

  @Test
  public void testThetaSeries() {
    check("Sum(t^(n^2), {n,-Infinity,Infinity})", //
        "EllipticTheta(3,0,t)");
    check("Sum(t^(n^2), {n,2,Infinity})", //
        "1/2*(-1-2*t+EllipticTheta(3,0,t))");
    check("Sum((-1)^n*t^(3*n^2), {n,0,Infinity})", //
        "1/2*(1+EllipticTheta(4,0,t^3))");
    check("Sum(t^(n^2+n), {n,1,Infinity})", //
        "-1+EllipticTheta(2,0,t)/(2*t^(1/4))");
    check("Sum(t^(n*(n-3)), {n,0,Infinity})", //
        "(1+t^2+EllipticTheta(2,0,t)/(2*t^(1/4)))/t^2");
    check("Sum((-1)^n*t^(n*(n+6)), {n,1,Infinity})", //
        "(1-2*t+2*t^4-2*t^9-EllipticTheta(4,0,t))/(2*t^9)");
    check("Sum((-1)^n*t^(n^2+n), {n,-Infinity,Infinity})", //
        "0");
    check("Sum(1/5^(n^2), {n,1,Infinity})", //
        "1/2*(-1+EllipticTheta(3,0,1/5))");
    check("Sum((-1/3)^(n^2+n), {n,0,Infinity})", //
        "-1/2*(-1)^(3/4)*3^(1/4)*EllipticTheta(2,0,-1/3)");
  }

  @Test
  public void testDivergentThetaSeries() {
    check("Quiet(Sum(3^(n^2), {n,1,Infinity}))", //
        "Sum(3^n^2,{n,1,Infinity})");
    check("Sum(n*t^(n^2), {n,1,Infinity})", //
        "Sum(n*t^n^2,{n,1,Infinity})");
  }

  @Test
  public void testSumsOfSquares() {
    check("Sum(SquaresR(5,n)*t^n, {n,0,Infinity})", //
        "EllipticTheta(3,0,t)^5");
    check("Sum(SquaresR(2,n)/7^n, {n,1,Infinity})", //
        "-1+EllipticTheta(3,0,1/7)^2");
    check("Sum(3*SquaresR(2,n)/n^2, {n,1,Infinity})", //
        "2*Catalan*Pi^2");
    check("Sum(SquaresR(2,n)/n^5, {n,1,Infinity})", //
        "5/384*Pi^5*Zeta(5)");
    check("Sum(SquaresR(4,n)/n^4, {n,1,Infinity})", //
        "7/80*Pi^4*Zeta(3)");
    check("Sum(SquaresR(4,n)/n^2, {n,1,Infinity})", //
        "Sum(SquaresR(4,n)/n^2,{n,1,Infinity})");
  }

  @Test
  public void testPeriodicTerms() {
    check("Sum((-1)^Floor(n/2)/(n+2), {n,0,Infinity})", //
        "1/4*(4-Pi+Log(4))");
    check("Sum((-1)^Floor((n+1)/2)/(2*n+1), {n,0,Infinity})", //
        "Log(Cos(Pi/8))/Sqrt(2)-Log(Sin(Pi/8))/Sqrt(2)");
    check("Sum((-1)^Floor(n/2)/n^2, {n,1,Infinity})", //
        "Catalan-Pi^2/48");
    check("Sum((Mod(n,3)-1)/(n+1), {n,0,Infinity})", //
        "-Pi/(6*Sqrt(3))-Log(3)/2");
    check("Sum(Mod(n,4)/5^n, {n,0,Infinity})", //
        "95/312");
    check("Sum(Mod(n,3)*t^n, {n,0,Infinity})", //
        "(-t-2*t^2)/(-1+t^3)");
    check("Sum(Floor(n/2)/n!, {n,0,Infinity})", //
        "Cosh(1)/2");
    check("Sum(Ceiling(n/4)/2^n, {n,1,Infinity})", //
        "16/15");
  }

  @Test
  public void testDivergentPeriodicTerms() {
    check("Quiet(Sum(Mod(n,2)-1/2, {n,1,Infinity}))", //
        "Sum(-1/2+Mod(n,2),{n,1,Infinity})");
    check("Quiet(Sum((-1)^Floor(n/2), {n,1,Infinity}))", //
        "Sum((-1)^Floor(n/2),{n,1,Infinity})");
    check("Quiet(Sum(Mod(n,4)/n, {n,1,Infinity}))", //
        "Sum(Mod(n,4)/n,{n,1,Infinity})");
  }

  @Test
  public void testReciprocalsOfLinearFunctions() {
    check("Sum(1/((3*n+2)*27^n), {n,0,Infinity})", //
        "-3*Sqrt(3)*ArcTan(Sqrt(3)/7)+3/2*Log(13/4)");
    check("Sum((-1)^n/((3*n+1)*27^n), {n,0,Infinity})", //
        "Sqrt(3)*ArcTan(Sqrt(3)/5)+Log(16/7)/2");
    check("Sum(1/((4*n+1)*81^n), {n,1,Infinity})", //
        "-1+3/2*ArcTan(1/3)+3/8*Log(4)");
    check("Sum(1/((6*n+5)*64^n), {n,0,Infinity})", //
        "-8/3*Pi/Sqrt(3)+(-16*ArcTan(Sqrt(3)/5))/Sqrt(3)+8/3*Log(21)");
    check("Sum((8/125)^n/(3*n-1), {n,1,Infinity})", //
        "-2/5*ArcTan(1/(2*Sqrt(3)))/Sqrt(3)+Log(13/3)/15");
    check("Sum(1/((3*n+1)*5^n), {n,0,Infinity})", //
        "Hypergeometric2F1(1/3,1,4/3,1/5)");
  }

  @Test
  public void testCentralBinomials() {
    check("Sum(n*(n+1)/Binomial(2*n,n), {n,0,Infinity})", //
        "2+16/27*Pi/Sqrt(3)");
    check("Sum(n^2*2^n/Binomial(2*n,n), {n,1,Infinity})", //
        "11+7/2*Pi");
    check("Sum((-1)^n*n*3^n/Binomial(2*n,n), {n,2,Infinity})", //
        "111/98+4/49*Sqrt(3/7)*ArcSinh(Sqrt(3)/2)");
  }

  @Test
  public void testHarmonicNumbers() {
    check("Sum(HarmonicNumber(n,4)/n^4, {n,1,Infinity})", //
        "13/113400*Pi^8");
    check("Sum(HarmonicNumber(n-1,2)/n^2, {n,1,Infinity})", //
        "Pi^4/120");
    check("Sum(1/(m^3*n^3), {n,1,Infinity}, {m,1,n-1})", //
        "1/2*(-Pi^6/945+Zeta(3)^2)");
    check("Sum(HarmonicNumber(n)/(n*(n+2)), {n,1,Infinity})", //
        "1/12*(6+Pi^2)");
    check("Sum(HarmonicNumber(n)/(n*(3*n+3)), {n,2,Infinity})", //
        "1/18*(-3+Pi^2)");
  }

  @Test
  public void testProductsOfGeometricQuotients() {
    check("Product(1-1/(3^n+1), {n,1,Infinity})", //
        "1/QPochhammer(-1/3,1/3)");
    check("Product((5^n-1)/(5^n+1), {n,1,Infinity})", //
        "QPochhammer(1/5,1/5)/QPochhammer(-1/5,1/5)");
    check("Product(1+1/(7^n-1), {n,2,Infinity})", //
        "1/QPochhammer(1/49,1/7)");
    check("Product(1+2/(9^n-3), {n,1,Infinity})", //
        "QPochhammer(1/9,1/9)/QPochhammer(1/3,1/9)");
    check("Product(1-2/(3^n-1), {n,1,Infinity})", //
        "0");
    check("Product((2^n+3)/(2^n+1), {n,0,Infinity})", //
        "QPochhammer(-3,1/2)/QPochhammer(-1,1/2)");
    check("Check(Product(1+1/(4^n+2^n), {n,1,Infinity}), message)", //
        "Product(1+1/(2^n+4^n),{n,1,Infinity})");
  }

  /** The inner sums evaluate to theta functions of <code>x^k</code>. */
  @Test
  public void testSeriesOfThetaProducts() {
    check("Series(Product(Sum((-1)^j*x^(j^2*k), {j,-Infinity,Infinity}), {k,1,Infinity}), {x,0,7})", //
        "1-2*x-2*x^2+2*x^3+4*x^4+6*x^5-6*x^6-2*x^7+O(x)^8");
    check("Series(Product(Sum(x^(j*(j+1)*k), {j,0,Infinity}), {k,1,Infinity}), {x,0,7})", //
        "1+x^2+x^4+3*x^6+O(x)^8");
  }

  @Test
  public void testHarmonicNumbersOfSymbolicOrder() {
    check("Sum(HarmonicNumber(n,s)/n^s, {n,1,Infinity})", //
        "1/2*(Zeta(s)^2+Zeta(2*s))");
    check("Sum(3*HarmonicNumber(n-1,s)/n^s, {n,1,Infinity})", //
        "3/2*(Zeta(s)^2-Zeta(2*s))");
    check("Sum(HarmonicNumber(n,5/2)/n^(5/2), {n,1,Infinity})", //
        "1/2*(Zeta(5/2)^2+Zeta(5))");
  }

  /** The terms <code>r(n)*w^n/Binomial(2*n,n)</code> grow like <code>n^(d+1/2)*(w/4)^n</code>. */
  @Test
  public void testDivergentCentralBinomials() {
    check("Check(Sum(n*4^n/Binomial(2*n,n), {n,1,Infinity}), diverges, Sum::div)", //
        "diverges");
    check("Check(Sum(4^n/(n*Binomial(2*n,n)), {n,1,Infinity}), diverges, Sum::div)", //
        "diverges");
    check("Check(Sum((-6)^n/(n^3*Binomial(2*n,n)), {n,1,Infinity}), diverges, Sum::div)", //
        "diverges");
    check("Check(Sum(4^n/(n^2*Binomial(2*n,n)), {n,1,Infinity}), diverges, Sum::div)", //
        "Pi^2/2");
  }

  @Test
  public void testRationalPeriods() {
    check("Sum(Mod(n,-3)/2^n, {n,1,Infinity})", //
        "-10/7");
    check("Sum(Mod(n,3/2)/2^n, {n,1,Infinity})", //
        "5/7");
    check("Sum(Mod(2*n,-5)/3^n, {n,0,Infinity})", //
        "-156/121");
  }

  /** The constant parts of one period cancel, but the terms don't tend to 0. */
  @Test
  public void testDivergentPeriodicTermsWithParameter() {
    check("Sum((-1)^Floor(n/2)*(n+c)/n, {n,1,Infinity})", //
        "Sum(((-1)^Floor(n/2)*(c+n))/n,{n,1,Infinity})");
    check("Sum((n+c)*(Mod(n,2)-1/2)/n, {n,1,Infinity})", //
        "Sum(((c+n)*(-1/2+Mod(n,2)))/n,{n,1,Infinity})");
    check("Sum(c*(-1)^Floor(n/2)/n^2, {n,1,Infinity})", //
        "c*(Catalan-Pi^2/48)");
  }

  @Test
  public void testLargeExponentOfSumOfSquares() {
    check("Head(Sum(SquaresR(2,n)/n^20001, {n,1,Infinity}))", //
        "Times");
  }

  @Test
  public void testProductsWithZeroFactor() {
    check("Product((3^n-9)/(3^n+1), {n,1,Infinity})", //
        "0");
    // not defined for n==2
    check("Product((3^n+1)/(3^n-9), {n,1,Infinity})", //
        "Product((1+3^n)/(-9+3^n),{n,1,Infinity})");
    check("Product((3^n-9)/(3^n+1), {n,3,Infinity})", //
        "QPochhammer(1/3,1/3)/QPochhammer(-1/27,1/3)");
    check("Product(3^n/(3^n+1), {n,20000000,Infinity})", //
        "Product(3^n/(1+3^n),{n,20000000,Infinity})");
  }
}
