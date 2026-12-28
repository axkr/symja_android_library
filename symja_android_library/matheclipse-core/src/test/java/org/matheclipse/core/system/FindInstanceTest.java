package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.ToggleFeature;

/** Tests for FindInstance function */
public class FindInstanceTest extends ExprEvaluatorTestCase {

  @Test
  public void testDiophantine001() {
    if (ToggleFeature.SOLVE_DIOPHANTINE) {
      // ParabolicSolver
      check("FindInstance(9*x^2 - 12*x*y + 4*y^2 + 3*x + 2*y == 12,{x,y},Integers, 3)", //
          "{{x->0,y->-2},{x->1,y->0},{x->2,y->3}}");
      // QuadraticSolver
      check("FindInstance(3*x^2 - 8*x*y + 7*y^2 - 4*x + 2*y - 109 == 0,{x,y},Integers, 3)", //
          "{{x->2,y->-3},{x->2,y->5},{x->14,y->9}}");
      // Pell 4
      check("FindInstance(x^2-29986*y^2-4 ==0,{x,y},Integers,1)", //
          "{{x->135915148103491619905402044543098,y->784889635731418443294120995460}}");

      check("FindInstance(x^2-29986*y^2-4 ==0,{x,y},Integers,3)", //
          "{{x->-135915148103491619905402044543098,y->784889635731418443294120995460},{x->-\n" //
              + "2,y->0},{x->135915148103491619905402044543098,y->-784889635731418443294120995460}}");

      // https://rosettacode.org/wiki/Pell's_equation
      check("FindInstance(x^2-61*y^2 == 1, {x, y}, Integers, 2)", //
          "{{x->-1766319049,y->-226153980},{x->1766319049,y->226153980}}");
      check("FindInstance(x^2-109*y^2 == 1, {x, y}, Integers, 2)", //
          "{{x->-158070671986249,y->-15140424455100},{x->158070671986249,y->15140424455100}}");
      check("FindInstance(x^2-181*y^2 == 1, {x, y}, Integers, 2)", //
          "{{x->-2469645423824185801,y->-183567298683461940},{x->2469645423824185801,y->\n" //
              + "183567298683461940}}");
      check("FindInstance(x^2-277*y^2 == 1, {x, y}, Integers, 2)", //
          "{{x->-159150073798980475849,y->9562401173878027020},{x->159150073798980475849,y->-\n" //
              + "9562401173878027020}}");
    }
  }

  @Test
  public void testDiophantine002() {
    // TODO return condition with extra variable C1
    if (ToggleFeature.SOLVE_DIOPHANTINE) {
      check("FindInstance(13*x+51*y==0, {x,y}, Integers, 6)", //
          "{{x->-102,y->26},{x->-51,y->13},{x->0,y->0},{x->51,y->-13},{x->102,y->-26},{x->\n" //
              + "153,y->-39}}");
    } else {
      // choco-solver solutions:
      check("FindInstance(13*x+51*y==0, {x,y}, Integers, 6)", //
          "{{x->-153,y->39},{x->-102,y->26},{x->-51,y->13},{x->0,y->0},{x->51,y->-13},{x->\n" //
              + "102,y->-26}}");
    }
  }

  @Test
  public void testEmptySolution() {
    check("FindInstance({2*x+7*y==1,x>y,y>0},{x,y},Integers)", //
        "{}");
  }

  @Test
  public void testBooleanCombinationIntegers() {
    check("FindInstance((x^2==4||x^3==27) && x*y==6, {x,y}, Integers)", //
        "{{x->-2,y->-3}}");
    check("FindInstance((x^2==4||x^3==27) && x*y==6, {x,y}, Integers, 3)", //
        "{{x->-2,y->-3},{x->2,y->3},{x->3,y->2}}");
  }

  @Test
  public void testMod() {
    check("FindInstance(Mod(x^2+y^2,2) == 1 && Mod(x-2*y,3) == 2, {x, y}, Integers,5)", //
        "{{x->0,y->-13},{x->0,y->-7},{x->0,y->-1},{x->0,y->5},{x->0,y->11}}");
  }

  @Test
  public void testFindInstanceBooleans() {
    // message - FindInstance: Illegal arguments: "1" in LogicFormula.
    check("FindInstance(1,{a,b,c,d},Booleans)", //
        "FindInstance(1,{a,b,c,d},Booleans)");
    check("FindInstance((a || b || c) && (! a || ! b || ! c) && True, {a, b, c}, Booleans,2)",
        "{{a->False,b->True,c->True},{a->False,b->True,c->False}}");
    check("FindInstance(Xor(a, b, c, d) && (a || b) && ! (c || d), {a, b, c, d}, Booleans)",
        "{{a->False,b->True,c->False,d->False}}");
  }

