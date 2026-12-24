package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Iterators, associations in list functions, digits, division and interpolation. */
public class StructuralFunctionsTest extends ExprEvaluatorTestCase {
  @Test
  public void testIterators() {
    check("Range(3,3,0)", //
        "{3}");
    check("Table(k, {k,2,2,0})", //
        "{2}");
  }

  @Test
  public void testAssociations() {
    check("Join({<|a->1|>},{<|b->2|>},2)", //
        "{<|a->1,b->2|>}");
    check("DuplicateFreeQ(<|a->1,b->1|>)", //
        "False");
    check("DuplicateFreeQ(<|a->1,b->3|>)", //
        "True");
    check("MapAt(f, <|a->1,b->2|>, 0)", //
        "f(Association)[1,2]");
    check("MapAt(f, <|a->1,b->2|>, -1)", //
        "<|a->1,b->f(2)|>");
    check("Transpose(<|a-><|p->1|>,b-><|p->2|>|>, {1,2})", //
        "<|a-><|p->1|>,b-><|p->2|>|>");
  }

  @Test
  public void testBooleanConvert() {
    check("BooleanConvert(Xor(a,b), \"dnf\")", //
        "(a&&!b)||(!a&&b)");
    check("BooleanConvert(a||b, \"nand\")", //
        "!a⊼!b");
    check("BooleanConvert(a&&!b, \"cnf\")", //
        "a&&!b");
  }

  @Test
  public void testPositions() {
    check("PositionLargest({a})", //
        "{1}");
  }

  @Test
  public void testDigits() {
    check("DigitCount(0.142857142857, 10, 1, 8)", //
        "2");
    check("RealDigits(0.7, 2, 10)", //
        "{{1,0,1,1,0,0,1,1,0,0},0}");
    check("RealDigits(5.1, 3)", //
        "{{1,2,0,0,2,2,0,0,2,2,0,0,2,2,0,0,2,2,0,0,2,2,0,0,2,2,0,0,2,2,0,0,2,1},2}");
    check("DigitCount(1234412, 10, 4, 9)", //
        "2");
  }

  @Test
  public void testNegativeBinomial() {
    check("FactorInteger(12, Automatic)", //
        "{{2,2},{3,1}}");
    check("Binomial(-7,3)", //
        "-84");
    check("Binomial(-3,-5)", //
        "6");
    check("Binomial(10^30+1,10^30)", //
        "1000000000000000000000000000001");
    check("FactorInteger(10/21)", //
        "{{2,1},{3,-1},{5,1},{7,-1}}");
  }

  @Test
  public void testPolynomialDivision() {
    check("PolynomialQuotient(x^3+1, 1/(x+2), x)", //
        "2+x+2*x^3+x^4");
    check("PolynomialRemainder(x^3+1, 1/(x+2), x)", //
        "0");
    check("PolynomialQuotientRemainder(x^2+1, x-1/(x+1), x)", //
        "{1+x,2-x}");
    check("PolynomialQuotient(Sin(x)*x^2+1, x, x)", //
        "x*Sin(x)");
    check("PolynomialExtendedGCD(f(y)^2-1, f(y)-1, f(y))", //
        "{-1+f(y),{0,1}}");
  }

  @Test
  public void testInterpolationOfExactGrid() {
    check("ListInterpolation({1,4,9,16}, {{3,0}})[1]", //
        "9");
    check("ListInterpolation({1,4,9,16,25}, {{0,2}})[1/4]", //
        "9/4");
    check("ListInterpolation({1,8,27,64})[5/2]", //
        "125/8");
  }

  @Test
  public void testCarlsonInfinite() {
    check("CarlsonRE(Infinity, 2)", //
        "Infinity");
    check("CarlsonRC(Infinity, 3)", //
        "0");
    check("CarlsonRC(2, Infinity)", //
        "0");
  }

  @Test
  public void testListsInTransforms() {
    check("PolynomialReduce({x^2,x^3}, {x-1}, {x})", //
        "{{{1+x},1},{{1+x+x^2},1}}");
    check("FourierCosTransform({E^(-t),E^(-2*t)}, t, w)", //
        "{Sqrt(2/Pi)/(1+w^2),(2*Sqrt(2/Pi))/(4+w^2)}");
    check("InverseLaplaceTransform({1/s,1/s^2}, s, t)", //
        "{1,t}");
    check("InverseZTransform({z/(z-1),z/(z-2)}, z, n)", //
        "{1,2^n}");
    check("SumConvergence({1/k^2,1/k}, k)", //
        "{True,False}");
  }

  @Test
  public void testMedianOfDates() {
    check("Median({DateObject({2024,5,1}),DateObject({2021,2,3}),DateObject({2023,8,9})})", //
        "DateObject({2023,8,9},Day)");
  }

  @Test
  public void testDistances() {
    check("CanberraDistance({0,3},{0,1})", //
        "1/2");
    check("CanberraDistance({1,3},{-1,3})", //
        "1");
  }

  @Test
  public void testDistribution() {
    check("PDF(NegativeBinomialDistribution(400, 0.01), 39000)", //
        "0.000194369");
  }

  @Test
  public void testMeanOfDates() {
    check("Mean({DateObject({2021,3,1}),DateObject({2021,3,8}),DateObject({2021,3,3})})", //
        "DateObject({2021,3,4},Day)");
    check("Mean({DateObject({2018}),DateObject({2021})})", //
        "DateObject({2019},Year)");
    check("Median({DateObject({2021,3,1}),DateObject({2021,3,8})})", //
        "DateObject({2021,3,4},Day)");
  }

  @Test
  public void testTransposeAssociation() {
    check("Transpose(<|p->1,q->2|>,1)", //
        "<|p->1,q->2|>");
    check("Transpose(<|p-><||>,q-><||>|>)", //
        "<||>");
  }

  @Test
  public void testDigitsOfBinaryValue() {
    check("RealDigits(N(Pi,20))", //
        "{{3,1,4,1,5,9,2,6,5,3,5,8,9,7,9,3,2,3,8,4},1}");
    check("RealDigits(N(2/3,20))", //
        "{{6,6,6,6,6,6,6,6,6,6,6,6,6,6,6,6,6,6,6,7},0}");
    check("RealDigits(N(1/7,25))", //
        "{{1,4,2,8,5,7,1,4,2,8,5,7,1,4,2,8,5,7,1,4,2,8,5,7,1},0}");
    check("RealDigits(9.1`20)", //
        "{{9,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},1}");
    check("RealDigits(N(1/8,20))", //
        "{{1,2,5,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},0}");
    check("DigitCount(N(Pi,20))", //
        "{2,2,4,2,3,1,1,2,3,0}");
  }
}
