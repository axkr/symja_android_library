package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Checks a requirement <code>SystemModelAlways(t, statement)</code> or
 * <code>SystemModelEventually(t, statement)</code> in simulations of a system. If some of its values
 * are uncertain, each simulation uses other samples of them.
 */
final class Validation {

  private static final int MIN_POINTS = 200;

  /** The number of simulations with random values, if none is given. */
  private static final int DEFAULT_COUNT = 200;

  /** The most combinations of lists which are all simulated. */
  private static final int MAX_COMBINATIONS = 100_000;

  /**
   * How near to each other, relative to their size, the sides of a relation have to come between
   * two steps to be the same there: about the error of a simulation.
   */
  private static final double SAME_BETWEEN_STEPS = 1.0e-9;

  /** The same at the ends of the range, where no other times are near. */
  private static final double SAME_AT_END = 1.0e-12;

  /** The largest relative size of the sides next to a zero, unless they jump there. */
  private static final double CONTINUOUS = 1.0e-6;

  private static final int DEFAULT_FAILURES = 5;

  /** A simulation in which the requirement fails. */
  private record Failure(IExpr configuration, TruthSignal signal) {
  }

  /** An uncertain value: <code>keys</code> is one name or a list of them. */
  private static final class Uncertain {
    final String kind;
    final IExpr keys;
    /** The values which are all of the possible ones, or <code>null</code>. */
    final IAST choices;
    final IExpr distribution;

    Uncertain(String kind, IExpr keys, IAST choices, IExpr distribution) {
      this.kind = kind;
      this.keys = keys;
      this.choices = choices;
      this.distribution = distribution;
    }
  }

  private final EvalEngine engine;
  private final IExpr method;
  private final boolean isAlways;
  private final IExpr time;
  private final IExpr statement;

  /** The certain values by their kind, such as <code>"ParameterValues"</code>. */
  private final Map<String, IASTAppendable> certain = new LinkedHashMap<>();
  private final List<Uncertain> uncertain = new ArrayList<>();
  private IExpr interval = F.NIL;
  /** The number of simulations, <code>0</code> if none is given. */
  private int count = 0;
  private int maxFailures = DEFAULT_FAILURES;

  Validation(IExpr requirement, IExpr specification, IExpr method, EvalEngine engine) {
    this.engine = engine;
    this.method = method;
    this.isAlways = requirement.isAST(S.SystemModelAlways);
    if (!isAlways && !requirement.isAST(S.SystemModelEventually)
        || requirement.argSize() < 2 || requirement.argSize() > 3
        || !requirement.first().isSymbol()) {
      throw new ArgumentTypeException("not a requirement: " + requirement);
    }
    IAST scope = (IAST) requirement;
    this.time = scope.arg1();
    if (scope.argSize() == 2) {
      this.statement = scope.arg2();
    } else {
      this.statement = isAlways ? F.binaryAST2(S.Implies, scope.arg2(), scope.arg3())
          : F.And(scope.arg2(), scope.arg3());
    }
    SystemModelBuilder.forEachRule(specification, this::specify);
  }

  // ------------------------------------------------------------------- the specification

  private void specify(IExpr key, IExpr value) {
    String kind = key.toString();
    switch (kind) {
      case "ParameterValues", "InitialValues", "Inputs" -> SystemModelBuilder.forEachRule(value,
          (name, x) -> specify(kind, name, x));
      case "SimulationInterval" -> {
        if (!SimulationFunctions.isRange(value)) {
          throw new ArgumentTypeException("not a range of time: " + value);
        }
        interval = value.isList() ? value : F.List(F.C0, value);
        if (!(interval.first().evalf() < interval.second().evalf())) {
          throw new ArgumentTypeException("not a range of time: " + interval);
        }
      }
      case "SimulationCount" -> count = positive(value);
      case "MaxFailureIntervals" -> maxFailures = value.equals(S.Automatic) ? DEFAULT_FAILURES
          : value.isInfinity() ? Integer.MAX_VALUE : positive(value);
      default -> throw new ArgumentTypeException("unknown specification: " + key);
    }
  }

