package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.math.BigInteger;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;

/** Tests of the terminating hypergeometric series with exact parameters. */
public class ApcomplexTerminating2F1Test {

  private static void assertClose(String expected, Apfloat actual, long digits) {
    Apfloat e = new Apfloat(expected, 60);
    assertTrue(e.equalDigits(actual) >= digits, expected + " but was " + actual);
  }

  private static BigInteger[] big(long... x) {
    BigInteger[] result = new BigInteger[x.length];
    for (int i = 0; i < x.length; i++) {
      result[i] = BigInteger.valueOf(x[i]);
    }
    return result;
  }

  @Test
  public void testValues() {
    Apcomplex value = ApcomplexHypergeometricMath.terminating2F1(big(-60, 7, 9, 8), big(0, 0, 0, 0),
        big(1, 3, 7, 9), 60, 30, () -> {});
    assertEquals(0, value.imag().signum());
    assertClose("0.000004175267481072784558486607284969236802868", value.real(), 29);
    value = ApcomplexHypergeometricMath.terminating2F1(big(-25, 14, 9, 8), big(0, 3, 0, 0),
        big(1, 6, 7, 9), 25, 30, () -> {});
    assertClose("0.000471152646404189937754297443362655021321", value.real(), 28);
    assertClose("0.00006460342743576378656372362278732169948638", value.imag(), 28);
  }

  @Test
  public void testNoValue() {
    // c == -3 is a pole before the end of the series
    assertNull(ApcomplexHypergeometricMath.terminating2F1(big(-5, 1, -3, 1), big(0, 0, 0, 0),
        big(1, 3, 1, 2), 5, 30, () -> {}));
    // 2F1(-1,1;1;1) == 0
    assertNull(ApcomplexHypergeometricMath.terminating2F1(big(-1, 1, 1, 1), big(0, 0, 0, 0),
        big(1, 1, 1, 1), 1, 30, () -> {}));
  }

  @Test
  public void testCheckpoint() {
    assertThrows(IllegalStateException.class,
        () -> ApcomplexHypergeometricMath.terminating2F1(big(-60, 7, 9, 8), big(0, 0, 0, 0),
            big(1, 3, 7, 9), 60, 30, () -> {
              throw new IllegalStateException();
            }));
  }
}
