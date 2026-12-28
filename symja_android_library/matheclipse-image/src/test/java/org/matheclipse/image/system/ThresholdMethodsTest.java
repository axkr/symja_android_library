package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

/** The ways to shrink the samples of a list with Threshold. */
public class ThresholdMethodsTest extends AbstractTestCase {

  @Test
  public void testHardAndSoft() {
    check("Threshold({1., -2., 3., 4.}, 2)", //
        "{0.0,0.0,3.0,4.0}");
    check("Threshold({1, -2, 3, 4}, {\"Soft\", 1})", //
        "{0.0,-1.0,2.0,3.0}");
  }

  @Test
  public void testFirm() {
    check("Round(Threshold({1., -2., 3., 5.}, {\"Firm\", 1, 3}), 0.001)", //
        "{0.0,-1.333,2.667,5.0}");
    check("Threshold({1., -2., 3., 4.}, {\"Firm\", 3, 1})", //
        "{0.0,0.0,0.0,2.0}");
  }

  @Test
  public void testGarrote() {
    check("Threshold({1., -2., 4., 5.}, {\"PiecewiseGarrote\", 2})", //
        "{0.0,0.0,3.0,4.2}");
    check("Threshold({0., -2., 1.}, {\"SmoothGarrote\", 2, 1})", //
        "{0.0,-1.0,0.2}");
  }

  @Test
  public void testHyperbola() {
    check("Threshold({1., -5., 13.}, {\"Hyperbola\", 3})", //
        "{0.0,-4.0,12.64911}");
  }

  @Test
  public void testUnknownMethod() {
    check("Threshold({1., 2.}, {\"Bent\", 1})", //
        "Threshold({1.0,2.0},{Bent,1})");
  }
}
