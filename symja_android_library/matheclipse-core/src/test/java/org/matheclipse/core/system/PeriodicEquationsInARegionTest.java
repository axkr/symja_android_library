package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Trigonometric and exponential equations with conditions on the variable: every member of the
 * solution families in the region, and the ranges of inverse functions.
 */
public class PeriodicEquationsInARegionTest extends ExprEvaluatorTestCase {

  @Test
  public void testReduceExponentialFamily() {
    check("Reduce(E^(I*t)==I && 0<=t<=15,t)", //
        "t==Pi/2||t==5/2*Pi||t==9/2*Pi");
    check("Reduce(E^(2*t)==1 && -7<Im(t)<7,t)", //
        "t==-I*2*Pi||t==-I*Pi||t==0||t==I*Pi||t==I*2*Pi");
    check("Reduce(E^t==1 && Abs(t)<13,t)", //
        "t==-I*4*Pi||t==-I*2*Pi||t==0||t==I*2*Pi||t==I*4*Pi");
    check("Reduce(E^(I*t)==I,t)", //
        "C(1)∈Integers&&t==Pi/2+2*Pi*C(1)");
  }

  @Test
  public void testReduceCompositeArgument() {
    check("Reduce(Cos(t^2)==0 && 0<=t<=3,t,Reals)", //
        "t==Sqrt(Pi/2)||t==Sqrt(3/2*Pi)||t==Sqrt(5/2*Pi)");
    check("Reduce(Sin(Sqrt(t))==0 && 0<=t<=50,t,Reals)", //
        "t==0||t==Pi^2||t==4*Pi^2");
    check("Reduce(Cos(1/t)==0 && 1/8<=t<=1,t,Reals)", //
        "t==2/(5*Pi)||t==2/(3*Pi)||t==2/Pi");
    check("Reduce(Sin(2*E^t)==0 && 0<=t<=1,t,Reals)", //
        "t==Log(Pi/2)");
  }

  @Test
  public void testReduceProductOfSineAndCosine() {
    check("Reduce(Sin(t)*Cos(t)==1/2 && 0<t<7,t,Reals)", //
        "t==Pi/4||t==5/4*Pi");
    check("Reduce(Tan(t)==2*Sin(t) && 0<=t<=6,t,Reals)", //
        "t==0||t==Pi/3||t==Pi||t==5/3*Pi");
  }

  @Test
  public void testReduceRangeOfInverseFunction() {
    check("Reduce(Log(t)==3*I,t)", //
        "t==E^(I*3)");
    check("Reduce(Log(t)==5*I,t)", //
        "False");
    check("Reduce(ProductLog(t)==-3,t)", //
        "False");
    check("Reduce(ProductLog(t)==2,t)", //
        "t==2*E^2");
    check("Reduce(ArcSin(t)==-1,t)", //
        "t==-Sin(1)");
    check("Reduce(ArcSin(t)==-2,t)", //
        "False");
  }

  @Test
  public void testSolveRegion() {
    check("Solve(Sin(t)*Cos(t)==1/2 && 0<t<7,t)", //
        "{{t->5/4*Pi},{t->Pi/4}}");
    check("Solve(E^(3*t)==1 && Abs(t)<3,t)", //
        "{{t->-I*2/3*Pi},{t->0},{t->I*2/3*Pi}}");
    check("Solve(Cos(t^2)==0 && 0<t<3,t,Reals)", //
        "{{t->Sqrt(Pi/2)},{t->Sqrt(3/2*Pi)},{t->Sqrt(5/2*Pi)}}");
    check("Solve({Sin(t)==0,{t>1,t<7}},t)", //
        "{{t->Pi},{t->2*Pi}}");
    check("Solve(ProductLog(t)==-3,t)", //
        "{}");
  }

  @Test
  public void testSurd() {
    check("Reduce(Surd(t,4)==3,t,Reals)", //
        "t==81");
    check("Reduce(Surd(t,4)==-3,t,Reals)", //
        "False");
    check("Reduce(Surd(t,6)<=2,t,Reals)", //
        "t>=0&&t<=64");
    check("Reduce(Surd(t,-3)==1/2,t,Reals)", //
        "t==8");
    check("Solve(Surd(t,5)==-2,t,Reals)", //
        "{{t->-32}}");
    check("Solve(Surd(t,4)==b,t,Reals)", //
        "{{t->ConditionalExpression(b^4,b>=0)}}");
    check("Solve(Surd(t,3)^2+Surd(t,3)==6,t,Reals)", //
        "{{t->-27},{t->8}}");
  }

  @Test
  public void testReduceFamilyWithOneBound() {
    check("Reduce(Sin(t)==0 && t>=5,t,Reals)", //
        "C(1)∈Integers&&C(1)>=1&&(t==2*Pi*C(1)||t==Pi+2*Pi*C(1))");
    check("Reduce(Sin(t)==0 && t>2*Pi,t,Reals)", //
        "(C(1)∈Integers&&C(1)>=2&&t==2*Pi*C(1))||(C(1)∈Integers&&C(1)>=1&&t==Pi+2*Pi*C(1))");
    check("Reduce(Tan(2*t)==1 && t<=-3,t,Reals)", //
        "C(1)∈Integers&&C(1)<=-3&&t==Pi/8+1/2*Pi*C(1)");
    check("Solve(Sin(t)==0 && t>5,t,Reals)", //
        "{{t->ConditionalExpression(2*Pi*C(1),C(1)∈Integers&&C(1)>=1)},{t->ConditionalExpression(Pi+\n"
            + "2*Pi*C(1),C(1)∈Integers&&C(1)>=1)}}");
  }

