package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.graphics.PlotEndpoints;
import org.matheclipse.core.builtin.graphics.RegionDomain;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>RegionPlot3D(region)</code> - a region of space, and
 * <code>RegionPlot3D(pred, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})</code> - the solid
 * where the condition <code>pred</code> holds, drawn as its surface.
 *
 * <p>
 * The condition becomes a {@link RegionField} that is negative inside and positive outside, and the
 * surface is its zero level, extracted with {@link MarchingCubes}. Around the samples lies one layer
 * of "outside" on the very faces of the box, so where the solid meets the box its surface is closed
 * by a flat cap.
 */
public class RegionPlot3D extends AbstractFunctionOptionEvaluator {

  /** Samples per axis by default; the cost is cubic. */
  private static final int DEFAULT_PLOT_POINTS = 30;

  /** An upper bound, because a cubic grid gets out of hand quickly. */
  private static final int MAX_PLOT_POINTS = 80;

  public RegionPlot3D() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (argSize == 1) {
      return plotRegions(ast, options, engine, originalAST);
    }
    if (PlotEndpoints.degenerate(S.RegionPlot3D, ast, 2, 4, true, engine)) {
      return F.NIL;
    }
    ast = PlotWrapper.stripFirstArgument(ast);
    if (argSize < 4 || !Plot3DTools.validRanges3D(ast, S.RegionPlot3D, engine)) {
      return F.NIL;
    }
    ISymbol[] vars = new ISymbol[3];
    double[] min = new double[3];
    double[] max = new double[3];
    if (!Plot3DTools.readBox(ast, S.RegionPlot3D, vars, min, max, engine)) {
      return F.NIL;
    }

