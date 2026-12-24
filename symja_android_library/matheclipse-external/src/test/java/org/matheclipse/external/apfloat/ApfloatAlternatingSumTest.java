package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.junit.jupiter.api.Test;

/** Tests of the acceleration of an alternating series. */
public class ApfloatAlternatingSumTest {

  @Test
  public void testAlternatingSum() {
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(50);
    Apfloat[] a = new Apfloat[60];
    for (int k = 0; k < a.length; k++) {
      a[k] = h.divide(new Apfloat(1, 50), new Apfloat(k + 1, 50));
    }
    Apfloat log2 = ApfloatMath.log(new Apfloat(2, 50));
    assertTrue(log2.equalDigits(ApfloatSeriesAcceleration.alternatingSum(a, 60, h)) >= 45);
    assertTrue(log2.equalDigits(ApfloatSeriesAcceleration.alternatingSum(a, 30, h)) >= 22);
  }
}