  private static int positive(IExpr value) {
    int n = value.toIntDefault();
    if (n < 1) {
      throw new ArgumentTypeException("not a positive number: " + value);
    }
    return n;
  }

  private void specify(String kind, IExpr name, IExpr value) {
    if (value.isEmptyList()) {
      throw new ArgumentTypeException("no values of " + name);
    }
    if (kind.equals("Inputs")) {
      if (value.isList()) {
        uncertain.add(new Uncertain(kind, name, (IAST) value, F.NIL));
      } else if (isDistribution(value) || value.isAST()
          && value.head().toString().endsWith("Process")) {
        throw new ArgumentTypeException("a random input isn't supported: " + value);
      } else {
        certain.computeIfAbsent(kind, k -> F.ListAlloc()).append(F.Rule(name, value));
      }
      return;
    }
    IExpr distribution = distribution(value);
    if (distribution.isPresent()) {
      uncertain.add(new Uncertain(kind, name, null, distribution));
    } else if (value.isList()) {
      uncertain.add(new Uncertain(kind, name, (IAST) value, F.NIL));
    } else if (name.isList()) {
      // a region for several values
      uncertain.add(new Uncertain(kind, name, null, value));
    } else {
      certain.computeIfAbsent(kind, k -> F.ListAlloc()).append(F.Rule(name, value));
    }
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
  private List<IExpr[]> configurations() {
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

  // --------------------------------------------------------------------------- the check

  /** @param system a model, or a simulation */
  ValidationDataExpr run(IExpr system) {
    IASTAppendable failures = F.ListAlloc();
    IASTAppendable configurations = F.ListAlloc();
    int failed = 0;
    int total;
    IAST range = F.NIL;
    if (system instanceof SimulationDataExpr simulation) {
      if (!certain.isEmpty() || !uncertain.isEmpty()) {
        throw new ArgumentTypeException("a finished simulation can't get other values");
      }
      total = 1;
      IAST whole = simulation.interval();
      range = interval.isPresent() ? (IAST) interval : whole;
      if (range.arg1().evalf() < whole.arg1().evalf()
          || range.arg2().evalf() > whole.arg2().evalf()) {
        throw new ArgumentTypeException("not a range of the simulation: " + range);
      }
      Failure failure = check(simulation, range, F.CEmptyList);
      if (failure != null) {
        failed = 1;
        add(failure, configurations, failures);
      }
    } else {
      List<IExpr[]> samples = configurations();
      total = samples.size();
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
        SimulationDataExpr simulation = simulate(system, all);
        range = simulation.interval();
        Failure failure = check(simulation, range, configuration);
        if (failure != null) {
          failed++;
          if (failures.argSize() < maxFailures) {
            add(failure, configurations, failures);
          }
        }
      }
    }
    IExpr probability = uncertain.isEmpty() ? F.ZZ(1 - failed)
        : engine.evaluate(F.QQ(total - failed, total));
    return new ValidationDataExpr(F.booleSymbol(isAlways), probability, F.ZZ(total), range,
        configurations, failures);
  }

  private static void add(Failure failure, IASTAppendable configurations,
      IASTAppendable failures) {
    configurations.append(F.assoc((IAST) failure.configuration));
    IASTAppendable list = F.ListAlloc();
    failure.signal.not().intervals()
        .forEach(i -> list.append(F.List(F.num(i.from()), F.num(i.to()))));
    failures.append(list);
  }

  private SimulationDataExpr simulate(IExpr system, Map<String, IASTAppendable> values) {
    IASTAppendable call = F.ast(S.SystemModelSimulate);
    call.append(system);
    if (interval.isPresent()) {
      call.append(interval);
    }
    IASTAppendable specification = F.ListAlloc();
    values.forEach((kind, rules) -> specification.append(F.Rule(F.stringx(kind), rules)));
    call.append(F.assoc(specification));
    call.append(F.Rule(S.Method, method));
    IExpr result = SimulationFunctions.simulateWhole(call, engine);
    if (!(result instanceof SimulationDataExpr simulation)) {
      throw new ArgumentTypeException("the model couldn't be simulated: " + specification);
    }
    return simulation;
  }

  /** @return <code>null</code> if the requirement holds */
  private Failure check(SimulationDataExpr simulation, IAST range, IExpr configuration) {
    TruthSignal signal = new Checker(simulation, range).truth(statement);
    boolean holds = isAlways ? signal.isAlways() : signal.isEventually();
    return holds ? null : new Failure(configuration, signal);
  }

  /** The truth of statements in one simulation. */
  private final class Checker {
    private final SimulationDataExpr simulation;
    private final double from;
    private final double to;
    private final double[] times;
    private final Map<IExpr, IExpr> functions = new HashMap<>();

    Checker(SimulationDataExpr simulation, IAST range) {
      this.simulation = simulation;
      this.from = range.arg1().evalf();
      this.to = range.arg2().evalf();
      TreeSet<Double> inside = new TreeSet<>(List.of(from, to));
      for (double t : Measurements.times(simulation, MIN_POINTS)) {
        if (t > from && t < to) {
          inside.add(t);
        }
      }
      this.times = inside.stream().mapToDouble(Double::doubleValue).toArray();
    }

    TruthSignal truth(IExpr expr) {
      if (expr.isTrue()) {
        return TruthSignal.constant(from, to, true);
      }
      if (expr.isFalse()) {
        return TruthSignal.constant(from, to, false);
      }
      if (expr.isAST(S.And)) {
        return fold((IAST) expr, (a, b) -> a && b);
      }
      if (expr.isAST(S.Or)) {
        return fold((IAST) expr, (a, b) -> a || b);
      }
      if (expr.isAST(S.Xor)) {
        return fold((IAST) expr, (a, b) -> a != b);
      }
      if (expr.isAST(S.Not, 2)) {
        return truth(expr.first()).not();
      }
      if (expr.isAST(S.Implies, 3)) {
        return truth(expr.first()).combine(truth(expr.second()), (a, b) -> !a || b);
      }
      if (expr.isAST(S.Equivalent, 3)) {
        return truth(expr.first()).combine(truth(expr.second()), (a, b) -> a.equals(b));
      }
      if (expr.isAST(S.SystemModelSustain, 3)) {
        double[] bounds = bounds(expr.second());
        return truth(expr.first()).sustain(bounds[0], bounds[1]);
      }
      if (expr.isAST(S.SystemModelDelay, 3)) {
        double[] bounds = bounds(expr.second());
        return truth(expr.first()).delay(bounds[0], bounds[1]);
      }
      if (expr.isAST(S.SystemModelUntil, 3)) {
        return truth(expr.first()).until(truth(expr.second()));
      }
      if (Partial.isRelation(expr) && expr.argSize() > 2 && !expr.isAST(S.Unequal)) {
        // a < b < c
        IAST chain = (IAST) expr;
        TruthSignal result = null;
        for (int i = 1; i < chain.argSize(); i++) {
          TruthSignal next = truth(
              F.binaryAST2((ISymbol) chain.head(), chain.get(i), chain.get(i + 1)));
          result = result == null ? next : result.combine(next, (a, b) -> a && b);
        }
        return result;
      }
      return sampled(expr);
    }

    private TruthSignal fold(IAST expr, BiPredicate<Boolean, Boolean> operator) {
      TruthSignal result = truth(expr.arg1());
      for (int i = 2; i < expr.size(); i++) {
        result = result.combine(truth(expr.get(i)), operator);
      }
      return result;
    }

    private double[] bounds(IExpr expr) {
      IExpr min = expr.isList2() ? expr.first() : expr;
      IExpr max = expr.isList2() ? expr.second() : expr;
      if (!min.isRealResult() || min.isNegativeResult()
          || !max.isRealResult() && !max.isInfinity()) {
        throw new ArgumentTypeException("not a length of time: " + expr);
      }
      double from = min.evalf();
      double to = max.isInfinity() ? Double.POSITIVE_INFINITY : max.evalf();
      if (from > to) {
        throw new ArgumentTypeException("not a range of time: " + expr);
      }
      return new double[] {from, to};
    }

    /** Replace the variables <code>"y"[t]</code> by their functions. */
    private IExpr withFunctions(IExpr expr) {
      List<IExpr> unknown = new ArrayList<>();
      IExpr result = F.subst(expr, x -> {
        if (!x.isAST1() || !x.first().equals(time)) {
          return F.NIL;
        }
        IExpr head = x.head();
        boolean isName = head.isString() || ModelicaNames.isName(head)
            || head.isSymbol() && !head.isBuiltInSymbol()
            || head.isAST1() && head.head().isAST(S.Derivative, 2)
            || head.isBuiltInSymbol() && simulation.value(head, engine).isPresent();
        if (!isName) {
          return F.NIL;
        }
        IExpr function = functions.computeIfAbsent(head, h -> {
          IExpr value = simulation.value(h, engine);
          return value.isNIL() ? S.None : value;
        });
        if (function.equals(S.None)) {
          unknown.add(head);
          return F.NIL;
        }
        return F.unaryAST1(function, time);
      });
      if (!unknown.isEmpty()) {
        throw new ArgumentTypeException("not a variable of the simulation: " + unknown.get(0));
      }
      return result;
    }

    private IExpr at(IExpr expr, double t) {
      return engine.evaluate(F.subst(expr, time, F.num(t)));
    }

    /** Whether a statement without a logical operator is true at a time. */
    private boolean isTrue(IExpr expr, double t) {
      IExpr value = at(expr, t);
      if (value.isReal()) {
        // a Boolean variable has the values 0 and 1
        return value.evalf() > 0.5;
      }
      if (!value.isTrue() && !value.isFalse()) {
        throw new ArgumentTypeException("neither true nor false: " + expr);
      }
      return value.isTrue();
    }

    /** Look at the statement at the steps of the simulation, and find the times it changes. */
    private TruthSignal sampled(IExpr atom) {
      IExpr expr = withFunctions(atom);
      if (Partial.isRelation(expr) && expr.argSize() == 2) {
        IExpr function =
            F.Function(F.List(time), F.Subtract(expr.first(), expr.second()));
        DoubleUnaryOperator f = Measurements.values(function, engine);
        double[] y = Arrays.stream(times).map(f).toArray();
        if (Arrays.stream(y).allMatch(Double::isFinite)) {
          return compared(expr, f, y);
        }
      }
      TreeMap<Double, Boolean> changes = new TreeMap<>();
      DoublePredicate isTrue = t -> isTrue(expr, t);
      boolean previous = isTrue.test(from);
      changes.put(from, previous);
      for (int i = 1; i < times.length; i++) {
        boolean next = isTrue.test(times[i]);
        if (next != previous) {
          changes.put(Measurements.change(isTrue, times[i - 1], times[i]), next);
        }
        previous = next;
      }
      changes.put(to, previous);
      return signal(changes, isTrue);
    }

    /**
     * @param at the times where the value may change, with the values there
     * @param isTrue the value at other times
     */
    private TruthSignal signal(TreeMap<Double, Boolean> at, DoublePredicate isTrue) {
      double smallest = TruthSignal.smallest(from, to);
      List<Double> points = new ArrayList<>();
      List<Boolean> values = new ArrayList<>();
      at.forEach((t, value) -> {
        int last = points.size() - 1;
        if (last < 0 || t - points.get(last) > smallest) {
          points.add(t);
          values.add(value);
        } else if (t == to) {
          points.set(last, last == 0 ? from : to);
        }
      });
      if (points.size() == 1) {
        points.add(to);
        values.add(at.get(to));
      }
      int n = points.size();
      double[] ends = points.stream().mapToDouble(Double::doubleValue).toArray();
      boolean[] atEnds = new boolean[n];
      boolean[] after = new boolean[n - 1];
      for (int i = 0; i < n; i++) {
        atEnds[i] = values.get(i);
        if (i < n - 1) {
          after[i] = isTrue.test((ends[i] + ends[i + 1]) / 2);
        }
      }
      return new TruthSignal(ends, atEnds, after);
    }

    /**
     * The truth of a relation, which changes where the difference of its sides has a zero or jumps
     * over zero. At a zero the sides are equal, even if their numbers have rounding errors.
     *
     * @param f the difference of the sides
     * @param values its values at {@link #times}
     */
    private TruthSignal compared(IExpr relation, DoubleUnaryOperator f, double[] values) {
      TreeMap<Double, Double> grid = new TreeMap<>();
      for (int i = 0; i < times.length; i++) {
        grid.put(times[i], values[i]);
      }
      double size = Arrays.stream(values).map(Math::abs).max().orElse(0.0);
      for (IExpr side : List.of(relation.first(), relation.second())) {
        DoubleUnaryOperator g = Measurements.values(F.Function(F.List(time), side), engine);
        for (double t : new double[] {from, times[times.length / 2], to}) {
          double value = Math.abs(g.applyAsDouble(t));
          size = Double.isFinite(value) ? Math.max(size, value) : size;
        }
      }
      boolean isEqualTrue = relation.isAST(S.Equal) || relation.isAST(S.GreaterEqual)
          || relation.isAST(S.LessEqual);
      DoublePredicate isTrue = t -> isTrue(relation, t);
      TreeMap<Double, Boolean> changes = new TreeMap<>();
      for (double t : nearest(f, times, values)) {
        double value = f.applyAsDouble(t);
        grid.put(t, value);
        // only a statement which holds for equal sides can be true for almost equal ones
        if (isEqualTrue && Math.abs(value) <= SAME_BETWEEN_STEPS * size) {
          changes.put(t, true);
        }
      }
      double[] t = grid.keySet().stream().mapToDouble(Double::doubleValue).toArray();
      double[] y = grid.values().stream().mapToDouble(Double::doubleValue).toArray();
      for (int i = 1; i < y.length - 1; i++) {
        // a point just beyond the zero, for example at an event
        if (y[i] * y[i - 1] < 0 && y[i] * y[i + 1] < 0
            && Math.abs(y[i]) <= SAME_BETWEEN_STEPS * size) {
          y[i] = 0.0;
        }
      }
      for (int i = 0; i < y.length; i++) {
        boolean isEnd = i == 0 || i == y.length - 1;
        if (y[i] == 0.0 || isEnd && isEqualTrue && Math.abs(y[i]) <= SAME_AT_END * size) {
          changes.put(t[i], isEqualTrue);
        } else if (isEnd) {
          changes.putIfAbsent(t[i], isTrue.test(t[i]));
        }
        if (i > 0 && y[i - 1] * y[i] < 0) {
          double zero = Measurements.change(x -> f.applyAsDouble(x) > 0, t[i - 1], t[i]);
          double near = 1.0e-9 * Math.max(1.0, Math.abs(zero));
          double before = f.applyAsDouble(Math.max(t[i - 1], zero - near));
          boolean isContinuous =
              Math.abs(before) + Math.abs(f.applyAsDouble(zero)) <= CONTINUOUS * size;
          changes.put(zero, isContinuous ? isEqualTrue : isTrue.test(zero));
        }
      }
      return signal(changes, isTrue);
    }

    /**
     * The times between the steps at which a function comes nearest to zero without a change of its
     * sign at the steps: it may have two zeros there, or touch zero.
     */
    private List<Double> nearest(DoubleUnaryOperator f, double[] t, double[] y) {
      List<Double> result = new ArrayList<>();
      for (int i = 1; i < y.length - 1; i++) {
        double sign = Math.signum(y[i]);
        boolean isNearest = sign != 0 && Math.signum(y[i - 1]) == sign
            && Math.signum(y[i + 1]) == sign && Math.abs(y[i]) <= Math.abs(y[i - 1])
            && Math.abs(y[i]) <= Math.abs(y[i + 1])
            && Math.abs(y[i]) < Math.max(Math.abs(y[i - 1]), Math.abs(y[i + 1]));
        // the curve can't come much nearer than the steps around it show
        double step = Math.max(Math.abs(y[i - 1] - y[i]), Math.abs(y[i + 1] - y[i]));
        if (isNearest && Math.abs(y[i]) <= step) {
          result.add(Measurements.minimum(x -> sign * f.applyAsDouble(x), t[i - 1], t[i + 1]));
        }
      }
      return result;
    }
  }
}
