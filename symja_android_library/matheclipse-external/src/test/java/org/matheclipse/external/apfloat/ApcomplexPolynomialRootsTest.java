package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.junit.jupiter.api.Test;

public class ApcomplexPolynomialRootsTest {

  private static final FixedPrecisionApfloatHelper H = new FixedPrecisionApfloatHelper(60);

  private static Apcomplex[] numbers(String... x) {
    Apcomplex[] result = new Apcomplex[x.length];
    for (int i = 0; i < x.length; i++) {
      result[i] = new Apfloat(x[i], 60);
    }
    return result;
  }

  /** Every expected root is next to one of the roots. */
  private static void assertContains(Apcomplex[] roots, Apcomplex expected) {
    assertNotNull(roots);
    for (Apcomplex root : roots) {
      Apcomplex difference = H.subtract(root, expected);
      if (ApfloatNumbers.isZeroValue(difference)
          || difference.scale() < expected.scale() - 25L) {
        return;
      }
    }
    assertTrue(false, "no root " + expected);
  }

  @Test
  public void testStartValuesKeepTheirOrder() {
    // (x-1)*(x-2)*(x-3)
    boolean[] fromStart = new boolean[1];
    Apcomplex[] roots = ApcomplexPolynomialRoots.roots(numbers("-6", "11", "-6", "1"),
        numbers("2.99", "1.01", "2.02"), H, fromStart, () -> {
        });
    assertTrue(fromStart[0]);
    int[] expected = {3, 1, 2};
    for (int i = 0; i < 3; i++) {
      assertContains(new Apcomplex[] {roots[i]}, new Apfloat(expected[i], 60));
    }
  }

  @Test
  public void testWithoutStartValues() {
    // (x^2+4)*(x-5)
    boolean[] fromStart = new boolean[1];
    Apcomplex[] roots = ApcomplexPolynomialRoots.roots(numbers("-20", "4", "-5", "1"), null, H,
        fromStart, () -> {
        });
    assertFalse(fromStart[0]);
    assertContains(roots, new Apfloat(5, 60));
    assertContains(roots, new Apcomplex(Apfloat.ZERO, new Apfloat(2, 60)));
    assertContains(roots, new Apcomplex(Apfloat.ZERO, new Apfloat(-2, 60)));
  }

  @Test
  public void testCoefficientsBeyondTheMachineNumbers() {
    // 10^400*(x^2-3*x+2)
    Apcomplex[] roots = ApcomplexPolynomialRoots.roots(numbers("2e400", "-3e400", "1e400"), null, H,
        new boolean[1], () -> {
        });
    assertContains(roots, new Apfloat(1, 60));
    assertContains(roots, new Apfloat(2, 60));
  }
}
