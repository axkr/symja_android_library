package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The part of space which <code>PlotRange -> Automatic</code> shows of parametric surfaces and
 * curves.
 *
 * <p>
 * That is everything, unless a coordinate has a pole, as <code>1/(u^2-v^2+1)</code> has. The samples
 * next to a pole are arbitrarily large, and a box around them would show the rest of the surface as
 * a dot. The range then ends a few times the spread of the middle half of the values away from it.
 *
 * <p>
 * A value is taken for the edge of a pole if it is far away from the others and from a sample next
 * to it as well, and if the surface goes on growing between the samples. A surface which grows fast
 * but smoothly, like a spiral shell, is shown completely, and so is what lies behind a jump.
 */
final class VisibleRange {

  /** How many times the distance of the quartiles the range goes beyond them at a pole. */
  private static final double REACH = 2.5;

  /**
   * The distance of two neighbouring samples at a pole, as a part of the distance of the larger one
   * from the median. It is at least one half for a simple pole.
   */
  private static final double STEP_AT_A_POLE = 0.4;

  /** How many times farther away than the largest sample the surface gets on the way to a pole. */
  private static final double GROWTH_AT_A_POLE = 4.0;

  /** From this many times the spread on a sample lies on the pole itself, up to rounding. */
  private static final double ON_A_POLE = 1e6;

  private static final int CLIMBING_STEPS = 24;

  private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

  /** With fewer samples the quartiles say nothing. */
  private static final int MIN_SAMPLES = 10;

  private final boolean automatic;
  private final double[] box = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE,
      -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
  private boolean cut = false;

  /** @param options the option values of a surface plot, see {@link Plot3DTools#surfaceExtras} */
  VisibleRange(IExpr[] options) {
    automatic = options[Plot3DTools.X_PLOT_RANGE] == S.Automatic;
  }

  /** The surface between its samples. */
  @FunctionalInterface
  interface Surface {
    /**
     * The point at a position in the grid, where whole numbers are the samples; <code>null</code> if
     * nothing is drawn there.
     */
    double[] at(double i, double j);
  }

  /**
   * Take in the samples of one more surface.
   *
   * @param grid {@code [i][j]} coordinate triples, {@code null} where there is no sample; a curve is
   *        a grid of one row
   * @param surface the surface which was sampled
   * @return the visible extent of this surface, as {@link Plot3DTools#extentOf(double[][][])} has it
   */
  double[] add(double[][][] grid, Surface surface) {
    final double[] extent = Plot3DTools.extentOf(grid);
    if (automatic) {
      for (int axis = 0; axis < 3; axis++) {
        cutPoles(grid, surface, axis, extent);
      }
    }
    for (int i = 0; i < 6; i += 2) {
      box[i] = Math.min(box[i], extent[i]);
      box[i + 1] = Math.max(box[i + 1], extent[i + 1]);
    }
    return extent;
  }

  /**
   * The samples of one surface.
   *
   * @param grid the samples which are drawn, <code>null</code> where there is none
   * @param unmasked the samples before a part was cut out of them, or <code>null</code> if none was
   * @param inside which samples are drawn, or <code>null</code> if all are
   * @param sampler the surface and the part of it which is drawn
   * @param box the visible extent, as {@link Plot3DTools#extentOf(double[][][])} has it
   * @param usual the extent outside of which a sample lies at a pole, if the visible one is larger
   *        because of the other surfaces; otherwise <code>null</code>
   */
  record Samples(double[][][] grid, double[][][] unmasked, boolean[][] inside,
      Plot3DTools.SurfaceSampler sampler, double[] box, double[] usual) {

    /** Whether only a part of the samples is drawn, and the surface is cut along its edge. */
    boolean isMasked() {
      return unmasked != null;
    }
  }

  /** How far from a sample without a value the surface is looked at, in steps of the grid. */
  private static final double NEXT_TO_A_SAMPLE = 1e-7;

