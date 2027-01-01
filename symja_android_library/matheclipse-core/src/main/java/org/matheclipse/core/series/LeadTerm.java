package org.matheclipse.core.series;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Computes the leading term of an expression at <code>t -&gt; 0+</code>.
 *
 * <p>
 * This is the Symja counterpart of SymPy's <code>_eval_as_leading_term</code> protocol
 * (<code>sympy/core/expr.py</code> and the per-class overrides in <code>add.py</code>,
 * <code>mul.py</code>, <code>power.py</code>, <code>functions/elementary/*</code>). SymPy hangs one
 * method on each expression class; Symja has no such place on {@code IAST}, so the same case
 * analysis lives here as one static dispatch on the head.
 *
 * <p>
 * The contract that makes this useful as a limit primitive: the recursion is <em>closed</em>. It
 * never calls back into the {@code Limit} evaluator, so it cannot participate in the
 * Limit-&gt;Series-&gt;Limit cycle that forces the Gruntz series step to run at a fixed low order.
 * The only escape hatch is {@link #nseriesLead}, which is bounded and re-entrancy guarded.
 *
 * <p>
 * Every method returns {@code null} rather than guessing. A {@code null} means "this routine cannot
 * establish a leading term", never "there is none".
 */
public class LeadTerm {

  /** Returned by {@link #compareExponents} when no ordering can be established. */
  public static final int UNDECIDABLE = Integer.MIN_VALUE;

  /** Structural recursion cap. Reached only by pathological nesting. */
  private static final int MAX_DEPTH = 64;

  /**
   * Nested {@link #nseriesLead} calls are refused beyond this depth. {@code ASTSeriesData}'s Taylor
   * path computes coefficients with engine-level {@code Limit} calls, which can re-enter this class;
   * one level of that is affordable, a tower of it is not.
   */
  private static final int MAX_NSERIES_DEPTH = 2;

  private static final ThreadLocal<Integer> NSERIES_DEPTH = ThreadLocal.withInitial(() -> 0);

  /**
   * Whether the series fallback may run. Callers that already sit in front of a full heuristic
   * cascade (the {@code Limit} fast path) switch it off: for them a structural answer is a cheap
   * win and anything deeper is better left to the machinery behind them, which would otherwise pay
   * for the expansion twice.
   */
  private static final ThreadLocal<Boolean> ALLOW_SERIES = ThreadLocal.withInitial(() -> true);

  /**
   * Set when the leading terms of a sum cancelled while {@link #ALLOW_SERIES} was off: only a series
   * expansion could have found the leading term. Reset with {@link #resetSeriesDeclined()}, read
   * with {@link #seriesDeclined()}.
   */
  private static final ThreadLocal<Boolean> SERIES_DECLINED = ThreadLocal.withInitial(() -> false);

  /**
   * Whether the leading term has to be valid for <code>t -&gt; 0</code> from both sides, see
   * {@link #twoSidedLeadTerm}.
   */
  private static final ThreadLocal<Boolean> TWO_SIDED = ThreadLocal.withInitial(() -> false);

  private LeadTerm() {}

  // ---------------------------------------------------------------- public API

  /** Leading term of {@code f} at {@code t -> 0+}, with a freshly minted {@code logx} dummy. */
  public static Lead leadTerm(IExpr f, ISymbol t, EvalEngine engine) {
    return leadTerm(f, t, F.Dummy("logx"), engine);
  }

  /**
   * Leading term of {@code f} at {@code t -> 0+}, which doesn't use a value that a function takes
   * for {@code t > 0} only: <code>ArcTan(1/t)</code> tends to <code>Pi/2</code> from above and to
   * <code>-Pi/2</code> from below, so it has no such constant.
   */
  public static Lead twoSidedLeadTerm(IExpr f, ISymbol t, EvalEngine engine) {
    final boolean outer = TWO_SIDED.get();
    TWO_SIDED.set(Boolean.TRUE);
    try {
      return leadTerm(f, t, engine);
    } finally {
      TWO_SIDED.set(outer);
    }
  }

  /**
   * Leading term of {@code f} at {@code t -> 0+}.
   *
   * @param logx a symbol standing in for {@code Log(t)}, so that logarithmic factors can live in the
   *        coefficient without violating its t-freeness
   * @return the leading term, or {@code null} when it cannot be established
   */
  public static Lead leadTerm(IExpr f, ISymbol t, IExpr logx, EvalEngine engine) {
    if (f == null || !f.isPresent()) {
      return null;
    }
    try {
      return dispatch(f, t, logx, engine, 0);
    } catch (LimitException lex) {
      // Running out of iterations, recursion or AST elements means this expression is too big for
      // the structural rules - that is "no leading term from here", not a failure of the whole
      // limit. Letting it escape aborted every caller: Limit((x^512-1)/(x-1), x->1) reported
      // nothing at all, though its answer 512 was one series expansion away. Interrupts and
      // timeouts are NOT LimitExceptions and still propagate.
      return null;
    }
  }

  /** Forget whether a structural pass declined a series expansion, see {@link #seriesDeclined()}. */
  public static void resetSeriesDeclined() {
    SERIES_DECLINED.set(Boolean.FALSE);
  }

  /**
   * Set the state {@link #seriesDeclined()} had before a nested pass: a caller saves it, resets it
   * and restores it, so the passes of nested limits don't change its own state.
   */
  public static void restoreSeriesDeclined(boolean declined) {
    SERIES_DECLINED.set(declined);
  }

  /**
   * Whether a {@link #structuralLeadTerm} call since the last {@link #resetSeriesDeclined()} found
   * the leading terms of a sum cancelling and would have needed a series expansion to go on.
   */
  public static boolean seriesDeclined() {
    return SERIES_DECLINED.get();
  }

  /**
   * Leading term of {@code f} at {@code t -> 0+} using the structural rules only.
   *
   * <p>
   * The series fallback is disabled, so this is cheap and always terminates quickly. Use it where a
   * fuller (and slower) engine already stands behind the call.
   */
  public static Lead structuralLeadTerm(IExpr f, ISymbol t, EvalEngine engine) {
    boolean allowed = ALLOW_SERIES.get();
    ALLOW_SERIES.set(Boolean.FALSE);
    try {
      return leadTerm(f, t, engine);
    } finally {
      ALLOW_SERIES.set(allowed);
    }
  }

  /**
   * The limit of {@code f} for {@code t -> 0+} using the structural rules only, see
   * {@link #structuralLeadTerm}. Unlike the leading term it is also known if the leading terms of a
   * sum cancel at the order <code>t^0</code>: every other part of the sum tends to <code>0</code>.
   * <code>Sqrt(5)*Log(1+x+x^2)-Sqrt(5)*Log(3-x+x^2)</code> tends to <code>0</code> for
   * <code>x -&gt; Infinity</code>, whatever its leading term is.
   *
   * @return {@link F#NIL} if the structural rules don't find the limit
   */
  public static @AllowNIL IExpr structuralLimit(IExpr f, ISymbol t, EvalEngine engine) {
    final boolean allowed = ALLOW_SERIES.get();
    ALLOW_SERIES.set(Boolean.FALSE);
    try {
      IExpr sum = f;
      IExpr factor = F.C1;
      if (f.isTimes()) {
        sum = ((IAST) f).removeIf(x -> x.isFree(t)).oneIdentity1();
        factor = ((IAST) f).removeIf(x -> !x.isFree(t)).oneIdentity1();
      }
      if (!sum.isPlus() || !factor.isSpecialsFree()) {
        return limitFromLead(leadTerm(f, t, engine), engine);
      }
      Lead lead = plusLead((IAST) sum, t, F.Dummy("logx"), engine, 0, true);
      if (lead == null) {
        return F.NIL;
      }
      if (lead.coefficientHasLogx()) {
        // (1-Sqrt(5))*Log(t)+(1+Sqrt(5))*Log(t)-2*Log(t) cancels when it is expanded
        lead = new Lead(engine.evalQuiet(F.Expand(lead.coefficient())), lead.exponent(),
            lead.logx());
        if (lead.coefficient().isZero()) {
          final int sign = lead.exponentSign(engine);
          return sign == 0 || sign == 1 ? F.C0 : F.NIL;
        }
      }
      return limitFromLead(factor.isOne() ? lead : scale(lead, factor, engine), engine);
    } catch (LimitException lex) {
      // too big for the structural rules, see leadTerm()
      return F.NIL;
    } finally {
      ALLOW_SERIES.set(allowed);
    }
  }

  /** The leading term rebuilt as an expression, or {@link F#NIL}. */
  public static IExpr asLeadingTerm(IExpr f, ISymbol t, EvalEngine engine) {
    Lead lead = leadTerm(f, t, engine);
    return lead == null ? F.NIL : lead.toExpr(t, engine);
  }

  /**
   * A limit problem rewritten so that the approach is always <code>t -&gt; 0+</code>.
   *
   * <p>
   * Normalizing first means the leading-term rules never need a direction flag, and it replaces the
   * several hand-rolled reciprocal substitutions that had each derived the direction mapping
   * independently (and, per their own comments, had each got it wrong at some point).
   */
  public static final class Normalized {
    private final IExpr expr;
    private final ISymbol t;
    private final IExpr tInTermsOfX;

    Normalized(IExpr expr, ISymbol t, IExpr tInTermsOfX) {
      this.expr = expr;
      this.t = t;
      this.tInTermsOfX = tInTermsOfX;
    }

    /** The original expression rewritten in terms of {@link #t()}. */
    public IExpr expr() {
      return expr;
    }

    /** The normalized variable, approaching zero from above. */
    public ISymbol t() {
      return t;
    }

    /**
     * Map a result expressed in {@link #t()} back to the original variable, by substituting the
     * inverse of the normalizing substitution.
     */
    public IExpr backSubstitute(IExpr inT, EvalEngine engine) {
      return engine.evaluate(F.subst(inT, t, tInTermsOfX));
    }
  }

  /**
   * Rewrite <code>f(x)</code> as <code>x -&gt; x0</code> into an equivalent problem at
   * <code>t -&gt; 0+</code>.
   *
   * <table>
   * <tr><th>limit point</th><th>direction</th><th>substitution</th></tr>
   * <tr><td>finite</td><td>from above</td><td><code>x -&gt; x0 + t</code></td></tr>
   * <tr><td>finite</td><td>from below</td><td><code>x -&gt; x0 - t</code></td></tr>
   * <tr><td>+Infinity</td><td>-</td><td><code>x -&gt; 1/t</code></td></tr>
   * <tr><td>-Infinity</td><td>-</td><td><code>x -&gt; -1/t</code></td></tr>
   * </table>
   *
   * <p>
   * Because the approach direction is folded into the substitution, no parity correction is needed
   * when reading the answer back: approaching from below puts the sign into the coefficient itself.
   *
   * @param fromBelow whether the approach is from smaller values; ignored at an infinite point
   * @return the normalized problem, or {@code null} for a limit point this cannot express
   *         (complex infinity, a directed infinity other than the real axis, or a point that
   *         itself depends on {@code x})
   */
  public static Normalized normalize(IExpr f, ISymbol x, IExpr x0, boolean fromBelow) {
    if (!x0.isFree(x)) {
      return null;
    }
    ISymbol t = F.Dummy("t");
    IExpr substituted;
    IExpr inverse;
    if (x0.isInfinity()) {
      substituted = F.subst(f, x, F.Power(t, F.CN1));
      inverse = F.Power(x, F.CN1);
    } else if (x0.isNegativeInfinity()) {
      substituted = F.subst(f, x, F.Negate(F.Power(t, F.CN1)));
      inverse = F.Negate(F.Power(x, F.CN1));
    } else if (x0.isDirectedInfinity() || x0.isComplexInfinity() || x0.isIndeterminate()
        || !x0.isNumericFunction(true)) {
      return null;
    } else if (fromBelow) {
      substituted = F.subst(f, x, F.Subtract(x0, t));
      inverse = F.Subtract(x0, x);
    } else {
      substituted = F.subst(f, x, F.Plus(x0, t));
      inverse = F.Subtract(x, x0);
    }
    return substituted.isPresent() ? new Normalized(substituted, t, inverse) : null;
  }

  /**
   * Read a limit off a leading term: <code>c*t^e</code> as <code>t -&gt; 0+</code> is
   * <code>0</code> for <code>e &gt; 0</code>, <code>c</code> for <code>e == 0</code>, and
   * <code>sign(c)*Infinity</code> for <code>e &lt; 0</code>.
   *
   * @return the limit, or {@link F#NIL} when it cannot be read off
   */
  public static IExpr limitFromLead(Lead lead, EvalEngine engine) {
    if (lead == null || lead.coefficientHasLogx()) {
      // a surviving Log(t) means the coefficient is not a constant at all
      return F.NIL;
    }
    int sign = lead.exponentSign(engine);
    if (sign == UNDECIDABLE) {
      return F.NIL;
    }
    if (sign > 0) {
      return F.C0;
    }
    IExpr coefficient = lead.coefficient();
    if (!coefficient.isPresent() || coefficient.isIndeterminate() || !coefficient.isSpecialsFree()) {
      return F.NIL;
    }
    if (sign == 0) {
      return coefficient;
    }
    // e < 0: the magnitude diverges, and the coefficient says in which direction
    if (coefficient.isRealResult()) {
      if (engine.evalTrue(F.Greater(coefficient, F.C0))) {
        return F.CInfinity;
      }
      if (engine.evalTrue(F.Less(coefficient, F.C0))) {
        return F.CNInfinity;
      }
      return F.NIL;
    }
    // A complex coefficient diverges along its own ray rather than towards +/-Infinity. This is
    // what a one-sided limit from below of a non-integer power looks like: approaching 0 through
    // negative values turns x^(-Pi) into (-1)^(-Pi)*t^(-Pi), whose coefficient is off the real
    // axis. DirectedInfinity normalises the ray to unit modulus itself, so the coefficient can be
    // handed over as it is.
    //
    // A finite non-zero magnitude is what makes the ray well defined, and it also rejects a
    // coefficient which still carries a free symbol - Abs of that does not evaluate to a positive
    // number, exactly as the two comparisons above decline a symbolic real coefficient.
    if (engine.evalQuiet(F.Abs(coefficient)).isPositiveResult()) {
      return F.DirectedInfinity(coefficient);
    }
    return F.NIL;
  }

  // ------------------------------------------------------------- the dispatch

  private static Lead dispatch(IExpr f, ISymbol t, IExpr logx, EvalEngine engine, int depth) {
    if (depth > MAX_DEPTH) {
      return null;
    }
    if (f.isFree(t)) {
      // a t-free factor is its own leading term; a t-free ZERO has none
      return f.isZero() ? null : new Lead(f, F.C0, logx);
    }
    if (f.equals(t)) {
      return new Lead(F.C1, F.C1, logx);
    }
    if (!f.isAST()) {
      return null;
    }
    IAST ast = (IAST) f;
    if (f.isPlus()) {
      return plusLead(ast, t, logx, engine, depth, false);
    }
    if (f.isTimes()) {
      return timesLead(ast, t, logx, engine, depth);
    }
    if (f.isPower()) {
      return powerLead(ast, t, logx, engine, depth);
    }
    IExpr head = ast.head();
    if (!head.isBuiltInSymbol()) {
      // an unknown head could be anything; refusing here matches the Gruntz mrv gate
      return null;
    }
    return functionLead(ast, (IBuiltInSymbol) head, t, logx, engine, depth);
  }

  // --------------------------------------------------------------------- Plus

  /**
   * SymPy <code>Add._eval_as_leading_term</code>: take the leading term of every summand, keep the
   * ones of minimal exponent and add them. If those cancel, the true leading term is deeper than
   * this analysis can see and only a series expansion will find it.
   *
   * @param onlyLimit if <code>true</code> only the limit of the sum is asked for: terms which cancel
   *        at an order <code>t^e</code> with <code>e &gt;= 0</code> leave a sum which tends to
   *        <code>0</code>, and the result is some term which tends to <code>0</code>
   */
  private static Lead plusLead(IAST plus, ISymbol t, IExpr logx, EvalEngine engine, int depth,
      boolean onlyLimit) {
    IExpr expanded = plus;
    if (plus.leafCount() < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT) {
      IExpr e;
      try {
        e = engine.evalQuiet(F.Expand(plus));
      } catch (LimitException lex) {
        // A SMALL expression can still expand enormously: (1+t)^512 - 1 is six leaves, but
        // expanding it asks for binomial coefficients up to 512!, which exhausts the iteration
        // limit. Leaf count cannot see that coming, so take the refusal as the signal and carry
        // on with the unexpanded form - the tie analysis reads it just as well, and the series
        // fallback below handles the cancellation without ever expanding.
        e = F.NIL;
      }
      if (e.isPresent() && e.isPlus()) {
        expanded = e;
      } else if (e.isPresent() && !e.equals(plus)) {
        return dispatch(e, t, logx, engine, depth + 1);
      }
    }
    IAST terms = (IAST) expanded;

    IExpr minExponent = null;
    IASTAppendable tied = F.PlusAlloc(terms.argSize());
    for (int i = 1; i < terms.size(); i++) {
      IExpr term = terms.get(i);
      if (term.isZero()) {
        continue;
      }
      Lead lead = dispatch(term, t, logx, engine, depth + 1);
      if (lead == null) {
        return null;
      }
      if (minExponent == null) {
        minExponent = lead.exponent();
        tied.append(lead.coefficient());
        continue;
      }
      int cmp = compareExponents(lead.exponent(), minExponent, engine);
      if (cmp == UNDECIDABLE) {
        return null;
      }
      if (cmp < 0) {
        minExponent = lead.exponent();
        tied = F.PlusAlloc(terms.argSize());
        tied.append(lead.coefficient());
      } else if (cmp == 0) {
        tied.append(lead.coefficient());
      }
      // cmp > 0: a strictly higher power, irrelevant to the leading term
    }
    if (minExponent == null) {
      return null;
    }

    IExpr coefficient = engine.evalQuiet(tied.oneIdentity0());
    if (!coefficient.isPresent()) {
      return null;
    }
    if (isProvablyZero(coefficient, engine)) {
      if (onlyLimit) {
        final int sign = compareExponents(minExponent, F.C0, engine);
        if (sign == 0 || sign == 1) {
          return new Lead(F.C1, F.C1, logx);
        }
      }
      // The minimal-order parts cancelled exactly. The surviving leading term sits at a higher
      // order that only a series expansion reveals (SymPy does the same, add.py 1072-1086).
      if (!ALLOW_SERIES.get()) {
        SERIES_DECLINED.set(Boolean.TRUE);
      }
      return nseriesLead(expanded, t, logx, exponentFloor(minExponent, engine) + 1, engine);
    }
    return new Lead(coefficient, minExponent, logx);
  }

  // -------------------------------------------------------------------- Times

  private static Lead timesLead(IAST times, ISymbol t, IExpr logx, EvalEngine engine, int depth) {
    IASTAppendable coefficient = F.TimesAlloc(times.argSize());
    IASTAppendable exponent = F.PlusAlloc(times.argSize());
    for (int i = 1; i < times.size(); i++) {
      Lead lead = dispatch(times.get(i), t, logx, engine, depth + 1);
      if (lead == null) {
        return null;
      }
      coefficient.append(lead.coefficient());
      exponent.append(lead.exponent());
    }
    IExpr c = engine.evalQuiet(coefficient.oneIdentity1());
    IExpr e = engine.evalQuiet(exponent.oneIdentity0());
    if (!c.isPresent() || !e.isPresent() || c.isZero()) {
      return null;
    }
    return new Lead(c, e, logx);
  }

  // -------------------------------------------------------------------- Power

  private static Lead powerLead(IAST power, ISymbol t, IExpr logx, EvalEngine engine, int depth) {
    IExpr base = power.base();
    IExpr exp = power.exponent();

    if (base.equals(S.E)) {
      return expLead(exp, t, logx, engine, depth);
    }
    if (!exp.isFree(t)) {
      if (base.isZero()) {
        // 0^g is 0 or ComplexInfinity depending on the sign of Re(g): no leading term
        return null;
      }
      // b^g with a t-dependent exponent is Exp(g*Log(b)) - SymPy power.py 1664-1666
      return expLead(F.Times(exp, F.Log(base)), t, logx, engine, depth);
    }
    Lead baseLead = dispatch(base, t, logx, engine, depth + 1);
    if (baseLead == null) {
      return null;
    }
    if (baseLead.coefficientHasLogx()) {
      // (c(logx) * t^v)^e would need a log-power lattice to represent
      return null;
    }
    IExpr c = engine.evalQuiet(F.Power(baseLead.coefficient(), exp));
    IExpr e = engine.evalQuiet(F.Times(baseLead.exponent(), exp));
    if (!c.isPresent() || !e.isPresent() || c.isZero() || !e.isFree(t)) {
      return null;
    }
    return new Lead(c, e, logx);
  }

  /**
   * Leading term of <code>Exp(g)</code>.
   *
   * <p>
   * The interesting case is <code>g -&gt; k*Log(t)</code>: then <code>Exp(g)</code> is the honest
   * power <code>t^k</code> and must come back as one, or the Gruntz caller would see an opaque
   * exponential where a w-power was expected. A genuinely divergent <code>g</code> is an essential
   * singularity and is refused - that is the mrv algorithm's job, not the leading term's.
   */
  private static Lead expLead(IExpr g, ISymbol t, IExpr logx, EvalEngine engine, int depth) {
    Lead inner = dispatch(g, t, logx, engine, depth + 1);
    if (inner == null) {
      return null;
    }
    int sign = inner.exponentSign(engine);
    if (sign == UNDECIDABLE) {
      return null;
    }
    if (sign > 0) {
      return new Lead(F.C1, F.C0, logx); // g -> 0, so Exp(g) -> 1
    }
    if (sign < 0) {
      return null; // g diverges: essential singularity
    }
    IExpr c = inner.coefficient();
    if (!inner.coefficientHasLogx()) {
      IExpr value = engine.evalQuiet(F.Exp(c));
      if (!value.isPresent() || value.isZero() || !value.isFree(t)) {
        return null;
      }
      return new Lead(value, F.C0, logx);
    }
    // c = a + k*logx with k free of logx  =>  Exp(c) = Exp(a) * t^k
    IExpr k = engine.evalQuiet(F.Coefficient(c, logx, F.C1));
    if (!k.isPresent() || !k.isFree(logx) || !k.isFree(t)) {
      return null;
    }
    IExpr a = engine.evalQuiet(F.Subtract(c, F.Times(k, logx)));
    if (!a.isPresent() || !a.isFree(logx)) {
      return null;
    }
    IExpr value = engine.evalQuiet(F.Exp(a));
    if (!value.isPresent() || value.isZero()) {
      return null;
    }
    return new Lead(value, k, logx);
  }

  // ---------------------------------------------------------------- functions

  private static Lead functionLead(IAST ast, IBuiltInSymbol head, ISymbol t, IExpr logx,
      EvalEngine engine, int depth) {
    if (ast.argSize() == 1 && head.ordinal() == ID.Exp) {
      return expLead(ast.arg1(), t, logx, engine, depth);
    }
    if (ast.argSize() == 1 && head.ordinal() == ID.Log) {
      return logLead(ast.arg1(), t, logx, engine, depth);
    }
    if (ast.argSize() != 1) {
      return multiArgFunctionLead(ast, head, t, logx, engine, depth);
    }

    IExpr arg = ast.arg1();
    Lead argLead = dispatch(arg, t, logx, engine, depth + 1);
    if (argLead == null) {
      return null;
    }
    int sign = argLead.exponentSign(engine);
    if (sign == UNDECIDABLE) {
      return null;
    }

    if (sign == 0 && (head.ordinal() == ID.ArcTanh || head.ordinal() == ID.ArcCoth)
        && (argLead.coefficient().isOne() || argLead.coefficient().isMinusOne())) {
      // a logarithmic branch point: the leading term is the one of the two logarithms
      IExpr u = head.ordinal() == ID.ArcTanh ? arg : F.Power(arg, F.CN1);
      IExpr logs = engine.evalQuiet(
          F.Times(F.C1D2, F.Subtract(F.Log(F.Plus(F.C1, u)), F.Log(F.Subtract(F.C1, u)))));
      return logs.isAST(head) ? null : dispatch(logs, t, logx, engine, depth + 1);
    }

    switch (head.ordinal()) {
      case ID.Sin:
      case ID.Tan:
      case ID.Sinh:
      case ID.Tanh:
      case ID.ArcSin:
      case ID.ArcTan:
      case ID.ArcSinh:
      case ID.ArcTanh:
        // f(u) ~ u for u -> 0
        if (sign > 0) {
          return argLead;
        }
        break;
      case ID.Cos:
      case ID.Cosh:
      case ID.Sec:
      case ID.Sech:
      case ID.Erfc:
        if (sign > 0) {
          return new Lead(F.C1, F.C0, logx);
        }
        break;
      case ID.Cot:
      case ID.Coth:
      case ID.Csc:
      case ID.Csch:
        // f(u) ~ 1/u for u -> 0
        if (sign > 0) {
          return reciprocal(argLead, engine);
        }
        break;
      case ID.Erf:
      case ID.Erfi:
        if (sign > 0) {
          return scale(argLead, F.Times(F.C2, F.Power(S.Pi, F.CN1D2)), engine);
        }
        break;
      case ID.InverseErf:
        if (sign > 0) {
          return scale(argLead, F.Times(F.C1D2, F.Sqrt(S.Pi)), engine);
        }
        break;
      case ID.EllipticNomeQ:
        if (sign > 0) {
          return scale(argLead, F.QQ(1, 16), engine);
        }
        break;
      case ID.InverseEllipticNomeQ:
        if (sign > 0) {
          return scale(argLead, F.C16, engine);
        }
        break;
      case ID.Gamma:
        return gammaLead(argLead, arg, sign, t, logx, engine, depth);
      case ID.Abs:
        if (argLead.coefficient().isRealResult()) {
          return new Lead(engine.evaluate(F.Abs(argLead.coefficient())), argLead.exponent(), logx);
        }
        return null;
      case ID.Sign:
        if (argLead.coefficient().isRealResult()) {
          IExpr s = engine.evaluate(F.Sign(argLead.coefficient()));
          return s.isZero() ? null : new Lead(s, F.C0, logx);
        }
        return null;
      default:
        break;
    }
    // The continuous case: the argument tends to a finite value and f is regular there.
    return continuousLead(ast, argLead, sign, t, logx, engine, depth);
  }

  /**
   * <code>Gamma</code> has a simple pole at every non-positive integer, so the leading term is
   * <code>(-1)^k/k! * 1/(u+k)</code> there. Ported from
   * {@code ASTSeriesData.leadingTerm}, which carried this case already.
   */
  private static Lead gammaLead(Lead argLead, IExpr arg, int sign, ISymbol t, IExpr logx,
      EvalEngine engine, int depth) {
    if (sign > 0) {
      // arg -> 0: Gamma(u) ~ 1/u
      return reciprocal(argLead, engine);
    }
    if (sign != 0 || argLead.coefficientHasLogx()) {
      return null;
    }
    IExpr limitValue = argLead.coefficient();
    if (limitValue.isInteger() && !limitValue.isPositive()) {
      IExpr k = limitValue.negate();
      Lead shifted = dispatch(engine.evaluate(F.Plus(arg, k)), t, logx, engine, depth + 1);
      if (shifted == null) {
        return null;
      }
      IExpr factor = engine.evaluate(F.Divide(F.Power(F.CN1, k), F.Factorial(k)));
      Lead inverse = reciprocal(shifted, engine);
      return inverse == null ? null : scale(inverse, factor, engine);
    }
    return continuousLead(F.Gamma(arg), argLead, sign, t, logx, engine, depth);
  }

  private static Lead multiArgFunctionLead(IAST ast, IBuiltInSymbol head, ISymbol t, IExpr logx,
      EvalEngine engine, int depth) {
    if (head.ordinal() == ID.PolyGamma && ast.argSize() == 2) {
      IExpr n = ast.arg1();
      Lead zLead = dispatch(ast.arg2(), t, logx, engine, depth + 1);
      if (zLead == null || !n.isInteger() || n.isNegativeResult()) {
        return null;
      }
      if (zLead.exponentSign(engine) > 0) {
        // PolyGamma(n, z) ~ (-1)^(n+1) * n! / z^(n+1) for z -> 0
        IExpr factor = engine.evaluate(F.Times(F.Power(F.CN1, F.Plus(n, F.C1)), F.Factorial(n)));
        IExpr c = engine.evaluate(F.Times(factor, F.Power(zLead.coefficient(), F.Negate(F.Plus(n, F.C1)))));
        IExpr e = engine.evaluate(F.Times(zLead.exponent(), F.Negate(F.Plus(n, F.C1))));
        if (c.isPresent() && e.isPresent() && !c.isZero()) {
          return new Lead(c, e, logx);
        }
      }
      return null;
    }
    if (ast.argSize() == 2 && head.ordinal() == ID.ExpIntegralE
        && (!ast.arg1().isInteger() || !ast.arg1().isPositive()) && ast.arg1().isFree(t)) {
      final IExpr n = ast.arg1();
      Lead zLead = dispatch(ast.arg2(), t, logx, engine, depth + 1);
      if (zLead == null || zLead.coefficientHasLogx() || zLead.exponentSign(engine) <= 0) {
        return null;
      }
      IExpr shifted = engine.evaluate(F.Subtract(n, F.C1));
      if (shifted.isPositiveResult()) {
        // ExpIntegralE(n, 0) == 1/(n-1) for n > 1
        return new Lead(engine.evaluate(F.Power(shifted, F.CN1)), F.C0, logx);
      }
      if (shifted.isNegativeResult()) {
        // ExpIntegralE(n, z) ~ Gamma(1-n)*z^(n-1) for z -> 0 and n < 1
        IExpr c = engine.evaluate(
            F.Times(F.Gamma(F.Negate(shifted)), F.Power(zLead.coefficient(), shifted)));
        IExpr e = engine.evaluate(F.Times(zLead.exponent(), shifted));
        return c.isZero() ? null : new Lead(c, e, logx);
      }
      return null;
    }
    if (ast.argSize() == 2 && ast.arg1().isInteger() && ast.arg1().isFree(t)
        && (head.ordinal() == ID.StruveH || head.ordinal() == ID.ExpIntegralE)) {
      final int m = ast.arg1().toIntDefault();
      Lead zLead = dispatch(ast.arg2(), t, logx, engine, depth + 1);
      if (zLead == null || zLead.coefficientHasLogx() || zLead.exponentSign(engine) <= 0) {
        return null;
      }
      if (head.ordinal() == ID.StruveH && m >= 0) {
        // StruveH(m, z) ~ (z/2)^(m+1)/(Gamma(3/2)*Gamma(m+3/2)) for z -> 0
        IExpr power = F.ZZ(m + 1);
        IExpr c = engine.evaluate(F.Times(F.Power(F.Times(F.C1D2, zLead.coefficient()), power),
            F.Power(F.Times(F.Gamma(F.QQ(3, 2)), F.Gamma(F.QQ(2 * m + 3, 2))), F.CN1)));
        IExpr e = engine.evaluate(F.Times(zLead.exponent(), power));
        return c.isZero() ? null : new Lead(c, e, logx);
      }
      if (head.ordinal() == ID.ExpIntegralE && m >= 2) {
        // ExpIntegralE(m, 0) == 1/(m-1)
        return new Lead(F.QQ(1, m - 1), F.C0, logx);
      }
      if (head.ordinal() == ID.ExpIntegralE && m == 1) {
        // ExpIntegralE(1, z) ~ -EulerGamma-Log(z) for z -> 0
        IExpr c = engine.evalQuiet(F.Subtract(F.Negate(S.EulerGamma),
            F.Plus(F.Log(zLead.coefficient()), F.Times(zLead.exponent(), logx))));
        return c.isFree(t) ? new Lead(c, F.C0, logx) : null;
      }
      return null;
    }
    if (ast.argSize() == 2 && (head.ordinal() == ID.Zeta || head.ordinal() == ID.HurwitzZeta)
        && ast.arg1().isFree(t)) {
      final IExpr s = ast.arg1();
      IExpr shifted = engine.evaluate(F.Subtract(s, F.C1));
      Lead zLead = dispatch(ast.arg2(), t, logx, engine, depth + 1);
      if (zLead == null || zLead.coefficientHasLogx() || zLead.exponentSign(engine) >= 0
          || !(shifted.isPositiveResult() || shifted.isNegativeResult())) {
        return null;
      }
      // only along the positive real axis: towards -Infinity z passes the poles of Zeta(s, z)
      if (!zLead.coefficient().isPositiveResult()) {
        return null;
      }
      // Zeta(s, z) ~ z^(1-s)/(s-1) for z -> Infinity and s != 1
      IExpr c = engine.evaluate(
          F.Divide(F.Power(zLead.coefficient(), F.Negate(shifted)), shifted));
      IExpr e = engine.evaluate(F.Times(zLead.exponent(), F.Negate(shifted)));
      return c.isZero() ? null : new Lead(c, e, logx);
    }
    if (ast.argSize() == 2 && ast.arg1().isReal() && isBesselHead(head.ordinal())) {
      return besselLead(head.ordinal(), ast.arg1(), ast.arg2(), t, logx, engine, depth);
    }
    // Any other multi-argument function: only the fully continuous case is safe, and only when a
    // single argument depends on t.
    return null;
  }

  private static boolean isBesselHead(int id) {
    return id == ID.BesselJ || id == ID.BesselI || id == ID.BesselK || id == ID.BesselY;
  }

  /**
   * The leading term of <code>BesselJ/I/K/Y(nu, z)</code> of a real order <code>nu</code> for
   * <code>z</code> tending to <code>0</code>: <code>J, I ~ (z/2)^nu/Gamma(nu+1)</code>,
   * <code>K ~ Gamma(nu)/2*(2/z)^nu</code>, <code>Y ~ -Gamma(nu)/Pi*(2/z)^nu</code> for
   * <code>nu &gt; 0</code>, <code>K(0,z) ~ -Log(z/2)-EulerGamma</code> and
   * <code>Y(0,z) ~ 2/Pi*(Log(z/2)+EulerGamma)</code>. <code>K</code> and <code>Y</code> only along
   * the positive real axis, which their branch cut doesn't cross.
   *
   * @return <code>null</code> if <code>z</code> doesn't tend to <code>0</code> or the order isn't
   *         of this kind
   */
  private static Lead besselLead(int id, IExpr nu, IExpr z, ISymbol t, IExpr logx,
      EvalEngine engine, int depth) {
    Lead zLead = dispatch(z, t, logx, engine, depth + 1);
    if (zLead == null || zLead.coefficientHasLogx() || zLead.exponentSign(engine) <= 0) {
      return null;
    }
    final IExpr cz = zLead.coefficient();
    final IExpr ez = zLead.exponent();
    IExpr c;
    IExpr e;
    if (id == ID.BesselJ || id == ID.BesselI) {
      if (nu.isInteger() && nu.isNegative()) {
        // J(-m,z) = (-1)^m*J(m,z), I(-m,z) = I(m,z)
        IExpr m = nu.negate();
        IExpr sign = id == ID.BesselJ ? F.Power(F.CN1, m) : F.C1;
        c = F.Times(sign, F.Power(F.Times(F.C1D2, cz), m), F.Power(F.Factorial(m), F.CN1));
        e = F.Times(ez, m);
      } else {
        c = F.Times(F.Power(F.Times(F.C1D2, cz), nu), F.Power(F.Gamma(F.Plus(nu, F.C1)), F.CN1));
        e = F.Times(ez, nu);
      }
    } else {
      if (!cz.isPositiveResult()) {
        return null;
      }
      if (nu.isZero()) {
        // Log(z) == Log(cz) + ez*Log(t)
        IExpr logHalfZ = F.Plus(F.Log(F.Times(F.C1D2, cz)), F.Times(ez, logx));
        c = id == ID.BesselK ? F.Subtract(F.Negate(logHalfZ), S.EulerGamma)
            : F.Times(F.C2, F.Power(S.Pi, F.CN1), F.Plus(logHalfZ, S.EulerGamma));
        IExpr value = engine.evalQuiet(c);
        return value.isFree(t) ? new Lead(value, F.C0, logx) : null;
      }
      IExpr mu = nu.isNegative() ? nu.negate() : nu;
      IExpr singular = F.Power(F.Times(F.C2, F.Power(cz, F.CN1)), mu);
      if (id == ID.BesselK) {
        // K(-nu,z) = K(nu,z)
        c = F.Times(F.C1D2, F.Gamma(mu), singular);
      } else if (nu.isPositive() || nu.isInteger()) {
        // Y(-m,z) = (-1)^m*Y(m,z)
        IExpr sign = nu.isPositive() ? F.CN1 : F.Negate(F.Power(F.CN1, mu));
        c = F.Times(sign, F.Gamma(mu), F.Power(S.Pi, F.CN1), singular);
      } else {
        return null;
      }
      e = F.Times(F.CN1, ez, mu);
    }
    IExpr coefficient = engine.evaluate(c);
    IExpr exponent = engine.evaluate(e);
    return coefficient.isZero() ? null : new Lead(coefficient, exponent, logx);
  }

  /**
   * <code>f(u)</code> where <code>u</code> tends to a finite limit and <code>f</code> is continuous
   * there: the leading term is the constant <code>f(u0)</code>. When <code>f(u0)</code> vanishes the
   * constant carries no information and a series expansion is needed instead.
   */

  /**
   * Whether the head has jump discontinuities, so that its value AT a point says nothing about the
   * values approached from either side.
   *
   * <p>
   * Every route that takes a limit by substituting the point - this class's continuity case, and
   * the direct-substitution and argument-limiting paths in the {@code Limit} evaluator - must
   * consult this, which is why the list lives in one place. Beyond the step functions the machinery
   * already knew about, the rest were found by probing each discontinuous builtin at a jump:
   * <code>Limit(PrimePi(x), x-&gt;2)</code> answered 1 rather than reporting that the one-sided
   * limits 0 and 1 disagree.
   */
  public static boolean isDiscontinuousHead(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Floor:
      case ID.Ceiling:
      case ID.Round:
      case ID.UnitStep:
      case ID.IntegerPart:
      case ID.FractionalPart:
      case ID.Mod:
      case ID.Quotient:
      case ID.Boole:
      case ID.SawtoothWave:
      case ID.SquareWave:
      case ID.UnitBox:
      case ID.HeavisidePi:
      case ID.HeavisideTheta:
      case ID.PrimePi:
      case ID.KroneckerDelta:
      case ID.DiscreteDelta:
      case ID.DiracDelta:
      case ID.Piecewise:
        return true;
      default:
        return false;
    }
  }

  private static Lead continuousLead(IAST ast, Lead argLead, int sign, ISymbol t, IExpr logx,
      EvalEngine engine, int depth) {
    if (argLead.coefficientHasLogx()) {
      return null;
    }
    if (isDiscontinuousHead(ast.head())) {
      // These are piecewise constant: f(arg0) is the value AT the point, which is not the value
      // approached from either side. Reading Floor(x) at x -> 2 as Floor(2) would answer 2 for a
      // limit that does not exist, the one-sided values being 1 and 2.
      return null;
    }
    if (sign < 0) {
      return leadAtInfinity(ast, argLead, t, logx, engine);
    }
    IExpr arg0 = sign > 0 ? F.C0 : argLead.coefficient();
    if (!arg0.isFree(t)) {
      return null;
    }
    IExpr value = engine.evalQuiet(ast.setAtCopy(1, arg0));
    if (!value.isPresent() || !value.isFree(t) || value.isIndeterminate()
        || value.isDirectedInfinity() || !value.isSpecialsFree()) {
      return null;
    }
    if (isProvablyZero(value, engine)) {
      return nseriesLead(ast, t, logx, 1, engine);
    }
    return new Lead(value, F.C0, logx);
  }

  /**
   * <code>f(u)</code> where <code>u</code> tends to <code>Infinity</code> or
   * <code>-Infinity</code> and <code>f</code> has a finite value other than 0 there, like
   * <code>ArcTan</code> and <code>Erf</code>: the leading term is that constant.
   *
   * @return <code>null</code> if there is no such value, or if it differs for the other side of
   *         <code>t == 0</code> and both sides are asked for
   */
  private static Lead leadAtInfinity(IAST ast, Lead argLead, ISymbol t, IExpr logx,
      EvalEngine engine) {
    final IExpr c = argLead.coefficient();
    if (!ast.isAST1() || !(c.isPositiveResult() || c.isNegativeResult())) {
      return null;
    }
    final boolean positive = c.isPositiveResult();
    final IExpr value =
        engine.evalQuiet(ast.setAtCopy(1, positive ? F.CInfinity : F.CNInfinity));
    // ArcTanh(u) has a branch cut along the real axis: only for a real u it is the value on the cut
    if (!(value.isRealResult() || ast.isAST(S.ArcTanh, 2) && isRealFunction(ast.arg1(), t))
        || !value.isSpecialsFree() || isProvablyZero(value, engine)) {
      return null;
    }
    if (TWO_SIDED.get()) {
      // c*t^e with an even e has the same sign for t < 0
      final IExpr e = argLead.exponent();
      if (!e.isInteger() || (!((IInteger) e).isEven() && !value
          .equals(engine.evalQuiet(ast.setAtCopy(1, positive ? F.CNInfinity : F.CInfinity))))) {
        return null;
      }
    }
    return new Lead(value, F.C0, logx);
  }

  /**
   * Whether <code>u</code> is seen to be real for every <code>t &gt; 0</code>: a sum, a product or
   * an integer power of real functions, or a real power of a positive one.
   */
  private static boolean isRealFunction(IExpr u, ISymbol t) {
    if (u.equals(t) || u.isFree(t)) {
      return u.equals(t) || u.isRealResult();
    }
    if (u.isPlus() || u.isTimes()) {
      return ((IAST) u).forAll(x -> isRealFunction(x, t));
    }
    return u.isPower() && (u.exponent().isInteger() && isRealFunction(u.base(), t)
        || isPositiveFunction(u, t));
  }

  /**
   * Whether <code>u</code> is seen to be positive for every <code>t &gt; 0</code>: a sum, a product
   * or a real power of positive functions.
   */
  private static boolean isPositiveFunction(IExpr u, ISymbol t) {
    if (u.equals(t) || u.isFree(t)) {
      return u.equals(t) || u.isPositiveResult();
    }
    if (u.isPlus() || u.isTimes()) {
      return ((IAST) u).forAll(x -> isPositiveFunction(x, t));
    }
    return u.isPower() && u.exponent().isFree(t) && u.exponent().isRealResult()
        && isPositiveFunction(u.base(), t);
  }

  // ------------------------------------------------------------------ helpers

  private static Lead reciprocal(Lead lead, EvalEngine engine) {
    IExpr c = engine.evalQuiet(F.Power(lead.coefficient(), F.CN1));
    IExpr e = engine.evalQuiet(F.Negate(lead.exponent()));
    if (!c.isPresent() || !e.isPresent() || c.isZero()) {
      return null;
    }
    return new Lead(c, e, lead.logx());
  }

  private static Lead scale(Lead lead, IExpr factor, EvalEngine engine) {
    IExpr c = engine.evalQuiet(F.Times(factor, lead.coefficient()));
    if (!c.isPresent() || c.isZero()) {
      return null;
    }
    return new Lead(c, lead.exponent(), lead.logx());
  }

  /**
   * Leading term of <code>Log(g)</code>, following SymPy's five steps
   * (<code>exponential.py</code> 1062-1104) specialised to <code>t -&gt; 0+</code>, where
   * <code>Log(cdir)</code> vanishes.
   */
  private static Lead logLead(IExpr g, ISymbol t, IExpr logx, EvalEngine engine, int depth) {
    IExpr arg = engine.evalQuiet(F.Together(g));
    if (!arg.isPresent()) {
      arg = g;
    }
    Lead inner = dispatch(arg, t, logx, engine, depth + 1);
    if (inner == null || inner.coefficientHasLogx()) {
      return null;
    }
    int sign = inner.exponentSign(engine);
    if (sign == UNDECIDABLE) {
      return null;
    }
    if (sign == 0 && inner.coefficient().isOne()) {
      // Log(1 + h) ~ h : the constant term cancels, so recurse on the vanishing part
      return dispatch(engine.evaluate(F.Subtract(arg, F.C1)), t, logx, engine, depth + 1);
    }
    IExpr c = engine.evalQuiet(F.Plus(F.Log(inner.coefficient()), F.Times(inner.exponent(), logx)));
    if (!c.isPresent() || c.isZero() || !c.isFree(t)) {
      return null;
    }
    return new Lead(c, F.C0, logx);
  }

  // ------------------------------------------------------------- nseries path

  /**
   * The single adaptive-order series fallback, used when the structural analysis cancels to zero.
   *
   * <p>
   * This consolidates the hand-rolled "expand until something non-zero appears" loops that had
   * grown independently in {@code SeriesFunctions.Series}, {@code Asymptotic.leadingTerm} and
   * {@code ASTSeriesData}. Order is raised by doubling; a {@code null} series means an unsupported
   * shape rather than an under-resolved one, so it stops immediately.
   *
   * @param n0 the order to start from
   * @return the leading term, or {@code null}
   */
  public static Lead nseriesLead(IExpr f, ISymbol t, IExpr logx, int n0, EvalEngine engine) {
    if (!ALLOW_SERIES.get()) {
      return null;
    }
    int depth = NSERIES_DEPTH.get();
    if (depth >= MAX_NSERIES_DEPTH) {
      return null;
    }
    NSERIES_DEPTH.set(depth + 1);
    try {
      int order = Math.max(1, n0);
      for (int i = 0; i < 5; i++, order *= 2) {
        ASTSeriesData series;
        try {
          series = ASTSeriesData.seriesDataRecursive(f, t, F.C0, order, -1, engine);
        } catch (RuntimeException rex) {
          return null;
        }
        if (series == null) {
          return null;
        }
        // Skip vanishing coefficients. The test has to be a real zero test, not just a syntactic
        // one: with a symbolic parameter the coefficient can cancel without looking like zero
        // (-1 + 1/(1+n) + n/(1+n) is zero for every n), and accepting it would report a leading
        // term whose coefficient is zero instead of expanding one order further.
        int index = series.minExponent();
        while (index < series.truncateOrder()
            && isProvablyZero(series.coefficient(index), engine)) {
          index++;
        }
        if (index < series.truncateOrder()) {
          IExpr coefficient = series.coefficient(index);
          if (!coefficient.isPresent()) {
            return null;
          }
          if (!coefficient.isFree(t)) {
            // the logarithmic terms of a series like the one of BesselK(1,t): Log(t) is the
            // marker logx of the other leading terms; anything else of t is no coefficient
            coefficient = engine.evalQuiet(splitLogOfVariable(coefficient, t, logx));
            if (!coefficient.isFree(t)) {
              return null;
            }
          }
          IExpr exponent = F.QQ(index, series.puiseuxDenominator()).normalize();
          return new Lead(coefficient, exponent, logx);
        }
        // the whole truncation cancelled - the leading term is deeper, expand further
      }
      return null;
    } finally {
      NSERIES_DEPTH.set(depth);
    }
  }

  /**
   * Replace every <code>Log(c*t^p)</code> with a <code>t</code>-free <code>c</code> and
   * <code>p</code> by <code>Log(c)+p*logx</code>. For <code>t&gt;0</code> this split holds for
   * every complex <code>c</code>. All other parts of the expression stay as they are, so a factor
   * like <code>Sqrt(a^2)</code> keeps its value.
   */
  private static IExpr splitLogOfVariable(IExpr expr, ISymbol t, IExpr logx) {
    return expr.replaceAll(x -> {
      if (!x.isLog() || x.isFree(t)) {
        return F.NIL;
      }
      IExpr arg = x.first();
      IAST factors = arg.isTimes() ? (IAST) arg : F.Times(arg);
      IASTAppendable constant = F.TimesAlloc(factors.argSize());
      IASTAppendable exponent = F.PlusAlloc(2);
      for (IExpr factor : factors) {
        if (factor.isFree(t)) {
          constant.append(factor);
        } else if (factor.equals(t)) {
          exponent.append(F.C1);
        } else if (factor.isPower() && factor.base().equals(t) && factor.exponent().isFree(t)) {
          exponent.append(factor.exponent());
        } else {
          return F.NIL;
        }
      }
      return F.Plus(F.Log(constant.oneIdentity1()), F.Times(exponent.oneIdentity0(), logx));
    }).orElse(expr);
  }

  // -------------------------------------------------------- exponent ordering

  /**
   * Order two t-free exponents.
   *
   * <p>
   * Exact reasoning first, numeric only as a tie-breaker, and an explicit {@link #UNDECIDABLE}
   * rather than a silent guess. The rankers this replaces compared exponents with a bare
   * <code>1e-9</code> epsilon and treated "too close to call" as equality.
   *
   * @return <code>-1</code>, <code>0</code>, <code>1</code>, or {@link #UNDECIDABLE}
   */
  public static int compareExponents(IExpr a, IExpr b, EvalEngine engine) {
    if (a.equals(b)) {
      return 0;
    }
    if (a instanceof IRational && b instanceof IRational) {
      return ((IRational) a).compareTo((IRational) b);
    }
    IExpr difference = engine.evalQuiet(F.Subtract(a, b));
    if (!difference.isPresent()) {
      return UNDECIDABLE;
    }
    if (difference.isZero()) {
      return 0;
    }
    if (difference instanceof IRational) {
      return ((IRational) difference).complexSign();
    }
    if (difference.isNumericFunction(true)) {
      try {
        double value = engine.evalDouble(difference);
        if (!Double.isNaN(value) && Math.abs(value) > 1.0e-9) {
          return value > 0 ? 1 : -1;
        }
      } catch (RuntimeException rex) {
        // fall through to the symbolic comparison
      }
      // too close to call numerically - only an exact zero test can decide it
      return engine.evalTrue(F.PossibleZeroQ(difference)) ? 0 : UNDECIDABLE;
    }
    // free parameters: whatever the assumptions can prove, nothing more
    if (engine.evalTrue(F.Greater(difference, F.C0))) {
      return 1;
    }
    if (engine.evalTrue(F.Less(difference, F.C0))) {
      return -1;
    }
    return UNDECIDABLE;
  }

  /** Largest integer not exceeding {@code exponent}, or 0 when it cannot be evaluated. */
  private static int exponentFloor(IExpr exponent, EvalEngine engine) {
    try {
      IExpr floor = engine.evalQuiet(F.Floor(exponent));
      if (floor.isInteger()) {
        return floor.toIntDefault(0);
      }
    } catch (RuntimeException rex) {
      // fall through
    }
    return 0;
  }

  /**
   * Whether the tied leading coefficients annihilate.
   *
   * <p>
   * This has to see through symbolic cancellation, not just syntactic zeros: the sum
   * <code>-1 + 1/(1+n) + n/(1+n)</code> is zero for every n, and missing it makes the caller report
   * a leading term whose coefficient is zero - which is not a leading term at all. Progressively
   * stronger tests, cheapest first.
   */
  private static boolean isProvablyZero(IExpr expr, EvalEngine engine) {
    if (expr.isZero()) {
      return true;
    }
    if (expr.isNumber()) {
      return false;
    }
    IExpr together = engine.evalQuiet(F.Together(expr));
    if (together.isPresent() && together.isZero()) {
      return true;
    }
    if (engine.evalTrue(F.PossibleZeroQ(expr))) {
      return true;
    }
    IExpr simplified = engine.evalQuiet(F.Simplify(expr));
    return simplified.isPresent() && simplified.isZero();
  }
}
