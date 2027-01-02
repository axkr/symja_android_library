package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MachineFunction;
import org.matheclipse.core.eval.util.MinimumNormNewton;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Equations between functions of the time and their derivatives, which can't be solved for the
 * derivatives with a few steps: the ones of bodies and joints in space, for instance. The equations
 * are differentiated as often as it takes until they determine all highest derivatives. A few of the
 * functions are chosen as states, and all other values follow from them in numbers.
 *
 * <p>
 * The equations between states which are left, such as the ones which close a loop of bodies, hold
 * at the start. Later on their derivatives keep them, together with a small force back to zero.
 */
final class ImplicitSystem {

  /** An equation which has to be differentiated more often has no solution. */
  private static final int MAX_ORDER = 6;

  /** How fast the differences in the equations between states vanish, in times of the simulation. */
  private static final double DAMPING = 20.0;

  private final List<IExpr> functions;
  private final IExpr time;
  private final double damping;
  private final int[] preference;
  private final EvalEngine engine;
  private final int size;

  /** The numbers of the functions by their values <code>x(t)</code>. */
  private final Map<IExpr, Integer> numberOf = new HashMap<>();
  /** The greatest order of the derivative of each function in each equation. */
  private final List<Map<Integer, Integer>> orders = new ArrayList<>();
  /** The equations as expressions which are zero, with their derivatives. */
  private final List<List<IExpr>> equations = new ArrayList<>();
  /** How often an equation is differentiated, and the highest derivative of each function. */
  private final int[] count;
  private final int[] highest;
  /** The equation of the highest derivative of each function, or -1. */
  private final int[] matched;

  /** The time, the states and the given functions, which are the arguments of the solution. */
  private final List<IExpr> arguments = new ArrayList<>();
  private final List<IExpr> states = new ArrayList<>();
  /** The equations between states, which hold at the start. */
  private final List<IExpr> constraints = new ArrayList<>();
  /** The positions of all values. */
  private final Map<IExpr, Integer> slots = new LinkedHashMap<>();
  /** The steps to the other values, each one after the ones it needs. */
  private final List<Step> steps = new ArrayList<>();
  /** The positions of the values which each step gives. */
  private final List<int[]> targets = new ArrayList<>();
  /** The number of the step to each value, by the position of the value. */
  private final Map<Integer, Integer> stepOf = new HashMap<>();
  /** The numbers near which the values are searched, by their positions. */
  private final double[] start;
  private int coupled = 0;
  private final UnaryOperator<IExpr> rate;
  private final ISymbol head;

  /**
   * @param equations the expressions which are zero
   * @param functions the unknown functions <code>x(t)</code>, as many as there are equations
   * @param preference the functions with greater numbers rather become states
   * @param startValues the values near which a solution is searched
   * @param given other functions of the time, whose derivatives are zero
   * @param rate gives the derivative of an expression with respect to the time
   * @param duration the time of the simulation
   */
  ImplicitSystem(List<IExpr> equations, List<IExpr> functions, int[] preference,
      double[] startValues, List<IExpr> given, IExpr time, UnaryOperator<IExpr> rate, double duration,
      EvalEngine engine) {
    this.functions = functions;
    this.time = time;
    this.rate = rate;
    this.damping = DAMPING / duration;
    this.preference = preference;
    this.engine = engine;
    this.size = functions.size();
    this.count = new int[size];
    this.highest = new int[size];
    this.matched = new int[size];
    this.head = F.localFunction("solution", new Solution());
    for (int i = 0; i < size; i++) {
      numberOf.put(functions.get(i), i);
    }
    Arrays.fill(matched, -1);
    for (IExpr equation : equations) {
      Map<Integer, Integer> order = new LinkedHashMap<>();
      for (IExpr key : keys(equation)) {
        order.merge(numberOf.get(function(key)), order(key), Math::max);
      }
      order.forEach((j, k) -> highest[j] = Math.max(highest[j], k));
      orders.add(order);
      this.equations.add(new ArrayList<>(List.of(equation)));
    }
    findOrders();
    differentiate(given);
    build(given);
    this.start = new double[slots.size()];
    for (int i = 0; i < size; i++) {
      start[slots.get(functions.get(i))] = startValues[i];
    }
  }

  // ------------------------------------------------------------------------------- the result

  /** The values which have to be integrated, functions <code>x(t)</code> or derivatives. */
  List<IExpr> states() {
    return states;
  }

  /** The equations between states, in terms of the values of this system. */
  List<IExpr> constraints() {
    return constraints;
  }

  /**
   * The most values which have to be solved for together with derivatives, without the ones in
   * linear equations whose factors only change in events.
   */
  int coupled() {
    return coupled;
  }

  /** Whether an equation has to be differentiated. */
  boolean isReduced() {
    return Arrays.stream(count).anyMatch(n -> n > 0);
  }

  /**
   * The arguments of the numeric solution: the time, the states and the given functions.
   *
   * @param stateValues the functions which stand for the states
   */
  List<IExpr> arguments(Map<IExpr, IExpr> stateValues) {
    return arguments.stream().map(a -> stateValues.getOrDefault(a, a)).toList();
  }

  /** A function whose equations have no solution, and the number of the point where that is so. */
  record Unsolved(IExpr function, int point) {
  }

  /**
   * The functions on which no derivative of a state depends, so that the integration doesn't notice
   * where the equations for them have no solution.
   */
  List<IExpr> unnoticed() {
    BitSet noticed = new BitSet();
    states.forEach(state -> Arrays.stream(stepsTo(slots.get(derivative(state))))
        .forEach(noticed::set));
    return functions.stream().filter(f -> Arrays.stream(stepsTo(slots.get(f)))
        .anyMatch(i -> steps.get(i).isImplicit() && !noticed.get(i))).toList();
  }

