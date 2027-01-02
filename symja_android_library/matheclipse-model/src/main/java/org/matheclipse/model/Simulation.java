package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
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
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MinimumNormNewton;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ParametricFunctionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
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
  /** The numbers which these symbols have in the model, or 1. */
  private final Map<IExpr, IExpr> usualValues = new HashMap<>();

  /** The values of the parameters. */
  private final Map<String, IExpr> parameterValues = new LinkedHashMap<>();
  private final Map<IExpr, IExpr> parameterRules = new HashMap<>();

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
  /** The variables which hold the conditions of the equations between two events. */
  private final Set<Variable> modes = new HashSet<>();
  /** The variables which are left after the definitions, without the discrete ones. */
  private final List<Variable> unknowns = new ArrayList<>();
  /** The expressions of the derivatives <code>x'(t)</code>, as far as they are known. */
  private final IASTAppendable rates = F.ListAlloc();
  /** The initial values of the states and discrete variables. */
  private final Map<Variable, IExpr> initial = new LinkedHashMap<>();
  /** The integers which keep their variable, although an equation gives their value. */
  private final Set<IExpr> kept = new HashSet<>();
  /** The values <code>x(t)</code> of the variables of {@link #lastValue}. */
  private final Set<IExpr> lastValues = new HashSet<>();
  /** The variables for the values of expressions at earlier times, with what they are. */
  private final Map<IExpr, Delay> delays = new LinkedHashMap<>();
  /** Conditions for the initial values which <code>NDSolve</code> has to solve. */
  private final List<Relation> openConditions = new ArrayList<>();

  /** The value which an expression had some time ago. */
  private record Delay(IExpr expr, IExpr duration) {
  }

  /** Whether an event terminated the simulation. */
  private boolean isTerminated = false;
  /** Whether an {@link ImplicitSystem} gives the derivatives of the states in numbers. */
  private boolean isNumeric = false;
  private final Way way;
  /**
   * The message of <code>NDSolve</code> for a start value of a derivative which the equations give
   * already.
   */
  private static final String CONSTRAINT_COUNT = "ndnco";
  /** The message of <code>NDSolve</code> if it can't solve the equations for the derivatives. */
  private static final String NOT_SOLVED = "ndsolve";
  /**
   * The time in milliseconds which <code>NDSolve</code> gets to solve the equations symbolically.
   * It may need minutes for many connected nonlinear parts, which are solved in numbers at once.
   */
  private static final long MAX_TRIAL = 10_000L;
  /**
   * Whether {@link #startsOfRates} aren't used, because the equations give the derivatives or there
   * is no solution near the starts.
   */
  private boolean isWithoutRates = false;
  /** The numeric solution, and the values on which it depends; <code>null</code> without it. */
  private ImplicitSystem implicit = null;
  private List<IExpr> implicitArguments = List.of();
  /** Whether the inputs stay functions of the time without a value. */
  private final boolean isOpen;

  Simulation(FlatModel model, Settings settings, List<IExpr> parametric, EvalEngine engine) {
    this(model, settings, parametric, false, Way.EXPRESSIONS, engine);
    initialValues();
  }

  /** How the derivatives of the states are found. */
  private enum Way {
    /** With expressions of any size. */
    EXPRESSIONS,
    /** With expressions; {@link TooLongException} if they get long. */
    SHORT_EXPRESSIONS,
    /** With numbers for each time. */
    NUMBERS
  }

  /** The expressions got so long that numbers are tried first. */
  private static final class TooLongException extends ArgumentTypeException {
    private static final long serialVersionUID = 1L;

    TooLongException(String message) {
      super(message);
    }
  }

  /**
   * Simulate a model whose equations have no solution near {@link #startsOfRates}.
   *
   * @return <code>null</code> if there is no result either
   */
  private static Run runWithoutRates(Supplier<FlatModel> model, Settings settings,
      Function<Simulation, IExpr> function, EvalEngine engine) {
    List<Runnable> messages = new ArrayList<>();
    try {
      Simulation simulation = Errors.deferMessages(messages, () -> {
        Simulation free = new Simulation(model.get(), settings, List.of(), false,
            Way.SHORT_EXPRESSIONS, engine);
        free.isWithoutRates = true;
        free.initialValues();
        return free;
      });
      if (simulation.isSolvable()) {
        IExpr result = run(simulation, function, messages);
        if (result.isPresent()) {
          messages.forEach(Runnable::run);
          return new Run(simulation, result);
        }
      }
    } catch (ArgumentTypeException unsupported) {
      // the first way gives the message
    }
    return null;
  }

  /** A simulation with the result of a function, which may be {@link F#NIL}. */
  record Run(Simulation simulation, @AllowNIL IExpr result) {
  }

  /**
   * Simulate a model. Its derivatives are found in numbers if that fails with expressions for them.
   * If the expressions only got long, they are used in the end when the numbers fail, too.
   *
   * @param model gives a new flat model at every call: a simulation changes it
   * @param function the function of the simulation which gives the result, {@link F#NIL} if there is
   *        no solution
   */
  static Run run(Supplier<FlatModel> model, Settings settings,
      Function<Simulation, IExpr> function, EvalEngine engine) {
    List<Runnable> messages = new ArrayList<>();
    ArgumentTypeException failure = null;
    Simulation simulation = null;
    boolean isRun = false;
    try {
      simulation = Errors.deferMessages(messages, () -> {
        Simulation first = new Simulation(model.get(), settings, List.of(), false,
            Way.SHORT_EXPRESSIONS, engine);
        first.initialValues();
        return first;
      });
      if (simulation.isSolvable()) {
        isRun = true;
        IExpr result = run(simulation, function, messages);
        if (result.isPresent() || simulation.isNumeric) {
          messages.forEach(Runnable::run);
          return new Run(simulation, result);
        }
      }
    } catch (ArgumentTypeException unsupported) {
      failure = unsupported;
    }
    List<Runnable> others = new ArrayList<>();
    try {
      Simulation other = Errors.deferMessages(others,
          () -> new Simulation(model.get(), settings, List.of(), false, Way.NUMBERS, engine));
      if (other.isNumeric) {
        Errors.deferMessages(others, () -> {
          other.initialValues();
          return other;
        });
        IExpr result = run(other, function, others);
        if (result.isPresent()) {
          others.forEach(Runnable::run);
          return new Run(other, result);
        }
      }
    } catch (ArgumentTypeException unsupported) {
      // the first way gives the message
    }
    if (failure == null && !simulation.isNumeric && !simulation.startsOfRates().isEmpty()) {
      Run free = runWithoutRates(model, settings, function, engine);
      if (free != null) {
        return free;
      }
    }
    if (failure instanceof TooLongException) {
      Simulation last = new Simulation(model.get(), settings, List.of(), engine);
      return new Run(last, function.apply(last));
    }
    messages.forEach(Runnable::run);
    if (failure != null) {
      throw failure;
    }
    return new Run(simulation, isRun ? F.NIL : function.apply(simulation));
  }

  @AllowNIL
  private static IExpr run(Simulation simulation, Function<Simulation, IExpr> function,
      List<Runnable> messages) {
    return Errors.deferMessages(messages, () -> function.apply(simulation));
  }

  /**
   * Whether <code>NDSolve</code> can solve the equations for the derivatives and the other
   * unknowns, tried with a short range of time if they aren't solved for the derivatives.
   */
  private boolean isSolvable() {
    Set<IExpr> solved = new HashSet<>();
    if (isNumeric || equations.stream()
        .allMatch(e -> ImplicitSystem.isDerivative(e.lhs()) && solved.add(e.lhs())
            && derivatives(e.rhs()).isEmpty())) {
      return true;
    }
    String message = trialMessage();
    if (CONSTRAINT_COUNT.equals(message) && !startsOfRates().isEmpty() && isLinearInRates()) {
      // the equations have only one solution for the derivatives, which needs no start
      isWithoutRates = true;
      message = trialMessage();
    }
    return !NOT_SOLVED.equals(message);
  }

  /** Whether the equations are linear in all derivatives together. */
  private boolean isLinearInRates() {
    for (Relation equation : equations) {
      Map<IExpr, IExpr> symbols = new LinkedHashMap<>();
      Stream.of(equation.lhs(), equation.rhs()).flatMap(side -> derivatives(side).stream())
          .forEach(value -> symbols.put(derivative(value), FlatModel.newSymbol("rate")));
      IExpr difference = F.subst(F.Subtract(equation.lhs(), equation.rhs()), symbols);
      for (IExpr rate : symbols.values()) {
        IExpr slope = engine.evaluate(F.D(difference, rate));
        if (symbols.values().stream().anyMatch(other -> !slope.isFree(other))) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The name of the message of <code>NDSolve</code> for a short range of time, or null;
   * {@link #NOT_SOLVED} if it takes too long.
   */
  private String trialMessage() {
    List<ISymbol> symbols = new ArrayList<>();
    IAST system = system(symbols, F.NIL, (reaction, changes) -> List.of());
    IASTAppendable target = F.ListAlloc();
    symbols.forEach(target::append);
    return TimeLimits.call(engine, () -> {
      engine.setMessageShortcut(null);
      engine.evalQuiet(call(false, system, target, F.CEmptyList, shortEnd()));
      return engine.getMessageShortcut();
    }, MAX_TRIAL, () -> NOT_SOLVED);
  }

  /**
   * The equations of a model whose inputs <code>u(t)</code> are open, without initial values. They
   * can't be simulated.
   */
  static Simulation withOpenInputs(FlatModel model, Settings settings, EvalEngine engine) {
    return new Simulation(model, settings, List.of(), true, Way.EXPRESSIONS, engine);
  }

  private Simulation(FlatModel model, Settings settings, List<IExpr> parametric, boolean isOpen,
      Way way, EvalEngine engine) {
    this.model = model;
    this.settings = settings;
    this.isOpen = isOpen;
    this.engine = engine;
    this.way = way;
    IAST range = range(model.experiment, settings, engine);
    this.from = range.arg1();
    this.to = range.arg2();
    overwrite(parametric);
    parameters();
    prepare();
    if (!solveNumerically(way == Way.NUMBERS)) {
      eliminate();
    }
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

  /** Whether the equations contain values at earlier times. */
  boolean hasDelays() {
    return !delays.isEmpty();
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
        addSymbolic(parameter.symbol,
            parameter.value() == null ? F.NIL : model.exampleValue(parameter));
        parameter.value = parameter.symbol;
      } else {
        Variable variable = variable(key);
        ISymbol symbol = FlatModel.newSymbol(variable.symbol.getSymbolName() + "_start");
        addSymbolic(symbol, variable.start == null ? F.NIL : variable.start);
        start(variable, symbol);
      }
    }
  }

  /** @param value the value in the model, which may be unknown */
  private void addSymbolic(ISymbol symbol, IExpr value) {
    symbolic.append(symbol);
    IExpr number = value.isPresent() ? engine.evalN(value) : F.NIL;
    usualValues.put(symbol, number.isReal() ? number : F.C1);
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
    parameterRules.put(FlatModel.START_TIME, startTime());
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
        IExpr value = withKnownBranches(withKnownParameters(parameter.value), open);
        if (value.isFree(x -> open.contains(x), false)) {
          value = engine.evaluate(value);
          boolean isValue = value.isTrue() || value.isFalse() || value.isString()
              || isNumber(value) || isHeldValue(value);
          if (!isValue) {
            throw FlatModel
                .unsupported("the value of " + entry.getKey() + " isn't a number: " + value);
          }
          parameterValues.put(entry.getKey(), value);
          open.remove(parameter.symbol);
          if (!value.equals(parameter.symbol)) {
            parameterRules.put(parameter.symbol, value);
          }
          isChanged = true;
        }
      }
    }
    model.parameters.forEach((name, parameter) -> {
      if (!parameterValues.containsKey(name)) {
        openParameters.put(parameter.symbol, name);
      }
    });
  }

  /** The names of the parameters without a value. */
  private final Map<IExpr, String> openParameters = new HashMap<>();

  /**
   * An expression without the branches which aren't used, if their conditions are known: they may
   * contain the parameter itself.
   */
  private IExpr withKnownBranches(IExpr expr, Set<ISymbol> open) {
    return FlatModel.replace(expr, x -> {
      if (!x.isAST(S.If, 4) || !x.first().isFree(y -> open.contains(y), false)) {
        return F.NIL;
      }
      IExpr condition = engine.evaluate(x.first());
      return condition.isTrue() || condition.isFalse()
          ? withKnownBranches(((IAST) x).get(condition.isTrue() ? 2 : 3), open)
          : F.NIL;
    });
  }

  private IExpr withKnownParameters(IExpr expr) {
    return F.subst(expr, x -> parameterRules.getOrDefault(x, F.NIL));
  }

  /** Whether a value depends on parameters whose values only the initial equations give. */
  private boolean isHeldValue(IExpr value) {
    return isNumber(F.subst(value, x -> {
      Variable variable = model.variableOf(x);
      return variable != null && variable.isHeld ? F.C1D2 : F.NIL;
    }));
  }

  /** Whether a value is a number once the symbolic parameters have values. */
  private boolean isNumber(IExpr value) {
    return symbolic.isEmpty() ? value.isRealResult() || value.isNumericFunction(true)
        : value.isNumericFunction(x -> symbolic.contains(x) ? "" : null);
  }

  /** The expression with the values of the parameters. */
  private IExpr withParameters(IExpr expr) {
    IExpr result = delayed(evaluate(withKnownParameters(expr)));
    if (!openParameters.isEmpty()) {
      result.has(x -> {
        if (openParameters.containsKey(x)) {
          throw FlatModel
              .unsupported("the parameter " + openParameters.get(x) + " has no value");
        }
        return false;
      }, true);
    }
    return result;
  }

  /** Give each <code>delay(expression, time)</code> a variable. */
  private IExpr delayed(IExpr expr) {
    return expr.isFree(FlatModel.DELAY) ? expr : FlatModel.replace(expr, x -> {
      if (!x.isAST(FlatModel.DELAY, 3)) {
        return F.NIL;
      }
      // the earlier values of a truth value are kept as numbers
      boolean isTruthValue = FlatModel.isTruthValue(x.first());
      UnaryOperator<IExpr> result = kept -> isTruthValue ? F.Greater(kept, F.C1D2) : kept;
      Delay delay = new Delay(evaluate(model.number(delayed(x.first()))),
          evaluate(delayed(x.second())));
      if (delay.expr.isNumericFunction() || delay.duration.isPossibleZero(false)) {
        return result.apply(delay.expr);
      }
      if (delay.duration.isNumericFunction() && !delay.duration.isPositiveResult()) {
        throw FlatModel.unsupported(
            "the time of a delay in " + model.name + " is negative: " + delay.duration);
      }
      for (Map.Entry<IExpr, Delay> entry : delays.entrySet()) {
        if (entry.getValue().equals(delay)) {
          return result.apply(entry.getKey());
        }
      }
      Variable variable = new Variable("delayed", "Real", false, false);
      IExpr value = model.valueOf(variable);
      byValue.put(value, variable);
      delays.put(value, delay);
      return result.apply(value);
    });
  }

  /**
   * Add the equations of the values at earlier times. An expression which isn't one of the variables
   * gets one, whose earlier values are kept.
   */
  private void delayEquations() {
    delays.forEach((value, delay) -> {
      IExpr kept = delay.expr;
      Variable source = byValue.get(kept);
      if (source == null || !unknowns.contains(source) && !discrete.contains(source)) {
        source = new Variable("source", "Real", false, false);
        kept = model.valueOf(source);
        byValue.put(kept, source);
        unknowns.add(source);
        equations.add(new Relation(kept, delay.expr));
      }
      unknowns.add(byValue.get(value));
      equations.add(new Relation(value,
          F.unaryAST1(kept.head(), engine.evaluate(F.Subtract(model.time, delay.duration)))));
    });
  }

  /** The expression where a value at an earlier time is the one at the start. */
  private IExpr withoutDelays(IExpr expr) {
    return F.subst(expr, x -> {
      if (delays.containsKey(x)) {
        IExpr value = delays.get(x).expr;
        // a loop is left to the equations
        return value.isFree(delays::containsKey, false) ? value : F.NIL;
      }
      return x.isAST1() && !x.first().equals(model.time) && !x.first().isFree(model.time)
          && byValue.containsKey(F.unaryAST1(x.head(), model.time))
              ? F.unaryAST1(x.head(), model.time)
              : F.NIL;
    });
  }

  /**
   * Evaluate an expression, in which <code>Boole(c) > 1/2</code> stands for <code>c</code> and so
   * does <code>c > 1/2</code> for a truth value <code>c</code>.
   */
  private IExpr evaluate(IExpr expr) {
    return engine.evaluate(F.subst(expr, x -> {
      boolean isGreater = x.isAST(S.Greater, 3);
      if (!isGreater && !x.isAST(S.Less, 3) && !x.isAST(S.LessEqual, 3)
          || !x.second().equals(F.C1D2)) {
        return F.NIL;
      }
      IExpr value = x.first();
      value = value.isAST(S.Boole, 2) ? evaluate(value.first())
          : value.isTrue() || value.isFalse() ? value : F.NIL;
      return isGreater || value.isNIL() ? value : F.Not(value);
    }));
  }

  private IExpr replace(IExpr expr, IAST rules) {
    IExpr result = F.subst(expr, rules);
    return result == expr ? expr : evaluate(result);
  }

  // ------------------------------------------------------------------------- the equations

  /**
   * The condition which becomes true when an integer changes, for {@link FlatModel#CHANGE}; another
   * condition stays as it is.
   *
   * @param last gets the variable with the value of the integer at the last event, which needs an
   *        assignment in each branch
   */
  private IExpr jump(IExpr trigger, Map<IExpr, IExpr> last) {
    return trigger.isAST(FlatModel.CHANGE, 2)
        ? F.Unequal(trigger.first(), last.computeIfAbsent(trigger.first(), this::lastValue))
        : trigger;
  }

  /** A new discrete variable, which has the value of an integer at the start and after events. */
  private IExpr lastValue(IExpr value) {
    Variable last = new Variable("last", "Integer", false, false);
    IExpr before = model.valueOf(last);
    byValue.put(before, last);
    discrete.add(last);
    conditions.add(new Relation(before, value));
    lastValues.add(before);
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
                withKnownParameters(i == 0 ? condition.rhs() : condition.lhs()),
                x -> x.equals(model.time) ? from : F.NIL));
            if (isNumber(value)) {
              variable.start = value;
              variable.isFixed = true;
              parameterRules.put(symbol, value);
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
            FlatModel.zeroOrOne(engine.evaluate(withKnownParameters(variable.start)));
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
      boolean hasFlanks = false;
      for (Reaction reaction : branches) {
        Reaction all = withSampleTimes(map(reaction, this::withParameters));
        List<IExpr> triggers = triggers(all);
        List<IExpr> guarded = triggers.stream().filter(Simulation::isGuarded).toList();
        if (!guarded.isEmpty()
            && (reaction != branches.get(branches.size() - 1) || reaction.isTerminated())) {
          throw FlatModel.unsupported("an event of " + model.name + " contains edge or change as"
              + " a part of another condition, and another branch or terminate");
        }
        Reaction together = all;
        Set<IExpr> changed = new LinkedHashSet<>();
        guarded.forEach(x -> changed.addAll(changedIn(x.second())));
        if (guarded.size() > 1 || !changed.isEmpty()) {
          hasFlanks = true;
          // they may happen at the same time, when only one of them changes the variables
          together = guarded(all, F.ast(guarded.stream()
              .map(x -> F.And(happens(x.first(), last),
                  F.subst(withSampleTimes(x.second()), y -> y.isAST(FlatModel.PRE, 2) ? y
                      : changed.contains(y) ? F.unaryAST1(AFTER, y) : F.NIL)))
              .toArray(IExpr[]::new), S.Or));
          triggers.replaceAll(x -> isGuarded(x) ? flank(x.first()) : x);
          changed.forEach(x -> triggers.add(F.unaryAST1(FLANK, F.unaryAST1(FlatModel.CHANGE, x))));
        }
        // each condition of when {a, b} triggers on its own
        for (IExpr trigger : new LinkedHashSet<>(triggers)) {
          Reaction branch = all;
          if (isGuarded(trigger)) {
            branch = guarded(all, withSampleTimes(trigger.second()));
            trigger = trigger.first();
          } else if (trigger.isAST(FLANK, 2)) {
            branch = together;
            trigger = trigger.first();
          }
          branch = withValuesBefore(branch, trigger);
          if (!trigger.isFree(FlatModel.INITIAL)) {
            IExpr atStart = engine.evaluate(F.subst(trigger, FlatModel.INITIAL, S.True));
            starts.add(withCondition(withInitial(branch, S.True), atStart));
            trigger = engine.evaluate(F.subst(trigger, FlatModel.INITIAL, S.False));
          }
          if (trigger.isFalse()) {
            continue;
          }
          if (trigger.isAST(FlatModel.LATCH, 2)) {
            IExpr condition = comparedAsIntegers(trigger.first());
            list.add(withCondition(withInitial(branch, S.False), engine.evaluate(condition)));
            continue;
          }
          list.add(withCondition(withInitial(branch, S.False),
              comparedAsIntegers(jump(trigger, last))));
        }
      }
      if (!last.isEmpty()) {
        boolean guards = hasFlanks;
        list.replaceAll(reaction -> {
          // an equation may already give the new value
          Reaction branch = map(reaction, expr -> F.subst(expr, x -> {
            IExpr value = x.isAST(FlatModel.PRE, 2) ? model.number(x.first()) : F.NIL;
            IExpr before = last.get(value);
            return before == null || discrete.contains(byValue.get(value)) ? F.NIL
                : F.unaryAST1(FlatModel.PRE, value.equals(x.first()) ? before
                    : F.Greater(before, F.C1D2));
          }));
          List<Relation> assignments = new ArrayList<>(branch.assignments());
          last.forEach((value, before) -> assignments
              .add(new Relation(before, guards ? F.unaryAST1(AFTER, value) : value)));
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
   * The conditions of an event. If several of them become true at the same time, the first one counts:
   * this is one whose value before the event is used.
   */
  private List<IExpr> triggers(Reaction reaction) {
    List<IExpr> triggers = new ArrayList<>();
    for (IExpr trigger : reaction.condition().makeList()) {
      triggers.add(trigger);
    }
    Predicate<IExpr> isUsedBefore = trigger -> withValuesBefore(reaction,
        isGuarded(trigger) ? trigger.first() : trigger) != reaction;
    if (triggers.size() > 1) {
      // one with a further condition may change nothing, so another one at this time comes before
      triggers.sort(Comparator
          .comparing(Simulation::isGuarded)
          .thenComparing(trigger -> !isUsedBefore.test(trigger)));
    }
    return triggers;
  }

  /**
   * The event of one condition <code>b</code> or <code>not b</code>, which was false before. An
   * equation determines <code>b</code>, so it may already have its new value.
   *
   * @return the <code>reaction</code> itself if it doesn't use this value
   */
  private Reaction withValuesBefore(Reaction reaction, IExpr trigger) {
    IExpr number = numberOf(trigger);
    if (number.isNIL() || discrete.contains(byValue.get(number))) {
      return reaction;
    }
    IExpr isTrue = F.Greater(number, F.C1D2);
    boolean wasTrue = !trigger.equals(isTrue);
    UnaryOperator<IExpr> before = x -> x.equals(isTrue) ? F.booleSymbol(wasTrue)
        : x.equals(number) ? wasTrue ? F.C1 : F.C0 : F.NIL;
    boolean[] isUsed = new boolean[1];
    Reaction result = map(reaction, expr -> {
      IExpr changed = F.subst(expr, x -> {
        if (!x.isAST(FlatModel.PRE, 2) || x.isFree(number)) {
          return F.NIL;
        }
        isUsed[0] = true;
        IExpr value = FlatModel.withoutPre(F.subst(x.first(), before));
        return value.isFree(byValue::containsKey, false) ? value
            : F.unaryAST1(FlatModel.PRE, value);
      });
      return changed == expr ? expr : engine.evaluate(changed);
    });
    return isUsed[0] ? result : reaction;
  }

  /** The number of the variable in a condition <code>b</code> or <code>not b</code>. */
  @AllowNIL
  private IExpr numberOf(IExpr condition) {
    IExpr number = condition.isAST2() ? condition.first() : F.NIL;
    Variable variable = byValue.get(number);
    if (variable == null || !variable.isBoolean()) {
      return F.NIL;
    }
    IExpr isTrue = F.Greater(number, F.C1D2);
    return condition.equals(isTrue) || condition.equals(engine.evaluate(F.Not(isTrue))) ? number
        : F.NIL;
  }

  /**
   * The Integer and Boolean variables of the equations whose value now and before the event a
   * condition compares, as in <code>edge(b)</code>. The value before is only known if the event
   * also looks at each change of them.
   */
  private Set<IExpr> changedIn(IExpr condition) {
    Set<IExpr> before = new HashSet<>();
    IExpr now = F.subst(condition, x -> {
      if (!x.isAST(FlatModel.PRE, 2)) {
        return F.NIL;
      }
      before.addAll(integers(x.first()));
      return F.C0;
    });
    Set<IExpr> changed = integers(now);
    changed.retainAll(before);
    return changed;
  }

  private Set<IExpr> integers(IExpr expr) {
    Set<IExpr> integers = new LinkedHashSet<>();
    expr.isFree(x -> {
      Variable variable = byValue.get(x);
      if (variable != null && variable.isInteger() && !discrete.contains(variable)) {
        integers.add(x);
      }
      return false;
    }, false);
    return integers;
  }

  private static boolean isGuarded(IExpr trigger) {
    return trigger.isAST(FlatModel.GUARDED, 3);
  }

  /** The head of a trigger which several conditions with further conditions have in common. */
  private static final ISymbol FLANK = F.Dummy("flank");

  /**
   * The head of a value just after the current time, where <code>time > 2</code> already holds at
   * the time 2.
   */
  private static final ISymbol AFTER = F.Dummy("after");

  /** The trigger of an instant: a Boolean variable triggers whenever it changes. */
  private IExpr flank(IExpr instant) {
    IExpr number = numberOf(instant);
    return F.unaryAST1(FLANK,
        number.isPresent() ? F.unaryAST1(FlatModel.CHANGE, number) : instant);
  }

  /**
   * Whether an instant is now, when an event changes the variables.
   *
   * @param last the variables with the values at the last event of the same branches
   */
  private IExpr happens(IExpr instant, Map<IExpr, IExpr> last) {
    if (instant.isAST(FlatModel.SAMPLE, 3)) {
      return withSampleTimes(instant);
    }
    IExpr number = instant.isAST(FlatModel.CHANGE, 2) ? instant.first() : numberOf(instant);
    if (number.isNIL()) {
      return F.And(instant, F.Not(F.unaryAST1(FlatModel.PRE, instant)));
    }
    IExpr before = F.unaryAST1(FlatModel.PRE, last.computeIfAbsent(number, this::lastValue));
    IExpr now = F.unaryAST1(AFTER, number);
    IExpr isChanged = F.Greater(F.Abs(F.Subtract(now, before)), F.C1D2);
    return instant.isAST(FlatModel.CHANGE, 2) ? isChanged
        : F.And(isChanged, F.subst(instant, number, now));
  }

  /** The distance of an event to the time of a sample which is at the same time. */
  private static final double SAMPLE_TOLERANCE = 1.0e-8;

  /** An event in whose changes each sample is a condition of the current time. */
  private Reaction withSampleTimes(Reaction reaction) {
    return new Reaction(reaction.condition(), map(reaction.assignments(), this::withSampleTimes),
        map(reaction.reinits(), this::withSampleTimes), reaction.isTerminated(),
        reaction.isLatch());
  }

  /** A condition with <code>sample(start, interval)</code> as conditions of the current time. */
  private IExpr withSampleTimes(IExpr condition) {
    return F.subst(condition, x -> {
      if (!x.isAST(FlatModel.SAMPLE, 3)) {
        return F.NIL;
      }
      Times times = times(x);
      double interval = times.interval().evalf();
      double tolerance = Math.min(interval / 4,
          SAMPLE_TOLERANCE * Math.max(1.0, Math.max(Math.abs(from.evalf()), Math.abs(to.evalf()))));
      IExpr sinceFirst = F.Plus(F.Subtract(model.time, times.first()), F.num(tolerance));
      return F.And(F.Greater(sinceFirst, F.C0),
          F.Less(F.Mod(sinceFirst, times.interval()), F.num(2 * tolerance)));
    });
  }

  /**
   * Write the relation <code>n == 3</code> between integers in a condition as an inequality, which
   * holds in the neighbourhood of the integer: an event triggers when the whole condition becomes
   * true, not at the zero of the difference. An inequality like <code>n > 0</code> gets a bound
   * between two integers, so that the difference can't stay at zero until it jumps.
   */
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

  /** The branch which leaves everything as it was if the condition doesn't hold. */
  private static Reaction guarded(Reaction reaction, IExpr condition) {
    return new Reaction(reaction.condition(),
        reaction.assignments().stream()
            .map(c -> new Relation(c.lhs(),
                F.If(condition, c.rhs(), F.unaryAST1(FlatModel.PRE, c.lhs()))))
            .toList(),
        reaction.reinits().stream()
            .map(c -> new Relation(c.lhs(), F.If(condition, c.rhs(), c.lhs()))).toList(),
        false, reaction.isLatch());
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

  /**
   * What an equation contains.
   *
   * @param values the functions of the time and the derivatives in it
   * @param states the functions whose derivatives it contains
   */
  private record Uses(Set<IExpr> values, List<IExpr> states) {
  }

  /** What the equations contain; an equation is never changed, but replaced by another one. */
  private final Map<Relation, Uses> uses = new IdentityHashMap<>();

  private Uses uses(Relation relation) {
    Uses known = uses.get(relation);
    if (known == null) {
      if (uses.size() > 10_000 + 4 * equations.size()) {
        // most of them belong to equations which were replaced
        uses.clear();
      }
      Set<IExpr> values = new HashSet<>();
      Set<IExpr> states = new LinkedHashSet<>();
      for (IExpr side : List.of(relation.lhs(), relation.rhs())) {
        states.addAll(derivatives(side));
        side.has(x -> {
          if (x.isAST1() && x.first().equals(model.time)) {
            values.add(x);
          }
          return false;
        }, true);
      }
      known = new Uses(values, List.copyOf(states));
      uses.put(relation, known);
    }
    return known;
  }

  /** The parts of an equation with which numbers are used instead of expressions. */
  private static final int MAX_SIZE = 50_000;

  /** The parts of the longer equations which are evaluated, before numbers are used instead. */
  private static final int MAX_WORK = 3_000_000;

  /** An equation with fewer parts doesn't count as a longer one. */
  private static final int SMALL_SIZE = 1000;

  private int work = 0;

  /**
   * Replace a variable in an equation. Definitions which are put into each other may grow without
   * bound; then the equations are solved in numbers.
   */
  private IExpr inserted(IExpr expr, IAST rules) {
    IExpr result = F.subst(expr, rules);
    if (result == expr) {
      return expr;
    }
    if (way == Way.SHORT_EXPRESSIONS) {
      int size = Procedure.size(result, 0, MAX_SIZE);
      work += size > SMALL_SIZE ? size : 0;
      if (size > MAX_SIZE || work > MAX_WORK) {
        throw new TooLongException("the equations of " + model.name + " get too long");
      }
    }
    return evaluate(result);
  }

  /** Replace a variable everywhere by its expression. */
  private void define(IExpr value, IExpr expr) {
    IASTAppendable rules = F.ListAlloc(2);
    rules.append(F.Rule(value, expr));
    IExpr derivative = derivative(value);
    boolean isDifferentiated = Stream.of(equations, conditions)
        .flatMap(List::stream).anyMatch(e -> uses(e).values.contains(derivative))
        || Stream.concat(starts.stream(), reactions.stream().flatMap(List::stream))
            .anyMatch(r -> contains(r, derivative));
    if (isDifferentiated) {
      rules.append(F.Rule(derivative, differentiate(expr)));
    }
    Predicate<Relation> isUnchanged = e -> !uses(e).values.contains(value)
        && !(isDifferentiated && uses(e).values.contains(derivative));
    equations.replaceAll(e -> isUnchanged.test(e) ? e
        : new Relation(shorter(inserted(e.lhs(), rules)), shorter(inserted(e.rhs(), rules))));
    conditions.replaceAll(e -> isUnchanged.test(e) ? e
        : new Relation(replace(e.lhs(), rules), replace(e.rhs(), rules)));
    reactions.replaceAll(
        branches -> branches.stream().map(r -> map(r, e -> replace(e, rules))).toList());
    starts.replaceAll(r -> map(r, e -> replace(e, rules)));
    replaceInDelays(rules);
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
    IExpr result = F.subst(model.rate(expr),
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
    joinFlows();
    Set<IExpr> states = states();
    boolean isAlgebraic = true;
    Map<Relation, Set<IExpr>> notAlgebraic = new IdentityHashMap<>();
    Map<Relation, Set<IExpr>> notSmall = new IdentityHashMap<>();
    Map<Relation, Set<IExpr>> notUpstream = new IdentityHashMap<>();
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
        Solved solved = firstSolved((equation, known) -> solvedForAlgebraic(equation, known, false),
            states, notAlgebraic);
        if (solved == null) {
          solved = firstSolved((equation, known) -> solvedForAlgebraic(equation, known, true),
              states, notSmall);
        }
        if (solved == null) {
          solved = firstSolved(this::solvedForUpstream, states, notUpstream);
        }
        if (solved != null) {
          found = solved.number;
          value = solved.definition.lhs();
          expr = solved.definition.rhs();
        }
      }
      if (found >= 0) {
        equations.remove(found);
        unknowns.remove(byValue.get(value));
        if (isLargeInteger(value, expr)) {
          keep(value, expr);
        } else {
          define(value, expr);
        }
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
    delayEquations();
    evaluateBranches();
    useGivenRates();
    holdConditions();
    separateRates();
    for (int known = -1; known < rates.argSize();) {
      engine.checkTimeLimit();
      known = rates.argSize();
      for (Relation equation : equations) {
        rate(equation);
      }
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

  /** The number of an equation, and the definition of a variable which follows from it. */
  private record Solved(int number, Relation definition) {
  }

  /**
   * The first equation which can be solved.
   *
   * @param solver gives the definition for an equation and the states, or <code>null</code>
   * @param unsolved the equations without a solution, with the states in them at that time
   * @return <code>null</code> if there is none
   */
  private Solved firstSolved(BiFunction<Relation, Set<IExpr>, Relation> solver, Set<IExpr> states,
      Map<Relation, Set<IExpr>> unsolved) {
    for (int i = 0; i < equations.size(); i++) {
      Relation equation = equations.get(i);
      Set<IExpr> used =
          uses(equation).values.stream().filter(states::contains).collect(Collectors.toSet());
      if (used.equals(unsolved.get(equation))) {
        continue;
      }
      engine.checkTimeLimit();
      Relation definition = solver.apply(equation, states);
      if (definition != null) {
        return new Solved(i, definition);
      }
      unsolved.put(equation, used);
    }
    return null;
  }

  /** The size of a value which isn't worth a variable of its own. */
  private static final int SMALL_VALUE = 8;

  /** The size of the copies of one integer in the equations above which it gets events. */
  private static final int MAX_COPIES = 2000;

  /**
   * Whether the equations would grow a lot with the value of an Integer or Boolean variable in place
   * of the variable. Tables of the values of logic gates which follow each other do that.
   */
  private boolean isLargeInteger(IExpr value, IExpr expr) {
    if (!byValue.get(value).isInteger() || !expr.isFree(S.Derivative, true)
        || expr.isFree(model.time) || expr.leafCount() <= SMALL_VALUE) {
      return false;
    }
    final long size = expr.leafCount();
    final long[] copies = new long[1];
    UnaryOperator<IExpr> count = e -> F.subst(e, x -> {
      copies[0] += x.equals(value) ? 1 : 0;
      return F.NIL;
    });
    equations.forEach(e -> map(List.of(new Relation(e.lhs(), F.List(e.lhs(), e.rhs()))), count));
    reactions.forEach(branches -> branches.forEach(r -> map(r, count)));
    return copies[0] > 1 && copies[0] * size > MAX_COPIES;
  }

  /** Give an integer which an equation determines its new value in an event. */
  private void keep(IExpr value, IExpr expr) {
    discrete.add(byValue.get(value));
    kept.add(value);
    conditions.add(new Relation(value, expr));
    reactions.add(List.of(new Reaction(comparedAsIntegers(F.Unequal(value, expr)),
        List.of(new Relation(value, expr)), List.of(), false, true)));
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
    replaceInDelays(later);
  }

  private void replaceInDelays(IAST rules) {
    delays.replaceAll(
        (x, delay) -> new Delay(replace(delay.expr, rules), replace(delay.duration, rules)));
  }

  /**
   * Evaluate the branches of the conditions, which <code>If</code> and <code>Piecewise</code>
   * leave as they are until their condition is known.
   */
  private void evaluateBranches() {
    mapAll(this::withEvaluatedBranches);
  }

  /** Change all expressions of the equations, conditions, events and definitions. */
  private void mapAll(UnaryOperator<IExpr> evaluated) {
    equations.replaceAll(e -> new Relation(evaluated.apply(e.lhs()), evaluated.apply(e.rhs())));
    conditions.replaceAll(e -> new Relation(evaluated.apply(e.lhs()), evaluated.apply(e.rhs())));
    reactions.replaceAll(branches -> branches.stream().map(r -> map(r, evaluated)).toList());
    starts.replaceAll(r -> map(r, evaluated));
    definitions.replaceAll((value, expr) -> evaluated.apply(expr));
  }

  private IExpr withEvaluatedBranches(IExpr expr) {
    IExpr result = F.subst(expr, x -> {
      if (!x.isAST(S.If, 4) && !x.isAST(S.Piecewise, 3)) {
        return F.NIL;
      }
      engine.checkTimeLimit();
      return ((IAST) x).map(part -> part.isList() ? ((IAST) part).map(this::branch) : branch(part));
    });
    return result == expr ? expr : evaluate(result);
  }

  /** A value or a condition of a branch; a value without a number stays for its condition. */
  private IExpr branch(IExpr part) {
    if (part.isList()) {
      return ((IAST) part).map(this::branch);
    }
    IExpr result = engine.evalQuiet(withEvaluatedBranches(part));
    return result.isIndeterminate() || result.isDirectedInfinity() ? part : result;
  }

  // ------------------------------------------------------------------- the numeric solution

  /** The most equations which are solved as expressions. */
  private static final int MAX_SYMBOLIC = 300;

  /** The parts of the model which the preparation of a numeric solution changes. */
  private record Snapshot(List<Relation> equations, List<Relation> conditions,
      List<List<Reaction>> reactions, List<Reaction> starts, Map<IExpr, IExpr> definitions,
      Set<Variable> discrete, List<Variable> unknowns, Map<Variable, IExpr> values) {
  }

  /**
   * Solve equations for the derivatives in numbers if they contain equations between states and the
   * factors of the derivatives depend on the states, as the ones of bodies in space do.
   *
   * @param isNeeded whether the equations can't be solved as expressions
   * @return <code>false</code> if the equations are solved as expressions
   */
  private boolean solveNumerically(boolean isNeeded) {
    if (isOpen || !symbolic.isEmpty() || hasDelays() || equations.size() != unknowns.size()
        || !isNeeded && states().isEmpty()) {
      return false;
    }
    Map<Variable, IExpr> values = new HashMap<>();
    model.variables.values().forEach(v -> values.put(v, v.start));
    Snapshot last = new Snapshot(List.copyOf(equations), List.copyOf(conditions),
        List.copyOf(reactions), List.copyOf(starts), new LinkedHashMap<>(definitions),
        new LinkedHashSet<>(discrete), List.copyOf(unknowns), values);
    isNumeric = true;
    try {
      withoutAliases();
      joinFlows();
      withoutInitial();
      mapAll(Simulation::finite);
      model.variables.values().stream().filter(v -> v.start != null)
          .forEach(v -> v.start = finite(v.start));
      equations.replaceAll(e -> new Relation(withChoices(e.lhs()), withChoices(e.rhs())));
      evaluateBranches();
      addDerivatives();
      ImplicitSystem system = implicitSystem();
      if (isNeeded || system.coupled() > 0 || system.isReduced()
          && (!system.constraints().isEmpty() || unknowns.size() > MAX_SYMBOLIC)) {
        if (holdAllConditions()) {
          system = implicitSystem();
        }
        use(system);
        return true;
      }
    } catch (ArgumentTypeException unsupported) {
      // the other way gives a result or the message
    }
    isNumeric = false;
    restore(equations, last.equations);
    restore(conditions, last.conditions);
    restore(reactions, last.reactions);
    restore(starts, last.starts);
    restore(discrete, last.discrete);
    restore(unknowns, last.unknowns);
    definitions.clear();
    definitions.putAll(last.definitions);
    last.values.forEach((variable, start) -> variable.start = start);
    return false;
  }

  private static <T> void restore(Collection<T> list, Collection<T> last) {
    list.clear();
    list.addAll(last);
  }

  /** The number for an infinite value, the largest one of <code>Modelica.Constants</code>. */
  private static final double INFINITE = 1.0e60;

  /** An expression with large numbers in place of infinite ones. */
  private static IExpr finite(IExpr expr) {
    return F.subst(expr, x -> x.isInfinity() ? F.num(INFINITE)
        : x.isNegativeInfinity() ? F.num(-INFINITE) : F.NIL);
  }

  /**
   * An expression with choices in place of <code>Min</code> and <code>Max</code>. Their conditions
   * can be held, and between two events a limited value like the one of an amplifier is linear.
   */
  private IExpr withChoices(IExpr expr) {
    if (!expr.isAST()) {
      return expr;
    }
    IExpr result = ((IAST) expr).map(this::withChoices);
    boolean isMax = result.isAST(S.Max, 3);
    if (!isMax && !result.isAST(S.Min, 3) || result.isFree(byValue::containsKey, false)) {
      return result;
    }
    IExpr a = result.first();
    IExpr b = result.second();
    if (a.isNumericFunction() && b.isAST(S.If, 4) && isChoice(b.first(), b.second())) {
      // both limits belong to the same value
      IAST inner = (IAST) b;
      return F.If(isMax ? F.Less(inner.arg3(), a) : F.Greater(inner.arg3(), a), a, inner);
    }
    return F.If(isMax ? F.Greater(a, b) : F.Less(a, b), a, b);
  }

  private static boolean isChoice(IExpr condition, IExpr limit) {
    return condition.isAST2() && limit.isNumericFunction() && condition.first().equals(limit);
  }

  /** Add equations for the derivatives which only the conditions and events contain. */
  private void addDerivatives() {
    Set<IExpr> states = states();
    Set<IExpr> used = new LinkedHashSet<>();
    UnaryOperator<IExpr> collect = expr -> {
      used.addAll(derivatives(expr));
      return expr;
    };
    conditions.forEach(e -> used.addAll(derivatives(F.List(e.lhs(), e.rhs()))));
    reactions.forEach(branches -> branches.forEach(r -> map(r, collect)));
    starts.forEach(r -> map(r, collect));
    definitions.values().forEach(collect::apply);
    used.removeAll(states);
    for (IExpr value : used) {
      Variable variable = byValue.get(value);
      if (variable != null && unknowns.contains(variable)) {
        Variable rate = new Variable("der(" + variable.name + ")", "Real", false, false);
        byValue.put(model.valueOf(rate), rate);
        unknowns.add(rate);
        equations.add(new Relation(model.valueOf(rate), derivative(value)));
      }
    }
  }

  private boolean holdAllConditions() {
    int size = discrete.size();
    holdConditions();
    return discrete.size() > size;
  }

  /** The variables whose value an event sets with <code>reinit</code>. */
  private Set<IExpr> resetValues() {
    Set<IExpr> values = new HashSet<>();
    reactions.stream().flatMap(List::stream).flatMap(r -> r.reinits().stream())
        .forEach(r -> values.add(definitions.getOrDefault(r.lhs(), r.lhs())));
    return values;
  }

  /** How much a variable should be a state. */
  private int preference(Variable variable, Set<IExpr> states, Set<IExpr> reset) {
    IExpr value = model.valueOf(variable);
    return (reset.contains(value) ? 100 : 0) + 10 * variable.stateSelect
        + (states.contains(value) ? 15 : 0) + (variable.isFixed ? 2 : 0)
        + (variable.start != null ? 1 : 0);
  }

  private ImplicitSystem implicitSystem() {
    Set<IExpr> states = states();
    Set<IExpr> reset = resetValues();
    List<IExpr> given = discrete.stream().map(model::valueOf)
        .filter(value -> equations.stream().anyMatch(e -> isUsed(e, value))).toList();
    return new ImplicitSystem(
        equations.stream().<IExpr>map(e -> engine.evaluate(F.Subtract(e.lhs(), e.rhs()))).toList(),
        unknowns.stream().map(model::valueOf).toList(),
        unknowns.stream().mapToInt(v -> preference(v, states, reset)).toArray(),
        unknowns.stream().mapToDouble(this::startNumber).toArray(), given, model.time, model::rate,
        to.evalf() - from.evalf(), engine);
  }

  /** The number of a start value, or 0. */
  private double startNumber(Variable variable) {
    double value = variable.start == null ? 0.0 : engine.evalN(variable.start).evalfNaN();
    return Double.isFinite(value) ? value : 0.0;
  }

  /** Use the numeric solution of the equations in place of them. */
  private void use(ImplicitSystem system) {
    Map<IExpr, IExpr> stateValues = new LinkedHashMap<>();
    List<Variable> states = new ArrayList<>();
    for (IExpr state : system.states()) {
      Variable variable = byValue.get(state);
      if (variable == null) {
        variable = new Variable(
            "der(" + byValue.get(ImplicitSystem.function(state)).name + ")", "Real", false, false);
        byValue.put(model.valueOf(variable), variable);
      }
      states.add(variable);
      stateValues.put(state, model.valueOf(variable));
    }
    implicit = system;
    implicitArguments = system.arguments(stateValues);
    UnaryOperator<IExpr> solved = expr -> system.solved(expr, stateValues);
    definitions.replaceAll((value, expr) -> solved.apply(expr));
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      if (!stateValues.containsKey(value)) {
        definitions.put(value, solved.apply(value));
      }
    }
    conditions.replaceAll(e -> new Relation(e.lhs().isAST(FlatModel.PRE, 2) ? e.lhs()
        : solved.apply(e.lhs()), solved.apply(e.rhs())));
    system.constraints().forEach(c -> conditions.add(new Relation(solved.apply(c), F.C0)));
    reactions.replaceAll(branches -> branches.stream().map(r -> map(r, solved)).toList());
    starts.replaceAll(r -> map(r, solved));
    equations.clear();
    stateValues.forEach((state, value) -> {
      IExpr rate = solved.apply(system.derivative(state));
      rates.append(F.Rule(derivative(value), rate));
      equations.add(new Relation(derivative(value), rate));
    });
    restore(unknowns, states);
  }

  /**
   * Replace the variables which are equal to another one, to its negative value or to a number, and
   * the integers which follow from other values.
   */
  private void withoutAliases() {
    Map<IExpr, IExpr> known = new LinkedHashMap<>();
    UnaryOperator<IExpr> resolved = expr -> {
      IExpr result = expr;
      for (IExpr next = F.subst(result, known); next != result; next = F.subst(result, known)) {
        result = next;
      }
      return result == expr ? expr : evaluate(result);
    };
    Set<IExpr> states = states();
    Set<IExpr> reset = resetValues();
    boolean isChanged = true;
    while (isChanged) {
      isChanged = false;
      List<Relation> left = new ArrayList<>();
      for (Relation equation : equations) {
        engine.checkTimeLimit();
        Relation current =
            new Relation(resolved.apply(equation.lhs()), resolved.apply(equation.rhs()));
        Relation alias = alias(current, states, reset);
        if (alias == null) {
          left.add(current);
          continue;
        }
        isChanged = true;
        known.put(alias.lhs(), alias.rhs());
        known.put(derivative(alias.lhs()), differentiate(alias.rhs()));
        Variable variable = byValue.get(alias.lhs());
        unknowns.remove(variable);
        Variable other = byValue.get(alias.rhs());
        if (other != null && other.start == null && !variable.isInteger()) {
          other.start = variable.start;
        }
      }
      restore(equations, left);
    }
    conditions.replaceAll(e -> new Relation(e.lhs().isAST(FlatModel.PRE, 2) ? e.lhs()
        : resolved.apply(e.lhs()), resolved.apply(e.rhs())));
    reactions.replaceAll(branches -> branches.stream().map(r -> map(r, resolved)).toList());
    starts.replaceAll(r -> map(r, resolved));
    definitions.replaceAll((value, expr) -> resolved.apply(expr));
    known.forEach((value, expr) -> {
      if (byValue.containsKey(value)) {
        definitions.put(value, resolved.apply(expr));
      }
    });
  }

  /** The largest equation which is examined for the value of a variable. */
  private static final int SMALL_EQUATION = 24;

  /**
   * An equation as the definition of a variable by another one or by a number, or as the value of an
   * integer; otherwise <code>null</code>.
   */
  private Relation alias(Relation equation, Set<IExpr> states, Set<IExpr> reset) {
    if (hasDerivative(equation.lhs()) || hasDerivative(equation.rhs())) {
      return null;
    }
    for (boolean isSwapped : new boolean[] {false, true}) {
      IExpr value = isSwapped ? equation.rhs() : equation.lhs();
      IExpr expr = isSwapped ? equation.lhs() : equation.rhs();
      Variable variable = byValue.get(value);
      if (variable != null && variable.isInteger() && unknowns.contains(variable)
          && expr.isFree(variable.symbol) && !isLargeInteger(value, expr)) {
        return new Relation(value, expr);
      }
    }
    if (equation.lhs().leafCount() + equation.rhs().leafCount() > SMALL_EQUATION) {
      return null;
    }
    List<Variable> used = new ArrayList<>();
    F.List(equation.lhs(), equation.rhs()).has(x -> {
      Variable variable = byValue.get(x);
      if (variable != null && !used.contains(variable)) {
        used.add(variable);
      }
      return false;
    }, false);
    if (used.isEmpty() || used.size() > 2) {
      return null;
    }
    used.sort(Comparator.comparing(v -> preference(v, states, reset)));
    IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
    for (Variable variable : used) {
      if (unknowns.contains(variable) && !variable.isInteger()) {
        IExpr value = model.valueOf(variable);
        IExpr solved = solve(difference, value);
        if (solved.isPresent() && (isNumber(solved) || byValue.containsKey(solved)
            || solved.isTimes() && solved.argSize() == 2 && solved.first().isNumber()
                && byValue.containsKey(solved.second()))) {
          return new Relation(value, solved);
        }
      }
    }
    return null;
  }

  /** The name of a variable for a condition which is held between two events. */
  private static final String MODE = "mode";

  /** The number of times the conditions may change the values of discrete variables at the start. */
  private static final int MAX_STARTS = 20;

  /** The distances from the start values where the search for the initial values begins. */
  private static final double[] OFFSETS = {0.0, 1.0e-3, 0.05};

  /** How much more a value without a start value changes than one with it. */
  private static final double FREE_WEIGHT = 100.0;

  /**
   * Find the values at the start which are nearest to the start values.
   *
   * @param open the conditions for them
   * @param free the variables without a fixed value
   */
  private void nearestInitialValues(List<Relation> open, List<Variable> free) {
    Map<Variable, IExpr> dependent = new LinkedHashMap<>();
    initial.forEach((variable, value) -> {
      if (!isNumber(value)) {
        dependent.put(variable, value);
      }
    });
    Map<Variable, IExpr> first = guesses(dependent, this::guess);
    initial.putAll(first);
    try {
      nearestInitialValues(open, free, dependent);
    } catch (ArgumentTypeException noSolution) {
      // the solution for states without a start value is far away from the start values
      Map<Variable, IExpr> second = implicit == null ? first
          : guesses(dependent, value -> guess(implicit.opened(value,
              slot -> startValue(byValue.get(implicit.values().get(slot))))));
      if (second.equals(first)) {
        throw noSolution;
      }
      initial.putAll(second);
      nearestInitialValues(open, free, dependent);
    }
  }

  private Map<Variable, IExpr> guesses(Map<Variable, IExpr> dependent,
      UnaryOperator<IExpr> guess) {
    Map<Variable, IExpr> guesses = new LinkedHashMap<>();
    dependent.forEach((variable, value) -> guesses.put(variable,
        variable.isInteger() ? guess.apply(value) : startValue(variable)));
    return guesses;
  }

  private IExpr startValue(Variable variable) {
    return variable != null && variable.start != null && isNumber(variable.start) ? variable.start
        : F.C0;
  }

  /** @param dependent the values of the variables which follow from the other ones */
  private void nearestInitialValues(List<Relation> open, List<Variable> free,
      Map<Variable, IExpr> dependent) {
    NumbersAtStart numbers = new NumbersAtStart(dependent);
    Map<Variable, IExpr> held = new LinkedHashMap<>(dependent);
    held.keySet().retainAll(modes);
    for (int i = 0; i < MAX_STARTS; i++) {
      engine.checkTimeLimit();
      nearestSolution(open, free, i == 0 ? held : Map.of());
      numbers.read();
      boolean isChanged = false;
      for (Variable variable : dependent.keySet()) {
        IExpr value = numbers.value(variable);
        double number = value.evalfNaN();
        boolean isLast = i == MAX_STARTS - 1;
        if (Double.isNaN(number) && variable.isInteger() && !isLast) {
          // the next solution may be a point where the condition has a value
          isChanged = true;
          continue;
        }
        if (!(Math.abs(number - engine.evalN(initial.get(variable)).evalfNaN()) <= SAME_TIME)) {
          if (isLast && modes.contains(variable)) {
            // a comparison of equal values; the first event decides
            continue;
          }
          IExpr changed = variable.isInteger() ? engine.evaluate(F.Round(value)) : value;
          initial.put(variable, changed);
          numbers.set(variable, changed);
          isChanged = true;
        }
      }
      if (!isChanged) {
        if (free.isEmpty() && implicit != null && !implicit.isSolved()) {
          // there may be one for other conditions, such as a flow to the other side
          engine.withQuietMode(() -> solutionOfAll(open, held, new IExpr[0], new double[0],
              new double[0], F.CEmptyList, free));
        }
        return;
      }
    }
    throw noInitialSolution();
  }

  /** Computes the numbers which some expressions have with the current values at the start. */
  private final class NumbersAtStart {
    private final IExpr[] keys;
    private final double[] values;
    private final Map<Variable, Integer> positions = new HashMap<>();
    private final Map<Variable, IExpr> exprs;
    private final Map<Variable, MachineExpression> machine = new HashMap<>();

    NumbersAtStart(Map<Variable, IExpr> exprs) {
      this.exprs = exprs;
      List<Variable> variables = new ArrayList<>(initial.keySet());
      unknowns.stream().filter(v -> !initial.containsKey(v)).forEach(variables::add);
      keys = variables.stream().map(model::valueOf).toArray(IExpr[]::new);
      values = new double[keys.length];
      Set<IExpr> known = new HashSet<>(Arrays.asList(keys));
      variables.forEach(v -> positions.put(v, positions.size()));
      exprs.forEach((variable, expr) -> machine.put(variable,
          MachineExpression.compile(F.subst(F.subst(FlatModel.withoutPre(expr), rates),
              x -> known.contains(x) ? x : x.equals(model.time) ? from : F.NIL), keys, engine)));
    }

    /** Take the current values. */
    void read() {
      Arrays.fill(values, Double.NaN);
      initial.forEach(this::set);
    }

    void set(Variable variable, IExpr value) {
      Integer position = positions.get(variable);
      if (position != null) {
        values[position] = value.isReal() ? value.evalf() : engine.evalN(value).evalfNaN();
      }
    }

    IExpr value(Variable variable) {
      MachineExpression expr = machine.get(variable);
      double value = expr == null ? Double.NaN : expr.value(values);
      return !Double.isNaN(value) ? F.num(value)
          : engine.evalN(FlatModel.zeroOrOne(atStart(exprs.get(variable))));
    }
  }

  /** @param conditions the values of the variables for the held conditions */
  private void nearestSolution(List<Relation> open, List<Variable> free,
      Map<Variable, IExpr> conditions) {
    IExpr[] symbols = new IExpr[free.size()];
    double[] start = new double[symbols.length];
    double[] weight = new double[symbols.length];
    IASTAppendable rules = F.ListAlloc(symbols.length);
    for (int i = 0; i < symbols.length; i++) {
      Variable variable = free.get(i);
      symbols[i] = FlatModel.newSymbol("z");
      weight[i] = variable.start == null ? FREE_WEIGHT : 1.0;
      start[i] = variable.start == null ? 0.0 : engine.evalN(variable.start).evalfNaN() / weight[i];
      rules.append(F.Rule(model.valueOf(variable), F.Times(F.num(weight[i]), symbols[i])));
      initial.remove(variable);
    }
    List<IExpr> differences = new ArrayList<>();
    for (Relation condition : open) {
      IExpr difference =
          F.subst(atStart(F.Subtract(condition.lhs(), condition.rhs())), rules);
      if (!isNumber(difference)) {
        differences.add(difference);
      } else if (Math.abs(difference.evalfNaN()) > 1.0e-6) {
        throw FlatModel.unsupported("the initial values of " + model.name
            + " contradict each other: " + condition.lhs() + " isn't " + condition.rhs());
      }
    }
    double[] found = differences.isEmpty() ? start : null;
    IExpr[] system = differences.toArray(IExpr[]::new);
    double[] size = new double[symbols.length];
    for (int k = 0; k < size.length; k++) {
      size[k] = Math.max(1.0 / weight[k], Math.abs(start[k]));
    }
    // the solution for states without a start value is far away from the start values
    int turn = free.stream().anyMatch(v -> v.start == null) ? 0 : 1;
    for (int i = 0; i < OFFSETS.length && found == null && symbols.length > 0; i++) {
      if (i == turn && implicit != null) {
        // the start values are far away, or some are much greater than the others
        found = engine.withQuietMode(() -> {
          double[] all = conditions.isEmpty() ? null
              : solutionOfAll(open, conditions, symbols, start, size, rules, free);
          return all != null ? all
              : solutionOfAll(open, Map.of(), symbols, start, size, rules, free);
        });
        if (found != null) {
          break;
        }
      }
      // the equations may have no slope or no value at the start values
      double[] near = start.clone();
      for (int k = 0; k < near.length; k++) {
        near[k] += OFFSETS[i] * (1 + k % 7) / weight[k];
      }
      found = engine.withQuietMode(() -> {
        try {
          return MinimumNormNewton.solve(system, symbols, near, engine);
        } catch (ArgumentTypeException noValue) {
          return null;
        }
      });
    }
    if (found == null && symbols.length > 0) {
      found = engine.withQuietMode(() -> {
        double[] all = null;
        for (int k = 0; k < 2 && all == null; k++) {
          all = MinimumNormNewton.solveDamped(system, symbols, start, size, k == 1, engine);
        }
        return all;
      });
    }
    if (found == null) {
      throw noInitialSolution();
    }
    for (int i = 0; i < symbols.length; i++) {
      initial.put(free.get(i), F.num(found[i] * weight[i]));
    }
  }

  /**
   * Search the initial values together with all values which follow from them. The masses in a
   * volume have no start values, but the pressures and temperatures from which they follow have, so
   * the numeric solution for the masses which are zero is far away.
   *
   * @param open the conditions for the initial values
   * @param conditions the held conditions which follow the values during the search, and get the
   *        values which they have for the solution; the other ones keep their values
   * @param rules give the symbols for the initial values
   * @return the initial values, <code>null</code> if there is no solution
   */
  private double[] solutionOfAll(List<Relation> open, Map<Variable, IExpr> conditions,
      IExpr[] symbols, double[] start, double[] size, IAST rules, List<Variable> free) {
    List<IExpr> values = implicit.values();
    Map<Integer, IExpr> others = new LinkedHashMap<>();
    IntFunction<IExpr> other =
        slot -> others.computeIfAbsent(slot, x -> FlatModel.newSymbol("w"));
    Map<IExpr, IExpr> definitions = new HashMap<>();
    conditions.forEach((variable, value) -> definitions.put(model.valueOf(variable),
        implicit.opened(value, other)));
    UnaryOperator<IExpr> atStart =
        x -> F.subst(atStart(followed(implicit.opened(x, other), definitions, new HashSet<>())),
            rules);
    List<IExpr> argumentValues = implicitArguments.stream().map(atStart).toList();
    List<IExpr> system = new ArrayList<>();
    open.forEach(c -> system.add(atStart.apply(F.Subtract(c.lhs(), c.rhs()))));
    system.addAll(implicit.equations(argumentValues, other));
    system.replaceAll(engine::evaluate);
    system.removeIf(IExpr::isNumber);
    if (!conditions.isEmpty() && system.stream()
        .mapToLong(x -> Procedure.size(x, 0, MAX_FOLLOWED)).sum() > MAX_FOLLOWED) {
      return null;
    }
    // a condition may be one of the equations
    IExpr[] equal = new LinkedHashSet<>(system).toArray(IExpr[]::new);
    IExpr[] all = Arrays.copyOf(symbols, symbols.length + others.size());
    double[] near = Arrays.copyOf(start, all.length);
    boolean[] hasStart = new boolean[all.length];
    for (int k = 0; k < symbols.length; k++) {
      hasStart[k] = free.get(k).start != null;
    }
    int i = symbols.length;
    for (Map.Entry<Integer, IExpr> entry : others.entrySet()) {
      Variable variable = byValue.get(values.get(entry.getKey()));
      all[i] = entry.getValue();
      near[i] = variable == null ? 0.0 : startNumber(variable);
      hasStart[i++] = variable != null && variable.start != null;
    }
    double[] found = null;
    for (int k = 0; k < 3 && found == null; k++) {
      double[] first = near.clone();
      if (k > 0) {
        StartValues.improve(equal, all, first, hasStart, k == 2, engine);
      } else if (!StartValues.solve(equal, all, first, hasStart, engine)) {
        continue;
      }
      double[] scale = sizes(first, size);
      found = MinimumNormNewton.solveDamped(equal, all, first, scale, false, engine);
      if (found == null) {
        found = MinimumNormNewton.solveDamped(equal, all, first, scale, true, engine);
      }
    }
    if (found == null) {
      return null;
    }
    Map<IExpr, IExpr> numbers = new HashMap<>();
    for (int k = 0; k < all.length; k++) {
      numbers.put(all[k], F.num(found[k]));
    }
    conditions.keySet().forEach(variable -> {
      IExpr value = engine.evalN(F.subst(atStart.apply(model.valueOf(variable)), numbers));
      if (isNumber(value)) {
        initial.put(variable, engine.evaluate(F.Round(value)));
      }
    });
    i = symbols.length;
    Map<Integer, Double> starts = new HashMap<>();
    for (int slot : others.keySet()) {
      starts.put(slot, found[i++]);
    }
    implicit.setStarts(starts);
    return Arrays.copyOf(found, symbols.length);
  }

  /** The size of the equations with their conditions which are solved together. */
  private static final int MAX_FOLLOWED = 2_000_000;

  /** An expression with the definitions of variables in their place, except within themselves. */
  private static IExpr followed(IExpr expr, Map<IExpr, IExpr> definitions, Set<IExpr> outer) {
    return definitions.isEmpty() ? expr : F.subst(expr, x -> {
      IExpr definition = outer.contains(x) ? null : definitions.get(x);
      if (definition == null) {
        return F.NIL;
      }
      outer.add(x);
      IExpr value = followed(definition, definitions, outer);
      outer.remove(x);
      return value.isAST(S.Boole, 2) ? F.If(value.first(), F.C1, F.C0) : value;
    });
  }

  /** @param size the sizes of the first values, where another one may be 1 */
  private static double[] sizes(double[] values, double[] size) {
    double[] sizes = new double[values.length];
    for (int i = 0; i < sizes.length; i++) {
      sizes[i] = Math.max(i < size.length ? size[i] : 1.0, Math.abs(values[i]));
    }
    return sizes;
  }

  private RuntimeException noInitialSolution() {
    return FlatModel.unsupported("the initial equations of " + model.name + " have no solution");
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
    // a condition may decide between the equations which determine a derivative in it
    states.stream().map(this::derivative).filter(rate -> isInCondition(rate) && !isGiven(rate))
        .forEach(algebraic::add);
    if (algebraic.isEmpty() && !isNumeric) {
      return;
    }
    Set<IExpr> continuous = continuousConditions(states);
    Set<Integer> results = isNumeric ? results(states) : Set.of();
    // the equations which share such variables, directly or through other ones
    List<Integer> open = new ArrayList<>(
        IntStream.range(0, equations.size()).filter(i -> !results.contains(i)).boxed().toList());
    Map<IExpr, IExpr> held = new LinkedHashMap<>();
    while (!open.isEmpty()) {
      // the numeric solution holds each condition
      List<Integer> group = new ArrayList<>(isNumeric ? open : List.of(open.get(0)));
      open.removeAll(group);
      Set<IExpr> shared = new HashSet<>();
      for (int i = 0; i < group.size() && !isNumeric; i++) {
        Relation equation = equations.get(group.get(i));
        algebraic.stream().filter(x -> isUsed(equation, x)).forEach(shared::add);
        open.removeIf(j -> shared.stream().anyMatch(x -> isUsed(equations.get(j), x))
            && group.add(j));
      }
      List<IExpr> found = new ArrayList<>();
      for (int i : group) {
        Relation equation = equations.get(i);
        withConditions(F.List(equation.lhs(), equation.rhs()), condition -> {
          if (!continuous.contains(condition)) {
            found.add(condition);
          }
          return F.NIL;
        });
      }
      if (shared.isEmpty() && !isNumeric || found.isEmpty()) {
        continue;
      }
      for (int i : group) {
        Relation equation = equations.get(i);
        equations.set(i, new Relation(hold(equation.lhs(), held, continuous),
            hold(equation.rhs(), held, continuous)));
      }
    }
    if (held.isEmpty()) {
      return;
    }
    UnaryOperator<IExpr> known = expr -> {
      IExpr result = withConditions(expr, c -> continuous.contains(c) ? F.NIL
          : mode(c, x -> held.getOrDefault(x, F.NIL)));
      return result.equals(expr) ? expr : evaluate(result);
    };
    definitions.replaceAll((value, expr) -> known.apply(expr));
    for (int i : results) {
      Relation equation = equations.get(i);
      equations.set(i, new Relation(known.apply(equation.lhs()), known.apply(equation.rhs())));
    }
    held.forEach((condition, mode) -> {
      IExpr isTrue = F.Greater(mode, F.C1D2);
      latched(F.And(condition, F.Not(isTrue)), mode, F.C1);
      latched(F.And(clearlyFalse(condition), isTrue), mode, F.C0);
    });
  }

  /**
   * The equations <code>v == expr</code> of variables which nothing else needs, such as the angle of
   * a complex voltage. They follow from the other values, so that their conditions aren't events. A
   * variable which decides about its own value isn't such a result.
   */
  private Set<Integer> results(Set<IExpr> states) {
    Set<IExpr> needed = new HashSet<>(states);
    UnaryOperator<IExpr> collect = expr -> {
      needed.addAll(valuesIn(expr));
      return expr;
    };
    conditions.forEach(e -> collect.apply(F.List(e.lhs(), e.rhs())));
    reactions.forEach(branches -> branches.forEach(r -> map(r, collect)));
    starts.forEach(r -> map(r, collect));
    List<Set<IExpr>> parts = new ArrayList<>();
    Map<IExpr, Integer> uses = new HashMap<>();
    for (Relation equation : equations) {
      Set<IExpr> used = valuesIn(F.List(equation.lhs(), equation.rhs()));
      used.forEach(x -> uses.merge(x, 1, Integer::sum));
      parts.add(used);
    }
    Set<Integer> results = new LinkedHashSet<>();
    for (int size = -1; size < results.size();) {
      size = results.size();
      for (int i = 0; i < equations.size(); i++) {
        engine.checkTimeLimit();
        Relation equation = equations.get(i);
        if (!results.contains(i) && (isResult(equation.lhs(), equation.rhs(), needed, uses)
            || isResult(equation.rhs(), equation.lhs(), needed, uses))) {
          results.add(i);
          parts.get(i).forEach(x -> uses.merge(x, -1, Integer::sum));
        }
      }
    }
    return results;
  }

  private boolean isResult(IExpr value, IExpr other, Set<IExpr> needed, Map<IExpr, Integer> uses) {
    return byValue.containsKey(value) && unknowns.contains(byValue.get(value))
        && !needed.contains(value) && uses.get(value) == 1 && other.isFree(value);
  }

  /** The values of variables in an expression. */
  private Set<IExpr> valuesIn(IExpr expr) {
    Set<IExpr> values = new HashSet<>();
    expr.has(x -> {
      if (byValue.containsKey(x)) {
        values.add(x);
      }
      return false;
    }, false);
    return values;
  }

  /** The rounding error of the sides of a comparison, relative to a number in it. */
  private static final double COMPARISON_TOLERANCE = 1.0e-10;

  /**
   * The condition that a comparison doesn't hold, and not only because of rounding errors. After
   * <code>v >= 4</code> has become true, the equations may set <code>v</code> to 4.
   */
  private IExpr clearlyFalse(IExpr condition) {
    boolean isGreater = condition.isAST(S.Greater, 3) || condition.isAST(S.GreaterEqual, 3);
    if (isGreater || condition.isAST(S.Less, 3) || condition.isAST(S.LessEqual, 3)) {
      IExpr difference = engine.evaluate(F.Subtract(condition.first(), condition.second()));
      IExpr number = difference.isPlus() ? difference.first() : F.C0;
      double tolerance = isNumber(number) ? COMPARISON_TOLERANCE * Math.abs(number.evalfNaN()) : 0;
      if (tolerance > 0) {
        return isGreater ? F.Less(difference, F.num(-tolerance))
            : F.Greater(difference, F.num(tolerance));
      }
    }
    return F.Not(condition);
  }

  /**
   * Use a derivative which is a function of the time, as the flow from a table into a tank, in the
   * other equations and the events. It may jump, and the condition of a derivative isn't an event,
   * but one of the time is.
   */
  private void useGivenRates() {
    for (Relation equation : List.copyOf(equations)) {
      List<IExpr> states = uses(equation).states;
      if (states.size() != 1) {
        continue;
      }
      IExpr rate = derivative(states.get(0));
      IExpr value = solve(F.Subtract(equation.lhs(), equation.rhs()), rate);
      if (value.isNIL() || hasDerivative(value)) {
        continue;
      }
      if (!value.isFree(byValue::containsKey, false)) {
        continue;
      }
      IAST rule = F.Rule(rate, value);
      UnaryOperator<IExpr> given = x -> replace(x, rule);
      equations.replaceAll(e -> e == equation || !isUsed(e, rate) ? e
          : new Relation(given.apply(e.lhs()), given.apply(e.rhs())));
      reactions.replaceAll(branches -> branches.stream().map(r -> map(r, given)).toList());
      starts.replaceAll(r -> map(r, given));
    }
  }

  /**
   * Each variable which is no state needs an equation without derivatives. The current of an
   * inductor in series with an ideal switch has <code>l*i'(t)</code> in the only equations which
   * contain the unknown of the switch: one equation is solved for the derivative and gives its
   * value in the other ones. It is one in which the derivative has a factor of the usual size.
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
      int best = -1;
      IExpr found = null;
      double weight = 0;
      for (int i = 0; i < equations.size() && weight < SMALLEST_FACTOR; i++) {
        engine.checkTimeLimit();
        Relation equation = equations.get(i);
        double other = solved.contains(i) || !isUsed(equation, rate) ? 0 : weight(equation, rate);
        if (other <= weight) {
          continue;
        }
        IExpr value = solve(F.Subtract(equation.lhs(), equation.rhs()), rate);
        if (value.isPresent() && value.isFree(rate)) {
          best = i;
          found = value;
          weight = other;
        }
      }
      if (found != null) {
        IAST rule = F.Rule(rate, found);
        equations.replaceAll(e -> isUsed(e, rate)
            ? new Relation(replace(e.lhs(), rule), replace(e.rhs(), rule))
            : e);
        equations.set(best, new Relation(rate, found));
        solved.add(best);
      }
    }
  }

  /**
   * The factor of a derivative relative to the largest one of a derivative in an equation. A very
   * small one may only be a rounding error. A factor which isn't a number counts as 1.
   */
  private double weight(Relation equation, IExpr rate) {
    IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
    double own = 0;
    double largest = 0;
    for (IExpr state : uses(equation).states) {
      double factor = Math.abs(factor(difference, derivative(state)));
      factor = Double.isNaN(factor) ? 1.0 : factor;
      largest = Math.max(largest, factor);
      own = derivative(state).equals(rate) ? factor : own;
    }
    return largest > 0 ? own / largest : 0;
  }

  private static boolean isUsed(Relation equation, IExpr value) {
    return !equation.lhs().isFree(value) || !equation.rhs().isFree(value);
  }

  /**
   * The conditions between the pieces of continuous functions of a state, such as a table. The value
   * doesn't jump at them, so that no event is needed.
   */
  private Set<IExpr> continuousConditions(Set<IExpr> states) {
    Map<IExpr, Boolean> pieces = new HashMap<>();
    Set<IExpr> continuous = new HashSet<>();
    Set<IExpr> others = new HashSet<>();
    for (Relation equation : equations) {
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        side.has(x -> {
          if (x.isAST(S.If, 4) || x.isAST(S.Boole, 2)) {
            others.add(x.first());
          } else if (x.isAST(S.Piecewise, 3) && x.first().isListOfLists()) {
            boolean isTable = pieces.computeIfAbsent(x, y -> isContinuous((IAST) y, states));
            for (IExpr branch : (IAST) x.first()) {
              (isTable ? continuous : others).add(branch.second());
            }
          }
          return false;
        }, false);
      }
    }
    continuous.removeAll(others);
    return continuous;
  }

  /** The largest relative difference of two pieces of a continuous function. */
  private static final double CONTINUITY_TOLERANCE = 1.0e-9;

  /** Whether the pieces between increasing numbers <code>x < c1, x < c2, ...</code> join. */
  private boolean isContinuous(IAST pieces, Set<IExpr> states) {
    IAST branches = (IAST) pieces.first();
    IExpr state = null;
    double last = Double.NEGATIVE_INFINITY;
    for (int i = 1; i < branches.size(); i++) {
      IExpr condition = branches.get(i).second();
      if (!condition.isAST(S.Less, 3) && !condition.isAST(S.LessEqual, 3)
          || !states.contains(condition.first())
          || state != null && !state.equals(condition.first())
          || !isNumber(condition.second()) || !(condition.second().evalfNaN() > last)) {
        return false;
      }
      state = condition.first();
      last = condition.second().evalfNaN();
      IExpr next = i + 1 < branches.size() ? branches.get(i + 1).first() : pieces.second();
      IAST rule = F.Rule(state, condition.second());
      IExpr left = engine.evalN(F.subst(branches.get(i).first(), rule));
      IExpr right = engine.evalN(F.subst(next, rule));
      if (!isNumber(left) || !isNumber(right) || !(Math.abs(left.evalfNaN() - right.evalfNaN())
          <= CONTINUITY_TOLERANCE * (1.0 + Math.abs(left.evalfNaN())))) {
        return false;
      }
    }
    return state != null;
  }

  /** Whether an equation gives the value of a derivative without other derivatives. */
  private boolean isGiven(IExpr rate) {
    return equations.stream().anyMatch(equation -> equation.lhs().equals(rate)
        && !hasDerivative(equation.rhs())
        || equation.rhs().equals(rate) && !hasDerivative(equation.lhs()));
  }

  /** Whether a condition in the equations depends on a value. */
  private boolean isInCondition(IExpr value) {
    boolean[] isFound = new boolean[1];
    for (Relation equation : equations) {
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        if (!isFound[0] && !side.isFree(value)) {
          withConditions(side, condition -> {
            isFound[0] |= !condition.isFree(value);
            return F.NIL;
          });
        }
      }
    }
    return isFound[0];
  }

  /** The event which gives a held condition its new value. */
  private void latched(IExpr condition, IExpr mode, IExpr value) {
    reactions.add(List.of(
        new Reaction(engine.evaluate(comparedAsIntegers(condition)),
            List.of(new Relation(mode, value)), List.of(), false, true)));
  }

  /** The expression with the variables which hold its conditions. */
  private IExpr hold(IExpr expr, Map<IExpr, IExpr> held, Set<IExpr> continuous) {
    return evaluate(withConditions(expr, condition -> continuous.contains(condition) ? F.NIL
        : mode(condition, x -> held.computeIfAbsent(x, y -> {
          Variable variable = new Variable(MODE, "Boolean", false, false);
          IExpr mode = model.valueOf(variable);
          byValue.put(mode, variable);
          discrete.add(variable);
          modes.add(variable);
          conditions.add(new Relation(mode, F.Boole(y)));
          return mode;
        }))));
  }

  /**
   * The value 0 or 1 of a condition in terms of the variables which hold its comparisons. The
   * conditions <code>x > 1 || x &lt; -1</code> and <code>x > 1</code> share a variable, so that they
   * never contradict each other while the variables change one after the other.
   *
   * @param variables gives the variable for a comparison
   * @return {@link F#NIL} if the condition only changes in events, or at times which are known
   *         before
   */
  @AllowNIL
  private IExpr mode(IExpr condition, UnaryOperator<IExpr> variables) {
    IExpr continuous = F.subst(condition, x -> byValue.containsKey(x)
        && discrete.contains(byValue.get(x)) ? F.C0 : F.NIL);
    if (continuous.isFree(model.time) || !isNumeric && isLinearInTime(condition)) {
      return F.NIL;
    }
    if (condition.isNot()) {
      IExpr mode = mode(condition.first(), variables);
      return mode.isPresent() ? F.Subtract(F.C1, mode) : F.NIL;
    }
    if (condition.isAnd() || condition.isOr()) {
      return F.Boole(((IAST) condition).map(part -> {
        IExpr mode = mode(part, variables);
        return mode.isPresent() ? F.Greater(mode, F.C1D2) : part;
      }));
    }
    IExpr normal = normal(condition);
    boolean isOpposite = normal.isAST(S.Less, 3) || normal.isAST(S.LessEqual, 3);
    if (isOpposite) {
      normal = F.binaryAST2(normal.isAST(S.Less, 3) ? S.GreaterEqual : S.Greater, normal.first(),
          normal.second());
    }
    IExpr mode = variables.apply(normal);
    return isOpposite && mode.isPresent() ? F.Subtract(F.C1, mode) : mode;
  }

  /**
   * The same form for conditions like <code>2*y-x &lt; 0</code> and <code>x-2*y &gt; 0</code>, which
   * have to share a variable: the equations may have no solution while only one of them changed.
   */
  private IExpr normal(IExpr condition) {
    return engine.evaluate(F.subst(condition, x -> {
      boolean isLess = x.isAST(S.Less, 3) || x.isAST(S.LessEqual, 3);
      if (!isLess && !x.isAST(S.Greater, 3) && !x.isAST(S.GreaterEqual, 3)) {
        return F.NIL;
      }
      IExpr difference = shorter(
          engine.evaluate(F.Subtract(normal(x.first()), normal(x.second()))));
      IExpr term = difference.isPlus() && difference.first().isNumber() ? difference.second()
          : difference.isPlus() ? difference.first() : difference;
      boolean isNegative = term.isTimes() ? term.first().isNegativeResult() : term.isNegativeResult();
      boolean isStrict = x.isAST(S.Less, 3) || x.isAST(S.Greater, 3);
      return F.binaryAST2(isLess != isNegative ? isStrict ? S.Less : S.LessEqual
          : isStrict ? S.Greater : S.GreaterEqual,
          isNegative ? shorter(engine.evaluate(F.Negate(difference))) : difference, F.C0);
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

  /** The smallest factor of a variable, relative to the largest one in the equation. */
  private static final double SMALLEST_FACTOR = 1.0e-4;

  /**
   * Solve an equation for a variable without a derivative, which has a number as its factor. A
   * variable with a much smaller factor than another one comes last: its value would be the
   * difference of large numbers, with their rounding errors.
   *
   * @param isSmall whether only the variables with such a factor are used, or only the other ones
   * @return <code>null</code> if there is no such variable
   */
  private Relation solvedForAlgebraic(Relation equation, Set<IExpr> states, boolean isSmall) {
    IExpr difference = F.Subtract(equation.lhs(), equation.rhs());
    Set<IExpr> values = uses(equation).values;
    Map<IExpr, Double> factors = new LinkedHashMap<>();
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      if (!states.contains(value) && values.contains(value)) {
        factors.put(value, Math.abs(factor(difference, value)));
      }
    }
    // a factor which isn't a number counts as 1
    double smallest = SMALLEST_FACTOR
        * factors.values().stream().mapToDouble(x -> x.isNaN() ? 1.0 : x).max().orElse(0.0);
    for (Map.Entry<IExpr, Double> entry : factors.entrySet()) {
      if (entry.getValue() < smallest == isSmall) {
        IExpr solved = solve(difference, entry.getKey());
        if (solved.isPresent()) {
          return new Relation(entry.getKey(), solved);
        }
      }
    }
    return null;
  }

  /** The number by which a part is multiplied in a sum, or NaN if it isn't only in a sum. */
  private static double factor(IExpr expr, IExpr part) {
    if (expr.equals(part)) {
      return 1.0;
    }
    if (expr.isFree(part)) {
      return 0.0;
    }
    if (expr.isAST(S.Subtract, 3)) {
      return factor(expr.first(), part) - factor(expr.second(), part);
    }
    if (expr.isPlus()) {
      return ((IAST) expr).stream().mapToDouble(x -> factor(x, part)).sum();
    }
    if (expr.isTimes()) {
      return ((IAST) expr).stream()
          .mapToDouble(x -> x.isFree(part) ? x.isReal() ? x.evalf() : Double.NaN : factor(x, part))
          .reduce(1.0, (x, y) -> x * y);
    }
    return Double.NaN;
  }

  /**
   * The value <code>factor*(if x >= 0 then x*positive else x*negative)</code> of
   * <code>semiLinear(x, positive, negative)</code>.
   */
  private record Slopes(int factor, IExpr x, IExpr positive, IExpr negative) {
  }

  private Slopes slopes(IExpr term) {
    int factor = 1;
    if (term.isTimes() && term.argSize() == 2 && term.first().isMinusOne()) {
      factor = -1;
      term = term.second();
    }
    IExpr x = flow(term);
    if (x.isNIL()) {
      return null;
    }
    IAST choice = (IAST) term;
    IExpr positive = slope(choice.arg2(), x, true);
    IExpr negative = slope(choice.arg3(), x, false);
    return positive.isPresent() && negative.isPresent() ? new Slopes(factor, x, positive, negative)
        : null;
  }

  /** The value <code>x</code> of a choice <code>if x >= 0 then a else b</code>. */
  @AllowNIL
  private IExpr flow(IExpr expr) {
    if (!expr.isAST(S.If, 4)) {
      return F.NIL;
    }
    IExpr condition = expr.first();
    return condition.isAST(S.GreaterEqual, 3)
        ? engine.evaluate(F.Subtract(condition.first(), condition.second()))
        : condition.isAST(S.LessEqual, 3)
            ? engine.evaluate(F.Subtract(condition.second(), condition.first()))
            : F.NIL;
  }

  /** The other factor of a product with <code>x</code>, whose sign is known. */
  @AllowNIL
  private IExpr slope(IExpr product, IExpr x, boolean isPositive) {
    IExpr slope = engine.evaluate(F.Divide(product, x));
    if (slope.leafCount() >= product.leafCount()) {
      return F.NIL;
    }
    IExpr opposite = engine.evaluate(F.Negate(x));
    while (true) {
      IExpr chosen = F.subst(slope, part -> {
        IExpr other = flow(part);
        boolean isSame = other.equals(x);
        return other.isPresent() && (isSame || other.equals(opposite))
            ? ((IAST) part).get(isSame == isPositive ? 2 : 3)
            : F.NIL;
      });
      if (chosen.equals(slope)) {
        return slope;
      }
      slope = engine.evaluate(chosen);
    }
  }

  /**
   * The flow into a volume is the derivative of its mass. Another equation may say that it is a flow
   * with the opposite sign.
   *
   * @param equation the equation from which the expression comes
   */
  private IExpr withKnownFlows(IExpr expr, Relation equation) {
    if (!expr.isPlus() || expr.isFree(S.If, true)) {
      return expr;
    }
    IExpr result = expr;
    for (IExpr state : derivatives(expr)) {
      IExpr rate = derivative(state);
      for (Relation other : equations) {
        if (other != equation && uses(other).states.equals(List.of(state))) {
          IExpr solved = solve(F.Subtract(other.lhs(), other.rhs()), rate);
          if (solved.isPresent()) {
            result = engine.evaluate(F.subst(result, rate, solved));
            break;
          }
        }
      }
    }
    return result;
  }

  /**
   * Two flows which cancel each other, <code>semiLinear(x, a, s) + semiLinear(-x, b, s) == 0</code>,
   * don't determine <code>s</code> while <code>x</code> is <code>0</code>. As the specification
   * recommends it, <code>s</code> gets the value <code>if x >= 0 then a else b</code>.
   *
   * @return <code>null</code> if the equation hasn't this form
   */
  private Relation solvedForUpstream(Relation equation, Set<IExpr> states) {
    IExpr difference =
        withKnownFlows(engine.evaluate(F.Subtract(equation.lhs(), equation.rhs())), equation);
    if (!difference.isPlus() || difference.argSize() != 2) {
      return null;
    }
    Slopes a = slopes(difference.first());
    Slopes b = a == null ? null : slopes(difference.second());
    if (b == null || a.x.isNumber()) {
      return null;
    }
    boolean isOpposite = engine.evaluate(F.Plus(a.x, b.x)).isZero();
    if (!isOpposite && !a.x.equals(b.x) || isOpposite != (a.factor == b.factor)) {
      return null;
    }
    // the slopes of both flows are the same one for x > 0, and for x < 0
    IExpr positive = isOpposite ? b.negative : b.positive;
    IExpr negative = isOpposite ? b.positive : b.negative;
    boolean isFirst = a.negative.equals(positive);
    if (!isFirst && !a.positive.equals(negative)) {
      return null;
    }
    IExpr shared = isFirst ? positive : negative;
    IExpr forward = isFirst ? a.positive : positive;
    IExpr backward = isFirst ? negative : a.negative;
    // all flows of a chain take the same direction while they are zero
    IExpr reversed = engine.evaluate(F.Negate(a.x));
    boolean isReversed = reversed.leafCount() < a.x.leafCount()
        || reversed.leafCount() == a.x.leafCount() && reversed.compareTo(a.x) < 0;
    IExpr upstream = isReversed ? F.If(F.GreaterEqual(reversed, F.C0), backward, forward)
        : F.If(F.GreaterEqual(a.x, F.C0), forward, backward);
    for (Variable variable : unknowns) {
      IExpr value = model.valueOf(variable);
      if (!shared.isFree(value) && upstream.isFree(value)) {
        IExpr solved = solveLinear(F.Subtract(shared, upstream), value);
        if (solved.isPresent() && isDefinition(value, solved, states, true)) {
          return new Relation(value, solved);
        }
      }
    }
    return null;
  }

  /**
   * The flows of a property which meet in one place, as <code>semiLinear(x1, s, a) + semiLinear(x2,
   * s, b) + ... == 0</code>, don't determine the value <code>s</code> there while nothing flows. Put
   * them together before other equations use them. Two flows then give <code>s</code> with
   * {@link #solvedForUpstream(Relation, Set)}; between more of them <code>s</code> gets the mean value
   * of the neighbours while all flows are <code>0</code>.
   */
  private void joinFlows() {
    Map<IExpr, IExpr> flows = new HashMap<>();
    Map<IExpr, Map<Integer, IExpr>> all = new LinkedHashMap<>();
    for (int i = 0; i < equations.size(); i++) {
      Relation definition = flowDefinition(equations.get(i));
      if (definition != null) {
        flows.putIfAbsent(definition.lhs(), definition.rhs());
        all.computeIfAbsent(definition.lhs(), x -> new LinkedHashMap<>()).put(i, definition.rhs());
      }
    }
    all.values().stream().filter(same -> same.size() > 1).forEach(this::joinSameFlows);
    if (flows.isEmpty()) {
      return;
    }
    Map<IExpr, IExpr> same = new HashMap<>();
    UnaryOperator<IExpr> root = x -> {
      IExpr result = x;
      while (same.containsKey(result)) {
        result = same.get(result);
      }
      return result;
    };
    for (Relation equation : equations) {
      if (byValue.containsKey(equation.lhs()) && byValue.containsKey(equation.rhs())) {
        IExpr a = root.apply(equation.lhs());
        IExpr b = root.apply(equation.rhs());
        if (!a.equals(b)) {
          same.put(a, b);
        }
      }
    }
    equations.replaceAll(equation -> {
      if (uses(equation).values.stream().filter(flows::containsKey).count() < 2) {
        return equation;
      }
      IExpr sum = engine.evaluate(F.Subtract(equation.lhs(), equation.rhs()));
      return sum.isPlus() ? joined(equation, (IAST) sum, flows, root) : equation;
    });
  }

  /**
   * Connected flows may have the same variable already. Each two of them which meet in one place give
   * the value there.
   *
   * @param same the flows by the number of the equation which says that they are this variable
   */
  private void joinSameFlows(Map<Integer, IExpr> same) {
    Map<Integer, IExpr> left = new LinkedHashMap<>(same);
    while (!left.isEmpty()) {
      List<IExpr> joined = new ArrayList<>();
      joined.add(left.remove(left.keySet().iterator().next()));
      for (int i = 0; i < joined.size(); i++) {
        IExpr flow = joined.get(i);
        left.entrySet().removeIf(entry -> {
          IExpr opposite = engine.evaluate(F.Negate(entry.getValue()));
          Relation place = joined(List.of(flow, opposite), UnaryOperator.identity());
          if (place != null) {
            equations.set(entry.getKey(), place);
            joined.add(entry.getValue());
          }
          return place != null;
        });
      }
    }
  }

  /** The equation <code>variable == semiLinear(x, a, b)</code>, or <code>null</code>. */
  private Relation flowDefinition(Relation equation) {
    if (equation.lhs().isFree(S.If, true) == equation.rhs().isFree(S.If, true)) {
      return null;
    }
    IExpr difference = engine.evaluate(F.Subtract(equation.lhs(), equation.rhs()));
    if (!difference.isPlus() || difference.argSize() != 2) {
      return null;
    }
    for (int i = 1; i <= 2; i++) {
      IExpr value = ((IAST) difference).get(i);
      IExpr flow = ((IAST) difference).get(3 - i);
      IExpr opposite = engine.evaluate(F.Negate(value));
      boolean isPositive = byValue.containsKey(value);
      if ((isPositive || byValue.containsKey(opposite)) && slopes(flow) != null) {
        return isPositive ? new Relation(value, engine.evaluate(F.Negate(flow)))
            : new Relation(opposite, flow);
      }
    }
    return null;
  }

  private Relation joined(Relation equation, IAST sum, Map<IExpr, IExpr> flows,
      UnaryOperator<IExpr> root) {
    List<IExpr> terms = new ArrayList<>();
    for (IExpr term : sum) {
      IExpr opposite = engine.evaluate(F.Negate(term));
      IExpr flow = flows.containsKey(term) ? flows.get(term)
          : flows.containsKey(opposite) ? engine.evaluate(F.Negate(flows.get(opposite))) : null;
      if (flow == null) {
        return equation;
      }
      terms.add(flow);
    }
    Relation joined = joined(terms, root);
    return joined == null ? equation : joined;
  }

  /**
   * The equation for the sum of flows.
   *
   * @return <code>null</code> if they have no common value
   */
  private Relation joined(List<IExpr> flows, UnaryOperator<IExpr> root) {
    List<IExpr> terms = new ArrayList<>();
    List<Slopes> parts = new ArrayList<>();
    for (IExpr flow : flows) {
      IExpr term = F.subst(flow,
          x -> byValue.containsKey(x) && !root.apply(x).equals(x) ? root.apply(x) : F.NIL);
      Slopes part = slopes(term);
      if (part == null) {
        return null;
      }
      terms.add(term);
      parts.add(part);
    }
    // the place is on the same side of all flows; -semiLinear(x, a, s) is semiLinear(-x, s, a)
    IExpr shared = null;
    for (boolean isFirst : new boolean[] {true, false}) {
      IExpr value = isFirst ? parts.get(0).positive : parts.get(0).negative;
      if (byValue.containsKey(value) && parts.stream()
          .allMatch(part -> value.equals(part.positive) != value.equals(part.negative))) {
        shared = value;
        break;
      }
    }
    if (shared == null) {
      return null;
    }
    IASTAppendable joined = F.PlusAlloc(terms.size() + 1);
    terms.forEach(joined::append);
    if (terms.size() == 2) {
      Relation sum = new Relation(joined.copy(), F.C0);
      Relation upstream = isNumeric ? solvedForUpstream(sum, states()) : sum;
      if (upstream != null) {
        return upstream;
      }
    }
    // an event finds where it starts to flow
    IExpr amount = F.Plus(parts.stream().map(part -> F.Abs(part.x)).toArray(IExpr[]::new));
    final IExpr place = shared;
    IExpr[] values = parts.stream()
        .map(part -> part.positive.equals(place) ? part.negative : part.positive)
        .toArray(IExpr[]::new);
    IExpr mean = F.Divide(F.Plus(values), F.ZZ(values.length));
    joined.append(F.If(F.Greater(amount, F.C0), F.C0, F.Subtract(place, mean)));
    return new Relation(joined, F.C0);
  }

  /**
   * Solve <code>difference == 0</code>, which has to be linear in a part with a number as its
   * factor. If the part is in the branches of an <code>If</code> or <code>Piecewise</code>, the
   * equation is solved in each of them.
   */
  @AllowNIL
  private IExpr solve(IExpr difference, IExpr part) {
    return isLinear(difference, part) ? solveBranches(difference, part) : F.NIL;
  }

  /**
   * Whether an expression may be linear in a part with a number as its factor, wherever it contains
   * the part. An equation with many branches isn't examined in each of them if it isn't.
   */
  private boolean isLinear(IExpr expr, IExpr part) {
    if (expr.equals(part) || expr.isFree(part)) {
      return true;
    }
    if (expr.isPlus() || expr.isAST(S.Subtract, 3)) {
      return ((IAST) expr).forAll(x -> isLinear(x, part));
    }
    if (expr.isTimes()) {
      List<IExpr> rest =
          ((IAST) expr).stream().filter(x -> !x.isFree(part) || !isNumber(x)).toList();
      return rest.size() == 1 && isLinear(rest.get(0), part);
    }
    if (expr.isAST(S.If, 4)) {
      IAST choice = (IAST) expr;
      return choice.arg1().isFree(part) && isLinear(choice.arg2(), part)
          && isLinear(choice.arg3(), part);
    }
    return expr.isAST(S.Piecewise, 3) && expr.first().isListOfLists()
        && ((IAST) expr.first()).forAll(
            branch -> branch.second().isFree(part) && isLinear(branch.first(), part))
        && isLinear(expr.second(), part);
  }

  @AllowNIL
  private IExpr solveBranches(IExpr difference, IExpr part) {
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
          ? solveBranches(F.subst(difference, F.List(F.Rule(branches, branch.first()))), part)
          : F.NIL;
      if (solved.isNIL()) {
        return F.NIL;
      }
      cases.append(F.List(solved, branch.second()));
    }
    IExpr otherwise =
        solveBranches(F.subst(difference, F.List(F.Rule(branches, branches.last()))), part);
    if (otherwise.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(isIf ? F.If(cases.arg1().second(), cases.arg1().first(), otherwise)
        : F.Piecewise(cases, otherwise));
  }

  /** The most terms of an expression which is expanded; most of them are equal to others. */
  private static final double MAX_TERMS = 1.0e7;

  /**
   * The expanded expression, if it isn't longer. Expressions which are put into each other would
   * grow without bound if equal terms were not collected.
   */
  private IExpr shorter(IExpr expr) {
    if (expr.isAST(S.If, 4)) {
      IAST choice = (IAST) expr;
      return F.If(choice.arg1(), shorter(choice.arg2()), shorter(choice.arg3()));
    }
    if (!expr.isPlus() && !expr.isTimes()) {
      return expr;
    }
    long size = expr.leafCount();
    if (Procedure.terms(expr) > MAX_TERMS) {
      return expr;
    }
    IExpr expanded = engine.evaluate(F.Expand(expr));
    return expanded.leafCount() <= size ? expanded : expr;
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
    IExpr rate = model.rate(expr);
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
    equations.forEach(equation -> states.addAll(uses(equation).states));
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

  /** The size of a rate which is put into another equation. */
  private static final int MAX_RATE = 500;

  /**
   * Solve an equation for the only derivative in it which isn't known yet, if it is linear in it.
   */
  private void rate(Relation equation) {
    List<IExpr> open = Stream.of(equation.lhs(), equation.rhs())
        .flatMap(side -> derivatives(side).stream()).map(this::derivative).distinct()
        .filter(d -> !rates.exists(r -> r.first().equals(d))).toList();
    if (open.size() != 1) {
      return;
    }
    IExpr derivative = open.get(0);
    IExpr lhs = equation.lhs();
    IExpr rhs = equation.rhs();
    if (derivatives(lhs).size() + derivatives(rhs).size() > 1) {
      if (rates.exists(r -> isUsed(equation, r.first()) && r.second().leafCount() > MAX_RATE)) {
        return;
      }
      lhs = replace(lhs, rates);
      rhs = replace(rhs, rates);
    }
    IExpr rate;
    if (lhs.equals(derivative) && !hasDerivative(rhs)) {
      rate = rhs;
    } else {
      rate = solve(F.Subtract(lhs, rhs), derivative);
      if (rate.isNIL()) {
        return;
      }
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
        result = F.subst(model.rate(result), rates);
      }
      return result;
    });
  }

  /** The value of an expression at the start, as far as the initial values are known. */
  private IExpr atStart(IExpr expr) {
    if (isNumeric) {
      return numericAtStart(expr);
    }
    IExpr result =
        F.subst(F.subst(withRates(withoutDelays(FlatModel.withoutPre(expr))), rates), atStart());
    // the other variables stay x(t), and the other derivatives x'(t)
    return engine.evaluate(F.subst(result,
        x -> byValue.containsKey(x) || x.isAST1() && x.head().isAST1() && hasDerivative(x.head())
            ? x
            : x.equals(model.time) ? from : F.NIL));
  }

  /** The same where all rates are known. */
  private IExpr numericAtStart(IExpr expr) {
    Map<IExpr, IExpr> values = new HashMap<>();
    initial.forEach((v, value) -> values.put(model.valueOf(v), value));
    Map<IExpr, IExpr> known = new HashMap<>();
    rates.forEach(rule -> known.put(rule.first(), rule.second()));
    return engine.evaluate(numericAtStart(FlatModel.withoutPre(expr), values, known));
  }

  private IExpr numericAtStart(IExpr expr, Map<IExpr, IExpr> values, Map<IExpr, IExpr> known) {
    return F.subst(expr, x -> {
      if (byValue.containsKey(x)) {
        return values.getOrDefault(x, x);
      }
      IExpr rate = known.get(x);
      return rate != null ? numericAtStart(rate, values, known)
          : x.isAST1() && x.head().isAST1() && hasDerivative(x.head()) ? x
              : x.equals(model.time) ? from : F.NIL;
    });
  }

  /** The variable whose initial value a side of a condition is, or <code>null</code>. */
  private Variable variableAtStart(IExpr side) {
    IExpr value = FlatModel.withoutPre(side);
    return byValue.get(definitions.getOrDefault(value, value));
  }

  /**
   * The start values of variables which should be a state, but follow from the actual ones, as the
   * level in a tank from its mass. Each one replaces the missing start value of a state.
   *
   * @param open the conditions which determine other states
   */
  private List<Relation> preferredStarts(List<Variable> free, List<Relation> open) {
    List<Relation> result = new ArrayList<>();
    Set<ISymbol> states = new LinkedHashSet<>();
    for (Variable variable : free) {
      if (variable.start == null && !variable.isHeld && open.stream()
          .allMatch(c -> c.lhs().isFree(variable.symbol) && c.rhs().isFree(variable.symbol))) {
        states.add(variable.symbol);
      }
    }
    definitions.forEach((value, expr) -> {
      Variable variable = byValue.get(value);
      if (variable.stateSelect > FlatModel.DEFAULT_SELECT && variable.start != null
          && !variable.isFixed && !variable.isInput && !variable.isInteger()) {
        states.stream().filter(state -> !expr.isFree(state)).findFirst().ifPresent(state -> {
          states.remove(state);
          result.add(new Relation(expr, variable.start));
        });
      }
    });
    return result;
  }

  /** Solve the conditions together with the preferred ones, without these if they contradict. */
  private void withPreferred(List<Relation> open, List<Relation> preferred,
      Consumer<List<Relation>> solver) {
    if (!preferred.isEmpty()) {
      Map<Variable, IExpr> last = new LinkedHashMap<>(initial);
      List<Relation> all = new ArrayList<>(open);
      all.addAll(preferred);
      try {
        solver.accept(all);
        return;
      } catch (ArgumentTypeException contradiction) {
        initial.clear();
        initial.putAll(last);
      }
    }
    solver.accept(open);
  }

  private void initialValues() {
    if (hasDelays()) {
      conditions.replaceAll(e -> new Relation(withoutDelays(e.lhs()), withoutDelays(e.rhs())));
      starts.replaceAll(r -> map(r, this::withoutDelays));
    }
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
      // the start value of an Integer or Boolean variable is the one before its equation counts
      if (variable.isFixed && !variable.isInput && !variable.isInteger()) {
        conditions.add(new Relation(expr, variable.start));
      }
    });
    List<Relation> open = new ArrayList<>();
    Set<Variable> known = new HashSet<>();
    List<Relation> sorted = new ArrayList<>(conditions);
    // the variables which an integer depends on have been kept after it
    List<Relation> integers =
        new ArrayList<>(sorted.stream().filter(c -> kept.contains(c.lhs())).toList().reversed());
    sorted.removeAll(integers);
    integers.forEach(c -> initial.remove(byValue.get(c.lhs())));
    // the value before the start of a variable which follows from the others is never used
    sorted.removeIf(c -> c.lhs().isAST(FlatModel.PRE, 2)
        && (!byValue.containsKey(c.lhs().first()) || !states.contains(c.lhs().first())
            && !discrete.contains(byValue.get(c.lhs().first()))));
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
        // the numeric solution depends on all of the values
        initial.put(variable, isNumeric ? value : FlatModel.zeroOrOne(atStart(value)));
      } else {
        open.add(condition);
      }
    }
    List<Relation> preferred = preferredStarts(free, open);
    if (isNumeric) {
      open.addAll(integers);
      withPreferred(open, preferred.subList(0,
          Math.max(0, Math.min(preferred.size(), free.size() - open.size()))),
          all -> nearestInitialValues(all, free));
      Map<IExpr, IExpr> before = new HashMap<>();
      first.forEach(c -> before.put(c.lhs().first(), initial.get(byValue.get(c.lhs().first()))));
      startValues(first, before);
      initial.replaceAll((variable, value) -> isNumber(value) ? value
          : FlatModel.zeroOrOne(atStart(value)));
      checkInitialNumbers();
      startSamples();
      startLastValues();
      return;
    }
    startIntegers(integers);
    open.replaceAll(c -> new Relation(atStart(c.lhs()), atStart(c.rhs())));
    open.removeIf(c -> {
      IExpr difference = engine.evalN(F.Subtract(c.lhs(), c.rhs()));
      if (difference.isNumber() && Math.abs(difference.evalfNaN()) > 1.0e-6) {
        throw FlatModel.unsupported("the initial values of " + model.name
            + " contradict each other: " + c.lhs() + " isn't " + c.rhs());
      }
      return difference.isNumber();
    });
    Map<IExpr, IExpr> before = new HashMap<>();
    first.forEach(c -> before.put(c.lhs().first(), initial.get(byValue.get(c.lhs().first()))));
    startValues(first, before);
    preferred.replaceAll(c -> new Relation(atStart(c.lhs()), c.rhs()));
    withPreferred(open, preferred, all -> solveConditions(all, free));
    for (Variable variable : free) {
      if (!initial.containsKey(variable) && openConditions.isEmpty()) {
        initial.put(variable, variable.start != null ? variable.start : F.C0);
      }
    }
    startIntegers(integers);
    integers.forEach(c -> initial.put(byValue.get(c.lhs()), atStart(c.rhs())));
    // a discrete variable may depend on states whose values weren't known yet
    initial.replaceAll((variable, value) -> isNumber(value) ? value
        : FlatModel.zeroOrOne(atStart(value)));
    if (symbolic.isEmpty()) {
      settle();
    }
    checkInitialNumbers();
    startSamples();
    if (!kept.isEmpty()) {
      // the events at the start may have changed what these depend on
      startValues(first, before);
    }
    startLastValues();
  }

  /** The changes which were made at the start don't count as changes afterwards. */
  private void startLastValues() {
    conditions.stream().filter(c -> lastValues.contains(c.lhs())).forEach(
        c -> initial.put(byValue.get(c.lhs()), FlatModel.zeroOrOne(atStart(c.rhs()))));
  }

  private void checkInitialNumbers() {
    initial.forEach((variable, value) -> {
      if (!isNumber(value)) {
        throw FlatModel.unsupported(
            "the initial value of " + variable.name + " isn't a number: " + value);
      }
    });
  }

  /** Set the integers whose values at the start follow from the known ones, and remove them. */
  private void startIntegers(List<Relation> integers) {
    boolean isChanged = true;
    while (isChanged) {
      engine.checkTimeLimit();
      isChanged = integers.removeIf(c -> {
        IExpr value = FlatModel.zeroOrOne(atStart(c.rhs()));
        if (isNumber(value)) {
          initial.put(byValue.get(c.lhs()), value);
          return true;
        }
        return false;
      });
    }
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
    Map<Variable, IExpr> guesses = new HashMap<>();
    open.forEach((v, value) -> guesses.put(v,
        v.start != null && isNumber(v.start) ? v.start : guess(value)));
    initial.putAll(guesses);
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

  /**
   * The value 0 or 1 of a condition where the variables have their start values. An equation like
   * <code>high = v >= 4; if high then v = 4; else i = 1; end if;</code> may hold for both.
   */
  private IExpr guess(IExpr value) {
    IExpr result = engine.evalN(F.subst(value, x -> {
      Variable variable = byValue.get(x);
      return variable != null ? startValue(variable)
          : x.isAST1() && hasDerivative(x) ? F.C0 : F.NIL;
    }));
    return isNumber(result) && result.evalfNaN() > 0.5 ? F.C1 : F.C0;
  }

  /** The values at the start of the variables which are no states, and of the derivatives. */
  @AllowNIL
  private IAST implicitValues() {
    if (unknowns.isEmpty() || isNumeric) {
      return F.CEmptyList;
    }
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
      IExpr difference =
          F.subst(withoutDelays(F.Subtract(equation.lhs(), equation.rhs())), toSymbols);
      system.append(F.Equal(atStart(difference), F.C0));
    }
    IExpr solution = leastSolution(system, guesses);
    if (solution.isNIL()) {
      solution = engine.evalQuiet(F.FindRoot(system, guesses));
      if (!isSolution(solution, guesses.argSize())) {
        return F.NIL;
      }
    }
    for (int i = 1; i < toSymbols.size(); i++) {
      toValues.append(F.Rule(toSymbols.get(i).first(),
          F.subst(toSymbols.get(i).second(), (IAST) solution)));
    }
    return toValues;
  }

  /**
   * The solution of equations which may leave some of their variables open, near the guesses.
   *
   * @param guesses the lists of a symbol and its guess
   */
  @AllowNIL
  private IExpr leastSolution(IAST system, IAST guesses) {
    IExpr[] variables = new IExpr[guesses.argSize()];
    double[] start = new double[variables.length];
    for (int i = 0; i < start.length; i++) {
      variables[i] = guesses.get(i + 1).first();
      start[i] = guesses.get(i + 1).second().evalfNaN();
    }
    IExpr[] differences = new IExpr[system.argSize()];
    for (int i = 0; i < differences.length; i++) {
      differences[i] = F.Subtract(system.get(i + 1).first(), system.get(i + 1).second());
    }
    double[] values = engine.withQuietMode(() -> {
      try {
        return MinimumNormNewton.solve(differences, variables, start, engine);
      } catch (ArgumentTypeException noValue) {
        return null;
      }
    });
    return values == null ? F.NIL
        : F.mapRange(0, start.length, i -> F.Rule(variables[i], F.num(values[i])));
  }

  /**
   * The equation of a variable may set it at the start, and so may a branch of an algorithm. All of
   * them see the same values before the start. The integers which keep their variable depend on them
   * and the other way round.
   *
   * @param first the conditions for the values at the start
   * @param before the values before the start
   */
  private void startValues(List<Relation> first, Map<IExpr, IExpr> before) {
    boolean isChanged = true;
    for (int i = kept.isEmpty() ? 1 : first.size() + kept.size(); isChanged && i > 0; i--) {
      engine.checkTimeLimit();
      isChanged = false;
      for (Relation condition : conditions) {
        if (kept.contains(condition.lhs())) {
          IExpr value = FlatModel.zeroOrOne(atStart(condition.rhs()));
          isChanged |= isNumber(value) && isNewValue(byValue.get(condition.lhs()), value);
        }
      }
      for (Relation condition : first) {
        IExpr value = F.subst(condition.rhs(), x -> x.isAST(FlatModel.PRE, 2)
            || x.isAST(FlatModel.START, 2) ? before.getOrDefault(x.first(), F.NIL) : F.NIL);
        isChanged |= isNewValue(byValue.get(condition.lhs().first()), atStart(value));
      }
    }
  }

  /** Set the value of a variable at the start, and check whether it is another one. */
  private boolean isNewValue(Variable variable, IExpr value) {
    return !value.equals(initial.put(variable, value));
  }

  /** The number of choices of variables for the initial equations which are tried. */
  private static final int MAX_CHOICES = 12;

  /**
   * Take the values which the conditions give directly, and the start values of the other variables,
   * if all of the conditions hold with them. Two inductors in series may have the same current as a
   * condition twice.
   *
   * @return <code>false</code> if a condition doesn't hold
   */
  private boolean followsFrom(List<Relation> open, List<Variable> candidates) {
    Map<Variable, IExpr> last = new LinkedHashMap<>(initial);
    candidates.forEach(v -> initial.put(v, v.start != null ? v.start : F.C0));
    for (Relation condition : open) {
      Variable variable = byValue.get(condition.lhs());
      if (candidates.contains(variable) && isNumber(condition.rhs())) {
        initial.put(variable, condition.rhs());
      }
    }
    IAST values = implicitValues();
    for (Relation condition : open) {
      IExpr difference = F.subst(F.Subtract(condition.lhs(), condition.rhs()),
          x -> rateSymbols(condition).contains(x)
              ? derivative(F.unaryAST1(x.head().first(), model.time))
              : F.NIL);
      if (values.isPresent()) {
        difference = F.subst(difference, values);
      }
      double value = engine.evalN(atStart(difference)).evalfNaN();
      if (!(Math.abs(value) <= 1.0e-6)) {
        initial.clear();
        initial.putAll(last);
        return false;
      }
    }
    return true;
  }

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
      if (symbolic.isEmpty() && followsFrom(open, candidates)) {
        return;
      }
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
    throw noInitialSolution();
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
    solution = nearerSolution(equal, needed, (IAST) solution);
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

  /** The solution which is nearer to the guesses, if the given one is far away. */
  private IAST nearerSolution(IAST equations, IAST guesses, IAST solution) {
    int n = guesses.argSize();
    if (!equations.forAll(IExpr::isEqual) || equations.argSize() != n) {
      return solution;
    }
    IExpr[] unknown = new IExpr[n];
    IExpr[] differences = new IExpr[n];
    double[] start = new double[n];
    double[] solved = new double[n];
    boolean[] isStart = new boolean[n];
    for (int i = 0; i < n; i++) {
      unknown[i] = guesses.get(i + 1).first();
      differences[i] =
          F.Subtract(equations.get(i + 1).first(), equations.get(i + 1).second());
      start[i] = engine.evalN(guesses.get(i + 1).second()).evalfNaN();
      solved[i] = F.subst(unknown[i], solution).evalfNaN();
      isStart[i] = start[i] != 0.0;
      if (!Double.isFinite(start[i]) || !Double.isFinite(solved[i])) {
        return solution;
      }
    }
    double[] nearer = engine.withQuietMode(
        () -> StartValues.nearer(differences, unknown, start, isStart, solved, engine));
    if (nearer == solved) {
      return solution;
    }
    IASTAppendable result = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      result.append(F.Rule(unknown[i], F.num(nearer[i])));
    }
    return result;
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

  /** The times <code>first + i*interval</code>, none of which is before the start. */
  private record Times(IExpr first, IExpr interval) {
  }

  /**
   * Replace the conditions <code>sample(start, interval)</code> by conditions of the time. The
   * first sample may be at the start, before the integration: its changes are made here, after the
   * ones of <code>initial()</code>, which belong to the initial values.
   */
  private void startSamples() {
    changeAtStart(
        starts.stream().filter(reaction -> atStart(reaction.condition()).isTrue()).toList());
    startLastValues();
    Set<Reaction> held = Collections.newSetFromMap(new IdentityHashMap<>());
    reactions.stream().flatMap(List::stream)
        .filter(reaction -> !isMode(reaction)
            && atStart(withSamples(reaction.condition(), List.of())).isTrue())
        .forEach(held::add);
    Reaction[] chosen = new Reaction[reactions.size()];
    Map<Variable, IExpr> last = new LinkedHashMap<>(initial);
    while (chooseAtStart(chosen, held)) {
      // these changes may trigger other events at the same time
      engine.checkTimeLimit();
      initial.clear();
      initial.putAll(last);
      changeAtStart(Arrays.stream(chosen).filter(Objects::nonNull).toList());
    }
    reactions.replaceAll(branches -> {
      List<Reaction> list = new ArrayList<>();
      branches.forEach(branch -> addAlternatives(branch, list));
      return list;
    });
  }

  /**
   * Whether an event gives a held condition its value. If it holds at the start, the changes of
   * <code>initial()</code> have made the condition true or false.
   */
  private boolean isMode(Reaction reaction) {
    return reaction.assignments().stream().anyMatch(a -> modes.contains(byValue.get(a.lhs())));
  }

  /**
   * Choose the branch which is triggered at the start, by a sample or by the changes of the chosen
   * ones. An earlier branch wins over the chosen one, whose changes don't trigger anything then.
   *
   * @param chosen the branch of each event, or <code>null</code>
   * @param held the branches whose conditions hold before the changes, which aren't triggered
   * @return whether there is another choice
   */
  private boolean chooseAtStart(Reaction[] chosen, Set<Reaction> held) {
    Reaction[] next = new Reaction[chosen.length];
    boolean isReplaced = false;
    boolean isChanged = false;
    for (int i = 0; i < next.length; i++) {
      for (Reaction reaction : reactions.get(i)) {
        if (reaction == chosen[i]) {
          break;
        }
        if (!held.contains(reaction) && triggersAtStart(reaction.condition())) {
          next[i] = reaction;
          isChanged = true;
          isReplaced |= chosen[i] != null;
          break;
        }
      }
    }
    for (int i = 0; i < next.length; i++) {
      if (next[i] != null && (chosen[i] != null || !isReplaced)) {
        chosen[i] = next[i];
      }
    }
    return isChanged;
  }

  /** Make the changes of events which happen together at the start. */
  private void changeAtStart(List<Reaction> now) {
    Changed changed = Changed.by(now);
    Map<Reaction, List<Relation>> changes = new IdentityHashMap<>();
    now.forEach(reaction -> changes.put(reaction, changes(reaction, changed)));
    Map<IExpr, IExpr> last = new HashMap<>();
    before.forEach((value, symbol) -> last.put(symbol, atStart(value)));
    for (Reaction reaction : ordered(now, changes::get)) {
      List<Relation> values = changes.get(reaction).stream()
          .map(c -> new Relation(c.lhs(), atStart(F.subst(c.rhs(), last)))).toList();
      values.forEach(c -> initial.put(byValue.get(c.lhs()), c.rhs()));
    }
  }

  /** The different <code>sample</code> conditions in a condition. */
  static List<IExpr> samples(IExpr condition) {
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

  /** Whether the condition holds at the start with the samples at this time. */
  private boolean triggersAtStart(IExpr condition) {
    List<IExpr> now = samples(condition);
    now.removeIf(sample -> !isStart(times(sample).first()));
    return atStart(withSamples(condition, now)).isTrue();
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
    Map<IExpr, IExpr> assigned = new HashMap<>();
    reaction.assignments().forEach(a -> assigned.putIfAbsent(a.lhs(), a.rhs()));
    Map<IExpr, IExpr> results = new HashMap<>();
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
      IExpr value = evaluate(
          marked(withNewValues(change.rhs(), assigned, results, new HashSet<>()), others));
      if (!value.equals(change.lhs())) {
        result.add(new Relation(change.lhs(), value));
      }
    }
    return result;
  }

  /**
   * An expression in which the new values of an event are replaced by their definitions.
   *
   * @param assigned the definitions, which may contain other new values
   * @param results the definitions without new values which are known so far
   * @param active the values whose definitions are being calculated
   */
  private static IExpr withNewValues(IExpr expr, Map<IExpr, IExpr> assigned,
      Map<IExpr, IExpr> results, Set<IExpr> active) {
    return F.subst(expr, x -> {
      if (x.isAST(FlatModel.PRE, 2)) {
        return x;
      }
      IExpr definition = assigned.get(x);
      if (definition == null) {
        return F.NIL;
      }
      IExpr result = results.get(x);
      if (result == null) {
        if (!active.add(x)) {
          return x;
        }
        result = withNewValues(definition, assigned, results, active);
        active.remove(x);
        results.put(x, result);
      }
      return result;
    });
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
        ? F.subst(leftLimit(FlatModel.withoutPre(x.first())),
            y -> others.assigned().contains(y) ? before(y) : F.NIL)
        : x.isAST(AFTER, 2) ? nextTo(x.first(), true) : F.NIL);
    return others.reset().isEmpty() ? result
        : F.subst(result, x -> others.reset().contains(x) ? before(x) : F.NIL);
  }

  /**
   * An expression just before the current time: a comparison with the time, like
   * <code>time >= 2</code>, doesn't hold yet when it becomes true at this time. At the start the
   * values are the initial ones.
   */
  private IExpr leftLimit(IExpr expr) {
    return nextTo(expr, false);
  }

  /** An expression just before or just after the current time. */
  private IExpr nextTo(IExpr expr, boolean isAfter) {
    IExpr time = model.time;
    if (expr.isFree(time)) {
      return expr;
    }
    return F.subst(expr, x -> {
      boolean isGreater = x.isAST(S.Greater, 3) || x.isAST(S.GreaterEqual, 3);
      if (!isGreater && !x.isAST(S.Less, 3) && !x.isAST(S.LessEqual, 3)) {
        return F.NIL;
      }
      if (!x.isFree(byValue::containsKey, false)) {
        // not a comparison of the time with a constant
        return F.NIL;
      }
      IExpr difference = engine.evaluate(F.Subtract(x.first(), x.second()));
      IExpr slope = engine.evaluate(F.D(difference, time));
      if (!isNumber(slope) || slope.isZero()) {
        return F.NIL;
      }
      if (isAfter) {
        return F.binaryAST2(x.head(), engine.evaluate(
            F.subst(difference, F.Rule(time, F.Plus(time, F.num(SAME_TIME))))), F.C0);
      }
      IExpr earlier = F.subst(difference, F.Rule(time, F.Subtract(time, F.num(SAME_TIME))));
      IExpr isAfterStart = F.Greater(time, F.Plus(from, F.num(SAME_TIME)));
      IExpr before = F.binaryAST2(x.head(), engine.evaluate(earlier), F.C0);
      return F.Or(F.And(isAfterStart, before), F.And(F.Not(isAfterStart), x));
    });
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
   * The start values of the variables which are a derivative, if no equation gives it: as in
   * <code>der(x) == v</code> and <code>v^2 == x</code>, whose solution depends on where the search
   * starts.
   */
  private Map<IExpr, IExpr> startsOfRates() {
    if (isWithoutRates) {
      return Map.of();
    }
    Set<IExpr> open = new HashSet<>();
    for (Relation equation : equations) {
      Set<IExpr> rates = new HashSet<>();
      uses(equation).states.forEach(state -> rates.add(derivative(state)));
      if (!rates.contains(equation.lhs()) || !derivatives(equation.rhs()).isEmpty()) {
        open.addAll(rates);
      }
    }
    Map<IExpr, IExpr> result = new LinkedHashMap<>();
    definitions.forEach((value, expr) -> {
      Variable variable = byValue.get(value);
      if (variable != null && variable.start != null && isNumber(variable.start)
          && open.contains(expr)) {
        result.putIfAbsent(expr, variable.start);
      }
    });
    return result;
  }

  /** Whether <code>NDSolve</code> finds a solution at the start, tried with a short range of time. */
  private boolean isStarted() {
    List<ISymbol> functions = new ArrayList<>();
    IAST system = system(functions, F.NIL, (reaction, changes) -> List.of());
    IASTAppendable target = F.ListAlloc();
    functions.forEach(target::append);
    IExpr result = engine.evalQuiet(call(false, (IAST) F.subst(system, usualValues), target,
        F.CEmptyList, shortEnd()));
    // the function of a single variable may come without the list
    IAST solution = result.makeList();
    return solution.argSize() == functions.size() && solution
        .forAll(function -> function.head().equals(S.InterpolatingFunction));
  }

  /** The end of a range of time in which only the start of the integration matters. */
  private IExpr shortEnd() {
    return engine.evaluate(F.Plus(from, F.Times(F.num(1.0e-9), F.Subtract(to, from))));
  }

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
      startsOfRates().forEach((rate, start) -> system
          .append(F.Equal(F.subst(rate, model.time, from), start)));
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
    Changed all = Changed.by(reactions.stream().flatMap(List::stream).toList());
    all.reset().forEach(x -> resets.append(definitions.getOrDefault(x, x)));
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
          IASTAppendable alternative = F.ast(S.List, 7);
          alternative.append(F.ZZ(i));
          alternative.append(F.ZZ(rank));
          alternative.append(reaction.isLatch() ? F.C1 : F.C0);
          alternative.append(symbolsBefore(actions));
          alternative.append(resets);
          if (reaction.isLatch()) {
            IExpr marked = engine.evaluate(F.subst(marked(reaction.condition(), all),
                x -> model.onlyBefore.contains(x) ? before(x) : F.NIL));
            IAST symbols = symbolsBefore(marked);
            if (!symbols.isEmpty()) {
              alternative.append(marked);
              alternative.append(symbols);
            }
          }
          event.append(F.Rule(F.stringx("Alternative"), alternative));
        }
        system.append(event);
      }
    }
    return system;
  }

  /** The rules <code>s -> x(t)</code> for the symbols of values before the events. */
  private IAST symbolsBefore(IExpr expr) {
    Set<IExpr> symbols = new HashSet<>();
    expr.isFree(x -> {
      if (x.isSymbol()) {
        symbols.add(x);
      }
      return false;
    }, true);
    IASTAppendable rules = F.ListAlloc();
    before.forEach((value, symbol) -> {
      if (symbols.contains(symbol)) {
        rules.append(F.Rule(symbol, value));
      }
    });
    return rules;
  }

  /**
   * The digits of the integration if the equations are solved numerically. A tighter goal makes the
   * steps small, as the solutions of the equations have errors, too. With fewer digits the values at
   * the events are wrong, where a friction begins to slip.
   */
  private static final IExpr IMPLICIT_GOAL = F.ZZ(10);

  /**
   * The same for a stiff system. Its steps solve linear equations, whose errors would make the steps
   * of a tighter goal too small.
   */
  private static final IExpr STIFF_GOAL = F.ZZ(8);

  /** The option which limits the digits of the steps of a stiff system. */
  static IAST stiffGoal() {
    return F.Rule(S.Method, F.List(F.Rule(F.stringx("StiffGoal"), STIFF_GOAL)));
  }

  private IASTAppendable call(boolean isParametric, IAST system, IExpr target,
      IAST moreDiscrete, IExpr end) {
    IASTAppendable call = F.ast(isParametric ? S.ParametricNDSolveValue
        : S.NDSolveValue);
    call.append(system);
    call.append(target);
    call.append(F.List(model.time, from, end));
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
    if (implicit != null) {
      List<IBuiltInSymbol> goals = Stream.of(S.AccuracyGoal, S.PrecisionGoal)
          .filter(settings.options::isFree).toList();
      goals.forEach(goal -> call.append(F.Rule(goal, IMPLICIT_GOAL)));
      if (goals.size() == 2 && settings.options.isFree(S.Method)) {
        call.append(stiffGoal());
      }
    }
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
    return equations.isEmpty() && reactions.isEmpty()
        && discrete.stream().noneMatch(v -> v.isHeld);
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
    if (implicit != null) {
      implicit.setFinished(false);
    }
    if (!symbols.isEmpty()) {
      IASTAppendable target = F.ListAlloc();
      symbols.forEach(target::append);
      IExpr result = engine.evaluate(
          F.binaryAST2(S.Reap, call(false, system, target, moreDiscrete, to), tag));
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
    if (isNumeric) {
      checkSolved(functions, (IAST) samples);
    }
    IASTAppendable times = F.ListAlloc();
    events.forEach(e -> times.append(F.num(e)));
    return new Solution(functions, interval, (IAST) samples, times, marks);
  }

  /**
   * Check that the equations had a solution for the derivatives at all times. If they don't
   * determine a derivative, {@link ImplicitSystem} gives a huge number for it.
   */
  private void checkSolved(Map<ISymbol, IExpr> functions, IAST samples) {
    for (Variable variable : unknowns) {
      IExpr function = functions.get(variable.symbol);
      if (function == null || isSmall(function, samples.last())) {
        continue;
      }
      IExpr time = samples.arg1();
      for (int i = 2; i < samples.size() && isSmall(function, samples.get(i)); i++) {
        time = samples.get(i);
      }
      throw FlatModel.unsupported("the equations of " + model.name
          + " have no solution for the derivatives after the time " + time);
    }
    implicit.setFinished(true);
    checkUnnoticed(functions, samples);
  }

  /** The most times at which equations are checked that no state depends on. */
  private static final int MAX_CHECKS = 1000;

  /** Check that the equations had a solution for the variables which no state depends on. */
  private void checkUnnoticed(Map<ISymbol, IExpr> functions, IAST samples) {
    List<IExpr> values = implicit.unnoticed();
    if (values.isEmpty()) {
      return;
    }
    List<IExpr> times = new ArrayList<>();
    int step = 1 + samples.argSize() / MAX_CHECKS;
    for (int i = 1; i < samples.argSize(); i += step) {
      times.add(samples.get(i));
    }
    times.add(samples.last());
    List<double[]> points = new ArrayList<>();
    times.removeIf(time -> {
      engine.checkTimeLimit();
      double[] point = implicitArguments.stream().mapToDouble(argument -> engine.evalN(
          F.subst(argument, x -> x.equals(model.time) ? time
              : x.isSymbol() ? functions.getOrDefault(x, F.NIL) : F.NIL)).evalfNaN())
          .toArray();
      return !Arrays.stream(point).allMatch(Double::isFinite) || !points.add(point);
    });
    ImplicitSystem.Unsolved unsolved = implicit.unsolved(values, points);
    if (unsolved != null) {
      throw FlatModel.unsupported("the equations of " + model.name + " have no solution for "
          + byValue.get(unsolved.function()).name + " at the time " + times.get(unsolved.point()));
    }
  }

  private boolean isSmall(IExpr function, IExpr time) {
    return Math.abs(
        engine.evalN(F.unaryAST1(function, time)).evalfNaN()) < ImplicitSystem.NO_SOLUTION * 1e-15;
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
    IASTAppendable parameters = F.ListAlloc();
    for (Variable variable : withSolvedParameters(stored)) {
      IExpr function = function(variable, functions);
      if (variable.isHeld) {
        parameters.append(F.Rule(F.stringx(variable.name),
            engine.evaluate(F.unaryAST1(function, engine.evalN(from)))));
      } else {
        values.append(F.Rule(F.stringx(variable.name), function));
      }
    }
    parameterValues.forEach((key, value) -> parameters.append(F.Rule(F.stringx(key),
        engine.evaluate(F.subst(value, x -> x.isSymbol() && functions.containsKey(x)
            ? functions.get(x)
            : x.equals(model.time) ? from : F.NIL)))));
    Set<IExpr> states = states();
    IAST stateNames = names(
        stored.stream().filter(v -> !v.isHeld && states.contains(model.valueOf(v))));
    IAST outputs =
        names(stored.stream().filter(v -> v.isOutput && v.name.indexOf('.') < 0));
    return new SimulationDataExpr(F.stringx(model.name), solution.interval(), values, parameters,
        stateNames, outputs.isEmpty() ? stateNames : outputs, solution.events(),
        solution.samples(), sensitivities, domains(stored));
  }

  /**
   * The variables with the parameters whose attribute <code>fixed</code> is false. As the values of
   * the other parameters, theirs are always stored.
   */
  private Collection<Variable> withSolvedParameters(List<Variable> stored) {
    Set<Variable> result = new LinkedHashSet<>(stored);
    model.variables.values().stream().filter(v -> v.isHeld && !v.isHidden).forEach(result::add);
    return result;
  }

  /** The rules from the names of the variables and parameters to the domains of their values. */
  private IAST domains(List<Variable> stored) {
    IASTAppendable domains = F.ListAlloc();
    withSolvedParameters(stored)
        .forEach(v -> domains.append(F.Rule(F.stringx(v.name), Variable.domain(v.type))));
    parameterValues.keySet().forEach(name -> domains.append(
        F.Rule(F.stringx(name), Variable.domain(model.parameters.get(name).type))));
    return domains;
  }

  private static IAST names(Stream<Variable> variables) {
    IASTAppendable list = F.ListAlloc();
    variables.forEach(v -> list.append(F.stringx(v.name)));
    return list;
  }

  /** The variables whose functions are stored. */
  List<Variable> selected(@AllowNIL IExpr variables) {
    if (!variables.isPresent() || !variables.isList()) {
      return new ArrayList<>(
          model.variables.values().stream().filter(v -> !v.isHidden).toList());
    }
    List<Variable> list = new ArrayList<>();
    for (IExpr key : (IAST) variables) {
      List<String> elements = nameOf(key, model.variables.keySet(), engine) != null ? List.of()
          : elementsOf(key, model.variables.keySet());
      // the values of the parameters are always stored
      if (elements.isEmpty() && parameterName(key) == null
          && elementsOf(key, parameterValues.keySet()).isEmpty()) {
        list.add(variable(key));
      }
      elements.forEach(name -> list.add(model.variables.get(name)));
    }
    return list;
  }

  /** The name of a parameter, or <code>null</code> if it is the one of a variable or unknown. */
  private String parameterName(IExpr key) {
    return nameOf(key, model.variables.keySet(), engine) != null ? null
        : nameOf(key, parameterValues.keySet(), engine);
  }

  /** The function of the time for a variable or for a parameter. */
  private IExpr quantity(IExpr key, Map<ISymbol, IExpr> functions) {
    String parameter = parameterName(key);
    return parameter == null ? function(variable(key), functions)
        : function(parameterValues.get(parameter), functions);
  }

  /**
   * The function of the symbolic parameters which gives the functions of the variables.
   *
   * @param variables a variable, or a list of them
   */
  IExpr parametric(IExpr variables) {
    if (!startsOfRates().isEmpty() && !isStarted()) {
      isWithoutRates = true;
    }
    List<ISymbol> symbols = new ArrayList<>();
    IASTAppendable system = system(symbols, F.NIL, (reaction, changes) -> List.of());
    Map<ISymbol, IExpr> functions = new HashMap<>();
    symbols.forEach(s -> functions.put(s, s));
    IExpr target = variables.isList() ? ((IAST) variables).map(v -> quantity(v, functions))
        : quantity(variables, functions);
    return ParametricFunctionExpr
        .newInstance(call(true, system, target, F.CEmptyList, to), symbolic);
  }
}
