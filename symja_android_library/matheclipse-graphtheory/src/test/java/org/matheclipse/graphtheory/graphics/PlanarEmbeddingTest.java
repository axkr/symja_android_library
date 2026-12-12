package org.matheclipse.graphtheory.graphics;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.graphtheory.system.AbstractTestCase;

/**
 * The drawings of {@link PlanarEmbedding} of 3-connected graphs have no crossing edges. In a graph
 * which isn't 3-connected the barycentres of some vertices can coincide or lie on an edge; such a
 * graph only gets a finite position for every vertex.
 */
public class PlanarEmbeddingTest extends AbstractTestCase {

  @Test
  public void testRegularFamilies() {
    assertPlanarDrawing(grid(4, 5));
    assertPlanarDrawing(wheel(9));
    assertPlanarDrawing(cube());
    assertPlanarDrawing(complete(4));
    // K(2,3)
    assertPlanarDrawing(graph(5, 0, 2, 0, 3, 0, 4, 1, 2, 1, 3, 1, 4));
  }

  @Test
  public void testCutVertices() {
    // a path, a star, two triangles sharing a vertex, a triangle with pendant paths
    assertPlanarDrawing(graph(5, 0, 1, 1, 2, 2, 3, 3, 4));
    assertPlanarDrawing(graph(6, 0, 1, 0, 2, 0, 3, 0, 4, 0, 5));
    assertPlanarDrawing(graph(5, 0, 1, 1, 2, 2, 0, 2, 3, 3, 4, 4, 2));
    assertPlanarDrawing(graph(7, 0, 1, 1, 2, 2, 0, 0, 3, 3, 4, 1, 5, 5, 6));
    Random random = new Random(17);
    for (int round = 0; round < 20; round++) {
      assertPlanarDrawing(randomTree(3 + random.nextInt(25), random));
    }
  }

  @Test
  public void testRandomPlanarGraphs() {
    Random random = new Random(4711);
    for (int round = 0; round < 30; round++) {
      int n = 4 + random.nextInt(40);
      List<int[]> triangulation = apollonian(n, random);
      assertPlanarDrawing(n, triangulation);
      // drop edges at random; the drawing joins the pieces again
      List<int[]> sparse = new ArrayList<int[]>();
      for (int[] e : triangulation) {
        if (random.nextInt(3) == 0) {
          sparse.add(e);
        }
      }
      assertFiniteDrawing(n, sparse);
      assertFiniteDrawing(n, outerplanar(n, random));
    }
  }

  @Test
  public void testNonPlanar() {
    assertNull(PlanarEmbedding.coordinates(5, complete(5).edges));
  }

  private static final class G {
    final int n;
    final List<int[]> edges;

    G(int n, List<int[]> edges) {
      this.n = n;
      this.edges = edges;
    }
  }

