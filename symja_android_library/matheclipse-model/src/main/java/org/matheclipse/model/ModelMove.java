package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Extension;

/**
 * Gives a model another full name, or makes a copy with another name.
 *
 * <p>
 * The classes inside of the model get other full names, too. The name of a class or a constant in a
 * model is relative to the packages around it, so such a name is changed where it would mean
 * something else afterwards.
 */
final class ModelMove {

  private final SystemModelRegistry registry;
  private final String oldName;
  private final String newName;
  private final boolean isCopy;

  /** The old full names of the model and the classes inside of it. */
  private final Set<String> oldNames = new HashSet<>();

  /** The models which aren't inside of the same class any more. */
  private final List<SystemModel> outside = new ArrayList<>();

  /** @param isCopy whether the model stays loaded with its old name */
  ModelMove(SystemModelRegistry registry, SystemModel model, String newName, boolean isCopy) {
    this.registry = registry;
    this.oldName = model.name();
    this.newName = newName;
    this.isCopy = isCopy;
    addNames(model);
  }

  private void addNames(SystemModel model) {
    oldNames.add(model.name());
    model.classes().forEach(this::addNames);
  }

  Set<String> oldNames() {
    return oldNames;
  }

  List<String> newNames() {
    return oldNames.stream().map(this::nameOf).toList();
  }

  /** The new full name of a class. */
  String nameOf(String fullName) {
    return oldNames.contains(fullName) ? newName + fullName.substring(oldName.length()) : fullName;
  }

  /**
   * The changed models.
   *
   * @param model the model which gets the new name, or the outermost one around it
   */
  List<SystemModel> apply(SystemModel model) {
    SystemModel moved = moved(model);
    outside.add(0, moved);
    return outside;
  }

  private SystemModel moved(SystemModel model) {
    String name = nameOf(model.name());
    Map<String, SystemModel> classes = new LinkedHashMap<>();
    for (SystemModel inner : model.classes()) {
      SystemModel moved = moved(inner);
      boolean isInside = SystemModel.enclosing(moved.name()).equals(name);
      if (!isInside) {
        outside.add(moved);
      }
      classes.put(inner.name(), isInside ? moved : null);
    }
    if (!model.isParsed()) {
      if (!isCopy && ModelicaParser.contains(model.toModelica(), simpleName(oldName))) {
        throw new ArgumentTypeException("the name of " + oldName + " can't be changed, because "
            + model.name() + " uses it and has elements which can't be read");
      }
      return model.withClasses(name, classes);
    }
    SystemModel.Parts parts = new SystemModel.Parts(model);
    changeNames(parts, model, name);
    if (parts.build(model.source()).equals(model)
        && simpleName(name).equals(simpleName(model.name()))) {
      return model.withClasses(name, classes);
    }
    // this source code is written again
    return parts.build().withClasses(name, classes);
  }

  private static String simpleName(String fullName) {
    return fullName.substring(fullName.lastIndexOf('.') + 1);
  }

  // ------------------------------------------------------------------- names in the source code

  private void changeNames(SystemModel.Parts parts, SystemModel model, String name) {
    UnaryOperator<String> type = text -> {
      SystemModel target =
          SystemModel.isVariableType(text) || TableSignal.isTable(text) ? null
              : registry.find(text, model);
      return target == null ? text
          : shortest(nameOf(target.name()), name, text, shorter -> typeOf(shorter, name));
    };
    Set<String> elements = new HashSet<>();
    for (SystemModel base : registry.withBases(model)) {
      List.of(base.parameters(), base.variables(), base.components())
          .forEach(list -> list.forEach(d -> elements.add(d.name().split("\\[", 2)[0])));
    }
    Predicate<String> isElement = text -> elements.contains(text.split("\\.", 2)[0]);
    UnaryOperator<String> constant = text -> {
      SystemModelRegistry.Constant target =
          isElement.test(text) ? null : registry.constant(text, model);
      if (target == null) {
        return text;
      }
      String fullName = nameOf(SystemModel.enclosing(target.name())) + "." + simpleName(text);
      return shortest(fullName, name, text,
          shorter -> isElement.test(shorter) ? null : constantOf(shorter, name));
    };
    UnaryOperator<String> expression =
        text -> text == null ? null : ModelicaParser.mapNames(text, constant);
    for (List<Declaration> list : List.of(parts.parameters, parts.variables, parts.components)) {
      list.replaceAll(d -> new Declaration(d.isProtected(), d.isFinal(), d.prefix(),
          type.apply(d.type()), d.name(), map(d.modifiers(), expression),
          expression.apply(d.value())));
    }
    parts.extendsModels
        .replaceAll(e -> new Extension(type.apply(e.model()), map(e.modifiers(), expression)));
    parts.equations.replaceAll(e -> map(e, expression));
    parts.initialEquations.replaceAll(e -> map(e, expression));
    parts.events.replaceAll(event -> new Event(event.branches().stream()
        .map(b -> new Branch(expression.apply(b.condition()),
            b.assignments().stream().map(e -> map(e, expression)).toList(),
            b.reinits().stream().map(e -> map(e, expression)).toList(), b.terminate()))
        .toList()));
  }

  private static Map<String, String> map(Map<String, String> modifiers,
      UnaryOperator<String> expression) {
    Map<String, String> result = new LinkedHashMap<>();
    modifiers.forEach((key, value) -> result.put(key, expression.apply(value)));
    return result;
  }

  private static Equation map(Equation equation, UnaryOperator<String> expression) {
    return new Equation(expression.apply(equation.lhs()), expression.apply(equation.rhs()));
  }

  /**
   * The name for a class or constant in a model: the old one if it still means the same, or the
   * shortest one.
   *
   * @param target the full name of the class or constant
   * @param scope the new full name of the model
   * @param meaning the full name of what a name means in the model
   */
  private static String shortest(String target, String scope, String text,
      Function<String, String> meaning) {
    if (target.equals(meaning.apply(text))) {
      return text;
    }
    for (String outer = scope; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      if (target.startsWith(outer + ".")) {
        String shorter = target.substring(outer.length() + 1);
        if (target.equals(meaning.apply(shorter))) {
          return shorter;
        }
      }
    }
    return target;
  }

  /** The full name of the class which a name will mean, or <code>null</code>. */
  private String typeOf(String text, String scope) {
    for (String outer = scope; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      String fullName = outer + "." + text;
      if (find(fullName) != null) {
        return fullName;
      }
    }
    return find(text) == null ? null : text;
  }

  /** The full name of the constant which a name will mean, or <code>null</code>. */
  private String constantOf(String text, String scope) {
    if (text.indexOf('.') >= 0) {
      String type = typeOf(SystemModel.enclosing(text), scope);
      return type != null && hasConstant(type, simpleName(text)) ? type + "." + simpleName(text)
          : null;
    }
    for (String outer = scope; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      if (hasConstant(outer, text)) {
        return outer + "." + text;
      }
    }
    return null;
  }

  private boolean hasConstant(String fullName, String constant) {
    SystemModel model = find(fullName);
    return model != null && registry.constantOf(model, constant) != null;
  }

  /** The loaded model which will have this full name, or <code>null</code>. */
  private SystemModel find(String fullName) {
    if (fullName.equals(newName) || fullName.startsWith(newName + ".")) {
      String old = oldName + fullName.substring(newName.length());
      if (oldNames.contains(old)) {
        return registry.get(old);
      }
    }
    return !isCopy && oldNames.contains(fullName) ? null : registry.get(fullName);
  }
}
