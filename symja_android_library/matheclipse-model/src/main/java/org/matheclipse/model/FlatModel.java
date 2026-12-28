package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.visit.VisitorReplaceAll;
import org.matheclipse.model.SystemModel.Algorithm;
import org.matheclipse.model.SystemModel.Block;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Extension;
import org.matheclipse.model.SystemModel.Part;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;

/**
 * All variables, parameters and equations of a model and of its components, as expressions.
 *
 * <p>
 * The variable <code>x</code> of the component <code>c</code> has the name <code>"c.x"</code> and
 * a symbol of its own, so that equal names in different components don't collide. The value of a
 * Boolean variable is <code>0</code> or <code>1</code>; where the model uses it as a truth value
 * it is written <code>b(t) > 1/2</code>.
 *
 * <p>
 * Each element of an array is a variable or parameter of its own with a name like <code>"x[2]"</code>,
 * and each element of an array of components is a component <code>"c[2]"</code>. Loops are written out,
 * and the calls of functions are replaced by the expressions of their results. The sizes of the arrays,
 * the ranges of the loops and the conditions of components need the values of parameters; such a
 * {@link Parameter#known parameter} can't get another value afterwards.
 */
final class FlatModel {

  /** The deepest nesting of components. */
  private static final int MAX_DEPTH = 50;

  /** The most variables of a model. */
  private static final int MAX_VARIABLES = 20_000;

  /** The deepest nesting of function calls. */
  private static final int MAX_CALLS = 50;

  /** The head of the value of an expression before an event. */
  static final ISymbol PRE = F.Dummy("pre");

  /** The head of <code>x(t)</code> for the start value of <code>x</code>. */
  static final ISymbol START = F.Dummy("start");

  /** The head of the condition that the value <code>n(t)</code> of an integer jumps. */
  static final ISymbol CHANGE = F.Dummy("change");

  /** The head of a value which each element of an array has. */
  private static final ISymbol EACH = F.Dummy("each");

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
    final String name;
    final ISymbol symbol;
    final boolean isConstant;
    /** The value, which may depend on other parameters, or <code>null</code>. */
    IExpr value;
    /** Reads the value, which may use names that are declared later. */
    private Supplier<IExpr> definition;
    /**
     * The value if the equations were made for it, because the size of an array, a loop or the
     * condition of a component depends on it; otherwise <code>null</code>.
     */
    IExpr known = null;
    private boolean isRead = false;

    Parameter(String name, boolean isConstant, IExpr value, Supplier<IExpr> definition) {
      this.name = name;
      this.symbol = newSymbol(name.replaceAll("\\W", "_"));
      this.isConstant = isConstant;
      this.value = value;
      this.definition = definition;
    }

    IExpr value() {
      if (value == null && definition != null) {
        Supplier<IExpr> reader = definition;
        definition = null;
        value = reader.get();
      }
      return value;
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

  /** The values of parameters which count in place of the ones in the model. */
  private final Map<IExpr, IExpr> given;

  /** The values of the constants of packages; one which is just read has the value null. */
  private final Map<String, IExpr> constants = new HashMap<>();

  /** The sizes of the arrays of variables, parameters and components. */
  private final Map<String, int[]> arrays = new HashMap<>();

  /** The arrays of parameters whose elements aren't declared yet. */
  private final Map<String, Runnable> openArrays = new HashMap<>();

  /** The names of all components and arrays, also of the ones whose condition is false. */
  private final Set<String> components = new HashSet<>();

  /** The components whose condition is false. */
  private final Set<String> removed = new HashSet<>();

  /** The names of the elements of each record. */
  private final Map<String, List<String>> records = new HashMap<>();

  /** The full names of the <code>inner</code> elements of the models around the current one. */
  private Map<String, String> inner = new HashMap<>();

  /** The full names of the elements which the <code>outer</code> ones stand for. */
  private final Map<String, String> aliases = new LinkedHashMap<>();

  private final Map<IExpr, Variable> byValue = new HashMap<>();
  private final Map<IExpr, Parameter> bySymbol = new HashMap<>();
  private int calls = 0;

  /** The number of the branches around the current expression whose condition isn't known. */
  private int branches = 0;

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
    this(model, registry, Map.of(), engine);
  }

