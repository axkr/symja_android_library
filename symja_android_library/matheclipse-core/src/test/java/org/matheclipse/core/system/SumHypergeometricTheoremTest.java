package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>Sum</code> of a terminating hypergeometric series by the classical summation theorems:
 * Chu-Vandermonde, Pfaff-Saalschuetz, Dixon, Watson, Whipple, Bailey, Dougall. Each closed form is
 * compared with the explicit sums for the upper bounds <code>n = 0, ..., 5</code> at rational
 * values of the free parameters.
 */
public class SumHypergeometricTheoremTest extends ExprEvaluatorTestCase {

  private static final String VALUES = "{a->2/7,b->3/11,c->5/13,d->7/17,e->9/19,m->4}";

  /**
   * <code>Sum(term, iterator)</code> gives <code>expected</code>, and the explicit sums for
   * <code>n = 0, ..., 5</code> agree with it.
   */
  private void checkSum(String term, String iterator, String expected) {
    check("Sum(" + term + "," + iterator + ")", //
        expected);
    check("Together(Table(Sum(" + withN(term) + "," + withN(iterator) + ")-((" + expected
        + ") /. n->nn), {nn,0,5}) /. " + VALUES + ")", //
        "{0,0,0,0,0,0}");
  }

  /** As {@link #checkSum}, with the explicit sums compared numerically at 30 digits. */
  private void checkSumNumeric(String term, String iterator, String expected) {
    check("Sum(" + term + "," + iterator + ")", //
        expected);
    check("Chop(N(Table(Sum(" + withN(term) + "," + withN(iterator) + ")-((" + expected
        + ") /. n->nn), {nn,0,5}) /. " + VALUES + ", 30), 10^-25)", //
        "{0,0,0,0,0,0}");
  }

  /** <code>s</code> with the symbol <code>n</code> renamed to <code>nn</code>. */
  private static String withN(String s) {
    return s.replaceAll("\\bn\\b", "nn");
  }

