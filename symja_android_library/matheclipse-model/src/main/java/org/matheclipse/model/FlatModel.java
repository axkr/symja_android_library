package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Extension;

/**
 * All variables, parameters and equations of a model and of its components, as expressions.
 *
 * <p>
 * The variable <code>x</code> of the component <code>c</code> has the name <code>"c.x"</code> and
 * a symbol of its own, so that equal names in different components don't collide. The value of a
 * Boolean variable is <code>0</code> or <code>1</code>; where the model uses it as a truth value
 * it is written <code>b(t) > 1/2</code>.
 */
final class FlatModel {

  /** The deepest nesting of components. */
  private static final int MAX_DEPTH = 50;

  /** The most variables of a model. */
  private static final int MAX_VARIABLES = 20_000;

  /** The head of the value of an expression before an event. */
  static final ISymbol PRE = F.Dummy("pre");

  /** The head of the condition <code>sample(start, interval)</code>. */
  static final ISymbol SAMPLE = F.Dummy("sample");

  /** A variable, or an element of an array of variables. */
  static final class Variable {
    final String name;
    final ISymbol symbol;
    final String type;
    /** Whether the value may come from outside of the whole model. */
    boolean isInput;
    final boolean isOutput;
    /** Whether the values of connected variables add up to zero. */
    boolean isFlow = false;
    /** The start value, <code>null</code> without one. */
    IExpr start;
    /** Whether the start value holds, or is only a guess. */
    boolean isFixed;

    Variable(String name, String type, boolean isInput, boolean isOutput) {
      this.name = name;
      this.symbol = newSymbol(name.replaceAll("\\W", "_"));
      this.type = type;
      this.isInput = isInput;
      this.isOutput = isOutput;
    }

    /** Whether the values are integers, which the values 0 and 1 of a truth value are, too. */
    boolean isInteger() {
      return isBoolean() || type.startsWith("Integer")
          || type.startsWith("Modelica.Blocks.Interfaces.Integer");
    }

    boolean isBoolean() {
      return type.startsWith("Boolean")
          || type.startsWith("Modelica.Blocks.Interfaces.Boolean");
    }
  }

  /**
   * A new symbol, which is shown with this name. A name alone gives the same symbol again, also for
   * the elements <code>x[1]</code> and <code>x[2]</code>.
   */
  static ISymbol newSymbol(String name) {
    return F.Dummy(EvalEngine.uniqueOrderedName(name + "$"));
  }

  /** A parameter or constant. */
  static final class Parameter {
    final ISymbol symbol;
    final boolean isConstant;
    /** The value, which may depend on other parameters, or <code>null</code>. */
    IExpr value;

    Parameter(String name, boolean isConstant, IExpr value) {
      this.symbol = newSymbol(name.replaceAll("\\W", "_"));
      this.isConstant = isConstant;
      this.value = value;
    }
  }

  /** The equation <code>lhs == rhs</code>, or the new value <code>rhs</code> of a variable. */
  record Relation(IExpr lhs, IExpr rhs) {
  }

  /** One branch of a <code>when</code> equation. */
  record Reaction(IExpr condition, List<Relation> assignments, List<Relation> reinits,
      boolean isTerminated) {
  }

  final String name;
  /** Shown in messages; the names of the other symbols are different ones. */
  final ISymbol time = F.Dummy("t");
  final Map<String, Variable> variables = new LinkedHashMap<>();
  final Map<String, Parameter> parameters = new LinkedHashMap<>();
  final List<Relation> equations = new ArrayList<>();
  final List<Relation> initialEquations = new ArrayList<>();
  /** The branches of each <code>when</code> equation; only the first one which triggers runs. */
  final List<List<Reaction>> reactions = new ArrayList<>();
  final Map<String, String> experiment;

  private final SystemModelRegistry registry;
  private final EvalEngine engine;

  /** The model whose elements are read, in whose packages its names are looked up. */
  private SystemModel enclosing = null;

  /** The values of the constants of packages; one which is just read has the value null. */
  private final Map<String, IExpr> constants = new HashMap<>();

