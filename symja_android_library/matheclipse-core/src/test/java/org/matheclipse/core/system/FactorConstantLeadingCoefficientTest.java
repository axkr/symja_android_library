package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Factor of multivariate polynomials with a constant leading coefficient other than 1, whose
 * univariate images can have a content, like <code>4*x^2-4*x*y+y^2+2*x-y</code>. Hensel lifting
 * gives this leading coefficient to every factor. Before, the search for evaluation points factored
 * several hundred univariate images four times before the factorization by Kronecker's
 * substitution took over, about 200 ms for each polynomial, and the lifting of an image with a
 * content gave wrong factors. <code>Together</code> factors numerator and denominator and was slow
 * alike.
 */
public class FactorConstantLeadingCoefficientTest extends ExprEvaluatorTestCase {

  @Test
  public void testBivariate() {
    check("Factor(Expand((2*x-y)*(1+2*x-y)))", //
        "(2*x-y)*(1+2*x-y)");
    check("Factor(Expand((2*x-3*y)*(1+2*x-3*y)))", //
        "(2*x-3*y)*(1+2*x-3*y)");
    check("Factor(Expand((4*x^2-y)*(1+2*x-y^3)))", //
        "(4*x^2-y)*(1+2*x-y^3)");
    check("Factor(Expand((2*k-n)*(-1-2*k+n)*(-2+2*k-n)*(1-2*k+n)))", //
        "(2*k-n)*(-2+2*k-n)*(-1+2*k-n)*(1+2*k-n)");
    check("Factor(Expand((1+k)*(k-n)*(2*k-n)*(-1-2*k+n)))", //
        "(1+k)*(-2*k+n)*(-1-2*k+n)*(-k+n)");
  }

  @Test
  public void testMoreFactors() {
    check("Factor(Expand((6*x-y)*(10*x+y)*(15*x+2*y+1)))", //
        "(6*x-y)*(10*x+y)*(1+15*x+2*y)");
    check("Factor(Expand((2*x-y)*(2*x+1-y)*(2*x+3-5*y)*(2*x+7*y+2)))", //
        "(3+2*x-5*y)*(2*x-y)*(1+2*x-y)*(2+2*x+7*y)");
    check("Factor(Expand((4*x+y)*(x+4*y+2)*(2*x-y+3)))", //
        "(3+2*x-y)*(4*x+y)*(2+x+4*y)");
    check("Factor(Expand((3*x^2+y)*(3*x^2-y+1)))", //
        "(1+3*x^2-y)*(3*x^2+y)");
    // irreducible
    check("Factor(2*x^2+3*y^2+1)", //
        "1+2*x^2+3*y^2");
  }

  @Test
  public void testTrivariate() {
    check("Factor(Expand((2*x-3*y+z)*(1+2*x-3*y)*(3*x+z-5)))", //
        "(1+2*x-3*y)*(-5+3*x+z)*(2*x-3*y+z)");
    check("Factor(Expand((2*x+3*y+5*z+7)*(3*x-2*y+z)*(5*x+y-z+1)))", //
        "(1+5*x+y-z)*(3*x-2*y+z)*(7+2*x+3*y+5*z)");
  }

  @Test
  public void testTogether() {
    check(
        "Together(((2*k-n)*(-1-2*k+n)*(-2+2*k-n)*(1-2*k+n))/((1+k)*(k-n)*(-2+2*(1+k)-n)*(1-2*(1+k)+n)))", //
        "((-1+2*k-n)*(2-2*k+n))/((1+k)*(k-n))");
    check("Together(((-1+k-n)*(1+k-n))/((-2+2*k-n)*(1-2*k+n)))", //
        "((1+k-n)*(1-k+n))/((-2+2*k-n)*(-1+2*k-n))");
  }
}
