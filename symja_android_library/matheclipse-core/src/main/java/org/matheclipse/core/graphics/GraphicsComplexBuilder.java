package org.matheclipse.core.graphics;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A builder utility to construct highly optimized GraphicsComplex objects. Separating coordinates
 * from topology drastically reduces AST sizes and ensures smooth VertexNormal interpolation across
 * adjacent faces in WebGL.
 */
public class GraphicsComplexBuilder {

  private IASTAppendable vertices;
  private IASTAppendable normals;
  private IASTAppendable colors;
  private IASTAppendable polygonIndices;
  private final IASTAppendable otherPrimitives;
  private final Map<String, Integer> vertexMap;
  /** The coordinates of the vertices in the order they were added. */
  private final List<double[]> coordinates;
  /** The part of the surface which each vertex belongs to, see {@link #addVertex}. */
  private final List<Integer> parts = new ArrayList<>();

  private int vertexCounter;
  private final boolean useNormals;
  /** See {@link #removeNormals()}. */
  private boolean withoutNormals = false;
  private final boolean useColors;
  /** Whether a vertex has got a colour. */
  private boolean colored = false;
  private final IASTAppendable styles;
  /** The scaling of the space which the vertices are given in, <code>null</code> for none. */
  private AxisScaling[] scaling = null;

  /**
   * Defines styling primitives (e.g. RGBColor, EdgeForm) that should be prepended before the
   * geometry in the final GraphicsComplex.
   */
  public void setStyle(IExpr... styleExprs) {
    for (IExpr style : styleExprs) {
      styles.append(style);
    }
  }

  /**
   * The vertices, normals and polygons of this builder are given after a scaling of the axes, where
   * the surface is smooth and its mesh is evenly spaced. {@link #build()} writes the coordinates
   * before the scaling, which a <code>Graphics3D</code> with <code>ScalingFunctions</code> has.
   */
  public void setScaling(AxisScaling[] axisScaling) {
    this.scaling = AxisScaling.isIdentity(axisScaling) ? null : axisScaling;
  }

  /** The coordinates before the scaling of a point given after it. */
  public double[] unscaled(double[] point) {
    return scaling == null ? point
        : new double[] {scaling[0].invert(point[0]), scaling[1].invert(point[1]),
            scaling[2].invert(point[2])};
  }

  /** The place of the coordinate <code>x</code> on an axis after the scaling. */
  public double scaled(int axis, double x) {
    return scaling == null ? x : scaling[axis].apply(x);
  }

  /** The coordinates of vertex {@code index}, counted from one, before the scaling. */
  public double[] unscaledCoordinatesOf(int index) {
    return unscaled(coordinatesOf(index));
  }

