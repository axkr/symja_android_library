package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals by the substitution <code>t = p(x)^(1/n)</code> for a polynomial <code>p</code> whose
 * derivative is a factor of the integrand, and for a linear <code>p</code> with a large
 * <code>n</code>.
 */
public class PolynomialRadicalSubstitutionTest extends ExprEvaluatorTestCase {

  /** The derivative of the antiderivative at two points, and whether the integral is solved. */
  private void checkIntegral(String integrand) {
    check("f=" + integrand + "; r=Integrate(f, x); {FreeQ(r, Integrate), "
        + "Chop(N((D(r,x)-f) /. {{x->6/5},{x->23/10}}, 30), 10^(-15))}", //
        "{True,{0,0}}");
  }

  @Test
  public void testRootOfBinomial() {
    // one RootSum over the 13 roots instead of 13 logarithms and arctangents
    check("Integrate(1/(x*(x^5+3)^(1/13)), x)", //
        "RootSum(-3+#1^13&,Log((3+x^5)^(1/13)-#1)/#1&)/5");
    check("Integrate((x^4-2)^(3/20)/x, x)", //
        "5/3*(-2+x^4)^(3/20)-RootSum(2+#1^20&,Log((-2+x^4)^(1/20)-#1)/#1^17&)/2");
    checkIntegral("1/(x*(x^5+3)^(1/13))");
    checkIntegral("(x^4-2)^(3/20)/x");
    checkIntegral("(2+5*x^3)^(4/7)/x^4");
    checkIntegral("1/(x*(4*x^3-3)^(2/9))");
  }

