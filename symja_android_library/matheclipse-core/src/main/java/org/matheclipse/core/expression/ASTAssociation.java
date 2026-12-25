package org.matheclipse.core.expression;

import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.organicdesign.fp.collections.ImMap;
import org.organicdesign.fp.collections.MutMap;
import org.organicdesign.fp.collections.PersistentHashMap;
import org.organicdesign.fp.collections.RrbTree;
import org.organicdesign.fp.collections.UnmodIterator;
import org.organicdesign.fp.collections.UnmodListIterator;
import org.organicdesign.fp.collections.UnmodMap.UnEntry;

public final class ASTAssociation extends ASTRRBTree implements IAssociation {

  /**
   * Map the <code>IExpr()</code> keys to the index of the values in this AST, or <code>null</code>
   * if the index has to be built from the rules. Read it through {@link #keyMap()}.
   * <p>
   * The map is persistent, so that a copy shares it: a change makes a new map, which has most of
   * its nodes in common with the old one. Assigning a new key to a copy costs the same whatever the
   * number of keys is, and so does a loop of <code>s(k)=v</code> for each step.
   * <p>
   * Volatile, because a missing index is built by whichever thread asks first.
   */
  private transient volatile ImMap<IExpr, Integer> keyToIndexMap;

  /** Public no-arg constructor needed for serialization. */
  public ASTAssociation() {
    super(10, false);
    append(S.Association);
    keyToIndexMap = PersistentHashMap.empty();
  }

  public ASTAssociation(int capacity) {
    super(capacity, false);
    append(S.Association);
    keyToIndexMap = PersistentHashMap.empty();
  }

