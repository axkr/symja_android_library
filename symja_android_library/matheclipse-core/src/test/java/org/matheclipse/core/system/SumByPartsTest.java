package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Sum</code> of a polynomial times <code>PolyGamma(m, k)</code> or
 * <code>HarmonicNumber(k, r)</code> by summation by parts. Each closed form is compared with the
 * explicit sums for a few upper bounds.
 */
public class SumByPartsTest extends ExprEvaluatorTestCase {

  /**
   * <code>Sum(term, {k, from, m})</code> gives <code>expected</code>, and the explicit sums for
   * <code>m = from, ..., from + 4</code> agree with it.
   */
  private void checkSum(String term, int from, String expected) {
    check("Sum(" + term + ", {k," + from + ",m})", //
        expected);
    check("Table(Expand(FunctionExpand(((" + expected + ") /. m->mm) - Sum(" + term + ", {k," + from
        + ",mm}))), {mm," + from + "," + (from + 4) + "})", //
        "{0,0,0,0,0}");
  }

  @Test
  public void testPolyGammaDefinite() {
    checkSum("k^4*PolyGamma(0,k)", 1, //
        "1/1800*m*(-28-525*m-770*m^2-405*m^3-72*m^4)+1/30*m*(1+m)*(1+2*m)*(-1+3*m+3*m^2)*PolyGamma(\n"
            + "0,1+m)");
    checkSum("k^2*PolyGamma(2,k)", 1, //
        "-2/3*m-HarmonicNumber(m)-HarmonicNumber(m,2)/3+1/6*m*(1+m)*(1+2*m)*PolyGamma(2,1+m)");
    checkSum("(k-2)*PolyGamma(0,k)", 4, //
        "1/4*(-26-3*m-m^2)+6*HarmonicNumber(m)+1/2*(-3+m)*(4+m)*PolyGamma(0,1+m)-2*(1/2*(-\n"
            + "5-2*m)+3*HarmonicNumber(m)+(-3+m)*PolyGamma(0,1+m))");
  }

  @Test
  public void testHarmonicNumberDefinite() {
    checkSum("k*HarmonicNumber(k,3)", 1, //
        "-HarmonicNumber(m)/2+HarmonicNumber(m,2)/2+1/2*m*(1+m)*HarmonicNumber(m,3)");
    checkSum("k^3*HarmonicNumber(k)", 0, //
        "1/48*(1-m)*m*(1+m)*(-2+3*m)+1/4*m^2*(1+m)^2*HarmonicNumber(m)");
  }

  @Test
  public void testShiftedArgument() {
    checkSum("k^3*PolyGamma(0,k+2)", 1, //
        "(m*(52+36*m-7*m^2-11*m^3-5*m^4-m^5))/(16*(1+m)*(2+m))-HarmonicNumber(m)+1/4*m^2*(\n"
            + "1+m)^2*PolyGamma(0,3+m)");
    checkSum("k*PolyGamma(1,k-1)", 2, //
        "(-3-m+m^2)/(2*m)+3/2*HarmonicNumber(m)+1/2*(-1+m)*(2+m)*PolyGamma(1,m)");
    checkSum("(k+1)*HarmonicNumber(k+3)", 0, //
        "1/2*(-11-2*m)+1/4*(11-m)*(4+m)-3*HarmonicNumber(3+m)+(1+m)*HarmonicNumber(3+m)+1/\n"
            + "2*m*(1+m)*HarmonicNumber(3+m)");
    // PolyGamma(0,0) is a pole
    check("Sum(k*PolyGamma(0,k-1), {k,1,m})", //
        "Sum(k*PolyGamma(0,-1+k),{k,1,m})");
  }

  @Test
  public void testIndefiniteHarmonicNumber() {
    // F(j) with F(j+1)-F(j) == f(j) and F(1) == 0, written with HarmonicNumber(j)
    check("Sum(j^2*HarmonicNumber(j), j)", //
        "1/36*(1-j)*j*(1+4*j)+1/6*(-1+j)*j*(-1+2*j)*HarmonicNumber(j)");
    check("Table(Expand((Sum(j^2*HarmonicNumber(j), j) /. j->jj+1) - "
        + "Sum(j^2*HarmonicNumber(j), {j,1,jj})), {jj,1,5})", //
        "{0,0,0,0,0}");
    check("Sum(j*PolyGamma(1,j), j)", //
        "(-1-j+j^2)/(2*j)+HarmonicNumber(j)/2+1/2*(-1+j)*j*PolyGamma(1,j)");
  }

  @Test
  public void testIndefinite() {
    // the antidifference F(j) with F(j+1)-F(j) == (2*j+3)*PolyGamma(j) and F(1) == 0
    check("Sum((2*j+3)*PolyGamma(j), j)", //
        "3*(1-j+(-1+j)*PolyGamma(0,j))+2*(1/4*(1-j)*(2+j)+1/2*(-1+j)*j*PolyGamma(0,j))");
    check("Table(Expand((Sum((2*j+3)*PolyGamma(j), j) /. j->jj+1) - "
        + "Sum((2*j+3)*PolyGamma(j), {j,1,jj})), {jj,1,5})", //
        "{0,0,0,0,0}");
  }

  @Test
  public void testUnevaluated() {
    // PolyGamma(0,0) is a pole
    check("Sum(k^2*PolyGamma(0,k), {k,0,m})", //
        "Sum(k^2*PolyGamma(0,k),{k,0,m})");
    // the difference of PolyGamma(0,k)^2 isn't rational
    check("Sum(k^2*PolyGamma(0,k)^2, {k,1,m})", //
        "Sum(k^2*PolyGamma(0,k)^2,{k,1,m})");
    // two factors of this kind
    check("Sum(PolyGamma(0,k)*HarmonicNumber(k), {k,1,m})", //
        "Sum(HarmonicNumber(k)*PolyGamma(0,k),{k,1,m})");
  }
}