  /**
   * Find the first point where the equations have no solution for one of the functions. At a single
   * point they may be singular, as 0/0 before a flow begins, so the next point has to have none, too.
   *
   * @param points the numbers for the {@link #arguments}
   * @return <code>null</code> if there is none
   */
  Unsolved unsolved(List<IExpr> values, List<double[]> points) {
    Known known = null;
    BitSet before = new BitSet();
    for (int i = 0; i < points.size(); i++) {
      double[] numbers = new double[arguments.size() + 1];
      System.arraycopy(points.get(i), 0, numbers, 1, arguments.size());
      known = new Known(numbers, known);
      BitSet now = new BitSet();
      for (int k = 0; k < values.size(); k++) {
        int slot = slots.get(values.get(k));
        known.value(slot);
        if (known.isUnsolved(slot)) {
          if (before.get(k)) {
            return new Unsolved(values.get(k), i - 1);
          }
          now.set(k);
        }
      }
      before = now;
    }
    return null;
  }

  /** The derivative of a function <code>x(t)</code> or of its derivative. */
  IExpr derivative(IExpr key) {
    return key(function(key), order(key) + 1);
  }

  private IExpr key(IExpr function, int order) {
    return order == 0 ? function
        : F.unaryAST1(F.unaryAST1(F.Derivative(F.ZZ(order)), function.head()), time);
  }

  /** The function <code>x(t)</code> of a derivative <code>x''(t)</code>. */
  static IExpr function(IExpr key) {
    return isDerivative(key) ? F.unaryAST1(key.head().first(), key.first()) : key;
  }

  static int order(IExpr key) {
    return isDerivative(key) ? key.head().head().first().toIntDefault() : 0;
  }

  static boolean isDerivative(IExpr key) {
    return key.isAST1() && key.head().isAST1() && key.head().head().isAST(S.Derivative, 2);
  }

  /**
   * An expression in terms of the states, where each other value is a call of the numeric solution.
   *
   * @param stateValues the functions which stand for the states
   */
  IExpr solved(IExpr expr, Map<IExpr, IExpr> stateValues) {
    return F.subst(expr, x -> {
      if (stateValues.containsKey(x)) {
        return stateValues.get(x);
      }
      Integer slot = isDerivative(x) || numberOf.containsKey(x) ? slots.get(x) : null;
      if (slot == null) {
        return F.NIL;
      }
      IASTAppendable call = F.ast(head, arguments.size() + 1);
      call.append(slot);
      arguments.forEach(a -> call.append(stateValues.getOrDefault(a, a)));
      return call;
    });
  }

  /**
   * All equations with their derivatives, as expressions which are zero.
   *
   * @param argumentValues the values for the {@link #arguments}
   * @param other the value for another one of the {@link #values}, by its number
   */
  List<IExpr> equations(List<IExpr> argumentValues, IntFunction<IExpr> other) {
    return equations.stream().flatMap(List::stream).map(equation -> F.subst(equation, x -> {
      int argument = arguments.indexOf(x);
      if (argument >= 0) {
        return argumentValues.get(argument);
      }
      Integer slot = isDerivative(x) || numberOf.containsKey(x) ? slots.get(x) : null;
      return slot == null ? F.NIL : other.apply(slot);
    })).toList();
  }

  /** The functions and derivatives which the solution gives, by their numbers. */
  List<IExpr> values() {
    return List.copyOf(slots.keySet());
  }

  /** An expression with other values in the place of the calls of the numeric solution. */
  IExpr opened(IExpr expr, IntFunction<IExpr> other) {
    return F.subst(expr,
        x -> x.isAST(head) ? other.apply(x.first().toIntDefault()) : F.NIL);
  }

  /** Search the values from now on near other numbers, and not near the ones at the last points. */
  void setStarts(Map<Integer, Double> values) {
    values.forEach((slot, value) -> start[slot] = value);
    lastPoints.set(List.of());
  }

  /** Whether the equations had a solution at the last point, as far as it was needed. */
  boolean isSolved() {
    List<Known> points = lastPoints.get();
    return points.isEmpty() || points.get(0).isSolved();
  }

  /** The values at the last points, with the latest ones first. */
  private final AtomicReference<List<Known>> lastPoints = new AtomicReference<>(List.of());

  // ---------------------------------------------------------------------------- the structure

  /** The functions and their derivatives in an expression. */
  private Set<IExpr> keys(IExpr expr) {
    Set<IExpr> keys = new LinkedHashSet<>();
    collect(expr, keys);
    return keys;
  }

  private void collect(IExpr expr, Set<IExpr> keys) {
    if (isDerivative(expr) ? numberOf.containsKey(function(expr)) : numberOf.containsKey(expr)) {
      keys.add(expr);
    } else if (expr.isAST()) {
      ((IAST) expr).forEach(x -> collect(x, keys));
    }
  }

  /**
   * Find an equation for the highest derivative of each function, and differentiate the ones which
   * have too few of them.
   */
  private void findOrders() {
    for (int i = 0; i < size; i++) {
      while (true) {
        engine.checkTimeLimit();
        Set<Integer> seenFunctions = new HashSet<>();
        Set<Integer> seenEquations = new HashSet<>();
        if (augment(i, seenFunctions, seenEquations)) {
          break;
        }
        for (int j : seenFunctions) {
          if (++highest[j] > MAX_ORDER) {
            throw notDetermined(j);
          }
        }
        for (int l : seenEquations) {
          if (++count[l] > MAX_ORDER) {
            throw FlatModel.unsupported("an equation follows from the other ones or contradicts them: "
                + equations.get(l).get(0));
          }
        }
      }
    }
  }

  private RuntimeException notDetermined(int function) {
    return FlatModel
        .unsupported("the equations don't determine the function " + functions.get(function));
  }

  private boolean isTop(int equation, int function) {
    Integer order = orders.get(equation).get(function);
    return order != null && order + count[equation] == highest[function];
  }

  private boolean augment(int equation, Set<Integer> seenFunctions, Set<Integer> seenEquations) {
    seenEquations.add(equation);
    for (int j : orders.get(equation).keySet()) {
      if (matched[j] < 0 && isTop(equation, j)) {
        matched[j] = equation;
        return true;
      }
    }
    for (int j : orders.get(equation).keySet()) {
      if (isTop(equation, j) && seenFunctions.add(j)
          && augment(matched[j], seenFunctions, seenEquations)) {
        matched[j] = equation;
        return true;
      }
    }
    return false;
  }

