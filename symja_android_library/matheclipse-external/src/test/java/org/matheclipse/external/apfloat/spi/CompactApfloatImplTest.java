package org.matheclipse.external.apfloat.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PushbackReader;
import java.io.StringReader;
import java.util.Random;
import java.util.function.Function;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatContext;
import org.apfloat.ApfloatInterruptedException;
import org.apfloat.internal.LongBuilderFactory;
import org.apfloat.spi.ApfloatBuilder;
import org.apfloat.spi.ApfloatImpl;
import org.apfloat.spi.Util;
import org.junit.jupiter.api.Test;

/** Every operation against the implementation of the library: the same digits, precision and scale. */
public class CompactApfloatImplTest {

  private static final ApfloatBuilder COMPACT = new CompactBuilderFactory().getApfloatBuilder();

  private static final ApfloatBuilder LIBRARY = new LongBuilderFactory().getApfloatBuilder();

  /** A number in both implementations. */
  private record Pair(ApfloatImpl compact, ApfloatImpl library) {

    static Pair of(Function<ApfloatBuilder, ApfloatImpl> value) {
      return new Pair(value.apply(COMPACT), value.apply(LIBRARY));
    }

    Pair apply(Pair other, java.util.function.BinaryOperator<ApfloatImpl> operation) {
      return new Pair(operation.apply(compact, other.compact),
          operation.apply(library, other.library));
    }

    Pair apply(java.util.function.UnaryOperator<ApfloatImpl> operation) {
      return new Pair(operation.apply(compact), operation.apply(library));
    }

    void check(String operation) {
      assertEquals(library.signum(), compact.signum(), operation);
      assertEquals(library.precision(), compact.precision(), operation);
      assertEquals(library.toString(false), compact.toString(false), operation);
      assertEquals(library.hashCode(), compact.hashCode(), operation);
      assertEquals(library.isOne(), compact.isOne(), operation);
      assertEquals(library.isShort(), compact.isShort(), operation);
      assertEquals(library.doubleValue(), compact.doubleValue(), operation);
      assertEquals(library.longValue(), compact.longValue(), operation);
      if (library.signum() != 0) {
        assertEquals(library.scale(), compact.scale(), operation);
        assertEquals(library.size(), compact.size(), operation);
      }
    }
  }

  private static String digits(Random random, int radix, int size) {
    final StringBuilder digits = new StringBuilder();
    digits.append(Character.forDigit(1 + random.nextInt(radix - 1), radix));
    while (digits.length() < size) {
      // long runs of the smallest and the largest digit produce carries and cancellation
      final int kind = random.nextInt(6);
      final int run = Math.min(size - digits.length(), 1 + random.nextInt(kind < 2 ? 40 : 6));
      for (int i = 0; i < run; i++) {
        digits.append(Character.forDigit(
            kind == 0 ? 0 : kind == 1 ? radix - 1 : random.nextInt(radix), radix));
      }
    }
    return digits.toString();
  }

  private static Pair number(Random random, int radix, int maxSize, int maxScale) {
    switch (random.nextInt(8)) {
      case 0:
        final long value = random.nextLong() >> random.nextInt(64);
        final long valuePrecision = random.nextBoolean() ? Apfloat.INFINITE : 1 + random.nextInt(40);
        return Pair.of(b -> b.createApfloat(value == 0 ? 1 : value, valuePrecision, radix));
      case 1:
        final double d = (random.nextDouble() - 0.5) * Math.pow(10.0, random.nextInt(40) - 20);
        final long doublePrecision = 1 + random.nextInt(60);
        return Pair.of(b -> b.createApfloat(d == 0.0 ? 1.0 : d, doublePrecision, radix));
      default:
        final String mantissa = digits(random, radix, 1 + random.nextInt(maxSize));
        final int point = random.nextInt(mantissa.length() + 1);
        final String s = (random.nextBoolean() ? "-" : "") + mantissa.substring(0, point) + "."
            + mantissa.substring(point)
            + (radix <= 10 ? "e" + (random.nextInt(2 * maxScale + 1) - maxScale) : "");
        final long precision =
            random.nextInt(4) == 0 ? Apfloat.INFINITE : 1 + random.nextInt(maxSize + 10);
        if (random.nextInt(4) == 0) {
          return Pair.of(b -> {
            try (PushbackReader in = new PushbackReader(new StringReader(s))) {
              return b.createApfloat(in, precision, radix, false);
            } catch (IOException e) {
              throw new AssertionError(e);
            }
          });
        }
        return Pair.of(b -> b.createApfloat(s, precision, radix, false));
    }
  }

  /** The number of digits from the one at <code>scale</code> to the last one. */
  private static long lastDigit(ApfloatImpl x, long scale) {
    return Util.ifFinite(x.precision(), x.precision() + scale - x.scale());
  }

  /** The digits which are left of <code>digits</code>, or 0. */
  private static long matching(long digits, long scaleDifference) {
    return digits == Apfloat.INFINITE ? digits : Math.max(0L, digits - scaleDifference);
  }

  private static String text(Pair x) {
    return x.library.toString(false) + "`" + x.library.precision();
  }

