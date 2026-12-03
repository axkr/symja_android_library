package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Simplify of <code>D(F,x) - f</code> for an antiderivative <code>F</code> written with special
 * functions: the derivative brings in a second member of a family, or a form the antiderivative
 * doesn't use, and the residual is zero only through an identity between them.
 */
public class SimplifyAntiderivativeResidualTest extends ExprEvaluatorTestCase {

  @Test
  public void testHypergeometricBetaFamilyDerivative() {
    // D(F(a,b;b+1;z),z) == b*((1-z)^(-a) - F(a,b;b+1;z))/z, so the derivative of
    // x^2*F(1/3,2/5;7/5;-x^5) is elementary
    check("Simplify(D(x^2*Hypergeometric2F1(1/3,2/5,7/5,-x^5),x))", //
        "(2*x)/(1+x^5)^(1/3)");
    // the same function written as a generalized hypergeometric function
    check("Simplify(D(x^3*HypergeometricPFQ({1/4,3/5},{8/5},x^5),x))", //
        "(3*x^2)/(1-x^5)^(1/4)");
    // a residual which isn't zero stays
    check("Simplify(D(x^2*Hypergeometric2F1(1/3,2/5,7/5,-x^5),x)-2*x/(1+x^5)^(1/3)+x/10^6)", //
        "x/1000000");
  }

  @Test
  public void testHypergeometricBetaFamilyDerivativeAtZero() {
    // D keeps the form which is regular at w == 0, so values, limits and series there exist
    check("D(Hypergeometric2F1(p,q,q+1,w),w)", //
        "(p*q*Hypergeometric2F1(1+p,1+q,2+q,w))/(1+q)");
    check("D(Hypergeometric2F1(1/5,3/4,7/4,w),w)/.w->0", //
        "3/35");
    check("Series(Hypergeometric2F1(1/5,3/4,7/4,w),{w,0,2})", //
        "1+3/35*w+9/275*w^2+O(w)^3");
  }

  @Test
  public void testHypergeometricBetaFamilyRelations() {
    // F(c+1,d+1;d+2;w) == (d+1)*((1-w)^(-c) - F(c,d;d+1;w))/(c*w)
    check("Simplify(Hypergeometric2F1(c+1,d+1,d+2,w)*c*w/(d+1)+Hypergeometric2F1(c,d,d+1,w))", //
        "(1-w)^(-c)");
    // the members are only rewritten if the result is simpler
    check("Simplify(Hypergeometric2F1(a+2,b,b+1,z)-Hypergeometric2F1(a+1,b,b+1,z))", //
        "-Hypergeometric2F1(1+a,b,1+b,z)+Hypergeometric2F1(2+a,b,1+b,z)");
    // b differs by a non-integer: no relation
    check("Simplify(Hypergeometric2F1(1/3,2/3,5/3,y)+Hypergeometric2F1(1/2,2/3,5/3,y))", //
        "Hypergeometric2F1(1/3,2/3,5/3,y)+Hypergeometric2F1(1/2,2/3,5/3,y)");
    // offsets far beyond the span of the relations: no relation is used
    check("e=Hypergeometric2F1(u,v,v+1,w)+Hypergeometric2F1(u+2000000000,v+2000000000,v+2000000001,w)" //
        + "+Hypergeometric2F1(u-2000000000,v-2000000000,v-1999999999,w);Simplify(e)===e", //
        "True");
  }

  @Test
  public void testInverseHyperbolicFunctionsAsLogarithms() {
    check("Simplify(y*Sqrt(3+y)*(ArcSinh(2*y)-Log(2*y+Sqrt(1+4*y^2))))", //
        "0");
    check("Simplify((ArcTanh(y/2)+(Log(2-y)-Log(2+y))/2)/y)", //
        "0");
    check("Simplify(ArcCosh(y)-Log(y+Sqrt(y-1)*Sqrt(y+1)))", //
        "0");
    // a sum without a cancellation keeps its functions
    check("Simplify(ArcTanh(y)+Log(y))", //
        "ArcTanh(y)+Log(y)");
  }

  @Test
  public void testSincBesideASine() {
    check("Simplify(Sinc(3*y)-Sin(3*y)/(3*y))", //
        "0");
    check("Simplify(D(SinIntegral(y)+Log(1+y),y)-Sin(y)/y)", //
        "1/(1+y)");
    // Sinc(u)*Cos(u) == Sin(2*u)/(2*u) needs the double-angle expansion
    check("Simplify(Sinc(5*w)*Cos(5*w)-Sin(10*w)/(10*w)+w)", //
        "w");
    // Sinc beside an unrelated trigonometric function stays
    check("Simplify(Sinc(w)+Cos(w))", //
        "Cos(w)+Sinc(w)");
  }

  @Test
  public void testGammaQuotientInAProduct() {
    // Gamma(5/4) == Gamma(1/4)/4
    check("Simplify(y^2*(5-3*Gamma(1/4)/(4*Gamma(5/4)))+7)", //
        "7+2*y^2");
    // a factor of a product with the variable
    check("Simplify(y*Gamma(1/3)/Gamma(4/3))", //
        "3*y");
    check("Simplify(y*Gamma(1/3))", //
        "y*Gamma(1/3)");
  }

  @Test
  public void testRootOfASumWithContent() {
    // (5+5*y^3)^(1/3) == 5^(1/3)*(1+y^3)^(1/3) for every complex y, and Gamma(5/3) == 2/3*Gamma(2/3)
    check("Simplify(y^2*(-1/(5+5*y^3)^(1/3)+2*Gamma(2/3)/(3*5^(1/3)*(1+y^3)^(1/3)*Gamma(5/3))))", //
        "0");
    check("Simplify((6+6*y^2)^(1/4)-6^(1/4)*(1+y^2)^(1/4))", //
        "0");
  }
}
