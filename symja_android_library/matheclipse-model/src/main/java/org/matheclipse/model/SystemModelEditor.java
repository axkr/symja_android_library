package org.matheclipse.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Declaration;

/**
 * Changes the values, the name and the settings of a model. Variables and parameters are given by
 * their Modelica names, as strings or symbols; <code>"r.R"</code> is the parameter <code>R</code>
 * of the component <code>r</code>.
 */
final class SystemModelEditor {

  private final SystemModel.Parts model;

  private SystemModelEditor(SystemModel model) {
    this.model = new SystemModel.Parts(model);
  }

  /**
   * The model with other properties.
   *
   * @param specification rules for <code>"ParameterValues", "InitialValues", "ModelName",
   *        "Description", "SimulationSettings"</code>, or directly for parameters and variables
   */
  static SystemModel change(SystemModel model, IExpr specification) {
    if (!model.isParsed()) {
      throw new ArgumentTypeException("the source code of " + model.name()
          + " has elements which would be lost by a change");
    }
    SystemModelEditor editor = new SystemModelEditor(model);
    SystemModelBuilder.forEachRule(specification, editor::set);
    return editor.model.build();
  }

  private void set(IExpr key, IExpr value) {
    switch (key.isString() ? key.toString() : "") {
      case "ParameterValues" -> SystemModelBuilder.forEachRule(value, (p, v) -> {
        if (!setParameter(nameOf(p), v)) {
          throw new ArgumentTypeException("not a parameter of the model: " + p);
        }
      });
      case "InitialValues" -> SystemModelBuilder.forEachRule(value, (x, v) -> {
        if (!setInitialValue(nameOf(x), v) && !setComponentValue(nameOf(x), ".start", v)) {
          throw new ArgumentTypeException("not a variable of the model: " + x);
        }
      });
      case "ModelName" -> model.name = SystemModelBuilder.checkModelName(string(value));
      case "Description" -> model.description = string(value);
      case "SimulationSettings" -> SystemModelBuilder.changeExperiment(model.experiment,
          SystemModelBuilder.settings(value));
      default -> {
        String name = nameOf(key);
        if (!setInitialValue(name, value) && !setParameter(name, value)) {
          throw new ArgumentTypeException("not a property, parameter or variable: " + key);
        }
      }
    }
  }

  private static String string(IExpr value) {
    if (!value.isString()) {
      throw new ArgumentTypeException("not a string: " + value);
    }
    return value.toString();
  }

  /** The name of a parameter or variable; the model may have none with this name. */
  private String nameOf(IExpr variable) {
    if (variable.isString()) {
      return variable.toString();
    }
    if (!variable.isSymbol() && !ModelicaNames.isName(variable)) {
      throw new ArgumentTypeException("not a parameter or variable: " + variable);
    }
    Set<String> names = names(model.parameters);
    names.addAll(names(model.variables));
    String name = Simulation.nameOf(variable, names, EvalEngine.get());
    return name != null ? name : ModelicaNames.identifier(variable);
  }

  private static Set<String> names(List<Declaration> declarations) {
    Set<String> names = new LinkedHashSet<>();
    declarations.forEach(d -> names.add(d.name()));
    return names;
  }

  private String text(IExpr value) {
    // the symbols in a value are other parameters
    ModelicaExpressionWriter writer = new ModelicaExpressionWriter(S.None, S.None, (p, order) -> {
      return order == 0 ? Simulation.nameOf(p, names(model.parameters), EvalEngine.get()) : null;
    });
    return writer.writeValue(value);
  }

  private static int indexOf(List<Declaration> declarations, String name) {
    for (int i = 0; i < declarations.size(); i++) {
      if (declarations.get(i).name().equals(name)) {
        return i;
      }
    }
    return -1;
  }

  private boolean setParameter(String name, IExpr value) {
    int i = indexOf(model.parameters, name);
    if (i >= 0) {
      if (model.parameters.get(i).prefix().equals("constant")) {
        throw new ArgumentTypeException("not a parameter but a constant: " + name);
      }
      model.parameters.set(i, model.parameters.get(i).withValue(text(value)));
      return true;
    }
    return setComponentValue(name, "", value);
  }

  private boolean setInitialValue(String name, IExpr value) {
    int i = indexOf(model.variables, name);
    if (i >= 0) {
      model.variables.set(i, model.variables.get(i).withModifier("start", text(value)));
      return true;
    }
    return false;
  }

  /** Set <code>"component.name"</code>; whether the component has this name isn't known here. */
  private boolean setComponentValue(String path, String attribute, IExpr value) {
    int dot = path.indexOf('.');
    int i = dot < 0 ? -1 : indexOf(model.components, path.substring(0, dot));
    String name = path.substring(dot + 1);
    if (i < 0 || !name.matches("[A-Za-z_]\\w*(\\.[A-Za-z_]\\w*)*")) {
      return false;
    }
    model.components.set(i, model.components.get(i).withModifier(name + attribute, text(value)));
    return true;
  }

  /** The experiment settings by the names <code>"SimulationSettings"</code> has for them. */
  static final Map<String, String> SETTING_NAMES = Map.of("StartTime", "StartTime", "StopTime",
      "StopTime", "Tolerance", "Tolerance", "Interval", "StepSize");
}
