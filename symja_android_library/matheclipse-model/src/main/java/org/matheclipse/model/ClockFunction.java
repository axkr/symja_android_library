package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MinimumNormNewton;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.ClockedPartitions.Partition;
import org.matheclipse.model.FlatModel.Relation;
import org.matheclipse.model.FlatModel.Variable;

/**
 * The new values of clocked variables at a tick, as a function of numbers. The arguments are the
 * number of the variable, its last value, and the values on which the equations depend: the last
 * ones of other variables, the samples, the time and the parameters.
 */
final class ClockFunction extends AbstractCoreFunctionEvaluator {

  private final FlatModel model;
  private final List<Partition> partitions;
  /** The variables which get a value, in the order of the results. */
  private final List<Variable> variables;
  private final EvalEngine engine;

  /** The positions of all values by their expressions, with the ones of the arguments first. */
  private final Map<IExpr, Integer> slots = new LinkedHashMap<>();
  /** The arguments, and whether they are integers. */
  private final List<IExpr> arguments = new ArrayList<>();
  private final List<Boolean> isInteger = new ArrayList<>();
  private final Map<Partition, Expression> elapsed = new HashMap<>();
  private final Map<List<Boolean>, List<Step>> plans = new ConcurrentHashMap<>();

  /** The arguments of a call, and the values of all variables for them. */
  private record Results(IAST arguments, IExpr[] values) {
  }

  /** The last call: there is one for each variable, with the same arguments. */
  private final AtomicReference<Results> last = new AtomicReference<>();

  /**
   * @param count the variable with the number of the last tick
   * @param samples the values of expressions outside of the clocked parts, by their symbols
   */
  ClockFunction(FlatModel model, List<Partition> partitions, Variable count,
      List<Variable> variables, Map<ISymbol, IExpr> samples, EvalEngine engine) {
    this.model = model;
    this.partitions = partitions;
    this.variables = variables;
    this.engine = engine;
    addArgument(before(count), before(count), true);
    boolean isSingle =
        partitions.stream().allMatch(p -> p.period == 1 && p.first == 0);
    Set<Variable> own = new HashSet<>(variables);
    for (Partition partition : partitions) {
      Stream<IExpr> all = Stream
          .of(partition.equations, partition.steps, partition.initialEquations)
          .flatMap(List::stream).flatMap(e -> Stream.of(e.lhs(), e.rhs()));
      Stream.concat(all, Stream.of(partition.elapsed)).forEach(expr -> keys(expr).forEach(key -> {
        Variable variable = model.variableOf(key);
        if (key.isAST(FlatModel.PRE, 2)) {
          addArgument(key, key, model.variableOf(key.first()).isInteger());
        } else if (variable != null && own.contains(variable)) {
          if (!isSingle && !partition.variables.contains(variable)) {
            // its clock may not tick at the same time
            addArgument(before(variable), before(variable), variable.isInteger());
          }
        } else if (samples.containsKey(key)) {
          IExpr sample = FlatModel.withoutPre(samples.get(key));
          addArgument(key, samples.get(key), sample.isAST(S.Boole)
              || model.variableOf(sample) != null && model.variableOf(sample).isInteger());
        } else if (!isLocal(key)) {
          addArgument(key, key, variable != null && variable.isInteger());
        }
      }));
    }
    for (Partition partition : partitions) {
      slots.put(partition.isFirst, slots.size());
      slots.put(partition.sinceLast, slots.size());
      elapsed.put(partition, new Expression(partition.elapsed));
    }
    variables.forEach(variable -> slots.put(model.valueOf(variable), slots.size()));
  }

  private IExpr before(Variable variable) {
    return F.unaryAST1(FlatModel.PRE, model.valueOf(variable));
  }

  private void addArgument(IExpr key, IExpr argument, boolean isIntegral) {
    if (!slots.containsKey(key)) {
      slots.put(key, slots.size());
      arguments.add(argument);
      isInteger.add(isIntegral);
    }
  }

  private boolean isLocal(IExpr key) {
    return partitions.stream().anyMatch(p -> key.equals(p.isFirst) || key.equals(p.sinceLast));
  }

  /** The parts of an expression which have a value at a tick. */
  private Set<IExpr> keys(IExpr expr) {
    Set<IExpr> keys = new LinkedHashSet<>();
    collect(expr, keys);
    return keys;
  }

