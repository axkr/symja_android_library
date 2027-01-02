package org.matheclipse.core.builtin.graphics3d;

import java.util.List;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotRangePaddingSpec;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionClip;
import org.matheclipse.core.graphics.Vec3;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The parts every {@code *Plot3D} builtin needs: reading the options they share, turning a sampled
 * grid into a {@code GraphicsComplex}, and assembling the {@code Graphics3D} that comes out.
 *
 * <p>
 * Before this existed each plot had its own copy of the sampling loop, and they had drifted: three
 * different winding conventions, four different rules for which colour the first surface gets, and
 * two different ways of dealing with a sample that came back {@code NaN}. Going through one place
 * is what makes {@code Plot3D} and {@code SphericalPlot3D} look like they belong to the same
 * system.
 */
public final class Plot3DTools {

  private Plot3DTools() {}

  // ---------------------------------------------------------------------------------------------
  // The option block every 3D plot starts with, in the order the X_* constants index it.
  //
  // Every Graphics3D option has to be declared even though the plot itself does not read most of
  // them. The engine strips options by scanning backwards from the last argument and stopping at
  // the first rule the symbol does not declare, so a single undeclared name silently swallows
  // every option written before it: Plot3D[f, {x,..}, {y,..}, PlotPoints -> 3, Axes -> False] used
  // to sample at the default 40 because Axes stopped the scan before PlotPoints was reached.
  // ---------------------------------------------------------------------------------------------

  public static final int X_AXES = 0;
  public static final int X_AXES_LABEL = 1;
  public static final int X_AXES_EDGE = 2;
  public static final int X_AXES_STYLE = 3;
  public static final int X_BACKGROUND = 4;
  public static final int X_BOXED = 5;
  public static final int X_BOX_RATIOS = 6;
  public static final int X_BOX_STYLE = 7;
  public static final int X_FACE_GRIDS = 8;
  public static final int X_IMAGE_SIZE = 9;
  public static final int X_LIGHTING = 10;
  public static final int X_PLOT_LABEL = 11;
  public static final int X_PLOT_RANGE = 12;
  public static final int X_TICKS = 13;
  public static final int X_TICKS_STYLE = 14;
  public static final int X_LABEL_STYLE = 15;
  public static final int X_VIEW_POINT = 16;
  public static final int X_VIEW_VERTICAL = 17;
  public static final int X_VIEW_ANGLE = 18;
  public static final int X_VIEW_CENTER = 19;
  public static final int X_VIEW_PROJECTION = 20;
  public static final int X_VIEW_RANGE = 21;
  public static final int X_SPHERICAL_REGION = 22;
  public static final int X_SCALING_FUNCTIONS = 23;
  public static final int X_PLOT_THEME = 24;
  public static final int X_PERFORMANCE_GOAL = 25;

  // added by surfaceExtras, in this order
  public static final int X_PLOT_POINTS = 26;
  public static final int X_PLOT_STYLE = 27;
  public static final int X_COLOR_FUNCTION = 28;
  public static final int X_COLOR_FUNCTION_SCALING = 29;
  public static final int X_MESH = 30;
  public static final int X_MESH_STYLE = 31;
  public static final int X_MAX_RECURSION = 32;
  public static final int X_REGION_FUNCTION = 33;
  public static final int X_BOUNDARY_STYLE = 34;
  public static final int X_NORMALS_FUNCTION = 35;
  public static final int X_PLOT_LEGENDS = 36;
  public static final int X_WORKING_PRECISION = 37;
  public static final int X_EXCLUSIONS = 38;
  public static final int X_MESH_FUNCTIONS = 39;
  public static final int X_MESH_SHADING = 40;
  public static final int X_FILLING = 41;
  public static final int X_FILLING_STYLE = 42;
  public static final int X_CLIPPING_STYLE = 43;
  public static final int X_EVALUATION_MONITOR = 44;
  public static final int X_EXCLUSIONS_STYLE = 45;
  public static final int X_PLOT_LABELS = 46;
  public static final int X_TEXTURE_COORDINATE_FUNCTION = 47;
  public static final int X_TEXTURE_COORDINATE_SCALING = 48;

  /** Added by {@code RevolutionPlot3D} alone, after the surface block. */
  public static final int X_REVOLUTION_AXIS = 49;

  /** Added by {@code ContourPlot3D} alone, after the surface block. */
  public static final int X_CONTOURS = 49;
  public static final int X_CONTOUR_STYLE = 50;
  public static final int X_REGION_BOUNDARY_STYLE = 51;

  /** Added by the plots that take explicit data, after the surface block. */
  public static final int X_DATA_RANGE = 49;
  public static final int X_INTERPOLATION_ORDER = 50;
  public static final int X_MAX_PLOT_POINTS = 51;

  /** The {@code Graphics3D} options every 3D plot accepts and passes on. */
  public static GraphicsOptions.OptionSet base3D() {
    return new GraphicsOptions.OptionSet()
        .add(S.Automatic, S.Axes, S.AxesLabel, S.AxesEdge, S.AxesStyle, S.Background)
        .add(S.True, S.Boxed) //
        .add(S.Automatic, S.BoxRatios, S.BoxStyle) //
        .add(S.None, S.FaceGrids) //
        .add(S.Automatic, S.ImageSize, S.Lighting) //
        .add(S.None, S.PlotLabel) //
        .add(S.Automatic, S.PlotRange, S.Ticks, S.TicksStyle, S.LabelStyle, S.ViewPoint,
            S.ViewVertical, S.ViewAngle, S.ViewCenter, S.ViewProjection) //
        .add(S.All, S.ViewRange) //
        .add(S.Automatic, S.SphericalRegion) //
        .add(S.None, S.ScalingFunctions) //
        .add(S.Automatic, S.PlotTheme, S.PerformanceGoal);
  }

  /** The options of a plot that samples a surface. */
  public static GraphicsOptions.OptionSet surfaceExtras(GraphicsOptions.OptionSet set) {
    return set.add(S.Automatic, S.PlotPoints, S.PlotStyle, S.ColorFunction) //
        .add(S.True, S.ColorFunctionScaling) //
        .add(S.Automatic, S.Mesh, S.MeshStyle, S.MaxRecursion, S.RegionFunction, S.BoundaryStyle,
            S.NormalsFunction) //
        .add(S.None, S.PlotLegends) //
        .add(S.MachinePrecision, S.WorkingPrecision) //
        .add(S.Automatic, S.Exclusions, S.MeshFunctions) //
        .add(S.None, S.MeshShading, S.Filling) //
        .add(S.Automatic, S.FillingStyle, S.ClippingStyle) //
        .add(S.None, S.EvaluationMonitor, S.ExclusionsStyle, S.PlotLabels) //
        .add(S.Automatic, S.TextureCoordinateFunction) //
        .add(S.True, S.TextureCoordinateScaling);
  }

  /**
   * The options every graphic documents but no plot here reads.
   *
   * <p>
   * They are declared because of how options are stripped: the engine scans backwards from the last
   * argument and stops at the first rule the symbol does not declare, so one unknown name silently
   * swallows every option written before it. A call that ends in {@code Epilog -> ...} would
   * otherwise lose its {@code PlotPoints}. This block goes on last so that it can grow without
   * moving any of the positions the {@code X_*} constants name.
   */
  public static GraphicsOptions.OptionSet frameExtras(GraphicsOptions.OptionSet set) {
    return set //
        .add(S.Automatic, S.AlignmentPoint, S.AspectRatio, S.AxesOrigin, S.BaselinePosition,
            S.ClipPlanesStyle, S.ContentSelectable, S.ControllerPath, S.FormatType, S.ImagePadding,
            S.LabelingFunction, S.LabelingSize, S.Method, S.PlotRangePadding, S.PlotRegion,
            S.PreserveImageOptions, S.RotationAction) //
        .add(S.None, S.ClipPlanes) //
        .add(F.CEmptyList, S.BaseStyle, S.Epilog, S.Prolog, S.FaceGridsStyle) //
        .add(F.C0, S.ImageMargins) //
        .add(S.False, S.ControllerLinking, S.TouchscreenAutoZoom);
  }

  /**
   * The {@code Graphics3D} block appended after a plot's own positional options.
   *
   * <p>
   * Used by the plots that read their options by a fixed index and so cannot have the shared block
   * put in front of them.
   */
  public static GraphicsOptions.OptionSet discreteExtras(GraphicsOptions.OptionSet set) {
    return frameExtras(set.add(base3D().keys(), base3D().values()) //
        .add(S.Automatic, S.PlotStyle, S.PlotTheme, S.ExtentElementFunction, S.ColorFunctionScaling,
            S.ClippingStyle, S.RegionFunction, S.LabelingFunction, S.LabelingSize) //
        // PlotMarkers is Automatic, not None: the default appearance is a stem with a marker on
        // top, and declaring it None took the marker away from every plot that never asked
        .add(S.Automatic, S.PlotMarkers) //
        .add(S.None, S.ExtentMarkers, S.EvaluationMonitor) //
        .add(S.False, S.Joined) //
        .add(S.MachinePrecision, S.WorkingPrecision) //
        .add(S.Automatic, S.Filling, S.FillingStyle));
  }

  /** The options of a plot that takes explicit data rather than a function. */
  public static GraphicsOptions.OptionSet listExtras(GraphicsOptions.OptionSet set) {
    return surfaceExtras(set).add(S.Automatic, S.DataRange, S.InterpolationOrder, S.MaxPlotPoints,
        S.IntervalMarkers, S.IntervalMarkersStyle);
  }

  /**
   * Where an option sits in a block, so a plot can read it without counting positions by hand.
   *
   * <p>
   * The blocks that are assembled from several pieces, and the ones whose own options come first,
   * are laid out too awkwardly to name with a literal constant. Looking the position up from the
   * same block the symbol was registered with cannot drift out of step with it.
   *
   * @throws IllegalArgumentException when the block does not declare the option, which is a
   *         programming error rather than anything a user can cause
   */
  public static int indexOf(GraphicsOptions.OptionSet set, IBuiltInSymbol option) {
    IBuiltInSymbol[] keys = set.keys();
    for (int i = 0; i < keys.length; i++) {
      if (keys[i] == option) {
        return i;
      }
    }
    throw new IllegalArgumentException("option " + option + " is not declared in this block");
  }

  /** The whole option table of a plot that samples a surface. */
  public static GraphicsOptions.OptionSet surfacePlot() {
    return frameExtras(surfaceExtras(base3D()));
  }

  /** The whole option table of a plot that takes explicit data. */
  public static GraphicsOptions.OptionSet listPlot() {
    return frameExtras(listExtras(base3D()));
  }

  /**
   * The lighting which shows the colours of a <code>ColorFunction</code> as they are given, see
   * {@link #plotLighting}.
   */
  public static final IExpr PLOT_LIGHTING = F.stringx("Neutral");

  /**
   * The <code>Lighting</code> of a plot.
   *
   * <p>
   * A surface in its default colour carries lights in shades of that colour in its style, see
   * {@link #ownLights(IExpr[])}. A surface in a colour given by the call is lit by the coloured
   * lights of <code>Automatic</code>, as an object in a hand written <code>Graphics3D</code> is. A
   * <code>ColorFunction</code> and <code>MeshShading</code> need the white lights of
   * {@link #PLOT_LIGHTING}.
   *
   * @param content the graphics primitives of the plot
   * @param ownLights whether the surfaces in a default colour carry their own lights
   */
  static IExpr plotLighting(IExpr content, boolean ownLights) {
    return ownLights && hasStyledSurface(content) ? S.Automatic : PLOT_LIGHTING;
  }

  /** The <code>Lighting</code> of a plot with the common options of the surface plots. */
  static IExpr plotLighting(IExpr content, IExpr[] options) {
    if (!options[X_LIGHTING].isAutomatic()) {
      return options[X_LIGHTING];
    }
    return plotLighting(content, ownLights(options) && !MeshPatches.paints(options));
  }

  /**
   * Replace the options which a <code>PlotTheme</code> sets and the call does not: the
   * <code>Lighting</code>, and the colour in <code>PlotStyle</code> of every surface whose style
   * names none.
   *
   * @param options <code>PlotStyle</code> has one entry for each surface, see
   *        {@link #plotStyle(IExpr[], int)}
   */
  static void applyTheme(IExpr[] options) {
    options[X_PLOT_STYLE] = themeStyle(options, options[X_PLOT_STYLE]);
    final PlotTheme3D theme = PlotTheme3D.of(options[X_PLOT_THEME]);
    if (theme != null && options[X_LIGHTING].isAutomatic() && hasStyleColors(options)) {
      options[X_LIGHTING] = theme.lighting;
    }
  }

  /**
   * Whether the colours of the surfaces are the ones of their styles. Lights and highlights of a
   * theme would change the colours of a <code>ColorFunction</code> or of <code>MeshShading</code>.
   */
  private static boolean hasStyleColors(IExpr[] options) {
    return !hasColorFunction(options) && !MeshPatches.paints(options);
  }

  /**
   * The styles of the surfaces with the colours of the <code>PlotTheme</code> where
   * <code>styles</code> names none.
   *
   * @param styles the style of all surfaces or a list with one for each
   */
  static IExpr themeStyle(IExpr[] options, IExpr styles) {
    final PlotTheme3D theme = PlotTheme3D.of(options[X_PLOT_THEME]);
    if (theme == null) {
      return styles;
    }
    final boolean highlight = hasStyleColors(options);
    final int size = styles.isNonEmptyList() ? styles.argSize() * SURFACE_COLORS.length
        : SURFACE_COLORS.length;
    return F.mapRange(0, size, i -> {
      final IExpr explicit = explicitStyle(i, styles);
      if (explicit.isPresent() && !GraphicsOptions.isColorlessStyle(explicit)) {
        return explicit;
      }
      if (explicit.isList() || explicit.isAST(S.Directive)) {
        final IASTAppendable style = theme.style(i, highlight).copyAppendable(explicit.argSize());
        style.appendArgs((IAST) explicit);
        return style;
      }
      return explicit.isPresent() ? F.Directive(theme.style(i, highlight), explicit) : theme.style(i, highlight);
    });
  }

