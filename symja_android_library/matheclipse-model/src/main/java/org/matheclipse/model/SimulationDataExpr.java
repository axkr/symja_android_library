package org.matheclipse.model;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ASTFunctionDataExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;

/**
 * The result <code>SystemModelSimulationData(...)</code> of a simulation: the functions of the
 * time for the variables, and what the model was simulated with.
 */
public final class SimulationDataExpr extends ASTFunctionDataExpr {

  private static final long serialVersionUID = 1L;

  private static final int NAME = 1, INTERVAL = 2, VARIABLES = 3, PARAMETERS = 4, STATES = 5,
      PLOTTED = 6, EVENTS = 7, SAMPLES = 8, SENSITIVITIES = 9;

  private static final String[] PROPERTIES = {"Events", "Model", "ModelName", "NumberOfEvents",
      "ParameterNames", "ParameterValues", "Properties", "RawData", "Samples",
      "SensitivityNames", "SensitivityValues", "SimulationInterval", "SimulationLength",
      "StateVariables", "VariableNames", "VariableValues"};

  /** For the deserialization. */
  public SimulationDataExpr() {
    super(S.SystemModelSimulationData, F.CEmptyList);
  }

  /**
   * @param variables the rules from the name of a variable to its function
   * @param parameters the rules from the name of a parameter to its value
   * @param plotted the names of the variables which are plotted by default
   * @param events the times of the events
   * @param samples the times of the steps
   * @param sensitivities the rules from <code>{variable, parameter}</code> to the derivative of the
   *        variable with respect to the parameter
   */
  SimulationDataExpr(IStringX modelName, IAST interval, IAST variables, IAST parameters,
      IAST states, IAST plotted, IAST events, IAST samples, IAST sensitivities) {
    super(S.SystemModelSimulationData, F.List(modelName, interval, variables, parameters, states,
        plotted, events, samples, sensitivities));
  }

  private SimulationDataExpr(IAST data) {
    super(S.SystemModelSimulationData, data);
  }

  private IAST part(int position) {
    return (IAST) toData().get(position);
  }

  IAST interval() {
    return part(INTERVAL);
  }

  /** The times of the steps, and of the events. */
  IAST samples() {
    return part(SAMPLES);
  }

  IAST events() {
    return part(EVENTS);
  }

  /** The rules from the names of the parameters to their values. */
  IAST parameters() {
    return part(PARAMETERS);
  }

  /** The names of the outputs or states, or of all variables if there are none. */
  IAST plottedNames() {
    return part(PLOTTED).isEmpty() ? names(part(VARIABLES)) : part(PLOTTED);
  }

  private static IAST names(IAST rules) {
    return rules.map(IExpr::first);
  }

  /**
   * The function of a variable or the value of a parameter.
   *
   * @param key a name, a symbol, the derivative <code>x'</code> of a variable, or a list
   *        <code>{variable, parameter}</code> for a sensitivity
   * @return {@link F#NIL} if there is no such name
   */
  @AllowNIL
  IExpr value(IExpr key, EvalEngine engine) {
    if (key.isAST1() && key.head().isAST(S.Derivative, 2)) {
      IExpr function = value(key.first(), engine);
      return function.isPresent() ? engine.evaluate(F.unaryAST1(key.head(), function)) : F.NIL;
    }
    if (key.isList2()) {
      return sensitivity(key.first(), key.second(), engine);
    }
    for (int position : new int[] {VARIABLES, PARAMETERS}) {
      IAST rules = part(position);
      Set<String> names = new LinkedHashSet<>();
      rules.forEach(r -> names.add(r.first().toString()));
      String name = Simulation.nameOf(key, names, engine);
      if (name != null) {
        return element(rules, name);
      }
      List<String> elements = Simulation.elementsOf(key, names);
      if (elements.size() == 1) {
        return element(rules, elements.get(0));
      }
      if (elements.size() > 1 && position == VARIABLES) {
        // an array: a function which gives the list of its elements
        IExpr t = FlatModel.newSymbol("t");
        IASTAppendable list = F.ListAlloc(elements.size());
        elements.forEach(e -> list.append(F.unaryAST1(element(rules, e), t)));
        return F.Function(F.List(t), list);
      }
    }
    return F.NIL;
  }

  @AllowNIL
  private IExpr sensitivity(IExpr variable, IExpr parameter, EvalEngine engine) {
    Set<String> variables = new LinkedHashSet<>();
    Set<String> parameters = new LinkedHashSet<>();
    part(SENSITIVITIES).forEach(r -> {
      variables.add(r.first().first().toString());
      parameters.add(r.first().second().toString());
    });
    String v = Simulation.nameOf(variable, variables, engine);
    String p = Simulation.nameOf(parameter, parameters, engine);
    for (IExpr rule : part(SENSITIVITIES)) {
      if (rule.first().first().toString().equals(v) && rule.first().second().toString().equals(p)) {
        return rule.second();
      }
    }
    return F.NIL;
  }