  /**
   * Take in one more surface, which is cut at the range of all surfaces once the last one is taken
   * in. What lies beyond a pole is left out: the edge of the range becomes an edge of the surface, as
   * the one of a <code>RegionFunction</code> is, so the two sides of a pole are not connected.
   *
   * @param grid the samples, in which those outside the range are deleted
   * @param unmasked the samples before a region was cut out of them, or <code>null</code>
   * @param inside which samples are in the region, or <code>null</code>
   * @param u0 the first parameter at index zero, and {@code uStep} the distance between samples
   * @return gives the samples in the range
   */
  Supplier<Samples> take(double[][][] grid, double[][][] unmasked, boolean[][] inside,
      Plot3DTools.SurfaceSampler sampler, double u0, double uStep, double v0, double vStep) {
    final Surface surface = (i, j) -> {
      final double u = u0 + i * uStep;
      final double v = v0 + j * vStep;
      final double[] p = sampler.point(u, v);
      return p == null || unmasked != null && !sampler.inside(p, u, v) ? null : p;
    };
    final double[] whole = Plot3DTools.extentOf(grid);
    final double[] usual = add(grid, surface);
    return () -> {
      // a side at which the surface runs towards a pole is the one of the common range
      final double[] visible = usual.clone();
      boolean wider = false;
      for (int i = 0; i < 6; i++) {
        if (usual[i] != whole[i]) {
          visible[i] = box[i];
          wider |= box[i] != usual[i];
        }
      }
      return cut(grid, unmasked, inside, sampler, surface, visible, wider ? usual : null);
    };
  }

  private static Samples cut(double[][][] grid, double[][][] unmasked, boolean[][] inside,
      Plot3DTools.SurfaceSampler sampler, Surface surface, double[] visible, double[] usual) {
    final List<int[]> atPoles =
        usual == null ? List.of() : samplesAtPoles(unmasked == null ? grid : unmasked, usual);
    boolean leavesOut = !atPoles.isEmpty();
    for (double[][] row : grid) {
      for (double[] p : row) {
        leavesOut |= p != null && !contains(visible, p);
      }
    }
    if (!leavesOut) {
      return new Samples(grid, unmasked, inside, sampler, visible, usual);
    }
    final boolean hasRegion = unmasked != null;
    final double[][][] all = hasRegion ? unmasked : new double[grid.length][][];
    final boolean[][] drawn = hasRegion ? inside : new boolean[grid.length][grid[0].length];
    for (int i = 0; i < grid.length; i++) {
      if (!hasRegion) {
        all[i] = grid[i].clone();
      }
      for (int j = 0; j < grid[i].length; j++) {
        final double[] p = grid[i][j];
        drawn[i][j] = p != null && contains(visible, p);
        if (!drawn[i][j]) {
          grid[i][j] = null;
        }
      }
    }
    for (int[] at : atPoles) {
      final double side = at[0] > 0 ? -NEXT_TO_A_SAMPLE : NEXT_TO_A_SAMPLE;
      final double across = at[1] > 0 ? -NEXT_TO_A_SAMPLE : NEXT_TO_A_SAMPLE;
      final double[] p = surface.at(at[0] + side, at[1] + across);
      if (p != null && !contains(visible, p)) {
        all[at[0]][at[1]] = p;
      }
    }
    return new Samples(grid, all, drawn, new Plot3DTools.SurfaceSampler() {
      @Override
      public double[] point(double u, double v) {
        return sampler.point(u, v);
      }

      @Override
      public boolean inside(double[] point, double u, double v) {
        return contains(visible, point) && (!hasRegion || sampler.inside(point, u, v));
      }
    }, visible, usual);
  }

  /** The samples without a value, as they lie on a pole, next to one which is far away. */
  private static List<int[]> samplesAtPoles(double[][][] samples, double[] usual) {
    final List<int[]> result = new ArrayList<>();
    for (int i = 0; i < samples.length; i++) {
      for (int j = 0; j < samples[i].length; j++) {
        if (samples[i][j] == null) {
          for (int[] d : DIRECTIONS) {
            final int row = i + d[0];
            final int col = j + d[1];
            if (row >= 0 && row < samples.length && col >= 0 && col < samples[i].length
                && samples[row][col] != null && !contains(usual, samples[row][col])) {
              result.add(new int[] {i, j});
              break;
            }
          }
        }
      }
    }
    return result;
  }

  /** How far a coordinate of a point lies outside a box; negative if it lies inside. */
  static double excess(double[] box, double[] p, int axis) {
    return Math.max(box[2 * axis] - p[axis], p[axis] - box[2 * axis + 1]);
  }

