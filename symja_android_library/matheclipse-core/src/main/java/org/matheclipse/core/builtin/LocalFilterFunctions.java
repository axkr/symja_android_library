package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.external.fastutil.ints.IntList;

/**
 * Numeric filters of vectors and matrices: <code>BilateralFilter</code>,
 * <code>MeanShiftFilter</code>, <code>LaplacianGaussianFilter</code> and
 * <code>GradientOrientationFilter</code>. The image module uses the same methods for the channels
 * of an image.
 */
public class LocalFilterFunctions {

  private static class Initializer {

    private static void init() {
      S.BilateralFilter.setEvaluator(new BilateralFilter());
      S.GradientOrientationFilter.setEvaluator(new GradientOrientationFilter());
      S.LaplacianGaussianFilter.setEvaluator(new LaplacianGaussianFilter());
      S.MeanShiftFilter.setEvaluator(new MeanShiftFilter());
    }
  }

  /** A filter of a vector, given as one row, or of a matrix of real numbers. */
  private abstract static class NumericFilter extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      final IAST list = (IAST) ast.arg1();
      final IntList dims = LinearAlgebraUtil.dimensions(list);
      final int rank = dims.size();
      if (rank < 1 || rank > 2 || dims.getInt(0) == 0 || dims.getInt(rank - 1) == 0) {
        return F.NIL;
      }
      final double[][] data =
          rank == 1 ? new double[][] {list.toDoubleVector()} : list.toDoubleMatrix();
      if (data == null || data[0] == null) {
        return F.NIL;
      }
      final double[][] result = filter(data, rank == 1, ast, engine);
      if (result == null) {
        return F.NIL;
      }
      if (rank == 1) {
        return F.mapRange(0, result[0].length, j -> F.num(result[0][j]));
      }
      return F.matrix((i, j) -> F.num(result[i][j]), result.length, result[0].length);
    }

    /**
     * @param vector <code>data</code> is the only row of a vector
     * @return <code>null</code> if the arguments behind the data aren't valid
     */
    abstract double[][] filter(double[][] data, boolean vector, IAST ast, EvalEngine engine);

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * The range <code>r</code> or <code>{rows, columns}</code> of a block as
   * <code>{rows, columns}</code>.
   *
   * @return <code>null</code> if <code>spec</code> isn't valid
   */
  public static int[] blockRadii(IExpr spec) {
    int rows = (spec.isList2() ? spec.first() : spec).toIntDefault();
    int columns = (spec.isList2() ? spec.second() : spec).toIntDefault();
    return rows < 0 || columns < 0 ? null : new int[] {rows, columns};
  }

  /** A positive real number, or infinity; otherwise <code>NaN</code>. */
  private static double positive(IExpr expr) {
    double value = expr.isInfinity() ? Double.POSITIVE_INFINITY : expr.evalfNaN();
    return value > 0.0 ? value : Double.NaN;
  }

  /**
   * <code>BilateralFilter(data, sigma, mu)</code> - the mean of the elements around each one,
   * weighted with <code>Exp(-d^2/(2*sigma^2))*Exp(-v^2/(2*mu^2))</code>, where <code>d</code> is
   * the distance of the positions and <code>v</code> the difference of the values. It smooths the
   * data but not over an edge which is high against <code>mu</code>.
   */
  private static class BilateralFilter extends NumericFilter {

    @Override
    double[][] filter(double[][] data, boolean vector, IAST ast, EvalEngine engine) {
      double[][][] result = bilateral(new double[][][] {data}, 1, ast, engine);
      return result == null ? null : result[0];
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }

  /**
   * The <code>BilateralFilter</code> of the channels <code>[channel][row][column]</code> with the
   * second and third argument of <code>ast</code>. All channels of a position get the same weights,
   * from the Euclidean distance of the first <code>valueChannels</code> channels. Positions with a
   * spatial weight below <code>10^-8</code> are left out, and so is everything beyond the border.
   *
   * @return <code>null</code> if the arguments aren't valid
   */
  public static double[][][] bilateral(double[][][] channels, int valueChannels, IAST ast,
      EvalEngine engine) {
    final double sigma = positive(ast.arg2());
    final double mu = positive(ast.arg3());
    if (Double.isNaN(sigma) || Double.isNaN(mu)) {
      return null;
    }
    final int height = channels[0].length;
    final int width = channels[0][0].length;
    final double reach = sigma * Math.sqrt(16.0 * Math.log(10.0));
    final int radius = (int) Math.min(Math.max(height, width), Math.ceil(reach));
    final double[] spatial = new double[radius + 1];
    for (int k = 0; k <= radius; k++) {
      spatial[k] = Math.exp(-0.5 * (k / sigma) * (k / sigma));
    }
    return weightedMean(channels, valueChannels, radius, radius, (dy, dx, squared) -> spatial[dy]
        * spatial[dx] * Math.exp(-0.5 * squared / mu / mu), engine);
  }

  /**
   * <code>MeanShiftFilter(data, r, d)</code> - the mean of the elements up to <code>r</code> places
   * away whose value differs by at most <code>d</code> from the element.
   */
  private static class MeanShiftFilter extends NumericFilter {

    @Override
    double[][] filter(double[][] data, boolean vector, IAST ast, EvalEngine engine) {
      double[][][] result = meanShift(new double[][][] {data}, 1, ast, engine);
      return result == null ? null : result[0];
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }

  /**
   * The <code>MeanShiftFilter</code> of the channels <code>[channel][row][column]</code> with the
   * second and third argument of <code>ast</code>. The difference of two positions is the Euclidean
   * distance of their first <code>valueChannels</code> channels.
   *
   * @return <code>null</code> if the arguments aren't valid
   */
  public static double[][][] meanShift(double[][][] channels, int valueChannels, IAST ast,
      EvalEngine engine) {
    final int[] radii = blockRadii(ast.arg2());
    final double distance = ast.arg3().isZero() ? 0.0 : positive(ast.arg3());
    if (radii == null || Double.isNaN(distance)) {
      return null;
    }
    // 0.3-0.2 is a little more than 0.1
    final double limit = distance * distance * (1.0 + 1.0e-12);
    return weightedMean(channels, valueChannels, radii[0], radii[1],
        (dy, dx, squared) -> squared <= limit ? 1.0 : 0.0, engine);
  }

  @FunctionalInterface
  private interface Weight {
    /**
     * @param dy the distance of the rows
     * @param dx the distance of the columns
     * @param squared the squared distance of the values
     */
    double of(int dy, int dx, double squared);
  }

  /** The weighted mean over the part of the block around each position which is inside. */
  private static double[][][] weightedMean(double[][][] channels, int valueChannels, int rowRadius,
      int columnRadius, Weight weight, EvalEngine engine) {
    final int height = channels[0].length;
    final int width = channels[0][0].length;
    final double[][][] result = new double[channels.length][height][width];
    final double[] sums = new double[channels.length];
    for (int y = 0; y < height; y++) {
      final int firstRow = Math.max(0, y - rowRadius);
      final int lastRow = (int) Math.min(height - 1L, (long) y + rowRadius);
      for (int x = 0; x < width; x++) {
        engine.checkTimeLimit();
        final int firstColumn = Math.max(0, x - columnRadius);
        final int lastColumn = (int) Math.min(width - 1L, (long) x + columnRadius);
        java.util.Arrays.fill(sums, 0.0);
        double total = 0.0;
        for (int row = firstRow; row <= lastRow; row++) {
          for (int column = firstColumn; column <= lastColumn; column++) {
            double squared = 0.0;
            for (int c = 0; c < valueChannels; c++) {
              double difference = channels[c][row][column] - channels[c][y][x];
              squared += difference * difference;
            }
            double w = weight.of(Math.abs(row - y), Math.abs(column - x), squared);
            total += w;
            for (int c = 0; c < sums.length; c++) {
              sums[c] += w * channels[c][row][column];
            }
          }
        }
        for (int c = 0; c < sums.length; c++) {
          result[c][y][x] = sums[c] / total;
        }
      }
    }
    return result;
  }

  /**
   * <code>LaplacianGaussianFilter(data, r)</code> and
   * <code>LaplacianGaussianFilter(data, {r, sigma})</code> - the Laplacian of the data smoothed
   * with a Gaussian of the standard deviation <code>sigma</code>, <code>r/2</code> by default.
   */
  private static class LaplacianGaussianFilter extends NumericFilter {

    @Override
    double[][] filter(double[][] data, boolean vector, IAST ast, EvalEngine engine) {
      double[] spec = derivativeRange(ast, engine);
      return spec == null ? null
          : laplacianGaussian(data, (int) spec[0], spec[1], vector, engine);
    }
  }

  /**
   * The range <code>r</code> or <code>{r, sigma}</code> in the second argument of a derivative
   * filter as <code>{r, sigma}</code>, where <code>r &gt;= 1</code> and <code>sigma &gt; 0</code>.
   * Prints a message if it isn't valid.
   *
   * @return <code>null</code> if the range isn't valid
   */
  public static double[] derivativeRange(IAST ast, EvalEngine engine) {
    double[] spec = FilterFunctions.radiusAndSigma(ast.arg2());
    if (spec == null || spec[0] < 1.0 || !(spec[1] > 0.0)) {
      // `1` is not a valid neighborhood range specification.
      Errors.printMessage(ast.topHead(), "bdrad", F.list(ast.arg2()), engine);
      return null;
    }
    return spec;
  }

  /**
   * The <code>LaplacianGaussianFilter</code> of <code>data</code>: the correlation with the sum of
   * the two matrices of the second derivatives of the discrete Gaussian, which are
   * <code>GaussianMatrix({r, sigma}, {2, 0})</code> and
   * <code>GaussianMatrix({r, sigma}, {0, 2})</code>. The values beyond the border are those of the
   * border ("Fixed" padding).
   *
   * @param vector <code>data</code> is the only row of a vector
   */
  public static double[][] laplacianGaussian(double[][] data, int radius, double sigma,
      boolean vector, EvalEngine engine) {
    final double[][] kernel = laplacianGaussianKernel(radius, sigma, vector, engine);
    final int rowRadius = kernel.length / 2;
    final int height = data.length;
    final int width = data[0].length;
    final double[][] result = new double[height][width];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        engine.checkTimeLimit();
        double sum = 0.0;
        for (int i = -rowRadius; i <= rowRadius; i++) {
          final double[] weights = kernel[i + rowRadius];
          final double[] row = data[Math.min(height - 1, Math.max(0, y + i))];
          for (int j = -radius; j <= radius; j++) {
            sum += weights[j + radius] * row[Math.min(width - 1, Math.max(0, x + j))];
          }
        }
        result[y][x] = sum;
      }
    }
    return result;
  }

  /**
   * One row for a vector, or a square matrix. The elements sum to zero, and each of the second
   * derivatives is exact for the square of its own coordinate.
   */
  private static double[][] laplacianGaussianKernel(int radius, double sigma, boolean vector,
      EvalEngine engine) {
    final int size = 2 * radius + 1;
    // two central differences of the discrete Gaussian, up to a factor
    final double[] wide = FilterFunctions.gaussianKernel(radius + 2, sigma, engine);
    final double[] second = new double[size];
    for (int k = 0; k < size; k++) {
      second[k] = wide[k + 4] - 2.0 * wide[k + 2] + wide[k];
    }
    final double[] smooth =
        vector ? new double[] {1.0} : FilterFunctions.gaussianKernel(radius, sigma, engine);
    final double[][] derivative = new double[smooth.length][size];
    double sum = 0.0;
    for (int i = 0; i < smooth.length; i++) {
      for (int j = 0; j < size; j++) {
        derivative[i][j] = smooth[i] * second[j];
        sum += derivative[i][j];
      }
    }
    final double mean = sum / (smooth.length * size);
    double moment = 0.0;
    for (double[] row : derivative) {
      for (int j = 0; j < size; j++) {
        row[j] -= mean;
        moment += row[j] * (j - radius) * (j - radius);
      }
    }
    final double scale = 2.0 / moment;
    final double[][] kernel = new double[smooth.length][size];
    for (int i = 0; i < smooth.length; i++) {
      for (int j = 0; j < size; j++) {
        kernel[i][j] = scale * (derivative[i][j] + (vector ? 0.0 : derivative[j][i]));
      }
    }
    return kernel;
  }

  /**
   * <code>GradientOrientationFilter(matrix, r)</code> and
   * <code>GradientOrientationFilter(matrix, {r, sigma})</code> - the angle between the direction of
   * the rows and the line along the gradient, <code>-Pi/2 &lt; angle &lt;= Pi/2</code>, counted
   * counterclockwise with the first row at the top. The gradient is the one of the data smoothed
   * with a Gaussian of the standard deviation <code>sigma</code>, <code>r/2</code> by default.
   */
  private static class GradientOrientationFilter extends NumericFilter {

    @Override
    double[][] filter(double[][] data, boolean vector, IAST ast, EvalEngine engine) {
      if (vector) {
        return null;
      }
      double[] spec = derivativeRange(ast, engine);
      return spec == null ? null
          : gradientOrientation(new double[][][] {data}, (int) spec[0], spec[1], engine);
    }
  }

  /**
   * The <code>GradientOrientationFilter</code> of the sum of the channels
   * <code>[channel][row][column]</code>. A position without a gradient has the angle
   * <code>0</code>.
   */
  public static double[][] gradientOrientation(double[][][] channels, int radius, double sigma,
      EvalEngine engine) {
    final int height = channels[0].length;
    final int width = channels[0][0].length;
    final double[][] total = new double[height][width];
    double largest = 0.0;
    for (double[][] channel : channels) {
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          total[y][x] += channel[y][x];
          largest = Math.max(largest, Math.abs(total[y][x]));
        }
      }
    }
    final double[][][] gradient = gaussianGradient(total, radius, sigma, engine);
    // what is left of a constant region after rounding is no gradient
    final double noise = 1.0e-12 * largest;
    final double[][] angle = new double[height][width];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        final double right = Math.abs(gradient[0][y][x]) <= noise ? 0.0 : gradient[0][y][x];
        final double up = Math.abs(gradient[1][y][x]) <= noise ? 0.0 : -gradient[1][y][x];
        if (right != 0.0) {
          angle[y][x] = Math.atan(up / right);
        } else if (up != 0.0) {
          angle[y][x] = Math.PI / 2.0;
        }
      }
    }
    return angle;
  }

  /**
   * The derivatives <code>{along a row, down a column}</code> of the data: the discrete derivative
   * of the Gaussian kernel along the one direction and that kernel along the other. For
   * <code>radius == 1</code> the derivative is the central difference
   * <code>(f(x+1)-f(x-1))/2</code>, and a ramp of slope 1 has the derivative 1. The values beyond
   * the border are those of the border ("Fixed" padding).
   */
  public static double[][][] gaussianGradient(double[][] data, int radius, double sigma,
      EvalEngine engine) {
    // the discrete Gaussian of radius r+1, whose central difference is the derivative kernel
    final double[] wide = FilterFunctions.gaussianKernel(radius + 1, sigma, engine);
    final double[] derivative = new double[2 * radius + 1];
    double scale = 0.0;
    for (int k = 1; k <= radius; k++) {
      double weight = (wide[radius + 1 + k - 1] - wide[radius + 1 + k + 1]) / 2.0;
      derivative[radius + k] = weight;
      derivative[radius - k] = -weight;
      scale += 2.0 * k * weight;
    }
    for (int i = 0; i < derivative.length; i++) {
      derivative[i] /= scale;
    }
    final double[] smooth = FilterFunctions.gaussianKernel(radius, sigma, engine);
    return new double[][][] {correlate(correlate(data, derivative, false), smooth, true),
        correlate(correlate(data, derivative, true), smooth, false)};
  }

  /** Correlate the rows, or the columns, with the kernel; "Fixed" padding. */
  private static double[][] correlate(double[][] data, double[] kernel, boolean columns) {
    final int height = data.length;
    final int width = data[0].length;
    final int radius = kernel.length / 2;
    double[][] result = new double[height][width];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        double sum = 0.0;
        for (int k = -radius; k <= radius; k++) {
          sum += kernel[k + radius] * (columns //
              ? data[Math.min(height - 1, Math.max(0, y + k))][x]
              : data[y][Math.min(width - 1, Math.max(0, x + k))]);
        }
        result[y][x] = sum;
      }
    }
    return result;
  }

  public static void initialize() {
    Initializer.init();
  }

  private LocalFilterFunctions() {}
}
