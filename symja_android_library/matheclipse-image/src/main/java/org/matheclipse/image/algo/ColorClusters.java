package org.matheclipse.image.algo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import boofcv.alg.color.ColorLab;

/**
 * The prevalent colours of an image: its pixels clustered by k-means in CIE L*a*b*, with
 * <code>L</code> scaled to <code>0 ... 1</code>.
 *
 * <p>
 * The clustering is deterministic. It works on the distinct colours of the pixels, rounded to 8
 * bits and weighted by how often they occur; a cluster has the mean colour of its pixels. The first centre is the commonest colour, every next
 * one the colour which is farthest, weighted by its count, from the centres chosen so far.
 */
public final class ColorClusters {

  /** A cluster: the mean RGB colour of its pixels and their number. */
  public static final class Cluster {
    public final double[] rgb;
    public final long count;

    Cluster(double[] rgb, long count) {
      this.rgb = rgb;
      this.count = count;
    }
  }

  /** The most clusters an automatic number of colours starts from. */
  private static final int AUTOMATIC_START = 12;

  /** Clusters whose centres are closer than this are merged when the number is automatic. */
  private static final double MERGE_DISTANCE = 0.15;

  /** Clusters with less than this share of the pixels are dropped when the number is automatic. */
  private static final double MIN_COVERAGE = 0.01;

  /**
   * The clusters of the colours of <code>raster</code>, commonest first.
   *
   * @param n the number of clusters to give, the commonest ones of a clustering into at least
   *        <code>n</code> clusters, at most the number of distinct colours; <code>-1</code> for all
   *        clusters but the rare ones. The clustering starts from at least
   *        {@value #AUTOMATIC_START} clusters and merges the close ones.
   */
  public static List<Cluster> clusters(Raster raster, int n, EvalEngine engine) {
    // the distinct colours as 24 bit integers with their counts
    // per 8 bit colour: the count and the sums of the samples
    Map<Integer, double[]> histogram = new HashMap<Integer, double[]>();
    int colorChannels = raster.colorChannels();
    for (int y = 0; y < raster.height; y++) {
      for (int x = 0; x < raster.width; x++) {
        double rs = raster.get(x, y, 0);
        double gs = colorChannels >= 3 ? raster.get(x, y, 1) : rs;
        double bs = colorChannels >= 3 ? raster.get(x, y, 2) : rs;
        int key = (level(rs) << 16) | (level(gs) << 8) | level(bs);
        double[] entry = histogram.computeIfAbsent(key, k -> new double[4]);
        entry[0]++;
        entry[1] += rs;
        entry[2] += gs;
        entry[3] += bs;
      }
    }
    int m = histogram.size();
    double[][] sampleSums = new double[m][];
    long[] weights = new long[m];
    double[][] lab = new double[m][3];
    int i = 0;
    // a fixed order of the colours, so equal counts are resolved the same way every time
    List<Integer> keys = new ArrayList<Integer>(histogram.keySet());
    keys.sort(null);
    for (int key : keys) {
      sampleSums[i] = histogram.get(key);
      weights[i] = (long) sampleSums[i][0];
      ColorLab.rgbToLab((key >> 16) & 255, (key >> 8) & 255, key & 255, lab[i]);
      for (int d = 0; d < 3; d++) {
        lab[i][d] /= 100.0;
      }
      i++;
    }
    boolean automatic = n < 0;
    int k = Math.min(Math.max(n, AUTOMATIC_START), m);
    int[] assignment = kMeans(lab, weights, k, engine);
    assignment = merge(lab, weights, assignment, k, engine);
    long total = 0;
    for (long w : weights) {
      total += w;
    }
    Map<Integer, double[]> sums = new HashMap<Integer, double[]>();
    for (int j = 0; j < m; j++) {
      double[] sum = sums.computeIfAbsent(assignment[j], key -> new double[4]);
      sum[0] += sampleSums[j][1];
      sum[1] += sampleSums[j][2];
      sum[2] += sampleSums[j][3];
      sum[3] += weights[j];
    }
    List<Cluster> result = new ArrayList<Cluster>();
    for (double[] sum : sums.values()) {
      long count = (long) sum[3];
      if (automatic && count < MIN_COVERAGE * total) {
        continue;
      }
      result.add(new Cluster(new double[] {sum[0] / sum[3], sum[1] / sum[3], sum[2] / sum[3]},
          count));
    }
    result.sort((a, b) -> {
      int cmp = Long.compare(b.count, a.count);
      for (int d = 0; d < 3 && cmp == 0; d++) {
        cmp = Double.compare(a.rgb[d], b.rgb[d]);
      }
      return cmp;
    });
    if (!automatic && result.size() > n) {
      return new ArrayList<Cluster>(result.subList(0, n));
    }
    return result;
  }

