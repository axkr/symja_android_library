package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

public class MinMaxFunctionsTest extends ExprEvaluatorTestCase {

  /**
   * Bounded transcendental objectives of the linear-trigonometric form a*Sin(x) + b*Cos(x) + c are
   * globally optimized via the amplitude R = Sqrt(a^2 + b^2).
   */
  @Test
  public void testBoundedTranscendental() {

    check("Maximize(3*Sin(x) + 4*Cos(x), x)", //
        "{5,{x->ArcTan(3/4)}}");
    // vertical shift is preserved
    check("Maximize(Sin(x) + 10, x)", //
        "{11,{x->Pi/2}}");

    check("Maximize(Sin(x), x)", //
        "{1,{x->Pi/2}}");
    check("Minimize(Sin(x), x)", //
        "{-1,{x->-Pi/2}}");
    check("Maximize(Cos(x), x)", //
        "{1,{x->0}}");
    check("Minimize(Cos(x), x)", //
        "{-1,{x->Pi}}");

    // linear combination: amplitude Sqrt(3^2 + 4^2) = 5
    check("Maximize(3*Sin(x) + 4*Cos(x), x)", //
        "{5,{x->ArcTan(3/4)}}");


  }


  @Test
  public void testConstrainedQuadratic() {
    check("Maximize({x^2, 1<=x<=3},x)", //
        "{9,{x->3}}");
  }

  /**
   * Feature #1: unconstrained multivariate quadratic. If the Hessian is positive (negative)
   * definite, there is a unique minimizer (maximizer) {@code x* = -1/2*Inverse(Q).b}.
   *
   */
  @Test
  public void testUnconstrainedQuadratic() {
    // positive definite Hessian -> unique minimum at origin
    check("Minimize(x^2 + y^2 + 2, {x, y})", //
        "{2,{x->0,y->0}}");
    // negative definite Hessian -> unique maximum at origin
    check("Maximize(-x^2 - y^2 + 4, {x, y})", //
        "{4,{x->0,y->0}}");

    // positive definite Hessian with cross term and linear part
    // grad: 2*x+y==0, x+2*y-3==0 -> x=-1, y=2
    check("Minimize(x^2 + x*y + y^2 - 3*y, {x, y})", //
        "{-3,{x->-1,y->2}}");

    // negative definite Hessian with cross term and linear part
    // grad: -2*x-y+2==0, -x-2*y+2==0 -> x=2/3, y=2/3
    check("Maximize(-x^2 - x*y - y^2 + 2*x + 2*y, {x, y})", //
        "{4/3,{x->2/3,y->2/3}}");
  }

  /**
   * Feature #2: linear objective over an axis-aligned ellipsoid / n-sphere
   * {@code Sum(k_i*v_i^2) <= R^2}. By Cauchy-Schwarz the optimum value is
   * {@code c0 +/- R*Sqrt(Sum(a_i^2/k_i))}.
   *
   * <p>
   * NOTE: not yet implemented - expected results are the target closed forms.
   */
  @Test
  public void testLinearEllipsoidConstraint() {
    // ellipsoid 9*x^2 + 4*y^2 <= 36 ; value = 6*Sqrt(9/9 + 16/4)/... designed to be rational
    check("Maximize({9*x + 8*y, 9*x^2 + 4*y^2 <= 36}, {x, y})", //
        "{30,{x->6/5,y->12/5}}");
    check("Minimize({9*x + 8*y, 9*x^2 + 4*y^2 <= 36}, {x, y})", //
        "{-30,{x->-6/5,y->-12/5}}");

    // 3-variable sphere radius 3
    check("Maximize({2*x + 2*y + z, x^2 + y^2 + z^2 <= 9}, {x, y, z})", //
        "{9,{x->2,y->2,z->1}}");
    check("Minimize({2*x + 2*y + z, x^2 + y^2 + z^2 <= 9}, {x, y, z})", //
        "{-9,{x->-2,y->-2,z->-1}}");
  }

  /**
   * Feature #3: Lagrange multipliers for a single smooth equality / active inequality constraint.
   * Solve {@code Grad(f) == lambda*Grad(g)} together with the constraint and classify candidates.
   *
   * <p>
   * NOTE: not yet implemented - expected results are the target closed forms.
   */
  @Test
  public void testLagrangeConstraint() {
    // bilinear objective on a disk: x*y <= (x^2+y^2)/2 = 1
    check("Maximize({x*y, x^2 + y^2 <= 2}, {x, y})", //
        "{1,{x->-1,y->-1}}");

    // quadratic objective with a linear equality constraint x+y==2
    check("Minimize({x^2 + y^2, x + y == 2}, {x, y})", //
        "{2,{x->1,y->1}}");

    // the previously unsupported non-linear case (boundary minimum)
    check("Minimize({x^2 - (y - 1)^2, x^2 + y^2 <= 4}, {x, y})", //
        "{-9,{x->0,y->-2}}");
  }

  @Test
  public void testLagrangeMultipleConstraints() {
    // intersection of two constraints: minimize x+y on the unit disk above the line y >= x
    check("Maximize({x + y, x^2 + y^2 <= 1 && y >= x}, {x, y})", //
        "{Sqrt(2),{x->1/Sqrt(2),y->1/Sqrt(2)}}");
    // box-type polytope via several linear inequalities (nonlinear objective)
    check("Maximize({x*y, x + y <= 4 && x >= 0 && y >= 0}, {x, y})", //
        "{4,{x->2,y->2}}");
  }

  @Test
  public void testLagrangeChainedRelation() {
    // chained bound 1 <= x <= 3 written as a ternary relation, plus a second variable bound
    check("Maximize({x + y, 1 <= x <= 3 && 0 <= y <= 2}, {x, y})", //
        "{5,{x->3,y->2}}");
  }

