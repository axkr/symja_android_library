package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.ToIntBiFunction;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;

/**
 * The jumps of a sampled surface: the grid lines on which the function is discontinuous, and the
 * two points of the surface next to the jump on each of them.
 *
 * <p>
 * The surface is left open along a jump instead of being stitched across it. The cells which a jump
 * runs through are drawn sheet by sheet, each sheet up to where the jump really is, so the two lips
 * of the cut are as smooth as the cut is.
 */
final class SurfaceJumps {

  /** How often a grid line is halved to place the jump on it. */
  private static final int ITERATIONS = 14;

  /** From this step on the surface on either side of a jump has to stay where it is. */
  private static final int SETTLED_AFTER = 8;

  /** The smallest jump which opens a parametric surface, as a part of the size of the surface. */
  private static final double SMALLEST_JUMP = 0.005;

  /**
   * A jump on a grid line.
   *
   * @param before the point of the surface next to the jump, on the side of the lower grid index
   * @param after the point next to it on the other side
   * @param lo the last position on the line, from <code>0</code> to <code>1</code>, found before
   *        the jump
   * @param hi the first position found behind it
   * @param settled whether the surface tends to a point on both sides: it does not at a pole or if
   *        its values are random
   */
  record Jump(double[] before, double[] after, double lo, double hi, boolean settled) {
  }

  /** The jump between sample <code>(i, j)</code> and <code>(i + 1, j)</code>, or null. */
  private final Jump[][] alongU;
  /** The jump between sample <code>(i, j)</code> and <code>(i, j + 1)</code>, or null. */
  private final Jump[][] alongV;
  /** The lips of the cuts as pairs of vertex numbers. */
  private final IASTAppendable rim = F.ListAlloc();

  SurfaceJumps(int rows, int cols) {
    this.alongU = new Jump[rows][cols];
    this.alongV = new Jump[rows][cols];
  }

  /**
   * Find the jumps of a surface over two parameters.
   *
   * <p>
   * Only a grid line on which the samples bend away from those on either side of it is looked at
   * more closely, so a smooth surface costs nothing. The line is halved, and if the gap between the
   * two halves stays open there is a jump. A jump at the very end of a parameter range is not
   * inside it: there the surface ends with the value it tends to, which is put into the grid.
   *
   * @param grid the samples, <code>null</code> where there is none
   * @param unmasked the samples before a region was cut out of them, or <code>null</code>; the
   *        jumps outside the region are found as well, as they end at its edge
   * @param sampler the surface
   * @return <code>null</code> if there is no jump
   */
  static SurfaceJumps detect(double[][][] grid, double[][][] unmasked,
      Plot3DTools.SurfaceSampler sampler, double u0, double uStep, double v0, double vStep) {
    final int rows = grid.length;
    final int cols = grid[0].length;
    final double[] box = Plot3DTools.extentOf(grid);
    final double smallest = SMALLEST_JUMP * Math.sqrt(square(box[1] - box[0])
        + square(box[3] - box[2]) + square(box[5] - box[4]));
    if (!(smallest > 0.0) || !Double.isFinite(smallest)) {
      return null;
    }
    final double[][][] samples = unmasked == null ? grid : unmasked;
    final SurfaceJumps jumps = new SurfaceJumps(rows, cols);
    boolean any = false;
    for (int d = 0; d < 2; d++) {
      final int di = 1 - d;
      final int dj = d;
      final Jump[][] found = d == 0 ? jumps.alongU : jumps.alongV;
      for (int i = 0; i + di < rows; i++) {
        for (int j = 0; j + dj < cols; j++) {
          final double[] a = samples[i][j];
          final double[] b = samples[i + di][j + dj];
          if (a == null || b == null || !bends(at(samples, i - di, j - dj), a, b, smallest)
              || !bends(a, b, at(samples, i + 2 * di, j + 2 * dj), smallest)) {
            continue;
          }
          final double u = u0 + i * uStep;
          final double v = v0 + j * vStep;
          final Jump jump =
              locate(t -> sampler.point(u + t * di * uStep, v + t * dj * vStep), a, b, smallest);
          if (jump != null && jump.settled) {
            found[i][j] = jump;
            any = true;
          }
        }
      }
    }
    if (!any) {
      return null;
    }
    jumps.trimEnds(grid, unmasked);
    return jumps;
  }

