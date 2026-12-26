package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import org.hipparchus.distribution.continuous.TDistribution;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Finds the values of the parameters for which a model fits measured data best: the weighted sum
 * of the squares of the residuals is minimized by the Levenberg-Marquardt method. Bounds of single
 * parameters are kept in each step, other constraints by an augmented Lagrange function.
 */
final class Calibration {

  private static final int MAX_STEPS = 200;

  /** The most changes of the multipliers of the constraints. */
  private static final int MAX_ROUNDS = 40;

  /** The most changes in a row which don't bring the parameters nearer to the constraints. */
  private static final int MAX_USELESS_ROUNDS = 5;

  /** How far a constraint may be violated, relative to the size of its sides. */
  private static final double FEASIBLE = 1.0e-9;

  /** The relative change of a parameter for a derivative. */
  private static final double CHANGE = 1.0e-4;

  /** How far the best values may be known only roughly, if the constraints get no better. */
  private static final double ACCEPTABLE = 1.0e-6;

  /** The measured values of a variable. */
  private record Series(IExpr variable, double[] times, double[] values) {
  }

  /** A constraint <code>function >= 0</code> or <code>function == 0</code>. */
  private record Constraint(IExpr function, boolean isEquation) {
  }

  private final EvalEngine engine;
  private final IExpr system;
  private final SystemModel model;

  private List<Series> data;
  private List<Series> validation = List.of();
  private double[] weights;

  /** The parameters as they were given, and their Modelica names. */
  private final List<IExpr> parameters = new ArrayList<>();
  private final List<String> names = new ArrayList<>();
  private double[] start;
  private double[] lower;
  private double[] upper;
  private final List<Constraint> constraints = new ArrayList<>();
  private IExpr givenConstraints = S.True;

  private final IASTAppendable otherValues = F.ListAlloc();
  private final IASTAppendable initialValues = F.ListAlloc();
  private final IASTAppendable inputs = F.ListAlloc();
  private IExpr interval = F.NIL;
  private IExpr modelName = S.Automatic;

  private IExpr method = F.List(S.Automatic, F.Rule(F.stringx("Tolerance"), F.num(1.0e-10)));
  private double confidence = 0.95;
  private IExpr variance = S.Automatic;
  /** The factor of the sum of the squares of the parameters. */
  private double regularization = 0.0;

  // the result
  private double[] best;
  /** The derivatives of the values of the model at the data, one row for each point. */
  private double[][] slopes;
  private RealMatrix covariance;
  /** The parameters whose bounds leave no choice, they have no error. */
  private boolean[] isKnown;
  private SimulationDataExpr simulation;

  Calibration(IExpr data, IExpr system, IExpr parameters, IExpr specification, IAST options,
      EvalEngine engine) {
    this.engine = engine;
    IExpr model = system;
    if (system.isList2()) {
      model = system.first();
      givenConstraints = system.second();
    }
    this.system = model;
    this.model = SimulationFunctions.model(model, engine);
    this.data = series(data);
    this.weights = new double[this.data.size()];
    Arrays.fill(weights, 1.0);
    SystemModelBuilder.forEachRule(specification, this::specify);
    options.forEach(this::option);
    if (interval.isNIL()) {
      IExpr from = SimulationFunctions.interval(this.model, engine).arg1();
      double to = lastTime(this.data);
      interval = Sampling.interval(F.List(from, F.num(Math.max(to, lastTime(validation)))));
    }
    double from = interval.first().evalf();
    double to = interval.second().evalf();
    for (List<Series> list : List.of(this.data, validation)) {
      for (Series series : list) {
        if (Arrays.stream(series.times).anyMatch(t -> t < from || t > to)) {
          throw new ArgumentTypeException(
              "data outside of the range of time " + interval + " for " + series.variable);
        }
      }
    }
    parameters(parameters);
    constraints(givenConstraints);
    for (int k = 0; k < start.length; k++) {
      start[k] = Math.max(lower[k], Math.min(upper[k], start[k]));
    }
  }

  // ------------------------------------------------------------------------------ the input

  private static double lastTime(List<Series> list) {
    return list.stream().mapToDouble(s -> Arrays.stream(s.times).max().getAsDouble()).max()
        .orElse(Double.NEGATIVE_INFINITY);
  }

  private List<Series> series(IExpr data) {
    if (!data.isAssociation() || data.argSize() == 0) {
      throw new ArgumentTypeException("not an association of variables and data: " + data);
    }
    List<Series> result = new ArrayList<>();
    SystemModelBuilder.forEachRule(data, (variable, values) -> {
      IExpr points = values.isAST(S.TimeSeries) || values.isAST(S.TemporalData)
          || !values.isList() ? engine.evaluate(F.Normal(values)) : values;
      if (points.isList1() && points.first().isList() && points.first().first().isList()) {
        points = points.first();
      }
      int[] dimensions = points.isMatrix(false);
      if (dimensions == null || dimensions[0] == 0 || dimensions[1] != 2) {
        throw new ArgumentTypeException("not a list of times and values: " + variable);
      }
      double[][] rows = points.toDoubleMatrix();
      if (rows == null
          || Arrays.stream(rows).flatMapToDouble(Arrays::stream).anyMatch(x -> !Double.isFinite(x))) {
        throw new ArgumentTypeException("not a list of real numbers: " + variable);
      }
      Arrays.sort(rows, (a, b) -> Double.compare(a[0], b[0]));
      result.add(new Series(variable(variable), Arrays.stream(rows).mapToDouble(r -> r[0]).toArray(),
          Arrays.stream(rows).mapToDouble(r -> r[1]).toArray()));
    });
    return result;
  }

  /** A variable, or the output with this number. */
  private IExpr variable(IExpr key) {
    if (!key.isInteger()) {
      return key;
    }
    List<String> outputs = new FlatModel(model, SystemModelRegistry.of(engine), engine).variables
        .values().stream().filter(v -> v.isOutput && v.name.indexOf('.') < 0).map(v -> v.name)
        .toList();
    int i = key.toIntDefault();
    if (i < 1 || i > outputs.size()) {
      throw new ArgumentTypeException("the model has no output number " + key);
    }
    return F.stringx(outputs.get(i - 1));
  }

