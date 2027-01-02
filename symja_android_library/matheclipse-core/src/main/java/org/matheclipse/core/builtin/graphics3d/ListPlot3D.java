package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.IntervalMarkerType;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.graphics.UncertainValue;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Implementation of ListPlot3D. Supports: 1. Regular Data: {{z11, z12...}, ...} (Height Map) 2.
 * Irregular Data: {{x1,y1,z1}, {x2,y2,z2}, ...} (Triangulated Point Cloud)
 */
public class ListPlot3D extends AbstractFunctionOptionEvaluator {

  public ListPlot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    // a display wrapper comes off before the argument's shape is read, so a labelled dataset is
    // still recognised as a dataset; Plot3DTools.graphics3D puts the label back on the finished
    // primitives, reading it from the original call
    ast = PlotWrapper.stripFirstArgument(ast);
    IExpr data = ast.arg1();
    if (!data.isList()) {
      // a SparseArray or a packed numeric array is not a list until it is expanded into one
      data = data.normal(false);
      if (!data.isList()) {
        // `1` must be a valid array or a list of valid arrays.
        return Errors.printMessage(S.ListPlot3D, "arrayerr", F.list(ast.arg1()), engine);
      }
    }

    IExpr plotRangeOpt = options[Plot3DTools.X_PLOT_RANGE];
    IExpr dataRangeOpt = options[Plot3DTools.X_DATA_RANGE];
    IExpr boxRatiosOpt = options[Plot3DTools.X_BOX_RATIOS];
    IExpr meshOpt = options[Plot3DTools.X_MESH];
    IExpr plotStyleOpt = options[Plot3DTools.X_PLOT_STYLE];

    IAST listData = (IAST) data;
    if (listData.isEmpty()) {
      return F.Graphics3D(F.CEmptyList);
    }

    // --- Data Detection ---
    boolean treatAsCoordinates = false;

    // Check dimensions
    IExpr firstRow = listData.arg1();
    if (firstRow.isList()) {
      int cols = ((IAST) firstRow).argSize();
      // three columns of numbers are {x, y, z} triples. DataRange used to be part of this test,
      // so giving it silently reinterpreted a coordinate list as a rectangular height array.
      // the height may be uncertain (Around, Interval, IntervalData), the position may not
      IAST triple = (IAST) firstRow;
      if (cols == 3 && triple.arg1().isNumber() && triple.arg2().isNumber()
          && (triple.arg3().isNumber() || UncertainValue.isUncertain(triple.arg3()))) {
        treatAsCoordinates = true;
      }
    }

