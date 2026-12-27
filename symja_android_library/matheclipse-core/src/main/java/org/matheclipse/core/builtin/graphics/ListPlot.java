package org.matheclipse.core.builtin.graphics;

import org.matheclipse.core.annotation.AllowNIL;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.UncertainValue;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.TemporalData;
import org.matheclipse.external.fastutil.ints.IntArrayList;

/** Plot a list of Points */
public class ListPlot extends AbstractFunctionOptionEvaluator {

  protected static class CurveData {
    IAST points;
    IExpr color;
    boolean isPoint;

    CurveData(IAST points, IExpr color, boolean isPoint) {
      this.points = points;
      this.color = color;
      this.isPoint = isPoint;
    }
  }

  public ListPlot() {}

  /**
   * The call with a <code>Dataset</code> first argument replaced by its rows and with a
   * <code>TemporalData</code> one by its paths, and the call itself otherwise.
   *
   * <p>
   * For the one-column dataset these plots are usually handed - <code>planets[All, "radius"]</code>
   * - the rows are already the bare list of numbers <code>checkList</code> is looking for, and
   * without this that check rejects the dataset before anything else runs. Deliberately not applied
   * to an <code>Association</code>, which this family already plots its own way.
   */
  protected static IAST withDatasetRows(IAST ast) {
    IExpr rows = IASTDataset.normalizeDataset(ast.arg1());
    if (rows.isNumericArray()) {
      // a packed numeric array is plotted as the array it holds
      rows = rows.normal(false);
    }
    rows = withTemporalPaths(rows, false, EvalEngine.get());
    return rows == ast.arg1() ? ast : ast.setAtCopy(1, rows);
  }

  /**
   * Replace a time series, an event series or another <code>TemporalData</code> object by the
   * points <code>{time, value}</code> of its paths. In a list of data sets each of these objects is
   * replaced by one data set per path.
   *
   * @param dates <code>true</code> if the times may be dates, <code>false</code> if an object whose
   *        times are no real numbers stays as it is
   * @return <code>data</code> itself if there is nothing to replace
   */
  static IExpr withTemporalPaths(IExpr data, boolean dates, EvalEngine engine) {
    if (data.isAST(S.TemporalData)) {
      return temporalPaths(data, dates, engine).orElse(data);
    }
    if (!data.isList() || !((IAST) data).exists(x -> x.isAST(S.TemporalData))) {
      return data;
    }
    IAST list = (IAST) data;
    IASTAppendable dataSets = F.ListAlloc(list.argSize());
    for (int i = 1; i < list.size(); i++) {
      IExpr element = list.get(i);
      IExpr paths =
          element.isAST(S.TemporalData) ? temporalPaths(element, dates, engine) : F.NIL;
      if (paths.isPresent() && !isSinglePath(element, engine)) {
        dataSets.appendArgs((IAST) paths);
      } else {
        dataSets.append(paths.orElse(element));
      }
    }
    return dataSets;
  }

  /** Whether the paths of a <code>TemporalData</code> object are given as one list of points. */
  private static boolean isSinglePath(IExpr temporalData, EvalEngine engine) {
    IExpr type = temporalData.first();
    return (type == S.TimeSeries || type == S.EventSeries)
        && TemporalData.pathLength(temporalData, engine) >= 0;
  }

  private static @AllowNIL IExpr temporalPaths(IExpr temporalData, boolean dates,
      EvalEngine engine) {
    IExpr normal = TemporalData.normal(temporalData, engine);
    if (normal.isPresent() && !dates) {
      IAST paths = isSinglePath(temporalData, engine) ? F.List(normal) : (IAST) normal;
      if (paths.exists(path -> ((IAST) path).exists(point -> !point.first().isReal()))) {
        return F.NIL;
      }
    }
    return normal;
  }

  /**
   * Replace quantity data by its magnitudes before the plotting pipeline sees it.
   *
   * <p>
   * That pipeline reaches {@code toDoubleVectorIgnore}, which cannot turn a quantity into a machine
   * number and drops it in silence, so plotting a list of quantities produced a
   * <code>Graphics</code> holding no <code>Line</code> at all. See
   * {@link QuantityFunctions#quantityPlotMagnitudes}.
   */
  protected static IAST withQuantityMagnitudes(IAST ast, IAST originalAST, EvalEngine engine) {
    IExpr data = QuantityFunctions.quantityPlotMagnitudes(ast.arg1(),
        GraphicsOptions.optionValue(originalAST, S.TargetUnits, S.Automatic), engine);
    return data == ast.arg1() ? ast : ast.setAtCopy(1, data);
  }

  /**
   * A single number <code>r</code> as the <code>PlotRange</code> of a plot of functions or values
   * is the vertical range <code>{-r, r}</code> or <code>{low, r}</code>; the horizontal axis keeps
   * its range. The call and its option values are rewritten so that the curves are cut, filled and
   * ranged exactly as for <code>PlotRange -&gt; {-r, r}</code>.
   *
   * @param originalAST the plot call with its options
   * @param options the option values of the call, updated in place
   * @param low the lower end of the range, or {@link F#NIL} for <code>-r</code>
   * @return the call with the rewritten option, or <code>originalAST</code> if it has no single
   *         number as <code>PlotRange</code>
   */
  protected static IAST withScalarPlotRange(IAST originalAST, IExpr[] options, IExpr low,
      EvalEngine engine) {
    IExpr plotRange = GraphicsOptions.optionValue(originalAST, S.PlotRange, F.NIL);
    if (plotRange.isNIL() || plotRange.isList() || !plotRange.isNumericFunction(true)) {
      return originalAST;
    }
    double r = plotRange.evalfNaN();
    if (!Double.isFinite(r) || r == 0.0) {
      return originalAST;
    }
    IExpr top = engine.evaluate(F.Abs(plotRange));
    IExpr pair = F.list(low.orElseGet(() -> engine.evaluate(F.Negate(top))), top);
    if (options != null && options.length > GraphicsOptions.X_PLOTRANGE
        && plotRange.equals(options[GraphicsOptions.X_PLOTRANGE])) {
      options[GraphicsOptions.X_PLOTRANGE] = pair;
    }
    return withOption(originalAST, S.PlotRange, pair);
  }

  /** The default point size of a list plot, as a fraction of the width of the plot. */
  private static final double LIST_PLOT_POINT_SIZE = 0.012833333333333334;

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    ast = withQuantityMagnitudes(withDatasetRows(ast), originalAST, engine);
    IExpr arg1 = ast.arg1();
    IAST highlights = F.NIL;
    if (arg1.isAST(S.Highlighted) && arg1.argSize() >= 1 && arg1.first().isList()) {
      // one highlighted dataset is plotted as the list of that single dataset, which takes the
      // wrapper off; the slices it marks are drawn on top
      highlights = highlightSlices((IAST) arg1);
      arg1 = F.list(arg1);
      ast = ast.setAtCopy(1, arg1);
    }
    if (!checkList(ast.topHead(), arg1, engine)) {
      return F.NIL;
    }
    originalAST = withScalarPlotRange(originalAST, options, S.Automatic, engine);
    IExpr panels = plotLayoutPanels(arg1, originalAST, engine);
    if (panels.isPresent()) {
      return panels;
    }
    ast = withStackedDatasets(ast, originalAST);
    arg1 = ast.arg1();
    GraphicsOptions graphicsOptions =
        setGraphicsOptions(options, GraphicsOptions.listPlotDefaultOptionKeys(), engine);
    graphicsOptions.forwardOptions(originalAST);
    // PlotMarkers and Mesh are family options appended after the positional block, so they
    // are read from the call rather than by index
    graphicsOptions.setPlotMarkers(GraphicsOptions.optionValue(originalAST, S.PlotMarkers, S.None));
    graphicsOptions.setMesh(GraphicsOptions.optionValue(originalAST, S.Mesh, S.None));
    graphicsOptions.readColorFunction(originalAST);
    graphicsOptions.applyPlotTheme(originalAST);
    graphicsOptions.readPassThroughOptions(originalAST);

    // Pre-process Labeled curves
    if (arg1.isList()) {
      IAST list = (IAST) arg1;
      IASTAppendable newData = F.ListAlloc(list.size());
      IASTAppendable legends = F.ListAlloc(list.size());
      boolean hasCurveLabels = false;

      for (IExpr elem : list) {
        if (elem.isAST(S.Labeled, 3)) {
          hasCurveLabels = appendLabeled(elem, newData, legends, hasCurveLabels, engine);
        } else {
          newData.append(elem);
          legends.append(F.CEmptyString);
        }
      }
      if (hasCurveLabels) {
        arg1 = newData;
        ast = ast.setAtCopy(1, arg1);
        if (options[GraphicsOptions.X_PLOTLEGENDS] == S.None) {
          graphicsOptions.setPlotLegends(legends);
        }
      }
    }

    if (ast.topHead() == S.ListPlot) {
      // the size points are drawn with, as a fraction of the width of the plot
      graphicsOptions.setCurveStyleLead(F.list(F.PointSize(F.num(LIST_PLOT_POINT_SIZE))));
    }
    if (arg1.isEmptyList()) {
      return emptyListPlot(options, graphicsOptions, ast, originalAST);
    }
    IAST graphicsPrimitives = listPlot(ast, options, graphicsOptions, engine);
    if (graphicsPrimitives.isPresent()) {
      if (highlights.isPresent() && highlights.argSize() > 0 && graphicsPrimitives.isList()) {
        IASTAppendable withHighlights = graphicsPrimitives.copyAppendable();
        withHighlights.append(F.list(F.GrayLevel(0.5), highlights));
        graphicsPrimitives = withHighlights;
      }
      graphicsOptions.addPadding();
      IExpr graphics = createGraphicsFunction(graphicsPrimitives, graphicsOptions, ast);
      if (ast.topHead() == S.ListPlot) {
        graphics = withListPlotRange(graphics, originalAST,
            isValueData(ast.arg1(), graphicsOptions.dataRange()), graphicsOptions);
      }
      return graphics;
    }

