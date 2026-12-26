package org.matheclipse.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * The simulations of a system some of whose parameters, initial values and inputs are uncertain:
 * each one uses other samples of them.
 */
final class Sampling {

  /** The number of simulations with random values, if none is given. */
  private static final int DEFAULT_COUNT = 200;

  /** The most combinations of lists which are all simulated. */
  private static final int MAX_COMBINATIONS = 100_000;

  /** The number of steps of a random input, if no sampling period is given. */
  private static final int PROCESS_STEPS = 100;

  private static final int MAX_PROCESS_STEPS = 10_000;

  /** The random processes whose paths jump, and stay constant between the jumps. */
  private static final Set<String> JUMPING = Set.of("PoissonProcess", "CompoundPoissonProcess",
      "InhomogeneousPoissonProcess", "RenewalProcess", "CompoundRenewalProcess",
      "TelegraphProcess", "QueueingProcess", "QueueingNetworkProcess", "ContinuousMarkovProcess");

  /** The random processes with a value for each of the numbers 0, 1, 2, ... */
  private static final Set<String> DISCRETE = Set.of("DiscreteMarkovProcess", "RandomWalkProcess",
      "BinomialProcess", "BernoulliProcess");

  /** An uncertain value: <code>keys</code> is one name or a list of them. */
  private static final class Uncertain {
    final String kind;
    final IExpr keys;
    /** The values which are all of the possible ones, or <code>null</code>. */
    final IAST choices;
    final IExpr distribution;
    /** Whether the distribution is a random process. */
    final boolean isProcess;

    Uncertain(String kind, IExpr keys, IAST choices, IExpr distribution,
        boolean isProcess) {
      this.kind = kind;
      this.keys = keys;
      this.choices = choices;
      this.distribution = distribution;
      this.isProcess = isProcess;
    }
  }

  private final EvalEngine engine;
  private final IExpr method;
  private final IExpr period;

  /** The certain values by their kind, such as <code>"ParameterValues"</code>. */
  private final Map<String, IASTAppendable> certain = new LinkedHashMap<>();
  private final List<Uncertain> uncertain = new ArrayList<>();
  private IExpr interval = F.NIL;
  /** The number of simulations, <code>0</code> if none is given. */
  private int count = 0;
  /** Whether the ends of the range of a random value are among its samples. */
  private boolean hasEnds = false;

  /**
   * @param method the method of the simulations
   * @param period the time between the samples of a random input, or <code>Automatic</code>
   */
  Sampling(IExpr method, IExpr period, EvalEngine engine) {
    this.method = method;
    this.period = period;
    this.engine = engine;
    if (!period.equals(S.Automatic) && !(period.isRealResult() && period.evalf() > 0)) {
      throw new ArgumentTypeException("not a sampling period: " + period);
    }
  }

  // ------------------------------------------------------------------- the specification

  void specify(IExpr key, IExpr value) {
    String kind = key.toString();
    switch (kind) {
      case "ParameterValues", "InitialValues", "Inputs" -> SystemModelBuilder.forEachRule(value,
          (name, x) -> specify(kind, name, x));
      case "SimulationInterval" -> interval = interval(value);
      case "SimulationCount" -> count = positive(value);
      default -> throw new ArgumentTypeException("unknown specification: " + key);
    }
  }

  /** The range <code>{tmin, tmax}</code> of a time or a range. */
  static IAST interval(IExpr value) {
    if (!SimulationFunctions.isRange(value)) {
      throw new ArgumentTypeException("not a range of time: " + value);
    }
    IAST range = value.isList() ? (IAST) value : F.List(F.C0, value);
    if (!(range.arg1().evalf() < range.arg2().evalf())) {
      throw new ArgumentTypeException("not a range of time: " + range);
    }
    return range;
  }

  /**
   * The ends of the range of each random value are used as samples too, if they are finite. The
   * number of the samples stays the same.
   */
  void includeEnds() {
    hasEnds = true;
  }

  static int positive(IExpr value) {
    int n = value.toIntDefault();
    if (n < 1) {
      throw new ArgumentTypeException("not a positive number: " + value);
    }
    return n;
  }

  /** The range of time, {@link F#NIL} if none is given. */
  @AllowNIL
  IExpr interval() {
    return interval;
  }

  boolean hasValues() {
    return !certain.isEmpty() || !uncertain.isEmpty();
  }

  boolean isUncertain() {
    return !uncertain.isEmpty();
  }

