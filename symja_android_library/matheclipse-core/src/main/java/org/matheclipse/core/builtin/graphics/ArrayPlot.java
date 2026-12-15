package org.matheclipse.core.builtin.graphics;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Functions for generating Array Plots.
 * <p>
 * Example: <code>ArrayPlot[RandomReal[1, {10, 10}]]</code> <code>ArrayPlot[{{1, 0}, {0, 1}}]</code>
 * <code>ArrayPlot[{{Red, Blue}, {Green, Yellow}}]</code>
 */
public class ArrayPlot extends ListPlot {

  /**
   * The data is drawn as one field rather than point by point, so no wrapper is read here; the
   * label goes over the whole picture instead.
   */
  @Override
  protected boolean readsArgumentWrapper() {
    return false;
  }

  // CPD-OFF matrix plots share the preamble, the cell colouring differs
  public ArrayPlot() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    // the shape tests below read the data through any display wrapper; `wrappedAST` keeps the
    // wrapper, so the label can still be put over the finished picture
    final IAST wrappedAST = ast;
    ast = PlotWrapper.stripFirstArgument(ast);
    if (argSize < 1) {
      return F.NIL;
    }

    IExpr dataArg = GraphicsOptions.matrixPlotData(ast.arg1(), originalAST, engine);
    if (dataArg.isNIL()) {
      return F.NIL;
    }

