package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>Maximize</code> and <code>Minimize</code> of functions of one variable with a singular point at
 * an end of the interval or inside it.
 */
public class SingularExtremaTest extends ExprEvaluatorTestCase {

  @Test
  public void testOneSidedLimits() {
    check("Maximize({Log(t)/t^3, t>0}, t)", //
        "{1/(3*E),{t->E^(1/3)}}");
    check("Maximize({Log(5*t)/t, t>0}, t)", //
        "{5/E,{t->E/5}}");
    check("Maximize({t^(2/t), t>0}, t)", //
        "{E^(2/E),{t->E}}");
    check("Minimize({t*Exp(2/t), t>0}, t)", //
        "{2*E,{t->2}}");
    check("Maximize({ArcTan(3/t), 0<t<2}, t)", //
        "{Pi/2,{t->0}}");
    check("Maximize({Exp(1/t), -2<t<0}, t)", //
        "{1/Sqrt(E),{t->-2}}");
    check("Minimize({Exp(1/t), -2<t<0}, t)", //
        "{0,{t->0}}");
    check("MaxValue({t*Log(3/t), t>0}, t)", //
        "3/E");
  }

  @Test
  public void testUnboundedEnds() {
    check("Minimize({Log(t), 0<t<3}, t)", //
        "{-Infinity,{t->0}}");
    check("Minimize({Log(t)/t^2, t>0}, t)", //
        "{-Infinity,{t->0}}");
    check("Maximize({Log(t)^2, 0<t<3}, t)", //
        "{Infinity,{t->0}}");
    check("Minimize({Log(2-t), t<2}, t)", //
        "{-Infinity,{t->2}}");
    check("Maximize({Tan(t), 0<t<Pi/2}, t)", //
        "{Infinity,{t->Pi/2}}");
    check("Minimize({Tan(t), 0<t<Pi/2}, t)", //
        "{0,{t->0}}");
    check("Maximize({Csc(t), 0<t<Pi}, t)", //
        "{Infinity,{t->0}}");
    check("Maximize({t^(-1/5), 0<t<1}, t)", //
        "{Infinity,{t->0}}");
  }

  @Test
  public void testPolesInside() {
    check("Maximize({Tan(t), 0<=t<=3}, t)", //
        "{Infinity,{t->Pi/2}}");
    check("Minimize({Sec(t), 0<=t<=2}, t)", //
        "{-Infinity,{t->Pi/2}}");
    check("Maximize({1/Log(t), 1/3<t<3}, t)", //
        "{Infinity,{t->1}}");
    check("Minimize({Log(Abs(t-2)), 0<=t<=5}, t)", //
        "{-Infinity,{t->2}}");
    check("Maximize({Csc(t), 1<=t<=2}, t)", //
        "{Csc(1),{t->1}}");
  }

  @Test
  public void testLimitsInside() {
    check("Minimize({Exp(-2/t^2), -1<=t<=1}, t)", //
        "{0,{t->0}}");
    check("Maximize({ArcTan(2/t), -1<t<3}, t)", //
        "{Pi/2,{t->0}}");
    check("Quiet(Maximize({Sin(2*t)/t, -1<=t<=1}, t))", //
        "{2,{t->0}}");
  }

  /** An extremum at an excluded point is only a limit. */
  @Test
  public void testRangeWithOpenEnds() {
    check("FunctionRange({Log(t), 0<t<5}, t, y)", //
        "y<Log(5)");
    check("FunctionRange({Exp(1/t), -3<=t<0}, t, y)", //
        "0<y<=1/E^(1/3)");
    check("FunctionRange({t^2, 0<t<=2}, t, y)", //
        "0<y<=4");
    check("FunctionRange({t^2, -2<t<=2}, t, y)", //
        "0<=y<=4");
    check("FunctionRange({t*(2-t), 0<t<2}, t, y)", //
        "0<y<=1");
  }

