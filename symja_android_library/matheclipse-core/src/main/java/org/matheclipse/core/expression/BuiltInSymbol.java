package org.matheclipse.core.expression;

import java.io.IOException;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCorePredicateEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractPredicateEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractSymbolEvaluator;
import org.matheclipse.core.eval.interfaces.ICoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IRealConstant;
import org.matheclipse.core.eval.interfaces.ISetValueEvaluator;
import org.matheclipse.core.eval.interfaces.ISymbolEvaluator;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBooleanFormula;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComparatorFunction;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPredicate;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.parser.client.ParserConfig;

/**
 * A concrete implementation of {@link IBuiltInSymbol} for system-defined functions.
 * <p>
 * The {@code BuiltInSymbol} class represents core Symja functions (e.g., {@code Sin}, {@code Plus},
 * {@code Integrate}) that are implemented directly in Java for performance. Unlike a standard
 * {@link Symbol}, which evaluates via pattern-matching rules, a {@code BuiltInSymbol} holds a
 * reference to an {@link IFunctionEvaluator}.
 * </p>
 *
 * <h3>1. Performance Optimization</h3>
 * <p>
 * This class is designed for speed:
 * </p>
 * <ul>
 * <li><b>Direct Delegation:</b> The {@link #evalBuiltinStep(IAST, EvalEngine)} method delegates
 * directly to the associated {@code IFunctionEvaluator}, bypassing the overhead of looking up and
 * matching {@code DownValues} rules.</li>
 * <li><b>Ordinal IDs:</b> Each built-in symbol is assigned a unique integer {@code ordinal}. This
 * allows for fast switch-case dispatching and array lookups inside the evaluation engine.</li>
 * <li><b>Singleton Identity:</b> Built-in symbols are singletons. Serialization is handled via
 * {@link #readResolve()} to ensure that deserialized instances map back to the unique static
 * instances in the {@code S} class.</li>
 * </ul>
 *
 * <h3>2. Evaluation Mechanism</h3>
 * <p>
 * When the engine encounters a function call like {@code Sin[x]}:
 * </p>
 * <ol>
 * <li>It identifies the head {@link S#Sin} as a {@code BuiltInSymbol}.</li>
 * <li>It calls {@code Sin.evaluate(ast, engine)}.</li>
 * <li>This invokes {@code org.matheclipse.core.builtin.function.Sin#evaluate()}, which executes the
 * compiled Java logic.</li>
 * </ol>
 *
 * <h3>3. Usage Examples</h3>
 *
 * <h4>Accessing Built-Ins</h4>
 * 
 * <pre>
 * // Access the standard symbol for Sine
 * IBuiltInSymbol sin = S.Sin;
 *
 * // Check its ordinal ID
 * int id = sin.ordinal();
 *
 * // Retrieve its Java evaluator
 * IFunctionEvaluator evaluator = sin.getEvaluator();
 * </pre>
 *
 * <h4>Defining a Predicate</h4>
 * 
 * <pre>
 * // BuiltInSymbol can also wrap simple predicates
 * S.IntegerQ.setPredicateQ(x -> x.isInteger());
 * </pre>
 *
 * @see org.matheclipse.core.interfaces.IBuiltInSymbol
 * @see org.matheclipse.core.expression.Symbol
 * @see org.matheclipse.core.expression.S
 */
public class BuiltInSymbol extends Symbol implements IBuiltInSymbol {

  /**
   * A built-in constant like <code>Pi</code> is not protected inside a <code>Block</code> which
   * has it as a variable.
   */
  @Override
  public boolean hasProtectedAttribute() {
    // these two take definitions in a kernel. The value of a $ symbol is kept per engine, but its
    // rules and attributes are not, and Derivative holds the derivatives of the built-ins. This
    // is no attribute, because the symbol exists before a server sets Config.SHARED_JVM
    return isProtectedByAttribute()
        || (Config.SHARED_JVM && (isDollarSymbol() || this == S.Derivative));
  }

  /**
   * The value of a <code>$</code> symbol is kept per engine, see {@link #assignValue(IExpr,
   * boolean)}, so every engine of a {@link Config#SHARED_JVM} may change its own value.
   */
  @Override
  public boolean hasProtectedValue() {
    return isDollarSymbol() ? isProtectedByAttribute() : hasProtectedAttribute();
  }

  private boolean isProtectedByAttribute() {
    final int attributes = getAttributes();
    if ((attributes & PROTECTED) != PROTECTED) {
      return false;
    }
    return (attributes & CONSTANT) != CONSTANT || !EvalEngine.isBlockUnprotected(this);
  }


