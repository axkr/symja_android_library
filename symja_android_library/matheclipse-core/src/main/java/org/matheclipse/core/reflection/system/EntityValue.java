package org.matheclipse.core.reflection.system;

import org.matheclipse.core.data.Entities;
import org.matheclipse.core.data.EntityStoreData;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <code>EntityValue(entity, property)</code> - what the data function of the entity's type says
 * about it.
 *
 * <p>
 * The entity carries its own type, so this reaches <code>ElementData</code>,
 * <code>PlanetData</code> and every other registered data function without naming any of them; see
 * {@link Entities}. Either argument may be a list, and an <code>EntityClass</code> stands for the
 * entities it contains.
 *
 * <p>
 * An <code>EntityInstance(entity, {qualifier -&gt; value, ...})</code> gets the values of its
 * entity, and so does an <code>EntityInstance(entity, amount)</code> with a <code>Quantity</code>
 * as amount where a data function answers for the type; for a type of a registered
 * <code>EntityStore</code> an amount leaves the call unevaluated. Any other qualifier is unknown,
 * and every property of it is <code>Missing("UnknownEntityInstanceQualifier", qualifier)</code>.
 *
 * <p>
 * A list of properties is always a list of properties, never one property qualified by something
 * else: a date, as <code>PlanetData(planet, {"HelioCoordinates", date})</code> takes one, has to be
 * asked of the data function itself.
 *
 * <p>
 * Where the type is registered, its data function is loaded, so anything it cannot answer is
 * genuinely unknown and says which half was: <code>Missing("UnknownEntity", {type, name})</code>
 * when it does not know the thing, <code>Missing("UnknownProperty", {type, property})</code> when
 * it does not know what was asked about it. A type nothing registered is the one case that stays
 * unevaluated instead - from here a type that does not exist and a module that was not loaded look
 * the same, and claiming the first would be a guess.
 */
public class EntityValue extends AbstractFunctionEvaluator {

  public EntityValue() {}

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    IExpr entitySpec = ast.arg1();
    if (entitySpec.isString()) {
      final String typeName = entitySpec.toString();
      IAssociation storeData = EntityStoreData.typeData(typeName, engine);
      if (storeData != null) {
        // a type of a registered EntityStore: "Entities" and "Properties" describe the type,
        // every other property is asked of each of its entities
        IExpr typeValue = EntityStoreData.typeValue(typeName, storeData, ast.arg2());
        if (typeValue.isPresent()) {
          return typeValue;
        }
        entitySpec = EntityStoreData.entityList(typeName, storeData);
      } else {
        // a bare type asks the data function itself, which is how the property list is reached:
        // EntityValue("Element", "Properties")
        IBuiltInSymbol byType = Entities.dataFunction(entitySpec);
        return byType == null ? F.NIL : Entities.ask(byType, engine, ast.arg2());
      }
    }
    if (entitySpec.isAST(S.EntityClass, 3)) {
      IExpr members = engine.evaluate(F.EntityList(entitySpec));
      if (!members.isList()) {
        return F.NIL;
      }
      entitySpec = members;
    }

    boolean severalEntities = entitySpec.isList();
    IAST entities = severalEntities ? (IAST) entitySpec : F.List(entitySpec);
    if (entities.argSize() == 0) {
      return F.CEmptyList;
    }
    String type = null;
    IASTAppendable names = F.ListAlloc(entities.argSize());
    // the qualifier of an instance nothing answers for, per entity; null for an entity or an amount
    IExpr[] unknownQualifiers = new IExpr[entities.argSize() + 1];
    boolean amount = false;
    for (int i = 1; i < entities.size(); i++) {
      IExpr each = entities.get(i);
      if (each.isAST(S.EntityInstance, 3) && each.first().isAST(S.Entity, 3)) {
        IExpr qualifier = each.second();
        if (qualifier.isQuantity()) {
          amount = true;
        } else if (!qualifier.isListOfRules(false)) {
          unknownQualifiers[i] = qualifier;
        }
        each = each.first();
      }
      String eachType = Entities.typeOf(each);
      if (!each.isAST(S.Entity, 3) || eachType == null
          || (type != null && !type.equals(eachType))) {
        // not an entity, or a collection of more than one kind of thing, which no single data
        // function answers for
        return F.NIL;
      }
      type = eachType;
      names.append(((IAST) each).arg2());
    }
    IExpr propertySpec = ast.arg2();
    boolean severalProperties = propertySpec.isList();
    IAST properties = severalProperties ? (IAST) propertySpec : F.List(propertySpec);

    // a type of a registered EntityStore hides a data function of the same name
    IAssociation storeData = EntityStoreData.typeData(type, engine);
    IBuiltInSymbol dataFunction = storeData == null ? Entities.dataFunction(type) : null;
    if (storeData == null ? dataFunction == null : amount) {
      // nothing answers for the type, or a store, which holds no data per amount
      return F.NIL;
    }
    IASTAppendable rows = F.ListAlloc(names.argSize());
    for (int i = 1; i < names.size(); i++) {
      IExpr name = names.get(i);
      IASTAppendable row = F.ListAlloc(properties.argSize());
      for (IExpr property : properties) {
        if (unknownQualifiers[i] != null) {
          row.append(unknownQualifier(unknownQualifiers[i]));
          continue;
        }
        IExpr asked = Entities.propertyOf(property, type);
        if (Entities.isQualifiedProperty(property, type)) {
          asked = Entities.qualifiedProperty(property, type);
          if (asked.isNIL() || (storeData != null && asked.isList())) {
            // a store has no values for qualifiers
            row.append(unknownPropertyQualifier(property));
            continue;
          }
        }
        if (storeData != null) {
          row.append(EntityStoreData.value(type, storeData, name, asked, engine));
          continue;
        }
        IExpr value = Entities.ask(dataFunction, engine, name, asked);
        row.append(value.isNIL() ? missing(dataFunction, engine, type, name, asked) : value);
      }
      // one property asked for is one value answered, not a list holding it
      rows.append(severalProperties ? row : row.arg1());
    }
    return severalEntities ? rows : rows.arg1();
  }

  /** The value of a property of an instance whose qualifier nothing answers for. */
  private static IExpr unknownQualifier(IExpr qualifier) {
    return F.Missing(F.stringx("UnknownEntityInstanceQualifier"), qualifier);
  }

  /** The value of a property with a qualifier nothing answers for. */
  private static IExpr unknownPropertyQualifier(IExpr property) {
    return F.Missing(F.stringx("UnknownProperty"),
        F.List(property.first(), property.second(), Entities.qualifiers(property)));
  }

  /**
   * Which half of the question the data function could not answer.
   *
   * <p>
   * It is asked once more, for the thing alone: a function that does not know the thing cannot know
   * anything about it either, and one that does knows the thing but not the property. That second
   * question is put quietly, since the first one has already reported whatever was wrong with it.
   */
  private static IExpr missing(IBuiltInSymbol dataFunction, EvalEngine engine, String type,
      IExpr name, IExpr property) {
    boolean quiet = engine.isQuietMode();
    engine.setQuietMode(true);
    IExpr known;
    try {
      known = Entities.ask(dataFunction, engine, name);
    } finally {
      engine.setQuietMode(quiet);
    }
    return known.isNIL()
        ? F.Missing(F.stringx("UnknownEntity"), F.List(F.stringx(type), name))
        : F.Missing(F.stringx("UnknownProperty"), F.List(F.stringx(type), property));
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_2;
  }
}
