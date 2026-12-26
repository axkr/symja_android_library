package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums and products whose terms have side effects, the offset specifications of
 * <code>CellularAutomaton</code> and <code>ArrayPad</code>, generalized convolutions, equations of
 * power series and the functions which must work without an iteration limit.
 */
public class IteratorBodiesAndOffsetsTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumWithAssignments() {
    // the assignment is done for every term
    check("Sum(g=GCD(u,v); If(g>=1, (u+v)*EulerPhi(g)/g, 0), {u,1,2}, {v,1,2})", //
        "10");
    check("Sum(t=k^2; t+1, {k,1,4})", //
        "34");
    check("Product(t=k+1; t, {k,1,4})", //
        "120");
    check("Sum(Module({t=k}, t*(t+1)), {k,1,3})", //
        "20");
    check("c=0; {Sum(c++; k, {k,1,5}), c}", //
        "{15,5}");
  }

  @Test
  public void testSumOfFactorials() {
    // the terms are added, not a closed form with subfactorials
    check("Sum(i!, {k,1,3}, {i,0,k})", //
        "16");
  }

  @Test
  public void testRationalPolynomialGeometricSeries() {
    check("Sum((k^14-3*k+1/2)*(-2/3)^k, {k,-2,Infinity})", //
        "310860477120663/9765625000");
    check("Sum(Expand(HermiteH(9,k-1))/2^k, {k,1,Infinity})", //
        "3217983008");
    check("Sum(k^20/3^k, {k,0,Infinity}) == PolyLog(-20,1/3)", //
        "True");
    check("Sum((a*k^2+1)/3^k, {k,0,Infinity})", //
        "1/2*(3+3*a)");
  }

  @Test
  public void testCellularAutomatonOffsets() {
    check("CellularAutomaton(90, {{1},0}, {{2}})", //
        "{{1,0,0,0,1}}");
    // one cell of every step
    check("CellularAutomaton(30, {{1},0}, {8,{{0}}})", //
        "{1,1,0,1,1,1,0,0,1}");
    check("CellularAutomaton(30, {{1},0}, {3,{-1,1}})", //
        "{{0,1,0},{1,1,1},{1,0,0},{0,1,1}}");
    check("CellularAutomaton(90, {{1},0}, {{4},{-4,4,2}})", //
        "{{1,0,0,0,1}}");
    // two dimensions, one specification for each
    check("CellularAutomaton({14,{2,{{0,1,0},{1,1,1},{0,1,0}}},{1,1}}, {{{1}},0}," //
        + " {{{1}},{-1,1},{0,1}})", //
        "{{1,0},{1,1},{1,0}}");
    // four offsets are no specification
    check("CellularAutomaton(30, {{1},0}, {3,{1,2,3,4}})", //
        "CellularAutomaton(30,{{1},0},{3,{1,2,3,4}})");
  }

  @Test
  public void testArrayPadSingleMargin() {
    check("ArrayPad({a,b,c}, {2})", //
        "{0,0,a,b,c,0,0}");
    check("ArrayPad({a,b,c}, {-1}, z)", //
        "{b}");
    check("ArrayPad({{1,2},{3,4}}, {1})", //
        "{{0,0,0,0},{0,1,2,0},{0,3,4,0},{0,0,0,0}}");
    check("ArrayPad({a,b,c}, {1,2,3})", //
        "ArrayPad({a,b,c},{1,2,3})");
  }

  @Test
  public void testGeneralizedCorrelation() {
    check("ListCorrelate({x,y}, {a,b,c}, {1,-1}, 0, g, h)", //
        "{h(g(x,a),g(y,b)),h(g(x,b),g(y,c))}");
    check("ListCorrelate({x,y}, {a,b,c}, {1,-1}, 0, g)", //
        "{g(x,a)+g(y,b),g(x,b)+g(y,c)}");
    check("ListConvolve({x,y}, {a,b,c}, 1, p, Plus, Times)", //
        "{(a+x)*(p+y),(b+x)*(a+y),(c+x)*(b+y)}");
    // without padding the terms outside of the list are left out
    check("ListCorrelate({x,y}, {a,b,c}, {1,1}, {})", //
        "{a*x+b*y,b*x+c*y,c*x}");
    check("ListConvolve({x,y}, {a,b,c}, {1,-1}, {})", //
        "{a*x,b*x+a*y,c*x+b*y,c*y}");
  }

  @Test
  public void testSolveAlwaysWithSeries() {
    check("SolveAlways(a+b*x+O(x)^2 == 3*x-1, x)", //
        "{{a->-1,b->3}}");
    check("SolveAlways({a+b*x+O(x)^2 == x, c*x == 2*x}, x)", //
        "{{a->0,b->1,c->2}}");
    check("SolveAlways(a*Sqrt(x)+b*x+O(x)^2 == 0, x)", //
        "{{a->0,b->0}}");
    check("SolveAlways(Series(a*x+b*x^2,{x,0,3}) == Series(Sin(x)+3*x^2,{x,0,2}), x)", //
        "{{a->1,b->3}}");
    check("SolveAlways(1+O(x)^2 == 0, x)", //
        "{}");
  }

  @Test
  public void testSeriesCoefficientOfProductLog() {
    check("SeriesCoefficient(ProductLog(-x*Exp(x)), {x,0,6})", //
        "-328/5");
    check("Table(SeriesCoefficient(ProductLog(x+x^2), {x,0,k}), {k,0,6})" //
        + " == CoefficientList(Normal(Series(ProductLog(x+x^2), {x,0,6})), x)", //
        "True");
    check("SeriesCoefficient(ProductLog(-x*Exp(-x)), {x,0,3})", //
        "0");
  }

  @Test
  public void testSeriesOfQFactorial() {
    check("Series(QFactorial(4,q), {q,0,3})", //
        "1+3*q+5*q^2+6*q^3+O(q)^4");
    check("Series(QGamma(4,q), {q,1,1})", //
        "6+9*(-1+q)+O(-1+q)^2");
    check("SeriesCoefficient(QFactorial(5,q)/QFactorial(2,q), {q,0,3})", //
        "9");
  }

  @Test
  public void testQBinomialOfZero() {
    check("FunctionExpand({QBinomial(-2,0,q), QBinomial(n,0,q)})", //
        "{1,1}");
  }

  @Test
  public void testCancelNestedFractions() {
    check("Cancel((1-1/q)*q/(q-1))", //
        "1");
    check("Cancel((1/x-1/y)*x*y/(x-y))", //
        "-1");
    check("Cancel((1+1/x)*x*(x+2)/(x+1))", //
        "2+x");
    check("Cancel((1+1/x)*(1+x))", //
        "(1+1/x)*(1+x)");
  }

  @Test
  public void testWithoutIterationLimit() {
    check("Block({$IterationLimit=Infinity}, {FactorialPower(5,3), PowerRange(1,x^3,x)," //
        + " ContinuedFraction(17/12), (a+b)//.{a->b,b->c}, Convergents({1,2,3})})", //
        "{60,{1,x,x^2,x^3},{1,2,2,2},2*c,{1,3/2,10/7}}");
  }

  /** Without an iteration limit the time and the number of terms are still limited. */
  @Test
  public void testLargeRangesWithoutIterationLimit() {
    check("First(AbsoluteTiming(TimeConstrained(" //
        + "Block({$IterationLimit=Infinity}, Zeta(2.5,-90000000.5)), 0.1))) < 1.0", //
        "True");
    check("Block({$IterationLimit=Infinity}, Head(Zeta(2.5,-300000000.5)))", //
        "Zeta");
    check("Block({$IterationLimit=Infinity}, Zeta(2.5,-3000.5))", //
        "12.49422");
    check("Block({$IterationLimit=Infinity}, Head(PowerRange(x,x^300000000,x)))", //
        "PowerRange");
  }

  @Test
  public void testCellularAutomatonLargeWindow() {
    check("Head(CellularAutomaton({14,{2,1},{1,1}}, {{{1}},0}," //
        + " {1,{-15000,15000},{-15000,15000}}))", //
        "CellularAutomaton");
    check("Head(CellularAutomaton({14,{2,1},{1,1,1}}, {{{{1}}},0}," //
        + " {1,{-900,900},{-900,900},{-900,900}}))", //
        "CellularAutomaton");
    check("Head(CellularAutomaton({Mod(Total(Flatten({##})),2)&,{},{1,1}}, {{{1}},0}," //
        + " {1,{-15000,15000},{-15000,15000}}))", //
        "CellularAutomaton");
    // one of many steps
    check("Dimensions(CellularAutomaton(30, {{1},0}, {{300},{-5000,5000}}))", //
        "{1,10001}");
  }
}
