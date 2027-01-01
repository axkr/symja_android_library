package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The ranges of a plot with an infinite bound, as <code>{x, -Infinity, Infinity}</code>.
 *
 * <p>
 * Such a range is drawn on an axis which squeezes the real line into the interval from -10 to 10:
 * <code>x</code> stands at <code>s = 10*x/(5 + Sqrt(25 + x^2))</code>, so that
 * <code>x = 100*s/(100 - s^2)</code>. Around 0 the axis has the scale of <code>x</code> itself, so
 * that a curve is sampled there as on an ordinary axis. The call is rewritten to a plot over the finite range of
 * <code>s</code>, in which the function and the options take the coordinate <code>x</code> they are
 * written for, and the axes of the picture are labelled with the values of <code>x</code>.
 *
 * <p>
 * On the logarithmic axis of a <code>LogLinearPlot</code> it is <code>Log10(x)</code> which stands at
 * <code>s</code>, so that the axis runs over all powers of 10. The variable of a
 * <code>ParametricPlot</code> is a parameter, which has no axis: its range is only sampled at the
 * positions <code>s</code>.
 */
public final class InfiniteRange {

  /** Where infinity stands on the axis: so close to 10 that the function has reached its limit. */
  private static final double END = 10.0 - 1.0e-5;

  /** The power of 10 which stands for infinity: its square and its cube are still finite. */
  private static final double LOG_INFINITY = 100.0;

  /** The smallest distance of two labelled ticks, as a part of the length of the axis. */
  private static final double TICK_DISTANCE = 0.08;

  /** The points a curve with an infinite parameter is sampled at, if the call gives no number. */
  static final int CURVE_POINTS = 1200;

  /** The parameter up to which a curve is sampled about as densely as over a finite range. */
  private static final double CORE = 10.0;

  /** The cosine of the turn, 10 degrees, above which the samples don't follow a curve any more. */
  private static final double TURN = Math.cos(Math.toRadians(10.0));

  /** The part of the size of a curve below which a step is too short for its turn to be seen. */
  private static final double SHORT_STEP = 0.02;

  /** A plot which takes no infinite range. */
  public static final int UNSUPPORTED = -1;

  /**
   * The number of arguments of the <code>RegionFunction</code> which come before the variables: the
   * coordinates, if the variables are parameters, or 0 if they are the coordinates.
   */
  private final int offset;

  /** Whether the axes of the variables are logarithmic. */
  private final boolean logarithmic;

  /** The call over finite ranges. */
  private final IAST call;

  /** The variables of the ranges, in their order. */
  private final List<ISymbol> variables = new ArrayList<>();

  /** The positions of the two ends of each range on its axis, <code>null</code> if it is finite. */
  private final List<double[]> ends = new ArrayList<>();

  private InfiniteRange(IAST call, int offset) {
    this.offset = offset;
    this.logarithmic = call.head() == S.LogLinearPlot || call.head() == S.LogLogPlot;
    List<IAST> iterators = new ArrayList<>();
    boolean infinite = false;
    for (int i = 2; i < call.size(); i++) {
      IExpr arg = call.get(i);
      if (!arg.isList3() || !arg.first().isSymbol()) {
        break;
      }
      IAST iterator = (IAST) arg;
      double[] range = null;
      if (isInfinite(iterator.arg2()) || isInfinite(iterator.arg3())) {
        range = new double[] {position(iterator.arg2()), position(iterator.arg3())};
        // NaN is a bound which is no real number
        if (!(range[0] != range[1]) || Double.isNaN(range[0]) || Double.isNaN(range[1])) {
          this.call = null;
          return;
        }
        infinite = true;
      }
      iterators.add(iterator);
      variables.add((ISymbol) iterator.arg1());
      ends.add(range);
    }
    for (IAST iterator : iterators) {
      for (int k = 0; k < ends.size(); k++) {
        // the bounds of another range which depend on the variable would be infinite, too
        infinite &= ends.get(k) == null || iterator.rest().isFree(variables.get(k));
      }
    }
    if (infinite && offset > 0 && iterators.size() == 1) {
      ends.set(0, followedEnds(call, ends.get(0)));
    }
    this.call = infinite ? rewrite(call, iterators) : null;
  }

