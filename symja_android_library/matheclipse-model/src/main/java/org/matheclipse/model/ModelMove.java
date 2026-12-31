package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.model.ModelicaParser.Redeclaration;
import org.matheclipse.model.SystemModel.Algorithm;
import org.matheclipse.model.SystemModel.Block;
import org.matheclipse.model.SystemModel.BlockKind;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Extension;
import org.matheclipse.model.SystemModel.Part;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;
import org.matheclipse.model.SystemModel.StatementKind;
import org.matheclipse.model.SystemModel.Variation;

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

  /** The new name of a class in one of the models whose names change, or in another one. */
  private String pathOf(String path) {
    for (String outer = path; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      if (oldNames.contains(outer)) {
        return nameOf(outer) + path.substring(outer.length());
      }
    }
    return path;
  }

  /**
   * The new full name for a class in the source code. An inherited class keeps its name in the class
   * which inherits it, because this one may change the values of constants or replace classes.
   */
  private String nameOf(SystemModelRegistry.Found type) {
    String path = pathOf(type.path());
    // the class which was inherited may be the one which is moved away
    return byFullName(path) != null ? path : nameOf(type.model().name());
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
      SystemModelRegistry.Found target =
          registry.isPredefined(text, model) || TableSignal.isTable(text) ? null
              : registry.found(text, model);
      return target == null ? text
          : shortest(nameOf(target), name, text, shorter -> {
            Place place = typeOf(shorter, name);
            return place == null ? null : place.name();
          });
    };
    Set<String> elements = new HashSet<>();
    for (SystemModel base : registry.withBases(model)) {
      List.of(base.parameters(), base.variables(), base.components())
          .forEach(list -> list.forEach(d -> elements.add(d.baseName())));
    }
    Predicate<String> isElement = text -> elements.contains(text.split("\\.", 2)[0]);
    BiFunction<String, Set<String>, String> constant = (text, iterators) -> {
      SystemModelRegistry.Constant target =
          isElement.test(text) ? null : registry.constant(text, model);
      if (target == null) {
        // an enumeration is the size of an array or the range of a loop
        SystemModel enumeration =
            isElement.test(text) || iterators.contains(text) ? null : registry.find(text, model);
        return enumeration == null || registry.literals(enumeration) == null ? text
            : type.apply(text);
      }
      SystemModel owner = registry.get(SystemModel.enclosing(target.name()));
      String fullName = (owner == null ? nameOf(SystemModel.enclosing(target.name()))
          : nameOf(new SystemModelRegistry.Found(SystemModel.enclosing(target.path()), owner)))
          + "." + simpleName(target.name());
      return shortest(fullName, name, text,
          shorter -> isElement.test(shorter) || iterators.contains(shorter.split("\\.", 2)[0]) ? null
              : constantOf(shorter, name));
    };
    Function<Set<String>, UnaryOperator<String>> inLoops = loopVariables -> text -> {
      if (text == null) {
        return null;
      }
      Set<String> iterators = with(loopVariables, ModelicaParser.iteratorNames(text));
      return ModelicaParser.mapNames(text,
          id -> loopVariables.contains(id.split("\\.", 2)[0]) ? id : constant.apply(id, iterators),
          function -> ModelicaParser.isPredefined(function) ? function : type.apply(function));
    };
    UnaryOperator<String> expression = inLoops.apply(Set.of());
    for (List<Declaration> list : List.of(parts.parameters, parts.variables, parts.components)) {
      list.replaceAll(d -> new Declaration(d.isProtected(), d.isFinal(), d.scoping(), d.prefix(),
          type.apply(d.type()), d.size() == null ? d.name()
              : d.baseName() + "[" + expression.apply(d.size()) + "]",
          map(d.modifiers(), type, expression), expression.apply(d.value()),
          expression.apply(d.condition()), map(d.variation(), type, expression)));
    }
    parts.extendsModels.replaceAll(e -> new Extension(e.prefix(),
        e.isInherited() ? e.model() : type.apply(e.model()),
        expression.apply(e.size()), map(e.modifiers(), type, expression)));
    parts.imports.replaceAll(this::imported);
    parts.variation = map(parts.variation, type, expression);
    parts.equations.replaceAll(e -> map(e, expression));
    parts.initialEquations.replaceAll(e -> map(e, expression));
    parts.events.replaceAll(event -> map(event, Set.of(), inLoops));
    parts.connections.replaceAll(c -> map(c, expression));
    parts.blocks.replaceAll(b -> map(b, Set.of(), inLoops));
    parts.algorithms.replaceAll(a -> new Algorithm(a.isInitial(), map(a.statements(), Set.of(), inLoops)));
  }

  private static Set<String> with(Set<String> names, Collection<String> more) {
    Set<String> all = new HashSet<>(names);
    all.addAll(more);
    return all;
  }

  /**
   * Change the header of a loop. The range of a variable may only contain the variables before it.
   *
   * @param names the variables of the loops around it, to which the ones of this loop are added
   */
  private static String header(String header, Set<String> names,
      Function<Set<String>, UnaryOperator<String>> expression) {
    List<String> loops = new ArrayList<>();
    for (String loop : ModelicaParser.loops(header)) {
      loops.add(expression.apply(Set.copyOf(names)).apply(loop));
      names.add(ModelicaParser.loopVariable(loop));
    }
    return String.join(",", loops);
  }

  private static Connection map(Connection connection, UnaryOperator<String> expression) {
    return new Connection(expression.apply(connection.from()), expression.apply(connection.to()));
  }

  /** @param names the variables of the loops around the event */
  private static Event map(Event event, Set<String> names,
      Function<Set<String>, UnaryOperator<String>> inLoops) {
    UnaryOperator<String> expression = inLoops.apply(names);
    return new Event(event.branches().stream()
        .map(b -> new Branch(expression.apply(b.condition()),
            b.assignments().stream().map(e -> map(e, expression)).toList(),
            b.reinits().stream().map(e -> map(e, expression)).toList(), expression.apply(b.terminate()),
            b.blocks().stream().map(block -> map(block, names, inLoops)).toList()))
        .toList());
  }

  /** @param names the variables of the loops around the block */
  private static Block map(Block block, Set<String> names,
      Function<Set<String>, UnaryOperator<String>> inLoops) {
    return new Block(block.kind(), block.isInitial(), block.parts().stream().map(part -> {
      Set<String> inside = new HashSet<>(names);
      String header = block.kind() == BlockKind.FOR ? header(part.header(), inside, inLoops)
          : inLoops.apply(names).apply(part.header());
      UnaryOperator<String> expression = inLoops.apply(inside);
      return new Part(header, part.equations().stream().map(e -> map(e, expression)).toList(),
          part.connections().stream().map(c -> map(c, expression)).toList(),
          part.blocks().stream().map(b -> map(b, inside, inLoops)).toList(),
          part.events().stream().map(e -> map(e, inside, inLoops)).toList());
    }).toList());
  }

  /** @param names the variables of the loops around the statements */
  private static List<Statement> map(List<Statement> statements, Set<String> names,
      Function<Set<String>, UnaryOperator<String>> inLoops) {
    UnaryOperator<String> expression = inLoops.apply(names);
    return statements.stream()
        .map(s -> new Statement(s.kind(), s.targets().stream().map(expression).toList(),
            expression.apply(s.value()), s.branches().stream().map(b -> {
              Set<String> inside = new HashSet<>(names);
              String header =
                  s.kind() == StatementKind.FOR ? header(b.header(), inside, inLoops)
                      : expression.apply(b.header());
              return new StatementBranch(header, map(b.statements(), inside, inLoops));
            }).toList()))
        .toList();
  }

  private static Map<String, String> map(Map<String, String> modifiers,
      UnaryOperator<String> type, UnaryOperator<String> expression) {
    Map<String, String> result = new LinkedHashMap<>();
    modifiers.forEach((key, value) -> {
      if (key.contains(SystemModel.REDECLARE)) {
        Redeclaration element = ModelicaParser.parseRedeclaration(value);
        Declaration d = element.declaration();
        value = new Redeclaration(element.kind(),
            new Declaration(false, false, "", d.prefix(), type.apply(d.type()),
                d.size() == null ? d.name()
                    : d.baseName() + "[" + expression.apply(d.size()) + "]",
                map(d.modifiers(), type, expression), expression.apply(d.value()), null,
                map(d.variation(), type, expression))).toModelica();
        result.put(key, value);
      } else {
        result.put(key, expression.apply(value));
      }
    });
    return result;
  }

  /** The import <code>"a = P.a"</code> or <code>"P.*"</code> with the new name of the package. */
  private String imported(String declaration) {
    if (declaration.endsWith(".*")) {
      return pathOf(declaration.substring(0, declaration.length() - 2)) + ".*";
    }
    String[] names = declaration.split(" = ");
    return names[0] + " = " + pathOf(names[1]);
  }

  private static Variation map(Variation variation, UnaryOperator<String> type,
      UnaryOperator<String> expression) {
    if (variation.constraint() == null) {
      return variation;
    }
    Extension constraint = ModelicaParser.parseConstraint(variation.constraint());
    Map<String, String> modifiers = map(constraint.modifiers(), type, expression);
    return new Variation(variation.isRedeclared(), variation.isReplaceable(),
        type.apply(constraint.model())
            + (modifiers.isEmpty() ? "" : SystemModel.argumentList(modifiers)));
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

  /**
   * A class with its new full name, or the one in a class which inherits it.
   *
   * @param model the class as it is loaded now
   */
  private record Place(String name, SystemModel model) {
  }

  /** The class which a name will mean, or <code>null</code>. */
  private Place typeOf(String text, String scope) {
    for (String outer = scope; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      Place place = place(outer, text);
      if (place != null) {
        return place;
      }
    }
    return byFullName(text);
  }

  /** The class which will have a full name, also an inherited one, or <code>null</code>. */
  private Place byFullName(String fullName) {
    for (String outer = fullName; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      SystemModel model = find(outer);
      if (model != null) {
        Place place = new Place(outer, model);
        return outer.equals(fullName) ? place
            : member(place, fullName.substring(outer.length() + 1));
      }
    }
    return null;
  }

  /** The class which a name will mean in the class <code>outer</code>, or <code>null</code>. */
  private Place place(String outer, String text) {
    SystemModel model = find(outer + "." + text);
    if (model != null) {
      return new Place(outer + "." + text, model);
    }
    SystemModel around = find(outer);
    return around == null ? null : member(new Place(outer, around), text);
  }

  private Place member(Place outer, String text) {
    // the models outside of a copy still extend the original ones
    boolean isRenamed = !isCopy || (outer.name() + ".").startsWith(newName + ".");
    int dot = text.indexOf('.');
    String first = dot < 0 ? text : text.substring(0, dot);
    for (SystemModel base : registry.withBases(outer.model())) {
      SystemModel model =
          find((isRenamed ? nameOf(base.name()) : base.name()) + "." + first);
      if (model != null) {
        Place member = new Place(outer.name() + "." + first, model);
        return dot < 0 ? member : member(member, text.substring(dot + 1));
      }
    }
    return null;
  }

  /** The full name of the constant which a name will mean, or <code>null</code>. */
  private String constantOf(String text, String scope) {
    if (text.indexOf('.') >= 0) {
      Place type = typeOf(SystemModel.enclosing(text), scope);
      return type != null && registry.constantOf(type.model(), simpleName(text)) != null
          ? type.name() + "." + simpleName(text)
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
