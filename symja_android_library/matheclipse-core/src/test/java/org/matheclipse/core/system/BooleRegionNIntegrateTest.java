package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>NIntegrate</code> of <code>Boole</code> regions: step functions in one variable, thin
 * regions which are not balls, and the breaks of inner integrals of a nest.
 */
public class BooleRegionNIntegrateTest extends ExprEvaluatorTestCase {

  @Test
  public void testStepFunction() {
    // 2*Sqrt(3/10) + 2*4/5
    check("Abs(NIntegrate(Boole(x^2 < 0.3) + 2*Boole(x > 0.1 && x < 0.9), {x, -1, 1}) "
        + "- 2.6954451150103322) < 10^-14", //
        "True");
    check("Abs(NIntegrate(x*Boole(x^2 < 0.3), {x, -1, 1})) < 10^-15", //
        "True");
  }

  @Test
  public void testThinRegionIsNotABall() {
    // the samples next to the jumps of the region along one axis see 0 on both sides; the area is
    // (r^2*ArcCos(3/10/r) - 3/10*Sqrt(r^2 - 9/100))/Sqrt(3) with r^2 = 1/10
    check("Abs(NIntegrate(Boole(x^2 + 3*y^2 < 0.1 && x > 0.3), {y, -1, 1}, {x, -1, 1}) "
        + "- 0.0012557688435924955) < 10^-15", //
        "True");
    check("Abs(NIntegrate(Boole(x^2 + 3*y^2 < 0.1 && x > 0.3), {x, -1, 1}, {y, -1, 1}) "
        + "- 0.0012557688435924955) < 10^-15", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testEllipsoid() {
    // 4*Pi/(3*Sqrt(6)), the inner integral over {y, z} as one NIntegrate with two iterators
    check("Abs(NIntegrate(Boole(3*x^2 + y^2 + 2*z^2 < 1), {x, -1, 1}, {y, -1, 1}, {z, -1, 1}) "
        + "- 1.7100664402158188) < 10^-12", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testEllipsoidCap() {
    // Pi/2*((c - 1/5) - 2/3*(c^3 - 1/125)) with c = 1/Sqrt(2): the crossing of the cut z > 0.2
    // with the boundary is a kink of the outer integrand
    check("Abs(NIntegrate(Boole(x^2 + 4*y^2 + 2*z^2 < 1 && z > 0.2), "
        + "{x, -1, 1}, {y, -1, 1}, {z, -1, 1}) - 0.4346988047436546) < 10^-11", //
        "True");
  }

  @Test
  public void testChainedComparison() {
    // the steps are where neighbouring sides of 1/16 < x^2 < 1/9 are equal
    check("NIntegrate(Boole(1/16 < x^2 < 1/9), {x, 0, 1})", //
        "0.0833333");
    check("NIntegrate(Boole(0.2 < 3*x - x^2 < 0.5), {x, 0, 1})", //
        "0.108906");
  }

  @Test
  public void testTinyNestedIntegral() {
    // the goal of the outer integral scales with the inner integrand, not with a fixed floor
    check("Abs(NIntegrate(7*10^-22*x^(1/3)*Boole(y < x), {x, 0, 1}, {y, 0, 1})/(3*10^-22) - 1) "
        + "< 10^-12", //
        "True");
    check("Abs(NIntegrate(x*y^3, {x, 0, 1}, {y, -2, 2})) < 10^-12", //
        "True");
  }
}
