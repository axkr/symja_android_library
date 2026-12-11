package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Edge-case arguments of built-in functions: invalid geometry, empty specifications, options. */
public class ArgumentEdgeCasesTest extends ExprEvaluatorTestCase {

  @Test
  public void testTriangleChecks() {
    // a side not shorter than the sum of the other two
    check("Check(SSSTriangle(2,3,7), failed, SSSTriangle::tri)", //
        "failed");
    check("SSSTriangle(3,4,5)", //
        "Triangle({{0,0},{5,0},{16/5,12/5}})");
    check("Check(SSSTriangle(-1,2,3), failed, SSSTriangle::nps)", //
        "failed");
    check("Check(SSSTriangle(y,{2},3), failed, SSSTriangle::nps)", //
        "failed");
    // a complex side has no triangle inequality
    check("Check(SSSTriangle(1,3,3+I), failed, SSSTriangle::tri)", //
        "SSSTriangle(1,3,3+I)");
    // invalid SAS arguments leave the triangle unevaluated without a message
    check("Check(SASTriangle(3,-2,1), failed)", //
        "SASTriangle(3,-2,1)");
    check("Check(SASTriangle(2,4,3), failed)", //
        "SASTriangle(2,4,3)");
    check("Check(AASTriangle(1,1/2,-3), failed, AASTriangle::nps)", //
        "failed");
    check("Check(ASATriangle({1},2,1/2), failed, ASATriangle::npa)", //
        "failed");
    check("AASTriangle(4,y,2)", //
        "Triangle({{0,0},{2*Csc(4)*Sin(4+y),0},{2*Cot(4)*Sin(y),2*Sin(y)}})");
  }

  @Test
  public void testSatisfiabilityOfPureFunctions() {
    check("SatisfiabilityInstances(Function({p,q}, p && !q))", //
        "{{True,False}}");
    check("SatisfiabilityInstances(#1 && #2 &, All)", //
        "{{True,True}}");
    check("SatisfiabilityCount(#1 || #2 || #3 &)", //
        "7");
    check("SatisfiableQ(#1 && !#1 &)", //
        "False");
    check("TautologyQ(#1 || !#1 &)", //
        "True");
    check("Check(SatisfiabilityInstances(y^2+3), failed, SatisfiabilityInstances::bfun)", //
        "failed");
  }

  @Test
  public void testDefiniteIntegralWithConstantBoole() {
    check("Integrate(Boole(z>1)*x^2, {x,0,2})", //
        "8/3*Boole(z>1)");
  }

  @Test
  public void testEmptyAndNegativeSpecifications() {
    check("Minors({{1,2},{3,4}}, -2)", //
        "{}");
    check("IntegerQ(RandomInteger({1,2}, {}))", //
        "True");
    check("Head(RandomReal({1,2}, {}))", //
        "Real");
    check("NumericQ(RandomComplex({1,2}, {}))", //
        "True");
    check("SeedRandom(7, {}); r = RandomInteger(100); SeedRandom(7); r == RandomInteger(100)", //
        "True");
    check("Volume({})", //
        "{}");
    check("Perimeter({Disk(), Rectangle()})", //
        "{2*Pi,4}");
    check("Area({Disk(), Rectangle()})", //
        "{Pi,1}");
  }

  @Test
  public void testChopInfiniteTolerance() {
    check("Chop({2.0*10^-30, 3.5, 2, x}, Infinity)", //
        "{0,0,2,x}");
  }

  @Test
  public void testOptions() {
    check("Total({1,2,3}, Method -> \"CompensatedSummation\")", //
        "6");
    check("h(1) = 2; h(0) = 3; DownValues(h, Sort -> True)", //
        "{HoldPattern(h(0)):>3,HoldPattern(h(1)):>2}");
    check("DownValues(h, Sort -> 3)", //
        "DownValues(h,Sort->3)");
  }

  @Test
  public void testSubsequencesLengthSpecifications() {
    check("Subsequences({a,b,c,d}, {3,1,-1})", //
        "{{a,b,c},{b,c,d},{a,b},{b,c},{c,d},{a},{b},{c},{d}}");
    check("Subsequences({a,b,c}, {1,Infinity})", //
        "{{a},{b},{c},{a,b},{b,c},{a,b,c}}");
    check("Subsequences({a,b,c,d,e}, {10^20,1,-2})", //
        "{{a,b,c,d},{b,c,d,e},{a,b},{b,c},{c,d},{d,e}}");
    check("Subsequences({a,b,c,d}, {7,0,-3})", //
        "{{a,b,c,d},{a},{b},{c},{d}}");
    check("Subsequences({a,b,c}, 10^30)", //
        "{{},{a},{b},{c},{a,b},{b,c},{a,b,c}}");
  }

