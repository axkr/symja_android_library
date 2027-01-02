package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.DMath;

/**
 * Transcendental equations and extrema with inexact numbers: all real roots are found, or none are
 * given if there are infinitely many.
 */
@Order(TestTags.LONG_RUNNING_FIRST)
public class InexactEquationRootsTest extends ExprEvaluatorTestCase {

  @Test
  public void testAllRealRoots() {
    check("Length(Solve(Sin(x)==0.08*x,x,Reals))", //
        "7");
    check("Max(Abs(Sin(x)-0.08*x/.Solve(Sin(x)==0.08*x,x,Reals)))<10^-9", //
        "True");
    check("Length(Solve(Cos(x)==0.2*x,x,Reals))", //
        "3");
    // the same roots as for the exact equation
    check("Length(NSolve(Cos(x)==x/5,x,Reals))", //
        "3");
  }

  @Test
  public void testInfinitelyManyRoots() {
    check("Solve(x*Tan(x)==2.0,x,Reals)", //
        "Solve(x*Tan(x)==2.0,x,Reals)");
    check("Length(EvaluationData(Solve(x*Tan(x)==2.0,x,Reals))[\"MessagesText\"])", //
        "1");
  }

  @Test
  public void testExtremaWithInexactNumbers() {
    // at the interior points and not at the ends of the interval
    check("{v,r}=Maximize({E^(-x)*Sin(4.0*x)*Cos(x),0<x<3},x); "
        + "{Round(v,0.001),Round(x/.r,0.001)}", //
        "{0.661,0.313}");
    check("{v,r}=Minimize({Log(1.0+x)*Sin(2*x),0<=x<=3},x); "
        + "{Round(v,0.001),Round(x/.r,0.001)}", //
        "{-1.22,2.416}");
    // the values are numbers
    check("{v,r}=Maximize({E^(-x^2)*Sin(8.0*x),0<x<1},x); "
        + "{NumberQ(v),Abs(v-E^(-x^2)*Sin(8*x)/.r)<10^-9}", //
        "{True,True}");
  }

