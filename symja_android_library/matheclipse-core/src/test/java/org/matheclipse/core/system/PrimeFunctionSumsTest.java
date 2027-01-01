package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Sums and products over the primes of a function of 1/p. */
public class PrimeFunctionSumsTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testAnalyticSummand() {
    // Sum(PrimeZetaP(3*j)/j!)
    check("NSum(Exp(1/Prime(k)^3)-1,{k,1,Infinity},WorkingPrecision->30)", //
        "0.183642272048935163087452895361");
    check("NSum(1-Cos(2/Prime(k)),{k,1,Infinity})", //
        "0.854658");
    check("Abs(NSum(Log(1+1/Prime(k)^2),{k,1,Infinity})-Log(15/Pi^2))<10^-14", //
        "True");
  }

  @Test
  public void testProducts() {
    check("Abs(NProduct(Sqrt(1-1/Prime(k)^2),{k,1,Infinity})-Sqrt(6)/Pi)<10^-14", //
        "True");
    check("Abs(NProduct(1-1/Prime(k)^3,{k,1,Infinity})-1/Zeta(3))<10^-14", //
        "True");
    check("NProduct(Cos(1/Prime(k)),{k,1,Infinity})", //
        "0.792194");
  }

  @Test
  public void testLeadingTermOfHighOrder() {
    // the product of 1+1/p^33 is Zeta(33)/Zeta(66)
    check("Abs(NSum(Log(1+1/Prime(k)^33),{k,1,Infinity})/N(Log(Zeta(33)/Zeta(66)),30)-1)<10^-12", //
        "True");
    check("Abs(NProduct(Sqrt(1-1/Prime(k)^32),{k,1,Infinity})-1/Sqrt(Zeta(32)))<10^-14", //
        "True");
    // the sum is as small as its first term
    check("Abs(NSum(Log(1+1/Prime(k)^29),{k,40,Infinity})/Sum(1.0/Prime(k)^29,{k,40,300})-1)<10^-12", //
        "True");
  }

  @Test
  public void testDifferenceOfDivergentParts() {
    check("NSum(1/(Prime(k)-1)-1/Prime(k),{k,1,Infinity})", //
        "0.773157");
    check("NSum(f(k)+g(k),{k,1,Infinity})", //
        "NSum(f(k)+g(k),{k,1,Infinity})");
    check("NSum(1/k+1/k^2,{k,1,Infinity})", //
        "ComplexInfinity");
  }

  @Test
  public void testDivergentSum() {
    check("NSum(1/Prime(k),{k,1,Infinity})", //
        "NSum(1/Prime(k),{k,1,Infinity})");
  }
}
