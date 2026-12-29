package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The options of <code>Integrate</code>, also for iterated integrals. */
public class IntegrateOptionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testGenerateConditions() {
    check("Integrate(x^n, {x,0,2})", //
        "ConditionalExpression(2^(1+n)/(1+n),Re(n)>-1)");
    check("Integrate(x^n, {x,0,2}, GenerateConditions->False)", //
        "2^(1+n)/(1+n)");
    check("Integrate(x^n, {x,0,2}, GenerateConditions->True)", //
        "ConditionalExpression(2^(1+n)/(1+n),Re(n)>-1)");
    check("Integrate(x^n, x, GenerateConditions->False)", //
        "x^(1+n)/(1+n)");
    check("Options(Integrate, GenerateConditions)", //
        "{GenerateConditions->Automatic}");
  }

  @Test
  public void testSeveralOptions() {
    check("Integrate(x^2, x, Assumptions->a>0, GenerateConditions->True, PrincipalValue->False)", //
        "x^3/3");
    check("Integrate(E^(-a*x), {x,0,Infinity}, Assumptions->a>0, GenerateConditions->False)", //
        "1/a");
  }

  @Test
  public void testIteratedIntegral() {
    check("Integrate(x*y, {x,0,2}, {y,0,3}, GenerateConditions->False)", //
        "9");
    check("Integrate(x^m*y^n, {x,0,1}, {y,0,2}, GenerateConditions->False)", //
        "2^(1+n)/((1+m)*(1+n))");
    check("Integrate(x*y, x, y, Assumptions->x>0)", //
        "1/4*x^2*y^2");
    check("Integrate(x*y, {x,0,2}, {y,0,x})", //
        "2");
  }

  @Test
  public void testConditions() {
    // the conditions of the inner integral hold for the outer one
    check("Integrate(x^m*y^n, {x,0,3}, {y,0,1})", //
        "ConditionalExpression(3^(1+m)/((1+m)*(1+n)),Re(n)>-1&&Re(m)>-1)");
    check("Integrate(ConditionalExpression(x^2*c, c>0), {x,0,3})", //
        "ConditionalExpression(9*c,c>0)");
    // a pole at x==a between the limits
    check("Integrate(1/(x-a), {x,1,3})", //
        "ConditionalExpression(Log(-3+a)-Log(-1+a),a\u2209Reals||a<1||a>3)");
    // a value which is not real puts no pole between the limits
    check("Integrate(1/(x-a), {x,1,3}) /. a->I", //
        "Log(-3+I)-Log(-1+I)");
    check("Integrate(1/(x-a), {x,1,3}) /. a->2", //
        "Undefined");
    // a==I gives the real pole -1
    check("Integrate(1/(x-a^2), {x,-2,0}) /. a->I", //
        "Undefined");
    check("Integrate(1/(x-a), {x,1,3}, GenerateConditions->False)", //
        "Log(-3+a)-Log(-1+a)");
  }

  @Test
  public void testUnknownOption() {
    // no invalid integration variable
    check("Integrate(x, x, Foo->1)", //
        "Integrate(x,x,foo->1)");
  }
}
