package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Operations on the {@link TemporalData} objects of time series and event series. The time stamps
 * are real numbers or dates.
 */
public final class TemporalOperations {

  /** The times and the values of one path. */
  private static final class Path {
    final IAST times;
    final IAST values;

    Path(IAST times, IAST values) {
      this.times = times;
      this.values = values;
    }
  }

  private interface PathOperation {
    /** @return the new path, or <code>null</code> if the path doesn't allow the operation */
    Path apply(IAST times, IAST values);
  }

  private abstract static class Operation extends AbstractFunctionEvaluator {
    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /** Apply the operation to every path of the temporal data object <code>data</code>. */
  private static @AllowNIL IExpr eachPath(TemporalData.Data data, PathOperation operation) {
    if (data == null) {
      return F.NIL;
    }
    IAST[] paths = new IAST[data.paths.length];
    IAST[] times = new IAST[data.paths.length];
    for (int i = 0; i < paths.length; i++) {
      Path path = operation.apply(data.times[i], data.paths[i]);
      if (path == null) {
        return F.NIL;
      }
      times[i] = path.times;
      paths[i] = path.values;
    }
    return TemporalData.Data.build(data.type, paths, times);
  }

  /** The single path of a temporal data object, else <code>null</code>. */
  private static TemporalData.Data onePath(IExpr expr, EvalEngine engine) {
    TemporalData.Data data = TemporalData.Data.of(expr, engine);
    return data != null && data.paths.length == 1 ? data : null;
  }

  private static TemporalData.SampledPath sampled(TemporalData.Data data, int i,
      EvalEngine engine) {
    return TemporalData.SampledPath.of(data.times[i], data.paths[i], engine);
  }

  private static IExpr apply(IExpr function, IExpr argument, EvalEngine engine) {
    engine.checkTimeLimit();
    return engine.evaluate(F.unaryAST1(function, argument));
  }

  /** <code>TimeSeriesMap(f, series)</code> - <code>f</code> applied to every value. */
  static final class TimeSeriesMap extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return eachPath(TemporalData.Data.of(ast.arg2(), engine), (times, values) -> new Path(times,
          F.mapRange(1, values.size(), i -> apply(ast.arg1(), values.get(i), engine))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /** <code>TimeSeriesShift(series, dt)</code> - every time stamp moved by <code>dt</code>. */
  static final class TimeSeriesShift extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr shift = ast.arg2();
      if (shift.isList()) {
        return F.NIL;
      }
      return eachPath(TemporalData.Data.of(ast.arg1(), engine), (times, values) -> new Path(
          F.mapRange(1, times.size(), i -> {
            engine.checkTimeLimit();
            return engine.evaluate(F.Plus(times.get(i), shift));
          }), values));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>TimeSeriesWindow(series, {tmin, tmax})</code> - the part of the series from
   * <code>tmin</code> to <code>tmax</code>, both included. <code>Automatic</code> and an infinity
   * leave a side open; <code>All</code> gives a <code>Failure</code>.
   */
  static final class TimeSeriesWindow extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      if (data == null || !ast.arg2().isList2()) {
        return F.NIL;
      }
      if (ast.arg2().first() == S.All) {
        // The left point of the window specification `1` is expected to be a valid date or a
        // numeric expression.
        return failure("LeftTimeWindow", "bdtmn", engine);
      }
      if (ast.arg2().second() == S.All) {
        // The right point of the window specification `1` is expected to be a valid date or a
        // numeric expression.
        return failure("RightTimeWindow", "bdtmx", engine);
      }
      double first = bound(ast.arg2().first(), Double.NEGATIVE_INFINITY, engine);
      double second = bound(ast.arg2().second(), Double.POSITIVE_INFINITY, engine);
      if (Double.isNaN(first) || Double.isNaN(second)) {
        return F.NIL;
      }
      final double low = Math.min(first, second);
      final double high = Math.max(first, second);
      final int[] count = new int[1];
      IExpr result = eachPath(data, (times, values) -> {
        double[] keys = TemporalData.timeKeys(times, engine);
        if (keys == null) {
          return null;
        }
        IASTAppendable newTimes = F.ListAlloc();
        IASTAppendable newValues = F.ListAlloc();
        for (int i = 0; i < keys.length; i++) {
          if (keys[i] >= low && keys[i] <= high) {
            newTimes.append(times.get(i + 1));
            newValues.append(values.get(i + 1));
          }
        }
        count[0] += newTimes.argSize();
        return new Path(newTimes, newValues);
      });
      if (result.isPresent() && count[0] == 0) {
        // The window `1` contains no values of the series.
        Errors.printMessage(S.TimeSeriesWindow, "tswndt", F.list(ast.arg2()), engine);
      }
      return result;
    }

    /** Print the message <code>tag</code> for the end <code>All</code> and return a failure. */
    private static IExpr failure(String failureTag, String tag, EvalEngine engine) {
      Errors.printMessage(S.TimeSeriesWindow, tag, F.list(S.All), engine);
      IASTAppendable rules = F.ListAlloc(2);
      rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
          F.binaryAST2(S.MessageName, S.TimeSeriesWindow, F.stringx(tag))));
      rules.append(F.Rule(F.stringx("MessageParameters"), F.list(S.All)));
      return F.binaryAST2(S.Failure, F.stringx(failureTag), F.assoc(rules));
    }

