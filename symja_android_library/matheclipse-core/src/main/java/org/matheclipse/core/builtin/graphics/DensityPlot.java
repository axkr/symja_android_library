package org.matheclipse.core.builtin.graphics;

import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.RegionClip;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Functions for generating 2D density plots.
 * <p>
 * Example: <code>DensityPlot[Sin[x] * Cos[y], {x, -2, 2}, {y, -2, 2}]</code>
 */
public class DensityPlot extends ListPlot {

  /**
   * The data is drawn as one field rather than point by point, so no wrapper is read here; the
   * label goes over the whole picture instead.
   */
  @Override
  protected boolean readsArgumentWrapper() {
    return false;
  }

  // "Sunset" color map control points (RGB)
  private static final double[][] COLOR_MAP = {{0.10, 0.05, 0.30}, // Dark Indigo
      {0.35, 0.10, 0.55}, // Purple
      {0.75, 0.15, 0.45}, // Red-Magenta
      {0.95, 0.55, 0.15}, // Orange
      {0.98, 0.90, 0.60} // Pale Yellow
  };

  public DensityPlot() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (PlotEndpoints.degenerate(S.DensityPlot, ast, 2, 3, false, engine)) {
      return F.NIL;
    }
    // the shape tests below read the data through any display wrapper; `wrappedAST` keeps the
    // wrapper, so the label can still be put over the finished picture
    final IAST wrappedAST = ast;
    ast = PlotWrapper.stripFirstArgument(ast);
    if (argSize < 3) {
      return F.NIL;
    }

