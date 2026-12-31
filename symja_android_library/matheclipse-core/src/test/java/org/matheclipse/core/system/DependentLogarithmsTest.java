package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals with logarithms which are multiples of each other between the branch cuts only:
 * <code>Log(x^4)==4*Log(x)</code> holds for positive <code>x</code>, not for negative ones.
 */
public class DependentLogarithmsTest extends ExprEvaluatorTestCase {

  /** The derivative of the integral is the integrand on both sides of the cut and off the axis. */
  private void checkDerivative(String integrand) {
    check("ClearAll(f,g,x); f=" + integrand + "; g=Integrate(f,x); " //
        + "{FreeQ(g,Integrate),Max(Abs(N(D(g,x)-f/.{{x->1.7},{x->-1.7},{x->-0.6+0.9*I},"
        + "{x->-1.1-0.4*I}})))<10^-8}", //
        "{True,True}");
  }

  @Test
  public void testProducts() {
    checkDerivative("Log(x)*Log(x^4)");
    checkDerivative("x*Log(x)*Log(x^5)");
    checkDerivative("Log(x^4)-4*Log(x)");
    checkDerivative("Log(3*x)*Log(x^2)");
  }

  @Test
  public void testLogarithmOfExponential() {
    checkDerivative("x^2*Log(E^(3*x))");
    checkDerivative("Log(E^(2*x))*Cos(x)");
    checkDerivative("Log(E^x)*Log(E^(4*x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRootsAndQuotients() {
    checkDerivative("Sqrt(Log(x))*Log(x^5)");
    checkDerivative("Log(x)*Sqrt(Log(x^4))");
    checkDerivative("Log(x)/Log(x^4)");
    checkDerivative("1/(Log(x)+Log(x^4))");
    checkDerivative("Log(x)/(x*Log(x^4)^2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testCompoundLogarithmUnderRoot() {
    check("Integrate(Sqrt(Log(x*E^(2*x)))/x+(2+1/x)*Log(x)/(2*Sqrt(Log(x*E^(2*x)))),x)", //
        "Log(x)*Sqrt(Log(E^(2*x)*x))");
  }

  @Test
  public void testRangeOfVariable() {
    // the relation holds for the whole range of the variable
    check("Integrate(1/(Log(x)+Log(x^4)),x,Assumptions->x>0)", //
        "LogIntegral(x)/5");
    check("Integrate(1/(x*Log(x)*Log(x^4)),x,Assumptions->x>0)", //
        "-1/(4*Log(x))");
    check("Integrate(1/(x*Log(x)*Log(x^4)),{x,E,E^2})", //
        "1/8");
    // no antiderivative of this form holds for negative x too
    check("Integrate(1/(x*Log(x)*Log(x^4)),x)", //
        "Integrate(1/(x*Log(x)*Log(x^4)),x)");
    // a negative range
    check("Abs(N(Integrate(Log(x)*Log(x^4),{x,-3,-2}))"
        + "-NIntegrate(Log(x)*Log(x^4),{x,-3,-2}))<10^-8", //
        "True");
  }

  /** The value agrees with the numerical integration, split at the zero of the logarithm's argument. */
  private void checkValue(String integrand, String from, String zero, String to) {
    check("Abs(N(Integrate(" + integrand + ",{x," + from + "," + to + "}))-NIntegrate(" + integrand
        + ",{x," + from + "," + zero + "," + to + "}))<10^-6", //
        "True");
  }

  @Test
  public void testRelationOnPartOfTheRange() {
    // the relation fails for a small part of the range only
    checkValue("Log(x)*Log(x^4)", "-1/20", "0", "4");
    checkValue("E^(-x/30)*(Log(60-x)+Log((60-x)^2))", "2", "60", "Infinity");
  }

  @Test
  public void testDescendingLimits() {
    check("Integrate(1/(x*Log(x)*Log(x^4)),{x,5,2})", //
        "-1/(4*Log(2))+1/(4*Log(5))");
  }

  @Test
  public void testLimitWithParameter() {
    check("Integrate(1/(x*Log(x)*Log(x^4)),{x,3,b},Assumptions->b>3)", //
        "1/(4*Log(3))-1/(4*Log(b))");
    // the sign of the limit isn't known
    check("Simplify(Integrate(1/(x*Log(x)*Log(x^4)),{x,3,b}),b>3)", //
        "1/4*(1/Log(3)-1/Log(b))");
    check("FreeQ(Integrate(y/(x*Log(x)*Log(x^4)),{y,1,2},{x,3,4+y}),Integrate)", //
        "True");
  }

  @Test
  public void testNegativeRange() {
    // Log(-u) is Log(u)+I*Pi for u>0
    check("r=Integrate(1/(x*Log(x)*Log(x^6)),{x,-4,-2});FreeQ(r,Integrate)", //
        "True");
    check("Abs(N(r)-NIntegrate(1/(x*Log(x)*Log(x^6)),{x,-4,-2}))<10^-8", //
        "True");
    check("r=Integrate(1/(x*Log(3*x)*Log(x^2)),{x,-1/3,-1/2});FreeQ(r,Integrate)", //
        "True");
    check("Abs(N(r)-NIntegrate(1/(x*Log(3*x)*Log(x^2)),{x,-1/3,-1/2}))<10^-8", //
        "True");
    // a pole at -1
    check("Head(Integrate(1/(x*Log(x)*Log(x^6)),{x,-4,-1/2}))", //
        "Integrate");
  }

  @Test
  public void testImpliedConditionIsDropped() {
    check("Integrate(1/(x*Log(x)*Log(x^6)),{x,4,b})", //
        "ConditionalExpression(1/6*(1/Log(4)-1/Log(b)),1<b)");
  }
}
