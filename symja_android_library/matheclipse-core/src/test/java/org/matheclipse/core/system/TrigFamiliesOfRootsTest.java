package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Equations with trigonometric functions of quadratic polynomials, roots and logarithms: the solutions
 * are families which aren't linear in <code>C(1)</code>.
 */
public class TrigFamiliesOfRootsTest extends ExprEvaluatorTestCase {

  @Test
  public void testEqualFunctionsOfQuadratics() {
    check("Solve(Cos(x)==Cos(2*x^2), x)", //
        "{{x->ConditionalExpression(1/4*(1+Sqrt(1-16*Pi*C(1))),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "1/4-Sqrt(1-16*Pi*C(1))/4,C(1)∈Integers)},{x->ConditionalExpression(-1/4-Sqrt(1+\n" //
            + "16*Pi*C(1))/4,C(1)∈Integers)},{x->ConditionalExpression(1/4*(-1+Sqrt(1+16*Pi*C(1))),C(\n" //
            + "1)∈Integers)}}");
    check("Solve(Sin(3*x)==Sin(x^2), x)", //
        "{{x->ConditionalExpression(1/2*(3+Sqrt(9-8*Pi*C(1))),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "3/2-Sqrt(9-8*Pi*C(1))/2,C(1)∈Integers)},{x->ConditionalExpression(-3/2-Sqrt(9+4*Pi+\n" //
            + "8*Pi*C(1))/2,C(1)∈Integers)},{x->ConditionalExpression(1/2*(-3+Sqrt(9+4*Pi+8*Pi*C(\n" //
            + "1))),C(1)∈Integers)}}");
    check("Solve(Cos(x)==Sin(x^2+1), x)", //
        "{{x->ConditionalExpression(1/2*(-1+Sqrt(-3+2*Pi-8*Pi*C(1))),C(1)∈Integers)},{x->ConditionalExpression(-\n" //
            + "1/2-Sqrt(-3+2*Pi-8*Pi*C(1))/2,C(1)∈Integers)},{x->ConditionalExpression(1/2-Sqrt(-\n" //
            + "3+2*Pi+8*Pi*C(1))/2,C(1)∈Integers)},{x->ConditionalExpression(1/2*(1+Sqrt(-3+2*Pi+\n" //
            + "8*Pi*C(1))),C(1)∈Integers)}}");
    check("Solve(Cos(x)==Cos(2*x^2), x, Reals)", //
        "{{x->ConditionalExpression(1/4*(1+Sqrt(1-16*Pi*C(1))),C(1)∈Integers&&C(1)<=0)},{x->ConditionalExpression(\n" //
            + "1/4-Sqrt(1-16*Pi*C(1))/4,C(1)∈Integers&&C(1)<=0)},{x->ConditionalExpression(-1/4-Sqrt(\n" //
            + "1+16*Pi*C(1))/4,C(1)∈Integers&&C(1)>=0)},{x->ConditionalExpression(1/4*(-1+Sqrt(\n" //
            + "1+16*Pi*C(1))),C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Sin(3*x)==Sin(x^2)&&0<x<4, x)", //
        "{{x->3},{x->1/2*(-3+Sqrt(9+4*Pi))},{x->1/2*(-3+Sqrt(9+12*Pi))},{x->1/2*(-3+Sqrt(\n" //
            + "9+20*Pi))},{x->1/2*(-3+Sqrt(9+28*Pi))}}");
  }

  @Test
  public void testEqualTangents() {
    check("Solve(Tan(3*x)==Tan(x+2), x)", //
        "{{x->ConditionalExpression(1+1/2*Pi*C(1),C(1)∈Integers)}}");
    // both sides have poles at the odd multiples of Pi/4, Tan(x) has one at the solution Pi/2
    check("Solve(Tan(2*x)==Tan(6*x), x)", //
        "{{x->ConditionalExpression(1/2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Cot(2*x)==Cot(5*x), x)", //
        "{{x->ConditionalExpression(-Pi/3+Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-\n" //
            + "2/3*Pi+Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Tan(x)==Tan(3*x^2), x)", //
        "{{x->ConditionalExpression(1/6*(1+Sqrt(1-12*Pi*C(1))),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "1/6-Sqrt(1-12*Pi*C(1))/6,C(1)∈Integers)}}");
    check("Solve(Tan(2*x)==Tan(x^2)&&1<x<4, x)", //
        "{{x->1+Sqrt(4+8*Pi)/2},{x->1+Sqrt(4+4*Pi)/2},{x->2}}");
    check("Reduce(Tan(4*x)==Tan(x), x)", //
        "C(1)∈Integers&&x==1/3*Pi*C(1)");
  }

