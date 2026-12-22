package org.matheclipse.core.expression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

public class IntegerShiftTest {

  /** A small integer shifted beyond the range of an <code>int</code>. */
  @Test
  public void testShiftLeft() {
    for (long value : new long[] {1L, 3L, -5L, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
      for (int n : new int[] {1, 29, 30, 31, 32, 64}) {
        assertEquals(BigInteger.valueOf(value).shiftLeft(n),
            F.ZZ(value).shiftLeft(n).toBigNumerator());
      }
    }
  }
}
