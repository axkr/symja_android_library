package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals of a rational function times the root of a polynomial, which a substitution with a
 * Laurent polynomial solves in elementary functions.
 */
public class LaurentSubstitutionTest extends ExprEvaluatorTestCase {

  @Test
  public void testSquareRootWithTwoPoles() {
    // the new variable has poles of the same order in 0 and Infinity
    check("Integrate((x^2-3)/((x^2+3)*Sqrt(x^4+2*x^2+9)),x)", //
        "-ArcTan((2*x)/Sqrt(9+2*x^2+x^4))/2");
    check("Integrate((1-x^4)*Sqrt(1+x^4)/(1+3*x^4+x^8),x)", //
        "-ArcTan((1-x^2+x^4)/(Sqrt(2)*x*Sqrt(1+x^4)))/(2*Sqrt(2))+ArcTanh((Sqrt(2)*x" //
            + "*Sqrt(\n" //
            + "1+x^4))/(1+x^2+x^4))/(2*Sqrt(2))");
    check("Integrate((x^2-1)*Sqrt(x^4+3*x^2+1)/(x^2+1)^3,x)", //
        "(-x*Sqrt(1+3*x^2+x^4))/(2*(1+x^2)^2)-ArcTanh(x/Sqrt(1+3*x^2+x^4))/2");
  }

  @Test
  public void testSquareRootWithDifferentPoles() {
    // the orders of the poles in 0 and Infinity are different
    check("Integrate((2-3*x^5)/((x^5+1)*Sqrt(x^5+5*x^2+1)),x)", //
        "(2*ArcTanh((Sqrt(5)*x)/Sqrt(1+5*x^2+x^5)))/Sqrt(5)");
    check("Integrate(Sqrt(-3+x^5-x^6)*(-12-x^5+2*x^6)/(x^3*(3+x^4-x^5+x^6)),x)", //
        "(2*Sqrt(-3+x^5-x^6))/x^2-2*ArcTanh(x^2/Sqrt(-3+x^5-x^6))");
    check("Integrate((-4+x^3)*Sqrt(8+8*x^3-6*x^4+2*x^6)/(x*(4+4*x^3-3*x^4+x^6)),x)", //
        "Sqrt(2)*ArcTanh((Sqrt(2)*(2+x^3))/Sqrt(8+8*x^3-6*x^4+2*x^6))");
  }

  @Test
  public void testPolynomialAsNewVariable() {
    // no pole in 0
    check("Integrate(x^2*(5+x^3)/((x^3-2)*Sqrt(x^6+4*x^3+7)),x)", //
        "ArcSinh((2+x^3)/Sqrt(3))/3-7/3*ArcTanh((11+4*x^3)/(Sqrt(19)*Sqrt(7+4*x^3" //
            + "+x^6)))/Sqrt(\n" //
            + "19)");
    check("Integrate((1-x^2+3*x^4)/((1+x)*(-1-x^2+x^3)*Sqrt(3-6*x^2-3*x^4-6*x^6+3*x^8))" //
            + ",x)", //
        "ArcTan((-1-4*x-x^2+x^4)/Sqrt(3-6*x^2-3*x^4-6*x^6+3*x^8))/3");
  }

