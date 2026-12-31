package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Exact and arbitrary precision values of the inverse regularized beta and gamma functions. */
public class RegularizedInverseTest extends ExprEvaluatorTestCase {

  @Test
  public void testExactInverseBeta() {
    check("InverseBetaRegularized(1/6,1/2,1/2)", //
        "(1-Sqrt(3))^2/8");
    check("InverseBetaRegularized(1/2,4,4)", //
        "1/2");
    check("InverseBetaRegularized(2/7,2,1)", //
        "Sqrt(2/7)");
    check("InverseBetaRegularized(1/5,2,3)", //
        "Root(-1+30*#1^2-40*#1^3+15*#1^4&,2,0)");
    check("InverseBetaRegularized(1/5,1/2,2)", //
        "(1-2*Root(2-15*#1^2+10*#1^3&,2,0))^2");
    check("InverseBetaRegularized(1/2,1/2,3,3)", //
        "1");
    check("N(InverseBetaRegularized(1/5,2,3))-InverseBetaRegularized(0.2,2,3)//Chop", //
        "0");
    check("InverseGammaRegularized(1,Exp(-3))", //
        "3");
  }

  @Test
  public void testInverseNextToEndOfInterval() {
    check("N(InverseBetaRegularized(3/5,1/1000,4),20)", //
        "2.2664139096021388774*10^-223");
    check("N(InverseBetaRegularized(10^-18,1/2,2*10^6),20)", //
        "3.9269913078611243511*10^-43");
    check("N(InverseGammaRegularized(200000,2/5),20)", //
        "200112.98822144061597");
    check("N(InverseGammaRegularized(1/100,10^-25),20)", //
        "49.090826121577534645");
    check("N(GammaRegularized(3/2,InverseGammaRegularized(3/2,1/10^4))*10^4,30)", //
        "1");
    check("N(BetaRegularized(10^-36,1/2,10^6),20)", //
        "0.0000000000000011283790260481255024");
    // the finite sum is added up to the order 1000
    check("BetaRegularized(1/2,3,1200)", //
        "BetaRegularized(1/2,3,1200)");
    check("GammaRegularized(60.0,0.002)", //
        "1.0");
  }

  /** Rational values of a long finite sum. */
  @Test
  public void testRationalBetaRegularized() {
    check("Head(BetaRegularized(1/3,2,300))", //
        "Rational");
  }

  /** Next to 1 the polynomial has four roots close together. */
  @Test
  public void testDigitsNextToOne() {
    check("N(InverseBetaRegularized(1-10^(-36),2,4),40)-N(InverseBetaRegularized(1-10^(-36),2,4),70)<10^(-39)", //
        "True");
  }
}