  @Test
  public void testReduceCompositeArgumentWithoutBounds() {
    check("Reduce(Sin(t^2)==1,t,Reals)", //
        "C(1)∈Integers&&C(1)>=0&&(t==-Sqrt(Pi/2+2*Pi*C(1))||t==Sqrt(Pi/2+2*Pi*C(1)))");
    check("Reduce(Sin(1/t)==1,t,Reals)", //
        "(C(1)∈Integers&&C(1)<=-1&&t==1/(Pi/2+2*Pi*C(1)))||(C(1)∈Integers&&C(1)>=0&&t==1/(Pi/\n"
            + "2+2*Pi*C(1)))");
    check("Reduce(Sin(2*Pi*E^t)==0 && t>0,t,Reals)", //
        "(C(1)∈Integers&&C(1)>=2&&t==Log(C(1)))||(C(1)∈Integers&&C(1)>=1&&t==Log(1/2+C(1)))");
    check("Reduce(Sin(Pi*t^3)==0,t,Reals)", //
        "C(1)∈Integers&&(t==Surd(2*C(1),3)||t==Surd(1+2*C(1),3))");
    check("Reduce(Sin(E^t)==0 && t<2,t,Reals)", //
        "t==Log(Pi)||t==Log(2*Pi)");
  }

  @Test
  public void testSeveralEquations() {
    check("Solve(Sin(t)==0 && Cos(t)==1,t)", //
        "{{t->ConditionalExpression(2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(t)==0 && Cos(t)==1 && 0<=t<=15,t)", //
        "{{t->0},{t->2*Pi},{t->4*Pi}}");
    check("Reduce(Sin(t)==0 && Cos(t)==1 && 0<=t<=15,t,Reals)", //
        "t==0||t==2*Pi||t==4*Pi");
  }

  @Test
  public void testSolveWithRealOrImaginaryPart() {
    check("Solve(E^t==1 && Im(t)==0,t)", //
        "{{t->0}}");
    check("Solve(Sin(t)==0 && Im(t)==0,t)", //
        "{{t->ConditionalExpression(Pi*C(1),C(1)∈Integers)}}");
    check("Solve(E^t==1 && Re(t)==0,t)", //
        "{{t->ConditionalExpression(I*2*Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Abs(t-1)==3 && Im(t)==0,t)", //
        "{{t->-2},{t->4}}");
  }

  @Test
  public void testRangeOfPrincipalValues() {
    check("Reduce(ProductLog(2*t)==a,t,Reals)", //
        "a>=-1&&t==1/2*a*E^a");
    check("Reduce(2*Sqrt(t)==a,t)", //
        "(Re(a)>0||(Re(a)==0&&Im(a)>=0))&&t==a^2/4");
    check("Reduce(t^(1/3)==a,t)", //
        "-Pi/3<Arg(a)&&Arg(a)<=Pi/3&&t==a^3");
    // what is compared is real
    check("Reduce(Sqrt(t)==a && a<0,t)", //
        "False");
    check("Reduce(Sqrt(t)==a && a>1,t)", //
        "a>1&&t==a^2");
    check("Reduce(t^(1/3)==a && a<1,t)", //
        "a>=0&&a<1&&t==a^3");
  }

  @Test
  public void testExponentialOfACompositeArgument() {
    check("Reduce(E^(I*t^2)==-1&&0<=t<=4,t)", //
        "t==Sqrt(Pi)||t==Sqrt(3*Pi)||t==Sqrt(5*Pi)");
    check("Reduce(E^(I*t^2)==-1&&t>4,t)", //
        "C(1)∈Integers&&C(1)>=3&&t==Sqrt(Pi+2*Pi*C(1))");
    check("Solve(Cos(1/t)==0&&t>1/7,t,Reals)", //
        "{{t->2/(3*Pi)},{t->2/Pi}}");
  }

  @Test
  public void testProductOfAPolynomialAndACircularFunction() {
    check("Reduce((t-3)*Cos(t)==0,t,Reals)", //
        "t==3||(C(1)∈Integers&&(t==-Pi/2+2*Pi*C(1)||t==Pi/2+2*Pi*C(1)))");
    // the zero of the polynomial is a zero of the sine
    check("Reduce(t^2*Sin(t)==0,t)", //
        "C(1)∈Integers&&(t==2*Pi*C(1)||t==Pi+2*Pi*C(1))");
    check("Reduce(t*(t^2-t)*Sinh(t)*E^t==0,t,Reals)", //
        "t==1||t==0");
    check("Reduce(t*Sin(t)==0&&t>20,t,Reals)", //
        "(C(1)∈Integers&&C(1)>=4&&t==2*Pi*C(1))||(C(1)∈Integers&&C(1)>=3&&t==Pi+2*Pi*C(1))");
    check("Reduce((t^2-3)*(Cos(t)-1/2)==0&&0<t<5,t)", //
        "t==Pi/3||t==Sqrt(3)");
    check("Solve({t*Sin(t)==0,t>20},t,Reals)[[1]]", //
        "{t->ConditionalExpression(2*Pi*C(1),C(1)∈Integers&&C(1)>=4)}");
    check("NSolve({t*Sin(t)==0,t>20},t,Reals)[[2]]", //
        "{t->ConditionalExpression(3.14159+6.28319*C(1),C(1)∈Integers&&C(1)>=3)}");
  }

  @Test
  public void testSeveralOddRoots() {
    check("Solve(Surd(t,3)+Surd(t,9)==10,t,Reals)", //
        "{{t->512}}");
    check("Reduce(Surd(t,5)==Surd(t,3),t,Reals)", //
        "t==-1||t==0||t==1");
    check("Reduce(Surd(t,3)+Surd(t,5)==1,t,Reals)", //
        "t==Root(-1+#1^3+#1^5&,1,0)^15");
  }
}
