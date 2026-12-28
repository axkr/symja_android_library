package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
 * @param blocks the <code>for</code> equations, and the <code>if</code> equations whose branches
 *        can't be written as one equation
 * @param algorithms the algorithm sections; a function has only one
 * @param classes the classes which are declared inside of this one, such as the models of a package;
 *        each of them is a model of its own with its full name, and {@link SystemModelRegistry} puts
 *        a changed version of it also here
 * @param isPartial whether the model is only meant to be extended
 * @param experiment the settings of the <code>experiment</code> annotation
 * @param reliability the distributions of the lifetime of the components by their names, and the one
 *        of the model by {@link Reliability#MODEL}
 * @param source the source code the model was read from, <code>null</code> if there is none or the
 *        model was changed since
 * @param isParsed <code>false</code> if the source code uses more of the language than
 *        {@link ModelicaParser} reads: then only the name, the kind, the classes and the source code
 *        are known
 */
public record SystemModel(String name, String specialization, String description,
    List<Extension> extendsModels, List<Declaration> parameters, List<Declaration> variables,
    List<Declaration> components, List<Equation> initialEquations, List<Equation> equations,
    List<Event> events, List<Connection> connections, List<Block> blocks,
    List<Algorithm> algorithms, List<SystemModel> classes, boolean isPartial,
    Map<String, String> experiment, Map<String, String> reliability, String source,
    boolean isParsed) {

  /**
   * The declaration of a parameter, a variable or a component.
   *
   * @param isProtected whether the element is only visible inside of the model
   * @param isFinal whether the value can't be changed
   * @param scoping <code>"inner"</code> for an element which the components of the model can use,
   *        <code>"outer"</code> for one which a model around this one declares, or the empty string
   * @param prefix <code>"parameter", "constant", "discrete", "input", "output", "flow"</code> or
   *        the empty string
   * @param type the name of a predefined type or of a model
   * @param name the name, for an array with its size: <code>x[n, 2]</code>
   * @param modifiers the modified attributes, such as <code>start</code>. A value which each element
   *        of an array has starts with {@link #EACH}.
   * @param value the value of a parameter, or the expression which a variable is equal to;
   *        <code>null</code> if there is none
   * @param condition the condition <code>c</code> of the component <code>A a if c</code>, which
   *        exists only if it is true, or <code>null</code>
   */
  public record Declaration(boolean isProtected, boolean isFinal, String scoping, String prefix,
      String type, String name, Map<String, String> modifiers, String value, String condition) {

    /** The start of the value of a modifier which is written <code>each x = value</code>. */
    static final String EACH = "each ";

    public Declaration {
      modifiers = Collections.unmodifiableMap(new LinkedHashMap<>(modifiers));
    }

    /** An element which always exists. */
    public Declaration(boolean isProtected, boolean isFinal, String prefix, String type,
        String name, Map<String, String> modifiers, String value) {
      this(isProtected, isFinal, "", prefix, type, name, modifiers, value, null);
    }

    /** A public element. */
    public Declaration(String prefix, String type, String name, Map<String, String> modifiers,
        String value) {
      this(false, false, prefix, type, name, modifiers, value);
    }

    /** Whether the values of connected variables add up to zero, as currents and forces do. */
    boolean isFlow() {
      return prefix.equals("flow");
    }

    /** Whether the value of a parameter can't be changed. */
    boolean isConstant() {
      return isFinal || prefix.equals("constant");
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

    /** The name without the size of an array. */
    String baseName() {
      int bracket = name.indexOf('[');
      return bracket < 0 ? name : name.substring(0, bracket);
    }

    /** The size of an array, <code>"n, 2"</code>, or <code>null</code>. */
    String size() {
      int bracket = name.indexOf('[');
      return bracket < 0 ? null : name.substring(bracket + 1, name.length() - 1);
    }

    Declaration withValue(String newValue) {
      return new Declaration(isProtected, isFinal, scoping, prefix, type, name, modifiers, newValue,
          condition);
    }

    /** The same element as a parameter, for the elements of a record with this prefix. */
    Declaration asParameter(String newPrefix) {
      return new Declaration(isProtected, isFinal, scoping,
          prefix.equals("constant") ? prefix : newPrefix, type, name, modifiers, value, condition);
    }

    /** The same element with another type and other attributes. */
    Declaration withType(String newType, Map<String, String> newModifiers) {
      return new Declaration(isProtected, isFinal, scoping, prefix, newType, name, newModifiers,
          value, condition);
    }

    Declaration withModifier(String attribute, String newValue) {
      Map<String, String> changed = new LinkedHashMap<>(modifiers);
      changed.put(attribute, newValue);
      return withType(type, changed);
    }

    String toModelica() {
      StringBuilder buf = new StringBuilder();
      if (isFinal) {
        buf.append("final ");
      }
      if (!scoping.isEmpty()) {
        buf.append(scoping).append(' ');
      }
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
      if (condition != null) {
        buf.append(" if ").append(condition);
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

  /** The kinds of a {@link Block}. */
  public enum BlockKind {
    FOR, IF, ASSERT
  }

  /**
   * Equations which are repeated or depend on a condition.
   *
   * @param isInitial whether the equations hold only at the start
   * @param parts the equations of a loop, the branches of an <code>if</code> equation, or the
   *        arguments of <code>assert</code> without equations
   */
  public record Block(BlockKind kind, boolean isInitial, List<Part> parts) {
    public Block {
      parts = List.copyOf(parts);
    }
  }

  /**
   * A part of a {@link Block}.
   *
   * @param header the ranges <code>i in 1:n</code> of a loop, or the condition of a branch;
   *        <code>null</code> for <code>else</code>
   */
  public record Part(String header, List<Equation> equations, List<Connection> connections,
      List<Block> blocks) {
    public Part {
      equations = List.copyOf(equations);
      connections = List.copyOf(connections);
      blocks = List.copyOf(blocks);
    }
  }

  /** An algorithm section, whose statements are executed one after the other. */
  public record Algorithm(boolean isInitial, List<Statement> statements) {
  }

  /** The kinds of a {@link Statement}. */
  public enum StatementKind {
    ASSIGN, IF, FOR, WHILE, WHEN, RETURN, BREAK, ASSERT
  }

  /**
   * A statement of an algorithm.
   *
   * @param targets the variables which get the values; one which isn't needed is the empty string
   * @param value the expression of the values, or the arguments of <code>assert</code>
   * @param branches the parts of a statement which contains other ones
   */
  public record Statement(StatementKind kind, List<String> targets, String value,
      List<StatementBranch> branches) {
  }

  /**
   * Statements inside of another one.
   *
   * @param header the condition, <code>null</code> for <code>else</code>, or the ranges of a loop
   */
  public record StatementBranch(String header, List<Statement> statements) {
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
    blocks = List.copyOf(blocks);
    algorithms = List.copyOf(algorithms);
    classes = List.copyOf(classes);
    // Map.copyOf doesn't keep the order
    experiment = Collections.unmodifiableMap(new LinkedHashMap<>(experiment));
    reliability = Collections.unmodifiableMap(new LinkedHashMap<>(reliability));
  }

  /** The parts of a new model, or the parts of a model which is changed. */
  static final class Parts {
    String name;
    String specialization = "model";
    String description = "";
    boolean isPartial = false;
    final List<Extension> extendsModels = new ArrayList<>();
    final List<Declaration> parameters = new ArrayList<>();
    final List<Declaration> variables = new ArrayList<>();
    final List<Declaration> components = new ArrayList<>();
    final List<Equation> initialEquations = new ArrayList<>();
    final List<Equation> equations = new ArrayList<>();
    final List<Event> events = new ArrayList<>();
    final List<Connection> connections = new ArrayList<>();
    final List<Block> blocks = new ArrayList<>();
    final List<Algorithm> algorithms = new ArrayList<>();
    final List<SystemModel> classes = new ArrayList<>();
    final Map<String, String> experiment = new LinkedHashMap<>();
    final Map<String, String> reliability = new LinkedHashMap<>();

    Parts(String name) {
      this.name = name;
    }

    Parts(SystemModel model) {
      name = model.name;
      specialization = model.specialization;
      description = model.description;
      isPartial = model.isPartial;
      extendsModels.addAll(model.extendsModels);
      parameters.addAll(model.parameters);
      variables.addAll(model.variables);
      components.addAll(model.components);
      initialEquations.addAll(model.initialEquations);
      equations.addAll(model.equations);
      events.addAll(model.events);
      connections.addAll(model.connections);
      blocks.addAll(model.blocks);
      algorithms.addAll(model.algorithms);
      classes.addAll(model.classes);
      experiment.putAll(model.experiment);
      reliability.putAll(model.reliability);
    }

    SystemModel build() {
      return build(null);
    }

    SystemModel build(String source) {
      return new SystemModel(name, specialization, description, extendsModels, parameters,
          variables, components, initialEquations, equations, events, connections, blocks,
          algorithms, classes, isPartial, experiment, reliability, source, true);
    }
  }

  /** The model in a source code which {@link ModelicaParser} can't read completely. */
  static SystemModel unparsed(String name, String specialization, List<SystemModel> classes,
      String source) {
    return new SystemModel(name, specialization, "", List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), classes, false, Map.of(), Map.of(), source,
        false);
  }

  /** The name of the class or package around the one with this full name, or the empty string. */
  static String enclosing(String fullName) {
    return fullName.substring(0, Math.max(0, fullName.lastIndexOf('.')));
  }

  private static String within(String fullName) {
    return fullName.indexOf('.') < 0 ? "" : "within " + enclosing(fullName) + ";\n";
  }

  /**
   * The model with another full name, which ends with the same simple name, and with other versions of
   * the classes inside of it. The rest of its source code stays the same.
   *
   * @param changes the new classes by the names of the old ones, <code>null</code> for a class which
   *        is removed
   */
  SystemModel withClasses(String newName, Map<String, SystemModel> changes) {
    List<SystemModel> newClasses = classes.stream().map(c -> changes.getOrDefault(c.name, c))
        .filter(Objects::nonNull).toList();
    boolean isRenamed = !newName.equals(name);
    if (!isRenamed && newClasses.equals(classes)) {
      return this;
    }
    String text = source == null ? null : sourceWith(changes);
    if (isRenamed && text != null) {
      text = within(newName) + ModelicaParser.withoutWithin(text);
    }
    if (!isParsed) {
      return unparsed(newName, specialization, newClasses, text);
    }
    Parts parts = new Parts(this);
    parts.name = newName;
    parts.classes.clear();
    parts.classes.addAll(newClasses);
    return parts.build(text);
  }

  /** The source code with the definitions of the changed classes in the place of the old ones. */
  private String sourceWith(Map<String, SystemModel> changes) {
    List<SystemModel> changed = classes.stream().filter(c -> changes.containsKey(c.name))
        .filter(c -> changes.get(c.name) == null
            || !changes.get(c.name).definition().equals(c.definition()))
        .toList();
    if (changed.isEmpty()) {
      return source;
    }
    Map<String, int[]> positions = ModelicaParser.classPositions(source);
    StringBuilder buf = new StringBuilder(source);
    // from the end, so that the other positions stay valid
    changed.stream().sorted(Comparator.comparingInt(c -> -positions.get(c.name)[0])).forEach(c -> {
      int[] position = positions.get(c.name);
      int line = source.lastIndexOf('\n', position[0] - 1) + 1;
      boolean isFirst = source.substring(line, position[0]).isBlank();
      SystemModel replacement = changes.get(c.name);
      if (replacement == null) {
        int next = source.indexOf('\n', position[1]);
        boolean isAlone =
            isFirst && next >= 0 && source.substring(position[1], next).isBlank();
        buf.delete(isAlone ? line : position[0], isAlone ? next + 1 : position[1]);
        return;
      }
      String text = replacement.definition().strip();
      if (replacement.source == null && isFirst) {
        text = text.replace("\n", "\n" + source.substring(line, position[0]));
      }
      if (text.lastIndexOf("//") > text.lastIndexOf('\n')) {
        // a comment at the end of a file
        text += "\n";
      }
      buf.replace(position[0], position[1], text);
    });
    return buf.toString();
  }

  boolean isFunction() {
    return specialization.equals("function");
  }

  /**
   * Whether the values of the elements may be given by their positions. All elements are among the
   * variables then, in the order of the source code.
   */
  static boolean isOrdered(String specialization) {
    return specialization.equals("function") || specialization.equals("record");
  }

  boolean isRecord() {
    return specialization.equals("record");
  }

  /** Whether a model of this kind can be a component with equations. */
  boolean isModel() {
    return List.of("model", "block", "class").contains(specialization);
  }

  /** The equations, with the ones in the declarations of variables. */
  List<Equation> allEquations() {
    List<Equation> list = new ArrayList<>();
    variables.stream().filter(v -> v.value() != null)
        .forEach(v -> list.add(new Equation(v.baseName(), v.value())));
    list.addAll(equations);
    return list;
  }

  /**
   * The equations of the <code>if</code> equations whose branches have different left-hand sides, as
   * equations which hold at any time. The variables have to be numbers.
   *
   * @return <code>null</code> if there are loops, assertions, equations like
   *         <code>(a, b) = f(x)</code> or branches with different numbers of equations
   */
  List<Equation> blockEquations(boolean isInitial) {
    List<Block> list = blocks.stream().filter(block -> block.isInitial() == isInitial).toList();
    boolean isJoinable = list.stream().allMatch(ModelicaParser::isJoinable)
        && (list.isEmpty() || variables.stream().allMatch(v -> v.size() == null));
    boolean isSingle = list.stream().flatMap(block -> block.parts().stream())
        .flatMap(part -> part.equations().stream())
        .allMatch(e -> ModelicaParser.parseTargets(e.lhs()) == null);
    return isJoinable && isSingle
        ? list.stream().flatMap(block -> ModelicaParser.joined(block).stream()).toList() : null;
  }

  /** The number of variables which the equations have to determine. */
  public int unknownCount() {
    return (int) variables.stream().filter(v -> !v.isInput()).count();
  }

  /** The number of equations, a <code>when</code> equation counts once per assigned variable. */
  public int equationCount() {
    List<Equation> others = blockEquations(false);
    return allEquations().size() + (others == null ? 0 : others.size())
        + events.stream().mapToInt(e -> e.branches().get(0).assignments().size()).sum();
  }

  /**
   * Whether the model has as many equations as unknowns. Empty if that isn't known: the numbers
   * of a model with components or connectors, or one which extends another model, depend on these
   * models, an array stands for several variables and a loop for several equations.
   */
  public Optional<Boolean> isBalanced() {
    boolean isFlat = isParsed && isModel() && components.isEmpty() && extendsModels.isEmpty()
        && blockEquations(false) != null && algorithms.stream().allMatch(Algorithm::isInitial)
        && equations.stream().allMatch(e -> ModelicaParser.parseTargets(e.lhs()) == null)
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
    return within(name) + definition();
  }

  /** The source code without the package. */
  private String definition() {
    if (source != null) {
      return ModelicaParser.withoutWithin(source);
    }
    String simpleName = name.substring(name.lastIndexOf('.') + 1);
    StringBuilder buf = new StringBuilder();
    if (isPartial) {
      buf.append("partial ");
    }
    buf.append(specialization).append(' ').append(simpleName);
    if (!description.isEmpty()) {
      buf.append(' ').append(quote(description));
    }
    buf.append('\n');
    classes.forEach(c -> c.definition().strip().lines().forEach(s -> line(buf, 1, s)));
    extendsModels.forEach(e -> line(buf, 1, e.toModelica()));
    List<Declaration> declarations = new ArrayList<>(parameters);
    declarations.addAll(variables);
    declarations.addAll(components);
    declarations.stream().filter(d -> !d.isProtected())
        .forEach(d -> line(buf, 1, d.toModelica()));
    if (declarations.stream().anyMatch(Declaration::isProtected)) {
      buf.append("protected\n");
      declarations.stream().filter(Declaration::isProtected)
          .forEach(d -> line(buf, 1, d.toModelica()));
    }
    if (!initialEquations.isEmpty() || blocks.stream().anyMatch(Block::isInitial)) {
      buf.append("initial equation\n");
      initialEquations.forEach(e -> line(buf, 1, e.toModelica()));
      blocks.stream().filter(Block::isInitial).forEach(b -> block(buf, 1, b));
    }
    if (!(equations.isEmpty() && events.isEmpty() && connections.isEmpty()
        && blocks.stream().allMatch(Block::isInitial))) {
      buf.append("equation\n");
      equations.forEach(e -> line(buf, 1, e.toModelica()));
      events.forEach(e -> event(buf, e));
      connections.forEach(c -> line(buf, 1, c.toModelica()));
      blocks.stream().filter(b -> !b.isInitial()).forEach(b -> block(buf, 1, b));
    }
    for (Algorithm algorithm : algorithms) {
      buf.append(algorithm.isInitial() ? "initial algorithm\n" : "algorithm\n");
      algorithm.statements().forEach(statement -> statement(buf, 1, statement));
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

  private static void block(StringBuilder buf, int indent, Block block) {
    if (block.kind() == BlockKind.ASSERT) {
      line(buf, indent, "assert(" + block.parts().get(0).header() + ");");
      return;
    }
    boolean isLoop = block.kind() == BlockKind.FOR;
    boolean isFirst = true;
    for (Part part : block.parts()) {
      line(buf, indent, header(isLoop ? "for" : "if", isLoop ? "loop" : "then", part.header(),
          isFirst));
      isFirst = false;
      part.equations().forEach(e -> line(buf, indent + 1, e.toModelica()));
      part.connections().forEach(c -> line(buf, indent + 1, c.toModelica()));
      part.blocks().forEach(b -> block(buf, indent + 1, b));
    }
    line(buf, indent, isLoop ? "end for;" : "end if;");
  }

  /** The first line of a branch, such as <code>elseif c then</code>. */
  private static String header(String keyword, String end, String header, boolean isFirst) {
    return header == null ? "else" : (isFirst ? "" : "else") + keyword + " " + header + " " + end;
  }

  private static void statement(StringBuilder buf, int indent, Statement statement) {
    String keyword = statement.kind().name().toLowerCase(Locale.ROOT);
    switch (statement.kind()) {
      case RETURN, BREAK -> line(buf, indent, keyword + ";");
      case ASSERT -> line(buf, indent, "assert(" + statement.value() + ");");
      case ASSIGN -> {
        List<String> targets = statement.targets();
        line(buf, indent, (targets.size() == 1 ? targets.get(0)
            : "(" + String.join(", ", targets) + ")") + " := " + statement.value() + ";");
      }
      default -> {
        boolean isLoop =
            statement.kind() == StatementKind.FOR || statement.kind() == StatementKind.WHILE;
        boolean isFirst = true;
        for (StatementBranch branch : statement.branches()) {
          line(buf, indent, header(keyword, isLoop ? "loop" : "then", branch.header(), isFirst));
          isFirst = false;
          branch.statements().forEach(s -> statement(buf, indent + 1, s));
        }
        line(buf, indent, "end " + keyword + ";");
      }
    }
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
      boolean isEach = value.startsWith(Declaration.EACH);
      buf.append(isEach ? Declaration.EACH : "").append(key).append(" = ")
          .append(isEach ? value.substring(Declaration.EACH.length()) : value);
    });
    return buf.append(')').toString();
  }
}