  @Test
  public void testLinearFamiliesInARange() {
    check("Solve(Cos(3*x)==Cos(x+2)&&0<x<4, x)", //
        "{{x->1},{x->-1/2+Pi/2},{x->-1/2+Pi}}");
    check("Solve(Cos(3*x)==Cos(x+2)&&x>5, x)", //
        "{{x->ConditionalExpression(1+Pi*C(1),C(1)∈Integers&&C(1)>4/Pi)},{x->ConditionalExpression(-\n" //
            + "1/2+1/2*Pi*C(1),C(1)∈Integers&&C(1)>11/Pi)}}");
  }

  @Test
  public void testNonlinearFamiliesInARange() {
    check("Solve(Tan(x^2)==-1&&0<x<3, x)", //
        "{{x->Sqrt(3*Pi)/2},{x->Sqrt(7*Pi)/2},{x->Sqrt(11*Pi)/2}}");
    check("Solve(Cos(x^2-x)==1/2&&-2<x<2, x)", //
        "{{x->1/2-Sqrt(1+4/3*Pi)/2},{x->1/2+Sqrt(1+4/3*Pi)/2},{x->1/2-Sqrt(1+20/3*Pi)/2}}");
    check("Solve(Cos(2/x)==0&&1/5<x<2, x)", //
        "{{x->4/(5*Pi)},{x->4/(3*Pi)},{x->4/Pi}}");
    check("Solve(Sin(x^2)==-1/2&&1<x<4, x)", //
        "{{x->Sqrt(7/6*Pi)},{x->Sqrt(11/6*Pi)},{x->Sqrt(19/6*Pi)},{x->Sqrt(23/6*Pi)}}");
    check("Solve(Sin(x^3)==1&&-2<x<2, x)", //
        "{{x->(Pi/2)^(1/3)},{x->-(3/2*Pi)^(1/3)},{x->(5/2*Pi)^(1/3)}}");
    // (-1)^(2/3)*(-Pi)^(1/3) is real
    check("Solve(Cos(x^3)==-1&&-3<x<1, x)", //
        "{{x->-Pi^(1/3)},{x->-(3*Pi)^(1/3)},{x->-(5*Pi)^(1/3)},{x->-(7*Pi)^(1/3)}}");
    check("Solve(Cos(x^4)==0&&0<x<2, x)", //
        "{{x->(Pi/2)^(1/4)},{x->Sqrt(3)*(Pi/2)^(1/4)},{x->(3/2*Pi)^(1/4)},{x->(5/2*Pi)^(1/\n" //
            + "4)},{x->(7/2*Pi)^(1/4)}}");
    // infinitely many solutions
    check("Solve(Cos(2/x)==0&&0<x<2, x)", //
        "{{x->ConditionalExpression(2/(-Pi/2+2*Pi*C(1)),C(1)∈Integers&&1/(-Pi/2+2*Pi*C(1))>\n" //
            + "0&&1/(-Pi/2+2*Pi*C(1))<1)},{x->ConditionalExpression(2/(Pi/2+2*Pi*C(1)),C(1)∈Integers&&1/(Pi/\n" //
            + "2+2*Pi*C(1))>0&&1/(Pi/2+2*Pi*C(1))<1)}}");
  }