  /** Whether three neighbours on a grid line are far from evenly spaced; true at its ends. */
  private static boolean bends(double[] p, double[] q, double[] r, double smallest) {
    if (p == null || q == null || r == null) {
      return true;
    }
    return square(p[0] - 2.0 * q[0] + r[0]) + square(p[1] - 2.0 * q[1] + r[1])
        + square(p[2] - 2.0 * q[2] + r[2]) > square(smallest);
  }

  private static double[] at(double[][][] grid, int i, int j) {
    return i < 0 || j < 0 || i >= grid.length || j >= grid[0].length ? null : grid[i][j];
  }

  private static double square(double x) {
    return x * x;
  }

  private static double distance(double[] p, double[] q) {
    return Math.sqrt(square(p[0] - q[0]) + square(p[1] - q[1]) + square(p[2] - q[2]));
  }

  /**
   * Place the jump between two samples by halving the line: a trial point belongs to the end which
   * it is nearer to.
   *
   * @param line the surface at a position from <code>0</code> to <code>1</code> on the line, or
   *        <code>null</code> where it has no value
   * @param smallest give up if the gap gets smaller than this
   * @return <code>null</code> if the gap closes
   */
  static Jump locate(DoubleFunction<double[]> line, double[] a, double[] b, double smallest) {
    double lo = 0.0;
    double hi = 1.0;
    double drift = 0.0;
    boolean complete = true;
    for (int k = 0; k < ITERATIONS; k++) {
      final double mid = (lo + hi) / 2.0;
      final double[] point = line.apply(mid);
      if (point == null) {
        complete = false;
        break;
      }
      final double toA = distance(point, a);
      final double toB = distance(point, b);
      if (k >= SETTLED_AFTER) {
        drift += Math.min(toA, toB);
      }
      if (toA <= toB) {
        lo = mid;
        a = point;
      } else {
        hi = mid;
        b = point;
      }
      if (distance(a, b) < smallest) {
        return null;
      }
    }
    return new Jump(a, b, lo, hi, complete && drift <= 0.25 * distance(a, b));
  }

  /**
   * Move the samples behind a jump at the very end of a range to the side of the surface, and
   * forget the jump.
   *
   * @param unmasked a second grid to change, or <code>null</code>
   */
  void trimEnds(double[][][] grid, double[][][] unmasked) {
    final int rows = grid.length;
    final int cols = grid[0].length;
    trimEnd(grid, unmasked, 0, 0, 0, 1);
    trimEnd(grid, unmasked, 0, cols - 1, 0, -1);
    trimEnd(grid, unmasked, 0, 0, 1, 0);
    trimEnd(grid, unmasked, rows - 1, 0, -1, 0);
  }

  /**
   * As {@link #trimEnds} for one end of a range: the line of samples through <code>(i0, j0)</code>
   * whose neighbours inside the surface are <code>(di, dj)</code> away. A sample goes to the other
   * side only together with the samples of the line it is connected to. Where the jump just touches
   * the end of the range it stays a jump.
   */
  private void trimEnd(double[][][] grid, double[][][] unmasked, int i0, int j0, int di, int dj) {
    final int length = di == 0 ? grid.length : grid[0].length;
    if ((di == 0 ? grid[0].length : grid.length) < 2) {
      return;
    }
    final int si = Math.abs(dj);
    final int sj = Math.abs(di);
    final boolean[] behind = new boolean[length];
    for (int k = 0; k < length; k++) {
      final Jump jump = jumpBetween(i0 + k * si, j0 + k * sj, di, dj);
      behind[k] = jump != null && (di + dj > 0 ? jump.lo == 0.0 : jump.hi == 1.0);
    }
    for (int k = 1; k < length; k++) {
      behind[k] &= behind[k - 1] || jumpBetween(i0 + k * si, j0 + k * sj, -si, -sj) != null;
    }
    for (int k = length - 2; k >= 0; k--) {
      behind[k] &= behind[k + 1] || jumpBetween(i0 + k * si, j0 + k * sj, si, sj) != null;
    }
    for (int k = 0; k < length; k++) {
      if (behind[k]) {
        final int i = i0 + k * si;
        final int j = j0 + k * sj;
        replace(grid, unmasked, i, j, lip(i + di, j + dj, -di, -dj));
        if (di != 0) {
          alongU[Math.min(i, i + di)][j] = null;
        } else {
          alongV[i][Math.min(j, j + dj)] = null;
        }
      }
    }
  }

