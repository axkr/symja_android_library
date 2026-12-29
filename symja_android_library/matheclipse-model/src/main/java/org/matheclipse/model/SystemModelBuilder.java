package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;

/**
 * Creates a {@link SystemModel} from differential and algebraic equations.
 *
 * <ul>
 * <li>Functions of the independent variable, <code>x(t)</code>, are the variables; all other
 * symbols are parameters.
 * <li>A derivative of higher order is reduced to the first order by a new variable for each lower
 * derivative: <code>x''(t)</code> is <code>der(x_der)</code> with <code>x_der = der(x)</code>.
 * <li><code>x(0)==a</code> becomes the attributes <code>start=a, fixed=true</code> of a state.
 * For a variable without a derivative it is only a guess, <code>start=a</code>, because its value
 * is determined by the equations. Any other equation at the start is an initial equation.
 * <li><code>WhenEvent(cond, action)</code> becomes a <code>when</code> equation. The right-hand
 * sides of an action see the values immediately before the event.
 * </ul>
 *
 * <p>
 * Input which can't be translated throws an {@link ArgumentTypeException}.
 */
public final class SystemModelBuilder {

  private static final Pattern MODEL_NAME =
      Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

  private final String name;
  private final IExpr time;

  private final List<IAST> equations = new ArrayList<>();
  private final List<IAST> initialEquations = new ArrayList<>();
  private final List<IAST> whenEvents = new ArrayList<>();

  /** The highest order of a derivative of each variable, in the order of their appearance. */
  private final Map<IExpr, Integer> variableOrder = new LinkedHashMap<>();
  private final Set<IExpr> parameters = new LinkedHashSet<>();

  private final Map<IExpr, IExpr> parameterValues = new LinkedHashMap<>();
  private final Map<StartValue, IExpr> initialValues = new LinkedHashMap<>();
  private final Map<IExpr, String> types = new LinkedHashMap<>();
  private final Set<IExpr> discreteVariables = new LinkedHashSet<>();
  private final Map<String, IExpr> simulationSettings = new LinkedHashMap<>();

  /** The value at the start of the derivative of this order, <code>0</code> for the variable. */
  private record StartValue(IExpr variable, int order) {
  }

  private final ModelicaNames names = new ModelicaNames();

  /** The names of the variables which stand for the lower derivatives of a variable. */
  private final Map<IExpr, List<String>> derivativeNames = new HashMap<>();

  /** The argument of the variables in the initial equations, <code>null</code> without any. */
  private IExpr startTime;

  /**
   * @param name the full name of the model
   * @param equations a list or a conjunction of equations and <code>WhenEvent</code> expressions,
   *        or a single one of them
   * @param time the independent variable
   */
  public SystemModelBuilder(String name, IExpr equations, IExpr time) {
    this.name = checkModelName(name);
    if (!ModelicaNames.isName(time)) {
      throw new ArgumentTypeException("not a variable: " + time);
    }
    this.time = time;
    addEquations(equations);
  }

  /** The full name of a model, no part of which may be a keyword. */
  static String checkModelName(String name) {
    for (String part : checkName(name).split("\\.")) {
      if (ModelicaNames.isReserved(part)) {
        throw new ArgumentTypeException("not a valid model name: " + name);
      }
    }
    return name;
  }

  static String checkName(String name) {
    if (!MODEL_NAME.matcher(name).matches()) {
      throw new ArgumentTypeException("not a valid model name: " + name);
    }
    return name;
  }

  /** Set the values of parameters, given as a list or association of rules. */
  public SystemModelBuilder parameterValues(IExpr rules) {
    forEachRule(rules, (p, value) -> parameterValues.put(undifferentiated(p), value));
    return this;
  }

  /**
   * Set the start values of variables, given as a list or association of rules. Unlike an equation
   * at the start, such a value is only a default which a simulation can replace. The start value of
   * a lower derivative of a state is given for <code>x'(t)</code>.
   */
  public SystemModelBuilder initialValues(IExpr rules) {
    forEachRule(rules, (v, value) -> initialValues.put(new StartValue(variable(v),
        Math.max(ModelicaExpressionWriter.derivativeOrder(v), 0)), value));
    return this;
  }

  /**
   * Set the types of variables and parameters, given as a list of <code>Element(var, type)</code>
   * where <code>type</code> is one of the domains <code>Reals, Integers, Booleans</code> or the
   * name of a Modelica type.
   */
  public SystemModelBuilder types(IExpr specification) {
    for (IExpr element : asList(specification)) {
      if (!element.isAST(S.Element, 3)) {
        throw new ArgumentTypeException("not a type specification: " + element);
      }
      String type = typeName(element.second());
      IExpr first = element.first();
      IAST elements = first.isAST(S.Alternatives) ? (IAST) first : asList(first);
      for (IExpr v : elements) {
        types.put(undifferentiated(v), type);
      }
    }
    return this;
  }

  /** Declare that these variables change only at events. */
  public SystemModelBuilder discreteVariables(IExpr variables) {
    for (IExpr v : asList(variables)) {
      discreteVariables.add(undifferentiated(v));
    }
    return this;
  }

  /**
   * Set the settings <code>"StartTime", "StopTime", "Tolerance", "StepSize"</code> and
   * <code>"InterpolationPoints"</code> of a simulation, given as a list or association of rules.
   */
  public SystemModelBuilder simulationSettings(IExpr rules) {
    simulationSettings.putAll(settings(rules));
    return this;
  }

