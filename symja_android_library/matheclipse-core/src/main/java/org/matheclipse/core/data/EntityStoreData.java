package org.matheclipse.core.data;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;

/**
 * User defined entities: an <code>EntityStore(&lt;|"Types" -&gt; &lt;|type -&gt; data|&gt;|&gt;)</code>
 * and the stores registered with <code>EntityRegister</code>.
 *
 * <p>
 * The data of one type is an association with the optional keys
 * <ul>
 * <li><code>"Entities"</code> - <code>&lt;|name -&gt; &lt;|property -&gt; value, ...|&gt;, ...|&gt;</code></li>
 * <li><code>"Properties"</code> - <code>&lt;|property -&gt; &lt;|"DefaultFunction" -&gt; f, ...|&gt;,
 * ...|&gt;</code></li>
 * <li><code>"EntityClasses"</code> - <code>&lt;|class -&gt; &lt;|"Entities" -&gt; {name, ...}|&gt;,
 * ...|&gt;</code></li>
 * </ul>
 *
 * <p>
 * The registered stores belong to the evaluation session: they are kept in the engine, so that two
 * sessions sharing a JVM do not see each other's types. A type registered later hides the same type
 * of a store registered earlier, and a registered type hides a built-in data function of the same
 * name.
 */
public final class EntityStoreData {

  /** The key of the list of registered stores in the engine's remember map. */
  private static final Object REGISTRY_KEY = new Object();

  private static final IStringX TYPES = F.stringx("Types");
  private static final IStringX ENTITIES = F.stringx("Entities");
  private static final IStringX PROPERTIES = F.stringx("Properties");
  private static final IStringX ENTITY_CLASSES = F.stringx("EntityClasses");
  private static final IStringX DEFAULT_FUNCTION = F.stringx("DefaultFunction");

  private EntityStoreData() {}

  // ---------------------------------------------------------------- the store object

  /**
   * The normal form <code>EntityStore(&lt;|"Types" -&gt; &lt;|...|&gt;|&gt;)</code> of the short
   * forms <code>EntityStore("type")</code>, <code>EntityStore({"type1", "type2"})</code>,
   * <code>EntityStore("type" -&gt; data)</code> and <code>EntityStore({"type1" -&gt; data1,
   * ...})</code>.
   *
   * @return {@link F#NIL} if <code>spec</code> is none of these forms
   */
  public static @AllowNIL IAST normalize(IExpr spec) {
    IAST items = spec.isList() ? (IAST) spec : F.List(spec);
    if (items.argSize() == 0) {
      return F.NIL;
    }
    IASTAppendable rules = F.ListAlloc(items.argSize());
    for (IExpr item : items) {
      if (item.isString()) {
        rules.append(F.Rule(item, F.assoc()));
      } else if (item.isRuleAST() && item.first().isString() && item.second().isAssociation()) {
        rules.append(F.Rule(item.first(), withProperties((IAssociation) item.second())));
      } else {
        return F.NIL;
      }
    }
    return F.unaryAST1(S.EntityStore, F.assoc(F.List(F.Rule(TYPES, F.assoc(rules)))));
  }

  /**
   * The data of a type with a <code>"Properties"</code> entry which declares every property some
   * entity has a value for. Properties declared already keep their declaration and their order;
   * the others follow with an empty declaration, in the order they appear.
   */
  private static IAssociation withProperties(IAssociation data) {
    IAssociation declared = part(data, PROPERTIES);
    IASTAppendable names = F.ListAlloc();
    for (int i = 1; i < declared.size(); i++) {
      names.append(declared.getRule(i).first());
    }
    IAST added = appendEntityProperties(data, names).subList(declared.argSize() + 1);
    if (added.argSize() == 0) {
      return data;
    }
    IASTAppendable properties = F.ListAlloc(declared.argSize() + added.argSize());
    for (int i = 1; i < declared.size(); i++) {
      properties.append(declared.getRule(i));
    }
    for (IExpr name : added) {
      properties.append(F.Rule(name, F.assoc()));
    }
    IAssociation result = data.copy();
    result.appendRules(F.List(F.Rule(PROPERTIES, F.assoc(properties))));
    return result;
  }

  /**
   * The association of types of a store in normal form.
   *
   * @return <code>null</code> if <code>store</code> is not an <code>EntityStore</code> in normal
   *         form
   */
  public static IAssociation types(IExpr store) {
    if (store.isAST(S.EntityStore, 2) && store.first().isAssociation()) {
      IExpr types = ((IAssociation) store.first()).getValue(TYPES, () -> F.NIL);
      if (types.isAssociation() && isTypeTable((IAssociation) types)) {
        return (IAssociation) types;
      }
    }
    return null;
  }