  @Test
  public void testFindInstance() {
    check("FindInstance(x+5.0==a,x)", //
        "{{x->-5.0+a}}");
    check("FindInstance(-1+4*Sin(x)==0,x)", //
        "{{x->ArcSin(1/4)}}");
    check("FindInstance(2*Sin(x)==1/2,x)", //
        "{{x->ArcSin(1/4)}}");


    check("FindInstance({x^2==4,x+y^2==6}, {x,y})", //
        "{{x->-2,y->-2*Sqrt(2)}}");

    check("FindInstance(Sin((-3+x^2)/x) ==2,{x})", //
        "{{x->1/2*(ArcSin(2)-Sqrt(12+ArcSin(2)^2))}}");
    // check("FindInstance(Abs((-3+x^2)/x) ==2,{x})", "{{x->-3}}");
    check("FindInstance({x^2-11==y, x+y==-9}, {x,y})", //
        "{{x->-2,y->-7}}");

    check("FindInstance(3+2*Cos(x)==1/2,x)", //
        "{{x->ArcCos(-5/4)}}");
    check("FindInstance(Sin(x)==0,x)", //
        "{{x->0}}");
    check("FindInstance(Sin(x)==0.0,x)", //
        "{{x->0}}");
    check("FindInstance(Sin(x)==1/2,x)", //
        "{{x->Pi/6}}");
    checkNumeric("FindInstance(sin(x)==0.5,x)", //
        "{{x->0.5235987755982989}}");
    check("FindInstance(x^2-2500.00==0,x)", //
        "{{x->-50.0}}");
    check("FindInstance(x^2+a*x+1 == 0, x)", //
        "{{x->1/2*(-a-Sqrt(-4+a^2))}}");
    check("FindInstance((-3)*x^3 +10*x^2-11*x == (-4), {x})", //
        "{{x->1}}");

    checkNumeric("FindInstance(x^2+50*x-2500.00==0,x)", //
        "{{x->-80.90169943749474}}");

    check("FindInstance(a*x + y == 7 && b*x - y == 1, {x, y})", //
        "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");
    check("FindInstance({a*x + y == 7, b*x - y == 1}, {x, y})", //
        "{{x->8/(a+b),y->(-a+7*b)/(a+b)}}");
  }

  @Test
  public void testFindInstanceRealConstrained() {
    // compact ellipsoid / disk region: a point of a cell of the cylindrical decomposition, where
    // x ranges over an interval
    check("FindInstance({x^2 + y^2 <= 1}, {x, y}, Reals)", //
        "{{x->0,y->0}}");
    check("FindInstance(9*x^2 + 4*y^2 <= 36, {x, y}, Reals)", //
        "{{x->0,y->0}}");
    check("FindInstance(x^2 + y^2 <= 1, {x, y}, 3)", //
        "{{x->-1/2,y->0},{x->0,y->0},{x->1/2,y->0}}");

    // bounded linear polytope with an equality and inequalities -> a feasible vertex
    check("FindInstance({x + y == 10, x >= 0, y >= 0, x <= 7}, {x, y}, Reals)", //
        "{{x->0,y->10}}");
  }

  @Test
  public void testFindInstanceLogicalCombinationsOverReals() {
    // a chain of comparisons in several variables
    check("cs=Inequality(p-2,LessEqual,q,Less,p+1)&&r==q-1;s=FindInstance(cs,{p,q,r},Reals,4);"
        + "{Length(s),Length(Union(s)),And@@(cs/.s)}", //
        "{4,4,True}");
    // a disjunction of conjunctions
    check("cs=(u>7&&v==0)||(u<-2&&v>u);s=FindInstance(cs,{u,v},Reals,3);"
        + "{Length(s),And@@(cs/.s)}", //
        "{3,True}");
    // every branch empty
    check("FindInstance((w<-1&&w>2)||(w>9&&w<8),w,Reals)", //
        "{}");
  }

  @Test
  public void testFindInstanceIntegerQuadraticConditions() {
    // x^2-y^2==n has finitely many integer solutions; the conditions filter them
    check("FindInstance(x^2-y^2==6 && x>y>=0, {x,y}, Integers, 5)", //
        "{}");
    check("FindInstance(x^2-y^2==15 && x>y>=0, {x,y}, Integers, 5)", //
        "{{x->4,y->1},{x->8,y->7}}");
    check("Table(Length(FindInstance(x^2-y^2==n && x>y>=0, {x,y}, Integers, 10)), {n,1,10})", //
        "{1,0,1,1,1,0,1,1,2,0}");
    check("Solve(x^2-y^2==10 && x>y, {x,y}, Integers)", //
        "{}");
    check("FindInstance(x^2-y^2==35 && x>y, {x,y}, Primes, 5)", //
        "{}");
    check("Solve(x^2-y^2==40 && x>y, {x,y}, Primes)", //
        "{{x->7,y->3}}");
  }

