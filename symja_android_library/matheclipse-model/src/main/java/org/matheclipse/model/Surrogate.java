package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.QRDecomposition;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * Finds a fast approximation of a model. At each of many times an output is a polynomial of the
 * uncertain parameters, which fits the values in simulations with samples of the parameters best.
 * A part of the simulations isn't used for the fit; the degree of the polynomials is the one with
 * the smallest error there. The times are chosen so that the outputs can be interpolated.
 */
final class Surrogate {

  /** The number of intervals between the first times. */
  private static final int STEPS = 200;

  /** The most times. */
  private static final int MAX_TIMES = 4000;

  /** The error of the interpolation, relative to the size of an output, for which more times help. */
  private static final double TOLERANCE = 1.0e-5;

  /** The smallest interval between two times, relative to the range: an output may jump. */
  private static final double MIN_STEP = 1.0e-5;

  private static final int MAX_DEGREE = 12;

  /** The most polynomials. */
  private static final int MAX_TERMS = 60;

  private final EvalEngine engine;
  private final Sampling sampling;
  private IExpr outputs = F.NIL;
  private double reserved = 0.2;
  private int subsets = 1;

  /** One simulation. */
  private static final class Run {
    final double[] parameters;
    /** The outputs as functions of the time. */
    final DoubleUnaryOperator[] functions;
    /** The times of the steps of the simulation. */
    final double[] steps;
    /** The values of each output at the times of the surrogate. */
    double[][] values;

    Run(double[] parameters, DoubleUnaryOperator[] functions, double[] steps) {
      this.parameters = parameters;
      this.functions = functions;
      this.steps = steps;
    }
  }

  Surrogate(IExpr specification, IExpr validationSet, Sampling sampling, EvalEngine engine) {
    this.engine = engine;
    this.sampling = sampling;
    SystemModelBuilder.forEachRule(specification, (key, value) -> {
      if (key.toString().equals("Outputs")) {
        outputs = value.makeList();
      } else {
        sampling.specify(key, value);
      }
    });
    if (!validationSet.equals(S.Automatic)) {
      IExpr part = validationSet;
      if (validationSet.isList2()) {
        subsets = Sampling.positive(validationSet.first());
        part = validationSet.second();
      }
      reserved = part.isAST(S.Scaled, 2) && part.first().isRealResult() ? part.first().evalf()
          : Double.NaN;
      if (!(reserved > 0 && reserved < 1)) {
        throw new ArgumentTypeException("not a validation set: " + validationSet);
      }
    }
  }

  SurrogateDataExpr train(IExpr system) {
    if (!sampling.isUncertain()) {
      throw new ArgumentTypeException("no parameter with a range of values");
    }
    if (sampling.hasUncertainInput()) {
      throw new ArgumentTypeException("an uncertain input isn't supported by a surrogate");
    }
    List<Run> runs = new ArrayList<>();
    IASTAppendable keys = F.ListAlloc();
    IExpr[] names = {F.NIL, F.NIL};
    double[][] range = new double[1][];
    sampling.includeEnds();
    sampling.forEach(system, outputs, (simulation, configuration) -> {
      double from = simulation.interval().arg1().evalf();
      double to = simulation.interval().arg2().evalf();
      if (range[0] == null) {
        names[0] = outputs.isPresent() ? names(simulation, (IAST) outputs) : simulation.plottedNames();
        names[1] = simulation.apply(F.unaryAST1(simulation, F.stringx("ModelName")), engine);
        range[0] = new double[] {from, to};
        keys(simulation, keys);
      }
      if (to != range[0][1]) {
        throw new ArgumentTypeException("the simulations end at different times");
      }
      List<Double> parameters = new ArrayList<>();
      configuration.forEach(rule -> rule.second().makeList().forEach(v -> {
        IExpr value = engine.evalN(v);
        if (!value.isReal()) {
          throw new ArgumentTypeException("not a real number: " + v);
        }
        parameters.add(value.evalf());
      }));
      DoubleUnaryOperator[] functions = new DoubleUnaryOperator[names[0].argSize()];
      Arrays.setAll(functions, o -> Measurements
          .values(simulation.value(((IAST) names[0]).get(o + 1), engine), engine));
      double[] steps = simulation.samples().stream().mapToDouble(IExpr::evalf)
          .filter(t -> t > from && t < to).toArray();
      runs.add(new Run(parameters.stream().mapToDouble(Double::doubleValue).toArray(), functions,
          steps));
    });
    double[] times = times(range[0][0], range[0][1], runs);
    for (Run run : runs) {
      engine.checkTimeLimit();
      run.values = new double[run.functions.length][];
      for (int o = 0; o < run.values.length; o++) {
        run.values[o] = Arrays.stream(times).map(run.functions[o]).toArray();
        if (Arrays.stream(run.values[o]).anyMatch(x -> !Double.isFinite(x))) {
          throw new ArgumentTypeException(
              "not a real function of the time: " + ((IAST) names[0]).get(o + 1));
        }
      }
    }
    return fit((IStringX) names[1], (IAST) names[0], keys, times, runs);
  }