  private void specify(IExpr key, IExpr value) {
    switch (key.toString()) {
      case "ParameterValues" -> SystemModelBuilder.forEachRule(value,
          (p, v) -> otherValues.append(F.Rule(p, v)));
      case "InitialValues" -> SystemModelBuilder.forEachRule(value,
          (x, v) -> initialValues.append(F.Rule(x, v)));
      case "Inputs" -> SystemModelBuilder.forEachRule(value,
          (u, f) -> inputs.append(F.Rule(u, f)));
      case "SimulationInterval" -> interval = Sampling.interval(value);
      case "CalibratedModelName" -> {
        if (!value.isString() && !value.equals(S.Automatic) && !value.equals(S.None)) {
          throw new ArgumentTypeException("not a name of a model: " + value);
        }
        if (value.isString()) {
          SystemModelBuilder.checkModelName(value.toString());
        }
        modelName = value;
      }
      case "ExtendModel" -> {
        if (!value.isFalse()) {
          throw new ArgumentTypeException("a model which extends another one isn't supported");
        }
      }
      case "Weights" -> {
        double[] w = value.isList() ? value.toDoubleVector() : null;
        if (w == null || w.length != weights.length
            || Arrays.stream(w).anyMatch(x -> !(x > 0 && Double.isFinite(x)))) {
          throw new ArgumentTypeException("not a positive weight for each variable: " + value);
        }
        weights = w;
      }
      default -> throw new ArgumentTypeException("unknown specification: " + key);
    }
  }

  /** Some of the options have no built-in symbol, therefore they are known by their name. */
  private void option(IExpr rule) {
    IExpr value = rule.second();
    switch (rule.first().toString().toLowerCase(java.util.Locale.ROOT)) {
      case "confidencelevel" -> {
        confidence = value.isRealResult() ? value.evalf() : Double.NaN;
        if (!(confidence > 0 && confidence < 1)) {
          throw new ArgumentTypeException("not a confidence level: " + value);
        }
      }
      case "method" -> {
        IExpr given = value;
        if (value.isAssociation()) {
          given = S.Automatic;
          for (IExpr m : (IAST) value.normal(false)) {
            if (m.first().toString().equals("SimulationMethod")) {
              given = m.second();
            } else if (!m.second().equals(S.Automatic)
                && !m.second().toString().equals("LevenbergMarquardt")) {
              throw new ArgumentTypeException("not a method of the calibration: " + m);
            }
          }
        }
        if (!given.equals(S.Automatic)) {
          method = given;
        }
      }
      case "validationset" -> validationSet(value);
      case "varianceestimatorfunction" -> variance = value;
      case "fitregularization" -> {
        if (value.isList2() && value.first().toString().equals("Tikhonov")
            && value.second().isRealResult() && !value.second().isNegativeResult()) {
          regularization = value.second().evalf();
        } else if (!value.equals(S.None)) {
          throw new ArgumentTypeException("not a supported regularization: " + value);
        }
      }
      case "normfunction" -> {
        if (!value.equals(S.Norm) && !value.equals(S.Automatic)) {
          throw new ArgumentTypeException("only the Euclidean norm is supported: " + value);
        }
      }
      case "progressreporting", "systemmodelprogressreporting" -> {
        // there is nothing to show
      }
      default -> throw new ArgumentTypeException("not a known option: " + rule);
    }
  }

  private void validationSet(IExpr value) {
    if (value.equals(S.None) || value.equals(S.Automatic)) {
      return;
    }
    if (value.isAssociation()) {
      validation = series(value);
      return;
    }
    double part =
        value.isAST(S.Scaled, 2) && value.first().isRealResult() ? value.first().evalf()
            : Double.NaN;
    if (!(part > 0 && part < 1)) {
      throw new ArgumentTypeException("not a validation set: " + value);
    }
    List<Series> used = new ArrayList<>();
    List<Series> reserved = new ArrayList<>();
    for (Series series : data) {
      int n = series.times.length;
      int count = (int) Math.round(part * n);
      if (count < 1 || count >= n) {
        throw new ArgumentTypeException("not enough data for a validation set: " + series.variable);
      }
      Set<Integer> chosen = new LinkedHashSet<>();
      IExpr sample = engine.evaluate(F.binaryAST2(S.RandomSample, F.Range(F.ZZ(n)), F.ZZ(count)));
      ((IAST) sample.normal(false)).forEach(i -> chosen.add(i.toIntDefault() - 1));
      used.add(part(series, chosen, false));
      reserved.add(part(series, chosen, true));
    }
    data = used;
    validation = reserved;
  }

  private static Series part(Series series, Set<Integer> chosen, boolean isChosen) {
    int[] indices = java.util.stream.IntStream.range(0, series.times.length)
        .filter(i -> chosen.contains(i) == isChosen).toArray();
    return new Series(series.variable, Arrays.stream(indices).mapToDouble(i -> series.times[i]).toArray(),
        Arrays.stream(indices).mapToDouble(i -> series.values[i]).toArray());
  }