  private static int level(double value) {
    return (int) Math.rint(Math.max(0.0, Math.min(1.0, value)) * 255.0);
  }

  private static double distance2(double[] a, double[] b) {
    double sum = 0.0;
    for (int d = 0; d < 3; d++) {
      double difference = a[d] - b[d];
      sum += difference * difference;
    }
    return sum;
  }

  /** The cluster of every colour after weighted k-means with <code>k</code> centres. */
  private static int[] kMeans(double[][] points, long[] weights, int k, EvalEngine engine) {
    int m = points.length;
    double[][] centres = new double[k][];
    // the commonest colour first
    int first = 0;
    for (int j = 1; j < m; j++) {
      if (weights[j] > weights[first]) {
        first = j;
      }
    }
    centres[0] = points[first].clone();
    double[] nearest = new double[m];
    for (int j = 0; j < m; j++) {
      nearest[j] = distance2(points[j], centres[0]);
    }
    for (int c = 1; c < k; c++) {
      int best = -1;
      double bestScore = -1.0;
      for (int j = 0; j < m; j++) {
        double score = weights[j] * nearest[j];
        if (score > bestScore) {
          bestScore = score;
          best = j;
        }
      }
      centres[c] = points[best].clone();
      for (int j = 0; j < m; j++) {
        nearest[j] = Math.min(nearest[j], distance2(points[j], centres[c]));
      }
    }
    int[] assignment = new int[m];
    for (int iteration = 0; iteration < 100; iteration++) {
      engine.checkTimeLimit();
      boolean changed = false;
      for (int j = 0; j < m; j++) {
        int best = 0;
        double bestDistance = distance2(points[j], centres[0]);
        for (int c = 1; c < k; c++) {
          double d = distance2(points[j], centres[c]);
          if (d < bestDistance) {
            bestDistance = d;
            best = c;
          }
        }
        if (iteration == 0 || assignment[j] != best) {
          changed |= iteration > 0;
          assignment[j] = best;
        }
      }
      if (iteration > 0 && !changed) {
        break;
      }
      double[][] sums = new double[k][4];
      for (int j = 0; j < m; j++) {
        double[] sum = sums[assignment[j]];
        for (int d = 0; d < 3; d++) {
          sum[d] += weights[j] * points[j][d];
        }
        sum[3] += weights[j];
      }
      for (int c = 0; c < k; c++) {
        if (sums[c][3] > 0.0) {
          for (int d = 0; d < 3; d++) {
            centres[c][d] = sums[c][d] / sums[c][3];
          }
        }
      }
    }
    return assignment;
  }

  /** The clusters after merging, closest pair first, those whose centres are too close. */
  private static int[] merge(double[][] points, long[] weights, int[] assignment, int k,
      EvalEngine engine) {
    double[][] centres = new double[k][3];
    double[] mass = new double[k];
    for (int j = 0; j < points.length; j++) {
      for (int d = 0; d < 3; d++) {
        centres[assignment[j]][d] += weights[j] * points[j][d];
      }
      mass[assignment[j]] += weights[j];
    }
    int[] parent = new int[k];
    for (int c = 0; c < k; c++) {
      parent[c] = c;
      if (mass[c] > 0.0) {
        for (int d = 0; d < 3; d++) {
          centres[c][d] /= mass[c];
        }
      }
    }
    double limit = MERGE_DISTANCE * MERGE_DISTANCE;
    while (true) {
      engine.checkTimeLimit();
      int a = -1;
      int b = -1;
      double best = limit;
      for (int c1 = 0; c1 < k; c1++) {
        if (parent[c1] != c1 || mass[c1] == 0.0) {
          continue;
        }
        for (int c2 = c1 + 1; c2 < k; c2++) {
          if (parent[c2] != c2 || mass[c2] == 0.0) {
            continue;
          }
          double d = distance2(centres[c1], centres[c2]);
          if (d < best) {
            best = d;
            a = c1;
            b = c2;
          }
        }
      }
      if (a < 0) {
        break;
      }
      for (int d = 0; d < 3; d++) {
        centres[a][d] = (centres[a][d] * mass[a] + centres[b][d] * mass[b]) / (mass[a] + mass[b]);
      }
      mass[a] += mass[b];
      parent[b] = a;
    }
    int[] result = new int[assignment.length];
    for (int j = 0; j < assignment.length; j++) {
      int c = assignment[j];
      while (parent[c] != c) {
        c = parent[c];
      }
      result[j] = c;
    }
    return result;
  }

  private ColorClusters() {}
}