    // 1. Initialize Options
    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);

    // Increase default resolution to 50 for smoother gradients
    // the options array holds resolved values, not the rules the caller wrote,
    // so the option rules are read back off the original call
    int plotPoints =
        GraphicsOptions.optionValue(originalAST, S.PlotPoints, F.ZZ(50)).toIntDefault(50);
    GraphicsOptions.MatrixPlotOptions matrixOptions =
        GraphicsOptions.readMatrixPlotOptions(originalAST);
    boolean colorFunctionScaling = matrixOptions.colorFunctionScaling;
    IExpr colorFunctionOpt = matrixOptions.colorFunction;
    IExpr meshOpt = matrixOptions.mesh;

    IExpr function = ast.arg1();
    IExpr xIter = ast.arg2();
    IExpr yIter = ast.arg3();



    // 2. Parse Ranges
    double[] xRange = parseRange(xIter, engine);
    if (xRange == null || !xIter.isList() || !xIter.first().isSymbol()) {
      // Range specification `1` is not of the form {x, xmin, xmax}.
      return Errors.printMessage(S.DensityPlot, "pllim", F.list(xIter), engine);
    }
    double[] yRange = parseRange(yIter, engine);
    if (yRange == null || !yIter.isList() || !yIter.first().isSymbol()) {
      // Range specification `1` is not of the form {x, xmin, xmax}.
      // CPD-OFF contour and density plots sample their own grids
      return Errors.printMessage(S.DensityPlot, "pllim", F.list(yIter), engine);
    }


    graphicsOptions.setBoundingBox(new double[] {xRange[0], xRange[1], yRange[0], yRange[1]});

    ISymbol xVar = (ISymbol) ((IAST) xIter).arg1();
    ISymbol yVar = (ISymbol) ((IAST) yIter).arg1();
    // CPD-ON

    RegionFunctionFilter region = RegionFunctionFilter.of(
        GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic), engine);
    IExpr boundaryStyle = GraphicsOptions.optionValue(originalAST, S.BoundaryStyle, S.Automatic);

    // 3. Generate Grid
    // CPD-OFF contour and density plots sample their own grids
    int gridX = plotPoints;
    int gridY = plotPoints;
    double[][] zGrid = new double[gridX + 1][gridY + 1];
    double stepX = (xRange[1] - xRange[0]) / gridX;
    double stepY = (yRange[1] - yRange[0]) / gridY;

    double minZ = Double.MAX_VALUE;
    double maxZ = -Double.MAX_VALUE;
    boolean[][] defined = new boolean[gridX + 1][gridY + 1];

    for (int i = 0; i <= gridX; i++) {
      double xVal = xRange[0] + i * stepX;
      for (int j = 0; j <= gridY; j++) {
        double yVal = yRange[0] + j * stepY;

        IExpr valExpr =
            F.subst(function, F.List(F.Rule(xVar, F.num(xVal)), F.Rule(yVar, F.num(yVal))));

        double z = Double.NaN;
        try {
          IExpr result = engine.evalQuiet(valExpr);
          // Use evalf() per user guidelines, then extract value
          z = result.evalfNaN();
          // CPD-ON
          // if (num instanceof INumber) {
          // z = ((INumber) num).reDoubleValue();
          // }
        } catch (Exception e) {
          Errors.rethrowsInterruptException(e);
          z = Double.NaN;
        }

        zGrid[i][j] = z;
        // The value is kept even where the region rejects it: a cell the edge of the region runs
        // through is cut along that edge rather than dropped, and cutting it interpolates across
        // the cell. What the region decides is which samples the colour scale is measured over.
        defined[i][j] = Double.isFinite(z) && (region == null || region.accepts(xVal, yVal, z));
        if (defined[i][j]) {
          if (z < minZ)
            minZ = z;
          if (z > maxZ)
            maxZ = z;
        }
      }
    }

    if (minZ == Double.MAX_VALUE)
      return F.NIL;

    // PlotRange -> {zmin, zmax} sets the colour scale; the values outside it are clipped
    double[] valueRange = valueRange(GraphicsOptions.optionValue(originalAST, S.PlotRange, S.Automatic));
    final boolean clipping = valueRange != null;
    if (clipping) {
      minZ = valueRange[0];
      maxZ = valueRange[1];
    }
    // the clipped cells are left out (None, the default) or drawn in the clipping style
    IExpr clippingStyle = GraphicsOptions.optionValue(originalAST, S.ClippingStyle, S.None);
    IExpr clipColor = clippingStyle.isNone() || clippingStyle == S.Automatic ? F.NIL : clippingStyle;

    // 4. Generate the cell grid as a single raster rather than one rectangle per cell
    IASTAppendable primitives = F.ListAlloc();
    PlotColorFunction colorMap = PlotColorFunction
        .of(PlotColorFunction.Family.FIELD_2D, colorFunctionOpt, F.booleSymbol(colorFunctionScaling),
            S.DensityPlot, engine)
        .range(1, minZ, maxZ).sink(PlotColorFunction.Sink.FLAT).fallback(this::getDensityColor)
        .build();
    IExpr[][] cells = new IExpr[gridY][gridX];
    // the cells the edge of the region runs through, and the line it follows through each
    double[][][][] cellClip = ContourPlot.regionClips(defined, region, zGrid, xRange[0], yRange[0],
        stepX, stepY, gridX, gridY);
    // A raster paints whole cells, so the ones the boundary crosses are left out of it and drawn
    // as polygons cut to the region instead. Without that the edge of a region is a staircase with
    // one step per sample, however smooth the region itself is.
    IASTAppendable edgeCells = F.ListAlloc();

    for (int i = 0; i < gridX; i++) {
      double x = xRange[0] + i * stepX;
      for (int j = 0; j < gridY; j++) {
        double y = yRange[0] + j * stepY;

        // Calculate representative Z for the cell (average of 4 corners)
        double v00 = zGrid[i][j];
        double v10 = zGrid[i + 1][j];
        double v01 = zGrid[i][j + 1];
        double v11 = zGrid[i + 1][j + 1];

        if (Double.isNaN(v00) || Double.isNaN(v10) || Double.isNaN(v01) || Double.isNaN(v11)) {
          continue;
        }
        boolean whole = defined[i][j] && defined[i + 1][j] && defined[i][j + 1]
            && defined[i + 1][j + 1];
        double[][] clip = cellClip == null ? null : cellClip[i][j];
        if (!whole && clip == null) {
          continue; // wholly outside, or crossed more than once and not describable by one line
        }

        double cellZ = (v00 + v10 + v01 + v11) / 4.0;

        IExpr color;
        if (clipping && (cellZ < minZ || cellZ > maxZ)) {
          if (clipColor.isNIL()) {
            continue;
          }
          color = clipColor;
        } else {
          color = colorMap != null ? colorMap.color(cellZ)
              : getDensityColor(scaledValue(cellZ, minZ, maxZ, colorFunctionScaling));
        }

        if (whole) {
          // j counts upwards from the bottom, while the raster rows are given top first
          cells[gridY - 1 - j][i] = color;
          continue;
        }
        double[][] corners = {{x, y}, {x + stepX, y}, {x + stepX, y + stepY}, {x, y + stepY}};
        double[][] cut =
            RegionClip.clipPolygon(corners, clip[0], clip[1], clip[2][0], clip[2][1]);
        if (cut == null) {
          continue;
        }
        IASTAppendable points = F.ListAlloc(cut.length);
        for (double[] point : cut) {
          points.append(F.List(F.num(point[0]), F.num(point[1])));
        }
        edgeCells.append(F.List(F.EdgeForm(S.None), color, F.Polygon(points)));
      }
    }
    double meshX1 = xRange[0] + gridX * stepX;
    double meshY1 = yRange[0] + gridY * stepY;
    primitives.append(GraphicsOptions.rasterTopFirst(cells, xRange[0], yRange[0], meshX1, meshY1));
    primitives.appendArgs(edgeCells);
    IExpr meshLines =
        GraphicsOptions.meshGrid(meshOpt, xRange[0], yRange[0], meshX1, meshY1, gridX, gridY);
    if (meshLines.isPresent()) {
      primitives.append(meshLines);
    }
    ContourPlot.appendBoundary(primitives, defined, cellClip, xRange[0], yRange[0], stepX, stepY,
        boundaryStyle);

    IExpr legends = GraphicsOptions.optionValue(originalAST, S.PlotLegends, S.None);
    if (legends == S.Automatic || legends.isTrue()) {
      // a bar of the colour scale over the range of the values, beside the plot
      graphicsOptions.setPlotLegends(F.BarLegend(
          F.List(legendColorFunction(colorFunctionOpt), F.List(F.num(minZ), F.num(maxZ)))));
    }
    IExpr result = createGraphicsFunction(primitives, graphicsOptions, wrappedAST);
    if (clipping) {
      // the range of the values isn't the range of the picture, which is the box of x and y
      result = withPlotRange(result, F.List(F.List(F.num(xRange[0]), F.num(xRange[1])),
          F.List(F.num(yRange[0]), F.num(yRange[1]))));
    }
    return ContourPlot.withAutomaticFrameLabel(result, originalAST, xVar, yVar);
  }

  /**
   * The value range <code>{zmin, zmax}</code> of a <code>PlotRange</code> which states one, as
   * <code>{zmin, zmax}</code> or as the third range of <code>{{xmin, xmax}, {ymin, ymax}, {zmin,
   * zmax}}</code>.
   *
   * @return <code>null</code> for <code>Automatic</code>, <code>All</code> and the other forms
   */
  static double[] valueRange(IExpr plotRange) {
    IExpr range = plotRange;
    if (range.isList() && range.argSize() == 3 && range.first().isList()) {
      range = range.getAt(3);
    }
    if (range.isList2() && !range.first().isList()) {
      double min = range.first().evalfNaN();
      double max = range.second().evalfNaN();
      if (!Double.isNaN(min) && !Double.isNaN(max) && min < max) {
        return new double[] {min, max};
      }
    }
    return null;
  }

  /** The graphics, or the graphics of a <code>Legended</code>, with <code>PlotRange -> box</code>. */
  static IExpr withPlotRange(IExpr result, IExpr box) {
    if (result.isAST(S.Legended, 3)) {
      return ((IAST) result).setAtCopy(1, withPlotRange(result.first(), box));
    }
    if (!result.isAST(S.Graphics)) {
      return result;
    }
    IASTAppendable graphics = ((IAST) result).copyAppendable();
    for (int i = 2; i < graphics.size(); i++) {
      if (graphics.get(i).isRuleAST() && graphics.get(i).first() == S.PlotRange) {
        graphics.set(i, F.Rule(S.PlotRange, box));
      }
    }
    return graphics;
  }

  /** The colour function of the legend: a named scheme, or the default gradient of the plot. */
  static IExpr legendColorFunction(IExpr colorFunction) {
    if (colorFunction.isString() || (colorFunction != S.Automatic && colorFunction.isPresent())) {
      return colorFunction;
    }
    IASTAppendable colors = F.ListAlloc(9);
    for (int i = 0; i <= 8; i++) {
      colors.append(GraphicsOptions.getFieldColor(i / 8.0));
    }
    return F.Function(F.binaryAST2(S.Blend, colors, F.Slot1));
  }

  /**
   * Interpolates colors to match the "Sunset" density gradient. Maps t [0..1] -> [Deep Purple ...
   * Yellow]
   */
  /** Where a value sits on the default scale: its position in the range, or the value itself. */
  static double scaledValue(double v, double min, double max, boolean scaling) {
    if (!scaling) {
      return v;
    }
    return Math.abs(max - min) > 1e-9 ? (v - min) / (max - min) : 0.5;
  }

  protected IExpr getDensityColor(double t) {
    // the default scalar field gradient, the one ContourPlot shades with too
    return GraphicsOptions.getFieldColor(t);
  }

  private double[] parseRange(IExpr iter, EvalEngine engine) {
    if (iter.isList() && iter.argSize() >= 3) {
      double min = ((IAST) iter).arg2().evalfNaN();
      double max = ((IAST) iter).arg3().evalfNaN();
      if (!Double.isNaN(min) && !Double.isNaN(max)) {
        return new double[] {min, max};
      }
    }
    return null;
  }

  @Override
  protected IExpr createGraphicsFunction(IAST primitives, GraphicsOptions graphicsOptions,
      IAST astPlot) {
    graphicsOptions.addPadding();
    IASTAppendable result = graphicsOptions.graphics(labelledContent(primitives, astPlot));
    return GraphicsOptions.legended(result);
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // Element({x, y}, region) takes the place of the two ranges
    return RegionDomain.isRangeOf(ast) ? IFunctionEvaluator.ARGS_2_2 : IFunctionEvaluator.ARGS_3_3;
  }

  @Override
  protected int regionVariables() {
    // the plot of a function only
    return getClass() == DensityPlot.class ? 2 : 0;
  }

  @Override
  protected int dependentRangeOffset() {
    return 0;
  }

  @Override
  protected boolean samplesFirstArgument() {
    // the function is evaluated at the sample points: a function which iterates until its values
    // agree never stops on symbolic coordinates
    // only the plot of a function; a plot of data or of a predicate reads its argument evaluated
    return getClass() == DensityPlot.class;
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
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.densityPlotOptions();
    // read from the call by its name
    optionSet.add(S.None, S.ClippingStyle);
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    return 0;
  }
}
