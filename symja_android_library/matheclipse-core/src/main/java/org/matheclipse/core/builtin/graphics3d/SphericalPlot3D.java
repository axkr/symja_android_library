package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.List;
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
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * {@code SphericalPlot3D[r, {theta, tmin, tmax}, {phi, pmin, pmax}]} - the surface whose distance
 * from the origin in the direction {@code (theta, phi)} is {@code r}.
 *
 * <p>
 * {@code theta} is measured from the positive z axis and {@code phi} is the azimuth measured from
 * the positive x axis.
 */
public class SphericalPlot3D extends AbstractFunctionOptionEvaluator {

  public SphericalPlot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    // a display wrapper comes off before the argument's shape is read, so a labelled dataset is
    // still recognised as a dataset; Plot3DTools.graphics3D puts the label back on the finished
    // primitives, reading it from the original call
    ast = PlotWrapper.stripFirstArgument(ast);
    if (argSize < 3) {
      return F.NIL;
    }
    double[] theta = range(ast.arg2(), S.SphericalPlot3D, engine);
    double[] phi = range(ast.arg3(), S.SphericalPlot3D, engine);
    if (theta == null || phi == null) {
      return F.NIL;
    }
    ISymbol thetaVar = (ISymbol) ((IAST) ast.arg2()).arg1();
    ISymbol phiVar = (ISymbol) ((IAST) ast.arg3()).arg1();

    // r(theta, phi) with a value of {1, 2} is two surfaces, which only its value can say
    List<IExpr> written = new ArrayList<>();
    if (ast.arg1().isList()) {
      ((IAST) ast.arg1()).forEach(written::add, 1);
    } else {
      written.add(ast.arg1());
    }
    IAST functions = F.List(PlotShapeProbe.split(written,
        PlotShapeProbe.rangeProbes(new IExpr[] {thetaVar, phiVar},
            new double[] {theta[0], phi[0]}, new double[] {theta[1], phi[1]}),
        PlotShapeProbe.SCALAR, false, engine).toArray(new IExpr[0]));
    int[] samples = Plot3DTools.plotPoints(options[Plot3DTools.X_PLOT_POINTS], 40);
    PlotColorFunction.Builder colorBuilder = Plot3DTools
        .plotColors(PlotColorFunction.Family.SPHERICAL_3D, options, S.SphericalPlot3D, engine);

