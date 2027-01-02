package org.matheclipse.core.builtin.graphics3d;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The patches <code>MeshShading</code> paints: the mesh lines of the mesh functions divide a
 * surface, and the patches between them take the shades in turn - a list for one function, a matrix
 * indexed by the band of each function for two.
 *
 * <p>
 * The faces of the surface are cut along the mesh lines, so a patch ends at its line whatever the
 * sampling is, and the faces of one shade are written as one polygon group in the style of the
 * shade.
 */
final class MeshPatches implements Plot3DTools.CellFaces {

  /** The number of mesh lines in each direction when <code>Mesh</code> is automatic. */
  private static final int AUTOMATIC_LINES = 15;

  /** A face: its vertex numbers and at each of them the value of every mesh function. */
  private record Face(int[] vertices, double[][] values) {
  }

  private final GraphicsComplexBuilder builder;
  private final IAST shading;
  /** The levels of each mesh function in ascending order. */
  private final double[][] levels;
  /** The value of each mesh function at the samples of the surface. */
  private final double[][][] samples;
  /** The faces of each shade in the order the shades were first used. */
  private final Map<IExpr, IASTAppendable> groups = new LinkedHashMap<>();
  /** The mesh lines of each level of each function, as pairs of vertex numbers. */
  private final IASTAppendable[][] segments;

  private MeshPatches(GraphicsComplexBuilder builder, IExpr shading, double[][][] samples,
      IExpr mesh) {
    this.builder = builder;
    this.shading = (IAST) shading;
    this.samples = samples;
    this.levels = new double[samples.length][];
    this.segments = new IASTAppendable[samples.length][];
    for (int k = 0; k < samples.length; k++) {
      levels[k] = Arrays.stream(Plot3DTools.meshLevels(mesh, k, samples[k])).sorted().distinct()
          .toArray();
      segments[k] = new IASTAppendable[levels[k].length];
      Arrays.setAll(segments[k], i -> F.ListAlloc());
    }
  }

  /**
   * Whether <code>MeshShading</code> paints the surface.
   *
   * <p>
   * Explicit mesh functions (not <code>None</code> or an empty list) are painted between their
   * lines. The default mesh runs in two directions, so it takes a matrix of shades. In both cases
   * the mesh must not be <code>None</code> or <code>False</code>. A count of zero still counts: the
   * surface is one patch.
   *
   * @param options the option values of a surface plot, see {@link Plot3DTools#surfaceExtras}
   */
  static boolean paints(IExpr[] options) {
    IExpr shades = options[Plot3DTools.X_MESH_SHADING];
    IExpr mesh = options[Plot3DTools.X_MESH];
    IExpr functions = options[Plot3DTools.X_MESH_FUNCTIONS];
    if (!shades.isNonEmptyList() || mesh.isNone() || mesh.isFalse()) {
      return false;
    }
    if (functions == S.Automatic) {
      return shades.first().isNonEmptyList();
    }
    return !functions.isNone() && !(functions.isList() && functions.argSize() == 0);
  }

  /**
   * Whether the shades cover the whole surface, so that no colour of a <code>ColorFunction</code>
   * is seen. A patch whose shade is <code>Automatic</code> or has no colour, like
   * <code>Opacity(0.5)</code>, keeps the colours of the function.
   */
  static boolean hidesColors(IExpr[] options) {
    return paints(options) && !keepsColors(options[Plot3DTools.X_MESH_SHADING]);
  }

  private static boolean keepsColors(IExpr shade) {
    return shade.isNonEmptyList() ? ((IAST) shade).exists(MeshPatches::keepsColors)
        : shade.isAutomatic() || GraphicsOptions.isColorlessStyle(shade);
  }

  /**
   * The patches of a surface over two parameters which <code>MeshShading</code>
   * {@link #paints(IExpr[]) paints}. The default mesh follows the parameters.
   *
   * @param points the sampled points, before a region is cut out of them
   * @param start the parameters at index zero
   * @param step the distance between two samples in each parameter
   * @param radius the last argument of a mesh function or <code>null</code> if there is none
   */
  static MeshPatches ofParameters(GraphicsComplexBuilder builder, double[][][] points,
      double[] start, double[] step, ToDoubleFunction<double[]> radius, IExpr[] options,
      EvalEngine engine) {
    IAST functions = functions(options, F.List(F.Function(F.Slot(4)), F.Function(F.Slot(5))));
    double[][][] samples = new double[functions.argSize()][][];
    for (int k = 0; k < samples.length; k++) {
      samples[k] = Plot3DTools.meshFunctionValues(points, functions.get(k + 1), start, step, radius,
          engine);
    }
    return new MeshPatches(builder, options[Plot3DTools.X_MESH_SHADING], samples,
        mesh(options, points.length, points[0].length));
  }

