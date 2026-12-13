package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Differences and Ratios with a step, domain declarations in Reduce, kernels in PolynomialGCD and
 * the checks of invalid arguments.
 */
public class StepsAndDeclarationsTest extends ExprEvaluatorTestCase {

  @Test
  public void testPolynomialGCDOfFunctionKernels() {
    // h(t) is a variable of the polynomials, the content 3 is kept
    check("PolynomialGCD(6*h(t), 9*h(t)^3)", //
        "3*h(t)");
    check("PolynomialGCD(h(t)^2 - 4, 2*h(t) + 4)", //
        "2+h(t)");
    // the sign of a negative factor is a unit
    check("PolynomialGCD(-3*y)", //
        "3*y");
    check("PolynomialLCM(-5*z)", //
        "5*z");
    // a single polynomial is normalized like a common divisor
    check("PolynomialGCD(2 - w)", //
        "-2+w");
    check("PolynomialLCM(6 - 3*w)", //
        "-6+3*w");
    // an algebraic or complex content is kept, only the sign changes
    check("PolynomialGCD(-Sqrt(3)*w)", //
        "Sqrt(3)*w");
    check("PolynomialGCD(I*w)", //
        "I*w");
    check("PolynomialGCD(0)", //
        "0");
    // the options are passed on
    check("PolynomialGCD(2*w + 1, Modulus -> 2)", //
        "1");
  }

  @Test
  public void testConditionalDefinitionThroughAValue() {
    check("g = h; g(t_) /; t < 0 := -1; {h(-2), h(3)}", //
        "{-1,h(3)}");
  }

  @Test
  public void testMapAtNestedPositions() {
    // the inner position is mapped before the outer one
    check("MapAt(f, {{p, q, r}, {s, t}}, {{2}, {2, 1}})", //
        "{{p,q,r},f({f(s),t})}");
  }

  @Test
  public void testDifferencesAndRatiosWithAStep() {
    check("Differences({2, 5, 11, 23}, 1, 2)", //
        "{9,18}");
    check("Differences({2, 5, 11}, 1, 0)", //
        "{0,0,0}");
    check("Differences({2, 5, 11, 23}, 1, -2)", //
        "{-9,-18}");
    check("Differences({{1, 5}, {2, 9}}, {1, 1})", //
        "{{3}}");
    check("Ratios({2, 6, 18, 54}, 1, 2)", //
        "{9,9}");
    check("Ratios({2, 6, 18}, 1, -1)", //
        "{1/3,1/3}");
    // an empty list or the fixed point of step 0 ends the passes
    check("Differences({3, 1}, {1500000000})", //
        "{}");
    check("Ratios({2, 8, 32}, 900000000, 0)", //
        "{1,1,1}");
    // more levels than the array has
    check("Differences({3, 1, 4}, {1, 1})", //
        "Differences({3,1,4},{1,1})");
  }

  @Test
  public void testDegreesMinutesSeconds() {
    check("DMSList(E)", //
        "{2,43,60*(-43+60*(-2+E))}");
    // the components of a negative angle are the negated ones of the opposite angle
    check("DMSList(-Pi)", //
        "{-3,-8,-60*(-8+60*(-3+Pi))}");
    check("DMSList(w)", //
        "DMSList(w)");
    // a plain string gives all three components
    check("FromDMS(\"7 15 0\")", //
        "29/4");
    check("FromDMS(\"7 15\")", //
        "FromDMS(7 15)");
  }

  @Test
  public void testHankelNegativeOrder() {
    check("HankelH1(-3, z)", //
        "-HankelH1(3,z)");
    check("HankelH2(-4, z)", //
        "HankelH2(4,z)");
    check("HankelH1(-3, 2)", //
        "-HankelH1(3,2)");
  }

