package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Infinite products over a range from <code>-Infinity</code>, with a factor 0, over the primes, over
 * the zeros of Bessel functions and with alternating factors.
 */
public class ProductToInfinityTest extends ExprEvaluatorTestCase {

  @Test
  public void testFromNegativeInfinity() {
    check("Product(1-4/(9*k^2),{k,-Infinity,-1})", //
        "3/4*Sqrt(3)/Pi");
    check("N(Product((k^2+3)/(k^2+4),{k,-Infinity,Infinity})-(Sinh(Sqrt(3)*Pi)/Sinh(2*Pi))^2)//Chop", //
        "0");
  }

  @Test
  public void testFactorZero() {
    check("Product((k-7)*f(k),{k,1,Infinity})", //
        "0");
    check("Product((3+k)*Log(k),{k,1,Infinity})", //
        "0");
    check("Product(1-Cos(Pi*k/3),{k,1,Infinity})", //
        "0");
  }

  @Test
  public void testPrimes() {
    check("Product(1/(1-Prime(k)^(-s)),{k,1,Infinity},Assumptions->Re(s)>1)", //
        "Zeta(s)");
    check("Product(1-1/Prime(k)^4,{k,1,Infinity})", //
        "90/Pi^4");
    check("Product(1-1/Prime(k),{k,1,Infinity})", //
        "0");
  }

  @Test
  public void testBesselZerosAndAlternatingFactors() {
    check("Product(1-9/BesselJZero(2,k)^2,{k,1,Infinity})", //
        "8/9*BesselJ(2,3)");
    check("Product(1+(-1)^k/(3*k+1),{k,1,Infinity})", //
        "1/2^(1/3)");
    check("Product(Exp(1/k^3),{k,1,Infinity})", //
        "E^Zeta(3)");
  }

  @Test
  public void testNoWrongLimit() {
    // the partial products don't tend to 0
    check("Product(Cos(x/3^k)^2,{k,1,Infinity})", //
        "Product(Cos(x/3^k)^2,{k,1,Infinity})");
  }

  @Test
  public void testNumericalPowers() {
    // the exact factors are fractions of thousands of digits
    check("NProduct((1+1/k^3)^k,{k,1,Infinity})", //
        "3.74666");
  }

  @Test
  public void testFactorZeroAndPole() {
    // the pole follows after the first 32 factors
    check("Product((-2+k)*Tan((k*Pi)/90),{k,1,Infinity})", //
        "Product((-2+k)*Tan(1/90*k*Pi),{k,1,Infinity})");
    check("Product((-2+k)*Csc((k*Pi)/60),{k,1,Infinity})", //
        "Product((-2+k)*Csc(1/60*k*Pi),{k,1,Infinity})");
    check("Product((-2+k)*Zeta(45-k),{k,1,Infinity})", //
        "Product((-2+k)*Zeta(45-k),{k,1,Infinity})");
    check("Product((k-2)*Zeta(k+3),{k,1,Infinity})", //
        "0");
    check("Product((k-2)/(3^k+1),{k,1,Infinity})", //
        "0");
    check("Product((k-2)/k!,{k,1,Infinity})", //
        "0");
  }

  @Test
  public void testSkippedBesselZero() {
    check("Product(1-BesselJZero(0,2)^2/BesselJZero(0,k)^2,{k,3,Infinity})//N", //
        "0.219995");
    check("Product(1-BesselJZero(0,1)^2/BesselJZero(0,k)^2,{k,2,Infinity})", //
        "1/2*BesselJ(1,BesselJZero(0,1))*BesselJZero(0,1)");
    check("Product(1-5.783185962946785/BesselJZero(0,k)^2,{k,2,Infinity})", //
        "Product(1-5.78319/BesselJZero(0,k)^2,{k,2,Infinity})");
  }
}