    private static double bound(IExpr bound, double open, EvalEngine engine) {
      if (bound == S.Automatic) {
        return open;
      }
      if (bound.isInfinity()) {
        return Double.POSITIVE_INFINITY;
      }
      if (bound.isNegativeInfinity()) {
        return Double.NEGATIVE_INFINITY;
      }
      IExpr value = TemporalData.timeValue(bound, engine);
      return value.isPresent() ? value.evalf() : Double.NaN;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>TimeSeriesInsert(series, {t, x})</code> or
   * <code>TimeSeriesInsert(series, {{t1, x1}, ...})</code> - the series with these points, which
   * replace the values at their times.
   */
  static final class TimeSeriesInsert extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg2().isList()) {
        return F.NIL;
      }
      IAST spec = (IAST) ast.arg2();
      IAST points;
      if (!spec.isEmpty() && spec.forAll(x -> x.isList2())) {
        points = spec;
      } else if (spec.isList2()) {
        points = F.List(spec);
      } else {
        return F.NIL;
      }
      // the inserted points by their times, a later one replaces an earlier one
      Map<Double, IAST> inserted = new TreeMap<>();
      for (IExpr point : points) {
        IExpr time = TemporalData.timeValue(point.first(), engine);
        if (time.isNIL()) {
          return F.NIL;
        }
        inserted.put(time.evalf(), (IAST) point);
      }
      return eachPath(TemporalData.Data.of(ast.arg1(), engine), (times, values) -> {
        double[] keys = TemporalData.timeKeys(times, engine);
        if (keys == null) {
          return null;
        }
        List<Double> newKeys = new ArrayList<>(keys.length + inserted.size());
        List<IExpr> newTimes = new ArrayList<>(keys.length + inserted.size());
        List<IExpr> newValues = new ArrayList<>(keys.length + inserted.size());
        for (int i = 0; i < keys.length; i++) {
          if (!inserted.containsKey(keys[i])) {
            newKeys.add(keys[i]);
            newTimes.add(times.get(i + 1));
            newValues.add(values.get(i + 1));
          }
        }
        for (Map.Entry<Double, IAST> entry : inserted.entrySet()) {
          newKeys.add(entry.getKey());
          newTimes.add(entry.getValue().arg1());
          newValues.add(entry.getValue().arg2());
        }
        int[] order = TemporalData.order(newKeys.stream().mapToDouble(x -> x).toArray());
        return new Path(F.mapRange(0, order.length, i -> newTimes.get(order[i])),
            F.mapRange(0, order.length, i -> newValues.get(order[i])));
      });
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>TimeSeriesRescale(series, {tmin, tmax})</code> - the time stamps mapped linearly onto
   * the interval from <code>tmin</code> to <code>tmax</code>.
   */
  static final class TimeSeriesRescale extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      if (data == null || !ast.arg2().isList2()) {
        return F.NIL;
      }
      IExpr newFirst = TemporalData.timeValue(ast.arg2().first(), engine);
      IExpr newLast = TemporalData.timeValue(ast.arg2().second(), engine);
      if (newFirst.isNIL() || newLast.isNIL() || !(newFirst.evalf() < newLast.evalf())) {
        // The argument `1` is not a pair of strictly increasing time points.
        return Errors.printMessage(S.TimeSeriesRescale, "trng", F.list(ast.arg2()), engine);
      }
      // the first and the last time of all paths
      IExpr first = F.NIL;
      IExpr last = F.NIL;
      double low = Double.POSITIVE_INFINITY;
      double high = Double.NEGATIVE_INFINITY;
      for (int i = 0; i < data.paths.length; i++) {
        TemporalData.SampledPath path = sampled(data, i, engine);
        if (path == null) {
          return F.NIL;
        }
        if (path.size() == 0) {
          continue;
        }
        if (path.key(0) < low) {
          low = path.key(0);
          first = TemporalData.timeValue(path.time(0), engine);
        }
        if (path.key(path.size() - 1) > high) {
          high = path.key(path.size() - 1);
          last = TemporalData.timeValue(path.time(path.size() - 1), engine);
        }
      }
      if (!(low < high)) {
        return F.NIL;
      }
      final IExpr start = first;
      IExpr factor = engine.evaluate(
          F.Divide(F.Subtract(newLast, newFirst), F.Subtract(last, first)));
      return eachPath(data, (times, values) -> new Path(F.mapRange(1, times.size(), i -> {
        engine.checkTimeLimit();
        IExpr time = TemporalData.timeValue(times.get(i), engine);
        return engine.evaluate(F.Plus(newFirst, F.Times(F.Subtract(time, start), factor)));
      }), values));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>TimeSeriesResample(series)</code> - the series at equally spaced times with the smallest
   * step between its times. The second argument may be a step <code>dt</code>,
   * <code>{tmin, tmax}</code>, <code>{tmin, tmax, dt}</code>, a list of times
   * <code>{{t1, t2, ...}}</code> or the name of a week day of a series of dates.
   */
  static final class TimeSeriesResample extends Operation {
    private static final IBuiltInSymbol[] WEEK_DAYS = {S.Monday, S.Tuesday, S.Wednesday,
        S.Thursday, S.Friday, S.Saturday, S.Sunday};

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      if (data == null) {
        return F.NIL;
      }
      IExpr spec = ast.isAST2() ? ast.arg2() : S.Automatic;
      IExpr weekDay = weekDay(spec);
      return eachPath(data, (times, values) -> {
        if (weekDay.isPresent()) {
          return onWeekDay(times, values, weekDay, engine);
        }
        TemporalData.SampledPath path = TemporalData.SampledPath.of(times, values, engine);
        if (path == null || path.size() == 0) {
          return null;
        }
        IAST newTimes = sampleTimes(path, spec, engine);
        if (newTimes.isNIL()) {
          return null;
        }
        IASTAppendable newValues = F.ListAlloc(newTimes.argSize());
        for (IExpr t : newTimes) {
          IExpr value = resampledValue(path, t, data.isEventSeries(), engine);
          if (value.isNIL()) {
            return null;
          }
          newValues.append(value);
        }
        return new Path(newTimes, newValues);
      });
    }

