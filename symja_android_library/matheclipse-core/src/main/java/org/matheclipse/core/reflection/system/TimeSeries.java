package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>TimeSeries({x1, x2, ...}, tspec)</code> - the time series of the values <code>xi</code>
 * at the times of <code>tspec</code>: <code>{tmin, tmax, dt}</code> for <code>tmin, tmin + dt,
 * ..., tmax</code>, <code>{tmin, tmax}</code> for equally spaced times from <code>tmin</code> to
 * <code>tmax</code>, <code>{tmin}</code> for the times <code>tmin, tmin + 1, ...</code> or
 * <code>{{t1, t2, ...}}</code> for the given times.
 *
 * <p>
 * <code>TimeSeries({{t1, x1}, {t2, x2}, ...})</code> - the time series of the values
 * <code>xi</code> at the times <code>ti</code>.
 *
 * <p>
 * <code>TimeSeries({x1, x2, ...})</code> - the time series of the values <code>xi</code> at the
 * times <code>0, 1, ...</code>, unless all values are pairs <code>{ti, xi}</code>.
 *
 * <p>
 * The values of a time series are ordered by their times, which are real numbers or dates. A time
 * series is a {@link TemporalData} object of one path, whose properties like <code>"Path"</code>,
 * <code>"Times"</code> and <code>"Values"</code> it answers; <code>Normal</code> gives its path.
 *
 * <p>
 * The option <code>ValueDimensions -> n</code> states that the values are vectors of length
 * <code>n</code>, or scalars for <code>n == 1</code>.
 */
public class TimeSeries extends AbstractFunctionOptionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, final IAST originalAST) {
    if (argSize < 1 || argSize > 2) {
      return F.NIL;
    }
    TemporalData.Data data = TemporalData.Data.of(ast.arg1(), engine);
    if (data != null) {
      // the path of another series of one path
      return argSize == 1 && data.paths.length == 1
          ? explicitTimes(data.times[0], data.paths[0], options[0], engine)
          : F.NIL;
    }
    IExpr arg1 = ast.arg1().normal(false);
    if (!arg1.isList()) {
      return F.NIL;
    }
    IAST values = (IAST) arg1;
    final int n = values.argSize();
    if (argSize == 1) {
      if (values.isEmpty()) {
        return F.NIL;
      }
      if (values.forAll(x -> x.isList2())) {
        // {{t1, x1}, {t2, x2}, ...}
        IAST times = values.map(x -> x.first(), 1);
        return explicitTimes(times, values.map(x -> x.second(), 1), options[0], engine);
      }
      // {x1, x2, ...} at the times 0, 1, ...
      IAST regular = regularTimes(F.List(F.C0), n, engine);
      return regular.isPresent() ? temporalData(values, regular, options[0]) : F.NIL;
    }
    IExpr timeSpec = ast.arg2();
    if (timeSpec.isList1() && timeSpec.first().isList()) {
      IAST times = (IAST) timeSpec.first();
      return times.argSize() == n ? explicitTimes(times, values, options[0], engine) : F.NIL;
    }
    IAST regular = regularTimes(timeSpec, n, engine);
    return regular.isPresent() ? temporalData(values, regular, options[0]) : F.NIL;
  }

  /** <code>TimeSeries</code> or <code>EventSeries</code>, the type of the object. */
  protected IBuiltInSymbol type() {
    return S.TimeSeries;
  }

  /**
   * The equally spaced times <code>{tmin, tmax, dt}</code> of <code>n</code> values given by
   * <code>{tmin}</code>, <code>{tmin, tmax}</code> or <code>{tmin, tmax, dt}</code>.
   *
   * @return {@link F#NIL} if <code>timeSpec</code> has none of these forms or doesn't give
   *         <code>n</code> times
   */
  static IAST regularTimes(IExpr timeSpec, int n, EvalEngine engine) {
    if (n == 0 || !timeSpec.isList() || timeSpec.argSize() < 1 || timeSpec.argSize() > 3) {
      return F.NIL;
    }
    IExpr tmin = timeSpec.first();
    IExpr tmax;
    IExpr dt;
    if (timeSpec.argSize() == 1) {
      dt = F.C1;
      tmax = engine.evaluate(F.Plus(tmin, F.ZZ(n - 1)));
    } else {
      tmax = timeSpec.second();
      if (timeSpec.argSize() == 3) {
        dt = timeSpec.getAt(3);
      } else if (n > 1) {
        dt = engine.evaluate(F.Divide(F.Subtract(tmax, tmin), F.ZZ(n - 1)));
      } else {
        dt = F.C1;
      }
    }
    IAST regular = F.List(tmin, tmax, dt);
    IAST times = TemporalData.times(regular, engine);
    return times.isPresent() && times.argSize() == n ? regular : F.NIL;
  }

  /**
   * The series of the values at the given times, ordered by the times if they are real numbers or
   * dates.
   */
  private @AllowNIL IExpr explicitTimes(IAST times, IAST values, IExpr dimensions,
      EvalEngine engine) {
    final int n = times.argSize();
    double[] keys = TemporalData.timeKeys(times, engine);
    if (keys == null) {
      // other times keep their order
      return temporalData(values, F.List(times), dimensions);
    }
    int[] order = TemporalData.order(keys);
    IASTAppendable sortedTimes = F.ListAlloc(n);
    IASTAppendable sortedValues = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      sortedTimes.append(times.get(order[i] + 1));
      sortedValues.append(values.get(order[i] + 1));
    }
    return temporalData(sortedValues, F.List(sortedTimes), dimensions);
  }

  /**
   * The <code>TemporalData</code> object of a series of one path.
   *
   * @param dimensions the value of the option <code>ValueDimensions</code>
   * @return {@link F#NIL} if the values don't have these dimensions
   */
  private @AllowNIL IExpr temporalData(IAST values, IAST timeSpec, IExpr dimensions) {
    int size = TemporalData.valueDimensions(F.List(values));
    if (dimensions != S.Automatic) {
      final int n = dimensions.toIntDefault();
      if (n < 1 || !values.forAll(x -> n == 1 ? !x.isList() : x.isList() && x.argSize() == n)) {
        return F.NIL;
      }
      size = n;
    }
    return TemporalData.series(type(), F.List(values), F.List(timeSpec), size);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, S.ValueDimensions, S.Automatic);
  }
}
