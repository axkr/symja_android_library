package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sequence specifications which start at <code>0</code>: with a positive step the position after
 * the last element, where only an empty range begins. Also kernels which don't fit in
 * <code>ListConvolve</code> and <code>ListCorrelate</code>, signs and forms of algebraic numbers,
 * and empty lists and strings in <code>Min</code>, <code>Max</code>, <code>PadRight</code> and
 * <code>StringSplit</code>.
 */
public class ZeroStartSpanTest extends ExprEvaluatorTestCase {

  @Test
  public void testTakeDrop() {
    check("{Take({}, {0}), Drop({u, v}, {0, -1}), Take({u, v}, {0, 2})}", //
        "{{},{u,v},{}}");
    // {0} of a nonempty list is no empty range
    check("Take({u, v}, {0})", //
        "Take({u,v},{0})");
    // a negative start may reach 0 for a negative step
    check("{Take({u, v, w}, {-4, 1, -1}), Drop({u, v, w}, {-4, 1, -1})}", //
        "{{},{u,v,w}}");
  }

  @Test
  public void testPartSpans() {
    check("{{p, q, r, s}[[0 ;; -1]], g(p, q)[[0 ;; -1]], {p, q}[[-3 ;; 1 ;; -1]]}", //
        "{{},g(),{}}");
    check("{p, q, r}[[0 ;; 2 ;; -1]]", //
        "{p,q,r}[[0;;2;;-1]]");
  }

  @Test
  public void testStringTakeDrop() {
    check("{StringTake(\"\", {0}), StringDrop(\"xyz\", {0, -1}), StringTake(\"xyz\", {2})}", //
        "{,xyz,y}");
    check("StringTake(\"xyz\", {0})", //
        "StringTake(xyz,{0})");
  }

  @Test
  public void testKernelLongerThanList() {
    check("ListConvolve({1, 2, 3, 4}, {5, 6})", //
        "{}");
    check("ListCorrelate({{1, 1}}, {{3}})", //
        "{{}}");
    check("ListConvolve({1, 2}, {5, 6, 7})", //
        "{16,19}");
    // arguments which are no lists
    check("ListConvolve(x + y, {1})", //
        "ListConvolve(x+y,{1})");
    check("ListCorrelate(f(a, b, c), {1})", //
        "ListCorrelate(f(a,b,c),{1})");
  }

  /** A value which shows no I, as <code>ArcCos(3)</code>, has no sign. */
  @Test
  public void testSignPredicatesOfNonRealValues() {
    check("{Positive(ArcCos(3)), Negative(Log(-5)), NonNegative(Sqrt(-7)), "
        + "NonPositive((-27)^(1/3))}", //
        "{False,False,False,False}");
    // an imaginary part which is zero
    check("Positive(2 + I*(Sin(Pi/9)^2 + Cos(Pi/9)^2 - 1))", //
        "True");
  }

  /** A real quadratic number as <code>(p+q*Sqrt(d))/r</code>. */
  @Test
  public void testRootReduceQuadraticForm() {
    check("RootReduce(4/(3 + Sqrt(7)))", //
        "6-2*Sqrt(7)");
    check("RootReduce(5/(1 + Sqrt(10)))", //
        "1/9*(-5+5*Sqrt(10))");
    check("RootReduce(7/(3 + Sqrt(15)))", //
        "1/6*(-21+7*Sqrt(15))");
    check("RootReduce((2 - Sqrt(3))^2/2)", //
        "1/2*(7-4*Sqrt(3))");
    // the two roots are equal as machine numbers
    check("RootReduce(10^20 - Sqrt(2))", //
        "100000000000000000000-Sqrt(2)");
    check("RootReduce(10^20 + Sqrt(2))", //
        "100000000000000000000+Sqrt(2)");
    check("RootReduce(-3*10^25 - Sqrt(5)/7)", //
        "1/7*(-210000000000000000000000000-Sqrt(5))");
  }

  /** A root of a quadratic with a negative discriminant as <code>(p+q*I*Sqrt(d))/r</code>. */
  @Test
  public void testRootReduceComplexQuadraticForm() {
    check("RootReduce(2/(1 - I*Sqrt(2)))", //
        "1/3*(2+I*2*Sqrt(2))");
    check("RootReduce((3 + I*Sqrt(7))/2)", //
        "1/2*(3+I*Sqrt(7))");
    check("RootReduce((1 + I)/(1 - I))", //
        "I");
  }

  /** An empty list gives the identity of Max and Min. */
  @Test
  public void testMinMaxEmptyList() {
    check("{Max({}), Min({{}}), Max({}, 3), Min({}, t, 1)}", //
        "{-Infinity,Infinity,3,Min(1,t)}");
    // no order for an imaginary number
    check("Max({}, 3*I)", //
        "Max(I*3,-Infinity)");
  }

  /** An empty list has one level which can be padded. */
  @Test
  public void testPadRightEmptyListLevel() {
    check("PadRight({}, {3, 2}, z)", //
        "PadRight({},{3,2},z)");
    check("PadRight({{{7}}, {}}, {2, 1, 2})", //
        "PadRight({{{7}},{}},{2,1,2})");
    check("PadLeft({{8, 9}, {}}, {2, 4})", //
        "{{0,0,8,9},{0,0,0,0}}");
  }

  /** An empty delimiter separates the ends too, which All and a count of pieces show. */
  @Test
  public void testStringSplitEmptyDelimiter() {
    check("StringSplit(\"pq\", \"\", All)", //
        "{,p,q,}");
    check("StringSplit(\"pqr\", \"\", 2)", //
        "{,pqr}");
    check("StringSplit(\"pq\", \"\")", //
        "{p,q}");
    check("StringSplit(\"\", \"\", All)", //
        "{,}");
  }
}