  /**
   * Paint the faces <code>builder</code> already holds, the surface of a function of
   * <code>x, y</code> which <code>MeshShading</code> {@link #paints(IExpr[]) paints}. The default
   * mesh follows these coordinates.
   *
   * @param nx the number of samples in the direction of <code>x</code>
   * @param ny the number of samples in the direction of <code>y</code>
   */
  static void paintGraph(GraphicsComplexBuilder builder, int nx, int ny, IExpr[] options,
      EvalEngine engine) {
    paint(builder, functions(options, F.List(F.Function(F.Slot1), F.Function(F.Slot2))),
        mesh(options, nx, ny), options, engine);
  }

  /**
   * Paint the faces <code>builder</code> already holds, any surface in space which
   * <code>MeshShading</code> {@link #paints(IExpr[]) paints}. The mesh functions are given the point.
   */
  static void paintSurface(GraphicsComplexBuilder builder, IExpr[] options, EvalEngine engine) {
    final IExpr lines = F.ZZ(AUTOMATIC_LINES);
    final IExpr mesh = options[Plot3DTools.X_MESH];
    paint(builder, functions(options, ContourPlot3D.axisMeshFunctions()),
        mesh.isAutomatic() ? F.List(lines, lines, lines) : mesh, options, engine);
  }

  private static void paint(GraphicsComplexBuilder builder, IAST functions, IExpr mesh,
      IExpr[] options, EvalEngine engine) {
    MeshPatches patches =
        ofGraph(builder, functions, options[Plot3DTools.X_MESH_SHADING], mesh, engine);
    for (int[] face : builder.removePolygons()) {
      engine.checkTimeLimit();
      patches.add(patches.face(face));
    }
    patches.draw(options);
  }

  /**
   * Draw the lines of the mesh functions on the faces which <code>builder</code> already holds, the
   * surface of a function of <code>x, y</code> or any other one in space.
   */
  static void traceGraph(GraphicsComplexBuilder builder, IExpr meshFunctions, IExpr mesh,
      IExpr meshStyle, EvalEngine engine) {
    if (mesh.isNone()) {
      return;
    }
    MeshPatches patches = ofGraph(builder,
        meshFunctions.isList() ? (IAST) meshFunctions : F.list(meshFunctions), F.CEmptyList, mesh,
        engine);
    int count = builder.polygonCount();
    for (int p = 1; p <= count; p++) {
      patches.trace(patches.face(builder.polygon(p)));
    }
    patches.draw(meshStyle, false);
  }

  /** The patches of a graph whose samples are all vertices of <code>builder</code> in one row. */
  private static MeshPatches ofGraph(GraphicsComplexBuilder builder, IAST functions,
      IExpr shading, IExpr mesh, EvalEngine engine) {
    double[][][] points = new double[1][builder.vertexCount()][];
    Arrays.setAll(points[0], v -> builder.unscaledCoordinatesOf(v + 1));
    double[][][] samples = new double[functions.argSize()][][];
    for (int k = 0; k < samples.length; k++) {
      samples[k] =
          Plot3DTools.meshFunctionValues(points, functions.get(k + 1), null, null, null, engine);
    }
    return new MeshPatches(builder, shading, samples, mesh);
  }

  /** A face of a graph. */
  private Face face(int[] vertices) {
    double[][] values = new double[vertices.length][samples.length];
    for (int c = 0; c < vertices.length; c++) {
      for (int k = 0; k < samples.length; k++) {
        values[c][k] = samples[k][0][vertices[c] - 1];
      }
    }
    return new Face(vertices, values);
  }

  private static IAST functions(IExpr[] options, IAST defaultFunctions) {
    IExpr functions = options[Plot3DTools.X_MESH_FUNCTIONS];
    if (functions == S.Automatic) {
      return defaultFunctions;
    }
    return functions.isList() ? (IAST) functions : F.list(functions);
  }

  /** The <code>Mesh</code> option with a number of lines for the default mesh functions. */
  private static IExpr mesh(IExpr[] options, int rows, int columns) {
    IExpr mesh = options[Plot3DTools.X_MESH];
    if (options[Plot3DTools.X_MESH_FUNCTIONS] != S.Automatic || mesh.isList() || mesh.isInteger()) {
      return mesh;
    }
    if (mesh == S.All) {
      // a line at every sample but the first and the last
      return F.List(F.ZZ(Math.max(0, rows - 2)), F.ZZ(Math.max(0, columns - 2)));
    }
    return F.List(F.ZZ(AUTOMATIC_LINES), F.ZZ(AUTOMATIC_LINES));
  }

