package org.matheclipse.core.expression.data;

import java.io.Serializable;
import java.util.Arrays;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.hipparchus.stat.projection.PCA;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.numerics.linalg.SymmetricEigenvalues;

/**
 * An affine function <code>((x - center) / scale).matrix</code> which reduces the dimension of
 * vectors. The columns of the matrix are orthonormal, or zero after the dimension of the examples.
 */
public final class DimensionReducerModel implements Serializable {

  private static final long serialVersionUID = 1530418246716603512L;

  /** The projection on the first right singular vectors of the data. */
  public static final String LATENT_SEMANTIC_ANALYSIS = "LatentSemanticAnalysis";

  /** The principal components of the standardized data as the automatic linear method. */
  public static final String LINEAR = "Linear";

  /** The principal components of the data, whose scale is kept. */
  public static final String MULTIDIMENSIONAL_SCALING = "MultidimensionalScaling";

  /** The principal components of the standardized data. */
  public static final String PRINCIPAL_COMPONENTS = "PrincipalComponentsAnalysis";

  /** The part of the variance which the automatic dimension keeps. */
  private static final double KEPT_VARIANCE = 0.95;

  /** The decompositions which can't be interrupted are used up to this number of operations. */
  private static final double MAX_OPERATIONS = 5.0e7;

  final String method;
  final double[] center;
  /** The numbers by which the differences to the center are divided. */
  final double[] scale;
  final double[][] matrix;
  /** Whether the examples are numbers in place of vectors. */
  final boolean scalar;

  public DimensionReducerModel(String method, double[] center, double[] scale, double[][] matrix,
      boolean scalar) {
    this.method = method;
    this.center = center;
    this.scale = scale;
    this.matrix = matrix;
    this.scalar = scalar;
  }

  /**
   * @param examples vectors of the same dimension
   * @param dimension the dimension of the reduced vectors, or <code>0</code> for the least one which
   *        keeps most of the variance; the components after the dimension of the examples are zero
   * @param scalar whether the examples are numbers in place of vectors
   */
  public static DimensionReducerModel train(String method, double[][] examples, int dimension,
      boolean scalar, EvalEngine engine) {
    engine.checkTimeLimit();
    final int d = examples[0].length;
    final double[] center = new double[d];
    final double[] scale = new double[d];
    Arrays.fill(scale, 1.0);
    double[][] x = examples;
    if (!method.equals(LATENT_SEMANTIC_ANALYSIS)) {
      x = centered(examples, center, scale, !method.equals(MULTIDIMENSIONAL_SCALING));
    }
    final double[] weights;
    final double[][] vectors;
    SymmetricEigenvalues eigen = null;
    PCA pca = null;
    if (method.equals(LATENT_SEMANTIC_ANALYSIS)) {
      if ((double) Math.max(x.length, d) * d * d > MAX_OPERATIONS) {
        eigen = eigenvalues(x, engine);
      }
    } else if (x.length > 1) {
      if ((double) d * d * d <= MAX_OPERATIONS) {
        pca = principalComponents(x);
      }
      if (pca == null) {
        eigen = eigenvalues(x, engine);
      }
    }
    if (eigen != null) {
      weights = eigen.values;
      vectors = eigen.vectors;
      for (int i = 0; i < d; i++) {
        // the sign isn't determined
        if (Arrays.stream(vectors[i]).sum() < 0.0) {
          for (int j = 0; j < d; j++) {
            vectors[i][j] = -vectors[i][j];
          }
        }
      }
    } else if (method.equals(LATENT_SEMANTIC_ANALYSIS)) {
      // rows of zeros, so that there are as many singular vectors as features
      final double[][] rows = new double[Math.max(x.length, d)][d];
      System.arraycopy(x, 0, rows, 0, x.length);
      final SingularValueDecomposition svd =
          new SingularValueDecomposition(new Array2DRowRealMatrix(rows));
      vectors = svd.getVT().getData();
      weights = svd.getSingularValues();
      for (int i = 0; i < weights.length; i++) {
        weights[i] *= weights[i];
        if (Arrays.stream(vectors[i]).sum() < 0.0) {
          for (int j = 0; j < d; j++) {
            vectors[i][j] = -vectors[i][j];
          }
        }
      }
    } else if (x.length == 1) {
      vectors = new double[d][d];
      for (int j = 0; j < d; j++) {
        vectors[j][j] = 1.0;
      }
      weights = new double[d];
    } else {
      // the principal axes are the columns
      vectors = new Array2DRowRealMatrix(pca.getComponents(), false).transpose().getData();
      weights = pca.getVariance();
    }
    int k = dimension;
    if (k == 0) {
      final double total = Arrays.stream(weights).sum();
      double sum = weights[0];
      k = 1;
      while (k < d && sum < KEPT_VARIANCE * total) {
        sum += weights[k++];
      }
    }
    final double[][] matrix = new double[d][k];
    for (int i = 0; i < d; i++) {
      for (int j = 0; j < Math.min(k, d); j++) {
        matrix[i][j] = vectors[j][i];
      }
    }
    return new DimensionReducerModel(method, center, scale, matrix, scalar);
  }

