package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Agglomerative clustering: every element starts as a cluster of its own, and the two clusters
 * nearest to each other are merged until one is left. Used by <code>Dendrogram</code>,
 * <code>ClusteringTree</code> and <code>FindClusters</code>.
 */
public final class HierarchicalClustering {

  /** How the distance of two clusters follows from the distances of their elements. */
  private static final List<String> LINKAGES =
      List.of("Average", "Centroid", "Complete", "Median", "Single", "Ward", "WeightedAverage");

  /**
   * The merge of the clusters <code>first</code> and <code>second</code>. The elements are the
   * clusters <code>0</code> to <code>n-1</code>, and the <code>k</code>-th merge, counted from 0,
   * makes the cluster <code>n+k</code>.
   */
  public static final class Merge {
    public final int first;
    public final int second;
    /** The distance of the two clusters. */
    public final double distance;

    Merge(int first, int second, double distance) {
      this.first = first;
      this.second = second;
      this.distance = distance;
    }
  }

  /** Above this number of elements their distances are not calculated. */
  private static final int MAX_ELEMENTS = 4000;

  /**
   * Check that the distances of <code>n</code> elements fit into the memory: the table and the copy
   * {@link #merge} works on take 16 bytes for each pair, which may be a quarter of the memory.
   */
  private static void checkSize(int n) {
    final long pairs = (long) n * n;
    if (n > MAX_ELEMENTS || 16L * pairs > Runtime.getRuntime().maxMemory() / 4) {
      ASTElementLimitExceeded.throwIt(pairs);
    }
  }

  private HierarchicalClustering() {}

  /**
   * The linkage of the option <code>ClusterDissimilarityFunction</code>.
   *
   * @param option the value of the option, or {@link F#NIL} for <code>"Single"</code>
   * @return <code>null</code> if there is no such linkage
   */
  public static String linkage(IExpr option) {
    if (option.isNIL() || option.isAutomatic()) {
      return "Single";
    }
    return option.isString() && LINKAGES.contains(option.toString()) ? option.toString() : null;
  }

  /**
   * The distances between the elements: euclidean for numbers and vectors, the edit distance for
   * strings and biomolecular sequences.
   *
   * @param distanceFunction applied to two elements, or {@link F#NIL} or <code>Automatic</code>
   * @return <code>null</code> if two of the elements have no distance
   */
  public static double[][] distances(IAST elements, IExpr distanceFunction, EvalEngine engine) {
    final int n = elements.argSize();
    checkSize(n);
    final IExpr[] letters = new IExpr[n];
    final double[][] vectors = new double[n][];
    boolean strings = true;
    for (int i = 0; i < n; i++) {
      letters[i] = BioSequenceStrings.lettersOrSelf(elements.get(i + 1));
      strings &= letters[i].isString();
    }
    IExpr function = distanceFunction;
    if (function.isNIL() || function.isAutomatic()) {
      function = strings ? S.EditDistance : F.NIL;
    } else if (function == S.EuclideanDistance) {
      function = F.NIL;
    }
    if (function.isNIL()) {
      for (int i = 0; i < n; i++) {
        vectors[i] = vector(engine.evalN(elements.get(i + 1)));
        if (vectors[i] == null || vectors[i].length != vectors[0].length) {
          return null;
        }
      }
    }
    double[][] distance = new double[n][n];
    for (int i = 0; i < n; i++) {
      engine.checkTimeLimit();
      for (int j = i + 1; j < n; j++) {
        double d = function.isNIL() ? euclideanDistance(vectors[i], vectors[j])
            : engine.evaluate(F.binaryAST2(function, strings ? letters[i] : elements.get(i + 1),
                strings ? letters[j] : elements.get(j + 1))).evalfNaN();
        if (!Double.isFinite(d)) {
          return null;
        }
        distance[i][j] = distance[j][i] = d;
      }
    }
    return distance;
  }

  private static double euclideanDistance(double[] a, double[] b) {
    double sum = 0;
    for (int k = 0; k < a.length; k++) {
      sum += (a[k] - b[k]) * (a[k] - b[k]);
    }
    return Math.sqrt(sum);
  }

  /** A number as a vector of one, a list of numbers as the vector, else <code>null</code>. */
  private static double[] vector(IExpr element) {
    if (element.isReal()) {
      return new double[] {element.evalfNaN()};
    }
    if (element.isList() && element.argSize() > 0
        && ((IAST) element).forAll(x -> x.isReal())) {
      double[] v = new double[element.argSize()];
      for (int k = 0; k < v.length; k++) {
        v[k] = ((IAST) element).get(k + 1).evalfNaN();
      }
      return v;
    }
    return null;
  }