  /** The number of elements of the arrays of variables. */
  private final Map<String, Integer> arrays = new HashMap<>();

  /** The inputs of components which a connection or equation determines. */
  private final Set<String> determined = new HashSet<>();

  /** The other inputs of components which occur in an equation of the model around them. */
  private final Set<String> mentioned = new LinkedHashSet<>();

  /** The names of the variables in the expressions which are read. */
  private final Set<String> references = new LinkedHashSet<>();

  /** The next variable in a set of connected ones, for the variables which aren't its last. */
  private final Map<String, String> connected = new HashMap<>();

  /** The names of the variables of each connector, without the name of the connector. */
  private final Map<String, List<String>> connectors = new LinkedHashMap<>();

  /**
   * The next element in a set of connected flow variables. A variable is another element inside of
   * the component with this connector, where its name has {@link #INSIDE} at the end, than outside.
   */
  private final Map<String, String> flows = new LinkedHashMap<>();

  private static final String INSIDE = "|";

  /** The attributes of a variable which have no meaning for a simulation. */
  private static final Set<String> ATTRIBUTES =
      Set.of("unit", "displayUnit", "min", "max", "nominal", "quantity", "stateSelect");

  FlatModel(SystemModel model, SystemModelRegistry registry, EvalEngine engine) {
    this.name = model.name();
    this.experiment = model.experiment();
    this.registry = registry;
    this.engine = engine;
    add(model, "", new HashMap<>(), 0);
    balanceFlows();
    determined.forEach(input -> variables.get(input).isInput = false);
    determineInputs();
  }

  /**
   * An equation like <code>2*c.u = x</code> determines the input <code>u</code> of a component,
   * while <code>y = 2*c.u</code> only uses its value. The number of the equations tells them apart.
   */
  private void determineInputs() {
    Set<IExpr> discrete = new HashSet<>();
    reactions.forEach(branches -> branches
        .forEach(branch -> branch.assignments().forEach(a -> discrete.add(a.lhs()))));
    long unknowns = variables.values().stream()
        .filter(v -> !v.isInput && !discrete.contains(valueOf(v))).count();
    long excess = equations.size() - unknowns;
    for (String input : mentioned) {
      if (excess > 0 && variables.get(input).isInput) {
        variables.get(input).isInput = false;
        excess--;
      }
    }
  }

  static ArgumentTypeException unsupported(String reason) {
    return new ArgumentTypeException(reason);
  }

  /** The value <code>x(t)</code> of a variable. */
  IExpr valueOf(Variable variable) {
    return F.unaryAST1(variable.symbol, time);
  }

  // --------------------------------------------------------------------------------- models

  /**
   * Add the elements of a model.
   *
   * @param prefix the name of the component with a dot at the end, or the empty string
   * @param modifiers the values which the enclosing models set, by the names in this model; the
   *        ones which are used are removed
   */
  private void add(SystemModel model, String prefix, Map<String, IExpr> modifiers, int depth) {
    SystemModel outer = enclosing;
    // the variables whose type is a loaded one belong to the other variables
    enclosing = registry.withVariables(model);
    addElements(enclosing, prefix, modifiers, depth);
    enclosing = outer;
  }