  @Test
  public void testDayCountRoundsInEitherOrder() {
    check("DayCount({2021,3,1}, {2021,2,1})", //
        "28");
    check("DayCount({2021,3,1}, {2021,3,6,12,0,0})", //
        "6");
    check("DayCount({2021,3,1}, {2021,3,7,12,0,0})", //
        "6");
    check("DayCount({2021,3,1,22,0,0}, {2021,3,2,2,0,0})", //
        "0");
    check("DayCount({2021,3,31}, {2021,3,1}, \"Weekend\")", //
        "8");
  }

  @Test
  public void testTimelinePlotFarFromNow() {
    check("Head(TimelinePlot({3.0*10^19, 7.0*10^19}))", //
        "Graphics");
  }

  @Test
  public void testDirectedEdgeOperands() {
    check("DirectedEdge(a:>b, c)", //
        "(a:>b)->c");
    check("DirectedEdge(DirectedEdge(a,b), c)", //
        "(a->b)->c");
    check("DirectedEdge(a, DirectedEdge(b,c))", //
        "a->b->c");
  }

  @Test
  public void testNumericQListArgument() {
    check("SetAttributes(nf, NumericFunction); NumericQ(nf(1, {1,2}))", //
        "False");
    check("NumericQ(nf(1, 2))", //
        "True");
    check("NumericQ(HypergeometricPFQ({1,2}, {3}, 1/2))", //
        "True");
  }

  @Test
  public void testParallelSumAndProduct() {
    check("ParallelSum(i*j, {i,1,4}, {j,1,2})", //
        "30");
    check("ParallelProduct(i+j, {i,1,2}, {j,1,2})", //
        "72");
    check("ParallelSum(1/i^2, {i,1,Infinity})", //
        "Pi^2/6");
  }

  @Test
  public void testSymbolicInfinitePowers() {
    check("Check(y^Infinity, failed)", //
        "failed");
    check("(c+1)^(-Infinity)", //
        "Indeterminate");
    check("3^Infinity", //
        "Infinity");
    // Limit decides the symbolic base itself
    check("Limit(b^k, k -> Infinity)", //
        "ConditionalExpression(Infinity,Log(b)>0)");
  }

  @Test
  public void testInnermostSymbolicCount() {
    check("Sum(k, {k,1,4}, {m})", //
        "10*m");
    check("Product(k, {k,1,3}, {m})", //
        "6^(-1+m)");
    // an outer symbolic count leaves the call
    check("Sum(y, {m}, {3})", //
        "Sum(y,{m},{3})");
  }

  @Test
  public void testDerivativesOfRules() {
    check("D(y -> y^4, y)", //
        "1->4*y^3");
    check("D(y :> y^3, y)", //
        "1:>3*y^2");
    check("Dt(a -> b^2)", //
        "Dt(a)->2*b*Dt(b)");
    check("Dt(a :> b^3)", //
        "Dt(a):>3*b^2*Dt(b)");
  }

  @Test
  public void testInvalidArgumentMessages() {
    check("Check(Do(i, {i,Infinity,1}), failed, Do::iterb)", //
        "failed");
    check("ExtendedGCD()", //
        "{0,{}}");
    check("Check(DuplicateFreeQ(5, x), failed, DuplicateFreeQ::normal)", //
        "failed");
    check("DuplicateFreeQ(g(1,1))", //
        "False");
    check("Check(ShiftRegisterSequence(0, 4), failed, ShiftRegisterSequence::rlpec)", //
        "failed");
    check("Check(FromLetterNumber({2,b}), failed, FromLetterNumber::nlst)", //
        "failed");
    check("Check(Subsequences({x,y}, {Infinity}), failed, Subsequences::nninfseq)", //
        "failed");
    check("Check(Subsequences({x,y}, {1,2,0}), failed, Subsequences::nninfseq)", //
        "failed");
    check("Total({{1,1},{2,2}}, 2, Method -> \"x\")", //
        "6");
    check("g(2) = 5; Check(DownValues(g, Sort -> x), failed, DownValues::opttf)", //
        "failed");
  }

  @Test
  public void testFreeBooleFactorBesideBooleOfVariable() {
    check("Integrate(Boole(w>0)*Boole(x>1)*x^2, {x,0,3})", //
        "26/3*Boole(w>0)");
  }

  @Test
  public void testWeierstrassThreadsOverList() {
    check("WeierstrassZeta({u,v}, {2,3})", //
        "{WeierstrassZeta(u,{2,3}),WeierstrassZeta(v,{2,3})}");
    check("WeierstrassP({u,v}, {2,3})", //
        "{WeierstrassP(u,{2,3}),WeierstrassP(v,{2,3})}");
  }
}
