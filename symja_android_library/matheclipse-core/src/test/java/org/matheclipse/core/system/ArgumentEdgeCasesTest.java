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

  @Test
  public void testRealAndImaginaryPartsOfSumsWithNumbers() {
    check("Re(y+5-3*I)", //
        "5+Re(y)");
    check("Im(y+5-3*I)", //
        "-3+Im(y)");
    check("Re(z+1.5)", //
        "1.5+Re(z)");
    check("Im(z+7)", //
        "Im(z)");
  }

  @Test
  public void testParityOfJacobiHaversineAndBessel() {
    check("JacobiSN(-2+y,k)", //
        "-JacobiSN(2-y,k)");
    check("JacobiCN(-y,k)", //
        "JacobiCN(y,k)");
    check("JacobiNS(-y,k)", //
        "-JacobiNS(y,k)");
    check("JacobiND(-y,k)", //
        "JacobiND(y,k)");
    check("Haversine(-3+y)", //
        "Haversine(3-y)");
    check("BesselJ(3,-4+y)", //
        "-BesselJ(3,4-y)");
    check("BesselI(2,-1-y)", //
        "BesselI(2,1+y)");
  }

  @Test
  public void testFactorialPowerOfNegativeOrder() {
    check("FactorialPower(y,-1)", //
        "1/(1+y)");
    check("FactorialPower(y,0.0)", //
        "1.0");
    check("FactorialPower(y,-2)", //
        "FactorialPower(y,-2)");
    check("FactorialPower(5,-3)", //
        "1/336");
  }

  @Test
  public void testDistributeOnlyOverMatchingHead() {
    check("Distribute(g(a+b,c),Plus,f,h,k)", //
        "g(a+b,c)");
    check("Distribute(f(a+b,c),Plus,f,h,k)", //
        "h(k(a,c),k(b,c))");
  }

  @Test
  public void testOptionsOfAtomsAndListableMersenne() {
    check("Options(7)", //
        "{}");
    check("Options(\"s\", a)", //
        "{}");
    check("MersennePrimeExponent({3,4,y})", //
        "{5,7,MersennePrimeExponent(y)}");
  }

  @Test
  public void testIntervalAndLinearRecurrenceArguments() {
    check("Interval(y)", //
        "Interval(y)");
    check("Check(Interval({1,2,3}), failed)", //
        "failed");
    check("Check(LinearRecurrence({1,1},{{1,2},{3}},4), failed)", //
        "failed");
  }

  @Test
  public void testIndefiniteProductOfLinearFactor() {
    check("Product(y+3,y)", //
        "Gamma(3+y)/6");
    check("Product(3*y+1,y)", //
        "Gamma(1/3+y)/(3^(1-y)*Gamma(4/3))");
    check("Product(y+5/2,y)", //
        "8/15*Gamma(5/2+y)/Sqrt(Pi)");
    check("Product(c*y+d,y)", //
        "Pochhammer(1+d/c,-1+y)/c^(1-y)");
    check("Product(3-y,y)", //
        "Pochhammer(-2,-1+y)/(-1)^(1-y)");
    check("Product((y+2)*(y+3),y)", //
        "1/12*Gamma(2+y)*Gamma(3+y)");
    check("Product(y^2+4,y)", //
        "(Gamma(-I*2+y)*Gamma(I*2+y))/(Gamma(1-I*2)*Gamma(1+I*2))");
    check("Product(5*y,y)", //
        "Gamma(y)/5^(1-y)");
  }

  @Test
  public void testSymbolNameInequalityAndVectorsChecks() {
    check("Check(Symbol(\"x y\"), failed)", //
        "failed");
    check("Check(Symbol(\"2b\"), failed)", //
        "failed");
    check("Symbol(\"`abc\")", //
        "abc");
    check("Check(Symbol(7), failed)", //
        "failed");
    check("Check(Inequality(a,Less), failed)", //
        "failed");
    check("Check(Inequality(1,Less,2,Greater), failed)", //
        "failed");
    check("Check(Vectors(3/4), failed)", //
        "failed");
  }

  @Test
  public void testWaveletAndDistributionDefaults() {
    check("DaubechiesWavelet()", //
        "DaubechiesWavelet(2)");
    check("MeyerWavelet(5)", //
        "MeyerWavelet(5,10)");
    check("CDFWavelet() // InputForm", //
        "CDFWavelet(\"9/7\")");
    check("Check(HaarWavelet(1), failed)", //
        "failed");
    check("ExponentialPowerDistribution(k)", //
        "ExponentialPowerDistribution(k,0,1)");
  }

  @Test
  public void testDatePlusLongUnitsAndDayKinds() {
    // 2021-05-07 is a Friday, 2021-05-05 a Wednesday
    check("DatePlus({2021,5,7},{1,\"BusinessDay\"})", //
        "{2021,5,10}");
    check("DatePlus({2021,5,7},{2,\"Decade\"})", //
        "{2041,5,7}");
    check("DatePlus({2021,5,5},{-1,\"Weekend\"})", //
        "{2021,5,2}");
    check("DatePlus({2021,5,5},{1,\"Tuesday\"})", //
        "{2021,5,11}");
    check("Check(DatePlus({2021,5,5},{1,\"Fortnight\"}), failed)", //
        "failed");
  }

  @Test
  public void testUnevaluatedExpectationAndInvalidParameters() {
    check("Expectation(g(y), Distributed(y, ExponentialDistribution(2)))", //
        "Expectation(g(y),Distributed(y,ExponentialDistribution(2)))");
    check("Expectation(y^2, Distributed(y, ExponentialDistribution(2)))", //
        "1/2");
    check("Head(Mean(WishartMatrixDistribution(1/3, {{2,0},{0,2}})))", //
        "Mean");
    check("Mean(WishartMatrixDistribution(5/2, {{2,0},{0,2}}))", //
        "{{5,0},{0,5}}");
  }

  @Test
  public void testHistogramBinSpecifications() {
    check("Check(HistogramList({1,2,3},0), failed)", //
        "failed");
    check("Quiet(HistogramList({3,4}, g(z))) === HistogramList({3,4})", //
        "True");
    check("Check(HistogramList({3,4}, g(z)), failed)", //
        "failed");
  }

  @Test
  public void testMessagesOfNonIntegerSizes() {
    check("Check(LeviCivitaTensor(3/2), failed)", //
        "failed");
    check("Check(Partition({a,b,c,d},3/2), failed)", //
        "failed");
    check("Check(Tuples({a,b},2/3), failed)", //
        "failed");
    check("Check(ConstantArray(a,5/2), failed)", //
        "failed");
    check("Check(CharacteristicPolynomial({1,2,3},y), failed)", //
        "failed");
    check("Check(Simplify(y, 3), failed)", //
        "failed");
    check("Check(Refine(y, 4), failed)", //
        "failed");
    check("Check(Refine(y, \"s\"), failed)", //
        "y");
    check("Check(FindMinimum(x^2+y^2, {x,2}, {y,1,3}), failed)", //
        "failed");
    check("Check(ExponentialPowerDistribution(k, m), failed)", //
        "failed");
    check("Check(MersennePrimeExponent(-3), failed)", //
        "failed");
    check("Check(DatePlus({2022,3,4},{2.5,\"Weekday\"}), failed)", //
        "failed");
    check("Check(Mean(VarianceGammaDistribution(2,1/3,3,0)), failed)", //
        "failed");
  }

  @Test
  public void testAssumedFactsAreTrue() {
    check("Simplify(g(z), z)", //
        "g(True)");
    check("Simplify(z && w, z)", //
        "w");
    check("Refine({z, !z}, z)", //
        "{True,False}");
    check("Simplify(z, !z)", //
        "z");
    check("Simplify(h(u), h(u))", //
        "True");
  }

  @Test
  public void testUnmatchedGotoEndsEvaluation() {
    check("Goto(t); 7", //
        "Hold(Goto(t))");
    check("u=1; Goto(t); u=2", //
        "Hold(Goto(t))");
    check("u", //
        "1");
  }

  @Test
  public void testProbeAdoptionsRound78() {
    check("RegularlySampledQ({p, q, r})", //
        "True");
    check("RegularlySampledQ({2, q})", //
        "True");
    check("FactorialPower(y,-1,1)", //
        "1/(1+y)");
    check("Attributes(MersennePrimeExponent)", //
        "{Listable,Protected,ReadProtected}");
    check("Interval({3,4},z)", //
        "Interval({3,4},z)");
    check("Check(Interval({3,4},z), failed)", //
        "Interval({3,4},z)");
    check("DatePlus({2022,3,4},{2.5,\"Decade\"})", //
        "{2047,3,4}");
    check("Check(DatePlus({2022,3,4},{2,\"Weekdays\"}), failed)", //
        "failed");
    check("HistogramList({2, 6, 7, 3}, \"Sturges\")", //
        "{{2,4,6,8},{2,0,2}}");
    check("HistogramList({2, 6, 7, 3}, \"Knuth\") === HistogramList({2, 6, 7, 3})", //
        "True");
    check("HistogramList({2, 3, 4}, {{}}) === HistogramList({2, 3, 4})", //
        "True");
    check("Inequality(1,Less,2,Greater) // InputForm", //
        "Inequality(1,Less,2,Greater)");
  }

  @Test
  public void testReviewFixesRound78() {
    // logarithmic, raw and function bin specifications still draw a histogram
    check("Check(Head(Histogram({2, 4, 5, 40, 90}, {\"Log\", 4})), failed)", //
        "Graphics");
    check("Check(Head(Histogram({2, 4, 5, 9}, {\"Raw\", 2})), failed)", //
        "Graphics");
    check("Check(Head(Histogram({2, 4, 5, 9}, Function({v}, {0, 4, 8}))), failed)", //
        "Graphics");
    // a symbol with a value assumes its value; bound variables are no facts
    check("Block({w = 7}, Refine(w - 2, w))", //
        "5");
    check("Simplify(Sum(q(m), {m, 1, r}), m)", //
        "Sum(q(m),{m,1,r})");
    // start values with bounds and plain start values give one starting point each
    check("Check(Length(FindMinimum(u^2 + v^2, {u, 2}, {v, 1, -3, 3})), failed)", //
        "2");
    check("Check(MersennePrimeExponent(10^25), failed)", //
        "MersennePrimeExponent(10000000000000000000000000)");
    check("Check(Interval({1, 2, 3}, z), failed)", //
        "failed");
    // fractional longer units count in exact years
    check("DatePlus({2022,3,4}, {0.3, \"Decade\"})", //
        "{2025,3,4}");
    check("DatePlus({2022,3,4}, {0.06, \"Century\"})", //
        "{2028,3,4}");
    check("TimeConstrained(DatePlus({2022,3,4}, {900000, \"Friday\"}), 0.01)", //
        "$Aborted");
    // a vector of dates is a list of times
    check(
        "RegularlySampledQ({DateObject({2022,1,1}), DateObject({2022,1,4}), DateObject({2022,1,9})})", //
        "False");
    check(
        "RegularlySampledQ({DateObject({2022,1,1}), DateObject({2022,1,4}), DateObject({2022,1,7})})", //
        "True");
  }
}
