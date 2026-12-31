package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Limits, derivatives, series and extrema of functions which switch their branch at a point:
 * <code>If</code>, <code>Which</code>, <code>ArcCot</code>, <code>Sign</code>, <code>Arg</code>.
 */
public class BranchSwitchCalculusTest extends ExprEvaluatorTestCase {

  @Test
  public void testLimitArcCotAtZeroOfArgument() {
    check("Limit(ArcCot(2*x),x->0,Direction->\"FromBelow\")", //
        "-Pi/2");
    check("Limit(ArcCot(2*x),x->0,Direction->\"FromAbove\")", //
        "Pi/2");
    check("Limit(ArcCot(2*x),x->0)", //
        "Indeterminate");
    check("Limit(ArcCot(x-3),x->3,Direction->1)", //
        "-Pi/2");
  }

  @Test
  public void testLimitSignArgIf() {
    check("Limit(Arg(x),x->0,Direction->1)", //
        "Pi");
    check("Limit(Sign(3*x),x->0)", //
        "Indeterminate");
    check("Limit(If(x>1,2,3),x->1)", //
        "Indeterminate");
    check("Limit(If(x>1,2,3),x->1,Direction->-1)", //
        "2");
  }

  @Test
  public void testDOfIfAndWhich() {
    check("D(If(x>2,Cos(x),x^3),x)", //
        "If(x>2,-Sin(x),3*x^2)");
    // If(c, a, b, u) is u while c is undecided, before D sees it
    check("D(If(x>2,Cos(x),x^3,1),x)", //
        "0");
    check("D(Which(x>0,x^3,True,x^2),x)", //
        "Which(x>0,3*x^2,True,2*x)");
  }

  @Test
  public void testDLargeOrder() {
    check("D(Cos(x),{x,10^6+2})", //
        "-Cos(x)");
    check("D(x^4+Cos(x),{x,10^9})", //
        "Cos(x)");
    check("D(x^7,{x,100})", //
        "0");
  }

  @Test
  public void testSeriesAtBranchSwitch() {
    check("Series(If(x>0,Cos(x),1),{x,0,3})", //
        "Piecewise({{1,x<=0}},1-x^2/2+O(x)^4)");
    check("Series(If(x>2,Cos(x),1),{x,0,2})", //
        "1");
    // Sign jumps at 0: it stays a function of the series of its argument
    check("Series(x*Sign(x),{x,0,2})", //
        "(x+O(x)^3)*Sign(x+O(x)^3)");
    check("Series(Sin(x)*UnitStep(x),{x,0,3})", //
        "(x-x^3/6+O(x)^4)*UnitStep(x+O(x)^4)");
  }

  @Test
  public void testSeriesOfIfBranch() {
    // a constant branch has no order term
    check("Series(If(x^2<6,3,x),{x,1,2})", //
        "3");
    check("Series(If(x>1&&x<7,4,x),{x,3,2})", //
        "4");
    check("Series(If(x>2,If(x>5,8,9),1),{x,3,2})", //
        "9");
    check("Series(If(x>a,Sin(x),6),{x,0,2},Assumptions->a>1)", //
        "6");
    check("Series(If(x<4,Sin(x),6),{x,0,3})", //
        "x-x^3/6+O(x)^4");
    check("Series(If(x>4,Sin(x),6)*Exp(x),{x,0,1})", //
        "6+6*x+O(x)^2");
    // the value at the point belongs to neither side
    check("Series(If(x==0,5,6),{x,0,2})", //
        "Series(If(x==0,5,6),{x,0,2})");
  }

  @Test
  public void testSeriesOfWhichAndPiecewiseBranch() {
    check("Series(Which(x>5,Sin(x),x>2,7,True,x),{x,3,2})", //
        "7");
    check("Series(Which(x>5,Sin(x),True,x^2),{x,0,3})", //
        "x^2+O(x)^4");
    check("Series(Piecewise({{Sin(x),x>3},{4,x<1}},x),{x,0,2})", //
        "4");
    check("Series(Piecewise({{Sin(x),x>3}}),{x,1,2})", //
        "0");
    check("Series(Piecewise({{6,2<x<5}},x),{x,3,2})", //
        "6");
    check("Series(Piecewise({{x,2<=x<5}},8),{x,7,2})", //
        "8");
    // the first condition isn't known
    check("Series(Which(x>a,x,True,8),{x,0,1})", //
        "Which(0>a,0,True,8)+Which(0>a,1,True,0)*x+O(x)^2");
  }

  @Test
  public void testSeriesOfBothSides() {
    // the condition tells which side has the value at the point
    check("Series(If(3<x<8,4,9),{x,3,2})", //
        "Piecewise({{9,x<=3}},4)");
    check("Series(If(3<=x<8,4,9),{x,3,2})", //
        "Piecewise({{9,x<3}},4)");
    check("Series(If(3<x<8,4,9),{x,8,2})", //
        "Piecewise({{4,x<8}},9)");
    check("Series(Which(x>3,5,True,6),{x,3,2})", //
        "Piecewise({{6,x<=3}},5)");
    check("Series(Piecewise({{Sin(x),x<0}},x^2),{x,0,3})", //
        "Piecewise({{x-x^3/6+O(x)^4,x<0}},x^2+O(x)^4)");
    // the sign of a function next to its zero
    check("Series(If(x^3-x^2<0,4,9),{x,1,2})", //
        "Piecewise({{4,x<1}},9)");
    check("Series(If(Sin(x)>0,4,9),{x,Pi,2})", //
        "Piecewise({{4,x<Pi}},9)");
    // a symbolic point
    check("Series(If(x>a,x^2,7),{x,a,1})", //
        "Piecewise({{7,x<=a}},a^2+2*a*(-a+x)+O(-a+x)^2)");
    check("Series({If(x>0,4,9),Sin(x)},{x,0,1})", //
        "{Piecewise({{9,x<=0}},4),x+O(x)^2}");
    check("Normal(Series(If(x>0,Cos(x),9),{x,0,3}))", //
        "Piecewise({{9,x<=0}},1-x^2/2)");
    // no switch: the function is the same on both sides, or it is part of a sum
    check("Series(If(x^2>0,4,9),{x,0,2})", //
        "Series(If(x^2>0,4,9),{x,0,2})");
    check("Series(x+If(3<x<8,4,9),{x,3,2})", //
        "Series(x+If(3<x<8,4,9),{x,3,2})");
  }

  @Test
  public void testMinimizeTrigonometricLocalOnly() {
    // the stationary points from the principal values only miss the global minimum -1.76017...,
    // which the rational function of Tan(x/2) has
    check("Minimize(Sin(x)+Sin(2*x),x)", //
        "{Root(27-207*#1^2+64*#1^4&,1,0),{x->-2*ArcTan(Sqrt(6-Sqrt(33)))}}");
  }

  @Test
  public void testMaximizeTrigonometric() {
    check("Maximize(Sin(x)+Sin(2*x),x)", //
        "{2*Sqrt(15/32+Sqrt(33)/32)*(-1/8+Sqrt(33)/8)+Sqrt(1-(1/8-Sqrt(33)/8)^2),{x->ArcCos(-\n1/8+Sqrt(33)/8)}}");
  }
}
