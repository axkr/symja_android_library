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
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.external.fastutil.ints.IntList;

public class FilterFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.EntropyFilter.setEvaluator(new EntropyFilter());
      S.GaussianFilter.setEvaluator(new GaussianFilter());
      S.GaborMatrix.setEvaluator(new GaborMatrix());
      S.GaussianMatrix.setEvaluator(new GaussianMatrix());
      S.GeometricMeanFilter.setEvaluator(new GeometricMeanFilter());
      S.LaplacianFilter.setEvaluator(new LaplacianFilter());
      S.MaxFilter.setEvaluator(new MaxFilter());
      S.MeanFilter.setEvaluator(new MeanFilter());
      S.MedianFilter.setEvaluator(new MedianFilter());
      S.MinFilter.setEvaluator(new MinFilter());
      S.RangeFilter.setEvaluator(new RangeFilter());
      S.StandardDeviationFilter.setEvaluator(new StandardDeviationFilter());
      S.TotalVariationFilter.setEvaluator(new TotalVariationFilter());
    }
  }

  /**
   * <code>GaborMatrix(r, k)</code> and <code>GaborMatrix({r, sigma}, k, phi)</code> - the Gabor
   * kernel of the radius <code>r</code> and the wave vector <code>k</code>: a Gaussian of the
   * standard deviation <code>sigma</code> (<code>r/2</code> by default), normalized to the sum
   * <code>1</code>, times <code>Cos(k.x - phi)</code> over the offsets <code>x</code> of
   * <code>{-n, ..., n}^d</code> from the centre, with <code>n == Floor(r + 1/2)</code> and
   * <code>d == Length(k)</code>, which is 1 or 2. The first component of <code>k</code> goes with
   * the first index.
   */
  private static class GaborMatrix extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr spec = ast.arg1();
      double r;
      double sigma;
      if (spec.isList2()) {
        r = spec.first().evalfNaN();
        sigma = spec.second().evalfNaN();
      } else {
        r = spec.evalfNaN();
        sigma = r / 2.0;
      }
      if (!(r >= 0.0 && sigma > 0.0 && r < 1000.0)) {
        return F.NIL;
      }
      IExpr k = ast.arg2();
      if (!k.isList() || k.argSize() < 1 || k.argSize() > 2) {
        return F.NIL;
      }
      final double[] wave = new double[k.argSize()];
      for (int i = 0; i < wave.length; i++) {
        wave[i] = k.getAt(i + 1).evalfNaN();
        if (Double.isNaN(wave[i])) {
          return F.NIL;
        }
      }
      final double phi = ast.argSize() == 3 ? ast.arg3().evalfNaN() : 0.0;
      if (Double.isNaN(phi)) {
        return F.NIL;
      }
      final int n = (int) Math.floor(r + 0.5);
      final int side = 2 * n + 1;
      double total = 0.0;
      for (int i = -n; i <= n; i++) {
        for (int j = wave.length == 1 ? 0 : -n; j <= (wave.length == 1 ? 0 : n); j++) {
          total += Math.exp(-(i * i + j * j) / (2.0 * sigma * sigma));
        }
      }
      final double sum = total;
      if (wave.length == 1) {
        return F.mapRange(0, side, i -> F.num(gabor(i - n, 0, sigma, wave, phi) / sum));
      }
      return F.matrix((i, j) -> F.num(gabor(i - n, j - n, sigma, wave, phi) / sum), side, side);
    }

    private static double gabor(int x, int y, double sigma, double[] wave, double phi) {
      double phase = x * wave[0] + (wave.length > 1 ? y * wave[1] : 0.0) - phi;
      return Math.exp(-(x * x + y * y) / (2.0 * sigma * sigma)) * Math.cos(phase);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>TotalVariationFilter(data)</code> and <code>TotalVariationFilter(data, lambda)</code> -
   * the total variation denoising of a vector or a matrix of reals: the <code>u</code> which minimizes
   * <code>Total((u - data)^2)/2 + lambda*TV(u)</code>, where <code>TV(u)</code> is the sum of the
   * lengths of the discrete gradients. The data is first divided by its largest absolute value, so
   * that the result scales with the data, and <code>lambda</code> is <code>0.5</code> by default;
   * <code>lambda == 0</code> gives the data back. The problem is solved with the dual projection
   * iteration of Chambolle, <code>MaxIterations</code> times (<code>100</code> by default).
   */
  private static class TotalVariationFilter extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      double[] parameters = totalVariationParameters(ast);
      if (parameters == null || !ast.arg1().isList()) {
        return F.NIL;
      }
      IExpr data = ast.arg1();
      boolean vector = !data.first().isList();
      double[][] matrix;
      if (vector) {
        double[] v = data.toDoubleVector();
        matrix = v == null ? null : new double[][] {v};
      } else {
        matrix = data.toDoubleMatrix();
      }
      if (matrix == null || matrix.length == 0 || matrix[0].length == 0) {
        return F.NIL;
      }
      final double[][] result =
          totalVariation(matrix, parameters[0], (int) parameters[1], engine);
      if (vector) {
        return F.mapRange(0, result[0].length, i -> F.num(result[0][i]));
      }
      return F.matrix((i, j) -> F.num(result[i][j]), result.length, result[0].length);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /**
   * The <code>{lambda, iterations}</code> of a <code>TotalVariationFilter</code> call: the second
   * argument and the options <code>Method -&gt; "Gaussian"</code> and <code>MaxIterations</code>.
   *
   * @return <code>null</code> if an argument isn't valid
   */
  public static double[] totalVariationParameters(IAST ast) {
    double lambda = 0.5;
    double iterations = 100;
    for (int i = 2; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST()) {
        if (arg.first() == S.MaxIterations) {
          iterations = arg.second().toIntDefault();
          if (iterations < 1 || iterations > 100_000) {
            return null;
          }
        } else if (arg.first() != S.Method || !arg.second().isString("Gaussian")) {
          return null;
        }
      } else if (i == 2) {
        lambda = arg.evalfNaN();
        if (!(lambda >= 0.0)) {
          return null;
        }
      } else {
        return null;
      }
    }
    return new double[] {lambda, iterations};
  }

  /**
   * The total variation denoising of the matrix <code>f</code> (see
   * <code>TotalVariationFilter</code>) by Chambolle's projection of the dual variable.
   */
  public static double[][] totalVariation(double[][] f, double lambda, int iterations,
      EvalEngine engine) {
    final int height = f.length;
    final int width = f[0].length;
    double scale = 0.0;
    for (double[] row : f) {
      for (double value : row) {
        scale = Math.max(scale, Math.abs(value));
      }
    }
    if (lambda == 0.0 || scale == 0.0 || !Double.isFinite(scale)) {
      double[][] copy = new double[height][];
      for (int y = 0; y < height; y++) {
        copy[y] = f[y].clone();
      }
      return copy;
    }
    // the dual field p = (px, py), the step 1/4 is stable in one and two dimensions
    final double tau = 0.25;
    double[][] px = new double[height][width];
    double[][] py = new double[height][width];
    double[][] term = new double[height][width];
    for (int k = 0; k < iterations; k++) {
      if ((k & 0xF) == 0) {
        engine.checkTimeLimit();
      }
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          term[y][x] = divergence(px, py, y, x) - f[y][x] / scale / lambda;
        }
      }
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          double gx = x + 1 < width ? term[y][x + 1] - term[y][x] : 0.0;
          double gy = y + 1 < height ? term[y + 1][x] - term[y][x] : 0.0;
          double norm = 1.0 + tau * Math.sqrt(gx * gx + gy * gy);
          px[y][x] = (px[y][x] + tau * gx) / norm;
          py[y][x] = (py[y][x] + tau * gy) / norm;
        }
      }
    }
    double[][] u = new double[height][width];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        u[y][x] = (f[y][x] / scale - lambda * divergence(px, py, y, x)) * scale;
      }
    }
    return u;
  }

  /** The discrete divergence, the negative adjoint of the forward difference gradient. */
  private static double divergence(double[][] px, double[][] py, int y, int x) {
    final int height = px.length;
    final int width = px[0].length;
    double dx = (x + 1 < width ? px[y][x] : 0.0) - (x > 0 ? px[y][x - 1] : 0.0);
    double dy = (y + 1 < height ? py[y][x] : 0.0) - (y > 0 ? py[y - 1][x] : 0.0);
    return dx + dy;
  }

  private static class MinFilter extends AbstractEvaluator {

    protected IExpr filterHead() {
      return S.Min;
    }

    protected boolean isValid(IExpr arg1) {
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.arg1().isList()) {
          IAST list = (IAST) ast.arg1();
          IntList dims = LinearAlgebraUtil.dimensions(list);
          if (dims.size() != 1 && dims.size() != 2) {
            // Function `1` not implemented
            return Errors.printMessage(ast.topHead(), "zznotimpl",
                F.List(F.stringx("\"with dimension other than 1 or 2\"")), engine);
          }
          if (isValid(list)) {
            // one radius for all levels or a list with one for each of them; the sign doesn't matter
            final IExpr radii = ast.arg2();
            if (radii.isList() && radii.argSize() != dims.size()) {
              // The arguments `1` and `2` have incorrect dimensions.
              return Errors.printMessage(ast.topHead(), "ndims", F.list(list, radii), engine);
            }
            final int radius = radius(radii.isList() ? radii.first() : radii);
            final int columnRadius =
                radii.isList() && dims.size() == 2 ? radius(radii.second()) : radius;
            if (radius >= 0 && columnRadius >= 0) {
              return dims.size() == 1 ? filterHead(list, radius, filterHead(), engine)
                  : filterMatrix(list, dims.getInt(0), dims.getInt(1), radius, columnRadius,
                      filterHead(), engine);
            }
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.MinFilter, rex, engine);
      }
      return F.NIL;
    }

    /** The absolute value of an integer, or a negative number if it isn't a machine integer. */
    private static int radius(IExpr expr) {
      return expr.isInteger() ? Math.abs(expr.toIntDefault()) : expr.toMachineInt();
    }

    private static IExpr filterHead(IAST list, final int radius, IExpr filterHead,
        EvalEngine engine) {
      final IASTMutable result = list.copy();
      final int size = list.size();
      list.forEach((x, i) -> {
        engine.checkTimeLimit();
        result.set(i, engine.evaluate(F.unaryAST1(filterHead,
            list.slice(Math.max(1, i - radius), Math.min(size, i + radius + 1)))));
      });
      return result;
    }

    /**
     * The filter of a matrix: <code>filterHead</code> applied to the
     * <code>(2*radius+1) x (2*columnRadius+1)</code> block around every element, which is smaller at
     * the border like the range of the list filter.
     */
    private static IExpr filterMatrix(IAST matrix, int rows, int columns, final int radius,
        final int columnRadius, IExpr filterHead, EvalEngine engine) {
      final IASTAppendable result = F.ListAlloc(rows);
      for (int i = 1; i <= rows; i++) {
        final IASTAppendable resultRow = F.ListAlloc(columns);
        for (int j = 1; j <= columns; j++) {
          engine.checkTimeLimit();
          final IASTAppendable block = F.ListAlloc();
          for (int k = Math.max(1, i - radius); k <= Math.min(rows, i + radius); k++) {
            final IAST row = (IAST) matrix.get(k);
            for (int l = Math.max(1, j - columnRadius); l <= Math.min(columns,
                j + columnRadius); l++) {
              block.append(row.get(l));
            }
          }
          resultRow.append(engine.evaluate(F.unaryAST1(filterHead, block)));
        }
        result.append(resultRow);
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * The variance <code>t</code> above which <code>Exp(-t)</code> and <code>BesselI(k, t)</code> are
   * not computed separately: they leave the range of the machine numbers.
   */
  private static final double LARGE_VARIANCE = 600.0;

  /**
   * Fill <code>kernel</code> with the weights <code>BesselI(k, t)</code>, <code>-radius &lt;= k
   * &lt;= radius</code>, scaled to the sum <code>1</code>. The values come from the recurrence
   * <code>I(k-1) == I(k+1) + (2*k/t)*I(k)</code> run downwards from far above <code>radius</code>
   * (Miller's method), where <code>BesselI(k, t)</code> is negligible against
   * <code>BesselI(0, t)</code>; downwards the recurrence is stable, and only the ratios are needed.
   */
  private static void besselRatios(double[] kernel, int radius, double t, EvalEngine engine) {
    if (isFlat(radius, t)) {
      final double[] variation = flatVariation(radius, t);
      double total = 0.0;
      for (int k = -radius; k <= radius; k++) {
        kernel[radius + k] = 1.0 + variation[Math.abs(k)];
        total += kernel[radius + k];
      }
      for (int i = 0; i < kernel.length; i++) {
        kernel[i] /= total;
      }
      return;
    }
    // BesselI(k, t)/BesselI(0, t) is about Exp(-k^2/(2*t)): 12 standard deviations are far enough
    final int top = radius + 20 + (int) Math.ceil(12.0 * Math.sqrt(t));
    double above = 0.0;
    double current = 1.0;
    for (int k = top; k >= 1; k--) {
      if ((k & 0x3FF) == 0) {
        engine.checkTimeLimit();
      }
      if (k <= radius) {
        kernel[radius + k] = current;
      }
      double below = above + (2.0 * k / t) * current;
      above = current;
      current = below;
      if (current > 1.0e250) {
        // keep the values in range; only their ratios count
        above *= 1.0e-250;
        current *= 1.0e-250;
        for (int j = Math.max(k, 1); j <= radius; j++) {
          kernel[radius + j] *= 1.0e-250;
        }
      }
    }
    kernel[radius] = current;
    double sum = current;
    for (int k = 1; k <= radius; k++) {
      kernel[radius - k] = kernel[radius + k];
      sum += 2.0 * kernel[radius + k];
    }
    for (int i = 0; i < kernel.length; i++) {
      kernel[i] /= sum;
    }
  }

  /** Whether the radius is small against the standard deviation: the weights hardly vary. */
  private static boolean isFlat(int radius, double t) {
    return t > LARGE_VARIANCE && 4.0 * radius * radius <= t;
  }

  /**
   * <code>BesselI(k, t)/BesselI(0, t) - 1</code> for <code>0 &lt;= k &lt;= radius</code>, without
   * the cancellation of the subtraction. The values come from the expansion for large
   * <code>t</code>, <code>Sum((-1)^m*Product(4*k^2-(2*j-1)^2,{j,1,m})/(m!*(8*t)^m))</code>.
   */
  private static double[] flatVariation(int radius, double t) {
    final double[] result = new double[radius + 1];
    for (int k = 1; k <= radius; k++) {
      final double mu = 4.0 * k * k;
      // the terms for 0, and what the terms for k differ from them
      double central = 1.0;
      double difference = 0.0;
      double sum = 0.0;
      double norm = 1.0;
      for (int m = 1; m <= 40; m++) {
        final double odd = (2.0 * m - 1.0) * (2.0 * m - 1.0);
        final double scale = 8.0 * m * t;
        difference = (difference * (odd - mu) - central * mu) / scale;
        central *= odd / scale;
        sum += difference;
        norm += central;
        if (Math.abs(difference) <= 1.0e-18 * Math.abs(sum)) {
          break;
        }
      }
      result[k] = sum / norm;
    }
    return result;
  }

  /**
   * The weights <code>w(-r), ..., w(r)</code> of the discrete Gaussian kernel of radius
   * <code>r</code> and standard deviation <code>sigma</code>:
   * <code>w(k) == Exp(-sigma^2)*BesselI(k, sigma^2)</code>, scaled to the sum <code>1</code>. This
   * is the kernel of T. Lindeberg's discrete scale space, which is used by default; the sampled
   * Gaussian <code>Exp(-k^2/(2*sigma^2))</code> is a different kernel.
   */
  public static double[] gaussianKernel(int radius, double sigma, EvalEngine engine) {
    double[] kernel = new double[2 * radius + 1];
    if (!(sigma > 0.0)) {
      kernel[radius] = 1.0;
      return kernel;
    }
    final double t = sigma * sigma;
    if (t > LARGE_VARIANCE) {
      // Exp(-t) underflows and BesselI(k, t) overflows: the ratios to BesselI(0, t)
      besselRatios(kernel, radius, t, engine);
      return kernel;
    }
    double sum = 0.0;
    for (int k = 0; k <= radius; k++) {
      double weight = engine.evalN(F.BesselI(F.ZZ(k), F.num(t))).evalf() * Math.exp(-t);
      kernel[radius + k] = weight;
      kernel[radius - k] = weight;
      sum += k == 0 ? weight : 2.0 * weight;
    }
    for (int i = 0; i < kernel.length; i++) {
      kernel[i] /= sum;
    }
    return kernel;
  }

  /**
   * Correlate every row and then every column of <code>data</code> with the symmetric
   * <code>kernel</code>. The values beyond the border are those of the border ("Fixed" padding).
   */
  public static double[][] separableFilter(double[][] data, double[] kernel) {
    final int rows = data.length;
    final int columns = rows == 0 ? 0 : data[0].length;
    final int radius = kernel.length / 2;
    double[][] horizontal = new double[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        double sum = 0.0;
        for (int k = -radius; k <= radius; k++) {
          sum += kernel[k + radius] * data[i][Math.min(columns - 1, Math.max(0, j + k))];
        }
        horizontal[i][j] = sum;
      }
    }
    double[][] result = new double[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        double sum = 0.0;
        for (int k = -radius; k <= radius; k++) {
          sum += kernel[k + radius] * horizontal[Math.min(rows - 1, Math.max(0, i + k))][j];
        }
        result[i][j] = sum;
      }
    }
    return result;
  }

  /**
   * The rows of the numeric vector (as a single row) or matrix <code>list</code>, or
   * <code>null</code> if <code>list</code> is not numeric.
   */
  private static double[][] numericRows(IAST list, boolean vector) {
    double[][] data = vector ? new double[][] {list.toDoubleVector()} : list.toDoubleMatrix();
    if (data == null || data[0] == null) {
      return null;
    }
    return data;
  }

  /**
   * <code>{radius, sigma}</code> of the specifications <code>r</code> (with
   * <code>sigma == r/2</code>) and <code>{r, sigma}</code>, or <code>null</code>.
   */
  static double[] radiusAndSigma(IExpr spec) {
    if (spec.isList2()) {
      int radius = kernelRadius(spec.first());
      double sigma = spec.second().evalfNaN();
      return radius < 0 || Double.isNaN(sigma) || sigma < 0.0 ? null : new double[] {radius, sigma};
    }
    int radius = kernelRadius(spec);
    return radius < 0 ? null : new double[] {radius, spec.evalfNaN() / 2.0};
  }

  /**
   * The radius of a kernel: a non-negative real number rounded half up, so that
   * <code>1/2</code> is the radius <code>1</code> and <code>0.4</code> the radius <code>0</code>.
   *
   * @return <code>-1</code> if <code>r</code> is no non-negative real number of machine size
   */
  private static int kernelRadius(IExpr r) {
    if (!r.isReal()) {
      return -1;
    }
    double value = r.evalfNaN();
    if (!(value >= 0.0) || value >= Integer.MAX_VALUE) {
      return -1;
    }
    return (int) Math.floor(value + 0.5);
  }

  /**
   * <pre>
   * <code>GaussianMatrix(r)
   * </code>
   * </pre>
   *
   * <p>
   * returns the <code>(2*r+1) x (2*r+1)</code> matrix of the discrete Gaussian kernel with the
   * standard deviation <code>r/2</code>; <code>GaussianMatrix({r, sigma})</code> states the
   * standard deviation. A fractional radius is rounded half up for the size of the matrix, while
   * the standard deviation stays half the given number.
   * </p>
   *
   * <p>
   * <code>GaussianMatrix({{r1, r2, ...}})</code> and <code>GaussianMatrix({{r1, r2, ...},
   * sigma})</code> return the array of the dimensions <code>2*r1+1, 2*r2+1, ...</code> which is
   * the product of the one dimensional kernels of the radii; <code>GaussianMatrix({{r}})</code> is
   * the vector of the one dimensional kernel. The standard deviation is a number for all
   * dimensions, a list of one for each, or <code>ri/2</code> by default.
   * </p>
   *
   * <p>
   * <code>GaussianMatrix(r, {n1, n2})</code> is the matrix of the discrete derivatives of the
   * orders <code>n1</code> along the rows and <code>n2</code> along the columns;
   * <code>GaussianMatrix(r, n)</code> means <code>{n, n}</code>.
   * </p>
   */
  private static class GaussianMatrix extends AbstractEvaluator {

    /**
     * The kernel array of <code>{{r1, r2, ...}}</code> or <code>{{r1, r2, ...}, sigma}</code>.
     *
     * @return {@link F#NIL} if the specification is not valid
     */
    private static @AllowNIL IExpr productKernel(IExpr spec, EvalEngine engine) {
      IAST radii = (IAST) spec.first();
      final int n = radii.argSize();
      if (n == 0) {
        return F.NIL;
      }
      IExpr sigmas = spec.isList2() ? spec.second() : F.NIL;
      if (sigmas.isList() && sigmas.argSize() != n) {
        return F.NIL;
      }
      final double[][] kernels = new double[n][];
      for (int i = 0; i < n; i++) {
        int radius = kernelRadius(radii.get(i + 1));
        if (radius < 0) {
          return F.NIL;
        }
        double sigma = sigmas.isNIL() ? radii.get(i + 1).evalfNaN() / 2.0
            : (sigmas.isList() ? sigmas.getAt(i + 1) : sigmas).evalfNaN();
        if (Double.isNaN(sigma) || sigma < 0.0) {
          return F.NIL;
        }
        kernels[i] = gaussianKernel(radius, sigma, engine);
      }
      return productArray(kernels, 0, 1.0);
    }

    /** The nested list of the products <code>factor * kernels[d][i_d] * ...</code>. */
    private static IExpr productArray(double[][] kernels, int dimension, double factor) {
      final double[] kernel = kernels[dimension];
      if (dimension == kernels.length - 1) {
        return F.mapRange(0, kernel.length, i -> F.num(factor * kernel[i]));
      }
      return F.mapRange(0, kernel.length,
          i -> productArray(kernels, dimension + 1, factor * kernel[i]));
    }

    /**
     * The one dimensional factor of the derivative order <code>n</code>: the normalized kernel for
     * <code>n == 0</code>, otherwise the central difference applied <code>n</code> times to the
     * untruncated discrete Gaussian <code>T(k) == Exp(-t)*BesselI(k, t)</code>,
     * <code>t == sigma^2</code>, i.e. <code>Sum((-1)^i*Binomial(n,i)*T(k+n-2*i), {i,0,n})/2^n</code>.
     * The factor is even or odd with <code>n</code> and computed for <code>k &gt;= 0</code> only, so
     * that symmetric entries agree exactly.
     */
    private static double[] derivativeFactor(int radius, double sigma, int n, EvalEngine engine) {
      if (n == 0) {
        return gaussianKernel(radius, sigma, engine);
      }
      final double t = sigma * sigma;
      final double[] discrete = new double[radius + n + 1];
      if (t > LARGE_VARIANCE) {
        // the ratios to the weight at the centre; the caller scales the matrix
        final double[] kernel = gaussianKernel(radius + n, sigma, engine);
        for (int k = 0; k < discrete.length; k++) {
          discrete[k] = kernel[radius + n + k] / kernel[radius + n];
        }
      } else {
        for (int k = 0; k < discrete.length; k++) {
          discrete[k] = engine.evalN(F.BesselI(F.ZZ(k), F.num(t))).evalf() * Math.exp(-t);
        }
      }
      final double scale = Math.pow(2.0, n);
      final double mirror = n % 2 == 0 ? 1.0 : -1.0;
      double[] factor = new double[2 * radius + 1];
      for (int k = 0; k <= radius; k++) {
        double sum = 0.0;
        if (k != 0 || n % 2 == 0) {
          double binomial = 1.0;
          for (int i = 0; i <= n; i++) {
            sum += (i % 2 == 0 ? binomial : -binomial) * discrete[Math.abs(k + n - 2 * i)];
            binomial = binomial * (n - i) / (i + 1);
          }
        }
        factor[radius + k] = sum / scale;
        factor[radius - k] = mirror * sum / scale;
      }
      return factor;
    }

    /**
     * The factor of the derivative order <code>n</code> for a radius which is small against
     * <code>sigma</code>, as a constant (the result) and what the entries differ from it
     * (<code>variation</code>), up to a common scale. The weights <code>T(k)</code> are nearly
     * equal there, so that their differences lose all digits. For the central difference
     * <code>D</code> and the mean <code>A</code> of the two neighbours
     * <code>D(T)(k) == -k/t*T(k)</code> gives
     * <code>D^n(T)(k) == -(k*D^(n-1)(T)(k)+(n-1)*A(D^(n-2)(T))(k))/t</code>.
     */
    private static double flatDerivativeFactor(int radius, double t, int n, double[] variation) {
      final int wide = radius + n;
      final double[] weights = flatVariation(wide, t);
      // the orders m-2 and m-1, times t^Ceiling(m/2)
      double[] before = new double[2 * wide + 1];
      double[] last = new double[2 * wide + 1];
      double constantBefore = 0.0;
      double constant = 1.0;
      for (int k = -wide; k <= wide; k++) {
        last[wide + k] = weights[Math.abs(k)];
      }
      for (int m = 1; m <= n; m++) {
        final double[] next = new double[2 * wide + 1];
        final double shrink = m % 2 == 0 ? 1.0 / t : 1.0;
        for (int k = m - wide; k <= wide - m; k++) {
          final double mean = (before[wide + k - 1] + before[wide + k + 1]) / 2.0;
          next[wide + k] = -(k * (constant + last[wide + k]) * shrink + (m - 1) * mean);
        }
        final double nextConstant = -(m - 1) * constantBefore;
        before = last;
        constantBefore = constant;
        last = next;
        constant = nextConstant;
      }
      System.arraycopy(last, n, variation, 0, variation.length);
      return constant;
    }

    /**
     * The derivative matrix of the orders <code>n1, n2</code>: the outer product of the factors,
     * less its mean if both orders are even, scaled so that
     * <code>Sum(m[i,j]*i^n1*j^n2) == (-1)^(n1+n2)*n1!*n2!</code> over the offsets from the centre.
     * The derivatives of a constant vanish and those of the matching monomial are exact.
     */
    private static IExpr derivativeMatrix(int radius, double sigma, int n1, int n2,
        EvalEngine engine) {
      final int size = 2 * radius + 1;
      double[] rows;
      double[] columns;
      double rowConstant = 0.0;
      double columnConstant = 0.0;
      if (isFlat(radius + Math.max(n1, n2), sigma * sigma)) {
        rows = new double[size];
        columns = new double[size];
        rowConstant = flatDerivativeFactor(radius, sigma * sigma, n1, rows);
        columnConstant = flatDerivativeFactor(radius, sigma * sigma, n2, columns);
      } else {
        rows = derivativeFactor(radius, sigma, n1, engine);
        columns = derivativeFactor(radius, sigma, n2, engine);
      }
      final double[][] m = new double[size][size];
      double sum = 0.0;
      for (int i = 0; i < size; i++) {
        for (int j = 0; j < size; j++) {
          // without the product of the constants: the mean is subtracted if there is one
          m[i][j] = rows[i] * columns[j] + rowConstant * columns[j] + rows[i] * columnConstant;
          sum += m[i][j];
        }
      }
      if (n1 + n2 > 0) {
        final double mean = n1 % 2 == 0 && n2 % 2 == 0 ? sum / (size * size) : 0.0;
        double moment = 0.0;
        for (int i = 0; i < size; i++) {
          for (int j = 0; j < size; j++) {
            m[i][j] -= mean;
            moment += m[i][j] * Math.pow(i - radius, n1) * Math.pow(j - radius, n2);
          }
        }
        double scale = ((n1 + n2) % 2 == 0 ? 1.0 : -1.0) * factorial(n1) * factorial(n2) / moment;
        for (int i = 0; i < size; i++) {
          for (int j = 0; j < size; j++) {
            m[i][j] *= scale;
          }
        }
      }
      return F.matrix((i, j) -> F.num(m[i][j]), size, size);
    }

    private static double factorial(int n) {
      double result = 1.0;
      for (int i = 2; i <= n; i++) {
        result *= i;
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int n1 = 0;
      int n2 = 0;
      if (ast.isAST2()) {
        IExpr orders = ast.arg2();
        if (orders.isList() ? !((IAST) orders).forAll(n -> n.toIntDefault() >= 0)
            : orders.toIntDefault() < 0) {
          // Single or list of non-negative machine-sized integers expected at position `1` of
          // `2`.
          return Errors.printPositionMessage(S.GaussianMatrix, "ilsmn", ast, 2, engine);
        }
        if (orders.isList()) {
          if (orders.argSize() != 2) {
            // the orders of an array of another rank
            return F.NIL;
          }
          n1 = orders.first().toIntDefault();
          n2 = orders.second().toIntDefault();
        } else {
          n1 = orders.toIntDefault();
          n2 = n1;
        }
      }
      if (arg1.isList() && (arg1.isList1() || arg1.isList2()) && arg1.first().isList()) {
        return ast.isAST2() ? F.NIL : productKernel(arg1, engine);
      }
      double[] spec = radiusAndSigma(ast.arg1());
      if (spec == null) {
        return F.NIL;
      }
      if (n1 > 0 || n2 > 0) {
        return derivativeMatrix((int) spec[0], spec[1], n1, n2, engine);
      }
      final double[] kernel = gaussianKernel((int) spec[0], spec[1], engine);
      return F.matrix((i, j) -> F.num(kernel[i] * kernel[j]), kernel.length, kernel.length);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <pre>
   * <code>GaussianFilter(data, r)
   * </code>
   * </pre>
   *
   * <p>
   * filters the list or matrix <code>data</code> with the discrete Gaussian kernel of radius
   * <code>r</code> and standard deviation <code>r/2</code>;
   * <code>GaussianFilter(data, {r, sigma})</code> states the standard deviation.
   * </p>
   */
  private static class GaussianFilter extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      double[] spec = radiusAndSigma(ast.arg2());
      if (spec == null) {
        return F.NIL;
      // CPD-OFF filter preamble; the caller needs the rank flag
      }
      IAST list = (IAST) ast.arg1();
      IntList dims = LinearAlgebraUtil.dimensions(list);
      if (dims.size() != 1 && dims.size() != 2) {
        return F.NIL;
      }
      final boolean vector = dims.size() == 1;
      double[][] data = numericRows(list, vector);
      if (data == null) {
      // CPD-ON
        return F.NIL;
      }
      double[] kernel = gaussianKernel((int) spec[0], spec[1], engine);
      if (vector) {
        // filter the row only
        double[] row = data[0];
        final int n = row.length;
        final int radius = kernel.length / 2;
        double[] result = new double[n];
        for (int j = 0; j < n; j++) {
          double sum = 0.0;
          for (int k = -radius; k <= radius; k++) {
            sum += kernel[k + radius] * row[Math.min(n - 1, Math.max(0, j + k))];
          }
          result[j] = sum;
        }
        final double[] filteredRow = result;
        return F.mapRange(0, n, j -> F.num(filteredRow[j]));
      }
      final double[][] filtered = separableFilter(data, kernel);
      return F.matrix((i, j) -> F.num(filtered[i][j]), filtered.length, filtered[0].length);
    }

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
   * The radius of a <code>LaplacianFilter</code> range <code>r</code> or <code>{r, sigma}</code>,
   * where the standard deviation must be at least <code>r/2</code> and doesn't change the kernel.
   *
   * @return <code>-1</code> if the range isn't valid
   */
  public static int laplacianRadius(IExpr spec) {
    int radius = spec.isList2() ? spec.first().toIntDefault() : spec.toIntDefault();
    if (radius < 1) {
      return -1;
    }
    if (spec.isList2()) {
      double sigma = spec.second().evalfNaN();
      if (!(sigma >= radius / 2.0)) {
        return -1;
      }
    }
    return radius;
  }

  /**
   * The Laplacian of <code>data</code> (one row for a list) with the kernel of radius
   * <code>r</code>: along each axis the second derivative of the band limited interpolation, the
   * taps <code>2*(-1)^(k+1)/k^2</code> beside a centre of <code>-2*Pi^2/3</code>, and the whole
   * <code>(2r+1)</code> window (block for a matrix) shifted by one constant so that the kernel sums
   * to zero. The values beyond the border are those of the border ("Fixed" padding).
   */
  public static double[][] laplacianFilter(double[][] data, int radius, boolean vector) {
    final int rows = data.length;
    final int columns = data[0].length;
    final int width = 2 * radius + 1;
    double[] axis = new double[radius + 1];
    for (int k = 1; k <= radius; k++) {
      axis[k] = ((k & 1) != 0 ? 2.0 : -2.0) / (k * k);
    }
    final double centre = -2.0 * Math.PI * Math.PI / 3.0;
    double coreSum = centre;
    for (int k = 1; k <= radius; k++) {
      coreSum += (vector ? 2.0 : 4.0) * axis[k];
    }
    final double shift = -coreSum / (vector ? width : (double) width * width);
    double[][] result = new double[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        double sum = centre * data[i][j];
        double window = 0.0;
        for (int k = -radius; k <= radius; k++) {
          int column = Math.min(columns - 1, Math.max(0, j + k));
          if (k != 0) {
            sum += axis[Math.abs(k)] * data[i][column];
            if (!vector) {
              sum += axis[Math.abs(k)] * data[Math.min(rows - 1, Math.max(0, i + k))][j];
            }
          }
          if (vector) {
            window += data[i][column];
          } else {
            for (int l = -radius; l <= radius; l++) {
              window += data[Math.min(rows - 1, Math.max(0, i + l))][column];
            }
          }
        }
        result[i][j] = sum + shift * window;
      }
    }
    return result;
  }

  /**
   * <pre>
   * <code>LaplacianFilter(data, r)
   * </code>
   * </pre>
   *
   * <p>
   * the Laplacian of the list or matrix <code>data</code> with a kernel of radius <code>r</code>.
   * </p>
   */
  private static class LaplacianFilter extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      int radius = laplacianRadius(ast.arg2());
      if (radius < 0) {
        // `1` is not a valid neighborhood range specification.
        return Errors.printMessage(S.LaplacianFilter, "bdrad", F.list(ast.arg2()), engine);
      // CPD-OFF filter preamble; the caller needs the rank flag
      }
      IAST list = (IAST) ast.arg1();
      IntList dims = LinearAlgebraUtil.dimensions(list);
      if (dims.size() != 1 && dims.size() != 2) {
        return F.NIL;
      }
      final boolean vector = dims.size() == 1;
      double[][] data = numericRows(list, vector);
      if (data == null || data[0].length == 0) {
      // CPD-ON
        return F.NIL;
      }
      final double[][] filtered = laplacianFilter(data, radius, vector);
      if (vector) {
        return F.mapRange(0, filtered[0].length, j -> F.num(filtered[0][j]));
      }
      return F.matrix((i, j) -> F.num(filtered[i][j]), filtered.length, filtered[0].length);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class MaxFilter extends MinFilter {
    @Override
    protected IExpr filterHead() {
      return S.Max;
    }
  }

  private static class MeanFilter extends MinFilter {
    @Override
    protected IExpr filterHead() {
      return S.Mean;
    }
  }

  /**
   * <code>RangeFilter(data, r)</code> - the difference of the largest and the smallest of the
   * elements up to <code>r</code> places away.
   */
  private static class RangeFilter extends MinFilter {
    @Override
    protected IExpr filterHead() {
      return F.Function(F.Subtract(F.Max(F.Slot1), F.Min(F.Slot1)));
    }
  }

  /**
   * <code>EntropyFilter(data, r)</code> - the <code>Entropy</code> of the elements up to
   * <code>r</code> places away.
   */
  private static class EntropyFilter extends MinFilter {
    @Override
    protected IExpr filterHead() {
      return S.Entropy;
    }
  }

  /**
   * <code>GeometricMeanFilter(list, r)</code> - the geometric mean of the elements up to
   * <code>r</code> places away, of those which are in the list.
   */
  private static class GeometricMeanFilter extends MinFilter {
    @Override
    protected IExpr filterHead() {
      return S.GeometricMean;
    }
  }

  /**
   * <code>StandardDeviationFilter(data, r)</code> - the sample standard deviation of the elements
   * up to <code>r</code> places away; it needs at least 2 elements.
   */
  private static class StandardDeviationFilter extends MinFilter {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr data = ast.arg1();
      if (data.isList() && (ast.arg2().isZero() || data.argSize() == 0
          || (long) data.argSize()
              * (data.first().isList() ? data.first().argSize() : 1) < 2)) {
        // Cannot compute the standard deviation of one element.
        return Errors.printMessage(ast.topHead(), "stdone", F.CEmptyList, engine);
      }
      return super.evaluate(ast, engine);
    }

    @Override
    protected IExpr filterHead() {
      return S.StandardDeviation;
    }
  }

  private static class MedianFilter extends MinFilter {

    @Override
    protected boolean isValid(IExpr arg1) {
      return arg1.forAllLeaves(x -> x.isRealResult());
    }

    @Override
    protected IExpr filterHead() {
      return S.Median;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private FilterFunctions() {}
}