  /** Whether an input is uncertain, and not only numbers. */
  boolean hasUncertainInput() {
    return uncertain.stream().anyMatch(u -> u.kind.equals("Inputs"));
  }

  /** Calls the consumer with the kind and the name of each uncertain value, in their order. */
  void forEachUncertain(BiConsumer<String, IExpr> consumer) {
    uncertain.forEach(u -> u.keys.makeList().forEach(name -> consumer.accept(u.kind, name)));
  }

  private void specify(String kind, IExpr name, IExpr value) {
    if (value.isEmptyList()) {
      throw new ArgumentTypeException("no values of " + name);
    }
    if (kind.equals("Inputs")) {
      boolean isProcess = value.isAST() && value.head().toString().endsWith("Process");
      if (isProcess) {
        uncertain.add(new Uncertain(kind, name, null, value, true));
      } else if (isDistribution(value)) {
        throw new ArgumentTypeException(
            "an input is a function of the time or a random process: " + value);
      } else if (value.isList()) {
        uncertain.add(new Uncertain(kind, name,
            name.isList() ? ((IAST) value).map(f -> components(f, (IAST) name)) : (IAST) value,
            F.NIL, false));
      } else if (name.isList()) {
        IAST functions = components(value, (IAST) name);
        for (int i = 1; i <= name.argSize(); i++) {
          addCertain(kind, ((IAST) name).get(i), functions.get(i));
        }
      } else {
        addCertain(kind, name, value);
      }
      return;
    }
    IExpr distribution = distribution(value);
    if (distribution.isPresent()) {
      uncertain.add(new Uncertain(kind, name, null, distribution, false));
    } else if (value.isList()) {
      uncertain.add(new Uncertain(kind, name, (IAST) value, F.NIL, false));
    } else if (name.isList()) {
      // a region for several values
      uncertain.add(new Uncertain(kind, name, null, value, false));
    } else {
      addCertain(kind, name, value);
    }
  }

  private void addCertain(String kind, IExpr name, IExpr value) {
    certain.computeIfAbsent(kind, k -> F.ListAlloc()).append(F.Rule(name, value));
  }

  /** The functions for several inputs, which one function gives as a list. */
  private IAST components(IExpr function, IAST names) {
    IExpr t = FlatModel.newSymbol("t");
    IExpr values = engine.evaluate(F.unaryAST1(function, t));
    if (!values.isList() || values.argSize() != names.argSize()) {
      throw new ArgumentTypeException("not a function with a value for each of " + names);
    }
    return ((IAST) values).map(x -> F.Function(F.List(t), x));
  }

  private boolean isDistribution(IExpr value) {
    return engine.evaluate(F.unaryAST1(S.DistributionParameterQ, value)).isTrue();
  }

  /** The distribution of an uncertain value, {@link F#NIL} if it isn't given by one. */
  private IExpr distribution(IExpr value) {
    if (value.isAST(S.Interval)) {
      if (!value.isAST1() || !value.first().isList2()) {
        throw new ArgumentTypeException("not a single interval: " + value);
      }
      return F.UniformDistribution(value.first());
    }
    if (value.isAST(S.CenteredInterval, 3)) {
      IExpr center = value.first();
      IExpr radius = value.second();
      return F.UniformDistribution(engine
          .evaluate(F.List(F.Subtract(center, radius), F.Plus(center, radius))));
    }
    if (value.isAST(S.Around, 3) && value.second().isRealResult()) {
      return F.NormalDistribution(value.first(), value.second());
    }
    return isDistribution(value) ? value : F.NIL;
  }

