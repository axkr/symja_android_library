package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

public class ApfloatSparsePolynomialRootsTest {

  private static List<Apfloat> roots(long digits, long[] e, String... c) {
    return ApfloatSparsePolynomialRoots.nonzeroRoots(e,
        Arrays.stream(c).map(BigInteger::new).toArray(BigInteger[]::new), digits, () -> {
        });
  }

  private static void assertRoots(List<Apfloat> actual, List<Apfloat> expected, long digits) {
    assertEquals(expected.size(), actual.size());
    for (int i = 0; i < actual.size(); i++) {
      Apfloat difference = ApfloatMath.abs(actual.get(i).subtract(expected.get(i)));
      assertTrue(difference.signum() == 0
          || difference.scale() <= expected.get(i).scale() - digits + 1L, actual + " " + expected);
    }
  }

  @Test
  public void testRationalRoots() {
    // x^2*(x-2)*(x+3)*(2*x-1)
    assertRoots(roots(40, new long[] {2, 3, 4, 5}, "6", "-13", "1", "2"),
        List.of(new Apfloat(-3, 60), new Apfloat("0.5", 60), new Apfloat(2, 60)), 40);
  }

  @Test
  public void testNoRealRoot() {
    assertTrue(roots(40, new long[] {0, 6, 1000}, "1", "3", "5").isEmpty());
    assertTrue(roots(40, new long[] {7}, "3").isEmpty());
  }

  @Test
  public void testMultipleRoot() {
    // (x^500-3)^2
    assertNull(roots(40, new long[] {0, 500, 1000}, "9", "-6", "1"));
  }

  @Test
  public void testPrecisionOfLargeDegrees() {
    // roots next to 1 of a polynomial whose coefficients differ by many orders of magnitude
    long[] e = {7286338251L, 12900579805L, 94601659302L, 122204918650L};
    String[] c = {"-3970000000000", "87800000000000000000000", "331000000", "-84700"};
    assertRoots(roots(40, e, c), roots(120, e, c), 40);
    e = new long[] {1849, 5804, 8555, 13516, 34346, 35599};
    c = new String[] {"4500000", "-31500000", "-9770000000000000000000",
        "-59800000000000000000000000000000", "-118000000000000000000000", "-4890"};
    assertEquals(4, roots(40, e, c).size());
    assertRoots(roots(40, e, c), roots(120, e, c), 40);
  }
}
