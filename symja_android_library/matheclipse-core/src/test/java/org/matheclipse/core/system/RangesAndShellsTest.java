package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Ranges of numerical optimizers, shells of one radius, kernels of fractional radius, infinite
 * scalars and functions applied to the sides of logical combinations.
 */
public class RangesAndShellsTest extends ExprEvaluatorTestCase {

  @Test
  public void testOptimizerRanges() {
    // {x, a, b} is the range of the single variable x, the search is not limited to it
    check("r = NMinimize((x - 3/4)^2 + 2, {x, -1, 1}); {Round(r[[1]], 10^-6), x /. r[[2]]}", //
        "{2,0.75}");
    check("NMaxValue(5 - (x + 2)^2, {x, 0, 1})", //
        "5.0");
    // a variable on which the problem doesn't depend is 0., the rules keep the given order
    check("NMinimize((u + 2)^2 + 1, {v, u})", //
        "{1.0,{v->0.0,u->-2.0}}");
    check("NMinimize({(p - 1)^2 + (q + 1)^2, p + q >= 4}, {q, p})", //
        "{8.0,{q->1.0,p->3.0}}");
    // the values belong to the variables given out of their canonical order
    check("NMinimize((t + 2)^2 + (s - 5)^2, {t, s})", //
        "{0.0,{t->-2.0,s->5.0}}");
    // the position of a single variable is a number
    check("Round(NArgMin((x - 9)^2, {x, 0, 1}), 10^-6)", //
        "9");
    check("NMinimize((x - 3)^2, {x, b, 2})", //
        "NMinimize((3-x)^2,{x,b,2})");
    check("Check(NArgMax(-(u - 2)^2, 7), failed, NArgMax::ivar)", //
        "failed");
    // an unbounded problem names the variables in the given order
    check("NMinimize(w - v, {w, v})", //
        "{-Infinity,{w->Indeterminate,v->Indeterminate}}");
    // a domain among the variables is a constraint
    check("NMinimize((u - 13/4)^2 + (v + 1)^2, {v, Element(u, Integers)})", //
        "{0.0625,{v->-1.0,u->3}}");
  }

  @Test
  public void testShellOfOneRadius() {
    check("Annulus({3, 1}, 6)", //
        "Annulus({3,1},{3,6})");
    check("SphericalShell({1, 1, 1}, s)", //
        "SphericalShell({1,1,1},{s/2,s})");
    check("Area(Annulus({0, 0}, 4))", //
        "12*Pi");
    check("Torus({1, 0, 0}, 6)", //
        "Torus({1,0,0},{3,6})");
    // the center has to be a point
    check("SphericalShell(c, 2)", //
        "SphericalShell(c,2)");
  }

  @Test
  public void testRegionList() {
    check("RegionIntersection({Ball({0, 0, 0}, 2), Ball({0, 0, 0}, 2)})", //
        "Ball({0,0,0},2)");
    check("RegionUnion({u, w})", //
        "RegionUnion(u,w)");
  }

  @Test
  public void testGaussianMatrixFractionalRadius() {
    // the radius is rounded half up, the standard deviation is half the given number
    check("Dimensions /@ {GaussianMatrix(0.3), GaussianMatrix(3/2), GaussianMatrix(3.5)}", //
        "{{1,1},{5,5},{9,9}}");
    check("Max(Abs(GaussianMatrix(2.5) - GaussianMatrix({3, 1.25})))", //
        "0.0");
    check("Round(GaussianMatrix(1/2)[[2, 2]], 10^-6)", //
        "110733/125000");
    check("GaussianMatrix(-3/2)", //
        "GaussianMatrix(-3/2)");
  }

  @Test
  public void testInfiniteScalars() {
    check("Norm(-Infinity)", //
        "Infinity");
    check("Norm(DirectedInfinity(3 - 4*I))", //
        "Infinity");
    check("Norm(ComplexInfinity)", //
        "Infinity");
    check("Norm(-Infinity, 4)", //
        "Infinity");
    // every norm of a scalar is its absolute value
    check("Norm(-5, 3)", //
        "5");
    check("Norm(-Infinity, 1/3)", //
        "Norm(-Infinity,1/3)");
    check("Union(-Infinity)", //
        "-Infinity");
    check("Intersection(DirectedInfinity(-I))", //
        "-I*Infinity");
  }

  @Test
  public void testUnitConvertOfNumbers() {
    check("UnitConvert(3, \"Percent\")", //
        "Quantity(300,\"Percent\")");
    check("UnitConvert(5/8, \"DimensionlessUnit\")", //
        "5/8");
    check("UnitConvert(4, \"Seconds\")", //
        "$Failed");
  }

  @Test
  public void testApplySidesOfConnectives() {
    check("ApplySides(g, p == q || r < s)", //
        "g(p)==g(q)||g(r)<g(s)");
    check("ApplySides(g, u > 1 && Not(w <= 2))", //
        "g(u)>g(1)&&g(w)>g(2)");
    check("ApplySides(g, p == q && t)", //
        "ApplySides(g,p==q&&t)");
    check("ApplySides(g, 2 < t <= 5 && u > 0)", //
        "g(2)<g(t)<=g(5)&&g(u)>g(0)");
    check("ApplySides(g, Nand(p == q, r > s))", //
        "g(p)==g(q)⊼g(r)>g(s)");
  }

  @Test
  public void testValuesOfFailedAssignments() {
    // no symbol to attach the rule to: the assignment gives the right-hand side
    check("UpSet(z_, 3 + 4)", //
        "7");
    // a list on the left-hand side is one rule attached to its symbols
    check("UpSet({m, n}, {5, 6}); {UpValues(m), UpValues(n)}", //
        "{{HoldPattern({m,n}):>{5,6}},{HoldPattern({m,n}):>{5,6}}}");
    check("UpSet({m -> 1}, 8)", //
        "8");
    check("UpSet(k, Return(9))", //
        "9");
    check("SetDelayed(4, 5)", //
        "$Failed");
    check("UpSetDelayed(4, 5)", //
        "4^:=5");
    check("URLEncode({\"p q\", 5})", //
        "{p%20q,5}");
    check("Matrices({3, 3}, q)", //
        "Matrices({3,3},q)");
    check("URLEncode(2.5)", //
        "2.5");
  }

  @Test
  public void testBlocksAndNonLists() {
    // a vector block is a scalar of one row and one column
    check("ArrayFlatten({{{8, 9}, {{3}}}})", //
        "{{{8,9},3}}");
    check("ArrayFlatten({{2, {7}}})", //
        "{{2,{7}}}");
    check("SymmetricDifference(k(d, b))", //
        "k(d,b)");
    check("ArrayPad(k(z), 3)", //
        "k(z)");
    // a test which doesn't give False puts the elements in order
    check("LongestOrderedSequence({6, 1, 3}, k)", //
        "{6,1,3}");
    // -1 from the test is out of order, as for Sort
    check("LongestOrderedSequence({6, 1, 3}, Order)", //
        "{1,3}");
    check("DiracComb(3, z)", //
        "DiracComb(3)*DiracComb(z)");
    check("DateValue(z, {\"Year\", \"Month\"})", //
        "{DateValue(z,Year),DateValue(z,Month)}");
    check("CenterArray(k, 1.5)", //
        "CenterArray(k,1.5)");
    check("Check(CenterArray(k, {Inherited, 1.5}), failed, CenterArray::adimsp)", //
        "failed");
    check("Options(3, 4)", //
        "Options(3,4)");
  }
}
