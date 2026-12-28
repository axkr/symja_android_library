package org.matheclipse.bio.structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.bio.structure.Structure.Atom;
import org.matheclipse.bio.structure.Structure.Chain;
import org.matheclipse.bio.structure.Structure.Residue;

/**
 * Aligns two polymers in space without looking at their sequences, by the method of TM-align (Zhang
 * and Skolnick 2005): starting from several first guesses, a dynamic programming alignment of the
 * superposed residues and the best superposition of the aligned residues are found in turns, until
 * the TM-score doesn't grow any more.
 *
 * <p>
 * The TM-score of an alignment is the largest value of the sum of <code>1/(1 + (d/d0)^2)</code> over
 * the aligned residues with the distances <code>d</code>, divided by the length of the reference.
 * Its distance scale <code>d0</code> grows with that length.
 */
public final class StructureAligner {

  /** The superposition needs the fourth power of the coordinates. */
  private static final double MAX_COORDINATE = 1.0e30;

  /** The residues of one or more chains, which stand for a structure in an alignment. */
  public static final class Trace {
    final double[][] points;
    final char[] letters;
    /** The index of the chain of each residue. */
    final int[] chain;
    final boolean nucleic;
    /** The shape of the backbone at each residue. */
    private final int[] shape;

    /**
     * The residues of the chains with a backbone atom: <code>CA</code> in a peptide and
     * <code>C3'</code> in a nucleic acid.
     */
    public Trace(List<Chain> chains) {
      List<double[]> pointList = new ArrayList<double[]>();
      List<Integer> chainList = new ArrayList<Integer>();
      StringBuilder buf = new StringBuilder();
      for (int c = 0; c < chains.size(); c++) {
        Chain ch = chains.get(c);
        for (Residue residue : ch.residues) {
          Atom atom = residue.atom(ch.type.isNucleic() ? "C3'" : "CA");
          if (atom != null) {
            pointList.add(atom.coordinates());
            chainList.add(c);
            buf.append(StructureReader.oneLetterCode(residue.name, ch.type));
          }
        }
      }
      points = pointList.toArray(new double[0][]);
      chain = chainList.stream().mapToInt(i -> i).toArray();
      letters = buf.toString().toCharArray();
      nucleic = !chains.isEmpty() && chains.get(0).type.isNucleic();
      shape = shape();
    }

    public int length() {
      return points.length;
    }

    /** <code>false</code> if the calculation with a coordinate would overflow. */
    private boolean isInRange() {
      for (double[] point : points) {
        for (double coordinate : point) {
          if (!(Math.abs(coordinate) < MAX_COORDINATE)) {
            return false;
          }
        }
      }
      return true;
    }

    /** 1 in a helix, 2 in a strand, 3 in a turn and 0 elsewhere, by the distances of 5 residues. */
    private int[] shape() {
      int[] result = new int[points.length];
      for (int i = 2; i < points.length - 2 && !nucleic; i++) {
        if (chain[i - 2] != chain[i + 2]) {
          continue;
        }
        double d13 = distance(i - 2, i);
        double d14 = distance(i - 2, i + 1);
        double d15 = distance(i - 2, i + 2);
        double d24 = distance(i - 1, i + 1);
        double d25 = distance(i - 1, i + 2);
        double d35 = distance(i, i + 2);
        if (near(d15, 6.37, 2.1) && near(d14, 5.18, 2.1) && near(d25, 5.18, 2.1)
            && near(d13, 5.45, 2.1) && near(d24, 5.45, 2.1) && near(d35, 5.45, 2.1)) {
          result[i] = 1;
        } else if (near(d15, 13.0, 1.42) && near(d14, 10.4, 1.42) && near(d25, 10.4, 1.42)
            && near(d13, 6.1, 1.42) && near(d24, 6.1, 1.42) && near(d35, 6.1, 1.42)) {
          result[i] = 2;
        } else if (d15 < 8.0) {
          result[i] = 3;
        }
      }
      return result;
    }

    private double distance(int i, int j) {
      return Math.sqrt(squaredDistance(points[i], points[j]));
    }

    private static boolean near(double value, double center, double delta) {
      return Math.abs(value - center) < delta;
    }
  }