  public SystemModel build() {
    collectVariables();
    collectParameters();
    inferTypes();
    checkStates();

    variableOrder.keySet().forEach(names::of);
    parameters.forEach(names::of);
    List<Equation> dynamic = new ArrayList<>();
    variableOrder.forEach((v, order) -> {
      List<String> lower = new ArrayList<>();
      String previous = names.of(v);
      for (int k = 1; k < order; k++) {
        String next = names.unique(names.of(v) + "_der" + (k == 1 ? "" : k));
        dynamic.add(new Equation("der(" + previous + ")", next));
        lower.add(next);
        previous = next;
      }
      derivativeNames.put(v, lower);
    });

    ModelicaExpressionWriter writer = writer(time);
    for (IAST equation : equations) {
      dynamic.add(equation(writer, equation));
    }
    Map<String, Map<String, String>> attributes = new HashMap<>();
    List<Equation> initial = new ArrayList<>();
    initialValues.forEach((v, value) -> attributes(attributes,
        variableText(v.variable(), v.order(), false)).put("start", writer.write(value)));
    initialEquations.forEach(e -> initialEquation(e, attributes, initial));
    List<Event> events = events();

    List<Declaration> parameterDeclarations = new ArrayList<>();
    for (IExpr p : parameters) {
      IExpr value = parameterValues.get(p);
      parameterDeclarations.add(new Declaration("parameter", types.getOrDefault(p, "Real"),
          names.of(p), Map.of(),
          value == null ? null : writer.write(value)));
    }
    List<Declaration> variableDeclarations = new ArrayList<>();
    variableOrder.forEach((v, order) -> {
      String variableName = names.of(v);
      variableDeclarations.add(new Declaration(discreteVariables.contains(v) ? "discrete" : "",
          types.getOrDefault(v, "Real"), variableName, attributes(attributes, variableName),
          null));
      for (String lower : derivativeNames.get(v)) {
        variableDeclarations
            .add(new Declaration("", "Real", lower, attributes(attributes, lower), null));
      }
    });
    SystemModel.Parts model = new SystemModel.Parts(name);
    model.parameters.addAll(parameterDeclarations);
    model.variables.addAll(variableDeclarations);
    model.initialEquations.addAll(initial);
    model.equations.addAll(dynamic);
    model.events.addAll(events);
    model.experiment.putAll(experiment());
    return model.build();
  }

  // ------------------------------------------------------------------------ reading the input

  private void addEquations(IExpr expr) {
    if (expr.isList() || expr.isAnd()) {
      ((IAST) expr).forEach(this::addEquations);
    } else if (expr.isAST(S.WhenEvent, 3)) {
      whenEvents.add((IAST) expr);
    } else if (expr.isAST(S.Equal) && expr.argSize() >= 2) {
      IAST equal = (IAST) expr;
      for (int i = 1; i < equal.argSize(); i++) {
        equations.add(F.Equal(equal.get(i), equal.get(i + 1)));
      }
    } else if (!expr.isTrue()) {
      throw new ArgumentTypeException("not an equation: " + expr);
    }
  }

  /** Find the variables, and separate the equations which hold only at the start. */
  private void collectVariables() {
    equations.forEach(this::collectVariables);
    whenEvents.forEach(this::collectVariables);
    for (IAST event : whenEvents) {
      for (IExpr action : actions(event.arg2())) {
        if (action.isRuleAST()) {
          // an action may set a variable by its name alone, a->a+1
          variableOrder.putIfAbsent(variable(action.first()), 0);
        }
      }
    }
    discreteVariables.forEach(v -> variableOrder.putIfAbsent(v, 0));
    for (IAST equation : List.copyOf(equations)) {
      Set<IExpr> instants = new LinkedHashSet<>();
      collectInstants(equation, instants);
      if (instants.isEmpty()) {
        continue;
      }
      if (startTime == null) {
        startTime = instants.iterator().next();
      }
      if (instants.size() > 1 || !instants.contains(startTime) || !equation.isFree(time)) {
        throw new ArgumentTypeException("not an equation at the start time: " + equation);
      }
      equations.remove(equation);
      initialEquations.add(equation);
    }
  }

  private void collectVariables(IExpr expr) {
    int order = ModelicaExpressionWriter.derivativeOrder(expr);
    if (order >= 0 && expr.first().equals(time)) {
      variableOrder.merge(ModelicaExpressionWriter.variableOf(expr), order, Math::max);
    } else if (expr.isAST()) {
      ((IAST) expr).forEach(this::collectVariables);
    }
  }

  /** Collect the arguments other than the independent variable which a variable is used with. */
  private void collectInstants(IExpr expr, Set<IExpr> instants) {
    if (ModelicaExpressionWriter.derivativeOrder(expr) >= 0) {
      if (variableOrder.containsKey(ModelicaExpressionWriter.variableOf(expr))
          && expr.first().isFree(time)) {
        instants.add(expr.first());
      }
    } else if (expr.isAST()) {
      ((IAST) expr).forEach(x -> collectInstants(x, instants));
    }
  }

