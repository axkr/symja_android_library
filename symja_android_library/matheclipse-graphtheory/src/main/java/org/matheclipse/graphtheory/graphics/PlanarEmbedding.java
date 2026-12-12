package org.matheclipse.graphtheory.graphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jgrapht.Graph;
import org.jgrapht.Graphs;
import org.jgrapht.alg.connectivity.BiconnectivityInspector;
import org.jgrapht.alg.interfaces.PlanarityTestingAlgorithm;
import org.jgrapht.alg.planar.BoyerMyrvoldPlanarityInspector;
import org.jgrapht.graph.DefaultEdge;
import org.jgrapht.graph.SimpleGraph;
import org.matheclipse.core.eval.EvalEngine;

/**
 * A straight-line drawing without crossing edges of a connected planar graph (Tutte's barycentric
 * embedding).
 *
 * <ol>
 * <li>A planar embedding gives the cyclic order of the neighbours around every vertex.</li>
 * <li>The neighbours of every vertex are walked once around it, from the smallest one towards the
 * one of the two vertices next to it that is a neighbour in the graph (not the end of a chord
 * added before), or the smaller one. Where two consecutive neighbours
 * <code>u, w</code> lie in different blocks the chord <code>u - w</code> is added inside the face
 * between them; afterwards the graph is biconnected and every face is a cycle. A path
 * <code>0 - 1 - 2 - 3</code> gets the chords <code>0 - 2</code> and <code>1 - 3</code>.</li>
 * <li>The largest face is the outer face. Its vertices lie on the unit circle: its first vertex at
 * the top, the others clockwise in the direction of its larger neighbour on the face. Of several
 * largest faces the one where vertex <code>0</code> lies between its smallest and its largest
 * neighbour is the outer face, if there is one, and it goes clockwise in the direction of the
 * smaller one. An outer face without vertex <code>0</code> goes in the direction of the smaller
 * one too.</li>
 * <li>Every inner vertex sits at the barycentre of its neighbours, the solution of a linear system
 * solved by conjugate gradients. In a graph that isn't 3-connected two vertices can get the same
 * position, for example two vertices joined to the same two vertices only; they stay there.</li>
 * </ol>
 * The chords are left out of the result.
 */
final class PlanarEmbedding {

  private PlanarEmbedding() {}

  /**
   * The coordinates of the vertices <code>0 .. n-1</code> of a connected graph.
   *
   * @param n the number of vertices
   * @param edges pairs of vertex indices; self-loops and repeated edges are allowed
   * @return <code>null</code> if the graph isn't planar
   */
  static double[][] coordinates(int n, List<int[]> edges) {
    if (n == 1) {
      return new double[][] {{0.0, 0.0}};
    }
    if (n == 2) {
      return new double[][] {{0.0, 0.0}, {1.0, 0.0}};
    }
    Graph<Integer, DefaultEdge> graph = new SimpleGraph<Integer, DefaultEdge>(DefaultEdge.class);
    for (int v = 0; v < n; v++) {
      graph.addVertex(v);
    }
    for (int[] e : edges) {
      if (e[0] != e[1]) {
        graph.addEdge(e[0], e[1]);
      }
    }
    PlanarityTestingAlgorithm<Integer, DefaultEdge> inspector =
        new BoyerMyrvoldPlanarityInspector<Integer, DefaultEdge>(graph);
    if (!inspector.isPlanar()) {
      return null;
    }
    PlanarityTestingAlgorithm.Embedding<Integer, DefaultEdge> embedding = inspector.getEmbedding();
    List<List<Integer>> rotation = new ArrayList<List<Integer>>(n);
    for (int v = 0; v < n; v++) {
      List<Integer> around = new ArrayList<Integer>();
      for (DefaultEdge e : embedding.getEdgesAround(v)) {
        around.add(Graphs.getOppositeVertex(graph, e, v));
      }
      rotation.add(around);
    }
    List<Integer> neighboursOf0 = Graphs.neighborListOf(graph, 0);
    biconnect(graph, rotation);
    List<int[]> faces = faces(rotation);
    int outer = 0;
    for (int f = 1; f < faces.size(); f++) {
      int length = faces.get(f).length;
      int outerLength = faces.get(outer).length;
      if (length > outerLength || (length == outerLength
          && !betweenExtremes(faces.get(outer), neighboursOf0)
          && betweenExtremes(faces.get(f), neighboursOf0))) {
        outer = f;
      }
    }
    boolean tie = false;
    for (int f = 0; f < faces.size(); f++) {
      tie |= f != outer && faces.get(f).length == faces.get(outer).length;
    }
    boolean onOuterFace = false;
    for (int v : faces.get(outer)) {
      onOuterFace |= v == 0;
    }
    boolean towardsLarger =
        onOuterFace && !(tie && betweenExtremes(faces.get(outer), neighboursOf0));
    return tutte(n, rotation, faces, outer, towardsLarger);
  }

