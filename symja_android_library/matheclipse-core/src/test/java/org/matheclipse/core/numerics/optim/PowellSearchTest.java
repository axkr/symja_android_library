package org.matheclipse.core.numerics.optim;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Random;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.optim.InitialGuess;
import org.hipparchus.optim.MaxEval;
import org.hipparchus.optim.MaxIter;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunction;
import org.junit.jupiter.api.Test;

public class PowellSearchTest {

  private static double value(int kind, double a, double b, double k, double[] p) {
    final double x = p[0];
    final double y = p[1];
    switch (kind) {
      case 0:
        return (x - a) * (x - a) + k * (y + x * b) * (y + x * b) + Math.cos(y) / 4.0;
      case 1:
        return k * (y - x * x) * (y - x * x) + (a - x) * (a - x);
      default:
        return Math.abs(x - a) + (x + y) * (x + y) + k * (y - b) * (y - b);
    }
  }

  /**
   * A search for the only minimum which returns a point has converged there: none of its line
   * searches has found a clearly better one, whatever the limit of the iterations is.
   */
  @Test
  public void testResultIsBestPoint() {
    final Random random = new Random(7);
    int converged = 0;
    for (int i = 0; i < 300; i++) {
      final int kind = i % 3;
      final double a = 6.0 * random.nextDouble() - 3.0;
      final double b = 0.3 + 1.7 * random.nextDouble();
      final double k = 0.5 + 20.0 * random.nextDouble();
      final double[] start = {8.0 * random.nextDouble() - 4.0, 8.0 * random.nextDouble() - 4.0};
      for (int limit = 1; limit <= 40; limit++) {
        final double[] best = {Double.POSITIVE_INFINITY};
        final ObjectiveFunction function = new ObjectiveFunction(p -> {
          final double v = value(kind, a, b, k, p);
          best[0] = Math.min(best[0], v);
          return v;
        });
        try {
          final PointValuePair result = new PowellSearch(1e-10, Math.ulp(1d), 1e-10, Math.ulp(1d))
              .optimize(new MaxEval(100000), new MaxIter(limit), function, GoalType.MINIMIZE,
                  new InitialGuess(start));
          converged++;
          assertTrue(result.getValue() - best[0] <= 1e-6 * (1.0 + Math.abs(best[0])), //
              "function " + i + ", limit " + limit + ": " + result.getValue() + " > " + best[0]);
        } catch (MathIllegalStateException mise) {
          // the limit is reported
        }
      }
    }
    assertTrue(converged > 1000);
  }
}
