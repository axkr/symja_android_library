package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Equations over the reals whose roots are real for single values of the parameters only. */
public class RealSolutionsWithParametersTest extends ExprEvaluatorTestCase {

  @Test
  public void testSolve() {
    // a solution for single values of the parameters only is left out, Reduce gives it
    check("Solve(x^2+4*c^2==0,x,Reals)", //
        "{}");
    check("Solve(x^3==8*c^3,x,Reals)", //
        "{{x->2*c}}");
    check("Solve((x-2)^2+(c-1)^2==0,x,Reals)", //
        "{}");
    check("Solve(x^2-4*a*x+4*a^2+b^2==0,x,Reals)", //
        "{}");
    check("Solve(x^4==16*c^4,x,Reals)", //
        "{{x->-2*c},{x->2*c}}");
  }

  @Test
  public void testReduce() {
    check("Reduce(x^2+4*c^2==0,x,Reals)", //
        "c==0&&x==0");
    check("Reduce((x+c)^2+9==0,x,Reals)", //
        "False");
    check("Reduce((x-c)^2+4*b^2==0,x,Reals)", //
        "b==0&&x==c");
    check("Reduce(x^2-2*x+c^2+1==0,x,Reals)", //
        "c==0&&x==1");
  }

  @Test
  public void testInverseGammaRegularizedAtTheEnds() {
    check("InverseGammaRegularized(7/2,0,1)", //
        "Infinity");
    check("InverseGammaRegularized(7/2,0,0)", //
        "0");
    check("InverseGammaRegularized(a,0,1)", //
        "InverseGammaRegularized(a,0,1)");
  }

  @Test
  public void testSystemsWithRealPoints() {
    // y==I*(x-3) is real for x==3 only
    check("Solve({(x-3)^2+(y+1)^2==0,z==x*y},{x,y,z},Reals)", //
        "{{x->3,y->-1,z->-3}}");
    check("Solve({x^2+y^2==0,z^2+w^2==0},{x,y,z,w},Reals)", //
        "{{x->0,y->0,z->0,w->0}}");
    check("Solve({(x^2-9)^2+y^2==0,z==2+x*y},{x,y,z},Reals)", //
        "{{x->-3,y->0,z->2},{x->3,y->0,z->2}}");
    check("Solve(x^2-4*a*x+5*a^2-4*a+4==0,{x,a},Reals)", //
        "{{x->4,a->2}}");
    check("NSolve({(x-3)^2+(y+1)^2==0,z==x-y},{x,y,z},Reals)", //
        "{{x->3.0,y->-1.0,z->4.0}}");
    // no real point, a pole at the point, and a parameter in place of the variable
    check("Solve({(x^2+3)^2+y^2==0,z==x-1},{x,y,z},Reals)", //
        "{}");
    check("Solve({x^2+(y-2)^2==0,z*x==3},{x,y,z},Reals)", //
        "{}");
    check("Solve({x^2+y^2==0,z==x-4},{x,y},Reals)", //
        "{}");
  }

  @Test
  public void testRealPointOnRealSolution() {
    // the complex factors of x^3+8*y^3 are real at the origin, which lies on the real line
    check("Solve({x^3+8*y^3==0,z==3*x},{x,y,z},Reals)", //
        "{{y->-x/2,z->3*x}}");
  }

  @Test
  public void testAbsNeedsCondition() {
    check("Solve(Abs(x+2)==c,x,Reals)", //
        "{{x->ConditionalExpression(-2-c,c>=0)},{x->ConditionalExpression(-2+c,c>=0)}}");
    check("Solve(Abs(2*x-1)==3-c,x,Reals)", //
        "{{x->ConditionalExpression(1/2*(-2+c),c<=3)}," //
            + "{x->ConditionalExpression(1/2*(4-c),c<=\n" //
            + "3)}}");
    check("Solve(Abs(x+2)==c,x,Reals,Assumptions->c<0)", //
        "{}");
  }