  /**
   * Add chords inside faces until the graph is biconnected: for two consecutive neighbours
   * <code>u, w</code> of a vertex <code>v</code> whose edges to <code>v</code> lie in different
   * blocks the chord <code>u - w</code> goes into the face of the corner <code>u, v, w</code>,
   * which merges the two blocks.
   */
  private static void biconnect(Graph<Integer, DefaultEdge> graph, List<List<Integer>> rotation) {
    int n = rotation.size();
    // the block of every edge, as a key "min,max"
    Map<Long, Integer> blockOf = new HashMap<Long, Integer>();
    int blocks = 0;
    for (Graph<Integer, DefaultEdge> block : new BiconnectivityInspector<Integer, DefaultEdge>(
        graph).getBlocks()) {
      for (DefaultEdge e : block.edgeSet()) {
        blockOf.put(key(graph.getEdgeSource(e), graph.getEdgeTarget(e)), blocks);
      }
      blocks++;
    }
    int[] parent = new int[blocks];
    for (int i = 0; i < blocks; i++) {
      parent[i] = i;
    }
    EvalEngine engine = EvalEngine.get();
    for (int v = 0; v < n; v++) {
      engine.checkTimeLimit();
      List<Integer> around = rotation.get(v);
      if (around.size() < 2) {
        continue;
      }
      // walk around v from its smallest neighbour in the graph towards the one of the two vertices
      // next to it that is a neighbour in the graph (not the end of a chord), or the smaller one;
      // the rotation of v itself doesn't change, only those of its neighbours
      int size = around.size();
      int start = -1;
      for (int i = 0; i < size; i++) {
        int u = around.get(i);
        if (graph.containsEdge(v, u) && (start < 0 || u < around.get(start))) {
          start = i;
        }
      }
      int previous = around.get((start + size - 1) % size);
      int next = around.get((start + 1) % size);
      boolean previousInGraph = graph.containsEdge(v, previous);
      boolean nextInGraph = graph.containsEdge(v, next);
      boolean backwards =
          previousInGraph == nextInGraph ? previous < next : previousInGraph;
      int step = backwards ? size - 1 : 1;
      for (int i = 0; i < size - 1; i++) {
        int u = around.get((start + i * step) % size);
        int w = around.get((start + (i + 1) * step) % size);
        int bu = find(parent, blockOf.get(key(v, u)));
        int bw = find(parent, blockOf.get(key(v, w)));
        if (u == w || bu == bw) {
          continue;
        }
        parent[bu] = bw;
        blockOf.put(key(u, w), bw);
        if (step == 1) {
          // in the face u -> v -> w the new dart w -> u follows v -> w and u -> v follows w -> u
          List<Integer> aroundW = rotation.get(w);
          aroundW.add(aroundW.indexOf(v) + 1, u);
          List<Integer> aroundU = rotation.get(u);
          aroundU.add(aroundU.indexOf(v), w);
        } else {
          // the same corner seen from the other side: the face w -> v -> u
          List<Integer> aroundU = rotation.get(u);
          aroundU.add(aroundU.indexOf(v) + 1, w);
          List<Integer> aroundW = rotation.get(w);
          aroundW.add(aroundW.indexOf(v), u);
        }
      }
    }
  }

  private static int find(int[] parent, int i) {
    while (parent[i] != i) {
      parent[i] = parent[parent[i]];
      i = parent[i];
    }
    return i;
  }

  private static long key(int a, int b) {
    return a < b ? ((long) a << 32) | b : ((long) b << 32) | a;
  }

  /**
   * The faces of the embedding as cycles of vertices: the dart <code>b -&gt; c</code> follows
   * <code>a -&gt; b</code> where <code>c</code> comes after <code>a</code> around <code>b</code>.
   */
  private static List<int[]> faces(List<List<Integer>> rotation) {
    int n = rotation.size();
    Map<Long, Boolean> visited = new HashMap<Long, Boolean>();
    List<int[]> faces = new ArrayList<int[]>();
    for (int a = 0; a < n; a++) {
      for (int b : rotation.get(a)) {
        if (visited.containsKey(dart(a, b))) {
          continue;
        }
        List<Integer> face = new ArrayList<Integer>();
        int x = a;
        int y = b;
        while (!visited.containsKey(dart(x, y))) {
          visited.put(dart(x, y), Boolean.TRUE);
          face.add(x);
          List<Integer> around = rotation.get(y);
          int z = around.get((around.indexOf(x) + 1) % around.size());
          x = y;
          y = z;
        }
        faces.add(face.stream().mapToInt(Integer::intValue).toArray());
      }
    }
    return faces;
  }

  private static long dart(int a, int b) {
    return ((long) a << 32) | b;
  }