  /**
   * Univariate constrained optimization {@code Maximize/Minimize({f, cons}, x)} for a single
   * variable. The feasible region (a real interval) is derived from the constraint and the global
   * optimum is taken over the interior stationary points and the (closed) boundary
   */
  @Test
  public void testUnivariateConstrained() {
    // optimum on the boundary: x^2 is increasing on [1, 3]
    check("Minimize({x^2, 1 <= x <= 3}, x)", //
        "{1,{x->1}}");
    check("Maximize({x^2, 1 <= x <= 3}, x)", //
        "{9,{x->3}}");

    // interior stationary point: -x^2 + 4*x has its maximum at x == 2 inside [0, 10]
    check("Maximize({-x^2 + 4*x, 0 <= x <= 10}, x)", //
        "{4,{x->2}}");
    // its minimum on the same interval is attained at the boundary x == 10
    check("Minimize({-x^2 + 4*x, 0 <= x <= 10}, x)", //
        "{-60,{x->10}}");

    // half-bounded feasible region: the minimum is attained at the left boundary x == 1
    check("Minimize({x^2, x >= 1}, x)", //
        "{1,{x->1}}");
    // ... but x^2 grows without bound towards +Infinity
    check("Maximize({x^2, x >= 1}, x)", //
        "{Infinity,{x->Infinity}}");
  }

  /**
   * Integer-domain optimization {@code Maximize/Minimize(f, x, Integers)}: the optimum is taken
   * over the integer points of the feasible region.
   */
  @Test
  public void testIntegerDomain() {
    // bounded interval, integer optima on the boundary
    check("Maximize({x^2, 1 <= x <= 3}, x, Integers)", //
        "{9,{x->3}}");
    check("Minimize({x^2, 1 <= x <= 3}, x, Integers)", //
        "{1,{x->1}}");

    // interior integer optimum of a concave quadratic
    check("Maximize({-x^2 + 4*x, 0 <= x <= 10}, x, Integers)", //
        "{4,{x->2}}");

    // non-integer real argmax (5/2) rounds to the best integer neighbor (value 6 at x==2)
    check("Maximize({-x^2 + 5*x, 0 <= x <= 10}, x, Integers)", //
        "{6,{x->2}}");

    // unbounded integer objective
    check("Maximize({x^2, x >= 1}, x, Integers)", //
        "{Infinity,{x->Infinity}}");
  }

  /**
   * Feature #6: exact (rational) linear programming. A linear objective with linear inequality /
   * equality constraints returns the exact rational optimum at a vertex of the polytope.
   * Convention: the variables range over all reals (no implicit non-negativity), so every test uses
   * a constraint set that bounds the feasible region.
   */
  @Test
  public void testLinearProgrammingExact() {
    // bounded polytope, integer vertex optima
    check("Maximize({3*x + 2*y, x >= 0 && y >= 0 && x + y <= 4 && x + 2*y <= 6}, {x, y})", //
        "{12,{x->4,y->0}}");
    check("Minimize({3*x + 2*y, x >= 0 && y >= 0 && x + y <= 4 && x + 2*y <= 6}, {x, y})", //
        "{0,{x->0,y->0}}");

    // fractional vertex optimum
    check("Maximize({x + y, 3*x + 2*y <= 12 && x + 2*y <= 6 && x >= 0 && y >= 0}, {x, y})", //
        "{9/2,{x->3,y->3/2}}");

    // equality constraint with bounds
    check("Minimize({x + 2*y, x + y == 10 && x >= 0 && y >= 0 && x <= 7}, {x, y})", //
        "{13,{x->7,y->3}}");
    check("Maximize({x + 2*y, x + y == 10 && x >= 0 && y >= 0 && x <= 7}, {x, y})", //
        "{20,{x->0,y->10}}");
  }

  @Test
  public void testExtremumOverRealDomain() {
    // the logarithm is not real for x<0: the limit at -Infinity doesn't count
    check("Maximize(3*Log(x)-x, x)", //
        "{-3+3*Log(3),{x->3}}");
    check("Minimize(x-3*Log(x), x)", //
        "{3-3*Log(3),{x->3}}");
    check("Minimize(2*x*Log(x), x)", //
        "{-2/E,{x->1/E}}");
    check("Maximize(Log(4-x^2), x)", //
        "{Log(4),{x->0}}");
    check("Maximize(Sqrt(x)-2*x, x)", //
        "{1/8,{x->1/16}}");
    // the real domain depends on the parameter and isn't known
    check("Assuming(c>0, Maximize(c*Log(x)-x, x))", //
        "Maximize(-x+c*Log(x),x)");
    check("Maximize(c*Log(x)-x, x)", //
        "Maximize(-x+c*Log(x),x)");
  }

  @Test
  public void testMaximize() {
    check("Maximize({3*x + 4*y, x^2 + y^2 <= 1}, {x, y})", //
        "{5,{x->3/5,y->4/5}}");

    // print message - Maximize: The maximum is not attained at any point satisfying the
    // constraints. (WMA: {Infinity,{x->0}})
    check("Maximize(1/x, x)", //
        "{Infinity,{x->0}}");

    check("Maximize(-x^4-7*x^3+2*x^2 - 42,x)", //
        "{1/512*(57947+3535*Sqrt(505)),{x->1/8*(-21-Sqrt(505))}}");
    check("Maximize(x^4+7*Tan(x)-2*x^2 + 42, x)", //
        "Maximize(42-2*x^2+x^4+7*Tan(x),x)");
    check("Maximize(x^4+7*x^3-2*x^2 + 42, x)", //
        "{Infinity,{x->-Infinity}}");
    check("Maximize(-2*x^2 - 3*x + 5, x)", //
        "{49/8,{x->-3/4}}");

    // the second derivative test at a stationary point with a non-numeric constant
    check("{Maximize(Pi-Pi*Cosh(x), x), Minimize(Pi*Cosh(x)-Pi, x)}", //
        "{{0,{x->0}},{0,{x->0}}}");
    check("{Maximize(Sqrt(3)*(x*E^(-x)-1/E), x), Minimize(Sqrt(3)*(1/E-x*E^(-x)), x)}", //
        "{{0,{x->1}},{0,{x->1}}}");
  }