  /**
   * Merge the clusters nearest to each other until one is left. Of several pairs with the same
   * distance the one with the oldest clusters is merged first.
   *
   * @param distance the distances between the elements, which are not changed
   * @param linkage one of the names {@link #linkage(IExpr)} returns
   * @return the <code>n-1</code> merges in their order
   */
  public static List<Merge> merge(double[][] distance, String linkage, EvalEngine engine) {
    final int n = distance.length;
    final boolean average = linkage.equals("Average");
    // these three are linear in the squared distances
    final boolean squared =
        linkage.equals("Centroid") || linkage.equals("Median") || linkage.equals("Ward");
    // the distances of the clusters which are left; for "Average" the sums over their elements
    final double[][] d = new double[n][];
    final int[] cluster = new int[n];
    final int[] size = new int[n];
    for (int i = 0; i < n; i++) {
      d[i] = distance[i].clone();
      if (squared) {
        for (int j = 0; j < n; j++) {
          d[i][j] *= d[i][j];
        }
      }
      cluster[i] = i;
      size[i] = 1;
    }
    final List<Merge> merges = new ArrayList<Merge>(Math.max(0, n - 1));
    // the rows of the clusters which are left, in the order in which the clusters were made
    int[] rows = new int[n];
    Arrays.setAll(rows, i -> i);
    for (int left = n; left > 1; left--) {
      engine.checkTimeLimit();
      int bestA = 0;
      int bestB = 1;
      double best = Double.POSITIVE_INFINITY;
      for (int a = 0; a < left; a++) {
        final double[] row = d[rows[a]];
        for (int b = a + 1; b < left; b++) {
          double value = row[rows[b]];
          if (average) {
            value /= (double) size[rows[a]] * size[rows[b]];
          }
          if (value < best) {
            best = value;
            bestA = a;
            bestB = b;
          }
        }
      }
      final int x = rows[bestA];
      final int y = rows[bestB];
      merges.add(new Merge(cluster[x], cluster[y], squared ? Math.sqrt(Math.max(0.0, best)) : best));
      for (int c = 0; c < left; c++) {
        final int z = rows[c];
        if (z != x && z != y) {
          d[x][z] = d[z][x] =
              merged(linkage, d[x][z], d[y][z], d[x][y], size[x], size[y], size[z]);
        }
      }
      cluster[x] = n + merges.size() - 1;
      size[x] += size[y];
      // the merged cluster is the youngest one
      final int[] next = new int[left - 1];
      int k = 0;
      for (int c = 0; c < left; c++) {
        if (c != bestA && c != bestB) {
          next[k++] = rows[c];
        }
      }
      next[k] = x;
      rows = next;
    }
    return merges;
  }

  /** The distance of the cluster <code>z</code> to the union of <code>x</code> and <code>y</code>. */
  private static double merged(String linkage, double xz, double yz, double xy, double x, double y,
      double z) {
    switch (linkage) {
      case "Average":
        return xz + yz;
      case "Centroid":
        return (x * xz + y * yz) / (x + y) - x * y * xy / ((x + y) * (x + y));
      case "Complete":
        return Math.max(xz, yz);
      case "Median":
        return (xz + yz) / 2 - xy / 4;
      case "Ward":
        return ((x + z) * xz + (y + z) * yz - z * xy) / (x + y + z);
      case "WeightedAverage":
        return (xz + yz) / 2;
      default:
        return Math.min(xz, yz);
    }
  }

  /**
   * The clusters which are left when <code>k</code> of them are.
   *
   * @param n the number of elements
   * @return the sorted indices of the elements in each cluster, counted from 0
   */
  public static List<int[]> cut(List<Merge> merges, int n, int k) {
    List<List<Integer>> clusters = new ArrayList<List<Integer>>();
    for (int i = 0; i < n; i++) {
      clusters.add(new ArrayList<Integer>(List.of(i)));
    }
    for (Merge merge : merges.subList(0, n - Math.max(1, Math.min(n, k)))) {
      List<Integer> union = new ArrayList<Integer>(clusters.get(merge.first));
      union.addAll(clusters.get(merge.second));
      clusters.set(merge.first, null);
      clusters.set(merge.second, null);
      clusters.add(union);
    }
    List<int[]> result = new ArrayList<int[]>();
    for (List<Integer> cluster : clusters) {
      if (cluster != null) {
        result.add(cluster.stream().mapToInt(i -> i).sorted().toArray());
      }
    }
    return result;
  }

  /**
   * The elements and labels of <code>{e1, e2, ...}</code>, <code>{e1 -&gt; v1, e2 -&gt; v2,
   * ...}</code>, <code>{e1, e2, ...} -&gt; {v1, v2, ...}</code> or <code>&lt;|v1 -&gt; e1, v2 -&gt;
   * e2, ...|&gt;</code>.
   *
   * @return <code>{elements, labels}</code>, where the labels are the elements if none are given, or
   *         {@link F#NIL} for other data or fewer than 2 elements
   */
  public static @AllowNIL IAST elementsAndLabels(IExpr data) {
    IExpr elements = data;
    IExpr labels = F.NIL;
    if (data.isAssociation()) {
      elements = ((org.matheclipse.core.interfaces.IAssociation) data).values();
      labels = ((org.matheclipse.core.interfaces.IAssociation) data).keys();
    } else if (data.isRuleAST()) {
      elements = data.first();
      labels = data.second();
    } else if (data.isList() && data.argSize() > 0
        && ((IAST) data).forAll(x -> x.isRuleAST())) {
      elements = ((IAST) data).map(x -> x.first(), 1);
      labels = ((IAST) data).map(x -> x.second(), 1);
    }
    if (!elements.isList() || elements.argSize() < 2) {
      return F.NIL;
    }
    if (labels.isNIL()) {
      labels = elements;
    }
    return labels.isList() && labels.argSize() == elements.argSize() ? F.list(elements, labels)
        : F.NIL;
  }
}