  private void addElements(SystemModel model, String prefix, Map<String, IExpr> modifiers,
      int depth) {
    engine.checkTimeLimit();
    if (depth > MAX_DEPTH) {
      throw unsupported("the components of " + name + " are nested too deeply");
    }
    if (!model.isParsed()) {
      throw unsupported("the source code of " + model.name()
          + " has elements which can't be simulated");
    }
    // the modifiers of the inherited elements may use the parameters
    Map<String, Parameter> own = new LinkedHashMap<>();
    for (Declaration parameter : model.parameters()) {
      IExpr value = modifiers.remove(parameter.name());
      IExpr start = modifiers.remove(parameter.name() + ".start");
      if (value != null && parameter.isFinal()) {
        throw unsupported("the value of " + prefix + parameter.name() + " can't be changed");
      }
      if (parameter.value() == null && value == null) {
        value = start;
      }
      String fullName = prefix + parameter.name();
      if (parameters.containsKey(fullName) || arrays.containsKey(fullName)
          || parameter.name().indexOf('[') >= 0) {
        throw unsupported("not a parameter with a single value: " + fullName);
      }
      Parameter p = new Parameter(fullName, parameter.isConstant(), value);
      own.put(fullName, p);
      parameters.put(fullName, p);
    }
    for (Extension extension : model.extendsModels()) {
      inherit(extension, model, prefix, modifiers, depth);
    }
    // the inherited parameters are the first ones
    parameters.keySet().removeAll(own.keySet());
    parameters.putAll(own);
    for (Declaration variable : model.variables()) {
      declare(variable, prefix);
    }
    // the values of parameters may use names which are declared later
    for (Declaration parameter : model.parameters()) {
      Parameter p = parameters.get(prefix + parameter.name());
      // without a value the start value is the one of a parameter
      String value = parameter.value() != null ? parameter.value()
          : parameter.modifiers().get("start");
      if (p.value == null && value != null) {
        p.value = expression(value, prefix);
      }
    }
    for (Declaration variable : model.variables()) {
      String base = variable.name().split("\\[", 2)[0];
      IExpr start = modifiers.remove(base + ".start");
      IExpr fixed = modifiers.remove(base + ".fixed");
      if (start == null && variable.modifiers().containsKey("start")) {
        start = expression(variable.modifiers().get("start"), prefix);
      }
      List<Variable> elements = elements(prefix + base);
      if (start != null && start.isList() && (start.argSize() != elements.size()
          || !arrays.containsKey(prefix + base))) {
        throw unsupported("not the start values of " + prefix + base + ": " + start);
      }
      boolean isFixed = start != null && (fixed != null ? fixed.isTrue()
          : "true".equals(variable.modifiers().get("fixed")));
      for (int i = 0; i < elements.size(); i++) {
        elements.get(i).start = start != null && start.isList() ? ((IAST) start).get(i + 1) : start;
        elements.get(i).isFixed = isFixed;
      }
    }
    for (Declaration component : model.components()) {
      component(component, model, prefix, modifiers, depth);
    }
    for (Equation equation : model.allEquations()) {
      equation(equation, prefix);
    }
    for (Equation equation : model.initialEquations()) {
      initialEquations.add(relation(expression(equation.lhs(), prefix),
          expression(equation.rhs(), prefix)));
    }
    for (Event event : model.events()) {
      List<Reaction> branches = new ArrayList<>();
      for (Branch branch : event.branches()) {
        branches.add(new Reaction(expression(branch.condition(), prefix),
            relations(branch.assignments(), prefix), relations(branch.reinits(), prefix),
            branch.terminate() != null));
      }
      reactions.add(branches);
    }
    for (Connection connection : model.connections()) {
      connect(connection, prefix);
    }
  }

  /** The values of modifiers; an attribute like the unit may have one without a Symja form. */
  private Map<String, IExpr> values(Map<String, String> modifiers, String prefix) {
    Map<String, IExpr> values = new HashMap<>();
    modifiers.forEach((key, value) -> {
      try {
        values.put(key, expression(value, prefix));
      } catch (ArgumentTypeException noValue) {
        if (!isAttribute(key)) {
          throw noValue;
        }
      }
    });
    return values;
  }

  private static boolean isAttribute(String modifier) {
    int dot = modifier.lastIndexOf('.');
    return dot > 0 && ATTRIBUTES.contains(modifier.substring(dot + 1));
  }

  /** Add the elements of a model which is extended. */
  private void inherit(Extension extension, SystemModel model, String prefix,
      Map<String, IExpr> modifiers, int depth) {
    SystemModel base =
        find(extension.model(), model, "the model " + extension.model() + " isn't loaded");
    Map<String, IExpr> values = values(extension.modifiers(), prefix);
    Set<String> changed = Set.copyOf(values.keySet());
    // the values of an outer model win
    values.putAll(modifiers);
    add(base, prefix, values, depth + 1);
    modifiers.keySet().retainAll(values.keySet());
    for (String key : changed) {
      if (values.containsKey(key) && !isAttribute(key)) {
        throw unsupported("the model " + base.name() + " has no parameter " + key);
      }
    }
  }