    private static @AllowNIL IExpr weekDay(IExpr spec) {
      for (IBuiltInSymbol day : WEEK_DAYS) {
        if (spec == day || spec.isString() && spec.toString().equals(day.getSymbolName())) {
          return day;
        }
      }
      return F.NIL;
    }

    private static Path onWeekDay(IAST times, IAST values, IExpr day, EvalEngine engine) {
      IASTAppendable newTimes = F.ListAlloc();
      IASTAppendable newValues = F.ListAlloc();
      for (int i = 1; i < times.size(); i++) {
        engine.checkTimeLimit();
        IExpr time = times.get(i);
        if (time.isReal() || TemporalData.timeValue(time, engine).isNIL()) {
          // only dates have week days
          return null;
        }
        if (engine.evaluate(F.unaryAST1(S.DayName, time)).toString().equals(day.toString())) {
          newTimes.append(time);
          newValues.append(values.get(i));
        }
      }
      return new Path(newTimes, newValues);
    }

    /** The value at <code>t</code>, outside of the path the value of its nearest end. */
    private static @AllowNIL IExpr resampledValue(TemporalData.SampledPath path, IExpr t,
        boolean events, EvalEngine engine) {
      engine.checkTimeLimit();
      IExpr value = path.valueAt(t, !events, !events, engine);
      return value.isNIL() && events && TemporalData.timeValue(t, engine).isPresent()
          ? F.Missing(S.NotAvailable)
          : value;
    }