  @Test
  public void testRootOfLinearFunction() {
    check("Integrate((x+3)^(1/60)/x, x)", //
        "60*(3+x)^(1/60)+3*RootSum(-3+#1^60&,Log((3+x)^(1/60)-#1)/#1^59&)");
    // up to index 12 the logarithms and arctangents are written out
    check("r=Integrate(1/(x*(2*x+5)^(1/9)), x); {FreeQ(r, RootSum), FreeQ(r, Integrate)}", //
        "{True,True}");
    check("Chop((r/.x->2.5)-(r/.x->1.5)-NIntegrate(1/(x*(2*x+5)^(1/9)), {x,1.5,2.5}), 10^(-8))", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testImproper() {
    // the limit at infinity of the logarithms of a linear root, and of a RootSum
    check("Chop(N(Integrate(1/(x*(x+2)^(1/10)), {x,1,Infinity}))"
        + "-NIntegrate(1/(x*(x+2)^(1/10)), {x,1,Infinity}), 10^(-7))", //
        "0");
    check("Chop(N(Integrate(1/(x*(x^3+4)^(1/8)), {x,1,Infinity}))"
        + "-NIntegrate(1/(x*(x^3+4)^(1/8)), {x,1,Infinity}), 10^(-7))", //
        "0");
    check("Chop(N(Integrate(1/(x*(x+5)^(1/14)), {x,1,Infinity}))"
        + "-NIntegrate(1/(x*(x+5)^(1/14)), {x,1,Infinity}), 10^(-7))", //
        "0");
  }

  @Test
  public void testLimitOfLogarithmsOfRoots() {
    // the leading terms cancel: the limit is 0 without a series expansion
    check("Limit(Log(4+(3+x)^(1/6)+(3+x)^(1/3))-Log(7-(3+x)^(1/6)+(3+x)^(1/3)), x->Infinity)", //
        "0");
    check("Limit(Sqrt(3)*Log(5+Sqrt(2)*(x+1)^(1/10)+(x+1)^(1/5))"
        + "-Sqrt(3)*Log(2-Sqrt(2)*(x+1)^(1/10)+(x+1)^(1/5)), x->Infinity)", //
        "0");
    // the coefficients of the logarithms add up to 0 when they are expanded
    check("Limit((1+Sqrt(7))*Log(3+x)+(1-Sqrt(7))*Log(4*x+1)-2*Log(x+9), x->Infinity)", //
        "Log(4)-Sqrt(7)*Log(4)");
    // the value on the branch cut of ArcTanh
    check("Limit(ArcTanh(Sqrt(3)*(x+4)^(1/3)), x->Infinity)", //
        "-I*1/2*Pi");
    check("Limit(2*x+ArcTanh(3*x)-Sqrt(4*x^2+x), x->Infinity)", //
        "-1/4-I*1/2*Pi");
    // a leading term of the order x^2 which cancels says nothing about the limit
    check("Limit(x^2*(Log(1+1/x)-1/x), x->Infinity)", //
        "-1/2");
  }

  @Test
  public void testRealRootsInOneRadical() {
    // quadratic in one radical, with irrational coefficients
    check("Solve((x-1)^(1/3)+Sqrt(5)*(x-1)^(1/6)+Pi==0, x, Reals)", //
        "{}");
    check("Solve((x-1)^(1/3)-Sqrt(2)*(x-1)^(1/6)+Pi==0, x, Reals)", //
        "{}");
    check("Solve((x-1)^(1/3)-Pi*(x-1)^(1/6)+2==0, x, Reals)", //
        "{{x->1+(Pi/2-Sqrt(-8+Pi^2)/2)^6},{x->1+(Pi/2+Sqrt(-8+Pi^2)/2)^6}}");
    // only one of the two roots isn't negative
    check("Solve((x-1)^(1/3)-Pi*(x-1)^(1/6)-2==0, x, Reals)", //
        "{{x->1+(Pi/2+Sqrt(8+Pi^2)/2)^6}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRootOfLinearFunctionDerivative() {
    checkIntegral("(x+3)^(1/60)/x");
    checkIntegral("1/(x^2*(2*x+5)^(4/9))");
    checkIntegral("1/(x^(1/15)+x^(1/5)+2)");
  }

  @Test
  public void testRootOfPolynomial() {
    check("Integrate((2*x+3)/(x^2+3*x+4+Sqrt(x^2+3*x+4)), x)", //
        "2*Log(1+Sqrt(4+3*x+x^2))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRootOfPolynomialDerivative() {
    checkIntegral("(2*x+3)/((x^2+3*x+7)*(x^2+3*x+4)^(1/3))");
    checkIntegral("(3*x^2+2)/((x^3+2*x+5)*(x^3+2*x+1)^(1/4))");
    checkIntegral("(4*x^3-1)/(2*Sqrt(x^4-x+3)-(x^4-x+3)^2)");
    checkIntegral("(2*x+1)/(2+(x^2+x)^(1/3)+(x^2+x)^(1/2))");
  }

  @Test
  public void testSymbolicCoefficient() {
    check("f=(2*x+a)/((x^2+a*x+3)^(1/3)+2); r=Integrate(f, x)", //
        "-6*(3+a*x+x^2)^(1/3)+3/2*(3+a*x+x^2)^(2/3)+12*Log(2+(3+a*x+x^2)^(1/3))");
    check("Simplify(D(r, x)-f)", //
        "0");
  }

  @Test
  public void testRootSumTooLarge() {
    // the substituted denominator of degree 142 isn't factored
    check("r=Integrate((x+2)^(1/71)/(x^2+3), x); {FreeQ(r, Integrate), FreeQ(r, RootSum)}", //
        "{True,True}");
    // and a large power isn't expanded
    check("Integrate(x^150/(x+1)^(1/50), x, Method->\"RadicalSubstitution\")", //
        "Integrate(x^150/(1+x)^(1/50),x,Method->RadicalSubstitution)");
  }

  @Test
  public void testLargeFractionalExponent() {
    // the powers of the root, which cancel for a small 2+x, aren't written out
    check("r=Integrate((2+x)^(331/13)/(x-1), x); {FreeQ(r, Integrate), LeafCount(r)<50}", //
        "{True,True}");
    check("Abs(N(Integrate((2+x)^(331/13)/(x-1), {x,-2,-1}))"
        + "/NIntegrate((2+x)^(331/13)/(x-1), {x,-2,-1})-1)<10^(-8)", //
        "True");
    check("Abs(N(Integrate((1+x)^(305/7)/(x-4), {x,0,1}))"
        + "/NIntegrate((1+x)^(305/7)/(x-4), {x,0,1})-1)<10^(-8)", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteWithNegativeRadicand() {
    for (String[] integral : new String[][] { //
        {"(2+x)^(1/13)/(3+x^2)", "{x,-5,1}"}, //
        {"(2+x)^(1/13)/(3+x^2)", "{x,-5,-2}"}, //
        {"(1-x)^(3/17)/(x^2+x+5)", "{x,0,4}"}, //
        {"x^4*(2+x^5)^(1/13)/(9+x^5)^2", "{x,-3/2,1}"}}) {
      check("r=Integrate(" + integral[0] + ", " + integral[1] + "); {FreeQ(r, Integrate), "
          + "Chop(N(r)-NIntegrate(" + integral[0] + ", " + integral[1] + "), 10^(-7))}", //
          "{True,0}");
    }
  }

  @Test
  public void testDefinite() {
    check("Chop(N(Integrate(1/(x*(x^5+3)^(1/13)), {x,1,3}), 25)"
        + "-NIntegrate(1/(x*(x^5+3)^(1/13)), {x,1,3}), 10^(-8))", //
        "0");
    check("Chop(N(Integrate((2*x+1)/((x^2+x+5)*(x^2+x+1)^(1/8)), {x,-3,2}), 25)"
        + "-NIntegrate((2*x+1)/((x^2+x+5)*(x^2+x+1)^(1/8)), {x,-3,2}), 10^(-8))", //
        "0");
  }

  @Test
  public void testMethodOption() {
    check("Integrate((2*x+3)/(1+Sqrt(x^2+3*x+4)), x, Method->\"PolynomialRadicals\")", //
        "2*Sqrt(4+3*x+x^2)-2*Log(1+Sqrt(4+3*x+x^2))");
    // the derivative of the radicand isn't a factor
    check("Integrate(1/(1+Sqrt(x^2+3*x+4)), x, Method->\"PolynomialRadicals\")", //
        "Integrate(1/(1+Sqrt(4+3*x+x^2)),x,Method->PolynomialRadicals)");
    // two different radicands
    check("Integrate((2*x+3)/(Sqrt(x^2+3*x+4)+Sqrt(x^2+3*x+5)), x, Method->\"PolynomialRadicals\")", //
        "Integrate((3+2*x)/(Sqrt(4+3*x+x^2)+Sqrt(5+3*x+x^2)),x,Method->PolynomialRadica"
            + "ls)");
  }
}
