package org.matheclipse.model;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.matheclipse.model.NumericProcedure.NumberFunction;

/** The values of numeric functions at the points for which they were needed last. */
final class LastValues {

  /** The number of points which are kept. */
  static final int MAX_POINTS = 64;

  private record Point(NumberFunction function, double[] numbers) {
    @Override
    public boolean equals(Object other) {
      return other instanceof Point point && function == point.function
          && Arrays.equals(numbers, point.numbers);
    }

    @Override
    public int hashCode() {
      return Arrays.hashCode(numbers);
    }
  }

  private final Map<Point, double[]> points = new LinkedHashMap<>(MAX_POINTS, 0.75f, true) {
    private static final long serialVersionUID = 1L;

    @Override
    protected boolean removeEldestEntry(Map.Entry<Point, double[]> eldest) {
      return size() > MAX_POINTS;
    }
  };

  /** The values at a point, or <code>null</code> if they are not known. */
  synchronized double[] get(NumberFunction function, double[] numbers) {
    return points.get(new Point(function, numbers));
  }

  /** Keep the values at a point. The caller may go on changing the array <code>numbers</code>. */
  synchronized void put(NumberFunction function, double[] numbers, double[] values) {
    points.put(new Point(function, numbers.clone()), values);
  }

  synchronized int size() {
    return points.size();
  }
}
