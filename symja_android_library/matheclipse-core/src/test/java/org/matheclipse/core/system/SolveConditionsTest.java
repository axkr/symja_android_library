package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Solve, NSolve and Reduce with memberships, comparisons and logical connectives. */
public class SolveConditionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testOrderOfUnknowns() {
    check("Solve({x^2+y^2==13,x*y==6,x>y},{x,y})", //
        "{{x->-2,y->-3},{x->3,y->2}}");
    check("Solve({x+y==9,x*y==20,x<y},{x,y})", //
        "{{x->4,y->5}}");
    check("NSolve({x^2+y^2==13,x*y==6,x>y},{x,y})", //
        "{{x->-2.0,y->-3.0},{x->3.0,y->2.0}}");
  }

  @Test
  public void testMemberships() {
    check("NSolve(x^4==16&&NotElement(x,Reals),x)", //
        "{{x->I*(-2.0)},{x->I*2.0}}");
    check("Solve(x^3-6*x^2+11*x-6==0&&Element(x/2,Integers),x)", //
        "{{x->2}}");
    check("Solve(x^4==16&&NotElement(x,Reals),x)", //
        "{{x->-I*2},{x->I*2}}");
    check("Reduce(x^4==16&&NotElement(x,Reals),x)", //
        "x==-I*2||x==I*2");
    check("Reduce(x^2==7&&Element(x,Integers),x)", //
        "False");
  }

  @Test
  public void testLogicalConnectives() {
    check("Solve(Xor(x==2,x==5),x)", //
        "{{x->2},{x->5}}");
    check("Solve(Implies(x==3,x^2==4)&&x^2==9,x)", //
        "{{x->-3}}");
    check("Solve(!(x!=4),x)", //
        "{{x->4}}");
  }

  @Test
  public void testConditionWithParameter() {
    check("Solve(x^2==b&&x>0,x)", //
        "{{x->ConditionalExpression(Sqrt(b),b>0)}}");
    check("Solve(x-c==2&&x>0,x)", //
        "{{x->ConditionalExpression(2+c,c>-2)}}");
  }

  @Test
  public void testSeriesEquation() {
    check("Solve(a*x+b*x^2+O(x)^3==5*x-7*x^2+O(x)^3,{a,b})", //
        "{{a->5,b->-7}}");
    check("Solve(Series(Exp(a*x),{x,0,2})==1+3*x+9/2*x^2+O(x)^3,a)", //
        "{{a->3}}");
  }

  @Test
  public void testUnequalWithComplexParameter() {
    check("Solve({x^2==c,x!=2},x)", //
        "{{x->-Sqrt(c)},{x->ConditionalExpression(Sqrt(c),c!=4)}}");
    check("Solve({x^2==c,x!=0},x)/.c->-9", //
        "{{x->-I*3},{x->I*3}}");
    check("Solve({x*(x-c)==0,x!=0},x)", //
        "{{x->ConditionalExpression(c,c!=0)}}");
    check("Solve({x-3==c,x!=5},x)", //
        "{{x->ConditionalExpression(3+c,c!=2)}}");
  }

  @Test
  public void testConditionKeepsEquation() {
    check("Solve({Abs(x)==c,x>2},x)", //
        "{{x->ConditionalExpression(c,c>2)}}");
    check("Solve({Sqrt(x)==c,x>9},x)", //
        "{{x->ConditionalExpression(c^2,c>3)}}");
    check("Solve({Sqrt(x)==c,x>d},x)", //
        "{{x->ConditionalExpression(c^2,Sqrt(c^2)==c&&c^2>d)}}");
    check("Solve({Abs(x-2)==c,x>0},x)", //
        "{{x->ConditionalExpression(2-c,c>=0&&c<2)},{x->ConditionalExpression(2+c,c>=0)}}");
    check("Solve({Sqrt(x)+x==c,x>0},x)/.{{c->6},{c->-1/8}}", //
        "{{{x->4}},{{x->Undefined}}}");
  }
}