    // the options without the array, which the search for a rule would otherwise walk through
    final IAST optionRules = originalAST == null ? null : originalAST.rest();
    // PlotRange -> {amin, amax} or amax is the range of values the colours span, not a range of
    // coordinates: the picture still shows every cell
    final double[] valueRange =
        valueRange(GraphicsOptions.optionValue(optionRules, S.PlotRange, S.Automatic));
    if (valueRange != null) {
      options[GraphicsOptions.X_PLOTRANGE] = S.All;
    }
    final IExpr clippingStyle =
        GraphicsOptions.optionValue(optionRules, S.ClippingStyle, S.Automatic);
    final boolean clipsToBackground = clippingStyle.isAutomatic() || clippingStyle.isNone()
        || clippingStyle.isFalse();

    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);

    GraphicsOptions.MatrixPlotOptions matrixOptions =
        GraphicsOptions.readMatrixPlotOptions(originalAST);

    IAST list = (IAST) dataArg;
    int rows = list.argSize();
    if (rows == 0)
      return F.NIL;

    // Determine dimensions
    int cols = 0;
    // CPD-ON
    boolean hasSubLists = false;
    for (IExpr row : list) {
      if (row.isList()) {
        hasSubLists = true;
        cols = Math.max(cols, ((IAST) row).argSize());
      }
    }

    // Handle 1D list as 1xN array
    if (!hasSubLists) {
      cols = rows;
      rows = 1;
      // Wrap for consistent processing
      list = F.List(list);
    }

    if (cols == 0)
      return F.NIL;

    // First pass: Determine range for numeric scaling
    double min = Double.MAX_VALUE;
    double max = -Double.MAX_VALUE;

    // Store data in a mixed array since it might be Numbers or Colors
    IExpr[][] grid = new IExpr[rows][cols];

    for (int r = 0; r < rows; r++) {
      IExpr rowExpr = list.get(r + 1);
      if (rowExpr.isList()) {
        IAST rowAst = (IAST) rowExpr;
        // argSize(), not size(): the loop indexes get(c + 1), so a row shorter than the widest
        // one would otherwise read one position past its last argument. The cells a ragged row
        // leaves unset stay null and are skipped when drawing - transparent, rather than the
        // default value of the array.
        for (int c = 0; c < Math.min(cols, rowAst.argSize()); c++) {
          IExpr val = rowAst.get(c + 1);
          grid[r][c] = val;
          if (isChannelCell(val)) {
            // the channels of an {r, g, b} cell are values of the array's scale
            for (IExpr channel : (IAST) val) {
              double d = channel.evalf();
              if (Double.isFinite(d)) {
                min = Math.min(min, d);
                max = Math.max(max, d);
              }
            }
            continue;
          }

          // Check for numeric
          try {
            double d = val.evalf();
            if (Double.isFinite(d)) {
              if (d < min)
                min = d;
              if (d > max)
                max = d;
            }
          } catch (Exception e) {
            // Not a number, likely a color or missing
          }
        }
      }
    }

    IASTAppendable primitives = F.ListAlloc();
    // one raster rather than one rectangle per cell
    // the value the grey scale reaches black at: the largest magnitude, whatever its sign
    final double greyLimit = Math.max(Math.abs(min), Math.abs(max));
    final boolean scaling = matrixOptions.colorFunctionScaling;
    // A ColorFunction is a scale over the range of the data. The default grey scale is a
    // different one - see greyColor - so the two are separate objects rather than one function
    // reached through two sets of arithmetic.
    PlotColorFunction colorMap = PlotColorFunction
        .of(PlotColorFunction.Family.ARRAY, matrixOptions.colorFunction, F.booleSymbol(scaling),
            S.ArrayPlot, engine)
        .range(1, valueRange != null ? valueRange[0] : min,
            valueRange != null ? valueRange[1] : max)
        .sink(PlotColorFunction.Sink.FLAT)
        .fallback(t -> greyColor(t, greyLimit, scaling)).build();
    // compiled once for the whole array: the rules are matched like Replace, once per cell
    GraphicsOptions.ColorRuleTable colorRules =
        GraphicsOptions.colorRules(matrixOptions.colorRules, engine);
    // an array of plain numbers on the default grey scale keeps its values in the raster
    final boolean greyScale = colorMap == null && colorRules == null && scaling;
    final IExpr[][] levels;
    if (!greyScale) {
      levels = null;
    } else if (valueRange == null) {
      levels = greyLevels(grid, rows, cols);
    } else {
      levels =
          rangeLevels(grid, rows, cols, valueRange, clipsToBackground ? null : clippingStyle);
    }
    IExpr[][] cells = levels != null ? levels : new IExpr[rows][cols];

    // Draw cells
    // Coordinate System:
    // Matrix index (r, c) (0-based)
    // r=0 is TOP row. r=rows-1 is BOTTOM row.
    // x range: c to c+1
    // y range: rows-1-r to rows-r

    for (int r = 0; levels == null && r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        IExpr val = grid[r][c];
        if (val == null || val == S.None || val.isAST(S.Missing))
          continue;

        IExpr color = F.NIL;

        // 1. Check if explicit color
        if (GraphicsOptions.isBasicColor(val)) {
          color = val;
        } else if (isChannelCell(val)) {
          color = channelColor((IAST) val, valueRange, greyLimit, scaling);
        } else {
          // 2. Numeric Mapping
          try {
            double d = val.evalf();
            if (valueRange != null && Double.isFinite(d)
                && (d < valueRange[0] || d > valueRange[1])) {
              // outside the range of values: the background, or the colour asked for
              color = clipsToBackground ? F.NIL : clippingColor(clippingStyle, d > valueRange[1]);
            } else if (Double.isFinite(d)) {
              if (colorMap != null) {
                color = colorMap.color(d);
              } else if (valueRange != null) {
                color = greyColor(scaling ? d - valueRange[0] : d,
                    valueRange[1] - valueRange[0], scaling);
              } else {
                color = greyColor(d, greyLimit, scaling);
              }
            }
          } catch (Exception e) {
          }
        }

        // an explicit rule for this value takes precedence over the colour scale
        IExpr ruleColor = colorRules == null ? null : colorRules.color(val);
        if (ruleColor != null) {
          color = ruleColor;
        }
        if (color.isPresent()) {
          // row 0 of the array is drawn at the top, which is the order rasterTopFirst expects
          cells[r][c] = color;
        }
      }
    }
    final int before = primitives.argSize();
    IExpr frameTicksOpt = GraphicsOptions.finishMatrixRaster(primitives, cells, rows, cols,
        matrixOptions.mesh, graphicsOptions, originalAST, S.None);
    // finishMatrixRaster appends the raster and, if there is a mesh, its lines
    if (primitives.argSize() > before + 1
        && GraphicsOptions.optionValue(originalAST, S.Frame, F.NIL).isNIL()) {
      // the mesh outlines the cells and replaces the frame
      graphicsOptions.setFrame(S.False);
      graphicsOptions.addOption(F.Rule(S.Frame, S.False));
    }
    if (levels != null) {
      // the scale of the values as the third argument: 0 is white, the largest magnitude black
      IAST raster = (IAST) primitives.arg1();
      primitives.set(1, F.ternaryAST3(S.Raster, raster.arg1(), raster.arg2(),
          valueRange != null ? F.list(F.C0, F.C1) : F.list(F.C0, greyLimitExpr(grid, greyLimit))));
    }
    if (!(frameTicksOpt.isAutomatic() || frameTicksOpt.isTrue())
        && graphicsOptions.frameTicks().isNone()
        && options[GraphicsOptions.X_FRAMETICKS].isNone()) {
      // Default FrameTicks -> None for ArrayPlot
      // Ensure options reflect this so SVG doesn't draw default ticks
      graphicsOptions.setFrameTicks(S.None);
    }

    // the raster alone is the content itself, so that First(ArrayPlot(...)) is the Raster
    IExpr graphics = createGraphicsFunction(
        primitives.argSize() == 1 && primitives.arg1().isAST() ? (IAST) primitives.arg1()
            : primitives,
        graphicsOptions, wrappedAST);
    // a range of values is no range of coordinates: the picture keeps no PlotRange option
    return valueRange != null ? withoutPlotRange(graphics) : graphics;
  }

  /** <code>Graphics(...)</code> without its <code>PlotRange</code> option. */
  private static IExpr withoutPlotRange(IExpr graphics) {
    if (!graphics.isAST(S.Graphics)) {
      return graphics;
    }
    return ((IAST) graphics)
        .removeIf(option -> option.isRuleAST() && option.first() == S.PlotRange);
  }

  /**
   * The cells of an array of numbers as positions on the default grey scale: the largest
   * magnitude less the magnitude of the cell, so that a raster with the range
   * <code>{0, largest magnitude}</code> draws 0 white and the largest magnitude black. Exact
   * numbers stay exact.
   *
   * @return {@code null} if a cell is missing, a colour or not a real number
   */
  private static IExpr[][] greyLevels(IExpr[][] grid, int rows, int cols) {
    double[][] values = numericCells(grid, rows, cols);
    if (values == null) {
      return null;
    }
    double greyLimit = 0.0;
    for (double[] row : values) {
      for (double d : row) {
        greyLimit = Math.max(greyLimit, Math.abs(d));
      }
    }
    IExpr limit = greyLimitExpr(grid, greyLimit);
    IExpr[][] levels = new IExpr[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        IExpr val = grid[r][c];
        if (greyLimit == 0.0) {
          levels[r][c] = F.C1;
        } else if (limit.isRational() && val.isRational()) {
          levels[r][c] = ((IRational) limit).subtract(((IRational) val).abs());
        } else {
          levels[r][c] = F.num(greyLimit - Math.abs(val.evalf()));
        }
      }
    }
    return levels;
  }

  /**
   * The range of values of <code>PlotRange -> {amin, amax}</code> or <code>PlotRange -> amax</code>
   * (from 0); <code>null</code> for any other setting, which is a range of coordinates or
   * automatic.
   */
  static double[] valueRange(IExpr plotRange) {
    double lo;
    double hi;
    if (plotRange.isReal()) {
      lo = 0.0;
      hi = plotRange.evalf();
    } else if (plotRange.isList2() && plotRange.first().isReal() && plotRange.second().isReal()) {
      lo = plotRange.first().evalf();
      hi = plotRange.second().evalf();
    } else {
      return null;
    }
    return Double.isFinite(lo) && Double.isFinite(hi) && lo < hi ? new double[] {lo, hi} : null;
  }

  /**
   * The cells of an array of numbers as opaque grey <code>{g, g, g, 1.}</code> over an explicit
   * range of values: white at its minimum, black at its maximum. A cell outside the range is
   * transparent, <code>{1., 1., 1., 0.}</code>, so that the background shows, or has the colour
   * <code>ClippingStyle</code> gives it.
   *
   * @param clippingStyle the colours of the cells below and above the range, {@code null} for the
   *        background
   * @return {@code null} if a cell is missing, a colour or not a real number
   */
  private static IExpr[][] rangeLevels(IExpr[][] grid, int rows, int cols, double[] range,
      IExpr clippingStyle) {
    double[][] values = numericCells(grid, rows, cols);
    if (values == null) {
      return null;
    }
    IExpr[][] levels = new IExpr[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        double d = values[r][c];
        if (d < range[0] || d > range[1]) {
          levels[r][c] = clippingStyle == null ? TRANSPARENT
              : opaque(GraphicsOptions.rasterPixel(clippingColor(clippingStyle, d > range[1])));
        } else {
          IExpr g = F.num((range[1] - d) / (range[1] - range[0]));
          levels[r][c] = F.List(g, g, g, F.num(1.0));
        }
      }
    }
    return levels;
  }

  /**
   * The cells as machine numbers.
   *
   * @return {@code null} if a cell is missing, a colour or not a real number
   */
  private static double[][] numericCells(IExpr[][] grid, int rows, int cols) {
    double[][] values = new double[rows][cols];
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        IExpr val = grid[r][c];
        if (val == null || GraphicsOptions.isBasicColor(val)) {
          return null;
        }
        values[r][c] = val.evalfNaN();
        if (!Double.isFinite(values[r][c])) {
          return null;
        }
      }
    }
    return values;
  }

  /** A cell which lets the background show. */
  private static final IExpr TRANSPARENT = F.List(F.num(1.0), F.num(1.0), F.num(1.0), F.num(0.0));

  /** The red, green, blue and opacity of a raster cell; opaque if it has no opacity. */
  private static IExpr opaque(IExpr pixel) {
    if (pixel.isList() && pixel.argSize() == 3) {
      return ((IAST) pixel).appendClone(F.num(1.0));
    }
    return pixel;
  }

  /**
   * The colour of a cell outside the range of values: <code>ClippingStyle -> {below, above}</code>
   * or one colour for both.
   */
  private static IExpr clippingColor(IExpr clippingStyle, boolean above) {
    if (clippingStyle.isList2()) {
      return above ? clippingStyle.second() : clippingStyle.first();
    }
    return clippingStyle;
  }

  /**
   * The largest magnitude of the array as the cell it comes from has it: exact for a rational
   * cell, otherwise a machine number. 1 when every cell is 0.
   */
  private static IExpr greyLimitExpr(IExpr[][] grid, double greyLimit) {
    if (greyLimit == 0.0) {
      return F.C1;
    }
    for (IExpr[] row : grid) {
      for (IExpr val : row) {
        if (val != null && val.isRational() && Math.abs(val.evalfNaN()) == greyLimit) {
          return ((IRational) val).abs();
        }
      }
    }
    return F.num(greyLimit);
  }

  /** Test if a cell is a list of three real numbers, the channels of an RGB color. */
  private static boolean isChannelCell(IExpr val) {
    return val.isList() && val.argSize() == 3 && ((IAST) val).forAll(IExpr::isReal);
  }

  /**
   * The colour of an <code>{r, g, b}</code> cell: every channel is shaded on the grey scale of the
   * array, so a larger channel value is darker, like the grey level of a single number. With a
   * range of values a channel is a position in that range, a channel outside it is clamped to its
   * ends.
   *
   * @param valueRange the range of values of <code>PlotRange</code>, or <code>null</code>
   */
  private static IExpr channelColor(IAST channels, double[] valueRange, double greyLimit,
      boolean scaling) {
    double[] rgb = new double[3];
    for (int i = 0; i < 3; i++) {
      double d = channels.get(i + 1).evalf();
      final IExpr grey;
      if (valueRange != null) {
        d = Math.min(Math.max(d, valueRange[0]), valueRange[1]);
        grey = greyColor(scaling ? d - valueRange[0] : d, valueRange[1] - valueRange[0], scaling);
      } else {
        grey = greyColor(d, greyLimit, scaling);
      }
      rgb[i] = grey.first().evalf();
    }
    return F.RGBColor(rgb[0], rgb[1], rgb[2]);
  }

  /**
   * The scale {@code ArrayPlot} paints with when no {@code ColorFunction} was given.
   *
   * <p>
   * It runs from white at zero to black at the largest magnitude, rather than from white at the
   * smallest value: {@code ArrayPlot({{1, 2, 3}})} is three greys with no white among them, and
   * {@code ArrayPlot({{-1, 0, 1}})} paints -1 and 1 alike because the sign is ignored. That is the
   * reference behaviour, and it belongs to this scale alone - a {@code ColorFunction} is given the
   * usual scale over the whole range of the data.
   *
   * <p>
   * The clamp lives here too. An unscaled value is a position on this scale and positions outside
   * it are the ends of it, which is why {@code ColorFunctionScaling -> False} still paints 3 black.
   * A caller's own function gets its value as it stands.
   *
   * @param value the cell, raw when scaling is off and already a position on the scale when it is
   */
  private static IExpr greyColor(double value, double greyLimit, boolean scaling) {
    double t = value;
    if (scaling) {
      t = greyLimit == 0.0 ? 0.0 : Math.abs(value) / greyLimit;
    }
    t = t < 0.0 ? 0.0 : t > 1.0 ? 1.0 : t;
    return F.GrayLevel(1.0 - t);
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {

    IExpr[] defaults = GraphicsOptions.listPlotDefaultOptionValues(false, false);
    // charts and rasters draw their own extent, so the reference rendering does not clip
    defaults[GraphicsOptions.X_PLOTRANGECLIPPING] = S.False;

    // ArrayPlot Defaults
    defaults[GraphicsOptions.X_FRAME] = S.True;
    defaults[GraphicsOptions.X_AXES] = S.False;
    defaults[GraphicsOptions.X_ASPECTRATIO] = S.Automatic;
    defaults[GraphicsOptions.X_FRAMETICKS] = S.None;

    GraphicsOptions.OptionSet optionSet = GraphicsOptions.rasterExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(), defaults));
    // read from the call by its name
    optionSet.add(S.Automatic, S.ClippingStyle);
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }
}