    private static @AllowNIL IAST sampleTimes(TemporalData.SampledPath path, IExpr spec,
        EvalEngine engine) {
      if (spec.isList1() && spec.first().isList()) {
        return (IAST) spec.first();
      }
      IExpr start = TemporalData.timeValue(path.time(0), engine);
      IExpr end = TemporalData.timeValue(path.time(path.size() - 1), engine);
      IExpr step = F.NIL;
      if (spec.isList()) {
        if (spec.argSize() != 2 && spec.argSize() != 3) {
          return F.NIL;
        }
        IExpr from = spec.first();
        IExpr to = spec.second();
        if (from != S.Automatic && from != S.All) {
          start = TemporalData.timeValue(from, engine);
        }
        if (to != S.Automatic && to != S.All) {
          end = TemporalData.timeValue(to, engine);
        }
        if (spec.argSize() == 3 && ((IAST) spec).arg3() != S.Automatic) {
          step = ((IAST) spec).arg3();
        }
      } else if (spec != S.Automatic) {
        step = spec;
      }
      if (start.isNIL() || end.isNIL()) {
        return F.NIL;
      }
      if (step.isNIL()) {
        step = smallestStep(path, engine);
      }
      if (step.isNIL() || !step.isReal() || !(step.evalf() > 0.0)) {
        return F.NIL;
      }
      double steps = Math.floor((end.evalf() - start.evalf()) / step.evalf() + 1.0e-9);
      if (!(steps >= 0.0)) {
        return F.NIL;
      }
      if (steps >= Config.MAX_AST_SIZE - 1 || steps > 1.0e7) {
        ASTElementLimitExceeded.throwIt((long) steps);
      }
      final IExpr first = start;
      final IExpr dt = step;
      return F.mapRange(0, (int) steps + 1, k -> {
        engine.checkTimeLimit();
        return engine.evaluate(F.Plus(first, F.Times(F.ZZ(k), dt)));
      });
    }

