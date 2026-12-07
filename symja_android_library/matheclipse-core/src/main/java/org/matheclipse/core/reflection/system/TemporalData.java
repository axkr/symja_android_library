package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.function.IntFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>TemporalData(...)["property"]</code> - a property of the paths {@link RandomFunction}
 * simulated, of a {@link TimeSeries} or of an {@link EventSeries}: <code>"PathCount"</code>,
 * <code>"PathLength"</code>, <code>"Paths"</code>, <code>"ValueList"</code> (or
 * <code>"States"</code>), <code>"TimeList"</code>, <code>"FirstTime"</code>,
 * <code>"LastTime"</code>, <code>"FirstValue"</code>, <code>"LastValue"</code> and
 * <code>"ValueDimensions"</code>. <code>"Path"</code>, <code>"Times"</code> and
 * <code>"Values"</code> belong to the first path.
 *
 * <p>
 * <code>TemporalData(...)[t]</code> - the value of a path at the time <code>t</code>, between two
 * times by linear interpolation; for several paths the empirical distribution of their values. An
 * event series has values at its own times only.
 *
 * <p>
 * <code>TemporalData({path1, path2, ...}, tspec)</code> - the object of the paths at the times of
 * <code>tspec</code>, which has the forms of {@link TimeSeries}.
 *
 * <p>
 * The object's layout, <code>TemporalData(type, {{path1, ...}, {tspec1, ...}, pathCount,
 * {"Continuous", 1}, {"Continuous", 1}, 1, {options}}, False, version)</code>, with a path
 * <code>{x1, x2, ...}</code> and the times <code>tspec</code> of the paths, the equally spaced
 * times <code>{tmin, tmax, dt}</code> or the list of times <code>{{t1, t2, ...}}</code>. A single
 * time specification holds for all paths.
 */
public class TemporalData extends AbstractEvaluator {

  private static final String[] PROPERTIES = {"FirstTime", "FirstValue", "LastTime", "LastValue",
      "Path", "PathCount", "PathLength", "Paths", "States", "TimeList", "Times",
      "ValueDimensions", "ValueList", "Values"};

  /** The <code>TemporalData</code> object of equally spaced paths. */
  static IAST of(IAST paths, IAST timeSpec, boolean discrete) {
    return ofTimeSpecs(paths, F.List(timeSpec), discrete);
  }

  /**
   * The object of <code>TemporalData(paths, tspec)</code>: <code>paths</code> is one path or a
   * list of paths.
   *
   * @return {@link F#NIL} if the arguments don't have this form
   */
  private static IExpr construct(IAST paths, IExpr timeSpec, EvalEngine engine) {
    if (paths.isEmpty()) {
      return F.NIL;
    }
    IAST all = paths.forAll(x -> x.isList()) ? paths : F.List(paths);
    IASTAppendable timeSpecs = F.ListAlloc(all.argSize());
    boolean equal = true;
    for (IExpr path : all) {
      IExpr spec = F.NIL;
      if (timeSpec.isList1() && timeSpec.first().isList()) {
        if (timeSpec.first().argSize() == path.argSize()) {
          spec = timeSpec;
        }
      } else {
        spec = TimeSeries.regularTimes(timeSpec, path.argSize(), engine);
      }
      if (spec.isNIL()) {
        return F.NIL;
      }
      equal &= spec.equals(timeSpecs.isEmpty() ? spec : timeSpecs.arg1());
      timeSpecs.append(spec);
    }
    return ofTimeSpecs(all, equal ? F.List(timeSpecs.arg1()) : timeSpecs, false);
  }

  /** The <code>TemporalData</code> object of paths with their list of time specifications. */
  private static IAST ofTimeSpecs(IAST paths, IAST timeSpecs, boolean discrete) {
    IAST kind = F.List(F.stringx(discrete ? "Discrete" : "Continuous"), F.C1);
    return create(S.Automatic, paths, timeSpecs, kind, kind, valueDimensions(paths));
  }

  /**
   * The object of the paths of a time series or of an event series, which has no values between
   * its times.
   */
  static IAST series(IExpr type, IAST paths, IAST timeSpecs, int valueDimensions) {
    return create(type, paths, timeSpecs, F.List(F.stringx("Continuous"), F.C1),
        F.List(F.stringx("Discrete"), F.C1), valueDimensions);
  }