  @Test
  public void testFunctionsOfRoots() {
    check("Solve(Cos(Sqrt(x))==1/2, x)", //
        "{{x->ConditionalExpression((Pi/3-2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression((Pi/\n" //
            + "3+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Sin(x^(1/3))==1, x)", //
        "{{x->ConditionalExpression((Pi/2+2*Pi*C(1))^3,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Tan(2*Sqrt(x))==0, x)", //
        "{{x->ConditionalExpression(1/4*Pi^2*C(1)^2,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Sin(Sqrt(x+3))==-1&&0<x<200, x)", //
        "{{x->-3+9/4*Pi^2},{x->-3+49/4*Pi^2}}");
    check("Solve(Cos(1/Sqrt(x))==0, x, Reals)", //
        "{{x->ConditionalExpression(1/(Pi/2-2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression(1/(Pi/\n" //
            + "2+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0)}}");
    // Sqrt(x)-10 takes values below 0
    check("Solve(Sin(Sqrt(x)-10)==0&&0<x<100, x)", //
        "{{x->(10-3*Pi)^2},{x->(10-Pi)^2},{x->(10-2*Pi)^2}}");
  }

  @Test
  public void testFunctionsOfLogarithms() {
    check("Solve(Cos(Log(x))==0, x)", //
        "{{x->ConditionalExpression(E^(-Pi/2+2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(E^(Pi/\n" //
            + "2+2*Pi*C(1)),C(1)∈Integers)}}");
    check("Solve(Sin(3*Log(x))==0&&2<x<30, x)", //
        "{{x->E^(Pi/3)},{x->E^Pi},{x->E^(2/3*Pi)}}");
  }

  @Test
  public void testFunctionsOfExponentials() {
    check("Solve(Sin(E^x)==1, x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(2)+Log(Pi/2+2*Pi*C(1)),C(1)∈Integers&&C(2)∈Integers)}}");
    check("Solve(Cos(2^x)==0, x, Reals)", //
        "{{x->ConditionalExpression(Log(-Pi/2+2*Pi*C(1))/Log(2),C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression(Log(Pi/\n" //
            + "2+2*Pi*C(1))/Log(2),C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Tan(E^x)==0&&-1<x<2, x)", //
        "{{x->Log(Pi)},{x->Log(2*Pi)}}");
    // E^x isn't 0
    check("Solve(Sin(3*E^x)==0, x)", //
        "{{x->ConditionalExpression(I*2*Pi*C(2)+Log(Pi/3+2/3*Pi*C(1)),C(1)∈Integers&&C(2)∈Integers)},{x->ConditionalExpression(\n" //
            + "I*2*Pi*C(2)+Log(2/3*Pi*C(1)),C(1)∈Integers&&C(2)∈Integers&&C(1)!=0)}}");
  }

