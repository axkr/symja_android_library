package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Limits and infinite products of factors which are powers with the variable in base and exponent. */
public class GrowingFactorsLimitTest extends ExprEvaluatorTestCase {

  @Test
  public void testHyperfactorialAsymptotics() {
    check("Limit(Hyperfactorial(n)/(n^(n^2/2+n/2+1/12)*E^(-n^2/4)),n->Infinity)", //
        "Glaisher");
    check("Limit(n^2*(Hyperfactorial(n)/(Glaisher*n^(n^2/2+n/2+1/12)*E^(-n^2/4))-1),n->Infinity)", //
        "1/720");
  }

  @Test
  public void testPowersWithVariableExponent() {
    check("Limit(5^x*(x/(5*x-2))^x,x->Infinity)", //
        "E^(2/5)");
    check("Limit(5^x*(x/(5*x-2))^x*(1+3/x)^x,x->Infinity)", //
        "E^(17/5)");
  }

  @Test
  public void testProductOfPowersOfQuotients() {
    check("Product((1+1/k)^k,{k,1,n})", //
        "(1+n)^(1+n)/Gamma(2+n)");
    check("Product((1+2/k)^k,{k,1,n})", //
        "((1+n)^(1+n)*(2+n)^(2+n))/Gamma(3+n)^2");
  }

  @Test
  public void testInfiniteProductOfPowers() {
    check("Product((k/(k+1))^k,{k,1,Infinity})", //
        "0");
    check("Product((1+1/k)^k/E*(1+1/(2*k)),{k,1,Infinity})", //
        "(Sqrt(2)*E)/Pi");
  }

  @Test
  public void testEllipticFactors() {
    check("Limit(((1+x^2)*Sqrt((4+x^2)/(1+x^2))*EllipticF(ArcTan(x),3/4))/(2*Sqrt(4+5*x^2+x^4)),x->Infinity)", //
        "EllipticK(3/4)/2");
    check("Limit(EllipticF(ArcTan(x),1/3)*(2*x+1)/Sqrt(x^2+5),x->Infinity)", //
        "2*EllipticK(1/3)");
  }
}