  /** The best alignment. */
  public static final class Alignment {
    /** Moves the second structure onto the reference. */
    public final Transformation transformation;
    public final double score;
    public final double rmsError;
    /** The aligned residues of the reference and of the second structure. */
    public final int[] reference;
    public final int[] other;
    private final Trace x;
    private final Trace y;

    private Alignment(Trace x, Trace y, Transformation transformation, double score,
        double rmsError, int[] other, int[] reference) {
      this.x = x;
      this.y = y;
      this.transformation = transformation;
      this.score = score;
      this.rmsError = rmsError;
      this.other = other;
      this.reference = reference;
    }

    public double sequenceIdentity() {
      int equal = 0;
      for (int k = 0; k < other.length; k++) {
        if (x.letters[other[k]] == y.letters[reference[k]]) {
          equal++;
        }
      }
      return (double) equal / other.length;
    }

    /**
     * The sequences of the reference and of the second structure in three lines. Between them
     * stands <code>:</code> for aligned residues with a distance below 5 angstroms and
     * <code>.</code> for the other aligned ones.
     */
    public String sequences() {
      StringBuilder first = new StringBuilder();
      StringBuilder middle = new StringBuilder();
      StringBuilder second = new StringBuilder();
      int i = 0;
      int j = 0;
      for (int k = 0; k <= other.length; k++) {
        int toI = k < other.length ? other[k] : x.length();
        int toJ = k < other.length ? reference[k] : y.length();
        for (; j < toJ; j++) {
          first.append(y.letters[j]);
          middle.append(' ');
          second.append('-');
        }
        for (; i < toI; i++) {
          first.append('-');
          middle.append(' ');
          second.append(x.letters[i]);
        }
        if (k < other.length) {
          first.append(y.letters[j]);
          second.append(x.letters[i]);
          middle.append(squaredDistance(transformation.apply(x.points[i]), y.points[j]) < 25.0
              ? ':'
              : '.');
          i++;
          j++;
        }
      }
      return first + "\n" + middle + "\n" + second;
    }
  }

  /** The structure which is moved, and the reference. */
  private final Trace x;
  private final Trace y;
  private final int n;
  private final int m;
  private final Runnable checkTime;

  /** The distance scale during the search, and the distance up to which residues are aligned. */
  private final double searchScale;
  private final double maxDistance2;

  private double bestScore = -1.0;
  private int[] bestMap;

  // working arrays
  private final double[][] px;
  private final double[][] py;
  private final double[][] sx;
  private final double[][] sy;
  private final double[] d2;
  private final double[][] score;
  private final double[][] value;
  private final boolean[][] diagonal;

  private StructureAligner(Trace x, Trace y, Runnable checkTime) {
    this.x = x;
    this.y = y;
    this.n = x.length();
    this.m = y.length();
    this.checkTime = checkTime;
    int shorter = Math.min(n, m);
    searchScale = distanceScale(shorter, x.nucleic);
    double d8 = 1.5 * Math.pow(shorter, 0.3) + 3.5;
    maxDistance2 = d8 * d8;
    px = new double[shorter][];
    py = new double[shorter][];
    sx = new double[shorter][];
    sy = new double[shorter][];
    d2 = new double[shorter];
    score = new double[n][m];
    value = new double[n + 1][m + 1];
    diagonal = new boolean[n + 1][m + 1];
  }

  /** The distance scale <code>d0</code> for a reference of this length. */
  static double distanceScale(int length, boolean nucleic) {
    if (nucleic) {
      return length <= 11 ? 0.3
          : length <= 15 ? 0.4
              : length <= 19 ? 0.5
                  : length <= 23 ? 0.6
                      : length < 30 ? 0.7 : 0.6 * Math.sqrt(length - 0.5) - 2.5;
    }
    return length <= 21 ? 0.5 : 1.24 * Math.cbrt(length - 15.0) - 1.8;
  }

