package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.Limit.Direction;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;
import org.matheclipse.core.reflection.system.Limit.LimitData;
import jakarta.annotation.Nullable;

/**
 * The Gruntz algorithm for limits at <code>+Infinity</code> (Dominik Gruntz, <i>On Computing Limits
 * in a Symbolic Manipulation System</i>, ETH 1996): determine the set of most rapidly varying
 * subexpressions (mrv), rewrite them in a common decay variable <code>w -&gt; 0+</code>, and read
 * the limit off the leading term of the w-series.
 *
 * <p>
 * Used by {@link Limit} as the rigorous fallback (and, for a few shapes that starve the heuristics,
 * consulted first). All limits are transformed to <code>x -&gt; +Infinity</code> on entry - see
 * {@link #evaluateLimit}.
 */
public class LimitGruntz {

  private LimitGruntz() {
    // static helper class
  }

  /** Debug output for the Gruntz machinery - shared switch with {@link Limit#DEBUG}. */
  private static final boolean DEBUG = Limit.DEBUG;

  private static IExpr evalLimitQuiet(IExpr expr, LimitData data) {
    return Limit.evalLimitQuiet(expr, data);
  }

  private static IExpr logExpand(IExpr arg) {
    return Limit.logExpand(arg);
  }

  private static boolean divergesAtInfinity(IExpr expr, ISymbol x) {
    return Limit.divergesAtInfinity(expr, x);
  }

  private static IExpr digammaTailArg(IExpr z, ISymbol x, EvalEngine engine) {
    return Limit.digammaTailArg(z, x, engine);
  }

  private static IExpr digammaPrincipalArg(IExpr z, IExpr rawArg, ISymbol x, EvalEngine engine) {
    return Limit.digammaPrincipalArg(z, rawArg, x, engine);
  }

  /**
   * The per-thread state of the Gruntz machinery: the recursion depths that used to live in five
   * separate ThreadLocals, the series-expansion flag, and the two memoization caches. One object
   * per thread, reset at the true top-level entry of the Limit builtin - having every piece of
   * cross-cutting state in one place is what makes the reset story auditable.
   */
  private static final class RunState {
    /** How deep the Gruntz algorithm has recursed from external Limit fallbacks. */
    int gruntzDepth;

    /**
     * True while {@link #evalGruntz} runs its own series expansion. ASTSeriesData.taylorSeries
     * computes coefficients through engine-level Limit calls; letting those re-enter the Gruntz
     * algorithm builds a mutually recursive evalGruntz/taylorSeries tree whose combinatorial cost
     * grinds for minutes (observed on GoldenRatio-power and Sin(n*poly) inputs). Inner coefficient
     * limits may use the ordinary heuristics - just never a nested Gruntz run.
     */
    boolean inSeries;

    /** Nesting cap counter for the Gruntz-internal exponent-limit in the mrv Power cases. */
    int mrvExpDepth;

    /** The exponents of the powers in the current expression whose limit depends on a parameter. */
    Set<IExpr> undecidedExponents = new HashSet<>();

    /** Nesting cap counter for the Gruntz-internal comparison limit in {@link #compareGrowth}. */
    int compareGrowthDepth;

    /** Nesting cap counter for the comparability-coefficient limit in {@link #rewrite}. */
    int rewriteRatioDepth;

    /** The lists <code>{element, w}</code> of mrv elements which {@link #rewrite} works on. */
    final Set<IExpr> rewriteElements = new HashSet<>();

    /**
     * Memoizes {@link #compareGrowth} within one user-level Limit call. The growth comparison of a
     * pair (f, g) as x -> Infinity is a pure function of the pair, but mrv-set construction
     * re-derives the same comparisons dozens of times and each heuristic ratio-limit costs seconds
     * (observed: thesis 8.14's tower ratio recomputed 12+ times at ~1-4s each = the whole budget).
     * Keyed on the printed form, NOT the IExpr: the mrv/rewrite passes mint a fresh {@code Dummy}
     * variable each time, so structurally-identical terms are not {@code .equals()} - only their
     * printed form is stable. That is sound because the comparison is intrinsic (always "as the
     * variable -> +Infinity", direction-independent), so equal printed forms always mean equal
     * growth comparisons - and the variable prefixes the key. Cleared by
     * {@link #clearSessionCaches()} so it never grows unbounded across a session.
     */
    final Map<String, Integer> compareGrowthCache = new HashMap<>();

    /**
     * Memoizes {@link #signInf} within one user-level Limit call, same rationale and printed-form
     * keying as {@link #compareGrowthCache}. Definitive results (+1/0/-1) are cached
     * unconditionally; an "unknown" is cached tagged with the tier that failed to resolve it
     * ({@link #UNKNOWN_SHALLOW} / {@link #UNKNOWN_DEEP}) and is only served back to that same tier
     * - the other tier resolves through different means (heuristic limits vs numeric sampling) and
     * may succeed where this one failed.
     */
    final Map<String, Integer> signInfCache = new HashMap<>();

    /**
     * Memoizes the comparability coefficients <code>c = lim f/g</code> of {@link #rewrite}, keyed
     * like {@link #signInfCache} (variable-prefixed printed form). The two-sided split and the
     * several Gruntz attempts of one user call re-derive identical ratios; only clean adopted
     * values are stored.
     */
    final Map<String, IExpr> rewriteRatioCache = new HashMap<>();

    /**
     * Memoizes {@link #evalGruntz} within one user-level Limit call, keyed like
     * {@link #compareGrowthCache} on the variable-prefixed printed form.
     *
     * <p>
     * The recursion re-derives the same sub-limits enormously often: the mrv rewrite of one branch
     * produces the same normalized subexpression as another, and each of those runs a full Gruntz
     * evaluation of its own. Measured on <code>Limit(E^Gamma(x)/Gamma(x), x -&gt; Infinity)</code>:
     * <b>153,493 moveUp calls for 283 distinct subproblems</b>, <code>u -&gt; E^u</code> alone
     * 52,384 times. That is what made the limit look like a hang rather than a slow computation.
     *
     * <p>
     * The depth is stored with the result because {@link #evalGruntz} bails at a depth cap: a
     * {@link F#NIL} produced by exhausting the budget must not be served to a caller which still
     * has budget left. A cached failure is reused only when it was reached with at least as much
     * budget as the current call has; a cached <i>value</i> is a mathematical fact and always
     * reusable.
     */
    final Map<String, GruntzResult> evalGruntzCache = new HashMap<>();

    /** Uncached {@link #evalGruntz} evaluations in the current user-level Limit call. */
    int evalGruntzSteps;

    /** One-slot cache for the ubiquitous "variable -> +Infinity from below" LimitData. */
    ISymbol infinityDataVariable;

    /** See {@link #infinityDataVariable}. */
    LimitData infinityData;
  }

  /** A memoized {@link #evalGruntz} outcome and the recursion depth it was reached at. */
  private static final class GruntzResult {
    final IExpr value;
    final int depth;

    GruntzResult(IExpr value, int depth) {
      this.value = value;
      this.depth = depth;
    }
  }

  /**
   * How many {@link #evalGruntz} evaluations one user-level {@code Limit} may spend.
   *
   * <p>
   * The recursion depth is already capped, but depth alone does not bound the work: each level
   * fans out into several sub-limits, so a pathological input explores an exponential tree of ever
   * larger expressions and looks like a hang rather than a failure.
   * {@code Limit(E^Gamma(x)/Gamma(x), x -> Infinity)} is the case which motivated this - Stirling
   * turns the exponent into a tower the mrv ranking cannot resolve, and it ran for over ten
   * minutes.
   *
   * <p>
   * Measured headroom: the most any limit in the Gruntz, Limit, oscillating-Limit and Series suites
   * needs is <b>64</b> evaluations, so this is roughly fifteen times the worst legitimate case.
   * Exceeding it abandons the Gruntz attempt ({@link F#NIL}), which leaves {@code Limit} to its
   * other strategies exactly as any other Gruntz failure does.
   *
   * <p>
   * Pairs with {@code Limit#MAX_LIMIT_STEPS}: neither cap resolves the tower alone.
   */
  private static final int MAX_GRUNTZ_STEPS = 1000;

  private static final ThreadLocal<RunState> RUN = ThreadLocal.withInitial(RunState::new);

  /** True while a Gruntz evaluation is on the current thread's stack. */
  static boolean isActive() {
    return RUN.get().gruntzDepth > 0;
  }

  /** True while the Gruntz w-series expansion is running - see {@link RunState#inSeries}. */
  static boolean isInGruntzSeries() {
    return RUN.get().inSeries;
  }

  /** {@link RunState#signInfCache} marker: undecided by the heuristic tier (depth &lt;= 2). */
  private static final int UNKNOWN_SHALLOW = Integer.MIN_VALUE + 1;

  /** {@link RunState#signInfCache} marker: undecided by the sampling tier (depth &gt; 2). */
  private static final int UNKNOWN_DEEP = Integer.MIN_VALUE + 2;

  /**
   * Drop the growth-comparison and asymptotic-sign caches. Called by the Limit builtin at the TRUE
   * top-level entry (not on internal re-entries): entries are intrinsic facts about "expression as
   * printed variable -&gt; +Infinity", so they stay valid across the several Gruntz attempts one
   * user-level Limit makes - but they must not leak across user calls, whose assumptions
   * ($Assumptions) can differ, and the sign cache is also fed by non-Gruntz callers (Max/Min
   * rewrites, step functions) and would otherwise grow without bound. The step budgets of
   * {@link #evalGruntz} and of the Limit sub-limits start again too: a previous Limit call that
   * used them up would otherwise make every sub-limit of the next run fail at once. Code that calls
   * the Gruntz helpers directly, like the unit tests, calls this first for the same reasons.
   */
  public static void clearSessionCaches() {
    Limit.resetLimitSteps();
    RunState run = RUN.get();
    run.compareGrowthCache.clear();
    run.signInfCache.clear();
    run.rewriteRatioCache.clear();
    run.evalGruntzCache.clear();
    if (DEBUG && run.evalGruntzSteps > 0) {
      System.out.println("GRUNTZ steps " + run.evalGruntzSteps);
    }
    run.evalGruntzSteps = 0;
  }

  /**
   * The shared immutable "variable -&gt; +Infinity (from below)" {@link LimitData} used by every
   * heuristic sub-limit of the Gruntz machinery - one instance per variable instead of a fresh
   * allocation (data + rule AST) per query.
   */
  private static LimitData infinityLimitData(ISymbol x) {
    RunState run = RUN.get();
    if (run.infinityDataVariable != x) {
      run.infinityDataVariable = x;
      run.infinityData =
          new LimitData(x, F.CInfinity, F.Rule(x, F.CInfinity), Direction.FROM_BELOW);
    }
    return run.infinityData;
  }

  public static IExpr combineExponentials(IExpr expr, EvalEngine engine) {
    if (expr.isTimes()) {
      IAST times = (IAST) expr;
      IASTAppendable eExponents = F.PlusAlloc(times.argSize());
      IASTAppendable newTimes = F.TimesAlloc(times.argSize());
      boolean combinedExp = false;
      boolean childChanged = false;
      for (int i = 1; i <= times.argSize(); i++) {
        IExpr arg = combineExponentials(times.get(i), engine);
        if (arg.isPower() && arg.base() == S.E) {
          eExponents.append(arg.exponent());
          combinedExp = true;
        } else if (arg == S.E) {
          eExponents.append(F.C1);
          combinedExp = true;
        } else {
          if (arg != times.get(i)) {
            childChanged = true;
          }
          newTimes.append(arg);
        }
      }
      if (combinedExp) {
        // Use Expand to group algebraic terms cleanly, but DO NOT evaluate the
        // outer Power/Times to prevent Symja from instantly re-splitting them!
        IExpr combinedExponent = engine.evaluate(F.Expand(eExponents));
        newTimes.append(F.Power(S.E, combinedExponent));
        return newTimes.argSize() == 1 ? newTimes.arg1() : newTimes;
      }
      if (childChanged) {
        // no E-factor at this level, but a nested rewrite must not be discarded
        return newTimes.argSize() == 1 ? newTimes.arg1() : newTimes;
      }
      return expr;
    }
    if (expr.isPower()) {
      IExpr base = combineExponentials(expr.base(), engine);
      IExpr exp = combineExponentials(expr.exponent(), engine);
      if (base.isPower() && base.base() == S.E) {
        return F.Power(S.E, engine.evaluate(F.Expand(F.Times(base.exponent(), exp))));
      }
      if (base.equals(expr.base()) && exp.equals(expr.exponent())) {
        return expr;
      }
      return F.Power(base, exp);
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IASTAppendable result = ast.copyHead();
      boolean changed = false;
      for (int i = 1; i <= ast.argSize(); i++) {
        IExpr arg = combineExponentials(ast.get(i), engine);
        result.append(arg);
        if (arg != ast.get(i)) {
          changed = true;
        }
      }
      return changed ? result : expr; // Do NOT evaluate generic ASTs
    }
    return expr;
  }

  /**
   * Decompose an additive term into <code>{coefficient, logArgument}</code> such that
   * <code>term == coefficient * Log(logArgument)</code>, with an explicit numeric <code>-1</code>
   * moved into the argument (<code>-Log(x) -&gt; Log(1/x)</code>) so that subtraction merges into a
   * quotient.
   *
   * <p>
   * Returns <code>null</code> when the term is not a single-logarithm product: no <code>Log</code>
   * factor at all, or more than one. A product like <code>Log(a)*Log(b)</code> must never be split
   * - extracting either <code>Log</code> would silently drop the other factor and change the term's
   * value (this used to turn <code>Log(x)*Log(Log(x)) - Log(x)</code> into the wrong
   * <code>Log(Log(x)/x)</code>).
   */
  public static IExpr[] singleLogTermParts(IExpr term) {
    if (term.isLog()) {
      return new IExpr[] {F.C1, term.first()};
    }
    if (!term.isTimes()) {
      return null;
    }
    IAST times = (IAST) term;
    IASTAppendable coeffPart = F.TimesAlloc(times.size());
    IExpr sign = F.C1;
    IExpr logArg = F.NIL;
    for (IExpr factor : times) {
      if (factor.isLog()) {
        if (logArg.isPresent()) {
          // a second Log factor - not of the form coefficient*Log(argument)
          return null;
        }
        logArg = factor.first();
      } else if (factor.isNumber() && factor.isNegative()) {
        // Extract the negative sign to normalize the coefficient key
        sign = F.eval(F.Times(sign, factor));
      } else {
        coeffPart.append(factor);
      }
    }
    if (logArg.isNIL()) {
      return null;
    }
    IExpr coeff = F.eval(coeffPart.oneIdentity1());
    if (sign.isMinusOne()) {
      // Move the sign into the Log argument: -Log(x) -> Log(x^-1)
      logArg = F.Power(logArg, F.CN1);
    } else if (!sign.isOne()) {
      // Re-apply the sign if it wasn't a simple -1
      coeff = F.eval(F.Times(coeff, sign));
    }
    return new IExpr[] {coeff, logArg};
  }

  public static IExpr combinePlusLogs(IAST plusAST, boolean force) {
    return combinePlusLogs(plusAST, force, null, false);
  }

  /**
   * @param x if not <code>null</code>, the logarithms are merged for <code>x</code> tending to
   *        <code>Infinity</code> (<code>-Infinity</code> if <code>negative</code>):
   *        <code>Log(a)+Log(b) == Log(a*b)+2*Pi*I*k</code> with the <code>k</code> found at two
   *        large values of <code>x</code>. A group whose <code>k</code> isn't the same at both
   *        values stays unmerged.
   */
  private static IExpr combinePlusLogs(IAST plusAST, boolean force, ISymbol x, boolean negative) {
    Map<IExpr, IASTAppendable> groupMap = new HashMap<>();
    // the first term of each group: a group of one is kept as it is, because -Log(u) and
    // Log(1/u) differ by 2*Pi*I for a negative u
    Map<IExpr, IExpr> firstTerm = new HashMap<>();
    Map<IExpr, IASTAppendable> groupTerms = new HashMap<>();
    IASTAppendable remainingTerms = F.PlusAlloc(plusAST.size());

    for (int i = 1; i < plusAST.size(); i++) {
      IExpr term = plusAST.get(i);
      // {coeff, logArg} with term == coeff*Log(logArg), or null for anything else -
      // including Log(a)*Log(b) products, which must never be split (a second Log factor
      // used to overwrite the first here, silently dropping it from the rebuilt sum and
      // corrupting e.g. Log(x)*Log(Log(x)) - Log(x) into Log(Log(x)/x))
      IExpr[] parts = singleLogTermParts(term);
      if (parts != null && (force || parts[1].isPositiveResult())) {
        IASTAppendable args = groupMap.getOrDefault(parts[0], F.TimesAlloc(4));
        args.append(parts[1]);
        groupMap.put(parts[0], args);
        firstTerm.putIfAbsent(parts[0], term);
        groupTerms.computeIfAbsent(parts[0], k -> F.PlusAlloc(4)).append(term);
      } else {
        remainingTerms.append(term);
      }
    }

    if (groupMap.isEmpty()) {
      return plusAST;
    }

    for (Map.Entry<IExpr, IASTAppendable> entry : groupMap.entrySet()) {
      IExpr coeff = entry.getKey();
      IAST combinedArgs = entry.getValue();
      if (combinedArgs.argSize() == 1) {
        remainingTerms.append(firstTerm.get(coeff));
        continue;
      }

      IExpr mergedLog = F.Log(F.evalExpandAll(combinedArgs));
      IExpr merged = F.eval(F.Times(coeff, mergedLog));
      if (x != null) {
        IAST terms = groupTerms.get(coeff);
        IExpr shift = branchShiftAtInfinity(terms, merged, coeff, combinedArgs, x, negative);
        if (shift == null) {
          remainingTerms.appendArgs(terms);
          continue;
        }
        merged = F.eval(F.Plus(merged, shift));
      }
      remainingTerms.append(merged);
    }

    return F.eval(remainingTerms);
  }

