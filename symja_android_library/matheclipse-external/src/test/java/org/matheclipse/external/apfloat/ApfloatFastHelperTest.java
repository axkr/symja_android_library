package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.junit.jupiter.api.Test;

/** {@link ApfloatFastHelper} against the functions of the library with more digits. */
public class ApfloatFastHelperTest {

  private static final long[] PRECISIONS = {17, 20, 50, 100, 250};

  /** At most two units in the last of <code>digits</code> digits. */
  private static void assertClose(String message, Apcomplex expected, Apcomplex actual,
      long digits) {
    final Apcomplex difference = ApfloatNumbers.precisionOfParts(actual, 2 * digits + 40)
        .subtract(ApfloatNumbers.precisionOfParts(expected, 2 * digits + 40));
    if (ApfloatNumbers.isZeroValue(difference)) {
      return;
    }
    final double units = ApfloatNumbers.log10Abs(difference)
        - (ApfloatNumbers.log10Abs(expected) - digits + 1);
    assertTrue(units <= Math.log10(2.0), message + ": " + expected + " but was " + actual);
  }

  private static Apfloat number(Random random, long digits, int minScale, int maxScale) {
    final StringBuilder text = new StringBuilder(random.nextBoolean() ? "0." : "-0.");
    text.append(1 + random.nextInt(9));
    for (int i = 1; i < digits; i++) {
      text.append(random.nextInt(10));
    }
    text.append('e').append(minScale + random.nextInt(maxScale - minScale + 1));
    return new Apfloat(text.toString(), digits);
  }

  private static Apfloat positive(Apfloat x) {
    return x.signum() < 0 ? x.negate() : x;
  }

