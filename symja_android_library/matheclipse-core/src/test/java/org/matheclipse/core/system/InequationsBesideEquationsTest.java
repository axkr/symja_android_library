package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>Reduce</code> and <code>Solve</code> with inequations beside an equation with parameters, a periodic equation or a modulus.
 */
public class InequationsBesideEquationsTest extends ExprEvaluatorTestCase {

  @Test
  public void testParameterCasesAreKept() {
    // for b==0&&c==0 every other t is a solution
    check("Reduce(b*t==c&&t!=2,t)", //
        "(b!=0&&2*b!=c&&t==c/b)||(b==0&&c==0&&t!=2)");
    check("Reduce(b*t==0&&t!=3,t)", //
        "(b!=0&&t==0)||(b==0&&t!=3)");
    check("Reduce(b*t^2==1&&t!=2,t)", //
        "(b!=0&&t==-1/Sqrt(b))||(b!=0&&b!=1/4&&t==1/Sqrt(b))");
    check("Reduce(b*t^2+c*t==0&&t!=0,t)", //
        "(b!=0&&c!=0&&t==-c/b)||(b==0&&c==0&&t!=0)");
    check("Reduce({t^2==b,t!=c},t)", //
        "(Sqrt(b)+c!=0&&t==-Sqrt(b))||(c!=Sqrt(b)&&t==Sqrt(b))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRelationsOverReals() {
    check("Reduce({t^2==b,Sqrt(t)!=0},t,Reals)", //
        "b>0&&t==Sqrt(b)");
    check("Reduce({b*t==c,t>0},t,Reals)", //
        "(((b<0&&c<0)||(b>0&&c>0))&&t==c/b)||(b==0&&c==0&&t>0)");
    check("Reduce(b*t^2==1&&t>1/3,t,Reals)", //
        "b>0&&b<9&&t==1/Sqrt(b)");
    check("Reduce({b*t==c,t!=0},t,Reals)", //
        "(b!=0&&c!=0&&t==c/b)||(b==0&&c==0&&(t<0||t>0))");
  }

  @Test
  public void testDenominatorOfParameter() {
    check("Reduce(t/b==3,t)", //
        "b!=0&&t==3*b");
    check("Reduce(3/b!=0,b)", //
        "b!=0");
  }

  @Test
  public void testFamiliesWithoutOneMember() {
    check("Reduce(Exp(t)==1&&t!=0,t)", //
        "C(1)∈Integers&&C(1)!=0&&t==I*2*Pi*C(1)");
    check("Reduce(Exp(t)==3&&t!=0,t)", //
        "C(1)∈Integers&&t==I*2*Pi*C(1)+Log(3)");
    check("Reduce(Sin(2*t)==0&&t!=0,t)", //
        "(C(1)∈Integers&&C(1)!=0&&t==Pi*C(1))||(C(1)∈Integers&&t==Pi/2+Pi*C(1))");
    check("Reduce(Sin(t)==0&&t!=Pi/3,t,Reals)", //
        "C(1)∈Integers&&t==Pi*C(1)");
  }

  @Test
  public void testInequationsAlone() {
    check("Reduce(Sqrt(t)!=3&&t!=4,t)", //
        "t!=4&&t!=9");
    check("Reduce(Sqrt(b)!=-2,b)", //
        "True");
    check("Reduce(Exp(t)!=1&&-2<t<2,t,Reals)", //
        "(t>-2&&t<0)||(t>0&&t<2)");
    check("Reduce(s!=t!=u,{s,t,u})", //
        "t!=s&&u!=s&&u!=t");
    check("Reduce(Unequal(s,t,u)&&s==4&&t==2,{s,t,u})", //
        "s==4&&t==2&&4!=u&&2!=u");
  }

  @Test
  public void testModulus() {
    check("Reduce({s+t==1,s!=t},{s,t},Modulus->5)", //
        "(s==0&&t==1)||(s==1&&t==0)||(s==2&&t==4)||(s==4&&t==2)");
    check("Reduce(t!=3,t,Modulus->4)", //
        "t==0||t==1||t==2");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolve() {
    check("Solve(Exp(t)==1&&t!=0,t)", //
        "{{t->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers&&C(1)!=0)}}");
    check("Solve(Exp(t)==3&&t!=0,t)", //
        "{{t->ConditionalExpression(I*2*Pi*C(1)+Log(3),C(1)∈Integers)}}");
    check("Solve(Sin(t)==0&&t!=0,t)", //
        "{{t->ConditionalExpression(2*Pi*C(1),C(1)∈Integers&&C(1)!=0)},{t->ConditionalExpression(Pi+\n"//
            + "2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(t)==0&&t!=Pi&&t!=5,t)", //
        "{{t->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)},{t->ConditionalExpression(Pi+\n"//
            + "2*Pi*C(1),C(1)∈Integers&&C(1)!=0)}}");
    check("Solve(s*t==2&&s!=1,{s,t})", //
        "{{t->ConditionalExpression(2/s,s!=1)}}");
    check("Solve(Cos(Sqrt(t))==0&&t!=5,t)", //
        "{{t->ConditionalExpression((Pi/2-2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=1)},{t->ConditionalExpression((Pi/\n"//
            + "2+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Cos(Sqrt(t))==0&&t!=Pi^2/4,t)", //
        "{{t->ConditionalExpression((Pi/2-2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=1)},{t->ConditionalExpression((Pi/\n"//
            + "2+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0&&C(1)!=0)}}");
    check("Solve(Sin(Log(t))==0&&t!=1,t)", //
        "{{t->ConditionalExpression(E^(Pi+2*Pi*C(1)),C(1)∈Integers)},{t->ConditionalExpression(E^(\n"//
            + "2*Pi*C(1)),C(1)∈Integers&&C(1)!=0)}}");
    check("Solve(Sin(Log(t))==0&&t!=3,t)", //
        "{{t->ConditionalExpression(E^(Pi+2*Pi*C(1)),C(1)∈Integers)},{t->ConditionalExpression(E^(\n"//
            + "2*Pi*C(1)),C(1)∈Integers)}}");
    check("Solve(t!=1!=3&&t^2==9,t)", //
        "{{t->-3}}");
    check("Solve(t^2+4==0&&t!=2*I,t,Reals)", //
        "{}");
  }

  @Test
  public void testSystemWithoutEquations() {
    // every point near a solution is a solution, too
    check("Solve(t*(t-3)!=0,t)", //
        "{{}}");
    check("Solve(u^2+v^2<7,{u,v},Reals)", //
        "{{}}");
    check("Solve(u-v!=4)", //
        "{{}}");
    // t==6 isn't among the values of the other branch
    check("Solve(t==6||t>8,t)", //
        "{{t->6},{}}");
    check("Solve(t==9||t>8,t)", //
        "{{}}");
    check("Solve(t>2&&t<=7,t)", //
        "{{}}");
    check("Solve(t>3&&t<2,t)", //
        "{}");
    check("Solve(t^2<0,t,Reals)", //
        "{}");
    check("Solve(t^2<=0,t,Reals)", //
        "{{t->0}}");
    // only if the parameter s is real
    check("Solve(t>s,t)", //
        "{}");
    check("Solve(3<t<6,t,Integers)", //
        "{{t->4},{t->5}}");
    check("Solve(t!=2,t,Modulus->3)", //
        "{{t->0},{t->1}}");
    check("SolveValues({t!=3,s!=1},{t,s})", //
        "{{t,s}}");
    check("NSolve(t>2.5,t,Reals)", //
        "{{}}");
  }

  @Test
  public void testInequationsWithParameters() {
    check("Solve(t!=3*b,t)", //
        "{{}}");
    check("Solve(b*t!=2,t)", //
        "{{}}");
    check("Solve(b!=2,t)", //
        "{{}}");
    check("Solve(t!=Cos(t),t)", //
        "{{}}");
    // one of the sides is equal at every point
    check("Solve(Sqrt(t^2)!=t&&Sqrt(t^2)!=-t,t)", //
        "Solve(Sqrt(t^2)!=t&&Sqrt(t^2)!=-t,t)");
    // the sides are equal everywhere
    check("Solve(Sin(t)^2+Cos(t)^2!=1,t)", //
        "{}");
  }

  @Test
  public void testFractionWithoutResidue() {
    // 1/7 has no value modulo 7, but 7*t==2 has no solution
    check("Solve(t==2/7,t,Modulus->7)", //
        "{}");
    check("Solve(t/3==2/3,t,Modulus->9)", //
        "{{t->2}}");
    check("Reduce(t==2/7,t,Modulus->7)", //
        "Reduce(t==2/7,t,Modulus->7)");
    check("Solve({t^2==4,t!=1/3},t,Modulus->3)", //
        "Solve({t^2==4,t!=1/3},t,Modulus->3)");
    check("Solve(3*t==1/2,t,Modulus->4)", //
        "{}");
    check("Reduce(t!=1/3,t,Modulus->3)", //
        "Reduce(t!=1/3,t,Modulus->3)");
    check("Reduce(t==1/2,t,Modulus->7)", //
        "t==4");
    check("Solve(t==1/2,t,Modulus->7)", //
        "{{t->4}}");
  }
}