  @Test
  public void testFamilies() {
    // the families of the exact equation with inexact numbers
    check("Solve(Cos(x)^2==0.25,x)/.C(1)->0//Length", //
        "4");
    check("Max(Abs(Cos(Table(x/.Solve(Cos(x)^2==0.4,x,Reals)/.C(1)->k,{k,-2,2}))^2-0.4))<10^-9", //
        "True");
    check("Precision(First(x/.Solve(Cos(x)^2==0.25`30,x,Reals)/.C(1)->1))>28", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInstanceOfInfinitelyManyRoots() {
    check("x*Tan(x)-3.0/.FindInstance(x*Tan(x)==3.0,x,Reals)//Chop", //
        "{0}");
    check("Length(FindInstance(x*Tan(x)==3.0,x,Reals,3))", //
        "3");
    check("Chop(Cos(x)^2-0.25/.FindInstance(Cos(x)^2==0.25,x,Reals))", //
        "{0}");
  }

  @Test
  public void testExtremumKeepsPrecision() {
    check("{v,r}=Maximize({E^(-x)*Sin(5.0`30*x)*Cos(x),0<x<3},x); "
        + "{Precision(v)>28,Precision(x/.r)>28,Abs(v-E^(-x)*Sin(5*x)*Cos(x)/.r)<10^-25}", //
        "{True,True,True}");
  }

  @Test
  public void testErrorFunction() {
    check("Length(Solve(Erf(x)==0.6*x,x,Reals))", //
        "3");
    check("Max(Abs(Erf(x)-0.6*x/.NSolve(Erf(x)==0.6*x,x,Reals)))<10^-12", //
        "True");
    check("Chop(Erfc(x)-0.4-x/.NSolve(Erfc(x)==0.4+x,x,Reals))", //
        "{0}");
  }

  @Test
  public void testInfinitelyManyRootsNextToDomainEnd() {
    // x*Log(x) at the end 0 of its domain doesn't stop the count of the roots
    check("NSolve(Cos(x)*Log(1.5+x)+Sin(x)/(1.5+x)==0,x,Reals)", //
        "NSolve(Cos(x)*Log(1.5+x)+Sin(x)/(1.5+x)==0,x,Reals)");
    check("Length(NSolve(Cos(x)*Log(1.5+x)+Sin(x)/(1.5+x)==0&&0<x<10,x,Reals))", //
        "3");
  }

  @Test
  public void testOnlyRealSolutionsMessage() {
    check("EvaluationData(Solve(Cos(x)==0.3*x,x))[\"MessagesText\"]", //
        "{Solve::incs: The set of solutions may not be complete: only the real solutions are proved.}");
    check("EvaluationData(Solve(Cos(x)==0.3*x,x,Reals))[\"MessagesText\"]", //
        "{}");
  }

  @Test
  public void testBesselJ() {
    // the graph of BesselJ(0,x) crosses the line twice on the negative side
    check("TimeConstrained(NSolve(BesselJ(0,x)==0.1*x,x,Reals),20)", //
        "{{x->-3.98248},{x->-3.19884},{x->2.03537}}");
    check("TimeConstrained(NSolve(BesselJ(1,x)==0.3,x,Reals),20)", //
        "{{x->-5.87114},{x->-4.80848},{x->0.630869},{x->3.10237}}");
    check("TimeConstrained(NSolve({BesselJ(3,x)==0,-7<x<7},x,Reals),20)", //
        "{{x->-6.38016},{x->0.0},{x->6.38016}}");
    check("TimeConstrained(NSolve(BesselJ(0,x)==1.5,x,Reals),20)", //
        "{}");
  }

  @Test
  public void testBesselOfNegativeArgument() {
    for (double x : new double[] {0.75, 99.5, 151.25, 1.0e10, 1.0e200}) {
      assertEquals(DMath.besselJ(0, x), DMath.besselJ(0, -x));
      assertEquals(DMath.besselJ(3, x), -DMath.besselJ(3, -x));
      assertEquals(DMath.besselJ(-5, x), -DMath.besselJ(-5, -x));
    }
    for (double x : new double[] {0.75, 99.5, 600.25}) {
      assertEquals(DMath.besselI(2, x), DMath.besselI(2, -x));
      assertEquals(DMath.besselI(1, x), -DMath.besselI(1, -x));
    }
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testStartValuesHaveTimeLimit() {
    // the values of StruveH at large arguments take milliseconds
    check("TimeConstrained(Head(NSolve(StruveH(0,x)==0.1*x,x,Reals)),20)", //
        "List");
  }

  @Test
  public void testEndPointKeepsPrecision() {
    check("Precision(x/.Last(Maximize({x^2-3.5`30*x,0<=x<=5},x)))", //
        "30");
    check("Precision(x/.Last(Maximize({x^2-3.5`30*x,0<=x<=2*Pi},x)))", //
        "30");
    check("Precision(x/.Last(Maximize({x^2-3.5*x,0<=x<=5},x)))", //
        "16");
  }

  @Test
  public void testSearchOnRealLine() {
    // no bounds of the values are known for AiryAi: the real line is searched
    check("NSolve(AiryAi(x)==0.12*x,x,Reals)", //
        "{{x->-3.38489},{x->-2.92097},{x->1.05553}}");
    check("Length(NSolve(AiryBi(x)==0.35,x,Reals))", //
        "3");
    check("EvaluationData(NSolve(AiryBi(x)==0.35,x,Reals))[\"MessagesText\"]", //
        "{Solve::incr: The set of solutions may not be complete: a bounded part of the real line "
            + "was searched.}");
    check("Length(NSolve(BesselY(0,x)==0.2*x,x,Reals))", //
        "2");
    // infinitely many
    check("NSolve(AiryAi(x)==0,x,Reals)", //
        "NSolve(AiryAi(x)==0,x,Reals)");
  }

  @Test
  public void testOverflowIsNoRoot() {
    check("NSolve({BesselI(0,x)==3.5,-900<=x<=900},x,Reals)", //
        "{{x->-2.5805},{x->2.5805}}");
  }

  @Test
  public void testZerosOfBesselJ() {
    check("NSolve(BesselJ(0,2*x)==0,x,Reals)[[2]]", //
        "{x->ConditionalExpression(0.5*BesselJZero(0,C(1)),C(1)∈Integers&&C(1)>=1)}");
    check("Chop(N(BesselJ(3,x)/.NSolve(BesselJ(3,x)==0,x,Reals)/.C(1)->4))", //
        "{0,0,0}");
  }
}