  private static void replace(double[][][] grid, double[][][] unmasked, int i, int j,
      double[] point) {
    if (grid[i][j] != null) {
      grid[i][j] = point;
    }
    if (unmasked != null) {
      unmasked[i][j] = point;
    }
  }

  /** The jump between sample <code>(i, j)</code> and <code>(i + 1, j)</code>, or null. */
  Jump alongU(int i, int j) {
    return alongU[i][j];
  }

  /** The jump between sample <code>(i, j)</code> and <code>(i, j + 1)</code>, or null. */
  Jump alongV(int i, int j) {
    return alongV[i][j];
  }

  void setAlongU(int i, int j, Jump jump) {
    alongU[i][j] = jump;
  }

  void setAlongV(int i, int j, Jump jump) {
    alongV[i][j] = jump;
  }

  /**
   * The point of the surface at the jump between sample <code>(i, j)</code> and its neighbour
   * <code>(i + di, j + dj)</code>, on the side of <code>(i, j)</code>; <code>null</code> without a
   * jump.
   */
  double[] lip(int i, int j, int di, int dj) {
    final Jump jump = jumpBetween(i, j, di, dj);
    return jump == null ? null : di + dj > 0 ? jump.before : jump.after;
  }

  /** The jump between a sample and its neighbour, or null. */
  private Jump jumpBetween(int i, int j, int di, int dj) {
    final int li = Math.min(i, i + di);
    final int lj = Math.min(j, j + dj);
    if (li < 0 || lj < 0 || li >= alongU.length || lj >= alongU[0].length) {
      return null;
    }
    return di != 0 ? alongU[li][lj] : alongV[li][lj];
  }

  /** Whether a jump crosses a side of the cell with the lower corner <code>(i, j)</code>. */
  boolean opens(int i, int j) {
    return i + 1 < alongU.length && j + 1 < alongU[0].length && (alongU[i][j] != null
        || alongV[i + 1][j] != null || alongU[i][j + 1] != null || alongV[i][j] != null);
  }

  /** The lips of the cells drawn with {@link #drawCell}, as pairs of vertex numbers. */
  IAST rim() {
    return rim;
  }

