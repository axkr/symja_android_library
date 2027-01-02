package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.builtin.AssumptionFunctions;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;

public final class Limit extends AbstractFunctionOptionEvaluator {

  @Override
  public boolean isResultRemembered() {
    return true;
  }

  /** Direction of limit computation */
  static enum Direction {
    /** Compute the limit approaching from larger real values. */
    FROM_ABOVE(-1),

    /** Compute the limit approaching from larger or smaller real values automatically. */
    TWO_SIDED(0),

    /** Compute the limit approaching from smaller real values. */
    FROM_BELOW(1);

    private int direction;

    private Direction(int direction) {
      this.direction = direction;
    }

    /**
     * Convert the direction <code>FROM_ABOVE, TWO_SIDED, FROM_BELOW</code> to the corresponding
     * value <code>-1, 0, 1</code>
     *
     * @return
     */
    int toInt() {
      return direction;
    }
  }


  /** Representing the data for the current limit. */
  static class LimitData {
    private final ISymbol variable;

    final private IExpr limitValue;

    /** The rule <code>variable->limitValue</code>. */
    final private IAST rule;

    final private Direction direction;

    public LimitData(ISymbol variable, IExpr limitValue, IAST rule, Direction direction) {
      this.variable = variable;
      this.limitValue = limitValue;
      this.rule = rule;
      this.direction = direction;
    }

    /**
     * Examples: * *
     * 
     * <pre>
     * Limit(x * Sin(1 / x), x -> 0)
     * </pre>
     * 
     * * * *
     * 
     * <pre>
     * Limit(x ^ 2 * Sin(1 / x) ^ 3, x -> 0)
     * </pre>
     * 
     * * * @param x * @return
     */
    private boolean determineCosSinCases(IExpr x) {
      if (x.isPower()) {
        int exponent = x.exponent().toIntDefault();
        if (exponent > 0) {
          return determineCosSinCases(x.base());
        }
      }
      return (x.isSin() || x.isCos()) && !x.isFree(variable);
    }

    /**
     * Get the optional direction value. Default is DIRECTION_TWO_SIDED = 0.
     *
     */
    public Direction direction() {
      return direction;
    }

    /**
     * Create a new <code>F.Limit( arg1, ... )</code> expression from this <code>LimitData</code>
     * object
     *
     * @param arg1 the first argument of the Limit expression
     * @return a new <code>F.Limit( arg1, ... )</code> expression
     */
    public IExpr limit(IExpr arg1) {
      return evalLimitQuiet(arg1, this);
    }

    /**
     * Get the limit value of the limit definition <code>variable->limitValue</code>
     */
    public IExpr limitValue() {
      return limitValue;
    }

    /**
     * Map a <code>F.Limit( arg1, ... )</code> expression at each argument of the given <code>ast
     * </code>.
     *
     * @param ast the expression to map the limit on
     */
    public IExpr mapLimit(final IAST ast) {
      IASTMutable result = ast.copy();
      boolean isIndeterminate = false;
      boolean isLimit = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr temp = evalLimitQuiet(ast.get(i), this);
        if (!temp.isPresent()) {
          // FIX: If any argument's limit fails, the mapped limit fails.
          // Do not insert F.NIL into the AST!
          return F.NIL;
        }
        if (!isWellFormedLimitValue(temp)) {
          return F.NIL;
        }
        if (!temp.isFree(S.Limit)) {
          isLimit = true;
        } else if (temp.isIndeterminate()) {
          isIndeterminate = true;
        }
        result.set(i, temp);
      }
      if (isLimit && isIndeterminate) {
        return F.NIL;
      }
      if (isIndeterminate && limitValue.isZero() && ast.isTimes()) {
        return squeezeTheorem(ast).orElse(result);
      }
      // combining the limits of the arguments is a trial: Infinity-Infinity is not a message for
      // the user
      IExpr evaledResult = EvalEngine.get().evalQuiet(result);
      if (!isIndeterminate && evaledResult.isIndeterminate()) {
        // an indeterminate form like 0*Infinity or Infinity-Infinity of the parts' limits, not
        // the value of the limit
        return F.NIL;
      }
      if (!isWellFormedLimitValue(evaledResult)) {
        // Infinity-Infinity or Infinity/E^(Infinity*a) with an unknown sign of a
        return F.NIL;
      }
      // Convert unresolved oscillating Intervals to Indeterminate
      return IntervalSym.toAccumBoundsIndeterminate(evaledResult);
    }

    public IAST rule() {
      return rule;
    }

    /**
     * Try the squeeze theorem: <a href="https://en.wikipedia.org/wiki/Squeeze_theorem">Wikipedia -
     * Squeeze theorem</a>. It is assumed that {@link #limitValue} equals <code>0</code>.
     * <p>
     * Example: * *
     * 
     * <pre>
     * Limit(x * Sin(1 / x), x -> 0)
     * </pre>
     * 
     * * * @param ast * @param defaultResult
     * 
     * @return <code>F.Times(F.C0)</code> or {@link F#NIL} if squeeze theorem was not applicable.
     */
    private IAST squeezeTheorem(final IAST ast) {
      IASTAppendable[] cosSinFilter = ast.filter(x -> determineCosSinCases(x));
      if (cosSinFilter != null //
          && cosSinFilter[0].argSize() > 0 //
          && cosSinFilter[1].argSize() > 0 //
          && !cosSinFilter[0].isOne() //
          && !cosSinFilter[1].isOne()) {
        IExpr temp = evalLimitQuiet(F.Abs(cosSinFilter[1]), this);
        if (temp.isZero()) {
          temp = evalLimitQuiet(F.Abs(cosSinFilter[0]), this);
          if (temp.isIndeterminate()) {
            return F.Times(F.C0);
          }
        }
      }
      return F.NIL;
    }

    /**
     * Get the <code>variable</code> of the limit definition <code>variable->limitValue</code>
     */
    public ISymbol variable() {
      return variable;
    }
  }

  final static boolean DEBUG = false;

  /**
   * Minimum leaf count of an expression before {@link #evalLimit} attempts an algebraic
   * {@code Simplify} to escape a combinatorial blow-up of the limit heuristics / Gruntz algorithm
   * (see issue #1420). Kept high enough that ordinary small limit expressions are unaffected.
   */
  private final static int LIMIT_SIMPLIFY_LEAFCOUNT = 30;

  /**
   * Guards the hyperbolic-to-exponential retry in {@link #evalLimit} against re-entry: the
   * rewritten form is fed back through {@code evalLimit}, and a later {@code Simplify} step could
   * in principle turn it back into a hyperbolic function and loop. We only ever rewrite once per
   * evaluation stack.
   */
  private static final ThreadLocal<Boolean> HYPERBOLIC_EXP_RETRY =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Depth guard for the Gamma pole-shift retry in {@link #evaluateLimit}: the shift
   * <code>Gamma(z) -> Gamma(z+m+1)/(z...(z+m))</code> and FunctionExpand's opposite rewrite
   * <code>Gamma(1+z) -> z*Gamma(z)</code> would otherwise ping-pong through recursive limit
   * evaluations forever. A small cap still allows legitimately nested shifts.
   */
  private static final ThreadLocal<Integer> GAMMA_POLE_SHIFT_DEPTH =
      ThreadLocal.withInitial(() -> 0);

  /**
   * Depth guard for the Erfc asymptotic substitution in {@link #evaluateLimit}: the rewritten form
   * is resolved by a recursive {@link #evaluateLimit}, whose own sub-limits may carry further Erfc
   * applications.
   */
  private static final ThreadLocal<Integer> ERFC_ASYMPTOTIC_DEPTH =
      ThreadLocal.withInitial(() -> 0);

  /**
   * Recursion guard for the dominant-term rule {@link #dominantTermLimit}, which recurses through
   * {@link #evaluateLimit} on the winning summand and {@link #evalLimitQuiet} on the pairwise
   * ratios.
   */
  private static final ThreadLocal<Integer> DOMINANT_TERM_DEPTH = ThreadLocal.withInitial(() -> 0);

  /**
   * True while an {@link #lHospitalesRule} application holds the relative recursion budget - nested
   * applications must not extend the ceiling again (see the comment inside the method).
   */
  private static final ThreadLocal<Boolean> LHOSPITAL_BUDGET_ACTIVE =
      ThreadLocal.withInitial(() -> Boolean.FALSE);


  /**
   * One-shot guard for the one-sided rewrite of jump-discontinuous functions. The rewrite computes
   * the limit of the step function's ARGUMENT, which re-enters {@link #evalLimit}; the flag keeps
   * that sub-limit from starting another rewrite sweep.
   */
  private static final ThreadLocal<Boolean> STEP_FUNCTION_REWRITE =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * One-shot guard for the dominant-argument rewrite of {@link S#Max} / {@link S#Min}. Selecting
   * the dominant argument compares argument DIFFERENCES through the sign machinery, which re-enters
   * {@link #evalLimit}; the flag keeps that sub-limit from starting another rewrite sweep.
   */
  private static final ThreadLocal<Boolean> MAX_MIN_REWRITE =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Nesting depth of the Limit builtin itself. Internal machinery mostly bypasses the builtin, but
   * embedded <code>Limit(...)</code> shells inside partial results and engine-level Limit calls
   * from the series helpers re-enter it mid-computation - only the OUTERMOST entry (depth 0) may
   * reset per-user-call state like the {@link LimitGruntz} caches.
   */
  /**
   * One-shot guard for the last-resort series retry, so the retry cannot re-enter itself through
   * the recursive limits the expansion issues.
   */
  private static final ThreadLocal<Boolean> SERIES_LIMIT_RETRY =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  private static final ThreadLocal<Integer> LIMIT_BUILTIN_DEPTH = ThreadLocal.withInitial(() -> 0);

  /**
   * How many {@link #evalLimit} entries one user-level {@code Limit} may spend.
   *
   * <p>
   * Every strategy - the heuristics, the ExpandAll retry, L'Hopital, Gruntz - recurses back into
   * {@code evalLimit} for its sub-limits, so a problem the strategies keep handing back and forth
   * explores an unbounded tree of them. No single step looks expensive; there are simply hundreds of
   * thousands of them, and the expressions grow as it goes, so the run stops looking like a slow
   * computation and starts looking like a hang.
   * {@code Limit(E^Gamma(x)/Gamma(x), x -> Infinity)} is the case which motivated this: Stirling
   * turns the exponent into a tower, and it ran for over ten minutes.
   *
   * <p>
   * A count rather than a deadline, so the cut-off is the same on every machine - a limit must not
   * resolve differently because the box was busy. Measured headroom: the most any limit in the
   * Gruntz, Limit, oscillating-Limit, Series and Lowercase suites needs is <b>48,831</b> entries
   * (the {@code Gamma(x+1/Gamma(x))-Gamma(x)} difference), so this is a little above the worst
   * legitimate case. Running out abandons that sub-limit ({@link F#NIL}), which leaves the other
   * strategies to run exactly as they do for any other failure - it never turns a hang into a wrong
   * answer.
   *
   * <p>
   * This alone is not enough: it has to be paired with the much tighter
   * {@code LimitGruntz#MAX_GRUNTZ_STEPS}. Neither cap fixes the tower on its own - only pruning the
   * Gruntz recursion early <i>and</i> bounding the outer strategy tree makes it resolve, and it then
   * resolves <i>correctly</i> to {@code Infinity} in about three seconds rather than failing.
   */
  private static final int MAX_LIMIT_STEPS = 60000;

  private static final ThreadLocal<int[]> LIMIT_STEPS = ThreadLocal.withInitial(() -> new int[1]);

  /** Give the current thread the full {@link #MAX_LIMIT_STEPS} budget again. */
  static void resetLimitSteps() {
    LIMIT_STEPS.get()[0] = 0;
  }


  /**
   * The strategies this evaluator tries, for the hit counters below.
   *
   * <p>
   * Measurement scaffolding, not part of the algorithm. It exists so that decisions about which
   * heuristics to retire are made from observed hit counts rather than from reading the code and
   * guessing.
   */
  enum Strategy {
    ROOT_SUM, TWO_SIDED, STEP_FUNCTION, MAX_MIN, OSCILLATING_SPECIAL, HYPERBOLIC_RETRY,
    LEADING_TERM, GRUNTZ_FIRST, REPLACE_ALL, NUMERIC_FUNCTION_ARGS, INFINITY_ZERO, SIMPLIFY_RETRY,
    AST_DISPATCH, EXPAND_ALL_RETRY, GRUNTZ_LAST, ENVELOPE_BOUNDED, UNIMODULAR_FACTORS,
    PLUS_LEADING_GROWTH,
    PLUS_POLYNOMIAL, PLUS_MAP, TIMES_LIMIT, POWER_LIMIT, PIECEWISE, DIRECTED_INFINITY, LHOSPITAL,
    RATIONAL_DEGREE, SUBSTITUTE_INFINITY, RECIPROCAL_ZERO, RULE_TABLE, OSC_ENVELOPE, RADICAL_RETRY,
    EI_NEAR_ZERO, ERFC_ASYMPTOTIC, DOMINANT_TERM, TOWER_DIFF, LEADING_LOG_GAMMA, STIRLING,
    GAMMA_POLE_SHIFT, DOMINANT_EXPONENTIAL, LEAK_GUARD, NESTED_INFINITY_REJECT,
    SERIES_RETRY, SERIES_FIRST,
    // sign tiers, in the order LimitGruntz.signInf tries them
    SIGN_STRUCTURAL, SIGN_LIMIT, SIGN_INTERVAL, SIGN_EXP, SIGN_TIMES, SIGN_POWER,
    SIGN_SAMPLED_SHALLOW, SIGN_SAMPLED_DEEP, SIGN_LEADTERM, SIGN_DERIVATIVE, SIGN_UNDECIDED
  }

  /** Enabled with <code>-Dsymja.limit.stats=true</code>; otherwise every counter call is a no-op. */
  private static final boolean STATS = Boolean.getBoolean("symja.limit.stats");

  private static final java.util.concurrent.atomic.AtomicLong[] HITS = newHitCounters();

  private static java.util.concurrent.atomic.AtomicLong[] newHitCounters() {
    java.util.concurrent.atomic.AtomicLong[] counters =
        new java.util.concurrent.atomic.AtomicLong[Strategy.values().length];
    for (int i = 0; i < counters.length; i++) {
      counters[i] = new java.util.concurrent.atomic.AtomicLong();
    }
    if (Boolean.getBoolean("symja.limit.stats")) {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        String file = System.getProperty("symja.limit.stats.file");
        if (file == null) {
          EvalEngine.get().getOutPrintStream().println(statsDump());
          return;
        }
        try (java.io.Writer writer = new java.io.FileWriter(file, true)) {
          writer.write(statsDump());
        } catch (java.io.IOException ioe) {
          EvalEngine.get().getOutPrintStream().println(statsDump());
        }
      }));
    }
    return counters;
  }

  /** Record that {@code strategy} produced {@code result}, and pass the result through. */
  private static IExpr hit(Strategy strategy, IExpr result) {
    if (STATS && result.isPresent()) {
      HITS[strategy.ordinal()].incrementAndGet();
    }
    return result;
  }

  /** Record an unconditional hit for a strategy whose outcome is not an {@link IExpr}. */
  static void count(Strategy strategy) {
    if (STATS) {
      HITS[strategy.ordinal()].incrementAndGet();
    }
  }

  /** Human-readable counter dump, most-used strategy first. */
  public static String statsDump() {
    StringBuilder buf = new StringBuilder("=== Limit strategy hits ===\n");
    java.util.List<Strategy> order = new java.util.ArrayList<>(
        java.util.Arrays.asList(Strategy.values()));
    order.sort((a, b) -> Long.compare(HITS[b.ordinal()].get(), HITS[a.ordinal()].get()));
    for (Strategy strategy : order) {
      buf.append(String.format("%-24s %d%n", strategy, HITS[strategy.ordinal()].get()));
    }
    return buf.toString();
  }

  /**
   * Evaluate the limit for the given limit data.
   *
   * @param expr
   * @param data the limits data definition
   * @param engine
   * @return {@link S#NIL} if no limit could be found
   */
  private static IExpr evalLimit(IExpr evaledExpr, LimitData data, EvalEngine engine) {
    if (++LIMIT_STEPS.get()[0] > MAX_LIMIT_STEPS) {
      return F.NIL;
    }
    final ISymbol symbol = data.variable();
    final IExpr limitValue = data.limitValue();

    // Android-changed: do not use shared EvalEngine
    if (engine == null) {
      engine = EvalEngine.get();
    }

    IExpr branched = branchSwitchForm(evaledExpr, data, engine);
    if (branched.isPresent()) {
      return evalLimit(branched, data, engine);
    }

    // Limit[RootSum[f, g], x -> x0] with finite x0 and a root polynomial f free of x is the direct
    // substitution RootSum[f, g /. x -> x0]; this is what Integrate uses to evaluate a RootSum
    // antiderivative at the bounds of a definite integral.
    IExpr rootSumLimit = limitRootSum(evaledExpr, data, engine);
    if (rootSumLimit.isPresent()) {
      return hit(Strategy.ROOT_SUM, rootSumLimit);
    }

    if (evaledExpr.isFunctionID(ID.GammaRegularized, ID.BetaRegularized)
        && limitValue.isDirectedInfinity()) {
      final IExpr distribution = regularizedLimit((IAST) evaledExpr, data, engine);
      if (distribution.isPresent()) {
        return distribution;
      }
    }

    if (data.direction() == Direction.TWO_SIDED && !limitValue.isDirectedInfinity()) {
      return hit(Strategy.TWO_SIDED, evalLimitTwoSided(evaledExpr, data, engine));
    }

    // One traversal computes every feature flag the gates below test - re-running a full
    // .has() scan per gate made each evalLimit recursion pay for a dozen tree walks.
    LimitFeatures features = LimitFeatures.refresh(null, evaledExpr, symbol);

    // Jump-discontinuous functions (Floor, Ceiling, Round, Sign, UnitStep, Mod, ...) are constant
    // or continuous on each side of a jump, so a DIRECTIONAL limit is the value on the approached
    // side - not the value AT the point, which is what the direct substitution further down
    // returns. Replace every such sub-expression by its one-sided value up front; the TWO_SIDED
    // case above then reports Indeterminate whenever the two sides disagree.
    // KroneckerDelta and DiscreteDelta are zero everywhere except at a single point, so wherever
    // their argument depends on the limit variable they are eventually zero as it is approached -
    // a removable discontinuity whose limit is 0, not the spike value 1 that substitution reports.
    // SawtoothWave is the fractional part, so hand it to the step-function machinery below.
    // Tan(Pi*Floor(x)) and Sec(Pi*Round(x)) are taken at integers and have no poles.
    final EvalEngine deltaEngine = engine;
    IExpr deltaRewritten = F.subst(evaledExpr, sub -> {
      if (sub.isAST1() && !sub.first().isFree(symbol, true)) {
        if (sub.isAST(S.KroneckerDelta, 2) || sub.isAST(S.DiscreteDelta, 2)
            || sub.isAST(S.DiracDelta, 2) && hasNoZeroNear(sub.first(), data, deltaEngine)) {
          return F.C0;
        }
        if (sub.isAST(S.SawtoothWave, 2)) {
          return F.Subtract(sub.first(), F.Floor(sub.first()));
        }
        if (sub.isSin() || sub.isCos() || sub.isAST(S.Tan, 2) || sub.isAST(S.Sec, 2)) {
          return trigOfStepFunction((IAST) sub, EvalEngine.get());
        }
      }
      return F.NIL;
    });
    if (deltaRewritten.isPresent() && !deltaRewritten.equals(evaledExpr)) {
      evaledExpr = engine.evalQuiet(deltaRewritten);
      features = LimitFeatures.refresh(features, evaledExpr, symbol);
    }

    // Log, Arg, a fractional power or ArcTan(u, v) whose argument approaches the negative real
    // axis from one side has the value on that side of the branch cut, not the principal value
    // which substitution returns: Log(-3+I*y) for y -> 0 from below is Log(3)-I*Pi.
    if (data.direction() != Direction.TWO_SIDED && !limitValue.isDirectedInfinity()) {
      final IExpr reflected = reflectedLogIntegrals(evaledExpr, data, engine);
      if (reflected.isIndeterminate()) {
        // the limit isn't found
        return F.NIL;
      }
      if (reflected.isPresent()) {
        evaledExpr = engine.evalQuiet(reflected);
        features = LimitFeatures.refresh(features, evaledExpr, symbol);
      }
      final IExpr exponential = logIntegralAtZero(evaledExpr, data, engine);
      if (exponential.isPresent()) {
        return exponential;
      }
      IExpr cutRewritten = cutSideNextTo(evaledExpr, symbol, limitValue, data.direction(), engine);
      if (cutRewritten.isPresent()) {
        evaledExpr = engine.evalQuiet(cutRewritten);
        features = LimitFeatures.refresh(features, evaledExpr, symbol);
      }
    }

    if (limitValue.isInfinity() || limitValue.isNegativeInfinity()) {
      final IExpr reflected =
          offTheCutAtInfinity(evaledExpr, symbol, limitValue.isInfinity(), engine);
      if (reflected.isPresent()) {
        evaledExpr = engine.evalQuiet(reflected);
        features = LimitFeatures.refresh(features, evaledExpr, symbol);
      }
    }

    if (data.direction() == Direction.FROM_BELOW && !limitValue.isDirectedInfinity()
        && hasParametricLog(evaledExpr, symbol)) {
      final IExpr fromAbove = parametricLogFromBelow(evaledExpr, symbol, limitValue, engine);
      if (fromAbove.isPresent()) {
        return fromAbove;
      }
    }

    if (features.stepFunction) {
      IExpr stepRewritten = hit(Strategy.STEP_FUNCTION, stepFunctionRewrite(evaledExpr, data, engine));
      if (stepRewritten.isPresent()) {
        evaledExpr = stepRewritten;
        features = LimitFeatures.refresh(features, evaledExpr, symbol);
      }
    }

    if (features.stepFunction) {
      IExpr squeezed = stepSqueeze(evaledExpr, data, engine);
      if (squeezed.isPresent()) {
        return squeezed;
      }
    }

    // Max/Min is eventually EQUAL to whichever argument dominates near the limit point, so replace
    // it by that argument. Without this, x*Max(1/x,2/x,3/x) substitutes to Infinity*0 ->
    // Indeterminate and the series machinery differentiates Max as an unknown smooth function
    // (Derivative(0,0,1)[Max][0,0,0] terms). Only fires when EVERY argument comparison is
    // decidable, so crossing arguments (Max(Sin(x),Cos(x))) keep their current behaviour.
    if (features.maxMin) {
      IExpr maxMinRewritten = hit(Strategy.MAX_MIN, maxMinRewrite(evaledExpr, data, engine));
      if (maxMinRewritten.isPresent()) {
        evaledExpr = maxMinRewritten;
        features = LimitFeatures.refresh(features, evaledExpr, symbol);
      }
    }

    if (features.oscillator && evaledExpr.has(Limit::isTrigWithPoles, true)) {
      final IExpr rational = trigPoles(evaledExpr, data, engine);
      if (rational.isPresent()) {
        return rational.isIndeterminate() ? rational : evalLimit(rational, data, engine);
      }
    }

    // --- OSCILLATING SPECIAL FUNCTIONS AT NEGATIVE INFINITY ---
    // Gamma, Factorial, and PolyGamma have poles at every negative integer.
    // As they approach -Infinity, they oscillate wildly and their limits are Indeterminate.
    // Sin and Cos oscillate without bound as their argument approaches ±Infinity.
    // We must intercept them here to prevent the series evaluator from endlessly
    // differentiating them into a fractal recursion explosion.
    if (features.oscillator && evaledExpr.isTimes()
        && (limitValue.isInfinity() || limitValue.isNegativeInfinity())) {
      final IExpr divergent = boundedFactorsLimit((IAST) evaledExpr, data, engine);
      if (divergent.isPresent()) {
        return divergent;
      }
    }
    boolean hasOscillatingSpecial =
        features.oscillator && !hasBoundedTrigArguments(evaledExpr, symbol, limitValue, engine)
            && isOscillatingSpecial(evaledExpr, symbol, limitValue, data);
    if (hasOscillatingSpecial) {
      if (limitValue.isInfinity() || limitValue.isNegativeInfinity()) {
        final IExpr cancelled = sineDifferenceLimit(evaledExpr, data, engine);
        if (cancelled.isPresent()) {
          return cancelled;
        }
      }
      count(Strategy.OSCILLATING_SPECIAL);
      return S.Indeterminate;
    }
    if (features.stepFunction && limitValue.isDirectedInfinity()
        && hasOscillatingJump(evaledExpr, data, engine)) {
      return F.NIL;
    }

    if (features.absOrSign && limitValue.isInfinity()) {
      evaledExpr = F.subst(evaledExpr, x -> {
        if (x.isAbs() && x.first().equals(data.variable())) {
          return data.variable();
        }
        if (x.isAST(S.Sign, 2) && x.first().equals(data.variable())) {
          return F.C1;
        }
        return F.NIL;
      });
      features = LimitFeatures.refresh(features, evaledExpr, symbol);
    } else if (features.absOrSign && limitValue.isNegativeInfinity()) {
      evaledExpr = F.subst(evaledExpr, x -> {
        if (x.isAbs() && x.first().equals(data.variable())) {
          return data.variable().negate();
        }
        if (x.isAST(S.Sign, 2) && x.first().equals(data.variable())) {
          return F.CN1;
        }
        return F.NIL;
      });
      features = LimitFeatures.refresh(features, evaledExpr, symbol);
    }

    if (limitValue.isInfinity() || limitValue.isNegativeInfinity()) {
      final IExpr realArguments = withRealTrigArguments(evaledExpr, symbol, engine);
      if (realArguments.isPresent()) {
        return evalLimit(engine.evalQuiet(realArguments), data, engine);
      }
    }

    // Hyperbolic functions (Cosh/Sinh/Tanh/...) confuse the downstream +/-Infinity heuristics
    // (e.g. 2*Cosh(x)*E^x -> Indeterminate, which also poisons signInf and the Gruntz fallback).
    // At an infinite limit, rewrite them to exponentials up front and retry via a recursive
    // evalLimit on the expanded form (2*Cosh(x)*E^x -> E^(2*x)+1 -> Infinity). Only adopt the
    // result if it fully resolves, so cases the normal path already handles fall through
    // unchanged; the one-shot HYPERBOLIC_EXP_RETRY guard keeps the single rewrite loop-proof.
    // Only the oscillation cases (argument depends on the limit variable) need the exp
    // rewrite; a hyperbolic CONSTANT like Sinh(1) (from e.g. 3*Sin(I)) must stay intact
    // (issue #42: y*3*Sin(I)*x) - see LimitFeatures.hyperbolicVar.
    if (!HYPERBOLIC_EXP_RETRY.get() && (limitValue.isInfinity() || limitValue.isNegativeInfinity())
        && features.hyperbolicVar) {
      if (evaledExpr.isTimes()) {
        IExpr split = saturatedFactorsLimit((IAST) evaledExpr, data, engine);
        if (split.isPresent()) {
          return hit(Strategy.TIMES_LIMIT, split);
        }
      }
      // targeted hyperbolic->exponential rewrite: TrigToExp would ALSO turn circular trig in
      // the same expression into complex I-exponentials, which the adoption guards then have
      // to reject at full cost
      IExpr expForm = engine.evalQuiet(
          F.ExpandAll(LimitGruntz.expandHyperbolics(evaledExpr, engine, data.variable())));
      if (expForm.isPresent() && !expForm.equals(evaledExpr)) {
        HYPERBOLIC_EXP_RETRY.set(Boolean.TRUE);
        try {
          IExpr hypTemp = evalLimit(expForm, data, engine);
          if (hypTemp.isPresent() && hypTemp.isFree(S.Limit) && hypTemp.isIndeterminateFree()) {
            return hit(Strategy.HYPERBOLIC_RETRY, hypTemp);
          }
        } finally {
          HYPERBOLIC_EXP_RETRY.set(Boolean.FALSE);
        }
      }
    }

    IExpr result = engine.evalQuiet(evaledExpr);
    if (result.isNumericFunction(true)) {
      return result;
    }
    if (!result.isIndeterminate()) {
      evaledExpr = result;
    }
    if (result.isFree(data.variable(), true)) {
      // Limit[a_,sym->lim] -> a
      return evaledExpr;
    }
    if (result.equals(data.variable())) {
      // Limit[x_,x_->lim] -> lim
      return limitValue;
    }
    if (DEBUG) {
      System.out.println("Evaluating limit of " + evaledExpr + " as " + data.variable()
          + " approaches " + limitValue);
    }

    if (evaledExpr.isTimes()) {
      IExpr powers = variablePowersLimit((IAST) evaledExpr, data, engine);
      if (powers.isPresent()) {
        return hit(Strategy.POWER_LIMIT, powers);
      }
      IExpr elliptic = ellipticFactorsLimit((IAST) evaledExpr, data, engine);
      if (elliptic.isPresent()) {
        return hit(Strategy.TIMES_LIMIT, elliptic);
      }
    }

    if (limitValue.isInfinity() && (evaledExpr.isTimes() || evaledExpr.isPower())) {
      IExpr dominant = dominantExponentialLimit(evaledExpr, data, engine);
      if (dominant.isPresent()) {
        return hit(Strategy.DOMINANT_EXPONENTIAL, dominant);
      }
    }

    // LEADING TERM FAST PATH.
    // Normalize the approach to t -> 0+ and read the limit off the leading term c*t^e: zero for
    // e > 0, the coefficient for e == 0, a signed infinity for e < 0. This is SymPy's Limit.doit
    // fast path, and it is exact - the primitive declines rather than guessing, so a result here
    // is authoritative and the heuristic cascade below can be skipped. Piecewise, step and
    // oscillating shapes are excluded: they are not described by a single asymptotic expression
    // at the limit point, and the rewrites above own those cases.
    final boolean regularAtInfinity =
        (limitValue.isInfinity() || limitValue.isNegativeInfinity())
            && hasFiniteArgumentsAtInfinity(evaledExpr, symbol, limitValue.isNegativeInfinity(),
                engine);
    if (!features.piecewise && !features.stepFunction && (!features.oscillator || regularAtInfinity
        || (features.struve && !limitValue.isDirectedInfinity())
        || hasBoundedTrigArguments(evaledExpr, symbol, limitValue, engine))) {
      // the flag belongs to this limit: nested limits save and restore it around their own pass
      boolean outerDeclined = LeadTerm.seriesDeclined();
      LeadTerm.resetSeriesDeclined();
      IExpr leadingTermResult;
      boolean seriesDeclined;
      try {
        leadingTermResult = leadingTermLimit(evaledExpr, data, engine);
        seriesDeclined = LeadTerm.seriesDeclined();
      } finally {
        LeadTerm.restoreSeriesDeclined(outerDeclined);
      }
      if (leadingTermResult.isPresent()) {
        // the coefficients of a sum with parameters may cancel a common factor: a sum of quotients
        // by a-b can have a value at a==b
        return hit(Strategy.LEADING_TERM, leadingTermResult.isNumericFunction(true)
            ? leadingTermResult
            : togetherIfSmaller(leadingTermResult, engine));
      }
      // The structural leading terms cancelled, as in the remainder f - Normal(Series(f, ...)) of
      // a Taylor polynomial. Only a series expansion finds the leading term then, and the
      // heuristics below - L'Hopital on such a difference - can take seconds before the last
      // resort series retry gets its turn. Expand at once at a finite limit point, and at infinity
      // if all functions are regular there.
      if (seriesDeclined && !SERIES_LIMIT_RETRY.get()
          && (regularAtInfinity || (data.direction() != Direction.TWO_SIDED
              && limitValue.isNumericFunction() && !limitValue.isDirectedInfinity()))) {
        SERIES_LIMIT_RETRY.set(Boolean.TRUE);
        try {
          IExpr seriesResult = seriesLeadingTermLimit(evaledExpr, data, engine);
          if (seriesResult.isPresent()) {
            return hit(Strategy.SERIES_FIRST, seriesResult);
          }
        } finally {
          SERIES_LIMIT_RETRY.set(Boolean.FALSE);
        }
      }
    }

    if (features.trigVar && evaledExpr.isTimes()
        && (limitValue.isInfinity() || limitValue.isNegativeInfinity())) {
      // the exponentials of (2+x^2/E^x)*x*Sin(3/x) don't matter
      IExpr split = saturatedFactorsLimit((IAST) evaledExpr, data, engine);
      if (split.isPresent()) {
        return hit(Strategy.TIMES_LIMIT, split);
      }
    }

    // Certain shapes starve the L'Hopital heuristics while the Gruntz algorithm resolves
    // them in about a second when it can and fails fast when it cannot - consult Gruntz FIRST
    // for exactly those (see isGruntzFirstShape), but only at the TOP level: the algorithm's
    // own sub-limits re-entering this gate multiply the cost combinatorially (observed
    // 1s -> 49s). This must run BEFORE the substitution fast paths below: limitInfinityZero's
    // argument-limit already starts the L'Hopital burn (observed on thesis 8.20's
    // E^(log-nest ratio)).
    features = LimitFeatures.refresh(features, evaledExpr, symbol);
    if ((limitValue.isInfinity() || limitValue.isNegativeInfinity()) && !LimitGruntz.isActive()
        && !LimitGruntz.isInGruntzSeries() && features.gruntzFirstShape()
        && evaledExpr.isNumericFunction(new VariablesSet(evaledExpr))) {
      IExpr gruntzFirst =
          LimitGruntz.evaluateLimit(evaledExpr, symbol, limitValue, data.direction(), engine);
      if (gruntzFirst.isPresent() && gruntzFirst.isFree(S.Limit)
          && gruntzFirst.isIndeterminateFree() && !hasNestedDirectedInfinity(gruntzFirst)) {
        return hit(Strategy.GRUNTZ_FIRST, gruntzFirst);
      }
    }

    if (limitValue.isNumericFunction(true) && !features.piecewise) {
      IExpr temp = evalReplaceAll(evaledExpr, data, engine);
      if (temp.isPresent()) {
        return hit(Strategy.REPLACE_ALL, temp);
      }
    } else if ((limitValue.isInfinity() || limitValue.isNegativeInfinity()) && evaledExpr.isAST()
        && evaledExpr.size() > 1) {
      if (limitValue.isInfinity() || limitValue.isNegativeInfinity()) {
        IExpr temp = evalReplaceAll(evaledExpr, data, engine);
        if (temp.isNumericFunction(true) && temp.isFree(S.Piecewise, true)) {
          // a condition which can't be decided at infinity leaves a Piecewise
          return hit(Strategy.REPLACE_ALL, temp);
        }
        if (evaledExpr.isNumericFunction(data.variable()) && evaledExpr.size() > 1
            && !evaledExpr.isPlusTimesPower() && !evaledExpr.isAST(S.Piecewise)) {
          temp = limitNumericFunctionArgs((IAST) evaledExpr, data, engine);
          if (temp.isPresent()) {
            return hit(Strategy.NUMERIC_FUNCTION_ARGS, temp);
          }
        }
      }
      IExpr temp = limitInfinityZero((IAST) evaledExpr, data, (IAST) limitValue);
      if (temp.isPresent()) {
        return hit(Strategy.INFINITY_ZERO, temp);
      }
    }

    // Large "0 * Infinity" style forms (e.g. issue #1420) can drive the naive limit heuristics
    // and the Gruntz algorithm into a combinatorial explosion, while an algebraic Simplify
    // reduces them to a form whose limit resolves directly. Once the cheap fast paths above
    // have declined, retry on a simplified form when it is strictly smaller; the strict
    // leaf-count decrease guarantees this recursion terminates. Never Simplify when a
    // circular trig function of the limit variable is present: Simplify then runs
    // TrigSimplifyFu/TrigExpand whose output explodes combinatorially even for small inputs
    // (TimeConstrained cannot cut it - it degrades to a plain evaluation in
    // TIMECONSTRAINED_NO_THREAD mode), e.g. the Sin(n*ansatz) Taylor remainders produced by
    // AsymptoticRSolveValue ground for minutes here; the oscillation logic handles trig.
    if (evaledExpr.isAST() && evaledExpr.leafCount() > LIMIT_SIMPLIFY_LEAFCOUNT
        && !LimitFeatures.refresh(features, evaledExpr, symbol).trigVar) {
      IExpr simplified = engine.evalQuiet(F.Simplify(evaledExpr));
      if (simplified.isPresent() && !simplified.equals(evaledExpr)
          && simplified.leafCount() < evaledExpr.leafCount()) {
        return hit(Strategy.SIMPLIFY_RETRY, evalLimit(simplified, data, engine));
      }
    }

    IExpr temp = evalLimitAST(evaledExpr, limitValue, data, engine);
    // Return early if the limit heuristically found a definitive mathematical form
    // including correctly determined Indeterminate bounds (e.g. from branch cuts).
    // A result with a DirectedInfinity nested inside a function argument (e.g. the naive
    // termwise sum Infinity-Log(Infinity+a)) is NOT definitive - let the fallbacks run.
    if (temp.isPresent() && temp.isFree(S.Limit) && temp.isIndeterminateFree()
        && !hasNestedDirectedInfinity(temp)) {
      return hit(Strategy.AST_DISPATCH, temp);
    }

    // 2. If heuristics failed (NIL) OR returned an unresolved Limit or infinity-junk,
    // intercept it and fall back to advanced methods.
    if (temp.isNIL() || !temp.isFree(S.Limit) || !temp.isIndeterminateFree()
        || hasNestedDirectedInfinity(temp)) {

      IExpr expandedExpr = engine.evalQuiet(F.ExpandAll(evaledExpr));
      if (expandedExpr.isPresent() && !expandedExpr.equals(evaledExpr)) {
        IExpr expTemp = evalLimitAST(expandedExpr, limitValue, data, engine);
        if (expTemp.isPresent() && expTemp.isFree(S.Limit) && !hasNestedDirectedInfinity(expTemp)) {
          return hit(Strategy.EXPAND_ALL_RETRY, expTemp);
        }
      }

      // Free symbolic parameters (e.g. Limit(E^x/(a+E^x), x->Infinity)) are legal for the
      // Gruntz algorithm - treat every symbol as a numeric constant when gating.
      if (evaledExpr.isNumericFunction(new VariablesSet(evaledExpr))) {
        IExpr gruntzResult = LimitGruntz.evaluateLimit(evaledExpr, data.variable(),
            data.limitValue(), data.direction(), engine);

        if (gruntzResult.isPresent() && gruntzResult.isFree(S.Limit)) {
          return hit(Strategy.GRUNTZ_LAST, togetherIfSmaller(gruntzResult, engine));
        }
        if (gruntzResult.isPresent() && temp.isNIL()) {
          return hit(Strategy.GRUNTZ_LAST, gruntzResult);
        }
      }
    }
    if (temp.isPresent()) {
      return temp;
    }
    return F.NIL;
  }

  /**
   * A limit result is junk when a {@link S#DirectedInfinity} ended up nested inside the argument of
   * a non-arithmetic function - e.g. the naive termwise sum <code>Infinity-Log(Infinity+a)</code> -
   * rather than standing alone or inside a top-level sum/product. Such results must not be accepted
   * as definitive; the Gruntz fallback usually resolves them properly. Structural containers (List,
   * Interval, ConditionalExpression) that legitimately carry infinities are exempt, and so is the
   * <code>x-&gt;Infinity</code> of a limit which is still to be taken.
   */
  private static boolean hasNestedDirectedInfinity(IExpr result) {
    if (result.isFree(S.DirectedInfinity)) {
      return false;
    }
    boolean nested = hasNestedDirectedInfinityImpl(result);
    if (nested) {
      count(Strategy.NESTED_INFINITY_REJECT);
    }
    return nested;
  }

  /** The time for a result which is accepted only if numeric values confirm it. */
  private static final long UNCONFIRMED_MILLIS = 5000L;

  private static boolean isFiniteLimit(IExpr value) {
    return value.isFree(S.Limit, true) && value.isIndeterminateFree()
        && value.isFree(S.DirectedInfinity, true);
  }

  private static boolean isHankel(IExpr e) {
    return e.isAST(S.HankelH1, 3) || e.isAST(S.HankelH2, 3);
  }

  private static boolean hasNestedDirectedInfinityImpl(IExpr result) {
    if (!result.isAST() || result.isAST(S.Limit)) {
      return false;
    }
    final IAST ast = (IAST) result;
    if (!ast.isPlus() && !ast.isTimes() && !ast.isDirectedInfinity() && !ast.isList()
        && !ast.isInterval() && !ast.isIntervalData() && !ast.isAST(S.ConditionalExpression)
        && ast.exists(arg -> !arg.isFree(S.DirectedInfinity))) {
      return true;
    }
    return hasNestedDirectedInfinityImpl(ast.head())
        || ast.exists(arg -> hasNestedDirectedInfinityImpl(arg));
  }

  /**
   * Feature flags of one expression, computed in a SINGLE traversal (heads included, mirroring
   * <code>has(..., true)</code> semantics). {@link #evalLimit} consults up to a dozen structural
   * gates per recursion - as separate <code>.has()</code> scans they each re-walked the whole tree;
   * this class walks it once and the gates test booleans. {@link #refresh} rescans only when the
   * expression object actually changed.
   */
  private static final class LimitFeatures {
    /** The expression the flags were computed for (identity comparison in {@link #refresh}). */
    final IExpr source;

    /** Floor/Ceiling/Round/Sign/UnitStep/IntegerPart/FractionalPart/Mod/Quotient present. */
    boolean stepFunction;
    /** Max/Min depending on the limit variable present. */
    boolean maxMin;
    /**
     * A head {@link #isOscillatingSpecial} cares about is present (trig, Gamma-family poles,
     * Airy/Bessel/Struve, Zeta, Factorial2).
     */
    boolean oscillator;
    /** a Struve function: it oscillates at infinity, at a finite point it has a leading term */
    boolean struve;
    /** A hyperbolic function whose argument depends on the limit variable is present. */
    boolean hyperbolicVar;
    /** Abs or Sign present (gates the Abs(x)/Sign(x) substitutions at +-Infinity). */
    boolean absOrSign;
    /** A power f(x)^g(x) with variable, non-E, trig-free base and variable exponent. */
    boolean varPower;
    /** A Log of a variable-dependent sum with a nested Log (thesis 8.19/8.20 log-nests). */
    boolean logNest;
    /** An E^f with variable, Log-bearing, trig-free exponent (thesis 8.9 towers). */
    boolean expLog;
    /** Gamma/LogGamma/Factorial/Pochhammer/PolyGamma present. */
    boolean gammaFamily;
    /** A circular trig function depending on the limit variable is present. */
    boolean trigVar;
    /** The Piecewise symbol occurs (any position, including as a head). */
    boolean piecewise;

    private LimitFeatures(IExpr expr, ISymbol variable) {
      this.source = expr;
      scan(expr, variable);
    }

    /** Rescan only when <code>expr</code> is not the object <code>current</code> was built on. */
    static LimitFeatures refresh(LimitFeatures current, IExpr expr, ISymbol variable) {
      return (current != null && current.source == expr) ? current
          : new LimitFeatures(expr, variable);
    }

    /**
     * The expression shapes consulted with the Gruntz algorithm BEFORE the general machinery at an
     * infinite limit point (top level only - see the caller in {@link #evalLimit}):
     *
     * <ul>
     * <li>a power <code>f(x)^g(x)</code> with a variable base (not <code>E</code>) and variable
     * exponent - drives the L'Hopital heuristics into an unbounded derivative explosion
     * (<code>(1+1/x)^(x^2)</code> burned whole time budgets). Oscillatory bases like
     * <code>(Sin(1/x)/2)^(1/x^2)</code> belong to the envelope machinery; the Gruntz mrv/rewrite
     * chain grinds on them.</li>
     * <li>log-nests like <code>Log(Log(x)+Log(Log(x)))</code> (thesis 8.19/8.20) - equally starve
     * the L'Hopital heuristics while Gruntz handles them via repeated moveup. Gamma-family
     * expressions are excluded: their Stirling preprocessing produces log-sums that route better
     * through the established Gamma pipeline.</li>
     * <li>exponential towers <code>E^f</code> with a Log-bearing exponent (thesis 8.9's
     * <code>Log(x)^2*E^(Sqrt(Log(x))*...)/Sqrt(x)</code>) - sit between power growth classes; the
     * heuristic Times path collapses them to Indeterminate via <code>oo*oo*0</code>. Same
     * Gamma-family exclusion.</li>
     * </ul>
     * A variable power next to a Gamma-family function is excluded as well: the mrv set of a
     * Gamma comes from its Stirling form, but the rewritten expression keeps the Gamma, so
     * <code>x*(Gamma(x)*E^x*x^(1/2-x)/Sqrt(2*Pi)-1)</code> came out as <code>Infinity</code>.
     */
    boolean gruntzFirstShape() {
      return (varPower || logNest || expLog) && !gammaFamily;
    }

    private void scan(IExpr expr, ISymbol variable) {
      if (expr == S.Piecewise) {
        piecewise = true;
      }
      if (!expr.isAST()) {
        return;
      }
      IAST ast = (IAST) expr;
      IExpr head = ast.head();
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Floor:
          case ID.Ceiling:
          case ID.Round:
          case ID.UnitStep:
          case ID.HeavisideTheta:
          case ID.IntegerPart:
          case ID.FractionalPart:
          case ID.Mod:
          case ID.Quotient:
            stepFunction = true;
            break;
          case ID.Sign:
            stepFunction = true;
            absOrSign = true;
            break;
          case ID.Abs:
            absOrSign = true;
            break;
          case ID.Max:
          case ID.Min:
            if (!maxMin && !ast.isFree(variable, true)) {
              maxMin = true;
            }
            break;
          case ID.Gamma:
          case ID.LogGamma:
          case ID.Factorial:
          case ID.PolyGamma:
            gammaFamily = true;
            oscillator = true;
            break;
          case ID.Pochhammer:
            gammaFamily = true;
            break;
          case ID.Factorial2:
          case ID.Zeta:
          case ID.AiryAi:
          case ID.AiryBi:
          case ID.BesselJ:
          case ID.BesselY:
            oscillator = true;
            break;
          case ID.StruveH:
          case ID.StruveL:
            oscillator = true;
            struve = true;
            break;
          case ID.Sin:
          case ID.Cos:
          case ID.Tan:
          case ID.Cot:
          case ID.Sec:
          case ID.Csc:
            oscillator = true;
            if (!trigVar && !ast.isFree(variable, true)) {
              trigVar = true;
            }
            break;
          case ID.Sinh:
          case ID.Cosh:
          case ID.Tanh:
          case ID.Coth:
          case ID.Sech:
          case ID.Csch:
            if (!hyperbolicVar && ast.argSize() >= 1 && !ast.arg1().isFree(variable, true)) {
              hyperbolicVar = true;
            }
            break;
          case ID.Power:
            if (ast.argSize() == 2) {
              IExpr base = ast.base();
              IExpr exponent = ast.exponent();
              if (base == S.E) {
                if (!expLog && !exponent.isFree(variable, true)
                    && exponent.has(t -> t.isLog(), true)
                    && exponent.isFree(
                        t -> t.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc),
                        true)) {
                  expLog = true;
                }
              } else if (!varPower && !base.isFree(variable, true)
                  && !exponent.isFree(variable, true) && base.isFree(
                      t -> t.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc), true)) {
                varPower = true;
              }
            }
            break;
          case ID.Log:
            if (!logNest && ast.argSize() == 1) {
              IExpr arg = ast.arg1();
              if (arg.isPlus() && !arg.isFree(variable, true)
                  && ((IAST) arg).exists(a -> a.has(s -> s.isLog(), true))) {
                logNest = true;
              }
            }
            break;
          default:
            break;
        }
      }
      scan(head, variable);
      for (int i = 1; i <= ast.argSize(); i++) {
        scan(ast.get(i), variable);
      }
    }
  }

  /**
   * Special-function presence flags for {@link #evaluateLimit(IExpr, IAST, Direction, EvalEngine)}
   * - one traversal instead of one <code>.has()</code> scan per gate (Ei shifts, Ei near zero, Erfc
   * asymptotics, Gamma-family/HarmonicNumber pipeline).
   */
  private static final class SpecialFunctionFeatures {
    /** ExpIntegralEi with a Plus argument (Gamma-shift pipeline at +-Infinity). */
    boolean eiShiftArg;
    /** ExpIntegralEi whose argument depends on the limit variable (near-0 series). */
    boolean eiVarArg;
    /** Erfc whose argument depends on the limit variable (asymptotic expansion). */
    boolean erfcVarArg;
    /** Gamma-family function or one-argument HarmonicNumber present. */
    boolean gammaOrHarmonic;
    /**
     * Binomial(u, m) or FactorialPower(u, m): with an integer m a product of linear terms, with an
     * m which depends on the variable a quotient of Gamma functions.
     */
    boolean factorialPower;

    SpecialFunctionFeatures(IExpr expr, ISymbol variable) {
      scan(expr, variable);
    }

    private void scan(IExpr expr, ISymbol variable) {
      if (!expr.isAST()) {
        return;
      }
      IAST ast = (IAST) expr;
      IExpr head = ast.head();
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.ExpIntegralEi:
            if (ast.argSize() == 1) {
              if (ast.arg1().isPlus()) {
                eiShiftArg = true;
              }
              if (!eiVarArg && !ast.arg1().isFree(variable, true)) {
                eiVarArg = true;
              }
            }
            break;
          case ID.CosIntegral:
          case ID.CoshIntegral:
            // the same logarithmic branch point at 0 as Ei
            if (!eiVarArg && ast.argSize() == 1 && !ast.arg1().isFree(variable, true)) {
              eiVarArg = true;
            }
            break;
          case ID.Erfc:
            if (!erfcVarArg && ast.argSize() == 1 && !ast.arg1().isFree(variable, true)) {
              erfcVarArg = true;
            }
            break;
          case ID.ExpIntegralE:
            // expanded at infinity by the same strategy as Erfc
            if (!erfcVarArg && ast.argSize() == 2 && !ast.arg2().isFree(variable, true)) {
              erfcVarArg = true;
            }
            break;
          case ID.Factorial:
          case ID.Gamma:
          case ID.LogGamma:
          case ID.Pochhammer:
          case ID.PolyGamma:
          case ID.Hyperfactorial:
            gammaOrHarmonic = true;
            break;
          case ID.HarmonicNumber:
            if (ast.argSize() == 1) {
              gammaOrHarmonic = true;
            }
            break;
          case ID.Binomial:
          case ID.FactorialPower:
            if (ASTSeriesData.isFactorialPower(ast) && !ast.arg1().isFree(variable, true)
                || ast.isAST2() && !ast.arg2().isFree(variable, true)) {
              factorialPower = true;
            }
            break;
          default:
            break;
        }
      }
      scan(head, variable);
      for (int i = 1; i <= ast.argSize(); i++) {
        scan(ast.get(i), variable);
      }
    }
  }

  /**
   * Resolve a limit through the leading-term primitive.
   *
   * <p>
   * The problem is rewritten so the approach is always <code>t -&gt; 0+</code>, which folds the
   * direction into the substitution and so needs no parity correction afterwards, and the answer is
   * read off the leading term. {@link LeadTerm} is a closed recursion - it never calls back into
   * this evaluator - so this cannot loop through the Limit/Series/Limit cycle that the heuristics
   * below have to guard against with one-shot flags.
   *
   * @return the limit, or {@link F#NIL} when the primitive declines
   */
  /**
   * The leading-term route with the series fallback enabled, for the last-resort retry. Identical
   * to {@link #leadingTermLimit} except that {@link LeadTerm} may expand a series when the
   * structural analysis cancels to zero.
   */
  private static IExpr seriesLeadingTermLimit(IExpr expr, LimitData data, EvalEngine engine) {
    if (data.direction() == Direction.TWO_SIDED && !data.limitValue().isInfinity()
        && !data.limitValue().isNegativeInfinity()) {
      // A two-sided limit is the common value of the two one-sided ones, and only when they agree.
      // Taking one side and reporting it would turn every genuine jump into a definite answer -
      // Abs(x)/x at 0 would come back as 1 rather than Indeterminate.
      IExpr fromAbove = seriesLeadingTermLimit(expr,
          new LimitData(data.variable(), data.limitValue(), data.rule(), Direction.FROM_ABOVE),
          engine);
      if (fromAbove.isNIL()) {
        return F.NIL;
      }
      IExpr fromBelow = seriesLeadingTermLimit(expr,
          new LimitData(data.variable(), data.limitValue(), data.rule(), Direction.FROM_BELOW),
          engine);
      return fromAbove.equals(fromBelow) ? fromAbove : F.NIL;
    }
    LeadTerm.Normalized normalized = normalize(expr, data);
    if (normalized == null) {
      return F.NIL;
    }
    Lead lead = LeadTerm.leadTerm(normalized.expr(), normalized.t(), engine);
    if (lead == null) {
      return F.NIL;
    }
    IExpr result = LeadTerm.limitFromLead(lead, engine);
    if (isCleanLimit(result, normalized.t())) {
      // A series coefficient arrives as the raw sum the expansion produced, so a symbolic answer
      // can be correct but unreduced - the n/2 of the case above comes out as
      // n - n/(2(1+n)) - n^2/(2(1+n)). Reduce over a common denominator; the value is unchanged.
      if (!result.isNumber()) {
        IExpr reduced = engine.evalQuiet(F.Together(result));
        if (reduced.isPresent() && reduced.isFree(S.Limit) && reduced.isIndeterminateFree()) {
          return reduced;
        }
      }
      return result;
    }
    return F.NIL;
  }

  private static IExpr leadingTermLimit(IExpr expr, LimitData data, EvalEngine engine) {
    IExpr limitValue = data.limitValue();
    if (limitValue.isDirectedInfinity() && !limitValue.isInfinity()
        && !limitValue.isNegativeInfinity()) {
      return F.NIL; // a directed infinity off the real axis is not a t -> 0+ approach
    }
    if (data.direction() == Direction.TWO_SIDED && !limitValue.isInfinity()
        && !limitValue.isNegativeInfinity()) {
      // the two-sided splitter above owns this case and compares both one-sided results
      return F.NIL;
    }
    LeadTerm.Normalized normalized = normalize(expr, data);
    if (normalized == null) {
      return F.NIL;
    }
    IExpr result = LeadTerm.structuralLimit(normalized.expr(), normalized.t(), engine);
    return isCleanLimit(result, normalized.t()) ? result : F.NIL;
  }

  /**
   * Rewrite the limit of <code>expr</code> as a limit <code>t -&gt; 0+</code>.
   *
   * @return <code>null</code> if the limit point can not be normalized
   */
  private static LeadTerm.Normalized normalize(IExpr expr, LimitData data) {
    return LeadTerm.normalize(expr, data.variable(), data.limitValue(),
        data.direction() == Direction.FROM_BELOW);
  }

  /**
   * Is <code>result</code> a usable limit: present, free of the normalized variable <code>t</code>
   * and of unevaluated <code>Limit</code> and <code>Indeterminate</code>?
   */
  private static boolean isCleanLimit(IExpr result, IExpr t) {
    return result.isPresent() && result.isFree(t) && result.isFree(S.Limit)
        && result.isIndeterminateFree();
  }

  /**
   * The expression without the terms in its sums whose constant coefficients add up to zero without
   * evaluating to <code>0</code>, like the <code>Cos(2)-1+2*Sin(1)^2</code> in
   * <code>(Cos(2)-1+2*Sin(1)^2+3/x)*x</code> or in <code>x*Cos(2)-x+2*x*Sin(1)^2</code>.
   */
  private static IExpr withoutHiddenZeros(IExpr expr, EvalEngine engine) {
    return expr.replaceAll(x -> {
      if (!x.isPlus()) {
        return F.NIL;
      }
      // the constant coefficients of each term without them
      java.util.Map<IExpr, IASTAppendable> coefficients = new java.util.LinkedHashMap<>();
      for (IExpr term : (IAST) x) {
        IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
        IExpr rest = factors.select(y -> !y.isNumericFunction()).oneIdentity1();
        coefficients.computeIfAbsent(rest, k -> F.PlusAlloc(4))
            .append(factors.select(y -> y.isNumericFunction()).oneIdentity1());
      }
      boolean zero = coefficients.values()
          .removeIf(c -> c.argSize() > 1 && !c.forAll(y -> y.isNumber())
              && !c.has(IExpr::isInexactNumber, false)
              && engine.evalQuiet(F.PossibleZeroQ(c)).isTrue());
      if (!zero) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(coefficients.size());
      coefficients.forEach((rest, c) -> sum.append(F.Times(c.oneIdentity0(), rest)));
      return withoutHiddenZeros(sum.oneIdentity0(), engine);
    }).orElse(expr);
  }

  /**
   * Whether the product has an infinite factor and a constant factor which is zero without
   * evaluating to <code>0</code>, like <code>Infinity*(1-Cos(2)-2*Sin(1)^2)</code>: such a product
   * is indeterminate and no limit value.
   */
  private static boolean isZeroTimesInfinity(IExpr product, EvalEngine engine) {
    if (product.isNIL()) {
      return false;
    }
    IExpr value = engine.evalQuiet(product);
    return value.isTimes() && ((IAST) value).exists(x -> x.isDirectedInfinity())
        && ((IAST) value).exists(x -> x.isPlus() && x.isNumericFunction()
            && engine.evalQuiet(F.PossibleZeroQ(x)).isTrue());
  }

  private static IExpr evalLimitAST(final IExpr expression, final IExpr limitValue, LimitData data,
      EvalEngine engine) {

    IExpr unimodular = unimodularFactors(expression, data, engine);
    if (unimodular.isPresent()) {
      return hit(Strategy.UNIMODULAR_FACTORS, unimodular);
    }

    // Safely catches shapes like (Sin(1/x)/2)^(1/x^2) as x -> 0 natively
    IExpr envelope = envelopeBounded(expression, data, engine);
    if (envelope.isPresent()) {
      return hit(Strategy.ENVELOPE_BOUNDED, envelope);
    }

    if (expression.isAST()) {
      if (!limitValue.isNumericFunction(true) && limitValue.isFree(S.DirectedInfinity)
          && limitValue.isFree(data.variable())) {
        // example Limit(E^(3*x), x->a) ==> E^(3*a)
        IExpr temp = expression.replaceAll(data.rule()).orElse(expression);
        // a denominator like x^2-x+a at (1+Sqrt(1-4*a))/2 is zero although it doesn't evaluate to
        // 0; a zero numerator would cancel it in the evaluation
        if (!ASTSeriesData.hasVanishingDenominator(temp, engine)) {
          IExpr evalTemp = engine.evalQuiet(temp);
          if (ASTSeriesData.isExactRadicalZero(evalTemp, engine)) {
            return F.C0;
          }
          if (evalTemp.isFree(S.DirectedInfinity) && evalTemp.isIndeterminateFree()
              && !ASTSeriesData.hasVanishingDenominator(evalTemp, engine)) {
            return evalTemp;
          }
        }
      }
      final IAST ast = (IAST) expression;
      if (ast.isPlus()) {
        return plusLimit(ast, data, engine);
      } else if (ast.isTimes()) {
        if (limitValue.isInfinity() || limitValue.isNegativeInfinity()) {
          IExpr perturbed = boundedPerturbationLimit(ast, data, engine);
          if (perturbed.isPresent()) {
            return hit(Strategy.TIMES_LIMIT, perturbed);
          }
        }
        IExpr product = timesLimit(ast, data, engine);
        return isZeroTimesInfinity(product, engine) ? F.NIL : hit(Strategy.TIMES_LIMIT, product);
      } else if (ast.isPower()) {
        return hit(Strategy.POWER_LIMIT, powerLimit(ast, data, engine));
      } else if (ast.isAST(S.Piecewise, 3)) {
        return hit(Strategy.PIECEWISE, piecewiseLimit(ast, data, engine));
      } else if (ast.argSize() > 0 && ast.isNumericFunctionAST()
          && !hasJumpAtLimitPoint(ast, data, engine)) {
        IASTMutable copy = ast.copy();
        IExpr temp = F.NIL;
        boolean indeterminate = false;
        boolean hasNIL = false;
        for (int i = 1; i < ast.size(); i++) {
          temp = data.limit(ast.get(i));
          if (temp.isPresent()) {
            if (temp.isIndeterminate()) {
              if (data.direction != Direction.TWO_SIDED) {
                return S.Indeterminate;
              }
              indeterminate = true;
              copy.set(i, S.Indeterminate);
            } else {
              copy.set(i, temp);
            }
          } else {
            // Limit computation failed for this argument — don't confuse with Indeterminate
            hasNIL = true;
          }
        }
        if (!indeterminate && !hasNIL) {
          temp = engine.evalQuiet(copy);

          // Intercept unevaluated special functions with DirectedInfinity arguments
          if (temp.isAST()) {
            IExpr specialLimit = directedInfinityLimit((IAST) temp);
            if (specialLimit.isPresent()) {
              return hit(Strategy.DIRECTED_INFINITY, specialLimit);
            }
          }

          // a result like PolyGamma(0,...,Infinity) - DirectedInfinity stuck inside a
          // function argument - is junk, not a limit value; decline and let fallbacks run.
          // ComplexInfinity is declined for the same reason as in limitNumericFunctionArgs:
          // substituting the argument's limit is only valid where the function is CONTINUOUS,
          // and ComplexInfinity is exactly the report that it has a pole there (Gamma(0),
          // Zeta(1)). The one-sided limits at such a pole are +Infinity and -Infinity, which
          // the fallbacks below resolve.
          if (temp.isPresent() && !temp.isIndeterminate() && !temp.isComplexInfinity()
              && !hasNestedDirectedInfinity(temp)) {
            return temp;
          }
        }
        if (data.direction == Direction.TWO_SIDED && (indeterminate || hasNIL)) {
          IExpr twoSided = evalLimitTwoSided(expression, data, engine);
          if (twoSided.isPresent()) {
            return twoSided;
          }
        }
        // If any argument's limit couldn't be computed at all, signal failure (F.NIL),
        // not mathematical indeterminacy (S.Indeterminate).
        if (hasNIL) {
          return F.NIL;
        }
        return indeterminate ? S.Indeterminate : F.NIL;
      }
    }
    return F.NIL;
  }



  static IExpr evalLimitQuiet(final IExpr expr, LimitData data) {
    if (expr.isNumber()) {
      return expr;
    }
    EvalEngine engine = EvalEngine.get();
    boolean quiet = engine.isQuietMode();
    try {
      // this is a speculative internal sub-limit: its messages (0*Infinity encountered, ...)
      // must not leak to the user - the finally below restores the caller's mode
      engine.setQuietMode(true);
      IExpr evaledExpr = engine.evaluate(expr);

      if (data.direction() == Direction.TWO_SIDED) {
        IExpr temp = S.Limit.evalDownRule(engine, F.Limit(evaledExpr, data.rule()));
        if (temp.isPresent()) {
          return temp;
        }
      } else {
        IExpr direction =
            data.direction() == Direction.TWO_SIDED ? S.Reals : F.ZZ(data.direction().toInt());
        IExpr temp = S.Limit.evalDownRule(engine,
            F.Limit(evaledExpr, data.rule(), F.Rule(S.Direction, direction)));
        if (temp.isPresent()) {
          return temp;
        }
      }
      IExpr result = evaluateLimit(evaledExpr, data.rule(), data.direction(), engine);
      if (result.isPresent()) {
        return result;
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      // A quiet internal sub-limit must never blow up its caller: recursion-budget
      // exhaustion (e.g. RecursionLimitExceeded under the constrained L'Hopital budget)
      // simply means "could not determine" - every caller handles NIL.
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      engine.setQuietMode(quiet);
    }
  }

  /**
   * Whether the limits from both sides are equal. Finite limits can have the same value in different
   * forms, like <code>5*(1-x)</code> and <code>-5*(-1+x)</code>.
   */
  static boolean isSameLimit(IExpr below, IExpr above, EvalEngine engine) {
    if (below.equals(above)) {
      return true;
    }
    if (!isFiniteForm(below) || !isFiniteForm(above)) {
      return false;
    }
    return engine.evalQuiet(F.Subtract(below, above)).isPossibleZero(true);
  }

  private static boolean isFiniteForm(IExpr value) {
    return value.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate() || x.isInterval()
        || x.isIntervalData(), true);
  }

  /**
   * <p>
   * Evaluate the limit of a function by evaluating the separate directions
   * <code>({@link Direction#FROM_BELOW}, {@link Direction#FROM_ABOVE}</code> for the arguments and
   * comparing the function evaluation result for equality. * @param astLimitEvaluated the limit
   * evaluation which can contain {@link S#Indeterminate} as arguments * @param astOriginal the
   * original ast with all non {@link S#Indeterminate} arguments
   * 
   * @param engine
   * @return {@link S#Indeterminate} if no limit can be found
   */
  private static IExpr evalLimitTwoSided(IExpr evaledExpr, LimitData data,
      final EvalEngine engine) {
    ISymbol symbol = data.variable();
    final IExpr limitValue = data.limitValue();
    IExpr limitAbove = evalLimit(evaledExpr,
        new LimitData(symbol, limitValue, data.rule(), Direction.FROM_ABOVE), engine);
    if (!limitAbove.isPresent() || !limitAbove.isFree(S.Limit)) {
      return F.NIL;
    }

    IExpr limitBelow = evalLimit(evaledExpr,
        new LimitData(symbol, limitValue, data.rule(), Direction.FROM_BELOW), engine);
    if (!limitBelow.isPresent() || !limitBelow.isFree(S.Limit)) {
      return F.NIL;
    }

    if (isSameLimit(limitBelow, limitAbove, engine)) {
      if (!limitAbove.isFree(x -> x.isInterval() || x.isIntervalData(), true)) {
        return S.Indeterminate;
      }
      if (limitAbove == S.ComplexInfinity) {
        return F.NIL;
      }
      // COMPLEX PRINCIPAL BRANCH PHASE CHECK
      // If the limit diverges, Symja's real-valued auto-evaluator may have dropped
      // the complex phase of a fractional power (e.g., (-x)^(-2/3) -> x^(-2/3)).
      // We mathematically verify if the base approaches 0 from below.
      if (limitAbove.isInfinity() || limitAbove.isNegativeInfinity()
          || limitAbove.isDirectedInfinity()) {
        boolean hasComplexPhase = evaledExpr.has(expr -> {
          if (expr.isPower()) {
            IExpr exponent = expr.exponent();
            if (exponent.isFraction() || (exponent.isNumber() && !exponent.isInteger())) {
              IExpr base = expr.base();
              IExpr baseLimit = evalLimitQuiet(base,
                  new LimitData(symbol, limitValue, data.rule(), Direction.FROM_BELOW));
              if (baseLimit.isZero()) {
                return signViaApproach(base, symbol, limitValue, Direction.FROM_BELOW,
                    engine) == -1;
              }
            }
          }
          return false;
        }, true);


        if (hasComplexPhase) {
          return S.Indeterminate; // Mismatched phase rays force Indeterminate
        }
      }
      return limitAbove;
    }
    return S.Indeterminate;
  }

  private static final ThreadLocal<Boolean> STEP_SQUEEZE = ThreadLocal.withInitial(() -> false);

  /** The conditions under which sub-limits of the running user level call were found. */
  private static final ThreadLocal<java.util.List<IExpr>> SUB_CONDITIONS =
      ThreadLocal.withInitial(java.util.ArrayList::new);

  /**
   * Remember the condition of a sub-limit. A product with another factor which is 0 loses the
   * condition, although the 0 was only reached under it.
   */
  private static IExpr recordCondition(IAST conditionalExpression) {
    IExpr condition = conditionalExpression.arg2();
    java.util.List<IExpr> conditions = SUB_CONDITIONS.get();
    if (!conditions.contains(condition) && conditions.size() < 8) {
      conditions.add(condition);
    }
    return conditionalExpression;
  }

  private static final ThreadLocal<Boolean> BESSEL_EXPANSION =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  private static final ThreadLocal<Boolean> CONDITION_RETRY =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * A single <code>Floor(u)</code>, <code>Ceiling(u)</code> or <code>Round(u)</code> whose argument
   * runs to <code>&plusmn;Infinity</code>: the step function lies between <code>u-1</code> and
   * <code>u+1</code>. If it is reached from the top of the expression through sums, products,
   * reciprocals and powers of a base which runs to infinity, the expression is monotone in it, so that the limit exists and has this
   * value when both bounds give the same limit - <code>Floor(x)/x</code> at Infinity is
   * <code>1</code>.
   *
   * @return {@link F#NIL} if the bounds give different limits or the form does not apply
   */
  private static IExpr stepSqueeze(IExpr expr, LimitData data, EvalEngine engine) {
    if (STEP_SQUEEZE.get() || !expr.isAST()) {
      return F.NIL;
    }
    final ISymbol x = data.variable();
    IASTAppendable signedBases = F.ListAlloc();
    IExpr step = monotonePathToStep(expr, x, signedBases);
    if (step.isNIL()) {
      return F.NIL;
    }
    IExpr u = step.first();
    IExpr lower;
    IExpr upper;
    if (step.isAST(S.Floor, 2)) {
      lower = F.Subtract(u, F.C1);
      upper = u;
    } else if (step.isAST(S.Ceiling, 2)) {
      lower = u;
      upper = F.Plus(u, F.C1);
    } else {
      lower = F.Subtract(u, F.C1D2);
      upper = F.Plus(u, F.C1D2);
    }
    STEP_SQUEEZE.set(Boolean.TRUE);
    try {
      IAST parameters = new VariablesSet(u).getVarList();
      for (int i = 1; i < parameters.size(); i++) {
        if (!parameters.get(i).equals(x) && !parameters.get(i).isRealResult()) {
          return F.NIL;
        }
      }
      for (int i = 1; i < signedBases.size(); i++) {
        // the base of a power on the path runs to the same infinity for both bounds
        IExpr low = evalLimitQuiet(engine.evalQuiet(F.subst(signedBases.get(i), step, lower)), data);
        IExpr high = evalLimitQuiet(engine.evalQuiet(F.subst(signedBases.get(i), step, upper)), data);
        if (low.isNIL() || !(low.isInfinity() || low.isNegativeInfinity()) || !low.equals(high)) {
          return F.NIL;
        }
      }
      IExpr first = evalLimitQuiet(engine.evalQuiet(F.subst(expr, step, lower)), data);
      if (first.isNIL() || !first.isFree(S.Limit, true) || !first.isFree(x, true)
          || !first.isIndeterminateFree() || first.isComplexInfinity()) {
        return F.NIL;
      }
      IExpr second = evalLimitQuiet(engine.evalQuiet(F.subst(expr, step, upper)), data);
      if (first.equals(second)) {
        return first;
      }
      if (second.isPresent() && first.isNumber() && second.isNumber()) {
        IExpr uLimit = evalLimitQuiet(u, data);
        if (uLimit.isInfinity() || uLimit.isNegativeInfinity()) {
          // the expression keeps running through the whole range between the two bounds
          return S.Indeterminate;
        }
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      STEP_SQUEEZE.set(Boolean.FALSE);
    }
  }

  /**
   * The one step function of <code>x</code> in <code>expr</code>, if it is reached through
   * <code>Plus</code>, <code>Times</code> and reciprocals only and nothing else in
   * <code>expr</code> is a step function.
   */
  private static IExpr monotonePathToStep(IExpr expr, ISymbol x, IASTAppendable signedBases) {
    if ((expr.isAST(S.Floor, 2) || expr.isAST(S.Ceiling, 2) || expr.isAST(S.Round, 2))
        && !expr.isFree(x, true)) {
      return hasStepFunction(expr.first(), x) ? F.NIL : expr;
    }
    if (expr.isPlus() || expr.isTimes()) {
      IExpr found = F.NIL;
      IAST ast = (IAST) expr;
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (hasStepFunction(arg, x)) {
          if (found.isPresent()) {
            return F.NIL;
          }
          found = monotonePathToStep(arg, x, signedBases);
          if (found.isNIL()) {
            return F.NIL;
          }
        }
      }
      return found;
    }
    if (expr.isPower() && expr.exponent().isMinusOne()) {
      return monotonePathToStep(expr.base(), x, signedBases);
    }
    if (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isPositive()) {
      // monotone only where the base keeps its sign, which the caller has to verify
      signedBases.append(expr.base());
      return monotonePathToStep(expr.base(), x, signedBases);
    }
    return F.NIL;
  }

  /**
   * <code>Sin, Cos, Tan</code> or <code>Sec</code> of an integer multiple of <code>Pi</code>, where
   * the integer comes from a function like <code>Floor</code>.
   *
   * @return {@link F#NIL} if the argument has another form
   */
  private static @AllowNIL IExpr trigOfStepFunction(IAST trig, EvalEngine engine) {
    if (trig.arg1().isFree(y -> isStepToInteger(y), true)) {
      return F.NIL;
    }
    final Parity parity = parity(engine.evaluate(F.Expand(F.Divide(trig.arg1(), S.Pi))));
    if (parity == Parity.NO_INTEGER) {
      return F.NIL;
    }
    if (trig.isSin() || trig.isAST(S.Tan, 2)) {
      return F.C0;
    }
    if (parity == Parity.UNKNOWN) {
      return trig.isAST(S.Sec, 2) ? F.Cos(trig.arg1()) : F.NIL;
    }
    return parity == Parity.EVEN ? F.C1 : F.CN1;
  }

  private enum Parity {
    EVEN, ODD, UNKNOWN, NO_INTEGER
  }

  private static boolean isStepToInteger(IExpr expr) {
    return expr.isAST1()
        && expr.isFunctionID(ID.Floor, ID.Ceiling, ID.Round, ID.IntegerPart);
  }

  /** The parity of a polynomial with integer coefficients in functions like <code>Floor</code>. */
  private static Parity parity(IExpr expr) {
    if (expr.isInteger()) {
      return expr.isEvenResult() ? Parity.EVEN : Parity.ODD;
    }
    if (isStepToInteger(expr)) {
      return Parity.UNKNOWN;
    }
    if (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isPositive()) {
      return parity(expr.base());
    }
    if (!expr.isPlus() && !expr.isTimes()) {
      return Parity.NO_INTEGER;
    }
    boolean odd = expr.isTimes();
    boolean even = false;
    boolean unknown = false;
    for (IExpr arg : (IAST) expr) {
      final Parity parity = parity(arg);
      if (parity == Parity.NO_INTEGER) {
        return parity;
      }
      unknown |= parity == Parity.UNKNOWN;
      even |= parity == Parity.EVEN;
      odd ^= expr.isPlus() && parity == Parity.ODD;
    }
    if (expr.isTimes() && even) {
      return Parity.EVEN;
    }
    return unknown ? Parity.UNKNOWN : odd ? Parity.ODD : Parity.EVEN;
  }

  private static boolean hasStepFunction(IExpr expr, ISymbol x) {
    return expr.has(y -> y.isFunctionID(ID.Floor, ID.Ceiling, ID.Round, ID.Sign, ID.UnitStep,
        ID.HeavisideTheta, ID.IntegerPart, ID.FractionalPart, ID.Mod, ID.Quotient) && !y.isFree(x, true), true);
  }

  /**
   * Replace every jump-discontinuous sub-expression of <code>expr</code> (see
   * {@link #stepFunctionLimit(IAST, LimitData, EvalEngine)}) by its one-sided value for the
   * direction of <code>data</code>.
   *
   * <p>
   * Only a finite real limit point is handled: at <code>&plusmn;Infinity</code> the existing
   * Abs/Sign substitutions and the Gruntz machinery keep precedence.
   *
   * @return {@link F#NIL} if nothing was rewritten
   */
  private static IExpr stepFunctionRewrite(IExpr expr, LimitData data, EvalEngine engine) {
    if (STEP_FUNCTION_REWRITE.get() || !(data.limitValue().isReal()
        || data.limitValue().isNumericFunction(true) && data.limitValue().isRealResult()
        || data.limitValue().isInfinity() || data.limitValue().isNegativeInfinity())) {
      return F.NIL;
    }
    if (!expr.has(y -> y.isFunctionID(ID.Floor, ID.Ceiling, ID.Round, ID.Sign, ID.UnitStep,
        ID.HeavisideTheta, ID.IntegerPart, ID.FractionalPart, ID.Mod, ID.Quotient), true)) {
      return F.NIL;
    }
    STEP_FUNCTION_REWRITE.set(Boolean.TRUE);
    try {
      IExpr result = F.subst(expr, y -> {
        if (y.isAST() && y.head().isBuiltInSymbol() && !y.isFree(data.variable(), true)) {
          return stepFunctionLimit((IAST) y, data, engine);
        }
        return F.NIL;
      });
      if (result.isPresent() && !result.equals(expr)) {
        return result;
      }
    } finally {
      STEP_FUNCTION_REWRITE.set(Boolean.FALSE);
    }
    return F.NIL;
  }

  /**
   * Replace every {@link S#Max} / {@link S#Min} sub-expression that depends on the limit variable
   * by the argument which dominates in a neighbourhood of the limit point.
   *
   * <p>
   * <code>Max(f1, ..., fn)</code> is not merely <i>close to</i> but <b>equal</b> to its dominant
   * argument on that neighbourhood, so the substitution preserves the limit exactly. Unlike
   * {@link #stepFunctionRewrite} this is not restricted to a finite limit point - the interesting
   * cases (<code>x*Max(1/x,2/x,3/x)</code>, <code>Log(Max(E^x,E^(2*x)))/x</code>) live at Infinity,
   * where the direct substitution otherwise degenerates into <code>Infinity*0</code> and the series
   * machinery treats <code>Max</code> as an unknown differentiable function.
   *
   * @return {@link F#NIL} if nothing was rewritten
   */
  private static IExpr maxMinRewrite(IExpr expr, LimitData data, EvalEngine engine) {
    if (MAX_MIN_REWRITE.get()) {
      return F.NIL;
    }
    final ISymbol variable = data.variable();
    if (!expr.has(y -> y.isFunctionID(ID.Max, ID.Min) && !y.isFree(variable, true), true)) {
      return F.NIL;
    }
    MAX_MIN_REWRITE.set(Boolean.TRUE);
    try {
      IExpr result = F.subst(expr, y -> {
        if ((y.isAST(S.Max) || y.isAST(S.Min)) && ((IAST) y).argSize() >= 2
            && !y.isFree(variable, true)) {
          return dominantExtremum((IAST) y, y == expr, data, engine);
        }
        return F.NIL;
      });
      if (result.isPresent() && !result.equals(expr)) {
        return result;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } finally {
      MAX_MIN_REWRITE.set(Boolean.FALSE);
    }
    return F.NIL;
  }

  /**
   * The argument of a {@link S#Max} / {@link S#Min} which dominates near the limit point, found by
   * comparing the sign of the pairwise differences.
   *
   * @return {@link F#NIL} unless <b>every</b> comparison is decidable - an undecided pair means the
   *         arguments cross infinitely often (or are asymptotically indistinguishable to the sign
   *         machinery), and picking either one would be a guess
   */
  private static IExpr dominantExtremum(IAST extremum, boolean whole, LimitData data,
      EvalEngine engine) {
    final boolean isMax = extremum.isAST(S.Max);
    IExpr dominant = extremum.arg1();
    for (int i = 2; i < extremum.size(); i++) {
      IExpr candidate = extremum.get(i);
      IExpr difference = engine.evaluate(F.Subtract(candidate, dominant));
      if (difference.isZero()) {
        continue;
      }
      int sign = decidedSign(signAtLimitPoint(difference, data, engine));
      if (sign == 0) {
        return oscillatingExtremum(extremum, whole, data, engine);
      }
      if (isMax == (sign > 0)) {
        dominant = candidate;
      }
    }
    return dominant;
  }

  /**
   * The interval of a {@link S#Max} / {@link S#Min} whose arguments oscillate, like
   * <code>Max(0, Sin(x))</code> at <code>Infinity</code>: <code>Max</code> of the intervals would
   * be their largest number.
   *
   * @param whole whether the extremum is the whole expression whose limit is taken: inside an
   *        expression it must be replaced by a function which equals it near the limit point, not by
   *        its limit, because <code>x*(Max(2-1/x,Sin(x))-2)</code> tends to <code>-1</code>
   * @return {@link F#NIL} if no argument oscillates or one has no finite value
   */
  private static @AllowNIL IExpr oscillatingExtremum(IAST extremum, boolean whole,
      LimitData data, EvalEngine engine) {
    IASTAppendable lower = F.ast(extremum.head(), extremum.argSize());
    IASTAppendable upper = F.ast(extremum.head(), extremum.argSize());
    IASTAppendable fixed = F.ast(extremum.head(), extremum.argSize());
    // the arguments whose values are in fixed
    IASTAppendable fixedArgs = F.ast(extremum.head(), extremum.argSize());
    // the bound which the fixed arguments must pass: the largest upper end for Max, the smallest
    // lower end for Min
    IASTAppendable reached = F.ast(extremum.head(), extremum.argSize());
    final boolean isMax = extremum.isAST(S.Max);
    for (IExpr arg : extremum) {
      IExpr value = engine.evalQuiet(F.subst(arg, data.variable(), data.limitValue()));
      if (value.isInterval() && ((IAST) value).argSize() == 1 && value.first().isList2()) {
        lower.append(value.first().first());
        upper.append(value.first().second());
        reached.append(isMax ? value.first().second() : value.first().first());
      } else if (value.isFree(data.variable(), true) && value.isSpecialsFree()
          && !value.isIntervalData()) {
        lower.append(value);
        upper.append(value);
        fixed.append(value);
        fixedArgs.append(arg);
      } else {
        return F.NIL;
      }
    }
    if (reached.isEmpty()) {
      return F.NIL;
    }
    // the limit stands for the extremum if it is the whole expression or its fixed arguments are
    // constants: Max(c, Sin(x)) is c for c>=1
    final boolean asLimit = whole || fixedArgs.isFree(data.variable(), true);
    IExpr from = engine.evaluate(lower);
    IExpr to = engine.evaluate(upper);
    if (asLimit && from.equals(to)) {
      return from;
    }
    if (!fixed.isEmpty()) {
      // Max(a, Sin(x)) tends to a if a>=1 and oscillates otherwise; Max(2-1/x, Sin(x)) is 2-1/x
      // near Infinity, but Max(1-1/x, Sin(x)) is neither of its arguments
      IExpr bound = engine.evaluate(fixed.argSize() == 1 ? fixed.arg1() : fixed);
      IExpr condition = engine.evaluate(asLimit
          ? (isMax ? F.GreaterEqual(bound, reached) : F.LessEqual(bound, reached))
          : (isMax ? F.Greater(bound, reached) : F.Less(bound, reached)));
      IExpr dominant = asLimit ? bound
          : engine.evaluate(fixedArgs.argSize() == 1 ? fixedArgs.arg1() : fixedArgs);
      if (condition.isTrue()) {
        return dominant;
      }
      if (!condition.isFalse()) {
        return F.ConditionalExpression(dominant, condition);
      }
    }
    return asLimit ? F.Interval(F.List(from, to)) : F.NIL;
  }

  /**
   * The sign of <code>expr</code> in a neighbourhood of the limit point, on the approached side.
   * Dispatches between the two sign engines: {@link LimitGruntz#signInf} at
   * <code>&plusmn;Infinity</code> and {@link #signViaApproach} at a finite point (which returns
   * <code>0</code> for an infinite limit value by construction and cannot be used there).
   *
   * @return <code>1</code>, <code>-1</code>, <code>0</code> or {@link Integer#MIN_VALUE} when the
   *         sign is not decidable (see {@link #decidedSign(int)})
   */
  private static int signAtLimitPoint(IExpr expr, LimitData data, EvalEngine engine) {
    IExpr limitValue = data.limitValue();
    ISymbol variable = data.variable();
    if (limitValue.isInfinity()) {
      return LimitGruntz.signInf(expr, variable, engine);
    }
    if (limitValue.isNegativeInfinity()) {
      // x -> -Infinity becomes x -> +Infinity under x -> -x, which is what signInf expects
      IExpr reflected = engine.evaluate(F.subst(expr, variable, variable.negate()));
      return LimitGruntz.signInf(reflected, variable, engine);
    }
    return signViaApproach(expr, variable, limitValue, data.direction(), engine);
  }

  /**
   * The one-sided limit of a single jump-discontinuous function application <code>f(g(x))</code>.
   *
   * <p>
   * The piecewise <b>constant</b> heads ({@link S#Floor}, {@link S#Ceiling}, {@link S#Round},
   * {@link S#Sign}, {@link S#UnitStep}) are resolved to a constant by
   * {@link #stepFunctionValue(IBuiltInSymbol, IExpr, LimitData, EvalEngine)}. The piecewise
   * <b>linear</b> heads ({@link S#IntegerPart}, {@link S#FractionalPart}, {@link S#Mod},
   * {@link S#Quotient}) are rewritten onto that constant - e.g. <code>Mod(g,m)</code> becomes
   * <code>g - m*Floor(g/m)</code> with the <code>Floor</code> already evaluated - so the remaining
   * expression is continuous and the normal machinery finishes it.
   *
   * @return {@link F#NIL} if the head isn't a supported step function or the one-sided value could
   *         not be determined
   */
  private static IExpr stepFunctionLimit(IAST step, LimitData data, EvalEngine engine) {
    IExpr head = step.head();
    if (!head.isBuiltInSymbol()) {
      return F.NIL;
    }
    IBuiltInSymbol symbol = (IBuiltInSymbol) head;
    switch (symbol.ordinal()) {
      case ID.Floor:
      case ID.Ceiling:
      case ID.Round:
      case ID.Sign:
      case ID.UnitStep:
      case ID.HeavisideTheta:
        if (step.isAST1()) {
          return stepFunctionValue(symbol, step.arg1(), data, engine);
        }
        return F.NIL;
      case ID.IntegerPart:
      case ID.FractionalPart: {
        if (!step.isAST1()) {
          return F.NIL;
        }
        IExpr arg = step.arg1();
        IExpr argLimit = stepArgumentLimit(arg, data, engine);
        if (argLimit.isNIL() || !argLimit.isReal()) {
          return F.NIL;
        }
        if (argLimit.isZero()) {
          // the integer part is 0 on both sides of 0
          return symbol == S.IntegerPart ? F.C0 : arg;
        }
        // IntegerPart truncates towards zero
        IExpr integerPart =
            stepFunctionValue(argLimit.isPositive() ? S.Floor : S.Ceiling, arg, data, engine);
        if (integerPart.isNIL()) {
          return F.NIL;
        }
        return symbol == S.IntegerPart ? integerPart
            : engine.evaluate(F.Subtract(arg, integerPart));
      }
      case ID.Mod:
      case ID.Quotient: {
        if (step.size() != 3) {
          return F.NIL;
        }
        IExpr arg = step.arg1();
        IExpr modulus = step.arg2();
        if (!modulus.isReal() || !modulus.isPositive()) {
          return F.NIL;
        }
        IExpr quotient = stepFunctionValue(S.Floor, F.Divide(arg, modulus), data, engine);
        if (quotient.isNIL()) {
          return F.NIL;
        }
        return symbol == S.Quotient ? quotient
            : engine.evaluate(F.Subtract(arg, F.Times(modulus, quotient)));
      }
      default:
        return F.NIL;
    }
  }

  /**
   * The one-sided limit of a piecewise constant <code>head(arg)</code>, where <code>head</code> is
   * one of {@link S#Floor}, {@link S#Ceiling}, {@link S#Round}, {@link S#Sign}, {@link S#UnitStep}.
   *
   * <p>
   * Away from a jump the function is continuous, so the value at the limit of <code>arg</code> is
   * the answer. At a jump the side from which <code>arg</code> approaches that value decides - note
   * that this is <b>not</b> the direction of <code>x</code>: <code>Floor(x^2+1)</code> at
   * <code>x-&gt;0</code> approaches <code>1</code> from above for both directions of <code>x</code>
   * and is therefore continuous there.
   *
   * @return {@link F#NIL} if the limit of <code>arg</code> or the approach side is unknown
   */
  private static IExpr stepFunctionValue(IBuiltInSymbol head, IExpr arg, LimitData data,
      EvalEngine engine) {
    IExpr argLimit = stepArgumentLimit(arg, data, engine);
    if (argLimit.isNIL() || !argLimit.isReal()) {
      return F.NIL;
    }
    if (!isJumpOf(head, argLimit, engine)) {
      return engine.evaluate(F.unaryAST1(head, argLimit));
    }
    int side = approachSide(arg, argLimit, data, engine);
    if (side == 0) {
      return F.NIL;
    }
    switch (head.ordinal()) {
      case ID.Floor:
        return side > 0 ? argLimit : engine.evaluate(F.Subtract(argLimit, F.C1));
      case ID.Ceiling:
        return side > 0 ? engine.evaluate(F.Plus(argLimit, F.C1)) : argLimit;
      case ID.Round:
        return engine.evaluate(side > 0 ? F.Plus(argLimit, F.C1D2) : F.Subtract(argLimit, F.C1D2));
      case ID.Sign:
        return side > 0 ? F.C1 : F.CN1;
      default: // UnitStep
        return side > 0 ? F.C1 : F.C0;
    }
  }

  /** Whether the step function <code>head</code> jumps at the real number <code>value</code>. */
  private static boolean isJumpOf(IBuiltInSymbol head, IExpr value, EvalEngine engine) {
    switch (head.ordinal()) {
      case ID.Floor:
      case ID.Ceiling:
        return value.isInteger();
      case ID.IntegerPart:
      case ID.FractionalPart:
        return value.isInteger() && !value.isZero();
      case ID.Round:
        // Round jumps at the half-integers
        return !value.isInteger() && engine.evaluate(F.Times(F.C2, value)).isInteger();
      default: // Sign, UnitStep
        return value.isZero();
    }
  }

  /**
   * Whether the expression has a step function whose argument tends to a jump for <code>x</code> to
   * infinity, but may change its side again and again, like <code>Floor(Sin(x)/x)</code>. The value
   * at the jump is no limit then.
   */
  private static boolean hasOscillatingJump(IExpr expr, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    return expr.has(step -> {
      if (step.isFree(x, true) || !step.isFunctionID(ID.Floor, ID.Ceiling, ID.Round, ID.Sign,
          ID.UnitStep, ID.HeavisideTheta, ID.IntegerPart, ID.FractionalPart, ID.Mod,
          ID.Quotient)) {
        return false;
      }
      IBuiltInSymbol head = (IBuiltInSymbol) step.head();
      IExpr arg = step.first();
      if (head == S.Mod || head == S.Quotient) {
        if (!step.isAST2() || !step.second().isReal() || !step.second().isPositive()) {
          return false;
        }
        head = S.Floor;
        arg = engine.evaluate(F.Divide(arg, step.second()));
      } else if (!step.isAST1()) {
        return false;
      }
      if (arg.isFree(e -> e.isAST() && !e.isPlusTimesPower() && !e.isFree(x, true), false)
          || isNotOscillating(arg, x, engine)) {
        return false;
      }
      final IExpr argLimit = stepArgumentLimit(arg, data, engine);
      return argLimit.isPresent() && argLimit.isReal() && isJumpOf(head, argLimit, engine)
          && approachSide(arg, argLimit, data, engine) == 0;
    }, true);
  }

  /**
   * The limit of the argument of a step function, for the direction of <code>data</code>.
   *
   * @return {@link F#NIL} if the limit isn't a value free of the limit variable
   */
  private static IExpr stepArgumentLimit(IExpr arg, LimitData data, EvalEngine engine) {
    ISymbol x = data.variable();
    if (arg.equals(x)) {
      return data.limitValue();
    }
    if (arg.isFree(x, true)) {
      return engine.evalQuiet(arg);
    }
    IExpr argLimit = evalLimitQuiet(arg, data);
    if (argLimit.isPresent() && argLimit.isFree(S.Limit, true) && argLimit.isFree(x, true)
        && argLimit.isIndeterminateFree()) {
      return engine.evalQuiet(argLimit);
    }
    return F.NIL;
  }

  /**
   * Determine whether <code>arg</code> approaches <code>argLimit</code> from above (<code>1</code>)
   * or from below (<code>-1</code>) while <code>x</code> approaches the limit point in the
   * direction of <code>data</code>.
   *
   * @return <code>0</code> if the side could not be determined
   */
  private static int approachSide(IExpr arg, IExpr argLimit, LimitData data, EvalEngine engine) {
    ISymbol x = data.variable();
    if (arg.equals(x)) {
      return data.direction() == Direction.FROM_ABOVE ? 1 : -1;
    }
    if (data.limitValue().isInfinity() || data.limitValue().isNegativeInfinity()) {
      // the sign of arg-argLimit near the infinity: Floor(1/x) is -1 for x -> -Infinity
      final ISymbol w = F.Dummy("w");
      final IExpr difference = engine.evalQuiet(F.subst(F.Subtract(arg, argLimit), x,
          data.limitValue().isInfinity() ? w : F.Negate(w)));
      if (difference.isZero()) {
        return 0;
      }
      return signNearInfinity(difference, w, engine);
    }
    int sign =
        signViaApproach(F.Subtract(arg, argLimit), x, data.limitValue(), data.direction(), engine);
    if (sign != 0) {
      return sign;
    }
    // fall back to the sign of the first non-vanishing derivative at the limit point: for
    // arg - argLimit ~ c*(x-x0)^k the side is sign(c) from above and sign(c)*(-1)^k from below
    IExpr derivative = arg;
    for (int k = 1; k <= 3; k++) {
      derivative = engine.evalQuiet(F.D(derivative, x));
      if (derivative.isNIL() || derivative.isIndeterminate()) {
        break;
      }
      IExpr value = engine.evalQuiet(F.subst(derivative, x, data.limitValue()));
      if (!value.isReal()) {
        break;
      }
      if (!value.isZero()) {
        int side = value.isNegative() ? -1 : 1;
        if (data.direction() == Direction.FROM_BELOW && (k & 1) != 0) {
          side = -side;
        }
        return side;
      }
    }
    return 0;
  }

  /**
   * The sign which an expression keeps for all large <code>w</code>. A sign which only sample points
   * show is none for an expression like <code>Sin(w)/w</code>, which changes its sign again and
   * again.
   *
   * @return <code>0</code> if there is no such sign or it can't be determined
   */
  private static int signNearInfinity(IExpr expr, ISymbol w, EvalEngine engine) {
    if (isNotOscillating(expr, w, engine)) {
      return decidedSign(LimitGruntz.signInf(expr, w, engine));
    }
    if (expr.isPlus()) {
      final IExpr factored = engine.evalQuiet(F.Together(expr));
      if (factored.isTimes()) {
        return signNearInfinity(factored, w, engine);
      }
    }
    if (expr.isTimes()) {
      int product = 1;
      for (IExpr factor : (IAST) expr) {
        product *= signNearInfinity(factor, w, engine);
        if (product == 0) {
          return 0;
        }
      }
      return product;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      final int sign = signNearInfinity(expr.base(), w, engine);
      return expr.exponent().isEven() ? sign * sign : sign;
    }
    // 2+Sin(w) is between 1 and 3
    final IExpr range = engine.evalQuiet(F.subst(expr,
        x -> (x.isSin() || x.isCos()) && !x.isFree(w, true) ? F.Interval(F.list(F.CN1, F.C1))
            : F.NIL));
    if (range.isInterval() && range.isFree(w, true)) {
      return decidedSign(IntervalSym.sign((IAST) range, engine));
    }
    final IExpr limit = evalLimitQuiet(expr,
        new LimitData(w, F.CInfinity, F.Rule(w, F.CInfinity), Direction.FROM_BELOW));
    if (limit.isInfinity()) {
      return 1;
    }
    if (limit.isNegativeInfinity()) {
      return -1;
    }
    return limit.isPresent() && limit.isRealResult() && !limit.isPossibleZero(true)
        ? (limit.isNegativeResult() ? -1 : limit.isPositiveResult() ? 1 : 0)
        : 0;
  }

  /**
   * Whether the expression is composed of functions which don't oscillate for <code>w</code> to
   * infinity, so that its sign doesn't change for large <code>w</code>.
   */
  private static boolean isNotOscillating(IExpr expr, ISymbol w, EvalEngine engine) {
    if (expr.isFree(w, true) || expr.equals(w)) {
      return true;
    }
    if (!expr.isAST() || !expr.head().isBuiltInSymbol()) {
      return false;
    }
    if (!((IAST) expr).forAll(x -> isNotOscillating(x, w, engine))) {
      return false;
    }
    final IBuiltInSymbol head = (IBuiltInSymbol) expr.head();
    switch (head.ordinal()) {
      case ID.Power:
        // not (-1)^w or E^(I*w)
        return expr.exponent().isFree(w, true)
            || expr.isFree(x -> x.isComplex() || x.isComplexNumeric(), true)
                && (!expr.base().isFree(w, true) || expr.base().isPositiveResult());
      case ID.Plus:
      case ID.Times:
      case ID.Log:
      case ID.Abs:
      case ID.Max:
      case ID.Min:
      case ID.ArcSin:
      case ID.ArcCos:
      case ID.ArcTan:
      case ID.ArcCot:
      case ID.ArcSec:
      case ID.ArcCsc:
      case ID.ArcSinh:
      case ID.ArcCosh:
      case ID.ArcTanh:
      case ID.ArcCoth:
      case ID.ArcSech:
      case ID.ArcCsch:
      case ID.Erf:
      case ID.Erfc:
      case ID.ProductLog:
      case ID.ExpIntegralEi:
      case ID.LogIntegral:
        return true;
      case ID.Sinh:
      case ID.Cosh:
      case ID.Tanh:
      case ID.Coth:
      case ID.Sech:
      case ID.Csch:
      case ID.Erfi:
        // Sinh(I*w) is I*Sin(w)
        return expr.isFree(x -> x.isComplex() || x.isComplexNumeric(), true);
      default:
        break;
    }
    final LimitData data =
        new LimitData(w, F.CInfinity, F.Rule(w, F.CInfinity), Direction.FROM_BELOW);
    switch (head.ordinal()) {
      case ID.Gamma:
      case ID.LogGamma:
      case ID.PolyGamma:
      case ID.Factorial:
      case ID.HarmonicNumber:
      case ID.Zeta:
        // poles and zeros again and again only on the negative axis
        return ((IAST) expr).forAll(x -> {
          final IExpr limit = x.isFree(w, true) ? x : evalLimitQuiet(x, data);
          return limit.isInfinity() || limit.isRealResult();
        });
      default:
        // Sin(1/w) and BesselJ(0,1/w) are regular
        return head.hasNumericFunctionAttribute() && !LeadTerm.isDiscontinuousHead(head)
            && ((IAST) expr).forAll(x -> {
              final IExpr limit = x.isFree(w, true) ? x : evalLimitQuiet(x, data);
              return limit.isPresent() && limit.isNumericFunction(true) && !limit.isInterval();
            });
    }
  }

  /**
   * <code>Limit[RootSum[f, g], x -> x0]</code> for a finite <code>x0</code> whose root polynomial
   * <code>f</code> is free of the limit variable <code>x</code>: the roots do not move with
   * <code>x</code>, so the summand <code>g</code> (typically <code>Log(x - #1)/...</code> from a
   * differentiated-log antiderivative) is continuous in <code>x</code> unless <code>x0</code> is
   * itself a root. The limit is therefore the direct substitution
   * <code>RootSum[f, g /. x -> x0]</code>, independent of the approach direction.
   *
   * <p>
   * If <code>x0</code> is a root, the substitution introduces a <code>Log(0)</code> term and the
   * RootSum evaluates to <code>ComplexInfinity</code>; that case is declined ({@link F#NIL}) so the
   * generic limit machinery can deal with the singular endpoint.
   *
   * @return the substituted RootSum, or {@link F#NIL} if this shortcut does not apply
   */
  private static IExpr limitRootSum(IExpr function, LimitData data, EvalEngine engine) {
    if (!function.isAST(S.RootSum, 3)) {
      return F.NIL;
    }
    final ISymbol x = data.variable();
    if (!function.first().isFree(x, true)) {
      return F.NIL; // the roots depend on x -> not a plain substitution
    }
    if (data.limitValue().isDirectedInfinity()) {
      return limitRootSumOfLogarithms(function, data, engine);
    }
    IExpr substituted = engine.evalQuiet(function.replaceAll(data.rule()).orElse(function));
    if (substituted.isPresent() && substituted.isFree(x, true) && substituted.isFree(S.Limit)
        && substituted.isIndeterminateFree() && substituted.isFree(S.ComplexInfinity)
        && substituted.isFree(S.DirectedInfinity)) {
      return substituted;
    }
    return F.NIL;
  }

  /**
   * The limit of a <code>RootSum</code> of logarithms <code>c(r)*Log(g(x)+w(r))</code> for a
   * function <code>g</code> which tends to <code>Infinity</code>. There
   * <code>Log(g+w) - Log(g)</code> tends to <code>0</code>, so the limit exists if the sum of all
   * <code>c(r)</code> over the roots is <code>0</code>, as it is for
   * <code>Log((1+x)^(1/8)-r)/r</code> and the roots of <code>r^8-2</code>. The part of the summand
   * without logarithms is free of <code>x</code> and remains.
   *
   * @return {@link F#NIL} if the summand has another form or the sum doesn't vanish
   */
  private static @AllowNIL IExpr limitRootSumOfLogarithms(IExpr function, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    final IExpr form = function.second();
    if (!form.isFunction()) {
      return F.NIL;
    }
    final ISymbol r = F.Dummy("r");
    final IExpr summand = engine.evalQuiet(F.unaryAST1(form, r));
    final Map<IExpr, ISymbol> logarithms = new LinkedHashMap<>();
    IExpr linear = F.subst(summand, e -> e.isLog() && !e.isFree(x, true)
        ? logarithms.computeIfAbsent(e, k -> F.Dummy("log" + logarithms.size()))
        : F.NIL);
    if (logarithms.isEmpty() || !linear.isFree(x, true)) {
      return F.NIL;
    }
    // the sum of the coefficients of all logarithms with the same g
    final Map<IExpr, IASTAppendable> coefficients = new LinkedHashMap<>();
    IExpr rest = linear;
    for (Map.Entry<IExpr, ISymbol> entry : logarithms.entrySet()) {
      engine.checkTimeLimit();
      final IExpr argument = entry.getKey().first();
      if (!argument.isPlus()) {
        return F.NIL;
      }
      final IExpr g = ((IAST) argument).removeIf(term -> term.isFree(x, true)).oneIdentity0();
      if (!g.isFree(r, true)
          || !engine.evalQuiet(F.Limit(g, data.rule())).isInfinity()) {
        return F.NIL;
      }
      final ISymbol log = entry.getValue();
      IExpr coefficient = engine.evalQuiet(F.D(linear, log));
      if (!coefficient.isFree(y -> logarithms.containsValue(y), false)) {
        return F.NIL; // a product of logarithms
      }
      coefficients.computeIfAbsent(g, k -> F.PlusAlloc(2)).append(coefficient);
      rest = F.subst(rest, log, F.C0);
    }
    final IExpr f = function.first();
    for (IASTAppendable coefficient : coefficients.values()) {
      if (!engine.evalQuiet(F.RootSum(f, F.Function(F.List(r), engine.evalQuiet(coefficient))))
          .isZero()) {
        return F.NIL;
      }
    }
    rest = engine.evalQuiet(rest);
    return rest.isZero() ? F.C0 : engine.evalQuiet(F.RootSum(f, F.Function(F.List(r), rest)));
  }

  /**
   * Whether a discontinuous head in <code>expr</code> actually jumps AT the limit point.
   *
   * <p>
   * Refusing substitution for every piecewise-constant head would be safe but needlessly lossy:
   * <code>UnitBox</code> is perfectly continuous at 0, and its limit there really is 1. These
   * functions are constant on each side of their jumps, so evaluating just outside the point on
   * both sides settles it - if the two neighbours and the point itself all agree, no jump lies here
   * and substituting the point is sound.
   *
   * @return <code>true</code> when the values disagree, or when the check cannot be carried out
   */
  private static boolean jumpsAtLimitPoint(IExpr expr, ISymbol variable, IExpr point,
      EvalEngine engine) {
    if (point.isDirectedInfinity()) {
      // At an infinite point there is no "value at the point" to be wrong about: these functions
      // are eventually constant out there and the ordinary machinery handles them. Reporting a
      // jump here would refuse every limit at infinity through a Boole or Piecewise, which is how
      // Probability integrates over a region.
      return false;
    }
    if (!point.isNumericFunction(true)) {
      return true; // nothing to sample around
    }
    // small enough to sit inside one constant piece of these functions at a rational point,
    // large enough to stay exact in rational arithmetic
    final IExpr delta = F.QQ(1, 1000000);
    try {
      IExpr atPoint = engine.evalQuiet(F.subst(expr, variable, point));
      IExpr below = engine.evalQuiet(F.subst(expr, variable, F.Subtract(point, delta)));
      IExpr above = engine.evalQuiet(F.subst(expr, variable, F.Plus(point, delta)));
      if (!atPoint.isNumericFunction(true) || !below.isNumericFunction(true)
          || !above.isNumericFunction(true)) {
        return true;
      }
      return !atPoint.equals(below) || !atPoint.equals(above);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return true;
    }
  }

  /**
   * The expression with the functions which switch their branch at the finite limit point written
   * in a form whose one-sided limits the substitution machinery finds: <code>If</code> and
   * <code>Which</code> of the variable as <code>Piecewise</code>, and for an argument <code>u</code>
   * which is real for real <code>x</code> and vanishes at the point <code>Sign(u)</code> and
   * <code>Arg(u)</code> as <code>Piecewise</code>, <code>ArcCot(u)</code> as
   * <code>ArcTan(1/u)</code> and <code>ArcCoth(u)</code> as <code>ArcTanh(1/u)</code>.
   * <code>ArcCot(x)</code> tends to <code>-Pi/2</code> from below 0 and to <code>Pi/2</code> from
   * above.
   *
   * @return {@link F#NIL} if there is no such function
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr branchSwitchForm(IExpr expr, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    final IExpr point = data.limitValue();
    if (point.isDirectedInfinity() || !point.isNumericFunction(true)) {
      return F.NIL;
    }
    IExpr result = F.subst(expr, e -> {
      if (!e.isAST() || e.isFree(x, true)) {
        return F.NIL;
      }
      if (e.isAST(S.If) || e.isAST(S.Which)) {
        return org.matheclipse.core.eval.PiecewiseUtil.piecewiseExpand((IAST) e, S.Reals);
      }
      if (!e.isAST1() || !(e.isAST(S.Sign) || e.isAST(S.Arg) || e.isAST(S.ArcCot)
          || e.isAST(S.ArcCoth))) {
        return F.NIL;
      }
      IExpr u = e.first();
      if (!isRealOnReals(u, x) || !engine.evalQuiet(F.subst(u, x, point)).isZero()) {
        return F.NIL;
      }
      if (e.isAST(S.ArcCot)) {
        return F.ArcTan(F.Power(u, F.CN1));
      }
      if (e.isAST(S.ArcCoth)) {
        return F.ArcTanh(F.Power(u, F.CN1));
      }
      return org.matheclipse.core.eval.PiecewiseUtil.piecewiseExpand((IAST) e, S.Reals);
    });
    if (result.equals(expr)) {
      return F.NIL;
    }
    // an evaluation which folds the form back, like ArcTan(1/x) into ArcCot(x), gives nothing new
    result = engine.evalQuiet(result);
    return result.equals(expr) ? F.NIL : result;
  }

  /**
   * Whether the circular functions are the only functions in the expression which can oscillate,
   * and all of their arguments have a finite value at a finite limit point: <code>Sin(x)</code> is
   * as regular for <code>x-&gt;1</code> as <code>E^x</code>.
   */
  private static boolean hasBoundedTrigArguments(IExpr expr, ISymbol symbol, IExpr limitValue,
      EvalEngine engine) {
    if (!limitValue.isNumericFunction(true) || limitValue.isDirectedInfinity()) {
      return false;
    }
    return !expr.has(e -> {
      if (!e.isAST() || !e.head().isBuiltInSymbol()) {
        return false;
      }
      if (e.isPower() && !e.base().isFree(symbol, true) && !e.exponent().isNumericFunction(symbol)) {
        // the limit of x^b*Sin(x) holds under a condition for b
        return true;
      }
      if (e.isPower() && !isRegularAt(e.exponent(), symbol, limitValue, engine)) {
        // E^(I/x) oscillates for x->0
        return true;
      }
      switch (((IBuiltInSymbol) e.head()).ordinal()) {
        case ID.Sin:
        case ID.Cos:
        case ID.Tan:
        case ID.Cot:
        case ID.Sec:
        case ID.Csc:
          return !e.isAST1() || !isRegularAt(e.first(), symbol, limitValue, engine);
        case ID.Gamma:
        case ID.LogGamma:
        case ID.Factorial:
        case ID.Factorial2:
        case ID.PolyGamma:
        case ID.Zeta:
        case ID.AiryAi:
        case ID.AiryBi:
        case ID.BesselJ:
        case ID.BesselY:
        case ID.StruveH:
        case ID.StruveL:
          return true;
        default:
          return false;
      }
    }, true);
  }

  /**
   * Whether the argument of a circular function or an exponent is free of the limit variable, a polynomial of it
   * or has a numeric value of moderate size at the limit point.
   */
  private static boolean isRegularAt(IExpr argument, ISymbol symbol, IExpr limitValue,
      EvalEngine engine) {
    if (argument.isFree(symbol, true) || argument.isPolynomial(symbol)) {
      return true;
    }
    if (!argument.isNumericFunction(symbol)) {
      return false;
    }
    IExpr value = engine.evalQuiet(F.N(F.subst(argument, symbol, limitValue)));
    // a large value can be a pole whose denominator isn't exactly 0 in machine arithmetic
    return value.isNumber() && value.isSpecialsFree() && ((INumber) value).abs().evalf() < 1.0e6;
  }

  /**
   * Whether the limit variable appears in elementary functions, and all of their arguments and all
   * exponents with the variable are rational functions with a finite limit at infinity, as in
   * <code>x*(E^(1/x)-1)</code>. The expression has a series expansion at infinity then. It isn't
   * used if an argument approaches a branch cut from the side, because the coefficients are the
   * values on the cut.
   */
  private static boolean hasFiniteArgumentsAtInfinity(IExpr expr, ISymbol symbol,
      boolean negativeInfinity, EvalEngine engine) {
    final boolean[] found = {false};
    final boolean regular = !expr.has(e -> {
      if (!e.isAST() || e.isFree(symbol, true) || e.isPlus() || e.isTimes()) {
        return false;
      }
      final IExpr argument;
      if (e.isPower()) {
        if (e.exponent().isFree(symbol, true)) {
          return !e.exponent().isRational() || (!e.exponent().isInteger()
              && isBesideCutAtInfinity(S.Log, e.base(), symbol, negativeInfinity, engine));
        }
        if (!e.base().isFree(symbol, true)) {
          return true;
        }
        argument = e.exponent();
      } else if (e.isAST1() && e.head().isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) e.head()).ordinal()) {
          case ID.Sin:
          case ID.Cos:
          case ID.Tan:
          case ID.Cot:
          case ID.Sec:
          case ID.Csc:
          case ID.Sinh:
          case ID.Cosh:
          case ID.Tanh:
          case ID.Coth:
          case ID.ArcSin:
          case ID.ArcTan:
          case ID.ArcSinh:
          case ID.ArcTanh:
          case ID.Log:
            argument = e.first();
            break;
          default:
            return true;
        }
      } else {
        return true;
      }
      found[0] = true;
      return !isFiniteRationalAtInfinity(argument, symbol, engine)
          || isBesideCutAtInfinity(e.head(), argument, symbol, negativeInfinity, engine);
    }, true);
    return regular && found[0];
  }

  /**
   * Whether <code>argument</code> tends at infinity to a point on the branch cut of the function
   * <code>head</code> without staying on the axis of the cut, like <code>-1-I/x</code> for
   * <code>Log</code>, which stands for the fractional powers too. An argument which isn't a rational
   * function counts as one if it has complex coefficients.
   */
  private static boolean isBesideCutAtInfinity(IExpr head, IExpr argument, ISymbol symbol,
      boolean negativeInfinity, EvalEngine engine) {
    // the cuts of Log are the negative numbers, of the others the numbers beyond -1 and 1
    final boolean isLog = head == S.Log;
    final boolean isImaginaryCut = head == S.ArcTan || head == S.ArcSinh;
    if (!isLog && !isImaginaryCut && head != S.ArcSin && head != S.ArcTanh) {
      return false;
    }
    final IExpr fraction = engine.evalQuiet(
        F.Together(isImaginaryCut ? F.Expand(F.Times(F.CNI, argument)) : argument));
    if (!fraction.has(e -> (e.isNumber() || e.isNumericFunction(true)) && !e.isRealResult(),
        true)) {
      return false;
    }
    final IExpr numerator = engine.evalQuiet(F.Expand(F.Numerator(fraction)));
    final IExpr denominator = engine.evalQuiet(F.Expand(F.Denominator(fraction)));
    if (!numerator.isPolynomial(symbol) || !denominator.isPolynomial(symbol)) {
      return true;
    }
    final int m = engine.evalQuiet(F.Exponent(numerator, symbol)).toIntDefault();
    final int n = engine.evalQuiet(F.Exponent(denominator, symbol)).toIntDefault();
    if (F.isNotPresent(m) || F.isNotPresent(n)) {
      return true;
    }
    if (m < n && !isLog) {
      // it tends to 0
      return false;
    }
    // the argument tends to c*x^(m-n)
    final IExpr c = engine.evalQuiet(F.N(F.Divide(F.Coefficient(numerator, symbol, F.ZZ(m)),
        F.Coefficient(denominator, symbol, F.ZZ(n)))));
    if (!c.isNumber()) {
      return false;
    }
    final double re = negativeInfinity && ((m - n) & 1) != 0 ? -c.re().evalf() : c.re().evalf();
    final double im = c.im().evalf();
    final double epsilon = 1.0e-10 * Math.max(1.0, Math.abs(re));
    return Math.abs(im) < epsilon && (isLog ? re < 0.0 : Math.abs(re) > 1.0 - epsilon);
  }

  /** Whether <code>expr</code> is a rational function which is finite at infinity. */
  private static boolean isFiniteRationalAtInfinity(IExpr expr, ISymbol symbol, EvalEngine engine) {
    final IExpr fraction = engine.evalQuiet(F.Together(expr));
    final IExpr numerator = engine.evalQuiet(F.Numerator(fraction));
    final IExpr denominator = engine.evalQuiet(F.Denominator(fraction));
    return numerator.isPolynomial(symbol) && denominator.isPolynomial(symbol) && engine
        .evalTrue(F.LessEqual(F.Exponent(numerator, symbol), F.Exponent(denominator, symbol)));
  }

  /** Whether {@code expr} applies a jumping head to the limit variable, and jumps at the point. */
  private static boolean hasJumpAtLimitPoint(IExpr expr, LimitData data, EvalEngine engine) {
    ISymbol variable = data.variable();
    if (!expr.has(e -> e.isAST() && LeadTerm.isDiscontinuousHead(e.head())
        && !e.isFree(variable, true), true)) {
      return false;
    }
    return jumpsAtLimitPoint(expr, variable, data.limitValue(), engine);
  }

  /**
   * Test if a power in <code>substituted</code> has an infinite exponent whose direction is not a
   * number, like <code>E^(s*Infinity)</code>. It is <code>0</code> or infinite depending on the
   * sign of <code>s</code>, but a factor <code>1/Infinity</code> next to it evaluates the product
   * to <code>0</code>.
   */
  private static boolean hasPowerOfUndecidedInfinity(IExpr substituted, EvalEngine engine) {
    return substituted.has(y -> {
      if (!y.isPower() || y.exponent().isFree(z -> z.isDirectedInfinity(), true)) {
        return false;
      }
      IExpr power = engine.evalQuiet(y);
      return power.has(z -> z.isDirectedInfinity() && z.argSize() == 1 && !z.first().isNumber(),
          true) || (power.isPower() && power.exponent().isDirectedInfinity());
    }, true);
  }

  /**
   * Test if a product in <code>substituted</code> has a factor <code>0</code> and a factor with an
   * infinity in it. <code>0*Infinity</code> is <code>Indeterminate</code>, but the sum
   * <code>b+Infinity</code> with a symbol <code>b</code> isn't evaluated, and a product of it with
   * <code>0</code> is <code>0</code>: the value of <code>(b+c*Log(x))/Log(x)</code> at
   * <code>Infinity</code>.
   */
  private static boolean hasZeroTimesInfinity(IExpr substituted, EvalEngine engine) {
    return substituted.has(y -> {
      if (!y.isTimes()) {
        return false;
      }
      boolean zero = false;
      boolean infinite = false;
      for (IExpr factor : (IAST) y) {
        final IExpr value = factor.isAtom() ? factor : engine.evalQuiet(factor);
        zero |= value.isZero();
        infinite |= !value.isNumber() && !value.isSpecialsFree();
      }
      return zero && infinite;
    }, true);
  }

  private static IExpr evalReplaceAll(IExpr expression, LimitData data, EvalEngine engine) {
    // Direct substitution assumes continuity at the limit point. For an UNKNOWN function
    // f(...) whose arguments contain the limit variable, continuity is not justified -
    // e.g. Limit(x*f(x)^2/(x^2+f(x)^4), x->0) depends on f (f=Sqrt gives 1/2, not 0) and
    // must stay unevaluated, exactly as the substitution x->0 would wrongly suggest 0.
    final ISymbol variable = data.variable();
    if (expression.has(e -> e.isUserSymbolFunction()
        && !e.isFree(variable, true), true)) {
      return F.NIL;
    }
    // The same argument for the built-in heads that jump: substituting reports the value AT the
    // point, which at a jump is not the value approached from either side. Only refuse where a
    // jump actually sits, so the many points at which these functions are continuous keep working.
    if (hasJumpAtLimitPoint(expression, data, engine)) {
      return F.NIL;
    }
    if (hasUndecidedPole(expression, data.rule(), false, engine)) {
      return F.NIL;
    }
    IExpr result = expression.replaceAll(data.rule());
    if (result.isPresent() && data.limitValue().isDirectedInfinity()
        && (hasUnresolvedInfiniteCall(result, engine) || hasInfiniteSummands(result, engine)
            || hasPowerOfUndecidedInfinity(result, engine))) {
      // f(Infinity) - f(Infinity) cancels to 0 although nothing about f at infinity is known
      return F.NIL;
    }
    if (result.isPresent()) {
      final IExpr substituted = result;
      result = engine.evalQuiet(result);
      if (result.isComplexInfinity()) {
        // ComplexInfinity is what the substitution reports at a POLE - precisely the case in
        // which the continuity assumption above does NOT hold. On the real line the one-sided
        // limits at a simple pole are +Infinity and -Infinity, so the two-sided limit does not
        // exist (Gamma(z) at 0, Zeta(z) at 1, like 1/z at 0). Leave it to the machinery below,
        // which resolves the pole and compares the two sides.
        return F.NIL;
      }
      if (ASTSeriesData.hasVanishingDenominator(result, engine)) {
        // a pole whose denominator doesn't evaluate to 0, like x^2-x+a at (1+Sqrt(1-4*a))/2
        return F.NIL;
      }
      if (result.isNumericFunction(true) && hasZeroTimesInfinity(substituted, engine)) {
        return F.NIL;
      }
      if (result.isNumericFunction(true) || result.isInfinity() || result.isNegativeInfinity()) {
        return IntervalSym.toAccumBoundsIndeterminate(result);
      }
    }
    return F.NIL;
  }

  /**
   * <code>PolyLog(2, c*x^k)</code> with a number <code>c</code> and <code>k &gt; 0</code> written
   * with the inversion formula
   * <code>PolyLog(2, u) == -Pi^2/6 - Log(-u)^2/2 - PolyLog(2, 1/u)</code>, where
   * <code>Log(-c*x^k) == Log(-c) + k*Log(x)</code> for <code>x &gt; 0</code>: the argument of
   * the new PolyLog goes to 0 when <code>x</code> goes to Infinity.
   *
   * @return {@link F#NIL} if there is no such PolyLog
   */
  private static IExpr invertedPolyLog(IExpr expr, IExpr x, EvalEngine engine) {
    final boolean[] exponentialArgument = new boolean[1];
    IExpr result = F.subst(expr, y -> {
      if (y.isAST(S.PolyLog, 3) && y.first().isNumEqualInteger(F.C2) && !y.second().isFree(x)) {
        IExpr u = y.second();
        IExpr exponential = exponentialGrowth(u, x, engine);
        if (exponential.isPresent()) {
          // u == c*E^a with a real linear a which tends to Infinity: Log(-u) == Log(-c) + a
          IExpr c = engine.evaluate(F.Divide(u, F.Exp(exponential)));
          IExpr logMinusC =
              engine.evaluate(F.Plus(F.Log(F.Abs(c)), F.Times(F.CI, F.Arg(F.Negate(c)))));
          IExpr log = F.Plus(logMinusC, exponential);
          exponentialArgument[0] = true;
          // the square multiplied out: its x^2 meets the x^2 of another summand
          IExpr square = engine.evaluate(F.Expand(F.Times(F.CN1D2, F.Sqr(log))));
          return F.Plus(F.Times(F.CN1D6, F.Sqr(S.Pi)), square,
              F.Negate(F.PolyLog(F.C2, F.Power(u, F.CN1))));
        }
        IExpr k = engine.evaluate(F.Exponent(u, x));
        if (!k.isRational() || !k.isPositive()) {
          return F.NIL;
        }
        IExpr c = engine.evaluate(F.Divide(u, F.Power(x, k)));
        if (!c.isFree(x) || c.isZero()) {
          return F.NIL;
        }
        // Log(-c) as Log(Abs(c)) + I*Arg(-c), which evaluates for a complex c
        IExpr logMinusC = engine.evaluate(F.Plus(F.Log(F.Abs(c)), F.Times(F.CI, F.Arg(F.Negate(c)))));
        {
          IExpr log = F.Plus(logMinusC, F.Times(k, F.Log(x)));
          return F.Plus(F.Times(F.CN1D6, F.Sqr(S.Pi)), F.Times(F.CN1D2, F.Sqr(log)),
              F.Negate(F.PolyLog(F.C2, F.Power(u, F.CN1))));
        }
      }
      return F.NIL;
    });
    if (result.equals(expr)) {
      return F.NIL;
    }
    IExpr evaluated = engine.evaluate(result);
    if (!exponentialArgument[0]) {
      return evaluated;
    }
    // the summands with the PolyLog as sums, and the others as they are:
    // -I/Sqrt(3)*(-Pi^2/6-(c+x)^2/2-PolyLog(2,1/u)) as a product went through Simplify, which
    // evaluates the PolyLog of complex arguments numerically, in 12 seconds
    if (!evaluated.isPlus()) {
      return multipliedOutPolyLog(evaluated, engine);
    }
    IASTAppendable sum = F.PlusAlloc(evaluated.argSize());
    for (IExpr summand : (IAST) evaluated) {
      sum.append(multipliedOutPolyLog(summand, engine));
    }
    return engine.evaluate(sum);
  }

  /** <code>term</code> multiplied out if it contains a PolyLog and isn't large. */
  private static IExpr multipliedOutPolyLog(IExpr term, EvalEngine engine) {
    return term.isFree(S.PolyLog, true) || term.leafCount() >= 400 ? term
        : engine.evaluate(F.Expand(term));
  }

  /**
   * The exponent <code>a</code> of <code>u == c*E^a</code> with a constant <code>c != 0</code> and
   * <code>a == m*x + b</code>, <code>m &gt; 0</code> and <code>b</code> real, or {@link F#NIL}.
   */
  private static IExpr exponentialGrowth(IExpr u, IExpr x, EvalEngine engine) {
    IExpr a = F.NIL;
    if (u.isExp()) {
      a = u.exponent();
    } else if (u.isTimes()) {
      for (IExpr factor : (IAST) u) {
        if (factor.isExp() && !factor.exponent().isFree(x)) {
          if (a.isPresent()) {
            return F.NIL;
          }
          a = factor.exponent();
        } else if (!factor.isFree(x)) {
          return F.NIL;
        }
      }
    }
    if (a.isNIL() || !a.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    IExpr m = engine.evaluate(F.D(a, x));
    IExpr b = engine.evaluate(F.subst(a, x, F.C0));
    if (!m.isFree(x) || !m.isPositiveResult() || !b.isRealResult()) {
      return F.NIL;
    }
    return a;
  }

  /** A sum with more than one summand which is infinite at the limit point. */
  private static boolean hasInfiniteSummands(IExpr expr, EvalEngine engine) {
    if (!expr.isPlus()) {
      return false;
    }
    int infinite = 0;
    for (IExpr summand : (IAST) expr) {
      if (summand.has(y -> y.isDirectedInfinity(), true)) {
        IExpr value = engine.evalQuiet(summand);
        if (!value.isNumber() && !value.isFree(y -> y.isDirectedInfinity(), true)) {
          infinite++;
        }
      }
    }
    return infinite > 1;
  }

  /**
   * A function call with an infinite argument which stays unevaluated, like
   * <code>PolyLog(3, I*Infinity)</code>: its value at infinity is not known.
   */
  private static boolean hasUnresolvedInfiniteCall(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    if (ast.isPlus() || ast.isTimes() || ast.isPower() || ast.isList()) {
      for (IExpr arg : ast) {
        if (hasUnresolvedInfiniteCall(arg, engine)) {
          return true;
        }
      }
      return false;
    }
    if (ast.isDirectedInfinity() || !ast.has(y -> y.isDirectedInfinity(), true)) {
      return false;
    }
    IExpr value = engine.evalQuiet(ast);
    return value.isAST(ast.head()) && value.has(y -> y.isDirectedInfinity(), true);
  }

  private static IExpr evaluateLimit(IExpr function, IAST rule, Direction direction,
      final EvalEngine engine) {
    ISymbol symbol = (ISymbol) rule.arg1();
    IExpr limit = rule.arg2();
    try {
      // Airy functions and Subfactorial of a growing argument: as factors they may be replaced by
      // their leading asymptotic forms, which the machinery below can rank - before the features of
      // the function are collected: Subfactorial becomes a Gamma
      if (limit.isInfinity()
          && function.has(e -> LimitGruntz.isUnrewritableGrowth(e, symbol), true)) {
        IExpr leading = LimitGruntz.leadingGrowthFactors(function, symbol, direction, true, engine);
        if (leading.isPresent()) {
          function = engine.evaluate(leading);
        }
      }

      // one traversal for the four special-function gates below (Ei/Erfc/Gamma-family)
      SpecialFunctionFeatures special = new SpecialFunctionFeatures(function, symbol);

      if (special.factorialPower && isFactorialPowerPoint(function, symbol, limit, engine)) {
        IExpr leading = limit.isInfinity() || limit.isNegativeInfinity() //
            ? leadingFactorialPowers(function, symbol, engine)
            : function;
        IExpr product = ASTSeriesData.replaceFactorialPowers(leading, symbol, limit, engine);
        if (!product.equals(function)) {
          IExpr value =
              evalLimitQuiet(product, new LimitData(symbol, limit, rule, direction));
          if (value.isPresent() && value.isFree(S.Limit, true) && isWellFormedLimitValue(value)) {
            return value;
          }
          // the limit may be found for the function itself
        }
      }
      // ExpIntegralEi(base + shift), shift -> 0 (Ei(x - E^(-E^x))): the difference
      // Ei(base+shift) - Ei(base) is an unresolved oo - oo, resolved by the same order-2 Taylor
      // as the Gamma differences (Ei'(x) = E^x/x), thesis #64. Ei is not in the Gamma
      // special-function block below, so handle it here.
      if ((limit.isInfinity() || limit.isNegativeInfinity()) && GAMMA_POLE_SHIFT_DEPTH.get() < 3
          && special.eiShiftArg) {
        function = expandGammaShifts(function, rule, direction, engine);
      }

      // ExpIntegralEi(a*x+b) with a real a and a non-real b, whose real part tends to -Infinity:
      // off its cut Ei(u) == -ExpIntegralE(1,-u) + I*Pi*Sign(Im(u)), which tends to +-I*Pi and not
      // to the Ei(-Infinity) == 0 of the real axis; CosIntegral(u) == CosIntegral(-u) +
      // I*Pi*Sign(Im(u)) tends to +-I*Pi
      if ((limit.isInfinity() || limit.isNegativeInfinity()) && special.eiVarArg) {
        IExpr offCut = offCutAtInfinity(function, symbol, limit.isInfinity(), engine);
        if (offCut.isPresent()) {
          function = offCut;
        }
      }

      // Sqrt(1-x^2)/Sqrt(-1+x^2) is the constant I for x > 1, but L'Hopital's rule goes round in
      // a circle on it: Sqrt(-p) == I*Sqrt(p) where p > 0 on the side of the approach
      if (direction != Direction.TWO_SIDED && limit.isReal()) {
        IExpr oneRadicand = oppositeRadicands(function, symbol, limit, direction, engine);
        if (oneRadicand.isPresent()) {
          function = engine.evaluate(oneRadicand);
        }
      }

      // Hypergeometric2F1(a,b,c,z) with z -> -Infinity: the connection formula to 1/z gives the
      // powers (-z)^(-a) and (-z)^(-b) which decide the limit
      if ((limit.isInfinity() || limit.isNegativeInfinity())
          && function.has(y -> y.isAST(S.Hypergeometric2F1, 5) && !y.isFree(symbol), true)) {
        IExpr connected = hypergeometric2F1AtInfinity(function, rule, engine);
        if (connected.isPresent()) {
          function = connected;
        }
      }

      if (!limit.isDirectedInfinity()
          && function.has(y -> y.isAST(S.Hypergeometric2F1, 5) && !y.isFree(symbol), true)) {
        final IExpr atOne = zeroBalancedAtOne(function, symbol, limit, engine);
        if (atOne.isPresent()) {
          final IExpr value = engine.evalQuiet(F.Limit(atOne, rule,
              F.Rule(S.Direction, direction == Direction.FROM_BELOW ? F.C1
                  : direction == Direction.FROM_ABOVE ? F.CN1 : S.Reals)));
          if (value.isFree(S.Limit, true) && value.isIndeterminateFree()) {
            return value;
          }
        }
      }

      // HypergeometricPFQ of an argument z -> -Infinity in a product: its leading term
      if ((limit.isInfinity() || limit.isNegativeInfinity())
          && function.has(y -> y.isAST(S.HypergeometricPFQ, 4) && !y.isFree(symbol), true)) {
        IExpr leading = hypergeometricPFQAtInfinity(function, rule, engine);
        if (leading.isPresent()) {
          function = leading;
        }
      }

      // The incomplete Gamma(a,g) where g -> 0 or g -> Infinity, also along the imaginary axis:
      // the antiderivatives of x^p*Sin(x^n) and x^p*E^(-a*x^n) are of this form, and their limits
      // at both ends of the range are what a definite integral is made of.
      if (INCOMPLETE_GAMMA_DEPTH.get() < 3
          && hasIncompleteGamma(function, symbol)) {
        int gammaDepth = INCOMPLETE_GAMMA_DEPTH.get();
        INCOMPLETE_GAMMA_DEPTH.set(gammaDepth + 1);
        try {
          IExpr gammaResult = incompleteGammaLimit(function, rule, direction, engine);
          if (gammaResult.isPresent() && gammaResult.isFree(S.Limit)
              && gammaResult.isIndeterminateFree()) {
            return gammaResult;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // ignore - continue with the general machinery
        } finally {
          INCOMPLETE_GAMMA_DEPTH.set(gammaDepth);
        }
      }

      // ExpIntegralEi(g) with g -> 0 at a finite limit point: Ei has a logarithmic branch point at
      // 0 (Ei(g) ~ EulerGamma + Log(g) + g + g^2/4), which Symja's Series does not provide, so
      // e.g. E^(2*Ei(-x))/x^2 at x->0 never resolves. Substitute the near-0 series (an exact
      // asymptotic equality that preserves the limit) and resolve the rewritten form via a direct
      // depth-guarded evaluateLimit, adopting only a clean result (thesis #59).
      if (!limit.isInfinity() && !limit.isNegativeInfinity() && GAMMA_POLE_SHIFT_DEPTH.get() < 3
          && special.eiVarArg) {
        IExpr expanded = hit(Strategy.EI_NEAR_ZERO, expandEiNearZero(function, rule, direction, engine));
        if (expanded.isPresent() && !expanded.equals(function)) {
          int eiDepth = GAMMA_POLE_SHIFT_DEPTH.get();
          GAMMA_POLE_SHIFT_DEPTH.set(eiDepth + 1);
          try {
            IExpr eiResult = evaluateLimit(engine.evaluate(expanded), rule, direction, engine);
            if (eiResult.isPresent() && eiResult.isFree(S.Limit)
                && eiResult.isIndeterminateFree()) {
              return eiResult;
            }
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            // ignore - continue with the unexpanded function
          } finally {
            GAMMA_POLE_SHIFT_DEPTH.set(eiDepth);
          }
        }
      }

      // Erfc(z) with z -> +Infinity is exponentially small, and neither Series nor Asymptotic
      // provides its expansion at Infinity - so x*Erfc(x)*E^(x^2) never resolves (no denominator
      // for L'Hopital either) and Erfc(x+c/x)/Erfc(x) has to be reconstructed from derivatives.
      // Substitute the standard asymptotic expansion (an exact asymptotic equality that preserves
      // the limit - see expandErfcAtInfinity for the truncation order) and resolve the rewritten
      // form, adopting only a clean result.
      //
      // The rewritten form is a pure exp/log expression - Gruntz territory - and it is handed to
      // GruntzLimit FIRST, deliberately bypassing the general machinery: the expansion produces
      // shapes like rational(x)*E^(vanishing) (x/(x+1/x)*E^(-2-1/x^2) for Erfc(x+1/x)/Erfc(x)),
      // on which timesLimit and lHospitalesRule recurse into each other with an exponential
      // fan-out and never terminate. The general path stays as the fallback.
      if (ERFC_ASYMPTOTIC_DEPTH.get() < 3 && special.erfcVarArg) {
        // the expansion carries its remainder c*R with a symbol c: a limit which depends on c
        // probes the dropped orders, and is tried again with more terms
        ISymbol remainder = F.Dummy("erfcR");
        for (int order : new int[] {1, 3, 6}) {
          IExpr expanded = hit(Strategy.ERFC_ASYMPTOTIC,
              expandErfcAtInfinity(function, rule, direction, order, remainder, engine));
          if (expanded.isNIL() || expanded.equals(function)) {
            break;
          }
          int erfcDepth = ERFC_ASYMPTOTIC_DEPTH.get();
          ERFC_ASYMPTOTIC_DEPTH.set(erfcDepth + 1);
          try {
            expanded = engine.evaluate(expanded);
            IExpr erfcResult =
                LimitGruntz.evaluateLimit(expanded, symbol, limit, direction, engine);
            if (erfcResult.isNIL() || !erfcResult.isFree(S.Limit)
                || !erfcResult.isIndeterminateFree()) {
              erfcResult = evaluateLimit(expanded, rule, direction, engine);
            }
            if (erfcResult.isPresent() && erfcResult.isFree(S.Limit)
                && erfcResult.isIndeterminateFree() && erfcResult.isFree(remainder)) {
              return erfcResult;
            }
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            // ignore - continue with the unexpanded function
          } finally {
            ERFC_ASYMPTOTIC_DEPTH.set(erfcDepth);
          }
        }
      }

      // Dominant-term rule for a sum of exponential towers at +-Infinity: the difference E^A - E^B
      // of two towers can grind indefinitely in the mrv machinery even when E^A alone and the ratio
      // E^B/E^A both resolve in under a second (thesis #80/8.3). When one summand strictly
      // out-grows
      // all others the sum's limit is that summand's limit; adopt only a clean result, so a
      // same-order sum (genuine cancellation) falls through to the normal machinery unchanged.
      if ((limit.isInfinity() || limit.isNegativeInfinity()) && DOMINANT_TERM_DEPTH.get() < 2
          && function.isPlus() && function.argSize() >= 2
          && ((IAST) function).count(t -> hasDivergentExpFactor(t, symbol)) >= 2) {
        int domDepth = DOMINANT_TERM_DEPTH.get();
        DOMINANT_TERM_DEPTH.set(domDepth + 1);
        try {
          IExpr dominant =
              hit(Strategy.DOMINANT_TERM, dominantTermLimit((IAST) function, rule, direction, engine));
          if (dominant.isPresent() && dominant.isFree(S.Limit) && dominant.isIndeterminateFree()) {
            return dominant;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // ignore - continue with the normal machinery
        } finally {
          DOMINANT_TERM_DEPTH.set(domDepth);
        }
      }

      // E^(same-order tower difference): the engine stores E^(E^p)/E^(E^q) as E^(E^p - E^q), a
      // single E^ of a Plus of two towers whose exponents differ by a vanishing amount - the mrv
      // machinery grinds on it. Linearize E^p - E^q ~ E^q*(p-q) at the exponent level and adopt
      // only
      // a clean result (thesis 8.14).
      if ((limit.isInfinity() || limit.isNegativeInfinity()) && DOMINANT_TERM_DEPTH.get() < 2
          && function.isPower() && function.base() == S.E && function.exponent().isPlus()
          && function.exponent().argSize() == 2 && ((IAST) function.exponent()).count(
              t -> t.hasVariableExponent(symbol)) >= 2) {
        int towerDepth = DOMINANT_TERM_DEPTH.get();
        DOMINANT_TERM_DEPTH.set(towerDepth + 1);
        try {
          IExpr reduced =
              hit(Strategy.TOWER_DIFF, reduceExpOfTowerDiff(function, rule, direction, engine));
          if (reduced.isPresent() && reduced.isFree(S.Limit) && reduced.isIndeterminateFree()) {
            return reduced;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // ignore - continue with the normal machinery
        } finally {
          DOMINANT_TERM_DEPTH.set(towerDepth);
        }
      }

      // The one-argument HarmonicNumber joins this list because FunctionExpand rewrites it to
      // EulerGamma + PolyGamma(0, n+1) - the form the whole Gamma pipeline below understands.
      // Two conditions on that:
      // - the rewrite must stay LOCAL to Limit; as an auto-evaluation it would also expand
      // HarmonicNumber(1/2), HarmonicNumber(Sqrt(2)), ... which have to stay unevaluated
      // - the generalized HarmonicNumber(n, r) is excluded: it has no digamma form, and routing
      // it through the Gamma pipeline displaces the substitution that resolves
      // Limit(HarmonicNumber(m,5), m->Infinity) to Zeta(5)
      // CONSTANT BASE RAISED TO A DIVERGENT EXPONENT.
      // b^f with b a positive constant is continuous in f, so if f has a limit of +-Infinity the
      // answer follows immediately. This has to run BEFORE the Gamma pipeline below: substituting
      // Stirling for a Gamma inside an exponent turns it into an exponential of an exponential,
      // and E^(Gamma(x)-x) then grinds indefinitely - even though its exponent Gamma(x)-x resolves
      // to Infinity on its own in milliseconds.
      if ((limit.isInfinity() || limit.isNegativeInfinity()) && function.isExponentialIn(symbol)) {
        IExpr base = function.base();
        if (base.equals(S.E) || (base.isReal() && base.isPositiveResult())) {
          IExpr exponentLimit = evalLimitQuiet(function.exponent(), //
              new LimitData(symbol, limit, rule, direction));
          if (exponentLimit.isInfinity()) {
            return base.equals(S.E) || engine.evalTrue(F.Greater(base, F.C1)) //
                ? F.CInfinity
                : F.C0;
          }
          if (exponentLimit.isNegativeInfinity()) {
            return base.equals(S.E) || engine.evalTrue(F.Greater(base, F.C1)) //
                ? F.C0
                : F.CInfinity;
          }
        }
      }

      if (special.gammaOrHarmonic) {
        function = engine.evaluate(F.FunctionExpand(function));
        if (limit.isInfinity() || limit.isNegativeInfinity()) {
          // Gamma(x+a) whose shifts differ by integers cancel exactly as rational functions:
          // Gamma(x-1)*Gamma(x+3)/Gamma(x+1)^2 is (x+1)*(x+2)/((x-1)*x)
          IExpr aligned = alignIntegerShiftedGammas(function, symbol, engine);
          if (aligned.isPresent()) {
            function = aligned;
            if (function.isFree(g -> g.isAST(S.Gamma) || g.isAST(S.Hyperfactorial), true)) {
              return evalLimit(function, new LimitData(symbol, limit, rule, direction), engine);
            }
          }
        }

        // Gamma(base + shift) with a diverging base and a shift -> 0 (Gamma(x + 1/Gamma(x)),
        // Gamma(x + E^(-x))): a difference Gamma(base+shift) - Gamma(base) is an unresolved
        // oo - oo. Substitute the order-2 Taylor expansion in the shift so the leading
        // Gamma'(base)*shift = Gamma(base)*PolyGamma(0,base)*shift term surfaces for the mrv
        // machinery (thesis #70/#75/#76/#77). Shares the anti-ping-pong pole-shift budget.
        if ((limit.isInfinity() || limit.isNegativeInfinity()) && GAMMA_POLE_SHIFT_DEPTH.get() < 3
            && function.has(g -> g.isAST(S.Gamma, 2) && g.first().isPlus(), true)) {
          function = expandGammaShifts(function, rule, direction, engine);
        }

        // Shift Gamma arguments away from their poles using the exact recurrence
        // Gamma(z) = Gamma(z+m+1)/(z*(z+1)*...*(z+m)) whenever the argument's limit is a
        // non-positive integer. This turns e.g. x*Gamma(x) at x->0 into Gamma(x+1) (limit 1)
        // and x - Gamma(1/x) at x->Infinity into x - x*Gamma(1+1/x) (limit EulerGamma).
        // FunctionExpand applies the opposite rewrite Gamma(1+z) -> z*Gamma(z), so the shifted
        // form must be resolved by a direct depth-guarded evalLimit and only a clean result
        // adopted - substituting it back into `function` ping-pongs forever.
        int poleShiftDepth = GAMMA_POLE_SHIFT_DEPTH.get();
        if (poleShiftDepth < 3) {
          final LimitData poleData = new LimitData(symbol, limit, rule, direction);
          IExpr shifted = F.subst(function, sub -> {
            if (sub.isAST(S.Gamma, 2)) {
              IExpr z = sub.first();
              try {
                IExpr zLim = evalLimitQuiet(z, poleData);
                if (zLim.isInteger()) {
                  int m = -zLim.toIntDefault();
                  if (m >= 0 && m <= 12) { // pole at 0, -1, ..., -12
                    IASTAppendable den = F.TimesAlloc(m + 1);
                    for (int k = 0; k <= m; k++) {
                      den.append(F.Plus(z, F.ZZ(k)));
                    }
                    return F.Divide(F.Gamma(F.Plus(z, F.ZZ(m + 1))), den.oneIdentity1());
                  }
                }
              } catch (RuntimeException rex) {
                Errors.rethrowsInterruptException(rex);
                // fall through - leave this Gamma unshifted
              }
            }
            return F.NIL;
          });
          if (shifted.isPresent() && !shifted.equals(function)) {
            GAMMA_POLE_SHIFT_DEPTH.set(poleShiftDepth + 1);
            try {
              IExpr shiftedResult = evalLimit(engine.evaluate(shifted), poleData, engine);
              if (shiftedResult.isPresent() && shiftedResult.isFree(S.Limit)
                  && shiftedResult.isIndeterminateFree()
                  && !hasNestedDirectedInfinity(shiftedResult)) {
                return hit(Strategy.GAMMA_POLE_SHIFT, shiftedResult);
              }
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              // ignore - continue with the unshifted function
            } finally {
              GAMMA_POLE_SHIFT_DEPTH.set(poleShiftDepth);
            }
          }
        }

        // Apply Stirling's approximation exclusively for limits approaching Infinity
        if (limit.isInfinity()) {

          // A nested divergent Gamma logarithm Log(Gamma(Gamma(x))) / LogGamma(Gamma(x)) ranks with
          // its leading Stirling order Gamma(x)*Log(Gamma(x)), which already outranks E^x - but the
          // full additive expansion leaves a Gamma difference that strands the mrv machinery, and
          // the Exp(Limit(Log(...))) trick below only wraps another Log around it. Substitute the
          // pure leading product and adopt the result exclusively when it is 0 or +-Infinity, where
          // the dropped lower-order terms provably cannot change the ranking (thesis #50).
          if (GAMMA_POLE_SHIFT_DEPTH.get() < 3 && function.has(sub -> {
            IExpr g = sub.isLog() && sub.first().isAST(S.Gamma, 2) ? sub.first().first()
                : sub.isAST(S.LogGamma, 2) ? sub.first() : F.NIL;
            return g.isPresent() && isNestedGammaArg(g, symbol);
          }, true)) {
            IExpr leading = hit(Strategy.LEADING_LOG_GAMMA, leadingLogGamma(function, symbol));
            if (leading.isPresent() && !leading.equals(function)) {
              int leadDepth = GAMMA_POLE_SHIFT_DEPTH.get();
              GAMMA_POLE_SHIFT_DEPTH.set(leadDepth + 1);
              try {
                IExpr leadingResult =
                    evaluateLimit(engine.evaluate(leading), rule, direction, engine);
                if (leadingResult.isPresent() && leadingResult.isFree(S.Limit)
                    && leadingResult.isIndeterminateFree() && (leadingResult.isInfinity()
                        || leadingResult.isNegativeInfinity() || leadingResult.isZero())) {
                  return leadingResult;
                }
              } catch (RuntimeException rex) {
                Errors.rethrowsInterruptException(rex);
                // ignore - continue with the unexpanded function
              } finally {
                GAMMA_POLE_SHIFT_DEPTH.set(leadDepth);
              }
            }
          }

          // the Stirling series carries its remainder: a limit which depends on it probes the
          // dropped orders and is tried again with more terms
          ISymbol stirlingRemainder = F.Dummy("stirlingR");
          final IExpr stirlingInput = function;
          for (int terms : new int[] {1, 2, 4}) {
            IExpr stirlingResult = LimitGruntz.withStirlingOrder(terms, stirlingRemainder,
                () -> stirlingLimit(stirlingInput, symbol, limit, rule, direction, engine));
            if (stirlingResult.isNIL()) {
              break;
            }
            if (stirlingResult.isFree(stirlingRemainder)) {
              return stirlingResult;
            }
          }
        }
      }

      if (direction == Direction.TWO_SIDED) {
        IExpr temp = S.Limit.evalDownRule(engine, F.Limit(function, rule));
        if (temp.isPresent()) {
          return hit(Strategy.RULE_TABLE, temp);
        }
      }
      LimitData data = new LimitData(symbol, limit, rule, direction);
      IExpr result = evalLimit(function, data, engine);

      // LAST-RESORT SERIES RETRY.
      // The leading-term fast path runs structurally only, because letting it expand a series on
      // every call costs far more than it saves. Here, though, every heuristic has already
      // declined, so the expansion is worth paying for once: it is what resolves a difference of
      // poles whose singular parts cancel, including with a symbolic exponent - the shape
      // (n+1)*x^(n+1)/(x^(n+1)-1) - x/(x-1) at x -> 1, whose answer n/2 no other path finds.
      if ((result.isNIL() || result.isIndeterminate()) && !SERIES_LIMIT_RETRY.get()
          && limit.isNumericFunction() && !limit.isDirectedInfinity()) {
        SERIES_LIMIT_RETRY.set(Boolean.TRUE);
        try {
          IExpr seriesResult = seriesLeadingTermLimit(function, data, engine);
          if (seriesResult.isPresent()) {
            return hit(Strategy.SERIES_RETRY, seriesResult);
          }
        } finally {
          SERIES_LIMIT_RETRY.set(Boolean.FALSE);
        }
      }

      return result;

    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(symbol, rex);
    }
    return F.NIL;
  }

  /**
   * The accumulation range of a sum of bounded oscillations
   * <code>c1*Sin(g1) + c2*Cos(g2) + ...</code> at <code>x -> +/-Infinity</code>, where every
   * <code>gi</code> diverges.
   *
   * <p>
   * Two cases, decided by whether the arguments oscillate at asymptotically <b>different</b> rates
   * (<code>Limit(gi/gj)</code> is <code>0</code> or infinite) or at the <b>same</b> rate
   * (<code>Limit(gi/gj)</code> is a finite non-zero constant):
   *
   * <ul>
   * <li>different rates - the phases are asymptotically independent, so the sum comes arbitrarily
   * close to every value of the interval-arithmetic sum of the summand ranges: the result is
   * <code>Interval({-A, A})</code> with <code>A = Sum(|ci|)</code>. Note this is an
   * <b>enclosure</b>, exactly as interval arithmetic gives it - <code>Sin(x)+Cos(x)+Sin(x^2)</code>
   * yields <code>Interval({-3,3})</code> though its true closure is
   * <code>+/-(Sqrt(2)+1)</code>.</li>
   * <li>same rate - the summands stay phase-locked and the range depends on their relative phases,
   * which this rule does not compute; the limit simply does not exist:
   * {@link S#Indeterminate}.</li>
   * </ul>
   *
   * @return {@link F#NIL} if the expression is not such a sum, or a growth comparison of the
   *         arguments could not be decided
   */
  private static IExpr oscillatingEnvelope(IExpr expr, IAST rule, Direction direction,
      EvalEngine engine) {
    if (!expr.isPlus()) {
      return F.NIL;
    }
    IExpr limitPoint = rule.arg2();
    if (!limitPoint.isInfinity() && !limitPoint.isNegativeInfinity()) {
      return F.NIL;
    }
    ISymbol x = (ISymbol) rule.arg1();
    IAST plusAST = (IAST) expr;
    java.util.List<IExpr> arguments = new java.util.ArrayList<IExpr>(plusAST.argSize());
    IExpr amplitude = F.C0;
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr term = plusAST.get(i);
      IExpr coefficient = F.C1;
      IExpr oscillation = F.NIL;
      if (term.isSin() || term.isCos()) {
        oscillation = term;
      } else if (term.isTimes()) {
        IAST timesAST = (IAST) term;
        IASTAppendable rest = F.TimesAlloc(timesAST.argSize());
        for (int j = 1; j < timesAST.size(); j++) {
          IExpr factor = timesAST.get(j);
          if ((factor.isSin() || factor.isCos()) && !factor.first().isFree(x, true)) {
            if (oscillation.isPresent()) {
              // a product of two oscillations has an amplitude this rule cannot read off
              return F.NIL;
            }
            oscillation = factor;
          } else {
            rest.append(factor);
          }
        }
        coefficient = engine.evaluate(rest.oneIdentity1());
      }
      if (oscillation.isNIL() || !coefficient.isFree(x, true) || !coefficient.isRealResult()) {
        return F.NIL;
      }
      // a non-diverging argument means the summand converges - not an oscillation
      IExpr argument = oscillation.first();
      IExpr argumentLimit = evaluateLimit(argument, rule, direction, engine);
      if (argumentLimit.isNIL()
          || (!argumentLimit.isInfinity() && !argumentLimit.isNegativeInfinity())) {
        return F.NIL;
      }
      arguments.add(argument);
      amplitude = engine.evaluate(F.Plus(amplitude, F.Abs(coefficient)));
    }
    if (arguments.size() < 2) {
      return F.NIL;
    }

    boolean independentRates = false;
    for (int i = 1; i < arguments.size(); i++) {
      IExpr ratio = evaluateLimit(engine.evaluate(F.Divide(arguments.get(i), arguments.get(0))),
          rule, direction, engine);
      if (ratio.isNIL() || ratio.isIndeterminate()) {
        return F.NIL; // growth comparison undecided - leave the limit to the normal machinery
      }
      if (ratio.isZero() || ratio.isInfinity() || ratio.isNegativeInfinity()
          || ratio.isDirectedInfinity()) {
        independentRates = true;
      } else if (!ratio.isRealResult()) {
        return F.NIL;
      }
    }
    if (!independentRates) {
      // phase-locked summands: the limit does not exist and this rule cannot narrow the range
      return S.Indeterminate;
    }
    if (!amplitude.isRealResult()) {
      return F.NIL;
    }
    return F.Interval(F.List(engine.evaluate(F.Negate(amplitude)), amplitude));
  }

  /**
   * The circular functions of <code>k*x+a+I*b</code> and the hyperbolic functions of
   * <code>I*k*x+a+I*b</code> with real numbers <code>k, a, b</code> as circular functions of the
   * real <code>k*x+a</code>: <code>Sin(x+I)</code> is
   * <code>Cosh(1)*Sin(x)+I*Sinh(1)*Cos(x)</code>. The denominators have no zero.
   *
   * @return {@link F#NIL} if there is no such function
   */
  private static @AllowNIL IExpr withRealTrigArguments(IExpr expr, ISymbol x, EvalEngine engine) {
    final boolean[] found = new boolean[1];
    final IExpr result = F.subst(expr, t -> {
      if (!t.isAST1() || t.isFree(x, true)) {
        return F.NIL;
      }
      final boolean hyperbolic =
          t.isFunctionID(ID.Sinh, ID.Cosh, ID.Tanh, ID.Coth, ID.Sech, ID.Csch);
      if (!hyperbolic && !t.isTrigFunction()) {
        return F.NIL;
      }
      final IExpr[] linear = t.first().linear(x);
      if (linear == null || !linear[0].isNumericFunction(true)
          || !linear[1].isNumericFunction(true)) {
        return F.NIL;
      }
      final IExpr factor = hyperbolic ? F.CI : F.C1;
      final IExpr k = engine.evalQuiet(F.Times(factor, linear[1]));
      final IExpr shift = engine.evalQuiet(F.Expand(F.Times(factor, linear[0])));
      final IExpr b = engine.evalQuiet(F.Im(shift));
      if (k.isZero() || !k.isRealResult() || b.isZero() || !b.isRealResult()) {
        return F.NIL;
      }
      final IExpr u = F.Plus(F.Times(k, x), F.Re(shift));
      final IExpr real = realTrigArgument(((IAST) t).headID(), u, b);
      found[0] |= real.isPresent();
      return real;
    });
    return found[0] ? result : F.NIL;
  }

  /** The function with the <code>id</code> of <code>u+I*b</code>, or of <code>-I*(u+I*b)</code>. */
  private static @AllowNIL IExpr realTrigArgument(int id, IExpr u, IExpr b) {
    final IExpr twoU = F.Times(F.C2, u);
    final IExpr twoB = F.Times(F.C2, b);
    final IExpr sin = F.Plus(F.Times(F.Sin(u), F.Cosh(b)), F.Times(F.CI, F.Cos(u), F.Sinh(b)));
    final IExpr cos = F.Subtract(F.Times(F.Cos(u), F.Cosh(b)), F.Times(F.CI, F.Sin(u), F.Sinh(b)));
    // 2*Abs(Sin(u+I*b))^2 and 2*Abs(Cos(u+I*b))^2
    final IExpr sinSquare = F.Subtract(F.Cosh(twoB), F.Cos(twoU));
    final IExpr cosSquare = F.Plus(F.Cosh(twoB), F.Cos(twoU));
    switch (id) {
      case ID.Sin:
        return sin;
      case ID.Sinh:
        return F.Times(F.CNI, sin);
      case ID.Cos:
      case ID.Cosh:
        return cos;
      case ID.Tan:
      case ID.Tanh:
        return F.Times(id == ID.Tan ? F.C1 : F.CNI,
            F.Divide(F.Plus(F.Sin(twoU), F.Times(F.CI, F.Sinh(twoB))), cosSquare));
      case ID.Cot:
      case ID.Coth:
        return F.Times(id == ID.Cot ? F.C1 : F.CI,
            F.Divide(F.Subtract(F.Sin(twoU), F.Times(F.CI, F.Sinh(twoB))), sinSquare));
      case ID.Sec:
      case ID.Sech:
        return F.Divide(F.Times(F.C2, F.subst(cos, F.CI, F.CNI)), cosSquare);
      case ID.Csc:
      case ID.Csch:
        return F.Times(id == ID.Csc ? F.C1 : F.CI,
            F.Divide(F.Times(F.C2, F.subst(sin, F.CI, F.CNI)), sinSquare));
      default:
        return F.NIL;
    }
  }

  /**
   * <code>GammaRegularized(a, z)</code> for <code>a -> Infinity</code> and
   * <code>BetaRegularized(z, a, b)</code>, if a parameter tends to <code>Infinity</code>: the
   * distribution functions of variables with the mean <code>a</code> and the variance
   * <code>a</code>, and with the mean <code>a/(a+b)</code> and the variance
   * <code>a*b/(a+b)^3</code>, which tend to the normal distribution.
   *
   * @return {@link F#NIL} if the parameters are bounded or a limit isn't known
   */
  private static @AllowNIL IExpr regularizedLimit(IAST f, LimitData data, EvalEngine engine) {
    if (f.argSize() < 2 || f.argSize() > 3) {
      return F.NIL;
    }
    if (f.isAST(S.GammaRegularized)) {
      final IExpr a = f.arg1();
      if (!evalLimitQuiet(a, data).isInfinity()) {
        return F.NIL;
      }
      final IExpr upper = gammaTail(a, f.arg2(), data, engine);
      if (f.isAST2() || upper.isNIL()) {
        return upper;
      }
      final IExpr lower = gammaTail(a, f.arg3(), data, engine);
      return lower.isPresent() ? engine.evaluate(F.Subtract(upper, lower)) : F.NIL;
    }
    if (!f.isAST3()) {
      return F.NIL;
    }
    final IExpr z = f.arg1();
    final IExpr a = f.arg2();
    final IExpr b = f.arg3();
    final IExpr z0 = evalLimitQuiet(z, data);
    if (!z0.isPresent() || !z0.isRealResult() || z0.isNegativeResult()
        || !engine.evalTrue(F.LessEqual(z0, F.C1))) {
      return F.NIL;
    }
    final IExpr a0 = evalLimitQuiet(a, data);
    final IExpr b0 = evalLimitQuiet(b, data);
    if (a0.isInfinity() && b0.isInfinity()) {
      final IExpr sum = F.Plus(a, b);
      return normalDistribution(F.Times(F.Subtract(z, F.Divide(a, sum)),
          F.Sqrt(F.Divide(F.Power(sum, F.C3), F.Times(a, b)))), data, engine);
    }
    final boolean isLower = b0.isInfinity() && a0.isPositiveResult();
    if (!isLower && !(a0.isInfinity() && b0.isPositiveResult())) {
      return F.NIL;
    }
    // the smallest and the largest of many values: a Gamma distribution next to 0 and 1
    final IExpr c = evalLimitQuiet(
        engine.evaluate(isLower ? F.Times(z, b) : F.Times(F.Subtract(F.C1, z), a)), data);
    if (c.isInfinity()) {
      return isLower ? F.C1 : F.C0;
    }
    if (!c.isRealResult() || c.isNegativeResult()) {
      return F.NIL;
    }
    return engine.evaluate(isLower ? F.GammaRegularized(a0, F.C0, c)
        : F.GammaRegularized(b0, c));
  }

  /** The limit of <code>GammaRegularized(a, z)</code> for <code>a -> Infinity</code>. */
  private static @AllowNIL IExpr gammaTail(IExpr a, IExpr z, LimitData data, EvalEngine engine) {
    final IExpr ratio = evalLimitQuiet(engine.evaluate(F.Divide(z, a)), data);
    if (ratio.isZero()) {
      return F.C1;
    }
    if (ratio.isInfinity()) {
      return F.C0;
    }
    if (!ratio.isPositiveResult()) {
      return F.NIL;
    }
    if (ratio.isOne()) {
      return normalDistribution(F.Divide(F.Subtract(a, z), F.Sqrt(a)), data, engine);
    }
    final IExpr isSmall = engine.evaluate(F.Less(ratio, F.C1));
    return isSmall.isTrue() ? F.C1 : isSmall.isFalse() ? F.C0 : F.NIL;
  }

  /** The normal distribution function at the limit of <code>x</code>. */
  private static @AllowNIL IExpr normalDistribution(IExpr x, LimitData data, EvalEngine engine) {
    final IExpr limit = evalLimitQuiet(engine.evaluate(x), data);
    if (limit.isInfinity()) {
      return F.C1;
    }
    if (limit.isNegativeInfinity()) {
      return F.C0;
    }
    return limit.isPresent() && limit.isRealResult() && limit.isFree(data.variable(), true)
        ? engine.evaluate(F.Times(F.C1D2, F.Erfc(F.Divide(limit, F.Negate(F.CSqrt2)))))
        : F.NIL;
  }

  private static boolean isTrigWithPoles(IExpr x) {
    return x.isFunctionID(ID.Tan, ID.Cot, ID.Sec, ID.Csc);
  }

  /**
   * Whether <code>u</code> is built from continuous real functions of <code>x</code>, so that it
   * takes every value between two of its values. <code>Round(x)</code> only takes integers and
   * <code>x+I</code> has no real values.
   */
  public static boolean isContinuousAndReal(IExpr u, IExpr x) {
    return u.isFree(t -> t.isComplex() || t.isComplexNumeric()
        || t.isAST() && !t.isFree(x, true) && !(t.isPlus() || t.isTimes() || t.isPower()
            || t.isFunctionID(ID.Log, ID.Abs, ID.Sin, ID.Cos, ID.ArcTan, ID.ArcSinh, ID.Sinh,
                ID.Cosh, ID.Tanh)),
        true);
  }

  /** Whether <code>expr</code> is a rational function of the two symbols. */
  private static boolean isRationalIn(IExpr expr, ISymbol s, ISymbol c) {
    if (expr.equals(s) || expr.equals(c) || expr.isFree(s, true) && expr.isFree(c, true)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(t -> isRationalIn(t, s, c));
    }
    return expr.isPower() && expr.exponent().isInteger() && isRationalIn(expr.base(), s, c);
  }

  /**
   * An expression with <code>Tan, Cot, Sec</code> or <code>Csc</code> of an argument
   * <code>u</code> which grows without bound, as a rational function of <code>Sin(u)</code> and
   * <code>Cos(u)</code>. If a pole at the zeros of one of them stays, there is a pole beyond every
   * bound and no limit, however fast the other factors decay: <code>E^(-x)*Tan(x)</code>. The
   * poles of <code>Sin(2*x)*Tan(x)</code> cancel.
   *
   * @return {@link S#Indeterminate}, the expression without the poles or {@link F#NIL} if neither
   *         is known
   */
  private static @AllowNIL IExpr trigPoles(IExpr expr, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    if (!expr.isFree(t -> !t.isFree(x, true)
        && (t.isFunctionID(ID.Sinh, ID.Cosh, ID.Tanh, ID.Coth, ID.Sech, ID.Csch)
            || t.isPower() && !t.exponent().isInteger()
                && !t.base().isFree(b -> b.isTrigFunction() && !b.isFree(x, true), true)),
        true)) {
      return F.NIL;
    }
    final IExpr expanded = engine.evalQuiet(F.TrigExpand(expr));
    final Set<IExpr> arguments = new TreeSet<>();
    expanded.has(t -> {
      if ((isTrigWithPoles(t) || t.isSin() || t.isCos()) && !t.isFree(x, true)) {
        arguments.add(t.first());
      }
      return false;
    }, true);
    if (arguments.size() != 1) {
      return F.NIL;
    }
    final IExpr u = arguments.iterator().next();
    if (!isContinuousAndReal(u, x)) {
      return F.NIL;
    }
    final IExpr growth = evalLimitQuiet(u, data);
    if (!growth.isInfinity() && !growth.isNegativeInfinity()) {
      return F.NIL;
    }
    final ISymbol s = F.Dummy("s");
    final ISymbol c = F.Dummy("c");
    final IExpr substituted = F.subst(expanded, t -> {
      if (!t.isAST1() || !t.first().equals(u)) {
        return F.NIL;
      }
      switch (((IAST) t).headID()) {
        case ID.Sin:
          return s;
        case ID.Cos:
          return c;
        case ID.Tan:
          return F.Divide(s, c);
        case ID.Cot:
          return F.Divide(c, s);
        case ID.Sec:
          return F.Power(c, F.CN1);
        case ID.Csc:
          return F.Power(s, F.CN1);
        default:
          return F.NIL;
      }
    });
    if (!isRationalIn(substituted, s, c)) {
      // ArcTan(Tan(x)) has jumps instead of poles
      return F.NIL;
    }
    final IExpr together = engine.evalQuiet(F.Together(substituted));
    final IExpr denominator = engine.evalQuiet(F.Denominator(together));
    if (denominator.isFree(s, true) && denominator.isFree(c, true)) {
      return engine.evalQuiet(
          F.subst(together, t -> t.equals(s) ? F.Sin(u) : t.equals(c) ? F.Cos(u) : F.NIL));
    }
    final IExpr numerator = engine.evalQuiet(F.Numerator(together));
    for (ISymbol zero : new ISymbol[] {s, c}) {
      final ISymbol one = zero == s ? c : s;
      if (engine.evalQuiet(F.subst(denominator, zero, F.C0)).isZero()
          && !isZeroAt(numerator, zero, one, F.C1, engine)
          && !isZeroAt(numerator, zero, one, F.CN1, engine)) {
        return S.Indeterminate;
      }
    }
    return F.NIL;
  }

  private static boolean isZeroAt(IExpr expr, ISymbol zero, ISymbol one, IExpr value,
      EvalEngine engine) {
    return engine.evalTrue(F.PossibleZeroQ(F.subst(F.subst(expr, zero, F.C0), one, value)));
  }

  /**
   *
   * @param function The original function being analyzed for oscillating special functions.
   * @param symbol The variable with respect to which the limit is being taken.
   * @param limitValue The value that the variable is approaching in the limit.
   * @param data Additional data related to the limit calculation.
   * @return True if the function contains oscillating special functions, false otherwise.
   */
  private static boolean isOscillatingSpecial(final IExpr function, final ISymbol symbol,
      final IExpr limitValue, LimitData data) {
    return function.has(expr -> {
      if (expr.isAST() && expr.head().isBuiltInSymbol()) {
        int id = ((IBuiltInSymbol) expr.head()).ordinal();

        // Functions with poles at every negative integer → oscillate wildly as arg → -Infinity
        if (id == ID.Gamma || id == ID.LogGamma || id == ID.Factorial || id == ID.Factorial2
            || id == ID.PolyGamma || id == ID.Zeta) {
          IAST ast = (IAST) expr;
          IExpr arg = (id == ID.PolyGamma && ast.argSize() == 3) ? ast.arg2() : ast.arg1();
          IExpr argLim =
              evalLimitQuiet(arg, new LimitData(symbol, limitValue, data.rule(), data.direction()));
          if (argLim.isNegativeInfinity()) {
            return true;
          }
        }

        // Real-valued trig functions oscillate as their argument → ±Infinity
        if (id == ID.Sin || id == ID.Cos || id == ID.Tan || id == ID.Cot || id == ID.Sec
            || id == ID.Csc) {
          if (function.isTimes()) {
            // For Times: only oscillating if no co-factor decays to zero (undamped)
            boolean hasDampingFactor = ((IAST) function).exists(factor -> {
              if (factor.isSin() || factor.isCos()
                  || factor.isFunctionID(ID.Tan, ID.Cot, ID.Sec, ID.Csc)) {
                return false; // skip the trig term itself
              }
              IExpr factorLim = evalLimitQuiet(factor,
                  new LimitData(symbol, limitValue, data.rule(), data.direction()));
              if (factorLim.isZero()) {
                return true;
              }
              // a co-factor with a parameter whose limit is not decided, like E^(-s*x) with an
              // unknown sign of s, may damp the oscillation as well
              return !factor.isFree(z -> z.isSymbol() && !z.equals(symbol)
                  && !z.isConstantAttribute() && !z.isBuiltInSymbol(), true)
                  && (factorLim.isNIL() || !factorLim.isFree(S.Limit)
                      || factorLim.isConditionalExpression()
                      || !factorLim.isFree(z -> z.isSymbol() && !z.isConstantAttribute()
                          && !z.isBuiltInSymbol(), true));
            });
            if (!hasDampingFactor) {
              IAST ast = (IAST) expr;
              IExpr arg = ast.arg1();
              IExpr argLim = evalLimitQuiet(arg,
                  new LimitData(symbol, limitValue, data.rule(), data.direction()));
              if (argLim.isInfinity() || argLim.isNegativeInfinity()) {
                return true;
              }
            }
          } else if (function.isPlus()) {
            // an oscillating term which is small beside a divergent one, like Sin(x) in
            // x^4+Sin(x) or x*Sin(x) in x^2+x*Sin(x), doesn't keep the sum from diverging
            boolean indeterminate = false;
            for (int i = 1; i < function.size(); i++) {
              IExpr termLimit = evalLimitQuiet(function.get(i), data);
              if (termLimit.isIndeterminate()) {
                indeterminate = true;
                break;
              }
            }
            if (indeterminate && dominantPart((IAST) function, data).isNIL()) {
              return true;
            }
          }
        }

        // NOTE: hyperbolic Sinh/Cosh/Tanh/Coth/Sech/Csch are deliberately NOT treated as
        // oscillating here. They converge or diverge monotonically, so their limits - including
        // undamped products such as 2*Cosh(x)*E^x - are determinate and are resolved by the
        // hyperbolic->exponential rewrite in evalLimit. Flagging Sinh/Cosh as Indeterminate here
        // produced wrong results and poisoned signInf/Gruntz.

        // Airy functions AiryAi and AiryBi: oscillate for real negative arguments → -Infinity
        if (id == ID.AiryAi || id == ID.AiryBi) {
          IAST ast = (IAST) expr;
          IExpr arg = ast.arg1();
          IExpr argLim =
              evalLimitQuiet(arg, new LimitData(symbol, limitValue, data.rule(), data.direction()));
          if (argLim.isNegativeInfinity()) {
            return true;
          }
        }

        // Bessel functions BesselJ and BesselY oscillate for real arguments → +Infinity
        // (they behave like damped sinusoids, but the damping goes to 0, not to a finite value).
        // Struve functions StruveH and StruveL: similar oscillatory behaviour to Bessel
        if (id == ID.BesselJ || id == ID.BesselY || id == ID.StruveH || id == ID.StruveL) {
          // StruveH(n, x) of a number n >= 1 tends to 2/Pi or to Infinity, the oscillating part to 0
          if (expr.argSize() == 2 && !(id == ID.StruveH && expr.first().isRational()
              && !((IRational) expr.first()).isLT(F.C1))) {
            IAST ast = (IAST) expr;
            IExpr arg = ast.arg2(); // second argument is the variable argument
            IExpr argLim = evalLimitQuiet(arg,
                new LimitData(symbol, limitValue, data.rule(), data.direction()));
            if (argLim.isInfinity() || argLim.isNegativeInfinity()) {
              return true;
            }
          }
        }
      }
      return false;
    }, true);
  }

  /**
   * Try L'hospitales rule. See <a href="http://en.wikipedia.org/wiki/L%27H%C3%B4pital%27s_rule">
   * Wikipedia L'Hôpital's rule</a>
   *
   * @param numerator
   * @param denominator
   * @param data the limits data definition
   * @param engine
   * @return
   */
  private static IExpr lHospitalesRule(IExpr numerator, IExpr denominator, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    int recursionLimit = engine.getRecursionLimit();
    int currentDepth = engine.getRecursionCounter();
    // Only the OUTERMOST L'Hopital application may establish the relative recursion budget.
    // Each nested application re-reading the current depth would EXTEND the ceiling by
    // another budget-increment forever - on derivative-growing ratios (E^Gamma(x)/Gamma(x):
    // every round multiplies in Gamma*PolyGamma factors) the renewing budget let the D-tree
    // recursion run to a raw JVM StackOverflowError instead of the graceful
    // RecursionLimitExceeded below.
    boolean outermostBudget = !LHOSPITAL_BUDGET_ACTIVE.get();
    try {
      if (outermostBudget && (recursionLimit <= 0
          || recursionLimit > currentDepth + Config.LIMIT_LHOSPITAL_RECURSION_LIMIT)) {
        // Give L'Hopital a safe relative budget to prevent instant starvation inside Gruntz
        engine.setRecursionLimit(currentDepth + Config.LIMIT_LHOSPITAL_RECURSION_LIMIT);
        LHOSPITAL_BUDGET_ACTIVE.set(Boolean.TRUE);
      }
      engine.incRecursionCounter();
      if (data.limitValue.isInfinity() || data.limitValue.isNegativeInfinity()) {
        if (!numerator.isPower() && denominator.isPower()
            && denominator.exponent().equals(F.C1D2)) {
          IFraction frac = (IFraction) denominator.exponent();
          if (frac.numerator().isOne()) {
            IInteger exp = frac.denominator(); // == 2
            IExpr expr = engine.evalQuiet(F.Times(F.D(F.Power(numerator, exp), x),
                F.Power(F.D(denominator.base(), x), F.CN1)));
            if (expr.isTimes() && expr.leafCount() < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT) {
              expr = engine.evalQuiet(F.Simplify(expr));
            }
            expr = evalLimit(expr, data, engine);
            if (expr.isNumber()) {
              return F.Power(expr, frac);
            }
          }
        }
      }
      if (numerator.isPowerFraction()) {
        return hit(Strategy.LHOSPITAL,
            lHospitalesRuleWithNumeratorRoot((IAST) numerator, denominator, data, engine));
      }
      IExpr expr =
          engine.evalQuiet(F.Times(F.D(numerator, x), F.Power(F.D(denominator, x), F.CN1)));
      // Derivative-growing ratios (E^Gamma(x)/Gamma(x): each round multiplies in
      // Gamma*PolyGamma factors) blow up combinatorially - evaluating the grown expression
      // later triggers E^(Plus)-auto-Expand recursion deep enough for a raw
      // StackOverflowError. L'Hopital cannot converge on such shapes; refuse by size.
      if (expr.leafCount() > 2000) {
        return F.NIL;
      }
      if (expr.isTimes() && expr.leafCount() < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT) {
        expr = engine.evalQuiet(F.Simplify(expr));
      }
      if (expr.isFree(v -> v == S.D || v == S.Derivative, true)) {
        IExpr limit = evalLimit(expr, data, engine);
        if (limit.isPresent() && !limit.isNumber() && limit.isFree(S.Limit)) {
          // each application of the rule nests the previous quotient: s/(s-1) after 13 steps of
          // Zeta(s,x)/x^(1-s) was -1+s*(-1+s*(...)); the same value over a common denominator
          IExpr reduced = engine.evalQuiet(F.Together(limit));
          if (reduced.isPresent() && reduced.leafCount() < limit.leafCount()) {
            return reduced;
          }
        }
        return limit;
      }
    } catch (RecursionLimitExceeded rle) {
      //
    } finally {
      if (outermostBudget && LHOSPITAL_BUDGET_ACTIVE.get()) {
        LHOSPITAL_BUDGET_ACTIVE.set(Boolean.FALSE);
      }
      engine.setRecursionLimit(recursionLimit);
      engine.decRecursionCounter();
    }
    return F.NIL;
  }

  /**
   * The <code>numerator</code> is of the form <code>base ^ (n/root)</code>. L'hospital rule is
   * tried for <code>{base ^ n, denominator ^ root}</code> and the result returned as <code>
   * result ^ (1/root)</code>.
   *
   * @param numerator is of the form <code>Power(base,n/root)</code>
   * @param denominator
   * @param data
   * @param engine
   * @return
   */
  private static IExpr lHospitalesRuleWithNumeratorRoot(IAST numerator, IExpr denominator,
      LimitData data, EvalEngine engine) {
    // see github #230
    final ISymbol x = data.variable();
    final IFraction exponentFraction = (IFraction) numerator.exponent();
    final IInteger n = exponentFraction.numerator();
    final IInteger root = exponentFraction.denominator();
    final IExpr newNumerator = engine.evalQuiet(F.Power(numerator.base(), n));
    final IExpr newDenominator = engine.evalQuiet(F.Power(denominator, root));
    final IExpr expr =
        engine.evalQuiet(F.Times(F.D(newNumerator, x), F.Power(F.D(newDenominator, x), F.CN1)));
    // see lHospitalesRule: refuse derivative blow-ups by size
    if (expr.leafCount() > 2000) {
      return F.NIL;
    }
    final IExpr temp = evalLimit(expr, data, engine);
    if (temp.isPresent()) {
      return F.Power(temp, F.QQ(F.C1, root));
    }
    return F.NIL;
  }

  /**
   * Solve for example:<br>
   * <code>Limit(Gamma(1/t),t->Infinity) ==> Infinity</code> <br>
   * <code>Limit(Gamma(1/t),t->-Infinity)  ==> -Infinity</code>
   *
   * @param ast
   * @param data
   * @param limitValue <code>Infinity</code> or <code>-Infinity</code>
   * @return
   */
  private static IExpr limitInfinityZero(IAST ast, LimitData data, final IAST limitValue) {
    Direction direction = limitValue.isNegativeInfinity() ? //
        Direction.FROM_BELOW //
        : Direction.FROM_ABOVE;
    Direction dataDirection = data.direction();
    if (dataDirection == Direction.TWO_SIDED || dataDirection == direction) {
      EvalEngine engine = EvalEngine.get();
      int variableArgPosition = -1;
      for (int i = 1; i < ast.size(); i++) {
        if (!ast.get(i).isFree(data.variable())) {
          if (variableArgPosition == -1) {
            variableArgPosition = i;
          } else {
            // more than 1 argument contains the variable
            return F.NIL;
          }
        }
      }
      if (variableArgPosition > 0) {
        IExpr arg1 = evalLimitQuiet(ast.get(variableArgPosition), data);
        if (arg1.isZero()) {
          // the argument approaches 0 from the side of its sign, not from the side the variable
          // approaches infinity from: -E^(-x) runs to 0 from below as x -> Infinity
          int side = decidedSign(signAtLimitPoint(ast.get(variableArgPosition), data, engine));
          if (side == 0) {
            return F.NIL;
          }
          LimitData tempData = new LimitData(data.variable(), F.C0,
              F.Rule(data.variable(), F.C0), side > 0 ? Direction.FROM_ABOVE : Direction.FROM_BELOW);
          return evalLimitQuiet(ast.setAtCopy(variableArgPosition, data.variable()), tempData);
        }
      }
    }
    return F.NIL;
  }

  // private static IExpr mapLimit(final IAST ast, LimitData data) {
  // return ast.mapThread(data.limit(null), 1);
  // }

  /**
   * Evaluate the limits of the arguments of the <code>function</code> and evaluate the <code>
   * function</code> with these new arguments if available.
   *
   * @param function
   * @param data the data for the limit
   * @param engine
   * @return {@link F#NIL} if evaluation wasn't successful
   */
  private static IExpr limitNumericFunctionArgs(IAST function, LimitData data, EvalEngine engine) {
    if (hasJumpAtLimitPoint(function, data, engine)) {
      // substituting the arguments' limits into the head assumes continuity, which is exactly
      // what these heads lack at a jump
      return F.NIL;
    }
    IASTMutable functionLimitArgs = F.NIL;
    for (int i = 1; i < function.size(); i++) {
      IExpr arg = function.get(i);
      if (!arg.isFree(data.variable())) {
        IExpr temp = evalLimitQuiet(arg, data);
        if (temp.isPresent() && temp.isFree(data.variable()) && temp.isNumericFunction(true)) {
          if (functionLimitArgs.isNIL()) {
            functionLimitArgs = function.copy();
          }
          functionLimitArgs.set(i, temp);
        }
      }
    }
    if (functionLimitArgs.isPresent()) {
      IExpr temp = engine.evaluate(functionLimitArgs);
      if (!temp.isIndeterminate() && !temp.isComplexInfinity()) {
        return temp;
      }
    }
    return F.NIL;
  }

  /**
   * See: <a href="http://en.wikibooks.org/wiki/Calculus/Infinite_Limits">Limits at Infinity of
   * Rational Functions</a>
   *
   * @param numeratorPoly
   * @param denominatorPoly
   * @param symbol the variable for which to approach to the limit
   * @param limit the limit value
   * @param data the limit expression which the variable should approach to
   * @return
   */
  private static IExpr limitsInfinityOfRationalFunctions(ExprPolynomial numeratorPoly,
      ExprPolynomial denominatorPoly, ISymbol symbol, IExpr limit, LimitData data) {
    long numDegree = numeratorPoly.degree();
    long denomDegree = denominatorPoly.degree();
    if (numDegree > denomDegree) {
      // If the numerator has the highest term, then the fraction is
      // called "top-heavy". If, when you divide the numerator
      // by the denominator the resulting exponent on the variable is
      // even, then the limit (at both \infty and -\infty) is
      // \infty. If it is odd, then the limit at \infty is \infty, and the
      // limit at -\infty is -\infty.
      long oddDegree = (numDegree + denomDegree) % 2;
      if (oddDegree == 1) {
        return data.limit(F.Times(F.Divide(numeratorPoly.leadingBaseCoefficient(),
            denominatorPoly.leadingBaseCoefficient()), limit));
      } else {
        return data.limit(F.Times(F.Divide(numeratorPoly.leadingBaseCoefficient(),
            denominatorPoly.leadingBaseCoefficient()), F.CInfinity));
      }
    } else if (numDegree < denomDegree) {
      // If the denominator has the highest term, then the fraction is
      // called "bottom-heavy" and the limit (at both \infty
      // and -\infty) is zero.
      return F.C0;
    }
    // If the exponent of the highest term in the numerator matches the
    // exponent of the highest term in the denominator,
    // the limit (at both \infty and -\infty) is the ratio of the
    // coefficients of the highest terms.
    return F.Divide(numeratorPoly.leadingBaseCoefficient(),
        denominatorPoly.leadingBaseCoefficient());
  }

  /**
   * Try l'Hospitales rule for numerator and denominator expression.
   *
   * @param numerator
   * @param denominator
   * @param data the limit data definition
   * @param engine
   * @return <code>F.NIL</code> if no limit was found
   */
  /**
   * An exponent above which a power's size in leaves stops being a useful measure of the work it
   * represents.
   *
   * <p>
   * Ordinary symbolic expressions do not carry powers anywhere near this large, and the tidying
   * steps guarded by it do nothing useful to a monomial anyway.
   */
  private static final int LARGE_INTEGER_EXPONENT = 100;

  /**
   * Whether {@code expr} carries an integer power large enough that its leaf count understates it.
   *
   * <p>
   * <code>20000*x^19999</code> is five leaves, so every leaf-count gate waves it through - but
   * simplifying it takes seconds, which is most of what
   * <code>Limit((x^20000-1)/(x-1), x -&gt; 1)</code> used to spend. Leaf count cannot see an
   * exponent, so ask about the exponent directly.
   */
  private static boolean hasLargeIntegerExponent(IExpr expr) {
    return expr.has(e -> {
      if (!e.isPower() || !e.exponent().isInteger()) {
        return false;
      }
      int exponent = e.exponent().toIntDefault();
      // not representable as an int means far beyond the threshold
      return F.isNotPresent(exponent) || Math.abs(exponent) > LARGE_INTEGER_EXPONENT;
    }, true);
  }

  private static IExpr numeratorDenominatorLimit(IExpr numerator, IExpr denominator, LimitData data,
      EvalEngine engine) {
    IExpr numValue;
    IExpr denValue;
    if (denominator.isOne() && numerator.isTimes()) {
      return data.mapLimit((IAST) numerator);
    }
    if (!denominator.isNumber() || denominator.isZero()) {
      int recursionLimit = engine.getRecursionLimit();
      int currentDepth = engine.getRecursionCounter();
      // Shares the ONE L'Hopital budget with lHospitalesRule: only the outermost holder may
      // establish it - re-extending per nesting level lets derivative-growing ratios run to
      // a raw StackOverflowError (see lHospitalesRule).
      boolean outermostBudget = !LHOSPITAL_BUDGET_ACTIVE.get();
      try {
        if (outermostBudget && (recursionLimit <= 0
            || recursionLimit > currentDepth + Config.LIMIT_LHOSPITAL_RECURSION_LIMIT)) {
          // Give L'Hopital a safe relative budget
          engine.setRecursionLimit(currentDepth + Config.LIMIT_LHOSPITAL_RECURSION_LIMIT);
          LHOSPITAL_BUDGET_ACTIVE.set(Boolean.TRUE);
        }
        IExpr result = F.NIL;
        denValue = evalLimitQuiet(denominator, data);
        if (denValue.isIndeterminate()) {
          return F.NIL;
        } else if (denValue.isZero()) {
          numValue = evalLimitQuiet(numerator, data);
          if (numValue.isZero()) {
            return hit(Strategy.LHOSPITAL, lHospitalesRule(numerator, denominator, data, engine));
          }
          return F.NIL;
        } else if (denValue.isInfinity()) {
          numValue = evalLimitQuiet(numerator, data);
          if (numValue.isInfinity()) {
            return hit(Strategy.LHOSPITAL, lHospitalesRule(numerator, denominator, data, engine));
          } else if (numValue.isNegativeInfinity()) {
            numerator = engine.evaluate(numerator.negate());
            numValue = evalLimitQuiet(numerator, data);
            if (numValue.isInfinity()) {
              result = lHospitalesRule(numerator, denominator, data, engine);
              if (result.isPresent()) {
                return result.negate();
              }
            }
          }
          return F.NIL;
        } else if (denValue.isNegativeInfinity()) {
          denominator = engine.evaluate(denominator.negate());
          denValue = evalLimitQuiet(denominator, data);
          if (denValue.isInfinity()) {
            numValue = evalLimitQuiet(numerator, data);
            if (numValue.isInfinity()) {
              result = lHospitalesRule(numerator, denominator, data, engine);
              if (result.isPresent()) {
                return result.negate();
              }
            } else if (numValue.isNegativeInfinity()) {
              numerator = engine.evaluate(numerator.negate());
              numValue = evalLimitQuiet(numerator, data);
              if (numValue.isInfinity()) {
                return hit(Strategy.LHOSPITAL, lHospitalesRule(numerator, denominator, data, engine));
              }
            }
          }
          return F.NIL;
        }
      } catch (RecursionLimitExceeded rle) {
        engine.setRecursionLimit(recursionLimit);
      } finally {
        if (outermostBudget && LHOSPITAL_BUDGET_ACTIVE.get()) {
          LHOSPITAL_BUDGET_ACTIVE.set(Boolean.FALSE);
        }
        engine.setRecursionLimit(recursionLimit);
      }
    }
    return F.NIL;
  }

  /**
   * Rewrite a {@link S#Piecewise} condition so that evaluating it <b>at</b> the limit point answers
   * the question "does this piece govern the neighbourhood on the given side?".
   *
   * <p>
   * That is the substitution of the limit variable by <code>limit -/+ epsilon</code>, which for a
   * comparison against the limit point is a fixed table - a boundary is either relaxed <b>into</b>
   * the approached side or tightened <b>out</b> of it:
   *
   * <pre>
   * FROM_BELOW:  x &lt; c  -&gt; x &lt;= c    x &gt;= c -&gt; x &gt; c
   * FROM_ABOVE:  x &gt; c  -&gt; x &gt;= c    x &lt;= c -&gt; x &lt; c
   * both:        x == c -&gt; False     x != c -&gt; True
   * </pre>
   *
   * The remaining comparisons already evaluate correctly at the limit point and stay untouched.
   * Without the tightening half a piece like <code>x &gt;= c</code> is counted for the from-BELOW
   * limit too - it is True at <code>c</code> - although it is False everywhere strictly below
   * <code>c</code>, and a Piecewise whose two branches meet at <code>c</code> comes back
   * {@link S#Indeterminate} on both sides.
   *
   * <p>
   * Comparisons nested in {@link S#And}/{@link S#Or}/{@link S#Not} are reached by the substitution;
   * an {@link S#Inequality} is first unfolded into the conjunction it stands for.
   */
  private static IExpr boundaryCondition(IExpr condition, IExpr variable, IExpr limit,
      Direction direction) {
    return F.subst(condition, y -> {
      if (y.isAST(S.Inequality) && y.size() >= 4) {
        // Inequality(a, op1, b, op2, c) is the conjunction op1(a,b) && op2(b,c) - unfold it so
        // every comparison passes through the table below
        IAST inequality = (IAST) y;
        IASTAppendable and = F.ast(S.And, inequality.size() / 2);
        for (int i = 1; i + 2 < inequality.size(); i += 2) {
          and.append(F.binaryAST2(inequality.get(i + 1), inequality.get(i), inequality.get(i + 2)));
        }
        return boundaryCondition(and, variable, limit, direction);
      }
      if (y.isAST2()) {
        IAST comparison = (IAST) y;
        IExpr head = comparison.head();
        if (comparison.arg1().equals(limit) && comparison.arg2().equals(variable)) {
          // c < x is x > c - flip the head to look the table entry up, but note that the
          // ORIGINAL comparison is returned unchanged whenever the table has no entry
          head = flipComparison(head);
        } else if (!(comparison.arg1().equals(variable) && comparison.arg2().equals(limit))) {
          return F.NIL;
        }
        return oneSidedComparison(head, variable, limit, direction);
      }
      return F.NIL;
    });
  }

  /**
   * The one-sided form of <code>head(variable, limit)</code> for the approach direction, or
   * {@link F#NIL} if the comparison already evaluates correctly at the limit point (or isn't a
   * comparison at all). See {@link #boundaryCondition(IExpr, IExpr, IExpr, Direction)}.
   */
  private static IExpr oneSidedComparison(IExpr head, IExpr variable, IExpr limit,
      Direction direction) {
    if (!head.isBuiltInSymbol()) {
      return F.NIL;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Equal:
        // the limit point itself is never part of the punctured neighbourhood
        return S.False;
      case ID.Unequal:
        return S.True;
      case ID.Less:
        return direction == Direction.FROM_BELOW ? F.LessEqual(variable, limit) : F.NIL;
      case ID.GreaterEqual:
        return direction == Direction.FROM_BELOW ? F.Greater(variable, limit) : F.NIL;
      case ID.Greater:
        return direction == Direction.FROM_ABOVE ? F.GreaterEqual(variable, limit) : F.NIL;
      case ID.LessEqual:
        return direction == Direction.FROM_ABOVE ? F.Less(variable, limit) : F.NIL;
      default:
        return F.NIL;
    }
  }

  /**
   * The comparison head with its arguments swapped: <code>c &lt; x</code> is <code>x &gt; c</code>.
   */
  private static IExpr flipComparison(IExpr head) {
    if (head == S.Less) {
      return S.Greater;
    }
    if (head == S.LessEqual) {
      return S.GreaterEqual;
    }
    if (head == S.Greater) {
      return S.Less;
    }
    if (head == S.GreaterEqual) {
      return S.LessEqual;
    }
    return head; // Equal and Unequal are symmetric
  }

  /**
   * The limit of a <code>Piecewise</code>: the limit of the piece which governs the neighbourhood of
   * the limit point on the approached side. For a two-sided limit both sides have to agree.
   */
  private static @AllowNIL IExpr piecewiseLimit(final IAST piecewiseAST, LimitData data,
      EvalEngine engine) {
    IExpr limit = data.limitValue();
    int[] dimension = piecewiseAST.isPiecewise();
    if (dimension == null || dimension[0] <= 0) {
      return F.NIL;
    }
    if (limit.isInfinity() || limit.isNegativeInfinity()) {
      return piecesLimitAtInfinity(piecewiseAST, data, engine);
    }
    if (!limit.isReal() && !limit.isRealResult()) {
      return F.NIL;
    }
    if (data.direction() != Direction.TWO_SIDED) {
      return pieceLimit(piecewiseAST, data, data.direction(), engine);
    }
    IExpr below = pieceLimit(piecewiseAST, data, Direction.FROM_BELOW, engine);
    if (below.isNIL()) {
      return F.NIL;
    }
    IExpr above = pieceLimit(piecewiseAST, data, Direction.FROM_ABOVE, engine);
    if (above.isNIL()) {
      return F.NIL;
    }
    return isSameLimit(below, above, engine) ? below : S.Indeterminate;
  }

  /**
   * The limit at infinity of a <code>Piecewise</code>. A condition like <code>Sin(x)&gt;0</code>
   * becomes true and false again and again: the limit exists if all the pieces which can be reached
   * have the same one, and doesn't exist if the piece differs from all the later ones.
   *
   * @return {@link F#NIL} if a condition can't be decided
   */
  private static @AllowNIL IExpr piecesLimitAtInfinity(IAST piecewiseAST, LimitData data,
      EvalEngine engine) {
    // the pieces of the conditions which hold again and again
    final IASTAppendable conditions = F.ListAlloc();
    final IASTAppendable limits = F.ListAlloc();
    IExpr last = piecewiseAST.second();
    for (IExpr row : (IAST) piecewiseAST.first()) {
      final IExpr condition = row.second();
      IExpr holds;
      if (conditions.contains(engine.evaluate(F.Not(condition)))) {
        // one of the two complementary conditions always holds
        holds = S.True;
      } else if (isPolynomialCondition(condition, data.variable())) {
        holds = engine.evalQuiet(F.xreplace(condition, data.variable(), data.limitValue()));
      } else {
        // a condition like Sin(x)>0 has no value at infinity
        holds = circularCondition(condition, data.variable(), engine);
      }
      if (holds.isIndeterminate()) {
        conditions.append(condition);
        limits.append(evalLimitQuiet(row.first(), data));
      } else if (holds.isTrue()) {
        last = row.first();
        break;
      } else if (!holds.isFalse()) {
        return F.NIL;
      }
    }
    final IExpr limit = evalLimitQuiet(last, data);
    if (limits.isEmpty()) {
      return limit;
    }
    limits.append(limit);
    if (limits.exists(x -> !x.isPresent()) || !limits.isFree(x -> x == S.Limit
        || x.isIndeterminate() || x.isInterval() || x.isIntervalData(), true)) {
      return F.NIL;
    }
    // the first condition holds again and again, and so does one of the later ones
    final int same = limits.count(x -> isSameLimit(limits.arg1(), x, engine));
    return same == limits.argSize() ? limits.arg1() : same == 1 ? S.Indeterminate : F.NIL;
  }

  /**
   * An inequality, whose difference of both sides is <code>a+b*Sin(p)</code> or
   * <code>a+b*Cos(p)</code> with a polynomial <code>p</code> in the variable, for large values of the
   * variable.
   *
   * @return {@link S#True}, {@link S#False}, {@link S#Indeterminate} if both occur for arbitrarily
   *         large values, or {@link F#NIL} for another condition or a condition which can't be
   *         decided
   */
  private static @AllowNIL IExpr circularCondition(IExpr condition, IExpr variable,
      EvalEngine engine) {
    if (!condition.isAST(S.Greater, 3) && !condition.isAST(S.GreaterEqual, 3)
        && !condition.isAST(S.Less, 3) && !condition.isAST(S.LessEqual, 3)) {
      return F.NIL;
    }
    final boolean greater = condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual);
    final IExpr difference = engine.evaluate(greater //
        ? F.Subtract(condition.first(), condition.second())
        : F.Subtract(condition.second(), condition.first()));
    final IExpr[] circular = new IExpr[1];
    difference.has(x -> {
      if ((x.isSin() || x.isCos()) && !x.isFree(variable)) {
        circular[0] = x;
        return true;
      }
      return false;
    }, false);
    if (circular[0] == null || !circular[0].first().isPolynomial(variable)) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr linear = F.xreplace(difference, circular[0], t).eval();
    final IExpr a = engine.evaluate(F.Coefficient(linear, t, F.C0));
    final IExpr b = engine.evaluate(F.Coefficient(linear, t, F.C1));
    if (!a.isRealResult() || !b.isRealResult() || !a.isFree(variable) || !b.isFree(variable)
        || !engine.evaluate(F.Expand(F.Subtract(linear, F.Plus(a, F.Times(b, t))))).isZero()) {
      return F.NIL;
    }
    if (engine.evalLess(F.Abs(a), F.Abs(b))) {
      return S.Indeterminate;
    }
    if (engine.evalGreater(F.Abs(a), F.Abs(b))) {
      return F.booleSymbol(a.isPositiveResult());
    }
    return F.NIL;
  }

  /** The one-sided limit of the piece which governs the approached side. */
  private static @AllowNIL IExpr pieceLimit(IAST piecewiseAST, LimitData data, Direction direction,
      EvalEngine engine) {
    IExpr piece = governingPiece(piecewiseAST, data, direction, engine);
    return piece.isPresent()
        ? evalLimitQuiet(piece,
            new LimitData(data.variable(), data.limitValue(), data.rule(), direction))
        : F.NIL;
  }

  /**
   * The value of the first piece whose condition holds near the finite limit point on the given
   * side, or the default value if no condition holds.
   *
   * @return {@link F#NIL} if a condition can't be decided
   */
  private static @AllowNIL IExpr governingPiece(IAST piecewiseAST, LimitData data,
      Direction direction, EvalEngine engine) {
    for (IExpr row : (IAST) piecewiseAST.first()) {
      IExpr holds = holdsNear(row.second(), data, direction, engine);
      if (holds.isTrue()) {
        return row.first();
      }
      if (!holds.isFalse()) {
        return F.NIL;
      }
    }
    return piecewiseAST.second();
  }

  /**
   * The truth value of a condition near the finite limit point on the given side.
   *
   * @return an expression which is neither {@link S#True} nor {@link S#False} if the condition can't
   *         be decided
   */
  private static IExpr holdsNear(IExpr condition, LimitData data, Direction direction,
      EvalEngine engine) {
    final IExpr variable = data.variable();
    final IExpr limit = data.limitValue();
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return engine
          .evaluate(((IAST) condition).map(x -> holdsNear(x, data, direction, engine), 1));
    }
    if (condition.isAST(S.Inequality) && condition.size() >= 4 && condition.argSize() % 2 == 1) {
      final IAST inequality = (IAST) condition;
      return holdsNear(F.mapRange(S.And, 0, inequality.argSize() / 2,
          i -> F.binaryAST2(inequality.get(2 * i + 2), inequality.get(2 * i + 1),
              inequality.get(2 * i + 3))),
          data, direction, engine);
    }
    if (isOrderRelation(condition) && condition.argSize() > 2) {
      final IAST chain = (IAST) condition;
      return holdsNear(F.mapRange(S.And, 1, chain.argSize(),
          i -> F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1))), data, direction, engine);
    }
    if ((isOrderRelation(condition) || condition.isAST(S.Equal) || condition.isAST(S.Unequal))
        && condition.argSize() == 2 && !condition.isFree(variable)) {
      final IExpr difference =
          engine.evalQuiet(F.Subtract(condition.first(), condition.second()));
      if (!difference.equals(engine.evaluate(F.Subtract(variable, limit)))
          && !difference.equals(engine.evaluate(F.Subtract(limit, variable)))
          && engine.evalQuiet(F.xreplace(difference, variable, limit)).isPossibleZero(true)) {
        // both sides are equal at the limit point itself
        final IExpr sign = signNear(difference, data, direction, engine);
        return sign.isPresent()
            ? engine.evaluate(F.binaryAST2(condition.head(), sign, F.C0))
            : S.Indeterminate;
      }
    }
    return engine.evalQuiet(F.xreplace(boundaryCondition(condition, variable, limit, direction),
        variable, limit));
  }

  private static boolean isOrderRelation(IExpr condition) {
    return condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual) || condition.isAST(S.Less)
        || condition.isAST(S.LessEqual);
  }

  /** A comparison or a combination of comparisons with <code>And, Or, Not</code>. */
  private static boolean isCondition(IExpr expr) {
    if (expr.isAnd() || expr.isOr() || expr.isNot()) {
      return ((IAST) expr).forAll(x -> x.isTrue() || x.isFalse() || isCondition(x));
    }
    return expr.isAST(S.Inequality) && expr.size() >= 4 && expr.argSize() % 2 == 1
        || expr.argSize() >= 2
            && (isOrderRelation(expr) || expr.isAST(S.Equal) || expr.isAST(S.Unequal));
  }

  /**
   * The limit of a condition: its truth value next to the limit point, <code>Indeterminate</code>
   * if it has different values on both sides.
   *
   * @return {@link F#NIL} if the condition can't be decided
   */
  private static @AllowNIL IExpr conditionLimit(IExpr condition, LimitData data,
      EvalEngine engine) {
    final IExpr limit = data.limitValue();
    if (data.direction() != Direction.TWO_SIDED || limit.isDirectedInfinity()) {
      final IExpr value = conditionNear(condition, data, engine);
      return value.isTrue() || value.isFalse() ? value : F.NIL;
    }
    final IExpr below = conditionNear(condition,
        new LimitData(data.variable(), limit, data.rule(), Direction.FROM_BELOW), engine);
    final IExpr above = conditionNear(condition,
        new LimitData(data.variable(), limit, data.rule(), Direction.FROM_ABOVE), engine);
    if (!(below.isTrue() || below.isFalse()) || !(above.isTrue() || above.isFalse())) {
      return F.NIL;
    }
    return below.equals(above) ? below : S.Indeterminate;
  }

  /**
   * The truth value of a condition next to the limit point, on the side of <code>data</code>.
   *
   * @return an expression which is neither {@link S#True} nor {@link S#False} if the condition can't
   *         be decided
   */
  private static IExpr conditionNear(IExpr condition, LimitData data, EvalEngine engine) {
    if (condition.isTrue() || condition.isFalse()) {
      return condition;
    }
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return engine.evaluate(((IAST) condition).map(x -> conditionNear(x, data, engine), 1));
    }
    final IAST relation = (IAST) condition;
    if (relation.isAST(S.Inequality)) {
      return conditionNear(F.mapRange(S.And, 0, relation.argSize() / 2,
          i -> F.binaryAST2(relation.get(2 * i + 2), relation.get(2 * i + 1),
              relation.get(2 * i + 3))),
          data, engine);
    }
    if (relation.argSize() > 2 && relation.isAST(S.Unequal)) {
      // all arguments are different from each other
      final IASTAppendable pairs = F.ast(S.And);
      for (int i = 1; i < relation.argSize(); i++) {
        for (int j = i + 1; j <= relation.argSize(); j++) {
          pairs.append(F.Unequal(relation.get(i), relation.get(j)));
        }
      }
      return conditionNear(pairs, data, engine);
    }
    if (relation.argSize() > 2) {
      return conditionNear(F.mapRange(S.And, 1, relation.argSize(),
          i -> F.binaryAST2(relation.head(), relation.get(i), relation.get(i + 1))), data, engine);
    }
    final IExpr difference = engine.evalQuiet(F.Subtract(relation.arg1(), relation.arg2()));
    if (difference.isFree(data.variable(), true)) {
      return engine.evalQuiet(F.binaryAST2(relation.head(), difference, F.C0));
    }
    final IExpr value = evalLimitQuiet(difference, data);
    if (value.isPresent() && value.isFree(S.Limit, true) && value.isIndeterminateFree()) {
      if (value.isInfinity() || value.isNegativeInfinity()
          || value.isNumericFunction(true) && !value.isZero() && !value.isPossibleZero(true)) {
        return engine.evalQuiet(F.binaryAST2(relation.head(), value, F.C0));
      }
      if (value.isZero()) {
        final int side = approachSide(difference, F.C0, data, engine);
        if (side != 0) {
          return engine.evalQuiet(F.binaryAST2(relation.head(), F.ZZ(side), F.C0));
        }
        if (vanishesNear(difference, data, engine)) {
          return engine.evalQuiet(F.binaryAST2(relation.head(), F.C0, F.C0));
        }
      }
    }
    if (data.limitValue().isInfinity() || data.limitValue().isNegativeInfinity()) {
      // the range of an oscillating function: Sin(x)<2
      final IExpr range = engine.evalQuiet(F.subst(difference, data.variable(),
          F.Interval(F.list(F.CNInfinity, F.CInfinity))));
      if (range.isInterval() && range.argSize() == 1 && range.first().isList2()) {
        final IExpr low = engine.evalQuiet(
            F.binaryAST2(relation.head(), range.first().first(), F.C0));
        final IExpr high = engine.evalQuiet(
            F.binaryAST2(relation.head(), range.first().second(), F.C0));
        if (isOrderRelation(relation) && low.equals(high) && (low.isTrue() || low.isFalse())) {
          return low;
        }
      }
    }
    // a bound which holds everywhere
    return engine.evalQuiet(F.Refine(relation, F.Element(data.variable(), S.Reals)));
  }

  /**
   * Whether the expression is <code>0</code> for all real values of the variable next to the limit
   * point, like <code>x-Sqrt(x^2)</code> next to <code>1</code>.
   */
  private static boolean vanishesNear(IExpr expr, LimitData data, EvalEngine engine) {
    final IExpr limit = data.limitValue();
    final boolean isPositive = limit.isInfinity() || limit.isPositiveResult()
        || limit.isZero() && data.direction() == Direction.FROM_ABOVE;
    final boolean isNegative = limit.isNegativeInfinity() || limit.isNegativeResult()
        || limit.isZero() && data.direction() == Direction.FROM_BELOW;
    if (!isPositive && !isNegative) {
      return false;
    }
    final IExpr sign = isPositive ? F.Greater(data.variable(), F.C0) : F.Less(data.variable(), F.C0);
    return engine.evalQuiet(F.Simplify(expr, sign)).isZero();
  }

  /**
   * The limit along the direction <code>d</code> of the complex plane, which is the limit of
   * <code>f(x0-d*t)</code> for <code>t -> 0</code> from above. The direction <code>0</code> and
   * <code>Complexes</code> stand for all directions.
   *
   * @return {@link F#NIL} if the limit isn't found
   */
  private static @AllowNIL IExpr complexDirectionLimit(IExpr function, IAST rule, IExpr direction,
      EvalEngine engine) {
    final IExpr point = rule.arg2();
    if (point.isDirectedInfinity()) {
      return F.NIL;
    }
    if (direction == S.Complexes || direction.isZero()) {
      return allDirectionsLimit(function, rule, engine);
    }
    final ISymbol t = F.Dummy("t");
    final IExpr along = withRealVariable(engine.evalQuiet(
        F.subst(function, rule.arg1(), F.Subtract(point, F.Times(direction, t)))),
        F.Greater(t, F.C0), engine);
    final IExpr result =
        engine.evalQuiet(F.Limit(along, F.Rule(t, F.C0), F.Rule(S.Direction, F.CN1)));
    return result.isFree(S.Limit, true) && result.isFree(t, true) ? result : F.NIL;
  }

  /**
   * The function with <code>Re, Im, Conjugate</code> evaluated for a real variable: they have no
   * derivative which a limit could use.
   */
  private static IExpr withRealVariable(IExpr function, IExpr assumption, EvalEngine engine) {
    return function.isFree(
        x -> x.isAST(S.Re, 2) || x.isAST(S.Im, 2) || x.isAST(S.Conjugate, 2), true) ? function
            : engine.evalQuiet(F.Refine(function, assumption));
  }

  /**
   * The limit for all directions of the complex plane. The limits from both real sides are the
   * complex limit only if the function is meromorphic or continuous there; the limits along the
   * imaginary axis and a diagonal can show that there is none, as for <code>E^(-1/x^2)</code> at <code>0</code>.
   *
   * @return {@link F#NIL} if the limit isn't found
   */
  private static @AllowNIL IExpr allDirectionsLimit(IExpr function, IAST rule, EvalEngine engine) {
    final IExpr onRealAxis = rule.arg2().isRealResult()
        ? withRealVariable(function, F.Element(rule.arg1(), S.Reals), engine)
        : function;
    final IExpr below = engine.evalQuiet(F.Limit(onRealAxis, rule, F.Rule(S.Direction, F.C1)));
    final IExpr above = engine.evalQuiet(F.Limit(onRealAxis, rule, F.Rule(S.Direction, F.CN1)));
    if (!below.isFree(S.Limit, true) || !above.isFree(S.Limit, true)) {
      return F.NIL;
    }
    if (isDifferentLimit(below, above, engine)) {
      return S.Indeterminate;
    }
    if (isInfiniteLimit(below)) {
      if (hasInfiniteModulus(function, rule, engine)) {
        return F.CComplexInfinity;
      }
    } else if (isMeromorphicNear(function, rule, engine)
        || isContinuousNear(function, rule, engine)) {
      return below;
    } else if (below.isZero() && vanishesDespiteLogarithms(function, rule, engine)) {
      return F.C0;
    }
    for (IExpr direction : new IExpr[] {F.CI, F.CNI, F.CC(1, 1)}) {
      final IExpr imaginary = complexDirectionLimit(function, rule, direction, engine);
      if (imaginary.isPresent() && isDifferentLimit(below, imaginary, engine)) {
        return S.Indeterminate;
      }
    }
    return F.NIL;
  }

  /**
   * Whether <code>f</code> is a sum of terms <code>c*x^p*E^(a*x)</code>, each of which tends to
   * <code>0</code> for <code>x -> Infinity</code> because <code>Re(a)</code>, or without an
   * exponential function <code>Re(p)</code>, is negative under the assumptions:
   * <code>Cosh(w*x)/E^(3*x)</code> for <code>Abs(Re(w))&lt;3</code>.
   */
  private static boolean decaysUnderAssumptions(IExpr f, IExpr x, EvalEngine engine) {
    if (f.isFree(e -> (e.isPower() || e.isHyperbolicFunction() || e.isTrigFunction())
        && !e.isFree(x, true) && !e.isFree(y -> y.isVariable() && !y.equals(x), false), true)) {
      // no parameter in an exponent
      return false;
    }
    return TimeLimits.callOrNil(engine, () -> {
      final IAST terms = extremeTerms(engine.evalQuiet(F.TrigToExp(f)), x, engine);
      return terms.isPresent() && allTermsDecay(terms, x, engine) ? S.True : S.False;
    }, DECAY_MILLIS).isTrue();
  }

  /** The time to compare the terms of a function under the assumptions. */
  private static final long DECAY_MILLIS = 1000L;

  /** The most terms which are compared in {@link #decaysUnderAssumptions}. */
  private static final int MAX_DECAY_TERMS = 500;

  /**
   * Products of powers whose sum, up to constant factors, is an upper bound of <code>Abs(f)</code>:
   * the terms of the expanded function, where only the powers <code>a^n</code> and
   * <code>b^n</code> of <code>(a+b)^n</code> are kept, since the others lie between them.
   *
   * @return {@link F#NIL} if there are too many terms
   */
  private static @AllowNIL IAST extremeTerms(IExpr f, IExpr x, EvalEngine engine) {
    if (f.isFree(x, true)) {
      return F.list(f);
    }
    if (f.isPlus()) {
      final IASTAppendable result = F.ListAlloc();
      for (IExpr term : (IAST) f) {
        final IAST terms = extremeTerms(term, x, engine);
        if (terms.isNIL() || result.argSize() + terms.argSize() > MAX_DECAY_TERMS) {
          return F.NIL;
        }
        result.appendArgs(terms);
      }
      return result;
    }
    if (f.isTimes()) {
      IAST result = F.list(F.C1);
      for (IExpr factor : (IAST) f) {
        final IAST terms = extremeTerms(factor, x, engine);
        if (terms.isNIL() || result.argSize() * terms.argSize() > MAX_DECAY_TERMS) {
          return F.NIL;
        }
        final IASTAppendable products = F.ListAlloc(result.argSize() * terms.argSize());
        for (IExpr a : result) {
          for (IExpr b : terms) {
            products.append(engine.evalQuiet(F.Times(a, b)));
          }
        }
        result = products;
      }
      return result;
    }
    if (f.isPower() && f.exponent().isInteger() && f.exponent().isPositive()) {
      final IAST terms = extremeTerms(f.base(), x, engine);
      return terms.isNIL() ? terms
          : terms.map(term -> engine.evalQuiet(F.PowerExpand(F.Power(term, f.exponent()))), 1);
    }
    return F.list(f);
  }

  /** Whether each of the products of powers tends to 0 under the assumptions. */
  private static boolean allTermsDecay(IAST terms, IExpr x, EvalEngine engine) {
    for (IExpr term : terms) {
      IExpr rate = F.C0;
      IExpr exponent = F.C0;
      for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
        if (factor.isFree(x, true)) {
          continue;
        }
        if (factor.isExp()) {
          final IExpr slope = engine.evalQuiet(F.D(F.Expand(factor.exponent()), x));
          if (!slope.isFree(x, true)) {
            return false;
          }
          rate = F.Plus(rate, slope);
        } else if (factor.equals(x)
            || factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x, true)) {
          exponent = F.Plus(exponent, factor.isPower() ? factor.exponent() : F.C1);
        } else {
          return false;
        }
      }
      rate = engine.evaluate(rate);
      final IExpr decay = rate.isZero() ? exponent : rate;
      if (!AssumptionFunctions.refineAssumptions(F.Less(F.Re(F.Expand(decay)), F.C0),
          engine.getAssumptions(), engine).isTrue()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Whether each term is a product of a meromorphic function with the limit <code>0</code> and of
   * positive powers of logarithms of meromorphic functions. The first one is
   * <code>O(x-x0)</code> and the logarithms, on each branch, are <code>O(Log(Abs(x-x0)))</code>, so
   * <code>x*Log(x)^2</code> tends to <code>0</code> in all directions.
   */
  private static boolean vanishesDespiteLogarithms(IExpr function, IAST rule, EvalEngine engine) {
    if (function.isPlus()) {
      return ((IAST) function)
          .forAll(term -> vanishesDespiteLogarithms(term, rule, engine));
    }
    final IAST factors = function.isTimes() ? (IAST) function : F.Times(function);
    final IASTAppendable meromorphic = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      final IExpr base = factor.isPower() && factor.exponent().isInteger()
          && factor.exponent().isPositive() ? factor.base() : factor;
      if (!base.isLog() || !isMeromorphicNear(base.first(), rule, engine)) {
        meromorphic.append(factor);
      }
    }
    final IExpr product = meromorphic.oneIdentity1();
    return isMeromorphicNear(product, rule, engine)
        && engine.evalQuiet(F.Limit(product, rule)).isZero();
  }

  /**
   * Whether two directional limits exclude a common limit in the complex plane, where all infinities
   * are the same.
   */
  private static boolean isDifferentLimit(IExpr limit1, IExpr limit2, EvalEngine engine) {
    if (!limit1.isIndeterminateFree() || !limit2.isIndeterminateFree() || limit1.isInterval()
        || limit2.isInterval()) {
      return true;
    }
    if (isInfiniteLimit(limit1) || isInfiniteLimit(limit2)) {
      return !(isInfiniteLimit(limit1) && isInfiniteLimit(limit2));
    }
    return !limit1.equals(limit2)
        && !engine.evalQuiet(F.PossibleZeroQ(F.Subtract(limit1, limit2))).isTrue();
  }

  /** Is it an infinity, or a multiple of one like <code>-Infinity*a</code>? */
  private static boolean isInfiniteLimit(IExpr limit) {
    return limit.isDirectedInfinity()
        || limit.isTimes() && ((IAST) limit).exists(x -> x.isDirectedInfinity());
  }

  /**
   * The finite limit of a part of a function from both real sides.
   *
   * @return {@link F#NIL} if there is none
   */
  private static @AllowNIL IExpr finiteLimit(IExpr function, IAST rule, EvalEngine engine) {
    if (function.isFree(rule.arg1(), true)) {
      return function;
    }
    if (function.equals(rule.arg1())) {
      return rule.arg2();
    }
    final IExpr value = engine.evalQuiet(F.Limit(function, rule));
    return value.isFree(S.Limit, true) && value.isFree(rule.arg1(), true)
        && value.isIndeterminateFree() && value.isFree(S.DirectedInfinity, true)
        && !value.isInterval() ? value : F.NIL;
  }

  /**
   * Whether the function is meromorphic at the limit point, which may be a pole or a removable
   * singularity. Decided from the parts of the function.
   */
  private static boolean isMeromorphicNear(IExpr function, IAST rule, EvalEngine engine) {
    final IExpr x = rule.arg1();
    if (function.isFree(x, true) || function.equals(x)) {
      return true;
    }
    if (function.isPlus() || function.isTimes()) {
      return ((IAST) function).forAll(part -> isMeromorphicNear(part, rule, engine));
    }
    if (function.isPower()) {
      final IExpr base = function.base();
      final IExpr exponent = function.exponent();
      if (exponent.isInteger()) {
        return isMeromorphicNear(base, rule, engine);
      }
      return isAnalyticNear(exponent, rule, engine) && (base.isFree(x, true)
          || isAnalyticNear(base, rule, engine) && !isOnBranchCut(S.Log, base, rule, engine));
    }
    if (!function.isAST1() || !function.head().isBuiltInSymbol()) {
      return false;
    }
    final IBuiltInSymbol head = (IBuiltInSymbol) function.head();
    switch (head.ordinal()) {
      case ID.Gamma:
        // a pole at 0, -1, -2, ...
      case ID.Tan:
      case ID.Cot:
      case ID.Sec:
      case ID.Csc:
      case ID.Tanh:
      case ID.Coth:
      case ID.Sech:
      case ID.Csch:
        return isAnalyticNear(function.first(), rule, engine);
      case ID.Log:
      case ID.ArcSin:
      case ID.ArcCos:
      case ID.ArcTan:
      case ID.ArcSinh:
      case ID.ArcTanh:
        return isAnalyticNear(function.first(), rule, engine)
            && !isOnBranchCut(head, function.first(), rule, engine);
      default:
        return isEntire(head) && isAnalyticNear(function.first(), rule, engine);
    }
  }

  /** Whether the function is meromorphic with a finite value at the limit point. */
  private static boolean isAnalyticNear(IExpr function, IAST rule, EvalEngine engine) {
    return isMeromorphicNear(function, rule, engine)
        && finiteLimit(function, rule, engine).isPresent();
  }

  private static boolean isEntire(IBuiltInSymbol head) {
    switch (head.ordinal()) {
      case ID.Sin:
      case ID.Cos:
      case ID.Sinc:
      case ID.Sinh:
      case ID.Cosh:
      case ID.Erf:
      case ID.Erfc:
      case ID.Erfi:
      case ID.AiryAi:
      case ID.AiryBi:
      case ID.FresnelC:
      case ID.FresnelS:
      case ID.SinIntegral:
      case ID.SinhIntegral:
        return true;
      default:
        return false;
    }
  }

  /**
   * Whether the limit of the argument is a number on the branch cut of the function, its end
   * included. The limit isn't known to be there if it has a parameter.
   */
  private static boolean isOnBranchCut(IBuiltInSymbol head, IExpr argument, IAST rule,
      EvalEngine engine) {
    final IExpr value = finiteLimit(argument, rule, engine);
    if (value.isNIL()) {
      return true;
    }
    if (!value.isNumericFunction(true)) {
      return value.isZero() || head == S.Log && isNegativeConstant(value);
    }
    // the variable on the real axis for a cut on the real axis
    IExpr real = value;
    switch (head.ordinal()) {
      case ID.ArcTan:
      case ID.ArcSinh:
        real = engine.evalQuiet(F.Times(F.CNI, value));
        break;
      default:
        break;
    }
    if (!engine.evalQuiet(F.PossibleZeroQ(F.Im(real))).isTrue()) {
      return false;
    }
    final IExpr offCut = head.ordinal() == ID.Log ? F.Greater(F.Re(real), F.C0)
        : F.Less(F.Abs(F.Re(real)), F.C1);
    return !engine.evalQuiet(offCut).isTrue();
  }

  /**
   * Whether a function which needn't be analytic, like <code>Abs(x)</code> or <code>Sqrt(x)</code>
   * at <code>0</code>, is composed of parts with finite limits in the complex plane and of functions
   * which are continuous at these limits.
   */
  private static boolean isContinuousNear(IExpr function, IAST rule, EvalEngine engine) {
    final IExpr x = rule.arg1();
    if (function.isFree(x, true) || function.equals(x)) {
      return true;
    }
    if (!function.isAST() || !function.head().isBuiltInSymbol()) {
      return false;
    }
    if (function.isPlus() || function.isTimes()) {
      return isMeromorphicNear(function, rule, engine)
          && finiteLimit(function, rule, engine).isPresent()
          || ((IAST) function).forAll(part -> isContinuousNear(part, rule, engine));
    }
    if (function.isPower()) {
      final IExpr base = function.base();
      final IExpr exponent = function.exponent();
      if (!isContinuousNear(base, rule, engine) || !isContinuousNear(exponent, rule, engine)) {
        return false;
      }
      final IExpr value = finiteLimit(base, rule, engine);
      if (value.isNIL()) {
        return false;
      }
      if (value.isPossibleZero(true)) {
        return exponent.isPositive();
      }
      return exponent.isInteger() || base.isFree(x, true)
          || !isOnBranchCut(S.Log, base, rule, engine);
    }
    if (!function.isAST1()) {
      return false;
    }
    final IBuiltInSymbol head = (IBuiltInSymbol) function.head();
    switch (head.ordinal()) {
      case ID.Abs:
      case ID.Re:
      case ID.Im:
      case ID.Conjugate:
        return isContinuousNear(function.first(), rule, engine);
      case ID.Log:
        return isContinuousNear(function.first(), rule, engine)
            && !isOnBranchCut(head, function.first(), rule, engine);
      default:
        return isEntire(head) && isContinuousNear(function.first(), rule, engine)
            || isAnalyticNear(function, rule, engine);
    }
  }

  /**
   * Whether the infinite limits of the function from both real sides are infinite for all complex
   * directions: at a pole, and for real powers and logarithms of a meromorphic function.
   */
  private static boolean hasInfiniteModulus(IExpr function, IAST rule, EvalEngine engine) {
    if (isMeromorphicNear(function, rule, engine)) {
      return true;
    }
    if (function.isTimes()) {
      // with constant factors
      final IAST factors = ((IAST) function).removeIf(part -> part.isFree(rule.arg1(), true));
      return factors.argSize() == 1 && hasInfiniteModulus(factors.arg1(), rule, engine);
    }
    return function.isPower() && function.exponent().isReal()
        && isMeromorphicNear(function.base(), rule, engine)
        || function.isLog() && isMeromorphicNear(function.first(), rule, engine);
  }

  /** The largest order of a zero whose sign is determined. */
  private static final int MAX_ZERO_ORDER = 6;

  /**
   * The sign of a function next to its zero at the finite limit point on the given side, from the
   * first quotient <code>f(x)/(x-limit)^k</code> with a limit which isn't zero.
   *
   * @return {@link F#NIL} if the sign can't be determined
   */
  private static @AllowNIL IExpr signNear(IExpr function, LimitData data, Direction direction,
      EvalEngine engine) {
    if (function.isZero()) {
      return F.C0;
    }
    final LimitData side =
        new LimitData(data.variable(), data.limitValue(), data.rule(), direction);
    final IExpr distance = F.Subtract(data.variable(), data.limitValue());
    for (int k = 1; k <= MAX_ZERO_ORDER; k++) {
      engine.checkTimeLimit();
      final IExpr quotient = evalLimitQuiet(
          engine.evaluate(F.Times(function, F.Power(distance, F.ZZ(-k)))), side);
      if (!quotient.isPresent() || !quotient.isFree(S.Limit, true)) {
        return F.NIL;
      }
      final boolean positive = quotient.isInfinity() || quotient.isPositiveResult();
      if (positive || quotient.isNegativeInfinity() || quotient.isNegativeResult()) {
        final boolean negativeDistance = direction == Direction.FROM_BELOW && k % 2 == 1;
        return positive == negativeDistance ? F.CN1 : F.C1;
      }
      if (!quotient.isPossibleZero(true)) {
        return F.NIL;
      }
    }
    return F.NIL;
  }

  /** Whether a condition is built from comparisons of polynomials in the variable. */
  private static boolean isPolynomialCondition(IExpr condition, IExpr variable) {
    if (condition.isFree(variable)) {
      return true;
    }
    if (condition.isAnd() || condition.isOr() || condition.isNot()) {
      return ((IAST) condition).forAll(x -> isPolynomialCondition(x, variable));
    }
    if (condition.isAST(S.Inequality)) {
      return ((IAST) condition).forAll(x -> x.isBuiltInSymbol() || x.isPolynomial(variable));
    }
    return condition.isRelationalBinary()
        && ((IAST) condition).forAll(x -> x.isPolynomial(variable));
  }

  private static IExpr plusLimit(final IAST plusAST, LimitData data, EvalEngine engine) {
    // Limit[a_+b_+c_,sym->lim] ->
    // Limit[a,sym->lim]+Limit[b,sym->lim]+Limit[c,sym->lim]
    // IAST rule = data.getRule();
    IExpr limit = data.limitValue();
    if (limit.isInfinity() || limit.isNegativeInfinity()) {
      ISymbol symbol = data.variable();
      if (limit.isInfinity()) {
        // Mixed polynomial-logarithmic sums like x*Log(x) - x + Log(2*Pi)/2 - Log(x)/2
        // (typical Stirling remainders): ranking terms c*x^a*Log(x)^b lexicographically by
        // (a, b) decides the limit exactly. This MUST run before the polynomial-ring
        // heuristic below, which wrongly accepts Log(x)-coefficient sums (treating them as
        // opaque coefficients) and then reports a sign from the wrong "leading" term - e.g.
        // x*Log(x) - x + Log(2*Pi/x)/2 came back -Infinity instead of +Infinity.
        IExpr growth = plusLeadingGrowthLimit(plusAST, symbol, engine);
        if (growth.isPresent()) {
          return hit(Strategy.PLUS_LEADING_GROWTH, growth);
        }
      }
      // the ring takes any subexpression it doesn't know as a coefficient, also ArcTan(x) or
      // E^(-x) in ArcTan(x)+x^3/E^x; the sign of the leading term decides only for a polynomial
      if (plusAST.isPolynomial(F.list(symbol))) {
        try {
          ExprPolynomialRing ring = new ExprPolynomialRing(symbol);
          ExprPolynomial poly = ring.create(plusAST);
          IExpr coeff = poly.leadingBaseCoefficient();
          long oddDegree = poly.degree() % 2;
          if (oddDegree == 1) {
            return hit(Strategy.PLUS_POLYNOMIAL, evalLimitQuiet(F.Times(coeff, limit), data));
          }
          return hit(Strategy.PLUS_POLYNOMIAL,
              evalLimitQuiet(F.Times(coeff, F.CInfinity), data));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
      }
      IExpr dominant = polynomialPartLimit(plusAST, symbol, data);
      if (dominant.isPresent()) {
        return hit(Strategy.PLUS_POLYNOMIAL, dominant);
      }
    }
    IExpr mapLimit = data.mapLimit(plusAST);
    if (mapLimit.isPresent() && !mapLimit.isIndeterminate()) {
      return hit(Strategy.PLUS_MAP, mapLimit);
    }
    if (limit.isInfinity() || limit.isNegativeInfinity()) {
      IExpr divergent = boundedSummandsLimit(plusAST, data);
      if (divergent.isPresent()) {
        return hit(Strategy.PLUS_MAP, divergent);
      }
    }
    return commonFactorLimit(plusAST, data, engine);
  }

  /**
   * The limit of <code>c*f+c*g</code> with a symbolic constant <code>c</code> as
   * <code>c*Limit(f+g)</code>: the sum <code>c-Infinity*c</code> of the single limits has no value.
   *
   * @return {@link F#NIL} if the summands have no common factor
   */
  private static @AllowNIL IExpr commonFactorLimit(IAST plusAST, LimitData data,
      EvalEngine engine) {
    final IExpr first = plusAST.arg1();
    for (IExpr factor : first.isTimes() ? (IAST) first : F.Times(first)) {
      if (factor.isNumericFunction(true) || !factor.isFree(data.variable())) {
        continue;
      }
      if (plusAST.forAll(term -> term.equals(factor)
          || term.isTimes() && ((IAST) term).indexOf(factor) > 0)) {
        final IExpr rest = engine.evaluate(
            plusAST.map(term -> F.Divide(term, factor), 1));
        final IExpr limit = evalLimitQuiet(rest, data);
        return limit.isPresent() && limit.isFree(S.Limit, true) && !limit.isIndeterminate()
            ? hit(Strategy.PLUS_MAP, F.Times(factor, limit))
            : F.NIL;
      }
    }
    return F.NIL;
  }

  /**
   * At <code>+/-Infinity</code>: a factor <code>P+B</code> of a product, or the base of a factor
   * <code>(P+B)^e</code> with a constant exponent, with a {@link #dominantPart(IAST, LimitData)}
   * <code>P</code>, is <code>P*(1+B/P)</code> with
   * <code>(1+B/P)^e -> 1</code>. The limit is the limit of the product with <code>P</code> in place
   * of <code>P+B</code>, like <code>1</code> for <code>x^4/(x^4+Sin(x))</code>.
   *
   * @return {@link F#NIL} if there is no such factor or the limit of the product with
   *         <code>P</code> isn't found
   */
  private static IExpr boundedPerturbationLimit(IAST times, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    if (!containsBoundedHead(times)) {
      return F.NIL;
    }
    boolean changed = false;
    IASTMutable dominant = times.copy();
    for (int i = 1; i < times.size(); i++) {
      IExpr factor = times.get(i);
      IExpr base = factor;
      IExpr exponent = F.NIL;
      if (factor.isPower() && factor.exponent().isFree(x)) {
        base = factor.base();
        exponent = factor.exponent();
      }
      if (!base.isPlus()) {
        continue;
      }
      IExpr p = dominantPart((IAST) base, data);
      if (p.isNIL()) {
        continue;
      }
      dominant.set(i, exponent.isPresent() ? F.Power(p, exponent) : p);
      changed = true;
    }
    if (!changed) {
      return F.NIL;
    }
    IExpr result = evalLimitQuiet(engine.evalQuiet(dominant), data);
    if (result.isPresent() && result.isFree(S.Limit) && result.isIndeterminateFree()
        && result.isFree(x)) {
      return result;
    }
    return F.NIL;
  }

  /**
   * At <code>Infinity</code>: the limit of a product whose factors are powers of sums with an
   * exponential function of a negative base, like <code>3^(n+1)/(3^n+(-2)^n)</code>. Such a sum is
   * asymptotically equal to its term of the largest absolute growth <code>r^n*n^d</code>.
   *
   * @return {@link F#NIL} if there is no such sum or the limit with the largest terms isn't found
   */
  private static @AllowNIL IExpr dominantExponentialLimit(IExpr expr, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    if (!expr.has(e -> isNegativeExponential(e, x), false)) {
      return F.NIL;
    }
    final IAST factors = expr.isTimes() ? (IAST) expr : F.unaryAST1(S.Times, expr);
    final IASTAppendable result = F.TimesAlloc(factors.argSize());
    boolean changed = false;
    for (IExpr factor : factors) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      final IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
      if (base.isPlus() && !base.isFree(x) && exponent.isInteger()) {
        final IExpr term = dominantExponentialTerm((IAST) base, x, engine);
        if (term.isPresent()) {
          result.append(F.Power(term, exponent));
          changed = true;
          continue;
        }
      }
      result.append(factor);
    }
    if (!changed) {
      return F.NIL;
    }
    final IExpr limit = evalLimitQuiet(engine.evalQuiet(result.oneIdentity1()), data);
    return limit.isPresent() && limit.isFree(S.Limit) && limit.isIndeterminateFree()
        && limit.isFree(x) ? limit : F.NIL;
  }

  /** Test for <code>c^(a*x+b)</code> with a negative number <code>c</code>. */
  private static boolean isNegativeExponential(IExpr expr, IExpr x) {
    return expr.isPower() && !expr.exponent().isFree(x) && expr.base().isNegativeResult()
        && expr.base().isNumericFunction(true) && expr.exponent().linear(x) != null;
  }

  /**
   * The term of <code>sum</code> with the largest growth <code>r^x*x^d</code> of its absolute value
   * for <code>x-&gt;Infinity</code>.
   *
   * @return {@link F#NIL} if a term has another form or two terms can't be told apart
   */
  private static @AllowNIL IExpr dominantExponentialTerm(IAST sum, ISymbol x, EvalEngine engine) {
    IExpr largest = F.NIL;
    double[] largestGrowth = null;
    boolean isUnique = false;
    boolean hasNegativeBase = false;
    for (IExpr term : sum) {
      final double[] growth = exponentialGrowth(term, x);
      if (growth == null) {
        return F.NIL;
      }
      hasNegativeBase |= term.has(e -> isNegativeExponential(e, x), false);
      if (largestGrowth == null) {
        largest = term;
        largestGrowth = growth;
        isUnique = true;
        continue;
      }
      double difference = growth[0] - largestGrowth[0];
      if (Math.abs(difference) <= 1.0e-9 * (1.0 + Math.abs(growth[0]))) {
        if (difference != 0.0) {
          // the same rate or two rates which are too close: not decided
          return F.NIL;
        }
        difference = growth[1] - largestGrowth[1];
      }
      if (difference > 0.0) {
        largest = term;
        largestGrowth = growth;
        isUnique = true;
      } else if (difference == 0.0) {
        isUnique = false;
      }
    }
    if (!isUnique || !hasNegativeBase) {
      return F.NIL;
    }
    // a parameter in the coefficient may be zero
    final IAST factors = largest.isTimes() ? (IAST) largest : F.unaryAST1(S.Times, largest);
    return factors.forAll(e -> !e.isFree(x) || e.isNumericFunction(true) && !e.isZero()) //
        ? largest
        : F.NIL;
  }

  /**
   * The pair <code>{Log(r), d}</code> for a product of constants, powers <code>c^(a*x+b)</code> of
   * real numbers and real powers of polynomials in <code>x</code>, whose absolute value grows like
   * <code>r^x*x^d</code>.
   *
   * @return <code>null</code> if <code>term</code> has another form
   */
  private static double[] exponentialGrowth(IExpr term, ISymbol x) {
    double rate = 0.0;
    double degree = 0.0;
    final IAST factors = term.isTimes() ? (IAST) term : F.unaryAST1(S.Times, term);
    for (IExpr factor : factors) {
      if (factor.isFree(x)) {
        continue;
      }
      final IExpr base = factor.isPower() ? factor.base() : factor;
      final IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
      if (base.isFree(x)) {
        final IExpr[] linear = exponent.linear(x);
        if (linear == null || !linear[1].isReal() || !base.isNumericFunction(true)
            || !base.isRealResult() || base.isZero()) {
          return null;
        }
        rate += linear[1].evalf() * Math.log(Math.abs(base.evalf()));
      } else if (exponent.isReal() && base.isPolynomial(x)) {
        final int polynomialDegree =
            EvalEngine.get().evalQuiet(F.Exponent(base, x)).toIntDefault();
        if (F.isNotPresent(polynomialDegree) || polynomialDegree < 1) {
          return null;
        }
        degree += polynomialDegree * exponent.evalf();
      } else {
        return null;
      }
    }
    return Double.isFinite(rate) && Double.isFinite(degree) ? new double[] {rate, degree} : null;
  }

  /**
   * At <code>+/-Infinity</code>: the factors <code>Tanh(u)</code> and <code>Coth(u)</code> of a
   * product, also with an integer exponent, go to <code>1</code> or <code>-1</code> if
   * <code>u</code> is infinite. The limit of the product is the limit of the other factors with
   * that sign: the exponentials of <code>Tanh(x)</code> would bring a quotient of growing functions
   * into <code>(Sqrt(x^2+3*x)-x)*Tanh(x)</code>. A sum with such a term and a finite limit which
   * isn't <code>0</code>, like <code>Tanh(x)+E^(-x)</code>, is taken as that limit as well, and so is
   * one with an exponential, like <code>2+x/E^x</code>.
   *
   * @return {@link F#NIL} if there is no such factor or the limit of the other factors isn't found
   */
  private static @AllowNIL IExpr saturatedFactorsLimit(IAST times, LimitData data,
      EvalEngine engine) {
    boolean negative = false;
    IExpr constant = F.C1;
    IASTAppendable rest = F.TimesAlloc(times.argSize());
    boolean changed = false;
    for (IExpr factor : times) {
      if (factor.isPlus() || factor.isPower() && factor.base().isPlus()
          && factor.exponent().isFree(data.variable())) {
        IExpr algebraic =
            algebraicPart((IAST) (factor.isPlus() ? factor : factor.base()), data, engine);
        if (algebraic.isPresent()) {
          rest.append(factor.isPlus() ? algebraic : F.Power(algebraic, factor.exponent()));
          changed = true;
          continue;
        }
      }
      IExpr base = factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
      if (base.isPlus() && ((IAST) base)
          .exists(term -> isSaturatedTerm(term) || hasExponential(term, data.variable()))) {
        IExpr limit = evalLimitQuiet(base, data);
        if (limit.isNumericFunction(true) && limit.isRealResult()
            && !engine.evaluate(F.PossibleZeroQ(limit)).isTrue()) {
          constant = F.Times(constant, base == factor ? limit : F.Power(limit, factor.exponent()));
          continue;
        }
      }
      if (base.isAST(S.Tanh, 2) || base.isAST(S.Coth, 2)) {
        IExpr argument = evalLimitQuiet(base.first(), data);
        if (argument.isInfinity()) {
          continue;
        }
        if (argument.isNegativeInfinity()) {
          if (base == factor || factor.exponent().isOdd()) {
            negative = !negative;
          }
          continue;
        }
      }
      rest.append(factor);
    }
    if (rest.argSize() == times.argSize() && !changed) {
      return F.NIL;
    }
    IExpr limit = evalLimitQuiet(rest.oneIdentity1(), data);
    if (limit.isNIL() || !limit.isFree(S.Limit) || !limit.isIndeterminateFree()
        || !limit.isFree(data.variable())) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(negative ? F.CN1 : F.C1, constant, limit));
  }

  /**
   * The limit of a product with incomplete elliptic integrals which tend to finite numbers other
   * than <code>0</code>: these numbers times the limit of the other factors. The antiderivative of
   * <code>1/Sqrt((x^2+a)*(x^2+b))</code> is an algebraic function times
   * <code>EllipticF(ArcTan(x/c), m)</code>, whose derivatives don't get simpler.
   *
   * @return {@link F#NIL} if there is no such factor or the limit of the other factors isn't found
   */
  private static @AllowNIL IExpr ellipticFactorsLimit(IAST times, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    final IAST[] split = times.filter(f -> (f.isAST(S.EllipticF, 3) || f.isAST(S.EllipticE, 3)
        || f.isAST(S.EllipticPi, 4)) && !f.first().isFree(x)
        && ((IAST) f).forAll(arg -> arg.isFree(x), 2));
    if (split[0].argSize() == 0 || split[1].argSize() == 0) {
      return F.NIL;
    }
    IExpr constant = F.C1;
    for (IExpr factor : split[0]) {
      final IExpr limit = evalLimitQuiet(factor, data);
      if (!limit.isNumericFunction(true) || !limit.isSpecialsFree()
          || !engine.evalQuiet(F.PossibleZeroQ(limit)).isFalse()) {
        return F.NIL;
      }
      constant = F.Times(constant, limit);
    }
    final IExpr rest = evalLimitQuiet(split[1].oneIdentity1(), data);
    if (rest.isNIL() || !rest.isFree(S.Limit) || !rest.isIndeterminateFree() || !rest.isFree(x)) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(constant, rest));
  }

  /**
   * At <code>+/-Infinity</code>: a sum with <code>1</code> or <code>-1</code> in place of
   * <code>Tanh(u)</code> and <code>Coth(u)</code> for a polynomial <code>u</code>, and without its
   * exponentially decreasing terms, if an algebraic function is left, like <code>5+x</code> for
   * <code>5+x*Coth(x)+x^2/E^x</code>. An algebraic function other than <code>0</code> has a power of
   * <code>x</code> as its order, so the quotient of the sum and this function goes to
   * <code>1</code>.
   *
   * @return {@link F#NIL} if there is no such term, or something else is left
   */
  private static @AllowNIL IExpr algebraicPart(IAST plus, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    if (!plus.exists(term -> isSaturatedTerm(term) || hasExponential(term, x))
        || !plus.isNumericFunction(x)) {
      return F.NIL;
    }
    final IExpr saturated = engine.evalQuiet(F.subst(plus, u -> {
      if ((u.isAST(S.Tanh, 2) || u.isAST(S.Coth, 2)) && !u.isFree(x)
          && u.first().isPolynomial(x)) {
        final IExpr argument = evalLimitQuiet(u.first(), data);
        return argument.isInfinity() ? F.C1 : argument.isNegativeInfinity() ? F.CN1 : F.NIL;
      }
      return F.NIL;
    }));
    final double sign = data.limitValue().isNegativeInfinity() ? -1.0 : 1.0;
    final IASTAppendable rest = F.PlusAlloc(8);
    for (IExpr term : saturated.isPlus() ? (IAST) saturated : F.unaryAST1(S.Plus, saturated)) {
      if (hasExponential(term, x)) {
        final double[] growth = exponentialGrowth(term, x);
        if (growth == null || !(sign * growth[0] < 0.0)) {
          return F.NIL;
        }
      } else if (term.has(t -> t.isAST() && !t.isFree(x) && !t.isPlus() && !t.isTimes()
          && !(t.isPower() && t.exponent().isRational()), false)) {
        return F.NIL;
      } else {
        rest.append(term);
      }
    }
    final IExpr result = engine.evalQuiet(rest);
    return result.isPossibleZero(false) || engine.evalQuiet(F.Together(result)).isZero() ? F.NIL
        : result;
  }

  /** Whether the term has a power with <code>x</code> in its exponent. */
  private static boolean hasExponential(IExpr term, ISymbol x) {
    return !term.isFree(t -> t.isPower() && !t.exponent().isFree(x), false);
  }

  /** <code>Tanh(u)</code> or <code>Coth(u)</code>, also with a constant factor. */
  private static boolean isSaturatedTerm(IExpr term) {
    return term.isAST(S.Tanh, 2) || term.isAST(S.Coth, 2)
        || term.isTimes() && ((IAST) term).exists(Limit::isSaturatedTerm);
  }

  /**
   * At <code>+/-Infinity</code>: the limit <code>+/-Infinity</code> of a sum with a
   * {@link #dominantPart(IAST, LimitData)}, like <code>Infinity</code> for
   * <code>x^2+x*Sin(x)</code>.
   *
   * @return {@link F#NIL} if the sum has no dominant part
   */
  private static IExpr boundedSummandsLimit(IAST plusAST, LimitData data) {
    IExpr p = dominantPart(plusAST, data);
    if (p.isNIL()) {
      return F.NIL;
    }
    return evalLimitQuiet(p, data);
  }

  /**
   * At <code>+/-Infinity</code>: split the sum into the summands <code>B</code> with an oscillating
   * bounded function of the limit variable, like <code>Sin(x)</code> or <code>x*Sin(x)</code>,
   * and the other summands <code>P</code>. When <code>P</code> goes to <code>Infinity</code> or
   * <code>-Infinity</code> and <code>B/P</code> to <code>0</code>, the sum is
   * <code>P*(1+B/P)</code> and has the limit of <code>P</code>.
   *
   * @return <code>P</code>, or {@link F#NIL} if there are no such summands, <code>P</code> doesn't
   *         diverge or <code>B</code> isn't small beside <code>P</code>
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr dominantPart(IAST plusAST, LimitData data) {
    final ISymbol x = data.variable();
    final IExpr point = data.limitValue();
    if (!point.isInfinity() && !point.isNegativeInfinity()) {
      return F.NIL;
    }
    IASTAppendable oscillating = F.PlusAlloc(plusAST.argSize());
    IASTAppendable rest = F.PlusAlloc(plusAST.argSize());
    for (IExpr summand : plusAST) {
      if (!summand.isFree(x) && containsBoundedHead(summand)) {
        oscillating.append(summand);
      } else {
        rest.append(summand);
      }
    }
    if (oscillating.argSize() == 0 || rest.argSize() == 0) {
      return F.NIL;
    }
    IExpr p = rest.oneIdentity0();
    IExpr pLimit = evalLimitQuiet(p, data);
    if (!pLimit.isInfinity() && !pLimit.isNegativeInfinity()) {
      return F.NIL;
    }
    IExpr ratio = evalLimitQuiet(F.Times(oscillating.oneIdentity0(), F.Power(p, F.CN1)), data);
    if (ratio.isPresent() && ratio.isZero()) {
      return p;
    }
    return F.NIL;
  }

  /**
   * The summands of a sum which are polynomials in <code>x</code> taken together, when the other
   * summands have a finite limit: <code>-I*Pi*x - x*Log(3) - E^(-x)</code> goes in the direction
   * of <code>-I*Pi - Log(3)</code>, while the summands one by one give
   * <code>-I*Infinity - Infinity</code>.
   *
   * @return {@link F#NIL} if the polynomial part has no infinite limit or the rest isn't bounded
   */
  private static IExpr polynomialPartLimit(IAST plusAST, ISymbol x, LimitData data) {
    IASTAppendable polynomial = F.PlusAlloc(plusAST.argSize());
    IASTAppendable rest = F.PlusAlloc(plusAST.argSize());
    IAST variables = F.list(x);
    for (IExpr summand : plusAST) {
      if (!summand.isFree(x) && summand.isPolynomial(variables)) {
        polynomial.append(summand);
      } else {
        rest.append(summand);
      }
    }
    if (polynomial.argSize() < 2 || rest.argSize() == 0) {
      return F.NIL;
    }
    IExpr polynomialLimit = evalLimitQuiet(polynomial, data);
    if (!polynomialLimit.isDirectedInfinity() || polynomialLimit.isComplexInfinity()) {
      return F.NIL;
    }
    // a finite value or a bounded interval like Interval({-1,1}) of Sin(x)
    IExpr restLimit = evalLimitQuiet(rest.oneIdentity0(), data);
    if (restLimit.isPresent() && restLimit.isFree(x) && restLimit.isFree(S.Limit, true)
        && restLimit.isFreeOfInfinityOrIndeterminate()) {
      return polynomialLimit;
    }
    return F.NIL;
  }

  /**
   * For <code>x -> +Infinity</code>: rank the terms of a sum, each of the shape
   * <code>c * x^a * Log(x)^b</code> with an <code>x</code>-free coefficient <code>c</code>,
   * lexicographically by <code>(a, b)</code>. A divergent unique leader whose coefficient has a
   * determinate sign decides the limit. Returns {@link F#NIL} for any term outside this shape
   * (conservative - the ordinary machinery continues).
   */
  private static IExpr plusLeadingGrowthLimit(IAST plusAST, ISymbol x, EvalEngine engine) {
    try {
      return plusLeadingGrowthLimitImpl(plusAST, x, engine);
    } catch (RuntimeException rex) {
      // engine sub-evaluations (PowerExpand, sign checks) can exhaust a constrained
      // recursion budget - treat as "shape not analyzable"
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Formal additive expansion of a logarithm's argument: <code>Log(u*v^k) -> Log(u) +
   * k*Log(v)</code>, recursively. (PowerExpand does not reliably split quotient arguments like
   * <code>Log(2*Pi/x)</code>, which the growth ranker needs in <code>c*x^a*Log(x)^b</code> form.)
   */
  static IExpr logExpand(IExpr arg) {
    if (arg.isTimes()) {
      IASTAppendable plus = F.PlusAlloc(arg.argSize());
      for (int i = 1; i <= arg.argSize(); i++) {
        plus.append(logExpand(((IAST) arg).get(i)));
      }
      return plus;
    }
    if (arg.isPower()) {
      return F.Times(arg.exponent(), logExpand(arg.base()));
    }
    return F.Log(arg);
  }

  /** Splits every composite-argument Log inside <code>expr</code> additively. */
  private static IExpr splitCompositeLogs(IExpr expr, EvalEngine engine) {
    IExpr split = F.subst(expr, e -> e.isLog() && (e.first().isTimes() || e.first().isPower()) //
        ? logExpand(e.first())
        : F.NIL);
    if (split.isPresent() && !split.equals(expr)) {
      // Expand distributes coefficients over the freshly created log-sums, e.g.
      // 1/2*(Log(2)+Log(Pi)-Log(x)) -> Log(2)/2+Log(Pi)/2-Log(x)/2 (plain evaluation
      // does NOT distribute, leaving a Times(c, Plus(...)) the ranker cannot classify).
      return engine.evalQuiet(F.Expand(split));
    }
    return expr;
  }

  private static IExpr plusLeadingGrowthLimitImpl(IAST plusAST, ISymbol x, EvalEngine engine) {
    IExpr expanded = splitCompositeLogs(plusAST, engine);
    if (DEBUG) {
      System.err.println("GROWTH-RANKER in=" + plusAST + "  split=" + expanded);
    }
    IAST plus = expanded.isPlus() ? (IAST) expanded : plusAST;
    final double eps = 1.0e-9;
    double bestA = Double.NEGATIVE_INFINITY;
    double bestB = Double.NEGATIVE_INFINITY;
    double[][] exps = new double[plus.argSize()][];
    IExpr[] coeffs = new IExpr[plus.argSize()];
    for (int i = 1; i <= plus.argSize(); i++) {
      Object[] part = xLogGrowthTerm(plus.get(i), x, engine);
      if (part == null) {
        return F.NIL;
      }
      double a = ((Double) part[0]).doubleValue();
      double b = ((Double) part[1]).doubleValue();
      exps[i - 1] = new double[] {a, b};
      coeffs[i - 1] = (IExpr) part[2];
      if (a > bestA + eps || (Math.abs(a - bestA) <= eps && b > bestB + eps)) {
        bestA = a;
        bestB = b;
      }
    }
    if (!(bestA > eps || (Math.abs(bestA) <= eps && bestB > eps))) {
      // the leading term x^a*Log(x)^b doesn't diverge: a < 0 (whatever b is), or a = 0 and b <= 0
      return F.NIL;
    }
    IASTAppendable leaderSum = F.PlusAlloc(plus.argSize());
    for (int i = 0; i < exps.length; i++) {
      if (Math.abs(exps[i][0] - bestA) <= eps && Math.abs(exps[i][1] - bestB) <= eps) {
        if (coeffs[i].isNIL()) {
          // an unknown-coefficient term (Log of a divergent sum) ties the leader - give up
          return F.NIL;
        }
        leaderSum.append(coeffs[i]);
      }
    }
    IExpr coefficient = engine.evalQuiet(leaderSum.oneIdentity0());
    if (coefficient.isZero() || !coefficient.isFree(x)) {
      return F.NIL;
    }
    if (coefficient.isPositiveResult() || engine.evalQuiet(F.Greater(coefficient, F.C0)).isTrue()) {
      return F.CInfinity;
    }
    if (coefficient.isNegativeResult() || engine.evalQuiet(F.Less(coefficient, F.C0)).isTrue()) {
      return F.CNInfinity;
    }
    return F.NIL;
  }

  /**
   * Decomposes a term into <code>{a, b, c}</code> with <code>term == c * x^a * Log(x)^b</code> and
   * <code>c</code> free of <code>x</code>; <code>null</code> if the term is not of this shape.
   * Exponents must be numerically evaluable.
   */
  private static Object[] xLogGrowthTerm(IExpr term, ISymbol x, EvalEngine engine) {
    if (term.isFree(x)) {
      return new Object[] {Double.valueOf(0.0), Double.valueOf(0.0), term};
    }
    if (term.equals(x)) {
      return new Object[] {Double.valueOf(1.0), Double.valueOf(0.0), F.C1};
    }
    if (term.isLog() && term.first().equals(x)) {
      return new Object[] {Double.valueOf(0.0), Double.valueOf(1.0), F.C1};
    }
    if (term.isLog()) {
      // Log(f) for divergent f grows like a*Log(x) (or slower): rank it in the (0,1) class
      // with an UNKNOWN coefficient (F.NIL) - usable only when strictly dominated by the
      // leading term, e.g. the -Log(x*Log(x)-x+...) remainder of a Stirling expansion.
      double[] lead = plusLeaderGrowth(term.first(), x, engine);
      if (lead != null && (lead[0] > 1.0e-9 || lead[1] > 1.0e-9)) {
        return new Object[] {Double.valueOf(0.0), Double.valueOf(1.0), F.NIL};
      }
      return null;
    }
    if (term.isPower() && term.exponent().isFree(x)) {
      double e = term.exponent().evalfNaN();
      if (Double.isNaN(e)) {
        return null;
      }
      if (term.base().equals(x)) {
        return new Object[] {Double.valueOf(e), Double.valueOf(0.0), F.C1};
      }
      if (term.base().isLog() && term.base().first().equals(x)) {
        return new Object[] {Double.valueOf(0.0), Double.valueOf(e), F.C1};
      }
      return null;
    }
    if (term.isTimes()) {
      double a = 0.0;
      double b = 0.0;
      boolean unknownCoeff = false;
      IASTAppendable coeff = F.TimesAlloc(term.argSize());
      for (int i = 1; i <= term.argSize(); i++) {
        Object[] part = xLogGrowthTerm(((IAST) term).get(i), x, engine);
        if (part == null) {
          return null;
        }
        a += ((Double) part[0]).doubleValue();
        b += ((Double) part[1]).doubleValue();
        IExpr c = (IExpr) part[2];
        if (c.isNIL()) {
          unknownCoeff = true;
        } else {
          coeff.append(c);
        }
      }
      return new Object[] {Double.valueOf(a), Double.valueOf(b),
          unknownCoeff ? F.NIL : coeff.oneIdentity1()};
    }
    return null;
  }

  /**
   * Leading <code>(a, b)</code> growth of <code>f</code> in the <code>c*x^a*Log(x)^b</code> scale
   * (lexicographic max over the terms of a sum), or <code>null</code> if any term falls outside
   * that shape.
   */
  private static double[] plusLeaderGrowth(IExpr f, ISymbol x, EvalEngine engine) {
    final double eps = 1.0e-9;
    double bestA = Double.NEGATIVE_INFINITY;
    double bestB = Double.NEGATIVE_INFINITY;
    // split composite logs like Log(2*Pi/x) -> Log(2*Pi) - Log(x) so terms conform
    f = splitCompositeLogs(f, engine);
    IAST terms = f.isPlus() ? (IAST) f : F.Plus(f);
    for (int i = 1; i <= terms.argSize(); i++) {
      Object[] part = xLogGrowthTerm(terms.get(i), x, engine);
      if (part == null) {
        return null;
      }
      double a = ((Double) part[0]).doubleValue();
      double b = ((Double) part[1]).doubleValue();
      if (a > bestA + eps || (Math.abs(a - bestA) <= eps && b > bestB + eps)) {
        bestA = a;
        bestB = b;
      }
    }
    return new double[] {bestA, bestB};
  }

  /**
   * Checks if the expression structurally contains a bounded head (Sin, Cos, Tanh, ArcTan, ArcCot).
   */
  private static boolean containsBoundedHead(IExpr e) {
    if (!e.isAST()) {
      return false;
    }
    IAST ast = (IAST) e;
    IExpr head = ast.head();

    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Sin:
        case ID.Cos:
        case ID.Tanh:
        case ID.ArcTan:
        case ID.ArcCot:
          return true;
      }
    }

    for (int i = 1; i <= ast.argSize(); i++) {
      if (containsBoundedHead(ast.get(i))) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether <code>g</code> has no zeros close to the limit point, except the point itself: a rational
   * or meromorphic function which isn't 0 everywhere, or one with a limit other than 0.
   */
  private static boolean hasNoZeroNear(IExpr g, LimitData data, EvalEngine engine) {
    final IExpr together = engine.evalQuiet(F.Together(g));
    if (together.isZero()) {
      return false;
    }
    final ISymbol x = data.variable();
    if (F.Numerator(together).eval(engine).isPolynomial(F.list(x))
        && F.Denominator(together).eval(engine).isPolynomial(F.list(x))) {
      return true;
    }
    if (!data.limitValue().isDirectedInfinity()
        && isMeromorphicNear(g, F.Rule(x, data.limitValue()), engine)) {
      return !engine.evalQuiet(F.PossibleZeroQ(g)).isTrue();
    }
    final IExpr limit = evalLimitQuiet(g, data);
    return limit.isDirectedInfinity()
        || limit.isNumericFunction(true) && !limit.isZero() && limit.isSpecialsFree();
  }

  /**
   * An interval which contains the values of <code>e</code> for all real <code>x</code>, from
   * <code>-1 &lt;= Sin(u) &lt;= 1</code> and the like.
   *
   * @return <code>null</code> if no such interval is found
   */
  static double[] boundedRange(IExpr e, ISymbol x) {
    if (e.isFree(x, true)) {
      if (!e.isNumericFunction(true) || !e.isRealResult()) {
        return null;
      }
      final double value = e.evalfNaN();
      return Double.isFinite(value) ? new double[] {value, value} : null;
    }
    if (e.isAST1()) {
      if (!isRealOnReals(e.first(), x)) {
        return null;
      }
      switch (((IAST) e).headID()) {
        case ID.Sin:
        case ID.Cos:
        case ID.Tanh:
          return new double[] {-1.0, 1.0};
        case ID.ArcTan:
          return new double[] {-Math.PI / 2.0, Math.PI / 2.0};
        default:
          return null;
      }
    }
    if (e.isPlus() || e.isTimes()) {
      double[] result = null;
      for (IExpr arg : (IAST) e) {
        final double[] range = boundedRange(arg, x);
        if (range == null) {
          return null;
        }
        result = result == null ? range
            : e.isPlus() ? new double[] {result[0] + range[0], result[1] + range[1]}
                : hull(result[0] * range[0], result[0] * range[1], result[1] * range[0],
                    result[1] * range[1]);
      }
      return result;
    }
    if (e.isPower() && e.exponent().isReal()) {
      final double[] range = boundedRange(e.base(), x);
      final double exponent = e.exponent().evalf();
      if (range == null) {
        return null;
      }
      if (range[0] > 0.0) {
        return hull(Math.pow(range[0], exponent), Math.pow(range[1], exponent));
      }
      if (e.exponent().isInteger() && (exponent > 0.0 || range[1] < 0.0)) {
        final double low = Math.pow(range[0], exponent);
        final double high = Math.pow(range[1], exponent);
        return range[1] < 0.0 ? hull(low, high) : hull(low, high, 0.0);
      }
    }
    return null;
  }

  private static double[] hull(double... values) {
    double low = Double.POSITIVE_INFINITY;
    double high = Double.NEGATIVE_INFINITY;
    for (double value : values) {
      low = Math.min(low, value);
      high = Math.max(high, value);
    }
    return new double[] {low, high};
  }

  /**
   * Whether each factor of the coefficient <code>e</code> with a circular function whose argument
   * depends on <code>x</code> is bounded away from <code>0</code>.
   */
  static boolean isBoundedAwayFromZero(IExpr e, ISymbol x) {
    for (IExpr factor : e.isTimes() ? (IAST) e : F.Times(e)) {
      if (factor.has(t -> t.isAST1() && t.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec,
          ID.Csc) && !t.first().isFree(x, true) && !hasFiniteLimitAtInfinity(t.first(), x), true)
          && signOfRange(boundedRange(factor, x)) == 0) {
        return false;
      }
    }
    return true;
  }

  /** <code>Sin(1/x)</code> doesn't oscillate at infinity. */
  private static boolean hasFiniteLimitAtInfinity(IExpr f, ISymbol x) {
    final IExpr limit = finiteLimit(f, x, F.CInfinity, EvalEngine.get());
    return limit.isPresent() && limit.isFree(x, true) && !limit.isConditionalExpression();
  }

  /** The sign of a {@link #boundedRange} which stays away from zero, otherwise <code>0</code>. */
  static int signOfRange(double[] range) {
    return range == null ? 0 : range[0] > 1.0e-9 ? 1 : range[1] < -1.0e-9 ? -1 : 0;
  }

  /**
   * The infinite limit of a product like <code>E^x*(Sin(x)-2)</code>, whose factors with
   * oscillations are bounded away from <code>0</code>.
   *
   * @return {@link F#NIL} if the product isn't of this form
   */
  private static @AllowNIL IExpr boundedFactorsLimit(IAST times, LimitData data,
      EvalEngine engine) {
    final IASTAppendable rest = F.TimesAlloc(times.argSize());
    int sign = 1;
    for (IExpr factor : times) {
      final int factorSign = factor.isFree(data.variable(), true) || !containsBoundedHead(factor)
          ? 0
          : signOfRange(boundedRange(factor, data.variable()));
      if (factorSign == 0) {
        rest.append(factor);
      } else {
        sign *= factorSign;
      }
    }
    if (rest.argSize() == times.argSize() || rest.argSize() == 0 || containsBoundedHead(rest)) {
      return F.NIL;
    }
    final IExpr limit = evalLimitQuiet(rest.oneIdentity1(), data);
    return limit.isInfinity() || limit.isNegativeInfinity()
        ? limit.isInfinity() == (sign > 0) ? F.CInfinity : F.CNInfinity
        : F.NIL;
  }

  /**
   * The limit <code>0</code> of a sum of two sines or cosines, which cancel each other at infinity:
   * <code>Sin(a)-Sin(b) == 2*Sin((a-b)/2)*Cos((a+b)/2)</code> with <code>a-b -> 0</code>.
   *
   * @return {@link F#NIL} if the sum isn't of this form
   */
  private static @AllowNIL IExpr sineDifferenceLimit(IExpr expr, LimitData data,
      EvalEngine engine) {
    if (!expr.isPlus2()) {
      return F.NIL;
    }
    final IExpr[] trig = new IExpr[2];
    final IExpr[] coefficient = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      final IExpr term = ((IAST) expr).get(i + 1);
      for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
        if (factor.isSin() || factor.isCos()) {
          trig[i] = factor;
        }
      }
      if (trig[i] == null || !isRealOrRootOnReals(trig[i].first(), data.variable())) {
        return F.NIL;
      }
      coefficient[i] = engine.evalQuiet(F.Divide(term, trig[i]));
    }
    if (!trig[0].head().equals(trig[1].head())
        || !coefficient[0].isFree(data.variable(), true) || !coefficient[0].isNumericFunction(true)
        || !engine.evalQuiet(F.Plus(coefficient[0], coefficient[1])).isZero()) {
      return F.NIL;
    }
    return evalLimitQuiet(engine.evalQuiet(F.Subtract(trig[0].first(), trig[1].first())), data)
        .isZero() ? F.C0 : F.NIL;
  }

  /** {@link #isRealOnReals} with roots, which are real next to <code>Infinity</code>. */
  private static boolean isRealOrRootOnReals(IExpr e, ISymbol x) {
    if (e.isPlus() || e.isTimes()) {
      return ((IAST) e).forAll(arg -> isRealOrRootOnReals(arg, x));
    }
    return e.isPower() && e.exponent().isReal() ? isRealOrRootOnReals(e.base(), x)
        : isRealOnReals(e, x);
  }

  /**
   * Returns an expression that pointwise dominates the magnitude of e(x) over the reals.
   */
  private static IExpr magnitudeUpperBound(IExpr e, ISymbol x) {
    if (e.isFree(x)) {
      return F.Abs(e);
    }
    if (!e.isAST()) {
      return F.Abs(e);
    }

    IAST ast = (IAST) e;
    IExpr head = ast.head();

    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Sin:
        case ID.Cos:
        case ID.Tanh:
          return F.C1;
        case ID.ArcTan:
        case ID.ArcCot:
          return F.eval(F.Times(F.C1D2, S.Pi));
        case ID.Log: {
          final double[] range = boundedRange(ast.arg1(), x);
          if (signOfRange(range) > 0) {
            return F.ZZ((long) Math
                .ceil(Math.max(Math.abs(Math.log(range[0])), Math.abs(Math.log(range[1])))));
          }
          break;
        }
        case ID.Plus:
          IASTAppendable sum = F.PlusAlloc(ast.argSize());
          for (int i = 1; i <= ast.argSize(); i++) {
            sum.append(magnitudeUpperBound(ast.get(i), x));
          }
          return F.eval(sum);
        case ID.Times:
          IASTAppendable prod = F.TimesAlloc(ast.argSize());
          for (int i = 1; i <= ast.argSize(); i++) {
            prod.append(magnitudeUpperBound(ast.get(i), x));
          }
          return F.eval(prod);
        case ID.Power:
          if (ast.argSize() == 2) {
            IExpr base = ast.arg1();
            IExpr exp = ast.arg2();
            if (base == S.E && containsBoundedHead(exp) && exp.isAST(S.Sin, 2)) {
              return S.E;
            }
            if (containsBoundedHead(base) && exp.isReal()) {
              // 1/(2+Sin(x)) is between 1/3 and 1
              final double[] range = boundedRange(e, x);
              if (range != null) {
                return F.ZZ((long) Math.ceil(Math.max(Math.abs(range[0]), Math.abs(range[1]))));
              }
            }
            if (exp.isNegativeSigned() || (exp.isNumber() && !exp.isReal())) {
              // 1/Sqrt(1-Cos(x)): an upper bound of the base is no bound of its reciprocal
              return F.Abs(e);
            }
            // Generalize the bound through powers (e.g. Abs(base)^exp)
            return F.eval(F.Power(magnitudeUpperBound(base, x), exp));
          }
          break;
      }
    }
    return F.Abs(e);
  }

  /**
   * The direction <code>d</code> of an infinite value <code>d*Infinity</code> which is neither
   * <code>Infinity</code> nor <code>-Infinity</code>, e.g. <code>-w</code> for
   * <code>(-Infinity)*w</code>.
   *
   * @return {@link F#NIL} if <code>value</code> is not of this form
   */
  private static IExpr symbolicDirection(IExpr value) {
    if (value.isInfinity() || value.isNegativeInfinity()) {
      return F.NIL;
    }
    if (value.isDirectedInfinity() && value.isAST1()) {
      return value.first();
    }
    if (value.isTimes()) {
      IAST times = (IAST) value;
      int index = -1;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isDirectedInfinity() && factor.isAST1()) {
          if (index > 0) {
            return F.NIL;
          }
          index = i;
        } else if (!factor.isFree(S.DirectedInfinity, true)) {
          return F.NIL;
        }
      }
      if (index > 0) {
        return F.Times(times.get(index).first(), times.removeAtCopy(index).oneIdentity1());
      }
    }
    return F.NIL;
  }

  /**
   * The limit at <code>+/-Infinity</code> of a product <code>u(x)*r(x)</code> whose factors <code>u</code>
   * have the magnitude 1 there, like <code>(-1)^x</code>, <code>I^x</code> or
   * <code>E^(I*Pi*x)</code>: <code>|u*r| == |r|</code>, so the product tends to <code>0</code> where
   * <code>r</code> does and to <code>ComplexInfinity</code> where <code>|r|</code> grows without
   * bound.
   *
   * @return {@link F#NIL} if there is no such factor or <code>r</code> has a finite nonzero limit
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr unimodularFactors(final IExpr expr, LimitData data, EvalEngine engine) {
    final ISymbol x = data.variable();
    final IExpr point = data.limitValue();
    // at a finite point the factors are continuous: the limit of the product is the product of
    // the limits
    if (!(point.isInfinity() || point.isNegativeInfinity())) {
      return F.NIL;
    }
    IAST factors = expr.isTimes() ? (IAST) expr : F.Times(expr);
    IASTAppendable rest = F.TimesAlloc(factors.argSize());
    boolean found = false;
    for (IExpr factor : factors) {
      if (isUnimodularOnReals(factor, x)) {
        found = true;
      } else if (isSignedPowerOnReals(factor, x)) {
        // c^g == (c/|c|)^g * |c|^g for a real g: (-1/2)^x is (-1)^x*(1/2)^x
        found = true;
        rest.append(F.Power(F.Abs.of(engine, factor.base()), factor.exponent()));
      } else {
        rest.append(factor);
      }
    }
    if (!found) {
      return F.NIL;
    }
    IExpr r = engine.evaluate(rest.oneIdentity1());
    if (!r.isFree(y -> isUnimodularOnReals(y, x), true)) {
      return F.NIL;
    }
    IExpr limit = evalLimitQuiet(r, data);
    if (limit.isZero()) {
      return F.C0;
    }
    if (limit.isDirectedInfinity()) {
      return F.CComplexInfinity;
    }
    return F.NIL;
  }

  /**
   * Whether <code>e</code> is a power <code>c^g(x)</code> of a number <code>c</code> of magnitude 1
   * (but not 1) with an exponent which is real for real <code>x</code>, or <code>E^(I*g(x))</code>.
   */
  private static boolean isUnimodularOnReals(IExpr e, ISymbol x) {
    if (!e.isPower() || e.exponent().isFree(x)) {
      return false;
    }
    IExpr base = e.base();
    IExpr exponent = e.exponent();
    if (base == S.E) {
      if (!exponent.isTimes() || !exponent.first().isNumber()
          || !((INumber) exponent.first()).re().isZero()) {
        return false;
      }
      return isRealOnReals(((IAST) exponent).rest().oneIdentity1(), x);
    }
    if (!base.isNumber() || base.isOne()) {
      return false;
    }
    if (!F.Abs.of(base).isOne()) {
      return false;
    }
    return isRealOnReals(exponent, x);
  }

  /**
   * Whether <code>e</code> is a power <code>c^g(x)</code> of a nonzero number <code>c</code> which
   * isn't a positive real number and whose magnitude isn't 1, with an exponent which is real for
   * real <code>x</code>.
   */
  private static boolean isSignedPowerOnReals(IExpr e, ISymbol x) {
    if (!e.isPower() || e.exponent().isFree(x) || !e.base().isNumber() || e.base().isZero()
        || e.base().isPositive()) {
      return false;
    }
    IExpr magnitude = F.Abs.of(e.base());
    return !magnitude.isOne() && magnitude.isNumericFunction(true)
        && isRealOnReals(e.exponent(), x);
  }

  /**
   * Whether <code>e</code> is built from <code>x</code> and real constants with
   * <code>Plus</code>, <code>Times</code> and integer powers: real for all real <code>x</code>
   * except at its poles.
   */
  private static boolean isRealOnReals(IExpr e, ISymbol x) {
    if (e.equals(x)) {
      return true;
    }
    if (e.isFree(x)) {
      return e.isRealResult();
    }
    if (e.isPlus() || e.isTimes()) {
      for (IExpr arg : (IAST) e) {
        if (!isRealOnReals(arg, x)) {
          return false;
        }
      }
      return true;
    }
    return e.isPower() && e.exponent().isInteger() && isRealOnReals(e.base(), x);
  }

  /**
   * Resolves limits of vanishing magnitude-bounded expressions (e.g. envelope squeeze theorem).
   */
  private static IExpr envelopeBounded(final IExpr expr, LimitData data, EvalEngine engine) {
    if (!containsBoundedHead(expr)) {
      return F.NIL;
    }

    IExpr b = magnitudeUpperBound(expr, data.variable());

    // Prevent infinite recursion: if the bound still contains oscillating heads
    // (e.g., they were trapped inside Log or Power), the squeeze fails symbolically.
    if (b.equals(F.Abs(expr)) || containsBoundedHead(b)) {
      return F.NIL;
    }

    final ISymbol x = data.variable();
    if (b.isPlus() && ((IAST) b).exists(t -> t.isFree(x) && !t.isZero())) {
      // a sum of magnitudes with a constant one doesn't go to 0, like Pi/2+Abs(x)^3/E^Re(x) of
      // ArcTan(x)+x^3/E^x
      return F.NIL;
    }
    if (!b.isFree(x)) {
      IExpr limBound = evalLimitQuiet(realAlongTheApproach(b, data), data);
      if (limBound.isZero()) {
        return F.C0;
      }
    }
    return F.NIL;
  }

  /**
   * <code>Re(x)</code>, <code>Im(x)</code> and, at <code>+/-Infinity</code>, <code>Abs(x)</code>
   * of the limit variable <code>x</code> replaced by their values for real <code>x</code>, when
   * <code>x</code> approaches a real point or <code>+/-Infinity</code>.
   */
  private static IExpr realAlongTheApproach(IExpr expr, LimitData data) {
    final ISymbol x = data.variable();
    final IExpr point = data.limitValue();
    final boolean positiveInfinity = point.isInfinity();
    final boolean negativeInfinity = point.isNegativeInfinity();
    if (!positiveInfinity && !negativeInfinity && !point.isRealResult()) {
      return expr;
    }
    return F.subst(expr, e -> {
      if (e.isAST1() && e.first().equals(x)) {
        if (e.isAST(S.Re, 2)) {
          return x;
        }
        if (e.isAST(S.Im, 2)) {
          return F.C0;
        }
        if (e.isAbs()) {
          if (positiveInfinity) {
            return x;
          }
          if (negativeInfinity) {
            return F.Negate(x);
          }
        }
      }
      return F.NIL;
    });
  }

  /**
   * <code>expr</code> for a real variable <code>x</code> next to the real or infinite point
   * <code>x0</code>:
   * <ul>
   * <li><code>Re(g), Im(g), Conjugate(g)</code> of a real <code>g</code>, and of a <code>g</code>
   * with complex numbers but no other symbols, whose parts are written out</li>
   * <li><code>Abs(c^g) == Abs(c)^g</code> for a real <code>g</code>, and
   * <code>Abs(g!) == g!</code> for <code>g -> Infinity</code></li>
   * <li><code>h^e</code> for a real <code>e -> 0</code> at an infinite point as
   * <code>Abs(h)^e</code>: the factor <code>E^(I*e*Arg(h))</code> tends to 1. An example is
   * <code>(z^n/n)^(1/n)</code>, whose limit is <code>Abs(z)</code>.</li>
   * </ul>
   *
   * @return {@link F#NIL} if there is nothing to rewrite
   */
  private static @AllowNIL IExpr onRealApproach(IExpr expr, ISymbol x, IExpr x0,
      EvalEngine engine) {
    final boolean isInfinite = x0.isDirectedInfinity();
    IExpr result = expr;
    if (result.has(e -> e.isAST1() && e.isFunctionID(ID.Re, ID.Im, ID.Conjugate, ID.Abs)
        && !e.first().isFree(x, true), true)) {
      // a second pass for Re(n) in 2^Re(n), the value of Abs(2^n)
      for (int i = 0; i < 2; i++) {
        final IExpr rewritten = F.subst(result, e -> e.isAST1() && !e.first().isFree(x, true)
            ? realParts((IAST) e, x, x0, engine)
            : F.NIL);
        if (rewritten.isNIL() || rewritten.equals(result)) {
          break;
        }
        result = engine.evalQuiet(rewritten);
      }
    }
    if (isInfinite) {
      final IExpr rewritten = withModulus(result, x, x0, true, engine);
      if (!rewritten.equals(result)) {
        result = engine.evalQuiet(rewritten);
      }
    }
    return result.equals(expr) || !result.isIndeterminateFree() ? F.NIL : result;
  }

  /** <code>h^e</code> with a real <code>e -> 0</code> written as <code>Abs(h)^e</code>. */
  private static @AllowNIL IExpr withModulus(IExpr e, ISymbol x, IExpr x0, EvalEngine engine) {
    if (!e.isPower() || e.base().isFree(x, true) || !e.exponent().isPower()
        && !e.exponent().isTimes() || !isRealOnReals(e.exponent(), x)
        || !engine.evalQuiet(F.subst(e.exponent(), x, x0)).isZero()) {
      return F.NIL;
    }
    return vanishingPowerOfModulus(e.base(), e.exponent(), x, engine);
  }

  /**
   * <code>expr</code> with {@link #withModulus(IExpr, ISymbol, IExpr, EvalEngine)} where it doesn't
   * change the limit. The ratio of both forms tends to 1, so the power may be a factor, but not a
   * part of <code>x*((c^x)^(1/x)-c)</code>, and a term of a sum only if this term has a finite
   * limit.
   */
  private static IExpr withModulus(IExpr expr, ISymbol x, IExpr x0, boolean isSumAllowed,
      EvalEngine engine) {
    if (expr.isFree(x, true)) {
      return expr;
    }
    if (expr.isTimes()) {
      return ((IAST) expr).map(factor -> withModulus(factor, x, x0, false, engine), 1);
    }
    if (expr.isPlus()) {
      if (!isSumAllowed) {
        return expr;
      }
      return ((IAST) expr).map(term -> {
        final IExpr rewritten = withModulus(term, x, x0, false, engine);
        return rewritten.equals(term) || finiteLimit(rewritten, x, x0, engine).isNIL() ? term
            : rewritten;
      }, 1);
    }
    if (expr.isAbs()) {
      return F.Abs(withModulus(expr.first(), x, x0, false, engine));
    }
    if (isSumAllowed && (expr.isLog() || expr.isExp())) {
      // continuous functions of a part with a finite limit
      final IExpr part = expr.isLog() ? expr.first() : expr.exponent();
      final IExpr rewritten = withModulus(part, x, x0, false, engine);
      if (rewritten.equals(part)) {
        return expr;
      }
      final IExpr limit = finiteLimit(rewritten, x, x0, engine);
      if (expr.isLog()) {
        return limit.isPresent() && limit.isPositiveResult() ? F.Log(rewritten) : expr;
      }
      return limit.isPresent() ? F.Exp(rewritten) : expr;
    }
    if (expr.isPower() && expr.exponent().isReal()) {
      return F.Power(withModulus(expr.base(), x, x0, false, engine), expr.exponent());
    }
    return withModulus(expr, x, x0, engine).orElse(expr);
  }

  /** The limit of <code>f</code>, {@link F#NIL} if it isn't known or not finite. */
  private static @AllowNIL IExpr finiteLimit(IExpr f, ISymbol x, IExpr x0, EvalEngine engine) {
    final IExpr limit = engine.evalQuiet(F.Limit(f, F.Rule(x, x0)));
    return limit.isFree(S.Limit, true) && limit.isSpecialsFree() && !limit.isInterval() ? limit
        : F.NIL;
  }

  /**
   * Whether there is a power <code>(c^x)^(1/x)</code> with a number <code>c</code> which isn't
   * positive: its argument has jumps, so that it isn't <code>c</code>, and only its limit is known.
   */
  private static boolean hasTurningPower(IExpr expr, ISymbol x, IExpr x0, EvalEngine engine) {
    return expr.has(e -> withModulus(e, x, x0, engine).isPresent()
        && e.base().has(p -> p.isPower() && p.base().isNumericFunction(true)
            && !p.base().isPositiveResult() && !p.exponent().isFree(x, true), true), true);
  }

  /** The value of <code>Re, Im, Conjugate</code> or <code>Abs</code> in {@link #onRealApproach}. */
  private static @AllowNIL IExpr realParts(IAST ast, ISymbol x, IExpr x0, EvalEngine engine) {
    final IExpr g = ast.arg1();
    final boolean isReal = isRealOnReals(g, x);
    switch (ast.headID()) {
      case ID.Re:
      case ID.Conjugate:
        if (isReal) {
          return g;
        }
        break;
      case ID.Im:
        if (isReal) {
          return F.C0;
        }
        break;
      case ID.Abs:
        if (g.isPower() && g.base().isFree(x, true) && !g.base().isZero()
            && isRealOnReals(g.exponent(), x)) {
          return F.Power(F.Abs(g.base()), g.exponent());
        }
        if (g.isTimes() && ((IAST) g).exists(f -> f.isPower() && f.base().isFree(x, true)
            && !f.exponent().isFree(x, true) && isRealOnReals(f.exponent(), x))) {
          return ((IAST) g).map(f -> F.Abs(f), 1);
        }
        if ((g.isAST(S.Factorial, 2) || g.isAST(S.Gamma, 2) || g.isAST(S.Factorial2, 2))
            && x0.isInfinity() && isRealOnReals(g.first(), x)
            && engine.evalQuiet(F.Limit(g.first(), F.Rule(x, x0))).isInfinity()) {
          return g;
        }
        return F.NIL;
      default:
        return F.NIL;
    }
    if (g.isTimes() && ((IAST) g).exists(f -> isRealOnReals(f, x))) {
      // Re(r*h) == r*Re(h) for a real r
      final IAST[] split = ((IAST) g).filter(f -> isRealOnReals(f, x));
      return F.Times(split[0].oneIdentity1(),
          F.unaryAST1(ast.head(), split[1].oneIdentity1()));
    }
    if (g.isFree(z -> z.isSymbol() && !z.equals(x) && !z.isConstantAttribute()
        && !z.isBuiltInSymbol(), true)) {
      final IExpr parts = engine.evalQuiet(F.ComplexExpand(ast));
      if (parts.isFree(z -> z.isFunctionID(ID.Re, ID.Im, ID.Conjugate, ID.Arg), true)) {
        return engine.evalQuiet(F.Together(parts));
      }
      final IExpr conjugate = reflected(g, x);
      if (conjugate.isPresent()) {
        switch (ast.headID()) {
          case ID.Re:
            return F.Times(F.C1D2, F.Plus(g, conjugate));
          case ID.Im:
            return F.Times(F.CN1D2, F.CI, F.Subtract(g, conjugate));
          default:
            return conjugate;
        }
      }
    }
    return F.NIL;
  }

  /** Meromorphic functions of one argument which are real for real arguments. */
  private static final Set<ISymbol> REAL_MEROMORPHIC = Set.of(S.Gamma, S.Factorial, S.Zeta,
      S.Sin, S.Cos, S.Tan, S.Cot, S.Sec, S.Csc, S.Sinh, S.Cosh, S.Tanh, S.Coth, S.Sech, S.Csch,
      S.Erf, S.Erfc, S.Erfi, S.AiryAi, S.AiryBi, S.FresnelS, S.FresnelC, S.SinIntegral);

  /**
   * The conjugate <code>f(Conjugate(z))</code> of a meromorphic function <code>f(z)</code> for a
   * real <code>x</code>: <code>Gamma(-I*x)</code> for <code>Gamma(I*x)</code>.
   *
   * @return {@link F#NIL} if <code>g</code> isn't built of such functions
   */
  private static @AllowNIL IExpr reflected(IExpr g, ISymbol x) {
    if (g.isNumber()) {
      return ((INumber) g).conjugate();
    }
    if (g.equals(x) || g.isRealConstant()) {
      return g;
    }
    if (!g.isAST()) {
      return F.NIL;
    }
    final IAST f = (IAST) g;
    if (f.isPower()) {
      final IExpr base = reflected(f.base(), x);
      if (f.exponent().isInteger()) {
        return base.isNIL() ? F.NIL : F.Power(base, f.exponent());
      }
      final IExpr exponent = f.base().isPositiveResult() ? reflected(f.exponent(), x) : F.NIL;
      return exponent.isNIL() ? F.NIL : F.Power(f.base(), exponent);
    }
    final int first = f.isAST2() && f.first().isInteger()
        && (f.isAST(S.PolyGamma) || f.isAST(S.BesselJ) || f.isAST(S.BesselI)) ? 2 : 1;
    if (!f.isPlus() && !f.isTimes() && first == 1
        && !(f.isAST1() && REAL_MEROMORPHIC.contains(f.head()))) {
      return F.NIL;
    }
    final IASTMutable result = f.copy();
    for (int i = first; i < f.size(); i++) {
      final IExpr argument = reflected(f.get(i), x);
      if (argument.isNIL()) {
        return F.NIL;
      }
      result.set(i, argument);
    }
    return result;
  }

  /**
   * <code>E^(e*Log(Abs(base)))</code> with the logarithm of a product written as a sum, for a
   * <code>base</code> which has a factor <code>c^g(x)</code> with a <code>c</code> which isn't known
   * to be positive.
   *
   * @return {@link F#NIL} if <code>base</code> has another form
   */
  private static @AllowNIL IExpr vanishingPowerOfModulus(IExpr base, IExpr e, ISymbol x,
      EvalEngine engine) {
    final IAST factors = base.isTimes() ? (IAST) base : F.Times(base);
    final IASTAppendable logs = F.PlusAlloc(factors.argSize());
    boolean found = false;
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isFree(x, true) && !factor.exponent().isFree(x, true)
          && isRealOnReals(factor.exponent(), x)) {
        final IExpr c = factor.base();
        if (c.isZero()) {
          return F.NIL;
        }
        found |= !c.isPositiveResult();
        logs.append(F.Times(e, factor.exponent(), F.Log(F.Abs(c))));
      } else if (factor.isFree(x, true) || isRealOnReals(factor, x)) {
        logs.append(F.Times(e, F.Log(F.Abs(factor))));
      } else {
        return F.NIL;
      }
    }
    return found ? F.Exp(engine.evalQuiet(logs)) : F.NIL;
  }

  /**
   * The powers <code>0^g(x)</code>, <code>Infinity^g(x)</code> and
   * <code>E^(+/-Infinity*g(x))</code> next to the limit point: their values where <code>g</code> is
   * positive and where it is negative, <code>0</code> and <code>ComplexInfinity</code> for
   * <code>0^g</code>, <code>Infinity</code> and <code>0</code> for <code>Infinity^g</code>.
   *
   * @return {@link F#NIL} if there is no such power whose exponent has a sign next to the point
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr zeroBasePowers(IExpr expr, LimitData data, EvalEngine engine) {
    final ISymbol symbol = data.variable();
    if (!expr.has(x -> degeneratePowerExponent(x, symbol).isPresent(), true)) {
      return F.NIL;
    }
    final IExpr point = data.limitValue();
    if (!point.isDirectedInfinity() && data.direction() == Direction.TWO_SIDED) {
      return F.NIL;
    }
    return F.subst(expr, x -> {
      final IExpr g = degeneratePowerExponent(x, symbol);
      if (g.isNIL()) {
        return F.NIL;
      }
      final int sign = signNextToLimit(g, data, engine);
      if (sign == 0) {
        return F.NIL;
      }
      if (x.base().isZero()) {
        return sign > 0 ? F.C0 : F.CComplexInfinity;
      }
      return sign > 0 ? F.CInfinity : F.C0;
    });
  }

  /**
   * The exponent <code>g</code> of a power <code>0^g</code> or <code>Infinity^g</code>, or
   * <code>+/-g</code> of <code>E^(+/-Infinity*g)</code>, which depends on <code>symbol</code>.
   *
   * @return {@link F#NIL} if <code>x</code> isn't such a power
   */
  @org.matheclipse.core.annotation.AllowNIL
  static IExpr degeneratePowerExponent(IExpr x, ISymbol symbol) {
    if (!x.isPower() || x.exponent().isFree(symbol)) {
      return F.NIL;
    }
    final IExpr base = x.base();
    final IExpr exponent = x.exponent();
    if (base.isZero() || base.isInfinity()) {
      return exponent;
    }
    if (base == S.E && exponent.isTimes()) {
      final IAST times = (IAST) exponent;
      for (int i = 1; i < times.size(); i++) {
        final IExpr factor = times.get(i);
        if (factor.isInfinity() || factor.isNegativeInfinity()) {
          final IExpr rest = times.removeAtCopy(i).oneIdentity1();
          if (!rest.isFree(S.DirectedInfinity, true)) {
            return F.NIL;
          }
          return factor.isInfinity() ? rest : F.Negate(rest);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The sign of <code>g</code> next to the limit point: the sign of its limit there, and where the
   * limit is 0 the sign of <code>g</code> at two points very close to the point.
   *
   * @return <code>0</code> if the sign is not known
   */
  private static int signNextToLimit(IExpr g, LimitData data, EvalEngine engine) {
    final ISymbol symbol = data.variable();
    final IExpr point = data.limitValue();
    final IExpr limit = engine.evalQuiet(point.isDirectedInfinity() ? F.Limit(g, data.rule())
        : F.Limit(g, data.rule(), F.Rule(S.Direction, F.ZZ(data.direction().toInt()))));
    if (limit.isInfinity()) {
      return 1;
    }
    if (limit.isNegativeInfinity()) {
      return -1;
    }
    if (!limit.isZero()) {
      final IExpr value = engine.evalN(limit);
      if (!value.isReal() || value.isZero()) {
        return 0;
      }
      return value.isPositive() ? 1 : -1;
    }
    int sign = 0;
    for (int exponent = 30; exponent <= 40; exponent += 10) {
      final IExpr step = F.Power(F.C10, F.ZZ(exponent));
      final IExpr sample;
      if (point.isInfinity()) {
        sample = step;
      } else if (point.isNegativeInfinity()) {
        sample = F.Negate(step);
      } else {
        final IExpr distance = F.Power(step, F.CN1);
        sample = data.direction() == Direction.FROM_ABOVE ? F.Plus(point, distance)
            : F.Subtract(point, distance);
      }
      // the exact value first: 1+10^(-30)-1 is 10^(-30)
      final IExpr exact =
          engine.evalQuiet(F.subst(g, y -> y.equals(symbol) ? sample : F.NIL));
      final IExpr value = engine.evalN(exact);
      if (!value.isReal() || value.isZero()) {
        return 0;
      }
      final int s = value.isPositive() ? 1 : -1;
      if (sign != 0 && sign != s) {
        return 0;
      }
      sign = s;
    }
    return sign;
  }

  /** The largest order <code>n</code> of an exponential integral which is expanded at 0. */
  private static final int MAX_EXPINTEGRAL_ORDER = 4;

  /** <code>ExpIntegralE(n, u)</code> with <code>n >= 1</code> or <code>Gamma(-m, u)</code>. */
  private static boolean isIntegerExpIntegral(IExpr x) {
    if (!x.isAST2() || !x.first().isInteger()) {
      return false;
    }
    int n = x.first().toIntDefault();
    if (F.isNotPresent(n)) {
      return false;
    }
    if (x.isAST(S.ExpIntegralE)) {
      return n >= 1 && n <= MAX_EXPINTEGRAL_ORDER;
    }
    return x.isAST(S.Gamma) && n <= 0 && -n < MAX_EXPINTEGRAL_ORDER;
  }

  /** <code>Gamma(a, u)</code> with a rational, non-integer <code>a</code>. */
  private static boolean isFractionalIncompleteGamma(IExpr x) {
    return x.isAST(S.Gamma, 3) && x.first().isRational() && !x.first().isInteger();
  }

  /**
   * Each exponential integral whose argument <code>u</code> tends to 0 as <code>E_n(u) ==
   * (-u)^(n-1)/(n-1)!*(PolyGamma(0,n) - Log(u)) - Sum((-u)^k/((k-n+1)*k!), k != n-1)</code> with
   * the powers up to <code>n + terms</code>. An incomplete <code>Gamma(a, u)</code> with a rational,
   * non-integer <code>a</code> is written as
   * <code>Gamma(a) - Sum((-1)^k*u^(a+k)/(k!*(a+k)))</code>, which holds on the principal branch of
   * <code>u^a</code>, so on both sides of the point.
   *
   * @return {@link F#NIL} if there is no such exponential integral
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr expIntegralsAtZero(IExpr expr, IAST rule, int terms, EvalEngine engine) {
    final IExpr symbol = rule.arg1();
    final IExpr point = rule.arg2();
    // replaceAll() is NIL if nothing was replaced: the same limit is not asked again
    IExpr result = expr.replaceAll(x -> {
      if (!(isIntegerExpIntegral(x) || isFractionalIncompleteGamma(x))
          || x.second().isFree(symbol, true)) {
        return F.NIL;
      }
      final IExpr u = x.second();
      if (!engine.evalQuiet(F.subst(u, symbol, point)).isZero()) {
        return F.NIL;
      }
      if (isFractionalIncompleteGamma(x)) {
        return org.matheclipse.core.builtin.SeriesFunctions
            .incompleteGammaSum((IRational) x.first(), u, terms);
      }
      int n = x.isAST(S.ExpIntegralE) ? x.first().toIntDefault() : 1 - x.first().toIntDefault();
      IASTAppendable sum = F.PlusAlloc(n + terms + 2);
      IExpr psi = F.Negate(S.EulerGamma);
      for (int k = 1; k < n; k++) {
        psi = F.Plus(psi, F.QQ(1, k));
      }
      sum.append(F.Times(F.Power(F.Negate(u), F.ZZ(n - 1)),
          F.Power(F.Factorial(F.ZZ(n - 1)), F.CN1), F.Subtract(psi, F.Log(u))));
      for (int k = 0; k <= n + terms; k++) {
        if (k != n - 1) {
          sum.append(F.Times(F.CN1, F.Power(F.Negate(u), F.ZZ(k)),
              F.Power(F.Times(F.ZZ(k - n + 1), F.Factorial(F.ZZ(k))), F.CN1)));
        }
      }
      if (x.isAST(S.ExpIntegralE)) {
        return sum;
      }
      // Gamma(-m, u) == u^(-m)*E_(m+1)(u)
      return F.Times(F.Power(u, F.ZZ(1 - n)), sum);
    });
    if (result.isNIL()) {
      return F.NIL;
    }
    if (expr.has(Limit::isFractionalIncompleteGamma, true)) {
      // the powers u^(a+k) multiplied out, so that they cancel against the powers of u around them
      return engine.evalQuiet(F.Expand(result));
    }
    return engine.evalQuiet(result);
  }

  /**
   * The limit of <code>0^e</code>. Next to the limit point <code>0^e</code> is <code>0</code> where
   * <code>Re(e) &gt; 0</code> and <code>ComplexInfinity</code> where <code>Re(e) &lt; 0</code>, so
   * the sign of the real part of the exponent on the approached side decides; where the two sides
   * of a two sided limit disagree the limit is <code>Indeterminate</code>.
   *
   * @return {@link F#NIL} if the sign of the real part is not decided
   */
  private static @AllowNIL IExpr zeroPowerLimit(IExpr exponent, LimitData data,
      EvalEngine engine) {
    IExpr limitExp = evalLimitQuiet(exponent, data);
    if (limitExp.isInfinity()) {
      return F.C0;
    }
    if (limitExp.isNegativeInfinity()) {
      return F.CComplexInfinity;
    }
    if (limitExp.isNIL() || !limitExp.isFree(S.Limit) || !limitExp.isIndeterminateFree()) {
      return F.NIL;
    }
    if (!data.limitValue().isRealResult() && !data.limitValue().isDirectedInfinity()) {
      // at a complex point the exponent approaches its limit from every direction: only the real
      // part of the limit itself decides
      IExpr re = engine.evalQuiet(F.Re(limitExp));
      if (re.isPositiveResult()) {
        return F.C0;
      }
      if (re.isNegativeResult()) {
        return F.CComplexInfinity;
      }
      return re.isZero() ? S.Indeterminate : F.NIL;
    }
    // the variable approaches the limit point along the real axis; parameters not known to be
    // real keep their real part
    IAST parameters = new VariablesSet(exponent).getVarList();
    IASTAppendable complexParameters = F.ListAlloc();
    for (int i = 1; i < parameters.size(); i++) {
      if (!parameters.get(i).equals(data.variable()) && !parameters.get(i).isRealResult()) {
        complexParameters.append(parameters.get(i));
      }
    }
    IExpr realPart =
        engine.evalQuiet(F.binaryAST2(S.ComplexExpand, F.Re(exponent), complexParameters));
    if (realPart.isNIL() || !realPart.isFree(y -> (y.isAST(S.Re, 2) || y.isAST(S.Im, 2))
        && !y.first().isFree(data.variable(), true), true)) {
      return F.NIL;
    }
    IExpr realLimit = evalLimitQuiet(realPart, data);
    if (realLimit.isNIL() || !realLimit.isFree(S.Limit) || !realLimit.isIndeterminateFree()) {
      return F.NIL;
    }
    if (realLimit.isPositiveResult() || realLimit.isInfinity()
        || AbstractAssumptions.assumePositive(realLimit)) {
      return F.C0;
    }
    if (realLimit.isNegativeResult() || realLimit.isNegativeInfinity()
        || AbstractAssumptions.assumeNegative(realLimit)) {
      return F.CComplexInfinity;
    }
    if (!realLimit.isZero()) {
      if (realLimit.isNumericFunction(true) || !realLimit.isFree(data.variable(), true)) {
        return F.NIL;
      }
      // 0 where the real part of the limit of the exponent is positive; a real part of
      // parameters known to be real is the condition itself
      IExpr value =
          realLimit.has(S.Re, true) ? engine.evaluate(F.Power(F.C0, limitExp)) : F.C0;
      return F.ConditionalExpression(value, F.Greater(realLimit, F.C0));
    }
    if (data.direction() == Direction.TWO_SIDED && !data.limitValue().isInfinity()
        && !data.limitValue().isNegativeInfinity()) {
      int above = decidedSign(signAtLimitPoint(realPart,
          new LimitData(data.variable(), data.limitValue(), data.rule(), Direction.FROM_ABOVE),
          engine));
      int below = decidedSign(signAtLimitPoint(realPart,
          new LimitData(data.variable(), data.limitValue(), data.rule(), Direction.FROM_BELOW),
          engine));
      if (above == 0 && below == 0 && realPart.isFree(data.variable())) {
        // Re(e) is 0 on both sides: 0^(I*t) has no limit
        return S.Indeterminate;
      }
      if (above == 0 || below == 0) {
        return F.NIL;
      }
      if (above != below) {
        return S.Indeterminate;
      }
      return above > 0 ? F.C0 : F.CComplexInfinity;
    }
    int side = decidedSign(signAtLimitPoint(realPart, data, engine));
    if (side > 0) {
      return F.C0;
    }
    if (side < 0) {
      return F.CComplexInfinity;
    }
    return realPart.isZero() ? S.Indeterminate : F.NIL;
  }

  /** <code>E^Limit(exponent)</code> in closed form, or {@link F#NIL} if the limit is unknown. */
  @AllowNIL
  private static IExpr expOfLimit(IExpr exponent, LimitData data, EvalEngine engine) {
    IExpr limit = evalLimitQuiet(exponent, data);

    // Fallback to Gruntz if L'Hopital returns Indeterminate or fails
    if (!limit.isIndeterminateFree() || limit.isNIL()) {
      limit = LimitGruntz.evaluateLimit(exponent, data.variable(), data.limitValue(),
          data.direction(), engine);
    }
    if (limit.isNIL() || limit.isAST(S.Limit) || !limit.isIndeterminateFree()) {
      return F.NIL;
    }
    // Use PowerExpand to cleanly format terms like E^(Log(a)/2) into Sqrt(a)
    IExpr power = engine.evaluate(F.PowerExpand(F.Exp(limit)));
    // PowerExpand leaves E^(3*Log(3)) alone - collapse a constant result to its closed form
    // so (2^x+3^x)^(3/x) reports 27 rather than E^(3*Log(3))
    return power.isFree(data.variable()) ? LimitGruntz.collapseConstant(power, engine) : power;
  }

  /**
   * The limit of a product with several powers of a variable exponent, such as
   * <code>2^x*(x/(2*x-1))^x</code>. The powers can tend to 0 and to infinity while their product
   * has a finite limit, so their logarithms are added before the limit is taken:
   * <code>f1^g1*f2^g2 == E^(g1*Log(f1)+g2*Log(f2))</code> for bases which are positive near the
   * limit point.
   *
   * @return {@link F#NIL} if there are less than two such powers, if none of them has a variable
   *         base, if a base is not known to be positive, or if a limit is unknown
   */
  @AllowNIL
  private static IExpr variablePowersLimit(IAST timesAST, LimitData data, EvalEngine engine) {
    final ISymbol variable = data.variable();
    final IASTAppendable logs = F.PlusAlloc(timesAST.size());
    final IASTAppendable rest = F.TimesAlloc(timesAST.size());
    boolean variableBase = false;
    for (IExpr factor : timesAST) {
      if (factor.isPower() && !factor.exponent().isFree(variable)) {
        logs.append(F.Times(factor.exponent(), F.Log(factor.base())));
        variableBase |= !factor.base().isFree(variable);
      } else {
        rest.append(factor);
      }
    }
    if (!variableBase || logs.argSize() < 2) {
      return F.NIL;
    }
    for (IExpr factor : timesAST) {
      if (factor.isPower() && !factor.exponent().isFree(variable)) {
        final IExpr base = factor.base();
        final boolean positive = base.isFree(variable) ? base.isPositiveResult()
            : decidedSign(signAtLimitPoint(base, data, engine)) > 0;
        if (!positive) {
          return F.NIL;
        }
      }
    }
    final IExpr powers = expOfLimit(engine.evaluate(logs), data, engine);
    if (powers.isNIL() || rest.isEmpty()) {
      return powers;
    }
    final IExpr factors = evalLimitQuiet(engine.evaluate(rest), data);
    if (factors.isNIL() || !factors.isFree(S.Limit)) {
      return F.NIL;
    }
    final IExpr product = engine.evalQuiet(F.Times(factors, powers));
    return !product.isIndeterminateFree() || isZeroTimesInfinity(F.Times(factors, powers), engine)
        ? F.NIL
        : product;
  }

  private static IExpr powerLimit(final IAST powerAST, LimitData data, EvalEngine engine) {
    IExpr base = powerAST.arg1();
    IExpr exponent = powerAST.arg2();

    // --- UNIVERSAL POWER FORM HEURISTIC ---
    // Transformation: Limit(f(x)^g(x), x->a) == Exp(Limit(g(x) * Log(f(x)), x->a))
    // MUST be at the very top to prevent 1^Infinity, 0^0, and Infinity^0 forms
    // from being prematurely evaluated to Indeterminate by naive base/exponent checks.
    if (!base.isFree(data.variable()) && !exponent.isFree(data.variable())) {
      IExpr powerResult =
          expOfLimit(engine.evaluate(F.Times(exponent, F.Log(base))), data, engine);
      if (powerResult.isPresent()) {
        return powerResult;
      }
    }

    // Safely processes a^f(x) by evaluating Limit(f(x)) first.
    if (base.isFree(data.variable())) {
      if (base.isZero()) {
        return zeroPowerLimit(exponent, data, engine);
      } else {
        IExpr limitExp = evalLimitQuiet(exponent, data);
        if (limitExp.isPresent() && !limitExp.isNIL() && limitExp.isFree(S.Indeterminate)
            && limitExp.isFree(S.Limit)) {

          // Allow Symja's native power logic to resolve forms like E^Infinity -> Infinity; a
          // symbolic base to an infinite power is Indeterminate there and is decided below
          IExpr result = limitExp.isDirectedInfinity() && !base.isNumericFunction(true)
              ? F.Power(base, limitExp)
              : engine.evaluate(F.Power(base, limitExp));
          if (!result.isPower() || !result.base().equals(base)) {
            return result;
          }

          IExpr infiniteDirection = symbolicDirection(limitExp);
          if (infiniteDirection.isPresent()) {
            // the exponent runs to infinity in a symbolic direction: for a base greater than 1
            // the real part of the direction decides
            IExpr logBase = engine.evaluate(F.Log(base));
            if (logBase.isPositiveResult()) {
              IExpr realPart = engine.evaluate(F.Re(infiniteDirection));
              if (realPart.isNegativeResult() || AbstractAssumptions.assumeNegative(realPart)) {
                return F.C0;
              }
              if (realPart.isPositiveResult() || AbstractAssumptions.assumePositive(realPart)) {
                return infiniteDirection.isRealResult() ? F.CInfinity : F.CComplexInfinity;
              }
            }
          }
          if (limitExp.isInfinity() || limitExp.isNegativeInfinity()) {
            // a symbolic base which the assumptions place below or above 1
            boolean below = base.isPositiveResult() && AbstractAssumptions.assumeLessThan(base, F.C1);
            boolean above = AbstractAssumptions.assumeGreaterThan(base, F.C1);
            if (below || above) {
              return (above == limitExp.isInfinity()) ? F.CInfinity : F.C0;
            }
          }

          if ((limitExp.isInfinity() || limitExp.isNegativeInfinity())
              && !base.isNumericFunction(true)) {
            // a symbolic base inside or outside of the unit circle
            final IExpr modulus = limitExp.isInfinity() ? F.Abs(base) : F.Abs(F.Power(base, F.CN1));
            if (engine.evalTrue(F.Less(modulus, F.C1))) {
              return F.C0;
            }
            if (engine.evalTrue(F.Greater(modulus, F.C1))) {
              return F.CComplexInfinity;
            }
          }

          // Fallback for unresolved symbolic bases (e.g., a^Infinity -> ConditionalExpression)
          if (limitExp.isInfinity() || limitExp.isNegativeInfinity()) {
            IExpr evalLogBase = engine.evaluate(F.Log(base));
            if (evalLogBase.isNumericFunction(true) && !evalLogBase.isRealResult()) {
              // a negative or complex constant base: |base^t| == E^(t*Re(Log(base)))
              IExpr re = engine.evalQuiet(F.Re(evalLogBase));
              int sign = re.isZero() ? 0
                  : re.isPositiveResult() ? 1 : re.isNegativeResult() ? -1 : Integer.MIN_VALUE;
              if (sign != Integer.MIN_VALUE) {
                if (sign == 0) {
                  // base^t turns around the unit circle
                  return S.Indeterminate;
                }
                return (sign > 0) == limitExp.isInfinity() ? F.CComplexInfinity : F.C0;
              }
            } else if (evalLogBase.isNumericFunction(true)) {
              boolean isInf = limitExp.isInfinity();
              if (engine.evaluate(F.Greater(evalLogBase, F.C0)).isTrue()) {
                return isInf ? F.CInfinity : F.C0;
              }
              if (engine.evaluate(F.Less(evalLogBase, F.C0)).isTrue()) {
                return isInf ? F.C0 : F.CInfinity;
              }
              if (engine.evaluate(F.Equal(evalLogBase, F.C0)).isTrue()) {
                return F.C1;
              }
            } else {
              if (limitExp.isNegativeInfinity()) {
                return F.ConditionalExpression(F.CInfinity, F.Less(evalLogBase, F.C0));
              } else {
                return F.ConditionalExpression(F.CInfinity, F.Greater(evalLogBase, F.C0));
              }
            }
          }
          return result;
        }
      }
    }

    if (exponent.isFree(data.variable())) {
      final IExpr temp = evalLimitQuiet(base, data);
      if (temp.isPresent()) {
        if (temp.isZero()) {
          if (!exponent.isNumericFunction(true)) {
            // ConditionalExpression(0, exponent > 0)
            return recordCondition(F.ConditionalExpression(F.C0, F.Greater(exponent, F.C0)));
          }
        } else {
          if (temp.isFree(data.variable())) {
            // evaluated, so that callers which test the value see 0 and not 1/Infinity
            return engine.evalQuiet(F.Power(temp, exponent));
          }
        }
      }
      if (base.isTimes()) {
        IAST isFreeResult =
            base.partitionTimes(x -> x.isFree(data.variable(), true), F.C1, F.C1, S.List);
        // Only factor out a constant part when there genuinely is one (arg1 != 1) and a
        // variable-dependent part remains (arg2 != 1). If the base is entirely
        // variable-dependent, arg2 equals the whole base and recursing on
        // Power(arg2, exponent) would loop forever (issue #1420).
        if (!isFreeResult.arg1().isOne() && !isFreeResult.arg2().isOne()) {
          IExpr innerLimit = data.limit(F.Power(isFreeResult.arg2(), exponent));
          if (innerLimit.isNIL()) {
            return F.NIL; // never embed the NIL sentinel into a result AST
          }
          return F.Times(F.Power(isFreeResult.arg1(), exponent), innerLimit);
        }
      }
    }
    if (exponent.isNumericFunction(true)) {
      // Limit[a_^exp_,sym->lim] -> Limit[a,sym->lim]^exp
      // IExpr temp = F.evalQuiet(F.Limit(arg1.arg1(), rule));?
      IExpr temp = evalLimitQuiet(base, data);
      if (temp.isNumericFunction(true)) {
        if (temp.isZero()) {
          if (exponent.isPositive()) {
            // 0 ^ (positve exponent)
            return F.C0;
          }
          if (exponent.isNegative()) {
            // 0 ^ (negative exponent)
            if (exponent.isInteger()) {
              IInteger n = (IInteger) exponent;
              if (n.isEven()) {
                return F.CInfinity;
              }
              if (data.direction() == Direction.TWO_SIDED) {
                return S.Indeterminate;
              } else if (data.direction() == Direction.FROM_ABOVE
                  || data.direction() == Direction.FROM_BELOW) {
                return directedInfinityForZeroBase(base, exponent, data, engine);
              }

            } else if (exponent.isFraction() || (exponent.isNumber() && !exponent.isInteger())) {
              if (data.direction() == Direction.TWO_SIDED) {
                return S.Indeterminate;
              } else if (data.direction() == Direction.FROM_ABOVE
                  || data.direction() == Direction.FROM_BELOW) {
                return directedInfinityForZeroBase(base, exponent, data, engine);
              }
            }
          }
          return F.NIL;
        }
        return F.Power(temp, exponent);
      }
      if (temp.isNIL() || !temp.isFree(data.variable())) {
        // the base itself isn't its limit: 0 times a power of it would be 0
        return F.NIL;
      }
      if (exponent.isInteger()) {
        IInteger n = (IInteger) exponent;
        if (temp.isInfinity()) {
          if (n.isPositive()) {
            return temp;
          } else if (n.isNegative()) {
            return F.C0;
          }
          return F.NIL;
        } else if (temp.isNegativeInfinity()) {
          if (n.isPositive()) {
            if (n.isEven()) {
              return F.CInfinity;
            } else {
              return F.CNInfinity;
            }
          } else if (n.isNegative()) {
            return F.C0;
          }
          return F.NIL;
        } else if (temp.isIndeterminate() || temp.isAST(S.Limit)) {
          return F.NIL;
        }
        if (n.isPositive()) {
          return F.Power(temp, n);
        } else if (n.isNegative() && n.isEven()) {
          return F.Power(temp, n);
        }
      }
    }
    return F.NIL;
  }

  /**
   * Replace a nested divergent Gamma logarithm <code>Log(Gamma(g))</code> /
   * <code>LogGamma(g)</code> by its leading Stirling order <code>g*Log(g)</code> (a single product
   * term), for <code>g</code> a composite divergent argument - not the bare limit variable, whose
   * <code>Log(Gamma(x))</code> the normal machinery already ranks. The dropped lower-order terms
   * (<code>-g</code>, <code>(1/2)*Log(2*Pi/g)</code>, ...) are why the caller must only adopt a
   * <code>0</code> / <code>+-Infinity</code> result: the full additive expansion
   * <code>Gamma(x)*Log(Gamma(x)) - Gamma(x)</code> divided by <code>E^x</code> strands the mrv
   * machinery on an <code>oo - oo</code>, while the pure leading product resolves (thesis #50,
   * <code>Log(Gamma(Gamma(x)))/E^x -> Infinity</code>).
   */
  private static IExpr leadingLogGamma(IExpr function, ISymbol x) {
    return F.subst(function, sub -> {
      IExpr g = F.NIL;
      if (sub.isLog() && sub.first().isAST(S.Gamma, 2)) {
        g = sub.first().first();
      } else if (sub.isAST(S.LogGamma, 2)) {
        g = sub.first();
      }
      if (g.isPresent() && isNestedGammaArg(g, x)) {
        return F.Times(g, F.Log(g));
      }
      return F.NIL;
    });
  }

  /**
   * True if <code>g</code> is a legal argument for the leading-order {@link #leadingLogGamma}
   * rewrite: divergent and itself built from a Gamma-family function (e.g. <code>Gamma(x)</code>),
   * so it grows super-polynomially. A merely affine divergent argument like <code>x + 1</code> is
   * rejected: <code>LogGamma(x+1) - LogGamma(x) - Log(x) -> 0</code> depends on the very
   * lower-order terms the leading-order rewrite discards, and expanding only one side of the
   * difference would fabricate an Infinity. A Gamma-family argument is instead too large to cancel
   * against anything but an identical copy (which the rewrite reproduces identically).
   */
  private static boolean isNestedGammaArg(IExpr g, ISymbol x) {
    return !g.equals(x) && !g.isFree(x, true)
        && g.has(t -> t.isFunctionID(ID.Gamma, ID.LogGamma, ID.Factorial, ID.Pochhammer), true)
        && divergesAtInfinity(g, x);
  }

  /**
   * The non-vanishing leading part of a digamma argument <code>z</code>, for the correction tail
   * <code>1/(2z)</code> of <code>PolyGamma(0,z) ~ Log(z) - 1/(2z)</code>. Summands of
   * <code>z</code> that vanish as <code>x -> Infinity</code> are dropped, so the tail uses
   * <code>z</code>'s leading asymptotic. When <code>z</code> is itself a digamma expansion
   * (<code>psi(psi(x))</code> recurses innermost-out to <code>z = Log(x) - 1/(2x)</code>), keeping
   * the vanishing <code>-1/(2x)</code> in the <code>1/(2z)</code> denominator yields
   * <code>1/(2*(Log(x) - 1/(2x)))</code>, whose second-order cancellation through two E-levels
   * defeats the fixed-order Puiseux machinery and times out (thesis #71); the clean
   * <code>1/(2*Log(x))</code> tail resolves. Sound because <code>1/(2z) -> 0</code> is already a
   * correction and z's dropped part is negligible relative to its divergent leading term - it can
   * never change a correctly-computed limit. The principal <code>Log(z)</code> term keeps the full
   * <code>z</code> except on a psi-in-psi tower - see {@link #digammaPrincipalArg}.
   */
  static IExpr digammaTailArg(IExpr z, ISymbol x, EvalEngine engine) {
    if (!z.isPlus()) {
      return z;
    }
    IAST plus = (IAST) z;
    IASTAppendable kept = F.PlusAlloc(plus.argSize());
    for (int i = 1; i < plus.size(); i++) {
      IExpr term = plus.get(i);
      if (divergesAtInfinity(term, x) || divergesAtInfinity(term.negate(), x)
          || (term.isFree(x, true) && !term.isZero())) {
        kept.append(term);
      }
    }
    return kept.argSize() == 0 ? z : engine.evaluate(kept);
  }

  /**
   * The argument for the principal <code>Log(z)</code> term of
   * <code>PolyGamma(0,z) ~ Log(z) - 1/(2z) - 1/(12z^2)</code>. Normally the full <code>z</code>:
   * unlike in the <code>1/(2z)</code> tail, z's vanishing summands still contribute there -
   * <code>Log(x + 1/x) = Log(x) + 1/x^2 - ...</code> carries the <code>1/x^2</code> that makes
   * <code>x^2*(psi(x+1/x) - Log(x) + 1/(2x)) -> 11/12</code>.
   * <p>
   * The exception is a psi-in-psi tower, where <code>rawArg</code> was itself a
   * <code>PolyGamma</code> and the recursion already replaced it by a truncated digamma expansion
   * (<code>psi(psi(x))</code> arrives here with <code>z = Log(x) - 1/(2x) - 1/(12x^2)</code>).
   * Carrying that noise into <code>Log(z)</code> leaves a factor
   * <code>Log(x) - 1/(2x) - 1/(12x^2)</code> where a clean <code>Log(x)</code> belongs, and the mrv
   * rewrite of the surrounding <code>E^E^</code> tower never converges - the heuristic fallback
   * then burns in L'Hopital recursion until it overflows the stack
   * (<code>E^(E^psi(psi(x)))/x -> 1/Sqrt(E)</code>). Expanding around z's leading part instead
   * drops a correction of order <code>1/(x*Log(x))</code>, strictly below the
   * <code>1/(2*Log(x))</code> tail the expansion still carries, so the truncation stays consistent
   * to its own order - and the limit resolves. Only a leading part that still diverges is
   * substituted; anything else keeps the full <code>z</code>.
   */
  static IExpr digammaPrincipalArg(IExpr z, IExpr rawArg, ISymbol x, EvalEngine engine) {
    if (rawArg.isFree(t -> t.isAST(S.PolyGamma), true)) {
      return z;
    }
    IExpr lead = digammaTailArg(z, x, engine);
    return !lead.equals(z) && divergesAtInfinity(lead, x) ? lead : z;
  }

  /**
   * Substitute the near-0 series
   * <code>ExpIntegralEi(g) ~ EulerGamma + (Log(g) - Log(1/g))/2 + g + g^2/4</code>
   * for every <code>ExpIntegralEi(g)</code> whose argument <code>g -> 0</code> at the limit point.
   * Ei has a logarithmic branch point at 0, so this is not a plain Taylor series and Symja's
   * <code>Series</code>/<code>FunctionExpand</code> leave it unexpanded - yet the closed form is an
   * exact asymptotic equality there, and the truncation error <code>O(g^3) -> 0</code> preserves
   * the limit (thesis #59: <code>E^(2*Ei(-x))/x^2 -> E^(2*EulerGamma)</code> at <code>x->0</code>).
   * Only arguments with limit exactly 0 are touched; any other Ei is left intact.
   */
  /**
   * The limit variable runs along the real axis, so <code>g</code> is real there if it has no
   * imaginary unit and all its other symbols are real.
   */
  private static boolean isRealAlongTheLimit(IExpr g, ISymbol variable) {
    if (!g.isFree(y -> y == S.I || y.isComplex() || y.isComplexNumeric(), true)) {
      return false;
    }
    IAST symbols = new VariablesSet(g).getVarList();
    for (int i = 1; i < symbols.size(); i++) {
      if (!symbols.get(i).equals(variable) && !symbols.get(i).isRealResult()) {
        return false;
      }
    }
    return g.isPolynomial(F.list(variable)) || g.isRealResult()
        || g.isFree(y -> y.isPower() && !y.exponent().isInteger(), true);
  }

  private static IExpr expandEiNearZero(IExpr function, IAST rule, Direction direction,
      EvalEngine engine) {
    final LimitData data = new LimitData((ISymbol) rule.arg1(), rule.arg2(), rule, direction);
    return F.subst(function, sub -> {
      if ((sub.isAST(S.CosIntegral, 2) || sub.isAST(S.CoshIntegral, 2))
          && !sub.first().isFree(data.variable(), true)) {
        // CosIntegral(g) ~ EulerGamma + Log(g) - g^2/4, CoshIntegral(g) ~ EulerGamma + Log(g) + g^2/4;
        // their branch cut is the negative real axis, as for Log
        IExpr g = sub.first();
        try {
          if (evalLimitQuiet(g, data).isZero()) {
            return F.Plus(S.EulerGamma, F.Log(g),
                F.Times(sub.isAST(S.CosIntegral, 2) ? F.CN1D4 : F.C1D4, F.Sqr(g)));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
        return F.NIL;
      }
      if (sub.isAST(S.ExpIntegralEi, 2) && !sub.first().isFree(data.variable(), true)) {
        IExpr g = sub.first();
        try {
          if (evalLimitQuiet(g, data).isZero()) {
            // Log(Abs(g)) for a real g and (Log(g) - Log(1/g))/2 otherwise instead of Log(g):
            // Ei is real for a negative real g
            IExpr log = isRealAlongTheLimit(g, data.variable()) ? F.Log(F.Abs(g))
                : F.Times(F.C1D2, F.Subtract(F.Log(g), F.Log(F.Power(g, F.CN1))));
            return F.Plus(S.EulerGamma, log, g, F.Times(F.C1D4, F.Sqr(g)));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // leave this Ei unexpanded
        }
      }
      return F.NIL;
    });
  }

  /**
   * The limit of <code>function</code> at <code>Infinity</code> with the divergent Gamma-family
   * functions replaced by Stirling's series.
   *
   * @return {@link F#NIL} if the substitution doesn't resolve the limit
   */
  private static IExpr stirlingLimit(IExpr function, ISymbol symbol, IExpr limit, IAST rule,
      Direction direction, EvalEngine engine) {
    // The Exp(Limit(Log(...))) Stirling trick only helps when at least one Gamma-family
    // argument actually diverges - otherwise replaceLogStirling substitutes nothing and
    // the inner evalLimit recurses back to this very expression (infinite descent, e.g.
    // Limit(Gamma(1/x), x->Infinity)).
    boolean stirlingApplies = LimitGruntz.hasDivergentGammaFamily(function, symbol);

    // If the expression is primarily multiplicative, evaluate Exp(Limit(Log(expr)))
    // to completely bypass massive Gruntz exponential towers.
    if (stirlingApplies
        && (function.isTimes() || function.isPower() || function.isAST(S.Gamma, 2)
            || function.isAST(S.Factorial, 2) || function.isAST(S.Pochhammer, 3)
            || function.isAST(S.Hyperfactorial, 2))) {

      // Exp(Limit(Log(f))) reconstructs f only when f is eventually POSITIVE. For a
      // negative f the sign lives in the imaginary part of Log(f) (Log(-a) = Log(a) + I*Pi)
      // and a divergent limit swallows that I*Pi, so Limit(-Gamma(x), x->Infinity) came back
      // as +Infinity. Pull an explicit negative numeric factor out first and reapply it to
      // the result. Only a syntactically negative coefficient is handled, deliberately: an
      // asymptotic sign test here would have to call the very machinery this shortcut exists
      // to avoid, and when it cannot decide, the shortcut would be skipped entirely.
      boolean negatedForStirling = false;
      IExpr positiveFunction = function;
      if (function.isTimes() && function.first().isNumber()
          && function.first().isNegative()) {
        negatedForStirling = true;
        positiveFunction = engine.evaluate(F.Negate(function));
      }

      // Force logarithms to expand (e.g. Log(a/b) -> Log(a) - Log(b))
      IExpr logExpr = engine.evaluate(F.PowerExpand(F.Log(positiveFunction)));
      if (DEBUG) {
        System.out.println("Before replaceLogStirling: " + logExpr);
      }
      // Inject additive Stirling series
      logExpr = LimitGruntz.replaceLogStirling(logExpr, symbol, engine);

      // Expand to distribute terms like (x + 1/2)*Log(x + 1/2)
      logExpr = engine.evaluate(F.ExpandAll(logExpr));

      // Re-combine logs to stabilize the rational fractions before evaluation
      logExpr = LimitGruntz.logCombine(logExpr, true);
      if (DEBUG) {
        System.out.println("After logCombine: " + logExpr);
      }
      LimitData data = new LimitData(symbol, limit, rule, direction);
      IExpr logLimit = evalLimit(logExpr, data, engine);

      // If the logarithmic limit resolved cleanly, immediately return Exp(Result)
      if (logLimit.isPresent() && logLimit.isFree(S.Limit)) {
        IExpr magnitude = engine.evaluate(F.Exp(logLimit));
        return negatedForStirling ? engine.evaluate(F.Negate(magnitude)) : magnitude;
      }
    }

    // --- FALLBACK: STANDARD EXPONENTIAL STIRLING ---
    // Only runs if the heuristic above was additive or failed to resolve.
    IExpr stirlingFunction = hit(Strategy.STIRLING, replaceStirling(function, symbol, engine));
    if (!stirlingFunction.equals(function)) {
      // Cancel trivial Sqrt(1/x)*Sqrt(x) terms generated by Stirling
      stirlingFunction = engine.evaluate(F.Simplify(stirlingFunction));
      // Re-combine logarithms into stable rational fractions
      stirlingFunction = limit.isInfinity() || limit.isNegativeInfinity()
          ? LimitGruntz.logCombineAtInfinity(stirlingFunction, symbol, limit.isNegativeInfinity())
          : LimitGruntz.logCombine(stirlingFunction, true);
      LimitData stirlingData = new LimitData(symbol, limit, rule, direction);
      IExpr stirlingResult = evalLimit(stirlingFunction, stirlingData, engine);
      // Adopt only clean resolutions: a truncated asymptotic series can strand the
      // evaluation somewhere WORSE than the original, so an unresolved or Indeterminate
      // result must fall through to the ORIGINAL function rather than be adopted.
      // (This guard once also caught PolyGamma's reflection formula firing on the
      // re-evaluated digamma tail and producing Cot(divergent) -> a false Indeterminate
      // on psi(psi(psi(x))). That rewrite is now gated on a wholly negated argument in
      // SpecialFunctions.PolyGamma.functionExpand, so it can no longer reach here.)
      if (stirlingResult.isPresent() && stirlingResult.isFree(S.Limit)
          && stirlingResult.isIndeterminateFree()) {
        // A constant (limit-variable-free) Stirling result can be an uncollapsed additive
        // log-sum that is actually a simpler closed form - e.g.
        // LogGamma(x+1)-LogGamma(x)-Log(x) resolves to Log(1/(2*Pi))/2+Log(2*Pi)/2, which
        // is 0. Collapse a constant result to its closed form (cheap: it is x-free).
        if (stirlingResult.isFree(symbol)) {
          IExpr simplified = engine.evaluate(F.Simplify(stirlingResult));
          if (simplified.isPresent() && simplified.isIndeterminateFree()) {
            return simplified;
          }
        }
        return stirlingResult;
      }
      // otherwise continue below with the ORIGINAL function
    }
    return F.NIL;
  }

  /**
   * Substitute the asymptotic expansion
   * <code>Erfc(z) ~ E^(-z^2)/(z*Sqrt(Pi)) * (Sum((-1)^k*(2*k-1)!!/(2*z^2)^k, {k, 0, order}) +
   * remainder/z^(2*order+2))</code> for every <code>Erfc(z)</code> whose argument diverges to
   * <code>+Infinity</code> at the limit point, and the corresponding expansion of
   * <code>ExpIntegralE(n, z)</code>. Only a <code>+Infinity</code> argument qualifies - on the other
   * branch <code>Erfc</code> tends to <code>2</code> and the expansion does not hold.
   *
   * <p>
   * The symbol <code>remainder</code> stands for the dropped orders: a limit which depends on it
   * probes them (<code>x^4*(Sqrt(Pi)*x*E^(x^2)*Erfc(x) - 1 + 1/(2*x^2)) -> 3/4</code>), and the
   * caller tries again with a higher <code>order</code>.
   *
   * @return {@link F#NIL} if no <code>Erfc</code> was expanded
   */
  private static IExpr expandErfcAtInfinity(IExpr function, IAST rule, Direction direction,
      int order, ISymbol remainder, EvalEngine engine) {
    final LimitData data = new LimitData((ISymbol) rule.arg1(), rule.arg2(), rule, direction);
    return F.subst(function, sub -> {
      if (sub.isAST(S.ExpIntegralE, 3) && sub.first().isFree(data.variable(), true)
          && !sub.second().isFree(data.variable(), true)) {
        // ExpIntegralE(n, z) == E^(-z)/z*(1 - n/z + n*(n+1)/z^2 - ...) for z -> Infinity
        IExpr z = sub.second();
        IExpr n = sub.first();
        try {
          if (evalLimitQuiet(z, data).isInfinity()) {
            // Sum((-1)^k*Pochhammer(n, k)/z^k, {k, 0, order}) + remainder/z^(order+1)
            IASTAppendable sum = F.PlusAlloc(order + 2);
            for (int k = 0; k <= order; k++) {
              sum.append(F.Times(F.ZZ(k % 2 == 0 ? 1 : -1), F.Pochhammer(n, F.ZZ(k)),
                  F.Power(z, F.ZZ(-k))));
            }
            sum.append(F.Times(remainder, F.Power(z, F.ZZ(-order - 1))));
            return F.Times(F.Exp(F.Negate(z)), F.Power(z, F.CN1), sum);
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // leave it unexpanded
        }
        return F.NIL;
      }
      if (sub.isAST(S.Erfc, 2) && !sub.first().isFree(data.variable(), true)) {
        IExpr z = sub.first();
        try {
          if (evalLimitQuiet(z, data).isInfinity()) {
            // The square MUST be expanded: an unexpanded E^(-(x+1/x)^2) does not cancel against
            // the E^(x^2) of a neighbouring factor, and the surviving exponential tower grinds
            // in the mrv machinery for minutes. Expanded, -(x^2+2+1/x^2) cancels term by term.
            IExpr zSqr = engine.evaluate(F.ExpandAll(F.Sqr(z)));
            // Sum((-1)^k*(2*k-1)!!/(2*z^2)^k, {k, 0, order}) + remainder/z^(2*order+2)
            IASTAppendable sum = F.PlusAlloc(order + 2);
            java.math.BigInteger doubleFactorial = java.math.BigInteger.ONE;
            for (int k = 0; k <= order; k++) {
              if (k > 0) {
                doubleFactorial = doubleFactorial.multiply(java.math.BigInteger.valueOf(2 * k - 1));
              }
              IExpr coefficient = F.QQ(F.ZZ(k % 2 == 0 ? doubleFactorial : doubleFactorial.negate()),
                  F.ZZ(java.math.BigInteger.ONE.shiftLeft(k)));
              sum.append(F.Times(coefficient, F.Power(zSqr, F.ZZ(-k))));
            }
            sum.append(F.Times(remainder, F.Power(zSqr, F.ZZ(-order - 1))));
            return F.Times(F.Power(F.Times(z, F.Sqrt(S.Pi)), F.CN1), F.Exp(F.Negate(zSqr)), sum);
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // leave this Erfc unexpanded
        }
      }
      return F.NIL;
    });
  }

  /**
   * True if <code>term</code> contains an exponential factor <code>E^(exponent)</code> whose
   * exponent is not free of the limit variable - the tower signature whose difference grinds in the
   * mrv machinery.
   */
  private static boolean hasDivergentExpFactor(IExpr term, ISymbol x) {
    return term.has(p -> p.isPower() && p.base() == S.E && !p.exponent().isFree(x, true),
        true);
  }

  /**
   * Dominant-term rule for a sum at <code>+-Infinity</code>: if one summand <code>t_k</code>
   * strictly out-grows every other (<code>Limit(t_j / t_k) == 0</code> for all
   * <code>j != k</code>), then <code>Limit(Sum t_i) == Limit(t_k)</code>, since
   * <code>Sum t_i = t_k*(1 + Sum_{j!=k} t_j/t_k) -> t_k*(1 + 0)</code>. Ranks via RATIO limits,
   * which resolve for exponential towers, instead of the divergent difference the mrv machinery
   * grinds on: <code>E^(E^(x-E^-x)/(1-1/x)) - E^(E^x)</code> times out as a Plus, yet the dominant
   * tower alone and the ratio <code>E^(E^x)/E^(E^(...))</code> each resolve in under a second
   * (thesis #80/8.3). Returns {@link F#NIL} when no summand strictly dominates - a same-order sum
   * (genuine cancellation) is left to the normal machinery.
   */
  private static IExpr dominantTermLimit(IAST plus, IAST rule, Direction direction,
      EvalEngine engine) {
    final ISymbol symbol = (ISymbol) rule.arg1();
    final int n = plus.argSize();
    // Classify every summand up front: a clean exponential yields its exponent; a summand with NO
    // x-dependent exponential is sub-exponential (NIL exponent, poly-bounded). A "messy"
    // exponential - an E^(...) buried in a denominator or Plus, e.g. -2*E^(2u)/(1+E^u) whose true
    // order is E^u not E^(2u) - cannot be ranked by a bare exponent, so abort the whole rule rather
    // than misjudge it (thesis 8.11 regression: that term cancels 2*E^u, leaving u -> +Infinity).
    IExpr[] exps = new IExpr[n + 1];
    for (int i = 1; i <= n; i++) {
      exps[i] = divergentExpExponent(plus.get(i), symbol);
      if (exps[i].isNIL() && hasDivergentExpFactor(plus.get(i), symbol)) {
        return F.NIL;
      }
    }
    for (int k = 1; k <= n; k++) {
      IExpr pk = exps[k];
      if (pk.isNIL()) {
        continue; // only a clean exponential can strictly out-grow every other summand
      }
      boolean dominates = true;
      for (int j = 1; j <= n && dominates; j++) {
        if (j == k) {
          continue;
        }
        try {
          if (exps[j].isPresent()) {
            // both exponential: E^pk >> E^pj iff pk - pj -> +Infinity. Rank via the EXPONENT
            // difference, which resolves fast, not the ratio E^(pk-pj) whose exp-of-a-tower-
            // difference re-enters the grinding mrv rewrite (thesis #80).
            IExpr d =
                evaluateLimit(engine.evaluate(F.Subtract(pk, exps[j])), rule, direction, engine);
            dominates = d.isPresent() && d.isInfinity();
          } else {
            // exps[j] is sub-exponential (poly/log): E^pk beats it iff pk -> +Infinity
            IExpr pkLimit = evaluateLimit(pk, rule, direction, engine);
            dominates = pkLimit.isPresent() && pkLimit.isInfinity();
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          dominates = false;
        }
      }
      if (dominates) {
        return evaluateLimit(plus.get(k), rule, direction, engine);
      }
    }
    return F.NIL;
  }

  /**
   * The exponent <code>P</code> if <code>term</code> is a <em>clean</em> exponential
   * <code>coeff * E^P</code> with an <code>x</code>-dependent <code>P</code> and a coefficient free
   * of any other <code>x</code>-dependent exponential, else {@link F#NIL}. The cleanliness check is
   * essential: <code>-2*E^(2u)/(1+E^u)</code> has a bare exponent <code>2u</code> but an
   * <code>E^u</code> in its denominator drops its true order to <code>E^u</code>, so ranking it by
   * <code>2u</code> is wrong (thesis 8.11). A polynomially-bounded coefficient (<code>x^5</code>)
   * is fine - it does not change the exponential order.
   */
  private static IExpr divergentExpExponent(IExpr term, ISymbol x) {
    if (term.isPower() && term.base() == S.E && !term.exponent().isFree(x, true)) {
      return term.exponent();
    }
    if (term.isTimes()) {
      IAST times = (IAST) term;
      IExpr exponent = F.NIL;
      for (int i = 1; i < times.size(); i++) {
        IExpr f = times.get(i);
        if (f.isPower() && f.base() == S.E && !f.exponent().isFree(x, true)) {
          if (exponent.isPresent()) {
            return F.NIL; // two E^(x-dependent) factors - not a single clean exponential
          }
          exponent = f.exponent();
        } else if (hasDivergentExpFactor(f, x)) {
          return F.NIL; // an x-dependent exponential hidden in another factor (denominator, ...)
        }
      }
      return exponent;
    }
    return F.NIL;
  }

  /**
   * Asymptotically expand <code>Log(polynomial)</code> at <code>x -> Infinity</code> by factoring
   * the leading monomial:
   * <code>Log(c*x^n + rest) = n*Log(x) + Log(c) + Log(1 + rest/(c*x^n))</code>, and replace the
   * vanishing <code>Log(1 + u)</code> by its leading term <code>u = rest/(c*x^n) -> 0</code> so it
   * reads as a clean vanishing power. Symja leaves <code>Log</code> of a sum unexpanded
   * (<code>PowerExpand</code> and <code>Series</code>-at-Infinity are both no-ops) and returns
   * Indeterminate for the resulting <code>Log(x^5+x) - 5*Log(x) = Log(1+x^-4)</code> times a
   * divergent factor (a <code>0*Infinity</code>); emitting <code>x^-4</code> instead lets the
   * same-order cancellation resolve (thesis 8.14). Only used inside {@link #reduceExpOfTowerDiff},
   * where a leading-order tail is sufficient (the dropped <code>u^2/2</code> is lower order and
   * cannot change the Infinity/0 verdict). Only <code>Log</code> of a polynomial <code>Plus</code>
   * of degree &gt;= 1 is rewritten.
   */
  private static IExpr expandLogOfPolynomial(IExpr expr, ISymbol x, EvalEngine engine) {
    return F.subst(expr, sub -> {
      if (sub.isLog() && sub.first().isPlus() && sub.first().isPolynomial(x)) {
        IExpr poly = sub.first();
        try {
          IExpr degree = engine.evaluate(F.Exponent(poly, x));
          if (degree.isInteger() && degree.isPositive()) {
            IExpr lead = engine.evaluate(F.Coefficient(poly, x, degree));
            IExpr leadMonomial = F.Times(lead, F.Power(x, degree));
            // u = rest/(c*x^n) = poly/(c*x^n) - 1 -> 0; Log(1+u) ~ u
            IExpr u = engine.evaluate(F.Subtract(F.Divide(poly, leadMonomial), F.C1));
            return engine.evaluate(F.Plus(F.Times(degree, F.Log(x)), F.Log(lead), u));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
      }
      return F.NIL;
    });
  }

  /** -1 if <code>t</code> carries an explicit negative numeric sign, else +1. */
  private static int termSign(IExpr t) {
    if (t.isTimes() && ((IAST) t).arg1().isNegative()) {
      return -1;
    }
    return t.isNegative() ? -1 : 1;
  }

  /**
   * Reduce <code>E^(g)</code> where the exponent <code>g</code> is a same-order difference of two
   * super-polynomially divergent tower terms, at <code>+-Infinity</code>. The engine stores
   * <code>E^(E^p)/E^(E^q)</code> as <code>E^(E^p - E^q)</code> and <code>E^(a*Log(b))</code> as
   * <code>b^a</code>, so thesis 8.14's body is
   * <code>E^((x+x^5)^(2*Log(Log x)) - E^(10*Log(x)*Log(Log x)))</code> - a single <code>E^</code>
   * of a same-order tower difference the mrv machinery grinds on. Rank the two summands by their
   * log-magnitudes <code>l1=Log|t1|</code>, <code>l2=Log|t2|</code> (uniform across
   * <code>b^a</code> and <code>E^p</code> forms, with <code>Log</code> of a polynomial expanded);
   * when they are the same order (<code>l1-l2 -> 0</code>) linearize
   * <code>E^l1 - E^l2 ~ E^l2*(l1-l2)</code>, turning <code>E^(g)</code> into the resolvable
   * <code>E^(s1*E^l2*(l1-l2))</code>. Returns {@link F#NIL} unless the result is clean (the caller
   * adopts only then).
   */
  private static IExpr reduceExpOfTowerDiff(IExpr function, IAST rule, Direction direction,
      EvalEngine engine) {
    final ISymbol x = (ISymbol) rule.arg1();
    IAST g = (IAST) function.exponent();
    IExpr t1 = g.arg1();
    IExpr t2 = g.arg2();
    int s1 = termSign(t1);
    if (s1 == termSign(t2)) {
      return F.NIL; // a sum, not a difference: no leading cancellation to linearize
    }
    IExpr m1 = s1 < 0 ? t1.negate() : t1;
    IExpr m2 = s1 < 0 ? t2 : t2.negate();
    IExpr l1 = expandLogOfPolynomial(engine.evaluate(F.PowerExpand(F.Log(m1))), x, engine);
    IExpr l2 = expandLogOfPolynomial(engine.evaluate(F.PowerExpand(F.Log(m2))), x, engine);
    if (!divergesAtInfinity(l1, x) || !divergesAtInfinity(l2, x)) {
      return F.NIL; // not two super-polynomial towers
    }
    // Same order iff l1 - l2 -> 0. With the leading-order Log-tail (a vanishing power) this is a
    // clean power-vs-log limit, not the 0*Infinity the heuristic returns Indeterminate for.
    IExpr d = engine
        .evaluate(evaluateLimit(engine.evaluate(F.Subtract(l1, l2)), rule, direction, engine));
    if (!(d.isPresent() && d.isZero())) {
      return F.NIL; // strict dominance / non-zero gap: no vanishing leading cancellation
    }
    // g = s1*(m1 - m2) = s1*(E^l1 - E^l2) ~ s1*E^l2*(l1 - l2)
    IExpr reducedExponent = engine.evaluate(F.Times(F.ZZ(s1), F.Exp(l2), F.Subtract(l1, l2)));
    return evaluateLimit(engine.evaluate(F.Exp(reducedExponent)), rule, direction, engine);
  }

  /**
   * True if <code>expr -> +Infinity</code> as <code>x -> Infinity</code>. Stirling's approximation
   * of the Gamma family is only valid for a divergent (large positive) argument - substituting it
   * for e.g. <code>Gamma(1/7 + 1/x)</code> (argument limit 1/7) produces a wrong closed form.
   * Conservative: any evaluation failure counts as "not divergent" (less simplification, never a
   * wrong substitution).
   */
  static boolean divergesAtInfinity(IExpr expr, ISymbol x) {
    if (expr.isFree(x)) {
      return false;
    }
    if (expr.equals(x)) {
      return true; // the overwhelmingly common Gamma(x) case, without engine recursion
    }
    try {
      LimitData data = new LimitData(x, F.CInfinity, F.Rule(x, F.CInfinity), Direction.FROM_BELOW);
      IExpr lim = evalLimitQuiet(expr, data);
      return lim.isInfinity();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /**
   * <code>function</code> with the powers <code>n^(k/2)</code> of a radicand <code>n == -s*p</code>,
   * where <code>p</code> is a radicand too and <code>p</code> and the rational <code>s</code> are
   * positive next to <code>x0</code> on the side of the approach, written as
   * <code>I^k*s^(k/2)*p^(k/2)</code>: <code>Sqrt(9-x^2)/Sqrt(x^3-9*x)</code> is
   * <code>I/Sqrt(x)</code> for <code>x &gt; 3</code>.
   *
   * @return {@link F#NIL} if there are no such radicands
   */
  private static IExpr oppositeRadicands(IExpr function, ISymbol x, IExpr x0, Direction direction,
      EvalEngine engine) {
    java.util.List<IExpr> radicands = new java.util.ArrayList<IExpr>();
    // has() visits every subexpression when the predicate never holds
    function.has(e -> {
      if (e.isPower() && e.exponent().isFraction()
          && ((IFraction) e.exponent()).denominator().equals(F.C2) && !e.base().isFree(x)
          && !radicands.contains(e.base())) {
        radicands.add(e.base());
      }
      return false;
    }, false);
    if (radicands.size() < 2) {
      return F.NIL;
    }
    // the negative radicand n -> {p, s} with n == -s*p
    java.util.Map<IExpr, IExpr[]> negativeToPositive = new java.util.HashMap<IExpr, IExpr[]>();
    for (int i = 0; i < radicands.size(); i++) {
      for (int j = i + 1; j < radicands.size(); j++) {
        IExpr p = radicands.get(i);
        IExpr q = radicands.get(j);
        boolean opposite = engine.evalQuiet(F.Expand(F.Plus(p, q))).isZero();
        if (!opposite && (!engine.evalQuiet(F.subst(p, x, x0)).isZero()
            || !engine.evalQuiet(F.subst(q, x, x0)).isZero())) {
          // only two radicands which vanish together make a 0/0 of their roots
          continue;
        }
        IExpr ratio = opposite ? F.CN1 : engine.evalQuiet(F.Together(F.Divide(p, q)));
        if (!ratio.isMinusOne() && (!isRationalIn(ratio, x, engine)
            || signNextTo(ratio, x, x0, direction, engine) >= 0)) {
          continue;
        }
        int sign = signNextTo(p, x, x0, direction, engine);
        if (sign > 0) {
          // q == -(1/(-ratio))*p
          negativeToPositive.put(q,
              new IExpr[] {p, engine.evalQuiet(F.Divide(F.CN1, ratio))});
        } else if (sign < 0) {
          negativeToPositive.put(p, new IExpr[] {q, engine.evalQuiet(F.Negate(ratio))});
        }
      }
    }
    if (negativeToPositive.isEmpty()) {
      return F.NIL;
    }
    return function.replaceAll(e -> {
      if (e.isPower() && e.exponent().isFraction()
          && ((IFraction) e.exponent()).denominator().equals(F.C2)) {
        IExpr[] positive = negativeToPositive.get(e.base());
        if (positive != null) {
          IExpr k = ((IFraction) e.exponent()).numerator();
          return F.Times(F.Power(F.CI, k), F.Power(positive[1], e.exponent()),
              F.Power(positive[0], e.exponent()));
        }
      }
      return F.NIL;
    });
  }

  /**
   * <code>function</code> with each <code>Log(u)</code>, <code>ExpIntegralEi(u)</code> and
   * <code>CosIntegral(u)</code>, whose argument tends to a real <code>c &lt; 0</code> on the cut,
   * with <code>Im(u) != 0</code> next to <code>x0</code> on the side of the approach, written with
   * the reflection off the cut: <code>Log(-u) + I*Pi*s</code>,
   * <code>-ExpIntegralE(1,-u) + I*Pi*s</code> and <code>CosIntegral(-u) + I*Pi*s</code> with
   * <code>s == Sign(Im(u))</code>.
   *
   * @return {@link F#NIL} if there are no such functions
   */
  private static IExpr cutSideNextTo(IExpr function, ISymbol x, IExpr x0, Direction direction,
      EvalEngine engine) {
    if (!function.has(y -> isCutCall(y, x), true)) {
      return F.NIL;
    }
    IExpr result = function.replaceAll(e -> {
      if (!isCutCall(e, x)) {
        return F.NIL;
      }
      if (e.isAST(S.ArcTan, 3)) {
        // ArcTan(u, v) == ArcTan(v/u) + Sign(v)*Pi for u < 0
        IExpr u0 = engine.evalQuiet(F.subst(e.first(), x, x0));
        IExpr v0 = engine.evalQuiet(F.subst(e.second(), x, x0));
        if (!v0.isZero()) {
          return F.NIL;
        }
        int s = signNextTo(e.second(), x, x0, direction, engine);
        if (u0.isZero()) {
          // both tend to 0: the direction of (u, v), ArcTan(v/u) for u > 0
          int su = signNextTo(e.first(), x, x0, direction, engine);
          if (su > 0) {
            return F.ArcTan(F.Divide(e.second(), e.first()));
          }
          if (su == 0 || s == 0) {
            return F.NIL;
          }
          return F.Plus(F.ArcTan(F.Divide(e.second(), e.first())), F.Times(F.ZZ(s), S.Pi));
        }
        if (!isNegativeConstant(u0)) {
          return F.NIL;
        }
        return s == 0 ? F.NIL
            : F.Plus(F.ArcTan(F.Divide(e.second(), e.first())), F.Times(F.ZZ(s), S.Pi));
      }
      final InverseCut inverse = inverseCut(e, x, x0, engine);
      if (inverse != null) {
        final int s = signNextTo(engine.evalQuiet(F.ComplexExpand(F.Im(inverse.argument))), x, x0,
            direction, engine);
        return s == 0 ? F.NIL : inverse.offTheCut(s);
      }
      IExpr u = e.isPower() ? e.base() : e.isAST(S.PolyLog, 3) ? e.second() : e.first();
      if (e.isAST(S.Arg, 2)) {
        final IExpr arcTan = argAsArcTan(u, x, x0, direction, engine);
        if (arcTan.isPresent()) {
          return arcTan;
        }
      }
      IExpr c = engine.evalQuiet(F.subst(u, x, x0));
      if (e.isAST(S.PolyLog, 3)) {
        // Li2(u) == Pi^2/6-Log(u)*Log(1-u)-Li2(1-u) with the cut of Log(1-u) for u > 1
        final IExpr oneMinusU = F.Subtract(F.C1, u);
        final IExpr log = isNegativeConstant(engine.evalQuiet(F.Subtract(F.C1, c)))
            ? cutSideNextTo(F.Log(oneMinusU), x, x0, direction, engine)
            : F.NIL;
        return log.isNIL() ? F.NIL
            : F.Plus(F.Times(F.QQ(1, 6), F.Sqr(S.Pi)), F.Times(F.CN1, F.Log(u), log),
                F.Negate(F.PolyLog(F.C2, oneMinusU)));
      }
      if (isInverseFunction(e) || !isNegativeConstant(c)) {
        // off the cut, or the branch point
        return F.NIL;
      }
      IExpr im;
      if (u.isFree(z -> isRootOf(z, x), true)) {
        im = engine.evalQuiet(F.ComplexExpand(F.Im(u)));
        if (!im.isFree(S.Im, true) || !im.isFree(S.Re, true)) {
          return F.NIL;
        }
      } else {
        // the roots of real radicands which are negative next to x0 written with positive
        // radicands: Im(-1+x^(1/3)/(x-2)^(1/3)) is exactly 0 for x < 0, where its machine value
        // has the sign of the rounding errors
        im = F.Im(positiveRadicands(u, x, x0, direction, engine));
      }
      int s = signNextTo(im, x, x0, direction, engine);
      if (s == 0) {
        return F.NIL;
      }
      IExpr minusU = F.Negate(u);
      IExpr turn = F.Times(F.ZZ(s), S.Pi);
      if (e.isPower()) {
        // u^p == (-u)^p*E^(I*p*Sign(Im(u))*Pi)
        return F.Times(F.Power(minusU, e.exponent()), F.Exp(F.Times(F.CI, e.exponent(), turn)));
      }
      if (e.isAST(S.Arg, 2)) {
        return F.Plus(F.Arg(minusU), turn);
      }
      IExpr reflected = e.isLog() ? F.Log(minusU)
          : e.isAST(S.CosIntegral, 2) ? F.CosIntegral(minusU)
              : F.Negate(F.ExpIntegralE(F.C1, minusU));
      return F.Plus(reflected, F.Times(F.CI, turn));
    });
    return result.isPresent() && !result.equals(function) ? result : F.NIL;
  }

  /**
   * <code>function</code> with each <code>Log(a+b*x)</code> and power <code>(a+b*x)^p</code>, where
   * <code>a+b*x</code> goes to <code>-Infinity</code> parallel to the real axis with
   * <code>Im(a) != 0</code>, reflected: <code>Log(-a-b*x) + I*Pi*s</code> with
   * <code>s == Sign(Im(a))</code>, which holds for every real <code>x</code>.
   *
   * @param isPositive whether <code>x</code> goes to <code>Infinity</code>
   * @return {@link F#NIL} if there are no such functions
   */
  private static @AllowNIL IExpr offTheCutAtInfinity(IExpr function, ISymbol x,
      boolean isPositive, EvalEngine engine) {
    final IExpr result = function.replaceAll(e -> {
      final boolean isRoot = e.isPower() && !e.exponent().isInteger() && e.exponent().isFree(x);
      if (!isRoot && !e.isLog() || e.first().isFree(x)) {
        return F.NIL;
      }
      final IExpr u = e.first();
      final IExpr[] linear = u.linear(x);
      if (linear == null || !(isPositive ? linear[1].isNegativeResult()
          : linear[1].isPositiveResult())) {
        return F.NIL;
      }
      final int s = signOfIm(linear[0], engine);
      if (s == 0) {
        return F.NIL;
      }
      final IExpr minusU = F.Negate(u);
      final IExpr turn = F.Times(F.CI, F.ZZ(s), S.Pi);
      return isRoot
          ? F.Times(F.Power(minusU, e.exponent()), F.Exp(F.Times(e.exponent(), turn)))
          : F.Plus(F.Log(minusU), turn);
    });
    return result.isPresent() && !result.equals(function) ? result : F.NIL;
  }

  /** The sign of the imaginary part of <code>a</code>; <code>0</code> if it isn't known. */
  private static int signOfIm(IExpr a, EvalEngine engine) {
    if (a.isRealResult() || a.isFree(e -> e.isNumber() && !e.isReal(), true)
        && engine.getAssumptions() == null) {
      return 0;
    }
    final IExpr im = engine.evalQuiet(F.Im(a));
    if (im.isPositiveResult() || engine.evalTrue(F.Greater(im, F.C0))) {
      return 1;
    }
    return im.isNegativeResult() || engine.evalTrue(F.Less(im, F.C0)) ? -1 : 0;
  }

  /**
   * <code>Arg(u)</code> next to <code>x0</code> on the side of the approach for a polynomial
   * <code>u</code> in the real <code>x</code> with complex numbers as coefficients: with
   * <code>x-x0</code> as <code>-t</code> or <code>t</code>, the factor <code>t^p</code> of a zero is
   * positive, and the argument of the rest <code>v+I*w</code> is an arcustangent of
   * <code>w/v</code> or <code>v/w</code>, which has derivatives.
   *
   * @return {@link F#NIL} for other functions
   */
  private static @AllowNIL IExpr argAsArcTan(IExpr u, ISymbol x, IExpr x0, Direction direction,
      EvalEngine engine) {
    if (!u.isPolynomial(F.list(x)) || !x0.isRealResult()
        || !u.isFree(z -> z.isVariable() && !z.equals(x), true)) {
      return F.NIL;
    }
    final IInteger side = direction == Direction.FROM_BELOW ? F.CN1 : F.C1;
    final IExpr coefficients = engine.evalQuiet(
        F.CoefficientList(F.subst(u, x, F.Plus(x0, F.Times(side, x))), x));
    if (!coefficients.isList()) {
      return F.NIL;
    }
    final int order =
        ((IAST) coefficients).indexOf(c -> !c.isZero() && !c.isPossibleZero(false));
    if (order <= 0) {
      return F.NIL;
    }
    final IExpr t = F.Times(side, F.Subtract(x, x0));
    final IExpr[] parts = new IExpr[2];
    final IExpr[] first = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      final IASTAppendable sum = F.PlusAlloc(coefficients.argSize());
      for (int j = order; j <= coefficients.argSize(); j++) {
        final IExpr c = ((IAST) coefficients).get(j);
        final IExpr part = engine.evalQuiet(F.ComplexExpand(i == 0 ? F.Re(c) : F.Im(c)));
        if (!part.isRealResult() || !part.isFree(S.Re, true) || !part.isFree(S.Im, true)) {
          return F.NIL;
        }
        if (j == order) {
          first[i] = part;
        }
        sum.append(F.Times(part, F.Power(t, F.ZZ(j - order))));
      }
      parts[i] = engine.evalQuiet(sum);
    }
    if (first[0].isPositiveResult()) {
      return F.ArcTan(F.Divide(parts[1], parts[0]));
    }
    if (first[1].isPositiveResult() || first[1].isNegativeResult()) {
      return F.Subtract(first[1].isPositiveResult() ? F.CPiHalf : F.CNPiHalf,
          F.ArcTan(F.Divide(parts[0], parts[1])));
    }
    if (!first[0].isNegativeResult() || !first[1].isZero()) {
      return F.NIL;
    }
    if (parts[1].isZero()) {
      return S.Pi;
    }
    final int s = signNextTo(parts[1], x, x0, direction, engine);
    return s == 0 ? F.NIL
        : F.Plus(F.ArcTan(F.Divide(parts[1], parts[0])), F.Times(F.ZZ(s), S.Pi));
  }

  /**
   * <code>u</code> with each root <code>r^e</code> of a radicand <code>r</code> which is real on
   * the reals and negative next to <code>x0</code> on the side of the approach written as
   * <code>(-1)^e*(-r)^e</code>, its principal value there.
   */
  private static IExpr positiveRadicands(IExpr u, ISymbol x, IExpr x0, Direction direction,
      EvalEngine engine) {
    IExpr result = u.replaceAll(e -> {
      if (e.isPower() && e.exponent().isFraction() && !e.base().isFree(x)
          && isRealOnReals(e.base(), x)
          && signNextTo(e.base(), x, x0, direction, engine) < 0) {
        return F.Times(F.Power(F.CN1, e.exponent()), F.Power(F.Negate(e.base()), e.exponent()));
      }
      return F.NIL;
    });
    return result.isPresent() ? engine.evalQuiet(result) : u;
  }

  /**
   * A call with a branch cut along the negative real axis whose argument depends on <code>x</code>
   * and may be complex, with a complex number or a root in it: <code>Log</code>, <code>Arg</code>, <code>ExpIntegralEi</code>,
   * <code>CosIntegral</code>, <code>PolyLog(2,u)</code>, a power with a non-integer real
   * exponent, or
   * <code>ArcTan(u, v)</code>; and an inverse circular or hyperbolic function, whose cuts are on
   * the real or on the imaginary axis.
   */
  private static boolean isCutCall(IExpr e, ISymbol x) {
    if (e.isAST(S.ArcTan, 3)) {
      return !e.second().isFree(x);
    }
    IExpr u;
    if (e.isLog() || e.isAST(S.Arg, 2) || e.isAST(S.ExpIntegralEi, 2)
        || e.isAST(S.CosIntegral, 2) || isInverseFunction(e)) {
      u = e.first();
    } else if (e.isAST(S.PolyLog, 3) && e.first().isNumEqualInteger(F.C2)) {
      u = e.second();
    } else if (e.isPower() && e.exponent().isReal() && !e.exponent().isInteger()) {
      u = e.base();
    } else {
      return false;
    }
    return !u.isFree(x) && !u.isFree(z -> z.isComplex() || z == S.I || isRootOf(z, x), true);
  }

  /**
   * <code>function</code> with each <code>LogIntegral(u)</code>, whose real argument tends to
   * <code>0</code> through negative values, as
   * <code>I*Pi - LogIntegral(-u)*(1 + O(1/Log(-u)))</code>. The dropped term, of the size of
   * <code>u/Log(-u)^2</code>, times the derivative of <code>function</code> by the call has to
   * tend to <code>0</code>, or <code>function</code> has to be a multiple of
   * <code>LogIntegral(u)-I*Pi</code>, where the term is relatively small.
   *
   * @return {@link F#NIL} if there are no such calls, {@link S#Indeterminate} if the dropped term
   *         may change the value
   */
  private static @AllowNIL IExpr reflectedLogIntegrals(IExpr function, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    final IExpr x0 = data.limitValue();
    final Set<IExpr> calls = new LinkedHashSet<IExpr>();
    function.has(e -> {
      if (e.isAST(S.LogIntegral, 2) && !e.first().isFree(x) && isRealOnReals(e.first(), x)
          && engine.evalQuiet(F.subst(e.first(), x, x0)).isZero()
          && signNextTo(e.first(), x, x0, data.direction(), engine) < 0) {
        calls.add(e);
      }
      return false;
    }, true);
    if (calls.isEmpty()) {
      return F.NIL;
    }
    final IExpr iPi = F.Times(F.CI, S.Pi);
    final IExpr atLimit = F.subst(function, e -> calls.contains(e) ? iPi : F.NIL);
    final boolean isMultiple = calls.size() == 1
        && engine.evalQuiet(F.Together(atLimit)).isZero();
    IExpr result = function;
    for (IExpr call : calls) {
      final IExpr minusU = engine.evalQuiet(F.Negate(call.first()));
      final ISymbol t = F.Dummy("t");
      final IExpr slope = engine.evalQuiet(F.D(F.subst(function, call, t), t));
      if (!isMultiple || !slope.isFree(t)) {
        final IExpr dropped = engine.evalQuiet(F.Limit(
            F.Times(F.subst(slope, t, iPi), minusU, F.Power(F.Log(minusU), F.CN2)),
            F.Rule(x, x0), F.Rule(S.Direction,
                data.direction() == Direction.FROM_BELOW ? F.C1 : F.CN1)));
        if (!dropped.isZero()) {
          return S.Indeterminate;
        }
      }
      result = F.subst(result, call, F.Subtract(iPi, F.LogIntegral(minusU)));
    }
    return result;
  }

  /**
   * The limit at <code>0</code> of a function with <code>LogIntegral(c*x)</code> and
   * <code>Log(c*x)</code> by <code>x = E^(-s)</code>: <code>LogIntegral(x)*Log(x)/x</code>
   * becomes <code>s*E^s*ExpIntegralE(1, s)</code> for <code>s -&gt; Infinity</code>.
   *
   * @return {@link F#NIL} if the function has another form or the limit isn't found
   */
  private static @AllowNIL IExpr logIntegralAtZero(IExpr function, LimitData data,
      EvalEngine engine) {
    final ISymbol x = data.variable();
    if (!data.limitValue().isZero()
        || function.isFree(e -> e.isAST(S.LogIntegral, 2) && !e.isFree(x), true)
        || function.isFree(e -> e.isLog() && !e.isFree(x), true)) {
      return F.NIL;
    }
    final IExpr side = data.direction() == Direction.FROM_BELOW ? F.CN1 : F.C1;
    final ISymbol s = F.Dummy("s");
    final boolean[] isOther = {false};
    final IExpr logarithms = F.subst(function, e -> {
      if (!e.isAST(S.LogIntegral, 2) && !e.isLog() || e.isFree(x)) {
        return F.NIL;
      }
      final IExpr c = engine.evaluate(F.Divide(F.Times(side, e.first()), x));
      if (!c.isFree(x) || !c.isPositiveResult()) {
        isOther[0] = true;
        return F.NIL;
      }
      final IExpr log = F.Subtract(F.Log(c), s);
      // Ei(u) == -E1(-u) for u < 0
      return e.isLog() ? log : F.Negate(F.ExpIntegralE(F.C1, F.Negate(log)));
    });
    if (isOther[0]) {
      return F.NIL;
    }
    final IExpr limit = engine.evalQuiet(
        F.Limit(F.subst(logarithms, x, F.Times(side, F.Exp(F.Negate(s)))),
            F.Rule(s, F.CInfinity)));
    return limit.isFreeAST(S.Limit) && limit.isFree(s) && !limit.isIndeterminate() ? limit : F.NIL;
  }

  /** Whether <code>e</code> is an inverse circular or hyperbolic function of one argument. */
  private static boolean isInverseFunction(IExpr e) {
    return e.isAST1() && e.isFunctionID(ID.ArcSin, ID.ArcCos, ID.ArcTan, ID.ArcCot, ID.ArcSec,
        ID.ArcCsc, ID.ArcSinh, ID.ArcCosh, ID.ArcTanh, ID.ArcCoth, ID.ArcSech, ID.ArcCsch);
  }

  /**
   * An inverse function next to its branch cut, as <code>factor*head(argument)</code> with one of
   * the functions <code>ArcSin, ArcCos, ArcCosh, ArcTanh, ArcCoth</code>, whose cuts are on the real
   * axis.
   *
   * @param value the real value of the argument at the limit point, which is on the cut, or a
   *        number on the same part of the cut for a symbolic value
   */
  private record InverseCut(IBuiltInSymbol head, IExpr argument, IExpr factor, double value) {

    /**
     * The function on the side <code>Sign(Im(argument)) == s</code> of the cut, written with a
     * function which is analytic at the point of the cut.
     */
    IExpr offTheCut(int s) {
      final IExpr turn = F.Times(F.ZZ(s), F.CI);
      final IInteger side = value < 0.0 ? F.CN1 : F.C1;
      final IExpr result;
      switch (head.ordinal()) {
        case ID.ArcSin:
          result = F.Plus(F.Times(side, F.CPiHalf),
              F.Times(turn, F.ArcCosh(F.Times(side, argument))));
          break;
        case ID.ArcCos:
          result = F.Subtract(value < 0.0 ? S.Pi : F.C0,
              F.Times(turn, F.ArcCosh(F.Times(side, argument))));
          break;
        case ID.ArcCosh:
          result = value < -1.0 //
              ? F.Plus(F.ArcCosh(F.Negate(argument)), F.Times(turn, S.Pi))
              : F.Times(turn, F.ArcCos(argument));
          break;
        case ID.ArcTanh:
          result = F.Plus(F.ArcCoth(argument), F.Times(turn, F.CPiHalf));
          break;
        default:
          result = F.Subtract(F.ArcTanh(argument), F.Times(turn, F.CPiHalf));
          break;
      }
      return factor.isOne() ? result : F.Expand(F.Times(factor, result));
    }
  }

  /**
   * The inverse function <code>e</code> of an argument which is on the branch cut, but not at a
   * branch point, for <code>x == x0</code>.
   *
   * @return <code>null</code> if <code>e</code> isn't such a function
   */
  private static InverseCut inverseCut(IExpr e, ISymbol x, IExpr x0, EvalEngine engine) {
    if (!isInverseFunction(e)) {
      return null;
    }
    final IExpr u = e.first();
    IBuiltInSymbol head;
    IExpr argument = u;
    IExpr factor = F.C1;
    switch (((IAST) e).headID()) {
      case ID.ArcSin:
      case ID.ArcCos:
      case ID.ArcCosh:
      case ID.ArcTanh:
      case ID.ArcCoth:
        head = (IBuiltInSymbol) e.head();
        break;
      case ID.ArcCsc:
        head = S.ArcSin;
        argument = F.Power(u, F.CN1);
        break;
      case ID.ArcSec:
        head = S.ArcCos;
        argument = F.Power(u, F.CN1);
        break;
      case ID.ArcSech:
        head = S.ArcCosh;
        argument = F.Power(u, F.CN1);
        break;
      case ID.ArcSinh:
        // I*ArcSin(-I*u)
        head = S.ArcSin;
        argument = F.Times(F.CNI, u);
        factor = F.CI;
        break;
      case ID.ArcCsch:
        head = S.ArcSin;
        argument = F.Times(F.CNI, F.Power(u, F.CN1));
        factor = F.CI;
        break;
      case ID.ArcTan:
        // -I*ArcTanh(I*u)
        head = S.ArcTanh;
        argument = F.Times(F.CI, u);
        factor = F.CNI;
        break;
      default:
        // ArcCot(u) == I*ArcCoth(I*u)
        head = S.ArcCoth;
        argument = F.Times(F.CI, u);
        factor = F.CI;
        break;
    }
    argument = engine.evalQuiet(F.Expand(argument));
    final IExpr c = engine.evalQuiet(F.subst(argument, x, x0));
    if (c.isNumericFunction(true) && !c.isRealResult()) {
      return null;
    }
    // one number of the interval which the assumptions give for a symbolic point
    final double value = c.isNumericFunction(true) ? c.evalfNaN()
        : AbstractAssumptions.assumeGreaterThan(c, F.C1) ? 2.0
            : AbstractAssumptions.assumeLessThan(c, F.CN1) ? -2.0
                : AbstractAssumptions.assumeGreaterThan(c, F.CN1)
                    && AbstractAssumptions.assumeLessThan(c, F.C1) ? 0.5 : Double.NaN;
    if (Double.isNaN(value) || Math.abs(value - (head == S.ArcCosh ? 1.0 : -1.0)) < 1.0e-12
        || Math.abs(value - 1.0) < 1.0e-12) {
      // the cut of ArcCosh goes through -1
      return null;
    }
    final boolean isOnCut;
    switch (head.ordinal()) {
      case ID.ArcCosh:
        isOnCut = value < 1.0;
        break;
      case ID.ArcCoth:
        isOnCut = Math.abs(value) < 1.0;
        break;
      default:
        isOnCut = Math.abs(value) > 1.0;
        break;
    }
    return isOnCut ? new InverseCut(head, argument, factor, value) : null;
  }

  /**
   * <code>function</code> with each <code>Hypergeometric2F1(a,b,a+b,z)</code> with
   * <code>z -> 1</code> as
   *
   * <pre>
   * Gamma(a+b)/(Gamma(a)*Gamma(b))*(2*PolyGamma(0,1)-PolyGamma(0,a)-PolyGamma(0,b)-Log(1-z))
   * </pre>
   *
   * up to <code>O((1-z)*Log(1-z))</code>. The function has to be linear in it with a coefficient
   * which has a finite limit, so that the error tends to <code>0</code>.
   *
   * @return {@link F#NIL} if there is no such function
   */
  private static @AllowNIL IExpr zeroBalancedAtOne(IExpr function, ISymbol x, IExpr x0,
      EvalEngine engine) {
    IExpr result = function;
    final Set<IExpr> calls = new HashSet<IExpr>();
    function.has(e -> {
      if (e.isAST(S.Hypergeometric2F1, 5) && !e.isFree(x)) {
        calls.add(e);
      }
      return false;
    }, true);
    for (IExpr call : calls) {
      final IAST h = (IAST) call;
      final IExpr a = h.arg1();
      final IExpr b = h.arg2();
      final IExpr z = h.arg4();
      if (!a.isFree(x) || !b.isFree(x)
          || !engine.evalQuiet(F.Expand(F.Subtract(F.Plus(a, b), h.arg3()))).isZero()
          || !engine.evalQuiet(F.subst(z, x, x0)).isOne()) {
        return F.NIL;
      }
      final ISymbol t = F.Dummy("t");
      final IExpr coefficient = engine.evalQuiet(F.D(F.subst(result, call, t), t));
      final IExpr atPoint = engine.evalQuiet(F.subst(coefficient, x, x0));
      if (!coefficient.isFree(t) || !atPoint.isSpecialsFree()) {
        return F.NIL;
      }
      result = F.subst(result, call,
          F.Times(F.Gamma(F.Plus(a, b)), F.Power(F.Times(F.Gamma(a), F.Gamma(b)), F.CN1),
              F.Plus(F.Times(F.C2, F.PolyGamma(F.C0, F.C1)), F.Negate(F.PolyGamma(F.C0, a)),
                  F.Negate(F.PolyGamma(F.C0, b)), F.Negate(F.Log(F.Subtract(F.C1, z))))));
    }
    return result.equals(function) ? F.NIL : engine.evalQuiet(F.Expand(result));
  }

  /** A power with a fractional exponent whose base depends on <code>x</code>. */
  private static boolean isRootOf(IExpr z, ISymbol x) {
    return z.isPower() && z.exponent().isFraction() && !z.base().isFree(x, true);
  }

  /**
   * Whether a call of {@link #isCutCall} has its argument on the negative real axis at the finite
   * limit point, so that the two sides of the point may take the two sides of the cut.
   */
  private static boolean hasCutAtFinitePoint(IExpr function, IAST rule, EvalEngine engine) {
    if (!rule.arg1().isSymbol() || !rule.arg2().isNumericFunction()
        || rule.arg2().isDirectedInfinity()) {
      return false;
    }
    final ISymbol x = (ISymbol) rule.arg1();
    final IExpr x0 = rule.arg2();
    return function.has(e -> {
      if (e.isAST1() && (e.isAST(S.ArcCot) || e.isAST(S.ArcCoth) || e.isAST(S.Sign)
          || e.isAST(S.Arg)) && !e.first().isFree(x) && isRealOnReals(e.first(), x)) {
        // ArcCot(u) and ArcCoth(u) have a cut through u == 0, Sign(u) and Arg(u) jump there
        return engine.evalQuiet(F.subst(e.first(), x, x0)).isZero();
      }
      if (!isCutCall(e, x)) {
        return false;
      }
      if (e.isAST(S.ArcTan, 3)) {
        IExpr u0 = engine.evalQuiet(F.subst(e.first(), x, x0));
        return engine.evalQuiet(F.subst(e.second(), x, x0)).isZero()
            && (u0.isZero() || isNegativeConstant(u0));
      }
      if (isInverseFunction(e)) {
        return inverseCut(e, x, x0, engine) != null;
      }
      IExpr u = e.isPower() ? e.base() : e.first();
      if (e.isAST(S.PolyLog, 3)) {
        u = F.Subtract(F.C1, e.second());
      }
      final IExpr c = engine.evalQuiet(F.subst(u, x, x0));
      return isNegativeConstant(c) || (e.isAST(S.Arg, 2) && u.isPolynomial(F.list(x)));
    }, true);
  }

  /** Whether <code>r</code> is a quotient of two polynomials in <code>x</code>. */
  private static boolean isRationalIn(IExpr r, ISymbol x, EvalEngine engine) {
    return engine.evalQuiet(F.Numerator(r)).isPolynomial(F.list(x))
        && engine.evalQuiet(F.Denominator(r)).isPolynomial(F.list(x));
  }

  /** Whether <code>c</code> is a negative number, or negative because of the assumptions. */
  private static boolean isNegativeConstant(IExpr c) {
    if (c.isNIL()) {
      return false;
    }
    if (c.isNumericFunction()) {
      return c.isRealResult() && c.isNegativeResult();
    }
    final EvalEngine engine = EvalEngine.get();
    return engine.getAssumptions() != null && (AbstractAssumptions.assumeNegative(c)
        || AssumptionFunctions
            .refineAssumptions(F.Less(c, F.C0), engine.getAssumptions(), engine).isTrue());
  }

  /** Whether <code>function</code> has a <code>Log(u)</code> of the variable and a parameter. */
  private static boolean hasParametricLog(IExpr function, ISymbol x) {
    return function.has(e -> e.isLog() && !e.first().isFree(x)
        && e.first().isPolynomial(F.list(x))
        && e.first().has(v -> v.isVariable() && !v.equals(x), false), true);
  }

  /**
   * The limit from below of a function with <code>Log(b*x+c)</code> as the limit of
   * <code>t = x0-x</code> to <code>0</code> from above: <code>Log(b*(x-x0))</code> isn't
   * <code>Log(b)+Log(x-x0)</code> where both factors are negative, but <code>Log(-b*t)</code> is
   * <code>Log(-b)+Log(t)</code> for every <code>b</code>.
   *
   * @return {@link F#NIL} if the limit isn't found
   */
  private static @AllowNIL IExpr parametricLogFromBelow(IExpr function, ISymbol x, IExpr x0,
      EvalEngine engine) {
    final ISymbol t = F.Dummy("t");
    final IExpr shifted = F.subst(function, x, F.Subtract(x0, t));
    final IExpr expanded = shifted.replaceAll(e -> e.isAST1() && !e.first().isFree(t)
        && e.first().isPolynomial(F.list(t)) ? ((IAST) e).setAtCopy(1, F.Expand(e.first()))
            : F.NIL).orElse(shifted);
    final IExpr value = engine.evalQuiet(
        F.Limit(expanded, F.Rule(t, F.C0), F.Rule(S.Direction, F.CN1)));
    return value.isFree(S.Limit, true) && value.isFree(t, true) && value.isIndeterminateFree()
        ? value
        : F.NIL;
  }

  /**
   * The sign of the real <code>p</code> at two points next to <code>x0</code> on the side of the
   * approach, or <code>0</code> if it isn't real there or not the same at both points.
   */
  private static int signNextTo(IExpr p, ISymbol x, IExpr x0, Direction direction,
      EvalEngine engine) {
    int sign = 0;
    for (IExpr h : new IExpr[] {F.Power(F.C10, F.CN6), F.Power(F.C10, F.ZZ(-9))}) {
      IExpr point = direction == Direction.FROM_BELOW ? F.Subtract(x0, h) : F.Plus(x0, h);
      IExpr substituted = F.subst(p, x, point);
      IExpr value = engine.evalQuiet(F.N(substituted));
      if (value.isZero()) {
        // a cancellation: 1-Cos(x) at x == 10^-9 is 0 at machine precision
        value = engine.evalQuiet(F.N(substituted, F.ZZ(30)));
      }
      if (value.isZero() || !value.isReal() && value.isNumericFunction()) {
        return 0;
      }
      // the sign of a*x follows from the assumption a < 0
      final boolean isPositive = AbstractAssumptions.assumePositive(value);
      if (!isPositive && !AbstractAssumptions.assumeNegative(value)) {
        return 0;
      }
      int s = isPositive ? 1 : -1;
      if (sign != 0 && s != sign) {
        return 0;
      }
      sign = s;
    }
    return sign;
  }

  /**
   * <code>function</code> with each <code>ExpIntegralEi(u)</code> and <code>CosIntegral(u)</code>,
   * <code>u = a*x+b</code> with <code>a</code> real and <code>Im(b) != 0</code>, whose real part
   * tends to <code>-Infinity</code>, written as <code>-ExpIntegralE(1,-u) + I*Pi*Sign(Im(b))</code>
   * and <code>CosIntegral(-u) + I*Pi*Sign(Im(b))</code>.
   *
   * @param plusInfinity <code>x -> Infinity</code>, else <code>x -> -Infinity</code>
   * @return {@link F#NIL} if there is no such function
   */
  private static IExpr offCutAtInfinity(IExpr function, ISymbol x, boolean plusInfinity,
      EvalEngine engine) {
    return function.replaceAll(e -> {
      if (!(e.isAST(S.ExpIntegralEi, 2) || e.isAST(S.CosIntegral, 2)) || e.first().isFree(x)
          || !e.first().isPolynomial(F.list(x))) {
        return F.NIL;
      }
      IExpr u = engine.evaluate(F.Expand(e.first()));
      IExpr a = engine.evaluate(F.Coefficient(u, x, F.C1));
      IExpr b = engine.evaluate(F.Expand(F.Subtract(u, F.Times(a, x))));
      if (!b.isFree(x) || !a.isRealResult() || a.isZero()) {
        return F.NIL;
      }
      IExpr im = engine.evaluate(F.Im(b));
      int imSign = im.isPositiveResult() ? 1 : im.isNegativeResult() ? -1 : 0;
      int aSign = a.isPositiveResult() ? 1 : a.isNegativeResult() ? -1 : 0;
      if (imSign == 0 || aSign == 0 || (aSign > 0) == plusInfinity) {
        // real, an unknown side, or a real part which tends to +Infinity
        return F.NIL;
      }
      IExpr reflected = e.isAST(S.CosIntegral, 2) ? F.CosIntegral(F.Negate(u))
          : F.Negate(F.ExpIntegralE(F.C1, F.Negate(u)));
      return F.Plus(reflected, F.Times(F.ZZ(imSign), F.CI, S.Pi));
    });
  }

  /**
   * <code>function</code> with each <code>Hypergeometric2F1(a,b,c,z)</code>, numeric
   * <code>a, b, c</code> with a non integer <code>a-b</code>, whose argument <code>z</code> tends
   * to <code>-Infinity</code>, written with the connection formula
   *
   * <pre>
   * Gamma(c)*Gamma(b-a)/(Gamma(b)*Gamma(c-a))*(-z)^(-a)*Hypergeometric2F1(a,a-c+1,a-b+1,1/z)
   *   + Gamma(c)*Gamma(a-b)/(Gamma(a)*Gamma(c-b))*(-z)^(-b)*Hypergeometric2F1(b,b-c+1,b-a+1,1/z)
   * </pre>
   *
   * @return {@link F#NIL} if there is no such function
   */
  private static IExpr hypergeometric2F1AtInfinity(IExpr function, IAST rule, EvalEngine engine) {
    final IExpr x = rule.arg1();
    return function.replaceAll(e -> {
      if (!e.isAST(S.Hypergeometric2F1, 5) || e.isFree(x)) {
        return F.NIL;
      }
      IAST h = (IAST) e;
      IExpr a = h.arg1();
      IExpr b = h.arg2();
      IExpr c = h.arg3();
      IExpr z = h.arg4();
      if (!a.isRational() || !b.isRational() || !c.isRational() || !a.isFree(x)
          || z.isFree(x)) {
        return F.NIL;
      }
      IExpr difference = engine.evaluate(F.Subtract(a, b));
      if (difference.isInteger() || engine.evaluate(F.Subtract(c, a)).isInteger()
          && !engine.evaluate(F.Subtract(c, a)).isPositive()
          || engine.evaluate(F.Subtract(c, b)).isInteger()
              && !engine.evaluate(F.Subtract(c, b)).isPositive()
          || a.isZero() || b.isZero()) {
        return F.NIL;
      }
      IExpr zLimit = engine.evalQuiet(F.Limit(z, rule));
      if (!zLimit.isNegativeInfinity()) {
        return F.NIL;
      }
      IExpr minusZ = F.Negate(z);
      IExpr inverse = F.Power(z, F.CN1);
      IExpr first = F.Times(F.Gamma(c), F.Gamma(F.Subtract(b, a)),
          F.Power(F.Times(F.Gamma(b), F.Gamma(F.Subtract(c, a))), F.CN1),
          F.Power(minusZ, F.Negate(a)),
          F.Hypergeometric2F1(a, F.Plus(a, F.Negate(c), F.C1), F.Plus(a, F.Negate(b), F.C1),
              inverse));
      IExpr second = F.Times(F.Gamma(c), F.Gamma(F.Subtract(a, b)),
          F.Power(F.Times(F.Gamma(a), F.Gamma(F.Subtract(c, b))), F.CN1),
          F.Power(minusZ, F.Negate(b)),
          F.Hypergeometric2F1(b, F.Plus(b, F.Negate(c), F.C1), F.Plus(b, F.Negate(a), F.C1),
              inverse));
      return F.Plus(first, second);
    });
  }

  /**
   * <code>function</code> with the factors <code>HypergeometricPFQ({a1,...}, {b1,...}, z)</code>,
   * <code>z -&gt; -Infinity</code>, replaced by their leading term. With <code>a</code> the
   * smallest of the upper parameters it is
   *
   * <pre>
   * Product(Gamma(bj))*Product(Gamma(ai-a))/(Product(Gamma(ai))*Product(Gamma(bj-a)))*(-z)^(-a)
   * </pre>
   *
   * where the products over the upper parameters leave out <code>a</code>. For <code>p == q</code>
   * the remaining part is exponentially small; for <code>p == q-1</code> it oscillates with
   * <code>(-z)^((Sum(ai)-Sum(bj)+1/2)/2)</code>, which must be the smaller one. If one of the upper
   * parameters is <code>-m</code>, it is the term with <code>z^m</code> of the polynomial.
   *
   * @return {@link F#NIL} if there is no such factor
   */
  private static @AllowNIL IExpr hypergeometricPFQAtInfinity(IExpr function, IAST rule,
      EvalEngine engine) {
    final IExpr x = rule.arg1();
    final IAST factors = function.isTimes() ? (IAST) function : F.Times(function);
    IASTAppendable result = F.TimesAlloc(factors.argSize());
    boolean changed = false;
    for (IExpr factor : factors) {
      IExpr base = factor.isPower() && factor.exponent().isFree(x) ? factor.base() : factor;
      if (!base.isAST(S.HypergeometricPFQ, 4)) {
        if (!factor.isFree(S.HypergeometricPFQ, true)) {
          // in a sum the leading terms can cancel out
          return F.NIL;
        }
        result.append(factor);
        continue;
      }
      IExpr leading = leadingTermOfPFQ((IAST) base, x, rule, engine);
      if (leading.isNIL()) {
        return F.NIL;
      }
      changed = true;
      result.append(base == factor ? leading : F.Power(leading, factor.exponent()));
    }
    return changed ? engine.evaluate(result) : F.NIL;
  }

  private static @AllowNIL IExpr leadingTermOfPFQ(IAST pfq, IExpr x, IAST rule,
      EvalEngine engine) {
    final IExpr z = pfq.arg3();
    if (!pfq.arg1().isList() || !pfq.arg2().isList() || z.isFree(x)) {
      return F.NIL;
    }
    final IAST upper = (IAST) pfq.arg1();
    final IAST lower = (IAST) pfq.arg2();
    final int p = upper.argSize();
    final int q = lower.argSize();
    if (p == 0 || (p != q && p != q - 1) || !upper.forAll(IExpr::isRational)
        || !lower.forAll(IExpr::isRational)) {
      return F.NIL;
    }
    if (lower.exists(bj -> bj.isInteger() && !bj.isPositive())) {
      return F.NIL;
    }
    // with an upper parameter -m the series is a polynomial of degree m
    IInteger degree = null;
    for (IExpr ai : upper) {
      if (ai.isInteger() && !ai.isPositive()
          && (degree == null || ((IInteger) ai).negate().isLT(degree))) {
        degree = ((IInteger) ai).negate();
      }
    }
    if (degree != null) {
      final IInteger m = degree;
      return F.Times(upper.apply(S.Times).map(ai -> F.Pochhammer(ai, m)),
          F.Power(lower.apply(S.Times).map(bj -> F.Pochhammer(bj, m)), F.CN1),
          F.Power(F.Factorial(m), F.CN1), F.Power(F.Expand(z), m));
    }
    int minimum = 1;
    IRational sum = F.C1D2;
    for (int i = 1; i <= p; i++) {
      final IRational ai = (IRational) upper.get(i);
      sum = sum.add(ai);
      if (ai.isLT((IRational) upper.get(minimum))) {
        minimum = i;
      }
    }
    for (IExpr bj : lower) {
      sum = sum.subtract((IRational) bj);
    }
    final IRational a = (IRational) upper.get(minimum);
    IASTAppendable numerator = F.TimesAlloc(p + q);
    IASTAppendable denominator = F.TimesAlloc(p + q);
    for (int i = 1; i <= p; i++) {
      if (i != minimum) {
        IRational difference = ((IRational) upper.get(i)).subtract(a);
        if (difference.isZero()) {
          // the leading term has a logarithm
          return F.NIL;
        }
        numerator.append(F.Gamma(difference));
        denominator.append(F.Gamma(upper.get(i)));
      }
    }
    for (IExpr bj : lower) {
      IRational difference = ((IRational) bj).subtract(a);
      if (difference.isInteger() && !difference.isPositive()) {
        // the coefficient is 0
        return F.NIL;
      }
      numerator.append(F.Gamma(bj));
      denominator.append(F.Gamma(difference));
    }
    if (p == q - 1 && !sum.multiply(F.C1D2).isLT(a.negate())) {
      return F.NIL;
    }
    if (!engine.evalQuiet(F.Limit(z, rule)).isNegativeInfinity()) {
      return F.NIL;
    }
    return F.Times(numerator, F.Power(denominator, F.CN1),
        F.Power(F.Expand(F.Negate(z)), F.Negate(a)));
  }

  /** The largest integer difference of two Gamma arguments which is written as a polynomial. */
  private static final int MAX_GAMMA_SHIFT = 64;

  /**
   * <code>function</code> with each <code>Gamma(x+c)</code>, <code>c</code> rational, written as
   * <code>Gamma(x+c0)*(x+c0)*(x+c0+1)*...*(x+c-1)</code>, <code>c0</code> the smallest shift which
   * differs from <code>c</code> by an integer: the Gammas of one class cancel in the evaluation of
   * a product, or in <code>Together</code> of a sum. In the same way
   * <code>Hyperfactorial(x+c) == Hyperfactorial(x+c0)*(x+c0+1)^(x+c0+1)*...*(x+c)^(x+c)</code>.
   *
   * @return {@link F#NIL} if there are no two such functions
   */
  @AllowNIL
  static IExpr alignIntegerShiftedGammas(IExpr function, ISymbol x, EvalEngine engine) {
    // the key is the function of the fractional part of the shift
    java.util.Map<IExpr, IRational> smallest = new java.util.HashMap<>();
    java.util.Map<IExpr, java.util.Set<IRational>> shifts = new java.util.HashMap<>();
    java.util.List<IExpr> gammas = new java.util.ArrayList<>();
    function.has(e -> {
      if (e.isAST(S.Gamma, 2) || e.isAST(S.Hyperfactorial, 2)) {
        gammas.add(e);
      }
      return false;
    }, true);
    for (IExpr g : gammas) {
      IExpr c = engine.evaluate(F.Subtract(g.first(), x));
      if (!c.isRational()) {
        continue;
      }
      IRational shift = (IRational) c;
      IExpr key = F.unaryAST1(g.head(), shift.subtract(shift.floor()));
      IRational min = smallest.get(key);
      if (min == null || shift.isLT(min)) {
        smallest.put(key, shift);
      }
      shifts.computeIfAbsent(key, k -> new java.util.HashSet<>()).add(shift);
    }
    if (shifts.values().stream().noneMatch(s -> s.size() > 1)) {
      return F.NIL;
    }
    IExpr replaced = F.subst(function, e -> {
      if (!e.isAST(S.Gamma, 2) && !e.isAST(S.Hyperfactorial, 2)) {
        return F.NIL;
      }
      IExpr c = engine.evaluate(F.Subtract(e.first(), x));
      if (!c.isRational()) {
        return F.NIL;
      }
      IExpr key = F.unaryAST1(e.head(), ((IRational) c).subtract(((IRational) c).floor()));
      IRational c0 = smallest.get(key);
      if (c0 == null || shifts.get(key).size() < 2) {
        return F.NIL;
      }
      int difference = engine.evaluate(F.Subtract(c, c0)).toIntDefault();
      if (difference <= 0 || difference > MAX_GAMMA_SHIFT) {
        return F.NIL;
      }
      final boolean gamma = e.isAST(S.Gamma, 2);
      IASTAppendable product = F.TimesAlloc(difference + 1);
      product.append(F.unaryAST1(e.head(), F.Plus(x, c0)));
      for (int j = 0; j < difference; j++) {
        final IExpr factor = engine.evaluate(F.Plus(x, c0, F.ZZ(gamma ? j : j + 1)));
        product.append(gamma ? factor : F.Power(factor, factor));
      }
      return product;
    });
    IExpr evaluated = engine.evaluate(replaced);
    if (!evaluated.has(e -> e.isPlus() && e.has(g -> g.isAST(S.Gamma, 2), true), true)) {
      // a product of Gammas cancels in the evaluation; Together would expand the factors of
      // Gamma(x)^2*(x+1) into a sum of the Gammas whose Stirling forms don't cancel
      return evaluated;
    }
    return engine.evaluate(F.Together(evaluated));
  }

  /**
   * Replaces each {@code f(base + shift)} subexpression - for {@code f} in
   * {@code {Gamma, ExpIntegralEi}} - whose base diverges and whose shift tends to 0 with its
   * order-2 Taylor series in the shift. A difference {@code f(base + shift) - f(base)} is otherwise
   * an unresolved {@code oo - oo}; the expansion surfaces the leading {@code f'(base)*shift} term
   * so the mrv machinery can rank it (thesis Gamma set #70/#75/#76/#77; ExpIntegralEi #64 with
   * {@code Ei'(x) = E^x/x}). Order 2 also captures the second-order tail #75/#76 need. Only fires
   * when the shift genuinely vanishes, so it never touches an ordinary {@code f(x)} or a
   * diverging-argument call.
   */
  private static IExpr expandGammaShifts(IExpr function, IAST rule, Direction direction,
      EvalEngine engine) {
    ISymbol symbol = (ISymbol) rule.arg1();
    IExpr limit = rule.arg2();
    final LimitData data = new LimitData(symbol, limit, rule, direction);
    IExpr expanded = F.subst(function, sub -> {
      if (!(sub.isAST(S.Gamma, 2) || sub.isAST(S.ExpIntegralEi, 2)) || !sub.first().isPlus()) {
        return F.NIL;
      }
      IAST arg = (IAST) sub.first();
      IASTAppendable baseParts = F.PlusAlloc(arg.size());
      IASTAppendable shiftParts = F.PlusAlloc(arg.size());
      for (int i = 1; i < arg.size(); i++) {
        IExpr term = arg.get(i);
        IExpr tLim = evalLimitQuiet(term, data);
        if (tLim.isPresent() && tLim.isZero()) {
          shiftParts.append(term);
        } else {
          baseParts.append(term);
        }
      }
      if (shiftParts.isEmpty() || baseParts.isEmpty()) {
        return F.NIL; // no vanishing shift, or nothing left as base
      }
      IExpr base = baseParts.oneIdentity0();
      IExpr shift = shiftParts.oneIdentity0();
      // the base must diverge - the Taylor around an analytic point is only valid there
      IExpr baseLim = evalLimitQuiet(base, data);
      if (!(baseLim.isInfinity() || baseLim.isNegativeInfinity())) {
        return F.NIL;
      }
      // order-2 Taylor of f(base + d) in d, then substitute d -> shift
      ISymbol d = F.Dummy("gd");
      IExpr series = engine.evalQuiet(
          F.Normal(F.Series(F.unaryAST1(sub.head(), F.Plus(base, d)), F.List(d, F.C0, F.C2))));
      if (series.isPresent() && series.isFree(S.Series) && series.isFree(S.O)
          && series.isIndeterminateFree() && !series.equals(sub)) {
        return engine.evaluate(F.subst(series, d, shift));
      }
      return F.NIL;
    });
    return expanded.isPresent() ? expanded : function;
  }

  private static final ThreadLocal<Integer> INCOMPLETE_GAMMA_DEPTH =
      ThreadLocal.withInitial(() -> 0);

  /**
   * The limit of a sum of terms <code>rest*Gamma(a,g)</code>, <code>a</code> free of the variable:
   * <ul>
   * <li><code>g -> 0</code>: <code>Gamma(a,g) == Gamma(a)-g^a/a+O(g^(a+1))</code>, for an
   * <code>a</code> which is no integer <code>&lt;= 0</code>;
   * <li><code>g -> Infinity</code>: <code>Gamma(a,g) ~ g^(a-1)*E^(-g)</code>;
   * <li><code>g == c*m</code> with a number <code>c</code>, <code>Re(c) >= 0</code>, and a real
   * <code>m -> Infinity</code>: <code>Abs(Gamma(a,g)) ~ Abs(c*m)^(Re(a)-1)*E^(-Re(c)*m)</code>, so
   * the term vanishes if <code>rest*m^(a-1)</code> does. That is the case of
   * <code>Gamma(1/3,I*x^3)</code>, which is bounded by <code>x^(-2)</code>, but oscillates.
   * </ul>
   *
   * @return {@link F#NIL} if a term is of no such form
   */
  private static IExpr incompleteGammaLimit(IExpr function, IAST rule, Direction direction,
      EvalEngine engine) {
    final ISymbol x = (ISymbol) rule.arg1();
    final LimitData data = new LimitData(x, rule.arg2(), rule, direction);
    IAST terms = function.isPlus() ? (IAST) function : F.Plus(function);
    IASTAppendable sum = F.PlusAlloc(terms.argSize());
    // the terms -rest*g^a/a of the expansions at g == 0: they may be infinite one by one, and
    // cancel in the sum - the two conjugate terms of the antiderivative of x^p*Sin(x^2)
    IASTAppendable powerTerms = F.PlusAlloc(terms.argSize());
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      if (!hasIncompleteGamma(term, x)) {
        IExpr value = evalLimitQuiet(term, data);
        if (!isCleanLimit(value)) {
          return F.NIL;
        }
        sum.append(value);
        continue;
      }
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IAST gamma = F.NIL;
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      for (int j = 1; j <= factors.argSize(); j++) {
        IExpr factor = factors.get(j);
        if (gamma.isNIL() && factor.isAST(S.Gamma, 3) && factor.first().isFree(x)
            && !factor.second().isFree(x)) {
          gamma = (IAST) factor;
        } else if (!hasIncompleteGamma(factor, x)) {
          rest.append(factor);
        } else {
          return F.NIL;
        }
      }
      if (gamma.isNIL()) {
        return F.NIL;
      }
      IExpr value = incompleteGammaTermLimit(rest.oneIdentity1(), gamma.arg1(), gamma.arg2(), data,
          powerTerms, engine);
      if (!isCleanLimit(value)) {
        return F.NIL;
      }
      sum.append(value);
    }
    if (powerTerms.argSize() > 0) {
      IExpr powers = engine.evaluate(F.Simplify(powerTerms));
      IExpr value = powers.isFree(x) ? powers : evalLimitQuiet(powers, data);
      if (!isCleanLimit(value)) {
        return F.NIL;
      }
      sum.append(value);
    }
    IExpr result = engine.evaluate(sum);
    if (!result.isFree(t -> t.isPower() && t.base().isNumber() && !t.base().isReal(), true)) {
      // I^(1/3) and (-I)^(1/3) in the limits at both ends: in real and imaginary part they cancel
      result = engine.evaluate(F.ComplexExpand(result));
      if (!result.isNumericFunction(true)) {
        // Cos(-t)-Cos(t) of a symbolic exponent
        final IExpr expanded = result;
        IExpr simplified = org.matheclipse.core.integrate.IntegrateTimeBudget
            .runWithin(() -> engine.evaluate(F.Simplify(expanded)), 2000L);
        if (simplified.isPresent() && simplified.isFree(S.Simplify)) {
          result = simplified;
        }
      }
    }
    return result;
  }

  /** Whether the expression has a <code>Gamma(a,g)</code> whose <code>g</code> depends on x. */
  private static boolean hasIncompleteGamma(IExpr expr, IExpr x) {
    return !expr.isFree(g -> g.isAST(S.Gamma, 3) && !g.second().isFree(x), true);
  }

  private static boolean isCleanLimit(IExpr value) {
    return value.isPresent() && value.isFree(S.Limit) && value.isSpecialsFree();
  }

  private static IExpr incompleteGammaTermLimit(IExpr rest, IExpr a, IExpr g, LimitData data,
      IASTAppendable powerTerms, EvalEngine engine) {
    IExpr gLimit = evalLimitQuiet(g, data);
    if (gLimit.isNIL()) {
      return F.NIL;
    }
    if (gLimit.isZero()) {
      if (a.isInteger() && !a.isPositive()) {
        return F.NIL;
      }
      // rest*(Gamma(a)-g^a/a+g^(a+1)/(a+1)-...): the third term has to vanish
      IExpr next = evalLimitQuiet(F.Times(rest, F.Power(g, F.Plus(a, F.C1))), data);
      if (next.isNIL() || !next.isZero()) {
        return F.NIL;
      }
      powerTerms.append(F.Times(F.CN1, rest, F.Power(g, a), F.Power(a, F.CN1)));
      IExpr first = evalLimitQuiet(rest, data);
      if (!isCleanLimit(first)) {
        return F.NIL;
      }
      return engine.evaluate(F.Times(F.Gamma(a), first));
    }
    if (gLimit.isInfinity()) {
      // g^(a-1)*E^(-g)
      return evalLimitQuiet(F.Times(rest, F.Power(g, F.Subtract(a, F.C1)), F.Exp(F.Negate(g))),
          data);
    }
    if (gLimit.isDirectedInfinity() && gLimit.argSize() == 1 && gLimit.first().isNumber()) {
      IExpr c = gLimit.first();
      IExpr reC = c.re();
      if (reC.isNegative()) {
        return F.NIL;
      }
      IExpr m = engine.evaluate(F.Divide(g, c));
      if (!m.isFree(t -> t.isNumber() && !t.isReal(), true)
          || !evalLimitQuiet(m, data).isInfinity()) {
        return F.NIL;
      }
      IExpr bound = F.Times(rest, F.Power(m, F.Subtract(a, F.C1)));
      if (!reC.isZero()) {
        bound = F.Times(bound, F.Exp(F.Times(F.CN1, reC, m)));
      }
      IExpr boundLimit = evalLimitQuiet(bound, data);
      if (boundLimit.isPresent() && boundLimit.isZero()) {
        return F.C0;
      }
    }
    return F.NIL;
  }

  static IExpr replaceStirling(IExpr expr, ISymbol x, EvalEngine engine) {
    if (expr.isFree(x)) {
      return expr;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      switch (ast.validHeadID()) {
        case ID.Factorial: {
          if (!ast.isAST1()) {
            break;
          }
          // x! -> Gamma(x+1)
          IExpr arg = replaceStirling(ast.arg1(), x, engine);
          return replaceStirling(engine.evaluate(F.Gamma(F.Plus(arg, F.C1))), x, engine);
        }
        case ID.Pochhammer: {
          if (!ast.isAST2()) {
            break;
          }
          // Pochhammer(a, b) -> Gamma(a+b)/Gamma(a)
          IExpr a = replaceStirling(ast.arg1(), x, engine);
          IExpr b = replaceStirling(ast.arg2(), x, engine);
          return replaceStirling(engine.evaluate(F.Divide(F.Gamma(F.Plus(a, b)), F.Gamma(a))), x,
              engine);
        }
        case ID.Gamma: {
          if (!ast.isAST1()) {
            // The incomplete Gamma(a,z) is another function. Read as Gamma(a), its limit for
            // z->Infinity was Gamma(a) instead of 0, and every integral over an infinite range
            // with an incomplete Gamma function as antiderivative had the wrong sign:
            // Integrate(Sin(x^3),{x,0,Infinity}) was -Gamma(1/3)/6.
            break;
          }
          // Stirling's Approximation maps Gamma growth strictly to Exp and Log
          // Gamma(z) ~ Sqrt(2*Pi/z) * Exp(z*Log(z) - z + 1/(12*z))
          IExpr arg = replaceStirling(ast.arg1(), x, engine);
          if (!divergesAtInfinity(arg, x)) {
            return F.Gamma(arg); // Stirling invalid for a non-divergent argument
          }
          return LimitGruntz.stirlingGamma(arg, engine);
        }
        case ID.Hyperfactorial: {
          if (!ast.isAST1()) {
            break;
          }
          IExpr arg = replaceStirling(ast.arg1(), x, engine);
          return divergesAtInfinity(arg, x)
              ? LimitGruntz.stirlingHyperfactorial(arg, engine)
              : F.Hyperfactorial(arg);
        }
        case ID.LogGamma: {
          if (!ast.isAST1()) {
            break;
          }
          // LogGamma(z) ~ z*Log(z) - z + (1/2)*Log(2*Pi/z) + 1/(12*z)
          IExpr arg = replaceStirling(ast.arg1(), x, engine);
          if (!divergesAtInfinity(arg, x)) {
            return F.LogGamma(arg); // Stirling invalid for a non-divergent argument
          }
          return LimitGruntz.stirlingLogGamma(arg, engine);
        }
        case ID.PolyGamma: {
          // Digamma: PolyGamma(0, z) ~ Log(z) - 1/(2z) - 1/(12z^2) for a divergent argument free
          // of nested PolyGamma (the arg was already recursed, so psi(psi(x)) arrives here
          // with the inner level expanded; Log-bearing args are fine - see mrv PolyGamma).
          // The second-order term is what a limit probing the 1/z^2 order needs: without it
          // n^2*(psi(n+1) - Log(n) - 1/(2n)) collapses to a false 0 instead of -1/12.
          if (ast.argSize() == 2 && ast.arg1().isZero()) {
            IExpr arg = replaceStirling(ast.arg2(), x, engine);
            if (!divergesAtInfinity(arg, x) || !arg.isFree(t -> t.isAST(S.PolyGamma), true)) {
              return F.PolyGamma(F.C0, arg);
            }
            IExpr tail = digammaTailArg(arg, x, engine);
            return LimitGruntz.digammaAsymptotic(digammaPrincipalArg(arg, ast.arg2(), x, engine),
                tail, true, engine);
          }
          break;
        }
        default:
          break;
      }
      IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (int i = 1; i <= ast.argSize(); i++) {
        result.append(replaceStirling(ast.get(i), x, engine));
      }
      return engine.evaluate(result);
    }
    return expr;
  }

  /**
   * Write <code>Abs(c*u)</code> with a factor <code>c</code> free of the limit variable as
   * <code>Abs(c)*Abs(u)</code>, which holds for complex factors too. The sign of <code>u</code> at
   * the limit point may then be decided where the one of <code>c*u</code> is not.
   *
   * @return {@link F#NIL} if no <code>Abs</code> has such a factor
   */
  private static @AllowNIL IExpr splitConstantAbsFactors(IExpr expr, IExpr variable,
      EvalEngine engine) {
    IExpr split = F.subst(expr, y -> {
      if (!y.isAST(S.Abs, 2) || !y.first().isTimes() || y.first().isFree(variable, true)) {
        return F.NIL;
      }
      IAST times = (IAST) y.first();
      IAST[] parts = times.filter(t -> t.isFree(variable, true));
      if (parts[0].argSize() == 0) {
        return F.NIL;
      }
      return F.Times(F.Abs(parts[0].oneIdentity1()), F.Abs(parts[1].oneIdentity1()));
    });
    if (split.equals(expr)) {
      return F.NIL;
    }
    return engine.evaluate(split);
  }

  /**
   * Replace Abs(variable) with the variable or its negation based on the approach direction.
   * 
   * @param expr the expression
   * @param variable the limit variable
   * @param direction -1 for from-right (positive side), 1 for from-left (negative side)
   * @param limitValue the value being approached
   * @return the rewritten expression
   */
  private static IExpr rewriteAbsForDirection(IExpr expr, IExpr variable, Direction direction,
      IExpr limitValue, EvalEngine engine) {
    if (!variable.isSymbol()) {
      return F.NIL;
    }
    IExpr split = splitConstantAbsFactors(expr, variable, engine);
    if (split.isPresent()) {
      IExpr rewritten = rewriteAbsForDirection(split, variable, direction, limitValue, engine);
      return rewritten.orElse(split);
    }
    if (direction == Direction.TWO_SIDED) {
      // A two sided limit has to keep the kink: it is exactly the disagreement of the two sides
      // which makes Abs(x)/x Indeterminate rather than 1.
      //
      // RealAbs cannot keep it on its own. It carries the derivative rule x/RealAbs(x), so the
      // Taylor expansion of RealAbs(x) starts with x and RealAbs(x)/x comes out as 1, while
      // Abs'(0) stays unevaluated and Abs answers honestly. The two functions agree on the reals,
      // which is where a limit with a Direction lives, so normalize to the honest one.
      IExpr asAbs = F.subst(expr, y -> {
        if (y.isAST(S.RealAbs, 2) && !y.first().isFree(variable, true)) {
          return F.Abs(y.first());
        }
        return F.NIL;
      });
      return asAbs.equals(expr) ? F.NIL : asAbs;
    }
    if (limitValue.isZero()) {
      // the plain Abs(x) at zero, without asking signViaApproach
      IExpr shortcut = F.subst(expr,
          x -> (x.isAST(S.RealAbs, 2) || x.isAST(S.Abs, 2)) && x.first().equals(variable),
          direction == Direction.FROM_ABOVE ? variable : variable.negate());
      // and its derivative Sign(x)
      shortcut = F.subst(shortcut, x -> x.isAST(S.Sign, 2) && x.first().equals(variable),
          direction == Direction.FROM_ABOVE ? F.C1 : F.CN1);
      if (!shortcut.equals(expr)) {
        return shortcut;
      }
    }
    // The general rewrite decides the sign of the argument with signViaApproach, which probes
    // limitValue -/+ 1/w and ranks growth. That is only meaningful at a concrete real point: at a
    // symbolic one the constant term cannot be ranked and the sign of the vanishing 1/w term is
    // reported instead, which turned Integrate(RealSign(x),{x,a,b}) into a-b.
    if (!limitValue.isRealResult() || !limitValue.isNumericFunction()) {
      return F.NIL;
    }
    ISymbol x = (ISymbol) variable;
    IExpr rewritten = F.subst(expr, y -> {
      final boolean isSign = y.isAST(S.Sign, 2);
      if (!y.isAST(S.Abs, 2) && !y.isAST(S.RealAbs, 2) && !isSign) {
        return F.NIL;
      }
      IExpr argument = y.first();
      if (argument.isFree(x, true)) {
        // a constant Abs() is not in the way of the limit
        return F.NIL;
      }
      int sign = signViaApproach(argument, x, limitValue, direction, engine);
      if (sign > 0) {
        return isSign ? F.C1 : argument;
      }
      if (sign < 0) {
        return isSign ? F.CN1 : argument.negate();
      }
      return F.NIL;
    });
    return rewritten.equals(expr) ? F.NIL : rewritten;
  }

  /**
   * Write each real root <code>Surd(u, n)</code> of a radicand <code>u</code> in the limit variable
   * as the radical it equals on the side of the approach: <code>u^(1/n)</code> where
   * <code>u</code> is positive, <code>-(-u)^(1/n)</code> where it is negative and <code>n</code> is
   * odd. The series of the radical is known, the one of <code>Surd</code> at a zero of its radicand
   * isn't. A two sided limit rewrites only a root whose radicand is not zero at the limit point.
   *
   * @return {@link F#NIL} if no root is rewritten
   */
  private static @AllowNIL IExpr rewriteSurdForDirection(IExpr expr, IExpr variable, Direction direction,
      IExpr limitValue, EvalEngine engine) {
    if (!variable.isSymbol() || !limitValue.isRealResult() || !limitValue.isNumericFunction()) {
      return F.NIL;
    }
    final ISymbol x = (ISymbol) variable;
    IExpr rewritten = F.subst(expr, y -> {
      if (!y.isAST(S.Surd, 3) || y.first().isFree(x, true) || !y.second().isInteger()) {
        return F.NIL;
      }
      final IExpr radicand = y.first();
      final int n = y.second().toIntDefault();
      if (n < 2) {
        return F.NIL;
      }
      int sign;
      if (direction == Direction.TWO_SIDED) {
        IExpr value = engine.evalQuiet(F.N(F.subst(radicand, x, limitValue)));
        if (!value.isReal() || value.isZero()) {
          return F.NIL;
        }
        sign = value.isNegative() ? -1 : 1;
      } else {
        sign = signViaApproach(radicand, x, limitValue, direction, engine);
      }
      if (sign > 0) {
        return F.Power(radicand, F.QQ(1, n));
      }
      if (sign < 0 && (n & 1) == 1) {
        return F.Negate(F.Power(F.Negate(radicand), F.QQ(1, n)));
      }
      return F.NIL;
    });
    return rewritten.equals(expr) ? F.NIL : rewritten;
  }

  /**
   * Rewrite <code>Sqrt(f^2)</code> as <code>Abs(f)</code>, which is the same function for a real
   * <code>f</code> but the form the limit machinery reasons about correctly.
   *
   * <p>
   * The series expansion flattens <code>(f^2)^(1/2)</code> to <code>f^(2*1/2) == f</code>, which
   * silently picks the positive branch: <code>Limit(Sqrt(x^2)/x, x->0)</code> came out as
   * <code>1</code> where <code>Limit(Abs(x)/x, x->0)</code> correctly stays
   * <code>Indeterminate</code>, and a definite integral built on such an antiderivative returned a
   * wrong value. Normalizing into <code>Abs</code> hands the expression to
   * {@link #rewriteAbsForDirection}, which resolves the branch per direction instead of guessing
   * one.
   *
   * @return {@link F#NIL} if <code>expr</code> contains no such radical
   */
  private static IExpr normalizeSqrtOfSquare(IExpr expr, IExpr variable) {
    if (!expr.has(y -> y.isPower() && y.exponent().isNumEqualRational(F.C1D2), true)) {
      return F.NIL;
    }
    IExpr rewritten = F.subst(expr, y -> {
      if (!y.isPower() || !y.exponent().isNumEqualRational(F.C1D2)) {
        return F.NIL;
      }
      IExpr radicand = y.base();
      if (!radicand.isPower() || !radicand.exponent().isNumEqualRational(F.C2)) {
        return F.NIL;
      }
      IExpr inner = radicand.base();
      if (inner.isFree(variable, true)) {
        // a constant radical does not need the case distinction
        return F.NIL;
      }
      if (!inner.isFree(y2 -> y2.isComplex() || y2.isComplexNumeric(), true)) {
        // Sqrt(z^2) is not Abs(z) off the real axis
        return F.NIL;
      }
      return F.Abs(inner);
    });
    return rewritten.equals(expr) ? F.NIL : rewritten;
  }

  /**
   * Determine the directed infinity for {@code 0^(negative exponent)} when approaching from a
   * specific direction. Uses {@link #signViaApproach} to detect whether the base is positive or
   * negative near the limit point.
   *
   * @param base the base expression approaching zero
   * @param exponent the negative exponent
   * @param data the limit data (must not be {@link Direction#TWO_SIDED})
   * @param engine the evaluation engine
   * @return a directed infinity, or {@link F#NIL} if the sign could not be determined
   */
  private static IExpr directedInfinityForZeroBase(IExpr base, IExpr exponent, LimitData data,
      EvalEngine engine) {
    IExpr limitVal = data.limitValue();
    int sign = signViaApproach(base, data.variable(), limitVal, data.direction(), engine);
    if (sign == 1) {
      return F.CInfinity;
    } else if (sign == -1) {
      if (exponent.isInteger() && ((IInteger) exponent).isOdd()) {
        return F.CNInfinity;
      }
      return F.DirectedInfinity(engine.evaluate(F.Power(F.CN1, exponent)));
    }
    // Fallback based on direction
    if (data.direction() == Direction.FROM_BELOW) {
      if (exponent.isInteger() && ((IInteger) exponent).isOdd()) {
        return F.CNInfinity;
      }
      return F.DirectedInfinity(engine.evaluate(F.Power(F.CN1, exponent)));
    }
    return F.CInfinity;
  }

  /**
   * Evaluates limits for special functions when their arguments evaluate to DirectedInfinity.
   * * @param ast the unevaluated AST containing the DirectedInfinity
   * 
   * @return the resolved limit, or F.NIL if not applicable
   */
  /**
   * The value at <code>+Infinity</code> of a function that saturates there, or {@link F#NIL} for a
   * head that does not. These are all odd, so the value at <code>-Infinity</code> is the negation.
   */
  private static IExpr saturationValue(IExpr head) {
    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.ArcTan:
        case ID.SinIntegral:
          return F.CPiHalf;
        case ID.Tanh:
        case ID.Erf:
          return F.C1;
        default:
          break;
      }
    }
    return F.NIL;
  }

  /**
   * The direction of an infinite expression: <code>z</code> for <code>DirectedInfinity(z)</code>,
   * and the product of the finite factors for a product carrying one infinite factor - the shape a
   * limit like <code>Limit(c*t, t -&gt; Infinity)</code> actually produces, which is
   * <code>Times(c, Infinity)</code> rather than <code>DirectedInfinity(c)</code>.
   *
   * @return the direction, or {@link F#NIL} when the expression is not infinite in this sense
   */
  private static IExpr infiniteDirection(IExpr expr) {
    if (expr.isDirectedInfinity() && expr.isAST1()) {
      return expr.first();
    }
    if (expr.isTimes()) {
      IAST times = (IAST) expr;
      IExpr direction = F.NIL;
      IASTAppendable finiteFactors = F.TimesAlloc(times.argSize());
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isDirectedInfinity()) {
          if (direction.isPresent() || !factor.isAST1()) {
            return F.NIL; // more than one infinite factor, or ComplexInfinity
          }
          direction = factor.first();
        } else {
          finiteFactors.append(factor);
        }
      }
      if (direction.isPresent()) {
        return F.eval(F.Times(direction, finiteFactors.oneIdentity1()));
      }
    }
    return F.NIL;
  }

  /**
   * The value of a rational function at a point like <code>1+Sqrt(1+c)</code> keeps the point's
   * sums unexpanded: <code>1/(-2+2*(1+Sqrt(1+c)))</code> is <code>1/(2*Sqrt(1+c))</code>.
   */
  /**
   * A finite rational value in the parameters over a common denominator when that is smaller: the
   * Gruntz stage returns <code>n-n/(2*(1+n))-n^2/(2*(1+n))</code> for <code>n/2</code>.
   */
  private static IExpr togetherIfSmaller(IExpr value, EvalEngine engine) {
    if (!value.isPlus() || value.leafCount() > 200 || !value.isFreeOfInfinityOrIndeterminate()
        || !value.isFree(h -> h == S.ConditionalExpression || h == S.Piecewise
            || h == S.Interval || h == S.IntervalData, true)) {
      return value;
    }
    IExpr together = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Together(value)),
        MachineProfile.millis(COLLECT_MILLIS));
    return together.isPresent() && together.leafCount() < value.leafCount() ? together : value;
  }

  /**
   * Whether an infinity occurs in <code>value</code> only as a value of a limit: the whole
   * expression, one factor of a product like <code>Infinity*h(0)</code>, or a value of a
   * <code>ConditionalExpression</code>, <code>Piecewise</code>, list or interval. An infinity
   * inside a sum, a power or a function, like <code>Infinity*h-Infinity*h</code> or
   * <code>Infinity/E^(Infinity*a)</code>, is an undecided combination of the limits of the parts.
   */
  static boolean isWellFormedLimitValue(IExpr value) {
    if (value.isFree(IExpr::isDirectedInfinity, true) || value.isDirectedInfinity()
        || value.isInterval() || value.isIntervalData()) {
      return true;
    }
    if (value.isAST(S.ConditionalExpression, 3)) {
      return isWellFormedLimitValue(value.first());
    }
    if (value.isList()) {
      // the limits of the elements are still to be taken
      return ((IAST) value).forAll(v -> v.isAST(S.Limit) || isWellFormedLimitValue(v));
    }
    if (value.isAST(S.Piecewise) && value.argSize() >= 1 && value.first().isList()) {
      for (IExpr pair : (IAST) value.first()) {
        if (!pair.isList2() || !isWellFormedLimitValue(pair.first())) {
          return false;
        }
      }
      return value.argSize() == 1 || isWellFormedLimitValue(value.second());
    }
    if (value.isTimes()) {
      int infinite = 0;
      for (IExpr factor : (IAST) value) {
        if (factor.isDirectedInfinity()) {
          infinite++;
        } else if (!factor.isFree(IExpr::isDirectedInfinity, true)) {
          return false;
        }
      }
      return infinite == 1;
    }
    return false;
  }

  private static IExpr collectRadicalPointValue(IExpr value, EvalEngine engine) {
    if (value.isAST(S.ConditionalExpression, 3)) {
      IExpr collected = collectRadicalPointValue(value.first(), engine);
      return collected == value.first() ? value
          : F.ConditionalExpression(collected, value.second());
    }
    if (value.leafCount() > 200
        || value.isFree(e -> e.isPower() && e.base().isPlus() && e.exponent().isFraction(), true)
        // an unevaluated limit stays as it is, a high power would expand to many terms
        || value.has(e -> e.isAST(S.Limit) || (e.isPower() && e.exponent().isInteger()
            && Math.abs(e.exponent().toIntDefault(Integer.MAX_VALUE)) > MAX_COLLECT_EXPONENT),
            true)) {
      return value;
    }
    IExpr together = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Together(F.ExpandAll(value))),
        MachineProfile.millis(COLLECT_MILLIS));
    return together.isPresent() && together.leafCount() < value.leafCount() ? together : value;
  }

  /** The highest integer power expanded by {@link #collectRadicalPointValue(IExpr, EvalEngine)}. */
  private static final int MAX_COLLECT_EXPONENT = 4;

  private static final long COLLECT_MILLIS = 1000L;

  private static IExpr directedInfinityLimit(IAST ast) {
    // A SYMBOLIC direction. f(c*Infinity) for an odd f that saturates at +-Infinity is +-L
    // according to the sign of c, and when c is a free parameter that sign is exactly the condition
    // to report - the same shape the engine already produces for b^x, namely
    // ConditionalExpression(Infinity, Log(b) > 0).
    if (ast.isAST1()) {
      IExpr direction = infiniteDirection(ast.arg1());
      if (direction.isPresent() && !direction.isNumericFunction()
          && direction.isFree(S.DirectedInfinity)) {
        IExpr saturation = saturationValue(ast.head());
        if (saturation.isPresent()) {
          // direction == c*r with a number c and a symbolic rest r
          IExpr c = F.C1;
          IExpr r = direction;
          if (direction.isTimes()) {
            IAST[] parts = ((IAST) direction).filter(y -> y.isNumericFunction(true));
            c = F.eval(parts[0].oneIdentity1());
            r = parts[1].oneIdentity1();
          }
          if (r.isPositiveResult() && c.isNumericFunction(true)) {
            // the direction is a number up to a positive factor
            IExpr value = directedInfinityLimit(F.unaryAST1(ast.head(), F.DirectedInfinity(c)));
            if (value.isPresent()) {
              return value;
            }
          }
          if (c.isRealResult() && r.isRealResult()
              && EvalEngine.get().evalQuiet(F.Element(r, S.Reals)).isTrue()) {
            // 1/Sqrt(1-Sqrt(1-4*a)-2*a) isn't real for a>1/4
            // an odd function: saturation*Sign(c*r) for a real r != 0. At r == 0 the argument
            // isn't infinite: ArcTan((p-q)*x+1) tends to ArcTan(1) for p == q
            IExpr value = F.Times(saturation, F.Sign(F.Times(c, r)));
            if (EvalEngine.get().evalTrue(F.Refine(F.Unequal(r, F.C0)))) {
              return value;
            }
            return F.ConditionalExpression(value, F.Unequal(r, F.C0));
          }
          if (c.isRealResult()) {
            // an odd function: the sign of the direction decides, under the condition r > 0
            IExpr signed = c.isNegativeResult() ? F.Negate(saturation) : saturation;
            // ArcTan(z) and Tanh(z) saturate along every ray of the open right half plane, Erf(z)
            // and SinIntegral(z) only in narrower sectors
            IExpr condition = ast.isAST(S.ArcTan, 2) || ast.isAST(S.Tanh, 2) //
                ? F.Greater(F.Re(r), F.C0)
                : F.Greater(r, F.C0);
            return F.ConditionalExpression(signed, condition);
          }
          return F.NIL;
        }
      }
    }
    if (ast.isAST1() && ast.arg1().isDirectedInfinity()) {
      IExpr head = ast.head();
      IExpr z = ((IAST) ast.arg1()).arg1();

      if (z.isValidBuiltInFunction() && z.isNumericFunction()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Erf: {
            double re = z.re().evalfNaN();
            double im = z.im().evalfNaN();
            if (!Double.isNaN(re) && !Double.isNaN(im) && Math.abs(re) >= Math.abs(im)) {
              if (re > 0) {
                return F.C1;
              } else if (re < 0) {
                return F.CN1;
              }
            }
            break;
          }
          case ID.Erfc: {
            double re = z.re().evalfNaN();
            double im = z.im().evalfNaN();
            if (!Double.isNaN(re) && !Double.isNaN(im) && Math.abs(re) >= Math.abs(im)) {
              if (re > 0) {
                return F.C0;
              } else if (re < 0) {
                return F.C2;
              }
            }
            break;
          }
          case ID.Erfi: {
            double re = z.re().evalfNaN();
            double im = z.im().evalfNaN();
            if (!Double.isNaN(re) && !Double.isNaN(im) && Math.abs(im) >= Math.abs(re)) {
              if (im > 0) {
                return F.CI;
              } else if (im < 0) {
                return F.CNI;
              }
            }
            break;
          }
        }
      }
    }
    return F.NIL;
  }


  /**
   * Compute the sign of {@code baseExpr} as {@code variable} approaches {@code limitValue} from the
   * given {@code direction} by substituting a dummy variable approaching Infinity and delegating to
   * {@link LimitGruntz#signInf}.
   *
   * @param baseExpr the expression whose sign is to be determined
   * @param variable the limit variable
   * @param limitValue the value being approached
   * @param direction the approach direction ({@link Direction#FROM_BELOW} or
   *        {@link Direction#FROM_ABOVE})
   * @param engine the evaluation engine
   * @return {@code 1}, {@code -1}, or {@code 0} as determined by {@link LimitGruntz#signInf}, or
   *         {@code 0} if the approach could not be constructed
   */
  private static int signViaApproach(IExpr baseExpr, ISymbol variable, IExpr limitValue,
      Direction direction, EvalEngine engine) {
    if (limitValue.isInfinity() || limitValue.isNegativeInfinity()
        || limitValue.isDirectedInfinity()) {
      return 0;
    }
    ISymbol w = F.Dummy("w");
    IExpr approach;
    if (direction == Direction.FROM_BELOW) {
      approach =
          limitValue.isZero() ? F.Divide(F.CN1, w) : F.Subtract(limitValue, F.Divide(F.C1, w));
    } else {
      approach = limitValue.isZero() ? F.Divide(F.C1, w) : F.Plus(limitValue, F.Divide(F.C1, w));
    }
    IExpr substituted = engine.evaluate(F.subst(baseExpr, variable, approach));
    // the callers branch on sign < 0: the sign of 1-a with an unknown a must not count as negative
    return decidedSign(LimitGruntz.signInf(substituted, w, engine));
  }

  /**
   * Map the undecided sign {@link Integer#MIN_VALUE} of {@link #signAtLimitPoint} to
   * <code>0</code>. A caller which branches on <code>sign &lt; 0</code> would take the undecided
   * value for negative: the sign of <code>a*x</code> with an unknown parameter <code>a</code> must
   * not count as negative.
   */
  private static int decidedSign(int sign) {
    return F.isPresent(sign) ? sign : 0;
  }

  /**
   * Try a substitution. <code>y = 1/x</code>. As <code>|x|</code> approaches <code>Infinity
   * </code> or <code>-Infinity</code>, <code>y</code> approaches <code>0</code>.
   *
   * @param arg1
   * @param data (the datas limit must be Infinity or -Infinity)
   * @param engine
   * @return <code>F.NIL</code> if the substitution didn't succeed.
   */
  private static IExpr substituteInfinity(final IAST arg1, LimitData data, EvalEngine engine) {
    ISymbol x = data.variable();
    IExpr y = F.Power(x, F.CN1); // substituting by 1/x
    IExpr temp = engine.evalQuiet(F.subst(arg1, x, y));
    if (temp.isTimes()) {
      Optional<IExpr[]> parts =
          AlgebraUtil.fractionalPartsTimesPower((IAST) temp, true, false, true, true, true, true);
      if (parts.isPresent()) {
        if (!parts.get()[1].isOne()) { // denominator != 1
          // The substitution maps the approach side: x -> +Infinity becomes 1/x -> 0 from
          // ABOVE, x -> -Infinity becomes 1/x -> 0 from BELOW. The original direction of
          // the +-Infinity limit must NOT be passed through - a TWO_SIDED request would
          // needlessly demand agreement of both sides of 0, and an explicit directional
          // request would probe the wrong side.
          Direction zeroDirection = data.limitValue().isNegativeInfinity() //
              ? Direction.FROM_BELOW //
              : Direction.FROM_ABOVE;
          LimitData ndData = new LimitData(x, F.C0, F.Rule(x, F.C0), zeroDirection);
          temp = numeratorDenominatorLimit(parts.get()[0], parts.get()[1], ndData, engine);
          if (temp.isPresent()) {
            return temp;
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The limit at <code>0</code> of a Times expression, computed through the substitution
   * <code>x -&gt; 1/x</code>: <code>x -&gt; 0</code> from ABOVE corresponds to
   * <code>1/x -&gt; +Infinity</code> and from BELOW to <code>-Infinity</code>. A TWO_SIDED request
   * therefore needs BOTH infinite probes to agree - collapsing it to the <code>+Infinity</code>
   * side alone (as this rule once did) would adopt a one-sided value for an asymmetric function
   * like <code>x*E^(1/x)</code>.
   *
   * @param newTimes the expression with <code>x</code> already replaced by <code>1/x</code>
   * @return the limit, {@link S#Indeterminate} when the two sides provably differ, or {@link F#NIL}
   */
  private static IExpr reciprocalZeroLimit(IExpr newTimes, LimitData data, EvalEngine engine) {
    if (data.direction() == Direction.TWO_SIDED) {
      IExpr above = reciprocalInfinityLimit(newTimes, data, F.CInfinity, engine);
      if (above.isNIL() || above.isIndeterminate() || !above.isFree(S.Limit)) {
        return F.NIL;
      }
      IExpr below = reciprocalInfinityLimit(newTimes, data, F.CNInfinity, engine);
      if (below.isNIL() || below.isIndeterminate() || !below.isFree(S.Limit)) {
        return F.NIL;
      }
      if (above.equals(below)) {
        return above;
      }
      // both sides resolved cleanly but to different values - the two-sided limit does not exist
      return S.Indeterminate;
    }
    IAST infinityExpr = (data.direction() == Direction.FROM_BELOW) ? F.CNInfinity : F.CInfinity;
    IExpr temp = reciprocalInfinityLimit(newTimes, data, infinityExpr, engine);
    if (temp.isPresent() && !temp.isIndeterminate()) {
      return temp;
    }
    return F.NIL;
  }

  /** One directional probe for {@link #reciprocalZeroLimit}; NIL-safe. */
  private static IExpr reciprocalInfinityLimit(IExpr expr, LimitData data, IAST infinityExpr,
      EvalEngine engine) {
    LimitData copy = new LimitData(data.variable(), infinityExpr,
        F.Rule(data.variable(), infinityExpr), data.direction());
    IExpr temp = evalLimitQuiet(expr, copy);
    if (temp.isPresent()) {
      return engine.evaluate(temp);
    }
    return F.NIL;
  }

  /** The largest number of exponential factors whose limits {@link #productOfFactorLimits} takes. */
  private static final int MAX_FACTOR_LIMITS = 4;

  /**
   * The product of the limits of the exponential factors and of the product of the other factors,
   * if each of them is a real number or a signed infinity and no 0 meets an infinity:
   * <code>x*E^((x+1)^(3/2)-x^(3/2))</code> is <code>Infinity*Infinity</code>, where splitting it into
   * a quotient of two growing functions would send it through L'Hopital's rule with ever larger
   * derivatives.
   *
   * @return {@link F#NIL} if a factor has no such limit or the product is indeterminate
   */
  private static @AllowNIL IExpr productOfFactorLimits(IAST timesAST, LimitData data,
      EvalEngine engine) {
    IAST[] exponentials = timesAST.filter(x -> x.isExp() && x.exponent().isPlus()
        && !x.exponent().isFree(data.variable(), true));
    if (exponentials[0].argSize() == 0 || exponentials[0].argSize() > MAX_FACTOR_LIMITS) {
      return F.NIL;
    }
    IASTAppendable factors = exponentials[0].copyAppendable();
    if (exponentials[1].argSize() > 0) {
      factors.append(exponentials[1].oneIdentity1());
    }
    IASTAppendable limits = F.TimesAlloc(factors.argSize());
    boolean zero = false;
    boolean infinite = false;
    for (IExpr factor : factors) {
      IExpr limit = evalLimitQuiet(factor, data);
      if (limit.isPresent()) {
        limit = engine.evaluate(limit);
      }
      if (limit.isInfinity() || limit.isNegativeInfinity()) {
        infinite = true;
      } else if (limit.isZero()) {
        zero = true;
      } else if (!limit.isRealResult() || !limit.isFree(S.Limit)) {
        return F.NIL;
      }
      limits.append(limit);
    }
    if (zero && infinite) {
      return F.NIL;
    }
    IExpr product = engine.evalQuiet(limits);
    return product.isIndeterminate() ? F.NIL : product;
  }

  /**
   * Test if <code>limit</code> is infinite or a point where the first argument of a function
   * <code>Binomial</code> or <code>FactorialPower</code> or its difference to the second one is a
   * number or has a pole: at other points like a symbol <code>a</code> these functions and their
   * derivatives are regular and needn't be expanded.
   */
  private static boolean isFactorialPowerPoint(IExpr function, ISymbol symbol, IExpr limit,
      EvalEngine engine) {
    if (!limit.isSpecialsFree()) {
      return true;
    }
    final Predicate<IExpr> isNumberOrPole = y -> {
      IExpr value = engine.evalQuiet(F.subst(y, symbol, limit));
      return value.isNumber() || !value.isSpecialsFree();
    };
    return function.has(y -> (y.isAST(S.Binomial) || y.isAST(S.FactorialPower)) && y.argSize() >= 2
        && (isNumberOrPole.test(y.first())
            || isNumberOrPole.test(F.Subtract(y.first(), y.second()))),
        true);
  }

  /**
   * The factors <code>Binomial(u, m)</code> and <code>FactorialPower(u, m)</code> of a product with
   * an integer <code>m</code> and a nonconstant polynomial <code>u</code> as <code>u^m/m!</code>
   * and <code>u^m</code>: the quotient tends to <code>1</code> at infinity, so the limit of the
   * product doesn't change.
   */
  private static IExpr leadingFactorialPowers(IExpr function, ISymbol symbol, EvalEngine engine) {
    if (!function.isTimes()) {
      return function;
    }
    return engine.evaluate(((IAST) function).map(factor -> {
      if (ASTSeriesData.isFactorialPower(factor) && factor.first().isPolynomial(symbol)
          && !factor.first().isFree(symbol, true) && factor.second().isPositive()
          && (factor.argSize() == 2 || ((IAST) factor).arg3().isFree(symbol, true))) {
        IExpr power = F.Power(factor.first(), factor.second());
        return factor.isAST(S.Binomial) ? F.Divide(power, F.Factorial(factor.second())) : power;
      }
      return factor;
    }, 1));
  }

  /** The product of a factor free of the variable and the limit of the other factors. */
  private static IExpr timesConstant(IExpr constant, IExpr limit, EvalEngine engine) {
    if (limit.isInfinity() || limit.isNegativeInfinity()) {
      if (engine.evaluate(F.Greater(constant, F.C0)).isTrue()) {
        return limit;
      }
      if (engine.evaluate(F.Less(constant, F.C0)).isTrue()) {
        return limit.isInfinity() ? F.CNInfinity : F.CInfinity;
      }
    }
    return F.Times(constant, limit);
  }

  private static IExpr timesLimit(final IAST timesAST, LimitData data, EvalEngine engine) {
    IAST isFreeResult =
        timesAST.partitionTimes(x -> x.isFree(data.variable(), true), F.C1, F.C1, S.List);
    if (!isFreeResult.arg1().isOne()) {
      IExpr freeOfVariable = isFreeResult.arg1();
      IExpr limit = data.limit(isFreeResult.arg2());
      if (limit.isNIL()) {
        // never embed the NIL sentinel into a result AST - evaluating
        // Times(freeOfVariable, NIL) later aborts with "unexpected NIL expression"
        return F.NIL;
      }
      if (limit.isAST(S.ConditionalExpression, 3)) {
        if (!limit.first().isFree(IExpr::isIndeterminate, true)) {
          // an unresolved form like Infinity*0 isn't a limit
          return F.NIL;
        }
        // the coefficient belongs to the value: 2*x^b tends to ConditionalExpression(Infinity, b>0)
        return F.ConditionalExpression(timesConstant(freeOfVariable, limit.first(), engine),
            limit.second());
      }
      return timesConstant(freeOfVariable, limit, engine);
    }
    Optional<IExpr[]> parts =
        AlgebraUtil.fractionalPartsTimesPower(timesAST, true, false, true, true, true, true);
    if (parts.isEmpty()) {
      IAST[] timesPolyFiltered = timesAST.filter(x -> x.isPolynomial(data.variable));
      if (timesPolyFiltered[0].size() > 1 && timesPolyFiltered[1].size() > 1) {
        IExpr first = data.limit(timesPolyFiltered[0].oneIdentity1());
        if (first.isNIL()) {
          return F.NIL; // evaluating the NIL sentinel would abort the evaluation
        }
        first = engine.evaluate(first);
        if (first.isIndeterminate()) {
          return S.Indeterminate;
        }
        IExpr second = data.limit(timesPolyFiltered[1].oneIdentity1());
        if (second.isNIL()) {
          return F.NIL;
        }
        second = engine.evaluate(second);
        if (second.isIndeterminate()) {
          return S.Indeterminate;
        }
        if (first.isRealResult() || second.isRealResult()) {
          // 0*Infinity is an expected outcome here - it is Indeterminate, and the reciprocal
          // strategy below takes over - so its Infinity::indet message is not the user's
          IExpr temp = engine.evalQuiet(F.Times(first, second));
          if ((first.isZero() && !second.isSpecialsFree())
              || (second.isZero() && !first.isSpecialsFree())) {
            // 0*(c+DirectedInfinity(z)): a sum with a complex infinity in it stays a sum, and
            // the product with 0 evaluates to 0 - but it is the same 0*Infinity as without the c
            temp = S.Indeterminate;
          }
          if (!temp.isIndeterminate()) {
            return temp;
          }
          if (data.limitValue().isZero()) {
            // Try reciprocal of symbol and approach to +/- Infinity
            IExpr newTimes =
                timesAST.replaceAll(F.Rule(data.variable, F.Power(data.variable, F.CN1)));
            if (newTimes.isPresent()) {
              temp = hit(Strategy.RECIPROCAL_ZERO, reciprocalZeroLimit(newTimes, data, engine));
              if (temp.isPresent()) {
                return temp;
              }
            }
          }
        }
      }
    } else {

      IExpr numerator = parts.get()[0];
      IExpr denominator = parts.get()[1];
      IExpr limit = data.limitValue();
      ISymbol symbol = data.variable();
      if (limit.isInfinity() || limit.isNegativeInfinity()) {
        try {
          // Add Expand to safely parse newly extracted negative polynomials
          IExpr expNumerator = engine.evaluate(F.Expand(numerator));
          IExpr expDenominator = engine.evaluate(F.Expand(denominator));
          ExprPolynomialRing ring = new ExprPolynomialRing(symbol);
          ExprPolynomial denominatorPoly = ring.create(expDenominator);
          ExprPolynomial numeratorPoly = ring.create(expNumerator);
          // NOTE: this returns unconditionally, NIL included. Cutting the search off here for a
          // rational shape is the point: the partial-fraction and L'Hopital paths below are
          // enormously more expensive on high-degree polynomials, and for a rational function at
          // infinity the degree comparison is already the complete answer.
          return hit(Strategy.RATIONAL_DEGREE,
              limitsInfinityOfRationalFunctions(numeratorPoly, denominatorPoly, symbol, limit,
                  data));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
        IExpr product = productOfFactorLimits(timesAST, data, engine);
        if (product.isPresent()) {
          return product;
        }
      }

      // Partial fractions on a high-degree rational is enormously expensive and never the right
      // route to a limit: decomposing (x^20000-1)/(x-1) took four seconds, where differentiating
      // it once answers immediately. Leave those to the strategies below.
      IExpr plusResult = hasLargeIntegerExponent(timesAST) //
          ? F.NIL
          : AlgebraUtil.partsApart(parts.get(), symbol, engine);
      // Algebra.partialFractionDecompositionRational(new PartialFractionGenerator(),
      // parts,symbol);
      if (plusResult.isPlus()) {
        IExpr mapped = data.mapLimit((IAST) plusResult);
        if (mapped.isPresent()) {
          return mapped;
        }
        // the limits of the partial fractions don't combine, like h(c)*Infinity-h(c)*Infinity
      }

      if (denominator.isOne()) {
        if (limit.isInfinity() || limit.isNegativeInfinity()) {
          IExpr temp = hit(Strategy.SUBSTITUTE_INFINITY, substituteInfinity(timesAST, data, engine));
          if (temp.isPresent()) {
            return temp;
          }
        }
      }
      IExpr temp = numeratorDenominatorLimit(numerator, denominator, data, engine);
      if (temp.isPresent()) {
        return temp;
      }
    }
    return data.mapLimit(timesAST);
  }

  /**
   * Limit of a function. See <a href="http://en.wikipedia.org/wiki/List_of_limits">List of
   * Limits</a>
   */
  /**
   * Retry a finite-point limit that came back Indeterminate/unevaluated for a body containing a
   * radical (a fractional power such as Sqrt). Symja keeps e.g. {@code Sqrt((2-t)^4*(4+t))} as a
   * single radical, so a perfect-square factor never cancels against the denominator, and it
   * mishandles 0*Infinity products such as {@code (x-4)*Sqrt((4+x)/(4-x))} on the side where the
   * radicand turns negative. {@code PowerExpand} (optionally followed by {@code Together}) exposes
   * the reduction, but PowerExpand is unsound in general (it drops {@code Abs} / picks a branch),
   * so a candidate is adopted only when a small numeric probe of the ORIGINAL body confirms it. For
   * a one-sided candidate the opposite side must be non-real (the two-sided limit legitimately
   * leaves the reals, e.g. {@code Sqrt((4+x)/(4-x))} for {@code x>4}), so an ordinary real jump
   * discontinuity stays Indeterminate.
   */
  private static IExpr finiteRadicalLimitRetry(IExpr body, IAST rule, ISymbol x, IExpr x0,
      Direction requested, EvalEngine engine) {
    if (body.leafCount() > 200) {
      return F.NIL;
    }
    double x0d;
    try {
      x0d = x0.evalf();
    } catch (RuntimeException rex) {
      return F.NIL; // a real finite point is required for the numeric confirmation
    }
    if (!Double.isFinite(x0d)) {
      return F.NIL;
    }
    IExpr pe;
    try {
      pe = engine.evaluate(F.PowerExpand(body));
    } catch (RuntimeException rex) {
      return F.NIL;
    }
    IExpr result = F.NIL;
    if (!pe.equals(body)) {
      result = tryRadicalForm(pe, body, rule, x, x0d, requested, engine);
    }
    if (result.isNIL()) {
      try {
        IExpr tpe = engine.evaluate(F.Together(pe));
        if (!tpe.equals(pe) && !tpe.equals(body)) {
          result = tryRadicalForm(tpe, body, rule, x, x0d, requested, engine);
        }
      } catch (RuntimeException rex) {
        // no Together reduction available - fall through
      }
    }
    return result;
  }

  private static IExpr tryRadicalForm(IExpr form, IExpr origBody, IAST rule, ISymbol x, double x0d,
      Direction requested, EvalEngine engine) {
    Direction[] dirs = (requested == Direction.TWO_SIDED)
        ? new Direction[] {Direction.TWO_SIDED, Direction.FROM_BELOW, Direction.FROM_ABOVE}
        : new Direction[] {requested};
    for (Direction dir : dirs) {
      IExpr cand = evaluateLimit(form, rule, dir, engine);
      if (cand.isNIL() || cand.isAST(S.Limit) || !cand.isFree(S.Limit)
          || !cand.isIndeterminateFree() || cand.isComplexInfinity() || cand.isDirectedInfinity()) {
        continue;
      }
      double candD;
      try {
        candD = cand.evalf();
      } catch (RuntimeException rex) {
        continue; // a real finite candidate is required for the numeric confirmation
      }
      if (!Double.isFinite(candD)) {
        continue;
      }
      if (!numericLimitConfirms(origBody, x, x0d, dir, candD, engine)) {
        continue;
      }
      // A one-sided value is adopted for a two-sided request only when the other side does not
      // resolve to a different real value. testLimitIssue536 (from-above unresolved) -> 4*Pi;
      // testLimitIssue1420 (from-above -Pi/8 vs from-below Pi/8) -> stays Indeterminate.
      if (requested == Direction.TWO_SIDED && dir != Direction.TWO_SIDED
          && oppositeSideDisagrees(origBody, rule, dir, candD, engine)) {
        continue;
      }
      return cand;
    }
    return F.NIL;
  }

  private static boolean numericLimitConfirms(IExpr body, ISymbol x, double x0, Direction dir,
      double candidate, EvalEngine engine) {
    switch (dir) {
      case FROM_BELOW:
        return radicalSideConverges(body, x, x0, -1.0, candidate, engine);
      case FROM_ABOVE:
        return radicalSideConverges(body, x, x0, +1.0, candidate, engine);
      default: // TWO_SIDED - both real sides must approach the candidate
        return radicalSideConverges(body, x, x0, -1.0, candidate, engine)
            && radicalSideConverges(body, x, x0, +1.0, candidate, engine);
    }
  }

  /**
   * True if, for a two-sided request, adopting the one-sided {@code candidate} (direction
   * {@code dir}) would be wrong because the OPPOSITE side resolves to a different finite real value
   * - a genuine two-sided disagreement so the limit does not exist. When the opposite side stays
   * unresolved (Indeterminate / a Limit shell) or is non-real there is no contradiction and the
   * real-domain one-sided value may be returned.
   */
  private static boolean oppositeSideDisagrees(IExpr origBody, IAST rule, Direction dir,
      double candidate, EvalEngine engine) {
    Direction opposite =
        (dir == Direction.FROM_BELOW) ? Direction.FROM_ABOVE : Direction.FROM_BELOW;
    IExpr other = evaluateLimit(origBody, rule, opposite, engine);
    if (other.isNIL() || other.isAST(S.Limit) || !other.isFree(S.Limit)
        || !other.isIndeterminateFree()) {
      return false; // unresolved opposite side - no contradiction
    }
    try {
      double otherD = other.evalf();
      return Double.isFinite(otherD)
          && Math.abs(otherD - candidate) > 1.0e-6 * (1.0 + Math.abs(candidate));
    } catch (RuntimeException rex) {
      return false; // opposite side is not a real number - no contradiction
    }
  }

  /** True if body(x0 + sign*delta) approaches {@code candidate} as delta shrinks (real samples). */
  private static boolean radicalSideConverges(IExpr body, ISymbol x, double x0, double sign,
      double candidate, EvalEngine engine) {
    IExpr coarse = numericLimitSample(body, x, x0 + sign * 1.0e-3, engine);
    IExpr fine = numericLimitSample(body, x, x0 + sign * 1.0e-7, engine);
    if (!coarse.isReal() || !fine.isReal()) {
      return false;
    }
    double coarseErr = Math.abs(coarse.evalf() - candidate);
    double fineErr = Math.abs(fine.evalf() - candidate);
    double tol = 0.05 * (1.0 + Math.abs(candidate));
    return fineErr <= tol && fineErr <= coarseErr + 1.0e-9;
  }

  private static IExpr numericLimitSample(IExpr body, ISymbol x, double pt, EvalEngine engine) {
    try {
      IExpr sub = body.replaceAll(F.Rule(x, F.num(pt))).orElse(body);
      IExpr n = engine.evaluate(F.N(sub));
      return n.isNumber() ? n : F.NIL;
    } catch (RuntimeException rex) {
      return F.NIL;
    }
  }

  /**
   * Whether the expression has an <code>ExpIntegralE(n, z)</code> whose argument vanishes at the
   * limit point while <code>n &gt; 1</code> is not known: the function is unbounded there for
   * <code>Re(n) &lt;= 1</code>, and with a symbolic <code>n</code> its value at <code>0</code>
   * stays unevaluated - a factor which tends to <code>0</code> beside it decides nothing.
   *
   * @param signUnknown only if neither <code>n &gt; 1</code> nor <code>n &lt;= 1</code> is known
   */
  private static boolean hasUndecidedPole(IExpr expression, IAST rule, boolean signUnknown,
      EvalEngine engine) {
    final IExpr variable = rule.arg1();
    return expression.has(e -> {
      if (!e.isAST(S.ExpIntegralE, 3) || e.second().isFree(variable, true)) {
        return false;
      }
      IExpr shifted = engine.evalQuiet(F.Subtract(e.first(), F.C1));
      if (shifted.isPositiveResult()
          || (signUnknown && (shifted.isNegativeResult() || shifted.isZero()))) {
        return false;
      }
      return engine.evalQuiet(e.second().replaceAll(rule).orElse(e.second())).isZero();
    }, true);
  }

  /**
   * A Bessel function of the variable which is a factor of the whole expression is replaced by
   * its leading term, which has the same limit behaviour in a product or quotient:
   * <code>BesselI(a,x) ~ E^x/Sqrt(2*Pi*x)</code> and <code>BesselK(a,x) ~ Sqrt(Pi/(2*x))/E^x</code>
   * at <code>Infinity</code>; <code>BesselJ(a,x), BesselI(a,x) ~ (x/2)^a/Gamma(a+1)</code> at
   * <code>0</code>, and <code>BesselY(a,x) ~ -Gamma(a)/Pi*(2/x)^a</code>,
   * <code>BesselK(a,x) ~ Gamma(a)/2*(2/x)^a</code> at <code>0</code> from above for a positive
   * order. A Bessel function inside of a sum is not touched, the next term can matter there.
   *
   * @return {@link F#NIL} if there is no such factor
   */
  private static IExpr besselFactorAsymptotics(IExpr expr, IExpr x, IExpr point,
      Direction direction) {
    final boolean atInfinity = point.isInfinity();
    final boolean atZero = point.isZero();
    if (!atInfinity && !atZero) {
      return F.NIL;
    }
    IAST factors = expr.isTimes() ? (IAST) expr : F.Times(expr);
    IASTAppendable result = F.NIL;
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      IExpr function = factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
      IExpr leading = F.NIL;
      if (function.isAST2() && function.first().isFree(x, true)) {
        IExpr order = function.first();
        int id = function.headID();
        if (atInfinity) {
          if (function.second().equals(x)) {
            if (id == ID.BesselI) {
              leading = F.Times(F.Exp(x), F.Power(F.Times(F.C2, S.Pi, x), F.CN1D2));
            } else if (id == ID.BesselK) {
              leading =
                  F.Times(F.Sqrt(F.Times(F.C1D2, S.Pi, F.Power(x, F.CN1))), F.Exp(F.Negate(x)));
            }
          } else {
            // an argument c*x^p with p < 0 tends to 0
            IExpr c = vanishingAtInfinityFactor(function.second(), x);
            if (c.isPresent()) {
              leading = besselLeadingTermAtZero(id, order, function.second(), c.isPositive());
            }
          }
        } else {
          leading = besselLeadingTermAtZero(id, order, function.second(), x, direction);
        }
      }
      if (leading.isPresent()) {
        if (result.isNIL()) {
          result = factors.copyAppendable();
        }
        result.set(i, factor.isPower() ? F.Power(leading, factor.exponent()) : leading);
      }
    }
    return result.isPresent() ? result : F.NIL;
  }

  /**
   * The leading term of <code>BesselJ/Y/I/K(order, u)</code> for <code>u = c*x</code> tending to
   * <code>0</code>, with a real number <code>c</code>. <code>BesselY</code> and <code>BesselK</code>
   * need <code>u</code> to tend to <code>0</code> from above. A negative order uses the reflection
   * of the function: <code>J(-n,u) = (-1)^n*J(n,u)</code>, <code>K(-a,u) = K(a,u)</code> and
   * <code>Y(a,u) = (J(a,u)*Cos(a*Pi)-J(-a,u))/Sin(a*Pi)</code>.
   *
   * @return {@link F#NIL} if the argument or the order isn't of this kind
   */
  private static IExpr besselLeadingTermAtZero(int id, IExpr order, IExpr u, IExpr x,
      Direction direction) {
    IExpr c;
    if (u.equals(x)) {
      c = F.C1;
    } else if (u.isTimes() && u.size() == 3 && u.first().isReal() && !u.first().isZero()
        && u.second().equals(x)) {
      c = u.first();
    } else {
      return F.NIL;
    }
    final boolean uFromAbove = c.isPositive() ? direction == Direction.FROM_ABOVE
        : direction == Direction.FROM_BELOW;
    return besselLeadingTermAtZero(id, order, u, uFromAbove);
  }

  /**
   * The real factor <code>c</code> of an expression <code>c*x^p</code> with a negative real
   * <code>p</code>, which tends to <code>0</code> for <code>x</code> tending to
   * <code>Infinity</code>.
   *
   * @return {@link F#NIL} if the expression isn't of this kind
   */
  private static IExpr vanishingAtInfinityFactor(IExpr u, IExpr x) {
    IExpr c = F.C1;
    IExpr power = u;
    if (u.isTimes() && u.size() == 3 && u.first().isReal() && !u.first().isZero()) {
      c = u.first();
      power = u.second();
    }
    if (power.isPower() && power.base().equals(x) && power.exponent().isReal()
        && power.exponent().isNegative()) {
      return c;
    }
    return F.NIL;
  }

  /**
   * The leading term of <code>BesselJ/Y/I/K(order, u)</code> for <code>u</code> tending to
   * <code>0</code> from above or from below.
   *
   * @return {@link F#NIL} if the order isn't of this kind
   */
  private static IExpr besselLeadingTermAtZero(int id, IExpr order, IExpr u, boolean uFromAbove) {
    final IExpr halfU = F.Times(F.C1D2, u);
    if (id == ID.BesselJ || id == ID.BesselI) {
      if (!order.isNumber()) {
        return F.Times(F.Power(halfU, order), F.Power(F.Gamma(F.Plus(order, F.C1)), F.CN1));
      }
      if (!order.isReal()) {
        return F.NIL;
      }
      if (order.isInteger() && order.isNegative()) {
        IExpr m = order.negate();
        IExpr sign = id == ID.BesselJ ? F.Power(F.CN1, m) : F.C1;
        return F.Times(sign, F.Power(halfU, m), F.Power(F.Factorial(m), F.CN1));
      }
      return F.Times(F.Power(halfU, order), F.Power(F.Gamma(F.Plus(order, F.C1)), F.CN1));
    }
    if (id != ID.BesselY && id != ID.BesselK) {
      return F.NIL;
    }
    if (!uFromAbove) {
      return besselSecondKindLeadingTermFromBelow(id, order, u);
    }
    if (!order.isReal()) {
      if (!order.isPositiveResult()) {
        return F.NIL;
      }
      // a positive order under assumptions
      IExpr singular = F.Power(F.Times(F.C2, F.Power(u, F.CN1)), order);
      return id == ID.BesselK ? F.Times(F.C1D2, F.Gamma(order), singular)
          : F.Times(F.CN1, F.Gamma(order), F.Power(S.Pi, F.CN1), singular);
    }
    if (order.isZero()) {
      return id == ID.BesselY ? F.Times(F.C2, F.Power(S.Pi, F.CN1), F.Log(u)) : F.Negate(F.Log(u));
    }
    IExpr mu = order.isNegative() ? order.negate() : order;
    IExpr singular = F.Power(F.Times(F.C2, F.Power(u, F.CN1)), mu);
    if (id == ID.BesselK) {
      return F.Times(F.C1D2, F.Gamma(mu), singular);
    }
    if (order.isPositive() || order.isInteger()) {
      // Y(-n,u) = (-1)^n*Y(n,u)
      IExpr sign = order.isPositive() ? F.CN1 : F.Negate(F.Power(F.CN1, mu));
      return F.Times(sign, F.Gamma(mu), F.Power(S.Pi, F.CN1), singular);
    }
    if (order.isFraction() && ((IFraction) order).denominator().equals(F.C2)) {
      // Cos(order*Pi) = 0: Y(order,u) = -J(-order,u)/Sin(order*Pi)
      return F.Times(F.CN1, F.Power(halfU, mu), F.Power(F.Gamma(F.Plus(mu, F.C1)), F.CN1),
          F.Power(F.Sin(F.Times(order, S.Pi)), F.CN1));
    }
    return F.Times(F.Cot(F.Times(order, S.Pi)), F.Power(halfU, order),
        F.Power(F.Gamma(F.Plus(order, F.C1)), F.CN1));
  }

  /**
   * The leading term of <code>BesselY/K(order, u)</code> for a real order and <code>u</code>
   * tending to <code>0</code> from below, with <code>v = -u</code>:
   * <code>K(a,u) = E^(-I*a*Pi)*K(a,v) - I*Pi*I(a,v) ~ E^(-I*a*Pi)*Gamma(a)/2*(2/v)^a</code> for
   * <code>a &gt; 0</code> and <code>~ -Log(v)</code> for <code>a == 0</code>;
   * <code>Y(n,u) = (-1)^n*Y(n,v) + 2*I*(-1)^n*J(n,v)</code> for an integer <code>n</code>.
   *
   * @return {@link F#NIL} for a non-real order or a <code>BesselY</code> of a non-integer order
   */
  private static IExpr besselSecondKindLeadingTermFromBelow(int id, IExpr order, IExpr u) {
    if (!order.isReal()) {
      return F.NIL;
    }
    final IExpr v = F.Negate(u);
    if (order.isZero()) {
      return id == ID.BesselY ? F.Times(F.C2, F.Power(S.Pi, F.CN1), F.Log(v)) : F.Negate(F.Log(v));
    }
    IExpr mu = order.isNegative() ? order.negate() : order;
    IExpr singular = F.Power(F.Times(F.C2, F.Power(v, F.CN1)), mu);
    if (id == ID.BesselK) {
      return F.Times(F.Exp(F.Times(F.CNI, mu, S.Pi)), F.C1D2, F.Gamma(mu), singular);
    }
    if (!order.isInteger()) {
      return F.NIL;
    }
    // Y(-n,v) = (-1)^n*Y(n,v) ~ -(-1)^n*Gamma(n)/Pi*(2/v)^n, and the factor (-1)^n from v = -u
    IExpr sign = order.isPositive() ? F.CN1 : F.Negate(F.Power(F.CN1, mu));
    return F.Times(sign, F.Power(F.CN1, mu), F.Gamma(mu), F.Power(S.Pi, F.CN1), singular);
  }

  /**
   * Whether the result is a value under a condition which never holds, as the product of
   * <code>ConditionalExpression(0, a&gt;1)</code> and <code>ConditionalExpression(0, a&lt;1)</code>
   * is: the limit is not known then.
   */
  /**
   * <code>BesselI(a,x)</code> and <code>BesselK(a,x)</code> replaced by the first
   * <code>terms</code> terms of their expansions at <code>Infinity</code>:
   * <code>E^x/Sqrt(2*Pi*x)*Sum((-1)^j*c(j)/x^j)</code> and
   * <code>Sqrt(Pi/(2*x))/E^x*Sum(c(j)/x^j)</code> with
   * <code>c(j) = Product(4*a^2-(2*i-1)^2, {i,1,j})/(j!*8^j)</code>.
   */
  private static IExpr besselExpansion(IExpr expr, IExpr x, int terms) {
    return F.subst(expr, y -> {
      if ((y.isAST(S.BesselI, 3) || y.isAST(S.BesselK, 3)) && y.second().equals(x)
          && y.first().isFree(x, true)) {
        final boolean isI = y.isAST(S.BesselI, 3);
        IExpr mu = F.Times(F.C4, F.Sqr(y.first()));
        IASTAppendable sum = F.PlusAlloc(terms);
        IExpr coefficient = F.C1;
        sum.append(F.C1);
        for (int j = 1; j < terms; j++) {
          coefficient = F.Times(coefficient, F.Subtract(mu, F.ZZ((2L * j - 1) * (2L * j - 1))),
              F.QQ(1, 8L * j));
          IExpr term = F.Times(coefficient, F.Power(x, F.ZZ(-j)));
          sum.append(isI && (j & 1) == 1 ? F.Negate(term) : term);
        }
        IExpr prefactor = isI ? F.Times(F.Exp(x), F.Power(F.Times(F.C2, S.Pi, x), F.CN1D2))
            : F.Times(F.Sqrt(F.Times(F.C1D2, S.Pi, F.Power(x, F.CN1))), F.Exp(F.Negate(x)));
        return F.Times(prefactor, sum);
      }
      return F.NIL;
    });
  }

  private static boolean hasContradictoryCondition(IExpr limit, EvalEngine engine) {
    return !limit.isFree(t -> t.isConditionalExpression()
        && engine.evalQuiet(F.unaryAST1(S.Reduce, t.second())).isFalse(), true);
  }

  /**
   * Test if the limit point is finite and <code>f</code> has an even root, a power with a fraction
   * exponent of even denominator, of an expression depending on the limit variable.
   *
   * @param f the function
   * @param rule the limit rule <code>x -&gt; x0</code>
   */
  private static boolean hasEvenRootAtFinitePoint(IExpr f, IAST rule) {
    return !rule.arg2().isDirectedInfinity()
        && rule.arg2().isFree(z -> z.isDirectedInfinity(), true)
        && f.hasEvenRootIn(rule.arg1());
  }

  /**
   * Whether the assumptions about the limit variable are wrong near the limit point, like
   * <code>x&gt;0</code> for <code>x-&gt;-Infinity</code>. They are about another <code>x</code>,
   * outside of the limit.
   */
  private static boolean isAssumedElsewhere(IAST rule, Direction direction, IExpr assumptions,
      EvalEngine engine) {
    final IExpr x = rule.arg1();
    if (!assumptions.isAST() || assumptions.isFree(x)) {
      return false;
    }
    final IExpr point = rule.arg2();
    final IExpr near;
    if (point.isInfinity()) {
      near = F.Greater(x, F.Power(F.C10, F.ZZ(100)));
    } else if (point.isNegativeInfinity()) {
      near = F.Less(x, F.Negate(F.Power(F.C10, F.ZZ(100))));
    } else if (point.isRealResult() && point.isNumericFunction(true)) {
      final IExpr epsilon = F.Power(F.C10, F.ZZ(-100));
      near = F.And(
          F.Greater(x, direction == Direction.FROM_ABOVE ? point : F.Subtract(point, epsilon)),
          F.Less(x, direction == Direction.FROM_BELOW ? point : F.Plus(point, epsilon)));
    } else {
      return false;
    }
    final IExpr refine =
        F.ternaryAST3(S.Refine, assumptions, near, F.Rule(S.Assumptions, S.True));
    return IAssumptions.with((IAssumptions) null, engine, () -> engine.evalQuiet(refine))
        .isFalse();
  }

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] option,
      final EvalEngine engine, IAST originalAST) {
    IExpr absDerivative = absDerivativeAsSign(ast, engine);
    if (absDerivative.isPresent()) {
      ast = ast.setAtCopy(1, engine.evaluate(absDerivative));
    }
    final IAST limit = ast;
    IExpr result = OptionArgs.withOptionAsGlobal(option[1],
        () -> evaluateLimit(limit, option, engine, originalAST));
    if (result.isPresent()
        && (!isWellFormedLimitValue(result) || hasDerivativeOfPart(result, limit.arg1()))) {
      return F.NIL;
    }
    if (result.isPresent() && ast.arg2().isRuleAST()) {
      IExpr point = ast.arg2().second();
      if (!point.isNumericFunction(true) && point.has(
          e -> e.isPower() && e.base().isPlus() && e.exponent().isFraction(), true)) {
        return collectRadicalPointValue(result, engine);
      }
    }
    return result;
  }

  /**
   * Whether the result has a derivative of <code>Re, Im, Conjugate</code> or <code>Arg</code> which
   * the function hasn't: these functions aren't differentiable, so that the value isn't known.
   */
  private static boolean hasDerivativeOfPart(IExpr result, IExpr function) {
    return result.has(
        e -> e.isAST1() && e.head().isAST(S.Derivative)
            && (e.first() == S.Re || e.first() == S.Im || e.first() == S.Conjugate
                || e.first() == S.Arg)
            && function.isFree(e, true),
        true);
  }

  /**
   * The function of a limit with <code>Abs'(u)</code> replaced by <code>Sign(u)</code>, for a
   * polynomial <code>u</code> in the limit variable with real coefficients: the variable moves along
   * the real line, where the derivative of <code>Abs(u)</code> is <code>Sign(u)</code>.
   *
   * @return {@link F#NIL} if there is no such derivative
   */
  private static @AllowNIL IExpr absDerivativeAsSign(IAST ast, EvalEngine engine) {
    if (!ast.arg2().isRuleAST() || !ast.arg2().first().isSymbol()) {
      return F.NIL;
    }
    final IExpr x = ast.arg2().first();
    final IExpr point = ast.arg2().second();
    if (!point.isRealResult() && !point.isInfinity() && !point.isNegativeInfinity()) {
      // off the real line the derivative of Abs(u) isn't Sign(u)
      return F.NIL;
    }
    for (int i = 3; i < ast.size(); i++) {
      IExpr option = ast.get(i);
      if (option.isRuleAST() && option.first() == S.Direction
          && !isRealDirection(option.second())) {
        return F.NIL;
      }
    }
    final IExpr absDerivative = F.unaryAST1(F.Derivative(F.C1), S.Abs);
    IExpr function = ast.arg1();
    if (function.has(S.D, true)) {
      // the derivative appears when D is evaluated
      function = engine.evaluate(function);
    }
    return F.subst(function, e -> {
      if (e.isAST1() && e.head().equals(absDerivative) && e.first().isPolynomial(F.List(x))
          && e.first().isFree(
              z -> z.isComplex() || z.isComplexNumeric() || z == S.I
                  || (z.isSymbol() && !z.equals(x) && !(z instanceof IBuiltInSymbol)),
              true)) {
        return F.Sign(e.first());
      }
      return F.NIL;
    });
  }

  /** A <code>Direction</code> value along the real line. */
  private static boolean isRealDirection(IExpr direction) {
    if (direction.isString()) {
      String name = direction.toString();
      return name.equals("FromAbove") || name.equals("FromBelow") || name.equals("TwoSided");
    }
    return direction == S.Reals || direction.isReal();
  }

  /**
   * <code>Limit(f, {x, y, ...} -> {a, b, ...})</code> or <code>Limit(f, {x, y, ...} -> a)</code>.
   */
  private static @AllowNIL IExpr jointLimit(IAST ast, IAST rule, IExpr[] option, IAST originalAST,
      EvalEngine engine) {
    final IAST variables = (IAST) rule.arg1();
    final int size = variables.argSize();
    final IAST points =
        rule.arg2().isList() ? (IAST) rule.arg2() : F.mapRange(0, size, i -> rule.arg2());
    if (size == 0 || points.argSize() != size) {
      // Limit specification `1` is not of the form x->x0.
      return Errors.printMessage(S.Limit, "lim", F.List(rule), engine);
    }
    for (int i = 1; i <= size; i++) {
      if (!variables.get(i).isSymbol() || variables.indexOf(variables.get(i)) != i) {
        // `1` is not a valid variable.
        return Errors.printMessage(S.Limit, "ivar", F.List(variables.get(i)), engine);
      }
    }
    if (size == 1) {
      IASTMutable limit = originalAST.copy();
      limit.set(2, F.Rule(variables.arg1(), points.arg1()));
      return limit;
    }
    final IExpr direction = option[0];
    final int side;
    if (direction.isOne() || direction.isString("FromBelow")) {
      side = -1;
    } else if (direction.isMinusOne() || direction.isString("FromAbove")) {
      side = 1;
    } else if (direction == S.Automatic || direction == S.Reals || direction.isString("TwoSided")) {
      side = 0;
    } else {
      return F.NIL;
    }
    return JointLimit.limit(ast.arg1(), variables, points, side, engine);
  }

  /** The most summands tested in {@link #isOscillatingSum}. */
  private static final int MAX_OSCILLATING_SUMMANDS = 20;

  /**
   * Whether the expanded <code>expr</code> is a sum of terms which converge and of exactly one
   * which has no limit, like <code>(3^n+(-3)^n)/3^n</code>: then the sum has none, too. With two
   * such terms the oscillations may cancel.
   */
  private static boolean isOscillatingSum(IExpr expr, IAST rule, EvalEngine engine) {
    final IExpr x = rule.arg1();
    if (!expr.isNumericFunction(x) || !expr.has(e -> e.isFunctionID(ID.Sin, ID.Cos)
        || isNegativeExponential(e, x), false)) {
      return false;
    }
    final IExpr expanded = engine.evalQuiet(F.Expand(expr));
    if (!expanded.isPlus() || expanded.argSize() > MAX_OSCILLATING_SUMMANDS) {
      return false;
    }
    boolean oscillates = false;
    for (IExpr term : (IAST) expanded) {
      final IExpr limit = engine.evalQuiet(F.Limit(term, rule));
      if (limit.isIndeterminate()) {
        if (oscillates) {
          return false;
        }
        oscillates = true;
      } else if (!limit.isNumericFunction(true) || !limit.isSpecialsFree()) {
        return false;
      }
    }
    return oscillates;
  }

  private @AllowNIL IExpr evaluateLimit(final IAST ast, final IExpr[] option, final EvalEngine engine,
      IAST originalAST) {

    IExpr arg1 = ast.arg1();
    IExpr arg2 = ast.arg2();
    if (arg2.isList() && ((IAST) arg2).forAll(r -> r.isRuleAST())) {
      // the nested limit: the last rule is taken first
      IAST rules = (IAST) arg2;
      IExpr result = arg1;
      for (int i = rules.argSize(); i >= 1; i--) {
        IASTMutable limit = originalAST.copy();
        limit.set(1, result);
        limit.set(2, rules.get(i));
        result = engine.evaluate(limit);
        if (!result.isFree(S.Limit, true)) {
          return F.NIL;
        }
      }
      return result;
    }
    if (!arg2.isRuleAST()) {
      // Limit specification `1` is not of the form x->x0.
      return Errors.printMessage(S.Limit, "lim", F.List(arg2), engine);
    }
    if (arg2.second().isComplexInfinity() && arg2.first().isSymbol() && !arg1.isList()) {
      // x == 1/t for t -> 0 in all directions of the complex plane
      final ISymbol t = F.Dummy("t");
      final IExpr reciprocal = engine.evalQuiet(
          F.Together(F.subst(arg1, arg2.first(), F.Power(t, F.CN1))));
      final IExpr value = complexDirectionLimit(reciprocal, F.Rule(t, F.C0), S.Complexes, engine);
      if (value.isPresent() && value.isFree(t, true)) {
        return value;
      }
    }
    if (arg2.first().isList()) {
      return jointLimit(ast, (IAST) arg2, option, originalAST, engine);
    }
    IAST rule = (IAST) arg2;
    if (!(rule.arg1().isSymbol())) {
      // `1` is not a valid variable.
      return Errors.printMessage(S.Limit, "ivar", F.List(arg2), engine);
    }
    if (arg1 instanceof ASTSeriesData && ((ASTSeriesData) arg1).arg1().equals(rule.arg1())
        && ((ASTSeriesData) arg1).arg2().equals(rule.arg2())) {
      // the first terms decide where the order term vanishes
      final ASTSeriesData series = (ASTSeriesData) arg1;
      return series.truncateOrder() > 0
          ? originalAST.setAtCopy(1, series.normal(false))
          : F.NIL;
    }
    if (arg1.isList()) {
      return arg1.mapThread(ast, 1);
    }
    if (arg1.isSparseArray()) {
      return ((SparseArrayExpr) arg1).map(element -> {
        IASTMutable limit = originalAST.copy();
        limit.set(1, element);
        return engine.evaluate(limit);
      });
    }
    boolean numericMode = engine.isNumericMode();
    IAssumptions oldAssumptions = engine.getAssumptions();
    final int builtinDepth = LIMIT_BUILTIN_DEPTH.get().intValue();
    try {
      LIMIT_BUILTIN_DEPTH.set(Integer.valueOf(builtinDepth + 1));
      if (builtinDepth == 0) {
        // fresh user-level Limit call: assumptions may differ from the previous call and the
        // sign cache is also fed outside Gruntz runs - start clean (see clearSessionCaches)
        LimitGruntz.clearSessionCaches();
        SUB_CONDITIONS.get().clear();
      }
      engine.setNumericMode(false);
      Direction direction = Direction.TWO_SIDED; // no direction as default

      // final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
      IExpr directionOption = option[0];
      if (directionOption.isPresent()) {
        if (directionOption.isOne() || directionOption.isString("FromBelow")) {
          direction = Direction.FROM_BELOW;
        } else if (directionOption.isMinusOne() || directionOption.isString("FromAbove")) {
          direction = Direction.FROM_ABOVE;
        } else if (directionOption == S.Automatic || directionOption == S.Reals
            || directionOption.isString("TwoSided")) {
          direction = Direction.TWO_SIDED;
        } else if (directionOption.isReal() && !directionOption.isZero()) {
          // only the sign of the number counts
          direction = directionOption.isPositive() ? Direction.FROM_BELOW : Direction.FROM_ABOVE;
        } else if (directionOption.isNumber() || directionOption == S.Complexes) {
          return complexDirectionLimit(arg1, rule, directionOption, engine);
        } else {
          // Value of `1` should be a number, Reals, Complexes, FromAbove, FromBelow, TwoSided
          // or a list of these.
          return Errors.printMessage(S.Limit, "ldir", F.List(ast.arg3()), engine);
        }
      } else {
        // Value of `1` should be a number, Reals, Complexes, FromAbove, FromBelow, TwoSided or
        // a list of these.
        return Errors.printMessage(S.Limit, "ldir", F.List(S.Null), engine);
      }

      IExpr assumptionOption = option[1];
      // IExpr generateConditionOption = option[2];

      // the option replaces the assumptions of an enclosing Assuming()
      final IExpr assumptionExpr = OptionArgs.determineAssumptions(assumptionOption);
      if (isAssumedElsewhere(rule, direction, assumptionExpr, engine)) {
        final ISymbol dummy = F.Dummy("t");
        final IASTMutable limit = originalAST.copy();
        limit.set(1, F.subst(arg1, rule.arg1(), dummy));
        limit.set(2, rule.setAtCopy(1, dummy));
        final IExpr value = engine.evaluate(limit);
        return value.isFree(dummy) ? value : F.NIL;
      }
      engine.setAssumptions(IAssumptions.extend(oldAssumptions, assumptionExpr));

      if (rule.arg2().isInfinity() && engine.getAssumptions() != null
          && decaysUnderAssumptions(arg1, rule.arg1(), engine)) {
        return F.C0;
      }
      if (isCondition(arg1) && !arg1.isFree(rule.arg1(), true)) {
        return conditionLimit(arg1,
            new LimitData((ISymbol) rule.arg1(), rule.arg2(), rule, direction), engine);
      }

      if (rule.arg2().isInfinity() || rule.arg2().isNegativeInfinity()
          || rule.arg2().isRealResult()) {
        final IExpr real = onRealApproach(arg1, (ISymbol) rule.arg1(), rule.arg2(), engine);
        if (real.isPresent()) {
          arg1 = real;
          if (arg1.isFree(rule.arg1(), true)) {
            return arg1;
          }
        }
        if (rule.arg2().isDirectedInfinity()
            && hasTurningPower(arg1, (ISymbol) rule.arg1(), rule.arg2(), engine)) {
          return F.NIL;
        }
      }

      IExpr withoutZeros = withoutHiddenZeros(arg1, engine);
      if (withoutZeros != arg1) {
        arg1 = engine.evalQuiet(withoutZeros);
        if (arg1.isFree(rule.arg1(), true)) {
          return arg1;
        }
      }

      // 0^g jumps between 0, 0^0 and ComplexInfinity with the sign of g, Infinity^g and
      // E^(Infinity*g) between 0 and Infinity: substituting the limit of g into it, or reading it
      // as E^(g*Log(0)), is no limit
      final IExpr limitVariableOfPowers = rule.arg1();
      if (limitVariableOfPowers.isSymbol() && arg1.has(
          x -> degeneratePowerExponent(x, (ISymbol) limitVariableOfPowers).isPresent(), true)) {
        if (direction == Direction.TWO_SIDED && !rule.arg2().isDirectedInfinity()) {
          IExpr below = engine.evalQuiet(F.Limit(arg1, rule, F.Rule(S.Direction, F.C1)));
          IExpr above = engine.evalQuiet(F.Limit(arg1, rule, F.Rule(S.Direction, F.CN1)));
          if (!below.isFree(S.Limit, true) || !above.isFree(S.Limit, true)) {
            return F.NIL;
          }
          return below.equals(above) ? above : S.Indeterminate;
        }
        IExpr zeroPowers = zeroBasePowers(arg1,
            new LimitData((ISymbol) limitVariableOfPowers, rule.arg2(), rule, direction), engine);
        if (zeroPowers.isPresent()) {
          arg1 = engine.evalQuiet(zeroPowers);
          if (arg1.isFree(limitVariableOfPowers, true)) {
            return arg1;
          }
        }
      }

      // ExpIntegralE(n, u) and Gamma(-n, u) with u -> 0: their logarithm and pole written out, the
      // rest by the power series, and Gamma(a, u) for a non-integer a by its Puiseux series. The
      // limit is used if two lengths of the series agree
      if (rule.arg1().isSymbol()
          && arg1.has(x -> isIntegerExpIntegral(x) || isFractionalIncompleteGamma(x), true)) {
        IExpr shorter = expIntegralsAtZero(arg1, rule, 6, engine);
        if (shorter.isPresent()) {
          IExpr first = engine.evalQuiet(F.Limit(shorter, rule, F.Rule(S.Direction, directionOption)));
          if (first.isFree(S.Limit, true) && first.isIndeterminateFree()) {
            IExpr longer = expIntegralsAtZero(arg1, rule, 8, engine);
            if (first.equals(engine
                .evalQuiet(F.Limit(longer, rule, F.Rule(S.Direction, directionOption))))) {
              return first;
            }
          }
        }
      }

      // Sqrt(f^2) is Abs(f) - normalize it first so that the Abs rewrite below resolves the
      // branch per direction instead of the series silently picking the positive one
      IExpr normalized = normalizeSqrtOfSquare(arg1, rule.arg1());
      if (normalized.isPresent()) {
        arg1 = normalized;
      }
      // The two sides of a point can take different branches of an even root. If both one-sided
      // limits are found, they decide the two-sided one.
      // the same for the exponential integrals: Ei(x)-Log(x) is real only on one side of 0
      if (direction == Direction.TWO_SIDED && builtinDepth == 0
          && (hasEvenRootAtFinitePoint(arg1, rule) || hasCutAtFinitePoint(arg1, rule, engine)
              || (!rule.arg2().isDirectedInfinity()
                  && arg1.has(x -> x.isAST(S.ExpIntegralEi, 2) || isIntegerExpIntegral(x), true)))) {
        IExpr fromBelow = engine.evalQuiet(F.Limit(arg1, rule, F.Rule(S.Direction, F.C1)));
        if (fromBelow.isFree(S.Limit, true) && !fromBelow.isConditionalExpression()) {
          IExpr fromAbove = engine.evalQuiet(F.Limit(arg1, rule, F.Rule(S.Direction, F.CN1)));
          if (fromAbove.isFree(S.Limit, true) && !fromAbove.isConditionalExpression()) {
            if (fromBelow.equals(fromAbove)) {
              return fromAbove;
            }
            if (fromBelow.isIndeterminateFree() && fromAbove.isIndeterminateFree()
                && (fromBelow.isNumber() || fromBelow.isDirectedInfinity()
                    || fromBelow.isNumericFunction(true))
                && (fromAbove.isNumber() || fromAbove.isDirectedInfinity()
                    || fromAbove.isNumericFunction(true))
                && !engine.evalQuiet(F.PossibleZeroQ(F.Subtract(fromBelow, fromAbove))).isTrue()) {
              return S.Indeterminate;
            }
          }
        }
      }

      // An even root takes its branch from the side of the approach, and the expansions take the
      // one of the right side: a limit from below is taken as the limit from above of the
      // function mirrored at the point.
      if (direction == Direction.FROM_BELOW && hasEvenRootAtFinitePoint(arg1, rule)) {
        IExpr mirrored = engine.evalQuiet(F.subst(arg1, rule.arg1(),
            F.Subtract(F.Times(F.C2, rule.arg2()), rule.arg1())));
        if (mirrored.isPresent() && mirrored.isIndeterminateFree()) {
          arg1 = mirrored;
          direction = Direction.FROM_ABOVE;
        }
      }

      if (rule.arg2().isInfinity() && arg1.has(y -> y.isAST(S.PolyLog, 3), true)) {
        IExpr inverted = invertedPolyLog(arg1, rule.arg1(), engine);
        if (inverted.isPresent()) {
          arg1 = inverted;
        }
      }

      // A step function of the variable at a symbolic point which is assumed to be an integer:
      // the point is a jump, and the direction decides the value.
      if (direction != Direction.TWO_SIDED && !rule.arg2().isNumber()
          && rule.arg2().isFree(z -> z.isDirectedInfinity(), true) && rule.arg2().isIntegerResult()
          && arg1.has(
              y -> y.isFunctionID(ID.Floor, ID.Ceiling, ID.FractionalPart, ID.IntegerPart), true)) {
        final IExpr limitVariable = rule.arg1();
        final IExpr point = rule.arg2();
        final boolean above = direction == Direction.FROM_ABOVE;
        final IExpr floor = above ? point : F.Subtract(point, F.C1);
        final IExpr ceiling = above ? F.Plus(point, F.C1) : point;
        IExpr stepped = F.subst(arg1, y -> {
          if (y.isAST1() && y.first().equals(limitVariable)) {
            if (y.isAST(S.Floor, 2)) {
              return floor;
            }
            if (y.isAST(S.Ceiling, 2)) {
              return ceiling;
            }
            if (y.isAST(S.IntegerPart, 2) || y.isAST(S.FractionalPart, 2)) {
              // truncation is towards zero
              IExpr integerPart = point.isPositiveResult() ? floor
                  : point.isNegativeResult() ? ceiling
                      // the two cases differ on one side of zero only
                      : above ? F.Piecewise(F.List(F.List(ceiling, F.Less(point, F.C0))), floor)
                          : F.Piecewise(F.List(F.List(floor, F.Greater(point, F.C0))), ceiling);
              if (y.isAST(S.IntegerPart, 2)) {
                return integerPart;
              }
              if (integerPart.isAST(S.Piecewise)) {
                return above ? F.Piecewise(F.List(F.List(F.CN1, F.Less(point, F.C0))), F.C0)
                    : F.Piecewise(F.List(F.List(F.C1, F.Greater(point, F.C0))), F.C0);
              }
              return F.Subtract(point, integerPart);
            }
          }
          return F.NIL;
        });
        if (stepped.isPresent()) {
          arg1 = engine.evaluate(stepped);
        }
      }

      IExpr besselFactors = besselFactorAsymptotics(arg1, rule.arg1(), rule.arg2(), direction);
      if (besselFactors.isPresent()) {
        arg1 = engine.evaluate(besselFactors);
      }
      if (rule.arg2().isInfinity() && !BESSEL_EXPANSION.get().booleanValue()
          && arg1.has(y -> (y.isAST(S.BesselI, 3) || y.isAST(S.BesselK, 3))
              && y.second().equals(rule.arg1()) && y.first().isFree(rule.arg1(), true), true)) {
        // inside of a sum the leading term is not enough: the limit is taken with two truncations
        // of the expansion at Infinity, and used if they agree
        BESSEL_EXPANSION.set(Boolean.TRUE);
        try {
          IExpr shorter = engine.evalQuiet(F.Limit(besselExpansion(arg1, rule.arg1(), 3), rule));
          if (shorter.isFree(S.Limit, true) && shorter.isIndeterminateFree()
              && shorter.isFree(rule.arg1(), true) && !shorter.isConditionalExpression()) {
            IExpr longer = engine.evalQuiet(F.Limit(besselExpansion(arg1, rule.arg1(), 4), rule));
            if (shorter.equals(longer)) {
              return shorter;
            }
          }
        } finally {
          BESSEL_EXPANSION.set(Boolean.FALSE);
        }
      }

      // Abs of a complex valued argument has no sign to decide; it is the root of the sum of the
      // squares of the real and the imaginary part
      if (arg1.has(S.Abs, true)) {
        final IExpr limitVariable = rule.arg1();
        final boolean[] undecided = new boolean[] {false};
        IExpr expanded = F.subst(arg1, y -> {
          if (y.isAST(S.Abs, 2) && !y.first().isFree(limitVariable, true)
              && !y.first().isFree(z -> z == S.I || z.isComplex() || z.isComplexNumeric(), true)) {
            IAST parameters = new VariablesSet(y.first()).getVarList();
            IASTAppendable complexParameters = F.ListAlloc();
            for (int i = 1; i < parameters.size(); i++) {
              if (!parameters.get(i).equals(limitVariable) && !parameters.get(i).isRealResult()) {
                // not known to be real: its real and imaginary part stay in the result
                complexParameters.append(parameters.get(i));
              }
            }
            IExpr modulus =
                engine.evaluate(F.binaryAST2(S.ComplexExpand, y, complexParameters));
            if (modulus.isFree(S.Abs, true)) {
              return modulus;
            }
            undecided[0] = true;
          }
          return F.NIL;
        });
        if (undecided[0]) {
          return F.NIL;
        }
        if (expanded.isPresent()) {
          arg1 = expanded;
        }
      }
      // RealAbs is the real valued twin of Abs which substAbs() and the derivative of Abs
      // produce, so it has to reach the same rewrite - rewriteAbsForDirection handles both heads
      if (arg1.has(S.Abs, true) || arg1.has(S.RealAbs, true)) {
        IExpr rewritten = rewriteAbsForDirection(arg1, rule.arg1(), direction, rule.arg2(), engine);
        if (rewritten.isPresent()) {
          // Compute the limit on the rewritten expression (without Abs)
          arg1 = rewritten;
        }
      }

      if (arg1.has(S.Surd, true)) {
        IExpr rewritten =
            rewriteSurdForDirection(arg1, rule.arg1(), direction, rule.arg2(), engine);
        if (rewritten.isPresent()) {
          arg1 = rewritten;
        }
      }

      // Top-level algebraic simplification: cancel a rational expression like
      // (x^2-a^2)/(x-a) -> x+a so that 0/0 forms at a finite (possibly symbolic)
      // limit point are reduced to a polynomial whose limit can be taken by
      // direct substitution. This runs exactly once per top-level Limit call.
      if (arg1.isTimes() && arg1.leafCount() < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT
          && !arg1.isFree(rule.arg1())) {
        boolean hasDenominator = ((IAST) arg1).exists(x -> x.isPower() && x.exponent().isInteger()
            && x.exponent().isNegative() && !x.base().isFree(rule.arg1()));
        if (hasDenominator) {
          IExpr cancelled = engine.evalQuiet(F.Cancel(arg1));
          if (cancelled.isPresent() && !cancelled.isIndeterminate()
              && cancelled.leafCount() < arg1.leafCount()) {
            arg1 = cancelled;
          }
        }
      }

      ISymbol limitVar = (ISymbol) rule.arg1();
      IExpr limitPoint = rule.arg2();
      // A sum of bounded oscillations has an accumulation RANGE, not a limit. It is resolved at
      // the builtin boundary and returned directly: the answer is an Interval, and the
      // toAccumBoundsIndeterminate() call below (rightly) collapses every Interval that reaches
      // it to Indeterminate.
      if (limitPoint.isInfinity() || limitPoint.isNegativeInfinity()) {
        final IExpr cancelled = sineDifferenceLimit(arg1,
            new LimitData(limitVar, limitPoint, rule, direction), engine);
        if (cancelled.isPresent()) {
          return cancelled;
        }
      }
      if (arg1.isPlus() && limitPoint.isInfinity()
          && arg1.exists(term -> term.isNumericFunction(true))
          && arg1.has(term -> isNegativeExponential(term, limitVar), true)) {
        // -1+(-1)^k*f(k): the sign keeps the constant from being split off below
        final IASTAppendable constants = F.PlusAlloc(2);
        final IASTAppendable others = F.PlusAlloc(arg1.argSize());
        ((IAST) arg1).forEach(
            term -> (term.isNumericFunction(true) ? constants : others).append(term));
        final IExpr limit = engine.evalQuiet(F.Limit(others.oneIdentity0(), rule));
        if (limit.isPresent() && limit.isFree(S.Limit, true) && limit.isFree(limitVar, true)) {
          return limit.isIndeterminate() ? limit : engine.evaluate(F.Plus(constants, limit));
        }
      }
      IExpr envelope = hit(Strategy.OSC_ENVELOPE, oscillatingEnvelope(arg1, rule, direction, engine));
      if (envelope.isPresent()) {
        return envelope;
      }

      if (limitPoint.isDirectedInfinity() && arg1.isPower() && arg1.exponent().isReal()
          && !arg1.exponent().isZero()
          && signOfRange(boundedRange(arg1.base(), limitVar)) > 0
          && (engine.evalQuiet(F.Limit(arg1.base(), rule)).isIndeterminate()
              || isOscillatingSum(arg1.base(), rule, engine))) {
        // a power of a base between two positive numbers has a limit only if the base has one
        return S.Indeterminate;
      }

      boolean unconfirmed = false;
      if (limitPoint.isDirectedInfinity()) {
        final IExpr atInfinity = LimitAtInfinity.limit(arg1, rule, assumptionExpr, engine);
        unconfirmed = atInfinity == S.$Failed;
        if (atInfinity.isPresent() && !unconfirmed) {
          return atInfinity;
        }
      }

      if (arg1.has(e -> isHankel(e) && !e.isFree(limitVar), true)) {
        final IExpr sum = engine.evalQuiet(F.Expand(F.subst(arg1, e -> isHankel(e)
            ? F.Plus(F.BesselJ(e.first(), e.second()),
                F.Times(e.isAST(S.HankelH1, 3) ? F.CI : F.CNI, F.BesselY(e.first(), e.second())))
            : F.NIL)));
        IExpr value = F.NIL;
        if (sum.isPlus()) {
          value = engine.evalQuiet(((IAST) sum).map(term -> ast.setAtCopy(1, term), 1));
        }
        if (value.isNIL() || !isFiniteLimit(value)) {
          value = engine.evalQuiet(ast.setAtCopy(1, sum));
        }
        return value.isFree(S.Limit, true) && value.isIndeterminateFree() ? value : F.NIL;
      }

      IExpr temp;
      if (unconfirmed) {
        final IExpr function = arg1;
        final IAST limitRule = rule;
        final Direction limitDirection = direction;
        temp = TimeLimits.callOrNil(engine,
            () -> evaluateLimit(function, limitRule, limitDirection, engine), UNCONFIRMED_MILLIS);
        if (!LimitAtInfinity.isConfirmed(arg1, rule, temp, engine)) {
          return F.NIL;
        }
      } else {
        temp = evaluateLimit(arg1, rule, direction, engine);
      }
      if ((temp.isNIL() || temp.isIndeterminate()) && limitPoint.isFree(S.DirectedInfinity)
          && !limitPoint.isInfinity() && !limitPoint.isNegativeInfinity()
          && arg1.has(p -> p.isPower() && p.exponent().isFraction(), true)) {
        // A finite-point limit of a radical expression that the machinery could not reduce
        // (Sqrt of a perfect-square product, or a 0*Infinity Sqrt product): retry via
        // PowerExpand(+Together), numerically confirmed against the original body.
        IExpr radical =
            finiteRadicalLimitRetry(arg1, rule, limitVar, limitPoint, direction, engine);
        if (radical.isPresent()) {
          return hit(Strategy.RADICAL_RETRY, radical);
        }
      }
      if (builtinDepth == 0 && (temp.isNIL() || !temp.isFree(S.Limit, true))
          && limitPoint.isInfinity()
          && arg1.has(e -> e.isAST(S.Erf, 2) && !e.first().isFree(limitVar, true), true)) {
        // Erf(u) == 1-Erfc(u), whose difference to 1 has an asymptotic form
        final IExpr complement = engine.evalQuiet(F.subst(arg1,
            e -> e.isAST(S.Erf, 2) && !e.first().isFree(limitVar, true)
                && engine.evalQuiet(F.Limit(e.first(), rule)).isInfinity()
                    ? F.Subtract(F.C1, F.Erfc(e.first()))
                    : F.NIL));
        if (!complement.equals(arg1) && complement.isFree(S.Erf, true)) {
          final IExpr value = engine.evalQuiet(F.Limit(complement, rule));
          if (value.isFree(S.Limit, true) && value.isIndeterminateFree()) {
            return value;
          }
        }
      }
      if (builtinDepth == 0 && limitPoint.isDirectedInfinity()
          && (temp.isNIL() || !temp.isFree(S.Limit, true))
          && isOscillatingSum(arg1, rule, engine)) {
        return S.Indeterminate;
      }
      if (temp.isPresent()) {
        // A RESOLVED limit must not surface machinery-internal symbols: series/Taylor
        // helpers substitute Dummy("y")-style variables and a partially aborted evaluation
        // can leak them into an otherwise definite result (observed: a Gamma-difference
        // tower "resolving" to Infinity*y). A free symbol of the result that does not
        // occur in the input marks such junk - stay unevaluated instead. Results still
        // containing Limit are exempt: a returned (possibly variable-renamed) Limit shell
        // is the engine's re-entry mechanism, not an adopted answer.
        boolean leakedSymbol = false;
        if (temp.isFree(S.Limit, true)) {
          java.util.Set<IExpr> allowedVars = new VariablesSet(ast).toSet();
          for (IExpr resultVar : new VariablesSet(temp).toSet()) {
            if (!allowedVars.contains(resultVar)) {
              if (DEBUG) {
                System.out.println("LEAK-GUARD input=" + ast + " raw=" + temp + " leakedVar="
                    + resultVar + " allowed=" + allowedVars);
              }
              count(Strategy.LEAK_GUARD);
              leakedSymbol = true;
              break;
            }
          }
        }
        if (temp.isConditionalExpression() && temp.first().isIndeterminate()
            && !CONDITION_RETRY.get().booleanValue()) {
          // a factor has its limit under a condition only: take the whole limit under it
          CONDITION_RETRY.set(Boolean.TRUE);
          try {
            IExpr condition = temp.second();
            IExpr assumed = assumptionExpr.isPresent() && assumptionExpr.isAST()
                ? F.And(assumptionExpr, condition)
                : condition;
            // what was found without the condition must not be reused
            LimitGruntz.clearSessionCaches();
            IExpr conditional = engine.evalQuiet(F.ast(new IExpr[] {ast.arg1(), rule,
                F.Rule(S.Direction, directionOption), F.Rule(S.Assumptions, assumed)}, S.Limit));
            if (conditional.isFree(S.Limit, true) && conditional.isIndeterminateFree()
                && !conditional.isConditionalExpression()
                && conditional.isFree(S.DirectedInfinity, true)) {
              return F.ConditionalExpression(conditional, condition);
            }
          } finally {
            CONDITION_RETRY.set(Boolean.FALSE);
          }
        }
        if (builtinDepth == 0 && temp.isZero() && !SUB_CONDITIONS.get().isEmpty()) {
          // a 0 which swallowed a factor that is 0 under a condition only
          IASTAppendable and = F.ast(S.And);
          for (IExpr condition : SUB_CONDITIONS.get()) {
            IExpr decided = engine.evalQuiet(condition);
            if (decided.isFalse()) {
              and = F.NIL;
              break;
            }
            if (!decided.isTrue()) {
              and.append(condition);
            }
          }
          if (and.isPresent() && and.argSize() > 0) {
            IExpr condition = and.oneIdentity1();
            if (!engine.evalQuiet(F.unaryAST1(S.Reduce, condition)).isFalse()) {
              return F.ConditionalExpression(F.C0, condition);
            }
          }
        }
        if (!leakedSymbol && !hasContradictoryCondition(temp, engine)
            // "Indeterminate under a condition" is the failure of a strategy, not a limit
            && temp.isFree(t -> t.isConditionalExpression() && t.first().isIndeterminate(), true)
            // 0*ExpIntegralE(n, 0) with an unknown order is the 0 which is refused here
            && !(temp.isZero() && hasUndecidedPole(arg1, rule, true, engine))) {
          if (assumptionExpr.isPresent() && assumptionExpr.isAST()
              && ((temp.isTimes() && temp.first().isDirectedInfinity())
                  || temp.has(t -> t.isAST(S.Sign, 2) || t.isAST(S.Abs, 2), true))) {
            // the direction Sign(a)/Sign(b) or a*b of an infinite limit, decided by the assumptions
            IExpr refined = engine.evalQuiet(F.Refine(temp, assumptionExpr));
            if (refined.isPresent() && refined.isFree(S.Refine, true)) {
              temp = refined;
            }
          }
          return IntervalSym.toAccumBoundsIndeterminate(temp);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(S.Limit, rex);
    } catch (StackOverflowError soe) {
      // Gamma-tower shapes (Limit(E^Gamma(x)/Gamma(x))) drive mutually recursive heuristic
      // corridors - L'Hopital derivatives, the mrv rewrite, E^(Plus) auto-Expand - through
      // raw Java recursions that no engine recursion limit observes. Recover at the builtin
      // boundary (the per-frame finally blocks have unwound the engine state) and leave the
      // Limit unevaluated; the background worker path (EvalControlledCallable) already
      // recovers from StackOverflowError the same way.
      Errors.printMessage(S.Limit, "error",
          F.List("StackOverflowError in Limit evaluation - expression stays unevaluated"), engine);
    } finally {
      LIMIT_BUILTIN_DEPTH.set(Integer.valueOf(builtinDepth));
      engine.setNumericMode(numericMode);
      engine.setAssumptions(oldAssumptions);
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.NHOLDALL);
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {S.Direction, S.Assumptions, S.GenerateConditions}, //
        new IExpr[] {S.Reals, S.$Assumptions, S.Automatic});
    super.setUp(newSymbol);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