  private static boolean isTypeTable(IAssociation types) {
    for (int i = 1; i < types.size(); i++) {
      IAST rule = types.getRule(i);
      if (!rule.first().isString() || !rule.second().isAssociation()) {
        return false;
      }
    }
    return true;
  }

  /** The type names of a store, as strings. */
  public static IAST typeNames(IAssociation types) {
    IASTAppendable names = F.ListAlloc(types.argSize());
    for (int i = 1; i < types.size(); i++) {
      names.append(types.getRule(i).first());
    }
    return names;
  }

  // ---------------------------------------------------------------- the registry

  /** The stores registered in this session, in the order of registration. */
  public static IAST registered(EvalEngine engine) {
    IExpr stores = engine.getRemember(REGISTRY_KEY);
    return stores == null ? F.CEmptyList : (IAST) stores;
  }

  /**
   * Register a store in normal form.
   *
   * @return the names of the types the store contains
   */
  public static IAST register(IAST store, IAssociation types, EvalEngine engine) {
    IAST names = typeNames(types);
    // a type registered again replaces its earlier registration
    unregister(names, engine);
    IASTAppendable stores = registered(engine).copyAppendable();
    stores.append(store);
    engine.putRememberMap(REGISTRY_KEY, stores);
    return names;
  }

  /**
   * Remove types from the registered stores. A store which has no type left is dropped.
   *
   * @param names the type names as strings
   * @return the names which were registered
   */
  public static IAST unregister(IAST names, EvalEngine engine) {
    IAST stores = registered(engine);
    IASTAppendable removed = F.ListAlloc(names.argSize());
    IASTAppendable kept = F.ListAlloc(stores.argSize());
    for (IExpr store : stores) {
      IAssociation types = types(store);
      IASTAppendable rules = F.ListAlloc(types.argSize());
      for (int i = 1; i < types.size(); i++) {
        IAST rule = types.getRule(i);
        if (names.contains(rule.first())) {
          if (!removed.contains(rule.first())) {
            removed.append(rule.first());
          }
        } else {
          rules.append(rule);
        }
      }
      if (rules.argSize() == types.argSize()) {
        kept.append(store);
      } else if (rules.argSize() > 0) {
        kept.append(F.unaryAST1(S.EntityStore, F.assoc(F.List(F.Rule(TYPES, F.assoc(rules))))));
      }
    }
    engine.putRememberMap(REGISTRY_KEY, kept);
    return removed;
  }

  /**
   * The data of a registered type.
   *
   * @return <code>null</code> if no registered store contains <code>type</code>
   */
  public static IAssociation typeData(String type, EvalEngine engine) {
    if (type == null) {
      return null;
    }
    IAST stores = registered(engine);
    IStringX key = F.stringx(type);
    for (int i = stores.argSize(); i >= 1; i--) {
      IAssociation types = types(stores.get(i));
      if (types != null) {
        IExpr data = types.getValue(key, () -> F.NIL);
        if (data.isAssociation()) {
          return (IAssociation) data;
        }
      }
    }
    return null;
  }

  // ---------------------------------------------------------------- the queries

  private static IAssociation part(IAssociation data, IStringX key) {
    IExpr part = data.getValue(key, () -> F.NIL);
    return part.isAssociation() ? (IAssociation) part : F.assoc();
  }

  /** Every entity of a type. */
  public static IAST entityList(String type, IAssociation data) {
    IAssociation entities = part(data, ENTITIES);
    IASTAppendable list = F.ListAlloc(entities.argSize());
    for (int i = 1; i < entities.size(); i++) {
      list.append(Entities.entity(type, entities.getRule(i).first()));
    }
    return list;
  }

  /**
   * Every property of a type, declared or only given a value by some entity, sorted by name.
   */
  public static IAST propertyList(String type, IAssociation data) {
    IAssociation properties = part(data, PROPERTIES);
    IASTAppendable names = F.ListAlloc(properties.argSize());
    for (int i = 1; i < properties.size(); i++) {
      names.append(properties.getRule(i).first());
    }
    return sortedProperties(type, appendEntityProperties(data, names));
  }

  /**
   * Append to <code>names</code> every property some entity has a value for which is not in it
   * yet, in the order they appear.
   *
   * @return <code>names</code>
   */
  private static IASTAppendable appendEntityProperties(IAssociation data, IASTAppendable names) {
    IAssociation entities = part(data, ENTITIES);
    for (int i = 1; i < entities.size(); i++) {
      IExpr values = entities.getRule(i).second();
      if (values.isAssociation()) {
        IAssociation assoc = (IAssociation) values;
        for (int j = 1; j < assoc.size(); j++) {
          IExpr name = assoc.getRule(j).first();
          if (!names.contains(name)) {
            names.append(name);
          }
        }
      }
    }
    return names;
  }