  private void collectParameters() {
    equations.forEach(this::collectParameters);
    whenEvents.forEach(this::collectParameters);
    initialEquations.forEach(this::collectParameters);
    initialValues.values().forEach(this::collectParameters);
    parameterValues.forEach((p, value) -> {
      if (variableOrder.containsKey(p)) {
        throw new ArgumentTypeException("not a parameter: " + p);
      }
      parameters.add(p);
      collectParameters(value);
    });
    types.keySet().forEach(this::collectParameters);
    initialValues.keySet().forEach(v -> {
      Integer maximum = variableOrder.get(v.variable());
      if (maximum == null) {
        throw new ArgumentTypeException("not a variable of the model: " + v.variable());
      }
      if (v.order() > 0 && v.order() >= maximum) {
        throw new ArgumentTypeException("the equations determine the derivative of order "
            + v.order() + ", it has no start value: " + v.variable());
      }
    });
  }

  private void collectParameters(IExpr expr) {
    if (ModelicaNames.isName(expr)) {
      if (!expr.equals(time) && !variableOrder.containsKey(expr)) {
        parameters.add(expr);
      }
    } else if (expr.isAST() && ModelicaExpressionWriter.derivativeOrder(expr) < 0) {
      ((IAST) expr).forEach(this::collectParameters);
    }
  }

  /** A variable without a given type which gets truth values is a Boolean one. */
  private void inferTypes() {
    Map<IExpr, List<IExpr>> values = new LinkedHashMap<>();
    initialValues.forEach((v, value) -> {
      if (v.order() == 0) {
        values.computeIfAbsent(v.variable(), k -> new ArrayList<>()).add(value);
      }
    });
    equations.forEach(e -> addValues(e, values));
    initialEquations.forEach(e -> addValues(e, values));
    whenEvents.forEach(event -> actions(event.arg2()).forEach(action -> {
      if (action.isRuleAST()) {
        values.computeIfAbsent(variable(action.first()), k -> new ArrayList<>())
            .add(action.second());
      }
    }));
    parameterValues.forEach((p, value) -> values.put(p, List.of(value)));
    values.keySet().removeAll(types.keySet());
    boolean isChanged = true;
    while (isChanged) {
      isChanged = false;
      for (Map.Entry<IExpr, List<IExpr>> entry : values.entrySet()) {
        if (!types.containsKey(entry.getKey())
            && entry.getValue().stream().anyMatch(this::isTruthValue)) {
          if (entry.getValue().stream().anyMatch(IExpr::isReal)) {
            throw new ArgumentTypeException(
                "the values are numbers and truth values: " + entry.getKey());
          }
          types.put(entry.getKey(), "Boolean");
          isChanged = true;
        }
      }
    }
  }

  /** Collect the expression which an equation gives for a variable. */
  private void addValues(IAST equation, Map<IExpr, List<IExpr>> values) {
    for (int i = 1; i <= 2; i++) {
      IExpr side = equation.get(i);
      if (ModelicaExpressionWriter.derivativeOrder(side) == 0
          && variableOrder.containsKey(side.head())) {
        values.computeIfAbsent(side.head(), k -> new ArrayList<>()).add(equation.get(3 - i));
      }
    }
  }

  private boolean isTruthValue(IExpr expr) {
    IExpr v = ModelicaExpressionWriter.derivativeOrder(expr) == 0 ? expr.head() : expr;
    return "Boolean".equals(types.get(v)) || FlatModel.isTruthValue(expr);
  }

  /** Find the variables which change only at events; they have no derivative. */
  private void checkStates() {
    for (IAST event : whenEvents) {
      for (IExpr action : actions(event.arg2())) {
        if (action.isRuleAST()) {
          IExpr v = variable(action.first());
          if (variableOrder.get(v) == 0) {
            discreteVariables.add(v);
          }
        }
      }
    }
    types.forEach((v, type) -> {
      if (type.equals("Integer") || type.equals("Boolean")) {
        if (variableOrder.getOrDefault(v, 0) > 0) {
          throw new ArgumentTypeException("a state has to be a real variable: " + v);
        }
      }
    });
    for (IExpr v : discreteVariables) {
      if (variableOrder.get(v) > 0) {
        throw new ArgumentTypeException("a discrete variable has no derivative: " + v);
      }
    }
  }

  private IExpr variable(IExpr expr) {
    IExpr v = ModelicaExpressionWriter.derivativeOrder(expr) == 0
        && expr.first().equals(time) ? expr.head() : expr;
    if (ModelicaExpressionWriter.derivativeOrder(expr) > 0 && expr.first().equals(time)) {
      v = ModelicaExpressionWriter.variableOf(expr);
    }
    if (!ModelicaNames.isName(v) || v.equals(time)) {
      throw new ArgumentTypeException("not a variable or parameter: " + expr);
    }
    return v;
  }

  /** The variable or parameter itself; its derivative has no value, type or kind of its own. */
  private IExpr undifferentiated(IExpr expr) {
    if (ModelicaExpressionWriter.derivativeOrder(expr) > 0) {
      throw new ArgumentTypeException("not a variable or parameter: " + expr);
    }
    return variable(expr);
  }

  // ------------------------------------------------------------------- writing the equations

  /**
   * @param instant the argument of the variables
   */
  private ModelicaExpressionWriter writer(IExpr instant) {
    return writer(instant, (v, order) -> variableText(v, order, false));
  }

