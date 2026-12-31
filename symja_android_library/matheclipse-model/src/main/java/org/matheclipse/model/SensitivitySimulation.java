package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.FlatModel.Reaction;
import org.matheclipse.model.FlatModel.Relation;
import org.matheclipse.model.FlatModel.Variable;

/**
 * A simulation together with the derivatives of the variables with respect to parameters.
 *
 * <p>
 * The derivatives solve the differentiated equations of the model. An event whose time depends on a
 * parameter makes them jump, also where the variable itself has only a corner: with the time
 * <code>T(p)</code> of the event, the new values <code>r(x)</code>, and the rates <code>f</code>
 * before and <code>g</code> after it, the derivative <code>s</code> becomes
 * <code>r_x*s + r_p + (r_x*f + r_t - g)*T'(p)</code>.
 */
final class SensitivitySimulation {

  /** The part of the time range at whose end the rates are finite if they aren't at the start. */
  private static final double FIRST_PART = 1.0e-6;

  /** Marks the event at which a state gets stuck between two branches of its rate. */
  private static final String SLIDING = "Sliding";

  /** The largest difference between the sides of the relation which triggers an event. */
  private static final double AT_EVENT = 1.0e-6;

  private final Simulation simulation;
  private final FlatModel model;
  private final EvalEngine engine;
  private final Partial partial;
  private final IExpr time;

  /** The variables with a derivative: the unknowns of the equations and the discrete ones. */
  private final List<Variable> variables = new ArrayList<>();
  private final Set<Variable> discrete;
  private final List<Variable> states;
  /** The algebraic variables, with a variable for each rate that isn't known. */
  private final List<Variable> algebraic;
  /** The states whose rates are variables, by these variables. */
  private final Map<Variable, Variable> rateVariables = new LinkedHashMap<>();
  /** The equations, which are solved for the rates of the states if they are linear in them. */
  private final List<Relation> equations = new ArrayList<>();
  /** The rates of the states, by <code>x'(t)</code>. */
  private final Map<IExpr, IExpr> rates = new HashMap<>();

  private final List<String> parameterNames = new ArrayList<>();
  private final List<ISymbol> parameters = new ArrayList<>();
  /** The numbers for the symbols of the parameters. */
  private final Map<ISymbol, IExpr> parameterValues = new LinkedHashMap<>();
  /**
   * The derivatives of the parameters with respect to each other, if one is defined by another one:
   * for each parameter the ones of all parameters.
   */
  private final List<List<IExpr>> dependencies = new ArrayList<>();
  /** For each parameter the functions of the derivatives, where the other ones are constant. */
  private final List<Map<Variable, ISymbol>> sensitivities = new ArrayList<>();
  /**
   * For each parameter the derivatives which the equations give in terms of the others: the ones
   * of the algebraic variables, by <code>z(t)</code>, and the rates of the ones of the states.
   */
  private final List<Map<Variable, IExpr>> solvedAlgebraic = new ArrayList<>();
  private final List<Map<Variable, IExpr>> solvedRates = new ArrayList<>();
  /** Whether the differentiated equations are solved. */
  private boolean isSolved = false;
  private final Supplier<FlatModel> flat;
  private final Simulation.Settings settings;
  /** The start values of the algebraic variables, if they are integrated like states. */
  private final Map<Variable, IExpr> algebraicStart = new LinkedHashMap<>();
  private final ISymbol eventTag = FlatModel.newSymbol("event");
  /** For each parameter the derivative of the time of the last event. */
  private final List<ISymbol> eventTimes = new ArrayList<>();

  /**
   * @param flat gives a new copy of the flat model, whose values the settings change
   */
  SensitivitySimulation(Supplier<FlatModel> flat, Simulation.Settings settings,
      List<IExpr> parameters, EvalEngine engine) {
    this.engine = engine;
    this.flat = flat;
    this.settings = settings;
    this.model = flat.get();
    this.time = model.time;
    for (IExpr parameter : parameters) {
      String name = Simulation.nameOf(parameter, model.parameters.keySet(), engine);
      if (name == null || model.parameters.get(name).isConstant) {
        throw FlatModel.unsupported("the model " + model.name + " has no parameter " + parameter);
      }
      if (!parameterNames.contains(name)) {
        parameterNames.add(name);
        this.parameters.add(model.parameters.get(name).symbol);
      }
    }
    Simulation numeric = new Simulation(flat.get(), settings, List.of(), engine);
    List<IExpr> names = new ArrayList<>();
    parameterNames.forEach(name -> names.add(F.stringx(name)));
    this.partial = new Partial(time, engine);
    Map<ISymbol, IExpr> definitions = parameterDefinitions();
    this.simulation = new Simulation(model, settings, names, engine);
    this.discrete = simulation.discreteVariables();
    this.states = simulation.stateVariables();
    this.algebraic = new ArrayList<>(simulation.algebraicVariables());
    simulation.rates().forEach(r -> rates.put(r.first(), r.second()));
    solveRates();
    nameRates();
    variables.addAll(states);
    variables.addAll(algebraic);
    variables.addAll(discrete);
    for (int i = 0; i < parameterNames.size(); i++) {
      IExpr value = numeric.parameterValue(parameterNames.get(i));
      if (value == null || !value.isRealResult()) {
        throw FlatModel.unsupported("not a real parameter: " + parameterNames.get(i));
      }
      parameterValues.put(this.parameters.get(i), value);
      Map<Variable, ISymbol> functions = new LinkedHashMap<>();
      variables.forEach(
          v -> functions.put(v, FlatModel.newSymbol(v.symbol.getSymbolName() + "_s")));
      sensitivities.add(functions);
      solvedAlgebraic.add(new HashMap<>());
      solvedRates.add(new HashMap<>());
      eventTimes.add(FlatModel.newSymbol("event_s"));
    }
    dependencies(definitions);
    rejectSteps();
    openInitialValues(numeric);
    solveAlgebraic();
    LocalModel start = isReducible() ? new LocalModel(flat, settings, engine) : null;
    if (start != null) {
      start.atStart();
      algebraic.forEach(v -> algebraicStart.put(v, rateVariables.containsKey(v)
          ? start.rate(rateVariables.get(v).name)
          : start.value(F.stringx(v.name))));
    }
  }