  /**
   * The combinations of the uncertain values to simulate, in the order of {@link #uncertain}: all
   * of them if there are only lists, unless a smaller number of simulations is given.
   */
  private List<IExpr[]> configurations(double[] range) {
    if (uncertain.stream().allMatch(u -> u.choices != null)) {
      double all = 1.0;
      for (Uncertain u : uncertain) {
        all *= u.choices.argSize();
      }
      if (count == 0 && all > MAX_COMBINATIONS) {
        throw new ArgumentTypeException("the lists have more than " + MAX_COMBINATIONS
            + " combinations; \"SimulationCount\" chooses some of them");
      }
      if (count == 0 || all <= count) {
        List<IExpr[]> result = new ArrayList<>();
        for (long i = 0; i < (long) all; i++) {
          result.add(combination(i));
        }
        return result;
      }
      return someCombinations(all);
    }
    int n = uncertain.size();
    int size = count == 0 ? DEFAULT_COUNT : count;
    IAST[] samples = new IAST[n];
    for (int j = 0; j < n; j++) {
      Uncertain u = uncertain.get(j);
      if (u.isProcess) {
        samples[j] = paths(u, size, range);
        continue;
      }
      IExpr number = F.ZZ(size);
      IExpr sample = engine.evaluate(u.choices != null
          // each value is used equally often, as far as possible
          ? F.unaryAST1(S.RandomSample,
              F.mapRange(0, size, i -> u.choices.get(i % u.choices.argSize() + 1)))
          : isDistribution(u.distribution)
              ? F.binaryAST2(S.RandomVariate, u.distribution, number)
              : F.binaryAST2(S.RandomPoint, u.distribution, number));
      if (!sample.isList() || sample.argSize() != size) {
        throw new ArgumentTypeException("no samples of " + u.distribution);
      }
      samples[j] = (IAST) sample.normal(false);
      if (hasEnds && u.choices == null && !u.keys.isList()) {
        samples[j] = withEnds(samples[j], u.distribution);
      }
    }
    List<IExpr[]> result = new ArrayList<>();
    for (int i = 1; i <= size; i++) {
      IExpr[] values = new IExpr[n];
      for (int j = 0; j < n; j++) {
        values[j] = samples[j].get(i);
      }
      result.add(values);
    }
    return result;
  }

  /** The samples, where the ends of the distribution replace the smallest and the largest one. */
  private IAST withEnds(IAST samples, IExpr distribution) {
    IExpr min = engine.evalN(F.Quantile(distribution, F.C0));
    IExpr max = engine.evalN(F.Quantile(distribution, F.C1));
    if (samples.argSize() < 2 || !min.isReal() || !max.isReal()) {
      return samples;
    }
    int smallest = 1;
    int largest = 1;
    for (int i = 2; i < samples.size(); i++) {
      double x = samples.get(i).evalf();
      smallest = x < samples.get(smallest).evalf() ? i : smallest;
      // of equal values the last one, so that the two positions differ
      largest = x >= samples.get(largest).evalf() ? i : largest;
    }
    return samples.setAtCopy(smallest, min).setAtCopy(largest, max);
  }

  /** The combination of the values of the lists with a number from <code>0</code> on. */
  private IExpr[] combination(long number) {
    IExpr[] values = new IExpr[uncertain.size()];
    long rest = number;
    for (int j = values.length - 1; j >= 0; j--) {
      IAST choices = uncertain.get(j).choices;
      values[j] = choices.get((int) (rest % choices.argSize()) + 1);
      rest /= choices.argSize();
    }
    return values;
  }

  /**
   * As many different combinations as simulations are asked for, which are fewer than there are.
   */
  private List<IExpr[]> someCombinations(double all) {
    if (all > Long.MAX_VALUE / 2) {
      throw new ArgumentTypeException("too many combinations of the values");
    }
    Set<Long> numbers = new LinkedHashSet<>();
    if (all <= 4.0 * count) {
      IExpr sample = engine.evaluate(F.binaryAST2(S.RandomSample,
          F.Range(F.C0, F.ZZ((long) all - 1)), F.ZZ(count)));
      ((IAST) sample.normal(false)).forEach(i -> numbers.add(i.toLongDefault()));
    }
    while (numbers.size() < count) {
      engine.checkTimeLimit();
      numbers.add(engine
          .evaluate(F.RandomInteger(F.List(F.C0, F.ZZ((long) all - 1)))).toLongDefault());
    }
    return numbers.stream().map(this::combination).toList();
  }

  // ------------------------------------------------------------------------ random inputs

