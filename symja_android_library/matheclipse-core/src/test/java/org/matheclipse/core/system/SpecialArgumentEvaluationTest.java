package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Built-in functions at special arguments: unbounded and numeric iteration counts, degenerate
 * parameters of the q-functions, huge and tiny inexact arguments, and the branches of
 * <code>Abs(u) == c</code> in <code>Solve</code>.
 */
public class SpecialArgumentEvaluationTest extends ExprEvaluatorTestCase {

  @Test
  public void testDoInfinity() {
    check("i=0; Do(i++; If(i>4, Break()), Infinity); i", //
        "5");
  }

  @Test
  public void testTableNumericCount() {
    check("Table(x, E)", //
        "{x,x}");
    check("Table(y, Sqrt(10))", //
        "{y,y,y}");
    // the exact Floor of a count just below an integer
    check("Table(y, 3 - Pi/10^16)", //
        "{y,y}");
  }

  @Test
  public void testSplitKeepsHead() {
    check("Split(f(1,1,2))", //
        "f(f(1,1),f(2))");
    // an association is no expression to split
    check("Split(<|a->1,b->1,c->2|>)", //
        "Split(<|a->1,b->1,c->2|>)");
  }

  @Test
  public void testOneToHugePower() {
    check("1^(10^30)", //
        "1");
  }

  @Test
  public void testCoefficientListHugeDegree() {
    check("CoefficientList(x^(10^7)+1, x)", //
        "CoefficientList(1+x^10000000,x)");
    // a negative power is a coefficient
    check("CoefficientList(x^(-10^20) + x, x)", //
        "{1/x^100000000000000000000,1}");
    // a power inside another function is part of a coefficient
    check("CoefficientList(Cos(x^(10^25)) + 3*x, x)", //
        "{Cos(x^10000000000000000000000000),3}");
  }

  @Test
  public void testDiagonalMatrixOfMatrix() {
    check("DiagonalMatrix({{1,2},{3,4}})", //
        "DiagonalMatrix({{1,2},{3,4}})");
    check("DiagonalMatrix({1,{3,4}})", //
        "DiagonalMatrix({1,{3,4}})");
    check("DiagonalMatrix(f(1,2))", //
        "DiagonalMatrix(f(1,2))");
  }

  @Test
  public void testLegendreQHalfIntegerAtMinusOne() {
    check("LegendreQ(3/2, -1)", //
        "Pi/2");
  }

  @Test
  public void testQFunctionsDegenerateParameters() {
    check("QGamma(z, 1)", //
        "Gamma(z)");
    check("QFactorial(5, 1)", //
        "120");
    check("QPochhammer(1, 0.3)", //
        "0.0");
    check("QPochhammer(a, 0, 4)", //
        "1-a");
    check("QPochhammer(a, 0, 7/2)", //
        "1-a");
    check("QPochhammer(b, 0.0, 4)", //
        "1.0-b");
    check("QPochhammer(b, 0.0)", //
        "1.0-b");
    check("InverseEllipticNomeQ(1)", //
        "1");
    check("InverseEllipticNomeQ(1.0)", //
        "1.0");
    check("InverseEllipticNomeQ(1.5)", //
        "InverseEllipticNomeQ(1.5)");
  }

  @Test
  public void testSquaresRZeroDimensions() {
    check("SquaresR(0, 5)", //
        "0");
    check("SquaresR(0, 0)", //
        "1");
  }

  @Test
  public void testCurlNumericVariables() {
    check("Curl({x, y}, {1, 2})", //
        "Curl({x,y},{1,2})");
  }

  @Test
  public void testSolveAbsBothBranches() {
    check("Solve(Abs(t)==2/5, t)", //
        "{{t->-2/5},{t->2/5}}");
    check("Solve(4*Abs(2*t-1)==3, t)", //
        "{{t->1/8},{t->7/8}}");
    // Abs(t) is never negative
    check("Solve(5*Abs(t)+2==0, t)", //
        "{}");
    check("Integrate(Boole(Abs(t)<1/4), {t,-1,1})", //
        "1/2");
    // a parameter factor
    check("Solve(c*Abs(t) == 4, t)", //
        "{{t->-4/c},{t->4/c}}");
    // the parameter is an absolute value too
    check("Solve(Abs(c)*Abs(t) == 4, t)", //
        "{{t->-4/Abs(c)},{t->4/Abs(c)}}");
  }

  @Test
  public void testMittagLefflerELargeArgument() {
    check("MittagLefflerE(0.25, 3.0)", //
        "6.02439*10^35");
  }

  @Test
  public void testMittagLefflerERationalOrder() {
    checkNumeric("MittagLefflerE(2/3, 1/2, 2.0)", //
        "42.762288687570255");
  }

