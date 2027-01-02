package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.PrintStream;
import java.io.Serializable;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.concurrent.NotThreadSafe;
import org.apache.logging.log4j.Level;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatInterruptedException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.internal.BackingStorageException;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.builtin.Arithmetic;
import org.matheclipse.core.convert.ApcomplexField;
import org.matheclipse.core.convert.ApfloatField;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.FlowControlException;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.eval.exception.ExitException;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IFastFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IOperatorEvaluator;
import org.matheclipse.core.eval.interfaces.ISetValueEvaluator;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.eval.util.AwtSupport;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.expression.ASTAssociation;
import org.matheclipse.core.expression.AbstractAST;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.AbstractAST.NILPointer;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.BuiltInSymbol;
import org.matheclipse.core.expression.BuiltinFunctionCalls;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.CenteredIntervalSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.OptionsPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.RepeatedPattern;
import org.matheclipse.core.expression.Symbol;
import org.matheclipse.core.expression.UniformFlags;
import org.matheclipse.core.integrate.rubi.UtilityFunctionCtors;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.EvalFlags.Group;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IAtomicEvaluate;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IEvalStepListener;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.parser.ExprParserFactory;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcherAndEvaluator;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.core.visit.ModuleReplaceAll;
import org.matheclipse.core.visit.VisitorReplaceEvalf;
import org.matheclipse.external.apfloat.ApfloatFastHelper;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.external.apfloat.ApfloatTolerance;
import org.matheclipse.core.sympy.core.traversal.Traversal;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.math.MathException;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import edu.jas.kern.PreemptingException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.annotation.Nonnull;

/**
 * The <b>EvalEngine</b> is the central processor for evaluating mathematical expressions within the
 * Symja computer algebra system. It manages the entire lifecycle of the evaluation process, acting
 * as the context holder for symbol definitions, recursion limits, numeric precision settings, and
 * evaluation history.
 *
 * <h3>Core Architecture</h3>
 * <p>
 * The engine operates on the fundamental data structure {@link IExpr} (Interface for Expressions).
 * It implements the "evaluation loop" common to symbolic algebra systems:
 * </p>
 * <ol>
 * <li><b>Head Evaluation:</b> Determines the head of an expression (e.g., the symbol
 * <code>Plus</code> in <code>Plus(1, 2)</code>) and retrieves its associated rules or
 * {@link IFunctionEvaluator}.</li>
 * <li><b>Argument Evaluation:</b> Recursively evaluates arguments based on the head's attributes
 * (e.g., {@link ISymbol#HOLDALL} prevents argument evaluation).</li>
 * <li><b>Transformation:</b> Applies built-in logic or pattern-matching rules (DownValues,
 * UpValues) to transform the expression until a fixed point is reached (no further rules
 * apply).</li>
 * </ol>
 *
 * <h3>Thread Context & Lifecycle</h3>
 * <p>
 * The <code>EvalEngine</code> is designed to be thread-local. A unique instance is associated with
 * the current executing thread to ensure that evaluation state (like local variables in a
 * {@link S#Block} or recursion depth) is isolated.
 * </p>
 * <ul>
 * <li>Use {@link #get()} to retrieve the engine instance for the current thread.</li>
 * <li>Use {@link #remove()} to clean up the thread-local variable when the thread finishes
 * work.</li>
 * </ul>
 *
 * <h3>Numeric & Symbolic Modes</h3>
 * <p>
 * The engine can switch between symbolic and numeric modes.
 * </p>
 * <ul>
 * <li><b>Symbolic Mode (Default):</b> Exact arithmetic is used (e.g., <code>1/2 + 1/3</code>
 * results in <code>5/6</code>).</li>
 * <li><b>Numeric Mode:</b> When triggered (e.g., via {@link S#N}), the engine performs calculations
 * using floating-point arithmetic. It supports both standard machine precision
 * (<code>double</code>) and arbitrary precision using the <code>Apfloat</code> library. See
 * {@link #setNumericMode(boolean, long, int)}.</li>
 * </ul>
 *
 * <h3>Usage Examples</h3>
 *
 * <h4>1. Basic Parsing and Evaluation</h4>
 * 
 * <pre>
 * // 1. Get the engine for the current thread
 * EvalEngine engine = EvalEngine.get();
 *
 * // 2. Parse a string expression (e.g., derivative of x^2)
 * IExpr ast = engine.parse("D(x^2, x)");
 *
 * // 3. Evaluate the Abstract Syntax Tree (AST)
 * IExpr result = engine.evaluate(ast);
 *
 * // 4. Print the result
 * System.out.println(result.toString()); // Output: 2*x
 * </pre>
 *
 * <h4>2. Numeric Evaluation (Machine Precision)</h4>
 * 
 * <pre>
 * EvalEngine engine = EvalEngine.get();
 * IExpr expr = F.Sin(F.num(1.5)); // Sin(1.5)
 *
 * // Evaluate to a Java double
 * double value = engine.evalf(expr);
 * </pre>
 *
 * <h4>3. Arbitrary Precision</h4>
 * 
 * <pre>
 * EvalEngine engine = EvalEngine.get();
 * // Evaluate Pi to 50 significant digits
 * IExpr piN = engine.evalN(S.Pi, 50);
 * System.out.println(piN.toString());
 * </pre>
 *
 * <h4>4. Defining Variables</h4>
 * 
 * <pre>
 * EvalEngine engine = EvalEngine.get();
 * // Define x = 42 globally
 * F.symbol("x").assignValue(F.ZZ(42), false);
 *
 * IExpr res = engine.evaluate("x + 10");
 * System.out.println(res.toString()); // Output: 52
 * </pre>
 *
 * <h3>Constraints & Safety</h3>
 * <p>
 * To prevent runaway calculations (e.g., infinite recursion or massive memory usage), the engine
 * enforces several limits:
 * </p>
 * <ul>
 * <li>{@link #setRecursionLimit(int)}: Max depth of the evaluation stack.</li>
 * <li>{@link #setIterationLimit(int)}: Max length of one evaluation chain (rewrites of the same
 * expression); loops are not counted.</li>
 * <li>{@link #evalTimeConstrained(IExpr, long)}: Aborts evaluation if it exceeds a specified time
 * duration.</li>
 * </ul>
 *
 * @see org.matheclipse.core.expression.F
 * @see org.matheclipse.core.interfaces.IExpr
 * @see org.matheclipse.core.interfaces.IAST
 * @see org.matheclipse.core.builtin.IOFunctions
 */
@NotThreadSafe
public class EvalEngine implements Serializable {
  /**
   * The times of the last changes of the definitions which a group of engines can see, on the scale
   * of {@link #EPOCH_CLOCK}. The times only grow.
   */
  public static final class DefinitionEpochs {
    /** The last change of any kind. */
    private final AtomicLong last = new AtomicLong(1L);

    /**
     * The last change which can make any expression evaluate differently: a rule, an attribute, a
     * system setting, the value of a built-in symbol, or the own value of a symbol which a
     * condition has read. {@link #last} also moves for the own value of an ordinary variable (see
     * {@link EvalEngine#incValueEpoch(DefinitionEpochs)}), but such a change only matters to an
     * expression in which the variable occurs, so a fixed point stamped since the last hard change
     * stays one if none of its symbols has a newer value, see
     * {@link EvalEngine#isFixedPoint(IAST, boolean)}.
     */
    private final AtomicLong hard = new AtomicLong(1L);
  }

  /**
   * The changes of the symbols which all engines share, those of <code>System`</code> and of the
   * packages, and of the settings of the system.
   */
  private static final DefinitionEpochs SHARED_EPOCHS = new DefinitionEpochs();

  /** All changes, those of the <code>Global`</code> symbols of every engine included. */
  private static final DefinitionEpochs ALL_EPOCHS = new DefinitionEpochs();

  /**
   * The number of threads which run {@link #withDeferredEpoch(Runnable)}. While it is zero
   * {@link #incEpoch()} does not look at {@link #EPOCH_DEFERRAL}.
   */
  private static final AtomicInteger EPOCH_DEFERRING_THREADS = new AtomicInteger();

  /**
   * For a thread which runs {@link #withDeferredEpoch(Runnable)}: one flag, set when the thread
   * made a change which moves the epoch. <code>null</code> for every other thread.
   */
  private static final ThreadLocal<boolean[]> EPOCH_DEFERRAL = new ThreadLocal<boolean[]>();

  /**
   * A fixed point stamp is the epoch shifted left by this, with the numeric modes in which the
   * expression is a fixed point and {@link #STAMP_VARIABLES_KNOWN} in the low bits, and above them
   * the engine which wrote it, {@link #STAMP_ENGINE_MASK}. The numeric mode is recorded in the stamp
   * instead of moving the epoch whenever an engine switches it.
   */
  private static final int STAMP_EPOCH_SHIFT = 19;

  /** The bits of a fixed point stamp which name the engine that wrote it. */
  private static final long STAMP_ENGINE_MASK = 0xFFFFL << 3;

  /**
   * Orders the changes of definitions, which move {@link DefinitionEpochs}, and the changes of the
   * state of an engine, which move only its {@link #fStateEpoch}.
   */
  private static final AtomicLong EPOCH_CLOCK = new AtomicLong(1L);

  private static final AtomicInteger STAMP_ENGINE_COUNTER = new AtomicInteger();

  /**
   * Identifies this engine in the fixed point stamps it writes. An expression can be shared by
   * several engines, like the constants of {@link F}, and what is a fixed point under the
   * assumptions of one engine may evaluate to something else in another one.
   */
  private transient final long fStampEngine =
      ((long) STAMP_ENGINE_COUNTER.incrementAndGet() << 3) & STAMP_ENGINE_MASK;

  /**
   * The epoch of the last change of the state of this engine which can make an expression evaluate
   * to something else, such as new assumptions or another working precision, see
   * {@link #engineStateChanged()}.
   */
  private transient long fStateEpoch = 0L;

  /**
   * The bindings for which the condition of a rule (keyed by its right-hand side) failed during the
   * outermost replacement in progress, see {@link #beginFailedConditions()}.
   */
  private transient java.util.IdentityHashMap<IExpr, java.util.Set<IAST>> fFailedConditions =
      null;

  /**
   * Start remembering failed rule conditions, if no replacement does already.
   *
   * @return <code>true</code> if this call started it and has to call
   *         {@link #endFailedConditions()}
   */
  public final boolean beginFailedConditions() {
    if (fFailedConditions != null) {
      return false;
    }
    fFailedConditions = new java.util.IdentityHashMap<IExpr, java.util.Set<IAST>>();
    return true;
  }

  public final void endFailedConditions() {
    fFailedConditions = null;
  }

  /** Did the condition of the rule with right-hand side <code>rhs</code> fail for these bindings? */
  public final boolean isFailedCondition(IExpr rhs, IAST bindings) {
    if (fFailedConditions == null) {
      return false;
    }
    java.util.Set<IAST> failed = fFailedConditions.get(rhs);
    return failed != null && failed.contains(bindings);
  }

  public final void addFailedCondition(IExpr rhs, IAST bindings) {
    if (fFailedConditions != null) {
      fFailedConditions.computeIfAbsent(rhs, k -> new java.util.HashSet<IAST>()).add(bindings);
    }
  }

  /** Nesting depth of the scopes of {@link #isConditionScope()}. */
  private transient int fConditionDepth = 0;

  private static final long STAMP_SYMBOLIC_MODE = 1L;

  private static final long STAMP_NUMERIC_MODE = 2L;

  /**
   * {@link AbstractAST#getStampedVariables()} are the variables of the expression. The bit is part
   * of the stamp because every change of the expression clears the stamp.
   */
  private static final long STAMP_VARIABLES_KNOWN = 4L;

  /** The smallest list which remembers its variables. */
  private static final int MIN_STAMPED_VARIABLES_SIZE = 16;

  /** The most variables a list remembers. */
  private static final int MAX_STAMPED_VARIABLES = 16;

  /** The variables found in an expression, up to {@link #MAX_STAMPED_VARIABLES}. */
  private static final class VariableCollector {
    private final ISymbol[] variables = new ISymbol[MAX_STAMPED_VARIABLES];

    private int size = 0;

    private boolean overflow = false;

    private void add(final ISymbol symbol) {
      if (overflow) {
        return;
      }
      for (int i = 0; i < size; i++) {
        if (variables[i] == symbol) {
          return;
        }
      }
      if (size == MAX_STAMPED_VARIABLES) {
        overflow = true;
      } else {
        variables[size++] = symbol;
      }
    }

    private void addAll(final ISymbol[] symbols) {
      for (ISymbol symbol : symbols) {
        add(symbol);
      }
    }
  }

  public static class OptionsResult {
    public IAST result;
    public int argSize;
    public IExpr[] options;

    public OptionsResult(IAST ast, int argSize, IExpr[] options) {
      this.result = ast;
      this.argSize = argSize;
      this.options = options;
    }
  }

  /** Stack to manage the <code>OptionsPattern()</code> mappings for a pattern-matching rule. */
  private static class OptionsStack extends ArrayDeque<IdentityHashMap<ISymbol, IASTAppendable>> {

    private static final long serialVersionUID = 2720088062330091827L;

    public OptionsStack() {
      super();
    }

    public void push() {
      push(new IdentityHashMap<ISymbol, IASTAppendable>());
    }
  }

  /** */
  private static final long serialVersionUID = 8402201556123198590L;

  public static final boolean DEBUG = false;

  private static AtomicLong MODULE_COUNTER = new AtomicLong();

  private static final transient ThreadLocal<EvalEngine> INSTANCE = ThreadLocal.withInitial(
      () -> new EvalEngine("ThreadLocal", Config.DEFAULT_RECURSION_LIMIT, System.out, true));

  /**
   * The {@link FixedPrecisionApfloatHelper} instance for double precision calculations in the
   * Apfloat library.
   */
  private final static FixedPrecisionApfloatHelper APFLOAT_HELPER_DOUBLE =
      new ApfloatFastHelper(ParserConfig.MACHINE_PRECISION + 1);

  /**
   * Get the thread local evaluation engine instance
   *
   * @return the current {@link EvalEngine} for this thread.
   */
  public static EvalEngine get() {
    return INSTANCE.get();
  }

  /**
   * Retrieves the {@link FixedPrecisionApfloatHelper} instance for fixed precision calculations
   * associated with the current {@link EvalEngine}.
   *
   * @return the {@link FixedPrecisionApfloatHelper} instance for the current evaluation engine
   */
  public static FixedPrecisionApfloatHelper getApfloat() {
    return getApfloat(get());
  }

  /**
   * Retrieves the {@link FixedPrecisionApfloatHelper} instance for fixed precision calculations
   * associated with the specified {@link EvalEngine}. If the fApfloatHelper field in the provided
   * engine is <code>null</code>, a new instance of {@link FixedPrecisionApfloatHelper} is created
   * with a precision of <code>{@link Config#MAX_PRECISION_APFLOAT} - 1</code> .
   * 
   * @param engine the {@link EvalEngine} instance for which the {@link FixedPrecisionApfloatHelper}
   *        is retrieved
   * @return the {@link FixedPrecisionApfloatHelper} instance for the given evaluation engine
   */
  public static FixedPrecisionApfloatHelper getApfloat(EvalEngine engine) {
    FixedPrecisionApfloatHelper h = engine.fApfloatHelper;
    if (h == null) {
      h = new ApfloatFastHelper(Config.MAX_PRECISION_APFLOAT - 1);
    }
    return h;
  }

  /** Helpers of small precisions, shared - see {@link #getApfloat(long)}. */
  private static final FixedPrecisionApfloatHelper[] APFLOAT_HELPERS =
      new FixedPrecisionApfloatHelper[128];

  /**
   * The helper for calculations with an arbitrary precision number of the given
   * <code>precision</code>: the engine's helper while a precision is set (<code>N(expr, n)</code>),
   * otherwise one of <code>precision</code> digits, so that e.g. <code>N(Pi,20)+1.0</code> or a
   * machine precision number out of the double range isn't computed to
   * {@link Config#MAX_PRECISION_APFLOAT} digits, most of them meaningless.
   *
   * @param precision the precision of the operand, {@link Apfloat#INFINITE} for an exact one
   */
  public static FixedPrecisionApfloatHelper getApfloat(long precision) {
    EvalEngine engine = get();
    FixedPrecisionApfloatHelper h = engine.fApfloatHelper;
    if (h != null) {
      return h;
    }
    if (precision <= 0 || precision >= Config.MAX_PRECISION_APFLOAT
        || precision == Apfloat.INFINITE) {
      return getApfloat(engine);
    }
    return helperOf(precision);
  }

  private static FixedPrecisionApfloatHelper helperOf(long precision) {
    if (precision >= APFLOAT_HELPERS.length) {
      return new ApfloatFastHelper(precision);
    }
    FixedPrecisionApfloatHelper h = APFLOAT_HELPERS[(int) precision];
    if (h == null) {
      h = new ApfloatFastHelper(precision);
      APFLOAT_HELPERS[(int) precision] = h;
    }
    return h;
  }

  /**
   * The helper <code>h</code>, or one of <code>digits</code> digits if that has more.
   *
   * @param digits {@link Apfloat#INFINITE} to keep <code>h</code>
   */
  public static FixedPrecisionApfloatHelper widened(FixedPrecisionApfloatHelper h, long digits) {
    return digits == Apfloat.INFINITE || digits <= h.precision() ? h : helperOf(digits);
  }

  /**
   * Retrieves the {@link FixedPrecisionApfloatHelper} instance for calculations with
   * <code>{@link ParserConfig#MACHINE_PRECISION}+1</code>.
   *
   * @return the {@link FixedPrecisionApfloatHelper} instance for the given evaluation engine
   */
  public static FixedPrecisionApfloatHelper getApfloatDouble() {
    return EvalEngine.APFLOAT_HELPER_DOUBLE;
  }

  /**
   * Increment the {@link S#Module} variables counter by <code>1</code> and return the result.
   *
   * @return the module counter
   */
  public static long incModuleCounter() {
    return MODULE_COUNTER.incrementAndGet();
  }

  /**
   * Check if the <code>ApfloatNum</code> number type should be used instead of the <code>Num</code>
   * type and the <code>ApcomplexNum</code> number type should be used instead of the <code>
   * ComplexNum</code> type for numeric evaluations.
   *
   * @param precision the given precision
   * @return <code>true</code> if the given precision is greater than <code>
   *     EvalEngine.DOUBLE_PRECISION</code>
   * @see ApfloatNum
   * @see ApcomplexNum
   */
  public static boolean isApfloat(long precision) {
    return precision > ParserConfig.MACHINE_PRECISION;
  }

  /**
   * Same as {@link EvalEngine#isArbitraryMode()}, but as static method.
   * 
   */
  public static boolean isApfloatMode() {
    return INSTANCE.get().isArbitraryMode();
  }

  /**
   * Maps all the {@link S#Unevaluated} functions <b>first argument</b> in the given {@link IAST}
   * arguments. Evaluates the given argument, if its head is a {@link S#Function}. This method
   * checks if the head of the provided first argument is a {@link S#Function}. If it is, the
   * argument is evaluated using the {@link F#eval(IExpr)} method. Otherwise, the argument is
   * returned "unevaluated" without any evaluation.
   * 
   * @param argsAST
   * @param unevaluatedFunction
   * @return
   */
  private static IAST mapUnevaluated(final IAST argsAST, final boolean[] unevaluatedFunction) {
    return argsAST.map(x -> x.isUnevaluated() ? //
        unevaluatedArg1(unevaluatedFunction, x.first()) : //
        x);
  }

  /**
   * Remember which local variable names we use in the given <code>assignedValues</code> and <code>
   * assignedRules</code>.
   *
   * @param variablesList initializer variables list from the <code>Block</code> function
   * @param oldAssignedValues the variables mapped to their values (IExpr) before evaluating the
   *        block
   * @param oldAssignedRules the variables mapped to their rules (RulesData) before evaluating the
   *        block
   * @param engine the evaluation engine
   */
  /**
   * Give a Block variable the value it had before the block.
   *
   * <p>
   * A <code>$...</code> symbol keeps its value in the engine rather than in the symbol - see
   * {@link org.matheclipse.core.expression.BuiltInSymbol#assignValue} - so putting one back has to
   * put it there. Restoring it into the symbol left the engine's value standing, and
   * <code>Block[{$Assumptions = …}, …]</code> assigned for good rather than for the block. Every
   * assignable <code>$</code> variable was affected; the notebook noticed because WLJS wraps its
   * printing in <code>Block[{$Output = {}}, …]</code>, so the first line printed turned the
   * redirection off and every later one went to a console nobody was reading.
   *
   * @param symbol the block's variable
   * @param oldValue what it held before, or <code>null</code> if it held nothing
   */
  private static void restoreBlockVariable(ISymbol symbol, IExpr oldValue, EvalEngine engine) {
    if (symbol.isDollarSymbol() && symbol instanceof IBuiltInSymbol) {
      IBuiltInSymbol dollarSymbol = (IBuiltInSymbol) symbol;
      engine.engineStateChanged();
      if (oldValue == null) {
        engine.removeDollarValue(dollarSymbol);
      } else {
        engine.setDollarValue(dollarSymbol, oldValue);
      }
      return;
    }
    symbol.clearValue(oldValue);
  }

  /**
   * Test if <code>symbol</code> is <code>$IterationLimit</code> or <code>$RecursionLimit</code>,
   * whose values are only effective once they are copied into the engine.
   */
  private static boolean isEngineLimitSymbol(ISymbol symbol) {
    return (symbol == S.$IterationLimit || symbol == S.$RecursionLimit)
        && ((IBuiltInSymbol) symbol).getEvaluator() instanceof ISetValueEvaluator;
  }

  /**
   * Test if the value of <code>symbol</code> is a part of the engine's {@link ContextPath}:
   * <code>$Context</code>, <code>$ContextPath</code> or <code>$ContextAliases</code>.
   */
  private static boolean isContextSymbol(ISymbol symbol) {
    return (symbol == S.$Context || symbol == S.$ContextPath || symbol == S.$ContextAliases)
        && ((IBuiltInSymbol) symbol).getEvaluator() instanceof ISetValueEvaluator;
  }

  /**
   * Remember the parts of the {@link ContextPath} which a <code>Block</code> localizes.
   *
   * @param variablesList initializer variables list from the <code>Block</code> function
   * @return an action which puts them back, or <code>null</code> if no context variable is local
   */
  private Runnable saveContextVariables(IAST variablesList) {
    Runnable restore = null;
    for (int i = 1; i < variablesList.size(); i++) {
      IExpr variable = variablesList.get(i);
      if (isBlockAssignment(variable)) {
        variable = variable.first();
      }
      final Runnable restoreVariable;
      if (variable == S.$Context) {
        final Context context = getContextPath().currentContext();
        restoreVariable = () -> getContextPath().setCurrentContext(context);
      } else if (variable == S.$ContextPath) {
        final List<Context> path = getContextPath().getPath();
        restoreVariable = () -> getContextPath().setPath(path);
      } else if (variable == S.$ContextAliases) {
        final Map<String, String> aliases = getContextPath().contextAliases();
        restoreVariable = () -> getContextPath().setContextAliases(aliases);
      } else {
        continue;
      }
      final Runnable previous = restore;
      restore = previous == null ? restoreVariable : () -> {
        previous.run();
        restoreVariable.run();
      };
    }
    return restore;
  }

  private static void rememberBlockVariables(IAST variablesList, final ISymbol[] symbolList,
      final IExpr[] oldAssignedValues, final RulesData[] oldAssignedRules, final int[] outerMarks,
      final boolean[] unprotected, final int[] oldAttributes, final boolean[] oldDelayed,
      final boolean inherited, final EvalEngine engine) {
    // saving and replacing the values is no read of a condition, see suspendConditionScope()
    final int conditionDepth = engine.suspendConditionScope();
    try {
      rememberBlockVariables(variablesList, symbolList, oldAssignedValues, oldAssignedRules,
          outerMarks, unprotected, oldAttributes, oldDelayed, inherited, engine, conditionDepth);
    } finally {
      engine.resumeConditionScope(conditionDepth);
    }
  }

  private static void rememberBlockVariables(IAST variablesList, final ISymbol[] symbolList,
      final IExpr[] oldAssignedValues, final RulesData[] oldAssignedRules, final int[] outerMarks,
      final boolean[] unprotected, final int[] oldAttributes, final boolean[] oldDelayed,
      final boolean inherited, final EvalEngine engine, final int conditionDepth) {
    ISymbol variableSymbol;
    for (int i = 1; i < variablesList.size(); i++) {
      if (variablesList.get(i).isSymbol()) {
        variableSymbol = (ISymbol) variablesList.get(i);
        if (variableSymbol.isBuiltInSymbol()) {
          ISymbol substitute = ((IBuiltInSymbol) variableSymbol).mapToGlobal(engine);
          if (substitute != null) {
            variableSymbol = substitute;
          }
        }
        symbolList[i] = variableSymbol;
        oldAssignedValues[i] = variableSymbol.assignedValue();
        oldAssignedRules[i] = variableSymbol.getRulesData();
      } else if (isBlockAssignment(variablesList.get(i))) {
        final IAST setFun = (IAST) variablesList.get(i);
        if (setFun.arg1().isSymbol()) {
          variableSymbol = (ISymbol) setFun.arg1();
          if (variableSymbol.isBuiltInSymbol()) {
            ISymbol substitute = ((IBuiltInSymbol) variableSymbol).mapToGlobal(engine);
            if (substitute != null) {
              variableSymbol = substitute;
            }
          }
          symbolList[i] = variableSymbol;
          oldAssignedValues[i] = variableSymbol.assignedValue();
          oldAssignedRules[i] = variableSymbol.getRulesData();
        }
      }
    }

    for (int i = 1; i < variablesList.size(); i++) {
      if (symbolList[i] != null) {
        oldDelayed[i] = symbolList[i].isEvalFlagOn(ISymbol.SETDELAYED_FLAG_ASSIGNED_VALUE);
        oldAttributes[i] = symbolList[i].getAttributes();
        outerMarks[i] = symbolList[i].beginLocalScope();
        if (symbolList[i].isBuiltInSymbol() && symbolList[i].isConstantAttribute()) {
          // a built-in constant is an ordinary variable inside the block
          if (engine.fBlockUnprotected == null) {
            engine.fBlockUnprotected = new java.util.HashSet<ISymbol>();
          }
          unprotected[i] = engine.fBlockUnprotected.add(symbolList[i]);
        }
      }
    }

    for (int i = 1; i < variablesList.size(); i++) {
      if (variablesList.get(i).isSymbol()) {
        variableSymbol = symbolList[i];
        if (inherited) {
          // the block starts with the definitions the symbol has outside; what it changes is
          // made to a copy and dropped at the end
          RulesData outerRules = oldAssignedRules[i];
          variableSymbol.setRulesData(outerRules == null ? null : outerRules.copy());
        } else {
          restoreBlockVariable(variableSymbol, null, engine);
          variableSymbol.setRulesData(null);
        }
      } else {
        if (isBlockAssignment(variablesList.get(i))) {
          final IAST setFun = (IAST) variablesList.get(i);
          if (setFun.arg1().isSymbol()) {
            variableSymbol = symbolList[i];
            // {x := value}: the value is evaluated each time the variable is read
            final boolean setter =
                isEngineLimitSymbol(variableSymbol) || isContextSymbol(variableSymbol);
            final boolean delayed = setFun.isAST(S.SetDelayed) && !setter;
            IExpr temp = delayed ? setFun.arg2() : evaluateInitializer(setFun.arg2(), engine,
                conditionDepth);
            if (setter) {
              // the setter also applies the value to the engine; evalBlock() restores the
              // engine's limits and context path afterwards
              ((ISetValueEvaluator) ((IBuiltInSymbol) variableSymbol).getEvaluator())
                  .evaluateSet(temp, false, engine);
            } else {
              variableSymbol.assignValue(temp, delayed);
            }
            RulesData outerRules = oldAssignedRules[i];
            variableSymbol
                .setRulesData(inherited && outerRules != null ? outerRules.copy() : null);
          }
        }
      }
    }
  }

  /**
   * Evaluate the initializer of a <code>Block</code> variable in the condition scope of the
   * <code>Block</code>: what it reads can decide a condition.
   */
  private static IExpr evaluateInitializer(IExpr initializer, EvalEngine engine,
      int conditionDepth) {
    engine.resumeConditionScope(conditionDepth);
    try {
      return engine.evaluate(initializer);
    } finally {
      engine.suspendConditionScope();
    }
  }

  /**
   * Removes the current thread's value for the EvalEngine's thread-local variable.
   *
   * @see java.lang.ThreadLocal#remove()
   */
  public static void remove() {
    INSTANCE.remove();
  }

  /**
   * Reset the {@link S#Module} or {@link S#With} variables counter to <code>0</code>. Used only in
   * unit tests.
   * <p>
   * <b>Don't reset for reusable EvalEngine's!</b>
   */
  public static void resetModuleCounter4JUnit() {
    MODULE_COUNTER = new AtomicLong();
    // a local which is still registered, like a$1, would make the next one skip its number
    EvalEngine engine = get();
    if (engine != null) {
      for (Context context : engine.getContextPath()) {
        context.clearTemporary4JUnit();
      }
      engine.getContext().clearTemporary4JUnit();
    }
  }

  /**
   * Set the thread local evaluation engine instance
   *
   * @param engine the evaluation engine
   */
  public static void set(final EvalEngine engine) {
    INSTANCE.set(engine);
  }

  /**
   * Set the{@link FixedPrecisionApfloatHelper} instance.
   *
   * @param helper
   */
  public static void setApfloat(final FixedPrecisionApfloatHelper helper) {
    get().fApfloatHelper = helper;
  }

  /**
   * Set the thread local evaluation engine instance and reset the engines states (numeric mode
   * flags, recursion counter,...).
   *
   * <p>
   * Note: This method should be called before the parsing of a string expression.
   *
   * @param engine
   */
  public static void setReset(final EvalEngine engine) {
    INSTANCE.set(engine);
    engine.reset();
  }

  /**
   * Evaluates the given argument if its head is a {@link S#Function}. This method checks if the
   * head of the provided argument is a {@link S#Function}. If it is, the argument is evaluated
   * using the {@link F#eval(IExpr)} method. Otherwise, the argument is returned
   * &quot;unevaluated&quot; without any evaluation.
   * 
   * @param unevaluatedFunction
   * @param arg1
   * @return
   */
  private static IExpr unevaluatedArg1(boolean[] unevaluatedFunction, IExpr arg1) {
    if (arg1.head().isFunction()) {
      unevaluatedFunction[0] = true;
      return F.eval(arg1);
    }
    return arg1;
  }

  /**
   * Evaluates the given argument if its head is a {@link S#Function}. This method checks if the
   * head of the provided argument is a {@link S#Function}. If it is, the argument is evaluated
   * using the {@link F#eval(IExpr)} method. Otherwise, the argument is returned
   * &quot;unevaluated&quot; without any evaluation.
   * 
   * @param arg1 the expression to be checked and potentially evaluated
   * @return the evaluated expression if the head is a function, otherwise the original argument
   */
  private static IExpr unevaluatedArg1(IExpr arg1) {
    if (arg1.head().isFunction()) {
      return F.eval(arg1);
    }
    return arg1;
  }

  /**
   * Increment the {@link S#Module} variables counter by <code>1</code> and append it to the given
   * prefix.
   *
   * @param prefix the prefix to be used for the unique name
   * @return a unique name by appending the module counter to the given prefix
   */
  public static String uniqueName(String prefix) {
    return prefix + MODULE_COUNTER.incrementAndGet();
  }

  /**
   * A unique name like {@link #uniqueName(String)}, but names with the same prefix sort in the
   * order of their creation. <code>x$10</code> sorts before <code>x$9</code>, so that a result
   * which depends on the order of the symbols would depend on the number of the evaluations before
   * it. A number with more than one digit follows a letter for its length:
   * <code>x$9, x$a10, x$b100</code>.
   *
   * @param prefix the prefix of the name
   * @return the unique name
   */
  public static String uniqueOrderedName(String prefix) {
    String number = Long.toString(MODULE_COUNTER.incrementAndGet());
    int length = number.length();
    return length == 1 ? prefix + number : prefix + (char) ('a' + length - 2) + number;
  }

  /**
   * In computing, memoization or memoisation is an optimization technique used primarily to speed
   * up computer programs by storing the results of expensive function calls and returning the
   * cached result when the same inputs occur again.
   *
   * <p>
   * This cache is especially used for expensive functions like <code>FullSimplify, Factor,...
   * </code> to remember the results of the function call. It often also stores the <code>F.NIL
   * </code> result to indicate that a new evaluation of a function is unnecessary. See:
   * <a href="https://en.wikipedia.org/wiki/Memoization">Wikipedia - Memoization</a>
   */
  private transient Cache<Object, IExpr> globalASTCache;

  /**
   * The results of the functions with {@link IFunctionEvaluator#isResultRemembered()}. Apart from
   * {@link #globalASTCache}, whose fewer and more expensive results they would push out.
   */
  private transient Cache<RememberedKey, IExpr> fRememberedResults;

  /** Counts the messages, the suppressed ones included. */
  private transient int fMessageCount = 0;
  // CacheBuilder.newBuilder().maximumSize(500).build();

  private transient static Cache<IAST, INumber> doublePrecisionCache;

  private transient Cache<IExpr, Object> globalObjectCache;
  // CacheBuilder.newBuilder().maximumSize(500).build();

  /**
   * Cache for the Rubi integration rules evaluation
   */
  public transient Cache<IAST, IExpr> rubiASTCache = null;

  private transient Map<Object, IExpr> rememberMap = null;

  /**
   * What <code>Once</code> has already worked out in this session, kept under the expression it was
   * asked about.
   */
  private transient Map<IExpr, IExpr> onceMap = null;

  transient int fRecursionCounter;

  /**
   * The last Java stack overflow which went through an evaluation, and the
   * <code>$RecursionLimit</code> in force where it happened. The stack can run out before the limit
   * is reached, always under <code>$RecursionLimit = Infinity</code>.
   */
  private transient StackOverflowError fStackOverflow = null;

  private transient int fStackOverflowRecursionLimit;

  /**
   * Told about every message this engine prints, when somebody is listening. A message which is
   * not printed is not told: one inside <code>Quiet</code> or switched <code>Off</code>, the same
   * message again in one evaluation, and <code>General::munfl</code> after its
   * <code>General::stop</code>.
   */
  public interface MessageListener {
    /**
     * @param symbol the symbol the message belongs to, such as <code>Part</code>
     * @param tag the name of the message, such as <code>partw</code>
     */
    void message(ISymbol symbol, String tag);
  }

  private transient MessageListener fMessageListener = null;

  /**
   * Hear about every message this engine prints, see {@link MessageListener}.
   *
   * <p>
   * A kernel driven over a link sends them on as <code>MessagePacket</code>s, because the front end
   * shows a message beside the cell that caused it rather than in a console nobody reads.
   */
  public void setMessageListener(MessageListener listener) {
    this.fMessageListener = listener;
  }

  public MessageListener getMessageListener() {
    return fMessageListener;
  }

  /**
   * Set from another thread to stop the evaluation running here. The next step of the evaluation
   * loop throws {@link AbortException} and clears it.
   */
  private transient volatile boolean fAbortRequested = false;

  /**
   * The nesting depth of <code>AbortProtect[]</code> regions. While it is greater than zero an
   * abort only sets {@link #fAbortRequested}, and the evaluation goes on until the outermost region
   * ends.
   */
  private transient int fAbortProtectDepth = 0;

  /**
   * The number of <code>CheckAbort[]</code> evaluations which were entered inside the innermost
   * <code>AbortProtect[]</code> region and are still running. An abort inside one of them is
   * delivered to it at once.
   */
  private transient int fProtectedCheckAborts = 0;

  /**
   * The earliest deadline of the time limits of this engine, in milliseconds of
   * {@link #deadlineClockMillis()}; <code>-1</code> for none. {@link TimeLimits} maintains it,
   * {@link #evalLoop(IExpr)}, {@link #checkTimeLimit()} and {@link S#TimeRemaining} read it.
   */
  transient long fTimeConstrainedMillis = -1;

  /** The innermost time limit of this engine, see {@link TimeLimits}. */
  transient TimeLimits.Frame fTimeLimitFrame;

  /** The innermost memory limit of this engine, see {@link MemoryLimits}. */
  transient MemoryLimits.Frame fMemoryLimitFrame;

  /**
   * The evaluation loop compares the clock with {@link #fTimeConstrainedMillis} once in this many
   * calls, plus one. The time limiter's interrupt alone doesn't end an evaluation after its time
   * is up: a blocking call which is interrupted clears the flag, and a watchdog of a stage which
   * takes the interrupt for its own clears it as well. The abandoned evaluation would run on and
   * keep the locks it holds, like the one of <code>Integrate</code>, from every later evaluation.
   */
  private static final int DEADLINE_CHECK_MASK = 255;

  /** Counts the calls of the evaluation loop for {@link #DEADLINE_CHECK_MASK}. */
  private transient int fDeadlineTicks;

  /** The origin of {@link #deadlineClockMillis()}. */
  private static final long DEADLINE_CLOCK_ORIGIN_NANOS = System.nanoTime();

  /**
   * The clock of the {@link S#TimeConstrained} deadlines in milliseconds. It is monotonic like the
   * timeout of <code>TimeConstrained</code> and the wait of <code>Pause</code>, which the wall
   * clock is not: that can be set back, and may advance in coarse steps, so that
   * <code>TimeRemaining()</code> after <code>Pause(2)</code> in a limit of 5 seconds could be more
   * than 3 seconds. Always positive, because <code>-1</code> stands for no deadline.
   */
  public static long deadlineClockMillis() {
    return (System.nanoTime() - DEADLINE_CLOCK_ORIGIN_NANOS) / 1_000_000L + 1L;
  }

  /**
   * if <code>true</code> the engine evaluates in &quot;numeric&quot; mode, otherwise the engine
   * evaluates in &quot;symbolic&quot; mode.
   */
  private transient boolean fNumericMode;

  /**
   * Greater than <code>0</code> while a numeric function without condition numbers is evaluated:
   * its own arithmetic doesn't carry the errors of its arguments, see {@link SignificanceArithmetic}.
   */
  private transient int fSignificanceSuspended;

  /**
   * The precision which <code>N(expr, p)</code> asked for while it evaluates, <code>0</code>
   * otherwise: a number of a higher precision of its own is lowered to it, and only to it, see
   * {@link ApfloatNum#evaluate(EvalEngine)}.
   */
  private transient long fRequestedPrecision;

  /**
   * The precision {@link #setDeterminePrecision(IExpr, boolean)} gave the input, <code>0</code> if
   * it gave none.
   */
  private transient long fInputPrecision;

  /**
   * The part of {@link #fInputPrecision} which the numbers of the input ask for, without the
   * precisions of the <code>N(x, p)</code> calls in it.
   */
  private transient long fInputNumberPrecision;

  /**
   * The machine <code>N(x)</code> calls of the input, also those inside its <code>N(y, p)</code>
   * calls, compared by identity, or <code>null</code>. Only they evaluate with
   * {@link #fInputNumberPrecision}: an <code>N(x)</code> which a function builds while it works
   * keeps the precision of the engine.
   */
  private transient java.util.Set<IExpr> fInputMachineNCalls;

  /**
   * if <code>true</code> the engine evaluates &quot;F.Together(expr)&quot; in IExpr#times() method.
   */
  transient boolean fTogetherMode;

  /**
   * if <code>true</code> the engine distributes a product over a {@link S#Plus} argument in the
   * {@link IExpr#multiply(IExpr)} method. Set around the JAS polynomial GCD, whose coefficient
   * arithmetic otherwise accumulates undistributed products.
   */
  transient boolean fExpandCoefficientsMode;

  /**
   * If <code>true</code> the engine does no simplification of &quot;negative {@link S#Plus}
   * expressions&quot; inside {@link S#Times} expressions in common subexpression determining.
   */
  transient boolean fNoSimplifyMode;

  transient boolean fEvalLHSMode;

  transient boolean fEvalRHSMode;

  /**
   * If <code>true</code> disable the automatic trig simplifying rules.
   */
  transient boolean fDisabledTrigRules;

  /** @see Config#isFileSystemEnabled() */
  transient boolean fFileSystemEnabled;

  /**
   * The directory user-supplied file names are resolved inside, or <code>null</code> for the whole
   * file system.
   *
   * @see org.matheclipse.core.io.FileSandbox
   */
  transient Path fFileSandboxRoot;

  /**
   * The directory a relative file name is resolved against - what <code>Directory[]</code> answers
   * and <code>SetDirectory[]</code> changes, with the directories a <code>SetDirectory</code> left
   * behind so that <code>ResetDirectory[]</code> can go back to them.
   *
   * <p>
   * It lives on the engine rather than in the process, because a Java process cannot change its own
   * working directory. Every built-in that opens a user-named file resolves through
   * {@link org.matheclipse.core.io.FileSandbox}, which asks for this.
   */
  transient Path fCurrentDirectory;

  transient java.util.ArrayDeque<Path> fDirectoryStack;

  /**
   * The messages <code>Off</code> switched off, as <code>Symbol::tag</code>. A package quiets the
   * messages it knows it will cause - <code>Off[General::shdw]</code> before it declares symbols
   * that shadow others - and expects them not to appear.
   */
  transient java.util.Set<String> fDisabledMessages;

  transient String fSessionID;

  /**
   * When this engine was created, in {@link System#nanoTime()} units - the start of the session
   * <code>SessionTime()</code> counts from in a sandboxed kernel. <code>0</code> after
   * deserialization, then set on first use.
   */
  private transient long fSessionStartNanos = System.nanoTime();

  private transient String fMessageShortcut;

  private transient IdentityHashMap<IBuiltInSymbol, Integer> experimentalSymbols =
      new IdentityHashMap<IBuiltInSymbol, Integer>();

  /**
   * If <code>true</code> the engine evaluates in &quot;Trace()&quot; function mode.
   *
   * @see #evalTrace(IExpr, Predicate, IAST)
   */
  transient boolean fTraceMode;

  transient IAssumptions fAssumptions = null;

  transient IEvalStepListener fTraceStack = null;

  /** The stream for printing information messages */
  transient PrintStream fOutPrintStream = null;

  /** The stream for printing error messages */
  transient PrintStream fErrorPrintStream = null;

  transient ArrayDeque<ContextPath> fContextPathStack;

  transient ContextPath fContextPath;

  /**
   * The options <code>SetOptions</code> gave to built-in symbols. They aren't kept with the rules
   * of the symbol, which are the default options the library functions go on using. In a
   * {@link Config#SHARED_JVM} every engine has its own; the copies of this engine share the map.
   */
  private transient StoredOptions fBuiltinOptions;

  /** The changes of the <code>Global`</code> symbols of this engine and of its copies. */
  private transient DefinitionEpochs fOwnEpochs = new DefinitionEpochs();

  /** Did this engine evaluate a symbol of another engine? See {@link #usesContext(Context)}. */
  private transient boolean fForeignSymbols = false;

  /**
   * The objects which feature modules keep for this session, by their type. The copies of this
   * engine share the map.
   */
  private transient Map<Class<?>, Object> fSessionObjects;

  /** What is done after the current input, see {@link #afterInput(Runnable)}, or null. */
  private transient List<Runnable> fAfterInput = null;

  /**
   * The object of the given type which belongs to this session, for a feature module whose state
   * must not be seen by the other sessions of a server.
   *
   * @param type the type, which only one module uses
   * @param factory creates the object when it is asked for first
   */
  public <T> T sessionObject(Class<T> type, Supplier<T> factory) {
    return type.cast(fSessionObjects.computeIfAbsent(type, k -> factory.get()));
  }

  /** The options which hold for all engines if the JVM is one kernel. */
  private static final StoredOptions KERNEL_OPTIONS = new StoredOptions();

  private StoredOptions builtinOptions() {
    return Config.SHARED_JVM ? fBuiltinOptions : KERNEL_OPTIONS;
  }

  /** Options given to built-in symbols with <code>SetOptions</code>. */
  private static final class StoredOptions {
    private final java.util.Map<ISymbol, IAST> fOptions =
        new java.util.concurrent.ConcurrentHashMap<ISymbol, IAST>(4);

    /**
     * Whether one of the symbols isn't a plot or another graphics function, whose options change
     * no value the library functions compute.
     */
    private volatile boolean fChangesValues = false;

    void update() {
      boolean changesValues = false;
      for (IAST options : fOptions.values()) {
        changesValues |= !options.exists(
            rule -> rule.isRuleAST() && (rule.first() == S.ImageSize || rule.first() == S.BaseStyle));
      }
      fChangesValues = changesValues;
    }
  }

  /** <code>true</code> once <code>SetOptions</code> was used for a built-in symbol in any engine. */
  private static volatile boolean sBuiltinOptions = false;

  /**
   * The outermost of the {@link LibraryFunctions} which are evaluated now, if options are stored in
   * {@link #fBuiltinOptions}, otherwise <code>null</code>; <code>None</code> in a call the function
   * makes of itself.
   */
  private transient ISymbol fLibraryFunction = null;

  /**
   * The functions <code>Sum</code> and <code>Product</code> whose stored options are already used for
   * the call which is evaluated now, see {@link #evalWithUsedOptions(ISymbol, Supplier)}; mostly
   * empty.
   */
  private transient Set<ISymbol> fUsedOptions = Collections.emptySet();

  transient int fConstantCounter;

  /**
   * Reentrancy depth counter for the symbolic optimizers ({@code Minimize}/{@code Maximize}).
   * Functions like {@code Solve}, {@code Reduce} and {@code FindInstance} may delegate to the
   * optimizers; because the optimizers themselves call {@code Solve} internally, this counter is
   * used to prevent infinite/deep mutual recursion (see {@link #incOptimizeExpressionDepth()}).
   */
  transient int fOptimizeExpressionDepth = 0;

  /**
   * Reentrancy depth counter of {@code Simplify}/{@code FullSimplify}. Builtins that the simplifier
   * calls as a rewrite candidate simplify their argument again internally; this counter lets them
   * skip that while the simplifier is already running (see {@link #incSimplifyDepth()}).
   */
  transient int fSimplifyDepth = 0;

  transient String f$Input = null;

  transient String f$InputFileName = null;

  /**
   * The {@link FixedPrecisionApfloatHelper} instance for fixed precision calculations defined in
   * the {@link S#N} function.
   */
  protected transient FixedPrecisionApfloatHelper fApfloatHelper;

  /** The number of significant figures in the output expression */
  protected int fSignificantFigures;

  protected int fOutputSizeLimit;

  protected int fRecursionLimit;

  protected int fIterationLimit;

  protected boolean fPackageMode = Config.PACKAGE_MODE && !Config.SHARED_JVM;

  /**
   * If <code>true</code> this engine doesn't distinguish between lower and upper case identifiers,
   * with the exception of identifiers with length 1.
   */
  private boolean fRelaxedSyntax;

  private transient Random fRandom = new Random();

  private transient long fRandomSeed = 0L;

  /**
   * The reap list object associated to the most enclosing <code>Reap()</code> statement. The even
   * indices in <code>java.util.List</code> contain the tag defined in <code>Sow()</code>. If no tag
   * is defined in <code>Sow()</code> tag <code>F.None</code> is used. The odd indices in <code>
   * java.util.List</code> contain the associated reap list for the tag.
   */
  private transient List<IExpr> fReapList = null;

  private transient Set<ISymbol> fModifiedVariablesList;

  /**
   * The context of the symbols which carry the up-values defined for a protected notation head like
   * <code>PlusMinus</code> in this engine; <code>null</code> as long as no such definition exists.
   */
  private transient Context fNotationContext = null;

  /**
   * Greater than zero while a <code>Block</code> gives its variables local values or puts the outer
   * ones back: the value functions of the variables are called once all of them are done, see
   * {@link #deferValueFunction(Runnable)}.
   */
  private transient int fValueFunctionDeferral = 0;

  /**
   * The built-in constants which are variables of a running <code>Block</code> of this engine:
   * their protection is lifted there, and only for this engine.
   */
  private transient java.util.Set<ISymbol> fBlockUnprotected = null;

  /**
   * Is the built-in constant <code>symbol</code> a variable of a running <code>Block</code> of the
   * current thread's engine, so that it may be assigned?
   */
  public static boolean isBlockUnprotected(ISymbol symbol) {
    EvalEngine engine = INSTANCE.get();
    return engine != null && engine.fBlockUnprotected != null
        && engine.fBlockUnprotected.contains(symbol);
  }

  /** The value function calls queued by {@link #deferValueFunction(Runnable)}, or null. */
  private transient List<Runnable> fDeferredValueFunctions = null;

  /**
   * Set interactive trace mode on or off. See functions <code>On()</code> and <code>Off()</code>.
   */
  private transient boolean fOnOffMode = false;

  /**
   * Set interactive trace output only to unique expression (e.g. to print an evaluated combination
   * only once).
   */
  private transient boolean fOnOffUnique = false;

  /**
   * If <code>fOnOffUnique==true</code> this map contains the unique expressions which occurred
   * during evaluation
   */
  transient Map<IExpr, IExpr> fOnOffUniqueMap = null;

  /**
   * If not null, this map contains the header symbols for which the interactive trace should be
   * printed.
   */
  transient Map<ISymbol, ISymbol> fOnOffMap = null;

  transient IdentityHashMap<IBuiltInSymbol, IExpr> fDollarSymbolMap = null;

  transient Deque<IExpr> fStack;

  /** The history list for the <code>Out[]</code> function. */
  private transient EvalHistory fEvalHistory = null;

  /** Contains possible options in a function call hierarchy */
  private transient OptionsStack fOptionsStack;

  /**
   * Contains the last result (&quot;answer&quot;) expression of this evaluation engine or <code>
   * null</code> if no answer is stored in the evaluation engine.
   */
  private transient IExpr fAnswer = null;

  /**
   * The messages generated while the current line is evaluated, as
   * <code>HoldForm(symbol::tag)</code> entries; <code>null</code> if there are none yet.
   * {@link #addInOut(IExpr, IExpr)} moves them to the history for <code>MessageList(n)</code>.
   */
  private transient IASTAppendable fLineMessages = null;

  /**
   * The last top-level input of the form <code>CompoundExpression(..., expr, Null)</code> (an input
   * ending with <code>;</code>) and the value of <code>expr</code>. The output history stores this
   * value instead of the <code>Null</code> such an input returns.
   */
  private transient IExpr fSuppressedOutputInput = null;

  private transient IExpr fSuppressedOutput = null;

  /**
   * If <code>fCopiedEngine != null</code> the <code>fCopiedEngine</code> engine is used in function
   * <code>
   * TimeConstrained</code> to stop a thread after <code>T</code> seconds.
   */
  // private transient EvalEngine fCopiedEngine = null;

  /**
   * Flag for disabling the appending of expressions to the history list for the <code>Out[]</code>
   * function.
   *
   * @see org.matheclipse.core.reflection.Out
   */
  private transient boolean fOutListDisabled = true;

  /**
   * If <code>true</code> the engine evaluates in &quot;quiet&quot; mode (i.e. no warning messages
   * are shown during evaluation).
   *
   * @see org.matheclipse.core.expressionS#Quiet
   */
  transient boolean fQuietMode = false;

  /**
   * A single <code>EvalEngine</code> is associated with the current thread through a
   * <a href="https://en.wikipedia.org/wiki/Thread-local_storage">ThreadLocal</a> mechanism.
   */
  public EvalEngine() {
    this(false);
  }

  /**
   * Constructor for an evaluation engine. A single <code>EvalEngine</code> is associated with the
   * current thread through a
   * <a href="https://en.wikipedia.org/wiki/Thread-local_storage">ThreadLocal</a> mechanism.
   *
   * @param relaxedSyntax if <code>true</code>, the parser doesn't distinguish between upper and
   *        lower case identifiers
   */
  public EvalEngine(boolean relaxedSyntax) {
    this("", Config.DEFAULT_RECURSION_LIMIT, System.out, relaxedSyntax);
  }

  /**
   * Constructor for an evaluation engine. A single <code>EvalEngine</code> is associated with the
   * current thread through a
   * <a href="https://en.wikipedia.org/wiki/Thread-local_storage">ThreadLocal</a> mechanism.
   *
   * @param sessionID an ID which uniquely identifies this session
   * @param recursionLimit the maximum allowed recursion limit (if set to zero, no limit will be
   *        checked)
   * @param iterationLimit the maximum allowed iteration limit (if set to zero, no limit will be
   *        checked)
   * @param outStream the output print stream
   * @param errorStream the print stream for error messages
   * @param relaxedSyntax if <code>true</code>, the parser doesn't distinguidh between upper and
   *        lower case identifiers
   */
  @SuppressFBWarnings(value = "DMI_RANDOM_USED_ONLY_ONCE",
      justification = "long-lived engine Random, reseeded to record its seed")
  public EvalEngine(String sessionID, int recursionLimit, int iterationLimit, PrintStream outStream,
      PrintStream errorStream, boolean relaxedSyntax) {
    fRandomSeed = fRandom.nextLong();
    fRandom.setSeed(fRandomSeed);
    fSessionID = sessionID;
    fRecursionLimit = recursionLimit;
    fIterationLimit = iterationLimit;
    fOutPrintStream = outStream;
    fErrorPrintStream = errorStream == null ? outStream : errorStream;
    fRelaxedSyntax = relaxedSyntax;
    fOutListDisabled = true;
    init();
  }

  /**
   * The transient fields a deserialized engine starts with, as a constructor sets them: no session
   * ID and no <code>Out[]</code> history.
   */
  private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
    stream.defaultReadObject();
    fSessionID = "";
    fOutListDisabled = true;
    fUsedOptions = Collections.emptySet();
  }

  /**
   * Constructor for an evaluation engine. A single <code>EvalEngine</code> is associated with the
   * current thread through a
   * <a href="https://en.wikipedia.org/wiki/Thread-local_storage">ThreadLocal</a> mechanism.
   *
   * @param sessionID an ID which uniquely identifies this session
   * @param recursionLimit the maximum allowed recursion limit (if set to zero, no limit will be
   *        checked)
   * @param out the output print stream
   * @param relaxedSyntax if <code>true</code>, the parser doesn't distinguidh between upper and
   *        lower case identifiers
   */
  public EvalEngine(String sessionID, int recursionLimit, PrintStream out, boolean relaxedSyntax) {
    this(sessionID, recursionLimit, Config.DEFAULT_ITERATION_LIMIT, out, null, relaxedSyntax);
  }

  public EvalEngine(String sessionID, PrintStream out) {
    this(sessionID, Config.DEFAULT_RECURSION_LIMIT, out, false);
  }

  /**
   * Add a single step to the currently defined trace stack and evaluate the <code>rewrittenExpr
   * </code> expression.
   *
   * @param inputExpr the input expression
   * @param rewrittenExpr the rewritten expression
   * @param list
   * @return the evaluated expression of <code>rewrittenExpr</code> if <code>fTraceMode==true</code>
   *         and <code>rewrittenExpr</code> is present, otherwise the <code>rewrittenExpr</code>
   */
  public IExpr addEvaluatedTraceStep(IExpr inputExpr, IExpr rewrittenExpr, IExpr... list) {
    return addEvaluatedTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, list);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack and
   * evaluate the <code>rewrittenExpr</code> expression.
   *
   * @param level see {@link StepLevel}
   * @see #isTraceLevel(int)
   */
  public IExpr addEvaluatedTraceStep(int level, IExpr inputExpr, IExpr rewrittenExpr,
      IExpr... list) {
    if (ToggleFeature.SHOW_STEPS && fTraceMode && rewrittenExpr.isPresent()) {
      if (fTraceStack != null && level <= fTraceStack.stepLevel()) {
        IASTAppendable listOfHints = F.ast(S.List, list.length + 1);
        listOfHints.appendAll(list, 0, list.length);
        fTraceStack.add(inputExpr, rewrittenExpr, getRecursionCounter(), -1, listOfHints);
        IExpr evaluatedResult = evaluate(rewrittenExpr);
        listOfHints.append(evaluatedResult);
        return evaluatedResult;
      }
      return evaluate(rewrittenExpr);
    }
    return rewrittenExpr;
  }

  public IExpr addEvaluatedTraceStep(IExpr inputExpr, IExpr rewrittenExpr, String ruleName) {
    return addEvaluatedTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, ruleName);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack and
   * evaluate the <code>rewrittenExpr</code> expression.
   *
   * @param level see {@link StepLevel}
   */
  public IExpr addEvaluatedTraceStep(int level, IExpr inputExpr, IExpr rewrittenExpr,
      String ruleName) {
    IASTMutable listOfHints = pushTraceStep(level, inputExpr, rewrittenExpr, ruleName);
    IExpr evaluatedResult = evaluate(rewrittenExpr);
    if (listOfHints != null) {
      listOfHints.set(3, evaluatedResult);
    }
    return evaluatedResult;
  }

  /**
   * Add the step <code>inputExpr -> rewrittenExpr</code> with the hints
   * <code>{head, ruleName, #1}</code> to the trace stack, if steps of the given {@link StepLevel}
   * are recorded.
   *
   * @param level see {@link StepLevel}
   * @return the hints list whose slot <code>3</code> the caller sets to the step's result, or
   *         <code>null</code> if no step was recorded
   */
  private IASTMutable pushTraceStep(int level, IExpr inputExpr, IExpr rewrittenExpr,
      String ruleName) {
    if (ToggleFeature.SHOW_STEPS && fTraceMode && rewrittenExpr.isPresent()) {
      if (fTraceStack != null && level <= fTraceStack.stepLevel()) {
        IASTMutable listOfHints = F.ListAlloc(inputExpr.topHead(), F.$str(ruleName), F.Slot1);
        fTraceStack.add(inputExpr, rewrittenExpr, getRecursionCounter(), -1, listOfHints);
        return listOfHints;
      }
    }
    return null;
  }

  /**
   * Add an expression to the <code>Out[]</code> list. To avoid memory leaks you can disable the
   * appending of expressions to the output history.
   *
   * @param inExpr the input expression
   * @param outExpr the output expression, which is the result of the <code>inExpr</code>
   */
  public void addInOut(IExpr inExpr, IExpr outExpr) {
    final IExpr suppressedInput = fSuppressedOutputInput;
    final IExpr suppressedOutput = fSuppressedOutput;
    fSuppressedOutputInput = null;
    fSuppressedOutput = null;
    if (outExpr == S.Null && suppressedInput != null && suppressedInput == inExpr) {
      // "expr;" only hides the value of expr, % and Out still refer to it
      outExpr = suppressedOutput;
    }
    // remember the last result
    if (outExpr != null && outExpr.isPresent()) {
      fAnswer = outExpr;
    } else {
      fAnswer = S.Null;
    }
    ISymbol ans = F.symbol("$ans", Context.GLOBAL_CONTEXT_NAME, null, this);
    ans.assignValue(fAnswer, false);
    // ans.putDownRule(IPatternMatcher.SET, true, ans, fAnswer, false);
    final IAST messages = fLineMessages;
    fLineMessages = null;
    if (fOutListDisabled) {
      return;
    }
    fEvalHistory.addInOut(inExpr, fAnswer, messages);
  }

  /**
   * Remember a message generated while the current line is evaluated, for
   * <code>MessageList(n)</code>.
   *
   * @param message the <code>HoldForm(symbol::tag)</code> entry
   */
  public void addLineMessage(IExpr message) {
    if (fLineMessages == null) {
      fLineMessages = F.ListAlloc();
    }
    fLineMessages.append(message);
  }

  /**
   * The messages generated so far while the current line is evaluated.
   *
   * @return a list of <code>HoldForm(symbol::tag)</code> entries
   */
  public IAST lineMessages() {
    return fLineMessages == null ? F.CEmptyList : fLineMessages.copy();
  }

  /**
   * Forget the messages of the current line; for front ends that end a line without
   * {@link #addInOut(IExpr, IExpr)}.
   */
  public void clearLineMessages() {
    fLineMessages = null;
  }

  /**
   * Empty the caches of results this engine keeps: the remembered expressions, the machine
   * precision results and the integration results.
   */
  public void clearSystemCaches() {
    if (globalASTCache != null) {
      globalASTCache.invalidateAll();
    }
    if (fRememberedResults != null) {
      fRememberedResults.invalidateAll();
    }
    if (doublePrecisionCache != null) {
      doublePrecisionCache.invalidateAll();
    }
    if (globalObjectCache != null) {
      globalObjectCache.invalidateAll();
    }
    if (rubiASTCache != null) {
      rubiASTCache.invalidateAll();
    }
  }

  /**
   * A definition or a setting changed which every engine can see, so no result which was found
   * before the change counts as final any more, see {@link #isFixedPoint(IAST, boolean)}.
   */
  public final static void incEpoch() {
    incEpoch(null);
  }

  /**
   * A definition changed: no result which an engine that can see it found before counts as final
   * any more. The <code>Global`</code> symbols of an engine are its own, so a change of one of them
   * leaves the fixed points of the other engines valid. Otherwise a session which makes definitions
   * would keep the others evaluating their stored expressions again, level by level, and a deep one
   * could exceed the recursion limit.
   *
   * @param epochs the engines which see the definition, {@link Context#getEpochs()};
   *        <code>null</code> for all engines
   */
  public final static void incEpoch(final DefinitionEpochs epochs) {
    if (EPOCH_DEFERRING_THREADS.get() > 0) {
      final boolean[] deferral = EPOCH_DEFERRAL.get();
      if (deferral != null) {
        deferral[0] = true;
        return;
      }
    }
    final long epoch = incValueEpoch(epochs);
    (epochs == null ? SHARED_EPOCHS : epochs).hard.accumulateAndGet(epoch, Math::max);
    ALL_EPOCHS.hard.accumulateAndGet(epoch, Math::max);
  }

  /**
   * The state of this engine changed in a way which can make an expression evaluate to something
   * else: its assumptions, its working precision, the value it keeps for a <code>$</code> variable.
   * Unlike {@link #incEpoch()} this leaves the fixed points of other engines valid. With a move of
   * the global epoch every session of a server evaluated its stored expressions again whenever
   * another session changed its assumptions or its precision.
   */
  public final void engineStateChanged() {
    fStateEpoch = EPOCH_CLOCK.incrementAndGet();
  }

  /** The changes of the symbols which only this engine and its copies see. */
  public final DefinitionEpochs getOwnEpochs() {
    return fOwnEpochs;
  }

  /** The epoch of the last change which concerns this engine. */
  private long currentEpoch() {
    return Math.max(definitionEpoch(), fStateEpoch);
  }

  /** The epoch of the last change of a definition or a value which this engine can see. */
  private long definitionEpoch() {
    return fForeignSymbols ? ALL_EPOCHS.last.get()
        : Math.max(SHARED_EPOCHS.last.get(), fOwnEpochs.last.get());
  }

  /** Like {@link #definitionEpoch()} for {@link DefinitionEpochs#hard}. */
  private long hardDefinitionEpoch() {
    return fForeignSymbols ? ALL_EPOCHS.hard.get()
        : Math.max(SHARED_EPOCHS.hard.get(), fOwnEpochs.hard.get());
  }

  /**
   * This engine evaluates a symbol of the context <code>context</code>. An expression can be handed
   * from one engine to another, with the <code>Global`</code> symbols of the first one in it. From
   * then on the changes of all engines concern this one.
   */
  public final void usesContext(final Context context) {
    if (!fForeignSymbols && context != null) {
      final DefinitionEpochs epochs = context.getEpochs();
      if (epochs != null && epochs != fOwnEpochs) {
        fForeignSymbols = true;
      }
    }
  }

  /**
   * Run <code>installer</code> and move the epoch once at its end instead of for every change it
   * makes. For the rules which are installed in the background at start-up: an epoch move per rule
   * left every fixed point stamp stale during the first seconds of a session, so stored deep
   * expressions were evaluated again level by level and could exceed the recursion limit. The
   * installed rules are only read once the installation has finished. Only the changes of the
   * calling thread are deferred; the changes of other threads move the epoch at once.
   *
   * @param installer the code which installs the rules
   */
  public static void withDeferredEpoch(final Runnable installer) {
    if (EPOCH_DEFERRAL.get() != null) {
      // nested: the outermost call moves the epoch
      installer.run();
      return;
    }
    final boolean[] deferral = new boolean[1];
    EPOCH_DEFERRAL.set(deferral);
    EPOCH_DEFERRING_THREADS.incrementAndGet();
    try {
      installer.run();
    } finally {
      EPOCH_DEFERRING_THREADS.decrementAndGet();
      EPOCH_DEFERRAL.remove();
      if (deferral[0]) {
        incEpoch();
      }
    }
  }

  /**
   * Move the epoch for a new own value of a variable, and answer the new epoch, which the
   * variable keeps as the time of its change. Unlike {@link #incEpoch()} this leaves the fixed
   * points in which the variable does not occur valid.
   * <p>
   * Only for a variable whose value no condition and no pattern test has read: the value of such a
   * variable can decide whether a rule applies to an expression which does not contain it, as
   * <code>f[x_] := x /; flag</code> decides for <code>f[1]</code>.
   *
   * @param epochs the engines which see the variable, {@link Context#getEpochs()};
   *        <code>null</code> for all engines
   * @return the epoch of the change
   * @see org.matheclipse.core.expression.Symbol#assignValue(IExpr, boolean)
   */
  public final static long incValueEpoch(final DefinitionEpochs epochs) {
    final long epoch = EPOCH_CLOCK.incrementAndGet();
    (epochs == null ? SHARED_EPOCHS : epochs).last.accumulateAndGet(epoch, Math::max);
    ALL_EPOCHS.last.accumulateAndGet(epoch, Math::max);
    return epoch;
  }

  /**
   * <code>true</code> while a condition, a pattern test or a right-hand side with a condition is
   * evaluated, i.e. code whose result decides whether an expression evaluates at all. A variable
   * read in there gives up the cheap invalidation of {@link #incValueEpoch(DefinitionEpochs)} for good.
   */
  public final boolean isConditionScope() {
    return fConditionDepth > 0;
  }

  /**
   * Enter a scope in the sense of {@link #isConditionScope()}; pair with
   * {@link #exitConditionScope()}.
   */
  public final void enterConditionScope() {
    fConditionDepth++;
  }

  public final void exitConditionScope() {
    fConditionDepth--;
  }

  /**
   * Leave every scope in the sense of {@link #isConditionScope()} for a moment, so that the
   * bookkeeping of <code>Block</code> and of an iterator - saving the outer value and rules of a
   * variable, giving it the local ones and putting the outer ones back - doesn't count as a read
   * or change by a condition. Pair with {@link #resumeConditionScope(int)}.
   *
   * @return the condition depth to resume
   */
  public final int suspendConditionScope() {
    final int conditionDepth = fConditionDepth;
    fConditionDepth = 0;
    return conditionDepth;
  }

  /**
   * Return to the scopes which {@link #suspendConditionScope()} left.
   *
   * @param conditionDepth what {@link #suspendConditionScope()} returned
   */
  public final void resumeConditionScope(int conditionDepth) {
    fConditionDepth = conditionDepth;
  }

  /**
   * For every evaluation, store the list of modified variables in an internal list.
   *
   * @param arg0
   */
  public final boolean addModifiedVariable(ISymbol arg0) {
    return fModifiedVariablesList != null ? fModifiedVariablesList.add(arg0) : false;
  }

  /**
   * Add a single information step to the currently defined trace stack. The <code>inputExpr</code>
   * hasn't changed but an additional information was inserted.
   *
   * @param inputExpr the input expression
   * @param listOfHints this hints will be used in the eval trace listener
   * @see #setStepListener(IEvalStepListener)
   */
  public void addTraceInfoStep(IExpr inputExpr, IAST listOfHints) {
    addTraceInfoStep(StepLevel.RULE, inputExpr, listOfHints);
  }

  /**
   * Add a single information step of the given {@link StepLevel} to the currently defined trace
   * stack. The <code>inputExpr</code> hasn't changed but an additional information was inserted.
   *
   * @param level see {@link StepLevel}
   */
  public void addTraceInfoStep(int level, IExpr inputExpr, IAST listOfHints) {
    if (isTraceLevel(level) && inputExpr.isPresent()) {
      fTraceStack.add(inputExpr, inputExpr, getRecursionCounter(), -1, listOfHints);
    }
  }

  /**
   * Add a single step to the currently defined trace stack.
   *
   * @param inputExpr the input expression
   * @param rewrittenExpr the rewritten input expression
   * @param listOfHints this hints will be used in the eval trace listener
   * @see #setStepListener(IEvalStepListener)
   */
  public void addTraceStep(IExpr inputExpr, IExpr rewrittenExpr, IAST listOfHints) {
    addTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, listOfHints);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack.
   *
   * @param level see {@link StepLevel}
   * @see #isTraceLevel(int)
   */
  public void addTraceStep(int level, IExpr inputExpr, IExpr rewrittenExpr, IAST listOfHints) {
    if (isTraceLevel(level) && rewrittenExpr.isPresent()) {
      fTraceStack.add(inputExpr, rewrittenExpr, getRecursionCounter(), -1, listOfHints);
    }
  }

  /**
   * Add a single step to the currently defined trace stack and evaluate the <code>rewrittenExpr
   * </code> expression.
   *
   * @param inputExpr the input expression
   * @param evaluatedExpr the already evaluated expression
   * @param list
   */
  public IExpr addTraceStep(IExpr inputExpr, IExpr evaluatedExpr, IExpr... list) {
    return addTraceStep(StepLevel.RULE, inputExpr, evaluatedExpr, list);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack and
   * evaluate the <code>evaluatedExpr</code> expression.
   *
   * @param level see {@link StepLevel}
   */
  public IExpr addTraceStep(int level, IExpr inputExpr, IExpr evaluatedExpr, IExpr... list) {
    if (ToggleFeature.SHOW_STEPS && fTraceMode && evaluatedExpr.isPresent()) {
      if (fTraceStack != null && level <= fTraceStack.stepLevel()) {
        IASTAppendable listOfHints = F.ast(S.List, list.length + 1);
        listOfHints.appendAll(list, 0, list.length);
        fTraceStack.add(inputExpr, evaluatedExpr, getRecursionCounter(), -1, listOfHints);
        IExpr evaluatedResult = evaluate(evaluatedExpr);
        listOfHints.append(evaluatedResult);
        return evaluatedResult;
      }
      return evaluate(evaluatedExpr);
    }
    return evaluatedExpr;
  }

  public IExpr addTraceStep(IExpr inputExpr, IExpr rewrittenExpr, String ruleName) {
    return addTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, ruleName);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack.
   *
   * @param level see {@link StepLevel}
   */
  public IExpr addTraceStep(int level, IExpr inputExpr, IExpr rewrittenExpr, String ruleName) {
    IASTMutable listOfHints = pushTraceStep(level, inputExpr, rewrittenExpr, ruleName);
    if (listOfHints != null) {
      listOfHints.set(3, rewrittenExpr);
    }
    return rewrittenExpr;
  }

  public void addTraceStep(Supplier<IExpr> inputExpr, IExpr rewrittenExpr, IAST listOfHints) {
    addTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, listOfHints);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack. The
   * input expression is only built if a listener asks for steps of this level.
   *
   * @param level see {@link StepLevel}
   */
  public void addTraceStep(int level, Supplier<IExpr> inputExpr, IExpr rewrittenExpr,
      IAST listOfHints) {
    if (isTraceLevel(level)) {
      fTraceStack.add(inputExpr.get(), rewrittenExpr, getRecursionCounter(), -1, listOfHints);
    }
  }

  /**
   * Add a single step to the currently defined trace stack.
   *
   * @param inputExpr the input expression
   * @param rewrittenExpr the rewritten input expression
   * @param listOfHints list of hints parameters
   */
  public void addTraceStep(Supplier<IExpr> inputExpr, Supplier<IExpr> rewrittenExpr,
      IAST listOfHints) {
    addTraceStep(StepLevel.RULE, inputExpr, rewrittenExpr, listOfHints);
  }

  /**
   * Add a single step of the given {@link StepLevel} to the currently defined trace stack. Neither
   * expression is built unless a listener asks for steps of this level.
   *
   * @param level see {@link StepLevel}
   */
  public void addTraceStep(int level, Supplier<IExpr> inputExpr, Supplier<IExpr> rewrittenExpr,
      IAST listOfHints) {
    if (isTraceLevel(level)) {
      fTraceStack.add(inputExpr.get(), rewrittenExpr.get(), getRecursionCounter(), -1, listOfHints);
    }
  }

  /**
   * Get the {@link FixedPrecisionApfloatHelper} for fixed precision calculations.
   *
   * @return <code>null</code> if the apfloat helper isn't set in {@link #setNumericPrecision(long)}
   *         or {@link #setNumericMode(boolean, long, int)}
   */
  public FixedPrecisionApfloatHelper apfloatHelper() {
    return fApfloatHelper;
  }

  /**
   * Compute the default &quot;is zero&quot; tolerance for {@link Apfloat} /
   * {@link org.apfloat.Apcomplex} values using the working precision of this engine's
   * {@link #apfloatHelper()}.
   *
   * @return the default tolerance at {@code apfloatHelper().precision()}
   * @see ApfloatTolerance#defaultZeroEpsilon(long)
   */
  public Apfloat defaultApfloatZeroEpsilon() {
    return ApfloatTolerance.defaultZeroEpsilon(apfloatHelper().precision());
  }

  /**
   * Begin ({@link S#Begin}) the new context <code>contextName</code>
   * 
   * @param contextName
   * @param parentContext
   * @return the new package context
   */
  public Context begin(String contextName, Context parentContext) {
    fContextPathStack.push(fContextPath);
    fContextPath = fContextPath.copy();
    Context packageContext = fContextPath.getContext(contextName, parentContext);
    setContext(packageContext);
    return packageContext;
  }


  /**
   * Begin ({@link S#BeginPackage}) the new package context <code>contextName</code>
   * 
   * @param contextName the name of the package context
   * @return the new package context
   */
  public Context beginPackage(String contextName) {
    fContextPathStack.push(fContextPath);
    Context packageContext = fContextPath.getContext(contextName);
    // the package knows the contexts that were known before it, so a name means the same symbol
    // inside it as outside
    setContextPath(new ContextPath(packageContext, fContextPath));
    fContextPath.addPackage(contextName);
    return packageContext;
  }

  /**
   * Check the number of arguments (by calling {@link IFunctionEvaluator#expectedArgSize(IAST)} and
   * print a {@link Errors#printArgMessage(IAST, int[], EvalEngine)} message to error stream if
   * necessary.
   * 
   * @param ast the abstract syntax tree representing the function call
   * @param functionEvaluator the function evaluator to check argument sizes
   */
  public @AllowNIL IAST checkBuiltinArgsSize(final IAST ast, final IFunctionEvaluator functionEvaluator) {
    int[] expected;
    final int argSize = ast.argSize();
    if ((expected = functionEvaluator.expectedArgSize(ast)) != null) {
      if (expected.length == 2) {
        if (argSize < expected[0] || argSize > expected[1]) {
          if (argSize < expected[0]) {
            return Errors.printArgMessage(ast, expected, this);
          } else if (argSize > expected[1]) {
            return Errors.printArgMessage(ast, expected, this);
          }
        }
      } else if (expected.length > 2) {
        // `1` called with `2` arguments; `3` arguments are expected.
        return Errors.printMessage(ast.topHead(), "argrx",
            F.list(ast.topHead(), F.ZZ(expected.length), F.ZZ(2)), this);
      }
    }
    return F.NIL;
  }

  /**
   * Check the number of arguments (by calling {@link IFunctionEvaluator#expectedArgSize(IAST)} if
   * requested and transform the <code>ast</code> from an <i>operator form</i> to <i>normal form</i>
   * if it is allowed.
   *
   * @param ast
   * @param functionEvaluator
   */
  public OptionsResult checkBuiltinArguments(IAST ast, final IFunctionEvaluator functionEvaluator) {
    int[] expected;
    int argSize = ast.argSize();
    OptionsResult opres = new OptionsResult(ast, argSize, null);
    if ((expected = functionEvaluator.expectedArgSize(ast)) != null) {
      if (expected.length == 2 && !ast.isBuiltInFunction()) {
        return null;
      } else if (expected.length == 3 && expected[2] > 0) {
        switch (expected[2]) {
          case 1:
            if (ast.isAST1()) {
              opres.result = F.operatorForm1Append(ast);
              if (opres.result.isNIL()) {
                return null;
              }
            } else if (ast.head().isAST()) {
              // An operator form takes exactly one argument: Extract(spec) applied to it becomes
              // Extract(argument, spec). Applied to any other number it used to fall through to
              // the arity check below, which reads the count against the direct form and let it
              // pass - Extract(OptionValue(y))[a, b, c] was then evaluated as though it were the
              // three argument Extract, and failed inside Part.
              // `1` called with `2` arguments; 1 argument is expected.
              Errors.printMessage(ast.topHead(), "argx", F.list(ast.head(), F.ZZ(ast.argSize())),
                  this);
              return null;
            }
            break;
          case 2:
            if (ast.head().isAST1()) {
              if (!ast.isAST1()) {
                // the operator form takes exactly one subject: Map(f)(1, 2) must not become the
                // level specification form Map(f, 1, 2)
                // `1` called with `2` arguments; 1 argument is expected.
                Errors.printArgMessage(ast, IFunctionEvaluator.ARGS_1_1, this);
                return null;
              }
              opres.result = F.operatorForm2Prepend(ast, expected, this);
              if (opres.result.isNIL()) {
                return null;
              }
            }
            break;
          case 3:
            if (ast.head().isAST1()) {
              // the operator form takes the remaining arguments of the direct form as subjects
              final int minSubjects = Math.max(1, expected[0] - 1);
              final int maxSubjects = expected[1] - 1;
              if (argSize < minSubjects || argSize > maxSubjects) {
                Errors.printArgMessage(ast, new int[] {minSubjects, maxSubjects}, this);
                return null;
              }
              opres.result = F.operatorForm2Prepend(ast, expected, this);
              if (opres.result.isNIL()) {
                return null;
              }
            }
            break;
          default:
        }
      }

      ast = opres.result;
      argSize = ast.argSize();
      if (argSize < expected[0] || argSize > expected[1]
          || (expected[1] == Integer.MAX_VALUE && expected.length == 2)) {
        if (ast.isAST1() && expected.length > 2) {
          // because an operator form is allowed do not print a message
          return null;
        }
        if (argSize < expected[0]) {
          Errors.printArgMessage(ast, expected, this);
          return null;
        }
        if (argSize > expected[0]) {
          OptionsResult temp = getOptions(functionEvaluator, opres, ast, expected);
          if (temp == UNKNOWN_OPTION_RESULT) {
            return null;
          }
          if (temp != null) {
            return temp;
          }
        }
        if (argSize > expected[1]) {
          Errors.printArgMessage(ast, expected, this);
          return null;
        }

      }
    }
    if (functionEvaluator instanceof AbstractFunctionOptionEvaluator
        || functionEvaluator instanceof AbstractCoreFunctionOptionEvaluator) {
      opres = getOptions(functionEvaluator, opres, ast, expected);
      if (opres == UNKNOWN_OPTION_RESULT) {
        return null;
      }
    }

    return opres;
  }

  /**
   * Test if the experimental message was printed at least once for a symbol.
   *
   * @param symbol
   */
  public boolean containsExperimental(IBuiltInSymbol symbol) {
    return experimentalSymbols.containsKey(symbol);
  }

  /**
   * Copy this EvalEngine into a new EvalEngine. The copied engine is used in function <code>
   * TimeConstrained</code> to stop a thread after T seconds.
   * 
   */
  public synchronized EvalEngine copy() {
    EvalEngine engine = new EvalEngine();
    engine.rubiASTCache = null; // rememberASTCache;
    engine.rememberMap = rememberMap;
    engine.onceMap = onceMap;
    engine.fAnswer = fAnswer;
    engine.fAssumptions = fAssumptions;
    engine.fContextPath = fContextPath.copy();
    engine.fOwnEpochs = fOwnEpochs;
    engine.fForeignSymbols = fForeignSymbols;
    engine.fBuiltinOptions = fBuiltinOptions;
    engine.fSessionObjects = fSessionObjects;
    engine.fLibraryFunction = fLibraryFunction;
    engine.fUsedOptions = fUsedOptions;
    engine.fErrorPrintStream = fErrorPrintStream;
    engine.fEvalLHSMode = fEvalLHSMode;
    engine.fEvalRHSMode = fEvalRHSMode;
    engine.fDisabledTrigRules = fDisabledTrigRules;
    engine.fFileSystemEnabled = fFileSystemEnabled;
    engine.fFileSandboxRoot = fFileSandboxRoot;
    engine.fCurrentDirectory = fCurrentDirectory;
    engine.fIterationLimit = fIterationLimit;
    engine.fModifiedVariablesList = fModifiedVariablesList;
    engine.fNotationContext = fNotationContext;
    engine.fNumericMode = fNumericMode;
    // engine.fNumericPrecision = fNumericPrecision;
    // the precision as it is: a helper of the machine precision in a copy which the original
    // hasn't would compute arbitrary precision numbers outside N() to 14 digits
    engine.fApfloatHelper = fApfloatHelper;
    // engine.fApfloatHelperDouble = new
    // FixedPrecisionApfloatHelper(ParserConfig.MACHINE_PRECISION);
    engine.fSignificantFigures = fSignificantFigures;
    engine.fEvalHistory = fEvalHistory;
    engine.fOptionsStack = fOptionsStack != null ? (OptionsStack) fOptionsStack.clone() : null;
    engine.fOutListDisabled = fOutListDisabled;
    engine.fOutPrintStream = fOutPrintStream;
    engine.fOnOffMap = fOnOffMap;
    if (fDollarSymbolMap == null) {
      // an engine and its copies are one kernel: a $ value assigned in either is seen by both
      fDollarSymbolMap = new IdentityHashMap<IBuiltInSymbol, IExpr>();
    }
    engine.fDollarSymbolMap = fDollarSymbolMap;
    engine.fOnOffMode = fOnOffMode;
    engine.fOnOffUnique = fOnOffUnique;
    engine.fOnOffUniqueMap = fOnOffUniqueMap;
    engine.fPackageMode = fPackageMode;
    engine.fQuietMode = fQuietMode;
    engine.fReapList = fReapList;
    engine.fRecursionCounter = 0;
    engine.fRecursionLimit = fRecursionLimit;
    engine.fRelaxedSyntax = fRelaxedSyntax;
    engine.fTimeConstrainedMillis = fTimeConstrainedMillis;
    // the constants C(k) go on counting in the copy: a Solve in a TimeConstrained worker named
    // its integer family C(1), the constant DSolve already had
    engine.fConstantCounter = fConstantCounter;
    engine.fSessionID = fSessionID;
    // engine.fStopRequested = false;
    engine.fTogetherMode = fTogetherMode;
    engine.fExpandCoefficientsMode = fExpandCoefficientsMode;
    engine.fNoSimplifyMode = fNoSimplifyMode;
    engine.fTraceMode = fTraceMode;
    engine.fTraceStack = fTraceStack;
    engine.f$Input = f$Input;
    engine.f$InputFileName = f$InputFileName;
    engine.stackBegin();
    // fCopiedEngine = engine;
    return engine;
  }

  /**
   * A copy of this engine for evaluating on another thread <i>at the same time</i> as this engine,
   * as the kernels of <code>ParallelTable</code> do. {@link #copy()} is meant for a thread which
   * takes the evaluation over and shares the mutable state of this engine; here everything which is
   * not safe to use from two threads at once is replaced: the remember and <code>Once</code>
   * caches, the <code>Reap</code> list, the trace stack and the <code>Out</code> history.
   *
   * @return the copy
   */
  public synchronized EvalEngine copyParallel() {
    EvalEngine engine = copy();
    engine.rememberMap = new IdentityHashMap<Object, IExpr>();
    engine.onceMap = null;
    engine.fReapList = null;
    engine.fModifiedVariablesList = null;
    engine.fTraceMode = false;
    engine.fTraceStack = null;
    engine.fOutListDisabled = true;
    engine.fEvalHistory = null;
    return engine;
  }

  public synchronized EvalEngine copyInit() {
    EvalEngine engine = new EvalEngine();
    engine.fRandomSeed = fRandom.nextLong();
    engine.fRandom.setSeed(engine.fRandomSeed);
    engine.fSessionID = this.fSessionID;
    engine.fRecursionLimit = this.fRecursionLimit;
    engine.fIterationLimit = this.fIterationLimit;
    engine.fOutPrintStream = this.fOutPrintStream;
    engine.fErrorPrintStream =
        this.fErrorPrintStream == null ? this.fOutPrintStream : this.fErrorPrintStream;
    engine.fRelaxedSyntax = this.fRelaxedSyntax;
    engine.fOutListDisabled = true;
    engine.init();
    return engine;
  }

  /**
   * Decrement the counter for the constant {@link S#C} expressions. {@link F#C(int)} - represents
   * the `n`-th constant in a solution for an equation.
   * 
   */
  public int decConstantCounter() {
    return --fConstantCounter;
  }

  /**
   * Decrement the recursion counter by 1 and return the result.
   *
   * @return the decremented recursion counter
   */
  public int decRecursionCounter() {
    return --fRecursionCounter;
  }

  /**
   * End ({@link S#End}) the current context and return to the previous context.
   * 
   * @return the current context or <code>null</code>
   */
  public Context end() {
    if (fContextPathStack.size() > 0) {
      ContextPath p = fContextPath;
      Context c = fContextPath.currentContext();
      fContextPath = fContextPathStack.pop();
      fContextPath.synchronize(p);
      return c;
    }
    return null;
  }

  /**
   * Do something after the evaluation of the current input, which is what the user has entered or an
   * expression in a file: a change which that evaluation must not see.
   */
  public void afterInput(Runnable change) {
    if (fAfterInput == null) {
      fAfterInput = new ArrayList<Runnable>();
    }
    fAfterInput.add(change);
  }

  /** An input was evaluated: make the changes of {@link #afterInput(Runnable)}. */
  public void inputEvaluated() {
    if (fAfterInput != null) {
      final List<Runnable> changes = fAfterInput;
      fAfterInput = null;
      changes.forEach(Runnable::run);
    }
  }

  /** The number of contexts which were begun and haven't ended yet. */
  public int openContexts() {
    return fContextPathStack.size();
  }

  /**
   * End the contexts which a file has begun, because the evaluation of the file was stopped. What
   * they are nested in is as before; a package which was begun doesn't count as loaded.
   *
   * @param openContexts the number of contexts which were open before, see {@link #openContexts()}
   * @param loadedPackages tells whether a package was already loaded before
   */
  public void abandonContexts(int openContexts, Predicate<String> loadedPackages) {
    while (fContextPathStack.size() > openContexts) {
      final String contextName = fContextPath.currentContext().completeContextName();
      fContextPath = fContextPathStack.pop();
      if (!loadedPackages.test(contextName)) {
        fContextPath.removePackage(contextName);
      }
    }
  }

  /**
   * End the current package {@link S#EndPackage} context and return to the previous context.
   */
  public void endPackage() {
    if (fContextPathStack.size() > 0) {
      ContextPath p = fContextPath;
      Context c = fContextPath.currentContext();
      fContextPath = fContextPathStack.pop();
      fContextPath.synchronize(p);
      // first on the path, and only once: a package which is begun a second time, as FeynCalc.m
      // does for its add-ons, was put in front of itself
      while (fContextPath.contains(c)) {
        fContextPath.remove(c);
      }
      fContextPath.add(0, c);
    }
  }

  private IAST endTrace() {
    setTraceMode(false);
    IAST ast = ((TraceStack) fTraceStack).getList();
    fTraceStack = null;
    if (ast.size() > 1) {
      return ast.getAST(1);
    }
    return ast;
  }

  /**
   * Evaluate the i-th argument of <code>ast</code>. This method may set evaluation flags in <code>
   * ast</code> or <code>result0</code>
   *
   * @param result0 store the result of the evaluation in the i-th argument of the ast in <code>
   *     result0[0]</code>. <code>result0[0]</code> should be <code>F.NIL</code> if no evaluation
   *        occurred.
   * @param ast the original <code>ast</code> for which the arguments should be evaluated
   * @param arg the i-th argument of <code>ast</code>
   * @param i <code>arg</code> is the i-th argument of <code>ast</code>
   * @param isNumericFunction if <code>true</code> the <code>NumericFunction</code> attribute is set
   *        for the <code>ast</code>'s head
   */
  public IASTMutable evalArg(IASTMutable result0, final IAST ast, final IExpr arg, final int i,
      final boolean isNumericFunction) {
    if (fEvalRHSMode && arg.isAST()) {
      // a condition decides about the rule only at the top of its right-hand side; in an argument
      // like the rule list of lhs /. {a_ /; test[a] :> b} it is just an expression
      fEvalRHSMode = false;
      try {
        return evalArg(result0, ast, arg, i, isNumericFunction);
      } finally {
        fEvalRHSMode = true;
      }
    }
    final IExpr evaledArg;
    if (isNumericFunction) {
      evaledArg = evalLoop(arg);
    } else {
      boolean isNumericMode = fNumericMode;
      try {
        // fNumericMode = false;
        setNumericMode(false);
        evaledArg = evalLoop(arg);
      } finally {
        // fNumericMode = isNumericMode;
        setNumericMode(isNumericMode);
      }
    }
    if (evaledArg.isPresent()) {
      if (result0.isNIL()) {
        result0 = ast.copy();
        result0.copyFlagsFrom(ast, Group.MATRIX_OR_VECTOR);
        if (isNumericFunction && evaledArg.isNumericArgument(true)) {
          result0.addFlag(Flag.CONTAINS_NUMERIC_ARG);
        }
      }
      result0.set(i, evaledArg);
    } else {
      if (isNumericFunction && arg.isNumericArgument(false)) {
        ast.addFlag(Flag.CONTAINS_NUMERIC_ARG);
      }
    }
    return result0;
  }

  /**
   * Whether the exponent of <code>Power(base, exponent)</code> stays exact under <code>N</code>: a
   * rational number, or a complex one with rational parts, of a base which isn't a numeric quantity. <code>N(a^2 + 1/3*b)</code> is
   * <code>a^2 + 0.333333*b</code> and <code>N(x^(2/3))</code> stays <code>x^(2/3)</code>, while
   * <code>N(2^x)</code> is <code>2.0^x</code> and <code>N(x^Pi)</code> is <code>x^3.14159</code>.
   */
  private static boolean isExactExponentKept(IAST ast, IExpr exponent) {
    return ast.isPower() && (exponent.isRational() || exponent instanceof IComplex)
        && !ast.base().isNumericArgument(true);
  }

  /**
   * The numeric value of <code>Power(base, exponent)</code> which needs the exponent before it is
   * evaluated to an inexact number:
   * <ul>
   * <li><code>E^x</code> is <code>Exp(x)</code>: one function, one result and one message for the
   * literal <code>E^(-700.)</code> and a computed inexact exponent like <code>N(E^(-700))</code>
   * <li>a machine number to an exact rational or integer power, also beyond the double range
   * <li>the <code>n</code>-th root of an exact number beyond the double range
   * </ul>
   *
   * @param power a binary {@link S#Power} function
   * @param isNumericArgument <code>true</code> if <code>power</code> contains an inexact number
   * @return the result wrapped in a unary <code>Power</code> or <code>Exp</code>, which evaluates to
   *         the result itself; <code>F.NIL</code> if the arguments are evaluated as usual
   */
  private @AllowNIL IASTMutable evalPowerExactExponent(final IAST power,
      final boolean isNumericArgument) {
    final IExpr base = power.base();
    final IExpr exponent = power.exponent();
    if (base == S.E) {
      if ((isNumericArgument && exponent.isInexactNumber())
          || (isDoubleMode() && exponent.isNumericFunction())) {
        // don't use F.Exp() here; it creates a `Power(E, exponent)` expression again
        return F.unaryAST1(S.Exp, exponent);
      }
      return F.NIL;
    }
    if (isArbitraryMode()) {
      return F.NIL;
    }
    IExpr temp = F.NIL;
    if (base instanceof Num) {
      if (isNumericArgument) {
        if (exponent instanceof IFraction) {
          temp = Arithmetic.Power.machineHalfPower((Num) base, (IFraction) exponent);
        } else if (exponent.isInteger()) {
          // a power beyond the double range by squaring
          temp = Arithmetic.Power.machineIntegerPower((Num) base, (IInteger) exponent);
        }
      }
    } else if (base instanceof ComplexNum) {
      if (isNumericArgument && exponent.isInteger()) {
        temp = Arithmetic.Power.machineIntegerPower((ComplexNum) base, (IInteger) exponent);
      }
    } else if (fNumericMode) {
      temp = ApfloatNum.intPowerFractionNumeric(power, this);
    }
    // the evaluation needs an IASTMutable back: a unary `Power` instead of the number itself
    return temp.isPresent() ? F.unaryAST1(S.Power, temp) : F.NIL;
  }

  /**
   * Evaluate the right-hand side of an assignment. A <code>Return(value)</code> which leaves it
   * assigns the value on its way: <code>f(n_) := f(n) = (If(n>3, Return(0)); n)</code> remembers
   * <code>f(4)</code> too.
   */
  private IASTMutable evalSetArgs(final IAST ast, final int attributes) {
    try {
      return evalArgs(ast, attributes, false);
    } catch (ReturnException re) {
      if (re.getClass() == ReturnException.class && re.getForm().isNIL() && ast.isAST2()) {
        evaluate(F.Set(ast.arg1(), re.getValue()));
      }
      throw re;
    }
  }

  /**
   * Evaluate the arguments of the given ast, taking the attributes <code>
   * HoldFirst, NHoldFirst, HoldRest, NHoldRest, NumericFunction</code> into account.
   *
   * @param ast
   * @param attributes
   * @param numericFunction if <code>true</code> evaluate the arguments of an {@link S#N} function
   *        expression
   * @return <code>F.NIL</code> is no evaluation was possible
   */
  public IASTMutable evalArgs(final IAST ast, final int attributes, boolean numericFunction) {
    final int astSize = ast.size();

    if (astSize > 1) {
      if (!numericFunction) {
        numericFunction = isNumericArg(ast);
      }
      boolean numericMode = fNumericMode;
      boolean localNumericMode = fNumericMode;
      final boolean isNumericFunction =
          numericFunction || Attribute.NUMERICFUNCTION.isSetIn(attributes);
      // every use below needs a numeric function or a power: the test walks all nested lists, so
      // evaluating {{{...}}} level by level used to cost the square of the depth
      final boolean isNumericArgument =
          (isNumericFunction || ast.isPower()) && ast.isNumericArgument(true)
              && !(Attribute.LISTABLE.isSetIn(attributes) && hasMixedList(ast));
      if (ast.isPower()) {
        IASTMutable temp = evalPowerExactExponent(ast, isNumericArgument);
        if (temp.isPresent()) {
          return temp;
        }
      }
      if (isNumericFunction && isNumericArgument) {
        localNumericMode = true;
        final long significancePrecision = significancePrecision(ast);
        if (significancePrecision > 0) {
          // an argument of a precision of its own: the exact arguments become numbers of that
          // precision, not machine numbers which would cut its digits; also in the numeric mode of
          // a surrounding list like {1.5,x*(1+2*I)}
          final long oldPrecision = getNumericPrecision();
          setNumericPrecision(significancePrecision);
          try {
            return evalArgs(ast, attributes, numericFunction);
          } finally {
            setNumericPrecision(oldPrecision);
          }
        }
      }

      // IASTMutable[] rlist = new IASTMutable[1];
      // rlist[0] = F.NIL;
      IASTMutable rlist = F.NIL;
      // memoized in an eval flag: one scan answers every special-argument test of the loop
      final boolean hasSpecialArg = ast.hasSpecialArg();
      IExpr x = ast.arg1();
      if (!Attribute.HOLDFIRST.isAnySetIn(attributes)) {
        // the HoldFirst attribute is disabled
        try {
          if (!hasSpecialArg || !x.isAST(S.Unevaluated)) {
            selectNumericMode(attributes, ISymbol.NHOLDFIRST, localNumericMode);
            rlist = evalArg(rlist, ast, x, 1, isNumericFunction);
            if (astSize == 2 && rlist.isPresent()) {
              return rlist;
            }
          }
        } finally {
          if (Attribute.NHOLDFIRST.isSetIn(attributes)) {
            // fNumericMode = numericMode;
            setNumericMode(numericMode);
          }
        }
      } else {
        // the HoldFirst attribute is set here
        if (!ast.isHoldAllCompleteAST()) {
          try {
            if (x.isAST(S.Evaluate)) {
              selectNumericMode(attributes, ISymbol.NHOLDFIRST, localNumericMode);
              rlist = evalArg(rlist, ast, x, 1, isNumericFunction);
              if (astSize == 2 && rlist.isPresent()) {
                return rlist;
              }
            }
          } finally {
            if (Attribute.NHOLDFIRST.isSetIn(attributes)) {
              // fNumericMode = numericMode;
              setNumericMode(numericMode);
            }
          }
        }
      }

      if (astSize > 2) {
        if (!Attribute.HOLDREST.isAnySetIn(attributes)) {
          // the HoldRest attribute is disabled
          numericMode = fNumericMode;
          try {
            final boolean nMode = localNumericMode;
            for (int i = 2; i < ast.size(); i++) {
              IExpr arg = ast.get(i);
              if (i == 2 && (nMode || fNumericMode) && isExactExponentKept(ast, arg)) {
                // x^2 and Sqrt(x) keep their exact exponent: only the base is numericized
                continue;
              }
              if (!hasSpecialArg || !arg.isUnevaluated()) {
                selectNumericMode(attributes, ISymbol.NHOLDREST, nMode);
                rlist = evalArg(rlist, ast, arg, i, isNumericFunction);
              }
            }
          } finally {
            if (Attribute.NHOLDREST.isSetIn(attributes)) {
              // fNumericMode = numericMode;
              setNumericMode(numericMode);
            }
          }
        } else {
          // the HoldRest attribute is set here
          if (!ast.isHoldAllCompleteAST()) {
            numericMode = fNumericMode;
            try {
              selectNumericMode(attributes, ISymbol.NHOLDREST, localNumericMode);
              for (int i = 2; i < ast.size(); i++) {
                IExpr arg = ast.get(i);
                if (arg.isAST(S.Evaluate)) {
                  rlist = evalArg(rlist, ast, arg, i, isNumericFunction);
                }
              }
            } finally {
              if (Attribute.NHOLDREST.isSetIn(attributes)) {
                // fNumericMode = numericMode;
                setNumericMode(numericMode);
              }
            }
          }
        }
      }
      if (isNumericFunction //
          && !isNumericArgument //
          && rlist.isNIL() //
          && ast.isNumericArgument(true)
          && !(Attribute.LISTABLE.isSetIn(attributes) && hasMixedList(ast))) {
        // one of the arguments is a numeric value
        if (ast.isPower() && ast.base() == S.E) {
          // don't use F.Exp() here; it creates a `Power(E, exponent)` expression again
          return F.unaryAST1(S.Exp, ast.exponent());
        }
        return evalArgs(ast, attributes, isNumericFunction);
      }
      return rlist;
    }
    return F.NIL;
  }

  /**
   * Test if an argument of <code>ast</code> is a list with exact and inexact numbers. A listable
   * function threads over such a list, and each element decides on its own: <code>-{Pi, 2.5}</code>
   * is <code>{-Pi, -2.5}</code>, also if the list is the value of a function call.
   */
  private static boolean hasMixedList(final IAST ast) {
    return ast.exists(x -> x.isList() && x.has(IExpr::isInexactNumber, false)
        && !isInexactList((IAST) x));
  }

  private static boolean isInexactList(final IAST list) {
    return list.isUniformAny(UniformFlags.REAL | UniformFlags.DOUBLECOMPLEX)
        || list.forAll(x -> x.isInexactNumber() || (x.isList() && isInexactList((IAST) x)));
  }

  /**
   * The precision for the numeric evaluation of the arguments of <code>ast</code> if one of them
   * has a precision of its own and the engine has no arbitrary precision, see
   * {@link ApfloatNum#isSignificanceTracked()}.
   *
   * @return <code>0</code> if the precision of the engine stays
   */
  private long significancePrecision(final IAST ast) {
    // the numbers of the input give the engine a precision for the whole input: next to a number
    // of a higher one it is no precision which was asked for
    if (isArbitraryMode()
        && (fRequestedPrecision > 0L || getNumericPrecision() != fInputPrecision)) {
      return 0L;
    }
    long precision = 0L;
    boolean exactArgument = false;
    boolean tracked = false;
    boolean untracked = false;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (hasOwnPrecision(arg)) {
        // a number of a precision of its own; a numerical algorithm returns its digits untracked
        precision = Math.max(precision, ownPrecision(arg));
        if (isTracked(arg)) {
          tracked = true;
        } else {
          untracked = true;
        }
      } else if (arg.isList()) {
        // a listable function threads over the list: its numbers keep their precision
        precision = Math.max(precision, listPrecision((IAST) arg, 0));
        if (!exactArgument && arg.isNumericFunction(true)) {
          exactArgument = true;
        }
      } else if (!exactArgument && !arg.isInexactNumber() && arg.isNumericFunction(true)) {
        exactArgument = true;
      }
    }
    if (tracked && untracked && fApfloatHelper != null) {
      // the value of an exact number, which would be lowered to the precision of the engine
      exactArgument = true;
    }
    // without an exact argument to convert the precision of the engine stays: a change of it
    // starts a new evaluation epoch
    return exactArgument && (precision > getNumericPrecision() || !isArbitraryMode()) ? precision
        : 0L;
  }

  /**
   * The precision with which a numeric function of numbers is evaluated outside an arbitrary
   * precision evaluation: the lowest one of its arguments of a precision of their own, if all its
   * arguments are numbers and none is a machine number. Without it a function of several
   * arguments takes the machine precision of the engine: <code>EllipticF(a, m)</code> of two
   * 30-digit numbers gave a machine number. The arithmetic of <code>Plus, Times, Power</code> keeps
   * the precision of its operands by itself.
   *
   * @return <code>0</code> if the precision of the engine stays
   */
  private long numericArgumentPrecision(final ISymbol symbol, final IAST ast) {
    if (isArbitraryMode() || ast.argSize() < 1 || symbol == S.Plus || symbol == S.Times
        || symbol == S.Power) {
      return 0L;
    }
    long precision = Long.MAX_VALUE;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (hasOwnPrecision(arg)) {
        precision = Math.min(precision, arg.determinePrecision(false));
      } else if (!arg.isNumber() || arg.isInexactNumber()) {
        // a symbolic argument, or a machine number which decides the precision of the value
        return 0L;
      }
    }
    // a tracked precision below the machine one is no arbitrary precision of the engine
    return precision == Long.MAX_VALUE || precision <= ParserConfig.MACHINE_PRECISION ? 0L
        : precision;
  }

  /**
   * Test if <code>number</code> brings a precision of its own: a tracked one, or more digits than
   * machine precision. An exact value in an apfloat (a zero of infinite precision, which a solver
   * may return) has none - taken as the precision of the evaluation it would ask for infinitely
   * many digits of every fraction.
   */
  private static boolean hasOwnPrecision(IExpr number) {
    final long digits;
    final boolean tracked;
    if (number instanceof ApfloatNum && !Double.isNaN(((ApfloatNum) number).zeroAccuracy10())) {
      // a zero of a given accuracy: its value 0 has no digits, its accuracy is its precision
      return true;
    }
    if (number instanceof ApfloatNum) {
      digits = ((ApfloatNum) number).apfloatValue().precision();
      tracked = ((ApfloatNum) number).isSignificanceTracked();
    } else if (number instanceof ApcomplexNum) {
      // a complex number of a precision of its own, as a real one
      digits = ((ApcomplexNum) number).apcomplexValue().precision();
      tracked = ((ApcomplexNum) number).isSignificanceTracked();
    } else {
      return false;
    }
    if (digits == Apfloat.INFINITE) {
      return false;
    }
    return tracked || digits > ParserConfig.MACHINE_PRECISION || isBeyondMachineRange(number);
  }

  private static boolean isTracked(IExpr number) {
    return number instanceof ApfloatNum ? ((ApfloatNum) number).isSignificanceTracked()
        : number instanceof ApcomplexNum && ((ApcomplexNum) number).isSignificanceTracked();
  }

  /**
   * Test if a part of an arbitrary-precision <code>number</code> has no machine number: next to it
   * an exact number like <code>10^-400</code> must not become the machine number <code>0.0</code>.
   */
  private static boolean isBeyondMachineRange(IExpr number) {
    final org.apfloat.Apcomplex value = ((INumber) number).apcomplexValue();
    final long scale = value.scale();
    return !value.equals(org.apfloat.Apcomplex.ZERO)
        && (scale > 308 || scale < -306);
  }

  /**
   * The precision of a number with a {@link #hasOwnPrecision(IExpr) precision of its own} for the
   * numbers next to it: always one of arbitrary-precision numbers, as a calculation with a lower
   * one would stay one of machine numbers.
   */
  private static long ownPrecision(IExpr number) {
    return Math.max(number.determinePrecision(false), ParserConfig.MACHINE_PRECISION + 1L);
  }

  /**
   * The largest precision of the arbitrary-precision numbers of a (nested) list, see
   * {@link #significancePrecision(IAST)}.
   *
   * @return <code>0</code> if the list has a machine number or none of a precision of its own
   */
  private static long listPrecision(IAST list, int depth) {
    if (depth > 4 || list.isEmpty()) {
      return 0L;
    }
    // only a list which starts with a number of a precision of its own is scanned: a list of
    // exact or machine numbers costs one test, not a pass over all its elements
    IExpr first = list.arg1();
    while (first.isList() && !((IAST) first).isEmpty()) {
      first = ((IAST) first).arg1();
    }
    if (!first.isArbitraryPrecisionNumber()) {
      return 0L;
    }
    long precision = 0L;
    for (int i = 1; i < list.size(); i++) {
      final IExpr element = list.get(i);
      if (element.isArbitraryPrecisionNumber()) {
        if (hasOwnPrecision(element)) {
          precision = Math.max(precision, ownPrecision(element));
        }
      } else if (element.isMachineNumber()) {
        // the machine number decides the precision of the result
        return 0L;
      } else if (element.isList()) {
        final long inner = listPrecision((IAST) element, depth + 1);
        if (inner == 0L && element.has(IExpr::isMachineNumber, false)) {
          return 0L;
        }
        precision = Math.max(precision, inner);
      }
    }
    return precision;
  }

  public final @AllowNIL IAST evalArgsOrderlessN(IAST ast1) {
    Flag numericFlag =
        isArbitraryMode() ? Flag.NUMERIC_ARBITRARY_EVALED : Flag.NUMERIC_DOUBLE_EVALED;
    if (ast1.hasFlag(numericFlag)) {
      return F.NIL;
    }

    boolean oldNumericMode = fNumericMode;
    try {
      // fNumericMode = true;
      setNumericMode(true);
      // next to a number of a precision of its own the exact arguments become numbers of that
      // precision: as numbers of the machine precision they would cut its digits
      final long significancePrecision = significancePrecision(ast1);
      if (significancePrecision > 0) {
        final long oldPrecision = getNumericPrecision();
        setNumericPrecision(significancePrecision);
        try {
          return evalArgsOrderlessN(ast1);
        } finally {
          setNumericPrecision(oldPrecision);
        }
      }
      IASTMutable copy = F.NIL;
      for (int i = 1; i < ast1.size(); i++) {
        IExpr temp = ast1.get(i);
        if (!temp.isInexactNumber() && temp.isNumericFunction(true)) {
          temp = evaluateNIL(temp);
          if (temp.isPresent()) {
            if (copy.isNIL()) {
              copy = ast1.copy();
            }
            copy.set(i, temp);
          }
        }
      }
      if (copy.isPresent()) {
        EvalAttributes.sort(copy);
        copy.addFlag(numericFlag);
      } else {
        ast1.addFlag(numericFlag);
      }
      return copy;
    } finally {
      // fNumericMode = oldNumericMode;
      setNumericMode(oldNumericMode);
    }
  }

  /**
   * Evaluate an AST with only one argument (i.e. <code>head[arg1]</code>). The evaluation steps are
   * controlled by the header attributes.
   *
   * @param ast
   * @return
   */
  /**
   * <code>Composition[f, g][x]</code> is <code>f[g[x]]</code>, and it becomes that <em>before</em>
   * the arguments are evaluated.
   *
   * <p>
   * Whether <code>g[x]</code> is ever evaluated is then f's business, which is the whole point of a
   * holding f: WLX interpolates the text of an attribute with
   * <code>ToExpression[text, InputForm, FakeHold @* ToString]</code>, and <code>FakeHold</code>
   * being <code>HoldAll</code> is what keeps the expression it was handed unevaluated until the
   * template is rendered.
   *
   * @return the nested application, or {@link F#NIL} when the head is not a composition
   */
  private static @AllowNIL IExpr expandCompositionHead(IAST ast) {
    IExpr head = ast.head();
    boolean rightToLeft = head.isAST(S.Composition);
    if (!rightToLeft && !head.isAST(S.RightComposition)) {
      return F.NIL;
    }
    IAST functions = (IAST) head;
    if (functions.size() <= 1) {
      return F.NIL;
    }
    // Composition applies the last function first, RightComposition the first
    int first = rightToLeft ? 1 : functions.argSize();
    int step = rightToLeft ? 1 : -1;
    IASTAppendable inner = F.ast(functions.get(first));
    IAST result = inner;
    for (int i = first + step; i >= 1 && i < functions.size(); i += step) {
      IASTAppendable next = F.ast(functions.get(i));
      inner.append(next);
      inner = next;
    }
    inner.appendArgs(ast);
    return result;
  }

  /**
   * Test if every element of the real vector or real matrix <code>arg</code> is a machine real.
   * Exact elements must stay exact when a listable function threads over the list, so the double
   * fast path is only allowed if no exact element is present.
   *
   * @param arg a real vector or real matrix
   * @return <code>true</code> if no element is an exact number
   */
  private static boolean isMachineRealArray(IExpr arg) {
    if (arg instanceof ASTRealVector || arg instanceof ASTRealMatrix) {
      return true;
    }
    return ((IAST) arg).forAll(x -> x.isList() ? isMachineRealArray(x) : x instanceof Num);
  }

  private @AllowNIL IExpr evalASTArg1(final IAST ast) {
    // special case ast.isAST1()
    // head == ast[0] --- arg1 == ast[1]
    IExpr result = ast.head().evaluateHead(ast, this);
    if (result.isPresent()) {
      return result;
    }
    if ((result = expandCompositionHead(ast)).isPresent()) {
      return result;
    }

    final ISymbol symbol = ast.topHead();
    final int attributes = attributesOfHead(ast, symbol);

    if (!Attribute.SEQUENCEHOLD.isSetIn(attributes)) {
      if ((result = F.flattenSequence(ast)).isPresent()) {
        return result;
      }
      if ((attributes & (ISymbol.HOLDALL | ISymbol.HOLDALLCOMPLETE)) == ISymbol.NOATTRIBUTE
          && (result = spliceUnevaluatedSequences(ast)).isPresent()) {
        return result;
      }
    }

    // don't test for OneIdentity here! OneIdentity will only be used in "structural
    // pattern-matching".
    // Functions like Times and Plus implement OneIdentity as extra transformation!

    final IExpr arg1 = ast.arg1();
    if ((result = evalArgs(ast, attributes, false)).isPresent()) {
      return result;
    }

    if (ISymbol.hasFlatAttribute(attributes)) {
      if (arg1.head().equals(symbol)) {
        // associative law
        return arg1;
      }
      if (arg1.isUnevaluated() && arg1.first().head().equals(symbol) && arg1.first().isAST()) {
        IAST unevaluated = (IAST) arg1.first();
        return unevaluated.map(symbol, x -> F.Unevaluated(x));
      }
    }

    if (Attribute.LISTABLE.isSetIn(attributes)) {
      if (ast.isBuiltInFunction()) {
        if (arg1.isRealVector() && ((IAST) arg1).size() > 1 && isMachineRealArray(arg1)) {
          final IEvaluator module = ((IBuiltInSymbol) symbol).getEvaluator();
          if (module instanceof DoubleUnaryOperator) {
            DoubleUnaryOperator oper = (DoubleUnaryOperator) module;
            IAST mapped = ASTRealVector.map((IAST) arg1, oper);
            if (mapped != null) {
              return mapped;
            }
          }
        } else if (arg1.isRealMatrix() && isMachineRealArray(arg1)) {
          final IEvaluator module = ((IBuiltInSymbol) symbol).getEvaluator();
          if (module instanceof DoubleUnaryOperator) {
            DoubleUnaryOperator oper = (DoubleUnaryOperator) module;
            IAST mapped = ASTRealMatrix.map((IAST) arg1, oper);
            if (mapped != null) {
              return mapped;
            }
          }
        }
      }

      if (arg1.isListOrAssociation()) {
        // thread over the list / association elements
        return arg1.mapThread(ast, 1);
      } else if (arg1.isSparseArray()) {
        return ((ISparseArray) arg1).mapThreadSparse(ast, 1);
      } else if (arg1.isConditionalExpression()) {
        IExpr temp = ast.extractConditionalExpression(true);
        if (temp.isPresent()) {
          return temp;
        }
      }
    }

    if (Attribute.NUMERICFUNCTION.isSetIn(attributes)) {
      if (arg1.isAST(S.CenteredInterval, 3) && !Attribute.HOLDALL.isSetIn(attributes)) {
        IExpr temp = CenteredIntervalSym.centeredIntervalFunction(ast, this);
        if (temp.isPresent()) {
          return temp;
        }
      }
      if (arg1.isInexactNumber()) {
        if (fNumericMode //
            && ast.isBuiltInFunction()) {
          IExpr temp = numericFunction((IBuiltInSymbol) symbol, ast);
          if (temp.isPresent()) {
            return temp;
          }
        }
      } else if (arg1.isIndeterminate()) {
        return S.Indeterminate;
      } else if (arg1.isUndefined()) {
        return S.Undefined;
      }
    }

    if (RulesData.isUpRulesDefined() && !(arg1 instanceof IPatternObject) && arg1.isPresent()) {
      ISymbol lhsSymbol = arg1.isSymbol() ? (ISymbol) arg1 : arg1.topHead();
      return lhsSymbol.evalUpRules(ast, this);
    }
    return F.NIL;
  }

  /**
   * The key of a result in {@link #fRememberedResults} which a built-in function with
   * {@link IFunctionEvaluator#isResultRemembered()} found in the modes <code>modes</code>, after the
   * last change of a definition.
   */
  private record RememberedKey(Object cacheKey, int modes, long definitions) {
  }

  /**
   * Evaluate a call of a built-in function with {@link IFunctionEvaluator#isResultRemembered()}. The
   * algorithms ask for the same derivative or common denominator again and again in the course of
   * one input. A result is not remembered if a message was printed, which the next call would miss,
   * and neither is a call which stays unevaluated: a limit of the nesting depth may have stopped it.
   *
   * @param ast the call with its evaluated arguments
   * @param function evaluates the call
   */
  private @AllowNIL IExpr evaluateRemembered(final IAST ast, final Supplier<IExpr> function) {
    if (fNumericMode || fEvalLHSMode || fTraceMode || fTraceStack != null
        || (sBuiltinOptions && hasOwnOptions())) {
      return function.get();
    }
    final RememberedKey key =
        new RememberedKey(cacheKey(ast), modeFlags(), hardDefinitionEpoch());
    final IExpr remembered = fRememberedResults.getIfPresent(key);
    if (remembered != null) {
      return remembered;
    }
    final int messages = fMessageCount;
    final IExpr result = function.get();
    if (result.isPresent() && messages == fMessageCount) {
      fRememberedResults.put(key, result);
    }
    return result;
  }

  /**
   * The key of a part of a problem in {@link #fRememberedResults}.
   *
   * @param state what the result depends on apart from the call
   */
  private record PartKey(Object cacheKey, Object state) {
  }

  /**
   * Evaluate a call which stands for a part of a larger problem, without messages. The algorithm
   * splits the problem again and again into the same parts, so the result is remembered until the
   * end of the input. A part which stays unsolved is tried again only where the evaluation is nested
   * less deeply, because a limit of the nesting depth may have stopped it.
   *
   * @param call the part
   * @param state what the result depends on apart from the call, the assumptions, the definitions
   *        and the evaluation modes
   * @param isSolved tests a result
   * @param isRemembered tests if a result may be used for the same part in another place
   */
  public IExpr evalPartQuiet(final IAST call, final Object state, final Predicate<IExpr> isSolved,
      final Predicate<IExpr> isRemembered) {
    if (fNumericMode || fTraceMode || fTraceStack != null || (sBuiltinOptions && hasOwnOptions())) {
      return evalQuiet(call);
    }
    final Object cacheKey = cacheKey(call);
    final int modes = modeFlags();
    final RememberedKey solved =
        new RememberedKey(new PartKey(cacheKey, state), modes, hardDefinitionEpoch());
    IExpr result = fRememberedResults.getIfPresent(solved);
    if (result != null) {
      return result;
    }
    final RememberedKey unsolved = new RememberedKey(
        new PartKey(cacheKey, new UnsolvedState(state)), modes, hardDefinitionEpoch());
    final IExpr depth = fRememberedResults.getIfPresent(unsolved);
    if (depth != null && depth.first().toIntDefault() <= fRecursionCounter) {
      return depth.second();
    }
    final int recursionCounter = fRecursionCounter;
    result = evalQuiet(call);
    if (isRemembered.test(result)) {
      if (isSolved.test(result)) {
        fRememberedResults.put(solved, result);
      } else {
        fRememberedResults.put(unsolved, F.pair(F.ZZ(recursionCounter), result));
      }
    }
    return result;
  }

  /** Marks the key of a part which stayed unsolved; the value has the nesting depth, too. */
  private record UnsolvedState(Object state) {
  }

  /**
   * @param symbol
   * @param ast
   * @return <code>F.NIL</code> if no evaluation happened
   */
  private @AllowNIL IExpr evalASTBuiltinFunction(final ISymbol symbol, final IAST ast) {
    final int attributes = symbol.getAttributes();
    if (fEvalLHSMode) {
      if (Attribute.HOLDALL.isSetIn(attributes)) {
        // check for Set or SetDelayed necessary, because of dynamic
        // evaluation then initializing rules for predefined symbols
        // (i.e. Sin, Cos,...)
        if (!(symbol == S.Set || symbol == S.SetDelayed || symbol == S.UpSet
            || symbol == S.UpSetDelayed)
            && !(fEvalPatternMatcherMode && buildsPattern(symbol))
            // an application of a pure function computes a part of the left-hand side
            && !(symbol == S.Function && ast.head().isFunction())) {
          return F.NIL;
        }
        // } else {
        // if (!Attribute.NUMERICFUNCTION.isSetIn(attributes)) {
        // return F.NIL;
        // }
      }
    }

    if (symbol != S.Integrate) {
      IExpr result;
      // if (!isNumericMode() || !Attribute.NUMERICFUNCTION.isSetIn(attributes))
      // {
      if ((result = symbol.evalDownRule(this, ast)).isPresent()) {
        return result;
      }
      // }
    }

    if (ast.head().isAST() && !symbol.isBuiltInSymbolID() && symbol instanceof IBuiltInSymbol) {
      final IFunctionEvaluator evaluator = ((IBuiltInSymbol) symbol).getEvaluator();
      if (evaluator instanceof IOperatorEvaluator) {
        return evaluator.evaluate(ast, this);
      }
    }

    if (symbol.isBuiltInSymbolID()) {
      // if (ast.hasFlag(Flag.BUILT_IN_EVALED) && isSymbolicMode(attributes)) {
      // return F.NIL;
      // }
      final IFunctionEvaluator functionEvaluator = ((IBuiltInSymbol) symbol).getEvaluator();
      // if (functionEvaluator != null) {
      // evaluate a built-in function.

      // a plot: the call is held, and its arguments are evaluated with the plot variables cleared
      // before they are checked and the plot is made
      final boolean localIterators = functionEvaluator instanceof AbstractFunctionOptionEvaluator
          && ((AbstractFunctionOptionEvaluator) functionEvaluator).localIterators();
      final OptionsResult options =
          localIterators ? null : checkBuiltinArguments(ast, functionEvaluator);
      if (options == null && !localIterators) {
        return F.NIL;
      }
      final IAST newAST = localIterators ? ast : options.result;
      try {
        if (functionEvaluator instanceof AbstractFunctionOptionEvaluator) {
          AbstractFunctionOptionEvaluator optionsEvaluator =
              (AbstractFunctionOptionEvaluator) functionEvaluator;
          IExpr result = localIterators ? optionsEvaluator.evaluateLocal(ast, this, call -> {
            OptionsResult localOptions = checkBuiltinArguments(call, optionsEvaluator);
            return localOptions == null ? F.NIL
                : optionsEvaluator.evaluate(localOptions.result, localOptions.argSize,
                    localOptions.options, this, call);
          })
              : functionEvaluator.isResultRemembered()
                  ? evaluateRemembered(ast,
                      () -> optionsEvaluator.evaluate(newAST, options.argSize, options.options,
                          this, ast))
                  : optionsEvaluator.evaluate(newAST, options.argSize, options.options, this, ast);
          if (result.isPresent()) {
            return result;
          }
        } else {
          if (Config.PROFILE_MODE) {
            long beginTime = System.nanoTime();
            try {
              IExpr result = fNumericMode ? functionEvaluator.numericEval(newAST, this)
                  : functionEvaluator.evaluate(newAST, this);
              if (result.isPresent()) {
                return result;
              }
            } finally {
              long endTime = System.nanoTime();
              BuiltinFunctionCalls calls = new BuiltinFunctionCalls(symbol);
              BuiltinFunctionCalls b = Config.PRINT_PROFILE.get(calls);
              if (b == null) {
                Config.PRINT_PROFILE.put(calls, calls);
              } else {
                calls = b;
              }
              calls.incCalls(endTime - beginTime);
            }
          } else {
            // a numeric function without condition numbers: the precision of its arguments
            final double opaquePrecision = SignificanceArithmetic.opaquePrecision(symbol, newAST);
            // numbers of a precision of their own: the function works with their digits
            final long argumentPrecision = Attribute.NUMERICFUNCTION.isSetIn(attributes)
                ? numericArgumentPrecision(symbol, newAST)
                : 0L;
            final long oldPrecision = getNumericPrecision();
            if (argumentPrecision > 0L) {
              setNumericPrecision(argumentPrecision);
            }
            IExpr result;
            try {
              if (Double.isNaN(opaquePrecision)) {
                result = fNumericMode ? functionEvaluator.numericEval(newAST, this)
                    : functionEvaluator.isResultRemembered()
                        ? evaluateRemembered(newAST, () -> functionEvaluator.evaluate(newAST, this))
                        : functionEvaluator.evaluate(newAST, this);
              } else {
                fSignificanceSuspended++;
                try {
                  result = fNumericMode ? functionEvaluator.numericEval(newAST, this)
                      : functionEvaluator.evaluate(newAST, this);
                } finally {
                  fSignificanceSuspended--;
                }
                result = SignificanceArithmetic.withPrecision(result, opaquePrecision);
              }
              if (Attribute.NUMERICFUNCTION.isSetIn(attributes) && !newAST.isPlusTimesPower()) {
                PrecisionLoss.smallValue(this, newAST, result,
                    shifted -> fNumericMode ? functionEvaluator.numericEval((IAST) shifted, this)
                        : functionEvaluator.evaluate((IAST) shifted, this));
              }
            } finally {
              if (argumentPrecision > 0L) {
                setNumericPrecision(oldPrecision);
              }
            }
            if (result.isPresent()) {
              // the precision of the value from the precision of the arguments
              result = SignificanceArithmetic.conditioned(symbol, newAST, result);
              if (MachineFallback.isSuspect(result)) {
                // the machine arithmetic may have failed, where the function has a value
                IExpr precise = MachineFallback.evaluate(symbol, newAST, this);
                if (precise.isPresent()) {
                  return precise;
                }
              }
              return result;
            }
            if (newAST.isAST1() && newAST.arg1() instanceof ApfloatNum) {
              // a pole within the error, a zero of a given accuracy without digits
              result = SignificanceArithmetic.unevaluatedAtSpecialPoint(symbol, newAST);
              if (result.isPresent()) {
                return result;
              }
            }
          }
        }
      } catch (ValidateException ve) {
        if (Config.SHOW_STACKTRACE) {
          ve.printStackTrace();
        }
        return Errors.printMessage(ast.topHead(), ve, this);
      } catch (ReturnException re) {
        if (re.getForm() == symbol) {
          // Return(value, symbol) leaves this construct with the value
          return re.getValue();
        }
        throw re;
      } catch (FlowControlException e) {
        throw e;
      } catch (SymjaMathException ve) {
        IExpr precise = MachineFallback.evaluate(symbol, newAST, this);
        if (precise.isPresent()) {
          return precise;
        }
        return Errors.printMessage(ast.topHead(), ve, this);
      } catch (LinkageError le) {
        return awtUnavailable(ast, le);
      }
      // An expression the built-in leaves unevaluated cannot be marked with a flag as "evaluated":
      // whether it evaluates depends on the engine state, `togetherMode` in particular. The fixed
      // point stamp of the evaluation loop does that job, see #stampFixedPoint(IAST).
    }
    return F.NIL;
  }

  /**
   * A builtin reached a class that needs AWT on a runtime without it - a native image on macOS. Say
   * so and leave the call unevaluated, rather than letting the {@link LinkageError} end the process
   * or a notebook kernel. Any other linkage error is a real classpath fault and propagates.
   */
  private IExpr awtUnavailable(final IAST ast, LinkageError le) {
    if (!AwtSupport.isMissingNativeLibrary(le)) {
      throw le;
    }
    if (Config.SHOW_STACKTRACE) {
      le.printStackTrace();
    }
    return Errors.printMessage(ast.topHead(), "noawt", F.List(ast.topHead()), this);
  }

  /**
   * An argument <code>Unevaluated(Sequence(...))</code> of a function which does not hold its
   * arguments is spliced in like <code>Sequence(...)</code>: <code>{1, 2} /. 1 :&gt;
   * Unevaluated(Sequence())</code> deletes the 1.
   *
   * @return {@link F#NIL} if no argument is such a sequence
   */
  private static @AllowNIL IAST spliceUnevaluatedSequences(IAST ast) {
    if (!ast.hasSpecialArg()) {
      return F.NIL;
    }
    int index = ast.indexOf(x -> x.isAST(S.Unevaluated, 2) && x.first().isSequence());
    if (index <= 0) {
      return F.NIL;
    }
    IASTAppendable result = F.ast(ast.head(), ast.size() + 4);
    result.appendArgs(ast, index);
    for (int i = index; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isAST(S.Unevaluated, 2) && arg.first().isSequence()) {
        result.appendArgs((IAST) arg.first());
      } else {
        result.append(arg);
      }
    }
    return result;
  }

  public @AllowNIL IExpr evalAttributes(IASTMutable mutableAST, final int astSize, ISymbol symbol,
      final int attributes) {
    IExpr returnResult = F.NIL;
    IExpr result;
    if ((attributes & ISymbol.EVAL_ENGINE_ATTRIBUTES) == ISymbol.NOATTRIBUTE) {
      return evalNoAttributes(mutableAST, attributes);
    }

    if (!Attribute.SEQUENCEHOLD.isSetIn(attributes)) {
      if ((result = F.flattenSequence(mutableAST)).isPresent()) {
        return result;
      }
      if ((attributes & (ISymbol.HOLDALL | ISymbol.HOLDALLCOMPLETE)) == ISymbol.NOATTRIBUTE
          && (result = spliceUnevaluatedSequences(mutableAST)).isPresent()) {
        return result;
      }
    }

    IASTMutable resultList = symbol == S.Set ? evalSetArgs(mutableAST, attributes)
        : evalArgs(mutableAST, attributes, false);
    if (resultList.isPresent()) {
      return resultList;
    }

    // ONEIDENTITY is checked in the evalASTArg1() method!
    if (ISymbol.hasFlatAttribute(attributes)) {
      // associative symbol
      IASTAppendable flattened;
      if ((flattened = EvalAttributes.flatten(mutableAST)).isPresent()) {
        returnResult = flattened;
        mutableAST = flattened;
      }
    }

    result = evalTagSetPlusTimes(mutableAST);
    if (result.isPresent()) {
      return result;
    }

    if (Attribute.LISTABLE.isSetIn(attributes) && mutableAST.hasNoFlag(Flag.IS_LISTABLE_THREADED)) {
      // thread over the lists
      IExpr threaded = threadASTListArgs(mutableAST, S.Thread, "tdlen");
      if (threaded.isPresent()) {
        if (threaded.isAssociation() || !threaded.isAST()) {
          // an association was already evaluated in F#assoc(); a sparse array is an atom whose
          // elements are evaluated when the returned expression is evaluated
          return threaded;
        }
        IASTMutable threadedAST = (IASTMutable) threaded;
        return evalArgs(threadedAST, ISymbol.NOATTRIBUTE, false).orElse(threadedAST);
      }
    }

    if (Attribute.NUMERICFUNCTION.isSetIn(attributes)) {
      if (fNumericMode //
          && mutableAST.isBuiltInFunction()//
          // REAL and DOUBLECOMPLEX are only set by inexact numbers
          && (mutableAST.isUniformAny(UniformFlags.REAL | UniformFlags.DOUBLECOMPLEX)
              || mutableAST.forAll(x -> x.isInexactNumber())) //
          && symbol != S.None) {
        IExpr temp = numericFunction((IBuiltInSymbol) symbol, mutableAST);
        if (temp.isPresent()) {
          return temp;
        }
      } else if (!(Attribute.HOLDALL.isSetIn(attributes))) {
        // Indeterminate and Undefined are symbols, so they can't occur in uniform numeric arguments
        if (!mutableAST.isUniform(UniformFlags.NUMBER)) {
          if (mutableAST.exists(x -> x.isIndeterminate())) {
            return S.Indeterminate;
          }
          if (mutableAST.exists(x -> x.isUndefined())) {
            return S.Undefined;
          }
          if (mutableAST.exists(x -> x.isAST(S.CenteredInterval, 3))) {
            IExpr temp = CenteredIntervalSym.centeredIntervalFunction(mutableAST, this);
            if (temp.isPresent()) {
              return temp;
            }
          }
        }
      }
    }

    if (astSize > 2 && ISymbol.hasOrderlessAttribute(attributes)) {
      // commutative symbol
      if (mutableAST.getHashCache() != 0 && mutableAST.hasNoFlag(Flag.IS_SORTED)) {
        // the hash code was already computed, so the ast may be an argument of expressions whose
        // cached hash codes depend on the order of its arguments; an in-place sort would make them
        // stale, e.g. Refine(Cos((2*n+1)*Pi+x), Element(n,Integers)) looped endlessly
        IASTMutable sorted = mutableAST.copy();
        if (EvalAttributes.sortWithFlags(sorted)) {
          mutableAST = sorted;
          returnResult = sorted;
        } else {
          mutableAST.addFlag(Flag.IS_SORTED);
        }
      } else {
        EvalAttributes.sortWithFlags(mutableAST);
      }
    }
    IExpr temp = mutableAST.extractConditionalExpression(false);
    if (temp.isPresent()) {
      return temp;
    }
    return returnResult;
  }

  /**
   * Evaluate an AST according to the attributes set in the header symbol. The evaluation steps are
   * controlled by the header attributes.
   *
   * @param symbol the header symbol
   * @param mutableAST the AST which should be evaluated. If <code>symbol</code> has attribute
   *        {@link ISymbol#ORDERLESS} the mutableAST will be modified.
   * @return <code>F.NIL</code> if no evaluation was possible
   */
  public @AllowNIL IExpr evalAttributes(ISymbol symbol, IASTMutable mutableAST) {
    final int astSize = mutableAST.size();
    if (astSize == 2) {
      return evalASTArg1(mutableAST);
    }

    IExpr result = mutableAST.head().evaluateHead(mutableAST, this);
    if (result.isPresent()) {
      return result;
    }
    if ((result = expandCompositionHead(mutableAST)).isPresent()) {
      return result;
    }

    if (astSize != 1) {
      final int attributes = attributesOfHead(mutableAST, symbol);
      return evalAttributes(mutableAST, astSize, symbol, attributes);
    }

    return F.NIL;
  }

  /**
   * The attributes that govern how the arguments of <code>ast</code> are evaluated.
   *
   * <p>
   * Attributes belong to a symbol used as a head. In <code>f[a][b]</code> the head is
   * <code>f[a]</code> and not the symbol <code>f</code>, so <code>f</code>'s attributes say nothing
   * about <code>b</code> - a HoldFirst on <code>f</code> must not hold <code>b</code>. Rule lookup
   * still goes through {@link IExpr#topHead()}, which is why the symbol is passed in separately.
   *
   * @param ast the expression whose arguments are about to be evaluated
   * @param symbol its {@link IExpr#topHead()}
   * @return the symbol's attributes when it really is the head, {@link ISymbol#NOATTRIBUTE}
   *         otherwise
   */
  private static int attributesOfHead(final IAST ast, final ISymbol symbol) {
    if (ast.head() instanceof IPatternObject) {
      // h_[x] or (h:a|b)[x]: the head is no symbol, so nothing holds the arguments - only the
      // topHead() of the pattern object is the built-in Pattern or Blank
      return ISymbol.NOATTRIBUTE;
    }
    if (ast.head().isAST()) {
      switch (ast.head().headID()) {
        case ID.Hold:
        case ID.HoldForm:
        case ID.HoldComplete:
        case ID.HoldPattern:
        case ID.Defer:
          // Hold(f)[x]: the hold is about f, x is evaluated
          return ISymbol.NOATTRIBUTE;
        default:
      }
    }
    if (ast.head() == symbol) {
      return symbol.getAttributes();
    }
    if (symbol.isBuiltInSymbol()) {
      // built-in heads keep the established behaviour: Function[vars, body, HoldAll][arg] and the
      // other curried built-ins reach their evaluator with the arguments still held. The
      // attributes which rearrange the arguments belong to the symbol only: the arguments of
      // (f+g)[b,a] stay in their order and (f+g)[{1,2}] isn't threaded.
      return symbol.getAttributes()
          & ~(ISymbol.FLAT | ISymbol.ORDERLESS | ISymbol.LISTABLE | ISymbol.ONEIDENTITY);
    }
    return ISymbol.NOATTRIBUTE;
  }

  /**
   * Evaluate an expression in a block. The local {@link S#Block} variables are saved before and
   * restored after the evaluation.
   * 
   * @param expr the expression which should be evaluated for the variables
   * @param localVariablesList the list of local variables
   * @return the result from the {@link Supplier#get()} method
   */
  public IExpr evalBlock(final IExpr expr, final IAST localVariablesList) {
    return evalBlock(() -> evaluate(expr), localVariablesList);
  }

  /** A local variable specification <code>x = value</code> or <code>x := value</code>. */
  private static boolean isBlockAssignment(IExpr variable) {
    return variable.isAST(S.Set, 3) || variable.isAST(S.SetDelayed, 3);
  }

  /**
   * A Block variable <code>x</code>, <code>x = value</code> or <code>x := value</code> whose old
   * value is put back; a built-in constant like <code>Pi</code> is one too.
   */
  private static boolean isRestoredBlockVariable(IExpr variable) {
    return variable.isSymbol() || (isBlockAssignment(variable) && variable.first().isSymbol());
  }

  /**
   * Evaluate an expression in a block. The local {@link S#Block} variables are saved before and
   * restored after the evaluation.
   *
   * @param supplier the expression which should be evaluated for the variables
   * @param localVariablesList the list of local variables
   * @return the result from the {@link Supplier#get()} method
   */
  public IExpr evalBlock(final Supplier<IExpr> supplier, final IAST localVariablesList) {
    return evalBlock(supplier, localVariablesList, false);
  }

  /**
   * Evaluate an expression in a block. The local variables are saved before and restored after the
   * evaluation, together with their down values and attributes.
   *
   * <p>
   * With <code>inherited == false</code> this is {@link S#Block}: a variable starts without a
   * value and without definitions. With <code>inherited == true</code> a variable starts with the
   * value and (a copy of) the definitions it has outside the block, as in
   * <code>Internal`InheritedBlock</code>; what the block changes is dropped all the same.
   *
   * @param supplier the expression which should be evaluated for the variables
   * @param localVariablesList the list of local variables
   * @param inherited <code>true</code> if the variables keep their outer values and definitions
   * @return the result from the {@link Supplier#get()} method
   */
  public IExpr evalBlock(final Supplier<IExpr> supplier, final IAST localVariablesList,
      final boolean inherited) {
    ISymbol[] symbolList = new ISymbol[localVariablesList.size()];
    int[] oldAttributes = new int[localVariablesList.size()];
    IExpr[] oldAssignedValues = new IExpr[localVariablesList.size()];
    RulesData[] oldAssignedRulesData = new RulesData[localVariablesList.size()];
    int[] outerMarks = new int[localVariablesList.size()];
    // whether the outer value was defined by SetDelayed
    boolean[] oldDelayed = new boolean[localVariablesList.size()];
    // the protection of built-in constants, which a block lifts for its own scope
    boolean[] unprotected = new boolean[localVariablesList.size()];
    final int oldIterationLimit = fIterationLimit;
    final int oldRecursionLimit = fRecursionLimit;
    final Runnable restoreContexts = saveContextVariables(localVariablesList);
    boolean completed = false;
    try {
      // the value functions of the variables see all of them local
      fValueFunctionDeferral++;
      RuntimeException failure;
      try {
        rememberBlockVariables(localVariablesList, symbolList, oldAssignedValues,
            oldAssignedRulesData, outerMarks, unprotected, oldAttributes, oldDelayed, inherited,
            this);
      } finally {
        failure = callDeferredValueFunctions();
      }
      if (failure != null) {
        throw failure;
      }
      final IExpr result = supplier.get();
      completed = true;
      return result;
    } finally {
      for (int i = 1; i < localVariablesList.size(); i++) {
        if (symbolList[i] != null && isEngineLimitSymbol(symbolList[i])) {
          fIterationLimit = oldIterationLimit;
          fRecursionLimit = oldRecursionLimit;
          break;
        }
      }
      if (restoreContexts != null) {
        restoreContexts.run();
      }
      if (localVariablesList.size() > 0) {
        // reset local variables to global ones; the value functions see all of them restored
        fValueFunctionDeferral++;
        RuntimeException failure;
        // putting the outer values back is no change by a condition, see suspendConditionScope()
        final int conditionDepth = suspendConditionScope();
        try {
          for (int i = 1; i < localVariablesList.size(); i++) {
            final ISymbol variableSymbol = symbolList[i];
            if (variableSymbol != null && isRestoredBlockVariable(localVariablesList.get(i))) {
              restoreBlockVariable(variableSymbol, oldAssignedValues[i], this);
              if (oldDelayed[i]) {
                variableSymbol.addEvalFlags(ISymbol.SETDELAYED_FLAG_ASSIGNED_VALUE);
              } else {
                variableSymbol.clearEvalFlags(ISymbol.SETDELAYED_FLAG_ASSIGNED_VALUE);
              }
              variableSymbol.setRulesData(oldAssignedRulesData[i]);
              if (inherited && variableSymbol.getAttributes() != oldAttributes[i]) {
                variableSymbol.setAttributes(oldAttributes[i]);
              }
              variableSymbol.endLocalScope(outerMarks[i]);
              if (unprotected[i]) {
                fBlockUnprotected.remove(variableSymbol);
              }
            }
          }
        } finally {
          resumeConditionScope(conditionDepth);
          failure = callDeferredValueFunctions();
        }
        // an exception of the block itself goes first
        if (failure != null && completed) {
          throw failure;
        }
      }
    }
  }

  /**
   * Queue a call of a value function while a <code>Block</code> gives its variables local values
   * or puts the outer ones back, see {@link ISymbol#setValueFunction(IExpr)}.
   *
   * @param call the call of the value function
   * @return <code>false</code> if the value function has to be called at once
   */
  public boolean deferValueFunction(Runnable call) {
    if (fValueFunctionDeferral == 0) {
      return false;
    }
    if (fDeferredValueFunctions == null) {
      fDeferredValueFunctions = new ArrayList<Runnable>();
    }
    fDeferredValueFunctions.add(call);
    return true;
  }

  /**
   * End one level of {@link #deferValueFunction(Runnable)}; at the outermost one, call the queued
   * value functions. All of them are called even if one fails.
   *
   * @return the first exception of a value function, or <code>null</code>
   */
  private RuntimeException callDeferredValueFunctions() {
    if (--fValueFunctionDeferral > 0 || fDeferredValueFunctions == null) {
      return null;
    }
    final List<Runnable> calls = fDeferredValueFunctions;
    fDeferredValueFunctions = null;
    RuntimeException failure = null;
    for (Runnable call : calls) {
      try {
        call.run();
      } catch (RuntimeException rex) {
        if (failure == null) {
          failure = rex;
        }
      }
    }
    return failure;
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>boolean</code>
   * value.
   * 
   * @param expr
   * @throws ArgumentTypeException if the conversion into a machine-size boolean value is not
   *         possible
   */
  public final boolean evalBoolean(final IExpr expr) throws ArgumentTypeException {
    if (expr == S.True) {
      return true;
    }
    if (expr == S.False) {
      return false;
    }
    if (expr.isNumericFunction(true)) {
      IExpr numericResult = evalN(expr);
      if (numericResult == S.True) {
        return true;
      }
      if (numericResult == S.False) {
        return false;
      }
    } else {
      IExpr temp = evaluateNIL(expr);
      if (temp.isNumericFunction(true)) {
        IExpr numericResult = evalN(temp);
        if (numericResult == S.True) {
          return true;
        }
        if (numericResult == S.False) {
          return false;
        }
      }
    }
    throw new ArgumentTypeException(
        "conversion into a machine-size boolean value is not possible!");
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>boolean</code>
   * matrix.
   *
   * @param expr
   */
  public final boolean[][] evalBooleanMatrix(final IExpr expr) {
    return expr.toBooleanMatrix();
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>boolean</code>
   * vector.
   *
   * @param expr
   */
  public final boolean[] evalBooleanVector(final IExpr expr) {
    return expr.toBooleanVector();
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>
   * org.hipparchus.complex.Complex</code> value.
   *
   * @param expr
   * @throws ArgumentTypeException
   */
  public final Complex evalComplex(final IExpr expr) throws ArgumentTypeException {
    return evalComplex(expr, null);
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>
   * org.hipparchus.complex.Complex</code> value.
   *
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @throws ArgumentTypeException
   */
  public final Complex evalComplex(IExpr expr, final Function<IExpr, IExpr> function)
      throws ArgumentTypeException {
    return evalComplex(expr, function, true);
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>
   * org.hipparchus.complex.Complex</code> value. In contrast to {@link #evalComplex(IExpr)} this
   * method returns {@link Complex#NaN} instead of throwing an exception, if <code>expr</code>
   * cannot be converted into a machine-sized complex value.
   *
   * @param expr
   * @return {@link Complex#NaN} if the expression cannot be converted
   */
  public final Complex evalComplexNaN(IExpr expr) {
    return evalComplex(expr, null, false);
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>
   * org.hipparchus.complex.Complex</code> value. In contrast to
   * {@link #evalComplex(IExpr, Function)} this method returns {@link Complex#NaN} instead of
   * throwing an exception, if <code>expr</code> cannot be converted into a machine-sized complex
   * value.
   *
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @return {@link Complex#NaN} if the expression cannot be converted
   */
  public final Complex evalComplexNaN(IExpr expr, final Function<IExpr, IExpr> function) {
    return evalComplex(expr, function, false);
  }

  /**
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @param throwOnFailure if <code>true</code> throw an {@link ArgumentTypeException} if the
   *        expression cannot be converted; if <code>false</code> return {@link Complex#NaN}
   */
  private Complex evalComplex(IExpr expr, final Function<IExpr, IExpr> function,
      boolean throwOnFailure) {
    if (expr.isReal()) {
      return new Complex(((IReal) expr).doubleValue());
    }
    if (expr.isNumber()) {
      return new Complex(((INumber) expr).reDoubleValue(), ((INumber) expr).imDoubleValue());
    }
    boolean quietMode = fQuietMode;
    try {
      fQuietMode = true;
      if (function != null) {
        expr = expr.accept(new VisitorReplaceEvalf(function)).orElse(expr);
      }
      IExpr result = evalN(expr);
      if (result.isReal()) {
        return new Complex(((IReal) result).doubleValue());
      }
      if (result.isNumber()) {
        return new Complex(((INumber) result).reDoubleValue(), ((INumber) result).imDoubleValue());
      }
      if (result.isAST(S.Labeled, 3, 4)) {
        return evalComplex(result.first(), function, throwOnFailure);
      }
    } catch (RuntimeException rex) {
      if (throwOnFailure) {
        throw rex;
      }
      rethrowUnrecoverable(rex);
    } finally {
      fQuietMode = quietMode;
    }
    if (throwOnFailure) {
      throw new ArgumentTypeException("Expression \"" + Errors.shorten(expr)
          + "\" cannot be converted to a machine-sized Complex numeric value!");
    }
    return Complex.NaN;
  }

  /**
   * Rethrow those exceptions which must never be swallowed and converted into a <code>NaN</code>
   * value.
   *
   * <p>
   * {@link FlowControlException}s carry the control flow of the interpreter (<code>Abort[]</code>,
   * <code>Throw[]</code>, <code>Return[]</code>, <code>Break[]</code>, <code>Continue[]</code>) or
   * signal an exceeded evaluation limit (<code>$RecursionLimit</code>,
   * <code>$IterationLimit</code>, timeouts, memory limits). Swallowing them would break
   * <code>Catch[]</code> semantics and let runaway evaluations continue.
   *
   * @param rex the exception which was caught while converting an expression to a numeric value
   */
  private static void rethrowUnrecoverable(RuntimeException rex) {
    if (rex instanceof FlowControlException) {
      throw rex;
    }
    Errors.rethrowsInterruptException(rex);
  }

  public final Complex[][] evalComplexMatrix(final IExpr expr) {
    return expr.toComplexMatrix();
  }

  public final Complex[] evalComplexVector(final IExpr expr) {
    return expr.toComplexVector();
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a {@link ApfloatField} value.
   *
   * @param expr
   * @throws ArgumentTypeException
   */
  public final ApfloatField evalApfloat(final IExpr expr) throws ArgumentTypeException {
    return evalApfloat(expr, null);
  }

  public final ApfloatField evalApfloat(IExpr expr, final Function<IExpr, IExpr> function)
      throws ArgumentTypeException {
    if (expr.isReal()) {
      return ApfloatField.valueOf(((IReal) expr).apfloatValue());
    }
    boolean quietMode = fQuietMode;
    try {
      fQuietMode = true;
      if (function != null) {
        expr = expr.accept(new VisitorReplaceEvalf(function)).orElse(expr);
      }
      IExpr result = evalN(expr);
      if (result.isReal()) {
        return ApfloatField.valueOf(((IReal) result).apfloatValue());
      }
      if (result.isAST(S.Labeled, 3, 4)) {
        return evalApfloat(result.first(), function);
      }
    } finally {
      fQuietMode = quietMode;
    }
    throw new ArgumentTypeException("conversion into a Apfloat numeric value is not possible!");
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a {@link ApfloatField} value.
   *
   * @param expr
   * @throws ArgumentTypeException
   */
  public final ApcomplexField evalApcomplex(final IExpr expr) throws ArgumentTypeException {
    return evalApcomplex(expr, null);
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>
   * org.hipparchus.complex.Complex</code> value.
   *
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @throws ArgumentTypeException
   */
  public final ApcomplexField evalApcomplex(IExpr expr, final Function<IExpr, IExpr> function)
      throws ArgumentTypeException {
    if (expr.isReal()) {
      return ApcomplexField.valueOf(((IReal) expr).apfloatValue());
    }
    if (expr.isNumber()) {
      return ApcomplexField.valueOf(((INumber) expr).apcomplexValue());
    }
    boolean quietMode = fQuietMode;
    try {
      fQuietMode = true;
      if (function != null) {
        expr = expr.accept(new VisitorReplaceEvalf(function)).orElse(expr);
      }
      IExpr result = evalN(expr);
      if (result.isReal()) {
        return ApcomplexField.valueOf(((IReal) result).apfloatValue());
      }
      if (result.isNumber()) {
        return ApcomplexField.valueOf(((INumber) result).apcomplexValue());
      }
      if (result.isAST(S.Labeled, 3, 4)) {
        return evalApcomplex(result.first(), function);
      }
    } finally {
      fQuietMode = quietMode;
    }
    throw new ArgumentTypeException("conversion into a Apcomplex numeric value is not possible!");
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>double</code>
   * value.
   *
   * @param expr
   */
  public final double evalDouble(final IExpr expr) throws ArgumentTypeException {
    return evalDouble(expr, null, Double.NaN);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value.
   * 
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @throws ArgumentTypeException
   */
  public final double evalDouble(final IExpr expr, Function<IExpr, IExpr> function)
      throws ArgumentTypeException {
    return evalDouble(expr, function, Double.NaN);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value.
   * 
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @param defaultValue if {@link Double#NaN} an {@link ArgumentTypeException} is thrown instead of
   *        returning the default value
   */
  public final double evalDouble(IExpr expr, Function<IExpr, IExpr> function, double defaultValue) {
    return evalDouble(expr, function, defaultValue, Double.isNaN(defaultValue));
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value. In contrast to
   * {@link #evalDouble(IExpr)} this method returns {@link Double#NaN} instead of throwing an
   * exception, if <code>expr</code> cannot be converted into a machine-sized double value.
   *
   * @param expr
   * @return {@link Double#NaN} if the expression cannot be converted
   */
  public final double evalDoubleNaN(IExpr expr) {
    return evalDouble(expr, null, Double.NaN, false);
  }

  /**
   * Evaluate the expression to a Java <code>double</code> value. In contrast to
   * {@link #evalDouble(IExpr, Function)} this method returns {@link Double#NaN} instead of throwing
   * an exception, if <code>expr</code> cannot be converted into a machine-sized double value.
   *
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @return {@link Double#NaN} if the expression cannot be converted
   */
  public final double evalDoubleNaN(IExpr expr, Function<IExpr, IExpr> function) {
    return evalDouble(expr, function, Double.NaN, false);
  }

  /**
   * @param expr
   * @param function maybe <code>null</code>; returns a substitution value for some expressions
   * @param defaultValue returned if <code>throwOnFailure</code> is <code>false</code> and the
   *        expression cannot be converted
   * @param throwOnFailure if <code>true</code> throw an {@link ArgumentTypeException} if the
   *        expression cannot be converted; if <code>false</code> return <code>defaultValue</code>
   */
  private double evalDouble(IExpr expr, Function<IExpr, IExpr> function, double defaultValue,
      boolean throwOnFailure) {
    if (expr.isReal()) {
      return ((IReal) expr).doubleValue();
    }
    if (expr.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    if (expr.isNegativeInfinity()) {
      return Double.NEGATIVE_INFINITY;
    }
    if (expr.isComplexNumeric()) {
      // fast path
      IComplexNum cc = (IComplexNum) expr;
      if (F.isZero(cc.getImaginaryPart())) {
        return cc.getRealPart();
      }
      if (throwOnFailure) {
        throw new ArgumentTypeException("Expression \"" + Errors.shorten(expr)
            + "\" cannot be converted to a machine-sized double numeric value!");
      }
      return defaultValue;
    }
    boolean quietMode = fQuietMode;
    try {
      fQuietMode = true;
      if (function != null) {
        expr = expr.accept(new VisitorReplaceEvalf(function)).orElse(expr);
      }
      // CPD-OFF first try without and then with N; a shared helper would need a NaN sentinel
      IExpr result = evalNumericFunction(expr);
      if (result.isReal()) {
        return ((IReal) result).doubleValue();
      }
      if (result.isInfinity()) {
        return Double.POSITIVE_INFINITY;
      }
      if (result.isNegativeInfinity()) {
        return Double.NEGATIVE_INFINITY;
      }
      if (result.isComplexNumeric()) {
        IComplexNum cc = (IComplexNum) result;
        if (F.isZero(cc.getImaginaryPart())) {
          return cc.getRealPart();
        }
      } else {
        result = evalN(expr);
        if (result.isReal()) {
          return ((IReal) result).doubleValue();
        }
        if (result.isInfinity()) {
          return Double.POSITIVE_INFINITY;
        }
        if (result.isNegativeInfinity()) {
          return Double.NEGATIVE_INFINITY;
        }
        if (result.isComplexNumeric()) {
          IComplexNum cc = (IComplexNum) result;
          if (F.isZero(cc.getImaginaryPart())) {
            return cc.getRealPart();
          }
        }
        // CPD-ON
        if (result.isAST(S.Labeled, 3, 4)) {
          return result.first().evalReal().doubleValue();
        }
      }
    } catch (RuntimeException rex) {
      if (throwOnFailure) {
        throw rex;
      }
      rethrowUnrecoverable(rex);
    } finally {
      fQuietMode = quietMode;
    }
    if (throwOnFailure) {
      throw new ArgumentTypeException("Expression \"" + Errors.shorten(expr)
          + "\" cannot be converted to a machine-sized double numeric value!");
    }
    return defaultValue;
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>double</code>
   * matrix.
   * 
   * @param expr
   */
  public final double[][] evalDoubleMatrix(final IExpr expr) {
    return expr.toDoubleMatrix();
  }

  /**
   * Evaluates <code>expr</code> numerically and return the result as a Java <code>double</code>
   * vector
   * 
   * @param expr
   */
  public final double[] evalDoubleVector(final IExpr expr) {
    return expr.toDoubleVector();
  }

  /**
   * Test if <code>Equal[arg1, arg2]</code> can be evaluated to <code>True</code>. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param lhs
   * @param rhs
   */
  public final boolean evalEqual(final IExpr lhs, final IExpr rhs) {
    try {
      return evaluate(F.Equal(lhs, rhs)).isTrue();
    } catch (AbortException | TimeoutException flow) {
      throw flow;
    } catch (MathException fce) {
      return false;
    }
  }

  /**
   * Evaluate the Flat and Orderless attributes of the given <code>ast</code> recursively.
   *
   * @param ast
   * @return <code>F.NIL</code> if no evaluation was possible
   */
  public @AllowNIL IAST evalFlatOrderlessAttrsRecursive(final IAST ast) {
    if (ast.hasFlag(Flag.IS_FLAT_ORDERLESS_EVALED)) {
      return F.NIL;
    }
    final ISymbol symbol = ast.topHead();
    final int attributes = symbol.getAttributes();
    // final Predicate<IExpr> isPattern = Predicates.isPattern();
    IASTMutable resultList = F.NIL;

    if (!Attribute.HOLDALL.isSetIn(attributes)) {
      final int astSize = ast.size();

      if (!Attribute.HOLDFIRST.isAnySetIn(attributes)) {
        // the HoldFirst attribute isn't set here
        if (astSize > 1 && ast.arg1().isAST()) {
          IExpr expr = ast.arg1();
          if (ast.arg1().isAST()) {
            IAST temp = (IAST) ast.arg1();
            expr = evalFlatOrderlessAttrsRecursive(temp);
            if (expr.isPresent()) {
              resultList = ast.setAtCopy(1, expr);
            } else {
              expr = ast.arg1();
            }
          }
        }
      }
      if (astSize > 2) {
        if (!Attribute.HOLDREST.isAnySetIn(attributes)) {
          // the HoldRest attribute isn't set here
          for (int i = 2; i < astSize; i++) {
            if (ast.get(i).isAST()) {
              IAST temp = (IAST) ast.get(i);
              IExpr expr = evalFlatOrderlessAttrsRecursive(temp);
              if (expr.isPresent()) {
                if (resultList.isNIL()) {
                  resultList = ast.copy();
                }
                resultList.set(i, expr);
              }
            }
          }
        }
      }
    }
    if (resultList.isPresent()) {
      if (resultList.size() > 2) {
        if (ISymbol.hasFlatAttribute(attributes)) {
          // associative
          IASTAppendable result;
          if ((result = EvalAttributes.flattenDeep(resultList)).isPresent()) {
            resultList = result;
            if (ISymbol.hasOrderlessAttribute(attributes)) {
              EvalAttributes.sortWithFlags(resultList);
            }
            resultList.addFlag(Flag.IS_FLAT_ORDERLESS_EVALED);
            return resultList;
          }
        }
        if (ISymbol.hasOrderlessAttribute(attributes)) {
          EvalAttributes.sortWithFlags(resultList);
        }
      }
      resultList.addFlag(Flag.IS_FLAT_ORDERLESS_EVALED);
      return resultList;
    }

    if (ISymbol.hasFlatAttribute(attributes)) {
      // associative
      IASTAppendable result;
      if ((result = EvalAttributes.flattenDeep(ast)).isPresent()) {
        resultList = result;
        if (ISymbol.hasOrderlessAttribute(attributes)) {
          EvalAttributes.sortWithFlags(resultList);
        }
        resultList.addFlag(Flag.IS_FLAT_ORDERLESS_EVALED);
        return resultList;
      }
    }
    if (ISymbol.hasOrderlessAttribute(attributes)) {
      IAST sorted = sortOrderlessCopy(ast);
      if (sorted != ast) {
        sorted.addFlag(Flag.IS_FLAT_ORDERLESS_EVALED);
      }
      return sorted;
    }
    return F.NIL;
  }

  /**
   * Sort the arguments of an <code>Orderless</code> ast. The ast itself is never sorted in place:
   * it may be a (held) argument of other expressions, whose cached hash codes depend on the order
   * of its arguments.
   *
   * @param ast
   * @return a sorted copy of <code>ast</code> or <code>ast</code> itself if it's already sorted
   */
  private static IAST sortOrderlessCopy(IAST ast) {
    if (ast.hasFlag(Flag.IS_SORTED)) {
      return ast;
    }
    IASTMutable copy = ast.copy();
    if (EvalAttributes.sortWithFlags(copy)) {
      return copy;
    }
    ast.addFlag(Flag.IS_SORTED);
    return ast;
  }

  /**
   * Test if <code>Greater[arg1, arg2]</code> can be evaluated to <code>True</code>. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param lhs
   * @param rhs
   */
  public final boolean evalGreater(final IExpr lhs, final IExpr rhs) {
    // try {
    // return evaluate(F.Greater(lhs, rhs)).isTrue();
    // } catch (MathException fce) {
    // return false;
    // }
    return evalTrue(F.Greater(lhs, rhs));
  }

  /**
   * Test if <code>Greater[arg1, arg2,arg3]</code> can be evaluated to <code>True</code>. If a
   * <code>org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return
   * <code>False</code>.
   *
   * @param arg1
   * @param arg2
   * @param arg3
   */
  public final boolean evalGreater(final IExpr arg1, final IExpr arg2, final IExpr arg3) {
    return evalTrue(F.ternaryAST3(S.Greater, arg1, arg2, arg3));
  }

  /**
   * Test if <code>GreaterEqual[arg1, arg2]</code> can be evaluated to <code>True</code>. If a
   * <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param lhs
   * @param rhs
   */
  public final boolean evalGreaterEqual(final IExpr lhs, final IExpr rhs) {
    return evalTrue(F.GreaterEqual(lhs, rhs));
  }

  /**
   * Evaluate the ast recursively, according to the attributes Flat, HoldAll, HoldFirst, HoldRest,
   * Orderless to create pattern-matching expressions directly or for the left-hand-side of a <code>
   * Set[]</code>, <code>SetDelayed[]</code>, <code>UpSet[]</code> or <code>UpSetDelayed[]</code>
   * expression
   *
   * @param ast
   * @return <code>ast</code> if no evaluation was executed.
   */
  /**
   * <code>true</code> while a pattern matcher is built from a pattern expression in
   * {@link #evalPattern(IExpr)}, as opposed to the left-hand-side of a definition.
   */
  private transient boolean fEvalPatternMatcherMode = false;

  public IExpr evalHoldPattern(IAST ast) {
    return evalHoldPattern(ast, false, false);
  }

  /**
   * Evaluate the ast recursively, according to the attributes Flat, HoldAll, HoldFirst, HoldRest,
   * Orderless to create pattern-matching expressions directly or for the left-hand-side of a <code>
   * Set[]</code>, <code>SetDelayed[]</code>, <code>UpSet[]</code> or <code>UpSeted[]</code>
   * expression
   *
   * @param ast
   * @param noEvaluation (sub-)expressions which contain no patterns should not be evaluated
   * @param evalNumericFunction evaluate in numeric mode
   * @return <code>ast</code> if no evaluation was executed.
   */
  public IExpr evalHoldPattern(IAST ast, boolean noEvaluation, boolean evalNumericFunction) {
    boolean evalLHSMode = fEvalLHSMode;
    // a definition made inside the right-hand side of a rule, as in f(x_) := (g(n_ /; n > 2) := 1;
    // ...): the condition of its pattern belongs to that pattern, it doesn't decide about the rule
    boolean evalRHSMode = fEvalRHSMode;
    try {
      fEvalLHSMode = true;
      fEvalRHSMode = false;
      IExpr pattern = RepeatedPattern.inPattern(ast, this);
      if (!pattern.isAST()) {
        return pattern;
      }
      return evalSetAttributesRecursive((IAST) pattern, noEvaluation, evalNumericFunction, 0);
    } finally {
      fEvalLHSMode = evalLHSMode;
      fEvalRHSMode = evalRHSMode;
    }
  }

  /**
   * Used by {@link S#Compile} {@link S#CompiledFunction} to evaluate an expression to a
   * machine-size integer value.
   * 
   * @param expr
   * @return the evaluated expression as a machine-size integer value or {@link Config#INVALID_INT}
   *         if the conversion isn't possible
   * @throws ArgumentTypeException
   */
  public final int evalInt(final IExpr expr) throws ArgumentTypeException {
    int result = Config.INVALID_INT;
    if (expr.isReal()) {
      result = expr.toIntDefault();
    }
    IExpr numericResult = evalNumericFunctionNIL(expr);
    if (numericResult.isReal()) {
      result = numericResult.toIntDefault();
    } else {
      IExpr temp = evaluateNIL(expr);
      if (temp.isNumericFunction(true)) {
        numericResult = evalNumericFunctionNIL(temp);
        if (numericResult.isReal()) {
          result = numericResult.toIntDefault();
        }
      }
    }
    if (F.isPresent(result)) {
      return result;
    }
    throw new ArgumentTypeException(
        "conversion into a machine-size integer value is not possible!");
  }

  public final int[][] evalIntMatrix(final IExpr expr) {
    return expr.toIntMatrix();
  }

  public final int[] evalIntVector(final IExpr expr) {
    return expr.toIntVector();
  }

  /**
   * Test if <code>Less[arg1, arg2]</code> can be evaluated to <code>True</code>. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param lhs
   * @param rhs
   */
  public final boolean evalLess(final IExpr lhs, final IExpr rhs) {
    // try {
    // return evaluate(F.Less(lhs, rhs)).isTrue();
    // } catch (MathException fce) {
    // return false;
    // }
    return evalTrue(F.Less(lhs, rhs));
  }

  /**
   * Test if <code>Less[arg1, arg2, arg3]</code> can be evaluated to <code>True</code>. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param arg1
   * @param arg2
   * @param arg3
   */
  public final boolean evalLess(final IExpr arg1, final IExpr arg2, final IExpr arg3) {
    return evalTrue(F.ternaryAST3(S.Less, arg1, arg2, arg3));
  }

  /**
   * Test if <code>LessEqual[arg1, arg2]</code> can be evaluated to <code>True</code>. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return <code>
   * False</code>.
   *
   * @param lhs
   * @param rhs
   */
  public final boolean evalLessEqual(final IExpr lhs, final IExpr rhs) {
    return evalTrue(F.LessEqual(lhs, rhs));
  }

  /**
   * Evaluate an object, if evaluation is not possible return <code>F.NIL</code>.
   *
   * @param expr the expression which should be evaluated
   * @return the evaluated expression or <code>F.NIL</code> if evaluation isn't possible
   * @see #evalWithoutNumericReset(IExpr)
   * @see #evaluateNIL(IExpr)
   */
  private final @AllowNIL IExpr evalLoop(final IExpr expr) {
    if (fAbortRequested && (fAbortProtectDepth == 0 || fProtectedCheckAborts > 0)) {
      // somebody else asked this evaluation to stop: the kernel on the other end of a link
      // sending an interrupt, which is what an abort does to a notebook's evaluation. The test
      // stands before every other one, because the paths below it - an atom, the fast evaluator,
      // the epoch cache - all answer without reaching the rest of the loop, and a loop written in
      // the scripts language spends its time in exactly those.
      fAbortRequested = false;
      throw AbortException.REQUESTED;
    }
    if (expr instanceof IAtomicEvaluate) {
      return expr.evaluate(this);
    } else if (expr instanceof IAST) {
      IAST ast = (IAST) expr;

      // =========================================================================
      // EPOCH CACHE CHECK - check if this AST was already fully evaluated in a recent global state.
      // If the AST's epoch is greater than or equal to the top head's update epoch,
      // its rules haven't changed! We can safely skip deep evaluation.
      // =========================================================================
      if (isFixedPoint(ast, true)) {
        // It's already at a fixed point for the current global state!
        return F.NIL;
      }

      final IExpr head = expr.head();
      if (head instanceof IBuiltInSymbol) {
        final IBuiltInSymbol headSymbol = (IBuiltInSymbol) head;
        final IEvaluator evaluator = headSymbol.getEvaluator();
        if (evaluator instanceof IFastFunctionEvaluator) {
          // the fast path doesn't run AbstractAST#evaluate(EvalEngine), so the two argument
          // rewritings of the evaluation loop have to be done here: splice a Sequence(...)
          // argument and release an argument with the head `Evaluate` from the Hold* attributes
          // of the head. Both re-enter the loop, because the rewritten expression still has to be
          // evaluated; returning it directly would leave `Module({a,b}, body)` unevaluated.
          if (!Attribute.SEQUENCEHOLD.isSetIn(headSymbol.getAttributes())) {
            final IExpr flattened = F.flattenSequence(ast);
            if (flattened.isPresent()) {
              return evalWithoutNumericReset(flattened);
            }
          }
          // on the stack while the argument evaluates, so that a released `Sequence(...)` is
          // spliced into the call and not taken for a top-level result
          final IExpr released;
          stackPush(ast);
          try {
            released = ast.evalEvaluate(this);
          } finally {
            stackPop();
          }
          if (released.isPresent()) {
            return evalWithoutNumericReset(released);
          }
          try {
            if (!ReturnException.isIterationForm(headSymbol)) {
              return ((IFastFunctionEvaluator) evaluator).evaluate(ast, this);
            }
            // a Do or Table on the fast path: Return(value, Do) has a construct to leave
            enterIteration(headSymbol, 1);
            try {
              return ((IFastFunctionEvaluator) evaluator).evaluate(ast, this);
            } catch (ReturnException re) {
              if (re.getForm() == headSymbol) {
                return re.getValue();
              }
              throw re;
            } finally {
              enterIteration(headSymbol, -1);
            }
          } catch (LinkageError le) {
            // IFastFunctionEvaluator skips evalASTBuiltinFunction and its handler
            return awtUnavailable(ast, le);
          }
        }
      }
    } else if (expr instanceof NILPointer || expr == null) {
      if (Config.FUZZ_TESTING) {
        throw new NullPointerException(
            "fuzz testing: undefined (NIL or null) expression in EvalEngine#evalLoop()");
      }
      // `1`.
      Errors.printMessage(S.General, "error",
          F.List("Evaluation aborted in EvalEngine#evalLoop() because of undefined expression!"));
      throw AbortException.ABORTED;
    }

    if ((fRecursionLimit > 0) && (fRecursionCounter > fRecursionLimit)) {
      RecursionLimitExceeded.throwIt(fRecursionLimit, expr);
    }
    if (Thread.currentThread().isInterrupted()) {
      // check before going one recursion deeper
      throw TimeoutException.TIMED_OUT;
    }
    if (fTimeConstrainedMillis > 0 && (++fDeadlineTicks & DEADLINE_CHECK_MASK) == 0
        && deadlineClockMillis() > fTimeConstrainedMillis) {
      throw TimeoutException.TIMED_OUT;
    }

    long iterationCounter = 0;
    if (fTraceMode) {
      return evalLoopTraceMode(expr);
    } else {
      IExpr result = expr;
      // an iteration construct which Return(value, form) can leave
      final boolean iteration = expr.isAST() && ReturnException.isIterationForm(expr.head());
      try {
        fRecursionCounter++;
        stackPush(expr);
        if (iteration) {
          enterIteration(expr.head(), 1);
        }
        while (true) {
          if (result.isUnevaluated()) {
            return unevaluatedArg1(result.first());
          }
          final IExpr temp = result.evaluate(this);
          if (temp.isPresent()) {
            if (Thread.currentThread().isInterrupted()) {
              throw TimeoutException.TIMED_OUT;
            }
            // the cheap head test first: equals() compares the expressions structurally and this is
            // the innermost loop of the evaluation
            if (result.isAST(S.Integrate) && temp.equals(result)) {
              // The evaluation returned the expression unchanged, so every further iteration would
              // repeat the same work. Treat it as a fixed point instead of iterating until
              // $IterationLimit is exceeded.
              if (Config.DEBUG) {
                // Endless iteration detected in `1` in evaluation loop.
                Errors.printMessage(result.topHead(), "itendless", F.list(temp), this);
              }
              if (result instanceof IAST) {
                stampFixedPoint((IAST) result);
              }
              return iterationCounter == 0 ? F.NIL : result;
            }
            if (fOnOffMode) {
              printOnOffTrace(result, temp);
            }

            result = temp;
            if (++iterationCounter >= fIterationLimit && fIterationLimit >= 0) {
              IterationLimitExceeded.throwIt(iterationCounter, result);
            }
            if (temp instanceof IAST && isFixedPoint((IAST) temp, false)) {
              // The rewrite handed back an expression which an inner evaluation already took to
              // its fixed point - a built-in ending in `return engine.evaluate(...)`, a rule whose
              // right-hand side was evaluated, the value of a variable. Evaluating it once more
              // to learn that nothing changes is what the stamp is there to avoid.
              return result;
            }

            continue;
          }

          // =========================================================================
          // STAMPING ON FIXED POINT we reached a fixed point (temp == F.NIL).
          // This means `result` cannot be evaluated any further under the current rules.
          // We stamp it with the current global epoch so we can skip it next time.
          // =========================================================================
          if (result instanceof IAST) {
            stampFixedPoint((IAST) result);
          }
          return iterationCounter == 0 ? F.NIL : result;
        }
      } catch (ReturnException re) {
        // Return(value, form) inside what Map rewrote expr to: expr is the construct
        if (re.getForm().isPresent() && expr.isAST() && expr.head().equals(re.getForm())
            && ReturnException.isIterationForm(re.getForm())) {
          return re.getValue();
        }
        throw re;
      } catch (UnsupportedOperationException uoe) {
        if (Config.FUZZ_TESTING) {
          throw fuzzSignal(uoe);
        }
        // `1`.
        Errors.printMessage(result.topHead(), "error", F.List(uoe.getMessage()), this);
        throw AbortException.ABORTED;
      } catch (StackOverflowError soe) {
        recordStackOverflow(soe);
        throw soe;
      } finally {
        if (iteration) {
          enterIteration(expr.head(), -1);
        }
        stackPop();
        fRecursionCounter--;
        if (Thread.currentThread().isInterrupted()) {
          throw TimeoutException.TIMED_OUT;
        }
      }
    }


  }

  /**
   * Mark the result of an evaluation as finished: the evaluation loop doesn't evaluate it once more
   * until a definition changes. A function which evaluates its argument in a scope of its own needs
   * the mark after it has left the scope.
   *
   * @param result an evaluated expression
   */
  public void markEvaluated(final IExpr result) {
    if (result instanceof IAST) {
      stampFixedPoint((IAST) result);
    }
  }

  /**
   * Test if the evaluation loop stamped <code>ast</code> as a fixed point and nothing changed since
   * which could make it evaluate to something else.
   *
   * @param ast the expression the loop is about to evaluate
   * @param entry <code>true</code> at the entry of the loop, <code>false</code> inside it, where
   *        the frame of the evaluation is already open
   * @see #stampFixedPoint(IAST)
   */
  private boolean isFixedPoint(final IAST ast, final boolean entry) {
    final long stamp = ast.getEvalEpoch();
    if (stamp == 0L) {
      // never evaluated, or changed since
      return false;
    }
    if ((stamp & (fNumericMode ? STAMP_NUMERIC_MODE : STAMP_SYMBOLIC_MODE)) == 0L
        || (stamp & STAMP_ENGINE_MASK) != fStampEngine || fEvalLHSMode
        || !Config.EVAL_EPOCH_CACHE) {
      return false;
    }
    final long stampEpoch = stamp >>> STAMP_EPOCH_SHIFT;
    if (stampEpoch < fStateEpoch) {
      return false;
    }
    final long epoch = definitionEpoch();
    if (stampEpoch < epoch) {
      // Only new values of variables since the stamp? Then only an expression which contains one
      // of them can evaluate differently. Reading a list of rules held in a variable after a loop
      // counter or a Module local changed used to evaluate every rule again.
      if (stampEpoch < hardDefinitionEpoch() || !valuesUnchangedSince(ast, stampEpoch, null)) {
        return false;
      }
      ast.setEvalEpoch((epoch << STAMP_EPOCH_SHIFT) | fStampEngine
          | (stamp & (STAMP_NUMERIC_MODE | STAMP_SYMBOLIC_MODE))
          | (ast.getEvalEpoch() & STAMP_VARIABLES_KNOWN));
    }
    if (Config.EVAL_EPOCH_VALIDATE) {
      validateFixedPoint(ast, entry);
    }
    return true;
  }

  /** Did this engine stamp <code>ast</code> and nothing at all change since? */
  private boolean isStampedSinceLastChange(final IAST ast) {
    final long stamp = ast.getEvalEpoch();
    return (stamp & STAMP_ENGINE_MASK) == fStampEngine
        && (stamp >>> STAMP_EPOCH_SHIFT) >= currentEpoch();
  }

  /**
   * <code>extended</code> is the list <code>list</code> with <code>added</code> appended, prepended
   * or assigned to one of its parts. When <code>list</code> is known to hold only numbers and strings and
   * <code>added</code> is one too, <code>extended</code> is marked as such a list, so the evaluation
   * loop doesn't visit all its elements again. Without the mark a loop of <code>AppendTo</code>
   * calls or of assignments <code>v[[i]] = v[[i-1]]+1</code> passed over the whole list once per
   * call.
   *
   * @param list a list
   * @param extended <code>list</code> with one more element or a changed one
   * @param added the evaluated element which was added or assigned
   */
  public static void markExtendedList(final IAST list, final IAST extended, final IExpr added) {
    if ((added.isNumber() || added instanceof IStringX) && list.isList() && extended.isList()
        && list.hasFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS)
        // only the list classes which drop their flags on every change may remember the answer
        && (extended instanceof org.matheclipse.core.expression.HMArrayList
            || extended instanceof org.matheclipse.core.expression.ASTRRBTree)) {
      extended.addFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS);
      // no Sequence, Unevaluated or Nothing among numbers and strings
      extended.addFlag(Flag.CONTAINS_NO_SPECIAL_ARG);
    }
  }

  /**
   * Add <code>rules</code> to <code>association</code>, or replace the values of its keys, with
   * <code>change</code>. An association which was a fixed point of the evaluation stays one if the
   * values of the rules are evaluated, so the evaluation loop doesn't visit all its rules again.
   * Without that a loop of <code>s(k)=v</code> or <code>AssociateTo(s, k->v)</code> passed over the
   * whole association once per step.
   *
   * @param association the association which <code>change</code> changes in place
   * @param rules a rule, a list of rules or an association
   * @param change puts <code>rules</code> into <code>association</code> and changes nothing else
   */
  public void changeRules(final IAssociation association, final IAST rules, final Runnable change) {
    if (!(association instanceof ASTAssociation)) {
      change.run();
      return;
    }
    final ASTAssociation assoc = (ASTAssociation) association;
    final boolean fixedPoint = isFixedPoint(assoc, true);
    final boolean variablesKnown = (assoc.getEvalEpoch() & STAMP_VARIABLES_KNOWN) != 0L;
    final ISymbol[] variables = assoc.getStampedVariables();
    change.run();
    if (fixedPoint && hasEvaluatedValues(rules)) {
      stampFixedPoint(assoc);
      if (variablesKnown) {
        // the variables of a replaced value may stay among them, which does no harm
        final VariableCollector collector = new VariableCollector();
        collector.addAll(variables);
        if (valuesUnchangedSince(rules, currentEpoch(), collector) && !collector.overflow) {
          assoc.setStampedVariables(
              java.util.Arrays.copyOf(collector.variables, collector.size));
          assoc.setEvalEpoch(assoc.getEvalEpoch() | STAMP_VARIABLES_KNOWN);
        }
      }
    }
  }

  /**
   * Would the evaluation of an association leave the values of these rules as they are? The value
   * of a delayed rule isn't evaluated there.
   *
   * @param rules a rule, a list of rules or an association
   * @return <code>false</code> also if it isn't known
   */
  private boolean hasEvaluatedValues(final IAST rules) {
    if (!rules.isRuleAST()) {
      for (int i = 1; i < rules.size(); i++) {
        final IExpr rule = rules.getRule(i);
        if (!(rule instanceof IAST) || !hasEvaluatedValues((IAST) rule)) {
          return false;
        }
      }
      return rules.isList() || rules.isAssociation();
    }
    if (rules.isRuleDelayed()) {
      return true;
    }
    final IExpr value = rules.second();
    if (value instanceof IAST) {
      return isFixedPoint((IAST) value, true);
    }
    return value.isNumber() || value instanceof IStringX
        || (value.isSymbol() && evaluateNIL(value).isNIL());
  }

  /**
   * Does no variable in <code>ast</code> have a value newer than <code>epoch</code>? Held parts and
   * pattern names are included, which can only make the answer <code>false</code> more often. An
   * atom which is not a number, a string, a symbol or a pattern may hold expressions of its own and
   * answers <code>false</code>.
   * <p>
   * The arguments of a list of numbers and strings have no values, so only its head is looked at
   * once the list is known to be one: reading a large list held in a variable doesn't walk it.
   * <p>
   * A large list with other elements remembers its variables once it was passed over, so that a
   * loop like <code>Do(f(data[[i]]), {i, Length(data)})</code>, which changes the value of
   * <code>i</code> at every step, doesn't pass over the whole of <code>data</code> each time.
   *
   * @param enclosing collects the variables of <code>ast</code> if the answer is <code>true</code>,
   *        may be <code>null</code>
   * @see #incValueEpoch(DefinitionEpochs)
   */
  private static boolean valuesUnchangedSince(IAST ast, final long epoch,
      final VariableCollector enclosing) {
    // the outermost list on the way down which remembers its variables, and these
    AbstractAST owner = null;
    VariableCollector collector = enclosing;
    // the last argument of a chain like f(f(f(...))) is followed in a loop, not recursively: a
    // stored chain can be deeper than the Java stack
    while (true) {
      final int size = ast.hasFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS) ? 1 : ast.size();
      // only the list classes which drop their flags on every change may remember the answer
      final boolean changesTracked = ast instanceof org.matheclipse.core.expression.HMArrayList
          || ast instanceof org.matheclipse.core.expression.ASTRRBTree;
      boolean numbersOrStrings = size > 1 && changesTracked;
      IAST next = null;
      if (changesTracked && size >= MIN_STAMPED_VARIABLES_SIZE) {
        final AbstractAST list = (AbstractAST) ast;
        if ((list.getEvalEpoch() & STAMP_VARIABLES_KNOWN) != 0L) {
          final ISymbol[] variables = list.getStampedVariables();
          for (ISymbol variable : variables) {
            if (variable.getValueEpoch() > epoch) {
              return false;
            }
          }
          if (collector != null) {
            collector.addAll(variables);
          }
          break;
        }
        if (owner == null) {
          owner = list;
          collector = new VariableCollector();
        }
      }
      for (int i = 0; i < size; i++) {
        final IExpr x = i == 0 ? ast.head() : ast.getRule(i);
        if (i > 0 && numbersOrStrings && !(x.isNumber() || x instanceof IStringX)) {
          numbersOrStrings = false;
        }
        if (x instanceof IAST) {
          if (i == size - 1) {
            next = (IAST) x;
          } else if (!valuesUnchangedSince((IAST) x, epoch, collector)) {
            return false;
          }
        } else if (x instanceof ISymbol) {
          if (((ISymbol) x).getValueEpoch() > epoch) {
            return false;
          }
          if (collector != null && !(x instanceof IBuiltInSymbol)) {
            collector.add((ISymbol) x);
          }
        } else if (x instanceof IPatternObject) {
          // the head test of a blank like _f(u) is evaluated like an argument
          if (((IPatternObject) x).getHeadTest() instanceof IAST) {
            return false;
          }
        } else if (!(x.isNumber() || x instanceof IStringX)) {
          return false;
        }
      }
      if (next == null) {
        if (numbersOrStrings) {
          ast.addFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS);
        }
        break;
      }
      ast = next;
    }
    if (owner != null) {
      if (!collector.overflow) {
        final ISymbol[] variables = java.util.Arrays.copyOf(collector.variables, collector.size);
        // before the stamp, which is volatile: who sees the bit also sees the variables
        owner.setStampedVariables(variables);
        owner.setEvalEpoch(owner.getEvalEpoch() | STAMP_VARIABLES_KNOWN);
      }
      if (enclosing != null) {
        enclosing.addAll(java.util.Arrays.copyOf(collector.variables, collector.size));
        enclosing.overflow |= collector.overflow;
      }
    }
    return true;
  }

  /**
   * Stamp an expression which a builtin constructed in evaluated form, so that the evaluator
   * doesn't evaluate it once more. The caller guarantees that evaluating <code>ast</code> in the
   * current mode returns it unchanged: its arguments are evaluated and in canonical order, and no
   * rule applies to it or to a part of it.
   *
   * @param ast an expression in evaluated form
   */
  public void stampConstructedFixedPoint(final IAST ast) {
    stampFixedPoint(ast);
  }

  /**
   * The loop evaluated <code>ast</code> and got no result: remember that, so the next evaluation of
   * this expression in the same numeric mode can be skipped until the system epoch moves.
   * <p>
   * Nothing is remembered while a left-hand side is evaluated: that mode leaves expressions
   * unevaluated which evaluate elsewhere, and the stamp has no bit for it. The same goes for an
   * expression with the head <code>Sequence</code>.
   * <p>
   * A result which a time budget or a recursion guard cut short is stamped like any other: an
   * <code>Integrate</code> which stays unevaluated is not tried again until a definition changes.
   * That is deliberate. Not stamping it makes every expression it is part of evaluate it again, and
   * the integration rules, which ask for the same sub-integral many times, then no longer finish.
   *
   * @see #isFixedPoint(IAST, boolean)
   */
  private void stampFixedPoint(final IAST ast) {
    if (fEvalLHSMode || ast.head() == S.Sequence) {
      // Sequence(...) evaluates differently depending on where it stands: an argument stays as
      // it is and is spliced by the enclosing expression, a sequence of one expression at the
      // top level becomes this expression. No stamp, so both get to evaluate.
      return;
    }
    if (!fForeignSymbols && ast.head() instanceof Symbol) {
      // the rules and attributes of a head are used without evaluating the head
      usesContext(((Symbol) ast.head()).getContext());
    }
    final long current = (currentEpoch() << STAMP_EPOCH_SHIFT) | fStampEngine;
    final long mode = fNumericMode ? STAMP_NUMERIC_MODE : STAMP_SYMBOLIC_MODE;
    final long stamp = ast.getEvalEpoch();
    // a fixed point in the other mode too, if that was found in this epoch
    ast.setEvalEpoch((stamp & -(1L << 3)) == current ? stamp | mode : current | mode);
  }

  /**
   * {@link Config#EVAL_EPOCH_VALIDATE}: evaluate an expression the loop is about to skip. Its
   * arguments are checked in turn when this evaluation reaches them. The check runs quiet, because
   * an expression which stays unevaluated with a message would print it once more. An expression
   * which contains an <code>Integrate</code> is not checked.
   */
  private void validateFixedPoint(final IAST ast, final boolean entry) {
    if (!ast.isFree(x -> x == S.Integrate, true)) {
      // an unevaluated integral is the known exception, see #stampFixedPoint(IAST): how far it
      // evaluates depends on the time budget and on the integrals already under way
      return;
    }
    final boolean quietMode = fQuietMode;
    try {
      fQuietMode = true;
      if (entry) {
        // the same frame the loop would have opened: an evaluator may look at the stack
        fRecursionCounter++;
        stackPush(ast);
      }
      EvalEpochValidation.checked(ast, ast.evaluate(this));
    } finally {
      if (entry) {
        stackPop();
        fRecursionCounter--;
      }
      fQuietMode = quietMode;
    }
  }

  /**
   *
   * Evaluate an object in <a href=
   * "https://github.com/axkr/symja_android_library/blob/master/symja_android_library/doc/functions/Trace.md">trace
   * mode</a>, if evaluation is not possible return <code>F.NIL</code>.
   *
   * @param expr the expression which should be evaluated
   * @return the evaluated expression or <code>F.NIL</code> if evaluation isn't possible
   * @see #evalWithoutNumericReset(IExpr)
   * @see #evaluateNIL(IExpr)
   */
  private @AllowNIL IExpr evalLoopTraceMode(final IExpr expr) {
    IExpr result = expr;

    try {
      if (result.isUnevaluated()) {
        return unevaluatedArg1(result.first());
      }
      fRecursionCounter++;
      stackPush(expr);
      fTraceStack.setUp(expr, fRecursionCounter, expr);
      boolean isEvaled = false;
      try {
        IExpr temp = result.evaluate(this);
        if (temp.isPresent()) {
          if (Thread.currentThread().isInterrupted()) {
            throw TimeoutException.TIMED_OUT;
          }

          fTraceStack.add(expr, temp, fRecursionCounter, 0L, F.NIL);
          result = temp;
          long iterationCounter = 1;
          while (true) {
            if (result.isUnevaluated()) {
              isEvaled = true;
              return unevaluatedArg1(result.first());
            }
            temp = result.evaluate(this);
            if (temp.isPresent()) {
              if (Thread.currentThread().isInterrupted()) {
                throw TimeoutException.TIMED_OUT;
              }
              if (Config.DEBUG) {
                if (temp.equals(result)) {
                  // Endless iteration detected in `1` in evaluation loop.
                  Errors.printMessage(result.topHead(), "itendless", F.list(temp), this);
                  IterationLimitExceeded.throwIt(fIterationLimit, result);
                }
              }
              fTraceStack.add(result, temp, fRecursionCounter, iterationCounter, F.NIL);

              result = temp;
              if (++iterationCounter >= fIterationLimit && fIterationLimit >= 0) {
                IterationLimitExceeded.throwIt(iterationCounter, result);
              }
              continue;
            }
            isEvaled = true;
            return result;
          }
        }
      } finally {
        if (isEvaled) {
          fTraceStack.tearDown(result, fRecursionCounter, true, expr);
        } else {
          fTraceStack.tearDown(F.NIL, fRecursionCounter, false, expr);
        }
      }
    } catch (UnsupportedOperationException uoe) {
      if (Config.FUZZ_TESTING) {
        throw fuzzSignal(uoe);
      }
      // `1`.
      Errors.printMessage(S.General, uoe, this);
      throw AbortException.ABORTED;
    } catch (StackOverflowError soe) {
      recordStackOverflow(soe);
      throw soe;
    } finally {
      stackPop();
      fRecursionCounter--;
      if (Thread.currentThread().isInterrupted()) {
        throw TimeoutException.TIMED_OUT;
      }
    }
    return F.NIL;
  }

  /**
   * Evaluate an expression for a local &quot;dummy&quot; variable.
   *
   * @param expr the expression which should be evaluated for the given symbol
   * @param symbol the symbol which should be evaluated as a local variable
   * @param localValue the value
   * @param quiet if <code>true</code> evaluate in quiet mode and suppress evaluation messages
   */
  public @AllowNIL IExpr evalModuleDummySymbol(IExpr expr, ISymbol symbol, IExpr localValue, boolean quiet) {
    boolean quietMode = isQuietMode();
    setQuietMode(quiet);
    java.util.IdentityHashMap<ISymbol, ISymbol> blockVariables =
        new IdentityHashMap<ISymbol, ISymbol>();
    IExpr result = F.NIL;
    try {
      ISymbol oldSymbol = symbol;
      ISymbol newSymbol = F.Dummy(oldSymbol.toString());
      blockVariables.put(oldSymbol, newSymbol);
      IExpr temp = F.subst(evaluate(localValue), blockVariables);
      evaluate(F.Set(newSymbol, temp));
      result = expr.accept(new ModuleReplaceAll(blockVariables, this, ""));
      return evaluate(result.orElse(expr));
    } finally {
      setQuietMode(quietMode);
      if (blockVariables.size() > 0) {
        // reset local variables to global ones
        java.util.IdentityHashMap<ISymbol, IExpr> globalVariables =
            new IdentityHashMap<ISymbol, IExpr>();
        for (Map.Entry<ISymbol, ISymbol> entry : blockVariables.entrySet()) {
          globalVariables.put(entry.getValue(), entry.getKey());
        }
        result = F.subst(result, globalVariables);
      }
    }
  }

  /**
   * Evaluates <code>expr</code> numerically.
   *
   * @param expr the expression to be evaluated numerically
   * @return the numerically evaluated expression
   */
  public final IExpr evalN(final IExpr expr) {
    return evaluate(F.N(expr));
  }

  /**
   * Evaluates <code>expr</code> numerically with the given number of digits. The number of digits
   * in which machine numbers are printed stays the one from before the call.
   *
   * @param expr the expression to be evaluated numerically
   * @param precision the number of digits
   * @return the numerically evaluated expression
   */
  public final IExpr evalN(final IExpr expr, long precision) {
    // A numeric value which an evaluation asks for on its way - a comparison, a test for zero -
    // does not warn that its extra precision is used up: an expression which is exactly zero
    // always uses it up. The warning belongs to the N of the input.
    final boolean quietLimit = fPrecisionLimitQuiet;
    // N(expr, digits) leaves its digits as the number of figures to display
    final int oldSignificantFigures = fSignificantFigures;
    fPrecisionLimitQuiet = true;
    try {
      return evaluate(F.N(expr, F.ZZ(precision)));
    } finally {
      fPrecisionLimitQuiet = quietLimit;
      fSignificantFigures = oldSignificantFigures;
    }
  }

  /**
   * The numeric value of an expression without inexact numbers with the given number of right
   * digits, as {@link #evalN(IExpr, long)} gives it, for an evaluation which needs more digits than
   * can be requested by <code>N</code>: the integer part of <code>10^400*Pi</code>. If the extra
   * precision is used up, the result has the precision or accuracy which was reached.
   *
   * @param expr an exact expression
   * @param precision the number of digits
   */
  public final IExpr evalExactN(final IExpr expr, long precision) {
    final boolean quietLimit = fPrecisionLimitQuiet;
    final boolean oldNumericMode = isNumericMode();
    final long oldPrecision = getNumericPrecision();
    final int oldSignificantFigures = fSignificantFigures;
    fPrecisionLimitQuiet = true;
    suspendSignificance();
    try {
      setNumericMode(false);
      return org.matheclipse.core.reflection.system.N.evalN2(expr, precision, this);
    } finally {
      resumeSignificance();
      fPrecisionLimitQuiet = quietLimit;
      setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  private transient MachineUnderflow fMachineUnderflow;

  /**
   * The digits which the numeric evaluation in progress has lost, or <code>-1</code> while none is
   * tracked - see {@link PrecisionLoss}.
   */
  transient long fPrecisionLoss = -1L;

  /** The sum of the losses reported for {@link #fPrecisionLoss}. */
  transient long fPrecisionLossSum = 0L;

  /** A complex number without a digit of one of its parts gave that part. */
  transient boolean fPartVanished = false;

  /**
   * The part of {@link #fPrecisionLoss} which periodic functions reported: the digits of their
   * arguments before the radix point.
   */
  transient long fPeriodicLoss = 0L;

  /** The part of {@link #fPeriodicLoss} of arguments which were rounded to an integer. */
  transient long fPeriodicRounded = 0L;

  /**
   * The digits which sums of machine numbers have lost in the numeric evaluation in progress, or
   * <code>-1</code> while none is tracked - see {@link PrecisionLoss#machineSum(EvalEngine, IExpr,
   * IExpr, IExpr)}.
   */
  transient long fMachineLoss = -1L;

  /** The sum of the losses reported for {@link #fMachineLoss}. */
  transient long fMachineLossSum = 0L;

  /** No <code>N::meprec</code> message, while a numeric value is calculated for internal use. */
  transient boolean fPrecisionLimitQuiet = false;

  /** A numeric function is evaluated once more with arbitrary precision - see {@link MachineFallback}. */
  transient boolean fMachineFallback = false;

  /** The machine underflows of this engine: their count, message and quiet scope. */
  public final MachineUnderflow machineUnderflow() {
    if (fMachineUnderflow == null) {
      fMachineUnderflow = new MachineUnderflow(this);
    }
    return fMachineUnderflow;
  }

  /**
   * Evaluate the arguments of a core function, which <code>function</code> takes evaluated, as the
   * arguments of a function without <code>Hold</code> attributes are evaluated.
   *
   * @return the call with the values in place of the arguments, or {@link F#NIL} if no argument
   *         changed
   */
  public @AllowNIL IAST evaluateArguments(final IAST ast, final IEvaluatedArguments function) {
    final boolean numericArg = isNumericArg(ast);
    final boolean numericMode = fNumericMode;
    IASTMutable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (!arg.isUnevaluated() && function.isEvaluatedArgument(ast, i)) {
        setNumericMode(numericMode);
        result = evalArg(result, ast, arg, i, numericArg);
      }
    }
    return result;
  }

  /**
   * Evaluate an AST, which may have only the {@link ISymbol#PROTECTED} attribute set in the header
   * symbol. Only the evaluation steps are processed, where no attributes are set.
   * 
   * @param ast the AST which should be evaluated.
   * @param attributes
   * @return <code>F.NIL</code> if no evaluation was possible
   */
  private @AllowNIL IExpr evalNoAttributes(IAST ast, int attributes) {
    final boolean argNumericMode = isNumericArg(ast);
    if (!argNumericMode && ast.hasFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS)) {
      // numbers and strings, already evaluated once: evaluating them again changes nothing. A loop
      // reading a large list through a variable re-evaluated all of it at every step
      return F.NIL;
    }
    // SequenceHold is deliberately outside ISymbol#EVAL_ENGINE_ATTRIBUTES, so that a symbol whose
    // only attribute is SequenceHold - S.Rule, one of the hottest heads in the system - keeps this
    // fast path. That means the guard the slow path applies in evalAttributes() has to be repeated
    // here; without it a SequenceHold symbol had its Sequence() arguments spliced anyway.
    if (!Attribute.SEQUENCEHOLD.isSetIn(attributes)) {
      IExpr result = F.flattenSequence(ast);
      if (result.isPresent()) {
        return result;
      }
      result = spliceUnevaluatedSequences(ast);
      if (result.isPresent()) {
        return result;
      }
    }
    final boolean localNumericMode = fNumericMode;
    IASTMutable rlist = F.NIL;
    // memoized in an eval flag: one scan answers every special-argument test of the loop
    final boolean hasSpecialArg = ast.hasSpecialArg();
    // only the list classes which drop their flags on every change may remember the answer
    boolean numbersOrStrings =
        !argNumericMode && (ast instanceof org.matheclipse.core.expression.HMArrayList
            || ast instanceof org.matheclipse.core.expression.ASTRRBTree);
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (numbersOrStrings && !arg.isNumber() && !arg.isString()) {
        numbersOrStrings = false;
      }
      if (!hasSpecialArg || !arg.isUnevaluated()) {
        // fNumericMode = localNumericMode;
        setNumericMode(localNumericMode);
        rlist = evalArg(rlist, ast, arg, i, argNumericMode);
      }
    }
    if (rlist.isPresent()) {
      return rlist;
    }
    if (numbersOrStrings) {
      ast.addFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS);
    }
    return ast.extractConditionalExpression(false);
  }

  /**
   * Evaluate an expression in numeric mode. If evaluation is not possible return the input object.
   * 
   * @param expr the expression to be evaluated
   * @return the numerically evaluated expression or the input object if evaluation is not possible
   */
  public final IExpr evalNumericFunction(final IExpr expr) {
    return evalNumericFunction(expr, true);
  }

  /**
   * Evaluate an expression in numeric mode. If evaluation is not possible return
   * <code>F.NIL</code>.
   * 
   * @param expr the expression to be evaluated
   * @return the numerically evaluated expression or <code>F.NIL</code> if evaluation is not
   *         possible
   */
  public final @AllowNIL IExpr evalNumericFunctionNIL(final IExpr expr) {
    if (expr.isNumericFunction(true)) {
      return evalNumericFunction(expr, false);
    }
    return F.NIL;
  }

  /**
   * Evaluate an expression in numeric mode. If evaluation is not possible return the input object.
   * 
   * @param expr the expression to be evaluated
   * @param checkNumericFunction whether to check if the expression is a numeric function
   * @return the numerically evaluated expression or the input object if evaluation is not possible
   */
  public final IExpr evalNumericFunction(final IExpr expr, boolean checkNumericFunction) {
    if (!checkNumericFunction || expr.isNumericFunction(true)) {
      final boolean oldNumericMode = isNumericMode();
      final long oldDigitPrecision = getNumericPrecision();
      if (oldDigitPrecision <= ParserConfig.MACHINE_PRECISION - 1 && expr.isAST()) {
        INumber cache = doublePrecisionCache.getIfPresent(expr);
        if (cache != null//
            && (isStampedSinceLastChange((IAST) expr) //
                || expr.isNumericConstant())) {
          return cache;
        }
      }
      final int oldSignificantFigures = getSignificantFigures();
      final boolean machinePrecision = oldDigitPrecision <= ParserConfig.MACHINE_PRECISION - 1;
      // the value is read for a decision (a sign, an integer part), not shown as a result
      final long underflows = machineUnderflow().zeroCount();
      try (MachineUnderflow.Quiet quiet = machineUnderflow().quiet()) {
        setNumericMode(true, oldDigitPrecision, oldSignificantFigures);
        IExpr temp = evalWithoutNumericReset(expr);
        if (temp.isListOrAssociation() || temp.isRuleAST()) {
          return ((IAST) temp).mapThread(arg -> evalNumericFunction(arg));
        }
        if (machinePrecision && machineUnderflow().zeroCount() != underflows && expr.isAST()
            && expr.isFree(x -> x.isInexactNumber(), false)) {
          // A machine value underflowed to 0.0 on the way, so that `temp` isn't the value of the
          // exact expression: 0.0 for Pi^(-1000), -1.0 for E^(-1000)*Pi^1000-1. A subnormal value
          // on the way only lost digits and is kept.
          setNumericMode(oldNumericMode);
          setNumericPrecision(oldDigitPrecision);
          IExpr precise;
          try {
            precise = evalN(expr, 2 * ParserConfig.MACHINE_PRECISION);
          } finally {
            // N(expr, digits) leaves its digits as the number of figures to display
            fSignificantFigures = oldSignificantFigures;
          }
          if (precise.isNumber()) {
            temp = precise;
          }
        }
        if (temp.isNumber() && expr.isAST() && machinePrecision) {
          doublePrecisionCache.put((IAST) expr, (INumber) temp);
        }
        return temp;
      } finally {
        setNumericMode(oldNumericMode);
        setNumericPrecision(oldDigitPrecision);
      }
    }
    return expr;

  }

  /**
   * Store the current numeric mode and evaluate the expression <code>expr</code>. After evaluation
   * reset the numeric mode to the value stored before the evaluation starts. If evaluation is not
   * possible return the input object.
   *
   * <p>
   * <b>Note:</b> if this method catches exception <code>
   * org.matheclipse.parser.client.math.MathException</code>, it returns the input expression.
   *
   * @param patternExpr the object which should be evaluated
   * @return the evaluated object
   */
  public final IExpr evalPattern(final IExpr patternExpr) {
    IExpr expr = patternExpr;
    boolean numericMode = fNumericMode;
    boolean patternMatcherMode = fEvalPatternMatcherMode;
    try {
      fEvalPatternMatcherMode = true;
      expr = RepeatedPattern.inPattern(patternExpr, this);
      if (expr.isFreeOfPatterns()) {
        return evalWithoutNumericReset(expr);
      }
      final boolean heldPatterns = expr.isAST() && isPatternInHeldPartOnly(expr);
      if (heldPatterns || (expr.isAST() && isComputedPattern(expr))) {
        // the pattern is the value of a computation, as in Hold({_Integer})[[1]] or Nest(f, _, 2).
        // A condition of the pattern doesn't decide about the rule which is evaluated here.
        final boolean evalRHSMode = fEvalRHSMode;
        IExpr value;
        try {
          fEvalRHSMode = false;
          value = heldPatterns ? evalWithoutNumericReset(expr) : evalComputedPattern(expr);
        } finally {
          fEvalRHSMode = evalRHSMode;
        }
        if (!value.equals(expr)) {
          return evalPattern(value);
        }
      }
      if (expr.isAST()) {
        if (expr.isOneIdentityAST() && expr.head().isBuiltInSymbol()) {
          // Times(x_) or Plus(x_) is x_ as an expression too; for a symbol of a package, f(y_)
          // with OneIdentity still matches f(...) only
          if (expr.first().isAST()) {
            return evalHoldPattern((IAST) expr.first()).orElse(expr.first());
          }
          return expr.first();
        }
        return evalHoldPattern((IAST) expr).orElse(expr);
      }
      if (expr instanceof IPatternObject) {
        // the head test of _Head(x)
        return expr.evaluate(this).orElse(expr);
      }
      return expr;
    } catch (AbortException | TimeoutException flow) {
      throw flow;
    } catch (MathException ce) {
      return expr;
    } finally {
      setNumericMode(numericMode);
      fEvalPatternMatcherMode = patternMatcherMode;
    }
  }

  /**
   * Evaluate an expression with patterns to the pattern it stands for. A function which can't take
   * the pattern as its argument, like <code>Quantity(_, _)</code>, stays as it is without a message.
   * The other ones evaluate it as they are defined: <code>_==_</code> is <code>True</code>, and
   * <code>Max(_, _)</code> is <code>_</code>.
   */
  private IExpr evalComputedPattern(IExpr expr) {
    return withQuietMode(() -> evalWithoutNumericReset(expr));
  }

  /**
   * Whether <code>expr</code> is evaluated to get the pattern, as in <code>Nest(f, _, 2)</code>.
   * A pattern is matched as it is written if it has a head with definitions of the user, which may
   * match the pattern itself: with <code>f(x_) := 0</code> the pattern <code>f(_)</code> stands for
   * the calls of <code>f</code>, and not for <code>0</code>.
   */
  private static boolean isComputedPattern(IExpr expr) {
    return expr.isFree(x -> x.isAST() && !x.topHead().isBuiltInSymbol()
        && x.topHead().getRulesData() != null, true);
  }

  /**
   * <code>true</code> if every pattern object of <code>expr</code> lies inside a
   * <code>Hold</code>, <code>HoldForm</code> or <code>HoldComplete</code> part or inside a call of
   * a function which matches with it, like <code>FreeQ(list, p(0, _))</code>, so that none of them
   * is an active pattern of <code>expr</code> as it is written. Such a form is evaluated:
   * <code>Switch({}, {} &amp;&amp; !FreeQ({p(0, 0)}, p(0, _)), ...)</code> compares with
   * <code>{}</code>.
   */
  private static boolean isPatternInHeldPartOnly(IExpr expr) {
    if (expr instanceof IPatternObject) {
      return false;
    }
    if (expr.isAST() && !expr.isFreeOfPatterns()) {
      IAST ast = (IAST) expr;
      IExpr head = ast.head();
      if (head == S.Hold || head == S.HoldForm || head == S.HoldComplete) {
        return true;
      }
      if (head == S.FreeQ || head == S.MemberQ || head == S.MatchQ || head == S.Cases
          || head == S.Count || head == S.Position || head == S.DeleteCases
          || head == S.ReplaceAll || head == S.Replace || head == S.ReplaceRepeated) {
        // the patterns are data of the matching function, its value is no pattern of expr
        return ast.argSize() >= 2;
      }
      if (head == S.Blank || head == S.BlankSequence || head == S.BlankNullSequence
          || head == S.Pattern || head == S.Optional || head == S.Repeated
          || head == S.RepeatedNull || head == S.Condition || head == S.PatternTest
          || head == S.Except || head == S.HoldPattern || head == S.Verbatim
          || head == S.OptionsPattern || head == S.PatternSequence) {
        return false;
      }
      for (int i = 0; i < ast.size(); i++) {
        if (!isPatternInHeldPartOnly(ast.get(i))) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Create a pattern matcher
   *
   * @param patternExpression the object which should be transformed into a pattern matcher
   * @return an <code>IPatterMatcher</code> created from the given expression.
   */
  public final IPatternMatcher evalPatternMatcher(final IExpr patternExpression) {
    return new PatternMatcher(evalPattern(patternExpression));
  }

  /**
   * Create a pattern matcher and evaluator.
   *
   * @param patternExpression the pattern expression to be transformed into a pattern matcher
   * @param rightHandside the right-hand side expression for the pattern matcher and evaluator
   * @return an <code>IPatternMatcher</code> created from the given expressions
   */
  public final IPatternMatcher evalPatternMatcher(final IExpr patternExpression,
      final IExpr rightHandside) {
    return new PatternMatcherAndEvaluator(evalPattern(patternExpression), rightHandside);
  }

  /**
   * Evaluate an expression in &quot;quiet mode&quot;. If evaluation is not possible return the
   * input object. In &quot;quiet mode&quot; all warnings will be suppressed.
   *
   * @param expr the expression which should be evaluated
   * @return the evaluated object
   * @see EvalEngine#evalWithoutNumericReset(IExpr)
   */
  public final IExpr evalQuiet(final IExpr expr) {
    return withQuietMode(() -> evaluate(expr));
  }

  /**
   * Run <code>supplier</code> in &quot;quiet mode&quot; and restore the previous mode afterwards.
   * In &quot;quiet mode&quot; all warnings will be suppressed.
   *
   * <p>
   * Use this for a computation which is more than a single evaluation - a speculative rewrite which
   * evaluates several intermediate expressions, for example - where the messages produced along the
   * way describe expressions the caller never sees. For a plain expression prefer
   * {@link #evalQuiet(IExpr)} or {@link #evalQuietNIL(IExpr)}.
   *
   * @param <T> the result type of the supplier
   * @param supplier the computation to run
   * @return whatever <code>supplier</code> returns
   */
  public final <T> T withQuietMode(final Supplier<T> supplier) {
    boolean quiet = isQuietMode();
    try {
      setQuietMode(true);
      return supplier.get();
    } finally {
      setQuietMode(quiet);
    }
  }

  /**
   * Evaluate an expression in &quot;quiet mode&quot;. If evaluation is not possible return <code>
   * F.NIL</code>. In &quot;quiet mode&quot; all warnings would be suppressed.
   *
   * @param expr the expression which should be evaluated
   * @return the evaluated object or {@link F#NIL} if no evaluation was possible
   * @see EvalEngine#evalWithoutNumericReset(IExpr)
   */
  public final IExpr evalQuietNIL(final IExpr expr) {
    return withQuietMode(() -> evaluateNIL(expr));
  }

  /**
   * Evaluate an expression in &quot;quiet mode&quot;. If evaluation is not possible return <code>
   * F.NIL</code>. In &quot;quiet mode&quot; all warnings would be suppressed.
   *
   * @param expr the expression which should be evaluated
   * @return the evaluated object or {@link F#NIL} if no evaluation was possible
   * @deprecated use {@link #evalQuietNIL(IExpr)}
   */
  @Deprecated
  public final IExpr evalQuietNull(final IExpr expr) {
    return evalQuietNIL(expr);
  }

  /**
   * Evaluate the rules for an AST.
   *
   * @param symbol
   * @param argsAST
   * @return <code>F.NIL</code> if no evaluation happened
   */
  public @AllowNIL IExpr evalRules(ISymbol symbol, IAST argsAST) {
    IAST ast;
    boolean[] unevaluatedFunction = new boolean[] {false};
    if (argsAST.hasSpecialArg() && argsAST.exists(x -> x.isAST(S.Unevaluated, 2))
        && !(symbol == S.Function && argsAST.head().isAST())) {
      // a pure function evaluates its arguments itself and takes Unevaluated off afterwards;
      // taken off here, it would evaluate them all the same
      ast = mapUnevaluated(argsAST, unevaluatedFunction);
    } else {
      ast = argsAST;
    }
    IExpr temp = evalUpRules(ast);
    if (temp.isPresent()) {
      return temp;
    }

    if (sBuiltinOptions && builtinOptions().fChangesValues && (fLibraryFunction == null //
        ? LibraryFunctions.isLibraryFunction(symbol)
        : fLibraryFunction == symbol)) {
      // the options stored with SetOptions are for the calls of the user, and not for the calls the
      // function makes of itself; an expression which doesn't evaluate with them may evaluate
      // without them, and the other way round
      temp = evalAsLibraryFunction(fLibraryFunction == null ? symbol : S.None,
          () -> evalASTBuiltinFunction(symbol, ast));
    } else {
      temp = evalASTBuiltinFunction(symbol, ast);
    }
    if (temp.isPresent()) {
      return temp;
    }
    if (ast.argSize() >= 1 && ast.argSize() <= 2 && ast.last() instanceof ASTSeriesData) {
      // a numeric function of a series is a series as well
      temp = ASTSeriesData.functionOfSeries(ast, this);
      if (temp.isPresent()) {
        return temp;
      }
    }
    if (fNumericMode && RulesData.isUpRulesDefined()) {
      // N(f(x_)) := value: the numerical value of a call which has no other value
      RulesData rulesData = symbol.getRulesData();
      if (rulesData != null && rulesData.hasNValues()) {
        temp = evalNValue(rulesData, ast);
        if (temp.isPresent()) {
          return temp;
        }
      }
    }
    if (unevaluatedFunction[0]) {
      return ast;
    }
    return F.NIL;
  }

  /**
   * The left-hand-side an N-value of <code>expr</code> is stored with at the current precision:
   * <code>N(expr)</code> for machine precision, otherwise <code>N(expr, digits.)</code> with the
   * digits <code>N</code> was asked for as a machine real, not the working precision with its guard
   * digits.
   *
   * @param expr a symbol or a call
   */
  public IAST nValueLHS(IExpr expr) {
    if (isArbitraryMode()) {
      return F.binaryAST2(S.N, expr, F.num(getSignificantFigures()));
    }
    return F.unaryAST1(S.N, expr);
  }

  /**
   * The N-value of <code>expr</code> at the current precision, numericized with that precision:
   * <code>N(f(1)) = {1, 2}</code> gives <code>{1., 2.}</code> for <code>f(1)</code>.
   *
   * @param rulesData the rules of the symbol of <code>expr</code>
   * @param expr a symbol or a call
   * @return {@link F#NIL} if <code>expr</code> has no N-value at the current precision
   */
  public IExpr evalNValue(RulesData rulesData, IExpr expr) {
    IExpr value = rulesData.evalUpRule(nValueLHS(expr), this);
    if (value.isNIL() && !isArbitraryMode()) {
      // a definition N(f(x_), p_) := ... takes the precision as a second argument and gives the
      // numerical value itself
      return rulesData.evalUpRule(machineNValueLHS(expr), this);
    }
    if (value.isPresent() && !value.isInexactNumber()) {
      if (isArbitraryMode()) {
        return F.binaryAST2(S.N, value, F.ZZ(getSignificantFigures()));
      }
      return F.unaryAST1(S.N, value);
    }
    return value;
  }

  /** <code>N(expr, {MachinePrecision, MachinePrecision})</code>, the form N-values are stored in. */
  public IAST machineNValueLHS(IExpr expr) {
    return F.binaryAST2(S.N, expr, F.list(S.MachinePrecision, S.MachinePrecision));
  }

  /**
   * Evaluates and potentially transforms an argument of an abstract syntax tree (AST) based on
   * specific attributes. This method processes a given argument of an AST, recursively evaluating
   * its attributes and applying transformations if certain conditions are met. If the argument is a
   * square root or an exponential expression, it is replaced with the corresponding power
   * expression. The method ensures that the result list is updated with the transformed argument.
   * 
   * @param ast the original abstract syntax tree (AST) containing the argument
   * @param i the index of the argument in the AST
   * @param argI the argument of the AST to be evaluated and transformed
   * @param resultList the mutable result list to store the transformed AST
   * @param noEvaluation a flag indicating whether evaluation should be skipped
   * @param level the current recursion level for attribute evaluation
   * @return the updated result list with the transformed argument
   */
  private IASTMutable evalSetAttributeArg(IAST ast, int i, IAST argI, IASTMutable resultList,
      boolean noEvaluation, int level) {
    IExpr expr = evalSetAttributesRecursive(argI, noEvaluation, true, level + 1);
    if (expr != argI && expr.isPresent()) {
      resultList = resultList.setIf(ast, i, expr);
    } else {
      expr = argI;
    }
    if (expr.isAST()) {
      if (((IAST) expr).size() == 2) {
        IExpr arg1 = ((IAST) expr).arg1();
        if (expr.isSqrt()) {
          resultList = resultList.setIf(ast, i, S.Power.of(this, arg1, F.C1D2));
        } else if (expr.isAST(S.Exp, 2)) {
          resultList = resultList.setIf(ast, i, S.Power.of(this, S.E, arg1));
        }
      }
    }
    return resultList;
  }

  /**
   * Evaluate the ast recursively, according to the attributes Flat, HoldAll, HoldFirst, HoldRest,
   * Orderless to create pattern-matching expressions directly or for the left-hand-side of a <code>
   * Set[]</code>, <code>SetDelayed[]</code>, <code>UpSet[]</code> or <code>UpSetDelayed[]</code>
   * expression
   *
   * @param ast
   * @return <code>ast</code> if no evaluation was executed.
   * @deprecated use evalHoldPattern
   */
  @Deprecated
  public IExpr evalSetAttributes(IAST ast) {
    return evalHoldPattern(ast, false, false);
  }

  /**
   * Evaluate the ast recursively, according to the attributes Flat, HoldAll, HoldFirst, HoldRest,
   * Orderless to create pattern-matching expressions directly or for the left-hand-side of a <code>
   * Set[]</code>, <code>SetDelayed[]</code>, <code>UpSet[]</code> or <code>UpSetDelayed[]</code>
   * expression
   *
   * @param ast
   * @param noEvaluation (sub-)expressions which contain no patterns should not be evaluated
   * @return <code>ast</code> if no evaluation was executed.
   * @deprecated use evalHoldPattern
   */
  @Deprecated
  public IExpr evalSetAttributes(IAST ast, boolean noEvaluation) {
    return evalHoldPattern(ast, noEvaluation, false);
  }

  /**
   * Is this argument one of the constructs a pattern is built out of?
   *
   * <p>
   * The left-hand side of a definition is turned into a matcher before it is stored, and the
   * pattern constructs in it have to become pattern objects for that. A holding head must not stop
   * that from happening: <code>f[x_, expr_, OptionsPattern[]] := …</code> is a rule with options
   * whether or not <code>f</code> holds its arguments - the hold says what happens to the arguments
   * of a <em>call</em>, not to the shape of the rule.
   */
  private static boolean isPatternConstruct(IExpr expr) {
    if (!expr.isAST()) {
      return false;
    }
    int headID = ((IAST) expr).headID();
    switch (headID) {
      case ID.Blank:
      case ID.BlankSequence:
      case ID.BlankNullSequence:
      case ID.Pattern:
      case ID.Optional:
      case ID.OptionsPattern:
      case ID.Repeated:
      case ID.RepeatedNull:
      case ID.PatternTest:
      case ID.Alternatives:
      case ID.Except:
      case ID.PatternSequence:
      case ID.Longest:
      case ID.Shortest:
        return true;
      default:
        return false;
    }
  }

  /**
   * Whether a call of <code>head</code> computes the pattern a matcher is built from, as in
   * <code>MatchQ(u, Table(_, 3))</code>: for a matcher it is evaluated, whatever its hold
   * attributes say. A definition keeps its left-hand side as it is written.
   */
  private static boolean buildsPattern(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Append:
      case ID.Block:
      case ID.ConstantArray:
      case ID.Flatten:
      case ID.If:
      case ID.Join:
      case ID.Module:
      case ID.Prepend:
      case ID.Reverse:
      case ID.Table:
      case ID.With:
        return true;
      default:
        return false;
    }
  }

  private @AllowNIL IExpr evalSetAttributesRecursive(IAST ast, boolean noEvaluation,
      boolean evalNumericFunction, int level) {
    // final ISymbol symbol = ast.topHead();
    IExpr head = ast.head();
    if ((!(head instanceof IPatternObject)
        || head instanceof org.matheclipse.core.expression.PatternNested) && !noEvaluation) {
      // a PatternNested head h:heads gets the value of heads, see PatternNested#evaluate()
      IExpr headResult = head.evaluate(this);
      if (headResult.isPresent()) {
        ast = ast.apply(headResult);
        head = headResult;
      }
    }
    ISymbol symbol = head.topHead();
    if (head.isSymbol()) {
      symbol = (ISymbol) head;
    }

    // if (symbol.isBuiltInSymbol()) {
    // call so that attributes may be set in
    // AbstractFunctionEvaluator#setUp() method
    // ((IBuiltInSymbol) symbol).getEvaluator();
    // }
    int headID = ast.headID();
    if (headID >= 0) {
      if (headID == ID.Blank || headID == ID.BlankSequence || headID == ID.BlankNullSequence
          || headID == ID.Pattern || headID == ID.Optional || headID == ID.OptionsPattern
          || headID == ID.Repeated || headID == ID.RepeatedNull) {
        if (headID == ID.Optional && ast.size() == 3 && ast.arg1().isAST(S.Pattern, 3)) {
          // x:p:v - the named pattern x:p is read as the expression Pattern[x, p]; the pattern
          // object is made here
          IExpr named =
              evalSetAttributesRecursive((IAST) ast.arg1(), noEvaluation, evalNumericFunction,
                  level + 1);
          if (named.isPresent() && named != ast.arg1()) {
            ast = ast.setAtCopy(1, named);
          }
        }
        // a pattern construct with a wrong number of arguments stays as it is
        return ((IBuiltInSymbol) ast.head()).getEvaluator().evaluate(ast, this).orElse(ast);
      }
    }

    final int attributes = symbol.getAttributes();
    IASTMutable resultList = F.NIL;

    if (fEvalPatternMatcherMode && ast.isAST(S.Condition, 3)) {
      // Condition() has the HoldAll attribute, so the loop below would leave both arguments
      // unevaluated. When a matcher is built from `lhs /; test` only the test has to stay
      // unevaluated though: the left-hand-side is a pattern like any other and is evaluated, which
      // is what HoldPattern() exists to opt out of. Without this, a computed sub-expression of the
      // pattern (for example the exponent in `a_.*v_^Expon(px,x)`) is matched literally and the
      // pattern never matches.
      //
      // Only while a matcher is built (see evalPattern). For the left-hand-side of a definition
      // (`lhs /; test = rhs`) the pattern must stay untouched, because evaluating it would apply
      // the rules already defined for the very symbol which is being defined.
      IExpr lhs = ast.arg1();
      if (lhs.isAST()) {
        IExpr temp =
            evalSetAttributesRecursive((IAST) lhs, noEvaluation, evalNumericFunction, level + 1);
        if (temp.isPresent()) {
          return ast.setAtCopy(1, temp);
        }
      }
      return F.NIL;
    }

    {
      final int astSize = ast.size();
      final boolean holdFirst =
          Attribute.HOLDALL.isSetIn(attributes) || Attribute.HOLDFIRST.isAnySetIn(attributes);
      final boolean holdRest =
          Attribute.HOLDALL.isSetIn(attributes) || Attribute.HOLDREST.isAnySetIn(attributes);

      if (astSize > 1 && (!holdFirst || isPatternConstruct(ast.arg1()))) {
        IExpr expr = ast.arg1();
        if (expr.isAST()) {
          resultList = evalSetAttributeArg(ast, 1, (IAST) expr, resultList, noEvaluation, level);
        } else if (expr instanceof IPatternObject || !noEvaluation) {
          // a pattern object evaluates only the expression of its head test, as in _Head(x)
          IExpr temp = expr.evaluate(this);
          if (temp.isPresent()) {
            resultList = ast.setAtCopy(1, temp);
          }
        }
      }
      if (astSize > 2) {
        for (int i = 2; i < astSize; i++) {
          IExpr expr = ast.get(i);
          if (holdRest && !isPatternConstruct(expr)) {
            continue;
          }
          if (expr.isAST()) {
            resultList = evalSetAttributeArg(ast, i, (IAST) expr, resultList, noEvaluation, level);
          } else if (expr instanceof IPatternObject || !noEvaluation) {
            resultList = resultList.setIfPresent(ast, i, expr.evaluate(this));
          }
        }
      }
    }
    if (headID == ID.Apply && ast.isAST2() && !noEvaluation) {
      // Alternatives @@ {a_, b__} builds the pattern a_ | b__
      IAST apply = resultList.orElse(ast);
      IExpr temp = ((IBuiltInSymbol) S.Apply).getEvaluator().evaluate(apply, this);
      if (temp.isPresent()) {
        if (temp.isAST()) {
          return evalSetAttributesRecursive((IAST) temp, noEvaluation, evalNumericFunction,
              level + 1).orElse(temp);
        }
        return temp;
      }
    }
    if (!Attribute.SEQUENCEHOLD.isSetIn(attributes)
        && !Attribute.HOLDALLCOMPLETE.isSetIn(attributes)) {
      // {___, Sequence @@ {b, c}, ___} is the pattern {___, b, c, ___}
      IAST current = resultList.orElse(ast);
      if (current.exists(x -> x.isSequence(), 1)) {
        IASTAppendable spliced = F.ast(current.head(), current.argSize() + 4);
        for (int i = 1; i < current.size(); i++) {
          IExpr argument = current.get(i);
          if (argument.isSequence()) {
            spliced.appendArgs((IAST) argument);
          } else {
            spliced.append(argument);
          }
        }
        resultList = spliced;
      }
    }
    if (!Attribute.HOLDALL.isSetIn(attributes)) {
      final int astSize = ast.size();
      if (evalNumericFunction && (!Attribute.HOLDALL.isAnySetIn(attributes))) {
        IAST f = resultList.orElse(ast);
        if (f.isNumericFunction(true)) {
          IExpr temp = evalLoop(f);
          if (temp.isPresent()) {
            return temp;
          }
        }
      }
    }
    if (resultList.isPresent()) {
      if (resultList.size() > 2 && ISymbol.hasFlatAttribute(attributes)) {
        // associative
        IASTAppendable result;
        if ((result = EvalAttributes.flattenDeep(resultList)).isPresent()) {
          return evalSetOrderless(result, attributes, noEvaluation, level);
        }
      }
      // also a call with one argument: in c(a(i+1)) = v the argument a(4) evaluates further
      IExpr expr = evalSetOrderless(resultList, attributes, noEvaluation, level);
      if (expr.isPresent()) {
        return expr;
      }
      return resultList;
    }

    if (ast.hasAnyFlag(Group.FLATTENED_OR_SORTED)
        && (noEvaluation || !fEvalPatternMatcherMode || !ast.isFreeOfPatterns())) {
      // already flattened or sorted. When a matcher is built from a pattern expression (see
      // evalPattern) a part without patterns, which an earlier build of the same expression
      // sorted, is still evaluated: Times(-1, Infinity) in MatchQ(n, Infinity | -Infinity |
      // _Integer) has to become DirectedInfinity(-1) on every build, not only the first one. The
      // values substituted into a definition's a_ + b_ while it matches stay unevaluated.
      return ast;
    }

    if (!ast.hasAnyFlag(Group.FLATTENED_OR_SORTED) && ISymbol.hasFlatAttribute(attributes)) {
      // associative
      IASTAppendable result;
      if ((result = EvalAttributes.flattenDeep(ast)).isPresent()) {
        return evalSetOrderless(result, attributes, noEvaluation, level);
      }
    }
    return evalSetOrderless(ast, attributes, noEvaluation, level);
  }

  /**
   * @param ast
   * @param attributes
   * @param noEvaluation
   * @param level
   * @return <code>ast</code> if no evaluation was possible
   */
  private IExpr evalSetOrderless(IAST ast, final int attributes, boolean noEvaluation, int level) {
    if (ISymbol.hasOrderlessAttribute(attributes)) {
      ast = sortOrderlessCopy(ast);
      // if (level > 0 && !noEvaluation && ast.isFreeOfPatterns()) {
      if (!noEvaluation) {
        if (ast.isPlus()) {
          return S.Plus.getEvaluator().evaluate(ast, this).orElse(ast);
        }
        if (ast.isTimes()) {
          return S.Times.getEvaluator().evaluate(ast, this).orElse(ast);
        }
      }
    }
    if ((level > 0 || (fEvalPatternMatcherMode && buildsPattern(ast.head()))) && !noEvaluation) {
      if (!ast.head().isBuiltInSymbol()) {
        // the rules of a package function are ordinary code: Options[f] in their body evaluates
        final boolean evalLHSMode = suspendEvalLHSMode();
        try {
          return evaluate(ast);
        } finally {
          restoreEvalLHSMode(evalLHSMode);
        }
      }
      return evaluate(ast);
    }

    return ast;
  }

  /**
   * Test if <code>expr</code> could be evaluated to {@link S#True}. If a <code>
   * org.matheclipse.parser.client.math.MathException</code> occurs during evaluation, return
   * {@link S#False}.
   *
   * @param expr
   * @return {@link S#True} if the expression could be evaluated to symbol <code>True</code> and
   *         {@link S#False} in all other cases
   */
  public final IBuiltInSymbol evalSymbolTrue(final IExpr expr) {
    return evalTrue(expr) ? S.True : S.False;
  }

  /**
   * Currently only the Rubi TagSet rules for <code>Dist()</code> are implemented
   *
   * @param ast
   * @return
   */
  private @AllowNIL IExpr evalTagSetPlusTimes(IAST ast) {
    if (!ast.hasSpecialArg()) {
      // both Rubi hooks below require an argument with the head `Dist`, which hasSpecialArg()
      // covers - and by now the flag was already computed while the arguments were evaluated
      return F.NIL;
    }
    if (ast.isPlus()) {
      return UtilityFunctionCtors.evalRubiDistPlus(ast, this);
    } else if (ast.isTimes()) {
      return UtilityFunctionCtors.evalRubiDistTimes(ast, this);
    }
    return F.NIL;
  }

  /**
   * Evaluate the expression <code>expr</code> and return the result. If the evaluation takes longer
   * than <code>seconds</code> the evaluation is aborted and the <code>defaultValue</code> is
   * returned.
   * 
   * @param expr the expression which should be evaluated
   * @param defaultValue the value which should be returned if the evaluation takes longer than
   *        <code>seconds</code>. If <code>defaultValue == F.NIL</code> return {@link S#$Aborted}
   * @param seconds the time in seconds; a value greater than 0 is expected
   * @return the result of the evaluation or <code>defaultValue</code> if the evaluation takes
   *         longer than <code>seconds</code>.
   */
  public IExpr evalTimeConstrained(final IExpr expr, IExpr defaultValue, long seconds) {
    return evalTimeConstrainedMillis(expr, defaultValue, TimeLimits.millis(seconds));
  }

  /**
   * Like {@link #evalTimeConstrained(IExpr, IExpr, long)}, with the time limit in milliseconds -
   * <code>TimeConstrained(expr, 0.3)</code> stops after 0.3 seconds. The evaluation runs on this
   * thread, under the earlier of this limit and the ones it is nested in, see {@link TimeLimits}.
   *
   * @param millis the time in milliseconds; a value greater than 0 is expected
   */
  public IExpr evalTimeConstrainedMillis(final IExpr expr, IExpr defaultValue, long millis) {
    return TimeLimits.evaluate(expr, millis, defaultValue, this);
  }

  /**
   * The evaluation modes which built-in functions switch for a part of an evaluation and switch
   * back when that part ends, as bits. When a time limit cuts the part short, the switching back
   * isn't always reached; {@link TimeLimits} restores them with
   * {@link #restoreModes(int, int, long, int)}.
   */
  int modeFlags() {
    int flags = 0;
    flags |= fNumericMode ? 1 : 0;
    flags |= fTogetherMode ? 2 : 0;
    flags |= fExpandCoefficientsMode ? 4 : 0;
    flags |= fNoSimplifyMode ? 8 : 0;
    flags |= fEvalLHSMode ? 16 : 0;
    flags |= fEvalRHSMode ? 32 : 0;
    flags |= fDisabledTrigRules ? 64 : 0;
    flags |= fQuietMode ? 128 : 0;
    flags |= fEvalPatternMatcherMode ? 256 : 0;
    flags |= fPrecisionLimitQuiet ? 512 : 0;
    flags |= fMachineFallback ? 1024 : 0;
    return flags;
  }

  /** The nesting depth of rule conditions, which {@link TimeLimits} restores with the modes. */
  int conditionDepth() {
    return fConditionDepth;
  }

  /**
   * Restore the modes {@link #modeFlags()}, the condition depth, and the numeric precision and
   * significant figures.
   */
  void restoreModes(int flags, int conditionDepth, long precision, int significantFigures) {
    fNumericMode = (flags & 1) != 0;
    fTogetherMode = (flags & 2) != 0;
    fExpandCoefficientsMode = (flags & 4) != 0;
    fNoSimplifyMode = (flags & 8) != 0;
    fEvalLHSMode = (flags & 16) != 0;
    fEvalRHSMode = (flags & 32) != 0;
    fDisabledTrigRules = (flags & 64) != 0;
    fQuietMode = (flags & 128) != 0;
    fEvalPatternMatcherMode = (flags & 256) != 0;
    fPrecisionLimitQuiet = (flags & 512) != 0;
    fMachineFallback = (flags & 1024) != 0;
    fConditionDepth = conditionDepth;
    if (getNumericPrecision() != precision) {
      setNumericPrecision(precision);
    }
    fSignificantFigures = significantFigures;
  }


  /**
   * A checkpoint of the time limits for a loop in a built-in function, which may run without
   * passing {@link #evalLoop(IExpr)} - <code>While(True)</code> evaluates nothing. Throws
   * {@link TimeoutException} if the thread was interrupted, or if the earliest deadline of
   * {@link TimeLimits} has passed.
   */
  public final void checkTimeLimit() {
    if (Thread.currentThread().isInterrupted()) {
      throw TimeoutException.TIMED_OUT;
    }
    if (fTimeConstrainedMillis > 0 && (++fDeadlineTicks & DEADLINE_CHECK_MASK) == 0
        && deadlineClockMillis() > fTimeConstrainedMillis) {
      throw TimeoutException.TIMED_OUT;
    }
  }

  public @AllowNIL IExpr evalTimeConstrained(final IExpr expr, long seconds) {
    return evalTimeConstrained(expr, F.NIL, seconds);
  }

  /**
   * Create the {@link NullPointerException} which {@link #evalTimeConstrained(IExpr, IExpr, long)}
   * raises in {@link Config#FUZZ_TESTING} mode to flag an exception that escaped the evaluation
   * thread.
   *
   * <p>
   * The evaluation runs in a worker thread, so the exception the fuzz harness finally catches is
   * created on the calling thread and its stack trace only shows {@code evalTimeConstrained} and
   * its callers &mdash; useless for analysing the actual defect. Chaining {@code cause} keeps the
   * worker thread's stack trace reachable through {@link Throwable#getCause()}, which is where the
   * real problem is described.
   *
   * @param cause the exception that was thrown inside the evaluation thread
   */
  private static NullPointerException fuzzSignal(Throwable cause) {
    NullPointerException npe =
        new NullPointerException("fuzz testing: " + cause.getClass().getName());
    npe.initCause(cause);
    return npe;
  }

  /**
   * Evaluate the expression and return the <code>Trace[expr]</code> (i.e. all (sub-)expressions
   * needed to calculate the result).
   *
   * @param expr the expression which should be evaluated.
   * @param matcher a filter which determines the expressions which should be traced, If the matcher
   *        is set to <code>null</code>, all expressions are traced.
   * @return the list of traced expressions
   */
  public final IAST evalTrace(final IExpr expr, Predicate<IExpr> matcher) {
    return evalTrace(expr, matcher, null);
  }

  /**
   * Evaluate the expression and return the <code>Trace[expr]</code> (i.e. all (sub-)expressions
   * needed to calculate the result).
   *
   * @param expr the expression which should be evaluated.
   * @param matcher a filter which determines the expressions which should be traced, If the matcher
   *        is set to <code>null</code>, all expressions are traced.
   * @param result if not <code>null</code>, <code>result[0]</code> is set to the value of
   *        <code>expr</code>
   * @return the list of traced expressions
   */
  public final IAST evalTrace(final IExpr expr, Predicate<IExpr> matcher, IExpr[] result) {
    IAST traceList = F.List();
    try {
      setTraceMode(true);
      fTraceStack = new TraceStack(matcher);
      IExpr value = evaluate(expr);
      if (result != null) {
        result[0] = value;
      }
    } finally {
      traceList = endTrace();
    }
    return traceList;
  }

  /**
   * Evaluate an expression while <code>listener</code> collects the evaluation steps, then put the
   * engine back the way it was.
   *
   * <p>
   * The listener, the trace mode <b>and</b> the Rubi result cache are saved and restored: a cache
   * hit answers an integral without matching a single rule, so a second
   * <code>TraceForm(Integrate(...))</code> in the same session would show no steps at all. A nested
   * call restores the listener of the call around it.
   *
   * @param expr the expression to evaluate
   * @param listener collects the steps
   * @return the evaluated expression
   * @see org.matheclipse.core.eval.steps.StepsListener
   */
  public final IExpr evalWithStepListener(final IExpr expr, final IEvalStepListener listener) {
    final boolean traceMode = fTraceMode;
    final IEvalStepListener traceStack = fTraceStack;
    final Cache<IAST, IExpr> rubiCache = rubiASTCache;
    try {
      rubiASTCache = null;
      setStepListener(listener);
      return evaluate(expr);
    } finally {
      fTraceMode = traceMode;
      fTraceStack = traceStack;
      rubiASTCache = rubiCache;
    }
  }

  /**
   * Evaluate an expression in &quot;traceless mode&quot;. If evaluation is not possible return the
   * input object. In &quot;traceless mode&quot; all trace outputs will be suppressed.
   *
   * @param expr the expression which should be evaluated in traceless mode
   * @return the evaluated object
   */
  public final IExpr evalTraceless(final IExpr expr) {
    boolean quiet = fQuietMode;
    boolean numericMode = fNumericMode;
    boolean traceMode = fTraceMode;
    try {
      setTraceMode(false);
      setQuietMode(true);
      return evalWithoutNumericReset(expr);
    } finally {
      setNumericMode(numericMode);
      fTraceMode = traceMode;
      fQuietMode = quiet;
    }
  }

  /**
   * If <code>expr</code> can be evaluated to {@link S#True} or {@link S#False} return the java
   * <code>true</code> or <code>false</code> values respectively. If a {@link MathException} occurs
   * during evaluation, return <code>false</code> - except for a <code>Throw</code> or an
   * <code>Abort</code>, which leave the test as they leave any other evaluation: a test is a callback
   * of <code>Select</code>, <code>Cases</code> or a pattern, and its <code>Catch</code> is outside.
   *
   * @param expr the expression which should be evaluated
   * @return <code>true</code> if the expression could be evaluated to symbol {@link S#True} and
   *         <code>false</code> in all other cases
   */
  public final boolean evalTrue(final IExpr expr) {
    if (expr == S.True) {
      return true;
    }
    if (expr == S.False) {
      return false;
    }
    fConditionDepth++;
    // a condition is ordinary code, also when the rule it belongs to is tried on the left-hand
    // side of a definition: in that mode Options[f] and every other HoldAll built-in stay
    // unevaluated
    final boolean evalLHSMode = fEvalLHSMode;
    fEvalLHSMode = false;
    try {
      return evaluate(expr).isTrue();
    } catch (ThrowException | AbortException | TimeoutException flow) {
      // a time limit passed while the test ran: answering False would end a While loop early
      // with whatever value its variables had at that moment
      throw flow;
    } catch (org.matheclipse.core.eval.exception.BreakException
        | org.matheclipse.core.eval.exception.ContinueException loopControl) {
      // Break() or Continue() in a test, like the predicate of Select or a condition of Cases,
      // leaves the test and goes to the enclosing loop
      throw loopControl;
    } catch (ReturnException re) {
      if (re.getForm() == S.Select && isEvaluatingIteration(S.Select)) {
        // Return(value, Select) in the predicate of Select leaves the Select
        throw re;
      }
      return false;
    } catch (MathException rex) {
      return false;
    } finally {
      fEvalLHSMode = evalLHSMode;
      fConditionDepth--;
    }
  }

  /**
   * Leave the mode in which a left-hand side is evaluated, for a condition. Pair with
   * {@link #restoreEvalLHSMode(boolean)}.
   *
   * @return the mode before
   */
  public final boolean suspendEvalLHSMode() {
    final boolean evalLHSMode = fEvalLHSMode;
    fEvalLHSMode = false;
    return evalLHSMode;
  }

  public final void restoreEvalLHSMode(boolean evalLHSMode) {
    fEvalLHSMode = evalLHSMode;
  }

  /**
   * Test if the predicate <code>head(arg1)</code> can be evaluated to {@link S#True}. If a
   * {@link MathException} occurs during evaluation, return <code>false</code>.
   *
   * @param head the head of the unary predicate which should be evaluated
   * @param arg the first argument of the unary predicate which should be evaluated
   * @return <code>true</code> if the predicate could be evaluated to symbol {@link S#True} and
   *         <code>false</code> in all other cases
   */
  public final boolean evalTrue(final IExpr head, final IExpr arg) {
    return evalTrue(F.unaryAST1(head, arg));
  }

  /**
   * Test if the predicate <code>head(arg1, arg2)</code> can be evaluated to {@link S#True}. If a
   * {@link MathException} occurs during evaluation, return <code>false</code>.
   *
   * @param head the head of the binary predicate which should be evaluated
   * @param arg1 the first argument of the unary predicate which should be evaluated
   * @param arg2 the second argument of the unary predicate which should be evaluated
   * @return <code>true</code> if the predicate could be evaluated to symbol {@link S#True} and
   *         <code>false</code> in all other cases
   */
  public final boolean evalTrue(final IExpr head, final IExpr arg1, final IExpr arg2) {
    return evalTrue(F.binaryAST2(head, arg1, arg2));
  }

  /**
   * Store the current numeric mode and evaluate the expression <code>expr</code>. After evaluation
   * reset the numeric mode to the value stored before the evaluation starts. If evaluation is not
   * possible return the input object. If <code>expr</code> equals {@link F#NIL} the method returns
   * {@link F#NIL}
   *
   * @param expr the object which should be evaluated
   * @return the evaluated object
   */
  public final IExpr evaluate(final IExpr expr) {
    boolean numericMode = fNumericMode;
    try {
      return evalWithoutNumericReset(expr);
    } finally {
      // fNumericMode = numericMode;
      setNumericMode(numericMode);
    }
  }

  /**
   * Parse the given <code>expression String</code> into an IExpr and evaluate it.
   *
   * @param expression an expression in math formula notation
   * @return the evaluated expression
   * @throws org.matheclipse.parser.client.SyntaxError if a parsing error occurs
   */
  public final IExpr evaluate(String expression) throws SyntaxError {
    return evaluate(parse(expression));
  }

  /**
   * Parse the given <code>expression String</code> into an IExpr and evaluate it.
   *
   * @param expression an expression in math formula notation
   * @param explicitTimes if <code>true</code> require times operator &quot;*&quot;
   * @return the evaluated expression
   * @throws org.matheclipse.parser.client.SyntaxError if a parsing error occurs
   */
  public final IExpr evaluate(String expression, boolean explicitTimes) {
    return evaluate(parse(expression, explicitTimes));
  }

  /**
   * Evaluate an object and reset the numeric mode to the value before the evaluation step. If
   * evaluation is not possible or <code>expr</code> equals {@link F#NIL} return {@link F#NIL}.
   *
   * @param expr the object which should be evaluated
   * @return the evaluated object or {@link F#NIL} if no evaluation was possible
   */
  public final @AllowNIL IExpr evaluateNIL(final IExpr expr) {
    if (expr.isPresent()) {
      boolean numericMode = fNumericMode;
      try {
        return evalLoop(expr);
      } finally {
        // fNumericMode = numericMode;
        setNumericMode(numericMode);
      }
    }
    return F.NIL;
  }

  /**
   * Store the current numeric mode and evaluate the expression <code>expr</code>. After evaluation
   * reset the numeric mode to the value stored before the evaluation starts. If evaluation is not
   * possible return the input object.
   *
   * @param expr the object which should be evaluated
   * @return the evaluated object
   */
  public final IExpr evaluateNonNumeric(final IExpr expr) {
    boolean numericMode = fNumericMode;
    try {
      // fNumericMode = false;
      setNumericMode(false);
      return evalWithoutNumericReset(expr);
    } finally {
      // fNumericMode = numericMode;
      setNumericMode(numericMode);
    }
  }

  /**
   * @param expr
   * @deprecated use {@link #evaluateNIL(IExpr)}
   */
  @Deprecated
  public final IExpr evaluateNull(final IExpr expr) {
    return evaluateNIL(expr);
  }

  /**
   * Evaluates the "up rules" (i.e. rules defined with {@link S#UpSet} or {@link S#UpSetDelayed})
   * for the given abstract syntax tree (AST).
   * <p>
   * This method iterates through the elements of the provided AST and checks if any of them have
   * associated "up rules" that can be applied. If an element is a symbol, its "up rules" are
   * evaluated. If the element is not a pattern object and is present, the "up rules" of its
   * top-level head are evaluated. The first successful evaluation is returned.
   *
   * @param ast the abstract syntax tree (AST) to evaluate
   * @return the result of the first successfully applied "up rule" as an {@link IExpr}, or
   *         {@link F#NIL} if no rules were applied
   */
  /**
   * Has an argument before position <code>i</code> the same symbol for its up-values? The previous
   * argument is always compared (an orderless expression keeps equal heads together), all earlier
   * ones only in a short expression.
   */
  private static boolean upRulesTriedBefore(IAST ast, int i, ISymbol symbol) {
    final int from = i <= 8 ? 1 : i - 1;
    for (int j = from; j < i; j++) {
      IExpr y = ast.get(j);
      if (y == symbol || (!y.isSymbolOrPattern() && y.isPresent()
          && y.topHead() == symbol)) {
        return true;
      }
    }
    return false;
  }

  public @AllowNIL IExpr evalUpRules(IAST ast) {
    IExpr result = F.NIL;
    // if no UpSet/UpSetDelayed/TagSet was evaluated yet, no argument can carry an up-value, so the
    // probe over all arguments (and their topHead()) is skipped completely
    if (ast.head().isAST() && RulesData.isUpRulesDefined()) {
      // Subscript(f, a)[args]: the definitions of a notation belong to its variable
      ISymbol tag = org.matheclipse.core.builtin.PatternMatching.notationTag(ast);
      if (tag != null) {
        result = tag.evalUpRules(ast, this);
        if (result.isPresent()) {
          return result;
        }
      }
    }
    if (ast.size() > 1 && RulesData.isUpRulesDefined()) {
      IExpr x = ast.arg1();
      if (!(x instanceof IPatternObject) && x.isPresent()) {
        ISymbol head = x.isSymbol() ? (ISymbol) x : x.topHead();
        result = head.evalUpRules(ast, this);
        if (result.isPresent()) {
          return result;
        } else if ((result = evalNotationUpRules(head, ast)).isPresent()) {
          return result;
        } else {
          if (head instanceof BuiltInSymbol) {
            if (ast.hasFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS)) {
              // the other arguments are numbers and strings too: no up-values, and no pass over a
              // long list of them
              return F.NIL;
            }
            int requiredMask = UniformFlags.uniformMask((IBuiltInSymbol) head);
            if (requiredMask != UniformFlags.NONE && ast.isUniform(requiredMask)) {
              return F.NIL;
            }
          }
        }
      }
      for (int i = 2; i < ast.size(); i++) {
        x = ast.get(i);
        ISymbol symbol = null;
        if (x.isSymbol()) {
          symbol = (ISymbol) x;
        } else if (!(x instanceof IPatternObject) && x.isPresent()) {
          symbol = x.topHead();
        }
        if (symbol == null || upRulesTriedBefore(ast, i, symbol)) {
          // the up-values of a symbol are tried once per expression, not once per argument with it
          continue;
        }
        result = symbol.evalUpRules(ast, this);
        if (result.isPresent()) {
          return result;
        }
        result = evalNotationUpRules(symbol, ast);
        if (result.isPresent()) {
          return result;
        }
      }
    }
    return F.NIL;
  }

  /**
   * The up-values which this engine defined for the protected built-in <code>head</code>, see
   * {@link #notationRulesSymbol(ISymbol)}.
   */
  private @AllowNIL IExpr evalNotationUpRules(ISymbol head, IAST ast) {
    if (fNotationContext != null && head instanceof IBuiltInSymbol) {
      ISymbol rules = fNotationContext.get(head.getSymbolName());
      if (rules != null) {
        return rules.evalUpRules(ast, this);
      }
    }
    return F.NIL;
  }

  /**
   * The symbol which carries the up-values defined in this engine for the protected built-in
   * notation head <code>head</code>, like <code>PlusMinus /: k_?NumericQ*PlusMinus(v_, u_) :=
   * ...</code>. The built-in symbol is shared by all engines, so the rules are kept with a symbol
   * of the same name in a context of this engine.
   *
   * @param head a built-in notation head
   * @return the symbol which carries the rules
   */
  public ISymbol notationRulesSymbol(ISymbol head) {
    if (fNotationContext == null) {
      fNotationContext = fContextPath.getContext("Notation`");
    }
    return ContextPath.getSymbol(head.getSymbolName(), fNotationContext, false);
  }

  /**
   * Evaluate an object without resetting the numeric mode after the evaluation step. If evaluation
   * is not possible return the input object,
   *
   * @param expr the object which should be evaluated
   * @return the evaluated object
   */
  public final IExpr evalWithoutNumericReset(final IExpr expr) {
    return evalLoop(expr).orElse(expr);
  }

  public String get$Input() {
    if (f$Input == null) {
      f$Input = "";
    }
    return f$Input;
  }

  public String get$InputFileName() {
    if (f$InputFileName == null) {
      f$InputFileName = "";
    }
    return f$InputFileName;
  }

  /**
   * Get the last result (&quot;answer&quot;) expression of this evaluation engine.
   *
   * @return <code>null</code> if no answer is stored in the evaluation engine.
   */
  public IExpr getAnswer() {
    return fAnswer;
  }

  /**
   * Get the currently available assumptions if possible.
   *
   * @return <code>null</code> if no assumptions are available
   */
  public IAssumptions getAssumptions() {
    return fAssumptions;
  }

  /** The key of a result which was computed under assumptions. */
  private record AssumptionsKey(IAST ast, IExpr globalAssumptions, IAssumptions assumptions) {
  }

  /**
   * The key for the result of <code>ast</code> under the assumptions which are in force now:
   * <code>Simplify(Sqrt(x^2))</code> has another result inside of
   * <code>Assuming(x&gt;0, ...)</code>. A function which changes the assumptions while it computes
   * its result has to determine the key before, and to use it with
   * {@link #putCacheForKey(Object, IExpr)}.
   */
  public Object cacheKey(IAST ast) {
    final IExpr globalAssumptions = getDollarValue((IBuiltInSymbol) S.$Assumptions);
    if (fAssumptions == null && !globalAssumptions.isAST()) {
      return ast;
    }
    return new AssumptionsKey(ast, globalAssumptions, fAssumptions);
  }

  /**
   * Returns the value associated with the key {@link #cacheKey(IAST)} in the
   * {@link EvalEngine#globalASTCache}, or null if there is no cached value.
   */
  public IExpr getCacheForKey(Object cacheKey) {
    if (sBuiltinOptions && hasOwnOptions()) {
      // the cached values belong to the default options of the functions
      return null;
    }
    return globalASTCache.getIfPresent(cacheKey);
  }

  /** Associates value with the key {@link #cacheKey(IAST)}. */
  public void putCacheForKey(Object cacheKey, IExpr value) {
    if (sBuiltinOptions && hasOwnOptions()) {
      return;
    }
    globalASTCache.put(cacheKey, value);
  }

  /**
   * Returns the value associated with key and the assumptions in force in the
   * {@link EvalEngine#globalASTCache}, or null if there is no cached value for key.
   * 
   * @param key
   */
  public IExpr getCache(IAST key) {
    return getCacheForKey(cacheKey(key));
  }

  public int getConstantCounter() {
    return fConstantCounter;
  }

  /**
   * Increment the reentrancy depth counter for the symbolic optimizers
   * ({@code Minimize}/{@code Maximize}) and return the new depth. Callers (like {@code Solve},
   * {@code Reduce}, {@code FindInstance}) that delegate to the optimizers should guard the call so
   * they don't re-enter while an optimizer is already running on the stack.
   *
   * @return the new (incremented) optimizer reentrancy depth
   */
  public int incOptimizeExpressionDepth() {
    return ++fOptimizeExpressionDepth;
  }

  /**
   * Decrement the reentrancy depth counter for the symbolic optimizers
   * ({@code Minimize}/{@code Maximize}).
   *
   * @return the new (decremented) optimizer reentrancy depth
   */
  public int decOptimizeExpressionDepth() {
    return --fOptimizeExpressionDepth;
  }

  /**
   * Get the current reentrancy depth of the symbolic optimizers
   * ({@code Minimize}/{@code Maximize}).
   *
   * @return the current optimizer reentrancy depth (<code>0</code> if no optimizer is running)
   */
  public int getOptimizeExpressionDepth() {
    return fOptimizeExpressionDepth;
  }

  /**
   * Increment the reentrancy depth counter of {@code Simplify}/{@code FullSimplify} and return the
   * new depth. Builtins that {@code Simplify} calls as a rewrite candidate — {@code Apart},
   * {@code PossibleZeroQ} — simplify their argument again internally; they use this counter to skip
   * that work while the simplifier is already running on the stack, where the surrounding pipeline
   * covers it anyway.
   *
   * @return the new (incremented) simplifier reentrancy depth
   */
  public int incSimplifyDepth() {
    return ++fSimplifyDepth;
  }

  /**
   * Decrement the reentrancy depth counter of {@code Simplify}/{@code FullSimplify}.
   *
   * @return the new (decremented) simplifier reentrancy depth
   */
  public int decSimplifyDepth() {
    return --fSimplifyDepth;
  }

  /**
   * Get the current reentrancy depth of {@code Simplify}/{@code FullSimplify}.
   *
   * @return the current simplifier reentrancy depth (<code>0</code> if no simplifier is running)
   */
  public int getSimplifyDepth() {
    return fSimplifyDepth;
  }

  public final Context getContext() {
    return fContextPath.currentContext();
  }

  public ContextPath getContextPath() {
    return fContextPath;
  }

  /**
   * Replace the context with the same name as <code>context</code> in this engine's context path,
   * for example by a deserialized context. A context whose name is not in the path is left out.
   *
   * @param context the new context
   * @return <code>false</code> if the context path has no context with this name
   */
  public boolean replaceContext(Context context) {
    return fContextPath.replaceContext(context);
  }

  /**
   * Return the assigned value for a '$...' {@link IBuiltInSymbol}.
   * 
   * @param dollarSymbol
   * @return {@link F#NIL} if no value is assigned.
   */
  /**
   * The options this engine gave to the built-in <code>symbol</code>. The calls a library function
   * like <code>Solve</code> makes of other functions use the default options.
   *
   * @return <code>null</code> if <code>SetOptions</code> wasn't used for the symbol, or if a library
   *         function calls it
   */
  public IAST getBuiltinOptions(ISymbol symbol) {
    return (fLibraryFunction == null || fLibraryFunction == symbol)
        && !fUsedOptions.contains(symbol) ? builtinOptions().fOptions.get(symbol) : null;
  }

  /**
   * Whether the user stored options with <code>SetOptions</code> which may change a value, and no
   * library function is evaluated now.
   *
   * @see #evalLibraryAlgorithm(ISymbol, Supplier)
   */
  public boolean hasUserOptions() {
    return sBuiltinOptions && fLibraryFunction == null && builtinOptions().fChangesValues;
  }

  /**
   * Run an algorithm of the built-in <code>symbol</code>. The functions it calls use their default
   * options, and not the ones the user stored with <code>SetOptions</code>. For a function like
   * <code>Sum</code>, which also evaluates expressions of the user.
   */
  public @AllowNIL IExpr evalLibraryAlgorithm(ISymbol symbol, Supplier<IExpr> algorithm) {
    return hasUserOptions() ? evalAsLibraryFunction(symbol, algorithm) : algorithm.get();
  }

  /**
   * Evaluate a call of the built-in <code>symbol</code> into which its stored options are already
   * written: the calls it makes of itself have the default options, the other functions have the ones
   * of the user.
   */
  public @AllowNIL IExpr evalWithUsedOptions(ISymbol symbol, Supplier<IExpr> algorithm) {
    final Set<ISymbol> used = Collections.newSetFromMap(new IdentityHashMap<>());
    used.addAll(fUsedOptions);
    used.add(symbol);
    return evalWithUsedOptions(used, algorithm);
  }

  /**
   * Evaluate the terms of a sum or product, which are expressions of the user, with all stored
   * options.
   *
   * @see #evalWithUsedOptions(ISymbol, Supplier)
   */
  public @AllowNIL IExpr evalUserTerms(Supplier<IExpr> terms) {
    return fUsedOptions.isEmpty() ? terms.get()
        : evalWithUsedOptions(Collections.emptySet(), terms);
  }

  private @AllowNIL IExpr evalWithUsedOptions(Set<ISymbol> used, Supplier<IExpr> algorithm) {
    final Set<ISymbol> outer = fUsedOptions;
    fUsedOptions = used;
    engineStateChanged();
    try {
      return algorithm.get();
    } finally {
      fUsedOptions = outer;
      engineStateChanged();
    }
  }

  private @AllowNIL IExpr evalAsLibraryFunction(ISymbol symbol, Supplier<IExpr> algorithm) {
    final ISymbol outer = fLibraryFunction;
    fLibraryFunction = symbol;
    engineStateChanged();
    try {
      return algorithm.get();
    } finally {
      fLibraryFunction = outer;
      engineStateChanged();
    }
  }

  /**
   * Whether the options which hold now may differ from the default options: outside of the library
   * functions, and in one which has stored options itself.
   */
  private boolean hasOwnOptions() {
    return fLibraryFunction == null ? builtinOptions().fChangesValues
        : builtinOptions().fOptions.containsKey(fLibraryFunction);
  }

  /** Whether <code>SetOptions</code> was used for a built-in symbol in any engine. */
  public static boolean hasBuiltinOptions() {
    return sBuiltinOptions;
  }

  /** Drop the options given to the built-in <code>symbol</code> with <code>SetOptions</code>. */
  public void removeBuiltinOptions(ISymbol symbol) {
    if (builtinOptions().fOptions.remove(symbol) != null) {
      builtinOptions().update();
      builtinOptionsChanged();
    }
  }

  /**
   * Give the built-in <code>symbol</code> the options <code>options</code> in this engine.
   */
  public void setBuiltinOptions(ISymbol symbol, IAST options) {
    if (options.equals(OptionsPattern.defaultOptions(symbol))) {
      // the default options were restored
      removeBuiltinOptions(symbol);
      return;
    }
    builtinOptions().fOptions.put(symbol, options);
    builtinOptions().update();
    sBuiltinOptions = true;
    builtinOptionsChanged();
  }

  private void builtinOptionsChanged() {
    incEpoch(Config.SHARED_JVM ? fOwnEpochs : null);
  }

  public @AllowNIL IExpr getDollarValue(IBuiltInSymbol dollarSymbol) {
    if (fDollarSymbolMap != null) {
      IExpr expr = fDollarSymbolMap.get(dollarSymbol);
      return expr == null ? F.NIL : expr;
    }
    return F.NIL;
  }

  /**
   * Get the current error print stream. If no user error print stream is defined, the standard
   * error print stream {@link System#err} is returned.
   * 
   */
  public PrintStream getErrorPrintStream() {
    return fErrorPrintStream != null ? fErrorPrintStream : System.err;
  }

  public EvalHistory getEvalHistory() {
    return fEvalHistory;
  }

  /**
   * Return the counter, how often the experimental message was printed.
   *
   * @param symbol the experimental symbol
   * @return the counter for the experimental symbol
   */
  public int getExperimentalCounter(IBuiltInSymbol symbol) {
    Integer counter = experimentalSymbols.get(symbol);
    if (counter == null) {
      return 0;
    }
    return counter;
  }

  public int getIterationLimit() {
    if (Thread.currentThread().isInterrupted()) {
      throw TimeoutException.TIMED_OUT;
    }
    return fIterationLimit;
  }

  /**
   * Returns the level with which messages associated to this engine should be logged.
   *
   * <p>
   * Returns {@link Level#ERROR} unless this engine is in {@link #isQuietMode() quiet-mode}, then
   * {@link Level#DEBUG} is returned.
   *
   * @return the logger-level of this engine. ERROR by default and DEBUG if this engine is in
   *         quite-mode.
   */
  public Level getLogLevel() {
    return isQuietMode() ? Level.DEBUG : Level.ERROR;
  }

  public String getMessageShortcut() {
    return fMessageShortcut;
  }

  /**
   * When this engine's session started, in {@link System#nanoTime()} units.
   */
  public final long getSessionStartNanos() {
    if (fSessionStartNanos == 0L) {
      // a deserialized engine: its session starts now
      fSessionStartNanos = System.nanoTime();
    }
    return fSessionStartNanos;
  }

  /**
   * Get the list of modified variables
   *
   * @return <code>null</code> if the set is not defined
   */
  public Set<ISymbol> getModifiedVariables() {
    return fModifiedVariablesList;
  }

  /**
   * Test if arithmetic doesn't carry errors at the moment: inside a numeric function without
   * condition numbers, see {@link SignificanceArithmetic#opaquePrecision(ISymbol, IAST)}, or while
   * <code>N</code> evaluates an exact expression.
   */
  public boolean isSignificanceSuspended() {
    return fSignificanceSuspended > 0;
  }

  /**
   * Arithmetic doesn't carry errors until the matching {@link #resumeSignificance()}: the working
   * digits of <code>N</code> for an exact expression are not errors of the input.
   */
  public void suspendSignificance() {
    fSignificanceSuspended++;
  }

  /** Ends a {@link #suspendSignificance()}. */
  public void resumeSignificance() {
    fSignificanceSuspended--;
  }

  /**
   * The precision which <code>N(expr, p)</code> asked for while it evaluates, to which numbers of
   * a higher precision of their own are lowered.
   *
   * @return <code>0</code> outside of <code>N(expr, p)</code>
   */
  public long getRequestedPrecision() {
    return fRequestedPrecision;
  }

  /**
   * Set the precision which <code>N(expr, p)</code> asked for, see
   * {@link #getRequestedPrecision()}.
   *
   * @return the previous value
   */
  public long setRequestedPrecision(long precision) {
    final long old = fRequestedPrecision;
    fRequestedPrecision = precision;
    return old;
  }

  public long getNumericPrecision() {
    if (fApfloatHelper != null) {
      return fApfloatHelper.precision();
    }
    return ParserConfig.MACHINE_PRECISION - 1;
  }

  /**
   * Returns the object associated with key in the {@link EvalEngine#globalObjectCache}, or null if
   * there is no cached value for key.
   * 
   * @param key
   */
  public Object getObjectCache(IExpr key) {
    return globalObjectCache.getIfPresent(key);
  }

  /**
   * The result of {@link #getOptions} after the message for an unknown option was printed. It is
   * only compared by identity and holds no expression: a static initializer of this class must not
   * use {@link F}, whose own initializer waits for this class.
   */
  private static final OptionsResult UNKNOWN_OPTION_RESULT = new OptionsResult(null, 0, null);

  private OptionsResult getOptions(IFunctionEvaluator optionEvaluator, OptionsResult opres,
      IAST ast, @Nonnull int[] expected) {
    IBuiltInSymbol[] optionSymbols = optionEvaluator.getOptionSymbols();
    if (optionSymbols != null) {
      final IAST withoutIgnored = optionEvaluator.withoutIgnoredOptions(ast);
      if (withoutIgnored != ast) {
        ast = withoutIgnored;
        opres.result = ast;
      }
      opres.options = new IExpr[optionSymbols.length];
      int argSize = AbstractFunctionEvaluator.determineOptions(opres.options, ast, ast.argSize(),
          expected, optionSymbols, optionEvaluator.emptyOptionListPosition(),
          optionEvaluator.ruleOptionPosition(), this);
      if (argSize == AbstractFunctionEvaluator.UNKNOWN_OPTION) {
        return UNKNOWN_OPTION_RESULT;
      }
      if (expected != null && argSize <= expected[1] && argSize >= expected[0]) {
        opres.argSize = argSize;
        return opres;
      }
    }
    return null;
  }

  /**
   * Get the current output print stream. If no user output print stream is defined, the standard
   * output print stream {@link System#out} is returned.
   * 
   */
  public PrintStream getOutPrintStream() {
    return fOutPrintStream != null ? fOutPrintStream : System.out;
  }

  public int getOutputSizeLimit() {
    return fOutputSizeLimit;
  }

  public Random getRandom() {
    return fRandom;
  }

  /**
   * Replace the generator every random built-in draws from. <code>SeedRandom</code> uses this for
   * its <code>Method</code> option and <code>BlockRandom</code> for its copy of the generator;
   * everything else reads {@link #getRandom()} and so follows whatever was installed here.
   *
   * <p>
   * {@link #setSeed(long)}, and with it <code>SeedRandom</code>, reseeds this generator. A
   * generator that cannot be reseeded, such as
   * {@link java.util.concurrent.ThreadLocalRandom#current()} or <code>Random.from(g)</code> for a
   * <code>g</code> that is not a {@link Random}, is accepted: it is used until the first reseed,
   * which replaces it with a {@link Random} of that seed.
   *
   * @param random the generator
   */
  public void setRandom(Random random) {
    fRandom = java.util.Objects.requireNonNull(random, "random");
  }

  /**
   * Get the reap list object associated to the most enclosing <code>Reap()</code> statement. The
   * even indices in <code>java.util.List</code> contain the tag defined in <code>Sow()</code>. If
   * no tag is defined in <code>Sow()</code> tag <code>F.None</code> is used. The odd indices in
   * <code>java.util.List</code> contain the associated reap list for the tag.
   *
   * @return the reapList
   */
  public java.util.List<IExpr> getReapList() {
    return fReapList;
  }

  public int getRecursionCounter() {
    if (Thread.currentThread().isInterrupted()) {
      throw TimeoutException.TIMED_OUT;
    }
    return fRecursionCounter;
  }

  /**
   * Remember the <code>$RecursionLimit</code> where <code>soe</code> happened: the innermost
   * evaluation it goes through is the first to see it, and sees the limit of the
   * <code>Block</code> it runs in.
   */
  private void recordStackOverflow(StackOverflowError soe) {
    if (fStackOverflow != soe) {
      fStackOverflow = soe;
      fStackOverflowRecursionLimit = fRecursionLimit;
    }
  }

  /** The number of open evaluations, for {@link #afterStackOverflow}. */
  public int getEvaluationStackSize() {
    return fStack.size();
  }

  /**
   * Report a Java stack overflow in the evaluation of <code>expr</code> like an exceeded
   * <code>$RecursionLimit</code>, and take the engine back to the depth it had before the
   * evaluation: the cleanup of the innermost evaluations can itself have run out of stack.
   *
   * @param recursionCounter the value of {@link #getRecursionCounter()} before the evaluation
   * @param stackSize the value of {@link #getEvaluationStackSize()} before the evaluation
   * @return <code>Hold(expr)</code>
   */
  public IExpr afterStackOverflow(StackOverflowError soe, IExpr expr, int recursionCounter,
      int stackSize) {
    fRecursionCounter = recursionCounter;
    while (fStack.size() > stackSize) {
      fStack.pop();
    }
    final int limit = soe == fStackOverflow ? fStackOverflowRecursionLimit : fRecursionLimit;
    fStackOverflow = null;
    // Recursion depth of `1` exceeded during evaluation of `2`.
    Errors.printMessage(S.$RecursionLimit, "reclim2",
        F.list(limit <= 0 ? F.CInfinity : F.ZZ(limit), expr), this);
    return F.Hold(expr);
  }

  /**
   * The digits beyond the requested precision which <code>N</code> may add when an evaluation loses
   * digits: the value of <code>$MaxExtraPrecision</code>, {@link Config#MAX_EXTRA_PRECISION} if it
   * has none. <code>Infinity</code> is bounded by {@link Config#MAX_PRECISION_APFLOAT}, so that a
   * value which is zero ends the search, and a number by {@link Config#MAX_EXTRA_PRECISION_LIMIT}.
   */
  public static long maxExtraPrecision() {
    final IExpr value = maxExtraPrecisionValue();
    if (value.isPresent()) {
      if (value.isInfinity()) {
        return Config.MAX_PRECISION_APFLOAT;
      }
      if (value.isReal() && !value.isNegative()) {
        return Math.min((long) ((IReal) value).floorFraction().toLongDefault(Long.MAX_VALUE / 4),
            Math.max(Config.MAX_EXTRA_PRECISION_LIMIT, Config.MAX_PRECISION_APFLOAT));
      }
    }
    return Config.MAX_EXTRA_PRECISION;
  }

  /**
   * The decimal precision of an arbitrary-precision arithmetic result within the bounds
   * <code>$MinPrecision</code> and <code>$MaxPrecision</code> of this engine: <code>0</code> and
   * <code>Infinity</code> if they have no value.
   *
   * @param precision the precision of the result by significance arithmetic
   */
  public double boundedPrecision(double precision) {
    if (fDollarSymbolMap == null) {
      return precision;
    }
    final IExpr min = fDollarSymbolMap.get(S.$MinPrecision);
    if (min != null) {
      final double lower = precisionBound(S.$MinPrecision, min);
      if (precision < lower) {
        precision = lower;
      }
    }
    final IExpr max = fDollarSymbolMap.get(S.$MaxPrecision);
    if (max != null) {
      final double upper = precisionBound(S.$MaxPrecision, max);
      if (precision > upper) {
        precision = upper;
      }
    }
    return precision;
  }

  /**
   * The value of <code>$MinPrecision</code> (<code>lower == true</code>) or
   * <code>$MaxPrecision</code> in this engine, or {@link F#NIL} if it has none or it is no
   * non-negative number or <code>Infinity</code>.
   */
  public @AllowNIL IExpr precisionBoundValue(boolean lower) {
    if (fDollarSymbolMap == null) {
      return F.NIL;
    }
    final IBuiltInSymbol symbol = lower ? S.$MinPrecision : S.$MaxPrecision;
    final IExpr value = fDollarSymbolMap.get(symbol);
    if (value == null || Double.isNaN(precisionBound(symbol, value))) {
      return F.NIL;
    }
    return fDollarSymbolMap.get(symbol);
  }

  /**
   * A bound of the precision: <code>NaN</code> if it is no non-negative number. A bound which is
   * not yet a number, like <code>MachinePrecision</code>, is evaluated once and kept in its
   * evaluated form for the rest of the <code>Block</code> which set it.
   */
  private double precisionBound(IBuiltInSymbol symbol, IExpr value) {
    if (!value.isReal() && !value.isInfinity()) {
      value = evaluate(value);
      if (value.isReal() || value.isInfinity()) {
        fDollarSymbolMap.put(symbol, value);
      }
    }
    if (value.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    if (value.isReal() && !value.isNegative()) {
      return ((IReal) value).doubleValue();
    }
    return Double.NaN;
  }

  /** The first argument of the <code>meprec</code> message: <code>$MaxExtraPrecision = 50.</code> */
  public static IExpr maxExtraPrecisionText() {
    final IExpr value = maxExtraPrecisionValue();
    final String text =
        value.isPresent() ? value.toString() : Long.toString(Config.MAX_EXTRA_PRECISION);
    return F.stringx("$MaxExtraPrecision = " + text + ".");
  }

  /**
   * The value of <code>$MaxExtraPrecision</code>, evaluated if it was assigned with
   * <code>:=</code>, or {@link F#NIL} if it has none.
   */
  private static @AllowNIL IExpr maxExtraPrecisionValue() {
    final IExpr value = S.$MaxExtraPrecision.assignedValue();
    if (value == null || value.isNIL()) {
      return F.NIL;
    }
    return value.isReal() || value.isInfinity() ? value : get().evaluate(value);
  }

  /**
   * Get the maximum recursion depth for this evaluation engine.
   * 
   * @return the maximum recursion depth
   */
  public int getRecursionLimit() {
    if (Thread.currentThread().isInterrupted()) {
      throw TimeoutException.TIMED_OUT;
    }
    return fRecursionLimit;
  }

  /**
   * The remaining time in seconds for function <code>TimeRemaining</code>.
   *
   * @return <code>-1.0</code> for Infinity. The remaining time in seconds otherwise.
   */
  public double getRemainingSeconds() {
    long timeConstrained = fTimeConstrainedMillis;
    if (timeConstrained < 0) {
      return -1.0;
    }
    long timeRemaining = (timeConstrained - deadlineClockMillis());
    if (timeRemaining < 0) {
      timeRemaining = 0;
    }
    return (timeRemaining) / 1000.0;
  }

  public IExpr getRemember(Object key) {
    return rememberMap.get(key);
  }



  public long getSeed() {
    return fRandomSeed;
  }

  /**
   * Get the session ID for this evaluation engine. The session ID is a unique identifier for this
   * evaluation engine instance, which can be used for logging, debugging, or tracking purposes,
   * especially in a servlet environment.
   * 
   * @return the session ID
   */
  public String getSessionID() {
    return fSessionID;
  }

  /**
   * Get significant figures for output floating point numbers
   *
   * @return the significant figures for output floating point numbers
   */
  public int getSignificantFigures() {
    return fSignificantFigures;
  }

  /**
   * Get the current stack of expression evaluation.
   *
   * @return the current stack of expression evaluation
   */
  public Deque<IExpr> getStack() {
    return fStack;
  }

  /**
   * Return the expression at number <code>frame</code> on the caller stack.
   * 
   * @param frame the frame number on the stack
   * @return the expression at number <code>frame</code> on the caller stack or {@link F#NIL} if no
   *         such frame exists.
   */
  public @AllowNIL IExpr getStackFrame(int frame) {
    Deque<IExpr> stack = getStack();
    Iterator<IExpr> iterator = stack.iterator();
    while (iterator.hasNext()) {
      IExpr temp = iterator.next();
      if (frame-- == 0) {
        return temp;
      }
    }
    return F.NIL;
  }

  /**
   * Get the defined step listener or <code>null</code> if no listener is assigned.
   *
   * @return <code>null</code> if no step listener is assigned.
   */
  public IEvalStepListener getStepListener() {
    return fTraceStack;
  }

  public long getTimeConstrainedMillis() {
    return fTimeConstrainedMillis;
  }

  /**
   * Increment the counter for the constant {@link S#C} expressions. {@link F#C(int)} - represents
   * the `n`-th constant in a solution for an equation.
   * 
   * @return the incremented counter for the constant {@link S#C} expressions
   */
  public int incConstantCounter() {
    return fConstantCounter++;
  }

  /**
   * Increment the counter, how often the experimental message was printed.
   *
   * @param symbol
   */
  public void incExperimentalCounter(IBuiltInSymbol symbol) {
    Integer counter = experimentalSymbols.get(symbol);
    if (counter == null) {
      experimentalSymbols.put(symbol, 1);
      return;
    }
    experimentalSymbols.put(symbol, ++counter);
  }

  /**
   * Increment the recursion counter by <code>1</code> and return the result.
   *
   * @return the incremented recursion counter
   */
  public int incRecursionCounter() {
    return ++fRecursionCounter;
  }

  /** Initialize this <code>EvalEngine</code> */
  public final void init() {
    initInstance();
    fAnswer = null;
    fSuppressedOutputInput = null;
    fSuppressedOutput = null;
    fAssumptions = null;
    fOutputSizeLimit = Config.SHORTEN_STRING_LENGTH;
    fEvalLHSMode = false;
    fEvalRHSMode = false;
    fDisabledTrigRules = false;
    fOnOffMode = false;
    fOnOffUnique = false;
    fOnOffUniqueMap = null;
    fOnOffMap = null;
    fDollarSymbolMap = null;
    fContextPathStack = new ArrayDeque<ContextPath>();
    fContextPath = ContextPath.initialContext();
    fOwnEpochs = fContextPath.getGlobalContext().getEpochs();
    fForeignSymbols = false;
    // what was evaluated before may contain symbols of the old context
    engineStateChanged();
    fBuiltinOptions = new StoredOptions();
    fSessionObjects = new java.util.concurrent.ConcurrentHashMap<Class<?>, Object>(4);
    f$Input = "";
    f$InputFileName = "";
    globalASTCache.invalidateAll();
    fRememberedResults.invalidateAll();
    // doublePrecisionCache.invalidateAll();
    globalObjectCache.invalidateAll();
    rememberMap = new IdentityHashMap<Object, IExpr>();
    onceMap = null;
  }

  private void initInstance() {
    stackBegin();
    // fNumericPrecision = 15;
    fApfloatHelper = null;
    fInputPrecision = 0;
    fInputNumberPrecision = 0;
    fInputMachineNCalls = null;
    // fApfloatHelperDouble = null;
    fConstantCounter = 1;
    fSignificantFigures = 6;
    setNumericMode(false);
    fEvalLHSMode = false;
    fEvalRHSMode = false;
    fDisabledTrigRules = false;
    fRecursionCounter = 0;
    fTogetherMode = false;
    fExpandCoefficientsMode = false;
    fNoSimplifyMode = false;
    fTraceMode = false;
    fTraceStack = null;
    // fCopiedEngine = null;
    fModifiedVariablesList = null;
    fMessageShortcut = null;
    machineUnderflow().newCalculation();
    rubiASTCache = null;
    fOptionsStack = new OptionsStack();
    globalASTCache = CacheBuilder.newBuilder().maximumSize(500).build();
    fRememberedResults = CacheBuilder.newBuilder().concurrencyLevel(1).maximumSize(1000).build();
    doublePrecisionCache = CacheBuilder.newBuilder().maximumSize(500).build();
    globalObjectCache = CacheBuilder.newBuilder().maximumSize(500).build();
  }

  /**
   * Check if the engine is in arbitrary precision mode and that <code>ApfloatNum</code> number type
   * should be used instead of the <code>Num</code> type and the <code>ApcomplexNum</code> number
   * type should be used instead of the <code>ComplexNum</code> type for numeric evaluations.
   *
   * @return <code>true</code> if the required precision is greater than <code>
   *     EvalEngine.DOUBLE_PRECISION</code>
   * @see ApfloatNum
   * @see ApcomplexNum
   * @see #isDoubleMode()
   */
  public final boolean isArbitraryMode() {
    return getNumericPrecision() > ParserConfig.MACHINE_PRECISION;
  }

  public boolean isDisabledTrigRules() {
    return fDisabledTrigRules;
  }

  /**
   * @return <code>true</code> if the EvalEngine runs in numeric mode and Java <code>double</code>
   *         numbers should be used for evaluating numeric functions.
   * @see #isArbitraryMode()
   */
  public final boolean isDoubleMode() {
    return fNumericMode && !isArbitraryMode();
  }

  /**
   * The engine evaluates the left-hand-side of a {@link S#Set}, {@link S#SetDelayed},
   * {@link S#TagSet}, {@link S#TagSetDelayed}, {@link S#UpSet}, {@link S#UpSetDelayed} expression.
   *
   * @return <code>true</code> if the engine evaluates the left-hand-side of a rule expression.
   */
  public final boolean isEvalLHSMode() {
    return fEvalLHSMode;
  }

  /**
   * The engine evaluates the right-hand-side of a {@link S#Set}, {@link S#SetDelayed},
   * {@link S#TagSet}, {@link S#TagSetDelayed}, {@link S#UpSet}, {@link S#UpSetDelayed} expression.
   * 
   * @return <code>true</code> if the engine evaluates the right-hand-side of a rule expression.
   */
  public final boolean isEvalRHSMode() {
    return fEvalRHSMode;
  }

  /**
   * Check if the file system access is enabled. In sandbox mode {@link Config#FILESYSTEM_ENABLED}
   * is set to <code>false</code> the file system access is disabled.
   * 
   * @return <code>true</code> if the file system access is enabled, <code>false</code> otherwise.
   */
  public final boolean isFileSystemEnabled() {
    return fFileSystemEnabled;
  }

  /**
   * If <code>true</code> the engine does no simplification of &quot;negative {@link S#Plus}
   * expressions&quot; inside {@link S#Times} expressions in common subexpression determining.
   * 
   */
  public final boolean isNoSimplifyMode() {
    return fNoSimplifyMode;
  }

  /**
   * Test if the arguments of this <code>ast</code> should be evaluated numerically in numeric mode.
   * 
   * @param ast
   * @return
   */
  private boolean isNumericArg(final IAST ast) {
    int id = ast.headID();
    if (id >= 0) {
      return Arrays.binarySearch(F.SORTED_NUMERIC_ARGS_IDS, id) >= 0;
    }
    return false;
  }

  /** @return <code>true</code> if the EvalEngine runs in numeric mode. */
  public final boolean isNumericMode() {
    return fNumericMode;
  }

  /**
   * Check if the <code>On()</code> has enabled the interactive trace
   *
   */
  public final boolean isOnOffMode() {
    return fOnOffMode;
  }

  /**
   * Check if the appending of expressions to the history list for the <code>Out[]</code> function
   * is enabled. If enabled, the special variable <code>$ans</code> returns the result from the last
   * evaluation done with this evaluation engine.
   *
   * @return <code>true</code> if the appending of expressions to the history list for the
   *         <code>Out[]</code> function is disabled, <code>false</code> otherwise.
   */
  public final boolean isOutListDisabled() {
    return fOutListDisabled;
  }

  /**
   * Called by a <code>CompoundExpression</code> whose last argument is <code>Null</code> with the
   * value of the argument before that <code>Null</code>. Only the outermost evaluation counts: if
   * it is a <code>CompoundExpression</code> ending with <code>Null</code> (an input ending with
   * <code>;</code>), the value is remembered, and {@link #addInOut(IExpr, IExpr)} stores it as the
   * output of that input. Compound statements inside definitions and scoping constructs are not
   * remembered.
   *
   * @param value the value of the argument before the trailing <code>Null</code>
   */
  public final void setSuppressedOutput(IExpr value) {
    if (!fOutListDisabled && fStack.size() == 1) {
      // the evaluation frame of the input itself; its expression is the input as it was given,
      // even if the evaluation of held arguments has rewritten the CompoundExpression since
      final IExpr input = fStack.peekLast();
      if (input.head() == S.CompoundExpression && input.argSize() > 1
          && ((IAST) input).last() == S.Null) {
        fSuppressedOutputInput = input;
        fSuppressedOutput = value;
      }
    }
  }

  /**
   * Checks if the evaluation engine is running in package mode. Package mode determines whether the
   * engine operates with specific configurations suitable for package-level operations. Before a
   * package was loaded with {@link S#Get} the package mode was set to <code>true</code>.
   * 
   * @return {@code true} if the engine is in package mode, {@code false} otherwise
   */
  public final boolean isPackageMode() {
    return fPackageMode;
  }

  /**
   * If <code>true</code> the engine evaluates in &quot;quiet&quot; mode (i.e. no warning messages
   * are shown in the evaluation).
   *
   */
  public final boolean isQuietMode() {
    return fQuietMode;
  }

  /**
   * The {@link S#InverseFunctions} mode of the solver which is currently running: use symbolic
   * inverse functions and warn about the branches which may be lost by a multivalued inverse.
   */
  public static final int INVERSE_FUNCTIONS_AUTOMATIC = 0;

  /** Use symbolic inverse functions without warning about them. */
  public static final int INVERSE_FUNCTIONS_TRUE = 1;

  /** Never use symbolic inverse functions. */
  public static final int INVERSE_FUNCTIONS_FALSE = 2;

  /**
   * The {@link S#InverseFunctions} mode of the solver which is currently running. It is a property
   * of the running call rather than of one expression, and the sites which apply an inverse
   * function sit several layers below the solver which was given the option, so it travels with the
   * engine like the assumptions and the quiet mode do.
   */
  private int fInverseFunctions = INVERSE_FUNCTIONS_AUTOMATIC;

  /**
   * Test if a symbolic inverse function may be applied, i.e. if {@link S#InverseFunctions} isn't
   * set to {@link S#False}.
   */
  public final boolean isUseInverseFunctions() {
    return fInverseFunctions != INVERSE_FUNCTIONS_FALSE;
  }

  /**
   * Test if applying a symbolic inverse function should warn that values may be lost for a
   * multivalued inverse, i.e. if {@link S#InverseFunctions} is set to {@link S#Automatic}.
   */
  public final boolean isWarnInverseFunctions() {
    return fInverseFunctions == INVERSE_FUNCTIONS_AUTOMATIC;
  }

  /**
   * Set the {@link S#InverseFunctions} mode for the dynamic extent of a solver call.
   *
   * @param inverseFunctions one of {@link #INVERSE_FUNCTIONS_AUTOMATIC},
   *        {@link #INVERSE_FUNCTIONS_TRUE} or {@link #INVERSE_FUNCTIONS_FALSE}
   * @return the previous mode, to be restored by the caller
   */
  public int setInverseFunctions(int inverseFunctions) {
    int oldValue = fInverseFunctions;
    this.fInverseFunctions = inverseFunctions;
    return oldValue;
  }

  /**
   * If <code>true</code> this engine doesn't distinguish between lower and upper case identifiers,
   * with the exception of identifiers with length 1.
   *
   * @return the fRelaxedSyntax
   */
  public final boolean isRelaxedSyntax() {
    return fRelaxedSyntax;
  }

  /**
   * The engine is in &quot;symbolic evaluation mode&quot;, no assumptions are set and the head
   * contains no &quot;HOLD....&quot; attribute.
   *
   * @param headAttributes the attributes of the built-in header function which should be evaluated
   * @return <code>true</code> if the engine is in symbolic mode evaluation
   */
  public final boolean isSymbolicMode(final int headAttributes) {
    return !fNumericMode && fAssumptions == null
        && (!Attribute.HOLDALLCOMPLETE.isAnySetIn(headAttributes));
  }

  /**
   * Basic arithmetic operations (especially in linear algebra functions) like for example
   * {@link IExpr#plus(IExpr)} and {@link IExpr#times(IExpr)} are tried to be simplified with a
   * wrapped {@link S#Together} command during the evaluation of the multiplication, especially in
   * linear algebra functions.
   *
   * @return <code>true</code> if the basic arithmetic operations are tried to be simplified with a
   *         wrapped {@link S#Together} command during the evaluation of the multiplication,
   *         <code>false</code> otherwise.
   * @see #setTogetherMode(boolean)
   */
  public final boolean isTogetherMode() {
    return fTogetherMode;
  }

  /**
   * If this mode is set, {@link IExpr#multiply(IExpr)} distributes a product over a {@link S#Plus}
   * argument instead of only evaluating it.
   *
   * @return <code>true</code> if products are distributed over sums in
   *         {@link IExpr#multiply(IExpr)}, <code>false</code> otherwise.
   * @see #setExpandCoefficientsMode(boolean)
   */
  public final boolean isExpandCoefficientsMode() {
    return fExpandCoefficientsMode;
  }

  /**
   * Distribute a product over a {@link S#Plus} argument in {@link IExpr#multiply(IExpr)}, the
   * arithmetic JAS uses for polynomial coefficients. Without it a coefficient built by a chain of
   * pseudo-remainder steps keeps every intermediate product unexpanded and grows without bound.
   *
   * <p>
   * Unlike {@link #setTogetherMode(boolean)} this does <b>not</b> bump
   * {@link DefinitionEpochs}: the mode does not change what a given expression evaluates to,
   * only which expression {@link IExpr#multiply(IExpr)} builds, so no cached evaluation result can
   * become stale. Callers must restore the previous value in a <code>finally</code> block.
   *
   * @param expandCoefficientsMode
   * @see #isExpandCoefficientsMode()
   */
  public void setExpandCoefficientsMode(boolean expandCoefficientsMode) {
    fExpandCoefficientsMode = expandCoefficientsMode;
  }

  /**
   * If the trace mode is set the system writes an evaluation trace list or if additionally the
   * <i>stop after evaluation mode</i> is set returns the first evaluated result.
   *
   * @return <code>true</code> if the trace mode is enabled, <code>false</code> otherwise.
   */
  public final boolean isTraceMode() {
    return fTraceMode;
  }

  /**
   * Is a step of this level worth recording? A site which announces a step below the level the
   * installed listener asks for must not even build the expressions the step is made of.
   *
   * @param level see {@link StepLevel}
   * @return <code>true</code> if a listener is installed which wants steps of this level
   * @see #addTraceStep(int, IExpr, IExpr, IAST)
   */
  public final boolean isTraceLevel(int level) {
    return ToggleFeature.SHOW_STEPS //
        && fTraceMode //
        && fTraceStack != null //
        && level <= fTraceStack.stepLevel();
  }

  /**
   * Should the pattern matcher announce every rewrite rule it applies as a step? Asked by
   * {@link org.matheclipse.core.patternmatching.PatternMatcherAndEvaluator} and
   * {@link org.matheclipse.core.patternmatching.RulesData} before they wrap a rule application in
   * trace calls.
   *
   * @see IEvalStepListener#traceRewriteRules()
   */
  public final boolean isTraceRewriteRules() {
    return ToggleFeature.SHOW_STEPS //
        && fTraceMode //
        && fTraceStack != null //
        && fTraceStack.traceRewriteRules();
  }

  /**
   * The numeric value of a function. A function which evaluates a formula with exact constants like
   * <code>Pi</code> gets machine numbers for them if the engine has the machine precision. If all
   * arguments have a precision of their own, such a value is calculated again with this precision.
   */
  private IExpr numericFunctionOfOwnPrecision(final IFunctionEvaluator evaluator, final IAST ast) {
    final IExpr result = evaluator.numericFunction(ast, this);
    if (!(result instanceof Num || result instanceof ComplexNum) || isArbitraryMode()
        || !ast.exists(x -> hasOwnPrecision(x))
        || ast.exists(x -> x instanceof Num || x instanceof ComplexNum)) {
      return result;
    }
    long precision = 0L;
    for (int i = 1; i < ast.size(); i++) {
      if (hasOwnPrecision(ast.get(i))) {
        precision = Math.max(precision, ownPrecision(ast.get(i)));
      }
    }
    final long oldPrecision = getNumericPrecision();
    setNumericPrecision(precision);
    try {
      final IExpr precise = evaluator.numericFunction(ast, this);
      return precise.isNumber() ? precise : result;
    } finally {
      setNumericPrecision(oldPrecision);
    }
  }

  /**
   * All arguments in <code>ast</code> must be finite inexact numbers.
   * 
   * @param symbol
   * @param ast
   * @return
   */
  private IExpr numericFunction(final IBuiltInSymbol symbol, final IAST ast) {
    final IFunctionEvaluator functionEvaluator = symbol.getEvaluator();
    final int[] range = functionEvaluator.expectedArgSize(ast);
    if (range != null && (ast.argSize() < range[0] || ast.argSize() > range[1])) {
      // the symbolic evaluation prints the message
      return F.NIL;
    }
    try {
      // a numeric function without condition numbers: the precision of its arguments
      final double opaquePrecision = SignificanceArithmetic.opaquePrecision(symbol, ast);
      IExpr result;
      if (Double.isNaN(opaquePrecision)) {
        result = numericFunctionOfOwnPrecision(functionEvaluator, ast);
      } else {
        fSignificanceSuspended++;
        try {
          result = numericFunctionOfOwnPrecision(functionEvaluator, ast);
        } finally {
          fSignificanceSuspended--;
        }
        result = SignificanceArithmetic.withPrecision(result, opaquePrecision);
      }
      if (result.isPresent() && isMachineOverflow(result) && hasFiniteMachineArguments(ast)) {
        // A machine precision result out of the double range is an arbitrary precision
        // number of machine precision, not Overflow() or Infinity
        IExpr promoted = promotedNumericFunction(functionEvaluator, ast);
        if (promoted.isPresent()) {
          return promoted;
        }
      }
      if (result.isPresent() && MachineFallback.isSuspect(result)) {
        // Indeterminate or an infinity, where the machine arithmetic may have failed and the
        // function has a value: Factorial(1000.0), ExpIntegralEi(1000.0)
        IExpr precise = MachineFallback.evaluate(symbol, ast, this);
        if (precise.isPresent()) {
          return precise;
        }
      }
      // the precision of the value from the precision of the arguments
      if (result.isNIL()) {
        // a pole within the error, a zero of a given accuracy without digits
        return ast.isAST1() && ast.arg1() instanceof ApfloatNum
            ? SignificanceArithmetic.unevaluatedAtSpecialPoint(symbol, ast)
            : result;
      }
      if (!ast.isPlusTimesPower()) {
        // a sum reports its cancelled digits itself: they would count twice, and N(x,p) would
        // calculate again with too many digits
        PrecisionLoss.smallValue(this, ast, result,
            shifted -> functionEvaluator.numericFunction((IAST) shifted, this));
      }
      return SignificanceArithmetic.conditioned(symbol, ast, result);
    } catch (ValidateException ve) {
      if (Config.SHOW_STACKTRACE) {
        ve.printStackTrace();
      }
      return Errors.printMessage(ast.topHead(), ve, this);
    } catch (FlowControlException e) {
      throw e;
    } catch (NumberFormatException nfe) {
      // this happens if org.apfloat.internal.LongApfloatImpl throws
      // java.lang.NumberFormatException "Infinity is not a valid number"
      IExpr precise = MachineFallback.evaluate(symbol, ast, this);
      if (precise.isPresent()) {
        return precise;
      }
      return Errors.printMessage(ast.topHead(), nfe, this);
    } catch (BackingStorageException | SymjaMathException ve) {
      IExpr precise = MachineFallback.evaluate(symbol, ast, this);
      if (precise.isPresent()) {
        return precise;
      }
      return Errors.printMessage(ast.topHead(), ve, this);
    } catch (org.apfloat.OverflowException oe) {
      // beyond the range of the exponent of an arbitrary precision number: Factorial(10^20)
      // Overflow occurred in computation.
      Errors.printMessage(ast.topHead(), "ovfl", F.CEmptyList, this);
      return F.Overflow();
    }
  }

  /** Whether <code>result</code> is an infinite machine number or <code>Overflow()</code>. */
  private static boolean isMachineOverflow(IExpr result) {
    if (result instanceof Num) {
      return Double.isInfinite(((Num) result).doubleValue());
    }
    if (result instanceof ComplexNum) {
      ComplexNum c = (ComplexNum) result;
      return Double.isInfinite(c.reDoubleValue()) || Double.isInfinite(c.imDoubleValue());
    }
    return result.isAST(S.Overflow, 1);
  }

  /**
   * Whether the arguments are finite machine numbers or exact numbers, with at least one machine
   * number.
   */
  private static boolean hasFiniteMachineArguments(IAST ast) {
    boolean machine = false;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isDoubleNumber()) {
        if (arg.isNonFiniteDoubleNumber()) {
          return false;
        }
        machine = true;
      } else if (!arg.isRational() && !(arg.isNumber() && arg.isExactNumber())) {
        return false;
      }
    }
    return machine;
  }

  /**
   * The precision of the value of a function of machine numbers beyond the double range: the 53
   * bits of the machine arguments, less the digits which the condition numbers of the function
   * take - <code>Exp(1000.0)</code> has the precision <code>15.95 - Log10(1000)</code>.
   *
   * @param ast the function of real exact and machine numbers
   * @param value the value of the function, which is not zero
   * @return <code>NaN</code> if the function has no condition numbers, or the precision isn't
   *         below the one of a machine number and above one digit
   */
  private static double conditionedMachinePrecision(IAST ast, Apfloat value) {
    if (value.signum() == 0 || !ast.topHead().isBuiltInSymbol()) {
      return Double.NaN;
    }
    final double machineDigits = ApfloatNum.bitsToDigits(ApfloatNum.MACHINE_BITS);
    IASTMutable tracked = ast.copy();
    for (int i = 1; i < tracked.size(); i++) {
      IExpr arg = tracked.get(i);
      if (arg instanceof Num) {
        final double d = ((Num) arg).doubleValue();
        if (d != 0.0) {
          tracked.set(i, ApfloatNum.valueOf(ApfloatNum.apfloatOf(d, ApfloatNum.MIN_STORED_DIGITS),
              machineDigits));
        }
      } else if (!arg.isRational()) {
        return Double.NaN;
      }
    }
    IExpr conditioned =
        SignificanceArithmetic.conditioned(ast.topHead(), tracked, ApfloatNum.valueOf(value));
    if (conditioned instanceof ApfloatNum && ((ApfloatNum) conditioned).isSignificanceTracked()) {
      final double digits = ((ApfloatNum) conditioned).precision10();
      if (digits >= 1.0 && digits < machineDigits) {
        return digits;
      }
    }
    return Double.NaN;
  }

  /**
   * Evaluate <code>ast</code> again with its machine numbers as arbitrary precision numbers, and
   * round the result to machine precision.
   *
   * @return {@link F#NIL} if that doesn't give a finite number either
   */
  private @AllowNIL IExpr promotedNumericFunction(IFunctionEvaluator functionEvaluator, IAST ast) {
    final long precision = ParserConfig.MACHINE_PRECISION;
    FixedPrecisionApfloatHelper oldHelper = fApfloatHelper;
    try {
      fApfloatHelper = new ApfloatFastHelper(precision + 1);
      engineStateChanged();
      IASTMutable promoted = ast.copy();
      for (int i = 1; i < promoted.size(); i++) {
        IExpr arg = promoted.get(i);
        if (arg instanceof Num) {
          promoted.set(i,
              ApfloatNum.valueOf(ApfloatNum.apfloatOf(((Num) arg).doubleValue(), precision + 1)));
        } else if (arg instanceof ComplexNum) {
          ComplexNum c = (ComplexNum) arg;
          promoted.set(i,
              ApcomplexNum
                  .valueOf(new org.apfloat.Apcomplex(
                      ApfloatNum.apfloatOf(c.reDoubleValue(), precision + 1),
                      ApfloatNum.apfloatOf(c.imDoubleValue(), precision + 1))));
        }
      }
      IExpr result = functionEvaluator.numericFunction(promoted, this);
      if (result instanceof ApfloatNum) {
        Apfloat value = ((ApfloatNum) result).apfloatValue();
        if (Math.abs(value.scale()) <= Integer.MAX_VALUE) {
          final double digits = conditionedMachinePrecision(ast, value);
          return Double.isNaN(digits) ? ApfloatNum.valueOf(value.precision(precision))
              : ApfloatNum.valueOf(value.precision(precision), digits);
        }
      } else if (result instanceof ApcomplexNum) {
        org.apfloat.Apcomplex value = ((ApcomplexNum) result).apcomplexValue();
        if (Math.abs(value.scale()) <= Integer.MAX_VALUE) {
          return ApcomplexNum.valueOf(ApfloatNumbers.precisionOfParts(value, precision));
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } finally {
      fApfloatHelper = oldHelper;
      engineStateChanged();
    }
    return F.NIL;
  }

  public Iterator<IdentityHashMap<ISymbol, IASTAppendable>> optionsStackIterator() {
    return fOptionsStack.iterator();
  }

  /**
   * Parse the given <code>expression String</code> into an IExpr without evaluation.
   *
   * @param expression an expression in math formula notation
   * @throws org.matheclipse.parser.client.SyntaxError if a parsing error occurs
   */
  public final IExpr parse(String expression) throws SyntaxError {
    return parse(expression, ParserConfig.EXPLICIT_TIMES_OPERATOR);
  }

  /**
   * Parse the given <code>expression String</code> into an IExpr without evaluation.
   *
   * @param expression an expression in math formula notation
   * @param explicitTimes if <code>true</code> require times operator &quot;*&quot;
   * @throws org.matheclipse.parser.client.SyntaxError if a parsing error occurs
   */
  public final IExpr parse(String expression, boolean explicitTimes) {
    final ExprParser parser = new ExprParser(this, ExprParserFactory.RELAXED_STYLE_FACTORY,
        fRelaxedSyntax, false, explicitTimes);
    return parser.parse(expression);
  }

  public IdentityHashMap<ISymbol, IASTAppendable> peekOptionsStack() {
    return fOptionsStack.peek();
  }

  public void popOptionsStack() {
    fOptionsStack.pop();
  }

  private @AllowNIL IExpr preevalForwardBackward(final IAST arg1, final IAST iteratorVariables) {
    // only the iterator variables are local, if they are given; all other symbols keep their
    // values, so that in Sum((g /. x -> k/n), {k, 0, n}) the value of g is substituted
    IAST moduleVariablesList =
        iteratorVariables != null ? iteratorVariables : new VariablesSet(0, arg1).getVarList();
    if (iteratorVariables == null) {
      // the replaced heads make inert calls whose value may be a list; Max and Min flatten list
      // arguments and give a single argument back, Max(f(k)) would become f(k) although f(k)
      // evaluates to a list: these heads are replaced too
      for (ISymbol listFlattening : new ISymbol[] {S.Max, S.Min}) {
        if (arg1.has(x -> x.head() == listFlattening, true)) {
          moduleVariablesList = moduleVariablesList.appendClone(listFlattening);
        }
      }
    }

    java.util.List<IExpr> reapList = getReapList();
    boolean quietMode = isQuietMode();
    try {
      setQuietMode(true);
      setReapList(null);
      final java.util.IdentityHashMap<IExpr, ISymbol> variablesMap =
          new IdentityHashMap<IExpr, ISymbol>();
      final java.util.IdentityHashMap<ISymbol, IExpr> dummyVariablesMap =
          new IdentityHashMap<ISymbol, IExpr>();
      final String varAppend = uniqueName("$");
      for (int i = 1; i < moduleVariablesList.size(); i++) {
        IExpr oldSymbol = moduleVariablesList.get(i);
        if (oldSymbol == S.Association) {
          // an association with a replaced head is a call Association(...), which evaluates to
          // the association again: the pre-evaluation would never end
          continue;
        }
        if (oldSymbol == S.List) {
          // a list has no side effects, and the parameter list of Function({p}, body) must stay a
          // list: with a replaced head the function binds nothing and gives its body unchanged
          continue;
        }
        ISymbol newSymbol = F.Dummy(oldSymbol.toString() + varAppend);
        variablesMap.put(oldSymbol, newSymbol);
        dummyVariablesMap.put(newSymbol, oldSymbol);
      }
      // forward substitution
      IExpr expr = arg1.replaceAll(variablesMap);
      if (expr.isPresent()) {
        IExpr temp = evaluate(expr);
        // backward substitution
        return F.subst(temp, dummyVariablesMap);
      }
    } finally {
      setQuietMode(quietMode);
      setReapList(reapList);
    }
    return F.NIL;
  }

  /**
   * Whether the scalar dummies of the symbols in <code>expr</code> may have changed its value: a
   * symbol or a function <code>f(x)</code> with a definition, whose value can be a list, together
   * with a list.
   *
   * @param expr the summand of a sum or the factor of a product
   * @param preevaluated <code>expr</code> evaluated with dummies for its symbols
   */
  private static boolean hidesListValue(IExpr expr, IExpr preevaluated) {
    if (expr.isFree(S.List, true) && preevaluated.isFree(S.List, true)) {
      return false;
    }
    return !expr.isFree(x -> x.isSymbol() && !x.isBuiltInSymbol()
        && (((ISymbol) x).hasAssignedSymbolValue() || ((ISymbol) x).getRulesData() != null), true);
  }

  /**
   * The first argument of <code>ast</code>, with the iterator variables of inner sums and tables
   * renamed if a symbolic iterator variable of <code>ast</code> may get into their scope: the call
   * <code>Function(m, Sum(g(k,m), {k,1,m}))[k]</code> gives <code>Sum(g(k,k), {k,1,k})</code>, which
   * has another value than the function called with the numbers of an outer iterator
   * <code>{k,1,2}</code>.
   *
   * @param ast a call with iterators from its second argument on
   */
  private static IExpr withoutCapture(IAST ast) {
    final IExpr summand = ast.arg1();
    if (!summand.isAST()) {
      return summand;
    }
    final java.util.Set<IExpr> variables = new java.util.HashSet<IExpr>();
    for (int i = 2; i < ast.size(); i++) {
      final IExpr spec = ast.get(i);
      variables.add(spec.isList() && spec.argSize() >= 1 ? spec.first() : spec);
    }
    final Predicate<IExpr> bindsIterator =
        x -> x.isAST() && Traversal.boundVariables((IAST) x).stream().anyMatch(variables::contains);
    final boolean isCaptured = summand.has(x -> x.isAST()
        && (x.head().isAST(S.Function) || x.isAST(S.With) || x.isAST(S.ReplaceAll)
            || x.isAST(S.ReplaceRepeated))
        && x.has(bindsIterator, true), true);
    return isCaptured
        ? org.matheclipse.core.eval.util.Iterator.renameIterators(summand, variables)
        : summand;
  }

  /**
   * Pre-evaluate each argument of the <code>ast</code> by first (forward-) substituting all
   * variables with dummy variables, evaluating the new expression and (backward-) substituting all
   * dummy variables with the original variables.
   *
   * @param ast the abstract syntax tree (AST) for which the pre-evaluation should be done
   * @param offset number of the argument, there the pre-evaluation should start
   */
  public IAST preevalForwardBackwardAST(final IAST ast, int offset) {
    return preevalForwardBackwardAST(ast, offset, false);
  }

  /**
   * Pre-evaluate each argument of the <code>held</code> call, see
   * {@link #preevalForwardBackwardAST(IAST, int)}.
   *
   * @param held the abstract syntax tree (AST) for which the pre-evaluation should be done
   * @param offset number of the argument, there the pre-evaluation should start
   * @param iteratorVariablesOnly if <code>true</code> only the variables of the iterators
   *        <code>ast.get(2), ast.get(3),...</code> are substituted with dummy variables, and the
   *        arguments are evaluated completely - the summand of a symbolic sum is evaluated with the
   *        values of the other symbols
   */
  public @AllowNIL IAST preevalForwardBackwardAST(final IAST held, int offset,
      boolean iteratorVariablesOnly) {
    // the value lists of the iterators first: whether they hold lists decides how the summand is
    // evaluated
    final IAST ast = org.matheclipse.core.eval.util.Iterator.withEvaluatedValueLists(held, this);
    if (org.matheclipse.core.eval.util.Iterator.hasListValues(ast)) {
      // a symbolic iterator variable stands for a scalar: {5,7}-h threads into {5-h,7-h}, which
      // is wrong for the values of {h, {{1,0}, {0,1}}}, so the terms are evaluated one by one
      return ast;
    }
    IASTMutable preevaled = F.NIL;
    IASTAppendable iteratorVariables = null;
    if (iteratorVariablesOnly) {
      iteratorVariables = org.matheclipse.core.eval.util.Iterator
          .iteratorVariables(ast, ast.size()).copyAppendable();
      for (int i = 2; i < ast.size(); i++) {
        IExpr spec = ast.get(i);
        if (spec.isList() && spec.argSize() >= 1) {
          spec = spec.first();
        }
        if (spec.isVariable() && !iteratorVariables.contains(spec)) {
          // the indefinite form Sum(f, k), or a list iterator {k, {k1, k2, ...}}
          iteratorVariables.append(spec);
        }
      }
    }
    for (int i = offset; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (i == 1) {
        arg = withoutCapture(ast);
      }
      if (arg.isAST()) {
        arg = preevalForwardBackward((IAST) arg, iteratorVariables);
        if (i == 1 && iteratorVariables == null && arg.isPresent()
            && hidesListValue(ast.arg1(), arg)) {
          // the dummy of a symbol or a function whose value is a list stands for a scalar: with
          // v={1,2} the sum v+{0,k} threads into {v,k+v}
          continue;
        }
        if (arg.isPresent() && i > 2 && arg.isList()
            && org.matheclipse.core.eval.util.Iterator.losesVariable(ast.get(i), arg,
                org.matheclipse.core.eval.util.Iterator.iteratorVariables(ast, i))) {
          // the bounds of an inner iterator depend on an outer variable in a way which the
          // symbolic evaluation dropped, e.g. {x, 0, If(IntegerQ(i), i, 0)} became {x, 0, 0}
          continue;
        }
        if (arg.isPresent()) {
          if (preevaled.isNIL()) {
            preevaled = ast.copy();
          }
          preevaled.set(i, arg);
        }
      }
    }
    return preevaled.orElse(ast);
  }

  /**
   * Print the trace enabled by the <code>On({head1, head2,...})</code> function.
   *
   * @param unevaledExpr the unevaluated expression
   * @param evaledExpr the evaluated expression
   */
  private void printOnOffTrace(IExpr unevaledExpr, IExpr evaledExpr) {
    boolean showExpr = true;
    if (fOnOffMap != null) {
      showExpr = fOnOffMap.containsKey(unevaledExpr.topHead());
    }
    if (showExpr) {
      if (fOnOffUniqueMap != null) {
        if (fOnOffUniqueMap.containsKey(unevaledExpr)) {
          return;
        } else {
          fOnOffUniqueMap.put(unevaledExpr, evaledExpr);
        }
      }
      PrintStream stream = getOutPrintStream();
      stream.println("  " + unevaledExpr.toString() + " --> " + evaledExpr.toString() + "\n");
    }
  }

  public OptionsStack pushOptionsStack() {
    fOptionsStack.push();
    return fOptionsStack;
  }

  /**
   * Associates value with key and the assumptions in force in the
   * {@link EvalEngine#globalASTCache}. If the cache previously contained a value associated with
   * key, the old value is replaced by value.
   * 
   * @param key
   * @param value
   */
  public void putCache(IAST key, IExpr value) {
    putCacheForKey(cacheKey(key), value);
  }

  /**
   * Associates value with key in the {@link EvalEngine#globalObjectCache}. If the cache previously
   * contained a value associated with key, the old value is replaced by value.
   * 
   * @param key
   * @param value
   */
  public void putObjectCache(IExpr key, Object value) {
    globalObjectCache.put(key, value);
  }

  public void putRememberMap(Object key, IExpr value) {
    rememberMap.put(key, value);
  }

  /**
   * The result <code>Once</code> already has for this expression, or <code>null</code> if it has
   * not evaluated it in this session yet.
   */
  public IExpr getOnce(IExpr key) {
    return onceMap == null ? null : onceMap.get(key);
  }

  /** Remember what <code>Once</code> worked out, so that it is not worked out again. */
  public void putOnce(IExpr key, IExpr value) {
    if (onceMap == null) {
      onceMap = new HashMap<IExpr, IExpr>();
    }
    onceMap.put(key, value);
  }

  /**
   * Reset the numeric mode flags and the recursion counter.
   *
   */
  private void reset() {
    initInstance();
    inputEvaluated();
    // a new top-level input starts without the messages of earlier inputs
    fLineMessages = null;
    fAbortProtectDepth = 0;
    fProtectedCheckAborts = 0;

    if (fOnOffMode && fOnOffUnique) {
      fOnOffUniqueMap = new HashMap<IExpr, IExpr>();
    }
  }

  /**
   * If <code>nHoldAttribute</code> ( {@link ISymbol#NHOLDFIRST} or {@link ISymbol#NHOLDREST} ) are
   * set in attributes, set numeric mode to false, otherwise set <code>localNumericMode</code>
   *
   * @param attributes
   * @param nHoldAttribute {@link ISymbol#NHOLDFIRST} or {@link ISymbol#NHOLDREST} attribute bitmask
   * @param localNumericMode
   */
  private void selectNumericMode(final int attributes, final int nHoldAttribute,
      boolean localNumericMode) {
    if ((nHoldAttribute & attributes) == nHoldAttribute) {
      // fNumericMode = false;
      setNumericMode(false);
    } else {
      // fNumericMode = localNumericMode;
      setNumericMode(localNumericMode);
    }
  }

  public void set$Input(String input) {
    if (input == null) {
      f$Input = "";
    } else {
      f$Input = input;
    }
  }

  public void set$InputFileName(String inputFileName) {
    if (inputFileName == null) {
      f$InputFileName = "";
    } else {
      f$InputFileName = inputFileName;
    }
  }

  /**
   * Set the assumptions for this evaluation engine
   *
   * @param assumptions
   */
  public void setAssumptions(IAssumptions assumptions) {
    final boolean unchanged = assumptions == null && fAssumptions == null;
    this.fAssumptions = assumptions;
    if (!unchanged) {
      // an assumptions object may have been changed in place, so only "none before and after"
      // keeps the fixed point stamps
      engineStateChanged();
    }
  }

  public void setConstantCounter(int counter) {
    fConstantCounter = counter;
  }

  public void setContext(Context context) {
    this.fContextPath.setCurrentContext(context);
  }

  public void setContextPath(ContextPath contextPath) {
    this.fContextPath = contextPath;
  }

  public void setDeterminePrecision(IExpr expr, boolean postParserProcessing) {
    try {
      // determine the precision of the input before evaluation
      long precision = expr.determinePrecision(postParserProcessing);
      if (precision > getNumericPrecision()) {
        setNumericPrecision(precision);
        fInputPrecision = precision;
        fInputNumberPrecision = precisionOutsideN(expr, postParserProcessing);
        if (fInputNumberPrecision < precision) {
          final java.util.Set<IExpr> calls =
              java.util.Collections.newSetFromMap(new IdentityHashMap<>());
          collectMachineNCalls(expr, calls);
          fInputMachineNCalls = calls.isEmpty() ? null : calls;
        } else {
          fInputMachineNCalls = null;
        }
      }
    } catch (RecursionLimitExceeded rle) {
      //
    }
  }

  /**
   * The precision the machine call <code>N(x)</code> of the input works with, or <code>0</code> to
   * keep the precision of the engine. An <code>N(y, p)</code> in the input raises the precision of
   * the engine for the whole input; a machine <code>N(x)</code> of the input, beside it or inside
   * it, still asks for machine numbers. With a precision set in another way, such as a
   * <code>WorkingPrecision</code>, it is <code>0</code>.
   *
   * @param nCall the unevaluated call <code>N(x)</code>
   */
  public long inputMachineNPrecision(IAST nCall) {
    if (fInputMachineNCalls == null || !fInputMachineNCalls.contains(nCall)) {
      return 0;
    }
    if (fRequestedPrecision == 0 && getNumericPrecision() != fInputPrecision) {
      return 0;
    }
    return Math.max(fInputNumberPrecision, ParserConfig.MACHINE_PRECISION - 1);
  }

  /** The calls <code>N(x)</code> of <code>expr</code>, also inside an <code>N(y, p)</code>. */
  private static void collectMachineNCalls(IExpr expr, java.util.Set<IExpr> calls) {
    if (!expr.isAST()) {
      return;
    }
    final IAST ast = (IAST) expr;
    if (ast.isAST(S.N, 3)) {
      // the precision p is no call of its own
      collectMachineNCalls(ast.arg1(), calls);
      return;
    }
    if (ast.isAST(S.N, 2)) {
      calls.add(ast);
    }
    for (int i = 0; i < ast.size(); i++) {
      collectMachineNCalls(ast.get(i), calls);
    }
  }

  /**
   * {@link IExpr#determinePrecision(boolean)} without the precisions of the <code>N(x, p)</code>
   * calls of <code>expr</code>.
   */
  private static long precisionOutsideN(IExpr expr, boolean postParserProcessing) {
    if (!expr.isAST()) {
      return expr.determinePrecision(postParserProcessing);
    }
    final IAST ast = (IAST) expr;
    if (ast.isAST(S.N, 3)) {
      return precisionOutsideN(ast.arg1(), postParserProcessing);
    }
    long precision = -1;
    for (int i = 1; i < ast.size(); i++) {
      final long p = precisionOutsideN(ast.get(i), postParserProcessing);
      if (p > precision && p != org.apfloat.Apcomplex.INFINITE) {
        precision = p;
      }
    }
    return precision;
  }
  // public void setDeterminePrecision(IExpr expr, boolean postParserProcessing) {
  // try {
  // // determine the precision of the input before evaluation
  // long precision = expr.determinePrecision(postParserProcessing);
  // if (precision > getNumericPrecision()) {
  // setNumericPrecision(precision);
  // }
  // } catch (RecursionLimitExceeded rle) {
  // //
  // }
  // }

  /**
   * If <code>true</code> disable automatic trigonometric function simplification rules.
   * 
   * @param value
   */
  public void setDisabledTrigRules(boolean value) {
    fDisabledTrigRules = value;
  }

  /**
   * Set the assigned value for a '$...' {@link IBuiltInSymbol}.
   * 
   * @param dollarSymbol
   * @param value
   */
  /**
   * Forget the assigned value of a '$...' {@link IBuiltInSymbol}, so that it reads as though it had
   * never been assigned.
   *
   * @param dollarSymbol the symbol to forget
   */
  public void removeDollarValue(IBuiltInSymbol dollarSymbol) {
    if (fDollarSymbolMap != null) {
      fDollarSymbolMap.remove(dollarSymbol);
    }
  }

  public void setDollarValue(IBuiltInSymbol dollarSymbol, IExpr value) {
    if (fDollarSymbolMap == null) {
      fDollarSymbolMap = new IdentityHashMap<IBuiltInSymbol, IExpr>();
    }
    fDollarSymbolMap.put(dollarSymbol, value);
  }

  public void setErrorPrintStream(final PrintStream errorPrintStream) {
    fErrorPrintStream = errorPrintStream;
  }

  public final void setEvalRHSMode(boolean evalRHSMode) {
    fEvalRHSMode = evalRHSMode;
  }

  public void setFileSystemEnabled(boolean fFileSystemEnabled) {
    this.fFileSystemEnabled = fFileSystemEnabled;
  }

  /**
   * Confine the file names built-in functions get from user input to <code>root</code>. This is
   * what a server does for one browser session; a local kernel leaves it <code>null</code> and
   * reaches the whole file system, as before.
   *
   * @param root an existing directory, or <code>null</code> for no sandbox
   * @see org.matheclipse.core.io.FileSandbox
   */
  public void setFileSandboxRoot(Path root) {
    this.fFileSandboxRoot = root;
  }

  /** @return the sandbox directory, or <code>null</code> when there is none */
  public final Path getFileSandboxRoot() {
    return fFileSandboxRoot;
  }

  /**
   * The directory relative file names are resolved against, which <code>Directory[]</code> answers.
   * Defaults to the directory the process was started in.
   */
  public final Path getCurrentDirectory() {
    if (fCurrentDirectory == null) {
      fCurrentDirectory = Path.of("").toAbsolutePath();
    }
    return fCurrentDirectory;
  }

  /**
   * Change the directory relative file names are resolved against, as <code>SetDirectory</code>.
   */
  public final void setCurrentDirectory(Path directory) {
    this.fCurrentDirectory = directory == null ? null : directory.toAbsolutePath().normalize();
  }

  /** The directories left behind by <code>SetDirectory</code>, innermost first. */
  public final java.util.ArrayDeque<Path> getDirectoryStack() {
    if (fDirectoryStack == null) {
      fDirectoryStack = new java.util.ArrayDeque<Path>();
    }
    return fDirectoryStack;
  }

  /** Switch a message off, as <code>Off[Symbol::tag]</code> does. */
  public final void setMessageDisabled(String symbolName, String messageTag, boolean disabled) {
    if (fDisabledMessages == null) {
      if (!disabled) {
        return;
      }
      fDisabledMessages = new java.util.HashSet<String>();
    }
    String name = symbolName + "::" + messageTag;
    if (disabled) {
      fDisabledMessages.add(name);
    } else {
      fDisabledMessages.remove(name);
    }
  }

  /**
   * Has this message been switched off? <code>Off[General::tag]</code> switches the message off for
   * every symbol, which is how a package quiets one it does not own.
   */
  public final boolean isMessageDisabled(String symbolName, String messageTag) {
    if (fDisabledMessages == null || fDisabledMessages.isEmpty()) {
      return false;
    }
    return fDisabledMessages.contains(symbolName + "::" + messageTag)
        || fDisabledMessages.contains("General::" + messageTag);
  }

  public void setIterationLimit(final int i) {
    fIterationLimit = i;
  }

  public void setMessageShortcut(final String messageShortcut) {
    fMessageCount++;
    fMessageShortcut = messageShortcut;
  }

  /**
   * If set to <code>true</code> the engine does no simplification of &quot;negative {@link S#Plus}
   * expressions&quot; inside {@link S#Times} expressions in common subexpression determining.
   * 
   * @param noSimplifyMode
   */
  public void setNoSimplifyMode(boolean noSimplifyMode) {
    this.fNoSimplifyMode = noSimplifyMode;
  }

  /**
   * Set the numeric mode for numeric calculations.
   *
   * @param numericMode if <code>true</code> evaluate in floating number mode
   */
  final public void setNumericMode(final boolean numericMode) {
    // the epoch does not move: a fixed point stamp records the numeric mode it was reached in, see
    // #stampFixedPoint(IAST)
    fNumericMode = numericMode;
  }

  /**
   * Set the numeric mode and precision of numeric calculations.
   *
   * @param numericMode if <code>true</code> evaluate in floating number mode
   * @param precision
   * @param figures significant figures which should be displayed in output forms
   */
  final public void setNumericMode(final boolean numericMode, long precision, int figures) {
    setNumericMode(numericMode);
    // if (numericMode != fNumericMode) {
    // }
    // fNumericMode = numericMode;
    setNumericPrecision(precision);
    fSignificantFigures = figures;
  }

  public FixedPrecisionApfloatHelper setNumericPrecision(long precision) {
    final long oldPrecision = getNumericPrecision();
    if (ParserConfig.MACHINE_PRECISION > precision) {
      fApfloatHelper = null;
    } else {
      fApfloatHelper = new ApfloatFastHelper(precision);
    }
    if (oldPrecision != getNumericPrecision()) {
      // setting the precision it already has changes no result; numeric evaluation does that on
      // every call
      engineStateChanged();
    }
    return fApfloatHelper;
  }

  /**
   * Set the mode for the <code>On()</code> or <code>Off()</code> function
   *
   * @param onOffMode if <code>true</code> every evaluation step will be printd to the defined out
   *        stream.
   * @param headSymbolsMap the header symbols which should trigger an output in the trace
   * @param uniqueTrace the output is printed only once for a combination of _unevaluated_ input
   *        expression and _evaluated_ output expression.
   */
  public void setOnOffMode(final boolean onOffMode, Map<ISymbol, ISymbol> headSymbolsMap,
      boolean uniqueTrace) {
    fOnOffMode = onOffMode;
    fOnOffMap = headSymbolsMap;
    fOnOffUnique = uniqueTrace;
    if (uniqueTrace) {
      fOnOffUniqueMap = new HashMap<IExpr, IExpr>();
    }
  }

  public void setOptionsPattern(ISymbol lhsHead, IPatternMap patternMap) {
    IdentityHashMap<ISymbol, IASTAppendable> optionsPattern = fOptionsStack.peek();
    boolean setHead = patternMap.setOptionsPattern(this, lhsHead);
    if (!optionsPattern.isEmpty()) {
      for (Map.Entry<ISymbol, IASTAppendable> element : optionsPattern.entrySet()) {
        ISymbol symbol = element.getKey();
        IAST list = OptionsPattern.optionsList(element.getKey(), true);
        if (list.size() > 1) {
          IASTAppendable tempList = optionsPattern.get(symbol);
          if (tempList == null) {
            tempList = F.ListAlloc(10);
            optionsPattern.put(symbol, tempList);
          }
          tempList.appendArgs(list);
        }
      }
    }
    if (setHead) {
      optionsPattern.put(S.LHS_HEAD, F.ast(lhsHead));
    }
  }

  /**
   * @param outListDisabled if <code>false</code> create a <code>
   *     LastCalculationsHistory(historyCapacity)</code>, otherwise no history of the last
   *        calculations will be saved and the <code>Out()</code> function (or % operator) will be
   *        unevaluated.
   * @param historyCapacity the number of last entries of the calculations which should be stored.
   */
  public void setOutListDisabled(boolean outListDisabled, short historyCapacity) {
    if (outListDisabled == false) {
      if (fEvalHistory == null) {
        fEvalHistory = new EvalHistory(historyCapacity);
      }
    } else {
      fEvalHistory = null;
    }
    this.fOutListDisabled = outListDisabled;
  }

  public void setOutListDisabled(EvalHistory history) {
    this.fEvalHistory = history;
    this.fOutListDisabled = false;
  }

  public void setOutPrintStream(final PrintStream outPrintStream) {
    fOutPrintStream = outPrintStream;
  }

  public void setOutputSizeLimit(final int i) {
    fOutputSizeLimit = i;
  }

  /**
   * Sets the package mode for the evaluation engine.
   *
   * Package mode determines whether the engine operates with specific configurations suitable for
   * package-level operations. This method allows enabling or disabling the package mode.Before a
   * package was loaded with {@link S#Get} the package mode was set to <code>true</code>.
   *
   * @param packageMode {@code true} to enable package mode, {@code false} to disable it
   */
  public void setPackageMode(boolean packageMode) {
    fPackageMode = packageMode;
  }

  public void setPrintStreamsOf(EvalEngine engine) {
    this.fOutPrintStream = engine.fOutPrintStream;
    this.fErrorPrintStream = engine.fErrorPrintStream;
  }

  /**
   * If <code>true</code> the engine evaluates in &quot;quiet&quot; mode (i.e. no warning messages
   * are showw in the evaluation).
   *
   * @param quietMode
   */
  public void setQuietMode(boolean quietMode) {
    this.fQuietMode = quietMode;
  }

  /** @param reapList the reapList to set */
  public void setReapList(java.util.List<IExpr> reapList) {
    this.fReapList = reapList;
  }

  /** @param i */
  public void setRecursionLimit(final int i) {
    fRecursionLimit = i;
  }

  /**
   * Ask the evaluation running in this engine to stop, from whatever thread notices that it should:
   * the next step of its evaluation loop throws {@link AbortException}.
   */
  public void stopRequest() {
    fAbortRequested = true;
  }

  /**
   * Whether this engine has been asked to stop and has not acted on it yet. For code that waits
   * rather than evaluates, and so never reaches the step of the evaluation loop that notices.
   */
  public boolean isStopRequested() {
    return fAbortRequested;
  }

  /**
   * Abort the evaluation: throw {@link AbortException}, or inside an <code>AbortProtect[]</code>
   * region remember the abort until the outermost region ends or a <code>CheckAbort[]</code> inside
   * the region takes it.
   *
   * @return <code>true</code> if the abort is pending in a protected region (no exception was
   *         thrown)
   */
  public boolean abort() {
    if (fAbortProtectDepth > 0 && fProtectedCheckAborts == 0) {
      fAbortRequested = true;
      return true;
    }
    throw AbortException.REQUESTED;
  }

  /**
   * Evaluate <code>expr</code> so that an abort doesn't interrupt it. An abort that was requested
   * meanwhile is thrown when the outermost protected region ends.
   *
   * @param expr
   * @return the evaluated <code>expr</code>
   */
  public IExpr evalAbortProtected(final IExpr expr) {
    boolean exiting = false;
    // restored rather than decremented: an engine reset during the evaluation sets it to 0
    final int depth = fAbortProtectDepth;
    final int checkAborts = fProtectedCheckAborts;
    fAbortProtectDepth = depth + 1;
    // a CheckAbort around this region doesn't take the aborts inside it
    fProtectedCheckAborts = 0;
    try {
      return evaluate(expr);
    } catch (ExitException exit) {
      // Exit[] ends the process; a pending abort doesn't replace it
      exiting = true;
      throw exit;
    } finally {
      fAbortProtectDepth = depth;
      fProtectedCheckAborts = checkAborts;
      if (!exiting && fAbortProtectDepth == 0 && fAbortRequested) {
        // also when a Throw or another exception leaves the region: the abort takes precedence
        fAbortRequested = false;
        throw AbortException.REQUESTED;
      }
    }
  }

  /**
   * <code>CheckAbort(body, failExpr)</code>: evaluate <code>body</code> and answer
   * <code>failExpr</code> if it is aborted. Inside an <code>AbortProtect[]</code> region it also
   * takes an abort which is pending there, and an abort in <code>body</code> reaches it at once.
   *
   * @param body the expression to evaluate
   * @param failExpr the result for an abort
   */
  public IExpr evalCheckAbort(final IExpr body, final IExpr failExpr) {
    if (fAbortProtectDepth == 0) {
      try {
        return evaluate(body);
      } catch (AbortException aex) {
        return failExpr;
      } catch (ASTElementLimitExceeded lex) {
        // running out of space aborts the evaluation
        Errors.printMessage(S.CheckAbort, lex, this);
        return failExpr;
      }
    }
    if (fAbortRequested) {
      // the abort which waited in the protected region
      fAbortRequested = false;
      return failExpr;
    }
    final int checkAborts = fProtectedCheckAborts;
    fProtectedCheckAborts = checkAborts + 1;
    try {
      return evaluate(body);
    } catch (AbortException aex) {
      fAbortRequested = false;
      return failExpr;
    } catch (ASTElementLimitExceeded lex) {
      Errors.printMessage(S.CheckAbort, lex, this);
      return failExpr;
    } finally {
      fProtectedCheckAborts = checkAborts;
    }
  }

  /** Forget an abort which was asked for but never reached an evaluation. */
  public void clearStopRequest() {
    fAbortRequested = false;
  }

  /** @param fRelaxedSyntax the fRelaxedSyntax to set */
  public void setRelaxedSyntax(boolean fRelaxedSyntax) {
    this.fRelaxedSyntax = fRelaxedSyntax;
  }



  /**
   * Seed the generator every random built-in draws from. <code>SeedRandom</code> seeds through
   * this method, so {@link #getSeed()} returns the seed it was given.
   *
   * <p>
   * A generator installed with {@link #setRandom(Random)} whose {@link Random#setSeed(long)} throws
   * {@link UnsupportedOperationException} is replaced by <code>new Random(seed)</code>: the random
   * built-ins then draw the same numbers as on an engine that kept its default generator.
   *
   * @param seed the seed
   */
  public void setSeed(long seed) {
    try {
      fRandom.setSeed(seed);
    } catch (UnsupportedOperationException uoe) {
      fRandom = new Random(seed);
    }
    fRandomSeed = seed;
  }

  /** @param string */
  public void setSessionID(final String string) {
    fSessionID = string;
  }

  public void setSignificantFigures(int figures) {
    fSignificantFigures = figures;
  }

  /**
   * Set the stack which should be active for the evaluation engine.
   *
   * @param stack
   */
  public void setStack(Deque<IExpr> stack) {
    fStack = stack;
  }


  /**
   * Set the step listener for this evaluation engine. The method also calls <code>
   * setTraceMode(true)</code> to enable the trace mode. The caller is responsible for calling
   * <code>setTraceMode(false)</code> if no further listening is desirable.
   *
   * @param stepListener the listener which should listen to the evaluation steps.
   */
  public void setStepListener(IEvalStepListener stepListener) {
    setTraceMode(stepListener != null);
    fTraceStack = stepListener;
  }

  /**
   * Basic artihmetic operations (especially in linear algebra functions) like for example
   * {@link IExpr#plus(IExpr)} and {@link IExpr#times(IExpr)} are tried to be simplified with a
   * {@link S#Together} command during the evaluation of the multiplication if the parameter is set
   * to <code>true</code>.
   *
   * @param togetherMode if <code>true</code> the evaluation will be wrapped by a {@link S#Together}
   *        function in basic multiplication
   * @see #isTogetherMode()
   */
  public void setTogetherMode(boolean togetherMode) {
    if (fTogetherMode != togetherMode) {
      fTogetherMode = togetherMode;
      engineStateChanged();
    }
  }

  /** @param b */
  public void setTraceMode(final boolean b) {
    this.fTraceMode = b;
  }

  /**
   * The size of the <code>Out[]</code> list
   *
   * @return the size of the <code>Out[]</code> list
   */
  public int sizeOut() {
    return fEvalHistory.size();
  }

  public Deque<IExpr> stackBegin() {
    fStack = new ArrayDeque<IExpr>(256);
    return fStack;
  }

  public @AllowNIL IExpr stackPop() {
    if (fStack.isEmpty()) {
      return F.NIL;
    }
    return fStack.pop();
  }

  public void stackPush(IExpr expr) {
    fStack.push(expr);
  }

  /** How many evaluations of each iteration construct are in progress, by head. */
  private transient java.util.IdentityHashMap<IExpr, int[]> fIterationDepth = null;

  /**
   * Whether an iteration construct with head <code>head</code> (see
   * {@link ReturnException#isIterationForm(IExpr)}) is being evaluated, so that
   * <code>Return(value, head)</code> has a construct to leave.
   */
  public boolean isEvaluatingIteration(IExpr head) {
    final int[] depth = fIterationDepth == null ? null : fIterationDepth.get(head);
    return depth != null && depth[0] > 0;
  }

  private void enterIteration(IExpr head, int delta) {
    if (fIterationDepth == null) {
      fIterationDepth = new java.util.IdentityHashMap<>();
    }
    fIterationDepth.computeIfAbsent(head, h -> new int[1])[0] += delta;
  }

  /**
   * Replace every <code>Threaded(v)</code> argument of a listable function call by <code>v</code>
   * repeated over the leading axes of the deepest other list argument, so that <code>v</code> is
   * combined with the last axes of that argument: <code>{{1,2},{3,4}} + Threaded({a,b})</code>
   * becomes <code>{{1,2},{3,4}} + {{a,b},{a,b}}</code>. Without another list argument the call is
   * applied inside of the wrapper: <code>Threaded({1,2}) + 5</code> becomes
   * <code>Threaded({1,2} + 5)</code>.
   *
   * @param ast a listable function call with at least one <code>Threaded(v)</code> argument
   * @return the call with the replaced arguments
   */
  private static IAST threadedArguments(final IAST ast) {
    final int size = ast.size();
    IntArrayList target = null;
    for (int i = 1; i < size; i++) {
      final IExpr argument = ast.get(i);
      if (argument.isList()) {
        IntArrayList dimensions = LinearAlgebraUtil.dimensions((IAST) argument);
        if (target == null || dimensions.size() > target.size()) {
          target = dimensions;
        }
      }
    }
    if (target == null) {
      // no list to combine with: the operation is applied inside of the Threaded wrapper
      IASTMutable inside = ast.copy();
      for (int i = 1; i < size; i++) {
        if (ast.get(i).isAST(S.Threaded, 2)) {
          inside.set(i, ast.get(i).first());
        }
      }
      return F.unaryAST1(S.Threaded, inside);
    }
    IASTMutable result = ast.copy();
    for (int i = 1; i < size; i++) {
      final IExpr argument = ast.get(i);
      if (!argument.isAST(S.Threaded, 2)) {
        continue;
      }
      final IExpr value = argument.first();
      IExpr expanded = value;
      if (target != null) {
        IntArrayList valueDimensions =
            value.isList() ? LinearAlgebraUtil.dimensions((IAST) value) : new IntArrayList();
        final int leading = target.size() - valueDimensions.size();
        boolean aligned = leading >= 0;
        for (int k = 0; aligned && k < valueDimensions.size(); k++) {
          aligned = valueDimensions.getInt(k) == target.getInt(leading + k);
        }
        if (aligned) {
          for (int k = leading - 1; k >= 0; k--) {
            final int length = target.getInt(k);
            IASTAppendable repeated = F.ListAlloc(length);
            for (int j = 0; j < length; j++) {
              repeated.append(expanded);
            }
            expanded = repeated;
          }
        }
      }
      result.set(i, expanded);
    }
    return result;
  }

  /**
   * Thread through all lists in the arguments of the IAST (i.e. the ast's head has the attribute
   * {@link ISymbol#LISTABLE} example: <code>Sin[{2,x,Pi}] ==> {Sin[2],Sin[x],Sin[Pi]}</code>
   *
   * @param ast the ast which should be threaded through
   * @param commandHead for the {@link Errors#printMessage(ISymbol, String, IAST, EvalEngine)}
   *        method if necessary
   * @param messageShortcut for the {@link Errors#printMessage(ISymbol, String, IAST, EvalEngine)}
   *        method if necessary
   * @return the resulting expression with the <code>argHead</code> threaded into each argument of
   *         the container. This is a {@link S#List} or {@link S#Association} {@link IAST}, or an
   *         {@link ISparseArray}. Returns {@link F#NIL} if no {@link ISymbol#LISTABLE} arguments
   *         were found or if the arguments cannot be combined.
   */
  public @AllowNIL IExpr threadASTListArgs(final IAST ast, ISymbol commandHead, String messageShortcut) {
    if (ast.isUniform()) {
      // uniform arguments never contain a S.List, S.Association or S.SparseArray argument
      ast.addFlag(Flag.IS_LISTABLE_THREADED);
      return F.NIL;
    }
    final int size = ast.size();
    for (int i = 1; i < size; i++) {
      if (ast.get(i).isAST(S.Threaded, 2)) {
        return threadedArguments(ast);
      }
    }

    // first pass: determine the container head over which the arguments are threaded. A S.List
    // argument wins over every other container type, even if it appears in the last position, so
    // the head has to be known before the arguments can be validated.
    ISymbol listableHead = null;
    for (int i = 1; i < size; i++) {
      ISymbol containerHead = ast.get(i).listableContainerHead();
      if (containerHead == S.List) {
        listableHead = S.List;
        break;
      }
      if (containerHead == S.Association) {
        listableHead = S.Association;
      } else if (containerHead == S.SparseArray && listableHead != S.Association) {
        listableHead = S.SparseArray;
      }
    }
    if (listableHead == null) {
      // no Listable argument type found! Remember this in the eval flags, so that a re-evaluation
      // of this expression doesn't scan the arguments again.
      ast.addFlag(Flag.IS_LISTABLE_THREADED);
      return F.NIL;
    }
    if (listableHead == S.List && ast.exists(IExpr::isNumericArray)) {
      // a numeric array isn't a scalar which is combined with every element of a list
      ast.addFlag(Flag.IS_LISTABLE_THREADED);
      return F.NIL;
    }
    if (listableHead == S.List && ast.exists(x -> x instanceof ISparseArray)) {
      if (ast.isTimes()) {
        IExpr product =
            org.matheclipse.core.expression.data.SparseArrayExpr.timesWithLists(ast, this);
        if (product.isPresent()) {
          return product;
        }
      }
      IAST converted = sparseAndListArgs(ast);
      if (converted.isPresent()) {
        return converted;
      }
    }

    if (ast.exists(SymbolicArrayUtil::isArrayValued)) {
      // an argument which stands for a non-scalar quantity - a symbolic vector, matrix or array, or
      // an expression whose head carries the ISymbol#NONTHREADABLE attribute - is never combined
      // with the elements of a S.List. The other arguments still are, though:
      // Sin(f(1,2)) + Sin(g(1,2)) + {1,2,3} with a NonThreadable f gives
      // {1+Sin(g(1,2)),2+Sin(g(1,2)),3+Sin(g(1,2))}+Sin(f(1,2)).
      IExpr threaded = threadAroundNonThreadable(ast);
      if (threaded.isPresent()) {
        return threaded;
      }
      ast.addFlag(Flag.IS_LISTABLE_THREADED);
      return F.NIL;
    }

    // Drop the identity element of S.Plus and S.Times before threading. Threading an argument into
    // a S.List creates elements like Plus[0, a], which the evalArgs() call on the threaded result
    // simplifies to a. The value of a S.RuleDelayed in an S.Association is held and is never
    // re-evaluated, so there the redundant identity element would stay visible:
    // <code>0 + &lt;|s2:&gt;a|&gt;</code> has to return <code>&lt;|s2:&gt;a|&gt;</code>, not
    // <code>&lt;|s2:&gt;0+a|&gt;</code>.
    final IExpr identityElement = listableIdentityElement(ast.head());
    if (identityElement != null) {
      IExpr reduced = removeIdentityElement(ast, identityElement);
      if (reduced.isPresent()) {
        return reduced;
      }
    }

    // second pass: validate that all arguments of the determined container type can be combined
    int refArgSize = -1;
    IAssociation refAssociation = null;
    // position of the only S.SparseArray argument; 0 if there is none or more than one
    int sparsePosition = 0;
    for (int i = 1; i < size; i++) {
      final IExpr argument = ast.get(i);
      final ISymbol containerHead = argument.listableContainerHead();
      if (containerHead == null) {
        // a scalar argument is threaded unchanged into every element
        continue;
      }
      if (containerHead == S.List) {
        if (listableHead != S.List) {
          // a S.List argument isn't combined with a S.Association or S.SparseArray head
          continue;
        }
        final int argSize = ((IAST) argument).argSize();
        if (refArgSize < 0) {
          refArgSize = argSize;
        } else if (refArgSize != argSize) {
          // tdlen: Objects of unequal length in `1` cannot be combined.
          return invalidListable(ast, commandHead, messageShortcut, F.list(ast));
        }
      } else if (containerHead == S.SparseArray) {
        if (listableHead == S.Association) {
          // a S.SparseArray argument isn't combined with a S.Association head. It is validated for
          // a S.List head as well as for a S.SparseArray head.
          continue;
        }
        // remember the position of a single S.SparseArray argument for the sparse preserving path
        sparsePosition = (sparsePosition == 0) ? i : -1;
        final int[] dimensions = ((ISparseArray) argument).getDimension();
        if (dimensions.length == 0) {
          // tdlen: Objects of unequal length in `1` cannot be combined.
          return invalidListable(ast, S.Thread, "tdlen", F.list(ast));
        }
        if (refArgSize < 0) {
          refArgSize = dimensions[0];
        } else if (refArgSize != dimensions[0]) {
          // tdlen: Objects of unequal length in `1` cannot be combined.
          return invalidListable(ast, S.Thread, "tdlen", F.list(ast));
        }
      } else {
        if (listableHead != S.Association) {
          // a S.Association argument isn't combined with a S.List or S.SparseArray head
          continue;
        }
        final IAssociation association = (IAssociation) argument;
        final int argSize = association.argSize();
        if (refArgSize < 0) {
          refArgSize = argSize;
        }
        if (refAssociation != null) {
          // associations with other keys are incompatible, whatever their lengths:
          // <|a->1,b->2|>+<|a->3|>
          if (refAssociation.size() != association.size()) {
            // incmp: The arguments `1` and `2` in `3` are incompatible.
            return invalidListable(ast, S.Association, "incmp",
                F.List(refAssociation, association, ast));
          }
          // the values are combined by position, so the keys have to agree in order too:
          // <|a->1,b->2|>+<|b->10,a->20|>
          for (int j = 1; j < association.size(); j++) {
            if (!refAssociation.getRule(j).first().equals(association.getRule(j).first())) {
              // incmp: The arguments `1` and `2` in `3` are incompatible.
              return invalidListable(ast, S.Association, "incmp",
                  F.List(refAssociation, association, ast));
            }
          }
        }
        refAssociation = association;
      }
    }
    if (refArgSize < 0) {
      // the loop above assigns refArgSize for every argument type which could be determined in the
      // first pass, so this should not happen
      ast.addFlag(Flag.IS_LISTABLE_THREADED);
      return F.NIL;
    }
    if (listableHead == S.SparseArray && sparsePosition > 0 && refArgSize > 0) {
      // Exactly one S.SparseArray argument and no other container argument: thread into the stored
      // values and the default value only, instead of expanding the sparse array into a dense list
      // of `refArgSize` elements. This is the same sparse preserving path which evalASTArg1() uses
      // for a unary Listable function.
      return ((ISparseArray) ast.get(sparsePosition)).mapThreadSparse(ast, sparsePosition);
    }
    if (listableHead == S.SparseArray && sparsePosition < 0) {
      // several sparse arrays: element by element at the stored positions only
      IExpr sparse = org.matheclipse.core.expression.data.SparseArrayExpr.threadSparse(ast, this);
      if (sparse.isPresent()) {
        return sparse;
      }
    }
    // don't set IAST.IS_LISTABLE_THREADED on the result. Its head is S.List, S.SparseArray or
    // S.Association and never carries the ISymbol#LISTABLE attribute, so the flag would never be
    // read; and threadList() may return F.NIL, whose eval flags are shared globally.
    return EvalAttributes.threadList(ast, listableHead, ast.head(), refArgSize, refAssociation);
  }

  /**
   * A {@link ISymbol#LISTABLE} call with sparse array and list arguments. If all of them have the
   * same dimensions, the lists are converted to sparse arrays and the elements are combined into a
   * sparse array. Otherwise the sparse arrays are converted to lists, so a list of lower rank is
   * combined with the rows of an array.
   *
   * @return the call with converted arguments, which has to be evaluated again, or
   *         {@link F#NIL} if the arguments differ in length
   */
  private static @AllowNIL IAST sparseAndListArgs(final IAST ast) {
    int[] dimensions = null;
    boolean sameDimensions = true;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr argument = ast.get(i);
      final int[] argDimensions;
      if (argument instanceof ISparseArray) {
        argDimensions = ((ISparseArray) argument).getDimension();
      } else if (argument.isList()) {
        argDimensions = LinearAlgebraUtil.dimensions((IAST) argument).toIntArray();
      } else {
        continue;
      }
      if (dimensions == null) {
        dimensions = argDimensions;
      } else if (dimensions.length == 0 || argDimensions.length == 0
          || dimensions[0] != argDimensions[0]) {
        // the arguments cannot be combined
        return F.NIL;
      } else if (!Arrays.equals(dimensions, argDimensions)) {
        sameDimensions = false;
      }
    }
    // a sum with a dense list of inexact numbers is dense
    if (sameDimensions && !(ast.isPlus()
        && ast.exists(x -> x.isList() && x.has(IExpr::isInexactNumber, false)))) {
      IASTMutable sparseCall = ast.copy();
      for (int i = 1; i < ast.size(); i++) {
        final IExpr argument = ast.get(i);
        if (argument.isList()) {
          SparseArrayExpr sparseArray = SparseArrayExpr.isFullArray(argument, dimensions, 0)
              ? SparseArrayExpr.newDenseList((IAST) argument, F.C0)
              : null;
          if (sparseArray == null) {
            sparseCall = null;
            break;
          }
          sparseCall.set(i, sparseArray);
        }
      }
      if (sparseCall != null) {
        return sparseCall;
      }
    }
    return ast.map(x -> x instanceof ISparseArray ? ((ISparseArray) x).normal(false) : F.NIL, 1);
  }

  /**
   * Thread the threadable arguments of a {@link ISymbol#FLAT} and {@link ISymbol#ORDERLESS}
   * {@link ISymbol#LISTABLE} expression over its list arguments, keeping the non-threadable
   * arguments outside as separate arguments.
   *
   * <p>
   * Only a head which is both {@link ISymbol#FLAT} and {@link ISymbol#ORDERLESS} - {@link S#Plus},
   * {@link S#Times} - may regroup and reorder its arguments like this. For any other head the
   * position of an argument matters, so an expression with a non-threadable argument isn't threaded
   * at all.
   * </p>
   *
   * @param ast a {@link ISymbol#LISTABLE} expression which contains a non-threadable argument
   * @return <code>head(nonThreadable..., head(threadable...))</code> with the inner part already
   *         threaded, or {@link F#NIL} if there is nothing to combine
   */
  private @AllowNIL IExpr threadAroundNonThreadable(final IAST ast) {
    final ISymbol symbol = ast.topHead();
    if (!ast.head().isSymbol() || !symbol.hasOrderlessFlatAttribute()) {
      return F.NIL;
    }
    IASTAppendable nonThreadable = ast.copyHead(ast.size());
    IASTAppendable threadable = ast.copyHead(ast.size());
    boolean hasContainer = false;
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      if (SymbolicArrayUtil.isArrayValued(argument)) {
        nonThreadable.append(argument);
      } else {
        threadable.append(argument);
        hasContainer |= argument.listableContainerHead() != null;
      }
    }
    if (!hasContainer || threadable.argSize() < 2) {
      // a single list, or no list at all, has nothing to be combined with
      return F.NIL;
    }
    IExpr threaded = evaluate(threadable);
    if (threaded.head() == symbol) {
      // the threadable part couldn't be threaded either, for example lists of unequal length
      return F.NIL;
    }
    nonThreadable.append(threaded);
    return nonThreadable;
  }

  /**
   * Get the identity element of a {@link ISymbol#LISTABLE} and {@link ISymbol#ONEIDENTITY} head, if
   * an argument which is equal to it can be dropped without changing the result.
   *
   * @param head the head of the expression which should be threaded
   * @return {@link F#C0} for {@link S#Plus}, {@link F#C1} for {@link S#Times}; <code>null</code> if
   *         the head has no identity element which may be dropped
   */
  private static IExpr listableIdentityElement(IExpr head) {
    if (head == S.Plus) {
      return F.C0;
    }
    if (head == S.Times) {
      return F.C1;
    }
    return null;
  }

  /**
   * Remove all arguments which are equal to <code>identityElement</code> from <code>ast</code>.
   *
   * @param ast the expression whose arguments should be reduced
   * @param identityElement the identity element of <code>ast.head()</code>
   * @return the reduced expression, the single remaining argument if only one argument is left
   *         ({@link ISymbol#ONEIDENTITY}), or {@link F#NIL} if <code>ast</code> contains no
   *         <code>identityElement</code> argument
   */
  private static @AllowNIL IExpr removeIdentityElement(final IAST ast, final IExpr identityElement) {
    final int size = ast.size();
    int identityCount = 0;
    for (int i = 1; i < size; i++) {
      if (identityElement.equals(ast.get(i))) {
        identityCount++;
      }
    }
    if (identityCount == 0) {
      return F.NIL;
    }
    final int remaining = ast.argSize() - identityCount;
    if (remaining <= 0) {
      // all arguments are the identity element; a container argument is never equal to it, so this
      // cannot happen for a threaded expression
      return F.NIL;
    }
    if (remaining == 1) {
      // ONEIDENTITY: Plus[0, x] is x
      for (int i = 1; i < size; i++) {
        final IExpr argument = ast.get(i);
        if (!identityElement.equals(argument)) {
          return argument;
        }
      }
    }
    IASTAppendable result = ast.copyHead(remaining);
    for (int i = 1; i < size; i++) {
      final IExpr argument = ast.get(i);
      if (!identityElement.equals(argument)) {
        result.append(argument);
      }
    }
    return result;
  }

  /**
   * Print the message which explains why the arguments of the {@link ISymbol#LISTABLE} expression
   * <code>ast</code> cannot be combined and remember in the eval flags of <code>ast</code> that the
   * message was already printed, so that a re-evaluation of <code>ast</code> doesn't print it
   * again.
   *
   * @param ast the {@link ISymbol#LISTABLE} expression which couldn't be threaded
   * @param errorHead the symbol which owns the message
   * @param errorShortcut the message shortcut
   * @param messageArgs the arguments of the message
   * @return {@link F#NIL}
   */
  private @AllowNIL IExpr invalidListable(final IAST ast, ISymbol errorHead, String errorShortcut,
      IAST messageArgs) {
    Errors.printMessage(errorHead, errorShortcut, messageArgs, this);
    ast.addFlag(Flag.IS_LISTABLE_THREADED);
    return F.NIL;
  }
}