  static boolean contains(double[] box, double[] p) {
    return p[0] >= box[0] && p[0] <= box[1] && p[1] >= box[2] && p[1] <= box[3] && p[2] >= box[4]
        && p[2] <= box[5];
  }

  /**
   * Whether a line between two samples of a curve runs through a pole: they lie beyond opposite ends
   * of the range.
   *
   * @param box the visible extent of the curve
   */
  static boolean isPoleBetween(double[] box, double[] p, double[] q) {
    for (int axis = 0; axis < 3; axis++) {
      final double low = box[2 * axis];
      final double high = box[2 * axis + 1];
      if (p[axis] < low && q[axis] > high || p[axis] > high && q[axis] < low) {
        return true;
      }
    }
    return false;
  }

  /** Whether the range leaves out a part of the surfaces. */
  boolean isCut() {
    return cut;
  }

  /** The extent of all surfaces, as {@link Plot3DTools#extentOf(double[][][])} has it. */
  double[] box() {
    return box;
  }

  /** The range as the value of a <code>PlotRange</code> option. */
  IAST plotRange() {
    return F.List(F.List(F.num(box[0]), F.num(box[1])), F.List(F.num(box[2]), F.num(box[3])),
        F.List(F.num(box[4]), F.num(box[5])));
  }

  /** How many times the distance of the quartiles a value has to lie beyond them to be cut. */
  private static final double FAR_AWAY = 10.0;

  /**
   * The heights between which the graph of a function of two variables is shown.
   *
   * @param low the lower end
   * @param high the upper end
   * @param cutsLow whether the surface goes on below the lower end
   * @param cutsHigh whether it goes on above the upper end
   */
  record Heights(double low, double high, boolean cutsLow, boolean cutsHigh) {

    /** The heights which the <code>PlotRange</code> of the call gives. */
    static Heights given(double low, double high) {
      return new Heights(low, high, true, true);
    }

    /** These heights, with the ends of <code>common</code> where the surface is cut. */
    Heights cutAt(double[] common) {
      return new Heights(cutsLow ? common[0] : low, cutsHigh ? common[1] : high, cutsLow,
          cutsHigh);
    }

    /**
     * A height as it is used for the surface before it is cut: where it isn't cut it ends at the
     * range, and where it is cut it stays close enough to tell the direction of the surface.
     */
    double limit(double z) {
      final double beyond = CLOSE_ENOUGH * (high - low);
      return Math.max(cutsLow ? low - beyond : low, Math.min(cutsHigh ? high + beyond : high, z));
    }

    double clamp(double z) {
      return Math.max(low, Math.min(high, z));
    }
  }

  private static final double CLOSE_ENOUGH = 100.0;

  /**
   * The heights which are shown of a graph: all of them, unless the function has a pole or has
   * values which lie very far from most of the others. Seven eighths of the samples are always
   * shown to either side.
   *
   * @param grid the samples, <code>null</code> where there is none
   * @param others more heights of the surface
   * @param all whether all heights are shown in any case
   * @return <code>null</code> without samples
   */
  static Heights heights(double[][][] grid, Surface surface, double[] others, boolean all) {
    double[] values = new double[grid.length * grid[0].length + others.length];
    int count = 0;
    for (double[][] row : grid) {
      for (double[] p : row) {
        if (p != null) {
          values[count++] = p[2];
        }
      }
    }
    if (count == 0) {
      return null;
    }
    final double lowest = Arrays.stream(values, 0, count).min().getAsDouble();
    final double highest = Arrays.stream(values, 0, count).max().getAsDouble();
    for (double other : others) {
      values[count++] = other;
    }
    values = Arrays.copyOf(values, count);
    Arrays.sort(values);
    double low = values[0];
    double high = values[count - 1];
    final double q1 = values[count / 4];
    final double q3 = values[count - 1 - count / 4];
    final double spread = q3 - q1;
    if (!all && count > MIN_SAMPLES
        && spread > 10.0 * Math.ulp(Math.max(Math.abs(q1), Math.abs(q3)))) {
      final double median = values[count / 2];
      final double lowEnd = Math.min(q1 - REACH * spread, values[count / 8]);
      final double highEnd = Math.max(q3 + REACH * spread, values[count - 1 - count / 8]);
      final boolean cutsLow = low < lowEnd && (q1 - low > FAR_AWAY * spread
          || isAtPole(grid, surface, 2, lowest, median, spread));
      final boolean cutsHigh = high > highEnd && (high - q3 > FAR_AWAY * spread
          || isAtPole(grid, surface, 2, highest, median, spread));
      return new Heights(cutsLow ? lowEnd : low, cutsHigh ? highEnd : high, cutsLow, cutsHigh);
    }
    return new Heights(low, high, false, false);
  }