  /**
   * @param instant the argument of the variables
   * @param text gives the Modelica form of a variable or of its derivative
   */
  private ModelicaExpressionWriter writer(IExpr instant,
      BiFunction<IExpr, Integer, String> text) {
    return new ModelicaExpressionWriter(time, instant, (v, order) -> {
      Integer maximum = variableOrder.get(v);
      if (maximum == null) {
        return order == 0 && parameters.contains(v) ? names.of(v) : null;
      }
      return text.apply(v, order);
    });
  }

  private String variableText(IExpr v, int order, boolean before) {
    int maximum = variableOrder.get(v);
    if (order > maximum) {
      return null;
    }
    List<String> lower = derivativeNames.get(v);
    if (order > 0 && order == maximum) {
      return "der(" + (order == 1 ? names.of(v) : lower.get(order - 2)) + ")";
    }
    String text = order == 0 ? names.of(v) : lower.get(order - 1);
    return before ? "pre(" + text + ")" : text;
  }

  private static Equation equation(ModelicaExpressionWriter writer, IAST equation) {
    return new Equation(writer.write(equation.arg1(), ModelicaExpressionWriter.OR),
        writer.write(equation.arg2()));
  }

  private static Map<String, String> attributes(Map<String, Map<String, String>> attributes,
      String variableName) {
    return attributes.computeIfAbsent(variableName, k -> new LinkedHashMap<>());
  }

  private void initialEquation(IAST equation, Map<String, Map<String, String>> attributes,
      List<Equation> initial) {
    ModelicaExpressionWriter writer = writer(startTime);
    IExpr lhs = equation.arg1();
    IExpr rhs = equation.arg2();
    if (!isStartValue(lhs, rhs)) {
      IExpr swap = lhs;
      lhs = rhs;
      rhs = swap;
    }
    if (isStartValue(lhs, rhs)) {
      IExpr v = ModelicaExpressionWriter.variableOf(lhs);
      int order = ModelicaExpressionWriter.derivativeOrder(lhs);
      int maximum = variableOrder.get(v);
      if (order == 0 || order < maximum) {
        Map<String, String> modifiers = attributes(attributes, variableText(v, order, false));
        modifiers.put("start", writer.write(rhs));
        if (maximum > 0 || discreteVariables.contains(v)) {
          modifiers.put("fixed", "true");
        }
        return;
      }
    }
    initial.add(equation(writer, equation));
  }

  /** Whether <code>lhs</code> is a variable at the start and <code>rhs</code> its value. */
  private boolean isStartValue(IExpr lhs, IExpr rhs) {
    if (ModelicaExpressionWriter.derivativeOrder(lhs) < 0) {
      return false;
    }
    Set<IExpr> instants = new LinkedHashSet<>();
    collectInstants(rhs, instants);
    return instants.isEmpty();
  }

  // ---------------------------------------------------------------------------------- events

  /**
   * An event before it is written.
   *
   * @param text the condition in Modelica
   * @param instant the only time of the event, <code>null</code> if it isn't given by a time
   * @param period the time between the events, <code>null</code> if they don't repeat
   * @param position the position in the list of the events
   * @param used the variables in the condition
   */
  private record Trigger(String text, IExpr instant, IExpr period, List<IExpr> actions,
      int position, Set<IExpr> used) {
    Trigger withActions(List<IExpr> other) {
      return new Trigger(text, instant, period, other, position, used);
    }
  }

  /** An event with the names of the variables it sets. */
  private record Assigned(Trigger trigger, Branch branch, Set<String> targets) {
  }

  /** The interval of a sample which happens only once. */
  private static final String ONCE = "1E60";

  /** The most periodic events which set the same variable. */
  private static final int MAX_PERIODIC = 4;

  /**
   * The <code>when</code> equations. A variable may be set in only one of them, so that events
   * which set the same variable become the branches of one <code>when</code> equation. Only one
   * branch runs at a time: events which can happen at the same time get a branch for all of them.
   */
  private List<Event> events() {
    List<List<Assigned>> groups = new ArrayList<>();
    for (int i = 0; i < whenEvents.size(); i++) {
      Assigned event =
          event(trigger(whenEvents.get(i), i), (v, order) -> variableText(v, order, true));
      List<Assigned> group = new ArrayList<>();
      // the groups are in the order of the input, the new event is the last one
      groups.removeIf(other -> {
        boolean shared = other.stream()
            .anyMatch(o -> !Collections.disjoint(o.targets(), event.targets()));
        if (shared) {
          group.addAll(other);
        }
        return shared;
      });
      group.add(event);
      groups.add(group);
    }
    EventValues values = new EventValues(groups.stream().map(group -> {
      List<Trigger> triggers = group.stream().map(Assigned::trigger).toList();
      return triggers.size() == 1 ? triggers : withSimultaneous(triggers);
    }).toList());
    List<Event> events = new ArrayList<>();
    for (List<Trigger> triggers : values.groups) {
      List<Assigned> group = triggers.stream().map(values::event).toList();
      Set<String> discrete = new LinkedHashSet<>();
      group.forEach(e -> e.branch().assignments().forEach(a -> discrete.add(a.lhs())));
      List<Branch> branches = new ArrayList<>();
      for (Assigned event : group) {
        List<Equation> assignments = new ArrayList<>(event.branch().assignments());
        Set<String> missing = new LinkedHashSet<>(discrete);
        assignments.forEach(a -> missing.remove(a.lhs()));
        missing.forEach(v -> assignments.add(new Equation(v, "pre(" + v + ")")));
        branches.add(
            new Branch(event.branch().condition(), assignments, event.branch().reinits(),
                event.branch().terminate()));
      }
      events.add(new Event(branches));
    }
    return events;
  }