  private void differentiate(List<IExpr> given) {
    IASTAppendable zeros = F.ListAlloc(given.size());
    given.forEach(x -> zeros.append(F.Rule(key(x, 1), F.C0)));
    for (int i = 0; i < size; i++) {
      List<IExpr> derivatives = equations.get(i);
      for (int k = 0; k < count[i]; k++) {
        engine.checkTimeLimit();
        IExpr derivative = rate.apply(derivatives.get(k));
        derivative = engine.evaluate(F.subst(derivative, x -> {
          if (x.isAST1() && x.head().isAST1() && x.head().first().equals(S.Abs)) {
            return F.Sign(x.first());
          }
          int zero = zeros.indexOf(rule -> rule.first().equals(x));
          return zero > 0 ? F.C0 : F.NIL;
        }));
        if (!derivative.isFree(x -> x == S.D || x == S.DiracDelta, true)) {
          throw FlatModel.unsupported("an equation has no derivative: " + derivatives.get(0));
        }
        derivatives.add(derivative);
      }
    }
  }

  // --------------------------------------------------------------------- the choice of states

  /** A selection of equations and values, in which each step gives a value from earlier ones. */
  private final class Order {
    /** The equations and the values which they determine, in the order of the steps. */
    final List<Integer> rows = new ArrayList<>();
    final List<Integer> columns = new ArrayList<>();
    /** The values which have to be known before, and the equations which are left. */
    final List<Integer> open = new ArrayList<>();
    final List<Integer> left = new ArrayList<>();
  }

  /** The factor of a highest derivative in an equation, by their numbers. */
  private final Map<List<Integer>, IExpr> factors = new HashMap<>();

  /** The factor of the highest derivative of a function in an equation. */
  private IExpr factor(int equation, int function) {
    return factors.computeIfAbsent(List.of(equation, function), x -> {
      IExpr key = key(functions.get(function), orders.get(equation).get(function));
      ISymbol z = F.Dummy("z");
      IExpr slope =
          engine.evaluate(F.D(F.subst(equations.get(equation).get(0), F.Rule(key, z)), z));
      return F.subst(slope, F.Rule(z, key));
    });
  }

  private boolean isSolvable(int equation, int function) {
    IExpr factor = factor(equation, function);
    return factor.isNumericFunction() && Math.abs(factor.evalfNaN()) > 1.0e-6;
  }

  /**
   * Order equations by the values which they determine. While no equation has a single unknown value,
   * the one with the greatest weight counts as known.
   */
  private Order order(Set<Integer> rows, Set<Integer> columns, int[] weight) {
    Order order = new Order();
    Map<Integer, Set<Integer>> unknown = new LinkedHashMap<>();
    Map<Integer, List<Integer>> uses = new HashMap<>();
    for (int i : rows) {
      Set<Integer> values = new LinkedHashSet<>();
      for (int j : orders.get(i).keySet()) {
        if (columns.contains(j) && isTop(i, j)) {
          values.add(j);
          uses.computeIfAbsent(j, x -> new ArrayList<>()).add(i);
        }
      }
      unknown.put(i, values);
    }
    Set<Integer> values = new LinkedHashSet<>(columns);
    Deque<Integer> ready = new ArrayDeque<>();
    unknown.forEach((i, x) -> {
      if (x.size() <= 1) {
        ready.add(i);
      }
    });
    while (!values.isEmpty() || !ready.isEmpty()) {
      int known = -1;
      if (!ready.isEmpty()) {
        int i = ready.remove();
        if (!unknown.containsKey(i)) {
          continue;
        }
        if (unknown.get(i).isEmpty()) {
          order.left.add(i);
          unknown.remove(i);
          continue;
        }
        int j = unknown.get(i).iterator().next();
        if (!isSolvable(i, j)) {
          continue;
        }
        order.rows.add(i);
        order.columns.add(j);
        unknown.remove(i);
        known = j;
      } else {
        known = values.stream()
            .max(Comparator.<Integer>comparingInt(j -> weight[j]).thenComparingLong(
                j -> uses.getOrDefault(j, List.of()).stream().filter(unknown::containsKey).count()))
            .orElseThrow();
        order.open.add(known);
      }
      values.remove(known);
      for (int i : uses.getOrDefault(known, List.of())) {
        Set<Integer> others = unknown.get(i);
        if (others != null && others.remove(known) && others.size() <= 1) {
          ready.add(i);
        }
      }
    }
    order.left.addAll(unknown.keySet());
    return order;
  }

  // ------------------------------------------------------------------------------- the steps

  private void build(List<IExpr> given) {
    Set<Integer> rows = new LinkedHashSet<>();
    Set<Integer> columns = new LinkedHashSet<>();
    for (int i = 0; i < size; i++) {
      if (count[i] > 0) {
        rows.add(i);
      }
      if (highest[i] > 0) {
        columns.add(i);
      }
    }
    Order lower = order(rows, columns, preference);
    Map<IExpr, IExpr> definitions = new LinkedHashMap<>();
    for (int n = 0; n < lower.rows.size(); n++) {
      int i = lower.rows.get(n);
      int j = lower.columns.get(n);
      for (int k = 1; k <= count[i]; k++) {
        IExpr key = key(functions.get(j), highest[j] - k);
        definitions.put(key, solvedFor(equations.get(i).get(count[i] - k), key, factor(i, j)));
      }
    }
    for (int j : columns) {
      for (int k = 0; k < highest[j]; k++) {
        IExpr key = key(functions.get(j), k);
        if (!definitions.containsKey(key)) {
          states.add(key);
        }
      }
    }
    arguments.add(time);
    arguments.addAll(states);
    arguments.addAll(given);
    arguments.forEach(this::addSlot);
    addLower(definitions);
    for (int j = 0; j < size; j++) {
      addSlot(key(functions.get(j), highest[j]));
    }
    // the values which the states determine come first when a block is cut
    int[] weight = preference.clone();
    Set<Integer> solved = new HashSet<>(lower.columns);
    for (int j = 0; j < size; j++) {
      weight[j] = highest[j] == 0 ? 0 : solved.contains(j) ? 1 : 2;
    }
    IExpr[] upper = new IExpr[size];
    for (int i = 0; i < size; i++) {
      upper[i] = equations.get(i).get(count[i]);
    }
    for (int i : lower.left) {
      IASTAppendable sum = F.PlusAlloc(count[i] + 1);
      long binomial = 1;
      for (int k = 0; k <= count[i]; k++) {
        IExpr part = equations.get(i).get(count[i] - k);
        sum.append(k == 0 ? part
            : F.Times(F.num(binomial * Math.pow(damping, k)), part));
        binomial = binomial * (count[i] - k) / (k + 1);
        if (k > 0) {
          constraints.add(part);
        }
      }
      upper[i] = sum;
    }
    for (List<Integer> block : blocks()) {
      addBlock(block, upper, weight);
    }
  }

