package org.matheclipse.core.builtin.graphics3d;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.graphics.PlotEndpoints;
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

    int points = Math.max(2, Math.min(
        Plot3DTools.plotPoints(options[Plot3DTools.X_PLOT_POINTS], DEFAULT_PLOT_POINTS)[0],
        MAX_PLOT_POINTS));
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
    IExpr style = Plot3DTools.surfaceStyle(index, options[Plot3DTools.X_PLOT_STYLE], true,
        Plot3DTools.ownLights(options));
    if (ownLights) {
      style = ((IAST) style).appendAtClone(1, F.Rule(S.Lighting, lighting));
    }

    GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, false);
    addBoundary(builder, field, samples, min, max, region);
    // a ColorFunction of x, y and z colours the surface at its vertices, in place of the colour
    // of the style
    PlotColorFunction colors = Plot3DTools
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

  /** How far outside, relative to the largest value of the field, a point is on the boundary. */
  private static final double BOUNDARY_MARGIN = 1.0e-9;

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
    final RegionField field =
        RegionField.of(engine.evaluate(condition), RegionField.variables(vars), engine);
    if (field == null) {
      return F.NIL;
    }
    final double[][][] samples =
        MarchingCubes.sample(field::value, min, max, S.None, DEFAULT_PLOT_POINTS, engine, null);
    // The box touches the region, so samples lie on the boundary of the region itself. They belong
    // to the region; taken as outside they would give the faces of the box a ragged edge.
    double largest = 0.0;
    for (double[][] plane : samples) {
      for (double[] row : plane) {
        for (double value : row) {
          if (Double.isFinite(value)) {
            largest = Math.max(largest, Math.abs(value));
          }
        }
      }
    }
    final double margin = BOUNDARY_MARGIN * largest;
    for (double[][] plane : samples) {
      for (double[] row : plane) {
        for (int k = 0; k < row.length; k++) {
          row[k] -= margin;
        }
      }
    }
    final RegionField closed = new RegionField() {
      @Override
      double value(double[] at) {
        return field.value(at) - margin;
      }
    };
    final GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, false);
    addBoundary(builder, closed, samples, min, max, null);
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
    return new int[] {4, Integer.MAX_VALUE};
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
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
    setOptions(newSymbol, options.keys(), options.values());
  }
}