  private static IAST create(IExpr type, IAST paths, IAST timeSpecs, IAST kind1, IAST kind2,
      int valueDimensions) {
    IExpr resampling = type == S.EventSeries ? S.None
        : F.List(F.stringx("Interpolation"), F.Rule(S.InterpolationOrder, F.C1));
    IAST options = F.List(F.Rule(S.ValueDimensions, F.ZZ(valueDimensions)),
        F.Rule(S.ResamplingMethod, resampling));
    IAST data = F.List(paths, timeSpecs, F.ZZ(paths.argSize()), kind1, kind2, F.C1, options);
    return F.function(S.TemporalData, type, data, S.False, F.num(15.0));
  }

  /** The length of the vector values of the paths, <code>1</code> for other values. */
  static int valueDimensions(IAST paths) {
    for (IExpr path : paths) {
      if (path.isList() && path.argSize() > 0) {
        IExpr value = ((IAST) path).arg1();
        return value.isList() ? Math.max(value.argSize(), 1) : 1;
      }
    }
    return 1;
  }

  /**
   * The number which a time stamp stands for: the time itself if it is a real number, the seconds
   * of a date.
   *
   * @return {@link F#NIL} if <code>time</code> is neither
   */
  static @AllowNIL IExpr timeValue(IExpr time, EvalEngine engine) {
    if (time.isReal()) {
      return time;
    }
    if (time instanceof DateObjectExpr || (time.isList() && time.argSize() >= 3
        && time.argSize() <= 6 && ((IAST) time).forAll(x -> x.isReal()))) {
      IExpr seconds = engine.evaluate(F.unaryAST1(S.AbsoluteTime, time));
      return seconds.isReal() ? seconds : F.NIL;
    }
    return F.NIL;
  }

  /**
   * The machine numbers of the time stamps, or <code>null</code> if one of them is neither a real
   * number nor a date.
   */
  static double[] timeKeys(IAST times, EvalEngine engine) {
    double[] keys = new double[times.argSize()];
    for (int i = 0; i < keys.length; i++) {
      engine.checkTimeLimit();
      IExpr value = timeValue(times.get(i + 1), engine);
      if (value.isNIL()) {
        return null;
      }
      keys[i] = value.evalf();
      if (Double.isNaN(keys[i])) {
        return null;
      }
    }
    return keys;
  }

  /** The indices of the keys in increasing order; equal keys keep their order. */
  static int[] order(double[] keys) {
    Integer[] boxed = new Integer[keys.length];
    for (int i = 0; i < keys.length; i++) {
      boxed[i] = i;
    }
    Arrays.sort(boxed, (a, b) -> Double.compare(keys[a], keys[b]));
    int[] order = new int[keys.length];
    for (int i = 0; i < keys.length; i++) {
      order[i] = boxed[i];
    }
    return order;
  }

  /** One path, prepared for the lookup of its values at arbitrary times. */
  static final class SampledPath {
    private final IAST times;
    private final IAST values;
    private final double[] sortedKeys;
    private final int[] order;

    private SampledPath(IAST times, IAST values, double[] keys) {
      this.times = times;
      this.values = values;
      this.order = order(keys);
      this.sortedKeys = new double[keys.length];
      for (int i = 0; i < keys.length; i++) {
        sortedKeys[i] = keys[order[i]];
      }
    }

    /** @return <code>null</code> if a time of the path is neither a real number nor a date */
    static SampledPath of(IAST times, IAST values, EvalEngine engine) {
      double[] keys = timeKeys(times, engine);
      return keys == null ? null : new SampledPath(times, values, keys);
    }

    int size() {
      return sortedKeys.length;
    }

    /** The machine number of the time stamp at the position <code>rank</code> in time order. */
    double key(int rank) {
      return sortedKeys[rank];
    }

    IExpr time(int rank) {
      return times.get(order[rank] + 1);
    }

    IExpr value(int rank) {
      return values.get(order[rank] + 1);
    }

    /**
     * The value at the time <code>t</code>: the value of a time stamp, or, if
     * <code>interpolate</code>, the linear interpolation of the neighbours of <code>t</code>. If
     * <code>hold</code>, a time before the first or after the last stamp has the first or the last
     * value.
     *
     * @return {@link F#NIL} if the path has no value there
     */
    @AllowNIL
    IExpr valueAt(IExpr t, boolean interpolate, boolean hold, EvalEngine engine) {
      IExpr time = timeValue(t, engine);
      if (time.isNIL()) {
        return F.NIL;
      }
      double key = time.evalf();
      int low = 0;
      int high = sortedKeys.length;
      while (low < high) {
        // the first time stamp which isn't before t
        int middle = (low + high) >>> 1;
        if (sortedKeys[middle] < key) {
          low = middle + 1;
        } else {
          high = middle;
        }
      }
      if (low == sortedKeys.length) {
        return hold && low > 0 ? value(low - 1) : F.NIL;
      }
      if (sortedKeys[low] == key) {
        return value(low);
      }
      if (low == 0) {
        return hold ? value(0) : F.NIL;
      }
      if (!interpolate) {
        return F.NIL;
      }
      IExpr left = timeValue(time(low - 1), engine);
      IExpr right = timeValue(time(low), engine);
      IExpr fraction = engine.evaluate(F.Divide(F.Subtract(time, left), F.Subtract(right, left)));
      IExpr value = value(low - 1);
      return engine.evaluate(F.Plus(value, F.Times(fraction, F.Subtract(value(low), value))));
    }
  }

