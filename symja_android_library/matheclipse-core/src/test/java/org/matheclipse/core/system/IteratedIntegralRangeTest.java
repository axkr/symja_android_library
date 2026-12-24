package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The inner integrals of an iterated integral use the ranges of the outer variables. */
public class IteratedIntegralRangeTest extends ExprEvaluatorTestCase {

  @Test
  public void testInnerIntegralUsesOuterRange() {
    check("Integrate(Exp(-x*y),{x,2,6},{y,0,Infinity})", //
        "-Log(2)+Log(6)");
    check("Integrate(Exp(-x*y),{x,6,2},{y,0,Infinity})", //
        "Log(2)-Log(6)");
    check("Integrate(Exp(-x*y),{x,b,3*b},{y,0,Infinity},Assumptions->b>0)", //
        "-Log(b)+Log(3*b)");
    check("Integrate(Sign(x*y),{x,1,3},{y,-1,4})", //
        "6");
    check("Integrate(y^(x-1),{x,1,5},{y,0,1})", //
        "Log(5)");
    check("Integrate(Exp(-x*y^2),{x,1,9},{y,-Infinity,Infinity})", //
        "4*Sqrt(Pi)");
    check("Integrate(Exp(-x*y)/x^2,{x,5,Infinity},{y,0,Infinity})", //
        "1/50");
    check("Integrate(Exp(-x*y),{x,a,b},{y,0,Infinity})", //
        "Integrate(E^(-x*y),{x,a,b},{y,0,Infinity})");
  }

  /** Equal limits, also two equal infinities, give no range for the inner integral. */
  @Test
  public void testEqualOuterLimits() {
    check("Integrate(Exp(-u*v),{u,Infinity,Infinity},{v,0,Infinity})", //
        "0");
    check("Integrate(Exp(-u*v),{u,5,5},{v,0,Infinity})", //
        "0");
    check("Integrate(Exp(-u*v),{u,4,2},{v,0,Infinity})", //
        "Log(2)-Log(4)");
  }
}