  private SystemModel find(String type, SystemModel enclosing, String message) {
    SystemModel model = registry.find(type, enclosing);
    if (model == null) {
      throw unsupported(message);
    }
    return model;
  }

  /** The elements of an array of variables, or the variable itself. */
  private List<Variable> elements(String fullName) {
    Integer size = arrays.get(fullName);
    if (size == null) {
      return List.of(variables.get(fullName));
    }
    List<Variable> list = new ArrayList<>(size);
    for (int i = 1; i <= size; i++) {
      list.add(variables.get(fullName + "[" + i + "]"));
    }
    return list;
  }

  private void declare(Declaration variable, String prefix) {
    if (variable.type().equals("String")) {
      throw unsupported("not a numeric variable: " + prefix + variable.name());
    }
    String[] parts = variable.name().split("\\[", 2);
    String fullName = prefix + parts[0];
    if (parts.length == 1) {
      declare(fullName, variable.type(), variable.isInput(), variable.isOutput());
      variables.get(fullName).isFlow = variable.isFlow();
      return;
    }
    if (variable.isFlow()) {
      throw unsupported("an array of flow variables can't be simulated: " + fullName);
    }
    String size = parts[1].substring(0, parts[1].length() - 1);
    declareArray(fullName, size.matches("\\d{1,5}") ? Integer.parseInt(size) : -1,
        variable.type(), variable.isInput(), variable.isOutput());
  }

  private void declareArray(String fullName, int size, String type, boolean isInput,
      boolean isOutput) {
    if (size < 0) {
      throw unsupported("only arrays with one dimension can be simulated: " + fullName);
    }
    arrays.put(fullName, size);
    for (int i = 1; i <= size; i++) {
      declare(fullName + "[" + i + "]", type, isInput, isOutput);
    }
  }

  private void declare(String fullName, String type, boolean isInput, boolean isOutput) {
    if (parameters.containsKey(fullName)
        || variables.put(fullName, new Variable(fullName, type, isInput, isOutput)) != null) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    if (variables.size() > MAX_VARIABLES) {
      throw unsupported("the model has too many variables: " + name);
    }
  }

  private void component(Declaration component, SystemModel model, String prefix,
      Map<String, IExpr> modifiers, int depth) {
    String id = component.name();
    if (id.indexOf('[') >= 0) {
      throw unsupported("an array of components can't be simulated: " + prefix + id);
    }
    if (component.value() != null) {
      throw unsupported("the component " + prefix + id + " can't have a value");
    }
    if (TableSignal.isTable(component.type())) {
      table(component, prefix);
      return;
    }
    SystemModel type = find(component.type(), model, "the component " + prefix + id + " is a "
        + component.type() + ", which isn't a loaded model");
    boolean isConnector = type.specialization().equals("connector");
    if (!type.isModel() && !isConnector || type.isPartial() && !isConnector) {
      throw unsupported("the component " + prefix + id + " is a "
          + (type.isPartial() ? "partial " : "") + type.specialization()
          + ", only models and blocks can be simulated");
    }
    Map<String, IExpr> values = values(component.modifiers(), prefix);
    // the values of an outer model win
    for (String key : List.copyOf(modifiers.keySet())) {
      if (key.startsWith(id + ".")) {
        values.put(key.substring(id.length() + 1), modifiers.remove(key));
      }
    }
    String scope = prefix + id + ".";
    Set<String> others = isConnector ? Set.copyOf(variables.keySet()) : Set.of();
    add(type, scope, values, depth + 1);
    if (isConnector) {
      List<String> names = variables.keySet().stream().filter(name -> !others.contains(name))
          .map(name -> name.substring(scope.length())).toList();
      connectors.put(prefix + id, names);
      names.stream().map(name -> scope + name).filter(name -> variables.get(name).isFlow)
          .forEach(name -> flows.put(name, name));
    }
    values.keySet().removeIf(FlatModel::isAttribute);
    if (!values.isEmpty()) {
      throw unsupported("the model " + type.name() + " has no parameter "
          + values.keySet().iterator().next());
    }
  }

