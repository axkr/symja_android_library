package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals of rational functions of <code>x</code> and the square root of a quadratic by partial
 * fractions over the root.
 */
public class QuadraticRadicalIntegrationTest extends ExprEvaluatorTestCase {

  /** The derivative of the antiderivative at two points, and whether the integral is solved. */
  private void checkIntegral(String integrand) {
    check("f=" + integrand + "; r=Integrate(f, x); {FreeQ(r, Integrate), "
        + "Chop(N((D(r,x)-f) /. {{x->6/5},{x->17/10}}, 30), 10^(-15))}", //
        "{True,{0,0}}");
  }

  private void checkDefinite(String integrand, String range) {
    check("f=" + integrand + "; r=Integrate(f, " + range + "); {FreeQ(r, Integrate), "
        + "Chop(N(r, 25)-NIntegrate(f, " + range + "), 10^(-8))}", //
        "{True,0}");
  }

  @Test
  public void testRootInDenominatorSum() {
    check("Integrate(1/(3+Sqrt(x^2+5)), x)", //
        "ArcSinh(x/Sqrt(5))+3/4*Log(5-2*x+3*Sqrt(5+x^2))-3/4*Log(5+2*x+3*Sqrt(5+x^2))");
    check("Integrate(x/(2+Sqrt(x^2+2*x)), x)", //
        "Sqrt(2*x+x^2)-Log(1+x/Sqrt(x*(2+x)))+Log(1-x/Sqrt(x*(2+x)))+(-1+1/Sqrt(5))*Log"
            + "(-\n"
            + "1+Sqrt(5)+Sqrt(5)*x+2*Sqrt(2*x+x^2))+(-1-1/Sqrt(5))*Log(-1-Sqrt(5)-Sqrt(5)*x+2"
            + "*Sqrt(\n"
            + "2*x+x^2))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRootInDenominatorSumDerivative() {
    checkIntegral("x/(2+Sqrt(x^2+2*x))");
    checkIntegral("1/((x^2+5)*(3+Sqrt(x^2+2)))");
    checkIntegral("(x-1)/(3+x*Sqrt(x^2+x+2))");
    checkIntegral("Sqrt(9-x^2)/(1+x+Sqrt(9-x^2))");
  }

  @Test
  public void testCommonFactorOfDenominatorAndRadicand() {
    check("Integrate(Sqrt(x+x^2)/(5+8*x+3*x^2), x)", //
        "1/3*Sqrt(5/2)*ArcTanh((-5-7*x)/(2*Sqrt(10)*Sqrt(x+x^2)))+1/3*(Log(1+x/Sqrt(x+x"
            + "^2))-Log(\n"
            + "1-x/Sqrt(x+x^2)))");
    checkIntegral("Sqrt(x+x^2)/(5+8*x+3*x^2)");
  }

  @Test
  public void testDenominatorOfDegreeThree() {
    check("Integrate(1/((x^3+x+5)*Sqrt(x^2+3)), x)", //
        "RootSum(5+#1+#1^3&,(Log(x+Sqrt(3+x^2)-#1-Sqrt(3+#1^2))-Log(x+Sqrt(3+x^2)-#1+Sq"
            + "rt(\n"
            + "3+#1^2)))/(Sqrt(3+#1^2)*(1+3*#1^2))&)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDenominatorOfDegreeThreeDerivative() {
    checkIntegral("1/((x^3+x+5)*Sqrt(x^2+3))");
    checkIntegral("(x+2)/((x^3+2*x+7)*Sqrt(9-x^2))");
    checkIntegral("1/((x^4+x+3)*Sqrt(2*x^2+x+1))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDenominatorOfDegreeThreeInSum() {
    // the partial fractions of the cubic have a rational content
    checkIntegral("1/((x^3+3*x+5)*(2+Sqrt(8-x^2)))");
    checkIntegral("(x+3)/((x^3+x+3)*(2+Sqrt(x^2+6)))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRepeatedFactorOfDegreeFour() {
    checkIntegral("1/(x^2+x+4+Sqrt(x^2+7))^2");
    checkDefinite("1/(x^2+x+4+Sqrt(x^2+7))^2", "{x,-1,2}");
  }

  @Test
  public void testPowerOfDenominator() {
    // 2+x-Sqrt(9-x^2) vanishes at x==(-2+Sqrt(14))/2, where the integrand and the result don't
    check("r=Integrate(1/(2+x+Sqrt(9-x^2))^2, x); {FreeQ(r, Integrate), "
        + "NumberQ(N(r /. x->(-2+Sqrt(14))/2))}", //
        "{True,True}");
    checkIntegral("1/(2+x+Sqrt(9-x^2))^2");
    checkDefinite("1/(2+x+Sqrt(9-x^2))^2", "{x,0,2}");
    checkDefinite("1/(2+Sqrt(x^2+3*x))^3", "{x,0,3}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPowerOfDenominatorDefinite() {
    checkDefinite("x/(2+Sqrt(x^2+3*x))^2", "{x,0,3}");
    checkDefinite("1/(2+3*x+Sqrt(x^2+2))^2", "{x,0,4}");
    checkDefinite("1/((3+x)*(2+Sqrt(x^2+3*x))^2)", "{x,0,3}");
  }

  @Test
  public void testPowerOfLinearDenominator() {
    // a polynomial minus a polynomial times the root would leave no digit at x==2000
    check("Abs(N(Integrate(1/(x+Sqrt(3+x^2))^5, {x,0,2000}))-5/216)<10^(-6)", //
        "True");
    checkDefinite("1/(2+x+Sqrt(x^2+5))^2", "{x,0,4}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteFromZeroOfRadicand() {
    checkDefinite("1/(2+Sqrt(x^2-9))", "{x,3,7}");
    checkDefinite("1/(4+Sqrt(x^2-9))", "{x,-3,3}");
    checkDefinite("1/(3+Sqrt(x^2-2))", "{x,-2,2}");
    checkDefinite("1/(8+2*x+Sqrt(x^2-9))", "{x,0,4}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNestedRoot() {
    checkIntegral("1/(2+Sqrt(x+Sqrt(x)))");
    checkIntegral("Sqrt(x+3*Sqrt(x))/(1+Sqrt(x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteOverRemovableSingularity() {
    // 2-Sqrt(x+x^2) is zero in the interval, the denominator isn't
    checkDefinite("x/(2+Sqrt(x+x^2))", "{x,0,3}");
    checkDefinite("1/(3+Sqrt(x^2+5))", "{x,-4,4}");
    checkDefinite("1/(2+Sqrt(x+Sqrt(x)))", "{x,0,4}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteLogarithmsAtRoots() {
    checkDefinite("1/((x^3+x+5)*Sqrt(x^2+3))", "{x,-1,2}");
    checkDefinite("1/((x^4+x+3)*Sqrt(2*x^2+1))", "{x,-2,2}");
    checkDefinite("1/((x^3-x+4)*Sqrt(9-x^2))", "{x,-1,2}");
  }

  @Test
  public void testDivergent() {
    check("Integrate(1/(Sqrt(x^2+5)-3), {x,0,3})", //
        "Integrate(1/(-3+Sqrt(5+x^2)),{x,0,3})");
  }

  @Test
  public void testMethodOption() {
    check("Integrate(1/(1+Sqrt(x^2+3)), x, Method->\"QuadraticRadicals\")", //
        "ArcSinh(x/Sqrt(3))-ArcTan(x/Sqrt(2))/Sqrt(2)+ArcTan(x/(Sqrt(2)*Sqrt(3+x^2)))/S"
            + "qrt(\n"
            + "2)");
    check("Integrate(1/(1+Sqrt(x^3+3)), x, Method->\"QuadraticRadicals\")", //
        "Integrate(1/(1+Sqrt(3+x^3)),x,Method->QuadraticRadicals)");
    check("Integrate(1/(Sqrt(x^2+1)+Sqrt(x^2+3)), x, Method->\"QuadraticRadicals\")", //
        "Integrate(1/(Sqrt(1+x^2)+Sqrt(3+x^2)),x,Method->QuadraticRadicals)");
  }
}