  /**
   * The constant <code>coeff*2*Pi*I*k</code> with <code>terms == merged + coeff*2*Pi*I*k</code> at
   * two large values of <code>x</code>, or <code>null</code> if it isn't the same multiple of
   * <code>2*Pi*I</code> at both values. Without a numerical value (parameters, or an overflow of
   * machine numbers) only the logarithms of positive arguments merge, with the shift
   * <code>0</code>.
   */
  private static IExpr branchShiftAtInfinity(IAST terms, IExpr merged, IExpr coeff, IAST args,
      ISymbol x, boolean negative) {
    EvalEngine engine = EvalEngine.get();
    IExpr difference = F.Divide(F.Subtract(terms, merged), coeff);
    long k = Long.MIN_VALUE;
    for (int exponent : new int[] {3, 6}) {
      IExpr value = F.Power(F.C10, F.ZZ(exponent));
      IExpr numeric = engine.evalQuiet(F.N(F.subst(difference, x, negative ? F.Negate(value) : value)));
      if (!numeric.isNumber()) {
        return args.forAll(IExpr::isPositiveResult) ? F.C0 : null;
      }
      Complex d = ((INumber) numeric).evalfc();
      double turns = d.getImaginary() / (2.0 * Math.PI);
      long kj = Math.round(turns);
      if (Math.abs(d.getReal()) > 1.0e-8 || Math.abs(turns - kj) > 1.0e-8
          || (k != Long.MIN_VALUE && k != kj)) {
        return null;
      }
      k = kj;
    }
    return k == 0 ? F.C0 : F.Times(coeff, F.ZZ(2 * k), S.Pi, F.CI);
  }

  /**
   * Splits {@code arg == w^k * rest} where {@code k >= 1} is the minimal integer w-degree over the
   * additive terms of {@code arg} (so {@code rest}'s w-free part is nonzero). Returns
   * {@code {k, rest}} or {@code null} when no positive uniform w-power factors out structurally (w
   * buried inside Log/Exp/... bails conservatively).
   */
  private static IExpr[] splitWFactor(IExpr arg, IExpr w, EvalEngine engine) {
    IRational minDegree = null;
    final IAST terms = arg.isPlus() ? (IAST) arg : F.Plus(arg);
    for (IExpr term : terms) {
      final IRational d = wDegree(term, w);
      if (d == null || !d.isPositive()) {
        return null;
      }
      minDegree = minDegree == null || d.compareTo(minDegree) < 0 ? d : minDegree;
    }
    // Expand is required: the engine does NOT distribute (w+w*z)/w over the sum on its
    // own, and an undistributed quotient would fail the residual-degree check below.
    IExpr rest = engine.evaluate(F.Expand(F.Divide(arg, F.Power(w, minDegree))));
    if (!rest.isPlus() && !rest.isFree(w) && wDegree(rest, w) == null) {
      return null; // division did not cancel structurally
    }
    return new IExpr[] {minDegree, rest};
  }

  /**
   * The w-degree of a single multiplicative term: 0 when free of w, the summed power of direct
   * {@code w}/{@code w^rational} factors of a Times/Power, <code>null</code> when w occurs any
   * other way (unsupported).
   */
  private static IRational wDegree(IExpr term, IExpr w) {
    if (term.isFree(w)) {
      return F.C0;
    }
    if (term.equals(w)) {
      return F.C1;
    }
    if (term.isPower() && term.base().equals(w)) {
      return term.exponent().isRational() ? (IRational) term.exponent() : null;
    }
    if (term.isTimes()) {
      IRational sum = F.C0;
      for (IExpr factor : (IAST) term) {
        final IRational d = wDegree(factor, w);
        if (d == null) {
          return null;
        }
        sum = sum.add(d);
      }
      return sum;
    }
    return null;
  }

  /**
   * Cheap structural test for "eventually strictly positive as x -> +Infinity": sums and products
   * of positive constants, x itself, and powers of such. Deliberately limit-free - a conservative
   * false is always safe for callers.
   */
  private static boolean isStructurallyPositive(IExpr expr, ISymbol x) {
    if (expr.equals(x)) {
      return true;
    }
    if (expr.isNumber()) {
      return expr.isPositive();
    }
    if (expr.isPositiveResult()) {
      return true;
    }
    if (expr.isPower()) {
      // b^c > 0 whenever b > 0 (real c)
      return isStructurallyPositive(expr.base(), x);
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(a -> isStructurallyPositive(a, x));
    }
    return false;
  }

  /**
   * Mathematically compares the growth classes of two expressions f and g, memoized within the
   * current user-level Limit call (see {@link RunState#compareGrowthCache}).
   */
  private static int compareGrowth(IExpr f, IExpr g, ISymbol x, EvalEngine engine) {
    if (f.equals(g))
      return 0; // Short-circuit identical expressions

    Map<String, Integer> cache = RUN.get().compareGrowthCache;
    // the variable prefixes the key for the same reason as in signInf: identical printed
    // pairs under different limit variables are different comparisons
    String prefix = x.toString() + '\0';
    String fKey = f.toString();
    String gKey = g.toString();
    Integer cached = cache.get(prefix + fKey + '\0' + gKey);
    if (cached != null) {
      return cached;
    }

    int result = compareGrowthUncached(f, g, x, engine);

    // The comparison is antisymmetric: cmp(g, f) == -cmp(f, g) (the 0-on-failure early
    // returns are symmetric too - they turn on signInf of the shared argument). Cache both
    // directions so the reversed comparison mrvMax may issue later is also a hit.
    cache.put(prefix + fKey + '\0' + gKey, result);
    cache.put(prefix + gKey + '\0' + fKey, -result);
    return result;
  }

  /**
   * Mathematically compares the growth classes of two expressions f and g: <code>1</code> when f
   * out-grows g, <code>-1</code> when g out-grows f, <code>0</code> for the same comparability
   * class.
   *
   * <p>
   * <b>Deliberate imprecision:</b> <code>0</code> is ALSO returned when the comparison limit cannot
   * be computed - "unknown" and "equal" are merged, and {@link #mrvMax} then merges the two
   * candidate sets instead of aborting (SymPy raises here). That permissiveness lets the algorithm
   * proceed on towers whose comparison limit the engine cannot resolve; it is safe because a
   * wrongly-merged set can no longer produce a wrong VALUE - {@link #rewrite} aborts the whole run
   * (NIL) when any element of the set fails to rewrite against the chosen representative, which is
   * exactly what happens when the classes were not actually equal. Distinguishing UNKNOWN
   * explicitly (and aborting in mrvMax) is the stricter thesis behavior; measured on the current
   * suite it only loses cases, so the merge stays.
   */
  private static int compareGrowthUncached(IExpr f, IExpr g, ISymbol x, EvalEngine engine) {
    try {
      int signF = signInf(f, x, engine);
      if (!F.isPresent(signF))
        return 0;
      IExpr posF = (signF == -1) ? engine.evaluate(F.Negate(f)) : f;

      int signG = signInf(g, x, engine);
      if (!F.isPresent(signG))
        return 0;
      IExpr posG = (signG == -1) ? engine.evaluate(F.Negate(g)) : g;

      IExpr logF = getLog(posF, engine);
      IExpr logG = getLog(posG, engine);
      IExpr ratio = engine.evaluate(F.Divide(logF, logG));

      IExpr limitResult;
      if (ratio.isFree(x)) {
        limitResult = ratio;
      } else {
        limitResult = F.NIL;
        // SymPy's compare() computes this ratio limit with limitinf, i.e. with the Gruntz
        // algorithm itself - and so does the thesis. That recursion terminates because Log
        // strips one tower level per level of recursion. Routing every ratio this way (not
        // just the Exp/Log-bearing ones) keeps the comparison inside the algorithm instead of
        // handing it to the heuristic Limit engine, which drowns exponential-tower ratios in
        // L'Hopital/Apart/Simplify cycles (observed burning whole time budgets on thesis 8.20)
        // and is the very machinery Gruntz exists to replace.
        if (RUN.get().compareGrowthDepth < 4) {
          RUN.get().compareGrowthDepth++;
          try {
            limitResult = evalGruntz(ratio, x, engine);
          } finally {
            RUN.get().compareGrowthDepth--;
          }
        }
        if (limitResult.isNIL()) {
          // Gruntz declined this ratio; the heuristic engine is the last resort.
          // ensure Power(Infinity, -1) evaluates to 0.
          limitResult = engine.evaluate(evalLimitQuiet(ratio, infinityLimitData(x)));
        } else {
          limitResult = engine.evaluate(limitResult);
        }
      }

      if (!limitResult.isFree(S.Limit, true) || !limitResult.isFree(S.Derivative, true)) {
        return 0;
      }

      if (limitResult.isZero()) {
        return -1;
      } else if (limitResult.isInfinity() || limitResult.isNegativeInfinity()
          || limitResult.isDirectedInfinity()) {
        return 1;
      } else if (limitResult.isPresent() && !limitResult.isIndeterminate()
          && limitResult.isFree(x)) {
        return 0;
      }
      return 0;
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return 0;
    }
  }

  public static IExpr evalGruntz(IExpr expr, ISymbol x, EvalEngine engine) {
    return evalGruntz(expr, x, engine, 0);
  }

  /**
   * Evaluates the limit of <code>expr</code> as <code>x -&gt; Infinity</code> using the rigorous
   * Gruntz algorithm. The stages mirror the thesis: normalize the expression ({@link #preprocess}),
   * find the most rapidly varying subexpressions ({@link #computeMrvSet}), either move the whole
   * problem up the growth scale ({@link #moveUp}) or rewrite the mrv elements in the decay variable
   * <code>w = E^-g -&gt; 0+</code> ({@link #rewriteToW}), and read the limit off the leading term
   * of the w-series ({@link #seriesLeadingTerm}).
   */
  private static IExpr evalGruntz(IExpr expr, ISymbol x, EvalEngine engine, int depth) {
    if (depth > 10) {
      return F.NIL; // Guard against infinite Gruntz recursion
    }

    final Map<String, GruntzResult> cache = RUN.get().evalGruntzCache;
    final String key = x.toString() + '\0' + expr.toString();
    GruntzResult cached = cache.get(key);
    if (cached != null && (cached.value.isPresent() || cached.depth <= depth)) {
      return cached.value;
    }
    RunState run = RUN.get();
    if (++run.evalGruntzSteps > MAX_GRUNTZ_STEPS) {
      return F.NIL;
    }
    IExpr result = evalGruntzUncached(expr, x, engine, depth);
    // keep the entry reached with the most budget - it is the most reusable
    if (cached == null || cached.depth > depth) {
      cache.put(key, new GruntzResult(result, depth));
    }
    return result;
  }

  /** {@link #evalGruntz} without the memoization - see {@link RunState#evalGruntzCache}. */
  private static IExpr evalGruntzUncached(IExpr expr, ISymbol x, EvalEngine engine, int depth) {

    IExpr breaker = oscillationBreakerLimit(expr, x, engine);
    if (breaker.isPresent()) {
      return breaker;
    }

    if (expr.isFree(x)) {
      // collapse constant log-sums - series coefficients assemble them unsimplified,
      // e.g. Log(2)/2 + Log(1/(2*Pi))/2 + Log(Pi)/2 which is exactly 0
      if (expr.isPlus() && expr.has(t -> t.isLog(), true)) {
        IExpr combined = combinedConstantLogs(expr, engine);
        if (combined.isPresent()) {
          return combined;
        }
      }
      return expr;
    }

    // Series-based analysis of a multi-thousand-leaf expression (e.g. the Taylor
    // remainders AsymptoticRSolveValue feeds through nested Limit calls) never finishes -
    // the taylorSeries/Limit recursion grinds combinatorially. Refuse early.
    if (expr.leafCount() > 1000) {
      return F.NIL;
    }

    if (hasEventuallyNegativeBasePower(expr, x, engine)) {
      return F.NIL;
    }

    IExpr continuity = exponentContinuityLimit(expr, x, engine, depth);
    if (continuity.isPresent()) {
      return continuity;
    }

    expr = preprocess(expr, x, engine);
    if (expr.isFree(x)) {
      // the Abs/Sign elimination can leave a constant - that constant is the limit
      return expr;
    }

    // Find the MRV set of the expression
    IAST mrvSet = computeMrvSet(expr, x, engine);
    if (mrvSet == null) {
      return F.NIL;
    }

    // If the MRV set contains the limit variable x, it means there are no
    // rapidly varying exponentials. We must substitute x = Exp(u) to push the
    // expression up the mathematical growth scale so Puiseux series can process it.
    if (mrvSet.contains(x)) {
      return moveUp(expr, x, engine, depth);
    }

    // Extract representative growth term g
    IExpr g = getRepresentativeG(mrvSet, x, engine);
    if (!g.isPresent() || g.isNIL()) {
      return F.NIL;
    }

    // Rewrite expression in terms of decay variable w = Exp(-g) -> 0+
    ISymbol w = F.Dummy("w");
    IExpr rewritten = rewriteToW(expr, mrvSet, g, x, w, engine);
    if (rewritten.isNIL()) {
      // an mrv element could not be rewritten - a partial rewrite would mislead the
      // series machinery into a wrong leading term, so give up honestly
      return F.NIL;
    }

    if (hasDivergentTrigArgument(rewritten, w, engine)) {
      return F.NIL;
    }

    // Calculate the series expansion of the rewritten expression around w = 0.
    if (DEBUG) {
      System.out.println("GRUNTZ pre-series g=" + g + " rewritten=" + rewritten);
    }
    Lead lead = seriesLeadingTerm(rewritten, w, F.Negate(g), engine);
    if (lead == null) {
      if (DEBUG) {
        System.out.println("GRUNTZ series=null/allzero for " + rewritten);
      }
      return F.NIL;
    }
    int minExpSign = lead.exponentSign(engine);
    IExpr leadCoeff = lead.coefficient();

    if (DEBUG) {
      System.out.println("GRUNTZ g=" + g + " rewritten=" + rewritten);
      System.out.println("GRUNTZ exponent=" + lead.exponent() + " leadCoeff=" + leadCoeff);
    }

    if (minExpSign == LeadTerm.UNDECIDABLE) {
      // the exponent could not be ordered against zero - no case of the split below applies
      return F.NIL;
    }

    // FAILSAFE: Prevent infinite loops if rewrite fails to simplify the expression
    if (leadCoeff.equals(expr)) {
      return F.NIL;
    }

    // The coefficient belongs to a slower growth class and might still depend on x.
    IExpr limitCoeff = evalGruntz(leadCoeff, x, engine, depth + 1);

    // Reconstruct the final limit based on the degree of the leading term in w
    if (minExpSign > 0) {
      return F.C0;
    } else if (minExpSign == 0) {
      return limitCoeff;
    } else {
      if (!limitCoeff.isNumericFunction(true) && !Limit.isBoundedAwayFromZero(leadCoeff, x)) {
        // 1+Sin(x) is positive at almost every sample, but not bounded away from 0
        return F.NIL;
      }
      int sign = signInf(leadCoeff, x, engine);
      if (sign == 1) {
        return F.CInfinity;
      } else if (sign == -1) {
        return F.CNInfinity;
      }
      // If sign is indeterminate, we cannot rigorously state it diverges to +/- Infinity.
      return F.NIL;
    }
  }

