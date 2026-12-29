package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ParametricFunctionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.FlatModel.Parameter;
import org.matheclipse.model.FlatModel.Reaction;
import org.matheclipse.model.FlatModel.Relation;
import org.matheclipse.model.FlatModel.Variable;

/**
 * The numerical simulation of a model with <code>NDSolve</code>.
 *
 * <p>
 * An equation <code>v = expr</code> defines the variable <code>v</code>, which is replaced
 * everywhere else. <code>NDSolve</code> gets the differential equations which are left, the
 * algebraic equations which define no variable directly, and a <code>WhenEvent</code> for each
 * branch of a <code>when</code> equation; the variables which only events change are its discrete
 * variables. The defined variables are functions of its solution.
 */
final class Simulation {

  /** Two times closer than this, relative to their size, are the same. */
  private static final double SAME_TIME = 1.0e-9;

  /** The number of points of a simulation without an equation which has to be solved. */
  private static final int SAMPLES = 101;

  /** Marks the event which terminates a simulation. */
  private static final String TERMINATED = "Terminated";

  /** What a simulation is started with. */
  static final class Settings {
    /** The values of parameters, by symbols or Modelica names. */
    final Map<IExpr, IExpr> parameterValues = new LinkedHashMap<>();
    final Map<IExpr, IExpr> initialValues = new LinkedHashMap<>();
    /** Functions of the time, or constant values; the keys may be the numbers of the inputs. */
    final Map<IExpr, IExpr> inputs = new LinkedHashMap<>();
    /** The time range, <code>null</code> for the one of the model. */
    IExpr from = null;
    IExpr to = null;
    /** The options for <code>NDSolve</code>. */
    IAST options = F.CEmptyList;
  }

  private final FlatModel model;
  private final Settings settings;
  private final EvalEngine engine;
  private final IExpr from;
  private final IExpr to;

  /** The parameters and start values which stay symbols, for a parametric simulation. */
  private final IASTAppendable symbolic = F.ListAlloc();

  /** The values of the parameters. */
  private final Map<String, IExpr> parameterValues = new LinkedHashMap<>();
  private final IASTAppendable parameterRules = F.ListAlloc();

  /** The variables by the value <code>x(t)</code>. */
  private final Map<IExpr, Variable> byValue = new HashMap<>();
  /** The expressions of the variables which an equation defines, by <code>x(t)</code>. */
  private final Map<IExpr, IExpr> definitions = new LinkedHashMap<>();
  private final List<Relation> equations = new ArrayList<>();
  private final List<Relation> conditions = new ArrayList<>();
  /** The branches of each <code>when</code> equation; only the first one which triggers runs. */
  private final List<List<Reaction>> reactions = new ArrayList<>();
  /** The branches which run at the start if their condition is true. */
  private final List<Reaction> starts = new ArrayList<>();
  /** The symbols for the values <code>x(t)</code> before the events at the same time. */
  private final Map<IExpr, ISymbol> before = new LinkedHashMap<>();
  /** The variables which only events change. */
  private final Set<Variable> discrete = new LinkedHashSet<>();
  /** The variables which are left after the definitions, without the discrete ones. */
  private final List<Variable> unknowns = new ArrayList<>();
  /** The expressions of the derivatives <code>x'(t)</code>, as far as they are known. */
  private final IASTAppendable rates = F.ListAlloc();
  /** The initial values of the states and discrete variables. */
  private final Map<Variable, IExpr> initial = new LinkedHashMap<>();
  /** Conditions for the initial values which <code>NDSolve</code> has to solve. */
  private final List<Relation> openConditions = new ArrayList<>();
  /** Whether an event terminated the simulation. */
  private boolean isTerminated = false;
  /** Whether the inputs stay functions of the time without a value. */
  private final boolean isOpen;

  Simulation(FlatModel model, Settings settings, List<IExpr> parametric, EvalEngine engine) {
    this(model, settings, parametric, false, engine);
    initialValues();
  }

  /**
   * The equations of a model whose inputs <code>u(t)</code> are open, without initial values. They
   * can't be simulated.
   */
  static Simulation withOpenInputs(FlatModel model, Settings settings, EvalEngine engine) {
    return new Simulation(model, settings, List.of(), true, engine);
  }

  private Simulation(FlatModel model, Settings settings, List<IExpr> parametric, boolean isOpen,
      EvalEngine engine) {
    this.model = model;
    this.settings = settings;
    this.isOpen = isOpen;
    this.engine = engine;
    IAST range = range(model.experiment, settings, engine);
    this.from = range.arg1();
    this.to = range.arg2();
    overwrite(parametric);
    parameters();
    prepare();
    eliminate();
  }

  // ------------------------------------------------------------------- the reduced equations

  FlatModel model() {
    return model;
  }

  /** The time at the start. */
  IExpr startTime() {
    return from;
  }

  /** The time at the end. */
  IExpr endTime() {
    return to;
  }

  /** The equations which are left after the definitions of variables. */
  List<Relation> equations() {
    return equations;
  }

  /** The unknowns of the equations whose derivative occurs in them. */
  List<Variable> stateVariables() {
    Set<IExpr> states = states();
    return unknowns.stream().filter(v -> states.contains(model.valueOf(v))).toList();
  }

  /** The unknowns of the equations whose derivative doesn't occur in them. */
  List<Variable> algebraicVariables() {
    Set<IExpr> states = states();
    return unknowns.stream().filter(v -> !states.contains(model.valueOf(v))).toList();
  }

  Set<Variable> discreteVariables() {
    return discrete;
  }

  /** The value of a variable in terms of the ones in the equations. */
  IExpr definition(Variable variable) {
    IExpr value = model.valueOf(variable);
    return definitions.getOrDefault(value, value);
  }

  /** The rules <code>x'(t) -> expression</code> of the equations which are solved for a rate. */
  IAST rates() {
    return rates;
  }

  /** The value of a parameter, or <code>null</code>. */
  IExpr parameterValue(String name) {
    return parameterValues.get(name);
  }

  /** The conditions for the initial values which are left to <code>NDSolve</code>. */
  List<Relation> openConditions() {
    return openConditions;
  }

  /** The conditions of the events. */
  List<IExpr> conditions() {
    return reactions.stream().flatMap(List::stream).map(Reaction::condition).toList();
  }

  boolean hasEvents() {
    return !reactions.isEmpty();
  }

  /** The values of the states and discrete variables at the start. */
  Map<Variable, IExpr> initialPoint() {
    return initial;
  }

  /**
   * The range of time <code>{tmin, tmax}</code> of a simulation. Nothing else of the model has to be
   * known, such as the values of its parameters.
   *
   * @param experiment the settings of the model, which count if there are no other ones
   */
  static IAST range(Map<String, String> experiment, Settings settings, EvalEngine engine) {
    String start = experiment.get("StartTime");
    IExpr from = settings.from != null ? settings.from
        : start == null ? F.C0 : time(start, engine);
    String stop = experiment.get("StopTime");
    IExpr to = settings.to != null ? settings.to
        : stop == null ? engine.evaluate(F.Plus(from, F.C1)) : time(stop, engine);
    IAST range = F.List(from, to);
    if (!(from.isRealResult() && to.isRealResult() && from.evalf() < to.evalf())) {
      throw FlatModel.unsupported("not a range of time: " + range);
    }
    return range;
  }

  private static IExpr time(String text, EvalEngine engine) {
    return engine.evaluate(ModelicaParser.parseExpression(text, F.NIL, (name, order) -> {
      throw FlatModel.unsupported("not a time: " + name);
    }));
  }

  // ---------------------------------------------------------------------------------- names

  /**
   * The Modelica name of a variable or parameter which is given as a string or a symbol.
   *
   * @return <code>null</code> if none of the names is meant
   */
  static String nameOf(IExpr key, Set<String> names, EvalEngine engine) {
    if (key.isString()) {
      return names.contains(key.toString()) ? key.toString() : null;
    }
    if (!key.isSymbol() && !ModelicaNames.isName(key)) {
      return null;
    }
    String name = ModelicaNames.identifier(key);
    for (String candidate : List.of(name, name + "_")) {
      if (names.contains(candidate)) {
        return candidate;
      }
    }
    String match = null;
    if (engine.isRelaxedSyntax()) {
      // this syntax doesn't keep the case of a symbol
      for (String candidate : names) {
        if (candidate.equalsIgnoreCase(name)) {
          if (match != null) {
            return null;
          }
          match = candidate;
        }
      }
    }
    return match;
  }

  /** The names <code>y[1], y[2], ...</code> of the elements of an array <code>y</code>. */
  static List<String> elementsOf(IExpr key, Set<String> names) {
    if (!key.isString() && !key.isSymbol() && !ModelicaNames.isName(key)) {
      return List.of();
    }
    String array = (key.isString() ? key.toString() : ModelicaNames.identifier(key)) + "[";
    return names.stream().filter(name -> name.startsWith(array)
        && name.indexOf(']', array.length()) == name.length() - 1).toList();
  }

  private Variable variable(IExpr key) {
    String name = nameOf(key, model.variables.keySet(), engine);
    if (name == null) {
      List<String> elements = elementsOf(key, model.variables.keySet());
      name = elements.size() == 1 ? elements.get(0) : null;
    }
    if (name == null) {
      throw FlatModel.unsupported("the model " + model.name + " has no variable " + key);
    }
    return model.variables.get(name);
  }

  // ------------------------------------------------------------------------- given values

  /** Use the given values in place of the ones in the model. */
  private void overwrite(List<IExpr> parametric) {
    settings.parameterValues.forEach((key, given) -> {
      Map<String, IExpr> values = model.elements(key, given, model.parameters.keySet());
      if (values == null || values.keySet().stream()
          .anyMatch(name -> model.parameters.get(name).isConstant)) {
        throw FlatModel.unsupported("the model " + model.name + " has no parameter " + key);
      }
      values.forEach((name, value) -> {
        Parameter parameter = model.parameters.get(name);
        checkOpen(parameter, value);
        parameter.value = value;
      });
    });
    settings.initialValues.forEach((key, given) -> {
      Map<String, IExpr> values =
          given.isList() ? model.elements(key, given, model.variables.keySet()) : null;
      if (values == null) {
        start(variable(key), given);
      } else {
        values.forEach((name, value) -> start(model.variables.get(name), value));
      }
    });
    for (IExpr key : parametric) {
      String name = nameOf(key, model.parameters.keySet(), engine);
      if (name != null && !model.parameters.get(name).isConstant) {
        Parameter parameter = model.parameters.get(name);
        checkOpen(parameter, parameter.symbol);
        parameter.value = parameter.symbol;
        symbolic.append(parameter.symbol);
      } else {
        Variable variable = variable(key);
        ISymbol symbol = FlatModel.newSymbol(variable.symbol.getSymbolName() + "_start");
        start(variable, symbol);
        symbolic.append(symbol);
      }
    }
  }