  /**
   * Read the ranges behind the first argument of a plot.
   *
   * @param call the plot with evaluated arguments
   * @param offset the number of arguments of the plot's <code>RegionFunction</code> which come
   *        before the variables of the ranges, or {@link #UNSUPPORTED}
   * @return <code>null</code> if no range is infinite
   */
  public static InfiniteRange of(IAST call, int offset) {
    if (offset == UNSUPPORTED) {
      return null;
    }
    for (int i = 2; i < call.size(); i++) {
      IExpr arg = call.get(i);
      if (arg.isList3() && arg.first().isSymbol()
          && (isInfinite(arg.second()) || isInfinite(((IAST) arg).arg3()))) {
        InfiniteRange range = new InfiniteRange(call, offset);
        return range.call == null ? null : range;
      }
    }
    return null;
  }

  /** The plot over the finite ranges. */
  public IAST call() {
    return call;
  }

  private static boolean isInfinite(IExpr bound) {
    return bound.isInfinity() || bound.isNegativeInfinity();
  }

  /** Where a coordinate stands on the axis; <code>NaN</code> if it is no real number. */
  private double position(IExpr coordinate) {
    if (isInfinite(coordinate)) {
      return logarithmic && coordinate.isNegativeInfinity() ? Double.NaN
          : position(coordinate.isInfinity() ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY);
    }
    return position(logarithmic ? Math.log10(coordinate.evalfNaN()) : coordinate.evalfNaN());
  }

  /** Where the number <code>x</code>, the logarithm on a logarithmic axis, stands. */
  private double position(double x) {
    if (logarithmic) {
      x = Math.max(-LOG_INFINITY, Math.min(LOG_INFINITY, x));
    }
    // not through x^2, which overflows
    return Math.max(-END, Math.min(END, parameterPosition(x)));
  }

  /** The ends of the parameter range between which the samples follow the curves of a plot. */
  private double[] followedEnds(IAST plot, double[] range) {
    EvalEngine engine = EvalEngine.get();
    int points = defaultOr(plot, S.PlotPoints).toIntDefault(CURVE_POINTS);
    return followedEnds(range[0], range[1], points, t -> {
      List<double[]> result = new ArrayList<>();
      appendPoints(engine.evalQuiet(F.N(F.subst(plot.arg1(), variables.get(0), F.num(t)))),
          result);
      return result;
    });
  }

  /** The points, lists of <code>offset</code> real numbers, in the value of a plot's functions. */
  private void appendPoints(IExpr value, List<double[]> points) {
    if (value.isList() && value.argSize() == offset
        && ((IAST) value).forAll(coordinate -> coordinate.isReal())) {
      double[] point = new double[offset];
      for (int i = 0; i < offset; i++) {
        point[i] = ((IAST) value).get(i + 1).evalfNaN();
      }
      points.add(point);
    } else if (value.isAST()) {
      for (IExpr arg : (IAST) value) {
        appendPoints(arg, points);
      }
    }
  }

  /**
   * The ends of an infinite parameter range between which the samples follow the curves. The
   * distance of the parameters grows without bound towards infinity, so that the samples of a curve
   * which goes on turning, like a circle, are joined by chords across it from some parameter on.
   * The range ends there.
   *
   * @param from the position of the one end
   * @param to the position of the other end
   * @param steps the number of steps the range is sampled in
   * @param curves the points of the curves at a parameter
   * @return the positions of the two ends, unchanged where the curves don't turn
   */
  static double[] followedEnds(double from, double to, int steps,
      DoubleFunction<List<double[]>> curves) {
    double low = Math.min(from, to);
    double high = Math.max(from, to);
    double step = (high - low) / Math.max(1, steps);
    double core = parameterPosition(CORE);
    double[] size = sizes(Math.max(low, -core), Math.min(high, core), curves);
    if (size.length == 0) {
      size = sizes(low, high, curves);
    }
    double first = low == -END ? followed(Math.min(high, -core), low, -step, size, curves) : low;
    double last = high == END ? followed(Math.max(low, core), high, step, size, curves) : high;
    return from < to ? new double[] {first, last} : new double[] {last, first};
  }

