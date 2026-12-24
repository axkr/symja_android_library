package org.matheclipse.core.reflection.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.interfaces.IExpr;

public class AsymptoticSolveTest {


  private ExprEvaluator util;

  @BeforeEach
  public void setUp() {
    // Initialize the standard Symja expression evaluator
    util = new ExprEvaluator(false, (short) 100);
  }

  /**
   * Helper method to evaluate an input string and assert it matches the expected canonical output.
   */
  private void check(String input, String expected) {
    // Reset constant counter to ensure deterministic output for arbitrary constants
    util.getEvalEngine().setConstantCounter(1);

    IExpr result = util.eval(input);
    assertEquals(expected, result.toString());
  }

  @Test
  public void testLinearAsymptotic() {
    // Tests exact solution followed by series expansion around x -> 0
    check("AsymptoticSolve(y(x) - Exp(x) == 0, y(x), {x, 0, 3})", "{{y(x)->1+x+x^2/2+x^3/6}}");
  }

  @Test
  public void testSystemAsymptotic() {
    // Tests expansion of a system of equations
    check(
        "AsymptoticSolve({y(x) + z(x) == Sin(x), y(x) - z(x) == Cos(x)}, {y(x), z(x)}, {x, 0, 2})",
        "{{y(x)->1/2+x/2-x^2/4,z(x)->-1/2+x/2+x^2/4}}");
  }

  @Test
  public void testBasePointSpecification() {
    // y^2 == 1+x has two roots: y->1 and y->-1 at x->0.
    // Specifying the base point forces AsymptoticSolve to select only the matching branch.
    check("AsymptoticSolve(y(x)^2 == 1 + x, y(x) -> 1, {x, 0, 3})", //
        "{{y(x)->1+x/2-x^2/8+x^3/16}}");

    check("AsymptoticSolve(y(x)^2 == 1 + x, y(x) -> -1, {x, 0, 2})", //
        "{{y(x)->-1-x/2+x^2/8}}");
  }

  @Test
  public void testExpansionAtInfinity() {
    check("AsymptoticSolve(y(x) == Exp(1/x), y(x), {x, Infinity, 3})", //
        "{}");
    // Tests Laurent series expansion at Infinity
    check("AsymptoticSolve(y(x) == (x^2+1)/(x-1), y(x), {x, Infinity, 3})",
        "{}");

  }

  @Test
  public void testAlgebraicFallback() {
    // A non-linear polynomial equation: y^2 + y - 2 - x == 0
    // At x=0, y=1 is a root.
    // y = 1 + c1 x + c2 x^2
    // y^2 + y - 2 - x = (1 + 2 c1 x + 2 c2 x^2 + c1^2 x^2) + (1 + c1 x + c2 x^2) - 2 - x = 0
    // => x^1: 2 c1 + c1 - 1 = 0 => 3 c1 = 1 => c1 = 1/3
    // => x^2: 2 c2 + c1^2 + c2 = 0 => 3 c2 + 1/9 = 0 => c2 = -1/27
    check("AsymptoticSolve(y^2 + y - 2 - x == 0, y -> 1, {x, 0, 2})", //
        "{{y->1+x/3-x^2/27}}");
  }

  @Test
  public void testInvalidArguments() {
    // Missing domain/range specifications should safely return unevaluated
    check("AsymptoticSolve(y(x) == x, y(x))", "AsymptoticSolve(y(x)==x,y(x))");
  }

  @Test
  public void testBasePointInAList() {
    // {y, b} is y -> b
    check("AsymptoticSolve(y^3 + 2*y - x == 0, {y, 0}, {x, 0, 5})", //
        "{{y->x/2-x^3/16+3/128*x^5}}");
    check("AsymptoticSolve(y^2 - 3*y + 2 + x == 0, {y, 2}, {x, 0, 2})", //
        "{{y->2-x-x^2}}");
    check("AsymptoticSolve(y^2 - 3*y + 2 + x == 0, {y, 1}, {x, 0, 2})", //
        "{{y->1+x+x^2}}");
    check("AsymptoticSolve({y + z == 2*x, y - z == x^2}, {{y, z}, {0, 0}}, {x, 0, 3})", //
        "{{y->x+x^2/2,z->x-x^2/2}}");
    // one equation doesn't determine two variables: b is a base point
    check("AsymptoticSolve(y^2 == b^2 + 3*x, {y, b}, {x, 0, 2})", //
        "{{y->b+3/2*x/b-9/8*x^2/b^3}}");
    // two variables have no base points
    check("AsymptoticSolve({y + z == 2*x, y - z == x^2}, {y, z}, {x, 0, 3})", //
        "{{y->x+x^2/2,z->x-x^2/2}}");
  }