  private static G graph(int n, int... pairs) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int i = 0; i < pairs.length; i += 2) {
      edges.add(new int[] {pairs[i], pairs[i + 1]});
    }
    return new G(n, edges);
  }

  private static G grid(int rows, int columns) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < columns; c++) {
        int v = r * columns + c;
        if (c + 1 < columns) {
          edges.add(new int[] {v, v + 1});
        }
        if (r + 1 < rows) {
          edges.add(new int[] {v, v + columns});
        }
      }
    }
    return new G(rows * columns, edges);
  }

  private static G wheel(int n) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int i = 1; i < n; i++) {
      edges.add(new int[] {0, i});
      edges.add(new int[] {i, i % (n - 1) + 1});
    }
    return new G(n, edges);
  }

  private static G cube() {
    return graph(8, 0, 1, 1, 2, 2, 3, 3, 0, 4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7);
  }

  private static G complete(int n) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        edges.add(new int[] {i, j});
      }
    }
    return new G(n, edges);
  }

  private static G randomTree(int n, Random random) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int v = 1; v < n; v++) {
      edges.add(new int[] {random.nextInt(v), v});
    }
    return new G(n, edges);
  }

  /**
   * A maximal planar graph: a triangle, then every new vertex inside a random face, joined to its
   * three corners.
   */
  private static List<int[]> apollonian(int n, Random random) {
    List<int[]> edges = new ArrayList<int[]>();
    List<int[]> faces = new ArrayList<int[]>();
    edges.add(new int[] {0, 1});
    edges.add(new int[] {1, 2});
    edges.add(new int[] {0, 2});
    faces.add(new int[] {0, 1, 2});
    for (int v = 3; v < n; v++) {
      int[] face = faces.remove(random.nextInt(faces.size()));
      for (int corner : face) {
        edges.add(new int[] {corner, v});
      }
      faces.add(new int[] {face[0], face[1], v});
      faces.add(new int[] {face[1], face[2], v});
      faces.add(new int[] {face[0], face[2], v});
    }
    return edges;
  }

  /** A polygon with chords which don't cross. */
  private static List<int[]> outerplanar(int n, Random random) {
    List<int[]> edges = new ArrayList<int[]>();
    for (int v = 0; v < n; v++) {
      edges.add(new int[] {v, (v + 1) % n});
    }
    addChords(0, n - 1, edges, random);
    return edges;
  }

  private static void addChords(int lo, int hi, List<int[]> edges, Random random) {
    if (hi - lo < 2) {
      return;
    }
    int mid = lo + 1 + random.nextInt(hi - lo - 1);
    if (!(lo == 0 && hi == edges.size() - 1) && random.nextBoolean()) {
      edges.add(new int[] {lo, hi});
    }
    addChords(lo, mid, edges, random);
    addChords(mid, hi, edges, random);
  }

  private static void assertPlanarDrawing(G g) {
    assertPlanarDrawing(g.n, g.edges);
  }

  /** Every vertex of a graph which isn't 3-connected gets a finite position. */
  private static void assertFiniteDrawing(int n, List<int[]> edges) {
    double[][] p = PlanarEmbedding.coordinates(n, spanningConnected(n, edges));
    assertNotNull(p);
    for (int i = 0; i < n; i++) {
      assertTrue(Double.isFinite(p[i][0]) && Double.isFinite(p[i][1]));
    }
  }

  private static void assertPlanarDrawing(int n, List<int[]> edges) {
    List<int[]> connected = spanningConnected(n, edges);
    double[][] p = PlanarEmbedding.coordinates(n, connected);
    assertNotNull(p);
    for (int i = 0; i < n; i++) {
      assertTrue(Double.isFinite(p[i][0]) && Double.isFinite(p[i][1]));
      for (int j = i + 1; j < n; j++) {
        assertTrue(Math.hypot(p[i][0] - p[j][0], p[i][1] - p[j][1]) > 1.0e-9,
            "vertices " + i + " and " + j + " coincide");
      }
    }
    for (int a = 0; a < connected.size(); a++) {
      int[] e = connected.get(a);
      for (int v = 0; v < n; v++) {
        if (v != e[0] && v != e[1]) {
          assertTrue(!onSegment(p[v], p[e[0]], p[e[1]]),
              "vertex " + v + " lies on edge " + e[0] + "-" + e[1]);
        }
      }
      for (int b = a + 1; b < connected.size(); b++) {
        int[] f = connected.get(b);
        if (e[0] == f[0] || e[0] == f[1] || e[1] == f[0] || e[1] == f[1]) {
          continue;
        }
        assertTrue(!properlyCross(p[e[0]], p[e[1]], p[f[0]], p[f[1]]),
            "edges " + e[0] + "-" + e[1] + " and " + f[0] + "-" + f[1] + " cross");
      }
    }
  }

  /** The edges plus the edges of a spanning forest join, so the graph is connected. */
  private static List<int[]> spanningConnected(int n, List<int[]> edges) {
    int[] parent = new int[n];
    for (int i = 0; i < n; i++) {
      parent[i] = i;
    }
    for (int[] e : edges) {
      parent[root(parent, e[0])] = root(parent, e[1]);
    }
    List<int[]> result = new ArrayList<int[]>(edges);
    // join the components by edges between consecutive representatives: a tree on the components
    // stays planar, each new edge links two different components
    int previous = -1;
    for (int v = 0; v < n; v++) {
      if (root(parent, v) == v) {
        if (previous >= 0) {
          result.add(new int[] {previous, v});
        }
        previous = v;
      }
    }
    return result;
  }

  private static int root(int[] parent, int i) {
    while (parent[i] != i) {
      i = parent[i] = parent[parent[i]];
    }
    return i;
  }

  private static double orient(double[] a, double[] b, double[] c) {
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
  }

  private static boolean properlyCross(double[] a, double[] b, double[] c, double[] d) {
    double eps = 1.0e-12;
    double d1 = orient(c, d, a);
    double d2 = orient(c, d, b);
    double d3 = orient(a, b, c);
    double d4 = orient(a, b, d);
    return ((d1 > eps && d2 < -eps) || (d1 < -eps && d2 > eps))
        && ((d3 > eps && d4 < -eps) || (d3 < -eps && d4 > eps));
  }

  private static boolean onSegment(double[] p, double[] a, double[] b) {
    double length = Math.hypot(b[0] - a[0], b[1] - a[1]);
    if (Math.abs(orient(a, b, p)) > 1.0e-9 * length) {
      return false;
    }
    double t = ((p[0] - a[0]) * (b[0] - a[0]) + (p[1] - a[1]) * (b[1] - a[1])) / (length * length);
    return t > 1.0e-9 && t < 1 - 1.0e-9;
  }
}
