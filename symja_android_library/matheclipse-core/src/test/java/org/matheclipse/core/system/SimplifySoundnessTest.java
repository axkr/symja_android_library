package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Rewrites of <code>Simplify</code>, <code>FullSimplify</code> and <code>Refine</code> which have to
 * keep the value of the expression, and inputs whose search was unbounded.
 */
public class SimplifySoundnessTest extends ExprEvaluatorTestCase {

  @Test
  public void testIntegerExponentIntoNegativeBase() {
    // (-2)^(2*x) is 4^x for an integer x only
    check("Simplify((-2)^(2*x))", //
        "(-2)^(2*x)");
    check("Simplify((-3)^(4*x^2))", //
        "(-3)^(4*x^2)");
    check("Simplify((-2)^(2*x),Element(x,Integers))", //
        "4^x");
    check("Simplify(5^(2*x))", //
        "25^x");
  }

  @Test
  public void testRootOfProductWithUnknownSign() {
    // x and y can both be negative
    check("Refine(Sqrt(x*y),Element(x,Reals))", //
        "Sqrt(x*y)");
    check("Refine((x/y)^(2/3),Element(x,Reals))", //
        "(x/y)^(2/3)");
    check("(Re(x)*y)^(1/3)", //
        "(y*Re(x))^(1/3)");
    check("Refine(Sqrt(x*y),x>=0)", //
        "Sqrt(x)*Sqrt(y)");
  }

  @Test
  public void testRootOfNegativeFactors() {
    // the roots were split and joined again without end
    check("Refine((x/y)^(1/4),x<0&&y<0)", //
        "(x/y)^(1/4)");
    check("FullSimplify(Sqrt(1-x)*Sqrt(1/x),x<0)", //
        "Sqrt(-1+1/x)");
  }

  @Test
  public void testNestedRadicalRecursion() {
    check("FullSimplify(Sqrt(3+3*Sqrt(2)-Sqrt(5)-Sqrt(10)))", //
        "Sqrt((1+Sqrt(2))*(3-Sqrt(5)))");
    check("FullSimplify(Sqrt(12+12*Sqrt(2)+6*Sqrt(3)+6*Sqrt(6)))", //
        "Sqrt(6*(1+Sqrt(2))*(2+Sqrt(3)))");
  }

  @Test
  public void testQuadraticFormSign() {
    check("Refine(x^2-3*x*y+3*y^2>=0,Element(x|y,Reals))", //
        "True");
    check("Refine(x^2-4*x*y+3*y^2>=0,Element(x|y,Reals))", //
        "x^2-4*x*y+3*y^2>=0");
    check("Refine(2*x^2-2*x*y+y^2+1>0,Element(x|y,Reals))", //
        "True");
  }

  @Test
  public void testFactorLinearVariable() {
    check("Factor(Expand(6*(a*x+b*y^2-3)*(2*x*y+5*a)*(x-y)))", //
        "6*(x-y)*(5*a+2*x*y)*(-3+a*x+b*y^2)");
    check("Factor(Expand((a^3+2)*(x*(b^2-5)+a*b+7)))", //
        "(2+a^3)*(7+a*b-5*x+b^2*x)");
    check("FactorList(Expand(-4*(b*x-3*a*y)*(2+a)^2))", //
        "{{4,1},{2+a,2},{-b*x+3*a*y,1}}");
  }

  @Test
  public void testCommonDenominatorWithFractions() {
    // the coefficients of the quotient stay integers
    check(
        "Simplify(3/((-3+4*x-4*y)*(1+3*y^2))+(-4*x^2)/((-3+4*x-4*y)*(1+3*y^2))+(5*y)/((-3+4*x-4*y)*(1+3*y^2)))", //
        "(3-4*x^2+5*y)/((-3+4*x-4*y)*(1+3*y^2))");
    check("Together((x^2-y^2)/(2*x+2*y)+(x-y)/2)", //
        "x-y");
  }

  @Test
  public void testDenominatorProduct() {
    check("FullSimplify(Abs(x*y)/(x*Conjugate(x)))", //
        "Abs(y)/Abs(x)");
    check("FullSimplify(Abs(x*y*z)/(Abs(x)*Abs(y)))", //
        "Abs(z)");
  }

