package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Indefinite integrals of a polynomial of large degree times an odd power of the square root of a
 * quadratic: <code>Q(x)*Sqrt(R)</code> plus a multiple of the integral of <code>1/Sqrt(R)</code>.
 */
public class QuadraticRadicalPolynomialTest extends ExprEvaluatorTestCase {

  @Test
  public void testEvenPolynomialOverRoot() {
    check("Integrate(x^14/Sqrt(x^2+9), x)", //
        "1/71680*x*Sqrt(9+x^2)*(7979586615-591080490*x^2+52540488*x^4-5003856*x^6+494208*x^\n"
            + "8-49920*x^10+5120*x^12)-2051893701/2048*ArcSinh(x/3)");
  }

  @Test
  public void testLargeOddPowers() {
    // the derivative of the antiderivative at a real and a complex point
    check("f=(2*x^2+5)^(61/2); r=Integrate(f, x); "
        + "{FreeQ(r, Integrate), Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,{0,0}}");
    check("f=(7-x^2)^(27/2); r=Integrate(f, x); "
        + "{FreeQ(r, Integrate), Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,{0,0}}");
    check("f=(x^2-4*x+11)^(33/2); r=Integrate(f, x); "
        + "{FreeQ(r, Integrate), Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,{0,0}}");
  }

  @Test
  public void testPolynomialTimesRoot() {
    check("f=(x^17-5*x^4+3)*Sqrt(3*x^2+x+2); r=Integrate(f, x); "
        + "{FreeQ(r, Integrate), Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,{0,0}}");
    check("f=(x^26+x-1)/Sqrt(x^2+3*x+5); r=Integrate(f, x); "
        + "{FreeQ(r, Integrate), Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,{0,0}}");
  }

  @Test
  public void testOddPolynomialOverEvenRoot() {
    // an odd P1 over an even R: Q is even and no integral of 1/Sqrt(R) is left
    check("f=x^15/Sqrt(x^2+4); r=Integrate(f, x); "
        + "{FreeQ(r, ArcSinh), FreeQ(r, Integrate), "
        + "Chop(N((D(r,x)-f) /. {{x->1/3},{x->2/5+I/7}}, 40), 10^(-20))}", //
        "{True,True,{0,0}}");
  }

  @Test
  public void testMethodOption() {
    check("Integrate(x^14/Sqrt(x^2+9), x, Method->\"QuadraticRadicalPolynomial\")", //
        "1/71680*x*Sqrt(9+x^2)*(7979586615-591080490*x^2+52540488*x^4-5003856*x^6+494208*x^\n"
            + "8-49920*x^10+5120*x^12)-2051893701/2048*ArcSinh(x/3)");
    // a degree below the smallest one the stage answers
    check("Integrate(x^11/Sqrt(x^2+1), x, Method->\"QuadraticRadicalPolynomial\")", //
        "Integrate(x^11/Sqrt(1+x^2),x,Method->QuadraticRadicalPolynomial)");
    // a symbolic coefficient of the quadratic
    check("Integrate(x^20/Sqrt(x^2+a), x, Method->\"QuadraticRadicalPolynomial\")", //
        "Integrate(x^20/Sqrt(a+x^2),x,Method->QuadraticRadicalPolynomial)");
    // a degree above the limit of the polynomial degree of the test engine
    check("Integrate(x^151/Sqrt(x^2+1), x, Method->\"QuadraticRadicalPolynomial\")", //
        "Integrate(x^151/Sqrt(1+x^2),x,Method->QuadraticRadicalPolynomial)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteValue() {
    // the antiderivative is continuous: its difference equals the numerical integral
    check("f=(x^2+2)^(41/2); r=Integrate(f, x); "
        + "Chop(N((r /. x->1/2)-(r /. x->-1/3), 30)-NIntegrate(f, {x,-1/3,1/2}, "
        + "WorkingPrecision->30), 10^(-15))", //
        "0");
  }
}
