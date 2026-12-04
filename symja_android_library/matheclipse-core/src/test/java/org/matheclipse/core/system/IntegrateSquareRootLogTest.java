package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.integrate.SquareRootLogIntegration;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Integrals of a rational function times the square root of a polynomial of degree 3 or more with
 * an antiderivative <code>A/H*y + c*Log((u+v*y)/(u-v*y))</code>, <code>y</code> the root.
 */
public class IntegrateSquareRootLogTest extends ExprEvaluatorTestCase {

  @Test
  public void testCubicSingleLog() {
    check("Integrate((14-2*x-3*x^2-x^3)/(Sqrt(6-2*x+x^3)*(5-4*x-x^2+x^3)), x)", //
        "2*ArcTanh((1+x)/Sqrt(6-2*x+x^3))");
  }

  @Test
  public void testQuinticWithAlgebraicPart() {
    check("Integrate((-17+65*x+6*x^2-86*x^4+6*x^5-34*x^6-5*x^8+5*x^9)/"
        + "(2*Sqrt(4+x+x^5)*(-5+x-6*x^2-x^4+x^5)), x)", //
        "1/2*(2*Sqrt(4+x+x^5)+8*ArcTanh((3+x^2)/Sqrt(4+x+x^5)))");
  }

  @Test
  public void testRepeatedDenominatorFactor() {
    // the double factor (1-x)^2 gives the algebraic part Sqrt(3+x+x^3)/(x-1)
    check("Integrate((15+8*x+5*x^2+26*x^3-9*x^4-6*x^5+x^6)/"
        + "(2*(1-x)^2*(1+x)*(-1-2*x+x^2)*Sqrt(3+x+x^3)), x)", //
        "1/2*((2*Sqrt(3+x+x^3))/(-1+x)+4*ArcTanh((2+x)/Sqrt(3+x+x^3)))");
  }

  @Test
  public void testLogarithmOfHigherOrder() {
    check("Integrate((4-4*x+4*x^2-4*x^3+4*x^4+3*x^5-3*x^6)/"
        + "(3*Sqrt(2-x^2+x^5)*(-1+x+3*x^2-3*x^3+x^4-x^5+x^6)), x)", //
        "-ArcTanh(((2*x-2*x^2)*Sqrt(2-x^2+x^5))/(1-x+x^2-x^3+x^4-x^5+x^6))/3");
  }

  @Test
  public void testNoSquareRootModuloTheDenominator() {
    // 15 = x^3+7 at x = 2 is no square: no logarithm of this form, the stage gives up at once
    EvalEngine engine = EvalEngine.get();
    IExpr integrand = engine.evaluate(F.Divide(F.x,
        F.Times(F.Plus(F.CN2, F.x), F.Sqrt(F.Plus(F.C7, F.Power(F.x, F.C3))))));
    assertTrue(SquareRootLogIntegration.integrate(integrand, F.x, engine).isNIL());
  }
}
