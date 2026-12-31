package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** All solutions of a transcendental equation in a bounded region or interval. */
public class AnalyticZerosTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testExactSolutionsInADisk() {
    // the members of the known families, without a condition
    check("Reduce(E^(2*z)==-1&&Abs(z)<4,z)", //
        "z==-I*1/2*Pi||z==I*1/2*Pi");
    check("Solve(Cos(z)==0&&Abs(z)<5,z)", //
        "{{z->-3/2*Pi},{z->-Pi/2},{z->Pi/2},{z->3/2*Pi}}");
    check("Solve(Sin(z)==3&&Abs(z)<4,z)", //
        "{{z->ArcSin(3)},{z->Pi-ArcSin(3)}}");
    // a boundary which is part of the region
    check("Reduce(E^z==1&&Abs(z)<=2*Pi,z)", //
        "z==-I*2*Pi||z==0||z==I*2*Pi");
    check("Reduce(E^z==1&&0<Abs(z)<2*Pi,z)", //
        "False");
    // no solution in the region
    check("Reduce(E^z==3*z+7&&Abs(z)<1/2,z)", //
        "False");
    check("Solve(E^z==3*z+7&&Abs(z)<1/2,z)", //
        "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRootObjects() {
    check("Reduce(Sin(z)==z/3&&Abs(z)<3,z)", //
        "z==Root({-#1/3+Sin(#1)&,-2.27886})||z==0||z==Root({-#1/3+Sin(#1)&,2.27886})");
    // the approximations solve the equation
    check("Max(Abs(E^z-3*z/.NSolve(E^z==3*z&&Abs(z)<12,z)))<10^-10", //
        "True");
    check("Length(NSolve(E^z==3*z&&Abs(z)<12,z))", //
        "4");
    check("Length(NSolve({Sin(z)==4,-10<Re(z)<10,0<Im(z)<5},z))", //
        "3");
    check("N(z/.Solve(E^z==3*z&&Abs(z-1)<1/2,z),20)", //
        "{0.61906128673594511215}");
  }

  @Test
  public void testRealInterval() {
    check("Reduce(Cos(x)==x/2&&0<x<2,x)", //
        "x==Root({-#1/2+Cos(#1)&,1.02987})");
    check("Length(Solve(Tan(x)==2*x&&-8<x<8,x))", //
        "7");
    check("Solve(E^x==x&&-5<x<5,x,Reals)", //
        "{}");
  }

  @Test
  public void testManySolutions() {
    // the change of the argument along the boundary is followed in small steps
    check("Length(NSolve(E^z==1&&Abs(z)<200,z))", //
        "63");
    check("Length(NSolve(Cos(z^2)==z&&Abs(z)<4,z))", //
        "21");
  }

  @Test
  public void testMultipleSolution() {
    check("Reduce((E^z-1)^2*(z-1)==0&&Abs(z)<3,z)", //
        "z==0||z==1");
    check("Reduce(Cos(z)==1&&Abs(z)<7,z)", //
        "z==-2*Pi||z==0||z==2*Pi");
    check("NSolve(z^3*(E^z-1)==0&&Abs(z)<3,z)[[1]]", //
        "{z->0.0}");
  }

  @Test
  public void testComplexStartValueOfRoot() {
    check("Root({E^#1-#1&, 0.31813+1.33724*I})", //
        "Root({E^#1-#1&,0.31813+I*1.33724})");
  }

  @Test
  public void testSolutionsCloseToEachOther() {
    // two simple solutions and not a double one
    check("NSolve(Cosh(z)==1+2*10^-16&&Abs(z)<2,z)", //
        "{{z->-2.*10^-8},{z->2.*10^-8}}");
    check("NSolve(Cosh(z)==1-2*10^-16&&Abs(z)<2,z)", //
        "{{z->I*(-2.*10^-8)},{z->I*2.*10^-8}}");
    check("Length(Solve(Cosh(z)==1+2*10^-16&&Abs(z)<2,z))", //
        "2");
    check("NSolve(Sin(z)^3*(z-2)==0&&Abs(z-1)<3/2,z)", //
        "{{z->0.0},{z->2.0}}");
  }

