package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The peaks of a list of real numbers.
 *
 * <p>
 * At the unsmoothed scale <code>0</code> a peak is a maximal run of equal values which is above its
 * neighbours. A run strictly inside the list is at the mean of its positions and has the sharpness <code>(dl + dr)/L</code>, where
 * <code>L</code> is its length and <code>dl</code>, <code>dr</code> are its heights above the
 * neighbours. A run which touches one end of the list is at that end, counts only if it is at most
 * two elements long and has the sharpness <code>2*d/L^2</code>; a run over the whole list is no
 * peak. The option <code>Padding -&gt; p</code> extends the list by <code>p</code> on both sides.
 *
 * <p>
 * The peaks at a scale <code>sigma</code> are those of the scale <code>0</code> which survive a
 * smoothing with growing Gaussian kernels up to the standard deviation <code>sigma</code>: every peak
 * is followed uphill from scale to scale, and when two of them reach the same maximum the nearer one
 * survives, the first one of two at the same distance. Neighbours with the same value are one
 * maximum. The kernels are the discrete ones <code>E^(-t)*BesselI(n, t)</code> with
 * <code>t = sigma^2</code>, the solution of the heat equation on the integers, for which a smoothing
 * never creates a new maximum. The sharpness at a scale above <code>0</code> is the negative second
 * difference of the smoothed list. The list is mirrored at its ends for the smoothing; the option
 * <code>Padding</code> adds an element at each end before.
 */
public class PeakFunctions {

  private PeakFunctions() {}

