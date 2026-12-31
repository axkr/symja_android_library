package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

/**
 * Numerical integrals over a box: integrands which are singular at single points, step functions of
 * a distance, products of functions with a constant in the exponent, and split ranges.
 */
public class NIntegrateSingularPointsTest extends ExprEvaluatorTestCase {

  private void checkClose(String input, String exact, String tolerance) {
    check("Abs(" + input + "-(" + exact + "))<" + tolerance, //
        "True");
  }

  @Test
  public void testConstantInTheExponent() {
    checkClose("NIntegrate(Exp(-8*((x-0.4)^2+(y-0.7)^2)), {x, 0, 1}, {y, 0, 1.5})",
        "0.3667672593836149", "10^-13");
    checkClose("NIntegrate(Cos(2*x+y+1), {x, 0, 1.2}, {y, 0, 0.8})", "-0.6220208858999942",
        "10^-13");
    checkClose("NIntegrate(Sin(x+y+2), {x, 0, 1}, {y, 0, 1})", "2*Sin(3)-Sin(2)-Sin(4)",
        "10^-13");
  }

  @Test
  public void testStepOfADistance() {
    checkClose("NIntegrate(HeavisideTheta(0.45-Sqrt(x^2+y^2)), {x, -1, 1}, {y, -1, 1})",
        "Pi*0.45^2", "10^-12");
    checkClose("NIntegrate(Boole(Sqrt(x^2+y^2)<3/4), {x, 0, 1}, {y, 0, 1})", "Pi*9/64", "10^-12");
    checkClose("NIntegrate(Boole(1/4<=Sqrt(x^2+y^2)<=1/2), {x, -1, 1}, {y, -1, 1})", "Pi*3/16",
        "10^-12");
    // the root is never less than a negative number
    check("NIntegrate(Boole(Sqrt(x^2+y^2)<-1/2), {x, -1, 1}, {y, -1, 1})", //
        "0.0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSingularCornerAndInteriorPoint() {
    checkClose("NIntegrate((x^2+y^2)^(-3/4), {x, 0, 1}, {y, 0, 1})", "3.32358486472375",
        "10^-11");
    checkClose("NIntegrate((x^2+y^2)^(-3/4), {x, 1, 0}, {y, 0, 1})", "-3.32358486472375",
        "10^-11");
    checkClose("NIntegrate(1/Sqrt((x-1/3)^2+(y-1/4)^2), {x, 0, 1}, {y, 0, 1})",
        "3.262136386833304", "10^-11");
    checkClose("NIntegrate(1/(x^2+2*y^2+z^2), {x, 0, 1}, {y, 0, 1}, {z, 0, 1})",
        "1.502123277533349", "10^-11");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDivergentAtAPoint() {
    check("NIntegrate(1/(x^2+2*y^2), {x, 0, 1}, {y, 0, 1})", //
        "NIntegrate(1/(x^2+2*y^2),{x,0,1},{y,0,1})");
    check("NIntegrate((x^2+y^2+z^2)^(-3/2), {x, 0, 1}, {y, 0, 1}, {z, 0, 1})", //
        "NIntegrate(1/(x^2+y^2+z^2)^(3/2),{x,0,1},{y,0,1},{z,0,1})");
  }

  @Test
  public void testSplitRanges() {
    checkClose("NIntegrate(x^2*y, {x, 0, 1/3, 1}, {y, 0, 1/2, 2})", "2/3", "10^-13");
    checkClose("NIntegrate(x^2*y, {x, 0, 1}, {y, 0, 1/2, 2}, MinRecursion->2)", "2/3", "10^-13");
    checkClose("NIntegrate(Cos(x), {x, 0, 2}, MinRecursion->4)", "Sin(2)", "10^-13");
    // more than the limit of MaxRecursion
    check("NIntegrate(Sin(x), {x, 0, 2}, MinRecursion->11)", //
        "NIntegrate(Sin(x),{x,0,2},minrecursion->11)");
    check("NIntegrate(Sin(x), {x, 0, 2}, MinRecursion->4, MaxRecursion->3)", //
        "NIntegrate(Sin(x),{x,0,2},minrecursion->4,MaxRecursion->3)");
    checkClose("NIntegrate(Sin(x), {x, 0, 2}, MinRecursion->11, MaxRecursion->12)", "1-Cos(2)",
        "10^-13");
    check("NIntegrate(Cos(x), {x, 0, 2}, MinRecursion->-2)", //
        "NIntegrate(Cos(x),{x,0,2},minrecursion->-2)");
  }

  /** The rules across the pyramids have no point on the peak. */
  @Test
  @Tag(TestTags.SLOW)
  public void testNarrowPeakBesidesSingularCorner() {
    // 2*ArcSinh(1)+1000*Pi/10^5, the tails of the peak outside of the box are negligible
    checkClose(
        "NIntegrate(1/Sqrt(x^2+y^2)+1000*Exp(-10^5*((x-0.52)^2+(y-0.31)^2)), {x, 0, 1}, {y, 0, 1})",
        "2*ArcSinh(1)+Pi/100", "10^-8");
  }

  /** Near the corner the difference in the numerator is only a rounding error. */
  @Test
  @Tag(TestTags.SLOW)
  public void testCancellingNumerator() {
    // the integral over y is elementary
    checkClose("NIntegrate((Exp(x)-1-x)/(x^2+y^2)^(3/2), {x, 0, 1}, {y, 0, 1})",
        "NIntegrate((Exp(x)-1-x)/(x^2*Sqrt(1+x^2)), {x, 0, 1})", "10^-11");
    // it diverges: the numerator is only of the order x^2
    check("NIntegrate((1-Cos(x))/(x^2+y^2)^2, {x, 0, 1}, {y, 0, 1})", //
        "NIntegrate((1-Cos(x))/(x^2+y^2)^2,{x,0,1},{y,0,1})");
  }

  /** The power 1/r^2 with a logarithm: the right value or none, but no wrong one. */
  @Test
  @Tag(TestTags.SLOW)
  public void testLogarithmBesidesCriticalPower() {
    checkClose(
        "TimeConstrained(NIntegrate(1/((x^2+y^2)*Log((x^2+y^2)/8)^2), {x, 0, 1/2}, {y, 0, 1/2}), 1, 0.242979)",
        "0.242979", "10^-5");
  }

  /** The values with many digits beside the singular corner don't change how a result is printed. */
  @Test
  public void testPrintedDigits() {
    check("NIntegrate(1/Sqrt(2*x+y), {x, 0, 1}, {y, 0, 2})", //
        "1.5621");
    check("{NIntegrate((x+3*y)^(-2/3), {x, 0, 1}, {y, 0, 1}), 2/3.0}", //
        "{0.767142,0.666667}");
  }

  @Test
  public void testEvalNKeepsPrintedDigits() {
    final EvalEngine engine = EvalEngine.get();
    final int figures = engine.getSignificantFigures();
    assertEquals("3.1415926535897932384626433832795028841972`41", //
        engine.evalN(S.Pi, 41).toString());
    assertEquals(figures, engine.getSignificantFigures());
    engine.evalN(F.Sqrt(F.C2), 5);
    assertEquals(figures, engine.getSignificantFigures());
  }
}
