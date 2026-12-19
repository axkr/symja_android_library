package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>Sum</code> by Zeilberger's algorithm: a definite sum whose summand is hypergeometric in the
 * summation index and in the symbol of the upper bound satisfies a recurrence in that symbol; a
 * recurrence of order 1 gives a closed form, a recurrence of order 2 one if the sum is a linear
 * combination of its hypergeometric solutions. Each closed form is compared with the explicit sums
 * for the upper bounds <code>n = 0, ..., 6</code>.
 */
public class SumZeilbergerTest extends ExprEvaluatorTestCase {

  /**
   * <code>Sum(term, iterator)</code> gives <code>expected</code>, and the explicit sums for
   * <code>n = 0, ..., 6</code> agree with it.
   */
  private void checkSum(String sum, String expected) {
    checkSum(sum, expected, 0);
  }

  /** As {@link #checkSum(String, String)} for <code>n = start, ..., 6</code>. */
  private void checkSum(String sum, String expected, int start) {
    check(sum, //
        expected);
    // the explicit sums without the Method option, which only applies to symbolic bounds
    String explicit = withN(sum).replace(",Method->\"Zeilberger\"", "");
    check("Together(Table((" + explicit + ")-((" + expected
        + ") /. n->nn), {nn," + start + ",6}) /. a->3/7)", //
        "{0" + ",0".repeat(6 - start) + "}");
  }

  /** <code>s</code> with the symbol <code>n</code> renamed to <code>nn</code>. */
  private static String withN(String s) {
    return s.replaceAll("\\bn\\b", "nn");
  }

  @Test
  public void testPolynomialFactor() {
    checkSum("Sum(k*Binomial(n,k)^2,{k,0,n})", //
        "(2*n)!/(2*(-1+n)!*n!)");
    // at n == 0 the factorials give 0/0, with the limit 0
    checkSum("Sum(k^2*Binomial(n,k)^2,{k,0,n})", //
        "(n^2*(2*(-1+n))!)/((-1+n)!)^2", 1);
    // 0/0 at n == 0 as well
    checkSum("Sum(k*Binomial(n,k)*Binomial(2*k,k)*(-1/4)^k,{k,0,n})", //
        "(-2^(1-2*n)*(2*(-1+n))!)/((-1+n)!)^2", 1);
  }

  @Test
  public void testParameter() {
    checkSum("Sum(k*Binomial(n,k)*Binomial(a,k),{k,0,n})", //
        "(a*Pochhammer(1+a,-1+n))/(-1+n)!");
  }

  @Test
  public void testUnnaturalBoundary() {
    // the summand doesn't vanish beyond the upper bound
    checkSum("Sum(Binomial(n+k,k)/2^k,{k,0,n})", //
        "2^n");
  }

  @Test
  public void testMethod() {
    checkSum("Sum(Binomial(n,k)^2,{k,0,n},Method->\"Zeilberger\")", //
        "(2*n)!/(n!)^2");
    checkSum("Sum((-1)^k*Binomial(2*n,k)*Binomial(2*n,2*n-k),{k,0,2*n},Method->\"Zeilberger\")", //
        "((-1)^n*(2*n)!)/(n!)^2");
    // a recurrence of order 2
    checkSum("Sum(Binomial(n-k,k)*2^k,{k,0,n},Method->\"Zeilberger\")", //
        "(-1)^n/3+2/3*2^n");
  }

  @Test
  public void testOrderTwo() {
    // S(n+2) == S(n+1) + 2*S(n) with the hypergeometric solutions 2^n, (-1)^n
    checkSum("Sum(Binomial(n-k,k)*2^k,{k,0,n})", //
        "(-1)^n/3+2/3*2^n");
    checkSum("Sum(Binomial(n-k,k)*(-2/9)^k,{k,0,n},Method->\"Zeilberger\")", //
        "2*(2/3)^n-1/3^n");
    // polynomial factors of the hypergeometric solutions
    checkSum("Sum(k*Binomial(n-k,k)*2^k,{k,0,n})", //
        "2/27*2^n*(-1+3*n)+2/27*(-1)^n*(1+3*n)");
    checkSum("Sum(k*Binomial(n-k,k)*(-1/4)^k,{k,0,n})", //
        "((1-n)*n*(1+n))/(3*2^(1+n))");
  }