  /** Whether there are faces without lights and without vertex colours of their own. */
  private static boolean hasStyledSurface(IExpr content) {
    if (content.isAST(S.GraphicsComplex) && content.argSize() >= 2) {
      final IExpr primitives = content.second();
      return GraphicsOptions.optionValue((IAST) content, S.VertexColors, F.NIL).isNIL()
          && primitives.isFree(x -> x.isRuleAST() && x.first() == S.Lighting, false)
          && !primitives.isFree(x -> x.isAST(S.Polygon), false);
    }
    return content.isAST() && ((IAST) content).exists(Plot3DTools::hasStyledSurface);
  }

  /** The mesh line colour which is drawn on a surface. */
  public static final IAST MESH_STYLE = F.GrayLevel(F.num(0.2));

  /**
   * The surface colours for a 3D plot, read off its own {@code InputForm} output.
   *
   * <p>
   * A surface does not start from the same colour a curve does: {@code Plot3D[f, ..]} comes out
   * gold, not blue, and that gold is the second entry of the standard colour cycle. The rest of the
   * cycle follows it, so several surfaces in one picture stay far apart in hue.
   */
  private static final double[][] SURFACE_COLORS = { //
      {0.880722, 0.611041, 0.142051}, // the colour a single surface gets
      {0.368417, 0.506779, 0.709798}, //
      {0.560181, 0.691569, 0.194885}, //
      {0.922526, 0.385626, 0.209179}, //
      {0.528488, 0.470624, 0.701351}, //
      {0.772079, 0.431554, 0.102387}, //
      {0.363898, 0.618501, 0.782349}, //
      {1.0, 0.75, 0.0}, //
      {0.647624, 0.37816, 0.614037}, //
      {0.571589, 0.586483, 0.0}, //
      {0.915, 0.3325, 0.2125}, //
      {0.400822, 0.522007, 0.85}, //
      {0.972829, 0.621644, 0.073362}, //
      {0.736783, 0.358, 0.503027}, //
      {0.280264, 0.715, 0.429209}};

  /**
   * The ambient light of each of the first six surfaces of a plot. A surface in its default colour
   * carries its own lights in shades of that colour. These numbers, the ones of
   * {@link #SURFACE_LIGHT} and of {@link #SPECULAR_EXPONENT} follow no formula.
   */
  private static final double[][] SURFACE_AMBIENT = { //
      {0.30100577, 0.224146685, 0.090484535}, //
      {0.196998383, 0.252204821, 0.333209402}, //
      {0.1830429875, 0.2142476375, 0.0962851875}, //
      {0.30756835, 0.18676585, 0.147065275}, //
      {0.4113952, 0.3882496, 0.4805404}, //
      {0.3544158, 0.2863108, 0.2204774}};

  /** The directional light of each of the first six surfaces of a plot. */
  private static final double[][] SURFACE_LIGHT = { //
      {0.2642166, 0.1833123, 0.0426153}, //
      {0.15473514, 0.21284718, 0.29811516}, //
      {0.14004525, 0.17289225, 0.04872125}, //
      {0.2306315, 0.0964065, 0.05229475}, //
      {0.264244, 0.235312, 0.3506755}, //
      {0.19301975, 0.1078885, 0.02559675}};

  /**
   * The exponent of the white highlight of a surface with its own lights: 3 is a broad, soft one,
   * from the fourth surface on it is tighter.
   */
  private static final int[] SPECULAR_EXPONENT = {3, 3, 3, 6, 6, 6};

  /** How much darker than its palette entry a chart element is drawn. */
  private static final double CHART_DARKEN = 0.1;

  /** How much lighter than the element colour the translucent face of a bar is. */
  private static final double CHART_FACE_LIGHTEN = 0.3;

  /** The opacity so that bars behind it stay readable. */
  private static final double CHART_FACE_OPACITY = 0.5;

  /** {@code BoxRatios} for a plot over a rectangular domain. */
  public static final IAST FLAT_BOX_RATIOS = F.List(F.C1, F.C1, F.num(0.4));

  /** Read {@code PlotPoints}, which may be a single count or one per direction. */
  public static int[] plotPoints(IExpr option, int defaultCount) {
    return plotPoints(option, defaultCount, MAX_GRID_POINTS);
  }

  /**
   * The <code>PlotPoints</code> per direction, at most <code>maximum</code>.
   *
   * @param maximum {@link #MAX_GRID_POINTS} for a grid, {@link #MAX_CURVE_POINTS} for a curve
   */
  public static int[] plotPoints(IExpr option, int defaultCount, int maximum) {
    int u = defaultCount;
    int v = defaultCount;
    if (option.isList() && ((IAST) option).argSize() >= 2) {
      IAST list = (IAST) option;
      u = list.arg1().toIntDefault(defaultCount);
      v = list.arg2().toIntDefault(defaultCount);
    } else if (option.isList() && ((IAST) option).argSize() == 1) {
      u = ((IAST) option).arg1().toIntDefault(defaultCount);
      v = u;
    } else {
      int n = option.toIntDefault(defaultCount);
      u = n;
      v = n;
    }
    return new int[] {clampPlotPoints(u, defaultCount, maximum),
        clampPlotPoints(v, defaultCount, maximum)};
  }

  /**
   * The most <code>PlotPoints</code> per direction of a grid: an upper bound keeps a mistyped
   * value from building a mesh nothing can render.
   */
  public static final int MAX_GRID_POINTS = 400;

  /** The most <code>PlotPoints</code> of a curve, which grows only linearly with them. */
  public static final int MAX_CURVE_POINTS = 20000;

  private static int clampPlotPoints(int value, int defaultCount, int maximum) {
    if (value < 2) {
      return Math.max(2, defaultCount);
    }
    return Math.min(value, maximum);
  }

  /**
   * Whether the arguments 2 to 4 of <code>ast</code> are ranges <code>{var, min, max}</code> with
   * a symbol <code>var</code>; otherwise print the <code>head::pllim</code> message.
   */
  static boolean validRanges3D(IAST ast, ISymbol head, EvalEngine engine) {
    for (int i = 2; i <= 4; i++) {
      IExpr range = ast.get(i);
      if (!range.isList3() || !range.first().isSymbol()) {
        Errors.printMessage(head, "pllim", F.list(range), engine);
        return false;
      }
    }
    return true;
  }

