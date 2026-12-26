package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hipparchus.distribution.continuous.NormalDistribution;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Shows how uncertain values spread the outputs of a system: at each time a function such as the
 * quantiles is applied to the values in all simulations.
 */
final class UncertaintyPlot {

  /** The number of intervals between the times which are looked at. */
  private static final int STEPS = 200;

  /** The curves at one time, from the values in the simulations in increasing order. */
  private interface Slice {
    double[] apply(double[] sorted);
  }

  private final EvalEngine engine;
  private final Sampling sampling;
  private IExpr outputs = F.NIL;
  private Slice slice;
  private List<String> labels;
  /** The pairs of curves with a filling between them. */
  private List<int[]> filled;

  UncertaintyPlot(IExpr specification, Sampling sampling, EvalEngine engine) {
    this.engine = engine;
    this.sampling = sampling;
    slice(F.stringx("Quantiles"));
    SystemModelBuilder.forEachRule(specification, (key, value) -> {
      switch (key.toString()) {
        case "Outputs" -> outputs = value.makeList();
        case "SliceFunction" -> slice(value);
        default -> sampling.specify(key, value);
      }
    });
  }

  // ------------------------------------------------------------------------ slice functions

  private void slice(IExpr function) {
    String name = function.isList2() && function.first().isString() ? function.first().toString()
        : function.isString() ? function.toString() : "";
    boolean hasLevels = function.isList();
    switch (name) {
      case "MinMax" -> {
        if (hasLevels) {
          throw new ArgumentTypeException("not a slice function: " + function);
        }
        slice = v -> new double[] {v[0], v[v.length - 1]};
        labels = List.of("min", "max");
        filled = List.of(new int[] {1, 2});
      }
      case "Quantiles" -> {
        double[] levels = hasLevels ? levels(function.second(), 0.0, 1.0)
            : new double[] {0, 0.25, 0.5, 0.75, 1};
        slice = v -> Arrays.stream(levels).map(q -> quantile(v, q)).toArray();
        labels = Arrays.stream(levels).mapToObj(UncertaintyPlot::percent).toList();
        filled = neighbours(levels.length);
      }
      case "Confidence" -> {
        double[] levels =
            hasLevels ? levels(function.second(), 0.0, Math.nextDown(1.0)) : new double[] {0.95};
        double[] factors = Arrays.stream(levels)
            .map(p -> new NormalDistribution().inverseCumulativeProbability((1 + p) / 2))
            .toArray();
        slice = v -> confidence(v, factors);
        labels = new ArrayList<>(List.of("mean"));
        filled = new ArrayList<>();
        for (int i = 0; i < levels.length; i++) {
          labels.add(percent(levels[i]) + " -");
          labels.add(percent(levels[i]) + " +");
          filled.add(new int[] {2 * i + 2, 2 * i + 3});
        }
      }
      default -> {
        IAST functions = function.makeList();
        if (functions.isEmpty() || functions.exists(f -> f.isString() || f.isNumber())) {
          throw new ArgumentTypeException("not a slice function: " + function);
        }
        slice = v -> custom(functions, v);
        labels = new ArrayList<>();
        functions.forEach(f -> labels.add(f.toString()));
        filled = List.of();
      }
    }
  }

  private static double[] levels(IExpr list, double min, double max) {
    IAST values = list.makeList();
    double[] levels = new double[values.argSize()];
    for (int i = 0; i < levels.length; i++) {
      IExpr value = values.get(i + 1);
      levels[i] = value.isRealResult() ? value.evalf() : Double.NaN;
      if (!(levels[i] >= min && levels[i] <= max)) {
        throw new ArgumentTypeException("not a level: " + value);
      }
    }
    if (levels.length == 0) {
      throw new ArgumentTypeException("no levels of the slice function");
    }
    return levels;
  }

