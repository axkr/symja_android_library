package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.form.tex.TeXParser;
import org.matheclipse.core.interfaces.IExpr;

/** Tests forSolve and Roots functions */
public class SolveTest extends ExprEvaluatorTestCase {


  /**
   * An underdetermined system is solved for its last variables, the earlier ones staying free
   * parameters, and svars says so when the variables were asked for. NSolve keeps the first ones.
   */
  /**
   * The real root of a cubic factor whose radicals are written with roots of complex numbers is
   * kept over the reals also when another factor has a multiple root.
   */
  @Test
  public void testRealRootsBesideAMultipleRoot() {
    check("Solve(Expand((x-1)^2*(-5*x^3-3*x^2+9*x-8))==0,x,Reals)", //
        "{{x->1},{x->1},{x->Root(8-9*#1+3*#1^2+5*#1^3&,1,0)}}");
    check("Solve((x+4)*(x-4)^3*(x-1)^2*(-7*x^3-8*x^2+x-4)==0,x,Reals)", //
        "{{x->-4},{x->1},{x->1},{x->4},{x->4},{x->4},{x->Root(4-#1+8*#1^2+7*#1^3&,1,0)}}");
    check("Solve((x-2)^3*(x^2-2)==0,x,Reals)", //
        "{{x->2},{x->2},{x->2},{x->-Sqrt(2)},{x->Sqrt(2)}}");
  }

  /** A factor of degree 5 or more with parameters has <code>Root</code> objects as solutions. */
  @Test
  public void testParametricFactorOfHighDegree() {
    check("Solve((a*z-1)*(z^5+2*z+7-a)==0, z)[[{1,2,6}]]", //
        "{{z->1/a},{z->Root(7-a+2*#1+#1^5&,1,0)},{z->Root(7-a+2*#1+#1^5&,5,0)}}");
    check("Solve((a*z-1)*(z^5+2*z+7-a)==0, z) // Length", //
        "6");
    // the expanded product
    check("Solve(Expand((z-a)*(z^5+2*z+7-a)*(z^6+a*z+2))==0, z) // Length", //
        "12");
    // the solutions are the roots of the equation at a==3
    check("Max(Table(Min(Abs((z/.Solve((z-a)*(z^5+2*z+7-a)==0, z)/.a->3//N)-r)), "
        + "{r, z/.NSolve((z-3)*(z^5+2*z+4)==0, z)})) < 10^(-10)", //
        "True");
    // repeated factors
    check("Tally(Solve((z-a)^2*(z^6+z+7-a)^3==0, z))[[All,2]]", //
        "{2,3,3,3,3,3,3}");
    // a transcendental factor
    check("Solve((Sin(z)-a)*(z^5+2*z+7-a)==0, z) // Length", //
        "7");
    check("Solve((z-a)*(z^5+2*z+7-a)==0, z, MaxRoots->2)", //
        "{{z->a},{z->Root(7-a+2*#1+#1^5&,1,0)}}");
  }

  @Test
  public void testParametricFactorInASystem() {
    check("Solve({(z-a)*(z^5+2*z+7-a)==0, w==2*z}, {z,w})[[{1,2}]]", //
        "{{z->a,w->2*a},{z->Root(7-a+2*#1+#1^5&,1,0),w->2*Root(7-a+2*#1+#1^5&,1,0)}}");
    check("Solve({(z-a)*(z^5+2*z+7-a)==0, w==2*z}, {z,w}) // Length", //
        "6");
  }

  /**
   * The factor <code>z^5+2*z+7-a</code> has one real root for every <code>a</code>. It isn't known
   * which <code>Root</code> objects with parameters are positive.
   */
  @Test
  public void testParametricFactorWithUndecidedRoots() {
    check("Solve((z-a)*(z^5+2*z+7-a)==0, z, Reals)", //
        "{{z->a},{z->Root(-7+a-2*#1-#1^5&,1,0)}}");
    check("Solve((z-a)*(z^5+2*z+7-a)==0&&z>0, z)", //
        "{{z->ConditionalExpression(a,a>0)}," //
            + "{z->ConditionalExpression(Root(7-a+2*#1+#1^5&,\n1,0),Root(7-a+2*#1+#1^5&,1,0)>0)}," //
            + "{z->ConditionalExpression(Root(7-a+2*#1+#1^5&,\n2,0),Root(7-a+2*#1+#1^5&,2,0)>0)}," //
            + "{z->ConditionalExpression(Root(7-a+2*#1+#1^5&,\n3,0),Root(7-a+2*#1+#1^5&,3,0)>0)}," //
            + "{z->ConditionalExpression(Root(7-a+2*#1+#1^5&,\n4,0),Root(7-a+2*#1+#1^5&,4,0)>0)}," //
            + "{z->ConditionalExpression(Root(7-a+2*#1+#1^5&,\n5,0),Root(7-a+2*#1+#1^5&,5,0)>0)}}");
  }

  @Test
  public void testUnderdeterminedSolvesForTheLastVariables() {
    check("Solve(x + y == 3)", //
        "{{y->3-x}}");
    check("Solve({y + z == 1, y + z + x == 2})", //
        "{{x->1,z->1-y}}");
    check("Solve(x + y^2 == 2)", //
        "{{x->2-y^2}}");
    check("Solve(a*x + b == 0)", //
        "{{b->-a*x}}");
    check("Solve(x*y == 1)", //
        "{{y->1/x}}");
    check("Solve({y == 1, x == 2})", //
        "{{x->2,y->1}}");
    check("Solve(x + y == 2, {x, y})", //
        "{{y->2-x}}");
    check("Solve(x + 2*y == 3, {y, x})", //
        "{{x->3-2*y}}");
    check("Solve(a*x + b*y + c*z == d, {x, y, z})", //
        "{{z->(d-a*x-b*y)/c}}");
    check("Solve({2*x + y + 2*z == 2, x - y + 3*z == 1}, {x, y, z})", //
        "{{y->1/5*(4-4*x),z->1/5*(3-3*x)}}");
    check("Solve({x + y + z == 2, 2*x + 2*y + 2*z == 4, x - z == 1}, {x, y, z})", //
        "{{y->3-2*x,z->-1+x}}");
    check("Solve(x^2 + y^2 == 1, {x, y})", //
        "{{y->-Sqrt(1-x^2)},{y->Sqrt(1-x^2)}}");
    check("Solve(x + y == 2, Reals)", //
        "{{y->2-x}}");
    check("NSolve({x + y + z == 2, x - y == 1}, {x, y, z})", //
        "{{x->0.5*(3.0-z),y->0.5*(1.0-z)}}");
    // no solution, and a unique one, are not affected
    check("Solve({x + y == 2, x + y == 3}, {x, y})", //
        "{}");
    check("Solve({x + 2*y == 3, 3*x + 4*y == 5, x + y + z == 1}, {x, y, z})", //
        "{{x->-1,y->2,z->0}}");
  }

  @Test
  public void testSolveDomainFromElementConditions() {
    // Element(var, dom) for every variable solves over that domain
    check("Solve({y^2 == 9, Element(y, Integers)}, y)", //
        "{{y->-3},{y->3}}");
    check("Solve({y^2 == -9, Element(y, Reals)}, y)", //
        "{}");
    check("Solve({u + v == 4, u - v == 2, Element({u, v}, Reals)}, {u, v})", //
        "{{u->3,v->1}}");
    // a condition on a parameter is no domain of the variables
    check("Solve({y^2 == a, Element(a, Reals)}, y)", //
        "Solve({y^2==a,a∈Reals},y)");
  }

  @Test
  public void testSimple() {
    check("Solve(True,{x,y,z})", //
        "{{}}");
    check("Solve(False,{x,y,z})", //
        "{}");
    check("Solve({},{x,y,z})", //
        "{{}}");
  }


  @Test
  public void testSolveBasics() {
    check("Solve(x - 5 == 0, x)", //
        "{{x->5}}");
    check("Solve(x^2 + 3x - 10 == 0, x)", //
        "{{x->-5},{x->2}}");
    check("Solve(x^2 - 4 == 0, x)", //
        "{{x->-2},{x->2}}");
    check("Solve(2*x^2 - 8 == 0, x)", //
        "{{x->-2},{x->2}}");
    check("Solve(x^2 + 1 == 0, x)", //
        "{{x->-I},{x->I}}");
    check("Solve(x^2 - 5 == 0, x)", //
        "{{x->-Sqrt(5)},{x->Sqrt(5)}}");
    check("Solve(x == 0, x)", //
        "{{x->0}}");
    check("Solve(x == x, x)", //
        "{{}}");
    check("Solve(2 == 3, x)", //
        "{}");
    check("Solve(Sqrt(x) == 3, x)", //
        "{{x->9}}");
    check("Solve(Abs(x) == 3, x)", //
        "{{x->-3},{x->3}}");
    check("Solve(Log(x) == 2, x)", //
        "{{x->E^2}}");
  }

  @Test
  public void testSolveLogarithmsDoNotRestateTheEquation() {
    // Taking logarithms of 1 + E^(1/v)*v == E^c gives an equation which exponentiates back to
    // E^c - E^(1/v)*v == 1, whose logarithms are the equation again: StackOverflowError.
    check("Solve(Log(1+E^(1/v)*v)==c, v)", //
        "Solve(Log(1+E^(1/v)*v)==c,v)");
    // one round of it is still what answers these
    check("Solve(Log(1+E^(1/v)*v)==C-Log(x), v)", //
        "{{v->-1/ProductLog(-1/(-1+E^C/x))}}");
    check("Solve(E^(1/v)*v==c, v)", //
        "{{v->-1/ProductLog(-1/c)}}");
  }

  @Test
  public void testSolveInterpolatingFunctionFromFixedStartValues() {
    // Newton's method from the fixed start values converges to the root at 0.5, not to the first
    // root 0.2 of the domain
    check("f=Interpolation(Table({t,(t-0.2)*(0.5-t)},{t,0,1,0.1}));"
        + "Quiet({Solve(f(t)==0,t),NSolve(f(t)==0,t)})", //
        "{{{t->0.5}},{{t->0.5}}}");
    // a monotone function without a root in the domain is inverted on its extrapolation
    check("g=Interpolation({{0,2.},{1,3.},{2,4.}});Quiet(Solve(g(t)==0,t))", //
        "{{t->-2.0}}");
    // Newton's method stops beside the vertex of the parabola, which isn't a root: the solution is
    // left to the inverse function
    check("g=Interpolation({{0,1.},{1,3.},{2,4.}});s=t/.First(Quiet(Solve(g(t)==10,t)));"
        + "{Head(s)===InverseFunction(g,1,1),First(s)}", //
        "{True,10}");
    // Reduce can't rationalize the data of an interpolating function
    check("g=Interpolation({{0,1.},{1,3.},{2,4.}});Head(Reduce(g(t)==2,t))", //
        "Reduce");
  }

  @Test
  public void testSolveModulus() {
    // 3^2 == 4^2 == 2 modulo 7
    check("Solve({x^2 == 2, y == x}, {x, y}, Modulus -> 7)", //
        "{{x->3,y->3},{x->4,y->4}}");
    check("Solve(x^2 == 2 && y == x, {x, y}, Modulus -> 7)", //
        "{{x->3,y->3},{x->4,y->4}}");
    // 3 isn't a quadratic residue modulo 7
    check("Solve({x^2 == 3, y == x}, {x, y}, Modulus -> 7)", //
        "{}");

    check("Solve(x^2 == 2, x, Modulus -> 7)", //
        "{{x->3},{x->4}}");
    check("Solve(2*x == 3, x, Modulus -> 7)", //
        "{{x->5}}");
    // a non prime modulus is enumerated as well
    check("Solve(x^2 == 1, x, Modulus -> 8)", //
        "{{x->1},{x->3},{x->5},{x->7}}");
    check("Solve(2*x == 3, x, Modulus -> 8)", //
        "{}");
    check("Solve({x + y == 3, x - y == 1}, {x, y}, Modulus -> 5)", //
        "{{x->2,y->1}}");
    check("Solve(x*y == 1, {x, y}, Modulus -> 3)", //
        "{{x->1,y->1},{x->2,y->2}}");
    // a variable which doesn't occur in the equations isn't part of the solution
    check("Solve(x^2 == 2, {x, y}, Modulus -> 7)", //
        "{{x->3},{x->4}}");
    check("Solve({x^2 == 2, y == x}, {x, y}, Modulus -> 7, MaxRoots -> 1)", //
        "{{x->3,y->3}}");
    // an equation which is always fulfilled
    check("Solve(x == x, x, Modulus -> 7)", //
        "{{}}");
    // the value of the option isn't a positive integer
    check("Solve(x^2 == 2, x, Modulus -> -7)", //
        "Solve(x^2==2,x,Modulus->-7)");
    // only polynomial systems with rational coefficients are solved modulo an integer
    check("Solve(Sin(x) == 0, x, Modulus -> 5)", //
        "Solve(Sin(x)==0,x,Modulus->5)");
    check("Solve(Pi*x == 1, x, Modulus -> 5)", //
        "Solve(Pi*x==1,x,Modulus->5)");
    // the equations contain a symbol which isn't solved for
    check("Solve(x + a == 2, x, Modulus -> 5)", //
        "{{x->2+4*a}}");
    // 2 is no quadratic residue modulo the prime 1000003 = 3 (mod 8)
    check("Solve(x^2 == 2, x, Modulus -> 1000003)", //
        "{}");
  }