  /** Check that the equations weren't made for another value of a parameter. */
  private void checkOpen(Parameter parameter, IExpr value) {
    if (parameter.known != null
        && !engine.evalTrue(F.Equal(parameter.known, engine.evaluate(value)))) {
      throw FlatModel.unsupported("the equations of " + model.name + " depend on the parameter "
          + parameter.name + ", which can only be changed in the model");
    }
  }

  private static void start(Variable variable, IExpr value) {
    variable.start = value;
    variable.isFixed = true;
  }

  /** Find the values of the parameters, which may depend on each other. */
  private void parameters() {
    Set<ISymbol> open = new LinkedHashSet<>();
    model.parameters.values().forEach(p -> open.add(p.symbol));
    symbolic.forEach(open::remove);
    boolean isChanged = true;
    while (isChanged) {
      isChanged = false;
      for (Map.Entry<String, Parameter> entry : model.parameters.entrySet()) {
        Parameter parameter = entry.getValue();
        if (parameter.value == null || parameterValues.containsKey(entry.getKey())) {
          continue;
        }
        IExpr value = F.subst(parameter.value, parameterRules);
        if (value.isFree(x -> open.contains(x), false)) {
          value = engine.evaluate(value);
          boolean isValue = value.isTrue() || value.isFalse() || value.isString()
              || isNumber(value);
          if (!isValue) {
            throw FlatModel
                .unsupported("the value of " + entry.getKey() + " isn't a number: " + value);
          }
          parameterValues.put(entry.getKey(), value);
          open.remove(parameter.symbol);
          if (!value.equals(parameter.symbol)) {
            parameterRules.append(F.Rule(parameter.symbol, value));
          }
          isChanged = true;
        }
      }
    }
  }

  /** Whether a value is a number once the symbolic parameters have values. */
  private boolean isNumber(IExpr value) {
    return symbolic.isEmpty() ? value.isRealResult() || value.isNumericFunction(true)
        : value.isNumericFunction(x -> symbolic.contains(x) ? "" : null);
  }

  /** The expression with the values of the parameters. */
  private IExpr withParameters(IExpr expr) {
    IExpr result = evaluate(F.subst(expr, parameterRules));
    for (Map.Entry<String, Parameter> entry : model.parameters.entrySet()) {
      if (!parameterValues.containsKey(entry.getKey())
          && !result.isFree(entry.getValue().symbol)) {
        throw FlatModel.unsupported("the parameter " + entry.getKey() + " has no value");
      }
    }
    return result;
  }

  /**
   * Evaluate an expression, in which <code>Boole(c) > 1/2</code> stands for <code>c</code> and so
   * does <code>c > 1/2</code> for a truth value <code>c</code>.
   */
  private IExpr evaluate(IExpr expr) {
    return engine.evaluate(F.subst(expr, x -> {
      if (!x.isAST(S.Greater, 3) || !x.second().equals(F.C1D2)) {
        return F.NIL;
      }
      IExpr value = x.first();
      return value.isAST(S.Boole, 2) ? value.first()
          : value.isTrue() || value.isFalse() ? value : F.NIL;
    }));
  }

  private IExpr replace(IExpr expr, IAST rules) {
    IExpr result = F.subst(expr, rules);
    return result == expr ? expr : evaluate(result);
  }

  // ------------------------------------------------------------------------- the equations

  /**
   * The conditions one of which becomes true when an integer changes, for
   * {@link FlatModel#CHANGE}; another condition stays as it is.
   *
   * @param last gets the variable with the value of the integer at the last event, which needs an
   *        assignment in each branch
   */
  private List<IExpr> jumps(IExpr trigger, Map<IExpr, IExpr> last) {
    if (!trigger.isAST(FlatModel.CHANGE, 2)) {
      return List.of(trigger);
    }
    IExpr value = trigger.first();
    if (byValue.containsKey(value) && discrete.contains(byValue.get(value))) {
      return List.of(F.Unequal(value, last.computeIfAbsent(value, this::lastValue)));
    }
    // An event sees the value of an equation before its jump. One of the binary digits changes.
    List<IExpr> conditions = new ArrayList<>();
    for (int digit = 0; digit < DIGITS; digit++) {
      IExpr rest = F.Mod(value, F.ZZ(1L << digit + 1));
      IExpr bound = F.QQ((1L << digit + 1) - 1, 2);
      conditions.add(F.Greater(rest, bound));
      conditions.add(F.Less(rest, bound));
    }
    return conditions;
  }

  /** A new discrete variable, which has the value of an integer at the start and after events. */
  private IExpr lastValue(IExpr value) {
    Variable last = new Variable("last", "Integer", false, false);
    IExpr before = model.valueOf(last);
    byValue.put(before, last);
    discrete.add(last);
    conditions.add(new Relation(before, value));
    return before;
  }

  /**
   * Use the values of the parameters which the initial equations give directly, as in
   * <code>t0 = time</code>. The times of a sample may depend on them.
   *
   * @param open the initial equations; the ones which are used are removed
   */
  private void holdValues(List<Relation> open) {
    boolean isChanged = true;
    while (isChanged) {
      isChanged = open.removeIf(condition -> {
        for (int i = 0; i < 2; i++) {
          IExpr symbol = i == 0 ? condition.lhs() : condition.rhs();
          Variable variable = byValue.get(symbol);
          if (variable != null && variable.isHeld && !variable.isFixed) {
            IExpr value = engine.evaluate(F.subst(
                F.subst(i == 0 ? condition.rhs() : condition.lhs(), parameterRules),
                x -> x.equals(model.time) ? from : F.NIL));
            if (isNumber(value)) {
              variable.start = value;
              variable.isFixed = true;
              parameterRules.append(F.Rule(symbol, value));
              return true;
            }
          }
        }
        return false;
      });
    }
  }

  private void prepare() {
    for (Variable variable : model.variables.values()) {
      byValue.put(model.valueOf(variable), variable);
      if (variable.start != null) {
        variable.start =
            FlatModel.zeroOrOne(engine.evaluate(F.subst(variable.start, parameterRules)));
      }
    }
    model.variables.values().stream().filter(v -> v.isHeld).forEach(discrete::add);
    List<Relation> initialEquations = new ArrayList<>(model.initialEquations);
    holdValues(initialEquations);
    for (Relation equation : model.equations) {
      equations.add(new Relation(withParameters(equation.lhs()), withParameters(equation.rhs())));
    }
    for (Relation condition : initialEquations) {
      conditions
          .add(new Relation(withParameters(condition.lhs()), withParameters(condition.rhs())));
    }
    for (List<Reaction> branches : model.reactions) {
      for (Reaction reaction : branches) {
        for (Relation assignment : reaction.assignments()) {
          Variable variable = byValue.get(assignment.lhs());
          if (variable == null) {
            throw FlatModel.unsupported("an event of " + model.name
                + " doesn't assign a value to a variable: " + assignment.rhs());
          }
          discrete.add(variable);
        }
      }
    }
    for (List<Reaction> branches : model.reactions) {
      List<Reaction> list = new ArrayList<>();
      // the values of the integers at the last event of these branches
      Map<IExpr, IExpr> last = new LinkedHashMap<>();
      for (Reaction reaction : branches) {
        Reaction branch = map(reaction, this::withParameters);
        // each condition of when {a, b} triggers on its own
        for (IExpr trigger : branch.condition().makeList()) {
          if (!trigger.isFree(FlatModel.INITIAL)) {
            IExpr atStart = engine.evaluate(F.subst(trigger, FlatModel.INITIAL, S.True));
            starts.add(withCondition(withInitial(branch, S.True), atStart));
            trigger = engine.evaluate(F.subst(trigger, FlatModel.INITIAL, S.False));
          }
          if (trigger.isFalse()) {
            continue;
          }
          if (trigger.isAST(FlatModel.LATCH, 2)) {
            IExpr condition = strict(comparedAsIntegers(trigger.first()), false);
            list.add(withCondition(withInitial(branch, S.False), engine.evaluate(condition)));
            continue;
          }
          for (IExpr condition : jumps(trigger, last)) {
            list.add(withCondition(withInitial(branch, S.False), comparedAsIntegers(condition)));
          }
        }
      }
      if (!last.isEmpty()) {
        list.replaceAll(branch -> {
          List<Relation> assignments = new ArrayList<>(branch.assignments());
          last.forEach((value, before) -> assignments.add(new Relation(before, value)));
          return new Reaction(branch.condition(), assignments, branch.reinits(),
              branch.isTerminated(), branch.isLatch());
        });
      }
      if (!list.isEmpty()) {
        reactions.add(list);
      }
    }
    if (!isOpen) {
      inputs();
    }
    for (Variable variable : model.variables.values()) {
      if (!discrete.contains(variable) && !variable.isInput) {
        unknowns.add(variable);
      }
    }
  }

  /**
   * Write the relation <code>n == 3</code> between integers in a condition as an inequality, which
   * holds in the neighbourhood of the integer: an event triggers when the whole condition becomes
   * true, not at the zero of the difference. An inequality like <code>n > 0</code> gets a bound
   * between two integers, so that the difference can't stay at zero until it jumps.
   */
  /** The condition or its opposite, where the comparisons are false for equal values. */
  private static IExpr strict(IExpr condition, boolean isOpposite) {
    if (condition.isNot()) {
      return strict(condition.first(), !isOpposite);
    }
    if (condition.isAnd() || condition.isOr()) {
      return ((IAST) condition).map(x -> strict(x, isOpposite))
          .apply(condition.isAnd() != isOpposite ? S.And : S.Or);
    }
    boolean isGreater = condition.isAST(S.Greater, 3) || condition.isAST(S.GreaterEqual, 3);
    if (isGreater || condition.isAST(S.Less, 3) || condition.isAST(S.LessEqual, 3)) {
      return F.binaryAST2(isGreater != isOpposite ? S.Greater : S.Less, condition.first(),
          condition.second());
    }
    return isOpposite ? F.Not(condition) : condition;
  }

  private IExpr comparedAsIntegers(IExpr condition) {
    return F.subst(condition, x -> {
      if (x.isAST2() && isIntegral(x.first()) && isIntegral(x.second())) {
        IExpr difference = F.Subtract(x.first(), x.second());
        if (x.isAST(S.Greater, 3)) {
          return F.Greater(difference, F.C1D2);
        }
        if (x.isAST(S.GreaterEqual, 3)) {
          return F.Greater(difference, F.CN1D2);
        }
        if (x.isAST(S.Less, 3)) {
          return F.Less(difference, F.CN1D2);
        }
        if (x.isAST(S.LessEqual, 3)) {
          return F.Less(difference, F.C1D2);
        }
      }
      boolean isEqual = x.isAST(S.Equal, 3);
      if (!isEqual && !x.isAST(S.Unequal, 3)
          || !x.isFree(e -> byValue.containsKey(e) && !byValue.get(e).isInteger(), false)
          || x.isFree(byValue::containsKey, false)) {
        return F.NIL;
      }
      IExpr distance = F.Abs(F.Subtract(x.first(), x.second()));
      return isEqual ? F.Less(distance, F.C1D2) : F.Greater(distance, F.C1D2);
    });
  }

