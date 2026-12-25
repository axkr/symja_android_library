package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Coefficient</code> and <code>CoefficientList</code> expand only with respect to their
 * variables: a coefficient free of them keeps its form.
 */
public class CoefficientFormTest extends ExprEvaluatorTestCase {

  @Test
  public void testCoefficientKeepsItsForm() {
    check("Coefficient((3-2*b)^2*x, x, 1)", //
        "(3-2*b)^2");
    check("Coefficient((3-2*b)^2*x+x, x)", //
        "1+(3-2*b)^2");
    check("Coefficient((c+d)*x^4*y^2, y, 2)", //
        "(c+d)*x^4");
    check("Coefficient((3-2*b)^2/x^3+x, x, -3)", //
        "(3-2*b)^2");
    check("Coefficient(f((1+a)^2)*x, x)", //
        "f((1+a)^2)");
    check("Coefficient((c+d)^2*Sin(x)^2, Sin(x), 2)", //
        "(c+d)^2");
  }

  @Test
  public void testFactorsWithTheVariableAreExpanded() {
    check("Coefficient((c+d)*(1+x)*(b+x), x)", //
        "c+d+b*(c+d)");
    check("Coefficient((c+d)^2*(1+x)^3, x, 1)", //
        "3*(c+d)^2");
    check("Coefficient((2+x+y)^3, x, 1)", //
        "12+12*y+3*y^2");
  }

  @Test
  public void testCoefficientListKeepsTheForm() {
    check("CoefficientList((3-2*b)^2*x+1, x)", //
        "{1,(3-2*b)^2}");
    check("CoefficientList((a+b)^2*x*y+(c+d)^2*y, {x,y})", //
        "{{0,(c+d)^2},{0,(a+b)^2}}");
  }

  @Test
  public void testCancellingCoefficients() {
    // the coefficient of x is 0 after its expansion
    check("Coefficient((c+d)^2*x-c^2*x-2*c*d*x-d^2*x+1, x)", //
        "0");
    check("CoefficientList((c+d)^2*x-c^2*x-2*c*d*x-d^2*x+1, x)", //
        "{1}");
    check("Coefficient((c+d)^2*(1+x)^2-(c^2+2*c*d+d^2)*(1+x)^2, x, 1)", //
        "0");
  }

  /** The exponents of the variable are expanded, also in the third argument. */
  @Test
  public void testSymbolicExponents() {
    check("Coefficient(x^(3*(n+2))*(c+d)^2, x, 3*n+6)", //
        "(c+d)^2");
    check("Coefficient(x^(3*(n+2))*(c+d)^2, x, 3*(n+2))", //
        "(c+d)^2");
    check("Coefficient(y^(2*(m+3))*(5+y), y, 2*m+7)", //
        "1");
    check("Coefficient(4*x^(2*(m+3))+3*x^(2*m+6), x, 2*m+6)", //
        "7");
    check("Coefficient((c+d)*Sin(x)^(2*(m+3)), Sin(x), 2*m+6)", //
        "c+d");
  }

  /** One expansion of <code>(c+d)*x*(2+3/x)</code> leaves the product of x and a sum with 1/x. */
  @Test
  public void testCancellingNegativePowers() {
    check("CoefficientList((c+d)*x*(2+3/x), x)", //
        "{3*(c+d),2*(c+d)}");
    check("CoefficientList((c+d)^2*x^3*(1+1/x)^2, x)", //
        "{0,(c+d)^2,2*(c+d)^2,(c+d)^2}");
    check("Coefficient((c+d)*x*(2+3/x), x, 0)", //
        "3*(c+d)");
  }

  /** (2+x)^2 has a term x^2, although x^2 doesn't stand in it. */
  @Test
  public void testPowerAsVariable() {
    check("CoefficientList((2+x)^2+5*x^2, x^2)", //
        "{4+4*x,6}");
    check("Coefficient((2+x)^2+5*x^2, x^2)", //
        "6");
    check("CoefficientList((x^2+3)*(x+2)*(x-2), x^2)", //
        "{-12,-1,1}");
    check("CoefficientList((x^2+3)*(c+d)^2, x^2)", //
        "{3*(c+d)^2,(c+d)^2}");
    check("CoefficientList((2+E^x)*(2-E^x)+3*E^(2*x), E^(2*x))", //
        "{4,2}");
  }
}
