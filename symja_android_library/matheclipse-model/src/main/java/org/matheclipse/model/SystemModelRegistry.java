package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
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

  /** The most models which aren't loaded and about which something is remembered. */
  private static final int MAX_TEMPORARY = 256;

  private final Map<String, SystemModel> models = new LinkedHashMap<>();

  /** The new name of each renamed model by its old one. */
  private final Map<String, String> renamed = new HashMap<>();

  /** The names of the models which were created without one. */
  private final Set<String> generated = new HashSet<>();

  /** Symbols for names which can't be written in the input, see {@link #symbolFor(String)}. */
  private final Map<String, ISymbol> symbols = new HashMap<>();

  private int counter = 0;

  /** What the names in a model mean, until a model changes. The models are compared by identity. */
  private final Map<SystemModel, Map<String, Optional<Found>>> meanings =
      new IdentityHashMap<>();

  private final Map<SystemModel, List<SystemModel>> bases = new IdentityHashMap<>();

  private final Map<SystemModel, SystemModel> withVariables = new IdentityHashMap<>();

  /** The models in {@link #withVariables} which were made from loaded ones. */
  private final Set<SystemModel> resolvedModels =
      Collections.newSetFromMap(new IdentityHashMap<>());

  /** The models in the maps above which aren't loaded, because a simulation made them for itself. */
  private final Set<SystemModel> temporary = Collections.newSetFromMap(new IdentityHashMap<>());

  /** The models whose bases are looked up at the moment. */
  private final Set<String> open = new HashSet<>();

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
    putAll(List.of(model));
  }

  /** Add models like {@link #put(SystemModel)}. None is added if there are too many of them. */
  synchronized void putAll(List<SystemModel> newModels) {
    Set<String> added = new HashSet<>();
    newModels.forEach(model -> addNames(model, added));
    if (models.size() + added.size() > MAX_MODELS) {
      Set<String> all = new HashSet<>(models.keySet());
      Set<String> replaced = new HashSet<>();
      newModels.stream().map(model -> models.get(model.name())).filter(Objects::nonNull)
          .forEach(model -> addNames(model, replaced));
      all.removeAll(replaced);
      all.addAll(added);
      if (all.size() > MAX_MODELS) {
        throw new ArgumentTypeException("too many models, DeleteObject removes a model");
      }
    }
    newModels.forEach(this::replaceOrAdd);
    changed();
  }

  private static void addNames(SystemModel model, Set<String> names) {
    names.add(model.name());
    model.classes().forEach(inner -> addNames(inner, names));
  }

  private void replaceOrAdd(SystemModel model) {
    List<SystemModel> around = around(model.name(), model);
    SystemModel old = models.get(model.name());
    if (old != null) {
      old.classes().forEach(this::drop);
    }
    add(model);
    around.forEach(outer -> models.put(outer.name(), outer));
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
  private void changed() {
    EvalEngine.incEpoch();
    forget();
  }

  private void forget() {
    meanings.clear();
    bases.clear();
    withVariables.clear();
    resolvedModels.clear();
    temporary.clear();
  }

  private boolean isLoaded(SystemModel model) {
    return models.get(model.name()) == model || resolvedModels.contains(model)
        || LibraryModels.get(model.name()) == model;
  }

  /** Keep the number of the models in the maps small which aren't loaded. */
  private void remember(SystemModel model) {
    if (isLoaded(model) || temporary.contains(model)) {
      return;
    }
    if (temporary.size() >= MAX_TEMPORARY) {
      for (SystemModel old : temporary) {
        meanings.remove(old);
        bases.remove(old);
        withVariables.remove(old);
      }
      temporary.clear();
    }
    temporary.add(model);
  }

  /** The number of the models about which something is remembered. */
  synchronized int countRemembered() {
    Set<SystemModel> all = Collections.newSetFromMap(new IdentityHashMap<>());
    all.addAll(meanings.keySet());
    all.addAll(bases.keySet());
    all.addAll(withVariables.keySet());
    return all.size();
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
        forget();
      }
    }
    return model;
  }

  /**
   * A class and how it was reached.
   *
   * @param path the full name; for an inherited class it is the one in the class which inherits it,
   *        <code>P.D.M</code> for the class <code>P.B.M</code> if <code>P.D</code> extends
   *        <code>P.B</code>
   */
  record Found(String path, SystemModel model) {
    Found(SystemModel model) {
      this(model.name(), model);
    }
  }

  /**
   * The model which a name in another model means: it is looked up in the model, in the enclosing
   * packages and in the ones they import, also among the inherited classes.
   *
   * @return <code>null</code> if there is no such model
   */
  synchronized SystemModel find(String type, SystemModel enclosing) {
    Found found = found(type, enclosing);
    return found == null ? null : found.model();
  }

  /** The model of {@link #find(String, SystemModel)} with the path to it, or <code>null</code>. */
  synchronized Found found(String type, SystemModel enclosing) {
    Optional<Found> known =
        meanings.getOrDefault(enclosing, Map.of()).get(type);
    if (known == null) {
      known = Optional.ofNullable(lookUp(type, enclosing));
      if (open.isEmpty()) {
        remember(enclosing);
        meanings.computeIfAbsent(enclosing, x -> new HashMap<>()).put(type, known);
      }
    }
    return known.orElse(null);
  }

  private Found lookUp(String type, SystemModel enclosing) {
    if (type.startsWith(SystemModel.INHERITED)) {
      SystemModel outer = findExactly(SystemModel.enclosing(enclosing.name()));
      String end = "." + type.substring(SystemModel.INHERITED.length());
      return outer == null ? null
          : withBases(outer).stream().filter(base -> !base.name().equals(outer.name()))
              .map(base -> findExactly(base.name() + end)).filter(Objects::nonNull).findFirst()
              .map(Found::new).orElse(null);
    }
    if (type.startsWith(".")) {
      return byFullName(type.substring(1));
    }
    for (String scope = enclosing.name(); !scope.isEmpty(); scope = SystemModel.enclosing(scope)) {
      SystemModel model = findExactly(scope + "." + type);
      if (model != null) {
        return new Found(model);
      }
      SystemModel outer = scope.equals(enclosing.name()) ? enclosing : findExactly(scope);
      Found found = outer == null ? null : member(new Found(outer), type);
      for (int i = 0; outer != null && found == null && i < outer.imports().size(); i++) {
        found = imported(outer.imports().get(i), type);
      }
      if (found != null) {
        return found;
      }
    }
    Found found = byFullName(type);
    // the class of another package doesn't hide a predefined name
    SystemModel model = found != null || ClockOperators.isName(type) ? null : find(type);
    return model == null ? found : new Found(model);
  }

  /**
   * The class which a name means because of an import.
   *
   * @param declaration <code>"a = P.a"</code> or <code>"P.*"</code>
   */
  private Found imported(String declaration, String type) {
    if (declaration.endsWith(".*")) {
      SystemModel outer = findExactly(declaration.substring(0, declaration.length() - 2));
      return outer == null ? null : member(new Found(outer), type);
    }
    String[] names = declaration.split(" = ");
    if (!type.equals(names[0]) && !type.startsWith(names[0] + ".")) {
      return null;
    }
    Found found = byFullName(names[1]);
    return found == null || type.equals(names[0]) ? found
        : member(found, type.substring(names[0].length() + 1));
  }

  /** The class with a full name, which may be the one of an inherited class. */
  private Found byFullName(String type) {
    // a package around the class needn't be loaded
    for (String outer = type; !outer.isEmpty(); outer = SystemModel.enclosing(outer)) {
      SystemModel model = findExactly(outer);
      if (model != null) {
        return outer.equals(type) ? new Found(model)
            : member(new Found(model), type.substring(outer.length() + 1));
      }
    }
    return null;
  }

  /** The class with a name such as <code>A.B</code> in a model, which may have inherited it. */
  synchronized SystemModel member(SystemModel model, String type) {
    Found member = member(new Found(model), type);
    return member == null ? null : member.model();
  }

  private Found member(Found outer, String type) {
    int dot = type.indexOf('.');
    String first = dot < 0 ? type : type.substring(0, dot);
    for (SystemModel base : withBases(outer.model())) {
      SystemModel model = findExactly(base.name() + "." + first);
      if (model != null) {
        Found member = outer.path().equals(base.name()) ? new Found(model)
            : new Found(outer.path() + "." + first, model);
        return dot < 0 ? member : member(member, type.substring(dot + 1));
      }
    }
    return null;
  }

  /** The literals of the enumeration which a class stands for, or <code>null</code>. */
  synchronized List<Declaration> literals(SystemModel type) {
    return withBases(type).stream().filter(SystemModel::isEnumeration).findFirst()
        .map(SystemModel::parameters).orElse(null);
  }

  /**
   * A constant of a package.
   *
   * @param name the full name; the package may have inherited the constant
   * @param path the same name, or for a constant in an inherited package the one in the class which
   *        inherits the package, see {@link Found}
   * @param model the model which declares it
   */
  record Constant(String name, String path, SystemModel model, Declaration declaration) {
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
      return constantOf(found(SystemModel.enclosing(reference), enclosing), name);
    }
    for (String scope = enclosing.name(); !scope.isEmpty(); scope = SystemModel.enclosing(scope)) {
      SystemModel model = findExactly(scope);
      Constant constant = model == null ? null : constantOf(model, name);
      for (int i = 0; model != null && constant == null && i < model.imports().size(); i++) {
        constant = importedConstant(model.imports().get(i), name);
      }
      if (constant != null) {
        return constant;
      }
    }
    return null;
  }

  private Constant importedConstant(String declaration, String name) {
    boolean isPackage = declaration.endsWith(".*");
    if (!isPackage && !declaration.startsWith(name + " = ")) {
      return null;
    }
    String fullName = declaration.substring(declaration.indexOf('=') + 1).trim();
    return constantOf(byFullName(SystemModel.enclosing(fullName)),
        isPackage ? name : fullName.substring(fullName.lastIndexOf('.') + 1));
  }

  private Constant constantOf(Found scope, String name) {
    Constant constant = scope == null ? null : constantOf(scope.model(), name);
    return constant == null ? null
        : new Constant(constant.name(), scope.path() + "." + name, constant.model(),
            constant.declaration());
  }

  /** The constant of a class, which it may have inherited, or <code>null</code>. */
  synchronized Constant constantOf(SystemModel model, String name) {
    for (SystemModel base : withBases(model)) {
      for (List<Declaration> list : List.of(base.parameters(), base.variables())) {
        for (Declaration parameter : list) {
          if (parameter.baseName().equals(name) && parameter.prefix().equals("constant")) {
            String fullName = model.name() + "." + name;
            return new Constant(fullName, fullName, base, parameter);
          }
        }
      }
    }
    return null;
  }

  /** A model and all loaded models which it extends, directly or not. */
  synchronized Collection<SystemModel> withBases(SystemModel model) {
    List<SystemModel> known = bases.get(model);
    if (known != null) {
      return known;
    }
    if (model.extendsModels().isEmpty() || !open.add(model.name())) {
      // the name of a base can't be an inherited one
      return List.of(model);
    }
    Map<String, SystemModel> all = new LinkedHashMap<>();
    Deque<SystemModel> next = new ArrayDeque<>(List.of(model));
    Set<String> added = new HashSet<>();
    try {
      while (!next.isEmpty()) {
        SystemModel base = next.pop();
        if (all.putIfAbsent(base.name(), base) == null) {
          if (open.add(base.name())) {
            added.add(base.name());
          }
          base.extendsModels().stream().map(e -> find(e.model(), base)).filter(Objects::nonNull)
              .forEach(next::add);
        }
      }
    } finally {
      open.removeAll(added);
      open.remove(model.name());
    }
    List<SystemModel> result = List.copyOf(all.values());
    if (open.isEmpty()) {
      remember(model);
      bases.put(model, result);
    }
    return result;
  }

  /**
   * The declaration of a variable whose type is a loaded class like
   * <code>type Speed = Real(unit = "m/s")</code>, with the predefined type and its attributes.
   *
   * @return <code>null</code> for a component
   */
  synchronized Declaration variable(Declaration component, SystemModel enclosing) {
    return variable(component, enclosing, new HashSet<>());
  }

  /** Whether a type is a predefined one, and not a class with the name <code>Clock</code>. */
  boolean isPredefined(String type, SystemModel enclosing) {
    return SystemModel.isVariableType(type)
        && (!type.equals(SystemModel.CLOCK) || found(type, enclosing) == null);
  }

  /** The element with the full name of its type if that is a class named like a predefined type. */
  private Declaration withClass(Declaration element, SystemModel enclosing) {
    if (!SystemModel.isVariableType(element.type()) || isPredefined(element.type(), enclosing)) {
      return element;
    }
    String type = found(element.type(), enclosing).model().name();
    return element.withType(SystemModel.isVariableType(type) ? "." + type : type,
        element.modifiers());
  }

  /** @param aliases the names of the classes which were already used */
  private Declaration variable(Declaration component, SystemModel enclosing, Set<String> aliases) {
    if (isPredefined(component.type(), enclosing)) {
      return component;
    }
    Found found =
        TableSignal.isTable(component.type()) ? null : found(component.type(), enclosing);
    if (found == null || !isAlias(found.model()) || !aliases.add(found.model().name())) {
      return null;
    }
    SystemModel alias = found.model();
    SystemModel.Extension base = alias.extendsModels().get(0);
    Declaration inner = variable(
        new Declaration(false, false, base.prefix(),
            alias.isEnumeration() ? "Integer" : base.model(),
            base.size() == null ? "x" : "x[" + base.size() + "]", base.modifiers(), null),
        alias, aliases);
    if (inner == null) {
      return null;
    }
    // the values and the size are written with the names which are known in the class
    UnaryOperator<String> outside =
        text -> ModelicaParser.mapNames(text,
            id -> outside(id, false, found, component.type(), enclosing),
            function -> ModelicaParser.isPredefined(function) ? function
                : outside(function, true, found, component.type(), enclosing));
    Map<String, String> modifiers = new LinkedHashMap<>(component.modifiers());
    inner.modifiers().forEach((key, value) -> modifiers.computeIfAbsent(key,
        x -> outside.apply(value)));
    String size = component.size();
    if (inner.size() != null) {
      String innerSize = outside.apply(inner.size());
      size = size == null ? innerSize : size + ", " + innerSize;
    }
    return component.withType(
        component.prefix().isEmpty() ? inner.prefix() : component.prefix(), inner.type(),
        size == null ? component.name() : component.baseName() + "[" + size + "]", modifiers);
  }

  /** Whether a class is one like <code>type A = B[3](start = 1)</code> or an enumeration. */
  static boolean isAlias(SystemModel type) {
    return List.of("type", "connector").contains(type.specialization())
        && type.extendsModels().size() == 1 && type.components().isEmpty()
        && type.variables().isEmpty();
  }

  /**
   * The name for a constant or function in the definition of a class, in another model which uses
   * this class. With <code>type A = Real[n]</code> in the package <code>P</code> it is
   * <code>P.n</code> for the variable <code>P.A a</code> of a model outside of <code>P</code>.
   *
   * @param id the name in the definition
   * @param alias the class
   * @param typeName the name of the class in the model <code>user</code>
   */
  private String outside(String id, boolean isFunction, Found alias, String typeName,
      SystemModel user) {
    String target = path(id, isFunction, alias.model());
    if (target == null) {
      return id;
    }
    String candidate = id;
    String name = alias.model().name();
    for (String scope = SystemModel.enclosing(name); !scope.isEmpty(); scope =
        SystemModel.enclosing(scope)) {
      String end = name.substring(scope.length());
      if (target.startsWith(scope + ".") && alias.path().endsWith(end)) {
        // the class may be an inherited one of a package with another value of the constant
        String rest = target.substring(scope.length());
        target = alias.path().substring(0, alias.path().length() - end.length()) + rest;
        if (typeName.endsWith(end)) {
          candidate = typeName.substring(0, typeName.length() - end.length()) + rest;
        }
        break;
      }
    }
    for (String text : List.of(id, candidate)) {
      if (target.equals(path(text, isFunction, user)) && !isElement(text, user)) {
        return text;
      }
    }
    return target;
  }

  /** The path of what a name in a model means: a constant, a function or an enumeration. */
  private String path(String id, boolean isFunction, SystemModel model) {
    Constant constant = isFunction ? null : constant(id, model);
    if (constant != null) {
      return constant.path();
    }
    Found found = found(id, model);
    return found == null || !isFunction && literals(found.model()) == null ? null : found.path();
  }

  /** Whether a name starts with an element of a model which isn't a constant. */
  private boolean isElement(String name, SystemModel model) {
    String id = name.split("\\.", 2)[0];
    return withBases(model).stream().flatMap(base -> declarations(base).stream())
        .anyMatch(d -> d.baseName().equals(id) && !d.isConstant());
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
    SystemModel known = withVariables.get(model);
    if (known == null) {
      known = resolved(model);
      if (isLoaded(model)) {
        resolvedModels.add(known);
      }
      remember(model);
      remember(known);
      withVariables.put(model, known);
      withVariables.put(known, known);
    }
    return known;
  }

  private SystemModel resolved(SystemModel model) {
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
    parts.variables.clear();
    Stream.concat(model.variables().stream(), model.components().stream()).forEach(component -> {
      Declaration variable = variable(component, model);
      if (variable == null) {
        parts.components.add(withClass(component, model));
      } else {
        parts.variables.add(variable);
      }
    });
    parts.parameters.replaceAll(parameter -> {
      Declaration variable = variable(parameter, model);
      return variable == null ? parameter : variable;
    });
    return parts.components.equals(model.components())
        && parts.parameters.equals(model.parameters()) ? model : parts.build();
  }

  /** The variables of a function or record in their order, with the predefined types. */
  synchronized List<Declaration> elements(SystemModel model) {
    return model.variables().stream().map(element -> {
      Declaration variable = variable(element, model);
      return variable == null ? withClass(element, model) : variable;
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
                .map(Declaration::type).filter(type -> !isPredefined(type, part)),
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