  // ----------------------------------------------------------------------- parameters

  /** The expressions which define the parameters, before the simulation makes them symbols. */
  private Map<ISymbol, IExpr> parameterDefinitions() {
    Map<ISymbol, IExpr> definitions = new HashMap<>();
    model.parameters.values().forEach(p -> {
      if (p.value != null) {
        definitions.put(p.symbol, p.value);
      }
    });
    settings.parameterValues.forEach((key, given) -> {
      Map<String, IExpr> values = model.elements(key, given, model.parameters.keySet());
      if (values != null) {
        values.forEach((name, value) -> definitions.put(model.parameters.get(name).symbol, value));
      }
    });
    return definitions;
  }

  /** Differentiate the definitions of the parameters with respect to each other. */
  private void dependencies(Map<ISymbol, IExpr> definitions) {
    int n = parameters.size();
    for (int i = 0; i < n; i++) {
      ISymbol p = parameters.get(i);
      List<IExpr> row = new ArrayList<>();
      for (int j = 0; j < n; j++) {
        if (i == j) {
          row.add(F.C1);
          continue;
        }
        IExpr value = definitions.getOrDefault(parameters.get(j), F.C0);
        for (int k = 0; k < definitions.size(); k++) {
          IExpr next = F.subst(value,
              x -> x.equals(p) || !x.isSymbol() || !definitions.containsKey(x) ? F.NIL
                  : definitions.get(x));
          if (next.equals(value)) {
            break;
          }
          value = next;
        }
        row.add(at(partial.of(value, p), parameterValues));
      }
      dependencies.add(row);
    }
  }

  /**
   * The derivative of an expression with respect to a parameter, with the change of the other
   * parameters which are defined by it.
   */
  private IExpr withDependencies(IExpr expr, int parameter) {
    IASTAppendable sum = F.PlusAlloc(parameters.size());
    for (int j = 0; j < parameters.size(); j++) {
      IExpr factor = dependencies.get(parameter).get(j);
      if (!factor.isZero()) {
        sum.append(F.Times(factor, total(expr, j)));
      }
    }
    return engine.evaluate(sum);
  }

  /**
   * A function such as <code>Floor</code> of a state or parameter jumps at times which depend on
   * the parameters, and there is no end to its branches.
   */
  private void rejectSteps() {
    List<IExpr> all = new ArrayList<>();
    equations.forEach(e -> all.add(difference(e)));
    simulation.conditions().forEach(all::add);
    for (IExpr expr : all) {
      expr.has(x -> {
        if (Partial.isStep(x) && isMoving(x) && !isDiscrete(x)) {
          throw FlatModel.unsupported("the equations of " + model.name + " contain " + x.head()
              + " of a variable or parameter, which has no sensitivities");
        }
        return false;
      }, false);
    }
  }

  /** Solve the equations for the rates of the states, which may have variable factors. */
  private void solveRates() {
    equations.addAll(simulation.equations());
    if (rates.size() >= states.size()) {
      return;
    }
    List<IExpr> derivatives = new ArrayList<>();
    states.forEach(v -> derivatives.add(simulation.derivative(model.valueOf(v))));
    IASTAppendable matrix = F.ListAlloc();
    IASTAppendable vector = F.ListAlloc();
    List<Relation> rest = new ArrayList<>();
    for (Relation equation : equations) {
      if (isAlgebraic(equation)) {
        rest.add(equation);
        continue;
      }
      IExpr residual = difference(equation);
      IASTAppendable row = F.ListAlloc();
      partial.of(residual, derivatives).forEach(row::append);
      matrix.append(row);
      vector.append(engine.evaluate(
          F.Negate(F.subst(residual, x -> derivatives.contains(x) ? F.C0 : F.NIL))));
    }
    if (matrix.argSize() != states.size()
        || derivatives.stream().anyMatch(d -> !matrix.isFree(d))) {
      return;
    }
    IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
    if (!solution.isList() || solution.argSize() != states.size()) {
      return;
    }
    equations.clear();
    equations.addAll(rest);
    for (int i = 0; i < derivatives.size(); i++) {
      IExpr rate = ((IAST) solution).get(i + 1);
      rates.put(derivatives.get(i), rate);
      equations.add(new Relation(derivatives.get(i), rate));
    }
  }

