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

  /** A condition on a parameter alone holds for the outer integral too. */
  @Test
  public void testConditionOnParameter() {
    check("Integrate(Exp(-c*x*y),{x,2,6},{y,0,Infinity})", //
        "ConditionalExpression((-Log(2)+Log(6))/c,Re(c)>0)");
    check("Integrate(x*Exp(-c*x*y),{x,2,6},{y,0,Infinity})", //
        "ConditionalExpression(4/c,Re(c)>0)");
    // of two conditions the stronger one is left
    check("Integrate(x^s,{y,0,3},{x,0,y})", //
        "ConditionalExpression(3^(2+s)/((1+s)*(2+s)),Re(s)>-1)");
  }

  /** A condition which is linear in the outer variable has to hold at the ends of its range. */
  @Test
  public void testConditionOnOuterVariable() {
    check("Integrate(Exp(-(c+x)*y),{x,1,3},{y,0,Infinity})", //
        "ConditionalExpression(-Log(1+c)+Log(3+c),Re(c)>-1)");
    check("Integrate(Exp(-(c+x)*y),{x,3,1},{y,0,Infinity})", //
        "ConditionalExpression(Log(1+c)-Log(3+c),Re(c)>-1)");
    check("Integrate(Exp(-(c-3*x)*y),{x,1,2},{y,0,Infinity})", //
        "ConditionalExpression(1/3*(-Log(-6+c)+Log(-3+c)),Re(c)>6)");
    check("Integrate(x^(s+y),{y,0,2},{x,0,1})", //
        "ConditionalExpression(-Log(1+s)+Log(3+s),Re(s)>-1)");
  }
}
