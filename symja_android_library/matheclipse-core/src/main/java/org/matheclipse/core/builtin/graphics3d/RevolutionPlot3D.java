package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.builtin.graphics.PlotEndpoints;
import java.util.List;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.graphics.Vec3;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * {@code RevolutionPlot3D[f, {t, tmin, tmax}]} - the surface swept out by rotating a curve about an
 * axis.
 *
 * <p>
 * The curve may be given as a height {@code fz}, as a pair {@code {fx, fz}} in the plane that is
 * being rotated, or as a full space curve {@code {fx, fy, fz}}.
 */
public class RevolutionPlot3D extends AbstractFunctionOptionEvaluator {

  public RevolutionPlot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (PlotEndpoints.degenerate(S.ParametricPlot3D, ast, 2, 3, false, engine)) {
      // a sweep over nothing: RevolutionPlot3D is a ParametricPlot3D inside, and gives up
      return S.$Failed;
    }
    // a display wrapper comes off before the argument's shape is read, so a labelled dataset is
    // still recognised as a dataset; Plot3DTools.graphics3D puts the label back on the finished
    // primitives, reading it from the original call
    ast = PlotWrapper.stripFirstArgument(ast);
    if (argSize < 2 || !ast.arg2().isList()) {
      return F.NIL;
    }
    double[] t = iterator(ast.arg2());
    if (t == null) {
      // Range specification `1` is not of the form {x, xmin, xmax}.
      return Errors.printMessage(S.RevolutionPlot3D, "pllim", F.list(ast.arg2()), engine);
    }
    IExpr tVar = ((IAST) ast.arg2()).arg1();

    double[] theta = {0.0, 2.0 * Math.PI};
    IExpr thetaVar = F.NIL;
    if (argSize > 2 && ast.arg3().isList()) {
      double[] parsed = iterator(ast.arg3());
      if (parsed == null) {
        return Errors.printMessage(S.RevolutionPlot3D, "pllim", F.list(ast.arg3()), engine);
      }
      theta = parsed;
      thetaVar = ast.arg3().first();
    }

    double[] axis = revolutionAxis(options[Plot3DTools.X_REVOLUTION_AXIS]);

    IExpr funcExpr = ast.arg1();
    // a list of lists is a list of surfaces, anything else is a single one
    List<IExpr> functions =
        funcExpr.isList() && ((IAST) funcExpr).argSize() > 0 && ((IAST) funcExpr).arg1().isList()
            ? ((IAST) funcExpr).asArgsList()
            : List.of(funcExpr);

    int[] samples = Plot3DTools.plotPoints(options[Plot3DTools.X_PLOT_POINTS], 40);
    PlotColorFunction.Builder colorBuilder = Plot3DTools
        .plotColors(PlotColorFunction.Family.REVOLUTION_3D, options, S.RevolutionPlot3D, engine);

