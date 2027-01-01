package org.matheclipse.core.builtin.graphics3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.MarchingCubesTables;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Surfaces of a function of three variables sampled on a grid: the samples, and the triangles of
 * a level surface through them, extracted with marching cubes. Used by <code>ContourPlot3D</code>
 * for its contour surfaces and by <code>RegionPlot3D</code> for the surface of a solid.
 */
public final class MarchingCubes {

  private MarchingCubes() {}

  /**
   * Sample the function on a regular grid of <code>points</code> samples per axis, through the
   * compiled numeric path.
   *
   * @return the samples, <code>NaN</code> where the function has no value or the region function
   *         rejects the point, or <code>null</code> if the function cannot be evaluated numerically
   */
  public static double[][][] sample(IExpr expr, ISymbol[] vars, double[] min, double[] max,
      IExpr monitor, int points, EvalEngine engine, RegionFunctionFilter region) {
    final MultiVariateNumerical function;
    try {
      function = new MultiVariateNumerical(expr, F.List(vars[0], vars[1], vars[2]));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
    return sample(function::value, min, max, monitor, points, engine, region);
  }

  /** The samples of any <code>function</code> of the points of space, as above. */
  static double[][][] sample(ToDoubleFunction<double[]> function, double[] min, double[] max,
      IExpr monitor, int points, EvalEngine engine, RegionFunctionFilter region) {
    double[] step = new double[3];
    for (int i = 0; i < 3; i++) {
      step[i] = (max[i] - min[i]) / (points - 1);
    }
    double[][][] grid = new double[points][points][points];
    double[] at = new double[3];
    for (int i = 0; i < points; i++) {
      // the last sample lies on the end of the range, also where the steps are rounded
      at[0] = i == points - 1 ? max[0] : min[0] + i * step[0];
      for (int j = 0; j < points; j++) {
        engine.checkTimeLimit();
        at[1] = j == points - 1 ? max[1] : min[1] + j * step[1];
        for (int k = 0; k < points; k++) {
          at[2] = k == points - 1 ? max[2] : min[2] + k * step[2];
          Plot3DTools.monitor(monitor, engine);
          double value = function.applyAsDouble(at);
          if (!Double.isFinite(value)
              || (region != null && !region.accepts(at[0], at[1], at[2], value))) {
            // a sample the region rejects is treated as one the function has no value at, and
            // marchingCubes leaves out every cube that touches it
            value = Double.NaN;
          }
          grid[i][j][k] = value;
        }
      }
    }
    return grid;
  }

  /**
   * The surface where the samples of a regular grid from <code>min</code> to <code>max</code>
   * take the value <code>contour</code>, added to <code>builder</code> as triangles.
   */
  public static void marchingCubes(GraphicsComplexBuilder builder, double[][][] grid,
      double contour, double[] min, double[] max, int points) {
    double[][] axis = new double[3][points];
    for (int c = 0; c < 3; c++) {
      double step = (max[c] - min[c]) / (points - 1);
      for (int i = 0; i < points; i++) {
        axis[c][i] = min[c] + i * step;
      }
    }
    marchingCubes(builder, grid, contour, axis);
  }

  /**
   * Marching cubes over a grid whose sample coordinates are given per axis,
   * <code>axis[c].length</code> samples along axis <code>c</code>. The distance between the second
   * and the third sample is the step of the gradients, so a first and a last layer of zero width -
   * which <code>RegionPlot3D</code> lays on the faces of the box to close its surfaces - is allowed.
   */
  public static void marchingCubes(GraphicsComplexBuilder builder, double[][][] grid,
      double contour, double[][] axis) {
    marchingCubes(builder, grid, contour, axis, null, false);
  }

  /**
   * Marching cubes as above; the crossing of an edge which the samples at its ends place badly - at
   * a jump, or where the function has no value at one end - is looked for with more samples.
   *
   * @param function the sampled function, or <code>null</code> to interpolate the samples only
   * @param solid whether the surface bounds the solid where the samples are below
   *        <code>contour</code>: its faces and normals then point out of that part, not into it
   */
  static void marchingCubes(GraphicsComplexBuilder builder, double[][][] grid, double contour,
      double[][] axis, ToDoubleFunction<double[]> function, boolean solid) {
    final double side = solid ? -1.0 : 1.0;
    final Map<List<Double>, Double> crossings = function == null ? null : new HashMap<>();
    double[] step = new double[3];
    for (int c = 0; c < 3; c++) {
      step[c] = axis[c].length > 2 ? axis[c][2] - axis[c][1] : axis[c][1] - axis[c][0];
    }

    for (int i = 0; i < axis[0].length - 1; i++) {
      for (int j = 0; j < axis[1].length - 1; j++) {
        for (int k = 0; k < axis[2].length - 1; k++) {
          double[] corner = {grid[i][j][k], grid[i + 1][j][k], grid[i + 1][j + 1][k],
              grid[i][j + 1][k], grid[i][j][k + 1], grid[i + 1][j][k + 1],
              grid[i + 1][j + 1][k + 1], grid[i][j + 1][k + 1]};
          boolean defined = true;
          for (double value : corner) {
            if (Double.isNaN(value)) {
              defined = false;
              break;
            }
          }
          if (!defined) {
            continue;
          }

          int cubeIndex = 0;
          for (int c = 0; c < 8; c++) {
            if (corner[c] < contour) {
              cubeIndex |= 1 << c;
            }
          }
          if (cubeIndex == 0 && !solid) {
            cubeIndex = contourOnBox(corner, contour, i, j, k, axis);
          }
          if (cubeIndex == 0 || cubeIndex == 255) {
            continue;
          }

          int[] edges = MarchingCubesTables.getTriangles(cubeIndex);
          for (int e = 0; e + 2 < edges.length; e += 3) {
            if (edges[e] == -1) {
              break;
            }
            double[][] corners = new double[3][];
            for (int v = 0; v < 3; v++) {
              corners[v] = interpolateEdge(contour, corner, edges[e + v], i, j, k, axis[0], axis[1],
                  axis[2], grid, step[0], step[1], step[2], function, crossings, solid);
            }
            // a flat side of a solid on the box meets the rest of the surface in a sharp edge
            final int part = solid ? boxSide(corners, axis) : 0;
            int[] face = new int[3];
            for (int v = 0; v < 3; v++) {
              final double[] at = corners[v];
              final double[] normal;
              if (part == 0) {
                normal = new double[] {side * at[3], side * at[4], side * at[5]};
              } else {
                normal = new double[3];
                normal[(part - 1) / 2] = (part & 1) == 1 ? -1.0 : 1.0;
              }
              face[v] = builder.addVertex(part, at[0], at[1], at[2], normal, null);
            }
            // A crossing that lands exactly on a grid corner is shared by the edges meeting
            // there, so two corners of the triangle weld to one vertex and it covers no area.
            // Keeping it would only give the renderer a degenerate normal to work with.
            if (face[0] == face[1] || face[1] == face[2] || face[0] == face[2]) {
              continue;
            }
            // The table winds each triangle so that its front face points into the part below the
            // contour, which is the direction the normals point in too. They have to agree: where
            // they do not, the renderer treats every visible fragment as a back face, flips the
            // normal it was given, and the surface comes out unlit.
            if (solid) {
              builder.addPolygon(face[0], face[2], face[1]);
            } else {
              builder.addPolygon(face[0], face[1], face[2]);
            }
          }
        }
      }
    }
  }

  /**
   * The side of the box which a triangle lies on: <code>1</code> and <code>2</code> for the lower
   * and the upper end of the first axis, <code>3</code> to <code>6</code> for the other axes, or
   * <code>0</code> for a triangle inside the box.
   */
  private static int boxSide(double[][] corners, double[][] axis) {
    for (int c = 0; c < 3; c++) {
      final double low = axis[c][0];
      final double high = axis[c][axis[c].length - 1];
      if (corners[0][c] == low && corners[1][c] == low && corners[2][c] == low) {
        return 2 * c + 1;
      }
      if (corners[0][c] == high && corners[1][c] == high && corners[2][c] == high) {
        return 2 * c + 2;
      }
    }
    return 0;
  }

  /**
   * The corners of a cell which has no sample below <code>contour</code>, but lies with one side on
   * the box and has the value <code>contour</code> at all corners of this side: these corners count
   * as below, so that a surface which covers a side of the box is drawn.
   *
   * @return the corners as bits, or <code>0</code>
   */
  private static int contourOnBox(double[] corner, double contour, int i, int j, int k,
      double[][] axis) {
    int[] cell = {i, j, k};
    for (int c = 0; c < 3; c++) {
      for (int end = 0; end <= 1; end++) {
        if (cell[c] != (end == 0 ? 0 : axis[c].length - 2)) {
          continue;
        }
        int side = 0;
        boolean onSide = true;
        for (int v = 0; v < 8 && onSide; v++) {
          if (MarchingCubesTables.VERTEX_OFFSETS[v][c] == end) {
            onSide = corner[v] == contour;
            side |= 1 << v;
          } else {
            onSide = corner[v] > contour;
          }
        }
        if (onSide) {
          return side;
        }
      }
    }
    return 0;
  }

  /**
   * Where the surface crosses one edge of a cell, and the surface normal there.
   *
   * <p>
   * The normal comes from the gradient of the sampled field rather than from the triangle, which is
   * what lets a coarse grid still shade as a smooth surface.
   */
  private static double[] interpolateEdge(double target, double[] val, int edge, int i, int j,
      int k, double[] xVals, double[] yVals, double[] zVals, double[][][] grid, double dx,
      double dy, double dz, ToDoubleFunction<double[]> function,
      Map<List<Double>, Double> crossings, boolean solid) {
    // the same numbering the triangle table is written against, taken from it rather than
    // repeated here, because a private copy that drifts from the table shreds the surface
    int[][] edgeToVertices = MarchingCubesTables.EDGE_VERTICES;
    int[][] vertexOffsets = MarchingCubesTables.VERTEX_OFFSETS;

    int v1 = edgeToVertices[edge][0];
    int v2 = edgeToVertices[edge][1];
    double value1 = val[v1];
    double value2 = val[v2];
    double t = Math.abs(value2 - value1) < 1e-12 ? 0.5 : (target - value1) / (value2 - value1);
    t = Math.max(0.0, Math.min(1.0, t));

    int[] o1 = vertexOffsets[v1];
    int[] o2 = vertexOffsets[v2];
    double x1 = xVals[i + o1[0]];
    double y1 = yVals[j + o1[1]];
    double z1 = zVals[k + o1[2]];
    double x2 = xVals[i + o2[0]];
    double y2 = yVals[j + o2[1]];
    double z2 = zVals[k + o2[2]];
    if (function != null && (x1 != x2 || y1 != y2 || z1 != z2)) {
      // the cubes around an edge may go along it either way, and have to agree on the point
      boolean swap = x1 > x2 || (x1 == x2 && (y1 > y2 || (y1 == y2 && z1 > z2)));
      double[] from = swap ? new double[] {x2, y2, z2} : new double[] {x1, y1, z1};
      double[] to = swap ? new double[] {x1, y1, z1} : new double[] {x2, y2, z2};
      final double start = swap ? 1.0 - t : t;
      final double fromValue = (swap ? value2 : value1) - target;
      final double toValue = (swap ? value1 : value2) - target;
      double at = crossings.computeIfAbsent(
          List.of(from[0], from[1], from[2], to[0], to[1], to[2]),
          key -> crossing(function, target, from, to, fromValue, toValue, start));
      t = swap ? 1.0 - at : at;
    }

    double[] n1 = gradient(grid, i + o1[0], j + o1[1], k + o1[2], dx, dy, dz, solid);
    double[] n2 = gradient(grid, i + o2[0], j + o2[1], k + o2[2], dx, dy, dz, solid);
    // At the rim of a flat side of a solid the sample inside may belong to the flat side; the one
    // outside belongs to the surface which ends there.
    final double weight = solid && (isEnd(x1, x2, xVals) || isEnd(y1, y2, yVals)
        || isEnd(z1, z2, zVals)) ? (value1 < target ? 1.0 : 0.0) : t;
    double nx = n1[0] + weight * (n2[0] - n1[0]);
    double ny = n1[1] + weight * (n2[1] - n1[1]);
    double nz = n1[2] + weight * (n2[2] - n1[2]);
    double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
    if (length > 1e-12) {
      // the field grows inwards, so the outward normal is the negated gradient
      nx = -nx / length;
      ny = -ny / length;
      nz = -nz / length;
    } else {
      nx = 0;
      ny = 0;
      nz = 1;
    }
    return new double[] {x1 + t * (x2 - x1), y1 + t * (y2 - y1), z1 + t * (z2 - z1), nx, ny, nz};
  }

  /** Whether both coordinates are the same end of an <code>axis</code>. */
  private static boolean isEnd(double first, double second, double[] axis) {
    return first == second && (first == axis[0] || first == axis[axis.length - 1]);
  }

  /**
   * Where <code>function</code> crosses <code>target</code> between <code>from</code> and
   * <code>to</code>, as a part of the way. The interpolated position <code>start</code> is kept if
   * the function is about as small there as a smooth one has to be; otherwise the edge is searched,
   * by turns with a secant for a function which bends and by halves for one which jumps.
   */
  private static double crossing(ToDoubleFunction<double[]> function, double target, double[] from,
      double[] to, double fromValue, double toValue, double start) {
    final double small = CROSSING_TOLERANCE * Math.min(Math.abs(fromValue), Math.abs(toValue));
    final boolean fromBelow = fromValue < 0.0;
    double low = 0.0;
    double high = 1.0;
    double lowValue = fromValue;
    double highValue = toValue;
    double at = start;
    for (int n = 0; n < CROSSING_STEPS; n++) {
      double there = function.applyAsDouble(between(from, to, at)) - target;
      if (Math.abs(there) <= small) {
        return at;
      }
      // a point without a value is not below
      if (there < 0.0 == fromBelow) {
        low = at;
        lowValue = there;
      } else {
        high = at;
        highValue = there;
      }
      at = 0.5 * (low + high);
      if ((n & 1) == 1) {
        double secant = low + (high - low) * lowValue / (lowValue - highValue);
        if (secant > low && secant < high) {
          at = secant;
        }
      }
    }
    return 0.5 * (low + high);
  }

  /** The part of the smaller sample which the function may still have at a crossing. */
  private static final double CROSSING_TOLERANCE = 0.02;

  /** How often an edge is divided at most to find a crossing. */
  private static final int CROSSING_STEPS = 24;

  private static double[] between(double[] from, double[] to, double t) {
    return new double[] {from[0] + t * (to[0] - from[0]), from[1] + t * (to[1] - from[1]),
        from[2] + t * (to[2] - from[2])};
  }

  /**
   * A central difference gradient of the sampled field, one sided at the edges of the grid. The
   * outermost layer around a <code>solid</code> only closes its surface and has no samples.
   */
  private static double[] gradient(double[][][] grid, int i, int j, int k, double dx, double dy,
      double dz, boolean solid) {
    final int layer = solid ? 1 : 0;
    double gx = difference(value(grid, i + 1, j, k, layer), value(grid, i - 1, j, k, layer),
        value(grid, i, j, k, layer), dx);
    double gy = difference(value(grid, i, j + 1, k, layer), value(grid, i, j - 1, k, layer),
        value(grid, i, j, k, layer), dy);
    double gz = difference(value(grid, i, j, k + 1, layer), value(grid, i, j, k - 1, layer),
        value(grid, i, j, k, layer), dz);
    return new double[] {gx, gy, gz};
  }

  private static double value(double[][][] grid, int i, int j, int k, int layer) {
    if (i < layer || j < layer || k < layer || i >= grid.length - layer
        || j >= grid[i].length - layer || k >= grid[i][j].length - layer) {
      return Double.NaN;
    }
    return grid[i][j][k];
  }

  private static double difference(double forward, double backward, double center, double step) {
    if (Double.isFinite(forward) && Double.isFinite(backward)) {
      return (forward - backward) / (2 * step);
    }
    if (Double.isFinite(forward) && Double.isFinite(center)) {
      return (forward - center) / step;
    }
    if (Double.isFinite(backward) && Double.isFinite(center)) {
      return (center - backward) / step;
    }
    return 0.0;
  }
}