  /** Whether the value of an expression is always an integer. */
  private boolean isIntegral(IExpr expr) {
    if (expr.isAST(S.If, 4)) {
      return isIntegral(((IAST) expr).arg2()) && isIntegral(((IAST) expr).arg3());
    }
    if (expr.isAST(S.Piecewise, 3) && expr.first().isList()) {
      return isIntegral(expr.second())
          && ((IAST) expr.first()).forAll(choice -> isIntegral(choice.first()));
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(this::isIntegral);
    }
    return expr.isInteger() || byValue.containsKey(expr) && byValue.get(expr).isInteger();
  }

  /** The branch with a value for <code>initial()</code> in its equations. */
  private Reaction withInitial(Reaction reaction, IExpr isInitial) {
    return map(reaction,
        e -> e.isFree(FlatModel.INITIAL) ? e
            : engine.evaluate(F.subst(e, FlatModel.INITIAL, isInitial)));
  }

  private static Reaction withCondition(Reaction reaction, IExpr condition) {
    return new Reaction(condition, reaction.assignments(), reaction.reinits(),
        reaction.isTerminated(), reaction.isLatch());
  }

  static Reaction map(Reaction reaction, UnaryOperator<IExpr> f) {
    return new Reaction(f.apply(reaction.condition()), map(reaction.assignments(), f),
        map(reaction.reinits(), f), reaction.isTerminated(), reaction.isLatch());
  }

  private static boolean contains(Reaction reaction, IExpr expr) {
    return !reaction.condition().isFree(expr)
        || Stream.of(reaction.assignments(), reaction.reinits()).flatMap(List::stream)
            .anyMatch(change -> !change.rhs().isFree(expr));
  }

  /** Change the new values, but not the variables which get them. */
  private static List<Relation> map(List<Relation> changes,
      UnaryOperator<IExpr> f) {
    return changes.stream().map(c -> new Relation(c.lhs(), f.apply(c.rhs()))).toList();
  }

  /** An input without a value keeps its start value. */
  private void inputs() {
    List<Variable> inputs = model.variables.values().stream().filter(v -> v.isInput).toList();
    Map<Variable, IExpr> values = new HashMap<>();
    settings.inputs.forEach((key, value) -> {
      int number = key.isInteger() ? key.toIntDefault() : 0;
      Variable input = number >= 1 && number <= inputs.size() ? inputs.get(number - 1)
          : key.isInteger() ? null : variable(key);
      if (input == null || !input.isInput) {
        throw FlatModel.unsupported("the model " + model.name + " has no input " + key);
      }
      boolean isConstant = value.isTrue() || value.isFalse() || isNumber(value);
      IExpr signal = isConstant ? value
          : engine.evaluate(F.unaryAST1(value, model.time));
      values.put(input, FlatModel.zeroOrOne(signal));
    });
    for (Variable input : inputs) {
      IExpr value = values.get(input);
      define(model.valueOf(input),
          value != null ? value : input.start != null ? input.start : F.C0);
    }
  }

  /** Replace a variable everywhere by its expression. */
  private void define(IExpr value, IExpr expr) {
    IASTAppendable rules = F.ListAlloc(2);
    rules.append(F.Rule(value, expr));
    IExpr derivative = derivative(value);
    boolean isDifferentiated = Stream.of(equations, conditions)
        .flatMap(List::stream)
        .anyMatch(e -> !e.lhs().isFree(derivative) || !e.rhs().isFree(derivative))
        || Stream.concat(starts.stream(), reactions.stream().flatMap(List::stream))
            .anyMatch(r -> contains(r, derivative));
    if (isDifferentiated) {
      rules.append(F.Rule(derivative, differentiate(expr)));
    }
    equations.replaceAll(e -> {
      IExpr lhs = replace(e.lhs(), rules);
      IExpr rhs = replace(e.rhs(), rules);
      return lhs == e.lhs() && rhs == e.rhs() ? e : new Relation(shorter(lhs), shorter(rhs));
    });
    conditions.replaceAll(e -> new Relation(replace(e.lhs(), rules), replace(e.rhs(), rules)));
    reactions.replaceAll(
        branches -> branches.stream().map(r -> map(r, e -> replace(e, rules))).toList());
    starts.replaceAll(r -> map(r, e -> replace(e, rules)));
    definitions.put(value, expr);
  }

  /**
   * Express the defined variables by the ones which are left. A definition only contains variables
   * which were defined after it.
   */
  private void resolveDefinitions() {
    Map<IExpr, IExpr> known = new HashMap<>();
    for (IExpr value : new ArrayList<>(definitions.keySet()).reversed()) {
      engine.checkTimeLimit();
      IExpr expr = definitions.get(value);
      for (IExpr state : derivatives(expr)) {
        if (known.containsKey(state)) {
          known.putIfAbsent(derivative(state), differentiate(known.get(state)));
        }
      }
      IExpr resolved = F.subst(expr, known);
      if (resolved != expr) {
        resolved = shorter(evaluate(resolved));
        definitions.put(value, resolved);
      }
      known.put(value, resolved);
    }
  }

