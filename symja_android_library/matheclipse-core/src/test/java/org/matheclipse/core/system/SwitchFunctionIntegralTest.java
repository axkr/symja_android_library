package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Continuous antiderivatives of functions which switch between branches. */
public class SwitchFunctionIntegralTest extends ExprEvaluatorTestCase {

  @Test
  public void testMaxMin() {
    check("Integrate(Max(b,x),x)", //
        "Piecewise({{b*x,x<=b}},b^2/2+x^2/2)");
    check("Integrate(Min(3,2*x),x)", //
        "Piecewise({{x^2,x<=3/2}},-9/4+3*x)");
    check("Integrate(Max(x^2,x),x)", //
        "Piecewise({{x^3/3,x<=0},{x^2/2,0<x<=1}},1/6+x^3/3)");
  }

  @Test
  public void testClipAndRamp() {
    check("Integrate(Clip(x,{-2,3}),x)", //
        "Piecewise({{-2*x,x<=-2},{2+x^2/2,-2<x<=3}},-5/2+3*x)");
    check("Integrate(Clip(x,{0,2},{4,9}),{x,-1,4})", //
        "24");
    check("Integrate(Ramp(2*x-6),x)", //
        "Piecewise({{0,x<=3}},9-6*x+x^2)");
  }

  @Test
  public void testBoxAndTriangle() {
    check("Integrate(Boole(x>2),x)", //
        "Piecewise({{0,x<=2}},-2+x)");
    check("Integrate(UnitBox(x/2),x)", //
        "Piecewise({{0,x<=-1},{1+x,-1<x<=1}},2)");
    check("Integrate(UnitTriangle(x-1),x)", //
        "Piecewise({{0,x<=0},{x^2/2,0<x<=1},{-1+2*x-x^2/2,1<x<=2}},1)");
    check("Integrate(RealAbs(x^2-4),x)", //
        "Piecewise({{-4*x+x^3/3,x<=-2},{32/3+4*x-x^3/3,-2<x<=2}},64/3-4*x+x^3/3)");
  }

  @Test
  public void testUndecidedSwitch() {
    check("Integrate(Max(a*x,1),x)", //
        "Integrate(Max(1,a*x),x)");
  }
}
