package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A Modelica model: its declarations, equations and events, and the Modelica source code of them.
 *
 * <p>
 * The expressions are already Modelica text; {@link SystemModelBuilder} and
 * {@link SystemModelFactory} create them from Symja expressions, {@link ModelicaParser} reads them
 * from source code. A new or changed model is made with {@link Parts}.
 *
 * @param name the full name; <code>"PackageA.NewModel"</code> is the model <code>NewModel</code>
 *        in the package <code>PackageA</code>
 * @param specialization the kind of class: <code>"model", "block", "package", ...</code>
 * @param description the description string, <code>""</code> without one
 * @param extendsModels the models this one builds on
 * @param parameters the parameters, in the order of their declaration
 * @param variables the variables which the equations determine, and the inputs and outputs
 * @param components components of other models; the equations of a model with components are
 *        partly in these models
 * @param initialEquations the equations which hold only at the start
 * @param equations the equations which hold at any time
 * @param events the <code>when</code> equations
 * @param connections the connected pairs of connectors
 * @param experiment the settings of the <code>experiment</code> annotation
 * @param reliability the distributions of the lifetime of the components by their names, and the one
 *        of the model by {@link Reliability#MODEL}
 * @param source the source code the model was read from, <code>null</code> if there is none or the
 *        model was changed since
 * @param isParsed <code>false</code> if the source code uses more of the language than
 *        {@link ModelicaParser} reads: then only the name, the kind and the source code are known
 */
public record SystemModel(String name, String specialization, String description,
    List<Extension> extendsModels, List<Declaration> parameters, List<Declaration> variables,
    List<Declaration> components, List<Equation> initialEquations, List<Equation> equations,
    List<Event> events, List<Connection> connections, Map<String, String> experiment,
    Map<String, String> reliability, String source, boolean isParsed) {

  /**
   * The declaration of a parameter, a variable or a component.
   *
   * @param prefix <code>"parameter", "constant", "discrete", "input", "output"</code> or the
   *        empty string
   * @param type the name of a predefined type or of a model
   * @param modifiers the modified attributes, such as <code>start</code>
   * @param value the value of a parameter, <code>null</code> if it has none
   */
  public record Declaration(String prefix, String type, String name,
      Map<String, String> modifiers, String value) {

    public Declaration {
      modifiers = Collections.unmodifiableMap(new LinkedHashMap<>(modifiers));
    }

    /** Whether the variable is given from outside of the model. */
    boolean isInput() {
      return prefix.equals("input") || type.endsWith("Input");
    }

    boolean isOutput() {
      return prefix.equals("output") || type.endsWith("Output");
    }

    /** Whether the variable changes only at events. */
    boolean isDiscrete() {
      return prefix.equals("discrete") || type.equals("Integer") || type.equals("Boolean");
    }

    Declaration withValue(String newValue) {
      return new Declaration(prefix, type, name, modifiers, newValue);
    }

    Declaration withModifier(String attribute, String newValue) {
      Map<String, String> changed = new LinkedHashMap<>(modifiers);
      changed.put(attribute, newValue);
      return new Declaration(prefix, type, name, changed, value);
    }

    String toModelica() {
      StringBuilder buf = new StringBuilder();
      if (!prefix.isEmpty()) {
        buf.append(prefix).append(' ');
      }
      buf.append(type).append(' ').append(name);
      if (!modifiers.isEmpty()) {
        buf.append(argumentList(modifiers));
      }
      if (value != null) {
        buf.append(" = ").append(value);
      }
      return buf.append(';').toString();
    }
  }

  /**
   * The clause <code>extends model(modifiers)</code>.
   *
   * @param modifiers the values of inherited elements, such as <code>a</code> or
   *        <code>x.start</code>
   */
  public record Extension(String model, Map<String, String> modifiers) {

    public Extension {
      modifiers = Collections.unmodifiableMap(new LinkedHashMap<>(modifiers));
    }

    Extension withModifier(String name, String newValue) {
      Map<String, String> changed = new LinkedHashMap<>(modifiers);
      changed.put(name, newValue);
      return new Extension(model, changed);
    }

    String toModelica() {
      return "extends " + model + (modifiers.isEmpty() ? "" : argumentList(modifiers)) + ";";
    }
  }

  /** The equation <code>lhs = rhs</code>. */
  public record Equation(String lhs, String rhs) {
    String toModelica() {
      return lhs + " = " + rhs + ";";
    }
  }

  /** The equation <code>connect(from, to)</code>. */
  public record Connection(String from, String to) {
    String toModelica() {
      return "connect(" + from + ", " + to + ");";
    }
  }

  /**
   * One branch of a <code>when</code> equation.
   *
   * @param assignments the new values of discrete variables
   * @param reinits the new values of states
   * @param terminate the message of the end of the simulation, a Modelica string, or
   *        <code>null</code> if it goes on
   */
  public record Branch(String condition, List<Equation> assignments, List<Equation> reinits,
      String terminate) {
  }

  /**
   * A <code>when</code> equation. All branches assign the same discrete variables, because these
   * are the unknowns which the <code>when</code> equation determines.
   */
  public record Event(List<Branch> branches) {
  }

  public SystemModel {
    extendsModels = List.copyOf(extendsModels);
    parameters = List.copyOf(parameters);
    variables = List.copyOf(variables);
    components = List.copyOf(components);
    initialEquations = List.copyOf(initialEquations);
    equations = List.copyOf(equations);
    events = List.copyOf(events);
    connections = List.copyOf(connections);
    // Map.copyOf doesn't keep the order
    experiment = Collections.unmodifiableMap(new LinkedHashMap<>(experiment));
    reliability = Collections.unmodifiableMap(new LinkedHashMap<>(reliability));
  }

  /** The parts of a new model, or the parts of a model which is changed. */
  static final class Parts {
    String name;
    String specialization = "model";
    String description = "";
    final List<Extension> extendsModels = new ArrayList<>();
    final List<Declaration> parameters = new ArrayList<>();
    final List<Declaration> variables = new ArrayList<>();
    final List<Declaration> components = new ArrayList<>();
    final List<Equation> initialEquations = new ArrayList<>();
    final List<Equation> equations = new ArrayList<>();
    final List<Event> events = new ArrayList<>();
    final List<Connection> connections = new ArrayList<>();
    final Map<String, String> experiment = new LinkedHashMap<>();
    final Map<String, String> reliability = new LinkedHashMap<>();

    Parts(String name) {
      this.name = name;
    }

    Parts(SystemModel model) {
      name = model.name;
      specialization = model.specialization;
      description = model.description;
      extendsModels.addAll(model.extendsModels);
      parameters.addAll(model.parameters);
      variables.addAll(model.variables);
      components.addAll(model.components);
      initialEquations.addAll(model.initialEquations);
      equations.addAll(model.equations);
      events.addAll(model.events);
      connections.addAll(model.connections);
      experiment.putAll(model.experiment);
      reliability.putAll(model.reliability);
    }

    SystemModel build() {
      return build(null);
    }

    SystemModel build(String source) {
      return new SystemModel(name, specialization, description, extendsModels, parameters,
          variables, components, initialEquations, equations, events, connections, experiment,
          reliability, source, true);
    }
  }

  /** The model in a source code which {@link ModelicaParser} can't read completely. */
  static SystemModel unparsed(String name, String specialization, String source) {
    return new SystemModel(name, specialization, "", List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), Map.of(), Map.of(), source, false);
  }

  /** The number of variables which the equations have to determine. */
  public int unknownCount() {
    return (int) variables.stream().filter(v -> !v.isInput()).count();
  }

  /** The number of equations, a <code>when</code> equation counts once per assigned variable. */
  public int equationCount() {
    return equations.size()
        + events.stream().mapToInt(e -> e.branches().get(0).assignments().size()).sum();
  }

  /**
   * Whether the model has as many equations as unknowns. Empty if that isn't known: the numbers
   * of a model with components or connectors, or one which extends another model, depend on these
   * models, and an array stands for several variables.
   */
  public Optional<Boolean> isBalanced() {
    boolean isFlat = isParsed && components.isEmpty() && extendsModels.isEmpty()
        && variables.stream().allMatch(v -> isVariableType(v.type()) && v.name().indexOf('[') < 0);
    return isFlat ? Optional.of(unknownCount() == equationCount()) : Optional.empty();
  }

  /** Whether a declaration of this type is a single variable, and not a component. */
  static boolean isVariableType(String type) {
    return switch (type) {
      case "Real", "Integer", "Boolean", "String" -> true;
      default -> type.startsWith("Modelica.Units.") || type.startsWith("Modelica.SIunits.")
          || type.matches("Modelica\\.Blocks\\.Interfaces\\.(Real|Integer|Boolean)(In|Out)put");
    };
  }

  /** The source code of the model, as it is written to a <code>.mo</code> file. */
  public String toModelica() {
    if (source != null) {
      return source;
    }
    int dot = name.lastIndexOf('.');
    String simpleName = name.substring(dot + 1);
    StringBuilder buf = new StringBuilder();
    if (dot > 0) {
      buf.append("within ").append(name, 0, dot).append(";\n");
    }
    buf.append(specialization).append(' ').append(simpleName);
    if (!description.isEmpty()) {
      buf.append(' ').append(quote(description));
    }
    buf.append('\n');
    extendsModels.forEach(e -> line(buf, 1, e.toModelica()));
    parameters.forEach(d -> line(buf, 1, d.toModelica()));
    variables.forEach(d -> line(buf, 1, d.toModelica()));
    components.forEach(d -> line(buf, 1, d.toModelica()));
    if (!initialEquations.isEmpty()) {
      buf.append("initial equation\n");
      initialEquations.forEach(e -> line(buf, 1, e.toModelica()));
    }
    if (!(equations.isEmpty() && events.isEmpty() && connections.isEmpty())) {
      buf.append("equation\n");
      equations.forEach(e -> line(buf, 1, e.toModelica()));
      events.forEach(e -> event(buf, e));
      connections.forEach(c -> line(buf, 1, c.toModelica()));
    }
    List<String> annotations = new ArrayList<>();
    if (!experiment.isEmpty()) {
      annotations.add("experiment" + argumentList(experiment));
    }
    if (!reliability.isEmpty()) {
      annotations.add(reliabilityAnnotation());
    }
    if (!annotations.isEmpty()) {
      line(buf, 1, "annotation(" + String.join(", ", annotations) + ");");
    }
    return buf.append("end ").append(simpleName).append(";\n").toString();
  }

  /** Other tools ignore an annotation with the name of a vendor. */
  private String reliabilityAnnotation() {
    Map<String, String> components = new LinkedHashMap<>();
    reliability.forEach((name, text) -> {
      if (!name.equals(Reliability.MODEL)) {
        components.put(name, quote(text));
      }
    });
    List<String> parts = new ArrayList<>();
    if (reliability.containsKey(Reliability.MODEL)) {
      parts.add("reliability = " + quote(reliability.get(Reliability.MODEL)));
    }
    if (!components.isEmpty()) {
      parts.add("componentReliability" + argumentList(components));
    }
    return "__Symja(" + String.join(", ", parts) + ")";
  }

  private static void event(StringBuilder buf, Event event) {
    String keyword = "when ";
    for (Branch branch : event.branches()) {
      line(buf, 1, keyword + branch.condition() + " then");
      branch.assignments().forEach(a -> line(buf, 2, a.toModelica()));
      branch.reinits()
          .forEach(r -> line(buf, 2, "reinit(" + r.lhs() + ", " + r.rhs() + ");"));
      if (branch.terminate() != null) {
        line(buf, 2, "terminate(" + branch.terminate() + ");");
      }
      keyword = "elsewhen ";
    }
    line(buf, 1, "end when;");
  }

  /** A string of the Modelica language. */
  static String quote(String text) {
    return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
  }

  private static void line(StringBuilder buf, int indent, String text) {
    buf.append("  ".repeat(indent)).append(text).append('\n');
  }

  private static String argumentList(Map<String, String> arguments) {
    StringBuilder buf = new StringBuilder("(");
    arguments.forEach((key, value) -> {
      if (buf.length() > 1) {
        buf.append(", ");
      }
      buf.append(key).append(" = ").append(value);
    });
    return buf.append(')').toString();
  }
}