  private static String percent(double level) {
    double value = Math.rint(level * 1.0e6) / 1.0e4;
    return (value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value))
        + "%";
  }

  private static List<int[]> neighbours(int count) {
    List<int[]> pairs = new ArrayList<>();
    for (int i = 1; i < count; i++) {
      pairs.add(new int[] {i, i + 1});
    }
    return pairs;
  }

  /** The smallest value which at least the part <code>q</code> of the values doesn't exceed. */
  static double quantile(double[] sorted, double q) {
    int i = (int) Math.ceil(q * sorted.length - 1.0e-9) - 1;
    return sorted[Math.max(0, Math.min(sorted.length - 1, i))];
  }

  /** The mean, and the range in which a part of normally distributed values with it would lie. */
  private static double[] confidence(double[] values, double[] factors) {
    double mean = Arrays.stream(values).average().orElse(Double.NaN);
    double sum = Arrays.stream(values).map(v -> (v - mean) * (v - mean)).sum();
    double deviation = values.length < 2 ? 0.0 : Math.sqrt(sum / (values.length - 1));
    double[] result = new double[2 * factors.length + 1];
    result[0] = mean;
    for (int i = 0; i < factors.length; i++) {
      result[2 * i + 1] = mean - factors[i] * deviation;
      result[2 * i + 2] = mean + factors[i] * deviation;
    }
    return result;
  }

  private double[] custom(IAST functions, double[] values) {
    IAST list = F.mapRange(0, values.length, i -> F.num(values[i]));
    double[] result = new double[functions.argSize()];
    for (int i = 0; i < result.length; i++) {
      IExpr value = engine.evalN(F.unaryAST1(functions.get(i + 1), list));
      if (!value.isReal()) {
        throw new ArgumentTypeException(
            "the slice function gives no number: " + functions.get(i + 1));
      }
      result[i] = value.evalf();
    }
    return result;
  }

  // ------------------------------------------------------------------------------- the plot

  /**
   * @param options the options for <code>ListLinePlot</code>
   * @return the plot for each output
   */
  Map<String, IExpr> plot(IExpr system, IAST options) {
    // the values of each output in each simulation
    Map<String, List<double[]>> values = new LinkedHashMap<>();
    double[][] times = new double[1][];
    sampling.forEach(system, outputs, (simulation, configuration) -> {
      double from = simulation.interval().arg1().evalf();
      double to = simulation.interval().arg2().evalf();
      if (times[0] == null || times[0][STEPS] < to) {
        // an event may end some of the simulations before the others
        times[0] = times(from, to);
      }
      IAST names = outputs.isPresent() ? (IAST) outputs : simulation.plottedNames();
      for (IExpr name : names) {
        IExpr function = simulation.value(name, engine);
        if (function.isNIL()) {
          throw new ArgumentTypeException("not a variable of the model: " + name);
        }
        var f = Measurements.values(function, engine);
        double[] sampled = Arrays.stream(times(from, to)).map(f).toArray();
        double[] row = Arrays.copyOf(sampled, STEPS + 2);
        row[STEPS + 1] = to;
        values.computeIfAbsent(name.toString(), k -> new ArrayList<>()).add(row);
      }
    });
    Map<String, IExpr> plots = new LinkedHashMap<>();
    values.forEach((name, rows) -> plots.put(name, plot(name, times[0], rows, options)));
    return plots;
  }

  private static double[] times(double from, double to) {
    double[] times = new double[STEPS + 1];
    for (int i = 0; i <= STEPS; i++) {
      times[i] = i == STEPS ? to : from + i * (to - from) / STEPS;
    }
    return times;
  }

  /** The value at a time, from the values at the steps of a simulation which ends with the row. */
  private static double at(double[] row, double from, double t) {
    double x = (t - from) / (row[STEPS + 1] - from) * STEPS;
    if (x > STEPS + 1.0e-9) {
      return Double.NaN;
    }
    int i = Math.min(STEPS - 1, (int) x);
    double part = x - i;
    return part < 1.0e-9 ? row[i] : part > 1 - 1.0e-9 ? row[i + 1]
        : row[i] + part * (row[i + 1] - row[i]);
  }

  private IExpr plot(String name, double[] times, List<double[]> rows, IAST options) {
    IASTAppendable[] curves = new IASTAppendable[labels.size()];
    Arrays.setAll(curves, i -> F.ListAlloc(times.length));
    for (double t : times) {
      double[] sorted = rows.stream().mapToDouble(row -> at(row, times[0], t))
          .filter(Double::isFinite).sorted().toArray();
      if (sorted.length == 0) {
        continue;
      }
      double[] points = slice.apply(sorted);
      for (int i = 0; i < points.length; i++) {
        curves[i].append(F.List(F.num(t), F.num(points[i])));
      }
    }
    IASTAppendable plot = F.ast(S.ListLinePlot);
    plot.append(F.mapRange(0, curves.length, i -> curves[i]));
    plot.appendArgs(options);
    option(plot, S.PlotLabel, F.stringx(name));
    option(plot, S.PlotRange, S.All);
    option(plot, S.PlotLegends,
        F.mapRange(0, labels.size(), i -> F.stringx(labels.get(i))));
    if (!filled.isEmpty()) {
      option(plot, S.Filling, F.mapRange(0, filled.size(),
          i -> F.Rule(F.ZZ(filled.get(i)[0]), F.List(F.ZZ(filled.get(i)[1])))));
    }
    return engine.evaluate(plot);
  }

  /** Add an option unless it is given, or given as <code>Automatic</code>. */
  private static void option(IASTAppendable plot, IExpr name, IExpr value) {
    for (int i = plot.argSize(); i > 1; i--) {
      if (plot.get(i).isRuleAST() && plot.get(i).first().equals(name)) {
        if (!plot.get(i).second().equals(S.Automatic)) {
          return;
        }
        plot.remove(i);
      }
    }
    plot.append(F.Rule(name, value));
  }
}