  /**
   * Create an association from a list of rules.
   *
   * @param listOfRules
   */
  /* package private */ ASTAssociation(IAST listOfRules) {
    super(listOfRules.size(), false);
    append(S.Association);
    keyToIndexMap = PersistentHashMap.empty();

    appendRules(listOfRules);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr accept(IVisitor visitor) {
    return visitor.visit(this);
  }

  /**
   * {@inheritDoc}
   *
   * <p>
   * Two associations compare by their rules, in order. The inherited comparison cannot do it: it
   * reaches the element by element branch only for something that answers <code>true</code> to
   * {@link #isAST()}, and an association answers <code>false</code> - so every pair of associations
   * fell through to comparing hierarchies, which is {@link IExpr#ASTID} for all of them and
   * therefore always <code>0</code>. Everything ordering by the canonical order then saw each
   * association as equal to every other: <code>Union</code> of three distinct rows gave one row,
   * and <code>Sort</code> left them where they lay.
   *
   * <p>
   * The rules are compared in their order: a delayed rule comes first, then the keys decide, then
   * the values; an association which is the beginning of another one comes first. Associations
   * follow the numbers and precede the strings, and with them everything after the strings.
   */
  @Override
  public int compareTo(final IExpr rhsExpr) {
    if (rhsExpr.isAssociation()) {
      IAssociation rhs = (IAssociation) rhsExpr;
      final int lhsSize = size();
      final int rhsSize = rhs.size();
      final int minSize = Math.min(lhsSize, rhsSize);
      for (int i = 1; i < minSize; i++) {
        final IAST lhsRule = getRule(i);
        final IAST rhsRule = rhs.getRule(i);
        if (lhsRule.isRuleDelayed() != rhsRule.isRuleDelayed()) {
          return lhsRule.isRuleDelayed() ? -1 : 1;
        }
        int cp = lhsRule.first().compareTo(rhsRule.first());
        if (cp != 0) {
          return cp;
        }
        cp = lhsRule.second().compareTo(rhsRule.second());
        if (cp != 0) {
          return cp;
        }
      }
      return Integer.compare(lhsSize, rhsSize);
    }
    if (rhsExpr.isNumber()) {
      return 1;
    }
    // the empty string is the first of all strings
    return F.CEmptyString.compareTo(rhsExpr) > 0 ? 1 : -1;
  }

  /**
   * Append a rule whose key may be in this association already. {@link #appendRule(IExpr)} replaces
   * the value of such a key.
   */
  @Override
  public boolean append(IExpr expr) throws ArgumentTypeException {
    if (expr.isRuleAST() || size() == 0) {
      keyToIndexMap = null;
      return super.append(expr);
    }
    // The argument `1` is not a rule or a list of rules.
    throw new ArgumentTypeException("invdt2", F.list(expr));
  }

  /**
   * Adds the specified rule at the end of this association.Existing duplicate rule keys will be
   * replaced by the new rule.
   *
   * @param rule the rule to add at the end of this association
   */
  @Override
  public final void appendRule(IExpr rule) {
    if (rule.isRuleAST()) {
      final int index = size();
      final int value = getRulePosition(rule.first());
      if (value == 0) {
        appendNewKey(rule, index);
      } else {
        set(value, rule);
      }
    } else if (rule.isEmptyList()) {
      // ignore empty list entries
    } else {
      throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
    }
  }

  /** Append a rule whose key isn't in this association at the position <code>index</code>. */
  private void appendNewKey(IExpr rule, int index) {
    final ImMap<IExpr, Integer> map = keyMap();
    super.append(rule);
    keyToIndexMap = map.assoc(rule.first(), index);
  }

  private static final int appendRule(ASTAssociation assoc, int index, IAST rule) {
    if (rule.isRuleAST()) {
      int indexValue = assoc.getRulePosition(rule.first());
      if (indexValue == 0) {
        assoc.appendRule(rule);
      } else {
        assoc.set(indexValue, rule);
      }
      return index;
    }
    throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
  }

  /**
   * The index from the keys to the positions of their rules. It is built from the rules, if a
   * method which changed them in an arbitrary way has dropped it.
   * <p>
   * A method which changes the rules and then corrects the index has to call this <b>before</b>
   * the change: an index built afterwards is already the corrected one. A method which doesn't
   * correct the index has to set it to <code>null</code>.
   */
  private ImMap<IExpr, Integer> keyMap() {
    ImMap<IExpr, Integer> map = keyToIndexMap;
    if (map == null) {
      MutMap<IExpr, Integer> mutable = PersistentHashMap.emptyMutable();
      final int size = size();
      for (int i = 1; i < size; i++) {
        mutable = mutable.assoc(super.get(i).first(), i);
      }
      map = mutable.immutable();
      keyToIndexMap = map;
    }
    return map;
  }

  /**
   * Get the value-index from the internal map for the <code>key</code>
   * 
   * @param key
   * @return <code>0</code> if no value-index was found for the key
   */
  @Override
  public int getRulePosition(IExpr key) {
    Integer value = keyMap().get(key);
    return (value == null) ? 0 : value;
  }

  @Override
  public void appendRules(IAST listOfRules) {
    appendRules(listOfRules, 1, listOfRules.size());
  }

  @Override
  public void appendRules(IAST listOfRules, int startPosition, int endPosition) {
    appendRules(size(), listOfRules, startPosition, endPosition);
  }

  private void appendRules(int index, IAST listOfRules, int startPosition, int endPosition) {
    if (listOfRules.isRuleAST()) {
      appendRule(this, index, listOfRules);
    } else {
      for (int i = startPosition; i < endPosition; i++) {
        IExpr rule = listOfRules.getRule(i);
        if (rule.isAssociation()) {
          ASTAssociation assoc = (ASTAssociation) rule;
          for (int j = 1; j < assoc.size(); j++) {
            index = appendRule(this, index, assoc.getRule(j));
          }
        } else if (rule.isRuleAST()) {
          index = appendRule(this, index, (IAST) rule);
        } else if (rule.isList()) {
          IAST list = (IAST) rule;
          appendRules(index, list, 1, list.size());
        } else {
          throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
        }
      }
    }
  }

  @Override
  public IASTAppendable apply(final IExpr head) {
    IASTAppendable result = F.ast(head, argSize());
    for (int i = 1; i < size(); i++) {
      result.append(get(i));
    }
    return result;
  }

  @Override
  public IExpr arg1() {
    return get(1);
  }

  @Override
  public IExpr arg2() {
    return get(2);
  }

  @Override
  public IExpr arg3() {
    return get(3);
  }

  @Override
  public IExpr arg4() {
    return get(4);
  }

  @Override
  public IExpr arg5() {
    return get(5);
  }

  @Override
  public IExpr arg6() {
    return get(6);
  }

  @Override
  public ASTAssociation clone() {
    // the key index is shared like in copy()
    return (ASTAssociation) super.clone();
  }

  @Override
  public ASTAssociation copy() {
    ASTAssociation ast = new ASTAssociation();
    ast.rrbTree = shallowCopy(rrbTree);
    ast.hashValue = 0;
    // persistent, a change of one of the two associations makes a new index for that one
    ast.keyToIndexMap = keyToIndexMap;
    // the same rules evaluate to the same: a copy of a fixed point of the evaluation is one, until
    // it is changed. The stamp says if the variables are valid, so it is read first
    final long stamp = fEvalEpoch;
    ast.setStampedVariables(getStampedVariables());
    ast.fEvalEpoch = stamp;
    return ast;
  }

  @Override
  public IAssociation copyAppendable() {
    return copy();
  }

  @Override
  public IAssociation copyAppendable(int additionalCapacity) {
    return copy();
  }

  @Override
  public IASTAppendable copyAST() {
    return F.mapRange(S.Association, 1, size(), i -> getValue(i));
  }

  /** {@inheritDoc} */
  @Override
  public IAssociation copyHead() {
    return new ASTAssociation(size());
  }

  /** {@inheritDoc} */
  @Override
  public IAssociation copyHead(final int intialCapacity) {
    return new ASTAssociation(intialCapacity);
  }

  /** {@inheritDoc} */
  @Override
  public IAssociation copyUntil(int index) {
    return copyUntil(index, index);
  }

  /** {@inheritDoc} */
  @Override
  public final IAssociation copyUntil(final int intialCapacity, int index) {
    ASTAssociation result = new ASTAssociation();
    result.appendRules(this.normal(false), 1, index);
    return result;
  }

  /**
   * Two associations are equal if they have the same keys in the same order and equal values:
   * <code>&lt;|a-&gt;1,b-&gt;2|&gt; == &lt;|b-&gt;2,a-&gt;1|&gt;</code> is <code>False</code>.
   */
  @Override
  public IExpr.COMPARE_TERNARY equalTernary(IExpr that, EvalEngine engine) {
    if (that.isAssociation()) {
      final IAssociation other = (IAssociation) that;
      if (size() != other.size()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      IExpr.COMPARE_TERNARY result = IExpr.COMPARE_TERNARY.TRUE;
      for (int i = 1; i < size(); i++) {
        final IAST rule = getRule(i);
        final IAST otherRule = other.getRule(i);
        if (!rule.first().equals(otherRule.first())) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
        result = result.and(rule.second().equalTernary(otherRule.second(), engine));
        if (result == IExpr.COMPARE_TERNARY.FALSE) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
      }
      return result;
    }
    return super.equalTernary(that, engine);
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof ASTAssociation) {
      final ASTAssociation assoc = (ASTAssociation) obj;
      final RrbTree<IExpr> imList = assoc.rrbTree;
      final int size = rrbTree.size();
      if (imList.size() == size) {
        for (int i = 0; i < size; i++) {
          if (!rrbTree.get(i).equals(imList.get(i))) {
            return false;
          }
        }
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(EvalEngine engine) {
    // if (hasNoFlag(Flag.BUILT_IN_EVALED)) {
    IAssociation result = F.NIL;
    for (int i = 1; i < size(); i++) {
      IExpr arg = getRule(i);
      if (arg.isRule()) {
        // for Rules eval rhs / for RuleDelayed don't
        IExpr temp = engine.evaluateNIL(arg.second());
        if (temp.isPresent()) {
          if (result.isNIL()) {
            result = copy();
          }
          result.set(i, getRule(i).setAtCopy(2, temp));
        }
      }
      // }
      if (result.isPresent()) {
        // result.builtinEvaled();
        return result;
      }
      // builtinEvaled();
    }
    return F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public IAST filter(IASTAppendable filterAST, Predicate<? super IExpr> predicate) {
    if (filterAST instanceof ASTAssociation) {
      for (int i = 1; i < size(); i++) {
        if (predicate.test(getValue(i))) {
          ((ASTAssociation) filterAST).appendRule(getRule(i));
        }
      }
      return filterAST;
    }
    return super.filter(filterAST, predicate);
  }

  /** {@inheritDoc} */
  @Override
  public IAST filter(IASTAppendable filterAST, Predicate<? super IExpr> predicate, int maxMatches) {
    if (filterAST instanceof ASTAssociation) {
      int[] count = new int[1];
      if (count[0] >= maxMatches) {
        return filterAST;
      }
      for (int i = 1; i < size(); i++) {
        if (predicate.test(getValue(i))) {
          if (++count[0] == maxMatches) {
            ((ASTAssociation) filterAST).appendRule(getRule(i));
            break;
          }
          ((ASTAssociation) filterAST).appendRule(getRule(i));
        }
      }
      return filterAST;
    }
    return super.filter(filterAST, predicate, maxMatches);
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(Consumer<? super IExpr> action, int startOffset) {
    for (int i = startOffset; i < size(); i++) {
      action.accept(getValue(i));
    }
  }

  /** {@inheritDoc} */
  @Override
  public void forEachRule(Consumer<? super IExpr> action, int startOffset) {
    for (int i = startOffset; i < size(); i++) {
      if (i == 0) {
        action.accept(getValue(i));
      } else {
        action.accept(getRule(i));
      }
    }
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(int startOffset, int endOffset, Consumer<? super IExpr> action) {
    for (int i = startOffset; i < endOffset; i++) {
      action.accept(getValue(i));
    }
  }

  /** {@inheritDoc} */
  @Override
  public void forEach(int startOffset, int endOffset, ObjIntConsumer<? super IExpr> action) {
    for (int i = startOffset; i < endOffset; i++) {
      action.accept(getValue(i), i);
    }
  }

  @Override
  public String fullFormString() {
    return normal(S.Association).fullFormString();
  }

  @Override
  public IExpr get(int position) {
    if (position == 0) {
      return head();
    }
    return super.get(position).second();
  }

  /**
   * {@inheritDoc}
   * <p>
   * The underlying RRB tree stores <code>Rule(key, value)</code> expressions, while
   * {@link #get(int)} returns the value of a rule. The arguments of an association therefore never
   * have a uniform type.
   */
  @Override
  int uniformTypeFlags() {
    return UniformFlags.NONE;
  }

  @Override
  public IAST getItems(int[] items, int length, int offset) {
    ASTAssociation assoc = new ASTAssociation();
    if (length > 0) {
      for (int i = 0; i < length; i++) {
        assoc.appendRule(getRule(items[i] + offset));
      }
    }
    return assoc;
  }

  @Override
  public IExpr getKey(int position) {
    IExpr temp = getRule(position).first();
    if (temp.isPresent()) {
      return F.Key(temp);
    }
    return F.C0;
  }

  @Override
  public IAST getRule(String key) {
    int index = getRulePosition(F.$str(key));
    if (index > 0) {
      return getRule(index);
    }
    return F.NIL;
  }

  @Override
  public IAST getRule(IExpr key) {
    int index = getRulePosition(key);
    if (index > 0) {
      return getRule(index);
    }
    return F.NIL;
  }

  @Override
  public IAST getRule(int position) {
    IExpr temp = super.get(position);
    if (temp != null && temp.isRuleAST()) {
      return (IAST) temp;
    }
    return F.NIL;
  }

  @Override
  public IExpr getValue(IExpr key) {
    return getValue(key, () -> F.Missing(F.stringx("KeyAbsent"), key));
  }

  @Override
  public IExpr getValue(IExpr key, Supplier<IExpr> defaultValue) {
    int index = getRulePosition(key);
    if (index == 0) {
      return defaultValue.get(); // F.Missing(F.stringx("KeyAbsent"), key);
    }
    return getValue(index);
  }

  @Override
  public IExpr getValue(int position) {
    if (position == 0) {
      return super.get(position);
    }
    return super.get(position).second();
  }

  @Override
  public int hashCode() {
    return super.hashCode() * 19;
  }

  /** {@inheritDoc} */
  @Override
  public int indexOf(final IExpr expr) {
    for (int i = 1; i < size(); i++) {
      if (expr.equals(get(i))) {
        return i;
      }
    }
    return -1;
  }

  /** {@inheritDoc} */
  @Override
  public final int indexOf(Predicate<? super IExpr> predicate, int fromIndex) {
    for (int i = 1; i < size(); i++) {
      if (predicate.test(get(i))) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Test if this AST is an association <code>&lt;|a-&gt;b, c-&gt;d|&gt;</code>(i.e. type <code>
   * AssociationAST</code>)
   *
   * @return <code>true</code>
   */
  @Override
  public boolean isAssociation() {
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public ISymbol listableContainerHead() {
    return S.Association;
  }

  @Override
  public boolean isAST() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST(final IExpr header) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST(final IExpr header, final int length) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST(final IBuiltInSymbol header) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST(final IBuiltInSymbol header, final int length) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST(IExpr header, int length, IExpr... args) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isAST(IExpr head, int minLength, int maxLength) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isAST(final String symbol) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isAST(final String symbol, final int length) {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST0() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST1() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST2() {
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isAST3() {
    return false;
  }

  @Override
  public boolean isAtom() {
    return true;
  }

  @Override
  public boolean isKey(IExpr key) {
    return keyMap().containsKey(key);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isListOrAssociation() {
    return true;
  }

  @Override
  public boolean isMember(IExpr pattern, boolean heads, IVisitorBoolean visitor) {
    if (visitor != null) {
      return super.isMember(pattern, heads, visitor);
    }
    Predicate<IExpr> predicate;
    if (pattern.isSymbol() || pattern.isNumber() || pattern.isString()) {
      predicate = x -> x.equals(pattern);
    } else {
      predicate = new PatternMatcher(pattern);
    }
    return existsValue(predicate, heads ? 0 : 1);
  }

  @Override
  public boolean existsValue(Predicate<? super IExpr> predicate, int startOffset) {
    final int size = size();
    if (startOffset == 0) {
      if (predicate.test(head())) {
        return true;
      }
      startOffset++;
    }
    UnmodListIterator<IExpr> iter = rrbTree.listIterator(startOffset);
    for (int i = startOffset; i < size; i++) {
      IExpr rule = iter.next();
      if (predicate.test(rule.second())) {
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public int[] isAssociationMatrix() {
    return matrixDimensions(true);
  }

  /** {@inheritDoc} */
  @Override
  public int isAssociationVector() {
    final int length = argSize();
    if (length > 0) {
      if (arg1().isList()) {
        return -1;
      }
      for (int i = 2; i < size(); i++) {
        if (get(i).isList()) {
          // row is a list
          return -1;
        }
      }
    }
    return length;
  }

  @Override
  public ArrayList<String> keyNames() {
    ArrayList<String> list = new ArrayList<String>();
    UnmodIterator<UnEntry<IExpr, Integer>> iterator = keyMap().iterator();
    while (iterator.hasNext()) {
      UnEntry<IExpr, Integer> element = iterator.next();
      list.add(element.getKey().toString());
    }
    return list;
  }

  @Override
  public IASTMutable keys() {
    return keys(S.List);
  }

  protected IASTMutable keys(IBuiltInSymbol symbol) {
    IASTMutable list = F.astMutable(symbol, argSize());

    UnmodIterator<UnEntry<IExpr, Integer>> iterator = keyMap().iterator();
    while (iterator.hasNext()) {
      UnEntry<IExpr, Integer> element = iterator.next();
      int value = element.getValue();
      list.set(value, element.getKey());
    }
    return list;
  }

  @Override
  public IAssociation keySort() {
    return keySort(null);
  }

  @Override
  public IAssociation keySort(Comparator<IExpr> comparator) {
    IASTMutable list = keys();
    if (comparator == null) {
      EvalAttributes.sort(list);
    } else {
      EvalAttributes.sort(list, comparator);
    }
    ASTAssociation assoc = new ASTAssociation();
    for (int i = 1; i < list.size(); i++) {
      IExpr key = list.get(i);
      int value = getRulePosition(key);
      assoc.appendRule(getRule(value));
    }
    return assoc;
  }

  /** {@inheritDoc} */
  @Override
  public IAST map(final Function<IExpr, ? extends IExpr> function, final int startOffset) {
    IExpr temp;
    ASTAssociation result = null;
    int i = startOffset;
    int size = size();
    while (i < size) {
      temp = function.apply(getValue(i));
      if (temp.isPresent()) {
        // something was evaluated - return a new IAST:
        result = copy();
        result.set(i, getRule(i).setAtCopy(2, temp));
        i++;
        break;
      }
      i++;
    }
    if (result != null) {
      while (i < size) {
        temp = function.apply(getValue(i));
        if (temp.isPresent()) {
          result.set(i, getRule(i).setAtCopy(2, temp));
        }
        i++;
      }
    }
    if (result != null) {
      return result;
    }
    return this;
  }

  @Override
  public IAST mapReverse(final Function<IExpr, IExpr> function) {
    throw new UnsupportedOperationException();
  }

  @Override
  public IAST matrixOrList() {

    final ImMap<IExpr, Integer> keyToIndexMap = keyMap();
    boolean numericKeys = true;
    try {
      UnmodIterator<UnEntry<IExpr, Integer>> iterator = keyToIndexMap.iterator();
      while (iterator.hasNext()) {
        UnEntry<IExpr, Integer> element = iterator.next();
        IExpr key = element.getKey();
        if (!key.isReal()) {
          numericKeys = false;
          break;
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      numericKeys = false;
    }
    if (numericKeys) {
      IASTAppendable list = F.ListAlloc(keyToIndexMap.size());
      UnmodIterator<UnEntry<IExpr, Integer>> iterator = keyToIndexMap.iterator();
      while (iterator.hasNext()) {
        UnEntry<IExpr, Integer> element = iterator.next();
        IExpr key = element.getKey();
        int value = element.getValue();
        list.append(F.list(key, getValue(value)));
      }
      return list;
    } else {
      return F.mapRange(1, size(), i -> getValue(i));
    }
  }

  /** {@inheritDoc} */
  @Override
  public IAST most() {
    if (size() > 1) {
      return splice(argSize());
    }
    return F.NIL;
  }

  @Override
  public IASTMutable normal(boolean nilIfUnevaluated) {
    return normal(S.List);
  }

  protected IASTMutable normal(IBuiltInSymbol symbol) {
    IExpr[] arr = new IExpr[size() - 1];
    for (int i = 1; i < rrbTree.size(); i++) {
      arr[i - 1] = rrbTree.get(i);
    }
    return F.function(symbol, arr);
  }

  /**
   * Adds the specified rule at the start of this association. Existing duplicate rule keys will be
   * replaced by the new rule at position 1.
   *
   * @param rule the rule to add at the end of this association
   * @return always true
   */
  @Override
  public final void prependRule(IExpr rule) {
    if (rule.isRuleAST()) {
      int value = getRulePosition(rule.first());
      hashValue = 0;
      if (value != 0) {
        remove(value);
      }
      insertAt(1, rule);
    } else if (rule.isEmptyList()) {
      // ignore empty list entries
    } else {
      throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
    }
  }

  /**
   * Insert the rule at the position. Re-index the existing positions greater equal the
   * <code>position</code>.
   * 
   * @param position
   * @param rule
   */
  private void insertAt(int position, IExpr rule) {
    // before the rule goes in, see keyMap()
    final ImMap<IExpr, Integer> oldIndex = keyMap();
    rrbTree.insert(position, rule);
    argumentsChanged();
    MutMap<IExpr, Integer> index = oldIndex.mutable();
    UnmodIterator<UnEntry<IExpr, Integer>> iterator = oldIndex.iterator();
    while (iterator.hasNext()) {
      UnEntry<IExpr, Integer> element = iterator.next();
      int indx = element.getValue();
      if (indx >= position) {
        index = index.assoc(element.getKey(), indx + 1);
      }
    }
    keyToIndexMap = index.assoc(rule.first(), position).immutable();
  }

  @Override
  public final void mergeRule(IAST rule, IExpr head, EvalEngine engine) {
    if (rule.isRuleAST()) {
      int valueIndex = getRulePosition(rule.first());
      if (valueIndex == 0) {
        final int index = size();
        appendNewKey(rule.setAtClone(2, F.List(rule.second())), index);
      } else {
        IExpr value = getValue(valueIndex);
        IASTMutable newRule = rule.copy();
        IAST newList;
        if (value.isList()) {
          newList = ((IAST) value).appendClone(rule.second());
        } else {
          newList = F.List(value, rule.second());
        }
        newRule.set(2, engine.evaluate(F.unaryAST1(head, newList)));
        set(valueIndex, newRule);
      }
    } else {
      throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
    }
  }

  @Override
  public void prependRules(IAST listOfRules) {
    prependRules(listOfRules, 1, listOfRules.size());
  }

  @Override
  public void prependRules(IAST listOfRules, int startPosition, int endPosition) {
    if (listOfRules.isRuleAST()) {
      prependRule(listOfRules);
    } else {
      // iterate backwards for prepend
      for (int i = endPosition - 1; i >= startPosition; i--) {
        IExpr rule = listOfRules.getRule(i);
        if (rule.isAssociation()) {
          ASTAssociation assoc = (ASTAssociation) rule;
          for (int j = 1; j < assoc.size(); j++) {
            rule = assoc.getRule(j);
            prependRule(rule);
          }
        } else if (rule.isRuleAST()) {
          prependRule(rule);
        } else if (rule.isList()) {
          IAST list = (IAST) rule;
          prependRules(list, 1, list.size());
        } else {
          throw new ArgumentTypeException("rule expression expected instead of " + rule.toString());
        }
      }
    }
  }

  @Override
  public void readExternal(ObjectInput objectInput) throws IOException, ClassNotFoundException {
    IAST ast = (IAST) objectInput.readObject();
    for (int i = 1; i < ast.size(); i++) {
      appendRule(ast.get(i));
    }
  }

  @Override
  public void append(int location, IExpr expr) {
    super.append(location, expr);
    // the rules after 'location' moved, the index is built again on the next key lookup
    keyToIndexMap = null;
  }

  // the following methods change the rules without looking at their keys

  @Override
  public boolean appendAll(Collection<? extends IExpr> collection) {
    keyToIndexMap = null;
    return super.appendAll(collection);
  }

  @Override
  public boolean appendAll(Map<? extends IExpr, ? extends IExpr> map) {
    keyToIndexMap = null;
    return super.appendAll(map);
  }

  @Override
  public boolean appendAll(IAST ast, int startPosition, int endPosition) {
    keyToIndexMap = null;
    return super.appendAll(ast, startPosition, endPosition);
  }

  @Override
  public boolean appendAll(int location, Collection<? extends IExpr> collection) {
    keyToIndexMap = null;
    return super.appendAll(location, collection);
  }

  @Override
  public boolean appendAll(List<? extends IExpr> list, int startPosition, int endPosition) {
    keyToIndexMap = null;
    return super.appendAll(list, startPosition, endPosition);
  }

  @Override
  public boolean appendAll(IExpr[] args, int startPosition, int endPosition) {
    keyToIndexMap = null;
    return super.appendAll(args, startPosition, endPosition);
  }

  @Override
  public boolean appendArgs(IAST ast, int untilPosition) {
    keyToIndexMap = null;
    return super.appendArgs(ast, untilPosition);
  }

  @Override
  public IASTAppendable appendArgs(int start, int end, IntFunction<IExpr> function) {
    keyToIndexMap = null;
    return super.appendArgs(start, end, function);
  }

  @Override
  public void clear() {
    keyToIndexMap = null;
    super.clear();
  }

  @Override
  public void removeRange(int start, int end) {
    keyToIndexMap = null;
    super.removeRange(start, end);
  }

  @Override
  public void sortInplace(Comparator<IExpr> comparator) {
    super.sortInplace(comparator);
    keyToIndexMap = null;
  }

  @Override
  public IExpr remove(int location) throws IndexOutOfBoundsException {
    hashValue = 0;
    // before the rule goes out, see keyMap()
    final ImMap<IExpr, Integer> oldIndex = keyMap();
    // throws IndexOutOfBoundsException
    IExpr result = super.remove(location);
    IExpr removedKey = result.first();
    MutMap<IExpr, Integer> mutable = oldIndex.mutable().without(removedKey);
    UnmodIterator<UnEntry<IExpr, Integer>> iterator = oldIndex.iterator();
    while (iterator.hasNext()) {
      UnEntry<IExpr, Integer> element = iterator.next();
      // the old map still holds the removed key, at 'location' itself; renumbering it put it back
      // one place lower, so KeyExistsQ kept answering True for a key the association had dropped
      if (element.getKey().equals(removedKey)) {
        continue;
      }
      int indx = element.getValue();
      if (indx > location) {
        mutable = mutable.assoc(element.getKey(), indx - 1);
      }
    }
    keyToIndexMap = mutable.immutable();
    return result;
  }

  /** {@inheritDoc} */
  @Override
  public IAST removeIf(Predicate<? super IExpr> predicate) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < size(); i++) {
      final IAST rule = getRule(i);
      if (predicate.test(rule.arg2())) {
        continue;
      }
      if (result.isNIL()) {
        result = copyHead(argSize());
      }
      result.appendRule(rule);
    }
    return result.orElse(this);
  }

  @Override
  public IExpr removeRule(IExpr key) {
    int index = getRulePosition(key);
    if (index > 0) {
      return remove(index);
    }
    return F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public final IASTMutable removeAtCopy(int position) {
    ASTAssociation assoc = copy();
    assoc.remove(position);
    return assoc;
  }

  /** {@inheritDoc} */
  @Override
  public IASTAppendable removePositionsAtCopy(int[] removedPositions, int untilIndex) {
    // if (untilIndex == 1) {
    // return removeAtCopy(removedPositions[0]);
    // }
    ASTAssociation assoc = copy();
    for (int j = untilIndex - 1; j >= 0; j--) {
      assoc.remove(removedPositions[j]);
    }
    return assoc;
  }

  /** {@inheritDoc} */
  @Override
  public IASTAppendable replaceSubset(int[] replacePosition, IExpr[] newEntries,
      int[] removePositions) {
    ASTAssociation assoc = copy();
    for (int j = 0; j < replacePosition.length; j++) {
      int position = replacePosition[j];
      if (position <= 0) {
        break;
      }
      assoc.set(position, newEntries[j]);
    }
    for (int j = removePositions.length - 1; j >= 0; j--) {
      int position = removePositions[j];
      if (position <= 0) {
        break;
      }
      assoc.remove(position);
    }
    return assoc;
  }

  /** {@inheritDoc} */
  @Override
  public IAST rest() {
    if (size() > 1) {
      return removeAtCopy(1);
    }
    return this;
  }

  @Override
  public IAssociation reverse(IASTAppendable newAssoc) {
    for (int i = argSize(); i >= 1; i--) {
      newAssoc.appendRule(getRule(i));
    }
    return (IAssociation) newAssoc;
  }

  @Override
  public IExpr set(final int location, final IExpr rule) {
    if (location > 0) {
      if (rule.isRuleAST()) {
        final IAST oldRule = getRule(location);
        ImMap<IExpr, Integer> map = keyMap();
        if (oldRule.isPresent()) {
          map = map.without(oldRule.first());
        }
        keyToIndexMap = map.assoc(rule.first(), location);
        rrbTree = rrbTree.replace(location, rule);
        // the tree is written directly here, so the cached hash and the eval state go by hand
        argumentsChanged();
        return oldRule;
      }
      // Anything else is the value at that position, and the key stays as it was. That is what
      // get(location) answers with, so a caller that reads an element, changes it and writes it
      // back - which is what every expression visitor does - gets the association it meant rather
      // than an exception. Localising the variables of a Module whose body holds an association
      // used to fail here.
      return setValue(location, rule);
    }
    // set header
    return super.set(location, rule);
  }

  @Override
  public IExpr setValue(final int location, final IExpr value) {
    if (location > 0) {
      final IAST oldRule = getRule(location);
      // the key and its position stay
      return super.set(location, oldRule.setAtCopy(2, value));
    }
    // set header
    return super.set(0, value);
  }

  @Override
  public IAssociation sort() {
    return sort(null);
  }

  @Override
  public IAssociation sort(Comparator<IExpr> comp) {
    IntArrayList indices = new IntArrayList(argSize());
    for (int i = 1; i < size(); i++) {
      indices.add(i);
    }
    Comparator<Integer> comparator;
    if (comp == null) {
      comparator = (i, j) -> getValue(i).compareTo(getValue(j));
    } else {
      comparator = (i, j) -> comp.compare(getValue(i), getValue(j));
    }
    Collections.sort(indices, comparator);
    final ASTAssociation result = new ASTAssociation(size());
    for (int i = 0; i < indices.size(); i++) {
      result.appendRule(getRule(indices.getInt(i)));
    }
    return result;
  }

  @Override
  public IASTMutable values() {
    return values(S.List);
  }

  protected IASTMutable values(IBuiltInSymbol symbol) {
    IASTMutable list = copyAST();
    list.set(0, symbol);
    return list;
  }

  @Override
  public void writeExternal(ObjectOutput objectOutput) throws IOException {
    IAST ast = normal(false);
    objectOutput.writeObject(ast);
  }
}