  /**
   * Tutte's embedding: the outer face on a regular polygon and every inner vertex at the barycentre
   * of its neighbours.
   *
   * @param towardsLarger whether the outer face goes clockwise from its first vertex to the larger
   *        of its two neighbours, otherwise to the smaller one
   */
  private static double[][] tutte(int n, List<List<Integer>> rotation, List<int[]> faces,
      int outer, boolean towardsLarger) {
    int total = n;
    List<List<Integer>> neighbours = new ArrayList<List<Integer>>(total);
    for (int v = 0; v < n; v++) {
      neighbours.add(new ArrayList<Integer>(rotation.get(v)));
    }
    double[][] points = new double[total][];
    boolean[] fixed = new boolean[total];
    int[] cycle = outerCycle(faces.get(outer), towardsLarger);
    for (int k = 0; k < cycle.length; k++) {
      double angle = Math.PI / 2.0 - 2.0 * Math.PI * k / cycle.length;
      points[cycle[k]] = new double[] {Math.cos(angle), Math.sin(angle)};
      fixed[cycle[k]] = true;
    }
    // the free vertices and their positions in the system
    int[] position = new int[total];
    int free = 0;
    for (int v = 0; v < total; v++) {
      position[v] = fixed[v] ? -1 : free++;
    }
    for (int coordinate = 0; coordinate < 2; coordinate++) {
      double[] b = new double[free];
      for (int v = 0; v < total; v++) {
        if (!fixed[v]) {
          for (int w : neighbours.get(v)) {
            if (fixed[w]) {
              b[position[v]] += points[w][coordinate];
            }
          }
        }
      }
      double[] x = conjugateGradient(neighbours, fixed, position, b);
      for (int v = 0; v < total; v++) {
        if (!fixed[v]) {
          if (points[v] == null) {
            points[v] = new double[2];
          }
          points[v][coordinate] = x[position[v]];
        }
      }
    }
    double[][] result = new double[n][];
    System.arraycopy(points, 0, result, 0, n);
    return result;
  }

  /**
   * Whether vertex <code>0</code> lies on the face between its smallest and its largest neighbour.
   */
  private static boolean betweenExtremes(int[] face, List<Integer> neighboursOf0) {
    if (neighboursOf0.size() < 2) {
      return false;
    }
    int min = Integer.MAX_VALUE;
    int max = Integer.MIN_VALUE;
    for (int v : neighboursOf0) {
      min = Math.min(min, v);
      max = Math.max(max, v);
    }
    int length = face.length;
    for (int k = 0; k < length; k++) {
      if (face[k] == 0) {
        int previous = face[(k + length - 1) % length];
        int next = face[(k + 1) % length];
        if ((previous == min && next == max) || (previous == max && next == min)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The face rotated to start at its smallest vertex, followed by the larger (or the smaller) of
   * its two neighbours on the face.
   */
  private static int[] outerCycle(int[] face, boolean towardsLarger) {
    int length = face.length;
    int start = 0;
    for (int k = 1; k < length; k++) {
      if (face[k] < face[start]) {
        start = k;
      }
    }
    int previous = face[(start + length - 1) % length];
    int next = face[(start + 1) % length];
    boolean reverse = length > 2 && (towardsLarger ? previous > next : previous < next);
    int[] cycle = new int[length];
    for (int k = 0; k < length; k++) {
      cycle[k] = reverse ? face[(start - k + length) % length] : face[(start + k) % length];
    }
    return cycle;
  }

  /**
   * Solve <code>deg(v) x(v) - sum of x(w) over the free neighbours w = b(v)</code> for the free
   * vertices; the matrix is symmetric and positive definite.
   */
  private static double[] conjugateGradient(List<List<Integer>> neighbours, boolean[] fixed,
      int[] position, double[] b) {
    int m = b.length;
    double[] x = new double[m];
    double[] r = b.clone();
    double[] p = r.clone();
    double rr = dot(r, r);
    EvalEngine engine = EvalEngine.get();
    for (int iteration = 0; iteration < 10 * m + 100 && rr > 1.0e-26; iteration++) {
      engine.checkTimeLimit();
      double[] ap = new double[m];
      for (int v = 0; v < neighbours.size(); v++) {
        if (fixed[v]) {
          continue;
        }
        int i = position[v];
        double sum = neighbours.get(v).size() * p[i];
        for (int w : neighbours.get(v)) {
          if (!fixed[w]) {
            sum -= p[position[w]];
          }
        }
        ap[i] = sum;
      }
      double alpha = rr / dot(p, ap);
      for (int i = 0; i < m; i++) {
        x[i] += alpha * p[i];
        r[i] -= alpha * ap[i];
      }
      double next = dot(r, r);
      double beta = next / rr;
      rr = next;
      for (int i = 0; i < m; i++) {
        p[i] = r[i] + beta * p[i];
      }
    }
    return x;
  }

  private static double dot(double[] a, double[] b) {
    double sum = 0.0;
    for (int i = 0; i < a.length; i++) {
      sum += a[i] * b[i];
    }
    return sum;
  }
}