  /**
   * <code>EntityProperty(type, name)</code> for each name, sorted alphabetically by the name with
   * case as the tie breaker.
   */
  public static IAST sortedProperties(String type, IAST names) {
    java.util.List<String> sorted = new java.util.ArrayList<String>(names.argSize());
    for (IExpr name : names) {
      sorted.add(name.toString());
    }
    sorted.sort(java.util.Comparator.comparing((String n) -> n.toLowerCase(java.util.Locale.US))
        .thenComparing(java.util.Comparator.reverseOrder()));
    IASTAppendable list = F.ListAlloc(sorted.size());
    for (String name : sorted) {
      list.append(F.binaryAST2(S.EntityProperty, F.stringx(type), F.stringx(name)));
    }
    return list;
  }

  /** Every entity class of a type. */
  public static IAST classList(String type, IAssociation data) {
    IAssociation classes = part(data, ENTITY_CLASSES);
    IASTAppendable list = F.ListAlloc(classes.argSize());
    for (int i = 1; i < classes.size(); i++) {
      list.append(F.binaryAST2(S.EntityClass, F.stringx(type), classes.getRule(i).first()));
    }
    return list;
  }

  /**
   * The entities of a class.
   *
   * @return {@link F#NIL} if the type has no such class
   */
  public static @AllowNIL IAST classMembers(String type, IAssociation data, IExpr className) {
    IExpr entityClass = part(data, ENTITY_CLASSES).getValue(className, () -> F.NIL);
    if (!entityClass.isAssociation()) {
      return F.NIL;
    }
    IExpr members = ((IAssociation) entityClass).getValue(ENTITIES, () -> F.NIL);
    if (!members.isList()) {
      return F.NIL;
    }
    return F.mapList((IAST) members, name -> Entities.entity(type, name));
  }

  /**
   * The value of a property of a type itself: <code>"Entities"</code> and <code>"Properties"</code>.
   * Any other property of a type is a property of each of its entities.
   *
   * @return {@link F#NIL} for any other property
   */
  public static @AllowNIL IExpr typeValue(String type, IAssociation data, IExpr property) {
    if (!property.isString()) {
      return F.NIL;
    }
    switch (property.toString()) {
      case "Entities":
        return entityList(type, data);
      case "Properties":
        return propertyList(type, data);
      default:
        return F.NIL;
    }
  }

  /** The classes an entity is a member of. */
  private static IAST classesOf(String type, IAssociation data, IExpr name) {
    IAssociation classes = part(data, ENTITY_CLASSES);
    IASTAppendable list = F.ListAlloc();
    for (int i = 1; i < classes.size(); i++) {
      IAST rule = classes.getRule(i);
      if (rule.second().isAssociation()) {
        IExpr members = ((IAssociation) rule.second()).getValue(ENTITIES, () -> F.NIL);
        if (members.isList() && ((IAST) members).contains(name)) {
          list.append(F.binaryAST2(S.EntityClass, F.stringx(type), rule.first()));
        }
      }
    }
    return list;
  }

  /**
   * The value of a property of an entity.
   *
   * <p>
   * A value the entity has is returned as it is. Without one, a declared property with a
   * <code>"DefaultFunction"</code> is computed from the entity, and any other declared property is
   * <code>Missing("NotAvailable")</code>. An undeclared property which no entity has is unknown, and
   * so is a name the type does not contain.
   */
  public static IExpr value(String type, IAssociation data, IExpr name, IExpr property,
      EvalEngine engine) {
    IExpr values = part(data, ENTITIES).getValue(name, () -> F.NIL);
    if (!values.isAssociation()) {
      return F.Missing(F.stringx("UnknownEntity"), F.List(F.stringx(type), name));
    }
    IExpr value = ((IAssociation) values).getValue(property, () -> F.NIL);
    if (value.isPresent()) {
      return value;
    }
    IExpr declared = part(data, PROPERTIES).getValue(property, () -> F.NIL);
    if (declared.isAssociation()) {
      IExpr function = ((IAssociation) declared).getValue(DEFAULT_FUNCTION, () -> F.NIL);
      if (function.isPresent()) {
        return engine.evaluate(F.unaryAST1(function, Entities.entity(type, name)));
      }
      return F.Missing(F.stringx("NotAvailable"));
    }
    if (declared.isPresent()) {
      return F.Missing(F.stringx("NotAvailable"));
    }
    if (property.equals(ENTITY_CLASSES)) {
      return classesOf(type, data, name);
    }
    IAST properties = propertyList(type, data);
    if (properties.contains(F.binaryAST2(S.EntityProperty, F.stringx(type), property))) {
      return F.Missing(F.stringx("NotAvailable"));
    }
    return F.Missing(F.stringx("UnknownProperty"), F.List(F.stringx(type), property));
  }
}