  @Test
  public void testReduceDomainDeclarations() {
    check("Reduce(Element(u, Integers) && v^2 == 4, {u, v})", //
        "u∈Integers&&(v==-2||v==2)");
    check("Reduce(Element(u | v, Integers) && u + v == 3 && u > 1 && v > 0, {u, v})", //
        "u==2&&v==1");
    // a complex variable takes every value, a prime is at least 2
    check("Reduce(Element(u, Complexes) && v > 5, {u, v})", //
        "v>5");
    check("Reduce(Element(u, Primes) && v < 0, {u, v})", //
        "u∈Primes&&u>=2&&v<0");
    // the options apply to the rest of the statement
    check("r = Reduce(Element(w, Integers) && t^3 - 4*t + 1 == 0, {w, t}, Cubics -> True); "
        + "{Head(r), FreeQ(r, Root)}", //
        "{And,True}");
  }

  @Test
  public void testArgumentsOfAnyHead() {
    check("DeleteDuplicates(g(3, 4, 3))", //
        "g(3,4)");
    check("DeleteDuplicatesBy(g(1, -1, 2), Abs)", //
        "g(1,2)");
    check("AnglePath(s, {3})", //
        "{{0,0},{Cos(3+s),Sin(3+s)}}");
    check("UnitDimensions(E)", //
        "{}");
    check("PositionLargest(g(4, 9, 9))", //
        "{2,3}");
    // the bytes of a byte array
    check("Max(ByteArray({3, 200}), 7)", //
        "200");
    // the lists of strings are joined before the non-string argument
    check("StringJoin(\"u\", {\"v\"}, 2)", //
        "uv<>2");
    check("Matrices(4)", //
        "Matrices({4,4},Complexes,{})");
    check("Matrices({3, 3}, Antisymmetric({1, 2}))", //
        "Matrices({3,3},Complexes,Antisymmetric({1,2}))");
    check("CylindricalDecomposition(y^2 < 1 && Element(y, Reals), y)", //
        "-1<y<1");
    // rational functions, radicals and absolute values are algebraic
    check("CylindricalDecomposition(1/y > 4, y)", //
        "0<y<1/4");
    check("CylindricalDecomposition(Sqrt(y) < 3, y)", //
        "y>=0&&y<9");
    check("CylindricalDecomposition(Abs(y) < 2, y)", //
        "-2<y<2");
    check("StringJoin({}, y)", //
        "StringJoin(y)");
    // the fourth argument of TraceScan is applied after the evaluation
    check("Module({c = 0}, TraceScan(Null &, 2 + 3, _, (c++) &); c)", //
        "2");
  }

  @Test
  public void testInvalidArgumentsStayUnevaluated() {
    // SetAttributes: Argument 7 at position 2 is expected to be a symbol.
    check("SetAttributes(w, 7)", //
        "SetAttributes(w,7)");
    check("ClearAttributes(w, {\"b\"})", //
        "ClearAttributes(w,{b})");
    check("Unique(w, 5)", //
        "Unique(w,5)");
    check("SatisfiabilityInstances(p && q, {p, q}, z)", //
        "SatisfiabilityInstances(p&&q,{p,q},z)");
    check("CylindricalDecomposition(y^3, y)", //
        "CylindricalDecomposition(y^3,y)");
    check("CylindricalDecomposition(Cos(y) < 0, y)", //
        "CylindricalDecomposition(Cos(y)<0,y)");
    check("MidDate({2021}, \"Month\", 2)", //
        "MidDate({2021},Month,2)");
    check("PositionSmallest({}, -2)", //
        "PositionSmallest({},-2)");
    check("MaximalBy(g(1, 2), f)", //
        "MaximalBy(g(1,2),f)");
    check("CountsBy(<|a -> 1|>, f)", //
        "CountsBy(<|a->1|>,f)");
    check("TautologyQ(p || !p, {p, False})", //
        "TautologyQ(p||!p,{p,False})");
    check("CoefficientRules(\"c\")", //
        "CoefficientRules(c)");
  }
}
