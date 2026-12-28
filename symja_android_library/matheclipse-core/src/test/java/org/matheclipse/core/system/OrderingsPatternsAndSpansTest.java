package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Orderings, patterns, structured derivatives, spans and degenerate regions. */
public class OrderingsPatternsAndSpansTest extends ExprEvaluatorTestCase {

  @Test
  public void testTakeLargestWithOrdering() {
    check("TakeLargest({\"b\", \"d\", \"a\"}, 2)", //
        "{d,b}");
    check("TakeSmallest({4, 1, 7, 3}, 2, Greater)", //
        "{7,4}");
    check("TakeLargest({4, 1, 7, 3}, 2, Greater)", //
        "{1,3}");
  }

  @Test
  public void testSameTest() {
    check("Gather(Range(8), Mod(#1 - #2, 4) == 0 &)", //
        "{{1,5},{2,6},{3,7},{4,8}}");
    check("Tally({2, 4, 6, 8, 5}, Mod(#1 - #2, 4) == 0 &)", //
        "{{2,2},{4,2},{5,1}}");
    check("Union({1, 2}, {2, 5}, SameTest -> f)", //
        "{1,2,2,5}");
    check("Complement({1, 2, 6}, {2, 3}, SameTest -> f)", //
        "{1,2,6}");
  }

  @Test
  public void testBetween() {
    check("Between(x, {2, 7})", //
        "2<=x<=7");
    check("Between(x, {{0, 1}, {4, 5}})", //
        "0<=x<=1||4<=x<=5");
  }

  @Test
  public void testQueryOfMissingParts() {
    check("Query(7)[{1, 2}]", //
        "Missing(PartAbsent,7)");
    check("Query(\"c\")[<|\"a\" -> 1|>]", //
        "Missing(KeyAbsent,c)");
  }

  @Test
  public void testSequencePatterns() {
    check("{8, a, 5, b} /. {OrderlessPatternSequence(a, b, y__)} :> {y}", //
        "{5,8}");
    check("{a, b, 8} /. {PatternSequence(a, x__), 8} :> {x}", //
        "{b}");
    check("{4, 5, 6, 7} /. {PatternSequence(x__, y_), z_} :> {{x}, y, z}", //
        "{{4,5},6,7}");
    check("MatchQ({4, 4, 9}, {OrderlessPatternSequence(x_, x_, y_)})", //
        "True");
  }

  @Test
  public void testDerivativesOfListArguments() {
    check("D(f({x, 3}), x)", //
        "Derivative({1,0})[f][{x,3}]");
    check("D(f({x, x^3}, x), x)", //
        "Derivative({0,0},1)[f][{x,x^3},x]+3*x^2*Derivative({0,1},0)[f][{x,x^3},x]+"
            + "Derivative({\n1,0},0)[f][{x,x^3},x]");
    check("Derivative({2, 1})[Function(u, u[[1]]^3*u[[2]]^2)][{a, b}]", //
        "12*a*b");
    check("SetPrecision(Derivative(2)[f][5], MachinePrecision)", //
        "f''(5.0)");
  }

  @Test
  public void testSpanAndAssociationSyntax() {
    check("s = 3;; ; 8;", //
        "");
    check("s", //
        "3;;All");
    check("{Span(2, All), 5}", //
        "{2;;All,5}");
    check("{1;; -> b}", //
        "{1;;All->b}");
    check("2*<|\"a\" -> 1|>", //
        "<|a->2|>");
  }

  @Test
  public void testLoopsWithBreakInCondition() {
    check("TimeConstrained(s = 0; For(i = 0, Continue(), i++, s++; If(s > 4, Break())); {i, s}, "
        + "5, \"no end\")", //
        "{0,0}");
    check("TimeConstrained(i = 0; While(If(i == 3, Break(), True), i++); i, 5, \"no end\")", //
        "3");
    check("g(n_) := Module({}, Do(Return(n, Module), {3}); 7) + 1; g(4)", //
        "5");
  }

  @Test
  public void testDegenerateRegions() {
    check("Volume(Ball({1, 2, 3}, 0))", //
        "Undefined");
    check("Area(Disk({0, 0}, {3, 0}))", //
        "Undefined");
    check("RegionMeasure(Disk({1, 2}, 0))", //
        "1");
  }

  @Test
  public void testSpheresOfBoxes() {
    check("Circumsphere(Cuboid({0, 0, 0}, {2, 4, 6}))", //
        "Sphere({1,2,3},Sqrt(14))");
    check("Insphere(Cuboid({0, 0, 0}, {4, 4, 4}))", //
        "Sphere({2,2,2},2)");
    check("Circumsphere(Rectangle({0, 0}, {6, 8}))", //
        "Sphere({3,4},5)");
  }

  @Test
  public void testHilbertCurveInThreeDimensions() {
    check("HilbertCurve(1, 3)", //
        "Line({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,1,1},{1,1,1},{1,0,1},{0,0,1}})");
    check("HilbertCurve(1, 2)", //
        "Line({{0,0},{0,1},{1,1},{1,0}})");
  }