  /**
   * @param given the values of parameters by symbols or Modelica names. Only the ones on which the
   *        equations depend are used here.
   */
  FlatModel(SystemModel model, SystemModelRegistry registry, Map<IExpr, IExpr> given,
      EvalEngine engine) {
    this.name = model.name();
    this.experiment = model.experiment();
    this.registry = registry;
    this.given = given;
    this.engine = engine;
    add(model, "", new HashMap<>(), 0);
    // reading a value may find another array of a constant
    parameters.values().forEach(Parameter::value);
    balanceFlows();
    determined.forEach(input -> variables.get(input).isInput = false);
    determineInputs();
    for (Relation equation : equations) {
      if (!equation.lhs().isFree(PRE) || !equation.rhs().isFree(PRE)) {
        throw unsupported("pre, edge and change are only possible in the events of " + name
            + ", not in its other equations");
      }
    }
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

  /** A model or one which it extends, while the elements of a component are added. */
  private final class Layer {
    final SystemModel model;
    final Scope scope;
    /** The values which the enclosing models set, by the names in this model, until they are used. */
    final Map<String, IExpr> modifiers;
    /** The names whose values the <code>extends</code> clause sets. */
    final Set<String> changed;
    /** The model which extends this one, or <code>null</code>. */
    final Layer derived;
    final int depth;
    /** The full names of the parameters which aren't records. */
    final List<String> parameters = new ArrayList<>();
    final List<Declaration> records = new ArrayList<>();
    List<Declaration> variables = List.of();
    final Map<String, IExpr> bindings = new HashMap<>();

    Layer(SystemModel model, Scope scope, Map<String, IExpr> modifiers, Set<String> changed,
        Layer derived, int depth) {
      this.model = model;
      this.scope = scope;
      this.modifiers = modifiers;
      this.changed = changed;
      this.derived = derived;
      this.depth = depth;
    }
  }

  /** A component, and the model in which it is declared. */
  private record LayerPart(Layer layer, Declaration component) {
  }

  /**
   * Add the elements of a model, and the ones of the models which it extends. The variables need the
   * parameters, also the ones in records, and the components need the <code>inner</code> elements, so
   * all of one kind are added before the next ones.
   *
   * @param prefix the name of the component with a dot at the end, or the empty string
   * @param modifiers the values which the enclosing models set, by the names in this model; the
   *        ones which are used are removed
   */
  private void add(SystemModel model, String prefix, Map<String, IExpr> modifiers, int depth) {
    List<Layer> layers = new ArrayList<>();
    addLayers(layers, model, prefix, modifiers, Set.of(), null, depth);
    records(layers);
    for (Layer layer : layers) {
      layer.variables = layer.model.variables().stream()
          .filter(variable -> exists(variable, layer.scope, layer.modifiers)).toList();
      layer.variables.forEach(variable -> declare(variable, layer.scope));
    }
    for (Layer layer : layers) {
      for (Declaration variable : layer.variables) {
        IExpr binding = take(layer.modifiers, variable.baseName());
        if (binding != null && variable.isFinal()) {
          throw unsupported("the value of " + prefix + variable.name() + " can't be changed");
        }
        if (binding != null) {
          layer.bindings.put(variable.baseName(), binding);
        }
        start(variable, layer.scope, layer.modifiers);
      }
    }
    List<LayerPart> parts = new ArrayList<>();
    layers.forEach(layer -> layer.model.components()
        .forEach(component -> parts.add(new LayerPart(layer, component))));
    // the other components may use the inner ones
    parts.sort(Comparator.comparing(part -> !part.component().scoping().equals("inner")));
    for (LayerPart part : parts) {
      addPart(part.layer(), part.component());
    }
    layers.forEach(FlatModel::checkModifiers);
    layers.forEach(this::addEquations);
  }

  /**
   * Add the parameters of a model and of the models which it extends, except for the records.
   *
   * @param layers gets these models, the ones which are extended first
   */
  private void addLayers(List<Layer> layers, SystemModel declared, String prefix,
      Map<String, IExpr> modifiers, Set<String> changed, Layer derived, int depth) {
    engine.checkTimeLimit();
    if (depth > MAX_DEPTH) {
      throw unsupported("the components of " + name + " are nested too deeply");
    }
    // the variables whose type is a loaded one belong to the other variables
    SystemModel model = registry.withVariables(declared);
    if (!model.isParsed()) {
      throw unsupported("the source code of " + model.name()
          + " has elements which can't be simulated");
    }
    Scope scope = new Scope(prefix, model, Map.of());
    Layer layer = new Layer(model, scope, modifiers, changed, derived, depth);
    // the modifiers of the inherited elements may use the parameters
    for (Declaration parameter : model.parameters()) {
      if (isRecord(parameter, model)) {
        layer.records.add(parameter);
      } else if (exists(parameter, scope, modifiers)) {
        declareParameter(parameter, scope, modifiers);
        layer.parameters.add(prefix + parameter.baseName());
      }
    }
    for (Extension extension : model.extendsModels()) {
      SystemModel base =
          find(extension.model(), model, "the model " + extension.model() + " isn't loaded");
      Map<String, IExpr> values = values(extension.modifiers(), scope);
      Set<String> own = Set.copyOf(values.keySet());
      // the values of an outer model win
      values.putAll(modifiers);
      addLayers(layers, base, prefix, values, own, layer, depth + 1);
    }
    layers.add(layer);
  }

  /** Add the records of parameters, and bring the parameters into the order of the models. */
  private void records(List<Layer> layers) {
    for (Layer layer : layers) {
      layer.records.forEach(parameter -> addPart(layer, parameter));
    }
    for (Layer layer : layers) {
      for (String parameter : layer.parameters) {
        for (String element : names(parameter, dimensionsOf(parameter))) {
          parameters.put(element, parameters.remove(element));
        }
      }
      for (Declaration record : layer.records) {
        String fullName = layer.scope.prefix + record.baseName();
        List.copyOf(parameters.keySet()).stream().filter(id -> isPartOf(id, fullName))
            .forEach(id -> parameters.put(id, parameters.remove(id)));
      }
    }
  }

  private void addPart(Layer layer, Declaration component) {
    if (exists(component, layer.scope, layer.modifiers)) {
      component(component, layer.model, layer.scope, layer.modifiers, layer.depth);
    }
  }

  /** Check that a model which is extended has the elements whose values are set. */
  private static void checkModifiers(Layer layer) {
    if (layer.derived != null) {
      // what this model used isn't left for the ones which extend it
      layer.derived.modifiers.keySet().retainAll(layer.modifiers.keySet());
      for (String key : layer.changed) {
        if (layer.modifiers.containsKey(key) && !isAttribute(key)) {
          throw unsupported("the model " + layer.model.name() + " has no parameter " + key);
        }
      }
    }
  }

  private void addEquations(Layer layer) {
    SystemModel model = layer.model;
    Scope scope = layer.scope;
    for (Declaration variable : layer.variables) {
      IExpr binding = layer.bindings.get(variable.baseName());
      if (binding != null) {
        IExpr value = scope.valueOf(variable.baseName());
        for (Variable element : elements(scope.prefix + variable.baseName())) {
          element.isInput = false;
        }
        equate(value, value.isList() ? ModelicaArrays.map(value, binding, (x, y) -> y) : binding,
            null, equations, scope.prefix + variable.name());
      } else if (variable.value() != null) {
        equation(new Equation(variable.baseName(), variable.value()), scope);
      }
    }
    model.equations().forEach(equation -> equation(equation, scope));
    model.connections().forEach(connection -> connect(connection, scope));
    for (Equation equation : model.initialEquations()) {
      equation(equation, scope, initialEquations);
    }
    for (Block block : model.blocks()) {
      references.clear();
      block(block, scope, block.isInitial() ? initialEquations : equations);
      if (!block.isInitial()) {
        mention(scope);
      }
    }
    for (Event event : model.events()) {
      List<Reaction> branches = new ArrayList<>();
      for (Branch branch : event.branches()) {
        branches.add(new Reaction(triggers(expression(branch.condition(), scope)),
            relations(branch.assignments(), scope), relations(branch.reinits(), scope),
            branch.terminate() != null));
      }
      reactions.add(branches);
    }
    for (Algorithm algorithm : model.algorithms()) {
      algorithm(algorithm, scope);
    }
  }

  // --------------------------------------------------------------------------------- elements

  private boolean isRecord(Declaration element, SystemModel model) {
    if (SystemModel.isVariableType(element.type())
        || registry.variable(element, model) != null) {
      return false;
    }
    SystemModel type = registry.find(element.type(), model);
    return type != null && type.isRecord();
  }

  /**
   * Whether an element is a new one of this component. It isn't if its condition is false, or if it is
   * an <code>outer</code> one.
   */
  private boolean exists(Declaration element, Scope scope, Map<String, IExpr> modifiers) {
    String id = element.baseName();
    String fullName = scope.prefix + id;
    if (element.scoping().equals("outer")) {
      String target = inner.get(id);
      if (target == null) {
        throw unsupported("the element " + fullName + " is an outer one, but no model around it has "
            + "an inner element with this name");
      }
      aliases.put(fullName, target);
      return false;
    }
    if (element.scoping().equals("inner")) {
      inner.put(id, fullName);
    }
    if (element.condition() == null) {
      return true;
    }
    IExpr condition = scope.known(expression(element.condition(), scope));
    if (!condition.isTrue() && !condition.isFalse()) {
      throw unsupported("not a condition of " + fullName + ": " + element.condition());
    }
    if (condition.isFalse()) {
      removed.add(fullName);
      components.add(fullName);
      modifiers.keySet().removeIf(key -> key.equals(id) || key.startsWith(id + "."));
    }
    return condition.isTrue();
  }

  /** Remove the value of a modifier and return it. */
  private static IExpr take(Map<String, IExpr> modifiers, String key) {
    IExpr value = modifiers.remove(key);
    return value != null && value.isAST(EACH, 2) ? value.first() : value;
  }

  private void declareParameter(Declaration parameter, Scope scope,
      Map<String, IExpr> modifiers) {
    String id = parameter.baseName();
    String fullName = scope.prefix + id;
    IExpr value = take(modifiers, id);
    IExpr start = take(modifiers, id + ".start");
    if (value != null && parameter.isFinal()) {
      throw unsupported("the value of " + fullName + " can't be changed");
    }
    // without a value the start value is the one of a parameter
    IExpr modifier = parameter.value() == null && value == null ? start : value;
    String text = parameter.value() != null ? parameter.value()
        : parameter.modifiers().get("start");
    Supplier<IExpr> definition =
        text == null ? null : () -> outsideOfBranches(() -> expression(text, scope));
    if (parameter.size() == null) {
      add(new Parameter(fullName, parameter.isConstant(), modifier, definition));
      return;
    }
    if (parameters.containsKey(fullName) || !components.add(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    openArrays.put(fullName, () -> {
      IExpr changed = parameter.isConstant() ? null : givenArray(fullName);
      IExpr values = changed != null ? changed
          : modifier != null ? modifier : definition == null ? null : definition.get();
      int[] dimensions = ModelicaParser.parseSize(parameter.size(), time, scope);
      int[] given = values == null ? null : ModelicaArrays.dimensions(values);
      for (int i = 0; i < dimensions.length; i++) {
        if (dimensions[i] < 0) {
          if (given == null || i >= given.length) {
            throw unsupported("the size of the array " + fullName + " isn't known");
          }
          dimensions[i] = given[i];
        }
      }
      if (given != null && !ModelicaArrays.hasDimensions(values, dimensions, 0)) {
        throw unsupported("not the values of " + fullName + ": " + values);
      }
      arrays.put(fullName, dimensions);
      List<IExpr> elements = given == null ? null : ModelicaArrays.flat(values);
      int i = 0;
      for (String element : names(fullName, dimensions)) {
        add(new Parameter(element, parameter.isConstant(),
            elements == null ? values : elements.get(i++), null));
      }
    });
  }

  /** The value which is given for a whole array of parameters, or <code>null</code>. */
  private IExpr givenArray(String fullName) {
    for (Map.Entry<IExpr, IExpr> entry : given.entrySet()) {
      if (entry.getValue().isList()
          && Simulation.nameOf(entry.getKey(), Set.of(fullName), engine) != null) {
        return entry.getValue();
      }
    }
    return null;
  }

  /**
   * The values of the elements of an array, or the one of a single variable or parameter.
   *
   * @param names the names of all variables or of all parameters
   * @return <code>null</code> if there is no variable or parameter with this name
   */
  Map<String, IExpr> elements(IExpr key, IExpr value, Set<String> names) {
    String single = Simulation.nameOf(key, names, engine);
    if (single != null) {
      return Map.of(single, value);
    }
    String array = Simulation.nameOf(key, arrays.keySet(), engine);
    List<String> elements = array == null ? List.of() : names(array, arrays.get(array));
    if (array == null || !names.containsAll(elements)) {
      return null;
    }
    if (!ModelicaArrays.hasDimensions(value, arrays.get(array), 0)) {
      throw unsupported("not the values of " + array + ": " + value);
    }
    Map<String, IExpr> values = new LinkedHashMap<>();
    Iterator<IExpr> rest = ModelicaArrays.flat(value).iterator();
    elements.forEach(element -> values.put(element, rest.next()));
    return values;
  }

  private void add(Parameter parameter) {
    if (parameters.containsKey(parameter.name) || arrays.containsKey(parameter.name)) {
      throw unsupported("the name is declared twice: " + parameter.name);
    }
    parameters.put(parameter.name, parameter);
    bySymbol.put(parameter.symbol, parameter);
    checkSize();
  }

  private void checkSize() {
    if (variables.size() + parameters.size() > MAX_VARIABLES) {
      throw unsupported("the model has too many variables: " + name);
    }
  }

  /** The names of the elements of an array, or the one of a single variable. */
  private static List<String> names(String fullName, int[] dimensions) {
    return ModelicaArrays.flat(elementNames(fullName, dimensions)).stream().map(IExpr::toString)
        .toList();
  }

  /** The array of the names of the elements, or the name of a single variable. */
  private static IExpr elementNames(String id, int[] dimensions) {
    if (dimensions == null) {
      return F.stringx(id);
    }
    List<IExpr> subscripts = new ArrayList<>();
    for (int dimension : dimensions) {
      subscripts.add(ModelicaArrays.numbers(dimension));
    }
    return ModelicaArrays.elementNames(F.stringx(id), subscripts);
  }

  /** The name of the element which an <code>outer</code> one stands for, or the name itself. */
  private String canonical(String fullName) {
    for (Map.Entry<String, String> alias : aliases.entrySet()) {
      if (isPartOf(fullName, alias.getKey())) {
        return alias.getValue() + fullName.substring(alias.getKey().length());
      }
    }
    return fullName;
  }

  /** Whether a full name is the one of a component or of something in it. */
  private static boolean isPartOf(String fullName, String component) {
    return fullName.startsWith(component) && (fullName.length() == component.length()
        || fullName.charAt(component.length()) == '.'
        || fullName.charAt(component.length()) == '[');
  }

  private int[] dimensionsOf(String fullName) {
    String array = canonical(fullName);
    Runnable declaration = openArrays.remove(array);
    if (declaration != null) {
      declaration.run();
    }
    return arrays.get(array);
  }

  /** The start values of a variable or of the elements of an array. */
  private void start(Declaration variable, Scope scope, Map<String, IExpr> modifiers) {
    String id = variable.baseName();
    IExpr start = take(modifiers, id + ".start");
    IExpr fixed = take(modifiers, id + ".fixed");
    if (start == null && variable.modifiers().containsKey("start")) {
      start = expression(variable.modifiers().get("start"), scope);
    }
    if (start == null) {
      return;
    }
    if (fixed == null && variable.modifiers().containsKey("fixed")) {
      fixed = expression(variable.modifiers().get("fixed"), scope);
    }
    List<Variable> elements = elements(scope.prefix + id);
    int[] dimensions = arrays.get(scope.prefix + id);
    if (start.isList()
        && (dimensions == null || !ModelicaArrays.hasDimensions(start, dimensions, 0))) {
      throw unsupported("not the start values of " + scope.prefix + id + ": " + start);
    }
    List<IExpr> starts = ModelicaArrays.flat(start);
    List<IExpr> flags = fixed == null ? List.of(S.False) : ModelicaArrays.flat(fixed);
    for (int i = 0; i < elements.size(); i++) {
      elements.get(i).start = starts.get(start.isList() ? i : 0);
      IExpr flag = flags.get(flags.size() == elements.size() ? i : 0);
      elements.get(i).isFixed =
          flag.isTrue() || !flag.isFalse() && scope.known(flag).isTrue();
    }
  }

  /** The values of modifiers; an attribute like the unit may have one without a Symja form. */
  private Map<String, IExpr> values(Map<String, String> modifiers, Scope scope) {
    Map<String, IExpr> values = new HashMap<>();
    modifiers.forEach((key, value) -> {
      try {
        IExpr expr = expression(value, scope);
        values.put(key, value.startsWith(Declaration.EACH) ? F.unaryAST1(EACH, expr) : expr);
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

  private SystemModel find(String type, SystemModel enclosing, String message) {
    SystemModel model = registry.find(type, enclosing);
    if (model == null) {
      throw unsupported(message);
    }
    return model;
  }

  /** The elements of an array of variables, or the variable itself. */
  private List<Variable> elements(String fullName) {
    return names(fullName, arrays.get(fullName)).stream().map(variables::get).toList();
  }

  private void declare(Declaration variable, Scope scope) {
    String fullName = scope.prefix + variable.baseName();
    if (variable.type().equals("String")) {
      throw unsupported("not a numeric variable: " + fullName);
    }
    if (variable.size() == null) {
      declare(fullName, variable.type(), variable.isInput(), variable.isOutput());
    } else {
      int[] dimensions = ModelicaParser.parseSize(variable.size(), time, scope);
      declareArray(fullName, dimensions, variable.type(), variable.isInput(),
          variable.isOutput());
    }
    elements(fullName).forEach(element -> element.isFlow = variable.isFlow());
  }

  private void declareArray(String fullName, int[] dimensions, String type, boolean isInput,
      boolean isOutput) {
    for (int dimension : dimensions) {
      checkKnown(dimension, fullName);
    }
    if (!components.add(fullName) || variables.containsKey(fullName)
        || parameters.containsKey(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    arrays.put(fullName, dimensions);
    for (String element : names(fullName, dimensions)) {
      declare(element, type, isInput, isOutput);
    }
  }

  private void declare(String fullName, String type, boolean isInput, boolean isOutput) {
    Variable variable = new Variable(fullName, type, isInput, isOutput);
    if (parameters.containsKey(fullName) || arrays.containsKey(fullName)
        || variables.put(fullName, variable) != null) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    byValue.put(valueOf(variable), variable);
    checkSize();
  }

  private void component(Declaration component, SystemModel model, Scope scope,
      Map<String, IExpr> modifiers, int depth) {
    String id = component.baseName();
    String fullName = scope.prefix + id;
    if (!components.add(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    if (TableSignal.isTable(component.type())) {
      if (component.size() != null) {
        throw unsupported("an array of tables can't be simulated: " + fullName);
      }
      table(component, scope.prefix);
      return;
    }
    SystemModel type = find(component.type(), model, "the component " + fullName + " is a "
        + component.type() + ", which isn't a loaded model");
    boolean isConnector = type.specialization().equals("connector");
    boolean isElement = type.isModel() && !type.isPartial() || isConnector || type.isRecord();
    if (!isElement) {
      throw unsupported("the component " + fullName + " is a "
          + (type.isPartial() ? "partial " : "") + type.specialization()
          + ", only models and blocks can be simulated");
    }
    Map<String, IExpr> values = values(component.modifiers(), scope);
    // the values of an outer model win
    for (String key : List.copyOf(modifiers.keySet())) {
      if (key.startsWith(id + ".")) {
        values.put(key.substring(id.length() + 1), modifiers.remove(key));
      }
    }
    IExpr value = modifiers.remove(id);
    if (value == null && component.value() != null) {
      value = expression(component.value(), scope);
    }
    if (value != null && !type.isRecord()) {
      throw unsupported("the component " + fullName + " can't have a value");
    }
    if (type.isRecord() && !component.prefix().isEmpty()
        && List.of("parameter", "constant").contains(component.prefix())) {
      type = withParameters(type, component.prefix());
    }
    if (component.size() == null) {
      instance(type, fullName, values, value, depth);
      return;
    }
    int[] dimensions = componentSize(component, fullName, values, value, scope);
    arrays.put(fullName, dimensions);
    for (String element : names(fullName, dimensions)) {
      List<IExpr> subscripts = new ArrayList<>();
      for (String subscript : element.substring(fullName.length() + 1, element.length() - 1)
          .split(",")) {
        subscripts.add(F.ZZ(Integer.parseInt(subscript)));
      }
      Map<String, IExpr> own = new HashMap<>();
      values.forEach((key, v) -> own.put(key, elementOf(v, subscripts)));
      instance(type, element, own, value == null ? null : elementOf(value, subscripts), depth);
    }
  }

  /** The size of an array of components, which its values have to have, too. */
  private int[] componentSize(Declaration component, String fullName, Map<String, IExpr> values,
      IExpr value, Scope scope) {
    Map<String, IExpr> lists = new LinkedHashMap<>();
    if (value != null) {
      lists.put(fullName, value);
    }
    values.forEach((key, x) -> lists.put(fullName + "." + key, x));
    lists.values().removeIf(x -> !x.isList());
    int[] dimensions = ModelicaParser.parseSize(component.size(), time, scope);
    for (int i = 0; i < dimensions.length; i++) {
      for (IExpr list : lists.values()) {
        int[] actual = ModelicaArrays.dimensions(list);
        if (dimensions[i] < 0 && i < actual.length) {
          dimensions[i] = actual[i];
        }
      }
      checkKnown(dimensions[i], fullName);
    }
    lists.forEach((id, list) -> {
      if (!ModelicaArrays.isArray(list, dimensions, 0)) {
        throw unsupported("not the values of " + id + " for an array of "
            + ModelicaArrays.sizeText(dimensions) + " components: " + list);
      }
    });
    return dimensions;
  }

  private static void checkKnown(int dimension, String fullName) {
    if (dimension < 0) {
      throw unsupported("the size of the array " + fullName + " isn't known");
    }
  }

  /** The value of a modifier for an element of an array of components. */
  private static IExpr elementOf(IExpr value, List<IExpr> subscripts) {
    return value.isAST(EACH, 2) ? value.first()
        : value.isList() ? ModelicaArrays.part(value, subscripts) : value;
  }

  /** A record whose elements are parameters. */
  private static SystemModel withParameters(SystemModel record, String prefix) {
    SystemModel.Parts parts = new SystemModel.Parts(record);
    parts.parameters.replaceAll(p -> p.asParameter(prefix));
    record.variables().forEach(v -> parts.parameters.add(v.asParameter(prefix)));
    parts.variables.clear();
    // an element whose type is another record, or a variable with a loaded type
    record.components().forEach(c -> parts.parameters.add(c.asParameter(prefix)));
    parts.components.clear();
    return parts.build();
  }

  /**
   * Add a component.
   *
   * @param value the value of a record, <code>null</code> without one
   */
  private void instance(SystemModel type, String fullName, Map<String, IExpr> values,
      IExpr value, int depth) {
    if (type.isRecord()) {
      List<String> names = memberNames(type);
      records.put(fullName, names);
      if (value != null) {
        IExpr list = value.isAST(EACH, 2) ? value.first() : value;
        if (!list.isList() || list.argSize() != names.size()) {
          throw unsupported("not a value of the record " + fullName + ": " + list);
        }
        for (int i = 0; i < names.size(); i++) {
          values.putIfAbsent(names.get(i), ((IAST) list).get(i + 1));
        }
      }
    }
    boolean isConnector = type.specialization().equals("connector");
    String prefix = fullName + ".";
    Set<String> others = isConnector ? Set.copyOf(variables.keySet()) : Set.of();
    Map<String, String> outer = inner;
    inner = new HashMap<>(outer);
    add(type, prefix, values, depth + 1);
    inner = outer;
    if (isConnector) {
      List<String> names = variables.keySet().stream().filter(name -> !others.contains(name))
          .map(name -> name.substring(prefix.length())).toList();
      connectors.put(fullName, names);
      names.stream().map(name -> prefix + name).filter(name -> variables.get(name).isFlow)
          .forEach(name -> flows.put(name, name));
    }
    values.keySet().removeIf(FlatModel::isAttribute);
    if (!values.isEmpty()) {
      throw unsupported("the model " + type.name() + " has no parameter "
          + values.keySet().iterator().next());
    }
  }

  /** The names of the elements of a record, with the ones of the records which it extends first. */
  private List<String> memberNames(SystemModel record) {
    return members(record).keySet().stream().toList();
  }

  private void table(Declaration component, String prefix) {
    String id = prefix + component.name();
    TableSignal table = new TableSignal(component, engine);
    IExpr argument = time;
    if (table.hasInput()) {
      declare(id + ".u", "Real", true, false);
      argument = valueOf(variables.get(id + ".u"));
    }
    declareArray(id + ".y", new int[] {table.signals()}, "Real", false, true);
    int signal = 0;
    for (Variable output : elements(id + ".y")) {
      equations.add(new Relation(valueOf(output), table.signal(signal++, argument)));
    }
  }

  // ------------------------------------------------------------------------------ equations

  private void equation(Equation equation, Scope scope) {
    references.clear();
    equation(equation, scope, equations);
    mention(scope);
  }

  /** Remember the inputs of components in the expressions which were read. */
  private void mention(Scope scope) {
    for (String reference : references) {
      if (variables.get(reference).isInput && isInComponent(reference, scope.prefix)) {
        mentioned.add(reference);
      }
    }
  }

  private void equation(Equation equation, Scope scope, List<Relation> list) {
    List<String> targets = ModelicaParser.parseTargets(equation.lhs());
    if (targets != null) {
      List<IExpr> results = ModelicaParser.parseResults(equation.rhs(), time, scope);
      if (results.size() < targets.size()) {
        throw unsupported("there aren't " + targets.size() + " values in " + equation.rhs());
      }
      for (int i = 0; i < targets.size(); i++) {
        if (!targets.get(i).isEmpty()) {
          equate(expression(targets.get(i), scope), comparedAsTruthValues(results.get(i)),
              constantElements(targets.get(i), scope), list, targets.get(i));
        }
      }
      return;
    }
    int first = list.size();
    IExpr lhs = expression(equation.lhs(), scope);
    IExpr rhs = expression(equation.rhs(), scope);
    equate(lhs, rhs,
        bothConstant(constantElements(equation.lhs(), scope),
            constantElements(equation.rhs(), scope)),
        list, equation.lhs() + " and " + equation.rhs());
    determine(list, first, scope);
  }

  /** The equations from this position on may determine the inputs of components. */
  private void determine(List<Relation> list, int first, Scope scope) {
    if (list == equations) {
      for (Relation relation : list.subList(first, list.size())) {
        determine(relation.lhs(), scope.prefix);
        determine(relation.rhs(), scope.prefix);
      }
    }
  }

  /**
   * The elements of a record which are parameters or constants. An equation between two records says
   * nothing about them.
   *
   * @return a list with a truth value for each element, <code>null</code> if the expression isn't
   *         the name of a record
   */
  private IExpr constantElements(String expression, Scope scope) {
    if (records.isEmpty() || !ModelicaParser.isReference(expression)) {
      return null;
    }
    IExpr names = ModelicaParser.parseReference(expression, time, scope);
    String first = ModelicaArrays.first(names);
    // the equation of a single parameter determines the other side
    return first == null || !records.containsKey(canonical(scope.prefix + first)) ? null
        : ModelicaArrays.map(names, id -> isConstant(canonical(scope.prefix + id)));
  }

  /**
   * The elements which are constant on both sides of an equation. A variable element of one record
   * may be the parameter of the other one.
   *
   * @param a the {@link #constantElements} of one side, <code>null</code> if they aren't known
   */
  private static IExpr bothConstant(IExpr a, IExpr b) {
    if (a == null || b == null) {
      return a == null ? b : a;
    }
    if (!a.isList() || !b.isList()) {
      return F.booleSymbol(a.isTrue() && b.isTrue());
    }
    int size = Math.min(a.argSize(), b.argSize());
    IASTAppendable flags = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      flags.append(bothConstant(((IAST) a).get(i), ((IAST) b).get(i)));
    }
    return flags;
  }

  private IExpr isConstant(String fullName) {
    List<String> names = records.get(fullName);
    if (names == null) {
      return F.booleSymbol(parameters.containsKey(fullName));
    }
    IASTAppendable flags = F.ListAlloc(names.size());
    for (String name : names) {
      String id = fullName + "." + name;
      flags.append(ModelicaArrays.map(elementNames(id, dimensionsOf(id)),
          element -> isConstant(element.toString())));
    }
    return flags;
  }

  /**
   * Add the equation of two expressions, or the ones of the elements of two arrays.
   *
   * @param constants the {@link #constantElements}, or <code>null</code>
   */
  private void equate(IExpr lhs, IExpr rhs, IExpr constants, List<Relation> list,
      String names) {
    if (constants != null && constants.isTrue()) {
      checkEqual(lhs, rhs, names);
      return;
    }
    if (!lhs.isList() && !rhs.isList()) {
      list.add(relation(lhs, rhs));
      return;
    }
    if (!lhs.isList() || !rhs.isList() || lhs.argSize() != rhs.argSize()) {
      throw unsupported("not arrays of the same size: " + names);
    }
    for (int i = 1; i < lhs.size(); i++) {
      equate(((IAST) lhs).get(i), ((IAST) rhs).get(i),
          constants == null || i >= constants.size() ? null : ((IAST) constants).get(i), list,
          names);
    }
  }

  /** Check that two constants are equal. The value of a parameter may still be changed. */
  private void checkEqual(IExpr lhs, IExpr rhs, String names) {
    boolean isConstant = Stream.of(lhs, rhs).allMatch(side -> side.isFree(
        x -> bySymbol.containsKey(x) ? !bySymbol.get(x).isConstant : byValue.containsKey(x),
        false));
    if (isConstant && Boolean.FALSE.equals(
        isTrue(F.Equal(knownValue(lhs), knownValue(rhs))))) {
      throw unsupported("different constants in " + names + ": " + knownValue(lhs) + " and "
          + knownValue(rhs));
    }
  }

  private void block(Block block, Scope scope, List<Relation> list) {
    switch (block.kind()) {
      case ASSERT -> {
        List<String> before = List.copyOf(references);
        check(block.parts().get(0).header(), time, scope);
        // an assertion doesn't determine an input
        references.clear();
        references.addAll(before);
      }
      case FOR -> repeat(block.parts().get(0).header(), block.parts().get(0), scope, list);
      case IF -> choose(block, scope, list);
    }
  }

  /**
   * Add the equations of the first branch whose condition is true. If a condition may change, or a
   * branch only has other equations for the same variables, the equations of all branches are joined.
   */
  private void choose(Block block, Scope scope, List<Relation> list) {
    if (!ModelicaParser.isJoinable(block)) {
      choose(block, false, scope, list);
      return;
    }
    int first = list.size();
    try {
      choose(block, true, scope, list);
    } catch (ArgumentTypeException notReadable) {
      // a branch may only make sense for some values of the parameters in its condition
      boolean isFixed = false;
      for (Part branch : block.parts()) {
        isFixed |= branch.header() != null && !mayChange(expression(branch.header(), scope));
      }
      if (!isFixed) {
        throw notReadable;
      }
      list.subList(first, list.size()).clear();
      choose(block, false, scope, list);
    }
  }

  private boolean mayChange(IExpr condition) {
    return !condition.isFree(byValue::containsKey, false) || !condition.isFree(time);
  }

  /** @param isJoinable whether a condition which only depends on parameters may stay open */
  private void choose(Block block, boolean isJoinable, Scope scope, List<Relation> list) {
    List<IExpr> conditions = new ArrayList<>();
    List<List<Relation>> branches = new ArrayList<>();
    String open = null;
    boolean isComplete = false;
    for (Part branch : block.parts()) {
      IExpr condition = branch.header() == null ? S.True : expression(branch.header(), scope);
      if (!mayChange(condition) && !isJoinable) {
        condition = scope.known(condition);
        if (!condition.isTrue() && !condition.isFalse()) {
          throw unsupported("not a condition: " + branch.header());
        }
      }
      Boolean value = condition.isTrue() ? Boolean.TRUE
          : condition.isFalse() ? Boolean.FALSE : scope.decide(condition);
      if (Boolean.FALSE.equals(value)) {
        continue;
      }
      boolean isLast = value != null;
      if (isLast && conditions.isEmpty()) {
        part(branch, scope, list);
        return;
      }
      List<Relation> relations = new ArrayList<>();
      scope.branch(1);
      try {
        part(branch, scope, relations);
      } finally {
        scope.branch(-1);
      }
      branches.add(relations);
      if (isLast) {
        isComplete = true;
        break;
      }
      conditions.add(condition);
      open = open == null ? branch.header() : open;
    }
    if (conditions.isEmpty()) {
      return;
    }
    if (!isComplete) {
      branches.add(List.of());
    }
    if (branches.stream().anyMatch(b -> b.size() != branches.get(0).size())) {
      throw unsupported("the branches of an if equation of " + scope.model.name()
          + " have different numbers of equations, so its condition can't change: " + open);
    }
    int first = list.size();
    list.addAll(joined(conditions, branches));
    determine(list, first, scope);
  }

  /**
   * The equations of the branches as equations which hold at any time. The ones with the same left
   * side belong together; of the other ones the differences of both sides are zero.
   */
  private static List<Relation> joined(List<IExpr> conditions, List<List<Relation>> branches) {
    List<Relation> result = new ArrayList<>();
    List<List<Relation>> rest = new ArrayList<>();
    branches.forEach(branch -> rest.add(new ArrayList<>(branch)));
    for (Relation relation : branches.get(0)) {
      List<Relation> same = rest.stream()
          .map(branch -> branch.stream().filter(r -> r.lhs().equals(relation.lhs())).findFirst()
              .orElse(null))
          .toList();
      if (same.stream().allMatch(Objects::nonNull)) {
        for (int i = 0; i < same.size(); i++) {
          rest.get(i).remove(same.get(i));
        }
        result.add(new Relation(relation.lhs(),
            choice(conditions, same.stream().map(Relation::rhs).toList())));
      }
    }
    for (int i = 0; i < rest.get(0).size(); i++) {
      int k = i;
      result.add(new Relation(F.C0, choice(conditions, rest.stream()
          .map(branch -> (IExpr) F.Subtract(branch.get(k).lhs(), branch.get(k).rhs())).toList())));
    }
    return result;
  }

  private static IExpr choice(List<IExpr> conditions, List<IExpr> values) {
    IASTAppendable cases = F.ListAlloc(conditions.size());
    for (int i = 0; i < conditions.size(); i++) {
      cases.append(F.List(values.get(i), conditions.get(i)));
    }
    return ModelicaArrays.choice(cases, values.get(values.size() - 1));
  }

  /** Add the equations of a loop for each value of the variables in its header. */
  private void repeat(String header, Part loop, Scope scope, List<Relation> list) {
    if (header.isEmpty()) {
      part(loop, scope, list);
      return;
    }
    ModelicaParser.Iterator iterator = ModelicaParser.parseIterator(header, time, scope);
    for (IExpr value : iterator.values()) {
      engine.checkTimeLimit();
      Map<String, IExpr> locals = new HashMap<>(scope.locals);
      locals.put(iterator.name(), value);
      repeat(iterator.rest(), loop, new Scope(scope.prefix, scope.model, locals), list);
    }
  }

  private void part(Part part, Scope scope, List<Relation> list) {
    part.equations().forEach(equation -> equation(equation, scope, list));
    if (!part.connections().isEmpty() && list != equations) {
      throw unsupported("a connection of " + scope.model.name()
          + " is in a branch whose condition can change");
    }
    part.connections().forEach(connection -> connect(connection, scope));
    part.blocks().forEach(block -> block(block, scope, list));
  }

  /** Check the condition of <code>assert(condition, message)</code> if it is known. */
  static void check(String arguments, IExpr time, ModelicaParser.Names names) {
    if (names.isInBranch()) {
      // the condition of the branch may never be true
      return;
    }
    IExpr condition = ModelicaParser.parseFirst(arguments, time, names);
    if (condition.isFalse() || Boolean.FALSE.equals(names.decide(condition))) {
      throw unsupported("this assertion is violated: " + arguments);
    }
  }

  private static boolean isInComponent(String fullName, String prefix) {
    return fullName.indexOf('.', prefix.length()) >= 0;
  }

  /** A model determines an input of its component if an equation or a connection sets it. */
  private void determine(IExpr side, String prefix) {
    Variable variable = byValue.get(side);
    if (variable != null && variable.isInput && isInComponent(variable.name, prefix)) {
      determined.add(variable.name);
    }
  }

  private boolean isSignal(String fullName) {
    return variables.containsKey(fullName);
  }

  private void connect(Connection connection, Scope scope) {
    connect(ModelicaParser.parseReference(connection.from(), time, scope),
        ModelicaParser.parseReference(connection.to(), time, scope), connection, scope.prefix);
  }

  /** Connect two connectors, or the elements of two arrays of connectors. */
  private void connect(IExpr from, IExpr to, Connection connection, String prefix) {
    for (IExpr side : List.of(from, to)) {
      String fullName = side.isList() ? "" : canonical(prefix + side);
      if (removed.stream().anyMatch(component -> isPartOf(fullName, component))) {
        // the connection of a component which doesn't exist
        return;
      }
    }
    if (from.isList() != to.isList() || from.isList() && from.argSize() != to.argSize()) {
      throw unsupported("the connected signals have different sizes: " + prefix
          + connection.from() + " and " + prefix + connection.to());
    }
    if (!from.isList()) {
      connect(from.toString(), to.toString(), prefix);
      return;
    }
    for (int i = 1; i < from.size(); i++) {
      connect(((IAST) from).get(i), ((IAST) to).get(i), connection, prefix);
    }
  }

  private void connect(String from, String to, String prefix) {
    boolean isFirstInside = isInside(from, prefix);
    boolean isSecondInside = isInside(to, prefix);
    String first = canonical(prefix + from);
    String second = canonical(prefix + to);
    List<String> names = connectors.get(first);
    List<String> others = connectors.get(second);
    if (names == null && others == null) {
      connectSignals(first, second, prefix);
      return;
    }
    if (names == null || others == null || !Set.copyOf(names).equals(Set.copyOf(others))) {
      throw unsupported(
          "the connectors have different variables: " + first + " and " + second);
    }
    for (String name : names) {
      String a = first + "." + name;
      String b = second + "." + name;
      if (variables.get(a).isFlow != variables.get(b).isFlow) {
        throw unsupported("only one of the connected variables is a flow: " + a + " and " + b);
      }
      if (variables.get(a).isFlow) {
        String x = lastFlow(a + (isFirstInside ? INSIDE : ""));
        String y = lastFlow(b + (isSecondInside ? INSIDE : ""));
        if (!x.equals(y)) {
          flows.put(x, y);
        }
      } else {
        connectSignals(a, b, prefix);
      }
    }
  }

  /**
   * Whether a connector in a <code>connect</code> equation is one of the model itself, which is seen
   * from the inside, and not one of its components.
   */
  private boolean isInside(String connector, String prefix) {
    for (Map.Entry<String, String> alias : aliases.entrySet()) {
      if (isPartOf(prefix + connector, alias.getKey())) {
        // the connection belongs to the model with the inner element
        String target = alias.getValue();
        String scope = target.substring(0, target.lastIndexOf('.') + 1);
        return isInside(canonical(prefix + connector).substring(scope.length()), scope);
      }
    }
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

  private void connectSignals(String from, String to, String prefix) {
    IExpr source = valueOf(variables.get(from));
    IExpr target = valueOf(variables.get(to));
    determine(source, prefix);
    determine(target, prefix);
    String a = last(from);
    String b = last(to);
    if (!a.equals(b)) {
      // a connection of two variables which are already connected says nothing new
      connected.put(a, b);
      equations.add(new Relation(target, source));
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

  private List<Relation> relations(List<Equation> changes, Scope scope) {
    List<Relation> list = new ArrayList<>();
    for (Equation change : changes) {
      equation(change, scope, list);
    }
    return list;
  }

  /**
   * The condition of an event, in which <code>edge(b)</code> and <code>change(x)</code> are the
   * conditions which become true at the same time. Each one triggers on its own.
   */
  private IExpr triggers(IExpr condition) {
    IASTAppendable triggers = F.ListAlloc();
    for (IExpr part : condition.makeList()) {
      List<IExpr> instants = new ArrayList<>();
      addInstants(instants, part);
      if (instants.stream().allMatch(Objects::nonNull)) {
        instants.forEach(triggers::append);
      } else if (part.isFree(x -> instant(x) != null, false)) {
        triggers.append(part);
      } else {
        throw unsupported("the condition of an event of " + name
            + " contains edge or change as a part of another condition");
      }
    }
    return triggers.argSize() == 1 ? triggers.arg1() : triggers;
  }

  private void addInstants(List<IExpr> instants, IExpr condition) {
    if (condition.isOr()) {
      ((IAST) condition).forEach(x -> addInstants(instants, x));
    } else {
      instants.add(condition.isAST(SAMPLE) ? condition : instant(condition));
    }
  }

  /**
   * The condition which becomes true at the instant when <code>b and not pre(b)</code>, <code>not b
   * and pre(b)</code> or <code>n <> pre(n)</code> holds.
   *
   * @return <code>null</code> for another expression
   */
  private IExpr instant(IExpr expr) {
    if (expr.isAnd()) {
      IAST and = (IAST) expr;
      for (IExpr x : and) {
        // the value before the event is the opposite one
        IExpr before = x.isNot() ? x.first() : x;
        if (before.isAST(PRE, 2)) {
          IExpr now = x.isNot() ? before.first() : engine.evaluate(F.Not(before.first()));
          if (and.exists(y -> y.equals(now) || !x.isNot() && engine.evaluate(y).equals(now))) {
            if (and.argSize() > 2) {
              throw unsupported("the condition of an event of " + name
                  + " contains edge or change as a part of another condition");
            }
            return now;
          }
        }
      }
      return null;
    }
    if (expr.isAST(S.Unequal, 3)) {
      for (int i = 1; i <= 2; i++) {
        IExpr value = ((IAST) expr).get(3 - i);
        if (((IAST) expr).get(i).equals(F.unaryAST1(PRE, value)) && byValue.containsKey(value)) {
          if (!byValue.get(value).isInteger()) {
            throw unsupported("an event of " + name + " with change of a real variable: "
                + byValue.get(value).name);
          }
          return F.unaryAST1(CHANGE, value);
        }
      }
    }
    return null;
  }

  /** An equation between two truth values is one between their numbers. */
  private Relation relation(IExpr lhs, IExpr rhs) {
    return isTruthValue(lhs) || isTruthValue(rhs) ? new Relation(number(lhs), number(rhs))
        : new Relation(lhs, rhs);
  }

  // ---------------------------------------------------------------------------- algorithms

  /**
   * Add the equations of the variables which an algorithm determines. A <code>when</code> statement
   * is an event.
   */
  private void algorithm(Algorithm algorithm, Scope scope) {
    List<Statement> whens = algorithm.statements().stream().filter(Procedure::isWhen).toList();
    List<Statement> others =
        algorithm.statements().stream().filter(s -> !Procedure.isWhen(s)).toList();
    Set<String> targets = Procedure.targets(others);
    Procedure procedure = procedure(targets, scope, false, algorithm.isInitial());
    procedure.execute(others);
    for (String target : targets) {
      List<IExpr> values = ModelicaArrays.flat(procedure.value(target));
      List<Variable> elements = elements(canonical(scope.prefix + target));
      for (int i = 0; i < values.size(); i++) {
        Variable variable = elements.get(i);
        IExpr value = values.get(i);
        if (procedure.isOpen(value)) {
          continue;
        }
        if (variable.isInteger() && !value.isFree(x -> isLast(variable, x, procedure), false)) {
          keepLastValue(variable, value, procedure, algorithm.isInitial(), scope);
        } else {
          (algorithm.isInitial() ? initialEquations : equations)
              .add(relation(valueOf(variable), value));
        }
      }
    }
    for (Statement when : whens) {
      List<Reaction> branches = new ArrayList<>();
      for (StatementBranch branch : when.branches()) {
        Set<String> assigned = Procedure.targets(branch.statements());
        assigned.stream().filter(targets::contains).findFirst().ifPresent(target -> {
          throw unsupported("an event and another statement of an algorithm determine "
              + scope.prefix + target);
        });
        Procedure event = procedure(assigned, scope, true, false);
        List<IExpr> before =
            assigned.stream().flatMap(t -> ModelicaArrays.flat(event.value(t)).stream()).toList();
        event.execute(branch.statements());
        List<Relation> assignments = new ArrayList<>();
        int i = 0;
        for (String target : assigned) {
          List<IExpr> values = ModelicaArrays.flat(event.value(target));
          List<Variable> elements = elements(canonical(scope.prefix + target));
          for (int k = 0; k < values.size(); k++) {
            if (!values.get(k).equals(before.get(i++))) {
              assignments.add(relation(valueOf(elements.get(k)), values.get(k)));
            }
          }
        }
        branches.add(new Reaction(triggers(expression(branch.header(), scope)), assignments, List.of(),
            false));
      }
      reactions.add(branches);
    }
  }

  /**
   * Add the events of an Integer or Boolean variable which an algorithm sets only in some branches. In
   * the other ones it keeps its last value, or its start value at the start. A fixed start value
   * is the last one before the start, too: a branch which is active then sets the variable.
   *
   * @param value a tree of <code>If</code> expressions
   */
  private void keepLastValue(Variable variable, IExpr value, Procedure procedure,
      boolean isInitial, Scope scope) {
    if (isInitial) {
      initialEquations.add(relation(valueOf(variable), replace(value,
          x -> isLast(variable, x, procedure) ? startOf(variable) : F.NIL)));
    } else {
      IExpr start = F.unaryAST1(START, valueOf(variable));
      IExpr last = variable.isBoolean() ? F.Greater(start, F.C1D2) : start;
      initialEquations.add(new Relation(start, number(
          replace(value, x -> isLast(variable, x, procedure) ? last : F.NIL))));
      addChanges(variable, value, List.of(), procedure, scope);
    }
  }

  private static IExpr startOf(Variable variable) {
    return variable.start != null ? variable.start : variable.isBoolean() ? S.False : F.C0;
  }

  /** The last value of a variable between two events, which is a truth value for a Boolean one. */
  private IExpr lastOf(Variable variable) {
    IExpr value = valueOf(variable);
    return variable.isBoolean() ? F.Greater(value, F.C1D2) : value;
  }

  /** Whether an expression stands for the last value of a variable. */
  private boolean isLast(Variable variable, IExpr expr, Procedure procedure) {
    return procedure.isOpen(expr) || expr.equals(lastOf(variable));
  }

  private void addChanges(Variable variable, IExpr value, List<IExpr> conditions,
      Procedure procedure, Scope scope) {
    if (isLast(variable, value, procedure)) {
      return;
    }
    if (value.isAST(S.Piecewise, 3) && value.first().isList()) {
      // an if expression in a statement
      IExpr choices = value.second();
      IAST cases = (IAST) value.first();
      for (int i = cases.argSize(); i > 0; i--) {
        choices = F.If(cases.get(i).second(), cases.get(i).first(), choices);
      }
      addChanges(variable, choices, conditions, procedure, scope);
      return;
    }
    if (value.isAST(S.If, 4)) {
      IAST choice = (IAST) value;
      List<IExpr> first = new ArrayList<>(conditions);
      first.add(choice.arg1());
      addChanges(variable, choice.arg2(), first, procedure, scope);
      List<IExpr> second = new ArrayList<>(conditions);
      second.add(F.Not(choice.arg1()));
      addChanges(variable, choice.arg3(), second, procedure, scope);
      return;
    }
    if (!value.isFree(byValue::containsKey, false) || !value.isFree(time)) {
      throw unsupported("an algorithm of " + scope.model.name() + " may keep the last value of "
          + variable.name + ", so its other values have to be constant: " + value);
    }
    IASTAppendable condition = F.ast(S.And, conditions.size());
    conditions.forEach(condition::append);
    reactions.add(List.of(new Reaction(triggers(condition.oneIdentity0()),
        List.of(relation(valueOf(variable), value)), List.of(), false)));
  }

  /**
   * A procedure for statements which change variables of the model.
   *
   * @param isEvent whether the variables have the values before the event at the start; otherwise
   *        they have their start values, or their last ones if they only change in events
   * @param isInitial whether the statements belong to the start of the simulation
   */
  private Procedure procedure(Set<String> targets, Scope scope, boolean isEvent,
      boolean isInitial) {
    Procedure procedure =
        new Procedure("an algorithm of " + scope.model.name(), scope, time,
            this::comparedAsTruthValues, engine);
    for (String target : targets) {
      String fullName = canonical(scope.prefix + target);
      if (target.indexOf('.') >= 0
          || !variables.containsKey(fullName) && !arrays.containsKey(fullName)
          || elements(fullName).stream().anyMatch(Objects::isNull)) {
        throw unsupported("not a variable which an algorithm can change: " + fullName);
      }
      Iterator<Variable> elements = elements(fullName).iterator();
      IExpr value = ModelicaArrays.map(scope.valueOf(target), x -> {
        Variable variable = elements.next();
        if (isEvent) {
          return scope.apply(variable.name.substring(scope.prefix.length()),
              ModelicaParser.Names.PRE);
        }
        // between two events the last value is the current one
        return variable.isInteger()
            ? procedure.keptValue(variable.name,
                isInitial ? startOf(variable) : lastOf(variable))
            : procedure.openValue(variable.name, startOf(variable));
      });
      // an array may have no elements
      boolean isInteger = elements(fullName).stream().anyMatch(Variable::isInteger);
      procedure.declare(target, isInteger ? "Integer" : "Real", arrays.get(fullName), value);
    }
    return procedure;
  }

  /**
   * The declaration of an element.
   *
   * @param scope the names which are known where it is declared
   * @param valueScope the names which are known where it gets its value: this may be an
   *        <code>extends</code> clause
   */
  private record Member(Declaration declaration, ModelNames scope, ModelNames valueScope) {
  }

  /** The statements of a function, and the names which are known around them. */
  private record Body(List<Statement> statements, ModelNames scope) {
  }

  /** The elements of a function or record by their names, the inherited ones first. */
  private Map<String, Member> members(SystemModel function) {
    Map<String, Member> members = new LinkedHashMap<>();
    addMembers(members, function, 0);
    return members;
  }

  private void addMembers(Map<String, Member> members, SystemModel function, int depth) {
    if (!function.isParsed()) {
      throw unsupported("the source code of " + function.name()
          + " has elements which can't be simulated");
    }
    if (depth > MAX_DEPTH) {
      throw unsupported("the model " + function.name() + " extends itself");
    }
    SystemModel model = function;
    ModelNames scope = new ModelNames(model);
    for (Extension extension : model.extendsModels()) {
      addMembers(members, find(extension.model(), model,
          "the model " + extension.model() + " isn't loaded"), depth + 1);
      extension.modifiers().forEach((key, value) -> {
        Member member = members.get(key);
        if (member != null) {
          members.put(key,
              new Member(member.declaration().withValue(value), member.scope(), scope));
        }
      });
    }
    // the ones of a record whose elements are parameters
    model.parameters().forEach(d -> members.put(d.baseName(), new Member(d, scope, scope)));
    registry.elements(model).forEach(d -> members.put(d.baseName(), new Member(d, scope, scope)));
  }

  /** The algorithm of a function or of one which it extends, <code>null</code> without one. */
  private Body body(SystemModel function, int depth) {
    if (!function.algorithms().isEmpty()) {
      return new Body(
          function.algorithms().stream().flatMap(a -> a.statements().stream()).toList(),
          new ModelNames(function));
    }
    for (Extension extension : function.extendsModels()) {
      SystemModel base = depth > MAX_DEPTH ? null : registry.find(extension.model(), function);
      Body body = base == null ? null : body(base, depth + 1);
      if (body != null) {
        return body;
      }
    }
    return null;
  }

  /**
   * The values of the outputs of a function, or the value of a record which is made by its name.
   *
   * @return <code>null</code> if there is no such function
   */
  private List<IExpr> call(String functionName, List<IExpr> arguments, Map<String, IExpr> named,
      SystemModel scope) {
    SystemModel function = registry.find(functionName, scope);
    if (function == null || !function.isFunction() && !function.isRecord()) {
      return null;
    }
    if (calls >= MAX_CALLS) {
      throw unsupported("the calls of the function " + function.name() + " are nested too deeply");
    }
    engine.checkTimeLimit();
    calls++;
    try {
      return call(function, arguments, named);
    } finally {
      calls--;
    }
  }

  private List<IExpr> call(SystemModel function, List<IExpr> arguments,
      Map<String, IExpr> named) {
    Map<String, Member> members = members(function);
    List<Member> inputs = members.values().stream()
        .filter(m -> function.isRecord() || m.declaration().prefix().equals("input")).toList();
    if (arguments.size() > inputs.size()) {
      throw unsupported("the function " + function.name() + " has only " + inputs.size()
          + " arguments");
    }
    Map<String, IExpr> values = new HashMap<>(named);
    for (int i = 0; i < arguments.size(); i++) {
      if (values.put(inputs.get(i).declaration().baseName(), arguments.get(i)) != null) {
        throw unsupported("an argument of " + function.name() + " is given twice: "
            + inputs.get(i).declaration().baseName());
      }
    }
    for (Member input : inputs) {
      String id = input.declaration().baseName();
      IExpr value = values.get(id);
      boolean isVectorized = value != null && value.isList() && input.declaration().size() == null
          && SystemModel.isVariableType(input.declaration().type());
      if (isVectorized) {
        return elementwise(function, inputs, values, value.argSize());
      }
    }
    Procedure procedure = new Procedure("the function " + function.name(),
        new ModelNames(function), time, this::comparedAsTruthValues, engine);
    List<String> open = new ArrayList<>(members.keySet());
    for (Member input : inputs) {
      Declaration declaration = input.declaration();
      String id = declaration.baseName();
      open.remove(id);
      IExpr value = values.remove(id);
      if (value == null) {
        if (declaration.value() == null) {
          throw unsupported("the argument " + id + " of " + function.name() + " has no value");
        }
        procedure.setOuter(input.valueScope());
        value = procedure.evaluate(stripped(declaration.value()));
      }
      procedure.setOuter(input.scope());
      int[] dimensions = null;
      if (declaration.size() != null) {
        dimensions = ModelicaParser.parseSize(declaration.size(), time, procedure.names());
        int[] actual = ModelicaArrays.dimensions(value);
        for (int i = 0; i < dimensions.length; i++) {
          if (dimensions[i] < 0 && actual != null && i < actual.length) {
            dimensions[i] = actual[i];
          }
        }
        if (!isArray(value, dimensions, declaration)) {
          throw unsupported("not an array with the size of the argument " + id + " of "
              + function.name() + ": " + value);
        }
      }
      addMembers(procedure, id, declaration, input.scope().model, 0);
      procedure.declare(id, declaration.type(), dimensions, value);
    }
    if (!values.isEmpty()) {
      throw unsupported("the function " + function.name() + " has no argument "
          + values.keySet().iterator().next());
    }
    if (function.isRecord()) {
      IASTAppendable record = F.ListAlloc();
      members.keySet().forEach(id -> record.append(procedure.result(id)));
      return List.of(record);
    }
    for (String id : open) {
      declareLocal(members.get(id), procedure);
    }
    Body body = body(function, 0);
    if (body == null) {
      throw unsupported("the function " + function.name() + " has no algorithm");
    }
    procedure.setOuter(body.scope());
    procedure.execute(body.statements());
    List<IExpr> results = members.values().stream().map(Member::declaration)
        .filter(d -> d.prefix().equals("output")).map(d -> procedure.result(d.baseName()))
        .toList();
    if (results.isEmpty()) {
      throw unsupported("the function " + function.name() + " has no output");
    }
    return results;
  }

  private static boolean isArray(IExpr value, int[] dimensions, Declaration variable) {
    return SystemModel.isVariableType(variable.type())
        ? ModelicaArrays.hasDimensions(value, dimensions, 0)
        : ModelicaArrays.isArray(value, dimensions, 0);
  }

  private static String stripped(String value) {
    return value.startsWith(Declaration.EACH) ? value.substring(Declaration.EACH.length()) : value;
  }

  /** Declare an output or a protected variable of a function. */
  private void declareLocal(Member local, Procedure procedure) {
    Declaration variable = local.declaration();
    String id = variable.baseName();
    addMembers(procedure, id, variable, local.scope().model, 0);
    procedure.setOuter(local.valueScope());
    IExpr value = variable.value() == null ? null : procedure.evaluate(variable.value());
    procedure.setOuter(local.scope());
    int[] dimensions = null;
    if (variable.size() != null) {
      dimensions = ModelicaParser.parseSize(variable.size(), time, procedure.names());
      int[] actual = value == null ? null : ModelicaArrays.dimensions(value);
      for (int i = 0; i < dimensions.length; i++) {
        if (dimensions[i] < 0) {
          if (actual == null || i >= actual.length) {
            throw unsupported("the size of the array " + id + " isn't known");
          }
          dimensions[i] = actual[i];
        }
      }
      if (value == null) {
        value = ModelicaArrays.map(ModelicaArrays.fill(F.C0, dimensions),
            x -> openValue(local, procedure, 0));
      } else if (!isArray(value, dimensions, variable)) {
        throw unsupported("not the values of " + id + ": " + value);
      }
    }
    procedure.declare(id, variable.type(), dimensions,
        value == null ? openValue(local, procedure, 0) : value);
  }

  /** The value of a single variable before the first statement, a list for a record. */
  private IExpr openValue(Member local, Procedure procedure, int depth) {
    Declaration variable = local.declaration();
    if (SystemModel.isVariableType(variable.type())) {
      return procedure.openValue(variable.baseName(), null);
    }
    SystemModel record = registry.find(variable.type(), local.scope().model);
    if (record == null || !record.isRecord() || depth > MAX_DEPTH) {
      throw unsupported("a variable of a function can't be a " + variable.type() + ": "
          + variable.baseName());
    }
    IASTAppendable value = F.ListAlloc();
    for (Member member : members(record).values()) {
      Declaration declaration = member.declaration();
      if (declaration.value() != null) {
        value.append(knownValue(ModelicaParser.parseExpression(stripped(declaration.value()), time,
            member.valueScope())));
      } else if (declaration.size() == null) {
        value.append(openValue(member, procedure, depth + 1));
      } else {
        value.append(ModelicaArrays.map(
            ModelicaArrays.fill(F.C0,
                ModelicaParser.parseSize(declaration.size(), time, member.scope())),
            x -> openValue(member, procedure, depth + 1)));
      }
    }
    return value;
  }

  /** Tell a procedure the names of the elements of a record. */
  private void addMembers(Procedure procedure, String path, Declaration variable,
      SystemModel scope, int depth) {
    SystemModel record = SystemModel.isVariableType(variable.type()) ? null
        : registry.find(variable.type(), scope);
    if (record != null && record.isRecord() && depth <= MAX_DEPTH) {
      Map<String, Member> members = members(record);
      String array = path + (variable.size() == null ? "" : "[]");
      procedure.setMembers(array, List.copyOf(members.keySet()));
      members.forEach((id, member) -> addMembers(procedure, array + "." + id,
          member.declaration(), member.scope().model, depth + 1));
    }
  }

  /** Apply a function of single values to each element of its arguments. */
  private List<IExpr> elementwise(SystemModel function, List<Member> inputs,
      Map<String, IExpr> arguments, int size) {
    IASTAppendable result = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      Map<String, IExpr> values = new HashMap<>(arguments);
      for (Member input : inputs) {
        String id = input.declaration().baseName();
        IExpr value = arguments.get(id);
        if (value != null && value.isList() && input.declaration().size() == null) {
          if (value.argSize() != size) {
            throw unsupported("the arguments of " + function.name() + " have different sizes");
          }
          values.put(id, ((IAST) value).get(i));
        }
      }
      List<IExpr> results = call(function, List.of(), values);
      if (results.size() > 1) {
        throw unsupported("the function " + function.name() + " needs single values");
      }
      result.append(results.get(0));
    }
    return List.of(result);
  }

  // ---------------------------------------------------------------------------- expressions

  /** The names in a class which is no part of the model: constants and functions. */
  private class ModelNames implements ModelicaParser.Names {
    final SystemModel model;

    ModelNames(SystemModel model) {
      this.model = model;
    }

    @Override
    public IExpr apply(String reference, int order) {
      IExpr constant = order > 0 ? null : constant(reference, model);
      if (constant == null) {
        throw unsupported(model.name() + " needs the value of " + reference
            + ", which isn't a constant");
      }
      return constant;
    }

    @Override
    public IExpr local(String id) {
      IExpr constant = constant(id, model);
      return constant != null && constant.isList() ? constant : null;
    }

    @Override
    public IExpr known(IExpr expr) {
      return knownValue(expr);
    }

    @Override
    public Boolean decide(IExpr condition) {
      if (!isClosed(condition)) {
        return null;
      }
      return isTrue(condition);
    }

    @Override
    public void branch(int change) {
      branches += change;
    }

    @Override
    public boolean isInBranch() {
      return branches > 0;
    }

    @Override
    public List<IExpr> call(String function, List<IExpr> arguments, Map<String, IExpr> named) {
      return FlatModel.this.call(function, arguments, named, model);
    }

    @Override
    public IExpr sample(IExpr start, IExpr interval, IExpr t) {
      return F.binaryAST2(SAMPLE, start, interval);
    }
  }

  /** The names in the model or one of its components. */
  private final class Scope extends ModelNames {
    /** The name of the component with a dot at the end, or the empty string. */
    private final String prefix;
    /** The values of the variables of the loops. */
    private final Map<String, IExpr> locals;

    Scope(String prefix, SystemModel model, Map<String, IExpr> locals) {
      super(model);
      this.prefix = prefix;
      this.locals = locals;
    }

    @Override
    public IExpr local(String id) {
      IExpr value = locals.get(id);
      if (value != null) {
        return value;
      }
      String fullName = canonical(prefix + id);
      return variables.containsKey(fullName) || parameters.containsKey(fullName)
          || components.contains(fullName) ? null : super.local(id);
    }

    @Override
    public int[] dimensions(String id) {
      return locals.containsKey(id) ? null : dimensionsOf(prefix + id);
    }

    /** The value of an element, which is a list for an array. */
    IExpr valueOf(String id) {
      return ModelicaParser.parseExpression(id, time, this);
    }

    @Override
    public IExpr apply(String reference, int order) {
      String fullName = canonical(prefix + reference);
      Variable variable = variables.get(fullName);
      if (variable == null) {
        Parameter parameter = parameters.get(fullName);
        if (parameter != null && order <= 0) {
          return parameter.known != null ? parameter.known : parameter.symbol;
        }
        List<String> names = records.get(fullName);
        if (names != null && parameter == null) {
          IASTAppendable record = F.ListAlloc(names.size());
          for (String name : names) {
            // an element may be an array
            String id = reference + "." + name;
            record.append(ModelicaArrays.map(elementNames(id, dimensions(id)),
                element -> apply(element.toString(), order)));
          }
          return record;
        }
        IExpr constant = parameter == null && order <= 0 ? constant(reference, model) : null;
        if (constant == null) {
          throw unsupported("the model " + name + " has no variable " + fullName);
        }
        return constant;
      }
      references.add(fullName);
      if (order > 0) {
        return F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), variable.symbol), time);
      }
      IExpr value = FlatModel.this.valueOf(variable);
      if (variable.isBoolean()) {
        value = F.Greater(value, F.C1D2);
      }
      return order == PRE ? F.unaryAST1(FlatModel.PRE, value) : value;
    }
  }

  /**
   * Replace the parts of an expression. An exception of the function isn't caught, unlike in
   * {@link F#subst(IExpr, java.util.function.Function)}.
   */
  static IExpr replace(IExpr expr, UnaryOperator<IExpr> function) {
    return expr.accept(new VisitorReplaceAll(function)).orElse(expr);
  }

  /** The value of a condition, <code>null</code> if it isn't known. */
  private Boolean isTrue(IExpr condition) {
    IExpr value = engine.evaluate(condition);
    return value.isTrue() ? Boolean.TRUE : value.isFalse() ? Boolean.FALSE : null;
  }

  /** Read a value which doesn't belong to the branches around the current expression. */
  private IExpr outsideOfBranches(Supplier<IExpr> reader) {
    int outer = branches;
    branches = 0;
    try {
      return reader.get();
    } finally {
      branches = outer;
    }
  }

  /** Whether an expression contains no variable or parameter. */
  private static boolean isClosed(IExpr expr) {
    return expr.isFree(x -> x.isSymbol() && !x.isBuiltInSymbol(), true);
  }

  /** The value of an expression with the values of the parameters in it. */
  private IExpr knownValue(IExpr expr) {
    if (expr.isInteger() || expr.isTrue() || expr.isFalse()) {
      return expr;
    }
    IExpr value = engine.evaluate(replace(expr, x -> {
      Parameter parameter = bySymbol.get(x);
      return parameter == null ? F.NIL : knownValue(parameter);
    }));
    if (!isClosed(value)) {
      throw unsupported("not a value which is known before the simulation: " + expr);
    }
    return value;
  }

  private IExpr knownValue(Parameter parameter) {
    if (parameter.known == null) {
      IExpr value = parameter.value();
      for (Map.Entry<IExpr, IExpr> entry : given.entrySet()) {
        if (Simulation.nameOf(entry.getKey(), Set.of(parameter.name), engine) != null) {
          value = entry.getValue();
        }
      }
      if (value == null) {
        throw unsupported("the parameter " + parameter.name + " has no value");
      }
      if (parameter.isRead) {
        throw unsupported("the parameter " + parameter.name + " depends on itself");
      }
      parameter.isRead = true;
      parameter.known = knownValue(value);
    }
    return parameter.known;
  }

  /**
   * The value of a constant which one of the packages around a model declares.
   *
   * @param reference the name, which may have numbers as subscripts at the end
   * @return <code>null</code> if there is no such constant
   */
  private IExpr constant(String reference, SystemModel scope) {
    if (reference.endsWith("]")) {
      int bracket = reference.lastIndexOf('[');
      IExpr array = constant(reference.substring(0, bracket), scope);
      List<IExpr> subscripts = new ArrayList<>();
      for (String subscript : reference.substring(bracket + 1, reference.length() - 1)
          .split(",")) {
        subscripts.add(F.ZZ(Integer.parseInt(subscript)));
      }
      return array == null ? null : ModelicaArrays.part(array, subscripts);
    }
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
    IExpr value = outsideOfBranches(() -> comparedAsTruthValues(
        ModelicaParser.parseExpression(text, time, new ModelNames(constant.model()))));
    constants.put(constant.name(), value);
    return value;
  }

  private IExpr expression(String text, Scope scope) {
    return comparedAsTruthValues(ModelicaParser.parseExpression(stripped(text), time, scope));
  }

  /**
   * Write <code>b1 == b2</code> and <code>b1 <> b2</code> for truth values with <code>And, Or</code>
   * and <code>Not</code>. The difference of their numbers would be zero in whole intervals, where
   * an event has no single time.
   */
  private IExpr comparedAsTruthValues(IExpr expr) {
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
  private IExpr number(IExpr expr) {
    if (expr.isAST(S.Greater, 3) && expr.second().equals(F.C1D2)
        && byValue.containsKey(expr.first()) && byValue.get(expr.first()).isBoolean()) {
      return expr.first();
    }
    if (expr.isAST(PRE, 2)) {
      return F.unaryAST1(PRE, number(expr.first()));
    }
    return zeroOrOne(expr);
  }
}
