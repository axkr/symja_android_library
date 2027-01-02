package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.integrate.AntiderivativeCheck;
import org.matheclipse.core.integrate.AntiderivativeCheck.Verdict;
import org.matheclipse.core.integrate.DerivativeDivides;
import org.matheclipse.core.integrate.IntegralTable;
import org.matheclipse.core.integrate.ProductPowerIntegration;
import org.matheclipse.core.integrate.RadicalSubstitution;
import org.matheclipse.core.integrate.RationalIntegration;
import org.matheclipse.core.integrate.SurdRationalization;
import org.matheclipse.core.interfaces.IExpr;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * Tests for the native integration algorithm stages ({@link IntegralTable},
 * {@link RationalIntegration}, {@link RadicalSubstitution}, {@link DerivativeDivides},
 * {@link org.matheclipse.core.integrate.RischNorman}) which are called from <code>Integrate</code>
 * in addition to the Rubi rules.
 */
@Isolated("switches integration algorithms of the JVM")
public class IntegrateAlgorithmsTest extends ExprEvaluatorTestCase {

  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    try {
      S.Integrate.getEvaluator().await();
    } catch (InterruptedException e) {
      e.printStackTrace();
    }
  }

  /**
   * Verify <code>D(Integrate(integrand, x), x) == integrand</code>.
   */
  private void checkAntiderivative(String integrand) {
    check("Simplify(Together(D(Integrate(" + integrand + ", x), x) - (" + integrand + ")))", //
        "0");
  }

  /**
   * Verify that the result of a stage call is a valid antiderivative of the integrand.
   */
  private static void assertAntiderivative(IExpr result, IExpr integrand, IExpr x,
      EvalEngine engine) {
    assertTrue(result.isPresent(), "no result returned");
    IExpr diff = engine.evaluate(F.Simplify(F.Together(F.Subtract(F.D(result, x), integrand))));
    assertTrue(diff.isZero(), "D(result) != integrand, difference: " + diff);
  }

  @Test
  public void testIntegralTableStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    IExpr integrand = engine.parse("Sin(2+3*x)");
    IExpr result = IntegralTable.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    integrand = engine.parse("Log(1+2*x)");
    result = IntegralTable.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    integrand = engine.parse("Sech(5*x)^2");
    result = IntegralTable.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    // 1/(a+b*x^2) for b > 0 and b < 0
    integrand = engine.parse("1/(3+5*x^2)");
    result = IntegralTable.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    integrand = engine.parse("1/(7-2*x^2)");
    result = IntegralTable.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);
  }

  @Test
  public void testRationalIntegrationStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    // logarithmic part with linear and quadratic factors
    IExpr integrand = engine.parse("(2*x+1)/(x^2+x+1)");
    IExpr result = RationalIntegration.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    // Horowitz-Ostrogradsky reduction (multiple denominator factors)
    integrand = engine.parse("1/(x^2*(x^2+1))");
    result = RationalIntegration.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    // polynomial part + remainder
    integrand = engine.parse("(x^3+x+1)/(x^2+1)");
    result = RationalIntegration.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);
  }

  @Test
  public void testRationalIntegrationRejectsSymbolicCoefficients() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");
    IExpr integrand = engine.parse("a/(x^2+b)");
    // symbolic coefficients must be rejected so the caller falls back to Rubi
    assertTrue(RationalIntegration.integrate(integrand, x, engine).isNIL());
  }

  @Test
  public void testRadicalSubstitutionStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    IExpr integrand = engine.parse("x*Sqrt(1+x)");
    IExpr result = RadicalSubstitution.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);

    integrand = engine.parse("1/(1+Sqrt(x))");
    result = RadicalSubstitution.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRadicalSubstitutionPrefersClosedForm() {
    // t = Sqrt(x) gives 2*t^2/(1+t^4), which the rules answer in ArcTan and Log; a bare RootSum
    // here is refused by the Rubi rule for Tan(x)^n and left Sqrt(Tan(x)) unevaluated
    check("Integrate(Sqrt(x)/(1+x^2), x)", //
        "2*(ArcTan(1+Sqrt(2)*Sqrt(x))/(2*Sqrt(2))-ArcTan(1-Sqrt(2)*Sqrt(x))/(2*Sqrt(2))-Log(\n"
            + "1+Sqrt(2)*Sqrt(x)+x)/(4*Sqrt(2))+Log(1-Sqrt(2)*Sqrt(x)+x)/(4*Sqrt(2)))");
    check("Integrate(Sqrt(Tan(x)), x)", //
        "1/8*(4*Sqrt(2)*ArcTan(1+Sqrt(2)*Sqrt(Tan(x)))-4*Sqrt(2)*ArcTan(1-Sqrt(2)*Sqrt(Tan(x)))-\n"
            + "2*Sqrt(2)*Log(1+Sqrt(2)*Sqrt(Tan(x))+Tan(x))+2*Sqrt(2)*Log(1-Sqrt(2)*Sqrt(Tan(x))+Tan(x)))");
    check("D(Integrate(Sqrt(Tan(x)), x), x)-Sqrt(Tan(x)) /. x->0.7 // Chop", //
        "0");
    check("FreeQ(Integrate(Sqrt(Cot(x)), x), Integrate)", //
        "True");
    check("FreeQ(Integrate(Tan(x)^(3/2), x), Integrate)", //
        "True");
  }

  @Test
  public void testDerivativeDividesStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    IExpr integrand = engine.parse("Cos(x)*E^Sin(x)");
    IExpr result = DerivativeDivides.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);
  }

  @Test
  public void testAntiderivativeCheck() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    IExpr integrand = engine.parse("x/Sqrt(1+x^2)");
    assertEquals(Verdict.AGREES,
        AntiderivativeCheck.differentiatesBack(engine.parse("Sqrt(1+x^2)"), integrand, x, 3,
            engine));
    assertEquals(Verdict.DISAGREES,
        AntiderivativeCheck.differentiatesBack(engine.parse("2*Sqrt(1+x^2)"), integrand, x, 3,
            engine));
    // no sample point where the integrand is real
    assertEquals(Verdict.INCONCLUSIVE,
        AntiderivativeCheck.differentiatesBack(engine.parse("-Sqrt(-1-x^2)"),
            engine.parse("x/Sqrt(-1-x^2)"), x, 3, engine));
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSurdRationalizationStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    // a piece of Integrate(Log(1+x*Sqrt(1+x^2)),x); its antiderivative carries nested radical
    // constants, on which the symbolic verification took seconds
    IExpr integrand = engine.parse("x^3/(x+x^3+Sqrt(1+x^2))");
    IExpr result = SurdRationalization.integrate(integrand, x, engine);
    assertTrue(result.isPresent(), "no result returned");
    assertTrue(result.isFree(S.Integrate, true), result.toString());
    assertTrue(AntiderivativeCheck.agrees(result, integrand, x, engine), result.toString());
  }

  @Test
  public void testProductPowerStage() {
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr x = engine.parse("x");

    // single symbolic power factor: Integrate((a+b*x)^m) = (a+b*x)^(1+m)/(b*(1+m))
    IExpr integrand = engine.parse("(a+b*x)^m");
    IExpr result = ProductPowerIntegration.integrate(integrand, x, engine);
    assertAntiderivative(result, integrand, x, engine);
  }

  @Test
  public void testProductPowerMultiFactorEndToEnd() {
    // Two symbolic power factors with a compatible polynomial cofactor. Rubi leaves this
    // unevaluated (its linearity split over the cofactor produces unresolved pieces); the
    // product-power ansatz recovers the closed form before the rules run. The diff-back cannot be
    // simplified to zero here (Together does not know P^(1+m) = P*P^m), so assert the closed form.
    assertTrue(Config.INTEGRATE_ALGORITHMS);
    check(
        "Integrate((a+b*x+c*x^2)^m*(d+e*x+f*x^2+g*x^3)^n*(a*d+(2*b*d+2*a*e+b*d*m+a*e*n)*x"
            + "+(3*c*d+3*b*e+3*a*f+2*c*d*m+b*e*m+b*e*n+2*a*f*n)*x^2+(4*c*e+4*b*f+4*a*g+2*c*e*m"
            + "+b*f*m+c*e*n+2*b*f*n+3*a*g*n)*x^3+(5*c*f+5*b*g+2*c*f*m+b*g*m+2*c*f*n+3*b*g*n)*x^4"
            + "+c*g*(6+2*m+3*n)*x^5), x)", //
        "x*(a+b*x+c*x^2)^(1+m)*(d+e*x+f*x^2+g*x^3)^(1+n)");
  }

  @Test
  public void testIntegrateEndToEnd() {
    // exercises the full Integrate pipeline with all stages enabled
    assertTrue(Config.INTEGRATE_ALGORITHMS);
    checkAntiderivative("Sin(2+3*x)");
    checkAntiderivative("Cos(x)^2");
    checkAntiderivative("(2*x+1)/(x^2+x+1)");
    checkAntiderivative("1/(x^3+1)");
    checkAntiderivative("x*Sqrt(1+x)");
    checkAntiderivative("Cos(x)*E^Sin(x)");
  }

  @Test
  public void testIntegrateStagesDisabled() {
    // with the master switch off the Rubi rules still handle the integrands
    boolean oldFlag = Config.INTEGRATE_ALGORITHMS;
    Config.INTEGRATE_ALGORITHMS = false;
    try {
      checkAntiderivative("Sin(2+3*x)");
      checkAntiderivative("(2*x+1)/(x^2+x+1)");
    } finally {
      Config.INTEGRATE_ALGORITHMS = oldFlag;
    }
  }
}
