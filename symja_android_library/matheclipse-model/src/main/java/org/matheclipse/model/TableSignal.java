package org.matheclipse.model;

import java.util.Arrays;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * The signals of a table component, as an expression <code>Piecewise(...)</code> of the time or of
 * the input of the component. They keep the first value before the table and the last value after
 * it.
 */
final class TableSignal {

  private final boolean hasInput;
  private final Smoothness smoothness;
  /** The time or argument of each row. */
  private final double[] points;
  /** The values of each signal. */
  private final double[][] values;

  static boolean isTable(String type) {
    return type.equals(SystemModelFactory.TIME_TABLE)
        || type.equals(SystemModelFactory.ARGUMENT_TABLE);
  }

  TableSignal(Declaration component, EvalEngine engine) {
    hasInput = component.type().equals(SystemModelFactory.ARGUMENT_TABLE);
    String table = null;
    String extrapolation = "";
    Smoothness kind = Smoothness.LinearSegments;
    for (Map.Entry<String, String> modifier : component.modifiers().entrySet()) {
      String value = modifier.getValue();
      String choice = value.substring(value.lastIndexOf('.') + 1);
      switch (modifier.getKey()) {
        case "table" -> table = value;
        case "extrapolation" -> extrapolation = choice;
        case "smoothness" -> {
          if (Smoothness.names().contains(choice)) {
            kind = Smoothness.valueOf(choice);
          } else {
            throw unsupported(component, value);
          }
        }
        default -> throw unsupported(component, modifier.getKey());
      }
    }
    if (table == null || !extrapolation.equals("HoldLastPoint")) {
      throw unsupported(component, "a table which doesn't hold its last point");
    }
    smoothness = kind;
    IExpr matrix = engine.evaluate(ModelicaParser.parseExpression(table, F.NIL, (name, order) -> {
      throw unsupported(component, name);
    }));
    double[][] rows = matrix.isMatrix(false) == null ? null : matrix.toDoubleMatrix();
    if (rows == null || rows[0].length < 2) {
      throw unsupported(component, table);
    }
    points = new double[rows.length];
    values = new double[rows[0].length - 1][rows.length];
    for (int i = 0; i < rows.length; i++) {
      points[i] = rows[i][0];
      if (i > 0 && (points[i] < points[i - 1] || hasInput && points[i] == points[i - 1])) {
        throw unsupported(component, "a table whose first column doesn't increase");
      }
      for (int j = 0; j < values.length; j++) {
        values[j][i] = rows[i][j + 1];
      }
    }
  }

  /**
   * A signal of the time.
   *
   * @param rows the time and the values of the signals, with increasing times
   */
  TableSignal(Smoothness smoothness, double[][] rows) {
    this.hasInput = false;
    this.smoothness = smoothness;
    this.points = new double[rows.length];
    this.values = new double[rows[0].length - 1][rows.length];
    for (int i = 0; i < rows.length; i++) {
      points[i] = rows[i][0];
      for (int j = 0; j < values.length; j++) {
        values[j][i] = rows[i][j + 1];
      }
    }
  }

  private static RuntimeException unsupported(Declaration component, String what) {
    return FlatModel
        .unsupported("the table " + component.name() + " can't be simulated with " + what);
  }

  /** Whether the argument is an input and not the time. */
  boolean hasInput() {
    return hasInput;
  }

  int signals() {
    return values.length;
  }

  /** The value of a signal at <code>x</code>. */
  IExpr signal(int index, IExpr x) {
    double[] v = values[index];
    int last = points.length - 1;
    if (last == 0) {
      return F.num(v[0]);
    }
    double[] slopes = smoothness == Smoothness.ContinuousDerivative ? slopes(v) : null;
    IASTAppendable pieces = F.ListAlloc(last + 1);
    pieces.append(F.List(F.num(v[0]), F.Less(x, F.num(points[0]))));
    for (int i = 0; i < last; i++) {
      double h = points[i + 1] - points[i];
      if (h > 0) {
        IExpr s = F.Plus(x, F.num(-points[i]));
        pieces.append(F.List(polynomial(coefficients(v, slopes, i, h), s),
            F.Less(x, F.num(points[i + 1]))));
      }
    }
    return F.Piecewise(pieces, F.num(v[last]));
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
