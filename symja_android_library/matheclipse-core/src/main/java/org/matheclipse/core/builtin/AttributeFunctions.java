package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

public class AttributeFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Attributes.setEvaluator(new Attributes());
      S.ClearAttributes.setEvaluator(new ClearAttributes());
      S.SetAttributes.setEvaluator(new SetAttributes());
      S.Protect.setEvaluator(new Protect());
      S.Unprotect.setEvaluator(new Unprotect());
    }
  }

  /**
   *
   *
   * <pre>
   * Attributes(symbol)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the list of attributes which are assigned to <code>symbol</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Attributes(Plus)
   * {Flat,Listable,OneIdentity,Orderless,NumericFunction}
   * </pre>
   */
  private static final class Attributes extends AbstractFunctionEvaluator implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr expr = ast.arg1();
        if (!expr.isSymbol() && !expr.isString()
            && !(expr.isAST(S.HoldPattern, 2) && expr.first().isSymbol())) {
          // Symbol or string expected at position `2` in `1`.
          return Errors.printMessage(S.Attributes, "ssle", F.list(ast, F.C1), engine);
        }
        IExpr x = Validate.checkIdentifierHoldPattern(expr, ast, engine);
        if (x.isNIL()) {
          return F.NIL;
        }
        ISymbol symbol = (ISymbol) x;
        return ISymbol.attributesList(symbol);
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      if (leftHandSide.isAST(S.Attributes, 2)) {
        if (!leftHandSide.first().isSymbol()) {
          Errors.printMessage(builtinSymbol, "setps", F.list(leftHandSide.first()), engine);
          return rightHandSide;
        }
        ISymbol sym = (ISymbol) leftHandSide.first();
        if ((sym.getAttributes() & ISymbol.LOCKED) == ISymbol.LOCKED) {
          // Symbol `1` is locked.
          Errors.printMessage(S.Attributes, "locked", F.list(sym), engine);
          return rightHandSide;
        }
        if (sym.hasProtectedAttribute() && !(Config.UNPROTECT_ALLOWED && !Config.SHARED_JVM)) {
          // where Unprotect is not allowed the attributes of a protected symbol stay
          // Tag `1` in `2` is Protected.
          Errors.printMessage(S.ClearAttributes, "write", F.list(sym, leftHandSide), engine);
          throw new FailedException();
        }
        IAST attributeList = rightHandSide.makeList();
        for (IExpr attribute : attributeList) {
          if (attribute.isSymbol() && Attribute.of((ISymbol) attribute) == null) {
            // `1` is not a known attribute.
            Errors.printMessage(S.Attributes, "attnf", F.List(attribute), engine);
            return rightHandSide;
          }
        }
        // the new list replaces all attributes, Protected included
        final int oldAttributes = sym.getAttributes();
        sym.clearAttributes(ISymbol.ALL_ATTRIBUTES);
        IExpr temp;
        try {
          temp = engine.evaluate(F.SetAttributes(sym, rightHandSide));
        } catch (RuntimeException rex) {
          sym.setAttributes(oldAttributes);
          throw rex;
        }
        if (temp == S.Null) {
          return rightHandSide;
        }
        sym.setAttributes(oldAttributes);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.LISTABLE);
      newSymbol.putMessage(IPatternMatcher.SET, "ssle",
          F.stringx("Symbol or string expected at position `2` in `1`."));
    }
  }

  /**
   * The first element of an attribute specification which isn't a symbol: the specification
   * itself, or an element of a list.
   *
   * @return {@link F#NIL} if the specification is a symbol or a list of symbols
   */
  private static @AllowNIL IExpr nonSymbolAttribute(IExpr attributes) {
    if (attributes.isList()) {
      IAST list = (IAST) attributes;
      int index = list.indexOf(x -> !x.isSymbol());
      return index > 0 ? list.get(index) : F.NIL;
    }
    return attributes.isSymbol() ? F.NIL : attributes;
  }

  /**
   *
   *
   * <pre>
   * ClearAttributes(symbol, attrib)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * removes <code>attrib</code> from <code>symbol</code>'s attributes.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SetAttributes(f, Flat)
   * &gt;&gt; Attributes(f)
   * {Flat}
   *
   * &gt;&gt; ClearAttributes(f, Flat)
   * &gt;&gt; Attributes(f)
   * {}
   * </pre>
   *
   * <p>
   * Attributes that are not even set are simply ignored:
   *
   * <pre>
   * &gt;&gt; ClearAttributes({f}, {Flat})
   * &gt;&gt; Attributes(f)
   * {}
   * </pre>
   */
  private static final class ClearAttributes extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST list = ast.arg1().makeList();
      IExpr arg2 = engine.evaluate(ast.arg2());
      IExpr nonSymbol = nonSymbolAttribute(arg2);
      if (nonSymbol.isPresent()) {
        // Argument `1` at position `2` is expected to be a symbol.
        return Errors.printMessage(S.ClearAttributes, "sym", F.List(nonSymbol, F.C2), engine);
      }
      for (int i = 1; i < list.size(); i++) {
        IExpr temp = clearAttributes(list.get(i), arg2, ast, engine);
        if (temp.isNIL()) {
          return F.NIL;
        }
      }
      return S.Null;

      // if (ast.arg1().isSymbol()) {
      // IExpr arg2 = engine.evaluate(ast.arg2());
      // final ISymbol sym = ((ISymbol) ast.arg1());
      // return clearAttributes(sym, arg2, ast, engine);
      // }
      // return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    /**
     * Remove the attribute from the symbols existing attributes bit-set.
     *
     * @param expr
     * @param attributes
     * @param engine
     * @return {@link F#NIL} if <code>expr</code> is not a symbol
     */
    private @AllowNIL IExpr clearAttributes(final IExpr expr, IExpr attributes, IAST ast, EvalEngine engine) {
      ISymbol sym = writableSymbol(expr, ast, engine);
      if (sym == null) {
        return F.NIL;
      }
      if (sym.hasProtectedAttribute()) {
        // Tag `1` in `2` is Protected.
        Errors.printMessage(S.ClearAttributes, "write", F.list(sym, expr), EvalEngine.get());
        throw new FailedException();
      }
      if (attributes.isSymbol()) {
        ISymbol attribute = (ISymbol) attributes;
        if (!clearAttributes(sym, attribute)) {
          // `1` is not a known attribute.
          return Errors.printMessage(S.ClearAttributes, "attnf", F.List(attribute), engine);
        }
        return S.Null;
      } else {
        if (attributes.isList()) {
          final IAST lst = (IAST) attributes;
          // lst.forEach(x -> clearAttributes(sym, (ISymbol) x));
          for (int i = 1; i < lst.size(); i++) {
            if (!lst.get(i).isSymbol()) {
              continue;
            }
            ISymbol attribute = (ISymbol) lst.get(i);
            if (!clearAttributes(sym, attribute)) {
              // `1` is not a known attribute.
              return Errors.printMessage(S.ClearAttributes, "attnf", F.List(attribute), engine);
            }
          }
          return S.Null;
        }
      }
      return S.Null;
    }

    /**
     * Remove one single attribute from the symbols existing attributes bit-set.
     *
     * @param sym
     * @param attribute
     */
    private boolean clearAttributes(final ISymbol sym, ISymbol attribute) {
      Attribute known = Attribute.of(attribute);
      if (known == null || !known.isUserClearable()) {
        // not an attribute at all, or one which must not be removed - the caller reports "attnf"
        return false;
      }
      sym.clearAttributes(known.mask());
      return true;
    }
  }

  private static final class Protect extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTMutable mutable = checkIdentifiers(ast, engine);
      if (mutable.isNIL()) {
        return F.NIL;
      }
      final IASTAppendable result = F.ListAlloc(mutable.size());
      mutable.forEach(x -> {
        if (x.isSymbol()) {
          appendProtected(result, (ISymbol) x);
        }
      });
      return result;
    }

    private static void appendProtected(final IASTAppendable result, ISymbol x) {
      ISymbol symbol = x;
      if (!symbol.hasProtectedAttribute()) {
        symbol.addAttributes(Attribute.PROTECTED);
        // the name: the symbol itself would evaluate to its value in the result
        result.append(F.$str(symbol.toString()));
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Unprotect extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.UNPROTECT_ALLOWED && !Config.SHARED_JVM) {
        IASTMutable mutable = checkIdentifiers(ast, engine);
        if (mutable.isNIL()) {
          return F.NIL;
        }
        final IASTAppendable result = F.ListAlloc(mutable.size());
        mutable.forEach(x -> appendUnprotected(result, x));
        return result;
      }
      return Errors.printMessage(ast.topHead(), "error",
          F.List("Unprotect not allowed. Set Config.UNPROTECT_ALLOWED on Java level if necessary."),
          engine);
    }

    private static void appendUnprotected(final IASTAppendable result, IExpr x) {
      ISymbol symbol = (ISymbol) x;
      if (symbol.hasProtectedAttribute()) {
        symbol.clearAttributes(Attribute.PROTECTED);
        result.append(F.$str(symbol.toString()));
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * SetAttributes(symbol, attrib)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * adds <code>attrib</code> to <code>symbol</code>'s attributes.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SetAttributes(f, Flat)
   * &gt;&gt; Attributes(f)
   * {Flat}
   * </pre>
   *
   * <p>
   * Multiple attributes can be set at the same time using lists:<br>
   *
   * <pre>
   * &gt;&gt; SetAttributes({f, g}, {Flat, Orderless})
   * &gt;&gt; Attributes(g)
   * {Flat, Orderless}
   * </pre>
   */
  private static final class SetAttributes extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST list = ast.arg1().makeList();
      return setSymbolsAttributes(list, ast.arg2(), ast, engine);

      // IExpr arg1 = ast.arg1();
      // IExpr arg2 = engine.evaluate(ast.arg2());
      // final ISymbol sym = ((ISymbol) ast.arg1());
      // return addAttributes(arg1, arg2, ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    private static @AllowNIL IExpr setSymbolsAttributes(IAST listOfSymbols, IExpr attributes, IAST ast,
        EvalEngine engine) {
      attributes = engine.evaluate(attributes);
      IExpr nonSymbol = nonSymbolAttribute(attributes);
      if (nonSymbol.isPresent()) {
        // Argument `1` at position `2` is expected to be a symbol.
        return Errors.printMessage(S.SetAttributes, "sym", F.List(nonSymbol, F.C2), engine);
      }
      for (int i = 1; i < listOfSymbols.size(); i++) {
        final IExpr arg = listOfSymbols.get(i);
        if (arg.isSymbol()) {
          if (((ISymbol) arg).hasProtectedAttribute()) {
            // Tag `1` in `2` is Protected. - the evaluation around it goes on
            Errors.printMessage(S.SetAttributes, "write", F.list(arg, F.Attributes(arg)),
                EvalEngine.get());
            return S.$Failed;
          }
          if (addAttributes(arg, attributes, ast, engine).isNIL()) {
            return F.NIL;
          }
        } else {
          // Argument `1` at position `2` is expected to be a symbol.
          return Errors.printMessage(S.SetAttributes, "sym", F.List(arg, F.ZZ(i)), engine);
        }
      }
      return S.Null;
    }

    /**
     * Add the attribute to the symbols existing attributes bit-set.
     *
     * @param expr
     * @param attributes
     * @param engine
     * @return {@link F#NIL} if <code>expr</code> is not a symbol
     */
    private static @AllowNIL IExpr addAttributes(final IExpr expr, IExpr attributes, IAST ast,
        EvalEngine engine) {
      ISymbol sym = writableSymbol(expr, ast, engine);
      if (sym == null) {
        return F.NIL;
      }
      if (attributes.isSymbol()) {
        ISymbol attribute = (ISymbol) attributes;
        if (!addAttributes(sym, attribute)) {
          // `1` is not a known attribute.
          return Errors.printMessage(S.SetAttributes, "attnf", F.List(attribute), engine);
        }
      } else if (attributes.isList()) {
        final IAST lst = (IAST) attributes;
        // lst.forEach(x -> addAttributes(sym, (ISymbol) x));
        for (int i = 1; i < lst.size(); i++) {
          final ISymbol attribute = (ISymbol) lst.get(i);
          if (!addAttributes(sym, attribute)) {
            // `1` is not a known attribute.
            Errors.printMessage(S.SetAttributes, "attnf", F.List(attribute), engine);
          }
        }
      }
      return S.Null;
    }

    /**
     * Add one single attribute to the symbols existing attributes bit-set.
     *
     * @param sym
     * @param attribute
     */
    private static boolean addAttributes(final ISymbol sym, ISymbol attribute) {
      // the caller tested the symbol for Protected before the first attribute: Protected in the
      // list doesn't block the attributes after it
      Attribute known = Attribute.of(attribute);
      if (known == null) {
        // the caller reports "attnf"
        return false;
      }
      sym.addAttributes(known.mask());
      return true;
    }
  }

  /**
   * Replace every argument of <code>ast</code> by the identifier it denotes (a symbol or the
   * symbol of a <code>HoldPattern</code>).
   *
   * @return a copy of <code>ast</code> or {@link F#NIL} (with a message) if an argument is not an
   *         identifier
   */
  /**
   * Whether <code>arg</code> is a string with the metacharacters <code>*</code> or <code>@</code>;
   * a plain name stands for its symbol, which is created if it doesn't exist.
   */
  private static boolean isNamePattern(IExpr arg) {
    if (!arg.isString()) {
      return false;
    }
    String name = arg.toString();
    return name.indexOf('*') >= 0 || name.indexOf('@') >= 0;
  }

  private static IASTMutable checkIdentifiers(IAST ast, EvalEngine engine) {
    if (ast.exists(AttributeFunctions::isNamePattern)) {
      // a string is a pattern for the names of symbols: "a*" stands for every symbol whose name
      // starts with a; a pattern which matches nothing adds nothing
      IASTAppendable expanded = F.ast(ast.head(), ast.argSize());
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (isNamePattern(arg)) {
          java.util.List<ISymbol> matched =
              PatternMatching.getMatchedSymbols(arg.toString(), engine);
          // in the order of the names, not of the symbol table
          matched.sort((a, b) -> a.getSymbolName().compareTo(b.getSymbolName()));
          matched.forEach(expanded::append);
        } else {
          expanded.append(arg);
        }
      }
      ast = expanded;
    }
    IASTMutable mutable = ast.copyAST();
    for (int i = 1; i < ast.size(); i++) {
      IExpr x = Validate.checkIdentifierHoldPattern(ast.get(i), ast, engine);
      if (x.isNIL()) {
        return F.NIL;
      }
      mutable.set(i, x);
    }
    return mutable;
  }

  /**
   * The symbol whose attributes should be changed.
   *
   * @return <code>null</code> (with a message) if <code>expr</code> is not an identifier
   */
  private static ISymbol writableSymbol(final IExpr expr, IAST ast, EvalEngine engine) {
    IExpr x = Validate.checkIdentifierHoldPattern(expr, ast, engine);
    if (x.isNIL()) {
      return null;
    }
    return (ISymbol) x;
  }

  public static int getSymbolsAsAttributes(IAST listOfSymbols, EvalEngine engine) {
    int attributes = ISymbol.NOATTRIBUTE;
    for (int i = 1; i < listOfSymbols.size(); i++) {
      Attribute known = Attribute.of(listOfSymbols.get(i));
      if (known != null) {
        // an argument which is not an attribute is silently ignored here - both callers
        // (Function's 3-argument form and Compile's RuntimeAttributes) pass no error context
        attributes = known.setIn(attributes);
      }
    }
    return attributes;
  }

  /**
   * Get the attributes of this <code>expr</code> as symbolic constants in a list.
   *
   * @param expr
   * @param ast
   * @param engine
   * @return {@link F#NIL} if <code>expr</code> is not a symbol
   */
  public static IAST attributesList(final IExpr expr, IAST ast, EvalEngine engine) {
    IExpr x = Validate.checkIdentifierHoldPattern(expr, ast, engine);
    if (x.isNIL()) {
      return F.NIL;
    }
    ISymbol symbol = (ISymbol) x;
    return ISymbol.attributesList(symbol);
  }

  public static void initialize() {
    Initializer.init();
  }

  private AttributeFunctions() {}
}
