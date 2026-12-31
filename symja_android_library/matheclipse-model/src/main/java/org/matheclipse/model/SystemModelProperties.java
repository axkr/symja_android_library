package org.matheclipse.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.SystemModel.Algorithm;
import org.matheclipse.model.SystemModel.Block;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Part;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;

/**
 * The properties <code>SystemModel("name")("property")</code> as expressions, which are read from
 * the Modelica text of the model. Variables and parameters are symbols with their Modelica names,
 * parts of components such as <code>"r.R"</code> are strings.
 *
 * <p>
 * A property which can't be given for this model is <code>Missing("NotAvailable")</code>.
 */
final class SystemModelProperties {

  private final SystemModel model;
  private final SystemModelRegistry registry;
  private final EvalEngine engine;
  private final IExpr time;

  private final Set<String> variables = new HashSet<>();
  private final Map<String, IExpr> symbols = new HashMap<>();

  /** The names of all variables and parameters. */
  private final Set<String> names = new HashSet<>();

  /** The names of the user symbols in {@link #symbols}. */
  private final Set<String> used = new HashSet<>();

  private final Map<String, Supplier<IExpr>> properties = new LinkedHashMap<>();

  /**
   * @param timeVariable the independent variable in the equations, <code>F.NIL</code> for
   *        <code>t</code>
   */
  SystemModelProperties(SystemModel original, SystemModelRegistry registry, IExpr timeVariable,
      EvalEngine engine) {
    // the type of a variable may be a loaded one
    this.model = registry.withVariables(original);
    this.registry = registry;
    this.engine = engine;
    model.variables().forEach(v -> variables.add(v.baseName()));
    names.addAll(variables);
    model.parameters().forEach(p -> names.add(p.baseName()));
    if (timeVariable.isPresent()) {
      this.time = timeVariable;
    } else {
      this.time = symbol(names.contains("t") ? "time" : "t");
    }

    properties.put("ModelName", () -> F.stringx(model.name()));
    properties.put("Description", () -> F.stringx(model.description()));
    properties.put("Specialization", () -> F.stringx(model.specialization()));
    properties.put("ModelicaString", () -> F.stringx(original.toModelica()));
    properties.put("ModelicaDisplay",
        () -> F.Cell(F.stringx(original.toModelica()), F.stringx("Program")));
    parsed("Balanced", () -> {
      Optional<Boolean> isBalanced = model.isBalanced();
      return isBalanced.isPresent() ? F.booleSymbol(isBalanced.get()) : notAvailable();
    });
    parsed("SimulationSettings", this::simulationSettings);
    parsed("SystemEquations", this::systemEquations);
    parsed("InitialEquations", this::initialEquations);
    parsed("SystemVariables", () -> variables(v -> !v.isInput()));
    parsed("StateVariables", () -> {
      Set<String> states = states();
      return variables(v -> states.contains(v.baseName()));
    });
    parsed("AlgebraicVariables", () -> {
      Set<String> states = states();
      return variables(v -> !v.isInput() && !states.contains(v.baseName()));
    });
    parsed("DiscreteVariables", () -> variables(Declaration::isDiscrete));
    parsed("InputVariables", () -> variables(Declaration::isInput));
    parsed("OutputVariables", () -> variables(Declaration::isOutput));
    parsed("InitialValues", () -> {
      IASTAppendable list = F.ListAlloc();
      for (Declaration v : model.variables()) {
        if (v.modifiers().containsKey("start")) {
          list.append(F.Rule(symbol(v.baseName()), expression(v.modifiers().get("start"))));
        }
      }
      return list;
    });
    parsed("ParameterNames", () -> {
      IASTAppendable list = F.ListAlloc();
      model.parameters().forEach(p -> list.append(symbol(p.baseName())));
      return list;
    });
    parsed("ParameterValues", this::parameterValues);
    parsed("Components", () -> {
      IASTAppendable list = F.ListAlloc();
      model.components()
          .forEach(c -> list.append(F.Element(F.stringx(c.name()), F.stringx(c.type()))));
      return list;
    });
    parsed("Connections", () -> {
      if (model.blocks().stream().anyMatch(SystemModelProperties::hasConnections)) {
        // the ones in loops and branches depend on the values of parameters
        return notAvailable();
      }
      IASTAppendable list = F.ListAlloc();
      model.connections()
          .forEach(c -> list.append(F.Rule(F.stringx(c.from()), F.stringx(c.to()))));
      return list;
    });
    parsed("ExtendsModels", () -> {
      IASTAppendable list = F.ListAlloc();
      model.extendsModels().forEach(e -> {
        SystemModel base = registry.find(e.model(), model);
        list.append(base == null ? F.stringx(e.model()) : reference(base));
      });
      return list;
    });
  }

