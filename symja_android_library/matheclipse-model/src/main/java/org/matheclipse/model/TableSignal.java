package org.matheclipse.model;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.IntStream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * The signals of a table component, as an expression <code>Piecewise(...)</code> of the time or of
 * the input of the component.
 */
final class TableSignal {

  /** The table which interpolates each of its inputs with a column of its own. */
  static final String VECTOR_TABLE = "Modelica.Blocks.Tables.CombiTable1Dv";

  /** The kinds of interpolation in the order of <code>Modelica.Blocks.Types.Smoothness</code>. */
  private static final Smoothness[] KINDS =
      {Smoothness.LinearSegments, Smoothness.ContinuousDerivative, Smoothness.ConstantSegments};

  private static final int LAST_TWO_POINTS = 2;
  private static final int PERIODIC = 3;

  private static final Set<String> IGNORED =
      Set.of("tableOnFile", "tableName", "fileName", "verboseRead", "verboseExtrapolation",
          "timeEvents", "delimiter", "nHeaderLines");

  private final boolean hasInput;
  private final Smoothness smoothness;
  /** The value outside of the table, see <code>Modelica.Blocks.Types.Extrapolation</code>. */
  private final int extrapolation;
  /** The time or argument of each row. */
  private final double[] points;
  /** The values of each signal. */
  private final double[][] values;
  private final double[] offsets;
  /** The time at which the signals start. */
  private final IExpr start;
  private final IExpr shift;
  private final IExpr scale;

  static boolean isTable(String type) {
    return type.equals(SystemModelFactory.TIME_TABLE)
        || type.equals(SystemModelFactory.ARGUMENT_TABLE) || type.equals(VECTOR_TABLE);
  }

  /**
   * @param name the name of the component, for messages
   * @param settings the values of the modifiers of the component
   */
  TableSignal(String name, String type, Map<String, IExpr> settings, EvalEngine engine) {
    hasInput = !type.equals(SystemModelFactory.TIME_TABLE);
    Map<String, IExpr> rest = new HashMap<>(settings);
    IExpr onFile = rest.get("tableOnFile");
    if (onFile != null && onFile.isTrue()) {
      throw unsupported(name, "a table in a file");
    }
    rest.keySet().removeAll(IGNORED);
    IExpr matrix = rest.remove("table");
    int kind = number(rest.remove("smoothness"), 1);
    if (kind < 1 || kind > KINDS.length) {
      throw unsupported(name, "this smoothness");
    }
    smoothness = KINDS[kind - 1];
    extrapolation = number(rest.remove("extrapolation"), LAST_TWO_POINTS);
    if (extrapolation < 1 || extrapolation > PERIODIC) {
      // NoExtrapolation is an error as soon as the argument leaves the table
      throw unsupported(name, "this extrapolation");
    }
    IExpr startTime = rest.remove("startTime");
    start = startTime;
    IExpr shiftTime = rest.remove("shiftTime");
    shift = shiftTime != null ? shiftTime : startTime != null ? startTime : F.C0;
    IExpr timeScale = rest.remove("timeScale");
    scale = timeScale != null ? timeScale : F.C1;
    IExpr columns = rest.remove("columns");
    IExpr offset = rest.remove("offset");
    if (!rest.isEmpty()) {
      throw unsupported(name, rest.keySet().iterator().next());
    }
    double[][] rows =
        matrix == null || matrix.isMatrix(false) == null ? null : matrix.toDoubleMatrix();
    if (rows == null || rows.length == 0 || rows[0].length < 2) {
      throw unsupported(name, matrix == null ? "no table" : matrix.toString());
    }
    int[] used = columns == null ? IntStream.rangeClosed(2, rows[0].length).toArray()
        : columns.toIntVector();
    points = new double[rows.length];
    values = new double[used == null ? 0 : used.length][rows.length];
    for (int i = 0; i < rows.length; i++) {
      points[i] = rows[i][0];
      if (i > 0 && (points[i] < points[i - 1] || hasInput && points[i] == points[i - 1])) {
        throw unsupported(name, "a table whose first column doesn't increase");
      }
      for (int j = 0; j < values.length; j++) {
        if (used[j] < 1 || used[j] > rows[i].length) {
          throw unsupported(name, "column " + used[j]);
        }
        values[j][i] = rows[i][used[j] - 1];
      }
    }
    double[] shifts = offset == null ? new double[1] : offset.toDoubleVector();
    if (shifts == null || shifts.length != 1 && shifts.length != values.length) {
      throw unsupported(name, "offset");
    }
    offsets = shifts.length == values.length ? shifts : new double[values.length];
    if (shifts.length == 1) {
      Arrays.fill(offsets, shifts[0]);
    }
  }

  private static int number(IExpr value, int otherwise) {
    return value == null ? otherwise : value.toIntDefault();
  }

  /**
   * A signal of the time.
   *
   * @param rows the time and the values of the signals, with increasing times
   */
  TableSignal(Smoothness smoothness, double[][] rows) {
    this.hasInput = false;
    this.smoothness = smoothness;
    this.extrapolation = 1;
    this.offsets = new double[rows[0].length - 1];
    this.start = null;
    this.shift = F.C0;
    this.scale = F.C1;
    this.points = new double[rows.length];
    this.values = new double[rows[0].length - 1][rows.length];
    for (int i = 0; i < rows.length; i++) {
      points[i] = rows[i][0];
      for (int j = 0; j < values.length; j++) {
        values[j][i] = rows[i][j + 1];
      }
    }
  }

  private static RuntimeException unsupported(String name, String what) {
    return FlatModel.unsupported("the table " + name + " can't be simulated with " + what);
  }