  private void table(Declaration component, String prefix) {
    String id = prefix + component.name();
    TableSignal table = new TableSignal(component, engine);
    IExpr argument = time;
    if (table.hasInput()) {
      declare(id + ".u", "Real", true, false);
      argument = valueOf(variables.get(id + ".u"));
    }
    declareArray(id + ".y", table.signals(), "Real", false, true);
    int signal = 0;
    for (Variable output : elements(id + ".y")) {
      equations.add(new Relation(valueOf(output), table.signal(signal++, argument)));
    }
  }

  // ------------------------------------------------------------------------------ equations

  private void equation(Equation equation, String prefix) {
    String lhs = prefix + equation.lhs();
    String rhs = prefix + equation.rhs();
    if (arrays.containsKey(lhs) || arrays.containsKey(rhs)) {
      equate(lhs, rhs);
      return;
    }
    for (String side : List.of(equation.lhs(), equation.rhs())) {
      determine(side, prefix);
    }
    references.clear();
    equations.add(
        relation(expression(equation.lhs(), prefix), expression(equation.rhs(), prefix)));
    for (String reference : references) {
      if (variables.get(reference).isInput && reference.indexOf('.', prefix.length()) >= 0) {
        mentioned.add(reference);
      }
    }
  }

  /** A model determines an input of its component if an equation or a connection sets it. */
  private void determine(String reference, String prefix) {
    Variable variable = variables.get(prefix + reference);
    if (variable != null && variable.isInput && reference.indexOf('.') >= 0) {
      determined.add(variable.name);
    }
  }

  private void equate(String lhs, String rhs) {
    if (!isSignal(lhs) || !isSignal(rhs) || elements(lhs).size() != elements(rhs).size()) {
      throw unsupported("not arrays of the same size: " + lhs + " and " + rhs);
    }
    List<Variable> values = elements(rhs);
    for (Variable element : elements(lhs)) {
      equations.add(new Relation(valueOf(element), valueOf(values.get(0))));
      values = values.subList(1, values.size());
    }
  }

  private boolean isSignal(String fullName) {
    return arrays.containsKey(fullName) || variables.containsKey(fullName);
  }

  private void connect(Connection connection, String prefix) {
    String first = connection.from();
    String second = connection.to();
    boolean isFirstInside = isInside(first, prefix);
    boolean isSecondInside = isInside(second, prefix);
    List<String> names = connectors.get(prefix + first);
    if (names == null && !connectors.containsKey(prefix + second)) {
      connectSignals(connection, prefix);
      return;
    }
    List<String> others = connectors.get(prefix + second);
    if (names == null || others == null || !Set.copyOf(names).equals(Set.copyOf(others))) {
      throw unsupported("the connectors have different variables: " + prefix + first + " and "
          + prefix + second);
    }
    for (String name : names) {
      String a = first + "." + name;
      String b = second + "." + name;
      if (variables.get(prefix + a).isFlow != variables.get(prefix + b).isFlow) {
        throw unsupported("only one of the connected variables is a flow: " + prefix + a + " and "
            + prefix + b);
      }
      if (variables.get(prefix + a).isFlow) {
        String x = lastFlow(prefix + a + (isFirstInside ? INSIDE : ""));
        String y = lastFlow(prefix + b + (isSecondInside ? INSIDE : ""));
        if (!x.equals(y)) {
          flows.put(x, y);
        }
      } else {
        connectSignals(new Connection(a, b), prefix);
      }
    }
  }

  /**
   * Whether a connector in a <code>connect</code> equation is one of the model itself, which is seen
   * from the inside, and not one of its components.
   */
  private boolean isInside(String connector, String prefix) {
    String[] parts = connector.split("\\.");
    boolean isOwn = connectors.containsKey(prefix + parts[0]) || isSignal(prefix + parts[0])
        || parts.length == 1;
    boolean isComponent = !isOwn && (parts.length == 2
        || connectors.containsKey(prefix + parts[0] + "." + parts[1]));
    if (!isOwn && !isComponent) {
      throw unsupported(SystemModelFactory.INNER_CONNECTOR + prefix + connector);
    }
    if (!isSignal(prefix + connector) && !connectors.containsKey(prefix + connector)) {
      throw unsupported("not a connector: " + prefix + connector);
    }
    return isOwn;
  }

