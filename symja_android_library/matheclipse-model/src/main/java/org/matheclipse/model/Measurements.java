package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.FlatModel.Variable;

/**
 * How the outputs of a system respond to a step of an input from <code>0</code> to <code>1</code>
 * at the start: the rise time, the overshoot, and so on. The final value is the value at the end of
 * the simulation.
 */
final class Measurements {

  private static final List<String> TIMES = List.of("RiseTime", "DelayTime", "TransientTime",
      "SettlingTime", "MinValueTime", "MaxValueTime");
  private static final List<String> VALUES =
      List.of("InitialValue", "FinalValue", "MaxOvershootPercent", "MaxUndershootPercent",
          "MinValue", "MaxValue", "SettlingMinValue", "SettlingMaxValue");
  private static final List<String> RESPONSES = List.of("Response", "Plot");

  /** After this many time constants a stable linear system has settled. */
  private static final double TIME_CONSTANTS = 16.0;

  private static final int MIN_POINTS = 400;

  /**
   * A smaller part of the largest deviation is no change of a signal, but the error of the
   * simulation.
   */
  private static final double NO_CHANGE = 1.0e-7;

  /** A smaller part of the largest deviation is no change of a signal which still moves. */
  private static final double SMALL_CHANGE = 1.0e-3;

  private final EvalEngine engine;
  private double riseFrom = 0.1;
  private double riseTo = 0.9;
  private double delay = 0.5;
  private double settling = 0.02;

  Measurements(IExpr method, EvalEngine engine) {
    this.engine = engine;
    if (method.equals(S.Automatic)) {
      return;
    }
    SystemModelBuilder.forEachRule(method, (key, value) -> {
      double fraction = value.isRealResult() ? value.evalf() : Double.NaN;
      if (!(fraction > 0.0 && fraction < 1.0)) {
        throw new ArgumentTypeException("not a fraction between 0 and 1: " + value);
      }
      switch (key.toString()) {
        case "RiseTimeLowerThreshold" -> riseFrom = fraction;
        case "RiseTimeUpperThreshold" -> riseTo = fraction;
        case "DelayTimeThreshold" -> delay = fraction;
        case "SettlingTimeThreshold" -> settling = fraction;
        default -> throw new ArgumentTypeException("unknown setting of the method: " + key);
      }
    });
    if (riseFrom >= riseTo) {
      throw new ArgumentTypeException("the lower threshold isn't below the upper one: " + method);
    }
  }

  /** The names in front of the lists of properties of their kind. */
  private static List<String> properties(IExpr property) {
    List<String> all = new ArrayList<>(TIMES);
    all.addAll(VALUES);
    if (property.equals(S.All) || property.equals(S.Automatic)) {
      return all;
    }
    all.addAll(RESPONSES);
    List<String> names = new ArrayList<>();
    for (IExpr name : property.makeList()) {
      if (!name.isString() || !all.contains(name.toString())) {
        throw new ArgumentTypeException("not a measurement: " + name);
      }
      names.add(name.toString());
    }
    return names;
  }

