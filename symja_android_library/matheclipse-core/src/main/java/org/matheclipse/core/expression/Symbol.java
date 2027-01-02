package org.matheclipse.core.expression;

import java.io.IOException;
import java.io.Serializable;
import java.text.CollationKey;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.concurrent.NotThreadSafe;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.MemoryLimits;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.RuleCreationError;
import org.matheclipse.core.eval.util.PureFunctions;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.generic.UnaryVariable2Slot;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.IVisitorInt;
import org.matheclipse.core.visit.IVisitorLong;
import org.matheclipse.parser.client.Characters;
import org.matheclipse.parser.client.ParserConfig;


/**
 * A concrete implementation of {@link ISymbol} representing a standard variable or function
 * identifier.
 * <p>
 * The {@code Symbol} class is the fundamental data structure for named entities in Symja. Unlike
 * {@link org.matheclipse.core.expression.BuiltInSymbol} (which delegates to compiled Java code), a
 * standard {@code Symbol} relies on the Symja pattern-matching engine to evaluate. It stores its
 * definitions, values, and attributes dynamically.
 * </p>
 *
 * <h3>1. Internal State</h3>
 * <p>
 * A {@code Symbol} maintains the following state:
 * </p>
 * <ul>
 * <li><b>Identity:</b> Defined by a {@link String} name (e.g., "x") and a {@link Context} (e.g.,
 * "Global`").</li>
 * <li><b>Value (OwnValues):</b> The expression assigned to the symbol (e.g., {@code x = 5}). If no
 * value is assigned, the symbol evaluates to itself.</li>
 * <li><b>Rules (DownValues/UpValues):</b> A {@link RulesData} object containing transformation
 * rules defined for this symbol (e.g., {@code f[x_] := x^2}).</li>
 * <li><b>Attributes:</b> Bit-flags defining properties like {@link S#Flat}, {@link S#Orderless}, or
 * {@link S#Protected}.</li>
 * </ul>
 *
 * <h3>2. Evaluation Mechanism</h3>
 * <p>
 * When the {@link EvalEngine} evaluates a {@code Symbol}:
 * </p>
 * <ol>
 * <li>It checks if the symbol has an assigned value (OwnValue). If so, it returns that value.</li>
 * <li>If the symbol is the head of an expression (e.g., {@code f[1]}), the engine retrieves the
 * {@link RulesData} from the symbol and attempts to match the arguments against the stored
 * rules.</li>
 * </ol>
 *
 * <h3>3. Usage Examples</h3>
 *
 * <h4>Creating and Assigning</h4>
 * 
 * <pre>
 * // Create a symbol "a" in the current context (usually Global)
 * ISymbol a = F.$s("a");
 *
 * // Assign a value: a = 10
 * a.assignValue(F.C10, false);
 *
 * // Use in expression
 * IExpr result = F.Plus(a, F.C1); // returns 11
 * </pre>
 *
 * <h4>Defining Functions (Rules)</h4>
 * 
 * <pre>
 * // Define a function myFunc[x_] := x + 1
 * ISymbol myFunc = F.$s("myFunc");
 * ISymbol x = F.Dummy("x");
 *
 * // Create the rule definitions
 * IAST lhs = F.unary(myFunc, F.Pattern(x, null));
 * IExpr rhs = F.Plus(x, F.C1);
 *
 * // Attach the rule to the symbol
 * engine.evaluate(F.SetDelayed(lhs, rhs));
 * </pre>
 *
 * @see org.matheclipse.core.interfaces.ISymbol
 * @see org.matheclipse.core.expression.BuiltInSymbol
 * @see org.matheclipse.core.patternmatching.RulesData
 */
@NotThreadSafe
public class Symbol implements ISymbol, Serializable {

  private static final long serialVersionUID = 6048546131696113624L;

  protected transient Context fContext;

  /** The attribute values of the symbol represented by single bits. */
  protected int fAttributes = NOATTRIBUTE;

  /** Flags for controlling evaluation and left-hand-side pattern-matching expressions */
  protected int fEvalFlags = 0;

  /** The value associate with this symbol. */
  private transient IExpr fValue;

  /**
   * The epoch of the last change of {@link #fValue} which did not invalidate every fixed point, see
   * {@link EvalEngine#incValueEpoch(EvalEngine.DefinitionEpochs)}.
   */
  private transient long fValueEpoch = 0L;

  /**
   * Evaluation flag: has a condition or a pattern test read (or changed) the value of this symbol?
   * Then a new value may change whether a rule applies to an expression which does not contain the
   * symbol, and every change of the value has to invalidate all fixed points. A flag rather than a
   * field of its own, like {@link #RULES_READ_IN_CONDITION}, keeps a symbol as small as it was
   * before {@link #fValueFunction} was added.
   */
  private static final int VALUE_READ_IN_CONDITION = 0x00000200;

  /**
   * Evaluation flag: has a condition or a pattern test used (or changed) the rules of this symbol?
   * Then a new rule may change whether a rule of another symbol applies to an expression which does
   * not contain this symbol, and every change of the rules has to invalidate all fixed points.
   */
  private static final int RULES_READ_IN_CONDITION = 0x00000400;

  /** The pattern matching &quot;down value&quot; rules associated with this symbol. */
  protected transient volatile RulesData fRulesData;

  /**
   * The function which is told about every change of {@link #fValue}, or <code>null</code>, see
   * {@link #getValueFunction()}.
   */
  private transient IExpr fValueFunction;

  /**
   * Evaluation flag set while {@link #fValueFunction} runs: the changes it makes to the value of
   * this symbol are reported to it after it returns, not in a recursive call.
   */
  private static final int VALUE_FUNCTION_ACTIVE = 0x00000100;

  /** The sizes of a {@link RulesData} created for a first definition: no space reserved. */
  private static final int[] NO_SIZES = {};

  /**
   * Hook which allows sub-classes to install rules into {@link #fRulesData} on demand. It is called
   * before every read or write access to {@link #fRulesData}, so that a symbol with deferred rules
   * is indistinguishable from a symbol whose rules were installed eagerly.
   *
   * <p>
   * The default implementation does nothing. See {@link BuiltInSymbol#setDeferredRules(String)} for
   * the implementation which loads the generated <code>*Rules</code> classes lazily.
   */
  protected void ensureRulesLoaded() {
    // no deferred rules for a user defined symbol
  }

  /** Does the current thread install the deferred rules, see {@link #ensureRulesLoaded()}? */
  protected boolean isLoadingRules() {
    return false;
  }

  /**
   * The name of this symbol. The characters may be all lower-cases if the system doesn't
   * distinguish between lower- and upper-case function names.
   */
  protected String fSymbolName;

  /** Numbers the symbols in the order they were made, see {@link #compareSameName}. */
  private static final java.util.concurrent.atomic.AtomicInteger SERIAL =
      new java.util.concurrent.atomic.AtomicInteger();

  /** The place of this symbol in the order they were made, see {@link #compareSameName}. */
  private transient int fSerial;

  /**
   * The collation key of {@link #fSymbolName}, computed on the first comparison of this symbol
   * against another one. See {@link #collationKey()}.
   */
  private transient volatile CollationKey fCollationKey;

