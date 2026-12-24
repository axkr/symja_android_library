package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Numeric values of special functions whose terms cancel more digits than the working precision
 * has, and the values at the end points <code>1</code> and <code>-1</code> of the Legendre
 * functions. The numbers are calculated with 60 digits.
 */
public class CancelledSpecialFunctionsTest extends ExprEvaluatorTestCase {

  private void checkValue(String input, String expected) {
    check("Abs(" + input + "-(" + expected + "))<=10^(-12)*Abs(" + expected + ")", "True");
  }

  @Test
  public void testLegendreP() {
    checkValue("LegendreP(47.3-19.6*I,3.21,-0.35)", //
        "2.17780675198808*10^20+I*4.23873318728032*10^20");
    checkValue("LegendreP(21.5+30.2*I,1.83,-0.24)", //
        "-3.0204286179818*10^25-I*3.6392388444634*10^24");
    checkValue("LegendreP(1.7,1,2,0.35)", //
        "-1.15722813561091");
    checkValue("LegendreP(1.4+0.8*I,0.0,0.65)", //
        "0.469890584678685-I*0.442615108143919");
    checkValue("LegendreP(2.6,1.3,3,1.9)", //
        "27.3094486327828");
    checkValue("LegendreP(2.6,1.3,3,0.4+0.7*I)", //
        "-6.31973725355003-I*0.651767824666092");
  }

  @Test
  public void testLegendreQ() {
    checkValue("LegendreQ(2.6,1.3,3,1.9)", //
        "-0.0367852710542218-I*0.0506305820186625");
    checkValue("LegendreQ(2.6,1.3,3,0.4-0.7*I)", //
        "-0.282034720193442+I*0.268169018881477");
    checkValue("LegendreQ(3,2,3,2.5)", //
        "0.0368355128177367");
    checkValue("LegendreQ(2.6,1.3,2,0.4)", //
        "3.18210585564616");
    checkValue("LegendreQ(0.5,1-2.0^(-48))", //
        "16.3684002848385");
  }

  @Test
  public void testHankel() {
    checkValue("HankelH1(-48.0-17.5*I,131.6)", //
        "1.19878303066657*10^-16+I*2.66832990156405*10^-17");
    checkValue("HankelH2(3.4+24.6*I,712.3)", //
        "-2.51277089964559*10^-19-I*4.95353527925898*10^-19");
    checkValue("HankelH1(44.5-6.3*I,-380.7)", //
        "-9.87831619602647*10^-7-I*2.21044733967351*10^-8");
  }

  @Test
  public void testHypergeometric2F1() {
    checkValue("Hypergeometric2F1(-9.7,121.4-58.3*I,1+0.37*I,0.6+0.7*I)", //
        "-3.67754674988156*10^20+I*2.45644380932974*10^20");
    checkValue("Hypergeometric2F1Regularized(-9.7,121.4-58.3*I,1+0.37*I,0.6+0.7*I)", //
        "-4.5484329622744*10^20+I*1.89259816455374*10^20");
  }

  @Test
  public void testIncompleteGamma() {
    checkValue("Gamma(-16.0,-61.0)", //
        "-0.000193793435919558-I*1.50151708754272*10^-13");
    checkValue("Gamma(-3.0,41.27)", //
        "3.75637482776858*10^-25");
  }

  @Test
  public void testLegendrePEndPoints() {
    check("{LegendreP(5/3,2,1), LegendreP(5/3,-3/4,1), LegendreP(5/3,3/4,1)}", //
        "{0,0,ComplexInfinity}");
    check("{LegendreP(5/3,-1), LegendreP(5/2,-1), LegendreP(-9/4,-1)}", //
        "{Infinity,-Infinity,Infinity}");
    check("{LegendreP(5/3,2,-1), LegendreP(4,3/4,-1), LegendreP(5/3,-2/3,-1.0)}", //
        "{ComplexInfinity,0,0.0}");
    // the logarithm at -1 has the factor Sin(n*Pi)
    check("{LegendreP(-1/2,-1), LegendreP(-0.5,-1.0), LegendreP(3*I,-1)}", //
        "{Infinity,Infinity,-I*Infinity}");
    check("{LegendreP(n,2,1), LegendreP(n,1/3,1), LegendreP(Sqrt(3),E,1)}", //
        "{LegendreP(n,2,1),LegendreP(n,1/3,1),LegendreP(Sqrt(3),E,1)}");
    // next to the end point, which 1.0-2.0^(-50) isn't
    check("LegendreP(7/2,1,1.0-2.0^(-50))<0", //
        "True");
  }

  @Test
  public void testLegendreQEndPoints() {
    check("{LegendreQ(3,2,1), LegendreQ(7/2,2,-1), LegendreQ(4,3/2,1), LegendreQ(4,2/3,1.0)}", //
        "{ComplexInfinity,0,0,ComplexInfinity}");
    check("{LegendreQ(3,-4,0.6), LegendreQ(3,-4,y), LegendreQ(-4,2,y)}", //
        "{ComplexInfinity,ComplexInfinity,ComplexInfinity}");
    // Gamma(1+n+m) has a pole
    check("{LegendreQ(-5/2,1/2,1/3), LegendreQ(-2.5,0.5,0.3), LegendreQ(1/2,-5/2,y)}", //
        "{ComplexInfinity,ComplexInfinity,ComplexInfinity}");
  }

  @Test
  public void testIncompleteGammaFromZero() {
    check("{Gamma(0,0,3), Gamma(0,0,0.7*I), Gamma(0,0.0,2.5), Gamma(0,Pi,0)}", //
        "{Infinity,Infinity,Infinity,-Infinity}");
    check("{Gamma(0,0,y), Gamma(0,0,0)}", //
        "{ComplexInfinity,0}");
  }

  @Test
  public void testRealOrderWithZeroImaginaryPart() {
    check("Map(Head, {BesselJ(3.0+0.0*I,2.0), BesselY(1.5+0.0*I,2.0), BesselI(3.0+0.0*I,2.0),"
        + "BesselK(1.5+0.0*I,2.0), BesselJ(1.5+I,2.0)})", //
        "{Real,Real,Real,Real,Complex}");
  }

  @Test
  public void testExpIntegralEPole() {
    check("{ExpIntegralE(1,0), ExpIntegralE(1,0.0), ExpIntegralE(3,0.0)}", //
        "{ComplexInfinity,ComplexInfinity,0.5}");
    check("{ExpIntegralE(1-2*I,0), ExpIntegralE(-2*I,0), ExpIntegralE(3+I,0)}", //
        "{Indeterminate,ComplexInfinity,2/5-I*1/5}");
  }
}