  /**
   * Which value a variable has in the action of an event. An event may happen because another one
   * changes its condition, or at the same time as one before it in the list: its action starts from
   * the values which the other event sets. In a <code>when</code> equation this is <code>x</code>,
   * and <code>pre(x)</code> is the value before all events at this time. A variable which the event
   * itself sets needs <code>pre(x)</code>.
   */
  private final class EventValues {
    final List<List<Trigger>> groups;

    /** The discrete variables on which each algebraic variable depends. */
    private final Map<IExpr, Set<IExpr>> sources = new HashMap<>();

    /** The discrete variables which the events of each group set. */
    private final List<Set<IExpr>> targets = new ArrayList<>();

    /** The groups whose new values each group uses. */
    private final List<Set<Integer>> needs = new ArrayList<>();

    private final Map<Trigger, Assigned> written = new IdentityHashMap<>();
    private final Set<Trigger> open = Collections.newSetFromMap(new IdentityHashMap<>());

    EventValues(List<List<Trigger>> groups) {
      this.groups = groups;
      for (List<Trigger> group : groups) {
        Set<IExpr> set = new HashSet<>();
        group.forEach(trigger -> trigger.actions().stream().filter(IExpr::isRuleAST)
            .map(action -> variable(action.first())).filter(discreteVariables::contains)
            .forEach(set::add));
        targets.add(set);
      }
      for (List<Trigger> group : groups) {
        Set<Integer> needed = new HashSet<>();
        group.forEach(trigger -> trigger.used().forEach(v -> needed.addAll(settersOf(v))));
        needs.add(needed);
      }
    }

    /** The discrete variables which determine a variable; none for a state. */
    private Set<IExpr> sourcesOf(IExpr v) {
      if (discreteVariables.contains(v)) {
        return Set.of(v);
      }
      if (variableOrder.get(v) > 0) {
        return Set.of();
      }
      return sources.computeIfAbsent(v, x -> {
        Set<IExpr> found = new HashSet<>();
        Set<IExpr> algebraic = new HashSet<>(Set.of(x));
        List<IExpr> next = new ArrayList<>(algebraic);
        for (int i = 0; i < next.size(); i++) {
          for (IAST equation : equations) {
            Set<IExpr> variables = variablesIn(equation);
            // a differential equation determines the derivative
            if (variables.contains(next.get(i)) && equation.isFree(this::isRate, false)) {
              for (IExpr other : variables) {
                if (discreteVariables.contains(other)) {
                  found.add(other);
                } else if (variableOrder.get(other) == 0 && algebraic.add(other)) {
                  next.add(other);
                }
              }
            }
          }
        }
        return found;
      });
    }

    private boolean isRate(IExpr expr) {
      return ModelicaExpressionWriter.derivativeOrder(expr) > 0;
    }

    private Set<Integer> settersOf(IExpr v) {
      Set<IExpr> determining = sourcesOf(v);
      Set<Integer> result = new HashSet<>();
      for (int i = 0; i < targets.size(); i++) {
        if (!Collections.disjoint(targets.get(i), determining)) {
          result.add(i);
        }
      }
      return result;
    }

    /** The groups which a group needs directly or through other ones. */
    private Set<Integer> allNeeds(int group) {
      Set<Integer> found = new LinkedHashSet<>(needs.get(group));
      List<Integer> next = new ArrayList<>(found);
      for (int i = 0; i < next.size(); i++) {
        for (int k : needs.get(next.get(i))) {
          if (found.add(k)) {
            next.add(k);
          }
        }
      }
      return found;
    }

    /** The event with the Modelica form of its action. */
    Assigned event(Trigger trigger) {
      Assigned result = written.get(trigger);
      if (result == null) {
        int group = IntStream.range(0, groups.size())
            .filter(i -> groups.get(i).stream().anyMatch(t -> t == trigger)).findFirst()
            .getAsInt();
        // what sets off this event happens before its action
        Set<Integer> causes = allNeeds(group);
        open.add(trigger);
        Map<String, String> resets = resetsWith(trigger);
        result = SystemModelBuilder.this.event(trigger, (v, order) -> {
          String reset = resets.get(variableText(v, order, false));
          return reset != null ? "(" + reset + ")"
              : variableText(v, order, !isNewValue(v, trigger, group, causes));
        });
        open.remove(trigger);
        written.put(trigger, result);
      }
      return result;
    }

    private boolean isNewValue(IExpr v, Trigger trigger, int group, Set<Integer> causes) {
      Set<Integer> setters = settersOf(v);
      if (setters.isEmpty() || setters.contains(group)
          || setters.stream().noneMatch(i -> causes.contains(i)
              || groups.get(i).stream().anyMatch(t -> t.position() < trigger.position()))) {
        return false;
      }
      for (int i : setters) {
        if (!needs.get(group).contains(i) && allNeeds(i).contains(group)) {
          // two events can't both start from the values which the other one sets
          return false;
        }
      }
      needs.get(group).addAll(setters);
      return true;
    }