  /** A temporal data object taken apart into its type, its paths and their times. */
  static final class Data {
    final IExpr type;
    final IAST[] paths;
    final IAST[] times;

    private Data(IExpr type, IAST[] paths, IAST[] times) {
      this.type = type;
      this.paths = paths;
      this.times = times;
    }

    /** @return <code>null</code> if <code>expr</code> is no temporal data object */
    static Data of(IExpr expr, EvalEngine engine) {
      IAST[][] pathsAndTimes = pathsAndTimes(expr, engine);
      return pathsAndTimes == null ? null
          : new Data(expr.first(), pathsAndTimes[0], pathsAndTimes[1]);
    }

    boolean isEventSeries() {
      return type == S.EventSeries;
    }

    /** The temporal data object of the type <code>type</code> with these paths. */
    static IAST build(IExpr type, IAST[] paths, IAST[] times) {
      IASTAppendable allPaths = F.ListAlloc(paths.length);
      IASTAppendable timeSpecs = F.ListAlloc(paths.length);
      boolean equal = true;
      for (int i = 0; i < paths.length; i++) {
        allPaths.append(paths[i]);
        IAST timeSpec = F.List(times[i]);
        equal &= i == 0 || timeSpec.equals(timeSpecs.arg1());
        timeSpecs.append(timeSpec);
      }
      IAST specs = equal && paths.length > 0 ? F.List(timeSpecs.arg1()) : timeSpecs;
      int dimensions = valueDimensions(allPaths);
      if (type == S.TimeSeries || type == S.EventSeries) {
        return series(type, allPaths, specs, dimensions);
      }
      IAST kind = F.List(F.stringx("Continuous"), F.C1);
      return create(type, allPaths, specs, kind, kind, dimensions);
    }
  }

  /**
   * The paths of a <code>TemporalData</code> object at index 0 and their times at index 1, or
   * <code>null</code> if <code>temporalData</code> doesn't have the layout of one.
   */
  private static IAST[][] pathsAndTimes(IExpr temporalData, EvalEngine engine) {
    if (!temporalData.isAST(S.TemporalData, 5)) {
      return null;
    }
    IExpr data = temporalData.second();
    if (!data.isList() || data.argSize() < 3 || !data.first().isList() || !data.second().isList()
        || data.second().argSize() == 0) {
      return null;
    }
    IAST paths = (IAST) data.first();
    IAST timeSpecs = (IAST) data.second();
    final int pathCount = paths.argSize();
    if (timeSpecs.argSize() != 1 && timeSpecs.argSize() != pathCount) {
      return null;
    }
    IAST[][] result = new IAST[2][pathCount];
    IAST shared = timeSpecs.argSize() == 1 ? times(timeSpecs.arg1(), engine) : F.NIL;
    for (int i = 0; i < pathCount; i++) {
      if (!paths.get(i + 1).isList()) {
        return null;
      }
      result[0][i] = (IAST) paths.get(i + 1);
      result[1][i] = timeSpecs.argSize() == 1 ? shared : times(timeSpecs.get(i + 1), engine);
      if (result[1][i].isNIL() || result[1][i].argSize() != result[0][i].argSize()) {
        // a path needs one time for each of its values
        return null;
      }
    }
    return result;
  }

  /**
   * <code>Normal(td)</code>: the path <code>{{t1, x1}, {t2, x2}, ...}</code> of a time series or
   * of an event series, the list of the paths of another <code>TemporalData</code> object, also of one with a single
   * path.
   *
   * @return {@link F#NIL} if <code>temporalData</code> doesn't have the layout of one
   */
  public static IExpr normal(IExpr temporalData, EvalEngine engine) {
    IAST[][] pathsAndTimes = pathsAndTimes(temporalData, engine);
    if (pathsAndTimes == null) {
      return F.NIL;
    }
    IntFunction<IExpr> path = i -> path(pathsAndTimes[1][i - 1], pathsAndTimes[0][i - 1]);
    int pathCount = pathsAndTimes[0].length;
    return temporalData.first() == S.TimeSeries || temporalData.first() == S.EventSeries
        ? perPath(pathCount, path)
        : F.mapRange(1, pathCount + 1, path);
  }