  private void addSlot(IExpr key) {
    slots.putIfAbsent(key, slots.size());
  }

  /** The value of <code>key</code>, whose factor in an equation is a number. */
  private IExpr solvedFor(IExpr equation, IExpr key, IExpr factor) {
    return engine
        .evaluate(F.Negate(F.Divide(F.subst(equation, F.Rule(key, F.C0)), factor)));
  }

  /** Add the steps to values below the highest derivatives, each one after the ones it needs. */
  private void addLower(Map<IExpr, IExpr> definitions) {
    Set<IExpr> done = new HashSet<>();
    definitions.keySet().forEach(key -> addLower(key, definitions, done));
  }

  private void addLower(IExpr key, Map<IExpr, IExpr> definitions, Set<IExpr> done) {
    if (!definitions.containsKey(key) || !done.add(key)) {
      return;
    }
    keys(definitions.get(key)).forEach(x -> addLower(x, definitions, done));
    addSlot(key);
    addAssignment(slots.get(key), new Value(definitions.get(key)));
  }

  private void addAssignment(int slot, Value value) {
    addStep(new Step() {
      @Override
      public boolean run(double[] x, double[] guess) {
        x[slot] = value.at(x);
        return true;
      }

      @Override
      public Set<Integer> needed() {
        return value.needed();
      }
    }, slot);
  }

  private void addStep(Step step, int... targets) {
    Arrays.stream(targets).forEach(target -> stepOf.put(target, steps.size()));
    this.targets.add(targets);
    steps.add(step);
  }

