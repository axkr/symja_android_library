package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Functions of numbers whose accuracy or precision is below 1, <code>KroneckerDelta</code> of
 * infinite arguments, rational powers of Gaussian rationals, trigonometric functions of Gaussian
 * numbers and <code>MatrixPower</code> of singular matrices.
 */
public class LowAccuracyZerosAndGaussianPowersTest extends ExprEvaluatorTestCase {

  @Test
  public void testFunctionsOfLowAccuracyZeros() {
    // the error 10^-a of the zero is too wide to calculate the function within; the leading term
    // of the change is taken to it
    check("InputForm(Exp(0``0.5))", //
        "1`0.5");
    check("InputForm(Exp(0``1.5))", //
        "1`1.5");
    check("InputForm(Exp(N(2/7, 0)))", //
        "1`0.544068");
    check("InputForm(Sin(0``0.5))", //
        "0``0.5");
    check("InputForm(ArcTan(0``0.3))", //
        "0``0.3");
    // the cosine changes by delta^2/2 only
    check("InputForm(Cos(0``0.5))", //
        "1`1.30103");
    // an error wider than the value leaves a zero
    check("InputForm(Exp(0``-3))", //
        "0``-3");
    check("InputForm(Sinh(0``-2))", //
        "0``-2");
    check("InputForm(Exp(0``-1000))", //
        "0``-1000");
    // a zero exponent of an exact or arbitrary-precision base: the error is Log(b)*10^-a
    check("InputForm(2^(0``0.5))", //
        "1`0.659175");
    check("InputForm(2^(0``5))", //
        "1`5.15917");
    check("InputForm(2.5`20^(0``3))", //
        "1`3.03797");
    // arguments of a precision below 1 at a zero of the function
    check("InputForm(Log(1 + 0``0.5))", //
        "0``0.5");
    check("InputForm(Log(1.`0.5))", //
        "0``0.5");
    check("InputForm(Sin(N(3/5, 0)))", //
        "0``0.221849");
    // a huge argument of a precision below 1 keeps its value
    check("Head(Tanh(1.`0.5*^100000))", //
        "Real");
  }

  @Test
  public void testKroneckerDeltaInfinite() {
    check("KroneckerDelta(Infinity, 2)", //
        "0");
    check("KroneckerDelta(ComplexInfinity, 3)", //
        "0");
    check("KroneckerDelta(3, 3, Infinity)", //
        "0");
    // with one argument an infinity stays
    check("KroneckerDelta(Infinity)", //
        "KroneckerDelta(Infinity)");
    check("KroneckerDelta(-Infinity)", //
        "KroneckerDelta(-Infinity)");
    check("KroneckerDelta(Infinity, Infinity)", //
        "1");
    check("KroneckerDelta(Pi, 22/7)", //
        "0");
    // a symbol is undecided
    check("KroneckerDelta(x, Infinity)", //
        "KroneckerDelta(Infinity,x)");
  }

  @Test
  public void testPowersOfImaginaryRationals() {
    // (r*I)^e is |r|^e*(-1)^(Sign(r)*e/2) on the principal branch
    check("(3*I)^(1/3)", //
        "(-1)^(1/6)*3^(1/3)");
    check("(-3*I)^(1/3)", //
        "-(-1)^(5/6)*3^(1/3)");
    check("(I/3)^(1/3)", //
        "(-1)^(1/6)/3^(1/3)");
    check("(-3*I)^(-2/3)", //
        "(-1)^(1/3)/3^(2/3)");
    check("(3*I)^(5/2)", //
        "-9*(-1)^(1/4)*Sqrt(3)");
    check("Chop(N((-3*I)^(-2/3)) - (-3.0*I)^(-2/3))", //
        "0");
  }

  @Test
  public void testHalfIntegerPowersOfGaussianSquares() {
    // z^(n/2) is Sqrt(z)^n where Sqrt(z) is a Gaussian rational
    check("(2*I)^(3/2)", //
        "-2+I*2");
    check("(8*I)^(3/2)", //
        "-16+I*16");
    check("(2/3*I)^(3/2)", //
        "(-2/3+I*2/3)/Sqrt(3)");
    check("(6+8*I)^(3/2)", //
        "(4+I*22)*Sqrt(2)");
    check("Chop(N((6+8*I)^(3/2)) - (6.0+8.0*I)^(3/2))", //
        "0");
  }

