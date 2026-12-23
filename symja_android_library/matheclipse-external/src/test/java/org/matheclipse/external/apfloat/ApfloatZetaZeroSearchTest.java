package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;

public class ApfloatZetaZeroSearchTest {

  /** Z changes its sign within a few units of the last digit. */
  private static void assertZero(Apfloat t, long precision) {
    Apfloat x = t.precision(precision + 10);
    Apfloat delta = new Apfloat("1e" + (t.scale() - precision), precision + 10);
    assertTrue(ApfloatZetaZeroMath.z(x.subtract(delta), precision + 10).signum()
        * ApfloatZetaZeroMath.z(x.add(delta), precision + 10).signum() < 0, t.toString(true));
  }

  @Test
  public void testIndex() {
    for (int index : new int[] {1, 2, 17}) {
      assertZero(ApfloatZetaZeroSearch.imaginaryPart(index, 20), 20);
    }
  }

  @Test
  public void testLowerBound() {
    // the zeros are counted from the bound
    double t = ApfloatZetaZeroSearch.imaginaryPart(6, 16).doubleValue();
    assertEquals(t, ApfloatZetaZeroSearch.imaginaryPartAbove(6, -3.0, 16).doubleValue());
    assertEquals(t, ApfloatZetaZeroSearch.imaginaryPartAbove(6, 0.0, 16).doubleValue());
    assertEquals(t, ApfloatZetaZeroSearch.imaginaryPartAbove(1, t - 0.01, 16).doubleValue());
    double next = ApfloatZetaZeroSearch.imaginaryPart(7, 16).doubleValue();
    assertEquals(next, ApfloatZetaZeroSearch.imaginaryPartAbove(1, t + 0.01, 16).doubleValue());
  }

  @Test
  public void testTooManyZeros() {
    assertThrows(ArithmeticException.class,
        () -> ApfloatZetaZeroSearch.imaginaryPart(Integer.MAX_VALUE, 16));
    // there are more than 2^31 zeros below the bound
    assertThrows(ArithmeticException.class,
        () -> ApfloatZetaZeroSearch.imaginaryPartAbove(1, 1.0e12, 16));
  }
}