  /** The full names of the outputs. */
  private IAST names(SimulationDataExpr simulation, IAST outputs) {
    IAST all = (IAST) simulation.apply(F.unaryAST1(simulation, F.stringx("VariableNames")), engine);
    java.util.Set<String> names = new java.util.LinkedHashSet<>();
    all.forEach(x -> names.add(x.toString()));
    return outputs.map(x -> {
      String name = Simulation.nameOf(x, names, engine);
      if (name == null) {
        throw new ArgumentTypeException("not a variable of the model: " + x);
      }
      return F.stringx(name);
    });
  }

  /**
   * The times at which the values are stored: intervals in which the interpolation isn't good enough
   * are halved. This is checked for the simulations with the smallest and largest values of each
   * parameter.
   */
  private double[] times(double from, double to, List<Run> runs) {
    double[] times = new double[STEPS + 1];
    Arrays.setAll(times, i -> i == STEPS ? to : from + i * (to - from) / STEPS);
    Set<Run> extremes = new LinkedHashSet<>();
    for (int k = 0; k < runs.get(0).parameters.length; k++) {
      int index = k;
      Comparator<Run> order = Comparator.comparingDouble(r -> r.parameters[index]);
      extremes.add(Collections.min(runs, order));
      extremes.add(Collections.max(runs, order));
    }
    while (times.length < MAX_TIMES) {
      double[] errors = new double[times.length - 1];
      for (Run run : extremes) {
        for (DoubleUnaryOperator f : run.functions) {
          engine.checkTimeLimit();
          interpolationErrors(times, f, run.steps, errors);
        }
      }
      double[] current = times;
      double[] added = IntStream.range(0, errors.length)
          .filter(i -> errors[i] > TOLERANCE && current[i + 1] - current[i] > MIN_STEP * (to - from))
          .boxed().sorted(Comparator.comparingDouble(i -> -errors[i]))
          .limit(MAX_TIMES - times.length).mapToDouble(i -> middle(current, i)).toArray();
      if (added.length == 0) {
        break;
      }
      times = DoubleStream.concat(Arrays.stream(times), Arrays.stream(added)).sorted().toArray();
    }
    return times;
  }

  private static double middle(double[] times, int i) {
    return (times[i] + times[i + 1]) / 2;
  }

  /** The function between the times, as {@link SurrogateDataExpr} interpolates it. */
  private static DoubleUnaryOperator interpolation(double[] times, double[] values) {
    double[][] rows = new double[times.length][];
    Arrays.setAll(rows, i -> new double[] {times[i], values[i]});
    return new TableSignal(Smoothness.ContinuousDerivative, rows).function(0);
  }

  /** Enter the larger errors in the middle of each interval and at the steps of the simulation. */
  private static void interpolationErrors(double[] times, DoubleUnaryOperator f, double[] steps,
      double[] errors) {
    double[] values = Arrays.stream(times).map(f).toArray();
    double size = Arrays.stream(values).map(Math::abs).max().getAsDouble();
    if (size == 0) {
      size = 1.0;
    }
    DoubleUnaryOperator g = interpolation(times, values);
    for (int i = 0; i < errors.length; i++) {
      double t = middle(times, i);
      errors[i] =
          Math.max(errors[i], Math.abs(f.applyAsDouble(t) - g.applyAsDouble(t)) / size);
    }
    for (double t : steps) {
      int found = Arrays.binarySearch(times, t);
      if (found < 0) {
        int i = -found - 2;
        errors[i] =
            Math.max(errors[i], Math.abs(f.applyAsDouble(t) - g.applyAsDouble(t)) / size);
      }
    }
  }

