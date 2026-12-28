package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Together</code> and <code>Cancel</code> give their final form in one step, also with values
 * of functions, roots and exponentials in the place of variables, and keep the powers of a
 * denominator.
 */
public class TogetherOfFunctionValuesTest extends ExprEvaluatorTestCase {

  /** The result, and <code>True</code> if a second call doesn't change it. */
  private void checkTwice(String function, String input, String expected) {
    check("With({v1=" + function + "(" + input + ")},{v1," + function + "(v1)===v1})", //
        "{" + expected + ",True}");
  }

  @Test
  public void testDenominatorPowerIsKept() {
    checkTwice("Together", "-(3+z)*(1+z^2)/(x-z)^3+1/(x-z)^4", //
        "(1-3*x+3*z-x*z+z^2-3*x*z^2+3*z^3-x*z^3+z^4)/(x-z)^4");
    checkTwice("Together", "(5+z)*w/(x-z)^3", //
        "(w*(5+z))/(x-z)^3");
  }

  @Test
  public void testFunctionValues() {
    checkTwice("Together", "(-2-4*Log(x))/(6+2*Log(x))-1/3", //
        "(-6-7*Log(x))/(3*(3+Log(x)))");
    checkTwice("Together", "1/2^x+(2-5*Sin(x))/(3+Sin(x))", //
        "(3+2^(1+x)+Sin(x)-5*2^x*Sin(x))/(2^x*(3+Sin(x)))");
    checkTwice("Together", "(Sqrt(x)+2)/((Sqrt(x)-3)*(1+Sin(x)))", //
        "(2+Sqrt(x))/((-3+Sqrt(x))*(1+Sin(x)))");
  }

  @Test
  public void testCancelSigns() {
    checkTwice("Cancel", "(5*2^(2*x)-3)*(-2-7*y)/(4*y-4*y^2)", //
        "((3-5*2^(2*x))*(-2-7*y))/(4*(-1+y)*y)");
  }

  @Test
  public void testCancelGaussianContent() {
    // the divisor is a factor of the product up to the constant 1+2*I
    checkTwice("Cancel", "Expand(((2+I)*y-5*I)*((1+2*I)*x+3))/(x+3/5-6*I/5)", //
        "10-I*5+I*5*y");
  }

  @Test
  public void testNumeratorIsMultipliedOut() {
    check("Together((1+4*(x-y)^2)/(3+x))", //
        "(1+4*x^2-8*x*y+4*y^2)/(3+x)");
    check("Together((1+4*(-2+x)*(x+y))/(3+x))", //
        "(1-8*x+4*x^2-8*y+4*x*y)/(3+x)");
    check("Together((3+x)/(1+4*(x-y)^2))", //
        "(3+x)/(1+4*x^2-8*x*y+4*y^2)");
    // the factors of a product stay
    check("Together((-2+x)*(x+y)/(3+x))", //
        "((-2+x)*(x+y))/(3+x)");
  }

  @Test
  public void testCancelOfNestedFractions() {
    // the same form as for the fraction without the inner denominators
    check("Cancel(2/((-2+2/x^2+2/x)*x))", //
        "-x/(-1-x+x^2)");
    check("Cancel(x/(1+x-x^2))", //
        "-x/(-1-x+x^2)");
    // the common factor 1+x^(1/3) shows without the inner denominators
    check("Cancel((-(1+1/x)*x^(1/3))/((-4-2/x)*(-1+x^(1/3))*(1+x^(1/3))))", //
        "(-x^(1/3)+x^(2/3)-x)/(2-2*x^(1/3)+4*x-4*x^(4/3))");
  }
}
