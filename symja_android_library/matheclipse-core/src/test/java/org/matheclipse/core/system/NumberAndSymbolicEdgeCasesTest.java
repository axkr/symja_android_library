package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Number theoretic functions, transforms and equations at special or symbolic arguments.
 */
public class NumberAndSymbolicEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testNumberTheory() {
    check("MultiplicativeOrder(3,7,6)", //
        "3");
    check("GCD(5/2+I,6)", //
        "1/2");
    check("LCM(5/2+I,6)", //
        "30+I*12");
    check("RomanNumeral(-14)", //
        "XIV");
    check("RomanNumeral(5012)", //
        "MMMMMXII");
    check("FiniteGroupCount(0)", //
        "0");
    check("Mod(7,Infinity)", //
        "7");
    check("Mod(-7,Infinity)", //
        "-7");
    check("Quotient(E,I,1)", //
        "-I*2");
    check("QFactorial(-3,q)", //
        "ComplexInfinity");
    check("EllipticNomeQ(3)", //
        "E^((-Pi*EllipticK(-2))/EllipticK(3))");
    check("RiemannR(2.5+I)", //
        "1.80439+I*0.45783");
    check("MittagLefflerE(0,3,z)", //
        "1/(2*(1-z))");
    check("CharacterName(\"b\",\"LongName\")", //
        "LatinSmallLetterB");
    check("HermiteDecomposition({{1/2,1/3},{1,1/4}})", //
        "{{{1,0},{2,-1}},{{1/2,1/3},{0,5/12}}}");
    check("Decompose(t^4+2*t^2+5)", //
        "{5+2*t+t^2,t^2}");
    check("SumConvergence(0,k)", //
        "True");
    check("Between(3,{})", //
        "False");
    check("EqualTo(4)[4,4]", //
        "True");
    check("UnequalTo(4)[3,5]", //
        "True");
  }

  @Test
  public void testDirichletConvolve() {
    check("DirichletConvolve(1,3*n,n,m)", //
        "3*DivisorSigma(1,m)");
    check("DirichletConvolve(MoebiusMu(n),1,n,m)", //
        "KroneckerDelta(1-m)");
    check("DirichletConvolve(1,g(n),n,m)", //
        "DivisorSum(m,g(#1)&)");
  }

  @Test
  public void testContinuedFractionToInfinity() {
    check("ContinuedFractionK(1,3,{k,1,Infinity})", //
        "1/2*(-3+Sqrt(13))");
    check("ContinuedFractionK(1,b,{k,1,Infinity})", //
        "2/(b+Sqrt(4+b^2))");
    check("ContinuedFractionK(c,b,{k,1,Infinity})", //
        "(2*c)/(b+Sqrt(b^2+4*c))");
    check("ContinuedFractionK(0,b,{k,1,Infinity})", //
        "0");
    check("ContinuedFractionK(-1,-3,{k,1,Infinity})", //
        "1/2*(3-Sqrt(5))");
    check("ContinuedFractionK(3,-2,{k,1,Infinity})", //
        "-1");
    // The continued fraction ContinuedFractionK(-1,1,{k,1,Infinity}) does not converge.
    check("ContinuedFractionK(-1,1,{k,1,Infinity})", //
        "ContinuedFractionK(-1,1,{k,1,Infinity})");
  }

  @Test
  public void testNumericValueOfHeldExpressions() {
    check("N(Hold(2+3))", //
        "Hold(2.0+3.0)");
    check("N(Hold(Cos(2)))", //
        "Hold(Cos(2.0))");
    check("N(HoldForm(4*Pi))", //
        "4.0*3.14159");
    check("N(Hold(w[2,3]))", //
        "Hold(w(2.0,3.0))");
  }

  @Test
  public void testRootOfNoPolynomial() {
  }

  @Test
  public void testRecurrenceBeforeTheInitialValue() {
    check("RecurrenceTable({a(n+1)==3*a(n),a(2)==1},a,{n,0,4})", //
        "{1/9,1/3,1,3,9}");
    check("RecurrenceTable({b(n+2)==b(n+1)+2*b(n),b(1)==1,b(2)==3},b,{n,-1,4})", //
        "{0,1,1,3,5,11}");
  }

  @Test
  public void testBooleanTerms() {
    check("BooleanMaxterms({{4,3}},{u,v})", //
        "!u||v");
    check("BooleanMinterms(-1,{u,v})", //
        "u&&v");
    check("BooleanFunction(5,0)", //
        "True&");
  }

  @Test
  public void testIntervals() {
    check("Csc(Interval({0,1/2}))", //
        "Interval({Csc(1/2),Infinity})");
    check("Cot(Interval({0,2}))", //
        "Interval({Cot(2),Infinity})");
    check("Cot(Interval({-1,0}))", //
        "Interval({-Infinity,-Cot(1)})");
  }
}
