package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** GroebnerBasis and PolynomialReduce over a prime field GF(p) with the Modulus option. */
public class GroebnerModulusTest extends ExprEvaluatorTestCase {

  @Test
  public void testRationalCoefficientsModP() {
    // 1/3 is 5 modulo 7
    check("GroebnerBasis({x^2/3 + y, x*y - 1}, {x, y}, Modulus -> 7)", //
        "{5+y^3,x+3*y^2}");
    // 1/7 has no value modulo 7: no basis, and not the input passed through as one
    check("GroebnerBasis({x^2/7 + y, x*y - 1}, {x, y}, Modulus -> 7)", //
        "GroebnerBasis({x^2/7+y,-1+x*y},{x,y},Modulus->7)");
  }

  @Test
  public void testModulusValues() {
    // Z/6 is no field, but every leading coefficient on the way is a unit
    check("GroebnerBasis({x^2 + y, x*y - 1}, {x, y}, Modulus -> 6)", //
        "{1+y^3,x+y^2}");
    // 2 has no inverse modulo 6
    check("GroebnerBasis({2*x^2 + y, x*y - 1}, {x, y}, Modulus -> 6)", //
        "GroebnerBasis({2*x^2+y,-1+x*y},{x,y},Modulus->6)");
    check("GroebnerBasis({x^2 + y, x*y - 1}, {x, y}, Modulus -> -7)", //
        "{1+y^3,x+y^2}");
    check("GroebnerBasis({x^2 + y, x*y - 1}, {x, y}, Modulus -> 18446744073709551557)", //
        "{1+y^3,x+y^2}");
  }

  @Test
  public void testEliminationModP() {
    check("GroebnerBasis({x^2 + y + z, x*y - z}, {x, y}, {z}, Modulus -> 5)", //
        "{x^2+y+x*y}");
  }

  @Test
  public void testParameterModP() {
    // over GF(5)(a): x*y == 1 and x^2 == -a*y give x == -a*y^2
    check("GroebnerBasis({x^2 + a*y, x*y - 1}, {x, y}, Modulus -> 5)", //
        "{1+a*y^3,x+a*y^2}");
  }

  @Test
  public void testPolynomialReduceModP() {
    check("PolynomialReduce(x^3*y + 4*y^2, {x^2 + 3*y - 2, x*y^2 + 5*x - y}, {x, y}, Modulus -> 7)", //
        "{{x*y,4},x+4*y+2*x*y+4*y^2}");
    check("PolynomialReduce(x^3*y + 4*y^2, {x^2 + 3*y - 2, x*y^2 + 5*x - y}, {x, y})", //
        "{{x*y,-3},15*x-3*y+2*x*y+4*y^2}");
    check("PolynomialReduce(x^3/7 + 4*y^2, {x^2 + 3*y - 2}, {x, y}, Modulus -> 7)", //
        "PolynomialReduce(x^3/7+4*y^2,{-2+x^2+3*y},{x,y},Modulus->7)");
  }

  @Test
  public void testPolynomialReduceParameterAndCompositeModulus() {
    // the coefficients are polynomials in b over GF(5)
    check("PolynomialReduce(b*x^2*y + y^3, {x*y - 2}, {x, y}, Modulus -> 5)", //
        "{{b*x},2*b*x+y^3}");
    // modulo 9 the leading coefficient 1 of the divisor is a unit: 23 is 5
    check("PolynomialReduce(x^4 + 5*x + 7, {x^2 + 4}, {x}, Modulus -> 9)", //
        "{{5+x^2},5+5*x}");
    check("PolynomialReduce(x^4 + 5*x + 7, {3*x^2 + 4}, {x}, Modulus -> 9)", //
        "PolynomialReduce(7+5*x+x^4,{4+3*x^2},{x},Modulus->9)");
    // 2 has no inverse modulo 6, so the quotient of a division by 2*x+1 isn't unique
    check("PolynomialReduce(4*x^2 + 1, {2*x + 1}, {x}, Modulus -> 6)", //
        "PolynomialReduce(1+4*x^2,{1+2*x},{x},Modulus->6)");
    // the exponent 1/2 is no coefficient: no message about it, and no polynomial
    check("PolynomialReduce(Sqrt(x) + 1, {x}, {x}, Modulus -> 2)", //
        "PolynomialReduce(1+Sqrt(x),{x},{x},Modulus->2)");
  }

