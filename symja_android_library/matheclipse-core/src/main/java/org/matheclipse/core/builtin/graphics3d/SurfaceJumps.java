package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.DoubleFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.matheclipse.core.graphics.RegionClip;
import org.matheclipse.core.graphics.webgl.PrimitiveCollector3D;
import org.matheclipse.core.eval.EvalEngine;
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
  /** The surface at a place in the grid. */
  private final GridSurface surface;
  /** Where two curves meet on which the surface is opened, by the cell; <code>null</code> if none do. */
  private double[][][] meetings = null;

  /**
   * A surface over two parameters without a jump so far.
   *
   * @param region whether only a part of the surface is drawn
   */
  SurfaceJumps(int rows, int cols, Plot3DTools.SurfaceSampler sampler, double u0, double uStep,
      double v0, double vStep, boolean region) {
    this(rows, cols, new GridSurface(sampler, u0, uStep, v0, vStep, region, 0.0));
  }

  private SurfaceJumps(int rows, int cols, GridSurface surface) {
    this.alongU = new Jump[rows][cols];
    this.alongV = new Jump[rows][cols];
    this.surface = surface;
  }

  /**
   * A surface over two parameters at a place in its grid, where whole numbers are the samples.
   *
   * @param region whether only a part of the surface is drawn
   * @param smallest the smallest jump which opens the surface
   */
  private record GridSurface(Plot3DTools.SurfaceSampler sampler, double u0, double uStep,
      double v0, double vStep, boolean region, double smallest) {

    double[] point(double i, double j) {
      return sampler.point(u0 + i * uStep, v0 + j * vStep);
    }

    /** Whether the point at a place is drawn. */
    boolean inside(double[] point, double i, double j) {
      return !region || sampler.inside(point, u0 + i * uStep, v0 + j * vStep);
    }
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
    final SurfaceJumps jumps = new SurfaceJumps(rows, cols,
        new GridSurface(sampler, u0, uStep, v0, vStep, unmasked != null, smallest));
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

  /**
   * Open a surface at the poles between two samples which both lie in the visible range. The surface
   * ends at the range on both sides, as it does at a jump.
   *
   * @param jumps the jumps of the surface, or <code>null</code> if it has none
   * @param usual the range outside of which a sample lies at a pole
   * @param visible the visible range
   * @return <code>null</code> if there are neither jumps nor such poles
   */
  static SurfaceJumps openPoles(SurfaceJumps jumps, double[][][] grid, double[][][] unmasked,
      Plot3DTools.SurfaceSampler sampler, double u0, double uStep, double v0, double vStep,
      double[] usual, double[] visible) {
    final double[][][] samples = unmasked == null ? grid : unmasked;
    final int rows = samples.length;
    final int cols = samples[0].length;
    final SurfaceJumps result = jumps != null ? jumps
        : new SurfaceJumps(rows, cols,
            new GridSurface(sampler, u0, uStep, v0, vStep, unmasked != null, 0.0));
    boolean any = jumps != null;
    for (int d = 0; d < 2; d++) {
      final int di = 1 - d;
      final int dj = d;
      final Jump[][] found = d == 0 ? result.alongU : result.alongV;
      for (int i = 0; i + di < rows; i++) {
        EvalEngine.get().checkTimeLimit();
        for (int j = 0; j + dj < cols; j++) {
          final double[] a = samples[i][j];
          final double[] b = samples[i + di][j + dj];
          if (a == null || b == null || found[i][j] != null || !VisibleRange.contains(visible, a)
              || !VisibleRange.contains(visible, b)
              || VisibleRange.contains(usual, a) && VisibleRange.contains(usual, b)) {
            continue;
          }
          final int row = i;
          final int col = j;
          found[i][j] =
              poleBetween(t -> result.surface.point(row + t * di, col + t * dj), a, b, usual,
                  visible);
          any |= found[i][j] != null;
        }
      }
    }
    return any ? result : null;
  }

  /** The ends of the visible surface on a line which leaves the range between two samples. */
  private static Jump poleBetween(DoubleFunction<double[]> line, double[] a, double[] b,
      double[] usual, double[] visible) {
    for (int axis = 0; axis < 3; axis++) {
      if (VisibleRange.excess(usual, a, axis) <= 0.0
          && VisibleRange.excess(usual, b, axis) <= 0.0) {
        continue;
      }
      for (int end = 0; end < 2; end++) {
        final double top = topOutside(line, end, end == 0 ? a : b, visible, axis);
        if (!Double.isNaN(top)) {
          return openedAt(line, top, a, b, visible);
        }
      }
    }
    return null;
  }

  /**
   * Climb on a line from one of its ends to where a coordinate is farther away, until it is outside
   * the range.
   *
   * @return the position outside the range, or <code>NaN</code> if none was found
   */
  private static double topOutside(DoubleFunction<double[]> line, double end, double[] atEnd,
      double[] visible, int axis) {
    double top = end;
    double best = VisibleRange.excess(visible, atEnd, axis);
    double h = 0.5;
    for (int k = 0; k < RegionClip.CROSSING_ITERATIONS; k++) {
      double next = top;
      for (double t : new double[] {top - h, top + h}) {
        final double[] p = t < 0.0 || t > 1.0 ? null : line.apply(t);
        final double excess =
            p == null ? Double.NEGATIVE_INFINITY : VisibleRange.excess(visible, p, axis);
        if (excess > best) {
          best = excess;
          next = t;
        }
      }
      if (best > 0.0) {
        return next;
      }
      if (next == top) {
        h /= 2.0;
      }
      top = next;
    }
    return Double.NaN;
  }

  /** The line opened where it is outside the range, which it is at the position <code>top</code>. */
  private static Jump openedAt(DoubleFunction<double[]> line, double top, double[] a, double[] b,
      double[] visible) {
    double lo = 0.0;
    double hi = 1.0;
    double loOut = top;
    double hiOut = top;
    for (int k = 0; k < RegionClip.CROSSING_ITERATIONS; k++) {
      final double[] p = line.apply((lo + loOut) / 2.0);
      if (p != null && VisibleRange.contains(visible, p)) {
        lo = (lo + loOut) / 2.0;
        a = p;
      } else {
        loOut = (lo + loOut) / 2.0;
      }
      final double[] q = line.apply((hi + hiOut) / 2.0);
      if (q != null && VisibleRange.contains(visible, q)) {
        hi = (hi + hiOut) / 2.0;
        b = q;
      } else {
        hiOut = (hi + hiOut) / 2.0;
      }
    }
    return new Jump(a, b, lo, hi, true);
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

  void setAlongU(int i, int j, Jump jump) {
    alongU[i][j] = jump;
  }

  void setAlongV(int i, int j, Jump jump) {
    alongV[i][j] = jump;
  }

  /**
   * Two curves on which the surface is opened meet in the cell with the lower corner
   * <code>(i, j)</code>, at the place <code>(iAt, jAt)</code> in the grid.
   */
  void setMeeting(int i, int j, double iAt, double jAt) {
    if (meetings == null) {
      meetings = new double[alongU.length][alongU[0].length][];
    }
    meetings[i][j] = new double[] {iAt, jAt};
  }

  boolean isEmpty() {
    return all().isEmpty();
  }

  private List<Jump> all() {
    return Stream.of(alongU, alongV).flatMap(Arrays::stream).flatMap(Arrays::stream)
        .filter(Objects::nonNull).toList();
  }

  /** The points next to the jumps at which the surface tends to a point on both sides. */
  List<double[]> settledLips() {
    return all().stream().filter(Jump::settled).flatMap(jump -> Stream.of(jump.before, jump.after))
        .toList();
  }

  /** Change the points next to the jumps. */
  void changeLips(UnaryOperator<double[]> change) {
    for (Jump[][] jumps : new Jump[][][] {alongU, alongV}) {
      for (Jump[] row : jumps) {
        Arrays.setAll(row, j -> row[j] == null ? null
            : new Jump(change.apply(row[j].before), change.apply(row[j].after), row[j].lo,
                row[j].hi, row[j].settled));
      }
    }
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

  /**
   * The point up to which the surface is drawn on the way from sample <code>(i, j)</code> to the jump
   * before its neighbour <code>(i + di, j + dj)</code>: the lip, or the edge of the region if it
   * comes first. <code>null</code> without a jump.
   */
  OutlinePoint end(double[] sample, int i, int j, int di, int dj) {
    final Jump jump = jumpBetween(i, j, di, dj);
    if (jump == null) {
      return null;
    }
    final double t = di + dj > 0 ? jump.lo : 1.0 - jump.hi;
    final OutlinePoint lip =
        new OutlinePoint(lip(i, j, di, dj), 0.0, i + t * di, j + t * dj, 0);
    return surface.inside(lip.point, lip.i, lip.j) ? lip
        : edgeBetween(new OutlinePoint(sample, 0.0, i, j, 0), lip, true);
  }

  /**
   * The jump between two samples which are both drawn, with the points up to which the surface is
   * drawn next to it; <code>null</code> without a jump.
   */
  Jump drawnBetween(double[] from, double[] to, int i, int j, int di, int dj) {
    final Jump jump = jumpBetween(i, j, di, dj);
    return jump == null ? null
        : new Jump(end(from, i, j, di, dj).point, end(to, i + di, j + dj, -di, -dj).point, jump.lo,
            jump.hi, jump.settled);
  }

  /** The lips of the cells drawn with {@link #drawCell}, as pairs of vertex numbers. */
  IAST rim() {
    return rim;
  }

  /** How far beside the place where two curves meet the surface is looked at. */
  private static final double TOWARDS_A_CORNER = 1.0e-6;

  /** The outline goes on along the jump. */
  private static final int CUT = -1;
  /** The outline goes on through the cell, in which the jump ends. */
  private static final int SPLIT = -2;
  /** The outline goes on along the edge of the region. */
  private static final int EDGE = -3;

  /**
   * A point on the outline of a part of a cell.
   *
   * @param position where it lies on the outline of the cell, see {@link Plot3DTools.CellFaces}
   * @param i its place in the grid, with the sample <code>(i, j)</code> at whole numbers
   * @param side the side of the cell on which the outline goes on to the next point, or how else it
   *        does
   */
  record OutlinePoint(double[] point, double position, double i, double j, int side) {

    /** A point at a position on a side of the cell with the lower corner <code>(i, j)</code>. */
    static OutlinePoint on(double[] point, double position, int i, int j, int side) {
      final int k = (int) position;
      final double t = position - k;
      return new OutlinePoint(point, position, //
          k == 0 ? i + t : k == 1 ? i + 1 : k == 2 ? i + 1 - t : i, //
          k == 0 ? j : k == 1 ? j + t : k == 2 ? j + 1 : j + 1 - t, side);
    }

    private OutlinePoint goingOn(int nextSide) {
      return new OutlinePoint(point, position, i, j, nextSide);
    }
  }

  /** The vertices of a surface. */
  @FunctionalInterface
  interface Vertices {
    /** The number of the vertex at a point, given the normal of the polygon it belongs to. */
    int vertexOf(OutlinePoint point, double[] normal);
  }

  /** One cell of the grid with the jumps on its sides. */
  private final class Cell {
    private final int i;
    private final int j;
    private final double[][] corner;
    /** The sides of the cell in the order its corners are walked; the last two run backwards. */
    private final Jump[] jump;
    private int count = 0;
    private int first = -1;

    /** The corners in the region, and where its edge crosses the sides without a jump. */
    private boolean[] drawn;
    private OutlinePoint[] crossings;

    Cell(int i, int j, double[][][] whole) {
      this.i = i;
      this.j = j;
      this.corner =
          new double[][] {whole[i][j], whole[i + 1][j], whole[i + 1][j + 1], whole[i][j + 1]};
      this.jump = new Jump[] {alongU[i][j], alongV[i + 1][j], alongU[i][j + 1], alongV[i][j]};
      for (int k = 3; k >= 0; k--) {
        if (jump[k] != null) {
          count++;
          first = k;
        }
      }
    }

    boolean isComplete() {
      return corner[0] != null && corner[1] != null && corner[2] != null && corner[3] != null;
    }

    private OutlinePoint corner(int k) {
      return OutlinePoint.on(corner[k % 4], k % 4, i, j, k % 4);
    }

    /** The surface at the jump on side <code>s</code>, next to the corner it starts at or not. */
    private OutlinePoint lip(int s, boolean atStart, int side) {
      final boolean forward = s < 2;
      final boolean before = atStart == forward;
      final double middle = Math.min((jump[s].lo + jump[s].hi) / 2.0, 1.0 - 1.0e-9);
      final double t = before ? jump[s].lo : jump[s].hi;
      return new OutlinePoint(before ? jump[s].before : jump[s].after,
          s + (forward ? middle : 1.0 - middle), s == 1 ? i + 1 : s == 3 ? i : i + t,
          s == 0 ? j : s == 2 ? j + 1 : j + t, side);
    }

    /**
     * The polygons into which the corners fall once the crossed sides are taken away, each closed
     * along the jump by the two points that bound it.
     */
    private List<List<OutlinePoint>> sheets() {
      final List<List<OutlinePoint>> sheets = new ArrayList<>();
      if (count == 0) {
        sheets.add(List.of(corner(0), corner(1), corner(2), corner(3)));
      } else if (count == 1) {
        // the cut ends inside the cell: it is opened along the crossed side only, and split at the
        // middle of the side opposite so that neither half spans the jump
        final int a = (first + 2) % 4;
        final int b = (first + 3) % 4;
        final OutlinePoint middle = OutlinePoint.on(
            PrimitiveCollector3D.along(corner[a], corner[b], 0.5), a + 0.5, i, j, a);
        sheets.add(List.of(lip(first, false, first), corner(first + 1), corner(a),
            middle.goingOn(SPLIT)));
        sheets.add(List.of(middle, corner(b), corner(first), lip(first, true, SPLIT)));
      } else {
        for (int s = 0; s < 4; s++) {
          if (jump[s] == null) {
            continue;
          }
          // the corners after side s, up to the next side the jump crosses
          final List<OutlinePoint> sheet = new ArrayList<>(6);
          sheet.add(lip(s, false, s));
          int k = (s + 1) % 4;
          sheet.add(corner(k));
          while (jump[k] == null) {
            k = (k + 1) % 4;
            sheet.add(corner(k));
          }
          sheet.add(lip(k, true, CUT));
          final OutlinePoint meeting = count == 4 ? meeting(k) : null;
          if (meeting != null) {
            sheet.add(meeting);
          }
          sheets.add(sheet);
        }
      }
      return sheets;
    }

    /** The surface where two curves meet in the cell, on the side of a corner. */
    private OutlinePoint meeting(int k) {
      final double[] at = meetings == null ? null : meetings[i][j];
      if (at == null) {
        return null;
      }
      final OutlinePoint corner = corner(k);
      final double iAt = at[0] + TOWARDS_A_CORNER * (corner.i - at[0]);
      final double jAt = at[1] + TOWARDS_A_CORNER * (corner.j - at[1]);
      final double[] point = surface.point(iAt, jAt);
      return point == null ? null : new OutlinePoint(point, k + 0.5, iAt, jAt, CUT);
    }

    /** The parts of the sheets which lie in the region. */
    private List<List<OutlinePoint>> parts() {
      if (count == 1 && drawn[(first + 2) % 4] != drawn[(first + 3) % 4]) {
        return partsAtEdge();
      }
      final List<List<OutlinePoint>> parts = new ArrayList<>();
      for (List<OutlinePoint> sheet : sheets()) {
        parts.addAll(partsOf(sheet, true));
      }
      return parts;
    }

    /**
     * The two parts of a cell in which a jump runs from one side to the edge of the region, and the
     * jump on this edge is looked for.
     */
    private List<List<OutlinePoint>> partsAtEdge() {
      final List<List<OutlinePoint>> parts =
          partsOf(List.of(lip(first, false, first), corner(first + 1), corner(first + 2),
              corner(first + 3), corner(first), lip(first, true, EDGE)), false);
      if (parts.size() != 2) {
        return parts;
      }
      final List<OutlinePoint> before = parts.get(0);
      final List<OutlinePoint> behind = parts.get(1);
      final OutlinePoint p = before.get(before.size() - 1);
      final OutlinePoint q = behind.get(0);
      final Jump onEdge = locate(
          t -> surface.point(p.i + t * (q.i - p.i), p.j + t * (q.j - p.j)), p.point, q.point,
          surface.smallest);
      if (onEdge != null && !onEdge.settled) {
        // the edge itself is the one of the range at a pole
        return parts;
      }
      // without a jump on the edge it has ended before
      final int next = onEdge == null ? SPLIT : CUT;
      final double[] middle = PrimitiveCollector3D.along(p.point, q.point, 0.5);
      before.add(new OutlinePoint(onEdge == null ? middle : onEdge.before, p.position, p.i, p.j,
          next));
      behind.add(0, new OutlinePoint(onEdge == null ? middle : onEdge.after, q.position, q.i, q.j,
          EDGE));
      behind.set(behind.size() - 1, behind.get(behind.size() - 1).goingOn(next));
      return parts;
    }

    /**
     * The parts of an outline in the region, each with the points where the edge of the region
     * crosses the outline; none if such a point isn't known.
     */
    private List<List<OutlinePoint>> partsOf(List<OutlinePoint> outline, boolean closed) {
      final List<List<OutlinePoint>> parts = new ArrayList<>();
      final int n = outline.size();
      final boolean startsInside = isDrawn(outline.get(0));
      boolean inside = startsInside;
      List<OutlinePoint> part = inside ? new ArrayList<>() : null;
      for (int m = 0; m < n; m++) {
        final OutlinePoint p = outline.get(m);
        if (inside) {
          part.add(p);
        }
        if (m == n - 1 && !closed) {
          break;
        }
        final OutlinePoint q = outline.get((m + 1) % n);
        final boolean next = isDrawn(q);
        if (next != inside) {
          final OutlinePoint crossing = crossing(p, q, inside);
          if (crossing == null) {
            return List.of();
          }
          if (inside) {
            part.add(crossing.goingOn(EDGE));
            parts.add(part);
            part = null;
          } else {
            part = new ArrayList<>();
            part.add(crossing.goingOn(p.side));
          }
        }
        inside = next;
      }
      if (part != null) {
        if (closed && startsInside && !parts.isEmpty()) {
          // the first part begins in the middle of this one
          part.addAll(parts.get(0));
          parts.set(0, part);
        } else {
          parts.add(part);
        }
      }
      return parts;
    }

    private boolean isDrawn(OutlinePoint p) {
      final int k = (int) p.position;
      // a corner, or the middle of a side whose ends are both drawn or both not
      return p.position == k || jump[k] == null ? drawn[k] : surface.inside(p.point, p.i, p.j);
    }

    /** Where the edge of the region crosses the outline between two of its points. */
    private OutlinePoint crossing(OutlinePoint p, OutlinePoint q, boolean leaves) {
      if (p.side >= 0 && jump[p.side] == null) {
        return crossings[p.side];
      }
      final OutlinePoint edge = edgeBetween(leaves ? p : q, leaves ? q : p, p.side >= 0);
      if (p.side < 0) {
        return edge;
      }
      final double t = switch (p.side) {
        case 0 -> edge.i - i;
        case 1 -> edge.j - j;
        case 2 -> i + 1 - edge.i;
        default -> j + 1 - edge.j;
      };
      return new OutlinePoint(edge.point, p.side + Math.max(0.0, Math.min(1.0 - 1.0e-9, t)), edge.i,
          edge.j, p.side);
    }

    /**
     * Draw a polygon.
     *
     * @param edges collects its edges as {@link Plot3DTools#addRegionEdgeCells} has them, or
     *        <code>null</code>
     */
    private boolean draw(List<OutlinePoint> polygon, Vertices vertices, Plot3DTools.CellFaces faces,
        List<int[]> edges) {
      final double[] normal = normal(polygon);
      final int n = polygon.size();
      final int[] vertex = new int[n];
      final int[] face = new int[n];
      final double[] where = new double[n];
      int corners = 0;
      for (int k = 0; k < n; k++) {
        vertex[k] = vertices.vertexOf(polygon.get(k), normal);
        if (corners == 0 || (face[corners - 1] != vertex[k] && face[0] != vertex[k])) {
          face[corners] = vertex[k];
          where[corners++] = polygon.get(k).position;
        }
      }
      if (corners >= 3) {
        faces.add(i, j, Arrays.copyOf(face, corners), Arrays.copyOf(where, corners));
      }
      for (int k = 0; k < n; k++) {
        final int from = vertex[k];
        final int to = vertex[(k + 1) % n];
        final int side = polygon.get(k).side;
        if (from == to) {
          continue;
        }
        if (side == CUT) {
          rim.append(F.List(F.ZZ(from), F.ZZ(to)));
        } else if (edges != null
            && (side == EDGE || side >= 0 && !(drawn[side] && drawn[(side + 1) % 4]))) {
          edges.add(new int[] {Math.max(side, -1), i, j, from, to});
        }
      }
      return corners >= 3;
    }
  }

  /**
   * Draw the cell with the lower corner <code>(i, j)</code>, sheet by sheet. A cell without a jump is
   * drawn whole.
   *
   * @param whole the samples; nothing is drawn if a corner is missing
   */
  void drawCell(int i, int j, double[][][] whole, Vertices vertices,
      Plot3DTools.CellFaces faces) {
    final Cell cell = new Cell(i, j, whole);
    if (cell.isComplete()) {
      for (List<OutlinePoint> sheet : cell.sheets()) {
        cell.draw(sheet, vertices, faces, null);
      }
    }
  }

  /**
   * As {@link #drawCell}, only the part of the cell which lies in the region.
   *
   * @param whole the samples in and outside the region
   * @param inside which samples lie in the region
   * @param crossings where the edge of the region crosses the sides of the cell without a jump,
   *        <code>null</code> where it doesn't
   * @param edges collects the edges of the polygons as {@link Plot3DTools#addRegionEdgeCells} has
   *        them
   * @return whether the cell shows a part of the surface
   */
  boolean drawPart(int i, int j, double[][][] whole, boolean[][] inside, OutlinePoint[] crossings,
      Vertices vertices, Plot3DTools.CellFaces faces, List<int[]> edges) {
    final Cell cell = new Cell(i, j, whole);
    if (!cell.isComplete()) {
      return false;
    }
    cell.drawn = new boolean[] {inside[i][j], inside[i + 1][j], inside[i + 1][j + 1],
        inside[i][j + 1]};
    cell.crossings = crossings;
    boolean any = false;
    for (List<OutlinePoint> part : cell.parts()) {
      any |= cell.draw(part, vertices, faces, edges);
    }
    return any;
  }

  /**
   * The last point in the region on the way from a point in it to one outside.
   *
   * @param onSurface whether the way runs over the surface, or straight between the points
   */
  private OutlinePoint edgeBetween(OutlinePoint in, OutlinePoint out, boolean onSurface) {
    double lo = 0.0;
    double hi = 1.0;
    OutlinePoint best = in;
    for (int k = 0; k < RegionClip.CROSSING_ITERATIONS; k++) {
      final double t = (lo + hi) / 2.0;
      final double i = in.i + t * (out.i - in.i);
      final double j = in.j + t * (out.j - in.j);
      final double[] point =
          onSurface ? surface.point(i, j) : PrimitiveCollector3D.along(in.point, out.point, t);
      if (point != null && surface.inside(point, i, j)) {
        lo = t;
        best = new OutlinePoint(point, in.position, i, j, in.side);
      } else {
        hi = t;
      }
    }
    return best;
  }

  /** Newell's normal of a polygon, or <code>null</code> if it has no area. */
  private static double[] normal(List<OutlinePoint> polygon) {
    double nx = 0.0;
    double ny = 0.0;
    double nz = 0.0;
    for (int k = 0; k < polygon.size(); k++) {
      final double[] p = polygon.get(k).point;
      final double[] q = polygon.get((k + 1) % polygon.size()).point;
      nx += (p[1] - q[1]) * (p[2] + q[2]);
      ny += (p[2] - q[2]) * (p[0] + q[0]);
      nz += (p[0] - q[0]) * (p[1] + q[1]);
    }
    final double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
    return length > 1e-12 ? new double[] {nx / length, ny / length, nz / length} : null;
  }
}
