package org.matheclipse.core.expression.data;

import java.io.Serializable;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The polynomial pieces through the points <code>{{x1, y1}, {x2, y2}, ...}</code> in Newton form
 * with machine number coefficients: between two neighbouring points the polynomial of the degree
 * <code>order</code> through the <code>order+1</code> points nearest to them. The coefficients are
 * calculated once, so a value costs a binary search and one Horner scheme however many points
 * there are.
 */
final class MachineNewtonPieces implements Serializable {
  private static final long serialVersionUID = 1580432284613276105L;

  /** The strictly ascending abscissas. */
  private final double[] xs;

  /** The degree of the pieces. */
  private final int order;

  /**
   * The divided differences of the <code>order+1</code> points from point <code>i</code> on, at
   * the positions from <code>i*(order+1)</code> on.
   */
  private final double[] coefficients;

  /** The first of the <code>order+1</code> points of the piece for each interval. */
  private final int[] firstPoints;

  private MachineNewtonPieces(double[] xs, int order, double[] coefficients) {
    this.xs = xs;
    this.order = order;
    this.coefficients = coefficients;
    this.firstPoints = new int[xs.length - 1];
    for (int i = 0; i < firstPoints.length; i++) {
      firstPoints[i] = GridInterpolatingFunctionExpr.firstPoint(xs, i, order + 1);
    }
  }

  /**
   * @param points the points in ascending order of their abscissas
   * @param order the degree of the pieces
   * @return <code>null</code> unless the points are pairs of machine numbers or rational numbers
   *         with distinct abscissas
   */
  static MachineNewtonPieces of(IAST points, int order) {
    final int n = points.argSize();
    if (n < 2 || order < 1) {
      return null;
    }
    final double[] xs = new double[n];
    final double[] ys = new double[n];
    for (int i = 0; i < n; i++) {
      IExpr point = points.get(i + 1);
      if (!point.isList2() || !isMachineValue(point.first()) || !isMachineValue(point.second())) {
        return null;
      }
      xs[i] = point.first().evalf();
      ys[i] = point.second().evalf();
      if (!Double.isFinite(xs[i]) || !Double.isFinite(ys[i]) || (i > 0 && !(xs[i] > xs[i - 1]))) {
        return null;
      }
    }
    final int degree = Math.min(order, n - 1);
    final int width = degree + 1;
    final double[] coefficients = new double[(n - degree) * width];
    final double[] table = new double[width];
    for (int first = 0; first < n - degree; first++) {
      System.arraycopy(ys, first, table, 0, width);
      for (int level = 0; level < width; level++) {
        coefficients[first * width + level] = table[0];
        for (int j = 0; j < width - level - 1; j++) {
          table[j] = (table[j + 1] - table[j]) / (xs[first + j + level + 1] - xs[first + j]);
        }
      }
    }
    return new MachineNewtonPieces(xs, degree, coefficients);
  }

  private static boolean isMachineValue(IExpr x) {
    return x.isRational() || (x.isReal() && x.isMachineNumber());
  }

  /**
   * The value at <code>x</code> of the derivative of the order <code>n</code>. A point where two
   * pieces meet belongs to the left one, a point outside of the abscissas to the nearest one.
   */
  double value(double x, int n) {
    if (n > order) {
      return 0.0;
    }
    int low = 0;
    int high = xs.length - 2;
    while (low < high) {
      final int middle = (low + high + 1) >>> 1;
      if (xs[middle] < x) {
        low = middle;
      } else {
        high = middle - 1;
      }
    }
    final int first = firstPoints[low];
    final int offset = first * (order + 1);
    if (n == 0) {
      double value = coefficients[offset + order];
      for (int j = order - 1; j >= 0; j--) {
        value = value * (x - xs[first + j]) + coefficients[offset + j];
      }
      return value;
    }
    final double[] p = new double[n + 1];
    p[0] = coefficients[offset + order];
    for (int j = order - 1; j >= 0; j--) {
      final double factor = x - xs[first + j];
      for (int r = n; r >= 1; r--) {
        p[r] = p[r] * factor + r * p[r - 1];
      }
      p[0] = p[0] * factor + coefficients[offset + j];
    }
    return p[n];
  }
}
