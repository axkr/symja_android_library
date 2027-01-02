package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApfloatAiryMath}.
 */
public class ApfloatAiryMathTest {

  private static double ai(int k) {
    return ApfloatAiryMath.airyAiZero(k, 20).doubleValue();
  }

  private static double bi(int k) {
    return ApfloatAiryMath.airyBiZero(k, 20).doubleValue();
  }

  @Test
  @Tag("slow")
  public void testAiryAiZero() {
    // https://dlmf.nist.gov/9.9#T1
    assertEquals(-2.33810741, ai(1), 1e-8);
    assertEquals(-4.08794944, ai(2), 1e-8);
    assertEquals(-5.52055983, ai(3), 1e-8);
    assertEquals(-12.82877675, ai(10), 1e-8);
  }

  @Test
  @Tag("slow")
  public void testAiryBiZero() {
    // https://dlmf.nist.gov/9.9#T1
    assertEquals(-1.17371322, bi(1), 1e-8);
    assertEquals(-3.27109330, bi(2), 1e-8);
    assertEquals(-4.83073784, bi(3), 1e-8);
    assertEquals(-12.38641714, bi(10), 1e-8);
  }

  @Tag("slow")
  @Test
  public void testResidual() {
    // the function value at the zero must vanish at the requested precision
    Apfloat tiny = new Apfloat("1e-45");
    for (int k = 1; k <= 4; k += 3) {
      Apfloat a = ApfloatAiryMath.airyAiZero(k, 50);
      assertTrue(ApfloatMath.abs(ApfloatMath.airyAi(a)).compareTo(tiny) < 0, "AiryAiZero " + k);
      Apfloat b = ApfloatAiryMath.airyBiZero(k, 50);
      assertTrue(ApfloatMath.abs(ApfloatMath.airyBi(b)).compareTo(tiny) < 0, "AiryBiZero " + k);
    }
    // consecutive zeros are strictly decreasing, i.e. no zero is skipped or found twice
    double previous = 0.0;
    for (int k = 1; k <= 8; k++) {
      double a = ai(k);
      double b = bi(k);
      // zeros of Ai and Bi interlace: b(k) > a(k) > b(k+1)
      assertTrue(b < previous && a < b, "index " + k);
      previous = a;
    }
  }

  @Test
  public void testLargeIndex() {
    // the phase of the functions has 13 digits in front of the decimal point
    Apfloat a = ApfloatAiryMath.airyAiZero(1000000000000L, 30);
    Apfloat b = ApfloatAiryMath.airyBiZero(1000000000000L, 30);
    assertTrue(ApfloatMath.abs(a.subtract(new Apfloat("-281078366640.144061965173158657e-3")))
        .compareTo(new Apfloat("1e-20")) < 0, a.toString());
    assertTrue(ApfloatMath.abs(b.subtract(new Apfloat("-281078366640.050369176293079406e-3")))
        .compareTo(new Apfloat("1e-20")) < 0, b.toString());
  }

  private static void assertNear(Apfloat expected, Apfloat actual, int digits, String message) {
    Apfloat error = ApfloatMath.abs(expected.subtract(actual));
    assertTrue(error.signum() == 0
        || error.scale() <= expected.scale() - digits, message + ": " + expected + " " + actual);
  }

  @Test
  public void testSeriesOfPositiveArgument() {
    for (String x : new String[] {"0.001", "0.5", "2.75", "7.5"}) {
      Apfloat argument = new Apfloat(x, 40);
      assertNear(ApfloatMath.airyAi(argument), ApfloatAiryMath.airy(argument, false, false, 40),
          37, "Ai " + x);
      assertNear(ApfloatMath.airyAiPrime(argument),
          ApfloatAiryMath.airy(argument, false, true, 40), 37, "Ai' " + x);
      assertNear(ApfloatMath.airyBi(argument), ApfloatAiryMath.airy(argument, true, false, 40),
          37, "Bi " + x);
      assertNear(ApfloatMath.airyBiPrime(argument),
          ApfloatAiryMath.airy(argument, true, true, 40), 37, "Bi' " + x);
    }
  }

  @Test
  public void testWronskianOfSeries() {
    // Ai(x)*Bi'(x)-Ai'(x)*Bi(x) is 1/Pi
    for (int precision : new int[] {20, 60, 200}) {
      Apfloat expected = ApfloatMath.inverseRoot(ApfloatMath.pi(precision), 1);
      for (String x : new String[] {"1e-30", "0.3", "1", "4.2", "11.9", "19.25"}) {
        Apfloat argument = new Apfloat(x, precision);
        assertTrue(ApfloatAiryMath.isSeriesArgument(argument, precision));
        Apfloat ai = ApfloatAiryMath.airy(argument, false, false, precision);
        Apfloat aiPrime = ApfloatAiryMath.airy(argument, false, true, precision);
        Apfloat bi = ApfloatAiryMath.airy(argument, true, false, precision);
        Apfloat biPrime = ApfloatAiryMath.airy(argument, true, true, precision);
        assertEquals(precision, ai.precision());
        assertNear(expected, ai.multiply(biPrime).subtract(aiPrime.multiply(bi)), precision - 2,
            x + " with " + precision + " digits");
      }
    }
    assertTrue(!ApfloatAiryMath.isSeriesArgument(new Apfloat("1000", 30), 30));
    assertTrue(!ApfloatAiryMath.isSeriesArgument(new Apfloat("-2", 30), 30));
  }
}