  /** The largest extent of each curve between two positions, empty if they have no point there. */
  private static double[] sizes(double low, double high, DoubleFunction<List<double[]>> curves) {
    final int samples = 50;
    List<double[]> min = new ArrayList<>();
    List<double[]> max = new ArrayList<>();
    for (int i = 0; i <= samples && low < high; i++) {
      List<double[]> points = curves.apply(parameterAt(low + i * (high - low) / samples));
      for (int curve = 0; curve < points.size(); curve++) {
        double[] point = points.get(curve);
        if (curve == min.size()) {
          min.add(point.clone());
          max.add(point.clone());
        }
        for (int k = 0; k < point.length; k++) {
          min.get(curve)[k] = fmin(min.get(curve)[k], point[k]);
          max.get(curve)[k] = -fmin(-max.get(curve)[k], -point[k]);
        }
      }
    }
    double[] sizes = new double[min.size()];
    for (int curve = 0; curve < sizes.length; curve++) {
      for (int k = 0; k < min.get(curve).length; k++) {
        sizes[curve] = -fmin(-sizes[curve], min.get(curve)[k] - max.get(curve)[k]);
      }
    }
    return sizes;
  }

  /** The smaller one of two numbers, or the one which is a number. */
  private static double fmin(double a, double b) {
    return Double.isNaN(a) ? b : Double.isNaN(b) ? a : Math.min(a, b);
  }

  /** The position up to which the samples from <code>start</code> towards an end follow the curves. */
  private static double followed(double start, double end, double step, double[] size,
      DoubleFunction<List<double[]>> curves) {
    EvalEngine engine = EvalEngine.get();
    List<double[]> beforeLast = List.of();
    List<double[]> last = List.of();
    int turns = 0;
    for (int i = 0; Math.abs(i * step) < Math.abs(end - start); i++) {
      engine.checkTimeLimit();
      List<double[]> next = curves.apply(parameterAt(start + i * step));
      boolean turned = false;
      if (beforeLast.size() == next.size() && last.size() == next.size()
          && next.size() <= size.length) {
        for (int k = 0; k < next.size() && !turned; k++) {
          turned = isTurn(beforeLast.get(k), last.get(k), next.get(k), SHORT_STEP * size[k]);
        }
      }
      turns = turned ? turns + 1 : 0;
      // a single turn is a corner or a jump of the curve
      if (turns == 3) {
        // a range which begins that far out would be left without samples to draw it from
        return i < 10 && Math.abs(start) > parameterPosition(CORE) ? end : start + i * step;
      }
      beforeLast = last;
      last = next;
    }
    return end;
  }

  private static boolean isTurn(double[] a, double[] b, double[] c, double shortStep) {
    double ab = 0.0;
    double bc = 0.0;
    double dot = 0.0;
    for (int k = 0; k < a.length; k++) {
      ab += (b[k] - a[k]) * (b[k] - a[k]);
      bc += (c[k] - b[k]) * (c[k] - b[k]);
      dot += (b[k] - a[k]) * (c[k] - b[k]);
    }
    return Math.sqrt(Math.max(ab, bc)) > shortStep && dot < TURN * Math.sqrt(ab * bc);
  }

  /** Where a parameter stands on its squeezed range, infinity included. */
  static double parameterPosition(double x) {
    return Double.isInfinite(x) ? Math.copySign(END, x) : 10.0 * (x / (5.0 + Math.hypot(5.0, x)));
  }

  /** The parameter which stands at the position <code>s</code>. */
  static double parameterAt(double s) {
    return 100.0 * s / (100.0 - s * s);
  }

  /** The coordinate which stands at the position <code>s</code> of the axis. */
  private IExpr coordinate(IExpr s) {
    IExpr x = F.Times(F.C100, s, F.Power(F.Subtract(F.C100, F.Sqr(s)), F.CN1));
    return logarithmic ? F.Power(F.C10, x) : x;
  }

  /** The variables replaced by the coordinates which stand at their positions. */
  private IExpr withCoordinates(IExpr expr) {
    IASTAppendable rules = F.ListAlloc(variables.size());
    for (int k = 0; k < variables.size(); k++) {
      if (ends.get(k) != null) {
        rules.append(F.Rule(variables.get(k), coordinate(variables.get(k))));
      }
    }
    return F.subst(expr, rules);
  }