  /**
   * --- GRUNTZ OSCILLATION BREAKERS --- The Gruntz algorithm mathematically oscillates between
   * <code>E^x/x</code> and <code>x/Log(x)</code> because their Puiseux series expansions contain
   * non-polynomial logs. Intercept these canonical forms and resolve their asymptotic dominance
   * instantly.
   *
   * @return the limit for one of the canonical ratio shapes, {@link F#NIL} when not applicable
   */
  private static IExpr oscillationBreakerLimit(IExpr expr, ISymbol x, EvalEngine engine) {
    if (!expr.isTimes() && !expr.isPower()) {
      return F.NIL;
    }
    Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(expr, false);
    if (parts.isPresent() && !parts.get()[1].isOne()) {
      IExpr num = parts.get()[0];
      IExpr den = parts.get()[1];

      IExpr coeff = F.C1;
      if (num.isTimes() && num.first().isNumber()) {
        coeff = num.first();
        num = engine.evaluate(F.Divide(num, coeff));
      } else if (num.isNumber()) {
        coeff = num;
        num = F.C1;
      }

      IExpr inf = engine.evaluate(F.Times(coeff, F.CInfinity));

      if (num.equals(x)) {
        if (den.isAST(S.Log, 2) && den.first().equals(x))
          return inf; // x / Log(x) -> Infinity
        if (den.isExp() && den.second().equals(x))
          return F.C0; // x / E^x -> 0
      }
      if (den.equals(x)) {
        if (num.isAST(S.Log, 2) && num.first().equals(x))
          return F.C0; // Log(x) / x -> 0
        if (num.isExp() && num.second().equals(x))
          return inf; // E^x / x -> Infinity
      }
    }
    return F.NIL;
  }

  /**
   * A power with an eventually-NEGATIVE base and an x-dependent exponent - e.g.
   * <code>(-z)^(3+z)</code> from transforming <code>Limit(x^(x-3), x-&gt;-Infinity)</code> via
   * <code>x = -z</code> - is complex-valued (branch cuts): the real-line Gruntz algorithm cannot
   * handle it, and its mrv/rewrite recursion grinds indefinitely on the resulting
   * <code>Log(-z)</code> forms (observed hanging Maximize inside NSolve, SolveTest#testNSolve).
   * Refuse fast so the ordinary heuristics handle it (they return it unevaluated). A base is
   * "eventually negative" when its negation is structurally positive - cheap and conservative,
   * never fires on the positive bases the gruntz-first power gate legitimately targets
   * (<code>(1+1/x)</code>, <code>(x^7+..)/(2^x+..)</code>, Log-towers).
   */
  private static boolean hasEventuallyNegativeBasePower(IExpr expr, ISymbol x, EvalEngine engine) {
    return expr.has(p -> p.isPower() && !p.exponent().isFree(x)
        && isStructurallyPositive(engine.evaluate(F.Negate(p.base())), x), true);
  }

