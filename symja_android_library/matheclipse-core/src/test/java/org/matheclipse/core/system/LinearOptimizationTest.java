package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tests built-in functions */
public class LinearOptimizationTest extends ExprEvaluatorTestCase {

  @Test
  public void testLinearOptimization() {
    // rational numbers only: exact values
    check("LinearOptimization(x + y, {x + 2*y >= 3,  x >= 0, y >= 0}, {x, y})", //
        "{x->0,y->3/2}");
    check("LinearOptimization(x/3 + y, {x + y >= 1/7, x >= 0, y >= 0}, {x, y})", //
        "{x->1/7,y->0}");
    // a machine number gives machine numbers
    check("LinearOptimization(0.5*x + y, {x + y >= 1, x >= 0, y >= 0}, {x, y})", //
        "{x->1.0,y->0.0}");
    // message LinearOptimization: There are no points which satisfy the constraints.
    check("LinearOptimization(x + y, {x + 2*y >= 3,  x < 0, y < 0}, {x, y})", //
        "{x->Indeterminate,y->Indeterminate}");
    // message LinearOptimization: The constraint x!=1 is not convex.
    // the minimum {x->0,y->3/2} of the problem without the constraint is no answer
    check("LinearOptimization(x + y, {x + 2*y >= 3, x != 1, x >= 0, y >= 0}, {x, y})", //
        "LinearOptimization(x+y,{x+2*y>=3,x!=1,x>=0,y>=0},{x,y})");
    // integer domains: minimize -5x-4y with 6x+4y<=26, x+2y<=6, x,y>=0
    // over the reals the vertex (3.5, 1.25)
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y})", //
        "{x->7/2,y->5/4}");
    // x integer: x=4, y<=0.5 gives -22, x=3, y<=1.5 only -21
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {Element(x,Integers), y})", //
        "{x->4,y->1/2}");
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y}, {Integers, Reals})", //
        "{x->4,y->1/2}");
    // both integers: (4,0) is the only point of value -20, none has -21 or less
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y}, Integers)", //
        "{x->4,y->0}");
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, Element({x, y}, Integers))", //
        "{x->4,y->0}");
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, "
        + "{Element(x,Integers), Element(y,Integers)})", //
        "{x->4,y->0}");
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y}, Reals)", //
        "{x->7/2,y->5/4}");
    // message LinearOptimization: Complexes is not a valid domain specification; Reals is used
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y}, Complexes)", //
        "{x->7/2,y->5/4}");
    // no integer x with 2x==1
    check("LinearOptimization(x+y, {2*x==1}, {x, y}, Integers)", //
        "{x->Indeterminate,y->Indeterminate}");
    // message LinearOptimization: The problem is unbounded.
    check("LinearOptimization(-x-y, {x-y<=1}, {x, y})", //
        "{x->Indeterminate,y->Indeterminate}");
    check("LinearOptimization(-x-y, {x-y<=1}, {x, y}, \"PrimalMinimumValue\")", //
        "-Infinity");
    // message LinearOptimization: The variable x is given in the domains Integers and Reals.
    check("Head(LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {Element(x,Reals), y}, "
        + "Integers))", //
        "LinearOptimization");
    // the same domain twice is no conflict
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {Element(x,Integers), y}, "
        + "{Integers, Reals})", //
        "{x->4,y->1/2}");
    // a list of domains of the wrong length
    check("LinearOptimization(-5*x-4*y, {6*x+4*y<=26, x+2*y<=6, x>=0, y>=0}, {x, y}, {Integers})", //
        "LinearOptimization(-5*x-4*y,{6*x+4*y<=26,x+2*y<=6,x>=0,y>=0},{x,y},{Integers})");
    // Method -> "ORTools" without the matheclipse-or-tools module uses the default method
    check("LinearOptimization(x + y, {x + 2*y >= 3,  x >= 0, y >= 0}, {x, y}, "
        + "Method->\"ORTools\")", //
        "{x->0,y->3/2}");
  }

  @Test
  public void testLinearOptimizationConstraintForms() {
    // chained bounds, constants on the left, And inside the list or as the constraints
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y})", //
        "{x->1,y->2}");
    check("LinearOptimization(2*x - 3*y, {-5 <= y, 2 >= y, 1 <= x, x <= 4}, {x, y})", //
        "{x->1,y->2}");
    check("LinearOptimization(2*x - 3*y, {y >= -5 && y <= 2, x >= 1, x <= 4}, {x, y})", //
        "{x->1,y->2}");
    check("LinearOptimization(2*x - 3*y, -5 <= y <= 2 && 1 <= x <= 4, {x, y})", //
        "{x->1,y->2}");
    // a strict bound which isn't active at the minimum
    check("LinearOptimization(2*x - 3*y, {Inequality(-5, Less, y, LessEqual, 2), 1 <= x <= 4}, "
        + "{x, y})", //
        "{x->1,y->2}");
    // sides with variables on both sides
    check("LinearOptimization(x + y, {x + 1 >= 2*y - 3, y >= 3, x <= 7}, {x, y})", //
        "{x->2,y->3}");

    // the variables are free, a single variable is a valid objective
    check("LinearOptimization(x + y, {x >= -3, y >= -2}, {x, y})", //
        "{x->-3,y->-2}");
    check("LinearOptimization(y, {y >= -7/2}, {y})", //
        "{y->-7/2}");
    // an objective with a constant term
    check("LinearOptimization(x + 2*y + 5, {x >= 1, y >= 1}, {x, y}, \"PrimalMinimumValue\")", //
        "8");
    // message LinearOptimization: There are no points which satisfy the constraints.
    check("LinearOptimization(y, {y <= -3, y >= 1}, {y})", //
        "{y->Indeterminate}");
    check("LinearOptimization(y, {y <= -3, y >= 1}, {y}, \"PrimalMinimumValue\")", //
        "Infinity");

    // properties
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y}, "
        + "\"PrimalMinimumValue\")", //
        "-4");
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y}, "
        + "{\"PrimalMinimumValue\", \"PrimalMinimizer\", \"PrimalMinimizerRules\"})", //
        "{-4,{1,2},{x->1,y->2}}");
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y}, Integers, "
        + "\"PrimalMinimizerVector\")", //
        "{1,2}");
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y}, Reals, "
        + "\"PrimalMinimumValue\", Method -> \"ORTools\")", //
        "-4");
    // message LinearOptimization: Dual is not a valid property.
    check("LinearOptimization(2*x - 3*y, {-5 <= y <= 2, 1 <= x <= 4}, {x, y}, \"Dual\")", //
        "LinearOptimization(2*x-3*y,{-5<=y<=2,1<=x<=4},{x,y},Dual)");

    // message LinearOptimization: The constraint x*y<=1 is not convex.
    check("LinearOptimization(x + y, {x*y <= 1, x >= 0}, {x, y})", //
        "LinearOptimization(x+y,{x*y<=1,x>=0},{x,y})");
    // message LinearOptimization: The objective function x^2+y is not a numeric valued linear
    // function of the variables {x,y}.
    check("LinearOptimization(x^2 + y, {x >= 0, y >= 0}, {x, y})", //
        "LinearOptimization(x^2+y,{x>=0,y>=0},{x,y})");
  }

  @Test
  public void testLinearOptimizationNumericConstants() {
    check("LinearOptimization(y, {y >= Sqrt(3)}, {y})", //
        "{y->1.73205}");
    check("LinearOptimization(2*x + y, {x + y >= E, x >= 0, y >= 0}, {x, y})", //
        "{x->0.0,y->2.71828}");
    check("LinearOptimization(Sqrt(2)*x + y + Pi, {x >= 1, y >= 1}, {x, y}, "
        + "\"PrimalMinimumValue\")", //
        "5.55581");
    // message LinearOptimization: The constraint x>=a is not convex.
    check("LinearOptimization(x, {x >= a}, {x})", //
        "LinearOptimization(x,{x>=a},{x})");
  }

  @Test
  public void testLinearOptimizationStrictInequalities() {
    // integer valued sides: x < 4 is x <= 3, x > -2 is x >= -1
    check("LinearOptimization(-x, {-2 < x < 4}, {x}, Integers)", //
        "{x->3}");
    check("LinearOptimization(x, {-2 < x < 4}, {x}, Integers)", //
        "{x->-1}");
    check("LinearOptimization(-x - y, {2*x + 2*y < 7, x >= 0, y >= 0}, {x, y}, Integers, "
        + "\"PrimalMinimumValue\")", //
        "-3");
    check("LinearOptimization(-x, {x < 5/2}, {x}, Integers)", //
        "{x->2}");
    // other strict inequalities which leave points of the region: the minimizer of the closure
    check("LinearOptimization(x, {x > 2}, {x})", //
        "{x->2}");
    check("LinearOptimization(x, {x > 2}, {x}, \"PrimalMinimumValue\")", //
        "2");
    check("LinearOptimization(x + y, {x + y > 1, x >= 0}, {x, y}, {Integers, Reals})", //
        "{x->0,y->1}");
    check("LinearOptimization(x, {x > Sqrt(2)}, {x})", //
        "{x->1.41421}");
    // the strict bound isn't active at the minimum
    check("LinearOptimization(x, {x > 2, x >= 3}, {x})", //
        "{x->3}");
    // message LinearOptimization: There are no points which satisfy the constraints.
    check("LinearOptimization(x, {x > 2, x <= 2}, {x})", //
        "{x->Indeterminate}");
    check("LinearOptimization(x + y, {x + y < 1, x + y >= 1}, {x, y}, {Integers, Reals})", //
        "{x->Indeterminate,y->Indeterminate}");
  }

  @Test
  public void testLinearOptimizationIntegerUnbounded() {
    // the problem without integer conditions is unbounded, but there is no integer point
    check("LinearOptimization(x + y, {4*x == 1, y <= 3}, {x, y}, Integers)", //
        "{x->Indeterminate,y->Indeterminate}");
    check("LinearOptimization(x + y, {4*x == 1, y <= 3}, {Element(x, Integers), y}, "
        + "\"PrimalMinimumValue\")", //
        "Infinity");
    // message LinearOptimization: The problem is unbounded.
    check("LinearOptimization(x - y, {3*x == 2*y + 1}, {x, y}, Integers)", //
        "{x->Indeterminate,y->Indeterminate}");
    check("LinearOptimization(x - y, {3*x == 2*y + 1}, {x, y}, Integers, \"PrimalMinimumValue\")", //
        "-Infinity");
  }

  @Test
  public void testLinearProgramming() {
    check("LinearProgramming({1, 1}, {{1, 2}}, {3})", //
        "{0,3/2}");

    check("LinearProgramming({},{{1,2}},{{3,0}})", //
        "LinearProgramming({},{{1,2}},{{3,0}})");
    check("LinearProgramming(Indeterminate,{{1,2}},{{3,0}})", //
        "LinearProgramming(Indeterminate,{{1,2}},{{3,0}})");

    check("LinearProgramming({1, 1}, {{1, 2}}, {{3,0}})", //
        "{0,3/2}");
    check("LinearProgramming({1, 1}, {{1, 2}}, {{3,-1}})", //
        "{0,0}");
    check("LinearProgramming({1., 1.}, {{5., 2.}}, {3.})", //
        "{0.6,0.0}");
  }

  @Test
  public void testLinearProgrammingNoFeasibleSolution() {
    // message: LinearProgramming: No solution can be found that satisfies the constraints.
    check("LinearProgramming({-2, -1,-2}, {{1, 2,0},{3,2,1},{0,1,0}}, {{5, -1},{4,-1},{3,1}})", //
        "LinearProgramming({-2,-1,-2},{{1,2,0},{3,2,1},{0,1,0}},{{5,-1},{4,-1},{3,1}})");
  }

  @Test
  public void testSystem803() {
    // see
    // http://google-opensource.blogspot.com/2009/06/introducing-apache-commons-math.html
    check(
        "LinearProgramming({-2, 1, -5}, {{1, 2, 0},{3, 2, 0},{0,1,0},{0,0,1}}, {{6,-1},{12,-1},{0,1},{1,0}})",
        "{4,0,1}");
    // message: LinearProgramming: inconsistent dimensions: 2 != 3.
    check("LinearProgramming({-2, 1, -5}, {{1, 2},{3, 2},{0,1}},{{6,-1},{12,-1},{0,1}})", //
        "LinearProgramming({-2,1,-5},{{1,2},{3,2},{0,1}},{{6,-1},{12,-1},{0,1}})");
  }

}