  /**
   * Align a structure with a reference. Residues are only aligned if their chains have the same
   * index.
   *
   * @param reference with at least 3 residues, as <code>other</code>
   * @param checkTime called again and again, to stop the calculation with an exception
   * @return <code>null</code> if nothing can be aligned
   */
  public static Alignment align(Trace reference, Trace other, Runnable checkTime) {
    if (reference.length() < 3 || other.length() < 3 || reference.nucleic != other.nucleic
        || !reference.isInRange() || !other.isInRange()) {
      return null;
    }
    return new StructureAligner(other, reference, checkTime).align();
  }

  private Alignment align() {
    // without gaps, by the shape of the backbone, by the superposition of short fragments, and by
    // both the shape and the best superposition found so far
    int[] map = bestShift();
    if (map == null) {
      return null;
    }
    refine(map, true);
    refine(shapeAlignment(null), true);
    int[] fragments = bestFragments();
    if (fragments != null) {
      refine(fragments, false);
    }
    refine(shapeAlignment(superpose(bestMap, true)), true);

    // the final alignment without the pairs which are far from each other
    Transformation t = superpose(bestMap, false);
    int[] map2 = new int[n];
    int count = 0;
    for (int i = 0; i < n; i++) {
      map2[i] = -1;
      if (bestMap[i] >= 0
          && squaredDistance(t.apply(x.points[i]), y.points[bestMap[i]]) <= maxDistance2) {
        map2[i] = bestMap[i];
        count++;
      }
    }
    if (count < 3) {
      map2 = bestMap;
      count = (int) Arrays.stream(bestMap).filter(j -> j >= 0).count();
    }
    double scale = distanceScale(m, y.nucleic);
    int aligned = load(map2);
    Search search = search(aligned, scale, m, false);
    int[] other = new int[aligned];
    int[] reference = new int[aligned];
    for (int i = 0, k = 0; i < n; i++) {
      if (map2[i] >= 0) {
        other[k] = i;
        reference[k++] = map2[i];
      }
    }
    Transformation leastSquares = Transformation.superposition(px, py, aligned);
    double sum = 0.0;
    for (int k = 0; k < aligned; k++) {
      sum += squaredDistance(leastSquares.apply(px[k]), py[k]);
    }
    return new Alignment(x, y, search.transformation, search.score, Math.sqrt(sum / aligned), other,
        reference);
  }

  private static double squaredDistance(double[] a, double[] b) {
    double dx = a[0] - b[0];
    double dy = a[1] - b[1];
    double dz = a[2] - b[2];
    return dx * dx + dy * dy + dz * dz;
  }

  /** Put the pairs of an alignment into <code>px</code> and <code>py</code>. */
  private int load(int[] map) {
    int count = 0;
    for (int i = 0; i < n; i++) {
      if (map[i] >= 0) {
        px[count] = x.points[i];
        py[count++] = y.points[map[i]];
      }
    }
    return count;
  }

  private Transformation superpose(int[] map, boolean quick) {
    return search(load(map), searchScale, Math.min(n, m), quick).transformation;
  }

  // ---------------------------------------------------------------- superposition

  private static final class Search {
    Transformation transformation;
    double score = -1.0;
  }

  /**
   * The superposition of the first <code>count</code> pairs in <code>px</code> and
   * <code>py</code> with the largest TM-score. It starts from the superposition of fragments of the
   * alignment, and each time superposes the pairs which came near to each other again.
   */
  private Search search(int count, double scale, int length, boolean quick) {
    Search best = new Search();
    double cut = Math.min(8.0, Math.max(4.5, scale));
    int minFragment = Math.min(4, count);
    int fragment = count;
    for (int level = 0; level < 6; level++) {
      checkTime.run();
      int step = quick ? 40 : Math.max(1, count / 100);
      for (int start = 0;; start += step) {
        start = Math.min(start, count - fragment);
        for (int k = 0; k < fragment; k++) {
          sx[k] = px[start + k];
          sy[k] = py[start + k];
        }
        int selected = fragment;
        long previous = 0;
        for (int iteration = 0; iteration < 20; iteration++) {
          Transformation t = Transformation.superposition(sx, sy, selected);
          double sum = 0.0;
          for (int k = 0; k < count; k++) {
            d2[k] = squaredDistance(t.apply(px[k]), py[k]);
            sum += 1.0 / (1.0 + d2[k] / (scale * scale));
          }
          if (sum / length > best.score) {
            best.score = sum / length;
            best.transformation = t;
          }
          double limit = cut + (iteration == 0 ? 0.0 : 1.0);
          // in steps of 0.5 up to a limit which three pairs keep
          double third2 = thirdLeast(count);
          double third = Math.sqrt(third2);
          if (third > limit) {
            limit += 0.5 * Math.ceil((third - limit) / 0.5);
          }
          double limit2 = Math.max(limit * limit, third2);
          int next = 0;
          long signature = 7;
          for (int k = 0; k < count; k++) {
            if (d2[k] <= limit2) {
              sx[next] = px[k];
              sy[next++] = py[k];
              signature = signature * 1000003L + k;
            }
          }
          if (signature == previous) {
            break;
          }
          previous = signature;
          selected = next;
        }
        if (start >= count - fragment) {
          break;
        }
      }
      if (fragment <= minFragment) {
        break;
      }
      fragment = level == 4 ? minFragment : Math.max(minFragment, fragment / 2);
    }
    return best;
  }