  /**
   * As {@link #checkSum(String, String)} with <code>Simplify</code> for the comparison, for closed
   * forms with radicals.
   */
  private void checkSumWithRadicals(String sum, String expected) {
    check(sum, //
        expected);
    String explicit = withN(sum).replace(",Method->\"Zeilberger\"", "");
    check("Union(Table(Simplify((" + explicit + ")-((" + expected.replace("\n", "")
        + ") /. n->nn)), {nn,0,8}))", //
        "{0}");
  }

  @Test
  public void testIrrationalSolutions() {
    // S(n+2) == S(n+1) + S(n) with the hypergeometric solutions ((1+Sqrt(5))/2)^n and
    // ((1-Sqrt(5))/2)^n, written with Fibonacci and LucasL
    checkSumWithRadicals("Sum(Binomial(n-k,k),{k,0,n},Method->\"Zeilberger\")", //
        "Fibonacci(1+n)");
    checkSumWithRadicals("Sum(k*Binomial(n-k,k),{k,0,n})", //
        "1/5*(-Fibonacci(n)+n*LucasL(n))");
    // the solutions (1+Sqrt(2))^n and (1-Sqrt(2))^n
    checkSumWithRadicals("Sum(Binomial(n,2*k)*2^k,{k,0,n})", //
        "1/2*((1-Sqrt(2))^n+(1+Sqrt(2))^n)");
    // the conjugate powers over their common factor
    checkSumWithRadicals("Sum(Binomial(n-k,k)*3^k,{k,0,n})", //
        "(-(1/2*(1-Sqrt(13)))^(1+n)+(1/2*(1+Sqrt(13)))^(1+n))/Sqrt(13)");
  }

  @Test
  public void testSymbolicRadicals() {
    // the hypergeometric solutions ((1+Sqrt(1+4*a))/2)^n and ((1-Sqrt(1+4*a))/2)^n
    String sum = "Sum(Binomial(n-k,k)*a^k,{k,0,n})";
    String expected = "(-(1-Sqrt(1+4*a))^(1+n)+(1+Sqrt(1+4*a))^(1+n))/(2^(1+n)*Sqrt(1+4*a))";
    check(sum, //
        expected);
    checkWithParameterValues(sum, expected);
    sum = "Sum(Binomial(n,2*k)*a^k,{k,0,n},Method->\"Zeilberger\")";
    expected = "1/2*((1-Sqrt(a))^n+(1+Sqrt(a))^n)";
    check(sum, //
        expected);
    checkWithParameterValues(sum, expected);
  }