  /**
   * Use a variable <code>w(t)</code> for a rate <code>x'(t)</code> which isn't known. The equation
   * of <code>x'(t)</code> becomes the one of an algebraic variable.
   */
  private void nameRates() {
    Map<IExpr, IExpr> names = new HashMap<>();
    for (Variable state : states) {
      IExpr derivative = simulation.derivative(model.valueOf(state));
      if (!rates.containsKey(derivative)) {
        Variable rate = new Variable(state.name + "'", state.type, false, false);
        rateVariables.put(rate, state);
        algebraic.add(rate);
        names.put(derivative, model.valueOf(rate));
      }
    }
    if (names.isEmpty()) {
      return;
    }
    UnaryOperator<IExpr> named =
        e -> engine.evaluate(F.subst(e, x -> names.containsKey(x) ? names.get(x) : F.NIL));
    rates.replaceAll((x, rate) -> named.apply(rate));
    equations.replaceAll(e -> new Relation(named.apply(e.lhs()), named.apply(e.rhs())));
    names.forEach((derivative, rate) -> {
      rates.put(derivative, rate);
      equations.add(new Relation(derivative, rate));
    });
  }

  /**
   * Solve the differentiated equations, which are linear, for the derivatives of the algebraic
   * variables, so that only the ones of the states are left to integrate.
   */
  private void solveAlgebraic() {
    if (algebraic.isEmpty()) {
      return;
    }
    List<IExpr> dependent = new ArrayList<>();
    states.forEach(v -> dependent.add(simulation.derivative(model.valueOf(v))));
    algebraic.forEach(v -> dependent.add(model.valueOf(v)));
    List<IExpr> residuals =
        equations.stream().map(SensitivitySimulation::difference).toList();
    IASTAppendable matrix = F.ListAlloc();
    for (IExpr residual : residuals) {
      IASTAppendable row = F.ListAlloc();
      partial.of(residual, dependent).forEach(row::append);
      matrix.append(row);
    }
    for (int i = 0; i < parameters.size(); i++) {
      IASTAppendable vector = F.ListAlloc();
      for (IExpr residual : residuals) {
        IASTAppendable sum = F.PlusAlloc(8);
        sum.append(partial.of(residual, parameters.get(i)));
        for (Variable variable : variables) {
          if (!algebraic.contains(variable)) {
            sum.append(F.Times(partial.of(residual, model.valueOf(variable)),
                sensitivity(variable, i)));
          }
        }
        vector.append(engine.evaluate(F.Negate(sum)));
      }
      IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
      if (!solution.isList() || solution.argSize() != dependent.size()) {
        throw FlatModel.unsupported(
            "the equations of " + model.name + " don't determine the algebraic variables");
      }
      for (int j = 0; j < dependent.size(); j++) {
        IExpr value = ((IAST) solution).get(j + 1);
        if (j < states.size()) {
          solvedRates.get(i).put(states.get(j), value);
        } else {
          solvedAlgebraic.get(i).put(algebraic.get(j - states.size()), value);
        }
      }
    }
    isSolved = true;
  }

  // --------------------------------------------------------------------- initial values

  /** The derivatives of the initial values which follow from equations, for each parameter. */
  private final List<Map<Variable, IExpr>> openInitial = new ArrayList<>();

  /** Use the solution of the initial equations, and differentiate them. */
  private void openInitialValues(Simulation numeric) {
    parameters.forEach(p -> openInitial.add(new HashMap<>()));
    List<Relation> conditions = simulation.openConditions();
    if (conditions.isEmpty()) {
      return;
    }
    Map<String, IExpr> solved = new HashMap<>();
    numeric.initialPoint().forEach((v, value) -> solved.put(v.name, value));
    List<Variable> searched = states.stream()
        .filter(v -> !simulation.initialPoint().containsKey(v)).toList();
    Map<IExpr, IExpr> point = new HashMap<>(parameterValues);
    for (Variable variable : searched) {
      if (!solved.containsKey(variable.name)) {
        throw initialEquations();
      }
      point.put(model.valueOf(variable), solved.get(variable.name));
    }
    List<IExpr> parts = new ArrayList<>();
    searched.forEach(v -> parts.add(model.valueOf(v)));
    IASTAppendable matrix = F.ListAlloc();
    for (Relation condition : conditions) {
      IASTAppendable row = F.ListAlloc();
      partial.of(difference(condition), parts).forEach(d -> row.append(at(d, point)));
      matrix.append(row);
    }
    for (int i = 0; i < parameters.size(); i++) {
      IExpr p = parameters.get(i);
      IASTAppendable vector = F.ListAlloc();
      conditions.forEach(c -> vector
          .append(engine.evaluate(F.Negate(at(partial.of(difference(c), p), point)))));
      IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
      if (!solution.isList() || solution.argSize() != searched.size()
          || !((IAST) solution).forAll(IExpr::isRealResult)) {
        throw initialEquations();
      }
      for (int j = 0; j < searched.size(); j++) {
        openInitial.get(i).put(searched.get(j), ((IAST) solution).get(j + 1));
      }
    }
    for (Variable variable : searched) {
      simulation.initialPoint().put(variable, solved.get(variable.name));
    }
    conditions.clear();
  }