  /**
   * A function of the coordinates, as a <code>RegionFunction</code>, which is given their positions
   * instead.
   */
  private IExpr ofPositions(IExpr function) {
    IASTAppendable call = F.ast(function);
    for (int k = 1; k <= offset; k++) {
      call.append(F.Slot(k));
    }
    for (int k = 0; k < variables.size(); k++) {
      IExpr slot = F.Slot(offset + k + 1);
      call.append(ends.get(k) == null ? slot : coordinate(slot));
    }
    call.append(F.SlotSequence(offset + variables.size() + 1));
    return F.Function(call);
  }

  private IAST rewrite(IAST plot, List<IAST> iterators) {
    // the positions on a logarithmic axis are drawn on a linear one
    ISymbol head = plot.topHead();
    if (logarithmic) {
      head = head == S.LogLogPlot ? S.LogPlot : S.Plot;
    }
    IASTAppendable result = F.ast(head, plot.argSize() + 1);
    result.append(withCoordinates(plot.arg1()));
    for (int k = 0; k < iterators.size(); k++) {
      double[] range = ends.get(k);
      result.append(range == null ? iterators.get(k)
          : F.list(variables.get(k), F.num(range[0]), F.num(range[1])));
    }
    for (int i = iterators.size() + 2; i < plot.size(); i++) {
      result.append(optionOfPositions(plot.get(i), plot));
    }
    if (plot.head() == S.Plot3D) {
      appendMesh(result, plot);
    }
    if (logarithmic) {
      appendChangedOptions(result, plot);
      if (GraphicsOptions.optionValue(result, S.AxesOrigin, S.Automatic).isAutomatic()) {
        // a logarithmic axis has no 0, the other axis stands at its lower end
        double[] range = ends.get(0);
        setOption(result, S.AxesOrigin,
            F.list(F.num(Math.min(range[0], range[1])), S.Automatic));
      }
    }
    if (plot.head() == S.ParametricPlot3D && iterators.size() == 1
        && defaultOr(plot, S.PlotPoints).isAutomatic()) {
      setOption(result, S.PlotPoints, F.ZZ(CURVE_POINTS));
    }
    return result;
  }

  /** An option, or a list of options, with the coordinates in it replaced by their positions. */
  private IExpr optionOfPositions(IExpr option, IAST plot) {
    if (option.isList()) {
      return ((IAST) option).map(x -> optionOfPositions(x, plot), 1);
    }
    if (!option.isRuleAST()) {
      return option;
    }
    IExpr value = option.second();
    IExpr changed = value;
    IExpr name = option.first();
    if (name == S.RegionFunction) {
      changed = isFunction(value) ? ofPositions(value) : value;
    } else if (name == S.ColorFunction) {
      // only the unscaled colour function of a curve or a surface is given the coordinates
      boolean ofCoordinates = plot.head() != S.ContourPlot && plot.head() != S.DensityPlot
          && GraphicsOptions.optionValue(plot, S.ColorFunctionScaling, S.True).isFalse();
      changed = ofCoordinates && isFunction(value) ? ofPositions(value) : value;
    } else if (name == S.MeshFunctions) {
      changed = value.isList() ? ((IAST) value).map(f -> isFunction(f) ? ofPositions(f) : f, 1)
          : isFunction(value) ? ofPositions(value) : value;
    } else if (name == S.Mesh) {
      if (GraphicsOptions.optionValue(plot, S.MeshFunctions, S.Automatic).isAutomatic()) {
        changed = perAxis(value, this::listOfPositions);
      }
    } else if (name == S.Exclusions) {
      changed = withCoordinates(variables.size() == 1 ? exclusionsAtPositions(value) : value);
    } else if (name == S.EvaluationMonitor) {
      changed = withCoordinates(value);
    } else if (name == S.PlotRange && offset == 0) {
      changed = perAxis(value, this::listOfPositions);
    } else if (name == S.AxesOrigin && offset == 0) {
      changed = perAxis(value, x -> listOfPositions(F.list(x)).first());
    } else if ((name == S.Epilog || name == S.Prolog) && offset == 0 && plot.head() != S.Plot3D) {
      // over a three dimensional plot they are drawn in the coordinates of the image
      changed = graphicsAtPositions(value);
    }
    return changed == value ? option : ((IAST) option).setAtCopy(2, changed);
  }

