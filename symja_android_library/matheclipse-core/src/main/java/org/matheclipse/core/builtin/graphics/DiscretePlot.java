package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.matheclipse.core.builtin.QuantityFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.PlotShapeProbe;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class DiscretePlot extends ListPlot {

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (argSize > 0 && argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }
    // the wrapper comes off before Table iterates the body, otherwise every generated pair would
    // carry the decoration into its y coordinate instead of the label being kept as a label
    final PlotWrapper outerWrapper = PlotWrapper.of(ast.arg1());
    IExpr function = outerWrapper.datum;
    IExpr arg2 = engine.evaluate(ast.arg2());
    originalAST = withScalarPlotRange(originalAST, options, S.Automatic, engine);
    if (arg2.isAST(S.List, 3, 5)) {
      IAST iteratorList = (IAST) arg2;
      IExpr variable = iteratorList.arg1();
      if (variable.isVariable()) {
        // f(n) with a value of {n, n^2} is two sequences, which only its value can say; the
        // probes are the iterator's own values, where a function of an integer is defined
        // the probes evaluate a written list only: a single body is evaluated once per sample, and
        // its values say whether it stands for several sequences
        if (function.isList()) {
          List<IExpr> written = ((IAST) function).asArgsList();
          List<IExpr> split = PlotShapeProbe.split(written,
              PlotShapeProbe.iteratorProbes(new IAST[] {iteratorList}, engine),
              PlotShapeProbe.SCALAR, false, engine);
          if (split.size() != written.size()) {
            function = F.List(split.toArray(new IExpr[0]));
          }
        }
        IExpr tableValues;
        if (function.isList()) {
          IASTMutable listPlotPoints = ((IAST) function).copy();
          for (int i = 1; i < listPlotPoints.size(); i++) {
            PlotWrapper each = PlotWrapper.of(listPlotPoints.get(i));
            tableValues = samples(variable, each.datum, iteratorList, engine);
            if (!tableValues.isList()) {
              return F.NIL;
            }
            if (tableValues.isEmptyList()) {
              return emptyIterator(iteratorList, engine);
            }
            listPlotPoints.set(i,
                labelStems((IAST) tableValues, outerWrapper.tooltipOf(each),
                    outerWrapper.tooltipLabelsItself || each.tooltipLabelsItself));
          }
          tableValues = listPlotPoints;
        } else {
          tableValues = samples(variable, function, iteratorList, engine);
          if (tableValues.isEmptyList()) {
            return emptyIterator(iteratorList, engine);
          }
          IAST sequences = tableValues.isList() ? splitListValues((IAST) tableValues) : F.NIL;
          if (sequences.isPresent()) {
            tableValues = sequences;
          } else if (tableValues.isList() && outerWrapper.hasTooltip()) {
            tableValues = labelStems((IAST) tableValues, outerWrapper.tooltip,
                outerWrapper.tooltipLabelsItself);
          }
        }
        if (tableValues.isList()) {
          // Table produced {x, y} pairs; a quantity valued y is plotted by its magnitude
          tableValues = QuantityFunctions.quantityPlotMagnitudes(tableValues,
              GraphicsOptions.optionValue(originalAST, S.TargetUnits, S.Automatic), engine);
          GraphicsOptions graphicsOptions = setGraphicsOptions(options, engine);
          // PlotMarkers and Mesh are family options appended after the positional block, so they
          // are read from the call rather than by index
          graphicsOptions
              .setPlotMarkers(GraphicsOptions.optionValue(originalAST, S.PlotMarkers, S.None));
          graphicsOptions.setMesh(GraphicsOptions.optionValue(originalAST, S.Mesh, S.None));
          graphicsOptions.readColorFunction(originalAST);
          graphicsOptions.applyPlotTheme(originalAST);
          graphicsOptions.readPassThroughOptions(originalAST);
          IASTMutable listPlot = ast.removeAtCopy(2);
          listPlot.set(1, tableValues);
          IAST graphicsPrimitives = listPlot(listPlot, options, graphicsOptions, engine);
          if (graphicsPrimitives.isPresent()) {
            graphicsOptions.addPadding();
            // ExtentSize widens the stems into bars of that width, so the plot reads as a
            // histogram rather than a lollipop chart
            IExpr extentSize = GraphicsOptions.optionValue(originalAST, S.ExtentSize, S.Automatic);
            IAST bars = extentBars(tableValues, extentSize);
            if (bars.isPresent()) {
              IASTAppendable withBars = F.ListAlloc(graphicsPrimitives.size() + 1);
              withBars.append(bars);
              withBars.appendArgs(graphicsPrimitives);
              graphicsPrimitives = withBars;
              graphicsOptions.setFilling(S.None);
              return createGraphicsFunction(graphicsPrimitives, graphicsOptions, ast);
            }
            // stems to the axis are the default, but an explicit Filling must win
            if (GraphicsOptions.optionValue(originalAST, S.Filling, S.Automatic) == S.Automatic) {
              graphicsOptions.setFilling(S.Axis);
            } else {
              graphicsOptions
                  .setFilling(GraphicsOptions.optionValue(originalAST, S.Filling, S.Axis));
            }
            return createGraphicsFunction(graphicsPrimitives, graphicsOptions, ast);
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The pairs <code>{n, body}</code> of the values <code>n</code> of the iterator, in increasing
   * order of <code>n</code>. A sample which gives a message is no mistake in the call, so the body
   * is evaluated quietly.
   */
  private static IExpr samples(IExpr variable, IExpr body, IAST iterator, EvalEngine engine) {
    final IAST pair = F.List(variable, body);
    IExpr pairs = engine.withQuietMode(() -> S.Table.ofNIL(engine, pair, iterator));
    if (!pairs.isList()) {
      // an iterator which can't be read is a mistake in the call
      return S.Table.ofNIL(engine, pair, iterator);
    }
    IAST list = (IAST) pairs;
    boolean ordered = true;
    double previous = Double.NEGATIVE_INFINITY;
    for (IExpr item : list) {
      double n = item.isList2() ? item.first().evalfNaN() : Double.NaN;
      if (Double.isNaN(n)) {
        return pairs;
      }
      ordered &= previous <= n;
      previous = n;
    }
    if (ordered) {
      return pairs;
    }
    List<IExpr> sorted = new ArrayList<>(list.asArgsList());
    sorted.sort(Comparator.comparingDouble(item -> item.first().evalfNaN()));
    return F.List(sorted.toArray(new IExpr[0]));
  }

  /** The message for an iterator without a value; the call stays as it is. */
  private static IExpr emptyIterator(IAST iterator, EvalEngine engine) {
    // The iterator `1` should correspond to a nonempty set of numbers.
    return Errors.printMessage(S.DiscretePlot, "eitr", F.list(iterator), engine);
  }

  /**
   * Bars from the axis to each value, as {@code ExtentSize} asks for.
   *
   * @param extentSize the option value; {@code Full} fills the whole step around the value,
   *        {@code Left} and {@code Right} the step before or after it, a number gives that fraction
   *        of the step, and anything else means no bars
   * @return the bar primitives, or {@link F#NIL} when the option did not ask for any
   */
  private static IAST extentBars(IExpr points, IExpr extentSize) {
    if (extentSize == null || extentSize == S.Automatic || extentSize.isNone()
        || !points.isList()) {
      return F.NIL;
    }
    IAST list = (IAST) points;
    double step = stepOf(list);
    // the bar runs from x + left to x + right
    double left = -step / 2.0;
    double right = step / 2.0;
    if (extentSize == S.Left) {
      left = -step;
      right = 0.0;
    } else if (extentSize == S.Right) {
      left = 0.0;
      right = step;
    } else if (extentSize != S.Full) {
      double w = extentSize.evalfNaN();
      if (!Double.isFinite(w) || w <= 0) {
        return F.NIL;
      }
      left = -w * step / 2.0;
      right = w * step / 2.0;
    }
    IASTAppendable bars = F.ListAlloc(list.size());
    for (int i = 1; i < list.size(); i++) {
      // a labelled stem is still a stem, so the bar is measured from the point inside the wrapper
      PlotWrapper wrapper = PlotWrapper.of(list.get(i));
      IExpr point = wrapper.datum;
      if (!point.isList() || ((IAST) point).argSize() < 2) {
        continue;
      }
      double x = ((IAST) point).arg1().evalfNaN();
      double y = ((IAST) point).arg2().evalfNaN();
      if (!Double.isFinite(x) || !Double.isFinite(y)) {
        continue;
      }
      // the bar carries the label too, so the whole drawn extent answers a hover and not just
      // the point at its top
      bars.append(wrapper.wrapTooltip(
          F.Rectangle(F.List(F.num(x + left), F.C0), F.List(F.num(x + right), F.num(y)))));
    }
    return bars.argSize() > 0 ? bars : F.NIL;
  }

  /** The smallest positive distance between successive abscissas of the stems, 1 if none. */
  private static double stepOf(IAST points) {
    double step = Double.MAX_VALUE;
    double previous = Double.NaN;
    for (IExpr item : points) {
      IExpr point = PlotWrapper.of(item).datum;
      double x = point.isList() && ((IAST) point).argSize() >= 2 ? point.first().evalfNaN()
          : Double.NaN;
      if (Double.isFinite(x) && Double.isFinite(previous) && Math.abs(x - previous) > 0.0) {
        step = Math.min(step, Math.abs(x - previous));
      }
      if (Double.isFinite(x)) {
        previous = x;
      }
    }
    return step == Double.MAX_VALUE ? 1.0 : step;
  }

  /**
   * Put a tooltip on each generated {@code {x, y}} stem.
   *
   * <p>
   * A {@code Tooltip} written around the body labels every stem the iterator produces, since the
   * body is one expression and the stems are what is drawn. A one argument one asks each stem to
   * name itself, and what a stem is worth is its height rather than the expression that produced
   * it, so the value is used.
   *
   * @param labelsItself whether each stem names itself instead of sharing {@code label}
   */
  /**
   * The pairs <code>{n, {y1, y2, ...}}</code> of a body whose values are lists of the same length,
   * as that many sequences of pairs <code>{n, yk}</code>.
   *
   * @return <code>F.NIL</code> if a value is not such a list
   */
  private static IAST splitListValues(IAST pairs) {
    int length = -1;
    for (IExpr pair : pairs) {
      if (!pair.isList2() || !pair.second().isList() || pair.second().argSize() == 0
          || (length >= 0 && pair.second().argSize() != length)) {
        return F.NIL;
      }
      length = pair.second().argSize();
    }
    if (length < 0) {
      return F.NIL;
    }
    IASTAppendable sequences = F.ListAlloc(length);
    for (int k = 1; k <= length; k++) {
      final int part = k;
      sequences.append(F.mapList(pairs, pair -> F.List(pair.first(), pair.second().getAt(part))));
    }
    return sequences;
  }

  private static IExpr labelStems(IAST pairs, IExpr label, boolean labelsItself) {
    if (!label.isPresent()) {
      return pairs;
    }
    IASTAppendable labelled = F.ListAlloc(pairs.argSize());
    for (int i = 1; i < pairs.size(); i++) {
      IExpr pair = pairs.get(i);
      IExpr stemLabel = labelsItself && pair.isList2() ? ((IAST) pair).arg2() : label;
      labelled.append(F.binaryAST2(S.Tooltip, pair, stemLabel));
    }
    return labelled;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  @Override
  protected boolean samplesFirstArgument() {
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
    GraphicsOptions.OptionSet optionSet = GraphicsOptions.listPlotExtras(
        new GraphicsOptions.OptionSet().add(GraphicsOptions.listPlotDefaultOptionKeys(),
            GraphicsOptions.listPlotDefaultOptionValues(false, false)));
    // read from the call by its name
    optionSet.add(S.Automatic, S.ExtentSize);
    setOptions(newSymbol, optionSet.keys(), optionSet.values());
    newSymbol.setAttributes(Attribute.HOLDALL);
  }
}