  /** The expression <code>SystemModel("name")</code>. */
  static IAST reference(SystemModel model) {
    return F.unaryAST1(S.SystemModel, F.stringx(model.name()));
  }

  private static IExpr notAvailable() {
    return F.Missing("NotAvailable");
  }

  /** A property which isn't known if the source code couldn't be read completely. */
  private void parsed(String name, Supplier<IExpr> property) {
    properties.put(name, () -> {
      if (!model.isParsed()) {
        return notAvailable();
      }
      try {
        return property.get();
      } catch (ArgumentTypeException noSymjaForm) {
        return notAvailable();
      }
    });
  }

  /** The value of a property, {@link F#NIL} if there is no property of this name. */
  @AllowNIL
  IExpr get(String name) {
    if (name.equals("Properties")) {
      IASTAppendable list = F.ListAlloc();
      properties.keySet().forEach(p -> list.append(F.stringx(p)));
      list.append(F.stringx("PropertyAssociation"));
      return list;
    }
    if (name.equals("PropertyAssociation")) {
      IASTAppendable list = F.ListAlloc();
      properties.forEach((p, value) -> list.append(F.Rule(F.stringx(p), value.get())));
      return F.assoc(list);
    }
    Supplier<IExpr> property = properties.get(name);
    return property == null ? F.NIL : property.get();
  }

  /**
   * The elements of a list property whose variable, parameter or component has a Modelica name
   * which matches the string pattern.
   */
  @AllowNIL
  IExpr get(String name, IExpr pattern) {
    IExpr value = get(name);
    if (!value.isList()) {
      return value;
    }
    return ((IAST) value).select(x -> {
      IExpr key = x.isRuleAST() || x.isAST(S.Element, 3) ? x.first() : x;
      if (key.isAST(S.SystemModel, 2)) {
        key = key.first();
      }
      return matches(modelicaName(key), pattern, engine);
    });
  }

  static boolean matches(String name, IExpr pattern, EvalEngine engine) {
    return engine.evalTrue(F.binaryAST2(S.StringMatchQ, F.stringx(name), pattern));
  }

  private String modelicaName(IExpr key) {
    for (Map.Entry<String, IExpr> entry : symbols.entrySet()) {
      if (entry.getValue().equals(key)) {
        return entry.getKey();
      }
    }
    return key.toString();
  }

  // ------------------------------------------------------------------------------- the text

  private IExpr symbol(String name) {
    return symbols.computeIfAbsent(name, n -> {
      if (n.indexOf('.') >= 0 || n.indexOf('[') >= 0) {
        return F.stringx(n);
      }
      ISymbol symbol = F.symbol(n, engine);
      // the relaxed syntax reads names which differ only in their case as one symbol
      String symbolName = symbol.getSymbolName();
      boolean isOther = !symbolName.equals(n) && (names.contains(symbolName)
          || used.contains(symbolName));
      // a variable may also have the name of a built-in symbol
      if (symbol.isBuiltInSymbol() || isOther) {
        return registry.symbolFor(n);
      }
      used.add(symbolName);
      return symbol;
    });
  }