  @Test
  public void testRationalContentOfGaussianPowers() {
    // a positive rational content is pulled out of an exponent above 1 in absolute value
    check("(4+4*I)^(4/3)", //
        "4*(1+I)^(4/3)*2^(2/3)");
    check("(6+2*I)^(-4/3)", //
        "1/(2*2^(1/3)*(3+I)^(4/3))");
    check("(-6-2*I)^(3/2)", //
        "2*(-3-I)^(3/2)*Sqrt(2)");
    check("(1/2+I/3)^(-3/2)", //
        "(6*Sqrt(6))/(3+I*2)^(3/2)");
    check("Chop(N((-6-2*I)^(3/2)) - (-6.0-2.0*I)^(3/2))", //
        "0");
    // below 1 the content is pulled out if its power has a rational factor
    check("(4+4*I)^(2/3)", //
        "2*(1+I)^(2/3)*2^(1/3)");
    check("(8+8*I)^(1/3)", //
        "2*(1+I)^(1/3)");
    check("(2+2*I)^(1/3)", //
        "(2+I*2)^(1/3)");
    check("(6+2*I)^(1/2)", //
        "Sqrt(6+I*2)");
    check("(3+I)^(4/3)", //
        "(3+I)^(4/3)");
  }

  @Test
  public void testTrigOfGaussianNumbers() {
    // the second and fourth quadrant and the imaginary axis turn into the first quadrant of a
    // hyperbolic function, the third quadrant is negated
    check("Sin(7-2*I)", //
        "-I*Sinh(2+I*7)");
    check("Sin(-7+2*I)", //
        "I*Sinh(2+I*7)");
    check("Sin(-7-2*I)", //
        "-Sin(7+I*2)");
    check("Sin(7+2*I)", //
        "Sin(7+I*2)");
    check("Tan(3-4*I)", //
        "-I*Tanh(4+I*3)");
    check("Cos(5-I)", //
        "Cosh(1+I*5)");
    check("Chop(N(Sin(7-2*I)) - Sin(7.0-2.0*I))", //
        "0");
    // only the trigonometric functions of numbers are turned by quadrant
    check("Erf(3-I)", //
        "Erf(3-I)");
    check("ArcSin(3-I)", //
        "ArcSin(3-I)");
    check("ArcTan(3-I)", //
        "ArcTan(3-I)");
    check("Sin((3-I)*z)", //
        "Sin((3-I)*z)");
  }

  @Test
  public void testMatrixPowerSingular() {
    // a power <= 0 of a singular matrix needs its inverse
    check("MatrixPower({{0,4},{0,7}}, 0)", //
        "MatrixPower(\n{{0,4},\n {0,7}},0)");
    check("MatrixPower({{2,4},{1,2}}, -1)", //
        "MatrixPower(\n{{2,4},\n {1,2}},-1)");
    check("MatrixPower({{c,c},{c,c}}, 0)", //
        "MatrixPower(\n{{c,c},\n {c,c}},0)");
    check("MatrixPower({{3,1},{1,1}}, 0)", //
        "{{1,0},\n {0,1}}");
    check("MatrixPower({{3,1},{1,1}}, -1)", //
        "{{1/2,-1/2},\n {-1/2,3/2}}");
    // the rank of a numeric matrix is relative to the size of its entries
    check("MatrixPower({{2.*^-11,0},{0,2.*^-11}}, -1)", //
        "{{5.*10^10,0.0},\n {0.0,5.*10^10}}");
    check("MatrixPower({{2.*^-11,0},{0,2.*^-11}}, 0)", //
        "{{1,0},\n {0,1}}");
    // the three-argument form and a big exponent
    check("MatrixPower({{0,4},{0,7}}, -2, {1,1})", //
        "MatrixPower(\n{{0,4},\n {0,7}},-2,{1,1})");
    check("MatrixPower({{2,4},{1,2}}, -10^25)", //
        "MatrixPower(\n{{2,4},\n {1,2}},-10000000000000000000000000)");
    // a non-square matrix has no power
    check("MatrixPower({{1,2,3},{4,5,7}}, 0)", //
        "MatrixPower({{1,2,3},{4,5,7}},0)");
    check("MatrixPower({{1,2,3},{4,5,7}}, 1)", //
        "MatrixPower({{1,2,3},{4,5,7}},1)");
  }
}
