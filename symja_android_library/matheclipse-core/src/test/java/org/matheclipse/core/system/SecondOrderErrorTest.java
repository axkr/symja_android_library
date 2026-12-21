package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The error of a function value where the first order error vanishes: Sin and Cos next to an
 * extremum or a zero, and the parts of complex powers. Also the parts of a complex
 * <code>FractionalPart</code> and the sign of an imaginary number.
 */
public class SecondOrderErrorTest extends ExprEvaluatorTestCase {

  /** Next to an extremum the error is <code>delta^2/2</code>, the second order of the argument. */
  @Test
  public void testSinCosAtExtrema() {
    check("Precision(Cos(N(2*Pi,25)))", //
        "48.70467025894775");
    check("{Cos(N(3*Pi,30)),Precision(Cos(N(3*Pi,30)))}", //
        "{-1,58.35248774083639}");
    check("Precision(Sin(N(5/2*Pi,25)))", //
        "48.51085023293164");
    // the first order error x*Sin(x)*delta is the larger one next to 0
    check("Precision(Cos(1.25`20*10^-12))", //
        "43.80618");
  }

  /** The reciprocals Sec and Csc next to an extremum have the second order error too. */
  @Test
  public void testSecCscAtExtrema() {
    check("Precision(Sec(N(Pi,25)))", //
        "49.30673025027571");
    check("Precision(Csc(N(3/2*Pi,25)))", //
        "48.95454773216435");
    check("Precision(Sec(1.`20))", //
        "19.8076");
  }

  /** A value below the error of the argument is a zero of that accuracy. */
  @Test
  public void testSinCosAtZeros() {
    check("Sin(N(4*Pi,25))", //
        "0.0*10^-23");
    check("Accuracy(Sin(N(4*Pi,25)))", //
        "23.900790135977903");
  }

  /** The imaginary part of <code>(-1)^w</code> next to <code>w=3/2</code> isn't exact. */
  @Test
  public void testComplexPowerAtExtremum() {
    check("Precision /@ ReIm((-1)^1.5`20)", //
        "{0,38.95455}");
  }

  /** Each fraction of a complex number keeps the accuracy of its part. */
  @Test
  public void testComplexFractionalPart() {
    check("FractionalPart(3.`30*I)", //
        "0.0*10^-29");
    check("FractionalPart(7/4*(3.`20+5.`22*I))", //
        "0.25+I*0.75");
    check("Precision /@ ReIm(FractionalPart(7/4*(3.`20+5.`22*I)))", //
        "{18.67778,20.93305}");
  }

  /** The sign of an imaginary number is exactly <code>I</code> or <code>-I</code>. */
  @Test
  public void testSignOfImaginaryNumber() {
    check("{Sign(-4.5`25*I),Sign(0.75`18*I)}", //
        "{-I,I}");
    check("Sign(1.`20-1.`20*I)", //
        "0.7071067811865475244+I*(-0.7071067811865475244)");
  }
}
