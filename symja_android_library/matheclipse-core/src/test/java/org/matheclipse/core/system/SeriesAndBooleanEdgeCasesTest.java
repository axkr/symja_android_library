package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums and products to infinity, high powers of fractions, partial fractions with huge exponents,
 * Boolean functions given by tables, moments, spans, diagonals and joins.
 */
public class SeriesAndBooleanEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumsOverDeltas() {
    check("Sum(KroneckerDelta(k,4)*k^3,{k,0,Infinity})", //
        "64");
    check("Sum(KroneckerDelta(2*k-6)*b^k,{k,1,Infinity})", //
        "b^3");
    check("Sum(KroneckerDelta(2*k-5)*b^k,{k,1,Infinity})", //
        "0");
    check("Sum(DiscreteDelta(k-2)/k,{k,3,Infinity})", //
        "0");
    check("Sum(DiscreteDelta(k+2)*k^2,{k,-Infinity,Infinity})", //
        "4");
  }

  @Test
  public void testSumsFromSymbolicBounds() {
    check("Sum(1/3^k,{k,a,Infinity})", //
        "3^(1-a)/2");
    check("Sum(1/2^k,{k,1/2,Infinity})", //
        "Sqrt(2)");
  }

  @Test
  public void testVanishingProducts() {
    check("Product(k/(3*k+1),{k,1,Infinity})", //
        "0");
    check("Product(1/2+1/k^2,{k,1,Infinity})", //
        "0");
    check("Product(b*t/k,{k,2,Infinity})", //
        "0");
    // for general values of u
    check("Product(1/(1-3^k*u),{k,1,Infinity})", //
        "0");
  }

  @Test
  public void testInfiniteSteps() {
    check("Table(k,{k,2,9,Infinity})", //
        "{2}");
    check("Sum(k,{k,3,8,Infinity})", //
        "3");
    check("{Table(k,{k,9,2,Infinity}),Table(k,{k,9,2,-Infinity})}", //
        "{{9},{9}}");
  }

  @Test
  public void testHugeExponents() {
    check("Apart(1/(t^2*(t+1)^3),t)", //
        "1/t^2-3/t+1/(1+t)^3+2/(1+t)^2+3/(1+t)");
    check("Apart(1/(t*(t+1)^1000000),t)", //
        "1/(t*(1+t)^1000000)");
    check("(2/3)^12", //
        "4096/531441");
    check("(-2/3)^(-5)", //
        "-243/32");
    check("(2/3)^(-4)", //
        "81/16");
    check("(-1/2)^7", //
        "-1/128");
  }

  @Test
  public void testBooleanTables() {
    check("BooleanCountingFunction({{1,3}},3)[True,True,True]", //
        "True");
    check("BooleanCountingFunction({{1,3}},3)[True,True,False]", //
        "False");
    check("BooleanFunction(6,2)[u&&v,w]", //
        "BooleanFunction(Index: 6 Number of variables: 2)[u&&v,w]");
    check("BooleanVariables(If(u,v,w))", //
        "{u,v,w}");
    check("BooleanConvert(If(u,v,w))", //
        "(u&&v)||(!u&&w)");
  }

  @Test
  public void testMoments() {
    check("CentralMoment(GammaDistribution(a,b),4)", //
        "3*(2*a*b^4+a^2*b^4)");
    check("CentralMoment(LevyDistribution(m,s),2)", //
        "Infinity");
    check("CentralMoment(ExponentialDistribution(s),3)", //
        "2/s^3");
    check("CentralMoment(UniformDistribution({a,b}),4)", //
        "1/80*(a^4-4*a^3*b+6*a^2*b^2-4*a*b^3+b^4)");
  }

  @Test
  public void testDiagonals() {
    check("Diagonal({{1,2,3},{4,5},{6,7,8}})", //
        "{1,5,8}");
    check("Diagonal({{1,2,3},{4,5,6}},1)", //
        "{2,6}");
    check("Diagonal({{1,2},{3,4},{5,6}},-1)", //
        "{3,6}");
    check("Diagonal({{1,2,3},{4},{5,6,7}},1)", //
        "{2}");
  }

  @Test
  public void testStringPartSpans() {
    check("StringSplit(\"p-q-r\",\"-\")[[2;;3]]", //
        "{q,r}");
    check("StringExtract(\"p q r\",2;;7)", //
        "{q,r}");
    check("StringExtract(\"p-q-r\",\"-\"->-9;;2)", //
        "{p,q}");
  }

  @Test
  public void testJoinWithMissingKeys() {
    check("JoinAcross({<|\"k\"->1,\"u\"->2|>,<|\"u\"->3|>},{<|\"k\"->1,\"v\"->4|>,<|\"v\"->5|>},\"k\")", //
        "{<|k->1,u->2,v->4|>}");
  }

  @Test
  public void testHeldAssociations() {
    check("Hold(<|1+1->5,2->6|>)", //
        "Hold(<|1+1->5,2->6|>)");
    check("Hold(<|\"a\"->1,\"a\"->2|>)", //
        "Hold(<|a->1,a->2|>)");
    check("<|\"a\"->1,\"b\"->3,\"a\"->2|>", //
        "<|a->2,b->3|>");
    check("<|1+1->5,2->6|>", //
        "<|2->6|>");
  }

  @Test
  public void testDivergentSeries() {
    check("HypergeometricPFQ({1,8},{},1/2)", //
        "ComplexInfinity");
    check("HypergeometricPFQ({1,2,7},{3},2)", //
        "ComplexInfinity");
    check("HypergeometricPFQ({1,-3},{},7/3)", //
        "-446/9");
  }

  @Test
  public void testIncompleteBeta() {
    check("Beta(t,3,0)", //
        "-t-t^2/2-Log(1-t)");
    check("Beta(1/2,2,0)", //
        "-1/2+Log(2)");
    check("Beta(t,0,2)", //
        "ComplexInfinity");
  }

  @Test
  public void testFactorialPower() {
    check("FactorialPower(5,1/2)", //
        "256/(63*Sqrt(Pi))");
    check("FactorialPower(7.0,2)", //
        "42.0");
    check("Discriminant(7,t)", //
        "1/49");
    check("Coefficient(t^2+u,t,b)", //
        "0");
  }

  @Test
  public void testArraysAndShapes() {
    check("DiskMatrix(-2)", //
        "{{1,1,1},{1,1,1},{1,1,1}}");
    check("BoxMatrix(-1)", //
        "{{1}}");
    check("ListConvolve({1,1},{1,2,3},0)", //
        "ListConvolve({1,1},{1,2,3},0)");
    check("ListCorrelate({1,1,1},{4,5},{1,-1},0)", //
        "{}");
    check("ListConvolve({1,1},{1,2,3},{1,3},0)", //
        "{1,3,5,3,0}");
  }

  @Test
  public void testBlend() {
    check("Blend({RGBColor(1,0,0),RGBColor(0,0,1)},1/2,GrayLevel)", //
        "GrayLevel(0.2065)");
    check("Blend({Red,Blue},1/2,\"q\")", //
        "Blend({RGBColor(1,0,0),RGBColor(0,0,1)},1/2,q)");
  }

  @Test
  public void testDeltaOfPolynomial() {
    // every integer zero of the argument counts
    check("Sum(KroneckerDelta(j^2-5*j+6),{j,0,Infinity})", //
        "2");
    check("Sum(j*DiscreteDelta(j^2-4*j),{j,0,Infinity})", //
        "4");
    check("Sum((j+1)*KroneckerDelta(j^2,9),{j,0,Infinity})", //
        "4");
    check("Sum((j+1)*KroneckerDelta(j^2,9),{j,-Infinity,Infinity})", //
        "2");
    check("Sum(KroneckerDelta(j^2-3),{j,0,Infinity})", //
        "0");
    check("Sum(x^j*KroneckerDelta(3*j-12),{j,0,Infinity})", //
        "x^4");
  }

  @Test
  public void testProductWithPole() {
    check("Product(1/(3*(j-4)),{j,1,Infinity})", //
        "Product(1/(3*(-4+j)),{j,1,Infinity})");
    check("Product(1/(2^j-16),{j,1,Infinity})", //
        "Product(1/(-16+2^j),{j,1,Infinity})");
    check("Product(1/(3*(j-4)),{j,5,Infinity})", //
        "0");
    check("Product(1/(j+4),{j,1,Infinity})", //
        "0");
  }

  @Test
  public void testHeldAssociationsInMarkup() {
    check("TeXForm(Hold(<|s->3,t->4|>))", //
        "\\text{Hold}(\\langle|s\\to 3,t\\to 4|\\rangle)");
    check("StringContainsQ(ToString(MathMLForm(Hold(<|s->3,t->4|>))),\"Association\")", //
        "False");
  }

  @Test
  public void testMomentsOfASingleValue() {
    check("CentralMoment(DiscreteUniformDistribution({5,5}),4)", //
        "0");
    check("CentralMoment(BinomialDistribution(0,1/3),4)", //
        "0");
    check("CentralMoment(BinomialDistribution(0,1/3),3)", //
        "0");
  }
}