  /**
   * The measurements of a system, of the specification <code><|"Model" -> system, ...|></code> or
   * of a simulation. If there are several inputs or outputs, the result has a key for each output
   * and each input.
   */
  IExpr measure(IExpr system, IExpr property) {
    List<String> names = properties(property);
    if (system instanceof SimulationDataExpr simulation) {
      return byOutput(simulation, simulation.plottedNames(), names, property);
    }
    IExpr[] model = {system};
    IExpr[] interval = {S.Automatic};
    IExpr[] inputs = {S.All};
    IExpr[] outputs = {S.Automatic};
    if (system.isAssociation()) {
      model[0] = F.NIL;
      SystemModelBuilder.forEachRule(system, (key, value) -> {
        switch (key.toString()) {
          case "Model" -> model[0] = value;
          case "SimulationInterval" -> interval[0] = value;
          case "Inputs" -> inputs[0] = value;
          case "Outputs" -> outputs[0] = value;
          default -> throw new ArgumentTypeException("unknown specification: " + key);
        }
      });
      if (!model[0].isPresent() || !SimulationFunctions.isModel(model[0])) {
        throw new ArgumentTypeException("no model to measure: " + system);
      }
    }
    SystemModel source = SimulationFunctions.model(model[0], engine);
    boolean isControlSystem =
        model[0].isAST(S.StateSpaceModel) || model[0].isAST(S.TransferFunctionModel);
    FlatModel flat = AnalysisFunctions.flat(source, engine).get();
    List<String> steps = steps(flat, inputs[0]);
    IAST range = range(source, interval[0], isControlSystem);
    IASTAppendable rules = F.ListAlloc();
    for (String step : steps) {
      IASTAppendable signals = F.ListAlloc();
      for (Variable input : flat.variables.values()) {
        if (input.isInput) {
          signals.append(F.Rule(F.stringx(input.name), input.name.equals(step) ? F.C1 : F.C0));
        }
      }
      IASTAppendable call = F.ast(S.SystemModelSimulate);
      call.append(model[0]);
      if (range.isPresent()) {
        call.append(range);
      }
      call.append(F.assoc(F.List(F.Rule(F.stringx("Inputs"), signals))));
      IExpr result = SimulationFunctions.simulateWhole(call, engine);
      if (!(result instanceof SimulationDataExpr simulation)) {
        throw new ArgumentTypeException("the model couldn't be simulated: " + model[0]);
      }
      IAST measured = outputs[0].equals(S.Automatic) || outputs[0].equals(S.All)
          ? simulation.plottedNames()
          : outputs[0].makeList();
      rules.append(F.Rule(F.stringx(step), byOutput(simulation, measured, names, property)));
    }
    return rules.argSize() == 1 ? rules.arg1().second() : F.assoc(rules);
  }

  private List<String> steps(FlatModel flat, IExpr selected) {
    List<String> inputs =
        flat.variables.values().stream().filter(v -> v.isInput).map(v -> v.name).toList();
    if (inputs.isEmpty()) {
      throw new ArgumentTypeException("the model " + flat.name + " has no input");
    }
    if (selected.equals(S.All) || selected.equals(S.Automatic)) {
      return inputs;
    }
    List<String> steps = new ArrayList<>();
    for (IExpr key : selected.makeList()) {
      int number = key.isInteger() ? key.toIntDefault() : 0;
      String name = number >= 1 && number <= inputs.size() ? inputs.get(number - 1)
          : Simulation.nameOf(key, new LinkedHashSet<>(inputs), engine);
      if (name == null) {
        throw new ArgumentTypeException("the model " + flat.name + " has no input " + key);
      }
      steps.add(name);
    }
    return steps;
  }

  /**
   * The range of time: the given one, the one of the model, or for a system without one a range
   * after which its linear model has settled.
   */
  private IAST range(SystemModel source, IExpr interval, boolean isControlSystem) {
    if (SimulationFunctions.isRange(interval)) {
      return interval.isList() ? (IAST) interval : F.List(F.C0, interval);
    }
    if (!interval.equals(S.Automatic)) {
      throw new ArgumentTypeException("not a range of time: " + interval);
    }
    if (source.experiment().containsKey("StopTime")) {
      return F.NIL;
    }
    double slowest;
    try {
      LocalModel local = new LocalModel(AnalysisFunctions.flat(source, engine),
          new Simulation.Settings(), engine);
      local.atStart();
      IExpr a = local.linearize().first().first();
      slowest = a.isEmptyList() ? Double.NEGATIVE_INFINITY : slowest(a);
    } catch (ArgumentTypeException notLinear) {
      if (isControlSystem) {
        throw notLinear;
      }
      return F.NIL;
    }
    if (!(slowest < -1.0e-9)) {
      if (isControlSystem) {
        throw new ArgumentTypeException("the system isn't stable");
      }
      return F.NIL;
    }
    return F.List(F.C0, F.num(Double.isInfinite(slowest) ? 1.0 : TIME_CONSTANTS / -slowest));
  }

  /** The largest real part of the eigenvalues of a matrix. */
  private double slowest(IExpr matrix) {
    IExpr values = engine.evaluate(F.unaryAST1(S.Eigenvalues, F.N(matrix)));
    double slowest = Double.NEGATIVE_INFINITY;
    for (IExpr value : values.makeList()) {
      if (!value.isNumber()) {
        throw new ArgumentTypeException("no eigenvalues of " + matrix);
      }
      slowest = Math.max(slowest, value.evalfc().getReal());
    }
    return slowest;
  }

