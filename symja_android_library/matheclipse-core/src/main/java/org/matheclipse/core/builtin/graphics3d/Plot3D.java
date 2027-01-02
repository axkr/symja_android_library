package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.builtin.graphics.PlotEndpoints;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import java.util.stream.DoubleStream;
import java.util.stream.Stream;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.BinaryNumerical;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotShapeProbe;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionClip;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;

/** {@code Plot3D[f, {x, xmin, xmax}, {y, ymin, ymax}]} - a surface over a rectangular domain. */
public class Plot3D extends AbstractFunctionOptionEvaluator {

  private static final int X_PLOT_POINTS = Plot3DTools.X_PLOT_POINTS;
  private static final int X_PLOT_RANGE = Plot3DTools.X_PLOT_RANGE;
  private static final int X_COLOR_FUNCTION = Plot3DTools.X_COLOR_FUNCTION;
  private static final int X_PLOT_STYLE = Plot3DTools.X_PLOT_STYLE;
  private static final int X_BOX_RATIOS = Plot3DTools.X_BOX_RATIOS;
  private static final int X_MESH = Plot3DTools.X_MESH;
  private static final int X_COLOR_FUNCTION_SCALING = Plot3DTools.X_COLOR_FUNCTION_SCALING;

  public Plot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (PlotEndpoints.degenerate(S.Plot3D, ast, 2, 3, false, engine)) {
      return F.NIL;
    }
    if (argSize > 0 && argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }
    if (ast.argSize() < 3 || !ast.arg2().isList() || !ast.arg3().isList()) {
      return F.NIL;
    }
    return createGraphicsComplex(ast, argSize, originalAST, options, engine);
  }

  private static IExpr createGraphicsComplex(IAST ast, int argSize, IAST originalAST,
      final IExpr[] options, final EvalEngine engine) {
    try {
      final IAST lst1 = (IAST) ast.arg2();
      final IAST lst2 = (IAST) ast.arg3();
      if (!lst1.isAST3() || !lst2.isAST3() || !lst1.arg1().isSymbol() || !lst2.arg1().isSymbol()) {
        return F.NIL;
      }

      // a quantity valued range is stripped to magnitudes; the variable stays a plain number
      IExpr rangeUnits = GraphicsOptions.optionValue(originalAST, S.TargetUnits, S.Automatic);
      IAST xRange = QuantityFunctions.quantityPlotRange(engine.evaluate(lst1.arg2()),
          engine.evaluate(lst1.arg3()), rangeUnits, engine);
      IAST yRange = QuantityFunctions.quantityPlotRange(engine.evaluate(lst2.arg2()),
          engine.evaluate(lst2.arg3()), rangeUnits, engine);
      final IExpr xMin = engine.evalN(xRange.isPresent() ? xRange.arg1() : lst1.arg2());
      final IExpr xMax = engine.evalN(xRange.isPresent() ? xRange.arg2() : lst1.arg3());
      final IExpr yMin = engine.evalN(yRange.isPresent() ? yRange.arg1() : lst2.arg2());
      final IExpr yMax = engine.evalN(yRange.isPresent() ? yRange.arg2() : lst2.arg3());
      if ((!(xMin instanceof INum)) || (!(xMax instanceof INum)) || (!(yMin instanceof INum))
          || (!(yMax instanceof INum))) {
        return F.NIL;
      }
      // a range written downwards is sampled the same way as the one written upwards
      final double[] xBounds = ParametricPlot3D.increasing(((INum) xMin).getRealPart(),
          ((INum) xMax).getRealPart());
      final double[] yBounds = ParametricPlot3D.increasing(((INum) yMin).getRealPart(),
          ((INum) yMax).getRealPart());
      if (xBounds == null || yBounds == null) {
        return F.NIL;
      }
      final double xMinD = xBounds[0];
      final double xMaxD = xBounds[1];
      final double yMinD = yBounds[0];
      final double yMaxD = yBounds[1];

      final ISymbol xVar = (ISymbol) lst1.arg1();
      final ISymbol yVar = (ISymbol) lst2.arg1();
      // the four wrapper levels are read the same way a two dimensional plot reads them, so a
      // surface can be labelled without Plot3D knowing anything about tooltips
      // f(x, y) with f(u_?NumericQ, v_?NumericQ) := {u v, u + v} is two surfaces, which only its
      // value can say
      final List<IAST> probes = PlotShapeProbe.rangeProbes(new IExpr[] {xVar, yVar},
          new double[] {xMinD, yMinD}, new double[] {xMaxD, yMaxD});
      final PlotWrapper.Curves curves = PlotWrapper.curves(ast.arg1())
          .splitEach(f -> PlotShapeProbe.split(f, probes, PlotShapeProbe.SCALAR, false, engine));
      final IExpr functions = curves.functions;

      int[] samples = Plot3DTools.plotPoints(options[X_PLOT_POINTS], 40);
      final int nx = samples[0];
      final int ny = samples[1];
      PlotColorFunction.Builder colorBuilder =
          Plot3DTools.plotColors(PlotColorFunction.Family.SURFACE_3D, options, S.Plot3D, engine);

      final IASTAppendable surfaces = F.ListAlloc(functions.argSize());
      final List<Supplier<IExpr>> sampled = new ArrayList<>(functions.argSize());
      // the lowest and the highest end of all surfaces
      final double[] heights = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
      final IExpr targetUnits =
          GraphicsOptions.optionValue(originalAST, S.TargetUnits, S.Automatic);
      final IAST samplePoint = F.List(F.Rule(xVar, F.num((xMinD + xMaxD) / 2.0)),
          F.Rule(yVar, F.num((yMinD + yMaxD) / 2.0)));
      options[X_PLOT_STYLE] = Plot3DTools.plotStyle(options, functions.argSize());
      Plot3DTools.applyTheme(options);
      for (int f = 1; f <= functions.argSize(); f++) {
        // a quantity valued function is plotted by its magnitude
        IExpr plotted = QuantityFunctions.quantityPlotFunction(((IAST) functions).get(f),
            samplePoint, targetUnits, engine);
        sampled.add(sampleSurface(plotted, f - 1, xVar, yVar, xMinD, xMaxD, yMinD, yMaxD, nx, ny,
            options, colorBuilder, heights, engine));
      }
      // each surface is cut at the range of all of them
      for (int f = 1; f <= sampled.size(); f++) {
        IExpr surface = sampled.get(f - 1).get();
        if (surface.isPresent()) {
          surfaces.append(curves.decorate(f, surface));
        }
      }

      IExpr boxRatios =
          options[X_BOX_RATIOS].isList() ? options[X_BOX_RATIOS] : Plot3DTools.FLAT_BOX_RATIOS;
      // the label was already distributed over the surfaces above, so it must not be applied a
      // second time around all of them - the outer one would win and every surface would read the
      // same
      // AxesLabel -> Automatic names the axes after what was plotted. The z axis is the function
      // itself, which only one of them can be - a list of surfaces has no single name, so that
      // axis stays unlabelled rather than reading as one of them.
      IExpr zLabel = functions.argSize() == 1 ? ((IAST) functions).arg1() : F.NIL;
      IExpr graphics = Plot3DTools.graphics3D(surfaces, originalAST, argSize,
          new IExpr[] {F.Rule(S.PlotRange, options[X_PLOT_RANGE]), F.Rule(S.BoxRatios, boxRatios),
              F.Rule(S.Axes, S.True),
              F.Rule(S.Lighting, Plot3DTools.plotLighting(surfaces, options))},
          false, new IExpr[] {xVar, yVar, zLabel});
      return Plot3DTools.withVerticalPlotRange(graphics, F.List(F.num(xMinD), F.num(xMaxD)),
          F.List(F.num(yMinD), F.num(yMaxD)));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.Plot3D, rex, engine);
    }
  }

  /**
   * Sample the graph of one function.
   *
   * @param common the lowest and the highest end of all graphs of the plot, which this one extends
   * @return draws the graph, once all of them are sampled; it gives {@code F.NIL} when the function
   *         has no value
   */
  private static Supplier<IExpr> sampleSurface(IExpr function, int index, ISymbol xVar,
      ISymbol yVar, double xMinD, double xMaxD, double yMinD, double yMaxD, int nx, int ny,
      final IExpr[] options, PlotColorFunction.Builder colorBuilder, double[] common,
      EvalEngine engine) {
    // nx, ny and the steps below are not final: MaxRecursion replaces the grid with a finer one
    double xStep = (xMaxD - xMinD) / (nx - 1);
    double yStep = (yMaxD - yMinD) / (ny - 1);
    final BinaryNumerical hbn = new BinaryNumerical(function, xVar, yVar, engine);

    double[][] z = sample(hbn, xMinD, xStep, yMinD, yStep, nx, ny, options, engine);

    // MaxRecursion refines the whole grid, once per level, and stops as soon as a refinement
    // stops telling us anything new. It only runs when the call asks for it: the sampling here
    // is already dense by default, so refining every plot would cost four times the samples per
    // level for a picture nobody asked to be finer.
    int maxRecursion = options[Plot3DTools.X_MAX_RECURSION].toIntDefault(0);
    for (int level = 0; level < maxRecursion; level++) {
      int fineNx = nx * 2 - 1;
      int fineNy = ny * 2 - 1;
      if ((long) fineNx * fineNy > MAX_REFINED_SAMPLES) {
        break;
      }
      double fineXStep = (xMaxD - xMinD) / (fineNx - 1);
      double fineYStep = (yMaxD - yMinD) / (fineNy - 1);
      double[][] fine =
          sample(hbn, xMinD, fineXStep, yMinD, fineYStep, fineNx, fineNy, options, engine);
      boolean converged = isResolved(z, fine, nx, ny);
      z = fine;
      nx = fineNx;
      ny = fineNy;
      xStep = fineXStep;
      yStep = fineYStep;
      if (converged) {
        break;
      }
    }

    final DoubleBinaryOperator height = (x, y) -> value(hbn, x, y);
    final double dx = xStep;
    final double dy = yStep;

    // the surface ends on both sides of an excluded curve, and a sample on it belongs to one side
    final ExcludedCurves excluded = ExcludedCurves.of(options[Plot3DTools.X_EXCLUSIONS], xVar, yVar,
        xMinD, dx, yMinD, dy, nx, ny, engine);
    if (excluded != null) {
      excluded.moveSamples(z, height);
    }
    moveOffPoles(z, height, xMinD, dx, yMinD, dy);

    // where the function has no value itself: the cells between such a sample and the others are
    // cut where the values end
    final boolean[][] noValue = new boolean[nx][ny];
    boolean domainEdge = false;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        noValue[i][j] = !Double.isFinite(z[i][j]);
        domainEdge |= noValue[i][j];
      }
    }

    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);
    // until the range is known the surface has its own heights
    final VisibleRange.Heights[] range = new VisibleRange.Heights[1];
    final Plot3DTools.SurfaceSampler sampler = new Plot3DTools.SurfaceSampler() {
      @Override
      public double[] point(double x, double y) {
        final double value = height.applyAsDouble(x, y);
        return Double.isFinite(value)
            ? new double[] {x, y, range[0] == null ? value : range[0].limit(value)} : null;
      }

      @Override
      public boolean inside(double[] point, double x, double y) {
        return region == null || region.accepts(point[0], point[1], point[2]);
      }
    };

    // the samples, region or no region, so that a cell the boundary crosses is still a cell
    final double[][][] samples = new double[nx][ny][];
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (Double.isFinite(z[i][j])) {
          samples[i][j] = new double[] {xMinD + i * dx, yMinD + j * dy, z[i][j]};
        }
      }
    }
    // the surface is left open at the excluded curves, and with Exclusions -> Automatic where
    // neighbouring samples jump - at a branch cut, a step - rather than stitched across
    final SurfaceJumps opened =
        new SurfaceJumps(nx, ny, sampler, xMinD, dx, yMinD, dy, region != null || domainEdge);
    if (excluded != null) {
      excluded.open(opened, samples, height);
    } else if (options[Plot3DTools.X_EXCLUSIONS] == S.Automatic) {
      boolean[][] jumpU = new boolean[nx][ny];
      boolean[][] jumpV = new boolean[nx][ny];
      detectJumps(z, nx, ny, jumpU, jumpV, (i, j, t, alongV) -> height
          .applyAsDouble(xMinD + (alongV ? i : i + t) * dx, yMinD + (alongV ? j + t : j) * dy));
      locateJumps(opened, samples, jumpU, jumpV, height);
      opened.trimEnds(samples, null);
    }
    final SurfaceJumps jumps = opened.isEmpty() ? null : opened;

    // What the region decides is which samples are part of the picture, which is what the visible
    // heights are then measured over.
    final boolean[][] inside = new boolean[nx][ny];
    final double[][][] shown = new double[nx][ny][];
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        inside[i][j] = samples[i][j] != null && sampler.inside(samples[i][j], 0.0, 0.0);
        shown[i][j] = inside[i][j] ? samples[i][j] : null;
      }
    }
    final DomainEdge domain = domainEdge
        ? new DomainEdge(hbn, region, z, inside, noValue, xMinD, xStep, yMinD, yStep, engine)
        : null;

    // a function with a pole would otherwise stretch the box over its whole range and flatten
    // everything else into the floor
    final DoubleStream.Builder others = DoubleStream.builder();
    if (domain != null) {
      // the rim of a hemisphere lies lower than each of its samples
      Stream.of(domain.points).flatMap(Arrays::stream).flatMap(Arrays::stream)
          .filter(Objects::nonNull).forEach(point -> others.add(point[2]));
    }
    if (jumps != null) {
      // the top of a saw tooth lies higher
      jumps.settledLips().stream().filter(lip -> sampler.inside(lip, 0.0, 0.0))
          .forEach(lip -> others.add(lip[2]));
    }
    final VisibleRange.Heights own = visibleHeights(options[X_PLOT_RANGE], shown, (i, j) -> {
      final double[] point = sampler.point(xMinD + i * dx, yMinD + j * dy);
      return point != null && sampler.inside(point, 0.0, 0.0) ? point : null;
    }, others.build().toArray());
    if (own == null) {
      return () -> F.NIL;
    }
    common[0] = Math.min(common[0], own.low());
    common[1] = Math.max(common[1], own.high());
    return () -> {
      range[0] = own.cutAt(common);
      if (!(range[0].high() > range[0].low())) {
        // a flat surface
        range[0] = new VisibleRange.Heights(own.low(), own.high(), false, false);
      }
      return drawSurface(new Graph(samples, inside, noValue, domain, jumps, region, height,
          range[0], xMinD, xMaxD, dx, yMinD, yMaxD, dy), index, options, colorBuilder, engine);
    };
  }

  /**
   * The sampled graph of a function.
   *
   * @param samples the points of the surface in and outside the region, <code>null</code> where the
   *        function has no value
   * @param inside which samples belong to the region
   * @param noValue where the function has no value
   * @param domain where its values end, or <code>null</code>
   * @param jumps where the surface is left open, or <code>null</code>
   * @param region the <code>RegionFunction</code>, or <code>null</code>
   * @param height the function
   * @param range the heights which are shown
   * @param xStep the distance of two samples
   */
  private record Graph(double[][][] samples, boolean[][] inside, boolean[][] noValue,
      DomainEdge domain, SurfaceJumps jumps, RegionFunctionFilter region,
      DoubleBinaryOperator height, VisibleRange.Heights range, double xMin, double xMax,
      double xStep, double yMin, double yMax, double yStep) {

    double[] limited(double[] point) {
      return new double[] {point[0], point[1], range.limit(point[2])};
    }
  }

  /**
   * The heights which are shown of a surface: those of <code>PlotRange</code>, or the ones the
   * surface itself suggests.
   *
   * @return <code>null</code> if there is no sample
   */
  private static VisibleRange.Heights visibleHeights(IExpr plotRange, double[][][] samples,
      VisibleRange.Surface surface, double[] others) {
    IExpr vertical = plotRange.isList3() ? ((IAST) plotRange).arg3() : plotRange;
    final double number = vertical.isList() ? Double.NaN : Math.abs(vertical.evalfNaN());
    final double[] pair = Double.isFinite(number) ? new double[] {-number, number}
        : Plot3DTools.finitePair(vertical);
    final VisibleRange.Heights heights = VisibleRange.heights(samples, surface, others,
        vertical == S.All || vertical == S.Full);
    return heights != null && pair != null && pair[0] < pair[1]
        ? VisibleRange.Heights.given(pair[0], pair[1]) : heights;
  }

  private static IExpr drawSurface(Graph graph, int index, IExpr[] options,
      PlotColorFunction.Builder colorBuilder, EvalEngine engine) {
    final int nx = graph.samples.length;
    final int ny = graph.samples[0].length;
    final double[][][] samples = graph.samples;
    final boolean[][] inside = graph.inside;
    final VisibleRange.Heights range = graph.range;
    final SurfaceJumps jumps = graph.jumps;
    // the colouring is built here, where the drawn extent of every axis is finally known
    final PlotColorFunction colorMap = colorBuilder.ranges(graph.xMin, graph.xMax, graph.yMin,
        graph.yMax, range.low(), range.high()).build();

    final double[][][] grid = new double[nx][ny][];
    final int edgeCount = graph.domain == null ? 0 : graph.domain.count;
    final double[][][] unmasked =
        graph.region == null && edgeCount == 0 ? null : new double[nx][ny][];
    final IExpr[][] colors = colorMap == null ? null : new IExpr[nx][ny];
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (samples[i][j] == null) {
          // leave a hole where the function has no value rather than a wall at the top of the box
          if (edgeCount > 0 && graph.noValue[i][j]) {
            unmasked[i][j] = new double[] {graph.xMin + i * graph.xStep,
                graph.yMin + j * graph.yStep, Double.NaN};
          }
          continue;
        }
        final double[] point = graph.limited(samples[i][j]);
        if (unmasked != null) {
          unmasked[i][j] = point;
        }
        if (inside[i][j]) {
          grid[i][j] = point;
        }
        if (colors != null) {
          // the scaling is the colouring's own business now: it is handed the point as it is
          colors[i][j] = colorMap.color(point[0], point[1], range.clamp(point[2]));
        }
      }
    }
    if (jumps != null) {
      jumps.changeLips(graph::limited);
    }

    // the shades of MeshShading take the place of the colour function
    final boolean shaded = MeshPatches.paints(options);
    GraphicsComplexBuilder builder =
        Plot3DTools.surfaceBuilder(index, colors != null && !shaded, !shaded, options);
    // explicit mesh functions draw the mesh in place of the sampling grid's lines, not beside them
    final IExpr meshFunctions = Plot3DTools
        .coordinateMeshFunctions(options[Plot3DTools.X_MESH_FUNCTIONS], options[X_MESH]);
    final boolean byFunctions = meshFunctions != S.Automatic && !meshFunctions.isNone();
    final Plot3DTools.RegionEdge regionEdge = regionEdge(unmasked, graph.region, graph.height);
    final Plot3DTools.RegionEdge edge = regionEdge == null && edgeCount == 0 ? null
        : (i1, j1, i2, j2) -> {
          final double[] point;
          if (edgeCount > 0 && graph.noValue[i2][j2]) {
            point = graph.domain.crossing(i1, j1, i2, j2);
          } else {
            point = regionEdge == null ? null : regionEdge.crossing(i1, j1, i2, j2);
          }
          return point == null ? null : graph.limited(point);
        };
    final GraphicsComplexBuilder whole = builder;
    final Plot3DTools.SurfaceColors coloring = colorMap == null ? null
        : (point, i, j) -> colorMap.color(point[0], point[1], range.clamp(point[2]));
    final Plot3DTools.CutCells cutCells = Plot3DTools.addSurface(builder, grid, false, false,
        colors, coloring, true, byFunctions || shaded ? S.None : options[X_MESH],
        options[Plot3DTools.X_MESH_STYLE], unmasked, inside, edge, jumps,
        (i, j, vertices, positions) -> whole.addPolygon(vertices));
    final IExpr boundaryStyle = options[Plot3DTools.X_BOUNDARY_STYLE];
    // Automatic draws the rim
    IAST outline = Plot3DTools.drawsBoundary(boundaryStyle, true)
        ? Plot3DTools.boundarySegments(builder, grid, jumps, cutCells) : F.CEmptyList;
    IAST lips = jumps == null ? F.CEmptyList : jumps.rim();

    // what lies beyond the visible heights is cut away, and the openings are covered
    List<IExpr> caps = List.of();
    final boolean isCut = HeightClip.isNeeded(builder, range);
    if (isCut) {
      builder = Plot3DTools.surfaceBuilder(index, colors != null && !shaded, !shaded, options);
      final HeightClip clip = new HeightClip(whole, builder, graph.height, range, graph.xStep,
          graph.yStep, shaded ? null : colorMap, engine);
      outline = clip.pairs(outline);
      lips = clip.pairs(lips);
      caps = clip.caps(options[Plot3DTools.X_CLIPPING_STYLE], Plot3DTools.ownLights(options));
    }

    Plot3DTools.applyNormalsFunction(builder, options, engine);

    // the lines of the mesh functions, and the rim of the surface, belong to the complex. The
    // exclusion lines below stay outside
    if (shaded) {
      MeshPatches.paintGraph(builder, nx, ny, options, engine);
    } else if (byFunctions && (isCut || jumps != null)) {
      // the samples don't tell where the surface ends
      MeshPatches.traceGraph(builder, meshFunctions, options[X_MESH],
          options[Plot3DTools.X_MESH_STYLE], engine);
    } else {
      Plot3DTools.addMeshSegments(builder,
          Plot3DTools.meshFunctionCurves(builder, grid, meshFunctions, options[X_MESH], engine),
          options[Plot3DTools.X_MESH_STYLE]);
    }
    Plot3DTools.addLines(builder, outline, Plot3DTools.boundaryDirective(boundaryStyle));
    final IExpr complex = builder.build();

    // the exclusion lines are kept outside the GraphicsComplex so that they carry their own
    // colour rather than being shaded along with the surface they lie on
    final IASTAppendable decorated = F.ListAlloc(6);
    if (complex.isPresent()) {
      decorated.append(complex);
    }
    decorated.appendAll(caps);

    // ExclusionsStyle -> {surfaces, curves}: the edges the surface was opened along, in the style
    // the curves are given
    final IExpr exclusionsStyle = options[Plot3DTools.X_EXCLUSIONS_STYLE];
    if (lips.argSize() > 0 && exclusionsStyle.isList2() && !exclusionsStyle.second().isNone()) {
      decorated.append(exclusionsStyle.second());
      decorated.append(Plot3DTools.segments(builder, lips));
    }
    return decorated.argSize() == 0 ? F.NIL
        : decorated.argSize() == 1 ? decorated.first() : decorated;
  }

  /**
   * Where the values of the function end on the grid lines between a sample and a neighbour without
   * a value, like <code>Sqrt(1-x^2-y^2)</code> on the unit circle.
   */
  private static final class DomainEdge {
    private static final int ITERATIONS = 24;

    /** The distance of the points which show how the values approach the edge. */
    private static final double SETTLING = 1.0 / 512.0;

    /**
     * The largest ratio of the last two differences at distances halved each time: it is
     * <code>2^(-p)</code> for <code>c+d*t^p</code>, <code>1</code> for a logarithm and larger for a
     * pole.
     */
    private static final double SETTLING_RATIO = 0.95;

    private final BinaryNumerical function;
    private final RegionFunctionFilter region;

    /** The points on the lines in the first and in the second direction, or {@code null}. */
    private final double[][][][] points;
    private int count = 0;

    DomainEdge(BinaryNumerical function, RegionFunctionFilter region, double[][] z,
        boolean[][] inside, boolean[][] noValue, double xMin, double xStep, double yMin,
        double yStep, EvalEngine engine) {
      this.function = function;
      this.region = region;
      final int nx = z.length;
      final int ny = z[0].length;
      this.points = new double[2][nx][ny][];
      for (int i = 0; i < nx; i++) {
        engine.checkTimeLimit();
        for (int j = 0; j < ny; j++) {
          for (int d = 0; d < 2; d++) {
            final int i2 = i + (1 - d);
            final int j2 = j + d;
            if (i2 >= nx || j2 >= ny
                || !(inside[i][j] && noValue[i2][j2] || inside[i2][j2] && noValue[i][j])) {
              continue;
            }
            final double x1 = xMin + i * xStep;
            final double y1 = yMin + j * yStep;
            final double x2 = xMin + i2 * xStep;
            final double y2 = yMin + j2 * yStep;
            points[d][i][j] = inside[i][j] ? locate(x1, y1, x2, y2) : locate(x2, y2, x1, y1);
            if (points[d][i][j] != null) {
              count++;
            }
          }
        }
      }
    }

    double[] crossing(int i1, int j1, int i2, int j2) {
      return points[i1 == i2 ? 1 : 0][Math.min(i1, i2)][Math.min(j1, j2)];
    }

    /** The value at a point, {@link Double#NaN} outside the region too. */
    private double value(double x, double y) {
      try {
        final double value = function.value(x, y);
        return Double.isFinite(value) && (region == null || region.accepts(x, y, value)) ? value
            : Double.NaN;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Double.NaN;
      }
    }

    /** The last point with a value, or {@code null} if the values don't tend to a finite one. */
    private double[] locate(double x1, double y1, double x2, double y2) {
      final double dx = x2 - x1;
      final double dy = y2 - y1;
      double lo = 0.0;
      double hi = 1.0;
      double last = value(x1, y1);
      for (int k = 0; k < ITERATIONS; k++) {
        final double mid = (lo + hi) / 2.0;
        final double value = value(x1 + mid * dx, y1 + mid * dy);
        if (Double.isFinite(value)) {
          lo = mid;
          last = value;
        } else {
          hi = mid;
        }
      }
      if (lo > 0.0) {
        final double step = Math.min(SETTLING, lo / 4.0);
        final double v1 = value(x1 + (lo - step) * dx, y1 + (lo - step) * dy);
        final double v2 = value(x1 + (lo - 2.0 * step) * dx, y1 + (lo - 2.0 * step) * dy);
        final double v4 = value(x1 + (lo - 4.0 * step) * dx, y1 + (lo - 4.0 * step) * dy);
        final double near = Math.abs(v1 - v2);
        final double far = Math.abs(v2 - v4);
        if (!(near <= SETTLING_RATIO * far || near <= 1.0e-9 * (1.0 + Math.abs(last)))) {
          return null;
        }
      }
      return new double[] {x1 + lo * dx, y1 + lo * dy, last};
    }
  }

  /** The value of the function between two samples. */
  @FunctionalInterface
  private interface LineValue {
    /**
     * @param t the position from <code>0</code> to <code>1</code> on the grid line which starts at
     *        sample <code>(i, j)</code>
     * @param alongV whether the line runs in the second direction
     */
    double at(int i, int j, double t, boolean alongV);
  }

  /** {@link Double#NaN} where the function has no value. */
  static double value(BinaryNumerical function, double x, double y) {
    try {
      return function.value(x, y);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  /** Place the jumps which {@link #detectJumps} found on their grid lines. */
  private static void locateJumps(SurfaceJumps jumps, double[][][] samples, boolean[][] jumpU,
      boolean[][] jumpV, DoubleBinaryOperator height) {
    for (int i = 0; i < samples.length; i++) {
      for (int j = 0; j < samples[0].length; j++) {
        if (jumpU[i][j]) {
          jumps.setAlongU(i, j, locate(samples[i][j], samples[i + 1][j], height));
        }
        if (jumpV[i][j]) {
          jumps.setAlongV(i, j, locate(samples[i][j], samples[i][j + 1], height));
        }
      }
    }
  }

  private static SurfaceJumps.Jump locate(double[] a, double[] b, DoubleBinaryOperator height) {
    return SurfaceJumps.locate(t -> {
      final double x = a[0] + t * (b[0] - a[0]);
      final double y = a[1] + t * (b[1] - a[1]);
      final double value = height.applyAsDouble(x, y);
      return Double.isFinite(value) ? new double[] {x, y, value} : null;
    }, a, b, 0.0);
  }

  /**
   * Whether neighbouring samples lie on either side of a jump. Values which differ by more than
   * four times the differences next to them do; if the factor is smaller, as for a saw tooth with a
   * few samples for each tooth, the gap has to stay open while the line between them is halved.
   */
  private static boolean isJump(double d, double beside, double threshold, double z1, double z2,
      DoubleUnaryOperator line) {
    if (!(d > threshold) || !(d > 1.5 * beside)) {
      return false;
    }
    if (d > 4.0 * beside) {
      return true;
    }
    final SurfaceJumps.Jump jump = SurfaceJumps.locate(t -> {
      final double value = line.applyAsDouble(t);
      return Double.isFinite(value) ? new double[] {0.0, 0.0, value} : null;
    }, new double[] {0.0, 0.0, z1}, new double[] {0.0, 0.0, z2}, threshold);
    return jump != null && jump.settled();
  }

  /**
   * The grid lines which a jump crosses: neighbouring values that differ by more than 30% of the
   * spread of the data (from its 5th to its 95th percentile) and by more than the differences next
   * to them along the same line, see {@link #isJump}.
   *
   * @param jumpU set where the jump lies between sample {@code (i, j)} and {@code (i + 1, j)}
   * @param jumpV set where it lies between {@code (i, j)} and {@code (i, j + 1)}
   */
  private static void detectJumps(double[][] z, int nx, int ny, boolean[][] jumpU,
      boolean[][] jumpV, LineValue line) {
    int count = 0;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (Double.isFinite(z[i][j])) {
          count++;
        }
      }
    }
    if (count < 16) {
      return;
    }
    double[] finite = new double[count];
    int k = 0;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (Double.isFinite(z[i][j])) {
          finite[k++] = z[i][j];
        }
      }
    }
    java.util.Arrays.sort(finite);
    double spread = finite[(int) (0.95 * (count - 1))] - finite[(int) (0.05 * (count - 1))];
    if (!(spread > 0.0)) {
      return;
    }
    double threshold = 0.3 * spread;
    for (int i = 0; i + 1 < nx; i++) {
      for (int j = 0; j < ny; j++) {
        double d = difference(z, i, j, i + 1, j, nx, ny);
        final int fi = i;
        final int fj = j;
        if (isJump(d,
            Math.max(difference(z, i - 1, j, i, j, nx, ny),
                difference(z, i + 1, j, i + 2, j, nx, ny)),
            threshold, z[i][j], z[i + 1][j], t -> line.at(fi, fj, t, false))) {
          jumpU[i][j] = true;
        }
      }
    }
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j + 1 < ny; j++) {
        double d = difference(z, i, j, i, j + 1, nx, ny);
        final int fi = i;
        final int fj = j;
        if (isJump(d,
            Math.max(difference(z, i, j - 1, i, j, nx, ny),
                difference(z, i, j + 1, i, j + 2, nx, ny)),
            threshold, z[i][j], z[i][j + 1], t -> line.at(fi, fj, t, true))) {
          jumpV[i][j] = true;
        }
      }
    }
  }

  /** The absolute difference of two samples; 0 where either is missing or off the grid. */
  private static double difference(double[][] z, int i1, int j1, int i2, int j2, int nx, int ny) {
    if (i1 < 0 || j1 < 0 || i2 < 0 || j2 < 0 || i1 >= nx || i2 >= nx || j1 >= ny || j2 >= ny) {
      return 0.0;
    }
    double d = Math.abs(z[i2][j2] - z[i1][j1]);
    return Double.isFinite(d) ? d : 0.0;
  }

  /** An upper bound on refinement, so a large MaxRecursion cannot build a mesh nothing renders. */
  private static final long MAX_REFINED_SAMPLES = 250_000L;

  /** How far a refined sample may sit from the estimate before the grid counts as unresolved. */
  private static final double FLATNESS_TOLERANCE = 0.01;

  private static double[][] sample(BinaryNumerical hbn, double xMin, double xStep, double yMin,
      double yStep, int nx, int ny, final IExpr[] options, EvalEngine engine) {
    double[][] z = new double[nx][ny];
    for (int i = 0; i < nx; i++) {
      double x = xMin + i * xStep;
      for (int j = 0; j < ny; j++) {
        Plot3DTools.monitor(options[Plot3DTools.X_EVALUATION_MONITOR], engine);
        z[i][j] = hbn.value(x, yMin + j * yStep);
      }
    }
    return z;
  }

  /**
   * Whether the finer grid agrees with what the coarse one predicted.
   *
   * <p>
   * Every point of the coarse grid is also a point of the finer one, so the points in between are
   * the new information. Each is compared with the straight line between the two coarse samples it
   * sits between: where the surface is flat the two agree, and where it bends they do not. When
   * every new point lands within the tolerance, another doubling would only repeat what is already
   * drawn.
   */
  private static boolean isResolved(double[][] coarse, double[][] fine, int nx, int ny) {
    double min = Double.MAX_VALUE;
    double max = -Double.MAX_VALUE;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        double value = coarse[i][j];
        if (Double.isFinite(value)) {
          min = Math.min(min, value);
          max = Math.max(max, value);
        }
      }
    }
    if (min > max) {
      return true; // nothing finite to resolve
    }
    double span = max > min ? max - min : 1.0;
    double tolerance = FLATNESS_TOLERANCE * span;

    for (int i = 0; i < nx - 1; i++) {
      for (int j = 0; j < ny; j++) {
        if (!midpointFits(coarse[i][j], coarse[i + 1][j], fine[2 * i + 1][2 * j], tolerance)) {
          return false;
        }
      }
    }
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny - 1; j++) {
        if (!midpointFits(coarse[i][j], coarse[i][j + 1], fine[2 * i][2 * j + 1], tolerance)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * <code>true</code> if the fine sample <code>actual</code> between the coarse samples
   * <code>a</code> and <code>b</code> lies within <code>tolerance</code> of their midpoint. Where a
   * value is not finite only a hole appearing or disappearing between the samples counts.
   */
  private static boolean midpointFits(double a, double b, double actual, double tolerance) {
    if (!Double.isFinite(a) || !Double.isFinite(b) || !Double.isFinite(actual)) {
      // a hole appearing between two samples is exactly what refinement is for
      return Double.isFinite(a) == Double.isFinite(actual);
    }
    return Math.abs(actual - (a + b) / 2.0) <= tolerance;
  }

  /** How far beside a pole the function is looked at, as a part of the distance of two samples. */
  private static final double BESIDE_A_POLE = 1.0e-6;

  /**
   * A sample on a pole, or at a single point where the function isn't defined, takes the value
   * right beside it. The function has values on both sides there, other than where its values end.
   */
  private static void moveOffPoles(double[][] z, DoubleBinaryOperator height, double xMin,
      double xStep, double yMin, double yStep) {
    for (int i = 0; i < z.length; i++) {
      for (int j = 0; j < z[i].length; j++) {
        if (Double.isFinite(z[i][j])) {
          continue;
        }
        final double x = xMin + i * xStep;
        final double y = yMin + j * yStep;
        final double besideX = BESIDE_A_POLE * xStep;
        final double besideY = 0.618 * BESIDE_A_POLE * yStep;
        final double after = height.applyAsDouble(x + besideX, y + besideY);
        if (Double.isFinite(after)
            && Double.isFinite(height.applyAsDouble(x - besideX, y - besideY))) {
          z[i][j] = after;
        }
      }
    }
  }

  /**
   * Where the edge of the region crosses a grid line, as a point on the surface.
   *
   * <p>
   * The predicate answers yes or no and nothing else, so the crossing is found by halving the grid
   * line rather than by interpolating a value. Where the function has no value the height is the one
   * between the two samples.
   */
  private static Plot3DTools.RegionEdge regionEdge(double[][][] unmasked,
      RegionFunctionFilter region, DoubleBinaryOperator height) {
    if (unmasked == null || region == null) {
      return null;
    }
    return (i1, j1, i2, j2) -> {
      double[] from = unmasked[i1][j1];
      double[] to = unmasked[i2][j2];
      if (from == null || to == null) {
        return null;
      }
      final DoubleBinaryOperator onSurface = (px, py) -> {
        final double value = height.applyAsDouble(px, py);
        if (Double.isFinite(value)) {
          return value;
        }
        final double t = Math.abs(to[0] - from[0]) > Math.abs(to[1] - from[1])
            ? (px - from[0]) / (to[0] - from[0])
            : (py - from[1]) / (to[1] - from[1]);
        return from[2] + t * (to[2] - from[2]);
      };
      final double[] at = RegionClip.crossing(
          (px, py) -> region.accepts(px, py, onSurface.applyAsDouble(px, py)), from[0], from[1],
          to[0], to[1]);
      return new double[] {at[0], at[1], onSurface.applyAsDouble(at[0], at[1])};
    };
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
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
    return 0;
  }

  @Override
  protected boolean samplesFirstArgument() {
    // the function is evaluated at the sample points: a function which iterates until its values
    // agree never stops on symbolic coordinates
    return true;
  }

  @Override
  protected long symbolicFirstArgumentMillis() {
    // D(f, x) or an expansion is still done once with symbolic coordinates, if it finishes
    return PLOT_SYMBOLIC_MILLIS;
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
    // read from the call by its name
    options.add(S.Automatic, S.TargetUnits);
    setOptions(newSymbol, options.keys(), options.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    return 0;
  }
}
