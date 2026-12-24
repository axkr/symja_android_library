package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The real and complex domains of functions and the solution sets of real inequalities. */
public class RealDomainTest extends ExprEvaluatorTestCase {
  @Test
  public void testEvenFunctions() {
    check("FunctionDomain(Sqrt(Cosh(x)-3), x)", //
        "x<=-ArcCosh(3)||x>=ArcCosh(3)");
    check("FunctionDomain(Sqrt(x^4-81), x)", //
        "x<=-3||x>=3");
    check("FunctionDomain(Log(5-Cosh(x)), x)", //
        "-ArcCosh(5)<x<ArcCosh(5)");
    check("FunctionDomain(Sqrt(Sech(x)-1/3), x)", //
        "-ArcSech(1/3)<=x<=ArcSech(1/3)");
    check("FunctionDomain(1/Sqrt(x^6-64), x)", //
        "x<-2||x>2");
  }

  @Test
  public void testRangeOfInnerFunction() {
    check("FunctionDomain(Sqrt(3-Sqrt(x)), x)", //
        "0<=x<=9");
    check("FunctionDomain(Sqrt(ArcCos(x)-1/2), x)", //
        "-1<=x<=Cos(1/2)");
    check("FunctionDomain(Sqrt(2-ArcCosh(x)), x)", //
        "1<=x<=Cosh(2)");
    check("FunctionDomain(Log(ArcSin(x)+3), x)", //
        "-1<=x<=1");
    check("FunctionDomain(Sqrt(1/2-Erf(x)), x)", //
        "x<=InverseErf(1/2)");
  }

  @Test
  public void testZerosOfCondition() {
    check("FunctionDomain(Sqrt(2*x-Sqrt(x)), x)", //
        "x==0||x>=1/4");
    check("FunctionDomain(Sqrt((x-3)/(x+5)), x)", //
        "x<-5||x>=3");
    check("FunctionDomain(Log((2-x)/(2+x)), x)", //
        "-2<x<2");
    check("FunctionDomain(Sqrt(x^3-4*x), x)", //
        "-2<=x<=0||x>=2");
  }

  @Test
  public void testSpecialFunctions() {
    check("FunctionDomain(PolyLog(2,x), x)", //
        "x<=1");
    check("FunctionDomain(LogGamma(x-1), x)", //
        "x>1");
    check("FunctionDomain(CosIntegral(2*x), x)", //
        "x>0");
    check("FunctionDomain(LogIntegral(x), x)", //
        "0<=x<1||x>1");
    check("FunctionDomain(ProductLog(x), x)", //
        "x>=-1/E");
    check("FunctionDomain(Zeta(x+2), x)", //
        "x<-1||x>-1");
    check("FunctionDomain(EllipticK(x), x)", //
        "x<1");
    check("FunctionDomain(InverseErf(x/2), x)", //
        "-2<x<2");
    check("FunctionDomain(HarmonicNumber(x), x)", //
        "x>=0||x∉Integers");
    check("FunctionDomain(BesselK(0, x), x)", //
        "x>0");
    check("FunctionDomain(Surd(x, 4), x)", //
        "x>=0");
    check("FunctionDomain(Surd(x, 5), x)", //
        "True");
    check("FunctionDomain((-3)^x, x)", //
        "x∈Integers");
    check("FunctionDomain((x-1)^y, {x,y})", //
        "(y∈Integers&&-1+x!=0)||(y∈Integers&&y>=1)||(x>=1&&y>0)||x>1");
  }

  @Test
  public void testComplexDomain() {
    check("FunctionDomain(Zeta(2*x), x, Complexes)", //
        "2*x!=1");
    check("FunctionDomain(ArcSec(x), x, Complexes)", //
        "x!=0");
  }

  @Test
  public void testInequalities() {
    check("Reduce(Cosh(x)>=5, x, Reals)", //
        "x<=-ArcCosh(5)||x>=ArcCosh(5)");
    check("Reduce(Cosh(x)<1/3, x, Reals)", //
        "False");
    check("Reduce(Tanh(x)>1/3, x, Reals)", //
        "x>ArcTanh(1/3)");
  }

  @Test
  public void testUnequal() {
    check("Reduce(Log(x)!=1, x, Reals)", //
        "(x>0&&x<E)||x>E");
    check("Reduce(E^x!=-3, x, Reals)", //
        "True");
    check("Reduce(3^x!=9, x, Reals)", //
        "x<2||x>2");
    check("Reduce(Cosh(x)!=4, x, Reals)", //
        "x<-ArcCosh(4)||(x>-ArcCosh(4)&&x<ArcCosh(4))||x>ArcCosh(4)");
    check("Reduce(Sqrt(x)!=3, x, Reals)", //
        "(x>=0&&x<9)||x>9");
  }