    IASTAppendable graphicsList = F.ListAlloc(functions.size());
    options[Plot3DTools.X_PLOT_STYLE] = Plot3DTools.plotStyle(options, functions.size());
    for (int k = 0; k < functions.size(); k++) {
      IExpr surface = buildSurface(functions.get(k), k, tVar, t, thetaVar, theta, axis, samples,
          options, colorBuilder, engine);
      if (surface.isPresent()) {
        graphicsList.append(surface);
      }
    }
    if (graphicsList.argSize() == 0) {
      return F.NIL;
    }
    return Plot3DTools.surfaceGraphics3D(graphicsList, originalAST, argSize, options);
  }

  /**
   * The range of <code>{t, tmin, tmax}</code> from its lower to its upper end, or <code>null</code>
   * if it is no such range.
   */
  private static double[] iterator(IExpr range) {
    if (!range.isList3() || !range.first().isSymbol()) {
      return null;
    }
    double min = range.second().evalfNaN();
    double max = ((IAST) range).arg3().evalfNaN();
    return Double.isFinite(min) && Double.isFinite(max) ? ParametricPlot3D.increasing(min, max)
        : null;
  }

  /**
   * {@code RevolutionAxis}, normalised: {@code "X"}, {@code "Y"}, {@code "Z"}, a direction
   * {@code {x, z}} in the plane of the profile or a direction {@code {x, y, z}} in space; the
   * default is the z axis.
   */
  private static double[] revolutionAxis(IExpr option) {
    double[] axis = {0, 0, 1};
    if (option != null && option.isString()) {
      switch (option.toString()) {
        case "X":
          return new double[] {1, 0, 0};
        case "Y":
          return new double[] {0, 1, 0};
        default:
          return axis;
      }
    }
    if (option != null && option.isList() && option.argSize() == 2) {
      option = F.List(option.first(), F.C0, option.second());
    }
    if (option != null && option.isList() && ((IAST) option).argSize() >= 3) {
      IAST list = (IAST) option;
      double x = list.arg1().evalfNaN();
      double y = list.arg2().evalfNaN();
      double z = list.arg3().evalfNaN();
      if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length > 0) {
          axis = new double[] {x / length, y / length, z / length};
        }
      }
    }
    return axis;
  }

  private static IExpr buildSurface(IExpr func, int index, IExpr tVar, double[] t,
      IExpr thetaVar, double[] theta, double[] axis, int[] samples, IExpr[] options,
      PlotColorFunction.Builder colorBuilder, EvalEngine engine) {
    int nT = samples[0];
    int nTheta = samples[1];
    double tStep = (t[1] - t[0]) / (nT - 1);
    double thetaStep = (theta[1] - theta[0]) / (nTheta - 1);

    // the profile may change with the angle it is turned by
    final boolean turning = thetaVar.isPresent() && !func.isFree(thetaVar, true);

    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);
    // the same points, region or no region, so that a cell the boundary crosses is still a cell
    double[][][] unmasked = region == null ? null : new double[nT][nTheta][];
    boolean[][] insideGrid = region == null ? null : new boolean[nT][nTheta];
    double[][][] grid = new double[nT][nTheta][];
    boolean any = false;
    double zMin = Double.MAX_VALUE;
    double zMax = -Double.MAX_VALUE;

    for (int i = 0; i < nT; i++) {
      double tValue = t[0] + i * tStep;
      double[] curve = turning ? null
          : evaluateCurve(func, tVar, tValue, thetaVar, theta[0], engine,
              options[Plot3DTools.X_EVALUATION_MONITOR]);
      if (curve == null && !turning) {
        continue;
      }
      for (int j = 0; j < nTheta; j++) {
        double angle = theta[0] + j * thetaStep;
        if (turning) {
          engine.checkTimeLimit();
          curve = evaluateCurve(func, tVar, tValue, thetaVar, angle, engine,
              options[Plot3DTools.X_EVALUATION_MONITOR]);
          if (curve == null) {
            continue;
          }
        }
        double radius = radiusOf(curve, axis);
        double[] point = revolve(curve, axis, angle);
        if (region != null) {
          unmasked[i][j] = point;
          insideGrid[i][j] =
              region.accepts(point[0], point[1], point[2], tValue, angle, radius);
          if (!insideGrid[i][j]) {
            // the cells that touch it are cut along the edge of the region instead of drawn
            continue;
          }
        }
        grid[i][j] = point;
        zMin = Math.min(zMin, point[2]);
        zMax = Math.max(zMax, point[2]);
        any = true;
      }
    }
    if (!any) {
      return F.NIL;
    }

    double[] box = Plot3DTools.extentOf(grid);
    // the radius of revolution is how far the point is from the axis of it
    double rMin = Double.MAX_VALUE;
    double rMax = -Double.MAX_VALUE;
    for (double[][] row : grid) {
      for (double[] p : row) {
        if (p != null) {
          double r = distanceFromAxis(p, axis);
          rMin = Math.min(rMin, r);
          rMax = Math.max(rMax, r);
        }
      }
    }
    PlotColorFunction colorMap = colorBuilder
        .ranges(box[0], box[1], box[2], box[3], box[4], box[5], t[0], t[1], theta[0], theta[1],
            rMin, rMax)
        .build();
    IExpr[][] colors = null;
    if (colorMap != null) {
      colors = new IExpr[nT][nTheta];
      for (int i = 0; i < nT; i++) {
        for (int j = 0; j < nTheta; j++) {
          double[] p = grid[i][j];
          if (p == null) {
            continue;
          }
          // every coordinate is handed over in the same units, which they were not before
          colors[i][j] = colorMap.color(p[0], p[1], p[2], t[0] + i * tStep,
              theta[0] + j * thetaStep, distanceFromAxis(p, axis));
        }
      }
    }

    boolean shaded = MeshPatches.paints(options);
    if (shaded) {
      // the shades take the place of the colour function
      colors = null;
    }
    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, colors != null);
    Plot3DTools.applyStyle(builder,
        Plot3DTools.surfaceStyle(index, options[Plot3DTools.X_PLOT_STYLE], shaded),
        options[Plot3DTools.X_MESH]);
    boolean wrapTheta = !turning && Math.abs((theta[1] - theta[0]) - 2 * Math.PI) < 1e-9;
    // the boundary is placed by halving the curve parameter and the angle rather than the
    // coordinates, so that every trial point stays on the surface of revolution
    Plot3DTools.RegionEdge edge = region == null ? null
        : Plot3DTools.parameterEdge(new Plot3DTools.SurfaceSampler() {
          @Override
          public double[] point(double tValue, double angle) {
            double[] curve = evaluateCurve(func, tVar, tValue, thetaVar, angle, engine, F.NIL);
            if (curve == null) {
              return null;
            }
            return revolve(curve, axis, angle);
          }

          @Override
          public boolean inside(double[] at, double tValue, double angle) {
            double[] curve = evaluateCurve(func, tVar, tValue, thetaVar, angle, engine, F.NIL);
            return curve != null
                && region.accepts(at[0], at[1], at[2], tValue, angle, radiusOf(curve, axis));
          }
        }, t[0], tStep, theta[0], thetaStep);
    final Plot3DTools.CutCells cutCells;
    if (shaded) {
      MeshPatches patches = MeshPatches.ofParameters(builder, region == null ? grid : unmasked,
          new double[] {t[0], theta[0]}, new double[] {tStep, thetaStep},
          p -> distanceFromAxis(p, axis), options, engine);
      cutCells = Plot3DTools.addSurface(builder, grid, false, wrapTheta, colors, true, S.None, null,
          unmasked, insideGrid, edge, patches);
      patches.draw(options[Plot3DTools.X_MESH_STYLE]);
    } else {
      cutCells = Plot3DTools.addSurface(builder, grid, false, wrapTheta, colors, true,
          options[Plot3DTools.X_MESH], options[Plot3DTools.X_MESH_STYLE], unmasked, insideGrid,
          edge);
    }
    // the rim of the surface, and the rim of every hole a RegionFunction cut in it
    return Plot3DTools.withBoundary(builder, grid, options[Plot3DTools.X_BOUNDARY_STYLE], false,
        cutCells);
  }

  /** {@code true} if the axis of revolution is the z axis. */
  private static boolean isZAxis(double[] axis) {
    return axis[0] == 0.0 && axis[1] == 0.0 && axis[2] > 0.0;
  }

  /** The distance of the point {@code p} from the line through the origin along {@code axis}. */
  private static double distanceFromAxis(double[] p, double[] axis) {
    double h = p[0] * axis[0] + p[1] * axis[1] + p[2] * axis[2];
    double x = p[0] - h * axis[0];
    double y = p[1] - h * axis[1];
    double z = p[2] - h * axis[2];
    return Math.sqrt(x * x + y * y + z * z);
  }

  /**
   * The radius of revolution of the curve point {@code {x, y, z}}. About the z axis a point of the
   * profile plane keeps the sign of its x coordinate, as the radius of the swept circle.
   */
  private static double radiusOf(double[] curve, double[] axis) {
    if (isZAxis(axis)) {
      return curve[1] == 0.0 ? curve[0] : Math.hypot(curve[0], curve[1]);
    }
    return distanceFromAxis(curve, axis);
  }

  /**
   * The curve point {@code {x, y, z}} turned by {@code angle} about {@code axis}; the curve point
   * itself is the start of its circle, so about the z axis {@code angle} is the azimuth.
   */
  private static double[] revolve(double[] curve, double[] axis, double angle) {
    double cos = Math.cos(angle);
    double sin = Math.sin(angle);
    double[] point = new double[3];
    double h = curve[0] * axis[0] + curve[1] * axis[1] + curve[2] * axis[2];
    double[] radial = new double[3];
    for (int c = 0; c < 3; c++) {
      radial[c] = curve[c] - h * axis[c];
    }
    double[] turned = Vec3.cross(axis, radial);
    for (int c = 0; c < 3; c++) {
      point[c] = h * axis[c] + cos * radial[c] + sin * turned[c];
    }
    return point;
  }

  /**
   * The curve point as {@code {x, y, z}} in space, before it is turned about the axis.
   *
   * <p>
   * A bare {@code fz}, or {@code {fz}}, is the point {@code {t, 0, fz}}; a pair {@code {fx, fz}} is
   * the point
   * {@code {fx, 0, fz}}; a triple is a space curve.
   */
  private static double[] evaluateCurve(IExpr func, IExpr tVar, double t, IExpr thetaVar,
      double theta, EvalEngine engine, IExpr monitor) {
    Plot3DTools.monitor(monitor, engine);
    try {
      IASTAppendable rules = F.ListAlloc(2);
      rules.append(F.Rule(tVar, F.num(t)));
      if (thetaVar.isPresent()) {
        rules.append(F.Rule(thetaVar, F.num(theta)));
      }
      IExpr value = engine.evalQuiet(F.subst(func, rules));
      if (value.isList() && value.argSize() == 1) {
        // a profile {fz} of a list of profiles is the bare height fz
        value = value.first();
      }
      if (value.isList()) {
        IAST list = (IAST) value;
        if (list.argSize() == 2) {
          double r = list.arg1().evalfNaN();
          double z = list.arg2().evalfNaN();
          return Double.isFinite(r) && Double.isFinite(z) ? new double[] {r, 0.0, z} : null;
        }
        if (list.argSize() >= 3) {
          return Plot3DTools.finitePoint3D(list);
        }
        return null;
      }
      double z = value.evalfNaN();
      return Double.isFinite(z) ? new double[] {t, 0.0, z} : null;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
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
    GraphicsOptions.OptionSet options = Plot3DTools.frameExtras(Plot3DTools
        .surfaceExtras(Plot3DTools.base3D()).add(F.List(F.C0, F.C0, F.C1), S.RevolutionAxis));
    setOptions(newSymbol, options.keys(), options.values());
  }
}