  /** The pairs <code>{kind, name}</code> of the parameters with their full names. */
  private void keys(SimulationDataExpr simulation, IASTAppendable keys) {
    java.util.Set<String> parameters = new java.util.LinkedHashSet<>();
    simulation.parameters().forEach(r -> parameters.add(r.first().toString()));
    java.util.Set<String> variables = new java.util.LinkedHashSet<>();
    ((IAST) simulation.apply(F.unaryAST1(simulation, F.stringx("StateVariables")), engine))
        .forEach(x -> variables.add(x.toString()));
    sampling.forEachUncertain((kind, name) -> {
      String found =
          Simulation.nameOf(name, kind.equals("ParameterValues") ? parameters : variables, engine);
      if (found == null) {
        throw new ArgumentTypeException("not a parameter or state of the model: " + name);
      }
      keys.append(F.List(F.stringx(kind), F.stringx(found)));
    });
  }

  // ----------------------------------------------------------------------------------- the fit

  private SurrogateDataExpr fit(IStringX model, IAST names, IAST keys, double[] times,
      List<Run> runs) {
    int d = keys.argSize();
    double[] min = new double[d];
    double[] max = new double[d];
    Arrays.fill(min, Double.POSITIVE_INFINITY);
    Arrays.fill(max, Double.NEGATIVE_INFINITY);
    for (Run run : runs) {
      for (int k = 0; k < d; k++) {
        min[k] = Math.min(min[k], run.parameters[k]);
        max[k] = Math.max(max[k], run.parameters[k]);
      }
    }
    IAST ranges = F.mapRange(0, d, k -> {
      if (!(min[k] < max[k])) {
        throw new ArgumentTypeException("only one value of " + keys.get(k + 1).second());
      }
      return F.List(keys.get(k + 1).first(), keys.get(k + 1).second(), F.num(min[k]),
          F.num(max[k]));
    });
    for (Run run : runs) {
      for (int k = 0; k < d; k++) {
        run.parameters[k] = (2 * run.parameters[k] - min[k] - max[k]) / (max[k] - min[k]);
      }
    }
    int count = runs.size();
    int validated = Math.max(1, (int) Math.round(reserved * count));
    if (count - validated < d + 1) {
      throw new ArgumentTypeException("not enough simulations: " + count);
    }
    // the validation sets are chosen once, so that all degrees are compared with the same ones
    List<List<Run>> shuffled = new ArrayList<>();
    for (int i = 0; i < subsets; i++) {
      IAST order = (IAST) engine
          .evaluate(F.unaryAST1(S.RandomSample, F.Range(F.C1, F.ZZ(count)))).normal(false);
      List<Run> list = new ArrayList<>();
      order.forEach(j -> list.add(runs.get(j.toIntDefault() - 1)));
      shuffled.add(list);
    }
    int[][] best = null;
    double error = Double.POSITIVE_INFINITY;
    for (int degree = 0; degree <= MAX_DEGREE; degree++) {
      int[][] degrees = degrees(d, degree);
      if (degrees.length > MAX_TERMS || 2 * degrees.length > count - validated && degree > 1) {
        break;
      }
      double[][] found = new double[3][names.argSize()];
      boolean isPossible = true;
      for (List<Run> list : shuffled) {
        engine.checkTimeLimit();
        RealMatrix[] fit = coefficients(list.subList(validated, count), degrees, names.argSize());
        if (fit == null) {
          isPossible = false;
          break;
        }
        add(found, fit, list.subList(0, validated), degrees, times, false);
      }
      if (isPossible && sum(found[2]) < error) {
        best = degrees;
        error = sum(found[2]);
      }
    }
    if (best == null) {
      throw new ArgumentTypeException("the simulations have too few different values");
    }
    double[][] errors = new double[3][names.argSize()];
    for (List<Run> list : shuffled) {
      add(errors, coefficients(list.subList(validated, count), best, names.argSize()),
          list.subList(0, validated), best, times, true);
    }
    // the final fit uses all simulations
    RealMatrix[] fit = coefficients(runs, best, names.argSize());
    IASTAppendable coefficients = F.ListAlloc();
    for (RealMatrix matrix : fit) {
      coefficients.append(F.mapRange(0, matrix.getRowDimension(),
          i -> F.mapRange(0, matrix.getColumnDimension(), j -> F.num(matrix.getEntry(i, j)))));
    }
    final int[][] degrees = best;
    final double[][] measured = errors;
    return new SurrogateDataExpr(model, names, ranges,
        F.mapRange(0, degrees.length, i -> F.mapRange(0, d, k -> F.ZZ(degrees[i][k]))),
        F.mapRange(0, times.length, j -> F.num(times[j])), coefficients,
        F.mapRange(0, 3, e -> F.mapRange(0, measured[e].length, o -> F.num(measured[e][o]))));
  }

