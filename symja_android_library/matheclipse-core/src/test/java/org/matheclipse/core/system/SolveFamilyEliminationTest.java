package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Solution families over the reals, families with excluded members and eliminated unknowns. */
public class SolveFamilyEliminationTest extends ExprEvaluatorTestCase {

  @Test
  public void testIntegersWithParameters() {
    check("Solve(c*y+d==0,y,Integers)", //
        "Solve(d+c*y==0,y,Integers)");
  }

  @Test
  public void testRealFamiliesWithParameter() {
    check("Solve(Cos(y)==b,y,Reals)", //
        "{{y->ConditionalExpression(-ArcCos(b)+2*Pi*C(1),b>=-1&&b<=1&&C(1)∈Integers)},{y->ConditionalExpression(ArcCos(b)+\n2*Pi*C(1),b>=-1&&b<=1&&C(1)∈Integers)}}");
  }

  @Test
  public void testAbsSystem() {
    check("Solve(Abs(u)+Abs(v)==6&&u==v,{u,v},Reals)", //
        "{{u->-3,v->-3},{u->3,v->3}}");
  }

  @Test
  public void testFamilyWithoutSingularMember() {
    check("Solve((x-5)*Sin(x)/x==0,x)", //
        "{{x->5},{x->ConditionalExpression(2*Pi*C(1),C(1)∈Integers&&C(1)!=0)},{x->ConditionalExpression(Pi+\n2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(x)/(x-Pi)==0,x)", //
        "{{x->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(Pi+\n2*Pi*C(1),C(1)∈Integers&&C(1)!=0)}}");
  }

  @Test
  public void testEliminatedUnknownAsSymbol() {
    check("Solve({u==t+1,v==t^3},v,t)", //
        "{{v->-1+3*u-3*u^2+u^3}}");
  }

  @Test
  public void testEliminateCircular() {
    check("Eliminate({x==5*Cos(t),y==5*Sin(t)},t)", //
        "x^2+y^2==25");
    check("Eliminate({x==Cos(t)+1,y==2*Sin(t)},t)", //
        "-8*x+4*x^2+y^2==0");
    check("Solve({x==2*Cos(s),y==2*Sin(s)},y,{s})", //
        "{{y->-Sqrt(4-x^2)},{y->Sqrt(4-x^2)}}");
  }

  @Test
  public void testHyperbolicRealParameter() {
    // the families with an imaginary period have one real member or none
    check("Solve(Sinh(z)==c,z,Reals)", //
        "{{z->ArcSinh(c)}}");
    check("Solve(Cosh(z)==c,z,Reals)", //
        "{{z->ConditionalExpression(-ArcCosh(c),c>=1)},{z->ConditionalExpression(ArcCosh(c),c>=\n"
            + "1)}}");
    check("Solve(Tanh(z)==c,z,Reals)", //
        "{{z->ConditionalExpression(ArcTanh(c),c>-1&&c<1)}}");
    check("Solve(ArcTan(z)==c,z,Reals)", //
        "{{z->ConditionalExpression(Tan(c),-Pi/2<c<Pi/2)}}");
  }

  @Test
  public void testNonlinearRealFamily() {
    // the square root of Pi/6+2*Pi*C(1) is real for C(1)>=0
    check("Solve(Sin(z^2)==1/2,z,Reals)", //
        "{{z->ConditionalExpression(-Sqrt(Pi/6+2*Pi*C(1)),C(1)∈Integers&&C(1)>=0)},{z->ConditionalExpression(Sqrt(Pi/\n"
            + "6+2*Pi*C(1)),C(1)∈Integers&&C(1)>=0)},{z->ConditionalExpression(-Sqrt(5/6*Pi+2*Pi*C(\n"
            + "1)),C(1)∈Integers&&C(1)>=0)},{z->ConditionalExpression(Sqrt(5/6*Pi+2*Pi*C(1)),C(\n"
            + "1)∈Integers&&C(1)>=0)}}");
    check("Solve(Cos(z^2)==0,z,Reals)", //
        "{{z->ConditionalExpression(-Sqrt(-Pi/2+2*Pi*C(1)),C(1)∈Integers&&C(1)>=1)},{z->ConditionalExpression(Sqrt(-Pi/\n"
            + "2+2*Pi*C(1)),C(1)∈Integers&&C(1)>=1)},{z->ConditionalExpression(-Sqrt(Pi/2+2*Pi*C(\n"
            + "1)),C(1)∈Integers&&C(1)>=0)},{z->ConditionalExpression(Sqrt(Pi/2+2*Pi*C(1)),C(1)∈Integers&&C(\n"
            + "1)>=0)}}");
  }
}