  @Test
  public void testInfiniteBasePoint() {
    // both solutions are finite at x == 0
    check("AsymptoticSolve(y^2 - 5*y + 6 - x == 0, {y, Infinity}, {x, 0, 2})", //
        "{}");
    check("AsymptoticSolve(y^2 - 5*y + 6 - x == 0, y -> Infinity, {x, 0, 2})", //
        "{}");
    // the other solution tends to 2; -1/x has different infinite limits from both sides
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, {y, Infinity}, {x, 0, 1})", //
        "{}");
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, {y, -Infinity}, {x, 0, 1})", //
        "{}");
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, {y, ComplexInfinity}, {x, 0, 1})", //
        "{{y->-1/x}}");
    check("AsymptoticSolve(x^2*y - 1 - x == 0, {y, Infinity}, {x, 0, 1})", //
        "{{y->1/x^2}}");
    check("AsymptoticSolve(c*x*y - 1 == 0, {y, ComplexInfinity}, {x, 0, 2})", //
        "{{y->1/(c*x)}}");
    check("AsymptoticSolve(c*x*y - 1 == 0, {y, Infinity}, {x, 0, 2})", //
        "{}");
  }

  @Test
  public void testBasePointWithParameters() {
    // the exact solutions contain C(1) or Sqrt(c^2)
    check("AsymptoticSolve(Tan(y) == x, {y, 0}, {x, 0, 3})", //
        "{{y->x-x^3/3}}");
    check("AsymptoticSolve(Exp(2*y) == 1 + x, {y, 0}, {x, 0, 2})", //
        "{{y->x/2-x^2/4}}");
    check("AsymptoticSolve(y^2 - 4*c^2 - x == 0, {y, -2*c}, {x, 0, 2})", //
        "{{y->-2*c-x/(4*c)+x^2/(64*c^3)}}");
    // no solution goes through {0, 2}
    check("AsymptoticSolve(Tan(y) == x, {y, 2}, {x, 0, 3})", //
        "{}");
    // powers of Sqrt(x)
    check("AsymptoticSolve(Cosh(y) == 1 + 2*x, {y, 0}, {x, 0, 2})", //
        "{{y->-2*Sqrt(x)+x^(3/2)/3},{y->2*Sqrt(x)-x^(3/2)/3}}");
    check("AsymptoticSolve(Cos(y) == 1 - x, {y, 2*Pi}, {x, 0, 1})", //
        "{{y->2*Pi-Sqrt(2)*Sqrt(x)},{y->2*Pi+Sqrt(2)*Sqrt(x)}}");
    check("AsymptoticSolve(Sin(y) == x, {y, Pi}, {x, 0, 3})", //
        "{{y->Pi-x-x^3/6}}");
  }

  @Test
  public void testDivergentBranches() {
    // the order counts from the leading power
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, y, {x, 0, 1})", //
        "{{y->2-4*x},{y->-1/x}}");
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, y, {x, 0, 2})", //
        "{{y->2-4*x+16*x^2},{y->-2-1/x}}");
    check("AsymptoticSolve(x*y^2 + y - 2 == 0, y, {x, 0, 0})", //
        "{{y->2},{y->-1/x}}");
    check("AsymptoticSolve(x*y^2 - 1 - x == 0, y, {x, 0, 1})", //
        "{{y->-1/Sqrt(x)},{y->1/Sqrt(x)}}");
    // a cubic equation without the nested radicals of its exact solution
    check("AsymptoticSolve(x*y^3 + y - 1 == 0, y, {x, 0, 1})", //
        "{{y->1-x},{y->-1/2-I/Sqrt(x)},{y->-1/2+I/Sqrt(x)}}");
    check("AsymptoticSolve(x*y^7 + y^3 - 1 + x == 0, {y, ComplexInfinity}, {x, 0, 0})[[{1, 4}]]", //
        "{{y->-(-1)^(1/4)/x^(1/4)},{y->(-1)^(3/4)/x^(1/4)}}");
    check("AsymptoticSolve(x*y^3 + y - 1 == 0, {y, ComplexInfinity}, {x, 0, 1})", //
        "{{y->-1/2-I/Sqrt(x)},{y->-1/2+I/Sqrt(x)}}");
    check("AsymptoticSolve(x*y^3 + y - 1 == 0, {y, 1}, {x, 0, 1})", //
        "{{y->1-x}}");
    // a rational equation with a pole at the expansion point
    check("AsymptoticSolve(y^2 == (1 + x)/(x - 3)^2, y, {x, 3, 1})", //
        "{{y->-2/(-3+x)},{y->2/(-3+x)}}");
    // no series in powers of x
    check("AsymptoticSolve(y == Sin(1/x), y, {x, 0, 1})", //
        "AsymptoticSolve(y==Sin(1/x),y,{x,0,1})");
  }

  @Test
  public void testMultipleRoots() {
    // the leading coefficients of the divergent solutions are double roots
    check("AsymptoticSolve(x^2*y^7 + 2*x*y^5 + y^3 - 1 + x == 0, y, {x, 0, 1}) // Length", //
        "7");
    check(
        "AsymptoticSolve(x^2*y^7 + 2*x*y^5 + y^3 - 1 + x == 0, {y, ComplexInfinity}, {x, 0, 1})[[1]]", //
        "{y->-I/Sqrt(x)-1/2*(-1)^(1/4)*x^(1/4)}");
    // 0 is a double root at x == 0
    check("AsymptoticSolve(y^5 - y^2 + x == 0, {y, 0}, {x, 0, 2})", //
        "{{y->-Sqrt(x)+x^2/2},{y->Sqrt(x)+x^2/2}}");
    check("AsymptoticSolve(y^5 - y^2 + x == 0, y, {x, 0, 2}) // Length", //
        "5");
    check("AsymptoticSolve(y^5 - y^2 + x^3 == 0, {y, 0}, {x, 0, 2})", //
        "{{y->-x^(3/2)},{y->x^(3/2)}}");
    // the solutions differ in the second term
    check("AsymptoticSolve((y^2 - 2*x)^2 == x^3 + y^7, {y, 0}, {x, 0, 1})[[{1, 2}]]", //
        "{{y->-Sqrt(2)*Sqrt(x)-x/(2*Sqrt(2))},{y->-Sqrt(2)*Sqrt(x)+x/(2*Sqrt(2))}}");
    check("AsymptoticSolve((y - 1)^3*(y^3 + 2) == x^2, {y, 1}, {x, 0, 2})[[1]]", //
        "{y->1+x^(2/3)/3^(1/3)-x^(4/3)/(3*3^(2/3))}");
    // a multiple factor of the equation is one solution
    check("AsymptoticSolve((x*y - 1)^2*(y^5 + y^3 + 3 - x) == 0, {y, ComplexInfinity}, {x, 0, 1})", //
        "{{y->1/x}}");
  }

  @Test
  public void testUndeterminedCoefficients() {
    // x^2 doesn't determine the coefficient of x^3 in y before the equation is expanded to x^4
    check("AsymptoticSolve(Cos(y) == 1 - 2*x^2, {y, 0}, {x, 0, 3})", //
        "{{y->-2*x-x^3/3},{y->2*x+x^3/3}}");
    // roots of a polynomial whose degree drops at x == 0
    check("AsymptoticSolve(x*y^7 + y^3 - 1 + x == 0, {y, 1}, {x, 0, 2})", //
        "{{y->1-2/3*x+10/9*x^2}}");
    check("AsymptoticSolve(x*y^7 + y^3 - 1 + x == 0, y, {x, 0, 2}) // Length", //
        "7");
    // 0 is a double root at x == 0
    check("AsymptoticSolve(y^2 - x^2 - y^5 == 0, y, {x, 0, 4}) // Length", //
        "5");
  }
}