  private String lastFlow(String fullName) {
    String variable = fullName;
    while (!flows.computeIfAbsent(variable, v -> v).equals(variable)) {
      variable = flows.get(variable);
    }
    return variable;
  }

  /**
   * The sum of the connected flow variables is zero. Flows into a component are positive; seen from
   * the inside of the component, what flows into it through its connector comes from there. A
   * connector which isn't connected has no flow.
   */
  private void balanceFlows() {
    Map<String, IASTAppendable> sums = new LinkedHashMap<>();
    for (String flow : List.copyOf(flows.keySet())) {
      boolean isInside = flow.endsWith(INSIDE);
      IExpr value = valueOf(variables.get(isInside ? flow.substring(0, flow.length() - 1) : flow));
      sums.computeIfAbsent(lastFlow(flow), f -> F.PlusAlloc(4))
          .append(isInside ? F.Negate(value) : value);
    }
    sums.values().forEach(sum -> equations.add(new Relation(F.C0, sum.oneIdentity0())));
  }

  private void connectSignals(Connection connection, String prefix) {
    List<Variable> from = elements(prefix + connection.from());
    List<Variable> to = elements(prefix + connection.to());
    if (from.size() != to.size() || arrays.containsKey(prefix + connection.from()) != arrays
        .containsKey(prefix + connection.to())) {
      throw unsupported("the connected signals have different sizes: " + prefix
          + connection.from() + " and " + prefix + connection.to());
    }
    for (int i = 0; i < from.size(); i++) {
      determine(from.get(i).name.substring(prefix.length()), prefix);
      determine(to.get(i).name.substring(prefix.length()), prefix);
      String a = last(from.get(i).name);
      String b = last(to.get(i).name);
      if (!a.equals(b)) {
        // a connection of two variables which are already connected says nothing new
        connected.put(a, b);
        equations.add(new Relation(valueOf(to.get(i)), valueOf(from.get(i))));
      }
    }
  }

  /** The last variable of the set of connected ones. */
  private String last(String fullName) {
    String variable = fullName;
    while (connected.containsKey(variable)) {
      variable = connected.get(variable);
    }
    return variable;
  }

  private List<Relation> relations(List<Equation> changes, String prefix) {
    List<Relation> list = new ArrayList<>();
    for (Equation change : changes) {
      list.add(relation(expression(change.lhs(), prefix), expression(change.rhs(), prefix)));
    }
    return list;
  }

  /** An equation between two truth values is one between their numbers. */
  private static Relation relation(IExpr lhs, IExpr rhs) {
    return isTruthValue(lhs) || isTruthValue(rhs) ? new Relation(number(lhs), number(rhs))
        : new Relation(lhs, rhs);
  }

  // ---------------------------------------------------------------------------- expressions

  private final class Scope implements ModelicaParser.Names {
    private final String prefix;

    Scope(String prefix) {
      this.prefix = prefix;
    }