  /**
   * <code>FindPeaks(list)</code>, <code>FindPeaks(list, sigma, sharpness, threshold)</code> - the
   * peaks <code>{position, value}</code> up to the scale <code>sigma</code> (by default
   * <code>Sqrt(Log(n)/Log(100))</code> for <code>n</code> values) whose sharpness and value reach the cut-offs, <code>{s, scale}</code> for the sharpness
   * or the value at another scale. Positions and values are those of the unsmoothed list. With the
   * option <code>InterpolationOrder -&gt; 2</code> or <code>3</code> the maxima of the quadratic
   * or the clamped cubic spline through the points.
   */
  public static final class FindPeaks extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Arguments arguments = Arguments.of(ast, engine);
      if (arguments == null) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg1();
      if (arguments.interpolationOrder >= 2) {
        if (arguments.sharpness != 0.0 || arguments.padding != null || list.argSize() < 2
            || (ast.argSize() >= 2 && !ast.arg2().isRuleAST() && arguments.scale != 0.0)
            || arguments.thresholdScale != 0.0) {
          return F.NIL;
        }
        List<double[]> peaks = arguments.interpolationOrder == 2
            ? quadraticSplinePeaks(arguments.values) : cubicSplinePeaks(arguments.values);
        IASTAppendable result = F.ListAlloc(peaks.size());
        for (double[] peak : peaks) {
          if (peak[1] >= arguments.threshold) {
            result.append(F.list(F.num(peak[0]), F.num(peak[1])));
          }
        }
        return result;
      }
      List<int[]> runs = peaks(arguments, engine);
      IASTAppendable result = F.ListAlloc(runs.size());
      for (int[] run : runs) {
        // run[2] is twice the position
        IExpr position = F.QQ(run[2], 2);
        result.append(F.list(position, list.get(run[0] + 1)));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * <code>PeakDetect(list, sigma, sharpness, threshold)</code> - <code>1</code> at every element of
   * a peak run and <code>0</code> elsewhere.
   */
  public static final class PeakDetect extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Arguments arguments = Arguments.of(ast, engine);
      if (arguments == null || arguments.interpolationOrder >= 0) {
        return F.NIL;
      }
      int[] marks = new int[arguments.values.length];
      for (int[] run : peaks(arguments, engine)) {
        for (int i = run[0]; i <= run[1]; i++) {
          marks[i] = 1;
        }
      }
      return F.mapRange(0, marks.length, i -> F.ZZ(marks[i]));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /** The parsed arguments of both functions. */
  private static final class Arguments {
    double[] values;
    double scale = 0.0;
    double sharpness = 0.0;
    double sharpnessScale = 0.0;
    double threshold = Double.NEGATIVE_INFINITY;
    double thresholdScale = 0.0;
    Double padding = null;
    int interpolationOrder = -1;

    /**
     * @return <code>null</code> for an unsupported form
     */
    static Arguments of(IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments();
      int positional = 1;
      while (positional < ast.argSize() && !ast.get(positional + 1).isRuleAST()) {
        positional++;
      }
      for (int i = positional + 1; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return null;
        }
        if (option.first() == S.Padding) {
          double p = option.second().evalfNaN();
          if (!Double.isFinite(p)) {
            return null;
          }
          arguments.padding = p;
        } else if (option.first() == S.InterpolationOrder) {
          int order = option.second().toIntDefault();
          if (order < 0 || order > 3) {
            return null;
          }
          arguments.interpolationOrder = order >= 2 ? order : -1;
        } else {
          return null;
        }
      }
      if (positional > 4) {
        return null;
      }
      if (positional >= 2) {
        arguments.scale = ast.arg2().evalfNaN();
        if (arguments.scale < 0.0) {
          // The scale `1` at position `2` should be a non-negative real number.
          Errors.printMessage(ast.topHead(), "scale", F.list(ast.arg2(), F.C2), engine);
          return null;
        }
        if (!(arguments.scale >= 0.0 && arguments.scale <= MAX_SCALE)) {
          return null;
        }
      } else if (ast.arg1().isList() && ast.arg1().argSize() > 1) {
        arguments.scale = Math.sqrt(Math.log(ast.arg1().argSize()) / Math.log(100.0));
      }
      arguments.sharpnessScale = arguments.scale;
      if (positional >= 3) {
        double[] s = valueAndScale(ast.arg3(), arguments.scale);
        if (s == null || s[0] < 0.0) {
          return null;
        }
        arguments.sharpness = s[0];
        arguments.sharpnessScale = s[1];
        if (s[1] > arguments.scale) {
          // The sharpness scale `1` has to be smaller than or equal to the first scale parameter `2`.
          Errors.printMessage(ast.topHead(), "shrpnscale", F.list(ast.arg3().second(), ast.arg2()),
              engine);
          return null;
        }
      }
      if (positional >= 4) {
        double[] t = valueAndScale(ast.arg4(), 0.0);
        if (t == null) {
          return null;
        }
        arguments.threshold = t[0];
        arguments.thresholdScale = t[1];
        if (t[1] > arguments.scale) {
          // The threshold scale `1` has to be smaller than or equal to the first scale parameter `2`.
          Errors.printMessage(ast.topHead(), "thrshscale", F.list(ast.arg4().second(), ast.arg2()),
              engine);
          return null;
        }
      }
      if (!ast.arg1().isList()) {
        return null;
      }
      IAST list = (IAST) ast.arg1();
      arguments.values = new double[list.argSize()];
      for (int i = 0; i < arguments.values.length; i++) {
        IExpr x = list.get(i + 1);
        if (!x.isReal() && !(x.isNumericFunction() && x.isRealResult())) {
          return null;
        }
        arguments.values[i] = x.evalfNaN();
        if (!Double.isFinite(arguments.values[i])) {
          return null;
        }
      }
      return arguments;
    }

    /**
     * A cut-off given as a number or as <code>{value, scale}</code>.
     *
     * @return <code>{value, scale}</code> or <code>null</code>
     */
    private static double[] valueAndScale(IExpr expr, double defaultScale) {
      double scale = defaultScale;
      if (expr.isList2()) {
        scale = expr.second().evalfNaN();
        expr = expr.first();
      }
      double value = expr.evalfNaN();
      return Double.isNaN(value) || !(scale >= 0.0 && scale <= MAX_SCALE) ? null
          : new double[] {value, scale};
    }
  }

  /** The largest scale of a smoothing. */
  private static final double MAX_SCALE = 1.0e4;

