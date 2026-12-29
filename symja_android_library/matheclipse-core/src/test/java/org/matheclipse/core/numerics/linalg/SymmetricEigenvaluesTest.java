package org.matheclipse.core.numerics.linalg;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;

/** The decompositions which can be interrupted. */
public class SymmetricEigenvaluesTest {

  private static final EvalEngine ENGINE = new EvalEngine(true);

  /** The matrix <code>Transpose(x).x</code> for random numbers with the given number of rows. */
  private static double[][] gram(int rows, int n, double scale) {
    final Random random = new Random(17);
    final double[][] result = new double[n][n];
    for (int r = 0; r < rows; r++) {
      final double[] x = random.doubles(n, -scale, scale).toArray();
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          result[i][j] += x[i] * x[j];
        }
      }
    }
    return result;
  }

  private static void checkDecomposition(double[][] a) {
    final int n = a.length;
    final double[][] before = java.util.Arrays.stream(a).map(double[]::clone).toArray(double[][]::new);
    final SymmetricEigenvalues eigen = SymmetricEigenvalues.of(a, ENGINE);
    assertArrayEquals(before, a);
    double largest = 0.0;
    for (int i = 0; i < n; i++) {
      largest = Math.max(largest, Math.abs(eigen.values[i]));
    }
    for (int i = 0; i < n; i++) {
      final double[] v = eigen.vectors[i];
      for (int j = 0; j < n; j++) {
        double product = 0.0;
        double image = 0.0;
        for (int k = 0; k < n; k++) {
          product += v[k] * eigen.vectors[j][k];
          image += a[j][k] * v[k];
        }
        assertEquals(i == j ? 1.0 : 0.0, product, 1.0e-12);
        assertEquals(eigen.values[i] * v[j], image, 1.0e-12 * largest);
      }
      if (i > 0) {
        assertEquals(true, eigen.values[i - 1] >= eigen.values[i]);
      }
    }
  }

  @Test
  public void testDecomposition() {
    checkDecomposition(new double[][] {{-3.0}});
    checkDecomposition(new double[][] {{2.0, 1.0}, {1.0, -2.0}});
    checkDecomposition(new double[4][4]);
    checkDecomposition(gram(60, 40, 1.0));
    // singular ones and extreme sizes
    checkDecomposition(gram(3, 50, 1.0));
    checkDecomposition(gram(30, 20, 1.0e150));
    checkDecomposition(gram(30, 20, 1.0e-140));
    assertNull(SymmetricEigenvalues.of(new double[][] {{Double.NaN}}, ENGINE));
  }

  @Test
  public void testLeastNorm() {
    final double[] x =
        SymmetricEigenvalues.of(new double[][] {{1.0, 1.0}, {1.0, 1.0}}, ENGINE)
            .solve(new double[] {2.0, 2.0});
    assertArrayEquals(new double[] {1.0, 1.0}, x, 1.0e-14);
  }

  @Test
  public void testLinearLeastSquares() {
    // 1 + 2*x - x^2 at 0, 1, .., 4
    assertArrayEquals(new double[] {1.0, 2.0, -1.0},
        LinearLeastSquares.solve(
            new double[][] {{1, 1, 1, 1, 1}, {0, 1, 2, 3, 4}, {0, 1, 4, 9, 16}},
            new double[] {1, 2, 1, -2, -7}, 1.0e-12, ENGINE),
        1.0e-13);
    assertNull(LinearLeastSquares.solve(new double[][] {{1, 2, 3}, {2, 4, 6}},
        new double[] {1, 2, 4}, 1.0e-12, ENGINE));
  }
}