  private void collect(IExpr expr, Set<IExpr> keys) {
    if (expr.isAST(FlatModel.PRE, 2) || model.variableOf(expr) != null
        || expr.isSymbol() && !expr.isBuiltInSymbol()) {
      keys.add(expr);
    } else if (expr.isAST()) {
      ((IAST) expr).forEach(x -> collect(x, keys));
    }
  }

  /** The new values of the variables as calls of this function. */
  List<Relation> assignments() {
    ISymbol head = F.localFunction("tick", this);
    List<Relation> result = new ArrayList<>();
    for (Variable variable : variables) {
      IASTAppendable call = F.ast(head, arguments.size() + 2);
      call.append(result.size());
      call.append(before(variable));
      arguments.forEach(call::append);
      result.add(new Relation(model.valueOf(variable), call));
    }
    return result;
  }

  // ------------------------------------------------------------------------------ evaluation

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine evalEngine) {
    IASTAppendable numbers = F.ListAlloc(ast.argSize());
    IASTAppendable values = F.ListAlloc(ast.argSize());
    for (int i = 1; i < ast.size(); i++) {
      IExpr value = ast.get(i);
      if (!value.isReal()) {
        value = evalEngine.evalN(value);
      }
      if (!value.isReal() && !value.isTrue() && !value.isFalse() && !value.isString()) {
        return F.NIL;
      }
      numbers.append(value);
      if (i > 2) {
        values.append(value);
      }
    }
    Results results = last.get();
    if (results == null || !values.equals(results.arguments)) {
      results = new Results(values, results(values));
      last.set(results);
    }
    IExpr result = results.values[ast.arg1().toIntDefault()];
    return result == null ? numbers.arg2() : result;
  }

  /** @return an array with the value <code>null</code> for each variable whose clock doesn't tick */
  private IExpr[] results(IAST values) {
    engine.checkTimeLimit();
    State state = new State(slots.size());
    for (int i = 0; i < arguments.size(); i++) {
      state.set(i, isInteger.get(i) ? F.ZZ(Math.round(values.get(i + 1).evalf()))
          : values.get(i + 1));
    }
    long tick = Math.round(state.numbers[0]) + 1;
    List<Boolean> key = new ArrayList<>();
    for (Partition partition : partitions) {
      long later = tick - partition.first;
      key.add(later >= 0 && later % partition.period == 0);
      key.add(later == 0);
      state.set(slots.get(partition.isFirst), later == 0 ? F.C1 : F.C0);
      state.set(slots.get(partition.sinceLast), F.num(elapsed.get(partition).value(state)));
      if (later < 0 || later % partition.period != 0) {
        for (Variable variable : partition.variables) {
          Integer last = slots.get(before(variable));
          if (last != null) {
            state.set(slots.get(model.valueOf(variable)), state.exprs[last]);
          }
        }
      }
    }
    plans.computeIfAbsent(key, ticks -> new Plan(ticks).steps()).forEach(step -> step.run(state));
    IExpr[] results = new IExpr[variables.size()];
    int first = slots.size() - variables.size();
    for (int i = 0; i < partitions.size(); i++) {
      if (key.get(2 * i)) {
        for (Variable variable : partitions.get(i).variables) {
          int slot = slots.get(model.valueOf(variable));
          results[slot - first] = state.exprs[slot];
        }
      }
    }
    return results;
  }

  /** The values at a tick. */
  private static final class State {
    final double[] numbers;
    final IExpr[] exprs;

    State(int size) {
      numbers = new double[size];
      exprs = new IExpr[size];
      Arrays.fill(numbers, Double.NaN);
    }

    void set(int slot, IExpr value) {
      exprs[slot] = value;
      numbers[slot] = value.isReal() ? value.evalf() : Double.NaN;
    }
  }

  /** An expression whose value is computed for each tick. */
  private final class Expression {
    private final IExpr expr;
    private final IExpr[] keys;
    private final MachineExpression machine;

    Expression(IExpr expr) {
      this.expr = expr;
      this.keys = keys(expr).stream().filter(slots::containsKey).toArray(IExpr[]::new);
      this.machine = MachineExpression.compile(expr, keys, engine);
    }

    double value(State state) {
      if (machine != null) {
        double[] x = new double[keys.length];
        for (int i = 0; i < x.length; i++) {
          x[i] = state.numbers[slots.get(keys[i])];
        }
        double value = machine.value(x);
        if (!Double.isNaN(value)) {
          return value;
        }
      }
      return engine.evalN(FlatModel.zeroOrOne(engine.evaluate(known(state)))).evalfNaN();
    }

    /** The expression with the numbers which are known already. */
    IExpr known(State state) {
      return FlatModel.replace(expr, x -> {
        Integer slot = slots.get(x);
        return slot == null || state.exprs[slot] == null ? F.NIL : state.exprs[slot];
      });
    }
  }

  // ------------------------------------------------------------------------ the order of steps

  /** Computes the values of some variables. */
  private interface Step {
    void run(State state);
  }

  private void set(State state, Variable variable, double value) {
    if (!Double.isFinite(value)) {
      throw FlatModel.unsupported("the clocked variable " + variable.name + " of " + model.name
          + " has no value at a tick");
    }
    state.set(slots.get(model.valueOf(variable)),
        variable.isInteger() ? F.ZZ(Math.round(value)) : F.num(value));
  }

  /** The steps for a tick, for the parts whose clocks tick, and for which it is the first time. */
  private final class Plan {
    private final List<Relation> equations = new ArrayList<>();
    /** The variables which an equation contains. */
    private final List<Set<Variable>> uses = new ArrayList<>();
    private final Set<Variable> open = new LinkedHashSet<>();
    private final Map<Variable, Integer> matched = new HashMap<>();
    /** The number of the equations before the ones which may be left out. */
    private int needed;

    /** @param ticks two values for each part: whether its clock ticks, and whether that is new */
    Plan(List<Boolean> ticks) {
      List<Relation> optional = new ArrayList<>();
      for (int i = 0; i < partitions.size(); i++) {
        if (ticks.get(2 * i)) {
          Partition partition = partitions.get(i);
          open.addAll(partition.variables);
          equations.addAll(partition.equations);
          if (ticks.get(2 * i + 1) && !partition.initialEquations.isEmpty()) {
            equations.addAll(partition.initialEquations);
            optional.addAll(partition.steps);
          } else {
            equations.addAll(partition.steps);
          }
        }
      }
      needed = equations.size();
      equations.addAll(optional);
      for (Relation equation : equations) {
        Set<Variable> used = new LinkedHashSet<>();
        Stream.of(equation.lhs(), equation.rhs()).flatMap(side -> keys(side).stream())
            .map(model::variableOf).filter(open::contains).forEach(used::add);
        uses.add(used);
      }
    }

    private Variable alone(IExpr side, IExpr other) {
      Variable variable = model.variableOf(side);
      return open.contains(variable) && !keys(other).contains(side) ? variable : null;
    }

    List<Step> steps() {
      match();
      List<Step> steps = new ArrayList<>();
      for (List<Integer> block : blocks()) {
        List<Variable> unknowns = new ArrayList<>();
        matched.forEach((variable, equation) -> {
          if (block.contains(equation)) {
            unknowns.add(variable);
          }
        });
        steps.add(step(block, unknowns));
      }
      return steps;
    }

    /** Find an equation for each variable. */
    private void match() {
      boolean[] isUsed = new boolean[equations.size()];
      for (int i = 0; i < needed; i++) {
        Relation equation = equations.get(i);
        Variable lhs = alone(equation.lhs(), equation.rhs());
        Variable rhs = alone(equation.rhs(), equation.lhs());
        Variable variable = lhs != null && !matched.containsKey(lhs) ? lhs
            : rhs != null && !matched.containsKey(rhs) ? rhs : null;
        if (variable != null) {
          matched.put(variable, i);
          isUsed[i] = true;
        }
      }
      for (int i = 0; i < equations.size(); i++) {
        if (!isUsed[i] && !augment(i, new HashSet<>()) && i < needed) {
          throw FlatModel.unsupported("too many equations for the clocked variables of "
              + model.name + ": " + equations.get(i).lhs() + " = " + equations.get(i).rhs());
        }
      }
      for (Variable variable : open) {
        if (!matched.containsKey(variable)) {
          throw FlatModel.unsupported("no equation for the clocked variable " + variable.name
              + " of " + model.name);
        }
      }
    }

    private boolean augment(int equation, Set<Variable> seen) {
      for (Variable variable : uses.get(equation)) {
        if (seen.add(variable)) {
          Integer other = matched.get(variable);
          if (other == null || augment(other, seen)) {
            matched.put(variable, equation);
            return true;
          }
        }
      }
      return false;
    }

    /** The equations which have to be solved together, each block after the ones it needs. */
    private List<List<Integer>> blocks() {
      List<int[]> next = uses.stream()
          .map(used -> used.stream().mapToInt(matched::get).toArray()).toList();
      List<List<Integer>> blocks = StronglyConnected.components(next);
      blocks.removeIf(block -> !matched.containsValue(block.get(0)));
      return blocks;
    }

    private Step step(List<Integer> block, List<Variable> unknowns) {
      if (block.size() == 1) {
        Relation equation = equations.get(block.get(0));
        Variable variable = unknowns.get(0);
        IExpr value = model.valueOf(variable);
        if (value.equals(equation.lhs()) && alone(value, equation.rhs()) != null) {
          return assignment(variable, equation.rhs());
        }
        if (value.equals(equation.rhs()) && alone(value, equation.lhs()) != null) {
          return assignment(variable, equation.lhs());
        }
      }
      return system(block.stream().map(equations::get).toList(), unknowns);
    }

    private Step assignment(Variable variable, IExpr value) {
      Expression expression = new Expression(value);
      return state -> set(state, variable, expression.value(state));
    }

    /** Solve equations for their variables, at once if they are linear. */
    private Step system(List<Relation> system, List<Variable> unknowns) {
      int n = unknowns.size();
      IExpr[] symbols = new IExpr[n];
      IASTAppendable toSymbols = F.ListAlloc(n);
      IASTAppendable toZero = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        symbols[i] = FlatModel.newSymbol("z");
        toSymbols.append(F.Rule(model.valueOf(unknowns.get(i)), symbols[i]));
        toZero.append(F.Rule(symbols[i], F.C0));
      }
      Expression[] differences = new Expression[n];
      Expression[][] factors = new Expression[n][n];
      Expression[] rest = new Expression[n];
      boolean isLinear = true;
      for (int i = 0; i < n; i++) {
        // the last values have the same names inside
        IExpr difference = FlatModel.replace(
            F.Subtract(system.get(i).lhs(), system.get(i).rhs()),
            x -> x.isAST(FlatModel.PRE, 2) ? x : replaced(x, toSymbols));
        differences[i] = new Expression(difference);
        for (int k = 0; k < n && isLinear; k++) {
          IExpr factor = engine.evaluate(F.D(difference, symbols[k]));
          isLinear = factor.isFree(x -> Arrays.asList(symbols).contains(x), false);
          factors[i][k] = isLinear ? new Expression(factor) : null;
        }
        rest[i] = isLinear ? new Expression(F.subst(difference, toZero)) : null;
      }
      if (isLinear) {
        return state -> {
          double[][] a = new double[n][n];
          double[] b = new double[n];
          for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
              a[i][k] = factors[i][k].value(state);
            }
            b[i] = -rest[i].value(state);
          }
          setAll(state, unknowns, MinimumNormNewton.linearSolve(a, b));
        };
      }
      return state -> {
        IExpr[] open = new IExpr[n];
        double[] start = new double[n];
        for (int i = 0; i < n; i++) {
          open[i] = engine.evaluate(differences[i].known(state));
          Integer last = slots.get(before(unknowns.get(i)));
          start[i] = last == null || Double.isNaN(state.numbers[last]) ? 0.0
              : state.numbers[last];
        }
        setAll(state, unknowns, MinimumNormNewton.solve(open, symbols, start, engine));
      };
    }

    private IExpr replaced(IExpr expr, IAST toSymbols) {
      int i = toSymbols.indexOf(rule -> rule.first().equals(expr));
      return i > 0 ? toSymbols.get(i).second() : F.NIL;
    }

    private void setAll(State state, List<Variable> unknowns, double[] values) {
      if (values == null) {
        throw FlatModel.unsupported("the equations of the clocked variable "
            + unknowns.get(0).name + " of " + model.name + " have no solution at a tick");
      }
      for (int i = 0; i < values.length; i++) {
        set(state, unknowns.get(i), values[i]);
      }
    }
  }
}