  IExpr derivative(IExpr value) {
    return F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), value.head()), model.time);
  }

  private IExpr differentiate(IExpr expr) {
    IExpr result = F.subst(engine.evaluate(F.D(expr, model.time)),
        x -> x.isAST1() && x.head().isAST1() && x.head().first().equals(S.Abs)
            && x.head().head().isAST(S.Derivative, 2) && x.head().head().first().isOne()
                ? F.Sign(x.first())
                : F.NIL);
    // a discrete variable doesn't change between the events
    IASTAppendable zeros = F.ListAlloc(discrete.size());
    discrete.forEach(d -> zeros.append(F.Rule(derivative(model.valueOf(d)), F.C0)));
    return replace(result, zeros);
  }

  /**
   * Use the equations which define a variable. A variable whose derivative occurs is defined only
   * if there is no other one: it is a state, unless an equation gives its value. That equation may
   * be hidden in several other ones, like <code>v1 == v2</code> in the equations of two masses which
   * are connected.
   */
  private void eliminate() {
    Set<IExpr> states = states();
    boolean isAlgebraic = true;
    while (true) {
      engine.checkTimeLimit();
      int found = -1;
      IExpr value = null;
      IExpr expr = null;
      for (int i = 0; i < equations.size() && found < 0; i++) {
        Relation equation = equations.get(i);
        for (boolean isSwapped : new boolean[] {false, true}) {
          value = isSwapped ? equation.rhs() : equation.lhs();
          expr = isSwapped ? equation.lhs() : equation.rhs();
          if (isDefinition(value, expr, states, isAlgebraic)) {
            found = i;
            break;
          }
        }
      }
      if (found < 0 && isAlgebraic) {
        for (int i = 0; i < equations.size() && found < 0; i++) {
          Relation solved = solvedForAlgebraic(equations.get(i), states);
          if (solved != null) {
            found = i;
            value = solved.lhs();
            expr = solved.rhs();
          }
        }
      }
      if (found >= 0) {
        equations.remove(found);
        unknowns.remove(byValue.get(value));
        define(value, expr);
        states = states();
        isAlgebraic = true;
      } else if (isAlgebraic) {
        isAlgebraic = false;
      } else if (!useConstraint() && !findConstraint()) {
        break;
      } else {
        states = states();
        isAlgebraic = true;
      }
    }
    int missing = unknowns.size() - equations.size();
    if (missing != 0) {
      throw FlatModel.unsupported("the model " + model.name + " has "
          + (missing < 0 ? "more equations than variables; the difference is " + -missing
              : "fewer equations than variables; " + missing + " more needed to determine "
                  + String.join(", ", unknowns.stream().map(v -> v.name).toList())));
    }
    for (Relation equation : equations) {
      if (Stream.of(equation.lhs(), equation.rhs())
          .allMatch(side -> side.isFree(byValue::containsKey, false) && !hasDerivative(side))) {
        throw FlatModel.unsupported("the equations of " + model.name + " don't determine "
            + String.join(", ", unknowns.stream().map(v -> v.name).toList())
            + ", because one of them follows from the other ones or contradicts them");
      }
    }
    resolveDefinitions();
    withoutInitial();
    holdConditions();
    separateRates();
    for (Relation equation : equations) {
      rate(equation);
    }
    for (int i = 0; i < rates.argSize(); i++) {
      // a rate may be a part of another one
      IAST known = rates.copy();
      for (int j = 1; j < rates.size(); j++) {
        rates.set(j, F.Rule(rates.get(j).first(), replace(rates.get(j).second(), known)));
      }
      if (known.equals(rates)) {
        break;
      }
    }
  }

  /** <code>initial()</code> is true for the values at the start and false afterwards. */
  private void withoutInitial() {
    IAST atStart = F.Rule(FlatModel.INITIAL, S.True);
    IAST later = F.Rule(FlatModel.INITIAL, S.False);
    conditions.replaceAll(e -> new Relation(replace(e.lhs(), atStart), replace(e.rhs(), atStart)));
    starts.replaceAll(r -> map(r, e -> replace(e, atStart)));
    equations.replaceAll(e -> new Relation(replace(e.lhs(), later), replace(e.rhs(), later)));
    reactions.replaceAll(
        branches -> branches.stream().map(r -> map(r, e -> replace(e, later))).toList());
    definitions.replaceAll((value, expr) -> replace(expr, later));
  }

  // -------------------------------------------------------------------- conditions in loops

  /**
   * Hold the conditions in the equations of the variables which are no states, if one of them
   * depends on such a variable. An ideal diode has <code>u == s*If(s &lt; 0, 1, r)</code> and
   * <code>i == s*If(s &lt; 0, g, 1)</code>: the equations determine <code>s</code>, and
   * <code>s</code> decides which equations hold. Each condition gets a Boolean variable, which
   * changes in an event. Between two events the equations are smooth; after one the variables get
   * new values, which may change further conditions.
   */
  private void holdConditions() {
    Set<IExpr> states = states();
    Set<IExpr> algebraic = new HashSet<>();
    unknowns.forEach(v -> algebraic.add(model.valueOf(v)));
    algebraic.removeAll(states);
    if (algebraic.isEmpty()) {
      return;
    }
    // the equations which share such variables, directly or through other ones
    List<Integer> open = new ArrayList<>(IntStream.range(0, equations.size()).boxed().toList());
    Map<IExpr, IExpr> held = new LinkedHashMap<>();
    while (!open.isEmpty()) {
      List<Integer> group = new ArrayList<>(List.of(open.remove(0)));
      Set<IExpr> shared = new HashSet<>();
      for (int i = 0; i < group.size(); i++) {
        Relation equation = equations.get(group.get(i));
        algebraic.stream().filter(x -> isUsed(equation, x)).forEach(shared::add);
        open.removeIf(j -> shared.stream().anyMatch(x -> isUsed(equations.get(j), x))
            && group.add(j));
      }
      List<IExpr> found = new ArrayList<>();
      for (int i : group) {
        Relation equation = equations.get(i);
        withConditions(F.List(equation.lhs(), equation.rhs()), condition -> {
          found.add(condition);
          return F.NIL;
        });
      }
      if (found.stream().allMatch(c -> c.isFree(algebraic::contains, false))) {
        continue;
      }
      for (int i : group) {
        Relation equation = equations.get(i);
        equations.set(i, new Relation(hold(equation.lhs(), held), hold(equation.rhs(), held)));
      }
    }
    if (held.isEmpty()) {
      return;
    }
    definitions.replaceAll((value, expr) -> {
      IExpr result = withConditions(expr, c -> held.getOrDefault(c, F.NIL));
      return result.equals(expr) ? expr : engine.evaluate(result);
    });
    held.forEach((condition, mode) -> {
      IExpr isTrue = F.Greater(mode, F.C1D2);
      latched(F.And(condition, F.Not(isTrue)), mode, F.C1);
      latched(F.And(F.Not(condition), isTrue), mode, F.C0);
    });
  }

  /**
   * Each variable which is no state needs an equation without derivatives. The current of an
   * inductor in series with an ideal switch has <code>l*i'(t)</code> in the only equations which
   * contain the unknown of the switch: one equation is solved for the derivative and gives its
   * value in the other ones.
   */
  private void separateRates() {
    Set<IExpr> states = states();
    long algebraic =
        unknowns.stream().map(model::valueOf).filter(v -> !states.contains(v)).count();
    if (algebraic == 0) {
      return;
    }
    Set<Integer> solved = new HashSet<>();
    for (IExpr state : states) {
      if (equations.stream().filter(e -> !hasDerivative(e.lhs()) && !hasDerivative(e.rhs()))
          .count() >= algebraic) {
        return;
      }
      IExpr rate = derivative(state);
      for (int i = 0; i < equations.size(); i++) {
        engine.checkTimeLimit();
        Relation equation = equations.get(i);
        if (solved.contains(i) || !isUsed(equation, rate)) {
          continue;
        }
        IExpr value = solve(F.Subtract(equation.lhs(), equation.rhs()), rate);
        if (value.isNIL() || !value.isFree(rate)) {
          continue;
        }
        IAST rule = F.Rule(rate, value);
        equations.replaceAll(e -> isUsed(e, rate)
            ? new Relation(replace(e.lhs(), rule), replace(e.rhs(), rule))
            : e);
        equations.set(i, new Relation(rate, value));
        solved.add(i);
        break;
      }
    }
  }

  private static boolean isUsed(Relation equation, IExpr value) {
    return !equation.lhs().isFree(value) || !equation.rhs().isFree(value);
  }

  /** The event which gives a held condition its new value. */
  private void latched(IExpr condition, IExpr mode, IExpr value) {
    reactions.add(List.of(
        new Reaction(engine.evaluate(strict(comparedAsIntegers(condition), false)),
            List.of(new Relation(mode, value)), List.of(), false, true)));
  }

  /** The expression with the variables which hold its conditions. */
  private IExpr hold(IExpr expr, Map<IExpr, IExpr> held) {
    return engine.evaluate(withConditions(expr, condition -> {
      if (condition.isFree(x -> x.equals(model.time)
          || byValue.containsKey(x) && !discrete.contains(byValue.get(x)), false)
          || isLinearInTime(condition)) {
        // it only changes in events, or at times which are known before
        return F.NIL;
      }
      return held.computeIfAbsent(condition, x -> {
        Variable variable = new Variable("mode", "Boolean", false, false);
        IExpr mode = model.valueOf(variable);
        byValue.put(mode, variable);
        discrete.add(variable);
        conditions.add(new Relation(mode, F.Boole(x)));
        return mode;
      });
    }));
  }

  /** Whether a condition compares the time with numbers, as <code>t &lt; 1/2</code> does. */
  private boolean isLinearInTime(IExpr condition) {
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return ((IAST) condition).forAll(this::isLinearInTime);
    }
    return condition.isFree(byValue::containsKey, false)
        && (condition.isAST(S.Greater, 3) || condition.isAST(S.GreaterEqual, 3)
            || condition.isAST(S.Less, 3) || condition.isAST(S.LessEqual, 3))
        && engine.evaluate(F.Subtract(condition.first(), condition.second()))
            .isPolynomialOfMaxDegree(model.time, 1);
  }

  /**
   * An expression with values 0 or 1 in place of the conditions of its branches. A choice between
   * two numbers is written as a polynomial, which keeps linear equations linear.
   *
   * @param modes gives the value of a condition, or {@link F#NIL} if the condition stays
   */
  private static IExpr withConditions(IExpr expr, UnaryOperator<IExpr> modes) {
    return F.subst(expr, x -> {
      if (x.isAST(S.Boole, 2)) {
        return modes.apply(x.first());
      }
      if (x.isAST(S.If, 4)) {
        IAST choice = (IAST) x;
        IExpr mode = modes.apply(choice.arg1());
        IExpr yes = withConditions(choice.arg2(), modes);
        IExpr no = withConditions(choice.arg3(), modes);
        if (mode.isNIL()) {
          return F.If(choice.arg1(), yes, no);
        }
        return yes.isNumber() && no.isNumber()
            ? F.Plus(no, F.Times(F.Subtract(yes, no), mode))
            : F.If(F.Greater(mode, F.C1D2), yes, no);
      }
      if (x.isAST(S.Piecewise, 3) && x.first().isListOfLists()) {
        IASTAppendable cases = F.ListAlloc();
        for (IExpr branch : (IAST) x.first()) {
          IExpr mode = modes.apply(branch.second());
          cases.append(F.List(withConditions(branch.first(), modes),
              mode.isNIL() ? branch.second() : F.Greater(mode, F.C1D2)));
        }
        return F.Piecewise(cases, withConditions(x.second(), modes));
      }
      return F.NIL;
    });
  }

  /**
   * Define a state by an equation between states only, in which it has a number as its factor. The
   * states whose start values are given are kept, if there is another one.
   */
  private boolean useConstraint() {
    for (int i = 0; i < equations.size(); i++) {
      Relation equation = equations.get(i);
      if (hasDerivative(equation.lhs()) || hasDerivative(equation.rhs())) {
        continue;
      }
      IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
      List<Variable> candidates = new ArrayList<>(unknowns);
      candidates.removeIf(v -> difference.isFree(v.symbol));
      candidates.sort(Comparator.comparing(v -> v.isFixed ? 2 : v.start != null ? 1 : 0));
      for (Variable variable : candidates) {
        IExpr value = model.valueOf(variable);
        IExpr solved = solve(difference, value);
        if (solved.isPresent() && isDifferentiable(solved)) {
          equations.remove(i);
          unknowns.remove(variable);
          define(value, solved);
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Find an equation between states only which follows from the ones with derivatives: solve them one
   * after the other for a derivative or a variable which is no state, and put the solution into the
   * next ones. An equation in which nothing is left to solve for is replaced by what remains of it.
   */
  private boolean findConstraint() {
    Set<IExpr> states = states();
    IASTAppendable solutions = F.ListAlloc();
    for (int i = 0; i < equations.size(); i++) {
      engine.checkTimeLimit();
      Relation equation = equations.get(i);
      IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
      List<IExpr> searched = searched(difference, states);
      if (searched.isEmpty()) {
        continue;
      }
      for (int j = 1; j < solutions.size(); j++) {
        // a solution may contain parts which a later one gives
        if (!difference.isFree(solutions.get(j).first())) {
          difference = replace(difference, F.List(solutions.get(j)));
        }
      }
      searched = searched(difference, states);
      if (searched.isEmpty()) {
        equations.set(i, new Relation(F.C0, difference));
        return true;
      }
      for (IExpr part : searched) {
        IExpr solved = solve(difference, part);
        if (solved.isPresent()) {
          solutions.append(F.Rule(part, solved));
          break;
        }
      }
    }
    return false;
  }

  /** The derivatives in an expression, and the unknowns which are no states. */
  private List<IExpr> searched(IExpr expr, Set<IExpr> states) {
    List<IExpr> parts = new ArrayList<>();
    derivatives(expr).forEach(value -> parts.add(derivative(value)));
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      if (!states.contains(value) && !expr.isFree(value)) {
        parts.add(value);
      }
    }
    return parts;
  }

  /**
   * Solve an equation for a variable without a derivative, which has a number as its factor.
   *
   * @return <code>null</code> if there is no such variable
   */
  private Relation solvedForAlgebraic(Relation equation, Set<IExpr> states) {
    IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      if (!states.contains(value) && !difference.isFree(value)) {
        IExpr solved = solve(difference, value);
        if (solved.isPresent()) {
          return new Relation(value, solved);
        }
      }
    }
    return null;
  }

  /**
   * Solve <code>difference == 0</code>, which has to be linear in a part with a number as its
   * factor. If the part is in the branches of an <code>If</code> or <code>Piecewise</code>, the
   * equation is solved in each of them.
   */
  @AllowNIL
  private IExpr solve(IExpr difference, IExpr part) {
    IExpr[] choice = new IExpr[1];
    difference.has(x -> {
      if (choice[0] == null && !x.isFree(part) && (x.isAST(S.If, 4)
          || x.isAST(S.Piecewise, 3) && x.first().isListOfLists())) {
        choice[0] = x;
      }
      return false;
    }, false);
    if (choice[0] == null) {
      return solveLinear(difference, part);
    }
    IAST branches = (IAST) choice[0];
    boolean isIf = branches.isAST(S.If);
    IASTAppendable cases = F.ListAlloc();
    for (IExpr branch : isIf ? F.List(F.List(branches.arg2(), branches.arg1()))
        : (IAST) branches.arg1()) {
      IExpr solved = branch.second().isFree(part)
          ? solve(F.subst(difference, F.List(F.Rule(branches, branch.first()))), part)
          : F.NIL;
      if (solved.isNIL()) {
        return F.NIL;
      }
      cases.append(F.List(solved, branch.second()));
    }
    IExpr otherwise =
        solve(F.subst(difference, F.List(F.Rule(branches, branches.last()))), part);
    if (otherwise.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(isIf ? F.If(cases.arg1().second(), cases.arg1().first(), otherwise)
        : F.Piecewise(cases, otherwise));
  }

  /**
   * The expanded expression, if it isn't longer. Expressions which are put into each other would
   * grow without bound if equal terms were not collected.
   */
  private IExpr shorter(IExpr expr) {
    if (!expr.isPlus() && !expr.isTimes()) {
      return expr;
    }
    IExpr expanded = engine.evaluate(F.Expand(expr));
    return expanded.leafCount() <= expr.leafCount() ? expanded : expr;
  }

  @AllowNIL
  private IExpr solveLinear(IExpr difference, IExpr part) {
    ISymbol z = FlatModel.newSymbol("z");
    IExpr linear = F.subst(difference, F.List(F.Rule(part, z)));
    IExpr factor = engine.evaluate(F.D(linear, z));
    if (!isNumber(factor) || factor.isPossibleZero(false)) {
      return F.NIL;
    }
    return shorter(engine.evaluate(
        F.Negate(F.Divide(F.subst(linear, F.List(F.Rule(z, F.C0))), factor))));
  }

  private boolean isDefinition(IExpr value, IExpr expr, Set<IExpr> states, boolean isAlgebraic) {
    Variable variable = byValue.get(value);
    if (variable == null || !unknowns.contains(variable) || !expr.isFree(variable.symbol)) {
      return false;
    }
    if (!states.contains(value)) {
      return true;
    }
    return !isAlgebraic && isDifferentiable(expr);
  }

  private boolean isDifferentiable(IExpr expr) {
    if (hasDerivative(expr) || hasOpenCondition(expr)) {
      return false;
    }
    // the values of a function with jumps have no derivative at them
    IExpr rate = engine.evaluate(F.D(expr, model.time));
    return rate.isFree(x -> x == S.D || x == S.DiracDelta || x == S.Boole, true);
  }

  /** Whether a variable which is no state decides about a branch: the value jumps at an event. */
  private boolean hasOpenCondition(IExpr expr) {
    Set<IExpr> states = states();
    boolean[] isFound = new boolean[1];
    withConditions(expr, condition -> {
      isFound[0] |= !condition.isFree(x -> !states.contains(x) && byValue.containsKey(x)
          && (unknowns.contains(byValue.get(x)) || discrete.contains(byValue.get(x))), false);
      return F.NIL;
    });
    return isFound[0];
  }

  private static boolean hasDerivative(IExpr expr) {
    return !expr.isFree(x -> x == S.Derivative, true);
  }

  /** The values <code>x(t)</code> of the variables whose derivative occurs. */
  private Set<IExpr> states() {
    Set<IExpr> states = new LinkedHashSet<>();
    for (Relation equation : equations) {
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        states.addAll(derivatives(side));
      }
    }
    return states;
  }

  private Set<IExpr> derivatives(IExpr expr) {
    Set<IExpr> values = new LinkedHashSet<>();
    expr.has(x -> {
      if (x.isAST1() && x.head().isAST1() && x.head().head().isAST(S.Derivative, 2)) {
        values.add(F.unaryAST1(x.head().first(), x.first()));
      }
      return false;
    }, true);
    return values;
  }

  /** Solve an equation for the only derivative in it, if it is linear in it. */
  private void rate(Relation equation) {
    Set<IExpr> values = derivatives(equation.lhs());
    values.addAll(derivatives(equation.rhs()));
    if (values.size() != 1) {
      return;
    }
    IExpr derivative = derivative(values.iterator().next());
    IExpr rate;
    if (equation.lhs().equals(derivative) && !hasDerivative(equation.rhs())) {
      rate = equation.rhs();
    } else {
      rate = solve(F.Subtract(equation.lhs(), equation.rhs()), derivative);
      if (rate.isNIL()) {
        return;
      }
    }
    if (rates.exists(r -> r.first().equals(derivative))) {
      return;
    }
    rates.append(F.Rule(derivative, rate));
  }

  // ------------------------------------------------------------------------ initial values

  /** The rules <code>x(t) -> value</code> of the known initial values, and the start time. */
  private IAST atStart() {
    IASTAppendable rules = F.ListAlloc(initial.size() + 1);
    initial.forEach((v, value) -> rules.append(F.Rule(model.valueOf(v), value)));
    return rules;
  }

  /** The value of an expression at the start, as far as the initial values are known. */
  /** The expression without derivatives of a higher order. */
  private IExpr withRates(IExpr expr) {
    return F.subst(expr, x -> {
      if (!x.isAST1() || !x.head().isAST1() || !x.head().head().isAST(S.Derivative, 2)) {
        return F.NIL;
      }
      int order = x.head().head().first().toIntDefault();
      IExpr value = F.unaryAST1(x.head().first(), x.first());
      if (order < 2 || !byValue.containsKey(value)) {
        return F.NIL;
      }
      IExpr result = definitions.getOrDefault(value, value);
      for (int i = 0; i < order; i++) {
        result = F.subst(engine.evaluate(F.D(result, model.time)), rates);
      }
      return result;
    });
  }

  private IExpr atStart(IExpr expr) {
    IExpr result =
        F.subst(F.subst(withRates(FlatModel.withoutPre(expr)), rates), atStart());
    // the other variables stay x(t)
    return engine.evaluate(F.subst(result, x -> byValue.containsKey(x) ? x
        : x.equals(model.time) ? from : F.NIL));
  }

  /** The variable whose initial value a side of a condition is, or <code>null</code>. */
  private Variable variableAtStart(IExpr side) {
    IExpr value = FlatModel.withoutPre(side);
    return byValue.get(definitions.getOrDefault(value, value));
  }

  private void initialValues() {
    List<Variable> free = new ArrayList<>();
    for (Variable variable : discrete) {
      if (variable.isHeld && !variable.isFixed) {
        free.add(variable);
      } else {
        initial.put(variable, variable.start != null ? variable.start : F.C0);
      }
    }
    Set<IExpr> states = states();
    for (Variable variable : unknowns) {
      if (states.contains(model.valueOf(variable))) {
        if (variable.isFixed) {
          initial.put(variable, variable.start);
        } else {
          free.add(variable);
        }
      }
    }
    definitions.forEach((value, expr) -> {
      Variable variable = byValue.get(value);
      if (variable.isFixed && !variable.isInput) {
        conditions.add(new Relation(expr, variable.start));
      }
    });
    List<Relation> open = new ArrayList<>();
    Set<Variable> known = new HashSet<>();
    List<Relation> sorted = new ArrayList<>(conditions);
    // the value before the start of a variable which follows from the others is never used
    sorted.removeIf(c -> c.lhs().isAST(FlatModel.PRE, 2)
        && (!byValue.containsKey(c.lhs().first()) || !states.contains(c.lhs().first())
            && unknowns.contains(byValue.get(c.lhs().first()))));
    // a variable gets its number before the ones which are equal to it
    sorted.sort(Comparator.comparing(c -> !isNumber(c.lhs()) && !isNumber(c.rhs())));
    List<Relation> first = new ArrayList<>();
    for (Relation condition : sorted) {
      if (condition.lhs().isAST(FlatModel.START, 2)) {
        first.add(condition);
        continue;
      }
      // the value before the first event is the initial one
      Variable variable = variableAtStart(condition.lhs());
      IExpr value = condition.rhs();
      if (isNumber(condition.lhs()) || variable != null && known.contains(variable)) {
        variable = variableAtStart(condition.rhs());
        value = condition.lhs();
      }
      if (variable != null && discrete.contains(variable) && !variable.isFixed
          && !variable.isHeld && known.add(variable)) {
        initial.put(variable, FlatModel.zeroOrOne(atStart(value)));
      } else {
        open.add(condition);
      }
    }
    open.replaceAll(c -> new Relation(atStart(c.lhs()), atStart(c.rhs())));
    open.removeIf(c -> {
      IExpr difference = engine.evalN(F.Subtract(c.lhs(), c.rhs()));
      if (difference.isNumber() && Math.abs(difference.evalfNaN()) > 1.0e-6) {
        throw FlatModel.unsupported("the initial values of " + model.name
            + " contradict each other: " + c.lhs() + " isn't " + c.rhs());
      }
      return difference.isNumber();
    });
    startValues(first);
    solveConditions(open, free);
    for (Variable variable : free) {
      if (!initial.containsKey(variable) && openConditions.isEmpty()) {
        initial.put(variable, variable.start != null ? variable.start : F.C0);
      }
    }
    // a discrete variable may depend on states whose values weren't known yet
    initial.replaceAll((variable, value) -> isNumber(value) ? value
        : FlatModel.zeroOrOne(atStart(value)));
    if (symbolic.isEmpty()) {
      settle();
    }
    initial.forEach((variable, value) -> {
      if (!isNumber(value)) {
        throw FlatModel.unsupported(
            "the initial value of " + variable.name + " isn't a number: " + value);
      }
    });
    startSamples();
  }

  /** The rounds in which all conditions change at once, before only one changes in a round. */
  private static final int SETTLE_TOGETHER = 20;

  /** The most rounds until the conditions fit the values they determine. */
  private static final int MAX_SETTLE = 500;

  /**
   * Find the values of the discrete variables which depend on variables that are no states. Those
   * follow from equations which contain the discrete variables: guess the discrete ones, solve the
   * equations and correct the guess until nothing changes.
   */
  private void settle() {
    Map<Variable, IExpr> open = new LinkedHashMap<>();
    initial.forEach((variable, value) -> {
      if (!isNumber(value) && variable.isInteger()) {
        open.put(variable, value);
      }
    });
    if (open.isEmpty()) {
      return;
    }
    open.keySet()
        .forEach(v -> initial.put(v, v.start != null && isNumber(v.start) ? v.start : F.C0));
    for (int round = 0; round < MAX_SETTLE; round++) {
      engine.checkTimeLimit();
      IAST values = implicitValues();
      if (values.isNIL()) {
        break;
      }
      boolean isChanged = false;
      for (Map.Entry<Variable, IExpr> entry : open.entrySet()) {
        IExpr value = engine.evalN(F.subst(atStart(entry.getValue()), values));
        if (!isNumber(value)) {
          initial.putAll(open);
          return;
        }
        if (Math.abs(value.evalfNaN() - initial.get(entry.getKey()).evalfNaN()) > 0.5) {
          initial.put(entry.getKey(), engine.evaluate(F.Round(value)));
          isChanged = true;
          if (round >= SETTLE_TOGETHER) {
            // changes which undo each other don't settle together
            break;
          }
        }
      }
      if (!isChanged) {
        return;
      }
    }
    initial.putAll(open);
  }

  /** The values at the start of the variables which are no states, and of the derivatives. */
  @AllowNIL
  private IAST implicitValues() {
    IASTAppendable toSymbols = F.ListAlloc();
    IASTAppendable toValues = F.ListAlloc();
    IASTAppendable guesses = F.ListAlloc();
    Set<IExpr> states = states();
    List<IExpr> searched = new ArrayList<>();
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      searched.add(states.contains(value) ? derivative(value) : value);
    }
    for (IExpr value : searched) {
      ISymbol z = FlatModel.newSymbol("z");
      Variable variable = byValue.get(value);
      toSymbols.append(F.Rule(value, z));
      guesses.append(F.List(z, variable != null && variable.start != null ? variable.start : F.C0));
    }
    IASTAppendable system = F.ListAlloc();
    for (Relation equation : equations) {
      IExpr difference = F.subst(F.Subtract(equation.lhs(), equation.rhs()), toSymbols);
      system.append(F.Equal(atStart(difference), F.C0));
    }
    IExpr solution = engine.evalQuiet(F.FindRoot(system, guesses));
    if (!isSolution(solution, guesses.argSize())) {
      return F.NIL;
    }
    for (int i = 1; i < toSymbols.size(); i++) {
      toValues.append(F.Rule(toSymbols.get(i).first(),
          F.subst(toSymbols.get(i).second(), (IAST) solution)));
    }
    return toValues;
  }

  /**
   * The equation of a variable may set it at the start, and so may a branch of an algorithm. All of
   * them see the same values before the start.
   */
  private void startValues(List<Relation> first) {
    Map<IExpr, IExpr> before = new HashMap<>();
    first.forEach(c -> before.put(c.lhs().first(), initial.get(byValue.get(c.lhs().first()))));
    for (Relation condition : first) {
      IExpr value = F.subst(condition.rhs(), x -> x.isAST(FlatModel.PRE, 2)
          || x.isAST(FlatModel.START, 2) ? before.getOrDefault(x.first(), F.NIL) : F.NIL);
      initial.put(byValue.get(condition.lhs().first()), atStart(value));
    }
  }

  /** The number of choices of variables for the initial equations which are tried. */
  private static final int MAX_CHOICES = 12;

  /** The derivatives in a relation. */
  private static Set<IExpr> rateSymbols(Relation relation) {
    Set<IExpr> rates = new LinkedHashSet<>();
    for (IExpr side : List.of(relation.lhs(), relation.rhs())) {
      F.subst(side, x -> {
        if (x.isAST1() && x.head().isAST1() && x.head().head().isAST(S.Derivative)) {
          rates.add(x);
        }
        return F.NIL;
      });
    }
    return rates;
  }

  /**
   * Find the initial values of as many states as there are conditions. The other states keep
   * their start values.
   *
   * @param free the states without a fixed value
   */
  private void solveConditions(List<Relation> open, List<Variable> free) {
    if (open.isEmpty()) {
      return;
    }
    List<Variable> candidates = new ArrayList<>(free);
    candidates.removeIf(v -> open.stream()
        .allMatch(c -> c.lhs().isFree(v.symbol) && c.rhs().isFree(v.symbol)));
    // the states without a start value come first
    Comparator<Variable> order =
        Comparator.<Variable, Boolean>comparing(v -> !v.isHeld).thenComparing(v -> v.start != null);
    candidates.sort(order);
    // the values of the implicit variables follow from their equations
    Set<IExpr> states = states();
    List<Variable> implicit = new ArrayList<>(unknowns);
    implicit.removeIf(v -> states.contains(model.valueOf(v)));
    boolean isImplicit = implicit.stream().anyMatch(v -> open.stream()
        .anyMatch(c -> !c.lhs().isFree(v.symbol) || !c.rhs().isFree(v.symbol)));
    // the conditions may contain derivatives which only follow from all equations
    boolean hasRates = open.stream().anyMatch(c -> !rateSymbols(c).isEmpty());
    if (isImplicit || hasRates) {
      candidates = new ArrayList<>(free);
      candidates.sort(order);
    }
    if (open.size() > candidates.size()) {
      throw FlatModel.unsupported("the model " + model.name
          + " has more initial conditions than variables they determine");
    }
    if (!symbolic.isEmpty()) {
      List<Variable> searched = candidates.subList(0, open.size());
      for (Variable variable : free) {
        if (!searched.contains(variable)) {
          initial.put(variable, variable.start != null ? variable.start : F.C0);
        }
      }
      openConditions.addAll(open);
      return;
    }
    // not each choice of the variables can satisfy the conditions
    int choices = Math.min(MAX_CHOICES, open.size() == candidates.size() ? 1 : candidates.size());
    for (int i = 0; i < choices; i++) {
      Collections.rotate(candidates, i == 0 ? 0 : -1);
      if (isSolved(open, candidates, free, isImplicit || hasRates ? implicit : null, hasRates,
          i == choices - 1)) {
        return;
      }
    }
    throw FlatModel.unsupported("the initial equations of " + model.name + " have no solution");
  }

  /**
   * Search the values of the first candidates, while the other ones have their start values.
   *
   * @param implicit the other variables which the equations determine, <code>null</code> if they aren't
   *        needed
   * @param isLast whether the messages of the search are shown
   */
  private boolean isSolved(List<Relation> open, List<Variable> candidates, List<Variable> free,
      List<Variable> implicit, boolean hasRates, boolean isLast) {
    for (Variable variable : candidates.subList(open.size(), candidates.size())) {
      initial.put(variable, variable.start != null ? variable.start : F.C0);
    }
    List<Variable> searched = new ArrayList<>(candidates.subList(0, open.size()));
    searched.forEach(initial::remove);
    List<Relation> system = new ArrayList<>(open);
    if (implicit != null) {
      searched.addAll(implicit);
      equations.stream()
          .filter(e -> hasRates || !hasDerivative(e.lhs()) && !hasDerivative(e.rhs()))
          .forEach(system::add);
    }
    IASTAppendable rules = F.ListAlloc();
    IASTAppendable guesses = F.ListAlloc();
    for (Variable variable : searched) {
      ISymbol z = FlatModel.newSymbol(variable.symbol.getSymbolName());
      rules.append(F.Rule(model.valueOf(variable), z));
      guesses.append(F.List(z, variable.start != null ? variable.start : F.C0));
    }
    Map<IExpr, ISymbol> openRates = new LinkedHashMap<>();
    IASTAppendable equal = F.ListAlloc();
    for (Relation condition : system) {
      Relation atStart = new Relation(atStart(condition.lhs()), atStart(condition.rhs()));
      for (IExpr rate : rateSymbols(atStart)) {
        openRates.computeIfAbsent(rate, x -> {
          ISymbol z = FlatModel.newSymbol("rate");
          rules.append(F.Rule(x, z));
          guesses.append(F.List(z, F.C0));
          return z;
        });
      }
      IExpr equation = engine.evaluate(F.Equal(F.subst(atStart.lhs(), rules),
          F.subst(atStart.rhs(), rules)));
      if (!equation.isTrue()) {
        equal.append(equation);
      }
    }
    // a variable whose equation says nothing at the start keeps its start value
    IAST needed = guesses.select(g -> !equal.isFree(g.first()));
    IExpr solution = engine.evalQuiet(F.FindRoot(equal, needed));
    if (!isSolution(solution, needed.argSize()) || !isSatisfied(equal, solution)) {
      // a guess where the equations have no slope
      IAST others = needed.map(g -> F.List(g.first(), F.Plus(g.second(), F.C1)));
      IAST search = F.FindRoot(equal, others);
      solution = isLast ? engine.evaluate(search) : engine.evalQuiet(search);
    }
    if (!isSolution(solution, needed.argSize()) || !isSatisfied(equal, solution)) {
      return false;
    }
    for (int i = 0; i < searched.size(); i++) {
      if (free.contains(searched.get(i))) {
        IExpr z = ((IAST) guesses.get(i + 1)).arg1();
        IExpr found = F.subst(z, (IAST) solution);
        initial.put(searched.get(i),
            found.equals(z) ? ((IAST) guesses.get(i + 1)).arg2() : found);
      }
    }
    return true;
  }

  /** The greatest difference of the sides of an equation which holds, relative to their size. */
  private static final double MAX_DIFFERENCE = 1.0e-5;

  /** Whether the equations hold for the numbers which a search ended with. */
  private boolean isSatisfied(IAST equations, IExpr solution) {
    return equations.forAll(equation -> {
      if (!equation.isEqual()) {
        return true;
      }
      double lhs = engine.evalN(F.subst(equation.first(), (IAST) solution)).evalfNaN();
      double rhs = engine.evalN(F.subst(equation.second(), (IAST) solution)).evalfNaN();
      return Math.abs(lhs - rhs) <= MAX_DIFFERENCE * Math.max(1.0, Math.max(Math.abs(lhs), Math.abs(rhs)));
    });
  }

  private static boolean isSolution(IExpr solution, int size) {
    return solution.isList() && solution.argSize() == size
        && ((IAST) solution).forAll(r -> r.isRuleAST() && r.second().isReal());
  }

  // -------------------------------------------------------------------------------- events

  /** The most different <code>sample</code> conditions in the condition of one branch. */
  private static final int MAX_SAMPLES = 6;

  /** The binary digits of an integer whose changes trigger an event. */
  private static final int DIGITS = 16;

  /** The times <code>first + i*interval</code>, none of which is before the start. */
  private record Times(IExpr first, IExpr interval) {
  }

  /**
   * Replace the conditions <code>sample(start, interval)</code> by conditions of the time. The
   * first sample may be at the start, before the integration: its changes are made here.
   */
  private void startSamples() {
    List<Reaction> now = new ArrayList<>(
        starts.stream().filter(reaction -> atStart(reaction.condition()).isTrue()).toList());
    for (List<Reaction> branches : reactions) {
      branches.stream().filter(reaction -> triggersAtStart(reaction.condition())).findFirst()
          .ifPresent(now::add);
    }
    Changed changed = Changed.by(now);
    Map<Reaction, List<Relation>> changes = new IdentityHashMap<>();
    now.forEach(reaction -> changes.put(reaction, changes(reaction, changed)));
    Map<IExpr, IExpr> last = new HashMap<>();
    before.forEach((value, symbol) -> last.put(symbol, atStart(value)));
    reactions.replaceAll(branches -> {
      List<Reaction> list = new ArrayList<>();
      branches.forEach(branch -> addAlternatives(branch, list));
      return list;
    });
    for (Reaction reaction : ordered(now, changes::get)) {
      List<Relation> values = changes.get(reaction).stream()
          .map(c -> new Relation(c.lhs(), atStart(F.subst(c.rhs(), last)))).toList();
      values.forEach(c -> initial.put(byValue.get(c.lhs()), c.rhs()));
    }
  }

  /** The different <code>sample</code> conditions in a condition. */
  private static List<IExpr> samples(IExpr condition) {
    Set<IExpr> samples = new LinkedHashSet<>();
    condition.has(x -> {
      if (x.isAST(FlatModel.SAMPLE, 3)) {
        samples.add(x);
      }
      return false;
    }, false);
    return new ArrayList<>(samples);
  }

  /** The condition at a time when only these samples happen. */
  private static IExpr withSamples(IExpr condition, Collection<IExpr> now) {
    return F.subst(condition,
        x -> x.isAST(FlatModel.SAMPLE, 3) ? F.booleSymbol(now.contains(x)) : F.NIL);
  }

  /** Whether the condition holds at the start only because of a sample at this time. */
  private boolean triggersAtStart(IExpr condition) {
    List<IExpr> now = samples(condition);
    now.removeIf(sample -> !isStart(times(sample).first()));
    return !now.isEmpty() && atStart(withSamples(condition, now)).isTrue()
        && !atStart(withSamples(condition, List.of())).isTrue();
  }

  private boolean isStart(IExpr time) {
    return isSameTime(time.evalf(), from.evalf());
  }

  private static boolean isSameTime(double a, double b) {
    return Math.abs(a - b) <= SAME_TIME * Math.max(1.0, Math.abs(b));
  }

  /**
   * Add a branch as conditions without <code>sample</code>. A sample is true only at an instant: the
   * condition triggers there if it holds with the sample and doesn't hold without it, and it
   * triggers when it becomes true without any sample. The branches come in an order in which the
   * first one that triggers has the samples which happen at this time.
   */
  private void addAlternatives(Reaction reaction, List<Reaction> branches) {
    IExpr condition = FlatModel.withoutPre(reaction.condition());
    List<IExpr> samples = samples(condition);
    if (samples.isEmpty()) {
      branches.add(reaction);
      return;
    }
    if (samples.size() > MAX_SAMPLES) {
      throw FlatModel.unsupported("too many samples in one condition of " + model.name);
    }
    IExpr rest = evaluate(withSamples(condition, List.of()));
    if (!rest.isFalse()) {
      branches.add(withCondition(reaction, rest));
    }
    List<Integer> choices = new ArrayList<>();
    for (int choice = 1; choice < 1 << samples.size(); choice++) {
      choices.add(choice);
    }
    choices.sort(Comparator.comparing(choice -> -Integer.bitCount(choice)));
    List<Integer> without = new ArrayList<>();
    for (int choice : choices) {
      List<IExpr> now = new ArrayList<>();
      Times times = null;
      for (int i = 0; i < samples.size(); i++) {
        if ((choice >> i & 1) != 0) {
          Times next = times(samples.get(i));
          times = now.isEmpty() ? next : times == null ? null : common(times, next);
          now.add(samples.get(i));
        }
      }
      if (times == null) {
        continue;
      }
      IExpr holds = evaluate(withSamples(condition, now));
      if (holds.isFalse()) {
        without.add(choice);
        continue;
      }
      if (without.stream().anyMatch(larger -> (larger & choice) == choice)) {
        throw FlatModel.unsupported(
            "a condition of " + model.name + " which doesn't hold because of a sample");
      }
      IExpr instants = condition(times);
      if (!instants.isFalse()) {
        branches.add(withCondition(reaction,
            engine.evaluate(F.And(instants, F.Not(rest), holds))));
      }
    }
  }

  /** The times of <code>sample(start, interval)</code> from the start of the simulation on. */
  private Times times(IExpr sample) {
    IExpr start = sample.first();
    IExpr interval = sample.second();
    if (!start.isRealResult() || !interval.isRealResult() || !(interval.evalf() > 0)) {
      throw FlatModel.unsupported("not the times of a sample: " + F.List(start, interval));
    }
    return notBefore(from.evalf(), start, interval);
  }

  private Times notBefore(double time, IExpr first, IExpr interval) {
    double skipped =
        Math.max(0, Math.ceil((time - first.evalf()) / interval.evalf() - SAME_TIME));
    return new Times(engine.evaluate(F.Plus(first, F.Times(F.ZZ((long) skipped), interval))),
        interval);
  }

  /** The condition of the time which is true at these times, without the start. */
  private IExpr condition(Times times) {
    double interval = times.interval().evalf();
    IExpr next = isStart(times.first())
        ? engine.evaluate(F.Plus(times.first(), times.interval()))
        : times.first();
    if (next.evalf() + interval > to.evalf()) {
      // at most one of the times is in the range
      return next.evalf() > to.evalf() && !isSameTime(next.evalf(), to.evalf()) ? S.False
          : F.Equal(model.time, next);
    }
    double after = next.evalf() - interval / 2;
    IExpr phase = engine.evaluate(F.Mod(times.first(), times.interval()));
    if (Math.min(phase.evalf(), interval - phase.evalf()) < SAME_TIME * interval) {
      phase = F.C0;
    }
    return F.And(F.Equal(F.Mod(model.time, times.interval()), phase),
        F.Greater(model.time, F.num(after)));
  }

  /** The times which two samples have in common, <code>null</code> if there are none. */
  private Times common(Times a, Times b) {
    double interval = a.interval().evalf();
    double other = b.interval().evalf();
    int n = SystemModelBuilder.denominator(interval / other);
    if (n == 0) {
      // no two times apart from each other are the same
      return isSameTime(a.first().evalf(), b.first().evalf())
          ? new Times(a.first(), engine.evaluate(F.Plus(F.Subtract(to, from), F.C1)))
          : null;
    }
    for (int i = 0; i < n; i++) {
      double k = (a.first().evalf() + i * interval - b.first().evalf()) / other;
      if (Math.abs(k - Math.rint(k)) <= SAME_TIME * Math.max(1.0, Math.abs(k))) {
        IExpr time = engine.evaluate(F.Plus(a.first(), F.Times(F.ZZ(i), a.interval())));
        return notBefore(b.first().evalf(), time,
            engine.evaluate(F.Times(F.ZZ(n), a.interval())));
      }
    }
    return null;
  }

  /**
   * The new values which a <code>when</code> branch gives to the variables, in terms of the values
   * before the event. A variable which isn't in <code>pre(...)</code> means its new value.
   *
   * @param others what other events at the same time may change; the values before them get the
   *        symbols {@link #before(IExpr)}
   */
  private List<Relation> changes(Reaction reaction, Changed others) {
    IASTAppendable assigned = F.ListAlloc();
    reaction.assignments().forEach(a -> assigned.append(F.Rule(a.lhs(), a.rhs())));
    List<Relation> all = new ArrayList<>(reaction.assignments());
    for (Relation reinit : reaction.reinits()) {
      IExpr target = definitions.getOrDefault(reinit.lhs(), reinit.lhs());
      if (!byValue.containsKey(target) || !unknowns.contains(byValue.get(target))) {
        throw FlatModel.unsupported("reinit needs a state of the model " + model.name);
      }
      all.add(new Relation(target, reinit.rhs()));
    }
    List<Relation> result = new ArrayList<>();
    for (Relation change : all) {
      IExpr value = change.rhs();
      for (int i = 0; i < assigned.argSize(); i++) {
        IExpr next = F.subst(value, x -> {
          if (x.isAST(FlatModel.PRE, 2)) {
            return x;
          }
          int k = assigned.indexOf(r -> r.first().equals(x));
          return k > 0 ? assigned.get(k).second() : F.NIL;
        });
        if (next.equals(value)) {
          break;
        }
        value = next;
      }
      value = evaluate(marked(value, others));
      if (!value.equals(change.lhs())) {
        result.add(new Relation(change.lhs(), value));
      }
    }
    return result;
  }

  /** The values <code>x(t)</code> which the events of a list assign, and the ones they reset. */
  private record Changed(Set<IExpr> assigned, Set<IExpr> reset) {
    static Changed by(List<Reaction> branches) {
      Changed changed = new Changed(new HashSet<>(), new HashSet<>());
      for (Reaction branch : branches) {
        branch.assignments().forEach(a -> changed.assigned.add(a.lhs()));
        branch.reinits().forEach(a -> changed.reset.add(a.lhs()));
      }
      return changed;
    }
  }

  /** The symbol for the value of <code>x(t)</code> before the events at the same time. */
  ISymbol before(IExpr value) {
    return before.computeIfAbsent(value, x -> FlatModel.newSymbol("before"));
  }

  /** The value <code>x(t)</code> which a symbol stands for, or <code>null</code>. */
  IExpr valueBefore(IExpr symbol) {
    return before.entrySet().stream().filter(entry -> entry.getValue().equals(symbol))
        .map(Map.Entry::getKey).findFirst().orElse(null);
  }

  /**
   * An expression without <code>pre</code>. Other events at the same time may change a variable
   * <code>x</code>: then <code>pre(x)</code> is the value before them, and <code>x</code> the one
   * after them. A state gets the value of <code>reinit</code> only after all events.
   */
  private IExpr marked(IExpr expr, Changed others) {
    IExpr result = F.subst(expr, x -> x.isAST(FlatModel.PRE, 2)
        ? F.subst(FlatModel.withoutPre(x.first()),
            y -> others.assigned().contains(y) ? before(y) : F.NIL)
        : F.NIL);
    return others.reset().isEmpty() ? result
        : F.subst(result, x -> others.reset().contains(x) ? before(x) : F.NIL);
  }

  /**
   * Bring events into an order in which each one comes after the ones that set a variable it uses.
   *
   * @param changes gives the changes of an event, in which the values before the events are marked
   */
  private static <T> List<T> ordered(List<T> events, Function<T, List<Relation>> changes) {
    int size = events.size();
    List<Set<Integer>> needs = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      Set<Integer> earlier = new HashSet<>();
      for (int j = 0; j < size; j++) {
        List<Relation> others = changes.apply(events.get(j));
        if (i != j && changes.apply(events.get(i)).stream().anyMatch(
            change -> others.stream().anyMatch(other -> !change.rhs().isFree(other.lhs())))) {
          earlier.add(j);
        }
      }
      needs.add(earlier);
    }
    List<Integer> open = new ArrayList<>(IntStream.range(0, size).boxed().toList());
    List<T> result = new ArrayList<>();
    while (!open.isEmpty()) {
      // the values of events which need each other have no order
      Integer next = open.stream().filter(i -> Collections.disjoint(needs.get(i), open)).findFirst()
          .orElse(open.get(0));
      result.add(events.get(next));
      open.remove(next);
    }
    return result;
  }

  // --------------------------------------------------------------------------- the solution

  /**
   * The equations, conditions and events for <code>NDSolve</code>.
   *
   * @param more gives the changes to make at an event besides the ones of the model
   */
  IASTAppendable system(List<ISymbol> functions, IExpr eventTag,
      BiFunction<Reaction, List<Relation>, List<Relation>> more) {
    IASTAppendable system = F.ListAlloc();
    equations.forEach(e -> system.append(F.Equal(e.lhs(), e.rhs())));
    unknowns.forEach(v -> functions.add(v.symbol));
    discrete.forEach(v -> functions.add(v.symbol));
    initial.forEach((v, value) -> system.append(F.Equal(F.unaryAST1(v.symbol, from), value)));
    openConditions.forEach(c -> system.append(
        F.Equal(F.subst(c.lhs(), model.time, from), F.subst(c.rhs(), model.time, from))));
    Set<IExpr> states = states();
    if (openConditions.isEmpty()) {
      for (Variable variable : unknowns) {
        if (!initial.containsKey(variable) && !states.contains(model.valueOf(variable))) {
          // the search for the value which solves the equations starts here
          system.append(F.Equal(F.unaryAST1(variable.symbol, from),
              variable.start != null && isNumber(variable.start) ? variable.start : F.C0));
        }
      }
    }
    if (states.isEmpty()) {
      // something to integrate
      ISymbol clock = FlatModel.newSymbol("clock");
      system.append(F.Equal(derivative(F.unaryAST1(clock, model.time)), F.C1));
      system.append(F.Equal(F.unaryAST1(clock, from), from));
      functions.add(clock);
    }
    Map<List<Reaction>, List<List<Relation>>> changes = new IdentityHashMap<>();
    for (List<Reaction> branches : reactions) {
      Changed others = Changed.by(reactions.stream().filter(other -> other != branches)
          .flatMap(List::stream).toList());
      changes.put(branches, branches.stream().map(branch -> changes(branch, others)).toList());
    }
    List<List<Reaction>> ordered = ordered(reactions,
        branches -> changes.get(branches).stream().flatMap(List::stream).toList());
    IASTAppendable resets = F.ListAlloc();
    Changed.by(reactions.stream().flatMap(List::stream).toList()).reset()
        .forEach(x -> resets.append(definitions.getOrDefault(x, x)));
    for (int i = 0; i < ordered.size(); i++) {
      List<Reaction> branches = ordered.get(i);
      for (int rank = 0; rank < branches.size(); rank++) {
        Reaction reaction = branches.get(rank);
        IExpr condition = engine.evaluate(FlatModel.withoutPre(reaction.condition()));
        if (condition.isFalse()) {
          continue;
        }
        IASTAppendable actions = F.ListAlloc();
        List<Relation> own = changes.get(branches).get(rank);
        own.forEach(c -> actions.append(F.Rule(c.lhs(), c.rhs())));
        more.apply(reaction, own).forEach(c -> actions.append(F.Rule(c.lhs(), c.rhs())));
        if (reaction.isTerminated()) {
          actions.append(F.stringx("StopIntegration"));
        }
        if (eventTag.isPresent()) {
          IExpr mark = reaction.isTerminated() ? F.List(model.time, F.stringx(TERMINATED))
              : model.time;
          actions.append(F.binaryAST2(S.Sow, mark, eventTag));
        }
        IASTAppendable event = F.ast(S.WhenEvent, 3);
        event.append(condition);
        event.append(actions);
        if (branches.size() > 1 || reactions.size() > 1) {
          IASTAppendable last = F.ListAlloc();
          before.forEach((value, symbol) -> {
            if (!actions.isFree(symbol)) {
              last.append(F.Rule(symbol, value));
            }
          });
          event.append(F.Rule(F.stringx("Alternative"),
              F.List(F.ZZ(i), F.ZZ(rank), reaction.isLatch() ? F.C1 : F.C0, last, resets)));
        }
        system.append(event);
      }
    }
    return system;
  }

  private IASTAppendable call(boolean isParametric, IAST system, IExpr target,
      IAST moreDiscrete) {
    IASTAppendable call = F.ast(isParametric ? S.ParametricNDSolveValue
        : S.NDSolveValue);
    call.append(system);
    call.append(target);
    call.append(F.List(model.time, from, to));
    if (isParametric) {
      call.append(symbolic);
    }
    if (!discrete.isEmpty() || !moreDiscrete.isEmpty()) {
      IASTAppendable list = F.ListAlloc();
      discrete.forEach(v -> list.append(v.symbol));
      list.appendArgs(moreDiscrete);
      call.append(F.Rule(S.DiscreteVariables, list));
    }
    call.appendArgs(settings.options);
    return call;
  }

  /**
   * The function of the time for a variable.
   *
   * @param functions the solutions by the symbols of the variables which <code>NDSolve</code>
   *        solves for
   */
  private IExpr function(Variable variable, Map<ISymbol, IExpr> functions) {
    IExpr expr = definitions.get(model.valueOf(variable));
    return expr == null ? functions.get(variable.symbol) : function(expr, functions);
  }

  /** The function of the time for an expression in terms of the solutions. */
  IExpr function(IExpr expr, Map<ISymbol, IExpr> functions) {
    ISymbol s = FlatModel.newSymbol("t");
    IExpr body = F.subst(expr, rates);
    body = F.subst(body, x -> x.isSymbol() && functions.containsKey(x) ? functions.get(x)
        : x.equals(model.time) ? s : F.NIL);
    if (body.isAST1() && body.first().equals(s) && body.head().isFree(s)) {
      return body.head();
    }
    return F.ternaryAST3(S.Function, F.List(s), body, S.Listable);
  }

  /** Run the simulation. {@link F#NIL} if <code>NDSolve</code> found no solution. */
  @AllowNIL
  IExpr run(@AllowNIL IExpr variables) {
    ISymbol tag = FlatModel.newSymbol("event");
    List<ISymbol> symbols = new ArrayList<>();
    IAST system = isStatic() ? F.CEmptyList : system(symbols, tag, (reaction, changes) -> List.of());
    Solution solution = solve(system, symbols, tag, F.CEmptyList);
    return solution == null ? F.NIL : data(selected(variables), solution, F.CEmptyList);
  }

  /** Whether there is nothing to integrate. */
  boolean isStatic() {
    return equations.isEmpty() && reactions.isEmpty();
  }

  /**
   * What <code>NDSolve</code> found, with the functions by the symbols it solved for, and the
   * strings which the events sowed.
   */
  record Solution(Map<ISymbol, IExpr> functions, IAST interval, IAST samples,
      IAST events, Set<String> marks) {
  }

  /**
   * Solve a system for functions, or find the times to show if there are none.
   *
   * @param tag the tag of the times which the events sow
   * @param moreDiscrete discrete variables of the system besides the ones of the model
   * @return <code>null</code> if there is no solution
   */
  Solution solve(IAST system, List<ISymbol> symbols, ISymbol tag, IAST moreDiscrete) {
    Map<ISymbol, IExpr> functions = new HashMap<>();
    TreeSet<Double> events = new TreeSet<>();
    Set<String> marks = new HashSet<>();
    IAST interval = F.List(engine.evalN(from), engine.evalN(to));
    IExpr samples = F.NIL;
    if (!symbols.isEmpty()) {
      IASTAppendable target = F.ListAlloc();
      symbols.forEach(target::append);
      IExpr result = engine.evaluate(
          F.binaryAST2(S.Reap, call(false, system, target, moreDiscrete), tag));
      // the function of a single variable may come without the list
      IAST solution = result.isList2() ? result.first().makeList() : F.CEmptyList;
      if (solution.argSize() != symbols.size()
          || !solution.forAll(f -> f.head().equals(S.InterpolatingFunction))) {
        return null;
      }
      for (int i = 0; i < symbols.size(); i++) {
        functions.put(symbols.get(i), solution.get(i + 1));
      }
      result.second().has(x -> {
        if (x.isReal()) {
          events.add(x.evalf());
        } else if (x.isString()) {
          marks.add(x.toString());
        }
        return false;
      }, false);
      isTerminated = marks.contains(TERMINATED);
      // the last function is a state, a discrete variable or the clock
      IExpr last = solution.last();
      IExpr domain = engine.evaluate(F.unaryAST1(last, F.stringx("Domain")));
      if (domain.isList1() && domain.first().isList2()) {
        interval = (IAST) domain.first();
      }
      IExpr grid = engine.evaluate(F.unaryAST1(last, F.stringx("Grid")));
      if (grid.isList()) {
        samples = ((IAST) grid).map(p -> p.isList1() ? p.first() : p);
      }
    }
    if (samples.isNIL()) {
      double step = (interval.arg2().evalf() - interval.arg1().evalf()) / (SAMPLES - 1);
      double start = interval.arg1().evalf();
      samples = F.mapRange(0, SAMPLES, i -> F.num(start + i * step));
    }
    IASTAppendable times = F.ListAlloc();
    events.forEach(e -> times.append(F.num(e)));
    return new Solution(functions, interval, (IAST) samples, times, marks);
  }

  /** Check that the simulation reached the end of its time range or was terminated by an event. */
  void checkEnd(IAST interval) {
    double end = to.evalf();
    double reached = interval.arg2().evalf();
    if (!isTerminated && end - reached > 1.0e-6 * (end - from.evalf())) {
      throw FlatModel.unsupported("the simulation of " + model.name + " breaks off at the time "
          + interval.arg2() + " before " + to);
    }
  }

  /**
   * The result object.
   *
   * @param sensitivities the rules from a variable and a parameter to a function
   */
  IExpr data(List<Variable> stored, Solution solution, IAST sensitivities) {
    Map<ISymbol, IExpr> functions = solution.functions();
    IASTAppendable values = F.ListAlloc();
    for (Variable variable : stored) {
      values.append(F.Rule(F.stringx(variable.name), function(variable, functions)));
    }
    IASTAppendable parameters = F.ListAlloc();
    parameterValues.forEach((key, value) -> parameters.append(F.Rule(F.stringx(key),
        engine.evaluate(F.subst(value, x -> x.isSymbol() && functions.containsKey(x)
            ? functions.get(x)
            : F.NIL)))));
    Set<IExpr> states = states();
    IAST stateNames = names(stored.stream().filter(v -> states.contains(model.valueOf(v))));
    IAST outputs =
        names(stored.stream().filter(v -> v.isOutput && v.name.indexOf('.') < 0));
    return new SimulationDataExpr(F.stringx(model.name), solution.interval(), values, parameters,
        stateNames, outputs.isEmpty() ? stateNames : outputs, solution.events(),
        solution.samples(), sensitivities);
  }

  private static IAST names(Stream<Variable> variables) {
    IASTAppendable list = F.ListAlloc();
    variables.forEach(v -> list.append(F.stringx(v.name)));
    return list;
  }

  /** The variables whose functions are stored. */
  List<Variable> selected(@AllowNIL IExpr variables) {
    if (!variables.isPresent() || !variables.isList()) {
      return new ArrayList<>(model.variables.values());
    }
    List<Variable> list = new ArrayList<>();
    for (IExpr key : (IAST) variables) {
      List<String> elements = nameOf(key, model.variables.keySet(), engine) != null ? List.of()
          : elementsOf(key, model.variables.keySet());
      if (elements.isEmpty()) {
        list.add(variable(key));
      }
      elements.forEach(name -> list.add(model.variables.get(name)));
    }
    return list;
  }

  /**
   * The function of the symbolic parameters which gives the functions of the variables.
   *
   * @param variables a variable, or a list of them
   */
  IExpr parametric(IExpr variables) {
    List<ISymbol> symbols = new ArrayList<>();
    IASTAppendable system = system(symbols, F.NIL, (reaction, changes) -> List.of());
    Map<ISymbol, IExpr> functions = new HashMap<>();
    symbols.forEach(s -> functions.put(s, s));
    IExpr target = variables.isList()
        ? ((IAST) variables).map(v -> function(variable(v), functions))
        : function(variable(variables), functions);
    return ParametricFunctionExpr
        .newInstance(call(true, system, target, F.CEmptyList), symbolic);
  }
}