    /**
     * The new values of the states which are reset whenever this event happens: its condition
     * depends only on variables which a single other event sets. A <code>reinit</code> takes effect
     * after all events, so <code>x</code> doesn't have this value yet.
     */
    private Map<String, String> resetsWith(Trigger trigger) {
      if (trigger.used().isEmpty() || !discreteVariables.containsAll(trigger.used())) {
        return Map.of();
      }
      Set<Integer> setters = new HashSet<>();
      trigger.used().forEach(v -> setters.addAll(settersOf(v)));
      if (setters.size() != 1) {
        return Map.of();
      }
      List<Trigger> cause = groups.get(setters.iterator().next());
      if (cause.size() != 1 || open.contains(cause.get(0))) {
        return Map.of();
      }
      Map<String, String> result = new HashMap<>();
      event(cause.get(0)).branch().reinits().forEach(e -> result.put(e.lhs(), e.rhs()));
      return result;
    }
  }

  private Set<IExpr> variablesIn(IExpr expr) {
    Set<IExpr> result = new LinkedHashSet<>();
    variableOrder.keySet().forEach(v -> {
      if (!expr.isFree(x -> x.equals(v), true)) {
        result.add(v);
      }
    });
    return result;
  }

  private Trigger trigger(IAST whenEvent, int position) {
    IExpr condition = whenEvent.arg1();
    IExpr instant = null;
    IExpr period = null;
    if (condition.isAST(S.Equal, 3) && condition.first().isAST(S.Mod, 3)) {
      period = condition.first().second();
    } else if (condition.isAST(S.Equal, 3) || condition.isAST(S.GreaterEqual, 3)
        || condition.isAST(S.Greater, 3)) {
      instant = condition.first().equals(time) && !hasVariable(condition.second())
          ? condition.second()
          : null;
    } else if (condition.isAST(S.LessEqual, 3) || condition.isAST(S.Less, 3)) {
      instant = condition.second().equals(time) && !hasVariable(condition.first())
          ? condition.first()
          : null;
    }
    return new Trigger(condition(condition), instant, period, actions(whenEvent.arg2()), position,
        variablesIn(condition));
  }

  /**
   * The branches for events which set the same variable, with additional ones for the times at which
   * more than one of them happens. Events with the same condition, periodic events and events at a
   * given time are considered. That two other conditions become true at the same time isn't known
   * here.
   */
  private List<Trigger> withSimultaneous(List<Trigger> events) {
    List<Trigger> different = new ArrayList<>();
    for (Trigger event : events) {
      int same = -1;
      for (int i = 0; i < different.size() && same < 0; i++) {
        if (isSame(different.get(i), event)) {
          same = i;
        }
      }
      if (same < 0) {
        different.add(event);
      } else {
        Trigger first = different.get(same);
        different.set(same, first.withActions(oneAfterTheOther(first.actions(), event.actions())));
      }
    }
    List<Trigger> periodic = different.stream().filter(e -> e.period() != null).toList();
    if (periodic.size() > MAX_PERIODIC) {
      throw new ArgumentTypeException(
          "more than " + MAX_PERIODIC + " periodic events set the same variable");
    }
    List<Trigger> result = new ArrayList<>();
    for (Trigger event : different) {
      if (event.instant() != null) {
        List<IExpr> actions = null;
        boolean isPeriodic = false;
        for (Trigger other : different) {
          boolean isSimultaneous =
              other.period() != null && isMultiple(event.instant(), other.period());
          isPeriodic |= isSimultaneous;
          if (other == event || isSimultaneous) {
            actions = actions == null ? other.actions()
                : oneAfterTheOther(actions, other.actions());
          }
        }
        // a simulator finds time >= a a little later than a sample, the times of two samples are
        // the same
        String text = isPeriodic
            ? "sample(" + writer(time).write(event.instant()) + ", " + ONCE + ")"
            : event.text();
        result.add(new Trigger(text, event.instant(), null, actions, event.position(), event.used()));
      }
    }
    for (int size = periodic.size(); size >= 2; size--) {
      for (int choice = 1; choice < 1 << periodic.size(); choice++) {
        if (Integer.bitCount(choice) == size) {
          Trigger all = null;
          for (int i = 0; i < periodic.size(); i++) {
            if ((choice >> i & 1) != 0) {
              Trigger next = periodic.get(i);
              all = all == null ? next
                  : new Trigger(all.text() + " and " + next.text(), null, next.period(),
                      oneAfterTheOther(all.actions(), next.actions()), all.position(),
                      all.used());
            }
          }
          result.add(all);
        }
      }
    }
    different.stream().filter(e -> e.instant() == null).forEach(result::add);
    return result;
  }

  private boolean isSame(Trigger a, Trigger b) {
    return a.text().equals(b.text()) || isSameNumber(a.instant(), b.instant())
        || isSameNumber(a.period(), b.period());
  }

  private boolean isSameNumber(IExpr a, IExpr b) {
    if (a == null || b == null) {
      return false;
    }
    double x = value(a);
    double y = value(b);
    return Math.abs(x - y) <= SAME * Math.abs(x) && isFixed(a, b);
  }

  /** Whether a periodic event happens at the time <code>instant</code>. */
  private boolean isMultiple(IExpr instant, IExpr period) {
    double time = value(instant);
    double k = time / value(period);
    return time > value(start()) && Math.abs(k - Math.rint(k)) <= SAME * Math.max(1.0, Math.abs(k))
        && isFixed(instant, period);
  }

