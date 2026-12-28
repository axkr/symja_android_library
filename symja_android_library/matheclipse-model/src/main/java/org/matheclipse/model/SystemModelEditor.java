package org.matheclipse.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Extension;

/**
 * Changes the values, the name and the settings of a model. Variables and parameters are given by
 * their Modelica names, as strings or symbols; <code>"r.R"</code> is the parameter <code>R</code>
 * of the component <code>r</code>.
 */
final class SystemModelEditor {

  /** The most models which extend each other. */
  private static final int MAX_DEPTH = 50;

  private final SystemModel original;
  private final SystemModel.Parts model;

  private SystemModelEditor(SystemModel model) {
    this.original = model;
    this.model = new SystemModel.Parts(model);
  }

  /**
   * The model with other properties.
   *
   * @param specification rules for <code>"ParameterValues", "InitialValues", "ModelName",
   *        "Description", "SimulationSettings",
   *        "Reliability", "ComponentReliability"</code>, or directly for parameters and variables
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
      case "Reliability" -> reliability(Reliability.MODEL, value);
      case "ComponentReliability" -> SystemModelBuilder.forEachRule(value, (c, v) -> {
        String name = Simulation.nameOf(c, names(registry().withVariables(original).components()),
            EvalEngine.get());
        if (name == null) {
          throw new ArgumentTypeException("not a component of the model: " + c);
        }
        reliability(name, v);
      });
      default -> {
        String name = nameOf(key);
        if (!setInitialValue(name, value) && !setParameter(name, value)) {
          throw new ArgumentTypeException("not a property, parameter or variable: " + key);
        }
      }
    }
  }

  /** Set the distribution of the lifetime, or remove it. */
  private void reliability(String name, IExpr value) {
    if (value.equals(S.None)) {
      model.reliability.remove(name);
    } else {
      model.reliability.put(name, 
          Reliability.text(value, !name.equals(Reliability.MODEL), EvalEngine.get()));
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
    names.addAll(names(registry().withVariables(original).variables()));
    isInherited(original, base -> {
      names.addAll(names(base.parameters()));
      names.addAll(names(registry().withVariables(base).variables()));
      return false;
    }, 0);
    String name = Simulation.nameOf(variable, names, EvalEngine.get());
    return name != null ? name : ModelicaNames.identifier(variable);
  }

  private static Set<String> names(List<Declaration> declarations) {
    Set<String> names = new LinkedHashSet<>();
    declarations.forEach(d -> names.add(d.baseName()));
    return names;
  }

  /** Check that a list isn't the value of a single number. */
  private void checkArray(Declaration element, IExpr value) {
    boolean isNumber = SystemModel.isVariableType(element.type())
        || registry().variable(element, original) != null;
    if (value.isList() && element.size() == null && isNumber) {
      throw new ArgumentTypeException("not an array: " + element.name());
    }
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
      if (declarations.get(i).baseName().equals(name)) {
        return i;
      }
    }
    return -1;
  }

  private boolean setParameter(String name, IExpr value) {
    int i = indexOf(model.parameters, name);
    if (i >= 0) {
      if (model.parameters.get(i).isConstant()) {
        throw new ArgumentTypeException("not a parameter but a constant: " + name);
      }
      checkArray(model.parameters.get(i), value);
      model.parameters.set(i, model.parameters.get(i).withValue(text(value)));
      return true;
    }
    return setComponentValue(name, "", value) || setInherited(name, "", value, base -> {
      int k = indexOf(base.parameters(), name);
      if (k >= 0 && base.parameters().get(k).isConstant()) {
        throw new ArgumentTypeException("not a parameter but a constant: " + name);
      }
      return k >= 0;
    });
  }

  private boolean setInitialValue(String name, IExpr value) {
    int i = indexOf(model.variables, name);
    if (i >= 0) {
      Declaration variable = model.variables.get(i);
      if (variable.isConstant()) {
        throw new ArgumentTypeException("not a parameter but a constant: " + name);
      }
      checkArray(variable, value);
      // the parameters of a record are among its variables
      model.variables.set(i, variable.prefix().equals("parameter") ? variable.withValue(text(value))
          : withModifier(variable, "start", value));
      return true;
    }
    int k = indexOf(model.components, name);
    if (k >= 0) {
      // only a variable has a start value; the type of this one may be a loaded one
      boolean isVariable = registry().variable(model.components.get(k), original) != null;
      if (isVariable) {
        model.components.set(k, withModifier(model.components.get(k), "start", value));
      }
      return isVariable;
    }
    return setInherited(name, ".start", value,
        base -> indexOf(registry().withVariables(base).variables(), name) >= 0);
  }

  /**
   * Set an element of an extended model by a modifier of the <code>extends</code> clause.
   *
   * @param isDeclared whether a model declares the element itself
   */
  private boolean setInherited(String name, String attribute, IExpr value,
      Predicate<SystemModel> isDeclared) {
    for (int i = 0; i < model.extendsModels.size(); i++) {
      Extension extension = model.extendsModels.get(i);
      SystemModel base = registry().find(extension.model(), original);
      if (base != null && (isDeclared.test(base) || isInherited(base, isDeclared, 0))) {
        model.extendsModels.set(i, extension.withModifier(name + attribute, text(value)));
        return true;
      }
    }
    return false;
  }

  /** Whether one of the models which are extended, directly or not, declares an element. */
  private static boolean isInherited(SystemModel model, Predicate<SystemModel> isDeclared,
      int depth) {
    if (depth > MAX_DEPTH) {
      throw new ArgumentTypeException("the model " + model.name() + " extends itself");
    }
    for (Extension extension : model.extendsModels()) {
      SystemModel base = registry().find(extension.model(), model);
      if (base != null && (isDeclared.test(base) || isInherited(base, isDeclared, depth + 1))) {
        return true;
      }
    }
    return false;
  }

  private static SystemModelRegistry registry() {
    return SystemModelRegistry.of(EvalEngine.get());
  }

  /** Set <code>"component.name"</code>; whether the component has this name isn't known here. */
  private boolean setComponentValue(String path, String attribute, IExpr value) {
    int dot = path.indexOf('.');
    String name = path.substring(dot + 1);
    if (dot < 0 || !name.matches("[A-Za-z_]\\w*(\\.[A-Za-z_]\\w*)*")) {
      return false;
    }
    String id = path.substring(0, dot);
    int i = indexOf(model.components, id);
    if (i < 0) {
      return setInherited(path, attribute, value, base -> indexOf(base.components(), id) >= 0);
    }
    model.components.set(i, withModifier(model.components.get(i), name + attribute, value));
    return true;
  }

  /** A value which isn't a list is the one of each element of an array. */
  private Declaration withModifier(Declaration element, String attribute, IExpr value) {
    boolean isEach = element.size() != null && !value.isList();
    return element.withModifier(attribute, (isEach ? Declaration.EACH : "") + text(value));
  }

  /** The experiment settings by the names <code>"SimulationSettings"</code> has for them. */
  static final Map<String, String> SETTING_NAMES = Map.of("StartTime", "StartTime", "StopTime",
      "StopTime", "Tolerance", "Tolerance", "Interval", "StepSize");
}