  /** Paths of a random process, as functions of the time. */
  private IAST paths(Uncertain u, int size, double[] range) {
    String process = u.distribution.head().toString();
    boolean isDiscrete = DISCRETE.contains(process);
    double step = !period.equals(S.Automatic) ? period.evalf()
        : isDiscrete ? 1.0 : (range[1] - range[0]) / PROCESS_STEPS;
    if (!((range[1] - range[0]) / step <= MAX_PROCESS_STEPS)) {
      throw new ArgumentTypeException("too many samples of a random input: " + u.distribution);
    }
    Smoothness smoothness = isDiscrete || JUMPING.contains(process) ? Smoothness.ConstantSegments
        : Smoothness.LinearSegments;
    int signals = u.keys.isList() ? u.keys.argSize() : 1;
    // the times of a process start at 0, the ones of a discrete process are numbers of steps
    IExpr times = isDiscrete
        ? F.List(F.C0, F.ZZ((int) Math.ceil((range[1] - range[0]) / step - 1.0e-9)))
        : F.List(F.C0, F.num(range[1] - range[0]), F.num(step));
    IASTAppendable result = F.ListAlloc(size);
    for (int i = 0; i < size; i++) {
      engine.checkTimeLimit();
      IExpr path =
          engine.evaluate(F.Normal(F.binaryAST2(S.RandomFunction, u.distribution, times)));
      if (path.isList1() && path.first().isList() && path.first().first().isList()) {
        path = path.first();
      }
      double[][] rows = rows(path, signals);
      if (rows == null) {
        throw new ArgumentTypeException("no samples of " + u.distribution);
      }
      for (double[] row : rows) {
        row[0] = range[0] + (isDiscrete ? step : 1.0) * row[0];
      }
      TableSignal table = new TableSignal(smoothness, rows);
      IExpr t = FlatModel.newSymbol("t");
      IASTAppendable functions = F.ListAlloc(signals);
      for (int k = 0; k < signals; k++) {
        functions.append(F.Function(F.List(t), table.signal(k, t)));
      }
      result.append(u.keys.isList() ? functions : functions.arg1());
    }
    return result;
  }

  /** The rows <code>{t, v1, v2, ...}</code> of a path, <code>null</code> if it isn't one. */
  private static double[][] rows(IExpr path, int signals) {
    if (!path.isList() || path.argSize() < 2) {
      return null;
    }
    double[][] rows = new double[path.argSize()][signals + 1];
    for (int i = 0; i < rows.length; i++) {
      IExpr point = ((IAST) path).get(i + 1);
      if (!point.isList2()) {
        return null;
      }
      IAST values = point.second().makeList();
      if (values.argSize() != signals || !point.first().isRealResult()
          || !values.forAll(IExpr::isRealResult)) {
        return null;
      }
      rows[i][0] = point.first().evalf();
      for (int k = 1; k <= signals; k++) {
        rows[i][k] = values.get(k).evalf();
      }
    }
    return rows;
  }

  // ----------------------------------------------------------------------- the simulations

  /**
   * Simulate a model with all samples.
   *
   * @param variables the variables to store, {@link F#NIL} for all
   * @param consumer gets each simulation and the rules for its uncertain values
   * @return the number of simulations
   */
  int forEach(IExpr system, @AllowNIL IExpr variables,
      BiConsumer<SimulationDataExpr, IAST> consumer) {
    double[] range = null;
    if (hasUncertainInput()) {
      IAST whole = interval.isPresent() ? (IAST) interval
          : SimulationFunctions.interval(system, engine);
      range = new double[] {whole.arg1().evalf(), whole.arg2().evalf()};
    }
    List<IExpr[]> samples = configurations(range);
    for (IExpr[] values : samples) {
      engine.checkTimeLimit();
      Map<String, IASTAppendable> all = new LinkedHashMap<>();
      certain.forEach((kind, rules) -> all.put(kind, rules.copyAppendable()));
      IASTAppendable configuration = F.ListAlloc();
      for (int j = 0; j < values.length; j++) {
        Uncertain u = uncertain.get(j);
        IASTAppendable rules = all.computeIfAbsent(u.kind, k -> F.ListAlloc());
        if (u.keys.isList()) {
          if (!values[j].isList() || values[j].argSize() != u.keys.argSize()) {
            throw new ArgumentTypeException("not a value for each of " + u.keys);
          }
          for (int k = 1; k <= u.keys.argSize(); k++) {
            rules.append(F.Rule(((IAST) u.keys).get(k), ((IAST) values[j]).get(k)));
          }
        } else {
          rules.append(F.Rule(u.keys, values[j]));
        }
        configuration.append(F.Rule(u.keys, values[j]));
      }
      consumer.accept(simulate(system, variables, all), configuration);
    }
    return samples.size();
  }

  private SimulationDataExpr simulate(IExpr system, @AllowNIL IExpr variables,
      Map<String, IASTAppendable> values) {
    IASTAppendable specification = F.ListAlloc();
    values.forEach((kind, rules) -> specification.append(F.Rule(F.stringx(kind), rules)));
    return SimulationFunctions.simulateWhole(system, variables, interval, F.assoc(specification),
        method, engine);
  }
}
