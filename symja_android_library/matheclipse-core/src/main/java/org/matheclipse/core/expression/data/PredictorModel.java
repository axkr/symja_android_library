package org.matheclipse.core.expression.data;

import java.io.Serializable;
import java.util.Arrays;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.numerics.linalg.LinearLeastSquares;

/**
 * A model which predicts a number from a vector of numbers: a linear function by least squares
 * (<code>"LinearRegression"</code>), or the mean of the values of the nearest training examples
 * (<code>"NearestNeighbors"</code>).
 */
public final class PredictorModel implements Serializable {

  private static final long serialVersionUID = 5236782263128190337L;

  public static final String LINEAR_REGRESSION = "LinearRegression";

  public static final String NEAREST_NEIGHBORS = "NearestNeighbors";

  /** The number of neighbors if it isn't given. */
  private static final int DEFAULT_NEIGHBORS = 3;

  private final String method;
  private final double[][] x;
  private final double[] y;
  /** whether an example is a number and not a vector */
  private final boolean scalar;
  /** the constant term and the factors of the features */
  private final double[] coefficients;
  private final int neighbors;
  /**
   * the standard deviation of the errors, <code>NaN</code> if there are too few examples, or a
   * negative number before it is computed
   */
  private double deviation;

  private PredictorModel(String method, double[][] x, double[] y, boolean scalar,
      double[] coefficients, int neighbors, double deviation) {
    this.method = method;
    this.x = x;
    this.y = y;
    this.scalar = scalar;
    this.coefficients = coefficients;
    this.neighbors = neighbors;
    this.deviation = deviation;
  }

  /**
   * @param method <code>null</code> for the linear regression, or the nearest neighbors where the
   *        examples don't determine it
   * @param neighbors the number of neighbors, <code>0</code> for the automatic one
   * @return <code>null</code> if the examples don't determine the linear function
   */
  public static PredictorModel train(String method, double[][] x, double[] y, boolean scalar,
      int neighbors, EvalEngine engine) {
    if (method == null || method.equals(LINEAR_REGRESSION)) {
      final double[] coefficients = linear(x, y, engine);
      if (coefficients != null) {
        return new PredictorModel(LINEAR_REGRESSION, x, y, scalar, coefficients, 0,
            deviation(x, y, coefficients));
      }
      if (method != null) {
        return null;
      }
    }
    final int k = Math.min(x.length, neighbors > 0 ? neighbors : DEFAULT_NEIGHBORS);
    return new PredictorModel(NEAREST_NEIGHBORS, x, y, scalar, null, k, -1.0);
  }

  /** The root of the mean squared error of each example from the others. */
  private double nearestDeviation() {
    if (x.length < 2) {
      return Double.NaN;
    }
    final EvalEngine engine = EvalEngine.get();
    double squares = 0.0;
    for (int i = 0; i < x.length; i++) {
      engine.checkTimeLimit();
      final double error = y[i] - nearest(x, y, x[i], Math.min(neighbors, x.length - 1), i);
      squares += error * error;
    }
    return Math.sqrt(squares / x.length);
  }

  /** The constant term and the factors, or <code>null</code> if they aren't determined. */
  private static double[] linear(double[][] x, double[] y, EvalEngine engine) {
    final int n = x.length;
    final int d = x[0].length;
    if (n < d + 1) {
      return null;
    }
    engine.checkTimeLimit();
    // centered and scaled columns
    final double[] mean = new double[d];
    final double[] scale = new double[d];
    double meanY = 0.0;
    for (int i = 0; i < n; i++) {
      meanY += y[i] / n;
      for (int j = 0; j < d; j++) {
        mean[j] += x[i][j] / n;
      }
    }
    final double[][] columns = new double[d][n];
    final double[] b = new double[n];
    for (int j = 0; j < d; j++) {
      final double[] column = columns[j];
      for (int i = 0; i < n; i++) {
        column[i] = x[i][j] - mean[j];
        scale[j] = Math.max(scale[j], Math.abs(column[i]));
      }
      if (scale[j] <= 1.0e-13 * Math.abs(mean[j])) {
        return null;
      }
      for (int i = 0; i < n; i++) {
        column[i] /= scale[j];
      }
    }
    for (int i = 0; i < n; i++) {
      b[i] = y[i] - meanY;
    }
    final double[] solution = LinearLeastSquares.solve(columns, b, 1.0e-12, engine);
    if (solution == null) {
      return null;
    }
    final double[] result = new double[d + 1];
    result[0] = meanY;
    for (int j = 0; j < d; j++) {
      result[j + 1] = solution[j] / scale[j];
      result[0] -= result[j + 1] * mean[j];
    }
    return result;
  }

