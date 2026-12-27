package org.matheclipse.model;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;

/**
 * Closes the loop of a model with a controller. The inputs of the new model are the reference
 * <code>ref</code>, the disturbance <code>ctrlDist</code> of the signal of the controller, and the
 * noise <code>sensNoise</code> of the measurement; its output is <code>out</code>. If there are
 * several signals, their names end with their numbers, such as <code>ref_1</code>.
 */
final class Controller {

  private static final String INPUT = "Modelica.Blocks.Interfaces.RealInput";
  private static final String OUTPUT = "Modelica.Blocks.Interfaces.RealOutput";

  private final SystemModel plant;
  private final EvalEngine engine;
  private final SystemModelRegistry registry;
  private final String name;
  private final boolean isNew;

  /** The inputs which the controller sets, and the measured outputs. */
  private List<String> inputs;
  private List<String> outputs;

  /** The models of the parts of the controller. */
  private final List<SystemModel> loaded = new java.util.ArrayList<>();

  private IExpr feedback = F.NIL;
  private IExpr feedforward = F.NIL;
  private IExpr gains = F.NIL;

  /**
   * @param isNew whether the model isn't loaded yet, because it was made of a control system; as a
   *        component it has to be a loaded one
   */
  Controller(String name, SystemModel plant, boolean isNew, IExpr controller, EvalEngine engine) {
    this.name = name;
    this.plant = plant;
    this.engine = engine;
    this.registry = SystemModelRegistry.of(engine);
    if (isNew) {
      loaded.add(plant);
    }
    this.isNew = isNew;
    FlatModel flat = new FlatModel(plant, registry, engine);
    inputs = flat.variables.values().stream().filter(v -> v.isInput).map(v -> v.name).toList();
    outputs = flat.variables.values().stream()
        .filter(v -> v.isOutput && v.name.indexOf('.') < 0).map(v -> v.name).toList();
    if (controller.isAST(S.SystemsModelControllerData, 2)) {
      IExpr data = controller.first().isList1() ? controller.first().first() : controller.first();
      if (!data.isAssociation()) {
        throw new ArgumentTypeException("not the data of a controller: " + controller);
      }
      SystemModelBuilder.forEachRule(data, (key, value) -> {
        switch (key.toString()) {
          case "Feedback" -> feedback = value;
          case "Feedforward" -> feedforward = value.equals(S.None) ? F.NIL : value;
          case "FeedbackGains" -> gains = value;
          case "FeedbackInput" -> inputs = selected(value, inputs);
          case "MeasuredOutput" -> outputs = selected(value, outputs);
          default -> throw new ArgumentTypeException("not supported in a controller: " + key);
        }
      });
    } else if (controller.isList()) {
      gains = controller;
    } else if (controller.isAST(S.PIDData, 2) && controller.first().isAssociation()) {
      feedback = ((IAssociation) controller.first()).getValue(F.stringx("Feedback"));
    } else {
      feedback = controller;
    }
    if (feedback.isPresent() == gains.isPresent()) {
      throw new ArgumentTypeException("no controller: " + controller);
    }
    if (inputs.isEmpty()) {
      throw new ArgumentTypeException("the model " + plant.name() + " has no input");
    }
  }

  private List<String> selected(IExpr value, List<String> all) {
    java.util.List<String> result = new java.util.ArrayList<>();
    for (IExpr key : value.makeList()) {
      int i = key.isInteger() ? key.toIntDefault() : 0;
      String found = i >= 1 && i <= all.size() ? all.get(i - 1)
          : Simulation.nameOf(key, new java.util.LinkedHashSet<>(all), engine);
      if (found == null) {
        throw new ArgumentTypeException("not an input or output of the model: " + key);
      }
      result.add(found);
    }
    return result;
  }

  private static String numbered(String name, int i, int count) {
    return count == 1 ? name : name + "_" + i;
  }

  private static Declaration signal(String type, String name) {
    return new Declaration("", type, name, Map.of(), null);
  }

