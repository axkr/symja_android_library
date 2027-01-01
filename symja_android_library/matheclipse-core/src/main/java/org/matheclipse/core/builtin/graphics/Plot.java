package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.GraphicsUtil;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.graphics.PlotShapeProbe;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.RegionFunctionFilter;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;

/** Plots x/y functions */
public class Plot extends ListPlot {

  final static double NUMBER_OF_PIXELS = 1200.0;

  public Plot() {}

  /**
   * Test if the second argument is a range <code>{x, xmin, xmax}</code> of a curve plot.
   *
   * @param ast the plot call
   * @param argSize the number of positional arguments
   */
  protected static boolean isCurveRange(IAST ast, int argSize) {
    return argSize >= 2 && ast.arg2().isList3() && ast.arg2().first().isSymbol();
  }

  /**
   * Print the message that the range specification is not of the form <code>{x, xmin, xmax}</code>.
   *
   * @param ast the plot call
   * @param argSize the number of positional arguments
   * @param head the plot function which owns the message
   * @param engine the evaluation engine
   * @return {@link F#NIL}
   */
  protected static IExpr pllimMessage(IAST ast, int argSize, ISymbol head, EvalEngine engine) {
    IExpr arg2 = argSize >= 2 ? ast.arg2() : F.CEmptyString;
    // Range specification `1` is not of the form {x, xmin, xmax}.
    return Errors.printMessage(head, "pllim", F.list(arg2), engine);
  }

  /**
   * Read the options of a plot whose points are adaptive samples of a function.
   *
   * @param graphicsOptions the options to set
   * @param originalAST the plot call with its options
   * @param family the arguments the colour function is given, or <code>null</code> for the
   *        default
   */
  protected static void readSampledCurveOptions(GraphicsOptions graphicsOptions,
      IAST originalAST, PlotColorFunction.Family family) {
    // PlotMarkers and Mesh are family options appended after the positional block, so they
    // are read from the call rather than by index
    graphicsOptions
        .setPlotMarkers(GraphicsOptions.optionValue(originalAST, S.PlotMarkers, S.None));
    // the points are adaptive samples of a function, not data, so markers are spaced out
    graphicsOptions.setSampledCurve(true);
    graphicsOptions.setMesh(GraphicsOptions.optionValue(originalAST, S.Mesh, S.None));
    graphicsOptions.readColorFunction(originalAST);
    if (family != null) {
      graphicsOptions.setColorFamily(family);
    }
    graphicsOptions.applyPlotTheme(originalAST);
    graphicsOptions.readPassThroughOptions(originalAST);
  }


  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (!isCurveRange(ast, argSize)) {
      return pllimMessage(ast, argSize, S.Plot, engine);
    }
    // the first argument as written tells a function whose value is a list from a list written out
    IExpr heldFunction = heldFirstArgument();
    originalAST = withScalarPlotRange(originalAST, options, F.NIL, engine);

    GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine, originalAST);
    readSampledCurveOptions(graphicsOptions, originalAST, null);

    if (argSize < ast.argSize()) {
      ast = ast.copyUntil(argSize + 1);
    }
    IExpr function = ast.arg1();
    if (ast.arg2().isList3() && ast.arg2().first().isSymbol()
        && GraphicsOptions.optionValue(originalAST, S.Evaluated, S.Automatic).isTrue()) {
      // Evaluated -> True: the function is evaluated symbolically, with the variable free, before
      // it is sampled
      function = engine.evaluate(F.Block(F.List(ast.arg2().first()), function));
    }
    IExpr layout = PlotLayouts.layout(originalAST);
    if (PlotLayouts.isPanels(layout)) {
      IExpr curves = PlotWrapper.strip(function);
      if (curves.isList() && curves.argSize() >= 2) {
        IExpr panels = PlotLayouts.panels(layout, originalAST, (IAST) curves, engine);
        if (panels.isPresent()) {
          return panels;
        }
      }
    }
    expressionLegends(graphicsOptions, originalAST.arg1(), function, heldFunction);
    if (ast.arg2().isList3()) {
      final IAST rangeList = (IAST) ast.arg2();
      IExpr variable = rangeList.arg1();
      if (variable.isVariable()) {
        // the vertical axis is named after the function, which only a single one can be; a list of
        // curves has no one name, so that axis stays unlabelled rather than reading as one of them
        IExpr plotted = PlotWrapper.strip(function);
        graphicsOptions.resolveAutomaticAxesLabel(variable,
            plotted.isList() ? F.NIL : plotted);
        try {
          if (rangeList.isList3()) {

            // the smallest and largest x the curves were drawn through, then the iterator range
            final double[] sampledX =
                {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, Double.NaN};
            final IAST listOfLines =
                plotToListPoints(function, rangeList, ast, graphicsOptions, engine,
                    GraphicsOptions.optionValue(originalAST, S.PlotPoints, S.Automatic)
                        .toIntDefault(-1),
                    GraphicsOptions.optionValue(originalAST, S.MaxRecursion, S.Automatic)
                        .toIntDefault(-1),
                    GraphicsOptions.optionValue(originalAST, S.Exclusions, S.Automatic),
                    // CPD-OFF sibling plot pipelines with different option sets
                    GraphicsOptions.optionValue(originalAST, S.WorkingPrecision, S.MachinePrecision)
                        .toIntDefault(-1),
                    GraphicsOptions.optionValue(originalAST, S.RegionFunction, S.Automatic),
                    GraphicsOptions.optionValue(originalAST, S.EvaluationMonitor, S.None),
                    sampledX, heldFunction.isPresent() ? heldFunction : originalAST.arg1());
            if (listOfLines.isNIL()) {
              return F.NIL;
            }
            // the legend has an entry per style group
            graphicsOptions.setPlotLegends(GraphicsOptions.groupedLegend(
                graphicsOptions.plotLegends(), graphicsOptions.curveGroups()));

            graphicsOptions.setEvenMesh(true);
            // simulate ListPlot data
            GraphicsOptions listPlotOptions = graphicsOptions.copy();
            // a function's curve is drawn fully opaque unless its style says otherwise
            listPlotOptions.setCurveStyleLead(F.list(F.Opacity(F.num(1.0))));
            IASTMutable listPlot = ast.setAtCopy(1, listOfLines);
            IAST graphicsPrimitives = plot(listPlot, options, listPlotOptions, engine);
            if (graphicsPrimitives.isPresent()) {
              // the options the curves are drawn with do not carry the FillingStyle and the
              // CPD-ON
              // PlotRange of the call
              listPlotOptions.setCallAST(originalAST);
              IExpr graphics = createGraphicsFunction(graphicsPrimitives, listPlotOptions, ast);
              return withResolvedPlotRange(graphics, originalAST, rangeList, sampledX,
                  graphicsOptions.xScale());
            }

          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          if (Config.SHOW_STACKTRACE) {
            rex.printStackTrace();
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>PlotLegends -> Automatic</code> or <code>"Expressions"</code>, also inside
   * <code>Placed</code>: every curve is named by the expression it plots, as written in the call.
   *
   * @param graphicsOptions the options, whose legend is replaced by the list of expressions
   * @param written the first argument of the call as it was written
   * @param evaluated the first argument evaluated, which is the list of curves when the written
   *        one only stands for it, like a symbol or <code>Evaluate(...)</code>
   * @param held the first argument before any evaluation, or {@link F#NIL}
   */
  static void expressionLegends(GraphicsOptions graphicsOptions, IExpr written, IExpr evaluated,
      IExpr held) {
    IExpr spec = graphicsOptions.plotLegends();
    IAST placed = F.NIL;
    if (spec.isAST(S.Placed) && spec.argSize() >= 1) {
      placed = (IAST) spec;
      spec = spec.first();
    }
    if (spec != S.Automatic && !(spec.isString() && spec.toString().equals("Expressions"))) {
      return;
    }
    IExpr heldCurves = held.isPresent() ? PlotWrapper.strip(held) : F.NIL;
    if (heldCurves.isAST() && !heldCurves.isList() && !PlotWrapper.isEvaluateWrapped(held)
        && PlotWrapper.strip(evaluated).isList() && PlotWrapper.strip(evaluated).argSize() > 1) {
      // a call like Table(...) draws its curves as one group, which no written entry names
      graphicsOptions.setPlotLegends(S.None);
      return;
    }
    IExpr curves = PlotWrapper.strip(written);
    if (!curves.isList()) {
      IExpr evaluatedCurves = PlotWrapper.strip(evaluated);
      if (evaluatedCurves.isList()) {
        curves = evaluatedCurves;
      } else {
        curves = F.list(PlotWrapper.isEvaluateWrapped(written) ? evaluatedCurves : curves);
      }
    }
    IAST labels = ((IAST) curves).map(curve -> F.HoldForm(PlotWrapper.strip(curve)), 1);
    graphicsOptions.setPlotLegends(placed.isPresent() ? placed.setAtCopy(1, labels) : labels);
  }

  /** The padding below and above the curves for <code>PlotRange -&gt; All</code>. */
  private static final IExpr ALL_VALUES_PADDING = F.Scaled(0.05);

  /**
   * The plot with the range it settled on written as its <code>PlotRange</code>, axis by axis:
   * <ul>
   * <li>x, by default and for <code>Full</code>: the iterator range as it was written; with a bare
   * <code>{ymin, ymax}</code>: the iterator range as machine numbers;</li>
   * <li>x for <code>Automatic</code>: the range of the sampled points, extended to <code>0</code>
   * when close to it;</li>
   * <li>y, by default and for <code>Automatic</code>: the automatic range of the drawn values (see
   * {@link org.matheclipse.core.graphics.svg.SvgGraphics2D#functionPlotYRange(IAST)});</li>
   * <li><code>All</code> is <code>{All, All}</code>; <code>All</code> and explicit ranges of an axis
   * stay as they were given;</li>
   * <li>without any sampled point the Automatic parts are <code>0</code>, so such an axis is the
   * zero width range <code>{0., 0.}</code>.</li>
   * </ul>
   *
   * @param graphics the <code>Graphics</code> of the plot, possibly <code>Legended</code>
   * @param originalAST the plot call with its options
   * @param rangeList the iterator <code>{x, xmin, xmax}</code>
   * @param sampledX the smallest and largest sampled x with a value, then the iterator range
   * @param xScale the scaling of the x axis
   */
  private static IExpr withResolvedPlotRange(IExpr graphics, IAST originalAST, IAST rangeList,
      double[] sampledX, String xScale) {
    IAST plot = innerGraphics(graphics);
    if (plot.isNIL() || !Double.isFinite(sampledX[2]) || !Double.isFinite(sampledX[3])) {
      return graphics;
    }
    IExpr plotRange = GraphicsOptions.optionValue(originalAST, S.PlotRange, F.NIL);
    // without any sampled point an Automatic range collapses onto 0
    final boolean sampled = sampledX[0] <= sampledX[1];
    final double[] origin = {0.0, 0.0};
    IExpr xSpec;
    IExpr ySpec;
    IExpr xRange;
    if (plotRange.isNIL() || plotRange == S.Automatic || plotRange == S.Full) {
      // the x axis of a plot is Full by default; Full also keeps every sampled y value
      xSpec = plotRange.isNIL() ? S.Full : plotRange;
      ySpec = plotRange == S.Full ? S.Full : S.Automatic;
      xRange = xSpec;
    } else if (plotRange == S.All) {
      xSpec = S.All;
      ySpec = S.All;
      xRange = xSpec;
    } else if (GraphicsOptions.isVerticalRangePair(plotRange)) {
      // {ymin, ymax} constrains the y axis only, x keeps the iterator range; an All or Automatic
      // end of y is resolved below
      xSpec = S.Full;
      ySpec = GraphicsOptions.numericRangePair(plotRange);
      xRange = sampled ? F.list(F.num(sampledX[2]), F.num(sampledX[3]))
          : F.list(F.num(0.0), F.num(0.0));
    } else if (plotRange.isList2()) {
      xSpec = plotRange.first();
      ySpec = plotRange.second();
      xRange = xSpec;
    } else {
      // a range for both axes
      return graphics;
    }
    if (xRange == S.Full) {
      xRange = F.list(iteratorBound(rangeList, sampledX, true),
          iteratorBound(rangeList, sampledX, false));
    } else if (xRange == S.Automatic) {
      double[] points = !sampled ? origin
          : sampledX[0] < sampledX[1] ? new double[] {sampledX[0], sampledX[1]}
              : new double[] {sampledX[2], sampledX[3]};
      if (sampled && (xScale == null || xScale.isEmpty() || xScale.equals("Linear"))) {
        GraphicsOptions.reachToZero(points);
      }
      xRange = F.list(F.num(points[0]), F.num(points[1]));
    } else if (xRange.isList2()) {
      // an open end of x: the sampled points for Automatic, else the iterator range
      double[] points = !sampled ? origin
          : sampledX[0] < sampledX[1] ? new double[] {sampledX[0], sampledX[1]}
              : new double[] {sampledX[2], sampledX[3]};
      xRange = resolveRangeEnds((IAST) xRange, points, new double[] {sampledX[2], sampledX[3]});
    }
    IExpr yRange = ySpec;
    if (ySpec == S.Automatic) {
      double[] y = sampled ? org.matheclipse.core.graphics.svg.SvgGraphics2D
          .functionPlotYRange(withOption(plot, S.PlotRange, S.Automatic)) : origin;
      yRange = y == null ? S.Automatic : F.list(F.num(y[0]), F.num(y[1]));
    } else if (ySpec == S.Full) {
      // no outlier is cut off: the range of all sampled values
      double[][] all = sampled ? org.matheclipse.core.graphics.svg.SvgGraphics2D
          .plotRange(withOption(plot, S.PlotRange, S.All)) : null;
      double[] y = all != null ? all[1] : sampled ? null : origin;
      yRange = y == null ? S.Automatic : F.list(F.num(y[0]), F.num(y[1]));
    } else if (ySpec.isList2()) {
      // the curves were cut at the numeric ends; an open end is the end of what is left
      double[] automatic = sampled ? org.matheclipse.core.graphics.svg.SvgGraphics2D
          .functionPlotYRange(withOption(plot, S.PlotRange, S.Automatic)) : origin;
      double[][] all = org.matheclipse.core.graphics.svg.SvgGraphics2D
          .plotRange(withOption(plot, S.PlotRange, S.All));
      yRange = resolveRangeEnds((IAST) ySpec, automatic, all == null ? null : all[1]);
    }
    // an automatic range reaches to an AxesOrigin outside it, so that the axes cross in the picture
    IExpr axesOrigin = GraphicsOptions.optionValue(originalAST, S.AxesOrigin, F.NIL);
    if (axesOrigin.isList2()) {
      if (xSpec == S.Full || xSpec == S.Automatic) {
        xRange = reaching(xRange, axesOrigin.first().evalfNaN());
      }
      if (ySpec == S.Full || ySpec == S.Automatic) {
        yRange = reaching(yRange, axesOrigin.second().evalfNaN());
      }
    }
    // where every value is asked for, there is more room above and below the curves
    IExpr yPadding = ySpec == S.All ? ALL_VALUES_PADDING : resolvedAxisPadding(ySpec, yRange);
    return withPlotRange(graphics, originalAST, xRange, resolvedAxisPadding(xSpec, xRange), yRange,
        yPadding);
  }


  /**
   * The lower or upper end of the iterator range: as it was written when it is a real number, else
   * as a machine number.
   */
  private static IExpr iteratorBound(IAST rangeList, double[] sampledX, boolean lower) {
    IExpr a = rangeList.arg2();
    IExpr b = rangeList.arg3();
    double aValue = a.evalfNaN();
    double bValue = b.evalfNaN();
    if (a.isNumericFunction(true) && b.isNumericFunction(true) && Double.isFinite(aValue)
        && Double.isFinite(bValue)) {
      return (aValue <= bValue) == lower ? a : b;
    }
    return F.num(lower ? sampledX[2] : sampledX[3]);
  }

  @Override
  protected IExpr createGraphicsFunction(IAST graphicsPrimitives, GraphicsOptions graphicsOptions,
      IAST plotAST) {
    graphicsOptions.addPadding();
    graphicsOptions.setBoundingBox(graphicsOptions.boundingBox());
    return super.createGraphicsFunction(graphicsPrimitives, graphicsOptions, plotAST);
  }

  private IAST plotToListPoints(IExpr functionOrListOfFunctions, final IAST rangeList,
      final IAST ast, GraphicsOptions graphicsOptions, EvalEngine engine, int plotPoints,
      int maxRecursion, IExpr exclusions, int workingPrecision, IExpr regionFunction,
      IExpr monitor, double[] sampledX, IExpr heldFunction) {
    if (!rangeList.arg1().isSymbol()) {
      // `1` is not a valid variable.
      return Errors.printMessage(ast.topHead(), "ivar", F.list(rangeList.arg1()), engine);
    }
    final ISymbol x = (ISymbol) rangeList.arg1();
    final IExpr plotTargetUnits = GraphicsOptions.optionValue(ast, S.TargetUnits, S.Automatic);
    // a quantity valued range is stripped to magnitudes; the plot variable stays a plain number
    IAST quantityRange = QuantityFunctions.quantityPlotRange(engine.evaluate(rangeList.arg2()),
        engine.evaluate(rangeList.arg3()), plotTargetUnits, engine);
    final IExpr xMin = engine
        .evalN(quantityRange.isPresent() ? quantityRange.arg1() : rangeList.arg2());
    final IExpr xMax = engine
        .evalN(quantityRange.isPresent() ? quantityRange.arg2() : rangeList.arg3());
    if ((!(xMin instanceof INum)) || (!(xMax instanceof INum)) || xMin.equals(xMax)) {
      // Endpoints in `1` must be distinct machine-size real numbers.
      // the log plots are a Plot inside, and report it under that name as the reference does
      IExpr head = ast.topHead();
      if (head == S.LogPlot || head == S.LogLogPlot || head == S.LogLinearPlot) {
        head = S.Plot;
      }
      return Errors.printMessage((ISymbol) head, "plld", F.List(x, rangeList), engine);
    }
    double xMinD = ((INum) xMin).getRealPart();
    double xMaxD = ((INum) xMax).getRealPart();
    if (xMaxD < xMinD) {
      double temp = xMinD;
      xMinD = xMaxD;
      xMaxD = temp;
    }
    sampledX[2] = xMinD;
    sampledX[3] = xMaxD;

    // which curve carries which label; the rule lives in PlotWrapper so that every plot family
    // reads a wrapped argument the same way
    // f(x) with f(u_?NumericQ) := {Sin(u), Cos(u)} is two curves, which only its value can say
    final List<IAST> probes =
        PlotShapeProbe.rangeProbes(new IExpr[] {x}, new double[] {xMinD}, new double[] {xMaxD});
    final PlotWrapper.Curves curves = PlotWrapper.curves(functionOrListOfFunctions)
        .heldAs(heldFunction).splitEach(
        f -> PlotShapeProbe.split(f, probes, PlotShapeProbe.SCALAR, false, engine));
    final IAST list = curves.functions;
    graphicsOptions.setCurveGroups(curves.groups());
    int size = list.size();
    List<double[][]> dataList = new ArrayList<double[][]>(size - 1);
    final IASTAppendable listOfLines = F.ListAlloc(size - 1);
    double[] yMinMax = new double[] {Double.MAX_VALUE, -Double.MAX_VALUE};
    // with every value kept, the automatic range still tells a pole, where the curve jumps from
    // beyond one end of it to beyond the other
    final boolean keepAll = keepsEveryY(graphicsOptions.plotRange());
    final double[] automaticMinMax = new double[] {Double.MAX_VALUE, -Double.MAX_VALUE};

    // Ensure we have a valid scale string
    String scale = graphicsOptions.xScale();
    if (scale == null || scale.isEmpty()) {
      scale = "Linear";
    }

    final IExpr targetUnits = plotTargetUnits;
    final RegionFunctionFilter region = RegionFunctionFilter.of(regionFunction, engine);
    final IAST samplePoint = F.List(F.Rule(x, F.num((xMinD + xMaxD) / 2.0)));
    for (int i = 1; i < size; i++) {
      // a quantity valued function is plotted by its magnitude
      IExpr function =
          QuantityFunctions.quantityPlotFunction(curves.function(i), samplePoint, targetUnits,
              engine);
      double[][] data = null;
      final UnaryNumerical hun = new UnaryNumerical(function, x, Double.NaN, engine);
      // WorkingPrecision only matters where machine arithmetic loses the answer
      hun.setPrecision(workingPrecision);
      // The region is tested inside the sampler rather than on the finished data, so the adaptive
      // sampler - which refines wherever it meets a value that is not a number - resolves the edge
      // of the region for us. Downstream, a rejected sample is indistinguishable from one the
      // function has no value at, so plotLine already breaks the curve there.
      DoubleUnaryOperator sampled = hun;
      if (region != null) {
        sampled = xValue -> {
          double yValue = hun.applyAsDouble(xValue);
          return region.accepts(xValue, yValue) ? yValue : Double.NaN;
        };
      }
      if (!monitor.isNone() && !monitor.isAutomatic()) {
        // EvaluationMonitor :> expr is evaluated with the variable at each sampled value
        final DoubleUnaryOperator unmonitored = sampled;
        sampled = xValue -> {
          engine.evaluate(F.subst(monitor, x, F.num(xValue)));
          return unmonitored.applyAsDouble(xValue);
        };
      }
      if (logarithmicY(graphicsOptions)) {
        // the sampling refines where the curve bends on the logarithmic axis it is drawn on; the
        // points keep the values of the function, a value without a logarithm included
        final DoubleUnaryOperator linear = sampled;
        final java.util.Map<Double, Double> values = new java.util.HashMap<>();
        DoubleUnaryOperator logarithm = xValue -> {
          double yValue = linear.applyAsDouble(xValue);
          values.put(xValue, yValue);
          return yValue > 0.0 ? Math.log(yValue) : Double.NaN;
        };
        data = org.matheclipse.core.sympy.plotting.Plot.computePlot(logarithm, data, xMinD,
            xMaxD, scale, plotPoints, maxRecursion, true);
        if (data != null) {
          for (int j = 0; j < data[0].length; j++) {
            Double yValue = values.get(data[0][j]);
            data[1][j] = yValue != null ? yValue : Math.exp(data[1][j]);
          }
        }
      } else {
        data = org.matheclipse.core.sympy.plotting.Plot.computePlot(sampled, data, xMinD, xMaxD,
            scale, plotPoints, maxRecursion, true);
      }
      // a function without data keeps its place, so the styles stay with their functions
      dataList.add(data);
      if (data != null) {
        for (int j = 0; j < data[0].length; j++) {
          if (Double.isFinite(data[1][j])) {
            sampledX[0] = Math.min(sampledX[0], data[0][j]);
            sampledX[1] = Math.max(sampledX[1], data[0][j]);
          }
        }
        if (keepAll) {
          // no sampled value is cut off as an outlier, so none is clipped from the curve
          for (double y : data[1]) {
            if (Double.isFinite(y)) {
              GraphicsUtil.setYRange(y, y, yMinMax);
            }
          }
          automaticYRange(function, data[1], logarithmicY(graphicsOptions), automaticMinMax);
        } else {
          automaticYRange(//
              graphicsOptions.plotRange().isAutomatic() ? function : null, //
              data[1], logarithmicY(graphicsOptions), yMinMax);
        }
      }
    }
    // graphicsOptions.mergeOptions(graphicsOptions.options().getListOfRules(), yMinMax);
    boolean drawn = false;
    for (int i = 0; i < dataList.size(); i++) {
      IExpr temp = dataList.get(i) == null ? F.NIL
          : plotLine(dataList.get(i), x, xMinD, xMaxD, yMinMax, keepAll ? automaticMinMax : null,
              graphicsOptions, engine,
              exclusions);
      if (temp.isPresent()) {
        // the curve is handed on wrapped exactly as a caller could have typed it into ListPlot,
        // so the tooltip needs no machinery of its own here
        listOfLines.append(curves.decorate(i + 1, temp));
        drawn = true;
      } else {
        // an empty curve in the place of a function that has nothing to draw, so the curves
        // after it keep their number - for PlotStyle and for Filling
        listOfLines.append(F.CEmptyList);
      }
    }
    return drawn ? listOfLines : F.ListAlloc();
  }

  /**
   * Plot a single data line. * @param data the function data points which should be plotted
   * * @param xVar the variable symbol
   * 
   * @param xMin the minimum x-range value
   * @param xMax the maximum x-range value
   * @param yMinMax the y plot-range
   * @param graphicsOptions options context
   * @param engine the evaluation engine
   * @return <code>F.NIL</code> is no conversion of the data into an <code>IExpr</code> was possible
   */
  /**
   * The x positions {@code Exclusions} asks the curve to be broken at.
   *
   * <p>
   * Accepts a bare value, a list of them, and equations such as {@code x == 0}, which are solved
   * for the plot variable. Anything that does not reduce to a real position is passed over rather
   * than failing the plot.
   *
   * @param exclusions the option value
   * @param xVar the plot variable
   */
  private static double[] exclusionValues(IExpr exclusions, ISymbol xVar, EvalEngine engine) {
    if (exclusions == null || exclusions.isAutomatic() || exclusions.isNone()
        || exclusions.isFalse()) {
      return new double[0];
    }
    List<Double> cuts = new ArrayList<Double>();
    collectExclusions(exclusions, xVar, engine, cuts);
    double[] out = new double[cuts.size()];
    for (int i = 0; i < out.length; i++) {
      out[i] = cuts.get(i);
    }
    return out;
  }

  private static void collectExclusions(IExpr spec, ISymbol xVar, EvalEngine engine,
      List<Double> cuts) {
    if (spec.isList()) {
      IAST list = (IAST) spec;
      for (int i = 1; i < list.size(); i++) {
        collectExclusions(list.get(i), xVar, engine, cuts);
      }
      return;
    }
    double value = spec.evalfNaN();
    if (Double.isFinite(value)) {
      cuts.add(value);
      return;
    }
    // an equation names the positions by their solutions
    try {
      IExpr solutions = engine.evaluate(F.SolveDistinct(spec, xVar));
      if (solutions.isList()) {
        IAST list = (IAST) solutions;
        for (int i = 1; i < list.size(); i++) {
          IExpr rules = list.get(i);
          if (!rules.isList()) {
            continue;
          }
          IAST ruleList = (IAST) rules;
          for (int j = 1; j < ruleList.size(); j++) {
            if (ruleList.get(j).isRuleAST()) {
              double solved = ((IAST) ruleList.get(j)).second().evalfNaN();
              if (Double.isFinite(solved)) {
                cuts.add(solved);
              }
            }
          }
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // an exclusion that cannot be solved simply does not break the curve
    }
  }

  /**
   * Whether the y axis is logarithmic while the curves are sampled, so that the sampling refines on
   * the scale the curves are drawn on.
   */
  protected boolean logarithmicY(GraphicsOptions graphicsOptions) {
    return isLogScale(graphicsOptions.yScale());
  }

  /**
   * Widen <code>yMinMax</code> by the automatic range of the values, which is measured on the scale
   * of the axis they are drawn on.
   */
  private static void automaticYRange(IExpr function, double[] values, boolean logarithmic,
      double[] yMinMax) {
    if (!logarithmic) {
      GraphicsUtil.automaticPlotRange2D(function, values, yMinMax);
      return;
    }
    double[] range = new double[] {Double.MAX_VALUE, -Double.MAX_VALUE};
    GraphicsUtil.automaticPlotRange2D(null,
        java.util.Arrays.stream(values).filter(y -> y > 0.0).map(Math::log).toArray(), range);
    if (range[0] <= range[1]) {
      GraphicsUtil.setYRange(Math.exp(range[0]), Math.exp(range[1]), yMinMax);
    }
  }

  /** Whether a <code>PlotRange</code> asks for every value on the vertical axis: All or Full. */
  private static boolean keepsEveryY(IExpr plotRange) {
    if (plotRange == null) {
      return false;
    }
    IExpr y = plotRange.isList2() && !GraphicsOptions.isVerticalRangePair(plotRange)
        ? plotRange.second()
        : plotRange;
    return y == S.All || y == S.Full;
  }

  /**
   * @param poleRange the automatic range when every value is kept: the curve is not clipped then,
   *        but broken where it jumps from beyond one end of this range to beyond the other; or
   *        <code>null</code> to clip the curve to <code>yMinMax</code>
   */
  private static IAST plotLine(double[][] data, final ISymbol xVar, final double xMin,
      final double xMax, double[] yMinMax, double[] poleRange, GraphicsOptions graphicsOptions,
      final EvalEngine engine,
      IExpr exclusions) {
    // Exclusions -> None keeps the curve unbroken across a jump; an explicit list breaks it where
    // the caller says instead of where the jump detector thinks
    boolean detectJumps = exclusions == null || exclusions.isAutomatic();
    double[] excluded = exclusionValues(exclusions, xVar, engine);

    graphicsOptions.setBoundingBoxScaled(new double[] {xMin, xMax, yMinMax[0], yMinMax[1]});
    final IASTAppendable listOfLines = F.ListAlloc();
    IASTAppendable lineList = F.NIL;
    double lastx = Double.NaN;
    double lasty = Double.NaN;

    // Discontinuity Detection Setup
    DoubleUnaryOperator tx = GraphicsOptions.getScalingFunction(graphicsOptions.xScale());
    DoubleUnaryOperator ty = GraphicsOptions.getScalingFunction(graphicsOptions.yScale());

    // Normalize Dimensions for Visual Slope Calculation
    double tMinX = tx.applyAsDouble(xMin);
    double tMaxX = tx.applyAsDouble(xMax);
    double tMinY = ty.applyAsDouble(yMinMax[0]);
    double tMaxY = ty.applyAsDouble(yMinMax[1]);

    double spanX = Math.abs(tMaxX - tMinX);
    double spanY = Math.abs(tMaxY - tMinY);
    if (spanX < 1.0e-9)
      spanX = 1.0;
    if (spanY < 1.0e-9)
      spanY = 1.0;

    // Heuristic Thresholds
    // slope > 100 means visual angle > 89 degrees
    double jumpSlopeThreshold = 100.0;
    // flat < 10 means visual angle < 84 degrees (considered "flat" relative to a jump)
    double flatSlopeThreshold = 10.0;

    // the slope of the step before, unknown (NaN) at the start of a line
    double lastSlope = Double.NaN;

    for (int i = 0; i < data[0].length; i++) {
      double curX = data[0][i];
      double curY = data[1][i];

      if (!Double.isFinite(curY)) {
        if (lineList.isPresent()) {
          listOfLines.append(lineList);
          lineList = F.NIL;
        }
        lastx = Double.NaN;
        lasty = Double.NaN;
        lastSlope = Double.NaN;
        continue;
      }

      // Clipping: a curve leaving the range is broken there only while jumps are detected; with
      // Exclusions -> None or an explicit list it runs on, and the range cuts it where it is drawn
      if (detectJumps && poleRange == null && (curY < yMinMax[0] || curY > yMinMax[1])) {
        if (lineList.isPresent()) {
          lineList.append(graphicsOptions.point(curX, curY));
          listOfLines.append(lineList);
          lineList = F.NIL;
          lastx = Double.NaN;
          lasty = Double.NaN;
          lastSlope = Double.NaN;
        } else {
          lastx = curX;
          lasty = curY;
        }
        continue;
      }

      // --- Smart Discontinuity Detection ---
      boolean breakLine = false;
      if (Double.isFinite(lastx) && Double.isFinite(lasty)) {
        double transX = tx.applyAsDouble(curX);
        double transY = ty.applyAsDouble(curY);
        double lastTransX = tx.applyAsDouble(lastx);
        double lastTransY = ty.applyAsDouble(lasty);

        double dx = Math.abs(transX - lastTransX) / spanX;
        double dy = Math.abs(transY - lastTransY) / spanY;

        double currentSlope = (dx < 1e-9) ? Double.MAX_VALUE : (dy / dx);

        // Heuristic: If current step is very steep AND previous step was relatively flat
        // it indicates a discrete jump (Step Function).
        // Continuous steep curves (like Sin[E^x]) are steep for multiple segments.
        if (detectJumps && dx < 0.01 && currentSlope > jumpSlopeThreshold) {
          // the first step of a line is compared with the step after it
          double neighbour = lastSlope;
          if (Double.isNaN(neighbour) && i + 1 < data[0].length
              && Double.isFinite(data[1][i + 1])) {
            double nextDx = Math.abs(tx.applyAsDouble(data[0][i + 1]) - transX) / spanX;
            double nextDy = Math.abs(ty.applyAsDouble(data[1][i + 1]) - transY) / spanY;
            neighbour = nextDx < 1e-9 ? Double.MAX_VALUE : nextDy / nextDx;
          }
          if (neighbour < flatSlopeThreshold) {
            breakLine = true;
          }
        }
        if (detectJumps && poleRange != null
            && ((lasty > poleRange[1] && curY < poleRange[0])
                || (lasty < poleRange[0] && curY > poleRange[1]))) {
          breakLine = true;
        }
        for (double cut : excluded) {
          if (cut > Math.min(lastx, curX) && cut <= Math.max(lastx, curX)) {
            breakLine = true;
            break;
          }
        }
        lastSlope = currentSlope;
      } else {
        lastSlope = Double.NaN; // Reset on new segment
      }

      if (breakLine) {
        if (lineList.isPresent()) {
          listOfLines.append(lineList);
          lineList = F.NIL;
        }
        lastx = Double.NaN;
        lasty = Double.NaN;

        // Start new line from current point
        lineList = F.ListAlloc();
        lineList.append(graphicsOptions.point(curX, curY));
        lastx = curX;
        lasty = curY;
        continue;
      }

      if (lineList.isNIL()) {
        // most curves are one line of all samples, the length of the pieces of others is unknown
        lineList = listOfLines.isEmpty() ? F.ListAlloc(F.allocAtMost(data[0].length - i + 1L))
            : F.ListAlloc();
        if (Double.isFinite(lastx) && Double.isFinite(lasty)) {
          lineList.append(graphicsOptions.point(lastx, lasty));
        }
      }
      lineList.append(graphicsOptions.point(curX, curY));
      lastx = curX;
      lasty = curY;
    }
    if (lineList.isPresent()) {
      listOfLines.append(lineList);
      lineList = F.NIL;
    }
    return listOfLines;
  }

  @Override
  protected boolean clipsCurvesToPlotRange() {
    return true;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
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
  protected boolean samplesFirstArgument() {
    // the function is what is sampled; it is evaluated once with a symbolic variable before
    return true;
  }

  @Override
  protected long symbolicFirstArgumentMillis() {
    // the curves of Plot, ParametricPlot, PolarPlot and the logarithmic plots
    return PLOT_SYMBOLIC_MILLIS;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    IExpr[] defaults = GraphicsOptions.listPlotDefaultOptionValues(false, true);
    // Explicitly default AspectRatio to 1/GoldenRatio for Plot (NOT Automatic)
    defaults[GraphicsOptions.X_ASPECTRATIO] = F.Power(S.GoldenRatio, F.CN1);
    defaults[GraphicsOptions.X_PLOTRANGE] = S.Automatic;
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.functionPlotExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(), defaults));
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
  }

  @Override
  protected int infiniteRangeOffset() {
    return 0;
  }
}
