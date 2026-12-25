package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Zero tests and polynomial divisions with large integers next to <code>Pi</code> or radicals, and
 * digits in a base greater than the machine integers.
 */
public class LargeCoefficientAndBaseTest extends ExprEvaluatorTestCase {

  @Test
  public void testPossibleZeroOfLargeTerms() {
    // the rounding error of the machine numbers is greater than the tolerance
    check("PossibleZeroQ(18261133+6*(-18261133/6-Pi/18)+Pi/3)", //
        "True");
    check("PossibleZeroQ(10^9+6*(-10^9/6-Pi/18)+Pi/3+10^(-9))", //
        "False");
    check("PossibleZeroQ(18261133+Pi/3)", //
        "False");
  }

  @Test
  public void testPolynomialQuotientLargeCoefficients() {
    check("PolynomialQuotient(Pi*(x^2+1)+18261133*x,2-6*x,x)", //
        "-18261133/6-Pi/18-1/6*Pi*x");
    check("Expand(PolynomialRemainder(Pi*(x^2+1)+18261133*x,2-6*x,x))", //
        "18261133/3+10/9*Pi");
    check("With({p=Sqrt(2)*x^4+76543217*x^3-x,q=3*x^2-7*x+5}," //
        + "Expand(PolynomialQuotient(p,q,x)*q+PolynomialRemainder(p,q,x)-p))", //
        "0");
  }

  @Test
  public void testIntegerDigitsLargeBase() {
    check("IntegerDigits(10^30,10^10,6)", //
        "{0,0,1,0,0,0}");
    check("IntegerDigits(51084384941^3+7,51084384941)", //
        "{1,0,0,7}");
    check("IntegerDigits(-5,10^20)", //
        "{5}");
    check("IntegerDigits(0,10^20)", //
        "{0}");
    check("IntegerDigits(1000,37)", //
        "{27,1}");
    check("IntegerDigits(1295,36)", //
        "{35,35}");
    check("IntegerReverse(3*10^20+7,10^10)", //
        "700000000000000000003");
    // Base 1 is not an integer greater than 1.
    check("IntegerDigits(5,1)", //
        "IntegerDigits(5,1)");
    check("IntegerReverse(5,-10^20)", //
        "IntegerReverse(5,-100000000000000000000)");
  }
}
