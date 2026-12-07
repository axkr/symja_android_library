package org.matheclipse.core.reflection.system;

import org.matheclipse.core.data.Entities;
import org.matheclipse.core.data.EntityStoreData;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <code>EntityList(type)</code> - every entity of a type, and
 * <code>EntityList(EntityClass(type, class))</code> - those of them in a class.
 *
 * <p>
 * The entities themselves come from the data function registered for the type (see
 * {@link Entities}), so a type is listable here as soon as its function can list it and this class
 * knows nothing about any particular one. Classes are the exception: what divides the elements into
 * periods, groups, blocks and series is knowledge about elements, so that filter stays here.
 */
public class EntityList extends AbstractFunctionEvaluator {

  public EntityList() {}

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isString()) {
      IAssociation storeData = EntityStoreData.typeData(arg1.toString(), engine);
      if (storeData != null) {
        return EntityStoreData.entityList(arg1.toString(), storeData);
      }
      return Entities.entityList(arg1.toString(), engine);
    }

    // EntityList(EntityClass(type, class))
    if (arg1.isAST(S.EntityClass, 3)) {
      IAST entityClass = (IAST) arg1;
      IExpr type = entityClass.arg1();
      IExpr className = entityClass.arg2();
      if (type.isString()) {
        IAssociation storeData = EntityStoreData.typeData(type.toString(), engine);
        if (storeData != null) {
          return EntityStoreData.classMembers(type.toString(), storeData, className);
        }
      }

      if (type.isString() && type.toString().equals("Element")) {
        return getElementEntityList(className.toString().toLowerCase(), engine);
      }
    }
    return F.NIL;
  }

  private IExpr getElementEntityList(String cName, EvalEngine engine) {
    cName = cName.replace(" ", ""); // Normalize spaces
    IASTAppendable result = F.ListAlloc();

    for (int z = 1; z <= 118; z++) {
      boolean match = false;

      if (cName.startsWith("period")) {
        IExpr period = engine.evaluate(F.ElementData(F.ZZ(z), F.stringx("Period")));
        if (period.isInteger() && cName.equals("period" + period.toString())) {
          match = true;
        }
      } else if (cName.startsWith("group")) {
        IExpr group = engine.evaluate(F.ElementData(F.ZZ(z), F.stringx("Group")));
        if (group.isInteger() && cName.equals("group" + group.toString())) {
          match = true;
        }
      } else if (cName.endsWith("block")) {
        IExpr block = engine.evaluate(F.ElementData(F.ZZ(z), F.stringx("Block")));
        if (block.isString()) {
          String bStr = block.toString().replace("\"", "").toLowerCase() + "block";
          if (cName.equals(bStr)) {
            match = true;
          }
        }
      } else {
        IExpr series = engine.evaluate(F.ElementData(F.ZZ(z), F.stringx("Series")));
        if (series.isString()) {
          String sStr = series.toString().replace("\"", "").toLowerCase();
          // Normalize names like "TransitionMetals" vs "TransitionMetal"
          if (cName.equals(sStr) || cName.equals(sStr + "s") || cName.equals(sStr + "es")
              || cName.replace("metals", "metal").equals(sStr)) {
            match = true;
          }
        }
      }

      if (match) {
        IExpr name = engine.evaluate(F.ElementData(F.ZZ(z), F.stringx("Name")));
        if (name.isString()) {
          result.append(F.Entity(F.stringx("Element"), name));
        }
      }
    }

    if (result.argSize() > 0) {
      return result;
    }

    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_1;
  }
}