  private IExpr byOutput(SimulationDataExpr simulation, IAST outputs, List<String> names,
      IExpr property) {
    if (outputs.isEmpty()) {
      throw new ArgumentTypeException("no output to measure: " + simulation);
    }
    IASTAppendable rules = F.ListAlloc();
    for (IExpr output : outputs) {
      IExpr function = simulation.value(output, engine);
      if (function.isNIL()) {
        throw new ArgumentTypeException("not a variable of the simulation: " + output);
      }
      Map<String, IExpr> measured = measure(simulation, function, names);
      IExpr value;
      if (property.isString()) {
        value = measured.get(names.get(0));
      } else if (property.isList()) {
        value = F.mapRange(0, names.size(), i -> measured.get(names.get(i)));
      } else {
        IASTAppendable properties = F.ListAlloc();
        measured.forEach((name, x) -> properties.append(F.Rule(F.stringx(name), x)));
        value = F.assoc(properties);
      }
      rules.append(F.Rule(F.stringx(output.toString()), value));
    }
    return rules.argSize() == 1 ? rules.arg1().second() : F.assoc(rules);
  }

  // --------------------------------------------------------------------- one response

  /** Times at which a simulation is looked at: its steps and points between them. */
  static double[] times(SimulationDataExpr simulation, int minimum) {
    double from = simulation.interval().arg1().evalf();
    double to = simulation.interval().arg2().evalf();
    TreeSet<Double> steps = new TreeSet<>();
    for (IAST list : List.of(simulation.samples(), simulation.events())) {
      list.forEach(t -> {
        double time = t.evalf();
        if (time >= from && time <= to) {
          steps.add(time);
        }
      });
    }
    for (int i = 0; i <= minimum; i++) {
      steps.add(Math.min(to, from + i * (to - from) / minimum));
    }
    List<Double> result = new ArrayList<>();
    Double previous = null;
    for (Double time : steps) {
      if (previous != null) {
        result.add((previous + time) / 2);
      }
      result.add(time);
      previous = time;
    }
    return result.stream().mapToDouble(Double::doubleValue).toArray();
  }

  /** The numerical values of a function of the time. */
  static DoubleUnaryOperator values(IExpr function, EvalEngine engine) {
    return t -> {
      IExpr value = engine.evalN(F.unaryAST1(function, F.num(t)));
      return value.isReal() ? value.evalf() : Double.NaN;
    };
  }

  /** The time between two times at which a condition changes. */
  static double change(DoublePredicate condition, double a, double b) {
    boolean first = condition.test(a);
    double from = a;
    double to = b;
    while (true) {
      double middle = (from + to) / 2;
      if (!(from < middle && middle < to)) {
        return to;
      }
      if (condition.test(middle) == first) {
        from = middle;
      } else {
        to = middle;
      }
      if (to - from <= 1.0e-14 * Math.max(1.0, Math.abs(to)) * 4) {
        return to;
      }
    }
  }

  /** The time of the smallest value between two times, with one minimum there. */
  static double minimum(DoubleUnaryOperator f, double a, double b) {
    double from = a;
    double to = b;
    for (int i = 0; i < 80 && to - from > 1.0e-10 * Math.max(1.0e-300, Math.abs(to)); i++) {
      double left = from + (to - from) * 0.382;
      double right = to - (to - from) * 0.382;
      if (f.applyAsDouble(left) <= f.applyAsDouble(right)) {
        to = right;
      } else {
        from = left;
      }
    }
    return (from + to) / 2;
  }

  /** The time of the smallest value of the signal from an index on. */
  private static double minimum(DoubleUnaryOperator f, double[] t, double[] y, int from) {
    int best = from;
    for (int i = from; i < t.length; i++) {
      if (y[i] < y[best]) {
        best = i;
      }
    }
    if (best == from || best == t.length - 1) {
      return t[best];
    }
    double time = minimum(f, t[best - 1], t[best + 1]);
    return f.applyAsDouble(time) < y[best] ? time : t[best];
  }