  /** The peak runs which survive up to the scale and reach the cut-offs of the arguments. */
  private static List<int[]> peaks(Arguments arguments, EvalEngine engine) {
    if (arguments.padding != null && arguments.scale > 0.0) {
      return paddedPeaks(arguments, engine);
    }
    final double[] x = arguments.values;
    // the scales of the cut-offs aren't greater
    final double last = arguments.scale;
    List<int[]> runs = peakRuns(x, arguments.sharpnessScale == 0.0 ? arguments.sharpness : 0.0,
        arguments.thresholdScale == 0.0 ? arguments.threshold : Double.NEGATIVE_INFINITY,
        arguments.padding);
    if (last == 0.0 || runs.isEmpty()) {
      return runs;
    }
    // a cut-off must not remove a peak before it has competed with the others
    List<int[]> all = peakRuns(x, 0.0, Double.NEGATIVE_INFINITY, arguments.padding);
    final int count = all.size();
    final int[] position = new int[count];
    final boolean[] removed = new boolean[count];
    // runs is a part of all in the same order
    int nextRun = 0;
    for (int k = 0; k < count; k++) {
      int[] run = all.get(k);
      position[k] = (int) Math.rint(run[2] / 2.0) - 1;
      removed[k] = nextRun >= runs.size() || runs.get(nextRun)[0] != run[0];
      if (!removed[k]) {
        nextRun++;
      }
    }
    final boolean[] merged = new boolean[count];
    final int[] owner = new int[x.length];
    double[] smooth = x.clone();
    double scale = 0.0;
    while (scale < last) {
      engine.checkTimeLimit();
      double next = scale + Math.max(scale, 1.0) / STEPS_PER_SCALE;
      for (double mark : new double[] {arguments.scale, arguments.sharpnessScale,
          arguments.thresholdScale}) {
        if (mark > scale && mark < next) {
          next = mark;
        }
      }
      smooth = smoothed(smooth, next * next - scale * scale, engine);
      scale = next;
      java.util.Arrays.fill(owner, -1);
      // two peaks don't reach the same maximum because only rounding errors are left between them
      final boolean isFlat = isFlat(smooth);
      for (int k = 0; k < count; k++) {
        if (merged[k] || isFlat) {
          continue;
        }
        position[k] = climb(smooth, position[k]);
        int other = owner[position[k]];
        if (other < 0) {
          owner[position[k]] = k;
        } else if (distance(all.get(k), position[k]) < distance(all.get(other), position[k])) {
          merged[other] = true;
          owner[position[k]] = k;
        } else {
          merged[k] = true;
        }
      }
      for (int k = 0; k < count; k++) {
        if (merged[k]) {
          continue;
        }
        int i = position[k];
        if (scale == arguments.sharpnessScale && 2.0 * smooth[i]
            - mirrored(smooth, i - 1)
            - mirrored(smooth, i + 1) < arguments.sharpness) {
          removed[k] = true;
        }
        if (scale == arguments.thresholdScale && smooth[i] < arguments.threshold) {
          removed[k] = true;
        }
      }
    }
    List<int[]> result = new ArrayList<int[]>();
    for (int k = 0; k < count; k++) {
      if (!merged[k] && !removed[k]) {
        result.add(all.get(k));
      }
    }
    return result;
  }

  /** The peaks of the values between one more element with the value of the padding at each end. */
  private static List<int[]> paddedPeaks(Arguments arguments, EvalEngine engine) {
    final int length = arguments.values.length;
    Arguments wider = new Arguments();
    wider.values = new double[length + 2];
    System.arraycopy(arguments.values, 0, wider.values, 1, length);
    wider.values[0] = arguments.padding;
    wider.values[length + 1] = arguments.padding;
    wider.scale = arguments.scale;
    wider.sharpness = arguments.sharpness;
    wider.sharpnessScale = arguments.sharpnessScale;
    wider.threshold = arguments.threshold;
    wider.thresholdScale = arguments.thresholdScale;
    List<int[]> result = new ArrayList<int[]>();
    for (int[] run : peaks(wider, engine)) {
      if (run[0] >= 1 && run[1] <= length) {
        result.add(new int[] {run[0] - 1, run[1] - 1, run[2] - 2});
      }
    }
    return result;
  }

  /** The number of smoothing steps up to the scale 1 and up to every further factor of e. */
  private static final double STEPS_PER_SCALE = 48.0;

  /** The distance of the unsmoothed peak <code>run</code> from the 0-based position. */
  private static double distance(int[] run, int position) {
    return Math.abs(run[2] / 2.0 - 1.0 - position);
  }

  /** Whether the values differ by not much more than their rounding errors. */
  private static boolean isFlat(double[] x) {
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    for (double value : x) {
      min = Math.min(min, value);
      max = Math.max(max, value);
    }
    return max - min <= 1.0e-12 * Math.max(Math.abs(min), Math.abs(max));
  }

  /**
   * The position of the maximum reached by going uphill from the position <code>i</code>. A run of
   * equal values is one step of the way: a maximum halfway between two elements has the same value
   * at both of them. For a run which is a maximum this is the position in its middle, the left one
   * of two.
   */
  private static int climb(double[] x, int i) {
    while (true) {
      int start = i;
      while (start > 0 && x[start - 1] == x[i]) {
        start--;
      }
      int end = i;
      while (end + 1 < x.length && x[end + 1] == x[i]) {
        end++;
      }
      int best = i;
      if (start > 0 && x[start - 1] > x[best]) {
        best = start - 1;
      }
      if (end + 1 < x.length && x[end + 1] > x[best]) {
        best = end + 1;
      }
      if (best == i) {
        return (start + end) / 2;
      }
      i = best;
    }
  }

