package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.Symbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.SystemModel.Declaration;

/**
 * The loaded models of a session. The expression <code>SystemModel("name")</code> refers to the
 * model of this name, so that a change of the model is seen wherever the expression is used.
 */
final class SystemModelRegistry {

  /** The most models of a session. */
  private static final int MAX_MODELS = 10_000;

  private final Map<String, SystemModel> models = new LinkedHashMap<>();

  /** The new name of each renamed model by its old one. */
  private final Map<String, String> renamed = new HashMap<>();

  /** The names of the models which were created without one. */
  private final Set<String> generated = new HashSet<>();

  /** Symbols for names which can't be written in the input, see {@link #symbolFor(String)}. */
  private final Map<String, ISymbol> symbols = new HashMap<>();

  private int counter = 0;

  static SystemModelRegistry of(EvalEngine engine) {
    return engine.sessionObject(SystemModelRegistry.class, SystemModelRegistry::new);
  }

  /**
   * The symbol for a Modelica name which the user can't enter as a symbol, because it is the name
   * of a built-in symbol or differs from another name only in its case. It is the same symbol each
   * time, so that the properties of a model can be compared.
   */
  synchronized ISymbol symbolFor(String name) {
    return symbols.computeIfAbsent(name, n -> new Symbol(n, Context.DUMMY));
  }

  /** A name which no model has; the model which is added with it counts as unnamed. */
  synchronized String generateName() {
    String name;
    do {
      name = "Model" + ++counter;
    } while (models.containsKey(name) || renamed.containsKey(name));
    generated.add(name);
    return name;
  }

  synchronized boolean isGenerated(String name) {
    return generated.contains(name);
  }

  /**
   * Add a model with the ones inside of it, or replace the one with the same name and all the ones
   * which were inside of it.
   */
  synchronized void put(SystemModel model) {
    if (models.size() >= MAX_MODELS && !models.containsKey(model.name())) {
      throw new ArgumentTypeException("too many models, DeleteObject removes a model");
    }
    List<SystemModel> around = around(model.name(), model);
    SystemModel old = models.get(model.name());
    if (old != null) {
      old.classes().forEach(this::drop);
    }
    add(model);
    around.forEach(outer -> models.put(outer.name(), outer));
    changed();
  }

  /** Add a model and the ones which are declared inside of it. */
  private void add(SystemModel model) {
    renamed.remove(model.name());
    models.put(model.name(), model);
    model.classes().forEach(this::add);
  }

  /** Remove a model and the ones which are declared inside of it. */
  private void drop(SystemModel model) {
    generated.remove(model.name());
    models.remove(model.name());
    model.classes().forEach(this::drop);
  }

  /**
   * The models around a class with a changed version of it, from the inside to the outside.
   *
   * @param model the new version, <code>null</code> if the class is removed
   */
  private List<SystemModel> around(String name, SystemModel model) {
    List<SystemModel> result = new ArrayList<>();
    String changed = name;
    SystemModel version = model;
    while (true) {
      SystemModel outer = models.get(SystemModel.enclosing(changed));
      if (outer == null || !classNames(outer).contains(changed)) {
        return result;
      }
      version = outer.withClasses(outer.name(), Collections.singletonMap(changed, version));
      changed = outer.name();
      result.add(version);
    }
  }

  private static List<String> classNames(SystemModel model) {
    return model.classes().stream().map(SystemModel::name).toList();
  }

  /**
   * An expression <code>SystemModel("name")</code> which is already evaluated may have another
   * value now.
   */
  private static void changed() {
    EvalEngine.incEpoch();
  }

  /**
   * Replace the model <code>oldName</code> by a changed one, which may have another name. Then the
   * classes inside of it get other full names, too, and the models around it use the new name.
   */
  synchronized void replace(String oldName, SystemModel model) {
    if (oldName.equals(model.name())) {
      List<SystemModel> around = around(oldName, model);
      models.put(oldName, model);
      around.forEach(outer -> models.put(outer.name(), outer));
      changed();
      return;
    }
    SystemModel old = withName(model, oldName);
    ModelMove move = new ModelMove(this, old, model.name(), false);
    for (String name : move.newNames()) {
      if (models.containsKey(name) && !move.oldNames().contains(name)) {
        throw new ArgumentTypeException("there is already a model " + name);
      }
    }
    List<SystemModel> around = around(oldName, old);
    List<SystemModel> moved = move.apply(around.isEmpty() ? old : around.get(around.size() - 1));
    drop(old);
    if (LibraryModels.get(oldName) == null) {
      // the name of a component of the library still means this component
      move.oldNames().forEach(name -> renamed.put(name, move.nameOf(name)));
    }
    moved.forEach(this::add);
    changed();
  }

