package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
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
import org.matheclipse.core.interfaces.ISymbol;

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

  /** Add a model or replace the one with the same name. */
  synchronized void put(SystemModel model) {
    if (models.size() >= MAX_MODELS && !models.containsKey(model.name())) {
      throw new ArgumentTypeException("too many models, DeleteObject removes a model");
    }
    renamed.remove(model.name());
    models.put(model.name(), model);
    changed();
  }

  /**
   * An expression <code>SystemModel("name")</code> which is already evaluated may have another
   * value now.
   */
  private static void changed() {
    EvalEngine.incEpoch();
  }

  /** Replace the model <code>oldName</code> by a changed one, which may have another name. */
  synchronized void replace(String oldName, SystemModel model) {
    String newName = model.name();
    if (!oldName.equals(newName)) {
      if (models.containsKey(newName)) {
        throw new ArgumentTypeException("there is already a model " + newName);
      }
      models.remove(oldName);
      generated.remove(oldName);
      renamed.remove(newName);
      renamed.put(oldName, newName);
    }
    models.put(newName, model);
    changed();
  }

  synchronized boolean remove(String name) {
    SystemModel model = find(name);
    if (model == null) {
      return false;
    }
    generated.remove(model.name());
    models.remove(model.name());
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
    String fullName = name;
    // a renaming back and forth can't make a cycle: a name in use isn't a key of renamed
    while (!models.containsKey(fullName) && renamed.containsKey(fullName)) {
      fullName = renamed.get(fullName);
    }
    SystemModel model = models.get(fullName);
    if (model == null) {
      model = ExampleModels.load(fullName);
      if (model != null) {
        models.put(fullName, model);
        return model;
      }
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

  /**
   * The model which a name in another model means: it is looked up in the enclosing packages first.
   *
   * @return <code>null</code> if there is no such model
   */
  synchronized SystemModel find(String type, SystemModel enclosing) {
    String scope = enclosing.name();
    for (int dot = scope.lastIndexOf('.'); dot > 0; dot = scope.lastIndexOf('.')) {
      scope = scope.substring(0, dot);
      SystemModel model = find(scope + "." + type);
      if (model != null && model.name().equals(scope + "." + type)) {
        return model;
      }
    }
    return find(type);
  }

  /** The names of a model and of all loaded models it is made of. */
  Set<String> parts(SystemModel model) {
    Set<String> names = new HashSet<>();
    Deque<SystemModel> open = new ArrayDeque<>(List.of(model));
    while (!open.isEmpty()) {
      SystemModel part = open.pop();
      if (names.add(part.name())) {
        Stream.concat(part.components().stream().map(SystemModel.Declaration::type),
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