  /**
   * The collation key of {@link #fSymbolName}, which orders two symbols exactly as
   * {@link IStringX#US_COLLATOR} orders their names, but without walking the two strings through
   * the collator on every comparison.
   *
   * <p>
   * Sorting a {@link S#Plus} or a {@link S#Times} into canonical order is comparison bound, and the
   * canonical order is what every printed result depends on, so this comparison is on the hot path
   * of every expansion. Deriving the order from the name rather than from the identity of the
   * symbol object is what makes a printed result reproducible across runs: symbols are unique
   * objects, but their allocation order depends on which of them the parser interned first.
   *
   * <p>
   * A symbol is uniquely named within its context and its name never changes, so the key stays
   * valid once computed. Two threads racing here compute equal keys, hence the unsynchronized lazy
   * initialization.
   */
  private CollationKey collationKey() {
    CollationKey collationKey = fCollationKey;
    if (collationKey == null) {
      // java.text.Collator is not thread safe, and US_COLLATOR is shared
      synchronized (IStringX.US_COLLATOR) {
        collationKey = IStringX.US_COLLATOR.getCollationKey(fSymbolName);
      }
      fCollationKey = collationKey;
    }
    return collationKey;
  }

  /** constructor for serialization */
  private Symbol() {}

  public Symbol(String symbolName, Context context) {
    fContext = context;
    fSymbolName = symbolName;
    fSerial = SERIAL.incrementAndGet();
  }

  /**
   * A new symbol with the attribute <code>Temporary</code>, like a local variable of
   * <code>Module</code>. Nothing refers to it yet, so no cached evaluation depends on it and, unlike
   * {@link #addAttributes(int)}, this advances no epoch.
   */
  public static Symbol temporary(String symbolName, Context context) {
    Symbol symbol = new Symbol(symbolName, context);
    symbol.fAttributes = TEMPORARY;
    return symbol;
  }

  /**
   * Orders two different symbols of one name, so that the order of the terms of a sum or product
   * does not depend on which of them was met first.
   *
   * <p>
   * Two symbols are two variables however they are called: a {@link F#Dummy(String)} made by a
   * solver beside the user's symbol of the same name, or a formal symbol beside the built-in one.
   * Read as equal in the order, <code>a*b</code> and <code>b*a</code> for such a pair sorted either
   * way and <code>a*b - b*a</code> did not cancel. The context comes first, then the order in which
   * the symbols were made.
   */
  /**
   * The canonical order of two symbols, which every implementation of {@link ISymbol} uses, so that
   * the order is the same whichever of the two is compared with the other: a Greek formal symbol
   * comes first (see {@link FormalSymbol#collationRank(ISymbol)}), then the names are compared
   * with {@link IStringX#US_COLLATOR}, then {@link #compareSameName(ISymbol, ISymbol)}.
   */
  static int compareSymbols(ISymbol a, ISymbol b) {
    if (a == b) {
      return 0;
    }
    int rank = FormalSymbol.collationRank(a) - FormalSymbol.collationRank(b);
    if (rank != 0) {
      return rank;
    }
    // sort lexicographically
    int cp = a instanceof Symbol && b instanceof Symbol
        ? ((Symbol) a).collationKey().compareTo(((Symbol) b).collationKey())
        : IStringX.US_COLLATOR.compare(a.getSymbolName(), b.getSymbolName());
    return cp != 0 ? cp : compareSameName(a, b);
  }

  static int compareSameName(ISymbol a, ISymbol b) {
    int cp = a.getContext().completeContextName().compareTo(b.getContext().completeContextName());
    if (cp != 0) {
      return cp;
    }
    if (a instanceof Symbol && b instanceof Symbol) {
      return Integer.compare(((Symbol) a).fSerial, ((Symbol) b).fSerial);
    }
    return Integer.compare(System.identityHashCode(a), System.identityHashCode(b));
  }

