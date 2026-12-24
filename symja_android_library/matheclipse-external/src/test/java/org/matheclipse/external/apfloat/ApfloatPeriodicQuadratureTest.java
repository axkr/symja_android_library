package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

public class ApfloatPeriodicQuadratureTest {

  private static final long DIGITS = 60;

  private static Apfloat number(String x) {
    return new Apfloat(x, DIGITS);
  }

  private static void assertValue(Apcomplex value, Apfloat expected) {
    Apfloat difference = value.real().subtract(expected);
    assertTrue(value.imag().signum() == 0 && (difference.signum() == 0
        || difference.scale() < expected.scale() - 11L), value + " " + expected);
  }

  @Test
  public void testSineIntegral() throws ApfloatDoubleExponential.Failure {
    // Sin(x)/x from a to Infinity is Pi/2-SinIntegral(a), and the function is even
    ApfloatDoubleExponential.Sampler f = x -> ApfloatMath.sin(x).divide(x);
    Apfloat period = ApfloatMath.pi(DIGITS).multiply(new Apfloat(2));
    Apfloat a = number("1.5");
    Apfloat expected = ApfloatMath.pi(DIGITS).divide(new Apfloat(2))
        .subtract(ApfloatMath.sinIntegral(a));
    assertValue(ApfloatPeriodicQuadrature.integrate(f, a, null, period, 12, () -> {
    }), expected);
    assertValue(ApfloatPeriodicQuadrature.integrate(f, null, a.negate(), period, 12, () -> {
    }), expected);
  }

  @Test
  public void testLeadingZeros() throws ApfloatDoubleExponential.Failure {
    // Sin(x)*Exp(-x) from 4*Pi on: Exp(-4*Pi)/2
    Apfloat period = ApfloatMath.pi(DIGITS).multiply(new Apfloat(2));
    Apfloat start = period.multiply(new Apfloat(2));
    ApfloatDoubleExponential.Sampler f = x -> x.compareTo(start) < 0 ? Apfloat.ZERO
        : ApfloatMath.sin(x).multiply(ApfloatMath.exp(x.negate()));
    assertValue(ApfloatPeriodicQuadrature.integrate(f, Apfloat.ZERO, null, period, 12, () -> {
    }), ApfloatMath.exp(start.negate()).divide(new Apfloat(2)));
  }
}
