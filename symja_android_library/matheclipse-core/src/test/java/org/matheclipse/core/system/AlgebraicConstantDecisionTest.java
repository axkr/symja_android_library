package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Exact decisions on algebraic constants in Simplify: trigonometric functions of rational
 * multiples of Pi, computed in a cyclotomic field, and polynomials in a <code>Root</code> object;
 * and logarithms of reciprocal squares, which only cancel for a real argument.
 */
public class AlgebraicConstantDecisionTest extends ExprEvaluatorTestCase {

  @Test
  public void testRationalAngleTrigConstants() {
    // Cos(2*Pi/9), Cos(4*Pi/9) and Cos(8*Pi/9) are the roots of 8*t^3-6*t+1
    check("Simplify(Cos(2*Pi/9)+Cos(4*Pi/9)+Cos(8*Pi/9))", //
        "0");
    check("Simplify(8*y*Cos(2*Pi/9)*Cos(4*Pi/9)*Cos(8*Pi/9))", //
        "-y");
    check("Simplify(Cos(2*Pi/13)+Cos(4*Pi/13)+Cos(6*Pi/13)+Cos(8*Pi/13)+Cos(10*Pi/13)"
        + "+Cos(12*Pi/13))", //
        "-1/2");
    check("Simplify(Tan(Pi/7)^2+Tan(2*Pi/7)^2+Tan(3*Pi/7)^2)", //
        "21");
    // de Moivre with I
    check("Simplify((Cos(Pi/9)+I*Sin(Pi/9))^9)", //
        "-1");
    // a constant which isn't rational keeps its trigonometric functions
    check("Simplify(Cos(Pi/7)+Cos(2*Pi/7))", //
        "Cos(Pi/7)+Cos(2/7*Pi)");
    check("Simplify(Cos(Pi/7)+Sin(w))", //
        "Cos(Pi/7)+Sin(w)");
    check("MinimalPolynomial(Cos(2*Pi/9)+Cos(4*Pi/9)+Cos(8*Pi/9)+1/3,t)", //
        "-1+3*t");
    check("Simplify(Sec(Pi/7)-2+Sec(3*Pi/7)-Sec(2*Pi/7))", //
        "2");
  }

  @Test
  public void testRationalAngleMinimalPolynomial() {
    // the product over the 6 distinct conjugates in the field of the 52nd roots of unity
    check("MinimalPolynomial(Cos(Pi/13)+Cos(3*Pi/13)*Cos(5*Pi/13),t)", //
        "689+4108*t+6032*t^2-3328*t^3-9984*t^4+4096*t^6");
    // 2-Sqrt(3)
    check("MinimalPolynomial(Tan(Pi/12),t)", //
        "1-4*t+t^2");
    check("MinimalPolynomial(Cos(2*Pi/7),t)", //
        "-1-4*t+4*t^2+8*t^3");
    // 29 distinct conjugates in the field of the 118th roots of unity
    check("Exponent(MinimalPolynomial(Cos(Pi/59),t),t)", //
        "29");
  }

  @Test
  public void testRootEliminationDegreeBound() {
    // the product 49 of the degrees is above the bound of the elimination: the sum stays
    check("MinimalPolynomial(Root(#^7-#-1&,1)+Root(#^7-#-2&,1),t)", //
        "MinimalPolynomial(Root(-2-#1+#1^7&,1,0)+Root(-1-#1+#1^7&,1,0),t)");
    check("Simplify(Root(#^7-#-1&,1)+Root(#^7-#-2&,1)+1)", //
        "1+Root(-2-#1+#1^7&,1,0)+Root(-1-#1+#1^7&,1,0)");
  }

  @Test
  public void testRootConstants() {
    check("Simplify((y+2)*(Root(#^3-4*#+1&,2)^3-4*Root(#^3-4*#+1&,2)+1))", //
        "0");
    check("RootReduce(Root(#^3-4*#+1&,1)^3-4*Root(#^3-4*#+1&,1))", //
        "-1");
    check("RootReduce(Root(#^3-4*#+1&,1)^2)", //
        "Root(-1+16*#1-8*#1^2+#1^3&,3,0)");
    // two roots of one polynomial: their sum is minus the third root
    check("RootReduce(Root(#^3-4*#+1&,2)+Root(#^3-4*#+1&,3))", //
        "Root(-1-4*#1+#1^3&,3,0)");
    check("RootReduce(Root(#^3-5&,1)-5^(1/3))", //
        "0");
    check("MinimalPolynomial(Root(#^3-5&,1)+Sqrt(2),t)", //
        "17-60*t+12*t^2-10*t^3-6*t^4+t^6");
  }

  @Test
  public void testRootOfReduciblePolynomial() {
    // the real roots 2^(1/3) < 3^(1/3) of (#^3-2)*(#^3-3)
    check("Root(#^6-5*#^3+6&,2)", //
        "Root(-3+#1^3&,1,0)");
    check("Root(#^6-5*#^3+6&,1)", //
        "Root(-2+#1^3&,1,0)");
    // a binomial stays a Root object
    check("Root(#^3-5&,1)", //
        "Root(-5+#1^3&,1,0)");
  }

  @Test
  public void testRootSumToRadicals() {
    // the sum over the roots with multiplicity: 1, 1 and -2
    check("ToRadicals(RootSum((#-1)^2*(#+2)&,#^2&))", //
        "6");
    // the logarithmic derivative of v^4+1
    check("ToRadicals(1+RootSum(#^4+1&,1/(v-#)&))", //
        "1+(4*v^3)/(1+v^4)");
    check("Chop(N(ToRadicals(RootSum(#^3+5&,#^2*Log(v-#)&))-RootSum(#^3+5&,#^2*Log(v-#)&)/.v->3/10))", //
        "0");
    // a root without a radical form keeps the RootSum
    check("ToRadicals(RootSum(#^5-#+3&,Log(v-#)&))", //
        "RootSum(#1^5-#1+3&,Log(v-#1)&)");
  }

  @Test
  public void testLogOfReciprocalSquareNeedsRealArgument() {
    // Log(Csc(w)^2) == -Log(Sin(w)^2) fails where Sin(w)^2 is a negative real
    check("Simplify(Log(Csc(w)^2)+Log(Sin(w)^2))", //
        "Log(Csc(w)^2)+Log(Sin(w)^2)");
    check("Simplify(Log(Csc(w)^2)+Log(Sin(w)^2),Element(w,Reals))", //
        "0");
    check("Simplify(Log(Sech(3*w)^2)+Log(Cosh(3*w)^2),w>0)", //
        "0");
    check("Simplify(Log(v^4)+Log(1/v^4),Element(v,Reals))", //
        "0");
  }

  @Test
  public void testPolynomialExtendedGCDOfAConstant() {
    check("PolynomialExtendedGCD(3,x^2+1,x)", //
        "{1,{1/3,0}}");
    check("PolynomialExtendedGCD(x^2+1,3,x)", //
        "{1,{0,1/3}}");
    // the inverse at the first argument if both are constants
    check("PolynomialExtendedGCD(5,7,x)", //
        "{1,{1/5,0}}");
    // the gcd is monic
    check("PolynomialExtendedGCD(0,2*x^2+2,x)", //
        "{1+x^2,{0,1/2}}");
  }
}