  /**
   * Draw the cell with the lower corner <code>(i, j)</code>: the polygons its corners fall into
   * once the crossed sides are taken away, each closed along the jump by the two points that bound
   * it. A cell without a jump is drawn whole.
   *
   * @param whole the samples; nothing is drawn if a corner is missing
   * @param vertices the vertex number of a point, given the normal of the polygon it belongs to
   */
  void drawCell(int i, int j, double[][][] whole, ToIntBiFunction<double[], double[]> vertices,
      Plot3DTools.CellFaces faces) {
    final double[][] corner = {whole[i][j], whole[i + 1][j], whole[i + 1][j + 1], whole[i][j + 1]};
    for (double[] p : corner) {
      if (p == null) {
        return;
      }
    }
    // the sides of the cell in the order its corners are walked; the last two run backwards
    final Jump[] jump = {alongU[i][j], alongV[i + 1][j], alongU[i][j + 1], alongV[i][j]};
    int count = 0;
    int first = -1;
    for (int k = 3; k >= 0; k--) {
      if (jump[k] != null) {
        count++;
        first = k;
      }
    }
    final Outline outline = new Outline(i, j, vertices, faces);
    if (count == 0) {
      for (int k = 0; k < 4; k++) {
        outline.add(corner[k], k);
      }
      outline.close(false);
      return;
    }
    if (count == 1) {
      // the cut ends inside the cell: it is opened along the crossed side only, and split at the
      // middle of the side opposite so that neither half spans the jump
      final int a = (first + 2) % 4;
      final int b = (first + 3) % 4;
      final double[] middle = {(corner[a][0] + corner[b][0]) / 2.0,
          (corner[a][1] + corner[b][1]) / 2.0, (corner[a][2] + corner[b][2]) / 2.0};
      outline.addSide(jump[first], first, false);
      outline.add(corner[(first + 1) % 4], (first + 1) % 4);
      outline.add(corner[a], a);
      outline.add(middle, a + 0.5);
      outline.close(false);
      outline.add(middle, a + 0.5);
      outline.add(corner[b], b);
      outline.add(corner[first], first);
      outline.addSide(jump[first], first, true);
      outline.close(false);
      return;
    }
    for (int s = 0; s < 4; s++) {
      if (jump[s] == null) {
        continue;
      }
      // the corners after side s, up to the next side the jump crosses
      outline.addSide(jump[s], s, false);
      int k = (s + 1) % 4;
      outline.add(corner[k], k);
      while (jump[k] == null) {
        k = (k + 1) % 4;
        outline.add(corner[k], k);
      }
      outline.addSide(jump[k], k, true);
      outline.close(true);
    }
  }

  /** Collects the corners of one polygon of a cell. */
  private final class Outline {
    private final int i;
    private final int j;
    private final ToIntBiFunction<double[], double[]> vertices;
    private final Plot3DTools.CellFaces faces;
    private final List<double[]> points = new ArrayList<>(6);
    private final List<Double> positions = new ArrayList<>(6);

    Outline(int i, int j, ToIntBiFunction<double[], double[]> vertices,
        Plot3DTools.CellFaces faces) {
      this.i = i;
      this.j = j;
      this.vertices = vertices;
      this.faces = faces;
    }

    void add(double[] point, double position) {
      points.add(point);
      positions.add(position);
    }

    /** The surface at a jump on side <code>s</code>, next to the corner the side starts at or not. */
    void addSide(Jump jump, int s, boolean atStart) {
      final boolean forward = s < 2;
      final double t = Math.min((jump.lo + jump.hi) / 2.0, 1.0 - 1.0e-9);
      add(atStart == forward ? jump.before : jump.after, s + (forward ? t : 1.0 - t));
    }

    /**
     * Draw the polygon.
     *
     * @param endsOnCut whether the line from its last point to the first one runs along the jump
     */
    void close(boolean endsOnCut) {
      final double[] normal = normal();
      final int n = points.size();
      final int[] face = new int[n];
      final double[] where = new double[n];
      int count = 0;
      int vertex = 0;
      int start = 0;
      for (int k = 0; k < n; k++) {
        vertex = vertices.applyAsInt(points.get(k), normal);
        if (k == 0) {
          start = vertex;
        }
        if (count == 0 || (face[count - 1] != vertex && face[0] != vertex)) {
          face[count] = vertex;
          where[count++] = positions.get(k);
        }
      }
      if (count >= 3) {
        faces.add(i, j, Arrays.copyOf(face, count), Arrays.copyOf(where, count));
      }
      if (endsOnCut && vertex != start) {
        rim.append(F.List(F.ZZ(vertex), F.ZZ(start)));
      }
      points.clear();
      positions.clear();
    }

    /** Newell's normal of the polygon, or <code>null</code> if it has no area. */
    private double[] normal() {
      double nx = 0.0;
      double ny = 0.0;
      double nz = 0.0;
      for (int k = 0; k < points.size(); k++) {
        final double[] p = points.get(k);
        final double[] q = points.get((k + 1) % points.size());
        nx += (p[1] - q[1]) * (p[2] + q[2]);
        ny += (p[2] - q[2]) * (p[0] + q[0]);
        nz += (p[0] - q[0]) * (p[1] + q[1]);
      }
      final double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
      return length > 1e-12 ? new double[] {nx / length, ny / length, nz / length} : null;
    }
  }
}
