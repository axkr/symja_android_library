package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Derivatives of piecewise defined functions: the points between the pieces, conditions which are
 * no intervals, and <code>Clip</code>, <code>Ramp</code> and <code>UnitBox</code>.
 */
public class PiecewiseDerivativeTest extends ExprEvaluatorTestCase {

  @Test
  public void testPointsBetweenPieces() {
    check("D(Piecewise({{t^3,t<0}},t^2),t)", //
        "Piecewise({{3*t^2,t<0},{0,t==0}},2*t)");
    check("D(Piecewise({{t^3,t<0}},t^2),t)/.t->0", //
        "0");
    check("D(Piecewise({{t^4,t<0},{t,t>5}}),t)", //
        "Piecewise({{4*t^3,t<0},{0,t==0||0<t<5},{1,t>5}},Indeterminate)");
    check("D(Piecewise({{Sin(t),t<0},{t,t>=0}}),t)", //
        "Piecewise({{Cos(t),t<0}},1)");
    check("D(Piecewise({{3,t<1},{t^2,t>4}},7),t)", //
        "Piecewise({{0,t<1||1<t<4},{2*t,t>4}},Indeterminate)");
    check("D(Piecewise({{t^2,t<2},{4*t-4,t>=2}}),t)", //
        "Piecewise({{2*t,t<2}},4)");
    check("D(Piecewise({{t^2,t<2},{4*t-3,t>=2}}),t)", //
        "Piecewise({{2*t,t<2},{4,t>2}},Indeterminate)");
    check("D(Piecewise({{(t^2-4)^2,-2<t<2}}),t)", //
        "Piecewise({{0,t<-2||t==-2},{-4*t*(4-t^2),-2<t<2}},0)");
    check("D(Piecewise({{a*t^2,t<0},{b*t,t>=0}}),t)", //
        "Piecewise({{2*a*t,t<0},{b,t>0}},Indeterminate)");
    check("D(Piecewise({{t,2<t<3},{t^2,5<t<6}}),t)", //
        "Piecewise({{0,t<2},{1,2<t<3},{0,3<t<5},{2*t,5<t<6},{0,t>6}},Indeterminate)");
  }

  @Test
  public void testOtherConditions() {
    check("D(Piecewise({{t^2,Cos(t)>0},{t^4,Sin(t)>0}},8),t)", //
        "Piecewise({{2*t,Cos(t)>0},{4*t^3,Sin(t)>0}},0)");
    check("D(Piecewise({{t^3,t>b}},2),t)", //
        "Piecewise({{3*t^2,t>b}},0)");
    check("D(Piecewise({{t^3,b>0}},t),t)", //
        "Piecewise({{3*t^2,b>0}},1)");
    check("D(Piecewise({{7,Sin(t)>0}},t^2),t)", //
        "Piecewise({{0,Sin(t)>0}},2*t)");
  }

  @Test
  public void testClipRampUnitBox() {
    check("D(Clip(t),t)", //
        "Piecewise({{0,t<-1},{1,-1<t<1},{0,t>1}},Indeterminate)");
    check("D(Clip(3*t),t)", //
        "Piecewise({{0,t<-1/3},{3,-1/3<t<1/3},{0,t>1/3}},Indeterminate)");
    check("D(Clip(t,{-2,5}),t)", //
        "Piecewise({{0,t<-2},{1,-2<t<5},{0,t>5}},Indeterminate)");
    check("D(Clip(b*t),t)", //
        "Piecewise({{0,b*t<-1||b*t>1}},b)");
    check("D(Ramp(t-2),t)", //
        "Piecewise({{0,t<2},{1,t>2}},Indeterminate)");
    check("D(UnitBox(3*t),t)", //
        "3*Piecewise({{Indeterminate,3*t==1/2||3*t==-1/2}},0)");
    check("D(Max(t,t^3),t)", //
        "Piecewise({{1,t<-1},{3*t^2,-1<t<0},{1,0<t<1},{3*t^2,t>1}},Indeterminate)");
  }

  @Test
  public void testLogicalFunctions() {
    check("D(u&&v,u)", //
        "1&&0");
    check("D(u||v||w,v)", //
        "0||1||0");
    check("Dt(Indeterminate,t)", //
        "Indeterminate");
  }

  @Test
  public void testExcludedPoint() {
    check("D(Piecewise({{(t^2-9)/(t-3),t!=3}},6),t)", //
        "Piecewise({{(2*t)/(-3+t)+(9-t^2)/(3-t)^2,t!=3}},1)");
    check("D(Piecewise({{Sin(t)/t,t!=0}},1),t)", //
        "Piecewise({{Cos(t)/t-Sin(t)/t^2,t!=0}},0)");
    check("D(Piecewise({{Sin(t)/t,t!=0}},4),t)", //
        "Piecewise({{Cos(t)/t-Sin(t)/t^2,t!=0}},Indeterminate)");
    // the derivative exists at 0 without being continuous there
    check("D(Piecewise({{t^2*Cos(1/t),t!=0}},0),t)", //
        "Piecewise({{2*t*Cos(1/t)+Sin(1/t),t!=0}},0)");
    check("D(Piecewise({{t^3,t!=b}},b^3),t)", //
        "Piecewise({{3*t^2,t!=b}},3*b^2)");
    // the default value counts at the excluded point only
    check("D(Piecewise({{t^2,t!=1}},t),t)", //
        "Piecewise({{2*t,t!=1}},2)");
    check("D(Piecewise({{t^2,t!=3}},t),t)", //
        "Piecewise({{2*t,t!=3}},Indeterminate)");
  }

  @Test
  public void testClipWithOuterValues() {
    check("D(Clip(t,{-1,1},{u,v}),t)", //
        "Piecewise({{0,t<-1},{1,-1<t<1},{0,t>1}},Indeterminate)");
    check("D(Clip(t,{-1,1},{t^2,v}),t)", //
        "Piecewise({{2*t,t<-1},{1,-1<t<1},{0,t>1}},Indeterminate)");
  }
}
