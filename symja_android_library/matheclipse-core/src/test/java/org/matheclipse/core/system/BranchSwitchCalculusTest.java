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
        "Series(If(x>0,Cos(x),1),{x,0,3})");
    check("Series(If(x>2,Cos(x),1),{x,0,2})", //
        "1+O(x)^3");
    // Sign jumps at 0: it stays a function of the series of its argument
    check("Series(x*Sign(x),{x,0,2})", //
        "(x+O(x)^3)*Sign(x+O(x)^3)");
    check("Series(Sin(x)*UnitStep(x),{x,0,3})", //
        "(x-x^3/6+O(x)^4)*UnitStep(x+O(x)^4)");
  }

  @Test
  public void testMinimizeTrigonometricLocalOnly() {
    // the stationary points from the principal values only miss the global minimum
    check("Minimize(Sin(x)+Sin(2*x),x)", //
        "Minimize(Sin(x)+Sin(2*x),x)");
  }

  @Test
  public void testMaximizeTrigonometric() {
    check("Maximize(Sin(x)+Sin(2*x),x)", //
        "{2*Sqrt(15/32+Sqrt(33)/32)*(-1/8+Sqrt(33)/8)+Sqrt(1-(1/8-Sqrt(33)/8)^2),{x->ArcCos(-\n1/8+Sqrt(33)/8)}}");
  }
}