  private static void checkOperations(Random random, Pair x, Pair y, int radix) {
    final String operands = text(x) + " and " + text(y) + " in radix " + radix;
    x.check(operands);
    y.check(operands);
    assertEquals(x.library.toString(true), x.compact.toString(true), operands);
    assertEquals(Integer.signum(x.library.compareTo(y.library)),
        Integer.signum(x.compact.compareTo(y.compact)), operands);
    assertEquals(x.library.equalDigits(y.library), x.compact.equalDigits(y.compact), operands);
    assertEquals(x.library.equals(y.library), x.compact.equals(y.compact), operands);

    final Pair product = x.apply(y, ApfloatImpl::multiply);
    product.check("the product of " + operands);
    x.apply(x, ApfloatImpl::multiply).check("the square of " + operands);
    // the calling class cuts both numbers to the same digit and drops a number without digits
    final long scale = Math.max(x.library.scale(), y.library.scale());
    final long digits = Math.min(lastDigit(x.library, scale), lastDigit(y.library, scale));
    final long xPrecision = matching(digits, scale - x.library.scale());
    final long yPrecision = matching(digits, scale - y.library.scale());
    if (xPrecision > 0 && yPrecision > 0) {
      final Pair a = x.apply(z -> z.precision(xPrecision));
      final Pair b = y.apply(z -> z.precision(yPrecision));
      a.apply(b, (c, d) -> c.addOrSubtract(d, false)).check("the sum of " + operands);
      a.apply(b, (c, d) -> c.addOrSubtract(d, true)).check("the difference of " + operands);
    }
    x.apply(x, (a, b) -> a.addOrSubtract(b, false)).check("the double of " + operands);
    x.apply(x, (a, b) -> a.addOrSubtract(b, true)).check("zero from " + operands);
    if (y.library.isShort() && x.library.precision() != Apfloat.INFINITE) {
      x.apply(y, ApfloatImpl::divideShort).check("the quotient of " + operands);
    }
    x.apply(ApfloatImpl::absFloor).check("the floor of " + operands);
    x.apply(ApfloatImpl::absCeil).check("the ceiling of " + operands);
    x.apply(ApfloatImpl::frac).check("the fractional part of " + operands);
    x.apply(ApfloatImpl::negate).check("the negative of " + operands);
    final long precision = 1 + random.nextInt(80);
    final Pair cut = x.apply(a -> a.precision(precision));
    cut.check(precision + " digits of " + operands);
    cut.apply(y, ApfloatImpl::multiply).check(precision + " digits times " + operands);
    assertEquals(cut.library.equalDigits(x.library), cut.compact.equalDigits(x.compact), operands);
  }

  @Test
  public void testRandomNumbers() {
    final Random random = new Random(20270102L);
    for (int i = 0; i < 6000; i++) {
      checkOperations(random, number(random, 10, 120, 30), number(random, 10, 120, 30), 10);
    }
  }

  /** The numbers and the results on both sides of the largest compact size. */
  @Test
  public void testLargeNumbers() {
    final Random random = new Random(20270103L);
    for (int i = 0; i < 300; i++) {
      checkOperations(random, number(random, 10, 1200, 100), number(random, 10, 700, 100), 10);
    }
  }

  @Test
  public void testOtherRadixes() {
    final Random random = new Random(20270104L);
    for (int radix = Character.MIN_RADIX; radix <= Character.MAX_RADIX; radix++) {
      for (int i = 0; i < 60; i++) {
        checkOperations(random, number(random, radix, 90, 10), number(random, radix, 90, 10),
            radix);
      }
    }
  }

  @Test
  public void testDivisors() {
    final Random random = new Random(20270105L);
    for (int i = 0; i < 3000; i++) {
      final long divisor = switch (random.nextInt(3)) {
        case 0 -> 1L << random.nextInt(50);
        case 1 -> (long) Math.pow(5, random.nextInt(20));
        default -> 1 + (random.nextLong() >>> (8 + random.nextInt(55)));
      };
      final Pair x = number(random, 10, 200, 20);
      final Pair y = Pair.of(b -> b.createApfloat(divisor, Apfloat.INFINITE, 10));
      if (y.library.isShort() && (x.library.precision() != Apfloat.INFINITE || divisor == 1024)) {
        x.apply(y, ApfloatImpl::divideShort).check(text(x) + "/" + divisor);
      }
    }
  }

  @Test
  public void testFactoryIsUsed() {
    assertEquals(CompactBuilderFactory.class,
        ApfloatContext.getContext().getBuilderFactory().getClass());
  }

  @Test
  public void testSerialization() throws Exception {
    final Apfloat x = new Apfloat("3.14159265358979323846264338327950288", 30);
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
      out.writeObject(x);
    }
    try (ObjectInputStream in =
        new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      final Apfloat y = (Apfloat) in.readObject();
      assertEquals(x, y);
      assertEquals(x.multiply(x), y.multiply(y));
    }
  }

  /** A time limit interrupts the thread: every operation must stop. */
  @Test
  public void testInterrupt() {
    final Apfloat x = new Apfloat("1.7", 40);
    Thread.currentThread().interrupt();
    assertThrows(ApfloatInterruptedException.class, () -> x.multiply(x));
    Thread.currentThread().interrupt();
    assertThrows(ApfloatInterruptedException.class, () -> x.add(new Apfloat("0.3", 40)));
    assertTrue(!Thread.interrupted());
  }
}
