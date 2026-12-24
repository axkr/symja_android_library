package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;

/** Tests of the zeta function near its pole and of the zeta sums over roots of primes. */
public class ApcomplexZetaSumsTest {

  private static void assertClose(String expected, Apfloat actual, long digits) {
    Apfloat e = new Apfloat(expected, 60);
    assertTrue(e.equalDigits(actual) >= digits, expected + " but was " + actual);
  }

  @Test
  public void testNearPole() {
    Apfloat s = new Apfloat("1.000000000001", 30);
    assertClose("1000000000000.57721566490160567645199576174487",
        ApcomplexZetaMath.zetaNearPole(s, 30, 1000).real(), 29);
    assertNull(ApcomplexZetaMath.zetaNearPole(s, 30, 5));
    assertNull(ApcomplexZetaMath.zetaNearPole(new Apfloat("1.5", 30), 30, 1000));
    assertNull(ApcomplexZetaMath.zetaNearPole(new Apfloat(1, 30), 30, 1000));
  }

  @Test
  public void testRootLogSum() {
    // log(zeta(3/2)) - log(zeta(2))/2 + log(zeta(3))/3 without the primes 2 and 3
    Apfloat one = new Apfloat(1, 40);
    Apfloat[] weights = {null, null, null, one, one.divide(new Apfloat(-2, 40)), null,
        one.divide(new Apfloat(3, 40))};
    assertClose("0.268381371494741876442560519636763732075876368",
        ApcomplexZetaMath.zetaRootLogSum(weights, 2, new long[] {2, 3}, 40, () -> {}), 38);
  }
}