  /**
   * A pure exponential <code>E^f</code>: by continuity the limit is <code>E^(lim f)</code> -
   * recurse on the exponent directly instead of grinding the series machinery on tower-bearing
   * coefficients (thesis 8.20's E^(log-nest ratio) burned whole time budgets there). The engine
   * auto-writes <code>E^(Log(b)*c)</code> as <code>b^c</code>, so the same continuity route must
   * also catch <code>Power(Log-tower base, x-dependent exponent)</code> via
   * <code>f = c*Log(b)</code> - the Log base tends to +Infinity, making the rewrite
   * <code>b^c = E^(c*Log(b))</code> valid. Two exclusions: plain exponents (the E^u moveup
   * artifacts) must use the ordinary machinery to avoid an infinite moveup cycle, and
   * Plus-of-exponential exponents (E^A - E^B differences, thesis 8.14) mis-sign in the recursion -
   * the general machinery handles them.
   *
   * @return the limit when the route applies AND resolves, otherwise {@link F#NIL} (fall through to
   *         the general machinery)
   */
  private static IExpr exponentContinuityLimit(IExpr expr, ISymbol x, EvalEngine engine,
      int depth) {
    IExpr contExponent = F.NIL;
    if (expr.isExp()) {
      contExponent = expr.exponent();
    } else if (expr.isPower()
        && !expr.base().isFree(x) && !expr.exponent().isFree(x) && expr.base()
            .isFree(t -> t.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc), true)
        && (expr.base().isLog() || isStructurallyPositive(expr.base(), x))) {
      // an eventually positive base makes b^c = E^(c*Log(b)) a valid rewrite
      // (mixed poly/exponential bases like ((x^7+x+1)/(2^x+x^2))^(-1/x) starve the
      // series machinery, while the exponent c*Log(b) resolves by recursion); the
      // positivity test must stay structural - signInf's evalLimitQuiet(base) IS a
      // heuristic limit of the base and can itself become the burn
      contExponent = F.Times(expr.exponent(), F.Log(expr.base()));
    }
    if (contExponent.isPresent() && contExponent.has(t -> t.isLog() || t.isExp(), true)
        && !(contExponent.isPlus()
            && ((IAST) contExponent).exists(a -> a.has(t2 -> t2.isExp(), true)))) {
      IExpr exponentLimit = evalGruntz(engine.evaluate(contExponent), x, engine, depth + 1);
      if (exponentLimit.isPresent()) {
        if (exponentLimit.isInfinity()) {
          return F.CInfinity;
        }
        if (exponentLimit.isNegativeInfinity()) {
          return F.C0;
        }
        if (exponentLimit.isFree(x) && exponentLimit.isFree(S.DirectedInfinity)
            && exponentLimit.isIndeterminateFree()) {
          // E^(c*Log(b)) has no auto-evaluation rule - (2^x+3^x)^(3/x) would report
          // E^(3*Log(3)) instead of 27. The result is limit-variable-free, so collapsing it
          // with Simplify is cheap; adopt it only when it stays well-defined.
          return collapseConstant(engine.evaluate(F.Exp(exponentLimit)), engine);
        }
      }
      // exponent limit unknown - fall through to the general machinery
    }
    return F.NIL;
  }

  /**
   * Normalization pipeline before mrv extraction: hyperbolics to exponentials (left intact they act
   * as opaque constants during rewrite and series expansion), Abs/Sign elimination
   * (<code>x -&gt; +Infinity</code> on the real line - also prevents the auto-evaluator from
   * turning <code>Abs(E^(-u))</code> into <code>E^(-Re(u))</code>, whose complex Re/Im cause
   * infinite MRV recursion), exponential re-combination (the engine aggressively re-splits
   * <code>E^(-1-2z+...)</code> into <code>E^-1 * E^(-2z)</code> - force them back together before
   * mrv extraction to prevent the Slower Exponential Discard Trap), and Stirling-log merging so
   * those logs cancel instead of polluting the growth classes.
   *
   * <p>
   * May return an x-FREE constant (Abs/Sign elimination) - the caller returns it as the limit.
   */
  private static IExpr preprocess(IExpr expr, ISymbol x, EvalEngine engine) {
    expr = expandHyperbolics(expr, engine);

    if (expr.has(y -> y.isFunctionID(ID.Abs, ID.Sign), true)) {
      IExpr newExpr = F.subst(expr, y -> {
        if (y.isAbs()) {
          int sign = signInf(y.first(), x, engine);
          if (sign == 1)
            return y.first();
          if (sign == -1)
            return engine.evaluate(F.Negate(y.first()));
        } else if (y.isAST(S.Sign, 2)) {
          int sign = signInf(y.first(), x, engine);
          if (sign == 1)
            return F.C1;
          if (sign == -1)
            return F.CN1;
        }
        return F.NIL;
      });
      if (newExpr.isPresent() && !newExpr.equals(expr)) {
        expr = engine.evaluate(newExpr);
      }
      if (newExpr.isFree(x)) {
        return expr;
      }
    }

    // both passes are identities when their head is absent - skip the full recursive
    // traversal in that (common) case
    if (!expr.isFree(S.E, true)) {
      expr = combineExponentials(expr, engine);
    }
    if (!expr.isFree(S.Log, true)) {
      expr = logCombineAtInfinity(expr, x, false);
    }
    return expr;
  }

  /** The deduplicated mrv set of <code>expr</code>, or <code>null</code> when unsupported. */
  private static IAST computeMrvSet(IExpr expr, ISymbol x, EvalEngine engine) {
    final RunState run = RUN.get();
    final Set<IExpr> oldUndecided = run.undecidedExponents;
    final Set<IExpr> undecided = new HashSet<>();
    run.undecidedExponents = undecided;
    IExpr mrvResult;
    try {
      mrvResult = mrv(expr, x, engine);
    } finally {
      run.undecidedExponents = oldUndecided;
    }
    if (!undecided.isEmpty() && !isDominated(undecided, mrvResult, x, engine)) {
      // n*E^(-n^p) varies as n for p<=0, and as E^(-n^p) for p>0
      return null;
    }
    if (!mrvResult.isPresent() || !mrvResult.isAST()) {
      if (DEBUG) {
        System.out.println("GRUNTZ mrv=NIL for " + expr);
      }
      return null;
    }
    mrvResult = S.DeleteDuplicates.of(engine, mrvResult);
    if (DEBUG) {
      System.out.println("MRV " + expr + " mrvResult: " + mrvResult);
    }
    return (IAST) mrvResult;
  }

  /**
   * Whether the powers with the <code>exponents</code> vary slower than the mrv set for every value
   * of the parameter, as <code>E^(a*x)</code> does next to <code>x^x</code>.
   */
  private static boolean isDominated(Set<IExpr> exponents, IExpr mrvSet, ISymbol x,
      EvalEngine engine) {
    final RunState run = RUN.get();
    if (!mrvSet.isList() || mrvSet.argSize() == 0 || run.mrvExpDepth >= 20) {
      return false;
    }
    final IExpr first = mrvSet.first();
    if (!first.isPower()) {
      return false;
    }
    final IExpr logarithm = first.base() == S.E ? first.exponent()
        : F.Times(first.exponent(), F.Log(first.base()));
    run.mrvExpDepth++;
    try {
      for (IExpr exponent : exponents) {
        if (!engine.evaluate(evalLimitQuiet(engine.evaluate(F.Divide(exponent, logarithm)),
            infinityLimitData(x))).isZero()) {
          return false;
        }
      }
      return true;
    } finally {
      run.mrvExpDepth--;
    }
  }

  /**
   * The mrv set contains the limit variable itself - no rapidly varying exponentials: substitute
   * <code>x = E^u</code> to push the whole problem one level up the growth scale and recurse.
   *
   * <p>
   * Simplifies <code>Log(E^f) -&gt; f</code> structurally and splits logs of products containing an
   * exponential factor (<code>Log(E^u*Log(u)) -&gt; u + Log(Log(u))</code> via logExpand): the
   * engine does neither for a plain dummy (complex branch caution), but under the Gruntz convention
   * the dummy is real and positive, and the simplification is VITAL for termination (sympy
   * gruntz.py notes the same) - without it a log-nest like <code>Log(x)+Log(Log(x))</code> moves up
   * to the opaque <code>Log(E^u + Log(E^u))</code> instead of the analyzable
   * <code>Log(E^u + u)</code>.
   */
  private static IExpr moveUp(IExpr expr, ISymbol x, EvalEngine engine, int depth) {
    ISymbol u = F.Dummy("u");
    IExpr substituted = engine.evaluate(F.subst(expr, x, F.Exp(u)));

    IExpr logExpSimplified = substituted;
    for (int i = 0; i < 4; i++) {
      IExpr next = F.subst(logExpSimplified, e -> {
        if (e.isLog()) {
          IExpr arg = e.first();
          if (arg.isExp()) {
            return arg.exponent();
          }
          // only split when an Exp is a DIRECT factor (Log(E^u*Log(u)) -> u+Log(Log(u)));
          // an Exp buried deeper (e.g. Log(2*Pi/(1+E^u)) from Stirling remainders) must
          // stay intact - splitting it perturbs the Gamma pipeline into wrong values
          if (arg.isTimes() && ((IAST) arg).exists(t -> t.isExp())) {
            return logExpand(arg);
          }
        }
        return F.NIL;
      });
      if (!next.isPresent() || next.equals(logExpSimplified)) {
        break;
      }
      logExpSimplified = engine.evaluate(next);
    }
    substituted = logExpSimplified;

    if (DEBUG) {
      System.out.println("GRUNTZ moveup " + expr + "  ->  " + substituted);
    }
    if (substituted.equals(expr)) {
      return F.NIL;
    }
    return evalGruntz(substituted, u, engine, depth + 1);
  }

  /**
   * Rewrite <code>expr</code> in the decay variable <code>w = E^-g -&gt; 0+</code> and normalize
   * the result for the series machinery: expand <code>Log(f(w)/w^k)</code> into
   * <code>Log(f(w)) - k*Log(w)</code> (avoids limit cycles on the singularity), substitute
   * <code>Log(w) = -g</code> back (removes the singularity at <code>w=0</code>), {@code Cancel}
   * nested denominators per term (a single massive fraction crashes the Laurent inversion), and
   * pre-expand exponential exponents with apparent w-poles.
   *
   * @return the normalized rewrite, or {@link F#NIL} when an mrv element could not be rewritten
   */
  private static IExpr rewriteToW(IExpr expr, IAST mrvSet, IExpr g, ISymbol x, ISymbol w,
      EvalEngine engine) {
    IExpr rewritten = rewrite(expr, mrvSet, g, x, w, engine);
    if (rewritten.isNIL()) {
      return F.NIL;
    }

    rewritten = expandGruntzLogs(rewritten, w, engine);

    rewritten = engine.evaluate(F.subst(rewritten, F.Log(w), F.Negate(g)));

    if (rewritten.isPlus()) {
      IAST plus = (IAST) rewritten;
      IASTAppendable newPlus = F.PlusAlloc(plus.size());
      for (int i = 1; i < plus.size(); i++) {
        newPlus.append(engine.evaluate(F.Cancel(plus.get(i))));
      }
      rewritten = engine.evaluate(newPlus);
    } else {
      rewritten = engine.evaluate(F.Cancel(rewritten));
    }

    return preExpandExpExponents(rewritten, w, engine);
  }

  /**
   * A circular trig function whose argument DIVERGES as <code>w-&gt;0+</code> (e.g.
   * <code>Sin(n*poly(n))</code> after the moveup substitution) has no Taylor series. The series
   * machinery would not find that out cheaply - taylorSeries computes coefficients through
   * recursive Limit calls, and on such inputs the nested evalGruntz/taylorSeries tree grinds for
   * minutes (observed via AsymptoticRSolveValue). Refuse up front; a trig argument that converges
   * at <code>w=0</code> (finite valuation) is fine and keeps the Sin(1/x+E^(-x))-style cases
   * working.
   */
  private static boolean hasDivergentTrigArgument(IExpr rewritten, ISymbol w, EvalEngine engine) {
    return rewritten.has(t -> {
      if (t.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc) && !t.isFree(w, true)) {
        IExpr[] argLead = leadingWPower(t.first(), w, engine);
        if (argLead == null) {
          return true; // cannot prove the argument converges - refuse
        }
        double argValuation = engine.evaluate(argLead[0]).evalfNaN();
        // a non-numeric valuation cannot be proven to converge - refuse
        return Double.isNaN(argValuation) || argValuation < -1.0e-9;
      }
      return false;
    }, true);
  }

  /**
   * The least common denominator of the rational exponents <code>p/q</code> of the powers
   * <code>w^(p/q)</code> in <code>expr</code>, or <code>1</code> if there are none or another
   * exponent of <code>w</code> occurs.
   */
  private static int fractionalExponentDenominator(IExpr expr, ISymbol w) {
    int[] lcm = {1};
    boolean[] other = {false};
    expr.has(e -> {
      if (e.isPower() && e.base().equals(w)) {
        IExpr exponent = e.exponent();
        if (exponent.isFraction()) {
          int q = ((org.matheclipse.core.interfaces.IFraction) exponent).denominator()
              .toIntDefault();
          if (q <= 0 || q > 24) {
            other[0] = true;
          } else {
            lcm[0] = lcm[0] / org.hipparchus.util.ArithmeticUtils.gcd(lcm[0], q) * q;
          }
        } else if (!exponent.isInteger()) {
          other[0] = true;
        }
      }
      return false;
    }, true);
    return other[0] || lcm[0] > 24 ? 1 : lcm[0];
  }

  /**
   * The leading term of the w-series of <code>rewritten</code> around <code>w = 0+</code>.
   *
   * <p>
   * This is SymPy's <code>mrv_leadterm</code> step. It delegates to the shared
   * {@link LeadTerm} primitive: first the structural analysis, which is closed (it never calls back
   * into the {@code Limit} evaluator) and can represent irrational exponents, then a bounded
   * adaptive-order series expansion for the shapes it declines.
   *
   * <p>
   * The leading term of the w-series can vanish through cancellation - two exponentials of the same
   * comparability class subtracting (thesis 8.14's tower difference), or a second-order asymptotic
   * tail surviving after the first-order parts cancel (the <code>-1/(2*Log(x))</code> in the
   * digamma towers). {@link LeadTerm} handles both: the structural pass adds the tied minimal-order
   * coefficients and, when they annihilate, raises the expansion order by doubling - the "adaptive
   * order" of SymPy's <code>calculate_series</code>, which this code previously carried but kept
   * switched off behind a fixed order cap.
   *
   * <p>
   * Nested Gruntz entries stay blocked for the whole call (see {@link RunState#inSeries}): the
   * series path computes coefficients through engine-level {@code Limit} calls, and letting those
   * re-enter builds a mutually recursive tree whose cost is combinatorial.
   *
   * @param logw the value of <code>Log(w)</code> in terms of the limit variable, substituted back
   *        into the coefficient exactly as SymPy's <code>mrv_leadterm</code> does
   * @return the leading term, or <code>null</code> when none could be established
   */
  private static Lead seriesLeadingTerm(IExpr rewritten, ISymbol w, IExpr logw,
      EvalEngine engine) {
    RunState run = RUN.get();
    boolean oldInSeries = run.inSeries;
    run.inSeries = true;
    try {
      // w^(p/q) with a common denominator q: expand in t == w^(1/q), whose powers are integers.
      // The fractional powers of an mrv element which isn't the fastest one (E^(-u) next to
      // E^(-4*u) is w^(1/4)) otherwise end in a wrong leading term
      int q = fractionalExponentDenominator(rewritten, w);
      ISymbol t = w;
      IExpr expansion = rewritten;
      if (q > 1) {
        ISymbol tq = F.Dummy("t");
        IInteger denominator = F.ZZ(q);
        // structurally: an evaluated (t^q)^(p/q) stays as it is for a t of unknown sign
        expansion = engine.evalQuiet(F.subst(rewritten, e -> {
          if (e.isPower() && e.base().equals(w)) {
            return F.Power(tq, e.exponent().times(denominator));
          }
          return e.equals(w) ? F.Power(tq, denominator) : F.NIL;
        }));
        t = tq;
      }
      ISymbol logx = F.Dummy("logx");
      Lead lead = LeadTerm.leadTerm(expansion, t, logx, engine);
      if (lead == null) {
        lead = LeadTerm.nseriesLead(expansion, t, logx, 1, engine);
      }
      if (lead == null || (q > 1 && !lead.coefficient().isFree(S.Limit, true))) {
        // a coefficient with an unresolved limit after the substitution of t^q for w
        return null;
      }
      IExpr exponent = q > 1 ? engine.evaluate(F.Divide(lead.exponent(), F.ZZ(q))) : lead.exponent();
      if (lead.coefficientHasLogx()) {
        // Log(w) is -g in the original variable (SymPy: lt[0].subs(log(w), logw)), and
        // Log(t) == Log(w)/q
        IExpr logt = q > 1 ? F.Divide(logw, F.ZZ(q)) : logw;
        IExpr coefficient = engine.evalQuiet(F.subst(lead.coefficient(), logx, logt));
        if (!coefficient.isPresent() || coefficient.isZero() || !isFinite(coefficient)) {
          // the leading terms cancel, in the sum or in a denominator of the coefficient
          return null;
        }
        return new Lead(coefficient, exponent, F.NIL);
      }
      if (!isFinite(lead.coefficient())) {
        return null;
      }
      return q > 1 ? new Lead(lead.coefficient(), exponent, F.NIL) : lead;
    } finally {
      run.inSeries = oldInSeries;
    }
  }

  /** Whether a leading coefficient contains neither an infinity nor <code>Indeterminate</code>. */
  private static boolean isFinite(IExpr coefficient) {
    return coefficient.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), true);
  }

  /** Set while {@link #evaluateLimit} resolves a Stirling-substituted expression. */
  private static final ThreadLocal<Boolean> IN_STIRLING_SUBSTITUTION =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Test if <code>expr</code> contains <code>Gamma</code>, <code>LogGamma</code>,
   * <code>Factorial</code>, <code>Hyperfactorial</code> or <code>Pochhammer</code> of an argument
   * which diverges to <code>Infinity</code>.
   */
  static boolean hasDivergentGammaFamily(IExpr expr, ISymbol x) {
    return expr.has(sub -> {
      if (sub.isAST(S.Gamma, 2) || sub.isAST(S.LogGamma, 2) || sub.isAST(S.Factorial, 2)
          || sub.isAST(S.Hyperfactorial, 2)) {
        return !sub.first().isFree(x, true) && Limit.divergesAtInfinity(sub.first(), x);
      }
      if (sub.isAST(S.Pochhammer, 3)) {
        return !sub.isFree(x, true) && (Limit.divergesAtInfinity(sub.first(), x)
            || Limit.divergesAtInfinity(sub.second(), x));
      }
      return false;
    }, true);
  }

  /**
   * Test if <code>e</code> is a function of <code>x</code> which grows exponentially or faster in
   * its argument and has no closed form in exponentials and <code>Gamma</code>: its growth class
   * comes from its leading asymptotic form only.
   */
  static boolean isUnrewritableGrowth(IExpr e, ISymbol x) {
    return (e.isAST(S.Subfactorial, 2) || e.isAST(S.AiryAi, 2) || e.isAST(S.AiryBi, 2)
        || e.isAST(S.AiryAiPrime, 2) || e.isAST(S.AiryBiPrime, 2)) && !e.isFree(x, true);
  }

  /**
   * <code>expr</code> with the functions of {@link #isUnrewritableGrowth(IExpr, ISymbol)} replaced
   * by their leading asymptotic forms, for an argument which runs to <code>Infinity</code>. The
   * quotient of such a form and the function runs to 1, so it may replace a factor of a product,
   * the base of a power with a bounded exponent or, if <code>logarithms</code> is set, the
   * argument of a logarithm, but not a term of a sum. A logarithm of <code>Gamma</code> is left to
   * the Stirling forms of <code>Limit</code>; the Gruntz algorithm doesn't rank it fast.
   *
   * @return {@link F#NIL} if one of the functions is in another position, or its argument doesn't
   *         run to <code>Infinity</code>
   */
  static @AllowNIL IExpr leadingGrowthFactors(IExpr expr, ISymbol x,
      Limit.Direction direction, boolean logarithms, EvalEngine engine) {
    if (!expr.has(e -> isUnrewritableGrowth(e, x), true)) {
      return expr;
    }
    if (isUnrewritableGrowth(expr, x)) {
      IExpr u = expr.first();
      if (!u.has(e -> isUnrewritableGrowth(e, x), true)
          && evaluateLimit(u, x, F.CInfinity, direction, engine).isInfinity()) {
        return leadingAsymptotic((IAST) expr);
      }
      return F.NIL;
    }
    if (expr.isPower() && !expr.exponent().has(e -> isUnrewritableGrowth(e, x), true)
        && (expr.exponent().isFree(x)
            || evaluateLimit(expr.exponent(), x, F.CInfinity, direction, engine).isReal())) {
      // with a bounded exponent the power of the quotient runs to 1 too
      IExpr base = leadingGrowthFactors(expr.base(), x, direction, logarithms, engine);
      return base.isPresent() ? F.Power(base, expr.exponent()) : F.NIL;
    }
    if (logarithms && expr.isLog() && isUnrewritableGrowth(expr.first(), x)) {
      // Log(f) = Log(h) + Log(f/h) with Log(f/h) -> 0: the quotient runs to 1, because Log(h)
      // diverges - each of the functions runs to Infinity or 0 exponentially or faster
      IExpr argument = leadingGrowthFactors(expr.first(), x, direction, logarithms, engine);
      return argument.isPresent() ? F.Log(argument) : F.NIL;
    }
    if (expr.isTimes()) {
      IASTAppendable result = F.TimesAlloc(expr.argSize());
      for (IExpr factor : (IAST) expr) {
        IExpr leading = leadingGrowthFactors(factor, x, direction, logarithms, engine);
        if (leading.isNIL()) {
          return F.NIL;
        }
        result.append(leading);
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * The leading term of the asymptotic expansion of <code>f(u)</code> for <code>u -&gt; Infinity</code>,
   * with <code>zeta = 2/3*u^(3/2)</code>: <code>AiryAi(u) ~ E^(-zeta)/(2*Sqrt(Pi)*u^(1/4))</code>,
   * <code>AiryBi(u) ~ E^zeta/(Sqrt(Pi)*u^(1/4))</code>, the derivatives with <code>u^(1/4)</code>
   * in the numerator, and <code>Subfactorial(u) ~ Gamma(u+1)/E</code>.
   */
  private static IExpr leadingAsymptotic(IAST f) {
    IExpr u = f.first();
    if (f.isAST(S.Subfactorial, 2)) {
      return F.Times(F.Gamma(F.Plus(u, F.C1)), F.Power(S.E, F.CN1));
    }
    IExpr zeta = F.Times(F.C2D3, F.Power(u, F.C3D2));
    IExpr quarter = F.Power(u, F.C1D4);
    IExpr sqrtPi = F.Sqrt(S.Pi);
    if (f.isAST(S.AiryAi, 2)) {
      return F.Times(F.C1D2, F.Exp(F.Negate(zeta)), F.Power(F.Times(sqrtPi, quarter), F.CN1));
    }
    if (f.isAST(S.AiryBi, 2)) {
      return F.Times(F.Exp(zeta), F.Power(F.Times(sqrtPi, quarter), F.CN1));
    }
    if (f.isAST(S.AiryAiPrime, 2)) {
      return F.Times(F.CN1D2, quarter, F.Exp(F.Negate(zeta)), F.Power(sqrtPi, F.CN1));
    }
    // AiryBiPrime
    return F.Times(quarter, F.Exp(zeta), F.Power(sqrtPi, F.CN1));
  }

  /**
   * The continuous closed form of an integer sequence of <code>x</code> in exponentials and
   * <code>Gamma</code>: Binet's formula for <code>Fibonacci</code> and <code>LucasL</code>, Gamma
   * quotients for <code>CatalanNumber</code> and <code>Binomial</code>.
   *
   * @return {@link F#NIL} if <code>e</code> is none of them
   */
  private static @AllowNIL IExpr growthRewrite(IExpr e, ISymbol x) {
    if (!e.isAST() || e.isFree(x, true)) {
      return F.NIL;
    }
    if (e.isAST(S.Fibonacci, 2)) {
      IExpr n = e.first();
      // (GoldenRatio^n - Cos(Pi*n)*GoldenRatio^(-n))/Sqrt(5)
      return F.Times(F.Power(F.C5, F.CN1D2), F.Subtract(F.Power(S.GoldenRatio, n),
          F.Times(F.Cos(F.Times(S.Pi, n)), F.Power(S.GoldenRatio, F.Negate(n)))));
    }
    if (e.isAST(S.LucasL, 2)) {
      IExpr n = e.first();
      // GoldenRatio^n + Cos(Pi*n)*GoldenRatio^(-n)
      return F.Plus(F.Power(S.GoldenRatio, n),
          F.Times(F.Cos(F.Times(S.Pi, n)), F.Power(S.GoldenRatio, F.Negate(n))));
    }
    if (e.isAST(S.CatalanNumber, 2)) {
      IExpr n = e.first();
      // Gamma(2*n+1)/(Gamma(n+1)^2*(n+1))
      return F.Times(F.Gamma(F.Plus(F.Times(F.C2, n), F.C1)),
          F.Power(F.Times(F.Sqr(F.Gamma(F.Plus(n, F.C1))), F.Plus(n, F.C1)), F.CN1));
    }
    if (e.isAST(S.Binomial, 3)) {
      IExpr n = e.first();
      IExpr k = e.second();
      // Gamma(n+1)/(Gamma(k+1)*Gamma(n-k+1))
      return F.Times(F.Gamma(F.Plus(n, F.C1)), F.Power(
          F.Times(F.Gamma(F.Plus(k, F.C1)), F.Gamma(F.Plus(F.Subtract(n, k), F.C1))), F.CN1));
    }
    return F.NIL;
  }

  /**
   * Entry point for Gruntz limit evaluation. Transforms the limit to x -> Infinity and delegates to
   * the recursive driver.
   */
  public static IExpr evaluateLimit(IExpr expr, ISymbol x, IExpr x0, Limit.Direction direction,
      EvalEngine engine) {
    if (expr.isFree(x)) {
      return expr;
    }

    // No nested Gruntz runs from inside our own series expansion - the ordinary heuristics
    // may still resolve the coefficient limit; see RunState.inSeries. (Even small
    // expressions must stay blocked: the recursive fan-out of the evalGruntz/taylorSeries
    // tree grinds regardless of the seed size.)
    if (RUN.get().inSeries) {
      return F.NIL;
    }

    // An unknown user function of the limit variable (e.g. a(n-2) from a recurrence fed
    // through Series by AsymptoticRSolveValue) has no defined growth class - SymPy's gruntz
    // raises "MRV set computation for UndefinedFunction is not allowed" for the same reason.
    // Without this gate the algorithm recurses through series/limit cycles on the opaque
    // function and can abort with "unexpected NIL expression encountered".
    final ISymbol variable = x;
    if (expr.has(e -> e.isAST() && !e.head().isBuiltInSymbol() && !e.isFree(variable, true),
        true)) {
      return F.NIL;
    }

    // 0^g(x) has no growth class: Exp(g*Log(0)) is Exp(-Infinity*g), whose sign of g decides
    // between 0 and ComplexInfinity; the power limit decides it from the real part of g
    if (expr.has(e -> e.isPower() && e.base().isZero() && !e.exponent().isFree(variable, true),
        true)) {
      return F.NIL;
    }

    // A piecewise-constant head has to be refused for a related reason: its derivative is zero, so
    // the Taylor expansion collapses to the value AT the point and the algorithm would report a
    // jump's midpoint value as the limit (UnitBox at 1/2 came back as 1 from both sides).
    if (expr.has(e -> e.isAST() && LeadTerm.isDiscontinuousHead(e.head())
        && !e.isFree(variable, true), true)) {
      return F.NIL;
    }

    // Integer sequences and special functions which grow exponentially in their argument have no
    // growth class of their own: rewrite them into exponentials and Gamma, or decline. Taken as a
    // function which varies like its argument, Fibonacci(n)^(1/n) came out 1.
    if (x0.isInfinity()) {
      if (expr.has(e -> isUnrewritableGrowth(e, variable), true)) {
        IExpr leading = leadingGrowthFactors(expr, variable, direction, false, engine);
        if (leading.isNIL()) {
          return F.NIL;
        }
        return evaluateLimit(engine.evaluate(leading), x, x0, direction, engine);
      }
      IExpr rewritten = expr.replaceAll(e -> growthRewrite(e, variable));
      if (rewritten.isPresent()) {
        return evaluateLimit(engine.evaluate(rewritten), x, x0, direction, engine);
      }
    }

    // Prevent infinite loops where Series expansions call Limit, which calls Gruntz again.
    // (The growth-comparison / sign caches are NOT cleared here: their entries are intrinsic
    // "as printed-variable -> +Infinity" facts, valid across the several Gruntz attempts one
    // user-level Limit makes. The Limit builtin clears them at its true top-level entry - see
    // clearSessionCaches.)
    int depth = RUN.get().gruntzDepth;
    if (depth > 3) {
      return F.NIL;
    }

    if (x0.isInfinity() && !IN_STIRLING_SUBSTITUTION.get() && hasDivergentGammaFamily(expr, x)) {
      // the mrv set of a Gamma comes from its Stirling series, but the rewrite would keep the
      // Gamma itself: expand it with a remainder symbol, and add terms while the limit depends
      // on the remainder
      ISymbol remainder = F.Dummy("stirlingR");
      IN_STIRLING_SUBSTITUTION.set(Boolean.TRUE);
      try {
        for (int terms : new int[] {1, 2, 4}) {
          IExpr result = withStirlingOrder(terms, remainder, () -> {
            IExpr substituted = Limit.replaceStirling(expr, variable, engine);
            if (substituted.equals(expr) || hasDivergentGammaFamily(substituted, variable)) {
              return F.NIL;
            }
            return evaluateLimit(engine.evaluate(substituted), variable, x0, direction, engine);
          });
          if (result.isNIL()) {
            break;
          }
          if (result.isFree(remainder)) {
            return result;
          }
        }
      } finally {
        IN_STIRLING_SUBSTITUTION.remove();
      }
      // no answer from the expansion: the rewrite below handles the Gamma itself
    }

    int oldRecursionLimit = engine.getRecursionLimit();
    try {
      RUN.get().gruntzDepth = depth + 1;

      // Give Gruntz enough recursion depth to perform deep symbolic algebra,
      // overriding any starvation caused by L'Hopital rule fallbacks.
      if (oldRecursionLimit < 1024) {
        engine.setRecursionLimit(1024);
      }

      // Properly handle TWO_SIDED limits by evaluating both directional paths.
      // If the right-sided and left-sided limits do not match, the limit is Indeterminate.
      if (direction == Limit.Direction.TWO_SIDED && !x0.isInfinity() && !x0.isNegativeInfinity()) {
        IExpr limitAbove = evaluateLimit(expr, x, x0, Limit.Direction.FROM_ABOVE, engine);
        if (!limitAbove.isPresent() || limitAbove.isNIL()) {
          return F.NIL;
        }
        IExpr limitBelow = evaluateLimit(expr, x, x0, Limit.Direction.FROM_BELOW, engine);
        if (!limitBelow.isPresent() || limitBelow.isNIL()) {
          return F.NIL;
        }

        if (limitAbove.equals(limitBelow)) {
          return limitAbove;
        } else {
          return S.Indeterminate;
        }
      }

      IExpr transformedExpr = expr;
      ISymbol z = F.Dummy("z");

      // Standardize all limits to z -> Infinity
      if (x0.isInfinity()) {
        transformedExpr = F.subst(expr, x, z);
      } else if (x0.isNegativeInfinity()) {
        transformedExpr = F.subst(expr, x, F.Negate(z));
      } else {
        // For x -> x0, substitute x = x0 +/- 1/z
        if (direction == Limit.Direction.FROM_BELOW) {
          transformedExpr = F.subst(expr, x, F.Subtract(x0, F.Power(z, F.CN1)));
        } else {
          // Approaching from above
          transformedExpr = F.subst(expr, x, F.Plus(x0, F.Power(z, F.CN1)));
        }
      }

      return evalGruntz(transformedExpr, z, engine, 0);
    } catch (RuntimeException rle) {
      // Catch RecursionLimitExceeded and evaluation loops gracefully - but never eat an
      // interrupt/timeout, those must reach the caller
      Errors.rethrowsInterruptException(rle);
      return F.NIL;
    } finally {
      RUN.get().gruntzDepth = depth;
      engine.setRecursionLimit(oldRecursionLimit);
    }
  }

  /**
   * Collapse a constant (limit-variable-free) limit result to its closed form. The exponential
   * continuity route returns <code>E^(lim c*Log(b))</code> literally, and the engine has no
   * auto-evaluation for e.g. <code>E^(3*Log(3))</code>; {@link S#Simplify} turns that into
   * <code>27</code>. Cheap because the argument no longer contains the limit variable.
   *
   * @return the simplified form, or <code>constant</code> unchanged when the simplification did not
   *         produce a well-defined result
   */
  static IExpr collapseConstant(IExpr constant, EvalEngine engine) {
    if (constant.isNumber() || constant.isSymbol()) {
      return constant;
    }
    try {
      IExpr simplified = engine.evalQuiet(F.Simplify(constant));
      if (simplified.isPresent() && simplified.isFree(S.Simplify)
          && simplified.isIndeterminateFree()) {
        return simplified;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return constant;
  }

  /**
   * The number of terms <code>B(2*k)/(2*k*(2*k-1)*z^(2*k-1))</code> of the Stirling series, and the
   * symbol which stands for the dropped ones, while a limit probes higher orders; <code>null</code>
   * for the first term alone.
   */
  private static final ThreadLocal<Object[]> STIRLING_ORDER = new ThreadLocal<>();

  /** {B(2*k)/(2*k*(2*k-1))} for k = 1..6 */
  private static final IExpr[] STIRLING_COEFFICIENTS = {F.QQ(1, 12), F.QQ(-1, 360),
      F.QQ(1, 1260), F.QQ(-1, 1680), F.QQ(1, 1188), F.QQ(-691, 360360)};

  /**
   * Evaluate <code>supplier</code> with the Stirling series cut after <code>terms</code> terms
   * plus <code>remainder/z^(2*terms+1)</code>.
   */
  static IExpr withStirlingOrder(int terms, ISymbol remainder,
      java.util.function.Supplier<IExpr> supplier) {
    Object[] previous = STIRLING_ORDER.get();
    STIRLING_ORDER.set(new Object[] {Math.min(terms, STIRLING_COEFFICIENTS.length), remainder});
    try {
      return supplier.get();
    } finally {
      if (previous == null) {
        STIRLING_ORDER.remove();
      } else {
        STIRLING_ORDER.set(previous);
      }
    }
  }

  /** <code>LogGamma(z) - (z*Log(z) - z + (1/2)*Log(2*Pi/z))</code> cut as set by STIRLING_ORDER. */
  private static IExpr stirlingCorrection(IExpr arg) {
    Object[] order = STIRLING_ORDER.get();
    int terms = order == null ? 1 : (Integer) order[0];
    IASTAppendable sum = F.PlusAlloc(terms + 1);
    for (int k = 1; k <= terms; k++) {
      sum.append(F.Times(STIRLING_COEFFICIENTS[k - 1], F.Power(arg, F.ZZ(1 - 2 * k))));
    }
    if (order != null) {
      sum.append(F.Times((ISymbol) order[1], F.Power(arg, F.ZZ(-1 - 2 * terms))));
    }
    return sum.oneIdentity0();
  }

  /**
   * Stirling's approximation <code>Gamma(z) ~ Sqrt(2*Pi/z) * E^(z*Log(z) - z + 1/(12*z))</code> -
   * only valid for a DIVERGENT argument; callers must check {@link Limit#divergesAtInfinity} first.
   * One truncation, shared by the mrv extraction and {@link Limit#replaceStirling}; inside
   * {@link #withStirlingOrder} the series has more terms and a remainder.
   */
  static IExpr stirlingGamma(IExpr arg, EvalEngine engine) {
    return engine.evaluate(F.Times(F.Power(F.Divide(F.Times(F.C2, S.Pi), arg), F.C1D2),
        F.Exp(F.Plus(F.Times(arg, F.Log(arg)), F.Negate(arg), stirlingCorrection(arg)))));
  }

  /**
   * Stirling's approximation <code>LogGamma(z) ~ z*Log(z) - z + (1/2)*Log(2*Pi/z) + 1/(12*z)</code>
   * - only valid for a DIVERGENT argument. One truncation, shared by the mrv extraction,
   * {@link #replaceLogStirling} and {@link Limit#replaceStirling}; inside
   * {@link #withStirlingOrder} the series has more terms and a remainder.
   */
  static IExpr stirlingLogGamma(IExpr arg, EvalEngine engine) {
    return engine.evaluate(F.Plus(F.Times(arg, F.Log(arg)), F.Negate(arg),
        F.Times(F.C1D2, F.Log(F.Divide(F.Times(F.C2, S.Pi), arg))), stirlingCorrection(arg)));
  }

  /**
   * <code>Log(Hyperfactorial(z)) ~ Log(Glaisher) + (z^2/2 + z/2 + 1/12)*Log(z) - z^2/4
   * - Sum(BernoulliB(2*k+2)/(2*k*(2*k+1)*(2*k+2)*z^(2*k)), {k, 1, terms})</code>, only valid for a
   * divergent argument; cut like {@link #stirlingLogGamma(IExpr, EvalEngine)}.
   */
  static IExpr stirlingLogHyperfactorial(IExpr z, EvalEngine engine) {
    return engine.evaluate(F.Plus(F.Log(S.Glaisher),
        F.Times(hyperfactorialExponent(z), F.Log(z)), hyperfactorialCorrection(z)));
  }

  /**
   * <code>Hyperfactorial(z)</code> as <code>Glaisher*z^(z^2/2+z/2+1/12)*E^(...)</code>, see
   * {@link #stirlingLogHyperfactorial(IExpr, EvalEngine)}: a power of <code>z</code> cancels in a
   * quotient.
   */
  static IExpr stirlingHyperfactorial(IExpr z, EvalEngine engine) {
    return engine.evaluate(F.Times(S.Glaisher, F.Power(z, hyperfactorialExponent(z)),
        F.Exp(hyperfactorialCorrection(z))));
  }

  /** <code>z^2/2 + z/2 + 1/12</code> */
  private static IExpr hyperfactorialExponent(IExpr z) {
    return F.Plus(F.Times(F.C1D2, F.Sqr(z)), F.Times(F.C1D2, z), F.QQ(1, 12));
  }

  private static IExpr hyperfactorialCorrection(IExpr z) {
    final Object[] order = STIRLING_ORDER.get();
    final int terms = order == null ? 1 : (Integer) order[0];
    final IASTAppendable sum = F.PlusAlloc(terms + 2);
    sum.append(F.Times(F.CN1D4, F.Sqr(z)));
    for (int k = 1; k <= terms; k++) {
      sum.append(F.Times(F.QQ(-1, 2L * k * (2 * k + 1) * (2 * k + 2)), F.BernoulliB(F.ZZ(2 * k + 2)),
          F.Power(z, F.ZZ(-2 * k))));
    }
    if (order != null) {
      sum.append(F.Times((ISymbol) order[1], F.Power(z, F.ZZ(-2 * terms - 2))));
    }
    return sum;
  }

  /**
   * Digamma asymptotics
   * <code>PolyGamma(0, z) ~ Log(principal) - 1/(2*tail) [- 1/(12*tail^2)]</code> - only valid for a
   * DIVERGENT argument. The principal and tail argument forms may differ deliberately: see
   * {@link Limit#digammaPrincipalArg} and {@link Limit#digammaTailArg}. The mrv extraction and
   * {@link #replaceLogStirling} only need the growth class and use the first order; a limit probing
   * the <code>1/z^2</code> order needs {@code secondOrder} (without it
   * <code>n^2*(psi(n+1) - Log(n) - 1/(2n))</code> collapses to a false <code>0</code> instead of
   * <code>-1/12</code>).
   */
  static IExpr digammaAsymptotic(IExpr principal, IExpr tail, boolean secondOrder,
      EvalEngine engine) {
    IExpr order1 = F.Plus(F.Log(principal), F.Negate(F.Divide(F.C1, F.Times(F.C2, tail))));
    if (!secondOrder) {
      return engine.evaluate(order1);
    }
    return engine
        .evaluate(F.Plus(order1, F.Negate(F.Divide(F.C1, F.Times(F.ZZ(12), F.Sqr(tail))))));
  }

  /** The most orders of magnitude of the constants for which values are computed. */
  private static final double MAX_CONSTANT_ORDERS = 1000.0;

  /**
   * The exponents <code>e</code> of two values <code>10^e</code> of <code>w</code> at which an
   * expression is close to its behaviour for <code>w</code> tending to <code>0</code>:
   * <code>10^-3</code> and <code>10^-6</code>, and smaller ones if the expression has large or small
   * constants. <code>1-10^8*w</code> is negative at <code>10^-6</code>.
   *
   * @return <code>null</code> if the constants are too large or too small
   */
  @Nullable
  private static int[] smallValues(IExpr expr, ISymbol w, EvalEngine engine) {
    final int[] root = {1};
    final double orders = constantOrders(expr, w, root, engine);
    if (orders < 2.0) {
      return new int[] {-3, -6};
    }
    if (!(orders * root[0] <= MAX_CONSTANT_ORDERS)) {
      return null;
    }
    final int shift = (int) Math.ceil(orders) * root[0];
    return new int[] {-3 - shift, -6 - 2 * shift};
  }

  /**
   * The sum of the orders of magnitude of all constants in <code>expr</code>, whatever their sign.
   *
   * @param root is set to the largest index of a root of an expression with <code>w</code>
   */
  private static double constantOrders(IExpr expr, ISymbol w, int[] root, EvalEngine engine) {
    if (expr.isFree(w)) {
      if (expr.isZero() || !expr.isNumericFunction()) {
        return 0.0;
      }
      // E^1000 is beyond the range of a double, its logarithm isn't
      final IExpr orders = engine.evalQuiet(F.N(F.Abs(F.Log10(F.Abs(expr)))));
      return orders.isReal() ? orders.evalf() : 0.0;
    }
    if (!expr.isAST()) {
      return 0.0;
    }
    if (expr.isPower() && expr.exponent().isReal()) {
      final IExpr exponent = expr.exponent();
      if (exponent.isFraction()) {
        int index = ((IFraction) exponent).denominator().toIntDefault();
        if (index > root[0] && index <= 12) {
          root[0] = index;
        }
      }
      return Math.max(1.0, Math.abs(exponent.evalf()))
          * constantOrders(expr.base(), w, root, engine);
    }
    double orders = 0.0;
    for (IExpr arg : (IAST) expr) {
      orders += constantOrders(arg, w, root, engine);
    }
    return orders;
  }

  /**
   * The numerical value of <code>expr</code> for <code>w = 10^exponent</code>, with the digits
   * for a difference of the size of <code>w</code> if it is far below the machine precision, as far
   * as the limit of the precision allows.
   */
  private static IExpr valueAt(IExpr expr, ISymbol w, int exponent, int[] exponents,
      EvalEngine engine) {
    final IExpr value = F.subst(expr, w, F.Power(F.C10, F.ZZ(exponent)));
    if (exponents[1] == -6) {
      return engine.evalQuiet(F.N(value));
    }
    final long digits = Math.min(30L - 2L * exponents[1], Config.MAX_PRECISION_APFLOAT);
    return engine.evalQuiet(F.N(value, F.ZZ(digits)));
  }

  /**
   * <code>Log(arg)</code> written as the sum <code>expanded</code> of the logarithms of its parts.
   * The two differ by a multiple of <code>2*Pi*I</code> if the arguments of the parts add up to
   * more than <code>Pi</code>, as for <code>(1+I*w)/(-1+I*w)</code>. The multiple is read off at
   * two {@link #smallValues(IExpr, ISymbol, EvalEngine) small values} of <code>w</code>;
   * without a numerical value, e.g. with a parameter, it is taken as <code>0</code>.
   *
   * @param split the sum of the logarithms before their own expansion
   * @return <code>Log(arg)</code> if the multiple isn't the same at both values
   */
  private static IExpr splitOnBranch(IExpr arg, IExpr split, IExpr expanded, ISymbol w,
      EvalEngine engine) {
    IExpr difference = F.Subtract(F.Log(arg), split);
    long k = Long.MIN_VALUE;
    final int[] exponents = smallValues(arg, w, engine);
    if (exponents == null) {
      return engine.evaluate(expanded);
    }
    for (int exponent : exponents) {
      IExpr numeric = valueAt(difference, w, exponent, exponents, engine);
      if (!numeric.isNumber()) {
        return engine.evaluate(expanded);
      }
      double turns = ((INumber) numeric).evalfc().getImaginary() / (2.0 * Math.PI);
      long kj = Math.round(turns);
      if (Math.abs(turns - kj) > 1.0e-6) {
        // cancellation left no digit
        return engine.evaluate(expanded);
      }
      if (k != Long.MIN_VALUE && k != kj) {
        return engine.evaluate(F.Log(arg));
      }
      k = kj;
    }
    return engine.evaluate(
        k == 0 ? expanded : F.Plus(expanded, F.Times(F.ZZ(2 * k), S.Pi, F.CI)));
  }

  /**
   * Whether the complex <code>arg</code> runs from below into a point of the negative real axis for
   * <code>w</code> tending to <code>0</code>, like <code>-2-I*Sqrt(w)</code>; judged at two
   * {@link #smallValues(IExpr, ISymbol, EvalEngine) small values} of <code>w</code>.
   */
  private static boolean approachesCutFromBelow(IExpr arg, ISymbol w, EvalEngine engine) {
    if (arg.isFree(w)) {
      return false;
    }
    final IReal[] imaginary = new IReal[2];
    final int[] exponents = smallValues(arg, w, engine);
    if (exponents == null) {
      return false;
    }
    for (int i = 0; i < 2; i++) {
      IExpr numeric = valueAt(arg, w, exponents[i], exponents, engine);
      if (!numeric.isNumber()) {
        return false;
      }
      imaginary[i] = ((INumber) numeric).im();
      if (!((INumber) numeric).re().isNegative() || !imaginary[i].isNegative()) {
        return false;
      }
      if (!(numeric instanceof ApcomplexNum)) {
        // an imaginary part of machine precision may be a rounding error
        final Complex value = ((INumber) numeric).evalfc();
        if (value.getImaginary() > -1.0e-12 * value.norm()) {
          return false;
        }
      }
    }
    return imaginary[1].multiply(F.C2).subtract(imaginary[0]).isPositive();
  }

  /**
   * Gruntz algorithm strictly requires expanding Log(f(w)/w^k) into Log(f(w)) - k*Log(w) before
   * passing to the series evaluator, to avoid limit cycles on the singularity.
   */
  private static IExpr expandGruntzLogs(IExpr expr, ISymbol w, EvalEngine engine) {
    if (expr.isFree(w)) {
      return expr;
    }

    if (expr.isLog()) {
      IExpr arg = expandGruntzLogs(expr.first(), w, engine);
      IExpr together = engine.evaluate(F.Together(arg));

      IExpr num = engine.evaluate(F.Numerator(together));
      IExpr den = engine.evaluate(F.Denominator(together));

      if (!den.isOne()) {
        // Log(n/d) == Log(n) - Log(d) up to 2*Pi*I: for real n, d it is Log(|n|) - Log(|d|), and
        // I*Pi if the quotient is negative
        int numSign = realSignNearZero(num, w, engine);
        int denSign = realSignNearZero(den, w, engine);
        if (numSign != 0 && denSign != 0) {
          return engine.evaluate(F.Plus(logOfAbs(num, numSign, w, engine),
              F.Negate(logOfAbs(den, denSign, w, engine)),
              numSign * denSign < 0 ? F.Times(F.CI, S.Pi) : F.C0));
        }
        return splitOnBranch(together, F.Subtract(F.Log(num), F.Log(den)),
            F.Subtract(expandGruntzLogs(F.Log(num), w, engine),
                expandGruntzLogs(F.Log(den), w, engine)),
            w, engine);
      }
      if (together.isTimes()) {
        IAST times = (IAST) together;
        IASTAppendable plus = F.PlusAlloc(times.size() + 1);
        // Log(a*b) == Log(a) + Log(b) up to 2*Pi*I as well: Log(-1*Log(1-w)) is real, not
        // I*Pi+Log(Log(1-w)). With the signs of real factors known, sum the Log of their
        // absolute values and add I*Pi for a negative product
        int sign = 1;
        int[] factorSigns = new int[times.size()];
        for (int i = 1; i < times.size() && sign != 0; i++) {
          factorSigns[i] = realSignNearZero(times.get(i), w, engine);
          sign = factorSigns[i] == 0 ? 0 : sign * factorSigns[i];
        }
        if (sign != 0) {
          for (int i = 1; i < times.size(); i++) {
            plus.append(logOfAbs(times.get(i), factorSigns[i], w, engine));
          }
          if (sign < 0) {
            plus.append(F.Times(F.CI, S.Pi));
          }
          return engine.evaluate(plus);
        }
        IASTAppendable logs = F.PlusAlloc(times.size());
        for (int i = 1; i < times.size(); i++) {
          logs.append(F.Log(times.get(i)));
          plus.append(expandGruntzLogs(F.Log(times.get(i)), w, engine));
        }
        return splitOnBranch(together, logs, plus, w, engine);
      }
      if (together.isPower()) {
        return splitOnBranch(together, F.Times(together.exponent(), F.Log(together.base())),
            F.Times(together.exponent(), expandGruntzLogs(F.Log(together.base()), w, engine)), w,
            engine);
      }
      // A Plus whose every addend carries a w-monomial factor (Log(w+w*z+w*z^7) from
      // rewriting Log(2^x+x^2)) - Together is a no-op on polynomials, so the den/Times
      // branches above never see it. Split off the uniform w^k: without this the series
      // machinery faces Log(w*R) which has NO Puiseux expansion and degrades to
      // dummy-variable garbage (leaked Log(y) coefficient turning
      // ((x^7+x+1)/(2^x+x^2))^(-1/x) into 1). The emitted Log(w) is substituted by -g
      // right after this pass.
      if (together.isPlus()) {
        IExpr[] factored = splitWFactor(together, w, engine);
        if (factored != null) {
          return engine.evaluate(F.Plus(F.Times(factored[0], F.Log(w)),
              expandGruntzLogs(F.Log(factored[1]), w, engine)));
        }
      }
      if (approachesCutFromBelow(together, w, engine)) {
        // the series takes the value of Log at the leading coefficient, which is the one above
        // the cut; -arg is in the right half-plane
        return engine.evaluate(
            F.Subtract(F.Log(F.expandAll(F.Negate(together), true, true)), F.Times(F.CI, S.Pi)));
      }
      // compare against the ORIGINAL inner argument, not the recursed `arg`: when the
      // recursion already split an inner log (Log(1/w+x) -> Log(1+x*w) - Log(w)) and
      // Together is then a no-op, comparing against `arg` discarded the inner rewrite and
      // returned the untouched expression (observed as a null series on Log(Log(1/w+x)))
      if (!together.equals(expr.first())) {
        return engine.evaluate(F.Log(together));
      }
      return expr;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IASTAppendable result = ast.copyHead();
      boolean changed = false;
      for (int i = 1; i <= ast.argSize(); i++) {
        IExpr arg = expandGruntzLogs(ast.get(i), w, engine);
        if (arg != ast.get(i)) {
          changed = true;
        }
        result.append(arg);
      }
      // only a rebuilt node needs the engine - re-evaluating every unchanged level of the
      // tree was one full evaluation per AST node
      return changed ? engine.evaluate(result) : expr;
    }
    return expr;
  }

  /**
   * <code>Log(Abs(factor))</code> of a factor of known real sign: a positive one is expanded
   * further, a negative one is kept as <code>Log(-factor)</code>, because splitting it again would
   * meet the same sign.
   */
  private static IExpr logOfAbs(IExpr factor, int sign, ISymbol w, EvalEngine engine) {
    if (factor.isNumber()) {
      return F.Log(F.Abs(factor));
    }
    return sign > 0 ? expandGruntzLogs(F.Log(factor), w, engine) : F.Log(F.Negate(factor));
  }

  /**
   * The sign of a real function of <code>w</code> as <code>w-&gt;0+</code>. The structural sign of
   * <code>f(1/y)</code> for large <code>y</code> decides where it is known, with one machine value
   * to show that <code>f</code> is real there; otherwise three small values of <code>w</code>,
   * evaluated with 30 digits, have to agree.
   *
   * @return <code>1</code> or <code>-1</code>, or <code>0</code> if the function isn't real there
   *         or the sign cannot be decided
   */
  private static int realSignNearZero(IExpr f, ISymbol w, EvalEngine engine) {
    if (f.isNumber()) {
      return f.isReal() ? ((IReal) f).complexSign() : 0;
    }
    ISymbol y = F.Dummy("y");
    IExpr atInfinity = engine.evaluate(F.subst(f, w, F.Power(y, F.CN1)));
    int structural = signStructural(atInfinity, y, engine, 0);
    if (structural == 1 || structural == -1) {
      IExpr value = engine.evalQuiet(F.N(F.subst(f, w, F.QQ(1, 1000000000))));
      return value.isReal() ? structural : 0;
    }
    int sign = 0;
    for (IExpr sample : new IExpr[] {F.QQ(1, 1000000), F.QQ(1, 1000000000),
        F.Power(F.C10, F.ZZ(-15))}) {
      IExpr value = engine.evalQuiet(F.N(F.subst(f, w, sample), F.ZZ(30)));
      if (!value.isReal()) {
        return 0;
      }
      int s = ((IReal) value).complexSign();
      if (s == 0 || (sign != 0 && s != sign)) {
        return 0;
      }
      sign = s;
    }
    return sign;
  }

  /**
   * Converts hyperbolic functions to exponentials. Gruntz algorithm extracts growth based strictly
   * on Exp and Log. If hyperbolics are left intact, they act as opaque constants during rewrite and
   * series expansion, causing limits to falsely evaluate to 0.
   */
  private static IExpr expandHyperbolics(IExpr expr, EvalEngine engine) {
    return expandHyperbolics(expr, engine, null);
  }

  /**
   * Converts hyperbolic functions to exponentials, like
   * {@link #expandHyperbolics(IExpr, EvalEngine)}, but when <code>variable</code> is non-null only
   * applications whose argument depends on it are rewritten. {@link Limit#evalLimit} uses this for
   * its hyperbolic-to-exponential retry: unlike a blanket <code>TrigToExp</code> it neither
   * complexifies circular trig in the same expression (Sin would become I-exponentials) nor blows
   * hyperbolic CONSTANTS like <code>Sinh(1)</code> into <code>(E-1/E)/2</code> forms the result
   * never re-simplifies (issue #42).
   */
  static IExpr expandHyperbolics(IExpr expr, EvalEngine engine, ISymbol variable) {
    if (!expr.has(y -> y.isFunctionID(ID.Sinh, ID.Cosh, ID.Tanh, ID.Coth, ID.Sech, ID.Csch),
        true)) {
      return expr;
    }
    IExpr rewritten = F.subst(expr, y -> {
      if (variable != null && y.isFunctionID(ID.Sinh, ID.Cosh, ID.Tanh, ID.Coth, ID.Sech, ID.Csch)
          && ((IAST) y).argSize() == 1 && ((IAST) y).arg1().isFree(variable, true)) {
        // a hyperbolic CONSTANT in variable-gated mode - leave it intact
        return F.NIL;
      }
      if (y.isAST(S.Sinh, 2)) {
        return engine
            .evaluate(F.Times(F.C1D2, F.Subtract(F.Exp(y.first()), F.Exp(F.Negate(y.first())))));
      } else if (y.isAST(S.Cosh, 2)) {
        return engine
            .evaluate(F.Times(F.C1D2, F.Plus(F.Exp(y.first()), F.Exp(F.Negate(y.first())))));
      } else if (y.isAST(S.Tanh, 2)) {
        IExpr ePos = F.Exp(y.first());
        IExpr eNeg = F.Exp(F.Negate(y.first()));
        return engine.evaluate(F.Divide(F.Subtract(ePos, eNeg), F.Plus(ePos, eNeg)));
      } else if (y.isAST(S.Coth, 2)) {
        IExpr ePos = F.Exp(y.first());
        IExpr eNeg = F.Exp(F.Negate(y.first()));
        return engine.evaluate(F.Divide(F.Plus(ePos, eNeg), F.Subtract(ePos, eNeg)));
      } else if (y.isAST(S.Sech, 2)) {
        return engine
            .evaluate(F.Divide(F.C2, F.Plus(F.Exp(y.first()), F.Exp(F.Negate(y.first())))));
      } else if (y.isAST(S.Csch, 2)) {
        return engine
            .evaluate(F.Divide(F.C2, F.Subtract(F.Exp(y.first()), F.Exp(F.Negate(y.first())))));
      }
      return F.NIL;
    });
    return rewritten.isPresent() ? rewritten : expr;
  }

  /**
   * Bypasses Symja's evaluation engine to directly extract the mathematical logarithm of
   * exponential functions, preventing L'Hopital ratio limits from falsely evaluating to 0.
   */
  private static IExpr getLog(IExpr expr, EvalEngine engine) {
    if (expr.isExp()) {
      return expr.exponent();
    }
    return engine.evaluate(F.PowerExpand(F.Log(expr)));
  }

  /**
   * Extracts a strictly positive representative growth term 'g' from the MRV set.
   */
  public static IExpr getRepresentativeG(IAST mrvSet, ISymbol x, EvalEngine engine) {
    if (mrvSet.isEmpty()) {
      return F.NIL;
    }

    try {
      IExpr firstElement = mrvSet.arg1();

      int signElement = signInf(firstElement, x, engine);
      IExpr posElement =
          (signElement == -1) ? engine.evaluate(F.Negate(firstElement)) : firstElement;

      IExpr g = getLog(posElement, engine);

      int sign = signInf(g, x, engine);

      if (!F.isPresent(sign)) {
        // If we cannot rigorously prove that the decay variable w = Exp(-g) -> 0,
        // the series expansion will evaluate over mathematically invalid bounds.
        return F.NIL;
      }
      if (sign == -1) {
        return engine.evaluate(F.Negate(g));
      }
      return g;
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return F.NIL;
    }
  }

  /**
   * An exponential <code>E^f</code> whose exponent has an APPARENT <code>w</code>-pole (e.g.
   * <code>E^(1/w - Log(1+w)/w^2)</code>) defeats seriesDataRecursive even when the singular parts
   * cancel. Where the exponent's own series turns out regular (minExponent &gt;= 0), substitute its
   * truncated normal form so the outer series composition succeeds.
   */
  private static IExpr preExpandExpExponents(IExpr rewritten, ISymbol w, EvalEngine engine) {
    final ISymbol wf = w;
    IExpr result = F.subst(rewritten, e -> {
      if (e.isExp()) {
        IExpr f = e.exponent();
        if (f.has(p -> p.isPower() && p.base().equals(wf) && p.exponent().isNegativeResult(),
            true)) {
          RunState run = RUN.get();
          boolean oldInSeries = run.inSeries;
          run.inSeries = true;
          try {
            ASTSeriesData fs = ASTSeriesData.seriesDataRecursive(f, wf, F.C0, 4, -1, engine);
            if (fs != null && fs.minExponent() >= 0) {
              return F.Exp(engine.evaluate(fs.normal(false)));
            }
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
          } finally {
            run.inSeries = oldInSeries;
          }
        }
      }
      return F.NIL;
    });
    return result.isPresent() ? result : rewritten;
  }

  /**
   * Structural leading-power extraction for the decay variable <code>w -> 0+</code>: returns
   * <code>{exponent, coefficient}</code> such that <code>e ~ coefficient * w^exponent</code>,
   * treating every non-<code>w</code> symbol as a nonzero constant. Exponents may be irrational
   * (e.g. <code>1-Log(5)/Log(3)</code>) and are compared numerically. Conservative: returns
   * <code>null</code> for any shape it cannot analyze soundly (the caller must then give up rather
   * than risk a wrong value).
   */
  private static IExpr[] leadingWPower(IExpr e, ISymbol w, EvalEngine engine) {
    if (e.isFree(w)) {
      return e.isZero() ? null : new IExpr[] {F.C0, e};
    }
    if (e.equals(w)) {
      return new IExpr[] {F.C1, F.C1};
    }
    if (e.isPower()) {
      IExpr base = e.base();
      IExpr exponent = e.exponent();
      if (exponent.isFree(w)) {
        if (base.equals(w)) {
          return new IExpr[] {exponent, F.C1};
        }
        IExpr[] b = leadingWPower(base, w, engine);
        if (b == null) {
          return null;
        }
        // (c*w^v)^k = c^k * w^(v*k) (valid on the positive real branch used by Gruntz)
        return new IExpr[] {F.Times(b[0], exponent), F.Power(b[1], exponent)};
      }
      if (base == S.E) {
        // E^f: only a plain w-power analysis survives if f converges as w->0+
        IExpr[] f = leadingWPower(exponent, w, engine);
        if (f == null) {
          return null;
        }
        double fv = engine.evaluate(f[0]).evalfNaN();
        if (Double.isNaN(fv)) {
          return null;
        }
        if (fv > 1.0e-9) {
          return new IExpr[] {F.C0, F.C1}; // f -> 0, E^f -> 1
        }
        if (fv < -1.0e-9) {
          return null; // f diverges: E^f is not a w-power
        }
        return new IExpr[] {F.C0, F.Exp(f[1])}; // f -> constant
      }
      return null;
    }
    if (e.isTimes()) {
      IASTAppendable expSum = F.PlusAlloc(e.argSize());
      IASTAppendable coeffProd = F.TimesAlloc(e.argSize());
      for (int i = 1; i <= e.argSize(); i++) {
        IExpr[] p = leadingWPower(((IAST) e).get(i), w, engine);
        if (p == null) {
          return null;
        }
        expSum.append(p[0]);
        coeffProd.append(p[1]);
      }
      return new IExpr[] {expSum.oneIdentity0(), coeffProd.oneIdentity1()};
    }
    if (e.isPlus()) {
      IExpr minExp = null;
      double minVal = Double.POSITIVE_INFINITY;
      IASTAppendable coeffSum = F.PlusAlloc(e.argSize());
      // first pass: find the minimal exponent numerically
      IExpr[][] parts = new IExpr[e.argSize()][];
      double[] vals = new double[e.argSize()];
      for (int i = 1; i <= e.argSize(); i++) {
        IExpr[] p = leadingWPower(((IAST) e).get(i), w, engine);
        if (p == null) {
          return null;
        }
        double v = engine.evaluate(p[0]).evalfNaN();
        if (Double.isNaN(v)) {
          return null;
        }
        parts[i - 1] = p;
        vals[i - 1] = v;
        if (v < minVal) {
          minVal = v;
          minExp = p[0];
        }
      }
      for (int i = 0; i < parts.length; i++) {
        if (vals[i] < minVal + 1.0e-9) {
          coeffSum.append(parts[i][1]);
        }
      }
      IExpr coefficient = engine.evaluate(coeffSum.oneIdentity0());
      if (coefficient.isZero()) {
        return null; // leading terms cancel - deeper analysis needed than we can do here
      }
      return new IExpr[] {minExp, coefficient};
    }
    if (e.isLog()) {
      IExpr[] f = leadingWPower(e.first(), w, engine);
      if (f == null) {
        return null;
      }
      double fv = engine.evaluate(f[0]).evalfNaN();
      if (Double.isNaN(fv)) {
        return null;
      }
      if (Math.abs(fv) <= 1.0e-9) {
        return new IExpr[] {F.C0, F.Log(f[1])}; // Log of a finite nonzero limit
      }
      return null; // Log diverges logarithmically - not a plain w-power
    }
    return null;
  }

  /**
   * The constant sum of logarithms <code>expr</code> with the logarithms merged, or {@link F#NIL}.
   * <code>Log(a)+Log(b) == Log(a*b)</code> holds only up to a multiple of <code>2*Pi*I</code>, so a
   * merged sum which is numerically different is not used, and a sum without a numerical value
   * merges only the logarithms of positive arguments.
   */
  private static IExpr combinedConstantLogs(IExpr expr, EvalEngine engine) {
    IExpr combined = engine.evalQuiet(logCombine(expr, true));
    if (combined.isNIL() || combined.equals(expr)) {
      return combined;
    }
    IExpr before = engine.evalQuiet(F.N(expr));
    IExpr after = engine.evalQuiet(F.N(combined));
    if (!before.isNumber() || !after.isNumber()) {
      // not to be checked, e.g. with parameters: only the logarithms of positive arguments merge
      return engine.evalQuiet(logCombine(expr, false));
    }
    Complex b = ((INumber) before).evalfc();
    Complex a = ((INumber) after).evalfc();
    if (b.subtract(a).norm() > 1.0e-8 * (1.0 + b.norm())) {
      return F.NIL;
    }
    return combined;
  }

  public static IExpr logCombine(IExpr expr) {
    return logCombine(expr, false);
  }

  // Recursive AST traversal to find and combine Plus structures anywhere
  public static IExpr logCombine(IExpr expr, boolean force) {
    return logCombine(expr, force, null, false);
  }

  /**
   * All logarithms merged for <code>x</code> tending to <code>Infinity</code>
   * (<code>-Infinity</code> if <code>negative</code>), with the multiple of <code>2*Pi*I</code>
   * which a merge changes added back.
   */
  public static IExpr logCombineAtInfinity(IExpr expr, ISymbol x, boolean negative) {
    return logCombine(expr, true, x, negative);
  }

  private static IExpr logCombine(IExpr expr, boolean force, ISymbol x, boolean negative) {
    if (expr.isPlus()) {
      IExpr combined = combinePlusLogs((IAST) expr, force, x, negative);
      if (combined != expr && combined.isAST()) {
        return mapLogCombine((IAST) combined, force, x, negative);
      }
      return combined;
    } else if (expr.isAST()) {
      return mapLogCombine((IAST) expr, force, x, negative);
    }
    return expr;
  }

  private static IExpr mapLogCombine(IAST ast, boolean force, ISymbol x, boolean negative) {
    IASTAppendable result = F.ast(ast.head(), ast.argSize());
    boolean changed = false;
    for (int i = 1; i <= ast.argSize(); i++) {
      IExpr arg = logCombine(ast.get(i), force, x, negative);
      if (arg != ast.get(i)) {
        changed = true;
      }
      result.append(arg);
    }
    return changed ? F.eval(result) : ast;
  }

  /**
   * Finds the Most Rapidly Varying (MRV) set of subexpressions as x -> Infinity.
   */
  public static IExpr mrv(IExpr expr, ISymbol x, EvalEngine engine) {
    if (expr.isFree(x)) {
      return F.NIL;
    }

    if (expr.equals(x)) {
      return F.List(x);
    }

    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      if (ast.isValidBuiltInFunction()) {
        IExpr head = ast.head();
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Derivative:
          case ID.Integrate:
          case ID.Limit:
          case ID.Sum:
          case ID.O:
          case ID.Product:
            // Do not traverse into scoping constructs or limits to avoid recursive evaluation
            // traps
            return F.NIL;
          case ID.Plus:
          case ID.Times: {
            IExpr currentMrv = F.NIL;
            for (int i = 1; i <= ast.argSize(); i++) {
              IExpr argMrv = mrv(ast.get(i), x, engine);
              currentMrv = mrvMax(currentMrv, argMrv, x, engine);
            }
            return currentMrv;
          }

          case ID.Power: {
            IExpr base = ast.base();
            IExpr exponent = ast.exponent();

            if (base == S.E) {
              IExpr argMrv = mrv(exponent, x, engine);
              // Gruntz restriction: Exp(f) is only rapidly varying if f diverges - see
              // mrvExponentLimit for how that limit is computed.
              if (divergesToInfinity(mrvExponentLimit(exponent, x, engine))) {
                IExpr expSet = F.List(ast);
                return mrvMax(expSet, argMrv, x, engine);
              }
              return argMrv;
            }

            if (exponent.isFree(x)) {
              return mrv(base, x, engine);
            }

            if (base.isFree(x)) {
              // To bypass evaluation loops, mathematically treat base^exponent directly
              // as its expansion E^(exponent * Log(base)) without writing it to an AST.
              // The SAME Gruntz restriction as the E-case applies: b^f is rapidly varying
              // only when f diverges (b != 1 - the engine already collapsed 1^f; a constant
              // Log(b) factor cannot change divergence). Without the gate a bounded power
              // like 2^(1/x) becomes a bogus mrv candidate that every later growth
              // comparison has to demote at full cost.
              IExpr argMrv = mrv(exponent, x, engine);
              if (divergesToInfinity(mrvExponentLimit(exponent, x, engine))) {
                IExpr expSet = F.List(ast);
                return mrvMax(expSet, argMrv, x, engine);
              }
              return argMrv;
            }

            try {
              IExpr logExpr = engine.evaluate(F.Times(exponent, F.Log(base)));
              IExpr argMrv = mrv(logExpr, x, engine);
              if (DEBUG) {
                System.out.println("MRV power-case " + ast + " argMrv=" + argMrv);
              }
              // f(x)^g(x) == E^(g*Log(f)): rapidly varying only when that exponent
              // diverges - (1+1/x)^x has g*Log(f) -> 1 and must NOT enter the mrv set
              // (the E-case restriction, applied uniformly).
              if (divergesToInfinity(mrvExponentLimit(logExpr, x, engine))) {
                return mrvMax(F.List(ast), argMrv, x, engine);
              }
              return argMrv;
            } catch (RuntimeException e) {
              Errors.rethrowsInterruptException(e);
              if (DEBUG) {
                System.out.println("MRV power-catch " + ast + " : " + e);
              }
              return F.NIL;
            }
          }

          case ID.Log: {
            return mrv(ast.arg1(), x, engine);
          }

          case ID.Sinh:
          case ID.Cosh:
          case ID.Tanh:
            try {
              // Convert hyperbolics to exponentials so Gruntz can analyze their growth
              IExpr rewritten = engine.evaluate(F.TrigToExp(ast));

              // If the engine couldn't rewrite the expression, abort to
              // prevent an infinite StackOverflow loop.
              if (rewritten.equals(ast)) {
                return F.NIL;
              }

              return mrv(rewritten, x, engine);
            } catch (RuntimeException e) {
              Errors.rethrowsInterruptException(e);
              return F.NIL;
            }
          case ID.Factorial: {
            // x! -> Gamma(x + 1)
            IExpr arg = ast.arg1();
            IExpr rewritten = engine.evaluate(F.Gamma(F.Plus(arg, F.C1)));
            return mrv(rewritten, x, engine);
          }
          case ID.Pochhammer: {
            // Pochhammer(a, b) -> Gamma(a + b) / Gamma(a)
            IExpr a = ast.arg1();
            IExpr b = ast.arg2();
            IExpr rewritten = engine.evaluate(F.Divide(F.Gamma(F.Plus(a, b)), F.Gamma(a)));
            return mrv(rewritten, x, engine);
          }
          case ID.Gamma: {
            // Stirling's Approximation maps Gamma growth strictly to Exp and Log,
            // but is only valid for a divergent argument; otherwise Gamma is a
            // continuous function of its argument and varies exactly as fast.
            IExpr arg = ast.arg1();
            if (!divergesAtInfinity(arg, x)) {
              return mrv(arg, x, engine);
            }
            return mrv(stirlingGamma(arg, engine), x, engine);
          }
          case ID.LogGamma: {
            // Asymptotic expansion of LogGamma isolates polynomial/logarithmic variation;
            // like Stirling it requires a divergent argument.
            IExpr arg = ast.arg1();
            if (!divergesAtInfinity(arg, x)) {
              return mrv(arg, x, engine);
            }
            return mrv(stirlingLogGamma(arg, engine), x, engine);
          }
          case ID.PolyGamma: {
            // Digamma asymptotics: PolyGamma(0, z) ~ Log(z) - 1/(2z) for a divergent
            // argument free of nested PolyGamma (un-expanded psi-in-psi towers grind;
            // Log-bearing arguments like PolyGamma(0, Log(x)) are handled fine since the
            // compareGrowth/logw hardening). Without the substitution the function is
            // treated as an opaque constant and E^PolyGamma(0,x)/x wrongly collapses to 0.
            if (ast.argSize() == 2 && ast.arg1().isZero()
                && ast.arg2().isFree(t -> t.isAST(S.PolyGamma), true)) {
              IExpr arg = ast.arg2();
              if (!divergesAtInfinity(arg, x)) {
                return mrv(arg, x, engine);
              }
              IExpr digamma = digammaAsymptotic(arg, digammaTailArg(arg, x, engine), false, engine);
              return mrv(digamma, x, engine);
            }
            IExpr currentMrvPG = F.NIL;
            for (int i = 1; i <= ast.argSize(); i++) {
              IExpr argMrv = mrv(ast.get(i), x, engine);
              currentMrvPG = mrvMax(currentMrvPG, argMrv, x, engine);
            }
            return currentMrvPG;
          }
          default:
            IExpr currentMrv = F.NIL;
            for (int i = 1; i <= ast.argSize(); i++) {
              IExpr argMrv = mrv(ast.get(i), x, engine);
              currentMrv = mrvMax(currentMrv, argMrv, x, engine);
            }
            return currentMrv;
        }
      }
    }

    return F.NIL;
  }

  /**
   * The limit of an exponent expression as <code>x -&gt; Infinity</code>, shared by the mrv
   * {@code Power} cases. For Log/Exp-bearing exponents decide via the Gruntz limit itself (sympy's
   * mrv calls limitinf here, not a heuristic engine): tower exponents whose heuristic limit grinds
   * for the whole time budget (thesis 8.20's log-nest ratio) resolve in milliseconds this way.
   * Plain polynomial exponents - including the E^u artifacts the moveup substitution itself creates
   * - MUST use the cheap heuristic path, otherwise
   * <code>evalGruntz(x) -&gt; moveup E^u -&gt; evalGruntz(u) -&gt; ...</code> recurses forever
   * (observed as StackOverflow).
   */
  private static IExpr mrvExponentLimit(IExpr exponent, ISymbol x, EvalEngine engine) {
    IExpr argLimit = F.NIL;
    if (exponent.has(t -> t.isLog() || t.isExp(), true) && RUN.get().mrvExpDepth < 20) {
      RUN.get().mrvExpDepth++;
      try {
        argLimit = evalGruntz(exponent, x, engine);
      } finally {
        RUN.get().mrvExpDepth--;
      }
    }
    if (argLimit.isNIL()) {
      argLimit = evalLimitQuiet(exponent, infinityLimitData(x));
    }
    if (dependsOnParameter(argLimit) && !exponent.isFree(p -> p.isVariable() && !p.equals(x), false)) {
      RUN.get().undecidedExponents.add(exponent);
    }
    return argLimit;
  }

  /** Is it a parameter which decides whether the limit is infinite, as in Infinity^p? */
  private static boolean dependsOnParameter(IExpr limit) {
    if (limit.isNIL() || limit.isConditionalExpression()) {
      return true;
    }
    if (limit.isDirectedInfinity()) {
      return !limit.isNumericFunction(true) && !limit.isFree(p -> p.isVariable(), false);
    }
    return !limit.isFree(e -> e.isDirectedInfinity() || e.isAST(S.Limit), false);
  }

  /** True for +/-Infinity or any DirectedInfinity - the divergence the mrv E-case requires. */
  private static boolean divergesToInfinity(IExpr limit) {
    return limit.isInfinity() || limit.isNegativeInfinity() || limit.isDirectedInfinity();
  }

  private static IExpr mrvMax(IExpr mrv1, IExpr mrv2, ISymbol x, EvalEngine engine) {
    if (!mrv1.isPresent() || mrv1.isNIL())
      return mrv2;
    if (!mrv2.isPresent() || mrv2.isNIL())
      return mrv1;

    IExpr f = ((IAST) mrv1).arg1();
    IExpr g = ((IAST) mrv2).arg1();

    int cmp = compareGrowth(f, g, x, engine);

    if (cmp == 1) {
      return mrv1;
    } else if (cmp == -1) {
      return mrv2;
    } else {
      IASTAppendable merged = F.ListAlloc();
      merged.appendArgs((IAST) mrv1);
      merged.appendArgs((IAST) mrv2);
      return merged;
    }
  }

  static IExpr replaceLogStirling(IExpr expr, ISymbol x, EvalEngine engine) {
    if (expr.isFree(x)) {
      return expr;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IExpr head = ast.head();

      // Match Log(Gamma(...)), Log(Factorial(...)), Log(Pochhammer(...))
      if (head == S.Log && ast.arg1().isAST()) {
        IAST innerAst = (IAST) ast.arg1();
        switch (innerAst.validHeadID()) {
          case ID.Factorial: {
            // Log(x!) -> Log(Gamma(x+1))
            IExpr arg = replaceLogStirling(innerAst.arg1(), x, engine);
            return replaceLogStirling(engine.evaluate(F.Log(F.Gamma(F.Plus(arg, F.C1)))), x,
                engine);
          }
          case ID.Pochhammer: {
            // Log(Pochhammer(a, b)) -> Log(Gamma(a+b)) - Log(Gamma(a))
            IExpr a = replaceLogStirling(innerAst.arg1(), x, engine);
            IExpr b = replaceLogStirling(innerAst.arg2(), x, engine);
            return engine
                .evaluate(F.Subtract(replaceLogStirling(F.Log(F.Gamma(F.Plus(a, b))), x, engine),
                    replaceLogStirling(F.Log(F.Gamma(a)), x, engine)));
          }
          case ID.Gamma: {
            // Log(Gamma(z)) ~ z*Log(z) - z + (1/2)*Log(2*Pi/z) + 1/(12*z)
            // (Stirling - only valid for a divergent argument)
            IExpr arg = replaceLogStirling(innerAst.arg1(), x, engine);
            if (!divergesAtInfinity(arg, x)) {
              return F.Log(F.Gamma(arg));
            }
            return stirlingLogGamma(arg, engine);
          }
          case ID.Hyperfactorial: {
            IExpr arg = replaceLogStirling(innerAst.arg1(), x, engine);
            return divergesAtInfinity(arg, x) ? stirlingLogHyperfactorial(arg, engine)
                : F.Log(F.Hyperfactorial(arg));
          }
        }
      } else if (head == S.LogGamma) {
        IExpr arg = replaceLogStirling(ast.arg1(), x, engine);
        if (!divergesAtInfinity(arg, x)) {
          return F.LogGamma(arg);
        }
        return stirlingLogGamma(arg, engine);
      } else if (head == S.PolyGamma && ast.argSize() == 2 && ast.arg1().isZero()) {
        // Digamma: PolyGamma(0, z) ~ Log(z) - 1/(2z) for a divergent argument free of
        // nested PolyGamma (the arg was already recursed, so psi(psi(x)) arrives here
        // with the inner level expanded; Log-bearing args are fine - see mrv PolyGamma)
        IExpr arg = replaceLogStirling(ast.arg2(), x, engine);
        if (!divergesAtInfinity(arg, x) || !arg.isFree(t -> t.isAST(S.PolyGamma), true)) {
          return F.PolyGamma(F.C0, arg);
        }
        return digammaAsymptotic(digammaPrincipalArg(arg, ast.arg2(), x, engine),
            digammaTailArg(arg, x, engine), false, engine);
      }

      // Map across standard AST nodes
      IASTAppendable result = F.ast(head, ast.argSize());
      for (int i = 1; i <= ast.argSize(); i++) {
        result.append(replaceLogStirling(ast.get(i), x, engine));
      }
      return engine.evaluate(result);
    }
    return expr;
  }

  /**
   * Recursively rewrites the expression E in terms of the decay variable w.
   *
   * <p>
   * Returns {@link F#NIL} when the rewrite cannot be completed for <b>any</b> mrv element. Failing
   * hard is essential for soundness: a partially rewritten expression leaves a most rapidly varying
   * subterm in place, and the subsequent w-series expansion would treat it as a constant
   * coefficient - producing a wrong leading term instead of an honest "don't know" (e.g. a tower
   * difference where one exponential rewrites to <code>1/w</code> and the other stays would
   * series-expand to a spurious <code>+Infinity</code>).
   */
  public static IExpr rewrite(IExpr expr, IAST mrvSet, IExpr g, ISymbol x, ISymbol w,
      EvalEngine engine) {
    if (expr.isFree(x)) {
      return expr;
    }

    if (mrvSet.contains(expr)) {
      try {
        IExpr f = getLog(expr, engine);
        IExpr ratio = engine.evaluate(F.Divide(f, g));

        IExpr c;
        if (ratio.isFree(x)) {
          c = ratio;
        } else {
          // Every mrv element spawns a full heuristic limit evaluation here; on nested
          // Gamma/exponential towers those evaluations re-enter Gruntz and this rewrite,
          // stacking a whole engine per tower level until StackOverflowError. Cap the
          // nesting - an uncomputed c aborts the whole rewrite (graceful NIL upstream).
          RunState run = RUN.get();
          String ratioKey = x.toString() + '\0' + ratio.toString();
          IExpr cachedRatioLimit = run.rewriteRatioCache.get(ratioKey);
          if (cachedRatioLimit != null) {
            c = cachedRatioLimit;
          } else {
            int ratioDepth = run.rewriteRatioDepth;
            if (ratioDepth >= 4) {
              return F.NIL;
            }
            run.rewriteRatioDepth = ratioDepth + 1;
            try {
              c = evalLimitQuiet(ratio, infinityLimitData(x));
            } finally {
              run.rewriteRatioDepth = ratioDepth;
            }
            if (c.isPresent() && !c.isIndeterminate() && c.isFree(S.Limit, true)
                && c.isFree(S.Derivative, true) && c.isFree(x)) {
              run.rewriteRatioCache.put(ratioKey, c);
            }
          }
        }

        if (c.isIndeterminate() || c.isNIL() || !c.isFree(S.Limit, true)
            || !c.isFree(S.Derivative, true) || !c.isFree(x)) {
          return F.NIL;
        }

        IExpr remainder = engine.evaluate(F.Subtract(f, F.Times(c, g)));
        final RunState active = RUN.get();
        final IExpr element = F.list(expr, w);
        if (!active.rewriteElements.add(element)) {
          // the remainder of this element contains the element itself: the rewrite never ends
          return F.NIL;
        }
        IExpr rewrittenRemainder;
        try {
          rewrittenRemainder = rewrite(remainder, mrvSet, g, x, w, engine);
        } finally {
          active.rewriteElements.remove(element);
        }
        if (rewrittenRemainder.isNIL()) {
          return F.NIL;
        }

        IExpr wPart = engine.evaluate(F.Power(w, F.Negate(c)));
        IExpr expRemainder = engine.evaluate(F.Exp(rewrittenRemainder));

        return engine.evaluate(F.Times(wPart, expRemainder));
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
        return F.NIL;
      }
    }

    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IExpr head = ast.head();

      if (head == S.Limit || head == S.Derivative || head == S.Integrate
          || head == S.Sum || head == S.Product || head == S.O) {
        return expr;
      }

      IASTAppendable rewrittenAST = F.ast(head, ast.argSize());
      for (int i = 1; i <= ast.argSize(); i++) {
        IExpr rewrittenArg = rewrite(ast.get(i), mrvSet, g, x, w, engine);
        if (rewrittenArg.isNIL()) {
          return F.NIL;
        }
        rewrittenAST.append(rewrittenArg);
      }

      try {
        return engine.evaluate(rewrittenAST);
      } catch (RuntimeException e) {
        Errors.rethrowsInterruptException(e);
        return F.NIL;
      }
    }

    return expr;
  }

  /**
   * Determines the asymptotic sign of an expression as x -> Infinity, memoized within the current
   * user-level Limit call (see {@link RunState#signInfCache}).
   */
  public static int signInf(IExpr expr, ISymbol x, EvalEngine engine) {
    if (expr.isFree(x)) {
      if (expr.isZero())
        return 0;
      if (engine.evalQuiet(F.Greater(expr, F.C0)).isTrue())
        return 1;
      if (engine.evalQuiet(F.Less(expr, F.C0)).isTrue())
        return -1;
      return Integer.MIN_VALUE;
    }

    Map<String, Integer> cache = RUN.get().signInfCache;
    // The variable is part of the key: identical printed forms under DIFFERENT limit
    // variables are different questions once the expression contains a second symbol
    // (sign of n*x^2 as x -> Infinity vs as n -> Infinity).
    String key = x.toString() + '\0' + expr.toString();
    boolean deepTier = RUN.get().gruntzDepth > 2;
    Integer cached = cache.get(key);
    if (cached != null) {
      int c = cached.intValue();
      if (c != UNKNOWN_SHALLOW && c != UNKNOWN_DEEP) {
        // a definitive cached sign is always reusable
        return c;
      }
      // A cached "unknown" is only reused within the tier that produced it (see the
      // signInfCache javadoc). This kills the dominant cost on tower differences
      // (observed: the same messy 0-limit sign query recomputed 150+ times at ~150ms
      // each) without blocking a better attempt by the other tier.
      if ((c == UNKNOWN_DEEP) == deepTier) {
        return Integer.MIN_VALUE;
      }
    }
    int result = signInfUncached(expr, x, engine);
    cache.put(key, Integer
        .valueOf(F.isPresent(result) ? result : (deepTier ? UNKNOWN_DEEP : UNKNOWN_SHALLOW)));
    return result;
  }

  /**
   * Determines the asymptotic sign of an expression as x -> Infinity.
   */
  /**
   * SymPy's structural <code>gruntz.sign</code> (gruntz.py 368-422): decide the sign of
   * <code>expr</code> for large <code>x</code> from the shape of the expression alone.
   *
   * <p>
   * This is the tier that should answer most questions, because it is exact. It runs before the
   * limit-based ladder below, which ends in numeric sampling and a monotonicity argument - useful
   * heuristics, but ones that can only ever be evidence, never proof. Anything this method cannot
   * establish it reports as unknown rather than guessing.
   *
   * @return <code>1</code>, <code>0</code>, <code>-1</code>, or {@link Integer#MIN_VALUE} when
   *         undecided
   */
  private static int signStructural(IExpr expr, ISymbol x, EvalEngine engine, int depth) {
    if (depth > 8) {
      return Integer.MIN_VALUE;
    }
    if (expr.isFree(x)) {
      IExpr value = expr;
      if (expr.isPlus() && expr.has(t -> t.isLog(), true)) {
        // constant log sums arrive unsimplified from the series coefficients, e.g.
        // Log(2)/2 + Log(1/(2*Pi))/2 + Log(Pi)/2, which is exactly 0
        IExpr combined = combinedConstantLogs(expr, engine);
        if (combined.isPresent()) {
          value = combined;
        }
      }
      if (value.isZero()) {
        return 0;
      }
      // a complex constant like Log(I) has no sign: no message about the comparison
      if (engine.evalQuiet(F.Greater(value, F.C0)).isTrue()) {
        return 1;
      }
      if (engine.evalQuiet(F.Less(value, F.C0)).isTrue()) {
        return -1;
      }
      return Integer.MIN_VALUE;
    }
    if (expr.equals(x)) {
      return 1; // the limit variable runs to +Infinity
    }
    if (expr.isExp()) {
      return 1; // a real exponential is positive everywhere
    }
    if (expr.isTimes()) {
      IAST times = (IAST) expr;
      int product = 1;
      for (int i = 1; i < times.size(); i++) {
        int factorSign = signStructural(times.get(i), x, engine, depth + 1);
        if (factorSign == 0) {
          return 0;
        }
        if (!F.isPresent(factorSign)) {
          return Integer.MIN_VALUE;
        }
        product *= factorSign;
      }
      return product;
    }
    if (expr.isPower()) {
      int baseSign = signStructural(expr.base(), x, engine, depth + 1);
      if (baseSign == 1) {
        return 1;
      }
      if (baseSign == -1 && expr.exponent().isInteger()) {
        return expr.exponent().isEven() ? 1 : -1;
      }
      return Integer.MIN_VALUE;
    }
    if (expr.isLog() && expr.first().isPositiveResult()) {
      // Log(a) > 0 exactly when a > 1
      return signStructural(engine.evaluate(F.Subtract(expr.first(), F.C1)), x, engine, depth + 1);
    }
    return Integer.MIN_VALUE;
  }

  /**
   * The sign of <code>expr</code> for large <code>x</code>, tried in tiers of decreasing rigour.
   *
   * <p>
   * Measured over the whole test suite (counters behind <code>-Dsymja.limit.stats=true</code>):
   *
   * <table>
   * <tr><th>tier</th><th>decisions</th></tr>
   * <tr><td>{@link #signStructural} - exact, from the shape alone</td><td>2733</td></tr>
   * <tr><td>the limit of the expression itself</td><td>26</td></tr>
   * <tr><td>numeric sampling at two agreeing points</td><td>47</td></tr>
   * <tr><td>leading-term coefficient, derivative monotonicity, deep sampling</td><td>0</td></tr>
   * </table>
   *
   * <p>
   * So the structural tier carries ~97% of the work, but numeric sampling is <em>not</em>
   * retirable: it still decides 47 cases nothing above it can. That is worth knowing before anyone
   * tries again - sampling is evidence, not proof, and replacing it needs a stronger asymptotic
   * argument rather than simple deletion.
   *
   * @return <code>1</code>, <code>0</code>, <code>-1</code>, or {@link Integer#MIN_VALUE}
   */
  private static int signInfUncached(IExpr expr, ISymbol x, EvalEngine engine) {
    try {
      int structural = signStructural(expr, x, engine, 0);
      if (F.isPresent(structural)) {
        Limit.count(Limit.Strategy.SIGN_STRUCTURAL);
        return structural;
      }
      // Prevent circular dependency recursion between Gruntz and Limit!
      // If we are already deep inside the Gruntz algorithm, do NOT spawn a new
      // deep Limit evaluation just to find the sign of a wildly oscillating expression.
      if (RUN.get().gruntzDepth > 2) {
        // Test progressively smaller sample points. Exponentials like E^10000 or E^E^100
        // will throw RecursionLimitExceeded or Arithmetic overflows. We catch these
        // and degrade to smaller numbers until we safely resolve the asymptotic sign.
        Limit.count(Limit.Strategy.SIGN_SAMPLED_DEEP);
        return sampledSignAgreement(expr, x, engine, new int[] {10000, 100, 10, 3});
      }

      LimitData limitData = infinityLimitData(x);
      IExpr limitResult = evalLimitQuiet(expr, limitData);

      if (limitResult.isInfinity()) {
        Limit.count(Limit.Strategy.SIGN_LIMIT);
        return 1;
      }
      if (limitResult.isNegativeInfinity()) {
        Limit.count(Limit.Strategy.SIGN_LIMIT);
        return -1;
      }

      if (limitResult.isNumericFunction(true)) {
        if (engine.evalQuiet(F.Greater(limitResult, F.C0)).isTrue())
          return 1;
        if (engine.evalQuiet(F.Less(limitResult, F.C0)).isTrue())
          return -1;

        // Safely extract the bounds of an Interval to rigorously prove its sign
        if (limitResult.isInterval()) {
          IAST intervalAST = (IAST) limitResult;
          return IntervalSym.sign(intervalAST, engine); // intervals that straddle 0 have an
          // indeterminate sign
        } else if (limitResult.isIntervalData()) {
          IAST intervalAST = (IAST) limitResult;
          return IntervalDataSym.sign(intervalAST, engine);
        }

        if (limitResult.isZero()) {
          // Symbolic Fast-Paths to prevent numeric underflow of extreme exponentials (e.g.
          // E^-10000)
          if (expr.isExp())
            return 1;

          if (expr.isTimes()) {
            int s = 1;
            for (int i = 1; i <= expr.argSize(); i++) {
              int partSign = signInf(((IAST) expr).get(i), x, engine);
              if (!F.isPresent(partSign) || partSign == 0) {
                s = Integer.MIN_VALUE;
                break;
              }
              s *= partSign;
            }
            if (F.isPresent(s))
              return s;
          }

          if (expr.isPower()) {
            int baseSign = signInf(expr.base(), x, engine);
            if (baseSign == 1)
              return 1;
          }

          // Direct evaluation heuristic (two agreeing sample points - a single one can lie)
          int sampledSign = sampledSignAgreement(expr, x, engine, new int[] {10000, 100});
          if (sampledSign == 1 || sampledSign == -1) {
            Limit.count(Limit.Strategy.SIGN_SAMPLED_SHALLOW);
            return sampledSign;
          }

          // Leading-term fallback: as x -> Infinity the expression behaves like c*t^e with
          // t = 1/x -> 0+, and since t is positive the sign of the whole is the sign of c.
          LeadTerm.Normalized normalized = LeadTerm.normalize(expr, x, F.CInfinity, false);
          if (normalized != null) {
            Lead lead = LeadTerm.structuralLeadTerm(normalized.expr(), normalized.t(), engine);
            if (lead != null && !lead.coefficientHasLogx()) {
              IExpr coefficient = lead.coefficient();
              if (engine.evalTrue(F.Greater(coefficient, F.C0))) {
                Limit.count(Limit.Strategy.SIGN_LEADTERM);
                return 1;
              }
              if (engine.evalTrue(F.Less(coefficient, F.C0))) {
                Limit.count(Limit.Strategy.SIGN_LEADTERM);
                return -1;
              }
            }
          }
          // Directional derivative
          IExpr derivative = engine.evaluate(F.D(expr, x));
          IExpr derivLimit = evalLimitQuiet(derivative, limitData);

          if (engine.evaluate(F.Less(derivLimit, F.C0)).isTrue()
              || derivLimit.isNegativeInfinity()) {
            Limit.count(Limit.Strategy.SIGN_DERIVATIVE);
            return 1;
          } else if (engine.evaluate(F.Greater(derivLimit, F.C0)).isTrue()
              || derivLimit.isInfinity()) {
            Limit.count(Limit.Strategy.SIGN_DERIVATIVE);
            return -1;
          }
        }
      }
      return Integer.MIN_VALUE;
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return Integer.MIN_VALUE;
    }
  }

  /**
   * Numeric sample sign with a two-point agreement requirement: a single sample point can lie about
   * an asymptotic sign (a subterm like <code>x - 10^5</code> flips beyond it), so a sign is only
   * reported when two sample points agree. When just ONE of the points evaluates at all (extreme
   * exponentials overflow the rest), its answer is kept - degrading those cases to "unknown" would
   * regress the E^-10000-style resolutions the point ladder exists for.
   *
   * @param samplePoints substitution values for <code>x</code>, largest first
   * @return <code>1</code>, <code>-1</code>, or {@link Integer#MIN_VALUE} when undecided (also when
   *         a sample evaluates cleanly to exactly <code>0</code> - smaller samples cannot help
   *         then, and a numeric zero never proves an asymptotic sign)
   */
  private static int sampledSignAgreement(IExpr expr, ISymbol x, EvalEngine engine,
      int[] samplePoints) {
    int firstSign = Integer.MIN_VALUE;
    for (int s : samplePoints) {
      try {
        IExpr sample = engine.evalQuiet(F.subst(expr, x, F.ZZ(s)));
        IExpr nSample = engine.evaluate(F.N(sample));
        if (nSample.isNumericFunction(true)) {
          int sampleSign;
          if (engine.evaluate(F.Greater(nSample, F.C0)).isTrue()) {
            sampleSign = 1;
          } else if (engine.evaluate(F.Less(nSample, F.C0)).isTrue()) {
            sampleSign = -1;
          } else {
            // evaluates cleanly but exactly to 0
            return Integer.MIN_VALUE;
          }
          if (!F.isPresent(firstSign)) {
            firstSign = sampleSign;
          } else {
            return firstSign == sampleSign ? firstSign : Integer.MIN_VALUE;
          }
        }
      } catch (RuntimeException rex) {
        // Mathematical overflow or recursion limit exceeded due to massive exponentials.
        // Safely ignore the crash and try the next smaller sample point.
        Errors.rethrowsInterruptException(rex);
      }
    }
    return firstSign;
  }
}