    IASTAppendable graphicsList = F.ListAlloc(functions.argSize());
    final VisibleRange visible = new VisibleRange(options);
    options[Plot3DTools.X_PLOT_STYLE] = Plot3DTools.plotStyle(options, functions.argSize());
    Plot3DTools.applyTheme(options);
    List<Supplier<IExpr>> surfaces = new ArrayList<>();
    for (int k = 1; k <= functions.argSize(); k++) {
      surfaces.add(buildSurface(functions.get(k), k - 1, thetaVar, theta, phiVar, phi, samples,
          options, colorBuilder, engine, visible));
    }
    // each surface is cut at the range of all of them
    surfaces.forEach(surface -> graphicsList.appendIfPresent(surface.get()));
    if (graphicsList.argSize() == 0) {
      return F.NIL;
    }
    return Plot3DTools.surfaceGraphics3D(graphicsList, originalAST, argSize, options, visible);
  }

  /**
   * The {@code {start, end}} of an iterator, which may run downwards, or {@code null} when it is
   * not one.
   *
   * <p>
   * The shape is checked before anything is cast. The previous version cast the first element to a
   * symbol and read the third element on the strength of an {@code isList} test alone, so
   * {@code SphericalPlot3D[1, {t, Pi}, {p, 2 Pi}]} threw out of the evaluator.
   */
  private static double[] range(IExpr expr, ISymbol caller, EvalEngine engine) {
    if (!expr.isList() || ((IAST) expr).argSize() < 2 || !((IAST) expr).arg1().isSymbol()) {
      Errors.printMessage(caller, "pllim", F.list(expr), engine);
      return null;
    }
    IAST list = (IAST) expr;
    double min;
    double max;
    if (list.argSize() == 2) {
      min = 0.0;
      max = list.arg2().evalfNaN();
    } else {
      min = list.arg2().evalfNaN();
      max = list.arg3().evalfNaN();
    }
    if (!Double.isFinite(min) || !Double.isFinite(max) || max == min) {
      Errors.printMessage(caller, "pllim", F.list(expr), engine);
      return null;
    }
    return new double[] {min, max};
  }

  /**
   * Sample a surface.
   *
   * @return draws the surface, once all surfaces are sampled; it gives {@code F.NIL} if there is
   *         nothing to draw
   */
  private static Supplier<IExpr> buildSurface(IExpr radius, int index, ISymbol thetaVar,
      double[] theta, ISymbol phiVar, double[] phi, int[] plotPoints, IExpr[] options,
      PlotColorFunction.Builder colorBuilder, EvalEngine engine, VisibleRange visible) {
    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);
    Plot3DTools.SurfaceSampler sampler = new Plot3DTools.SurfaceSampler() {
      @Override
      public double[] point(double t, double p) {
        double value = radiusAt(radius, thetaVar, t, phiVar, p, engine);
        if (!Double.isFinite(value)) {
          return null;
        }
        return new double[] {value * Math.sin(t) * Math.cos(p), value * Math.sin(t) * Math.sin(p),
            value * Math.cos(t)};
      }

      @Override
      public boolean inside(double[] point, double t, double p) {
        return region.accepts(point[0], point[1], point[2], t, p, distanceFromOrigin(point));
      }
    };
    final int[] samples = Plot3DTools.refinedSamples(plotPoints, sampler, theta, phi,
        options[Plot3DTools.X_MAX_RECURSION], engine);
    int nTheta = samples[0];
    int nPhi = samples[1];
    double thetaStep = (theta[1] - theta[0]) / (nTheta - 1);
    double phiStep = (phi[1] - phi[0]) / (nPhi - 1);

    // the same points, region or no region, so that a cell the boundary crosses is still a cell
    double[][][] unmasked = region == null ? null : new double[nTheta][nPhi][];
    boolean[][] insideGrid = region == null ? null : new boolean[nTheta][nPhi];
    double[][][] grid = new double[nTheta][nPhi][];
    double[][] radii = new double[nTheta][nPhi];
    boolean any = false;

    for (int i = 0; i < nTheta; i++) {
      double t = theta[0] + i * thetaStep;
      double sinT = Math.sin(t);
      double cosT = Math.cos(t);
      for (int j = 0; j < nPhi; j++) {
        double p = phi[0] + j * phiStep;
        double r = Double.NaN;
        try {
          IExpr value = engine.evalQuiet(
              F.subst(radius, F.List(F.Rule(thetaVar, F.num(t)), F.Rule(phiVar, F.num(p)))));
          r = value.evalfNaN();
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
        if (!Double.isFinite(r)) {
          continue;
        }
        double px = r * sinT * Math.cos(p);
        double py = r * sinT * Math.sin(p);
        double pz = r * cosT;
        if (region != null) {
          unmasked[i][j] = new double[] {px, py, pz};
          insideGrid[i][j] = region.accepts(px, py, pz, t, p, r);
          if (!insideGrid[i][j]) {
            // the cells that touch it are cut along the edge of the region instead of drawn
            continue;
          }
        }
        radii[i][j] = r;
        grid[i][j] = new double[] {px, py, pz};
        any = true;
      }
    }
    if (!any) {
      return () -> F.NIL;
    }

    final Supplier<VisibleRange.Samples> taken =
        visible.take(grid, unmasked, insideGrid, sampler, theta[0], thetaStep, phi[0], phiStep);
    return () -> drawSurface(taken.get(), radii, index, theta, phi, options, colorBuilder, engine);
  }

  /**
   * Draw the part of a surface which is in the visible range.
   *
   * @param radii the radius of each sample
   */
  private static IExpr drawSurface(VisibleRange.Samples part, double[][] radii, int index,
      double[] theta, double[] phi, IExpr[] options, PlotColorFunction.Builder colorBuilder,
      EvalEngine engine) {
    final double[][][] grid = part.grid();
    final int nTheta = grid.length;
    final int nPhi = grid[0].length;
    final double thetaStep = (theta[1] - theta[0]) / (nTheta - 1);
    final double phiStep = (phi[1] - phi[0]) / (nPhi - 1);
    double rMin = Double.MAX_VALUE;
    double rMax = -Double.MAX_VALUE;
    for (int i = 0; i < nTheta; i++) {
      for (int j = 0; j < nPhi; j++) {
        if (grid[i][j] != null) {
          rMin = Math.min(rMin, radii[i][j]);
          rMax = Math.max(rMax, radii[i][j]);
        }
      }
    }
    SurfaceJumps jumps =
        Plot3DTools.jumps(part, theta[0], thetaStep, phi[0], phiStep, options);

    final double[] box = part.box();
    PlotColorFunction colorMap = colorBuilder
        .ranges(box[0], box[1], box[2], box[3], box[4], box[5], theta[0], theta[1], phi[0], phi[1],
            rMin, rMax)
        .build();
    IExpr[][] colors = null;
    if (colorMap != null) {
      colors = new IExpr[nTheta][nPhi];
      for (int i = 0; i < nTheta; i++) {
        for (int j = 0; j < nPhi; j++) {
          if (grid[i][j] == null) {
            continue;
          }
          double[] point = grid[i][j];
          // the whole tuple: where the point is, the two angles that put it there, and the radius
          colors[i][j] = colorMap.color(point[0], point[1], point[2], theta[0] + i * thetaStep,
              phi[0] + j * phiStep, jumps == null ? radii[i][j] : Math.copySign(distanceFromOrigin(point), radii[i][j]));
        }
      }
    }

    boolean shaded = MeshPatches.paints(options);
    if (shaded) {
      // the shades take the place of the colour function
      colors = null;
    }
    final Plot3DTools.SurfaceColors coloring = colors == null ? null : (point, i, j) -> {
      final double t = theta[0] + i * thetaStep;
      final double p = phi[0] + j * phiStep;
      // the radius with its sign
      final double r = Math.sin(t) * (point[0] * Math.cos(p) + point[1] * Math.sin(p))
          + point[2] * Math.cos(t);
      return colorMap.color(point[0], point[1], point[2], t, p, r);
    };
    GraphicsComplexBuilder builder =
        Plot3DTools.surfaceBuilder(index, colors != null, !shaded, options);
    // a full azimuth closes the surface, so the seam at phi = 2 Pi is welded to the one at 0,
    // unless the radius is a different one there
    boolean wrapPhi = Math.abs(Math.abs(phi[1] - phi[0]) - 2 * Math.PI) < 1e-9
        && Plot3DTools.closes(grid, false, false);
    // the boundary is placed by halving the angles rather than the coordinates, so that every
    // trial point stays on the surface
    Plot3DTools.RegionEdge edge = !part.isMasked() ? null
        : Plot3DTools.parameterEdge(part.sampler(), theta[0], thetaStep, phi[0], phiStep);
    MeshPatches patches = shaded
        ? MeshPatches.ofParameters(builder, part.isMasked() ? part.unmasked() : grid,
            new double[] {theta[0], phi[0]}, new double[] {thetaStep, phiStep},
            SphericalPlot3D::distanceFromOrigin, options, engine)
        : null;
    final Plot3DTools.CutCells cutCells = Plot3DTools.addParameterSurface(builder, grid, false,
        wrapPhi, colors, coloring, part.unmasked(), part.inside(), edge, jumps, patches,
        options[Plot3DTools.X_MESH], options);
    if (options[Plot3DTools.X_BOUNDARY_STYLE].isAutomatic()) {
      Plot3DTools.addRangeOutline(builder, grid, jumps);
    }
    return Plot3DTools.withCurves(builder, grid, jumps, cutCells, options);
  }

  private static double distanceFromOrigin(double[] p) {
    return Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
  }

  /** The radius in one direction, or {@code NaN} where the function has no value there. */
  private static double radiusAt(IExpr radius, ISymbol thetaVar, double t, ISymbol phiVar, double p,
      EvalEngine engine) {
    try {
      return engine
          .evalQuiet(F.subst(radius, F.List(F.Rule(thetaVar, F.num(t)), F.Rule(phiVar, F.num(p)))))
          .evalfNaN();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // options are stripped before this is checked, but a plot that declares options must still
    // allow the arguments they occupy, or every option is an argument count error
    return ARGS_3_INFINITY;
  // CPD-OFF sibling surface-plot evaluator overrides
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  protected int dependentRangeOffset() {
    return 3;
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
}
// CPD-ON
