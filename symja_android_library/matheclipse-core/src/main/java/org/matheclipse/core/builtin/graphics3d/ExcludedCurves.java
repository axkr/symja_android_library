package org.matheclipse.core.builtin.graphics3d;

import java.util.Arrays;
import java.util.function.DoubleBinaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.BinaryNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The curves along which <code>Exclusions</code> opens the graph of a function of two variables,
 * like <code>x == 0</code>. The surface ends on both sides at the curve itself, so a curve is a
 * {@link SurfaceJumps jump} on each grid line which it crosses, whether the values differ there or
 * not.
 */
final class ExcludedCurves {

  /** How far beside the curve the function is looked at, as a part of the distance of two samples. */
  private static final double BESIDE = 1.0e-6;

  /** The distance at which it shows whether the values tend to the one beside the curve. */
  private static final double FURTHER = 1.0e-3;

  /** A sample with a smaller difference, compared to the largest one, lies on the curve. */
  private static final double ON_THE_CURVE = 1.0e-12;

  private static final int ITERATIONS = 45;

  /** The ways from a sample on a curve to a place beside it. */
  private static final double[][] WAYS = {{1.0, 0.618}, {0.618, 1.0}, {0.27, 1.0}, {1.0, 0.27}};

  /** The difference of the two sides of each equation. */
  private final BinaryNumerical[] differences;
  /** Its value at the samples. */
  private final double[][][] values;
  private final double xMin;
  private final double xStep;
  private final double yMin;
  private final double yStep;

  private ExcludedCurves(BinaryNumerical[] differences, double xMin, double xStep, double yMin,
      double yStep, int nx, int ny, EvalEngine engine) {
    this.differences = differences;
    this.xMin = xMin;
    this.xStep = xStep;
    this.yMin = yMin;
    this.yStep = yStep;
    this.values = new double[differences.length][nx][ny];
    for (int k = 0; k < differences.length; k++) {
      for (int i = 0; i < nx; i++) {
        engine.checkTimeLimit();
        for (int j = 0; j < ny; j++) {
          values[k][i][j] = difference(k, i, j);
        }
      }
    }
  }

  /**
   * @param exclusions the value of the option: an equation or an expression which is zero on the
   *        curve, or a list of them
   * @return <code>null</code> if it names no curve
   */
  static ExcludedCurves of(IExpr exclusions, ISymbol xVar, ISymbol yVar, double xMin,
      double xStep, double yMin, double yStep, int nx, int ny, EvalEngine engine) {
    if (exclusions.isNone() || exclusions == S.Automatic || !exclusions.isPresent()) {
      return null;
    }
    final IAST list = exclusions.isList() ? (IAST) exclusions : F.list(exclusions);
    final BinaryNumerical[] differences = list.stream().map(ExcludedCurves::asDifference)
        .filter(IExpr::isPresent).map(d -> new BinaryNumerical(d, xVar, yVar, engine))
        .toArray(BinaryNumerical[]::new);
    return differences.length == 0 ? null
        : new ExcludedCurves(differences, xMin, xStep, yMin, yStep, nx, ny, engine);
  }

  /** An exclusion as an expression that is zero on the excluded curve. */
  private static IExpr asDifference(IExpr exclusion) {
    if (exclusion.isAST(S.Equal, 3) || exclusion.isAST(S.Unequal, 3)) {
      return F.Subtract(((IAST) exclusion).arg1(), ((IAST) exclusion).arg2());
    }
    return exclusion.isNumber() ? F.NIL : exclusion;
  }

  /** The difference number <code>k</code> at a place in the grid. */
  private double difference(int k, double i, double j) {
    return Plot3D.value(differences[k], xMin + i * xStep, yMin + j * yStep);
  }