  private static double deviation(double[][] x, double[] y, double[] coefficients) {
    final int freedom = x.length - coefficients.length;
    if (freedom <= 0) {
      return Double.NaN;
    }
    double squares = 0.0;
    for (int i = 0; i < x.length; i++) {
      final double error = y[i] - linear(coefficients, x[i]);
      squares += error * error;
    }
    return Math.sqrt(squares / freedom);
  }

  private static double linear(double[] coefficients, double[] example) {
    double sum = coefficients[0];
    for (int j = 0; j < example.length; j++) {
      sum += coefficients[j + 1] * example[j];
    }
    return sum;
  }

  /** The mean of the <code>k</code> nearest examples, of equal distances the first ones. */
  private static double nearest(double[][] x, double[] y, double[] example, int k, int without) {
    final int[] index = new int[k];
    final double[] distance = new double[k];
    int count = 0;
    for (int i = 0; i < x.length; i++) {
      if (i == without) {
        continue;
      }
      double sum = 0.0;
      for (int j = 0; j < example.length; j++) {
        final double difference = x[i][j] - example[j];
        sum += difference * difference;
      }
      if (count == k && sum >= distance[k - 1]) {
        continue;
      }
      int position = count < k ? count++ : k - 1;
      while (position > 0 && distance[position - 1] > sum) {
        distance[position] = distance[position - 1];
        index[position] = index[position - 1];
        position--;
      }
      distance[position] = sum;
      index[position] = i;
    }
    double sum = 0.0;
    for (int i = 0; i < k; i++) {
      sum += y[index[i]];
    }
    return sum / k;
  }

  public double predict(double[] example) {
    return coefficients != null ? linear(coefficients, example)
        : nearest(x, y, example, neighbors, -1);
  }

  public String method() {
    return method;
  }

  public int neighbors() {
    return neighbors;
  }

  /**
   * The standard deviation of the errors, <code>NaN</code> if there are too few examples. It isn't
   * less than the rounding error of the values, so that an exact fit has a distribution, too.
   */
  public double deviation() {
    if (deviation < 0.0) {
      deviation = nearestDeviation();
    }
    double largest = 1.0;
    for (double value : y) {
      largest = Math.max(largest, Math.abs(value));
    }
    // NaN stays NaN
    return Math.max(deviation, 0x1.0p-52 * largest);
  }

  public int exampleNumber() {
    return x.length;
  }

  public int featureNumber() {
    return x[0].length;
  }

  public boolean isScalar() {
    return scalar;
  }

  double[] example(int i) {
    return x[i];
  }

  double value(int i) {
    return y[i];
  }

  @Override
  public int hashCode() {
    return 31 * Arrays.deepHashCode(x) + Arrays.hashCode(y);
  }

  @Override
  public boolean equals(Object obj) {
    if (!(obj instanceof PredictorModel)) {
      return false;
    }
    final PredictorModel other = (PredictorModel) obj;
    return method.equals(other.method) && neighbors == other.neighbors && scalar == other.scalar
        && Arrays.equals(y, other.y) && Arrays.deepEquals(x, other.x);
  }
}