  @Test
  public void testShiftedVariable() {
    // the zero of the new variable is 1, or it is a quotient of linear functions
    check("Integrate(2*(1+3*x-3*x^2+x^3)/(Sqrt(4-6*x+6*x^2-2*x^3)*(-5+8*x-7*x^2+2*x^3))" //
            + ",x)", //
        "-2*ArcTan((-1+x)/Sqrt(4-6*x+6*x^2-2*x^3))");
    check("Integrate((1-x)*(5+21*x+15*x^2+7*x^3)/((2+3*x+6*x^2+x^3)*Sqrt(39+162*x+405" //
            + "*x^2+444*x^3+513*x^4+162*x^5+3*x^6)),x)", //
        "-ArcTan((3*(1-x)^2*(1+x))/Sqrt(39+162*x+405*x^2+444*x^3+513*x^4+162*x^5+3" //
            + "*x^6))/\n" //
            + "3");
    check("Integrate(4*(1-x)^2*(1+x)^2*(1+x^2)/((1-4*x-x^2)^2*(1-4*x-3*x^2+8*x^3+3*x^4-4" //
            + "*x^5-x^6)^(2/3)),x)", //
        "-3/5*(-1+x^2)^5/(1-4*x-3*x^2+8*x^3+3*x^4-4*x^5-x^6)^(5/3)");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testHigherRoots() {
    // cube roots and fourth roots
    check("Integrate(x^3*(-4+3*x^5)/((2*x-2*x^3+x^6)^(2/3)*(4-8*x^2+2*x^4+4*x^5-4*x^7" //
            + "+x^10)),x)", //
        "(-Sqrt(3)*ArcTan((x+2^(5/6)*(2*x-2*x^3+x^6)^(1/3))/(Sqrt(3)*x)))/(2*2^(5/6))+" //
            + "(Sqrt(\n" //
            + "3)*ArcTan((x-2^(5/6)*(2*x-2*x^3+x^6)^(1/3))/(Sqrt(3)*x)))/(2*2^(5/6))-ArcTanh" //
            + "((2^(\n" //
            + "1/6)*x)/(2*x-2*x^3+x^6)^(1/3))/2^(5/6)-Log(2^(1/3)*x^2+2^(1/6)*x*(2*x-2*x^3" //
            + "+x^6)^(\n" //
            + "1/3)+(2*x-2*x^3+x^6)^(2/3))/(4*2^(5/6))+Log(2^(1/3)*x^2-2^(1/6)*x*(2*x-2*x^3" //
            + "+x^6)^(\n" //
            + "1/3)+(2*x-2*x^3+x^6)^(2/3))/(4*2^(5/6))");
    check("Integrate(32*x*(-1-x^2)/((1+14*x^2+x^4)*(6+72*x^2+612*x^4+72*x^6+6*x^8)^(1" //
            + "/4)),x)", //
        "32*(-ArcTan((3^(1/4)*(-1+x^2))/(6+72*x^2+612*x^4+72*x^6+6*x^8)^(1/4))/(32*3^" //
            + "(1/4))-ArcTanh((\n" //
            + "3^(1/4)*(-1+x^2))/(6+72*x^2+612*x^4+72*x^6+6*x^8)^(1/4))/(32*3^(1/4)))");
  }

  @Test
  public void testParameters() {
    // rational functions of parameters and square roots as constants
    check("Integrate((x^2-a)/((x^2+a)*Sqrt(x^4+b*x^2+a^2)),x)", //
        "-ArcTan((Sqrt(2*a-b)*x)/Sqrt(a^2+b*x^2+x^4))/Sqrt(2*a-b)");
    check("Integrate((2*x^3-a)/((x^3+a)*Sqrt(x^4+b*x^2+a*x)),x)", //
        "(-2*ArcTanh((Sqrt(b)*x)/Sqrt(a*x+b*x^2+x^4)))/Sqrt(b)");
    check("Integrate((x^2-Sqrt(3))/((x^2+Sqrt(3))*Sqrt(x^4+3)),x)", //
        "-ArcTan((Sqrt(2)*3^(1/4)*x)/Sqrt(3+x^4))/(Sqrt(2)*3^(1/4))");
  }

  @Test
  public void testParametersWithoutSubstitution() {
    // declined before the coefficients are multiplied out, which takes minutes
    check("TimeConstrained(Head(Integrate((a+x+c*x^3)^3/((x-a)*(x-b)*(x-c)" //
        + "*Sqrt((x+a)*(x-b)*(x^2+c)*(x+2))),x,Method->\"LaurentPolynomialReduction\")),15)", //
        "Integrate");
  }

  @Test
  public void testConjugateRoots() {
    // the roots of the constants in Q(Sqrt(d)) are sums of roots of rational numbers
    check("Integrate((x^2-2)*Sqrt(x^4+4)/(x*(x^4+7*x^2+4)),x)", //
        "ArcSinh(x^2/2)/2+ArcTanh(2/Sqrt(4+x^4))/2-1/2*Sqrt(7/3)*ArcTanh((8-7*x^2+Sqrt(" //
            + "33)*x^\n" //
            + "2)/((-Sqrt(21)+Sqrt(77))*Sqrt(4+x^4)))+1/2*Sqrt(7/3)*ArcTanh((8-7*x^2-Sqrt(33)" //
            + "*x^\n" //
            + "2)/((Sqrt(21)+Sqrt(77))*Sqrt(4+x^4)))");
  }

  @Test
  public void testIntegerFactorOfArcTan() {
    // the argument of ArcTan has no common integer factor
    check("Integrate((2-x^6)/((x^6+2)*(x^6+3*x^3+2)^(1/3)),x)", //
        "-ArcTan((Sqrt(3)*x+2*3^(1/6)*(2+3*x^3+x^6)^(1/3))/(3*x))/3^(5/6)-Log(3^(1/3)*x" //
            + "-(\n" //
            + "2+3*x^3+x^6)^(1/3))/(3*3^(1/3))+Log(3^(2/3)*x^2+3^(1/3)*x*(2+3*x^3+x^6)^(1/3)+" //
            + "(2+\n" //
            + "3*x^3+x^6)^(2/3))/(6*3^(1/3))");
  }

  @Test
  public void testSquaredFactor() {
    // (x+2)^2*(x^5+1): a binomial and the square of another factor
    check("Integrate((x+2)/(x*Sqrt(4+4*x+x^2+4*x^5+4*x^6+x^7)),x)", //
        "-2/5*ArcTanh((2+x)/Sqrt(4+4*x+x^2+4*x^5+4*x^6+x^7))");
  }

  @Test
  public void testDefinite() {
    // the antiderivative has no jump in the interval
    check("Integrate((x^2-3)/((x^2+3)*Sqrt(x^4+2*x^2+9)),{x,-1,2})", //
        "-Pi/12-ArcTan(4/Sqrt(33))/2");
    check("Integrate((2-3*x^5)/((x^5+1)*Sqrt(x^5+5*x^2+1)),{x,0,1})", //
        "(2*ArcTanh(Sqrt(5/7)))/Sqrt(5)");
  }

  @Test
  public void testMethodOption() {
    // the method alone answers for the root of a quadratic as well, and gives up without an answer
    check("Integrate(x/((x^2+3)*Sqrt(x^2+1)),x,Method->\"LaurentPolynomialReduction\")", //
        "ArcTan(Sqrt(1+x^2)/Sqrt(2))/Sqrt(2)");
    check("Integrate(1/Sqrt(1+x^4),x,Method->\"LaurentPolynomialReduction\")", //
        "Integrate(1/Sqrt(1+x^4),x,Method->LaurentPolynomialReduction)");
    check("Integrate((x^2-1)/((x^2+1)*(x^4+1)^(1/3)),x,Method" //
            + "->\"LaurentPolynomialReduction\")", //
        "Integrate((-1+x^2)/((1+x^2)*(1+x^4)^(1/3)),x,Method" //
            + "->LaurentPolynomialReduction)");
    check("Integrate(Sin(x)*Sqrt(x^3+1),x,Method->\"LaurentPolynomialReduction\")", //
        "Integrate(Sqrt(1+x^3)*Sin(x),x,Method->LaurentPolynomialReduction)");
  }
}