  private static IExpr element(IAST rules, String name) {
    return rules.get(rules.indexOf(r -> r.first().toString().equals(name))).second();
  }

  private boolean isParameter(IExpr value) {
    return part(PARAMETERS).exists(r -> r.second() == value);
  }

  /** The values of a list of names, at a time if one is given. */
  @AllowNIL
  private IExpr values(IAST keys, IExpr time, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(keys.argSize());
    for (IExpr key : keys) {
      IExpr value = value(key, engine);
      if (value.isNIL()) {
        return F.NIL;
      }
      result.append(at(value, time, engine));
    }
    return result;
  }

  private IExpr at(IExpr value, IExpr time, EvalEngine engine) {
    return time.isNIL() || isParameter(value) ? value
        : engine.evaluate(F.unaryAST1(value, time));
  }

  /**
   * <code>sim("property")</code>, <code>sim({x, y})</code> and <code>sim({x, y}, t)</code>.
   *
   * @return {@link F#NIL} if there is no such property or variable
   */
  @AllowNIL
  IExpr apply(IAST ast, EvalEngine engine) {
    IExpr key = ast.arg1();
    IExpr argument = ast.argSize() == 2 ? ast.arg2() : F.NIL;
    if (key.isList2() && key.first().isString() && isProperty(key.first().toString())
        && value(key.first(), engine).isNIL() && argument.isNIL()) {
      // {property, pattern}
      IExpr list = property(key.first().toString(), F.NIL, engine);
      return !list.isList() ? F.NIL
          : ((IAST) list).select(x -> SystemModelProperties
              .matches((x.isRuleAST() ? x.first() : x).toString(), key.second(), engine));
    }
    if (key.isList()) {
      return values((IAST) key, argument, engine);
    }
    if (key.isString() && isProperty(key.toString())) {
      return property(key.toString(), argument, engine);
    }
    IExpr value = value(key, engine);
    return value.isNIL() ? F.NIL : at(value, argument, engine);
  }

  static boolean isProperty(String name) {
    return Arrays.asList(PROPERTIES).contains(name);
  }

  @AllowNIL
  private IExpr property(String name, IExpr argument, EvalEngine engine) {
    if (name.equals("RawData")) {
      return argument.isPresent() ? rawData(argument.makeList(), engine) : F.NIL;
    }
    if (argument.isPresent() && !name.equals("VariableValues")) {
      return F.NIL;
    }
    return switch (name) {
      case "Events" -> part(EVENTS);
      case "Model" -> F.unaryAST1(S.SystemModel, toData().get(NAME));
      case "ModelName" -> toData().get(NAME);
      case "NumberOfEvents" -> F.ZZ(part(EVENTS).argSize());
      case "ParameterNames" -> names(part(PARAMETERS));
      case "ParameterValues" -> part(PARAMETERS);
      case "Properties" -> F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      case "Samples" -> part(SAMPLES);
      case "SensitivityNames" -> names(part(SENSITIVITIES));
      case "SensitivityValues" -> part(SENSITIVITIES);
      case "SimulationInterval" -> interval();
      case "SimulationLength" -> engine
          .evaluate(F.Subtract(interval().arg2(), interval().arg1()));
      case "StateVariables" -> part(STATES);
      case "VariableNames" -> names(part(VARIABLES));
      case "VariableValues" -> argument.isNIL() ? part(VARIABLES)
          : part(VARIABLES).map(r -> F.Rule(r.first(), at(r.second(), argument, engine)));
      default -> F.NIL;
    };
  }

  /** The pairs of time and value at the steps of the simulation. */
  @AllowNIL
  private IExpr rawData(IAST keys, EvalEngine engine) {
    IExpr functions = values(keys, F.NIL, engine);
    if (functions.isNIL()) {
      return F.NIL;
    }
    return ((IAST) functions).map(f -> part(SAMPLES).map(t -> F.List(t, at(f, t, engine))));
  }

  @Override
  public IExpr copy() {
    return new SimulationDataExpr(toData());
  }

  /** The functions are opaque: shown as a placeholder. */
  @Override
  public String toString() {
    boolean isRelaxed = EvalEngine.get().isRelaxedSyntax();
    return "SystemModelSimulationData" + (isRelaxed ? "(" : "[") + toData().get(NAME) + ","
        + interval() + ",<>" + (isRelaxed ? ")" : "]");
  }
}
