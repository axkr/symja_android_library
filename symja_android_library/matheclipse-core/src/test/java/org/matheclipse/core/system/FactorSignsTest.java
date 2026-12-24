package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The factorization of a factorization is the same expression, with the same signs. */
public class FactorSignsTest extends ExprEvaluatorTestCase {

  @Test
  public void testEvenPowers() {
    check("Factor((6*x-6*y)^2)", //
        "36*(x-y)^2");
    check("Factor((3*x-7*x^2)*(6*x-6*y)^2/6)", //
        "-6*x*(-3+7*x)*(x-y)^2");
    check("Factor(-6*x*(-3+7*x)*(-x+y)^2)", //
        "-6*x*(-3+7*x)*(x-y)^2");
    check("Factor((1-x)^2*(1-y)^3)", //
        "-(1-x)^2*(-1+y)^3");
  }

  @Test
  public void testFactorOfFactor() {
    check("With({q=Factor((3*x-7*x^2)*(6*x-6*y)^2/6)},Factor(q)===q)", //
        "True");
    check("With({q=Factor((6*x-6*y)^2*(1-y))},Factor(q)===q)", //
        "True");
    check("With({q=Factor((3*x^2*y+4*x*y^2+7*x*y-4*y)*(-7*x-3*z))},Factor(q)===q)", //
        "True");
    check("With({q=Factor((5+4*x-8*y)*(-6*x)^3)},Factor(q)===q)", //
        "True");
  }

  /** The greatest common divisor of these polynomials was lost in the modular algorithm. */
  @Test
  public void testLCMOfEqualPolynomials() {
    check("PolynomialLCM(-y+8*z-6*y*z+y^2,-y+8*z-6*y*z+y^2)", //
        "y-y^2-8*z+6*y*z");
    check("PolynomialLCM((y-y^2-8*z+6*y*z)*(x+1),y-y^2-8*z+6*y*z)", //
        "(1+x)*(y-y^2-8*z+6*y*z)");
  }

  /** A numeric factor of the denominator doesn't hide the only other factor. */
  @Test
  public void testApartWithNumericFactor() {
    check("Apart(x^2/(3*q-3*x)^3,x)", //
        "q^2/(27*(q-x)^3)-2/27*q/(q-x)^2+1/(27*(q-x))");
    check("Apart(x/(-2*(q-x)^3),x)", //
        "-q/(2*(q-x)^3)+1/(2*(q-x)^2)");
    check("Apart(x/(x-q)^2,x)", //
        "q/(-q+x)^2+1/(-q+x)");
  }
}
