package org.matheclipse.core.builtin.graphics;

import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Functions for generating 2D contour plots from list data. Supports {{z1, z2,...}, ...} (Regular
 * Grid) and {{x1,y1,z1}, ...} (Irregular/Scattered).
 */
public class ListContourPlot extends ContourPlot {

  public ListContourPlot() {}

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

    IExpr dataArg = ast.arg1();
    if (dataArg.isNumericArray()) {
      dataArg = dataArg.normal(false);
    }
    if (!dataArg.isList()) {
      // `1` must be a valid array.
      return Errors.printMessage(S.ListContourPlot, "arrayerr", F.list(dataArg), engine);
    }
    // MaxPlotPoints contours a sample of a large grid rather than every point of it
    IAST thinnedData = GraphicsOptions.downsampleMatrix((IAST) dataArg,
        GraphicsOptions.optionValue(originalAST, S.MaxPlotPoints, S.Automatic).toIntDefault(-1));
    if (thinnedData.isPresent()) {
      dataArg = thinnedData;
    }

    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);

    // Default Options
    IExpr contoursOption = S.Automatic; // Store the full expression, not just an int
    IExpr contourStyle = S.Automatic;
    IExpr contourShading = S.Automatic;
    boolean colorFunctionScaling = true;
    IExpr dataRange = S.Automatic;
    int gridResolution = 25;

    // Parse Options
    // the options array holds resolved values, not the rules the caller wrote,
    // so the option rules are read back off the original call
    // CPD-OFF contour and density plots sample their own grids
    for (IExpr opt : originalAST) {
      if (opt.isRuleAST()) {
        IExpr key = ((IAST) opt).arg1();
        IExpr val = ((IAST) opt).arg2();

        if (key.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) key).ordinal()) {
            case ID.Contours:
            // CPD-ON
              contoursOption = val; // Capture the full value (Integer, List, or Automatic)
              break;
            case ID.ContourStyle:
              contourStyle = val;
              break;
            case ID.ContourShading:
              contourShading = val;
              break;
            case ID.ColorFunctionScaling:
              if (val.isFalse()) {
                colorFunctionScaling = false;
              }
              break;
            case ID.DataRange:
              dataRange = val;
              break;
            case ID.MaxPlotPoints:
              // case ID.PlotPoints:
              if (val.isInteger()) {
                gridResolution = val.toIntDefault(25);
              } else if (val.isList() && val.size() >= 3) {
                gridResolution = ((IAST) val).arg1().toIntDefault(25);
              }
              break;
          }
        }
      }
    }

    // Prepare Grid Data
    GridData gridData = prepareGridData(dataArg, dataRange, gridResolution, engine);
    if (gridData == null) {
      return F.NIL;
    }
    if (gridData.zGrid.length == 0 || gridData.zGrid[0].length == 0) {
      // data that is not a matrix, and not a list of {x,y,z} triples either, leaves an empty grid
      // behind rather than a null one, and every use of it below indexes the first row
      // `1` must be a valid array.
      return Errors.printMessage(S.ListContourPlot, "arrayerr", F.List(dataArg), engine);
    }

    RegionFunctionFilter region = RegionFunctionFilter
        .of(GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic), engine);
    // the values stay: a cell the edge of the region runs through is cut along that edge, and
    // cutting it interpolates across the cell
    boolean[][] defined = applyRegionFunction(gridData, region, false);
    if (gridData.minZ > gridData.maxZ) {
      // the region left nothing to contour, which is the same as data with no value in it
      return F.NIL;
    }
    IExpr plotRange = GraphicsOptions.optionValue(originalAST, S.PlotRange, S.Automatic);
    if (plotRange == S.Automatic) {
      // a lone spike in the data neither stretches the contour levels nor gets contours of its
      // own
      clipOutlierValues(gridData, defined);
    } else {
      // an explicit value range {zmin, zmax}, also the last of {xrange, yrange, zrange}
      IExpr zRange = plotRange.isList3() ? plotRange.last() : plotRange;
      if (zRange.isList2()) {
        double zMin = zRange.first().evalfNaN();
        double zMax = zRange.second().evalfNaN();
        if (Double.isFinite(zMin) && Double.isFinite(zMax) && zMin < zMax) {
          gridData.minZ = zMin;
          gridData.maxZ = zMax;
        }
      }
    }

    graphicsOptions
        .setBoundingBox(new double[] {gridData.xMin, gridData.xMax, gridData.yMin, gridData.yMax});

    // the cells the edge of the region runs through, and the line it follows through each
    double[][][][] cellClip = ContourPlot.regionClips(defined, region, gridData.zGrid,
        gridData.xMin, gridData.yMin, gridData.stepX, gridData.stepY, gridData.zGrid.length - 1,
        gridData.zGrid[0].length - 1);

    // Generate Primitives
    IASTAppendable primitives = F.ListAlloc();
    boolean contourLines =
        !GraphicsOptions.optionValue(originalAST, S.ContourLines, S.True).isFalse();
    generateContoursFromGrid(primitives, gridData, contoursOption, contourStyle, contourShading,
        colorFunctionScaling, contourLines,
        GraphicsOptions.optionValue(originalAST, S.ColorFunction, S.Automatic), engine, defined,
        cellClip);

    // Mesh draws the sampling grid over the contours, as it does for the function plots
    IExpr meshLines = GraphicsOptions.meshGrid(
        GraphicsOptions.optionValue(originalAST, S.Mesh, S.None), gridData.xMin, gridData.yMin,
        gridData.xMax, gridData.yMax, gridData.zGrid.length - 1, gridData.zGrid[0].length - 1);
    if (meshLines.isPresent()) {
      primitives.append(meshLines);
    }
    ContourPlot.appendBoundary(primitives, defined, cellClip, gridData.xMin, gridData.yMin,
        gridData.stepX, gridData.stepY, GraphicsOptions.optionValue(originalAST, S.BoundaryStyle, S.Automatic));

    return createGraphicsFunction(primitives, graphicsOptions, wrappedAST);
  }

  /**
   * Internal class to hold processed grid data. Package visible so that
   * {@link ListDensityPlot} can paint the same grid without repeating the data parsing.
   */
  static class GridData {
    double[][] zGrid;
    double xMin, xMax, yMin, yMax;
    double stepX, stepY;
    double minZ = Double.MAX_VALUE;
    double maxZ = -Double.MAX_VALUE;

    public GridData(int width, int height) {
      zGrid = new double[width][height];
    }
  }

  /**
   * Punches out every grid node the {@code RegionFunction} does not accept, and reports which nodes
   * are left.
   *
   * <p>
   * The predicate is given the node as {@code region[x, y, f]}, which is what {@code ContourPlot}
   * and {@code DensityPlot} pass. A rejected node becomes {@code Double.NaN}, exactly what a datum
   * that is not a number already is, so the marching squares and the raster resampling both leave a
   * hole there without knowing a region was asked for. The z range is recomputed from what is left,
   * so the contour levels and the colour scale describe the visible part of the data.
   *
   * @return which nodes carry a value, indexed {@code [x][y]} like {@code zGrid}
   */
  static boolean[][] applyRegionFunction(GridData gd, RegionFunctionFilter region,
      boolean maskValues) {
    int nx = gd.zGrid.length;
    int ny = nx > 0 ? gd.zGrid[0].length : 0;
    boolean[][] defined = new boolean[nx][ny];
    double minZ = Double.MAX_VALUE;
    double maxZ = -Double.MAX_VALUE;
    for (int i = 0; i < nx; i++) {
      double x = gd.xMin + i * gd.stepX;
      for (int j = 0; j < ny; j++) {
        double z = gd.zGrid[i][j];
        boolean keep = Double.isFinite(z)
            && (region == null || region.accepts(x, gd.yMin + j * gd.stepY, z));
        if (!keep && maskValues) {
          // a raster cell cannot be cut, so the value goes with the node it was rejected at
          gd.zGrid[i][j] = Double.NaN;
        }
        defined[i][j] = keep;
        if (keep) {
          minZ = Math.min(minZ, z);
          maxZ = Math.max(maxZ, z);
        }
      }
    }
    if (region != null) {
      gd.minZ = minZ;
      gd.maxZ = maxZ;
    }
    return defined;
  }

  /**
   * Narrow the value range of the grid to the automatic range of a list plot: with
   * <code>lo</code> and <code>hi</code> the values at the quantiles <code>0.175</code> and
   * <code>0.825</code> (the <code>Ceiling(n*q)</code>-th smallest), an extreme value further than
   * <code>2.5*(hi-lo)</code> beyond its quantile is an outlier, and the range then ends
   * <code>1.5*(hi-lo)</code> beyond the quantile. An extreme value <code>0</code> is kept.
   */
  static void clipOutlierValues(GridData gd, boolean[][] defined) {
    int n = 0;
    for (boolean[] column : defined) {
      for (boolean d : column) {
        if (d) {
          n++;
        }
      }
    }
    if (n == 0) {
      return;
    }
    double[] values = new double[n];
    int k = 0;
    for (int i = 0; i < defined.length; i++) {
      for (int j = 0; j < defined[i].length; j++) {
        if (defined[i][j]) {
          values[k++] = gd.zGrid[i][j];
        }
      }
    }
    final double[] range = automaticRange(values);
    gd.minZ = Double.isNaN(range[0]) ? gd.minZ : range[0];
    gd.maxZ = Double.isNaN(range[1]) ? gd.maxZ : range[1];
  }

  /**
   * The ends of the automatic range of the values, see {@link #clipOutlierValues}, with
   * <code>NaN</code> for an end without an outlier.
   *
   * @param values at least one value; the array is sorted
   */
  static double[] automaticRange(double[] values) {
    final int n = values.length;
    final double[] range = {Double.NaN, Double.NaN};
    java.util.Arrays.sort(values);
    double min = values[0];
    double max = values[n - 1];
    double lo = values[(int) Math.max(1, Math.min(n, Math.ceil(n * 0.175))) - 1];
    double hi = values[(int) Math.max(1, Math.min(n, Math.ceil(n * 0.825))) - 1];
    if (lo == hi) {
      lo = min;
      hi = max;
    }
    double span = hi - lo;
    if (min < lo - 2.5 * span && min != 0.0) {
      range[0] = lo - 1.5 * span;
    }
    if (max > hi + 2.5 * span && max != 0.0) {
      range[1] = hi + 1.5 * span;
    }
    return range;
  }

  /**
   * Read the argument of a list plot into a rectangular grid of z values.
   *
   * <p>
   * Both a matrix of values and a list of <code>{x, y, z}</code> triples are accepted; the latter
   * is resampled onto a regular grid by inverse distance weighting.
   *
   * @param dataRange the {@code DataRange} option value, which also forces the matrix reading
   * @param gridRes the resolution the scattered case is resampled at
   * @return <code>null</code> if the argument is not data this can be read
   */
  static GridData prepareGridData(IExpr data, IExpr dataRange, int gridRes, EvalEngine engine) {
    if (!data.isList())
      return null;
    IAST list = (IAST) data;
    if (list.isEmpty())
      return null;

    IExpr first = list.arg1();

    // Heuristic: If cols != 3, it's definitely a matrix.
    boolean isMatrix = true;
    int rows = list.argSize();
    int cols = 0;

    if (first.isList()) {
      cols = ((IAST) first).argSize();
    }

    boolean potentialTriples = (cols == 3);

    if (!potentialTriples || (dataRange.isPresent() && dataRange != S.Automatic)) {
      return processMatrixData(list, rows, cols, dataRange);
    }

    try {
      return processIrregularData(list, gridRes, engine);
    } catch (Exception e) {
      return processMatrixData(list, rows, cols, dataRange);
    }
  }

  private static GridData processMatrixData(IAST list, int rows, int cols, IExpr dataRange) {
    GridData gd = new GridData(cols, rows);
    gd.xMin = 1.0;
    gd.xMax = cols;
    gd.yMin = 1.0;
    gd.yMax = rows;

    if (dataRange.isList() && dataRange.size() >= 3) {
      IAST dr = (IAST) dataRange;
      if (dr.arg1().isList2() && dr.arg2().isList2()) {
        // DataRange -> {{xmin, xmax}, {ymin, ymax}}
        IAST xR = (IAST) dr.arg1();
        IAST yR = (IAST) dr.arg2();
        gd.xMin = xR.arg1().evalfNaN();
        gd.xMax = xR.arg2().evalfNaN();
        gd.yMin = yR.arg1().evalfNaN();
        gd.yMax = yR.arg2().evalfNaN();
      } else {
        // DataRange -> {min, max} applies the same range to both axes
        gd.xMin = dr.arg1().evalfNaN();
        gd.xMax = dr.arg2().evalfNaN();
        gd.yMin = gd.xMin;
        gd.yMax = gd.xMax;
      }
      if (Double.isNaN(gd.xMin) || Double.isNaN(gd.xMax) || Double.isNaN(gd.yMin)
          || Double.isNaN(gd.yMax)) {
        return null;
      }
    }

    gd.stepX = (cols > 1) ? (gd.xMax - gd.xMin) / (cols - 1) : 1.0;
    gd.stepY = (rows > 1) ? (gd.yMax - gd.yMin) / (rows - 1) : 1.0;

    for (int i = 0; i < rows; i++) {
      IExpr rowExpr = list.get(i + 1);
      if (rowExpr.isList()) {
        IAST rowAst = (IAST) rowExpr;
        for (int j = 0; j < cols; j++) {
          if (j < rowAst.argSize()) {
            double val = rowAst.get(j + 1).evalf();
            gd.zGrid[j][i] = val; // Transpose: row index i -> y, col index j -> x

            if (Double.isFinite(val)) {
              if (val < gd.minZ)
                gd.minZ = val;
              if (val > gd.maxZ)
                gd.maxZ = val;
            }
          } else {
            gd.zGrid[j][i] = Double.NaN;
          }
        }
      }
    }
    return gd;
  }

  private static GridData processIrregularData(IAST list, int gridRes, EvalEngine engine) {
    int n = list.argSize();
    double[] x = new double[n];
    double[] y = new double[n];
    double[] z = new double[n];

    double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

    for (int i = 0; i < n; i++) {
      IAST tuple = (IAST) list.get(i + 1);
      x[i] = tuple.arg1().evalf();
      y[i] = tuple.arg2().evalf();
      z[i] = tuple.arg3().evalf();

      if (x[i] < minX)
        minX = x[i];
      if (x[i] > maxX)
        maxX = x[i];
      if (y[i] < minY)
        minY = y[i];
      if (y[i] > maxY)
        maxY = y[i];
    }

    int gridX = gridRes;
    int gridY = gridRes;
    GridData gd = new GridData(gridX + 1, gridY + 1);
    gd.xMin = minX;
    gd.xMax = maxX;
    gd.yMin = minY;
    gd.yMax = maxY;
    gd.stepX = (maxX - minX) / gridX;
    gd.stepY = (maxY - minY) / gridY;

    double p = 2.0; // Power for IDW

    for (int i = 0; i <= gridX; i++) {
      double cx = minX + i * gd.stepX;
      for (int j = 0; j <= gridY; j++) {
        double cy = minY + j * gd.stepY;

        double num = 0.0;
        double den = 0.0;
        boolean exact = false;

        for (int k = 0; k < n; k++) {
          double d2 = (cx - x[k]) * (cx - x[k]) + (cy - y[k]) * (cy - y[k]);
          if (d2 < Config.DEFAULT_CHOP_DELTA) {
            gd.zGrid[i][j] = z[k];
            exact = true;
            break;
          }
          double w = 1.0 / Math.pow(d2, p / 2.0);
          num += w * z[k];
          den += w;
        }

        if (!exact) {
          double val = (den == 0.0) ? 0.0 : num / den;
          gd.zGrid[i][j] = val;
        }

        double finalVal = gd.zGrid[i][j];
        if (Double.isFinite(finalVal)) {
          if (finalVal < gd.minZ)
            gd.minZ = finalVal;
          if (finalVal > gd.maxZ)
            gd.maxZ = finalVal;
        }
      }
    }
    return gd;
  }

  private void generateContoursFromGrid(IASTAppendable primitives, GridData gd,
      IExpr contoursOption, IExpr contourStyle, IExpr contourShading, boolean colorFunctionScaling,
      boolean contourLines, IExpr colorFunctionOpt, EvalEngine engine, boolean[][] inside,
      double[][][][] cellClip) {
    PlotColorFunction colorMap = PlotColorFunction
        .of(PlotColorFunction.Family.FIELD_2D, colorFunctionOpt, F.booleSymbol(colorFunctionScaling),
            S.ListContourPlot, engine)
        .range(1, gd.minZ, gd.maxZ).sink(PlotColorFunction.Sink.FLAT)
        .fallback(this::getShadingColor).build();

    if (gd.minZ == Double.MAX_VALUE) {
      return;
    }

    // --- Determine Levels Logic ---
    double[] levels = null;
    int numberOfContours = 10; // Default

    // TODO Explicit List: Contours -> {v1, v2, ...}
    // Also handles {Automatic, n} if not caught by simple check
    if (contoursOption.isList()) {
      IAST list = (IAST) contoursOption;
      // Check for {Automatic, n}
      if (list.size() >= 2 && list.arg1() == S.Automatic && list.arg2().isInteger()) {
        numberOfContours = list.arg2().toIntDefault(10);
      } else {
        // the explicit values in the range of the values
        levels = java.util.Arrays.stream(list.toDoubleVectorIgnore())
            .filter(level -> level >= gd.minZ && level <= gd.maxZ).toArray();
      }
    } else if (contoursOption.isInteger()) {
      numberOfContours = contoursOption.toIntDefault(10);
    }

    // If levels weren't explicit, calculate them now based on count
    if (levels == null) {
      levels = new double[numberOfContours];
      double levelStep = (gd.maxZ - gd.minZ) / (numberOfContours + 1);
      for (int k = 0; k < numberOfContours; k++) {
        levels[k] = gd.minZ + (k + 1) * levelStep;
      }
    }
    // ------------------------------

    int gridX = gd.zGrid.length - 1;
    int gridY = gd.zGrid[0].length - 1;

    // 1. Shading (Polygons)
    if (contourShading != S.None && !contourShading.isFalse()) {
      for (int k = -1; k < levels.length; k++) {
        double level = (k == -1) ? gd.minZ - 1.0 : levels[k];

        IExpr color;
        if (contourShading.isList()) {
          color = GraphicsOptions.getPlotStyle(contourShading, k + 1);
        } else {
          double lower = (k == -1) ? gd.minZ : levels[k];
          double upper = (k == levels.length - 1) ? gd.maxZ : levels[k + 1];
          double bandZ = (lower + upper) * 0.5;
          color = colorMap != null ? colorMap.color(bandZ)
              : getShadingColor(DensityPlot.scaledValue(bandZ, gd.minZ, gd.maxZ,
                  colorFunctionScaling));
        }

        IASTAppendable polygons = F.ListAlloc();
        marchGrid(polygons, S.Polygon, ContourPlot::processCellPolygon, gd.zGrid, inside, cellClip,
            gd.xMin, gd.yMin, gd.stepX, gd.stepY, gridX, gridY, level);

        if (polygons.argSize() > 0) {
          IASTAppendable group = F.ListAlloc(polygons.argSize() + 2);
          group.append(F.EdgeForm(S.None));
          group.append(color);
          // CPD-OFF contour and density plots sample their own grids
          group.appendArgs(polygons);
          primitives.append(group);
        }
      }
    }

    // 2. Contour Lines
    if (contourLines && contourStyle != S.None && !contourStyle.isFalse()) {
      for (int k = 0; k < levels.length; k++) {
        double level = levels[k];
        IASTAppendable lineSegments = F.ListAlloc();

        IExpr currentStyle = contourStyle;
        if (currentStyle == S.Automatic) {
          currentStyle = F.GrayLevel(0.5);
          // CPD-ON
        } else if (currentStyle.isList()) {
          currentStyle = GraphicsOptions.getPlotStyle(currentStyle, k);
        }

        marchGrid(lineSegments, S.Line, ContourPlot::processCellLine, gd.zGrid, inside, cellClip,
            gd.xMin, gd.yMin, gd.stepX, gd.stepY, gridX, gridY, level);

        if (lineSegments.argSize() > 0) {
          IASTAppendable group = F.ListAlloc(lineSegments.argSize() + 1);
          // the lines of a level are half transparent with butt ends, as in ContourPlot
          group.append(ContourPlot.levelDirective(currentStyle));

          // the same point computed in two cells differs by rounding, relative to the step and
          // to the magnitude of the coordinates
          double magnitude = Math.max(Math.max(Math.abs(gd.xMin), Math.abs(gd.xMax)),
              Math.max(Math.abs(gd.yMin), Math.abs(gd.yMax)));
          double tolerance = Math.max(1.0e-9 * Math.max(Math.abs(gd.stepX), Math.abs(gd.stepY)),
              64 * Math.ulp(magnitude));
          group.appendArgs(joinSegments(lineSegments, gd.xMin, gd.yMin, tolerance, engine));
          primitives.append(group);
        }
      }
    }
  }

  /**
   * Join the two-point lines of one contour level, one for each grid cell, into polylines where
   * they share an end point: one at most <code>tolerance</code> away in x and y. The end points are
   * looked up in buckets of that size, counted from the origin <code>(x0, y0)</code> of the grid,
   * and in the neighbouring buckets. Other lines stay as they are.
   */
  static IAST joinSegments(IAST lines, double x0, double y0, double tolerance,
      EvalEngine engine) {
    java.util.List<double[]> segments = new java.util.ArrayList<>();
    IASTAppendable result = F.ListAlloc(lines.argSize());
    for (IExpr line : lines) {
      double[] segment = null;
      if (line.isAST(S.Line, 2) && line.first().isList2()) {
        IExpr p = line.first().first();
        IExpr q = line.first().second();
        if (p.isList2() && q.isList2()) {
          segment = new double[] {p.first().evalfNaN(), p.second().evalfNaN(),
              q.first().evalfNaN(), q.second().evalfNaN()};
        }
      }
      if (segment == null || !Double.isFinite(segment[0] + segment[1] + segment[2] + segment[3])
          || !(tolerance > 0.0)) {
        result.append(line);
      } else {
        segments.add(segment);
      }
    }
    // the ends 2*i and 2*i+1 of the segment i in the bucket of their point
    java.util.Map<java.util.List<Long>, java.util.List<Integer>> buckets =
        new java.util.HashMap<>();
    for (int i = 0; i < segments.size(); i++) {
      double[] s = segments.get(i);
      for (int e = 0; e < 2; e++) {
        java.util.List<Long> key = bucket(s[2 * e] - x0, s[2 * e + 1] - y0, tolerance, 0, 0);
        buckets.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(2 * i + e);
      }
    }
    boolean[] used = new boolean[segments.size()];
    for (int i = 0; i < segments.size(); i++) {
      if (used[i]) {
        continue;
      }
      engine.checkTimeLimit();
      used[i] = true;
      double[] s = segments.get(i);
      java.util.ArrayDeque<double[]> polyline = new java.util.ArrayDeque<>();
      polyline.add(new double[] {s[0], s[1]});
      polyline.add(new double[] {s[2], s[3]});
      // forward from the last point, then backward from the first one
      for (boolean forward : new boolean[] {true, false}) {
        double[] next;
        while ((next = nextPoint(forward ? polyline.peekLast() : polyline.peekFirst(), segments,
            buckets, used, x0, y0, tolerance)) != null) {
          if (forward) {
            polyline.addLast(next);
          } else {
            polyline.addFirst(next);
          }
        }
      }
      IASTAppendable points = F.ListAlloc(polyline.size());
      for (double[] point : polyline) {
        points.append(F.List(F.num(point[0]), F.num(point[1])));
      }
      result.append(F.Line(points));
    }
    return result;
  }

  /**
   * The other end of an unused segment which has an end at the point, marking that segment as
   * used.
   *
   * @return <code>null</code> if there is none
   */
  private static double[] nextPoint(double[] point, java.util.List<double[]> segments,
      java.util.Map<java.util.List<Long>, java.util.List<Integer>> buckets, boolean[] used,
      double x0, double y0, double tolerance) {
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        java.util.List<Integer> ends =
            buckets.get(bucket(point[0] - x0, point[1] - y0, tolerance, dx, dy));
        if (ends == null) {
          continue;
        }
        for (int end : ends) {
          int j = end / 2;
          int e = end % 2;
          double[] t = segments.get(j);
          if (!used[j] && Math.abs(t[2 * e] - point[0]) <= tolerance
              && Math.abs(t[2 * e + 1] - point[1]) <= tolerance) {
            used[j] = true;
            return new double[] {t[2 - 2 * e], t[3 - 2 * e]};
          }
        }
      }
    }
    return null;
  }

  /**
   * The bucket of the point <code>(x, y)</code> relative to the grid origin, shifted by
   * <code>(dx, dy)</code> buckets.
   */
  private static java.util.List<Long> bucket(double x, double y, double tolerance, int dx,
      int dy) {
    long i = (long) Math.floor(x / tolerance) + dx;
    long j = (long) Math.floor(y / tolerance) + dy;
    return java.util.List.of(i, j);
  }

  // --- Marching Squares Implementation ---

  private IExpr getShadingColor(double t) {
    double val = t;
    if (val < 0 || val > 1.0) {
      val = val - Math.floor(val);
    }
    return F.Hue(F.num(0.66 * (1.0 - val)));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    // ListContourPlot inherits ContourPlot's evaluate(), which reads its arguments by the position
    // they occupy in contourPlotDefaultOptionKeys(). The registered option list must therefore
    // start with exactly that array, in that order, so it is derived from it rather than repeated
    // by hand: a hand written copy silently falls out of step whenever the shared list changes.
    IExpr[] sharedValues = GraphicsOptions.contourPlotDefaultOptionValues(false, false);
    // ListContourPlot shares ContourPlot's own deviations from those defaults
    sharedValues[GraphicsOptions.X_AXES] = S.False;
    sharedValues[GraphicsOptions.X_FRAME] = S.True;
    sharedValues[GraphicsOptions.X_ASPECTRATIO] = F.C1;

    GraphicsOptions.OptionSet optionSet = GraphicsOptions
        .contourExtras(new GraphicsOptions.OptionSet()
            .add(GraphicsOptions.contourPlotDefaultOptionKeys(), sharedValues))
        // only the list form takes a data range
        .add(S.Automatic, S.DataRange);
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }
}