  @Test
  public void testSinX() {
    check("Solve(Sin(x)==b,x)", //
        "{{x->ConditionalExpression(Pi-ArcSin(b)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcSin(b)+\n" //
            + "2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testEliminate() {
    check("Eliminate({(a*x + b)/(c*x + d)==y},x)", //
        "True");
    // check(
    // "Eliminate(E^(-x)==0,x)", //
    // "False");
    // the elimination is algebraic and doesn't decide whether the equation has a solution
    checkNumeric("Eliminate(Abs(x-1)==(-1),x)", //
        "True");
  }

  @Test
  public void testRootsX6001() {
    check("Roots(x^6-1==0, x)", //
        "x==-1||x==1||x==-(-1)^(1/3)||x==(-1)^(1/3)||x==-(-1)^(2/3)||x==(-1)^(2/3)");
  }

  @Test
  public void testRootsX16001() {
    check("Roots(x^16-1==0,x)", //
        "x==-1||x==-I||x==I||x==1||x==-(-1)^(1/8)||x==(-1)^(1/8)||x==-(-1)^(1/4)||x==(-1)^(\n"
            + "1/4)||x==-(-1)^(3/8)||x==(-1)^(3/8)||x==-(-1)^(5/8)||x==(-1)^(5/8)||x==-(-1)^(3/\n"
            + "4)||x==(-1)^(3/4)||x==-(-1)^(7/8)||x==(-1)^(7/8)");
  }

  @Test
  public void testSolveX16001() {
    check("Solve(x^16-1==0,x)", //
        "{{x->-1},{x->-I},{x->I},{x->1},{x->-(-1)^(1/8)},{x->(-1)^(1/8)},{x->-(-1)^(1/4)},{x->(-\n"
            + "1)^(1/4)},{x->-(-1)^(3/8)},{x->(-1)^(3/8)},{x->-(-1)^(5/8)},{x->(-1)^(5/8)},{x->-(-\n"
            + "1)^(3/4)},{x->(-1)^(3/4)},{x->-(-1)^(7/8)},{x->(-1)^(7/8)}}");
  }

  @Test
  public void testSolveX16002() {
    check("Solve(x^16+1==0,x)", //
        "{{x->-(-1)^(1/16)},{x->(-1)^(1/16)},{x->-(-1)^(3/16)},{x->(-1)^(3/16)},{x->-(-1)^(\n"
            + "5/16)},{x->(-1)^(5/16)},{x->-(-1)^(7/16)},{x->(-1)^(7/16)},{x->-(-1)^(9/16)},{x->(-\n"
            + "1)^(9/16)},{x->-(-1)^(11/16)},{x->(-1)^(11/16)},{x->-(-1)^(13/16)},{x->(-1)^(13/\n"
            + "16)},{x->-(-1)^(15/16)},{x->(-1)^(15/16)}}");
  }

  @Test
  public void testSolveAX3B001() {
    check("Solve(a*x^3+b==0,x)",
        "{{x->-b^(1/3)/a^(1/3)},{x->((-1)^(1/3)*b^(1/3))/a^(1/3)},{x->(-(-1)^(2/3)*b^(1/3))/a^(\n"
            + "1/3)}}");
  }

  @Test
  public void testSolveX4B001() {
    // check("Trace(Solve(x^6-b==0,x))",
    // "???");
    check("Solve(x^4+b==0,x)", //
        "{{x->(-1)^(1/4)*b^(1/4)},{x->-(-1)^(1/4)*b^(1/4)},{x->(-1)^(3/4)*b^(1/4)},{x->-(-\n"
            + "1)^(3/4)*b^(1/4)}}");
  }

  @Test
  public void testSolveX4B002() {
    check("Solve(x^4-b==0,x)", //
        "{{x->-b^(1/4)},{x->-I*b^(1/4)},{x->I*b^(1/4)},{x->b^(1/4)}}");
  }

  @Test
  public void testSolveAX5B001() {
    check("Solve(a*x^5+b==0,x)",
        "{{x->-b^(1/5)/a^(1/5)},{x->((-1)^(1/5)*b^(1/5))/a^(1/5)},{x->(-(-1)^(2/5)*b^(1/5))/a^(\n"
            + "1/5)},{x->((-1)^(3/5)*b^(1/5))/a^(1/5)},{x->(-(-1)^(4/5)*b^(1/5))/a^(1/5)}}");
  }

  @Test
  public void testSolveAX5B002() {
    check("Solve(a*x^5-b==0,x)",
        "{{x->b^(1/5)/a^(1/5)},{x->(-(-1)^(1/5)*b^(1/5))/a^(1/5)},{x->((-1)^(2/5)*b^(1/5))/a^(\n"
            + "1/5)},{x->(-(-1)^(3/5)*b^(1/5))/a^(1/5)},{x->((-1)^(4/5)*b^(1/5))/a^(1/5)}}");
  }

  @Test
  public void testSolve7X519002() {
    check("Solve(7*x^5-19==0,x) ",
        "{{x->-(-19/7)^(1/5)},{x->(19/7)^(1/5)},{x->(-1)^(2/5)*(19/7)^(1/5)},{x->-(-1)^(3/\n"
            + "5)*(19/7)^(1/5)},{x->(-1)^(4/5)*(19/7)^(1/5)}}");
    check("Solve(7*x^5-19==0,x) // N",
        "{{x->-0.987845+I*(-0.717711)},{x->1.22104},{x->0.377323+I*1.16128},{x->0.377323+I*(-1.16128)},{x->-0.987845+I*0.717711}}");
  }

  @Test
  public void testSolveX6B001() {
    check("Solve(x^6+b==0,x)", //
        "{{x->-I*b^(1/6)},{x->I*b^(1/6)},{x->(-1)^(1/6)*b^(1/6)},{x->-(-1)^(1/6)*b^(1/6)},{x->(-\n"
            + "1)^(5/6)*b^(1/6)},{x->-(-1)^(5/6)*b^(1/6)}}");
  }

  @Test
  public void testSolveX6B002() {
    check("Solve(x^6-b==0,x)",
        "{{x->-b^(1/6)},{x->b^(1/6)},{x->(-1)^(1/3)*b^(1/6)},{x->-(-1)^(1/3)*b^(1/6)},{x->(-\n"
            + "1)^(2/3)*b^(1/6)},{x->-(-1)^(2/3)*b^(1/6)}}");
  }

  @Test
  public void testSolveX8B001() {
    check("Solve(x^8+b==0,x)", //
        "{{x->(-1)^(1/8)*b^(1/8)},{x->-(-1)^(1/8)*b^(1/8)},{x->(-1)^(3/8)*b^(1/8)},{x->-(-\n"
            + "1)^(3/8)*b^(1/8)},{x->(-1)^(5/8)*b^(1/8)},{x->-(-1)^(5/8)*b^(1/8)},{x->(-1)^(7/8)*b^(\n"
            + "1/8)},{x->-(-1)^(7/8)*b^(1/8)}}");
  }

  @Test
  public void testSolveX8B002() {
    check("Solve(x^8-b==0,x)", //
        "{{x->-b^(1/8)},{x->-I*b^(1/8)},{x->I*b^(1/8)},{x->b^(1/8)},{x->(-1)^(1/4)*b^(1/8)},{x->-(-\n"
            + "1)^(1/4)*b^(1/8)},{x->(-1)^(3/4)*b^(1/8)},{x->-(-1)^(3/4)*b^(1/8)}}");
  }

  @Test
  public void testSolveX10001() {
    check("Solve(x^10-1==0,x)", //
        "{{x->-1},{x->1},{x->-(-1)^(1/5)},{x->(-1)^(1/5)},{x->-(-1)^(2/5)},{x->(-1)^(2/5)},{x->-(-\n"
            + "1)^(3/5)},{x->(-1)^(3/5)},{x->-(-1)^(4/5)},{x->(-1)^(4/5)}}");
  }

  @Test
  public void testSolveX10002() {
    check("Solve(x^10-15==0,x)", //
        "{{x->-15^(1/10)},{x->15^(1/10)},{x->(-1)^(1/5)*15^(1/10)},{x->-(-1)^(1/5)*15^(1/\n"
            + "10)},{x->(-1)^(2/5)*15^(1/10)},{x->-(-1)^(2/5)*15^(1/10)},{x->(-1)^(3/5)*15^(1/\n"
            + "10)},{x->-(-1)^(3/5)*15^(1/10)},{x->(-1)^(4/5)*15^(1/10)},{x->-(-1)^(4/5)*15^(1/\n"
            + "10)}}");
  }

  @Test
  public void testSolveX10B001() {
    check("Solve(x^10+b==0,x)",
        "{{x->-I*b^(1/10)},{x->I*b^(1/10)},{x->(-1)^(1/10)*b^(1/10)},{x->-(-1)^(1/10)*b^(\n"
            + "1/10)},{x->(-1)^(3/10)*b^(1/10)},{x->-(-1)^(3/10)*b^(1/10)},{x->(-1)^(7/10)*b^(1/\n"
            + "10)},{x->-(-1)^(7/10)*b^(1/10)},{x->(-1)^(9/10)*b^(1/10)},{x->-(-1)^(9/10)*b^(1/\n"
            + "10)}}");
  }

  @Test
  public void testSolveX10B002() {
    check("Solve(x^10-b==0,x)", //
        "{{x->-b^(1/10)},{x->b^(1/10)},{x->(-1)^(1/5)*b^(1/10)},{x->-(-1)^(1/5)*b^(1/10)},{x->(-\n"
            + "1)^(2/5)*b^(1/10)},{x->-(-1)^(2/5)*b^(1/10)},{x->(-1)^(3/5)*b^(1/10)},{x->-(-1)^(\n"
            + "3/5)*b^(1/10)},{x->(-1)^(4/5)*b^(1/10)},{x->-(-1)^(4/5)*b^(1/10)}}");
  }

  @Test
  public void testSolveAX10B001() {
    check("Solve(a*x^10+b==0,x)",
        "{{x->(-I*b^(1/10))/a^(1/10)},{x->(I*b^(1/10))/a^(1/10)},{x->((-1)^(1/10)*b^(1/10))/a^(\n"
            + "1/10)},{x->(-(-1)^(1/10)*b^(1/10))/a^(1/10)},{x->((-1)^(3/10)*b^(1/10))/a^(1/10)},{x->(-(-\n"
            + "1)^(3/10)*b^(1/10))/a^(1/10)},{x->((-1)^(7/10)*b^(1/10))/a^(1/10)},{x->(-(-1)^(7/\n"
            + "10)*b^(1/10))/a^(1/10)},{x->((-1)^(9/10)*b^(1/10))/a^(1/10)},{x->(-(-1)^(9/10)*b^(\n"
            + "1/10))/a^(1/10)}}");
  }

  @Test
  public void testSolveAX8B001() {
    check("Solve(a*x^8+b==0,x)", //
        "{{x->((-1)^(1/8)*b^(1/8))/a^(1/8)},{x->(-(-1)^(1/8)*b^(1/8))/a^(1/8)},{x->((-1)^(\n"
            + "3/8)*b^(1/8))/a^(1/8)},{x->(-(-1)^(3/8)*b^(1/8))/a^(1/8)},{x->((-1)^(5/8)*b^(1/8))/a^(\n"
            + "1/8)},{x->(-(-1)^(5/8)*b^(1/8))/a^(1/8)},{x->((-1)^(7/8)*b^(1/8))/a^(1/8)},{x->(-(-\n"
            + "1)^(7/8)*b^(1/8))/a^(1/8)}}");
  }

  @Test
  public void testSolveAX11B001() {
    check("Solve(a*x^11-b==0,x)",
        "{{x->b^(1/11)/a^(1/11)},{x->(-(-1)^(1/11)*b^(1/11))/a^(1/11)},{x->((-1)^(2/11)*b^(\n"
            + "1/11))/a^(1/11)},{x->(-(-1)^(3/11)*b^(1/11))/a^(1/11)},{x->((-1)^(4/11)*b^(1/11))/a^(\n"
            + "1/11)},{x->(-(-1)^(5/11)*b^(1/11))/a^(1/11)},{x->((-1)^(6/11)*b^(1/11))/a^(1/11)},{x->(-(-\n"
            + "1)^(7/11)*b^(1/11))/a^(1/11)},{x->((-1)^(8/11)*b^(1/11))/a^(1/11)},{x->(-(-1)^(9/\n"
            + "11)*b^(1/11))/a^(1/11)},{x->((-1)^(10/11)*b^(1/11))/a^(1/11)}}");
  }

  @Test
  public void testSolveX24B001() {
    check("Solve(x^24==1,x)", //
        "{{x->-1},{x->-I},{x->I},{x->1},{x->-(-1)^(1/12)},{x->(-1)^(1/12)},{x->-(-1)^(1/6)},{x->(-\n"
            + "1)^(1/6)},{x->-(-1)^(1/4)},{x->(-1)^(1/4)},{x->-(-1)^(1/3)},{x->(-1)^(1/3)},{x->-(-\n"
            + "1)^(5/12)},{x->(-1)^(5/12)},{x->-(-1)^(7/12)},{x->(-1)^(7/12)},{x->-(-1)^(2/3)},{x->(-\n"
            + "1)^(2/3)},{x->-(-1)^(3/4)},{x->(-1)^(3/4)},{x->-(-1)^(5/6)},{x->(-1)^(5/6)},{x->-(-\n"
            + "1)^(11/12)},{x->(-1)^(11/12)}}");
  }

  @Test
  public void testSolveX4_15001() {
    // github #204
    check("Solve(x^4 - 15 == 0, x)", //
        "{{x->-15^(1/4)},{x->-I*15^(1/4)},{x->I*15^(1/4)},{x->15^(1/4)}}");
  }

  @Test
  public void testSolveX4_15002() {
    check("Solve(x^4 + 15 == 0, x) ", //
        "{{x->-(-15)^(1/4)},{x->-I*(-15)^(1/4)},{x->I*(-15)^(1/4)},{x->(-15)^(1/4)}}");
  }

  @Test
  public void testSolveX3_15001() {
    check("Solve(x^3 + 15 == 0, x)", //
        "{{x->(-15)^(1/3)},{x->-15^(1/3)},{x->-(-1)^(2/3)*15^(1/3)}}");
  }

  @Test
  public void testSolveX3_15002() {
    check("Solve(x^3 - 15 == 0, x)", //
        "{{x->-(-15)^(1/3)},{x->15^(1/3)},{x->(-1)^(2/3)*15^(1/3)}}");
  }

  @Test
  public void testSolveIntegersExactPolynomial() {
    // A single univariate polynomial equation has a finite, exactly computable set of integer
    // roots (they divide the constant term), so it is solved exactly instead of by a bounded
    // constraint-solver search. x^5+x^4-4*x-4 == (1+x)*(x^2-2)*(x^2+2), and the constraint solver
    // used to miss the root -1 entirely and answer {}.
    check("Solve(-4 - 4*x + x^4 + x^5 == 0, x, Integers)", //
        "{{x->-1}}");
    check("Solve(x^4 == 4, x, Integers)", //
        "{}");
    check("Solve(x^3 == 8, x, Integers)", //
        "{{x->2}}");
    check("Solve(x^2 - 2 == 0, x, Integers)", //
        "{}");
    // a zero constant term means the variable was factored out, contributing the root 0 with
    // its multiplicity
    check("Solve(x^5 - x^2 == 0, x, Integers)", //
        "{{x->0},{x->0},{x->1}}");
    // rational coefficients are cleared before the divisor enumeration
    check("Solve(1 - (i*1)/10 == 0, i, Integers)", //
        "{{i->10}}");
    // inequality constraints are applied as a filter afterwards
    check("Solve({x^2 == 4, x > 0}, x, Integers)", //
        "{{x->2}}");
  }

  @Test
  public void testSolveIntegersParametric() {
    // An unbounded linear Diophantine equation has infinitely many solutions, so the family is
    // returned in closed form. Previously a default search box was enumerated instead, yielding
    // an arbitrary 1000-tuple prefix starting at x == -499.
    check("Solve({x + y == 5}, {x, y}, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers),y->ConditionalExpression(5-C(1),C(\n"
            + "1)∈Integers)}}");
    // the same system written as expr == 0 must give the same answer
    check("Solve(x + y - 5 == 0, {x, y}, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers),y->ConditionalExpression(5-C(1),C(\n"
            + "1)∈Integers)}}");
    // the offset of the family is reduced against its own lattice, so the particular solution is
    // the smallest non negative one rather than whichever point the elimination happened to reach
    check("Solve({15*n + 17*m == 200}, {n, m}, Integers)", //
        "{{n->ConditionalExpression(2+17*C(1),C(1)∈Integers),m->ConditionalExpression(10-\n"
            + "15*C(1),C(1)∈Integers)}}");
    // gcd(2, 4) does not divide 5, so there is no integer solution
    check("Solve({2*x + 4*y == 5}, {x, y}, Integers)", //
        "{}");
    // 2 x == 4 y is x == 2 t, y == t; it is not y == x/2, which is not an integer for odd x
    check("Solve(2*x == 4*y, {x, y}, Integers)", //
        "{{x->ConditionalExpression(2*C(1),C(1)∈Integers),y->ConditionalExpression(C(1),C(\n"
            + "1)∈Integers)}}");
    // an inconsistent system is decided from the coefficients rather than by exhausting a search
    // box, which is what made this answer take seconds
    check("Solve(x + 2*y == 1 && 2*x + 4*y == 3, {x, y}, Integers)", //
        "{}");
  }

  /**
   * More unknowns than independent equations means the solution set is an unbounded lattice. It is
   * reported with one fresh parameter per degree of freedom; enumerating a prefix of it out of a
   * default search box, as the constraint solver did, is an arbitrary answer.
   */
  @Test
  public void testSolveIntegersLinearSystem() {
    check("Solve(2*x + 3*y - 5*z == 1 && 3*x - 4*y + 7*z == 3, {x, y, z}, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers),y->ConditionalExpression(22-29*C(\n"
            + "1),C(1)∈Integers),z->ConditionalExpression(13-17*C(1),C(1)∈Integers)}}");
    check("Solve(x + y + z == 1, {x, y, z}, Integers)", //
        "{{x->ConditionalExpression(C(1),(C(1)|C(2))∈Integers),y->ConditionalExpression(C(\n"
            + "2),(C(1)|C(2))∈Integers),z->ConditionalExpression(1-C(1)-C(2),(C(1)|C(2))∈Integers)}}");
    // asking for a specific number of solutions asks for instances, not for the family
    check("Solve(x + y == 5, {x, y}, Integers, MaxRoots -> 3)", //
        "{{x->-1,y->6},{x->0,y->5},{x->1,y->4}}");
  }

  @Test
  public void testSolveRootObjects() {
    // A quintic which is irreducible over the rationals cannot be solved in radicals
    // (Abel-Ruffini), so its roots are represented exactly by inert Root(f&, k, 0) objects
    // instead of being silently approximated by floating point numbers.
    check("Solve(x^5 + 2*x + 1 == 0, x)", //
        "{{x->Root(1+2*#1+#1^5&,1,0)},{x->Root(1+2*#1+#1^5&,2,0)},{x->Root(1+2*#1+#1^5&,3,\n"
            + "0)},{x->Root(1+2*#1+#1^5&,4,0)},{x->Root(1+2*#1+#1^5&,5,0)}}");
    // x^6+2*x+1 factorizes into (1+x)*(1+x-x^2+x^3-x^4+x^5): the linear factor keeps its exact
    // root and only the unsolvable quintic factor becomes Root objects
    check("Solve(x^6 + 2*x + 1 == 0, x)", //
        "{{x->-1},{x->Root(1+#1-#1^2+#1^3-#1^4+#1^5&,1,0)},{x->Root(1+#1-#1^2+#1^3-#1^4+#1^\n"
            + "5&,2,0)},{x->Root(1+#1-#1^2+#1^3-#1^4+#1^5&,3,0)},{x->Root(1+#1-#1^2+#1^3-#1^4+#1^\n"
            + "5&,4,0)},{x->Root(1+#1-#1^2+#1^3-#1^4+#1^5&,5,0)}}");
    // NSolve explicitly asks for numbers, so it never builds Root objects at all and keeps the
    // ordering of the numerical root finder
    check("NSolve(x^5 + 2*x + 1 == 0, x)", //
        "{{x->-0.701874+I*(-0.879697)},{x->-0.701874+I*0.879697},{x->-0.486389},{x->0.945068+I*(-0.854518)},{x->0.945068+I*0.854518}}");
    // N(...) instead resolves the Root objects one by one, so the values come out in the Root
    // k-ordering (real roots first)
    check("N(Solve(x^5 + 2*x + 1 == 0, x))", //
        "{{x->-0.486389},{x->-0.701874+I*(-0.879697)},{x->-0.701874+I*0.879697},{x->0.945068+I*(-0.854518)},{x->0.945068+I*0.854518}}");
    // polynomials which DO have a radical form must keep it
    check("Solve(x^5 - 1 == 0, x)", //
        "{{x->1},{x->-(-1)^(1/5)},{x->(-1)^(2/5)},{x->-(-1)^(3/5)},{x->(-1)^(4/5)}}");
    check("Solve(x^5 - x^2 == 0, x)", //
        "{{x->0},{x->0},{x->1},{x->-(-1)^(1/3)},{x->(-1)^(2/3)}}");
  }

  @Test
  public void testSolveRationals() {
    // Sqrt(2) is irrational, so there is no rational solution
    check("Solve(x^2 == 2, x, Rationals)", //
        "{}");
    // +/-I is not real, let alone rational
    check("Solve(x^2 == -1, x, Rationals)", //
        "{}");
    check("Solve(x^2 == 4, x, Rationals)", //
        "{{x->-2},{x->2}}");
    check("Solve(2*x == 3, x, Rationals)", //
        "{{x->3/2}}");
  }

  /**
   * The solution set is enumerated only once every variable is proved to lie in a finite range. The
   * constraint solver searched a fixed interval instead, so a system whose solutions lay outside it
   * was reported as having none.
   */
  @Test
  public void testSolveIntegersBoundsAreProved() {
    // x is bounded directly and the equality carries that bound over to y, far outside the old box
    check("Solve(x + y == 20000 && x >= 0 && y >= 0 && x <= 3, {x, y}, Integers)", //
        "{{x->0,y->20000},{x->1,y->19999},{x->2,y->19998},{x->3,y->19997}}");
    // a disjunction and a disequality are part of the condition, not something to drop
    check("Solve(0 <= x <= 3 && x != 1 && (x == 0 || x >= 2), x, Integers)", //
        "{{x->0},{x->2},{x->3}}");
    check(
        "Solve(r == 0 && g >= 0 && h >= 0 && h <= 8 && m >= 0 && g + h == 4 && 2*m == g "
            + "&& Mod(g + 2*h, 4) == 0 && m != 1, {r, g, h, m}, Integers)", //
        "{{r->0,g->0,h->4,m->0},{r->0,g->4,h->0,m->2}}");
    // a coefficient beyond the range of a machine integer is not rounded
    check("Solve(9007199254740993*x == 9007199254740993 && 0 <= x <= 2, x, Integers)", //
        "{{x->1}}");
  }

  /** Congruences are solved as congruences rather than by testing every candidate. */
  @Test
  public void testSolveIntegersCongruences() {
    check("Solve(0 <= x <= 20 && Mod(6*x + 4, 10) == 0, x, Integers)", //
        "{{x->1},{x->6},{x->11},{x->16}}");
    // an odd number is never divisible by four
    check("Solve(0 <= x <= 20 && Mod(2*x + 1, 4) == 0, x, Integers)", //
        "{}");
    check("Solve(Mod(x, 3) == 1 && Mod(x, 5) == 2 && 0 <= x < 30, x, Integers)", //
        "{{x->7},{x->22}}");
    check("Solve(0 <= x <= 5 && 0 <= y <= 5 && Mod(x + 2*y, 4) == 3, {x, y}, Integers)", //
        "{{x->1,y->1},{x->1,y->3},{x->1,y->5},{x->3,y->0},{x->3,y->2},{x->3,y->4},{x->5,y->\n"
            + "1},{x->5,y->3},{x->5,y->5}}");
  }

  /** Mod takes the sign of the divisor and Quotient rounds towards minus infinity. */
  @Test
  public void testSolveIntegersFlooredModQuotient() {
    check("Solve({y==Mod(x,3), -4<=x<=0, -2<=y<=2},{x,y},Integers)", //
        "{{x->-4,y->2},{x->-3,y->0},{x->-2,y->1},{x->-1,y->2},{x->0,y->0}}");
    check("Solve({y==Mod(x,-3), 0<=x<=4, -2<=y<=2},{x,y},Integers)", //
        "{{x->0,y->0},{x->1,y->-2},{x->2,y->-1},{x->3,y->0},{x->4,y->-2}}");
    check("Solve({y==Quotient(x,3), -4<=x<=0, -2<=y<=2},{x,y},Integers)", //
        "{{x->-4,y->-2},{x->-3,y->-1},{x->-2,y->-1},{x->-1,y->-1},{x->0,y->0}}");
    check("Solve({y==Quotient(x,-3), 0<=x<=4, -2<=y<=2},{x,y},Integers)", //
        "{{x->0,y->0},{x->1,y->-1},{x->2,y->-1},{x->3,y->-1},{x->4,y->-2}}");
  }

  /**
   * An integer condition whose solution set was not proved finite is a family or stays unevaluated.
   * Enumerating a search window answers a different question, and an empty list would be plainly
   * wrong.
   */
  @Test
  public void testSolveIntegersUnboundedIsNoList() {
    check("Solve(x >= 0, x, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers&&C(1)>=0)}}");
    // a residue class is the lattice of a congruence
    check("Solve(Mod(x, 3) == 1, x, Integers)", //
        "{{x->ConditionalExpression(1+3*C(1),C(1)∈Integers)}}");
    // finite, but beyond the enumeration budget
    check("Solve(0 <= x <= 1000001, x, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers&&C(1)>=0&&C(1)<=1000001)}}");
  }

  /** A domain does not change a tautology or a contradiction. */
  @Test
  public void testSolveIntegersTruthValues() {
    check("Solve(False, x, Integers)", //
        "{}");
    check("Solve(True, x, Integers)", //
        "{{}}");
  }

  @Test
  public void testSolveIntegersBounded() {
    // The inequality constraints bound every variable, so the constraint solver can enumerate the
    // finite solution set. The rules follow the order in which the variables were listed - the
    // TreeMap inside ChocoConvert would order them alphabetically ({m->10,n->2}) instead.
    check("Solve({15*n + 17*m == 200, n >= 0, m >= 0}, {n, m}, Integers)", //
        "{{n->2,m->10}}");
    check("Solve({x + y == 5, x >= 0, y >= 0}, {x, y}, Integers)", //
        "{{x->0,y->5},{x->1,y->4},{x->2,y->3},{x->3,y->2},{x->4,y->1},{x->5,y->0}}");
    check("Solve({x + y == 10, x >= 0, y >= 0, x <= 5, y <= 5}, {x, y}, Integers)", //
        "{{x->5,y->5}}");
    check("Solve({x + y == 5, x > 0, y > 0}, {x, y}, Integers)", //
        "{{x->1,y->4},{x->2,y->3},{x->3,y->2},{x->4,y->1}}");
  }

  /**
   * An even power of <code>Abs(u)</code> is the power of <code>u</code> over the reals and their
   * subsets, so an empty solution set of the rewritten system is the answer.
   */
  @Test
  public void testSolveSquaredAbsRealSubdomains() {
    check("Solve(-3<=t<=3 && t>Abs(t)^2, t, Integers)", //
        "{}");
    check("Solve(-6<=t<=6 && -6<=s<=6 && Abs(t-s)^2+Abs(s)^2<1 && t!=s, {t,s}, Integers)", //
        "{}");
    check("Solve(Abs(t)^4 + 3 == 2*t, t, Reals)", //
        "{}");
    check("Solve(-3<=t<=3 && t<Abs(t-1)^2-1, t, Integers)", //
        "{{t->-3},{t->-2},{t->-1}}");
    // the double root of the rewritten t^2+t^4 is one root of the original equation
    check("Solve(Abs(t)^2+t^4==0, t)", //
        "{{t->0}}");
  }

  /**
   * The constraints bound the variables beyond the default search box: the bounds are proved by
   * propagation and searched as a whole.
   */
  @Test
  public void testSolveIntegersProvedBounds() {
    check("Solve(a*b==90000 && a>20000 && b>0, {a,b}, Integers)", //
        "{{a->22500,b->4},{a->30000,b->3},{a->45000,b->2},{a->90000,b->1}}");
    check("Solve(a*b==-90000 && a<-20000 && b>0, {a,b}, Integers)", //
        "{{a->-90000,b->1},{a->-45000,b->2},{a->-30000,b->3},{a->-22500,b->4}}");
    check("Solve(a*b==90000 && a>20000 && b>0 && a-b==89999, {a,b}, Integers)", //
        "{{a->90000,b->1}}");
    check("Solve(a*b==90001 && a>20000 && 1<b<4, {a,b}, Integers)", //
        "{}");
  }

  /**
   * By default every solution of a bounded integer system is returned; MaxRoots limits the number
   * of all the solutions, also of a disjunction.
   */
  @Test
  public void testSolveIntegersMaxRoots() {
    check("Options(Solve, MaxRoots)", //
        "{MaxRoots->Infinity}");
    check("Length(Solve(-20<=a<=20 && -20<=b<=20, {a,b}, Integers))", //
        "1681");
    check("Length(Solve(-20<=a<=20 && -20<=b<=20 && (a>0||b>0), {a,b}, Integers))", //
        "1240");
    check(
        "Length(Solve(-20<=a<=20 && -20<=b<=20 && (a>0||b>0), {a,b}, Integers, MaxRoots->1000))", //
        "1000");
  }

  @Test
  public void testSolveAbs() {
    // Abs(...) is never negative -> no solution. Previously the backward substitution handed the
    // boolean S.True back as if it were a value, yielding the bogus rule {{x->True}}.
    check("Solve(Abs(x) == -1, x)", //
        "{}");
    check("Solve(Abs(x - 2) == 5, x)", //
        "{{x->-3},{x->7}}");
    check("Solve(Abs(2*x) == 4, x)", //
        "{{x->-2},{x->2}}");
    check("Solve(3*Abs(x) == 12, x)", //
        "{{x->-4},{x->4}}");
    // a right hand side of unknown sign is inverted like a non-negative one
    check("Solve(Abs(x) == a, x)", //
        "{{x->-a},{x->a}}");
    check("Solve(Abs(x) == 0, x)", //
        "{{x->0}}");
  }

  @Test
  public void testSolveUnderdetermined() {
    // fewer equations than variables: the variable of lowest degree is solved for and the other
    // stays a free parameter. x has degree 2, y degree 3 -> solve for x.
    check("Solve(x^2 - y^3 == 1, {x, y})", //
        "{{x->-Sqrt(1+y^3)},{x->Sqrt(1+y^3)}}");
    // here y has the lower degree (2 vs 5) -> solve for y
    check("Solve(x^5 - y^2 == 1, {x, y})", //
        "{{y->-I*Sqrt(1-x^5)},{y->I*Sqrt(1-x^5)}}");
    check("Solve(x + y == 1, {x, y})", //
        "{{y->1-x}}");
    // on equal degree the later variable is solved for, keeping x as the free parameter
    check("Solve(x*y == 1, {x, y})", //
        "{{y->1/x}}");
    // a variable the equation isn't polynomial in is left as a free parameter
    check("Solve(Sin(x) + y == 1, {x, y})", //
        "{{y->1-Sin(x)}}");
  }

  @Test
  public void testSolveCubicSymbolicParameter() {
    // the three cube roots of a symbolic parameter, in roots-of-unity form. Note Symja's
    // OutputForm prints Times(-1, (-1)^(1/3), a^(1/3)) as -(-1)^(1/3)*a^(1/3);
    check("Solve(y^3 == a, y)", //
        "{{y->a^(1/3)},{y->-(-1)^(1/3)*a^(1/3)},{y->(-1)^(2/3)*a^(1/3)}}");
  }

  @Test
  public void testSolveMonomialTimesBinomial() {
    // x^4 - x == x*(x^3 - 1): peel the common x monomial factor (root 0) and solve the reduced
    // x^3 - 1 binomial in roots-of-unity form instead of factoring the
    // reduced polynomial over the rationals into a Cartesian complex-root form.
    check("Solve(x^4 - x == 0, x)", //
        "{{x->0},{x->1},{x->-(-1)^(1/3)},{x->(-1)^(2/3)}}");
    check("Solve(x^4 + x == 0, x)", //
        "{{x->-1},{x->0},{x->(-1)^(1/3)},{x->-(-1)^(2/3)}}");
    // x^5 - x^2 == x^2*(x^3 - 1): degree 5, previously not handled by the quartic solver
    check("Solve(x^5 - x^2 == 0, x)", //
        "{{x->0},{x->0},{x->1},{x->-(-1)^(1/3)},{x->(-1)^(2/3)}}");
  }

  @Test
  public void testSolveSymmetricQuadraticSystem() {
    // {y == x^2, x == y^2}: substituting y == x^2 into x == y^2 gives x^4 - x == 0, whose four
    // roots (0, 1 and the two primitive cube roots of unity) each pair with y == x^2. Regression
    // for a bug where eliminating the first variable produced the multi-branch radical rule
    // x -> +/-Sqrt(y): it was substituted as a single rule, which both dropped the complex roots
    // and emitted a malformed nested rule x -> (x -> value). The fix skips a multi-branch
    // elimination and instead eliminates y (the single polynomial rule y -> x^2).
    check("Solve({3*x^2 - 3*y == 0, 3*y^2 - 3*x == 0}, {x, y})", //
        "{{x->0,y->0},{x->1,y->1},{x->-(-1)^(1/3),y->(-1)^(2/3)},{x->(-1)^(2/3),y->-(-1)^(\n"
            + "1/3)}}");
    // the plain form must give the same four solutions
    check("Solve({x^2 - y == 0, y^2 - x == 0}, {x, y})", //
        "{{x->0,y->0},{x->1,y->1},{x->-(-1)^(1/3),y->(-1)^(2/3)},{x->(-1)^(2/3),y->-(-1)^(\n"
            + "1/3)}}");
    // solving order must not change the solution set
    check("Solve({3*x^2 - 3*y == 0, 3*y^2 - 3*x == 0}, {y, x})", //
        "{{y->0,x->0},{y->1,x->1},{y->(-1)^(2/3),x->-(-1)^(1/3)},{y->-(-1)^(1/3),x->(-1)^(\n"
            + "2/3)}}");
  }

  @Test
  public void testSolveX7_15001() {
    check("Solve(x^7 + 15 == 0, x)", //
        "{{x->(-15)^(1/7)},{x->-15^(1/7)},{x->-(-1)^(2/7)*15^(1/7)},{x->(-1)^(3/7)*15^(1/\n"
            + "7)},{x->-(-1)^(4/7)*15^(1/7)},{x->(-1)^(5/7)*15^(1/7)},{x->-(-1)^(6/7)*15^(1/7)}}");
  }

  @Test
  public void testSolveX7_15002() {
    check("Solve(x^7 - 15 == 0, x)", //
        "{{x->-(-15)^(1/7)},{x->15^(1/7)},{x->(-1)^(2/7)*15^(1/7)},{x->-(-1)^(3/7)*15^(1/\n"
            + "7)},{x->(-1)^(4/7)*15^(1/7)},{x->-(-1)^(5/7)*15^(1/7)},{x->(-1)^(6/7)*15^(1/7)}}");
  }

  @Test
  public void testSolve001() {
    check("Solve((5*x^4-2)/(x+1)/(x^2-1)==0,x)", //
        "{{x->-(2/5)^(1/4)},{x->-I*(2/5)^(1/4)},{x->I*(2/5)^(1/4)},{x->(2/5)^(1/4)}}");
  }

  @Test
  public void testSolve002() {
    check("Solve((x^2 + 2)*(x^2 - 2) == 0, x, Reals)", //
        "{{x->-Sqrt(2)},{x->Sqrt(2)}}");
    check("Solve((x^2 + 2)*(x^2 - 2) == 0, x)", //
        "{{x->-Sqrt(2)},{x->-I*Sqrt(2)},{x->I*Sqrt(2)},{x->Sqrt(2)}}");
  }

  @Test
  public void testSolve003() {
    check("Solve( 2/x==3/4 ,x)", //
        "{{x->8/3}}");
  }

  @Test
  public void testSolveX3_89001() {
    check("Solve(x^3-89==0, x)", //
        "{{x->-(-89)^(1/3)},{x->89^(1/3)},{x->(-1)^(2/3)*89^(1/3)}}");
  }

  @Test
  public void testSolve7X4_2ab001() {
    check("Solve(7*x^4+2*a*b==0, x)", //
        "{{x->((-2)^(1/4)*a^(1/4)*b^(1/4))/7^(1/4)},{x->(-(-2)^(1/4)*a^(1/4)*b^(1/4))/7^(\n"
            + "1/4)},{x->(-I*(-2)^(1/4)*a^(1/4)*b^(1/4))/7^(1/4)},{x->(I*(-2)^(1/4)*a^(1/4)*b^(\n"
            + "1/4))/7^(1/4)}}");
    check("Solve(7*x^4+2*a*b==0, x)// N", //
        "{{x->(0.516973+I*0.516973)*a^(1/4)*b^(1/4)},{x->(-0.516973+I*(-0.516973))*a^(1/4)*b^(\n"
            + "1/4)},{x->(0.516973+I*(-0.516973))*a^(1/4)*b^(1/4)},{x->(-0.516973+I*0.516973)*a^(\n"
            + "1/4)*b^(1/4)}}");
  }

  @Test
  public void testSolve7X4_2ab002() {
    check("Solve(7*x^4-2*a*b==0, x)", //
        "{{x->(2/7)^(1/4)*a^(1/4)*b^(1/4)},{x->-(2/7)^(1/4)*a^(1/4)*b^(1/4)},{x->-I*(2/7)^(\n"
            + "1/4)*a^(1/4)*b^(1/4)},{x->I*(2/7)^(1/4)*a^(1/4)*b^(1/4)}}");
    check("Solve(7*x^4-2*a*b==0, x)// N", //
        "{{x->0.73111*a^(1/4)*b^(1/4)},{x->-0.73111*a^(1/4)*b^(1/4)},{x->(I*(-0.73111))*a^(\n1/4)*b^(1/4)},{x->(I*0.73111)*a^(1/4)*b^(1/4)}}");
  }

  @Test
  public void testSolve7X4_2ab003() {
    check("Solve(-7*x^4-2*a*b==0, x)", //
        "{{x->(-2/7)^(1/4)*a^(1/4)*b^(1/4)},{x->-(-2/7)^(1/4)*a^(1/4)*b^(1/4)},{x->(-1)^(\n"
            + "3/4)*(2/7)^(1/4)*a^(1/4)*b^(1/4)},{x->-(-1)^(3/4)*(2/7)^(1/4)*a^(1/4)*b^(1/4)}}");
    check("Solve(-7*x^4-2*a*b==0, x)// N", //
        "{{x->(0.516973+I*0.516973)*a^(1/4)*b^(1/4)},{x->(-0.516973+I*(-0.516973))*a^(1/4)*b^(\n1/4)},{x->(-0.516973+I*0.516973)*a^(1/4)*b^(1/4)},{x->(0.516973+I*(-0.516973))*a^(\n1/4)*b^(1/4)}}");
  }

  @Test
  public void testSolve7cX4_2ab004() {
    check("Solve(-7*c*x^4-2*a*b==0, x)", //
        "{{x->((-2/7)^(1/4)*a^(1/4)*b^(1/4))/c^(1/4)},{x->(-(-2/7)^(1/4)*a^(1/4)*b^(1/4))/c^(\n" //
            + "1/4)},{x->((-1)^(3/4)*(2/7)^(1/4)*a^(1/4)*b^(1/4))/c^(1/4)},{x->(-(-1)^(3/4)*(2/\n" //
            + "7)^(1/4)*a^(1/4)*b^(1/4))/c^(1/4)}}");
    check("Solve(-7*c*x^4-2*a*b==0, x)// N", //
        "{{x->((0.516973+I*0.516973)*a^(1/4)*b^(1/4))/c^(1/4)},{x->((-0.516973+I*(-0.516973))*a^(\n1/4)*b^(1/4))/c^(1/4)},{x->((-0.516973+I*0.516973)*a^(1/4)*b^(1/4))/c^(1/4)},{x->((0.516973+I*(-0.516973))*a^(\n1/4)*b^(1/4))/c^(1/4)}}");
  }

  @Test
  public void testSolveGalleryExample() {
    check("Solve({x^2-11==y, x+y==-9}, {x,y})", //
        "{{x->-2,y->-7},{x->1,y->-10}}");
  }

  @Test
  public void testInverseFunctionProductLog() {
    check("InverseFunction(#*a^#*d &)", //
        "ProductLog((#1*Log(a))/d)/Log(a)&");
    check("InverseFunction(#^2+2^# &)", //
        "InverseFunction(#1^2+2^#1&)");
  }

  @Test
  public void testSolveSlot() {
    check("Solve(f(x)^2+1==0,f(x))", //
        "{{f(x)->-I},{f(x)->I}}");
    check("Solve(#^2+1==0,#)", //
        "{{#1->-I},{#1->I}}");
    check("Solve(x^2+1==0,x)", //
        "{{x->-I},{x->I}}");

    check("Solve(#*2+1==0,#)", //
        "{{#1->-1/2}}");

    check("Solve(#*a^#*d==0,#)", //
        "{{#1->0}}");
  }

  @Test
  public void testSolveProductLog() {
    check("Solve(a*Sin(x)*E^(b*Sin(x))==z,x)", //
        "{{x->ArcSin(ProductLog((b*z)/a)/b)}}");
    check("Solve(Sin(x)*E^(Sin(x))==z,x)", //
        "{{x->ArcSin(ProductLog(z))}}");


    check("Solve(x^2==2^x,x)", //
        "{{x->2},{x->(-2*ProductLog(Log(2)/2))/Log(2)},{x->(-2*ProductLog(-1,-Log(2)/2))/Log(\n" //
            + "2)}}");
  }

  @Test
  public void testSolveIssue1533() {
    // the logarithms of both sides give a product: (x-1)*Log(x)==0
    check("Solve(x^x==x,x)", //
        "{{x->1}}");
    check("Solve(x^(1/x)==x,x)", //
        "{{x->1}}");
    check("Solve(x^x==1,x)", //
        "{{x->1}}");
  }

  @Test
  public void testSolveIssue1537() {
    // no number is pulled out, if it is not a common divisor at the precision of the coefficients
    check("Factor(0.25`30*x+0.324180413729543335629562466504`30*y)", //
        "0.25*x+0.324180413729543335629562466504*y");
    check("Factor(0.25`30*x+0.3`30*y)", //
        "0.05*(5*x+6*y)");
    // Factor pulls a number out of a sum with 30-digit coefficients again and again, which was an
    // endless recursion in Eliminate
    check("Solve(0.25`30*Sin(x)+0.324180413729543335629562466504`30*Cos(x)==0.3`30,x)", //
        "{{x->ConditionalExpression(1.405265084595260069682618664+6.28318530717958647692528676656*C(\n"
            + "1),C(1)∈Integers)},{x->ConditionalExpression(-0.09143253421283862783837425942+6.28318530717958647692528676656*C(\n"
            + "1),C(1)∈Integers)}}");
    check("Solve(0.25`30*ArcCot(x)+0.324180413729543335629562466504`30*Cos(x)==0.5`30,x)", //
        "{{x->0.66791850952863602051553811392}}");
    check("Solve(0.25*ArcCot(x)+0.324180413729543*Cos(x)==0.5,x)", //
        "{{x->0.667919}}");
    // a polynomial division with 30-digit coefficients did not end
    check(
        "Solve(Tan(10`30)==2`30*ArcCot(x)*(-1`30+4`30*Sin(x)^2)/(4`30*(1.4`30+Cos(2`30*x))+2`30),x)", //
        "{{x->1.1279496204979477652026405017}}");
    check("Solve(Tan(10.0)==2.0*ArcCot(x)*(-1.0+4.0*Sin(x)^2)/(4.0*(1.4+Cos(2.0*x))+2.0),x)", //
        "{{x->1.84071}}");
  }

  @Test
  public void testSolveIssue329() {
    check("Solve(a1+a2+5*x+4*Sqrt(a+b*x+25/16*x^2)+z1+z2==0, x)", //
        "{{x->(-16*a+a1^2+2*a1*a2+a2^2+2*a1*z1+2*a2*z1+z1^2+2*a1*z2+2*a2*z2+2*z1*z2+z2^2)/(\n"
            + "16*b-10*(a1+a2+z1+z2))}}");
    check("Solve(5*x+4*Sqrt(a+b*x+25/16*x^2)+z==0, x)", //
        "{{x->(-16*a+z^2)/(16*b-10*z)}}");
    check("Solve(4*x+2*Sqrt(a+b*x+4*x^2)+z==0, x)", //
        "{{x->(-4*a+z^2)/(4*b-8*z)}}");

    check("Solve(-42*Sqrt(a+b*x)+z==0, x)", //
        "{{x->(-1764*a+z^2)/(1764*b)}}");
    check("Solve(y*x-Sqrt(a+b*x)+z==0, x)", //
        "{{x->(b-2*y*z+Sqrt(b^2+4*a*y^2-4*b*y*z))/(2*y^2)},{x->(b-2*y*z-Sqrt(b^2+4*a*y^2-\n"
            + "4*b*y*z))/(2*y^2)}}");

    check("Solve(4*x+2*Sqrt(a+b*x+4*x^2)+z==0, x)", //
        "{{x->(-4*a+z^2)/(4*b-8*z)}}");
    check("Solve(y*x+Sqrt(a+b*x+y^2*x^2)+z==0, x)", //
        "{{x->(-a+z^2)/(b-2*y*z)}}");
    check("Solve(x+Sqrt(a+b*x+x^2)==y, x)", //
        "{{x->(-a+y^2)/(b+2*y)}}");
    check("Solve(x+Sqrt(a+b*x+c*x^2)==y, x)", //
        "{{x->(-b-2*y-Sqrt(4*a+b^2-4*a*c+4*b*y+4*c*y^2))/(2*(-1+c))},{x->(-b-2*y+Sqrt(4*a+b^\n"
            + "2-4*a*c+4*b*y+4*c*y^2))/(2*(-1+c))}}");
    // with x == (1+2*y+s)/2 the root Sqrt(x+a) is (1+s)/2, so x+Sqrt(x+a)-y is 1+s, never 0
    check("Solve(x+Sqrt(x+a) == y, x)", //
        "{{x->1/2*(1+2*y-Sqrt(1+4*a+4*y))}}");
    check("Solve(-2+Sqrt(-2*x+x^2+3) == 0, x)", //
        "{{x->1-Sqrt(2)},{x->1+Sqrt(2)}}");
  }

  @Test
  public void testSolveInequality() {
    // TODO github #210
    check("Solve({x==y,y>2},x)", //
        "{{x->ConditionalExpression(y,y>2)}}");
    check("Solve({x!=y,y>2},x)", //
        "Solve({x!=y,y>2},x)");
    check("Solve({x<y,y>2},x)", //
        "Solve({x<y,y>2},x)");
  }

  /**
   * <code>Solve(eqns, dom)</code> gives the domain in place of the variables, which are then found
   * in the equations as the one argument form finds them. An <code>Element(x, dom)</code> which
   * only repeats the domain says nothing more and is dropped rather than rejected as no equation.
   */
  @Test
  public void testSolveDomainOnly() {
    check("Solve(x^2==1, Reals)", //
        "{{x->-1},{x->1}}");
    check("Solve({x^2-4==0,x>0}, Reals)", //
        "{{x->2}}");
    check("Solve(x^2==-1, Reals)", //
        "{}");
    check("Solve(x^2==-1, Complexes)", //
        "{{x->-I},{x->I}}");
    check("Solve(x^2==4, Integers)", //
        "{{x->-2},{x->2}}");
    check("NSolve({x^2-4==0,x>0}, Reals)", //
        "{{x->2.0}}");
    check("NSolve({x^2+y==1,x+y^2==1,0<x<1,0<y<1}, Reals)", //
        "{{x->0.618034,y->0.618034}}");
    check("NSolve(x^5-x-1==0, Reals)", //
        "{{x->1.1673}}");
    // the same answer as the three argument form gives
    check("Solve({x+y==3, Element(x,Reals)}, Reals)", //
        "{{y->3-x}}");
    check("Solve(x^2==1 && Element(x,Reals), Reals)", //
        "{{x->-1},{x->1}}");
    check("Solve(a && b, Booleans)", //
        "{{a->True,b->True}}");
  }

  @Test
  public void testSolveQuadraticSquareDiscriminant() {
    // both roots are rational in the parameters
    check("Solve(p+(3*p+2*q)*r+6*q*r^2==0,r)", //
        "{{r->-1/3},{r->-p/(2*q)}}");
    check("Solve(x^2-(p+q)*x+p*q==0,x)", //
        "{{x->p},{x->q}}");
    check("Solve(x^2+2*p*x+p^2==0,x)", //
        "{{x->-p},{x->-p}}");
    check("Solve(4*x^2+12*p*x+9*p^2-q^2==0,x)", //
        "{{x->1/2*(-3*p-q)},{x->1/2*(-3*p+q)}}");
    // no square: the roots stay
    check("Solve(p*x^2+q*x+r==0,x)", //
        "{{x->(-q-Sqrt(q^2-4*p*r))/(2*p)},{x->(-q+Sqrt(q^2-4*p*r))/(2*p)}}");
  }

  @Test
  public void testSolveProductWithParameters() {
    // u*v==0 is not linear in u: the branch v==0 has solutions as well
    check("Solve({u^2==p^2*(1+r),2*u*v==0,v^2+2*u*w==2*p*q*r,2*v*w==0,w^2==q^2*(1+r)},{u,v,w,r})", //
        "{{u->0,v->-I*Sqrt(2)*Sqrt(p*q),w->0,r->-1},{u->0,v->I*Sqrt(2)*Sqrt(p*q),w->0,r->-\n"
            + "1},{u->p/Sqrt(2),v->0,w->-q/Sqrt(2),r->-1/2},{u->-p/Sqrt(2),v->0,w->q/Sqrt(2),r->-\n"
            + "1/2}}");
    check("Solve({x*y==0,x+y==p},{x,y})", //
        "{{x->0,y->p},{x->p,y->0}}");
    check("Solve({x*y*z==0,x+y==p,y+z==q},{x,y,z})", //
        "{{x->0,y->p,z->-p+q},{x->p,y->0,z->q},{x->p-q,y->q,z->0}}");
    check("Solve({(x-p)*(y-q)==0,x+y==r},{x,y})", //
        "{{x->p,y->-p+r},{x->-q+r,y->q}}");
  }

  @Test
  public void testSolveCyclotomicFactors() {
    check("Solve(z^2-z+1==0,z)", //
        "{{z->(-1)^(1/3)},{z->-(-1)^(2/3)}}");
    check("Solve(z^6+z^3+1==0,z)", //
        "{{z->-(-1)^(1/9)},{z->(-1)^(2/9)},{z->(-1)^(4/9)},{z->-(-1)^(5/9)},{z->-(-1)^(7/\n"
            + "9)},{z->(-1)^(8/9)}}");
    // the other factors as before, a double root twice
    check("Solve((z^2+z+1)*(z-2)^2==0,z)", //
        "{{z->2},{z->2},{z->-(-1)^(1/3)},{z->(-1)^(2/3)}}");
    // Roots keeps the radicals
    check("Roots(z^2-z+1==0,z)", //
        "z==1/2*(1-I*Sqrt(3))||z==1/2*(1+I*Sqrt(3))");
  }

  @Test
  public void testSolveLinearNegativeDenominator() {
    check("Solve(-u-c*u==d,u)", //
        "{{u->-d/(1+c)}}");
    check("Solve({p+q==r,p-c*q==0},{p,q})", //
        "{{p->(c*r)/(1+c),q->r/(1+c)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolve() {
    check("Solve(3*(x+a)*(x-b)==0,x)", //
        "{{x->-a},{x->b}}");

    // github #261 - JUnit test for Apfloat switching to complex Power calculation
    checkNumeric("Solve(0.00004244131815783 == x^5 , x)", //
        "{{x->-0.10802279680819395+I*(-0.07848315587523466)},"//
            + "{x->-0.10802279680819395+I*0.07848315587523466},"//
            + "{x->0.041261036820906434+I*(-0.12698841375048567)},"//
            + "{x->0.041261036820906434+I*0.12698841375048567},{x->0.133523519974575}}");
    // check("Solve(0.00004244131815783 == x^5 , x)", //
    // "{{x->-0.10802279680851234+I*0.07848315587546605},{x->-0.10802279680851212+I*(-0.07848315587546605)},"//
    // + "{x->0.04126103682102799+I*(-0.1269884137508598)}," //
    // + "{x->0.04126103682102799+I*0.1269884137508598},{x->0.1335235199749684}}");

    // github #247
    check("Solve((k+3)/(4)==(k)/2,{k})", //
        "{{k->3}}");
    check("Solve(k+3/(4)==(k)/2,{k})", //
        "{{k->-3/2}}");

    check("Solve({{x,y}=={3,4}},{x,y})", //
        "{{x->3,y->4}}");

    // https://en.wikipedia.org/wiki/Lambert_W_function#Solving_equations
    check("Solve(3^x==2*x+2, x)", //
        "{{x->-(Log(3)+ProductLog(-Log(3)/6))/Log(3)},{x->-(Log(3)+ProductLog(-1,-Log(3)/\n" //
            + "6))/Log(3)}}");
    check("Solve(3^x==2*x, x)", //
        "{{x->-ProductLog(-Log(3)/2)/Log(3)}}");

    // github #1544: the branch ProductLog(-1,z) for -1/E < z < 0
    check("Solve(2^x==x^4,x)", //
        "{{x->(-4*ProductLog(-Log(2)/4))/Log(2)},{x->(-4*ProductLog(Log(2)/4))/Log(2)},{x->(-\n" //
            + "4*ProductLog(-1,-Log(2)/4))/Log(2)}}");
    check("N(Solve(2^x==x^4,x,Reals))", //
        "{{x->1.23963},{x->-0.861345},{x->16.0}}");
    check("Solve(2^x==x^2,x,Reals)", //
        "{{x->2},{x->(-2*ProductLog(Log(2)/2))/Log(2)},{x->(-2*ProductLog(-1,-Log(2)/2))/Log(\n" //
            + "2)}}");
    check("Solve(2^x==x^3,x,Reals)", //
        "{{x->(-3*ProductLog(-Log(2)/3))/Log(2)},{x->(-3*ProductLog(-1,-Log(2)/3))/Log(2)}}");
    check("N(Solve(2^x==x^3,x))", //
        "{{x->1.37347},{x->9.93954}}");
    check("Solve(2^x==4*x,x,Reals)", //
        "{{x->-ProductLog(-Log(2)/4)/Log(2)},{x->-ProductLog(-1,-Log(2)/4)/Log(2)}}");
    check("N(ProductLog(-1,-Log(2)/4))", //
        "-2.77259");
    check("N(ProductLog(-1,1/2))", //
        "-2.25916+I*(-4.22096)");
    check("N(ProductLog(-1,-Log(2)/4),30)", //
        "-2.77258872223978123766892848583");
    check("N(ProductLog(-1/2),30)", //
        "-0.794023632344689367963015321901+I*0.770111750510379109681313077405");
    // odd exponent: the real root of a negative ratio
    check("Solve(x^3+2^x==0,x)", //
        "{{x->(-3*ProductLog(-1/3*(-1)^(1/3)*Log(2)))/Log(2)},{x->(-3*ProductLog(Log(2)/3))/Log(\n" //
            + "2)}}");
    check("Solve(x^3+2^x==0,x,Reals)", //
        "{{x->(-3*ProductLog(Log(2)/3))/Log(2)}}");
    check("N(Solve(x^3+2^x==0,x,Reals))", //
        "{{x->-0.826218}}");
    // the principal branch below -1/E is not real
    check("Solve(x^2==E^x,x,Reals)", //
        "{{x->-2*ProductLog(1/2)}}");
    check("Solve(3*x^4==5*E^x,x,Reals)", //
        "{{x->-4*ProductLog(-(5/3)^(1/4)/4)},{x->-4*ProductLog((5/3)^(1/4)/4)},{x->-4*ProductLog(-\n" //
            + "1,-(5/3)^(1/4)/4)}}");
    // symbolic coefficients: the principal branch, and the real branches under their conditions
    check("Solve(c*x^2==2^x,x)", //
        "{{x->(-2*ProductLog(-1/2*Sqrt(1/c)*Log(2)))/Log(2)},{x->(-2*ProductLog(1/2*Sqrt(1/c)*Log(\n" //
            + "2)))/Log(2)}}");
    check("Solve(c*x^2==2^x,x,Reals)", //
        "{{x->ConditionalExpression((-2*ProductLog(-Log(2)/(2*Sqrt(c))))/Log(2),c>=1/4*E^\n" //
            + "2*Log(2)^2)},{x->ConditionalExpression((-2*ProductLog(Log(2)/(2*Sqrt(c))))/Log(2),c>\n" //
            + "0)},{x->ConditionalExpression((-2*ProductLog(-1,-Log(2)/(2*Sqrt(c))))/Log(2),c>=\n" //
            + "1/4*E^2*Log(2)^2)}}");
    check("Solve(a*x^n+b*m^x==0,x)", //
        "{{x->(-n*ProductLog((-(-b/a)^(1/n)*Log(m))/n))/Log(m)}}");
    check("Solve(c*x^3==2^x,x)", //
        "{{x->(-3*ProductLog(-1/3*(1/c)^(1/3)*Log(2)))/Log(2)}}");
    check("Solve(3^x==-4*x, x)", //
        "{{x->-ProductLog(Log(3)/4)/Log(3)}}");
    check("Solve(x^y==a*y, y)", //
        "{{y->-ProductLog(-Log(x)/a)/Log(x)}}");
    check("Solve(x^y==y, y)", //
        "{{y->-ProductLog(-Log(x))/Log(x)}}");
    check("Solve(x^y==-y, y)", //
        "{{y->-ProductLog(Log(x))/Log(x)}}");

    check("Solve(2*Log(2)* x^2 - Log(4)*x^2 + x - 1 == 0, x)", //
        "{{x->1}}");
    // message - Solve: Maximum AST dimension 9223372036854775807 exceeded
    // with t = x^(1/210) a factor of degree 74 has the positive root t = 0.979047..., which gives
    // a third real solution x = t^210 = 0.0117...: {{x->0},{x->1}} would lose it
    check("Solve(x^(1/7)-x^(1/5)==x^(1/3)-x^(1/2),x)", //
        "Solve(x^(1/7)-x^(1/5)==x^(1/3)-Sqrt(x),x)");
    check("x^(1/7)-x^(1/5)-x^(1/3)+x^(1/2) /. x -> 0.979047^210 // Abs // # < 10^(-5) &", //
        "True");
    check("Solve(Log(2,x)+4*Log(x,2)-5==0,x)", //
        "{{x->2},{x->16}}");
    // TODO
    // check(
    // "Solve(GammaRegularized(a, b) == x, b)", //
    // "{{b->InverseGammaRegularized(a,x)}}");

    check("Solve({x+y+z==6, x+y-z==0, y+z==5}, {x,y,z})", //
        "{{x->1,y->2,z->3}}");
    // github #201 begin
    check(
        "Solve({m1*u1^2 + m2*u2^2 == m1*v1^2 + m2*v2^2, m1*u1 + m2*u2 == m1*v1 + m2*v2}, {v1, v2})", //
        "{{v1->u1,v2->u2},{v1->(m1*u1-m2*u1+2*m2*u2)/(m1+m2),v2->(2*m1*u1-m1*u2+m2*u2)/(m1+m2)}}");
    check("Solve({m1*u1 + m2*u2 == m1*v1 + m2*v2, u2 - u1 == v2 - v1}, {v1, v2})", //
        "{{v1->u1,v2->u2}}");
    check("Solve({m1*u1 + m2*u2 == m1*v1 + m2*v2, u2 - u1 == -(v2 - v1)}, {v1, v2})", //
        "{{v1->(m1*u1-m2*u1+2*m2*u2)/(m1+m2),v2->(2*m1*u1-m1*u2+m2*u2)/(m1+m2)}}");
    // github #201 end

    // github #200 begin
    check("Solve({x^2+y^2==5, x+y^2==-7, y>0}, {x,y})", //
        "{}");
    check("Solve({x^2+y^2==5, x+y^2==-7, x>0}, {x,y})", //
        "{{x->4,y->-I*Sqrt(11)},{x->4,y->I*Sqrt(11)}}");
    check("Solve({x^2+5x+3==0, x<0}, x)", //
        "{{x->1/2*(-5-Sqrt(13))},{x->1/2*(-5+Sqrt(13))}}");
    check("Solve({x^2+5x+3==0, x>0}, x)", //
        "{}");
    check("Solve({x^2 == 4, x > 0}, x)", //
        "{{x->2}}");
    // github #200 end

    check("Solve(2*x^(x-3)==3^(x-2),x)", //
        "Solve(2/x^(3-x)==3^(-2+x),x)");

    // https://github.com/tranleduy2000/ncalc/issues/79
    // 0x + 50y + 2z = 20
    // -6x - 12y + 20z = 8
    // 6x + 62y - 18z = 12
    check("Solve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==12},{x,y,z})", //
        "{{y->1/256*(96-3*x),z->1/256*(160+75*x)}}");
    check("Solve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==12},{x,y,z}) // N", //
        "{{y->0.00390625*(96.0-3.0*x),z->0.00390625*(160.0+75.0*x)}}");

    // 0x + 50y + 2z = 20
    // -6x - 12y + 20z = 8
    // 6x + 62y - 18z = 13
    check("Solve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==13},{x,y,z})", //
        "{}");
    check("Solve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==13},{x,y,z}) // N", //
        "{}");

    check("-(-I*Pi-f(a))/b", //
        "(I*Pi+f(a))/b");
    check("Solve(3*x^x==7,x)", //
        "{{x->Log(7/3)/ProductLog(Log(7/3))}}");
    check("Solve(3*x^x==-7,x)", //
        "{{x->(I*Pi+Log(7/3))/ProductLog(I*Pi+Log(7/3))}}");
    check("Solve(x^x==7,x)", //
        "{{x->Log(7)/ProductLog(Log(7))}}");
    check("Solve(x^x==-7,x)", //
        "{{x->(I*Pi+Log(7))/ProductLog(I*Pi+Log(7))}}");
    check(
        "ReplaceAll(x^3-89, {{x->-(-89)^(1/3)},{x->(-89)^(1/3)*(-1)^(1/3)},{x->-(-89)^(1/3)*(-1)^(2/3)}})", //
        "{0,0,0}");

    check("Solve((5.0*x)/y==(0.8*y)/x,x)", //
        "{{x->-0.4*y},{x->0.4*y}}");
    check("Solve(x==0,x)", //
        "{{x->0}}");
    check("Solve(5*y^x==8,x)", //
        "{{x->Log(8/5)/Log(y)}}");
    check("Solve(x^y+8==a*b,x)", //
        "{{x->(-8+a*b)^(1/y)}}");
    check("Solve(x^2==0,x)", //
        "{{x->0},{x->0}}");
    check("Solve(x^3==0,x)", //
        "{{x->0},{x->0},{x->0}}");
    check("Solve(x+1==0,x)", //
        "{{x->-1}}");
    check("Solve(x^2+1==0,x)", //
        "{{x->-I},{x->I}}");
    check("Solve(2*x^2+1==0,x)", //
        "{{x->-I/Sqrt(2)},{x->I/Sqrt(2)}}");
    check("Solve(3*(x+5)*(x-4)==0,x)", //
        "{{x->-5},{x->4}}");
    check("Solve(3*(x+a)*(x-b)==0,x)", //
        "{{x->-a},{x->b}}");
    check("Solve(a*x^2+b==0,x)", //
        "{{x->(-I*Sqrt(b))/Sqrt(a)},{x->(I*Sqrt(b))/Sqrt(a)}}");
    check("Solve(x^2+2*x+1==0,x)", //
        "{{x->-1},{x->-1}}");
    // TODO simplify result
    check("Solve(-5*Sqrt(14)*x-14*x^2*Sqrt(83)-10==0,x)", //
        "{{x->(-5*Sqrt(14)-I*Sqrt(-350+560*Sqrt(83)))/(28*Sqrt(83))},{x->(-5*Sqrt(14)+I*Sqrt(-\n"
            + "350+560*Sqrt(83)))/(28*Sqrt(83))}}");

    check("Solve(8*x^3-26x^2+3x+9==0,x)", //
        "{{x->-1/2},{x->3/4},{x->3}}");

    check("Solve((a*x^2+1)==0,x)", //
        "{{x->-I/Sqrt(a)},{x->I/Sqrt(a)}}");
    check("Solve(Sqrt(x)-2*x+x^2==0,x)", //
        "{{x->0},{x->1}}");
    check("Solve((2*x+x^2)^2-x==0,x)", //
        "{{x->0},{x->-4/3+(43/2+3/2*Sqrt(177))^(1/3)/3+4/3*(2/(43+3*Sqrt(177)))^(1/3)},{x->-\n"
            + "4/3+2/3*(-1+I*Sqrt(3))*(2/(43+3*Sqrt(177)))^(1/3)+1/6*(-1-I*Sqrt(3))*(1/2*(43+3*Sqrt(\n"
            + "177)))^(1/3)},{x->-4/3+2/3*(-1-I*Sqrt(3))*(2/(43+3*Sqrt(177)))^(1/3)+1/6*(-1+I*Sqrt(\n"
            + "3))*(1/2*(43+3*Sqrt(177)))^(1/3)}}");

    check("Solve({x^2-11==y, x+y==-9}, {x,y})", //
        "{{x->-2,y->-7},{x->1,y->-10}}");

    check("Solve(30*x/0.0002==30,{x})", //
        "{{x->0.0002}}");
    // TODO
    // check("Solve(30*x/0.000000002==30,x)", //
    // "{{x->2.*10^-9}}");

    // check("Factor(E^(3*x)-4*E^x+3*E^(-x))", //
    // "((-1+E^x)*(1+E^x)*(-3+E^(2*x)))/E^x");
    check("Solve((-3+E^(2*x))==0,x)", //
        "{{x->ConditionalExpression(I*Pi*C(1)+Log(3)/2,C(1)∈Integers)}}");
    check("Solve(E^(3*x)-4*E^x+3*E^(-x)==0,x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n"
            + "I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n"
            + "I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)}}");

    check("Solve(1+E^x==0,x)", //
        "{{x->ConditionalExpression(I*Pi+I*2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(a+E^(b*x)==0,x)", //
        "{{x->ConditionalExpression((I*2*Pi*C(1)+Log(-a))/b,C(1)∈Integers)}}");

    check("Solve(E^x==b,x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(1)+Log(b),C(1)∈Integers)}}");
    check("Solve(a^x==42,x)", //
        "{{x->Log(42)/Log(a)}}");
    // check("Solve(2+(-I*(E^(-I*x)-E^(I*x)))/(E^(-I*x)+E^(I*x))+(I*3*(E^(-I*3*x)-E^(I*3*x)))/(E^(-I*3*x)+E^(I*3*x))==0,x)",
    // //
    // "((2-I*2)*(I+(-1/2-I*1/2)*E^(I*2*x)+E^(I*4*x)))/((-1-I*E^(I*x)+E^(I*2*x))*(-1+I*E^(I*x)+E^(\n"
    // + "I*2*x)))");

    check("Solve(Log(2,x)+4*Log(x,2)-5==0,x)", //
        "{{x->2},{x->16}}");
    check("Solve(x^(1/Log(2))-1==0,x)", //
        "{{x->1}}");
    check("Solve(Log((x-1)*(x+1))==0,x)", //
        "{{x->-Sqrt(2)},{x->Sqrt(2)}}");
    check("{Re @ #, Im @ #} & /@ Last @@@ Solve(x^3 + 3 == 0, x)", //
        "{{3^(1/3)/2,3^(5/6)/2},{-3^(1/3),0},{3^(1/3)/2,-3^(5/6)/2}}");

    // github #117
    check("Solve({x+y^2==9.1, y==2*x+2}, {x,y})", //
        "{{x->-2.71893,y->-3.43787},{x->0.468934,y->2.93787}}");

    check("Solve(-28 - 4*Sqrt(-1 + x) + 4*x==0,x)", //
        "{{x->10}}");

    check("Solve(Sqrt(x+6)-Sqrt(x-1)==1,x)", //
        "{{x->10}}");

    check("Solve(Sin((x+1)*(x-1))==2,x)", //
        "{{x->ConditionalExpression(-Sqrt(1-Pi-ArcSin(2)-2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Sqrt(\n"
            + "1-Pi-ArcSin(2)-2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(1+ArcSin(\n" //
            + "2)-2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Sqrt(1+ArcSin(2)-2*Pi*C(\n" //
            + "1)),C(1)∈Integers)}}"); //
    check("Solve(Log((x+1)*(x-1))==2,x)", //
        "{{x->-Sqrt(1+E^2)},{x->Sqrt(1+E^2)}}");
    check("Solve(Log(x^2-1)==3,x)", //
        "{{x->-Sqrt(1+E^3)},{x->Sqrt(1+E^3)}}");

    check("Solve(a^x==b,x)", //
        "{{x->Log(b)/Log(a)}}");

    // the elimination is algebraic and doesn't decide whether the equation has a solution
    checkNumeric("Eliminate(Abs(x-1)==(-1),x)", //
        "True");
    checkNumeric("Solve(Abs(x-1)==(-1),x)", //
        "{}");
    checkNumeric("Solve(Abs(x-1)==1,x)", //
        "{{x->0},{x->2}}");

    // TODO
    // checkNumeric("Solve(30*x/0.000002==30,x)", //
    // "{{x->2.0E-6}}");
    check("Solve((a*x + b)/(c*x + d)==y,x)", //
        "{{x->(-b+d*y)/(a-c*y)}}");

    check("E^((Log(a)+Log(b))/m)", //
        "E^((Log(a)+Log(b))/m)");
    check("Solve(a0*x^p+a1*x^q==0,x)", //
        "{{x->E^((-I*Pi+Log(a0)-Log(a1))/(-p+q))}}");

    check("Solve(a*x^2+b*x==0, x)", //
        "{{x->0},{x->-b/a}}");

    // x == 0 is below the bound, the periodic families keep it as their condition
    check("Solve({Cos(x)*x==0, x > 10}, x)", //
        "{{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers&&C(1)>=2)},{x->ConditionalExpression(Pi/\n" + //
        "2+2*Pi*C(1),C(1)∈Integers&&C(1)>=2)}}");
    // infinitely many solutions: 10.9956, 14.1372, ...
    check("NSolve({Cos(x)*x==0, x > 10}, x)", //
        "NSolve({x*Cos(x)==0,x>10},x)");

    check("Solve({Cos(x)*x==0, x==0}, x)", //
        "{{x->0}}");
    check("Solve({Cos(x)*x==0, x < 10}, x)", //
        "{{x->0},{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers&&C(1)<=1)},{x->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(1),C(1)∈Integers&&C(1)<=1)}}");

    // check("Solve((x^4 - 1)*(x^4 - 4) == 0, x, )", "");
    check("Solve(x == x, x)", //
        "{{}}");
    // check("Solve(x == 1 && x == 2, x)", //
    // "{}");

    check("Solve((5.0*x)/y==(0.8*y)/x,x)", //
        "{{x->-0.4*y},{x->0.4*y}}");

    // gh issue #2
    check("Solve(x^2+y^2==5,x)", //
        "{{x->-Sqrt(5-y^2)},{x->Sqrt(5-y^2)}}");

    // check("x=20.796855124168776", "20.79686");
    // check("Clear(x);Solve(x==(-1.0000000000000002)*Sqrt(y^2.0),y)",
    // "{{y->1.0*Sqrt(x^2.0)}}");

    // Issue #175
    check("Solve(Sqrt(-16.0+a^2.0)/(20.0-2.0*92)==0.5,a)", //
        "{}");

    // Issue #166
    check("Solve(2*x/y==x/z,x)", //
        "{{x->0}}");
    // Issue #165
    check("Solve((3.0*y)/x==(1.5*y)/z,x)", //
        "{{x->2.0*z}}");
    // Issue #162
    check("Solve((5.0*x)/y==(0.8*y)/x,x)", //
        "{{x->-0.4*y},{x->0.4*y}}");
    // Issue #161
    checkNumeric("Solve((0.6000000000000001*2.5)/y==z/x,x)", //
        "{{x->0.6666666666666665*y*z}}");
    // Issue #160
    checkNumeric("Solve((2.10937501*y)/(0.6923076944378698*z)==(0.6923076944378698*z)/x,x)", //
        "{{x->(0.22721893523232692*z^2.0)/y}}");
    // Issue #159
    check("Solve(x==2*Sqrt(y)*Sqrt(z),y)", //
        "{{y->x^2/(4*z)}}");
    check("Solve(x==2.0*Sqrt(y)*Sqrt(z),y)", //
        "{{y->(0.25*x^2)/z}}");

    // Issue #155
    check("Solve(x==2*Sqrt(y)*Sqrt(z),y)", //
        "{{y->x^2/(4*z)}}");

    // Issue #151
    check("Solve(60+abc==120.0,abc)", //
        "{{abc->60.0}}");

    // Issue #152
    check("Solve(Sqrt(x)==16.1,x)", //
        "{{x->259.21}}");

    // TODO check type of result in Solve()
    // check("Solve(x^3 == 1, x, Reals)", "{{x->1}}");

    check("Solve(x+5.0==a,x)", //
        "{{x->-5.0+a}}");

    checkNumeric("Solve(-8828.206-582.222*b+55.999*b^2.0+4.8*b^3.0==0, b)", //
        "{{b->-11.735882719537255+I*(-4.250200714726689)},{b->-11.735882719537255+I*4.250200714726689},{b->11.805307105741175}}");
    // check("Solve(Abs((-3+x^2)/x) ==2,{x})",
    // "{{x->-3},{x->-1},{x->1},{x->3}}");
    check("Solve(x^3==-2,x)", //
        "{{x->(-2)^(1/3)},{x->-2^(1/3)},{x->-(-1)^(2/3)*2^(1/3)}}");

    // timeouts in the integer constraint solver
    // check("Solve({x^2 + x y + y^2 == 109}, {x, y}, )", "");
    // check("Solve({x^12345 - 2 x^777 + 1 == 0}, {x}, )", "");
    // check("Solve({2 x + 3 y - 5 z == 1 , 3 x - 4 y + 7 z == 3}, {x,
    // y, z}, )", "");

    check("Solve((k*Q*q)/r^2+1/r^4==E,r)", //
        "{{r->Sqrt(k*q*Q-Sqrt(4*E+k^2*q^2*Q^2))/Sqrt(2*E)},{r->-Sqrt(k*q*Q-Sqrt(4*E+k^2*q^\n"
            + "2*Q^2))/Sqrt(2*E)},{r->Sqrt(k*q*Q+Sqrt(4*E+k^2*q^2*Q^2))/Sqrt(2*E)},{r->-Sqrt(k*q*Q+Sqrt(\n"
            + "4*E+k^2*q^2*Q^2))/Sqrt(2*E)}}");
    // issue #120
    check("Solve(Sin(x)*x==0, x, GenerateConditions->False)", //
        "{{x->0}}");
    check("Solve(Cos(x)*x==0, x, GenerateConditions->False)", //
        "{{x->0},{x->Pi/2}}");
    // issue #121
    check("Solve(Sqrt(x)==-1, x)", //
        "{}");
    check("Solve(x^2+1==0, x)", //
        "{{x->-I},{x->I}}");
    check("Solve((k*Q*q)/r^2==E,r)", //
        "{{r->-Sqrt(k*q*Q)/Sqrt(E)},{r->Sqrt(k*q*Q)/Sqrt(E)}}");
    check("Solve((k*Q*q)/r^2+1/r^4==0,r)", //
        "{{r->-I/Sqrt(k*q*Q)},{r->I/Sqrt(k*q*Q)}}");
    check("Solve(Abs(x-1) ==1,{x})", //
        "{{x->0},{x->2}}");
    check("Solve(Abs(x^2-1) ==0,{x})", //
        "{{x->-1},{x->1}}");
    check("Solve(Xor(a, b, c, d) && (a || b) && ! (c || d), {a, b, c, d}, Booleans)", //
        "{{a->True,b->False,c->False,d->False},{a->False,b->True,c->False,d->False}}");
    check("Solve((p || q) && ! (p && q), {p, q}, Booleans)", //
        "{{p->True,q->False},{p->False,q->True}}");
    check("Solve({x^2-11==y, x+y==-9}, {x,y})", //
        "{{x->-2,y->-7},{x->1,y->-10}}");

    // issue 42
    // check("$sol=Solve(x^3 + 2x^2 - 5x -3 ==0,x);N($sol)",
    // "{{x->-3.2534180395878516},{x->-0.5199693720627901},{x->1.773387411650642}}");

    // check("Solve(x^3 + 2x^2 - 5x -3 ==0, x)",
    // "{{x->(-1/3)*((1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(1/2)^(1/3)*(-I*9*331^(1/2)+25)^(\n"
    // +
    // "1/3)+2)},{x->(-1/3)*((-I*1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(I*\n"
    // +
    // "1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(-I*9*331^(1/2)+25)^(1/3)+2)},{x->(-1/3)*((I*1/2*3^(\n"
    // +
    // "1/2)-1/2)*(1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(-I*1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(-I*\n"
    // + "9*331^(1/2)+25)^(1/3)+2)}}");
    check("Solve(2*Sin(x)==1/2,x)", //
        "{{x->ConditionalExpression(Pi-ArcSin(1/4)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcSin(\n" //
            + "1/4)+2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(3+2*Cos(x)==1/2,x)", //
        "{{x->ConditionalExpression(-ArcCos(-5/4)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcCos(-\n" //
            + "5/4)+2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(x)==0,x)", //
        "{{x->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi+\n"
            + "2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(x)==0.0,x)", //
        "{{x->ConditionalExpression(6.28319*C(1),C(1)∈Integers)},{x->ConditionalExpression(3.14159+6.28319*C(\n" //
            + "1),C(1)∈Integers)}}");
    check("Solve(Sin(x)==1/2,x)", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    checkNumeric("Solve(sin(x)==0.5,x)", //
        "{{x->ConditionalExpression(0.5235987755982989+6.283185307179586*C(1),C(1)∈Integers)},{x->ConditionalExpression(2.617993877991494+6.283185307179586*C(\n"
            + "1),C(1)∈Integers)}}");
    check("Solve(x^2-2500.00==0,x)", //
        "{{x->-50.0},{x->50.0}}");
    check("Solve(x^2+a*x+1 == 0, x)", //
        "{{x->1/2*(-a-Sqrt(-4+a^2))},{x->1/2*(-a+Sqrt(-4+a^2))}}");
    check("Solve((-3)*x^3 +10*x^2-11*x == (-4), {x})", //
        "{{x->1},{x->1},{x->4/3}}");

    checkNumeric("Solve(x^2+50*x-2500.00==0,x)", //
        "{{x->-80.90169943749474},{x->30.90169943749474}}");

    check("Solve(a*x + y == 7 && b*x - y == 1, {x, y})", //
        "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");
    check("Solve({a*x + y == 7, b*x - y == 1}, {x, y})", //
        "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");

    check("Solve(-Infinity==(2*a2)/a3+(-2*a5)/a3,a3)", //
        "Solve(-Infinity==(2*a2)/a3+(-2*a5)/a3,a3)");

    // Issue #168
    checkNumeric("y=297.0004444386505", //
        "297.0004444386505");
    checkNumeric("z=22.13904248493947", // 7
        "22.13904248493947");
    checkNumeric("Solve(x/y==z/x,x)", //
        "{{x->-81.08825721072805},{x->81.08825721072805}}");
  }


  @Test
  @Tag(TestTags.SLOW)
  public void testNSolve() {
    check("NSolve(2*x^(x-3)==3^(x-2),x)", //
        "{{x->2.0},{x->4.20273}}");

    // the rules follow the order of the variables
    check("Chop(NSolve({0==(x-3)^2+(y-3)^2-4,0==-x^2+10*x-26+y},{y,x}))", //
        "{{y->1.48389,x->4.30438},{y->1.75806+I*(-2.7734),x->6.34781+I*(-1.02885)},{y->1.75806+I*2.7734,x->6.34781+I*1.02885},{y->5.0,x->3.0}}");

    // github #261 - JUnit test for Apfloat switching to complex Power calculation
    checkNumeric("NSolve(0.00004244131815783 == x^5 , x)", //
        "{{x->-0.10802279680819395+I*(-0.07848315587523466)}," //
            + "{x->-0.10802279680819395+I*0.07848315587523466}," //
            + "{x->0.041261036820906434+I*(-0.12698841375048567)}," //
            + "{x->0.041261036820906434+I*0.12698841375048567},{x->0.133523519974575}}");
    // check("NSolve(0.00004244131815783 == x^5 , x)", //
    // "{{x->-0.10802279680851234+I*0.07848315587546605},{x->-0.10802279680851212+I*(-0.07848315587546605)},{x->0.04126103682102799+I*(-0.1269884137508598)},"
    // //
    // + "{x->0.04126103682102799+I*0.1269884137508598},{x->0.1335235199749684}}");


    // github #247
    check("NSolve((k+3)/(4)==(k)/2,{k})", //
        "{{k->3.0}}");
    check("NSolve(k+3/(4)==(k)/2,{k})", //
        "{{k->-1.5}}");

    check("NSolve({{x,y}=={3,4}},{x,y})", //
        "{{x->3.0,y->4.0}}");

    // https://en.wikipedia.org/wiki/Lambert_W_function#Solving_equations
    check("NSolve(3^x==2*x+2, x)", //
        "{{x->-0.79011},{x->1.44456}}");
    check("NSolve(3^x==2*x, x)", //
        "{{x->0.664769+I*(-0.797037)}}");
    check("NSolve(3^x==-4*x, x)", //
        "{{x->-0.200562}}");
    check("NSolve(x^y==a*y, y)", //
        "{{y->-ProductLog(-Log(x)/a)/Log(x)}}");
    check("NSolve(x^y==y, y)", //
        "{{y->-ProductLog(-Log(x))/Log(x)}}");
    check("NSolve(x^y==-y, y)", //
        "{{y->-ProductLog(Log(x))/Log(x)}}");

    check("NSolve(2*Log(2)* x^2 - Log(4)*x^2 + x - 1 == 0, x)", //
        "{{x->1.0}}");
    // x == 0.0117155 is a root too: both sides are 0.1189
    check("NSolve(x^(1/7)-x^(1/5)==x^(1/3)-x^(1/2),x)", //
        "{{x->0.0117155},{x->1.0}}");
    check("NSolve(Log(2,x)+4*Log(x,2)-5==0,x)", //
        "{{x->2.0},{x->16.0}}");

    check("NSolve({x+y+z==6, x+y-z==0, y+z==5}, {x,y,z})", //
        "{{x->1.0,y->2.0,z->3.0}}");
    // github #201 begin
    check(
        "NSolve({m1*u1^2 + m2*u2^2 == m1*v1^2 + m2*v2^2, m1*u1 + m2*u2 == m1*v1 + m2*v2}, {v1, v2})", //
        // v1 is now a single reduced fraction; the previous nested form
        // (m1*u1+m2*u2+(m2*(-2.0*m1*u1+m1*u2-m2*u2))/(m1+m2))/m1 is the same value
        "{{v1->u1,v2->u2},{v1->(m1*u1-m2*u1+2.0*m2*u2)/(m1+m2),v2->(2.0*m1*u1-m1*u2+m2*u2)/(m1+m2)}}");
    check("NSolve({m1*u1 + m2*u2 == m1*v1 + m2*v2, u2 - u1 == v2 - v1}, {v1, v2})", //
        "{{v1->u1,v2->u2}}");
    check("NSolve({m1*u1 + m2*u2 == m1*v1 + m2*v2, u2 - u1 == -(v2 - v1)}, {v1, v2})", //
        "{{v1->(m1*u1-m2*u1+2.0*m2*u2)/(m1+m2),v2->(2.0*m1*u1-m1*u2+m2*u2)/(m1+m2)}}");
    // github #201 end

    // github #200 begin
    check("NSolve({x^2+y^2==5, x+y^2==-7, y>0}, {x,y})", //
        "{}");
    check("NSolve({x^2+y^2==5, x+y^2==-7, x>0}, {x,y})", //
        "{{x->4.0,y->I*(-3.31662)},{x->4.0,y->I*3.31662}}");
    check("NSolve({x^2+5x+3==0, x<0}, x)", //
        "{{x->-4.30278},{x->-0.697224}}");
    check("NSolve({x^2+5x+3==0, x>0}, x)", //
        "{}");
    check("NSolve({x^2 == 4, x > 0}, x)", //
        "{{x->2.0}}");
    // github #200 end


    // prints error message / wrong result in numeric mode
    check("NSolve(2*x^(x-3)==3^(x-2),x)", //
        "{{x->2.0},{x->4.20273}}");

    // https://github.com/tranleduy2000/ncalc/issues/79
    // 0x + 50y + 2z = 20
    // -6x - 12y + 20z = 8
    // 6x + 62y - 18z = 12
    check("NSolve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==12},{x,y,z})", //
        "{{x->0.0133333*(-160.0+256.0*z),y->0.04*(10.0-z)}}");
    check("NSolve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==12},{x,y,z}) // N", //
        "{{x->0.0133333*(-160.0+256.0*z),y->0.04*(10.0-z)}}");

    // 0x + 50y + 2z = 20
    // -6x - 12y + 20z = 8
    // 6x + 62y - 18z = 13
    check("NSolve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==13},{x,y,z})", //
        "{}");
    check("NSolve({50*y+2*z==20, -6*x-12*y+20*z==8, 6*x+62*y-18*z==13},{x,y,z}) // N", //
        "{}");

    check("-(-I*Pi-f(a))/b", //
        "(I*Pi+f(a))/b");
    check("NSolve(3*x^x==7,x)", //
        "{{x->1.66397}}");
    check("NSolve(3*x^x==-7,x)", //
        "{{x->2.06626+I*1.7231}}");
    check("NSolve(x^x==7,x)", //
        "{{x->2.31645}}");
    check("NSolve(x^x==-7,x)", //
        "{{x->2.55836+I*1.57368}}");
    check(
        "ReplaceAll(x^3-89, {{x->-(-89)^(1/3)},{x->(-89)^(1/3)*(-1)^(1/3)},{x->-(-89)^(1/3)*(-1)^(2/3)}})", //
        "{0,0,0}");

    check("NSolve((5.0*x)/y==(0.8*y)/x,x)", //
        "{{x->-0.4*y},{x->0.4*y}}");
    check("NSolve(x==0,x)", //
        "{{x->0.0}}");
    check("NSolve(5*y^x==8,x)", //
        "{{x->0.470004/Log(y)}}");
    check("NSolve(x^y+8==a*b,x)", //
        "{{x->(-8.0+a*b)^(1/y)}}");
    // a root of multiplicity k is returned k times
    check("NSolve(x^2==0,x)", //
        "{{x->0.0},{x->0.0}}");
    check("NSolve(x^3==0,x)", //
        "{{x->0.0},{x->0.0},{x->0.0}}");
    check("NSolve(x+1==0,x)", //
        "{{x->-1.0}}");
    check("NSolve(x^2+1==0,x)", //
        "{{x->I*(-1.0)},{x->I*1.0}}");
    check("NSolve(2*x^2+1==0,x)", //
        "{{x->I*(-0.707107)},{x->I*0.707107}}");
    check("NSolve(3*(x+5)*(x-4)==0,x)", //
        "{{x->-5.0},{x->4.0}}");
    check("NSolve(3*(x+a)*(x-b)==0,x)", //
        "{{x->-a},{x->b}}");
    check("NSolve(a*x^2+b==0,x)", //
        "{{x->((I*(-1.0))*Sqrt(b))/Sqrt(a)},{x->((I*1.0)*Sqrt(b))/Sqrt(a)}}");
    check("NSolve(x^2+2*x+1==0,x)", //
        "{{x->-1.0},{x->-1.0}}");

    check("NSolve(-5*Sqrt(14)*x-14*x^2*Sqrt(83)-10==0,x)", //
        "{{x->-0.0733393+I*(-0.27023)},{x->-0.0733393+I*0.27023}}");

    check("NSolve(8*x^3-26x^2+3x+9==0,x)", //
        "{{x->-0.5},{x->0.75},{x->3.0}}");

    check("NSolve((a*x^2+1)==0,x)", //
        "{{x->(I*(-1.0))/Sqrt(a)},{x->(I*1.0)/Sqrt(a)}}");
    check("NSolve(Sqrt(x)-2*x+x^2==0,x)", //
        "{{x->0.0},{x->1.0}}");
    check("NSolve((2*x+x^2)^2-x==0,x)", //
        "{{x->-2.10278+I*(-0.665457)},{x->-2.10278+I*0.665457},{x->0.0},{x->0.205569}}");

    check("NSolve({x^2-11==y, x+y==-9}, {x,y})", //
        "{{x->-2.0,y->-7.0},{x->1.0,y->-10.0}}");

    check("NSolve(30*x/0.0002==30,{x})", //
        "{{x->0.0002}}");
    // a small root is a root: the chop of the roots is relative to them
    check("NSolve(30*x/0.000000002==30,x)", //
        "{{x->2.*10^-9}}");

    check("NSolve((-3+E^(2*x))==0,x,MaxRoots->Infinity)", //
        "{{x->ConditionalExpression(0.549306+(I*3.14159)*C(1),C(1)∈Integers)}}");
    check("NSolve(E^(3*x)-4*E^x+3*E^(-x)==0,x,MaxRoots->Infinity)", //
        "{{x->ConditionalExpression((I*6.28319)*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*3.14159+(I*6.28319)*C(\n"
            + "1),C(1)∈Integers)},{x->ConditionalExpression(0.549306+(I*6.28319)*C(1),C(1)∈Integers)},{x->ConditionalExpression(0.549306+I*3.14159+(I*6.28319)*C(\n"
            + "1),C(1)∈Integers)}}");

    check("NSolve(1+E^x==0,x,MaxRoots->1)", //
        "{{x->I*3.14159}}");
    check("Solve(1+E^x==0,x)", //
        "{{x->ConditionalExpression(I*Pi+I*2*Pi*C(1),C(1)∈Integers)}}");
    check("NSolve(a+E^(b*x)==0,x)", //
        "{{x->ConditionalExpression(((I*6.28319)*C(1)+Log(-a))/b,C(1)∈Integers)}}");

    check("NSolve(E^x==b,x)", //
        "{{x->ConditionalExpression((I*6.28319)*C(1)+Log(b),C(1)∈Integers)}}");
    check("NSolve(a^x==42,x)", //
        "{{x->3.73767/Log(a)}}");
    //
    // check("NSolve(2+(-I*(E^(-I*x)-E^(I*x)))/(E^(-I*x)+E^(I*x))+(I*3*(E^(-I*3*x)-E^(I*3*x)))/(E^(-I*3*x)+E^(I*3*x))==0,x)",
    // // //
    // //
    // "((2-I*2)*(I+(-1/2-I*1/2)*E^(I*2*x)+E^(I*4*x)))/((-1-I*E^(I*x)+E^(I*2*x))*(-1+I*E^(I*x)+E^(\n"
    // // + "I*2*x)))");
    //
    // // check("NSolve(4^(2*x+1)*5^(x-2)-6^(1-x)==0,x)", //
    // // "");
    // check("NSolve(Log(2,x)+4*Log(x,2)-5==0,x)", //
    // "{{x->2},{x->16}}");
    // check("NSolve(x^(1/Log(2))-1==0,x)", //
    // "{{x->1}}");
    // check("NSolve(Log((x-1)*(x+1))==0,x)", //
    // "{{x->-Sqrt(2)},{x->Sqrt(2)}}");
    // check("{Re @ #, Im @ #} & /@ Last @@@ NSolve(x^3 + 3 == 0, x)", //
    // "{{3^(1/3)/2,3^(5/6)/2},{-3^(1/3),0},{3^(1/3)/2,-3^(5/6)/2}}");
    //
    // // github #117
    // check("NSolve({x+y^2==9.1, y==2*x+2}, {x,y})", //
    // "{{x->-2.71893,y->-3.43787},{x->0.468934,y->2.93787}}");
    //
    // check("NSolve(-28 - 4*Sqrt(-1 + x) + 4*x==0,x)", //
    // "{{x->10}}");
    // check("NSolve(Sqrt(5*x-25)-Sqrt(x-1)==2,x)", //
    // "{{x->10}}");
    //
    // check("NSolve(Sqrt(x+6)-Sqrt(x-1)==1,x)", //
    // "{{x->10}}");
    //
    // check("NSolve(Sin((x+1)*(x-1))==2,x)", //
    // "{{x->-Sqrt(1+ArcSin(2))},{x->Sqrt(1+ArcSin(2))}}"); //
    // check("NSolve(Log((x+1)*(x-1))==2,x)", //
    // "{{x->-Sqrt(1+E^2)},{x->Sqrt(1+E^2)}}");
    // check("NSolve(Log(x^2-1)==3,x)", //
    // "{{x->-Sqrt(1+E^3)},{x->Sqrt(1+E^3)}}");
    //
    // check("NSolve(a^x==b,x)", //
    // "{{x->Log(b)/Log(a)}}");
    //
    // checkNumeric("Eliminate(Abs(x-1)==(-1),x)", //
    // "True");
    // checkNumeric("NSolve(Abs(x-1)==(-1),x)", //
    // "{}");
    // checkNumeric("NSolve(Abs(x-1)==1,x)", //
    // "{{x->0},{x->2}}");
    //
    // checkNumeric("NSolve(30*x/0.000002==30,x)", //
    // "{{x->2.0E-6}}");
    // check("NSolve((a*x + b)/(c*x + d)==y,x)", //
    // "{{x->(-b+d*y)/(a-c*y)}}");
    //
    // check("E^((Log(a)+Log(b))/m)", //
    // "E^((Log(a)+Log(b))/m)");
    // check("NSolve(a0*x^p+a1*x^q==0,x)", //
    // "{{x->E^((-I*Pi+Log(a0)-Log(a1))/(-p+q))}}");
    //
    // check("NSolve(a*x^2+b*x==0, x)", //
    // "{{x->0},{x->-b/a}}");
    //
    // check("NSolve({Cos(x)*x==0, x > 10}, x)", //
    // "{{x->0},{x->Pi/2}}");
    // // TODO select a better starting value for internally used FindRoot:
    // check("NSolve({Cos(x)*x==0, x > 10}, x)", //
    // "{{x->0.0},{x->1.5708}}");
    //
    // check("NSolve({Cos(x)*x==0, x==0}, x)", //
    // "{{x->0}}");
    // check("NSolve({Cos(x)*x==0, x < 10}, x)", //
    // "{{x->0},{x->Pi/2}}");
    //
    // // check("NSolve((x^4 - 1)*(x^4 - 4) == 0, x, )", "");
    // check("NSolve(x == x, x)", //
    // "{{}}");
    // // check("NSolve(x == 1 && x == 2, x)", //
    // // "{}");
    //
    // check("NSolve((5.0*x)/y==(0.8*y)/x,x)", //
    // "{{x->-0.4*y},{x->0.4*y}}");
    //
    // // gh issue #2
    // check("NSolve(x^2+y^2==5,x)", //
    // "{{x->-Sqrt(5-y^2)},{x->Sqrt(5-y^2)}}");
    //
    // // check("x=20.796855124168776", "20.79686");
    // // check("Clear(x);NSolve(x==(-1.0000000000000002)*Sqrt(y^2.0),y)",
    // // "{{y->1.0*Sqrt(x^2.0)}}");
    //
    // // Issue #175
    // check("NSolve(Sqrt(-16.0+a^2.0)/(20.0-2.0*92)==0.5,a)", //
    // "{}");
    //
    // // Issue #166
    // check("NSolve(2*x/y==x/z,x)", //
    // "{{x->0}}");
    // // Issue #165
    // check("NSolve((3.0*y)/x==(1.5*y)/z,x)", //
    // "{{x->2.0*z}}");
    // // Issue #162
    // check("NSolve((5.0*x)/y==(0.8*y)/x,x)", //
    // "{{x->-0.4*y},{x->0.4*y}}");
    // // Issue #161
    // checkNumeric("NSolve((0.6000000000000001*2.5)/y==z/x,x)", //
    // "{{x->0.6666666666666665*y*z}}");
    // // Issue #160
    // checkNumeric("NSolve((2.10937501*y)/(0.6923076944378698*z)==(0.6923076944378698*z)/x,x)", //
    // "{{x->(0.2272189352323269*z^2.0)/y}}");
    // // Issue #159
    // check("NSolve(x==2*Sqrt(y)*Sqrt(z),y)", //
    // "{{y->x^2/(4*z)}}");
    // check("NSolve(x==2.0*Sqrt(y)*Sqrt(z),y)", //
    // "{{y->(0.25*x^2.0)/z}}");
    //
    // // Issue #155
    // check("NSolve(x==2*Sqrt(y)*Sqrt(z),y)", //
    // "{{y->x^2/(4*z)}}");
    //
    // // Issue #151
    // check("NSolve(60+abc==120.0,abc)", //
    // "{{abc->60.0}}");
    //
    // // Issue #152
    // checkNumeric("NSolve(Sqrt(x)==16.1,x)", //
    // "{{x->259.21}}");
    //
    // // TODO check type of result in NSolve()
    // // check("NSolve(x^3 == 1, x, Reals)", "{{x->1}}");
    //
    // check("NSolve(x+5.0==a,x)", //
    // "{{x->-5.0+a}}");
    //
    // checkNumeric("NSolve(-8828.206-582.222*b+55.999*b^2.0+4.8*b^3.0==0, b)", //
    // "{{b->11.805307105741173},{b->-11.735882719537255+I*(-4.250200714726687)},{b->-11.735882719537255+I*4.250200714726687}}");
    // // check("NSolve(Abs((-3+x^2)/x) ==2,{x})",
    // // "{{x->-3},{x->-1},{x->1},{x->3}}");
    // check("NSolve(x^3==-2,x)", //
    // "{{x->(-2)^(1/3)},{x->-2^(1/3)},{x->-(-1)^(2/3)*2^(1/3)}}");
    //
    // // timeouts in the integer constraint solver
    // // check("NSolve({x^2 + x y + y^2 == 109}, {x, y}, )", "");
    // // check("NSolve({x^12345 - 2 x^777 + 1 == 0}, {x}, Integers)", "");
    // // check("NSolve({2 x + 3 y - 5 z == 1 , 3 x - 4 y + 7 z == 3}, {x,
    // // y, z}, Integers)", "");
    //
    // check("NSolve((k*Q*q)/r^2+1/r^4==E,r)", //
    // "{{r->Sqrt(1/(2*E))*Sqrt(k*q*Q-Sqrt(4*E+k^2*q^2*Q^2))},{r->-Sqrt(1/(2*E))*Sqrt(k*q*Q-Sqrt(\n"
    // + "4*E+k^2*q^2*Q^2))},{r->Sqrt(1/(2*E))*Sqrt(k*q*Q+Sqrt(4*E+k^2*q^2*Q^2))},{r->-Sqrt(\n"
    // + "1/(2*E))*Sqrt(k*q*Q+Sqrt(4*E+k^2*q^2*Q^2))}}");
    // // issue #120
    // check("NSolve(Sin(x)*x==0, x)", //
    // "{{x->0}}");
    // check("NSolve(Cos(x)*x==0, x)", //
    // "{{x->0},{x->Pi/2}}");
    // // issue #121
    // check("NSolve(Sqrt(x)==-1, x)", //
    // "{}");
    // check("NSolve(x^2+1==0, x)", //
    // "{{x->-I},{x->I}}");
    // check("NSolve((k*Q*q)/r^2==E,r)", //
    // "{{r->Sqrt(k*q*Q)/Sqrt(E)},{r->-Sqrt(k*q*Q)/Sqrt(E)}}");
    // check("NSolve((k*Q*q)/r^2+1/r^4==E,r)", //
    // "{{r->Sqrt(1/(2*E))*Sqrt(k*q*Q-Sqrt(4*E+k^2*q^2*Q^2))},{r->-Sqrt(1/(2*E))*Sqrt(k*q*Q-Sqrt(\n"
    // + "4*E+k^2*q^2*Q^2))},{r->Sqrt(1/(2*E))*Sqrt(k*q*Q+Sqrt(4*E+k^2*q^2*Q^2))},{r->-Sqrt(\n"
    // + "1/(2*E))*Sqrt(k*q*Q+Sqrt(4*E+k^2*q^2*Q^2))}}");
    // check("NSolve((k*Q*q)/r^2+1/r^4==0,r)", //
    // "{{r->-I/Sqrt(k*q*Q)},{r->I/Sqrt(k*q*Q)}}");
    // check("NSolve(Abs(x-1) ==1,{x})", //
    // "{{x->0},{x->2}}");
    // check("NSolve(Abs(x^2-1) ==0,{x})", //
    // "{{x->-1},{x->1}}");
    // check("NSolve(Xor(a, b, c, d) && (a || b) && ! (c || d), {a, b, c, d}, Booleans)", //
    // "{{a->True,b->False,c->False,d->False},{a->False,b->True,c->False,d->False}}");
    // check("NSolve({x^2-11==y, x+y==-9}, {x,y})", //
    // "{{x->-2,y->-7},{x->1,y->-10}}");
    //
    // // issue 42
    // // check("$sol=NSolve(x^3 + 2x^2 - 5x -3 ==0,x);N($sol)",
    // // "{{x->-3.2534180395878516},{x->-0.5199693720627901},{x->1.773387411650642}}");
    //
    // // check("NSolve(x^3 + 2x^2 - 5x -3 ==0, x)",
    // // "{{x->(-1/3)*((1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(1/2)^(1/3)*(-I*9*331^(1/2)+25)^(\n"
    // // +
    // // "1/3)+2)},{x->(-1/3)*((-I*1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(I*\n"
    // // +
    // // "1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(-I*9*331^(1/2)+25)^(1/3)+2)},{x->(-1/3)*((I*1/2*3^(\n"
    // // +
    // // "1/2)-1/2)*(1/2)^(1/3)*(I*9*331^(1/2)+25)^(1/3)+(-I*1/2*3^(1/2)-1/2)*(1/2)^(1/3)*(-I*\n"
    // // + "9*331^(1/2)+25)^(1/3)+2)}}");
    // check("NSolve(2*Sin(x)==1/2,x)", //
    // "{{x->ArcSin(1/4)}}");
    // check("NSolve(3+2*Cos(x)==1/2,x)", //
    // "{{x->ArcCos(-5/4)}}");
    // check("NSolve(Sin(x)==0,x)", //
    // "{{x->0}}");
    // check("NSolve(Sin(x)==0.0,x)", //
    // "{{x->0}}");
    // check("NSolve(Sin(x)==1/2,x)", //
    // "{{x->Pi/6}}");
    // checkNumeric("NSolve(sin(x)==0.5,x)", //
    // "{{x->0.5235987755982988}}");
    // check("NSolve(x^2-2500.00==0,x)", //
    // "{{x->-50.0},{x->50.0}}");
    // check("NSolve(x^2+a*x+1 == 0, x)", //
    // "{{x->1/2*(-a-Sqrt(-4+a^2))},{x->1/2*(-a+Sqrt(-4+a^2))}}");
    // check("NSolve((-3)*x^3 +10*x^2-11*x == (-4), {x})", //
    // "{{x->1},{x->4/3}}");
    //
    // checkNumeric("NSolve(x^2+50*x-2500.00==0,x)", //
    // "{{x->-80.90169943749474},{x->30.90169943749474}}");
    //
    // check("NSolve(a*x + y == 7 && b*x - y == 1, {x, y})", //
    // "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");
    // check("NSolve({a*x + y == 7, b*x - y == 1}, {x, y})", //
    // "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");
    //
    // check("NSolve(-Infinity==(2*a2)/a3+(-2*a5)/a3,a3)", //
    // "NSolve(-Infinity==(2*a2)/a3+(-2*a5)/a3,a3)");
    //
    // // Issue #168
    // checkNumeric("y=297.0004444386505", //
    // "297.0004444386505");
    // checkNumeric("z=22.13904248493947", // 7
    // "22.13904248493947");
    // checkNumeric("NSolve(x/y==z/x,x)", //
    // "{{x->-81.08825721072822},{x->81.08825721072822}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNSolve002() {
    checkNumeric("NSolve({2==x-0.091*y, y==0.054-0.0171*z, x==Exp(z)+1}, {x,y,z})", //
        "{{x->2.004906383844749,y->0.053916305986249774,z->0.004894386769035681}}");

    // check("Eliminate({sin(x)-11==y, x+y==-9}, {y,x})",
    // "x+Sin(x)==2");
    // checkNumeric("FindRoot(x+Sin(x)==2, {x,0})", //
    // "{x->1.1060601577062719}");

    // NSolve calls Solve in numeric mode
    checkNumeric("NSolve({Sin(x)-11==y, x+y==-9}, {y,x})", //
        "{{y->-10.106060157706272,x->1.1060601577062719}}");
    // Solve doesn't get the result
    checkNumeric("Solve({Sin(x)-11==y, x+y==-9}, {y,x})", //
        "Solve({-11+Sin(x)==y,x+y==-9},{y,x})");

    checkNumeric("NSolve(x+Sin(x)==2, x)", //
        "{{x->1.1060601577062719}}");
    checkNumeric("NSolve(x^3 + 2.0*x^2 - 5*x -3.0 ==0,x)", //
        "{{x->-3.253418039587852},{x->-0.5199693720627907},{x->1.7733874116506425}}");
    // the exact and the machine number form of the same equation give the same solutions
    checkNumeric("NSolve(x^3 + 2*x^2 - 5*x -3 ==0,x)", //
        "{{x->-3.253418039587852},{x->-0.5199693720627907},{x->1.7733874116506425}}");
  }


  @Test
  public void testChocoSolver001() {
    check("Together(1/x+1/y-1/20 )", //
        "(20*x+20*y-x*y)/(20*x*y)");
    check("Solve(20*x+20*y-x*y==0,{x,y},Integers )", //
        "{{x->-380,y->19},{x->-180,y->18},{x->-80,y->16},{x->-60,y->15},{x->-30,y->12},{x->-\n"
            + "20,y->10},{x->-5,y->4},{x->0,y->0},{x->4,y->-5},{x->10,y->-20},{x->12,y->-30},{x->\n"
            + "15,y->-60},{x->16,y->-80},{x->18,y->-180},{x->19,y->-380},{x->21,y->420},{x->22,y->\n"
            + "220},{x->24,y->120},{x->25,y->100},{x->28,y->70},{x->30,y->60},{x->36,y->45},{x->\n"
            + "40,y->40},{x->45,y->36},{x->60,y->30},{x->70,y->28},{x->100,y->25},{x->120,y->24},{x->\n"
            + "220,y->22},{x->420,y->21}}");
    check("Solve(1/x+1/y==1/20,{x,y},Integers)", //
        "Solve(1/x+1/y==1/20,{x,y},Integers)");

    // https://github.com/chocoteam/choco-solver/blob/a0b4b67949f59f4f4d0063d15d0393a59acc45ad/solver/src/test/java/org/chocosolver/solver/expression/discrete/ExpressionTest.java#L498
    check(
        "Solve({ ((x1-x2)^2+(y1-y2)^2)^2 == d, 0<d<100, 0 < x1 <2,0 < y1 < 2, 0 < x2 <2, 0 < y2 <2 }, {d,x1,x2,y1,y2}, Integers)", //
        "{}");
    check(
        "Solve({ ((x1-x2)^2+(y1-y2)^2)^2 == d, 0<=d<=100, 0 <= x1 <=2,0 <= y1 <= 2, 0 <= x2 <=2, 0 <= y2 <=2 }, {d,x1,x2,y1,y2}, Integers)", //
        "{{d->0,x1->0,x2->0,y1->0,y2->0},{d->0,x1->0,x2->0,y1->1,y2->1},{d->0,x1->0,x2->0,y1->\n" //
            + "2,y2->2},{d->0,x1->1,x2->1,y1->0,y2->0},{d->0,x1->1,x2->1,y1->1,y2->1},{d->0,x1->\n" //
            + "1,x2->1,y1->2,y2->2},{d->0,x1->2,x2->2,y1->0,y2->0},{d->0,x1->2,x2->2,y1->1,y2->\n" //
            + "1},{d->0,x1->2,x2->2,y1->2,y2->2},{d->1,x1->0,x2->0,y1->0,y2->1},{d->1,x1->0,x2->\n" //
            + "0,y1->1,y2->0},{d->1,x1->0,x2->0,y1->1,y2->2},{d->1,x1->0,x2->0,y1->2,y2->1},{d->\n" //
            + "1,x1->0,x2->1,y1->0,y2->0},{d->1,x1->0,x2->1,y1->1,y2->1},{d->1,x1->0,x2->1,y1->\n" //
            + "2,y2->2},{d->1,x1->1,x2->0,y1->0,y2->0},{d->1,x1->1,x2->0,y1->1,y2->1},{d->1,x1->\n" //
            + "1,x2->0,y1->2,y2->2},{d->1,x1->1,x2->1,y1->0,y2->1},{d->1,x1->1,x2->1,y1->1,y2->\n" //
            + "0},{d->1,x1->1,x2->1,y1->1,y2->2},{d->1,x1->1,x2->1,y1->2,y2->1},{d->1,x1->1,x2->\n" //
            + "2,y1->0,y2->0},{d->1,x1->1,x2->2,y1->1,y2->1},{d->1,x1->1,x2->2,y1->2,y2->2},{d->\n" //
            + "1,x1->2,x2->1,y1->0,y2->0},{d->1,x1->2,x2->1,y1->1,y2->1},{d->1,x1->2,x2->1,y1->\n" //
            + "2,y2->2},{d->1,x1->2,x2->2,y1->0,y2->1},{d->1,x1->2,x2->2,y1->1,y2->0},{d->1,x1->\n" //
            + "2,x2->2,y1->1,y2->2},{d->1,x1->2,x2->2,y1->2,y2->1},{d->4,x1->0,x2->1,y1->0,y2->\n" //
            + "1},{d->4,x1->0,x2->1,y1->1,y2->0},{d->4,x1->0,x2->1,y1->1,y2->2},{d->4,x1->0,x2->\n" //
            + "1,y1->2,y2->1},{d->4,x1->1,x2->0,y1->0,y2->1},{d->4,x1->1,x2->0,y1->1,y2->0},{d->\n" //
            + "4,x1->1,x2->0,y1->1,y2->2},{d->4,x1->1,x2->0,y1->2,y2->1},{d->4,x1->1,x2->2,y1->\n" //
            + "0,y2->1},{d->4,x1->1,x2->2,y1->1,y2->0},{d->4,x1->1,x2->2,y1->1,y2->2},{d->4,x1->\n" //
            + "1,x2->2,y1->2,y2->1},{d->4,x1->2,x2->1,y1->0,y2->1},{d->4,x1->2,x2->1,y1->1,y2->\n" //
            + "0},{d->4,x1->2,x2->1,y1->1,y2->2},{d->4,x1->2,x2->1,y1->2,y2->1},{d->16,x1->0,x2->\n" //
            + "0,y1->0,y2->2},{d->16,x1->0,x2->0,y1->2,y2->0},{d->16,x1->0,x2->2,y1->0,y2->0},{d->\n" //
            + "16,x1->0,x2->2,y1->1,y2->1},{d->16,x1->0,x2->2,y1->2,y2->2},{d->16,x1->1,x2->1,y1->\n" //
            + "0,y2->2},{d->16,x1->1,x2->1,y1->2,y2->0},{d->16,x1->2,x2->0,y1->0,y2->0},{d->16,x1->\n" //
            + "2,x2->0,y1->1,y2->1},{d->16,x1->2,x2->0,y1->2,y2->2},{d->16,x1->2,x2->2,y1->0,y2->\n" //
            + "2},{d->16,x1->2,x2->2,y1->2,y2->0},{d->25,x1->0,x2->1,y1->0,y2->2},{d->25,x1->0,x2->\n" //
            + "1,y1->2,y2->0},{d->25,x1->0,x2->2,y1->0,y2->1},{d->25,x1->0,x2->2,y1->1,y2->0},{d->\n" //
            + "25,x1->0,x2->2,y1->1,y2->2},{d->25,x1->0,x2->2,y1->2,y2->1},{d->25,x1->1,x2->0,y1->\n" //
            + "0,y2->2},{d->25,x1->1,x2->0,y1->2,y2->0},{d->25,x1->1,x2->2,y1->0,y2->2},{d->25,x1->\n" //
            + "1,x2->2,y1->2,y2->0},{d->25,x1->2,x2->0,y1->0,y2->1},{d->25,x1->2,x2->0,y1->1,y2->\n" //
            + "0},{d->25,x1->2,x2->0,y1->1,y2->2},{d->25,x1->2,x2->0,y1->2,y2->1},{d->25,x1->2,x2->\n" //
            + "1,y1->0,y2->2},{d->25,x1->2,x2->1,y1->2,y2->0},{d->64,x1->0,x2->2,y1->0,y2->2},{d->\n" //
            + "64,x1->0,x2->2,y1->2,y2->0},{d->64,x1->2,x2->0,y1->0,y2->2},{d->64,x1->2,x2->0,y1->\n" //
            + "2,y2->0}}");
  }

  @Test
  public void testChocoSolver002() {
    check("Solve({ Max(3*x+4*y)==z, z > 0, x+2*y<=14,3*x-y>=0,x-y<= 2}, {x,y,z}, Integers)", //
        "{{x->1,y->0,z->3},{x->1,y->1,z->7},{x->1,y->2,z->11},{x->1,y->3,z->15},{x->2,y->\n"
            + "0,z->6},{x->2,y->1,z->10},{x->2,y->2,z->14},{x->2,y->3,z->18},{x->2,y->4,z->22},{x->\n"
            + "2,y->5,z->26},{x->2,y->6,z->30},{x->3,y->1,z->13},{x->3,y->2,z->17},{x->3,y->3,z->\n"
            + "21},{x->3,y->4,z->25},{x->3,y->5,z->29},{x->4,y->2,z->20},{x->4,y->3,z->24},{x->\n"
            + "4,y->4,z->28},{x->4,y->5,z->32},{x->5,y->3,z->27},{x->5,y->4,z->31},{x->6,y->4,z->\n"
            + "34}}");
  }

  @Test
  public void testSolveIntegers() {
    check("Solve({x > 0, y > 0, x^2 + 2*y^3 == 3681}, {x, y}, Integers)", //
        "{{x->15,y->12},{x->41,y->10},{x->57,y->6}}");
    // powers with an exponent >= 3 used to go through the Cream solver, which lost solutions
    check("Solve(x^3+y^3==1729 && x<y, {x,y}, Integers)", //
        "{{x->1,y->12},{x->9,y->10}}");
    check("Solve(x^3 + y == 10 && y^3 + x == 10, {x,y}, Integers)", //
        "{{x->2,y->2}}");
    check("Solve(x^3*y == 16 && Abs(x)<=5, {x,y}, Integers)", //
        "{{x->-2,y->-2},{x->-1,y->-16},{x->1,y->16},{x->2,y->2}}");
    check("Solve(Sign(x-3)==1 && x^3<100, x, Integers)", //
        "{{x->4}}");
    check("Solve(x^4 - 2*x^2*y^2 + x == 7 && -5<=x<=5 && -5<=y<=5, {x,y}, Integers)", //
        "{}");
    check("Solve(x^3 + y^3 == 300^3 && x>0 && y>0, {x,y}, Integers)", //
        "{}");
    // this system used to enumerate a truncated prefix of its infinitely many solutions out of the
    // constraint solver's search box; it is now the parametrized family, in milliseconds.
    // See testSolveIntegersLinearSystem.

    // check("Roots(x^4 == 1 - I, x)", //
    // "x==-(-1+I)^(1/4)||x==(-1+I)^(1/4)||x==I*(-1+I)^(1/4)||x==-I*(-1+I)^(1/4)");
    // check("Solve(x^3 == 1 - I, x)", //
    // "{{x->-(-1+I)^(1/3)},{x->(-1+I)^(1/3)},{x->-(-1)^(2/3)*(-1+I)^(1/3)}}");

    check("Solve(1-1/10*i*1==0,{i,y},Integers)", //
        "{{i->ConditionalExpression(10,y∈Integers)}}");
    check("Solve({},{x,y},Integers)", //
        "{{}}");
    check("Solve(1 - (i*1)/10 == 0, i, Integers)", //
        "{{i->10}}");
    // check("Solve({x^2 + 2*y^3 == 3681, x > 0, y > 0}, {x, y}, Integers)", //
    // "{{x->15,y->12},{x->41,y->10},{x->57,y->6}}");
    check("Solve({x>=0,y>=0,x+y==7,2*x+4*y==20},{x,y}, Integers)", //
        "{{x->4,y->3}}");
    check("Solve(x>=0 && y>=0 && x+y==7 && 2*x+4*y==20,{x,y}, Integers)", //
        "{{x->4,y->3}}");
    check("Solve({2*x + 3*y == 4, 3*x - 4*y <= 5,x - 2*y > -21}, {x,  y}, Integers)", //
        "{{x->-7,y->6},{x->-4,y->4},{x->-1,y->2}}");
  }

  // @Test
  // public void testSolveReals() {
  // check(
  // "Solve(x^3 == 1, x, Reals)", //
  // "{{x->1.0}}");
  // check(
  // "Solve({x > 0, y > 0, x^2 + 2*y^3 == 3681}, {x, y}, Reals)", //
  // "{{x->26.43562,y->11.4244}}");
  // check(
  // "Solve({2*x + 3*y == 4, 3*x - 4*y <= 5,x - 2*y > -21}, {x, y}, Reals)", //
  // "{{x->0.666667,y->0.888889}}");
  // check(
  // "Solve(2*x + 3*y - 5*z == 1 && 3*x - 4*y + 7*z == 3, {x, y, z}, Reals)", //
  // "{{x->0.745995,y->0.366124,z->0.318073}}");
  // }

  @Test
  public void testSolveIssue130() {
    check("Sqrt(1-x)+Sqrt(3+x)", //
        "Sqrt(1-x)+Sqrt(3+x)");
    check("Sqrt(-1)*(-1)^(1/10)", //
        "(-1)^(3/5)");
    check("-1*Sqrt(-1)*(-1)^(1/10)", //
        "-(-1)^(3/5)");

    check("Solve(x^258==1,x)",
        "{{x->-1},{x->1},{x->-(-1)^(1/129)},{x->(-1)^(1/129)},{x->-(-1)^(2/129)},{x->(-1)^(\n"
            + "2/129)},{x->-(-1)^(1/43)},{x->(-1)^(1/43)},{x->-(-1)^(4/129)},{x->(-1)^(4/129)},{x->-(-\n"
            + "1)^(5/129)},{x->(-1)^(5/129)},{x->-(-1)^(2/43)},{x->(-1)^(2/43)},{x->-(-1)^(7/\n"
            + "129)},{x->(-1)^(7/129)},{x->-(-1)^(8/129)},{x->(-1)^(8/129)},{x->-(-1)^(3/43)},{x->(-\n"
            + "1)^(3/43)},{x->-(-1)^(10/129)},{x->(-1)^(10/129)},{x->-(-1)^(11/129)},{x->(-1)^(\n"
            + "11/129)},{x->-(-1)^(4/43)},{x->(-1)^(4/43)},{x->-(-1)^(13/129)},{x->(-1)^(13/129)},{x->-(-\n"
            + "1)^(14/129)},{x->(-1)^(14/129)},{x->-(-1)^(5/43)},{x->(-1)^(5/43)},{x->-(-1)^(16/\n"
            + "129)},{x->(-1)^(16/129)},{x->-(-1)^(17/129)},{x->(-1)^(17/129)},{x->-(-1)^(6/43)},{x->(-\n"
            + "1)^(6/43)},{x->-(-1)^(19/129)},{x->(-1)^(19/129)},{x->-(-1)^(20/129)},{x->(-1)^(\n"
            + "20/129)},{x->-(-1)^(7/43)},{x->(-1)^(7/43)},{x->-(-1)^(22/129)},{x->(-1)^(22/129)},{x->-(-\n"
            + "1)^(23/129)},{x->(-1)^(23/129)},{x->-(-1)^(8/43)},{x->(-1)^(8/43)},{x->-(-1)^(25/\n"
            + "129)},{x->(-1)^(25/129)},{x->-(-1)^(26/129)},{x->(-1)^(26/129)},{x->-(-1)^(9/43)},{x->(-\n"
            + "1)^(9/43)},{x->-(-1)^(28/129)},{x->(-1)^(28/129)},{x->-(-1)^(29/129)},{x->(-1)^(\n"
            + "29/129)},{x->-(-1)^(10/43)},{x->(-1)^(10/43)},{x->-(-1)^(31/129)},{x->(-1)^(31/\n"
            + "129)},{x->-(-1)^(32/129)},{x->(-1)^(32/129)},{x->-(-1)^(11/43)},{x->(-1)^(11/43)},{x->-(-\n"
            + "1)^(34/129)},{x->(-1)^(34/129)},{x->-(-1)^(35/129)},{x->(-1)^(35/129)},{x->-(-1)^(\n"
            + "12/43)},{x->(-1)^(12/43)},{x->-(-1)^(37/129)},{x->(-1)^(37/129)},{x->-(-1)^(38/\n"
            + "129)},{x->(-1)^(38/129)},{x->-(-1)^(13/43)},{x->(-1)^(13/43)},{x->-(-1)^(40/129)},{x->(-\n"
            + "1)^(40/129)},{x->-(-1)^(41/129)},{x->(-1)^(41/129)},{x->-(-1)^(14/43)},{x->(-1)^(\n"
            + "14/43)},{x->-(-1)^(1/3)},{x->(-1)^(1/3)},{x->-(-1)^(44/129)},{x->(-1)^(44/129)},{x->-(-\n"
            + "1)^(15/43)},{x->(-1)^(15/43)},{x->-(-1)^(46/129)},{x->(-1)^(46/129)},{x->-(-1)^(\n"
            + "47/129)},{x->(-1)^(47/129)},{x->-(-1)^(16/43)},{x->(-1)^(16/43)},{x->-(-1)^(49/\n"
            + "129)},{x->(-1)^(49/129)},{x->-(-1)^(50/129)},{x->(-1)^(50/129)},{x->-(-1)^(17/43)},{x->(-\n"
            + "1)^(17/43)},{x->-(-1)^(52/129)},{x->(-1)^(52/129)},{x->-(-1)^(53/129)},{x->(-1)^(\n"
            + "53/129)},{x->-(-1)^(18/43)},{x->(-1)^(18/43)},{x->-(-1)^(55/129)},{x->(-1)^(55/\n"
            + "129)},{x->-(-1)^(56/129)},{x->(-1)^(56/129)},{x->-(-1)^(19/43)},{x->(-1)^(19/43)},{x->-(-\n"
            + "1)^(58/129)},{x->(-1)^(58/129)},{x->-(-1)^(59/129)},{x->(-1)^(59/129)},{x->-(-1)^(\n"
            + "20/43)},{x->(-1)^(20/43)},{x->-(-1)^(61/129)},{x->(-1)^(61/129)},{x->-(-1)^(62/\n"
            + "129)},{x->(-1)^(62/129)},{x->-(-1)^(21/43)},{x->(-1)^(21/43)},{x->-(-1)^(64/129)},{x->(-\n"
            + "1)^(64/129)},{x->-(-1)^(65/129)},{x->(-1)^(65/129)},{x->-(-1)^(22/43)},{x->(-1)^(\n"
            + "22/43)},{x->-(-1)^(67/129)},{x->(-1)^(67/129)},{x->-(-1)^(68/129)},{x->(-1)^(68/\n"
            + "129)},{x->-(-1)^(23/43)},{x->(-1)^(23/43)},{x->-(-1)^(70/129)},{x->(-1)^(70/129)},{x->-(-\n"
            + "1)^(71/129)},{x->(-1)^(71/129)},{x->-(-1)^(24/43)},{x->(-1)^(24/43)},{x->-(-1)^(\n"
            + "73/129)},{x->(-1)^(73/129)},{x->-(-1)^(74/129)},{x->(-1)^(74/129)},{x->-(-1)^(25/\n"
            + "43)},{x->(-1)^(25/43)},{x->-(-1)^(76/129)},{x->(-1)^(76/129)},{x->-(-1)^(77/129)},{x->(-\n"
            + "1)^(77/129)},{x->-(-1)^(26/43)},{x->(-1)^(26/43)},{x->-(-1)^(79/129)},{x->(-1)^(\n"
            + "79/129)},{x->-(-1)^(80/129)},{x->(-1)^(80/129)},{x->-(-1)^(27/43)},{x->(-1)^(27/\n"
            + "43)},{x->-(-1)^(82/129)},{x->(-1)^(82/129)},{x->-(-1)^(83/129)},{x->(-1)^(83/129)},{x->-(-\n"
            + "1)^(28/43)},{x->(-1)^(28/43)},{x->-(-1)^(85/129)},{x->(-1)^(85/129)},{x->-(-1)^(\n"
            + "2/3)},{x->(-1)^(2/3)},{x->-(-1)^(29/43)},{x->(-1)^(29/43)},{x->-(-1)^(88/129)},{x->(-\n"
            + "1)^(88/129)},{x->-(-1)^(89/129)},{x->(-1)^(89/129)},{x->-(-1)^(30/43)},{x->(-1)^(\n"
            + "30/43)},{x->-(-1)^(91/129)},{x->(-1)^(91/129)},{x->-(-1)^(92/129)},{x->(-1)^(92/\n"
            + "129)},{x->-(-1)^(31/43)},{x->(-1)^(31/43)},{x->-(-1)^(94/129)},{x->(-1)^(94/129)},{x->-(-\n"
            + "1)^(95/129)},{x->(-1)^(95/129)},{x->-(-1)^(32/43)},{x->(-1)^(32/43)},{x->-(-1)^(\n"
            + "97/129)},{x->(-1)^(97/129)},{x->-(-1)^(98/129)},{x->(-1)^(98/129)},{x->-(-1)^(33/\n"
            + "43)},{x->(-1)^(33/43)},{x->-(-1)^(100/129)},{x->(-1)^(100/129)},{x->-(-1)^(101/\n"
            + "129)},{x->(-1)^(101/129)},{x->-(-1)^(34/43)},{x->(-1)^(34/43)},{x->-(-1)^(103/\n"
            + "129)},{x->(-1)^(103/129)},{x->-(-1)^(104/129)},{x->(-1)^(104/129)},{x->-(-1)^(35/\n"
            + "43)},{x->(-1)^(35/43)},{x->-(-1)^(106/129)},{x->(-1)^(106/129)},{x->-(-1)^(107/\n"
            + "129)},{x->(-1)^(107/129)},{x->-(-1)^(36/43)},{x->(-1)^(36/43)},{x->-(-1)^(109/\n"
            + "129)},{x->(-1)^(109/129)},{x->-(-1)^(110/129)},{x->(-1)^(110/129)},{x->-(-1)^(37/\n"
            + "43)},{x->(-1)^(37/43)},{x->-(-1)^(112/129)},{x->(-1)^(112/129)},{x->-(-1)^(113/\n"
            + "129)},{x->(-1)^(113/129)},{x->-(-1)^(38/43)},{x->(-1)^(38/43)},{x->-(-1)^(115/\n"
            + "129)},{x->(-1)^(115/129)},{x->-(-1)^(116/129)},{x->(-1)^(116/129)},{x->-(-1)^(39/\n"
            + "43)},{x->(-1)^(39/43)},{x->-(-1)^(118/129)},{x->(-1)^(118/129)},{x->-(-1)^(119/\n"
            + "129)},{x->(-1)^(119/129)},{x->-(-1)^(40/43)},{x->(-1)^(40/43)},{x->-(-1)^(121/\n"
            + "129)},{x->(-1)^(121/129)},{x->-(-1)^(122/129)},{x->(-1)^(122/129)},{x->-(-1)^(41/\n"
            + "43)},{x->(-1)^(41/43)},{x->-(-1)^(124/129)},{x->(-1)^(124/129)},{x->-(-1)^(125/\n"
            + "129)},{x->(-1)^(125/129)},{x->-(-1)^(42/43)},{x->(-1)^(42/43)},{x->-(-1)^(127/\n"
            + "129)},{x->(-1)^(127/129)},{x->-(-1)^(128/129)},{x->(-1)^(128/129)}}");

    check("Solve(y==x+((1)/(x)),y)", //
        "{{y->(1+x^2)/x}}");
    check("Solve(y==((1-x)^(1/(2)))+((x+3)^(1/(2))),y)", //
        "{{y->Sqrt(1-x)+Sqrt(3+x)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveIssue413() {
    // eval quiet without message
    check("Solve({8.0*E - 9 == x0/x1, x0==x1^4.0},{x0, x1}) ", //
        "{{x0->-14.88721+I*(-25.78541),x1->-1.16797+I*(-2.02298)},{x0->-14.88721+I*25.78541,x1->-1.16797+I*2.02298},{x0->29.77443,x1->2.33594}}");
    // eval quiet without message
    // the numerical search finds some of the solutions
    check("Solve({x0^2.0*Sin(x1)==5.0,x1^3.0*Cos(x0)==5.0},{x0,x1}) ", //
        "{{x0->4.91191,x1->2.93284},{x0->76.80692,x1->3.14075}}");

    // // ifun message will be printed:
    check("Solve({Sin(x0)==5.0},{x0}, GenerateConditions->False)", //
        "{{x0->1.5708+I*(-2.29243)}}");

  }

  @Test
  public void testSolveCircleHyperbolic() {
    // check("Eliminate(-x-y+x*y==27,x)", //
    // "True");
    check("Solve({-x+x^2-y+y^2==814,-x-y+x*y==27},{x,y})", //
        "{{x->2,y->29},{x->29,y->2},{x->-14-Sqrt(197),y->-14+Sqrt(197)},{x->-14+Sqrt(197),y->-\n"
            + "14-Sqrt(197)}}");
  }

  @Test
  public void testSolveConditionalExpression() {
    check("Solve(E^x-2==0,x,Reals)", //
        "{{x->Log(2)}}");
    check("Solve(E^x-2==0,x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(1)+Log(2),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveHO1() {
    // https: //
    // www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // TODO improve result by avoiding GCD 1/2
    check("Solve(E^(3*x)-4*E^x+3*E^(-x)==0,x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n"
            + "I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n"
            + "I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)}}");
  }

  @Test
  public void testSolveHO2() {
    // https: //
    // www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    check("Solve(4^(2*x+1)*5^(x-2)-6^(1-x)==0,x)", //
        "{{x->(-Log(2)+Log(3)+2*Log(5))/(5*Log(2)+Log(3)+Log(5))}}");
  }

  @Test
  public void testSolveKeepsTheRightHandSide() {
    // Taking the logarithm of each side of a + b == c used to equate Log(a) with Log(-b), which is
    // the logarithm of each side of a + b == 0. So a different equation was solved, and answered:
    // this came back as y -> -ProductLog(-10/E^(4*x))/10, whose residual at x == 1 is about -54.
    // The equation which is asked, 10*y - Log(3/2+y) == 4*x, is solved through u == 3/2+y.
    check("Solve(E^(10*y)/(3/2 + y) == E^(4*x), y)", //
        "{{y->1/10*(-15-ProductLog(-10/E^(15+4*x)))}}");
    check(
        "Chop((E^(10*y)/(3/2 + y) - E^(4*x)) /. Solve(E^(10*y)/(3/2 + y) == E^(4*x), y)[[1]] "
            + "/. x -> -7/2 // N)", //
        "0");
    // and with the right hand side zero, which is the case that always worked, the answer stands
    check("Solve(E^(10*y)/y == 1, y)", //
        "{{y->-ProductLog(-10)/10}}");
  }

  @Test
  public void testSolveHO3() {
    // return unevaluated expr
    // https: //
    // www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // This used to answer {}, which says there is no solution, and there is one: the left side is
    // -174 at x == -2 and 36.16 at x == 0. It came of taking the logarithm of each side and
    // leaving the -42 out, so a different equation was solved and found to have no solution.
    check("Solve(4^(1+2*x)/5^(2-x)-6^(1-x)==-42,x)", //
        "Solve(4^(1+2*x)/5^(2-x)-6^(1-x)==-42,x)");
  }

  @Test
  public void testSolveHO4() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    check(
        "Solve(Cos(x)+ Cos(x)^3 + Cos(x)^5 - 3*Cos(x)*Sin(x)^2 - 10*Cos(x)^3*Sin(x)^2 + 5*Cos(x)*Sin(x)^4 ==0,x)", //
        "{{x->ConditionalExpression(-5/6*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n"
            + "2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/\n"
            + "3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testTanhSechHomogenization() {
    // If the TanhSechTransform homogenization triggers correctly:
    // 1. Substitutes Sech(x)^2 -> 1-Tanh(x)^2
    // 2. 4*(1 - Tanh(x)^2)^2 - 17*(1 - Tanh(x)^2) + 4 == 0
    // 3. Expands to: 4*Tanh(x)^4 + 9*Tanh(x)^2 - 9 == 0
    // 4. Roots for Tanh(x)^2 are 3/4 and -3
    // 5. Tanh(x) evaluates to +/- Sqrt(3)/2 (along with the complex roots)
    check("Solve(4*Sech(x)^4 - 17*Sech(x)^2 + 4 == 0, x)", //
        "{{x->ConditionalExpression(-I*1/3*Pi+I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "I*1/3*Pi+I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-I*2/3*Pi+I*2*Pi*C(\n" //
            + "1),C(1)∈Integers)},{x->ConditionalExpression(I*2/3*Pi+I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-ArcCosh(-\n" //
            + "2)+I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcCosh(-2)+I*2*Pi*C(1),C(\n" //
            + "1)∈Integers)},{x->ConditionalExpression(-ArcCosh(2)+I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcCosh(\n" //
            + "2)+I*2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveHO5() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf

    check(
        "Solve(1/(E^(I*x)*2) + E^(I*x)/2 + 1/2/E^(3*I*x) + (1/2)*E^(3*I*x) + 1/2/E^(5*I*x) + (1/2)*E^(5*I*x) ==0,x)", //
        "{{x->ConditionalExpression(-5/6*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n"
            + "2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/\n"
            + "3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveHO6() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    check("Solve(Cos(x) + Cos(3*x) + Cos(5*x) == 0,x,GenerateConditions->True)", //
        "{{x->ConditionalExpression(-5/6*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n"
            + "2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/\n"
            + "3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Cos(x) + Cos(3*x) + Cos(5*x) == 0,x)", //
        "{{x->ConditionalExpression(-5/6*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n" //
            + "2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/\n" //
            + "3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n" //
            + "6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(2/3*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveHO7() {
    // https: //
    // www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    check("Solve(Cos(x) + Tan(3*x) + Cos(5*x) ==0,x)", //
        "Solve(Cos(x)+Cos(5*x)+Tan(3*x)==0,x)");
  }

  @Test
  public void testSolvePRESSTanMultipleAngle() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS (3) - Tan(3*x) is a rational function of t = Tan(x): 3*t^2-4*t-1 == 0
    check("Solve(3*Tan(3*x)-Tan(x)+2==0,x)", //
        "{{x->ConditionalExpression(ArcTan(1/3*(2-Sqrt(7)))+Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcTan(\n" //
            + "1/3*(2+Sqrt(7)))+Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolvePRESSSechTanh() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS (5) - Sech(x)^2 == 1-Tanh(x)^2 gives 3*t^2-4*t-4 == 0 for t = Tanh(x);
    // the paper's real solution is Tanh(x) == -2/3
    check("Solve(3*Sech(x)^2+4*Tanh(x)+1==0,x)", //
        "{{x->ConditionalExpression(-ArcTanh(2/3)+I*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcTanh(\n" //
            + "2)+I*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolvePRESSLogarithms() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS 3.1 Isolation
    check("Solve(Log(x^2-1)==3,x)", //
        "{{x->-Sqrt(1+E^3)},{x->Sqrt(1+E^3)}}");
    // PRESS (6) - Attraction and Collection give Log(x^2-1) == 3, which is isolated as in 3.1;
    // the negative root is no solution: Log(-1-Sqrt(1+E^3))+Log(1-Sqrt(1+E^3)) == 3+I*2*Pi
    check("Solve(Log(x+1)+Log(x-1)==3,x)", //
        "{{x->Sqrt(1+E^3)}}");
    check("Solve(Log(x+1)+Log(x-1)-3==0,x)", //
        "{{x->Sqrt(1+E^3)}}");
    // x == -2 is no solution
    check("Solve(Log(x)+Log(x-3)==Log(10),x)", //
        "{{x->5}}");
    // x == 1 is no solution
    check("Solve(Log(x-2)+Log(x-3)==Log(2),x)", //
        "{{x->4}}");
    // integer multiples: x^2/(x+2) == 1; x == -1 is no solution
    check("Solve(2*Log(x)-Log(x+2)==0,x)", //
        "{{x->2}}");
    check("Solve(Log(x+1)-Log(x-1)==1,x)", //
        "{{x->-(1+E)/(1-E)}}");
    check("Solve(Log(2,x)+Log(2,x-2)==3,x)", //
        "{{x->4}}");
    // both roots of -x^2 == E are solutions
    check("Solve(Log(x)+Log(-x)==1,x)", //
        "{{x->-I*Sqrt(E)},{x->I*Sqrt(E)}}");
    // a root with parameters cannot be checked
    check("Solve(Log(x)+Log(x+a)==b,x)", //
        "{{x->1/2*(-a-Sqrt(a^2+4*E^b))},{x->1/2*(-a+Sqrt(a^2+4*E^b))}}");
  }

  @Test
  public void testSolvePRESSPolysolve() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS 3.2 - a disguised quadratic
    check("Solve(x^4-4*x^2+3==0,x)", //
        "{{x->-1},{x->1},{x->-Sqrt(3)},{x->Sqrt(3)}}");
  }

  @Test
  public void testSolvePRESSHomogenization() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS 3.5 - the same equation as (7) in testSolveHO1(); real solutions 0 and Log(3)/2
    check("Solve((E^x)^3-4*E^x+3/E^x==0,x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n" //
            + "I*2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)},{x->ConditionalExpression(I*Pi+\n" //
            + "I*2*Pi*C(1)+Log(3)/2,C(1)∈Integers)}}");
  }

  @Test
  public void testSolvePRESSSinCos() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS 3.7 - a*Sin(x) + b*Cos(x) == c
    check("Solve(2*Sin(x)+Cos(x)==1,x)", //
        "{{x->ConditionalExpression(Pi-ArcTan(4/3)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "2*Pi*C(1),C(1)∈Integers)}}");
    // symbolic coefficients: the arguments of ArcTan are Cos(x) and Sin(x). WMA gives the
    // same two families with Sqrt(a^4+a^2*b^2-a^2*c^2) instead of a*Sqrt(a^2+b^2-c^2)
    check("Solve(a*Sin(x)+b*Cos(x)==c,x)", //
        "{{x->ConditionalExpression(ArcTan((b*c-a*Sqrt(a^2+b^2-c^2))/(a^2+b^2),(a*c+b*Sqrt(a^\n" //
            + "2+b^2-c^2))/(a^2+b^2))+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(ArcTan((b*c+a*Sqrt(a^\n" //
            + "2+b^2-c^2))/(a^2+b^2),(a*c-b*Sqrt(a^2+b^2-c^2))/(a^2+b^2))+2*Pi*C(1),C(1)∈Integers)}}");
    // the residual of both families for some coefficients
    check("Chop(N((a*Sin(x)+b*Cos(x)-c) /. (Solve(a*Sin(x)+b*Cos(x)==c,x) /. C(1)->1)" //
        + " /. {a->2,b->3/2,c->1/3}),10^-9)", //
        "{0,0}");
    check("Chop(N((a*Sin(x)+b*Cos(x)-c) /. (Solve(a*Sin(x)+b*Cos(x)==c,x) /. C(1)->-2)" //
        + " /. {a->-2,b->1/7,c->-5/3}),10^-9)", //
        "{0,0}");
    check("Solve(a*Sin(x)+b*Cos(x)==0,x)", //
        "{{x->ConditionalExpression(ArcTan(-a/Sqrt(a^2+b^2),b/Sqrt(a^2+b^2))+2*Pi*C(1),C(\n" //
            + "1)∈Integers)},{x->ConditionalExpression(ArcTan(a/Sqrt(a^2+b^2),-b/Sqrt(a^2+b^2))+\n" //
            + "2*Pi*C(1),C(1)∈Integers)}}");
    // the argument 3*x+1 is isolated afterwards
    check("Solve(a*Sin(3*x+1)+b*Cos(3*x+1)-c==0,x)", //
        "{{x->ConditionalExpression(-1/3+ArcTan((b*c-a*Sqrt(a^2+b^2-c^2))/(a^2+b^2),(a*c+b*Sqrt(a^\n" //
            + "2+b^2-c^2))/(a^2+b^2))/3+2/3*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n" //
            + "1/3+ArcTan((b*c+a*Sqrt(a^2+b^2-c^2))/(a^2+b^2),(a*c-b*Sqrt(a^2+b^2-c^2))/(a^2+b^\n" //
            + "2))/3+2/3*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(2*Sin(x)+Cos(x)==c,x)", //
        "{{x->ConditionalExpression(ArcTan(1/5*(c-2*Sqrt(5-c^2)),1/5*(2*c+Sqrt(5-c^2)))+2*Pi*C(\n" //
            + "1),C(1)∈Integers)},{x->ConditionalExpression(ArcTan(1/5*(c+2*Sqrt(5-c^2)),1/5*(2*c-Sqrt(\n" //
            + "5-c^2)))+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolvePRESSSimultaneous() {
    // https://www.research.ed.ac.uk/portal/files/413486/Solving_Symbolic_Equations_%20with_PRESS.pdf
    // PRESS (8) - the elimination of x gives an equation in Log(Sinh(y)) and
    // Log(29-60*Cosh(y)+36*Cosh(y)^2), which is solved by attraction. The solution of the paper
    // is x == -Log(2) == ArcSinh(-3/4), y == Log(3/2) == ArcCosh(13/12); y == -ArcCosh(13/12) is a
    // root of the squared equation only and is dropped by the cross check.
    check("Solve({Cosh(x)-3*Sinh(y)==0,2*Sinh(x)+6*Cosh(y)==5},{x,y})", //
        "{{x->ConditionalExpression(ArcSinh(5/2-3*Cosh(ArcCosh(13/12)+I*2*Pi*C(1))),C(1)∈Integers),y->ConditionalExpression(ArcCosh(\n"
            + "13/12)+I*2*Pi*C(1),C(1)∈Integers)}}");
    check("N(Solve({Cosh(x)-3*Sinh(y)==0,2*Sinh(x)+6*Cosh(y)==5},{x,y}) /. C(1)->0)", //
        "{{x->-0.693147,y->0.405465}}");
  }

  @Test
  public void testHomogenizationSharedIntegerBase() {
    // 4^x == (2^x)^2
    // WMA: the families 1+(2*I*Pi*C(1))/Log(2) and (I*Pi)/Log(2)+(2*I*Pi*C(1))/Log(2)
    check("Solve(4^x-2^x-2==0,x)[[All, 1, 2, 1]]", //
        "{(I*Pi)/Log(2)+(I*2*Pi*C(1))/Log(2),1+(I*2*Pi*C(1))/Log(2)}");
    // the complex families, as WMA gives them for 4^x-2^x-2==0
    check("Solve(9^x-4*3^x+3==0,x)[[All, 1, 2, 1]]", //
        "{(I*2*Pi*C(1))/Log(3),1+(I*2*Pi*C(1))/Log(3)}");
    // 4^(1+x/2) == 4*2^x
    check("Solve(4^(1+x/2)+2^x==10,x)", //
        "{{x->ConditionalExpression(1+(I*2*Pi*C(1))/Log(2),C(1)∈Integers)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHomogenizationFractionalKernel() {
    // t = Sqrt(Sin(x)) gives t == 1/2; the kernel has to be inverted as Sin(x) == (1/2)^2
    check("Solve(Sin(x)+Sqrt(Sin(x))-3/4==0,x)", //
        "{{x->ArcSin(1/4)}}");
    // x^(1/4) has to be the kernel in both equations: t1^2+t2 == 5, t1+t2^2 == 17
    check("Solve({Sqrt(x)+Sqrt(y)==5, x^(1/4)+y==17},{x,y})", //
        "{{x->1,y->16}}");
  }

  @Test
  public void testSolveNonFiniteSolution() {
    // an equation has no solution, if the inverse function of its kernel has no finite value:
    // ArcCoth(-1) == -Infinity, ArcTanh(1) == Infinity, ArcSech(0) == Infinity,
    // ArcCsch(0) == ComplexInfinity, Log(0) == -Infinity and Tan(Pi/2) == ComplexInfinity
    check("Solve(Coth(x)==-1,x)", //
        "{}");
    check("Solve(Coth(x)==1,x)", //
        "{}");
    check("Solve(Tanh(x)==1,x)", //
        "{}");
    check("Solve(Tanh(x)==-1,x)", //
        "{}");
    check("Solve(Sech(x)==0,x)", //
        "{}");
    check("Solve(Csch(x)==0,x)", //
        "{}");
    check("Solve(E^x==0,x)", //
        "{}");
    check("Solve(E^(I*5*x)==0,x)", //
        "{}");
    check("Solve(2^x==0,x)", //
        "{}");
    check("Solve(ArcTan(x)==Pi/2,x)", //
        "{}");
    // only the -Infinity family of Coth(x) == -1 is dropped
    check("Solve(3*Csch(x)^2-Coth(x)==1,x)", //
        "{{x->ConditionalExpression(ArcCoth(4/3)+I*Pi*C(1),C(1)∈Integers)}}");
    // an equation whose solutions are merely not found stays unevaluated instead, see
    // testSolveHO7(): Solve(Cos(x)+Tan(3*x)+Cos(5*x)==0,x)
    check("Solve(Log(x)==Infinity,x)", //
        "Solve(Log(x)==Infinity,x)");
  }

  @Test
  public void testHomogenizationRepeatedFactor() {
    // the repeated factor (I-t)^2 has the root of I-t
    check("Solve((I-E^(I*x))^2==0,x)", //
        "{{x->ConditionalExpression(Pi/2+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveIssue535() {
    check("Solve({{-1+x+2*y}==0,{3+x+4*y}==0},{x,y})", //
        "{{x->5,y->-2}}");
    check("Solve({{1,2},{1,4}}.{{x},{y}}=={{1},{-3}},{x,y})", //
        "{{x->5,y->-2}}");
  }

  @Test
  public void testSolveIssue538() {
    // TODO issue 538
    check("Solve(-3+x^(1/3)+x^2==0,x)", //
        "{{x->-1.56443+I*(-0.310515)},{x->-1.56443+I*0.310515},{x->1.37413}}");
    // irreducible sextic: not solvable in radicals, so the roots are represented exactly as
    // inert Root objects instead of floating point approximations
    check("Solve(-3+x+x^6==0,x)", //
        "{{x->Root(-3+#1+#1^6&,1,0)},{x->Root(-3+#1+#1^6&,2,0)},{x->Root(-3+#1+#1^6&,3,0)},{x->Root(-\n"
            + "3+#1+#1^6&,4,0)},{x->Root(-3+#1+#1^6&,5,0)},{x->Root(-3+#1+#1^6&,6,0)}}");

  }

  @Test
  public void testSolveIssue539() {
    check("Solve(Conjugate(x)==5-I*20,x)", //
        "{{x->5+I*20}}");
  }

  @Test
  public void testSystemSqrtSqrt() {
    check("Solve(Sqrt(5*x-25)-Sqrt(x-1)==2,x)", //
        "{{x->10}}");
    check("Solve(Sqrt(x+2)-Sqrt(x+3)==1,x)", //
        "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIssue685() {
    // "choco solver" with lcg enabled takes forever
    // https://github.com/chocoteam/choco-solver/issues/1176
    check("Solve({a*b + c == 2020, a + b*c == 2021},{a,b,c},Integers)", //
        "{{a->673,b->2,c->674},{a->2021,b->0,c->2020}}");
  }

  @Test
  public void testSystem805() {
    check("Solve({x^2==4,x+20==10},x)", //
        "{}");
    check("Solve(4*x^(-2)-1==0,x)", //
        "{{x->-2},{x->2}}");

    check("Solve(x^2==a^2,x)", //
        "{{x->-a},{x->a}}");
    check("Solve((x^2-1)/(x-1)==0,x)", //
        "{{x->-1}}");

    // LinearSolve[{{1,1,1},{1,1,-1},{1,-1,-1}},{100,50,10}]
    // Fraction[][] testData = { { new Fraction(1), new Fraction(1), new
    // Fraction(1) },
    // { new Fraction(1), new Fraction(1), new Fraction(-1) }, { new
    // Fraction(1), new Fraction(-1), new Fraction(-1) } };
    // Fraction[] testVector = { new Fraction(100), new Fraction(50), new
    // Fraction(10) };
    // FieldMatrix<Fraction> aMatrix = new Array2DRowFieldMatrix(testData);
    // FieldVector<Fraction> bVector = new
    // ArrayFieldVector<Fraction>(testVector);
    // try {
    //
    // final FieldLUDecomposition<Fraction> lu = new
    // FieldLUDecomposition<Fraction>(aMatrix);
    //
    // FieldDecompositionSolver<Fraction> fds = lu.getSolver();
    // // lu.getL();
    // FieldVector<Fraction> xVector = fds.solve(bVector);
    // assertEquals("", xVector.toString());
    //
    // } catch (final ClassCastException e) {
    // if (Config.SHOW_STACKTRACE) {
    // e.printStackTrace();
    // }
    // } catch (final IndexOutOfBoundsException e) {
    // if (Config.SHOW_STACKTRACE) {
    // e.printStackTrace();
    // }
    // }

    // check("solve({x + y + z == 100,x + y - z == 50,x - y - z ==
    // 10},{x,y,z})", "{{x->55,y->20,z->25}}");
    // check("Solve(y+x/a==0,y)", "{{y->-a^(-1)*x}}");
    // check("Solve(((x-8.5)^2)+(y+9.5)^2==1.4,x)",
    // "{{x->0.5*(-4.0*y^2.0-76.0*y-355.4)^0.5+8.5},{x->-0.5*(-4.0*y^2.0-76.0*y-355.4)^0.5+8.5}}");
    // check("Solve(((x-8.5556577)^2)+(y+9.551234)^2==14/10,x)",
    // "{{x->0.5*(-4.0*y^2.0-76.409872*y-359.30428369102395)^0.5+8.5556577},{x->-0.5*(-4.0*y^2.0-76.409872*y-359.30428369102395)^0.5+8.5556577}}");
    //
    // check("Solve(a+2x==0,x)", "{{x->(-1/2)*a}}");
    // check("Together((x^2-1)/(x-1))", "x+1");

    // check("Solve(x*(-0.006*x^2.0+1.0)^2.0-0.1*x==7.217,x)",
    // "{{x->16.955857433561537},{x->-14.046984987941926+I*(-3.7076756332964123)},{x->-14.046984987941926+I*3.7076783744216715},{x->5.569057466623865+I*(-5.000248815113639)},{x->5.569057466623865+I*5.000251556238898}}");

    // issue #68
    check("Solve(x^(1/2)==0,x)", "{{x->0}}");
    check("solve(sqrt(112*x)==0,x)", "{{x->0}}");
    check("Solve(7^(1/2)*x^(1/2)==0,x)", "{{x->0}}");

    check("Solve({x+y==1, x-y==0}, {x,y})", "{{x->1/2,y->1/2}}");
    check("Solve(x*(-0.006*x^2.0+1.0)^2.0-0.1*x==7.217,x)",
        "{{x->-14.04698+I*(-3.70768)},{x->-14.04698+I*3.70768},{x->5.56906+I*(-5.00025)},{x->5.56906+I*5.00025},{x->16.95586}}");

    checkNumeric("CoefficientList(x*(-0.006*x^2.0+1.0)^2.0-0.1*x-7.217,x)",
        "{-7.217,0.9,0,-0.012,0,3.6E-5}");

    checkNumeric("Solve(2.5*x^2+1650==0,x)", //
        "{{x->I*(-25.69046515733026)},{x->I*25.69046515733026}}");
    // x*(x^2+1)^2-7 expands to the irreducible quintic x^5+2*x^3+x-7, which has no radical form:
    // Solve answers with exact Root objects, NSolve (below) with numbers
    check("Solve(x*(x^2+1)^2==7,x)",
        "{{x->Root(-7+#1+2*#1^3+#1^5&,1,0)},{x->Root(-7+#1+2*#1^3+#1^5&,2,0)},{x->Root(-7+#1+\n"
            + "2*#1^3+#1^5&,3,0)},{x->Root(-7+#1+2*#1^3+#1^5&,4,0)},{x->Root(-7+#1+2*#1^3+#1^5&,\n"
            + "5,0)}}");
    // NSolve bypasses the Root objects entirely and orders its solutions by real, then imaginary
    // part
    checkNumeric("NSolve(x*(x^2+1)^2==7,x)",
        "{{x->-0.9784917834108959+I*(-1.0389327358561464)},{x->-0.9784917834108952+I*1.0389327358561464},{x->0.38213058392542093+I*(-1.6538990550344328)},{x->0.3821305839254209+I*1.6538990550344326},{x->1.1927223989709492}}");
    check("Solve(x^2==a^2,x)", "{{x->-a},{x->a}}");
    check("Solve(4*x^(-2)-1==0,x)", //
        "{{x->-2},{x->2}}");
    check("Solve((x^2-1)/(x-1)==0,x)", //
        "{{x->-1}}");

    check("Solve(x+5==a,x)", //
        "{{x->-5+a}}");
    check("Solve(x+5==10,x)", //
        "{{x->5}}");
    check("Solve(x^2==a,x)", //
        "{{x->-Sqrt(a)},{x->Sqrt(a)}}");
    check("Solve(x^2+b*c*x+3==0, x)", //
        "{{x->1/2*(-b*c-Sqrt(-12+b^2*c^2))},{x->1/2*(-b*c+Sqrt(-12+b^2*c^2))}}");
    check("Solve({x+2*y==10,3*x+y==20},{x,y})", //
        "{{x->6,y->2}}");
    check("Solve(x^2==0,{x,y,z})", //
        "{{x->0}}");
    check("Solve(x^2==0,x)", "{{x->0},{x->0}}");
    check("Solve(x^2==4,x)", "{{x->-2},{x->2}}");
    check("Solve({x^2==4,x+y==10},{x,y})", "{{x->-2,y->12},{x->2,y->8}}");

    check("Solve({x^2==4,x+y^2==6},{x,y})", //
        "{{x->-2,y->-2*Sqrt(2)},{x->-2,y->2*Sqrt(2)},{x->2,y->-2},{x->2,y->2}}");
    check("Solve({x^2==4,x+y^2==6,x+y^2+z^2==24},{x,y,z})", //
        "{{x->-2,y->-2*Sqrt(2),z->-3*Sqrt(2)},{x->-2,y->-2*Sqrt(2),z->3*Sqrt(2)},{x->-2,y->\n" //
            + "2*Sqrt(2),z->-3*Sqrt(2)},{x->-2,y->2*Sqrt(2),z->3*Sqrt(2)},{x->2,y->-2,z->-3*Sqrt(\n" //
            + "2)},{x->2,y->-2,z->3*Sqrt(2)},{x->2,y->2,z->-3*Sqrt(2)},{x->2,y->2,z->3*Sqrt(2)}}");
  }

  @Test
  public void testSolveMaxRoots() {
    check("Solve({x^2==4,x+y^2==6,x+y^2+z^2==24},{x,y,z},MaxRoots->2)", //
        "{{x->-2,y->-2*Sqrt(2),z->-3*Sqrt(2)},{x->-2,y->-2*Sqrt(2),z->3*Sqrt(2)}}");
  }

  @Test
  public void testSolveLinearEquations() {
    // https://github.com/asc-community/AngouriMath/issues/608
    check("Solve({2 * x1 * (-66) - 6 * x2 + 24 * x3 - 12 * x4 + 270 == 0,\n"//
        + "-6 * x1 - 2 * x2 * 74 - 8 * x3 + 4 * x4 - 440 == 0,\n"//
        + "24 * x1 - 8 * x2 - 2 * x3 * 59 - 16 * x4 - 190 == 0,\n"//
        + "-12 * x1 + 4 * x2 - 16 * x3 - 2 * x4 * 71 + 20 == 0},"//
        + "{x1,x2,x3,x4})", //
        "{{x1->2,x2->-3,x3->-1,x4->0}}");
  }

  @Test
  public void testSolveIssue731() {
    // issue #731
    // check("Eliminate(1-2*x+Sqrt(-15*x+4*x^2)==0,x)", //
    // "");
    check("Solve((4*x^2-15*x)^(1/2) - 2*x == -1, x)", //
        "{}");
  }

  @Test
  public void testSolveNumericMode() {
    check("Solve( 1.4==9-16.4*E^((-20.0*10^-6)/(18000*x)) , x)", //
        "{{x->1.44463*10^-9}}");
  }

  @Test
  public void testSolveIssue746() {
    // b==3 and the other equations without a are conditions on the parameters, which do not hold
    // for generic parameters
    check("Solve({a==b+c, b==3, c==d*e, d==3, e==5}, a)", //
        "{}");
    check("Solve({a==b+c, b==3, c==d*e, d==3, e==5}, {a,b,c,d,e})", //
        "{{a->18,b->3,c->15,d->3,e->5}}");
  }

  @Test
  public void testFactorQuadratic001() {
    check("Factor(4x^2+20x+16)", //
        "4*(1+x)*(4+x)");
  }

  @Test
  public void testSolveGenerateConditions() {
    check("Solve(ArcCos(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+Cos(b),(Re(b)==0&&Im(b)>=0)||0<Re(b)<Pi||(Re(b)==Pi&&Im(b)<=\n" //
            + "0))}}");
    check("Solve(ArcCot(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+Cot(b),(Re(b)==-Pi/2&&Im(b)<0)||(-Pi/2<Re(b)<Pi/2&&b!=\n" //
            + "0)||(Re(b)==Pi/2&&Im(b)>=0))}}");
    check("Solve(ArcSin(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+Sin(b),(Re(b)==-Pi/2&&Im(b)>=0)||-Pi/2<Re(b)<Pi/2||(Re(b)==Pi/\n" //
            + "2&&Im(b)<=0))}}");
    check("Solve(ArcTan(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+Tan(b),(Re(b)==-Pi/2&&Im(b)<0)||-Pi/2<Re(b)<Pi/2||(Re(b)==Pi/\n" //
            + "2&&Im(b)>0))}}");

    check("Solve(Log(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+E^b,-Pi<Im(b)&&Im(b)<=Pi)}}");
    check("Solve(Coth(2*a+3*x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-2/3*a+ArcCoth(b)/3+I*1/3*Pi*C(1),C(1)∈Integers)}}");

    check("Solve(Cos(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a-ArcCos(b)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-a+ArcCos(b)+\n"
            + "2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(a+x)==b, x, GenerateConditions->True)", //
        "{{x->ConditionalExpression(-a+Pi-ArcSin(b)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-a+ArcSin(b)+\n"
            + "2*Pi*C(1),C(1)∈Integers)}}");


    check("Solve(Sin(a+x)==b, x, GenerateConditions->False)", //
        "{{x->-a+ArcSin(b)}}");
  }


  @Test
  public void testHomogenization() {
    // WMA gives only {{x->0},{x->-Log(9)/(Log(2)+Log(3))}} here (it splits 6^x into
    // 2^x*3^x), but the families for 6^x == 1 on its own; Symja gives the families for both
    check("Solve(9*6^(2*x) - 10*6^x + 1 == 0, x)[[All, 1, 2, 1]]", //
        "{(I*2*Pi*C(1))/Log(6),(I*2*Pi*C(1)-Log(9))/Log(6)}");
    // a single power gives the family, as WMA's Solve(2^x == 60, x) does
    check("Solve( 10*(-6)^x + 1 == 0, x)[[All, 1, 2, 1]]", //
        "{(I*Pi+I*2*Pi*C(1)-Log(10))/(I*Pi+Log(6))}");
    check("Solve(Log(2, x)+4*Log(x, 2)==0,x)", //
        "{{x->1/2^(I*2)},{x->2^(I*2)}}");
  }

  @Test
  public void testCosSinHomogenization() {
    check("Solve(Cos(2*x)+3*Sin(x)-2==0, x, GenerateConditions->True) ", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveAnd() {
    check("Solve(x+1==0 && x<1, x)", //
        "{{x->-1}}");
    check("Solve(x+1==0 && x>1, x)", //
        "{}");
  }

  @Test
  public void testIssue822() {
    // a binomial in 1+x/100: the roots of unity times the real root, shifted
    check("Solve(60000*(1+(x/100))^15==82000, x)", //
        "{{x->-100-10*(-41/3)^(1/15)*10^(14/15)},{x->-100+10*(-10)^(14/15)*(41/3)^(1/15)},{x->-\n"
            + "100+10*10^(14/15)*(41/3)^(1/15)},{x->-100+10*(-1)^(2/15)*10^(14/15)*(41/3)^(1/15)},{x->-\n"
            + "100-10*(-1)^(1/5)*10^(14/15)*(41/3)^(1/15)},{x->-100+10*(-1)^(4/15)*10^(14/15)*(\n"
            + "41/3)^(1/15)},{x->-100-10*(-1)^(1/3)*10^(14/15)*(41/3)^(1/15)},{x->-100+10*(-1)^(\n"
            + "2/5)*10^(14/15)*(41/3)^(1/15)},{x->-100-10*(-1)^(7/15)*10^(14/15)*(41/3)^(1/15)},{x->-\n"
            + "100+10*(-1)^(8/15)*10^(14/15)*(41/3)^(1/15)},{x->-100-10*(-1)^(3/5)*10^(14/15)*(\n"
            + "41/3)^(1/15)},{x->-100+10*(-1)^(2/3)*10^(14/15)*(41/3)^(1/15)},{x->-100-10*(-1)^(\n"
            + "11/15)*10^(14/15)*(41/3)^(1/15)},{x->-100+10*(-1)^(4/5)*10^(14/15)*(41/3)^(1/15)},{x->-\n"
            + "100-10*(-1)^(13/15)*10^(14/15)*(41/3)^(1/15)}}");
  }

  // @Test
  // public void testSolveFindRoot() {
  // // multivariate FindRoot cases
  // check("Solve({2*x1+x2==E^(-x1), -x1+2*x2==E^(-x2)},{x1,x2})", //
  // "{x1->0.197594,x2->0.425514}");
  // check(
  // "Solve({Exp(-Exp(-(x1+x2)))-x2*(1+x1^2), x1*Cos(x2)+x2*Sin(x1)-0.5},{x1,x2})", //
  // "{x1->0.353247,x2->0.606082}");
  // check("Solve({Exp(x - 2) == y, y^2 == x}, {x,y})", //
  // "{x->0.019026,y->0.137935}");
  // check("Solve({y == E^x, x + y == 2}, {x,y})", //
  // "{x->0.442854,y->1.55715}");
  // check("Solve({Sin(x + y), Cos(x - y), x^2 + y^2 - z}, {x,y,z})", //
  // "{x->0.785398,y->-0.785398,z->1.2337}");
  // }

  @Test
  public void testSolveTrigs() {
    // \Leftrightarrow \sin x(2 \cos x-\sin x)=0 \Leftrightarrow\left[\begin{array} { l }
    // { \operatorname { s i n } x = 0 } \\
    // { \operatorname { t a n } x = 2 }
    // \end{array} \Leftrightarrow \left[\begin{array}{c}
    // x=k \pi \\
    // x=\arctan 2+k \pi
    // \end{array}\right.\right.
    // check("Solve[ sin(x)^(2)+sin(2*x)+2cos(x)^2==2, x] // ExpToTrig",
    // "");

    // \begin{aligned}
    // \Leftrightarrow 1-2 \sin ^2 x+3 \sin x-2=0 \Leftrightarrow 2 \sin ^2 x-3 \sin x+1=0 \\
    // \Leftrightarrow\left[\begin{array} { l }
    // { \operatorname { s i n } x = 1 } \\
    // { \operatorname { s i n } x = \frac { 1 } { 2 } }
    // \end{array} \Leftrightarrow \left[\begin{array}{l}
    // x=\frac{\pi}{2}+k 2 \pi \\
    // x=\frac{\pi}{6}+k 2 \pi, k \in \mathbb{Z} \\
    // x=\frac{5 \pi}{6}+k 2 \pi
    // \end{array}\right.\right.
    // \end{aligned}

    // TODO
    // check("Factor(Cos(2*x)+3*Sin(x)-2,Trig->True)",
    // "(1-Sin(x))*(-1+2*Sin(x))");

    check("Solve(cos(2*x)+3*sin(x)-2==0, x, GenerateConditions -> True)",
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers)},"
            + "{x->ConditionalExpression(Pi/\n2+2*Pi*C(1),C(1)∈Integers)},"
            + "{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");


    // \begin{aligned}
    // & \sqrt{3} \sin x+\cos x=\sqrt{2} \Leftrightarrow \frac{\sqrt{3}}{2} \sin x+\frac{1}{2} \cos
    // x=\frac{\sqrt{2}}{2} \\
    // & \Leftrightarrow \sin x \cos \frac{\pi}{6}+\cos x \sin \frac{\pi}{6}=\frac{\sqrt{2}}{2}
    // \Leftrightarrow \sin \left(x+\frac{\pi}{6}\right)=\sin \frac{\pi}{4} \\
    // & \Leftrightarrow\left[\begin{array} { c }
    // { x + \frac { \pi } { 6 } = \frac { \pi } { 4 } + k 2 \pi } \\
    // { x + \frac { \pi } { 6 } = \frac { 3 \pi } { 4 } + k 2 \pi }
    // \end{array} \Leftrightarrow \left[\begin{array}{l}
    // x=\frac{\pi}{12}+k 2 \pi \\
    // x=\frac{7 \pi}{12}+k 2 \pi
    // \end{array}, k \in \mathbb{Z}\right.\right.
    // \end{aligned}
    // check("Solve[ sqrt(3) * sin(x) + cos(x) == sqrt(2), x, GenerateConditions -> True]",
    // "");

    // \begin{aligned}
    // & \Leftrightarrow 2 \tan ^2 x+3 \tan x-5=0 \\
    // & \Leftrightarrow\left[\begin{array} { c }
    // { \operatorname { t a n } x = 1 } \\
    // { \operatorname { t a n } x = - \frac { 5 } { 2 } }
    // \end{array} \Leftrightarrow \left[\begin{array}{c}
    // x=\frac{\pi}{4}+k \pi \\
    // x=\arctan \left(-\frac{5}{2}\right)+k \pi
    // \end{array}, k \in \mathbb{Z}\right.\right.
    // \end{aligned}
    check(
        "Solve(2sin(x)^(2)+3*sin(x) * cos(x)-5cos(x)^(2) == 0, x, GenerateConditions -> True)// ExpToTrig // FullSimplify",
        "{{x->ConditionalExpression(Pi*(-3/4+2*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Pi*(\n" //
            + "1/4+2*C(1)),C(1)∈Integers)},{x->ConditionalExpression(-ArcTan(5/2)+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi-ArcTan(\n" //
            + "5/2)+2*Pi*C(1),C(1)∈Integers)}}");

    // \begin{aligned}
    // &\Leftrightarrow\left(3 \sin 3 x-4 \sin ^3 3 x\right)-\sqrt{3} \cos 9 x=1\\
    // &\Leftrightarrow \sin 9 x-\sqrt{3} \cos 9 x=1 \Leftrightarrow \sin \left(9
    // x-\frac{\pi}{3}\right)=\sin \frac{\pi}{6} \Leftrightarrow\left[\begin{array}{l}
    // x=\frac{\pi}{18}+k \frac{2 \pi}{9} \\
    // x=\frac{7 \pi}{54}+k \frac{2 \pi}{9}
    // \end{array}\right.
    // \end{aligned}
    // check("Solve[ 3*sin(3*x)-sqrt(3) * cos(9*x) == 1+4sin(3x)^(3), x, GenerateConditions ->
    // True]",
    // "");

    // \begin{aligned}
    // \text { (1) } & \Leftrightarrow \frac{\sin x}{\cos x}-\sin 2 x-\cos 2 x+4 \cos
    // x-\frac{2}{\cos x}=0 \\
    // & \Leftrightarrow \sin x-2 \sin x \cos ^2 x-\cos 2 x \cos x+2\left(2 \cos ^2 x-1\right)=0 \\
    // \Leftrightarrow & \sin x\left(1-2 \cos ^2 x\right)-\cos 2 x \cos x+2 \cos 2 x=0 \\
    // \Leftrightarrow & -\sin x \cos 2 x-\cos 2 x \cos x+2 \cos 2 x=0 \\
    // \Leftrightarrow & \cos 2 x(\sin x+\cos x-2)=0 \Leftrightarrow\left[\begin{array}{c}
    // \cos 2 x=0 \\
    // \sin x+\cos x=2(v n)
    // \end{array} \Leftrightarrow x=\frac{\pi}{4}+k \frac{\pi}{2}\right.
    // \end{aligned}
    // check("Solve[ tan(x)-sin(2*x)-cos(2*x)+2*(2*cos(x)-(1)/(cos(x))) == 0, x, GenerateConditions
    // -> True] //ExpToTrig//FullSimplify",
    // "{{x->ConditionalExpression(Pi*(-3/4+2*C(1)),C(1)∈Integers)}," +
    // "{x->ConditionalExpression(Pi*(-\n" + "1/4+2*C(1)),C(1)∈Integers)}," +
    // "{x->ConditionalExpression(Pi*(1/4+2*C(1)),C(1)∈Integers)}," +
    // "{x->ConditionalExpression(Pi*(\n" + "3/4+2*C(1)),C(1)∈Integers)}," +
    // "{x->ConditionalExpression(2*Pi*C(1)-I*Log(1+I-Sqrt(\n" + "I*4)/2),C(1)∈Integers)}," +
    // "{x->ConditionalExpression(2*Pi*C(1)-I*Log(1+I+Sqrt(I*4)/\n" + "2),C(1)∈Integers)}}");

    // \begin{aligned}
    // & \Leftrightarrow 6 \sin x \cos x-6 \cos x+2 \sin ^2 x-9 \sin x+7=0 \\
    // & \Leftrightarrow 6 \cos x(\sin x-1)+(\sin x-1)(2 \sin x-7)=0 \\
    // & \Leftrightarrow(\sin x-1)(6 \cos x+2 \sin x-7)=0 \\
    // & \Leftrightarrow\left[\begin{array}{c}
    // \sin x=1 \\
    // 6 \cos x+2 \sin x=7
    // \end{array} \Leftrightarrow x=\frac{\pi}{2}+k 2 \pi\right.
    // \end{aligned}
    // The second and third solutions were -ArcTan(3) and Pi-ArcTan(3), which do not solve this
    // equation at all: the left side less 8 is -13.64 and -0.36 there. They came of solving the
    // equation with the 8 left out. The two which replace them are the complex solutions of
    // 6*Cos(x) + 2*Sin(x) == 7, the factor the derivation below leaves, and they are exact.
    checkSolveLatex("9 \\sin x+6 \\cos x-3 \\sin 2 x+\\cos 2 x=8",
        "Cos(2*x)+6*Cos(x)+9*Sin(x)-3*Sin(2*x)==8",
        "{{x->ConditionalExpression(Pi*(1/2+2*C(1)),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "2*Pi*C(1)-I*Log(3/5+I*1/5),C(1)∈Integers)},{x->ConditionalExpression(2*Pi*C(1)-I*Log(\n" //
            + "3/2+I*1/2),C(1)∈Integers)}}");

    // Same again: -Pi/4 and 3*Pi/4 were not solutions of this equation -- the residual there is
    // 2.41 and -0.41 -- and the 0 and Pi/2 which replace them are. Pi/6 and 5*Pi/6 were right all
    // along and are unchanged.
    checkSolveLatex("\\sin 2 x-\\cos 2 x=3 \\sin x+\\cos x-2",
        "-Cos(2*x)+Sin(2*x)==-2+Cos(x)+3*Sin(x)",
        "{{x->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi*(\n" //
            + "1/6+2*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Pi*(1/2+2*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Pi*(\n" //
            + "5/6+2*C(1)),C(1)∈Integers)}}");

    // TODO: wrong parsed input
    // checkSolveLatex("1+\\cot 2 x=\\frac{1-\\cos 2 x}{\\sin ^2 2 x}",
    // "1+Cot(2*x)==(1-Cos(2*x))/(Sin(2*x)^2)",
    // "");

    // \begin{aligned}
    // & \left(^*\right) \Leftrightarrow 1+\cot 2 x=\frac{1-\cos 2 x}{1-\cos ^2 2 x} \Leftrightarrow
    // 1+\cot 2 x=\frac{1}{1+\cos 2 x} \Leftrightarrow 1+\frac{\cos 2 x}{\sin 2 x}=\frac{1}{1+\cos 2
    // x} \\
    // & \Leftrightarrow \sin 2 x(1+\cos 2 x)+\cos 2 x(1+\cos 2 x)=\sin 2 x \\
    // & \Leftrightarrow \sin 2 x \cos 2 x+\cos 2 x(1+\cos 2 x)=0 \Leftrightarrow \cos 2 x(\sin 2
    // x+\cos 2 x+1)=0 \\
    // & \Leftrightarrow\left[\begin{array}{c}
    // \cos 2 x=0 \\
    // \sin 2 x+\cos 2 x=-1
    // \end{array}\right. \\
    // & +\cos 2 x=0 \Leftrightarrow x=\frac{\pi}{4}+k \frac{\pi}{2} \\
    // & +\sin 2 x+\cos 2 x=-1 \Leftrightarrow \sin \left(2 x+\frac{\pi}{4}\right)=\sin
    // \left(-\frac{\pi}{4}\right) \Leftrightarrow\left[\begin{array}{l}
    // x=-\frac{\pi}{4}+k \pi \\
    // x=\frac{\pi}{2}+k \pi
    // \end{array}\right.
    // \end{aligned}
    // TODO: missing roots in unit circle x=\frac{\pi}{4}+k \frac{\pi}{2}
    // check("Solve[ 1+Cot(2*x)==(1-Cos(2*x))/(Sin(2*x)^2), x, GenerateConditions -> True]",
    // "{{x->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)}}");

    // TODO: wrong parsed input
    // checkSolveLatex("1+\\sin ^3 2 x+\\cos ^3 2 x=\\frac{1}{2} \\sin 4 x",
    // "1+Cos(2*x)^3+Sin(2*x)^3==1/2*x*Sin(4)",
    // "");

    // \begin{aligned}
    // \Leftrightarrow 2- & \sin 4 x+2(\sin 2 x+\cos 2 x)(1-\sin 2 x \cos 2 x)=0 \\
    // & \Leftrightarrow(2-\sin 4 x)+(\sin 2 x+\cos 2 x)(2-\sin 4 x)=0 \\
    // & \Leftrightarrow(2-\sin 4 x)(\sin 2 x+\cos 2 x+1)=0 \Leftrightarrow \sin 2 x+\cos 2 x=-1 \\
    // \Leftrightarrow & \sin \left(2 x+\frac{\pi}{4}\right)=-\frac{\sqrt{2}}{2}
    // \Leftrightarrow\left[\begin{array}{l}
    // x=-\frac{\pi}{4}+k \pi \\
    // x=\frac{\pi}{2}+k \pi
    // \end{array}\right.
    // \end{aligned}
    // TODO: Unable to solve
    // check("Solve[ 1+Cos(2*x)^3+Sin(2*x)^3==1/2*x*Sin(4), x, GenerateConditions -> True]",
    // "");

  }

  private void checkSolveLatex(String texInput, String expectedInfix, String expectedResult) {
    TeXParser teXParser = new TeXParser();
    IExpr equation = teXParser.parse(texInput);
    assertEquals(equation.toString(), expectedInfix);
    String input = "Solve[" + equation + ",x,GenerateConditions->True]//ExpToTrig//FullSimplify";
    check(input, expectedResult);
  }

  @Test
  public void testSolveReciprocal() {
    check("Solve(x+1/x==2, x)", //
        "{{x->1},{x->1}}");

  }

  @Test
  public void testSqrtSqrtSqrt() {
    // don't print `ifun` message:
    // Inverse functions are being used. Values may be lost for multivalued inverses.
    check("Solve(Sqrt(1+Sqrt(1+Sqrt(x)))==2,x)", //
        "{{x->64}}");
  }

  @Test
  public void testPowTwoX() {
    check("Solve(2^x-3*x-1==0,x)", //
        "{{x->0},{x->(-Log(2)-3*ProductLog(-1,-Log(2)/(3*2^(1/3))))/(3*Log(2))}}");
  }

  @Test
  public void testIsolateX1() {
    check(
        "Solve({x5==1,x0==7,x4==x3,x3==p2*x2+p4*x4,x2==p3*x3+p5*x5*x0,x1==p1*x2},{x0,x1,x2,x3,x4,x5})", //
        "{{x0->7,x1->(7*(-p1*p5+p1*p4*p5))/(-1+p2*p3+p4),x2->(7*(-p5+p4*p5))/(-1+p2*p3+p4),x3->(-\n7*p2*p5)/(-1+p2*p3+p4),x4->(-7*p2*p5)/(-1+p2*p3+p4),x5->1}}");
    check("Solve({x5==1,x4==x3,x3==p2*x2+p4*x4,x2==p3*x3+p5*x5,x1==p1*x2},{x1,x2,x3,x4,x5})", //
        "{{x1->(-p1*p5+p1*p4*p5)/(-1+p2*p3+p4),x2->(-p5+p4*p5)/(-1+p2*p3+p4),x3->(-p2*p5)/(-\n1+p2*p3+p4),x4->(-p2*p5)/(-1+p2*p3+p4),x5->1}}");
    check("Solve({x4==x3,x3==p2*x2+p4*x4,x2==p3*x3+p5,x1==p1*x2},{x1,x2,x3,x4})", //
        "{{x1->(-p1*p5+p1*p4*p5)/(-1+p2*p3+p4),x2->(-p5+p4*p5)/(-1+p2*p3+p4),x3->(-p2*p5)/(-\n1+p2*p3+p4),x4->(-p2*p5)/(-1+p2*p3+p4)}}");
  }

  @Test
  public void testWrongVariables() {
    check(
        "Solve({a1==a4,a2==a3,a3==a5,a4==a3*t62/(t62+t63)+a8*t63/(t62+t63),a5==0,a6==1,a7==0,a8==a9*t22,a9==a10},{a1,a2,a3,a4,a5,a6,a7,a8,a9,a10})", //
        "{{a10->(a1*(t62+t63))/(t22*t63),a2->0,a3->0,a4->a1,a5->0,a6->1,a7->0,a8->(a1*(t62+t63))/t63,a9->(a1*(t62+t63))/(t22*t63)}}");
    check(
        "Solve({x1==x4,x2==x3,x3==x5,x4==x3*t62/(t62+t63)+x8*t63/(t62+t63),x5==0,x6==1,x7==0,x8==x9*t22,x9==x10},{x1,x2,x3,x4,x5,x6,x7,x8,x9,x10})", //
        "{{x10->((t62+t63)*x1)/(t22*t63),x2->0,x3->0,x4->x1,x5->0,x6->1,x7->0,x8->((t62+t63)*x1)/t63,x9->((t62+t63)*x1)/(t22*t63)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSystemCannotBeSolved() {
    // Solve: The system cannot be solved with the methods available to Solve.
    check(
        "Solve({v1*Sin(b1)==u1*Sin(a1), v2*Sin(b2)==u2*Sin(a2), m1*v1*Cos(b1)+m2*v2*Cos(b2)==m1*u1*Cos(a1)+m2*u2*Cos(a2), v2*Cos(b2) - v1*Cos(b1) == e*(u1*Cos(a1) - u2*Cos(a2))}" //
            + ", {v1,v2,b1,b2})", //
        "Solve({v1*Sin(b1)==u1*Sin(a1),v2*Sin(b2)==u2*Sin(a2),m1*v1*Cos(b1)+m2*v2*Cos(b2)==m1*u1*Cos(a1)+m2*u2*Cos(a2),-v1*Cos(b1)+v2*Cos(b2)==e*(u1*Cos(a1)-u2*Cos(a2))},"
            + "{v1,v2,b1,b2})");
  }

  @Test
  public void testIssue897() {
    check("Solve(E^E^x == 1, x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(2)+Log(I*2*Pi*C(1)),C(2)∈Integers&&C(1)∈Integers)}}");
  }

  @Test
  public void testIssue898() {
    // the second real solution is x == 27: 3^27 == 27^9
    check("Solve(3^x-x^9==0, x)", //
        "{{x->(-9*ProductLog(-Log(3)/9))/Log(3)},{x->(-9*ProductLog(-1,-Log(3)/9))/Log(3)}}");
    check("N(Solve(3^x-x^9==0, x))", //
        "{{x->1.15082},{x->27.0}}");
  }

  @Test
  public void testIssue902() {
    check("Expand(x^2.5 + x^0.5-100 )", //
        "-100+Sqrt(x)+x^2.5");

    // with y == Sqrt(x) these are the roots of y^5+y == 100 in the right half plane
    check("Solve(100 == x^2.5 + x^0.5,x)", //
        "{{x->-5.05331+I*(-3.74609)},{x->-5.05331+I*3.74609},{x->6.24602}}");
    // Sqrt(x) + x^2.5 is never negative where it is real, so there are only complex roots
    check("Solve(-100 == x^2.5 + x^0.5,x)", //
        "{{x->1.9303+I*(-6.06096)},{x->1.9303+I*6.06096}}");
    check("Solve(-100 == x^2.5 + x^0.5,x,Reals)", //
        "{}");


    check("Solve(100==x^2.5,x)", //
        "{{x->6.30957}}");
    check("Solve(-100==x^2.5,x)", //
        "{{x->1.94977+I*6.00076}}");

    check("Solve(100==x^(5/2),x)", //
        "{{x->10^(4/5)}}");
    check("Solve(-100==x^(5/2),x)", //
        "{{x->(-1)^(2/5)*10^(4/5)}}");
  }



  @Test
  @Tag(TestTags.SLOW)
  public void testIssue914() {
    check("Length(Solve(5==35500*(1+x/4)^(4*7),x))", //
        "28");
    check("Max(Abs(35500*(1+x/4)^28-5 /. N(Solve(5==35500*(1+x/4)^(4*7),x),30)))<10^(-20)", //
        "True");
    check("Solve({A==20^300,A==26158/5},{A})", //
        "{}");
  }

  @Test
  public void testIssue916() {
    check("Solve(7^x-x==47, x)", //
        "{{x->-(47*Log(7)+ProductLog(-Log(7)/5243338316756303634461458718861951455543))/Log(\n" //
            + "7)},{x->-(47*Log(7)+ProductLog(-1,-Log(7)/\n" //
            + "5243338316756303634461458718861951455543))/Log(7)}}");
  }

  @Test
  public void testIssue918() {
    check("Sqrt(59049*Pi^4)", //
        "243*Pi^2");
    check("Solve({9==x/y, x==pi*y^4},{x,y})", //
        "{{x->(9*(-3)^(2/3))/Pi^(1/3),y->(-3)^(2/3)/Pi^(1/3)},{x->(9*3^(2/3))/Pi^(1/3),y->\n"
            + "3^(2/3)/Pi^(1/3)},{x->(-9*(-1)^(1/3)*3^(2/3))/Pi^(1/3),y->(-(-1)^(1/3)*3^(2/3))/Pi^(\n"
            + "1/3)}}");
    check("Solve({9==x/y, x==pi*y^4},{x,y}) //N", //
        "{{x->-6.39112+I*11.06974,y->-0.710124+I*1.22997},{x->12.78223,y->1.42025},{x->-6.39112+I*(-11.06974),y->-0.710124+I*(-1.22997)}}");
    check("Solve({x==Pi*y^2, 5==x/y}, {x,y})", //
        "{{x->25/Pi,y->5/Pi}}");
  }

  @Test
  public void testIssue919() {
    check(
        "Solve(x==Sqrt(9810/(2758454771764429/2251799813685248*2*6250796477692329/562949953421312)),x)", //
        "{{x->1125899906842624*Sqrt(1635/5747513123739563366932509455047)}}");
  }

  /** Over the reals a value with parameters gets the condition under which it is real. */
  @Test
  public void testRealsParametricSolutions() {
    // the parameters are real; a pole at a parameter value is a generic exception
    check("Solve(x==b^2, x, Reals)", //
        "{{x->b^2}}");
    check("Solve(x^2==b, x, Reals)", //
        "{{x->ConditionalExpression(-Sqrt(b),b>=0)},{x->ConditionalExpression(Sqrt(b),b>=\n"
            + "0)}}");
    check("Solve(x^2+1==b, x, Reals)", //
        "{{x->ConditionalExpression(Sqrt(-1+b),b>=1)},{x->ConditionalExpression(-Sqrt(-1+b),b>=\n"
            + "1)}}");
    check("Solve(x^2==-b^2-1, x, Reals)", //
        "{}");
    // the two real branches of an odd root are its real root
    check("Solve(x^3==b, x, Reals)", //
        "{{x->Surd(b,3)}}");
    check("Solve(x^5==b+1, x, Reals)", //
        "{{x->Surd(1+b,5)}}");
    check("Solve(b*x==2, x, Reals)", //
        "{{x->2/b}}");
    check("Solve(Exp(x)==b, x, Reals)", //
        "{{x->ConditionalExpression(Log(b),b>0)}}");
    check("Solve(Log(x)==b, x, Reals)", //
        "{{x->E^b}}");
    check("Solve(x+y==b && x-y==c, {x,y}, Reals)", //
        "{{x->1/2*(b+c),y->1/2*(b-c)}}");
    // radical equations: the condition includes the branch of the root
    check("Solve(Sqrt(x)==b, x, Reals)", //
        "{{x->ConditionalExpression(b^2,b>=0)}}");
    check("Solve(Sqrt(x+b)+Sqrt(x)==5, x, Reals)", //
        "{{x->ConditionalExpression(1/100*(625-50*b+b^2),b>=-25&&b<=25)}}");
    // a nested root of the parameter
    check("Solve(Sqrt(x)+2*x==b, x, Reals)", //
        "{{x->ConditionalExpression(1/8*(1+4*b-Sqrt(1+8*b)),b>=0)}}");
    check("Solve(x==I*b, x, Reals)", //
        "Solve(x==I*b,x,Reals)");
    check("Solve(Sin(x+I)==0, x, Reals)", //
        "Solve(I*Sinh(1-I*x)==0,x,Reals)");
  }

  @Test
  public void testModulusKeepsNumericFactors() {
    // 7*x==0 is no x==0 modulo 7
    check("Solve(7*x==0, x, Modulus->7)", //
        "{{x->0},{x->1},{x->2},{x->3},{x->4},{x->5},{x->6}}");
    // c + Sqrt(a) + Sqrt(b) == 0 is squared with symbolic a, b
    check("Solve(Sqrt(a+y^2)+Sqrt(b+y^2)==10,y)", //
        "{{y->-Sqrt(-a+(100+a-b)^2/400)},{y->Sqrt(-a+(100+a-b)^2/400)}}");
    // a constant free of the variable, symbolic or 0
    check("Solve(Sqrt(x+a)+Sqrt(x)==b, x)", //
        "{{x->(a^2-2*a*b^2+b^4)/(4*b^2)}}");
    check("Solve(Sqrt(x+1)-Sqrt(x)==c, x)", //
        "{{x->(1-2*c^2+c^4)/(4*c^2)}}");
    // the number on one side is moved and divided out before the solvers see the equation
    check("Solve(-Sqrt(-c)*c==1, c)", //
        "{{c->-1}}");
    check("Solve(-1-c*Sqrt(-c)==0, c)", //
        "{{c->-1}}");
  }

  @Test
  public void testIssue939() {
    check("Solve(8000 ==60*(x^3/32*Pi),x)", //
        "{{x->(8*(-5)^(2/3))/(3*Pi)^(1/3)},{x->(8*5^(2/3))/(3*Pi)^(1/3)},{x->(-8*(-1)^(1/\n"
            + "3)*5^(2/3))/(3*Pi)^(1/3)}}");
    check("Solve(8000/(x^3/32*Pi)==60,x)", //
        "{{x->(8*(-5)^(2/3))/(3*Pi)^(1/3)},{x->(8*5^(2/3))/(3*Pi)^(1/3)},{x->(-8*(-1)^(1/\n"
            + "3)*5^(2/3))/(3*Pi)^(1/3)}}");
  }

  @Test
  public void testIssue947() {
    // TODO
    // check("13000-534803/50*(1+6/125/360)^(360*m)", //
    // "");
    // check("Solve(13000==534803/50*(1+6/125/360)^(360*m),m)", //
    // "");
    check("Solve(13000*50/534803==(1+6/125/360)^(360*m),m)", //
        "{{m->ConditionalExpression((I*1/180*Pi*C(1))/Log(7501/7500)+Log(650000/534803)/(\n"
            + "360*Log(7501/7500)),C(1)∈Integers)}}");

    // message: Exponent is out of bounds for function Factor.
    check("Solve(2^(1250000/x) == 500, x)", //
        "{{x->ConditionalExpression(1/((I*1/625000*Pi*C(1))/Log(2)+Log(500)/(1250000*Log(\n"
            + "2))),C(1)∈Integers)}}");
  }

  @Test
  public void testIssue1019() {
    String evalString = "{th^4 - tw^4 -1.77*^-6*qw,\n" //
        + " tw^2 - t1^2 +2454*(tw - t1) - 0.2319 *qw,\n" //
        + " t1^4 - t2^4 +4.601*^6*(t1^2 - t2^2) + 1.129*^10*(t1 - t2) - 1.6229*^8 * qw,\n" //
        + " t2^2 - t3^2 + 2454 *(t2 -t3) -0.2319 *qw,\n" //
        + " tw -t3 -0.0549*qs,\n" //
        + " t3^4 - tb^4 -4.141*^5*(qs + qw),\n" //
        + " tb - tk -8.164*^-8*(qs +qw)} /. " //
        + "{th->2400.000000000453,tw->2399.9993912855166,t1->2385.212934513328,t2->708.4971515532554,t3->680.6456294208236,tb->320.04024139792955,tk->319.99999999963455,qw->461594.8472077818,qs->31317.919159643687}";
    System.out.println(evalString);
    check(evalString, //
        // the differences of the 17-digit numbers cost digits
        "{33659487.497,-1.544947365,22487008.043,-6.46884508953,2.549*10^-10,20731337.63694,4.876*10^-11}");


    check("th=2400;tk=320;" //
        + "FindRoot({th^4 - tw^4 -1.77*^-6*qw == 0,\n" //
        + " tw^2 - t1^2 +2454*(tw - t1) - 0.2319 *qw ==0,\n" //
        + " t1^4 - t2^4 +4.601*^6*(t1^2 - t2^2) + 1.129*^10*(t1 - t2) - 1.6229*^8 * qw == 0,\n" //
        + " t2^2 - t3^2 + 2454 *(t2 -t3) -0.2319 *qw ==0,\n" //
        + " tw -t3 -0.0549*qs == 0,\n" //
        + " t3^4 - tb^4 -4.141*^5*(qs + qw) == 0,\n" //
        + " tb - tk -8.164*^-8*(qs +qw) == 0}, " //
        + "{{tw,20000},{t1,1400},{t2,1200},{t3,1000},{tb,800},{qw,400000},{qs,30000}})", //
        "{tw->2400.0,t1->2385.213,t2->708.4835,t3->680.6299,tb->320.0402,qw->461596.8,qs->31318.22}");
    // the residuals of the root, small against equations of terms up to 10^13
    check("Chop({th^4 - tw^4 -1.77*^-6*qw,\n" //
        + " tw^2 - t1^2 +2454*(tw - t1) - 0.2319 *qw,\n" //
        + " t1^4 - t2^4 +4.601*^6*(t1^2 - t2^2) + 1.129*^10*(t1 - t2) - 1.6229*^8 * qw,\n" //
        + " t2^2 - t3^2 + 2454 *(t2 -t3) -0.2319 *qw,\n" //
        + " tw -t3 -0.0549*qs,\n" //
        + " t3^4 - tb^4 -4.141*^5*(qs + qw),\n" //
        + " tb - tk -8.164*^-8*(qs +qw)} /. " //
        + "FindRoot({th^4 - tw^4 -1.77*^-6*qw == 0,\n" //
        + " tw^2 - t1^2 +2454*(tw - t1) - 0.2319 *qw ==0,\n" //
        + " t1^4 - t2^4 +4.601*^6*(t1^2 - t2^2) + 1.129*^10*(t1 - t2) - 1.6229*^8 * qw == 0,\n" //
        + " t2^2 - t3^2 + 2454 *(t2 -t3) -0.2319 *qw ==0,\n" //
        + " tw -t3 -0.0549*qs == 0,\n" //
        + " t3^4 - tb^4 -4.141*^5*(qs + qw) == 0,\n" //
        + " tb - tk -8.164*^-8*(qs +qw) == 0}, " //
        + "{{tw,20000},{t1,1400},{t2,1200},{t3,1000},{tb,800},{qw,400000},{qs,30000}}), 0.1)", //
        "{0,0,0,0,0,0,0}");
    // (th = 2400, tw = 2000, t1 = 1400, t2 = 1200, t3 = 1000, tb = 800, tk = 320, qw = 400000, qs =
    // 30000



  }


  @Test
  public void testSolveBigExponent() {
    // message: Exponent is out of bounds for function Factor.
    check("Solve(40==5000000/E^(x/(2*1/10^6)),x)", //
        "{{x->ConditionalExpression(I*1/250000*Pi*C(1)+Log(125000)/500000,C(1)∈Integers)}}");
  }

  @Test
  public void testBigNSolve() {
    check(
        "NSolve({v1x==(((m1-m2)*u1*Cos(a1-Abs(a1-a2))+2*m2*u2*Cos(a2-Abs(a1-a2)))*Cos(Abs(a1-a2)))/(m1+m2)+u2*Cos(Abs(a1-a2))*Sin(a2-Abs(a1-a2)),v1y==u1*Cos(Abs(a1-a2))*Sin(a1-Abs(a1-a2))+(((m1-m2)*u1*Cos(a1-Abs(a1-a2))+\n" //
            + "2*m2*u2*Cos(a2-Abs(a1-a2)))*Sin(Abs(a1-a2)))/(m1+m2),v2x==((2*m1*u1*Cos(a1-Abs(a1-a2))+(-m1+m2)*u2*Cos(a2-Abs(a1-a2)))*Cos(Abs(a1-a2)))/(m1+m2)+u2*Cos(Abs(a1-a2))*Sin(a2-Abs(a1-a2)),v2y==u2*Cos(Abs(a1-a2))*Sin(a2-Abs(a1-a2))+((\n" //
            + "2*m1*u1*Cos(a1-Abs(a1-a2))+(-m1+m2)*u2*Cos(a2-Abs(a1-a2)))*Sin(Abs(a1-a2)))/(m1+m2),Tan(b1)==v1y/v1x,Tan(b2)==v2y/v2x,v1==Sqrt(v1x^\n" //
            + "2+v1y^2),v2==Sqrt(v2x^2+v2y^2),m1==1,m2==2,a1==Pi,a2==0,u1==3,u2==4},{m1,m2,v1x,v1y,v2x,v2y,v1,v2,a1,a2,b1,b2,u1,u2})", //
        // the rules in the order of the variables; v1==Sqrt(...) and v2==Sqrt(...) leave only the
        // non-negative values, the roots of the squared equations with v1<0 or v2<0 are dropped
        "{{m1->1.0,m2->2.0,v1x->6.33333,v1y->0.0,v2x->-0.666667,v2y->0.0,v1->6.33333,v2->0.666667,a1->3.14159,a2->0.0,b1->0.0,b2->0.0,u1->3.0,u2->4.0}}");
  }

  @Test
  public void testRootsSolve() {
    check("Solve(x^4-(y/z)^4==0,x)", //
        "{{x->y/z},{x->-y/z},{x->(-I*y)/z},{x->(I*y)/z}}");
    check("Solve(Power(x^(-4), -1/4) - Power((y/z)^(-4), -1/4)==0,x)", //
        "{{x->y/z},{x->-y/z},{x->(-I*y)/z},{x->(I*y)/z}}");
    check("Solve(Power(x^(-4), -1/4) - Power((y/(-z))^(-4), -1/4)==0,x)", //
        "{{x->y/z},{x->-y/z},{x->(-I*y)/z},{x->(I*y)/z}}");
    check("Solve(Power(x^(-4), -1/4) - Power(y^(-4), -1/4)==0,x)", //
        "{{x->-y},{x->-I*y},{x->I*y},{x->y}}");
    check("Solve(x^4-y^4==0,x)", //
        "{{x->-y},{x->-I*y},{x->I*y},{x->y}}");
    // TODO
    check("Solve(Power(x^(-4), -1/4) - Power(y^(-1/4), -1/4)==0,x)", //
        "{{x->-y^(1/16)},{x->y^(1/16)}}");
  }

  @Test
  public void testSolveConjugate() {
    check("InverseFunction(Conjugate)", //
        "Conjugate");
    check("Solve(z^3==z,z)", //
        "{{z->-1},{z->0},{z->1}}");
    // TODO get {{z->-1},{z->0},{z->-I},{z->I},{z -> 1}}
    check("Solve(z^3==Conjugate(z),z)", //
        "Solve(z^3==Conjugate(z),z)");
  }

  @Test
  public void testSolveLinearIntegers() {
    check("Solve(30*p+7*q==1,{p,q},Integers, MaxRoots->10)", //
        "{{p->-31,q->133},{p->-24,q->103},{p->-17,q->73},{p->-10,q->43},{p->-3,q->13},{p->\n" //
            + "4,q->-17},{p->11,q->-47},{p->18,q->-77},{p->25,q->-107},{p->32,q->-137}}");
    check("Solve(a+b+c==100,{a,b,c},Primes, MaxRoots->100)", //
        "{{a->2,b->19,c->79},{a->2,b->31,c->67},{a->2,b->37,c->61},{a->2,b->61,c->37},{a->\n" //
            + "2,b->67,c->31},{a->2,b->79,c->19},{a->19,b->2,c->79},{a->19,b->79,c->2},{a->31,b->\n" //
            + "2,c->67},{a->31,b->67,c->2},{a->37,b->2,c->61},{a->37,b->61,c->2},{a->61,b->2,c->\n" //
            + "37},{a->61,b->37,c->2},{a->67,b->2,c->31},{a->67,b->31,c->2},{a->79,b->2,c->19},{a->\n" //
            + "79,b->19,c->2}}");
  }

  @Test
  public void testSolveExp() {
    check("Solve(x-E^x==1, x)", //
        "{{x->1-ProductLog(-E)}}");
  }

  /** An equation in one exponential which is algebraic in it, with a radical. */
  @Test
  public void testSolveRadicalInExponential() {
    // u == E^(2*t): Sqrt(u^2+5*u) == 3*u
    check("Solve(Sqrt(E^(4*t)+5*E^(2*t))==3*E^(2*t), t)", //
        "{{t->ConditionalExpression(1/2*(I*2*Pi*C(1)-Log(8/5)),C(1)∈Integers)}}");
    check("Solve(Sqrt(E^(4*t)+5*E^(2*t))==3*E^(2*t), t, Reals)", //
        "{{t->-Log(8/5)/2}}");
    // squared out u == 1, which is not a root of the equation itself
    check("Solve(Sqrt(E^(2*t)+8)==-E^t-2, t)", //
        "{}");
    // u == 3^t == -1 is a root: Sqrt(1-1) == -1+1
    check("Solve(Sqrt(9^t+3^t)==3^t+1, t)", //
        "{{t->ConditionalExpression((I*Pi)/Log(3)+(I*2*Pi*C(1))/Log(3),C(1)∈Integers)}}");
    check("Solve(Sqrt(9^t+3^t)==3^t+1, t, Reals)", //
        "{}");
    // u == 4/(b-4) is a root only for some b, which a sampled zero test does not see
    check("Solve(Sqrt(E^(2*t)+b*E^t)==E^t+2, t)", //
        "Solve(Sqrt(b*E^t+E^(2*t))==2+E^t,t)");
  }

  @Test
  public void testSolveLog() {
    check("Solve(a*x^n+b*Log(c*x)+d==0, x)", //
        "{{x->((b*ProductLog((a*(1/(c*E^(d/b)))^n*n)/b))/(a*n))^(1/n)}}");
    check("Solve(x^a*Log(b*x)+c==0, x)", //
        "{{x->((-a*c)/ProductLog((-a*c)/(1/b)^a))^(1/a)}}");
    // x^c vanishes for no x without a condition on c
    check("Solve(x^c*Log(x)==0, x)", //
        "{{x->1}}");
    check("Solve(x^c*Log(x)==a, x)", //
        "{{x->((a*c)/ProductLog(a*c))^(1/c)}}");
    check("Solve(x*Log(x)==a, x)", //
        "{{x->a/ProductLog(a)}}");
  }

  @Test
  public void testSolveXPlusPi() {
    check("Solve(E^(x+Pi)==Pi^(x+E), x)", //
        "{{x->(-Pi+E*Log(Pi))/(1-Log(Pi))}}");
  }

  @Test
  public void testSolveMessage() {
    check("Solve(-4+3*x+x^2==0)", //
        "{{x->-4},{x->1}}");
    // Solve needs the equations to be written down:
    // Solve: -4+3*x+x^2 is not a quantified system of equations and inequalities.
    check("Solve(-4+3*x+x^2)", //
        "Solve(-4+3*x+x^2)");
    check("Solve({x+y-3,x-y-1},{x,y})", //
        "Solve({-3+x+y,-1+x-y},{x,y})");
    check("Solve(x,x)", //
        "Solve(x,x)");
  }

  @Test
  public void testSolveInverseMultivaluedArcSin() {
    check("Solve(Sin(x^2)==0,x)", //
        "{{x->ConditionalExpression(Sqrt(2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(\n" //
            + "2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(Pi+2*Pi*C(1)),C(\n" //
            + "1)∈Integers)},{x->ConditionalExpression(Sqrt(Pi+2*Pi*C(1)),C(1)∈Integers)}}");
    check("Solve(Sin(x^2)==0,x,GenerateConditions->False)", //
        "{{x->0}}");
  }

  @Test
  public void testSolveGithub1147() {
    // issue 1147
    check("Solve(-2*x*Sin(x^2)==0, x)", //
        "{{x->0},{x->ConditionalExpression(Sqrt(2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(\n" //
            + "2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(Pi+2*Pi*C(1)),C(\n" //
            + "1)∈Integers)},{x->ConditionalExpression(Sqrt(Pi+2*Pi*C(1)),C(1)∈Integers)}}");

  }

  @Test
  public void testSolveEquationWithConstraints() {
    check("NSolve({13+x^3==-7.853981633974483, x>=-10, x<=10}, x)", //
        "{{x->-2.75251}}");
    check("NSolve({13+x^3==-785/100, x>=-10, x<=10}, x)", //
        "{{x->-2.75234}}");
    check("Solve({13+x^3==-785/100, x>=-10, x<=10}, x)", //
        "{{x->-(417/5)^(1/3)/2^(2/3)}}");
  }


  @Test
  public void testSolveIssue1165() {
    // unsatisfiable interval intersection (1.3 < t <= 1.0 is empty) -> no solution
    check("Solve(t>1.3&&t>=0.0&&t<=1.0,{t})", //
        "{}");
    // unsatisfiable with exact integer bounds
    check("Solve(x>5&&x<2,{x})", //
        "{}");
    // unsatisfiable open boundary at the same point
    check("Solve(x>7&&x<7,x)", //
        "{}");
    // satisfiable pure-inequality systems are intentionally left unevaluated
    check("Solve({x<y,y>2},x)", //
        "Solve({x<y,y>2},x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveInverseErfc() {
    check("Solve(1/49*InverseErfc(x)^2 +1/21*InverseErfc(x) == 1/7, x)", //
        "{{x->Erfc(-7/6-Sqrt(301)/6)},{x->Erfc(-7/6+Sqrt(301)/6)}}");
    check("Solve(InverseErfc(x)^2 + InverseErfc(x) == 1, x)", //
        "{{x->Erfc(-1/2-Sqrt(5)/2)},{x->Erfc(-1/2+Sqrt(5)/2)}}");

  }

  @Test
  public void testQuarticSolve() {
    check("QuarticSolve(IntervalData(1+Sqrt(2)),1.5708)", //
        "{IntervalData({-0.650647,LessEqual,LessEqual,-0.650647})}");
    check("QuarticSolve(IntervalData(),-2-I*2,11/9223372036854775807)", //
        "{IntervalData()*(2+I*2+Sqrt(I*8+IntervalData())),IntervalData()*(2+I*2-Sqrt(I*8+IntervalData()))}");
  }

  @Test
  public void testCosSingularities() {
    check("Solve({Cos(x)==0},x)", //
        "{{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testCosSingularitiesConstraint() {
    // Solve: Inverse functions are being used. Values may be lost for multivalued inverses.
    // a periodic family above a bound keeps the bound as its condition
    check("Solve(Cos(x)==0&&x>0,x)", //
        "{{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression(Pi/\n" + //
        "2+2*Pi*C(1),C(1)∈Integers&&C(1)>=0)}}");

    check("Solve(Cos(x)==0&&(x>=2&&x<9||x>=10&&x<20),x)", //
        "{{x->3/2*Pi},{x->5/2*Pi},{x->7/2*Pi},{x->9/2*Pi},{x->11/2*Pi}}");

    check("Solve({Cos(x)==0,x>=2,x<9},x)", //
        "{{x->3/2*Pi},{x->5/2*Pi}}");
    // should be equivalent
    check("Solve(Cos(x)==0&&x>=2&&x<9,x)", //
        "{{x->3/2*Pi},{x->5/2*Pi}}");

    check("Solve({Cos(x)==0,x>2,x<14},x)", //
        "{{x->3/2*Pi},{x->5/2*Pi},{x->7/2*Pi}}");
  }

  @Test
  public void testIssue1298() {
    // see testIssue918
    check("Solve(9*y-Pi*y^4==0,y)", //
        "{{y->0},{y->(-3)^(2/3)/Pi^(1/3)},{y->3^(2/3)/Pi^(1/3)},{y->(-(-1)^(1/3)*3^(2/3))/Pi^(\n"
            + "1/3)}}");
    check("Solve({x==Pi*y^2,5==x/y},{x,y})", //
        "{{x->25/Pi,y->5/Pi}}");
  }

  @Test
  public void testIssue1300() {
    check("NMaxValue[Sin[x] - x^2 + 1, x]", //
        "1.23247");
    check("NSolve(Sin(x) == x^2 - 1,x)", //
        "{{x->-0.636733},{x->1.40962}}");
  }

  @Test
  public void testTripleRoot() {
    // Edge Case: (x - 2)^3 == 0
    // Expanded: x^3 - 6*x^2 + 12*x - 8 == 0
    // Both the discriminant and delta0 are exactly 0.
    check("Solve(x^3 - 6*x^2 + 12*x - 8 == 0, x)", //
        "{{x->2},{x->2},{x->2}}");
  }

  @Test
  public void testDoubleAndSimpleRoot() {
    // Edge Case: (x - 1)^2 * (x + 2) == 0
    // Expanded: x^3 - 3*x + 2 == 0
    // Discriminant is 0, but delta0 is NOT 0.
    // Triggers the branch that calculates a double root and a distinct simple root.
    check("Solve(x^3 - 3*x + 2 == 0, x)", //
        "{{x->-2},{x->1},{x->1}}");
  }

  @Test
  public void testThreeDistinctRealRoots() {
    // Edge Case: (x - 1)*(x - 2)*(x - 3) == 0
    // Expanded: x^3 - 6*x^2 + 11*x - 6 == 0
    // This is the "casus irreducibilis" where the cubic has 3 real roots,
    // but the formula requires passing through complex numbers.
    // The solver must correctly cancel the imaginary parts.
    check("Solve(x^3 - 6*x^2 + 11*x - 6 == 0, x)", //
        "{{x->1},{x->2},{x->3}}");
  }

  @Test
  public void testOneRealTwoComplexRoots() {
    // Edge Case: x^3 - 1 == 0
    // Tests the standard branch with delta3 in the denominator.
    // Should yield 1 and the two complex conjugate roots.
    check("Solve(x^3 - 1 == 0, x)", //
        "{{x->1},{x->-(-1)^(1/3)},{x->(-1)^(2/3)}}");
  }

  @Test
  public void testZeroResolventConjugateBranch() {
    // Edge Case: -Pi*x^3 + 9 == 0
    // This is the specific case where delta0 == 0 and delta1 < 0.
    // It tests the fix that prevents argDelta3 from evaluating to 0,
    // which would otherwise cause an Indeterminate division by zero.
    check("Solve(-Pi*x^3 + 9 == 0, x)", //
        "{{x->(-3)^(2/3)/Pi^(1/3)},{x->3^(2/3)/Pi^(1/3)},{x->(-(-1)^(1/3)*3^(2/3))/Pi^(1/\n"
            + "3)}}");
  }

  @Test
  public void testSolveDecompose() {
    // the product of the 3rd and the 6th cyclotomic polynomial: roots of unity
    check("Solve(x^4 + x^2 + 1 == 0, x)", //
        "{{x->-(-1)^(1/3)},{x->(-1)^(1/3)},{x->-(-1)^(2/3)},{x->(-1)^(2/3)}}");

    check("Solve(x^8+4*x^7+2*x^6-8*x^5-5*x^4+8*x^3+2*x^2-4*x+8==0, x)", //
        "{{x->1/2*(-1-Sqrt(5-4*(-7)^(1/4)))},{x->1/2*(-1+Sqrt(5-4*(-7)^(1/4)))},{x->1/2*(-\n"
            + "1-Sqrt(5+4*(-7)^(1/4)))},{x->1/2*(-1+Sqrt(5+4*(-7)^(1/4)))},{x->1/2*(-1-Sqrt(5-4*(-\n"
            + "1)^(3/4)*7^(1/4)))},{x->1/2*(-1+Sqrt(5-4*(-1)^(3/4)*7^(1/4)))},{x->1/2*(-1-Sqrt(\n"
            + "5+4*(-1)^(3/4)*7^(1/4)))},{x->1/2*(-1+Sqrt(5+4*(-1)^(3/4)*7^(1/4)))}}");
  }

  @Test
  public void testDegenerateCubicToQuadratic() {
    // Edge Case: a == 0
    // Equation: 0*x^3 + x^2 - 4 == 0
    // Tests the immediate fallback routing to quadraticSolve.
    check("Solve(0*x^3 + x^2 - 4 == 0, x)", //
        "{{x->-2},{x->2}}");
  }

  @Test
  public void testZeroConstantTerm() {
    // Edge Case: d == 0
    // Equation: x^3 - 4*x == 0
    // Tests the immediate fallback routing that factors out x=0
    // and solves the remaining quadratic a*x^2 + b*x + c == 0.
    check("Solve(x^3 - 4*x == 0, x)", //
        "{{x->-2},{x->0},{x->2}}");
  }

  @Test
  public void testBiquadraticZeroResolvent() {
    // Edge Case: Biquadratic equation (a*x^4 + c*x^2 + e == 0)
    // This causes the standard resolvent cubic to have a root at 0.
    // If the algorithm blindly divides by this root, it throws an exception or returns
    // Indeterminate.
    // Expected: {{x->-2}, {x->-1}, {x->1}, {x->2}}
    check("Solve(x^4 - 5*x^2 + 4 == 0, x)", //
        "{{x->-2},{x->-1},{x->1},{x->2}}");
  }

  @Test
  public void testRootMultiplicityFour() {
    // Edge Case: (x - 1)^4 == 0
    // Expanded: x^4 - 4*x^3 + 6*x^2 - 4*x + 1 == 0
    // The discriminant of the quartic and its resolvent cubic are both completely 0.
    check("Solve(x^4 - 4*x^3 + 6*x^2 - 4*x + 1 == 0, x)", //
        "{{x->1},{x->1},{x->1},{x->1}}");
  }

  @Test
  public void testTwoDoubleRoots() {
    // Edge Case: (x^2 - 2)^2 == 0
    // Expanded: x^4 - 4*x^2 + 4 == 0
    // Resolvent roots will collapse, requiring fallback to depressed quadratic handling.
    check("Solve(x^4 - 4*x^2 + 4 == 0, x)", //
        "{{x->-Sqrt(2)},{x->-Sqrt(2)},{x->Sqrt(2)},{x->Sqrt(2)}}");
  }

  @Test
  public void testNoExplicitVariableList() {
    check("Solve(x^2 - 1 == 0)", //
        "{{x->-1},{x->1}}");
  }

  @Test
  public void testEmptyVariableList() {
    // In case the specified variable list is empty, fall back to implicit search
    check("Solve(x^2 - 1 == 0,{})", //
        "{{x->-1},{x->1}}");
  }


  @Test
  public void testCasusIrreducibilisRealRoots() {
    // Edge Case: (x-1)*(x-2)*(x-3)*(x-4) == 0
    // Expanded: x^4 - 10*x^3 + 35*x^2 - 50*x + 24 == 0
    // Four distinct real roots force the resolvent cubic into complex arithmetic.
    // The solver must correctly cancel out the imaginary parts to return pure real roots.
    check("Solve(x^4 - 10*x^3 + 35*x^2 - 50*x + 24 == 0, x)", //
        "{{x->1},{x->2},{x->3},{x->4}}");
  }

  @Test
  public void testDepressedQuarticNoLinearTerm() {
    // Edge Case: x^4 + x^2 = 0
    // Roots are 0 (double root), I, and -I.
    // Checks if the solver correctly switches domains without throwing exceptions in the linear
    // branch.
    check("Solve(x^4 + x^2 == 0, x)", //
        "{{x->0},{x->0},{x->-I},{x->I}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testGoldenRatioRelatedRoots() {
    // Edge Case: x^4 - x^3 - x^2 - x + 1 == 0
    // This symmetric polynomial evaluates to expressions involving Sqrt(5).
    check("Solve(x^4 - x^3 - x^2 - x + 1 == 0, x)", //
        "{{x->1/4*(1+Sqrt(13)-2*Sqrt(-1/2+Sqrt(13)/2))},{x->1/2*(1/2*(1-Sqrt(13))-I*Sqrt(\n" //
            + "4-(1-Sqrt(13))^2/4))},{x->1/2*(1/2*(1-Sqrt(13))+I*Sqrt(4-(1-Sqrt(13))^2/4))},{x->\n" //
            + "1/2*(1/2*(1+Sqrt(13))+Sqrt(-4+(1+Sqrt(13))^2/4))}}");
  }

  @Test
  public void testSolveDSolve() {
    check("Solve({C(1)/E^(3/2*Pi)==0},{C(1)})", //
        "{{C(1)->0}}");
    check("Solve({-Sin(x)-3*z(x)+y'(x)==0,-1/5+y(x)+z(x)==0},{y'(x),z(x)})", //
        "{{y'(x)->1/5*(3+5*Sin(x)-15*y(x)),z(x)->1/5-y(x)}}");
  }


  @Test
  public void testSolveIssue1317() {
    check(
        "Solve({var0==ArcCos(Sqrt(700000^2+2*700000*6378000)/((700000+6378000)*Cos(-8258413328561117/18014398509481984)))/(884279719003555/281474976710656)},{var0})", //
        "{{var0->281474976710656/884279719003555*ArcCos(580/3539*Sqrt(7)*Sec(\n"
            + "8258413328561117/18014398509481984))}}");
  }

  @Test
  public void testSolveConstraints() {
    check("Solve({x + y==4, 1 <= x <= 3 && 0 <= y <= 2}, {x, y})", //
        "{{y->ConditionalExpression(4-x,x>=2&&x<=3)}}");
  }

  @Test
  public void testSolveIntegersRationalBounds() {
    // the relations are normalized to rational numbers: 2*x*Quotient(y,-3)==3 never holds
    check("Solve({2*x*Quotient(y,-3)==3, -6<=x<=6, -6<=y<=6}, {x,y}, Integers)", //
        "{}");
    // 27*x*y>=2 is x*y>=2/27
    check("Solve({27*x*y>=2, Abs(x)<=Mod(x,3)*x^3, -2<=x<=2, 0<=y<=1}, {x,y}, Integers)", //
        "{{x->1,y->1},{x->2,y->1}}");
    check("Solve({2*x^3>=-17, 3*x^3<20, x*y==x, y^2<=1}, {x,y}, Integers)", //
        "{{x->-2,y->1},{x->-1,y->1},{x->0,y->-1},{x->0,y->0},{x->0,y->1},{x->1,y->1}}");
  }

  @Test
  public void testSolveIntegersBooleanCombinations() {
    check("Solve((x^2==4||x^3==27) && x*y==6, {x,y}, Integers)", //
        "{{x->-2,y->-3},{x->2,y->3},{x->3,y->2}}");
    check("Solve(Xor(x^2==4,x^3==8) && x*y==6, {x,y}, Integers)", //
        "{{x->-2,y->-3}}");
    check("Solve(!(x^2>4) && x*y==6, {x,y}, Integers)", //
        "{{x->-2,y->-3},{x->-1,y->-6},{x->1,y->6},{x->2,y->3}}");
    check("Solve(Implies(x>0,y^2==x) && x*y==8, {x,y}, Integers)", //
        "{{x->-8,y->-1},{x->-4,y->-2},{x->-2,y->-4},{x->-1,y->-8},{x->4,y->2}}");
    // a bound inside a disjunction doesn't narrow the search
    check("Solve((x>3||y>3) && x*y==4 && x>0, {x,y}, Integers)", //
        "{{x->1,y->4},{x->4,y->1}}");
  }

  @Test
  public void testSolveIntegersConstantConditions() {
    // a condition which is True is no unknown
    check("Solve({x>=-2, x<=2, True, x^3>1}, {x}, Integers)", //
        "{{x->2}}");
    check("Solve({x>=-2, x<=2, x^3>1, 1>2}, {x}, Integers)", //
        "{}");
  }

  @Test
  public void testSolveChocoPropagator() {
    // ---------------------------------------------------------
    // IntUnaryOperator Propagator Tests
    // ---------------------------------------------------------

    // PrimeNu
    check("Solve(5*PrimeNu(n) == n^2 - 4 && 0 < n < 1000, n, Integers)", //
        "{{n->3}}");

    // PrimeOmega: 2 * PrimeOmega(n) == n - 2
    // n=6 => PrimeOmega(6)=2 => 2*2 == 6-2 (True)
    check("Solve(2*PrimeOmega(n) == n - 2 && 0 < n < 20, n, Integers)", //
        "{{n->6},{n->8}}");

    // EulerPhi: powers of 2 have the property 2 * EulerPhi(n) == n
    check("Solve(2*EulerPhi(n) == n && 0 < n < 10, n, Integers)", //
        "{{n->2},{n->4},{n->8}}");

    // Fibonacci: Fibonacci(n) == n - 1
    // True for n=2 (Fib=1), n=3 (Fib=2), n=4 (Fib=3)
    check("Solve(Fibonacci(n) == n - 1 && 0 < n < 10, n, Integers)", //
        "{{n->2},{n->3},{n->4}}");

    // PartitionsP: PartitionsP(n) == 7
    // True for n=5
    check("Solve(PartitionsP(n) == 7 && 0 < n < 10, n, Integers)", //
        "{{n->5}}");

    // ---------------------------------------------------------
    // IntBinaryOperator Propagator Tests
    // ---------------------------------------------------------

    // Binomial: n choose 2 == 10
    // n*(n-1)/2 = 10 => n=5
    check("Solve(Binomial(n, 2) == 10 && 0 < n < 10, n, Integers)", //
        "{{n->5}}");

    // DivisorSigma: perfect numbers (sum of divisors = 2*n)
    // First two perfect numbers are 6 and 28
    check("Solve(DivisorSigma(1, n) == 2*n && 0 < n < 30, n, Integers)", //
        "{{n->6},{n->28}}");

    // StirlingS2: StirlingS2(n, 2) == 15
    // Formula for k=2 is 2^(n-1) - 1 => 2^(n-1)-1 = 15 => n=5
    check("Solve(StirlingS2(n, 2) == 15 && 0 < n < 10, n, Integers)", //
        "{{n->5}}");

    // JacobiSymbol: JacobiSymbol(2, n) == -1
    // True for n = 3, 5 (mod 8)
    check("Solve(JacobiSymbol(2, n) == -1 && 0 < n < 10, n, Integers)", //
        "{{n->3},{n->5}}");

    // ---------------------------------------------------------
    // Compound Propagator Tests
    // ---------------------------------------------------------

    // MoebiusMu & PrimeNu combination
    // Numbers with exactly 2 distinct prime factors (PrimeNu=2) that are square-free (MoebiusMu=1)
    // Candidates < 15: 6 (2*3), 10 (2*5), 14 (2*7)
    check("Solve(MoebiusMu(n) == 1 && PrimeNu(n) == 2 && 0 < n < 15, n, Integers)", //
        "{{n->6},{n->10},{n->14}}");

    // EulerPhi & DivisorSigma combination
    // Numbers where EulerPhi(n) + DivisorSigma(0, n) == n
    // e.g., n=8 (phi(8)=4, sigma_0(8)=4, 4+4=8)
    check("Solve(EulerPhi(n) + DivisorSigma(0, n) == n && 0 < n < 15, n, Integers)", //
        "{{n->6},{n->8},{n->9}}");
  }

  @Test
  public void testSolveIssue1418() {
    check("Solve(1/4==(1/2)^(540/x), x)", //
        "{{x->ConditionalExpression(1/(1/270+(I*1/270*Pi*C(1))/Log(2)),C(1)∈Integers)}}");
  }

  @Test
  public void testSolveIssue1426() {
    check("Solve({3*Sqrt(x)+2*Sqrt(y)==16,2 Sqrt(x)-3*Sqrt(y)==-11},{x,y})", //
        "{{x->4,y->25}}");
  }

  @Test
  public void testRadicalSystem() {
    // variables occur only under radicals -> homogenize to a linear system, solve, back-substitute
    check("Solve({3*Sqrt(x)+2*Sqrt(y)==16, 2*Sqrt(x)-3*Sqrt(y)==-11},{x,y})", //
        "{{x->4,y->25}}");
    check("Solve({3*x^(1/2)+2*y^(1/2)==16, 2*x^(1/2)-3*y^(1/2)==-11},{x,y})", //
        "{{x->4,y->25}}");
    // cross-check must drop the principal-root-inconsistent branch (Sqrt(x)=-1 has no
    // non-negative principal solution)
    check("Solve({Sqrt(x)+Sqrt(y)==3, Sqrt(x)-Sqrt(y)==-5},{x,y})", //
        "{}");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  @Test
  public void testTrigSystemPhase1() {
    // kernel soln s=Sin(x)=1/2, t=Sin(y)=1 -> x=Pi/6 (& 5Pi/6), y=Pi/2
    check("Solve({3*Sin(x)+2*Sin(y)==7/2, 2*Sin(x)-3*Sin(y)==-2},{x,y})", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(2),C(2)∈Integers)}}");
    // kernel soln Cos(x)=1/2, Cos(y)=-1/2 -> x=Pi/3 (&-Pi/3), y=2Pi/3 (&-2Pi/3)
    check("Solve({Cos(x)+Cos(y)==0, Cos(x)-Cos(y)==1},{x,y})", //
        "{{x->ConditionalExpression(-Pi/3+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-\n" //
            + "2/3*Pi+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(-Pi/3+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(\n" //
            + "2/3*Pi+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-\n" //
            + "2/3*Pi+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(Pi/3+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(\n" //
            + "2/3*Pi+2*Pi*C(2),C(2)∈Integers)}}");
    // kernel soln Tan(x)=1, Tan(y)=-1 -> x=Pi/4, y=-Pi/4 (period Pi, one family each)
    check("Solve({Tan(x)+Tan(y)==0, 2*Tan(x)+Tan(y)==1},{x,y})", //
        "{{x->ConditionalExpression(Pi/4+Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-Pi/\n" //
            + "4+Pi*C(2),C(2)∈Integers)}}");
    // mixed heads: Sin(x)=1/2, Cos(y)=1/2 -> x=Pi/6, y=Pi/3
    check("Solve({2*Sin(x)+2*Cos(y)==2, 4*Sin(x)-2*Cos(y)==1},{x,y})", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-Pi/\n" //
            + "3+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "3+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-Pi/\n" //
            + "3+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "3+2*Pi*C(2),C(2)∈Integers)}}");
    // three variables: Sin(x)=1/2, Sin(y)=1, Sin(z)=-1/2 -> x=Pi/6, y=Pi/2, z=-Pi/6
    check(
        "Solve({Sin(x)+Sin(y)+Sin(z)==1, Sin(x)-Sin(y)+Sin(z)==-1, Sin(x)+Sin(y)-Sin(z)==2},{x,y,z})", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(2),C(2)∈Integers),z->ConditionalExpression(-Pi/6+2*Pi*C(3),C(3)∈Integers)},{x->ConditionalExpression(Pi/\n" //
            + "6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/2+2*Pi*C(2),C(2)∈Integers),z->ConditionalExpression(\n" //
            + "7/6*Pi+2*Pi*C(3),C(3)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "2+2*Pi*C(2),C(2)∈Integers),z->ConditionalExpression(-Pi/6+2*Pi*C(3),C(3)∈Integers)},{x->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/2+2*Pi*C(2),C(2)∈Integers),z->ConditionalExpression(\n" //
            + "7/6*Pi+2*Pi*C(3),C(3)∈Integers)}}");
    // nonlinear in the kernels (product): double root Sin(x)=Sin(y)=1/2 -> x,y = Pi/6 (& 5Pi/6)
    check("Solve({Sin(x)*Sin(y)==1/4, Sin(x)+Sin(y)==1},{x,y})", //
        "{{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "6+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(Pi/\n" //
            + "6+2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(5/6*Pi+2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(2),C(2)∈Integers)}}");
  }

  @Test
  public void testHyperbolicSystemPhase1() {
    // Sinh(x)=3/4 -> x=Log(2); Sinh(y)=4/3 -> y=Log(3) (ArcSinh[3/4]=Log2, ArcSinh[4/3]=Log3)
    check("Solve({4*Sinh(x)+3*Sinh(y)==7, 4*Sinh(x)-3*Sinh(y)==-1},{x,y})", //
        "{{x->ConditionalExpression(I*Pi-ArcSinh(3/4)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(I*Pi-ArcSinh(\n" //
            + "4/3)+I*2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(I*Pi-ArcSinh(3/4)+I*2*Pi*C(\n" //
            + "1),C(1)∈Integers),y->ConditionalExpression(ArcSinh(4/3)+I*2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(ArcSinh(\n" //
            + "3/4)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(I*Pi-ArcSinh(4/3)+I*2*Pi*C(\n" //
            + "2),C(2)∈Integers)},{x->ConditionalExpression(ArcSinh(3/4)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(ArcSinh(\n" //
            + "4/3)+I*2*Pi*C(2),C(2)∈Integers)}}");
    // Cosh(x)=5/4 -> x=+-Log(2); Cosh(y)=5/3 -> y=+-Log(3) (Cosh even -> +- branches)
    check("Solve({4*Cosh(x)+4*Cosh(y)==17, 4*Cosh(x)-4*Cosh(y)==7},{x,y})", //
        "{{x->ConditionalExpression(-ArcCosh(3)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-ArcCosh(\n" //
            + "5/4)+I*2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(-ArcCosh(3)+I*2*Pi*C(\n" //
            + "1),C(1)∈Integers),y->ConditionalExpression(ArcCosh(5/4)+I*2*Pi*C(2),C(2)∈Integers)},{x->ConditionalExpression(ArcCosh(\n" //
            + "3)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(-ArcCosh(5/4)+I*2*Pi*C(2),C(\n" //
            + "2)∈Integers)},{x->ConditionalExpression(ArcCosh(3)+I*2*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(ArcCosh(\n" //
            + "5/4)+I*2*Pi*C(2),C(2)∈Integers)}}");
    // Tanh(x)=3/5 -> x=Log(2); Tanh(y)=4/5 -> y=Log(3) (ArcTanh[3/5]=Log2, ArcTanh[4/5]=Log3)
    check("Solve({5*Tanh(x)+5*Tanh(y)==7, 5*Tanh(x)-5*Tanh(y)==-1},{x,y})", //
        "{{x->ConditionalExpression(ArcTanh(3/5)+I*Pi*C(1),C(1)∈Integers),y->ConditionalExpression(ArcTanh(\n" //
            + "4/5)+I*Pi*C(2),C(2)∈Integers)}}");
  }

  @Test
  public void testGeneratedConstantsOfSeveralUnknowns() {
    // the families of two unknowns are independent of each other
    check("Solve(Tan(x)==2&&E^y==7,{x,y})", //
        "{{x->ConditionalExpression(ArcTan(2)+Pi*C(1),C(1)∈Integers),y->ConditionalExpression(\n"
            + "I*2*Pi*C(2)+Log(7),C(2)∈Integers)}}");
    check("Solve({E^u==4,E^v==9,E^w==11},{u,v,w})/.ConditionalExpression(a_,_):>a", //
        "{{u->I*2*Pi*C(1)+Log(4),v->I*2*Pi*C(2)+Log(9),w->I*2*Pi*C(3)+Log(11)}}");
    // a value which follows from another one keeps its constant
    check("Solve({Tan(x)==2,y==3*x},{x,y})/.ConditionalExpression(a_,_):>a", //
        "{{x->ArcTan(2)+Pi*C(1),y->3*ArcTan(2)+3*Pi*C(1)}}");
    check("SolveValues({Tan(x)==2,Tan(y)==5},{y,x})/.ConditionalExpression(a_,_):>a", //
        "{{ArcTan(5)+Pi*C(1),ArcTan(2)+Pi*C(2)}}");
    check("Reduce(Tan(x)==2&&Tan(y)==5,{x,y},Reals)//FreeQ(#,C(2))&", //
        "False");
  }

  @Test
  public void testFamilyInsertedInOtherEquations() {
    check("Solve({E^x==5,E^y==x},{x,y})", //
        "{{x->ConditionalExpression(I*2*Pi*C(1)+Log(5),C(1)∈Integers),y->ConditionalExpression(\n"
            + "I*2*Pi*C(2)+Log(I*2*Pi*C(1)+Log(5)),C(1)∈Integers&&C(2)∈Integers)}}");
    // E^x has one value for the whole family
    check("Solve({E^x==5,y==E^(2*x)+1},{x,y})", //
        "{{x->ConditionalExpression(I*2*Pi*C(1)+Log(5),C(1)∈Integers),y->26}}");
    check("SolveValues({E^x==5,y^2==x+2},{x,y})[[All,2,1]]", //
        "{-Sqrt(2+I*2*Pi*C(1)+Log(5)),Sqrt(2+I*2*Pi*C(1)+Log(5))}");
    // all values of x, not only ArcTan(4)
    check("Solve({Tan(x)==4,E^y==x},{x,y})/.ConditionalExpression(a_,_):>a", //
        "{{x->ArcTan(4)+Pi*C(1),y->I*2*Pi*C(2)+Log(ArcTan(4)+Pi*C(1))}}");
  }

  @Test
  public void testIntegersWithParameters() {
    check("SolveValues(3*x+5*y==c,{x,y},Integers)[[1,All,1]]", //
        "{2*C(1)+5*C(2),-C(1)-3*C(2)}");
    check("SolveValues(3*x+5*y==c,{x,y},Integers)[[1,1,2]]", //
        "(C(1)|C(2))∈Integers&&c==C(1)");
    check("SolveValues(3*x+5*y==C(1),{x,y},Integers)[[1,1]]", //
        "ConditionalExpression(2*C(2)+5*C(3),(C(2)|C(3))∈Integers&&C(1)==C(2))");
    check("Solve(3*x==2*c,x,Integers)", //
        "{{x->ConditionalExpression(2*C(1),C(1)∈Integers&&c==3*C(1))}}");
    // the left side is even for all integers
    check("Solve(4*x+6*y==2*c+1,{x,y},Integers)", //
        "{}");
    // not linear
    check("Solve(a*x==2,x,Integers)", //
        "Solve(a*x==2,x,Integers)");
  }

  @Test
  public void testGeneratedConstantsAvoidGivenOnes() {
    check("Solve(5*E^C(1)==20,C(1))", //
        "{{C(1)->ConditionalExpression(I*2*Pi*C(2)+Log(4),C(2)∈Integers)}}");
    check("Solve(Tan(x)==C(1)+C(3),x)", //
        "{{x->ConditionalExpression(ArcTan(C(1)+C(3))+Pi*C(2),C(2)∈Integers)}}");
    check("Solve(Tan(x)==C(4),x)", //
        "{{x->ConditionalExpression(ArcTan(C(4))+Pi*C(1),C(1)∈Integers)}}");
    check("Solve({Tan(x)==C(2),E^y==C(1)},{x,y})/.ConditionalExpression(a_,_):>a", //
        "{{x->ArcTan(C(2))+Pi*C(3),y->I*2*Pi*C(4)+Log(C(1))}}");
    check("Reduce(Tan(x)==C(1),x)//FreeQ(#,Element(C(1),_))&", //
        "True");
  }

  @Test
  public void testGeneratedParametersOption() {
    check("Solve(E^x==9,x,GeneratedParameters->k)", //
        "{{x->ConditionalExpression(I*2*Pi*k(1)+Log(9),k(1)∈Integers)}}");
    check("Solve(Tan(k(1))==4,k(1),GeneratedParameters->k)", //
        "{{k(1)->ConditionalExpression(ArcTan(4)+Pi*k(2),k(2)∈Integers)}}");
    check("SolveValues(4*x+7*y==2,{x,y},Integers,GeneratedParameters->k)//FreeQ(#,C)&", //
        "True");
  }

  @Test
  public void testInverseFunctionsOfSums() {
    check("Solve({Tan(x+3*y)==2,x-y==4},{x,y})/.ConditionalExpression(a_,_):>a", //
        "{{x->3+ArcTan(2)/4+1/4*Pi*C(1),y->-1+ArcTan(2)/4+1/4*Pi*C(1)}}");
    // both branches of the inverse sine
    check("Solve({Sin(x+y)==1/3,x-y==2},{x,y})//Length", //
        "2");
    check("Solve({Log(x+y)==3,x-y==0},{x,y})", //
        "{{x->E^3/2,y->E^3/2}}");
  }

  @Test
  public void testCompoundParametersOverReals() {
    check("Solve(E^(2*x)==g(1),x,Reals)", //
        "{{x->ConditionalExpression(Log(g(1))/2,g(1)>0)}}");
    check("Solve(E^x==g(1)+p0,x,Reals)", //
        "{{x->ConditionalExpression(Log(p0+g(1)),p0>-g(1))}}");
    check("Solve(x^2==5*C(1),x,Reals)", //
        "{{x->ConditionalExpression(-Sqrt(5)*Sqrt(C(1)),C(1)>=0)},{x->ConditionalExpression(Sqrt(\n"
            + "5)*Sqrt(C(1)),C(1)>=0)}}");
    check("Reduce(3^x==C(1),x,Reals)//FreeQ(#,DirectedInfinity)&", //
        "True");
  }

  @Test
  public void testBoundVariablesOverReals() {
    // g(t) isn't one value where t is bound
    check("Solve(Integrate(g(t),{t,0,x})==5,x,Reals)", //
        "Solve(Integrate(g(t),{t,0,x})==5,x,Reals)");
    check("Solve(x==4*Sum(g(k),{k,1,n}),x,Reals)//FreeQ(#,Sum)&", //
        "False");
    check("Solve(x==g(t)+Limit(g(t),t->0),x,Reals)//FreeQ(#,Limit)&", //
        "False");
  }

  @Test
  public void testEliminatedVariableStaysInTheAnswer() {
    // Eliminating C(1) from the first equation leaves a two by two system, which Cramer's rule
    // answers. The rule for the variable eliminated on the way there belongs in the answer with
    // the other two; it used to be left out, so a variable which had been solved was reported as
    // unsolved -- and a fourth order initial value problem was refused because of it.
    check("Solve({C(1)==0, 2*C(2)+C(3)==0, -8*C(2)-12*C(3)==1}, {C(1),C(2),C(3)})", //
        "{{C(1)->0,C(2)->1/16,C(3)->-1/8}}");
    check(
        "Solve({C(1)==0, 2*C(2)+C(3)==0, -4*C(1)+4*C(4)==0, -8*C(2)-12*C(3)==1}, "
            + "{C(1),C(2),C(3),C(4)})", //
        "{{C(1)->0,C(2)->1/16,C(3)->-1/8,C(4)->0}}");
    // a three by three remainder, the other size Cramer's rule is used for
    check(
        "Solve({C(1)==0, C(2)+C(3)+C(4)==1, C(2)-C(3)==0, C(3)+2*C(4)==3}, "
            + "{C(1),C(2),C(3),C(4)})", //
        "{{C(1)->0,C(2)->-1/3,C(3)->-1/3,C(4)->5/3}}");
    // the same shape in plain symbols, and systems which were always answered in full
    check("Solve({a==2, 2*b+c==0, -8*b-12*c==1}, {a,b,c})", //
        "{{a->2,b->1/16,c->-1/8}}");
    check("Solve({x+y+z==6, x-y==0, z-2*x==0}, {x,y,z})", //
        "{{x->3/2,y->3/2,z->3}}");
    check("Solve({x+y==1, x-y==0}, {x,y})", //
        "{{x->1/2,y->1/2}}");
  }

  @Test
  public void testMixedRadicalTrigPhase2() {
    // Sqrt(x)=2 -> x=4 (single); Sin(y)=1/2 -> y=Pi/6 family
    check("Solve({3*Sqrt(x)+2*Sin(y)==7, 2*Sqrt(x)-2*Sin(y)==3},{x,y})", //
        "{{x->4,y->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->4,y->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    // Sqrt(x)=3 -> x=9; Cosh(y)=5/4 -> y=+-Log(2)
    check("Solve({4*Sqrt(x)+4*Cosh(y)==17, 4*Sqrt(x)-4*Cosh(y)==7},{x,y})", //
        "{{x->9,y->ConditionalExpression(-ArcCosh(5/4)+I*2*Pi*C(1),C(1)∈Integers)},{x->9,y->ConditionalExpression(ArcCosh(\n" //
            + "5/4)+I*2*Pi*C(1),C(1)∈Integers)}}");
    // 3-var mixed: Sqrt(x)=1 -> x=1, Sqrt(y)=2 -> y=4, Sin(z)=1 -> z=Pi/2
    check(
        "Solve({Sqrt(x)+Sqrt(y)+Sin(z)==4, Sqrt(x)-Sqrt(y)+Sin(z)==0,Sqrt(x)+Sqrt(y)-Sin(z)==2},{x,y,z})", //
        "{{x->1,y->4,z->ConditionalExpression(Pi/2+2*Pi*C(1),C(1)∈Integers)}}");
    // cube root mixed: x^(1/3)=2 -> x=8; Sin(y)=1/2 -> y=Pi/6 family
    check("Solve({x^(1/3)+2*Sin(y)==3, x^(1/3)-2*Sin(y)==1},{x,y})", //
        "{{x->8,y->ConditionalExpression(Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->8,y->ConditionalExpression(\n" //
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    // x^(1/2) form (not Sqrt) + Tanh: Sqrt(x)=2 -> x=4; Tanh(y)=3/5 -> y=Log(2)
    check("Solve({x^(1/2)+Tanh(y)==13/5, x^(1/2)-Tanh(y)==7/5},{x,y})", //
        "{{x->4,y->ConditionalExpression(ArcTanh(3/5)+I*Pi*C(1),C(1)∈Integers)}}");
  }

  /**
   * A root of the numerator where the equation is undefined isn't a solution (sympy #7870); an
   * equation which cancels to an identity is solved by everything.
   */
  @Test
  public void testSolveUndefinedRoots() {
    // WMA keeps x->0, because 0/-Infinity is 0
    check("Solve(x/Log(x)==0,x)", //
        "{{x->0}}");
    check("Solve(x/Exp(1/x)==0,x)", //
        "{}");
    check("Solve(x/Sin(x)==0,x)", //
        "{}");
    check("Solve(x*(x-1)*Csc(x)==0,x)", //
        "{{x->1}}");
    // without the message "Infinite expression 1/0"
    check("{}", //
        "{}");
    check("Solve(Sech(x)==0,x)", //
        "{}");
    check("Solve(x/(x-2)==0,x)", //
        "{{x->0}}");
    check("Solve((x^2-1)/(x-1)-x-1==0,x)", //
        "{{}}");
    check("Solve({(x^2-1)/(x-1)-x-1==0, y-1==0},{x,y})", //
        "{{y->1}}");
  }

  /** A periodic family of real solutions belongs to the Reals domain. */
  @Test
  public void testSolveRealsPeriodic() {
    check("Solve(Cos(x)==0, x, Reals)[[2]]", //
        "{x->ConditionalExpression(Pi/2+2*Pi*C(1),C(1)∈Integers)}");
    check("Length(Solve(Cos(x)==0, x, Reals))", //
        "2");
    check("Solve(Sin(x)==2, x, Reals)", //
        "{}");
    // the real member of a complex family; WMA: {{x->0},{x->0}} for Sinh
    check("Solve(Sinh(x)==0, x, Reals)", //
        "{{x->0}}");
    check("Solve(Cosh(x)==1, x, Reals)", //
        "{{x->0},{x->0}}");
    check("Solve(Tanh(x)==0, x, Reals)", //
        "{{x->0}}");
  }

  /**
   * An equation which repeats another one, or is a multiple of it, changes nothing about the
   * solutions. Three places read such a system as one without a solution.
   */
  @Test
  public void testSolveRepeatedEquations() {
    // The two by two and three by three systems went through Cramer's rule, where a determinant
    // of zero was taken for "no solution". With symbols for variables the Groebner basis had
    // removed the repeated equation before; with C(1), f(1) or a transcendental coefficient it
    // had not.
    check("Solve({C(1)+3*C(2)==5, C(1)+3*C(2)==5},{C(1),C(2)})", //
        "{{C(2)->1/3*(5-C(1))}}");
    check("Solve({C(1)+3*C(2)==5, 2*C(1)+6*C(2)==10},{C(1),C(2)})", //
        "{{C(2)->1/3*(5-C(1))}}");
    check("Solve({g(1)-g(2)==4, g(1)-g(2)==4},{g(1),g(2)})", //
        "{{g(2)->-4+g(1)}}");
    check("Solve({u+v==Cos(2), u+v==Cos(2)},{u,v})", //
        "{{v->-u+Cos(2)}}");
    check("Solve({u+v+w==7, u+v+w==7},{u,v})", //
        "{{v->7-u-w}}");
    check("Solve({C(1)+C(2)+C(3)==4, C(1)+C(2)+C(3)==4, C(1)-C(3)==0},{C(1),C(2),C(3)})", //
        "{{C(2)->2*(2-C(1)),C(3)->C(1)}}");
    check(
        "Solve({C(1)+C(2)+C(3)==4, 2*C(1)+2*C(2)+2*C(3)==8, 3*C(1)+3*C(2)+3*C(3)==12},"
            + "{C(1),C(2),C(3)})", //
        "{{C(3)->4-C(1)-C(2)}}");
    // a determinant of zero and no solution
    check("Solve({C(1)+3*C(2)==5, C(1)+3*C(2)==6},{C(1),C(2)})", //
        "{}");
    check("Solve({C(1)+C(2)+C(3)==4, C(1)+C(2)+C(3)==4, C(1)+C(2)+C(3)==5},{C(1),C(2),C(3)})", //
        "{}");
    // a determinant which is not zero, as before
    check("Solve({C(1)+3*C(2)==5, C(1)-C(2)==1},{C(1),C(2)})", //
        "{{C(1)->2,C(2)->1}}");

    // One variable: the solution of the first equation was dropped when the equations after it
    // held identically, because there was no sub-result to attach it to.
    check("Solve({u+3*v==5, u+3*v==5}, u)", //
        "{{u->5-3*v}}");
    check("Solve({u+3*v==5, 2*u+6*v==10}, v)", //
        "{{v->1/3*(5-u)}}");
    check("Solve({u==3, u==3},{u,v})", //
        "{{u->3}}");
    check("Solve({u^2==9, u^2==9}, u)", //
        "{{u->-3},{u->3}}");
    check("Solve({u+3*v==5, u+3*v==6}, u)", //
        "{}");
    check("Solve({u^2==9, u==3}, u)", //
        "{{u->3}}");
    check("Solve({u^2==9, u==4}, u)", //
        "{}");

    // Not linear: two equations for two variables, and still the underdetermined system that
    // one of them is.
    check("Solve({x^3+y==5, x^3+y==5},{x,y})", //
        "{{y->5-x^3}}");
    check("Solve({x^3+y==5, 3*x^3+3*y==15},{x,y})", //
        "{{y->5-x^3}}");
    check("Solve({x*y==3, x*y==3},{x,y})", //
        "{{y->3/x}}");
    check("Solve({x^3+y==5, x^3+y==5}, y)", //
        "{{y->5-x^3}}");
    // a third equation which is not a repetition still counts
    check("Solve({x+y==6, x+y==6, x-y==0},{x,y})", //
        "{{x->3,y->3}}");
  }

  @Test
  public void testSolveRadicalWithCompoundRightSide() {
    // u/Sqrt(v) == c was solved for a right side of one symbol only: with a sum there the
    // equation arrives as three terms, and the method which clears the radical took two.
    check("Solve(z/Sqrt(4+z^2) == p, z)", //
        "{{z->(-I*2*p)/Sqrt(-1+p^2)},{z->(I*2*p)/Sqrt(-1+p^2)}}");
    check("Solve(z/Sqrt(4+z^2) == p+q, z)", //
        "{{z->(-I*2*(p+q))/Sqrt(-1+(p+q)^2)},{z->(I*2*(p+q))/Sqrt(-1+(p+q)^2)}}");
    check("Solve(t - z/Sqrt(4+z^2) == p, z)", //
        "{{z->(-I*2*(-p+t))/Sqrt(-1+(-p+t)^2)},{z->(I*2*(-p+t))/Sqrt(-1+(-p+t)^2)}}");
    // one of the two is the root, the other the one squaring brought in
    check(
        "Sort(Chop(N((z/Sqrt(4+z^2) - p - q) /. Solve(z/Sqrt(4+z^2) == p+q, z) "
            + "/. {p -> 1/5, q -> 3/10})))", //
        "{-1.0,0}");
  }

  @Test
  public void testSolveLinearPlusLogOfLinear() {
    // p*z + q*Log(g*z + d) == rhs through u == g*z + d; the rule which answers with ProductLog
    // needs the logarithm of a multiple of the variable
    check("Solve(z + 3*Log(2 + z) == t, z)", //
        "{{z->-2+3*ProductLog(E^(1/3*(2+t))/3)}}");
    check("Solve(5*z - Log(4*z + 7) == t + 2, z)", //
        "{{z->1/20*(-35-4*ProductLog(-5/(4*E^(43/4+t))))}}");
    check("Chop(N((z + 3*Log(2 + z) - t) /. Solve(z + 3*Log(2 + z) == t, z)[[1]] /. t -> 5/2))", //
        "0");
    check(
        "Chop(N((5*z - Log(4*z + 7) - t - 2) /. Solve(5*z - Log(4*z + 7) == t + 2, z)[[1]] "
            + "/. t -> 3/2))", //
        "0");
    // the logarithm of a multiple of the variable, as before
    check("Solve(z + 3*Log(z) == t, z)", //
        "{{z->3*ProductLog(E^(t/3)/3)}}");
    // two different logarithms are not this shape
    check("Solve(z + Log(1 + z) + Log(2 + z) == t, z)", //
        "Solve(z+Log(1+z)+Log(2+z)==t,z)");
  }

  /**
   * The three real roots of a cubic are sums of cube roots of complex numbers, which are not
   * recognized as real: over the reals all of them were dropped, and with an inequality the
   * comparison of such a root with a number did not come back.
   */
  @Test
  public void testRealRootsWithoutRealRadicalForm() {
    check("Solve(t^3 - 4*t + 1 == 0, t, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,1,0)},{t->Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,\n0)}}");
    check("N(Solve(t^3 - 4*t + 1 == 0, t, Reals))", //
        "{{t->-2.11491},{t->0.254102},{t->1.86081}}");
    check("Solve(t^3 - 4*t + 1 == 0 && t > 0, t, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,0)}}");
    check("Solve(t^3 - 4*t + 1 == 0 && 0 < t < 1, t)", //
        "{{t->Root(1-4*#1+#1^3&,2,0)}}");
    check("Solve(t^3 - 4*t + 1 == 0 && t > 7, t, Reals)", //
        "{}");
    // roots with a real form in radicals keep it
    check("Solve(t^3 - 5 == 0, t, Reals)", //
        "{{t->5^(1/3)}}");
    check("Solve(t^4 - 6*t^2 + 7 == 0 && t > 0, t, Reals)", //
        "{{t->Sqrt(3-Sqrt(2))},{t->Sqrt(3+Sqrt(2))}}");
  }

  /**
   * The real roots of a polynomial whose coefficients are exact but not rational. The roots in
   * complex radicals were dropped, and a polynomial without roots in radicals wasn't solved.
   */
  @Test
  public void testRealRootsWithRealCoefficients() {
    check("Solve(t^3 - E*t + 1 == 0, t, Reals)", //
        "{{t->Root(1-E*#1+#1^3&,1,0)},{t->Root(1-E*#1+#1^3&,2,0)},{t->Root(1-E*#1+#1^3&,3,\n0)}}");
    check("N(Solve(t^3 - E*t + 1 == 0, t, Reals))", //
        "{{t->-1.80864},{t->0.389642},{t->1.419}}");
    check("N(t /. Solve(2*t^3 - 5*Sqrt(3)*t + 2 == 0, t, Reals))", //
        "{-2.18796,0.233895,1.95407}");
    check("N(t /. Solve(t^4 - Pi*t^2 + t/7 + 1 == 0, t, Reals))", //
        "{-1.69658,-0.571148,0.630224,1.6375}");
    check("Length(Solve(t^4 + Pi*t^2 + t/7 + 1 == 0, t, Reals))", //
        "0");
    // no roots in radicals
    check("Solve(t^5 - Sqrt(3)*t - 2 == 0, t, Reals)", //
        "{{t->Root(-2-Sqrt(3)*#1+#1^5&,1,0)}}");
    // with an inequality
    check("Solve(t^3 - E*t + 1 == 0 && t > 0, t)", //
        "{{t->Root(1-E*#1+#1^3&,2,0)},{t->Root(1-E*#1+#1^3&,3,0)}}");
    check("Solve(t^3 - E*t + 1 == 0 && t > 6, t, Reals)", //
        "{}");
    // two real roots near to each other, and a conjugate pair near to the real axis
    check("Length(Solve(t^3 - 3*t + 2 - E/10^11 == 0, t, Reals))", //
        "3");
    check("Length(Solve(t^3 - 3*t + 2 + E/10^11 == 0, t, Reals))", //
        "1");
    // one real root, whose radicals are real
    check("Length(Solve(t^3 + E*t + 1 == 0, t, Reals))", //
        "1");
  }

  /**
   * The real solutions of a system in which a variable has real values without real radicals. They
   * were not recognized as real and dropped, so that the system had no solution.
   */
  @Test
  public void testRealSolutionsOfSystem() {
    check("Solve({t^3 - 4*t + 1 == 0, u == 2*t - 1}, {t, u}, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,1,0),u->-1+2*Root(1-4*#1+#1^3&,1,0)},{t->Root(1-4*#1+#1^3&,\n"
            + "2,0),u->-1+2*Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,0),u->-1+2*Root(1-4*#1+#1^\n"
            + "3&,3,0)}}");
    check("N({t, u} /. Solve({t^3 - 4*t + 1 == 0, u == 2*t - 1}, {t, u}, Reals))", //
        "{{-2.11491,-5.22982},{0.254102,-0.491797},{1.86081,2.72161}}");
    // coefficients which aren't rational
    check("N({t, u} /. Solve({t^3 - E*t + 1 == 0, u == t + 2}, {t, u}, Reals))", //
        "{{-1.80864,0.191359},{0.389642,2.38964},{1.419,3.419}}");
    // the equation of the second variable has a Root object as coefficient
    check("Length(Solve({t^3 - 4*t + 1 == 0, u^3 - 5*u + t == 0}, {t, u}, Reals))", //
        "9");
    check("N({t, u, v} /. Solve({t^3 - 4*t + 1 == 0, u == t + 2, v == t*u}, {t, u, v}, Reals))", //
        "{{-2.11491,-0.114908,0.243019},{0.254102,2.2541,0.572771},{1.86081,3.86081,7.18421}}");
    check("N({t, u} /. Solve({t*u == 1, t + u^2 == 4}, {t, u}, Reals))", //
        "{{-0.472834,-2.11491},{0.537402,1.86081},{3.93543,0.254102}}");
    check("Solve({t^3 - 5 == 0, u == t^2 - t}, {t, u}, Reals)", //
        "{{t->5^(1/3),u->-5^(1/3)+5^(2/3)}}");
    check("Solve({t^3 - 4*t + 1 == 0, u^2 == -3}, {t, u}, Reals)", //
        "{}");
  }

  /**
   * A system with more variables than equations: every root of the equation of one variable gives
   * a solution of the linear equations. Only the first root was used.
   */
  @Test
  public void testUnderdeterminedSystemWithSeveralRoots() {
    check("Solve({t^2 == 7, u + v == 3*t}, {t, u, v})", //
        "{{t->-Sqrt(7),v->-3*Sqrt(7)-u},{t->Sqrt(7),v->3*Sqrt(7)-u}}");
    check("Solve({t^2 == b, u + v == t}, {t, u, v})", //
        "{{t->-Sqrt(b),v->-Sqrt(b)-u},{t->Sqrt(b),v->Sqrt(b)-u}}");
    check("Solve({s^2 == 9, t^2 == 25, u + v == s*t}, {s, t, u, v})", //
        "{{s->-3,t->-5,v->15-u},{s->-3,t->5,v->-15-u},{s->3,t->-5,v->-15-u},{s->3,t->5,v->\n"
            + "15-u}}");
    check("Length(Solve({t^3 - 4*t + 1 == 0, u + v == t}, {t, u, v}, Reals))", //
        "3");
    // the linear equations have no solution for one of the roots
    check("Solve({t^2 == 3*t, t*u + t*v == 6}, {t, u, v})", //
        "{{t->3,v->2-u}}");
    // an inequality for the variable with several roots, and one for the free variable
    check("Solve({t^2 == 9, u + v == t, t > 0}, {t, u, v})", //
        "{{t->3,v->3-u}}");
    check("Length(Solve({t^2 == 9, u + v == t, 2 < u < 5}, {t, u, v}))", //
        "2");
    check("Solve({t^2 == 7, u + v == 3*t}, {t, u, v}, MaxRoots->1)", //
        "{{t->-Sqrt(7),v->-3*Sqrt(7)-u}}");
  }

  /**
   * The second equation gives <code>v</code> as a polynomial in <code>u</code>, and the first one
   * doesn't have <code>v</code>.
   */
  @Test
  public void testSystemWithHigherRootInPolynomial() {
    check("Solve({u^3 - 5 == 0, v == u^2 - u}, {u, v})", //
        "{{u->-(-5)^(1/3),v->(-5)^(1/3)+(-5)^(2/3)},{u->5^(1/3),v->-5^(1/3)+5^(2/3)},{u->(-\n"
            + "1)^(2/3)*5^(1/3),v->-(-1)^(2/3)*5^(1/3)-(-1)^(1/3)*5^(2/3)}}");
    check("Solve({u^3 - 5 == 0, v == u^2 - u}, {v, u})", //
        "{{v->(-5)^(1/3)+(-5)^(2/3),u->-(-5)^(1/3)},{v->-5^(1/3)+5^(2/3),u->5^(1/3)},{v->-(-\n"
            + "1)^(2/3)*5^(1/3)-(-1)^(1/3)*5^(2/3),u->(-1)^(2/3)*5^(1/3)}}");
    check("Solve({u^3 - 5 == 0, v == u^2 - u}, {u, v}, Reals)", //
        "{{u->5^(1/3),v->-5^(1/3)+5^(2/3)}}");
    // no roots in radicals
    check("sol = Solve({u^5 - 2*u + 3 == 0, v == u^3 - u}, {u, v}); " //
        + "{Length(sol), Max(Abs(N({u^5 - 2*u + 3, v - u^3 + u} /. sol))) < 10^(-8)}", //
        "{5,True}");
    // no equation in one variable
    check("sol = Solve({u^2 + v^2 == 2, u^3 - v^3 == 1/3}, {u, v}); " //
        + "{Length(sol), Max(Abs(N({u^2 + v^2 - 2, u^3 - v^3 - 1/3} /. sol))) < 10^(-8)}", //
        "{6,True}");
  }

  /**
   * The system is solved for every factor of the first equation. The solutions for
   * <code>u^3-5==0</code> were left out without a message.
   */
  @Test
  public void testSystemWithProductAndHigherRoots() {
    check("Length(Solve({(u^3 - 5)*(u + 2) == 0, v == u^2 - u}, {u, v}))", //
        "4");
    check("Solve({(u^3 - 5)*(u + 2) == 0, v == u^2 - u}, {u, v}, Reals)", //
        "{{u->-2,v->6},{u->5^(1/3),v->-5^(1/3)+5^(2/3)}}");
  }

  /**
   * The integer solutions of a system whose equations have finitely many solutions are complete:
   * none, or some which are far away from 0.
   */
  @Test
  public void testIntegerSolutionsOfPolynomialSystem() {
    check("Solve({u^3 - 5 == 0, v == u^2 - u}, {u, v}, Integers)", //
        "{}");
    check("Solve({u^3 - 5 == 0, v == u^2 - u}, {u, v}, Primes)", //
        "{}");
    check("Solve({u^3 - 5 == 0, v == u^2 - u, v > 3}, {u, v}, Integers)", //
        "{}");
    // the values of v and w don't matter without a value for u
    check("Solve({u^3 - 5 == 0, v + w == u}, {u, v, w}, Integers)", //
        "{}");
    // no equation in one variable
    check("Solve({u^2 + v^2 == 2, u^3 - v^3 == 5}, {u, v}, Integers)", //
        "{}");
    check("Solve({(u^3 - 5)*(u + 2) == 0, v == u^2 - u}, {u, v}, Integers)", //
        "{{u->-2,v->6}}");
    check("Solve({u^2 == 200000^2, v == 3*u + 1}, {u, v}, Integers)", //
        "{{u->-200000,v->-599999},{u->200000,v->600001}}");
    check("Solve({u^2 == 200000^2, v == 3*u + 1, Mod(v, 7) == 1}, {u, v}, Integers)", //
        "{}");
    check("Solve({u^2 == 200000^2, v == 3*u + 1, v > 0}, {u, v}, Integers)", //
        "{{u->200000,v->600001}}");
    check("FindInstance({u^3 - 5 == 0, v == u^2 - u}, {u, v}, Integers)", //
        "{}");
  }

  /**
   * A constant is no unknown. The coefficients of the powers of a transcendental constant have to
   * be zero for integers.
   */
  @Test
  public void testIntegerSolutionsWithConstant() {
    check("Solve({u^3 - 4*E*u + 8 == 0, v == u}, {u, v}, Integers)", //
        "{}");
    check("Solve(u^3 - 4*Pi*u + 8 == 0, u, Integers)", //
        "{}");
    check("FindInstance({u^3 - 4*E*u + 8 == 0, v == u}, {u, v}, Integers)", //
        "{}");
    check("Solve({Pi*(u - 5) + u^2 == 25, v == u + 2}, {u, v}, Integers)", //
        "{{u->5,v->7}}");
    check("Solve({u*v == Pi, u + v == 3}, {u, v}, Integers)", //
        "{}");
    // v is -u, and the coefficient of E-Pi has to be zero
    check("Solve({E*u + Pi*v == 0, u + v == 0}, {u, v}, Integers)", //
        "{{u->0,v->0}}");
    // it isn't known whether E and Pi are independent
    check("Solve(E*u + Pi*v == 0, {u, v}, Integers)", //
        "Solve(E*u+Pi*v==0,{u,v},Integers)");
    check("Solve({u^2 - EulerGamma*u == 0, v == u + 1}, {u, v}, Integers)", //
        "{{u->0,v->1}}");
    // not known to be irrational
    check("Solve(EulerGamma*u + v == 0, {u, v}, Integers)", //
        "Solve(EulerGamma*u+v==0,{u,v},Integers)");
  }

  /**
   * The first equation is squared by one of the steps, which has more solutions:
   * <code>u==t^4</code> for the root <code>t==2.59...</code> of <code>t^3+t^2-7*t-6</code> needs
   * <code>Sqrt(v)==4-t^2</code>, which is negative.
   */
  @Test
  public void testSquaredEquationOfSystem() {
    check("Solve({Sqrt(u) + Sqrt(v) == 4, u^(1/4) + v == 10}, {u, v})", //
        "{{u->1,v->9}}");
  }

  /** The variables of an inequality are real. */
  @Test
  public void testSystemWithHigherRootAndInequality() {
    check("Solve({u^3 - 5 == 0, v == u^2 - u, v > 0}, {u, v})", //
        "{{u->5^(1/3),v->-5^(1/3)+5^(2/3)}}");
    check("Solve({u^3 - 5 == 0, v == u - 1, u + v > 0}, {u, v})", //
        "{{u->5^(1/3),v->-1+5^(1/3)}}");
    check("Solve({u^3 - 5 == 0, v == u^2 - u, u + v < 0}, {u, v})", //
        "{}");
  }

  /** Every solution of a system satisfies the inequalities. */
  @Test
  public void testRealSolutionsOfSystemWithInequality() {
    check("N({t, u} /. Solve({t*u == 1, t + u^2 == 4, t > 0}, {t, u}, Reals))", //
        "{{0.537402,1.86081},{3.93543,0.254102}}");
    check("N({t, u} /. Solve({t^3 - 4*t + 1 == 0, u == 2*t - 1, u > -1}, {t, u}, Reals))", //
        "{{0.254102,-0.491797},{1.86081,2.72161}}");
    check("N({t, u} /. Solve({t^3 - 4*t + 1 == 0, u == 2*t - 1, t > 1}, {t, u}))", //
        "{{1.86081,2.72161}}");
  }

  /** A <code>Root</code> object with a <code>Root</code> object as coefficient. */
  @Test
  public void testNestedRootObject() {
    check("N(Root(Root(1-4*#1+#1^3&,1,0)-5*#1+#1^3&,2,0),30)", //
        "-0.440020714618747885249041867113");
  }

  /** The real roots of the numerator of a rational function, which are no poles. */
  @Test
  public void testRealRootsOfRationalFunction() {
    check("Solve(t^2 - 4 + 1/t == 0, t, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,1,0)},{t->Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,\n0)}}");
    check("Solve(t^2 - 4 + 1/t == 0 && t > 0, t, Reals)", //
        "{{t->Root(1-4*#1+#1^3&,2,0)},{t->Root(1-4*#1+#1^3&,3,0)}}");
    check("N(t /. Solve(t^2 - E + 1/t == 0, t, Reals))", //
        "{-1.80864,0.389642,1.419}");
    check("Solve((t^2 - 9)/(t - 3) == 0, t, Reals)", //
        "{{t->-3}}");
  }

  /**
   * Equations with a common factor: its zero set, a curve, is a part of the solutions. Only the
   * single points were returned, and of a factor which is not linear not even those.
   */
  @Test
  public void testSystemWithCommonFactor() {
    check("Solve({v*(u*v - 5) == 0, u*(u*v - 5) == 0}, {u, v})", //
        "{{v->5/u},{u->0,v->0}}");
    check("Solve({v*(u*v - 5) == 0, u*(u*v - 5) == 0}, {u, v}, Reals)", //
        "{{v->5/u},{u->0,v->0}}");
    check("Solve({(u - 2)*(u*v - 5) == 0, (v - 3)*(u*v - 5) == 0}, {u, v})", //
        "{{v->5/u},{u->2,v->3}}");
    check("Solve({u*(u + v - 4) == 0, v*(u + v - 4) == 0}, {u, v})", //
        "{{v->4-u},{u->0,v->0}}");
    // no common factor: as before
    check("Solve({(u - 1)*(u - 2) == 0, (v - 1)*(u + v) == 0}, {u, v})", //
        "{{u->1,v->-1},{u->1,v->1},{u->2,v->-2},{u->2,v->1}}");
  }

  /**
   * The roots of a binomial <code>a*t^n+b</code> with numbers <code>a, b</code> are taken of the
   * one number <code>-b/a</code>: the kernel polynomial <code>-2*I-2*I*t^6</code> of
   * <code>Cot(x)==Tan(2*x)</code> gave roots like <code>(I*2)^(1/6)/(-I*2)^(1/6)</code>, which were
   * never reduced to <code>(-1)^(1/6)</code>.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testSolveIssue1556() {
    check("Solve(Cot(x)==Tan(2*x),x)", //
        "{{x->ConditionalExpression(-Pi/2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "2+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-5/6*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/6+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "5/6*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Cot(x)==Tan(x),x)", //
        "{{x->ConditionalExpression(-3/4*Pi+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n"
            + "4+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-Pi/4+2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(\n"
            + "3/4*Pi+2*Pi*C(1),C(1)∈Integers)}}");
    check("Roots(Unevaluated(2*z^6+2==0),z)", //
        "z==-I||z==I||z==-(-1)^(1/6)||z==(-1)^(1/6)||z==-(-1)^(5/6)||z==(-1)^(5/6)");
    check("Roots(Unevaluated(-2*I*z^6-2*I==0),z)", //
        "z==-I||z==I||z==-(-1)^(1/6)||z==(-1)^(1/6)||z==-(-1)^(5/6)||z==(-1)^(5/6)");
    // the same form as Roots(4*x^6-6==0,x), where Equal divides by 4 first
    check("Roots(Unevaluated(4*x^6-6==0),x)", //
        "x==-(3/2)^(1/6)||x==(3/2)^(1/6)||x==(-1)^(1/3)*(3/2)^(1/6)||x==-(-1)^(1/3)*(3/2)^(\n"
            + "1/6)||x==(-1)^(2/3)*(3/2)^(1/6)||x==-(-1)^(2/3)*(3/2)^(1/6)");
  }

  /**
   * The ProductLog rules of Eliminate give the principal branch only; for a number -1/E < z < 0
   * ProductLog(-1, z) is a second real solution. A system solves every branch of the eliminated
   * variable on its own.
   */
  @Test
  public void testSolveIssue1563() {
    check("Solve(x-Log(x)==Log(3),x)", //
        "{{x->-ProductLog(-1/3)},{x->-ProductLog(-1,-1/3)}}");
    // the first variable gives a family x == Log(3*y)+2*I*Pi*C(1), the second one y == E^x/3
    check("N(Solve({E^x==3*y,y==x},{x,y}))", //
        "{{x->0.619061,y->0.619061},{x->1.51213,y->1.51213}}");
    check("Solve({E^x==3*x,y==x+1},{x,y})", //
        "{{x->-ProductLog(-1/3),y->1-ProductLog(-1/3)},{x->-ProductLog(-1,-1/3),y->1-ProductLog(-\n"
            + "1,-1/3)}}");
    check("Solve({E^x==3*x,y==x+1},{x,y},Reals)", //
        "{{x->-ProductLog(-1/3),y->1-ProductLog(-1/3)},{x->-ProductLog(-1,-1/3),y->1-ProductLog(-\n"
            + "1,-1/3)}}");
    check("N(Solve({2^x==4*x,y==x+1},{x,y}))", //
        "{{x->0.309907,y->1.30991},{x->4.0,y->5.0}}");
    check("Solve({E^x==3*x,y^2==x},{x,y}) // N", //
        "{{x->0.619061,y->-0.786804},{x->0.619061,y->0.786804},{x->1.51213,y->-1.22969},{x->1.51213,y->1.22969}}");
    // the second root of x^2*Log(x) == -1/10 near 0.28
    check("Solve(x^2*Log(x)==-1/10,x) // N", //
        "{{x->0.878459},{x->0.280461}}");
    check("Solve({2^x==x^2,y==x},{x,y}) // N", //
        "{{x->2.0,y->2.0},{x->-0.766665,y->-0.766665},{x->4.0,y->4.0}}");
  }

  /**
   * Linear systems and polynomials with machine numbers: a small right-hand side is no rounding
   * noise, an underdetermined system is solved for its last variables as with exact numbers, a
   * nearly singular matrix is singular, and a contradiction larger than the rounding is no
   * solution - also when it is left after other variables were solved for.
   */
  @Test
  public void testMachineCoefficientsKeepTheirValue() {
    // 2000.0000002 is no 2000 and 0.79999999998 no 4/5: the small solution x isn't lost
    check("Solve({y + 2000.0*x == 0.8, y - 2000.0000002*x == 0.79999999998}, {x, y})", //
        "{{x->4.99999*10^-15,y->0.8}}");
    // 3.0*10^-25 is the nearest double of 3/10^25
    check("Solve({2.0*x + y == 1.0, y == 3.0*10^-25}, {x, y})", //
        "{{x->0.5,y->3.*10^-25}}");
  }

  @Test
  public void testShiftedBinomial() {
    check("Solve((2+x)^7 == 3, x)", //
        "{{x->-2-(-3)^(1/7)},{x->-2+3^(1/7)},{x->-2+(-1)^(2/7)*3^(1/7)},{x->-2-(-1)^(3/7)*\n"
            + "3^(1/7)},{x->-2+(-1)^(4/7)*3^(1/7)},{x->-2-(-1)^(5/7)*3^(1/7)},{x->-2+(-1)^(6/7)*\n"
            + "3^(1/7)}}");
    check("Solve(5*(x-1)^6 == 20, x)", //
        "{{x->1-(-2)^(1/3)},{x->1+(-2)^(1/3)},{x->1-2^(1/3)},{x->1+2^(1/3)},{x->1+(-1)^(2/\n"
            + "3)*2^(1/3)},{x->1-(-1)^(2/3)*2^(1/3)}}");
  }

  @Test
  public void testMachineNumberLinearSystems() {
    check("Solve({u == 3.0*10^-13, w == 5}, {u, w})", //
        "{{u->3.*10^-13,w->5}}");
    check("Solve(7.0*u == 2.1*10^-11, u)", //
        "{{u->3.*10^-12}}");
    check("InputForm(Solve(u - 0.7 == 0, u))", //
        "{{u->0.7`}}");
    check("Solve({u + v + w == 2.0*10^14, u - v == 3.0, w == 4.0*10^-9}, {u, v, w})", //
        "{{u->1.*10^14,v->1.*10^14,w->4.*10^-9}}");
    check("Solve({0.2*u + 0.5*w == 0.7, 0.6*u + 1.5*w == 2.1}, {u, w})", //
        "{{w->1.4-0.4*u}}");
    // NSolve keeps solving for the first variables
    check("NSolve({0.2*u + 0.5*w == 0.7, 0.6*u + 1.5*w == 2.1}, {u, w})", //
        "{{u->3.5-2.5*w}}");
    // the determinant 2.8*10^-17 is rounding noise
    check("Solve({0.2*u + 0.6*w == 1.0, 0.7*u + 2.1*w == 3.5}, {u, w})", //
        "{{w->1.66667-0.333333*u}}");
    check("Solve({u + 2.0*10^-12*w == 1.0, 3*u + 6.0*10^-12*w == 3.0}, {u, w})", //
        "{{w->5.*10^11-5.*10^11*u}}");
    check("Solve({u + v + w + z == 2.0, u + v + w + z == 2.0, w == 1.0, z == 0.5}, {u, v, w, z})", //
        "{{v->0.5-u,w->1.0,z->0.5}}");
    check("Solve({u + v + w + z == 2.0, u + v + w + z == 2.0 + 5.0*10^-10, w == 1.0, z == 0.5}, "
        + "{u, v, w, z})", //
        "{}");
    // the value u == -1 contradicts the other equations, u == 1 doesn't
    check("Solve({u^2 == 1, v + w + z == 2, v + w + z == u + 1, z == 3}, {u, v, w, z})", //
        "{{u->1,w->-1-v,z->3}}");
  }

  /** The roots of a polynomial with machine numbers are small numbers of their own size. */
  @Test
  public void testMachineNumberPolynomialSmallRoots() {
    check("Solve(u^2 == 4.0*10^-26, u)", //
        "{{u->-2.*10^-13},{u->2.*10^-13}}");
    check("Solve(u^2 - 5.0*10^-9*u + 6.0*10^-18 == 0, u)", //
        "{{u->2.*10^-9},{u->3.*10^-9}}");
  }

  @Test
  public void testSolveTwoSquareRootsSquaredOnce() {
    // squaring Sqrt(a) + Sqrt(b) == c gains solutions of the equations with other signs, which
    // are dropped: a sum of square roots of reals is no negative number
    check("Solve(Sqrt(z) + Sqrt(z + 3) == -2, z)", //
        "{}");
    check("Solve(-Sqrt(z) - Sqrt(z + 4) == 2, z)", //
        "{}");
    check("Solve(Sqrt(z) - Sqrt(z + 8) == -2, z)", //
        "{{z->1}}");
    check("Solve(Sqrt(z + 5) + Sqrt(z - 7) == 6, z)", //
        "{{z->11}}");
  }

  @Test
  public void testSolveLinearParametricForms() {
    // the solutions over a common denominator, with the numerator expanded and common factors
    // cancelled
    check("Solve({b/(2 - b)*x + y == 3, x - y/(b + 2) == 1}, {x, y})", //
        "{{x->(-10+3*b+b^2)/(-4-b+b^2),y->(2*(-6+b+2*b^2))/(-4-b+b^2)}}");
    check("Solve({x/(2 + b) + y == 3, x - y == b}, {x, y})", //
        "{{x->2+b,y->2}}");
  }

  @Test
  public void testSolveMachineNumbersWithParameters() {
    // a system with machine numbers and symbolic parameters is solved through its rationalized
    // form; both solutions come back, and they agree with the numerical ones at a = 2
    check("sol=Solve({(x-a)^2+y^2==4,y==0.25*x},{x,y});"
        + "{Length(sol),Max(Abs(Sort(Chop({x,y}/.sol/.a->2))-Sort({x,y}/.Solve({(x-2)^2+y^2==4,y==0.25*x},{x,y}))))<10^-12}", //
        "{2,True}");
    // complex solutions of the exact system are kept
    check("sol=Solve({x^2+y^2==-4-a^2,y==0.5*x},{x,y});"
        + "{Length(sol),Chop(N((x^2+y^2+4+a^2)/.sol/.a->3))}", //
        "{2,{0,0}}");
    // no spurious imaginary parts of rounding size
    check("FreeQ(Solve({x^2+y^2==r^2,y==1.5*x+2},{x,y}),Complex)", //
        "True");
  }

  @Test
  public void testRemovableSingularityIsASolution() {
    // only the roots of the denominator with the common factors cancelled are poles
    check("Solve((x^3-8)/(x-2)==12,x)", //
        "{{x->-4},{x->2}}");
    check("Solve((x^2-2*x)/(x^2-4)==1/2,x)", //
        "{{x->2}}");
    check("Solve(x/(x-3)==1,x)", //
        "{}");
    // a product with a factor 1/(-5+x) which the evaluator doesn't cancel against (5-x)^2
    check("Solve((x-5)^2/(x-5)==0,x)", //
        "{{x->5}}");
    // the numerical value at a removable singularity is Indeterminate: NSolve drops it
    check("Solve((x^3-27)/(x-3)==27,x)", //
        "{{x->-6},{x->3}}");
    check("NSolve((x^3-27)/(x-3)==27,x)", //
        "{{x->-6.0}}");
  }

  @Test
  public void testRepeatedRootsOfMachinePolynomials() {
    // the approximations a multiple root splits into are merged into the root
    check("Round(10^9*x/.Solve(Expand((x-2.3)^2*(x-0.7))==0,x))", //
        "{700000000,2300000000,2300000000}");
    check("Round(10^9*z/.NSolve(Expand((z-1.6)^4*(z^2+4))==0,z))", //
        "{-I*2000000000,I*2000000000,1600000000,1600000000,1600000000,1600000000}");
    // distinct roots close together stay distinct
    check("Round(10^6*x/.Solve(Expand((x-3)*(x-3.002)*(x+1))==0,x))", //
        "{-1000000,3000000,3002000}");
    // the formulas of a cubic give a double root once
    check("NRoots(Expand((x-2.5)^2*(x+1)),x)", //
        "x==-1.0||x==2.5||x==2.5");
    // Laguerre's method stalls at the 8-fold root, the companion matrix doesn't
    check("x/.NSolve(Expand((x-0.3)^8)==0,x)", //
        "{0.3,0.3,0.3,0.3,0.3,0.3,0.3,0.3}");
  }

  @Test
  public void testExponentialKernelWithRationalValue() {
    // 2*(-1/2+v) is no factorization of the kernel polynomial -1+2*v
    check("Solve(E^(I*t)==1/2, t)", //
        "{{t->ConditionalExpression(2*Pi*C(1)+I*Log(2),C(1)∈Integers)}}");
    check("Solve(2*E^(I*t)==1, t)", //
        "{{t->ConditionalExpression(2*Pi*C(1)+I*Log(2),C(1)∈Integers)}}");
    check("Solve(E^(I*t)==3/2, t)", //
        "{{t->ConditionalExpression(2*Pi*C(1)-I*Log(3/2),C(1)∈Integers)}}");
    // a nonreal constant with the domain Reals
    check("Solve(E^(I*t)==1/2, t, Reals)", //
        "Solve(E^(I*t)==1/2,t,Reals)");
  }

  @Test
  public void testSolveInexactTrigIdentity() {
    // the sides agree for every t once Cos(t)^2+Sin(t)^2 is 1: nothing is constrained
    check("Solve(3.5*Cos(t)^2+3.5*Sin(t)^2==3.5,t)", //
        "{{}}");
    check("Solve((1.5*Sin(t))^2+(1.5*Cos(t))^2==2.25,t,Reals)", //
        "{{}}");
    check("Solve(0.5*Cosh(u)^2-0.5*Sinh(u)^2==0.5,u)", //
        "{{}}");
    // the sides differ by a constant: no solution
    check("Solve(3.5*Cos(t)^2+3.5*Sin(t)^2==4,t)", //
        "{}");
    check("Solve({0.5*Cos(t)^2+0.5*Sin(t)^2==0.5,y==3},{y,t})", //
        "{{y->3}}");
  }

  @Test
  public void testInconsistentSystems() {
    check("Solve({Exp(a) == 0, b == 2}, {a, b})", //
        "{}");
    check("Solve({k == 2, Log(k) == 1}, {k})", //
        "{}");
    // a == 5 and b == +-3 contradict Cos(a) == b; {a->5} was returned before
    check("Solve({a == 5, b^2 == 9, Cos(a) == b}, {a, b})", //
        "{}");
    check("Solve({a == 5, b == 3, Cos(a) == b}, {a, b})", //
        "{}");
    check("Solve({a == 0, b^2 == 1, Cos(a) == b}, {a, b})", //
        "{{a->0,b->1}}");
    check("Solve({x + y == 3, x - y == 1, x*y == 5}, {x, y})", //
        "{}");
  }

  /**
   * A symmetric polynomial decomposes into an inner layer which has only numeric roots: the
   * polynomial itself is then solved by Root objects, which keep all roots and their digits.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testSolveDecomposableWithoutRadicals() {
    check("s = Solve(Expand(Product(x - k, {k, 1, 12})) + 3 == 0, x); {Length(s), Union(Head /@ (x /. s))}", //
        "{12,{Root}}");
    check("p = Expand(Product(x - k, {k, 1, 12})) + 3;"
        + "Max(Abs(N((p/D(p, x)) /. x -> SetPrecision(#, 50), 50)& /@ N(x /. Solve(p == 0, x)))) < 10^-13", //
        "True");
    // a decomposition into layers with radical roots is kept
    check("Solve(x^6 - 5*x^3 + 2 == 0, x) // Length", //
        "6");
    check("ClearAll(s, p)", //
        "");
  }

  @Test
  public void testSolveIntegersFilterConditions() {
    // the solutions of the other conditions are tested with the GCD condition
    check("Solve(1 < u < v < 3*u && 40 == u*v + v^2 && GCD(u, v) == 1, {u, v}, Integers)", //
        "{{u->3,v->5}}");
    check("Solve(x^2 + y^2 == 50 && GCD(x, y) == 1 && x > 0 && y > 0, {x, y}, Integers)", //
        "{{x->1,y->7},{x->7,y->1}}");
    // infinitely many solutions of the other conditions
    check("Solve(x + y == 9 && GCD(x, y) == 1, {x, y}, Integers)", //
        "Solve(x+y==9&&GCD(x,y)==1,{x,y},Integers)");
    // more than 1000 solutions of the other conditions are all filtered
    check("Length(Solve(0 < x < 60 && 0 < y < 60 && GCD(x, y) == 7, {x, y}, Integers))", //
        "43");
    // more than 10000 aren't enumerated
    check("Solve(0 < x < 400 && 0 < y < 400 && GCD(x, y) == 97, {x, y}, Integers)", //
        "Solve(0<x<400&&0<y<400&&GCD(x,y)==97,{x,y},Integers)");
    check("Solve(x^2 + y^2 == 50 && GCD(x, y) == 1, {x, y}, Integers, MaxRoots -> 2)", //
        "{{x->-7,y->-1},{x->-7,y->1}}");
  }

  @Test
  public void testSolveIdentity() {
    // every w solves the equation
    check("Solve(w == (b*w + 2*w)/(b + 2), w)", //
        "{{}}");
  }

  @Test
  public void testSolvePowersOfTrigonometricFunctions() {
    check("Solve(Cos(3*x)^2 == 0, x)", //
        "{{x->ConditionalExpression(-Pi/6+2/3*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi/\n6+2/3*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(x)^4 == 0 && 0 <= x <= 4, x)", //
        "{{x->0},{x->Pi}}");
  }

  @Test
  public void testSolveSymbolicPowersOfFactors() {
    // x^b and (2-x)^c vanish for no x without conditions on b and c
    check("Solve(x^b*(2-x)^c*(5*x-1) == 0, x)", //
        "{{x->1/5}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveRootsOfATinyCoefficient() {
    // the coefficient 0.1+0.2-0.3 of x^2*y^2 is about 5.6*10^-17; its four roots near infinity
    // satisfy the equations, with y computed from x - not as 0.0, which isn't a root
    check("Solve({(0.1+0.2)*x^2*y^2-0.3*x^2*y^2+x*y==2, x^2+y^2==5}, {x,y})", //
        "{{x->-9.49063*10^7+I*(-9.49063*10^7),y->9.49063*10^7+I*(-9.49063*10^7)},{x->-9.49063*10^7+" //
            + "I*9.49063*10^7,y->9.49063*10^7+I*9.49063*10^7},{x->-2.0,y->-1.0},{x->-1.0,y->-2.0},{x->1.0" //
            + ",y->2.0},{x->2.0,y->1.0},{x->9.49063*10^7+I*(-9.49063*10^7),y->-9.49063*10^7+I*(-9.49063*1" //
            + "0^7)},{x->9.49063*10^7+I*9.49063*10^7,y->-9.49063*10^7+I*9.49063*10^7}}");
    check("NSolve({(0.1+0.2)*x^2*y^2-0.3*x^2*y^2+x*y==2, x^2+y^2==5}, {x,y})", //
        "{{x->-9.49063*10^7+I*(-9.49063*10^7),y->9.49063*10^7+I*(-9.49063*10^7)},{x->-9.49063*10^7+" //
            + "I*9.49063*10^7,y->9.49063*10^7+I*9.49063*10^7},{x->-2.0,y->-1.0},{x->-1.0,y->-2.0},{x->1.0" //
            + ",y->2.0},{x->2.0,y->1.0},{x->9.49063*10^7+I*(-9.49063*10^7),y->-9.49063*10^7+I*(-9.49063*1" //
            + "0^7)},{x->9.49063*10^7+I*9.49063*10^7,y->-9.49063*10^7+I*9.49063*10^7}}");
    // a root of a tiny leading coefficient which does satisfy the equation is kept
    check("Length(Solve({(0.1+0.2)*y^3-0.3*y^3+x^2+y==1, x-y==0.5}, {x,y}))", //
        "3");
  }

  @Test
  public void testSolveNonlinearSystemWithLinearBasis() {
    // the first two equations give x, the third one is linear in y and z then
    check("Solve({p == x + 2*y - z, q == x - 2*y + z, r == x^2 + y + z}, {x, y, z})", //
        "{{x->1/2*(p+q),y->1/12*(2*p-p^2-2*q-2*p*q-q^2+4*r),z->1/6*(-p-p^2+q-2*p*q-q^2+4*r)}}");
  }

  @Test
  public void testRSolveChainedInitialCondition() {
    check("RSolve({f(n) == 2*f(n-1) + 3*f(n-2), f(0) == f(1) == 2}, f(n), n)", //
        "{{f(n)->(-1)^n+3^n}}");
  }

  @Test
  public void testSolveInexactIndexedUnknownNoMessage() {
    // the numeric roots of a polynomial in h(4) are not RootIntervals' business
    check("Check(Solve(2.5*h(4)==5,h(4)), msg)", //
        "{{h(4)->2.0}}");
    check("Check(Solve({0.5*b(1)+b(2)==2, b(1)-b(2)==1}, {b(1),b(2)}), msg)", //
        "{{b(1)->2.0,b(2)->1.0}}");
    // a free variable is reported as for exact coefficients
    check("Check(Solve(0.5*u+v==2, {u,v}), msg)", //
        "msg");
  }

  @Test
  public void testGeneratedConstantAttributes() {
    check("Attributes(C)", //
        "{NHoldAll,Protected,ReadProtected}");
    check("N(3*C(2)-C(5)/2)", //
        "3.0*C(2)-0.5*C(5)");
  }

  @Test
  public void testNRootsSymbolicCoefficientMessage() {
    // the numeric roots of Solve are quiet, NRoots says why it stays unevaluated
    check("Check(NRoots(x^2+y==0, x), msg)", //
        "msg");
  }

  @Test
  public void testSolveIntervalOfComplexCandidates() {
    // the complex cube roots of 7 have no order: no message
    check("Check(Solve(x^3==7 && x>1, x), msg)", //
        "{{x->7^(1/3)}}");
  }

  @Test
  public void testSolveIntegersFactorableLargeCoefficients() {
    // the products of the coefficients exceed the range of a long
    check("Solve(30000000*(71+p+q)==1700*p*q && p>0 && q>=p, {p,q}, Integers)//Length", //
        "17");
    check("Solve(6*x^2+x*y-2*y^2==36000000063, {x,y}, Integers)", //
        "{{x->-3428571435,y->5142857151},{x->-571428575,y->-1142857141},{x->571428575,y->\n1142857141},{x->3428571435,y->-5142857151}}");
    check("Solve(x^2-4*y^2==600000000000012, {x,y}, Integers)//Length", //
        "48");
    check("Solve(5*x*y==35*10^18 && x>y>3*10^9, {x,y}, Integers)", //
        "{}");
    check("Solve(5*x*y==35*10^18 && x>y>25*10^8, {x,y}, Integers)", //
        "{{x->2734375000,y->2560000000}}");
    // 3 divides all coefficients but not the constant
    check("Solve(6*x^2+9*x*y-12*y==35, {x,y}, Integers)", //
        "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveIntegersProductOfLargePrimes() {
    // the constant can't be factored in a few seconds
    check("TimeConstrained(FindInstance(x*y==NextPrime(10^44)*NextPrime(3*10^45), {x,y}, Integers)//Head, 25)", //
        "FindInstance");
  }

  @Test
  public void testSolveIntegersFactorWithConstant() {
    // u*Log(3)-Log(81) has the root 4
    check("Solve((u*Log(3)-Log(81))*(v+2)==0, {u,v}, Integers)", //
        "{{u->4},{v->-2}}");
    check("Reduce((u*Log(3)-Log(81))*v==0&&v>1, {u,v}, Integers)", //
        "v∈Integers&&v>=2&&u==4");
    check("Solve((2*u^2+5)*(v+2)==0, {u,v}, Integers)", //
        "{{v->-2}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveIntegersFactorTimeLimit() {
    // the factorization is given up after a few seconds
    check("TimeConstrained(Solve((u^420-3^420)*(v+1)==0, {u,v}, Integers)//Head, 20)", //
        "Solve");
  }

  @Test
  public void testSolveIntegersLinearFactors() {
    // two lines, each with its own parameter
    check("Solve(x^2-9*y^2==0, {x,y}, Integers)", //
        "{{x->ConditionalExpression(3*C(1),C(1)∈Integers),y->ConditionalExpression(-C(1),C(\n1)∈Integers)},{x->ConditionalExpression(3*C(1),C(1)∈Integers),y->ConditionalExpression(C(\n1),C(1)∈Integers)}}");
    check("Solve((x-y)*(2*x-4*y-1)==0, {x,y}, Integers)", //
        "{{x->ConditionalExpression(C(1),C(1)∈Integers),y->ConditionalExpression(C(1),C(1)∈Integers)}}");
    // a factor in one variable leaves the other one free, y^2+3 has no integer root
    check("Solve((x-5)*(3*y+7)*(y^2+3)==0, {x,y}, Integers)", //
        "{{x->5}}");
    check("Solve((2*x-1)*(3*y+7)==0, {x,y}, Integers)", //
        "{}");
    // the common point of the lines is listed once
    check("FindInstance(x*y==0, {x,y}, Integers, 3)", //
        "{{x->0,y->0},{x->0,y->1},{x->1,y->0}}");
  }

  /** As many roots as the degree are simple: no derivative is tested at the nested radicals. */
  @Test
  public void testSimpleRootsWithNestedRadicals() {
    check("Length(Solve(4*x^4+7*x^3-9*x^2-5*x==0,x))", //
        "4");
    check("Solve((x-1)^2*(x^2-3)^2==0,x)", //
        "{{x->1},{x->1},{x->-Sqrt(3)},{x->-Sqrt(3)},{x->Sqrt(3)},{x->Sqrt(3)}}");
  }

  @Test
  public void testRootsOfNegativeConstants() {
    // a negative factor of a constant base is no endless splitting
    check("(-5*E)^(1/4)", //
        "5^(1/4)*(-E)^(1/4)");
    check("(-7*Pi)^(2/3)", //
        "7^(2/3)*(-Pi)^(2/3)");
    check("Solve(5*E-5*x^4==0,x)", //
        "{{x->-E^(1/4)},{x->-I*E^(1/4)},{x->I*E^(1/4)},{x->E^(1/4)}}");
  }

  @Test
  public void testCompleteSolutionsOfSystems() {
    // every branch of the eliminated variable, every factor of an equation
    check("Solve({y^2-3==0,x^2-x*y+1/2==0},{x,y})", //
        "{{x->1/2*(-1-Sqrt(3)),y->-Sqrt(3)},{x->1/2*(1-Sqrt(3)),y->-Sqrt(3)},{x->1/2*(-1+"
            + "Sqrt(\n"
            + "3)),y->Sqrt(3)},{x->1/2*(1+Sqrt(3)),y->Sqrt(3)}}");
    check("Solve({x*z==0,y^2==x},{x,y,z})", //
        "{{x->0,y->0},{z->0,x->y^2}}");
    check("Solve({(x+2)*(y+z)==0,y*z==x+1},{x,y,z})", //
        "{{x->-2,z->-1/y},{y->-I*Sqrt(1+x),z->I*Sqrt(1+x)},{y->I*Sqrt(1+x),z->-I*Sqrt(1+x)}}");
  }

  @Test
  public void testRealRootsByReducedForm() {
    // radicals, Abs and Floor together
    check("Solve(x^4-Pi*x+1==0,x,Reals)", //
        "{{x->Root(1-Pi*#1+#1^4&,1,0)},{x->Root(1-Pi*#1+#1^4&,2,0)}}");
    check("Solve(Sqrt(2*x+5)+Abs(x)==4,x,Reals)", //
        "{{x->5-Sqrt(14)}}");
    check("Solve(Floor(2*x)+Abs(x)==3,x,Reals)", //
        "{{x->1}}");
  }

  @Test
  public void testIntegerSolutionsWithIrrationalCoefficients() {
    // the rational and the irrational part vanish separately
    check("Solve(x+Sqrt(3)*y==4+Sqrt(3),{x,y},Integers)", //
        "{{x->4,y->1}}");
    check("Solve({x^3-Pi*x+1==0,y==x},{x,y},Integers)", //
        "{}");
  }

  @Test
  public void testRootsWithNegativeLeadingConstant() {
    // the roots of Pi*x^4-7, not of 7-Pi*x^4 with roots of -7
    check("Solve(7/x^4==Pi,x)", //
        "{{x->-(7/Pi)^(1/4)},{x->-I*(7/Pi)^(1/4)},{x->I*(7/Pi)^(1/4)},{x->(7/Pi)^(1/4)}}");
    check("Solve(7/x^4==Pi&&x>0,x,Reals)", //
        "{{x->(7/Pi)^(1/4)}}");
  }

  @Test
  public void testExponentialOfSeveralUnknowns() {
    check("Solve({E^(x+2*y)==5,x-y==3},{x,y})", //
        "{{x->ConditionalExpression(1/3*(6+I*2*Pi*C(1)+Log(5)),C(1)∈Integers),y->ConditionalExpression(\n" //
            + "1/3*(-3+I*2*Pi*C(1)+Log(5)),C(1)∈Integers)}}");
    check("Solve({E^(x+y)==0,x-y==3},{x,y})", //
        "{}");
    check("Solve({E^(x+y)==5,x+y==3},{x,y})", //
        "{}");
  }

  @Test
  public void testScopedValuesOverReals() {
    // a sum or an integral without the unknown is one real parameter
    check("Solve(2*x==Sum(h(k),{k,1,m}),x,Reals)", //
        "{{x->Sum(h(k),{k,1,m})/2}}");
    check("Solve(E^x==Integrate(h(t),{t,0,2}),x,Reals)", //
        "{{x->ConditionalExpression(Log(Integrate(h(t),{t,0,2})),Integrate(h(t),{t,0,2})>\n" //
            + "0)}}");
    check("Solve(E^x==h({1,2}),x,Reals)", //
        "{{x->ConditionalExpression(Log(h({1,2})),h({1,2})>0)}}");
  }

  @Test
  public void testGeneratedParametersNextToGivenConstants() {
    // the numbers of the constants C(k) don't matter for constants with another head
    check("Solve(Cot(x)==C(1),x,GeneratedParameters->k)", //
        "{{x->ConditionalExpression(ArcCot(C(1))+Pi*k(1),k(1)∈Integers)}}");
    check("Solve(Cot(x)==k(1)+C(2),x,GeneratedParameters->k)", //
        "{{x->ConditionalExpression(ArcCot(C(2)+k(1))+Pi*k(2),k(2)∈Integers)}}");
  }

  @Test
  public void testPowerWithUnknownBase() {
    check("Solve({x^y==9,y==2},{x,y})", //
        "{{x->-3,y->2},{x->3,y->2}}");
    check("Solve({x^y==27,x==3},{x,y})", //
        "{{x->3,y->ConditionalExpression(3+(I*2*Pi*C(1))/Log(3),C(1)∈Integers)}}");
  }

  @Test
  public void testSingleMembersOfFamily() {
    // only the member C(1)==0 fits
    check("Solve({3^(x+y)==81,x+y==4},{x,y})", //
        "{{y->4-x}}");
    check("Solve({E^(x-y)==1,x==y},{x,y})", //
        "{{y->x}}");
    // no member fits
    check("Solve({E^(x+y)==7,x+y==2},{x,y})", //
        "{}");
    // a member with more solutions than the family
    check("Solve({E^x==1,x*(y^2-3)==0},{x,y})", //
        "{{x->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers),y->-Sqrt(3)},{x->ConditionalExpression(\n" //
            + "I*2*Pi*C(1),C(1)∈Integers),y->Sqrt(3)},{x->0}}");
    check("Solve({E^(x*y)==1,x==0},{x,y})", //
        "{{x->0}}");
    check("Solve({E^(x+y)==1,x+y==b},{x,y})", //
        "Solve({E^(x+y)==1,x+y==b},{x,y})");
  }

  @Test
  public void testInfiniteSumOverReals() {
    check("Solve(x==Sum(1/(n^4+Sqrt(n)),{n,1,Infinity}),x,Reals)", //
        "{{x->Sum(1/(Sqrt(n)+n^4),{n,1,Infinity})}}");
    check("Solve(E^x==Sum(1/(n^4+Sqrt(n)),{n,1,Infinity}),x,Reals)", //
        "{{x->ConditionalExpression(Log(Sum(1/(Sqrt(n)+n^4),{n,1,Infinity})),Sum(1/(Sqrt(n)+n^\n" //
            + "4),{n,1,Infinity})>0)}}");
    check("Solve(x==Product(1+1/(n^4+Sqrt(n)),{n,1,Infinity}),x,Reals)", //
        "{{x->Product(1+1/(Sqrt(n)+n^4),{n,1,Infinity})}}");
  }

  /** An equation which holds identically is dropped, one which isn't constant is solved. */
  @Test
  public void testIdentityOrEquation() {
    check("Solve(10^60*Cos(t)^2+10^60*Sin(t)^2==10^60,t)", //
        "{{}}");
    check("Solve(k*Cos(t)^2+k*Sin(t)^2==k,t)", //
        "{{}}");
    check("Solve(Tan(t)*Cos(t)-Sin(t)==0,t)", //
        "{{}}");
    check("Solve(3*Cosh(t)^2-3*Sinh(t)^2==5,t)", //
        "{}");
    check("Solve({Cosh(t)^2-Sinh(t)^2==1,t^2==9},t)", //
        "{{t->-3},{t->3}}");
    check("Solve(g(t)/g(t)^2-1/g(t)==0,t)", //
        "{{}}");
  }

  /** Whether an equation is an identity is seen without expanding it in exponentials. */
  @Test
  public void testEquationIsNoIdentity() {
    check("TimeConstrained(Table(Solve({Cos(t)^4*(2+Sqrt(m)*Tan(t)^2+Tan(t)^4)==0,t>=0,t<=1/4},t," //
        + "Method->\"DistinctRoots\"),{m,{5,7,11,13}}),5,late)", //
        "{{},{},{},{}}");
  }

  /** The numerical search may run to a huge number, where a quotient gets small but isn't zero. */
  @Test
  public void testNumericalSearchWithoutRoot() {
    check("Solve(0==u-r-2.5*r/(1+Abs(r)),r)", //
        "Solve(0==-r+u+(-2.5*r)/(1+Abs(r)),r)");
    check("Solve(0==1.5-r-(2.5*r)/(1+Abs(r)),r)", //
        "{{r->0.581139}}");
  }
}