  @Test
  public void testCoefficients() {
    check("Coefficient(5*x^2*y^2 + x*y + 7, x*y, 2)", //
        "5");
    check("Coefficient((x + 2*y)^4, x*y, 2)", //
        "24");
    check("Exponent(Sqrt(1 + x^4), x)", //
        "2");
    check("Exponent((x + x^5)^(1/2), x, Min)", //
        "5/2");
    check("Decompose(a*y^6 + b*y^3 + c, y)", //
        "{c+b*y+a*y^2,y^3}");
    check("Decompose(Sqrt(3)*y^4 + y^2, y)", //
        "{y+Sqrt(3)*y^2,y^2}");
    check("Decompose(a*y^3 + b*y, y)", //
        "{b*y+a*y^3}");
  }

  @Test
  public void testRationalize() {
    check("Rationalize(4.7, 0.25)", //
        "9/2");
    check("Rationalize(Pi, 1/50)", //
        "22/7");
    check("Rationalize(2.7, 7/10)", //
        "3");
  }

  @Test
  public void testNumbersAtInfinity() {
    check("Mod(a, Infinity)", //
        "a");
    check("Mod(Infinity, 6, 1)", //
        "Indeterminate");
    check("Gamma(Infinity, Infinity)", //
        "Indeterminate");
    check("Gamma(3*I, 0)", //
        "Indeterminate");
    check("Gamma(-3, 0, 2)", //
        "ComplexInfinity");
    check("N(Sqrt(3), Infinity)", //
        "Sqrt(3)");
    check("N({1/7, x}, Infinity)", //
        "{1/7,x}");
  }

  @Test
  public void testIncompleteBetaAtPoles() {
    check("Beta(z, -3, 7)", //
        "ComplexInfinity");
    check("Beta(1/4, -2, 5/2)", //
        "ComplexInfinity");
    check("Beta(z, -3, 2)", //
        "Beta(z,-3,2)");
  }

  @Test
  public void testAppellFunctionsWithZeroNumerator() {
    check("AppellF1(0, b, c, d, x, y)", //
        "1");
    check("AppellF2(a, 0, c, d, e, x, y)", //
        "Hypergeometric2F1(a,c,e,y)");
  }

  @Test
  public void testGroupings() {
    check("Groupings(3, f -> 2, h)", //
        "{h(f(f(1,2),3)),h(f(1,f(2,3)))}");
    check("Groupings({a, b}, Plus -> 2, Length)", //
        "{2}");
  }

  @Test
  public void testSparseBand() {
    check("SparseArray({Band({1, 1}) -> x, Band({3, -1}) -> y}, {4, 5}) // Normal", //
        "{{x,0,0,0,0},{0,x,0,0,0},{0,0,x,0,y},{0,0,0,x,0}}");
    check("ArrayRules(SparseArray({2 -> 5, 3 -> 7}, 4), 9)", //
        "{{1}->0,{2}->5,{3}->7,{4}->0,{_}->9}");
  }

  @Test
  public void testFindDivisionsOfReversedRange() {
    check("FindDivisions({9, 0}, 4)", //
        "{0,5/2,5,15/2,10}");
  }

  @Test
  public void testReleaseHoldOfHoldCompleteForm() {
    check("ReleaseHold(HoldCompleteForm(3 + 4))", //
        "7");
    check("Tr({{1, 2}, {3, 4}}, f, Infinity)", //
        "f(1,4)");
  }

  @Test
  public void testExponentOfPowersOfSums() {
    check("Exponent(Sqrt(5 + x^2) + x^4, x, List)", //
        "{1,4}");
    check("Exponent((3 + x)^n*(4 + x)^m, x)", //
        "m+n");
    check("Exponent(Sqrt(2 + x^2)*Sqrt(2 + x^5), x)", //
        "7/2");
    check("Exponent(x^2*Sqrt(2 + x^2), x)", //
        "3");
  }

  @Test
  public void testHilbertCurveOptionsAndLimits() {
    check("HilbertCurve(1, 3, DataRange -> {{0, 2}, {0, 1}, {5, 6}})", //
        "Line({{0.0,0.0,5.0},{2.0,0.0,5.0},{2.0,1.0,5.0},{0.0,1.0,5.0},{0.0,1.0,6.0},{2.0,1.0,6.0},{2.0,0.0,"
            + "6.0},{0.0,0.0,6.0}})");
    check("HilbertCurve(0, 2000000000)", //
        "HilbertCurve(0,2000000000)");
  }

  @Test
  public void testComplementOfAssociations() {
    check("Complement(<|a -> 4, b -> 7|>, <|c -> 4|>, SameTest -> Equal)", //
        "Complement(<|a->4,b->7|>,<|c->4|>,SameTest->Equal)");
  }

  @Test
  public void testBetaBetweenPoles() {
    check("Beta(1/3, 2/3, -2, 3) // N", //
        "1.06815");
    check("Beta(0.3, 0.6, -1, 2.5)", //
        "0.749872");
    check("NIntegrate(t^(-2)*(1-t)^1.5, {t, 0.3, 0.6})", //
        "0.749872");
    check("Beta(1/3, 2/3, -1, -2) // N", //
        "12.03388");
    check("NIntegrate(t^(-2)*(1-t)^(-3), {t, 1/3, 2/3})", //
        "12.03388");
  }