  private static SystemModel withName(SystemModel model, String name) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    parts.name = name;
    return parts.build();
  }

  /**
   * A copy of a model with another name, which isn't added.
   *
   * @param originalName the name of the original, which the model may still have
   * @param model the original or a changed version of it
   */
  synchronized SystemModel copy(String originalName, SystemModel model, String name) {
    SystemModel original = withName(model, originalName);
    return new ModelMove(this, original, name, true).apply(original).get(0);
  }

  synchronized boolean remove(String name) {
    SystemModel model = find(name);
    if (model == null) {
      return false;
    }
    if (models.containsKey(model.name())) {
      List<SystemModel> around = around(model.name(), null);
      drop(model);
      around.forEach(outer -> models.put(outer.name(), outer));
    }
    changed();
    return true;
  }

  /**
   * The model with the given full name, a former name, or a name such as <code>"Motor"</code> for
   * <code>"Library.Motor"</code> if only one model ends with it. The examples need their full name,
   * so that they don't get in the way of other models.
   *
   * @return <code>null</code> if there is no such model
   */
  synchronized SystemModel find(String name) {
    SystemModel model = findExactly(name);
    if (model == null) {
      for (SystemModel candidate : models.values()) {
        if (candidate.name().endsWith("." + name)
            && !ExampleModels.names().contains(candidate.name())) {
          if (model != null) {
            return null;
          }
          model = candidate;
        }
      }
    }
    return model;
  }

  /** The model with the given full or former name, or <code>null</code>. */
  private SystemModel findExactly(String name) {
    String fullName = name;
    // a renaming back and forth can't make a cycle: a name in use isn't a key of renamed
    while (!models.containsKey(fullName) && renamed.containsKey(fullName)) {
      fullName = renamed.get(fullName);
    }
    return get(fullName);
  }

  /** The model with the given full name, or <code>null</code>. */
  synchronized SystemModel get(String fullName) {
    SystemModel model = models.get(fullName);
    if (model == null) {
      model = LibraryModels.get(fullName);
    }
    if (model == null) {
      model = ExampleModels.load(fullName);
      if (model != null) {
        models.put(fullName, model);
      }
    }
    return model;
  }

  /**
   * The model which a name in another model means: it is looked up in the enclosing packages first.
   *
   * @return <code>null</code> if there is no such model
   */
  synchronized SystemModel find(String type, SystemModel enclosing) {
    for (String scope = enclosing.name(); !scope.isEmpty(); scope = SystemModel.enclosing(scope)) {
      SystemModel model = findExactly(scope + "." + type);
      if (model != null) {
        return model;
      }
    }
    return find(type);
  }

  /**
   * A constant of a package.
   *
   * @param name the full name; the package may have inherited the constant
   * @param model the model which declares it
   */
  record Constant(String name, SystemModel model, Declaration declaration) {
  }

  /**
   * The constant which a name in a model means: <code>c</code> is one of the enclosing packages, and
   * <code>P.c</code> one of the package <code>P</code>.
   *
   * @return <code>null</code> if there is no such constant
   */
  synchronized Constant constant(String reference, SystemModel enclosing) {
    String name = reference.substring(reference.lastIndexOf('.') + 1);
    if (reference.indexOf('.') >= 0) {
      SystemModel scope = find(SystemModel.enclosing(reference), enclosing);
      return scope == null ? null : constantOf(scope, name);
    }
    for (String scope = enclosing.name(); !scope.isEmpty(); scope = SystemModel.enclosing(scope)) {
      SystemModel model = findExactly(scope);
      Constant constant = model == null ? null : constantOf(model, name);
      if (constant != null) {
        return constant;
      }
    }
    return null;
  }

  /** The constant of a class, which it may have inherited, or <code>null</code>. */
  synchronized Constant constantOf(SystemModel model, String name) {
    for (SystemModel base : withBases(model)) {
      for (List<Declaration> list : List.of(base.parameters(), base.variables())) {
        for (Declaration parameter : list) {
          if (parameter.baseName().equals(name) && parameter.prefix().equals("constant")) {
            return new Constant(model.name() + "." + name, base, parameter);
          }
        }
      }
    }
    return null;
  }

  /** A model and all loaded models which it extends, directly or not. */
  synchronized Collection<SystemModel> withBases(SystemModel model) {
    Map<String, SystemModel> bases = new LinkedHashMap<>();
    Deque<SystemModel> open = new ArrayDeque<>(List.of(model));
    while (!open.isEmpty()) {
      SystemModel base = open.pop();
      if (bases.putIfAbsent(base.name(), base) == null) {
        base.extendsModels().stream().map(e -> find(e.model(), base)).filter(Objects::nonNull)
            .forEach(open::add);
      }
    }
    return bases.values();
  }

  /**
   * The declaration of a variable whose type is a loaded class like
   * <code>type Speed = Real(unit = "m/s")</code>, with the predefined type and its attributes.
   *
   * @return <code>null</code> for a component
   */
  synchronized Declaration variable(Declaration component, SystemModel enclosing) {
    Map<String, String> modifiers = new LinkedHashMap<>(component.modifiers());
    String type = component.type();
    SystemModel scope = enclosing;
    Set<String> aliases = new HashSet<>();
    while (!SystemModel.isVariableType(type)) {
      SystemModel alias = TableSignal.isTable(type) ? null : find(type, scope);
      if (alias == null || !alias.specialization().equals("type")
          || alias.extendsModels().size() != 1 || !aliases.add(alias.name())) {
        return null;
      }
      SystemModel.Extension base = alias.extendsModels().get(0);
      base.modifiers().forEach(modifiers::putIfAbsent);
      type = base.model();
      scope = alias;
    }
    return component.withType(type, modifiers);
  }

  /**
   * The number of the dimensions of an element of a model.
   *
   * @param key the name as a symbol or a string such as <code>"c.x"</code>
   * @return zero for a single value and for a name which the model doesn't have
   */
  int countDimensions(SystemModel model, IExpr key, EvalEngine engine) {
    Set<String> names = new HashSet<>();
    withBases(model).forEach(base -> declarations(base).forEach(d -> names.add(d.baseName())));
    String name = key.isString() ? key.toString() : Simulation.nameOf(key, names, engine);
    if (name == null || name.endsWith("]")) {
      return 0;
    }
    SystemModel scope = model;
    String[] path = name.replaceAll("\\[[^\\]]*\\]", "").split("\\.");
    for (int i = 0; scope != null; i++) {
      String id = path[i];
      SystemModel next = null;
      for (SystemModel base : withBases(scope)) {
        for (Declaration element : declarations(base)) {
          if (element.baseName().equals(id) && i == path.length - 1) {
            return element.size() == null ? 0 : ModelicaParser.countDimensions(element.size());
          }
          if (element.baseName().equals(id)) {
            next = find(element.type(), base);
          }
        }
      }
      scope = next;
    }
    return 0;
  }

  private static List<Declaration> declarations(SystemModel model) {
    return Stream.of(model.parameters(), model.variables(), model.components())
        .flatMap(List::stream).toList();
  }

  /** The model with the elements which are {@link #variable variables} among the variables. */
  synchronized SystemModel withVariables(SystemModel model) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    parts.components.clear();
    if (SystemModel.isOrdered(model.specialization())) {
      parts.variables.clear();
      for (Declaration element : elements(model)) {
        (element.prefix().equals("parameter") || element.isConstant() ? parts.parameters
            : SystemModel.isVariableType(element.type()) ? parts.variables : parts.components)
                .add(element);
      }
      return parts.build();
    }
    for (Declaration component : model.components()) {
      Declaration variable = variable(component, model);
      if (variable == null) {
        parts.components.add(component);
      } else {
        parts.variables.add(variable);
      }
    }
    return parts.components.size() == model.components().size() ? model : parts.build();
  }

  /** The variables of a function or record in their order, with the predefined types. */
  synchronized List<Declaration> elements(SystemModel model) {
    return model.variables().stream().map(element -> {
      Declaration variable = variable(element, model);
      return variable == null ? element : variable;
    }).toList();
  }

  /** The names of a model and of all loaded models it is made of. */
  Set<String> parts(SystemModel model) {
    Set<String> names = new HashSet<>();
    Deque<SystemModel> open = new ArrayDeque<>(List.of(model));
    while (!open.isEmpty()) {
      SystemModel part = open.pop();
      if (names.add(part.name())) {
        Stream.concat(
            Stream.concat(part.components().stream(), part.variables().stream())
                .map(Declaration::type).filter(type -> !SystemModel.isVariableType(type)),
            part.extendsModels().stream().map(SystemModel.Extension::model))
            .map(type -> find(type, part)).filter(Objects::nonNull).forEach(open::push);
      }
    }
    return names;
  }

  synchronized List<SystemModel> models() {
    return new ArrayList<>(models.values());
  }
}