  @Test
  public void testSolutionsOnTheBoundary() {
    check("NSolve(E^z==5&&Abs(z)<3&&Im(z)>=0,z)", //
        "{{z->1.60944}}");
    check("NSolve(E^z==5&&Abs(z)<3&&Im(z)>0,z)", //
        "{}");
    check("NSolve(E^z==5&&Abs(z)<7&&Re(z)<=Log(5),z)", //
        "{{z->1.60944+I*(-6.28319)},{z->1.60944},{z->1.60944+I*6.28319}}");
    check("NSolve(E^z==5&&Abs(z)<7&&Re(z)<Log(5),z)", //
        "{}");
    // the region is one point or empty
    check("NSolve(Cos(z)==1&&Abs(z)<=0,z)", //
        "{{z->0.0}}");
    check("NSolve(Cos(z)==1&&Abs(z)<0,z)", //
        "{}");
  }

  @Test
  public void testCommonZerosWithTheDenominator() {
    check("NSolve(Sin(2*z)^2/z==0&&Abs(z)<2,z)", //
        "{{z->-1.5708},{z->1.5708}}");
    check("Reduce(Sin(2*z)^2/z==0&&Abs(z)<2,z)", //
        "z==-Pi/2||z==Pi/2");
    // the pole is next to the solution
    check("Length(NSolve((E^z-1)/(z-10^-11)==0&&Abs(z)<1,z))", //
        "1");
  }

  @Test
  public void testMembersOfPeriodicFamilies() {
    // more solutions than the search isolates
    check("Length(NSolve(Cos(z)==1/3&&Abs(z)<3000,z))", //
        "1910");
    check("Length(NSolve(Cos(z)==3&&Abs(z)<3000,z))", //
        "1910");
    check("Max(Abs(Cos(z)-1/3)/.NSolve(Cos(z)==1/3&&Abs(z)<3000,z))<10^-10", //
        "True");
  }

  @Test
  public void testGammaFunction() {
    check("Reduce(Gamma(z)==24&&Abs(z-5)<1,z)", //
        "z==5");
    check("Solve(Gamma(x)==x&&1/2<x<4,x)", //
        "{{x->1},{x->Root({-#1+Gamma(#1)&,3.56238})}}");
    // the solutions next to the poles and the complex ones
    check("NSolve(Gamma(z)==3/4&&Abs(z)<3,z)", //
        "{{z->-1.64917+I*(-0.568882)},{z->-1.64917+I*0.568882},{z->1.40938+I*(-0.587815)},{z->1.40938+I*0.587815}}");
    check("Length(NSolve(Gamma(z)==4&&Abs(z)<11,z))", //
        "16");
    // a common zero of the numerator and the denominator at the poles
    check("Max(Abs(Gamma(z)*Sin(Pi*z)-2)/.NSolve(Gamma(z)*Sin(Pi*z)==2&&Abs(z)<3,z))"
        + "<10^-9", //
        "True");
  }

  @Test
  public void testInverseFunctionsInADisk() {
    check("Reduce(Sin(z)==5&&Abs(z)<4,z)", //
        "z==ArcSin(5)||z==Pi-ArcSin(5)");
  }