  @Test
  public void testExpandedDenominators() {
    check("FullSimplify((2-y^2)/((-2-x)*(-1+x+3*x^2)))", //
        "(-2+y^2)/(-2+x+7*x^2+3*x^3)");
    check("FullSimplify(-6*x^2+1/((-4-2*x)*(-5+3*x)*(2+10*x)^2))", //
        "-6*x^2-1/(8*(1+5*x)^2*(-10+x+3*x^2))");
    // heavier if it is expanded
    check("FullSimplify(1/((a+b)*(c+d)))", //
        "1/((a+b)*(c+d))");
  }

  @Test
  public void testFactorSquareRootSum() {
    check("FullSimplify(6-3*Sqrt(2)+2*Sqrt(3)-Sqrt(6))", //
        "(2-Sqrt(2))*(3+Sqrt(3))");
    // 3*Sqrt(2)*Sqrt(10)/3 is 2*Sqrt(5)
    check("FullSimplify(3-Sqrt(10)+3*Sqrt(2)-2*Sqrt(5))", //
        "(1+Sqrt(2))*(3-Sqrt(10))");
    check("FullSimplify(Expand((1+Sqrt(2))*(2-Sqrt(3))*(1+3*Sqrt(5))))", //
        "(1+Sqrt(2))*(2-Sqrt(3))*(1+3*Sqrt(5))");
    // no product
    check("FullSimplify(7+Sqrt(2)+Sqrt(3)+Sqrt(6))", //
        "7+Sqrt(2)+Sqrt(3)+Sqrt(6)");
  }

  @Test
  public void testArcTanhJoinsLogarithms() {
    check("FullSimplify((-1+3/4*E)/(ArcTanh(1/2)*Log(6)))", //
        "(-4+3*E)/(Log(6)*Log(9))");
    check("FullSimplify(4*ArcCoth(3)*Log(6))", //
        "Log(4)*Log(6)");
    check("FullSimplify(ArcTanh(1/3)*Log(6))", //
        "ArcTanh(1/3)*Log(6)");
  }

  @Test
  public void testFormHiddenByAssumptions() {
    // the evaluation with x>1 splits the logarithm of a negative number
    check("FullSimplify(Log((1+x)/(1-x))*ArcSin(1/x),x>1)", //
        "ArcCsc(x)*Log((1+x)/(1-x))");
    check("FullSimplify(I*Sqrt(1+x^2),Element(x,Reals))", //
        "I*Sqrt(1+x^2)");
  }

  @Test
  public void testModOfSum() {
    check("FullSimplify(Mod(Mod(a,m)+Mod(b,m)+x,m))", //
        "Mod(a+b+x,m)");
  }

  @Test
  public void testHalfAngleRadicand() {
    check("Simplify(Sqrt(3+3*Cos(2*x)),0<x<1)", //
        "Sqrt(6)*Cos(x)");
    check("Simplify(Sqrt(5-5*Cos(2*x)),0<x<1)", //
        "Sqrt(10)*Sin(x)");
    check("Simplify(Sqrt(-1+Cosh(4*x)),x>0)", //
        "Sqrt(2)*Sinh(2*x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLargeTrigonometricProducts() {
    // each took 20 seconds and more
    check("FullSimplify((30/7-Csc(x))*Sec(x)*Sec(x+y)^2*Sin(x-y)*Tan(x-y))", //
        "(30/7-Csc(x))*Sec(x)*Sec(x+y)^2*Sin(x-y)*Tan(x-y)");
    check("FullSimplify((-3*Cot(x+y)*Sin(x)+Tan(2*x))*(Sin(3*x)-4*Tan(x-y))*Tan(y))", //
        "(-3*Cot(x+y)*Sin(x)+Tan(2*x))*(Sin(3*x)-4*Tan(x-y))*Tan(y)");
  }

  /** A rational number times a sum with a trigonometric function stays a sum. */
  @Test
  public void testNumberTimesSumIsNoProduct() {
    check("FullSimplify(-(1+x)*(2+x)/2-Cos(x)^4+Sin(x)^4)", //
        "1/2*(-4-x*(3+x)+4*Sin(x)^2)");
    check("Simplify((3*x+x^2+2*Sin(x))/2)", //
        "1/2*(x*(3+x)+2*Sin(x))");
    check("Simplify((-3*x-x^2-2*Cos(2*x)-2)/2)", //
        "-3/2*x-x^2/2-2*Cos(x)^2");
  }
}