  /** The closed loop, which is loaded together with its parts. */
  SystemModel connect() {
    SystemModel.Parts model = new SystemModel.Parts(name);
    model.components.add(new Declaration("", plant.name(), "plant", Map.of(), null));
    boolean hasStateFeedback = gains.isPresent();
    if (!hasStateFeedback && outputs.isEmpty()) {
      throw new ArgumentTypeException("the model " + plant.name() + " has no output");
    }
    int n = inputs.size();
    int m = outputs.size();
    // the reference is given for the inputs or for the outputs
    int references = hasStateFeedback ? n : m;
    if (hasStateFeedback) {
      stateFeedback(model);
    } else {
      part(model, "controller", feedback, m, n);
      if (feedforward.isPresent()) {
        part(model, "feedforward", feedforward, m, n);
      }
      for (int j = 1; j <= m; j++) {
        model.variables.add(signal(INPUT, numbered("sensNoise", j, m)));
        String measured =
            "(plant." + outputs.get(j - 1) + " + " + numbered("sensNoise", j, m) + ")";
        String reference = numbered("ref", j, m);
        if (feedforward.isPresent()) {
          model.equations.add(new Equation("controller." + numbered("u", j, m), "-" + measured));
          model.equations.add(new Equation("feedforward." + numbered("u", j, m), reference));
        } else {
          model.equations
              .add(new Equation("controller." + numbered("u", j, m), reference + " - " + measured));
        }
      }
      for (int i = 1; i <= n; i++) {
        String signal = "controller." + numbered("y", i, n);
        if (feedforward.isPresent()) {
          signal += " + feedforward." + numbered("y", i, n);
        }
        model.equations.add(new Equation("plant." + inputs.get(i - 1),
            signal + " + " + numbered("ctrlDist", i, n)));
      }
    }
    for (int i = references; i >= 1; i--) {
      model.variables.add(0, signal(INPUT, numbered("ref", i, references)));
    }
    for (int i = 1; i <= n; i++) {
      model.variables.add(signal(INPUT, numbered("ctrlDist", i, n)));
    }
    for (int j = 1; j <= m; j++) {
      model.variables.add(signal(OUTPUT, numbered("out", j, m)));
      model.equations
          .add(new Equation(numbered("out", j, m), "plant." + outputs.get(j - 1)));
    }
    model.experiment.putAll(plant.experiment());
    SystemModel result = model.build();
    loaded.add(result);
    Set<String> used = isNew ? Set.of() : registry.parts(plant);
    for (SystemModel part : loaded) {
      if (used.contains(part.name())) {
        throw new ArgumentTypeException("the new model would replace " + part.name()
            + ", which is a part of it; another name is needed");
      }
    }
    loaded.forEach(registry::put);
    return result;
  }

  /** The signal <code>ref - gains . states</code>. */
  private void stateFeedback(SystemModel.Parts model) {
    List<String> states =
        Simulation.withOpenInputs(new FlatModel(plant, registry, engine), new Simulation.Settings(),
            engine).stateVariables().stream().map(v -> v.name).toList();
    int n = inputs.size();
    IExpr matrix = gains.isList() && gains.argSize() > 0 && !gains.first().isList()
        ? F.List(gains)
        : gains;
    int[] dimensions = matrix.isMatrix(false);
    double[][] k = dimensions == null || dimensions[0] != n || dimensions[1] != states.size()
        ? null
        : matrix.toDoubleMatrix();
    if (k == null) {
      throw new ArgumentTypeException("not a matrix of numbers with " + n
          + " rows for the inputs and " + states.size() + " columns for the states " + states
          + ": " + gains);
    }
    for (int i = 1; i <= n; i++) {
      StringBuilder signal = new StringBuilder(numbered("ref", i, n));
      for (int j = 0; j < states.size(); j++) {
        if (k[i - 1][j] != 0) {
          signal.append(" - (").append(k[i - 1][j]).append(") * plant.").append(states.get(j));
        }
      }
      signal.append(" + ").append(numbered("ctrlDist", i, n));
      model.equations.add(new Equation("plant." + inputs.get(i - 1), signal.toString()));
    }
  }

  /** Load the model of a part of the controller and add it as a component. */
  private void part(SystemModel.Parts model, String id, IExpr system, int inputCount,
      int outputCount) {
    String type = name + "_" + id;
    SystemModel part;
    if (system.isNumber()) {
      SystemModel.Parts gain = new SystemModel.Parts(type);
      gain.variables.add(signal(INPUT, "u"));
      gain.variables.add(signal(OUTPUT, "y"));
      gain.equations.add(new Equation("y", "(" + system.evalf() + ") * u"));
      part = gain.build();
    } else {
      IExpr controller = proper(system);
      if (controller.isAST(S.TransferFunctionModel)) {
        controller = engine.evaluate(F.unaryAST1(S.StateSpaceModel, controller));
        if (controller.isAST(S.StateSpaceModel) && controller.first().argSize() == 5) {
          throw new ArgumentTypeException("the " + id + " contains the derivative of its input;"
              + " a filter is needed, as in PIDTune(system, \"PIDF\")");
        }
      }
      part = SystemModelFactory.fromControlSystem(type, controller, engine).build();
    }
    long partInputs = part.variables().stream().filter(Declaration::isInput).count();
    long partOutputs = part.variables().stream().filter(Declaration::isOutput).count();
    if (partInputs != inputCount || partOutputs != outputCount) {
      throw new ArgumentTypeException("the " + id + " needs " + inputCount + " inputs and "
          + outputCount + " outputs, not " + partInputs + " and " + partOutputs);
    }
    loaded.add(part);
    model.components.add(new Declaration("", type, id, Map.of(), null));
  }

  /**
   * A transfer function whose element is a sum such as <code>k + 1/(s*T)</code> with one numerator
   * and denominator.
   */
  private IExpr proper(IExpr system) {
    if (!system.isAST(S.TransferFunctionModel, 3) || !system.first().isList1()
        || !system.first().first().isList1() || system.first().first().first().isList()) {
      return system;
    }
    IExpr fraction = engine.evaluate(F.Together(system.first().first().first()));
    IExpr numerator = engine.evaluate(F.Numerator(fraction));
    IExpr denominator = engine.evaluate(F.Denominator(fraction));
    IAST matrix = F.List(F.List(F.List(numerator)), denominator);
    return engine.evaluate(F.binaryAST2(S.TransferFunctionModel, matrix, system.second()));
  }
}