  @Override
  public void add(int i, int j, int[] vertices, double[] positions) {
    if (i + 1 >= samples[0].length || j + 1 >= samples[0][0].length) {
      // the seam of a surface that closes on itself: the last sample is the first one again, so
      // this cell has no area
      return;
    }
    int[] ci = {i, i + 1, i + 1, i};
    int[] cj = {j, j, j + 1, j + 1};
    double[][] values = new double[vertices.length][samples.length];
    for (int c = 0; c < vertices.length; c++) {
      int corner = (int) positions[c];
      double t = positions[c] - corner;
      int next = (corner + 1) % 4;
      for (int k = 0; k < samples.length; k++) {
        double from = samples[k][ci[corner]][cj[corner]];
        values[c][k] = t == 0.0 ? from : from + t * (samples[k][ci[next]][cj[next]] - from);
      }
    }
    add(new Face(vertices, values));
  }

  private void add(Face face) {
    if (trace(face)) {
      split(face, 0, 0, shading);
    } else {
      // no band to tell: the face keeps the style of the surface
      append(S.Automatic, face.vertices);
    }
  }

  /** The mesh lines in a face; <code>false</code> if a mesh function has no value on it. */
  private boolean trace(Face face) {
    for (double[] corner : face.values) {
      for (double value : corner) {
        if (!Double.isFinite(value)) {
          return false;
        }
      }
    }
    for (int k = 0; k < levels.length; k++) {
      for (int level = 0; level < levels[k].length; level++) {
        trace(face, k, level);
      }
    }
    return true;
  }

  /** How often the outline of the face changes from one side of the level to the other. */
  private static int sideChanges(Face face, int k, double level) {
    int changes = 0;
    int n = face.vertices.length;
    for (int c = 0; c < n; c++) {
      if (face.values[c][k] > level != face.values[(c + 1) % n][k] > level) {
        changes++;
      }
    }
    return changes;
  }

  /** Triangle number <code>c</code> of the fan around the first corner. */
  private static Face triangle(Face face, int c) {
    return new Face(new int[] {face.vertices[0], face.vertices[c + 1], face.vertices[c + 2]},
        new double[][] {face.values[0], face.values[c + 1], face.values[c + 2]});
  }

  /** The mesh line of one level inside a face. */
  private void trace(Face face, int k, int number) {
    double level = levels[k][number];
    int n = face.vertices.length;
    int changes = sideChanges(face, k, level);
    if (changes > 2) {
      // the level passes through twice: the triangles of the face tell how
      for (int c = 0; c < n - 2; c++) {
        trace(triangle(face, c), k, number);
      }
      return;
    }
    if (changes < 2) {
      return;
    }
    int[] ends = new int[2];
    int found = 0;
    for (int c = 0; c < n; c++) {
      int next = (c + 1) % n;
      if (face.values[c][k] > level != face.values[next][k] > level) {
        ends[found++] = crossing(face, c, next, k, level);
      }
    }
    if (ends[0] != ends[1]) {
      segments[k][number].append(F.List(F.ZZ(ends[0]), F.ZZ(ends[1])));
    }
  }

  /**
   * Cut a face along the levels of mesh function <code>k</code>, starting with level
   * <code>band</code>, and each piece along the levels of the functions after it.
   *
   * @param shade the shades of the bands of function <code>k</code>
   */
  private void split(Face face, int k, int band, IExpr shade) {
    if (k == levels.length || !shade.isNonEmptyList()) {
      append(shade, face.vertices);
      return;
    }
    IAST shades = (IAST) shade;
    Face rest = face;
    for (int b = band; b < levels[k].length; b++) {
      double level = levels[k][b];
      int n = rest.vertices.length;
      int changes = sideChanges(rest, k, level);
      if (changes > 2) {
        for (int c = 0; c < n - 2; c++) {
          split(triangle(rest, c), k, b, shade);
        }
        return;
      }
      if (changes == 0) {
        if (rest.values[0][k] > level) {
          continue;
        }
        split(rest, k + 1, 0, shades.get(b % shades.argSize() + 1));
        return;
      }
      split(side(rest, k, level, false), k + 1, 0, shades.get(b % shades.argSize() + 1));
      rest = side(rest, k, level, true);
    }
    split(rest, k + 1, 0, shades.get(levels[k].length % shades.argSize() + 1));
  }

