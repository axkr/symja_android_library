package org.matheclipse.core.numerics.optim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The convex quadratic programs of {@link ConvexQuadraticProgram}. */
public class ConvexQuadraticProgramTest {

  private static final double[][] CIRCLES = {{2.0, 0.0}, {0.0, 2.0}};

  private static void assertSolution(double[] point, double[] multipliers,
      ConvexQuadraticProgram.Solution solution) {
    assertNotNull(solution);
    assertArrayEquals(point, solution.point, 1e-12);
    assertArrayEquals(multipliers, solution.multipliers, 1e-12);
  }

  @Test
  public void testActiveAndInactiveInequality() {
    // (x+2)^2 + (y+1)^2 for x >= -1 and 2*x-2*y >= -1: only the first one is active
    assertSolution(new double[] {-1.0, -1.0}, new double[] {2.0, 0.0},
        ConvexQuadraticProgram.solve(CIRCLES, new double[] {4.0, 2.0}, List.of(),
            List.of(new double[] {1.0, 0.0, -1.0}, new double[] {2.0, -2.0, -1.0})));
  }

  @Test
  public void testMultipliersBelongToTheUnscaledRows() {
    // x^2 + y^2 for 5*x >= 10; the row without coefficients is always satisfied
    assertSolution(new double[] {2.0, 0.0}, new double[] {0.0, 0.8},
        ConvexQuadraticProgram.solve(CIRCLES, new double[2], List.of(),
            List.of(new double[] {0.0, 0.0, -1.0}, new double[] {5.0, 0.0, 10.0})));
  }

  @Test
  public void testDependentEquations() {
    double[] sum = {1.0, 1.0, 3.0};
    assertSolution(new double[] {1.5, 1.5}, new double[0], ConvexQuadraticProgram.solve(CIRCLES,
        new double[2], List.of(sum, new double[] {-2.0, -2.0, -6.0}), List.of()));
    // a contradiction
    assertNull(ConvexQuadraticProgram.solve(CIRCLES, new double[2],
        List.of(sum, new double[] {2.0, 2.0, 5.0}), List.of()));
  }

  @Test
  public void testNoSolution() {
    // x >= 1 and x <= 0
    assertNull(ConvexQuadraticProgram.solve(CIRCLES, new double[2], List.of(),
        List.of(new double[] {1.0, 0.0, 1.0}, new double[] {-1.0, 0.0, 0.0})));
    // 0 >= 1
    assertNull(ConvexQuadraticProgram.solve(CIRCLES, new double[2], List.of(),
        List.of(new double[] {0.0, 0.0, 1.0})));
  }

  @Test
  public void testNotStrictlyConvex() {
    List<double[]> box = List.of(new double[] {1.0, 0.0, 0.0}, new double[] {0.0, 1.0, 0.0});
    // x^2 - y^2
    assertNull(ConvexQuadraticProgram.solve(new double[][] {{2.0, 0.0}, {0.0, -2.0}},
        new double[2], List.of(), box));
    // (x+y)^2
    assertNull(ConvexQuadraticProgram.solve(new double[][] {{2.0, 2.0}, {2.0, 2.0}},
        new double[2], List.of(), box));
  }
}