    int points = plotPoints(options);
    // several conditions are several solids, each in a colour of its own
    IAST conditions = ast.arg1().isList() ? (IAST) ast.arg1() : F.list(ast.arg1());
    options[Plot3DTools.X_PLOT_STYLE] = Plot3DTools.plotStyle(options, conditions.argSize());
    if (options[Plot3DTools.X_PLOT_STYLE].isNone()) {
      options[Plot3DTools.X_PLOT_STYLE] = S.Automatic;
    }
    IASTAppendable solids = F.ListAlloc(conditions.argSize());
    for (int i = 1; i <= conditions.argSize(); i++) {
      IExpr condition = conditions.get(i);
      RegionField field = RegionField.of(condition, RegionField.variables(vars), engine);
      double[][][] samples = null;
      if (field != null) {
        field = field.inBox(min, max);
        samples = MarchingCubes.sample(field::value, min, max,
            options[Plot3DTools.X_EVALUATION_MONITOR], points, engine,
            RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine));
      }
      if (field == null || !field.isDecided()) {
        // f(x, y, z) with an undefined f is no condition
        return Errors.printMessage(S.RegionPlot3D, "boolf", F.list(condition), engine);
      }
      IExpr solid = solid(field, samples, i - 1, min, max, options, engine);
      if (solid.isPresent()) {
        solids.append(solid);
      }
    }

    IExpr[] defaults = Plot3DTools.cubeDefaults(min, max,
        Plot3DTools.plotLighting(solids, options));
    // an empty region gives two empty lists of primitives
    IExpr result = Plot3DTools.graphics3D(
        solids.argSize() > 0 ? solids : F.list(F.CEmptyList, F.CEmptyList), originalAST, argSize,
        defaults);
    return optionsInAList(result);
  }

  /** How far the box of a sampled region reaches beyond its bounds, as a part of their length. */
  private static final double REGION_MARGIN = 0.02;

  /**
   * <code>RegionPlot3D(region)</code> and <code>RegionPlot3D({region1, region2, ...})</code>: smooth
   * surfaces without mesh lines in a box without axes.
   */
  @AllowNIL
  private static IExpr plotRegions(IAST ast, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    final IExpr argument = PlotWrapper.stripFirstArgument(ast).arg1();
    final IAST regions = argument.isList() ? (IAST) argument : F.list(argument);
    final IExpr plotStyle = Plot3DTools.plotStyle(options, regions.argSize());
    final IASTAppendable content = F.ListAlloc(regions.argSize());
    for (int i = 1; i <= regions.argSize(); i++) {
      IExpr region = regions.get(i);
      if (region.isAST(S.Region) && region.argSize() >= 1) {
        region = region.first();
      }
      if (!engine.evaluate(F.unaryAST1(S.RegionEmbeddingDimension, region)).equals(F.C3)) {
        // `1` is not a correctly specified region.
        return Errors.printMessage(S.RegionPlot3D, "reg", F.list(region), engine);
      }
      final IExpr style = Plot3DTools.surfaceStyle(i - 1,
          plotStyle.isNone() ? S.Automatic : plotStyle, true, Plot3DTools.ownLights(options));
      final IExpr drawn = isPrimitive(region) ? F.List(style, F.EdgeForm(S.None), region)
          : sampledRegion(region, style, options, engine);
      if (drawn.isNIL()) {
        return F.NIL;
      }
      content.append(drawn);
    }
    final IExpr lighting = Plot3DTools.plotLighting(content, Plot3DTools.ownLights(options));
    return optionsInAList(Plot3DTools.graphics3D(content, originalAST, 1, new IExpr[] {
        F.Rule(S.Axes, S.False), F.Rule(S.BoxRatios, S.Automatic), F.Rule(S.Lighting, lighting)}));
  }

  /** Whether the region is a primitive of <code>Graphics3D</code>, which is drawn as it is. */
  private static boolean isPrimitive(IExpr region) {
    return region.isAST(S.Sphere) || region.isAST(S.Ball) || region.isAST(S.Cylinder)
        || region.isAST(S.Cone) || region.isAST(S.Cuboid) || region.isAST(S.Cube)
        || region.isAST(S.Tetrahedron) || region.isAST(S.Octahedron)
        || region.isAST(S.Dodecahedron) || region.isAST(S.Icosahedron) || region.isAST(S.Polygon)
        || region.isAST(S.Triangle) || region.isAST(S.Line) || region.isAST(S.Point);
  }

  /**
   * The surface of a region which is known by its condition: the boundary of a solid, or the points
   * where an equation holds.
   *
   * @return {@link F#NIL} if the region has no bounds or no such condition
   */
  @AllowNIL
  private static IExpr sampledRegion(IExpr region, IExpr style, IExpr[] options,
      EvalEngine engine) {
    final ISymbol[] vars = {F.Dummy("x"), F.Dummy("y"), F.Dummy("z")};
    final IAST names = F.List(vars[0], vars[1], vars[2]);
    final RegionDomain domain = RegionDomain.of(F.Element(names, region), 3, engine);
    if (domain == null) {
      return F.NIL;
    }
    final double[] min = new double[3];
    final double[] max = new double[3];
    final IAST ranges = domain.withRanges(F.binaryAST2(S.RegionPlot3D, region, names));
    for (int c = 0; c < 3; c++) {
      final IAST range = (IAST) ranges.get(c + 2);
      final double low = range.arg2().evalf();
      final double high = range.arg3().evalf();
      final double margin = REGION_MARGIN * (high > low ? high - low : 1.0);
      min[c] = low - margin;
      max[c] = high + margin;
    }
    final int points = plotPoints(options);
    final IExpr condition = domain.membership();
    if (!condition.isEqual()) {
      return boundary(condition, vars, min, max, style, points, engine);
    }
    final double[][][] samples = MarchingCubes.sample(
        F.Subtract(condition.first(), condition.second()), vars, min, max,
        options[Plot3DTools.X_EVALUATION_MONITOR], points, engine, null);
    if (samples == null) {
      return F.NIL;
    }
    final GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, false);
    MarchingCubes.marchingCubes(builder, samples, 0.0, min, max, points);
    builder.setStyle(style, F.EdgeForm(S.None));
    return builder.build();
  }

  /** The number of samples per axis. */
  private static int plotPoints(IExpr[] options) {
    return Math.max(2, Math.min(
        Plot3DTools.plotPoints(options[Plot3DTools.X_PLOT_POINTS], DEFAULT_PLOT_POINTS)[0],
        MAX_PLOT_POINTS));
  }

  /**
   * The closed surface of condition number <code>index</code>.
   *
   * @return {@link F#NIL} for an empty region
   */
  @AllowNIL
  private static IExpr solid(RegionField field, double[][][] samples, int index, double[] min,
      double[] max, IExpr[] options, EvalEngine engine) {
    RegionFunctionFilter region =
        RegionFunctionFilter.of(options[Plot3DTools.X_REGION_FUNCTION], engine);

    // the lights of the plot go into the style of the surface as well
    IExpr lighting = options[Plot3DTools.X_LIGHTING];
    boolean ownLights = lighting != null && lighting.isList();
    // the shades of MeshShading take the place of the colour function
    final boolean shaded = MeshPatches.paints(options);
    IExpr style = Plot3DTools.surfaceStyle(index, options[Plot3DTools.X_PLOT_STYLE], !shaded,
        Plot3DTools.ownLights(options) && !shaded);
    if (ownLights) {
      style = ((IAST) style).appendAtClone(1, F.Rule(S.Lighting, lighting));
    }

    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, false);
    addBoundary(builder, field, samples, min, max, region);
    // the edges where the box cuts the solid
    ContourPlot3D.addRim(builder, options[Plot3DTools.X_BOUNDARY_STYLE]);
    addMesh(builder, samples.length, min, max, shaded, options, engine);
    // a ColorFunction of x, y and z colours the surface at its vertices, in place of the colour
    // of the style
    PlotColorFunction colors = shaded ? null : Plot3DTools
        .plotColors(PlotColorFunction.Family.SURFACE_3D, options, S.RegionPlot3D, engine)
        .sink(PlotColorFunction.Sink.DIRECTIVE)
        .ranges(min[0], max[0], min[1], max[1], min[2], max[2]).build();
    if (colors != null) {
      IExpr uniform = Plot3DTools.colorVertices(builder, colors, p -> p, engine);
      if (uniform.isPresent()) {
        style = ownLights ? F.Directive(F.Rule(S.Lighting, lighting), uniform) : uniform;
      } else {
        style = ownLights ? F.Directive(F.Rule(S.Lighting, lighting)) : F.NIL;
      }
    }
    if (style.isPresent()) {
      Plot3DTools.applyStyle(builder, style, options[Plot3DTools.X_MESH]);
    } else {
      // the vertices carry the colours
      builder.setStyle(F.EdgeForm(S.None));
    }
    return builder.build();
  }

  /**
   * The mesh of a solid: the lines in which planes across the axes cut its surface, or the levels of
   * the <code>MeshFunctions</code> given, and the patches between them in the shades of
   * <code>MeshShading</code>.
   *
   * @param points the number of samples per axis
   */
  private static void addMesh(GraphicsComplexBuilder builder, int points, double[] min,
      double[] max, boolean shaded, IExpr[] options, EvalEngine engine) {
    final IExpr mesh = options[Plot3DTools.X_MESH];
    final IExpr functions = options[Plot3DTools.X_MESH_FUNCTIONS];
    if (shaded) {
      MeshPatches.paintSurface(builder, options, engine);
    } else if (functions.isAutomatic() || functions.equals(ContourPlot3D.axisMeshFunctions())) {
      ContourPlot3D.addMesh(builder,
          ContourPlot3D.axis(min, max, new int[] {points, points, points}), mesh,
          options[Plot3DTools.X_MESH_STYLE]);
    } else if (!functions.isNone()) {
      MeshPatches.traceGraph(builder, functions, mesh, options[Plot3DTools.X_MESH_STYLE], engine);
    }
  }

  /**
   * The boundary of a region in space.
   *
   * @param condition the condition for a point of the <code>vars</code> to lie in the region
   * @param min the lower corner of a box around the region, and <code>max</code> the upper one
   * @return {@link F#NIL} if no part of the region is found in the box
   */
  @AllowNIL
  static IExpr boundary(IExpr condition, ISymbol[] vars, double[] min, double[] max, IExpr style,
      EvalEngine engine) {
    return boundary(condition, vars, min, max, style, DEFAULT_PLOT_POINTS, engine);
  }

  /** The same with <code>points</code> samples per axis. */
  @AllowNIL
  private static IExpr boundary(IExpr condition, ISymbol[] vars, double[] min, double[] max,
      IExpr style, int points, EvalEngine engine) {
    final RegionField condition3D =
        RegionField.of(engine.evaluate(condition), RegionField.variables(vars), engine);
    if (condition3D == null) {
      return F.NIL;
    }
    final RegionField field = condition3D.inBox(min, max);
    final double[][][] samples =
        MarchingCubes.sample(field::value, min, max, S.None, points, engine, null);
    final GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, false);
    addBoundary(builder, field, samples, min, max, null);
    builder.setStyle(style, F.EdgeForm(S.None));
    return builder.build();
  }

  /**
   * Add the closed surface around the points where <code>field</code> is negative, which is closed
   * on the faces of the box, too.
   *
   * @param samples the field on a regular grid of the box
   * @param region leaves out a part of the box, or <code>null</code>
   */
  private static void addBoundary(GraphicsComplexBuilder builder, RegionField field,
      double[][][] samples, double[] min, double[] max, RegionFunctionFilter region) {
    final int points = samples.length;
    // the samples inside a layer of "outside" that lies on the faces of the box
    int n = points + 2;
    double outside = 1.0;
    for (double[][] plane : samples) {
      for (double[] row : plane) {
        for (double value : row) {
          if (Double.isFinite(value)) {
            outside = Math.max(outside, Math.abs(value));
          }
        }
      }
    }
    double[][][] grid = new double[n][n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        for (int k = 0; k < n; k++) {
          boolean inner = i > 0 && j > 0 && k > 0 && i < n - 1 && j < n - 1 && k < n - 1;
          double value = inner ? samples[i - 1][j - 1][k - 1] : outside;
          // where the condition cannot be decided, the point is not in the region
          grid[i][j][k] = Double.isFinite(value) ? value : outside;
        }
      }
    }
    double[][] axis = new double[3][n];
    for (int c = 0; c < 3; c++) {
      double step = (max[c] - min[c]) / (points - 1);
      axis[c][0] = min[c];
      for (int i = 0; i < points; i++) {
        axis[c][i + 1] = min[c] + i * step;
      }
      axis[c][n - 1] = max[c];
    }

    MarchingCubes.marchingCubes(builder, grid, 0.0, axis, at -> {
      double value = field.value(at);
      return region == null || region.accepts(at[0], at[1], at[2], value) ? value : Double.NaN;
    }, true);
  }

  /**
   * <code>Graphics3D({primitives}, {options})</code>: the surfaces in a list and the options
   * gathered in a list. The WLJS notebook relies on that shape: its demo adds an option with <code>Insert(plot, "Renderer" -> "PathTracing", {2, -1})</code>,
   * which put the rule into the first option when the options followed one by one.
   */
  private static IExpr optionsInAList(IExpr graphics) {
    if (!graphics.isAST(S.Graphics3D) || graphics.argSize() < 2) {
      return graphics;
    }
    IAST ast = (IAST) graphics;
    IASTAppendable options = F.ListAlloc(ast.argSize());
    for (int i = 2; i <= ast.argSize(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isList()) {
        options.appendArgs((IAST) arg);
      } else {
        options.append(arg);
      }
    }
    IExpr content = ast.arg1();
    if (content.isAST(S.GraphicsComplex)) {
      // the surface stays in a list of primitives
      content = F.list(content);
    }
    return F.binaryAST2(S.Graphics3D, content, options);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    if (RegionDomain.isRangeOf(ast)) {
      // Element({x, y, z}, region) takes the place of the three ranges
      return new int[] {2, Integer.MAX_VALUE};
    }
    // a region takes the place of the condition and the three ranges
    final boolean isRegion = ast.argSize() >= 1
        && (ast.argSize() == 1 || ast.arg2().isRuleAST() || ast.arg2().isListOfRules(true));
    return new int[] {isRegion ? 1 : 4, Integer.MAX_VALUE};
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  protected int regionVariables() {
    return 3;
  }

  @Override
  protected int dependentRangeOffset() {
    return org.matheclipse.core.builtin.graphics.DependentRange.PREDICATE;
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
    GraphicsOptions.OptionSet options =
        Plot3DTools.frameExtras(Plot3DTools.surfaceExtras(Plot3DTools.base3D()));
    options.override(S.MeshFunctions, ContourPlot3D.axisMeshFunctions());
    setOptions(newSymbol, options.keys(), options.values());
  }
}
