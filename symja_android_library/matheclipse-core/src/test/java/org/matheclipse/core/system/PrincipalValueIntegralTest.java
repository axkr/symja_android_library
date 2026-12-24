package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Integrate</code> with <code>PrincipalValue-&gt;True</code>. */
public class PrincipalValueIntegralTest extends ExprEvaluatorTestCase {
  @Test
  public void testWholeLine() {
    check("Integrate(x^3,{x,-Infinity,Infinity},PrincipalValue->True)", //
        "0");
    check("Integrate(x^4,{x,-Infinity,Infinity},PrincipalValue->True)", //
        "Integrate(x^4,{x,-Infinity,Infinity},PrincipalValue->True)");
    check("Integrate((2+x)/(9+x^2),{x,-Infinity,Infinity},PrincipalValue->True)", //
        "2/3*Pi");
    check("Integrate(Sin(2*x),{x,-Infinity,Infinity},PrincipalValue->True)", //
        "0");
    check("Integrate(1/(x-3),{x,-Infinity,Infinity},PrincipalValue->True)", //
        "0");
  }

  @Test
  public void testLogarithmicIntegrals() {
    check("Integrate(1/Log(x),{x,0,3},PrincipalValue->True)", //
        "LogIntegral(3)");
    check("Integrate(1/Log(x),{x,1/3,4},PrincipalValue->True)", //
        "-LogIntegral(1/3)+LogIntegral(4)");
    check("Integrate(Cos(x)/x,{x,-2,3},PrincipalValue->True)", //
        "-CosIntegral(2)+CosIntegral(3)");
  }

  @Test
  public void testSymbolicPole() {
    check("Integrate(1/(x-s),{x,0,2},PrincipalValue->True,Assumptions->0<s<2)", //
        "Log(-1+2/s)");
    check("Integrate(x/(x-s),{x,0,1},PrincipalValue->True,Assumptions->0<s<1)", //
        "1+s*Log(1-s)-s*Log(s)");
    check("Integrate(1/(x^2-s^2),{x,0,2},PrincipalValue->True,Assumptions->0<s<2)", //
        "-ArcTanh(s/2)/s");
    check("Integrate(1/(x-s),{x,0,2},PrincipalValue->True,Assumptions->s>0)", //
        "ConditionalExpression(Log(1-2/s),s>2)");
  }
}