  @Test
  public void testSymbolicRadicalCoefficients() {
    // the coefficients of the powers are written as alpha+beta*Sqrt(1+4*a)
    String sum = "Sum(k*Binomial(n-k,k)*a^k,{k,0,n})";
    String expected =
        "(a*(1+Sqrt(1+4*a))^n*(-1+Sqrt(1+4*a)*n))/(2^n*(1+4*a)^(3/2))+(a*(1-Sqrt(1+4*a))^n*(\n"
            + "1+Sqrt(1+4*a)*n))/(2^n*(1+4*a)^(3/2))";
    check(sum, //
        expected);
    checkWithParameterValues(sum, expected.replace("\n", ""));
    checkSumWithRadicals("Sum(k*Binomial(n-k,k)*3^k,{k,0,n})", //
        "3/169*(1/2*(1+Sqrt(13)))^n*(-Sqrt(13)+13*n)+3/169*(1/2*(1-Sqrt(13)))^n*(Sqrt(13)+\n"
            + "13*n)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testFoldedDenominators() {
    // 8+16*Sqrt(a)+8*a == 8*(1+Sqrt(a))^2 is merged into the power (1+Sqrt(a))^n
    String sum = "Sum(k^2*Binomial(n,2*k)*a^k,{k,0,n})";
    String expected =
        "(Sqrt(a)*(-n+Sqrt(a)*n^2))/(8*(1-Sqrt(a))^(2-n))+(Sqrt(a)*(n+Sqrt(a)*n^2))/(8*(1+Sqrt(a))^(\n"
            + "2-n))";
    check(sum, //
        expected);
    checkWithParameterValues(sum, expected.replace("\n", ""));
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSymbolicRadicalSquare() {
    // polynomial factors of degree 2 over Q(a)(Sqrt(1+4*a)), computed in that field
    String sum = "Sum(k^2*Binomial(n-k,k)*a^k,{k,0,n})";
    String expected =
        "(a*((1-Sqrt(1+4*a))^n/2^n+(1+Sqrt(1+4*a))^n/2^n)*n*(3+n+4*a*n))/(2*(1+4*a)^2)+(a*((-Sqrt(\n"
            + "1+4*a)*(1-Sqrt(1+4*a))^n)/2^n+(Sqrt(1+4*a)*(1+Sqrt(1+4*a))^n)/2^n)*(-2+4*a-n-4*a*n-n^\n"
            + "2-4*a*n^2))/(2*(1+4*a)^3)";
    check(sum, //
        expected);
    checkWithParameterValues(sum, expected.replace("\n", ""));
    // degree 3: the closed form agrees with the sums written out
    check("With({s=Sum(k^3*Binomial(n-k,k)*a^k,{k,0,n})}, Union(Flatten(Table(Simplify("
        + "Sum(k^3*Binomial(nn-k,k)*aa^k,{k,0,nn})-(s /. {n->nn,a->aa})), {nn,0,7}, {aa,{2/7,3,5/2}}))))", //
        "{0}");
  }

  /**
   * The explicit sums for <code>n = 0, ..., 7</code> agree with <code>expected</code> at three
   * values of <code>a</code>.
   */
  private void checkWithParameterValues(String sum, String expected) {
    String explicit = withN(sum).replace(",Method->\"Zeilberger\"", "");
    check("Union(Flatten(Table(Simplify(((" + explicit + ")-(" + withN(expected)
        + ")) /. a->aa), {nn,0,7}, {aa,{2/7,3,5/2}})))", //
        "{0}");
  }

  @Test
  public void testOrderThree() {
    // S(n+3) == 2*S(n+2) - S(n+1) + 36/343*S(n) with the hypergeometric solutions (9/7)^n, (4/7)^n
    // and (1/7)^n; no recurrence of a lower order
    checkSum("Sum(Binomial(n-k,2*k)*(36/343)^k,{k,0,n})", //
        "-1/(4*7^n)+2^(2+2*n)/(5*7^n)+3^(2+2*n)/(20*7^n)");
    // polynomial factors of the hypergeometric solutions
    checkSum("Sum(k*Binomial(n-k,2*k)*(36/343)^k,{k,0,n},Method->\"Zeilberger\")", //
        "3/125*(2^(2+2*n)*(7-5*n))/7^n+3/32*(-7-4*n)/7^n+(3^(2+2*n)*(-7+20*n))/(4000*7^n)");
  }

  /**
   * <code>Sum(...)</code> with an integer parameter <code>m</code> gives <code>expected</code>, and
   * the explicit sums for <code>n = 0, ..., 7</code> and <code>m = 0, ..., 3</code> agree with it.
   */
  private void checkIntegerParameterSum(String sum, String expected) {
    check(sum, //
        expected);
    String explicit = withN(sum).replace(",Method->\"Zeilberger\"", "").replaceAll("\\bm\\b", "mm");
    String closed = withN(expected).replaceAll("\\bm\\b", "mm");
    check("Flatten(Table((" + explicit + ")-(" + closed + "), {mm,0,3}, {nn,0,7}))", //
        "{0" + ",0".repeat(31) + "}");
  }

  @Test
  public void testIntegerParameter() {
    // the sum is undefined for a rational m: Binomial(-1, 2/7) is ComplexInfinity
    // the form holds for m >= 0 only: at m == -2, n == 0 it is -1/4, the sum 0
    checkIntegerParameterSum(
        "Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k,{k,0,n},Method->\"Zeilberger\")", //
        "ConditionalExpression(2^(m-n)*Binomial(1+m+n,-m+n),m>=0)");
    // the sum has values for rational m, for which Binomial(n,m)*2^(n-m) is wrong
    check("Sum(Binomial(n,k)*Binomial(k,m),{k,0,n},Method->\"Zeilberger\")", //
        "Sum(Binomial(n,k)*Binomial(k,m),{k,0,n},Method->Zeilberger)");
    check("Sum(Binomial(n,k)*Binomial(k,m),{k,0,n})", //
        "Binomial(0,m)*Hypergeometric2F1(1,-n,1-m,-1)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRegularizedParameter() {
    // Gosper gives m*Binomial(0,m)/(m-n), 0/0 at m == n; its ratios in n and m give a form with
    // Gamma functions of decreasing argument
    checkIntegerParameterSum("Sum(Binomial(n,k)*Binomial(k,m)*(-1)^k,{k,0,n})", //
        "(-1)^n*Binomial(0,m-n)");
    // (-1)^n*2^m*Binomial(n,m) holds for integer m only; the sum has values for rational m too
    check("Sum(Binomial(n,k)*Binomial(k,m)*(-2)^k,{k,0,n})", //
        "Binomial(0,m)*Hypergeometric2F1(1,-n,1-m,2)");
  }

  @Test
  public void testNoClosedForm() {
    // the recurrence of order 2 has no hypergeometric solutions
    check("Sum(Binomial(n,k)^2*Binomial(n+k,k)^2,{k,0,n},Method->\"Zeilberger\")", //
        "Sum(Binomial(n,k)^2*Binomial(n+k,k)^2,{k,0,n},Method->Zeilberger)");
    // the recurrence S(n+1) == 2*S(n) fails at n == 0
    check("Sum(Binomial(n,2*k),{k,0,n})", //
        "Sum(Binomial(n,2*k),{k,0,n})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testUpperBoundPastNaturalEnd() {
    // the summand vanishes past k == n: the sum ends there
    checkSum("Sum(Binomial(n,k)*3^k,{k,0,n+2})", //
        "4^n");
    checkSum("Sum(Binomial(n,k)*x^k,{k,0,2*n+1})", //
        "(1+x)^n");
    checkSum("Sum((-1)^k*Binomial(n,k)^2,{k,0,3*n})", //
        "(2^n*Sqrt(Pi))/(Gamma(1/2-n/2)*Gamma(1+n/2))");
    // a pole of the summand at k == 2*n+1 inside the range: the terms after it aren't zero
    check("Sum(Binomial(n,k)/(k-2*n-1),{k,0,3*n})", //
        "Sum(Binomial(n,k)/(-1+k-2*n),{k,0,3*n})");
  }

  @Test
  public void testUpperBoundBeforeNaturalEnd() {
    // Zeilberger's recurrence with the terms at the bounds: one order more
    checkSum("Sum(Binomial(2*n,k),{k,0,n},Method->\"Zeilberger\")", //
        "2^(-1+2*n)+(2*n)!/(2*(n!)^2)");
    checkSum("Sum(k*Binomial(n,k),{k,0,n-1},Method->\"Zeilberger\")", //
        "-n+n/2^(1-n)");
    checkSum("Sum(Binomial(n,k)*2^k,{k,0,n+1},Method->\"Zeilberger\")", //
        "3^n");
  }

  @Test
  public void testLowerBoundTerm() {
    // the certificate is nonzero at the lower bound: G(n,0) is a hypergeometric term in n
    checkSum("Sum(Binomial(n,k)/(k+2),{k,0,n},Method->\"Zeilberger\")", //
        "(1+2^(1+n)*n)/((1+n)*(2+n))");
    checkSum("Sum(Binomial(n,k)/(k+4),{k,0,n},Method->\"Zeilberger\")", //
        "(6+2^(4+n)*n+3*2^(1+n)*n^2+2^(1+n)*n^3)/((1+n)*(2+n)*(3+n)*(4+n))");
  }
}