  /** The relative difference of two numbers which are the same. */
  private static final double SAME = 1.0e-9;

  /**
   * Whether the times of two events which happen at the same time are numbers.
   *
   * @throws ArgumentTypeException if they are the same only for the given values of the parameters
   */
  private boolean isFixed(IExpr a, IExpr b) {
    if (a.isNumericFunction(true) && b.isNumericFunction(true)) {
      return true;
    }
    throw new ArgumentTypeException("no Modelica form of events which set the same variable at the "
        + "same time only for these values of the parameters: " + a + " and " + b);
  }

  /** The number for the given values of the parameters, or {@link Double#NaN}. */
  private double value(IExpr expr) {
    IExpr result = expr;
    for (int i = 0; i <= parameterValues.size() && !result.isFree(parameterValues::containsKey,
        false); i++) {
      result = F.subst(result, x -> parameterValues.getOrDefault(x, F.NIL));
    }
    return result.isNumericFunction(true) ? result.evalfNaN() : Double.NaN;
  }

  /** One action for two: the second one starts from the values which the first one sets. */
  private List<IExpr> oneAfterTheOther(List<IExpr> first, List<IExpr> second) {
    Map<StartValue, IExpr> values = new HashMap<>();
    for (IExpr action : first) {
      if (action.isRuleAST()) {
        values.put(target(action.first()), action.second());
      }
    }
    List<IExpr> result = new ArrayList<>();
    Set<StartValue> changed = new LinkedHashSet<>();
    for (IExpr action : second) {
      if (action.isRuleAST()) {
        changed.add(target(action.first()));
        result.add(F.Rule(action.first(), F.subst(action.second(), x -> {
          boolean isReference = ModelicaExpressionWriter.derivativeOrder(x) >= 0
              && x.first().equals(time);
          return isReference || ModelicaNames.isName(x) ? values.getOrDefault(target(x), x)
              : F.NIL;
        })));
      } else {
        result.add(action);
      }
    }
    for (int i = first.size() - 1; i >= 0; i--) {
      IExpr action = first.get(i);
      if (action.isRuleAST() ? !changed.contains(target(action.first()))
          : !result.contains(action)) {
        result.add(0, action);
      }
    }
    return result;
  }

  private StartValue target(IExpr reference) {
    int order = ModelicaExpressionWriter.derivativeOrder(reference);
    return order < 0 ? new StartValue(reference, 0)
        : new StartValue(ModelicaExpressionWriter.variableOf(reference), order);
  }

  /**
   * The denominator <code>n</code> of the positive number <code>x = m/n</code>, <code>0</code> if
   * none of the integers <code>m, n</code> is small.
   */
  static int denominator(double x) {
    boolean isSmall = x < 1.0;
    double quotient = isSmall ? 1.0 / x : x;
    for (int i = 1; i <= 10_000; i++) {
      double k = Math.rint(quotient * i);
      if (Math.abs(quotient * i - k) <= 1.0e-12 * k) {
        return isSmall ? k <= 1_000_000 ? (int) k : 0 : i;
      }
    }
    return 0;
  }

  /** @param text gives the Modelica form of a variable on the right side of an action */
  private Assigned event(Trigger trigger, BiFunction<IExpr, Integer, String> text) {
    ModelicaExpressionWriter values = writer(time, text);
    List<Equation> assignments = new ArrayList<>();
    List<Equation> reinits = new ArrayList<>();
    String terminate = null;
    Set<String> targets = new LinkedHashSet<>();
    for (IExpr action : trigger.actions()) {
      if (action.isString("StopIntegration")) {
        terminate = SystemModel.quote(action.toString());
        continue;
      }
      if (!action.isRuleAST()) {
        throw new ArgumentTypeException("no Modelica form of the action: " + action);
      }
      IExpr lhs = action.first();
      IExpr v = variable(lhs);
      int order = Math.max(ModelicaExpressionWriter.derivativeOrder(lhs), 0);
      boolean isDiscrete = discreteVariables.contains(v);
      if (!isDiscrete && order >= variableOrder.get(v)) {
        throw new ArgumentTypeException("not a state which an event can change: " + lhs);
      }
      String target = variableText(v, order, false);
      if (!targets.add(target)) {
        throw new ArgumentTypeException("set twice in one event: " + lhs);
      }
      String value = values.write(action.second());
      if (isDiscrete) {
        assignments.add(new Equation(target, value));
      } else {
        reinits.add(new Equation(target, value));
      }
    }
    return new Assigned(trigger, new Branch(trigger.text(), assignments, reinits, terminate),
        targets);
  }

  private static List<IExpr> actions(IExpr action) {
    List<IExpr> result = new ArrayList<>();
    if (action.isList() || action.isAST(S.CompoundExpression)) {
      for (IExpr part : (IAST) action) {
        if (!part.equals(S.Null)) {
          result.addAll(actions(part));
        }
      }
    } else {
      result.add(action);
    }
    return result;
  }