    if (treatAsCoordinates || !listData.forAll(ListPlot3D::isCoordinateList)) {
      plotStyleOpt = Plot3DTools.plotStyle(options, 1);
    }
    options[Plot3DTools.X_PLOT_STYLE] = plotStyleOpt;
    Plot3DTools.applyTheme(options);
    plotStyleOpt = options[Plot3DTools.X_PLOT_STYLE];
    final IExpr lighting = options[Plot3DTools.X_LIGHTING];
    if (treatAsCoordinates) {
      return processCoordinateList(listData, 0, options, originalAST, argSize, engine);
    } else if (listData.forAll(ListPlot3D::isCoordinateList)) {
      // several lists of {x, y, z} triples: one surface for each, in the styles of the datasets
      IASTAppendable surfaces = F.ListAlloc(listData.argSize());
      IExpr first = F.NIL;
      for (int i = 1; i < listData.size(); i++) {
        IExpr surface = processCoordinateList((IAST) listData.get(i), i - 1, options, originalAST,
            argSize, engine);
        if (!surface.isAST(S.Graphics3D) || surface.argSize() == 0) {
          return F.NIL;
        }
        if (surface.first().isList()) {
          surfaces.appendArgs((IAST) surface.first());
        } else {
          surfaces.append(surface.first());
        }
        if (first.isNIL()) {
          first = surface;
        }
      }
      return ((IAST) first).setAtCopy(1, surfaces.argSize() == 1 ? surfaces.first() : surfaces);
    } else {
      if (isRectangularArray(listData)) {
        // InterpolationOrder 2 or more: the data is a smooth surface through the samples, drawn
        // on a finer grid over the same range.
        IAST refined = refine(listData,
            options[Plot3DTools.indexOf(Plot3DTools.listPlot(), S.InterpolationOrder)]);
        if (refined != listData) {
          if (!dataRangeOpt.isList()) {
            int cols = ((IAST) listData.arg1()).argSize();
            dataRangeOpt = F.List(F.List(F.C1, F.ZZ(cols)), F.List(F.C1, F.ZZ(listData.argSize())));
          }
          listData = refined;
        }
        return processHeightMap(listData, dataRangeOpt, boxRatiosOpt, plotRangeOpt, meshOpt,
            plotStyleOpt, options[Plot3DTools.X_MESH_STYLE], lighting, originalAST, argSize,
            RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine),
            options[Plot3DTools.X_BOUNDARY_STYLE], Plot3DTools
                .plotColors(PlotColorFunction.Family.SURFACE_3D, options, S.ListPlot3D, engine),
            options[Plot3DTools.X_MESH_FUNCTIONS], engine);
      }
    }

    return F.NIL;
  }

  /**
   * A height array refined for <code>InterpolationOrder</code> 2 or more: a bicubic spline through
   * the samples, evaluated on a grid about ten times as fine (at most 100 points along an axis).
   * The array is returned as it is where there is nothing to refine - a lower order, fewer than 5
   * samples along an axis, or a sample that is not a number.
   */
  private static IAST refine(IAST data, IExpr orderOption) {
    int order = orderOption.toIntDefault();
    if (order < 2) {
      return data;
    }
    int rows = data.argSize();
    int cols = ((IAST) data.arg1()).argSize();
    if (rows < 5 || cols < 5) {
      return data;
    }
    double[] ys = new double[rows];
    double[] xs = new double[cols];
    double[][] values = new double[rows][cols];
    for (int i = 0; i < rows; i++) {
      ys[i] = i + 1;
      IAST row = (IAST) data.get(i + 1);
      for (int j = 0; j < cols; j++) {
        xs[j] = j + 1;
        double v = row.get(j + 1).evalfNaN();
        if (!Double.isFinite(v)) {
          return data;
        }
        values[i][j] = v;
      }
    }
    org.hipparchus.analysis.BivariateFunction spline =
        new org.hipparchus.analysis.interpolation.PiecewiseBicubicSplineInterpolator()
            .interpolate(ys, xs, values);
    int fineRows = Math.min(100, (rows - 1) * 10 + 1);
    int fineCols = Math.min(100, (cols - 1) * 10 + 1);
    IASTAppendable fine = F.ListAlloc(fineRows);
    for (int i = 0; i < fineRows; i++) {
      double y = Math.min(rows, 1.0 + (rows - 1.0) * i / (fineRows - 1));
      IASTAppendable row = F.ListAlloc(fineCols);
      for (int j = 0; j < fineCols; j++) {
        double x = Math.min(cols, 1.0 + (cols - 1.0) * j / (fineCols - 1));
        row.append(F.num(spline.value(y, x)));
      }
      fine.append(row);
    }
    return fine;
  }

  /**
   * Processes a list of {x,y,z} coordinates using Delaunay Triangulation.
   *
   * <p>
   * The scattered points are coloured and meshed as the height array is: the same
   * <code>ColorFunction</code> colours each vertex by its position. An automatic <code>Mesh</code>
   * draws the edges of the triangles the points were joined into, since a triangulation has no grid
   * lines to thin out; a count, levels or <code>MeshFunctions</code> draw level curves across the
   * triangles, one line each. The outline of the surface is drawn unless
   * <code>BoundaryStyle -&gt; None</code>.
   */
  private IExpr processCoordinateList(IAST data, int index, IExpr[] options, IAST originalAST,
      int argSize, EvalEngine engine) {
    final IExpr boxRatiosOpt = options[Plot3DTools.X_BOX_RATIOS];
    final IExpr plotRangeOpt = options[Plot3DTools.X_PLOT_RANGE];
    final IExpr meshOpt = options[Plot3DTools.X_MESH];
    final IExpr plotStyleOpt = options[Plot3DTools.X_PLOT_STYLE];
    final IExpr meshStyleOpt = options[Plot3DTools.X_MESH_STYLE];
    final IExpr lighting = options[Plot3DTools.X_LIGHTING];
    final IExpr meshFunctionsOpt = options[Plot3DTools.X_MESH_FUNCTIONS];
    final IExpr boundaryStyleOpt = options[Plot3DTools.X_BOUNDARY_STYLE];
    final RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);
    final PlotColorFunction.Builder colorBuilder = Plot3DTools
        .plotColors(PlotColorFunction.Family.SURFACE_3D, options, S.ListPlot3D, engine);
    int n = data.argSize();
    if (n < 3)
      return F.NIL; // Need at least 3 points for a surface

    // 1. Extract the points
    List<double[]> samples = new ArrayList<>(n);
    List<IExpr> heights = new ArrayList<>(n);
    double[] box = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
        Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
    for (int i = 1; i <= n; i++) {
      if (!data.get(i).isList() || ((IAST) data.get(i)).argSize() != 3) {
        return F.NIL;
      }
      IAST row = (IAST) data.get(i);
      double x = row.arg1().evalfNaN();
      double y = row.arg2().evalfNaN();
      double z = height(row.arg3());

      if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
          && (region == null || region.accepts(x, y, z))) {
        samples.add(new double[] {x, y, z});
        heights.add(row.arg3());
        box[0] = Math.min(box[0], x);
        box[1] = Math.max(box[1], x);
        box[2] = Math.min(box[2], y);
        box[3] = Math.max(box[3], y);
        box[4] = Math.min(box[4], z);
        box[5] = Math.max(box[5], z);
      }
    }
    PlotColorFunction colorMap = samples.isEmpty() ? null
        : colorBuilder.ranges(box[0], box[1], box[2], box[3], box[4], box[5]).build();

    // 2. Register them with the builder
    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, colorMap != null);
    Plot3DTools.applyStyle(builder, Plot3DTools.surfaceStyle(index, plotStyleOpt,
        colorMap == null, lighting.isAutomatic()), meshOpt);
    List<PointXYZ> points = new ArrayList<>(samples.size());
    List<double[]> bars = new ArrayList<>();
    for (int i = 0; i < samples.size(); i++) {
      double[] p = samples.get(i);
      IExpr color = colorMap == null ? null : colorMap.color(p[0], p[1], p[2]);
      int idx = builder.addVertex(p[0], p[1], p[2], null, color);
      points.add(new PointXYZ(p[0], p[1], p[2], idx));
      addBar(bars, p[0], p[1], heights.get(i));
    }

    // 3. Triangulate (Projected to XY plane)
    List<Triangle> triangles = Triangulator.delaunay(points);

    // 4. Construct Polygons
    for (Triangle t : triangles) {
      // Triangulator retains builder indices; counter-clockwise, so that the front is above
      if ((t.b.x - t.a.x) * (t.c.y - t.a.y) >= (t.b.y - t.a.y) * (t.c.x - t.a.x)) {
        builder.addPolygon(t.p1, t.p2, t.p3);
      } else {
        builder.addPolygon(t.p1, t.p3, t.p2);
      }
    }
    builder.averageNormals();
    // a count or a list of levels for each direction is drawn at levels of x and of y
    IExpr meshFunctions = Plot3DTools.coordinateMeshFunctions(meshFunctionsOpt, meshOpt);
    if (meshFunctions != S.Automatic && !meshFunctions.isNone()) {
      if (!meshOpt.isNone() && !meshOpt.isFalse()) {
        Plot3DTools.addMeshSegments(builder,
            levelCurves(builder, triangles, meshFunctions, meshOpt, engine), meshStyleOpt);
      }
    } else if (Plot3DTools.showMesh(meshOpt)) {
      addTriangleEdges(builder, triangles, meshStyleOpt);
    }
    if (Plot3DTools.drawsBoundary(boundaryStyleOpt, true)) {
      IExpr rim = builder.openEdgeLine();
      if (rim.isPresent()) {
        builder.addPrimitive(F.List(Plot3DTools.boundaryDirective(boundaryStyleOpt), rim));
      }
    }
    addIntervalMarkers(builder, bars, originalAST);

    IExpr graphicsComplex = builder.build();
    if (graphicsComplex.isNIL()) {
      return F.NIL;
    }

    return Plot3DTools.withVerticalPlotRange(Plot3DTools.graphics3D(graphicsComplex, originalAST,
        argSize,
        surfaceDefaults(plotRangeOpt, boxRatiosOpt, graphicsComplex, lighting)),
        S.All, S.All);
  }

  /** Whether <code>expr</code> is a non-empty list of <code>{x, y, z}</code> number triples. */
  private static boolean isCoordinateList(IExpr expr) {
    return expr.isList(p -> p.isList3() && p.isList(IExpr::isNumber));
  }

  /**
   * The default options of a surface: the <code>PlotRange</code>, the <code>BoxRatios</code> (flat
   * if not given as a list), axes and the plot lighting.
   *
   * @param lighting the option <code>Lighting</code>
   */
  private static IExpr[] surfaceDefaults(IExpr plotRange, IExpr boxRatios, IExpr content,
      IExpr lighting) {
    return new IExpr[] {F.Rule(S.PlotRange, plotRange),
        F.Rule(S.BoxRatios, boxRatios.isList() ? boxRatios : Plot3DTools.FLAT_BOX_RATIOS),
        F.Rule(S.Axes, S.True),
        F.Rule(S.Lighting, lighting.isAutomatic() ? Plot3DTools.plotLighting(content, true) : lighting)};
  }

  /**
   * The mesh curves of a triangulated surface for {@code MeshFunctions}: each level of each
   * function is traced across the triangles, and the segments are joined into one curve per
   * connected piece.
   *
   * @param meshFunctions a function or a list of functions of {@code x, y, z}
   * @param meshOption the {@code Mesh} option, which gives the levels, see
   *        {@link Plot3DTools#meshLevels}
   * @return the curves as lists of vertex numbers
   */
  private static IAST levelCurves(GraphicsComplexBuilder builder, List<Triangle> triangles,
      IExpr meshFunctions, IExpr meshOption, EvalEngine engine) {
    IAST functions = meshFunctions.isList() ? (IAST) meshFunctions : F.list(meshFunctions);
    IASTAppendable curves = F.ListAlloc();
    int count = builder.vertexCount();
    for (int k = 1; k < functions.size(); k++) {
      // the value at each vertex of the surface, by vertex number
      double[] values = new double[count + 1];
      java.util.Arrays.fill(values, Double.NaN);
      for (Triangle t : triangles) {
        for (PointXYZ p : new PointXYZ[] {t.a, t.b, t.c}) {
          if (Double.isNaN(values[p.originalIndex])) {
            IASTAppendable call = F.ast(functions.get(k), 3);
            call.append(F.num(p.x));
            call.append(F.num(p.y));
            call.append(F.num(p.z));
            double v = engine.evalN(call).evalfNaN();
            values[p.originalIndex] = Double.isFinite(v) ? v : Double.POSITIVE_INFINITY;
          }
        }
      }
      double[] finite = java.util.Arrays.stream(values)
          .filter(v -> Double.isFinite(v)).toArray();
      double[] levels = Plot3DTools.meshLevels(meshOption, k - 1, new double[][] {finite});
      for (double level : levels) {
        engine.checkTimeLimit();
        IASTAppendable segments = F.ListAlloc(triangles.size());
        for (Triangle t : triangles) {
          traceTriangle(builder, segments, new int[] {t.p1, t.p2, t.p3}, values, level);
        }
        Plot3DTools.appendCurves(curves, segments);
      }
    }
    return curves;
  }

  /**
   * The segment a level cuts through a triangle, as a pair of new vertex numbers on two of its
   * edges; nothing when the level misses it.
   */
  private static void traceTriangle(GraphicsComplexBuilder builder, IASTAppendable segments,
      int[] corners, double[] values, double level) {
    int[] crossings = new int[3];
    int found = 0;
    for (int e = 0; e < 3; e++) {
      // the corners of an edge in one order, so that both triangles sharing it place the
      // crossing at the very same point and share its vertex
      int a = Math.min(corners[e], corners[(e + 1) % 3]);
      int b = Math.max(corners[e], corners[(e + 1) % 3]);
      double va = values[a];
      double vb = values[b];
      if (!Double.isFinite(va) || !Double.isFinite(vb)) {
        return;
      }
      if ((va < level) == (vb < level)) {
        continue;
      }
      double t = (level - va) / (vb - va);
      double[] pa = builder.coordinatesOf(a);
      double[] pb = builder.coordinatesOf(b);
      crossings[found++] = builder.addVertex(pa[0] + t * (pb[0] - pa[0]),
          pa[1] + t * (pb[1] - pa[1]), pa[2] + t * (pb[2] - pa[2]), null,
          builder.colorOf(t < 0.5 ? a : b));
    }
    if (found == 2 && crossings[0] != crossings[1]) {
      segments.append(F.List(F.ZZ(crossings[0]), F.ZZ(crossings[1])));
    }
  }

  /**
   * The mesh of a triangulated surface: every edge once, whichever triangles share it, drawn in
   * the <code>MeshStyle</code> or the default grey the grid surfaces use.
   */
  private static void addTriangleEdges(GraphicsComplexBuilder builder, List<Triangle> triangles,
      IExpr meshStyle) {
    if (triangles.isEmpty()) {
      return;
    }
    java.util.Set<Long> seen = new java.util.HashSet<>();
    IASTAppendable edges = F.ListAlloc(triangles.size() * 3);
    for (Triangle t : triangles) {
      addEdge(edges, seen, t.p1, t.p2);
      addEdge(edges, seen, t.p2, t.p3);
      addEdge(edges, seen, t.p3, t.p1);
    }
    builder.addPrimitive(
        meshStyle != null && !meshStyle.isAutomatic() && !meshStyle.isNone() ? meshStyle
            : Plot3DTools.MESH_STYLE);
    builder.addPrimitive(F.Line(edges));
  }

  private static void addEdge(IASTAppendable edges, java.util.Set<Long> seen, int from, int to) {
    int low = Math.min(from, to);
    int high = Math.max(from, to);
    if (seen.add(((long) low << 32) | high)) {
      edges.append(F.List(F.ZZ(low), F.ZZ(high)));
    }
  }

  /**
   * Processes a rectangular array of z-values {{z11, z12...}, ...}
   */
  private IExpr processHeightMap(IAST heightData, IExpr dataRangeOpt, IExpr boxRatiosOpt,
      IExpr plotRangeOpt, IExpr meshOpt, IExpr plotStyleOpt, IExpr meshStyleOpt, IExpr lighting,
      IAST originalAST, int argSize, RegionFunctionFilter region, IExpr boundaryStyle,
      PlotColorFunction.Builder colorBuilder, IExpr meshFunctionsOpt, EvalEngine engine) {
    int rows = heightData.argSize();
    IExpr firstRow = heightData.arg1();
    int cols = ((IAST) firstRow).argSize();

    double xMin = 1.0;
    double xMax = cols;
    double yMin = 1.0;
    double yMax = rows;

    if (dataRangeOpt.isList() && ((IAST) dataRangeOpt).argSize() == 2) {
      IAST range = (IAST) dataRangeOpt;
      if (range.arg1().isList() && range.arg2().isList()) {
        IAST xRange = (IAST) range.arg1();
        IAST yRange = (IAST) range.arg2();
        double xMinValue = xRange.arg1().evalfNaN();
        double xMaxValue = xRange.arg2().evalfNaN();
        double yMinValue = yRange.arg1().evalfNaN();
        double yMaxValue = yRange.arg2().evalfNaN();
        if (!Double.isNaN(xMinValue) && !Double.isNaN(xMaxValue) && !Double.isNaN(yMinValue)
            && !Double.isNaN(yMaxValue)) {
          // otherwise ignore the parsing error and stick to the defaults
          xMin = xMinValue;
          xMax = xMaxValue;
          yMin = yMinValue;
          yMax = yMaxValue;
        }
      }
    }

    // the grid is handed to the shared surface builder, so this plot gets the same winding,
    // vertex normals and mesh lines as the ones that sample a function
    double[][][] grid = new double[rows][cols][];
    List<double[]> bars = new ArrayList<>();
    for (int i = 1; i <= rows; i++) {
      IExpr arg = heightData.get(i);
      if (!arg.isAST() || arg.argSize() != cols) {
        return F.NIL;
      }
      IAST row = (IAST) arg;
      double y = (rows > 1) ? yMin + (i - 1) * (yMax - yMin) / (rows - 1.0) : yMin;

      for (int j = 1; j <= cols; j++) {
        double x = (cols > 1) ? xMin + (j - 1) * (xMax - xMin) / (cols - 1.0) : xMin;
        double z = height(row.get(j));
        if (Double.isFinite(z) && (region == null || region.accepts(x, y, z))) {
          grid[i - 1][j - 1] = new double[] {x, y, z};
          addBar(bars, x, y, row.get(j));
        }
      }
    }
    double[] box = Plot3DTools.extentOf(grid);
    PlotColorFunction colorMap =
        colorBuilder.ranges(box[0], box[1], box[2], box[3], box[4], box[5]).build();
    IExpr[][] colors = null;
    if (colorMap != null) {
      colors = new IExpr[rows][cols];
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          double[] p = grid[i][j];
          if (p != null) {
            colors[i][j] = colorMap.color(p[0], p[1], p[2]);
          }
        }
      }
    }
    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, colors != null);
    Plot3DTools.applyStyle(builder, Plot3DTools.surfaceStyle(0, plotStyleOpt,
        colorMap == null, lighting.isAutomatic()), meshOpt);
    // a count or a list of levels for each direction is drawn at levels of x and of y, as the
    // explicit mesh functions are; they replace the lines along the grid of the data
    IExpr meshFunctions = Plot3DTools.coordinateMeshFunctions(meshFunctionsOpt, meshOpt);
    boolean byFunctions = meshFunctions != S.Automatic && !meshFunctions.isNone();
    Plot3DTools.addSurface(builder, grid, false, false, colors, true,
        byFunctions ? S.None : meshOpt, meshStyleOpt);
    Plot3DTools.addMeshSegments(builder,
        Plot3DTools.meshFunctionCurves(builder, grid, meshFunctions, meshOpt, engine),
        meshStyleOpt);
    addIntervalMarkers(builder, bars, originalAST);

    // the rim of the surface, and the rim of every hole a RegionFunction or a datum without a
    // value left in it; Automatic draws it, as Mathematica does
    IExpr graphicsComplex = Plot3DTools.withBoundary(builder, grid, boundaryStyle, true, null);
    if (graphicsComplex.isNIL()) {
      return F.NIL;
    }

    return Plot3DTools.withVerticalPlotRange(Plot3DTools.graphics3D(graphicsComplex, originalAST,
        argSize,
        surfaceDefaults(plotRangeOpt, boxRatiosOpt, graphicsComplex, lighting)),
        S.All, S.All);
  }

  /**
   * A height: a number, or the centre of an {@code Around}, {@code Interval} or
   * {@code IntervalData}.
   */
  private static double height(IExpr expr) {
    if (expr.isAST() && UncertainValue.isUncertain(expr)) {
      return UncertainValue.center(expr);
    }
    return expr.evalfNaN();
  }

  /** Record the {x, y, lower, upper} bar of an uncertain height. */
  private static void addBar(List<double[]> bars, double x, double y, IExpr height) {
    if (!height.isAST()) {
      return;
    }
    UncertainValue uncertain = UncertainValue.of(height);
    if (uncertain != null && uncertain.hasExtent()) {
      bars.add(new double[] {x, y, uncertain.lo, uncertain.hi});
    }
  }

  /**
   * The interval markers of uncertain heights: a bar or a tube from the lower to the upper limit.
   *
   * <p>
   * The heights of the surface are numbers in the vertex table, so unlike a point plot the markers
   * cannot be left to the renderer and are drawn here, in a scope of their own so that neither
   * their style nor the surface's leaks into the other. A surface hides a bar in its own colour, so
   * they are dark unless {@code IntervalMarkersStyle} says otherwise.
   */
  private static void addIntervalMarkers(GraphicsComplexBuilder builder, List<double[]> bars,
      IAST originalAST) {
    IntervalMarkerType type = IntervalMarkerType
        .of(GraphicsOptions.optionValue(originalAST, S.IntervalMarkers, S.Automatic));
    if (bars.isEmpty() || type == IntervalMarkerType.NONE) {
      return;
    }
    IExpr style = GraphicsOptions.optionValue(originalAST, S.IntervalMarkersStyle, S.Automatic);
    if (style.isAutomatic()) {
      style = F.GrayLevel(F.num(0.2));
    }
    double zMin = Double.MAX_VALUE;
    double zMax = -Double.MAX_VALUE;
    IASTAppendable lines = F.ListAlloc(bars.size());
    for (double[] bar : bars) {
      lines.append(F.List(F.List(F.num(bar[0]), F.num(bar[1]), F.num(bar[2])),
          F.List(F.num(bar[0]), F.num(bar[1]), F.num(bar[3]))));
      zMin = Math.min(zMin, bar[2]);
      zMax = Math.max(zMax, bar[3]);
    }
    IExpr marker = type == IntervalMarkerType.TUBES
        ? F.binaryAST2(S.Tube, lines, F.num(Math.max(1e-6, 0.01 * (zMax - zMin))))
        : F.Line(lines);
    builder.addPrimitive(F.List(style, marker));
  }

  private boolean isRectangularArray(IAST list) {
    if (list.isEmpty())
      return false;
    IExpr first = list.arg1();
    if (!first.isList())
      return false;

    IAST firstRow = (IAST) first;
    if (firstRow.isEmpty())
      return false;

    int expectedCols = firstRow.argSize();
    for (int i = 2; i <= list.argSize(); i++) {
      if (list.get(i).isList() && ((IAST) list.get(i)).argSize() != expectedCols) {
        return false;
      }
    }
    return true;
  }

  // --- Simple Delaunay Triangulation (Bowyer-Watson) Helpers ---

  private static class PointXYZ {
    double x, y, z;
    int originalIndex; // Mapped to GraphicsComplexBuilder index

    PointXYZ(double x, double y, double z, int id) {
      this.x = x;
      this.y = y;
      this.z = z;
      this.originalIndex = id;
    }
  }

  private static class Triangle {
    int p1, p2, p3;
    PointXYZ a, b, c;

    Triangle(PointXYZ a, PointXYZ b, PointXYZ c) {
      this.a = a;
      this.b = b;
      this.c = c;
      this.p1 = a.originalIndex;
      this.p2 = b.originalIndex;
      this.p3 = c.originalIndex;
    }

    boolean hasVertex(PointXYZ p) {
      return p == a || p == b || p == c;
    }
  }

  private static class Triangulator {
    static List<Triangle> delaunay(List<PointXYZ> points) {
      List<Triangle> triangulation = new ArrayList<>();

      // 1. Super Triangle (must encompass all points)
      double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
      double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

      for (PointXYZ p : points) {
        if (p.x < minX)
          minX = p.x;
        if (p.x > maxX)
          maxX = p.x;
        if (p.y < minY)
          minY = p.y;
        if (p.y > maxY)
          maxY = p.y;
      }

      double dx = maxX - minX;
      double dy = maxY - minY;
      double dMax = Math.max(dx, dy);
      if (dMax == 0.0)
        dMax = 1.0;

      double midX = (minX + maxX) / 2.0;
      double midY = (minY + maxY) / 2.0;

      PointXYZ s1 = new PointXYZ(midX - 20 * dMax, midY - dMax, 0, -1);
      PointXYZ s2 = new PointXYZ(midX, midY + 20 * dMax, 0, -2);
      PointXYZ s3 = new PointXYZ(midX + 20 * dMax, midY - dMax, 0, -3);

      triangulation.add(new Triangle(s1, s2, s3));

      // 2. Incremental Add
      for (PointXYZ p : points) {
        List<Triangle> badTriangles = new ArrayList<>();
        for (Triangle t : triangulation) {
          if (isPointInCircumcircle(p, t)) {
            badTriangles.add(t);
          }
        }

        List<Edge> polygon = new ArrayList<>();
        for (Triangle t : badTriangles) {
          addEdge(polygon, t.a, t.b);
          addEdge(polygon, t.b, t.c);
          addEdge(polygon, t.c, t.a);
        }

        triangulation.removeAll(badTriangles);
        for (Edge edge : polygon) {
          triangulation.add(new Triangle(edge.p1, edge.p2, p));
        }
      }

      // 3. Cleanup Super Triangle
      triangulation.removeIf(t -> t.hasVertex(s1) || t.hasVertex(s2) || t.hasVertex(s3));

      return triangulation;
    }

    private static boolean isPointInCircumcircle(PointXYZ p, Triangle t) {
      double ax = t.a.x, ay = t.a.y;
      double bx = t.b.x, by = t.b.y;
      double cx = t.c.x, cy = t.c.y;

      double D = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by));
      double Ux = ((ax * ax + ay * ay) * (by - cy) + (bx * bx + by * by) * (cy - ay)
          + (cx * cx + cy * cy) * (ay - by)) / D;
      double Uy = ((ax * ax + ay * ay) * (cx - bx) + (bx * bx + by * by) * (ax - cx)
          + (cx * cx + cy * cy) * (bx - ax)) / D;
      double rSq = (ax - Ux) * (ax - Ux) + (ay - Uy) * (ay - Uy);
      double dSq = (p.x - Ux) * (p.x - Ux) + (p.y - Uy) * (p.y - Uy);

      return dSq <= rSq; // Inside or on edge
    }

    private static void addEdge(List<Edge> polygon, PointXYZ a, PointXYZ b) {
      for (int i = 0; i < polygon.size(); i++) {
        Edge e = polygon.get(i);
        if ((e.p1 == a && e.p2 == b) || (e.p1 == b && e.p2 == a)) {
          polygon.remove(i); // Shared edge removed (internal)
          return;
        }
      }
      polygon.add(new Edge(a, b));
    }

    private static class Edge {
      PointXYZ p1, p2;

      Edge(PointXYZ a, PointXYZ b) {
        p1 = a;
        p2 = b;
      }
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.putMessage(IPatternMatcher.SET, "arrayerr",
        F.stringx("`1` must be a valid array or a list of valid arrays."));
    GraphicsOptions.OptionSet options = Plot3DTools.listPlot();
    setOptions(newSymbol, options.keys(), options.values());
  }
}