  /** The value at the position <code>i</code>, beyond the ends the value mirrored at the end. */
  private static double mirrored(double[] x, int i) {
    if (i >= 0 && i < x.length) {
      return x[i];
    }
    if (x.length == 1) {
      return x[0];
    }
    int k = Math.floorMod(i, 2 * x.length - 2);
    return x[k < x.length ? k : 2 * x.length - 2 - k];
  }

  /**
   * The convolution of <code>x</code> with the discrete Gaussian kernel
   * <code>E^(-t)*BesselI(n, t)</code> of the variance <code>t</code>.
   */
  private static double[] smoothed(double[] x, double t, EvalEngine engine) {
    // the kernel by the backward recurrence I(n-1) = I(n+1) + (2*n/t)*I(n), normalized to the sum 1
    final int start = (int) (t + 12.0 * Math.sqrt(t) + 40.0);
    double[] kernel = new double[start + 2];
    kernel[start] = 1.0e-300;
    for (int n = start; n >= 1; n--) {
      kernel[n - 1] = kernel[n + 1] + 2.0 * n / t * kernel[n];
      if (kernel[n - 1] > 1.0e200) {
        for (int j = n - 1; j <= start; j++) {
          kernel[j] *= 1.0e-200;
        }
      }
    }
    double sum = kernel[0];
    for (int n = 1; n <= start; n++) {
      sum += 2.0 * kernel[n];
    }
    int radius = 0;
    for (int n = 0; n <= start; n++) {
      kernel[n] /= sum;
      if (kernel[n] > 1.0e-17) {
        radius = n;
      }
    }
    double[] result = new double[x.length];
    for (int i = 0; i < x.length; i++) {
      if ((i & 0xFFF) == 0) {
        engine.checkTimeLimit();
      }
      double value = kernel[0] * x[i];
      for (int n = 1; n <= radius; n++) {
        value += kernel[n] * (mirrored(x, i - n) + mirrored(x, i + n));
      }
      result[i] = value;
    }
    return result;
  }

  /**
   * The peak runs <code>{start, end, twicePosition}</code> (0-based start and end) of
   * <code>values</code>.
   */
  private static List<int[]> peakRuns(double[] values, double sharpness, double threshold,
      Double padding) {
    final int n = values.length;
    List<int[]> peaks = new ArrayList<int[]>();
    int i = 0;
    while (i < n) {
      int j = i;
      while (j + 1 < n && values[j + 1] == values[i]) {
        j++;
      }
      double v = values[i];
      double length = j - i + 1;
      Double left = i > 0 ? Double.valueOf(values[i - 1]) : padding;
      Double right = j + 1 < n ? Double.valueOf(values[j + 1]) : padding;
      boolean leftOk = left == null || left < v;
      boolean rightOk = right == null || right < v;
      int twicePosition = -1;
      double sharp = 0.0;
      if (left == null && right != null && j <= 1) {
        twicePosition = 2;
        sharp = 2.0 * (v - right) / (length * length);
      } else if (left != null && right == null && i + 2 >= n) {
        twicePosition = 2 * n;
        sharp = 2.0 * (v - left) / (length * length);
      } else if (left != null && right != null) {
        twicePosition = i + 1 + j + 1;
        sharp = ((v - left) + (v - right)) / length;
      }
      if (twicePosition > 0 && leftOk && rightOk && sharp >= sharpness && v >= threshold) {
        peaks.add(new int[] {i, j, twicePosition});
      }
      i = j + 1;
    }
    return peaks;
  }