  /**
   * The <code>Exclusions</code> of a curve, in which a number is a value of the variable. A number
   * which isn't on the axis excludes nothing.
   */
  private IExpr exclusionsAtPositions(IExpr value) {
    if (value.isList()) {
      IASTAppendable result = F.ListAlloc(value.argSize());
      for (IExpr entry : (IAST) value) {
        result.append(exclusionsAtPositions(entry));
      }
      return result;
    }
    if (Double.isNaN(value.evalfNaN()) && !isInfinite(value)) {
      return value;
    }
    double position = position(value);
    return Double.isNaN(position) ? F.CEmptyList : F.num(position);
  }

  /** Graphics primitives, wherever they are written in lists and wrappers, at their positions. */
  private IExpr graphicsAtPositions(IExpr graphics) {
    if (graphics.isList()) {
      return ((IAST) graphics).map(this::graphicsAtPositions, 1);
    }
    if (!graphics.isAST() || graphics.argSize() < 1 || !graphics.head().isBuiltInSymbol()) {
      return graphics;
    }
    IAST primitive = (IAST) graphics;
    IExpr first = primitive.arg1();
    switch (((IBuiltInSymbol) primitive.head()).ordinal()) {
      case ID.Point:
      case ID.Line:
      case ID.Polygon:
      case ID.Triangle:
      case ID.Arrow:
      case ID.BezierCurve:
      case ID.BSplineCurve:
      case ID.GraphicsComplex:
        // the primitives of a complex name its points by their numbers
        return primitive.setAtCopy(1, pointsAtPositions(first));
      case ID.Text:
      case ID.Inset:
        return primitive.argSize() < 2 ? primitive
            : primitive.setAtCopy(2, pointsAtPositions(primitive.arg2()));
      case ID.Rectangle:
        return rectangleAtPositions(primitive);
      case ID.Circle:
      case ID.Disk:
        return ellipseAtPositions(primitive);
      case ID.Style:
      case ID.Tooltip:
      case ID.Annotation:
      case ID.Hyperlink:
      case ID.Button:
      case ID.EventHandler:
      case ID.StatusArea:
      case ID.GraphicsGroup:
        return primitive.setAtCopy(1, graphicsAtPositions(first));
      default:
        return graphics;
    }
  }

  /** A point of two coordinates or a nested list of points, with their positions. */
  private IExpr pointsAtPositions(IExpr points) {
    if (points.isAST(S.Offset, 3)) {
      return ((IAST) points).setAtCopy(2, pointsAtPositions(points.second()));
    }
    if (!points.isList()) {
      // Scaled and ImageScaled count from the sides of the picture
      return points.isAST(S.Line) || points.isAST(S.BezierCurve) || points.isAST(S.BSplineCurve) //
          ? graphicsAtPositions(points)
          : points;
    }
    if (isPoint(points)) {
      return perAxis(points, x -> listOfPositions(F.list(x)).first());
    }
    return ((IAST) points).map(this::pointsAtPositions, 1);
  }

  private static boolean isPoint(IExpr expr) {
    return expr.isList2() && !expr.first().isList() && !expr.second().isList()
        && (!expr.first().isAST() || isInfinite(expr.first())
            || expr.first().isNumericFunction(true));
  }

  /** <code>Rectangle({x,y})</code> is a square with sides of length 1. */
  private IExpr rectangleAtPositions(IAST rectangle) {
    IExpr corner = rectangle.arg1();
    if (!isPoint(corner)) {
      return rectangle;
    }
    IAST changed = rectangle.setAtCopy(1, pointsAtPositions(corner));
    if (rectangle.argSize() > 1 && !rectangle.arg2().isRuleAST()) {
      return changed.setAtCopy(2, pointsAtPositions(rectangle.arg2()));
    }
    IASTAppendable result = changed.copyAppendable(1);
    result.append(2, pointsAtPositions(
        EvalEngine.get().evaluate(F.Plus(corner, F.List(F.C1, F.C1)))));
    return result;
  }

