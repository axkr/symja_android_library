package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.data.Entities;
import org.matheclipse.core.data.EntityStoreData;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class EntityFunctions {

  private static class Initializer {

    private static void init() {
      S.RGBColor.setEvaluator(new RGBColor());
      S.Entity.setEvaluator(new Entity());
      S.CanonicalName.setEvaluator(new CanonicalName());
      S.EntityClassList.setEvaluator(new EntityClassList());
      S.EntityInstance.setEvaluator(new EntityInstance());
      S.EntityProperties.setEvaluator(new EntityProperties());
      S.EntityRegister.setEvaluator(new EntityRegister());
      S.EntityStore.setEvaluator(new EntityStore());
      S.EntityStores.setEvaluator(new EntityStores());
      S.EntityUnregister.setEvaluator(new EntityUnregister());
    }
  }

  /**
   * <code>CanonicalName(entity)</code> - the name of an <code>Entity</code>, an
   * <code>EntityProperty</code> or an <code>EntityClass</code>; a list gives the list of names.
   */
  private static class CanonicalName extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        IASTAppendable names = F.ListAlloc(arg1.argSize());
        for (IExpr each : (IAST) arg1) {
          IExpr name = canonicalName(each);
          if (name.isNIL()) {
            // CanonicalName: `1` is not an entity.
            return Errors.printMessage(S.CanonicalName, "noent", F.List(each), engine);
          }
          names.append(name);
        }
        return names;
      }
      IExpr name = canonicalName(arg1);
      if (name.isNIL()) {
        // CanonicalName: `1` is not an entity.
        return Errors.printMessage(S.CanonicalName, "noent", F.List(arg1), engine);
      }
      return name;
    }

    private static @AllowNIL IExpr canonicalName(IExpr expr) {
      if (expr.isAST(S.Entity, 3) || expr.isAST(S.EntityClass, 3)
          || expr.isAST(S.EntityProperty, 3)) {
        return expr.second();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * The type named by a string, an <code>Entity</code>, an <code>EntityClass</code> or an
   * <code>EntityProperty</code>.
   */
  private static String typeName(IExpr expr) {
    return expr.isString() ? expr.toString() : Entities.typeOf(expr);
  }

  /** <code>EntityClassList(type)</code> - the entity classes of a type of a registered store. */
  private static class EntityClassList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      String type = typeName(ast.arg1());
      IAssociation data = EntityStoreData.typeData(type, engine);
      return data == null ? F.NIL : EntityStoreData.classList(type, data);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>EntityInstance(entity, amount)</code> - an amount of an entity, such as
   * <code>Quantity(2, "Kilograms")</code> of it; <code>EntityInstance(entity, {qualifier -&gt;
   * value, ...})</code> - the entity with qualifiers.
   *
   * <p>
   * It stays as it is, with any arguments. <code>EntityProperties</code> and
   * <code>EntityClassList</code> take the type of its entity. <code>EntityValue</code> answers for an
   * amount as for the entity itself; another qualifier gives
   * <code>Missing("UnknownEntityInstanceQualifier", qualifier)</code>.
   * <code>EntityInstance(entity, qualifier)[property]</code> is the same as <code>EntityValue</code>
   * of it.
   */
  private static class EntityInstance extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.head().isAST(S.EntityInstance, 3)) {
        IExpr value = engine.evaluate(F.binaryAST2(S.EntityValue, ast.head(), ast.arg1()));
        return value.isAST(S.EntityValue) ? F.NIL : value;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.addAttributes(ISymbol.READPROTECTED);
    }
  }

  /**
   * <code>EntityProperties(type)</code> - the properties of a type as <code>EntityProperty</code>
   * objects, from a registered store or from the data function of the type.
   */
  private static class EntityProperties extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      String type = typeName(ast.arg1());
      if (type == null) {
        return F.NIL;
      }
      IAssociation data = EntityStoreData.typeData(type, engine);
      if (data != null) {
        return EntityStoreData.propertyList(type, data);
      }
      IBuiltInSymbol dataFunction = Entities.dataFunction(type);
      if (dataFunction == null) {
        return F.NIL;
      }
      IExpr properties = Entities.ask(dataFunction, engine, F.stringx("Properties"));
      if (!properties.isList()) {
        return F.NIL;
      }
      return EntityStoreData.sortedProperties(type,
          F.mapList((IAST) properties, p -> p.isAST(S.EntityProperty, 3) ? p.second() : p));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>EntityRegister(store)</code> - make the types of an <code>EntityStore</code> known to
   * <code>EntityValue</code>, <code>EntityList</code> and the other entity functions in this
   * session. Returns the names of the registered types.
   */
  private static class EntityRegister extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr store = ast.arg1();
      IAssociation types = EntityStoreData.types(store);
      if (types == null) {
        return F.NIL;
      }
      return EntityStoreData.register((IAST) store, types, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>EntityStore(types)</code> - a store of user defined entity types. The short forms
   * <code>EntityStore("type")</code>, <code>EntityStore("type" -&gt; data)</code> and their lists
   * are written in the normal form <code>EntityStore(&lt;|"Types" -&gt; &lt;|...|&gt;|&gt;)</code>.
   */
  private static class EntityStore extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && !ast.arg1().isAssociation()) {
        return EntityStoreData.normalize(ast.arg1());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>EntityStores()</code> - the stores registered in this session. */
  private static class EntityStores extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return EntityStoreData.registered(engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  /**
   * <code>EntityUnregister(type)</code> - remove a type, a list of types or the types of a store
   * from the registered stores.
   */
  private static class EntityUnregister extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IAST names;
      if (arg1.isString()) {
        names = F.List(arg1);
      } else if (arg1.isList() && ((IAST) arg1).forAll(x -> x.isString())) {
        names = (IAST) arg1;
      } else {
        IAssociation types = EntityStoreData.types(arg1);
        if (types == null) {
          return F.NIL;
        }
        names = EntityStoreData.typeNames(types);
      }
      EntityStoreData.unregister(names, engine);
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>Entity(type, name)[property]</code> - the value <code>EntityValue(Entity(type, name),
   * property)</code> gives. The entity itself stays as it is, and so does the call when no data
   * function answers for the type.
   */
  private static class Entity extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.head().isAST(S.Entity, 3)) {
        IExpr value = engine.evaluate(F.binaryAST2(S.EntityValue, ast.head(), ast.arg1()));
        return value.isAST(S.EntityValue) ? F.NIL : value;
      }
      return F.NIL;
    }
  }

  private static class RGBColor extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.arg1().isString()) {
        return hexStringToRGBColor(ast.arg1().toString());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * Convert a hexadecimal color string in one of the notations <code>#RGB</code>,
   * <code>#RRGGBB</code> or <code>#RRGGBBAA</code> into an {@link S#RGBColor} expression with the
   * channel values scaled from <code>0.0</code> to <code>1.0</code>.
   *
   * @param hexString the color string including the leading <code>#</code> character
   * @return {@link F#NIL} if <code>hexString</code> isn't one of the supported notations
   */
  private static @AllowNIL IExpr hexStringToRGBColor(String hexString) {
    if (hexString.length() < 2 || hexString.charAt(0) != '#') {
      return F.NIL;
    }
    final String digits = hexString.substring(1);
    // #RGB, #RRGGBB and #RRGGBBAA
    final int digitsPerChannel;
    switch (digits.length()) {
      case 3:
        digitsPerChannel = 1;
        break;
      case 6:
      case 8:
        digitsPerChannel = 2;
        break;
      default:
        return F.NIL;
    }

    final int numberOfChannels = digits.length() / digitsPerChannel;
    IExpr[] channels = new IExpr[numberOfChannels];
    for (int i = 0; i < numberOfChannels; i++) {
      int value = 0;
      for (int j = 0; j < digitsPerChannel; j++) {
        int digit = Character.digit(digits.charAt(i * digitsPerChannel + j), 16);
        if (digit < 0) {
          return F.NIL;
        }
        value = value * 16 + digit;
      }
      if (digitsPerChannel == 1) {
        // in the short notation every digit is duplicated, i.e. #F00 is the same as #FF0000
        value = value * 16 + value;
      }
      channels[i] = F.num(value / 255.0);
    }

    return numberOfChannels == 3 //
        ? F.RGBColor(channels[0], channels[1], channels[2])
        : F.RGBColor(channels[0], channels[1], channels[2], channels[3]);
  }

  public static void initialize() {
    Initializer.init();
  }

  private EntityFunctions() {}
}
