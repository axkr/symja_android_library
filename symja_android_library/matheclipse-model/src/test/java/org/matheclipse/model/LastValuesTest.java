package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.matheclipse.model.NumericProcedure.NumberFunction;

/** The values of numeric functions which are kept for the next call. */
public class LastValuesTest {

  /** A slope is calculated with one array whose number changes from call to call. */
  @Test
  public void theArrayOfThePointMayChange() {
    NumberFunction square = x -> new double[] {x[0] * x[0]};
    LastValues last = new LastValues();
    double[] numbers = new double[1];
    for (int i = 0; i < 1000; i++) {
      numbers[0] = i;
      last.put(square, numbers, square.values(numbers));
    }
    assertEquals(LastValues.MAX_POINTS, last.size());
    assertArrayEquals(new double[] {998.0 * 998.0}, last.get(square, new double[] {998.0}));
    assertNull(last.get(square, new double[] {3.0}));
    assertNull(last.get(x -> x, new double[] {998.0}));
  }
}