    private static @AllowNIL IExpr smallestStep(TemporalData.SampledPath path, EvalEngine engine) {
      int best = -1;
      double smallest = Double.POSITIVE_INFINITY;
      for (int i = 1; i < path.size(); i++) {
        double gap = path.key(i) - path.key(i - 1);
        if (gap > 0.0 && gap < smallest) {
          smallest = gap;
          best = i;
        }
      }
      if (best < 0) {
        return F.NIL;
      }
      IExpr right = TemporalData.timeValue(path.time(best), engine);
      IExpr left = TemporalData.timeValue(path.time(best - 1), engine);
      return engine.evaluate(F.Subtract(right, left));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>TimeSeriesThread(f, {series1, series2, ...})</code> - <code>f</code> applied to the
   * list of the values of the series at every time stamp of one of them. A time series is
   * interpolated between its times and holds its first and last value outside of them; an event
   * series without an event has the value <code>Missing("NotAvailable")</code>.
   */
  static final class TimeSeriesThread extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg2().isList() || ast.arg2().argSize() == 0) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg2();
      final int n = list.argSize();
      TemporalData.SampledPath[] paths = new TemporalData.SampledPath[n];
      boolean[] events = new boolean[n];
      boolean allEvents = true;
      Map<Double, IExpr> stamps = new TreeMap<>();
      for (int i = 0; i < n; i++) {
        TemporalData.Data data = onePath(list.get(i + 1), engine);
        if (data == null) {
          return F.NIL;
        }
        paths[i] = sampled(data, 0, engine);
        if (paths[i] == null) {
          return F.NIL;
        }
        events[i] = data.isEventSeries();
        allEvents &= events[i];
        for (int rank = 0; rank < paths[i].size(); rank++) {
          stamps.putIfAbsent(paths[i].key(rank), paths[i].time(rank));
        }
      }
      IASTAppendable times = F.ListAlloc(stamps.size());
      IASTAppendable values = F.ListAlloc(stamps.size());
      for (IExpr time : stamps.values()) {
        engine.checkTimeLimit();
        IASTAppendable slice = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          IExpr value = paths[i].valueAt(time, !events[i], !events[i], engine);
          if (value.isNIL()) {
            if (!events[i]) {
              break;
            }
            value = F.Missing(S.NotAvailable);
          }
          slice.append(value);
        }
        if (slice.argSize() == n) {
          times.append(time);
          values.append(apply(ast.arg1(), slice, engine));
        }
      }
      return TemporalData.Data.build(allEvents ? S.EventSeries : S.TimeSeries,
          new IAST[] {values}, new IAST[] {times});
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>RegularlySampledQ(data)</code> - <code>True</code> if the times of every path of a
   * temporal data object, or of a list of pairs <code>{t, x}</code>, are equally spaced, and for
   * a vector of values.
   */
  static final class RegularlySampledQ extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      TemporalData.Data data = TemporalData.Data.of(arg1, engine);
      IAST[] paths;
      if (data != null) {
        paths = data.times;
      } else if (arg1.isList() && arg1.argSize() > 0 && ((IAST) arg1).forAll(x -> x.isList2())) {
        paths = new IAST[] {((IAST) arg1).map(x -> x.first(), 1)};
      } else if (arg1.isList() && arg1.argSize() > 0
          && ((IAST) arg1).forAll(x -> x.head() == S.DateObject)) {
        // a vector of dates is a list of times
        paths = new IAST[] {(IAST) arg1};
      } else if (arg1.isList() && arg1.argSize() > 0
          && (((IAST) arg1).forAll(x -> !x.isList() && x.head() != S.DateObject
              && x.head() != S.TemporalData && x.head() != S.TimeSeries
              && x.head() != S.EventSeries)
          || ((IAST) arg1).forAll(x -> x.isList() && x.argSize() > 0
              && ((IAST) x).forAll(y -> y.isReal())))) {
        // the values of a vector, also symbolic ones, or of each row of a real matrix stand at the
        // times 0, 1, 2, ...
        return S.True;
      } else {
        // The input data `1` should be a vector or a matrix of real numbers or a valid
        // TemporalData object.
        Errors.printMessage(S.RegularlySampledQ, "invldd", F.list(arg1), engine);
        return S.False;
      }
      for (IAST times : paths) {
        if (!equallySpaced(times, engine)) {
          return S.False;
        }
      }
      return S.True;
    }

    private static boolean equallySpaced(IAST times, EvalEngine engine) {
      final int n = times.argSize();
      IExpr[] values = new IExpr[n];
      boolean exact = true;
      for (int i = 0; i < n; i++) {
        values[i] = TemporalData.timeValue(times.get(i + 1), engine);
        if (values[i].isNIL()) {
          return false;
        }
        exact &= values[i].isRational();
      }
      if (n < 3) {
        return true;
      }
      double[] keys = new double[n];
      for (int i = 0; i < n; i++) {
        keys[i] = values[i].evalf();
      }
      int[] order = TemporalData.order(keys);
      double step = keys[order[1]] - keys[order[0]];
      IExpr exactStep =
          exact ? engine.evaluate(F.Subtract(values[order[1]], values[order[0]])) : F.NIL;
      // the times of machine numbers are rounded at the size of the times themselves
      double scale = Math.max(Math.abs(keys[order[0]]), Math.abs(keys[order[n - 1]]));
      double tolerance = 1.0e-9 * Math.abs(step) + 8.0 * Math.ulp(scale);
      for (int i = 2; i < n; i++) {
        engine.checkTimeLimit();
        if (exact) {
          IExpr next = engine.evaluate(F.Subtract(values[order[i]], values[order[i - 1]]));
          if (!next.equals(exactStep)) {
            return false;
          }
        } else if (Math.abs(keys[order[i]] - keys[order[i - 1]] - step) > tolerance) {
          return false;
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>EventSeriesQ(expr)</code> - <code>True</code> for an event series. */
  static final class EventSeriesQ extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      return F.booleSymbol(data != null && data.isEventSeries());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>EventSeriesLookup(series, t)</code> - the list of the pairs <code>{ti, xi}</code> whose
   * times are nearest to <code>t</code>.
   */
  static final class EventSeriesLookup extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = onePath(ast.arg1(), engine);
      IExpr time = TemporalData.timeValue(ast.arg2(), engine);
      if (data == null || time.isNIL()) {
        return F.NIL;
      }
      double[] keys = TemporalData.timeKeys(data.times[0], engine);
      if (keys == null) {
        return F.NIL;
      }
      double target = time.evalf();
      double nearest = Double.POSITIVE_INFINITY;
      for (double key : keys) {
        nearest = Math.min(nearest, Math.abs(key - target));
      }
      IASTAppendable result = F.ListAlloc();
      for (int i = 0; i < keys.length; i++) {
        if (Math.abs(keys[i] - target) == nearest) {
          result.append(F.List(data.times[0].get(i + 1), data.paths[0].get(i + 1)));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>EventSeriesAccumulate(series)</code> - the time series of the number of events up to
   * each time.
   */
  static final class EventSeriesAccumulate extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      if (data == null) {
        return F.NIL;
      }
      IAST[] counts = new IAST[data.paths.length];
      for (int i = 0; i < counts.length; i++) {
        counts[i] = F.mapRange(1, data.paths[i].size(), k -> F.ZZ(k));
      }
      return TemporalData.Data.build(S.TimeSeries, counts, data.times);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>ExponentialMovingAverage(list, a)</code> - the averages <code>y1 = x1</code>,
   * <code>yk = (1-a)*y(k-1) + a*xk</code> of the elements of a list or of the values of a
   * temporal data object.
   */
  static final class ExponentialMovingAverage extends Operation {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
      if (data != null) {
        return eachPath(data,
            (times, values) -> new Path(times, average(values, ast.arg2(), engine)));
      }
      IExpr list = ast.arg1().normal(false);
      return list.isList() && list.argSize() > 0 ? average((IAST) list, ast.arg2(), engine)
          : F.NIL;
    }

    private static IAST average(IAST values, IExpr alpha, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(values.argSize());
      IExpr average = F.NIL;
      for (IExpr value : values) {
        engine.checkTimeLimit();
        average = average.isNIL() ? value
            : engine.evaluate(F.Plus(F.Times(F.Subtract(F.C1, alpha), average),
                F.Times(alpha, value)));
        result.append(average);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  public static void initialize() {
    S.TimeSeriesMap.setEvaluator(new TimeSeriesMap());
    S.TimeSeriesShift.setEvaluator(new TimeSeriesShift());
    S.TimeSeriesWindow.setEvaluator(new TimeSeriesWindow());
    S.TimeSeriesInsert.setEvaluator(new TimeSeriesInsert());
    S.TimeSeriesRescale.setEvaluator(new TimeSeriesRescale());
    S.TimeSeriesResample.setEvaluator(new TimeSeriesResample());
    S.TimeSeriesThread.setEvaluator(new TimeSeriesThread());
    S.RegularlySampledQ.setEvaluator(new RegularlySampledQ());
    S.EventSeriesQ.setEvaluator(new EventSeriesQ());
    S.EventSeriesLookup.setEvaluator(new EventSeriesLookup());
    S.EventSeriesAccumulate.setEvaluator(new EventSeriesAccumulate());
    S.ExponentialMovingAverage.setEvaluator(new ExponentialMovingAverage());
  }

  private TemporalOperations() {}
}