  /** A circle or a disk, which fills the positions between its smallest and largest coordinates. */
  private IExpr ellipseAtPositions(IAST circle) {
    IExpr center = circle.arg1();
    IExpr radius = circle.argSize() > 1 ? circle.arg2() : F.C1;
    IAST radii = radius.isList2() ? (IAST) radius : F.List(radius, radius);
    if (!isPoint(center) || Double.isNaN(radii.arg1().evalfNaN())
        || Double.isNaN(radii.arg2().evalfNaN())) {
      return circle;
    }
    IASTAppendable newCenter = ((IAST) center).copyAppendable();
    IASTAppendable newRadii = radii.copyAppendable();
    for (int k = 1; k <= ends.size() && k <= 2; k++) {
      if (ends.get(k - 1) != null) {
        double x = newCenter.get(k).evalfNaN();
        double r = radii.get(k).evalfNaN();
        double low = position(F.num(x - r));
        double high = position(F.num(x + r));
        if (Double.isNaN(low) || Double.isNaN(high)) {
          return circle;
        }
        newCenter.set(k, F.num((low + high) / 2.0));
        newRadii.set(k, F.num((high - low) / 2.0));
      }
    }
    IASTAppendable result = circle.copyAppendable();
    result.set(1, newCenter);
    if (circle.argSize() > 1) {
      result.set(2, newRadii);
    } else {
      result.append(newRadii);
    }
    return result;
  }

  private static boolean isFunction(IExpr value) {
    return !value.isString() && !value.isAutomatic() && !value.isNone() && !value.isTrue()
        && !value.isFalse();
  }

  /** The entries of a list which belong to an infinite range, changed by <code>change</code>. */
  private IExpr perAxis(IExpr value, UnaryOperator<IExpr> change) {
    if (!value.isList()) {
      return value;
    }
    IASTAppendable result = ((IAST) value).copyAppendable();
    for (int k = 0; k < ends.size() && k < value.argSize(); k++) {
      if (ends.get(k) != null) {
        result.set(k + 1, change.apply(result.get(k + 1)));
      }
    }
    return result;
  }

  /**
   * A list of coordinates <code>x</code>, or of entries <code>{x, ...}</code> like a labelled tick,
   * with the positions in place of the coordinates; anything else as it is.
   */
  private IExpr listOfPositions(IExpr list) {
    if (!list.isList()) {
      return list;
    }
    return ((IAST) list).map(entry -> {
      IExpr coordinate = entry.isList() && entry.argSize() >= 1 ? entry.first() : entry;
      double position = position(coordinate);
      if (Double.isNaN(position)) {
        return entry;
      }
      return entry.isList() ? ((IAST) entry).setAtCopy(1, F.num(position)) : F.num(position);
    }, 1);
  }

  /**
   * Lines at even distances in <code>x</code> do not exist on an infinite axis, so the automatic
   * mesh of a surface is the line at 0 there.
   */
  private void appendMesh(IASTAppendable result, IAST plot) {
    if (!defaultOr(plot, S.Mesh).isAutomatic() || !defaultOr(plot, S.MeshFunctions).isAutomatic()) {
      return;
    }
    IASTAppendable mesh = F.ListAlloc(ends.size());
    boolean atZero = false;
    for (double[] range : ends) {
      boolean both = range != null && Math.abs(range[0]) == END && Math.abs(range[1]) == END;
      mesh.append(both ? F.list(F.C0) : F.ZZ(AUTOMATIC_MESH));
      atZero |= both;
    }
    if (atZero) {
      setOption(result, S.Mesh, mesh);
    }
  }

  /** Put an option into the call in the place of the one it may have. */
  private void setOption(IASTAppendable result, ISymbol name, IExpr value) {
    for (int i = result.argSize(); i > ends.size() + 1; i--) {
      if (result.get(i).isRuleAST() && result.get(i).first() == name) {
        result.remove(i);
      }
    }
    result.append(F.Rule(name, value));
  }

  /** The number of mesh lines of a surface in the direction of a finite range. */
  private static final int AUTOMATIC_MESH = 15;