  /** Write the vertices, normals and polygons in the coordinates before the scaling. */
  private void removeScaling() {
    final int size = vertices.argSize();
    final IASTAppendable points = F.ListAlloc(size);
    final IASTAppendable directions = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      final double[] point = unscaledCoordinatesOf(i);
      points.append(F.List(F.num(point[0]), F.num(point[1]), F.num(point[2])));
      if (useNormals) {
        final double[] n = AxisScaling.unscaledNormal(scaling, normalOf(i), point);
        directions.append(F.List(F.num(n[0]), F.num(n[1]), F.num(n[2])));
      }
    }
    if (AxisScaling.isMirrored(scaling, unscaledCoordinatesOf(1))) {
      final IASTAppendable turned = F.ListAlloc(polygonIndices.argSize());
      for (IExpr face : polygonIndices) {
        turned.append(((IAST) face).reverse(F.ListAlloc(face.argSize())));
      }
      polygonIndices = turned;
    }
    vertices = points;
    if (useNormals) {
      normals = directions;
    }
    scaling = null;
  }

  /**
   * Assembles the final GraphicsComplex AST.
   * 
   * @return The AST expression or F.NIL if no vertices were added.
   */
  public IExpr build() {
    if (vertices.argSize() == 0) {
      return F.NIL;
    }
    if (scaling != null) {
      removeScaling();
    }

    IASTAppendable gc = F.ast(S.GraphicsComplex);
    gc.append(vertices);

    // the styles, one polygon group and the other primitives
    IASTAppendable allPrimitives =
        F.ListAlloc(styles.argSize() + otherPrimitives.argSize() + 1);

    // Prepend styles (Color, EdgeForm, Opacity, etc.)
    for (int i = 1; i <= styles.argSize(); i++) {
      allPrimitives.append(styles.get(i));
    }

    // Append geometry
    if (polygonIndices.argSize() > 0) {
      allPrimitives.append(F.Polygon(polygonIndices));
    }
    if (styles.has(S.Opacity, true)) {
      // the lines on a translucent surface don't take its opacity; a directive holds for the lines
      // and the other primitives after it
      final IASTAppendable lines = F.ListAlloc(otherPrimitives.argSize());
      for (IExpr primitive : otherPrimitives) {
        final boolean isDirective = GraphicsOptions.isDirective(primitive);
        if (isDirective || isLine(primitive)) {
          lines.append(primitive);
        }
        if (isDirective || !isLine(primitive)) {
          allPrimitives.append(primitive);
        }
      }
      lines.append(1, allPrimitives);
      gc.append(lines);
    } else {
      allPrimitives.appendArgs(otherPrimitives);
      gc.append(allPrimitives);
    }

    if (useNormals && !withoutNormals && normals.argSize() > 0) {
      gc.append(F.Rule(S.VertexNormals, normals));
    }
    if (vertexColorList.isPresent()) {
      gc.append(F.Rule(S.VertexColors, vertexColorList));
    } else if (colored) {
      gc.append(F.Rule(S.VertexColors, colors));
    }

    return gc;
  }

  /** Whether <code>primitive</code> is a <code>Line</code>, alone or last in a list of styles. */
  private static boolean isLine(IExpr primitive) {
    return primitive.isAST(S.Line)
        || (primitive.isList() && primitive.argSize() > 0
            && ((IAST) primitive).last().isAST(S.Line));
  }

  public GraphicsComplexBuilder(boolean useNormals, boolean useColors) {
    this.vertices = F.ListAlloc();
    this.normals = useNormals ? F.ListAlloc() : null;
    this.colors = useColors ? F.ListAlloc() : null;
    this.polygonIndices = F.ListAlloc();
    this.otherPrimitives = F.ListAlloc();
    this.vertexMap = new HashMap<>();
    this.coordinates = new ArrayList<>();
    this.vertexCounter = 1;
    this.useNormals = useNormals;
    this.useColors = useColors;
    this.styles = F.ListAlloc();
  }

  /**
   * Reserve the space for a surface which adds at most <code>vertexCount</code> vertices and
   * <code>polygonCount</code> polygons. Only an empty builder is sized, a builder which already
   * holds a surface keeps growing.
   */
  public void reserve(long vertexCount, long polygonCount) {
    if (vertices.isEmpty() && polygonIndices.isEmpty()) {
      final int capacity = F.allocAtMost(vertexCount);
      vertices = F.ListAlloc(capacity);
      if (useNormals) {
        normals = F.ListAlloc(capacity);
      }
      if (useColors) {
        colors = F.ListAlloc(capacity);
      }
      polygonIndices = F.ListAlloc(F.allocAtMost(polygonCount));
    }
  }

  /**
   * Adds a vertex to the pool, automatically welding it to existing vertices to guarantee a
   * seamless continuous mesh for lighting calculation.
   */
  public int addVertex(double x, double y, double z, double[] normal, IExpr color) {
    return addVertex(0, x, y, z, normal, color);
  }

  /**
   * Adds a vertex of one <code>part</code> of a surface. It is welded to the vertices of the same
   * part only, so that two parts which meet in a sharp edge keep their own normals there.
   */
  public int addVertex(int part, double x, double y, double z, double[] normal, IExpr color) {
    // Scaled rounding eliminates microscopic floating-point seam gaps
    long kx = Math.round(x * 1e5);
    long ky = Math.round(y * 1e5);
    long kz = Math.round(z * 1e5);
    String key = part == 0 ? kx + "_" + ky + "_" + kz : kx + "_" + ky + "_" + kz + "_" + part;

    if (!vertexMap.containsKey(key)) {
      vertexMap.put(key, vertexCounter++);
      vertices.append(F.List(F.num(x), F.num(y), F.num(z)));
      coordinates.add(new double[] {x, y, z});
      parts.add(part);

      // the normal and colour lists are indexed by vertex number, so a vertex without one still
      // has to contribute an entry or everything after it refers to the wrong point
      if (useNormals) {
        normals.append(normal != null && normal.length >= 3
            ? F.List(F.num(normal[0]), F.num(normal[1]), F.num(normal[2]))
            : F.List(F.C0, F.C0, F.C1));
      }
      if (useColors) {
        colors.append(color != null ? color : S.Automatic);
        colored |= color != null;
      }
    }
    return vertexMap.get(key);
  }

  /**
   * The colours of all vertices at once, which take the place of the colours given with
   * {@link #addVertex}; {@link F#NIL} for those.
   */
  private IAST vertexColorList = F.NIL;

  /**
   * Give every vertex added so far its colour, in the order the vertices were added; written as the
   * <code>VertexColors</code> of the complex.
   */
  public void setVertexColors(IAST colorList) {
    this.vertexColorList = colorList;
  }

  /** The number of vertices added so far. */
  public int vertexCount() {
    return coordinates.size();
  }

  /** The normal of vertex {@code index}, counted from one, or {@code null} when there is none. */
  public double[] normalOf(int index) {
    if (normals == null || index < 1 || index > normals.argSize()) {
      return null;
    }
    IAST normal = (IAST) normals.get(index);
    return new double[] {normal.arg1().evalf(), normal.arg2().evalf(), normal.arg3().evalf()};
  }

  /** The part of the surface which vertex {@code index}, counted from one, belongs to. */
  public int partOf(int index) {
    return parts.get(index - 1);
  }

  /** Replace the normal of vertex {@code index}, given before the scaling of the space. */
  public void setUnscaledNormal(int index, double[] normal) {
    if (useNormals) {
      final double[] n = scaling == null ? normal
          : AxisScaling.scaledNormal(scaling, normal, unscaledCoordinatesOf(index));
      normals.set(index, F.List(F.num(n[0]), F.num(n[1]), F.num(n[2])));
    }
  }

  /** Whether the surface is written with normals. */
  public boolean hasNormals() {
    return useNormals && !withoutNormals;
  }

  /**
   * Give each vertex the mean direction of the polygons around it, weighted by their areas. For a
   * surface which is known by its polygons only.
   */
  public void averageNormals() {
    if (!useNormals) {
      return;
    }
    final double[][] sums = new double[vertexCount()][3];
    for (int p = 1; p <= polygonCount(); p++) {
      final int[] face = polygon(p);
      final double[] origin = coordinatesOf(face[0]);
      for (int k = 1; k + 1 < face.length; k++) {
        final double[] n = Vec3.cross(Vec3.subtract(coordinatesOf(face[k]), origin),
            Vec3.subtract(coordinatesOf(face[k + 1]), origin));
        for (int v : face) {
          for (int c = 0; c < 3; c++) {
            sums[v - 1][c] += n[c];
          }
        }
      }
    }
    for (int v = 0; v < sums.length; v++) {
      final double[] n = sums[v];
      final double length = Vec3.length(n);
      if (length > 0.0) {
        normals.set(v + 1,
            F.List(F.num(n[0] / length), F.num(n[1] / length), F.num(n[2] / length)));
      }
    }
  }

  /** Write the surface without normals. */
  public void removeNormals() {
    withoutNormals = true;
  }

  /** The colour of vertex {@code index}, counted from one, or {@code null} when there is none. */
  public IExpr colorOf(int index) {
    if (colors == null || index < 1 || index > colors.argSize()) {
      return null;
    }
    IExpr color = colors.get(index);
    return color == S.Automatic ? null : color;
  }

  /** The sorted vertex numbers of every polygon added so far. */
  private final Set<IntBuffer> polygonKeys = new HashSet<>();

  /**
   * Whether no polygon with these vertices was added before.
   *
   * <p>
   * A parametrisation can run over its surface twice, a sphere for example with both angles from 0
   * to 2*Pi. The second sheet has the vertices of the first one, and its faces the other winding.
   * Drawn as well it would fight with the first sheet for every pixel, and the shared normals would
   * point away from its front.
   */
  private boolean isNew(int... indices) {
    final int[] key = indices.clone();
    Arrays.sort(key);
    return polygonKeys.add(IntBuffer.wrap(key));
  }

  /**
   * Append a triangle face to the shared polygon group, unless it lies there already.
   */
  public void addPolygon(int v1, int v2, int v3) {
    if (isNew(v1, v2, v3)) {
      polygonIndices.append(F.List(F.ZZ(v1), F.ZZ(v2), F.ZZ(v3)));
    }
  }

  /**
   * Append an arbitrary n-gon face, unless it lies there already.
   */
  public void addPolygon(int[] indices) {
    if (!isNew(indices)) {
      return;
    }
    IASTAppendable polyArgs = F.ListAlloc(indices.length);
    for (int idx : indices) {
      polyArgs.append(F.ZZ(idx));
    }
    polygonIndices.append(polyArgs);
  }

  /**
   * Append independent primitives like Point or Line that rely on the index map.
   */
  public void addPrimitive(IExpr primitive) {
    otherPrimitives.append(primitive);
  }

  /** The primitives and directives added with {@link #addPrimitive}. */
  public IAST primitives() {
    return otherPrimitives;
  }

  /** The relative distance from a plane up to which a point counts as being in it. */
  private static final double PLANE_TOLERANCE = 1.0e-8;

  /**
   * The curves in which the plane {@code coordinate[axis] == value} cuts the polygons added so far,
   * each as a list of coordinate triples.
   *
   * <p>
   * A polygon edge whose ends lie on different sides of the plane is cut at the point found by
   * linear interpolation; an edge is identified by its two vertex numbers, so the polygons on
   * either side of it share the cut point and the pieces join into curves. A point which is in the
   * plane up to rounding counts as one behind it, so a face in the plane is not cut across.
   *
   * @param axis {@code 0}, {@code 1} or {@code 2} for the x, y or z coordinate
   * @return the curves, each with at least two points
   */
  public List<List<double[]>> planeSections(int axis, double value) {
    // the cut points by edge, and for every cut point the (at most two) cut points it is joined to
    Map<Long, double[]> points = new HashMap<>();
    Map<Long, List<Long>> neighbours = new LinkedHashMap<>();
    long[] cut = new long[2];
    double largest = Math.abs(value);
    for (double[] point : coordinates) {
      largest = Math.max(largest, Math.abs(point[axis]));
    }
    final double before = -PLANE_TOLERANCE * largest;
    for (int p = 1; p <= polygonIndices.argSize(); p++) {
      IAST polygon = (IAST) polygonIndices.get(p);
      int corners = polygon.argSize();
      int cuts = 0;
      for (int k = 1; k <= corners && cuts <= 2; k++) {
        int a = polygon.get(k).toIntDefault();
        int b = polygon.get(k % corners + 1).toIntDefault();
        double[] pa = coordinates.get(a - 1);
        double[] pb = coordinates.get(b - 1);
        double da = pa[axis] - value;
        double db = pb[axis] - value;
        if ((da < before) == (db < before)) {
          continue;
        }
        long key = ((long) Math.min(a, b) << 32) | Math.max(a, b);
        if (!points.containsKey(key)) {
          double t = Math.max(0.0, Math.min(1.0, da / (da - db)));
          points.put(key, new double[] {pa[0] + t * (pb[0] - pa[0]), pa[1] + t * (pb[1] - pa[1]),
              pa[2] + t * (pb[2] - pa[2])});
        }
        if (cuts < 2) {
          cut[cuts] = key;
        }
        cuts++;
      }
      if (cuts == 2) {
        neighbours.computeIfAbsent(cut[0], k -> new ArrayList<>(2)).add(cut[1]);
        neighbours.computeIfAbsent(cut[1], k -> new ArrayList<>(2)).add(cut[0]);
      }
    }
    // join the segments into curves, starting from the open ends so that a curve that is not
    // closed is traced from one end to the other
    List<List<double[]>> curves = new ArrayList<>();
    java.util.Set<Long> visited = new java.util.HashSet<>();
    for (int pass = 0; pass < 2; pass++) {
      for (Map.Entry<Long, List<Long>> entry : neighbours.entrySet()) {
        Long start = entry.getKey();
        if (visited.contains(start) || (pass == 0 && entry.getValue().size() != 1)) {
          continue;
        }
        List<double[]> curve = new ArrayList<>();
        Long current = start;
        Long previous = null;
        while (current != null && visited.add(current)) {
          curve.add(points.get(current));
          Long next = null;
          for (Long candidate : neighbours.get(current)) {
            if (!candidate.equals(previous) && !visited.contains(candidate)) {
              next = candidate;
              break;
            }
          }
          if (next == null && pass == 1 && curve.size() > 2
              && neighbours.get(current).contains(start)) {
            // a closed curve returns to its first point
            curve.add(points.get(start));
          }
          previous = current;
          current = next;
        }
        if (curve.size() >= 2) {
          curves.add(curve);
        }
      }
    }
    return curves;
  }

  /** Take the polygons added so far out of the shared group, each as its vertex numbers. */
  public List<int[]> removePolygons() {
    List<int[]> polygons = new ArrayList<>(polygonCount());
    for (int p = 1; p <= polygonCount(); p++) {
      polygons.add(polygon(p));
    }
    polygonIndices = F.ListAlloc();
    polygonKeys.clear();
    return polygons;
  }

  /** The number of polygons added so far. */
  public int polygonCount() {
    return polygonIndices.argSize();
  }

  /** The vertex numbers of polygon {@code p}, counted from one. */
  public int[] polygon(int p) {
    IAST polygon = (IAST) polygonIndices.get(p);
    int[] indices = new int[polygon.argSize()];
    for (int k = 0; k < indices.length; k++) {
      indices[k] = polygon.get(k + 1).toIntDefault();
    }
    return indices;
  }

  /** The coordinates {@code {x, y, z}} of vertex {@code index}, counted from one. */
  public double[] coordinatesOf(int index) {
    return coordinates.get(index - 1);
  }

  /**
   * The rim of an open surface as curves of vertex numbers: the {@link #openEdges() open edges}
   * joined where they meet. A closed rim returns to its first vertex.
   */
  public List<int[]> openEdgeLoops() {
    return joinEdges(openEdges());
  }

  /**
   * Edges given as pairs <code>{a, b}</code> of vertex numbers, joined into curves where they meet:
   * a curve with ends is traced from one of them, a closed one returns to its first vertex.
   *
   * @param edges the list of edges
   * @return the curves as lists of vertex numbers
   */
  public static List<int[]> joinEdges(IAST edges) {
    Map<Integer, List<Integer>> neighbours = new LinkedHashMap<>();
    for (IExpr edge : edges) {
      int a = edge.first().toIntDefault();
      int b = edge.second().toIntDefault();
      neighbours.computeIfAbsent(a, k -> new ArrayList<>(2)).add(b);
      neighbours.computeIfAbsent(b, k -> new ArrayList<>(2)).add(a);
    }
    List<int[]> curves = new ArrayList<>();
    java.util.Set<Long> used = new java.util.HashSet<>();
    // the curves which end somewhere are traced from an end, then the closed ones
    for (int pass = 0; pass < 2; pass++) {
      for (Map.Entry<Integer, List<Integer>> entry : neighbours.entrySet()) {
        int start = entry.getKey();
        if (pass == 0 && entry.getValue().size() % 2 == 0) {
          continue;
        }
        while (true) {
          List<Integer> curve = new ArrayList<>();
          curve.add(start);
          int current = start;
          while (true) {
            Integer next = null;
            for (Integer candidate : neighbours.get(current)) {
              long key = ((long) Math.min(current, candidate) << 32) | Math.max(current, candidate);
              if (used.add(key)) {
                next = candidate;
                break;
              }
            }
            if (next == null) {
              break;
            }
            curve.add(next);
            current = next;
          }
          if (curve.size() < 2) {
            break;
          }
          curves.add(curve.stream().mapToInt(Integer::intValue).toArray());
        }
      }
    }
    return curves;
  }

  /**
   * The rim of an open surface as a <code>Line</code> of vertex numbers: one curve as a list of
   * numbers, several as a list of such lists. {@link F#NIL} if the surface is closed.
   */
  public IExpr openEdgeLine() {
    List<int[]> loops = openEdgeLoops();
    final double[] size = sizeOf(coordinates);
    loops.removeIf(loop -> isPoint(loop, size));
    if (loops.isEmpty()) {
      return F.NIL;
    }
    IASTAppendable lines = F.ListAlloc(loops.size());
    for (int[] loop : loops) {
      lines.append(F.mapRange(0, loop.length, k -> F.ZZ(loop[k])));
    }
    return F.Line(lines.argSize() == 1 ? lines.arg1() : lines);
  }

  /** The size of a rim, as a part of the size of the surface, which is seen as a dot. */
  private static final double POINT_SIZE = 1.0e-3;

  /**
   * Whether a closed curve is nothing but a point, where a solid touches the box for example.
   *
   * @param size the size of the surface along each axis
   */
  private boolean isPoint(int[] loop, double[] size) {
    if (loop[0] != loop[loop.length - 1]) {
      return false;
    }
    final double[] curve = sizeOf(Arrays.stream(loop).mapToObj(this::coordinatesOf).toList());
    for (int axis = 0; axis < 3; axis++) {
      if (curve[axis] > POINT_SIZE * size[axis]) {
        return false;
      }
    }
    return true;
  }

  /** The size of the box around some points along each axis. */
  private static double[] sizeOf(List<double[]> points) {
    final double[] size = new double[3];
    for (int axis = 0; axis < 3; axis++) {
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;
      for (double[] p : points) {
        min = Math.min(min, p[axis]);
        max = Math.max(max, p[axis]);
      }
      size[axis] = max - min;
    }
    return size;
  }

  /**
   * The edges that belong to one polygon only, as pairs of vertex numbers: the rim of an open
   * surface. An edge two polygons share lies inside the surface; welding the vertices in
   * {@link #addVertex} is what makes neighbouring polygons share their edges at all.
   */
  public IASTAppendable openEdges() {
    Map<Long, Integer> uses = new LinkedHashMap<>();
    for (int p = 1; p <= polygonIndices.argSize(); p++) {
      IAST polygon = (IAST) polygonIndices.get(p);
      int corners = polygon.argSize();
      for (int k = 1; k <= corners; k++) {
        int a = polygon.get(k).toIntDefault();
        int b = polygon.get(k % corners + 1).toIntDefault();
        if (a == b) {
          // a corner repeated by welding is no edge
          continue;
        }
        long key = ((long) Math.min(a, b) << 32) | Math.max(a, b);
        uses.merge(key, 1, Integer::sum);
      }
    }
    IASTAppendable edges = F.ListAlloc();
    for (Map.Entry<Long, Integer> entry : uses.entrySet()) {
      if (entry.getValue() == 1) {
        long key = entry.getKey();
        edges.append(F.List(F.ZZ((int) (key >>> 32)), F.ZZ((int) key)));
      }
    }
    return edges;
  }

}