  /** The equations of the highest derivatives which have to be solved together, in their order. */
  private List<List<Integer>> blocks() {
    int[] functionOf = new int[size];
    for (int j = 0; j < size; j++) {
      if (matched[j] < 0) {
        throw notDetermined(j);
      }
      functionOf[matched[j]] = j;
    }
    List<int[]> next = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      int row = i;
      next.add(orders.get(i).keySet().stream().filter(j -> isTop(row, j) && matched[j] != row)
          .mapToInt(j -> matched[j]).toArray());
    }
    List<List<Integer>> blocks = StronglyConnected.components(next);
    blocks.replaceAll(block -> block.stream().map(i -> functionOf[i]).toList());
    return blocks;
  }

  /** Add the steps to the highest derivatives of some functions, which need each other. */
  private void addBlock(List<Integer> columns, IExpr[] upper, int[] weight) {
    Set<Integer> rows = new LinkedHashSet<>();
    columns.forEach(j -> rows.add(matched[j]));
    Order order = order(rows, new LinkedHashSet<>(columns), weight);
    int n = order.rows.size();
    Value[] values = new Value[n];
    int[] targets = new int[n];
    for (int k = 0; k < n; k++) {
      int j = order.columns.get(k);
      IExpr key = key(functions.get(j), highest[j]);
      targets[k] = slots.get(key);
      values[k] = new Value(
          solvedFor(upper[order.rows.get(k)], key, factor(order.rows.get(k), j)));
    }
    if (order.open.isEmpty()) {
      for (int k = 0; k < n; k++) {
        addAssignment(targets[k], values[k]);
      }
      return;
    }
    int[] open = order.open.stream()
        .mapToInt(j -> slots.get(key(functions.get(j), highest[j]))).toArray();
    Value[] left = order.left.stream().map(i -> new Value(upper[i])).toArray(Value[]::new);
    boolean isLinear = isLinear(rows, columns);
    boolean isConstant = rows.stream().allMatch(i -> columns.stream().filter(j -> isTop(i, j))
        .allMatch(j -> isFreeOfStates(factor(i, j))));
    if (!isConstant && columns.stream().anyMatch(j -> highest[j] > 0)) {
      coupled = Math.max(coupled, open.length);
    }
    addStep(new Block(values, targets, open, left, isLinear),
        IntStream.concat(Arrays.stream(targets), Arrays.stream(open)).toArray());
  }

  /** Whether an expression only depends on the functions in the conditions of its branches. */
  private boolean isFreeOfStates(IExpr expr) {
    if (expr.isAST(S.If, 4)) {
      IAST choice = (IAST) expr;
      return isFreeOfStates(choice.arg2()) && isFreeOfStates(choice.arg3());
    }
    if (expr.isAST(S.Piecewise, 3) && expr.first().isListOfLists()) {
      return ((IAST) expr.first()).forAll(branch -> isFreeOfStates(branch.first()))
          && isFreeOfStates(expr.second());
    }
    return expr.isAST(S.Boole, 2) || !numberOf.containsKey(expr) && !isDerivative(expr)
        && (!expr.isAST() || ((IAST) expr).forAll(this::isFreeOfStates));
  }

  /** Whether the equations are linear in the values which they determine together. */
  private boolean isLinear(Set<Integer> rows, List<Integer> columns) {
    for (int i : rows) {
      if (count[i] > 0) {
        // the derivative of an equation is linear in the highest derivatives
        continue;
      }
      List<Integer> used = columns.stream().filter(j -> isTop(i, j)).toList();
      Set<IExpr> keys = new HashSet<>();
      used.forEach(j -> keys.add(key(functions.get(j), highest[j])));
      if (!used.stream().allMatch(j -> factor(i, j).isFree(keys::contains, false))) {
        return false;
      }
    }
    return true;
  }

  // ------------------------------------------------------------------------------ the numbers

  /**
   * Whether the integration has ended, so that a value without a solution isn't a number. The
   * integration itself needs one.
   */
  private volatile boolean isFinished = false;

  void setFinished(boolean isFinished) {
    if (!isFinished) {
      synchronized (path) {
        path.clear();
        pathStep = 1;
        pathCount = 0;
      }
    }
    this.isFinished = isFinished;
  }

  /** The most points of the integration whose values are kept. */
  private static final int MAX_PATH = 512;

  /**
   * Values during the integration. Equations such as a square may have several solutions, of which
   * the integration follows one. A result is searched near it, whatever the time asked for before.
   */
  private final List<Known> path = new ArrayList<>();

  /** Each point whose number is a multiple of this one is kept, so that the start isn't lost. */
  private long pathStep = 1;
  private long pathCount = 0;

  private void addToPath(Known known) {
    synchronized (path) {
      if (pathCount++ % pathStep != 0) {
        return;
      }
      if (path.size() >= MAX_PATH) {
        // the ones with an odd multiple
        for (int i = path.size() - 1; i > 0; i -= 2) {
          path.remove(i);
        }
        pathStep *= 2;
      }
      path.add(known);
    }
  }

  /** The number of the points nearest in time of which the most similar one is taken. */
  private static final int NEAREST = 8;

  /**
   * The values during the integration near the time of some arguments which are most similar to
   * them, preferably with the same held conditions, or <code>null</code> without any.
   */
  private Known onPath(double[] numbers) {
    int given = 2 + states.size();
    synchronized (path) {
      List<Known> same = path.stream().filter(known -> Arrays.equals(known.numbers, given,
          known.numbers.length, numbers, given, numbers.length)).toList();
      return similar((same.isEmpty() ? path : same).stream()
          .sorted(Comparator.comparingDouble(known -> Math.abs(known.numbers[1] - numbers[1])))
          .limit(NEAREST).toList(), numbers);
    }
  }

  /**
   * The point with the most similar arguments, <code>null</code> without any. The latest one may be
   * a step which was too large and led to another solution of the equations.
   */
  private static Known similar(List<Known> points, double[] numbers) {
    Known best = null;
    double smallest = Double.POSITIVE_INFINITY;
    for (Known point : points) {
      double[] other = point.numbers;
      double distance = 0.0;
      // the first number tells which value is asked for
      for (int i = 1; i < numbers.length && distance < smallest; i++) {
        if (other[i] != numbers[i]) {
          distance +=
              Math.abs(other[i] - numbers[i]) / (Math.abs(other[i]) + Math.abs(numbers[i]));
        }
      }
      if (best == null || distance < smallest) {
        best = point;
        smallest = distance;
      }
    }
    return best;
  }

  /** The value where the equations have no solution, as in a step which is much too large. */
  static final double NO_SOLUTION = 1.0e50;

  /** Computes some of the values from the ones before. */
  private interface Step {
    /**
     * @param guess the values at the last evaluation
     * @return <code>false</code> if the equations have no solution
     */
    boolean run(double[] x, double[] guess);

    /** The positions of the values which the step may use. */
    Set<Integer> needed();

    /** Whether equations have to be solved. */
    default boolean isImplicit() {
      return false;
    }
  }

  /** The number of the points for which the values were searched. */
  private final AtomicLong numberOfPoints = new AtomicLong();

  /** An expression of the values. */
  private final class Value {
    private final IExpr expr;
    private final int[] positions;
    private final IExpr[] keys;
    private final MachineExpression machine;

    /**
     * How often in a row the evaluation gave no number of a useful size either, where the machine
     * numbers give none. At another point it may give one again.
     */
    private final AtomicInteger confirmed = new AtomicInteger();
    /** The number of the point to which the count belongs. */
    private volatile long confirmedAt = 0;
    private static final int MAX_CONFIRMED = 50;
    /** Larger numbers only occur where the search went too far. */
    private static final double USEFUL_SIZE = 1.0e100;

    Value(IExpr expr) {
      this.expr = expr;
      Set<IExpr> used = new LinkedHashSet<>();
      F.subst(expr, x -> {
        if (slots.containsKey(x)) {
          used.add(x);
          return x;
        }
        return F.NIL;
      });
      this.keys = used.toArray(IExpr[]::new);
      this.positions = used.stream().mapToInt(slots::get).toArray();
      this.machine = MachineExpression.compile(expr, keys, engine);
    }

    Set<Integer> needed() {
      return Arrays.stream(positions).boxed().collect(Collectors.toSet());
    }

    double at(double[] x) {
      double[] values = new double[positions.length];
      for (int i = 0; i < values.length; i++) {
        values[i] = x[positions[i]];
        if (!Double.isFinite(values[i])) {
          return Double.NaN;
        }
      }
      double value = machine == null ? Double.NaN : machine.value(values);
      if (Double.isNaN(value) && confirmedAt != numberOfPoints.get()) {
        confirmedAt = numberOfPoints.get();
        confirmed.set(0);
      }
      if (Double.isNaN(value) && (machine == null || confirmed.get() < MAX_CONFIRMED)) {
        Map<IExpr, IExpr> rules = new HashMap<>();
        for (int i = 0; i < values.length; i++) {
          rules.put(keys[i], F.num(values[i]));
        }
        // the search may try numbers where there is no value, as 1/0
        value = engine.evalQuiet(F.N(F.subst(expr, y -> rules.getOrDefault(y, F.NIL)))).evalfNaN();
        if (Math.abs(value) < USEFUL_SIZE) {
          confirmed.set(0);
        } else {
          confirmed.incrementAndGet();
        }
      }
      return value;
    }
  }

  /**
   * Equations which need each other. With numbers for a few open values the other ones follow one
   * after the other, and the remaining equations determine the open ones.
   */
  private final class Block implements Step {
    private static final int MAX_STEPS = 100;
    private static final double SMALLEST_PART = 1.0e-6;
    private static final double SMALLEST_FOLLOWED = 1.0e-3;
    /** A smaller single number is refined. */
    private static final double SMALL = 1.0e-2;
    /** The sizes of the numbers with which the search for a single value begins. */
    private static final int LARGEST_EXPONENT = 12;

    /**
     * A smaller factor counts as zero. The ones of closed and open ideal switches in the same
     * equations differ by ten orders of magnitude.
     */
    private static final double PIVOT_TOLERANCE = 1.0e-13;

    private final Value[] values;
    private final int[] targets;
    private final int[] open;
    private final Value[] left;
    private final boolean isLinear;
    /** The positions of the values which the equations use, but don't determine. */
    private final int[] inputs;

    Block(Value[] values, int[] targets, int[] open, Value[] left, boolean isLinear) {
      this.values = values;
      this.targets = targets;
      this.open = open;
      this.left = left;
      this.isLinear = isLinear;
      Set<Integer> own = IntStream.concat(Arrays.stream(targets), Arrays.stream(open)).boxed()
          .collect(Collectors.toSet());
      this.inputs =
          needed().stream().filter(i -> !own.contains(i)).mapToInt(Integer::intValue).toArray();
    }

    @Override
    public boolean isImplicit() {
      return left.length > 0;
    }

    @Override
    public Set<Integer> needed() {
      Set<Integer> needed = new HashSet<>();
      Stream.of(values, left).flatMap(Arrays::stream).forEach(v -> needed.addAll(v.needed()));
      return needed;
    }

    /** The differences which are left with these numbers for the open values. */
    private double[] differences(double[] x, double[] numbers) {
      for (int i = 0; i < open.length; i++) {
        x[open[i]] = numbers[i];
      }
      for (int i = 0; i < values.length; i++) {
        x[targets[i]] = values[i].at(x);
      }
      double[] result = new double[left.length];
      for (int i = 0; i < left.length; i++) {
        result[i] = left[i].at(x);
      }
      return result;
    }

    @Override
    public boolean run(double[] x, double[] guess) {
      double[] numbers = new double[open.length];
      if (left.length == 0) {
        differences(x, numbers);
        return true;
      }
      for (int attempt = guess == null ? 1 : 0; attempt < (isLinear ? 2 : ATTEMPTS); attempt++) {
        for (int i = 0; i < numbers.length; i++) {
          double last = attempt == 0 ? guess[open[i]] : Double.NaN;
          numbers[i] = Math.abs(last) < NO_SOLUTION ? last
              : startOf(attempt, start[open[i]]);
        }
        double[] first = numbers.clone();
        if (iterate(x, numbers)) {
          return true;
        }
        if (attempt == 0 && !isLinear) {
          // a flow may change its direction within a few parts of 10^7
          System.arraycopy(first, 0, numbers, 0, first.length);
          if (iterate(x, numbers, FINE) || follow(x, numbers, guess)) {
            return true;
          }
        }
      }
      if (numbers.length == 1 && !isLinear) {
        // the solution of 1/x = 10^8 is only found from a number of its size
        for (int k = 1; k <= LARGEST_EXPONENT; k++) {
          for (double size : new double[] {Math.pow(10.0, -k), Math.pow(10.0, k)}) {
            for (double sign : new double[] {1.0, -1.0}) {
              numbers[0] = sign * size;
              if (iterate(x, numbers)) {
                return true;
              }
            }
          }
        }
      }
      // the integration tries a smaller step
      Arrays.fill(numbers, NO_SOLUTION);
      differences(x, numbers);
      return false;
    }

    private static final int ATTEMPTS = 6;

    /**
     * The value from which an attempt starts: the one at the start of the simulation, then the same
     * with 1 and -1 for each 0, since the slope of a kinetic term is 0 without a flow, then 0 and 1.
     */
    private static double startOf(int attempt, double start) {
      return switch (attempt) {
        case 2 -> start == 0.0 ? 1.0 : start;
        case 3 -> start == 0.0 ? -1.0 : start;
        case 4 -> 0.0;
        case 5 -> 1.0;
        default -> start;
      };
    }

    /** Follow the solution from the values at the last evaluation, in steps as small as needed. */
    private boolean follow(double[] x, double[] numbers, double[] guess) {
      double[] goal = Arrays.stream(inputs).mapToDouble(i -> x[i]).toArray();
      double[] from = Arrays.stream(inputs).mapToDouble(i -> guess[i]).toArray();
      double[] last = Arrays.stream(open).mapToDouble(i -> guess[i]).toArray();
      boolean isKnown = Stream.of(from, goal, last).flatMapToDouble(Arrays::stream)
          .allMatch(v -> Math.abs(v) < NO_SOLUTION);
      double done = 0.0;
      double step = 0.5;
      while (isKnown && done < 1.0 && step > SMALLEST_FOLLOWED) {
        double next = Math.min(1.0, done + step);
        for (int i = 0; i < inputs.length; i++) {
          x[inputs[i]] = next == 1.0 ? goal[i] : from[i] + next * (goal[i] - from[i]);
        }
        System.arraycopy(last, 0, numbers, 0, last.length);
        if (iterate(x, numbers)) {
          System.arraycopy(numbers, 0, last, 0, last.length);
          done = next;
          step *= 2;
        } else {
          step /= 4;
        }
      }
      for (int i = 0; i < inputs.length; i++) {
        x[inputs[i]] = goal[i];
      }
      return done == 1.0;
    }

    /** The slopes at the last solution. */
    private volatile double[][] lastSlopes = null;

    /** The size of the changes with which the slopes at a value less than one are calculated. */
    private static final double COARSE = 1.0;
    private static final double FINE = 1.0e-3;

    /**
     * The slopes of the differences at the open values.
     *
     * @param least a smaller value is changed as if it had this size
     */
    private double[][] slopes(double[] x, double[] numbers, double[] now, double least) {
      double[][] slopes = new double[left.length][open.length];
      if (isLinear) {
        // large values would leave rounding errors where the slope is zero
        double[] atZero = differences(x, new double[open.length]);
        for (int k = 0; k < open.length; k++) {
          double[] moved = new double[open.length];
          moved[k] = 1.0;
          double[] next = differences(x, moved);
          for (int i = 0; i < left.length; i++) {
            slopes[i][k] = next[i] - atZero[i];
          }
        }
        return slopes;
      }
      for (int k = 0; k < open.length; k++) {
        double h = 1.0e-7 * Math.max(least, Math.abs(numbers[k]));
        double[] moved = numbers.clone();
        moved[k] += h;
        double[] next = differences(x, moved);
        for (int i = 0; i < left.length; i++) {
          slopes[i][k] = (next[i] - now[i]) / h;
        }
      }
      return slopes;
    }

    /**
     * Newton's method, with smaller steps if a whole one leads away from the solution. The slopes
     * at another point are used as long as the steps get small fast with them.
     */
    private boolean iterate(double[] x, double[] numbers) {
      return iterate(x, numbers, COARSE);
    }

    private boolean iterate(double[] x, double[] numbers, double least) {
      double[] now = differences(x, numbers);
      double[][] slopes = isLinear || least != COARSE ? null : lastSlopes;
      boolean isOld = slopes != null;
      double[] delta = isOld ? solve(slopes, now) : null;
      for (int step = 0; step < MAX_STEPS; step++) {
        engine.checkTimeLimit();
        if (delta == null) {
          isOld = false;
          slopes = slopes(x, numbers, now, least);
          delta = solve(slopes, now);
          if (delta == null) {
            return false;
          }
        }
        double[] last = numbers.clone();
        double[] before = now;
        double size = size(delta, last);
        double part = 1.0;
        while (true) {
          for (int k = 0; k < numbers.length; k++) {
            numbers[k] = last[k] - part * delta[k];
          }
          now = differences(x, numbers);
          if (isLinear) {
            // the slopes have errors, and a rate which depends on the guess has no exact slopes
            double[] rest = solve(slopes, now);
            if (rest != null) {
              for (int k = 0; k < numbers.length; k++) {
                numbers[k] -= rest[k];
              }
              differences(x, numbers);
            }
            return true;
          }
          boolean isSmall = part == 1.0 && size <= 1.0e-10;
          double[] rest = isSmall && !isOld ? delta : solve(slopes, now);
          double left = rest == null ? Double.NaN : size(rest, last);
          if (isSmall && (!isOld || left <= FAST * size)) {
            if (numbers.length == 1 && now.length == 1) {
              refine(x, numbers, now[0]);
            }
            lastSlopes = slopes;
            return true;
          }
          if (left <= (isOld ? FAST : 1.0 - part / 4) * size) {
            isOld = part == 1.0 && left <= FAST * size;
            delta = isOld ? rest : null;
            break;
          }
          if (isOld) {
            System.arraycopy(last, 0, numbers, 0, last.length);
            now = before;
            delta = null;
            break;
          }
          if (part < SMALLEST_PART) {
            return false;
          }
          part /= 2;
        }
      }
      return false;
    }

    /** The part of a step which the next one with the same slopes may be. */
    private static final double FAST = 0.2;

    /** Improve a single small number, which is found up to a part of 1 and not of its own size. */
    private void refine(double[] x, double[] numbers, double now) {
      double number = numbers[0];
      for (int step = 0; step < 10 && number != 0.0 && Math.abs(number) < SMALL; step++) {
        double h = 1.0e-7 * Math.abs(number);
        double delta = now * h / (differences(x, new double[] {number + h})[0] - now);
        double next = differences(x, new double[] {number - delta})[0];
        if (!(Math.abs(next) < 0.5 * Math.abs(now))) {
          break;
        }
        number -= delta;
        now = next;
      }
      numbers[0] = number;
      differences(x, numbers);
    }

    /** The size of a step relative to the values. */
    private static double size(double[] delta, double[] values) {
      double scale = 1.0;
      double largest = 0.0;
      for (int i = 0; i < delta.length; i++) {
        scale = Math.max(scale, Math.abs(values[i]));
        largest = Math.max(largest, Math.abs(delta[i]));
      }
      return largest / scale;
    }

    private static double[] solve(double[][] a, double[] b) {
      for (int i = 0; i < a.length; i++) {
        if (!Double.isFinite(b[i]) || !Arrays.stream(a[i]).allMatch(Double::isFinite)) {
          return null;
        }
      }
      double[] x = a.length == a[0].length ? eliminated(a, b) : null;
      return x != null ? x : MinimumNormNewton.linearSolve(a, b);
    }

    /** The solution of equations with one solution, or <code>null</code>. */
    private static double[] eliminated(double[][] matrix, double[] vector) {
      int n = vector.length;
      double[][] a = new double[n][];
      double[] b = vector.clone();
      for (int i = 0; i < n; i++) {
        double largest = Arrays.stream(matrix[i]).map(Math::abs).max().orElse(0.0);
        if (largest == 0.0) {
          return null;
        }
        a[i] = Arrays.stream(matrix[i]).map(v -> v / largest).toArray();
        b[i] /= largest;
      }
      for (int k = 0; k < n; k++) {
        int pivot = k;
        for (int i = k + 1; i < n; i++) {
          if (Math.abs(a[i][k]) > Math.abs(a[pivot][k])) {
            pivot = i;
          }
        }
        double[] row = a[pivot];
        a[pivot] = a[k];
        a[k] = row;
        double entry = b[pivot];
        b[pivot] = b[k];
        b[k] = entry;
        double before = Arrays.stream(row, k, n).map(Math::abs).max().orElse(0.0);
        if (!(Math.abs(row[k]) > PIVOT_TOLERANCE * before) || before < PIVOT_TOLERANCE) {
          return null;
        }
        for (int i = k + 1; i < n; i++) {
          double factor = a[i][k] / row[k];
          if (factor != 0.0) {
            for (int l = k; l < n; l++) {
              a[i][l] -= factor * row[l];
            }
            b[i] -= factor * b[k];
          }
        }
      }
      for (int i = n - 1; i >= 0; i--) {
        for (int l = i + 1; l < n; l++) {
          b[i] -= a[i][l] * b[l];
        }
        b[i] /= a[i][i];
      }
      return b;
    }
  }

  /** The values for some arguments, as far as they were needed. */
  private final class Known {
    private final double[] numbers;
    private final double[] x = new double[slots.size()];
    /** The values for the arguments before. */
    private final double[] guess;
    private final boolean[] isDone = new boolean[steps.size()];
    /** The steps whose equations have no solution. */
    private final BitSet unsolved = new BitSet();

    /** @param last the values for the arguments before, or <code>null</code> */
    Known(double[] numbers, Known last) {
      this.numbers = numbers;
      Arrays.fill(x, Double.NaN);
      System.arraycopy(numbers, 1, x, 0, numbers.length - 1);
      this.guess = last == null ? null : last.latest();
    }

    boolean isFor(double[] others) {
      return Arrays.equals(numbers, 1, numbers.length, others, 1, others.length);
    }

    private synchronized double[] latest() {
      double[] values = x.clone();
      for (int i = 0; guess != null && i < values.length; i++) {
        if (!(Math.abs(values[i]) < NO_SOLUTION)) {
          values[i] = guess[i];
        }
      }
      return values;
    }

    /** Whether equations which the value needs have no solution, after it was computed. */
    synchronized boolean isUnsolved(int slot) {
      return Arrays.stream(stepsTo(slot)).anyMatch(unsolved::get);
    }

    synchronized boolean isSolved() {
      return unsolved.isEmpty();
    }

    /** Take the values which don't depend on the arguments with other numbers. */
    void reuse(Known other) {
      BitSet changed = new BitSet();
      for (int i = 0; i < arguments.size(); i++) {
        if (x[i] != other.numbers[i + 1]) {
          changed.set(i);
        }
      }
      synchronized (other) {
        for (int i = 0; i < isDone.length; i++) {
          if (!isDone[i] && other.isDone[i] && !uses()[i].intersects(changed)) {
            for (int slot : targets.get(i)) {
              x[slot] = other.x[slot];
            }
            unsolved.set(i, other.unsolved.get(i));
            isDone[i] = true;
          }
        }
      }
    }

    synchronized double value(int slot) {
      for (int i : stepsTo(slot)) {
        if (!isDone[i]) {
          unsolved.set(i, !steps.get(i).run(x, guess));
          isDone[i] = true;
        }
      }
      return x[slot];
    }
  }

  /** The numbers of the arguments on which each step depends. */
  private volatile BitSet[] uses = null;

  private BitSet[] uses() {
    BitSet[] result = uses;
    if (result == null) {
      result = new BitSet[steps.size()];
      for (int i = 0; i < result.length; i++) {
        result[i] = new BitSet();
        for (int slot : steps.get(i).needed()) {
          Integer step = stepOf.get(slot);
          if (step == null) {
            result[i].set(slot);
          } else if (step != i) {
            result[i].or(result[step]);
          }
        }
      }
      uses = result;
    }
    return result;
  }

  private final Map<Integer, int[]> stepsTo = new ConcurrentHashMap<>();

  /** The steps which a value needs, in their order. */
  private int[] stepsTo(int slot) {
    int[] known = stepsTo.get(slot);
    if (known == null) {
      BitSet needed = new BitSet();
      if (stepOf.containsKey(slot)) {
        needed.set(stepOf.get(slot));
      }
      for (int i = needed.length() - 1; i >= 0; i = needed.previousSetBit(i - 1)) {
        steps.get(i).needed().stream().map(stepOf::get).filter(Objects::nonNull)
            .forEach(needed::set);
      }
      known = needed.stream().toArray();
      stepsTo.put(slot, known);
    }
    return known;
  }

  /**
   * The function of the number of a value and of the arguments, which gives the value in numbers.
   */
  private final class Solution extends AbstractCoreFunctionEvaluator implements MachineFunction {
    /**
     * The number of points whose values are kept. The search for the events goes through the same
     * points of a step for one event after the other.
     */
    private static final int POINTS = 200;
    /** The number of the latest points from which values are copied. */
    private static final int REUSED = 4;

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine evalEngine) {
      double[] numbers = new double[ast.argSize()];
      for (int i = 0; i < numbers.length; i++) {
        IExpr value = ast.get(i + 1);
        if (!value.isReal()) {
          // the function of a result gets its arguments unevaluated
          value = evalEngine.evalN(value);
          if (!value.isReal()) {
            return F.NIL;
          }
        }
        numbers[i] = value.evalf();
      }
      double value = machineValue(numbers);
      return Double.isNaN(value) ? S.Indeterminate : F.num(value);
    }

    @Override
    public double machineValue(double[] numbers) {
      List<Known> points = lastPoints.get();
      Known known = null;
      for (Known point : points) {
        if (point.isFor(numbers)) {
          known = point;
          break;
        }
      }
      if (known == null) {
        numberOfPoints.incrementAndGet();
        Known before = isFinished ? onPath(numbers) : null;
        known = new Known(numbers.clone(), before != null ? before : similar(points, numbers));
        points.stream().limit(REUSED).forEach(known::reuse);
        if (!isFinished) {
          addToPath(known);
        }
        List<Known> next = new ArrayList<>(POINTS);
        next.add(known);
        for (int i = 0; i < Math.min(points.size(), POINTS - 1); i++) {
          // the search may find a solution from other values later
          if (i < REUSED || points.get(i).isSolved()) {
            next.add(points.get(i));
          }
        }
        lastPoints.set(next);
      }
      int slot = (int) numbers[0];
      double value = known.value(slot);
      return isFinished && known.isUnsolved(slot) ? Double.NaN : value;
    }
  }
}