  /** The third least of the first <code>count</code> squared distances, or the largest of fewer. */
  private double thirdLeast(int count) {
    double first = Double.POSITIVE_INFINITY;
    double second = Double.POSITIVE_INFINITY;
    double third = Double.POSITIVE_INFINITY;
    double largest = 0.0;
    for (int k = 0; k < count; k++) {
      double d = d2[k];
      largest = Math.max(largest, d);
      if (d < first) {
        third = second;
        second = first;
        first = d;
      } else if (d < second) {
        third = second;
        second = d;
      } else if (d < third) {
        third = d;
      }
    }
    return count < 3 ? largest : third;
  }

  // ---------------------------------------------------------------- first guesses

  /** The alignment without gaps with the best score, or <code>null</code>. */
  private int[] bestShift() {
    int shorter = Math.min(n, m);
    int minimum = Math.max(3, Math.min(shorter, Math.max(shorter / 2, 5)));
    double best = -1.0;
    int[] result = null;
    for (int shift = minimum - n; shift <= m - minimum; shift++) {
      if (shift % 16 == 0) {
        checkTime.run();
      }
      int[] map = new int[n];
      int count = 0;
      for (int i = 0; i < n; i++) {
        int j = i + shift;
        map[i] = j >= 0 && j < m && x.chain[i] == y.chain[j] ? j : -1;
        count += map[i] >= 0 ? 1 : 0;
      }
      if (count >= 3) {
        double value = quickScore(load(map));
        if (value > best) {
          best = value;
          result = map;
        }
      }
    }
    return result;
  }

  /** A fast estimate of the score of the loaded pairs. */
  private double quickScore(int count) {
    double best = 0.0;
    for (int k = 0; k < count; k++) {
      sx[k] = px[k];
      sy[k] = py[k];
    }
    int selected = count;
    for (int iteration = 0; iteration < 3; iteration++) {
      Transformation t = Transformation.superposition(sx, sy, selected);
      double sum = 0.0;
      for (int k = 0; k < count; k++) {
        d2[k] = squaredDistance(t.apply(px[k]), py[k]);
        sum += 1.0 / (1.0 + d2[k] / (searchScale * searchScale));
      }
      best = Math.max(best, sum);
      double limit = searchScale * searchScale + iteration;
      for (double third = thirdLeast(count); limit < third;) {
        limit += 0.5 + limit / 4;
      }
      selected = 0;
      for (int k = 0; k < count; k++) {
        if (d2[k] <= limit) {
          sx[selected] = px[k];
          sy[selected++] = py[k];
        }
      }
      if (selected == count) {
        break;
      }
    }
    return best;
  }