  private static class DummyEvaluator extends AbstractSymbolEvaluator implements ISymbolEvaluator {

    /**
     * Causes the current thread to wait until the INIT_THREAD has initialized the Integrate()
     * rules.
     */
    @Override
    public void await() throws InterruptedException {
      F.await();
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // do nothing because of dummy evaluator
    }
  }

  private static final class PredicateEvaluator extends AbstractPredicateEvaluator
      implements IPredicate {
    final Predicate<IExpr> predicate;

    public PredicateEvaluator(Predicate<IExpr> predicate) {
      this.predicate = predicate;
    }

    @Override
    public boolean evalArg1Boole(IExpr arg1, EvalEngine engine) {
      return predicate.test(arg1);
    }

    /** {@inheritDoc} */
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return predicate.test(ast.arg1()) ? S.True : S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }
  }

  /** */
  private static final long serialVersionUID = -4991038487281911261L;

  public static final DummyEvaluator DUMMY_EVALUATOR = new DummyEvaluator();

  /**
   * The evaluation class of this built-in-function.
   */
  private transient IFunctionEvaluator fEvaluator;

  private transient int fOrdinal;

  /**
   * The name of the generated <code>*Rules</code> class which defines the built-in rules of this
   * symbol, or <code>null</code> if the rules are already installed (or if this symbol has no
   * generated rules at all).
   *
   * <p>
   * The field is <code>volatile</code> and is reset to <code>null</code> only after the rules were
   * installed, so that a thread which reads <code>null</code> also sees the installed rules.
   *
   * @see #setDeferredRules(String)
   */
  private transient volatile String fDeferredRulesClass;

  /**
   * The thread which currently initializes the class named by {@link #fDeferredRulesClass}. Only
   * read and written while the monitor of this symbol is held.
   */
  private transient Thread fDeferredRulesLoader;

  public BuiltInSymbol(final String symbolName, int ordinal) {
    super(symbolName, Context.SYSTEM);
    fEvaluator = DUMMY_EVALUATOR;
    fOrdinal = ordinal;
    if ((symbolName.charAt(0) != '$') || ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      fAttributes = Config.BUILTIN_PROTECTED;
    }
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr assignedValue() {
    if (isDollarSymbol()) {
      IExpr dollarValue = EvalEngine.get().getDollarValue(this);
      if (dollarValue.isPresent()) {
        return dollarValue;
      }
      return null;
    }
    return super.assignedValue();
  }

  /**
   * The value a <code>$</code> symbol has before <code>AppendTo</code> and its relatives change it:
   * the one assigned in this engine, or else the evaluator's own answer when the symbol can be
   * assigned. <code>$Path</code> is a list whether or not a program has set it, and
   * <code>AppendTo[$Path, dir]</code> has to extend that list.
   *
   * @return <code>null</code> when the symbol has no value to change
   */
  private IExpr dollarValueToChange(EvalEngine engine) {
    IExpr value = assignedValue();
    if (value == null && fEvaluator instanceof ISetValueEvaluator) {
      value = engine.evaluate(this);
      if (value == null || !value.isPresent() || value == this) {
        value = null;
      }
    }
    return value;
  }

  /** Store the changed value of a <code>$</code> symbol the way an assignment would. */
  private boolean assignDollarValue(IExpr value, EvalEngine engine) {
    if (fEvaluator instanceof ISetValueEvaluator) {
      return ((ISetValueEvaluator) fEvaluator).evaluateSet(value, false, engine).isPresent();
    }
    assignValue(value, false);
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr[] reassignSymbolValue(java.util.function.Function<IExpr, IExpr> function,
      ISymbol functionSymbol, EvalEngine engine) {
    if (!isDollarSymbol()) {
      return super.reassignSymbolValue(function, functionSymbol, engine);
    }
    // the value of a $ symbol lives in the engine, not in this object, so the inherited version
    // never found it and answered "not a variable with a value"
    IExpr oldValue = dollarValueToChange(engine);
    if (oldValue != null) {
      // isASTOrAssociation(): an association does not answer isAST(), and it is the one value the
      // functions change in place
      IExpr newValue =
          function.apply(oldValue.isASTOrAssociation() ? ((IAST) oldValue).copy() : oldValue);
      if (newValue.isNIL()) {
        // the function has said what is wrong with the value, see Symbol#reassignSymbolValue()
        return null;
      }
      if (assignDollarValue(newValue, engine)) {
        return new IExpr[] {oldValue, newValue};
      }
    }
    // `1` is not a variable with a value, so its value cannot be changed.
    Errors.printMessage(functionSymbol, "rvalue", F.list(this), engine);
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr[] reassignSymbolValue(IASTMutable ast, ISymbol functionSymbol, EvalEngine engine) {
    if (!isDollarSymbol()) {
      return super.reassignSymbolValue(ast, functionSymbol, engine);
    }
    IExpr oldValue = dollarValueToChange(engine);
    if (oldValue != null) {
      ast.set(1, oldValue);
      IExpr newValue = engine.evaluate(ast);
      if (newValue != null && assignDollarValue(newValue, engine)) {
        return new IExpr[] {oldValue, newValue};
      }
    }
    // `1` is not a variable with a value, so its value cannot be changed.
    Errors.printMessage(functionSymbol, "rvalue", F.list(this), engine);
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public boolean hasAssignedSymbolValue() {
    if (isDollarSymbol()) {
      // the value is kept in the engine, see #assignValue(IExpr, boolean)
      return EvalEngine.get().getDollarValue(this).isPresent();
    }
    return super.hasAssignedSymbolValue();
  }

  /** {@inheritDoc} */
  @Override
  public void clearValue(IExpr resetValue) {
    if (isDollarSymbol()) {
      EvalEngine.get().engineStateChanged();
      if (resetValue == null) {
        EvalEngine.get().removeDollarValue(this);
      } else {
        EvalEngine.get().setDollarValue(this, resetValue);
      }
      return;
    }
    super.clearValue(resetValue);
  }

  /** {@inheritDoc} */
  @Override
  public final void assignValue(final IExpr value, boolean setDelayed) {
    if (isDollarSymbol()) {
      EvalEngine.get().engineStateChanged();
      EvalEngine.get().setDollarValue(this, value);
    } else {
      super.assignValue(value, setDelayed);
    }
  }

  /** {@inheritDoc} */
  @Override
  public final void clearAll(EvalEngine engine) {
    if (isDollarSymbol()) {
      if (Config.SHARED_JVM) {
        // the value of this engine; the attributes and rules belong to all engines
        clearValue(null);
      } else {
        clear(engine);
      }
      return;
    }
    if (Config.FUZZ_TESTING) {
      // Cannot assign to raw object `1`.
      throw new NullPointerException();
    }
    // clear(engine);
    // fAttributes = NOATTRIBUTE;
  }

  /** {@inheritDoc} */
  @Override
  public final void clearAttributes(final int attributes) {
    if (Config.FUZZ_TESTING) {
      // Cannot assign to raw object `1`.
      throw new NullPointerException();
    }
    super.clearAttributes(attributes);
  }

  @Override
  public int compareTo(IExpr expr) {
    if (expr instanceof BuiltInSymbol) {
      final int ordinal = ((BuiltInSymbol) expr).fOrdinal;
      return fOrdinal < ordinal ? -1 : fOrdinal == ordinal ? 0 : 1;
    }
    return super.compareTo(expr);
  }

  /** {@inheritDoc} */
  @Override
  public final RulesData createRulesData(int[] sizes) {
    ensureRulesLoaded();
    RulesData rulesData = fRulesData;
    return rulesData != null ? rulesData : newRulesData(sizes);
  }

  /**
   * Install the built-in rules of this symbol, if they were deferred by
   * {@link #setDeferredRules(String)} and are not loaded yet.
   *
   * <p>
   * This method is called before every access to the rules of a symbol, so the common case -
   * nothing to load - must not take a lock. Only the first access to one of the few symbols with
   * deferred rules enters {@link #loadDeferredRules()}.
   */
  @Override
  protected final void ensureRulesLoaded() {
    if (fDeferredRulesClass == null) {
      return;
    }
    loadDeferredRules();
  }

  @Override
  protected final boolean isLoadingRules() {
    return fDeferredRulesClass != null && fDeferredRulesLoader == Thread.currentThread();
  }

  /**
   * Initialize the generated <code>*Rules</code> class of this symbol. The generated classes
   * install their rules as a side effect of their class initializer (see <code>F.IInit()</code> and
   * <code>F.ISet()</code>), so initializing the class <i>is</i> installing the rules.
   *
   * <p>
   * The class initializer calls back into <code>putDownRule()</code> of this symbol, which enters
   * this method again on the same thread. {@link #fDeferredRulesLoader} ends that recursion without
   * publishing the half-installed rules to other threads.
   */
  private synchronized void loadDeferredRules() {
    final String className = fDeferredRulesClass;
    if (className == null || fDeferredRulesLoader == Thread.currentThread()) {
      // another thread installed the rules already, or this is a re-entrant call from the class
      // initializer running on this thread
      return;
    }
    fDeferredRulesLoader = Thread.currentThread();
    try {
      Class.forName(className, true, BuiltInSymbol.class.getClassLoader());
      if (this == S.Derivative) {
        org.matheclipse.core.reflection.system.Derivative.rulesInstalled(fRulesData);
      }
    } catch (ClassNotFoundException | LinkageError e) {
      throw new IllegalStateException(
          "Cannot load the built-in rules " + className + " of symbol " + fSymbolName, e);
    } finally {
      fDeferredRulesLoader = null;
      // publish last: a thread which reads null in ensureRulesLoaded() sees the installed rules
      fDeferredRulesClass = null;
    }
  }

  /** {@inheritDoc} */
  @Override
  public final boolean equals(final Object obj) {
    return this == obj;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr.COMPARE_TERNARY equalTernary(IExpr arg2, EvalEngine engine) {
    if (isIndeterminate() || arg2.isIndeterminate()) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    if (this == arg2) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }

    if (isTrue()) {
      if (arg2.isFalse()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
    } else if (isFalse()) {
      if (arg2.isTrue()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
    }
    if (isConstantAttribute() && arg2.isConstantAttribute()) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }
    return super.equalTernary(arg2, engine);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(EvalEngine engine) {
    if (fEvaluator instanceof ISymbolEvaluator) {
      IExpr assignedValue = F.NIL;
      if (engine.isNumericMode()) {
        if (engine.isArbitraryMode()) {
          assignedValue = ((ISymbolEvaluator) fEvaluator).apfloatEval(this, engine);
          if (assignedValue instanceof ApfloatNum && isConstantAttribute()) {
            // the value of a constant like Pi adds no error to a calculation
            assignedValue = ((ApfloatNum) assignedValue).asExact();
          }
        } else {
          assignedValue = ((ISymbolEvaluator) fEvaluator).numericEval(this, engine);
        }
      }
      if (assignedValue.isPresent()) {
        return assignedValue;
      }
      assignedValue = ((ISymbolEvaluator) fEvaluator).evaluate(this, engine);
      if (assignedValue.isPresent()) {
        return assignedValue;
      }
    }
    // one read of the value: see Symbol#evaluate(EvalEngine)
    IExpr rightHandSide = hasAssignedSymbolValue() ? assignedValue() : null;
    if (rightHandSide != null) {
      return ISymbol.evalAssignedValue(rightHandSide,
          isEvalFlagOn(SETDELAYED_FLAG_ASSIGNED_VALUE), engine);
    }
    return F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr evaluateHead(IAST ast, EvalEngine engine) {
    // A built-in symbol without an own value evaluates to itself, so the head of `ast` cannot
    // change and the whole head evaluation - one evalLoop() entry for every evaluated expression -
    // is skipped. Built-in symbols are protected, so only an own value assigned in package mode can
    // make the head evaluate to something else.
    // A symbol evaluator which computes the value of the symbol (for example `Thick` evaluates to
    // `Thickness(Large)`) is an own value too, so `Thick(2)` becomes `Thickness(Large)(2)`.
    if (isConstantAttribute()) {
      return F.NIL;
    }
    return (hasAssignedSymbolValue()
        || (fEvaluator instanceof ISymbolEvaluator && fEvaluator != DUMMY_EVALUATOR))
            ? super.evaluateHead(ast, engine)
            : F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public final IFunctionEvaluator getEvaluator() {
    return fEvaluator;
  }

  /** {@inheritDoc} */
  @Override
  public final int hashCode() {
    return fOrdinal;
  }

  @Override
  protected CharSequence internalJavaStringAsFactoryMethod() {
    if (Config.RUBI_CONVERT_SYMBOLS && fOrdinal >= 1) {
      if (Config.RUBI_CONVERT_SYMBOLS && "C".equals(fSymbolName)) {
        return new StringBuilder(fSymbolName).append("Symbol");
      }
      return fSymbolName;
    }
    return super.internalJavaStringAsFactoryMethod();
  }

  @Override
  public final COMPARE_TERNARY isAlgebraic() {
    if (isRealConstant()) {
      return ((IRealConstant) fEvaluator).isAlgebraic();
    }
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isAutomatic() {
    return this == S.Automatic;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isBooleanFormulaSymbol() {
    return fEvaluator instanceof IBooleanFormula;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isComparatorFunctionSymbol() {
    return fEvaluator instanceof IComparatorFunction;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isCoreFunctionSymbol() {
    return fEvaluator instanceof ICoreFunctionEvaluator;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isDollarSymbol() {
    return fSymbolName.startsWith("$");
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isE() {
    return this == S.E;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isFalse() {
    return this == S.False;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isHoldOrHoldFormOrDefer() {
    return this == S.Defer || this == S.Hold || this == S.HoldComplete || this == S.HoldForm;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isIndeterminate() {
    return this == S.Indeterminate;
  }

  @Override
  public final COMPARE_TERNARY isIrrational() {
    if (isRealConstant()) {
      return ((IRealConstant) fEvaluator).isIrrational();
    }
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  @Override
  public final boolean isNegative() {
    if (isRealConstant()) {
      return ((IRealConstant) fEvaluator).isNegative();
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isNone() {
    return this == S.None;
  }

  @Override
  public final boolean isNonNegative() {
    return isRealConstant() ? ((IRealConstant) fEvaluator).isNonNegative() : false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isPi() {
    return this == S.Pi;
  }

  @Override
  public final boolean isPositive() {
    return isRealConstant() ? ((IRealConstant) fEvaluator).isPositive() : false;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isPredicateFunctionSymbol() {
    return fEvaluator instanceof IPredicate;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isRealConstant() {
    return fEvaluator instanceof IRealConstant;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isSymbolID(int... ids) {
    for (int i = 0; i < ids.length; i++) {
      if (fOrdinal == ids[i]) {
        return true;
      }
    }
    return false;
  }

  @Override
  public final COMPARE_TERNARY isTranscendental() {
    if (isRealConstant()) {
      return ((IRealConstant) fEvaluator).isTranscendental();
    }
    return COMPARE_TERNARY.UNDECIDABLE;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isTrue() {
    return this == S.True;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean isUndefined() {
    return this == S.Undefined;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr mapConstantDouble(DoubleFunction<IExpr> function) {
    if (fEvaluator instanceof IRealConstant) {
      double value = ((IRealConstant) fEvaluator).evalReal();
      if (value < Integer.MAX_VALUE && value > Integer.MIN_VALUE) {
        return function.apply(value);
      }
    }
    return F.NIL;
  }

  /** {@inheritDoc} */
  @Override
  public boolean ofQ(EvalEngine engine, IExpr... args) {
    if (args.length == 1) {
      if (fEvaluator instanceof AbstractCorePredicateEvaluator) {
        // evaluate a core function (without no rule definitions)
        final AbstractCorePredicateEvaluator coreFunction =
            (AbstractCorePredicateEvaluator) getEvaluator();
        return coreFunction.evalArg1Boole(args[0], engine);
      }
    }
    return super.ofQ(engine, args);
  }

  /** {@inheritDoc} */
  @Override
  public final int ordinal() {
    return fOrdinal;
  }

  private void readObject(java.io.ObjectInputStream stream) throws IOException {
    fOrdinal = stream.readInt();
  }

  @Override
  public Object readResolve() {
    return S.symbol(fOrdinal);
  }

  /** {@inheritDoc} */
  @Override
  public final void setAttributes(final int attributes) {
    super.setAttributes(attributes | Config.BUILTIN_PROTECTED);
  }

  /**
   * Defer the built-in rules of this symbol to the class initializer of <code>className</code>. The
   * class is initialized on the first access to the rules of this symbol.
   *
   * <p>
   * Loading all generated <code>*Rules</code> classes eagerly costs about 50 milliseconds during
   * start-up, although a typical session only needs the rules of a handful of symbols.
   *
   * @param className the fully qualified name of the generated <code>*Rules</code> class
   * @see org.matheclipse.core.reflection.system.rules.AutomaticRules#initialize()
   */
  public final void setDeferredRules(final String className) {
    fDeferredRulesClass = className;
  }

  /** {@inheritDoc} */
  @Override
  public final void setEvaluator(final IFunctionEvaluator evaluator) {
    evaluator.setUp(this);
    if (evaluator instanceof org.matheclipse.core.eval.interfaces.IObjectArithmetic) {
      org.matheclipse.core.eval.interfaces.IObjectArithmetic.Registry.markRegistered(this);
    }
    fEvaluator = evaluator;
  }

  /** {@inheritDoc} */
  @Override
  public final void setPredicateQ(final Predicate<IExpr> predicate) {
    fEvaluator = new PredicateEvaluator(predicate);
  }

  private void writeObject(java.io.ObjectOutputStream stream) throws java.io.IOException {
    stream.writeInt(fOrdinal);
  }
}
