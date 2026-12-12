package org.matheclipse.image.algo;

import java.util.ArrayDeque;
import org.matheclipse.core.builtin.FilterFunctions;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Canny edge detection on one channel <code>[row][column]</code>: Gaussian smoothing, the Sobel
 * gradient, thinning to the local maxima across the gradient and hysteresis between two
 * thresholds.
 */
public final class Canny {

  /**
   * The edge pixels of <code>channel</code>.
   *
   * @param radius the radius of the Gaussian smoothing, whose standard deviation is
   *        <code>radius/2</code>
   * @param threshold the gradient magnitude an edge has to reach somewhere; pixels down to half of
   *        it continue an edge. <code>NaN</code> takes Otsu's threshold of the magnitudes of the
   *        local maxima.
   */
  public static boolean[][] edges(double[][] channel, int radius, double threshold,
      EvalEngine engine) {
    int height = channel.length;
    int width = channel[0].length;
    double[][] smooth = FilterFunctions.separableFilter(channel,
        FilterFunctions.gaussianKernel(radius, radius / 2.0, engine));
    double[][] gx = new double[height][width];
    double[][] gy = new double[height][width];
    double[][] magnitude = new double[height][width];
    for (int y = 0; y < height; y++) {
      engine.checkTimeLimit();
      for (int x = 0; x < width; x++) {
        // the Sobel operator scaled to the difference per pixel, the border repeated
        double sx = 0.0;
        double sy = 0.0;
        for (int d = -1; d <= 1; d++) {
          double weight = d == 0 ? 2.0 : 1.0;
          sx += weight * (at(smooth, y + d, x + 1) - at(smooth, y + d, x - 1));
          sy += weight * (at(smooth, y + 1, x + d) - at(smooth, y - 1, x + d));
        }
        gx[y][x] = sx / 8.0;
        gy[y][x] = sy / 8.0;
        magnitude[y][x] = Math.hypot(gx[y][x], gy[y][x]);
      }
    }
    // the pixels whose magnitude is a maximum across the edge; of two equal neighbours the one
    // before keeps the edge
    double[][] maxima = new double[height][width];
    int candidates = 0;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        double m = magnitude[y][x];
        if (m <= 1.0e-12) {
          continue;
        }
        double angle = Math.toDegrees(Math.atan2(gy[y][x], gx[y][x]));
        if (angle < 0) {
          angle += 180.0;
        }
        int dx;
        int dy;
        if (angle < 22.5 || angle >= 157.5) {
          dx = 1;
          dy = 0;
        } else if (angle < 67.5) {
          dx = 1;
          dy = 1;
        } else if (angle < 112.5) {
          dx = 0;
          dy = 1;
        } else {
          dx = -1;
          dy = 1;
        }
        double before = at(magnitude, y - dy, x - dx);
        double after = at(magnitude, y + dy, x + dx);
        if (m >= before && m > after) {
          maxima[y][x] = m;
          candidates++;
        }
      }
    }
    if (Double.isNaN(threshold)) {
      threshold = otsu(maxima, candidates);
    }
    double low = threshold / 2.0;
    boolean[][] edges = new boolean[height][width];
    ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        if (maxima[y][x] >= threshold && maxima[y][x] > 0.0 && !edges[y][x]) {
          edges[y][x] = true;
          queue.add(new int[] {y, x});
          while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int dy = -1; dy <= 1; dy++) {
              for (int dx = -1; dx <= 1; dx++) {
                int yy = p[0] + dy;
                int xx = p[1] + dx;
                if (yy >= 0 && yy < height && xx >= 0 && xx < width && !edges[yy][xx]
                    && maxima[yy][xx] > 0.0 && maxima[yy][xx] >= low) {
                  edges[yy][xx] = true;
                  queue.add(new int[] {yy, xx});
                }
              }
            }
          }
        }
      }
    }
    return edges;
  }

  private static double at(double[][] data, int y, int x) {
    int height = data.length;
    int width = data[0].length;
    return data[Math.max(0, Math.min(height - 1, y))][Math.max(0, Math.min(width - 1, x))];
  }

  /** Otsu's threshold of the positive values, in 256 bins between 0 and the largest. */
  private static double otsu(double[][] values, int count) {
    double max = 0.0;
    for (double[] row : values) {
      for (double v : row) {
        max = Math.max(max, v);
      }
    }
    if (count == 0 || max <= 0.0) {
      return Double.POSITIVE_INFINITY;
    }
    long[] histogram = new long[256];
    for (double[] row : values) {
      for (double v : row) {
        if (v > 0.0) {
          histogram[Math.min(255, (int) (v / max * 256.0))]++;
        }
      }
    }
    double sumAll = 0.0;
    for (int i = 0; i < 256; i++) {
      sumAll += i * (double) histogram[i];
    }
    double sumBelow = 0.0;
    long below = 0;
    double best = -1.0;
    int split = 0;
    for (int i = 0; i < 256; i++) {
      below += histogram[i];
      if (below == 0) {
        continue;
      }
      long above = count - below;
      if (above == 0) {
        break;
      }
      sumBelow += i * (double) histogram[i];
      double meanBelow = sumBelow / below;
      double meanAbove = (sumAll - sumBelow) / above;
      double between = (double) below * above * (meanBelow - meanAbove) * (meanBelow - meanAbove);
      if (between > best) {
        best = between;
        split = i;
      }
    }
    if (best < 0.0) {
      // all maxima are equally strong
      return max;
    }
    return (split + 1) * max / 256.0;
  }

  private Canny() {}
}