  /**
   * The options of a logarithmic plot which SetOptions has changed, and the call doesn't name, in
   * the call of the plot which draws it.
   */
  private static void appendChangedOptions(IASTAppendable result, IAST plot) {
    EvalEngine engine = EvalEngine.get();
    IExpr options = engine.evaluate(F.Options(plot.topHead()));
    IExpr defaults = engine.evaluate(F.Options(result.topHead()));
    if (options.isList() && defaults.isList()) {
      for (IExpr option : (IAST) options) {
        if (option.isRuleAST() && option.first().isSymbol()) {
          ISymbol name = (ISymbol) option.first();
          if (GraphicsOptions.optionValue(plot, name, F.NIL).isNIL() && !option.second()
              .equals(GraphicsOptions.optionValue((IAST) defaults, name, option.second()))) {
            result.append(option);
          }
        }
      }
    }
  }

  /** The option of the call, or else the one of the function, which SetOptions may have changed. */
  private static IExpr defaultOr(IAST plot, ISymbol option) {
    IExpr value = GraphicsOptions.optionValue(plot, option, F.NIL);
    if (value.isPresent()) {
      return value;
    }
    IExpr defaults = EvalEngine.get().evaluate(F.Options(plot.topHead()));
    return defaults.isList() ? GraphicsOptions.optionValue((IAST) defaults, option, S.Automatic)
        : S.Automatic;
  }

  /**
   * The finished picture with its axes labelled with the coordinates, and the variables in labels
   * and legends as they were written.
   *
   * @param picture the value of {@link #call()}
   */
  public IExpr labelled(IExpr picture) {
    if (picture.isNIL()) {
      return picture;
    }
    IExpr result = picture;
    for (int k = 0; k < variables.size(); k++) {
      ISymbol variable = variables.get(k);
      if (ends.get(k) != null && !result.isFree(variable)) {
        IExpr coordinate = coordinate(variable);
        result = F.subst(result, F.Rule(coordinate, variable));
        result =
            F.subst(result, F.Rule(EvalEngine.get().evaluate(coordinate), variable));
      }
    }
    // a parameter has no axis
    return offset > 0 ? result : withTicks(result);
  }

  private IExpr withTicks(IExpr picture) {
    if (picture.isAST(S.Legended) && picture.argSize() >= 1) {
      return ((IAST) picture).setAtCopy(1, withTicks(picture.first()));
    }
    if (picture.isAST(S.Graphics3D)) {
      return withAxes((IAST) picture, S.Ticks, 3);
    }
    if (!picture.isAST(S.Graphics)) {
      return picture;
    }
    IAST graphics = withAxes((IAST) picture, S.Ticks, 2);
    IExpr gridLines = GraphicsOptions.optionValue(graphics, S.GridLines, S.None);
    if (!gridLines.isNone() && !gridLines.isFalse()) {
      graphics = withAxes(graphics, S.GridLines, 2);
    }
    IExpr frame = GraphicsOptions.optionValue(graphics, S.Frame, S.False);
    return frame.isFalse() || frame.isNone() ? graphics : withFrameTicks(graphics);
  }

  /** The ticks or the grid lines of the axes, <code>{x, y}</code> or <code>{x, y, z}</code>. */
  private IAST withAxes(IAST graphics, ISymbol option, int dimension) {
    IExpr written = GraphicsOptions.optionValue(graphics, option, S.Automatic);
    if (written.isNone() || written.isFalse()) {
      return graphics;
    }
    IASTAppendable axes = F.ListAlloc(dimension);
    for (int k = 0; k < dimension; k++) {
      IExpr spec = written.isList() && written.argSize() > k ? ((IAST) written).get(k + 1)
          : written.isList() ? S.Automatic : written;
      axes.append(axis(spec, k, option == S.Ticks));
    }
    return ListPlot.withOption(graphics, option, axes);
  }

  /** The ticks of a frame, <code>{{left, right}, {bottom, top}}</code>. */
  private IAST withFrameTicks(IAST graphics) {
    IExpr written = GraphicsOptions.optionValue(graphics, S.FrameTicks, S.Automatic);
    if (written.isNone() || written.isFalse()) {
      return graphics;
    }
    IASTAppendable edges = F.ListAlloc(2);
    boolean axes = written.isList() && written.argSize() == 2;
    for (int k = 1; k >= 0; k--) {
      // {x, y} or {{left, right}, {bottom, top}}
      boolean byEdge = axes && written.first().isList2() && written.second().isList2()
          && !written.first().first().isNumber() && !written.second().first().isNumber();
      if (written.isList() && !axes) {
        return graphics;
      }
      IExpr near = byEdge ? ((IAST) written).get(2 - k).first()
          : axes ? ((IAST) written).get(k + 1) : written;
      IExpr far = byEdge ? ((IAST) written).get(2 - k).second() : near;
      // the far edge has the ticks without the labels, unless its own are written out
      edges.append(F.list(axis(near, k, true),
          far.isList() ? axis(far, k, true) : withoutLabels(axis(far, k, true))));
    }
    return ListPlot.withOption(graphics, S.FrameTicks, edges);
  }