  private void cutPoles(double[][][] grid, Surface surface, int axis, double[] extent) {
    int count = 0;
    for (double[][] row : grid) {
      for (double[] p : row) {
        if (p != null) {
          count++;
        }
      }
    }
    if (count <= MIN_SAMPLES) {
      return;
    }
    final double[] values = new double[count];
    int next = 0;
    for (double[][] row : grid) {
      for (double[] p : row) {
        if (p != null) {
          values[next++] = p[axis];
        }
      }
    }
    Arrays.sort(values);
    final double median = values[count / 2];
    final double q1 = values[count / 4];
    final double q3 = values[(int) (count * 3L / 4)];
    final double spread = q3 - q1;
    if (!(spread > 10.0 * Math.ulp(Math.max(Math.abs(q1), Math.abs(q3))))) {
      return;
    }
    final double low = q1 - REACH * spread;
    final double high = q3 + REACH * spread;
    if (values[0] < low && isAtPole(grid, surface, axis, values[0], median, spread)) {
      extent[2 * axis] = low;
      cut = true;
    }
    if (values[count - 1] > high
        && isAtPole(grid, surface, axis, values[count - 1], median, spread)) {
      extent[2 * axis + 1] = high;
      cut = true;
    }
  }

  /**
   * Whether the largest or smallest coordinate belongs to a pole: a sample next to it is far away
   * from it, and the coordinate grows without an end on the way towards the pole. Behind a jump the
   * surface is as far away, but it stays where it is.
   */
  private static boolean isAtPole(double[][][] grid, Surface surface, int axis, double value,
      double median, double spread) {
    final double distance = Math.abs(value - median);
    final double step = STEP_AT_A_POLE * distance;
    for (int i = 0; i < grid.length; i++) {
      for (int j = 0; j < grid[i].length; j++) {
        final double[] p = grid[i][j];
        if (p != null && p[axis] == value
            && (isFar(grid, i - 1, j, axis, value, step) || isFar(grid, i + 1, j, axis, value, step)
                || isFar(grid, i, j - 1, axis, value, step)
                || isFar(grid, i, j + 1, axis, value, step))) {
          return distance > ON_A_POLE * spread
              || grows(surface, i, j, grid.length - 1, grid[i].length - 1, axis, value, median);
        }
      }
    }
    return false;
  }

  private static boolean isFar(double[][][] grid, int i, int j, int axis, double value,
      double step) {
    return i >= 0 && i < grid.length && j >= 0 && j < grid[i].length && grid[i][j] != null
        && Math.abs(grid[i][j][axis] - value) > step;
  }

  /**
   * Climb from a sample to larger distances from the median, in steps which get smaller where there
   * is none, and see whether the distance becomes {@link #GROWTH_AT_A_POLE} times the one of the
   * sample.
   *
   * @param i0 the position of the sample in the grid, whose last position is
   *        <code>(iMax, jMax)</code>
   */
  private static boolean grows(Surface surface, double i0, double j0, int iMax, int jMax, int axis,
      double value, double median) {
    final double side = value < median ? -1.0 : 1.0;
    final double enough = GROWTH_AT_A_POLE * Math.abs(value - median);
    double best = Math.abs(value - median);
    double i = i0;
    double j = j0;
    double h = 0.5;
    for (int k = 0; k < CLIMBING_STEPS; k++) {
      double iNext = i;
      double jNext = j;
      for (int[] d : DIRECTIONS) {
        final double it = i + d[0] * h;
        final double jt = j + d[1] * h;
        if (it < 0.0 || it > iMax || jt < 0.0 || jt > jMax) {
          continue;
        }
        final double[] p = surface.at(it, jt);
        if (p != null && side * (p[axis] - median) > best) {
          best = side * (p[axis] - median);
          iNext = it;
          jNext = jt;
        }
      }
      if (best >= enough) {
        return true;
      }
      if (iNext == i && jNext == j) {
        h /= 2.0;
      }
      i = iNext;
      j = jNext;
    }
    return false;
  }
}