  private Map<String, IExpr> measure(SimulationDataExpr simulation, IExpr function,
      List<String> names) {
    Map<String, IExpr> result = new LinkedHashMap<>();
    names.forEach(name -> result.put(name, S.Indeterminate));
    if (names.contains("Response")) {
      result.put("Response", function);
    }
    if (names.contains("Plot")) {
      IExpr t = FlatModel.newSymbol("t");
      result.put("Plot", engine.evaluate(F.Plot(F.unaryAST1(function, t),
          F.List(t, simulation.interval().arg1(), simulation.interval().arg2()))));
    }
    if (RESPONSES.containsAll(names)) {
      return result;
    }
    DoubleUnaryOperator f = values(function, engine);
    double[] t = times(simulation, MIN_POINTS);
    double[] y = Arrays.stream(t).map(f).toArray();
    if (!Arrays.stream(y).allMatch(Double::isFinite)) {
      throw new ArgumentTypeException("not a real signal: " + function);
    }
    double start = t[0];
    double initial = y[0];
    double last = y[y.length - 1];
    double change = last - initial;
    double minTime = minimum(f, t, y, 0);
    DoubleUnaryOperator negative = x -> -f.applyAsDouble(x);
    double[] negated = Arrays.stream(y).map(v -> -v).toArray();
    double maxTime = minimum(negative, t, negated, 0);
    double min = f.applyAsDouble(minTime);
    double max = f.applyAsDouble(maxTime);
    Map<String, Double> numbers = new LinkedHashMap<>();
    numbers.put("InitialValue", initial);
    numbers.put("FinalValue", last);
    numbers.put("MinValue", min);
    numbers.put("MaxValue", max);
    numbers.put("MinValueTime", minTime);
    numbers.put("MaxValueTime", maxTime);
    double deviation = Math.max(max - last, last - min);
    numbers.put("TransientTime", settled(f, t, y, last, settling * deviation) - start);
    if (isChange(t, y, change, deviation)) {
      numbers.put("SettlingTime",
          settled(f, t, y, last, settling * Math.abs(change)) - start);
      double risen = reached(f, t, y, initial, change, riseTo);
      numbers.put("RiseTime", risen - reached(f, t, y, initial, change, riseFrom));
      numbers.put("DelayTime", reached(f, t, y, initial, change, delay) - start);
      double above = change > 0 ? max - last : last - min;
      double below = change > 0 ? initial - min : max - initial;
      numbers.put("MaxOvershootPercent", 100 * above / Math.abs(change));
      numbers.put("MaxUndershootPercent", 100 * below / Math.abs(change));
      int index = 0;
      while (index < t.length - 1 && t[index] < risen) {
        index++;
      }
      double atRise = f.applyAsDouble(risen);
      numbers.put("SettlingMinValue",
          Math.min(atRise, f.applyAsDouble(minimum(f, t, y, index))));
      numbers.put("SettlingMaxValue",
          Math.max(atRise, f.applyAsDouble(minimum(negative, t, negated, index))));
    }
    numbers.forEach((name, value) -> {
      if (names.contains(name)) {
        result.put(name, F.num(value));
      }
    });
    return result;
  }

  /**
   * Whether the signal ends at another value than it starts. A signal which goes back to its
   * initial value hasn't reached it completely at the end of the simulation.
   */
  private static boolean isChange(double[] t, double[] y, double change, double deviation) {
    double size = Math.abs(change);
    if (size <= NO_CHANGE * deviation) {
      return false;
    }
    if (size > SMALL_CHANGE * deviation) {
      return true;
    }
    int end = t.length - 1;
    double from = t[end] - (t[end] - t[0]) / 10;
    double moved = 0.0;
    for (int i = end; i >= 0 && t[i] >= from; i--) {
      moved = Math.max(moved, Math.abs(y[i] - y[end]));
    }
    return moved < size / 2;
  }

  /** The first time at which the signal has made a part of its change. */
  private static double reached(DoubleUnaryOperator f, double[] t, double[] y, double initial,
      double change, double part) {
    DoublePredicate isReached = x -> (f.applyAsDouble(x) - initial) / change >= part;
    for (int i = 1; i < t.length; i++) {
      if ((y[i] - initial) / change >= part) {
        return change(isReached, t[i - 1], t[i]);
      }
    }
    return t[t.length - 1];
  }

  /** The time after which the signal stays near its last value. */
  private static double settled(DoubleUnaryOperator f, double[] t, double[] y, double last,
      double tolerance) {
    for (int i = t.length - 1; i > 0; i--) {
      if (Math.abs(y[i - 1] - last) > tolerance) {
        return change(x -> Math.abs(f.applyAsDouble(x) - last) > tolerance, t[i - 1], t[i]);
      }
    }
    return t[0];
  }
}