  /** Whether the argument is an input and not the time. */
  boolean hasInput() {
    return hasInput;
  }

  int signals() {
    return values.length;
  }

  /** The first or last point of the table. */
  double bound(boolean isLast) {
    return points[isLast ? points.length - 1 : 0];
  }

  /** The value of a signal at a time or for an input. */
  IExpr signal(int index, IExpr argument) {
    IExpr x = shift.isZero() ? argument : F.Subtract(argument, shift);
    x = scale.isOne() ? x : F.Divide(x, scale);
    if (extrapolation == PERIODIC && points.length > 1) {
      double period = points[points.length - 1] - points[0];
      IExpr first = F.num(points[0]);
      x = points[0] == 0 ? F.Mod(x, F.num(period))
          : F.Plus(first, F.Mod(F.Subtract(x, first), F.num(period)));
    }
    IExpr value = interpolated(index, x);
    if (start != null && !hasInput) {
      value = F.Piecewise(F.List(F.List(F.C0, F.Less(argument, start))), value);
    }
    return offsets[index] == 0 ? value : F.Plus(F.num(offsets[index]), value);
  }

  private IExpr interpolated(int index, IExpr x) {
    double[] v = values[index];
    int last = points.length - 1;
    if (last == 0) {
      return F.num(v[0]);
    }
    double[] slopes = smoothness == Smoothness.ContinuousDerivative ? slopes(v) : null;
    IASTAppendable pieces = F.ListAlloc(last + 1);
    boolean isLinear =
        extrapolation == LAST_TWO_POINTS && smoothness != Smoothness.ConstantSegments;
    pieces.append(F.List(isLinear ? line(v, slopes, 0, 1, x) : F.num(v[0]),
        F.Less(x, F.num(points[0]))));
    for (int i = 0; i < last; i++) {
      double h = points[i + 1] - points[i];
      if (h > 0) {
        IExpr s = F.Plus(x, F.num(-points[i]));
        pieces.append(F.List(polynomial(coefficients(v, slopes, i, h), s),
            F.Less(x, F.num(points[i + 1]))));
      }
    }
    return F.Piecewise(pieces, isLinear ? line(v, slopes, last, last - 1, x) : F.num(v[last]));
  }

  /** The line which continues the table at its first or last point. */
  private IExpr line(double[] v, double[] slopes, int point, int next, IExpr x) {
    double slope = slopes != null ? slopes[point]
        : (v[next] - v[point]) / (points[next] - points[point]);
    // a table may end with a jump
    return slope == 0 || !Double.isFinite(slope) ? F.num(v[point])
        : F.Plus(F.num(v[point]), F.Times(F.num(slope), F.Plus(x, F.num(-points[point]))));
  }

  /** A signal as a function of numbers. */
  DoubleUnaryOperator function(int index) {
    double[] v = values[index];
    double[] slopes = smoothness == Smoothness.ContinuousDerivative ? slopes(v) : null;
    int last = points.length - 1;
    return x -> {
      if (x >= points[last]) {
        return v[last];
      }
      if (x < points[0]) {
        return v[0];
      }
      int found = Arrays.binarySearch(points, x);
      int i = found >= 0 ? found : -found - 2;
      double s = x - points[i];
      double[] c = coefficients(v, slopes, i, points[i + 1] - points[i]);
      return c[0] + s * (c[1] + s * (c[2] + s * c[3]));
    };
  }

  /** The polynomial of the distance from the left point of a segment. */
  private double[] coefficients(double[] v, double[] slopes, int i, double h) {
    double slope = (v[i + 1] - v[i]) / h;
    return switch (smoothness) {
      case ConstantSegments -> new double[] {v[i], 0, 0, 0};
      case LinearSegments -> new double[] {v[i], slope, 0, 0};
      case ContinuousDerivative -> new double[] {v[i], slopes[i],
          (3 * slope - 2 * slopes[i] - slopes[i + 1]) / h,
          (slopes[i] + slopes[i + 1] - 2 * slope) / (h * h)};
    };
  }

  private static IExpr polynomial(double[] c, IExpr s) {
    IExpr result = F.num(c[3]);
    for (int i = 2; i >= 0; i--) {
      result = result.isZero() ? F.num(c[i])
          : c[i] == 0 ? F.Times(s, result) : F.Plus(F.num(c[i]), F.Times(s, result));
    }
    return result;
  }

  /**
   * The slopes at the points of an Akima spline: the mean of the slopes of the neighbouring
   * segments, where the side with the smaller change of the slope weighs more.
   */
  private double[] slopes(double[] v) {
    int n = points.length;
    // two more segments on each side, which continue the slopes linearly
    double[] d = new double[n + 3];
    for (int i = 0; i < n - 1; i++) {
      double h = points[i + 1] - points[i];
      if (h == 0) {
        throw FlatModel.unsupported("a smooth table can't jump at " + points[i]);
      }
      d[i + 2] = (v[i + 1] - v[i]) / h;
    }
    if (n == 2) {
      return new double[] {d[2], d[2]};
    }
    d[1] = 2 * d[2] - d[3];
    d[0] = 2 * d[1] - d[2];
    d[n + 1] = 2 * d[n] - d[n - 1];
    d[n + 2] = 2 * d[n + 1] - d[n];
    double[] slopes = new double[n];
    for (int i = 0; i < n; i++) {
      double left = Math.abs(d[i + 3] - d[i + 2]);
      double right = Math.abs(d[i + 1] - d[i]);
      slopes[i] = left + right == 0 ? (d[i + 1] + d[i + 2]) / 2
          : (left * d[i + 1] + right * d[i + 2]) / (left + right);
    }
    return slopes;
  }
}
