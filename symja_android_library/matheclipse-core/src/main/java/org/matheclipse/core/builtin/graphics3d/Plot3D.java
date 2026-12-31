package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.builtin.graphics.PlotEndpoints;
import java.util.List;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.GraphicsUtil;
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
      final IExpr targetUnits =
          GraphicsOptions.optionValue(originalAST, S.TargetUnits, S.Automatic);
      final IAST samplePoint = F.List(F.Rule(xVar, F.num((xMinD + xMaxD) / 2.0)),
          F.Rule(yVar, F.num((yMinD + yMaxD) / 2.0)));
      options[X_PLOT_STYLE] = Plot3DTools.plotStyle(options, functions.argSize());
      for (int f = 1; f <= functions.argSize(); f++) {
        // a quantity valued function is plotted by its magnitude
        IExpr plotted = QuantityFunctions.quantityPlotFunction(((IAST) functions).get(f),
            samplePoint, targetUnits, engine);
        IExpr surface = buildSurface(plotted, f - 1, xVar, yVar, xMinD, xMaxD, yMinD, yMaxD, nx, ny,
            options, colorBuilder, engine);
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
              F.Rule(S.Axes, S.True), F.Rule(S.Lighting, Plot3DTools.PLOT_LIGHTING)},
          false, new IExpr[] {xVar, yVar, zLabel});
      return Plot3DTools.withVerticalPlotRange(graphics, F.List(F.num(xMinD), F.num(xMaxD)),
          F.List(F.num(yMinD), F.num(yMaxD)));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.Plot3D, rex, engine);
    }
  }

  private static IExpr buildSurface(IExpr function, int index, ISymbol xVar, ISymbol yVar,
      double xMinD, double xMaxD, double yMinD, double yMaxD, int nx, int ny, final IExpr[] options,
      PlotColorFunction.Builder colorBuilder, EvalEngine engine) {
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

    // an Exclusions curve runs through the surface and takes the samples on it with it, the same
    // way a value that is not a number is left out
    applyExclusions(z, xMinD, xStep, yMinD, yStep, nx, ny, xVar, yVar,
        options[Plot3DTools.X_EXCLUSIONS], engine);

    // Exclusions -> Automatic: where neighbouring samples jump the function is discontinuous - a
    // branch cut, a step - and the surface is left open there rather than stitched across it.
    boolean[][] cut = null;
    // the samples as they were before a jump took any of them, and the grid lines a jump crosses:
    // what the cells along the cut are redrawn from further down
    double[][] full = null;
    boolean[][] jumpU = new boolean[nx][ny];
    boolean[][] jumpV = new boolean[nx][ny];
    if (options[Plot3DTools.X_EXCLUSIONS] == S.Automatic) {
      full = new double[nx][];
      for (int i = 0; i < nx; i++) {
        full[i] = z[i].clone();
      }
      cut = detectJumps(z, nx, ny, jumpU, jumpV);
      for (int i = 0; i < nx; i++) {
        for (int j = 0; j < ny; j++) {
          if (cut[i][j]) {
            z[i][j] = Double.NaN;
          }
        }
      }
    }

    // The RegionFunction is answered per sample but the values are kept: a cell the edge of the
    // region runs through is cut along that edge rather than dropped, and cutting it interpolates
    // across the cell, so it needs the height at every corner. What the region decides is which
    // samples are part of the picture, which is what the visible band is then measured over.
    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);
    boolean[][] inside = applyRegionFunction(z, xMinD, xStep, yMinD, yStep, nx, ny, region, engine);

    int finiteCount = 0;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (inside[i][j]) {
          finiteCount++;
        }
      }
    }
    if (finiteCount == 0) {
      return F.NIL;
    }

    final DomainEdge domain = domainEdge
        ? new DomainEdge(hbn, region, z, inside, noValue, xMinD, xStep, yMinD, yStep, engine)
        : null;

    // a function with a pole would otherwise stretch the box over its whole range and flatten
    // everything else into the floor, so the visible band is narrowed to the body of the data
    final int edgeCount = domain == null ? 0 : domain.count;
    double[] valid = new double[finiteCount + edgeCount];
    int v = 0;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (inside[i][j]) {
          valid[v++] = z[i][j];
        }
      }
    }
    if (edgeCount > 0) {
      // the rim of a hemisphere lies lower than each of its samples
      for (double[][][] lines : domain.points) {
        for (double[][] row : lines) {
          for (double[] point : row) {
            if (point != null) {
              valid[v++] = point[2];
            }
          }
        }
      }
    }
    double[] range = GraphicsUtil.automaticPlotRange3D(valid);
    double zMin = range[1] > range[0] ? range[0] : -1.0;
    double zMax = range[1] > range[0] ? range[1] : 1.0;
    // the colouring is built here, where the drawn extent of every axis is finally known
    PlotColorFunction colorMap =
        colorBuilder.ranges(xMinD, xMaxD, yMinD, yMaxD, zMin, zMax).build();

    boolean clipToNothing = options[Plot3DTools.X_CLIPPING_STYLE].isNone();
    double[][][] grid = new double[nx][ny][];
    // the same points, region or no region, so that a cell the boundary crosses is still a cell
    double[][][] unmasked = region == null && edgeCount == 0 ? null : new double[nx][ny][];
    IExpr[][] colors = colorMap == null ? null : new IExpr[nx][ny];
    for (int i = 0; i < nx; i++) {
      double x = xMinD + i * xStep;
      for (int j = 0; j < ny; j++) {
        double y = yMinD + j * yStep;
        double value = z[i][j];
        if (!Double.isFinite(value)) {
          // leave a hole where the function has no value rather than a wall at the top of the box
          if (edgeCount > 0 && noValue[i][j]) {
            unmasked[i][j] = new double[] {x, y, Double.NaN};
          }
          continue;
        }
        // a sample beyond the visible band is pinned to it, which is what keeps a steep but finite
        // slope from escaping the box; a sample that is not finite at all is dropped above.
        // ClippingStyle -> None asks for what lies beyond the band to be left out instead, so the
        // surface is open where it leaves the box rather than capped flat against it
        if (clipToNothing && (value < zMin || value > zMax)) {
          continue;
        }
        double clamped = Math.max(zMin, Math.min(zMax, value));
        double[] point = new double[] {x, y, clamped};
        if (unmasked != null) {
          unmasked[i][j] = point;
        }
        if (inside[i][j]) {
          grid[i][j] = point;
        }
        if (colors != null) {
          // the scaling is the colouring's own business now: it is handed the point as it is
          colors[i][j] = colorMap.color(x, y, clamped);
        }
      }
    }

    // the shades of MeshShading take the place of the colour function
    final boolean shaded = MeshPatches.paints(options);
    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, colors != null && !shaded);
    Plot3DTools.applyStyle(builder,
        Plot3DTools.surfaceStyle(index, options[X_PLOT_STYLE], shaded), options[X_MESH]);
    // explicit mesh functions draw the mesh in place of the sampling grid's lines, not beside them
    IExpr meshFunctions = options[Plot3DTools.X_MESH_FUNCTIONS];
    meshFunctions = Plot3DTools.coordinateMeshFunctions(meshFunctions, options[X_MESH]);
    boolean byFunctions = meshFunctions != S.Automatic && !meshFunctions.isNone();
    final Plot3DTools.RegionEdge regionEdge = regionEdge(unmasked, region, zMin, zMax);
    final double low = zMin;
    final double high = zMax;
    final double[][][] corners = unmasked;
    final Plot3DTools.RegionEdge edge = edgeCount == 0 ? regionEdge : (i1, j1, i2, j2) -> {
      if (!noValue[i2][j2]) {
        return regionEdge == null || corners[i2][j2] == null ? null
            : regionEdge.crossing(i1, j1, i2, j2);
      }
      final double[] point = domain.crossing(i1, j1, i2, j2);
      if (point == null || clipToNothing && (point[2] < low || point[2] > high)) {
        return null;
      }
      return new double[] {point[0], point[1], Math.max(low, Math.min(high, point[2]))};
    };
    final Plot3DTools.CutCells cutCells = Plot3DTools.addSurface(builder, grid, false, false,
        colors, true, byFunctions || shaded ? S.None : options[X_MESH],
        options[Plot3DTools.X_MESH_STYLE],
        unmasked, inside, edge);
    // the lines of the mesh functions, and the rim of the surface, belong to the complex as
    // Mathematica writes them; Automatic draws the rim. The exclusion lines below stay outside
    if (!shaded) {
      Plot3DTools.addMeshSegments(builder,
          Plot3DTools.meshFunctionCurves(builder, grid, meshFunctions, options[X_MESH], engine),
          options[Plot3DTools.X_MESH_STYLE]);
    }
    // A masked grid can only drop whole cells, which leaves the two lips of a cut as staircases a
    // cell apart. The cells along the cut are drawn here instead, each sheet up to where the jump
    // really is, so the lips are as smooth as the cut.
    IAST smoothRim = F.NIL;
    double[][][] outline = grid;
    if (cut != null && region == null) {
      double[][][] whole = new double[nx][ny][];
      for (int i = 0; i < nx; i++) {
        for (int j = 0; j < ny; j++) {
          double value = full[i][j];
          if (grid[i][j] != null) {
            whole[i][j] = grid[i][j];
          } else if (cut[i][j] && Double.isFinite(value)
              && !(clipToNothing && (value < zMin || value > zMax))) {
            whole[i][j] = new double[] {xMinD + i * xStep, yMinD + j * yStep,
                Math.max(zMin, Math.min(zMax, value))};
          }
        }
      }
      smoothRim = new JumpPatcher(builder, whole, cut, jumpU, jumpV, hbn, colorMap, zMin, zMax)
          .patch();
      // the outline is the rim of the plot, not the lips of the cut
      outline = whole;
    }
    if (shaded) {
      // with the cells along a cut in place, which are a part of the surface as well
      MeshPatches.paintGraph(builder, nx, ny, options, engine);
    }
    IExpr complex =
        Plot3DTools.withBoundary(builder, outline, options[Plot3DTools.X_BOUNDARY_STYLE], true,
            outline == grid ? null : jumpU, outline == grid ? null : jumpV, cutCells);

    if (complex.isNIL()) {
      return complex;
    }

    // the exclusion lines are kept outside the GraphicsComplex so that they carry their own
    // colour rather than being shaded along with the surface they lie on
    IASTAppendable decorated = F.ListAlloc(6);
    decorated.append(complex);

    // ExclusionsStyle -> {surfaces, curves}: the edges the surface was opened along, in the style
    // the curves are given
    IExpr exclusionsStyle =
        options[Plot3DTools.indexOf(Plot3DTools.surfacePlot(), S.ExclusionsStyle)];
    if (cut != null && exclusionsStyle.isList2() && !exclusionsStyle.second().isNone()) {
      IAST rim = smoothRim.isPresent() ? smoothRim : exclusionRim(grid, cut, nx, ny);
      if (rim.argSize() > 0) {
        decorated.append(exclusionsStyle.second());
        decorated.append(rim);
      }
    }
    return decorated.argSize() == 1 ? complex : decorated;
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

  /**
   * The samples on the far side of a jump: neighbouring values that differ by more than 30% of the
   * spread of the data (from its 5th to its 95th percentile) and by more than four times the
   * differences next to them along the same line, which is what tells a jump from a steep slope.
   *
   * @param jumpU set where the jump lies between sample {@code (i, j)} and {@code (i + 1, j)}
   * @param jumpV set where it lies between {@code (i, j)} and {@code (i, j + 1)}
   */
  private static boolean[][] detectJumps(double[][] z, int nx, int ny, boolean[][] jumpU,
      boolean[][] jumpV) {
    boolean[][] cut = new boolean[nx][ny];
    int count = 0;
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (Double.isFinite(z[i][j])) {
          count++;
        }
      }
    }
    if (count < 16) {
      return cut;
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
      return cut;
    }
    double threshold = 0.3 * spread;
    for (int i = 0; i + 1 < nx; i++) {
      for (int j = 0; j < ny; j++) {
        double d = difference(z, i, j, i + 1, j, nx, ny);
        if (d > threshold && d > 4.0 * Math.max(difference(z, i - 1, j, i, j, nx, ny),
            difference(z, i + 1, j, i + 2, j, nx, ny))) {
          cut[i + 1][j] = true;
          jumpU[i][j] = true;
        }
      }
    }
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j + 1 < ny; j++) {
        double d = difference(z, i, j, i, j + 1, nx, ny);
        if (d > threshold && d > 4.0 * Math.max(difference(z, i, j - 1, i, j, nx, ny),
            difference(z, i, j + 1, i, j + 2, nx, ny))) {
          cut[i][j + 1] = true;
          jumpV[i][j] = true;
        }
      }
    }
    return cut;
  }

  /** The absolute difference of two samples; 0 where either is missing or off the grid. */
  private static double difference(double[][] z, int i1, int j1, int i2, int j2, int nx, int ny) {
    if (i1 < 0 || j1 < 0 || i2 < 0 || j2 < 0 || i1 >= nx || i2 >= nx || j1 >= ny || j2 >= ny) {
      return 0.0;
    }
    double d = Math.abs(z[i2][j2] - z[i1][j1]);
    return Double.isFinite(d) ? d : 0.0;
  }

  /**
   * The edges of the grid that border a cell opened by {@link #detectJumps}: the lines the surface
   * was cut along.
   */
  private static IAST exclusionRim(double[][][] grid, boolean[][] cut, int nx, int ny) {
    IASTAppendable lines = F.ListAlloc();
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (grid[i][j] == null) {
          continue;
        }
        if (i + 1 < nx && grid[i + 1][j] != null
            && (openedCell(grid, cut, i, j - 1, nx, ny) || openedCell(grid, cut, i, j, nx, ny))) {
          lines.append(segment(grid[i][j], grid[i + 1][j]));
        }
        if (j + 1 < ny && grid[i][j + 1] != null
            && (openedCell(grid, cut, i - 1, j, nx, ny) || openedCell(grid, cut, i, j, nx, ny))) {
          lines.append(segment(grid[i][j], grid[i][j + 1]));
        }
      }
    }
    return lines;
  }

  /** Whether the cell with lower corner (i, j) is missing a corner that a jump removed. */
  private static boolean openedCell(double[][][] grid, boolean[][] cut, int i, int j, int nx,
      int ny) {
    if (i < 0 || j < 0 || i + 1 >= nx || j + 1 >= ny) {
      return false;
    }
    return cut[i][j] || cut[i + 1][j] || cut[i][j + 1] || cut[i + 1][j + 1];
  }

  /**
   * Draws the cells a jump runs through: every sheet of the surface up to the jump itself.
   *
   * <p>
   * Where the jump crosses a grid line it is placed by halving the line - a trial point belongs to
   * the end whose height it is nearer to - which also gives the height of the surface on either
   * side of it. A cell is then the polygons its corners fall into once the crossed lines are
   * taken away, each closed along the jump by the two crossings that bound it.
   */
  private static final class JumpPatcher {
    private static final int ITERATIONS = 14;

    private final GraphicsComplexBuilder builder;
    private final double[][][] whole;
    private final boolean[][] cut;
    private final boolean[][] jumpU;
    private final boolean[][] jumpV;
    private final BinaryNumerical function;
    private final PlotColorFunction colorMap;
    private final double zMin;
    private final double zMax;
    private final java.util.Map<Long, double[][]> crossings = new java.util.HashMap<>();
    private final IASTAppendable rim = F.ListAlloc();

    JumpPatcher(GraphicsComplexBuilder builder, double[][][] whole, boolean[][] cut,
        boolean[][] jumpU, boolean[][] jumpV, BinaryNumerical function, PlotColorFunction colorMap,
        double zMin, double zMax) {
      this.builder = builder;
      this.whole = whole;
      this.cut = cut;
      this.jumpU = jumpU;
      this.jumpV = jumpV;
      this.function = function;
      this.colorMap = colorMap;
      this.zMin = zMin;
      this.zMax = zMax;
    }

    /** @return the lines along the cut, one per polygon that ends on it */
    IAST patch() {
      int nx = whole.length;
      int ny = whole[0].length;
      for (int i = 0; i + 1 < nx; i++) {
        for (int j = 0; j + 1 < ny; j++) {
          int[] ci = {i, i + 1, i + 1, i};
          int[] cj = {j, j, j + 1, j + 1};
          // the lines of the cell in the order its corners are walked
          boolean[] jump = {jumpU[i][j], jumpV[i + 1][j], jumpU[i][j + 1], jumpV[i][j]};
          boolean complete = true;
          boolean opened = jump[0] || jump[1] || jump[2] || jump[3];
          for (int k = 0; k < 4; k++) {
            complete &= whole[ci[k]][cj[k]] != null;
            opened |= cut[ci[k]][cj[k]];
          }
          if (!complete || !opened) {
            continue; // nothing to draw, or drawn already as a whole cell
          }
          int jumps = (jump[0] ? 1 : 0) + (jump[1] ? 1 : 0) + (jump[2] ? 1 : 0) + (jump[3] ? 1 : 0);
          if (jumps == 0) {
            polygon(false, whole[ci[0]][cj[0]], whole[ci[1]][cj[1]], whole[ci[2]][cj[2]],
                whole[ci[3]][cj[3]]);
          } else if (jumps == 1) {
            // the cut ends inside the cell: it is opened along the crossed line only, and split
            // at the middle of the line opposite so that neither half spans the jump
            int s = jump[0] ? 0 : jump[1] ? 1 : jump[2] ? 2 : 3;
            double[] a = whole[ci[(s + 2) % 4]][cj[(s + 2) % 4]];
            double[] b = whole[ci[(s + 3) % 4]][cj[(s + 3) % 4]];
            double[] middle = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
            polygon(false, side(ci, cj, s, false), whole[ci[(s + 1) % 4]][cj[(s + 1) % 4]], a,
                middle);
            polygon(false, middle, b, whole[ci[s]][cj[s]], side(ci, cj, s, true));
          } else {
            for (int s = 0; s < 4; s++) {
              if (!jump[s]) {
                continue;
              }
              // the corners after line s, up to the next line the jump crosses
              java.util.List<double[]> points = new java.util.ArrayList<>(5);
              points.add(side(ci, cj, s, false));
              int k = (s + 1) % 4;
              points.add(whole[ci[k]][cj[k]]);
              while (!jump[k]) {
                k = (k + 1) % 4;
                points.add(whole[ci[k]][cj[k]]);
              }
              points.add(side(ci, cj, k, true));
              polygon(true, points.toArray(new double[0][]));
            }
          }
        }
      }
      return rim;
    }

    /**
     * The surface at the jump on line {@code s} of a cell, on the side of the corner the line
     * starts at ({@code atStart}) or of the one it ends at.
     */
    private double[] side(int[] ci, int[] cj, int s, boolean atStart) {
      int i1 = ci[s];
      int j1 = cj[s];
      int i2 = ci[(s + 1) % 4];
      int j2 = cj[(s + 1) % 4];
      // one crossing per grid line, whichever of its two cells asks, so the cells meet along it
      boolean forward = i1 < i2 || j1 < j2;
      int li = forward ? i1 : i2;
      int lj = forward ? j1 : j2;
      long key = (((long) li) << 32 | lj) * 2 + (i1 == i2 ? 1 : 0);
      double[][] both = crossings.get(key);
      if (both == null) {
        both = locate(whole[li][lj], whole[forward ? i2 : i1][forward ? j2 : j1]);
        crossings.put(key, both);
      }
      return both[atStart == forward ? 0 : 1];
    }

    /** The jump between two samples: the point of the surface next to it on either side. */
    private double[][] locate(double[] a, double[] b) {
      double lo = 0.0;
      double hi = 1.0;
      double za = a[2];
      double zb = b[2];
      for (int k = 0; k < ITERATIONS; k++) {
        double mid = (lo + hi) / 2.0;
        double value;
        try {
          value = function.value(a[0] + mid * (b[0] - a[0]), a[1] + mid * (b[1] - a[1]));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          break;
        }
        if (!Double.isFinite(value)) {
          break;
        }
        value = Math.max(zMin, Math.min(zMax, value));
        if (Math.abs(value - za) <= Math.abs(value - zb)) {
          lo = mid;
          za = value;
        } else {
          hi = mid;
          zb = value;
        }
      }
      double t = (lo + hi) / 2.0;
      double x = a[0] + t * (b[0] - a[0]);
      double y = a[1] + t * (b[1] - a[1]);
      return new double[][] {{x, y, za}, {x, y, zb}};
    }

    private void polygon(boolean endsOnCut, double[]... points) {
      // Newell's normal of the polygon, for the vertices the surface does not have yet; the cell
      // is walked counter-clockwise seen from above, as every cell of the surface is
      double nx = 0.0;
      double ny = 0.0;
      double nz = 0.0;
      for (int k = 0; k < points.length; k++) {
        double[] p = points[k];
        double[] q = points[(k + 1) % points.length];
        nx += (p[1] - q[1]) * (p[2] + q[2]);
        ny += (p[2] - q[2]) * (p[0] + q[0]);
        nz += (p[0] - q[0]) * (p[1] + q[1]);
      }
      double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
      double[] normal = length > 1e-12 ? new double[] {nx / length, ny / length, nz / length} : null;
      int[] face = new int[points.length];
      int count = 0;
      for (double[] p : points) {
        int vertex = builder.addVertex(p[0], p[1], p[2], normal,
            colorMap == null ? null : colorMap.color(p[0], p[1], p[2]));
        if (count == 0 || (face[count - 1] != vertex && face[0] != vertex)) {
          face[count++] = vertex;
        }
      }
      if (count >= 3) {
        builder.addPolygon(count == face.length ? face : java.util.Arrays.copyOf(face, count));
      }
      if (endsOnCut) {
        rim.append(segment(points[points.length - 1], points[0]));
      }
    }
  }

  private static IAST segment(double[] p, double[] q) {
    return F.Line(F.List(F.List(F.num(p[0]), F.num(p[1]), F.num(p[2])),
        F.List(F.num(q[0]), F.num(q[1]), F.num(q[2]))));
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

  /**
   * Punches out every sample the {@code RegionFunction} does not accept.
   *
   * <p>
   * The predicate is given the point as {@code region[x, y, z]} and anything but {@code True}
   * leaves a hole, which is the same thing that happens where the function has no value, so the
   * surface simply stops at the edge of the region.
   */
  private static boolean[][] applyRegionFunction(double[][] z, double xMin, double xStep,
      double yMin, double yStep, int nx, int ny, RegionFunctionFilter region, EvalEngine engine) {
    boolean[][] inside = new boolean[nx][ny];
    for (int i = 0; i < nx; i++) {
      double x = xMin + i * xStep;
      for (int j = 0; j < ny; j++) {
        inside[i][j] = Double.isFinite(z[i][j])
            && (region == null || region.accepts(x, yMin + j * yStep, z[i][j]));
      }
    }
    return inside;
  }

  /**
   * Where the edge of the region crosses a grid line, as a point on the surface.
   *
   * <p>
   * The predicate answers yes or no and nothing else, so the crossing is found by halving the grid
   * line rather than by interpolating a value. The height along it is interpolated between the two
   * samples: the boundary is already being followed to first order inside one cell, and evaluating
   * the plotted function again at every step of every bisection would cost more than the whole
   * sampling did.
   */
  private static Plot3DTools.RegionEdge regionEdge(double[][][] unmasked,
      RegionFunctionFilter region, double zMin, double zMax) {
    if (unmasked == null || region == null) {
      return null;
    }
    return (i1, j1, i2, j2) -> {
      double[] from = unmasked[i1][j1];
      double[] to = unmasked[i2][j2];
      if (from == null || to == null) {
        return null;
      }
      double[] at = RegionClip.crossing((px, py) -> {
        double t = Math.abs(to[0] - from[0]) > Math.abs(to[1] - from[1])
            ? (px - from[0]) / (to[0] - from[0])
            : (py - from[1]) / (to[1] - from[1]);
        return region.accepts(px, py, from[2] + t * (to[2] - from[2]));
      }, from[0], from[1], to[0], to[1]);
      double t = Math.abs(to[0] - from[0]) > Math.abs(to[1] - from[1])
          ? (at[0] - from[0]) / (to[0] - from[0])
          : (at[1] - from[1]) / (to[1] - from[1]);
      double height = Math.max(zMin, Math.min(zMax, from[2] + t * (to[2] - from[2])));
      return new double[] {at[0], at[1], height};
    };
  }

  /**
   * Cuts the surface along the curves {@code Exclusions} names.
   *
   * <p>
   * An exclusion is an equation in the plot variables, such as {@code x == 0}. The grid almost
   * never lands exactly on such a curve, so what is looked for is the crossing: where the two sides
   * of the equation swap over between one sample and the next, both samples are dropped and the
   * surface is left open along the curve rather than being stitched across it.
   *
   * <p>
   * {@code Automatic} means the curves are found by sampling alone, which is what dropping every
   * value that is not a number already does.
   */
  private static void applyExclusions(double[][] z, double xMin, double xStep, double yMin,
      double yStep, int nx, int ny, ISymbol xVar, ISymbol yVar, IExpr exclusions,
      EvalEngine engine) {
    if (exclusions.isNone() || exclusions == S.Automatic || !exclusions.isPresent()) {
      return;
    }
    IAST list = exclusions.isList() ? (IAST) exclusions : F.list(exclusions);
    for (int k = 1; k < list.size(); k++) {
      IExpr difference = asDifference(list.get(k));
      if (difference.isNIL()) {
        continue;
      }
      double[][] sign = new double[nx][ny];
      for (int i = 0; i < nx; i++) {
        double x = xMin + i * xStep;
        for (int j = 0; j < ny; j++) {
          double y = yMin + j * yStep;
          IExpr value = engine
              .evalN(F.subst(difference, F.List(F.Rule(xVar, F.num(x)), F.Rule(yVar, F.num(y)))));
          sign[i][j] = value.isNumber() ? value.evalfNaN() : Double.NaN;
        }
      }
      boolean[][] cut = new boolean[nx][ny];
      for (int i = 0; i < nx; i++) {
        for (int j = 0; j < ny; j++) {
          if (crosses(sign, i, j, i + 1, j, nx, ny) || crosses(sign, i, j, i, j + 1, nx, ny)) {
            cut[i][j] = true;
          }
        }
      }
      for (int i = 0; i < nx; i++) {
        for (int j = 0; j < ny; j++) {
          if (cut[i][j]) {
            z[i][j] = Double.NaN;
          }
        }
      }
    }
  }

  private static boolean crosses(double[][] sign, int i1, int j1, int i2, int j2, int nx, int ny) {
    if (i2 >= nx || j2 >= ny) {
      return false;
    }
    double a = sign[i1][j1];
    double b = sign[i2][j2];
    if (!Double.isFinite(a) || !Double.isFinite(b)) {
      return false;
    }
    return a == 0.0 || b == 0.0 || (a < 0.0) != (b < 0.0);
  }

  /** An exclusion as an expression that is zero on the excluded curve. */
  private static IExpr asDifference(IExpr exclusion) {
    if (exclusion.isEqual() && ((IAST) exclusion).argSize() == 2) {
      return F.Subtract(((IAST) exclusion).arg1(), ((IAST) exclusion).arg2());
    }
    if (exclusion.isAST(S.Unequal, 3)) {
      return F.Subtract(((IAST) exclusion).arg1(), ((IAST) exclusion).arg2());
    }
    return exclusion.isNumber() ? F.NIL : exclusion;
  }

  private static double scale(double value, double min, double max) {
    return max > min ? (value - min) / (max - min) : 0.5;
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
}
