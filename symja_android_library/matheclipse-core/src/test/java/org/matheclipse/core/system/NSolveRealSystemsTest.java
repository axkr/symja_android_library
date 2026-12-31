package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * All real solutions of transcendental systems, also at points where the curves touch each other.
 */
public class NSolveRealSystemsTest extends ExprEvaluatorTestCase {

  @Test
  public void testTouchingCurves() {
    check("NSolve({t*E^s==1,t+s==1},{t,s},Reals)", //
        "{{t->1.0,s->0.0}}");
    check("NSolve({Cos(t)==s,t^2/16+s^2==1},{t,s},Reals)", //
        "{{t->-2.47458,s->-0.785671},{t->0.0,s->1.0},{t->2.47458,s->-0.785671}}");
    check("NSolve({E^t+E^s+E^u==6,t+s+u==Log(8),t==s},{t,s,u},Reals)", //
        "{{t->0.693147,s->0.693147,u->0.693147}}");
    check("NSolve({Log(t)+Log(s)==0,t+s==2},{t,s},Reals)", //
        "{{t->1.0,s->1.0}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testFactorsOfAnEquation() {
    check("NSolve({t*E^(t^2)==3*s^2,s*E^(s^2)==3*t*s},{t,s},Reals)", //
        "{{t->0.0,s->0.0},{t->0.387269,s->-0.387269},{t->0.387269,s->0.387269},{t->1.08737,s->-1.08737},{t->1.08737,s->1.08737}}");
    check("NSolve({Sin(t)==Sin(s),t^2+s^2==9},{t,s},Reals)", //
        "{{t->-2.99649,s->-0.145104},{t->-2.12132,s->-2.12132},{t->-0.145104,s->-2.99649},{t->0.145104,s->2.99649},{t->2.12132,s->2.12132},{t->2.99649,s->0.145104}}");
    check("NSolve({Sin(t+s)==0,t^2+s^2==4},{t,s},Reals)", //
        "{{t->-1.41421,s->1.41421},{t->1.41421,s->-1.41421}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testWithoutDomain() {
    check("NSolve({Sin(t)==s,12*s==t},{t,s})", //
        "{{t->-8.62301,s->-0.718584},{t->-6.89531,s->-0.574609},{t->-2.89771,s->-0.241476},{t->0.0,s->0.0},{t->2.89771,s->0.241476},{t->6.89531,s->0.574609},{t->8.62301,s->0.718584}}");
    check("NSolve({E^t==s,t^2+s^2==5},{t,s})", //
        "{{t->-2.2335,s->0.107153},{t->0.74576,s->2.10804}}");
    check("NSolve({E^t+E^s==5,t-s==1},{t,s})", //
        "{{t->1.29618,s->0.296176}}");
    check("NSolve({Cos(t)==Cos(s),t^2+s^2==4},{t,s})", //
        "{{t->-1.41421,s->-1.41421},{t->-1.41421,s->1.41421},{t->1.41421,s->-1.41421},{t->1.41421,s->1.41421}}");
  }

  @Test
  public void testNoRealSolution() {
    check("NSolve({t*E^s==1,t+s==0},{t,s},Reals)", //
        "{}");
    check("NSolve(t*E^t==-2,t,Reals)", //
        "{}");
    check("NSolve(t*E^(1/3-t)==1,t,Reals)", //
        "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInfinitelyManySolutions() {
    // no list of single points is complete
    check("NSolve({Tan(t)==s,s==t},{t,s})", //
        "NSolve({Tan(t)==s,s==t},{t,s})");
    check("NSolve({Sin(t)==0,s==2},{t,s},Reals)", //
        "{{t->ConditionalExpression(6.28319*C(1),C(1)∈Integers),s->2.0},{t->ConditionalExpression(3.14159+6.28319*C(\n"//
            + "1),C(1)∈Integers),s->2.0}}");
    check("NSolve({E^t*Sin(s)==0,t==s^2},{t,s},Reals)", //
        "{{t->ConditionalExpression(39.47842*C(1)^2,C(1)∈Integers),s->ConditionalExpression(6.28319*C(\n"//
            + "1),C(1)∈Integers)},{t->ConditionalExpression(9.8696+39.47842*C(1)+39.47842*C(1)^\n"//
            + "2,C(1)∈Integers),s->ConditionalExpression(3.14159+6.28319*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testRealSolutionOnce() {
    // the complex form of the same number isn't another solution
    check("NSolve(3^t==2,t,MaxRoots->1)", //
        "{{t->0.63093}}");
    check("Cases(NSolveValues(2^t==7,t),_Real)", //
        "{2.80735}");
  }

  @Test
  public void testRootsNextToOrigin() {
    // the solutions next to the origin
    check("NSolve(Sin(t)==0.25,t,MaxRoots->4)", //
        "{{t->0.25268},{t->2.88891},{t->-3.39427},{t->-6.03051}}");
    check("Length(NSolve(Tan(t)==4,t))", //
        "16");
    check("NSolveValues((t-2)*Sin(t)==0,t,MaxRoots->4)", //
        "{0.0,2.0,3.14159,-3.14159}");
    check("NSolve(E^(3*t)==5,t,MaxRoots->3)", //
        "{{t->0.536479},{t->0.536479+I*2.0944},{t->0.536479+I*(-2.0944)}}");
    // one factor has no exact solution
    check("NSolveValues((Cos(t)-2*t)*Sin(t)==0,t,MaxRoots->3)", //
        "{0.0,0.450184,3.14159}");
    // undefined for t==0
    check("NSolveValues(Sin(2*t)/t==0,t,MaxRoots->2)", //
        "{1.5708,-1.5708}");
    check("NSolve((E^t-1)/(E^(2*t)-1)==0,t)", //
        "{}");
    // the numbers 1/(k*Pi) approach 0
    check("NSolveValues(Sin(1/t)==0,t,MaxRoots->2)", //
        "{0.31831,0.159155}");
    check("NSolveValues(Sin(t)==0,t,MaxRoots->3,WorkingPrecision->20)", //
        "{0,3.1415926535897932385,-3.1415926535897932385}");
    check("NSolve(Cos(t)==1,t,MaxRoots->Infinity)", //
        "{{t->ConditionalExpression(6.28319*C(1),C(1)∈Integers)}}");
    check("NSolve(Cos(t)==1,t,Reals,MaxRoots->3)", //
        "{{t->ConditionalExpression(6.28319*C(1),C(1)∈Integers)}}");
  }

  @Test
  public void testMultipleSolutionsOfSystems() {
    // the line touches the circle
    check("NSolve({t^2+s^2==4,t==2},{t,s})", //
        "{{t->2.0,s->0.0},{t->2.0,s->0.0}}");
    check("NSolve({t^2+s^2==4,t==2},{t,s},Reals)", //
        "{{t->2.0,s->0.0},{t->2.0,s->0.0}}");
    check("Length(NSolve({t^3==0,s^2==t},{t,s}))", //
        "6");
    check("NSolve({(t-2)^2*(t-5)==0,s==t+1},{t,s})", //
        "{{t->2.0,s->3.0},{t->2.0,s->3.0},{t->5.0,s->6.0}}");
    check("NSolve({(t-3)^2==0,t<4},t)", //
        "{{t->3.0},{t->3.0}}");
    check("NSolve({t^2+s^2==4,t==2},{t,s},MaxRoots->1)", //
        "{{t->2.0,s->0.0}}");
    check("Length(NSolve({t^2+s^2==10,t*s==3},{t,s}))", //
        "4");
    // the value of a variable in coupled equations is listed once
    check("Solve({(t-2)^2==0,s==t+1},{t,s})", //
        "{{t->2,s->3}}");
  }
}