  /**
   * Give the samples which lie on a curve to one of its sides: they take the value of the function
   * right beside the curve.
   */
  void moveSamples(double[][] z, DoubleBinaryOperator function) {
    final int nx = z.length;
    final int ny = z[0].length;
    final double[] zero = new double[values.length];
    for (int k = 0; k < zero.length; k++) {
      zero[k] = ON_THE_CURVE * Arrays.stream(values[k]).flatMapToDouble(Arrays::stream)
          .filter(Double::isFinite).map(Math::abs).max().orElse(0.0);
    }
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (!isOnCurve(i, j, zero)) {
          continue;
        }
        for (double[] way : WAYS) {
          // into the range at its upper end
          final double iBeside = i + (i == nx - 1 ? -BESIDE : BESIDE) * way[0];
          final double jBeside = j + (j == ny - 1 ? -BESIDE : BESIDE) * way[1];
          final double[] beside = new double[values.length];
          boolean known = true;
          for (int k = 0; k < beside.length; k++) {
            beside[k] = difference(k, iBeside, jBeside);
            known &= beside[k] != 0.0 && !Double.isNaN(beside[k]);
          }
          if (known) {
            for (int k = 0; k < beside.length; k++) {
              values[k][i][j] = beside[k];
            }
            z[i][j] = function.applyAsDouble(xMin + iBeside * xStep, yMin + jBeside * yStep);
            break;
          }
        }
      }
    }
  }

  private boolean isOnCurve(int i, int j, double[] zero) {
    for (int k = 0; k < values.length; k++) {
      if (Math.abs(values[k][i][j]) <= zero[k]) {
        return true;
      }
    }
    return false;
  }

  /**
   * Open the surface where the curves cross the grid lines.
   *
   * @param grid the samples, <code>null</code> where there is none
   */
  void open(SurfaceJumps jumps, double[][][] grid, DoubleBinaryOperator function) {
    final int nx = grid.length;
    final int ny = grid[0].length;
    // which curve crosses a grid line, and where
    final int[][][] curve = new int[2][nx][ny];
    final double[][][] place = new double[2][nx][ny];
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        for (int d = 0; d < 2; d++) {
          curve[d][i][j] = -1;
          final int i2 = i + 1 - d;
          final int j2 = j + d;
          if (i2 >= nx || j2 >= ny || grid[i][j] == null || grid[i2][j2] == null) {
            continue;
          }
          for (int k = 0; k < values.length; k++) {
            if (values[k][i][j] * values[k][i2][j2] < 0.0) {
              final double t = crossing(k, i, j, d);
              curve[d][i][j] = k;
              place[d][i][j] = t;
              final SurfaceJumps.Jump jump = jump(grid[i][j], grid[i2][j2], t, function);
              if (d == 0) {
                jumps.setAlongU(i, j, jump);
              } else {
                jumps.setAlongV(i, j, jump);
              }
              break;
            }
          }
        }
      }
    }
    for (int i = 0; i + 1 < nx; i++) {
      for (int j = 0; j + 1 < ny; j++) {
        final int first = curve[0][i][j];
        final int second = curve[1][i][j];
        if (first >= 0 && second >= 0 && first != second && first == curve[0][i][j + 1]
            && second == curve[1][i + 1][j]) {
          // two curves meet in the cell
          final double left = place[1][i][j];
          final double bottom = place[0][i][j];
          final double slant = place[0][i][j + 1] - bottom;
          final double rise = place[1][i + 1][j] - left;
          final double s = (bottom + slant * left) / (1.0 - slant * rise);
          if (s > 0.0 && s < 1.0) {
            jumps.setMeeting(i, j, i + s, j + left + rise * s);
          }
        }
      }
    }
  }

  /** Where curve <code>k</code> crosses the grid line in the direction <code>d</code>. */
  private double crossing(int k, int i, int j, int d) {
    final boolean positive = values[k][i][j] > 0.0;
    double lo = 0.0;
    double hi = 1.0;
    for (int n = 0; n < ITERATIONS; n++) {
      final double mid = (lo + hi) / 2.0;
      final double value = difference(k, d == 0 ? i + mid : i, d == 0 ? j : j + mid);
      if (positive ? value > 0.0 : value < 0.0) {
        lo = mid;
      } else {
        hi = mid;
      }
    }
    return (lo + hi) / 2.0;
  }

  /** The surface on both sides of a curve, which crosses the line between two samples at t. */
  private static SurfaceJumps.Jump jump(double[] a, double[] b, double t,
      DoubleBinaryOperator function) {
    final double x = a[0] + t * (b[0] - a[0]);
    final double y = a[1] + t * (b[1] - a[1]);
    final double before = heightBeside(a, b, t - BESIDE, a[2], function);
    final double after = heightBeside(a, b, t + BESIDE, b[2], function);
    return new SurfaceJumps.Jump(new double[] {x, y, before}, new double[] {x, y, after}, t, t,
        settles(before, heightBeside(a, b, t - FURTHER, a[2], function), a[2])
            && settles(after, heightBeside(a, b, t + FURTHER, b[2], function), b[2]));
  }

  private static double heightBeside(double[] a, double[] b, double t, double atSample,
      DoubleBinaryOperator function) {
    if (t <= 0.0 || t >= 1.0) {
      return atSample;
    }
    final double z =
        function.applyAsDouble(a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]));
    return Double.isFinite(z) ? z : atSample;
  }

  /** Whether the values tend to the one beside the curve; at a pole they don't. */
  private static boolean settles(double beside, double further, double atSample) {
    return Math.abs(beside - further) <= Math.abs(further - atSample)
        + 1.0e-3 * Math.abs(atSample);
  }
}