  @Test
  public void testMittagLefflerELargeSecondParameter() {
    // the exponential z^((1-b)/a)*E^(z^(1/a))/a doesn't dominate the algebraic terms for a large b
    checkNumeric("MittagLefflerE(1.75, 50, 3000.0)", //
        "3.460507838812186E-56");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testMittagLefflerENearlyRationalOrder() {
    // 0.2000000000000001 is not 1/5: its value 3.9481480091338294*10^14 is below the one of 1/5,
    // 3.948148009134028*10^14
    check("MittagLefflerE(0.2000000000000001, 2.0) < 3.94814800913402*^14", //
        "True");
  }

  @Test
  public void testMittagLefflerEOverflow() {
    check("MittagLefflerE(0.02, 3)", //
        "Overflow()");
    check("MittagLefflerE(2.0, 1.0*^250)", //
        "Overflow()");
  }

  @Test
  public void testDirichletHugeArgument() {
    check("DirichletBeta(1.*^25)", //
        "1.0");
    check("DirichletLambda(1.*^25)", //
        "1.0");
  }

  @Test
  public void testArcCothArcSechMachine() {
    checkNumeric("ArcCoth(-1.5)", //
        "-0.8047189562170501");
    // a complex number with a zero imaginary part is on the real axis
    check("ArcSech(Complex(-0.5, 0.0))", //
        "1.31696+I*3.14159");
    check("ArcSech(Complex(-3.0, 0.0))", //
        "I*1.91063");
  }

  @Test
  public void testKelvinAtInexactZero() {
    check("KelvinBer(0, 0.0)", //
        "1.0");
    check("KelvinBei(3, 0.0)", //
        "0.0");
    check("KelvinKei(0, 0.0)", //
        "-0.785398");
  }

  @Test
  public void testIntegrateSinc() {
    check("Integrate(Sinc(5*t), {t, -Infinity, Infinity})", //
        "Pi/5");
    check("Integrate(Sinc(2*t), t)", //
        "SinIntegral(2*t)/2");
  }

  @Test
  public void testNDSolveAndEquations() {
    check("y(2.0) /. First(NDSolve({y'(x) == -y(x) && y(0) == 3}, y, {x, 0, 2}))", //
        "0.406006");
  }

  @Test
  public void testNMinimizeRangeSpecs() {
    // {x, a, b} is the region where the search starts, not a constraint
    check("x /. Last(NMinimize((x - 2)^2, {{x, 3, 6}}))", //
        "2.0");
    check("NMinimize((x + 1)^2 + (y - 3)^2, {{x, 0, 2}, {y, -2, 1}})", //
        "{0.0,{x->-1.0,y->3.0}}");
  }

  @Test
  public void testConjugateOfErrorFunctions() {
    check("Conjugate({Erf(z), Erfc(3 - I), Undefined})", //
        "{Erf(Conjugate(z)),Erfc(3+I),Undefined}");
  }

  @Test
  public void testHypergeometricSpecialParameters() {
    check("Hypergeometric1F1(1, 1/2, w)", //
        "1+E^w*Sqrt(Pi)*Sqrt(w)*Erf(Sqrt(w))");
    check("Hypergeometric1F1(-2, c, w)", //
        "1+(-2*w)/c+w^2/(c*(1+c))");
    check("Hypergeometric1F1(-4, -3, w)", //
        "ComplexInfinity");
    check("HypergeometricU(1, c, w)", //
        "E^w*w^(1-c)*Gamma(-1+c,w)");
    check("HypergeometricU(1/2, 1, w)", //
        "(E^(w/2)*BesselK(0,w/2))/Sqrt(Pi)");
    check("HypergeometricU(1.0, 1, w)", //
        "HypergeometricU(1.0,1,w)");
  }

  @Test
  public void testJacobiSCAtHalfOfPeriod() {
    check("JacobiSC(EllipticK(q)/2, q)", //
        "1/(1-q)^(1/4)");
    check("JacobiSC(I*EllipticK(1 - q)/2, q)", //
        "I/Sqrt(1+Sqrt(q))");
    check("JacobiSC(EllipticK(q)/2, r)", //
        "JacobiSC(EllipticK(q)/2,r)");
  }

  @Test
  public void testSphericalBesselAndWhittakerAtZero() {
    check("{SphericalBesselJ(0, w), SphericalBesselJ(0, 0), SphericalBesselY(3, 0)}", //
        "{Sinc(w),1,ComplexInfinity}");
    check("{WhittakerM(k, 1/4, 0), WhittakerM(k, -3, 0), WhittakerM(k, m, 0)}", //
        "{0,ComplexInfinity,WhittakerM(k,m,0)}");
    check("{WhittakerW(k, 1/5, 0), WhittakerW(k, 3, 0)}", //
        "{0,WhittakerW(k,3,0)}");
  }
}
