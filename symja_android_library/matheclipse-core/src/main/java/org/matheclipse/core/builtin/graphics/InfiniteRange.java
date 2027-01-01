package org.matheclipse.core.builtin.graphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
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
 */
public final class InfiniteRange {

  /** Where infinity stands on the axis: so close to 10 that the function has reached its limit. */
  private static final double END = 10.0 - 1.0e-5;

  /** The smallest distance of two labelled ticks, as a part of the length of the axis. */
  private static final double TICK_DISTANCE = 0.08;

  /** The call over finite ranges. */
  private final IAST call;

  /** The variables of the ranges, in their order. */
  private final List<ISymbol> variables = new ArrayList<>();

  /** The positions of the two ends of each range on its axis, <code>null</code> if it is finite. */
  private final List<double[]> ends = new ArrayList<>();

  private InfiniteRange(IAST call) {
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
    this.call = infinite ? rewrite(call, iterators) : null;
  }

  /**
   * Read the ranges behind the first argument of a plot.
   *
   * @param call the plot with evaluated arguments
   * @return <code>null</code> if no range is infinite
   */
  public static InfiniteRange of(IAST call) {
    for (int i = 2; i < call.size(); i++) {
      IExpr arg = call.get(i);
      if (arg.isList3() && arg.first().isSymbol()
          && (isInfinite(arg.second()) || isInfinite(((IAST) arg).arg3()))) {
        InfiniteRange range = new InfiniteRange(call);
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
  private static double position(IExpr coordinate) {
    if (isInfinite(coordinate)) {
      return coordinate.isInfinity() ? END : -END;
    }
    return position(coordinate.evalfNaN());
  }

  private static double position(double x) {
    // not through x^2, which overflows
    return Math.max(-END, Math.min(END, 10.0 * (x / (5.0 + Math.hypot(5.0, x)))));
  }

  /** The coordinate which stands at the position <code>s</code> of the axis. */
  private static IExpr coordinate(IExpr s) {
    return F.Times(F.C100, s, F.Power(F.Subtract(F.C100, F.Sqr(s)), F.CN1));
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
    for (int k = 0; k < variables.size(); k++) {
      IExpr slot = F.Slot(k + 1);
      call.append(ends.get(k) == null ? slot : coordinate(slot));
    }
    call.append(F.SlotSequence(variables.size() + 1));
    return F.Function(call);
  }

  private IAST rewrite(IAST plot, List<IAST> iterators) {
    IASTAppendable result = F.ast(plot.head(), plot.argSize() + 1);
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
      boolean ofCoordinates = (plot.head() == S.Plot || plot.head() == S.Plot3D)
          && GraphicsOptions.optionValue(plot, S.ColorFunctionScaling, S.True).isFalse();
      changed = ofCoordinates && isFunction(value) ? ofPositions(value) : value;
    } else if (name == S.MeshFunctions) {
      changed = value.isList() ? ((IAST) value).map(f -> isFunction(f) ? ofPositions(f) : f, 1)
          : isFunction(value) ? ofPositions(value) : value;
    } else if (name == S.Mesh) {
      if (GraphicsOptions.optionValue(plot, S.MeshFunctions, S.Automatic).isAutomatic()) {
        changed = perAxis(value, InfiniteRange::listOfPositions);
      }
    } else if (name == S.Exclusions) {
      changed = withCoordinates(value);
    } else if (name == S.EvaluationMonitor) {
      changed = withCoordinates(value);
    } else if (name == S.PlotRange) {
      changed = perAxis(value, InfiniteRange::listOfPositions);
    }
    return changed == value ? option : ((IAST) option).setAtCopy(2, changed);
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
  private static IExpr listOfPositions(IExpr list) {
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
      for (int i = result.argSize(); i > ends.size() + 1; i--) {
        if (result.get(i).isRuleAST() && result.get(i).first() == S.Mesh) {
          result.remove(i);
        }
      }
      result.append(F.Rule(S.Mesh, mesh));
    }
  }

  /** The number of mesh lines of a surface in the direction of a finite range. */
  private static final int AUTOMATIC_MESH = 15;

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
    return withTicks(result);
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
      ticks.append(labels ? F.list(position, value) : position);
    }
    return ticks;
  }

  /**
   * The labelled coordinates of an axis: its ends, 0 and, outwards from there, the numbers
   * <code>1, 2, 5, 10, 20, ...</code> which keep their distance.
   *
   * @param range the positions of the two ends
   */
  private static List<IExpr> tickValues(double[] range) {
    double low = Math.min(range[0], range[1]);
    double high = Math.max(range[0], range[1]);
    double distance = TICK_DISTANCE * (high - low);
    List<IExpr> values = new ArrayList<>();
    List<Double> taken = new ArrayList<>();
    if (low == -END) {
      values.add(F.CNInfinity);
      taken.add(low);
    }
    if (high == END) {
      values.add(F.CInfinity);
      taken.add(high);
    }
    addTick(values, taken, F.C0, low, high, distance);
    // beyond 10^7 the positions are not told from the end of the axis
    for (int exponent = -1; exponent <= 7; exponent++) {
      for (int digit : new int[] {1, 2, 5}) {
        for (int sign = 1; sign >= -1; sign -= 2) {
          IExpr value = exponent < 0 ? F.QQ(sign * digit, 10)
              : F.ZZ(sign * digit * Math.round(Math.pow(10.0, exponent)));
          addTick(values, taken, value, low, high, distance);
        }
      }
    }
    values.sort((a, b) -> Double.compare(position(a), position(b)));
    return values;
  }

  private static void addTick(List<IExpr> values, List<Double> taken, IExpr value, double low,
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
