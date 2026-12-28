package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>FindMinimum</code> and <code>FindMaximum</code> with several inequalities, of which those
 * the search meets on its way aren't all active at the extremum.
 */
public class ConstrainedLocalSearchTest extends ExprEvaluatorTestCase {

  @Test
  public void testConvexQuadraticProgram() {
    // the nearest point of the wedge to {-2,-1} lies on one edge, not in the corner {-1,-1/2}
    check("FindMinimum({(x+2)^2+(y+1)^2, x>=-1 && 2*x-2*y>=-1}, {x,y})", //
        "{1.0,{x->-1.0,y->-1.0}}");
    check("FindMaximum({5-(x+2)^2-(y+1)^2, x>=-1 && 2*x-2*y>=-1}, {x,y})", //
        "{4.0,{x->-1.0,y->-1.0}}");
    // a mixed term: on the edge x+y==4 the function is x^2-4*x+16
    check("FindMinimum({x^2+x*y+y^2, x+y>=4 && x>=-3 && y<=7}, {{x,-2},{y,6.5}})", //
        "{12.0,{x->2.0,y->2.0}}");
    // the same inequality twice
    check("FindMinimum({(x+3)^2+(y-1)^2, x>=2 && 2*x>=4}, {x,y})", //
        "{25.0,{x->2.0,y->1.0}}");
  }

  @Test
  public void testConvexQuadraticWithEquationsAndBounds() {
    // two equations which say the same
    check("FindMinimum({x^2+y^2, x+y==1 && 2*x+2*y==2 && x>=3/4}, {x,y})", //
        "{0.625,{x->0.75,y->0.25}}");
    // bounds of the search specification and a chain of inequalities
    check("FindMinimum({(x-4)^2+(y-1/4)^2, 0<=x+y<=2}, {{x,1,0,3/2},{y,0}})", //
        "{6.25,{x->1.5,y->0.25}}");
    check("FindMinimum({c(1)^2+c(2)^2, c(1)+2*c(2)>=5}, {c(1),c(2)})", //
        "{5.0,{c(1)->1.0,c(2)->2.0}}");
  }

  @Test
  public void testStrictInequality() {
    // inactive
    check("FindMinimum({(x-1)^2+y^2, x<2 && y<3}, {x,y})", //
        "{0.0,{x->1.0,y->0.0}}");
    // the result stays inside of a strict inequality
    check("r=FindMinimum({(x-1)^2, x<1/2}, x); {r, (x/.r[[2]])-1/2<0}", //
        "{{0.25,{x->0.5}},True}");
  }

  @Test
  public void testNoFeasiblePoint() {
    check("FindMinimum({x^2+y^2, x+y>=2 && x+y<=1}, {x,y})", //
        "FindMinimum({x^2+y^2,x+y>=2&&x+y<=1},{x,y})");
  }

  @Test
  public void testSearchReleasesInequality() {
    // counted iterations are those of the search, also for a quadratic function
    check("FindMinimum({(x+2)^2+(y+1)^2, x>=-1 && 2*x-2*y>=-1}, {x,y}, MaxIterations->200)", //
        "{1.0,{x->-1.0,y->-1.0}}");
    // on the edge y==x-1 the function is 2*Cosh(x-3)+2*Cosh(x+3), with the minimum 4*Cosh(3)
    check(
        "Round(10^6*{#[[1]]-4*Cosh(3), {x,y}/.#[[2]]}) &[FindMinimum({Exp(x-3)+Exp(3-x)+Exp(y+4)+Exp(-4-y), "
            + "y-x>=-1 && y<=2 && y-2*x>=-2}, {{x,1},{y,0}})]", //
        "{0,{0,-1000000}}");
  }

  @Test
  public void testSearchReleasesInequalityOfNonlinearProblem() {
    // the minimum lies on y==-1, where 4*(x-2)^3+2*x == 0
    check(
        "r=FindMinimum({(x-2)^4+x^2+(y+3)^4+y^2, y>=-1 && x+2*y>=-1 && x-2*y>=-3 && x^2+y^2<=3}, "
            + "{{x,-1},{y,0}}); {y/.r[[2]], Abs(4*(x-2)^3+2*x/.r[[2]])<10^-6}", //
        "{-1.0,True}");
    // with an equation: the point satisfies the constraints and the multiplier conditions
    check(
        "Round(10^4*({x,y,z}/.FindMinimum({x^4+x^2+(y-1)^4+y^2+(z-4)^4+z^2, "
            + "y-2*x==1 && -2*x-y-2*z>=-3 && -2*y-2*z>=-4}, {{x,0},{y,1},{z,1}})[[2]]))", //
        "{-6869,-3738,23738}");
  }

  @Test
  public void testUnboundedObjective() {
    // the search runs away along y>=1 and along the line; the constraints still hold where it ends
    check("NMinimize({-x^2+y^2, y>=1}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    check("NMinimize({x*y, x+y==5 && x>=-2}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
  }
}