  @Test
  public void testSolutionNextToTheBoundary() {
    check("NSolve(E^z==3&&Abs(z)<Log(3)+10^-11,z)", //
        "{{z->1.09861}}");
    check("NSolve(E^z==3&&Abs(z)<Log(3)-10^-11,z)", //
        "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testGammaFarFromTheOrigin() {
    // the distance of a solution to the pole -18 is less than the one of two machine numbers; the
    // one next to -19 is outside
    check("s=NSolve(Gamma(z)==7&&Abs(z)<19,z); {Length(s),s[[1]],s[[2]]}", //
        "{32,{z->-18.0},{z->-17.0}}");
    check("s=NSolve(Gamma(z)==7&&-20<Re(z)<-15&&-1<Im(z)<1,z,WorkingPrecision->50);"
        + "{Length(s),Max(Abs(Gamma(z)-7)/.s)<10^-20}", //
        "{6,True}");
    // the machine numbers are poles, which are no start values of a Root object
    check("Quiet(Head(Solve(Gamma(z)==7&&Abs(z)<19,z)))", //
        "Solve");
  }

  @Test
  public void testSolutionNextToTheBoundaryOnTheAxis() {
    check("Length(NSolve(Gamma(z)==6&&Abs(z)<10&&Im(z)>=0,z))", //
        "14");
    check("Length(NSolve(Gamma(z)==6&&Abs(z)<10&&Im(z)>0,z))", //
        "2");
  }

  @Test
  public void testReciprocalGammaInATallRegion() {
    check("Table(NSolve(1/Gamma(z)==2&&-1<Re(z)<1/5&&0<Im(z)<h,z),{h,{190,200,250}})", //
        "{{},{},{}}");
    check("s=NSolve(1/Gamma(z)==10^150&&0<Re(z)<1&&200<Im(z)<250,z);"
        + "{Length(s),Max(Abs(10^150*Gamma(z)-1)/.s)<10^-10}", //
        "{3,True}");
  }

  @Test
  public void testMaxRoots() {
    check("NSolve(E^z==5&&Abs(z)<15,z,MaxRoots->2)", //
        "{{z->1.60944},{z->1.60944+I*6.28319}}");
    check("NSolve(E^z==5&&Abs(z)<15,z,MaxRoots->3)", //
        "{{z->1.60944+I*(-6.28319)},{z->1.60944},{z->1.60944+I*6.28319}}");
    check("Length(NSolve(E^z==5&&Abs(z)<15,z,MaxRoots->20))", //
        "5");
    check("NSolveValues(E^z==5*z&&Abs(z)<9,z,MaxRoots->1)", //
        "{0.259171}");
    // two solutions whose absolute values agree in 8 digits
    check("NSolveValues((z-1)*(z-1-10^-8)*(E^z-5)==0&&Abs(z)<3,z,MaxRoots->1)=={1.0}", //
        "True");
    check("NSolveValues((z+1)*(z+1+10^-8)*(E^z-5)==0&&Abs(z)<3,z,MaxRoots->1)-{-1}", //
        "{0.0}");
    // of a conjugate pair the solution above the real axis
    check("NSolveValues(Cosh(z)==1/2&&Abs(z)<5,z,MaxRoots->1)", //
        "{I*1.0472}");
  }

  /** The messages of the first attempt are shown if its solutions are the result. */
  @Test
  public void testMessagesOfARealEquation() {
    check("Check(Solve(Log(t)^2==3&&0<t<9,t,Reals),noted)", //
        "noted");
    check("Quiet(Solve(Log(t)^2==3&&0<t<9,t,Reals))", //
        "{{t->E^(-Sqrt(3))},{t->E^Sqrt(3)}}");
    // no real solution can be lost
    check("Check(Solve(t*E^t==3&&0<t<4,t,Reals),noted)", //
        "{{t->ProductLog(3)}}");
    // there are complex solutions
    check("Check(Solve(t*E^t==3&&0<t<4,t),noted)", //
        "noted");
    // the attempt fails, but all zeros are found
    check("Check(Length(Solve(Sin(t)==t/3&&-3<t<3,t,Reals)),noted)", //
        "3");
    check("Check(Solve(Sin(t+Zeta(t))==Gamma(t)/7&&2<t<5,t,Reals);1,noted)", //
        "noted");
  }

  @Test
  public void testDeferredMessages() {
    final EvalEngine engine = EvalEngine.get();
    final List<Runnable> messages = new ArrayList<>();
    final Errors.CheckScope outer = Errors.enterCheck(false, null);
    try {
      final IExpr value = Errors.deferMessages(messages,
          () -> engine.evaluate(F.List(F.Power(F.C0, F.CN1), F.Quiet(F.Power(F.C0, F.CN2)))));
      assertEquals("{ComplexInfinity,ComplexInfinity}", value.toString());
      // the one in Quiet isn't kept
      assertEquals(1, messages.size());
      assertFalse(outer.isFired());
      messages.forEach(Runnable::run);
      assertTrue(outer.isFired());
    } finally {
      Errors.exitCheck(outer);
    }
  }
}
