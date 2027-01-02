package org.matheclipse.core.graphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The Delaunay division of points in space into tetrahedra, found by adding one point after the
 * other (Bowyer-Watson).
 *
 * <p>
 * The space outside of the points is divided, too: each face of their convex hull belongs to a
 * tetrahedron whose fourth corner is {@link #INFINITY}. The predicates are evaluated for points
 * which are moved by a very small distance, so that points in one plane or on one sphere, as those
 * of a lattice, need no special treatment.
 */
public final class DelaunayTetrahedra {

  /** The corner of the tetrahedra outside of the convex hull. */
  private static final int INFINITY = -1;

  /** The distance by which the points are moved at most, as a part of the size of the box. */
  private static final double JITTER = 1.0e-6;

  /** Below this determinant the points lie in one plane. */
  private static final double FLAT = 1.0e-9;

  /**
   * Below this part of the cube of its longest edge the determinant is the one of a tetrahedron
   * which is almost flat; it is 0.7 for a regular one.
   */
  private static final double FLAT_PART = 0.03;

  /** The points, scaled to the unit cube. */
  private final double[][] scaled;

  /** The same points, each moved a little. */
  private final double[][] moved;

  /** The corners of the tetrahedra; <code>null</code> for one which has been replaced. */
  private final List<int[]> corners = new ArrayList<>();

  /** The tetrahedra beyond the face opposite to each corner. */
  private final List<int[]> neighbours = new ArrayList<>();

  private final Runnable checkTimeLimit;

  private DelaunayTetrahedra(double[][] points, Runnable checkTimeLimit) {
    this.checkTimeLimit = checkTimeLimit;
    final int n = points.length;
    this.scaled = new double[n][3];
    this.moved = new double[n][3];
    final Random random = new Random(n);
    for (int c = 0; c < 3; c++) {
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;
      for (double[] p : points) {
        min = Math.min(min, p[c]);
        max = Math.max(max, p[c]);
      }
      final double size = max > min ? max - min : 1.0;
      for (int i = 0; i < n; i++) {
        scaled[i][c] = (points[i][c] - min) / size;
        moved[i][c] = scaled[i][c] + JITTER * (random.nextDouble() - 0.5);
      }
    }
  }

  /**
   * The tetrahedra between the <code>points</code>, as the indices of their corners
   * <code>a, b, c, d</code>, in the order for which <code>(b-a) x (c-a)</code> points to
   * <code>d</code>. A flat one may be between two others.
   *
   * @param points different points in space
   * @param checkTimeLimit is called from time to time
   * @return an empty list if the points lie in one plane
   */
  public static List<int[]> of(double[][] points, Runnable checkTimeLimit) {
    final DelaunayTetrahedra delaunay = new DelaunayTetrahedra(points, checkTimeLimit);
    final int[] first = delaunay.firstCorners();
    if (first == null) {
      return new ArrayList<>();
    }
    delaunay.addAll(first);
    return delaunay.inside();
  }

  /** Four points which span a tetrahedron, or <code>null</code> if there are none. */
  private int[] firstCorners() {
    final int n = scaled.length;
    if (n < 4) {
      return null;
    }
    final int[] first = new int[4];
    for (int k = 1; k < 4; k++) {
      double largest = 0.0;
      for (int i = 0; i < n; i++) {
        final double[] edge = Vec3.subtract(scaled[i], scaled[first[0]]);
        final double size;
        if (k == 1) {
          size = Vec3.length(edge);
        } else {
          final double[] normal = Vec3.cross(Vec3.subtract(scaled[first[1]], scaled[first[0]]),
              k == 2 ? edge : Vec3.subtract(scaled[first[2]], scaled[first[0]]));
          size = k == 2 ? Vec3.length(normal) : Math.abs(Vec3.dot(normal, edge));
        }
        if (size > largest) {
          largest = size;
          first[k] = i;
        }
      }
      if (largest < FLAT) {
        return null;
      }
    }
    if (orientation(moved[first[0]], moved[first[1]], moved[first[2]], moved[first[3]]) < 0.0) {
      swap(first, 2, 3);
    }
    return first;
  }

  private static void swap(int[] a, int i, int j) {
    final int old = a[i];
    a[i] = a[j];
    a[j] = old;
  }

  private void addAll(int[] first) {
    // the first tetrahedron, and the outside beyond each of its faces
    add(first, new int[] {1, 2, 3, 4});
    for (int i = 0; i < 4; i++) {
      final int[] outside = first.clone();
      outside[i] = INFINITY;
      swap(outside, (i + 1) % 4, (i + 2) % 4);
      final int[] next = new int[4];
      for (int k = 0; k < 4; k++) {
        next[k] = k == i ? 0 : 1 + indexOf(first, outside[k]);
      }
      add(outside, next);
    }
    int last = 0;
    final int[] order = order();
    for (int k = 0; k < order.length; k++) {
      if (indexOf(first, order[k]) < 0) {
        last = insert(order[k], last);
      }
      if (k % 256 == 0) {
        checkTimeLimit.run();
      }
    }
  }

  /** The points cell by cell, each cell next to the one before, so that the searches are short. */
  private int[] order() {
    final int cells = Math.max(1, (int) Math.cbrt(scaled.length / 4.0));
    final long[] keys = new long[scaled.length];
    for (int i = 0; i < keys.length; i++) {
      final int[] cell = new int[3];
      for (int c = 0; c < 3; c++) {
        cell[c] = Math.min(cells - 1, (int) (scaled[i][c] * cells));
      }
      final int y = (cell[0] & 1) == 0 ? cell[1] : cells - 1 - cell[1];
      final int z = ((cell[0] * cells + y) & 1) == 0 ? cell[2] : cells - 1 - cell[2];
      keys[i] = ((((long) cell[0] * cells + y) * cells + z) << 32) | i;
    }
    Arrays.sort(keys);
    return Arrays.stream(keys).mapToInt(key -> (int) key).toArray();
  }

  private void add(int[] tetrahedron, int[] next) {
    corners.add(tetrahedron);
    neighbours.add(next);
  }

  private static int indexOf(int[] a, int value) {
    for (int i = 0; i < a.length; i++) {
      if (a[i] == value) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Replace the tetrahedra whose circumspheres contain the point <code>p</code> by the ones which
   * join <code>p</code> to the faces around them.
   *
   * @param start the tetrahedron at which the search begins
   * @return one of the new tetrahedra
   */
  private int insert(int p, int start) {
    final List<Integer> cavity = new ArrayList<>();
    final Set<Integer> inCavity = new HashSet<>();
    final int found = locate(p, start);
    cavity.add(found);
    inCavity.add(found);
    // the new tetrahedra meet in faces with the corner p, which are known by their other two
    final Map<Long, int[]> open = new HashMap<>();
    for (int k = 0; k < cavity.size(); k++) {
      final int old = cavity.get(k);
      for (int i = 0; i < 4; i++) {
        final int beyond = neighbours.get(old)[i];
        if (inCavity.contains(beyond)) {
          continue;
        }
        if (isInSphere(beyond, p)) {
          cavity.add(beyond);
          inCavity.add(beyond);
          continue;
        }
        final int created = corners.size();
        final int[] tetrahedron = corners.get(old).clone();
        tetrahedron[i] = p;
        final int[] next = new int[4];
        next[i] = beyond;
        add(tetrahedron, next);
        neighbours.get(beyond)[indexOf(neighbours.get(beyond), old)] = created;
        for (int face = 0; face < 4; face++) {
          if (face != i) {
            final int a = tetrahedron[6 - i - face - lastOf(i, face)];
            final int b = tetrahedron[lastOf(i, face)];
            final long key = ((long) Math.min(a, b) << 32) ^ (Math.max(a, b) & 0xffffffffL);
            final int[] other = open.remove(key);
            if (other == null) {
              open.put(key, new int[] {created, face});
            } else {
              next[face] = other[0];
              neighbours.get(other[0])[other[1]] = created;
            }
          }
        }
      }
    }
    for (int old : cavity) {
      corners.set(old, null);
      neighbours.set(old, null);
    }
    return corners.size() - 1;
  }

  /** The largest index of a corner which is neither <code>i</code> nor <code>k</code>. */
  private static int lastOf(int i, int k) {
    int last = 3;
    while (last == i || last == k) {
      last--;
    }
    return last;
  }

  /** The tetrahedron in which the point <code>p</code> lies, found by walking towards it. */
  private int locate(int p, int start) {
    int at = start;
    final int infinity = indexOf(corners.get(at), INFINITY);
    if (infinity >= 0) {
      at = neighbours.get(at)[infinity];
    }
    for (int step = 0; step <= corners.size(); step++) {
      final int[] tetrahedron = corners.get(at);
      if (indexOf(tetrahedron, INFINITY) >= 0) {
        return at;
      }
      int beyond = -1;
      for (int i = 0; i < 4 && beyond < 0; i++) {
        // the faces in turn, so that the walk does not go round in a circle
        final int face = (i + step) & 3;
        if (orientationWith(tetrahedron, face, p) < 0.0) {
          beyond = neighbours.get(at)[face];
        }
      }
      if (beyond < 0) {
        return at;
      }
      at = beyond;
    }
    throw new IllegalStateException("point not found");
  }

  /** The orientation of a tetrahedron with the point <code>p</code> in place of a corner. */
  private double orientationWith(int[] tetrahedron, int corner, int p) {
    final double[][] v = new double[4][];
    for (int i = 0; i < 4; i++) {
      v[i] = moved[i == corner ? p : tetrahedron[i]];
    }
    return orientation(v[0], v[1], v[2], v[3]);
  }

  private static double orientation(double[] a, double[] b, double[] c, double[] d) {
    return Vec3.dot(Vec3.cross(Vec3.subtract(b, a), Vec3.subtract(c, a)), Vec3.subtract(d, a));
  }

  /**
   * Whether the circumsphere of a tetrahedron contains the point <code>p</code>; the one of a
   * tetrahedron outside of the convex hull is the half space beyond its face.
   */
  private boolean isInSphere(int index, int p) {
    final int[] tetrahedron = corners.get(index);
    final int infinity = indexOf(tetrahedron, INFINITY);
    if (infinity >= 0) {
      return orientationWith(tetrahedron, infinity, p) > 0.0;
    }
    final double[][] v = new double[4][];
    final double[] square = new double[4];
    for (int i = 0; i < 4; i++) {
      v[i] = Vec3.subtract(moved[tetrahedron[i]], moved[p]);
      square[i] = Vec3.dot(v[i], v[i]);
    }
    final double determinant = -square[0] * Vec3.dot(v[1], Vec3.cross(v[2], v[3]))
        + square[1] * Vec3.dot(v[0], Vec3.cross(v[2], v[3]))
        - square[2] * Vec3.dot(v[0], Vec3.cross(v[1], v[3]))
        + square[3] * Vec3.dot(v[0], Vec3.cross(v[1], v[2]));
    return determinant < 0.0;
  }

  /**
   * The tetrahedra inside of the convex hull without the ones on its surface which are almost flat:
   * they join points which are far from each other.
   */
  private List<int[]> inside() {
    final List<int[]> inside = inside(FLAT_PART);
    return inside.isEmpty() ? inside(0.0) : inside;
  }

  /** @param part below this part of the cube of its longest edge a tetrahedron is flat */
  private List<int[]> inside(double part) {
    final int n = corners.size();
    final boolean[] outside = new boolean[n];
    final List<Integer> rim = new ArrayList<>();
    for (int t = 0; t < n; t++) {
      if (corners.get(t) != null && indexOf(corners.get(t), INFINITY) >= 0) {
        outside[t] = true;
        rim.add(t);
      }
    }
    for (int k = 0; k < rim.size(); k++) {
      for (int next : neighbours.get(rim.get(k))) {
        if (!outside[next] && isFlat(corners.get(next), part)) {
          outside[next] = true;
          rim.add(next);
        }
      }
    }
    final List<int[]> inside = new ArrayList<>();
    for (int t = 0; t < n; t++) {
      if (corners.get(t) != null && !outside[t]) {
        inside.add(corners.get(t));
      }
    }
    return inside;
  }

  private boolean isFlat(int[] t, double part) {
    double longest = 0.0;
    for (int i = 1; i < 4; i++) {
      for (int k = 0; k < i; k++) {
        longest = Math.max(longest, Vec3.length(Vec3.subtract(scaled[t[i]], scaled[t[k]])));
      }
    }
    final double size =
        Math.abs(orientation(scaled[t[0]], scaled[t[1]], scaled[t[2]], scaled[t[3]]));
    return size < Math.max(FLAT, part * longest * longest * longest);
  }
}