  /** The range is the union of the ranges between the poles. */
  @Test
  public void testRangeWithPolesInside() {
    check("FunctionRange({1/t, -2<t<1}, t, y)", //
        "y<-1/2||y>1");
    check("FunctionRange({Tan(t), 0<=t<=3}, t, y)", //
        "y<=Tan(3)||y>=0");
    check("FunctionRange({ArcTan(1/t), -1<t<1}, t, y)", //
        "-Pi/2<y<-Pi/4||Pi/4<y<Pi/2");
    check("FunctionRange({1/(t^2-4), 0<=t<=3}, t, y)", //
        "y<=-1/4||y>=1/5");
    check("FunctionRange({t, 0<t<1||3<=t<4}, t, y)", //
        "0<y<1||3<=y<4");
  }

  /** The pole next to the end of an interval with infinitely many poles. */
  @Test
  public void testNearestPole() {
    check("Maximize({t^2+Tan(t), t>0}, t)", //
        "{Infinity,{t->Pi/2}}");
    check("Maximize({Tan(t), t<-9}, t)", //
        "{Infinity,{t->-7/2*Pi}}");
  }

  @Test
  public void testMessagesOfLimits() {
    // a finite limit at a finite point
    check("Check(Maximize({ArcTan(5/t), 0<t<2}, t), wksol, Maximize::wksol)", //
        "wksol");
    check("Check(Minimize({t, 1<t<3}, t), wksol, Minimize::wksol)", //
        "wksol");
    check("Check(Maximize({Sin(3*t)/t, -1<=t<=1}, t), wksol, Maximize::wksol)", //
        "wksol");
    // unbounded at a finite point
    check("Check(Minimize({Log(t), 0<t<7}, t), natt, Minimize::natt)", //
        "natt");
    check("Check(Maximize({1/(t-1), t>1}, t), natt, Maximize::natt)", //
        "natt");
    // attained
    check("Check(Maximize({Log(t), 0<t<=7}, t), message)", //
        "{Log(7),{t->7}}");
    check("Check(Maximize({Log(t)/t, t>0}, t), message)", //
        "{1/E,{t->E}}");
  }

  /** With infinitely many poles one period of a periodic function has all values. */
  @Test
  @Tag(TestTags.SLOW)
  public void testRangeOfPeriodicFunctions() {
    check("FunctionRange({Tan(t), t>0}, t, y)", //
        "True");
    check("FunctionRange({3*Csc(t), t>2}, t, y)", //
        "y<=-3||y>=3");
    check("FunctionRange({Tan(2*t)^2, t<0}, t, y)", //
        "y>=0");
    check("FunctionRange({Cot(t)+Tan(t), t>=1}, t, y)", //
        "y<=-2||y>=2");
    // not periodic
    check("FunctionRange({t+Tan(t), t>0}, t, y)", //
        "FunctionRange({t+Tan(t),t>0},t,y)");
  }

  /** The critical points of a function with a condition aren't sampled. */
  @Test
  public void testRangeWithoutMessages() {
    check("Check(FunctionRange({1/(3+Sin(t)), t>0}, t, y), message)", //
        "1/4<=y<=1/2");
  }

  /** No integer comes close to a pole or to the end of an interval. */
  @Test
  public void testIntegerPoints() {
    check("Maximize({2/t, -3<=t<=4&&Element(t,Integers)}, t)", //
        "{2,{t->1}}");
    check("Minimize({Log(t), 0<t<6}, t, Integers)", //
        "{0,{t->1}}");
    check("Maximize({Tan(t), 0<=t<=3&&Element(t,Integers)}, t)", //
        "{Tan(1),{t->1}}");
    check("FunctionRange({2/t, -3<=t<=4&&Element(t,Integers)}, t, y)", //
        "-2<=y<=2");
    check("FunctionRange({1/(t-1/3), Element(t,Integers)}, t, y)", //
        "FunctionRange({1/(-1/3+t),t∈Integers},t,y)");
  }
}
