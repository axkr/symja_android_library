package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.builtin.graphics.PlotEndpoints;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.PlotShapeProbe;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * {@code ParametricPlot3D[{fx, fy, fz}, {u, umin, umax}]} - a space curve, and with a second
 * iterator a parametric surface.
 */
public class ParametricPlot3D extends AbstractFunctionOptionEvaluator {

  /** A curve is sampled far more finely than a surface. */
  private static final int CURVE_POINTS = 150;
  private static final int SURFACE_POINTS = 40;

  public ParametricPlot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    final boolean overRegion = isOverRegion();
    if (overRegion && options[Plot3DTools.X_MESH].isAutomatic()
        && options[Plot3DTools.X_MESH_FUNCTIONS].isAutomatic() && !MeshPatches.paints(options)) {
      // the lines of the two parameters belong to a surface over two ranges
      options[Plot3DTools.X_MESH] = S.None;
    }
    if (PlotEndpoints.degenerate(S.ParametricPlot3D, ast, 2, 3, false, engine)) {
      return F.NIL;
    }
    // the body arrives as written. It is evaluated with the variables still symbolic, which is
    // what tells the curves of a list apart; one which takes the shape of a point only for a number,
    // a Piecewise of points taken apart with Part, say, is sampled as written instead
    final IExpr heldBody = ast.arg1();
    if (argSize >= 1) {
      ast = ast.setAtCopy(1, engine.evaluate(heldBody));
    }
    // a display wrapper comes off before the argument's shape is read, so a labelled dataset is
    // still recognised as a dataset; Plot3DTools.graphics3D puts the label back on the finished
    // primitives, reading it from the original call
    ast = PlotWrapper.stripFirstArgument(ast);
    // a function which only takes its shape once evaluated, g(t) with g(u_?NumericQ) := {...},
    // is not a list yet, and its sampled values decide what it draws
    if (argSize < 2 || ast.arg1().isAtom()) {
      return F.NIL;
    }
    boolean isSurface = argSize >= 3 && ast.arg2().isList() && ast.arg3().isList();

    List<IExpr> functions = new ArrayList<>();
    PlotWrapper.collectCurves(ast.arg1(), functions);