  /** The parameters <code>{a, {b, b0}, ...}</code>, which start at their values in the model. */
  private void parameters(IExpr list) {
    if (!list.isList() || list.argSize() == 0) {
      throw new ArgumentTypeException("not a list of parameters: " + list);
    }
    IASTAppendable given = F.ListAlloc();
    for (IExpr parameter : (IAST) list) {
      if (parameter.isList()) {
        if (!parameter.isList2() || !parameter.second().isRealResult()) {
          throw new ArgumentTypeException("not a parameter and its start: " + parameter);
        }
        parameters.add(parameter.first());
        given.append(F.Rule(parameter.first(), parameter.second()));
      } else {
        parameters.add(parameter);
      }
    }
    SimulationDataExpr first = simulate(given);
    Map<String, IExpr> values = new LinkedHashMap<>();
    first.parameters().forEach(r -> values.put(r.first().toString(), r.second()));
    int n = parameters.size();
    start = new double[n];
    lower = new double[n];
    upper = new double[n];
    Arrays.fill(lower, Double.NEGATIVE_INFINITY);
    Arrays.fill(upper, Double.POSITIVE_INFINITY);
    for (int k = 0; k < n; k++) {
      String name = Simulation.nameOf(parameters.get(k), values.keySet(), engine);
      if (name == null) {
        throw new ArgumentTypeException("not a parameter of the model: " + parameters.get(k));
      }
      if (names.contains(name)) {
        throw new ArgumentTypeException("the parameter is given twice: " + name);
      }
      if (Simulation.nameOf(parameters.get(k), names(otherValues, values.keySet()), engine) != null) {
        throw new ArgumentTypeException("a value is given for the parameter: " + name);
      }
      names.add(name);
      IExpr value = engine.evalN(values.get(name));
      if (!value.isReal()) {
        throw new ArgumentTypeException("not a real parameter: " + name);
      }
      start[k] = value.evalf();
    }
    for (Series series : data) {
      if (first.value(series.variable, engine).isNIL()) {
        throw new ArgumentTypeException("not a variable of the model: " + series.variable);
      }
    }
  }

  private Set<String> names(IAST rules, Set<String> all) {
    Set<String> result = new LinkedHashSet<>();
    rules.forEach(r -> {
      String name = Simulation.nameOf(r.first(), all, engine);
      if (name != null) {
        result.add(name);
      }
    });
    return result;
  }

  // ------------------------------------------------------------------------- the constraints