  /**
   * The first three elements of <code>list</code> as a point.
   *
   * @return <code>null</code> if a coordinate isn't a finite number
   */
  static double[] finitePoint3D(IAST list) {
    double x = list.arg1().evalfNaN();
    double y = list.arg2().evalfNaN();
    double z = list.arg3().evalfNaN();
    if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
      return new double[] {x, y, z};
    }
    return null;
  }

  /**
   * Iso lines of a scalar over the sampled grid, as segments between vertices of the surface.
   *
   * <p>
   * This is what {@code MeshFunctions} draws: instead of following the sampling grid, a mesh line
   * follows a level of some function of the point. Each cell of the grid is walked and the level is
   * traced across it wherever it enters and leaves, so the lines come out continuous and sit on the
   * surface rather than beside it. The points where it crosses become vertices of the surface's
   * {@code GraphicsComplex}, as Mathematica writes a mesh, so the grid has to be in the builder
   * already: each crossing takes the normal and the colour of the nearer corner.
   *
   * @param builder the surface, with its grid added
   * @param grid the sampled surface, {@code null} at a point that has no value
   * @param values the mesh function at each of those points
   * @param targets the levels to draw
   * @return <code>{{i, j, k, ...}, ...}</code>, the mesh curves as lists of vertex numbers: the
   *         segments of each level joined where they meet, so a connected curve is one entry
   */
  public static IASTAppendable meshSegments(GraphicsComplexBuilder builder, double[][][] grid,
      double[][] values, double[] targets) {
    return meshSegments(builder, grid, values, targets, null);
  }

  /**
   * As {@link #meshSegments(GraphicsComplexBuilder, double[][][], double[][], double[])}, leaving
   * out the cells which a jump of the surface runs through.
   *
   * @param jumps the jumps of the surface, {@code null} for none
   */
  static IASTAppendable meshSegments(GraphicsComplexBuilder builder, double[][][] grid,
      double[][] values, double[] targets, SurfaceJumps jumps) {
    int nx = grid.length;
    int ny = nx > 0 ? grid[0].length : 0;
    IASTAppendable curves = F.ListAlloc(targets.length * 2);
    if (nx < 2 || ny < 2) {
      return curves;
    }
    for (double target : targets) {
      IASTAppendable segments = F.ListAlloc(nx + ny);
      for (int i = 0; i < nx - 1; i++) {
        for (int j = 0; j < ny - 1; j++) {
          if (jumps == null || !jumps.opens(i, j)) {
            traceCell(builder, segments, grid, values, i, j, target);
          }
        }
      }
      appendCurves(curves, segments);
    }
    return curves;
  }

  /**
   * The mesh functions a surface over the <code>x, y</code> plane is drawn with: a <code>Mesh</code>
   * count <code>n</code> or <code>{xspec, yspec}</code> without explicit <code>MeshFunctions</code>
   * draws its lines at levels of <code>x</code> and of <code>y</code> rather than along the sampling
   * grid, <code>n</code> lines spaced evenly inside the range of each.
   *
   * @param meshFunctions the <code>MeshFunctions</code> option
   * @param meshOption the <code>Mesh</code> option
   */
  public static IExpr coordinateMeshFunctions(IExpr meshFunctions, IExpr meshOption) {
    if (meshFunctions == S.Automatic && (isPerDirectionMesh(meshOption) || meshOption.isInteger())) {
      return F.list(F.Function(F.Slot1), F.Function(F.Slot2));
    }
    return meshFunctions;
  }

  /**
   * The mesh curves {@code MeshFunctions} asks for, as levels of each function it names.
   *
   * <p>
   * {@code Automatic} keeps the lines on the sampling grid, which the surface builder already
   * draws, so only an explicit list produces anything here.
   *
   * @return the curves as lists of vertex numbers, see {@link #meshSegments}
   */
  public static IAST meshFunctionCurves(GraphicsComplexBuilder builder, double[][][] grid,
      IExpr meshFunctions, IExpr meshOption, EvalEngine engine) {
    if (meshFunctions == S.Automatic || meshFunctions.isNone() || meshOption.isNone()) {
      return F.CEmptyList;
    }
    IAST list = meshFunctions.isList() ? (IAST) meshFunctions : F.list(meshFunctions);
    IASTAppendable all = F.ListAlloc(list.argSize() * 8);
    for (int k = 1; k < list.size(); k++) {
      double[][] values = meshFunctionValues(grid, list.get(k), null, null, engine);
      all.appendArgs(meshSegments(builder, grid, values, meshLevels(meshOption, k - 1, values)));
    }
    return all;
  }

  /**
   * Append the segments of one level, joined into curves, to <code>curves</code>.
   *
   * @param curves the curves as lists of vertex numbers
   * @param segments the segments as pairs of vertex numbers
   */
  public static void appendCurves(IASTAppendable curves, IAST segments) {
    for (int[] curve : GraphicsComplexBuilder.joinEdges(segments)) {
      curves.append(F.mapRange(0, curve.length, k -> F.ZZ(curve[k])));
    }
  }

  /**
   * Draw mesh curves inside the surface's {@code GraphicsComplex}, in a group of their own as
   * Mathematica writes them: the group scopes the style, and {@code VertexColors -> None} keeps a
   * coloured surface's vertex colours off the lines. Each curve is a {@code Line} of its own.
   *
   * @param curves the curves as lists of vertex numbers, see {@link #meshSegments}
   * @param meshStyle the {@code MeshStyle} option; {@code Automatic} draws the lines black
   */
  public static void addMeshSegments(GraphicsComplexBuilder builder, IAST curves,
      IExpr meshStyle) {
    if (curves.argSize() == 0) {
      return;
    }
    IExpr style = meshStyle == null || meshStyle == S.Automatic ? S.Black : meshStyle;
    IASTAppendable group = F.ListAlloc(curves.argSize() + 1);
    group.append(style);
    // one line per mesh curve
    for (IExpr curve : curves) {
      group.append(F.binaryAST2(S.Line, curve, F.Rule(S.VertexColors, S.None)));
    }
    builder.addPrimitive(group);
  }

  /** How many mesh levels a {@code MeshFunctions} entry draws when {@code Mesh} does not say. */
  public static final int MESH_FUNCTION_LEVELS = 8;

  /**
   * The value of one mesh function at every sampled point, {@code NaN} where there is none.
   *
   * <p>
   * The function is given the point's coordinates, and after them the surface's two parameters
   * when there are any - a mesh function of a parametric surface may be one of its parameters.
   *
   * @param start the parameters at index zero, or {@code null} for a surface that has none
   * @param step the distance between two samples in each parameter
   */
  public static double[][] meshFunctionValues(double[][][] grid, IExpr function, double[] start,
      double[] step, EvalEngine engine) {
    return meshFunctionValues(grid, function, start, step, null, engine);
  }

  /**
   * As {@link #meshFunctionValues(double[][][], IExpr, double[], double[], EvalEngine)}, with the
   * radius of the point as one more argument.
   *
   * @param radius the radius of a point, or {@code null} for a surface that has none
   */
  public static double[][] meshFunctionValues(double[][][] grid, IExpr function, double[] start,
      double[] step, java.util.function.ToDoubleFunction<double[]> radius, EvalEngine engine) {
    int nx = grid.length;
    int ny = nx > 0 ? grid[0].length : 0;
    double[][] values = new double[nx][ny];
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        double[] point = grid[i][j];
        if (point == null) {
          values[i][j] = Double.NaN;
          continue;
        }
        IASTAppendable call = F.ast(function, 6);
        call.append(F.num(point[0]));
        call.append(F.num(point[1]));
        call.append(F.num(point[2]));
        if (start != null) {
          call.append(F.num(start[0] + i * step[0]));
          call.append(F.num(start[1] + j * step[1]));
        }
        if (radius != null) {
          call.append(F.num(radius.applyAsDouble(point)));
        }
        IExpr value = engine.evalN(call);
        values[i][j] = value.isNumber() ? value.evalfNaN() : Double.NaN;
      }
    }
    return values;
  }

  /**
   * The levels mesh function number {@code k}, counted from zero, is drawn at: {@code Mesh -> n}
   * spaces n of them evenly over the function's values, {@code Mesh -> {n1, n2}} gives each
   * function its own count, and {@code Mesh -> {{v1, v2, ...}, ...}} names the values themselves.
   */
  public static double[] meshLevels(IExpr meshOption, int k, double[][] values) {
    IExpr entry = meshOption;
    if (meshOption.isList()) {
      IAST perFunction = (IAST) meshOption;
      if (perFunction.argSize() <= k) {
        return new double[0];
      }
      entry = perFunction.get(k + 1);
    }
    if (entry.isList()) {
      IAST list = (IAST) entry;
      double[] explicit = new double[list.argSize()];
      int n = 0;
      for (int i = 1; i <= list.argSize(); i++) {
        // {v, style} gives a level its own style, which is not read here
        IExpr level = list.get(i).isList() && list.get(i).argSize() >= 1 ? list.get(i).first()
            : list.get(i);
        double v = level.evalfNaN();
        if (Double.isFinite(v)) {
          explicit[n++] = v;
        }
      }
      return java.util.Arrays.copyOf(explicit, n);
    }
    if (entry.isNone() || entry.isFalse()) {
      return new double[0];
    }
    int count = entry.isInteger() ? entry.toIntDefault(0) : MESH_FUNCTION_LEVELS;
    if (count < 1) {
      return new double[0];
    }
    double min = Double.MAX_VALUE;
    double max = -Double.MAX_VALUE;
    for (double[] row : values) {
      for (double v : row) {
        if (Double.isFinite(v)) {
          min = Math.min(min, v);
          max = Math.max(max, v);
        }
      }
    }
    if (!(max > min)) {
      return new double[0];
    }
    double[] targets = new double[count];
    for (int level = 1; level <= count; level++) {
      targets[level - 1] = min + (max - min) * level / (count + 1.0);
    }
    return targets;
  }

  /**
   * Whether {@code BoundaryStyle} asks for an outline, for a plot that draws none by default.
   *
   * @see #drawsBoundary(IExpr, boolean)
   */
  public static boolean drawsBoundary(IExpr boundaryStyle) {
    return drawsBoundary(boundaryStyle, false);
  }

  /**
   * Whether {@code BoundaryStyle} asks for an outline.
   *
   * <p>
   * {@code None} never draws one and a given style always does. {@code Automatic} draws one, which
   * the plot says with {@code outlinedByDefault}: {@code Plot3D} and {@code ListPlot3D} outline
   * their surface unless told not to.
   */
  public static boolean drawsBoundary(IExpr boundaryStyle, boolean outlinedByDefault) {
    if (boundaryStyle == null || boundaryStyle.isNIL() || boundaryStyle.isNone()) {
      return false;
    }
    if (boundaryStyle == S.Automatic || boundaryStyle.isAutomatic()) {
      return outlinedByDefault;
    }
    return true;
  }

  /**
   * The style of a surface's outline: for {@code Automatic}, the {@code GrayLevel[0]} Mathematica
   * writes in front of the outline it draws.
   */
  public static IExpr boundaryDirective(IExpr boundaryStyle) {
    return boundaryStyle == S.Automatic || boundaryStyle.isAutomatic() ? F.GrayLevel(F.C0)
        : boundaryStyle;
  }

  /**
   * The built surface, with its outline inside it when {@code BoundaryStyle} asks for one.
   *
   * <p>
   * The outline goes into the same {@code GraphicsComplex} as the surface, in a group of its own,
   * as Mathematica writes it: {@code {GrayLevel[0], Line[{{i, j}, ...}, VertexColors -> None]}}.
   * The group scopes the colour to the outline, and {@code VertexColors -> None} keeps a coloured
   * surface's vertex colours off it. Because the complex stays where it was, a plot keeps the shape
   * its callers read, outline or not.
   *
   * @param builder the surface, not yet built
   * @param grid the sampled points the surface was built from, {@code null} where it has none
   * @param boundaryStyle the {@code BoundaryStyle} option value
   * @param outlinedByDefault whether {@code Automatic} draws the outline for this plot
   * @param cutCells the cells which {@link #addSurface} cut: the outline runs along the cuts. With
   *        {@code null} no cell was cut
   */
  public static IExpr withBoundary(GraphicsComplexBuilder builder, double[][][] grid,
      IExpr boundaryStyle, boolean outlinedByDefault, CutCells cutCells) {
    return withBoundary(builder, grid, boundaryStyle, outlinedByDefault, null, cutCells);
  }

  /**
   * As {@link #withBoundary(GraphicsComplexBuilder, double[][][], IExpr, boolean, CutCells)},
   * for a surface with jumps: on a grid line a jump crosses the two samples lie on different
   * sheets, and a line between them would be a stroke up the wall the surface does not have. The
   * outline runs up to the jump on either side.
   *
   * @param jumps the jumps of the surface, {@code null} for none
   */
  public static IExpr withBoundary(GraphicsComplexBuilder builder, double[][][] grid,
      IExpr boundaryStyle, boolean outlinedByDefault, SurfaceJumps jumps, CutCells cutCells) {
    if (grid != null && drawsBoundary(boundaryStyle, outlinedByDefault)) {
      IASTAppendable segments = boundarySegments(builder, grid, jumps, cutCells);
      addLines(builder, segments, boundaryDirective(boundaryStyle));
    }
    return builder.build();
  }

  /**
   * The outline of a sampled surface: its rim, and the rim of every hole in it, as pairs of vertex
   * numbers of the builder that holds the surface.
   *
   * <p>
   * This is what {@code BoundaryStyle} draws. A grid edge is on the outline when both its ends
   * carry a value but the surface stops there - either because the edge is on the border of the
   * sampled rectangle, or because one of the two cells beside it isn't drawn. Where the edge of a
   * region runs through a cell, the outline is the cut.
   *
   * <p>
   * Every point on it is a vertex the surface already added, so asking the builder for it answers
   * the vertex it has and adds nothing.
   */
  static IASTAppendable boundarySegments(GraphicsComplexBuilder builder,
      double[][][] grid, SurfaceJumps jumps, CutCells cuts) {
    final boolean[][] cutCells = cuts == null ? null : cuts.drawn();
    int nx = grid.length;
    int ny = nx > 0 ? grid[0].length : 0;
    IASTAppendable segments = F.ListAlloc(Math.max(4, nx + ny));
    if (nx < 2 || ny < 2) {
      return segments;
    }
    for (int i = 0; i < nx; i++) {
      for (int j = 0; j < ny; j++) {
        if (grid[i][j] == null) {
          continue;
        }
        if (i + 1 < nx && grid[i + 1][j] != null
            && (!isDrawn(grid, cutCells, i, j - 1) || !isDrawn(grid, cutCells, i, j))) {
          addGridLine(segments, builder, grid[i][j], grid[i + 1][j],
              jumps == null ? null : jumps.drawnBetween(grid[i][j], grid[i + 1][j], i, j, 1, 0));
        }
        if (j + 1 < ny && grid[i][j + 1] != null
            && (!isDrawn(grid, cutCells, i - 1, j) || !isDrawn(grid, cutCells, i, j))) {
          addGridLine(segments, builder, grid[i][j], grid[i][j + 1],
              jumps == null ? null
                  : jumps.drawnBetween(grid[i][j], grid[i][j + 1], i, j, 0, 1));
        }
      }
    }
    if (cuts != null) {
      segments.appendArgs(cuts.outline());
    }
    return segments;
  }

  /** Append the line between two samples, which a jump parts, as pairs of vertex numbers. */
  private static void addGridLine(IASTAppendable segments, GraphicsComplexBuilder builder,
      double[] from, double[] to, SurfaceJumps.Jump jump) {
    if (jump == null) {
      addSegment(segments, vertex(builder, from), vertex(builder, to));
    } else {
      addSegment(segments, vertex(builder, from), vertex(builder, jump.before()));
      addSegment(segments, vertex(builder, jump.after()), vertex(builder, to));
    }
  }

  private static void addSegment(IASTAppendable segments, IExpr from, IExpr to) {
    if (!from.equals(to)) {
      segments.append(F.List(from, to));
    }
  }

  /**
   * Outline a surface over two parameters where its ranges end. A surface which closes on itself in
   * the second parameter is outlined by one line along the seam, and a side which shrinks to a point
   * has no line. The lips of the jumps don't belong to this outline.
   *
   * @param jumps the jumps of the surface, {@code null} for none
   */
  static void addRangeOutline(GraphicsComplexBuilder builder, double[][][] grid,
      SurfaceJumps jumps) {
    final int rows = grid.length;
    final int cols = grid[0].length;
    final boolean seam = closes(grid, false, false);
    final IASTAppendable ends = F.ListAlloc(2 * (rows + cols));
    for (int i = 0; i < rows; i += rows - 1) {
      for (int j = 0; j + 1 < cols; j++) {
        if (grid[i][j] != null && grid[i][j + 1] != null) {
          addGridLine(ends, builder, grid[i][j], grid[i][j + 1],
              jumps == null ? null
                  : jumps.drawnBetween(grid[i][j], grid[i][j + 1], i, j, 0, 1));
        }
      }
    }
    if (!seam) {
      addColumn(ends, builder, grid, cols - 1, jumps);
      addColumn(ends, builder, grid, 0, jumps);
    }
    final java.util.Set<IExpr> open = new java.util.HashSet<>();
    for (IExpr edge : builder.openEdges()) {
      open.add(edge);
      open.add(F.List(edge.second(), edge.first()));
    }
    final IASTAppendable outline = F.ListAlloc(ends.argSize() + rows);
    outline.appendArgs(ends.select(open::contains));
    if (seam) {
      // both sides of the seam are the same line
      addColumn(outline, builder, grid, 0, jumps);
    }
    addLines(builder, outline, F.GrayLevel(F.num(0.2)));
  }

  /** Append the grid line along the first parameter at column <code>j</code>. */
  private static void addColumn(IASTAppendable segments, GraphicsComplexBuilder builder,
      double[][][] grid, int j, SurfaceJumps jumps) {
    for (int i = 0; i + 1 < grid.length; i++) {
      if (grid[i][j] != null && grid[i + 1][j] != null) {
        addGridLine(segments, builder, grid[i][j], grid[i + 1][j],
            jumps == null ? null : jumps.drawnBetween(grid[i][j], grid[i + 1][j], i, j, 1, 0));
      }
    }
  }

  /**
   * Draw the lips of the jumps in the style which {@code ExclusionsStyle -> {surfaces, curves}}
   * gives the curves.
   */
  static void addExclusionCurves(GraphicsComplexBuilder builder, SurfaceJumps jumps,
      IExpr exclusionsStyle) {
    if (jumps != null && exclusionsStyle.isList2() && !exclusionsStyle.second().isNone()) {
      addLines(builder, jumps.rim(), exclusionsStyle.second());
    }
  }

  /**
   * The jumps of a surface over two parameters, if <code>Exclusions</code> is
   * <code>Automatic</code>, and the poles between two visible samples; <code>null</code> if it has
   * none.
   */
  static SurfaceJumps jumps(VisibleRange.Samples part, double u0, double uStep, double v0,
      double vStep, IExpr[] options) {
    final SurfaceJumps jumps = options[X_EXCLUSIONS].isAutomatic()
        ? SurfaceJumps.detect(part.grid(), part.unmasked(), part.sampler(), u0, uStep, v0, vStep)
        : null;
    return part.usual() == null ? jumps
        : SurfaceJumps.openPoles(jumps, part.grid(), part.unmasked(), part.sampler(), u0, uStep, v0,
            vStep, part.usual(), part.box());
  }

  /**
   * Draw a surface over two parameters with its mesh.
   *
   * @param colors the colours of the samples, or {@code null}
   * @param coloring the colours between the samples, or {@code null}
   * @param jumps where the surface is left open, {@code null} if it is continuous
   * @param patches paints the faces in the colours of {@code MeshShading}, or {@code null}
   * @param meshOption the mesh along the parameters, not used with {@code patches}
   */
  static CutCells addParameterSurface(GraphicsComplexBuilder builder, double[][][] grid,
      boolean wrapU, boolean wrapV, IExpr[][] colors, SurfaceColors coloring,
      double[][][] unmasked, boolean[][] inside, RegionEdge edge, SurfaceJumps jumps,
      MeshPatches patches, IExpr meshOption, IExpr[] options) {
    if (patches == null) {
      return addSurface(builder, grid, wrapU, wrapV, colors, coloring, true, meshOption,
          options[X_MESH_STYLE], unmasked, inside, edge, jumps,
          (i, j, vertices, positions) -> builder.addPolygon(vertices));
    }
    final CutCells cutCells = addSurface(builder, grid, wrapU, wrapV, colors, coloring, true,
        S.None, null, unmasked, inside, edge, jumps, patches);
    patches.draw(options[X_MESH_STYLE]);
    return cutCells;
  }

  /**
   * The finished surface over two parameters: with the lips of its jumps, and with the outline of
   * the surface and of every hole a region cut in it, as the options ask for them.
   */
  static IExpr withCurves(GraphicsComplexBuilder builder, double[][][] grid, SurfaceJumps jumps,
      CutCells cutCells, IExpr[] options) {
    addExclusionCurves(builder, jumps, options[X_EXCLUSIONS_STYLE]);
    return withBoundary(builder, grid, options[X_BOUNDARY_STYLE], false, jumps, cutCells);
  }

  /**
   * Whether the first and the last row (or column) of a grid coincide, as those of a periodic
   * surface do.
   *
   * @param complete whether every sample there has to have a value
   */
  static boolean closes(double[][][] grid, boolean alongU, boolean complete) {
    int rows = grid.length;
    int cols = grid[0].length;
    if ((alongU ? rows : cols) < 3) {
      return false;
    }
    int count = alongU ? cols : rows;
    for (int k = 0; k < count; k++) {
      double[] first = alongU ? grid[0][k] : grid[k][0];
      double[] last = alongU ? grid[rows - 1][k] : grid[k][cols - 1];
      if (first == null || last == null) {
        if (complete) {
          return false;
        }
        continue;
      }
      for (int c = 0; c < 3; c++) {
        if (Math.abs(first[c] - last[c]) > 1e-9 * (1 + Math.abs(first[c]))) {
          return false;
        }
      }
    }
    return true;
  }

  /** Add lines given as pairs of vertex numbers, in a group of their own which scopes the style. */
  static void addLines(GraphicsComplexBuilder builder, IAST segments, IExpr style) {
    if (segments.argSize() > 0) {
      builder.addPrimitive(
          F.List(style, F.binaryAST2(S.Line, segments, F.Rule(S.VertexColors, S.None))));
    }
  }

  private static IExpr vertex(GraphicsComplexBuilder builder, double[] p) {
    return F.ZZ(builder.addVertex(p[0], p[1], p[2], null, null));
  }

  /**
   * The outline of a sampled surface as lines of its own, for a plot that draws it outside the
   * {@code GraphicsComplex}: the rim, and the rim of every hole in it.
   *
   * @param cutCells the cells which {@link #addSurface} cut, or {@code null} for none
   */
  public static IAST surfaceBoundary(GraphicsComplexBuilder builder, double[][][] grid,
      CutCells cutCells) {
    return segments(builder, boundarySegments(builder, grid, null, cutCells));
  }

  /** Lines of their own for pairs of vertex numbers. */
  static IAST segments(GraphicsComplexBuilder builder, IAST pairs) {
    return F.mapRange(1, pairs.size(), k -> {
      final IAST segment = (IAST) pairs.get(k);
      return segment(builder.coordinatesOf(segment.arg1().toIntDefault()),
          builder.coordinatesOf(segment.arg2().toIntDefault()));
    });
  }

  /** Whether the cell whose lower corner is {@code (i, j)} exists and has all four corners. */
  private static boolean cellComplete(double[][][] grid, int i, int j) {
    if (i < 0 || j < 0 || i + 1 >= grid.length || j + 1 >= grid[0].length) {
      return false;
    }
    return grid[i][j] != null && grid[i + 1][j] != null && grid[i][j + 1] != null
        && grid[i + 1][j + 1] != null;
  }

  private static IExpr segment(double[] from, double[] to) {
    return F.Line(F.List(//
        F.List(F.num(from[0]), F.num(from[1]), F.num(from[2])), //
        F.List(F.num(to[0]), F.num(to[1]), F.num(to[2]))));
  }

  /** The segment of one level inside one cell of the grid, if the level passes through it. */
  private static void traceCell(GraphicsComplexBuilder builder, IASTAppendable segments,
      double[][][] grid, double[][] values, int i, int j, double target) {
    double[][] corners = {grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]};
    double[] at = {values[i][j], values[i + 1][j], values[i + 1][j + 1], values[i][j + 1]};
    for (int c = 0; c < 4; c++) {
      if (corners[c] == null || !Double.isFinite(at[c])) {
        return; // an incomplete cell has no interior to trace
      }
    }
    int[] crossings = new int[4];
    int count = 0;
    for (int edge = 0; edge < 4; edge++) {
      // the two cells sharing an edge walk it in opposite directions; taking its corners in one
      // order (the lower grid index first) places the crossing at the very same point for both,
      // so they share its vertex and the mesh curve joins up across the cells
      int a = edge < 2 ? edge : (edge + 1) % 4;
      int b = edge < 2 ? edge + 1 : edge;
      double va = at[a];
      double vb = at[b];
      if ((va < target) == (vb < target)) {
        continue;
      }
      double t = (target - va) / (vb - va);
      // the corner is already a vertex of the surface, so adding it again only finds its number
      double[] near = corners[t < 0.5 ? a : b];
      int nearest = builder.addVertex(near[0], near[1], near[2], null, null);
      crossings[count++] = builder.addVertex( //
          corners[a][0] + t * (corners[b][0] - corners[a][0]), //
          corners[a][1] + t * (corners[b][1] - corners[a][1]), //
          corners[a][2] + t * (corners[b][2] - corners[a][2]), //
          builder.normalOf(nearest), builder.colorOf(nearest));
    }
    // two crossings is a segment; four means the level passes through twice and the cell is too
    // coarse to say how, so it is left out rather than guessed at
    if (count == 2 && crossings[0] != crossings[1]) {
      segments.append(F.List(F.ZZ(crossings[0]), F.ZZ(crossings[1])));
    }
  }

  /**
   * The style directive for surface number {@code index}, counting from zero.
   *
   * <p>
   * An index of zero has to come out as the first plot colour. The shared counter that the 2D code
   * uses is stateful, and calling it with an explicit index used to skip past the first entry, so
   * every 3D surface came out orange while the equivalent 2D curve came out blue.
   *
   * <p>
   * The highlight belongs to the default colour: a style with a colour of its own is used as it is.
   */
  public static IExpr surfaceStyle(int index, IExpr plotStyle) {
    return surfaceStyle(index, plotStyle, true, false);
  }

  /**
   * The style directive for surface number {@code index}.
   *
   * @param highlight whether the default colour gets its highlight
   * @param ownLights whether the default colour gets its own lights too, see
   *        {@link #ownLights(IExpr[])}
   */
  static IExpr surfaceStyle(int index, IExpr plotStyle, boolean highlight, boolean ownLights) {
    if (!highlight) {
      return F.Directive(surfaceColor(index, plotStyle));
    }
    final IExpr explicit = explicitStyle(index, plotStyle);
    final IASTAppendable directive = F.ast(S.Directive, explicit.argSize() + 3);
    if (explicit.isNIL() || GraphicsOptions.isColorlessStyle(explicit)) {
      if (ownLights && index < SURFACE_LIGHT.length) {
        directive.append(
            F.binaryAST2(S.Specularity, F.GrayLevel(F.C1), F.ZZ(SPECULAR_EXPONENT[index])));
      }
      directive.append(surfaceColor(index, S.Automatic));
      if (ownLights) {
        directive.append(F.Rule(S.Lighting, surfaceLights(index)));
      }
    }
    if (explicit.isList() || explicit.isAST(S.Directive)) {
      directive.appendArgs((IAST) explicit);
    } else if (explicit.isPresent()) {
      directive.append(explicit);
    }
    return directive;
  }

  /**
   * Whether the surfaces of a plot carry their own lights: the call gives neither a
   * <code>Lighting</code> nor a <code>ColorFunction</code>, whose colours such lights would tint.
   */
  static boolean ownLights(IExpr[] options) {
    return options[X_LIGHTING].isAutomatic() && !hasColorFunction(options);
  }

  /** Whether the call gives a <code>ColorFunction</code>. */
  static boolean hasColorFunction(IExpr[] options) {
    final IExpr colorFunction = options[X_COLOR_FUNCTION];
    return !colorFunction.isAutomatic() && !colorFunction.isNone();
  }

  /**
   * A builder for surface number {@code index} in the style which the options ask for.
   *
   * @param vertexColors whether the vertices get colours, which take the place of the default colour
   *        and its highlight
   * @param highlight whether the default colour gets its highlight and its lights
   */
  static GraphicsComplexBuilder surfaceBuilder(int index, boolean vertexColors, boolean highlight,
      IExpr[] options) {
    final GraphicsComplexBuilder builder = new GraphicsComplexBuilder(true, vertexColors);
    applyStyle(builder,
        surfaceStyle(index, options[X_PLOT_STYLE], highlight && !vertexColors,
            ownLights(options)),
        options[X_MESH]);
    return builder;
  }

  /** The lights of surface number {@code index} in shades of its default colour. */
  private static IAST surfaceLights(int index) {
    if (index >= SURFACE_LIGHT.length) {
      // the lights of "Neutral"
      IExpr grey = F.GrayLevel(F.num(0.37));
      return F.List(F.List(F.stringx("Ambient"), F.GrayLevel(F.num(0.35))), //
          directionalLight(grey, 0, 2, 2), directionalLight(grey, 2, 2, 2),
          directionalLight(grey, 2, 0, 2));
    }
    IExpr light = rgb(SURFACE_LIGHT[index]);
    // the light from above the middle of the box: the one of the other two for the first three
    // surfaces, then a grey, a violet hue and a grey again
    IExpr middle = index == 4 ? F.ternaryAST3(S.Hue, F.num(0.7), F.C1, F.C1)
        : index >= 3 ? F.GrayLevel(F.num(0.3)) : light;
    return F.List( //
        F.List(F.stringx("Ambient"), rgb(SURFACE_AMBIENT[index])), //
        directionalLight(light, 0, 2, 2), //
        directionalLight(middle, 2, 2, 2), //
        directionalLight(light, 2, 0, 2));
  }

  private static IAST directionalLight(IExpr color, int x, int y, int z) {
    return F.List(F.stringx("Directional"), color,
        F.unaryAST1(S.ImageScaled, F.List(F.ZZ(x), F.ZZ(y), F.ZZ(z))));
  }

  private static IExpr rgb(double[] c) {
    return F.RGBColor(c[0], c[1], c[2]);
  }

  /** The colour of surface number {@code index}, without the highlight that goes with it. */
  public static IExpr surfaceColor(int index, IExpr plotStyle) {
    double[] rgb = SURFACE_COLORS[Math.floorMod(index, SURFACE_COLORS.length)];
    return styleWithColor(explicitStyle(index, plotStyle), F.RGBColor(rgb[0], rgb[1], rgb[2]));
  }

  /**
   * The style the user asked for, behind the default colour if it names none: an opacity or a
   * thickness changes how the surface or curve is drawn and leaves its colour alone.
   *
   * @param explicit the given style or {@link F#NIL} for none
   */
  private static IExpr styleWithColor(IExpr explicit, IExpr defaultColor) {
    if (explicit.isNIL()) {
      return defaultColor;
    }
    if (!GraphicsOptions.isColorlessStyle(explicit)) {
      return explicit;
    }
    IASTAppendable directive = F.ast(S.Directive, explicit.argSize() + 1);
    directive.append(defaultColor);
    if (explicit.isList() || explicit.isAST(S.Directive)) {
      directive.appendArgs((IAST) explicit);
    } else {
      directive.append(explicit);
    }
    return directive;
  }

  /**
   * The colour of curve or point number {@code index}.
   *
   * <p>
   * A line or a scatter of points follows the ordinary plot cycle, which starts at blue; only a
   * surface starts at gold.
   */
  public static IExpr curveStyle(int index, IExpr plotStyle) {
    return styleWithColor(explicitStyle(index, plotStyle),
        GraphicsOptions.plotStyleColorExpr(index, F.NIL));
  }

  /**
   * The style of surface number {@code index} of a plot over a region: its default colour has neither
   * a highlight nor lights of its own, and the cycle starts at blue.
   */
  static IExpr regionSurfaceStyle(int index, IExpr plotStyle) {
    // the cycle of the surfaces with its first two colours exchanged
    return styleWithColor(explicitStyle(index, plotStyle),
        surfaceColor(index < 2 ? 1 - index : index, S.Automatic));
  }

  /** The style of point set number {@code index}: its default colour is that of a chart's marker. */
  public static IExpr pointStyle(int index, IExpr plotStyle) {
    return styleWithColor(explicitStyle(index, plotStyle), chartStyle(index, S.Automatic));
  }

  /**
   * The {@code PlotStyle} of a plot with {@code count} surfaces or curves. A list has one entry for
   * each of them - but for a single one the whole list is its style.
   */
  public static IExpr plotStyle(IExpr[] options, int count) {
    IExpr plotStyle = options[X_PLOT_STYLE];
    if (count == 1 && plotStyle.isList() && plotStyle.argSize() > 1) {
      return ((IAST) plotStyle).setAtCopy(0, S.Directive);
    }
    return plotStyle;
  }

  /** The style the user asked for, or {@link F#NIL} when they left it automatic. */
  private static IExpr explicitStyle(int index, IExpr plotStyle) {
    if (plotStyle == null || plotStyle.isAutomatic()) {
      return F.NIL;
    }
    if (plotStyle.isList() && ((IAST) plotStyle).argSize() >= 1) {
      IAST styles = (IAST) plotStyle;
      return styles.get(Math.floorMod(index, styles.argSize()) + 1);
    }
    if (plotStyle.isAST() || plotStyle.isBuiltInSymbol()) {
      return plotStyle;
    }
    return F.NIL;
  }

  /**
   * The colour of chart element number {@code index}: a stem, a point marker, or a bar edge.
   *
   * <p>
   * Darkens the palette entry slightly for the parts of a chart that are drawn solid, and uses
   * {@link #chartFaceStyle} for the translucent body of a bar, so a bar reads as a tinted volume
   * with a firmer outline rather than as a block of flat colour.
   */
  public static IExpr chartStyle(int index, IExpr plotStyle) {
    IExpr explicit = explicitStyle(index, plotStyle);
    if (explicit.isPresent()) {
      return explicit;
    }
    return darker(
        GraphicsOptions.PLOT_COLORS[Math.floorMod(index, GraphicsOptions.PLOT_COLORS.length)],
        CHART_DARKEN);
  }

  /** The translucent face of a bar, lighter than {@link #chartStyle} and half transparent. */
  public static IExpr chartFaceStyle(int index, IExpr plotStyle) {
    IExpr base = chartStyle(index, plotStyle);
    if (!base.isAST(S.RGBColor, 4)) {
      return F.Directive(base, F.Opacity(F.num(CHART_FACE_OPACITY)));
    }
    return F.Directive(lightened((IAST) base, CHART_FACE_LIGHTEN),
        F.Opacity(F.num(CHART_FACE_OPACITY)));
  }

  /** An <code>RGBColor</code> moved by a part of the way to white. */
  static IAST lightened(IAST color, double part) {
    return F.RGBColor(lighten(color.arg1().evalfNaN(), part), lighten(color.arg2().evalfNaN(), part),
        lighten(color.arg3().evalfNaN(), part));
  }

  private static double lighten(double channel, double part) {
    return channel + part * (1.0 - channel);
  }

  private static IAST darker(org.matheclipse.core.convert.RGBColor color, double fraction) {
    float[] rgb = color.getRGBColorComponents(null);
    double scale = 1.0 - fraction;
    return F.RGBColor(channel(rgb[0] * scale), channel(rgb[1] * scale), channel(rgb[2] * scale));
  }

  /** The palette is stored in <code>float</code>, whose digits after the sixth are noise. */
  private static double channel(double value) {
    return Math.rint(value * 1.0e6) / 1.0e6;
  }

  /**
   * Install the surface style and the mesh directive on a builder.
   *
   * <p>
   * The mesh decision is made here rather than left to the renderer's default, so that what the
   * expression says is what gets drawn: a {@code Graphics3D} the user assembled by hand keeps
   * edgeless polygons, and a plot that wants a mesh says so with an explicit {@code EdgeForm}.
   */
  public static void applyStyle(GraphicsComplexBuilder builder, IExpr style, IExpr meshOption) {
    // Mesh lines are drawn as their own lines along the grid, not as an edge on every quad, so
    // the polygons themselves never carry edges. Outlining each quad puts one line per sample,
    // which at the default sampling covers the surface in a dark grid; draws about
    // fifteen lines each way whatever the sampling is.
    builder.setStyle(style, F.EdgeForm(S.None));
  }

  /**
   * Whether a {@code Mesh} option value gives each direction its own lines:
   * {@code {xspec, yspec}} where an entry is a count, {@code None} or a list of levels. Such a mesh
   * is drawn at levels of the coordinates rather than along the sampling grid.
   */
  public static boolean isPerDirectionMesh(IExpr meshOption) {
    if (meshOption == null || !meshOption.isList2()) {
      return false;
    }
    IAST pair = (IAST) meshOption;
    return pair.forAll(
        entry -> entry.isList() || entry.isNone() || entry.isFalse() || entry.isInteger());
  }

  /** Whether a {@code Mesh} option value asks for mesh lines. */
  public static boolean showMesh(IExpr meshOption) {
    if (meshOption == null) {
      return true;
    }
    if (meshOption.isFalse() || meshOption.isNone()) {
      return false;
    }
    if (meshOption.isInteger()) {
      return meshOption.toIntDefault(0) > 0;
    }
    return true;
  }

  /** The number of mesh lines drawn in each direction when {@code Mesh} is automatic. */
  static final int AUTOMATIC_MESH_LINES = 15;

  /**
   * How many sample steps lie between two mesh lines.
   *
   * <p>
   * {@code Mesh -> n} asks for n lines, {@code Mesh -> All} for one at every sample, and
   * {@code Automatic} for fifteen. Deriving the spacing from the request rather than from the
   * sampling is what keeps the mesh looking the same when {@code PlotPoints} changes.
   */
  public static int meshStride(IExpr meshOption, int samples) {
    if (meshOption == null || samples < 3) {
      return 1;
    }
    if (meshOption.isSymbol() && "All".equals(meshOption.toString())) {
      return 1;
    }
    int lines = AUTOMATIC_MESH_LINES;
    if (meshOption.isInteger()) {
      lines = meshOption.toIntDefault(AUTOMATIC_MESH_LINES);
    }
    if (lines <= 0) {
      return 1;
    }
    return Math.max(1, (int) Math.round((samples - 1.0) / lines));
  }

  /**
   * The bounding box of a sampled grid, as {@code {xMin, xMax, yMin, yMax, zMin, zMax}}.
   *
   * <p>
   * This is the range a colour function's coordinates are scaled over: the extent the surface
   * actually reaches, rather than the box the plot happens to be drawn in.
   *
   * @param grid {@code [i][j]} coordinate triples, {@code null} where there is no sample
   */
  public static double[] extentOf(double[][][] grid) {
    double[] bounds = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE,
        Double.MAX_VALUE, -Double.MAX_VALUE};
    for (double[][] row : grid) {
      for (double[] p : row) {
        if (p == null) {
          continue;
        }
        for (int c = 0; c < 3; c++) {
          bounds[c * 2] = Math.min(bounds[c * 2], p[c]);
          bounds[c * 2 + 1] = Math.max(bounds[c * 2 + 1], p[c]);
        }
      }
    }
    return bounds;
  }

  /**
   * The two finite numbers of a {@code {lo, hi}} list, or {@code null} if {@code expr} is not
   * such a list.
   */
  static double[] finitePair(IExpr expr) {
    if (!expr.isList() || ((IAST) expr).argSize() < 2) {
      return null;
    }
    double lo = ((IAST) expr).arg1().evalfNaN();
    double hi = ((IAST) expr).arg2().evalfNaN();
    return Double.isFinite(lo) && Double.isFinite(hi) ? new double[] {lo, hi} : null;
  }

  /**
   * {@code BoxRatios -> Automatic} written out as numbers: the proportions of what was drawn, the
   * largest side being {@code 1}. Any other value is returned as it is.
   *
   * <p>
   * The numbers are needed because the WLJS renderer scales the scene by {@code BoxRatios} without
   * checking that it is a list, and draws nothing at all for {@code Automatic}.
   *
   * @param content the primitives; the vertices of every {@code GraphicsComplex} in it are measured
   */
  public static IExpr automaticBoxRatios(IExpr boxRatios, IExpr content) {
    if (boxRatios != S.Automatic) {
      return boxRatios;
    }
    double[] bounds = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE,
        Double.MAX_VALUE, -Double.MAX_VALUE};
    collectExtent(content, bounds);
    return proportionsOf(bounds);
  }

  /** The side lengths of a box <code>{xMin, xMax, yMin, yMax, zMin, zMax}</code>, the largest 1. */
  private static IExpr proportionsOf(double[] bounds) {
    double dx = bounds[1] - bounds[0];
    double dy = bounds[3] - bounds[2];
    double dz = bounds[5] - bounds[4];
    double max = Math.max(dx, Math.max(dy, dz));
    if (!Double.isFinite(max) || max <= 0.0) {
      return F.List(F.C1, F.C1, F.C1);
    }
    // a flat side still gets some depth, so the box does not collapse
    double floor = 1.0e-3;
    return F.List(F.num(Math.max(dx / max, floor)), F.num(Math.max(dy / max, floor)),
        F.num(Math.max(dz / max, floor)));
  }

  private static void collectExtent(IExpr expr, double[] bounds) {
    if (!expr.isAST()) {
      return;
    }
    IAST ast = (IAST) expr;
    if (ast.isAST(S.GraphicsComplex) && ast.argSize() >= 1 && ast.arg1().isList()) {
      IAST points = (IAST) ast.arg1();
      for (int i = 1; i <= points.argSize(); i++) {
        IExpr p = points.get(i);
        if (!p.isList3()) {
          continue;
        }
        for (int c = 0; c < 3; c++) {
          double v = ((IAST) p).get(c + 1).evalfNaN();
          if (Double.isFinite(v)) {
            bounds[c * 2] = Math.min(bounds[c * 2], v);
            bounds[c * 2 + 1] = Math.max(bounds[c * 2 + 1], v);
          }
        }
      }
      return;
    }
    for (int i = 1; i <= ast.argSize(); i++) {
      collectExtent(ast.get(i), bounds);
    }
  }

  /**
   * The {@code ColorFunction} of a surface, or {@code null} when it keeps its own flat colour.
   *
   * <p>
   * The caller finishes the builder with the range each coordinate spans, so that a colour function
   * sees positions rather than raw units.
   *
   * @param family which tuple this plot hands over; a plain surface passes {@code x, y, z}
   */
  public static PlotColorFunction.Builder plotColors(PlotColorFunction.Family family,
      IExpr[] options, ISymbol plotSymbol, EvalEngine engine) {
    return PlotColorFunction.of(family, options[X_COLOR_FUNCTION],
        options[X_COLOR_FUNCTION_SCALING], plotSymbol, engine).sink(PlotColorFunction.Sink.FLAT);
  }

  /**
   * Give the vertices of a surface in space the normals of the option <code>NormalsFunction</code>,
   * a function of <code>x, y, z</code>. <code>None</code> removes the normals, which shows the flat
   * faces. The flat sides of a solid on the box keep their normals, and so does a point where the
   * function gives no vector of three numbers.
   */
  static void applyNormalsFunction(GraphicsComplexBuilder builder, IExpr[] options,
      EvalEngine engine) {
    final IExpr function = options[X_NORMALS_FUNCTION];
    if (function.isAutomatic()) {
      return;
    }
    if (function.isNone()) {
      builder.removeNormals();
      return;
    }
    for (int v = 1; v <= builder.vertexCount(); v++) {
      engine.checkTimeLimit();
      if (builder.partOf(v) != 0) {
        continue;
      }
      final double[] p = builder.unscaledCoordinatesOf(v);
      final IExpr value =
          engine.evalN(F.ternaryAST3(function, F.num(p[0]), F.num(p[1]), F.num(p[2])));
      final double[] normal = value.isList3() ? finitePoint3D((IAST) value) : null;
      if (normal != null) {
        builder.setUnscaledNormal(v, normal);
      }
    }
  }

  /**
   * Colour the vertices of a surface by its {@code ColorFunction}.
   *
   * <p>
   * Where every vertex gets the same colour, that colour is the style of the whole surface, and it
   * may be a directive with an opacity; the vertices get no colours of their own. Otherwise each
   * vertex gets its colour, reduced to one colour, as the {@code VertexColors} of the complex.
   *
   * @param builder the finished surface
   * @param colors the colouring, built with the sink {@link PlotColorFunction.Sink#DIRECTIVE}
   * @param tuple the arguments of the colour function at the coordinates of a vertex
   * @return the colour of every vertex, or {@link F#NIL} if the vertices are coloured one by one
   *         or there are none
   */
  public static IExpr colorVertices(GraphicsComplexBuilder builder, PlotColorFunction colors,
      java.util.function.Function<double[], double[]> tuple, EvalEngine engine) {
    int n = builder.vertexCount();
    if (n == 0) {
      return F.NIL;
    }
    IExpr[] vertexColors = new IExpr[n];
    boolean uniform = true;
    for (int v = 0; v < n; v++) {
      engine.checkTimeLimit();
      vertexColors[v] = colors.color(tuple.apply(builder.unscaledCoordinatesOf(v + 1)));
      uniform &= vertexColors[v].equals(vertexColors[0]);
    }
    if (uniform) {
      return vertexColors[0];
    }
    IASTAppendable list = F.ListAlloc(n);
    for (IExpr color : vertexColors) {
      // a colour of its own stands as it is; a directive is folded into one colour
      IExpr flat = org.matheclipse.core.graphics.svg.ColorUtil.parse(color) != null ? color
          : GraphicsOptions.toColorExpr(color, F.NIL);
      list.append(flat.isPresent() ? flat : F.RGBColor(F.C0, F.C0, F.C0));
    }
    builder.setVertexColors(list);
    return F.NIL;
  }

  /**
   * Turn a sampled grid of points into a {@code GraphicsComplex} of quads.
   *
   * <p>
   * A row of the grid is one value of the first parameter. A {@code null} entry marks a sample that
   * could not be evaluated: the quads that touch it are left out, which leaves a hole with the
   * shape of the singularity rather than a wall stretched up to the top of the box.
   *
   * @param grid {@code [i][j]} coordinate triples, {@code null} where the function has no value
   * @param wrapU whether the first parameter closes on itself, as an angle does
   * @param wrapV whether the second parameter closes on itself
   * @param colors optional colour per grid point, indexed the same way as {@code grid}
   * @param smooth whether to compute vertex normals for smooth shading
   */
  public static void addSurface(GraphicsComplexBuilder builder, double[][][] grid, boolean wrapU,
      boolean wrapV, IExpr[][] colors, boolean smooth) {
    addSurface(builder, grid, wrapU, wrapV, colors, smooth, null, null);
  }

  /**
   * As {@link #addSurface}, additionally drawing mesh lines along the grid.
   *
   * @param meshOption the {@code Mesh} option, or {@code null} to draw none
   * @param meshStyle the {@code MeshStyle} option, or {@code null} for the default grey
   */
  public static void addSurface(GraphicsComplexBuilder builder, double[][][] grid, boolean wrapU,
      boolean wrapV, IExpr[][] colors, boolean smooth, IExpr meshOption, IExpr meshStyle) {
    addSurface(builder, grid, wrapU, wrapV, colors, smooth, meshOption, meshStyle, null, null,
        null);
  }

  /**
   * Where the edge of a region crosses a grid line.
   *
   * <p>
   * The plot knows how to place a point between two of its own samples; this hands that back to
   * {@link #addSurface} so that a cell the region only partly covers can be cut along the boundary
   * instead of being dropped whole.
   */
  @FunctionalInterface
  public interface RegionEdge {
    /**
     * The point where the region ends between the accepted node {@code (i1, j1)} and the rejected
     * node {@code (i2, j2)}, or {@code null} when it cannot be placed.
     */
    double[] crossing(int i1, int j1, int i2, int j2);
  }

  /** The colour of a surface at a point between its samples. */
  @FunctionalInterface
  interface SurfaceColors {
    /**
     * @param point the point of the surface
     * @param i its place in the grid, with the sample {@code (i, j)} at whole numbers
     */
    IExpr colorAt(double[] point, double i, double j);
  }

  /** Takes the faces of a surface cell by cell. */
  @FunctionalInterface
  public interface CellFaces {
    /**
     * Add a face of the cell with the lower corner {@code (i, j)}.
     *
     * @param vertices the vertex numbers of the face
     * @param positions where each vertex lies on the outline of the cell: {@code 0, 1, 2, 3} are
     *        the corners {@code (i, j)}, {@code (i + 1, j)}, {@code (i + 1, j + 1)} and
     *        {@code (i, j + 1)}, a fraction is a point on the side which starts at the corner
     */
    void add(int i, int j, int[] vertices, double[] positions);
  }

  /** The positions of a whole cell, see {@link CellFaces}. */
  private static final double[] CELL_CORNERS = {0.0, 1.0, 2.0, 3.0};

  /**
   * As {@link #addSurface}, cutting the cells the edge of a region runs through.
   *
   * <p>
   * A masked grid can only drop whole cells, which leaves the edge of a region as a staircase with
   * one step per sample. The cells the boundary crosses are drawn here instead as the polygon that
   * survives it: the corners that are inside, and the points where the boundary meets the cell's
   * own edges. They are walked in the same order the quads above are, so the winding - and with it
   * which face the lights see - stays the same.
   *
   * @param unmasked the sampled points for every node the function has a value at, region or no
   *        region; {@code null} to do no clipping
   * @param inside which nodes belong to the region
   * @param edge where the boundary crosses a grid line
   * @return the cells which were cut, or {@code null} if there was no clipping
   */
  public static CutCells addSurface(GraphicsComplexBuilder builder, double[][][] grid,
      boolean wrapU, boolean wrapV, IExpr[][] colors, boolean smooth, IExpr meshOption,
      IExpr meshStyle, double[][][] unmasked, boolean[][] inside, RegionEdge edge) {
    return addSurface(builder, grid, wrapU, wrapV, colors, null, smooth, meshOption, meshStyle,
        unmasked, inside, edge, null, (i, j, vertices, positions) -> builder.addPolygon(vertices));
  }

  /**
   * As {@link #addSurface}, handing the faces of the surface to {@code faces}. In a direction that
   * closes on itself this includes the cells between the last sample and the first one.
   *
   * @param coloring the colours of the points at a jump, {@code null} if {@code colors} is
   * @param jumps where the surface is left open, {@code null} if it is continuous
   */
  static CutCells addSurface(GraphicsComplexBuilder builder, double[][][] grid, boolean wrapU,
      boolean wrapV, IExpr[][] colors, SurfaceColors coloring, boolean smooth, IExpr meshOption,
      IExpr meshStyle, double[][][] unmasked, boolean[][] inside, RegionEdge edge,
      SurfaceJumps jumps, CellFaces faces) {
    int rows = grid.length;
    if (rows == 0) {
      return null;
    }
    int cols = grid[0].length;
    double[][][] normals = smooth ? vertexNormals(grid, wrapU, wrapV, jumps) : null;
    // one vertex for each sample and one polygon for each cell
    builder.reserve((long) rows * cols, (long) rows * cols);

    int[][] indices = new int[rows][cols];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        double[] p = grid[i][j];
        if (p == null) {
          indices[i][j] = -1;
          continue;
        }
        double[] normal = normals == null ? null : normals[i][j];
        IExpr color = colors == null ? null : colors[i][j];
        indices[i][j] = builder.addVertex(p[0], p[1], p[2], normal, color);
      }
    }

    final SurfaceJumps.Vertices atJumps = (at, normal) -> {
      final double[] p = at.point();
      return builder.addVertex(p[0], p[1], p[2], normal,
          coloring == null ? null : coloring.colorAt(p, at.i(), at.j()));
    };
    if (jumps != null) {
      addLips(grid, normals, jumps, atJumps);
    }

    final boolean clipped = unmasked != null && inside != null && edge != null;
    int lastRow = wrapU ? rows : rows - 1;
    int lastCol = wrapV ? cols : cols - 1;
    for (int i = 0; i < lastRow; i++) {
      int i2 = (i + 1) % rows;
      for (int j = 0; j < lastCol; j++) {
        int j2 = (j + 1) % cols;
        int p1 = indices[i][j];
        int p2 = indices[i2][j];
        int p3 = indices[i2][j2];
        int p4 = indices[i][j2];
        if (p1 < 0 || p2 < 0 || p3 < 0 || p4 < 0) {
          continue;
        }
        if (jumps != null && (i2 == 0 || j2 == 0)) {
          // the seam of a surface which closes on itself has no area, but would span the jumps
          continue;
        }
        if (jumps != null && jumps.opens(i, j)) {
          if (!clipped) {
            jumps.drawCell(i, j, grid, atJumps, faces);
          }
          // the edge of a region may run between the corners and the jump, so such a cell is drawn
          // with the cells on the edge
          continue;
        }
        // One winding for every 3D plot: counter-clockwise seen from increasing z, so that the
        // face the winding calls the front is the one the vertex normals point out of. When the
        // two disagree the renderer treats every visible fragment as a back face and flips the
        // normal it was given, which leaves the whole surface facing away from the lights.
        faces.add(i, j, new int[] {p1, p2, p3, p4}, CELL_CORNERS);
      }
    }

    // Every grid line the region boundary crosses gets one vertex, shared by the two cells that
    // meet along it and by the mesh line that runs down it. Placing it once is what keeps the cut
    // cells from cracking apart and the mesh from stopping a sample short of the edge.
    int[][][] crossings = clipped
        ? regionCrossings(builder, unmasked, inside, normals, colors, edge, jumps, rows, cols)
        : null;
    CutCells cutCells = crossings == null ? null
        : addRegionEdgeCells(builder, grid, unmasked, inside, indices, crossings, jumps, rows,
            cols, atJumps, faces);

    if (showMesh(meshOption)) {
      addMeshLines(builder, grid, indices, crossings, jumps, rows, cols, wrapU, wrapV, meshOption,
          meshStyle);
    }
    return cutCells;
  }

  /**
   * Add the points up to which the surface is drawn next to the jumps, each with the normal of the
   * sample on its side.
   */
  private static void addLips(double[][][] grid, double[][][] normals, SurfaceJumps jumps,
      SurfaceJumps.Vertices vertices) {
    final int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int i = 0; i < grid.length; i++) {
      for (int j = 0; j < grid[0].length; j++) {
        for (int[] d : directions) {
          final SurfaceJumps.OutlinePoint lip =
              grid[i][j] == null ? null : jumps.end(grid[i][j], i, j, d[0], d[1]);
          if (lip != null) {
            vertices.vertexOf(lip, normals == null ? null : normals[i][j]);
          }
        }
      }
    }
  }

  /**
   * The cells which were cut along the edge of a region, and the outline of the surface in them.
   *
   * @param drawn which cells, named by their lower corner, show a part of the surface
   * @param outline pairs of vertex numbers: the cuts, and the parts of grid lines next to a cell
   *        which isn't drawn
   */
  public record CutCells(boolean[][] drawn, IAST outline) {
  }

  /** A surface sampled at arbitrary parameter values, for placing a region boundary on it. */
  public interface SurfaceSampler {
    /** The point at the given parameters, or {@code null} when the surface has none there. */
    double[] point(double u, double v);

    /** Whether that point belongs to the region. */
    boolean inside(double[] point, double u, double v);
  }

  /** How often <code>MaxRecursion -> Automatic</code> doubles the samples of a direction. */
  private static final int AUTOMATIC_RECURSION = 2;

  /** The most samples per direction which <code>MaxRecursion -> Automatic</code> refines to. */
  private static final int AUTOMATIC_GRID_POINTS = 101;

  /** How far a surface may bulge out of its grid lines, as a share of its largest extent. */
  private static final double GRID_TOLERANCE = 0.002;

  /** About as many grid lines are examined per direction. */
  private static final int EXAMINED_LINES = 10;

  /**
   * The number of samples per parameter which <code>MaxRecursion</code> refines
   * <code>PlotPoints</code> to. The samples of a direction are doubled as long as the surface bulges
   * visibly out of the straight lines between them.
   *
   * @param samples the <code>PlotPoints</code> per parameter
   * @param u the start and the end of the first parameter
   * @param v the start and the end of the second parameter
   */
  static int[] refinedSamples(int[] samples, SurfaceSampler sampler, double[] u, double[] v,
      IExpr maxRecursion, EvalEngine engine) {
    final boolean automatic = maxRecursion.isAutomatic();
    final int levels = automatic ? AUTOMATIC_RECURSION : maxRecursion.toIntDefault(0);
    final int limit = automatic ? AUTOMATIC_GRID_POINTS : MAX_GRID_POINTS;
    int nu = samples[0];
    int nv = samples[1];
    for (int level = 0; level < levels; level++) {
      final boolean refineU = 2 * nu - 1 <= limit && bulges(sampler, u, v, nu, nv, true, engine);
      final boolean refineV = 2 * nv - 1 <= limit && bulges(sampler, u, v, nu, nv, false, engine);
      if (!refineU && !refineV) {
        break;
      }
      nu = refineU ? 2 * nu - 1 : nu;
      nv = refineV ? 2 * nv - 1 : nv;
    }
    return new int[] {nu, nv};
  }

  /**
   * Whether the surface lies away from a grid line halfway between two samples. Where it jumps, the
   * point halfway is next to one of the samples; more samples don't help there.
   */
  private static boolean bulges(SurfaceSampler sampler, double[] u, double[] v, int nu, int nv,
      boolean alongU, EvalEngine engine) {
    final int lines = alongU ? nv : nu;
    final int count = 2 * (alongU ? nu : nv) - 1;
    final double[] low = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
    final double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
    double bulge = 0.0;
    for (int line = 0; line < lines; line += Math.max(1, lines / EXAMINED_LINES)) {
      engine.checkTimeLimit();
      final double across = line / (lines - 1.0);
      double[] before = null;
      double[] halfway = null;
      for (int k = 0; k < count; k++) {
        final double along = k / (count - 1.0);
        final double[] point = sampler.point(u[0] + (alongU ? along : across) * (u[1] - u[0]),
            v[0] + (alongU ? across : along) * (v[1] - v[0]));
        if (point != null) {
          for (int c = 0; c < 3; c++) {
            low[c] = Math.min(low[c], point[c]);
            high[c] = Math.max(high[c], point[c]);
          }
        }
        if ((k & 1) == 1) {
          halfway = point;
          continue;
        }
        if (before != null && halfway != null && point != null) {
          bulge = Math.max(bulge, bulge(before, halfway, point));
        }
        before = point;
      }
    }
    final double extent =
        Math.max(high[0] - low[0], Math.max(high[1] - low[1], high[2] - low[2]));
    return bulge > GRID_TOLERANCE * extent;
  }

  /** The distance of <code>m</code> from the line through <code>a</code> and <code>b</code>. */
  private static double bulge(double[] a, double[] m, double[] b) {
    final double[] toMiddle = Vec3.subtract(m, a);
    final double[] chord = Vec3.subtract(b, a);
    final double before = Vec3.length(toMiddle);
    final double after = Vec3.length(Vec3.subtract(b, m));
    if (Math.min(before, after) < 0.1 * Math.max(before, after)) {
      return 0.0;
    }
    final double length = Vec3.length(chord);
    return length == 0.0 ? before : Vec3.length(Vec3.cross(toMiddle, chord)) / length;
  }

  /**
   * A {@link RegionEdge} that places the boundary by halving the parameters, not the coordinates.
   *
   * <p>
   * A parametric surface can fold over itself, so a straight line between two of its points is not
   * generally on the surface at all. Between two neighbouring samples the parameters, on the other
   * hand, run straight by construction, so bisecting there keeps every trial point on the surface.
   * The predicate answers yes or no and nothing else, which is why this is a bisection rather than
   * an interpolation.
   *
   * @param sampler evaluates the surface and asks the region about it
   * @param u0 the first parameter at index zero, and {@code uStep} the distance between samples
   */
  public static RegionEdge parameterEdge(SurfaceSampler sampler, double u0, double uStep, double v0,
      double vStep) {
    return (i1, j1, i2, j2) -> {
      double au = u0 + i1 * uStep;
      double av = v0 + j1 * vStep;
      double bu = u0 + i2 * uStep;
      double bv = v0 + j2 * vStep;
      double[] best = sampler.point(au, av);
      if (best == null) {
        return null;
      }
      double lo = 0.0;
      double hi = 1.0;
      for (int k = 0; k < RegionClip.CROSSING_ITERATIONS; k++) {
        double mid = (lo + hi) / 2.0;
        double mu = au + mid * (bu - au);
        double mv = av + mid * (bv - av);
        double[] point = sampler.point(mu, mv);
        if (point != null && sampler.inside(point, mu, mv)) {
          lo = mid;
          best = point;
        } else {
          hi = mid;
        }
      }
      return best;
    };
  }

  /**
   * One vertex per grid line the region boundary crosses.
   *
   * @return {@code {alongU, alongV}}, where {@code alongU[i][j]} is the vertex on the line from
   *         node {@code (i, j)} to {@code (i + 1, j)} and {@code alongV[i][j]} the one from
   *         {@code (i, j)} to {@code (i, j + 1)}, each {@code -1} where the boundary does not cross
   */
  private static int[][][] regionCrossings(GraphicsComplexBuilder builder, double[][][] unmasked,
      boolean[][] inside, double[][][] normals, IExpr[][] colors, RegionEdge edge,
      SurfaceJumps jumps, int rows, int cols) {
    int[][] alongU = new int[rows][cols];
    int[][] alongV = new int[rows][cols];
    for (int[] row : alongU) {
      java.util.Arrays.fill(row, -1);
    }
    for (int[] row : alongV) {
      java.util.Arrays.fill(row, -1);
    }
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        if (i + 1 < rows) {
          alongU[i][j] =
              crossingVertex(builder, unmasked, inside, normals, colors, edge, jumps, i, j,
                  i + 1, j);
        }
        if (j + 1 < cols) {
          alongV[i][j] =
              crossingVertex(builder, unmasked, inside, normals, colors, edge, jumps, i, j,
                  i, j + 1);
        }
      }
    }
    return new int[][][] {alongU, alongV};
  }

  /**
   * The vertex where the boundary crosses one grid line, or {@code -1}.
   *
   * <p>
   * The normal and the colour come from the sample the crossing was walked away from, so the strip
   * along the edge is lit and coloured like the surface it belongs to.
   */
  private static int crossingVertex(GraphicsComplexBuilder builder, double[][][] unmasked,
      boolean[][] inside, double[][][] normals, IExpr[][] colors, RegionEdge edge,
      SurfaceJumps jumps, int i1, int j1, int i2, int j2) {
    if (inside[i1][j1] == inside[i2][j2] || unmasked[i1][j1] == null || unmasked[i2][j2] == null) {
      return -1;
    }
    int fi = inside[i1][j1] ? i1 : i2;
    int fj = inside[i1][j1] ? j1 : j2;
    int ti = inside[i1][j1] ? i2 : i1;
    int tj = inside[i1][j1] ? j2 : j1;
    // the surface may end at a jump before it reaches the boundary
    final SurfaceJumps.OutlinePoint atJump =
        jumps == null ? null : jumps.end(unmasked[fi][fj], fi, fj, ti - fi, tj - fj);
    double[] point = atJump == null ? edge.crossing(fi, fj, ti, tj) : atJump.point();
    if (point == null) {
      return -1;
    }
    return builder.addVertex(point[0], point[1], point[2], normals == null ? null : normals[fi][fj],
        colors == null ? null : colors[fi][fj]);
  }

  /**
   * Draws the part of each straddled cell that lies inside the region.
   *
   * <p>
   * The corners that are inside and the points where the boundary meets the cell's own edges,
   * walked in the order the quads are, so the winding - and with it which face the lights see -
   * stays the same. A cell whose inside corners are diagonally opposite is crossed twice: it shows
   * one triangle at each of the two corners. A cell which a jump crosses is cut at the jump first.
   */
  private static CutCells addRegionEdgeCells(GraphicsComplexBuilder builder, double[][][] grid,
      double[][][] unmasked, boolean[][] inside, int[][] indices, int[][][] crossings,
      SurfaceJumps jumps, int rows, int cols, SurfaceJumps.Vertices atJumps, CellFaces faces) {
    final boolean[][] drawn = new boolean[rows][cols];
    // {side of the cell or -1 for the cut, lower corner i, j, first vertex, second vertex}
    final List<int[]> edges = new java.util.ArrayList<>();
    int[][] alongU = crossings[0];
    int[][] alongV = crossings[1];
    for (int i = 0; i < rows - 1; i++) {
      for (int j = 0; j < cols - 1; j++) {
        int[] ci = {i, i + 1, i + 1, i};
        int[] cj = {j, j, j + 1, j + 1};
        boolean complete = true;
        boolean mixed = false;
        for (int k = 0; k < 4; k++) {
          if (unmasked[ci[k]][cj[k]] == null) {
            complete = false;
            break;
          }
          mixed |= inside[ci[k]][cj[k]] != inside[ci[0]][cj[0]];
        }
        final boolean opened = jumps != null && jumps.opens(i, j);
        if (!complete || !mixed && !opened) {
          continue;
        }
        // the crossing on each of the four cell edges, in the order they are walked
        int[] onEdge = {alongU[i][j], alongV[i + 1][j], alongU[i][j + 1], alongV[i][j]};
        double[] edgePosition = new double[4];
        for (int k = 0; k < 4; k++) {
          edgePosition[k] = onEdge[k] < 0 ? k
              : k + fractionBetween(builder.coordinatesOf(onEdge[k]), unmasked[ci[k]][cj[k]],
                  unmasked[ci[(k + 1) % 4]][cj[(k + 1) % 4]]);
        }
        if (opened) {
          // cut at the jump first, and its sheets along the edge of the region
          final SurfaceJumps.OutlinePoint[] onSides = new SurfaceJumps.OutlinePoint[4];
          for (int k = 0; k < 4; k++) {
            if (onEdge[k] >= 0) {
              onSides[k] = SurfaceJumps.OutlinePoint.on(builder.coordinatesOf(onEdge[k]),
                  edgePosition[k], i, j, k);
            }
          }
          drawn[i][j] = jumps.drawPart(i, j, unmasked, inside, onSides, atJumps, faces, edges);
          continue;
        }
        if (inside[i][j] == inside[i + 1][j + 1] && inside[i + 1][j] == inside[i][j + 1]) {
          for (int k = 0; k < 4; k++) {
            final int before = (k + 3) % 4;
            final int corner = indices[ci[k]][cj[k]];
            if (inside[ci[k]][cj[k]] && corner >= 0 && onEdge[k] >= 0 && onEdge[before] >= 0) {
              faces.add(i, j, new int[] {corner, onEdge[k], onEdge[before]},
                  new double[] {k, edgePosition[k], edgePosition[before]});
              drawn[i][j] = true;
              edges.add(new int[] {k, i, j, corner, onEdge[k]});
              edges.add(new int[] {-1, i, j, onEdge[k], onEdge[before]});
              edges.add(new int[] {before, i, j, onEdge[before], corner});
            }
          }
          continue;
        }
        int[] polygon = new int[8];
        double[] positions = new double[8];
        int count = 0;
        boolean known = true;
        for (int k = 0; k < 4; k++) {
          int next = (k + 1) % 4;
          if (inside[ci[k]][cj[k]]) {
            known &= indices[ci[k]][cj[k]] >= 0;
            positions[count] = k;
            polygon[count++] = indices[ci[k]][cj[k]];
          }
          if (inside[ci[k]][cj[k]] != inside[ci[next]][cj[next]]) {
            known &= onEdge[k] >= 0;
            positions[count] = edgePosition[k];
            polygon[count++] = onEdge[k];
          }
        }
        if (!known || count < 3) {
          continue;
        }
        int[] face = new int[count];
        System.arraycopy(polygon, 0, face, 0, count);
        faces.add(i, j, face, positions);
        drawn[i][j] = true;
        int cutStart = -1;
        int cutEnd = -1;
        for (int k = 0; k < 4; k++) {
          int next = (k + 1) % 4;
          final boolean starts = inside[ci[k]][cj[k]];
          if (starts == inside[ci[next]][cj[next]]) {
            continue;
          }
          edges.add(new int[] {k, i, j, onEdge[k],
              starts ? indices[ci[k]][cj[k]] : indices[ci[next]][cj[next]]});
          if (starts) {
            cutStart = onEdge[k];
          } else {
            cutEnd = onEdge[k];
          }
        }
        edges.add(new int[] {-1, i, j, cutStart, cutEnd});
      }
    }
    final IASTAppendable outline = F.ListAlloc(edges.size());
    for (int[] line : edges) {
      // the cell on the other side of the cell's edge
      final int i = line[1] + (line[0] == 1 ? 1 : line[0] == 3 ? -1 : 0);
      final int j = line[2] + (line[0] == 2 ? 1 : line[0] == 0 ? -1 : 0);
      if (line[3] != line[4] && (line[0] < 0 || !isDrawn(grid, drawn, i, j))) {
        outline.append(F.List(F.ZZ(line[3]), F.ZZ(line[4])));
      }
    }
    return new CutCells(drawn, outline);
  }

  /**
   * Where the point {@code p} lies between {@code from} and {@code to}, from {@code 0} up to but
   * not including {@code 1}.
   */
  private static double fractionBetween(double[] p, double[] from, double[] to) {
    double before = Math.sqrt(squaredDistance(p, from));
    double after = Math.sqrt(squaredDistance(p, to));
    double length = before + after;
    return length > 0.0 ? Math.min(before / length, 1.0 - 1.0e-9) : 0.0;
  }

  private static double squaredDistance(double[] p, double[] q) {
    double dx = p[0] - q[0];
    double dy = p[1] - q[1];
    double dz = p[2] - q[2];
    return dx * dx + dy * dy + dz * dz;
  }

  /** Whether the cell with the lower corner {@code (i, j)} is drawn, whole or cut. */
  private static boolean isDrawn(double[][][] grid, boolean[][] cutCells, int i, int j) {
    return cellComplete(grid, i, j) || cutCells != null && i >= 0 && j >= 0 && i < cutCells.length
        && j < cutCells[0].length && cutCells[i][j];
  }

  /**
   * Mesh lines along the grid, spaced by {@link #meshStride}.
   *
   * <p>
   * The last line in each direction is always drawn, so the surface is bounded on all four sides
   * however the spacing divides the sampling.
   */
  private static void addMeshLines(GraphicsComplexBuilder builder, double[][][] grid,
      int[][] indices,
      int[][][] crossings, SurfaceJumps jumps, int rows, int cols, boolean wrapU, boolean wrapV,
      IExpr meshOption, IExpr meshStyle) {
    int strideU = meshStride(meshOption, rows);
    int strideV = meshStride(meshOption, cols);
    builder.addPrimitive(
        meshStyle != null && !meshStyle.isAutomatic() && !meshStyle.isNone() ? meshStyle
            : MESH_STYLE);

    for (int i = 0; i < rows; i++) {
      if (i % strideU != 0 && i != rows - 1) {
        continue;
      }
      final int row = i;
      addRun(builder, indices[i], crossings == null ? null : crossings[1][i], cols, wrapV,
          jumps == null ? k -> null : k -> jumps.drawnBetween(grid[row][k],
              grid[row][k + 1], row, k, 0, 1));
    }
    for (int j = 0; j < cols; j++) {
      if (j % strideV != 0 && j != cols - 1) {
        continue;
      }
      int[] column = new int[rows];
      int[] columnCrossings = crossings == null ? null : new int[rows];
      for (int i = 0; i < rows; i++) {
        column[i] = indices[i][j];
        if (columnCrossings != null) {
          columnCrossings[i] = crossings[0][i][j];
        }
      }
      final int col = j;
      addRun(builder, column, columnCrossings, rows, wrapU,
          jumps == null ? k -> null : k -> jumps.drawnBetween(grid[k][col],
              grid[k + 1][col], k, col, 1, 0));
    }
  }

  /**
   * One mesh line along a row or a column of the grid, broken wherever the surface is.
   *
   * <p>
   * {@code crossings[k]} is the vertex where the edge of a region cuts the grid line between
   * {@code k} and {@code k + 1}, or {@code -1}. Running out to it rather than stopping at the last
   * sample is what keeps the mesh from ending a cell short of a surface that was cut to the region.
   *
   * @param jumps the jump between {@code k} and {@code k + 1}, or {@code null}: the line ends there
   *        and goes on behind it
   */
  private static void addRun(GraphicsComplexBuilder builder, int[] line, int[] crossings, int count,
      boolean wrap, java.util.function.IntFunction<SurfaceJumps.Jump> jumps) {
    // the samples and a crossing at both ends
    IASTAppendable current = F.ListAlloc(count + 2);
    for (int k = 0; k <= count; k++) {
      int index = k == count ? (wrap ? line[0] : -1) : line[k];
      if (index >= 0) {
        if (current.argSize() == 0 && crossings != null && k > 0 && line[k - 1] < 0
            && crossings[k - 1] >= 0) {
          current.append(F.ZZ(crossings[k - 1]));
        }
        final SurfaceJumps.Jump jump = k > 0 && k < count && line[k - 1] >= 0 ? jumps.apply(k - 1) : null;
        if (jump != null) {
          current.append(vertex(builder, jump.before()));
          builder.addPrimitive(F.Line(current));
          current = F.ListAlloc(count - k + 2);
          current.append(vertex(builder, jump.after()));
        }
        current.append(F.ZZ(index));
      } else {
        if (crossings != null && k > 0 && line[k - 1] >= 0 && crossings[k - 1] >= 0) {
          current.append(F.ZZ(crossings[k - 1]));
        }
        if (current.argSize() >= 2) {
          builder.addPrimitive(F.Line(current));
        }
        if (current.argSize() > 0) {
          // the rest of the samples
          current = F.ListAlloc(count - k + 2);
        }
      }
      if (k == count) {
        break;
      }
    }
    if (current.argSize() >= 2) {
      builder.addPrimitive(F.Line(current));
    }
  }

  /**
   * Vertex normals, averaged from the four quads that meet at each grid point.
   *
   * <p>
   * Without these the renderer has to infer normals from the triangles, which makes a coarsely
   * sampled surface look faceted; supplying them is what lets a 20 by 20 {@code Plot3D}.
   *
   * @param jumps the jumps of the surface, {@code null} for none: the surface at the jump takes the
   *        place of the sample behind it
   */
  private static double[][][] vertexNormals(double[][][] grid, boolean wrapU, boolean wrapV,
      SurfaceJumps jumps) {
    int rows = grid.length;
    int cols = grid[0].length;
    double[][][] normals = new double[rows][cols][];

    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        double[] center = grid[i][j];
        if (center == null) {
          continue;
        }
        double[] du = difference(grid, i, j, 1, 0, rows, cols, wrapU, wrapV, jumps);
        double[] dv = difference(grid, i, j, 0, 1, rows, cols, wrapU, wrapV, jumps);
        if (du == null || dv == null) {
          continue;
        }
        // The normal is the cross product in the same order the quads are wound, so the two agree
        // by construction. Forcing it towards increasing z instead would be right for a height
        // field and wrong for anything that closes on itself: on the underside of a sphere the
        // outward normal points down, and flipping it there left those faces unlit.
        double[] n = Vec3.cross(du, dv);
        double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        if (!(length > 1e-12)) {
          continue;
        }
        normals[i][j] = new double[] {n[0] / length, n[1] / length, n[2] / length};
      }
    }
    return normals;
  }

  /** A central difference along one grid direction, falling back to a one sided one at an edge. */
  private static double[] difference(double[][][] grid, int i, int j, int di, int dj, int rows,
      int cols, boolean wrapU, boolean wrapV, SurfaceJumps jumps) {
    double[] forward = jumps == null ? null : jumps.lip(i, j, di, dj);
    if (forward == null) {
      forward = at(grid, i + di, j + dj, rows, cols, wrapU, wrapV);
    }
    double[] backward = jumps == null ? null : jumps.lip(i, j, -di, -dj);
    if (backward == null) {
      backward = at(grid, i - di, j - dj, rows, cols, wrapU, wrapV);
    }
    double[] center = grid[i][j];
    if (forward != null && backward != null) {
      return Vec3.subtract(forward, backward);
    }
    if (forward != null) {
      return Vec3.subtract(forward, center);
    }
    if (backward != null) {
      return Vec3.subtract(center, backward);
    }
    return null;
  }

  private static double[] at(double[][][] grid, int i, int j, int rows, int cols, boolean wrapU,
      boolean wrapV) {
    if (i < 0 || i >= rows) {
      if (!wrapU) {
        return null;
      }
      i = Math.floorMod(i, rows);
    }
    if (j < 0 || j >= cols) {
      if (!wrapV) {
        return null;
      }
      j = Math.floorMod(j, cols);
    }
    return grid[i][j];
  }

  /**
   * Read the iterators {@code {x, xmin, xmax}}, {@code {y, ...}}, {@code {z, ...}} at positions 2
   * to 4 of {@code ast}, whose shape has already been checked, into {@code vars}, {@code min} and
   * {@code max}.
   *
   * @return {@code false} after printing {@code pllim} for a range that is not finite and
   *         increasing
   */
  static boolean readBox(IAST ast, ISymbol caller, ISymbol[] vars, double[] min, double[] max,
      EvalEngine engine) {
    for (int i = 0; i < 3; i++) {
      IAST range = (IAST) ast.get(i + 2);
      vars[i] = (ISymbol) range.arg1();
      min[i] = range.arg2().evalfNaN();
      max[i] = range.arg3().evalfNaN();
      if (!Double.isFinite(min[i]) || !Double.isFinite(max[i]) || max[i] <= min[i]) {
        Errors.printMessage(caller, "pllim", F.list(range), engine);
        return false;
      }
    }
    return true;
  }

  /**
   * The {@code Graphics3D} of a surface or curve plot: its {@code PlotRange}, {@code BoxRatios}
   * measured from the content, axes and the plot lighting.
   */
  static IExpr surfaceGraphics3D(IAST graphicsList, IAST originalAST, int argSize,
      IExpr[] options) {
    return surfaceGraphics3D(graphicsList, originalAST, argSize, options, null);
  }

  /**
   * The same, for a plot whose automatic range can leave out a part of the surfaces.
   *
   * @param visible the range of the samples, or <code>null</code> if everything is shown
   */
  static IExpr surfaceGraphics3D(IAST graphicsList, IAST originalAST, int argSize, IExpr[] options,
      VisibleRange visible) {
    final boolean cut = visible != null && visible.isCut();
    final IExpr boxRatios = cut && options[X_BOX_RATIOS] == S.Automatic //
        ? proportionsOf(visible.box())
        : automaticBoxRatios(options[X_BOX_RATIOS], graphicsList);
    IExpr result = graphics3D(graphicsList, originalAST, argSize,
        new IExpr[] {F.Rule(S.PlotRange, options[X_PLOT_RANGE]), F.Rule(S.BoxRatios, boxRatios),
            F.Rule(S.Axes, S.True), F.Rule(S.Lighting, plotLighting(graphicsList, options)),
            cut ? F.Rule(S.PlotRangePadding, S.Automatic) : null});
    if (cut) {
      result = withOption(result, S.PlotRange, range -> visible.plotRange());
      // a range in numbers has no padding of its own
      return withOption(result, S.PlotRangePadding, padding -> padding == S.Automatic //
          ? F.unaryAST1(S.Scaled, F.num(PlotRangePaddingSpec.AUTOMATIC_FRACTION))
          : F.NIL);
    }
    return withSymmetricPlotRange(result);
  }

  /**
   * The graphic with a single number <code>PlotRange -&gt; r</code> written out as the box it
   * stands for, <code>{{-r, r}, {-r, r}, {-r, r}}</code>, and a bare pair
   * <code>PlotRange -&gt; {min, max}</code> as that range for each of the three axes. The numbers
   * keep the form they were given in.
   *
   * @param graphic a <code>Graphics3D</code>, possibly inside <code>Legended</code>
   */
  private static IExpr withSymmetricPlotRange(IExpr graphic) {
    return withOption(graphic, S.PlotRange, Plot3DTools::symmetricPlotRange);
  }

  /** The box a number or a bare pair stands for, {@link F#NIL} for any other plot range. */
  private static @AllowNIL IExpr symmetricPlotRange(IExpr plotRange) {
    IExpr side = F.NIL;
    if (plotRange.isReal()) {
      IReal r = ((IReal) plotRange).abs();
      if (Double.isFinite(r.evalf()) && !r.isZero()) {
        side = F.List(r.negate(), r);
      }
    } else if (plotRange.isList2() && !plotRange.first().isList()
        && !plotRange.second().isList()) {
      side = plotRange;
    }
    return side.isPresent() ? F.List(side, side, side) : F.NIL;
  }

  /**
   * The graphic with a single number <code>PlotRange -&gt; r</code> written out as
   * <code>{xRange, yRange, {-r, r}}</code>: the range of the values plotted over the plane.
   *
   * @param graphic a <code>Graphics3D</code>, possibly inside <code>Legended</code>
   */
  static IExpr withVerticalPlotRange(IExpr graphic, IExpr xRange, IExpr yRange) {
    return withOption(graphic, S.PlotRange,
        plotRange -> verticalPlotRange(plotRange, xRange, yRange));
  }

  /** The box a number stands for, {@link F#NIL} for any other plot range. */
  private static @AllowNIL IExpr verticalPlotRange(IExpr plotRange, IExpr xRange, IExpr yRange) {
    double r = plotRange.isList() ? Double.NaN : Math.abs(plotRange.evalfNaN());
    return Double.isFinite(r) && r > 0.0
        ? F.List(xRange, yRange, F.List(F.num(-r), F.num(r)))
        : F.NIL;
  }

  /**
   * The graphic with another value of an option it has.
   *
   * @param graphic a <code>Graphics3D</code>, possibly inside <code>Legended</code>
   * @param newValue the new value for the current one, or {@link F#NIL} to keep it
   */
  private static IExpr withOption(IExpr graphic, IBuiltInSymbol name,
      UnaryOperator<IExpr> newValue) {
    if (graphic.isAST(S.Legended) && graphic.argSize() >= 1) {
      IExpr inner = withOption(graphic.first(), name, newValue);
      return inner == graphic.first() ? graphic : ((IAST) graphic).setAtCopy(1, inner);
    }
    if (!graphic.isAST(S.Graphics3D)) {
      return graphic;
    }
    IAST g = (IAST) graphic;
    for (int i = 2; i < g.size(); i++) {
      IExpr option = g.get(i);
      if (option.isRuleAST() && option.first() == name) {
        IExpr value = newValue.apply(option.second());
        return value.isPresent() ? g.setAtCopy(i, F.Rule(name, value)) : graphic;
      }
    }
    return graphic;
  }

  /**
   * The default options of a plot over the box from <code>min</code> to <code>max</code>: that box
   * as <code>PlotRange</code>, <code>BoxRatios -> {1, 1, 1}</code>, <code>Axes -> True</code> and
   * the <code>Lighting</code>.
   *
   * @param lighting {@link F#NIL} for a plot without that option
   */
  static IExpr[] cubeDefaults(double[] min, double[] max, IExpr lighting) {
    IExpr plotRange =
        F.Rule(S.PlotRange, F.List(F.List(F.num(min[0]), F.num(max[0])),
            F.List(F.num(min[1]), F.num(max[1])), F.List(F.num(min[2]), F.num(max[2]))));
    IExpr boxRatios = F.Rule(S.BoxRatios, F.List(F.C1, F.C1, F.C1));
    IExpr axes = F.Rule(S.Axes, S.True);
    return lighting.isPresent()
        ? new IExpr[] {plotRange, boxRatios, axes, F.Rule(S.Lighting, lighting)}
        : new IExpr[] {plotRange, boxRatios, axes};
  }

  /**
   * Assemble the {@code Graphics3D} a plot returns.
   *
   * <p>
   * Options the user gave are copied on first, so that {@code PlotRange -> {0, 1}} beats the
   * default the plot would otherwise supply; the reader of an option list takes the first rule it
   * finds for a name.
   */
  public static IExpr graphics3D(IExpr content, IAST originalAST, int argSize, IExpr[] defaults) {
    return graphics3D(content, originalAST, argSize, defaults, true);
  }

  /**
   * The same, for a plot that has already read the wrapper on its first argument.
   *
   * <p>
   * Every three dimensional plot ends here, so this is the one place a {@code Tooltip} written
   * around a whole surface or dataset needs to be understood - a plot that gives no thought to
   * wrappers still supports one at that level. A plot which distributes the label over its own
   * curves has to say so, or the label it put on each would be overridden by the one put around
   * them all.
   *
   * @param applyArgumentWrapper whether to read a display wrapper off {@code originalAST}'s first
   *        argument and label the primitives with it
   */
  public static IExpr graphics3D(IExpr content, IAST originalAST, int argSize, IExpr[] defaults,
      boolean applyArgumentWrapper) {
    return graphics3D(content, originalAST, argSize, defaults, applyArgumentWrapper, null);
  }

  /**
   * The same, for a plot that can say what its axes are called.
   *
   * @param autoAxesLabels the three names {@code AxesLabel -> Automatic} resolves to, any of them
   *        {@link F#NIL} to leave that axis unlabelled, or {@code null} for a plot that cannot say
   */
  public static IExpr graphics3D(IExpr content, IAST originalAST, int argSize, IExpr[] defaults,
      boolean applyArgumentWrapper, IExpr[] autoAxesLabels) {
    IASTAppendable result = F.ast(S.Graphics3D, 4 + (defaults == null ? 0 : defaults.length));
    if (content.isList() && content.argSize() == 1 && isSurface(content.first())) {
      // one surface is its GraphicsComplex, as Mathematica writes it, so First(Plot3D(...)) is the
      // complex itself and can be moved or rotated into another scene; several stay a list
      content = content.first();
    }
    if (applyArgumentWrapper && originalAST != null && originalAST.size() > 1) {
      content = PlotWrapper.of(originalAST.arg1()).wrapTooltip(content);
    }
    result.append(content);
    forwardOptions(result, originalAST, argSize, autoAxesLabels);
    if (defaults != null) {
      for (IExpr rule : defaults) {
        if (rule != null && rule.isRuleAST() && !hasOption(result, ((IAST) rule).arg1())) {
          result.append(rule);
        }
      }
    }
    return legended(result, originalAST, argSize);
  }

  /** A surface's {@code GraphicsComplex}, bare or inside a {@code Tooltip} or {@code Style}. */
  private static boolean isSurface(IExpr expr) {
    if (expr.isAST(S.GraphicsComplex)) {
      return true;
    }
    return (expr.isAST(S.Tooltip) || expr.isAST(S.Style) || expr.isAST(S.Annotation))
        && expr.argSize() >= 1 && expr.first().isAST(S.GraphicsComplex);
  }

  /**
   * Wraps the graphic in {@code Legended} when the call asked for a legend.
   *
   * <p>
   * This is the shape returned, and both renderers already read it: the scene builder takes the
   * legend out of the wrapper and the graphic out from under it, so the picture is the same either
   * way and the legend text travels with it.
   *
   * <p>
   * The option is read from the original call rather than from the parsed option array because
   * every plot passes through here, and what decides the wrapper is whether the user wrote the
   * option at all.
   */
  private static IExpr legended(IExpr graphic, IAST originalAST, int argSize) {
    if (originalAST == null) {
      return graphic;
    }
    for (IExpr rule : givenOptions(originalAST, argSize)) {
      if (rule.first() == S.PlotLegends) {
        IExpr legends = rule.second();
        if (!legends.isNone()) {
          return F.Legended(graphic, legends);
        }
      }
    }
    return graphic;
  }

  /**
   * Runs an {@code EvaluationMonitor} once, at a point where the plotted function was sampled.
   *
   * <p>
   * The option is written with {@code :>} so the expression arrives unevaluated and can count the
   * samples, which is what it is nearly always used for.
   */
  public static void monitor(IExpr evaluationMonitor, EvalEngine engine) {
    if (evaluationMonitor != null && evaluationMonitor.isPresent() && !evaluationMonitor.isNone()) {
      engine.evaluate(evaluationMonitor);
    }
  }

  /**
   * Copy the {@code Graphics3D} options out of the original call.
   *
   * <p>
   * Only the ones the renderer understands are copied. Passing everything through would put a plot
   * option such as {@code PlotPoints} into the graphic, where a later reader would find a rule it
   * has no meaning for.
   */
  private static void forwardOptions(IASTAppendable result, IAST originalAST, int argSize,
      IExpr[] autoAxesLabels) {
    if (originalAST == null) {
      return;
    }
    for (IExpr rule : givenOptions(originalAST, argSize)) {
      IExpr key = rule.first();
      if (isGraphics3DOption(key)) {
        result.append(resolveAxesLabel(key, (IAST) rule, autoAxesLabels));
      }
    }
  }

  /** The rules after the first <code>argSize</code> arguments of a call, also those in lists. */
  private static IAST givenOptions(IAST call, int argSize) {
    final IASTAppendable rules = F.ListAlloc(call.argSize());
    for (int i = argSize + 1; i <= call.argSize(); i++) {
      final IExpr arg = call.get(i);
      if (arg.isRuleAST()) {
        rules.append(arg);
      } else if (arg.isListOfRules(true)) {
        rules.appendArgs((IAST) arg);
      }
    }
    return rules;
  }

  /**
   * {@code AxesLabel -> Automatic} as the names the plot actually used.
   *
   * <p>
   * This has to happen while the user's rules are being copied rather than through the defaults
   * array: a rule the user wrote is copied first, and {@link #hasOption} then refuses any default
   * for the same name, so a resolved label appended later would never be reached.
   *
   * <p>
   * Reading the option array instead would be wrong for a subtler reason - {@code base3D()}
   * registers {@code AxesLabel} with a default of {@code Automatic}, so every three dimensional
   * plot would look like it had asked for labels and every one of them would get them. Only a rule
   * the caller actually wrote passes through here.
   */
  private static IExpr resolveAxesLabel(IExpr key, IAST rule, IExpr[] autoAxesLabels) {
    if (key != S.AxesLabel || autoAxesLabels == null || !rule.arg2().isAutomatic()) {
      return rule;
    }
    IASTAppendable labels = F.ListAlloc(3);
    for (int axis = 0; axis < 3; axis++) {
      IExpr label = axis < autoAxesLabels.length ? autoAxesLabels[axis] : F.NIL;
      // None leaves that axis alone, which is what an unnamable one needs
      labels.append(label != null && label.isPresent() ? label : S.None);
    }
    return F.Rule(S.AxesLabel, labels);
  }

  private static boolean hasOption(IAST ast, IExpr name) {
    for (int i = 2; i <= ast.argSize(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST() && ((IAST) arg).arg1() == name) {
        return true;
      }
    }
    return false;
  }

  /** The options a {@code Graphics3D} carries, as opposed to the ones a plot consumes itself. */
  private static boolean isGraphics3DOption(IExpr key) {
    return key == S.Axes || key == S.AxesLabel || key == S.AxesEdge || key == S.AxesStyle
        || key == S.Background || key == S.Boxed || key == S.BoxStyle || key == S.BoxRatios
        || key == S.FaceGrids || key == S.ImageSize || key == S.Lighting || key == S.PlotLabel
        || key == S.PlotRange || key == S.PlotRangePadding || key == S.Ticks || key == S.TicksStyle
        || key == S.LabelStyle || key == S.ViewPoint || key == S.ViewVertical || key == S.ViewAngle
        || key == S.ViewCenter || key == S.ViewProjection || key == S.ViewRange
        || key == S.SphericalRegion || key == S.ScalingFunctions || key == S.IntervalMarkers
        || key == S.IntervalMarkersStyle;
  }
}