  @Test
  public void testChuVandermonde() {
    checkSum("Binomial(n,k)^2", "{k,0,n}", //
        "(2*n)!/(n!)^2");
    checkSum("Binomial(n,k)*Binomial(m,k)", "{k,0,n}", //
        "Pochhammer(1+m,n)/n!");
    // Binomial(b,n)*Pochhammer(-a-b,n)/Pochhammer(-b,n) would be 0/0 for an integer 0 <= b < n
    checkSum("Binomial(a,k)*Binomial(b,n-k)", "{k,0,n}", //
        "Binomial(a+b,n)");
    checkSum("Binomial(n,k)*Binomial(m,n-k)", "{k,0,n}", //
        "Pochhammer(1+m,n)/n!");
    checkSum("Binomial(n,k)*Binomial(2*k,k)*(-1/4)^k", "{k,0,n}", //
        "Pochhammer(1/2,n)/n!");
    checkSum("Pochhammer(-n,k)*Pochhammer(a,k)/(Pochhammer(c,k)*k!)", "{k,0,n}", //
        "Pochhammer(-a+c,n)/Pochhammer(c,n)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPfaffSaalschuetz() {
    checkSum(
        "Pochhammer(-n,k)*Pochhammer(a,k)*Pochhammer(b,k)/(Pochhammer(c,k)*Pochhammer(1+a+b-c-n,k)*k!)",
        "{k,0,n}", //
        "(Pochhammer(-a+c,n)*Pochhammer(-b+c,n))/(Pochhammer(c,n)*Pochhammer(-a-b+c,n))");
  }

  @Test
  public void testDixon() {
    checkSum("(-1)^k*Binomial(2*n,k)^3", "{k,0,2*n}", //
        "((-1)^n*(3*n)!)/(n!)^3");
    // the symmetric form, the lower bound is shifted to 0
    checkSum("(-1)^k*Binomial(2*n,n+k)^3", "{k,-n,n}", //
        "(3*n)!/(n!)^3");
    // zero for an odd number of terms
    checkSum("(-1)^k*Binomial(n,k)^3", "{k,0,n}", //
        "((1+(-1)^n)*(3/2*n)!)/(2*I^n*((n/2)!)^3)");
    checkSum(
        "Pochhammer(-2*n,k)*Pochhammer(b,k)*Pochhammer(c,k)/(Pochhammer(1-2*n-b,k)*Pochhammer(1-2*n-c,k)*k!)",
        "{k,0,2*n}", //
        "((2*n)!*Pochhammer(b+c+n,n))/(n!*Pochhammer(b+n,n)*Pochhammer(c+n,n))");
    // -n isn't the parameter a of 1+a-b, 1+a-c
    checkSum(
        "Pochhammer(-n,k)*Pochhammer(a,k)*Pochhammer(b,k)/(Pochhammer(1+a+n,k)*Pochhammer(1+a-b,k)*k!)",
        "{k,0,n}", //
        "(Pochhammer(1+a,n)*Pochhammer(1+a/2-b,n))/(Pochhammer(1+a/2,n)*Pochhammer(1+a-b,n))");
  }

  @Test
  public void testWatson() {
    checkSum(
        "Pochhammer(-2*n,k)*Pochhammer(b,k)*Pochhammer(c,k)/(Pochhammer((1-2*n+b)/2,k)*Pochhammer(2*c,k)*k!)",
        "{k,0,2*n}", //
        "(Pochhammer(1/2,n)*Pochhammer(1/2-b/2+c,n))/(Pochhammer(1/2-b/2,n)*Pochhammer(1/\n2+c,n))");
    checkSum(
        "Pochhammer(-n,k)*Pochhammer(b,k)*Pochhammer(c,k)/(Pochhammer((1-n+b)/2,k)*Pochhammer(2*c,k)*k!)",
        "{k,0,n}", //
        "((1+(-1)^n)*Pochhammer(1/2,n/2)*Pochhammer(1/2-b/2+c,n/2))/(2*Pochhammer(1/2-b/2,n/\n2)*Pochhammer(1/2+c,n/2))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testWhipple() {
    checkSumNumeric(
        "Pochhammer(-n,k)*Pochhammer(1+n,k)*Pochhammer(c,k)/(Pochhammer(e,k)*Pochhammer(1+2*c-e,k)*k!)",
        "{k,0,n}", //
        "(2^(1-2*c)*Pi*Gamma(1+2*c-e)*Gamma(e))/(Gamma(1/2*(1+2*c-e-n))*Gamma(1/2*(e-n))*Gamma(\n1/2*(2+2*c-e+n))*Gamma(1/2*(1+e+n)))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHalfAndTwo() {
    // Bailey: a+b == 1 at 1/2
    checkSumNumeric("Pochhammer(-n,k)*Pochhammer(1+n,k)/(Pochhammer(c,k)*k!)*(1/2)^k", "{k,0,n}", //
        "(2^(1-c)*Sqrt(Pi)*Gamma(c))/(Gamma(1/2*(c-n))*Gamma(1/2*(1+c+n)))");
    checkSum("Pochhammer(-n,k)*Pochhammer(b,k)/(Pochhammer(2*b,k)*k!)*2^k", "{k,0,n}", //
        "((1+(-1)^n)*Pochhammer(1/2,n/2))/(2*Pochhammer(1/2+b,n/2))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDougall() {
    String expected =
        "(Pochhammer(1+a,n)*Pochhammer(1+a-b-c,n))/(Pochhammer(1+a-b,n)*Pochhammer(1+a-c,n))";
    checkSum("Pochhammer(a,k)*Pochhammer(1+a/2,k)*Pochhammer(b,k)*Pochhammer(c,k)*Pochhammer(-n,k)"
        + "/(Pochhammer(a/2,k)*Pochhammer(1+a-b,k)*Pochhammer(1+a-c,k)*Pochhammer(1+a+n,k)*k!)",
        "{k,0,n}", //
        expected);
    // the factor (a+2*k)/a instead of the parameters 1+a/2 and a/2
    checkSum("(a+2*k)/a*Pochhammer(a,k)*Pochhammer(b,k)*Pochhammer(c,k)*Pochhammer(-n,k)"
        + "/(Pochhammer(1+a-b,k)*Pochhammer(1+a-c,k)*Pochhammer(1+a+n,k)*k!)", "{k,0,n}", //
        expected);
    // the 2-balanced 7F6
    checkSum("Pochhammer(a,k)*Pochhammer(1+a/2,k)*Pochhammer(b,k)*Pochhammer(c,k)*Pochhammer(d,k)"
        + "*Pochhammer(1+2*a+n-b-c-d,k)*Pochhammer(-n,k)/(Pochhammer(a/2,k)*Pochhammer(1+a-b,k)"
        + "*Pochhammer(1+a-c,k)*Pochhammer(1+a-d,k)*Pochhammer(b+c+d-a-n,k)*Pochhammer(1+a+n,k)*k!)",
        "{k,0,n}", //
        "(Pochhammer(1+a,n)*Pochhammer(1+a-b-c,n)*Pochhammer(1+a-b-d,n)*Pochhammer(1+a-c-d,n))"
            + "/(Pochhammer(\n1+a-b,n)*Pochhammer(1+a-c,n)*Pochhammer(1+a-d,n)*Pochhammer(1+a-b-c-d,n))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNoTheorem() {
    // the recurrences of order 2 which Zeilberger's algorithm finds have no hypergeometric
    // solutions
    // no closed form: the series of the Franel numbers
    check("Sum(Binomial(n,k)^3,{k,0,n})", //
        "HypergeometricPFQ({-n,-n,-n},{1,1},-1)");
    // a well-poised 3F2 at -1 isn't summed by Dixon's theorem
    check("Sum((-1)^k*Binomial(2*n,k)^3*(-1)^k,{k,0,2*n})", //
        "HypergeometricPFQ({-2*n,-2*n,-2*n},{1,1},-1)");
    // the upper bound isn't the end of the series
    check("Sum(Binomial(n,k)^2,{k,0,m})", //
        "Sum(Binomial(n,k)^2,{k,0,m})");
  }
}