  @Test
  public void testReplacePartInvalidPosition() {
    check("ReplacePart({a,b,c}, {{y},{3}}->t)", //
        "{a,b,t}");
    check("ReplacePart({a,b,c}, 2.0->t)", //
        "{a,b,c}");
    check("ReplacePart({a,b,c}, {1->u,3.0->t})", //
        "{u,b,c}");
  }

  @Test
  public void testTakeLargestOfAssociations() {
    check("TakeLargest({<|a->2|>,<|a->5|>,<|a->3|>}, 2)", //
        "{<|a->5|>,<|a->3|>}");
  }

  @Test
  public void testRegionDetails() {
    check("CollinearPoints({{0,0},{0,2},{b,7}})", //
        "b==0");
    check("CoplanarPoints({{0,0,0},{2,0,0},{0,3,0},{a,b,c}})", //
        "c==0");
    check("RegionMeasure(Disk({1,1},{0,3}))", //
        "6");
    check("RegionMeasure(Disk({1,1},{0,0}))", //
        "1");
    check("Circumsphere(Cube({1,2,3},4))", //
        "Sphere({1,2,3},2*Sqrt(3))");
    check("Circumsphere(Octahedron(2))", //
        "Sphere({0,0,0},Sqrt(2))");
    check("Circumsphere(Icosahedron())", //
        "Sphere({0,0,0},Sqrt(10+2*Sqrt(5))/4)");
    check("Volume(Pyramid({{0,0,0},{3,0,0},{3,3,0},{0,3,0},{1,1,4}}))", //
        "12");
    check("Volume(Pyramid({{0,0,0},{3,0,0},{3,3,1},{0,3,0},{1,1,4}}))", //
        "Volume(Pyramid({{0,0,0},{3,0,0},{3,3,1},{0,3,0},{1,1,4}}))");
  }

  @Test
  public void testKernelsAndFactors() {
    check("IrreduciblePolynomialQ(Cos(x))", //
        "True");
    check("IrreduciblePolynomialQ(Cos(x)^2 - 1)", //
        "False");
    check("Coefficient(3*x*y - 3*x + 5, 3*x, 0)", //
        "5");
    check("Coefficient(x*y + x + 1, x*y, 0)", //
        "1+x");
    check("CrossMatrix(3/2)", //
        "{{0,0,1,0,0},{0,0,1,0,0},{1,1,1,1,1},{0,0,1,0,0},{0,0,1,0,0}}");
    check("BrayCurtisDistance(-3, 3)", //
        "Infinity");
    check("SetPrecision(Subscript(x,3) + 3, MachinePrecision)", //
        "3.0+Subscript(x,3)");
  }

  @Test
  public void testConditionInsidePattern() {
    // the test sees the names of its own pattern only
    check("MatchQ({2, 7}, {p_, q_ /; q > p})", //
        "False");
    check("MatchQ({2, 7}, {p_, q_} /; q > p)", //
        "True");
    check("MatchQ({2, 7}, {p_, q_ /; q > 5})", //
        "True");
    check("MatchQ({2, {3, 7}}, {p_, {q_, r_} /; r > q})", //
        "True");
    check("Cases({{2, 7}, {7, 2}}, {p_, q_ /; q > p})", //
        "{}");
    check("MatchQ(h(4, 5, 6), h(p_, q__ /; Length({q}) == 2))", //
        "True");
    check("Block({p = 1}, MatchQ({2, 7}, {p_, q_ /; q > p}))", //
        "True");
  }

  @Test
  public void testConditionOnNamedCompoundPattern() {
    check("MatchQ({6, {2, 9}}, {x_, p:{a_, b_} /; a < b})", //
        "True");
    check("MatchQ({6, {9, 2}}, {x_, p:{a_, b_} /; a < b})", //
        "False");
    check("Cases({h(4, {2, 9}), h(4, {9, 2})}, h(_, p:{a_, b_} /; a < b) :> p)", //
        "{{2,9}}");
    check("MatchQ({6, {8, 8}}, {x_, {r:(a_)..} /; a == 8})", //
        "True");
  }

  @Test
  public void testOrderlessPatternSequenceWithManyArguments() {
    check("MatchQ(Range(45), {OrderlessPatternSequence(___, 4, 60)})", //
        "False");
    check("MatchQ(Range(45), {OrderlessPatternSequence(___, 4, 44)})", //
        "True");
    check("MatchQ(Range(45), {OrderlessPatternSequence(y__, x_, x_)})", //
        "False");
    check("Replace(Join(Range(35), {a, b}), " //
        + "{OrderlessPatternSequence(y__Integer, z__Symbol)} :> {Length({y}), {z}})", //
        "{35,{a,b}}");
    check("Replace({4, 1, 2, 1}, {OrderlessPatternSequence(y__, x_, x_)} :> {{y}, x})", //
        "{{2,4},1}");
  }
}
