package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>NSolve</code> gives every real solution of a transcendental system, and all roots of a
 * polynomial of a high degree.
 */
public class CompleteRealRootsTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testOneVariable() {
    check("NSolve(Cos(t)==t/8,t,Reals)", //
        "{{t->-4.16483},{t->-1.79741},{t->1.39547},{t->5.4643},{t->6.83067}}");
    check("Length(NSolve(Cos(t)==t/500,t,Reals))", //
        "319");
    check("NSolve(E^t==t^4,t,Reals)", //
        "{{t->-0.815553},{t->1.42961},{t->8.61317}}");
    check("NSolve(Sin(t)/t==1/4,t,Reals)", //
        "{{t->-2.47458},{t->2.47458}}");
    check("NSolve(Tan(t)==2*t && -6<t<6,t,Reals)", //
        "{{t->-4.60422},{t->-1.16556},{t->0.0},{t->1.16556},{t->4.60422}}");
    check("NSolve(E^t==t-1,t,Reals)", //
        "{}");
  }

  @Test
  public void testDenominatorAtLargeRoot() {
    // the zeros of Sin(t) aren't solutions
    check("NSolve({Sin(2*t)/Sin(t)==0,5000<t<5007},t,Reals)", //
        "{{t->5002.986},{t->5006.128}}");
    check("NSolve({Sin(2*t)/Cos(t)==0,200000<t<200005},t,Reals)//Length", //
        "2");
    check("NSolve({Sin(2*t)/Sin(t)==0,1<t<5},t,Reals)", //
        "{{t->1.5708},{t->4.71239}}");
    check("NSolve({Sin(t)==0,t!=4000*Pi,12560<t<12573},t,Reals)//Length", //
        "4");
  }

  @Test
  public void testMultipleRoot() {
    check("NSolve(E^t==1+t,t,Reals)", //
        "{{t->0.0}}");
    check("NSolve(Cos(t)==1-t^2/2,t,Reals)", //
        "{{t->0.0}}");
    check("NSolve(t==Tanh(t),t,Reals)", //
        "{{t->0.0}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInfinitelyManyRoots() {
    check("NSolve(Cos(t)==E^(-t),t,Reals)", //
        "NSolve(Cos(t)==E^(-t),t,Reals)");
  }

  @Test
  public void testSystem() {
    check("NSolve({E^u==v,u^2+v^2==9},{u,v},Reals)", //
        "{{u->-2.99959,v->0.0498077},{u->1.03522,v->2.81573}}");
    check("NSolve({Sin(u)+v==2,u^2+v^2==5},{u,v},Reals)", //
        "{{u->-0.226499,v->2.22457},{u->1.96068,v->1.07505}}");
    check("NSolve({u*Cos(v)==1,v*Cos(u)==1,u^2+v^2<=9},{u,v},Reals)", //
        "{{u->-2.07393,v->-2.07393},{u->-1.17435,v->2.5897},{u->2.5897,v->-1.17435}}");
  }

  @Test
  public void testLargeRoot() {
    check("NSolve(Log(t)==180,t,Reals)", //
        "{{t->1.48938*10^78}}");
    check("NSolve(Log(Log(t))==5,t,Reals)", //
        "{{t->2.85112*10^64}}");
    check("NSolve(Log(t^2+2)==3+t/7,t,Reals)", //
        "{{t->-3.25757},{t->7.55878},{t->22.80393}}");
    check("NSolve(Sqrt(t)==Log(t)+2/5,t,Reals)", //
        "{}");
  }

  @Test
  public void testPartsWhichAreNotReal() {
    // Log(t) is complex for t<0
    check("NSolve({Abs(Log(t))==4,-20<t<0},t)", //
        "{{t->-11.89316},{t->-0.0840819}}");
    check("NSolve({Abs(Log(t))==4,-20<t<0},t,Reals)", //
        "{}");
    check("NSolve({Log(t)==-2,0<=t<=5},t)", //
        "{{t->0.135335}}");
  }

  @Test
  public void testNegativeBase() {
    check("NSolve({(-3)^t==9,0<t<4},t)", //
        "{{t->2.0}}");
  }

  @Test
  public void testWorkingPrecision() {
    check("NSolve(Cos(t)==t/3,t,Reals,WorkingPrecision->25)", //
        "{{t->-2.938100393970811807658136},{t->-2.663178883363778873230227},{t->1.170120950002626053706043}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHighDegree() {
    check("Length(NSolve(u^150-2*u+1==0,u))", //
        "150");
    check("Max(Abs((u^150-2*u+1)/(150*u^149-2))/.NSolve(u^150-2*u+1==0,u))<10^-14", //
        "True");
    check("Max(Abs((Table(u,{u,1,50})-(u/.NSolve(Expand(Product(u-k,{k,1,50}))==0,u)))))", //
        "0.0");
    check("u/.First(NSolve(LegendreP(36,u)==0,u))", //
        "-0.99783");
    check("NSolve(Expand((u-3)^2*(u^52-u-1))==0,u)//Last", //
        "{u->3.0}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHighDegreeWorkingPrecision() {
    check("r=u/.NSolve(Sum(u^k/k!,{k,0,56})==0,u,WorkingPrecision->30);Length(r)", //
        "56");
    check("r=u/.NSolve(Sum(u^k/k!,{k,0,56})==0,u,WorkingPrecision->30);Max(Abs(Map(Function(z,Sum(z^k/k!,{k,0,56})*56!/z^56),SetPrecision(r,60))))<10^-20", //
        "True");
  }

  @Test
  public void testRootsOfDifferentSize() {
    check("Log(10,Abs(u/.NSolve(10^-1000*u^3+u-1==0,u)))//N//Round", //
        "{500,500,0}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAccuracyOfEveryRoot() {
    // an enclosure which shrinks slowly isn't narrow enough for a root
    check("r=t/.NSolve(Tan(t^3)==1 && 1<t<2,t,Reals);Max(Abs(r-{Surd(5/4*Pi,3),Surd(9/4*Pi,3)}))<10^(-12)", //
        "True");
    check("r=t/.NSolve(Cos(Pi*t^2)^2==1/4 && 3/2<t<7/4,t,Reals);Max(Abs(r-{Sqrt(7/3),Sqrt(8/3)}))<10^(-12)", //
        "True");
  }
}
