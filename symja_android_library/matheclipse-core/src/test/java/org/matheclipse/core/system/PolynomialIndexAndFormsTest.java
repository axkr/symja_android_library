package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Cyclotomic polynomials of a large index, invalid coefficients and derivatives in TeX. */
public class PolynomialIndexAndFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testCyclotomicOfLargeIndex() {
    check("Cyclotomic(2^50,x)", //
        "1+x^562949953421312");
    check("Cyclotomic(2^38*3,x)", //
        "1-x^137438953472+x^274877906944");
    check("Cyclotomic(2^50,1)", //
        "2");
  }

  @Test
  public void testCoefficientOfImaginaryUnit() {
    check("Coefficient(a+3*I*b,I)", //
        "Coefficient(a+I*3*b,I)");
  }

  @Test
  public void testPolynomialLCMInexact() {
    check("PolynomialLCM(0.5*x^2-2.0,x-2.0)", //
        "-2.0+0.5*x^2");
    check("PolynomialLCM(x^2-9,x+3.0)", //
        "-9.0+x^2");
  }

  @Test
  public void testTeXFormOfPartialDerivative() {
    check("TeXForm(Derivative(1,0)[g][x,y])", //
        "g^{(1,0)}(x,y)");
    check("TeXForm(Derivative(2,1)[g][x,y]^2)", //
        "{g^{(2,1)}(x,y)}^{2}");
    check("TeXForm(Derivative(2)[f+g][x])", //
        "\\left( f + g\\right) ''(x)");
  }

  @Test
  public void testRandomWithPrecision() {
    check("Precision(Random(Real,{2,3},30))", //
        "30");
    check("Precision(Random(Complex,{0,1+I},30))", //
        "30");
  }

  @Test
  public void testCyclotomicOfLargePrimes() {
    check("Cyclotomic((10^30+57)*(10^31+33),x)", //
        "Cyclotomic(10000000000000000000000000000603000000000000000000000000001881,x)");
    check("Cyclotomic(2^35*3,x)", //
        "1-x^17179869184+x^34359738368");
    check("Cyclotomic(4999^3,1)", //
        "4999");
  }

  /** An inexact number is no variable. */
  @Test
  public void testCoefficientOfInexactNumber() {
    check("Coefficient(c+3.5*d,3.5)", //
        "Coefficient(c+3.5*d,3.5)");
    check("Coefficient(3.5*d+c,d)", //
        "3.5");
  }

  /** The coefficients keep the lowest precision of the input. */
  @Test
  public void testPolynomialLCMPrecision() {
    check("PolynomialLCM(1.7`30*x+2.5`30,x-3)", //
        "-7.5-2.6*x+1.7*x^2");
    check("Precision(PolynomialLCM(1.7`30*x+2.5`30,x-3))", //
        "30");
    check("PolynomialLCM(1.7`30*x+2.5,x-3)//Precision", //
        "16");
    check("PolynomialLCM(2.3456789012345678901234567891*x+1,x-3)", //
        "-3-6.0370367037037036703703703673*x+2.3456789012345678901234567891*x^2");
    check("PolynomialLCM(1.5*x+1,x-3,2.0*x-6)", //
        "-6.0-7.0*x+3.0*x^2");
  }

  /** A literal with more digits than a machine number keeps them inside of an expression. */
  @Test
  public void testRationalizeLongLiteral() {
    check("Rationalize(2.3456789012345678901234567891*x+1,0)-Rationalize(2.3456789012345678901234567891,0)*x", //
        "1");
  }
}