  @Test
  public void testFamiliesWithoutPoints() {
    // x!=c takes the value c out of the family
    check("Solve(Tan(3*x)==Tan(7*x)&&x!=0, x)", //
        "{{x->ConditionalExpression(Pi*C(1),C(1)∈Integers&&C(1)!=0)},{x->ConditionalExpression(-Pi/\n" //
            + "4+Pi*C(1),C(1)∈Integers)},{x->ConditionalExpression(-3/4*Pi+Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Tan(Sqrt(x))==0&&x!=0, x)", //
        "{{x->ConditionalExpression(Pi^2*C(1)^2,C(1)∈Integers&&C(1)>=0&&Pi^2*C(1)^2!=0)}}");
    check("Solve(Cos(Sqrt(x))==0&&x!=7, x)", //
        "{{x->ConditionalExpression((Pi/2-2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression((Pi/\n" //
            + "2+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Cos(Log(x))==0&&x!=E^(Pi/2), x)", //
        "{{x->ConditionalExpression(E^(-Pi/2+2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(E^(Pi/\n" //
            + "2+2*Pi*C(1)),C(1)∈Integers&&E^(Pi/2+2*Pi*C(1))!=E^(Pi/2))}}");
    check("Solve(Cos(3*x)==Cos(x^2)&&x!=0, x, Reals)", //
        "{{x->ConditionalExpression(1/2*(3+Sqrt(9-8*Pi*C(1))),C(1)∈Integers&&C(1)<=0)},{x->ConditionalExpression(\n" //
            + "3/2-Sqrt(9-8*Pi*C(1))/2,C(1)∈Integers&&C(1)<=0&&3/2-Sqrt(9-8*Pi*C(1))/2!=0)},{x->ConditionalExpression(-\n" //
            + "3/2-Sqrt(9+8*Pi*C(1))/2,C(1)∈Integers&&C(1)>=0)},{x->ConditionalExpression(1/2*(-\n" //
            + "3+Sqrt(9+8*Pi*C(1))),C(1)∈Integers&&C(1)>=0&&1/2*(-3+Sqrt(9+8*Pi*C(1)))!=0)}}");
    check("Solve(Sin(Sqrt(x))==0&&x!=0&&x<150, x)", //
        "{{x->ConditionalExpression((Pi+2*Pi*C(1))^2,C(1)∈Integers&&C(1)>=0&&(Pi+2*Pi*C(1))^\n" //
            + "2<150)},{x->ConditionalExpression(4*Pi^2*C(1)^2,C(1)∈Integers&&C(1)>=0&&4*Pi^2*C(\n" //
            + "1)^2!=0&&C(1)^2<75/(2*Pi^2))}}");
    check("Solve(Sin(Sqrt(x))==0&&x!=Pi^2&&-1<x<150, x)", //
        "{{x->9*Pi^2},{x->0},{x->4*Pi^2}}");
  }

  @Test
  public void testIntegersOfFamilies() {
    // the members of a family which are integers
    check("Solve(Tan(Sqrt(x))==0, x, Integers)", //
        "{{x->0}}");
    check("Solve(Sin(Log(x))==0, x, Integers)", //
        "{{x->1}}");
    check("Solve(Cos(Pi*Sqrt(x))==1, x, Integers)", //
        "{{x->ConditionalExpression(4*C(1)^2,C(1)∈Integers&&C(1)>=0)}}");
    check("Solve(Sin(Sqrt(x))==1/4, x, Integers)", //
        "{}");
    check("Solve(Sin(x^2-9)==0, x, Integers)", //
        "{{x->-3},{x->3}}");
    check("Solve(Tan(3*x)==Tan(7*x), x, Integers)", //
        "{{x->0}}");
    check("Solve(Cos(x-2)==Cos(3), x, Integers)", //
        "{{x->-1},{x->5}}");
  }

  @Test
  public void testCommonPolesOfCot() {
    // both sides have a pole at x==0
    check("Solve(Cot(x)==Cot(2*x^2), x)", //
        "{{x->ConditionalExpression(1/4*(1+Sqrt(1-8*Pi*C(1))),C(1)∈Integers)},{x->ConditionalExpression(\n" //
            + "1/4-Sqrt(1-8*Pi*C(1))/4,C(1)∈Integers&&C(1)!=0)}}");
    check("Solve(Cot(x)==Cot(2*x^2), x, Reals)", //
        "{{x->ConditionalExpression(1/4*(1+Sqrt(1-8*Pi*C(1))),C(1)∈Integers&&C(1)<=0)},{x->ConditionalExpression(\n" //
            + "1/4-Sqrt(1-8*Pi*C(1))/4,C(1)∈Integers&&C(1)<=-1)}}");
    check("Solve(Cot(x)==Cot(x-3*x^2), x, Reals)", //
        "{{x->ConditionalExpression(-Sqrt(Pi/3)*Sqrt(C(1)),C(1)∈Integers&&C(1)>=1)},{x->ConditionalExpression(Sqrt(Pi/\n" //
            + "3)*Sqrt(C(1)),C(1)∈Integers&&C(1)>=1)}}");
  }
}
