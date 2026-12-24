package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Integrals which are even functions of a real parameter. */
public class EvenParameterIntegralTest extends ExprEvaluatorTestCase {
  @Test
  public void testBesselK() {
    check("Integrate(Cos(b*x)/Sqrt(x^2+4),{x,0,Infinity})", //
        "ConditionalExpression(BesselK(0,2*Abs(b)),b∈Reals)");
    check("Integrate(Cos(b*x)/Sqrt(x^2+4),{x,-Infinity,Infinity})", //
        "ConditionalExpression(2*BesselK(0,2*Abs(b)),b∈Reals)");
    check("Integrate(Cos(b*x)/Sqrt(x^2+4),{x,0,Infinity},Assumptions->Element(b,Reals))", //
        "BesselK(0,2*Abs(b))");
    check("Integrate(Cos(b*x)/Sqrt(x^2+4),{x,0,Infinity},Assumptions->b<0)", //
        "BesselK(0,-2*b)");
  }

  @Test
  public void testParameterInTheLimit() {
    check("Integrate(E^(-s*t)/Sqrt(t^2-b^2),{t,b,Infinity})", //
        "ConditionalExpression(BesselK(0,b*s),Re(s)>0&&b>0)");
  }
}
