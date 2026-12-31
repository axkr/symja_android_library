package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Tests for <code>GainMargins</code>, <code>PhaseMargins</code> and <code>GainPhaseMargins</code>.
 * The numeric values were found independently by a search along the frequencies.
 */
public class StabilityMarginsTest extends ExprEvaluatorTestCase {

  @Test
  public void testExact() {
    check("GainMargins(TransferFunctionModel(20/((s+1)*(s+2)*(s+4)),s))", "{{Sqrt(14),9/2}}");
    // an expression in one variable
    check("GainMargins(3/(s*(s+1)*(s+5)))", "{{Sqrt(5),10}}");
    check("PhaseMargins(TransferFunctionModel(3/(s*(s+1)),s))",
        "{{Sqrt(1/2*(-1+Sqrt(37))),ArcTan(Sqrt(2/(-1+Sqrt(37))))}}");
    check("GainPhaseMargins(TransferFunctionModel(1/(z-1/2)^2,z,SamplingPeriod->1))",
        "{{{Pi/3,3/4}},{{ArcCos(1/4),-ArcTan(Sqrt(15)/7)}}}");
  }

  @Test
  public void testNumeric() {
    check("GainPhaseMargins(TransferFunctionModel(20.0/((s+1)*(s+2)*(s+4)),s))",
        "{{{3.74166,4.5}},{{1.54858,1.11594}}}");
    check("GainPhaseMargins(StateSpaceModel({{{0,1},{-1,-1}},{{0},{1}},{{5,0}},{{0}}}))//N",
        "{{},{{2.32904,0.484548}}}");
    check("GainPhaseMargins(TransferFunctionModel((z+2)/(z^2-z+0.7),z,SamplingPeriod->2))",
        "{{{0.565917,0.15}},{{1.01951,-1.36594}}}");
  }

  @Test
  public void testFrequencyZero() {
    check("GainMargins(TransferFunctionModel(-3/(1-s),s))", "{{0,1/3}}");
    // no margin at a pole on the imaginary axis
    check("GainMargins(TransferFunctionModel(1/(s^2+1),s))", "{}");
    check("GainMargins(TransferFunctionModel(20/((s+1)*(s+2)*(s+4)),s),"
        + "FeedbackType->\"Positive\")", "{{0,2/5}}");
  }

  @Test
  public void testDelay() {
    check("GainPhaseMargins(TransferFunctionModel(2*E^(-s)/(s+1),s))",
        "{{{2.02876,1.13091}},{{1.73205,0.362344}}}");
    check("GainPhaseMargins(TransferFunctionModel(E^(-s/2)/(s*(s+1)),s))",
        "{{{1.30654,2.14967}},{{0.786151,0.511481}}}");
  }

  @Test
  public void testZerosOnTheImaginaryAxis() {
    check("GainMargins((s^2+2.1)/(s^3+2.3*s^2+1.7*s+0.9))", "{{1.30384,7.525}}");
    check("GainMargins(10.0^6*(s^2+2.1*10^8)/(s^3+2.3*10^4*s^2+1.7*10^8*s+0.9*10^12))",
        "{{13038.4,0.07525}}");
  }

  @Test
  public void testDelaySmallestMargin() {
    // the magnitude rises again behind the first margin: at a resonance and behind a zero
    check("GainMargins(TransferFunctionModel(0.02*E^(-3*s)/((s+1)*(s^2+0.02*s+4.0)),s))",
        "{{0.817185,215.1683},{2.00877,5.98917}}");
    check("GainMargins(TransferFunctionModel(3*E^(-s)*(s^2+1.0)/(s+1)^3,s))",
        "{{0.916319,5.18658},{2.65241,1.25801}}");
    // a narrow resonance
    check("w=2.00005;GainMargins(TransferFunctionModel("
        + "0.00001*E^(-3*s)/((s+1)*(s^2+0.0001*s+4.0)),s))[[2,1]]-w<10^-5", "True");
    // the same magnitude everywhere, and one which rises to 1/2
    check("GainMargins(TransferFunctionModel(0.5*E^(-s)*(1-s)/(1+s),s))", "{{1.30654,2.0}}");
    check("GainMargins(TransferFunctionModel(0.5*E^(-s)*(s+0.1)/(s+1),s))",
        "{{3.39836,2.08389}}");
  }

  @Test
  public void testDelaySlowPole() {
    check("GainPhaseMargins(TransferFunctionModel(0.5*E^(-s)/((s+0.00001)*(s+1)),s))",
        "{{{0.860341,2.26986}},{{0.45509,0.68865}}}");
    // too many frequencies up to the last one with Abs(g)==1
    check("GainMargins(TransferFunctionModel(10.0^8*E^(-s)/(s+1),s))",
        "GainMargins(TransferFunctionModel({{{1.*10^8/E^s}},1+s},s))");
  }

  @Test
  public void testListableAndUnevaluated() {
    check("GainMargins({TransferFunctionModel(20/((s+1)*(s+2)*(s+4)),s),"
        + "TransferFunctionModel(1/(s+1)^4,s)})", "{{{Sqrt(14),9/2}},{{1,4}}}");
    check("GainMargins(TransferFunctionModel(a/(s-1),s))",
        "GainMargins(TransferFunctionModel({{{a}},-1+s},s))");
    check("GainMargins(TransferFunctionModel({{1/s,1}},s))",
        "GainMargins(TransferFunctionModel({{{1,1}},{{s,1}}},s))");
  }

  @Test
  public void testExactModelWithThreeRealRoots() {
    // the squared frequencies are the roots of a cubic with three real roots
    check("PhaseMargins(TransferFunctionModel(3/(s*(s+1)*(s+7)),s))//N", "{{0.397606,1.13562}}");
    check("GainPhaseMargins(TransferFunctionModel(1/(s*(s+1)*(s+2)),s))//N",
        "{{{1.41421,6.0}},{{0.445748,0.932194}}}");
    // the exact margin
    check("PhaseMargins(TransferFunctionModel(3/(s*(s+1)*(s+7)),s))[[1,1]]",
        "Sqrt(Root(-9+49*#1+50*#1^2+#1^3&,3,0))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testExactGainMargins() {
    check("(GainMargins(TransferFunctionModel(1/((s+1)*(s+2)*(s+3)*(s+4)*(s+5)*(s+6)*(s+7)),s))//N)"
        + "[[All,1]]", "{1.46586,17.30746}");
  }

  @Test
  public void testSolveForInternalVariable() {
    // the functions above solve for a variable which isn't one of the user
    ISymbol x = F.Dummy("x");
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr cubic = F.Equal(F.Plus(F.C1, F.Times(F.CN3, x), F.Power(x, F.C3)), F.C0);
    assertEquals(3, engine.evaluate(F.ternaryAST3(S.Solve, cubic, x, S.Reals)).argSize());
    assertEquals(2, engine
        .evaluate(F.ternaryAST3(S.Solve, F.And(cubic, F.Greater(x, F.C0)), x, S.Reals)).argSize());
  }
}