  /**
   * A closed end where the objective is undefined, like <code>0^0</code> of <code>x^x</code>, is
   * not attained: its limit bounds the values (issue #1603).
   */
  @Test
  public void testExtremumUndefinedEndIssue1603() {
    check("Minimize(x^x,x)", //
        "{E^(-1/E),{x->1/E}}");
    check("Maximize(x^x,x)", //
        "{Infinity,{x->Infinity}}");
    check("Minimize({x^x,x>=0},x)", //
        "{E^(-1/E),{x->1/E}}");
    check("Minimize({x^x,0<=x<=2},x)", //
        "{E^(-1/E),{x->1/E}}");
    check("Maximize({x^x,0<=x<=2},x)", //
        "{4,{x->2}}");
    check("Minimize({x^(2*x),0<=x<=1},x)", //
        "{E^(-2/E),{x->1/E}}");
    // the undefined end is the upper one
    check("Minimize({(1-x)^(1-x),0<=x<=1},x)", //
        "{E^(-1/E),{x->1-1/E}}");
    check("Maximize({(1-x)^(1-x),0<=x<=1},x)", //
        "{1,{x->0}}");
  }

  @Test
  public void testMinimize() {
    check("Minimize({3*x + 4*y, x^2 + y^2 <= 1}, {x, y})", //
        "{-5,{x->-3/5,y->-4/5}}");
    check("Minimize(-1+x^2,x)", //
        "{-1,{x->0}}");

    // check("Minimize(Sin(x),x)", //
    // "");

    // print message - Minimize: The minimum is not attained at any point satisfying the
    // constraints. (WMA: {-Infinity,{x->0}})
    check("Minimize(1/x, x)", //
        "{-Infinity,{x->0}}");


    check("Minimize(x^2+4*x+4, {x})", //
        "{0,{x->-2}}");

    check("Minimize(x^4+7*x^3-2*x^2 + 42, x)", //
        "{1/512*(-57947-3535*Sqrt(505)),{x->1/8*(-21-Sqrt(505))}}");
    check("Minimize(2*x^2 - 3*x + 5, x)", //
        "{31/8,{x->3/4}}");
  }

  @Test
  public void testNArgMax() {
    // the position of a single variable is a number
    checkNumeric("NArgMax(-2*x^2-3*x+5,x)", //
        "-0.7500000000000001");
    checkNumeric("NArgMax(1-(x*y-3)^2, {x, y})", //
        "{1.0,3.0}");
  }


  @Test
  public void testNArgMin() {
    // the position of a single variable is a number
    checkNumeric("NArgMin(2*x^2-3*x+5,x)", //
        "0.7499999999999998");

    checkNumeric("NArgMin((x*y-3)^2+1, {x,y})", //
        "{1.0,3.0}");
    checkNumeric("NArgMin({x-2*y, x+y<= 1 && x>=0 && y>=0}, {x, y})", //
        "{0.0,1.0}");
  }

  @Test
  public void testNMaxValue() {
    checkNumeric("NMaxValue(-2*x^2-3*x+5,x)", //
        "6.125");
    checkNumeric("NMaxValue(1-(x*y-3)^2, {x, y})", //
        "1.0");
  }

  @Test
  public void testNMinValue() {
    checkNumeric("NMinValue(2*x^2-3*x+5,x)", //
        "3.875");

    checkNumeric("NMinValue((x*y-3)^2+1, {x,y})", //
        "1.0");
    checkNumeric("NMinValue({x-2*y, x+y<= 1 && x>=0 && y>=0}, {x, y})", //
        "-2.0");
  }

