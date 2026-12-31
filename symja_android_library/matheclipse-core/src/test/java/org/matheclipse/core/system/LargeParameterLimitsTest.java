package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Limits at <code>Infinity</code> of hypergeometric and incomplete gamma functions whose parameters
 * and arguments grow together, and of Bessel functions.
 */
public class LargeParameterLimitsTest extends ExprEvaluatorTestCase {

  @Test
  public void testArgumentInProportionToParameter() {
    check("Limit(Hypergeometric1F1(1,k,k/4),k->Infinity)", //
        "4/3");
    check("Limit(Hypergeometric1F1(1,k,-3*k),k->Infinity)", //
        "1/4");
    check("Limit(Hypergeometric1F1(1/2,2*k,k),k->Infinity)", //
        "Sqrt(2)");
    check("Limit(Hypergeometric0F1(3*k,k),k->Infinity)", //
        "E^(1/3)");
    check("Limit(Hypergeometric1F1(k,4*k,2),k->Infinity)", //
        "Sqrt(E)");
    check("Limit(Hypergeometric2F1(1,k,3*k,1/2),k->Infinity)", //
        "6/5");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testCancellingTerms() {
    check("Limit(Hypergeometric1F1(2,k,k/3),k->Infinity)", //
        "9/4");
    check("Limit(Hypergeometric1F1(3,k,-k),k->Infinity)", //
        "1/8");
    check("Limit(Hypergeometric1F1(1,k,3*k),k->Infinity)", //
        "Infinity");
  }

  @Test
  public void testIncompleteGamma() {
    check("Limit(Gamma(k,3*k)/Gamma(k),k->Infinity)", //
        "0");
    check("Limit(Gamma(k,k+2)/Gamma(k),k->Infinity)", //
        "1/2");
    check("Limit(Gamma(k,k/5)/Gamma(k),k->Infinity)", //
        "1");
    check("Limit(Gamma(k+1,k/5)/k!,k->Infinity)", //
        "1");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testDifferenceOfLargeTerms() {
    // -Infinity: the function of the smaller argument is larger
    check("Limit(k+Gamma(k,k/3)-Gamma(k,k/4),k->Infinity)", //
        "Limit(k-Gamma(k,k/4)+Gamma(k,k/3),k->Infinity)");
    check("Limit(5^k*(Hypergeometric1F1(1,k,k/3)-Hypergeometric1F1(1,3*k,k))+k,k->Infinity)===Infinity", //
        "False");
    // the terms don't cancel
    check("Limit(k+2*Gamma(k,k/3)-Gamma(k,k/4),k->Infinity)", //
        "Infinity");
    check("Limit(k+Gamma(k,k/3)-3*Gamma(k,k/4),k->Infinity)", //
        "-Infinity");
  }

  @Test
  public void testSmallArgument() {
    check("Limit(3^k*Sin((-1/5)^k),k->Infinity)", //
        "0");
    check("Limit(ArcTan((-1/2)^k)-(-1/2)^k,k->Infinity)", //
        "0");
  }

  @Test
  public void testBesselFunctionsAtInfinity() {
    check("Limit(BesselJ(3,x)-BesselY(1,x),x->Infinity)", //
        "0");
    check("Limit(I*BesselY(0,x),x->Infinity)", //
        "0");
    check("Limit(2+Cos(x)*BesselJ(1/2,3*x),x->Infinity)", //
        "2");
    check("Limit(AiryBi(-2*x),x->Infinity)", //
        "0");
    check("Limit(HankelH2(1,x),x->Infinity)", //
        "0");
  }

  @Test
  public void testHankelFunctionsAtZero() {
    check("Limit(x^2*HankelH1(2,x),x->0)", //
        "(-I*4)/Pi");
    check("Limit(HankelH2(0,x)/Log(x),x->0)", //
        "(-I*2)/Pi");
  }
}
