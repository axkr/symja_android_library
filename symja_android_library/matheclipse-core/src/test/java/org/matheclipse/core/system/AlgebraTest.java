package org.matheclipse.core.system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * JUnit test cases extracted from algebra.rs testing algebraic operations.
 */
public class AlgebraTest extends ExprEvaluatorTestCase {

  /** The JUnit setup method */
  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
  }

  @Test
  public void testPolynomialQ() {
    check("PolynomialQ(x^2 + 1, x)", //
        "True");
    check("PolynomialQ(3*x^3 + 2*x + 1, x)", //
        "True");
    check("PolynomialQ(5, x)", //
        "True");
    check("PolynomialQ(x, x)", //
        "True");
    check("PolynomialQ(Sin(x), x)", //
        "False");
    check("PolynomialQ(1/x, x)", //
        "False");
    check("PolynomialQ(x^2 + y, x)", //
        "True");
    check("PolynomialQ(x + y^2, {x, y})", //
        "True");
    check("PolynomialQ(x^2 + 2*x*y + y^2, {x, y})", //
        "True");
    check("PolynomialQ(Sin(x) + y, {x, y})", //
        "False");
    check("PolynomialQ(f(a) + f(a)^2, f(a))", //
        "True");
    check("PolynomialQ(f(a) + g(b)^2, {f(a), g(b)})", //
        "True");
    check("PolynomialQ(1/f(a), f(a))", //
        "False");
  }

  @Test
  public void testExponent() {
    check("Exponent((x + 1)^2, x + 1)", //
        "2");
    check("Exponent((x + 1)^2 y, x + 1)", //
        "2");
    check("Exponent((x + 1)^2 + 1, x + 1)", //
        "2");

    check("Exponent(x^3 + x, x)", //
        "3");
    check("Exponent(x^2 + 3*x + 2, x)", //
        "2");
    check("Exponent(x^2, 5)", //
        "0");
    check("Exponent(x^2 + 3 x, 5)", //
        "0");

    check("Exponent(Sin(x)^3, Sin(x))", //
        "3");
    check("Exponent(x^2 y, 2 x)", //
        "0");
    check("Exponent(Series(Exp(x), {x, 0, 5}), x)", //
        "5");
    check("Exponent(5, x)", //
        "0");
    check("Exponent(3*x + 1, x)", //
        "1");
    check("Exponent(b*x^(3/2), x)", //
        "3/2");
    check("Exponent(-4x, x, List)", //
        "{1}");
    check("Exponent(x^3 + 2x^2 - 5x + 1, x, List)", //
        "{0,1,2,3}");
  }

  @Test
  public void testCoefficientOfPowerForm() {
    // a power x^k as the form: x^(j*k) is (x^k)^j
    check("Coefficient(u+v*y^3+w*y^6, y^3, 2)", //
        "w");
    check("Coefficient(u+v*y^2+w*y^4, y^2, 0)", //
        "u");
    check("Coefficient(u+v*y^2+w*y^4, y^2, 1)", //
        "v");
    check("Coefficient((u+v*y^2)^2, y^2, 2)", //
        "v^2");
    check("Exponent(u+v*y^3+w*y^9, y^3)", //
        "3");
    check("PolynomialQ(1+y^2+y^4, y^2)", //
        "True");
    check("PolynomialQ(1+y^2+y^3, y^2)", //
        "False");
    check("PolynomialQ(1+y+y^2, y^2)", //
        "False");
    // a power inside a function is part of a coefficient
    check("Coefficient(Sin(y^4) + b*y^2, y^2, 0)", //
        "Sin(y^4)");
    check("Coefficient(Sin(y^4) + b*y^2, y^2)", //
        "b");
    check("CoefficientList(u+v*y^2+w*y^4, y^2)", //
        "{u,v,w}");
    check("CoefficientList((u+v*y^3)^2, y^3)", //
        "{u^2,2*u*v,v^2}");
    check("CoefficientList(u+v*y^2+w*y^3, y^2)", //
        "{u+w*y^3,v}");
  }

  @Test
  public void testTogetherFractionalPowers() {
    // the bases are put over one denominator, the fractional powers are not multiplied out
    check("Together(z^k/((1+z/p)^(7/2)*(1+z/q)^(3/2)))", //
        "z^k/(((p+z)/p)^(7/2)*((q+z)/q)^(3/2))");
    check("Together((1+z/p)^(5/2)*(1+z/q)^(5/2))", //
        "((p+z)/p)^(5/2)*((q+z)/q)^(5/2)");
    check("Together(1/((1-2*z/(s+Sqrt(t)))^(5/2)*(1-2*z/(s-Sqrt(t)))^(5/2)))", //
        "1/(((s-Sqrt(t)-2*z)/(s-Sqrt(t)))^(5/2)*((s+Sqrt(t)-2*z)/(s+Sqrt(t)))^(5/2))");
    // also next to a sum factor
    check("Together((u+v)*(1+z/p)^(5/2)*(1+z/q)^(5/2))", //
        "u*((p+z)/p)^(5/2)*((q+z)/q)^(5/2)+v*((p+z)/p)^(5/2)*((q+z)/q)^(5/2)");
    // a term of a sum is split, so that it combines with the other powers of its base
    check("Together(1/Sqrt(1+1/z)+(1+1/z)^(5/2))", //
        "(1+3*z+3*z^2+2*z^3)/(z^3*Sqrt((1+z)/z))");
  }

  @Test
  public void testPossibleZeroQExpandedArguments() {
    // function arguments which are equal once expanded, in an expression too large for a full
    // ExpandAll
    check("dd = Sum((y+j)^(1+k)*Hypergeometric2F1(1/2+j,k,3/2+k,(3*y)/(4*u-(v-Sqrt(v^2-w))*t))"
        + "/Sqrt(1-(3*y)/(4*u-(v+Sqrt(v^2-w))*t))/(t*(1+k)), {j,1,3}) - "
        + "Sum((y+j)^(1+k)*Hypergeometric2F1(1/2+j,k,3/2+k,(3*y)/(4*u-v*t+Sqrt(v^2-w)*t))"
        + "/Sqrt(1+(-3*y)/(4*u-v*t-Sqrt(v^2-w)*t))/(t*(1+k)), {j,1,3});" //
        + "{LeafCount(dd) > 200, PossibleZeroQ(dd)}", //
        "{True,True}");
    check("PossibleZeroQ(dd + (y+1)^(1+k)*Hypergeometric2F1(1/2,k,3/2+k,(3*y)/(4*u-v*t)))", //
        "False");
  }

  @Test
  public void testCoefficient() {
    check("Coefficient(x^2 + 3*x + 2, x, 2)", //
        "1");
    check("Coefficient(x^2 + 3*x + 2, x, 1)", //
        "3");
    check("Coefficient(x^2 + 3*x + 2, x, 0)", //
        "2");
    check("Coefficient(x^2, x^2)", //
        "1");
    check("Coefficient(3 x y, x y)", //
        "3");
    check("Coefficient(x^2, 2 y)", //
        "0");
    check("Coefficient(x^2, x + 1)", //
        "0");
    check("CoefficientList(1 + 2 x + 3 x^2, x)", //
        "{1,2,3}");
    check("Coefficient(a*x^2 + b*x + c, x, 2)", //
        "a");
    check("Coefficient(x^2 + 1, x, 1)", //
        "0");
    check("Coefficient((x + 1)^5, x^3)", //
        "10");
    check("Coefficient(3 x^2 + 5 x, x^2)", //
        "3");
    check("Coefficient((x + y)^4, (x^2) * (y^2))", //
        "6");
    check("Coefficient(x*Cos(x + 3) + 6*y, x)", //
        "Cos(3+x)");
    // Coefficient() only expands with respect to the given variable. If the expression is free of
    // the variable it's returned unchanged for exponent 0
    check("Coefficient((x + 2)^3 + (x + 3)^2, y, 0)", //
        "(2+x)^3+(3+x)^2");
    check("Coefficient((x + 2)^3 + (x + 3)^2, y, 2)", //
        "0");
    check("Coefficient((x + 2)^3 + (x + 3)^2, y)", //
        "0");
    // 1/(-3+y)+1/(-2+y) is the OutputForm of (-3+y)^(-1)+(-2+y)^(-1)
    check("Coefficient((x + 2)/(y - 3) + (x + 3)/(y - 2), x)", //
        "1/(-3+y)+1/(-2+y)");
    check("Coefficient(6*x, 2*x)", //
        "0");
    check("Coefficient(2*x, 2*x)", //
        "1");
  }

  @Test
  public void testExpand() {
    // the distinct exponent orderings of a power of many terms
    check("Length(Expand(Sum(u(k), {k, 40})^3))", //
        "11480");
    check("Expand((p + q + 3*r)^2)", //
        "p^2+2*p*q+q^2+6*p*r+6*q*r+9*r^2");
    check("Expand((x + 1)*(x + 2))", //
        "2+3*x+x^2");
    check("Expand((x + 1)^2)", //
        "1+2*x+x^2");
    check("Expand((x + 1)^3)", //
        "1+3*x+3*x^2+x^3");
    check("Expand(x*(x + 1))", //
        "x+x^2");
    check("Expand(x^2 + 3*x + 2)", //
        "2+3*x+x^2");
    check("Expand(x/4)", //
        "x/4");
    check("Expand(5)", //
        "5");
    check("Expand((x + 2)*(x - 2))", //
        "-4+x^2");
    check("Expand((x + y)^2)", //
        "x^2+2*x*y+y^2");
    check("Expand((a + b)*(c + d))", //
        "a*c+b*c+a*d+b*d");
    check("Expand((x + 1)^2 > x)", //
        "1+2*x+x^2>x");
  }

  @Test
  public void testSimplify() {
    // TODO
    // check("Simplify((6 - 4*x)/(5*x))", //
    // "-4/5 + 6/(5*x)");
    // check("Simplify(4*x^2 - 2*x)", //
    // "2*x*(-1 + 2*x)");
    check("Simplify(x + x)", //
        "2*x");
    check("Simplify((1 - Cos(2*x))/2)", //
        "Sin(x)^2");
    check("Simplify((1 + Cos(2*x))/2)", //
        "Cos(x)^2");
    check("Simplify(Sqrt(2) + Sqrt(3))", //
        "Sqrt(2)+Sqrt(3)");
    check("Simplify(3 - 3*x)", //
        "3-3*x");
    check("Simplify(2*Log(2))", //
        "Log(4)");
    check("Simplify(Log(2) + Log(3))", //
        "Log(6)");
    check("Simplify(2*Sqrt(2))", //
        "2*Sqrt(2)");
    check("Simplify(x*x)", //
        "x^2");
    check("Simplify((x^2 - 1)/(x - 1))", //
        "1+x");
    check("Simplify(5)", //
        "5");
    check("Simplify(Sin(x)^2 + Cos(x)^2)", //
        "1");
    check("Simplify(Cosh(x)^2 - Sinh(x)^2)", //
        "1");
    check("Simplify(a/x + b/x)", //
        "(a+b)/x");
  }

  @Test
  @Disabled
  public void testFactor() {
    check("Factor(x^2 + 3*x + 2)", //
        "(1 + x)*(2 + x)");
    check("Factor((x^2 + 3)*(x^4 + x + 7))", //
        "(3 + x^2)*(7 + x + x^4)");
    check("Factor(x^3 + x^2 - x)", //
        "x*(-1 + x + x^2)");
    check("Factor(x^2 - 4)", //
        "(-2 + x)*(2 + x)");
    check("Factor(2*x^2 + 6*x + 4)", //
        "2*(1 + x)*(2 + x)");
    check("Factor(x^2 + 1)", //
        "1 + x^2");
    check("Factor(-x^2 - 5*x - 6)", //
        "-((2 + x)*(3 + x))");
    check("Factor(x^3 - 1)", //
        "(-1 + x)*(1 + x + x^2)");
    check("Factor(x^6 - 1)", //
        "(-1 + x)*(1 + x)*(1 - x + x^2)*(1 + x + x^2)");
  }

  @Test
  public void testFactorList() {
    check("FactorList(x^3 - 1)", //
        "{{1,1},{-1+x,1},{1+x+x^2,1}}");
    check("FactorList(2*x^2 + 4*x + 2)", //
        "{{2,1},{1+x,2}}");
    check("FactorList(x^8 + x^4 + 1, Modulus -> 3)", //
        "{{1,1},{1+x,2},{2+x,2},{1+x^2,2}}");
    check("FactorList(x^5 + x + 1, Modulus -> 2)", //
        "{{1,1},{1+x+x^2,1},{1+x^2+x^3,1}}");
    check("FactorList(2*x^4 + 2, Modulus -> 5)", //
        "{{2,1},{2+x^2,1},{3+x^2,1}}");
    check("FactorList(5, Modulus -> 3)", //
        "{{2,1}}");
    check("FactorList(x^2 + 1)", //
        "{{1,1},{1+x^2,1}}");
    check("FactorList(6)", //
        "{{6,1}}");
    check("FactorList(x^4 - 1)", //
        "{{1,1},{-1+x,1},{1+x,1},{1+x^2,1}}");
    check("FactorList(x^3 + 3*x^2 + 3*x + 1)", //
        "{{1,1},{1+x,3}}");
    check("FactorList(x^2 + 3*x + 2)", //
        "{{1,1},{1+x,1},{2+x,1}}");
    check("FactorList(3/4)", //
        "{{3,1},{4,-1}}");
    check("FactorList(6/35)", //
        "{{6,1},{35,-1}}");
    check("FactorList(1/2)", //
        "{{2,-1}}");
    check("FactorList(-3/4)", //
        "{{-3,1},{4,-1}}");
    check("FactorList(-1/2)", //
        "{{-1,1},{2,-1}}");
    check("FactorList(-6)", //
        "{{-6,1}}");
    check("FactorList(-1)", //
        "{{-1,1}}");
    check("FactorList((x^2 - 1)/(x + 2))", //
        "{{1,1},{-1+x,1},{1+x,1},{2+x,-1}}");
    check("FactorList((x^2 - 1)/2)", //
        "{{2,-1},{-1+x,1},{1+x,1}}");
    check("FactorList(6*(x - 1)/(x + 2))", //
        "{{6,1},{-1+x,1},{2+x,-1}}");
    check("FactorList(2/(x^2 - 1))", //
        "{{2,1},{-1+x,-1},{1+x,-1}}");
  }

  /**
   * Over the Gaussian rationals a factorization is unique up to the units 1, -1, I and -I, and the
   * factors only multiply to the polynomial when every unit is kept. The content of
   * <code>I*a-b+a*z+I*b*z</code> with respect to <code>z</code> is found as <code>b-I*a</code> or
   * as <code>I*b+a</code>, depending on which of two GCD algorithms running side by side answers
   * first; with the second one the unit <code>I</code> was dropped, in about one evaluation out of
   * seven. One evaluation therefore proves nothing here.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testFactorKeepsTheUnitOfAGaussianContent() {
    for (int i = 0; i < 120; i++) {
      check("Factor(I*a-b+a*z+I*b*z)", //
          "(a+I*b)*(I+z)");
      check("Factor(I*u-v+u*w^2+I*v*w^2)", //
          "(u+I*v)*(I+w^2)");
      // whatever the units are distributed like, the factors have to multiply to the polynomial
      check("Expand(Factor(I*a-b+a*z+I*b*z) - (I*a-b+a*z+I*b*z))", //
          "0");
      check("Expand(Factor(-1-I+(1+I)*p+(1-I)*q+(-1+I)*p*q-z+p*z-I*q*z+I*p*q*z)"
          + " - (-1-I+(1+I)*p+(1-I)*q+(-1+I)*p*q-z+p*z-I*q*z+I*p*q*z))", //
          "0");
      check("Expand(Factor(-2-I*2+(-2-I*2)*p+I*2*q+I*2*p*q+I*2*z+I*2*p*z+(1-I)*q*z+(1-I)*p*q*z)"
          + " - (-2-I*2+(-2-I*2)*p+I*2*q+I*2*p*q+I*2*z+I*2*p*z+(1-I)*q*z+(1-I)*p*q*z))", //
          "0");
    }
    // the expression the defect was seen in
    for (int i = 0; i < 120; i++) {
      check("Factor(a/(2*E^x)+(a*E^x)/2+(I*1/2*b)/E^x+I*1/2*b*E^x+(I*1/2*a)/E^x-I*1/2*a*E^x"
          + "-b/(2*E^x)+(b*E^x)/2)", //
          "((1/2+I*1/2)*(-I*a+b)*(I+E^(2*x)))/E^x");
    }
  }

  @Test
  public void testCancelGaussianCoefficients() {
    // issue #1528: Gaussian rational coefficients are cancelled over Q(I). The polynomial GCD over
    // expression coefficients answered ComplexInfinity for the first one, and for the last one,
    // which the Rubi rules ask for on the way through Integrate(Sin(Cos(Tan(x))),x), its remainder
    // sequence did not end.
    check("Cancel(Expand(I*(a-b-c+d)*(1+x)^2)/Expand(u^2*(1+x)^3))", //
        "(I*(a-b-c+d))/(u^2*(1+x))");
    check("Cancel(Expand((2+3*I)*(a-b)*(x+I)^3)/Expand((4-I)*u*(x+I)^2*(x-I)))", //
        "((-5/17-I*14/17)*(a-b)*(I+x))/(u*(I-x))");
    check("Together((x^2+1)/(x+I)+1/(x-I))", //
        "(-I*2*x+x^2)/(-I+x)");
    check("Cancel(Expand(32768*I*(a-b-c+d)*(1+x)^10)/Expand(65536*u^2*(1+x)^12))", //
        "(I*1/2*(a-b-c+d))/(u^2*(1+2*x+x^2))");
    // a unit of Q(I) which is left over goes to the numerator: not -I*(1+I*x), not -I*(I*x+y)
    check("Cancel((x^2+1)/(x+I))", //
        "-I+x");
    check("Together((x^2+1)/(x+I))", //
        "-I+x");
    check("Cancel((x^2+y^2)/(x+I*y))", //
        "x-I*y");
  }

  @Test
  public void testCancel() {
    // Cancel reduces a single fraction by cancelling common factors of numerator and denominator;
    // it must NOT split a single fraction into a partial-fraction-like sum (that was a bug: e.g.
    // (3-5*x)/(2-2*x) used to become 3/(2-2*x)-(5*x)/(2-2*x)). The expected strings below are
    // Symja's OutputForm. They are the mathematically-equal reductions of the corresponding
    // InputForm results (verified value-equal); Symja prints a reciprocal
    // as 1/(...) rather than (...)^(-1), does not push a leading sign into the denominator, and
    // only cancels factors that are actually common to numerator and denominator (so a
    // denominator-only numeric/monomial factor such as the 2 in 2-2*x is not pulled out).
    // A fraction whose every leaf is constant is still cancellable: PolynomialHomogenization
    // replaces each non-polynomial kernel (here E^Sqrt(3), since E is CONSTANT and Sqrt(3) is a
    // numeric Power, so there is no variable to be found) with a dummy variable. Every result
    // below was checked against its input numerically at 30 digits.
    check("Cancel((2+2*E^(2*Sqrt(3)))/(4*E^Sqrt(3)))", //
        "(1+E^(2*Sqrt(3)))/(2*E^Sqrt(3))");
    check("Cancel((6+6*E^(2*Sqrt(3)))/(4*E^Sqrt(3)))", //
        "(3+3*E^(2*Sqrt(3)))/(2*E^Sqrt(3))");
    check("Cancel((2+2*Pi)/(4*Pi))", //
        "(1+Pi)/(2*Pi)");
    check("Cancel((2+2*Cos(1))/(4*Cos(1)^2))", //
        "1/2*(Sec(1)+Sec(1)^2)");
    check("Cancel((2+2*I*E^(2*Sqrt(3)))/(4*E^Sqrt(3)))", //
        "(1+I*E^(2*Sqrt(3)))/(2*E^Sqrt(3))");
    // already reduced: the gcd is 1 and the fraction is returned unchanged
    check("Cancel((1+E^(2*Sqrt(3)))/(2*E^Sqrt(3)))", //
        "(1+E^(2*Sqrt(3)))/(2*E^Sqrt(3))");
    // neither a variable nor a substituted kernel, so there is no polynomial ring to build
    check("Cancel((1+Sqrt(2))/(3+Sqrt(2)))", //
        "(1+Sqrt(2))/(3+Sqrt(2))");
    // an irrational coefficient must not hide the integer content: the ring-level GCD of the
    // coefficients reports the rational content, so gcd(2, 2*Sqrt(3)) is 2 and not 1
    check("Cancel((2*Sqrt(3)+2*E^(2*q))/(4*E^q))", //
        "(Sqrt(3)+E^(2*q))/(2*E^q)");
    check("Cancel((2*Sqrt(3)*x+2*x^2)/(4*x))", //
        "1/2*(Sqrt(3)+x)");
    check("Cancel((Sqrt(3)+Sqrt(3)*x^2)/(2*Sqrt(3)*x))", //
        "(1+x^2)/(2*x)");
    // the GCD runs in Q(Sqrt(2)), so this is (1+Sqrt(2)+x)^2/(2+x) without a spare unit
    // 3+2*Sqrt(2) in numerator and denominator, and not a page of nested fractions
    check("Cancel(Expand((1+Sqrt(2)+x)^4*(2+x))/Expand((1+Sqrt(2)+x)^2*(2+x)^2))", //
        "(3+2*Sqrt(2)+(2+2*Sqrt(2))*x+x^2)/(2+x)");
    check(
        "Cancel(Expand((1+Sqrt(2)+E^Sqrt(3))^4*(2+E^Sqrt(3)))/Expand((1+Sqrt(2)+E^Sqrt(3))^2*(2+E^Sqrt(3))^2))", //
        "(3+2*Sqrt(2)+(2+2*Sqrt(2))*E^Sqrt(3)+E^(2*Sqrt(3)))/(2+E^Sqrt(3))");
    check("Cancel((4*x^2 - 2*x)/(2 + 3*x))", //
        "(2*(-x+2*x^2))/(2+3*x)");
    check("Cancel((-5 - 2*x - 4*x^2)/(3 + 2*x^2 + 5*x^3))", //
        "(-5-2*x-4*x^2)/(3+2*x^2+5*x^3)");
    check("Cancel(x/(2 - 2*x))", //
        "-x/(2*(-1+x))");
    check("Cancel((x*y)/(2 - 2*x))", //
        "(-x*y)/(2*(-1+x))");
    check("Cancel((3 - 5*x)/(2 - 2*x))", //
        "(-3+5*x)/(2*(-1+x))");
    check("Cancel((3 - 5*x)/(4 - 6*x))", //
        "(-3+5*x)/(2*(-2+3*x))");
    check("Cancel((x^2 - 1)/(x - 1))", //
        "1+x");
    check("Cancel((x^3 - x)/(x^2 - 1))", //
        "x");
    check("Cancel((a*b)/(a*c))", //
        "b/c");
    check("Cancel((a^2*b)/(a*b^2))", //
        "a/b");
    check("Cancel((2*x)/(4*x))", //
        "1/2");
    check("Cancel((a*b*x)/(a*c*x^2))", //
        "b/(c*x)");
    check("Cancel((x^2 + 2*x + 1)/(x + 1))", //
        "1+x");
    check("Cancel((x/2)/(1 - x))", //
        "-x/(2*(-1+x))");
    check("Cancel((5*x)/(2 - 2*x))", //
        "-5/2*x/(-1+x)");
    check("Cancel((5*x)/(1 - 5*x))", //
        "(-5*x)/(-1+5*x)");
    check("Cancel(x/(2 - 2*x)^2)", //
        "x/(4*(1-x)^2)");
    check("Cancel(x/(2 - 2*x)^3)", //
        "-x/(8*(-1+x)^3)");
    check("Cancel((2 - 4*x)/(2 + 2*x))", //
        "(1-2*x)/(1+x)");
    check("Cancel((2 - 4*x)/(-2 + 2*x))", //
        "(1-2*x)/(-1+x)");
    check("Cancel((2 - 4*x)/2)", //
        "1-2*x");
    check("Cancel((-4 - 3*x^2)/(4 + x - 4*x^2))", //
        "(4+3*x^2)/(-4-x+4*x^2)");
    check("Cancel((2 - 4*x)/(2 - 2*x))", //
        "(-1+2*x)/(-1+x)");
    check("Cancel((1 + x)/(1 - x))", //
        "(-1-x)/(-1+x)");
    check("Cancel(x/(1 - x))", //
        "-x/(-1+x)");
    check("Cancel(2/(2 - 2*x))", //
        "1/(1-x)");
    check("Cancel(1/(1 - x))", //
        "1/(1-x)");
    check("Cancel(-1/(2 - 4*x))", //
        "1/(2*(-1+2*x))");
    check("Cancel(-1/(3 - 6*x))", //
        "1/(3*(-1+2*x))");
    check("Cancel(-1/(1 + x))", //
        "1/(-1-x)");
    check("Cancel(-1/(2 + x))", //
        "1/(-2-x)");
    check("Cancel(-1/(x + y))", //
        "1/(-x-y)");
    check("Cancel(-1/(-1 + x))", //
        "1/(1-x)");
    check("Cancel(-1/(2 + 2*x))", //
        "-1/(2*(1+x))");
    check("Cancel(-2/(1 + x))", //
        "-2/(1+x)");
    check("Cancel(1/(2 + 2*x))", //
        "1/(2+2*x)");
    check("Cancel(1/(2 - 2*x))", //
        "1/(2-2*x)");
    check("Cancel(1/(x^2 - x))", //
        "1/(-x+x^2)");
    check("Cancel(1/((x - 1)*(x + 1)))", //
        "1/((-1+x)*(1+x))");
    check("Cancel(1/(x*(x + 1)))", //
        "1/(x*(1+x))");
    check("Cancel(1/(x + 1/x))", //
        "1/(1/x+x)");
    check("Cancel((x + 1)/(4*x + 5*x^2))", //
        "(1+x)/(x*(4+5*x))");
    check("Cancel(2/(4*x + 5*x^2))", //
        "2/(x*(4+5*x))");
    check("Cancel((x + 2)/(x^2 - x))", //
        "(2+x)/((-1+x)*x)");
    check("Cancel((x + 1)/(x^2 + x^4))", //
        "(1+x)/(x^2*(1+x^2))");
    check("Cancel((x + 1)/((x - 1)*(x + 2)))", //
        "(1+x)/((-1+x)*(2+x))");
    check("Cancel(x/(4*x^2 + 4*x^3))", //
        "1/(4*x*(1+x))");
    check("Cancel(2/(1 - 2*x)^2)", //
        "2/(1-2*x)^2");
  }

  @Test
  public void testCancelRadicalCoefficients() {
    // Coefficients built from radicals are cancelled in the number field they generate. Over IExpr
    // coefficients these came back as nested fractions such as
    // 1/((-1-Sqrt(6))*(1/5-Sqrt(6)/5)), the common factor was sometimes not found at all, and the
    // (x+y+z)^4 case did not return.
    check("Cancel((Sqrt(2)*x-y)*(x+y)/((x+Sqrt(3)*y)*(x+y)))", //
        "(Sqrt(2)*x-y)/(x+Sqrt(3)*y)");
    check("Cancel(Expand((x+y+z)^4*(Sqrt(2)*x-y))/Expand((x+y+z)^4*(x+Sqrt(3)*y)))", //
        "(Sqrt(2)*x-y)/(x+Sqrt(3)*y)");
    check("Cancel(Expand((x+y+z)^2*(Sqrt(2)*x-y))/Expand((x+y+z)^2*(x+Sqrt(2)*y)))", //
        "(Sqrt(2)*x-y)/(x+Sqrt(2)*y)");
    check("Cancel(Expand((x+y+z+Sqrt(2))^3*(x+Sqrt(3)))/Expand((x+y+z+Sqrt(2))^3*(y+Sqrt(3))))", //
        "(Sqrt(3)+x)/(Sqrt(3)+y)");
    check("Cancel((2-Sqrt(2)*x)/(Sqrt(2)-x))", //
        "Sqrt(2)");
    check("Cancel((x^2-2)/(x-Sqrt(2)))", //
        "Sqrt(2)+x");
    check("Cancel((x^2-3)/(x^2-2*Sqrt(3)*x+3))", //
        "(Sqrt(3)+x)/(-Sqrt(3)+x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testCancelRadicalCoefficientsLargerFields() {
    // Q(I,Sqrt(2),Sqrt(3)) and Q(2^(1/3),Sqrt(3)) have degree 8 and 6; finding them is most of the
    // time
    check("Cancel(Expand((x+y+z)^3*(I*Sqrt(2)*x-y))/Expand((x+y+z)^3*(x+Sqrt(3)*y)))", //
        "(I*Sqrt(2)*x-y)/(x+Sqrt(3)*y)");
    check("Cancel(Expand((x+y+z)^3*(2^(1/3)*x-y))/Expand((x+y+z)^3*(x+Sqrt(3)*y)))", //
        "(2^(1/3)*x-y)/(x+Sqrt(3)*y)");
  }

  @Test
  public void testCollectIntegerPowersOfAPowerTarget() {
    // the negative power E^(-w) is a power of the target E^w
    check("Collect(p*E^w + q*E^w + r*E^(-w) + s*E^(-w), E^w)", //
        "E^w*(p+q)+(r+s)/E^w");
    check("Collect(p*E^(2*w) + q*E^(2*w) + r*E^(-w) + s*E^(-w) + t, E^w)", //
        "E^(2*w)*(p+q)+(r+s)/E^w+t");
    // y^6 and y^(-2) are powers of y^2, y^3 isn't
    check("Collect(a*y^6 + b*y^6 + c*y^2 + d*y^2 + e*y^3 + g*y^(-2) + h*y^(-2), y^2)", //
        "(g+h)/y^2+(c+d)*y^2+e*y^3+(a+b)*y^6");
    check("Collect(a/v^2 + b/v^2 + c*v, 1/v)", //
        "(a+b)/v^2+c*v");
    check("Collect(a*g(y)^4 + b*g(y)^4 + c*g(y)^3, g(y)^2)", //
        "c*g(y)^3+(a+b)*g(y)^4");
  }

  @Test
  public void testCollect() {
    check("Collect(x*y + x*z, x)", //
        "x*(y+z)");
    check("Collect(x^2, 5)", //
        "x^2");
    check("Collect(x^3 + y + x, x)", //
        "x+x^3+y");
    check("Collect(q(x) + q(x) q(y), q(x))", //
        "q(x)*(1+q(y))");
    check("Collect(a*x^2 + b*x + c*x^2 + d*x, x)", //
        "(b+d)*x+(a+c)*x^2");
    check("Collect(a x^2 + b x^2 y + c x y, x)", //
        "c*x*y+x^2*(a+b*y)");
  }

  @Test
  public void testTogetherKeepsDenominators() {
    // the denominators are split only as far as they share a factor, not
    // factored into irreducibles
    check("Together(1/(x^2-1)+1/(x^2-4))", //
        "(-5+2*x^2)/((-4+x^2)*(-1+x^2))");
    check("Together(1/(x^3+1)+1/x)", //
        "(1+x+x^3)/(x*(1+x^3))");
    check("Together((x-1)/(x^2-1)+(x-2)/(x^2-4))", //
        "(3+2*x)/((1+x)*(2+x))");
    check("Together(1/(x^2-1)+1/(x+1))", //
        "x/((-1+x)*(1+x))");
    // (2*x)/((-1+x)^2*(1+x)); Symja's Power writes (-1+x)^2 as (1-x)^2
    check("Together(1/(x^2-1)+1/(x-1)^2)", //
        "(2*x)/((1-x)^2*(1+x))");
    check("Together(1/(x^2+3*x+2)+1/(x+1))", //
        "(3+x)/((1+x)*(2+x))");
    check("Together(1/(x^2-1)+1/(x^3-1))", //
        "(2+2*x+x^2)/((-1+x)*(1+x)*(1+x+x^2))");
    check("Together(x/(x^2-1)+1/(x^2-1))", //
        "1/(-1+x)");
    check("Together(1/((x-1)*(x+2))+1/(x^2+x-2))", //
        "2/((-1+x)*(2+x))");
    check("Together((x+1)/(x^2-1))", //
        "1/(-1+x)");
    check("Together(1/(x^4-1)+1/(x^2+1))", //
        "x^2/((-1+x^2)*(1+x^2))");
    check("Together(1/(2*x+2)+1/x)", //
        "(2+3*x)/(2*x*(1+x))");
    // the common denominator isn't factored, which took seconds for a few dozen terms
    check("Denominator(Together(Sum(1/(x+k)^2 + k/(x^2+k), {k,1,3})))", //
        "(1+x)^2*(2+x)^2*(3+x)^2*(1+x^2)*(2+x^2)*(3+x^2)");
  }

  @Test
  public void testTogetherKeepsFactoredDenominator() {
    // a single reduced fraction keeps its factored denominator
    check("Together((3*p)/(q^2*(p+q*t)))", //
        "(3*p)/(q^2*(p+q*t))");
    check("Together((p*t)/(p-t)^3)", //
        "(p*t)/(p-t)^3");
    check("Together((u*v+u*w)/(v*w))", //
        "(u*v+u*w)/(v*w)");
    // the numeric content is pulled out of a factor
    check("Together(1/(6*p+9*q*t))", //
        "1/(3*(2*p+3*q*t))");
    check("Together((6*t+9)/(12*t))", //
        "(3+2*t)/(4*t)");
    // the leading term of every factor of the denominator is positive
    check("Together(1/((-2-m)*m))", //
        "-1/(m*(2+m))");
    check("Together(p/(q-p*r))", //
        "-p/(-q+p*r)");
    check("Together(1/(3-t-t^2))", //
        "-1/(-3+t+t^2)");
    // of the terms of the same degree the lexicographically greatest one decides
    check("Together(1/(-q*r+p*s))", //
        "1/(-q*r+p*s)");
    check("Together(1/(q*r-p*s))", //
        "-1/(-q*r+p*s)");
    // the result is a fixed point
    check("Together(Together(1/t+1/(u-t)))", //
        "-u/(t*(t-u))");
    check("Together(1/t+1/(u-t))", //
        "-u/(t*(t-u))");
  }

  @Test
  public void testTogetherIntegerPowerOfFraction() {
    // an integer power of a sum with a denominator is one fraction, whose denominator is a factor
    // of the common denominator
    check("Together((1 + 1/y)^(-3) + y)", //
        "(y+3*y^2+4*y^3+y^4)/(1+y)^3");
    check("Together(1/(1 + 1/y)^2 + 1)", //
        "(1+2*y+2*y^2)/(1+y)^2");
    check("Together(y/(-4 + 7*y^2/(1 + 2*y^2))^2 + 3)", //
        "(48+y+24*y^2+4*y^3+3*y^4+4*y^5)/(4+y^2)^2");
    check("Together(5*(2 - 3/(1 + y))^2 - 1)", //
        "(4-22*y+19*y^2)/(1+y)^2");
    check("Together((1 + 1/y)^2 + 1)", //
        "(1+2*y+2*y^2)/y^2");
    // a numeric denominator is no factor to keep
    check("Together((1/2 + y)^2 + 1)", //
        "1/4*(5+4*y+4*y^2)");
  }

  @Test
  public void testTogetherComplexContent() {
    // the common factor is c and not I*c, so that the terms which cancel are found
    check("Together((1/2-8*I)*(1+n)-(1/2-8*I)*n)", //
        "1/2-I*8");
    check("Together((3-8*I)*x+(3-8*I)*y)", //
        "(3-I*8)*(x+y)");
    check("Together((3-8*I)*x-(3-8*I)*y)", //
        "(3-I*8)*(x-y)");
    check("Together((-3+8*I)*x+(-3+8*I)*y)", //
        "(-3+I*8)*(x+y)");
    check("Together(x/2+I/3*y)", //
        "1/6*(3*x+I*2*y)");
    check("DifferenceDelta((1/2-7*I)*n,n)", //
        "1/2-I*7");
  }

  @Test
  public void testTogether() {
    // products in the terms of a sum are multiplied out, so that terms cancel
    check("Together(a-(b+c)*d+b*d+c*d)", //
        "a");
    check("Together(a-(b+c)*(d+e)+b*d+b*e+c*d+c*e)", //
        "a");
    check("Together(a+2*(x-1)*(y+1)*(x-y+1)/(2*x-2*y+2))", //
        "-1+a+x-y+x*y");
    // a numeric content doesn't hide terms which cancel
    check("Together(a+2*(b+c)*d-2*b*d-2*c*d)", //
        "a");
    // the sign goes into a numerator which is one sum
    check("Together((x^2+1)/(2-x))", //
        "(-1-x^2)/(-2+x)");
    check("{Together(2*x-2), Together(-2*x-2), Together(2*x-2+4*y)}", //
        "{2*(-1+x),-2*(1+x),2*(-1+x+2*y)}");
    // Apart keeps a sum it can not decompose
    check("Apart(1/Sqrt(x)+1/(x+1), x)", //
        "1/Sqrt(x)+1/(1+x)");
    check("Apart(0.5/(x-1)+1/(x+1), x)", //
        "0.5/(-1+x)+1/(1+x)");
    check("Apart(x/(x^2-1)-1/(2*(x-1)), x)", //
        "1/(2*(1+x))");
    // Together is idempotent
    check("Together((x^2+1)/((2-x)*(2*x-1)^2))", //
        "(-1-x^2)/((1-2*x)^2*(-2+x))");
    check("t=Together((x^2+1)/((2-x)*(2*x-1)^2));Together(t)===t", //
        "True");
    check("t=Together((x^2+1)/(2-x));Together(t)===t", //
        "True");
    // radicals of reciprocal rational numbers are not merged into one fraction again and again
    check("Together(Sqrt(7/3)*a+Sqrt(3/7)*b)", //
        "Sqrt(7/3)*a+Sqrt(3/7)*b");
    check("Together(Sqrt(5/3)*Cos(1/3)+Sqrt(3/5)*Sin(1/3))", //
        "Sqrt(5/3)*Cos(1/3)+Sqrt(3/5)*Sin(1/3)");
    // regression: JAS' GenPolynomial.divide asserts its dividend is in descending leading-exponent
    // order and threw an AssertionError (an Error, so it escaped the RuntimeException guard and
    // aborted the whole evaluation) while cancelling the gcd of this multivariate combination
    check("Together(1/(1+x) + 1/(1+x+x^5))", //
        "(2+2*x+x^5)/((1+x)*(1+x+x^5))");
    // regression: a Gaussian integer coefficient makes the JAS BigRational conversion fail, so the
    // denominator was factored through PolynomialHomogenization. That path used to rebalance every
    // factor by x^(-degree/2), which kept the value but shifted all exponents by a half-integer
    // the linear denominator Gaussian-primitive with a leading coefficient in the first quadrant
    check("Together(1/(1-I*x)-1)", //
        "-x/(I+x)");
    check("Together(-1+2/(1-I*x))", //
        "(I-x)/(I+x)");
    check("Together(1/(1-I*x^2)-1)", //
        "-x^2/(I+x^2)");
    check("Together(1/(1-I*x-x^2)-1)", //
        "(-I*x-x^2)/(-1+I*x+x^2)");
    check("Together(1/(2-I*x)-1)", //
        "(-I-x)/(I*2+x)");
    check("Together((1+I)/(1-I*x)-1)", //
        "(-1-x)/(I+x)");
    check("Together(1/(1-I*x-x)-1)", //
        "((-1-I)*x)/(-1+(1+I)*x)");
    check("Together(1+x/y)", //
        "(x+y)/y");
    check("Together(x*(1/x + 1/y))", //
        "(x+y)/y");
    check("Together(1/x + 1/y)", //
        "(x+y)/(x*y)");
    check("Together((3 - 5*x)/(2 - 2*x))", //
        "(-3+5*x)/(2*(-1+x))");
    check("Together(1/3 + I/3)", //
        "1/3+I*1/3");
    check("Together((x^2 + x)/(x^2 - 1))", //
        "x/(-1+x)");
    check("Together(a/b + c/d)", //
        "(b*c+a*d)/(b*d)");

    // regression: a bare symbol denominator never reached the polynomial-gcd cancellation, and
    // cancelCommonFactors() only factors the numerator for up to 3 variables - so from four
    // variables on the common x survived. Rubi's PolyQ is
    // PolynomialQ(u,x)||PolynomialQ(Together(u),x), so ExpandToSum() then printed
    // "Warning: Unrecognized expression for expansion"
    check("Together((b*x+c*x^2)/x)", //
        "b+c*x");
    check("Together((b*x+c*x^2+d*x^3)/x)", //
        "b+c*x+d*x^2");
    check("Together((b*x+c*x^2+d*x^3+e*x^4)/x)", //
        "b+c*x+d*x^2+e*x^3");
    check("Together((3*b*x+6*c*x^2+9*d*x^3)/x)", //
        "3*(b+2*c*x+3*d*x^2)");
    check("Together((b*(1+p)*x+c*(2+2*p)*x^2+d*(3+3*p)*x^3)/x)", //
        "b+b*p+2*c*x+2*c*p*x+3*d*x^2+3*d*p*x^2");
    check("PolynomialQ(Together((b*(1+p)*x+c*(2+2*p)*x^2+d*(3+3*p)*x^3)/x), x)", //
        "True");
    // nothing to cancel - the constant term keeps 1/x in the result
    check("Together((a+b*x+c*x^2+d*x^3)/x)", //
        "(a+b*x+c*x^2+d*x^3)/x");
    check("Together((b*x+c*x^2+d*x^3)/x^2)", //
        "(b+c*x+d*x^2)/x");
  }

  @Test
  public void testApartPowersOfLinearFactors() {
    // the coefficients from the Laurent expansions at the roots
    check("Apart(1/((p+q*x)^2*(r+s*x)^2), x)", //
        "q^2/((q*r-p*s)^2*(p+q*x)^2)+(-2*q^2*s)/((q*r-p*s)^3*(p+q*x))+s^2/((q*r-p*s)^2*(r+s*x)^\n"
            + "2)+(2*q*s^2)/((q*r-p*s)^3*(r+s*x))");
  }

  @Test
  public void testApart() {
    // Apart is idempotent; a sum of fractions gets one decomposition
    check("Apart(1/(2*(-1+x))-1/(2*(1+x)),x)", //
        "1/(2*(-1+x))-1/(2*(1+x))");
    check("Apart(x/(x^2-1)+1/(x+1),x)", //
        "1/(2*(-1+x))+3/(2*(1+x))");
    check("Apart(1/(x-1)+(x+2)^2,x)", //
        "4+1/(-1+x)+4*x+x^2");
    check("Apart(1/(x^2 - 1))", //
        "1/(2*(-1+x))-1/(2*(1+x))");
    check("Apart((x^2 + 1)/(x^3 - x))", //
        "1/(-1+x)-1/x+1/(1+x)");
    check("Apart(1/(-3 x))", //
        "-1/(3*x)");
    check("Apart(1/((x - 1)*(x - 2)))", //
        "1/(-2+x)-1/(-1+x)");
    check("Apart(x/((x - 1) (x - 2)))", //
        "2/(-2+x)-1/(-1+x)");
  }

  @Test
  public void testApartGaussianDenominator() {
    // JAS decomposes over BigRational only, so a Gaussian-integer denominator used to fall back to
    // the Bezout iteration in AlgebraUtil.partialFractionDecomposition(). All three denominators
    // below are -I*(x-I)*(x+I)^2 up to a unit, and a repeated factor is something that iteration
    // cannot express at all - it returned a wrong value for each of them. They now go through
    // AlgebraUtil.partialFractionDecompositionComplexRational(), which redoes the same JAS
    // algorithm over ComplexRing<BigRational>.
    check("Apart(1/((1-I*x)*(1+x^2)))", //
        "(-I*1/4)/(-I+x)-1/(2*(I+x)^2)+(I*1/4)/(I+x)");
    check("Apart(x/((1-I*x)*(1+x^2)))", //
        "1/(4*(-I+x))+(I*1/2)/(I+x)^2-1/(4*(I+x))");
    check("Apart(1/((I+x)*(1+x^2)))", //
        "-1/(4*(-I+x))+(I*1/2)/(I+x)^2+1/(4*(I+x))");
    // this one collapsed all the way to 0, which is what made Simplify() pick 0 as its
    // "simplest" candidate and lose a PolyLog term from Integrate(Log(x^2/(1+x^2))/(1+x^2),x).
    // The fraction cancels to the constant -I.
    check("Apart(((I-x)*(I+x)^2)/((1-I*x)*(1+x^2)))", //
        "-I");

    // a real irreducible quadratic is NOT split into complex linear factors - the complex ring is
    // only reached after the rational decomposition declined
    check("Apart(1/(1+x^2))", //
        "1/(1+x^2)");

    // coprime factors decompose too, with the denominators normalized to monic linear factors
    check("Apart(1/((1-I*x)*(2+x)))", //
        "(-1/5+I*2/5)/(I+x)+(1/5-I*2/5)/(2+x)");
    // ... and an improper fraction keeps its polynomial part
    check("Apart(x^3/((1-I*x)*(2+x)))", //
        "1-I*2+(-2/5-I*1/5)/(I+x)+I*x+(-8/5+I*16/5)/(2+x)");

    // an irrational coefficient reaches neither JAS ring and still uses the Bezout fallback, which
    // used to drop the quotients of its two divisions - i.e. the polynomial part
    check("Together(Apart(x^3/((1-Sqrt(2)*x)*(2+x))) - x^3/((1-Sqrt(2)*x)*(2+x)))", //
        "0");
  }

  /**
   * A factor which is a sum of fractions whose common denominator cancels completely is factored
   * as the polynomial it is.
   */
  @Test
  public void testFactorIssue1557() {
    check("Factor((x*(2/(3*x)+(-2*(-1-x+(1+x)/(3*x)))/(1+x)))/(-1+x))", //
        "(2*x)/(-1+x)");
    check("Factor(y*(1/(1+x)+x/(1+x)))", //
        "y");
    check("Factor(z*(x^2/(x-1)-1/(x-1)))", //
        "(1+x)*z");
  }

  /**
   * A cache hit gives what the first Factor of the same argument returned, and a Simplify which
   * factors the argument internally does not change what a later Factor returns.
   */
  @Test
  public void testFactorIssue1570() {
    check("{Factor(6/(2-x)), Factor(6/(2-x))}", //
        "{-6/(-2+x),-6/(-2+x)}");
    check("{Factor((-a+b)^3), Factor((-a+b)^3)}", //
        "{-(a-b)^3,-(a-b)^3}");
    check("{Factor((x+2)/(x-5)+3==6/(2-x)), Factor((x+2)/(x-5)+3==6/(2-x))}", //
        "{(-13+4*x)/(-5+x)==-6/(-2+x),(-13+4*x)/(-5+x)==-6/(-2+x)}");
    // TrigSimplifyFu, which Simplify and FullSimplify run, factors the argument first
    check("Last({TrigSimplifyFu(6/(2-x)), Factor(6/(2-x))})", //
        "-6/(-2+x)");
    check("Last({Simplify(Cos(y)^2/(2-x)), Factor(Cos(y)^2/(2-x))})", //
        "-Cos(y)^2/(-2+x)");
    check("Last({FullSimplify((-a+b)^3*Cos(y)), Factor((-a+b)^3*Cos(y))})", //
        "-(a-b)^3*Cos(y)");
    check("Last({Simplify(6/(2-x)+Cos(y)), Factor(6/(2-x)+Cos(y))})", //
        "(-6-2*Cos(y)+x*Cos(y))/(-2+x)");
  }


  @Test
  public void testFactorTermsListSign() {
    // the sign of the lexicographically leading term, with rational exponents by their value
    check("FactorTermsList(x^(1/3)-x^(1/2))", //
        "{-1,-x^(1/3)+Sqrt(x)}");
    check("FactorTermsList(2*Sqrt(y)-2*y)", //
        "{-2,-Sqrt(y)+y}");
    check("FactorTermsList(c*b-c*a)", //
        "{-1,a*c-b*c}");
    check("FactorTermsList(5-5*x^2)", //
        "{-5,-1+x^2}");
    check("FactorTermsList(2-Cos(y))", //
        "{-1,-2+Cos(y)}");
    // the sign of a negative algebraic coefficient is pulled out
    check("FactorTermsList(z-Sqrt(5)*z^2)", //
        "{-1,-z+Sqrt(5)*z^2}");
    check("FactorTermsList(z-1/Sqrt(2)*z^3)", //
        "{-1,-z+z^3/Sqrt(2)}");
    check("FactorTermsList(z+(1-Sqrt(3))*z^3)", //
        "{-1,-z-z^3+Sqrt(3)*z^3}");
    check("FactorTermsList(-Sqrt(3)*z+z^2)", //
        "{1,-Sqrt(3)*z+z^2}");
    // not the sign of a coefficient with a transcendental constant
    check("FactorTermsList(3-Pi*y)", //
        "{1,3-Pi*y}");
    check("FactorTermsList(6-6*E*y)", //
        "{6,1-E*y}");
  }

  @Test
  public void testApartKernelsAndFactoredCoefficients() {
    // a function of the variable which is no polynomial is a constant
    check("Apart((x*g(x))/(x^2-4),x)", //
        "g(x)/(2*(-2+x))+g(x)/(2*(2+x))");
    // without a variable the last kernel is the variable; the coefficients get a factored
    // denominator
    check("Apart((x*Cos(x))/(x^2-4))", //
        "(x*Cos(x))/((-2+x)*(2+x))");
    check("Apart(x/(x^2-9)+z)", //
        "x/((-3+x)*(3+x))+z");
    check("Apart((x^3-8)*w/(x^2-4),w)", //
        "(w*(4+2*x+x^2))/(2+x)");
    check("Apart((2*x+6)*Cos(x)+5*x/(x+2))", //
        "(5*x)/(2+x)+2*(3+x)*Cos(x)");
    // in a function kernel the coefficients are factored without a denominator too
    check("Apart(x^2+6*x+9+Sin(x))", //
        "(3+x)^2+Sin(x)");
    // also in the last of several symbols, but not with only one
    check("Apart(x^2+4*x+4+z)", //
        "(2+x)^2+z");
    check("Apart(x^2+4*x+4)", //
        "4+4*x+x^2");
    // the numerator of a partial fraction in z stays one sum
    check("Apart((x+z)/((x-2)*(z+1)))", //
        "1/(-2+x)+(-1+x)/((-2+x)*(1+z))");
  }

  @Test
  public void testCoefficientOfAbsentKernel() {
    // an expression free of a symbolic kernel is its own coefficient of the power 0, unexpanded;
    // a number like Sqrt(7) is only seen in the expanded expression
    check("{Coefficient((2 + y)^3, Cos(y), 0), Coefficient((2 + y)^3, Sqrt(7), 0), "
        + "Coefficient((2 + y)^3, g(y), 1)}", //
        "{(2+y)^3,8+12*y+6*y^2+y^3,0}");
    // the terms of a sum free of the kernel stay as they are; a power of a kernel looks for it
    check("{Coefficient((2 + y)^3 + Cos(y), Cos(y), 0), Coefficient((2 + y)^3 + Cos(y), Cos(y), 1), "
        + "Coefficient((1 + y)^2, Sin(y)^2, 0)}", //
        "{(2+y)^3,1,(1+y)^2}");
    // a power of a function call keeps the free terms too; a kernel nested in a coefficient stays
    check("{Coefficient((3 + w)^2 + h(w) + h(w)^2, h(w)^2, 0), "
        + "Coefficient(5 + k(h(w)) + a*h(w), h(w), 0), Coefficient(k(h(w))*h(w) + 2, h(w))}", //
        "{(3+w)^2,5+k(h(w)),k(h(w))}");
    // a power of a function call stands for a power of the call; E^(2*w) is (E^w)^2
    check("{Coefficient(h(w)^6 + 7*h(w)^3 + h(w), h(w)^3, 2), Coefficient(Cos(w)^4 + 1, Cos(w)^2), "
        + "Coefficient(4*E^(3*w) + E^w + 2, E^w, 3), Coefficient(5*E^(2*w) + 1, E^w, 0)}", //
        "{1,0,4,1}");
    // the terms without a power of the base stay as written
    check("{Coefficient((3 + w)^2 + E^(2*w), E^w, 0), Coefficient((3 + w)^2 + 2^w + 5*2^(2*w), 2^w, 2)}", //
        "{(3+w)^2,5}");
  }

  /**
   * An expression with the variable in a denominator is no polynomial: it is the only coefficient,
   * with the message poly. A radical or another function of the variable is a coefficient too, but
   * without the message.
   */
  @Test
  public void testCoefficientListNoPolynomial() {
    check("{Check(CoefficientList(2/(3 + x), x), poly, CoefficientList::poly),"
        + " CoefficientList(2/(3 + x), x)}", //
        "{poly,{2/(3+x)}}");
    check("Check(CoefficientList(Sqrt(5 + x^2) + x, x), poly)", //
        "{Sqrt(5+x^2),1}");
    check("Check(CoefficientList(x^2*Sin(x) + 3^x, x), poly)", //
        "{3^x,0,Sin(x)}");
    // a denominator inside a function argument belongs to the function, a coefficient
    check("Check(CoefficientList(5*x + Cos(2/x), x), poly)", //
        "{Cos(2/x),5}");
  }

  @Test
  public void testCancelRadicalAndConstant() {
    // the common factor is found over Q(Sqrt(5))
    check("Cancel(Expand((Sqrt(5)+E)^2*(1+E))/Expand((Sqrt(5)+E)*(1+E)^2))", //
        "(Sqrt(5)+E)/(1+E)");
  }

  @Test
  public void testFactorSignFlippedFactors() {
    // an even power of a sum is printed with the other sign, but it is the same base
    check("Factor((y-2)/(2-y)^2)", //
        "1/(-2+y)");
    check("Factor((y-3)^3*(y+5)/((3-y)^4*(5+y)^2))", //
        "1/((-3+y)*(5+y))");
    check("Factor((y-2)*(y^2+1)/((2-y)^2*(y+1)))", //
        "(1+y^2)/((-2+y)*(1+y))");
    // a factor and its negative in different factors of a product
    check("Factor((1-y)^2/(-1+y))", //
        "-1+y");
    check("Factor((-1+y)^2/(-1+y)^3)", //
        "1/(-1+y)");
    check("Factor((1+y)/((-1+y)*(1+(1+y)^2/(1-y)^2)))", //
        "((-1+y)*(1+y))/(2*(1+y^2))");
    check("Factor((1+y)*(1+(1+y)^2/(1-y)^2)/(-1+y))", //
        "(2*(1+y)*(1+y^2))/(-1+y)^3");
    // a base with an exponent which is no integer keeps its sign
    check("Factor((y-3)^(1/2)/(3-y)^2)", //
        "1/(-3+y)^(3/2)");
    check("Factor((3-y)^(-1/3)*(y-3)^3)", //
        "-(3-y)^(8/3)");
    check("Factor((y-3)^(1/2)*(3-y)^(1/2))", //
        "Sqrt(3-y)*Sqrt(-3+y)");
  }

  @Test
  public void testFactorHasOneForm() {
    // neither the thread which finds a gcd first nor the number of the evaluations before this one
    // decides about the unit of the factors
    for (int i = 0; i < 120; i++) {
      // the same variables can be answered from the cache
      check("Factor(a" + i + "*Cosh(x)+I*b*Cosh(x)-I*a" + i + "*Sinh(x)+b*Sinh(x))", //
          "(-I*a" + i + "+b)*(I*Cosh(x)+Sinh(x))");
    }
  }
}