  /** The part of a face above or not above a level which cuts it in two. */
  private Face side(Face face, int k, double level, boolean above) {
    int n = face.vertices.length;
    // the corners on this side and the two crossings
    int[] vertices = new int[n + 2];
    double[][] values = new double[n + 2][];
    int count = 0;
    for (int c = 0; c < n; c++) {
      int next = (c + 1) % n;
      boolean inside = face.values[c][k] > level == above;
      if (inside) {
        vertices[count] = face.vertices[c];
        values[count++] = face.values[c];
      }
      if (inside != (face.values[next][k] > level == above)) {
        vertices[count] = crossing(face, c, next, k, level);
        double[] at = new double[levels.length];
        double t = fraction(face, c, next, k, level);
        for (int m = 0; m < at.length; m++) {
          at[m] = m == k ? level
              : face.values[c][m] + t * (face.values[next][m] - face.values[c][m]);
        }
        values[count++] = at;
      }
    }
    return new Face(Arrays.copyOf(vertices, count), Arrays.copyOf(values, count));
  }

  /** How far along the edge from corner <code>a</code> to corner <code>b</code> the level lies. */
  private static double fraction(Face face, int a, int b, int k, double level) {
    double from = face.values[a][k];
    return (level - from) / (face.values[b][k] - from);
  }

  /** The vertex where a level crosses the edge between two corners. */
  private int crossing(Face face, int c, int next, int k, double level) {
    // the corners of an edge in one order, so that the faces sharing it place the crossing at the
    // very same point and share its vertex
    boolean forward = face.vertices[c] <= face.vertices[next];
    int from = forward ? c : next;
    int to = forward ? next : c;
    int a = face.vertices[from];
    int b = face.vertices[to];
    if (a == b) {
      // an edge which is one point of the surface, at the pole of a sphere
      return a;
    }
    double t = fraction(face, from, to, k, level);
    double[] normal = between(builder.normalOf(a), builder.normalOf(b), t);
    if (normal != null) {
      double length = Math.sqrt(
          normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
      if (length > 0.0) {
        for (int m = 0; m < 3; m++) {
          normal[m] /= length;
        }
      }
    }
    double[] point = between(builder.coordinatesOf(a), builder.coordinatesOf(b), t);
    return builder.addVertex(point[0], point[1], point[2], normal,
        between(builder.colorOf(a), builder.colorOf(b), t));
  }

  private static double[] between(double[] a, double[] b, double t) {
    if (a == null || b == null) {
      return null;
    }
    return new double[] {a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]),
        a[2] + t * (b[2] - a[2])};
  }

  /** The colour at the fraction <code>t</code> of the way between two vertices. */
  private static IExpr between(IExpr a, IExpr b, double t) {
    if (a == null || b == null || a.equals(b)) {
      return a == null ? b : a;
    }
    final IExpr color =
        GraphicsOptions.toColorExpr(F.binaryAST2(S.Blend, F.List(a, b), F.num(t)), F.NIL);
    return color.isPresent() ? color : a;
  }

  /** Add a face to the group of its shade; <code>None</code> leaves the patch open. */
  private void append(IExpr shade, int[] vertices) {
    if (shade.isNone()) {
      return;
    }
    IASTAppendable face = F.ListAlloc(vertices.length);
    for (int c = 0; c < vertices.length; c++) {
      // a corner repeated by welding is no corner
      if (vertices[c] != vertices[(c + 1) % vertices.length]) {
        face.append(F.ZZ(vertices[c]));
      }
    }
    if (face.argSize() >= 3) {
      groups.computeIfAbsent(shade, s -> F.ListAlloc()).append(face);
    }
  }

  /** Write the patches and the mesh lines between them into the <code>GraphicsComplex</code>. */
  void draw(IExpr[] options) {
    draw(options[Plot3DTools.X_MESH_STYLE],
        Plot3DTools.hasColorFunction(options) && !hidesColors(options));
  }

  /** @param withColors whether the vertices have colours */
  private void draw(IExpr meshStyle, boolean withColors) {
    for (Map.Entry<IExpr, IASTAppendable> group : groups.entrySet()) {
      final IExpr shade = group.getKey();
      if (shade == S.Automatic) {
        builder.addPrimitive(F.list(F.Polygon(group.getValue())));
      } else {
        // the colour of a patch takes the place of the colours at its vertices
        builder.addPrimitive(F.List(shade,
            withColors && !keepsColors(shade)
                ? F.binaryAST2(S.Polygon, group.getValue(), F.Rule(S.VertexColors, S.None))
                : F.Polygon(group.getValue())));
      }
    }
    IASTAppendable curves = F.ListAlloc();
    for (IASTAppendable[] function : segments) {
      for (IASTAppendable level : function) {
        Plot3DTools.appendCurves(curves, level);
      }
    }
    Plot3DTools.addMeshSegments(builder, curves, meshStyle);
  }
}