  @Test
  public void testFindInstanceIntegerInequalities() {
    // no integers satisfy these unbounded linear systems
    check("FindInstance(x>y+5 && y>x, {x,y}, Integers)", //
        "{}");
    check("Solve(x>=y+2 && y>=x, {x,y}, Integers)", //
        "{}");
    // an instance of an unbounded system; a search which finds none proves nothing
    check("FindInstance(x>2*y, {x,y}, Integers)", //
        "{{x->0,y->-1}}");
    check("FindInstance(x>y && y>10^9, {x,y}, Integers)", //
        "FindInstance(x>y&&y>1000000000,{x,y},Integers)");
  }

  @Test
  public void testFindInstancePolynomialWithInequalities() {
    // a nonlinear equation in several variables together with inequalities
    check("FindInstance(x^2-9==0&&y>1&&y<3,{x,y})", //
        "{{x->-3,y->2}}");
    check("FindInstance(x^2+y^2==10&&x>0&&y<0,{x,y},Reals)", //
        "{{x->Sqrt(5/2),y->-Sqrt(15/2)}}");
    // the reduced form x<0&&x!=0 leaves out the point 0
    check("FindInstance(x*y==6&&x+y<-4,{x,y},2)", //
        "{{x->-1,y->-6},{x->-2,y->-3}}");
    check("FindInstance(x>0&&x<1&&x!=1/2,x)", //
        "{{x->1/4}}");
  }

  @Test
  public void testFindInstanceOfChains() {
    // chains of inequalities, and conditions which are a cylindrical form already
    check("FindInstance(1<x<=2&&0<y<x,{x,y})", //
        "{{x->3/2,y->3/4}}");
    check("FindInstance((1<x<=2&&0<y<x)||(3<x<4&&y>x),{x,y})", //
        "{{x->7/2,y->4}}");
    check("FindInstance(4>x>=2&&x>y>1,{x,y},3)", //
        "{{x->5/2,y->7/4},{x->3,y->2},{x->7/2,y->9/4}}");
    check("FindInstance(CylindricalDecomposition(x^2+y^2<1&&x+y>1/2,{x,y}),{x,y})", //
        "{{x->0,y->3/4}}");
    check("FindInstance(0<x<=2&&3<=y<=6/x,{x,y},Reals)", //
        "{{x->1,y->9/2}}");
  }

  @Test
  public void testFindInstanceWithComplexVariables() {
    // only the variables in the inequalities are real numbers
    check("FindInstance(x^2==-1&&0<y<1,{x,y})", //
        "{{x->-I,y->1/2}}");
    check("FindInstance(x^2==-9&&y>2,{y,x})", //
        "{{y->3,x->-I*3}}");
    check("FindInstance(x^2==-1&&0<y<1,{x,y},Reals)", //
        "{}");
    check("FindInstance(x^2==-1&&0<y<1&&y>2,{x,y})", //
        "{}");
    check("FindInstance(0<x<1&&x^2==4,x)", //
        "{}");
    // the condition connects a real and a complex variable
    check("FindInstance(x^2==-y&&1<y<2,{x,y})", //
        "FindInstance(x^2==-y&&1<y<2,{x,y})");
  }

  /** Over the reals an instance has real values only, and all variables get a value. */
  @Test
  public void testRealInstances() {
    check("FindInstance(x^2==-9,x,Reals)", //
        "{}");
    check("FindInstance(x^4==16,x,Reals,3)", //
        "{{x->-2},{x->2}}");
    check("FindInstance(Sin(x)==3,x,Reals)", //
        "{}");
    check("FindInstance(x^2<0,x,Reals)", //
        "{}");
    check("FindInstance(x+y==5,{x,y},Reals)", //
        "{{x->0,y->5}}");
    check("FindInstance(x^2+y^2==4,{x,y},Reals)", //
        "{{x->0,y->-2}}");
    check("FindInstance(x*y==2,{x,y},Reals)", //
        "{{x->1,y->2}}");
    check("FindInstance(x^2+4==0||x==7,x,Reals)", //
        "{{x->7}}");
  }

  /** Without a condition every number of the domain is an instance, a truth value is none. */
  @Test
  public void testTrueInNumberDomain() {
    check("FindInstance(True,x,Reals)", //
        "{{x->0}}");
    check("FindInstance(True,{x,y},Integers,3)", //
        "{{x->0,y->0},{x->1,y->1},{x->-1,y->-1}}");
    check("FindInstance(True,x,Primes,3)", //
        "{{x->2},{x->3},{x->5}}");
    check("FindInstance(False,x,Reals)", //
        "{}");
  }
}
