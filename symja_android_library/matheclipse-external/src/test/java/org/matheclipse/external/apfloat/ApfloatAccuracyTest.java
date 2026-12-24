package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.function.LongFunction;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/** Tests of {@link ApfloatAccuracy}. */
public class ApfloatAccuracyTest {

  @Test
  public void testRoundedLog10AbsNextToOne() {
    // Log10(1+d) = d*Log10(E) for a tiny d
    assertEquals(4.342944819032518e-21,
        ApfloatAccuracy.roundedLog10Abs(new Apfloat("1.00000000000000000001", 30)));
    assertEquals(4.342944819032518e-26,
        ApfloatAccuracy.roundedLog10Abs(new Apfloat("-1.0000000000000000000000001")), 1.0e-41);
    assertEquals(-4.342944819032518e-30,
        ApfloatAccuracy.roundedLog10Abs(new Apfloat("0.99999999999999999999999999999", 30)));
    assertEquals(0.0, ApfloatAccuracy.roundedLog10Abs(new Apfloat(1)));
    assertEquals(0.8450980400142568, ApfloatAccuracy.roundedLog10Abs(new Apfloat(7)));
  }

  @Test
  public void testAgreeingEvaluationBeyondTheRangeOfADouble() {
    // the value 3 with a rounding error which changes with the digits, of terms of the given size
    assertNull(ApfloatAccuracy.agreeingEvaluation(noisy(400), 40));
    assertEquals(3.0, ApfloatAccuracy.agreeingEvaluation(noisy(200), 40).doubleValue());
  }

  private static LongFunction<Apcomplex> noisy(long log10Terms) {
    return digits -> new Apfloat(3).add(
        ApfloatMath.scale(new Apfloat(digits % 40 == 0 ? 1 : 2), log10Terms - digits));
  }

  @Test
  public void testLogAbs() {
    assertEquals(4.815891208303745, ApfloatAccuracy.logAbs(new Apfloat("-123.456789012345", 30)),
        1.0e-14);
    assertEquals(-11512.714743948014, ApfloatAccuracy.logAbs(new Apfloat("1.23456789e-5000", 30)),
        1.0e-11);
  }
}