  /**
   * The differences of the examples to their mean, which is written to <code>center</code>.
   *
   * @param standardize whether to divide them by the standard deviations with the divisor
   *        <code>examples.length</code>, which are written to <code>scale</code>; the scale of a
   *        constant component stays
   */
  private static double[][] centered(double[][] examples, double[] center, double[] scale,
      boolean standardize) {
    final int n = examples.length;
    final double[][] result = new double[n][center.length];
    for (int j = 0; j < center.length; j++) {
      double min = examples[0][j];
      double max = min;
      double mean = 0.0;
      for (double[] row : examples) {
        min = Math.min(min, row[j]);
        max = Math.max(max, row[j]);
        mean += row[j] / n;
      }
      // the rounding error of the mean of equal numbers isn't a deviation
      center[j] = min == max ? min : mean;
      double largest = 0.0;
      for (int i = 0; i < n; i++) {
        result[i][j] = examples[i][j] - center[j];
        largest = Math.max(largest, Math.abs(result[i][j]));
      }
      if (standardize && largest > 0.0) {
        double sum = 0.0;
        for (double[] row : result) {
          final double ratio = row[j] / largest;
          sum += ratio * ratio;
        }
        scale[j] = largest * Math.sqrt(sum / n);
        for (double[] row : result) {
          row[j] /= scale[j];
        }
      }
    }
    return result;
  }

  /** @return <code>null</code> if the decomposition of the covariance doesn't converge */
  private static PCA principalComponents(double[][] x) {
    try {
      final PCA pca = new PCA(x[0].length);
      pca.fit(x);
      return pca;
    } catch (MathIllegalStateException ex) {
      return null;
    }
  }

  /** The decomposition of <code>Transpose(x).x</code>. */
  private static SymmetricEigenvalues eigenvalues(double[][] x, EvalEngine engine) {
    final int d = x[0].length;
    final double[][] products = new double[d][d];
    for (double[] row : x) {
      engine.checkTimeLimit();
      for (int i = 0; i < d; i++) {
        final double factor = row[i];
        final double[] line = products[i];
        for (int j = 0; j < d; j++) {
          line[j] += factor * row[j];
        }
      }
    }
    final SymmetricEigenvalues eigen = SymmetricEigenvalues.of(products, engine);
    if (eigen == null) {
      throw new ArithmeticException("The principal components can't be computed");
    }
    return eigen;
  }

  public int inputDimension() {
    return center.length;
  }

  public int outputDimension() {
    return matrix[0].length;
  }

  /** Whether the examples are numbers in place of vectors. */
  public boolean isScalar() {
    return scalar;
  }

  public double[] reduce(double[] x) {
    final double[] result = new double[outputDimension()];
    for (int i = 0; i < x.length; i++) {
      for (int j = 0; j < result.length; j++) {
        result[j] += (x[i] - center[i]) / scale[i] * matrix[i][j];
      }
    }
    return result;
  }

  /** The vector next to <code>x</code> with the same reduced vector. */
  public double[] reconstruct(double[] x) {
    final double[] reduced = reduce(x);
    final double[] result = center.clone();
    for (int i = 0; i < result.length; i++) {
      double sum = 0.0;
      for (int j = 0; j < reduced.length; j++) {
        sum += matrix[i][j] * reduced[j];
      }
      result[i] += scale[i] * sum;
    }
    return result;
  }

  @Override
  public int hashCode() {
    return 31 * Arrays.hashCode(center) + Arrays.deepHashCode(matrix);
  }

  @Override
  public boolean equals(Object obj) {
    if (!(obj instanceof DimensionReducerModel)) {
      return false;
    }
    final DimensionReducerModel other = (DimensionReducerModel) obj;
    return method.equals(other.method) && scalar == other.scalar
        && Arrays.equals(center, other.center) && Arrays.equals(scale, other.scale)
        && Arrays.deepEquals(matrix, other.matrix);
  }
}