  private RuntimeException initialEquations() {
    return FlatModel.unsupported(
        "the initial equations of " + model.name + " can't be differentiated");
  }

  private IExpr at(IExpr expr, Map<? extends IExpr, IExpr> point) {
    return engine.evaluate(F.subst(expr, x -> {
      IExpr value = point.get(x);
      return value == null ? F.NIL : value;
    }));
  }

  private static IExpr difference(Relation relation) {
    return F.Subtract(relation.lhs(), relation.rhs());
  }

  // ----------------------------------------------------------------------- derivatives

  private IExpr sensitivity(Variable variable, int parameter) {
    IExpr solved = solvedAlgebraic.get(parameter).get(variable);
    return solved != null ? solved
        : F.unaryAST1(sensitivities.get(parameter).get(variable), time);
  }

  /** The derivative of an expression with respect to a parameter, at a fixed time. */
  private IExpr total(IExpr expr, int parameter) {
    IASTAppendable sum = F.PlusAlloc(8);
    sum.append(partial.of(expr, parameters.get(parameter)));
    for (Variable variable : variables) {
      if (expr.isFree(variable.symbol)) {
        continue;
      }
      IExpr value = model.valueOf(variable);
      IExpr s = sensitivity(variable, parameter);
      sum.append(F.Times(partial.of(expr, value), s));
      IExpr derivative = simulation.derivative(value);
      if (!expr.isFree(derivative)) {
        sum.append(F.Times(partial.of(expr, derivative), simulation.derivative(s)));
      }
    }
    return engine.evaluate(sum);
  }

  /** The derivative of an expression with respect to the time, where the states have rates. */
  private IExpr rateOf(IExpr expr, Map<Variable, IExpr> f) {
    IASTAppendable sum = F.PlusAlloc(8);
    sum.append(partial.of(expr, time));
    for (Variable variable : variables) {
      IExpr value = model.valueOf(variable);
      if (!discrete.contains(variable) && !expr.isFree(variable.symbol)) {
        IExpr slope = partial.of(expr, value);
        if (!slope.isZero()) {
          sum.append(F.Times(slope, rate(variable, f)));
        }
      }
    }
    return engine.evaluate(sum);
  }

  private IExpr rate(Variable variable, Map<Variable, IExpr> f) {
    IExpr rate = f.get(variable);
    if (rate == null) {
      throw FlatModel.unsupported(
          "an event of " + model.name + " depends on the implicit variable " + variable.name);
    }
    return rate;
  }

  /** The rates of the states, as far as they are known. */
  private Map<Variable, IExpr> rates() {
    Map<Variable, IExpr> f = new LinkedHashMap<>();
    for (Variable state : states) {
      IExpr rate = rates.get(simulation.derivative(model.valueOf(state)));
      if (rate != null) {
        f.put(state, Partial.branches(rate));
      }
    }
    return f;
  }

  // ---------------------------------------------------------------------------- events

  /** A relation as the sign of a function. */
  private static IExpr function(IExpr relation) {
    return F.Subtract(relation.first(), relation.second());
  }

  /** Whether the zeros of a function move with the parameters. */
  private boolean isMoving(IExpr function) {
    return !function.isFree(x -> parameters.contains(x)
        || variables.stream().anyMatch(v -> x.equals(v.symbol)), true);
  }

  /** Whether only an event can change the sign of a function. */
  private boolean isDiscrete(IExpr function) {
    return variables.stream()
        .allMatch(v -> discrete.contains(v) || function.isFree(v.symbol))
        && F.subst(function, x -> discrete.stream().anyMatch(v -> x.equals(model.valueOf(v)))
            ? F.C0
            : F.NIL).isFree(time);
  }

  /** The derivative of the time at which a function is zero. */
  private IExpr eventTime(IExpr function, Map<Variable, IExpr> f, int parameter) {
    if (!isMoving(function)) {
      return F.C0;
    }
    return engine
        .evaluate(F.Negate(F.Divide(total(function, parameter), rateOf(function, f))));
  }