  private static IExpr withoutLabels(IExpr ticks) {
    return ticks.isList()
        ? ((IAST) ticks).map(tick -> F.list(tick.first(), F.CEmptyString), 1)
        : ticks;
  }

  /**
   * The setting of one axis for the ticks or the grid lines, in positions.
   *
   * @param labels <code>true</code> for ticks <code>{position, label}</code>, <code>false</code>
   *        for the positions alone
   */
  private IExpr axis(IExpr written, int k, boolean labels) {
    if (k >= ends.size() || ends.get(k) == null || written.isNone() || written.isFalse()) {
      return written;
    }
    if (written.isList()) {
      return ((IAST) written).map(entry -> {
        // a tick without a label is labelled with its coordinate
        IExpr tick = labels && !entry.isList() ? F.list(entry, entry) : entry;
        return listOfPositions(F.list(tick)).first();
      }, 1);
    }
    IASTAppendable ticks = F.ListAlloc();
    for (IExpr value : tickValues(ends.get(k))) {
      IExpr position = F.num(position(value));
      ticks.append(labels ? F.list(position, label(value)) : position);
    }
    return ticks;
  }

  /** The label of a tick: a power of 10 with more than three zeros is written as a power. */
  private IExpr label(IExpr value) {
    if (logarithmic && !value.isZero() && !value.isInfinity()) {
      int exponent = (int) Math.round(Math.log10(value.evalfNaN()));
      if (Math.abs(exponent) > 3) {
        return F.binaryAST2(S.Superscript, F.C10, F.ZZ(exponent));
      }
      return exponent < 0 ? F.stringx("0." + "0".repeat(-exponent - 1) + "1") : value;
    }
    return value;
  }

  /**
   * The labelled coordinates of an axis: its ends, 0 and, outwards from there, the numbers
   * <code>1, 2, 5, 10, 20, ...</code> which keep their distance.
   *
   * @param range the positions of the two ends
   */
  private List<IExpr> tickValues(double[] range) {
    double low = Math.min(range[0], range[1]);
    double high = Math.max(range[0], range[1]);
    // the powers of 10 are wider than the numbers
    double distance = (logarithmic ? 0.1 : TICK_DISTANCE) * (high - low);
    List<IExpr> values = new ArrayList<>();
    List<Double> taken = new ArrayList<>();
    if (low == position(Double.NEGATIVE_INFINITY)) {
      values.add(logarithmic ? F.C0 : F.CNInfinity);
      taken.add(low);
    }
    if (high == position(Double.POSITIVE_INFINITY)) {
      values.add(F.CInfinity);
      taken.add(high);
    }
    addTick(values, taken, logarithmic ? F.C1 : F.C0, low, high, distance);
    // beyond 10^7 the positions are not told from the end of the axis
    for (int exponent = -1; exponent <= 7; exponent++) {
      for (int digit : new int[] {1, 2, 5}) {
        for (int sign = 1; sign >= -1; sign -= 2) {
          if (logarithmic && (exponent < 0 || exponent > 1)) {
            // the labels are whole powers of 10
            continue;
          }
          IExpr value = exponent < 0 ? F.QQ(sign * digit, 10)
              : F.ZZ(sign * digit * Math.round(Math.pow(10.0, exponent)));
          addTick(values, taken, logarithmic ? F.Power(F.C10, value).eval() : value, low, high,
              distance);
        }
      }
    }
    values.sort(Comparator.comparingDouble(this::position));
    return values;
  }

  private void addTick(List<IExpr> values, List<Double> taken, IExpr value, double low,
      double high, double distance) {
    double position = position(value);
    if (position < low || position > high) {
      return;
    }
    for (double other : taken) {
      if (Math.abs(other - position) < distance) {
        return;
      }
    }
    values.add(value);
    taken.add(position);
  }
}