  /**
   * The variables of a linear problem are free, as in WMA - the non-negativity these problems need
   * is written out. Without it the problem is unbounded.
   */
  @Test
  public void testLinearProblemsHaveFreeVariables() {
    check("NMinimize({x+y, x>=-1 && y>=-2}, {x,y})", //
        "{-3.0,{x->-1.0,y->-2.0}}");
    check("NMinimize({-5-2*x+y,x+2*y<=6&&3*x+2*y<=12},{x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
  }

  /**
   * A problem whose objective falls (for NMaximize rises) without bound on the points which
   * satisfy the constraints is unbounded: the result is {-Infinity, {x -> Indeterminate, ...}} and
   * not the end point of a search which ran away.
   */
  @Test
  @Timeout(60)
  public void testNMaximizeOverflow() {
    // the values overflow: the search ends there instead of comparing Infinity with Infinity
    check("NMaximize(10.0^x, x)", //
        "{Infinity,{x->Indeterminate}}");
    check("NMinimize(-E^(x^2), x)", //
        "{-Infinity,{x->Indeterminate}}");
    check("NMaximize(E^(x+y), {x,y})", //
        "{Infinity,{x->Indeterminate,y->Indeterminate}}");
    // the values overflow away from the minimum
    check("NMinimize(E^(x^4)-50*x^2, x)[[1]]", //
        "-67.2818");
  }

  @Test
  public void testNMinimizeUnboundedConstrained() {
    // a linear program
    check("Check(NMaximize({x+y, x>=0}, {x,y}), ubnd, NMaximize::ubnd)", //
        "ubnd");
    check("NMinimize({x-y, y>=1}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    // nonlinear objectives which run away inside of the constraints
    check("NMaximize({x*y, x+y<=7}, {x,y})", //
        "{Infinity,{x->Indeterminate,y->Indeterminate}}");
    check("NMinimize({x*y, x+y<=7}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    check("NMinimize({x^3, x<=5}, x)", //
        "{-Infinity,{x->Indeterminate}}");
    check("NMinimize({-x^2-y^2, x^2+y^2>=1}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    // an equality constraint holds one variable, the other runs away
    check("NMinimize({-x+y^2, y==1}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    check("NMinimize({x*y, x+y==7}, {x,y})", //
        "{-Infinity,{x->Indeterminate,y->Indeterminate}}");
    // integer variables
    check("NMaximize({x*y, x+y<=7 && Element(x,Integers)}, {x,y})", //
        "{Infinity,{x->Indeterminate,y->Indeterminate}}");
    check("Check(FindMaximum({x*y, x+y<=7 && Element(x,Integers)}, {x,y}), ubnd, NMaximize::ubnd)", //
        "ubnd");

    // the same constraints with an optimum
    check("NMaximize({x*y, x+y==7}, {x,y})", //
        "{12.25,{x->3.5,y->3.5}}");
    check("NMinimize({x*y, x^2+y^2<=4}, {x,y})", //
        "{-2.0,{x->1.41421,y->-1.41421}}");
    check("NMinimize({(x-100)^2+y^2, x>=0}, {x,y})", //
        "{0.0,{x->100.0,y->0.0}}");
    check("NMinimize({(x-500)^2, x>=1}, x)", //
        "{0.0,{x->500.0}}");
    check("NMinimize({x^2-y, y==1}, {x,y})", //
        "{-1.0,{x->0.0,y->1.0}}");
  }

  @Test
  public void testIssue80() {
    // issue #80: LinearProgramming with expressions
    check("NMinimize({-2*x+y-5, 2*y+x<=6&&2*y+3*x<=12&&x>=0&&y>=0},{x,y})", //
        "{-13.0,{x->4.0,y->0.0}}");
    check("NMaximize({-2*x+y-5, 2*y+x<=6&&2*y+3*x<=12&&x>=0&&y>=0},{x,y})", //
        "{-2.0,{x->0.0,y->3.0}}");
  }

  @Test
  public void testNMaximize() {
    // checkNumeric("NMaximize({Sin(x^2), 0 <= x && x <= 0.5}, {x})", //
    // "{0.24740395925452294,{x->0.5}}");

    checkNumeric("NMaximize(-x^4 - 3* x^2 + x, x)", //
        "{0.08258881886826407,{x->0.16373996720676331}}");

    check("NMaximize({-2*x+y-5, x+2*y<=6 && 3*x + 2*y <= 12 && x>=0 && y>=0}, {x, y})", //
        "{-2.0,{x->0.0,y->3.0}}");
    check("NMaximize({-x - y, 3*x + 2*y >= 7 && x + 2*y >= 6}, {x, y})", //
        "{-3.25,{x->0.5,y->2.75}}");
  }

  @Test
  public void testNMinimize() {
    check("NMinimize({-5-2*x+y,x+2*y<=6&&3*x+2*y<=12&&x>=0&&y>=0},{x,y})", //
        "{-13.0,{x->4.0,y->0.0}}");

    check("NMinimize({-Sinc(x)-Sinc(y)}, {x, y})", //
        "{-2.0,{x->0.0,y->0.0}}");

    check("NMinimize(x^2 + y^2 + 2, {x,y})", //
        "{2.0,{x->0.0,y->0.0}}");
    check("NMinimize({Sinc(x)+Sinc(y)}, {x, y})", //
        "{-0.434467,{x->4.49341,y->4.49341}}");

    // a numerical optimizer converges to fewer digits than a single arithmetic operation, so the
    // minimizer coordinates differ between CPU architectures well above the default tolerance
    checkNumeric("NMinimize({Sinc(x)+Sinc(y)}, {x, y})", //
        "{-0.4344672564224433,{x->4.493409457896563,y->4.493409457738778}}", 1.0e-8);

    checkNumeric("NMinimize(x^4 - 3*x^2 - x, x)", //
        "{-3.513905038934788,{x->1.3008395656679863}}");

    // TODO non-linear not supported
    // check("NMinimize({x^2 - (y - 1)^2, x^2 + y^2 <= 4}, {x, y})", "");
    check("NMinimize({-2*y+x-5, x+2*y<=6 && 3*x + 2*y <= 12 && x>=0 && y>=0}, {x, y})", //
        "{-11.0,{x->0.0,y->3.0}}");
    check("NMinimize({-2*y+x-5, x+2*y<=6 && 3*x + 2*y <= 12 && x>=0 && y>=0}, {x, y})", //
        "{-11.0,{x->0.0,y->3.0}}");
    check("NMinimize({-2*x+y-5, x+2*y<=6 && 3*x + 2*y <= 12 && x>=0 && y>=0}, {x, y})", //
        "{-13.0,{x->4.0,y->0.0}}");
    check("NMinimize({x + 2*y, -5*x + y == 7 && x + y >= 26 && x >= 3 && y >= 4}, {x, y})", //
        "{48.83333,{x->3.16667,y->22.83333}}");
    check("NMinimize({x + y, 3*x + 2*y >= 7 && x + 2*y >= 6 }, {x, y})", //
        "{3.25,{x->0.5,y->2.75}}");
  }

  /** The stationary points of a periodic objective inside a constraint interval. */
  @Test
  public void testConstrainedPeriodicExtremum() {
    check("Minimize({Sin(t), t>0}, t)", //
        "{-1,{t->3/2*Pi}}");
    check("Maximize({Sin(t), t>0}, t)", //
        "{1,{t->Pi/2}}");
    check("Minimize({Cos(t), t>=0}, t)", //
        "{-1,{t->Pi}}");
    check("Maximize({Sin(t), 0<=t<=2}, t)", //
        "{1,{t->Pi/2}}");
    check("Minimize({Sin(t), 1<=t<=10}, t)", //
        "{-1,{t->3/2*Pi}}");
    check("Minimize({Sin(t)+Cos(t), t>0}, t)", //
        "{-Sqrt(2),{t->5/4*Pi}}");
    check("Minimize({E^t, -1<=t<=1}, t)", //
        "{1/E,{t->-1}}");
    check("Maximize({ArcTan(t), t>0}, t)", //
        "{Pi/2,{t->Infinity}}");
    // the supremum is only a limit at the end of the region
    check("Maximize({x/(1+x), x>0}, x)", //
        "{1,{x->Infinity}}");
    check("Minimize({x^4-3*x^2, x>-5}, x)", //
        "{-9/4,{x->-Sqrt(3/2)}}");
    // unbounded below: stays unevaluated instead of a wrong minimum
    check("Minimize({t*Sin(t), t>0}, t)", //
        "Minimize({t*Sin(t),t>0},t)");
  }

  @Test
  @Tag("#1523")
  public void testMinMaxPolesAndLimits() {
    // a pole or a limit at +/-Infinity bounds the extremum, not only the critical points
    check("Minimize(x+1/x,x)", //
        "{-Infinity,{x->0}}");
    check("Maximize(x+1/x,x)", //
        "{Infinity,{x->0}}");
    check("Minimize(1/x^2,x)", //
        "{0,{x->-Infinity}}");
    check("Minimize((x^2+x+1)/(x^2-1),x)", //
        "{-Infinity,{x->-1}}");
    check("Maximize((x^2+x+1)/(x^2-1),x)", //
        "{Infinity,{x->-1}}");
    check("Minimize((x^2+1)/(x^4+1),x)", //
        "{0,{x->-Infinity}}");
    check("Maximize((x^2+1)/(x^4+1),x)", //
        "{1/2+1/Sqrt(2),{x->-Sqrt(-1+Sqrt(2))}}");
    check("Minimize(x/(x^2+1),x)", //
        "{-1/2,{x->-1}}");
    check("Minimize(E^x/(x^2-1),x)", //
        "{-Infinity,{x->-1}}");
    check("Minimize(1/(x^2+1),x)", //
        "{0,{x->-Infinity}}");
  }

  @Test
  @Tag("#1523")
  public void testConstrainedMinMaxPoles() {
    // the poles inside and at the ends of the feasible region
    check("Minimize({(x^2+x+1)/(x^2-1),x>1},x)", //
        "{1,{x->Infinity}}");
    check("Maximize({(x^2+x+1)/(x^2-1),x>1},x)", //
        "{Infinity,{x->1}}");
    check("Minimize({(x^2+x+1)/(x^2-1),-1<x<1},x)", //
        "{-Infinity,{x->-1}}");
    check("Maximize({(x^2+x+1)/(x^2-1),-1<x<1},x)", //
        "{-Sqrt(3)/2,{x->-2+Sqrt(3)}}");
    check("Minimize({(x^2+x+1)/(x^2-1),x<-1},x)", //
        "{Sqrt(3)/2,{x->-2-Sqrt(3)}}");
    check("Minimize({x+1/x,x>0},x)", //
        "{2,{x->1}}");
    check("Maximize({x+1/x,x<0},x)", //
        "{-2,{x->-1}}");
    check("Minimize({1/x,-1<=x<=1},x)", //
        "{-Infinity,{x->0}}");
    check("Minimize({1/x,1<=x<=3},x)", //
        "{1/3,{x->3}}");
    check("Minimize({1/(x-1),x>=1},x)", //
        "{0,{x->Infinity}}");
    check("Maximize({1/(x-1),x>=1},x)", //
        "{Infinity,{x->1}}");
    check("Minimize({x/(1+x),x>0},x)", //
        "{0,{x->0}}");
    check("Minimize({1/x,x<-1||x>1},x)", //
        "{-1,{x->-1}}");
    check("Minimize({1/(x^2+1),x==2||x>5},x)", //
        "{0,{x->Infinity}}");
    check("Minimize({1/x,x>a},x)", //
        "Minimize({1/x,x>a},x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  @Tag("#1523")
  public void testMinMaxRestrictedRealDomain() {
    // Sqrt(x) is only real for x>=0: the closed end x==0 of the domain is attained
    check("Minimize(Sqrt(x)/(x^2+1),x)", //
        "{0,{x->0}}");
    check("Maximize(Sqrt(x)/(x^2+1),x)", //
        "{3^(3/4)/4,{x->1/Sqrt(3)}}");
    check("Minimize(Sqrt(x)/(x-1),x)", //
        "{-Infinity,{x->1}}");
    check("Maximize({Sqrt(x)/(x-1),x<1},x)", //
        "{0,{x->0}}");
    check("Maximize(Sqrt(x)/(x+1),x)", //
        "{1/2,{x->1}}");
    // ArcSin(x) is only real for -1<=x<=1, the objective is monotone there
    check("Minimize(ArcSin(x)/(x^2+1),x)", //
        "{-Pi/4,{x->-1}}");
    check("Maximize(ArcSin(x)/(x^2+1),x)", //
        "{Pi/4,{x->1}}");
    check("Minimize(ArcSin(x)/(x-2),x)", //
        "{-Pi/2,{x->1}}");
    check("Maximize(ArcSin(x)/(x-2),x)", //
        "{Pi/6,{x->-1}}");
    check("Maximize({ArcSin(x)/(x-2),0<=x<=1/2},x)", //
        "{0,{x->0}}");
    check("Maximize(ArcCos(x)/(x+2),x)", //
        "{Pi,{x->-1}}");
    check("N(Maximize({ArcCos(x)/(x-1/2),x<1/2},x))", //
        "{-1.91611,{x->-0.853013}}");
    // WMA: Minimize::infeas - no feasible point where the objective is real valued
    check("Minimize({Sqrt(x)/(x+1),x<-1},x)", //
        "{Infinity,{x->Indeterminate}}");
    check("Maximize({Sqrt(x)/(x+1),x<-1},x)", //
        "{-Infinity,{x->Indeterminate}}");
  }
  /**
   * The best stationary point is the extremum only if there is one: the region is closed and
   * bounded, the objective grows in every direction, or the bound is proved. The candidates are
   * compared exactly, and a point on an active constraint is recognized as feasible.
   */
  @Test
  public void testConstrainedExtremumIsProved() {
    // irrational optimum on a circle and on its disk: the nearer of the two stationary points
    check("Minimize({u^2 + v^2, (u-3)^2 + (v-1)^2 == 4}, {u, v})", //
        "{14-4*Sqrt(10),{u->3-3*Sqrt(2/5),v->1-Sqrt(2/5)}}");
    check("Minimize({u^2 + v^2, (u-3)^2 + (v-1)^2 <= 4}, {u, v})", //
        "{14-4*Sqrt(10),{u->3-3*Sqrt(2/5),v->1-Sqrt(2/5)}}");
    check("Maximize({u^2 + v^2, (u-3)^2 + (v-1)^2 <= 4}, {u, v})", //
        "{14+4*Sqrt(10),{u->3*(1+Sqrt(2/5)),v->1+Sqrt(2/5)}}");
    check("Abs(N(First(Minimize({u^2 + v^2, (u-3)^2 + (v-1)^2 <= 4}, {u, v})) - (Sqrt(10)-2)^2)) < 10^-9", //
        "True");
    // an unbounded region with an objective which grows in every direction
    check("Minimize({u^2 + 2*v^2, u + v >= 4}, {u, v})", //
        "{32/3,{u->8/3,v->4/3}}");
    // the minimum over the closure lies on the excluded boundary
    check("Minimize({u^2 + 2*v^2, u + v > 4}, {u, v})", //
        "Minimize({u^2+2*v^2,u+v>4},{u,v})");
    // unbounded below: the one stationary point is no minimum
    check("Minimize({u + v, u <= v^2}, {u, v})", //
        "{-Infinity,{u->Indeterminate,v->Indeterminate}}");
    // a region of the fourth degree
    check("Minimize({u*v, u^4 + v^4 <= 2}, {u, v})", //
        "{-1,{u->-1,v->1}}");
    // no point at all
    check("Minimize({u + v, u^2 < -3}, {u, v})", //
        "{Infinity,{u->Indeterminate,v->Indeterminate}}");
  }

  /** Roots of expressions in the variables: the points where a root is 0 are candidates. */
  @Test
  public void testExtremumWithRoots() {
    check("Minimize({Sqrt(u) + Sqrt(v), u + v == 8}, {u, v})", //
        "{2*Sqrt(2),{u->0,v->8}}");
    check("Maximize({Sqrt(u) + Sqrt(v), u + v == 8}, {u, v})", //
        "{4,{u->4,v->4}}");
    check("Minimize({Sqrt(u) + 2*Sqrt(v), u + v == 5}, {u, v})", //
        "{Sqrt(5),{u->5,v->0}}");
  }

  /** A polynomial in the variable and in absolute values of polynomials. */
  @Test
  public void testExtremumWithAbs() {
    check("Minimize(Abs(t-1) + Abs(t-4) + Abs(t-9), t)", //
        "{8,{t->4}}");
    check("Minimize(t^2 + Abs(t-3), t)", //
        "{11/4,{t->1/2}}");
    check("Minimize(Abs(t^2-4) + t, t)", //
        "{-2,{t->-2}}");
    check("Minimize(3*t + Abs(t), t)", //
        "{-Infinity,{t->-Infinity}}");
    check("Maximize(-Abs(t+2) - t^2, t)", //
        "{-7/4,{t->-1/2}}");
    // zero on the ray t>=0: a point inside of it
    check("Minimize(Abs(t) - t, t)", //
        "{0,{t->1}}");
    check("Minimize(7, t)", //
        "{7,{t->0}}");
  }

  /** The integer points of a bounded region, one by one. */
  @Test
  public void testIntegerExtremumOnBoundedRegion() {
    check("Minimize({u + v, u^2 + v^2 == 50}, {u, v}, Integers)", //
        "{-10,{u->-5,v->-5}}");
    check("Maximize({u*v, u^2 + v^2 == 50}, {u, v}, Integers)", //
        "{25,{u->-5,v->-5}}");
    check("Minimize({u^2 + v^2, u + v >= 5 && 0 <= u <= 6 && 0 <= v <= 6}, {u, v}, Integers)", //
        "{13,{u->2,v->3}}");
    check("Minimize({u - 3*v, u^2 + v^2 <= 16 && v <= 2}, {u, v}, Integers)", //
        "{-9,{u->-3,v->2}}");
    check("Minimize(t^2 - 5*t, t, Integers)", //
        "{-6,{t->2}}");
    // a strict inequality: the bounds of its closure give the box
    check("Minimize({u + v, u^2 + v^2 < 25}, {u, v}, Integers)", //
        "{-6,{u->-4,v->-2}}");
    // not bounded: no answer
    check("Minimize({u^2 + v^2 + w^2, u^3 + v^3 + w^3 == 42}, {u, v, w}, Integers)", //
        "Minimize({u^2+v^2+w^2,u^3+v^3+w^3==42},{u,v,w},Integers)");
  }
  /**
   * A polynomial of one variable whose stationary points are <code>Root</code> objects: the
   * least value among them, without a second derivative test. Before, the result was
   * <code>{}</code>.
   */
  @Test
  public void testPolynomialWithRootStationaryPoints() {
    check("Solve(t^3 - 4*t + 1 == 0, t, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,1,0)},{t->Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,\n0)}}");
    check("Minimize(t^4 - 8*t^2 + 4*t, t)", //
        "{4*Root(1-4*#1+#1^3&,1,0)-8*Root(1-4*#1+#1^3&,1,0)^2+Root(1-4*#1+#1^3&,1,0)^4,{t->Root(\n1-4*#1+#1^3&,1,0)}}");
    check("N(Minimize(t^4 - 8*t^2 + 4*t, t))", //
        "{-24.23606,{t->-2.11491}}");
    check("Abs(First(N(Minimize(t^4 - 8*t^2 + 4*t, t))) - First(NMinimize(t^4 - 8*t^2 + 4*t, t))) < 10^-6", //
        "True");
    check("Minimize(t^5 - 7*t, t)", //
        "{-Infinity,{t->-Infinity}}");
  }

  /** Several variables without constraints, beyond a quadratic form. */
  @Test
  public void testUnconstrainedInSeveralVariables() {
    // grows in every direction: the best stationary point
    // two stationary points share the minimum -8: the first one of the 9 solutions of the
    // gradient system
    check("Minimize(u^4 + v^4 - 8*u*v, {u, v})", //
        "{-8,{u->-Sqrt(2),v->-Sqrt(2)}}");
    // a sum of functions of one variable each
    check("Minimize((u^4 - 2*u^2) + (v^2 - 6*v), {u, v})", //
        "{-10,{u->-1,v->3}}");
    // no bound: a line on which the polynomial runs to -Infinity
    check("Minimize(u^2 - 3*v^2, {u, v})", //
        "{-Infinity,{u->Indeterminate,v->Indeterminate}}");
    check("Maximize((u*v - 2)^2 + 5, {u, v})", //
        "{Infinity,{u->Indeterminate,v->Indeterminate}}");
    // a valley along a curve: the bound is visible from the form of f - v
    check("Minimize((u*v - 5)^2 + 2, {u, v})", //
        "{2,{u->1,v->5}}");
    check("Minimize((u + 2*v - 3)^4, {u, v})", //
        "{0,{u->1,v->1}}");
    check("Maximize(7 - (u*v - 5)^2, {u, v})", //
        "{7,{u->1,v->5}}");
    check("Minimize(u^2*v^2/(2 + u^2), {u, v})", //
        "{0,{u->0,v->1}}");
  }

  /** Constrained problems without a bound, with an equation for a variable, with a quotient. */
  @Test
  @Tag(TestTags.SLOW)
  public void testConstrainedUnboundedEliminatedRational() {
    check("Minimize({u + 2*v, u <= v^2}, {u, v})", //
        "{-Infinity,{u->Indeterminate,v->Indeterminate}}");
    check("Minimize({u - v, u >= 0 && v <= u^2}, {u, v})", //
        "{-Infinity,{u->Indeterminate,v->Indeterminate}}");
    check("Minimize({u^2 + v^2, v == 3*u + 2}, {u, v})", //
        "{2/5,{u->-3/5,v->1/5}}");
    check("Minimize({(u-2)^2 + (v-1)^2, u == w && v == w^2}, {u, v, w})", //
        "{(2-(6*(18+Sqrt(318)))^(1/3)/6-(2/(216+12*Sqrt(318)))^(1/3))^2+(1-((6*(18+Sqrt(\n"
            + "318)))^(1/3)/6+(2/(216+12*Sqrt(318)))^(1/3))^2)^2,{u->(108+6*Sqrt(318))^(1/3)/6+(\n"
            + "2/(216+12*Sqrt(318)))^(1/3),v->((108+6*Sqrt(318))^(1/3)/6+(2/(216+12*Sqrt(318)))^(\n"
            + "1/3))^2,w->(108+6*Sqrt(318))^(1/3)/6+(2/(216+12*Sqrt(318)))^(1/3)}}");
    check("Minimize({u^2*v^2/(u^2 + v^2 + 3), u^2 + v^2 >= 4}, {u, v})", //
        "{0,{u->-2,v->0}}");
    // the constraints as further elements of the list
    check("Minimize({u^2 + v^2, u + v >= 4, u <= 7}, {u, v})", //
        "{8,{u->2,v->2}}");
  }

  /** Integer points of an unbounded region with an objective which grows in every direction. */
  @Test
  public void testIntegerExtremumWithGrowingObjective() {
    check("Minimize({u^2 + v^2 + w^2, 3*u + 5*v + 7*w == 11}, {u, v, w}, Integers)", //
        "{5,{u->-1,v->0,w->2}}");
    check("Minimize({u^2 + v^2 + w^2, 3*u + 5*v + 7*w == 11, Element({u, v, w}, Integers)}, {u, v, w})", //
        "{5,{u->-1,v->0,w->2}}");
    // a part of the variables only: not solved
    check("Minimize({u^2 + v^2, 3*u + 4*v == 7, Element(u, Integers)}, {u, v})", //
        "Minimize({u^2+v^2,3*u+4*v==7,u∈Integers},{u,v})");
  }

  /**
   * A numeric extremum of a problem with machine numbers is only given if no feasible point near
   * it is better, and if it is finite; FunctionRange takes exact extrema only.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIssue1565() {
    // Sech(x)^2 has no zero: the supremum is the limit at infinity
    check("Maximize({-1.0+Tanh(x), x>0}, x)", //
        "{0.0,{x->Infinity}}");
    check("Minimize({-1.0+Tanh(x), x<0}, x)", //
        "{-2.0,{x->-Infinity}}");
    // a feasible point beats the point of the numeric search
    check("Maximize({100.0/(1.0+E^(-x))-100.0, x>0}, x)", //
        "Maximize({-100.0+100.0/(1.0+E^(-x)),x>0},x)");
    // bounded functions which the numeric search calls unbounded
    check("Minimize(-1.0+Tanh(x), x)", //
        "Minimize(-1.0+Tanh(x),x)");
    check("Minimize(10.0^x, x)", //
        "Minimize(10.0^x,x)");
    check("Maximize(100.0/(1.0+E^(-x))-100.0, x)", //
        "Maximize(-100.0+100.0/(1.0+E^(-x)),x)");
    // a fair numeric answer stays
    check("Maximize({Exp(-1./x)/(1 + y), 250 < x < 750, 250 < y < 750}, {x, y})", //
        "{0.00397876,{x->750.0,y->250.0}}");

    check("FunctionRange(-1.0+Tanh(x), x, y)", //
        "-2.0<y<0.0");
    check("FunctionRange(10.0^x, x, y)", //
        "y>0.0");
    check("FunctionRange(100.0/(1.0+E^(-x))-100.0, x, y)", //
        "-100.0<y<0.0");
    check("FunctionRange(Log(10.0,10.0^x^2)-x^2, x, y)", //
        "True");
    // Tanh(Abs(x)) doesn't attain 1
    check("FunctionRange(-1.0+Tanh(Abs(x)), x, y)", //
        "-1.0<=y<0.0");
    check("FunctionRange(100.0/(1.0+E^(-Abs(x)))-100.0, x, y)", //
        "-50.0<=y<=0.0");
  }

  @Test
  public void testLinearProgramRelationChains() {
    // chains of relations bound the variables like their links
    check("Maximize({u, u+w==9, Inequality(0, LessEqual, u, Less, 20), "
        + "Inequality(0, LessEqual, w, Less, 20)}, {u, w})", //
        "{9,{u->9,w->0}}");
    check("Minimize({u - w, u+w==9 && 1 <= u <= 5 && 0 <= w <= 10}, {u, w})", //
        "{-7,{u->1,w->8}}");
    // the best vertex lies on a strict inequality: a warning, and the point on the boundary
    check("Check(Maximize({u+w, 0 <= u < 2 && 0 <= w <= 3}, {u, w}), wksol, Maximize::wksol)", //
        "wksol");
    check("Check(Minimize({u+2*w, u+w >= 2 && 0 < u && 0 < w}, {u, w}), wksol, Minimize::wksol)", //
        "wksol");
    check("Maximize({u+w, 0 <= u < 2 && 0 <= w <= 3}, {u, w})", //
        "{5,{u->2,w->3}}");
  }

  @Test
  public void testExtremumWithoutFeasiblePoint() {
    // message Minimize: There are no values of {x} for which the constraints x<=-3&&x>=1 are
    // satisfied and the objective function x is real valued.
    check("Minimize({x, x <= -3 && x >= 1}, {x})", //
        "{Infinity,{x->Indeterminate}}");
    check("Maximize({x, x <= -3 && x >= 1}, {x})", //
        "{-Infinity,{x->Indeterminate}}");
    // no real point, so no integer point
    check("Maximize({x, 0 <= x <= 2 && (x >= 2 || x <= -5) && (x >= 6 || x <= 1)}, {x}, "
        + "Integers)", //
        "{-Infinity,{x->Indeterminate}}");
    // the box of the linear conjuncts holds no point with Mod(u,5)==0
    check("Minimize({u + v, u + v >= 3, 1 <= u <= 4, 0 <= v <= 2, Mod(u, 5) == 0}, {u, v}, "
        + "Integers)", //
        "{Infinity,{u->Indeterminate,v->Indeterminate}}");
  }

  @Test
  public void testIntegerExtremumModAndDisjunctions() {
    // the box comes from the linear conjuncts, Mod and Or are tested at its points
    check("Minimize({u + v, u + v >= 3, 0 <= u <= 7, 0 <= v <= 2, Mod(u, 5) == 0}, {u, v}, "
        + "Integers)", //
        "{5,{u->5,v->0}}");
    check("Minimize({5*a + t, 0 <= a <= 1, 0 <= t <= 6, a == 1 || t == 2}, {a, t}, Integers)", //
        "{2,{a->0,t->2}}");
    // a linear objective over wide intervals: the ends of the intervals
    check("Maximize({-3*x, -4 <= x <= 2 || 9 <= x <= 10^15}, {x}, Integers)", //
        "{12,{x->-4}}");
    check("Minimize({-3*x, -4 <= x <= 2 || 9 <= x <= 10^15}, {x}, Integers)", //
        "{-3000000000000000,{x->1000000000000000}}");
    check("Minimize({(x - 7)^2, -4 <= x <= 2 || 6 <= x <= 10^15}, {x}, Integers)", //
        "{0,{x->7}}");
  }
}