  private void constraints(IExpr condition) {
    if (condition.isTrue()) {
      return;
    }
    if (condition.isAST(S.And) || condition.isList()) {
      ((IAST) condition).forEach(this::constraints);
      return;
    }
    if (condition.isAST(S.Inequality) && condition.argSize() % 2 == 1) {
      // a < b <= c
      IAST chain = (IAST) condition;
      for (int i = 2; i < chain.argSize(); i += 2) {
        constraints(F.binaryAST2(chain.get(i), chain.get(i - 1), chain.get(i + 1)));
      }
      return;
    }
    boolean isLess = condition.isAST(S.Less) || condition.isAST(S.LessEqual);
    boolean isGreater = condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual);
    boolean isEqual = condition.isAST(S.Equal);
    if (!isLess && !isGreater && !isEqual || condition.argSize() < 2) {
      throw new ArgumentTypeException("not a supported constraint: " + condition);
    }
    IAST relation = (IAST) condition;
    for (int i = 1; i < relation.argSize(); i++) {
      IExpr small = isGreater ? relation.get(i + 1) : relation.get(i);
      IExpr large = isGreater ? relation.get(i) : relation.get(i + 1);
      int k = indexOf(large);
      if (!isEqual && k >= 0 && small.isRealResult()) {
        lower[k] = Math.max(lower[k], small.evalf());
      } else if (!isEqual && indexOf(small) >= 0 && large.isRealResult()) {
        k = indexOf(small);
        upper[k] = Math.min(upper[k], large.evalf());
      } else {
        constraints.add(new Constraint(F.Subtract(large, small), isEqual));
      }
    }
    for (int k = 0; k < names.size(); k++) {
      if (!(lower[k] <= upper[k])) {
        throw new ArgumentTypeException("no value of the parameter fulfills the constraints: "
            + names.get(k));
      }
    }
  }

  private int indexOf(IExpr expr) {
    String name = Simulation.nameOf(expr, new LinkedHashSet<>(names), engine);
    return name == null ? -1 : names.indexOf(name);
  }

  /** The value of a function of the parameters. */
  private double value(IExpr function, double[] p) {
    IExpr value = engine.evalN(F.subst(function, x -> {
      int k = indexOf(x);
      return k < 0 ? F.NIL : F.num(p[k]);
    }));
    if (!value.isReal()) {
      throw new ArgumentTypeException("not a constraint of the parameters: " + function);
    }
    return value.evalf();
  }

  // ------------------------------------------------------------------------- the simulations

  private SimulationDataExpr simulate(IAST values) {
    IASTAppendable all = otherValues.copyAppendable();
    all.appendArgs(values);
    IAST specification = F.List(F.Rule(F.stringx("ParameterValues"), all),
        F.Rule(F.stringx("InitialValues"), initialValues), F.Rule(F.stringx("Inputs"), inputs));
    return SimulationFunctions.simulateWhole(system, F.NIL, interval, F.assoc(specification),
        method, engine);
  }

  private SimulationDataExpr simulate(double[] p) {
    return simulate(rules(p));
  }

  private IAST rules(double[] p) {
    return F.mapRange(0, p.length, k -> F.Rule(F.stringx(names.get(k)), F.num(p[k])));
  }

  /** The values of the model at the times of the data. */
  private double[] values(SimulationDataExpr result, List<Series> list) {
    double[] values = new double[size(list)];
    int i = 0;
    for (Series series : list) {
      IExpr function = result.value(series.variable, engine);
      if (function.isNIL()) {
        throw new ArgumentTypeException("not a variable of the model: " + series.variable);
      }
      DoubleUnaryOperator f = Measurements.values(function, engine);
      for (double t : series.times) {
        values[i++] = f.applyAsDouble(t);
      }
    }
    return values;
  }

  private static int size(List<Series> list) {
    return list.stream().mapToInt(s -> s.times.length).sum();
  }

  /** The values at the data, <code>null</code> if the model can't be simulated until the end. */
  @SuppressWarnings("ReturnNull")
  private double[] trial(double[] p) {
    engine.checkTimeLimit();
    boolean isQuiet = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      SimulationDataExpr result = simulate(p);
      if (result.interval().arg2().evalf() < lastTime(data)) {
        return null;
      }
      double[] values = values(result, data);
      return Arrays.stream(values).allMatch(Double::isFinite) ? values : null;
    } catch (ArgumentTypeException e) {
      return null;
    } finally {
      engine.setQuietMode(isQuiet);
    }
  }

  // -------------------------------------------------------------------------- the minimization

  /** The multipliers and the factor of the squares of the constraints. */
  private double[] multipliers = new double[0];
  private double penalty = 0.0;

  /** The terms whose squares are summed up: the weighted residuals and the ones of the constraints. */
  @SuppressWarnings("ReturnNull")
  private double[] residuals(double[] p) {
    double[] values = trial(p);
    if (values == null) {
      return null;
    }
    double[] measured = measured(data);
    double[] w = pointWeights();
    int n = values.length;
    double[] r = new double[n + p.length + constraints.size()];
    for (int i = 0; i < n; i++) {
      r[i] = Math.sqrt(w[i]) * (values[i] - measured[i]);
    }
    for (int k = 0; k < p.length; k++) {
      r[n + k] = Math.sqrt(regularization) * p[k];
    }
    for (int j = 0; j < constraints.size(); j++) {
      Constraint c = constraints.get(j);
      double g = value(c.function, p) - multipliers[j] / penalty;
      r[n + p.length + j] = Math.sqrt(penalty) * (c.isEquation ? g : Math.min(0.0, g));
    }
    return r;
  }

  private static double[] measured(List<Series> list) {
    return list.stream().flatMapToDouble(s -> Arrays.stream(s.values)).toArray();
  }

  private double[] pointWeights() {
    double[] w = new double[size(data)];
    int i = 0;
    for (int s = 0; s < data.size(); s++) {
      for (int j = 0; j < data.get(s).times.length; j++) {
        w[i++] = weights[s];
      }
    }
    return w;
  }

  private static double squares(double[] r) {
    return Arrays.stream(r).map(x -> x * x).sum();
  }

  /** The sizes of the parameters which start at 0, and 0 for the other ones. */
  private double[] sizes;

  /** The change of a parameter for a derivative at the given point. */
  private double change(double[] p, int k) {
    double size = Math.max(Math.abs(p[k]), Math.max(0.01 * Math.abs(start[k]), sizes[k]));
    return CHANGE * (size == 0 ? 1.0 : size);
  }

  /**
   * How much a parameter can be made smaller and larger for a derivative. Both are 0 if its bounds
   * are so near to each other that it is a known value.
   */
  private double[] changes(double[] p, int k) {
    double h = change(p, k);
    double down = Math.min(h, p[k] - lower[k]);
    double up = Math.min(h, upper[k] - p[k]);
    return down + up < 1.0e-3 * h ? new double[2] : new double[] {down, up};
  }

  /**
   * Find the size of each parameter which starts at 0: the largest power of ten up to which the
   * values of the model change nearly linearly. The start value itself says nothing about it.
   */
  private void findSizes() {
    sizes = new double[start.length];
    double[] value = null;
    for (int k = 0; k < start.length; k++) {
      if (start[k] != 0 || lower[k] == upper[k]) {
        continue;
      }
      if (value == null) {
        value = trial(start);
        if (value == null) {
          throw new ArgumentTypeException("the model can't be simulated for " + rules(start));
        }
      }
      sizes[k] = findSize(k, value);
    }
  }

  /** The change of a parameter is compared with this part of it. */
  private static final int PART = 16;

  private double findSize(int k, double[] value) {
    double sign = upper[k] >= -lower[k] ? 1.0 : -1.0;
    double limit = Math.max(upper[k], -lower[k]);
    double smallest = 1.0e-7 * Math.sqrt(squares(value));
    boolean hasEffect = false;
    double h = Math.min(1.0, limit);
    while (h > 1.0e-100) {
      double[] far = trial(moved(start, k, sign * h));
      double[] near = far == null ? null : trial(moved(start, k, sign * h / PART));
      if (near != null) {
        double change = 0.0;
        double bend = 0.0;
        for (int i = 0; i < value.length; i++) {
          change += Math.pow(far[i] - value[i], 2);
          bend += Math.pow(far[i] - value[i] - PART * (near[i] - value[i]), 2);
        }
        if (Math.sqrt(change) <= smallest) {
          if (hasEffect) {
            break;
          }
          if (h >= Math.min(1.0e15, limit)) {
            // the data don't depend on the parameter
            return 1.0;
          }
          h = Math.min(10 * h, limit);
          continue;
        }
        if (Math.sqrt(bend) <= 0.2 * Math.sqrt(change)) {
          return h;
        }
      }
      hasEffect = true;
      h /= 10;
    }
    throw new ArgumentTypeException("the parameter " + names.get(k)
        + " needs another start value than 0, near which the model doesn't change linearly");
  }

  /** The derivatives of a function of the parameters, one row for each of its values. */
  private double[][] jacobian(java.util.function.Function<double[], double[]> f, double[] p,
      double[] value) {
    double[][] result = new double[value.length][p.length];
    for (int k = 0; k < p.length; k++) {
      double[] h = changes(p, k);
      if (h[0] + h[1] == 0) {
        continue;
      }
      double[] above = h[1] == 0 ? value : f.apply(moved(p, k, h[1]));
      double[] below = h[0] == 0 ? value : f.apply(moved(p, k, -h[0]));
      double width = (above == null ? 0.0 : h[1]) + (below == null ? 0.0 : h[0]);
      if (width == 0) {
        throw new ArgumentTypeException(
            "the model can't be simulated for values near " + rules(p));
      }
      double[] right = above != null ? above : value;
      double[] left = below != null ? below : value;
      for (int i = 0; i < value.length; i++) {
        result[i][k] = (right[i] - left[i]) / width;
      }
    }
    return result;
  }

  private static double[] moved(double[] p, int k, double h) {
    double[] q = p.clone();
    q[k] += h;
    return q;
  }

  /**
   * The Levenberg-Marquardt method; a parameter at a bound moves only away from it. If the residuals
   * stay large, the squares of the first derivatives alone lead only slowly to the minimum. Therefore
   * each step first tries to use the second derivatives too, which are estimated by the change of
   * the first ones.
   */
  private double[] minimize(double[] from) {
    double[] p = from.clone();
    double[] r = residuals(p);
    if (r == null) {
      throw new ArgumentTypeException("the model can't be simulated for " + rules(p));
    }
    int n = p.length;
    double cost = squares(r);
    double damping = 1.0e-3;
    double[] scale = new double[n];
    // the sum of the residuals times their second derivatives
    double[][] second = new double[n][n];
    double[] moved = null;
    double[] previousGradient = null;
    double[][] previous = null;
    for (int step = 0; step < MAX_STEPS; step++) {
      double[][] j = jacobian(this::residuals, p, r);
      double[][] normal = new double[n][n];
      double[] gradient = new double[n];
      for (int i = 0; i < r.length; i++) {
        for (int a = 0; a < n; a++) {
          gradient[a] += j[i][a] * r[i];
          for (int b = 0; b < n; b++) {
            normal[a][b] += j[i][a] * j[i][b];
          }
        }
      }
      if (moved != null) {
        update(second, moved, gradient, previousGradient, j, previous, r);
      }
      boolean[] isFixed = new boolean[n];
      for (int a = 0; a < n; a++) {
        // smaller derivatives are followed slowly, so that a flat place does no harm
        scale[a] = Math.max(1.0e-3 * scale[a], normal[a][a]);
        isFixed[a] = p[a] <= lower[a] && gradient[a] > 0 || p[a] >= upper[a] && gradient[a] < 0;
      }
      boolean isBetter = false;
      double change = 0.0;
      double gain = 0.0;
      double[] before = p;
      boolean isSecond = moved != null;
      while (!isBetter && damping < 1.0e16) {
        double[] q =
            step(p, isSecond ? sum(normal, second) : normal, gradient, scale, isFixed, damping);
        change = 0.0;
        for (int a = 0; a < n; a++) {
          change = Math.max(change, Math.abs(q[a] - p[a])
              / Math.max(Math.abs(p[a]), 1.0e-3 * Math.abs(start[a]) + Double.MIN_NORMAL));
        }
        if (change < 1.0e-12) {
          if (isSecond) {
            isSecond = false;
            continue;
          }
          return p;
        }
        double[] next = residuals(q);
        double nextCost = next == null ? Double.POSITIVE_INFINITY : squares(next);
        if (nextCost < cost) {
          gain = cost - nextCost;
          p = q;
          r = next;
          cost = nextCost;
          isBetter = true;
          damping = Math.max(1.0e-12, damping / 10);
        } else if (isSecond) {
          isSecond = false;
        } else {
          damping *= 5;
        }
      }
      moved = new double[n];
      for (int a = 0; a < n; a++) {
        moved[a] = p[a] - before[a];
      }
      previousGradient = gradient;
      previous = j;
      if (!isBetter || change < 1.0e-9 || gain <= 1.0e-13 * cost && change < 1.0e-6) {
        return p;
      }
    }
    throw new ArgumentTypeException("the calibration doesn't converge, the last values are "
        + rules(p) + "; other start values may help");
  }

  private static double[][] sum(double[][] a, double[][] b) {
    double[][] result = new double[a.length][a.length];
    for (int i = 0; i < a.length; i++) {
      for (int k = 0; k < a.length; k++) {
        result[i][k] = a[i][k] + b[i][k];
      }
    }
    return result;
  }

  /**
   * Improve the estimate of the second derivatives after a step (the update of Dennis, Gay and
   * Welsch): it has to explain the change of the gradient which comes from the change of the first
   * derivatives.
   *
   * @param s the step
   * @param r the residuals after the step
   */
  private static void update(double[][] second, double[] s, double[] gradient,
      double[] previousGradient, double[][] j, double[][] previous, double[] r) {
    int n = s.length;
    double[] y = new double[n];
    double[] change = new double[n];
    double[] product = new double[n];
    double ys = 0.0;
    double changed = 0.0;
    double estimated = 0.0;
    for (int a = 0; a < n; a++) {
      y[a] = gradient[a] - previousGradient[a];
      for (int i = 0; i < r.length; i++) {
        change[a] += (j[i][a] - previous[i][a]) * r[i];
      }
      for (int b = 0; b < n; b++) {
        product[a] += second[a][b] * s[b];
      }
      ys += y[a] * s[a];
      changed += change[a] * s[a];
      estimated += product[a] * s[a];
    }
    if (!(ys > 0)) {
      for (double[] row : second) {
        Arrays.fill(row, 0.0);
      }
      return;
    }
    // the residuals became smaller since the older estimates
    double size = estimated == 0 ? 1.0 : Math.min(1.0, Math.abs(changed / estimated));
    double missing = 0.0;
    double[] d = new double[n];
    for (int a = 0; a < n; a++) {
      d[a] = change[a] - size * product[a];
      missing += d[a] * s[a];
    }
    for (int a = 0; a < n; a++) {
      for (int b = 0; b < n; b++) {
        second[a][b] = size * second[a][b] + (d[a] * y[b] + y[a] * d[b]) / ys
            - missing * y[a] * y[b] / (ys * ys);
      }
    }
  }

  private double[] step(double[] p, double[][] normal, double[] gradient, double[] scale,
      boolean[] isFixed, double damping) {
    int n = p.length;
    // the parameters are scaled by the size of their derivatives
    double[] s = new double[n];
    for (int a = 0; a < n; a++) {
      s[a] = scale[a] > 0 ? 1 / Math.sqrt(scale[a]) : 1.0;
    }
    double[][] matrix = new double[n][n];
    double[] vector = new double[n];
    for (int a = 0; a < n; a++) {
      vector[a] = isFixed[a] ? 0.0 : -gradient[a] * s[a];
      for (int b = 0; b < n; b++) {
        matrix[a][b] = isFixed[a] || isFixed[b] ? 0.0 : normal[a][b] * s[a] * s[b];
      }
      matrix[a][a] += isFixed[a] ? 1.0 : damping;
    }
    double[] d;
    try {
      d = new SingularValueDecomposition(new Array2DRowRealMatrix(matrix, false)).getSolver()
          .solve(new org.hipparchus.linear.ArrayRealVector(vector, false)).toArray();
    } catch (MathRuntimeException e) {
      return p;
    }
    double[] q = new double[n];
    for (int a = 0; a < n; a++) {
      q[a] = Math.max(lower[a], Math.min(upper[a], p[a] + d[a] * s[a]));
    }
    return q;
  }

  Calibration run() {
    findSizes();
    if (constraints.isEmpty()) {
      best = minimize(start);
    } else {
      constrained();
    }
    simulation = simulate(best);
    double[] values = values(simulation, data);
    slopes = jacobian(this::trial, best, values);
    isKnown = new boolean[best.length];
    for (int k = 0; k < best.length; k++) {
      double[] h = changes(best, k);
      isKnown[k] = h[0] + h[1] == 0;
    }
    covariance = covariance(values);
    return this;
  }

  /**
   * Repeat the minimization with better multipliers until the constraints are fulfilled and the
   * multipliers stay the same. A multiplier which is still too large would keep the parameters away
   * from the limit of an inequality.
   */
  private void constrained() {
    int n = constraints.size();
    multipliers = new double[n];
    double[] r = trial(start);
    if (r == null) {
      throw new ArgumentTypeException("the model can't be simulated for " + rules(start));
    }
    double size = 0.0;
    double[] w = pointWeights();
    double[] measured = measured(data);
    for (int i = 0; i < w.length; i++) {
      size += w[i] * measured[i] * measured[i];
    }
    double[] sizes = new double[n];
    double largest = 0.0;
    for (int j = 0; j < n; j++) {
      double g = value(constraints.get(j).function, start);
      for (int k = 0; k < start.length; k++) {
        double h = 0.1 * (start[k] == 0 ? 1.0 : Math.abs(start[k]));
        sizes[j] = Math.max(sizes[j],
            Math.abs(value(constraints.get(j).function, moved(start, k, h)) - g) * 10);
      }
      sizes[j] = Math.max(sizes[j], Double.MIN_NORMAL);
      largest = Math.max(largest, sizes[j]);
    }
    penalty = Math.max(size, Double.MIN_NORMAL) / (largest * largest);
    double[] p = start;
    double previous = Double.POSITIVE_INFINITY;
    int useless = 0;
    for (int round = 0; round < MAX_ROUNDS && useless < MAX_USELESS_ROUNDS; round++) {
      p = minimize(p);
      double violation = 0.0;
      for (int j = 0; j < n; j++) {
        Constraint c = constraints.get(j);
        double g = value(c.function, p);
        // the change of the multiplier, except for the penalty
        double missing = Math.abs(c.isEquation ? g : Math.min(g, multipliers[j] / penalty));
        violation = Math.max(violation, missing / sizes[j]);
        double multiplier = multipliers[j] - penalty * g;
        multipliers[j] = c.isEquation ? multiplier : Math.max(0.0, multiplier);
      }
      if (violation <= FEASIBLE) {
        best = p;
        return;
      }
      if (violation > previous / 4) {
        penalty *= 10;
      }
      useless = violation > 0.99 * previous ? useless + 1 : 0;
      previous = violation;
    }
    if (previous <= ACCEPTABLE) {
      best = p;
      return;
    }
    throw new ArgumentTypeException(
        "no values of the parameters found which fulfill the constraints " + givenConstraints);
  }

  // ----------------------------------------------------------------------------- statistics

  private int degreesOfFreedom() {
    int free = 0;
    for (boolean isFixed : isKnown) {
      free += isFixed ? 0 : 1;
    }
    return size(data) - free;
  }

  /** <code>null</code> if the data don't determine the parameters. */
  @SuppressWarnings("ReturnNull")
  private RealMatrix covariance(double[] values) {
    int n = names.size();
    if (degreesOfFreedom() < 1) {
      return null;
    }
    double[] w = pointWeights();
    double[] measured = measured(data);
    double error;
    if (variance.equals(S.Automatic)) {
      double sum = 0.0;
      for (int i = 0; i < w.length; i++) {
        sum += w[i] * (measured[i] - values[i]) * (measured[i] - values[i]);
      }
      error = sum / degreesOfFreedom();
    } else {
      IExpr estimate = engine.evalN(F.binaryAST2(variance,
          F.mapRange(0, w.length, i -> F.num(measured[i] - values[i])),
          F.mapRange(0, w.length, i -> F.num(w[i]))));
      if (!estimate.isReal() || estimate.isNegative()) {
        throw new ArgumentTypeException("not a variance: " + estimate);
      }
      error = estimate.evalf();
    }
    // the scale of a known parameter stays 0, therefore its variance is 0
    double[] s = new double[n];
    for (int a = 0; a < n; a++) {
      if (isKnown[a]) {
        continue;
      }
      for (int i = 0; i < w.length; i++) {
        s[a] += w[i] * slopes[i][a] * slopes[i][a];
      }
      if (!(s[a] > 0)) {
        return null;
      }
      s[a] = 1 / Math.sqrt(s[a]);
    }
    double[][] normal = new double[n][n];
    for (int a = 0; a < n; a++) {
      for (int b = 0; b < n; b++) {
        for (int i = 0; i < w.length; i++) {
          normal[a][b] += w[i] * slopes[i][a] * slopes[i][b] * s[a] * s[b];
        }
      }
      normal[a][a] += isKnown[a] ? 1.0 : 0.0;
    }
    SingularValueDecomposition svd =
        new SingularValueDecomposition(new Array2DRowRealMatrix(normal, false));
    if (svd.getInverseConditionNumber() < 1.0e-13) {
      return null;
    }
    RealMatrix inverse = svd.getSolver().getInverse();
    for (int a = 0; a < n; a++) {
      for (int b = 0; b < n; b++) {
        inverse.setEntry(a, b, inverse.getEntry(a, b) * s[a] * s[b] * error);
      }
    }
    this.errorVariance = error;
    return inverse;
  }

  private double errorVariance = Double.NaN;

  /** The number of standard errors on each side of a confidence interval. */
  private double factor() {
    return new TDistribution(degreesOfFreedom())
        .inverseCumulativeProbability((1 + confidence) / 2);
  }

  // ------------------------------------------------------------------------------ the results

  /** The new model, which is loaded. */
  IExpr calibratedModel() {
    if (calibrated == null) {
      SystemModelRegistry registry = SystemModelRegistry.of(engine);
      SystemModel changed = SystemModelEditor.change(model,
          F.List(F.Rule(F.stringx("ParameterValues"), rules(best))));
      boolean isLoaded = system.isString() || system.isAST(S.SystemModel);
      if (!modelName.equals(S.None) || !isLoaded) {
        SystemModel.Parts parts = new SystemModel.Parts(changed);
        parts.name = modelName.isString() ? modelName.toString() : registry.generateName();
        changed = parts.build();
      }
      registry.put(changed);
      calibrated = SystemModelProperties.reference(changed);
    }
    return calibrated;
  }

  private IExpr calibrated = null;

  private final Map<String, Supplier<IExpr>> properties = new LinkedHashMap<>();

  private void properties() {
    properties.put("CalibratedDataResponse", () -> byVariable(data, values(simulation, data)));
    properties.put("CalibratedModel", this::calibratedModel);
    properties.put("CalibratedModelName", () -> calibratedModel().first());
    properties.put("CalibratedParameters", () -> F.mapRange(0, best.length,
        k -> F.Rule(parameters.get(k), F.num(best[k]))));
    properties.put("CalibratedSimulationData", () -> simulation);
    properties.put("CalibratedValidationDataResponse",
        () -> validated(() -> byVariable(validation, values(simulation, validation))));
    properties.put("CalibrationData", () -> points(data));
    properties.put("CalibrationDataResiduals", () -> byVariable(data, residualsOf(data)));
    properties.put("CalibrationDataResponse", () -> byVariable(data, measured(data)));
    properties.put("CalibrationParameterConstraints", () -> givenConstraints);
    properties.put("CalibrationVariables", () -> F.mapRange(0, data.size(),
        i -> data.get(i).variable));
    properties.put("CorrelationMatrix", () -> estimated(this::correlations));
    properties.put("InitialCalibrationParameters", () -> F.mapRange(0, start.length,
        k -> F.Rule(parameters.get(k), F.num(start[k]))));
    properties.put("InputModel", () -> system.isString() ? SystemModelProperties.reference(model)
        : system);
    properties.put("InputModelName", () -> F.stringx(model.name()));
    properties.put("MSE", () -> byVariable(this::meanSquare));
    properties.put("MeanPredictionBands", () -> estimated(() -> bands(false)));
    properties.put("MeanPredictionBandsPlot", () -> estimated(() -> bandsPlot(false)));
    properties.put("MeanPredictionConfidence", () -> estimated(() -> predictions(false)));
    properties.put("ParameterConfidence", () -> estimated(this::parameterConfidence));
    properties.put("RMSE", () -> byVariable(s -> Math.sqrt(meanSquare(s))));
    properties.put("RRMSE", () -> byVariable(s -> Math.sqrt(
        meanSquare(s) / (squares(s.values) / s.values.length))));
    properties.put("SimulationInterval", () -> interval);
    properties.put("SinglePredictionBands", () -> estimated(() -> bands(true)));
    properties.put("SinglePredictionBandsPlot", () -> estimated(() -> bandsPlot(true)));
    properties.put("SinglePredictionConfidence", () -> estimated(() -> predictions(true)));
    properties.put("StandardizedResiduals", () -> estimated(this::standardized));
    properties.put("ValidationData", () -> validated(() -> points(validation)));
    properties.put("ValidationDataResiduals",
        () -> validated(() -> byVariable(validation, residualsOf(validation))));
    properties.put("ValidationDataResponse",
        () -> validated(() -> byVariable(validation, measured(validation))));
    properties.put("Properties", () -> {
      IASTAppendable list = F.ListAlloc();
      properties.keySet().stream().sorted().forEach(name -> list.append(F.stringx(name)));
      return list;
    });
  }

  /** @return {@link F#NIL} if there is no such property */
  @AllowNIL
  IExpr property(String name) {
    if (properties.isEmpty()) {
      properties();
    }
    Supplier<IExpr> property = properties.get(name);
    return property == null ? F.NIL : property.get();
  }

  private IExpr estimated(Supplier<IExpr> value) {
    return covariance == null ? F.Missing("NotAvailable") : value.get();
  }

  private IExpr validated(Supplier<IExpr> value) {
    return validation.isEmpty() ? F.Missing("NotAvailable") : value.get();
  }

  private static IExpr association(List<Series> list,
      java.util.function.IntFunction<IExpr> value) {
    return F.assoc(F.mapRange(0, list.size(),
        i -> F.Rule(list.get(i).variable, value.apply(i))));
  }

  /** The numbers for all points, as a list for each variable. */
  private static IExpr byVariable(List<Series> list, double[] values) {
    int[] first = new int[list.size() + 1];
    for (int i = 0; i < list.size(); i++) {
      first[i + 1] = first[i] + list.get(i).times.length;
    }
    return association(list, i -> F.mapRange(first[i], first[i + 1], j -> F.num(values[j])));
  }

  private IExpr byVariable(java.util.function.ToDoubleFunction<Series> value) {
    return association(data, i -> F.num(value.applyAsDouble(data.get(i))));
  }

  private static IExpr points(List<Series> list) {
    return association(list, i -> points(list.get(i)));
  }

  private static IAST points(Series s) {
    return F.mapRange(0, s.times.length, j -> F.List(F.num(s.times[j]), F.num(s.values[j])));
  }

  private double[] residualsOf(List<Series> list) {
    double[] values = values(simulation, list);
    double[] measured = measured(list);
    double[] result = new double[values.length];
    Arrays.setAll(result, i -> measured[i] - values[i]);
    return result;
  }

  private double meanSquare(Series s) {
    return squares(residualsOf(List.of(s))) / s.times.length;
  }

  private IExpr correlations() {
    int n = best.length;
    return F.mapRange(0, n, a -> F.mapRange(0, n, b -> F.num(a == b ? 1.0
        : isKnown[a] || isKnown[b] ? 0.0 : covariance.getEntry(a, b)
            / Math.sqrt(covariance.getEntry(a, a) * covariance.getEntry(b, b)))));
  }

  private IExpr parameterConfidence() {
    return F.assoc(F.mapRange(0, best.length, k -> {
      double error = Math.sqrt(covariance.getEntry(k, k));
      return F.Rule(parameters.get(k), F.assoc(F.List( //
          F.Rule(F.stringx("Estimate"), F.num(best[k])),
          F.Rule(F.stringx("StandardError"), F.num(error)),
          F.Rule(F.stringx("ConfidenceInterval"), F.List(F.num(best[k] - factor() * error),
              F.num(best[k] + factor() * error))))));
    }));
  }

  /** The variance of the value of the model at a point of the data. */
  private double variance(double[] slope) {
    double[] product = covariance.preMultiply(slope);
    double sum = 0.0;
    for (int i = 0; i < slope.length; i++) {
      sum += product[i] * slope[i];
    }
    return Math.max(0.0, sum);
  }

  private IExpr standardized() {
    double[] r = residualsOf(data);
    double[] w = pointWeights();
    double[] result = new double[r.length];
    for (int i = 0; i < r.length; i++) {
      double v = errorVariance / w[i] - variance(slopes[i]);
      result[i] = v > 0 ? r[i] / Math.sqrt(v) : 0.0;
    }
    return byVariable(data, result);
  }

  /** <code>{measured, predicted, standard error, {from, to}}</code> for each point. */
  private IExpr predictions(boolean isSingle) {
    double[] measured = measured(data);
    double[] values = values(simulation, data);
    double[] w = pointWeights();
    int[] first = {0};
    return association(data, s -> {
      int offset = first[0];
      first[0] += data.get(s).times.length;
      return F.mapRange(offset, first[0], i -> {
        double error =
            Math.sqrt(variance(slopes[i]) + (isSingle ? errorVariance / w[i] : 0.0));
        return F.List(F.num(measured[i]), F.num(values[i]), F.num(error),
            F.List(F.num(values[i] - factor() * error), F.num(values[i] + factor() * error)));
      });
    });
  }

  private SimulationDataExpr[][] neighbours = null;

  /**
   * The lower and upper limit of the predictions as a function of the time, for each variable.
   *
   * @param isSingle for a single measurement, otherwise for the mean of many
   */
  private IExpr bands(boolean isSingle) {
    int n = best.length;
    if (neighbours == null) {
      neighbours = new SimulationDataExpr[n][2];
      for (int k = 0; k < n; k++) {
        double[] h = changes(best, k);
        neighbours[k][0] = h[0] == 0 ? simulation : simulate(moved(best, k, -h[0]));
        neighbours[k][1] = h[1] == 0 ? simulation : simulate(moved(best, k, h[1]));
      }
    }
    return association(data, s -> {
      IExpr variable = data.get(s).variable;
      IExpr t = FlatModel.newSymbol("t");
      IASTAppendable slope = F.ListAlloc(n);
      for (int k = 0; k < n; k++) {
        double[] h = changes(best, k);
        if (isKnown[k]) {
          slope.append(F.CD0);
          continue;
        }
        slope.append(F.Divide(F.Subtract(F.unaryAST1(neighbours[k][1].value(variable, engine), t),
            F.unaryAST1(neighbours[k][0].value(variable, engine), t)), F.num(h[0] + h[1])));
      }
      IASTAppendable sum = F.PlusAlloc(n * n + 1);
      sum.append(F.num(isSingle ? errorVariance / weights[s] : 0.0));
      for (int a = 0; a < n; a++) {
        for (int b = 0; b < n; b++) {
          sum.append(F.Times(F.num(covariance.getEntry(a, b)), slope.get(a + 1), slope.get(b + 1)));
        }
      }
      IExpr center = F.unaryAST1(simulation.value(variable, engine), t);
      IExpr width = F.Times(F.num(factor()), F.Sqrt(F.Max(F.CD0, sum)));
      return F.Function(F.List(t),
          F.List(F.Subtract(center, width), F.Plus(center, width)));
    });
  }

  private IExpr bandsPlot(boolean isSingle) {
    IAST bands = (IAST) bands(isSingle).normal(false);
    return association(data, s -> {
      Series series = data.get(s);
      IExpr t = FlatModel.newSymbol("t");
      IExpr function = simulation.value(series.variable, engine);
      IExpr band = bands.get(s + 1).second();
      IAST curves = F.List(F.unaryAST1(function, t), //
          F.Part(F.unaryAST1(band, t), F.C1), F.Part(F.unaryAST1(band, t), F.C2));
      IExpr range = F.List(t, interval.first(), interval.second());
      IASTAppendable plot = F.ast(S.Plot);
      plot.append(curves);
      plot.append(range);
      plot.append(F.Rule(S.Filling, F.List(F.Rule(F.C2, F.List(F.C3)))));
      plot.append(F.Rule(S.PlotLabel, F.stringx(series.variable.toString())));
      plot.append(F.Rule(S.PlotRange, S.All));
      return engine.evaluate(F.binaryAST2(S.Show, plot, F.unaryAST1(S.ListPlot, points(series))));
    });
  }
}
