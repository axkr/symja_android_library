package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/** Tests of the sums over primes with a logarithm and of the derivatives of the prime zeta function. */
public class PrimeLogarithmSumTest {

  private static void assertClose(Apcomplex expected, Apcomplex actual, long digits) {
    assertTrue(expected.subtract(actual).scale() <= expected.scale() - digits,
        expected + " but was " + actual);
  }

  /** The sum over the primes itself, for a large exponent. */
  private static Apfloat direct(int order, int s, long precision) {
    Apfloat sum = Apfloat.ZERO;
    for (int p = 2; p < 2000; p++) {
      boolean prime = true;
      for (int d = 2; d * d <= p; d++) {
        prime &= p % d != 0;
      }
      if (prime) {
        Apfloat x = new Apfloat(p, precision + 10);
        sum = sum.add(ApfloatMath.pow(ApfloatMath.log(x).negate(), order)
            .divide(ApfloatMath.pow(x, s)));
      }
    }
    return sum;
  }

  @Test
  public void testDerivativeAgainstDirectSum() {
    for (int order = 1; order <= 4; order++) {
      assertClose(direct(order, 20, 40),
          ApcomplexZetaMath.primeZetaDerivative(order, new Apfloat(20, 40)), 38);
    }
  }

  @Test
  public void testDerivativePrecisions() {
    Apcomplex exact = ApcomplexZetaMath.primeZetaDerivative(2, new Apfloat("1.5", 80));
    for (int precision : new int[] {16, 25, 40, 60}) {
      assertClose(exact,
          ApcomplexZetaMath.primeZetaDerivative(2, new Apfloat("1.5", precision)), precision - 2);
    }
  }

  @Test
  public void testDerivativeRange() {
    assertThrows(ArithmeticException.class,
        () -> ApcomplexZetaMath.primeZetaDerivative(1, new Apfloat(1, 20)));
    assertThrows(ArithmeticException.class,
        () -> ApcomplexZetaMath.primeZetaDerivative(0, new Apfloat(2, 20)));
  }

  @Test
  public void testLogarithmSum() {
    // the weights MoebiusMu(k) at 3*k give Sum(Log(p)/p^3)
    int[] mu = {0, 1, -1, -1, 0, -1, 1, -1, 0, 0, 1, -1, 0, -1, 1, 1, 0, -1, 0, -1, 0, 1, 1, -1,
        0, 0, 1, 0, 0, -1, -1, -1, 0, 1, 1, 1, 0, -1, 1, 1, 0, -1};
    Apfloat[] v = new Apfloat[3 * mu.length];
    for (int k = 1; k < mu.length; k++) {
      if (mu[k] != 0) {
        v[3 * k] = new Apfloat(mu[k], 60);
      }
    }
    Apfloat sum = PrimeLogarithmSum.sum(v, new long[] {}, 30, () -> {});
    assertClose(ApcomplexZetaMath.primeZetaDerivative(1, new Apfloat(3, 40)).negate(), sum, 29);
  }
}