  @Test
  public void testRandomArguments() {
    final Random random = new Random(20);
    for (long p : PRECISIONS) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      final FixedPrecisionApfloatHelper more = new FixedPrecisionApfloatHelper(p + 40);
      for (int i = 0; i < 12; i++) {
        final Apfloat x = number(random, p, -4, 5);
        final Apfloat base = positive(number(random, p, -300, 300));
        final Apfloat y = number(random, p, -4, 1);
        final Apcomplex z = new Apcomplex(number(random, p, -2, 2), number(random, p, -2, 2));
        final Apcomplex w = new Apcomplex(number(random, p, -2, 1), number(random, p, -2, 1));
        assertClose("exp " + x, more.exp(x), h.exp(x), p);
        assertClose("log " + base, more.log(base), h.log(base), p);
        assertClose("pow " + base + ", " + y, more.pow(base, y), h.pow(base, y), p);
        assertClose("exp " + z, more.exp(z), h.exp(z), p);
        assertClose("log " + z, more.log(z), h.log(z), p);
        assertClose("pow " + z + ", " + w, more.pow(z, w), h.pow(z, w), p);
        assertEquals(p, h.exp(x).precision());
        assertEquals(p, h.pow(base, y).precision());
      }
    }
  }

  /** An exact root isn't one unit too low. */
  @Test
  public void testPerfectPowers() {
    for (long p : new long[] {17, 20, 30, 45, 64, 100}) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      for (long b = 2; b <= 30; b++) {
        final Apfloat base = new Apfloat(b * b * b * b, p);
        final String message = b + "^4, p=" + p;
        final Apfloat half = h.pow(base, new Apfloat("0.5", p));
        assertEquals(0, half.compareTo(new Apfloat(b * b)), message);
        assertEquals(p, half.precision(), message);
        assertEquals(0, h.pow(base, new Apfloat("0.25", p)).compareTo(new Apfloat(b)), message);
        assertEquals(0,
            h.pow(base, new Apfloat("0.75", p)).compareTo(new Apfloat(b * b * b)), message);
        final Apcomplex complex =
            h.pow(new Apcomplex(base.negate()), new Apcomplex(new Apfloat("0.5", p)));
        assertEquals(0, complex.imag().compareTo(new Apfloat(b * b)), message);
      }
    }
  }

  /** The other values are cut, so that <code>E</code> is recognized. */
  @Test
  public void testEulerE() {
    for (long p = 17; p <= 200; p++) {
      assertTrue(ApfloatNumbers.isEulerE(new ApfloatFastHelper(p).exp(new Apfloat(1))), "p=" + p);
    }
  }

  /** The logarithm of a number next to 1 keeps its digits, also as a part of a power. */
  @Test
  public void testNextToOne() {
    for (long p : PRECISIONS) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      final FixedPrecisionApfloatHelper more = new FixedPrecisionApfloatHelper(2 * p + 40);
      for (String sign : new String[] {"3e-", "-7e-"}) {
        final Apfloat x = new Apfloat(1).add(new Apfloat(sign + (p - 2), p)).precision(p);
        final Apfloat y = new Apfloat("123456.75", p);
        assertClose("log " + x, more.log(x), h.log(x), p);
        assertClose("pow " + x, more.pow(x, y), h.pow(x, y), p);
        final Apcomplex z = new Apcomplex(x, new Apfloat("2e-" + (p - 3), p));
        assertClose("log " + z, more.log(z), h.log(z), p);
      }
    }
  }

  @Test
  public void testTinyAndLargeArguments() {
    for (long p : PRECISIONS) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      final FixedPrecisionApfloatHelper more = new FixedPrecisionApfloatHelper(p + 40);
      for (String text : new String[] {"0", "1e-7", "-2.5e-40", "3e-100000", "12345678.75",
          "-987654321.5", "1.5e16"}) {
        final Apfloat x = new Apfloat(text, p);
        assertClose("exp " + x, more.exp(x), h.exp(x), p);
        final Apcomplex z = new Apcomplex(new Apfloat("-300.25", p), x);
        if (x.scale() < 10) {
          assertClose("exp " + z, more.exp(z), h.exp(z), p);
        }
      }
      final Apfloat large = new Apfloat("7e123456789", p);
      assertClose("log " + large, more.log(large), h.log(large), p);
      assertClose("pow " + large, more.pow(large, new Apfloat("0.3", p + 40)),
          h.pow(large, new Apfloat("0.3", p + 40)), p);
    }
  }

  /** An imaginary part below the precision doesn't choose the side of the branch cut. */
  @Test
  public void testSideOfBranchCut() {
    for (long p : new long[] {20, 60, 600}) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      final Apfloat re = new Apfloat("-2.5", p);
      assertEquals(-1, h.log(new Apcomplex(re, new Apfloat("-1e-" + (p - 2), p))).imag().signum());
      assertEquals(1, h.log(new Apcomplex(re, new Apfloat("1e-" + (p - 2), p))).imag().signum());
      for (long below = 0; below < 10; below++) {
        final Apcomplex noise = new Apcomplex(re, new Apfloat("-1e-" + (p + below), p));
        assertEquals(1, h.log(noise).imag().signum(), "p=" + p + " below=" + below);
        assertEquals(1, h.pow(noise, new Apfloat("0.5", p)).imag().signum());
      }
    }
  }

  /** Next to 1 by less than the precision: the digits aren't calculated down to the difference. */
  @Test
  public void testNextToOneBelowPrecision() {
    final ApfloatFastHelper h = new ApfloatFastHelper(30);
    final Apcomplex z = new Apcomplex(new Apfloat(1), new Apfloat("1e-1000000", 30));
    assertClose("sqrt", new Apfloat(1), h.pow(z, new Apfloat("0.5", 30)), 30);
    final Apfloat x = new Apfloat(1).add(new Apfloat("1e-60", 30));
    assertClose("sqrt", new Apfloat(1), h.pow(x, new Apfloat("0.5", 30)), 30);
    assertClose("log", new Apfloat("1e-60", 30), h.log(x), 29);
  }

  @Test
  public void testMinusOne() {
    final FixedPrecisionApfloatHelper more = new FixedPrecisionApfloatHelper(80);
    final ApfloatFastHelper h = new ApfloatFastHelper(30);
    final Apfloat third = new Apfloat(1).divide(new Apfloat(3, 80));
    for (Apcomplex z : new Apcomplex[] {new Apfloat(-1), new Apfloat(-1, 30),
        new Apcomplex(new Apfloat(-1), new Apfloat("1e-20", 30)),
        new Apcomplex(new Apfloat(-1), new Apfloat("1e-60", 30))}) {
      assertClose("log " + z, more.log(z), h.log(z), 30);
      assertClose("pow " + z, more.pow(z, third), h.pow(z, third), 30);
    }
    assertEquals(0, h.log((Apcomplex) new Apfloat(-1)).real().signum());
  }

  @Test
  public void testSpecialArguments() {
    final ApfloatFastHelper h = new ApfloatFastHelper(30);
    final Apfloat half = new Apfloat("0.5", 30);
    assertEquals(new Apfloat(1), h.exp(Apfloat.ZERO));
    assertEquals(Apfloat.ZERO, h.log(new Apfloat(1)));
    assertEquals(new Apfloat(1), h.pow(half, Apfloat.ZERO));
    assertEquals(half, h.pow(half, new Apfloat(1)));
    assertEquals(Apfloat.ZERO, h.pow(Apfloat.ZERO, half));
    assertEquals(new Apfloat(-8), h.pow(new Apfloat(-2), new Apfloat(3)));
    assertThrows(ArithmeticException.class, () -> h.log(Apfloat.ZERO));
    assertThrows(ArithmeticException.class, () -> h.pow(new Apfloat(-2), half));
    assertThrows(ArithmeticException.class, () -> h.pow(Apfloat.ZERO, half.negate()));
  }

  /** The principal branch of Lambert's W function on both sides of its cut. */
  @Test
  public void testLambertWNextToBranchCut() {
    for (long p : new long[] {17, 50}) {
      final ApfloatFastHelper h = new ApfloatFastHelper(p);
      final Apfloat minusOnePerE = h.exp(new Apfloat(-1)).negate();
      for (String re : new String[] {"-1.3", "-0.9", "-0.7569", "-0.5169", "-0.4169",
          "-0.4069463433699792", "-0.37", "-0.368", "-0.36788"}) {
        for (String im : new String[] {"0", "1e-14", "-1e-14", "1e-9", "-1e-9", "0.001", "-0.001",
            "0.05", "-0.05"}) {
          final Apfloat y = new Apfloat(im, p);
          final Apcomplex z = new Apcomplex(new Apfloat(re, p), y);
          final Apcomplex w = h.w(z);
          final double u = w.real().doubleValue();
          final double v = w.imag().doubleValue();
          final String message = "w " + z + " p=" + p;
          // the principal branch is the region between the curves -v*Cot(v)+I*v, |v|<Pi
          assertTrue(y.signum() < 0 ? v < 0.0 : v > 0.0, message + ": " + w);
          assertTrue(Math.abs(v) < Math.PI && u > -v / Math.tan(v) - 1.0e-9, message + ": " + w);
          // digits are lost next to the branch point only
          final Apcomplex residual = w.multiply(h.exp(w)).subtract(z);
          assertTrue(residual.scale() <= 2 - p || ApfloatNumbers.isZeroValue(residual),
              message + ": " + residual);
          assertEquals(w, h.w(z, 0), message);
        }
      }
      // the library's series next to the branch point
      assertTrue(
          Math.abs(h.w((Apcomplex) minusOnePerE).real().doubleValue() + 1.0) < 1.0e-6);
    }
  }

  @Test
  public void testLambertWDigits() {
    // values of mpmath
    final ApfloatFastHelper h = new ApfloatFastHelper(50);
    assertClose("w -0.407",
        new Apcomplex(new Apfloat("-0.93247628593427873131564085233274678232590634552948", 50),
            new Apfloat("0.44705321874615707119242474318540629315384465957065", 50)),
        h.w((Apcomplex) new Apfloat("-0.407", 50)), 50);
    assertClose("w -0.45-0.00001*I",
        new Apcomplex(new Apfloat("-0.86503277474354206047999306195119369892792075502146", 50),
            new Apfloat("-0.62771457752974329869288472592326751478848655624665", 50)),
        h.w(new Apcomplex(new Apfloat("-0.45", 50), new Apfloat("-0.00001", 50))), 50);
  }
}