  /**
   * The maxima <code>{x, y}</code> of the cubic spline through the points <code>(i, y_i)</code>
   * with the slope <code>0</code> at both ends.
   */
  private static List<double[]> cubicSplinePeaks(double[] y) {
    final int n = y.length;
    // the second derivatives m of the clamped spline with unit spacing
    double[] diag = new double[n];
    double[] rhs = new double[n];
    for (int i = 0; i < n; i++) {
      diag[i] = (i == 0 || i == n - 1) ? 2.0 : 4.0;
      if (i == 0) {
        rhs[i] = 6.0 * (y[1] - y[0]);
      } else if (i == n - 1) {
        rhs[i] = -6.0 * (y[n - 1] - y[n - 2]);
      } else {
        rhs[i] = 6.0 * (y[i + 1] - 2.0 * y[i] + y[i - 1]);
      }
    }
    for (int i = 1; i < n; i++) {
      double w = 1.0 / diag[i - 1];
      diag[i] -= w;
      rhs[i] -= w * rhs[i - 1];
    }
    double[] m = new double[n];
    m[n - 1] = rhs[n - 1] / diag[n - 1];
    for (int i = n - 2; i >= 0; i--) {
      m[i] = (rhs[i] - m[i + 1]) / diag[i];
    }
    List<double[]> peaks = new ArrayList<double[]>();
    if (m[0] < 0.0) {
      peaks.add(new double[] {1.0, y[0]});
    }
    for (int i = 0; i < n - 1; i++) {
      // y_i + b*t + c*t^2 + d*t^3 on [i, i + 1]
      double b = y[i + 1] - y[i] - (2.0 * m[i] + m[i + 1]) / 6.0;
      double c = m[i] / 2.0;
      double d = (m[i + 1] - m[i]) / 6.0;
      List<Double> roots = new ArrayList<Double>();
      if (Math.abs(d) < 1.0e-300) {
        if (c != 0.0) {
          roots.add(-b / (2.0 * c));
        }
      } else {
        double discriminant = 4.0 * c * c - 12.0 * d * b;
        if (discriminant >= 0.0) {
          double sqrt = Math.sqrt(discriminant);
          roots.add((-2.0 * c + sqrt) / (6.0 * d));
          roots.add((-2.0 * c - sqrt) / (6.0 * d));
        }
      }
      roots.sort(Double::compare);
      for (double t : roots) {
        if (t > 0.0 && t < 1.0 && 2.0 * c + 6.0 * d * t < 0.0) {
          peaks.add(new double[] {i + 1.0 + t, y[i] + t * (b + t * (c + t * d))});
        }
      }
      if (i + 1 < n - 1 && b + 2.0 * c + 3.0 * d == 0.0 && m[i + 1] < 0.0) {
        // a maximum exactly at an interior knot
        peaks.add(new double[] {i + 2.0, y[i + 1]});
      }
    }
    if (m[n - 1] < 0.0) {
      peaks.add(new double[] {n, y[n - 1]});
    }
    return withoutDuplicates(peaks);
  }

  /**
   * The maxima <code>{x, y}</code> of the quadratic spline through the points
   * <code>(i, y_i)</code> with its knots halfway between the points and the slope <code>0</code>
   * at both ends. Around the point <code>i</code> it is <code>y_i + d_i*u + c_i*u^2</code> for
   * <code>|u| &lt;= 1/2</code>.
   */
  private static List<double[]> quadraticSplinePeaks(double[] y) {
    final int n = y.length;
    double[] d = new double[n];
    if (n > 2) {
      // d_(i-1) + 6*d_i + d_(i+1) == 4*(y_(i+1) - y_(i-1)) with d_1 == d_n == 0
      int m = n - 2;
      double[] diag = new double[m];
      double[] rhs = new double[m];
      for (int k = 0; k < m; k++) {
        diag[k] = 6.0;
        rhs[k] = 4.0 * (y[k + 2] - y[k]);
      }
      for (int k = 1; k < m; k++) {
        double w = 1.0 / diag[k - 1];
        diag[k] -= w;
        rhs[k] -= w * rhs[k - 1];
      }
      d[m] = rhs[m - 1] / diag[m - 1];
      for (int k = m - 2; k >= 0; k--) {
        d[k + 1] = (rhs[k] - d[k + 2]) / diag[k];
      }
    }
    List<double[]> peaks = new ArrayList<double[]>();
    for (int i = 0; i < n; i++) {
      double c = i + 1 < n ? (4.0 * (y[i + 1] - y[i]) - 3.0 * d[i] - d[i + 1]) / 2.0
          : (3.0 * d[i] + d[i - 1] - 4.0 * (y[i] - y[i - 1])) / 2.0;
      if (c >= 0.0) {
        continue;
      }
      double u = -d[i] / (2.0 * c);
      double lo = i == 0 ? 0.0 : -0.5;
      double hi = i == n - 1 ? 0.0 : 0.5;
      // the right end of the last interval belongs to it
      if (u >= lo && (u < hi || (i == n - 1 && u <= hi))) {
        peaks.add(new double[] {i + 1.0 + u, y[i] + d[i] * u + c * u * u});
      }
    }
    return withoutDuplicates(peaks);
  }

  /** Drop a peak which is found again from the next piece. */
  private static List<double[]> withoutDuplicates(List<double[]> peaks) {
    List<double[]> result = new ArrayList<double[]>();
    for (double[] peak : peaks) {
      if (result.isEmpty() || Math.abs(result.get(result.size() - 1)[0] - peak[0]) >= 1.0e-9) {
        result.add(peak);
      }
    }
    return result;
  }
}
