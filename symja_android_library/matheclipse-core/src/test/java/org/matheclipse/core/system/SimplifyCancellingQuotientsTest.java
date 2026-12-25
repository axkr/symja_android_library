package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Sums of quotients whose numerators cancel each other. */
public class SimplifyCancellingQuotientsTest extends ExprEvaluatorTestCase {

  @Test
  public void testExponentialDenominator() {
    check("Simplify((1/(1+x^2)-E^(-x))/(1+(E^(-x)+ArcTan(x))^2)" //
        + "+(E^(-x)-1/(1+x^2))/(1+(E^(-x)+ArcTan(x))^2))", //
        "0");
    check("With({f=ArcTan(Exp(-x)+ArcTan(x)),g=Sqrt(2+x)},Simplify(D(f+g,x)-(D(f,x)+D(g,x))))", //
        "0");
  }

  @Test
  public void testSecondDerivative() {
    check("With({f=Sqrt(3+(x/(1+(x-1)^2))^2)},Simplify(D(-f,{x,2})+D(f,{x,2})))", //
        "0");
  }

  @Test
  public void testNoCancellation() {
    check("Simplify((a-b)/(1+(a+c)^2)+(b+a)/(1+(a+c)^2))", //
        "(2*a)/(1+(a+c)^2)");
  }
}