  /** {@inheritDoc} */
  @Override
  public IExpr accept(IVisitor visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public boolean accept(IVisitorBoolean visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public int accept(IVisitorInt visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public long accept(IVisitorLong visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public void addAttributes(int attributes) {
    // refuse before changing anything: a symbol of the System` or Rubi` context is one
    // JVM-wide instance shared by every EvalEngine, and there is nothing to roll back to
    if (isLocked()) {
      throw new RuleCreationError(this);
    }
    fAttributes |= attributes;
    EvalEngine.incEpoch(epochs());
    EvalEngine engine = EvalEngine.get();
    engine.addModifiedVariable(this);
  }

  /** {@inheritDoc} */
  @Override
  public final ISymbol addEvalFlags(int flags) {
    EvalEngine.incEpoch(epochs());
    fEvalFlags |= flags;
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr apply(IExpr... expressions) {
    return F.function(this, expressions);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr assignedValue() {
    ensureRulesLoaded();
    if (this instanceof IBuiltInSymbol) {
      return fValue;
    }
    // the flag is set directly, because addEvalFlags() moves the system epoch: reading a value
    // changes no definition, and moving the epoch here made every read of a variable evaluate its
    // whole value again
    fEvalFlags |= DIRTY_FLAG_ASSIGNED_VALUE;
    markReadInCondition();
    return fValue;
  }

  /** {@inheritDoc} */
  @Override
  public void assignValue(IExpr value, boolean setDelayed) {
    // if (Config.FUZZ_TESTING) {
    // if (!value.isFree(this)) {
    // throw new NullPointerException("Symbol " + fSymbolName + " is not free in value: " + value);
    // }
    // }
    if ((fAttributes & TEMPORARY) == 0) {
      // the memory a MemoryConstrained evaluation holds; a local variable of Module holds nothing
      MemoryLimits.store(value, fValue);
    }
    fValue = value;
    // whoever assigns a value may keep it or have it from another variable, so it is not this
    // symbol's alone, see #reassignSymbolValue(Function, ISymbol, EvalEngine)
    fEvalFlags |= DIRTY_FLAG_ASSIGNED_VALUE;
    // the flag goes with the value, so valueChanged() covers it; addEvalFlags() would invalidate
    // every fixed point a second time
    if (setDelayed) {
      fEvalFlags |= SETDELAYED_FLAG_ASSIGNED_VALUE;
    } else {
      clearEvalFlags(SETDELAYED_FLAG_ASSIGNED_VALUE);
    }
    valueChanged();
    if (fValueFunction != null) {
      callValueFunction(value);
    }
  }

  /**
   * Give a symbol which was just created its first value, as <code>Module</code> does with a local
   * variable. No expression contains the symbol yet, so unlike {@link #assignValue(IExpr, boolean)}
   * this is no change of a definition, and the results found before stay valid. The conditions of
   * many rules are evaluated in a <code>Module</code>: otherwise every test of such a rule would
   * invalidate all of them.
   */
  public final void initValue(IExpr value, boolean setDelayed) {
    fValue = value;
    fEvalFlags |= DIRTY_FLAG_ASSIGNED_VALUE;
    if (setDelayed) {
      fEvalFlags |= SETDELAYED_FLAG_ASSIGNED_VALUE;
    }
    // for the later changes
    markReadInCondition();
  }

  /** {@inheritDoc} */
  @Override
  public final void clear(EvalEngine engine) {
    if (!engine.isPackageMode() && isLocked()) {
      throw new RuleCreationError(this);
    }
    ensureRulesLoaded();
    if (fRulesData != null) {
      final boolean upRules = usedByOtherExpressions(fRulesData);
      fRulesData.clear();
      // the rules are gone, see rulesChanged()
      if (upRules) {
        EvalEngine.incEpoch(epochs());
      } else {
        rulesChanged();
      }
    }
    // the value last: a value function sees the symbol cleared completely, and its exception
    // leaves nothing half done
    clearValue(null);
  }

  /** {@inheritDoc} */
  @Override
  public void clearAll(EvalEngine engine) {
    if (!engine.isPackageMode() && isLocked()) {
      throw new RuleCreationError(this);
    }
    ensureRulesLoaded();
    if ((fAttributes & TEMPORARY) != 0) {
      fContext.retainTemporary(this);
    }
    fAttributes = NOATTRIBUTE;
    fRulesData = null;
    // attributes and rules are gone, see clear(EvalEngine)
    EvalEngine.incEpoch(epochs());
    // the value last, see clear(EvalEngine)
    clearValue(null);
  }

  /** {@inheritDoc} */
  @Override
  public void clearAttributes(int attributes) {
    if (isLocked()) {
      throw new RuleCreationError(this);
    }
    if ((fAttributes & attributes & TEMPORARY) != 0) {
      fContext.retainTemporary(this);
    }
    fAttributes &= ~attributes;
    EvalEngine.incEpoch(epochs());
    EvalEngine engine = EvalEngine.get();
    engine.addModifiedVariable(this);
  }

  @Override
  public void clearEvalFlags(int flags) {
    fEvalFlags &= (0xffffffff ^ flags);
  }

  /** {@inheritDoc} */
  @Override
  public void clearValue(IExpr resetValue) {
    final boolean hadValue = fValue != null;
    fValue = resetValue;
    valueChanged();
    if (resetValue == null) {
      clearEvalFlags(DIRTY_FLAG_ASSIGNED_VALUE);
    } else {
      // a value which is put back, as Block does at its end, was kept somewhere in the meantime
      fEvalFlags |= DIRTY_FLAG_ASSIGNED_VALUE;
    }
    // clearing a symbol which has no value changes nothing
    if (fValueFunction != null && (hadValue || resetValue != null)) {
      callValueFunction(resetValue);
    }
  }

  /**
   * Evaluate <code>f(this, value)</code> for a new value or <code>f(this)</code> for a cleared one,
   * at once or, while a <code>Block</code> localizes or restores its variables, when all of them
   * are done. The value is stored already, so an exception of <code>f</code> leaves a consistent
   * symbol behind.
   *
   * @param value the new value or <code>null</code> if the value was cleared
   */
  private void callValueFunction(IExpr value) {
    if ((fEvalFlags & VALUE_FUNCTION_ACTIVE) != 0) {
      // a change the function makes itself, see callValueFunctionNow()
      return;
    }
    final EvalEngine engine = EvalEngine.get();
    if (!engine.deferValueFunction(() -> callValueFunctionNow(value, engine))) {
      callValueFunctionNow(value, engine);
    }
  }

  /**
   * The changes <code>f</code> makes to this symbol while it runs are not reported to it at once,
   * which ends the recursion of a function that corrects the value it is told about. Afterwards
   * <code>f</code> is told about the value it left behind, until it leaves the value alone.
   */
  private void callValueFunctionNow(IExpr value, EvalEngine engine) {
    IExpr reported = value;
    for (long calls = 1;; calls++) {
      // read every time: the function may remove itself
      final IExpr function = fValueFunction;
      if (function == null || (fEvalFlags & VALUE_FUNCTION_ACTIVE) != 0) {
        return;
      }
      fEvalFlags |= VALUE_FUNCTION_ACTIVE;
      try {
        engine.evaluate(valueFunctionCall(function, reported, engine));
      } finally {
        fEvalFlags &= ~VALUE_FUNCTION_ACTIVE;
      }
      if (fValue == reported) {
        return;
      }
      reported = fValue;
      final int iterationLimit = engine.getIterationLimit();
      if (iterationLimit > 0 && calls >= iterationLimit) {
        IterationLimitExceeded.throwIt(calls, valueFunctionCall(function, reported, engine));
      }
    }
  }

  /**
   * <code>f(this, value)</code> or <code>f(this)</code>. The value is passed as it is stored: a
   * function which does not hold its second argument gets it in <code>Unevaluated</code>, so that
   * neither a delayed value is evaluated nor an evaluated one once more.
   */
  private IAST valueFunctionCall(IExpr function, IExpr value, EvalEngine engine) {
    if (value == null) {
      return F.unaryAST1(function, this);
    }
    final int attributes = function.isSymbol() ? ((ISymbol) function).getAttributes()
        : function.isAST(S.Function) ? PureFunctions.attributes((IAST) function, engine)
            : ISymbol.NOATTRIBUTE;
    return F.binaryAST2(function, this,
        (attributes & ISymbol.HOLDREST) != 0 ? value : F.Unevaluated(value));
  }

  /** {@inheritDoc} */
  @Override
  public IExpr getValueFunction() {
    return fValueFunction;
  }

  /** {@inheritDoc} */
  @Override
  public boolean setValueFunction(IExpr function) {
    // built-in and formal symbols keep their values elsewhere or have none
    if (getClass() != Symbol.class) {
      return false;
    }
    fValueFunction = function;
    return true;
  }

  /** The engines which see a change of this symbol, <code>null</code> for all engines. */
  private EvalEngine.DefinitionEpochs epochs() {
    if (fContext == Context.DUMMY) {
      // a helper of the running evaluation
      return EvalEngine.get().getOwnEpochs();
    }
    return fContext == null ? null : fContext.getEpochs();
  }

  /**
   * Record a new value: invalidate every fixed point if a condition may depend on this symbol or if
   * it is not an ordinary variable, otherwise only the fixed points in which it occurs.
   *
   * @see EvalEngine#incValueEpoch(EvalEngine.DefinitionEpochs)
   */
  private void valueChanged() {
    markReadInCondition();
    if ((fEvalFlags & VALUE_READ_IN_CONDITION) != 0 || getClass() != Symbol.class) {
      EvalEngine.incEpoch(epochs());
    } else {
      fValueEpoch = EvalEngine.incValueEpoch(epochs());
    }
  }

  /**
   * A value read or written while a condition is evaluated makes this symbol one whose changes
   * invalidate every fixed point, see {@link #VALUE_READ_IN_CONDITION}.
   */
  private void markReadInCondition() {
    if ((fEvalFlags & VALUE_READ_IN_CONDITION) == 0 && getClass() == Symbol.class
        && EvalEngine.get().isConditionScope()) {
      fEvalFlags |= VALUE_READ_IN_CONDITION;
    }
  }

  /**
   * Record a change of the rules: invalidate every fixed point if a condition may depend on the
   * rules of this symbol or if it is not an ordinary symbol, otherwise only the fixed points in
   * which the symbol occurs. A definition of a local function in a <code>Block</code> changes no
   * expression which does not contain the function.
   *
   * @see #valueChanged()
   */
  private void rulesChanged() {
    if (isLoadingRules()) {
      // an expression which needs these rules would have loaded them when it was evaluated
      return;
    }
    markRulesReadInCondition(EvalEngine.get());
    if ((fEvalFlags & RULES_READ_IN_CONDITION) != 0 || getClass() != Symbol.class) {
      EvalEngine.incEpoch(epochs());
    } else {
      fValueEpoch = EvalEngine.incValueEpoch(epochs());
    }
  }

  /**
   * Up-values and <code>Options(f)</code> are used by expressions with other heads, held ones and
   * the rules of other symbols among them: changing them invalidates every fixed point.
   */
  private boolean usedByOtherExpressions(RulesData rd) {
    if (rd == null) {
      return false;
    }
    if (rd.hasUpRules()) {
      return true;
    }
    java.util.Map<IExpr, ?> equalRules = rd.getEqualDownRules();
    return equalRules != null && equalRules.containsKey(F.Options(this));
  }

  /**
   * A condition which read the value or the rules outside the scope made every change of them
   * invalidate all fixed points. The fixed points which may depend on the outer value are
   * invalidated once here; inside the scope only the reads in it count, so the local values of a
   * <code>Block</code> or an iterator change only the fixed points they occur in.
   */
  @Override
  public int beginLocalScope() {
    final int outerMarks = ((fEvalFlags & VALUE_READ_IN_CONDITION) != 0 ? 1 : 0)
        | ((fEvalFlags & RULES_READ_IN_CONDITION) != 0 ? 2 : 0);
    if (outerMarks != 0) {
      EvalEngine.incEpoch(epochs());
      fEvalFlags &= ~(VALUE_READ_IN_CONDITION | RULES_READ_IN_CONDITION);
    }
    return outerMarks;
  }

  /**
   * The marks of the reads inside the scope are dropped: putting back the outer value and rules
   * has invalidated the fixed points which depend on the local ones already (see
   * {@link #valueChanged()} and {@link #rulesChanged()}), and no condition has read the outer value
   * unless <code>outerMarks</code> says so. Kept, every later scope of the variable, such as the
   * next call of a function whose <code>Block</code> binds it, would invalidate all fixed points
   * again when it begins.
   */
  @Override
  public void endLocalScope(int outerMarks) {
    fEvalFlags &= ~(VALUE_READ_IN_CONDITION | RULES_READ_IN_CONDITION);
    if ((outerMarks & 1) != 0) {
      fEvalFlags |= VALUE_READ_IN_CONDITION;
    }
    if ((outerMarks & 2) != 0) {
      fEvalFlags |= RULES_READ_IN_CONDITION;
    }
  }

  /** Rules used or changed while a condition is evaluated, see {@link #RULES_READ_IN_CONDITION}. */
  private void markRulesReadInCondition(EvalEngine engine) {
    if ((fEvalFlags & RULES_READ_IN_CONDITION) == 0 && engine.isConditionScope()
        && getClass() == Symbol.class) {
      fEvalFlags |= RULES_READ_IN_CONDITION;
    }
  }

  /** {@inheritDoc} */
  @Override
  public long getValueEpoch() {
    return fValueEpoch;
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(IExpr expr) {
    if (expr instanceof ISymbol) {
      // O-2
      if (this == expr) {
        // Symbols are unique objects
        // Makes no sense to compare the symbol names, if they are equal
        return 0;
      }
      return compareSymbols(this, (ISymbol) expr);
    }
    if (expr.isAST()) {
      int id = expr.headID();
      // if (id == ID.DirectedInfinity && expr.isDirectedInfinity()) {
      // return -1;
      // }
      if (id >= ID.Not && id <= ID.Power) {
        if (expr.isPower()) {
          // O-4
          int baseCompare = this.compareTo(expr.base());
          if (baseCompare == 0) {
            return F.C1.compareTo(expr.exponent());
          }
          return baseCompare;
        }
      }
      return -expr.compareTo(this);
    }
    return IExpr.compareHierarchy(this, expr);
  }

  /** {@inheritDoc} */
  @Override
  public boolean containsRules() {
    ensureRulesLoaded();
    return fRulesData != null;
  }

  @Override
  public IExpr copy() {
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public RulesData createRulesData(int[] sizes) {
    ensureRulesLoaded();
    RulesData rulesData = fRulesData;
    return rulesData != null ? rulesData : newRulesData(sizes);
  }

  /**
   * Create {@link #fRulesData} once: two threads which define the first rules of a symbol at the
   * same time must not install two containers, of which one loses its rules.
   */
  protected final synchronized RulesData newRulesData(int[] sizes) {
    if (fRulesData == null) {
      fRulesData = new RulesData(sizes);
    }
    return fRulesData;
  }

  /** {@inheritDoc} */
  @Override
  public IAST definition() {
    return ISymbol.symbolDefinition(this);
  }

  /** {@inheritDoc} */
  @Override
  public String definitionToString() {
    return definitionString(this);
  }

  /**
   * The attributes and the definitions of <code>symbol</code> in input form, separated by empty
   * lines; up-values with their tag are printed as <code>tag /: lhs := rhs</code>.
   */
  static String definitionString(ISymbol symbol) {
    StringBuilder buf = new StringBuilder();
    IAST attributesList = ISymbol.attributesList(symbol);
    if (attributesList.size() > 1) {
      buf.append("Attributes(");
      buf.append(symbol.toString());
      buf.append(")=");
      buf.append(attributesList.toString());
      buf.append("\n\n");
    }

    OutputFormFactory off = OutputFormFactory.get(EvalEngine.get().isRelaxedSyntax());
    off.setInputForm(true);
    // the formal symbols of a built-in rule are local names: LerchPhi(z_,s_,n_Integer):=...
    off.setFormalSymbolsAsPlainLetters(true);
    off.setIgnoreNewLine(true);
    IAST list = symbol.definition();
    for (int i = 1; i < list.size(); i++) {
      IExpr rule = list.getRule(i);
      if (rule.isAST3() && (rule.head() == S.TagSet || rule.head() == S.TagSetDelayed)) {
        // an up-value with its tag: tag /: lhs := rhs
        IAST tagRule = (IAST) rule;
        if (!off.convert(buf, tagRule.arg1())) {
          return "ERROR-IN-OUTPUTFORM";
        }
        buf.append(" /: ");
        rule = F.binaryAST2(rule.head() == S.TagSet ? S.Set : S.SetDelayed, tagRule.arg2(),
            tagRule.arg3());
      }
      if (!off.convert(buf, rule)) {
        return "ERROR-IN-OUTPUTFORM";
      }
      if (i < list.size() - 1) {
        buf.append("\n\n");
        off.setColumnCounter(0);
      }
    }
    return buf.toString();
  }

  /** {@inheritDoc} */
  @Override
  public long determinePrecision(boolean postParserProcessing) {
    if (postParserProcessing) {
      // the precision of an input is the one of its own numbers: the value a variable had before,
      // like x in x = N(Pi, 20); ..., isn't the one it gets in the input. A number of a precision
      // of its own sets the precision of the exact numbers next to it while they are evaluated
      return -1;
    }
    IExpr assignedValue = assignedValue();
    if (assignedValue != null) {
      EvalEngine engine = EvalEngine.get();
      final int recursionLimit = engine.getRecursionLimit();
      try {
        if (recursionLimit > 0) {
          int counter = engine.incRecursionCounter();
          if (counter > recursionLimit) {
            RecursionLimitExceeded.throwIt(counter, this);
          }
        }
        return assignedValue.determinePrecision(postParserProcessing);
      } finally {
        if (recursionLimit > 0) {
          engine.decRecursionCounter();
        }
      }
    }
    return -1;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr divide(IExpr that) {
    IExpr inverse = that.inverse();
    if (inverse.isOne()) {
      return this;
    }
    if (inverse.isMinusOne()) {
      return negate();
    }
    if (hasNoValue() && this != that && !that.isPlusTimesPower()) {
      return F.Times(this, inverse);
    }
    return ISymbol.super.times(inverse);
  }

  /** {@inheritDoc} */
  @Override
  public boolean equals(Object obj) {
    if (Config.FUZZ_TESTING) {
      // Two distinct instances sharing a name and a context mean the interning of symbols broke,
      // which is worth flagging while fuzzing. The DUMMY context is the exception rather than a
      // violation: F.Dummy() exists precisely to hand out a fresh symbol each time it is called,
      // so its instances are supposed to differ. Without this the check reports every expression
      // that happens to be evaluated while two dummies are compared, which is not a defect and
      // names an expression that has nothing to do with it.
      // A formal symbol shares its name and the System` context with a built-in of the same letter,
      // e.g. the formal C and the built-in C, and is a different symbol all the same.
      if (obj instanceof ISymbol && fContext != Context.DUMMY && !(this instanceof FormalSymbol)
          && !(obj instanceof FormalSymbol) && fSymbolName.equals(((ISymbol) obj).getSymbolName())
          && fContext.equals(((ISymbol) obj).getContext()) && this != obj) {
        // named rather than thrown bare: a report of this reads "Message: null" otherwise, and the
        // expression it names is only whatever was being evaluated when the two were compared
        throw new IllegalStateException("duplicate symbol instance " + fContext + fSymbolName);
      }
    }
    return this == obj;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr evalDownRule(EvalEngine engine, IExpr expression) {
    // also without rules: a rule defined later would change what the condition decided
    markRulesReadInCondition(engine);
    ensureRulesLoaded();
    if (fRulesData == null) {
      return F.NIL;
    }
    if (Config.RULE_DISPATCH_STATISTICS) {
      org.matheclipse.core.patternmatching.ruleindex.RuleDispatchStats.symbolDispatch(fSymbolName,
          fRulesData.patternDownRulesSize());
    }
    return fRulesData.evalDownRule(expression, engine);
  }

  @Override
  public IExpr evalMessage(String messageName) {
    ensureRulesLoaded();
    if (fRulesData != null) {
      IExpr temp = fRulesData.getMessages().get(messageName);
      if (temp != null) {
        return temp;
      }
    }
    return F.NIL;
  // CPD-OFF value and rule handling on separate private fields
  }

  /** {@inheritDoc} */
  @Override
  public final INumber evalNumber() {
    IExpr result = evalnIfNumeric();
    if (result != null && result.isNumber()) {
      return (INumber) result;
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public final IReal evalReal() {
    IExpr result = evalnIfNumeric();
    if (result != null && result.isReal()) {
      return (IReal) result;
    }
    return null;
  }
  // CPD-ON

  /**
   * The numeric value of this symbol, if it is a numeric function itself or has an assigned value
   * which is a numeric function.
   *
   * @return <code>F.evaln(this)</code> or <code>null</code> if this symbol isn't numeric
   */
  private IExpr evalnIfNumeric() {
    if (isNumericFunction(true)) {
      return EvalEngine.get().evalN(this);
    }
    if (hasAssignedSymbolValue()) {
      IExpr temp = assignedValue();
      if (temp != null && temp.isNumericFunction(true)) {
        return EvalEngine.get().evalN(this);
      }
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(EvalEngine engine) {
    engine.usesContext(fContext);
    if (engine.isConditionScope()) {
      fEvalFlags |= VALUE_READ_IN_CONDITION;
    }
    // one read of the value, not two: symbols are shared between the threads that evaluate them,
    // and a Clear[] between hasAssignedSymbolValue() and assignedValue() used to reach
    // evalAssignedValue() as a null
    IExpr rightHandSide = hasAssignedSymbolValue() ? assignedValue() : null;
    if (rightHandSide == this) {
      // x := x: the symbol is its own value, a fixed point
      return F.NIL;
    }
    if (rightHandSide != null) {
      return ISymbol.evalAssignedValue(rightHandSide, isEvalFlagOn(SETDELAYED_FLAG_ASSIGNED_VALUE),
          engine);
    }
    IExpr result = evalDownRule(engine, this);
    if (result.isNIL() && engine.isNumericMode() && fRulesData != null && fRulesData.hasNValues()) {
      // N(x) = value: the numerical value of x, used wherever x is evaluated numerically
      return engine.evalNValue(fRulesData, this);
    }
    return result;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr evalUpRules(IExpr expression, EvalEngine engine) {
    markRulesReadInCondition(engine);
    ensureRulesLoaded();
    if (fRulesData == null) {
      return F.NIL;
    }
    return fRulesData.evalUpRule(expression, engine);
  }

  /** {@inheritDoc} */
  @Override
  public IAST fullDefinition() {
    IAST list = this.makeList();
    return ISymbol.fullDefinitionList(list);
  }

  /** {@inheritDoc} */
  @Override
  public String fullDefinitionToString() {
    return ISymbol.fullDefinitionListToString(this.makeList());
  }

  /** {@inheritDoc} */
  @Override
  public String fullFormString() {
    try {
      StringBuilder sb = new StringBuilder();
      OutputFormFactory.get(EvalEngine.get().isRelaxedSyntax()).convertSymbol(sb, this);
      // a letter beyond ASCII is written as named character: \[Alpha]
      return Characters.toASCIIEscapes(sb.toString());
    } catch (Exception e1) {
      Errors.rethrowsInterruptException(e1);
      return fSymbolName;
    }
  }

  /** {@inheritDoc} */
  @Override
  public final int getAttributes() {
    return fAttributes;
  }

  /** {@inheritDoc} */
  @Override
  public final Context getContext() {
    return fContext;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr getDefaultValue() {
    ensureRulesLoaded();
    // special case for a general default value
    IExpr value =
        fRulesData != null ? fRulesData.getDefaultValue(RulesData.DEFAULT_VALUE_INDEX) : null;
    return value == null ? F.NIL : value;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr getDefaultValue(int pos) {
    ensureRulesLoaded();
    // default value at this position
    IExpr value = fRulesData != null ? fRulesData.getDefaultValue(pos) : null;
    if (value == null) {
      return getDefaultValue();
    }
    return value;
  }

  /**
   * Get the rules for initializing the pattern matching rules of this symbol.
   *
   * @return <code>null</code> if no rule is defined
   */
  @Override
  public final RulesData getRulesData() {
    ensureRulesLoaded();
    if (fRulesData != null && (fEvalFlags & RULES_READ_IN_CONDITION) == 0) {
      // Options[f], DownValues[f], Default[f] read in a condition
      markRulesReadInCondition(EvalEngine.get());
    }
    return fRulesData;
  }

  /** {@inheritDoc} */
  @Override
  public final String getSymbolName() {
    return fSymbolName;
  }

  /** {@inheritDoc} */
  @Override
  public boolean hasAssignedSymbolValue() {
    // some generated rule classes assign own values, e.g. RGBColorRules defines `Black`, `Red`, ...
    ensureRulesLoaded();
    markReadInCondition();
    return fValue != null;
  }

  @Override
  public final boolean hasFlatAttribute() {
    return ISymbol.hasFlatAttribute(fAttributes);
  }

  /** {@inheritDoc} */
  @Override
  public int hashCode() {
    return (fSymbolName == null) ? 31 : fSymbolName.hashCode();
  }

  @Override
  public final boolean hasHoldAllCompleteAttribute() {
    return ISymbol.hasHoldAllCompleteAttribute(fAttributes);
  }

  @Override
  public final boolean hasListableAttribute() {
    return ISymbol.hasListableAttribute(fAttributes);
  }

  private boolean hasNoValue() {
    ensureRulesLoaded();
    return fValue == null && fRulesData == null;
  }

  @Override
  public boolean hasOneIdentityAttribute() {
    return (fAttributes & ONEIDENTITY) == ONEIDENTITY;
  }

  @Override
  public final boolean hasOrderlessAttribute() {
    return ISymbol.hasOrderlessAttribute(fAttributes);
  }

  @Override
  public final boolean hasOrderlessFlatAttribute() {
    return ISymbol.hasOrderlessFlatAttribute(fAttributes);
  }

  /** {@inheritDoc} */
  @Override
  public final ISymbol head() {
    return S.Symbol;
  }

  /** {@inheritDoc} */
  @Override
  public final int hierarchy() {
    return SYMBOLID;
  }

  /** {@inheritDoc} */
  @Override
  public CharSequence internalFormString(boolean symbolsAsFactoryMethod, int depth) {
    SourceCodeProperties p = SourceCodeProperties.stringFormProperties(symbolsAsFactoryMethod);
    return internalJavaString(p, depth, x -> null);
  }

  /**
   * The Java source code of a symbol which is not written as a factory method call: a predefined
   * symbol or a single lowercase letter with the factory class prefix, otherwise the plain name.
   */
  static CharSequence internalJavaString(String fSymbolName, SourceCodeProperties properties) {
    String prefix = SourceCodeProperties.getPrefixF(properties);
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      String name;
      if (fSymbolName.length() == 1) {
        name = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(fSymbolName);
      } else {
        name = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(fSymbolName.toLowerCase(Locale.ENGLISH));
      }
      if (name != null) {
        return new StringBuilder(prefix).append(name);
      }
    } else {
      String name = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(fSymbolName.toLowerCase(Locale.ENGLISH));
      if (name != null && name.equals(fSymbolName)) {
        return new StringBuilder(prefix).append(name);
      }
    }
    char ch = fSymbolName.charAt(0);
    if (!properties.noSymbolPrefix && fSymbolName.length() == 1 && ('a' <= ch && ch <= 'z')) {
      return new StringBuilder(prefix).append(fSymbolName);
    } else {
      return fSymbolName;
    }
  }

  /** {@inheritDoc} */
  @Override
  public CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    CharSequence result = variables.apply(this);
    if (result != null) {
      return result;
    }
    if (properties.symbolsAsFactoryMethod) {
      return new StringBuilder(SourceCodeProperties.getPrefixF(properties))
          .append(internalJavaStringAsFactoryMethod());
    }
    return Symbol.internalJavaString(fSymbolName, properties);
  }

  /**
   * Used to generate special Symja Java code
   *
   * @return
   */
  protected CharSequence internalJavaStringAsFactoryMethod() {
    return internalJavaStringAsFactoryMethod(fSymbolName);
  }

  /**
   * The Java factory method call which creates the symbol with this name in generated Symja Java
   * code.
   */
  static CharSequence internalJavaStringAsFactoryMethod(String fSymbolName) {
    if (fSymbolName.length() == 1) {
      char ch = fSymbolName.charAt(0);
      if ('a' <= ch && ch <= 'z') {
        return fSymbolName;
      }
      if (('A' <= ch && ch <= 'G' && ch != 'D' && ch != 'E') || ('P' == ch || ch == 'Q')) {
        // generalized because of Rubi converter (Config.RUBI_CONVERT_SYMBOLS==true)
        return fSymbolName + "Symbol";
      }
    }
    if (Config.RUBI_CONVERT_SYMBOLS) {
      if (fSymbolName.length() == 2 && '§' == fSymbolName.charAt(0)
          && Character.isLowerCase(fSymbolName.charAt(1))) {
        char ch = fSymbolName.charAt(1);
        if ('a' <= ch && ch <= 'z') {
          return "p" + ch;
        }
      } else if (fSymbolName.equals("Int")) {
        return "Integrate";
      }
    }
    if (Character.isUpperCase(fSymbolName.charAt(0))) {
      String alias = F.getPredefinedInternalFormString(fSymbolName);
      if (alias != null) {
        if (Config.RUBI_CONVERT_SYMBOLS && alias.startsWith("Rubi`")) {
          return new StringBuilder("$rubi(\"").append(alias, 5, alias.length()).append("\")");
        }
        return alias;
      }
    }
    return "$s(\"" + fSymbolName + "\")";
  }

  /** {@inheritDoc} */
  @Override
  public CharSequence internalScalaString(boolean symbolsAsFactoryMethod, int depth) {
    SourceCodeProperties p = SourceCodeProperties.scalaFormProperties(symbolsAsFactoryMethod);
    return internalJavaString(p, depth, x -> null);
  }

  @Override
  public IExpr inverse() {
    if (hasNoValue()) {
      return F.Power(this, F.CN1);
    }
    return power(F.CN1);
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isAtom() {
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isEvalFlagOff(int i) {
    return (fEvalFlags & i) == 0;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isEvalFlagOn(int i) {
    return (fEvalFlags & i) == i;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isLocked() {
    return !EvalEngine.get().isPackageMode()
        && (fContext == Context.SYSTEM || fContext == Context.RUBI);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isLocked(boolean packageMode) {
    return !packageMode && (fContext == Context.SYSTEM || fContext == Context.RUBI);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNegative() {
    if (isNumericFunction(true)) {
      IExpr temp = EvalEngine.get().evalN(this);
      if (temp.isReal() && temp.isNegative()) {
        return true;
      }
    }
    return false;
  }

  /**
   * The symbols whose assigned value this thread is already asking
   * {@link #isNumericFunction(boolean)} about, so that a value which refers back to its own symbol
   * is answered rather than followed. Identity based, because two symbols of the same name in
   * different contexts are different symbols.
   */
  private static final ThreadLocal<Set<ISymbol>> NUMERIC_FUNCTION_GUARD = ThreadLocal
      .withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>()));

  /** {@inheritDoc} */
  @Override
  public boolean isNonNegative() {
    if (isNumericFunction(true)) {
      IExpr temp = EvalEngine.get().evalN(this);
      if (temp.isReal() && temp.isNonNegative()) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean isNumericFunction(boolean allowList) {
    if (isConstantAttribute()) {
      return true;
    }
    if (hasAssignedSymbolValue()) {
      IExpr temp = assignedValue();
      if (temp == null || temp == this) {
        return false;
      }
      // A value that leads back to this symbol - directly as in cyc = {cyc, 1}, or around a chain
      // of symbols - makes the walk below cycle. The temp != this test above only sees the case
      // where the value *is* the symbol, not the far more common one where it merely contains it,
      // and this query descends into lists and numeric-function arguments. Unlike an evaluation,
      // it has no recursion counter watching it, so the cycle ends as a StackOverflowError rather
      // than as a $RecursionLimit message.
      Set<ISymbol> visiting = NUMERIC_FUNCTION_GUARD.get();
      if (!visiting.add(this)) {
        return false;
      }
      try {
        return temp.isNumericFunction(true);
      } finally {
        visiting.remove(this);
      }
    }
    return false;
  }

  @Override
  public boolean isNumericConstant() {
    return isConstantAttribute();
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPolynomial(IAST variables) {
    if (variables.isAST0()) {
      return true;
    }
    // if (isConstant()) {
    // return true;
    // }
    ExprPolynomialRing ring = new ExprPolynomialRing(variables);
    return ring.isPolynomial(this);
    // return true;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPolynomial(IExpr variable) {
    return isPolynomial(F.list(variable));
    // if (variable == null) {
    // return true;
    // }
    // return this.equals(variable);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPolynomialOfMaxDegree(IExpr variable, long maxDegree) {
    return maxDegree != 0L || !this.equals(variable);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPolynomialStruct() {
    return ((fAttributes & CONSTANT) == CONSTANT) || isVariable();
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPositive() {
    if (isNumericFunction(true)) {
      IExpr temp = EvalEngine.get().evalN(this);
      if (temp.isReal() && temp.isPositive()) {
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isString(String str) {
    return fSymbolName.equals(str);
  }

  @Override
  // CPD-OFF value and rule handling on separate private fields
  public final boolean isStringIgnoreCase(String str) {
    return fSymbolName.equalsIgnoreCase(str);
  }

  @Override
  public final boolean isSymbolName(String name) {
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      if (fSymbolName.length() == 1) {
        return fSymbolName.equals(name);
      }
      return fSymbolName.equalsIgnoreCase(name);
    }
    return fSymbolName.equals(name);
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isValue(int method) {
    if ((method & ISymbol.TRIAL_EVALUATION) == ISymbol.TRIAL_EVALUATION) {
      if (hasAssignedSymbolValue()) {
        return true;
      }
    }
    if ((method & ISymbol.OWN_VALUES_PRESENT) == ISymbol.OWN_VALUES_PRESENT) {
      if (hasAssignedSymbolValue()) {
        return true;
      }
    }
    if ((method & ISymbol.SYMBOL_DEFINITION_PRESENT) == ISymbol.SYMBOL_DEFINITION_PRESENT) {
    // CPD-ON
      ensureRulesLoaded();
      if ((fRulesData != null && fRulesData.isDefinitionsPresent())) {
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isVariable(boolean polynomialQTest) {
    return ((fAttributes & (CONSTANT | NUMERICFUNCTION)) == NOATTRIBUTE)
        && this != S.ComplexInfinity && this != S.Indeterminate && this != S.DirectedInfinity
        && this != S.Infinity;
  }

  @Override
  public IExpr opposite() {
    if (hasNoValue()) {
      return F.Times(F.CN1, this);
    }
    return times(F.CN1);
  }

  @Override
  public IExpr plus(IExpr that) {
    if (hasNoValue() && this != that && !that.isPlusTimesPower()) {
      if (that.isZero()) {
        return this;
      }
      return F.Plus(this, that);
    }
    return ISymbol.super.plus(that);
  }

  /** {@inheritDoc} */
  @Override
  public final IPatternMatcher putDownRule(int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide, int priority, boolean packageMode) {
    ensureRulesLoaded();
    if (!packageMode) {
      if (isLocked(packageMode)) {
        throw new RuleCreationError(leftHandSide);
      }
      EvalEngine.get().addModifiedVariable(this);
    }
    if (fRulesData == null) {
      newRulesData(NO_SIZES);
    }
    if (leftHandSide.isAST(S.Options, 2)) {
      // the options are read for the rules of other symbols too, OptionsPattern(f)
      EvalEngine.incEpoch(epochs());
    } else {
      rulesChanged();
    }
    return fRulesData.putDownRule(setSymbol, equalRule, leftHandSide, rightHandSide, priority);
  }

  /** {@inheritDoc} */
  @Override
  public final IPatternMatcher putDownRule(int setSymbol, boolean equalRule,
      IPatternObject leftHandSide, IExpr rightHandSide, int priority, boolean packageMode) {
    ensureRulesLoaded();
    if (!packageMode) {
      if (isLocked(packageMode)) {
        throw new RuleCreationError(leftHandSide);
      }
      EvalEngine.get().addModifiedVariable(this);
    }
    if (fRulesData == null) {
      newRulesData(NO_SIZES);
    }
    rulesChanged();
    return fRulesData.putDownRule(setSymbol, equalRule, leftHandSide, rightHandSide, priority);
  }

  @Override
  public void putMessage(int setSymbol, String messageName, IStringX message) {
    ensureRulesLoaded();
    if (fRulesData == null) {
      newRulesData(NO_SIZES);
    }
    rulesChanged();
    fRulesData.getMessages().put(messageName, message);
  }

  /** {@inheritDoc} */
  @Override
  public boolean removeMessage(String messageName) {
    ensureRulesLoaded();
    if (fRulesData == null || fRulesData.getMessages().remove(messageName) == null) {
      return false;
    }
    rulesChanged();
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public final IPatternMatcher putUpRule(int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide) {
    return putUpRule(setSymbol, equalRule, leftHandSide, rightHandSide,
        IPatternMap.DEFAULT_RULE_PRIORITY);
  }

  /** {@inheritDoc} */
  @Override
  public final IPatternMatcher putUpRule(int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide, int priority) {
    ensureRulesLoaded();
    EvalEngine engine = EvalEngine.get();
    if (!engine.isPackageMode()) {
      if (isLocked(false)) {
        throw new RuleCreationError(leftHandSide);
      }

      engine.addModifiedVariable(this);
    }
    if (fRulesData == null) {
      newRulesData(NO_SIZES);
    }
    // an up-value is used by expressions with other heads, held ones among them
    EvalEngine.incEpoch(epochs());
    return fRulesData.putUpRule(setSymbol, equalRule, leftHandSide, rightHandSide);
  }

  private void readObject(java.io.ObjectInputStream stream)
      throws IOException, ClassNotFoundException {
    fSymbolName = stream.readUTF();
    fAttributes = stream.readInt();
    IExpr value = (IExpr) stream.readObject();
    if (value != null) {
      // a FormalSymbol refuses every assignment, and never has a value to restore
      assignValue(value, false);
    }
    int contextNumber = stream.readInt();
    switch (contextNumber) {
      case 1:
        fContext = Context.SYSTEM;
        break;
      case 2:
        fContext = Context.RUBI;
        break;
      case 3:
        fContext = Context.DUMMY;
        break;
      case 4:
        // written before the formal symbols moved to System`; readResolve() finds them by name
        fContext = Context.FORMAL;
        break;
      default:
        String contextName = stream.readUTF();
        fContext = EvalEngine.get().getContextPath().getContext(contextName);
        Symbol symbol = (Symbol) fContext.get(fSymbolName);
        if (symbol == null) {
          fContext.put(fSymbolName, this);
          symbol = this;
        } else {
          symbol.fAttributes = fAttributes;
          symbol.fValue = fValue;
          symbol.clearEvalFlags(DIRTY_FLAG_ASSIGNED_VALUE);
        }
        boolean hasDownRulesData = stream.readBoolean();
        if (hasDownRulesData) {
          symbol.fRulesData = (RulesData) stream.readObject();
        }
    }
  }

  // CPD-OFF value and rule handling on separate private fields
  public Object readResolve() {
    return fContext == Context.DUMMY ? this
        : fContext == Context.FORMAL ? F.HIDDEN_SYMBOLS_MAP.get(fSymbolName)
            : fContext.get(fSymbolName);
  }

  /** {@inheritDoc} */
  @Override
  public void readRules(java.io.ObjectInputStream stream)
      throws IOException, ClassNotFoundException {
    fSymbolName = stream.readUTF();
    fAttributes = stream.readInt();
    boolean hasDownRulesData = stream.readBoolean();
    if (hasDownRulesData) {
      fRulesData = (RulesData) stream.readObject();
    }
  }

  /** {@inheritDoc} */
  @Override
  public IExpr[] reassignSymbolValue(Function<IExpr, IExpr> function, ISymbol functionSymbol,
      EvalEngine engine) {
    IExpr assignedValue = hasAssignedSymbolValue() ? fValue : null;
    if (assignedValue != null) {
      IExpr[] result = new IExpr[2];
      result[0] = assignedValue;
      IExpr value = assignedValue;
      final boolean association = value.isAssociation();
      final boolean protectedValue = hasProtectedValue();
      if (association && (protectedValue || isEvalFlagOn(DIRTY_FLAG_ASSIGNED_VALUE))) {
        // The functions change an association in place, and this one may be known elsewhere: it
        // was assigned from outside - `b = a` gives both variables the same object - or it was
        // read since. The test used to be isAST(), which an association answers with false, so
        // it was never copied and AssociateTo(a, ...) changed b as well.
        value = ((IAssociation) value).copy();
      }
      IExpr calculatedResult = function.apply(value);
      if (calculatedResult.isPresent() && protectedValue && refusesNewValue(this, engine)) {
        // the new value is computed and returned, but the variable keeps its old one
        result[1] = calculatedResult;
        return result;
      }
      if (calculatedResult.isPresent()) {
        // a value function may keep the association it is told about
        final boolean handedOut = fValueFunction != null;
        assignValue(calculatedResult, false);
        if (association && calculatedResult == value && fValue == calculatedResult && !handedOut) {
          // Changed in place, and from here on nobody but this symbol has it: the next call may
          // change it again without a copy. That is why the caller gets a copy of its own - the
          // result of AssociateTo can be kept, and must not follow the variable afterwards.
          fEvalFlags &= ~DIRTY_FLAG_ASSIGNED_VALUE;
          result[1] = ((IAssociation) calculatedResult).copy();
        } else {
          result[1] = calculatedResult;
        }
        return result;
      }
      // The function could not work with the value and has said why. The message below is for a
      // symbol without a value; printed here as well, it told the user that a variable which has
      // a value has none.
      return null;
    }
    // `1` is not a variable with a value, so its value cannot be changed.
    Errors.printMessage(functionSymbol, "rvalue", F.list(this), engine);
    return null;
  }
  // CPD-ON

  /**
   * Print <code>Set::wrsym</code> if the value of <code>symbol</code> is protected: the functions
   * which change a value in place compute and return the new value, but do not assign it.
   *
   * @return <code>true</code> if the value must not be changed
   */
  static boolean refusesNewValue(ISymbol symbol, EvalEngine engine) {
    if (symbol.hasProtectedValue()) {
      // Symbol `1` is Protected.
      Errors.printMessage(S.Set, "wrsym", F.list(symbol), engine);
      return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr[] reassignSymbolValue(IASTMutable ast, ISymbol functionSymbol, EvalEngine engine) {
    IExpr assignedValue = hasAssignedSymbolValue() ? fValue : null;
    if (assignedValue != null) {
      IExpr[] result = new IExpr[2];
      result[0] = assignedValue;
      // if (fReferences > 0 && result[0].isAST()) {
      // result[0] = ((IAST) result[0]).copy();
      // }
      ast.set(1, result[0]);
      IExpr calculatedResult = engine.evaluate(ast); // F.binaryAST2(this, symbolValue, value));
      if (calculatedResult != null) {
        if (!refusesNewValue(this, engine)) {
          assignValue(calculatedResult, false);
        }
        result[1] = calculatedResult;
        return result;
      }
    }
    throw new ArgumentTypeException(functionSymbol.toString() + " - Symbol: " + toString()
        + " has no value! Reassignment with a new value is not possible");
  }

  /** {@inheritDoc} */
  @Override
  public final boolean removeRule(int setSymbol, boolean equalRule, IExpr leftHandSide,
      boolean packageMode) {
    ensureRulesLoaded();
    if (!packageMode) {
      // the value of a built-in $ symbol is kept in the engine, so it is never locked
      if (isLocked(packageMode) && !(leftHandSide.isSymbol() && isDollarSymbol())) {
        throw new RuleCreationError(leftHandSide);
      }

      EvalEngine.get().addModifiedVariable(this);
    }
    if (leftHandSide.isSymbol()) {
      clearValue(null);
      return true;
    } else if (fRulesData != null) {
      if (usedByOtherExpressions(fRulesData) || leftHandSide.isAST(S.Options, 2)) {
        EvalEngine.incEpoch(epochs());
      } else {
        rulesChanged();
      }
      return fRulesData.removeRule(setSymbol, equalRule, leftHandSide);
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public void setAttributes(int attributes) {
    if (isLocked()) {
      throw new RuleCreationError(this);
    }
    if ((fAttributes & TEMPORARY) != 0 && (attributes & TEMPORARY) == 0) {
      fContext.retainTemporary(this);
    }
    final boolean changed = fAttributes != attributes;
    fAttributes = attributes;
    if (changed) {
      // Block maps a dummy symbol to a global one with the same attributes again and again
      EvalEngine.incEpoch(epochs());
    }
    EvalEngine engine = EvalEngine.get();
    engine.addModifiedVariable(this);
  }

  /** {@inheritDoc} */
  @Override
  public void setDefaultValue(IExpr expr) {
    // special case for a general default value
    setDefaultValue(RulesData.DEFAULT_VALUE_INDEX, expr);
  }

  /** {@inheritDoc} */
  @Override
  public void setDefaultValue(int pos, IExpr expr) {
    ensureRulesLoaded();
    // default value at this position
    if (fRulesData == null) {
      newRulesData(NO_SIZES);
    }
    fRulesData.putDefaultValues(pos, expr);
  }

  @Override
  public void setRulesData(RulesData rd) {
    // load first, so that deferred built-in rules cannot overwrite `rd` later on
    ensureRulesLoaded();
    // a Block variable without rules is saved and restored as null, or as rules data which holds
    // only messages: no definition changed, the fixed points stay valid
    final boolean definitionsChanged =
        fRulesData != rd && ((fRulesData != null && fRulesData.isDefinitionsPresent())
            || (rd != null && rd.isDefinitionsPresent()));
    final boolean upRules = usedByOtherExpressions(fRulesData) || usedByOtherExpressions(rd);
    fRulesData = rd;
    if (definitionsChanged) {
      if (upRules) {
        EvalEngine.incEpoch(epochs());
      } else {
        rulesChanged();
      }
    }
  }

  @Override
  public IExpr times(IExpr that) {
    if (hasNoValue() && this != that && !that.isPlusTimesPower()) {
      if (that.isZero()) {
        return F.C0;
      }
      if (that.isOne()) {
        return this;
      }
      return F.Times(this, that);
    }
    return ISymbol.super.times(that);
  }

  @Override
  public String toMMA() {
    String str = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(fSymbolName);
    if (str != null) {
      return str;
    }
    return fSymbolName;
  }

  @Override
  public String toString() {
    final Context context = getContext();
    final String symbolName = getSymbolName();
    return ISymbol.toString(context, symbolName, EvalEngine.get());
  }

  /** {@inheritDoc} */
  @Override
  public IExpr variables2Slots(Map<IExpr, IExpr> map, Collection<IExpr> variableCollector) {
    UnaryVariable2Slot uv2s = new UnaryVariable2Slot(map, variableCollector);
    return uv2s.apply(this);
  }

  private void writeObject(java.io.ObjectOutputStream stream) throws java.io.IOException {
    ensureRulesLoaded();
    stream.writeUTF(fSymbolName);
    stream.writeInt(fAttributes);
    stream.writeObject(fValue);
    if (fContext.equals(Context.SYSTEM)) {
      stream.writeInt(1);
    } else if (fContext.equals(Context.RUBI)) {
      stream.writeInt(2);
    } else if (fContext.equals(Context.DUMMY)) {
      stream.writeInt(3);
    } else {
      stream.writeInt(0);
      stream.writeUTF(fContext.getContextName());
      if (fRulesData == null) {
        stream.writeBoolean(false);
      } else {
        stream.writeBoolean(true);
        stream.writeObject(fRulesData);
      }
    }
  }

  private Object writeReplace() {
    return optional();
  }

  /** {@inheritDoc} */
  @Override
  public boolean writeRules(java.io.ObjectOutputStream stream) throws java.io.IOException {
    ensureRulesLoaded();
    stream.writeUTF(fSymbolName);
    stream.writeInt(fAttributes);
    // if (!containsRules()) {
    // return false;
    // }
    if (fRulesData == null) {
      stream.writeBoolean(false);
    } else {
      stream.writeBoolean(true);
      stream.writeObject(fRulesData);
    }
    return true;
  }
}