  /**
   * Align the shapes of the backbone, and with a superposition the positions as well.
   */
  private int[] shapeAlignment(Transformation t) {
    if (t != null) {
      fillScores(t);
    }
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < m; j++) {
        double same = x.shape[i] == y.shape[j] && x.chain[i] == y.chain[j] ? 1.0 : 0.0;
        score[i][j] = t == null ? same : score[i][j] + 0.5 * same;
      }
    }
    return dynamicProgramming(-1.0);
  }

  /** The best alignment which the superposition of two short fragments leads to. */
  private int[] bestFragments() {
    int length = Math.min(20, Math.min(n, m) / 3);
    if (length < 5) {
      length = Math.min(5, Math.min(n, m));
    }
    int stepX = step(n);
    int stepY = step(m);
    double best = -1.0;
    int[] result = null;
    double[][] fx = new double[length][];
    double[][] fy = new double[length][];
    for (int i = 0; i + length <= n; i += stepX) {
      for (int j = 0; j + length <= m; j += stepY) {
        if (x.chain[i] != y.chain[j]) {
          continue;
        }
        checkTime.run();
        for (int k = 0; k < length; k++) {
          fx[k] = x.points[i + k];
          fy[k] = y.points[j + k];
        }
        fillScores(Transformation.superposition(fx, fy, length));
        int[] map = dynamicProgramming(0.0);
        int count = load(map);
        if (count >= 3) {
          double value = quickScore(count);
          if (value > best) {
            best = value;
            result = map;
          }
        }
      }
    }
    return result;
  }

  /** About 12 fragments are tried along a chain. */
  private static int step(int length) {
    return Math.max(1, Math.min(45, length / 12));
  }

  // ---------------------------------------------------------------- refinement

  /** Improve an alignment and keep it if it is the best one. */
  private void refine(int[] map, boolean thorough) {
    int count = load(map);
    if (count < 3) {
      return;
    }
    Search search = search(count, searchScale, Math.min(n, m), true);
    keep(map, search.score);
    for (double gap : new double[] {-0.6, 0.0}) {
      Transformation t = search.transformation;
      double old = 0.0;
      for (int iteration = 0; iteration < (thorough ? 30 : 2); iteration++) {
        checkTime.run();
        fillScores(t);
        int[] next = dynamicProgramming(gap);
        count = load(next);
        if (count < 3) {
          break;
        }
        Search found = search(count, searchScale, Math.min(n, m), true);
        t = found.transformation;
        keep(next, found.score);
        if (Math.abs(found.score - old) < 1.0e-6) {
          break;
        }
        old = found.score;
      }
    }
  }

  private void keep(int[] map, double value) {
    if (value > bestScore) {
      bestScore = value;
      bestMap = map;
    }
  }

  private void fillScores(Transformation t) {
    double scale2 = searchScale * searchScale;
    for (int i = 0; i < n; i++) {
      double[] p = t.apply(x.points[i]);
      for (int j = 0; j < m; j++) {
        score[i][j] = x.chain[i] == y.chain[j]
            ? 1.0 / (1.0 + squaredDistance(p, y.points[j]) / scale2)
            : 0.0;
      }
    }
  }

  /**
   * The alignment with the largest sum of the scores, where each gap inside of it adds
   * <code>gap</code>, whatever its length.
   *
   * @return for each residue of <code>x</code> the aligned one of <code>y</code> or <code>-1</code>
   */
  private int[] dynamicProgramming(double gap) {
    for (int i = 1; i <= n; i++) {
      for (int j = 1; j <= m; j++) {
        double match = value[i - 1][j - 1] + score[i - 1][j - 1];
        // only the first element of a gap costs something
        double up = value[i - 1][j] + (diagonal[i - 1][j] ? gap : 0.0);
        double left = value[i][j - 1] + (diagonal[i][j - 1] ? gap : 0.0);
        diagonal[i][j] = match >= up && match >= left;
        value[i][j] = Math.max(match, Math.max(up, left));
      }
    }
    int[] map = new int[n];
    Arrays.fill(map, -1);
    int i = n;
    int j = m;
    while (i > 0 && j > 0) {
      if (diagonal[i][j]) {
        if (x.chain[i - 1] == y.chain[j - 1]) {
          map[i - 1] = j - 1;
        }
        i--;
        j--;
      } else {
        double up = value[i - 1][j] + (diagonal[i - 1][j] ? gap : 0.0);
        double left = value[i][j - 1] + (diagonal[i][j - 1] ? gap : 0.0);
        if (left >= up) {
          j--;
        } else {
          i--;
        }
      }
    }
    return map;
  }
}