  /**
   * The values of all paths of a <code>TemporalData</code> object, path after path, each path
   * ordered by its times.
   *
   * @return {@link F#NIL} if <code>expr</code> is no temporal data object
   */
  public static @AllowNIL IAST allValues(IExpr expr, EvalEngine engine) {
    IAST[][] pathsAndTimes = pathsAndTimes(expr, engine);
    if (pathsAndTimes == null) {
      return F.NIL;
    }
    IAST[] paths = pathsAndTimes[0];
    if (paths.length == 1) {
      return paths[0];
    }
    IASTAppendable values = F.ListAlloc();
    for (IAST path : paths) {
      values.appendArgs(path);
    }
    return values;
  }

  /**
   * The number of time stamps of a <code>TemporalData</code> object of one path, as
   * <code>Length</code> counts it.
   *
   * @return <code>-1</code> if <code>temporalData</code> isn't one of a single path
   */
  public static int pathLength(IExpr temporalData, EvalEngine engine) {
    IAST[][] pathsAndTimes = pathsAndTimes(temporalData, engine);
    if (pathsAndTimes == null || pathsAndTimes[0].length != 1) {
      return -1;
    }
    return pathsAndTimes[1][0].argSize();
  }

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.head() == S.TemporalData) {
      return ast.isAST2() && ast.arg1().isList() && ast.arg2().isList()
          ? construct((IAST) ast.arg1(), ast.arg2(), engine)
          : F.NIL;
    }
    // td(property), where td = TemporalData(type, {...}, False, version)
    if (!ast.isAST1()) {
      return F.NIL;
    }
    IAST[][] pathsAndTimes = pathsAndTimes(ast.head(), engine);
    if (pathsAndTimes == null) {
      return F.NIL;
    }
    if (!ast.arg1().isString()) {
      IExpr type = ((IAST) ast.head()).arg1();
      IExpr t = ast.arg1();
      if (!t.isList() && timeValue(t, engine).isNIL()) {
        return F.NIL;
      }
      SampledPath[] sampled = sampledPaths(pathsAndTimes, engine);
      if (sampled == null) {
        return F.NIL;
      }
      if (t.isList()) {
        // a list of times, also a list of 3 to 6 numbers
        IASTAppendable result = F.ListAlloc(t.argSize());
        for (IExpr time : (IAST) t) {
          engine.checkTimeLimit();
          IExpr value = !time.isList() && timeValue(time, engine).isPresent()
              ? slice(type, sampled, time, engine)
              : F.NIL;
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      return slice(type, sampled, t, engine);
    }
    final IAST[] paths = pathsAndTimes[0];
    final IAST[] times = pathsAndTimes[1];
    final int pathCount = paths.length;
    String property = ast.arg1().toString();
    switch (property) {
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      case "PathCount":
        return F.ZZ(pathCount);
      case "PathLength": {
        // the length of all paths, or the list of the lengths of paths of different lengths
        IAST lengths = F.mapRange(1, pathCount + 1, i -> F.ZZ(times[i - 1].argSize()));
        return pathCount > 0 && lengths.forAll(x -> x.equals(lengths.arg1())) ? lengths.arg1()
            : lengths;
      }
      case "Times":
        return pathCount > 0 ? numericTimes(times[0], engine) : F.Missing(S.NotAvailable);
      case "ValueDimensions":
        return F.ZZ(valueDimensions(F.mapRange(1, pathCount + 1, i -> paths[i - 1])));
      case "TimeList":
        return F.mapRange(1, pathCount + 1, i -> times[i - 1]);
      case "Values":
        return pathCount > 0 ? paths[0] : F.Missing(S.NotAvailable);
      case "ValueList":
        return F.mapRange(1, pathCount + 1, i -> paths[i - 1]);
      case "States":
        return perPath(pathCount, i -> paths[i - 1]);
      case "Paths":
        return F.mapRange(1, pathCount + 1, i -> path(times[i - 1], paths[i - 1]));
      case "Path":
        return pathCount > 0 ? path(times[0], paths[0]) : F.Missing(S.NotAvailable);
      case "FirstTime":
        return extremeTime(times, true, engine);
      case "LastTime":
        return extremeTime(times, false, engine);
      case "FirstValue":
        return perPath(pathCount,
            i -> paths[i - 1].isEmpty() ? F.Missing(S.NotAvailable) : paths[i - 1].arg1());
      case "LastValue":
        return perPath(pathCount,
            i -> paths[i - 1].isEmpty() ? F.Missing(S.NotAvailable) : paths[i - 1].last());
      default:
        return F.Missing(S.NotAvailable, ast.arg1());
    }
  }

  /**
   * The paths prepared for the lookup of their values.
   *
   * @return <code>null</code> if a time of a path is neither a real number nor a date
   */
  private static SampledPath[] sampledPaths(IAST[][] pathsAndTimes, EvalEngine engine) {
    SampledPath[] result = new SampledPath[pathsAndTimes[0].length];
    for (int i = 0; i < result.length; i++) {
      result[i] = SampledPath.of(pathsAndTimes[1][i], pathsAndTimes[0][i], engine);
      if (result[i] == null) {
        return null;
      }
    }
    return result;
  }

  /**
   * The value of one path at the time <code>t</code>, the empirical distribution of the values of
   * several paths. An event series without an event at <code>t</code> has the value
   * <code>Missing("NotAvailable")</code> there.
   */
  private static @AllowNIL IExpr slice(IExpr type, SampledPath[] paths, IExpr t,
      EvalEngine engine) {
    final int pathCount = paths.length;
    IASTAppendable values = F.ListAlloc(pathCount);
    for (SampledPath path : paths) {
      IExpr value = path.valueAt(t, type != S.EventSeries, type == S.TimeSeries, engine);
      if (value.isNIL()) {
        if (type != S.EventSeries) {
          return F.NIL;
        }
        value = F.Missing(S.NotAvailable);
      }
      values.append(value);
    }
    return pathCount == 1 ? values.arg1() : F.unaryAST1(S.EmpiricalDistribution, values);
  }

  /** The first time of all paths if <code>first</code>, else the last time of all paths. */
  private static IExpr extremeTime(IAST[] times, boolean first, EvalEngine engine) {
    IExpr result = F.NIL;
    for (IAST t : times) {
      if (t.isEmpty()) {
        continue;
      }
      IExpr candidate = first ? t.arg1() : t.last();
      if (result.isNIL() || (!result.equals(candidate)
          && engine.evalTrue(first ? F.Less(candidate, result) : F.Greater(candidate, result)))) {
        result = candidate;
      }
    }
    return result.isPresent() ? result : F.Missing(S.NotAvailable);
  }

  /** Dates as absolute times; other time stamps as they are. */
  private static IAST numericTimes(IAST times, EvalEngine engine) {
    if (times.isEmpty() || !(times.arg1() instanceof DateObjectExpr)) {
      return times;
    }
    return F.mapRange(1, times.size(), i -> {
      IExpr value = timeValue(times.get(i), engine);
      return value.isPresent() ? F.num(value.evalf()) : times.get(i);
    });
  }

  /** The property of the one path, or the list of the property of every path. */
  private static IExpr perPath(int pathCount, IntFunction<IExpr> property) {
    if (pathCount == 1) {
      return property.apply(1);
    }
    return F.mapRange(1, pathCount + 1, property);
  }

  private static IAST path(IAST times, IAST values) {
    return F.mapRange(1, Math.min(times.size(), values.size()),
        i -> F.List(times.get(i), values.get(i)));
  }

  /**
   * The times of a time specification: <code>tmin, tmin + dt, ..., tmax</code> of
   * <code>{tmin, tmax, dt}</code>, or the list of <code>{{t1, t2, ...}}</code>.
   *
   * @return {@link F#NIL} if <code>timeSpec</code> has neither form
   */
  static IAST times(IExpr timeSpec, EvalEngine engine) {
    if (timeSpec.isList1() && timeSpec.first().isList()) {
      return (IAST) timeSpec.first();
    }
    if (!timeSpec.isList3()) {
      return F.NIL;
    }
    IExpr steps = engine.evaluate(
        F.Round(F.Divide(F.Subtract(timeSpec.second(), timeSpec.first()), timeSpec.getAt(3))));
    int n = steps.toIntDefault();
    if (n < 0) {
      return F.NIL;
    }
    return F.mapRange(0, n + 1,
        i -> engine.evaluate(F.Plus(timeSpec.first(), F.Times(F.ZZ(i), timeSpec.getAt(3)))));
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {}
}