  private static double sum(double[] values) {
    return Arrays.stream(values).sum();
  }

  /** The degrees of the products of polynomials whose sum isn't greater than the given one. */
  private static int[][] degrees(int d, int total) {
    List<int[]> result = new ArrayList<>();
    degrees(new int[d], 0, total, result);
    return result.toArray(new int[0][]);
  }

  private static void degrees(int[] current, int k, int rest, List<int[]> result) {
    if (result.size() > MAX_TERMS) {
      return;
    }
    if (k == current.length) {
      result.add(current.clone());
      return;
    }
    for (int i = 0; i <= rest; i++) {
      current[k] = i;
      degrees(current, k + 1, rest - i, result);
    }
    current[k] = 0;
  }

  /** The products of Chebyshev polynomials with the given degrees. */
  static double[] basis(double[] x, int[][] degrees) {
    double[] result = new double[degrees.length];
    for (int i = 0; i < degrees.length; i++) {
      double product = 1.0;
      for (int k = 0; k < x.length; k++) {
        double before = 1.0;
        double value = degrees[i][k] == 0 ? 1.0 : x[k];
        for (int n = 1; n < degrees[i][k]; n++) {
          double next = 2 * x[k] * value - before;
          before = value;
          value = next;
        }
        product *= value;
      }
      result[i] = product;
    }
    return result;
  }

  /**
   * The coefficients of the best fit for each output: a row for each polynomial, a column for each
   * time. <code>null</code> if the values of the parameters don't determine them.
   */
  @SuppressWarnings("ReturnNull")
  private static RealMatrix[] coefficients(List<Run> runs, int[][] degrees, int outputs) {
    double[][] matrix = new double[runs.size()][];
    for (int i = 0; i < matrix.length; i++) {
      matrix[i] = basis(runs.get(i).parameters, degrees);
    }
    RealMatrix a = new Array2DRowRealMatrix(matrix, false);
    if (new SingularValueDecomposition(a).getInverseConditionNumber() < 1.0e-8) {
      return null;
    }
    QRDecomposition qr = new QRDecomposition(a);
    RealMatrix[] result = new RealMatrix[outputs];
    for (int o = 0; o < outputs; o++) {
      double[][] values = new double[matrix.length][];
      for (int i = 0; i < matrix.length; i++) {
        values[i] = runs.get(i).values[o];
      }
      result[o] = qr.getSolver().solve(new Array2DRowRealMatrix(values, false));
    }
    return result;
  }

  /**
   * Add the errors for some simulations: the largest one, and the root mean squares over the time.
   *
   * @param hasMiddles whether the errors in the middle between the times count too, which contain
   *        the ones of the interpolation
   */
  private void add(double[][] errors, RealMatrix[] fit, List<Run> runs, int[][] degrees,
      double[] times, boolean hasMiddles) {
    int last = times.length - 1;
    for (int o = 0; o < fit.length; o++) {
      double squares = 0.0;
      double size = 0.0;
      for (Run run : runs) {
        engine.checkTimeLimit();
        double[] predicted = fit[o].preMultiply(basis(run.parameters, degrees));
        for (int j = 0; j <= last; j++) {
          double y = run.values[o][j];
          double error = Math.abs(y - predicted[j]);
          errors[0][o] = Math.max(errors[0][o], error);
          // the trapezoidal rule, or Simpson's rule together with the middles
          double weight = (times[Math.min(last, j + 1)] - times[Math.max(0, j - 1)])
              / (hasMiddles ? 6 : 2);
          squares += weight * error * error;
          size += weight * y * y;
        }
        if (hasMiddles) {
          DoubleUnaryOperator surrogate = interpolation(times, predicted);
          for (int j = 0; j < last; j++) {
            double t = middle(times, j);
            double y = run.functions[o].applyAsDouble(t);
            double error = Math.abs(y - surrogate.applyAsDouble(t));
            errors[0][o] = Math.max(errors[0][o], error);
            double weight = 4 * (times[j + 1] - times[j]) / 6;
            squares += weight * error * error;
            size += weight * y * y;
          }
        }
      }
      errors[1][o] +=
          Math.sqrt(squares / (runs.size() * (times[last] - times[0]))) / subsets;
      errors[2][o] += (size == 0 ? 0.0 : Math.sqrt(squares / size)) / subsets;
    }
  }
}