  /** The derivative of the time at which a condition becomes true. */
  private IExpr eventTime(IExpr condition, int parameter) {
    IExpr branches = Partial.branches(condition);
    List<IExpr> functions = new ArrayList<>();
    boolean hasDiscrete = false;
    for (IExpr relation : Partial.relations(branches)) {
      IExpr function = function(relation);
      boolean isPart = branches.equals(relation)
          || branches.isAnd() && ((IAST) branches).exists(x -> x.equals(relation));
      if (relation.isAST(S.Equal) && isPart && !isMoving(function)) {
        // the event is at given times
        return F.C0;
      }
      if (isDiscrete(function)) {
        hasDiscrete = true;
      } else {
        functions.add(function);
      }
    }
    IExpr last = F.unaryAST1(eventTimes.get(parameter), time);
    if (functions.isEmpty()) {
      // another event at the same time triggers this one
      return last;
    }
    Map<Variable, IExpr> f = rates();
    if (functions.size() == 1 && !hasDiscrete) {
      return eventTime(functions.get(0), f, parameter);
    }
    IASTAppendable cases = F.ListAlloc();
    for (IExpr function : functions) {
      IExpr size = F.Plus(F.C1, F.Abs(function.first()));
      cases.append(F.List(eventTime(function, f, parameter),
          F.LessEqual(F.Abs(function), F.Times(F.num(AT_EVENT), size))));
    }
    return F.Piecewise(cases, last);
  }

  /**
   * The changes of the derivatives at an event of the model.
   *
   * @param marked the changes at the event, with symbols for the values before other events at the
   *        same time
   */
  private List<Relation> jumps(Reaction reaction, List<Relation> marked) {
    Map<IExpr, IExpr> changes = new HashMap<>();
    Map<IExpr, IExpr> newValues = new HashMap<>();
    Map<IExpr, Map<IExpr, IExpr>> last = new HashMap<>();
    for (Relation change : marked) {
      newValues.put(change.lhs(), change.rhs());
      Map<IExpr, IExpr> values = new HashMap<>();
      changes.put(change.lhs(), F.subst(change.rhs(), x -> {
        IExpr value = simulation.valueBefore(x);
        if (value == null) {
          return F.NIL;
        }
        if (change.rhs().isFree(value)) {
          values.put(value, x);
        }
        return value;
      }));
      last.put(change.lhs(), values);
    }
    Map<Variable, IExpr> before = rates();
    Set<IExpr> moving = new LinkedHashSet<>();
    before.values().forEach(rate -> moving.addAll(movingRelations(rate)));
    for (IExpr relation : Partial.relations(Partial.branches(reaction.condition()))) {
      for (IExpr branch : moving) {
        if (isSameSurface(relation, branch)) {
          throw FlatModel.unsupported("an event and a branch of an equation of " + model.name
              + " depend on the same condition: " + relation);
        }
      }
    }
    List<Relation> jumps = new ArrayList<>();
    for (int i = 0; i < parameters.size(); i++) {
      IExpr shift = eventTime(reaction.condition(), i);
      for (Variable variable : variables) {
        if (algebraic.contains(variable)) {
          // its equation gives the value after the event
          continue;
        }
        IExpr value = model.valueOf(variable);
        IExpr changed = changes.getOrDefault(value, value);
        IExpr rateBefore = F.C0;
        IExpr rateAfter = F.C0;
        if (!shift.isZero()) {
          boolean isState = !discrete.contains(variable);
          IExpr rate = isState ? rate(variable, before) : F.C0;
          if (!changes.isEmpty()
              && algebraic.stream().anyMatch(v -> !rate.isFree(v.symbol))) {
            throw FlatModel.unsupported("an event of " + model.name
                + " changes the implicit variables in the rate of " + variable.name);
          }
          rateBefore = changed.equals(value) ? rate : rateOf(changed, before);
          rateAfter =
              F.subst(rate, x -> newValues.getOrDefault(x, F.NIL));
        }
        Map<IExpr, IExpr> values = last.getOrDefault(value, Map.of());
        Map<IExpr, IExpr> old = new HashMap<>(values);
        for (Variable v : variables) {
          if (values.containsKey(model.valueOf(v)) && sensitivity(v, i).isAST1()) {
            old.put(sensitivity(v, i), simulation.before(sensitivity(v, i)));
          }
        }
        IExpr jump = engine.evaluate(F.Plus(F.subst(total(changed, i), old),
            F.Times(F.Subtract(F.subst(rateBefore, values), rateAfter), shift)));
        IExpr s = sensitivity(variable, i);
        if (!jump.equals(s)) {
          jumps.add(new Relation(s, jump));
        }
      }
      if (!reaction.isTerminated()) {
        jumps.add(new Relation(F.unaryAST1(eventTimes.get(i), time), shift));
      }
    }
    return jumps;
  }

  private List<IExpr> movingRelations(IExpr expr) {
    return Partial.relations(expr).stream()
        .filter(r -> !r.isAST(S.Equal) && !r.isAST(S.Unequal))
        .filter(r -> isMoving(function(r)) && !isDiscrete(function(r))).toList();
  }

  private boolean isSameSurface(IExpr a, IExpr b) {
    return isZero(F.Subtract(function(a), function(b)))
        || isZero(F.Plus(function(a), function(b)));
  }

