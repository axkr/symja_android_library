package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApfloatGaussLegendre}.
 */
public class ApfloatGaussLegendreTest {

  /** The rule with <code>m</code> nodes is compared with the one with 40 more digits. */
  @Test
  public void testDigitsOfTheRule() {
    for (int m : new int[] {1, 2, 7, 41}) {
      Apfloat[][] rule = ApfloatGaussLegendre.rule(m, 30);
      Apfloat[][] exact = ApfloatGaussLegendre.rule(m, 70);
      for (int k = 0; k < 2; k++) {
        assertEquals(m, rule[k].length);
        for (int i = 0; i < m; i++) {
          Apfloat difference = ApfloatMath.abs(rule[k][i].precision(70).subtract(exact[k][i]));
          assertTrue(
              difference.signum() == 0 || difference.scale() <= exact[k][i].scale() - 29,
              "m=" + m + " " + rule[k][i] + " " + exact[k][i]);
        }
      }
      if (m % 2 == 1) {
        assertEquals(0, rule[0][m / 2].signum());
      }
    }
  }

  /** Two nodes integrate <code>x^2</code> exactly. */
  @Test
  public void testTwoNodes() {
    Apfloat[][] rule = ApfloatGaussLegendre.rule(2, 40);
    Apfloat sum = Apfloat.ZERO;
    for (int i = 0; i < 2; i++) {
      sum = sum.add(rule[1][i].multiply(rule[0][i]).multiply(rule[0][i]));
    }
    Apfloat error = sum.subtract(new Apfloat(2, 40).divide(new Apfloat(3, 40)));
    assertTrue(error.signum() == 0 || error.scale() < -37, error.toString());
  }
}
