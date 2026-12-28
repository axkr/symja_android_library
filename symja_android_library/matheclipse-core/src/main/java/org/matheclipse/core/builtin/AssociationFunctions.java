package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.ICoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.eval.util.MutableInt;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

public class AssociationFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AssociateTo.setEvaluator(new AssociateTo());
      S.Association.setEvaluator(new Association());
      S.AssociationComap.setEvaluator(new AssociationComap());
      S.AssociationMap.setEvaluator(new AssociationMap());
      S.JoinAcross.setEvaluator(new JoinAcross());
      S.AssociationThread.setEvaluator(new AssociationThread());
      S.CharacterCounts.setEvaluator(new CharacterCounts(false));
      S.Counts.setEvaluator(new Counts());
      S.KeyDrop.setEvaluator(new KeyDrop());
      S.KeyExistsQ.setEvaluator(new KeyExistsQ());
      S.Key.setEvaluator(new Key());
      S.Keys.setEvaluator(new Keys());
      S.KeySelect.setEvaluator(new KeySelect());
      S.KeySort.setEvaluator(new KeySort());
      S.KeyTake.setEvaluator(new KeyTake());
      S.KeyValueMap.setEvaluator(new KeyValueMap());
      S.LetterCounts.setEvaluator(new CharacterCounts(true));
      S.Lookup.setEvaluator(new Lookup());
      S.Merge.setEvaluator(new Merge());
      S.Query.setEvaluator(new Query());
      S.Structure.setEvaluator(new Structure());
      S.Summary.setEvaluator(new Summary());
      S.Values.setEvaluator(new Values());
    }
  }

  /**
   *
   *
   * <pre>
   * <code>AssociateTo(assoc, rule)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * append <code>rule</code> to the association <code>assoc</code> and assign the result to
   * <code>assoc</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>AssociateTo(assoc, list-of-rules)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * append the <code>list-of-rules</code> to the association <code>assoc</code> and assign the
   * result to <code>assoc</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; assoc = &lt;|&quot;A&quot; -&gt; &lt;|&quot;a&quot; -&gt; 1, &quot;b&quot; -&gt; 2, &quot;c&quot; -&gt; 3|&gt;|&gt;
   * &lt;|A-&gt;&lt;|a-&gt;1,b-&gt;2,c-&gt;3|&gt;|&gt;
   *
   * &gt;&gt; AssociateTo(assoc, &quot;A&quot; -&gt; 11)
   * &lt;|A-&gt;11|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="AssociationQ.md">AssociationQ</a>,
   * <a href="AssociationMap.md">AssociationMap</a>,
   * <a href="AssociationThread.md">AssociationThread</a>, <a href="Counts.md">Counts</a>,
   * <a href="Lookup.md">Lookup</a>, <a href="KeyExistsQ.md">KeyExistsQ</a>,
   * <a href="Keys.md">Keys</a>, <a href="KeySort.md">KeySort</a>, <a href="Values.md">Values</a>
   */
  private static final class AssociateTo extends AbstractCoreFunctionEvaluator {

    private static class AssociateToFunction implements Function<IExpr, IExpr> {
      private final IExpr value;

      public AssociateToFunction(final IExpr value) {
        this.value = value;
      }

      @Override
      public IExpr apply(final IExpr symbolValue) {
        if (symbolValue.isAssociation()) {
          if (value.isRuleAST() || value.isListOfRules() || value.isAssociation()) {
            IAssociation result = ((IAssociation) symbolValue); // .copy();
            EvalEngine.get().changeRules(result, (IAST) value,
                () -> result.appendRules((IAST) value));
            return result;
          } else {
            // The argument is not a rule or a list of rules.
            return Errors.printMessage(S.AssociateTo, "invdt", F.List(), EvalEngine.get());
          }
        }
        // The argument `1` is not a valid Association.
        return Errors.printMessage(S.AssociateTo, "invak", F.list(symbolValue), EvalEngine.get());
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr leftHandSide = ast.arg1();
      if (leftHandSide.isSymbol()) {
        ISymbol sym = (ISymbol) leftHandSide;
        IExpr arg2 = engine.evaluate(ast.arg2());
        Function<IExpr, IExpr> function = new AssociateToFunction(arg2);
        IExpr[] results = sym.reassignSymbolValue(function, S.AssociateTo, engine);
        if (results != null) {
          return results[1];
        }
        return F.NIL;
      }
      if (leftHandSide.isASTSizeGE(S.Part, 3) && leftHandSide.first().isSymbol()) {
        ISymbol sym = (ISymbol) leftHandSide.first();
        return assignPartTo(sym, (IAST) leftHandSide, ast, engine);
      }

      // `1` is not a variable with a value, so its value cannot be changed.
      return Errors.printMessage(ast.topHead(), "rvalue", F.list(leftHandSide), engine);
    }

    private static IExpr assignPartTo(ISymbol symbol, IAST part, final IAST ast,
        EvalEngine engine) {
      if (symbol.hasAssignedSymbolValue()) {
        IExpr value = ast.arg2();
        if (value.isRuleAST() || value.isListOfRules() || value.isAssociation()) {
          IExpr oldValue = engine.evaluate(part);
          if (oldValue.isAssociation()) {
            IAssociation newResult = ((IAssociation) oldValue).copy();
            newResult.appendRules((IAST) value);
            engine.evaluate(F.Set(part, newResult));
            return symbol.assignedValue();
          }
          // The argument `1` is not a valid Association.
          return Errors.printMessage(ast.topHead(), "invak", F.list(oldValue), EvalEngine.get());
        }
        // The argument is not a rule or a list of rules.
        return Errors.printMessage(ast.topHead(), "invdt", F.List(), EvalEngine.get());
      }
      // `1` is not a variable with a value, so its value cannot be changed.
      return Errors.printMessage(ast.topHead(), "rvalue", F.list(symbol), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Association(list-of-rules)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a <code>key-&gt;value</code> association map from the <code>list-of-rules</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Association({ahey-&gt;avalue, bkey-&gt;bvalue, ckey-&gt;cvalue})
   * &lt;|akey-&gt;avalue,bkey-&gt;bvalue,ckey-&gt;cvalue|&gt;
   * </code>
   * </pre>
   *
   * <p>
   * <code>Association</code> is the head of associations:
   *
   * <pre>
   * <code>&gt;&gt; Head(&lt;|a -&gt; x, b -&gt; y, c -&gt; z|&gt;)
   * Association
   *
   * &gt;&gt; &lt;|a -&gt; x, b -&gt; y|&gt;
   * &lt;|a -&gt; x, b -&gt; y|&gt;
   *
   * &gt;&gt; Association({a -&gt; x, b -&gt; y})
   * &lt;|a -&gt; x, b -&gt; y|&gt;
   * </code>
   * </pre>
   *
   * <p>
   * Associations can be nested:
   *
   * <pre>
   * <code>&gt;&gt; &lt;|a -&gt; x, b -&gt; y, &lt;|a -&gt; z, d -&gt; t|&gt;|&gt;
   * &lt;|a -&gt; z, b -&gt; y, d -&gt; t|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="AssociationQ.md">AssociationQ</a>, <a href="Counts.md">Counts</a>,
   * <a href="Keys.md">Keys</a>, <a href="KeySort.md">KeySort</a>, <a href="Lookup.md">Lookup</a>,
   * <a href="Values.md">Values</a>
   */
  private static class Association extends AbstractEvaluator implements ISetEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAssociation()) {
        return F.NIL;
      }
      if (ast.head() != S.Association) {
        return F.NIL;
      }
      if (ast.isAST0()) {
        return F.assoc(F.List());
      } else if (ast.size() > 1) {
        IASTMutable assocList = F.NIL;
        boolean evaled = false;
        try {
          assocList = ast.copy();
          for (int i = 1; i < ast.size(); i++) {
            final IExpr arg = ast.get(i);
            if (!arg.isAssociation()) {
              final IExpr temp = engine.evaluateNIL(arg);
              if (temp.isPresent()) {
                evaled = true;
                assocList.set(i, temp);
              }
            }
          }

          IAssociation assoc = F.assoc();
          for (int i = 1; i < assocList.size(); i++) {
            final IExpr arg = assocList.get(i);
            // only a rule, a list of rules or an association defines the rules of the result; an
            // arbitrary head like `f(a->1)` isn't a valid element of an association
            if (arg.isRuleAST() || arg.isList() || arg.isAssociation()) {
              assoc.appendRules((IAST) arg);
            } else if (arg.isAST(S.Splice) && arg.argSize() >= 1 && arg.first().isList()
                && (arg.argSize() == 1 || arg.second() == S.Association)) {
              // <|a->1, Splice({b->2,c->3})|> is <|a->1,b->2,c->3|>
              assoc.appendRules((IAST) arg.first());
            } else {
              return evaled ? assocList : F.NIL;
            }
          }
          return assoc;
        } catch (ValidateException ve) {
          Errors.printMessage(S.Association, ve, engine);
        }
        return evaled ? assocList : F.NIL;
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
    }

    @Override
    public IExpr evaluateSet(IExpr leftHandSide, IExpr rightHandSide,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      leftHandSide = uncurryKeys(leftHandSide);
      if (leftHandSide.head().isSymbol()) {
        ISymbol symbol = (ISymbol) leftHandSide.head();

        IExpr temp = symbol.assignedValue();
        if (temp == null) {
          // `1` is not a variable with a value, so its value cannot be changed.
          return Errors.printMessage(builtinSymbol, "rvalue", F.list(symbol), engine);
        } else {
          if (symbol.hasProtectedValue()) {
            // Symbol `1` is Protected.
            return Errors.printMessage(builtinSymbol, "wrsym", F.list(symbol), EvalEngine.get());
          }
          try {
            IExpr lhsHead = engine.evaluate(symbol);
            if (lhsHead.isAssociation()) {
              if (leftHandSide.isAST0()) {
                // `1` called with `2` arguments; 1 argument is expected.
                Errors.printMessage(builtinSymbol, "argx",
                    F.list(symbol, F.ZZ(leftHandSide.argSize())), engine);
                return rightHandSide;
              }
              IExpr assoc = assignKeys((IAssociation) lhsHead, (IAST) leftHandSide, 1,
                  rightHandSide, builtinSymbol, engine);
              if (assoc.isPresent()) {
                symbol.assignValue(assoc, false);
              }
              return rightHandSide;
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(builtinSymbol, ve, engine);
          }
        }
      }
      Errors.printMessage(builtinSymbol, "setps", F.list(leftHandSide.head()), engine);
      return rightHandSide;
    }

    /**
     * <code>a[k1][k2][k3]</code> addresses the same nested value as <code>a[k1, k2, k3]</code>: the
     * keys of the curried applications are collected, outermost first, into one application of the
     * innermost head. Anything else is returned unchanged.
     */
    private static IExpr uncurryKeys(IExpr leftHandSide) {
      if (!leftHandSide.isAST() || !leftHandSide.head().isAST()) {
        return leftHandSide;
      }
      java.util.ArrayDeque<IAST> applications = new java.util.ArrayDeque<IAST>();
      IExpr expr = leftHandSide;
      while (expr.isAST() && !expr.isAssociation()) {
        applications.push((IAST) expr);
        expr = expr.head();
      }
      if (!expr.isSymbol()) {
        return leftHandSide;
      }
      IASTAppendable keys = F.ast(expr);
      for (IAST application : applications) {
        keys.appendArgs(application);
      }
      return keys;
    }

    /**
     * Assign the <code>value</code> to the association for the keys which are given by the
     * arguments of the <code>keys</code> expression, starting at <code>keyPosition</code>.
     * <code>assoc(key1, key2,...) = value</code>
     *
     * <p>
     * If <code>keyPosition</code> points to the last key, an existing rule will be updated or a new
     * <code>key->value</code> rule will be appended to the association. Otherwise the key must
     * already be mapped to a nested association, because an intermediate key can't be created
     * automatically.
     *
     * <p>
     * The keys are used as they are. A <code>Key(...)</code> expression isn't unwrapped, because an
     * association which is applied to arguments uses these arguments as the keys. This is different
     * from the <code>assoc[[key1, key2,...]] = value</code> assignment.
     *
     * @param assoc the association in which the value should be assigned
     * @param keys the left-hand-side of the assignment, whose arguments are the keys
     * @param keyPosition the position of the current key in <code>keys</code>
     * @param value
     * @param builtinSymbol
     * @param engine the evaluation engine
     * @return {@link F#NIL} if the assignment couldn't be made
     */
    private static @AllowNIL IExpr assignKeys(IAssociation assoc, IAST keys, int keyPosition, IExpr value,
        IBuiltInSymbol builtinSymbol, EvalEngine engine) {
      final IExpr key = engine.evaluate(keys.get(keyPosition));
      if (keyPosition == keys.argSize()) {
        IAssociation result = assoc.copy();
        // `a[k] := v` keeps v unevaluated until the key is read, the same way `f[x] := v` does.
        // Storing it eagerly made `a[\"Self\"] := a` an association that contains itself, and
        // evaluating that never ends.
        final IAST rule =
            builtinSymbol == S.SetDelayed ? F.RuleDelayed(key, value) : F.Rule(key, value);
        engine.changeRules(result, rule, () -> result.appendRule(rule));
        return result;
      }
      final int index = assoc.getRulePosition(key);
      if (index == 0) {
        // The value for the key `1` does not exist.
        return Errors.printMessage(builtinSymbol, "kval", F.list(key), engine);
      }
      final IExpr nested = assoc.getValue(index);
      if (!nested.isAssociation()) {
        // WMA leaves the association unchanged without a message
        return F.NIL;
      }
      IExpr temp =
          assignKeys((IAssociation) nested, keys, keyPosition + 1, value, builtinSymbol, engine);
      if (temp.isNIL()) {
        return F.NIL;
      }
      IAssociation result = assoc.copy();
      final IAST rule = assoc.getRule(index).setAtCopy(2, temp);
      engine.changeRules(result, rule, () -> result.appendRule(rule));
      return result;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>AssociationMap(header, &lt;|k1-&gt;v1, k2-&gt;v2,...|&gt;)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create an association <code>&lt;|header(k1-&gt;v1), header(k2-&gt;v2),...|&gt;</code> with the
   * rules mapped by the <code>header</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>AssociationMap(header, {k1, k2,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create an association <code>&lt;|k1-&gt;header(k1), k2-&gt;header(k2),...|&gt;</code> with the
   * rules mapped by the <code>header</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; AssociationMap(Reverse,&lt;|U-&gt;1,V-&gt;2|&gt;)
   * &lt;|1-&gt;U,2-&gt;V|&gt;
   *
   * &gt;&gt; AssociationMap(f,{U,V})
   * &lt;|U-&gt;f(U),V-&gt;f(V)|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="AssociationQ.md">AssociationQ</a>,
   * <a href="AssociationThread.md">AssociationThread</a>, <a href="Counts.md">Counts</a>,
   * <a href="Lookup.md">Lookup</a>, <a href="KeyExistsQ.md">KeyExistsQ</a>,
   * <a href="Keys.md">Keys</a>, <a href="KeySort.md">KeySort</a>, <a href="Values.md">Values</a>
   */
  /**
   * <code>AssociationComap({f1, f2, ...}, x)</code> - the association
   * <code>&lt;|f1 -&gt; f1(x), f2 -&gt; f2(x), ...|&gt;</code>.
   */
  private static final class AssociationComap extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr functions = ast.arg1();
      IExpr x = ast.arg2();
      if (!functions.isList()) {
        // The argument `1` is not a list.
        return Errors.printMessage(S.AssociationComap, "invl", F.list(functions), engine);
      }
      IAssociation result = F.assoc();
      for (IExpr f : (IAST) functions) {
        result.appendRule(F.Rule(f, engine.evaluate(F.unaryAST1(f, x))));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // AssociationComap({f1, f2, ...})(x) is AssociationComap({f1, f2, ...}, x)
      return ARGS_2_2_2;
    }
  }

  /**
   * <code>JoinAcross(a, b, spec)</code>, <code>JoinAcross(a, b, spec, "Inner" | "Left" | "Right" |
   * "Outer")</code> - join the associations of the lists <code>a</code> and <code>b</code> whose
   * values for the keys <code>spec</code> agree. <code>spec</code> is a key, a list of keys or
   * <code>Key(ka) -&gt; Key(kb)</code>. A key of both associations keeps the value of
   * <code>a</code>, unless the option <code>KeyCollisionFunction -&gt; f</code> renames it to the
   * two keys of <code>f(key)</code>. The missing values of unmatched rows are
   * <code>Missing("Unmatched")</code>.
   */
  private static final class JoinAcross extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      IExpr collision = F.NIL;
      while (argSize > 3 && ast.get(argSize).isRuleAST()) {
        IExpr option = ast.get(argSize);
        // no built-in symbol yet - compare the name
        if (!option.first().isSymbol() || !((ISymbol) option.first()).getSymbolName()
            .equalsIgnoreCase("KeyCollisionFunction")) {
          return F.NIL;
        }
        collision = option.second();
        argSize--;
      }
      if (argSize < 3 || argSize > 4 || !isListOfAssociations(ast.arg1())
          || !isListOfAssociations(ast.arg2())) {
        return F.NIL;
      }
      String type = "Inner";
      if (argSize == 4) {
        if (!ast.arg4().isString()) {
          return F.NIL;
        }
        type = ast.arg4().toString();
        if (!type.equals("Inner") && !type.equals("Left") && !type.equals("Right")
            && !type.equals("Outer")) {
          return F.NIL;
        }
      }
      IExpr spec = ast.arg3();
      IAST keysA;
      IAST keysB;
      if (spec.isRuleAST()) {
        keysA = unwrapKeys(spec.first());
        keysB = unwrapKeys(spec.second());
      } else {
        keysA = unwrapKeys(spec);
        keysB = keysA;
      }
      if (keysA.argSize() != keysB.argSize() || keysA.argSize() == 0) {
        return F.NIL;
      }
      IAST a = (IAST) ast.arg1();
      IAST b = (IAST) ast.arg2();
      final boolean left = type.equals("Left") || type.equals("Outer");
      final boolean right = type.equals("Right") || type.equals("Outer");
      // the keys of all rows of a and b, in the order they first appear
      java.util.LinkedHashSet<IExpr> aKeys = new java.util.LinkedHashSet<IExpr>();
      for (IExpr row : a) {
        for (IExpr key : ((IAssociation) row).keys()) {
          aKeys.add(key);
        }
      }
      java.util.LinkedHashSet<IExpr> bOtherKeys = new java.util.LinkedHashSet<IExpr>();
      for (IExpr row : b) {
        for (IExpr key : ((IAssociation) row).keys()) {
          if (!keysB.contains(key) || !keysA.contains(key)) {
            bOtherKeys.add(key);
          }
        }
      }
      boolean[] matchedB = new boolean[b.argSize() + 1];
      IASTAppendable result = F.ListAlloc();
      for (IExpr rowA : a) {
        IAssociation assocA = (IAssociation) rowA;
        IAST valuesA = joinValues(assocA, keysA);
        boolean matched = false;
        for (int j = 1; j < b.size(); j++) {
          IAssociation assocB = (IAssociation) b.get(j);
          if (hasKeys(assocA, keysA) && hasKeys(assocB, keysB)
              && valuesA.equals(joinValues(assocB, keysB))) {
            matched = true;
            matchedB[j] = true;
            result.append(merge(assocA, assocB, keysA, keysB, collision, engine));
          }
        }
        if (!matched && left) {
          IAssociation row = assocA.copy();
          for (IExpr key : bOtherKeys) {
            if (!row.isKey(key)) {
              row.appendRule(F.Rule(key, UNMATCHED));
            }
          }
          result.append(row);
        }
      }
      if (right) {
        for (int j = 1; j < b.size(); j++) {
          if (matchedB[j]) {
            continue;
          }
          IAssociation assocB = (IAssociation) b.get(j);
          IAssociation row = F.assoc();
          for (IExpr key : aKeys) {
            int k = keysA.indexOf(key);
            if (k > 0 && keysB.contains(key)) {
              row.appendRule(F.Rule(key, assocB.getValue(keysB.get(k))));
            } else {
              row.appendRule(F.Rule(key, UNMATCHED));
            }
          }
          for (IAST rule : rules(assocB)) {
            IExpr key = rule.first();
            if ((!keysB.contains(key) || !keysA.contains(key))
                && (!row.isKey(key) || UNMATCHED.equals(row.getValue(key)))) {
              row.appendRule(rule);
            }
          }
          result.append(row);
        }
      }
      return result;
    }

    private static final IExpr UNMATCHED = F.Missing(F.stringx("Unmatched"));

    private static boolean isListOfAssociations(IExpr expr) {
      return expr.isList() && ((IAST) expr).forAll(x -> x.isAssociation());
    }

    /** The join keys of a key, a list of keys or <code>Key(k)</code>. */
    private static IAST unwrapKeys(IExpr spec) {
      IAST list = spec.isList() ? (IAST) spec : F.list(spec);
      return list.map(k -> k.isAST(S.Key, 2) ? k.first() : k, 1);
    }

    /** A row without one of the join keys matches no other row. */
    private static boolean hasKeys(IAssociation assoc, IAST keys) {
      return keys.forAll(k -> assoc.isKey(k));
    }

    private static IAST joinValues(IAssociation assoc, IAST keys) {
      return keys.map(k -> assoc.getValue(k), 1);
    }

    private static java.util.List<IAST> rules(IAssociation assoc) {
      java.util.List<IAST> result = new java.util.ArrayList<IAST>();
      for (int i = 1; i < assoc.size(); i++) {
        result.add(assoc.getRule(i));
      }
      return result;
    }

    /**
     * The rules of a, then the rules of b which a hasn't; keys of both keep a's value. The
     * <code>KeyCollisionFunction</code> <code>Right</code> takes b's value instead,
     * <code>None</code> drops the key and a function renames the two keys. A join key of b which
     * has another name than the join key of a is kept.
     */
    private static IAssociation merge(IAssociation a, IAssociation b, IAST keysA, IAST keysB,
        IExpr collision, EvalEngine engine) {
      IAssociation result = F.assoc();
      java.util.List<IAST> appended = new java.util.ArrayList<IAST>();
      java.util.Map<IExpr, IExpr> renamedA = new java.util.HashMap<IExpr, IExpr>();
      java.util.Map<IExpr, IExpr> replacedA = new java.util.HashMap<IExpr, IExpr>();
      java.util.Set<IExpr> droppedA = new java.util.HashSet<IExpr>();
      for (IAST rule : rules(b)) {
        IExpr key = rule.first();
        if (keysB.contains(key) && keysA.contains(key)) {
          continue;
        }
        if (a.isKey(key)) {
          if (collision == S.Right) {
            replacedA.put(key, rule.second());
          } else if (collision == S.None) {
            droppedA.add(key);
          } else if (collision.isPresent() && collision != S.Left) {
            IExpr names = engine.evaluate(F.unaryAST1(collision, key));
            if (names.isList2()) {
              renamedA.put(key, names.first());
              appended.add(F.Rule(names.second(), rule.second()));
            }
          }
        } else {
          appended.add(rule);
        }
      }
      for (IAST rule : rules(a)) {
        IExpr key = rule.first();
        if (droppedA.contains(key)) {
          continue;
        }
        IExpr newKey = renamedA.get(key);
        IExpr newValue = replacedA.get(key);
        result.appendRule(newKey != null ? F.Rule(newKey, rule.second())
            : newValue != null ? F.Rule(key, newValue) : rule);
      }
      for (IAST rule : appended) {
        result.appendRule(rule);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_INFINITY;
    }
  }

  private static class AssociationMap extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        return associationMap(S.Rule, arg1, arg2, engine);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr associationMap(ISymbol symbol, IExpr arg1, IExpr arg2, EvalEngine engine) {
      if (arg2.isList()) {
        IAST list2 = (IAST) arg2;
        IAssociation result = F.assoc(); // list2.size());
        for (int i = 1; i < list2.size(); i++) {
          final IExpr function = engine.evaluate(F.unaryAST1(arg1, list2.get(i)));
          result.appendRule(F.binaryAST2(symbol, list2.get(i), function));
        }
        return result;
      }
      if (arg2.isAssociation()) {
        IAssociation list2 = (IAssociation) arg2;
        IASTAppendable result = F.ast(S.Association, list2.size());
        for (int i = 1; i < list2.size(); i++) {
          final IExpr function = engine.evaluate(F.unaryAST1(arg1, list2.getRule(i)));
          result.appendRule(function);
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>AssociationThread({k1,k2,...}, {v1,v2,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create an association with rules from the keys <code>{k1,k2,...}</code> and values <code>
   * {v1,v2,...}</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>AssociationThread({k1,k2,...} -&gt; {v1,v2,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create an association with rules from the keys <code>{k1,k2,...}</code> and values <code>
   * {v1,v2,...}</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; AssociationThread({&quot;U&quot;,&quot;V&quot;},{1,2})
   * &lt;|U-&gt;1,V-&gt;2|&gt;
   *
   * &gt;&gt; AssociationThread({&quot;U&quot;,&quot;V&quot;} :&gt; {1,2})
   * &lt;|U:&gt;1,V:&gt;2|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="AssociateTo.md">AssociateTo</a>, <a href="Association.md">Association</a>,
   * <a href="AssociationQ.md">AssociationQ</a>, <a href="AssociationMap.md">AssociationMap</a>,
   * <a href="Counts.md">Counts</a>, <a href="Lookup.md">Lookup</a>,
   * <a href="KeyExistsQ.md">KeyExistsQ</a>, <a href="Keys.md">Keys</a>,
   * <a href="KeySort.md">KeySort</a>, <a href="Values.md">Values</a>
   */
  private static class AssociationThread extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        return associationThread(S.Rule, arg1, arg2);
      }
      if (arg1.isRuleAST()) {
        IAST rule = (IAST) arg1;

        return associationThread((ISymbol) rule.head(), rule.arg1(), rule.arg2());
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr associationThread(ISymbol symbol, IExpr keys, IExpr values) {
      final IExpr arg1 = keys.isSparseArray() ? keys.normal(false) : keys;
      final IExpr arg2 = values.isSparseArray() ? values.normal(false) : values;
      if (arg1.isList() && arg2.isList()) {
        if (arg1.size() == arg2.size()) {
          final IAST list1 = (IAST) arg1;
          final IAST list2 = (IAST) arg2;
          final IASTAppendable listOfRules =
              F.mapRange(1, list1.size(), i -> F.binaryAST2(symbol, list1.get(i), list2.get(i)));
          return F.assoc(listOfRules);
        }
      } else if (arg1.isList() && !arg2.isList()) {
        // one value for every key
        final IAST list1 = (IAST) arg1;
        return F.assoc(F.mapRange(1, list1.size(), i -> F.binaryAST2(symbol, list1.get(i), arg2)));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Counts({elem1, elem2, elem3, ...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * count the number of each distinct element in the list <code>{elem1, elem2, elem3, ...}
   * </code> and return the result as an association <code>&lt;|elem1-&gt;counter1, ...|&gt;</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Counts({1,2,3,4,5,6,7,8,9,7,5,4,5,6,7,3,2,1,3,4,5,2,2,2,3,3,3,3,3})
   * &lt;|1-&gt;2,2-&gt;5,3-&gt;8,4-&gt;3,5-&gt;4,6-&gt;2,7-&gt;3,8-&gt;1,9-&gt;1|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Commonest.md">Commonest</a>, <a href="Tally.md">Tally</a>
   */
  private static class Counts extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset walks as rows, not as a structure - see IASTDataset#normalizeDataset
      IExpr arg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        Map<IExpr, MutableInt> histogram = MutableInt.createHistogram(list);
        IAssociation assoc = F.assoc();
        if (ast.isAST2()) {
          if (!ast.arg2().isList()) {
            // The argument `1` is not a list.
            return Errors.printMessage(ast.topHead(), "invl", F.list(ast.arg2()), engine);
          }
          // only the given keys are counted, in their given order
          for (IExpr key : (IAST) ast.arg2()) {
            MutableInt count = histogram.get(key);
            assoc.appendRule(F.Rule(key, F.ZZ(count == null ? 0 : count.value())));
          }
          return assoc;
        }
        for (Map.Entry<IExpr, MutableInt> elem : histogram.entrySet()) {
          assoc.appendRule(F.Rule(elem.getKey(), F.ZZ(elem.getValue().value())));
        }
        return assoc;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class KeyDrop extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        // a single rule is a list of one rule
        final IExpr first = ast.arg1().isRuleAST() ? F.list(ast.arg1()) : ast.arg1();
        if (first.isListOrAssociation()) {
          final IAST arg1 = (IAST) first;
          if (arg1.forAll(x -> x.isListOfRulesOrAssociation(true))) {
            return arg1.mapThread(ast, 1);
          }
          if (arg1.isListOfRulesOrAssociation(true) && !mixesAssociationsAndRules(arg1)) {
            IAST arg2 = ast.arg2().makeList();
            IAssociation assoc = F.NIL;
            if (arg1.isAssociation()) {
              assoc = (IAssociation) arg1;
            } else {
              assoc = F.assoc(arg1);
            }

            if (assoc.isPresent()) {
              return keyDrop(assoc, arg2);
            }
          }
        }
        // The argument `1` is not a valid Association or a list of rules.
        return Errors.printMessage(ast.topHead(), "invrl", F.List(ast.arg1()), engine);
      } catch (final ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final RuntimeException rex) {
        Errors.printMessage(ast.topHead(), rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class KeyExistsQ extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (arg1.isAssociation()) {
          return ((IAssociation) arg1).isKey(arg2) ? S.True : S.False;
        }
        if (arg1.isRuleAST()) {
          // a single rule is a one element list of rules
          return F.booleSymbol(arg2.equals(arg1.first()));
        }
        if (arg1.isListOfRules(true)) {
          IAST listOfRules = (IAST) arg1;
          for (int i = 1; i < listOfRules.size(); i++) {
            final IExpr rule = listOfRules.get(i);
            if (rule.isRuleAST()) {
              if (arg2.equals(rule.first())) {
                return S.True;
              }
            }
          }
        }
        return S.False;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the operator form KeyExistsQ(key)[assoc] tests the key in the association it's applied to
      return ARGS_1_2_1;
    }
  }

  private static class Key extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isKey()) {
        if (ast.isAST1() && ast.arg1().isAssociation()) {
          IExpr key = ast.head().first();
          IAssociation arg1 = (IAssociation) ast.arg1();
          IAST rule = arg1.getRule(key);
          if (rule.isPresent()) {
            return rule.second();
          }
          return F.Missing(F.stringx("KeyAbsent"), key);
        }
      }
      return F.NIL;
    }

    /** Key(k) names exactly one key; its operator form Key(k)[assoc] looks the key up. */
    private static final int[] ARGS_1_1_OPERATOR_FORM = new int[] {1, 1, 0};

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1_OPERATOR_FORM;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Keys(association)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return a list of keys of the <code>association</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Keys(&lt;|ahey-&gt;avalue, bkey-&gt;bvalue, ckey-&gt;cvalue|&gt;)
   * {ahey,bkey,ckey}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="AssociationQ.md">AssociationQ</a>,
   * <a href="Counts.md">Counts</a>, <a href="Lookup.md">Lookup</a>,
   * <a href="KeySort.md">KeySort</a>, <a href="Values.md">Values</a>
   */
  private static class Keys extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back, of the keys of each row - see IASTDataset#onDatasetRows.
      // This used to answer with the column names instead, once, as a bare list: the reference
      // gives Keys[dataset] as Dataset[{{"a","b"}, {"a","b"}, …}], one entry per row, which is
      // what Keys of the rows already produces. The old answer also leaked the storage on a
      // dataset whose rows are named, where the key column is called "".
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      if (TabularFunctions.columns(ast.arg1()) != null) {
        // the key columns of a table; a table has none
        return S.None;
      }
      return keysOrValues(ast, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>KeySelect(&lt;|key1-&gt;value1, ...|&gt;, head)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an association of the elements for which <code>head(keyi)</code> returns <code>True
   * </code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>KeySelect({key1-&gt;value1, ...}, head)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an association of the elements for which <code>head(keyi)</code> returns <code>True
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; r = {beta -&gt; 4, alpha -&gt; 2, x -&gt; 4, z -&gt; 2, w -&gt; 0.8};
   *
   * &gt;&gt; KeySelect(r, MatchQ(#,alpha|x)&amp;)
   * &lt;|alpha-&gt;2,x-&gt;4|&gt;
   * </code>
   * </pre>
   */
  private static final class KeySelect extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      int size = ast.size();
      if (size == 3) {
        IExpr arg1 = ast.arg1();
        if (arg1.isListOfRulesOrAssociation(false)) {
          IAST list = (IAST) arg1;
          IExpr predicateHead = ast.arg2();
          return keySelect(list, x -> engine.evalTrue(predicateHead, x));
        }
        // The argument `1` is not a valid Association or a list of rules.
        return Errors.printMessage(ast.topHead(), "invrl", F.list(arg1), engine);
      }
      return F.NIL;
    }

    private IAST keySelect(IAST assoc, Predicate<? super IExpr> predicate) {
      int[] items = new int[assoc.size()];
      int length = 0;
      for (int i = 1; i < assoc.size(); i++) {
        final IAST rule = (IAST) assoc.getRule(i);
        if (predicate.test(rule.first())) {
          items[length++] = i;
        }
      }
      if (length == assoc.argSize()) {
        return assoc;
      }
      IAssociation result = F.assoc();
      if (length > 0) {
        for (int i = 0; i < length; i++) {
          result.appendRule(assoc.getRule(items[i]));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * <code>KeySort(&lt;|key1-&gt;value1, ...|&gt;)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sort the <code>&lt;|key1-&gt;value1, ...|&gt;</code> entries by the <code>key</code> values.
   *
   * </blockquote>
   *
   * <pre>
   * <code>KeySort(&lt;|key1-&gt;value1, ...|&gt;, comparator)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sort the entries by the <code>comparator</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; KeySort(&lt;|2 -&gt; y, 3 -&gt; z, 1 -&gt; x|&gt;)
   * &lt;|1-&gt;x,2-&gt;y,3-&gt;z|&gt;
   *
   * &gt;&gt; KeySort(&lt;|2 -&gt; y, 3 -&gt; z, 1 -&gt; x|&gt;, Greater)
   * &lt;|3-&gt;z,2-&gt;y,1-&gt;x|&gt;
   * </code>
   * </pre>
   */
  private static class KeySort extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isASTOrAssociation()) {
        IAST arg1 = (IAST) ast.arg1();
        if (arg1.isAssociation()) {
          if (ast.isAST2()) {
            return ((IAssociation) arg1).keySort(new Predicates.IsBinaryFalse(ast.arg2()));
          }
          return ((IAssociation) arg1).keySort();
        }
      }
      if (ast.arg1().isDirectedInfinity() || ast.arg1().isNumber() || ast.arg1().isString()) {
        // The argument `1` is not a valid Association or a list of rules.
        return Errors.printMessage(S.KeySort, "invrl", F.List(ast.arg1()), engine);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>LetterCounts(string)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * count the number of each distinct character in the <code>string</code> and return the result as
   * an association <code>&lt;|char-&gt;counter1, ...|&gt;</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href=
   * "https://en.wikipedia.org/wiki/The_quick_brown_fox_jumps_over_the_lazy_dog">Wikipedia - The
   * quick brown fox jumps over the lazy dog</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; LetterCounts(&quot;The quick brown fox jumps over the lazy dog&quot;) // InputForm
   * &lt;|&quot;T&quot;-&gt;1,&quot; &quot;-&gt;8,&quot;a&quot;-&gt;1,&quot;b&quot;-&gt;1,&quot;c&quot;-&gt;1,&quot;d&quot;-&gt;1,&quot;e&quot;-&gt;3,&quot;f&quot;-&gt;1,&quot;g&quot;-&gt;1,&quot;h&quot;-&gt;2,&quot;i&quot;-&gt;1,&quot;j&quot;-&gt;1,
   * &quot;k&quot;-&gt;1,&quot;l&quot;-&gt;1,&quot;m&quot;-&gt;1,&quot;n&quot;-&gt;1,&quot;o&quot;-&gt;4,&quot;p&quot;-&gt;1,&quot;q&quot;-&gt;1,&quot;r&quot;-&gt;2,&quot;s&quot;-&gt;1,&quot;t&quot;-&gt;1,&quot;u&quot;-&gt;2,&quot;v&quot;-&gt;1,&quot;w&quot;-&gt;1,&quot;x&quot;-&gt;1,&quot;y&quot;-&gt;1,&quot;z&quot;-&gt;1|&gt;
   * </code>
   * </pre>
   */
  private static final class CharacterCounts extends AbstractFunctionOptionEvaluator {
    private final boolean lettersOnly;

    /**
     * @param lettersOnly count only letters, as <code>LetterCounts</code> does
     */
    CharacterCounts(boolean lettersOnly) {
      this.lettersOnly = lettersOnly;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = BioSequenceStrings.lettersOrSelf(ast.arg1());
      if (arg1.isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (!arg1.isString()) {
        return F.NIL;
      }
      int n = argSize >= 2 ? ast.arg2().toIntDefault() : 1;
      if (n < 1) {
        // Positive integer expected in position 2.
        return Errors.printMessage(ast.topHead(), "arg2", F.CEmptyList, engine);
      }
      // LetterCounts(s, n, {c1, c2, ...}) counts the characters c1, c2, ... as letters too
      Set<Integer> extraLetters = new HashSet<Integer>();
      if (argSize == 3) {
        if (!lettersOnly || !ast.arg3().isListOfStrings()) {
          return F.NIL;
        }
        for (IExpr c : (IAST) ast.arg3()) {
          c.toString().codePoints().forEach(extraLetters::add);
        }
      }
      String str = option[0].isTrue() ? arg1.toString().toLowerCase(Locale.ROOT) : arg1.toString();
      int[] characters = str.codePoints().toArray();
      Map<String, MutableInt> counts = new LinkedHashMap<>();
      int run = 0;
      for (int i = 0; i < characters.length; i++) {
        run = !lettersOnly || Character.isLetter(characters[i])
            || extraLetters.contains(characters[i]) ? run + 1 : 0;
        if (run >= n) {
          counts.compute(new String(characters, i - n + 1, n), //
              (k, v) -> (v == null) ? new MutableInt(1) : v.increment());
        }
      }
      List<Map.Entry<String, MutableInt>> entries = new ArrayList<>(counts.entrySet());
      if (n == 1) {
        // the most frequent ones first; the character seen last comes first in a tie
        Collections.reverse(entries);
        entries.sort((x, y) -> Integer.compare(y.getValue().value(), x.getValue().value()));
      }
      IAssociation assoc = F.assoc();
      for (Map.Entry<String, MutableInt> elem : entries) {
        assoc.appendRule(F.Rule(F.stringx(elem.getKey()), F.ZZ(elem.getValue().value())));
      }
      return assoc;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "arg2",
          F.stringx("Positive integer expected in position 2."));
      setOptions(newSymbol, S.IgnoreCase, S.False);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Lookup(association, key)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the value in the <code>association</code> which is associated with the <code>key
   * </code>. If no value is available return <code>Missing(&quot;KeyAbsent&quot;,key)</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Lookup(association, key, defaultValue)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the value in the <code>association</code> which is associated with the <code>key
   * </code>. If no value is available return <code>defaultValue</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Lookup(&lt;|a -&gt; 11, b -&gt; 17|&gt;, a)
   * 11
   *
   * &gt;&gt; Lookup(&lt;|a -&gt; 1, b -&gt; 2|&gt;, c)
   * Missing(KeyAbsent,c)
   *
   * &gt;&gt; Lookup(&lt;|a -&gt; 1, b -&gt; 2|&gt;, c, 42)
   * 42
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="AssociationQ.md">AssociationQ</a>,
   * <a href="Counts.md">Counts</a>, <a href="Keys.md">Keys</a>, <a href="KeySort.md">KeySort</a>,
   * <a href="Values.md">Values</a>
   */
  private static class Lookup extends AbstractEvaluator implements ICoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1.isDataset()) {
        // Lookup holds its arguments, so the dataset is only here once arg1 is evaluated - the
        // call still carries the unevaluated one, which is what onDatasetRows would look at
        return IASTDataset.restoreDataset(
            engine.evaluate(ast.setAtCopy(1, IASTDataset.normalizeDataset(arg1))));
      }
      if (arg1.isList()) {
        if (ast.size() > 2) {
          if (arg1.isListOfRules(true)) {
            IExpr key = engine.evaluate(ast.arg2());
            if (key.isList()) {
              return key.mapThread(ast, 2);
            }
            if (key.isKey()) {
              key = key.first();
            }
            IAST listOfRules = (IAST) arg1;
            for (int i = 1; i < listOfRules.size(); i++) {
              final IExpr rule = listOfRules.get(i);
              if (rule.isRuleAST()) {
                if (rule.first().equals(key)) {
                  return rule.second();
                }
              }
            }
            if (ast.isAST3()) {
              return engine.evaluate(ast.arg3());
            }
            return F.Missing(F.stringx("KeyAbsent"), key);
          }
        }
        return ((IAST) arg1).mapThread(ast, 1);
      } else if (arg1.isAssociation()) {
        if (ast.isAST2()) {
          IExpr key = engine.evaluate(ast.arg2());
          if (key.isList()) {
            return ((IAST) key).mapThread(ast, 2);
          }
          if (key.isKey()) {
            key = key.first();
          }

          return ((IAssociation) arg1).getValue(key);
        }
        if (ast.isAST3()) {
          IExpr key = engine.evaluate(ast.arg2());
          if (key.isList()) {
            return ((IAST) key).mapThread(ast, 2);
          }
          if (key.isKey()) {
            key = key.first();
          }
          final IExpr arg3 = ast.arg3();
          return ((IAssociation) arg1).getValue(key, () -> engine.evaluate(arg3));
        }
      } else {
        // The argument `1` is not a valid Association or list of rules.
        return Errors.printMessage(ast.topHead(), "invrl", F.List(), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
    }
  }

  private static class Merge extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        Map<IExpr, IASTAppendable> map = new LinkedHashMap<>();
        if (collectMergeRules((IAST) arg1, map, engine)) {
          IAssociation result = F.assoc();
          IExpr head = ast.arg2();
          for (Map.Entry<IExpr, IASTAppendable> entry : map.entrySet()) {
            result.appendRule(
                F.Rule(entry.getKey(), engine.evaluate(F.unaryAST1(head, entry.getValue()))));
          }
          return result;
        }
        return F.NIL;
      }
      // The argument `1` is not a valid list of Associations or rules or list of rules.
      return Errors.printMessage(S.Merge, "list1", F.list(arg1), engine);
    }

    private static boolean collectMergeRules(final IAST list, Map<IExpr, IASTAppendable> map,
        EvalEngine engine) {
      for (int i = 1; i < list.size(); i++) {
        IExpr temp = list.get(i);
        if (temp.isRuleAST()) {
          IAST rule = (IAST) temp;
          map.computeIfAbsent(rule.arg1(), k -> F.ListAlloc()).append(rule.arg2());
        } else if (temp.isAssociation()) {
          IAssociation assoc = (IAssociation) temp;
          for (int j = 1; j < assoc.size(); j++) {
            IAST rule = assoc.getRule(j);
            map.computeIfAbsent(rule.arg1(), k -> F.ListAlloc()).append(rule.arg2());
          }
        } else if (temp.isList()) {
          if (!collectMergeRules((IAST) temp, map, engine)) {
            return false;
          }
        } else {
          // The argument `1` is not a valid list of Associations or rules or list of rules.
          Errors.printMessage(S.Merge, "list1", F.list(temp), engine);
          return false;
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>Query(levelspec1, levelspec2, ...)[expr]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * apply the level specifications <code>levelspec1, levelspec2, ...</code> to the successive
   * levels of the association or list <code>expr</code>.
   *
   * </blockquote>
   *
   * <p>
   * A level specification either <i>descends</i> into the parts of the current level or is an
   * <i>operator</i> which is applied to the result of the deeper levels:
   *
   * <ul>
   * <li><code>All</code> - descend into all parts of the level and preserve the structure of the
   * level. The keys of an association are preserved.
   * <li><code>"key"</code>, <code>Key(key)</code>, <code>i</code>, <code>i;;j</code> or a list of
   * these part specifications - descend into these parts of the level.
   * <li>any other expression <code>f</code> - descend into the parts of the level with the
   * remaining level specifications and apply <code>f</code> to the result. Aggregating functions
   * like <code>Total</code> or <code>Mean</code> can be used here.
   * </ul>
   *
   * <p>
   * <code>Query()[expr]</code> returns <code>expr</code> unchanged.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Query(All, &quot;a&quot;)[{&lt;|&quot;a&quot; -&gt; 1, &quot;b&quot; -&gt; 2|&gt;, &lt;|&quot;a&quot; -&gt; 3, &quot;b&quot; -&gt; 4|&gt;}]
   * {1,3}
   *
   * &gt;&gt; Query(Total, &quot;a&quot;)[{&lt;|&quot;a&quot; -&gt; 1|&gt;, &lt;|&quot;a&quot; -&gt; 3|&gt;}]
   * 4
   *
   * &gt;&gt; Query(All, Total)[&lt;|&quot;x&quot; -&gt; {1, 2}, &quot;y&quot; -&gt; {3, 4}|&gt;]
   * &lt;|x-&gt;3,y-&gt;7|&gt;
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="Key.md">Key</a>,
   * <a href="Lookup.md">Lookup</a>, <a href="Part.md">Part</a>
   */
  private static class Query extends AbstractEvaluator {

    /**
     * The operators for which <code>MissingBehavior -&gt; Automatic</code> ignores what is not
     * there. The reference describes these as "statistical functions like <code>Mean</code>,
     * <code>Total</code>, etc."; everything else sees the level as it stands, so
     * <code>Query(Length)</code> still counts a missing element.
     */
    private static boolean ignoresMissing(IExpr operator) {
      return operator == S.Total || operator == S.Mean || operator == S.Median
          || operator == S.Min || operator == S.Max || operator == S.Variance
          || operator == S.StandardDeviation || operator == S.Quantile
          || operator == S.GeometricMean || operator == S.HarmonicMean;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.head().isAST(S.Query)) {
        // the operator form Query(levelspec1, levelspec2, ...)[expr]
        IAST levelSpecs = (IAST) ast.head();

        // MissingBehavior is an option of Query, not a level specification, so it comes off the
        // end before the specifications are read
        boolean ignoreMissing = true;
        int specCount = levelSpecs.argSize();
        while (specCount >= 1 && levelSpecs.get(specCount).isRuleAST()
            && levelSpecs.get(specCount).first() == S.MissingBehavior) {
          ignoreMissing = levelSpecs.get(specCount).second() != S.None;
          specCount--;
        }
        if (specCount < levelSpecs.argSize()) {
          levelSpecs = levelSpecs.copyUntil(specCount + 1);
        }

        IExpr arg1 = ast.arg1();
        if (arg1.isDataset()) {
          // Query[op1, op2, …][dataset] is dataset[op1, op2, …]. A dataset answers its own
          // queries - that is what the dataset[…] syntax is - and answers with a dataset, which
          // walking it as a plain expression here does not
          if (specCount == 0) {
            return arg1;
          }
          IASTAppendable datasetQuery = F.ast(arg1, specCount);
          datasetQuery.appendArgs(levelSpecs);
          return engine.evaluate(datasetQuery);
        }
        return query(levelSpecs, 1, arg1, ignoreMissing, engine);
      }
      return F.NIL;
    }

    /**
     * The collection without the values that are not there, which is what
     * <code>MissingBehavior -&gt; Automatic</code> asks of an aggregate. A collection with nothing
     * left has no value to give, and the reference answers
     * <code>Missing("Indeterminate")</code>.
     */
    private static IExpr withoutMissing(IExpr expr) {
      if (expr.isAssociation()) {
        IAssociation assoc = (IAssociation) expr;
        IAssociation result = F.assoc();
        for (int i = 1; i < assoc.size(); i++) {
          IAST rule = assoc.getRule(i);
          if (!isMissing(rule.second())) {
            result.appendRule(rule);
          }
        }
        return result.argSize() == 0 ? F.Missing(F.$str("Indeterminate")) : result;
      }
      if (expr.isList()) {
        IAST list = (IAST) expr;
        IASTAppendable result = F.ListAlloc(list.argSize());
        for (int i = 1; i < list.size(); i++) {
          if (!isMissing(list.get(i))) {
            result.append(list.get(i));
          }
        }
        return result.argSize() == 0 ? F.Missing(F.$str("Indeterminate")) : result;
      }
      return expr;
    }

    private static boolean isMissing(IExpr expr) {
      return expr.isAST(S.Missing) || expr == S.Missing;
    }

    /**
     * Apply the level specifications of a <code>Query(...)</code> operator, starting at
     * <code>position</code>, to <code>expr</code>.
     *
     * @param levelSpecs the <code>Query(...)</code> operator, whose arguments are the level
     *        specifications
     * @param position the position of the level specification which should be applied to
     *        <code>expr</code>
     * @param expr the current level of the queried expression
     * @param engine the evaluation engine
     * @return {@link F#NIL} if the query couldn't be applied
     */
    private static @AllowNIL IExpr query(IAST levelSpecs, int position, IExpr expr, boolean ignoreMissing,
        EvalEngine engine) {
      if (position >= levelSpecs.size()) {
        // no more level specifications - the current level is the result
        return expr;
      }
      final IExpr levelSpec = levelSpecs.get(position);
      if (levelSpec == S.All) {
        return queryLevel(levelSpecs, position + 1, expr, ignoreMissing, engine);
      }
      if (isPartSpecification(levelSpec)) {
        if (isMissing(expr)) {
          return expr;
        }
        if ((levelSpec.isString() || levelSpec.isKey()) && expr.argSize() > 0
            && expr.isListOfRules(true)) {
          return query(levelSpecs, position, engine.evaluate(F.unaryAST1(S.Association, expr)),
              ignoreMissing, engine);
        }
        if (!isApplicablePart(levelSpec, expr)) {
          return levelSpec.isList() ? F.NIL : F.Missing(F.$str("PartInvalid"), levelSpec);
        }
        final IAST partAST = F.Part(expr, levelSpec);
        IExpr part = engine.evalQuiet(partAST);
        if (part.equals(partAST)) {
          // the part doesn't exist
          return levelSpec.isInteger() ? F.Missing(F.$str("PartAbsent"), levelSpec) : F.NIL;
        }
        return query(levelSpecs, position + 1, part, ignoreMissing, engine);
      }
      // an operator - descend into the parts of this level first and apply the operator to the
      // result of the deeper levels
      IExpr result = expr;
      if (position + 1 < levelSpecs.size()) {
        result = queryLevel(levelSpecs, position + 1, expr, ignoreMissing, engine);
        if (result.isNIL()) {
          return F.NIL;
        }
      }
      if (levelSpec.isAssociation() || levelSpec.isList()) {
        // <|key1 -> op1, ...|> and {op1, ...} apply each operator to the same data
        IAST operators = (IAST) levelSpec;
        IASTAppendable values = operators.copyAppendable();
        for (int i = 1; i < operators.size(); i++) {
          IExpr operator = levelSpec.isAssociation() ? ((IAssociation) operators).getValue(i)
              : operators.get(i);
          IExpr value =
              query(F.unaryAST1(S.Query, operator), 1, result, ignoreMissing, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          if (levelSpec.isAssociation()) {
            ((IAssociation) values).setValue(i, value);
          } else {
            values.set(i, value);
          }
        }
        return values;
      }
      if (ignoreMissing && ignoresMissing(levelSpec)) {
        result = withoutMissing(result);
        if (isMissing(result)) {
          // nothing left to aggregate: the answer is that it is not there, rather than the
          // operator applied to a missing value
          return result;
        }
      }
      return engine.evaluate(F.unaryAST1(levelSpec, result));
    }

    /**
     * Apply the remaining level specifications to every part of <code>expr</code> and preserve the
     * structure of <code>expr</code>. The keys of an association are preserved.
     *
     * @param levelSpecs the <code>Query(...)</code> operator, whose arguments are the level
     *        specifications
     * @param position the position of the level specification for the parts of <code>expr</code>
     * @param expr the current level of the queried expression
     * @param engine the evaluation engine
     * @return {@link F#NIL} if <code>expr</code> has no parts to descend into
     */
    private static @AllowNIL IExpr queryLevel(IAST levelSpecs, int position, IExpr expr,
        boolean ignoreMissing, EvalEngine engine) {
      if (expr.isAssociation()) {
        IAssociation assoc = (IAssociation) expr;
        IAssociation result = assoc.copy();
        for (int i = 1; i < assoc.size(); i++) {
          IExpr value = query(levelSpecs, position, assoc.getValue(i), ignoreMissing, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.setValue(i, value);
        }
        return result;
      }
      if (expr.isList()) {
        IAST list = (IAST) expr;
        IASTAppendable result = list.copyAppendable();
        for (int i = 1; i < list.size(); i++) {
          IExpr value = query(levelSpecs, position, list.get(i), ignoreMissing, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.set(i, value);
        }
        return result;
      }
      // there are no parts to descend into
      return F.NIL;
    }

    /**
     * Test if the level specification descends into the parts of the current level: an association
     * key given as a string or a <code>Key(...)</code> expression, an integer index, a
     * <code>Span</code> or a list of these part specifications.
     *
     * @param levelSpec
     * @return <code>false</code> if the level specification is an operator which should be applied
     *         to the result of the deeper levels
     */
    private static boolean isPartSpecification(IExpr levelSpec) {
      if (levelSpec.isString() || levelSpec.isInteger() || levelSpec.isKey()
          || levelSpec.isAST(S.Span)) {
        return true;
      }
      if (levelSpec.isList()) {
        return ((IAST) levelSpec)
            .forAll(x -> x.isString() || x.isInteger() || x.isKey() || x.isAST(S.Span));
      }
      return false;
    }

    /**
     * Test if the part specification can be applied to the current level at all. An association key
     * can only be extracted from an association.
     *
     * @param levelSpec a part specification
     * @param expr the current level of the queried expression
     * @return <code>false</code> if the part can't be extracted from <code>expr</code>
     */
    private static boolean isApplicablePart(IExpr levelSpec, IExpr expr) {
      if (!expr.isASTOrAssociation()) {
        return false;
      }
      if (levelSpec.isList()) {
        return ((IAST) levelSpec).forAll(x -> isApplicablePart(x, expr));
      }
      return (levelSpec.isString() || levelSpec.isKey()) ? expr.isAssociation() : true;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static class Structure extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isDataset()) {
        return ((IASTDataset) arg1).structure();
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>KeyTake(&lt;|key1-&gt;value1, ...|&gt;, {k1, k2,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an association of the rules for which the <code>k1, k2,...</code> are keys in the
   * association.
   *
   * </blockquote>
   *
   * <pre>
   * <code>KeySelect({key1-&gt;value1, ...}, {k1, k2,...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns an association of the rules for which the <code>k1, k2,...</code> are keys in the
   * association.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; r = {beta -&gt; 4, alpha -&gt; 2, x -&gt; 4, z -&gt; 2, w -&gt; 0.8};
   *
   * &gt;&gt; KeyTake(r, {alpha,x})
   * &lt;|alpha-&gt;2,x-&gt;4|&gt;
   * </code>
   * </pre>
   */
  private static final class KeyTake extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        // a single rule is a list of one rule
        final IExpr first = ast.arg1().isRuleAST() ? F.list(ast.arg1()) : ast.arg1();
        if (!(first.isListOfRulesOrAssociation(true) || first.isListOfLists())
            || mixesAssociationsAndRules((IAST) first)) {
          // The argument `1` is not a valid Association or a list of rules.
          return Errors.printMessage(ast.topHead(), "invrl", F.List(ast.arg1()), engine);
        }
        final IAST arg1 = (IAST) first;
        if (arg1.forAll(x -> x.isListOfRulesOrAssociation(true))) {
          return arg1.mapThread(ast, 1);
        }
        return keyTake(arg1, ast.arg2().makeList());
      } catch (final ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final RuntimeException rex) {
        Errors.printMessage(ast.topHead(), rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }

    private static IAST keyTake(final IAST expr, final IAST list) {
      final int size = list.size();
      // final IASTAppendable assoc = F.assoc(expr);
      final IASTAppendable resultAssoc = F.assoc(); // 10 > size ? size : 10);
      for (int i = 1; i < size; i++) {
        final IExpr rule = expr.getRule(list.get(i));
        if (rule.isPresent()) {
          // a repeated key moves to the end, as in Append: KeyTake(<|a->1,b->2,c->3|>,{c,a,c}) is
          // <|a->1,c->3|>
          ((IAssociation) resultAssoc).removeRule(rule.first());
          resultAssoc.appendRule(rule);
        }
      }
      return resultAssoc;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class KeyValueMap extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return keyValueMap(ast.arg1(), engine.evaluate(ast.arg2()), engine);
    }

    private static @AllowNIL IExpr keyValueMap(IExpr f, IExpr arg2, EvalEngine engine) {
      if (arg2.isAssociation()) {
        IAssociation assoc = (IAssociation) arg2;
        IASTAppendable result = F.ListAlloc(assoc.argSize());
        for (int i = 1; i < assoc.size(); i++) {
          IAST rule = assoc.getRule(i);
          result.append(F.binaryAST2(f, rule.arg1(), rule.arg2()));
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_2;
    }
  }
  private static class Summary extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isDataset()) {
        return ((IASTDataset) arg1).summary();
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>Values(association)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return a list of values of the <code>association</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Values(&lt;|ahey-&gt;avalue, bkey-&gt;bvalue, ckey-&gt;cvalue|&gt;)
   * {avalue,bvalue,cvalue}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Association.md">Association</a>, <a href="AssociationQ.md">AssociationQ</a>,
   * <a href="Counts.md">Counts</a>, <a href="Keys.md">Keys</a>, <a href="KeySort.md">KeySort</a>,
   * <a href="Lookup.md">Lookup</a>
   */
  private static class Values extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a Dataset gives a Dataset back - see IASTDataset#onDatasetRows. The values were already
      // the right ones; they were simply handed back as a bare list
      IExpr onRows = IASTDataset.onDatasetRows(ast, engine);
      if (onRows.isPresent()) {
        return onRows;
      }
      return keysOrValues(ast, false);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

  }

  /**
   * Convert the given expression into an {@link IAssociation}, if it is an association or a list of
   * rules <code>{x0-&gt;y0, x1-&gt;y1, ... }</code>.
   *
   * @param expr
   * @return <code>null</code> if the expression is neither an association nor a list of rules
   */
  public static IAssociation toAssociation(final IExpr expr) {
    if (expr.isAssociation()) {
      return (IAssociation) expr;
    }
    if (expr.isListOfRules(false)) {
      return F.assoc((IAST) expr);
    }
    return null;
  }

  /**
   * Convert every element of the list <code>arg</code> into an {@link IAssociation} with
   * {@link #toAssociation(IExpr)}.
   *
   * @param arg
   * @return <code>null</code> if <code>arg</code> is not a list or an element is neither an
   *         association nor a list of rules
   */
  public static IAssociation[] toAssociations(final IExpr arg) {
    return arg.isList() ? toAssociations((IAST) arg) : null;
  }

  /**
   * The associations of the list <code>ast.arg1()</code> like {@link #toAssociations(IExpr)}. For
   * an element which is neither an association, a rule nor a list of rules print the message
   * <code>invas</code>.
   *
   * @return <code>null</code> if the first argument isn't a list of associations
   */
  public static IAssociation[] toAssociations(final IAST ast, EvalEngine engine) {
    IAssociation[] associations = toAssociations(ast.arg1());
    if (associations == null && ast.arg1().isList()) {
      for (IExpr element : (IAST) ast.arg1()) {
        if (!element.isRuleAST() && toAssociation(element) == null) {
          // The argument `1` is not a valid Association or rule.
          Errors.printMessage(ast.topHead(), "invas", F.list(element), engine);
          break;
        }
      }
    }
    return associations;
  }

  /**
   * Convert every element of <code>list</code> into an {@link IAssociation} with
   * {@link #toAssociation(IExpr)}.
   *
   * @param list
   * @return <code>null</code> if an element is neither an association, a rule nor a list of rules
   */
  public static IAssociation[] toAssociations(final IAST list) {
    IAssociation[] associations = new IAssociation[list.argSize()];
    for (int i = 1; i <= list.argSize(); i++) {
      IExpr element = list.get(i);
      // a single rule is an association with one key
      IAssociation assoc =
          element.isRuleAST() ? F.assoc(F.list(element)) : toAssociation(element);
      if (assoc == null) {
        return null;
      }
      associations[i - 1] = assoc;
    }
    return associations;
  }

  /**
   * <code>true</code> for a list which mixes associations with rules, such as
   * <code>{&lt;|a-&gt;1|&gt;, b-&gt;2}</code>: neither one association nor a list of them.
   */
  private static boolean mixesAssociationsAndRules(final IAST list) {
    return list.isList() && list.exists(x -> x.isAssociation())
        && list.exists(x -> x.isRuleAST());
  }

  /**
   * The association without the keys of <code>list2</code>. A key <code>Key(k)</code> is the key
   * <code>k</code>, which names a key that is itself a list: <code>Key({1, 2})</code>.
   */
  private static IAST keyDrop(final IAssociation list1, final IAST list2) {
    IAssociation assoc = list1;
    final IAssociation result = assoc.copyAppendable();
    final int size = list2.size();
    boolean evaled = false;
    for (int i = 1; i < size; i++) {
      final IExpr key = list2.get(i).isAST(S.Key, 2) ? list2.get(i).first() : list2.get(i);
      final IExpr rule = result.removeRule(key);
      if (rule.isPresent()) {
        evaled = true;
      }
    }
    return evaled ? result : assoc;
  }


  /**
   * If <code>head.isPresent()</code> map the <code>head</code> on each argument of list. Otherwise
   * return <code>list</code>.
   *
   * @param list
   * @param head
   * @return
   */
  /**
   * The common part of <code>Keys</code> and <code>Values</code> after the dataset case: the keys
   * (or values) of an association, a rule or a list of rules, threaded over other lists.
   *
   * @param ast <code>Keys(expr)</code>, <code>Keys(expr, head)</code> or the <code>Values</code>
   *        variants
   * @param keys <code>true</code> for the keys, <code>false</code> for the values
   * @return {@link F#NIL} if the first argument has no keys or values
   */
  private static @AllowNIL IExpr keysOrValues(final IAST ast, boolean keys) {
    IExpr arg1 = ast.arg1();
    final IExpr head = ast.isAST2() ? ast.arg2() : F.NIL;
    if (arg1.isAssociation()) {
      IASTMutable list = keys ? ((IAssociation) arg1).keys() : ((IAssociation) arg1).values();
      return mapHeadIfPresent(list, head);
    } else if (arg1.isRuleAST()) {
      IExpr part = keys ? arg1.first() : arg1.second();
      if (head.isPresent()) {
        return F.unaryAST1(head, part);
      }
      return part;
    } else if (arg1.isList()) {
      if (arg1.isListOfRules(true)) {
        IAST listOfRules = (IAST) arg1;
        IASTAppendable list = F.ast(S.List, listOfRules.argSize());
        for (int i = 1; i < listOfRules.size(); i++) {
          final IExpr rule = listOfRules.get(i);
          if (rule.isRuleAST()) {
            list.append(keys ? rule.first() : rule.second());
          } else if (rule.isEmptyList()) {
            list.append(rule);
          } else {
            // The argument `1` is not a vaild Association or list of rules.
            throw new ArgumentTypeException("invrl", F.list(rule));
          }
        }
        return mapHeadIfPresent(list, head);
      }

      // thread over Lists in first argument
      return arg1.mapThread(ast.setAtCopy(1, F.Slot1), 1);
    }
    return F.NIL;
  }

  private static IExpr mapHeadIfPresent(IASTMutable list, final IExpr head) {
    if (head.isPresent()) {
      return list.mapThread(x -> F.unaryAST1(head, x));
    }
    return list;
  }

  public static void initialize() {
    Initializer.init();
  }

  private AssociationFunctions() {}
}