  private boolean isZero(IExpr expr) {
    return engine.evaluate(F.Expand(expr)).isZero();
  }

  /** The events at which the rates change to another branch. */
  private void branchEvents(IASTAppendable system) {
    Map<Variable, IExpr> f = rates();
    Set<IExpr> relations = new LinkedHashSet<>();
    f.values().forEach(rate -> relations.addAll(movingRelations(rate)));
    for (Relation equation : equations) {
      boolean isExplicit = rates.containsKey(equation.lhs());
      if (!isExplicit && !movingRelations(Partial.branches(difference(equation))).isEmpty()
          && f.size() < states.size()) {
        throw FlatModel.unsupported(
            "an implicit equation of " + model.name + " has branches: " + equation.lhs());
      }
    }
    List<IExpr> open = new ArrayList<>(relations);
    while (!open.isEmpty()) {
      IExpr function = function(open.get(0));
      // all relations which change where this function is zero, with their values above zero
      Map<IExpr, Boolean> isAbove = new HashMap<>();
      for (IExpr relation : open) {
        boolean isSame = isZero(F.Subtract(function, function(relation)));
        if (isSame || isZero(F.Plus(function, function(relation)))) {
          boolean isGreater = relation.isAST(S.Greater) || relation.isAST(S.GreaterEqual);
          isAbove.put(relation, isGreater == isSame);
        }
      }
      open.removeAll(isAbove.keySet());
      Map<Variable, IExpr> above = withRelations(f, isAbove, true);
      Map<Variable, IExpr> below = withRelations(f, isAbove, false);
      rejectSliding(function, below, above);
      // a side without a rate towards the zero can't be left there
      if (!rateOf(function, below).isZero()) {
        system.append(branchEvent(F.Greater(function, F.C0), function, below, above));
      }
      if (!rateOf(function, above).isZero()) {
        system.append(branchEvent(F.Less(function, F.C0), function, above, below));
      }
    }
  }

  /** The least rate with which a function of this size leaves its zero again. */
  private IExpr leastRate(IExpr function) {
    IExpr range = F.Subtract(simulation.endTime(), simulation.startTime());
    return F.Divide(F.Times(F.num(1.0e-9),
        F.Plus(F.C1, F.Abs(function.first()), F.Abs(function.second()))), range);
  }

  /** Whether the start values are at the zero of a function which the states can't leave. */
  private void rejectSliding(IExpr function, Map<Variable, IExpr> below,
      Map<Variable, IExpr> above) {
    Map<IExpr, IExpr> start = startPoint();
    IExpr value = engine.evalN(at(function, start));
    if (value.isReal() && Math.abs(value.evalf()) < 1.0e-12) {
      IExpr least = leastRate(function);
      IExpr isStuck = F.And(F.Less(rateOf(function, above), F.Negate(least)),
          F.Greater(rateOf(function, below), least));
      if (at(isStuck, start).isTrue()) {
        throw sliding(simulation.startTime());
      }
    }
  }

  private RuntimeException sliding(IExpr start) {
    return FlatModel.unsupported("a state of " + model.name
        + " stays between two branches of its rate from the time " + start
        + " on, where its sensitivities aren't known");
  }

  /** The known values at the start, with the numbers of the parameters. */
  private Map<IExpr, IExpr> startPoint() {
    Map<IExpr, IExpr> point = new HashMap<>(parameterValues);
    simulation.initialPoint()
        .forEach((v, value) -> point.put(model.valueOf(v), at(value, parameterValues)));
    algebraicStart.forEach((v, value) -> point.put(model.valueOf(v), value));
    point.put(time, simulation.startTime());
    return point;
  }

  /** The rates above or below the zero of a function. */
  private Map<Variable, IExpr> withRelations(Map<Variable, IExpr> f,
      Map<IExpr, Boolean> isTrueAbove, boolean isAbove) {
    Map<Variable, IExpr> result = new LinkedHashMap<>();
    f.forEach((v, rate) -> result.put(v,
        engine.evaluate(F.subst(rate, x -> isTrueAbove.containsKey(x)
            ? F.booleSymbol(isTrueAbove.get(x) == isAbove)
            : F.NIL))));
    return result;
  }

  private IExpr branchEvent(IExpr condition, IExpr function, Map<Variable, IExpr> before,
      Map<Variable, IExpr> after) {
    IASTAppendable actions = F.ListAlloc();
    for (int i = 0; i < parameters.size(); i++) {
      IExpr shift = eventTime(function, before, i);
      for (Variable state : before.keySet()) {
        IExpr change = engine.evaluate(F.Subtract(before.get(state), after.get(state)));
        if (!change.isZero()) {
          IExpr s = sensitivity(state, i);
          actions.append(F.Rule(s, F.Plus(s, F.Times(change, shift))));
        }
      }
    }
    // if the rates on both sides point to the zero, the state stays there
    IExpr rate = rateOf(function, after);
    IExpr least = leastRate(function);
    IExpr isStuck = engine.evaluate(condition.isAST(S.Greater)
        ? F.Less(rate, F.Negate(least))
        : F.Greater(rate, least));
    if (!isStuck.isFalse()) {
      actions.append(F.If(isStuck, F.CompoundExpression(
          F.binaryAST2(S.Sow, F.List(time, F.stringx(SLIDING)), eventTag),
          F.binaryAST2(S.Throw, S.Null, F.stringx("StopIntegration")))));
    }
    return F.binaryAST2(S.WhenEvent, engine.evaluate(condition), actions);
  }