  @Test
  public void testZeroDivisorGenerator() {
    // the constant 2 is no unit modulo 6: the ideal is not the whole ring
    check("GroebnerBasis({2, x}, {x, y}, Modulus -> 6)", //
        "GroebnerBasis({2,x},{x,y},Modulus->6)");
    check("GroebnerBasis({2, x}, {x, y}, Modulus -> 5)", //
        "{1}");
  }

  @Test
  public void testEliminationWithParameterModP() {
    check("GroebnerBasis({x^2 + a*z, z - y}, {x, y}, {z}, Modulus -> 5)", //
        "{x^2+a*y}");
    // a function of the eliminated variable can't be a coefficient
    check("GroebnerBasis({x - Sin(z), z - y}, {x, y}, {z})", //
        "GroebnerBasis({x-Sin(z),-y+z},{x,y},{z})");
  }

  @Test
  public void testExponentBeyondInt() {
    // substituting x == 3*y would build the coefficient 3^(2^40); reducing by x-3*y takes a step
    // for every degree of x
    check("GroebnerBasis({x^(2^40)*y^(2^40) - 1, x - 3*y}, {x, y})", //
        "GroebnerBasis({-1+x^1099511627776*y^1099511627776,x-3*y},{x,y})");
    check("GroebnerBasis({x^(2^40)*y^(2^40) - 1, x - y - 1}, {x, y}, Modulus -> 7)", //
        "GroebnerBasis({-1+x^1099511627776*y^1099511627776,-1+x-y},{x,y},Modulus->7)");
    // the exponents beyond int are for the Groebner bases only: a division or a factorization
    // would take a step for every degree
    check("PolynomialRemainder(x^3000000007, x^2 + 2, x)", //
        "PolynomialRemainder(x^3000000007,2+x^2,x)");
    check("Factor(x^3000000002 - 1, Modulus -> 5)", //
        "Factor(-1+x^3000000002,Modulus->5)");
  }

  @Test
  public void testFunctionOfVariableIsCoefficient() {
    // Cos(x) is an indeterminate c of its own, ranked below the variables
    check("GroebnerBasis({Cos(x)*y - 2, y^2 - x}, {x, y}, Modulus -> 7)", //
        "{5+y*Cos(x),x+6*y^2}");
    check("GroebnerBasis({Cos(x)*y - 2, y^2 - x}, {x, y})", //
        "{-2+y*Cos(x),x-y^2}");
    // as a coefficient c of the rational functions: c*y == 2 and y^2 == x give c^2*x == 4
    check("GroebnerBasis({Cos(x)*y - 2, y^2 - x}, {x, y}, Modulus -> 7, "
        + "CoefficientDomain -> RationalFunctions)", //
        "{5+y*Cos(x),3+x*Cos(x)^2}");
    check("GroebnerBasis({Cos(x)*y - 2, y^2 - x}, {x, y}, "
        + "CoefficientDomain -> RationalFunctions)", //
        "{-2+y*Cos(x),-4+x*Cos(x)^2}");
    // an exponential of a variable as well
    check("GroebnerBasis({E^x*y - 1, y^2 - x}, {x, y}, CoefficientDomain -> RationalFunctions)", //
        "{-1+E^x*y,-1+E^(2*x)*x}");
    check("GroebnerBasis({E^x*y - 1, y^2 - x}, {x, y})", //
        "{-1+E^x*y,x-y^2}");
  }
}