    return F.NIL;
  }

  /** The padding of an axis whose range the plot settled on itself. */
  private static final IExpr RESOLVED_AXIS_PADDING =
      F.Scaled(org.matheclipse.core.graphics.PlotRangePaddingSpec.AUTOMATIC_FRACTION);

  /** The <code>Graphics</code> of a plot, also inside <code>Legended</code>, or {@link F#NIL}. */
  protected static IAST innerGraphics(IExpr graphics) {
    IExpr inner = graphics.isAST(S.Legended, 3) ? graphics.first() : graphics;
    return inner.isAST(S.Graphics) ? (IAST) inner : F.NIL;
  }

  /** The graphic with the option <code>name</code> set to <code>value</code>. */
  protected static IAST withOption(IAST graphics, ISymbol name, IExpr value) {
    for (int i = 2; i < graphics.size(); i++) {
      IExpr option = graphics.get(i);
      if (option.isRuleAST() && option.first() == name) {
        return graphics.setAtCopy(i, F.Rule(name, value));
      }
    }
    return graphics.appendClone(F.Rule(name, value));
  }

  /**
   * The plot with <code>PlotRange -&gt; {xRange, yRange}</code>. Unless the call gave a
   * <code>PlotRangePadding</code>, an axis whose range the plot settled on itself keeps the padding
   * the automatic range it stands for would have had.
   *
   * @param graphics the <code>Graphics</code> of the plot, possibly <code>Legended</code>
   * @param originalAST the plot call with its options
   */
  protected static IExpr withPlotRange(IExpr graphics, IAST originalAST, IExpr xRange,
      boolean xResolved, IExpr yRange, boolean yResolved) {
    return withPlotRange(graphics, originalAST, xRange,
        xResolved ? RESOLVED_AXIS_PADDING : S.Automatic, yRange,
        yResolved ? RESOLVED_AXIS_PADDING : S.Automatic);
  }

  /**
   * The plot with <code>PlotRange -&gt; {xRange, yRange}</code> and, unless the call gave a
   * <code>PlotRangePadding</code>, the padding of each axis: <code>Automatic</code>, or for each
   * end the plot settled on itself the padding of an automatic range.
   */
  protected static IExpr withPlotRange(IExpr graphics, IAST originalAST, IExpr xRange,
      IExpr xPadding, IExpr yRange, IExpr yPadding) {
    IAST plot = innerGraphics(graphics);
    if (plot.isNIL()) {
      return graphics;
    }
    IAST resolved = withOption(plot, S.PlotRange, F.list(xRange, yRange));
    IExpr padding = GraphicsOptions.optionValue(originalAST, S.PlotRangePadding, S.Automatic);
    if (padding.isAutomatic() && (!xPadding.isAutomatic() || !yPadding.isAutomatic())) {
      resolved = withOption(resolved, S.PlotRangePadding, F.list(xPadding, yPadding));
    }
    return graphics.isAST(S.Legended, 3) ? ((IAST) graphics).setAtCopy(1, resolved) : resolved;
  }

  /**
   * The padding of an axis given as <code>spec</code> whose range the plot settled on as
   * <code>range</code>: an end the call left open (<code>All</code>, <code>Automatic</code>,
   * <code>Full</code>) gets the padding of an automatic range, an end given as a number none.
   */
  protected static IExpr resolvedAxisPadding(IExpr spec, IExpr range) {
    if (!range.isList2() || range == spec) {
      return S.Automatic;
    }
    if (!spec.isList2()) {
      return RESOLVED_AXIS_PADDING;
    }
    boolean lowOpen = !Double.isFinite(spec.first().evalfNaN());
    boolean highOpen = !Double.isFinite(spec.second().evalfNaN());
    if (lowOpen && highOpen) {
      return RESOLVED_AXIS_PADDING;
    }
    if (!lowOpen && !highOpen) {
      return S.Automatic;
    }
    return F.list(lowOpen ? RESOLVED_AXIS_PADDING : S.Automatic,
        highOpen ? RESOLVED_AXIS_PADDING : S.Automatic);
  }

  /**
   * The range <code>{min, max}</code> of an axis given as the pair <code>spec</code>, whose ends
   * are numbers or <code>All, Automatic, Full</code>: a number as a machine number, an open end
   * from <code>automatic</code> (for <code>Automatic</code>) or <code>all</code> (for the others).
   *
   * @param automatic the automatic range of the axis, or <code>null</code>
   * @param all the whole range of the content of the axis, or <code>null</code>
   * @return the pair itself if it has no open end or an open end cannot be resolved
   */
  protected static IExpr resolveRangeEnds(IAST spec, double[] automatic, double[] all) {
    if (Double.isFinite(spec.first().evalfNaN()) && Double.isFinite(spec.second().evalfNaN())) {
      return spec;
    }
    double[] ends = new double[2];
    for (int side = 0; side < 2; side++) {
      IExpr end = spec.get(side + 1);
      double value = end.evalfNaN();
      if (!Double.isFinite(value)) {
        double[] source = end == S.Automatic ? automatic : all;
        if (source == null) {
          return spec;
        }
        value = source[side];
      }
      ends[side] = value;
    }
    return F.list(F.num(ends[0]), F.num(ends[1]));
  }

  /**
   * Whether the data of a list plot are values at the positions <code>1, 2, ...</code>: a list of
   * values, datasets of values, or anything with <code>DataRange -&gt; All</code>.
   */
  protected static boolean isValueData(IExpr data, IExpr dataRange) {
    if (dataRange == S.All) {
      return true;
    }
    if (!data.isList() || dataRange.isList()) {
      return false;
    }
    IAST list = (IAST) data;
    if (isListOfPlainPoints(list)) {
      return false;
    }
    if (list.isListOfLists()) {
      return list.forAll(dataset -> !((IAST) dataset).isListOfPoints(2)
          && ((IAST) dataset).forAll(x -> !x.isList()));
    }
    return list.forAll(x -> !x.isList());
  }

  /**
   * The automatic range of one axis of a list plot whose drawn values span <code>{min, max}</code>.
   * A range that includes <code>0</code> is kept; otherwise its near end goes to <code>0</code>
   * when it is at most <code>ratio</code> of the far end. Positive values farther away get their
   * lower end lowered by <code>outward</code> of the span. A single value <code>v</code> gets
   * <code>{0, 2 v}</code>, <code>{-1, 1}</code> for <code>0</code>.
   *
   * @return the range, where a <code>0</code> it was extended to is exact
   */
  protected static IAST listAxisRange(double min, double max, double ratio, double outward) {
    if (min == max) {
      if (min == 0.0) {
        return F.list(F.CN1, F.C1);
      }
      return min > 0 ? F.list(F.C0, F.num(2.0 * min)) : F.list(F.num(2.0 * min), F.C0);
    }
    if (min > 0.0) {
      if (min <= ratio * max) {
        return F.list(F.C0, F.num(max));
      }
      return F.list(F.num(min - (max - min) * outward), F.num(max));
    }
    if (max < 0.0 && -max <= ratio * -min) {
      return F.list(F.num(min), F.C0);
    }
    return F.list(F.num(min), F.num(max));
  }

  /**
   * The list plot with the range it settled on written as its <code>PlotRange</code>, on each axis
   * the call leaves automatic. The x axis of values starts at <code>0</code>; x of points goes to
   * <code>0</code> when its near end is at most a sixth of the far end, else out by a 48th of the
   * span; y goes to <code>0</code> when its near end is at most half the far end, else out by an
   * 18th of the span. <code>PlotRange -&gt; All</code> moves x out by a 48th of the span without
   * ever reaching <code>0</code>, and keeps the outliers of y. An axis that
   * <code>ScalingFunctions</code> makes logarithmic keeps the range of its drawn values.
   *
   * @param graphics the <code>Graphics</code> of the plot, possibly <code>Legended</code>
   * @param originalAST the plot call with its options
   * @param valueData whether the data are values at the positions <code>1, 2, ...</code>
   */
  protected static IExpr withListPlotRange(IExpr graphics, IAST originalAST, boolean valueData,
      GraphicsOptions graphicsOptions) {
    IAST plot = innerGraphics(graphics);
    if (plot.isNIL() || !isLinearScale(graphicsOptions.xScale())
        || !isLinearScale(graphicsOptions.yScale())) {
      return graphics;
    }
    boolean[] log = logAxes(originalAST);
    IExpr plotRange = GraphicsOptions.optionValue(originalAST, S.PlotRange, S.Automatic);
    IExpr xSpec;
    IExpr ySpec;
    // Full keeps every point, as All does, and also reaches an AxesOrigin outside the data
    final boolean full = plotRange == S.Full;
    if (plotRange == S.Automatic || plotRange == S.All || full) {
      xSpec = full ? S.All : plotRange;
      ySpec = xSpec;
    } else if (GraphicsOptions.isVerticalRangePair(plotRange)) {
      // {ymin, ymax} constrains the y axis only; an All or Automatic end is resolved below
      xSpec = S.Automatic;
      ySpec = GraphicsOptions.numericRangePair(plotRange);
    } else if (plotRange.isList2()) {
      xSpec = plotRange.first() == S.Full ? S.Automatic : plotRange.first();
      ySpec = plotRange.second() == S.Full ? S.Automatic : plotRange.second();
    } else {
      return graphics;
    }
    boolean xAuto = xSpec == S.Automatic || xSpec == S.All;
    boolean yAuto = ySpec == S.Automatic || ySpec == S.All;
    boolean xOpen = xSpec.isList2() && !isClosedRange(xSpec);
    boolean yOpen = ySpec.isList2() && !isClosedRange(ySpec);
    if (!xAuto && !yAuto && !xOpen && !yOpen) {
      return graphics;
    }
    // outliers of y are dropped from an automatic range only
    double[][] drawn = org.matheclipse.core.graphics.svg.SvgGraphics2D.plotRange(
        withOption(plot, S.PlotRange, ySpec == S.All ? S.All : S.Automatic));
    if (drawn == null) {
      return graphics;
    }
    // a curve cut at the range of y keeps its range of x, and an open end of y is the one it had
    final double[][] uncut = graphicsOptions.uncutRange();
    if (uncut != null) {
      drawn[0] = uncut[0].clone();
      if (yOpen) {
        drawn[1] = uncut[1].clone();
      }
    }
    final IExpr axesOrigin = GraphicsOptions.optionValue(originalAST, S.AxesOrigin, F.NIL);
    // with a number for the AxesOrigin the range is the one of the data and the origin
    final double originX = axesOrigin.isList2() ? axesOrigin.first().evalfNaN() : Double.NaN;
    final double originY = axesOrigin.isList2() ? axesOrigin.second().evalfNaN() : Double.NaN;
    final boolean withX = !log[0] && Double.isFinite(originX);
    final boolean withY = !log[1] && Double.isFinite(originY);
    // a logarithmic axis keeps the drawn range, which never reaches 0
    IAST xAutomatic = withX || log[0]
        ? F.list(F.num(withX ? Math.min(originX, drawn[0][0]) : drawn[0][0]), F.num(drawn[0][1]))
        : valueData ? F.list(F.num(Math.min(0.0, drawn[0][0])), F.num(drawn[0][1]))
            : listAxisRange(drawn[0][0], drawn[0][1], 1.0 / 6.0, 1.0 / 48.0);
    IAST yAutomatic = withY || log[1]
        ? F.list(F.num(withY ? Math.min(originY, drawn[1][0]) : drawn[1][0]), F.num(drawn[1][1]))
        : listAxisRange(drawn[1][0], drawn[1][1], 0.5, 1.0 / 18.0);
    IExpr xRange = xSpec;
    if (xSpec == S.All) {
      xRange = log[0] ? xAutomatic : listAxisRange(drawn[0][0], drawn[0][1], 0.0, 1.0 / 48.0);
    } else if (xSpec == S.Automatic) {
      xRange = xAutomatic;
    }
    IExpr yRange = yAuto ? yAutomatic : ySpec;
    if (xOpen || yOpen) {
      double[][] all = org.matheclipse.core.graphics.svg.SvgGraphics2D
          .plotRange(withOption(plot, S.PlotRange, S.All));
      if (all != null) {
        if (uncut != null) {
          all[0] = uncut[0].clone();
        }
        if (xOpen) {
          xRange = resolveRangeEnds((IAST) xSpec, rangeValues(xAutomatic), all[0]);
        }
        if (yOpen) {
          yRange = resolveRangeEnds((IAST) ySpec, rangeValues(yAutomatic), all[1]);
        }
      }
    }
    // an automatic range reaches to an AxesOrigin outside it, so that the axes cross in the picture
    if (axesOrigin.isList2()) {
      if (xSpec == S.Automatic || full) {
        xRange = reaching(xRange, originX);
      }
      if (ySpec == S.Automatic || full) {
        yRange = reaching(yRange, originY);
      }
    }
    return withPlotRange(graphics, originalAST, xRange,
        xAuto ? RESOLVED_AXIS_PADDING : resolvedAxisPadding(xSpec, xRange), yRange,
        yAuto ? RESOLVED_AXIS_PADDING : resolvedAxisPadding(ySpec, yRange));
  }

  /** The numeric range <code>{min, max}</code> widened to hold <code>value</code>. */
  protected static IExpr reaching(IExpr range, double value) {
    if (!range.isList2() || !Double.isFinite(value)) {
      return range;
    }
    double min = range.first().evalfNaN();
    double max = range.second().evalfNaN();
    if (!Double.isFinite(min) || !Double.isFinite(max)) {
      return range;
    }
    if (value < min) {
      return F.list(F.num(value), range.second());
    }
    if (value > max) {
      return F.list(range.first(), F.num(value));
    }
    return range;
  }

  /** The plot of an empty data list: no primitives, the range from {@link #withEmptyPlotRange}. */
  protected IExpr emptyListPlot(IExpr[] options, GraphicsOptions graphicsOptions, IAST ast,
      IAST originalAST) {
    graphicsOptions.setScalingFunctions(options);
    graphicsOptions.addPadding();
    return withEmptyPlotRange(createGraphicsFunction(F.CEmptyList, graphicsOptions, ast),
        originalAST, logAxes(originalAST));
  }

  /**
   * Whether the <code>ScalingFunctions</code> of the call make the x and the y axis logarithmic.
   * Like the drawing, which takes <code>ScalingFunctions</code> from the call only.
   */
  private static boolean[] logAxes(IAST originalAST) {
    return logAxes(GraphicsOptions.optionValue(originalAST, S.ScalingFunctions, S.None));
  }

  /** Whether the scaling <code>scaling</code> makes the x and the y axis logarithmic. */
  private static boolean[] logAxes(IExpr scaling) {
    if (scaling.isList2()) {
      return new boolean[] {isLogScale(scaling.first()), isLogScale(scaling.second())};
    }
    if (scaling.isList()) {
      return new boolean[] {scaling.argSize() == 1 && isLogScale(scaling.first()), false};
    }
    return new boolean[] {false, isLogScale(scaling)};
  }

  private static boolean isLogScale(IExpr scale) {
    return scale.isString() && isLogScale(scale.toString());
  }

  /**
   * The plot of no data with the range of each axis the call leaves open written as its
   * <code>PlotRange</code>: <code>{-1, 1}</code> for <code>Automatic</code> and <code>Full</code>,
   * <code>{0, 1}</code> for <code>All</code>, and an open end of a pair taken from these. A
   * logarithmic axis spans <code>{0.1, 10}</code> instead. A whole <code>PlotRange -&gt; All</code>
   * is kept as it is.
   */
  private static IExpr withEmptyPlotRange(IExpr graphics, IAST originalAST, boolean[] log) {
    IExpr plotRange = GraphicsOptions.optionValue(originalAST, S.PlotRange, S.Automatic);
    IExpr xSpec;
    IExpr ySpec;
    if (plotRange == S.Automatic || plotRange == S.Full) {
      xSpec = S.Automatic;
      ySpec = S.Automatic;
    } else if (GraphicsOptions.isVerticalRangePair(plotRange)) {
      xSpec = S.Automatic;
      ySpec = GraphicsOptions.numericRangePair(plotRange);
    } else if (plotRange.isList2()) {
      xSpec = plotRange.first();
      ySpec = plotRange.second();
    } else {
      return graphics;
    }
    IExpr xRange = emptyAxisRange(xSpec, log[0]);
    IExpr yRange = emptyAxisRange(ySpec, log[1]);
    if (xRange.isNIL() || yRange.isNIL()) {
      return graphics;
    }
    return withPlotRange(graphics, originalAST, xRange, resolvedAxisPadding(xSpec, xRange), yRange,
        resolvedAxisPadding(ySpec, yRange));
  }

  /**
   * The range of an axis without data given as <code>spec</code>, logarithmic or not, or
   * {@link F#NIL}.
   */
  private static @AllowNIL IExpr emptyAxisRange(IExpr spec, boolean log) {
    final double[] automatic =
        log ? org.matheclipse.core.graphics.svg.GraphicsOptions2D.emptyAxisRange(true)
            : new double[] {-1.0, 1.0};
    final double[] all = log ? automatic : new double[] {0.0, 1.0};
    if (spec == S.Automatic || spec == S.Full) {
      return F.list(F.num(automatic[0]), F.num(automatic[1]));
    }
    if (spec == S.All) {
      return F.list(F.num(all[0]), F.num(all[1]));
    }
    if (spec.isList2()) {
      return resolveRangeEnds((IAST) spec, automatic, all);
    }
    return F.NIL;
  }

  /** Whether both ends of the pair <code>range</code> are numbers. */
  private static boolean isClosedRange(IExpr range) {
    return Double.isFinite(range.first().evalfNaN()) && Double.isFinite(range.second().evalfNaN());
  }

  /** The ends of the pair of numbers <code>range</code>. */
  private static double[] rangeValues(IAST range) {
    return new double[] {range.first().evalf(), range.second().evalf()};
  }

  /** Whether an axis scaling leaves the coordinates as they are. */
  protected static boolean isLinearScale(String scale) {
    return scale == null || scale.isEmpty() || scale.equals("Linear") || scale.equals("None")
        || scale.equals("Automatic") || scale.equals("Identity");
  }

  /**
   * The vertical lines of <code>Highlighted(data, Placed("XSlice", {{x1}, {x2}, ...}))</code>: an
   * <code>InfiniteLine({x, y}, {0, 1})</code> through the point of the data at each <code>x</code>.
   * The values of the data are kept as they are where <code>x</code> is one of its positions, and
   * interpolated linearly between them otherwise.
   */
  private static IAST highlightSlices(IAST highlighted) {
    IAST data = (IAST) highlighted.arg1();
    IASTAppendable lines = F.ListAlloc();
    for (int i = 2; i < highlighted.size(); i++) {
      IExpr effect = highlighted.get(i);
      if (!effect.isAST(S.Placed, 3) || !effect.first().isString("XSlice")) {
        continue;
      }
      IExpr positions = effect.second();
      IAST positionList = positions.isList() ? (IAST) positions : F.list(positions);
      for (IExpr position : positionList) {
        IExpr x = position.isList1() ? position.first() : position;
        if (!x.isReal()) {
          continue;
        }
        IExpr y = valueAt(data, (IReal) x);
        if (y.isPresent()) {
          lines.append(F.binaryAST2(S.InfiniteLine, F.list(x, y), F.list(F.C0, F.C1)));
        }
      }
    }
    return lines;
  }

  /**
   * The value of a list of heights or of points at <code>x</code>.
   *
   * @return {@link F#NIL} if <code>x</code> is outside of the data
   */
  private static IExpr valueAt(IAST data, IReal x) {
    final boolean points = data.isListOfPoints(2);
    final int n = data.argSize();
    final double xValue = x.doubleValue();
    double previousX = Double.NaN;
    double previousY = Double.NaN;
    for (int i = 1; i <= n; i++) {
      IExpr pointX;
      IExpr pointY;
      if (points) {
        IExpr point = data.get(i).stripDisplayWrappers();
        pointX = point.first();
        pointY = point.second();
      } else {
        pointX = F.ZZ(i);
        pointY = data.get(i).stripDisplayWrappers();
      }
      if (!pointX.isReal() || !pointY.isReal()) {
        return F.NIL;
      }
      final double currentX = pointX.evalf();
      final double currentY = pointY.evalf();
      if (pointX.equals(x) || currentX == xValue) {
        return pointY;
      }
      if (i > 1 && (previousX - xValue) * (currentX - xValue) < 0.0) {
        return F.num(
            previousY + (currentY - previousY) * (xValue - previousX) / (currentX - previousX));
      }
      previousX = currentX;
      previousY = currentY;
    }
    return F.NIL;
  }

  private static boolean appendLabeled(IExpr elem, IASTAppendable newData, IASTAppendable legends,
      boolean hasCurveLabels, final EvalEngine engine) {
    IExpr content = elem.first();
    IExpr label = elem.second();
    IExpr evalContent = engine.evaluate(content);
    boolean isCurve = false;
    if (evalContent.isList()) {
      if (evalContent.isListOfLists()) {
        isCurve = true;
      } else if (evalContent.argSize() != 2) {
        isCurve = true;
      } else {
        // Argument size 2 is typically a point {x,y}, not a curve.
        isCurve = false;
      }
    }
    if (isCurve) {
      hasCurveLabels = true;
      newData.append(evalContent);
      legends.append(label);
    } else {
      newData.append(elem);
      legends.append(F.CEmptyString);
    }
    return hasCurveLabels;
  }

  /**
   * Whether <code>data</code> can be plotted: a list of datasets must not contain an empty one.
   *
   * @param head the head of the plot, for the message
   * @return <code>false</code> after printing the message <code>lpn</code>
   */
  protected static boolean checkList(ISymbol head, IExpr data, EvalEngine engine) {
    if (data.isListOfLists() && ((IAST) data).exists(IExpr::isEmptyList)) {
      // `1` is not a list of numbers or pairs of numbers.
      Errors.printMessage(head, "lpn", F.List(data), engine);
      return false;
    }
    return true;
  }

  /**
   * Whether this plot already takes a display wrapper off its first argument itself.
   *
   * <p>
   * The plots that read their data point by point put each label where it belongs and must not have
   * one applied over the whole picture afterwards - an outer label wins in the renderer, so a
   * second one would overwrite every label the plot had just placed. The plots that draw their data
   * as a single field or raster do not read wrappers at all, and say so by overriding this, which
   * is what gets them a label over the picture for free.
   *
   * <p>
   * The default is the cautious one: a plot that says nothing is assumed to have handled it, so a
   * new plot cannot silently overwrite its own labels.
   */
  protected boolean readsArgumentWrapper() {
    return true;
  }

  /**
   * The primitives, with one label over all of them when the plot did not read the wrapper itself.
   *
   * <p>
   * A field or raster plot draws its data as one picture, so the only level a label can sit at is
   * the whole of it. The plots that read their data point by point have already placed their labels
   * and say so through {@link #readsArgumentWrapper()}.
   */
  protected IExpr labelledContent(IAST graphicsPrimitives, IAST plotAST) {
    if (readsArgumentWrapper() || plotAST == null || plotAST.size() <= 1) {
      return graphicsPrimitives;
    }
    return PlotWrapper.of(plotAST.arg1()).wrapTooltip(graphicsPrimitives);
  }

  /**
   * A list of 2D points whose coordinates are not lists themselves.
   *
   * <p>
   * {@link IAST#isListOfPoints(int)} only asks for pairs, so two datasets of two points each -
   * <code>{{{0, 1}, {1, 2}}, {{0, 3}, {1, 1}}}</code> - pass for a list of two "points" with lists
   * for coordinates, and read that way nothing at all was drawn.
   */
  /**
   * <code>PlotLayout -&gt; "Row"</code> or <code>"Column"</code>: one plot per dataset.
   *
   * @return the plots laid out, or {@link F#NIL} when the layout overlays the datasets
   */
  protected static @AllowNIL IExpr plotLayoutPanels(IExpr data, IAST originalAST,
      EvalEngine engine) {
    IExpr layout = PlotLayouts.layout(originalAST);
    if (PlotLayouts.isPanels(layout) && isListOfDatasets(data)) {
      return PlotLayouts.panels(layout, originalAST, (IAST) data, engine);
    }
    return F.NIL;
  }

  /**
   * The call with its datasets stacked when <code>PlotLayout -&gt; "Stacked"</code> or
   * <code>"Percentile"</code> asks for it, otherwise the call itself.
   */
  protected static IAST withStackedDatasets(IAST ast, IAST originalAST) {
    IExpr data = ast.arg1();
    if (!isListOfDatasets(data)) {
      return ast;
    }
    IAST stacked = PlotLayouts.stacked(PlotLayouts.layout(originalAST), data);
    return stacked.isPresent() ? ast.setAtCopy(1, stacked) : ast;
  }

  /**
   * Several datasets: a list of at least two lists which is no list of plain points, so that
   * <code>PlotLayout</code> has curves to stack or to lay out.
   */
  static boolean isListOfDatasets(IExpr data) {
    if (!data.isList() || data.argSize() < 2) {
      return false;
    }
    IAST list = (IAST) data;
    return list.forAll(x -> x.isList()) && !isListOfPlainPoints(list);
  }

  private static boolean isListOfPlainPoints(IAST list) {
    if (!list.isListOfPoints(2)) {
      return false;
    }
    for (int i = 1; i < list.size(); i++) {
      IExpr point = list.get(i).stripDisplayWrappers();
      if (point.first().isList() || point.second().isList()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The graphics options of a list plot: the positional options, then <code>PlotMarkers</code>,
   * <code>Mesh</code>, <code>ColorFunction</code>, the plot theme and the pass-through options of
   * the call.
   *
   * @param options the positional option values
   * @param originalAST the call with all its options
   * @param engine the evaluation engine
   */
  protected GraphicsOptions listPlotGraphicsOptions(final IExpr[] options, IAST originalAST,
      final EvalEngine engine) {
    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);
    // PlotMarkers and Mesh are family options appended after the positional block, so they
    // are read from the call rather than by index
    graphicsOptions
        .setPlotMarkers(GraphicsOptions.optionValue(originalAST, S.PlotMarkers, S.None));
    graphicsOptions.setMesh(GraphicsOptions.optionValue(originalAST, S.Mesh, S.None));
    graphicsOptions.readColorFunction(originalAST);
    graphicsOptions.applyPlotTheme(originalAST);
    graphicsOptions.readPassThroughOptions(originalAST);
    return graphicsOptions;
  }

  /**
   * A list plot on logarithmic axes, for <code>ListLogPlot</code>, <code>ListLogLinearPlot</code>
   * and <code>ListLogLogPlot</code>. The points are generated unscaled; the graphics carries the
   * option <code>$Scaling -&gt; scaling</code>, which the renderers apply.
   *
   * @param scaling <code>{xScaling, yScaling}</code>, each <code>None</code> or <code>"Log"</code>
   *        (the natural logarithm)
   */
  protected IExpr logScaledListPlot(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST, IExpr scaling) {
    ast = withQuantityMagnitudes(withDatasetRows(ast), originalAST, engine);
    if (argSize > 0 && argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }
    if (ast.argSize() >= 1 && ast.arg1().isAtom() && !ast.arg1().isAssociation()
        && !ast.arg1().isSparseArray()) {
      // `1` is not a list of numbers or pairs of numbers.
      return Errors.printMessage(ast.topHead(), "lpn", F.List(ast.arg1()), engine);
    }

    // Use standard options initially (no data transformation)
    GraphicsOptions graphicsOptions = listPlotGraphicsOptions(options, originalAST, engine);
    if (ast.argSize() >= 1 && ast.arg1().isEmptyList()) {
      graphicsOptions.addPadding();
      graphicsOptions.addOption(F.Rule(S.$Scaling, scaling));
      return withEmptyPlotRange(createGraphicsFunction(F.CEmptyList, graphicsOptions, ast),
          originalAST, logAxes(scaling));
    }

    // Generate raw points
    IAST graphicsPrimitives = listPlot(ast, options, graphicsOptions, engine);
    if (graphicsPrimitives.isPresent()) {
      graphicsOptions.addPadding();
      // Force the scaling option into the output Graphics object
      graphicsOptions.addOption(F.Rule(S.$Scaling, scaling));
      return createGraphicsFunction(graphicsPrimitives, graphicsOptions, ast);
    }
    return F.NIL;
  }

  protected IExpr createGraphicsFunction(IAST graphicsPrimitives, GraphicsOptions graphicsOptions,
      IAST plotAST) {
    IAST expressionsRule = checkForExpressionsLegend(plotAST.arg1(), graphicsOptions);
    if (expressionsRule.isPresent()) {
      graphicsOptions.addOption(expressionsRule);
    }

    if (graphicsOptions.filling() != S.None) {
      try {
        IAST callAST = graphicsOptions.callAST() != null ? graphicsOptions.callAST() : plotAST;
        IExpr fillingStyle = graphicsOptions.fillingStyle();
        if (fillingStyle == null || fillingStyle.isAutomatic()) {
          // a plot whose option block has no slot for it still takes the rule of the call
          fillingStyle = GraphicsOptions.optionValue(callAST, S.FillingStyle, S.Automatic);
        }
        // the PlotRange the plot was called with places Bottom and Top
        IExpr plotRange = GraphicsOptions.optionValue(callAST, S.PlotRange, S.Automatic);
        if (plotRange.isAutomatic()) {
          plotRange = graphicsOptions.plotRange();
        }
        IAST newPrimitives = processFilling(graphicsPrimitives, graphicsOptions.filling(),
            fillingStyle, 0.0, graphicsOptions.effectiveYScale(), plotRange);
        graphicsPrimitives = newPrimitives;
      } catch (RuntimeException rex) {
      }
    }
    graphicsPrimitives = withoutHiddenCurves(graphicsPrimitives);
    if (clipsCurvesToPlotRange()) {
      // the fillings above were made from the whole curves; only the lines are cut
      IAST callAST = graphicsOptions.callAST() != null ? graphicsOptions.callAST() : plotAST;
      double[] bounds = org.matheclipse.core.graphics.CurveClipper
          .verticalBounds(GraphicsOptions.optionValue(callAST, S.PlotRange, S.Automatic));
      if (bounds != null) {
        double[][] all = org.matheclipse.core.graphics.svg.SvgGraphics2D
            .plotRange(F.Graphics(graphicsPrimitives, F.Rule(S.PlotRange, S.All)));
        double[][] automatic = org.matheclipse.core.graphics.svg.SvgGraphics2D
            .plotRange(F.Graphics(graphicsPrimitives, F.Rule(S.PlotRange, S.Automatic)));
        graphicsOptions.setUncutRange(
            all == null || automatic == null ? null : new double[][] {all[0], automatic[1]});
        graphicsPrimitives = org.matheclipse.core.graphics.CurveClipper.clip(graphicsPrimitives,
            bounds, GraphicsOptions.optionValue(callAST, S.ClippingStyle, S.None));
      }
    }

    IASTAppendable result = graphicsOptions.graphics(labelledContent(graphicsPrimitives, plotAST));
    // System.out.println(result);
    return GraphicsOptions.legended(result, graphicsOptions.getColorIndex() == 1);
  }

  /**
   * Whether the curves of this plot are cut at an explicit vertical <code>PlotRange</code> of the
   * call, see {@link org.matheclipse.core.graphics.CurveClipper}.
   */
  protected boolean clipsCurvesToPlotRange() {
    return false;
  }

  /**
   * The primitives without the curves {@link #plot} kept only for the fillings, which are marked
   * <code>Invisible(...)</code> at the top level.
   */
  private static IAST withoutHiddenCurves(IAST graphicsPrimitives) {
    if (graphicsPrimitives.isList() && graphicsPrimitives.exists(x -> x.isAST(S.Invisible, 2))) {
      return graphicsPrimitives.select(x -> !x.isAST(S.Invisible, 2));
    }
    return graphicsPrimitives;
  }

  protected static IAST plot(IAST plot, IExpr[] options, GraphicsOptions graphicsOptions,
      EvalEngine engine) {
    if (plot.size() < 2) {
      return F.NIL;
    }

    IExpr arg1 = plot.arg1();
    if (!arg1.isList()) {
      arg1 = engine.evaluate(arg1);
    }
    if (arg1.isAssociation()) {
      IAssociation assoc = ((IAssociation) arg1);
      arg1 = assoc.matrixOrList();
    }

    IExpr plotStyle = options[GraphicsOptions.X_PLOTSTYLE];

    // a wrapper around one dataset says how that whole curve is shown, so it comes off before the
    // shape is judged and goes back on around everything the curve drew
    PlotWrapper[] curveWrappers = null;
    if (arg1.isList()) {
      IAST outer = (IAST) arg1;
      curveWrappers = new PlotWrapper[outer.size()];
      IASTAppendable stripped = F.ListAlloc(outer.argSize());
      boolean anyWrapper = false;
      for (int j = 1; j < outer.size(); j++) {
        curveWrappers[j] = PlotWrapper.of(outer.get(j));
        stripped.append(curveWrappers[j].datum);
        anyWrapper |= !curveWrappers[j].isPlain();
      }
      if (anyWrapper) {
        arg1 = stripped;
      }
    }

    if (arg1.isListOfLists()) {
      IAST listOfLists = (IAST) arg1;
      final IASTAppendable graphicsPrimitives = F.ListAlloc();
      // the curves one function of a plot drew share its style
      final int[] groups = graphicsOptions.curveGroups() != null
          && graphicsOptions.curveGroups().length == listOfLists.size()
              ? graphicsOptions.curveGroups()
              : null;
      final int groupCount = groups == null ? listOfLists.argSize() : groups[groups.length - 1];
      IAST groupColor = null;
      for (int j = 1; j < listOfLists.size(); j++) {
        IAST curveData = (IAST) listOfLists.get(j);
        PlotWrapper curveWrapper =
            curveWrappers != null && j < curveWrappers.length ? curveWrappers[j] : null;
        final int group = groups == null ? j : groups[j];
        IAST defaultColor = groupColor != null && group == groups[j - 1] ? groupColor
            : graphicsOptions.nextCurveStyle();
        groupColor = groups == null ? null : defaultColor;
        IExpr style = defaultColor;
        // a curve styled None isn't drawn, but a filling toward it still is
        boolean hidden = false;
        if (!plotStyle.isNone()) {
          IExpr userStyle = GraphicsOptions.curvePlotStyle(plotStyle, group - 1, groupCount);
          hidden = userStyle.isNone();
          if (!hidden) {
            style = GraphicsOptions.withUserStyle(defaultColor, userStyle);
          }
        }
        // when this curve carries a tooltip or is hidden its primitives are gathered so the label
        // can enclose them; otherwise they go straight into the shared list, as they always did
        final IASTAppendable curvePrimitives =
            hidden || (curveWrapper != null && curveWrapper.hasTooltip()) ? F.ListAlloc()
                : graphicsPrimitives;

        Function<IExpr, IExpr> xFunction = graphicsOptions.xFunction();
        Function<IExpr, IExpr> yFunction = graphicsOptions.yFunction();

        boolean isSegmented = false;
        if (curveData.size() > 1 && curveData.arg1().isList()) {
          IAST firstElem = (IAST) curveData.arg1();
          if (firstElem.size() > 1 && firstElem.arg1().isList()) {
            isSegmented = true;
          }
        }

        if (isSegmented) {
          for (int k = 1; k < curveData.size(); k++) {
            IAST segment = (IAST) curveData.get(k);
            sequencePointListPlot(curvePrimitives, segment, graphicsOptions, style, xFunction,
                yFunction, engine);
          }
        } else {
          if (curveData.isListOfPoints(2)) {
            sequencePointListPlot(curvePrimitives, curveData, graphicsOptions, style, xFunction,
                yFunction, engine);
          } else {
            sequenceYValuesListPlot(curvePrimitives, curveData, graphicsOptions, style, engine);
          }
        }
        if (curvePrimitives != graphicsPrimitives && curvePrimitives.argSize() > 0) {
          // the hidden curve stays in place, so the fillings can still find it by its number;
          // createGraphicsFunction removes it afterwards
          graphicsPrimitives.append(hidden ? F.unaryAST1(S.Invisible, curvePrimitives)
              : F.binaryAST2(S.Tooltip, curvePrimitives, curveWrapper.tooltip));
        }
      }
      return graphicsPrimitives;
    }

    return F.NIL;
  }

  protected static IAST listPlot(IAST plot, IExpr[] options, GraphicsOptions graphicsOptions,
      EvalEngine engine) {
    if (plot.size() < 2) {
      return F.NIL;
    }
    IExpr joinedSpec = options[GraphicsOptions.X_JOINED];
    if (joinedSpec.isTrue()) {
      graphicsOptions.setJoined(true);
    }
    graphicsOptions.setScalingFunctions(options);

    IExpr arg1 = plot.arg1();
    if (!arg1.isList()) {
      arg1 = engine.evaluate(arg1);
    }
    if (arg1.isAssociation()) {
      IAssociation assoc = ((IAssociation) arg1);
      arg1 = assoc.matrixOrList();
    }

    IExpr plotStyle = options[GraphicsOptions.X_PLOTSTYLE];

    // a wrapper around the whole dataset comes off before its shape is judged, and its label goes
    // back on around everything the dataset drew
    PlotWrapper dataWrapper = PlotWrapper.of(arg1);
    if (!dataWrapper.isPlain()) {
      arg1 = dataWrapper.datum;
    }

    if (arg1.isNonEmptyList()) {
      final IASTAppendable graphicsPrimitives = F.ListAlloc();
      IAST pointList = (IAST) arg1;
      if (pointList.isList()) {
        // DataRange -> All reads every list as values, even a list of pairs
        final boolean allValues = graphicsOptions.dataRange() == S.All;
        if (!allValues && isListOfPlainPoints(pointList)) {
          IAST defaultColor = graphicsOptions.nextCurveStyle();
          IExpr style = defaultColor;
          if (plotStyle.isPresent() && plotStyle != S.None) {
            IExpr userStyle = GraphicsOptions.curvePlotStyle(plotStyle, 0, 1);
            style = GraphicsOptions.withUserStyle(defaultColor, userStyle);
          }

          Function<IExpr, IExpr> xFunction = graphicsOptions.xFunction();
          Function<IExpr, IExpr> yFunction = graphicsOptions.yFunction();
          sequencePointListPlot(graphicsPrimitives, pointList, graphicsOptions, style, xFunction,
              yFunction, engine);
          return dataWrapper.hasTooltip()
              ? F.List(F.binaryAST2(S.Tooltip, graphicsPrimitives, dataWrapper.tooltip))
              : graphicsPrimitives;
        }
        // each of several datasets may be wrapped in its own right, so the wrappers come off
        // before the shape is judged and each label goes back on around what that dataset drew
        IASTAppendable strippedLists = null;
        PlotWrapper[] datasetWrappers = null;
        if (pointList.isList()) {
          datasetWrappers = new PlotWrapper[pointList.size()];
          strippedLists = F.ListAlloc(pointList.argSize());
          boolean anyWrapper = false;
          for (int i = 1; i < pointList.size(); i++) {
            datasetWrappers[i] = PlotWrapper.of(pointList.get(i));
            strippedLists.append(datasetWrappers[i].datum);
            anyWrapper |= !datasetWrappers[i].isPlain();
          }
          if (anyWrapper && strippedLists.isListOfLists()) {
            pointList = strippedLists;
          } else {
            datasetWrappers = null;
          }
        }
        if (pointList.isListOfLists()) {
          IAST listOfLists = pointList;
          for (int i = 1; i < listOfLists.size(); i++) {
            pointList = (IAST) listOfLists.get(i);

            IAST defaultColor = graphicsOptions.nextCurveStyle();
            IExpr style = defaultColor;
            if (plotStyle.isPresent() && plotStyle != S.None) {
              IExpr userStyle =
                  GraphicsOptions.curvePlotStyle(plotStyle, i - 1, listOfLists.argSize());
              style = GraphicsOptions.withUserStyle(defaultColor, userStyle);
            }

            if (joinedSpec.isList() && joinedSpec.argSize() > 0) {
              // Joined -> {b1, b2, ...}: one flag per dataset, cycled
              graphicsOptions
                  .setJoined(joinedSpec.get((i - 1) % joinedSpec.argSize() + 1).isTrue());
            }
            PlotWrapper each =
                datasetWrappers != null && i < datasetWrappers.length ? datasetWrappers[i] : null;
            final IASTAppendable into =
                each != null && each.hasTooltip() ? F.ListAlloc() : graphicsPrimitives;
            if (!allValues && pointList.isListOfPoints(2)) {
              Function<IExpr, IExpr> xFunction = graphicsOptions.xFunction();
              Function<IExpr, IExpr> yFunction = graphicsOptions.yFunction();
              sequencePointListPlot(into, pointList, graphicsOptions, style, xFunction, yFunction,
                  engine);
            } else {
              sequenceYValuesListPlot(into, pointList, graphicsOptions, style, engine);
            }
            if (into != graphicsPrimitives && into.argSize() > 0) {
              graphicsPrimitives.append(F.binaryAST2(S.Tooltip, into, each.tooltip));
            }
          }
          return dataWrapper.hasTooltip()
              ? F.List(F.binaryAST2(S.Tooltip, graphicsPrimitives, dataWrapper.tooltip))
              : graphicsPrimitives;
        }

      }
      IAST defaultColor = graphicsOptions.nextCurveStyle();
      IExpr style = defaultColor;
      if (plotStyle.isPresent() && plotStyle != S.None) {
        IExpr userStyle = GraphicsOptions.curvePlotStyle(plotStyle, 0, 1);
        style = GraphicsOptions.withUserStyle(defaultColor, userStyle);
      }

      sequenceYValuesListPlot(graphicsPrimitives, pointList, graphicsOptions, style, engine);
      return dataWrapper.hasTooltip()
          ? F.List(F.binaryAST2(S.Tooltip, graphicsPrimitives, dataWrapper.tooltip))
          : graphicsPrimitives;
    }
    return F.NIL;
  }

  private static void sequencePointListPlot(IASTAppendable graphicsPrimitives, IAST pointList,
      GraphicsOptions graphicsOptions, IExpr style, Function<IExpr, IExpr> xFunction,
      Function<IExpr, IExpr> yFunction, EvalEngine engine) {
    double[] boundingbox = graphicsOptions.boundingBox();
    if (pointList.size() > 1) {
      IAST lastPoint = F.NIL;
      IAST lastArg = F.NIL;
      boolean isConnected = false;
      int start = Integer.MAX_VALUE;
      for (int i = 1; i < pointList.size(); i++) {
        IExpr arg = pointList.get(i);
        IAST point = getPoint2D(arg);
        if (!point.isPresent() || isNonReal(point.arg1(), point.arg2())) {
          continue;
        }
        lastArg = (IAST) arg;
        lastPoint = point;
        start = i + 1;
        break;
      }

      if (start < Integer.MAX_VALUE && lastPoint.isPresent()) {
        xBoundingBox(boundingbox, xFunction.apply(lastPoint.arg1()), engine);
        yBoundingBox(boundingbox, yFunction.apply(lastPoint.arg2()), engine);

        final int styleStart = graphicsPrimitives.size();
        if (style.isPresent()) {
          if (style.isList()) {
            graphicsPrimitives.appendArgs((IAST) style);
          } else {
            graphicsPrimitives.append(style);
          }
        }
        final int styleEnd = graphicsPrimitives.size();
        setMeshRange(graphicsOptions, pointList);

        // a line of a single point has the point twice
        IASTAppendable pointPrimitives = F.ListAlloc(F.allocAtMost(pointList.size() - start + 1L));
        IASTAppendable graphicsExtraPrimitives = F.ListAlloc();
        // joined data of a single point, without gaps, is a line from the point to itself
        boolean lone = graphicsOptions.isJoined() && pointList.argSize() == 1;
        for (int i = start; i < pointList.size(); i++) {
          IExpr arg = pointList.get(i);
          IAST point = getPoint2D(arg);
          if (!point.isPresent() || isNonReal(point.arg1(), point.arg2())) {
            // If lastPoint was isolated, render it now before breaking
            if (!isConnected && lastPoint.isPresent()) {
              addPoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox,
                  engine, lastPoint, lastArg, xFunction, yFunction);
            }

            // a gap splits a line, the points stay one primitive
            if (graphicsOptions.isJoined()) {
              appendPoints(graphicsPrimitives, pointPrimitives, graphicsOptions);
              pointPrimitives = F.ListAlloc();
            }
            isConnected = false;
            lastPoint = F.NIL;
            continue;
          }
          IExpr xValue = xFunction.apply(point.arg1());
          IExpr yValue = yFunction.apply(point.arg2());
          if (!isConnected && lastPoint.isPresent()) {
            addPoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
                lastPoint, lastArg, xFunction, yFunction);

            if (xBoundingBox(boundingbox, xValue, engine)
                && yBoundingBox(boundingbox, yValue, engine)) {
              addSinglePoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox,
                  engine, xValue, yValue, (IAST) arg);
              isConnected = true;
              continue;
            }
          }
          if (isConnected) {
            if (xBoundingBox(boundingbox, xValue, engine)
                && yBoundingBox(boundingbox, yValue, engine)) {
              addSinglePoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox,
                  engine, xValue, yValue, (IAST) arg);
            }
          }
          lastPoint = point;
          lastArg = (IAST) arg;
        }
        if (!isConnected && lastPoint.isPresent()) {
          addPoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
              lastPoint, lastArg, xFunction, yFunction);
        }

        if (lone && pointPrimitives.argSize() == 1) {
          pointPrimitives.append(pointPrimitives.arg1());
        }
        appendPoints(graphicsPrimitives, pointPrimitives, graphicsOptions);
        if (graphicsExtraPrimitives.argSize() > 0) {
          graphicsPrimitives.append(graphicsExtraPrimitives);
        }
        if (graphicsPrimitives.size() == styleEnd && styleEnd > styleStart) {
          // nothing was drawn, as for a single point of joined data: no style without a primitive
          graphicsPrimitives.removeRange(styleStart, styleEnd);
        }
      }
    }
  }

  /** The range of x of all points of a curve, which <code>Mesh -&gt; n</code> divides evenly. */
  private static void setMeshRange(GraphicsOptions graphicsOptions, IAST pointList) {
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    if (graphicsOptions.hasEvenMesh() && isLinearScale(graphicsOptions.xScale())
        && isLinearScale(graphicsOptions.yScale())) {
      for (IExpr arg : pointList) {
        final IAST point = getPoint2D(arg);
        if (point.isPresent() && !isNonReal(point.arg1(), point.arg2())) {
          final double x = point.arg1().evalfNaN();
          min = Math.min(min, x);
          max = Math.max(max, x);
        }
      }
    }
    graphicsOptions.setMeshRange(min, max);
  }

  /**
   * Append the points as one primitive; a point of joined data next to a gap, with no neighbour to
   * be joined to, isn't drawn.
   */
  private static void appendPoints(IASTAppendable graphicsPrimitives, IASTAppendable points,
      GraphicsOptions graphicsOptions) {
    if (points.argSize() > (graphicsOptions.isJoined() ? 1 : 0)) {
      graphicsPrimitives.append(graphicsOptions.addPoints(points));
    }
  }

  /**
   * Add the single point <code>point</code> of the datum <code>arg</code> if it lies inside the
   * bounding box.
   */
  private static void addPoint(GraphicsOptions graphicsOptions, IASTAppendable pointPrimitives,
      IASTAppendable graphicsExtraPrimitives, double[] boundingbox, EvalEngine engine, IAST point,
      IAST arg, Function<IExpr, IExpr> xFunction, Function<IExpr, IExpr> yFunction) {
    IExpr x = xFunction.apply(point.arg1());
    IExpr y = yFunction.apply(point.arg2());
    if (xBoundingBox(boundingbox, x, engine) && yBoundingBox(boundingbox, y, engine)) {
      addSinglePoint(graphicsOptions, pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
          x, y, arg);
    }
  }

  protected static IAST getPoint2D(IExpr arg) {
    if (arg.isList2()) {
      return (IAST) arg;
    }
    // a display wrapper says how the point is shown, not where it is
    IExpr datum = arg.stripDisplayWrappers();
    return datum.isList2() ? (IAST) datum : F.NIL;
  }

  protected static IExpr getPointY(IExpr arg) {
    return arg.stripDisplayWrappers();
  }

  private static void sequenceYValuesListPlot(IASTAppendable graphicsPrimitives, IAST pointList,
      GraphicsOptions graphicsOptions, IExpr style, EvalEngine engine) {
    double[] boundingbox = graphicsOptions.boundingBox();
    Function<IExpr, IExpr> xFunction = graphicsOptions.xFunction();
    Function<IExpr, IExpr> yFunction = graphicsOptions.yFunction();

    // Support DataRange -> {min, max}
    IExpr dataRange = graphicsOptions.dataRange();
    double drMin = 1.0;
    double drMax = pointList.argSize();
    boolean useDataRange = false;
    if (dataRange.isList2()) {
      drMin = ((IAST) dataRange).arg1().evalfNaN();
      drMax = ((IAST) dataRange).arg2().evalfNaN();
      useDataRange = !Double.isNaN(drMin) && !Double.isNaN(drMax);
    }

    double startX = useDataRange ? drMin : 1.0;
    double endX = useDataRange ? drMax : (double) pointList.argSize();
    final boolean linear =
        isLinearScale(graphicsOptions.xScale()) && isLinearScale(graphicsOptions.yScale());
    graphicsOptions.setMeshRange(linear ? startX : Double.NaN, endX);

    xBoundingBox(boundingbox, xFunction.apply(F.num(startX)), engine);
    xBoundingBox(boundingbox, xFunction.apply(F.num(endX)), engine);

    final int styleStart = graphicsPrimitives.size();
    if (style.isPresent()) {
      if (style.isList()) {
        graphicsPrimitives.appendArgs((IAST) style);
      } else {
        graphicsPrimitives.append(style);
      }
    }
    final int styleEnd = graphicsPrimitives.size();

    IExpr lastPoint = F.NIL;
    IExpr lastArg = F.NIL;
    int lastPosition = -1;
    boolean isConnected = false;
    int start = Integer.MAX_VALUE;
    for (int i = 1; i < pointList.size(); i++) {
      IExpr arg = pointList.get(i);
      IExpr currentPointY = getPointY(arg);
      if (isNonReal(currentPointY)) {
        continue;
      }
      lastArg = arg;
      lastPoint = currentPointY;
      lastPosition = i;
      start = i + 1;
      break;
    }
    if (start < Integer.MAX_VALUE) {
      yBoundingBox(boundingbox, yFunction.apply(lastPoint), engine);
      IASTAppendable pointPrimitives = F.ListAlloc(F.allocAtMost(pointList.size() - start + 1L));
      IASTAppendable graphicsExtraPrimitives = F.ListAlloc();

      int count = pointList.argSize();
      // joined data of a single value, without gaps, is a line from the point to itself
      boolean lone = graphicsOptions.isJoined() && pointList.argSize() == 1;

      for (int i = start; i < pointList.size(); i++) {
        IExpr arg = pointList.get(i);
        IExpr currentPointY = getPointY(arg);

        // Calculate X
        double xPrevRaw =
            useDataRange ? (drMin + (lastPosition - 1) * (drMax - drMin) / Math.max(1, count - 1))
                : lastPosition;
        double xCurrRaw =
            useDataRange ? (drMin + (i - 1) * (drMax - drMin) / Math.max(1, count - 1)) : i;
        if (count <= 1 && useDataRange) {
          xPrevRaw = drMin;
          xCurrRaw = drMin;
        }

        if (isNonReal(currentPointY)) {
          // If lastPoint was isolated (valid but not connected to anything), draw it now
          if (!isConnected && lastPoint.isPresent()) {
            addIndexedYPoint(pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
                xFunction.apply(F.num(xPrevRaw)), yFunction.apply(lastPoint), lastArg);
          }

          // a gap splits a line, the points stay one primitive
          if (graphicsOptions.isJoined()) {
            appendPoints(graphicsPrimitives, pointPrimitives, graphicsOptions);
            pointPrimitives = F.ListAlloc();
          }
          lastArg = F.NIL;
          lastPoint = F.NIL;
          isConnected = false;
          continue;
        }

        if (!isConnected && lastPoint.isPresent()) {
          addIndexedYPoint(pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
              xFunction.apply(F.num(xPrevRaw)), yFunction.apply(lastPoint), lastArg);
          addIndexedYPoint(pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
              xFunction.apply(F.num(xCurrRaw)), yFunction.apply(currentPointY), arg);
          isConnected = true;
          continue;
        }
        if (isConnected) {
          addIndexedYPoint(pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
              xFunction.apply(F.num(xCurrRaw)), yFunction.apply(currentPointY), arg);
        }
        lastArg = arg;
        lastPoint = currentPointY;
        lastPosition = i;
      }
      if (!isConnected && lastPoint.isPresent()) {
        double xLastRaw =
            useDataRange ? (drMin + (lastPosition - 1) * (drMax - drMin) / Math.max(1, count - 1))
                : lastPosition;
        addIndexedYPoint(pointPrimitives, graphicsExtraPrimitives, boundingbox, engine,
            xFunction.apply(F.num(xLastRaw)), yFunction.apply(lastPoint), lastArg);
      }

      if (lone && pointPrimitives.argSize() == 1) {
        pointPrimitives.append(pointPrimitives.arg1());
      }
      appendPoints(graphicsPrimitives, pointPrimitives, graphicsOptions);
      if (graphicsExtraPrimitives.argSize() > 0) {
        graphicsPrimitives.append(graphicsExtraPrimitives);
      }
    }
    if (graphicsPrimitives.size() == styleEnd && styleEnd > styleStart) {
      // nothing was drawn, as for values alone between gaps: no style without a primitive
      graphicsPrimitives.removeRange(styleStart, styleEnd);
    }
  }

  private static boolean addSinglePoint(GraphicsOptions graphicsOptions,
      IASTAppendable pointPrimitives, IASTAppendable graphicsExtraPrimitives, double[] boundingbox,
      EvalEngine engine, IExpr xScaled, IExpr yScaled, IAST arg) {
    IExpr x = realOrUncertain(xScaled);
    IExpr y = realOrUncertain(yScaled);
    if (x != null && y != null) {
      if (xBoundingBox(boundingbox, x, engine) && yBoundingBox(boundingbox, y, engine)) {
        IAST scaledPoint = F.List(x, y);
        // the scaling functions rebuild the point, so anything the sampler recorded about it -
        // the parameter of a parametric curve - has to follow it here or it is lost
        graphicsOptions.carryPointParameters(arg, scaledPoint);
        pointPrimitives.append(scaledPoint);
        if (arg.isAST(S.Labeled, 3)) {
          // Manual Text creation with offset
          IExpr label = arg.arg2();
          // Text[label, {x,y}, {0, -1.5}]
          graphicsExtraPrimitives
              .append(F.function(S.Text, label, scaledPoint, F.List(F.C0, F.num(-1.5))));
        } else if (arg.isAST(S.Style, 3)) {
          IASTMutable styledPoint = arg.setAtCopy(1, F.Point(scaledPoint));
          graphicsExtraPrimitives.append(styledPoint);
        }
        appendHitTarget(graphicsExtraPrimitives, graphicsOptions, arg, scaledPoint);
        return true;
      }
    }
    return false;
  }

  /**
   * A transparent mark over a tooltipped point, so there is something to hover.
   *
   * <p>
   * The point itself stays in the bulk primitive that carries the whole dataset - taking it out
   * would cost it its colour function, its mesh spacing, its share of the bounding box and the
   * parameter a parametric curve recorded on it. So the tooltip goes on a mark of its own, laid
   * over the drawn one. It is a {@code Point} rather than a {@code Disk} because a point size is
   * resolved in pixels: a disk radius is in data units and would come out as a scale dependent
   * ellipse on any plot whose axes differ. It is invisible but still answers a hover, because the
   * renderer writes a fully transparent fill rather than no fill at all, and SVG hit tests a
   * painted fill whatever its opacity.
   *
   * @param graphicsOptions the plot's options, for the drawn point size; may be {@code null}
   * @param arg the datum as written, which is where the tooltip is read from
   */
  protected static void appendHitTarget(IASTAppendable extraPrimitives,
      GraphicsOptions graphicsOptions, IExpr arg, IAST scaledPoint) {
    appendHitTargetFor(extraPrimitives, graphicsOptions, PlotWrapper.of(arg).tooltip, scaledPoint);
  }

  /**
   * The same, for a plot that has already taken the wrapper apart and holds the label by itself.
   *
   * @param label the tooltip text, or {@link F#NIL} to add nothing
   */
  protected static void appendHitTargetFor(IASTAppendable extraPrimitives,
      GraphicsOptions graphicsOptions, IExpr label, IAST scaledPoint) {
    if (label == null || !label.isPresent()) {
      return;
    }
    double drawn = graphicsOptions == null ? 0.0 : graphicsOptions.pointSize();
    // never smaller than the mark it covers, and large enough to be worth aiming at
    double hitSize = Math.max(drawn * 1.5, 0.02);
    extraPrimitives.append(F.binaryAST2(S.Tooltip, F.List(F.unaryAST1(S.Opacity, F.C0),
        F.unaryAST1(S.PointSize, F.num(hitSize)), F.Point(scaledPoint)), label));
  }

  protected static boolean addIndexedYPoint(IASTAppendable pointPrimitives,
      IASTAppendable textPrimitives, double[] boundingbox, EvalEngine engine, IExpr xScaled,
      IExpr yScaled, IExpr currentYPrimitive) {
    IExpr y = realOrUncertain(yScaled);
    if (y != null && yBoundingBox(boundingbox, yScaled, engine)) {
      if (currentYPrimitive.isAST(S.Labeled, 3)) {
        // Manual Text creation with offset
        IExpr label = currentYPrimitive.second();
        // Text[label, {x,y}, {0, -1.5}]
        textPrimitives
            .append(F.function(S.Text, label, F.List(xScaled, y), F.List(F.C0, F.num(-1.5))));
      } else if (currentYPrimitive.isASTSizeGE(S.Style, 2)) {
        IASTMutable styledPoint =
            ((IAST) currentYPrimitive).setAtCopy(1, F.Point(F.List(xScaled, y)));
        textPrimitives.append(styledPoint);
      }
      appendHitTarget(textPrimitives, null, currentYPrimitive, F.List(xScaled, y));
      pointPrimitives.append(F.List(xScaled, yScaled));
      return true;
    }
    return false;
  }


  protected static boolean isNonReal(IExpr point) {
    return point.isComplex() || point.isComplexNumeric() || point.isDirectedInfinity()
        || point.isIndeterminate() || point.isNone() || point.isAST(S.Missing)
        || realOrUncertain(point) == null;
  }

  protected static boolean isNonReal(IExpr lastPointX, IExpr lastPointY) {
    return isNonReal(lastPointX) || isNonReal(lastPointY);
  }

  /**
   * A real number, or an uncertain value ({@code Around}, {@code Interval}, {@code IntervalData})
   * kept as it is so the renderer can draw its interval markers; {@code null} for anything else.
   */
  protected static IExpr realOrUncertain(IExpr value) {
    IReal real = value.evalReal();
    if (real != null) {
      return real;
    }
    return UncertainValue.of(value) != null ? value : null;
  }

  /** Extend the {@code [lo, hi]} pair at {@code offset} to the limits of an uncertain value. */
  private static boolean uncertainBoundingBox(double[] boundingbox, int offset, IExpr value) {
    UncertainValue uncertain = UncertainValue.of(value);
    if (uncertain == null) {
      return false;
    }
    boundingbox[offset] = Math.min(boundingbox[offset], uncertain.lo);
    boundingbox[offset + 1] = Math.max(boundingbox[offset + 1], uncertain.hi);
    return true;
  }

  protected static boolean xBoundingBox(double[] boundingbox, IExpr xExpr, EvalEngine engine) {
    if (uncertainBoundingBox(boundingbox, 0, xExpr)) {
      return true;
    }
    try {
      double xValue = engine.evalDouble(xExpr);
      if (Double.isFinite(xValue)) {
        if (xValue < boundingbox[0]) {
          boundingbox[0] = xValue;
        }
        if (xValue > boundingbox[1]) {
          boundingbox[1] = xValue;
        }
      }
      return true;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return false;
  }

  protected static boolean yBoundingBox(double[] boundingbox, IExpr yExpr, EvalEngine engine) {
    if (uncertainBoundingBox(boundingbox, 2, yExpr)) {
      return true;
    }
    try {
      double yValue = engine.evalDouble(yExpr);
      if (Double.isFinite(yValue)) {
        if (yValue < boundingbox[2]) {
          boundingbox[2] = yValue;
        }
        if (yValue > boundingbox[3]) {
          boundingbox[3] = yValue;
        }
      }
      return true;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return false;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_INFINITY;
  }

  public static IASTAppendable[] pointsOfListPlot(final IAST ast, double[] minMax) {
    IExpr arg1 = ast.arg1();
    if (arg1.isVector() > 0) {
      double[] rowPoints = arg1.toDoubleVectorIgnore();
      if (rowPoints != null && rowPoints.length > 0) {
        IASTAppendable points = createPointsArray(rowPoints, minMax);
        return new IASTAppendable[] {points};
      }
    } else {
      if (arg1.isList()) {
        return pointsOfMatrix((IAST) arg1, minMax);
      }
    }
    return null;
  }

  public static IASTAppendable[] pointsOfMatrix(IAST tensor, double[] minMax) {
    IntArrayList dimensions = LinearAlgebraUtil.dimensions(tensor);
    if (dimensions.size() == 3 && dimensions.getInt(2) == 2) {
      IASTAppendable[] result = new IASTAppendable[tensor.argSize()];
      for (int i = 1; i < tensor.size(); i++) {
        result[i - 1] = listPlotMatrix(tensor.get(i), minMax);
      }
      return result;
    }
    if (dimensions.size() == 2 && dimensions.getInt(1) == 2) {
      IASTAppendable points = listPlotMatrix(tensor, minMax);
      return new IASTAppendable[] {points};
    }
    if (tensor.isListOfLists()) {
      IASTAppendable[] result = new IASTAppendable[tensor.argSize()];
      for (int i = 1; i < tensor.size(); i++) {
        double[] rowPoints = tensor.get(i).toDoubleVectorIgnore();
        if (rowPoints != null && rowPoints.length > 0) {
          IASTAppendable points = createPointsArray(rowPoints, minMax);
          result[i - 1] = points;
        } else {
          result[i - 1] = F.NIL;
        }
      }
      return result;
    }
    return null;
  }

  private static IASTAppendable createPointsArray(double[] allPoints, double[] minMax) {
    IASTAppendable points = F.NIL;
    if (0.0 < minMax[0]) {
      minMax[0] = 0.0;
    }
    if (allPoints.length > minMax[1]) {
      minMax[1] = allPoints.length;
    }
    if (0.0 < minMax[2]) {
      minMax[2] = 0.0;
    }

    points = F.ast(S.List, allPoints.length);

    for (int i = 0; i < allPoints.length; i++) {
      if (allPoints[i] > minMax[3]) {
        minMax[3] = allPoints[i];
      } else if (allPoints[i] < minMax[2]) {
        minMax[2] = allPoints[i];
      }
      points.append(F.list(F.num(i + 1), F.num(allPoints[i])));
    }
    return points;
  }

  private static IASTAppendable listPlotMatrix(IExpr arg1, double[] minMax) {
    double[][] allPoints = arg1.toDoubleMatrix();
    return listPlotMatrix(allPoints, minMax);
  }

  private static IASTAppendable listPlotMatrix(double[][] allPoints, double[] minMax) {
    IASTAppendable points = F.NIL;
    if (allPoints != null && allPoints.length > 0) {
      points = F.ListAlloc(allPoints.length);

      for (int i = 0; i < allPoints.length; i++) {
        for (int j = 0; j < allPoints[i].length; j++) {
          if (allPoints[i][j] > minMax[1]) {
            minMax[1] = allPoints[i][0];
          } else if (allPoints[i][j] < minMax[0]) {
            minMax[0] = allPoints[i][0];
          }
          if (allPoints[i][j] > minMax[3]) {
            minMax[3] = allPoints[i][1];
          } else if (allPoints[i][j] < minMax[2]) {
            minMax[2] = allPoints[i][1];
          }
        }
        points.append(F.list(F.num(allPoints[i][0]), F.num(allPoints[i][1])));
      }
    }
    return points;
  }

  protected GraphicsOptions setGraphicsOptions(final IExpr[] options, final EvalEngine engine) {
    return setGraphicsOptions(options, GraphicsOptions.listPlotDefaultOptionKeys(), engine);
  }

  /**
   * The graphics options of a call, including the ones the positional block does not carry.
   *
   * @param originalAST the unevaluated call, read for the options that are not positional
   */
  protected GraphicsOptions setGraphicsOptions(final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);
    graphicsOptions.forwardOptions(originalAST);
    return graphicsOptions;
  }

  protected GraphicsOptions setGraphicsOptions(final IExpr[] options,
      final IBuiltInSymbol[] optionSymbols, final EvalEngine engine) {
    GraphicsOptions graphicsOptions = new GraphicsOptions(engine);
    graphicsOptions.setGraphicOptions(optionSymbols, options, engine);
    return graphicsOptions;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.listPlotExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(),
            GraphicsOptions.listPlotDefaultOptionValues(false, false)));
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }

  protected static void extractCurvesRecursive(IExpr expr, List<CurveData> curves,
      IExpr currentColor) {
    if (expr.isList()) {
      IExpr localColor = currentColor;
      for (IExpr e : (IAST) expr) {
        if (GraphicsOptions.isBasicColor(e)) {
          localColor = e;
        } else if (e.isAST(S.Directive)) {
          localColor = directiveColor((IAST) e, localColor);
        } else {
          extractCurvesRecursive(e, curves, localColor);
        }
      }
      return;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      ISymbol head = ast.topHead();
      if (head == S.Line) {
        if (ast.arg1().isList()) {
          curves.add(new CurveData((IAST) ast.arg1(), currentColor, false));
        }
      } else if (head == S.Point) {
        if (ast.arg1().isList()) {
          curves.add(new CurveData((IAST) ast.arg1(), currentColor, true));
        }
      } else if (head == S.Style) {
        IExpr newColor = currentColor;
        for (int i = 2; i <= ast.size(); i++) {
          IExpr arg = ast.get(i);
          if (GraphicsOptions.isBasicColor(arg)) {
            newColor = arg;
          }
        }
        extractCurvesRecursive(ast.arg1(), curves, newColor);
      } else if (head == S.GraphicsGroup || head == S.Annotation || head == S.Tooltip
          || head == S.Invisible) {
        // a fully transparent group is a hover target rather than something drawn, so it has no
        // curve to fill under; without this the mark over a tooltipped point becomes a spurious
        // one point curve and the fill goes down to the axis beneath it
        if (!isTransparent(ast.arg1())) {
          extractCurvesRecursive(ast.arg1(), curves, currentColor);
        }
      }
    }
  }

  /**
   * The last colour of a directive, looking into nested directives too, or
   * <code>currentColor</code> if it has none.
   */
  private static IExpr directiveColor(IAST directive, IExpr currentColor) {
    IExpr color = currentColor;
    for (IExpr d : directive) {
      if (GraphicsOptions.isBasicColor(d)) {
        color = d;
      } else if (d.isAST(S.Directive)) {
        color = directiveColor((IAST) d, color);
      }
    }
    return color;
  }

  /** Whether these primitives are drawn with no ink at all, and so describe no curve. */
  private static boolean isTransparent(IExpr primitives) {
    if (!primitives.isList()) {
      return false;
    }
    IAST list = (IAST) primitives;
    for (int i = 1; i < list.size(); i++) {
      IExpr part = list.get(i);
      if (part.isAST(S.Opacity, 2) && part.first().isZero()) {
        return true;
      }
    }
    return false;
  }

  /** A stem, one line with machine coordinates, from every real point to the level y. */
  private static IExpr createStemsToBottom(IAST pts, double yBottom) {
    if (pts.argSize() < 1)
      return F.NIL;
    IASTAppendable stems = F.ListAlloc(pts.size());
    for (IExpr pt : pts) {
      if (pt.isList2()) {
        double x = pt.first().evalfNaN();
        double y = pt.second().evalfNaN();
        if (Double.isFinite(x) && Double.isFinite(y)) {
          stems.append(
              F.Line(F.List(F.List(F.num(x), F.num(y)), F.List(F.num(x), F.num(yBottom)))));
        }
      }
    }
    return stems;
  }

  /**
   * A stem from every point to the other curve at the same x, linear between the points of that
   * curve; points beyond the x range of the other curve have no stem. A curve which is not one of
   * increasing x is paired point by point.
   */
  private static IExpr createStemsBetween(IAST pts, IAST target) {
    double[][] c = increasingCurve(target);
    IASTAppendable stems = F.ListAlloc(pts.size());
    for (int i = 1; i < pts.size(); i++) {
      IExpr pt = pts.get(i);
      if (!pt.isList2()) {
        continue;
      }
      double x = pt.first().evalfNaN();
      double y = pt.second().evalfNaN();
      double yTarget = Double.NaN;
      if (c != null) {
        if (x >= c[0][0] && x <= c[0][c[0].length - 1]) {
          yTarget = interpolate(c, x);
        }
      } else if (i < target.size() && target.get(i).isList2()) {
        yTarget = target.get(i).second().evalfNaN();
      }
      if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(yTarget)) {
        stems.append(
            F.Line(F.List(F.List(F.num(x), F.num(y)), F.List(F.num(x), F.num(yTarget)))));
      }
    }
    return stems;
  }

  private static IExpr createPolygonBetween(IAST pts1, IAST pts2) {
    IExpr split = polygonsBetweenCrossings(pts1, pts2);
    if (split.isPresent()) {
      return split;
    }
    IASTAppendable polyPts = F.ListAlloc();
    polyPts.appendArgs(pts1);
    for (int i = pts2.size() - 1; i >= 1; i--)
      polyPts.append(pts2.get(i));
    return F.Polygon(polyPts);
  }

  /**
   * The area between two curves over increasing x as one polygon for each stretch between the
   * points where the curves cross, or {@link F#NIL} if they do not cross or are not both curves of
   * real points with increasing x.
   */
  private static IExpr polygonsBetweenCrossings(IAST pts1, IAST pts2) {
    double[][] c1 = increasingCurve(pts1);
    double[][] c2 = increasingCurve(pts2);
    if (c1 == null || c2 == null) {
      return F.NIL;
    }
    double from = Math.max(c1[0][0], c2[0][0]);
    double to = Math.min(c1[0][c1[0].length - 1], c2[0][c2[0].length - 1]);
    if (!(from < to)) {
      return F.NIL;
    }
    // the x of every point of either curve in the common range, in order
    java.util.TreeSet<Double> grid = new java.util.TreeSet<Double>();
    grid.add(from);
    grid.add(to);
    for (double[][] c : new double[][][] {c1, c2}) {
      for (double x : c[0]) {
        if (x > from && x < to) {
          grid.add(x);
        }
      }
    }
    List<Double> cuts = new ArrayList<Double>();
    int lastSign = 0;
    double lastX = Double.NaN;
    double lastD = Double.NaN;
    double lastZeroX = Double.NaN;
    for (double x : grid) {
      double d = interpolate(c1, x) - interpolate(c2, x);
      int sign = d > 0 ? 1 : (d < 0 ? -1 : 0);
      if (sign == 0) {
        if (Double.isNaN(lastZeroX)) {
          lastZeroX = x;
        }
      } else {
        if (lastSign != 0 && sign != lastSign) {
          // where the difference of the curves changes its sign
          cuts.add(Double.isNaN(lastZeroX) ? lastX + lastD / (lastD - d) * (x - lastX)
              : lastZeroX);
        }
        lastSign = sign;
        lastZeroX = Double.NaN;
      }
      lastX = x;
      lastD = d;
    }
    if (cuts.isEmpty()) {
      return F.NIL;
    }
    cuts.add(0, from);
    cuts.add(to);
    IASTAppendable polygons = F.ListAlloc(cuts.size());
    for (int k = 0; k + 1 < cuts.size(); k++) {
      double a = cuts.get(k);
      double b = cuts.get(k + 1);
      if (!(a < b)) {
        continue;
      }
      IASTAppendable polyPts = F.ListAlloc();
      appendStretch(polyPts, pts1, c1, a, b, false);
      appendStretch(polyPts, pts2, c2, a, b, true);
      polygons.append(F.Polygon(polyPts));
    }
    return polygons;
  }

  /** The x and y values of a curve of real points with strictly increasing x, or null. */
  private static double[][] increasingCurve(IAST pts) {
    int n = pts.argSize();
    if (n < 2) {
      return null;
    }
    double[][] c = new double[2][n];
    for (int i = 0; i < n; i++) {
      IExpr p = pts.get(i + 1);
      if (!p.isList2()) {
        return null;
      }
      c[0][i] = p.first().evalfNaN();
      c[1][i] = p.second().evalfNaN();
      if (!Double.isFinite(c[0][i]) || !Double.isFinite(c[1][i])
          || (i > 0 && !(c[0][i] > c[0][i - 1]))) {
        return null;
      }
    }
    return c;
  }

  /** The value of a curve at <code>x</code>, linear between its points. */
  private static double interpolate(double[][] c, double x) {
    double[] xs = c[0];
    int i = java.util.Arrays.binarySearch(xs, x);
    if (i >= 0) {
      return c[1][i];
    }
    int hi = -i - 1;
    if (hi <= 0) {
      return c[1][0];
    }
    if (hi >= xs.length) {
      return c[1][xs.length - 1];
    }
    int lo = hi - 1;
    return c[1][lo] + (x - xs[lo]) / (xs[hi] - xs[lo]) * (c[1][hi] - c[1][lo]);
  }

  /**
   * Append the points of a curve from <code>a</code> to <code>b</code>: the interpolated ends and
   * the points of the curve between them, backwards if <code>reverse</code>.
   */
  private static void appendStretch(IASTAppendable polyPts, IAST pts, double[][] c, double a,
      double b, boolean reverse) {
    IASTAppendable stretch = F.ListAlloc();
    stretch.append(F.List(F.num(a), F.num(interpolate(c, a))));
    for (int i = 0; i < c[0].length; i++) {
      if (c[0][i] > a && c[0][i] < b) {
        stretch.append(pts.get(i + 1));
      }
    }
    stretch.append(F.List(F.num(b), F.num(interpolate(c, b))));
    if (reverse) {
      for (int i = stretch.argSize(); i >= 1; i--) {
        polyPts.append(stretch.get(i));
      }
    } else {
      polyPts.appendArgs(stretch);
    }
  }

  /** True for the logarithmic y scalings the plot family uses. */
  protected static boolean isLogScale(String scale) {
    return scale != null && (scale.equalsIgnoreCase("Log") || scale.equalsIgnoreCase("Log10")
        || scale.equalsIgnoreCase("Log2"));
  }

  /** The smallest strictly positive y value across all curves, or 0 when there is none. */
  private static double smallestPositiveY(List<CurveData> curves) {
    return yStatistics(curves)[2];
  }

  /**
   * The smallest and largest finite y value of the curves and the smallest positive one:
   * <code>{min, max, smallestPositive}</code>, with {@code NaN} for min and max and 0 for the
   * smallest positive value when there is none.
   */
  private static double[] yStatistics(List<CurveData> curves) {
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    double smallestPositive = Double.MAX_VALUE;
    for (CurveData curve : curves) {
      for (int i = 1; i < curve.points.size(); i++) {
        IExpr point = curve.points.get(i);
        if (point.isList() && ((IAST) point).argSize() >= 2) {
          double y = ((IAST) point).arg2().evalfNaN();
          if (Double.isFinite(y)) {
            min = Math.min(min, y);
            max = Math.max(max, y);
            if (y > 0) {
              smallestPositive = Math.min(smallestPositive, y);
            }
          }
        }
      }
    }
    return new double[] {min <= max ? min : Double.NaN, min <= max ? max : Double.NaN,
        smallestPositive == Double.MAX_VALUE ? 0 : smallestPositive};
  }

  /**
   * @param yRange the bottom and the top of the plot range, the targets of <code>Bottom</code>
   *        and <code>Top</code>
   */
  private static void processFillingAction(int srcIndex, IExpr target, List<CurveData> curves,
      IASTAppendable out, IExpr globalStyle, double baseline, double[] yRange) {
    CurveData srcCurve = curves.get(srcIndex);
    IExpr styleToUse = globalStyle;
    if (target.isList2() && !(target.first().isInteger() && target.second().isInteger())
        && (target.first().isList() || target.first() == S.Axis || target.first() == S.Bottom
            || target.first() == S.Top || target.first().isReal())) {
      // i -> {target, style}: the fill to this target in its own style; a pair of styles is
      // the one below and the one above the target, of which the first is used
      IExpr style = target.second();
      if (style.isList2()) {
        style = style.first();
      }
      if (!style.isAutomatic() && !style.isNone()) {
        styleToUse = F.Directive(style, F.EdgeForm(F.None));
      }
      target = target.first();
    }
    if (styleToUse == null || styleToUse.isAutomatic()) {
      IExpr color = srcCurve.color != null ? srcCurve.color : S.Black;
      // the stems of points are drawn stronger than the areas below curves
      styleToUse = F.Directive(F.Opacity(srcCurve.isPoint ? 0.3 : 0.2), color,
          F.EdgeForm(F.None));
    }

    if (target.isList() && target.argSize() >= 1 && target.first().isInteger()) {
      int targetIndex = ((IAST) target).first().toIntDefault(0) - 1;
      if (targetIndex >= 0 && targetIndex < curves.size()) {
        IAST targetPoints = curves.get(targetIndex).points;
        out.append(F.List(styleToUse,
            srcCurve.isPoint ? createStemsBetween(srcCurve.points, targetPoints)
                : createPolygonBetween(srcCurve.points, targetPoints)));
      }
    } else {
      // the height the curve is filled to: the axis, the bottom or top of the plot range, or a
      // given value
      double level;
      if (target == S.Axis) {
        level = baseline;
      } else if (target == S.Bottom) {
        level = yRange[0];
      } else if (target == S.Top) {
        level = yRange[1];
      } else if (target.isReal()) {
        level = target.evalfNaN();
      } else {
        return;
      }
      if (!Double.isFinite(level)) {
        return;
      }
      if (srcCurve.isPoint) {
        out.append(F.List(styleToUse, createStemsToBottom(srcCurve.points, level)));
      } else {
        // where the curve leaves the plot range the polygon still reaches the level, so the
        // clipped picture stays filled across the whole domain
        out.append(F.List(styleToUse, createPolygonToBottom(srcCurve.points, level)));
      }
    }
  }

  /**
   * The bottom and top of the vertical plot range: each end of the y part of
   * <code>plotRange</code> which is given as a number, otherwise the smallest or largest y value
   * of the curves.
   */
  private static double[] verticalRange(IExpr plotRange, List<CurveData> curves) {
    double[] data = yStatistics(curves);
    double bottom = Double.NaN;
    double top = Double.NaN;
    if (plotRange != null) {
      if (plotRange.isReal()) {
        double r = Math.abs(plotRange.evalfNaN());
        bottom = -r;
        top = r;
      } else if (plotRange.isList2()) {
        // {ymin, ymax}, or {xrange, yrange}
        IExpr yPart = plotRange.first().isList() || plotRange.second().isList()
            ? plotRange.second()
            : plotRange;
        if (yPart.isList2()) {
          bottom = yPart.first().evalfNaN();
          top = yPart.second().evalfNaN();
        } else if (yPart.isReal()) {
          top = Math.abs(yPart.evalfNaN());
          bottom = -top;
        }
      }
    }
    if (Double.isFinite(bottom) && Double.isFinite(top) && bottom > top) {
      double t = bottom;
      bottom = top;
      top = t;
    }
    return new double[] {Double.isFinite(bottom) ? bottom : data[0],
        Double.isFinite(top) ? top : data[1]};
  }

  private static IExpr createPolygonToBottom(IAST pts, double yBottom) {
    if (pts.argSize() < 2)
      return F.NIL;
    double xStart = ((IAST) pts.arg1()).arg1().evalfNaN();
    double xEnd = ((IAST) pts.get(pts.argSize())).arg1().evalfNaN();
    if (Double.isNaN(xStart) || Double.isNaN(xEnd)) {
      return F.NIL;
    }
    IASTAppendable polyPts = F.ListAlloc();
    polyPts.appendArgs(pts);
    polyPts.append(F.List(F.num(xEnd), F.num(yBottom)));
    polyPts.append(F.List(F.num(xStart), F.num(yBottom)));
    return F.Polygon(polyPts);
  }

  private static void processSingleFillingRule(IExpr rule, List<CurveData> curves,
      IASTAppendable out, IExpr globalStyle, double baseline, double[] yRange) {
    if (rule.isRule()) {
      int srcIndex = ((IAST) rule).arg1().toIntDefault(0) - 1;
      IExpr target = ((IAST) rule).arg2();
      if (srcIndex >= 0 && srcIndex < curves.size()) {
        processFillingAction(srcIndex, target, curves, out, globalStyle, baseline, yRange);
      }
    } else if (rule.isInteger()) {
      // a bare series number fills that series to the axis
      int srcIndex = rule.toIntDefault(0) - 1;
      if (srcIndex >= 0 && srcIndex < curves.size()) {
        processFillingAction(srcIndex, S.Axis, curves, out, globalStyle, baseline, yRange);
      }
    }
  }

  /**
   * @param yScale the y axis scaling, so that a logarithmic axis can be filled to the bottom of the
   *        data instead of to zero
   * @param plotRange the <code>PlotRange</code> option, which places <code>Bottom</code> and
   *        <code>Top</code>
   */
  protected static IAST processFilling(IExpr primitives, IExpr filling, IExpr fillingStyle,
      double baseline, String yScale, IExpr plotRange) {
    List<CurveData> curves = new ArrayList<>();
    extractCurvesRecursive(primitives, curves, null);
    if (curves.isEmpty())
      return (IAST) primitives;
    if (isLogScale(yScale)) {
      // Zero lies at minus infinity on a logarithmic axis, so filling down to it would stretch the
      // visible range by however far the converter clamps the logarithm, burying the data at the
      // top of the picture. Fill to the smallest value actually plotted instead.
      double smallest = smallestPositiveY(curves);
      if (smallest > 0) {
        baseline = smallest;
      }
    }
    IASTAppendable fillingPrimitives = F.ListAlloc();
    IExpr defaultStyle = fillingStyle;
    double[] yRange = verticalRange(plotRange, curves);

    if (filling.isList()) {
      for (IExpr rule : (IAST) filling)
        processSingleFillingRule(rule, curves, fillingPrimitives, defaultStyle, baseline, yRange);
    } else if (filling.isTrue()) {
      // each curve is filled to the next one; a single curve has nothing to be filled to
      for (int i = 0; i + 1 < curves.size(); i++) {
        processFillingAction(i, F.list(F.ZZ(i + 2)), curves, fillingPrimitives, defaultStyle,
            baseline, yRange);
      }
    } else {
      for (int i = 0; i < curves.size(); i++)
        processFillingAction(i, filling, curves, fillingPrimitives, defaultStyle, baseline,
            yRange);
    }

    IASTAppendable result = F.ListAlloc();
    result.appendArgs(fillingPrimitives);
    if (primitives.isList())
      result.appendArgs((IAST) primitives);
    else
      result.append(primitives);
    return result;
  }

  protected static IAST checkForExpressionsLegend(IExpr functions,
      GraphicsOptions graphicsOptions) {
    boolean expressionsRequested = false;
    if (graphicsOptions.plotLegends().toString().equalsIgnoreCase("Expressions")) {
      expressionsRequested = true;
    } else {
      IAST listOfRules = graphicsOptions.getListOfRules();
      for (IExpr opt : listOfRules) {
        if (opt.isRuleAST()) {
          IExpr key = ((IAST) opt).arg1();
          IExpr val = ((IAST) opt).arg2();

          if ((key == S.PlotLegends || key == S.PlotLabels)
              && val.toString().equalsIgnoreCase("Expressions")) {
            expressionsRequested = true;
            continue;
          }
        }
      }
    }

    if (expressionsRequested) {
      IASTAppendable legendList = F.ListAlloc();
      if (functions.isList()) {
        for (IExpr f : (IAST) functions) {
          legendList.append(F.stringx(f.toString()));
        }
      } else {
        legendList.append(F.stringx(functions.toString()));
      }
      return F.Rule(S.PlotLegends, legendList);
    }

    return F.NIL;
  }
}
