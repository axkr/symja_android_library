package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Arbitrary precision <code>PolyLog(n, z)</code> of an integer order for <code>|z| &gt;= 4/3</code>,
 * which goes through the inversion formula and the power series of <code>1/z</code>. On the cut
 * <code>z &gt; 1</code> the value is the one below the cut, with its imaginary part in closed
 * form.
 */
public class PolyLogInversionTest extends ExprEvaluatorTestCase {

  @Test
  public void testOrderTwoOnTheCut() {
    check("Abs(N(PolyLog(2,5),120)-N(Pi^2/3-Log(5)^2/2-PolyLog(2,1/5)-I*Pi*Log(5),120))<10^-115", //
        "True");
    check("N(PolyLog(2,3),20)", //
        "2.3201804233130983964+I*(-3.4513922952232026614)");
    check("Precision(N(PolyLog(2,3),20))", //
        "20");
  }

  @Test
  public void testImaginaryPartBelowTheCut() {
    // Im(PolyLog(n,x)) == -Pi*Log(x)^(n-1)/(n-1)! for x > 1
    check("Abs(Im(N(PolyLog(5,6),50))+N(Pi*Log(6)^4/24,50))<10^-45", //
        "True");
    check("Abs(Im(N(PolyLog(8,9/5),40))+N(Pi*Log(9/5)^7/5040,40))<10^-38", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testImaginaryPartJustAboveTheBranchPoint() {
    // Im(PolyLog(s,x)) == -Pi*Log(x)^(s-1)/Gamma(s) for x > 1, far below the real part near x == 1
    check("InputForm(N(PolyLog(4,1+10^-20),80))", //
        "1.0823232337111381915280242655727638456287704773920258391981872712755821652241933`80.1505"
            + "+I*(-5.2359877559829887307`19.8352*^-61)");
    check("InputForm(Im(N(PolyLog(5/2,1+10^-20),60)))", //
        "-2.36327180120735470304649877261`30.3964*^-30");
    // machine numbers
    check("Abs(Im(PolyLog(4,1.00000001))/(-Pi*Log(1.00000001)^3/6)-1)<10^-6", //
        "True");
    check("Head(PolyLog(-3,4.0))", //
        "Real");
  }

  @Test
  public void testOrderZeroAndOneKeepThePrecisionOfTheArgument() {
    // the input has no literal of that precision, the engine works with machine numbers
    check("Precision(ToExpression(\"PolyLog(1,5.0`30)\"))", //
        "30");
    check("Precision(ToExpression(\"PolyLog(0,5.0`30)\"))", //
        "30");
    check("Precision(ToExpression(\"PolyLog(-1,5.0`30)\"))", //
        "30");
  }

  @Test
  public void testNegativeArgumentIsReal() {
    check("Head(N(PolyLog(4,-7),40))", //
        "Real");
    check("Abs(N(PolyLog(2,-6),40)-N(-Pi^2/6-Log(6)^2/2-PolyLog(2,-1/6),40))<10^-37", //
        "True");
  }

  @Test
  public void testComplexArgument() {
    // PolyLog(3,z)-PolyLog(3,1/z) == -Log(-z)^3/6-Pi^2*Log(-z)/6
    check("Abs(N(PolyLog(3,2-3*I)-PolyLog(3,1/(2-3*I))+Log(-2+3*I)^3/6+Pi^2*Log(-2+3*I)/6,50))" //
        + "<10^-45", //
        "True");
    check("Abs(N(PolyLog(3,-1+5/4*I),30)-PolyLog(3,-1.0+1.25*I))<10^-14", //
        "True");
  }

  @Test
  public void testLargeArgumentAndOrder() {
    // PolyLog(n,z) ~ -Log(-z)^n/n! for a large z
    check("Abs(N(PolyLog(3,-10^50),30)+N(Log(10^50)^3/6+Pi^2*Log(10^50)/6,30))<10^-20", //
        "True");
    check("Abs(N(PolyLog(30,3/2),40)-PolyLog(30,1.5))<10^-14", //
        "True");
  }
}
