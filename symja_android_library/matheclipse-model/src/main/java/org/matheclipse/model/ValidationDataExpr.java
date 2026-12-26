package org.matheclipse.model;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.data.ASTFunctionDataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The result <code>SystemModelValidationData(...)</code> of a validation, with the properties
 * <code>data("property")</code>.
 */
public final class ValidationDataExpr extends ASTFunctionDataExpr {

  private static final long serialVersionUID = 1L;

  /** The positions of the parts. */
  private static final int IS_ALWAYS = 1, PROBABILITY = 2, COUNT = 3, INTERVAL = 4,
      CONFIGURATIONS = 5, FAILURES = 6;

  private static final String[] PROPERTIES = {"Configuration", "FailureIntervals",
      "FailureIntervalsPlot", "FailurePlot", "FirstFailureTime", "Properties",
      "SimulationCount", "SimulationInterval", "SuccessProbability", "Summary"};

  /** For the deserialization. */
  public ValidationDataExpr() {
    super(S.SystemModelValidationData, F.CEmptyList);
  }

  /**
   * @param isAlways whether the statement has to be true all the time, or once
   * @param probability the part of the simulations in which the requirement holds
   * @param count the number of simulations
   * @param configurations the uncertain values of the reported simulations in which it fails
   * @param failures for each of them the intervals in which the statement is false
   */
  ValidationDataExpr(IExpr isAlways, IExpr probability, IExpr count, IAST interval,
      IAST configurations, IAST failures) {
    super(S.SystemModelValidationData,
        F.List(isAlways, probability, count, interval, configurations, failures));
  }

  private ValidationDataExpr(IAST data) {
    super(S.SystemModelValidationData, data);
  }

  private IExpr part(int position) {
    return toData().get(position);
  }

  /**
   * <code>data("property")</code>, <code>data({"property", ...})</code>, or
   * <code>data("property", i)</code> for the simulation number <code>i</code> of the reported ones.
   *
   * @return {@link F#NIL} if there is no such property
   */
  @AllowNIL
  IExpr apply(IAST ast, EvalEngine engine) {
    IExpr key = ast.arg1();
    IExpr number = ast.argSize() == 2 ? ast.arg2() : F.NIL;
    if (key.isList()) {
      IASTAppendable result = F.ListAlloc();
      for (IExpr name : (IAST) key) {
        IExpr value = property(name.toString(), number, engine);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }
    return key.isString() ? property(key.toString(), number, engine) : F.NIL;
  }

  @AllowNIL
  private IExpr property(String name, IExpr number, EvalEngine engine) {
    IAST configurations = (IAST) part(CONFIGURATIONS);
    IAST failures = (IAST) part(FAILURES);
    if (number.isPresent()) {
      int i = number.toIntDefault();
      if (i < 1 || i > failures.argSize() || !name.startsWith("F") && !name.equals("Configuration")) {
        return F.NIL;
      }
      if (name.equals("Configuration")) {
        return configurations.get(i);
      }
      if (name.equals("FailureIntervals")) {
        return failures.get(i);
      }
      failures = F.List(failures.get(i));
    }
    IAST failed = failures;
    return switch (name) {
      case "Configuration" -> configurations;
      case "FailureIntervals" -> failed;
      case "FailureIntervalsPlot" -> intervalsPlot(failed, engine);
      case "FailurePlot" -> failurePlot(failed, engine);
      case "FirstFailureTime" -> firstFailure(failed);
      case "Properties" -> F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      case "SimulationCount" -> part(COUNT);
      case "SimulationInterval" -> part(INTERVAL);
      case "SuccessProbability" -> part(PROBABILITY);
      case "Summary" -> summary(failed);
      default -> F.NIL;
    };
  }

  private static IExpr firstFailure(IAST failures) {
    IExpr first = F.NIL;
    for (IExpr intervals : failures) {
      if (intervals.argSize() > 0) {
        IExpr time = intervals.first().first();
        if (first.isNIL() || time.evalf() < first.evalf()) {
          first = time;
        }
      }
    }
    return first.isPresent() ? first : F.Missing("NotAvailable");
  }

  private IExpr summary(IAST failures) {
    IASTAppendable rules = F.ListAlloc();
    rules.append(F.Rule(F.stringx("Requirement"),
        part(IS_ALWAYS).isTrue() ? S.SystemModelAlways : S.SystemModelEventually));
    for (String name : new String[] {"SuccessProbability", "SimulationCount",
        "SimulationInterval", "FirstFailureTime"}) {
      rules.append(F.Rule(F.stringx(name), property(name, F.NIL, EvalEngine.get())));
    }
    return F.assoc(rules);
  }

  /** A line for each interval, one above the other for each simulation. */
  private IExpr intervalsPlot(IAST failures, EvalEngine engine) {
    IASTAppendable lines = F.ListAlloc();
    lines.append(F.unaryAST1(S.AbsoluteThickness, F.C4));
    lines.append(S.Red);
    for (int i = 1; i < failures.size(); i++) {
      for (IExpr interval : (IAST) failures.get(i)) {
        lines.append(F.Line(
            F.List(F.List(interval.first(), F.ZZ(i)), F.List(interval.second(), F.ZZ(i)))));
      }
    }
    IASTAppendable graphics = F.ast(S.Graphics);
    graphics.append(lines);
    graphics.append(F.Rule(S.Axes, F.List(S.True, S.False)));
    graphics.append(F.Rule(S.AspectRatio, F.QQ(1, 5)));
    graphics.append(F.Rule(S.PlotRange,
        F.List(part(INTERVAL), F.List(F.C0, F.ZZ(failures.argSize() + 1)))));
    return engine.evaluate(graphics);
  }

  /** The truth of the statement as a function with the values 0 and 1. */
  private IExpr failurePlot(IAST failures, EvalEngine engine) {
    IAST range = (IAST) part(INTERVAL);
    IASTAppendable curves = F.ListAlloc();
    IAST all = failures.isEmpty() ? F.List(F.CEmptyList) : failures;
    for (IExpr intervals : all) {
      IASTAppendable points = F.ListAlloc();
      points.append(F.List(range.arg1(), F.C1));
      for (IExpr interval : (IAST) intervals) {
        points.append(F.List(interval.first(), F.C1));
        points.append(F.List(interval.first(), F.C0));
        points.append(F.List(interval.second(), F.C0));
        points.append(F.List(interval.second(), F.C1));
      }
      points.append(F.List(range.arg2(), F.C1));
      curves.append(points);
    }
    IASTAppendable plot = F.ast(S.ListLinePlot);
    plot.append(curves);
    plot.append(F.Rule(S.PlotRange, F.List(range, F.List(F.num(-0.1), F.num(1.1)))));
    return engine.evaluate(plot);
  }

  @Override
  public IExpr copy() {
    return new ValidationDataExpr(toData());
  }

  @Override
  public String toString() {
    boolean isRelaxed = EvalEngine.get().isRelaxedSyntax();
    return "SystemModelValidationData" + (isRelaxed ? "(" : "[") + part(PROBABILITY) + ",<>"
        + (isRelaxed ? ")" : "]");
  }
}