  @Test
  public void testJunctions() {
    check("Reduce(E^x>5&&x<2, x, Reals)", //
        "x>Log(5)&&x<2");
    check("Reduce(Log(x)>2||x<-1, x, Reals)", //
        "x<-1||x>E^2");
    check("Reduce(Log(x)>3&&x<10, x, Reals)", //
        "False");
    check("Reduce(Log(x)!=0&&x>0, x, Reals)", //
        "(x>0&&x<1)||x>1");
  }

  @Test
  public void testBothRootsOfEvenFunction() {
    check("NSolve(Cosh(x)==3, x, Reals)", //
        "{{x->-1.762747174039086},{x->1.762747174039086}}");
    check("NSolve(Cosh(x)==3&&x<0, x, Reals)", //
        "{{x->-1.762747174039086}}");
  }

  @Test
  public void testCountRoots() {
    check("CountRoots(Sin(3*x)-1/2, {x,0,3})", //
        "4");
    check("CountRoots(E^x-3*x, {x,0,3})", //
        "2");
  }

  @Test
  public void testPowerOfTwoFunctions() {
    check("FunctionDomain(x^x,x)", //
        "(x∈Integers&&x<=-1)||x>0");
    check("FunctionDomain((x-2)^x,x)", //
        "x∈Integers||x>=2");
    check("FunctionDomain((x^2-2)^x,x)", //
        "(x∈Integers&&x>=-1&&x<=1)||x<-Sqrt(2)||x>=Sqrt(2)");
    check("FunctionDomain(x^x*Log(x+4),x)", //
        "((x∈Integers&&x<=-1)||x>0)&&x>-4");
    check("FunctionDomain(x^x+Sqrt(x-3),x)", //
        "x>=3");
    check("FunctionDomain((x^2+1)^x,x)", //
        "True");
    check("Maximize(x^(1/x),x)", //
        "{E^(1/E),{x->E}}");
    check("Minimize(x^x,x)", //
        "{E^(-1/E),{x->1/E}}");
  }

  @Test
  public void testPeriodicFamilies() {
    check("FunctionDomain(Log(Cos(x)-1/2),x)", //
        "C(1)∈Integers&&x>-Pi/3+2*Pi*C(1)&&x<Pi/3+2*Pi*C(1)");
    check("Reduce(Tan(x)>1,x,Reals)", //
        "C(1)∈Integers&&x>Pi/4+Pi*C(1)&&x<Pi/2+Pi*C(1)");
    check("Reduce(Tan(x)<3&&0<x<Pi,x,Reals)", //
        "(x>0&&x<ArcTan(3))||(x>Pi/2&&x<Pi)");
    check("Reduce(Sec(x)>2&&0<x<2*Pi,x,Reals)", //
        "(x>Pi/3&&x<Pi/2)||(x>3/2*Pi&&x<5/3*Pi)");
    check("Reduce(Cot(2*x)>=1&&0<=x<=2,x,Reals)", //
        "(x>0&&x<=Pi/8)||(x>Pi/2&&x<=5/8*Pi)");
    check("NSolve(Sin(x)==1/5,x,Reals)", //
        "{{x->ConditionalExpression(2.94023+6.28319*C(1),C(1)∈Integers)},{x->ConditionalExpression(0.201358+6.28319*C(\n1),C(1)∈Integers)}}");
    check("NSolve(Cos(2*x)==0.4,x,Reals)", //
        "{{x->ConditionalExpression(-0.57964+3.14159*C(1),C(1)∈Integers)},{x->ConditionalExpression(0.57964+3.14159*C(\n1),C(1)∈Integers)}}");
    check("NSolve(Cos(x)==3,x,Reals)", //
        "{}");
  }

  @Test
  public void testChainsOfFunctions() {
    check("Reduce(1/Log(x)>3,x,Reals)", //
        "x>1&&x<E^(1/3)");
    check("Reduce(E^(1/x)>5,x,Reals)", //
        "x>0&&x<1/Log(5)");
    check("Reduce(E^(1/x)==5,x,Reals)", //
        "x==1/Log(5)");
    check("Reduce(1/(E^x-3)<1,x,Reals)", //
        "x<Log(3)||x>Log(4)");
    check("Reduce(E^Sech(x)<1,x,Reals)", //
        "False");
    check("Reduce(1/Sqrt(1/x+2)<=3,x,Reals)", //
        "x<=-9/17||x>0");
  }

  @Test
  public void testSignsOfProducts() {
    check("Reduce(Sqrt(x-1)/(x-4)>0,x,Reals)", //
        "x>4");
    check("Reduce(Sqrt(x-1)/(x-4)>=0,x,Reals)", //
        "x==1||x>4");
    check("Reduce(Sqrt(x-1)/(x-4)==0,x,Reals)", //
        "x==1");
    check("Reduce(Log(x)/(x-4)<0,x,Reals)", //
        "x>1&&x<4");
    check("Reduce((x-3)*Sqrt(x-2)*Sqrt(4-x)<0,x,Reals)", //
        "x>2&&x<3");
    check("Reduce(y+Sqrt(c)<Infinity,y,Reals)", //
        "True");
    check("Reduce(y/c<Infinity,y,Reals)", //
        "y/c<Infinity");
  }
}
