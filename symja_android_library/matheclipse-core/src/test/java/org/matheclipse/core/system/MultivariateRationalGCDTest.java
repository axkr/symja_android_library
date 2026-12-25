package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The greatest common divisor of polynomials in several variables with rational coefficients is
 * taken over the integers. The remainder sequences over the rational numbers swelled until the time
 * limit, and left factors which don't divide the arguments.
 */
public class MultivariateRationalGCDTest extends ExprEvaluatorTestCase {

  private static final String P = "(8+5*x-x^2-3*x*y-y^2-3*z-5*z^2)";

  private static final String Q = "(3*x^3+4*x^2*y-8*y^3+7*z-8*x^2*z+6*x*y*z+8*x*z^2-2*z^3)";

  private static final String R = "(1-3*x*y^2+4*x^2*y+5*z^3-x*y*z)";

  @Test
  public void testCoprimePolynomials() {
    check("TimeConstrained(PolynomialGCD(Expand((2-2*x)*(4*x-9*x*y+8*x^2*y)*" + P + "+(5*x^2+y^2)*"
        + Q + "),Expand(" + P + "*" + Q + ")),10)", //
        "1");
  }

  @Test
  public void testContent() {
    // the coefficients of the arguments have no common divisor
    check("PolynomialGCD(Expand((x-3*x^2*y^2)*(1-5*y)),Expand((x-3*x^2*y^2)*(y^2-3*x)))", //
        "-x+3*x^2*y^2");
    check("PolynomialGCD(Expand((x*y+y^2)*(2*x+4*x^2)),Expand((x*y+y^2)*(17/5*y+x^2)))", //
        "1/5*x*y+y^2/5");
    check("PolynomialGCD(6/5*x*y+6/5*x,4/3*x*y+4/3*x)", //
        "2/15*x+2/15*x*y");
    check("PolynomialGCD(-6*x*y-6*x,-4*x*y-4*x)", //
        "2*x+2*x*y");
    check("PolynomialGCD(6*x*y+6*x,0)", //
        "6*x+6*x*y");
  }

  /** The powers are not expanded, so the polynomials are converted over the complex numbers. */
  @Test
  public void testCancelPowers() {
    check("TimeConstrained(Together(Cancel(" + R + "^2*(x+1)^3/(" + P + "^2*" + Q + "^3))-" + R
        + "^2*(x+1)^3/(" + P + "^2*" + Q + "^3)),10)", //
        "0");
    check("Cancel((x+y)^3*(x-2*z)/((x+y)^2*(x+z)^2))", //
        "((x+y)*(x-2*z))/(x+z)^2");
  }
}
