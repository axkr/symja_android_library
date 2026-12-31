package org.matheclipse.core.reduce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.hipparchus.complex.Complex;
import org.junit.jupiter.api.Test;

/** The order of the zeros in {@link AnalyticZeros}. */
public class ZeroOrderTest {

  private static List<Complex> sorted(List<Complex> numbers) {
    final List<Complex> result = new ArrayList<>(numbers);
    AnalyticZeros.sort(result, x -> x, 1.0e-9);
    return result;
  }

  /** Real parts which each differ by less than the tolerance from the next one. */
  @Test
  public void testChainOfCloseRealParts() {
    final List<Complex> numbers = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      numbers.add(new Complex(0.7e-9 * i, -i));
    }
    final List<Complex> expected = new ArrayList<>(numbers);
    Collections.reverse(expected);
    final Random random = new Random(7);
    for (int i = 0; i < 50; i++) {
      Collections.shuffle(numbers, random);
      assertEquals(expected, sorted(numbers));
    }
  }

  @Test
  public void testGroups() {
    final Complex a = new Complex(1.0, 2.0);
    final Complex b = new Complex(1.0 + 1.0e-12, -2.0);
    final Complex c = new Complex(-3.0, 5.0);
    final Complex d = new Complex(1.1, -7.0);
    assertEquals(List.of(c, b, a, d), sorted(List.of(a, b, c, d)));
    assertEquals(List.of(), sorted(List.of()));
  }
}