    @Override
    public IExpr apply(String reference, int order) {
      String fullName = prefix + reference;
      Variable variable = variables.get(fullName);
      if (variable == null) {
        Parameter parameter = parameters.get(fullName);
        if (parameter != null && order <= 0) {
          return parameter.symbol;
        }
        IExpr constant = parameter == null && order <= 0 ? constant(reference, enclosing) : null;
        if (constant == null) {
          throw unsupported("the model " + name + " has no variable " + fullName);
        }
        return constant;
      }
      references.add(fullName);
      if (order > 0) {
        return F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), variable.symbol), time);
      }
      IExpr value = valueOf(variable);
      if (variable.isBoolean()) {
        value = F.Greater(value, F.C1D2);
      }
      return order == PRE ? F.unaryAST1(FlatModel.PRE, value) : value;
    }

    @Override
    public IExpr sample(IExpr start, IExpr interval, IExpr t) {
      return F.binaryAST2(SAMPLE, start, interval);
    }
  }

  /**
   * The value of a constant which one of the packages around a model declares.
   *
   * @return <code>null</code> if there is no such constant
   */
  private IExpr constant(String reference, SystemModel scope) {
    SystemModelRegistry.Constant constant = registry.constant(reference, scope);
    if (constant == null) {
      return null;
    }
    if (constants.containsKey(constant.name())) {
      IExpr value = constants.get(constant.name());
      if (value == null) {
        throw unsupported("the constant " + constant.name() + " depends on itself");
      }
      return value;
    }
    String text = constant.declaration().value();
    if (text == null) {
      throw unsupported("the constant " + constant.name() + " has no value");
    }
    constants.put(constant.name(), null);
    IExpr value = comparedAsTruthValues(ModelicaParser.parseExpression(text, time, (id, order) -> {
      IExpr other = order > 0 ? null : constant(id, constant.model());
      if (other == null) {
        throw unsupported(
            "the constant " + constant.name() + " needs the value of " + id + ", which isn't one");
      }
      return other;
    }));
    constants.put(constant.name(), value);
    return value;
  }

  private IExpr expression(String text, String prefix) {
    return comparedAsTruthValues(
        ModelicaParser.parseExpression(text, time, new Scope(prefix)));
  }

  /**
   * Write <code>b1 == b2</code> and <code>b1 <> b2</code> for truth values with <code>And, Or</code>
   * and <code>Not</code>. The difference of their numbers would be zero in whole intervals, where
   * an event has no single time.
   */
  private static IExpr comparedAsTruthValues(IExpr expr) {
    return F.subst(expr, x -> {
      if (!x.isAST(S.Equal, 3) && !x.isAST(S.Unequal, 3)) {
        return F.NIL;
      }
      IExpr a = comparedAsTruthValues(x.first());
      IExpr b = comparedAsTruthValues(x.second());
      if (!isTruthValue(a) || !isTruthValue(b)) {
        return isTruthValue(a) || isTruthValue(b) ? F.binaryAST2(x.head(), number(a), number(b))
            : F.binaryAST2(x.head(), a, b);
      }
      return x.isAST(S.Equal) ? F.Or(F.And(a, b), F.And(F.Not(a), F.Not(b)))
          : F.Or(F.And(a, F.Not(b)), F.And(F.Not(a), b));
    });
  }

  /** Whether an expression stands for a truth value. */
  static boolean isTruthValue(IExpr expr) {
    return expr.isTrue() || expr.isFalse() || expr.isAnd() || expr.isOr() || expr.isNot()
        || expr.isAST(S.Greater) || expr.isAST(S.GreaterEqual) || expr.isAST(S.Less)
        || expr.isAST(S.LessEqual) || expr.isAST(S.Equal) || expr.isAST(S.Unequal)
        || expr.isAST(S.Inequality) || expr.isAST(SAMPLE)
        || expr.isAST(PRE, 2) && isTruthValue(expr.first())
        || expr.isAST(S.If, 4) && isTruthValue(expr.second())
        || expr.isAST(S.Piecewise) && expr.first().isListOfLists()
            && isTruthValue(expr.first().first().first());
  }

  /** The number <code>0</code> or <code>1</code> for a truth value given by the user. */
  static IExpr zeroOrOne(IExpr expr) {
    return expr.isTrue() ? F.C1 : expr.isFalse() ? F.C0 : isTruthValue(expr) ? F.Boole(expr) : expr;
  }

  /**
   * The number <code>0</code> or <code>1</code> for a truth value in the model, where
   * <code>b(t) > 1/2</code> stands for the Boolean variable <code>b</code>.
   */
  private static IExpr number(IExpr expr) {
    if (expr.isAST(S.Greater, 3) && expr.second().equals(F.C1D2)) {
      return expr.first();
    }
    if (expr.isAST(PRE, 2)) {
      return F.unaryAST1(PRE, number(expr.first()));
    }
    return zeroOrOne(expr);
  }
}