  /**
   * The condition of a <code>when</code> equation, which triggers when the condition becomes true.
   *
   * <p>
   * <code>t==a</code> triggers when the time reaches <code>a</code>, and
   * <code>Mod(t, p)==0</code> at the multiples of <code>p</code> after the start. Any other
   * equation is rejected. Modelica has no <code>==</code> for real numbers, and the pair of
   * relations <code>{f &gt;= g, f &lt;= g}</code> isn't the same event: a simulation stops slightly
   * behind the crossing, so that a state which bounces back crosses <code>g</code> a second time
   * and triggers again. The direction of the crossing has to be given, as in
   * <code>f &lt;= g</code>.
   */
  private String condition(IExpr condition) {
    ModelicaExpressionWriter writer = writer(time);
    if (condition.isAST(S.Equal, 3)) {
      IExpr f = condition.first();
      IExpr g = condition.second();
      if (f.isAST(S.Mod, 3) && f.first().equals(time) && g.isZero() && f.second().isFree(time)) {
        IExpr period = f.second();
        IExpr start = start();
        IExpr first = start.isZero() ? period
            : F.Times(period, F.Plus(F.C1, F.Floor(F.Divide(start, period))));
        return "sample(" + writer.write(first) + ", " + writer.write(period) + ")";
      }
      if (f.equals(time) && !hasVariable(g)) {
        return writer.write(F.GreaterEqual(f, g));
      }
    }
    if (!condition.isFree(S.Equal) || !condition.isFree(S.Unequal)) {
      throw new ArgumentTypeException("no Modelica form of the condition: " + condition
          + "; use an inequality, which triggers when it becomes true");
    }
    return writer.write(condition);
  }

  /** Whether the expression depends on the time. */
  private boolean hasVariable(IExpr expr) {
    return !expr.isFree(x -> x.equals(time) || variableOrder.containsKey(x), true);
  }

  // ----------------------------------------------------------------------------- experiment

  private IExpr start() {
    return startTime != null ? startTime
        : simulationSettings.getOrDefault("StartTime", F.C0);
  }

  private Map<String, String> experiment() {
    IExpr start = start();
    IExpr setting = simulationSettings.get("StartTime");
    if (setting != null && setting.evalf() != start.evalf()) {
      throw new ArgumentTypeException(
          "the initial equations are at " + start + ", not at the StartTime " + setting);
    }
    if (setting == null && !start.isZero()) {
      if (!start.isRealResult()) {
        throw new ArgumentTypeException("not a start time: " + start);
      }
      simulationSettings.put("StartTime", start);
    }
    Map<String, String> experiment = new LinkedHashMap<>();
    changeExperiment(experiment, simulationSettings);
    return experiment;
  }

  /** Read simulation settings, given as a list or association of rules. */
  static Map<String, IExpr> settings(IExpr rules) {
    Map<String, IExpr> settings = new LinkedHashMap<>();
    forEachRule(rules, (key, value) -> {
      if (!SETTINGS.containsKey(key.toString()) || !value.isRealResult()) {
        throw new ArgumentTypeException("unknown simulation setting: " + key + "->" + value);
      }
      settings.put(key.toString(), value);
    });
    return settings;
  }

  /** The arguments of the <code>experiment</code> annotation for the simulation settings. */
  static final Map<String, String> SETTINGS = Map.of("StartTime", "StartTime", "StopTime",
      "StopTime", "Tolerance", "Tolerance", "StepSize", "Interval", "InterpolationPoints",
      "Interval");

  /** Replace the arguments of an <code>experiment</code> annotation. */
  static void changeExperiment(Map<String, String> experiment, Map<String, IExpr> settings) {
    for (String key : List.of("StartTime", "StopTime", "Tolerance", "StepSize")) {
      if (settings.containsKey(key)) {
        experiment.put(SETTINGS.get(key), literal(settings.get(key)));
      }
    }
    if (settings.containsKey("InterpolationPoints") && !settings.containsKey("StepSize")) {
      if (!experiment.containsKey("StopTime")) {
        throw new ArgumentTypeException("InterpolationPoints needs a StopTime");
      }
      double range = Double.parseDouble(experiment.get("StopTime"))
          - Double.parseDouble(experiment.getOrDefault("StartTime", "0"));
      experiment.put("Interval",
          Double.toString(range / settings.get("InterpolationPoints").evalf()));
    }
  }

  /** The arguments of an annotation have to be plain numbers. */
  private static String literal(IExpr value) {
    return value.isInteger() ? value.toString() : Double.toString(value.evalf());
  }

  // -------------------------------------------------------------------------------- helpers

  static IAST asList(IExpr expr) {
    return expr.isList() ? (IAST) expr : F.List(expr);
  }

  private static String typeName(IExpr type) {
    if (type.equals(S.Reals)) {
      return "Real";
    }
    if (type.equals(S.Integers)) {
      return "Integer";
    }
    if (type.equals(S.Booleans)) {
      return "Boolean";
    }
    if (type.isString()) {
      return checkName(type.toString());
    }
    throw new ArgumentTypeException("not a type: " + type);
  }

  static void forEachRule(IExpr rules, java.util.function.BiConsumer<IExpr, IExpr> consumer) {
    IExpr list = rules.isAssociation() ? ((IAST) rules).normal(false) : asList(rules);
    for (IExpr rule : (IAST) list) {
      if (!rule.isRuleAST()) {
        throw new ArgumentTypeException("not a rule: " + rule);
      }
      consumer.accept(rule.first(), rule.second());
    }
  }
}