  @Test
  public void testRootsBetweenZerosOfDiscriminant() {
    check("Solve(x^3-12*x+c==0,x,Reals)", //
        "{{x->Root(c-12*#1+#1^3&,1,0)},{x->ConditionalExpression(Root(c-12*#1+#1^3&,2,0)," //
            + "-\n" //
            + "16<=c<=16)},{x->ConditionalExpression(Root(c-12*#1+#1^3&,3,0),-16<=c<=16)}}");
    check("Solve(x^3+4*x==c,x,Reals)", //
        "{{x->Root(-c+4*#1+#1^3&,1,0)}}");
    check("Solve(x^3+p*x+q==0,x,Reals)", //
        "{{x->Root(q+p*#1+#1^3&,1,0)},{x->ConditionalExpression(Root(q+p*#1+#1^3&,2,0)," //
            + "-4*p^\n" //
            + "3-27*q^2>=0)},{x->ConditionalExpression(Root(q+p*#1+#1^3&,3,0)," //
            + "-4*p^3-27*q^2>=0)}}");
    check("Solve(x^5-5*x==c,x,Reals)", //
        "{{x->Root(-c-5*#1+#1^5&,1,0)},{x->ConditionalExpression(Root(-c-5*#1+#1^5&,2,0)," //
            + "-\n" //
            + "4<=c<=4)},{x->ConditionalExpression(Root(-c-5*#1+#1^5&,3,0),-4<=c<=4)}}");
    check("Solve(x^3-12*x+c==0,x,Reals)/.c->11//N", //
        "{{x->-3.8541},{x->1.0},{x->2.8541}}");
    check("Solve(x^3==c,x,Reals)", //
        "{{x->Surd(c,3)}}");
  }

  @Test
  public void testInverseGammaRegularizedInexactZero() {
    check("InverseGammaRegularized(2.5,1.0)", //
        "0.0");
    check("InverseGammaRegularized(5/2,1)", //
        "0");
  }

  @Test
  public void testRootsOfFactors() {
    check("Solve((x-1)*(x^3+4*x+c)==0,x,Reals)", //
        "{{x->1},{x->Root(c+4*#1+#1^3&,1,0)}}");
    check("Solve((x^2+1)*(x^3+4*x+c)==0,x,Reals)", //
        "{{x->Root(c+4*#1+#1^3&,1,0)}}");
  }

  @Test
  public void testAssumptionsOnTheVariable() {
    check("Solve(Abs(2*x)==c,x,Reals,Assumptions->x>0)", //
        "{{x->ConditionalExpression(c/2,c>0)}}");
    check("Solve(Abs(2*x)==c,x,Reals,Assumptions->x<0)", //
        "{{x->ConditionalExpression(-c/2,c>0)}}");
    check("Solve(Abs(2*x)==c,x,Reals,MaxRoots->1,Assumptions->x>0)", //
        "{{x->ConditionalExpression(c/2,c>0)}}");
    check("Assuming(x>2,Solve(Abs(x-2)==c,x,Reals))", //
        "{{x->ConditionalExpression(2+c,c>0)}}");
  }

  @Test
  public void testAssumptionsOnRootsWithParameters() {
    // the first real root is negative for every c, the other ones are positive
    check("Solve(x^5-c*x+3==0,x,Reals,Assumptions->x<0)", //
        "{{x->Root(3-c*#1+#1^5&,1,0)}}");
    check("Length(Solve(x^5-c*x+3==0,x,Reals,Assumptions->x>0))", //
        "2");
    check("Solve(x^5-c*x+3==0,x,Reals,Assumptions->x>0)/.c->10//N", //
        "{{x->0.300244},{x->1.69369}}");
    // the sign depends on c
    check("Solve(x^3+4*x+c==0,x,Reals,Assumptions->x>0)", //
        "{{x->ConditionalExpression(Root(c+4*#1+#1^3&,1,0),Root(c+4*#1+#1^3&,1,0)>0)}}");
  }
}