    int[] samples = Plot3DTools.plotPoints(options[Plot3DTools.X_PLOT_POINTS],
        isSurface ? SURFACE_POINTS : CURVE_POINTS,
        isSurface ? Plot3DTools.MAX_GRID_POINTS : Plot3DTools.MAX_CURVE_POINTS);
    IExpr meshOption = options[Plot3DTools.X_MESH];
    IASTAppendable graphicsList = F.ListAlloc(functions.size());
    final VisibleRange visible = new VisibleRange(options);
    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);

    if (isSurface) {
      if (!ast.arg2().isList3() || !ast.arg2().first().isSymbol()) {
        return Errors.printMessage(S.ParametricPlot3D, "pllim", F.list(ast.arg2()), engine);
      }
      if (!ast.arg3().isList3() || !ast.arg3().first().isSymbol()) {
        return Errors.printMessage(S.ParametricPlot3D, "pllim", F.list(ast.arg3()), engine);
      }
      IAST uRange = (IAST) ast.arg2();
      IAST vRange = (IAST) ast.arg3();
      List<IAST> probes = PlotShapeProbe.rangeProbes(new IExpr[] {uRange.arg1(), vRange.arg1()},
          new double[] {uRange.arg2().evalfNaN(), vRange.arg2().evalfNaN()},
          new double[] {uRange.arg3().evalfNaN(), vRange.arg3().evalfNaN()});
      functions = PlotShapeProbe.split(
          bodyAsSampled(functions, ast.arg1(), heldBody, probes, engine), probes, 3, false, engine);
      PlotColorFunction.Builder colorBuilder = Plot3DTools.plotColors(
          PlotColorFunction.Family.PARAMETRIC_3D_UV, options, S.ParametricPlot3D, engine);

      options[Plot3DTools.X_PLOT_STYLE] = Plot3DTools.plotStyle(options, functions.size());
      Plot3DTools.applyTheme(options);
      IExpr plotStyle = options[Plot3DTools.X_PLOT_STYLE];
      List<PlotWrapper> wrappers = new ArrayList<>();
      List<Supplier<IExpr>> surfaces = new ArrayList<>();
      for (int i = 0; i < functions.size(); i++) {
        PlotWrapper each = PlotWrapper.of(functions.get(i));
        boolean shaded = MeshPatches.paints(options);
        GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true,
            colorBuilder != null && !MeshPatches.hidesColors(options));
        final boolean plain = !shaded && !Plot3DTools.hasColorFunction(options);
        Plot3DTools.applyStyle(builder,
            overRegion && plain ? Plot3DTools.regionSurfaceStyle(i, plotStyle)
                : Plot3DTools.surfaceStyle(i, plotStyle, plain,
                    Plot3DTools.ownLights(options) && !each.hasStyle()),
            meshOption);
        if (each.hasStyle()) {
          builder.setStyle(each.style);
        }
        wrappers.add(each);
        surfaces.add(createSurfaceGeometry(each.datum, uRange, vRange, samples, engine, builder,
            colorBuilder, region, options, visible));
      }
      // each surface is cut at the range of all of them
      for (int i = 0; i < surfaces.size(); i++) {
        IExpr complex = surfaces.get(i).get();
        if (complex.isPresent()) {
          graphicsList.append(wrappers.get(i).wrapTooltip(complex));
        }
      }
    } else {
      if (!ast.arg2().isList()) {
        return F.NIL;
      }
      IAST range = (IAST) ast.arg2();
      if (!range.isList3() || !range.first().isSymbol()) {
        return Errors.printMessage(S.ParametricPlot3D, "pllim", F.list(range), engine);
      }
      List<IAST> probes = PlotShapeProbe.rangeProbes(new IExpr[] {range.arg1()},
          new double[] {range.arg2().evalfNaN()}, new double[] {range.arg3().evalfNaN()});
      functions = PlotShapeProbe.split(
          bodyAsSampled(functions, ast.arg1(), heldBody, probes, engine), probes, 3, false, engine);
      PlotColorFunction.Builder curveColors = Plot3DTools.plotColors(
          PlotColorFunction.Family.PARAMETRIC_3D, options, S.ParametricPlot3D, engine);
      IExpr plotStyle = Plot3DTools.plotStyle(options, functions.size());
      for (int i = 0; i < functions.size(); i++) {
        // a curve wrapped in Tooltip or Style is sampled bare: the style goes into the curve and
        // the tooltip back around the finished primitive, the way Plot3D labels one of several
        PlotWrapper each = PlotWrapper.of(functions.get(i));
        GraphicsComplexBuilder builder = new GraphicsComplexBuilder(false, false);
        // a curve is a line: no mesh, no edge form, and the ordinary plot colours
        builder.setStyle(Plot3DTools.curveStyle(i, plotStyle));
        if (each.hasStyle()) {
          // the curve's own Style comes after the plot colour, so it is the one that holds
          builder.setStyle(each.style);
        }
        createCurveGeometry(each.datum, range, samples[0], engine, builder,
            options[Plot3DTools.X_EVALUATION_MONITOR], region, curveColors,
            CurveMesh.of(options), visible);
        IExpr complex = builder.build();
        if (complex.isPresent()) {
          graphicsList.append(each.wrapTooltip(complex));
        }
      }
    }

    // every curve was empty, or no sample had a numeric value - pos(t) of an undefined pos: an
    // empty picture, not a call that could not be read, the way Plot3D answers for f(x, y)
    return Plot3DTools.surfaceGraphics3D(graphicsList, originalAST, argSize, options, visible);
  }

  /**
   * The functions to sample: the ones of the evaluated body, unless no probe of it reads as a curve
   * and a probe of the body as written does.
   *
   * @param functions the curves collected from the evaluated body
   * @param body the evaluated body
   * @param heldBody the body as written
   */
  private static List<IExpr> bodyAsSampled(List<IExpr> functions, IExpr body, IExpr heldBody,
      List<IAST> probes, EvalEngine engine) {
    if (heldBody.equals(body) || PlotShapeProbe.readsAsCurves(body, probes, 3, engine)
        || !PlotShapeProbe.readsAsCurves(heldBody, probes, 3, engine)) {
      return functions;
    }
    List<IExpr> held = new ArrayList<>(1);
    held.add(heldBody);
    return held;
  }

  /**
   * Sample a curve into the builder. With a {@code ColorFunction} every line carries the colours of
   * its points as {@code VertexColors}, the arguments scaled over the extent of the curve and the
   * parameter range.
   */
  private void createCurveGeometry(IExpr func, IAST range, int pointsCount, EvalEngine engine,
      GraphicsComplexBuilder builder, IExpr monitor, RegionFunctionFilter region,
      PlotColorFunction.Builder colorBuilder, CurveMesh mesh, VisibleRange visible) {
    ISymbol uVar = (ISymbol) range.arg1();
    double[] bounds = increasing(range.arg2().evalfNaN(), range.arg3().evalfNaN());
    if (bounds == null) {
      return;
    }
    double uMin = bounds[0];
    double uMax = bounds[1];
    double step = (uMax - uMin) / (pointsCount - 1);
    double[][] points = new double[pointsCount][];
    for (int i = 0; i < pointsCount; i++) {
      engine.checkTimeLimit();
      double u = uMin + i * step;
      double[] point = evaluatePoint(func, engine, F.List(F.Rule(uVar, F.num(u))), monitor);
      if (point != null && region != null && !region.accepts(point[0], point[1], point[2], u)) {
        // a point outside the region is not part of the curve, the same way one the
        // parametrisation has no value at is not
        point = null;
      }
      points[i] = point;
    }
    final double[] box = visible.add(new double[][][] {points}, (i, j) -> {
      final double u = uMin + j * step;
      final double[] p = evaluatePoint(func, engine, F.List(F.Rule(uVar, F.num(u))), F.NIL);
      return p == null || region != null && !region.accepts(p[0], p[1], p[2], u) ? null : p;
    });
    PlotColorFunction colorMap = null;
    if (colorBuilder != null) {
      colorMap =
          colorBuilder.ranges(box[0], box[1], box[2], box[3], box[4], box[5], uMin, uMax).build();
    }

    double[][] marks = mesh == null ? null : mesh.marks(points, uMin, step, engine);
    if (marks != null && colorMap == null && mesh.shades()) {
      mesh.addShaded(builder, points, marks, uMin, step);
      mesh.addPoints(builder, marks);
      return;
    }
    IASTAppendable currentLine = F.ListAlloc(pointsCount);
    IASTAppendable currentColors = colorMap == null ? F.NIL : F.ListAlloc(pointsCount);
    for (int i = 0; i < pointsCount; i++) {
      double[] point = points[i];
      if (point != null && i > 0 && points[i - 1] != null
          && VisibleRange.isPoleBetween(box, points[i - 1], point)) {
        appendLine(builder, currentLine, currentColors);
        currentLine = F.ListAlloc(pointsCount);
        currentColors = colorMap == null ? F.NIL : F.ListAlloc(pointsCount);
      }
      if (point != null) {
        currentLine.append(F.ZZ(builder.addVertex(point[0], point[1], point[2], null, null)));
        if (colorMap != null) {
          currentColors.append(colorMap.color(point[0], point[1], point[2], uMin + i * step));
        }
      } else if (currentLine.argSize() > 0) {
        // the curve is broken where it has no value, rather than jumped across
        appendLine(builder, currentLine, currentColors);
        currentLine = F.ListAlloc(pointsCount);
        currentColors = colorMap == null ? F.NIL : F.ListAlloc(pointsCount);
      }
    }
    appendLine(builder, currentLine, currentColors);
    if (marks != null) {
      mesh.addPoints(builder, marks);
    }
  }

  /**
   * The range from its lower to its upper end: a range written downwards is sampled the same way
   * as the one written upwards; {@code null} for an empty or non-numeric range.
   */
  static double[] increasing(double from, double to) {
    if (Double.isNaN(from) || Double.isNaN(to) || from == to) {
      return null;
    }
    return from < to ? new double[] {from, to} : new double[] {to, from};
  }

  /** A run of a single point is not a line and would draw nothing, so it is dropped. */
  private static void appendLine(GraphicsComplexBuilder builder, IASTAppendable line,
      IAST colors) {
    if (line.argSize() >= 2) {
      builder.addPrimitive(
          colors.isPresent() ? F.binaryAST2(S.Line, line, F.Rule(S.VertexColors, colors))
              : F.Line(line));
    }
  }

  /**
   * Sample a surface.
   *
   * <p>
   * With explicit {@code MeshFunctions} the mesh follows levels of those functions rather than the
   * two parameters, drawn inside the surface's {@code GraphicsComplex}. {@code MeshShading} paints
   * the patches between the mesh lines, see {@link MeshPatches}.
   *
   * @return draws the surface with its outline, once all surfaces are sampled; it gives
   *         {@code F.NIL} when the parametrisation gave nothing to draw
   */
  private Supplier<IExpr> createSurfaceGeometry(IExpr func, IAST uRange, IAST vRange,
      int[] plotPoints, EvalEngine engine, GraphicsComplexBuilder builder,
      PlotColorFunction.Builder colorBuilder, RegionFunctionFilter region, IExpr[] options,
      VisibleRange visible) {
    IExpr monitor = options[Plot3DTools.X_EVALUATION_MONITOR];
    ISymbol uVar = (ISymbol) uRange.arg1();
    ISymbol vVar = (ISymbol) vRange.arg1();
    double[] uBounds = increasing(uRange.arg2().evalfNaN(), uRange.arg3().evalfNaN());
    double[] vBounds = increasing(vRange.arg2().evalfNaN(), vRange.arg3().evalfNaN());
    if (uBounds == null || vBounds == null) {
      return () -> F.NIL;
    }
    Plot3DTools.SurfaceSampler sampler = new Plot3DTools.SurfaceSampler() {
      @Override
      public double[] point(double u, double v) {
        return evaluatePoint(func, engine,
            F.List(F.Rule(uVar, F.num(u)), F.Rule(vVar, F.num(v))), F.NIL);
      }

      @Override
      public boolean inside(double[] point, double u, double v) {
        return region.accepts(point[0], point[1], point[2], u, v);
      }
    };
    final int[] samples = Plot3DTools.refinedSamples(plotPoints, sampler, uBounds, vBounds,
        options[Plot3DTools.X_MAX_RECURSION], engine);
    final int uCount = samples[0];
    final int vCount = samples[1];
    double uMin = uBounds[0];
    double uMax = uBounds[1];
    double vMin = vBounds[0];
    double vMax = vBounds[1];
    double uStep = (uMax - uMin) / (uCount - 1);
    double vStep = (vMax - vMin) / (vCount - 1);

    double[][][] grid = new double[uCount][vCount][];
    // the same points, region or no region, so that a cell the boundary crosses is still a cell
    double[][][] unmasked = region == null ? null : new double[uCount][vCount][];
    boolean[][] inside = region == null ? null : new boolean[uCount][vCount];
    boolean any = false;
    for (int i = 0; i < uCount; i++) {
      double u = uMin + i * uStep;
      for (int j = 0; j < vCount; j++) {
        double v = vMin + j * vStep;
        double[] point = evaluatePoint(func, engine,
            F.List(F.Rule(uVar, F.num(u)), F.Rule(vVar, F.num(v))), monitor);
        if (region != null) {
          unmasked[i][j] = point;
          inside[i][j] = point != null && region.accepts(point[0], point[1], point[2], u, v);
          if (!inside[i][j]) {
            // the cells that touch it are cut along the edge of the region instead of drawn
            point = null;
          }
        }
        grid[i][j] = point;
        any |= point != null;
      }
    }
    if (!any) {
      return () -> F.NIL;
    }

    final Supplier<VisibleRange.Samples> taken =
        visible.take(grid, unmasked, inside, sampler, uMin, uStep, vMin, vStep);
    return () -> drawSurface(taken.get(), new double[] {uMin, vMin}, new double[] {uMax, vMax},
        new double[] {uStep, vStep}, builder, colorBuilder, options, engine);
  }

  /**
   * Draw the part of a surface which is in the visible range.
   *
   * @param start the first values of the two parameters
   * @param end the last values of the two parameters
   * @param step the distances between the samples
   */
  private static IExpr drawSurface(VisibleRange.Samples part, double[] start, double[] end,
      double[] step, GraphicsComplexBuilder builder, PlotColorFunction.Builder colorBuilder,
      IExpr[] options, EvalEngine engine) {
    IExpr meshOption = options[Plot3DTools.X_MESH];
    IExpr meshStyle = options[Plot3DTools.X_MESH_STYLE];
    IExpr meshFunctions = options[Plot3DTools.X_MESH_FUNCTIONS];
    boolean shaded = MeshPatches.paints(options);
    final double uMin = start[0];
    final double vMin = start[1];
    final double uStep = step[0];
    final double vStep = step[1];
    final double[][][] grid = part.grid();
    final int uCount = grid.length;
    final int vCount = grid[0].length;
    SurfaceJumps jumps = Plot3DTools.jumps(part, uMin, uStep, vMin, vStep, options);

    final double[] box = part.box();
    PlotColorFunction colorMap = colorBuilder
        .ranges(box[0], box[1], box[2], box[3], box[4], box[5], uMin, end[0], vMin, end[1]).build();
    IExpr[][] colors = null;
    if (colorMap != null && !MeshPatches.hidesColors(options)) {
      colors = new IExpr[uCount][vCount];
      for (int i = 0; i < uCount; i++) {
        for (int j = 0; j < vCount; j++) {
          double[] p = grid[i][j];
          if (p == null) {
            continue;
          }
          // the two parameters go with the point, so a surface can be coloured by either
          colors[i][j] = colorMap.color(p[0], p[1], p[2], uMin + i * uStep, vMin + j * vStep);
        }
      }
    }

    final Plot3DTools.SurfaceColors coloring = colors == null ? null
        : (p, i, j) -> colorMap.color(p[0], p[1], p[2], uMin + i * uStep, vMin + j * vStep);

    boolean byFunctions = !shaded && meshFunctions != S.Automatic && !meshFunctions.isNone()
        && !meshOption.isNone();
    List<double[][]> values = new ArrayList<>();
    List<double[]> levels = new ArrayList<>();
    if (byFunctions) {
      IAST list = meshFunctions.isList() ? (IAST) meshFunctions : F.list(meshFunctions);
      for (int k = 1; k < list.size(); k++) {
        double[][] v = Plot3DTools.meshFunctionValues(grid, list.get(k), start, step, engine);
        values.add(v);
        levels.add(Plot3DTools.meshLevels(meshOption, k - 1, v));
      }
      // the parameter grid is not drawn as well: the mesh functions replace it
      meshOption = S.None;
    }

    // a parametric surface may close on itself, and welding the seam is what keeps a torus from
    // showing a crease where the last row of quads meets the first
    boolean wrapU = Plot3DTools.closes(grid, true, true);
    boolean wrapV = Plot3DTools.closes(grid, false, true);
    // the boundary is placed by halving the parameters: a parametric surface can fold, so a
    // straight line between two of its points need not lie on it at all
    Plot3DTools.RegionEdge edge = !part.isMasked() ? null
        : Plot3DTools.parameterEdge(part.sampler(), uMin, uStep, vMin, vStep);
    MeshPatches patches = shaded
        ? MeshPatches.ofParameters(builder, part.isMasked() ? part.unmasked() : grid,
            new double[] {uMin, vMin}, new double[] {uStep, vStep}, null, options, engine)
        : null;
    final Plot3DTools.CutCells cutCells = Plot3DTools.addParameterSurface(builder, grid, wrapU,
        wrapV, colors, coloring, part.unmasked(), part.inside(), edge, jumps, patches, meshOption,
        options);
    if (byFunctions) {
      // traced once the grid is in the builder: the crossings are placed between its vertices
      IASTAppendable segments = F.ListAlloc(8);
      for (int k = 0; k < values.size(); k++) {
        segments.appendArgs(
            Plot3DTools.meshSegments(builder, grid, values.get(k), levels.get(k), jumps));
      }
      Plot3DTools.addMeshSegments(builder, segments, meshStyle);
    }
    return Plot3DTools.withCurves(builder, grid, jumps, cutCells, options);
  }

  private static double fraction(double value, double min, double max) {
    return max > min ? (value - min) / (max - min) : 0.5;
  }

  /**
   * The coordinates in machine precision, without evaluating the list symbolically.
   *
   * @return <code>null</code> if a coordinate has no finite value
   */
  private static double[] machinePoint(IAST coordinates, IAST rules) {
    final Function<IExpr, IExpr> parameters = x -> {
      for (int i = 1; i < rules.size(); i++) {
        if (x.equals(rules.get(i).first())) {
          return rules.get(i).second();
        }
      }
      return F.NIL;
    };
    final double[] point = new double[3];
    for (int i = 0; i < point.length; i++) {
      point[i] = coordinates.get(i + 1).evalfNaN(parameters);
      if (!Double.isFinite(point[i])) {
        return null;
      }
    }
    return point;
  }

  /** Evaluate the parametrisation at one parameter value. */
  static double[] evaluatePoint(IExpr func, EvalEngine engine, IAST rules, IExpr monitor) {
    Plot3DTools.monitor(monitor, engine);
    try {
      if (func.isList() && func.argSize() >= 3) {
        final double[] point = engine.withQuietMode(() -> machinePoint((IAST) func, rules));
        if (point != null) {
          return point;
        }
        // a coordinate may be the real value of an expression with complex parts
      }
      IExpr result = engine.evalQuiet(F.subst(func, rules));
      if (!result.isList() || ((IAST) result).argSize() < 3) {
        return null;
      }
      return Plot3DTools.finitePoint3D((IAST) result);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return null;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_4;
  // CPD-OFF sibling surface-plot evaluator overrides
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  protected int regionVariables() {
    return 2;
  }

  @Override
  protected int dependentRangeOffset() {
    return 3;
  }

  @Override
  protected boolean samplesFirstArgument() {
    // evaluated in evaluate(), which also keeps the body as written
    return true;
  }

  @Override
  protected boolean samplesQuietly() {
    return true;
  }

  @Override
  public boolean localIterators() {
    // the plot variable is local to the plot
    return true;
  }

  @Override
  protected boolean compoundIteratorVariables() {
    // a plot variable like x(1) is replaced by a unique symbol
    return true;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    GraphicsOptions.OptionSet options = Plot3DTools.surfacePlot();
    setOptions(newSymbol, options.keys(), options.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    // RegionFunction(x, y, z, u, v)
    return 3;
  }
}
