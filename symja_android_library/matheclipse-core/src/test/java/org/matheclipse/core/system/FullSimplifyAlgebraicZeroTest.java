package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * FullSimplify proves a sum of radicals of rational numbers zero by its minimal polynomial, and
 * denests a cube or higher root of a positive radicand into square roots. Plain Simplify doesn't.
 */
public class FullSimplifyAlgebraicZeroTest extends ExprEvaluatorTestCase {

  @Test
  public void testNestedRootsOfDifferentIndex() {
    // (3+2*Sqrt(2))^(1/4) == Sqrt(1+Sqrt(2))
    check("FullSimplify(Sqrt(Sqrt(2)+1)-(3+2*Sqrt(2))^(1/4))", //
        "0");
    // (10+6*Sqrt(3))^(1/3) == 1+Sqrt(3)
    check("FullSimplify(I*(10+6*Sqrt(3))^(1/3)-I-I*Sqrt(3))", //
        "0");
    check("FullSimplify((7+5*Sqrt(2))^(1/3)-1-Sqrt(2))", //
        "0");
  }

  @Test
  public void testZeroPartOfASum() {
    check("FullSimplify(x^2+Sqrt(Sqrt(2)+1)-(3+2*Sqrt(2))^(1/4))", //
        "x^2");
  }

  @Test
  public void testRadicalsWhichAddUpToARationalNumber() {
    check("FullSimplify(7+Sqrt(Sqrt(2)+1)-(3+2*Sqrt(2))^(1/4))", //
        "7");
    check("FullSimplify(y^3-3+Sqrt(Sqrt(2)+1)-(3+2*Sqrt(2))^(1/4))", //
        "-3+y^3");
    // (2+Sqrt(3))^2 == 7+4*Sqrt(3), so the radicals add up to -2
    check("FullSimplify(y+Sqrt(3)-(7+4*Sqrt(3))^(1/2))", //
        "-2+y");
  }

  @Test
  public void testPlainSimplifyKeepsTheZero() {
    check("Simplify(1/(7+4*Sqrt(3))^(3/2)+(Sqrt(3)-2)^3)", //
        "(-2+Sqrt(3))^3+1/(7+4*Sqrt(3))^(3/2)");
    check("FullSimplify(1/(7+4*Sqrt(3))^(3/2)+(Sqrt(3)-2)^3)", //
        "0");
  }

  @Test
  public void testHigherRootsDenestIntoSquareRoots() {
    // (2+Sqrt(2))^3 == 20+14*Sqrt(2)
    check("FullSimplify((20+14*Sqrt(2))^(1/3))", //
        "2+Sqrt(2)");
    check("FullSimplify((99+70*Sqrt(2))^(1/6))", //
        "1+Sqrt(2)");
    check("FullSimplify((3+2*Sqrt(2))^(3/2))", //
        "7+5*Sqrt(2)");
    check("FullSimplify(x*(20+14*Sqrt(2))^(2/3))", //
        "(6+4*Sqrt(2))*x");
    // 20-14*Sqrt(2) is positive, its cube root is 2-Sqrt(2)
    check("FullSimplify((20+14*Sqrt(2))^(1/3)+(20-14*Sqrt(2))^(1/3))", //
        "4");
    // (1+2*Sqrt(2))^3 == 25+22*Sqrt(2); the principal root of the negative 25-22*Sqrt(2) is kept
    check("FullSimplify((25+22*Sqrt(2))^(1/3)+(25-22*Sqrt(2))^(1/3))", //
        "1+2*Sqrt(2)+(25-22*Sqrt(2))^(1/3)");
    check("Simplify((20+14*Sqrt(2))^(1/3))", //
        "(20+14*Sqrt(2))^(1/3)");
    // a cube root of the cubic field stays
    check("FullSimplify((8+6*3^(1/3)+6*3^(2/3))^(1/3))", //
        "(8+6*3^(1/3)+6*3^(2/3))^(1/3)");
  }

  @Test
  public void testNonzeroSumsStay() {
    // the principal cube root of a negative number isn't real
    check("FullSimplify((-7-5*Sqrt(2))^(1/3)+1+Sqrt(2))", //
        "1+Sqrt(2)+(-7-5*Sqrt(2))^(1/3)");
    check("FullSimplify((2+Sqrt(3))^(1/3)+1)", //
        "1+(2+Sqrt(3))^(1/3)");
  }
}