  private IExpr expression(String text) {
    return ModelicaParser.parseExpression(text, time, (name, order) -> {
      int bracket = name.indexOf('[');
      if (bracket >= 0 && names.contains(name.substring(0, bracket))) {
        // the array is one function of the time
        throw new ArgumentTypeException("not a whole array: " + name);
      }
      IExpr symbol = symbol(name);
      if (!variables.contains(name)) {
        if (order > 0) {
          throw new ArgumentTypeException("not a variable: " + name);
        }
        return symbol;
      }
      return order <= 0 ? F.unaryAST1(symbol, time)
          : F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), symbol), time);
    });
  }

  private IExpr equation(Equation equation) {
    return F.Equal(engine.evaluate(expression(equation.lhs())),
        engine.evaluate(expression(equation.rhs())));
  }

  private IExpr variables(java.util.function.Predicate<Declaration> condition) {
    IASTAppendable list = F.ListAlloc();
    model.variables().stream().filter(condition).forEach(v -> list.append(symbol(v.baseName())));
    return list;
  }

  /** The variables whose derivative occurs in the equations. */
  private Set<String> states() {
    Set<String> states = new HashSet<>();
    addStates(states, model.allEquations());
    model.blocks().forEach(block -> addStates(states, block));
    model.algorithms().forEach(algorithm -> addStatesOf(states, algorithm.statements()));
    return states;
  }

  private static void addStates(Set<String> states, List<Equation> equations) {
    for (Equation equation : equations) {
      states.addAll(ModelicaParser.derivatives(equation.lhs()));
      states.addAll(ModelicaParser.derivatives(equation.rhs()));
    }
  }

  private static void addStates(Set<String> states, Block block) {
    for (Part part : block.parts()) {
      addStates(states, part.equations());
      part.blocks().forEach(inner -> addStates(states, inner));
    }
  }

  private static void addStatesOf(Set<String> states, List<Statement> statements) {
    for (Statement statement : statements) {
      if (statement.value() != null) {
        states.addAll(ModelicaParser.derivatives(statement.value()));
      }
      for (StatementBranch branch : statement.branches()) {
        if (branch.header() != null) {
          states.addAll(ModelicaParser.derivatives(branch.header()));
        }
        addStatesOf(states, branch.statements());
      }
    }
  }

  static boolean hasConnections(Block block) {
    return block.parts().stream().anyMatch(part -> !part.connections().isEmpty()
        || part.blocks().stream().anyMatch(SystemModelProperties::hasConnections));
  }

  private IExpr systemEquations() {
    List<Equation> others = model.blockEquations(false);
    if (!model.components().isEmpty() || !model.extendsModels().isEmpty() || others == null
        || !model.algorithms().stream().allMatch(Algorithm::isInitial)
        || model.events().stream().flatMap(event -> event.branches().stream())
            .anyMatch(branch -> !branch.blocks().isEmpty())) {
      // the other equations are in the models of the components, in loops or algorithms
      return notAvailable();
    }
    IASTAppendable list = F.ListAlloc();
    model.allEquations().forEach(e -> list.append(equation(e)));
    others.forEach(e -> list.append(equation(e)));
    for (Event event : model.events()) {
      for (Branch branch : event.branches()) {
        list.append(whenEvent(branch));
      }
    }
    return list;
  }

  private IExpr whenEvent(Branch branch) {
    // WhenEvent holds its arguments
    IExpr condition = engine.evaluate(expression(branch.condition()));
    if (condition.isList()) {
      condition = ((IAST) condition).apply(S.Or);
    }
    IASTAppendable actions = F.ListAlloc();
    for (List<Equation> changes : List.of(branch.assignments(), branch.reinits())) {
      for (Equation change : changes) {
        if (!change.rhs().equals("pre(" + change.lhs() + ")")) {
          actions.append(F.Rule(expression(change.lhs()),
              engine.evaluate(expression(change.rhs()))));
        }
      }
    }
    if (branch.terminate() != null) {
      actions.append(F.stringx("StopIntegration"));
    }
    return F.binaryAST2(S.WhenEvent, condition,
        actions.argSize() == 1 ? actions.arg1() : actions);
  }

  /** The start values which are fixed, and the initial equations, at the start time. */
  private IExpr initialEquations() {
    String startTime = model.experiment().getOrDefault("StartTime", "0");
    IExpr start = engine.evaluate(expression(startTime));
    IASTAppendable list = F.ListAlloc();
    List<Equation> others = model.blockEquations(true);
    if (others == null || model.algorithms().stream().anyMatch(Algorithm::isInitial)) {
      // the other equations are in loops or algorithms
      return notAvailable();
    }
    for (Declaration v : model.variables()) {
      if (v.modifiers().containsKey("start") && isFixed(v)) {
        list.append(F.Equal(F.unaryAST1(symbol(v.baseName()), start),
            expression(v.modifiers().get("start"))));
      }
    }
    for (Equation equation : model.initialEquations()) {
      list.append(F.subst(equation(equation), time, start));
    }
    others.forEach(e -> list.append(F.subst(equation(e), time, start)));
    return list;
  }

  /** Whether the start value of a variable, or the ones of all elements of an array, are fixed. */
  private boolean isFixed(Declaration variable) {
    String fixed = variable.modifiers().get("fixed");
    if (fixed == null) {
      return false;
    }
    List<IExpr> flags = ModelicaArrays.flat(expression(fixed));
    if (flags.stream().anyMatch(IExpr::isTrue) && !flags.stream().allMatch(IExpr::isTrue)) {
      throw new ArgumentTypeException("only some start values are fixed: " + variable.name());
    }
    return !flags.isEmpty() && flags.get(0).isTrue();
  }

  private IExpr parameterValues() {
    IASTAppendable list = F.ListAlloc();
    for (Declaration p : model.parameters()) {
      if (p.value() != null) {
        list.append(F.Rule(symbol(p.baseName()), expression(p.value())));
      }
    }
    for (Declaration component : model.components()) {
      component.modifiers().forEach((name, value) -> list
          .append(F.Rule(F.stringx(component.name() + "." + name),
              name.contains(SystemModel.REDECLARE) ? F.stringx(value) : expression(value))));
    }
    return list;
  }

  private IExpr simulationSettings() {
    IASTAppendable list = F.ListAlloc();
    model.experiment().forEach((key, value) -> list
        .append(F.Rule(F.stringx(SystemModelEditor.SETTING_NAMES.get(key)), expression(value))));
    return list;
  }
}
