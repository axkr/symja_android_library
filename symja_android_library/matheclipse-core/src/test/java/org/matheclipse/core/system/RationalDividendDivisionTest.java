package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Polynomial division of a rational function by a polynomial, and <code>Indexed</code> of a list.
 */
public class RationalDividendDivisionTest extends ExprEvaluatorTestCase {

  @Test
  public void testRationalDividend() {
    check("PolynomialQuotient((x^4+2)/(x-1), x^2+x+1, x)", //
        "(1-x+x^2)/(-1+x)");
    check("PolynomialRemainder((x^4+2)/(x-1), x^2+x+1, x)", //
        "-1-x");
    check("PolynomialQuotientRemainder(1/x^2+x, x-2, x)", //
        "{(-2-x+4*x^2)/(4*x^2),9/4}");
    check("PolynomialQuotientRemainder(x/(x+1), x+1, x)", //
        "{x/(1+x)^2,0}");
    check("PolynomialRemainder(1/(x^2+1), x^2+1, x)", //
        "0");
    // inexact coefficients give an inexact result
    check("PolynomialQuotientRemainder(0.5/x+x, x-2, x)", //
        "{(0.25*(-1.0+4.0*x))/x,2.25}");
  }

  @Test
  public void testPolynomialDivisionRationalDividend() {
    // p = N/Q divided by d: remainder N*Q^(-1) mod d, quotient (p - remainder)/d
    check("PolynomialQuotientRemainder((x^4+2)/x, x^2+1, x)", //
        "{(2+x^2)/x,-3*x}");
    check("PolynomialQuotient((x^4+2)/x, x^2+1, x)", //
        "(2+x^2)/x");
    check("PolynomialRemainder((x^4+2)/x, x^2+1, x)", //
        "-3*x");
    check("PolynomialQuotientRemainder((x^5+3*x^2+2*x+1)/x^2, x+1, x)", //
        "{(1+x+x^2-x^3+x^4)/x^2,1}");
    check("PolynomialQuotientRemainder((1+a*x)/(b+x), x^2+1, x)", //
        "{(1-a*b)/((1+b^2)*(b+x)),(a+b)/(1+b^2)+((-1+a*b)*x)/(1+b^2)}");
    check("PolynomialQuotientRemainder((x+3)/(x+1), a, x)", //
        "{(3+x)/(a*(1+x)),0}");
    // denominator and divisor share a factor
    check("PolynomialQuotientRemainder(1/x, x, x)", //
        "{1/x^2,0}");
    check("PolynomialQuotientRemainder((x+3)/(x+y), x^2+x*y, x)", //
        "{1/(x^2+2*x*y+y^2),3/(x+y)}");
    check("PolynomialQuotientRemainder(1/x^2, x^3, x)", //
        "{0,1/x^2}");
    check("PolynomialRemainder((x+5)/(x^2*(x-1)), x^3+x^2, x)", //
        "-2/x^2");
    // p == quotient*d + remainder
    check("chk(p_, d_) := With({qr = PolynomialQuotientRemainder(p, d, x)}, "
        + "Together(qr[[1]]*d + qr[[2]] - p))", //
        "");
    check("{chk((x^4+2)/x, x^2+1), chk((1+a*x)/(b+x), x^2+1), chk((x+3)/(x+y), x^2+x*y), "
        + "chk((r+s*x+t*x^2)/(u+v*x), a+b*x+c*x^2), chk(1/(x*(x+1)), x*(x+2))}", //
        "{0,0,0,0,0}");
    check("PolynomialQuotient((x+3.0)/(x+1), x^2+1, x)", //
        "1/(1.0+x)");
    // unchanged: divisor 0, no rational function
    check("PolynomialQuotient((x+3)/(x+1), 0, x)", //
        "PolynomialQuotient((3+x)/(1+x),0,x)");
    check("PolynomialQuotientRemainder(Sqrt(x)+x^2, x+1, x)", //
        "PolynomialQuotientRemainder(Sqrt(x)+x^2,1+x,x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRationalTimesQuadraticPower() {
    // Rubi divides (g+h*x)^m*Pq with m<0 by the quadratic
    check("Integrate((1+2*x+3*x^2)/((2+x)*(1+x+x^2)^(3/2)), x)", //
        "2/3*(-1-2*x)/Sqrt(1+x+x^2)+Sqrt(3)*ArcTanh((Sqrt(3)*x)/(2*Sqrt(1+x+x^2)))");
    check("Simplify(D(%, x) - (1+2*x+3*x^2)/((2+x)*(1+x+x^2)^(3/2)))", //
        "0");
  }

  @Test
  public void testIndexedOfList() {
    check("Indexed({p,q,r},{2,1})", //
        "Indexed(q,{1})");
    check("Indexed({{p,q},{r,w}},{2,-1})", //
        "w");
    check("TeXForm(Indexed(z,{3,k}))", //
        "z_{3\\, k}");
    check("TeXForm(Indexed(z,{1}))", //
        "z_1");
    check("TeXForm(Indexed(z,{12}))", //
        "z_{12}");
    // only a symbol gets a subscript
    check("TeXForm(Indexed(z^3,{2}))", //
        "\\text{Indexed}({z}^{3},\\{2\\})");
    check("Indexed({{p,q},{r,w}},{1,All})", //
        "Indexed({p,q},{All})");
    // an index which isn't a nonzero integer, a missing part, an association
    check("Indexed({p,q,r},{0})", //
        "Indexed({p,q,r},{0})");
    check("Indexed({p,q,r},{2.5})", //
        "Indexed({p,q,r},{2.5})");
    check("Indexed({p,q,r},{4})", //
        "Indexed({p,q,r},{4})");
    check("Indexed(<|a->p,b->q|>,{1})", //
        "Indexed(<|a->p,b->q|>,{1})");
  }

}