  // --------------------------------------------------------------------- the first steps

  /**
   * The rates of the derivatives, which may have no finite value at the start although the model
   * can be simulated: the slope of <code>Sqrt(h)</code> isn't finite at <code>h = 0</code>. If it
   * is multiplied by a derivative which is zero at the start, the product becomes small there, and
   * the rate a little later is used for the first part of the time.
   */
  private IExpr finiteAtStart(IExpr rate, int parameter) {
    Map<IExpr, IExpr> start = startPoint();
    for (Variable variable : variables) {
      if (!solvedAlgebraic.get(parameter).containsKey(variable)) {
        IExpr initial = initialDerivative(variable, parameter);
        if (initial.isPresent()) {
          start.put(sensitivity(variable, parameter), at(initial, parameterValues));
        }
      }
    }
    IExpr value = engine.withQuietMode(() -> engine.evalN(at(rate, start)));
    boolean isFinite = value.isReal() ? Double.isFinite(value.evalf())
        : value.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true);
    if (isFinite) {
      return rate;
    }
    SimulationDataExpr first =
        LocalModel.shortSimulation(flat, settings, simulation, engine);
    double from = simulation.startTime().evalf();
    double part = FIRST_PART * (simulation.endTime().evalf() - from);
    double later = first == null ? Double.NaN : later(rate, start, first, from + part);
    double sooner = first == null ? Double.NaN : later(rate, start, first, from + part / 100);
    if (!Double.isFinite(later) || !(Math.abs(sooner) <= 2 * Math.abs(later) + 1.0e-9)) {
      throw FlatModel.unsupported("the rates of " + model.name + " have no finite slope for "
          + parameterNames.get(parameter) + " at the start");
    }
    return F.Piecewise(F.List(F.List(F.num(later), F.Less(time, F.num(from + part)))), rate);
  }

  /** The value of a rate a little after the start, with the derivatives at the start. */
  private double later(IExpr rate, Map<IExpr, IExpr> start, SimulationDataExpr first, double t) {
    Map<IExpr, IExpr> point = new HashMap<>(start);
    point.put(time, F.num(t));
    for (Variable variable : variables) {
      IExpr function = simulation.model().variables.containsKey(variable.name)
          ? first.value(F.stringx(variable.name), engine)
          : F.NIL;
      if (function.isPresent()) {
        point.put(model.valueOf(variable),
            engine.evaluate(F.unaryAST1(function, F.num(t))));
      }
    }
    IExpr value = engine.withQuietMode(() -> engine.evalN(at(rate, point)));
    return value.isReal() ? value.evalf() : Double.NaN;
  }

  // --------------------------------------------------------------- algebraic variables

  /**
   * Whether the equations of the algebraic variables can be replaced by their derivatives: no
   * event and no branch makes them jump.
   */
  private boolean isReducible() {
    return !algebraic.isEmpty() && !simulation.hasEvents()
        && rates().size() == states.size()
        && equations.stream()
            .allMatch(e -> movingRelations(Partial.branches(difference(e))).isEmpty());
  }

  private boolean isAlgebraic(Relation equation) {
    return states.stream()
        .allMatch(v -> difference(equation).isFree(simulation.derivative(model.valueOf(v))));
  }

  /**
   * Use the equations which are solved for the rates in the system. The algebraic variables are
   * integrated like states if their equations have derivatives: the linear equations of the
   * other derivatives depend on them.
   */
  private IASTAppendable withRates(IAST system) {
    List<IExpr> replaced = new ArrayList<>();
    simulation.equations().forEach(e -> replaced.add(F.Equal(e.lhs(), e.rhs())));
    IASTAppendable result = F.ListAlloc();
    system.forEach(e -> {
      if (!replaced.contains(e)) {
        result.append(e);
      }
    });
    IAST algebraicRates = algebraicStart.isEmpty() ? F.CEmptyList : algebraicRates();
    for (Relation equation : equations) {
      if (algebraicRates.isEmpty() || !isAlgebraic(equation)) {
        result.append(F.Equal(equation.lhs(), equation.rhs()));
      }
    }
    if (!algebraicRates.isEmpty()) {
      int i = 1;
      for (Map.Entry<Variable, IExpr> entry : algebraicStart.entrySet()) {
        Variable variable = entry.getKey();
        result.append(F.Equal(simulation.derivative(model.valueOf(variable)),
            algebraicRates.get(i++)));
        result.append(
            F.Equal(F.unaryAST1(variable.symbol, simulation.startTime()), entry.getValue()));
      }
    }
    return result;
  }

  /** The rates of the algebraic variables, an empty list if they aren't known. */
  private IAST algebraicRates() {
    List<IExpr> values = new ArrayList<>();
    algebraicStart.keySet().forEach(v -> values.add(model.valueOf(v)));
    Map<Variable, IExpr> f = rates();
    IASTAppendable matrix = F.ListAlloc();
    IASTAppendable vector = F.ListAlloc();
    for (Relation equation : equations) {
      if (isAlgebraic(equation)) {
        IExpr residual = difference(equation);
        IASTAppendable row = F.ListAlloc();
        partial.of(residual, values).forEach(row::append);
        matrix.append(row);
        IASTAppendable sum = F.PlusAlloc(8);
        sum.append(partial.of(residual, time));
        f.forEach((v, rate) -> sum.append(F.Times(partial.of(residual, model.valueOf(v)), rate)));
        vector.append(engine.evaluate(F.Negate(sum)));
      }
    }
    IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
    return solution.isList() && solution.argSize() == values.size() ? (IAST) solution
        : F.CEmptyList;
  }

  // ------------------------------------------------------------------------ the solution

  /**
   * Run the simulation. {@link F#NIL} if <code>NDSolve</code> found no solution.
   *
   * @param stored the variables whose functions are stored
   */
  @AllowNIL
  IExpr run(@AllowNIL IExpr stored) {
    List<Variable> selected = simulation.selected(stored);
    List<ISymbol> symbols = new ArrayList<>();
    IASTAppendable moreDiscrete = F.ListAlloc();
    IAST system = F.CEmptyList;
    if (!simulation.isStatic()) {
      boolean hasEvents = simulation.hasEvents();
      IASTAppendable all = withRates(simulation.system(symbols, eventTag, this::jumps));
      branchEvents(all);
      List<ISymbol> added = new ArrayList<>();
      for (int i = 0; i < parameters.size(); i++) {
        if (!isSolved) {
          for (Relation equation : equations) {
            IExpr rate = total(equation.rhs(), i);
            all.append(F.Equal(total(equation.lhs(), i),
                rates.containsKey(equation.lhs()) ? finiteAtStart(rate, i) : rate));
          }
        } else {
          int number = i;
          solvedRates.get(i).forEach((v, rate) -> all
              .append(F.Equal(simulation.derivative(sensitivity(v, number)),
                  finiteAtStart(rate, number))));
        }
        initialValues(all, i);
        for (Variable variable : variables) {
          if (!solvedAlgebraic.get(i).containsKey(variable)) {
            added.add(sensitivities.get(i).get(variable));
          }
        }
        for (Variable variable : discrete) {
          moreDiscrete.append(sensitivities.get(i).get(variable));
        }
        if (hasEvents) {
          added.add(eventTimes.get(i));
          moreDiscrete.append(eventTimes.get(i));
          all.append(F.Equal(F.unaryAST1(eventTimes.get(i), simulation.startTime()), F.C0));
        }
      }
      rateVariables.keySet().forEach(v -> added.add(v.symbol));
      // the last function has to be one of the model
      symbols.addAll(0, added);
      system = (IAST) F.subst(all,
          x -> x.isSymbol() && parameterValues.containsKey(x) ? parameterValues.get(x) : F.NIL);
    }
    Simulation.Solution solution = simulation.solve(system, symbols, eventTag, moreDiscrete);
    if (solution == null) {
      return F.NIL;
    }
    if (solution.marks().contains(SLIDING)) {
      throw sliding(solution.interval().arg2());
    }
    solution.functions().putAll(parameterValues);
    IASTAppendable rules = F.ListAlloc();
    for (Variable variable : selected) {
      if (variable.isBoolean() || variable.isInteger()) {
        continue;
      }
      for (int i = 0; i < parameters.size(); i++) {
        IExpr derivative = withDependencies(simulation.definition(variable), i);
        rules.append(
            F.Rule(F.List(F.stringx(variable.name), F.stringx(parameterNames.get(i))),
                simulation.function(derivative, solution.functions())));
      }
    }
    return simulation.data(selected, solution, rules);
  }

  private void initialValues(IASTAppendable equations, int parameter) {
    IExpr start = simulation.startTime();
    for (Variable variable : variables) {
      IExpr derivative = initialDerivative(variable, parameter);
      if (derivative.isPresent()) {
        equations.append(F.Equal(
            F.unaryAST1(sensitivities.get(parameter).get(variable), start), derivative));
      }
    }
  }

  /** The derivative of an initial value, {@link F#NIL} if the variable has none. */
  @AllowNIL
  private IExpr initialDerivative(Variable variable, int parameter) {
    IExpr initial = simulation.initialPoint().get(variable);
    if (initial == null) {
      return F.NIL;
    }
    IExpr derivative = openInitial.get(parameter).get(variable);
    return derivative != null ? derivative : partial.of(initial, parameters.get(parameter));
  }
}
