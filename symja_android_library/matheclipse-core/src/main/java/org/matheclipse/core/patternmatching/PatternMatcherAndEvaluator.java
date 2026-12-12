package org.matheclipse.core.patternmatching;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ConditionException;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IEvalStepListener;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.ruleindex.SubstitutionPlanStats;

/**
 * A specialized <b>Pattern Matcher</b> that holds a Right-Hand Side (RHS) expression for immediate
 * substitution.
 * <p>
 * {@code PatternMatcherAndEvaluator} extends the standard {@link PatternMatcher} to represent a
 * complete transformation rule (e.g., {@code f[x_] := x^2} or {@code x_ -> 0}). While the parent
 * class is responsible for verifying if an input matches the <i>structure</i> of the Left-Hand Side
 * (LHS) and binding variables, this class stores the <b>Right-Hand Side (RHS)</b> to be evaluated
 * if that match succeeds.
 * </p>
 *
 * <h3>1. The Transformation Process</h3>
 * <p>
 * This class encapsulates the logic for the "Match & Replace" cycle:
 * </p>
 * <ol>
 * <li><b>Match (Inherited):</b> The input is tested against the LHS pattern using
 * {@link PatternMatcher#test(IExpr)}. If successful, variables are bound in the {@link IPatternMap}
 * (e.g., {@code x -> 5}).</li>
 * <li><b>Substitute:</b> The bound variables are substituted into the stored {@code fRightHandSide}
 * expression.</li>
 * <li><b>Evaluate:</b> The resulting expression is evaluated (if the rule is immediate) or returned
 * (if delayed) to produce the final result.</li>
 * </ol>
 *
 * <h3>2. Usage in Symja</h3>
 * <p>
 * This is the underlying engine for:
 * </p>
 * <ul>
 * <li><b>Function Definitions:</b> {@code SetDelayed[f[x_], body]} creates a
 * {@code PatternMatcherAndEvaluator} attached to the symbol {@code f}.</li>
 * <li><b>Replacement Rules:</b> {@code ReplaceAll[expr, lhs :> rhs]} uses this class to scan and
 * transform parts of {@code expr}.</li>
 * </ul>
 *
 * <h3>3. Usage Examples</h3>
 *
 * <h4>Defining a Transformation Rule</h4>
 * 
 * <pre>
 * // Represents the rule: f[x_] :> x^2
 * ISymbol f = F.Dummy("f");
 * ISymbol x = F.Dummy("x");
 *
 * // 1. LHS Pattern: f[x_]
 * IAST lhs = F.unary(f, F.$p(x, null));
 *
 * // 2. RHS Expression: x^2
 * IExpr rhs = F.Sqr(x);
 *
 * // 3. Create the evaluator
 * PatternMatcherAndEvaluator rule = new PatternMatcherAndEvaluator(lhs, rhs);
 *
 * // 4. Apply to input: f[4]
 * IExpr input = F.unary(f, F.C4);
 * if (rule.test(input)) {
 *   // The rule internally calculates the result during the test/replace phase
 *   // In a real scenario, you would use rule.replaceAll(input) or similar methods.
 * }
 * </pre>
 *
 * @see org.matheclipse.core.patternmatching.PatternMatcher
 * @see org.matheclipse.core.patternmatching.IPatternMap
 * @see org.matheclipse.core.expression.Pattern
 */
public class PatternMatcherAndEvaluator extends PatternMatcher implements Externalizable {

  private static final long serialVersionUID = 2241135467123931061L;

  /**
   * The right-hand-side expression of the pattern-matching rule.
   */
  protected IExpr fRightHandSide;

  /**
   * 
   */
  protected transient IExpr fReturnResult = F.NIL;


  /**
   * The substituted match after applying the pattern-matching rule.
   */
  protected transient IExpr fSubstitutedMatch = F.NIL;

  /**
   * Precompiled substitution of {@link #fRightHandSide}, built on the first substitution. All its
   * fields are final, so the benign race of two threads building it publishes safely.
   *
   * @see SubstitutionPlan
   */
  private transient SubstitutionPlan fRightHandSidePlan;

  /**
   * <code>true</code> if {@link SubstitutionPlan#build(IExpr, IPatternMap)} declined this
   * right-hand-side, so it is not attempted again.
   */
  private transient boolean fRightHandSidePlanRefused;

  /**
   * The slots which a complete match of the left-hand side binds, or {@link #ALL_SLOTS} if every
   * slot is bound; <code>null</code> until it is first needed. See
   * {@link #isMatchComplete(IPatternMap)}.
   */
  private transient int[] fRequiredSlots;

  /** Marker of {@link #fRequiredSlots}: a complete match binds every slot. */
  private static final int[] ALL_SLOTS = new int[0];

  /**
   * Substitute the pattern values into the right-hand-side of this rule.
   *
   * <p>
   * Uses a {@link SubstitutionPlan} compiled from the right-hand-side, which rebuilds only the
   * nodes on a path to a replaced symbol instead of walking the whole expression. Falls back to
   * {@link IPatternMap#substituteSymbols(IExpr, IExpr)} for a right-hand-side the plan builder does
   * not model.
   *
   * @param patternMap the values to substitute
   * @param nilOrEmptySequence value of an unassigned pattern, see
   *        {@link SubstitutionPlan#substitute(IPatternMap, IExpr)}
   */
  private IExpr substituteRightHandSide(IPatternMap patternMap, IExpr nilOrEmptySequence) {
    java.util.Set<ISymbol> locals = rightHandSideLocals();
    if (!locals.isEmpty()) {
      // rename the Module/With/Function locals which would capture a symbol of a value
      IExpr renamed = renameCollidingLocals(fRightHandSide, patternMap, locals);
      if (renamed.isPresent()) {
        return patternMap.substituteSymbols(renamed, nilOrEmptySequence);
      }
    }
    if (Config.SUBSTITUTION_PLAN && !fRightHandSidePlanRefused) {
      SubstitutionPlan plan = fRightHandSidePlan;
      if (plan == null) {
        // a benign race can compile this twice; SubstitutionPlan is deeply final, so either
        // instance publishes safely and both describe the same right-hand-side
        plan = SubstitutionPlan.build(fRightHandSide, patternMap);
        if (plan == null) {
          fRightHandSidePlanRefused = true;
        } else {
          fRightHandSidePlan = plan;
        }
      }
      if (plan != null) {
        IExpr planned = plan.substitute(patternMap, nilOrEmptySequence).orElse(fRightHandSide);
        if (Config.SUBSTITUTION_PLAN_VALIDATE) {
          // the generic result is the one which is returned, so an incorrect plan cannot change a
          // result while this mode is on
          IExpr generic = patternMap.substituteSymbols(fRightHandSide, nilOrEmptySequence);
          SubstitutionPlanStats.checked(SubstitutionPlan.equalWithFlags(planned, generic), planned,
              generic);
          return generic;
        }
        SubstitutionPlanStats.plannedSubstitution();
        return planned;
      }
    }
    SubstitutionPlanStats.genericSubstitution();
    return patternMap.substituteSymbols(fRightHandSide, nilOrEmptySequence);
  }

  /** The locals of the scoping constructs of the right-hand side, <code>null</code> until computed. */
  private transient java.util.Set<ISymbol> fRightHandSideLocals;

  private java.util.Set<ISymbol> rightHandSideLocals() {
    java.util.Set<ISymbol> locals = fRightHandSideLocals;
    if (locals == null) {
      locals = CaptureAvoidance.scopeLocals(fRightHandSide);
      fRightHandSideLocals = locals;
    }
    return locals;
  }

  /**
   * Rename the locals of the scoping constructs in <code>rhs</code> which collide with a symbol of
   * the pattern values - see {@link CaptureAvoidance}.
   *
   * @return {@link F#NIL} if nothing collides
   */
  static IExpr renameCollidingLocals(IExpr rhs, IPatternMap patternMap,
      java.util.Set<ISymbol> locals) {
    int size = patternMap.size();
    java.util.List<IExpr> values = new java.util.ArrayList<IExpr>(size);
    java.util.List<ISymbol> symbols = new java.util.ArrayList<ISymbol>(size);
    for (int i = 0; i < size; i++) {
      values.add(patternMap.getValue(i));
      IExpr key = patternMap.getKey(i);
      if (key instanceof ISymbol) {
        symbols.add((ISymbol) key);
      } else if (key instanceof IPatternObject && ((IPatternObject) key).getSymbol() != null) {
        symbols.add(((IPatternObject) key).getSymbol());
      }
    }
    if (!CaptureAvoidance.collides(values, locals)) {
      return F.NIL;
    }
    return CaptureAvoidance.renameColliding(rhs, values, symbols, EvalEngine.get());
  }

  public PatternMatcherAndEvaluator() {
    fRightHandSide = F.NIL;
    fSubstitutedMatch = F.NIL;
  }

  public PatternMatcherAndEvaluator(final IExpr leftHandSide, final IExpr rightHandSide) {
    this(SET_DELAYED, leftHandSide, rightHandSide);
  }

  public PatternMatcherAndEvaluator(final int setSymbol, final IExpr leftHandSide,
      final IExpr rightHandSide) {
    this(setSymbol, leftHandSide, rightHandSide, true, 0);
  }

  public PatternMatcherAndEvaluator(final int setSymbol, final IExpr leftHandSide,
      final IExpr rightHandSide, boolean initAll, int patternHash) {
    super(setSymbol, leftHandSide, initAll);
    fRightHandSide = rightHandSide;
    fPatterHash = patternHash;
    fPatternMap = createPatternMap();
  }

  @Override
  public final boolean isPatternHashAllowed(int patternHash) {
    return fPatterHash == 0 || fPatterHash == patternHash;
  }

  @Override
  public Object clone() throws CloneNotSupportedException {
    PatternMatcherAndEvaluator v = (PatternMatcherAndEvaluator) super.clone();
    v.fRightHandSide = fRightHandSide;
    v.fReturnResult = F.NIL;
    if (fPatternMap != null) {
      v.fPatternMap = fPatternMap.copy();
    }
    return v;
  }

  @Override
  public IPatternMatcher copy() {
    PatternMatcherAndEvaluator v = new PatternMatcherAndEvaluator();
    copyEvaluatorFieldsTo(v);
    return v;
  }

  /**
   * Copy all fields except the per-match state (<code>fReturnResult</code>,
   * <code>fSubstitutedMatch</code>) into <code>v</code>.
   */
  protected final void copyEvaluatorFieldsTo(PatternMatcherAndEvaluator v) {
    copyBaseFieldsTo(v);
    v.fRightHandSide = fRightHandSide;
    // the plan depends only on the right-hand-side and the slot layout, and IPatternMap#copy()
    // preserves that layout - so the copy can use the same plan
    v.fRightHandSidePlan = fRightHandSidePlan;
    v.fRightHandSidePlanRefused = fRightHandSidePlanRefused;
    // like in clone() - fReturnResult is per-match state and must not leak into the copy
    v.fReturnResult = F.NIL;
  }

  @Override
  public boolean checkRHSCondition(EvalEngine engine) {
    IPatternMap patternMap = createPatternMap();
    if (patternMap.getRHSEvaluated()) {
      return true;
    }
    if (!(fRightHandSide.isCondition() || fRightHandSide.isBlockModuleOrWithCondition())) {
      return true;
    }
    if (!isMatchComplete(patternMap)) {
      return true;
    }

    final boolean flatOrOrderless = fLhsPatternExpr.isFlatAST() || fLhsPatternExpr.isOrderlessAST();
    IAST bindings = null;
    if (flatOrOrderless) {
      bindings = F.List(bindingValues(patternMap));
      if (engine.isFailedCondition(fRightHandSide, bindings)) {
        // a flat and orderless match reaches the same bindings on several ways, and the condition
        // decides the same for all of them
        return false;
      }
    }

    // from here on the guard is really evaluated: the right-hand-side is substituted and run
    org.matheclipse.core.patternmatching.ruleindex.RuleDispatchStats.rhsConditionEvaluation();
    boolean matched = false;
    IEvalStepListener stepListener = engine.getStepListener();
    final boolean isTraceMode = engine.isTraceRewriteRules();

    // Note: substituting only the `test` of a `body /; test` right-hand-side first, and the body
    // only once the test holds, was implemented and measured here. 95% of the conditions of the
    // Rubi rules fail, so it does remove real work - but it changed the wall clock by less than the
    // run to run drift. The reason is that the time "inside checkRHSCondition" is dominated by the
    // *successful* conditions, whose body evaluation recursively integrates again; the substitution
    // of a body which is then thrown away is a small slice. Do not re-add it without a measurement
    // which separates the recursive evaluation from the local substitution.
    engine.pushOptionsStack();
    // whatever this reads decides whether the rule applies, see EvalEngine#isConditionScope().
    // In body /; test only the test decides, and EvalEngine#evalTrue() gives it its scope: the
    // body runs once the rule applies, like the body of a rule without a condition. In
    // Module({x = init}, body /; test) the initializers decide as well.
    final boolean conditionScope = !fRightHandSide.isCondition();
    if (conditionScope) {
      engine.enterConditionScope();
    }
    final boolean evalLHSMode = engine.suspendEvalLHSMode();
    // the condition of a delayed `rhs /; test` decides, also for a rule of ReplaceAll: a failing
    // test lets the matcher try the next way to match. With lhs -> rhs /; test it is just data.
    final boolean evalRHSMode = engine.isEvalRHSMode();
    if ((getFlags() & (IPatternMatcher.SET_DELAYED | IPatternMatcher.UPSET_DELAYED
        | IPatternMatcher.TAGSET_DELAYED)) != 0) {
      engine.setEvalRHSMode(true);
    }
    try {
      engine.setOptionsPattern(optionsHead(), patternMap);
      // substituted once the options of this rule are on the stack: the OptionValue(name) calls
      // in the right-hand side are resolved while substituting, and read the innermost frame
      IExpr rhs = substituteRightHandSide(patternMap, F.CEmptySequence);
      if (isTraceMode) {
        IExpr lhs = getLHSExprToMatch();
        if (lhs.isPresent()) {
          stepListener.setUp(lhs, 0, lhs);
          try {
            fReturnResult = engine.addEvaluatedTraceStep(lhs, rhs, traceHints());
          } finally {
            stepListener.tearDown(F.NIL, 0, true, lhs);
          }
        } else {
          fReturnResult = rhs.eval(engine);
        }
      } else {
        fReturnResult = rhs.eval(engine);
      }
      matched = true;
    } catch (final ConditionException e) {
      matched = false;
    } catch (final ReturnException e) {
      fReturnResult = e.getValue();
      matched = true;
    } finally {
      engine.setEvalRHSMode(evalRHSMode);
      engine.restoreEvalLHSMode(evalLHSMode);
      if (conditionScope) {
        engine.exitConditionScope();
      }
      engine.popOptionsStack();
    }
    patternMap.setRHSEvaluated(matched);
    if (!matched && bindings != null) {
      engine.addFailedCondition(fRightHandSide, bindings);
    }
    if (matched) {
      org.matheclipse.core.patternmatching.ruleindex.RuleDispatchStats.rhsConditionHeld();
    }
    return matched;
  }

  /**
   * The values of the slots, as the key of a failed condition: a slot of an alternative which did
   * not match has no value and gets <code>Missing("UnboundPatternSlot")</code>.
   */
  private static IExpr[] bindingValues(IPatternMap patternMap) {
    IExpr[] values = patternMap.copyPattern();
    for (int i = 0; i < values.length; i++) {
      if (values[i] == null) {
        values[i] = F.Missing(F.stringx("UnboundPatternSlot"));
      }
    }
    return values;
  }

  /**
   * Whether the left-hand side has been matched as far as a complete match binds it, so that the
   * condition of the right-hand side can be decided. A pattern which stands only inside an
   * <code>Alternatives</code> or an <code>Except</code> is not bound by every complete match: of
   * <code>x : (_a | _b)</code> one alternative stays unbound, and the pattern of
   * <code>Except(_b)</code> never is. Without this a rule such as
   * <code>x : (_a | _b) :&gt; (rhs /; test)</code> never decided its test and returned the
   * <code>Condition</code> itself.
   */
  private boolean isMatchComplete(IPatternMap patternMap) {
    if (patternMap.isAllPatternsAssigned()) {
      return true;
    }
    int[] required = fRequiredSlots;
    if (required == null) {
      required = requiredSlots(patternMap);
      fRequiredSlots = required;
    }
    if (required == ALL_SLOTS) {
      return false;
    }
    for (int slot : required) {
      if (patternMap.getValue(slot) == null) {
        return false;
      }
    }
    return true;
  }

  private int[] requiredSlots(IPatternMap patternMap) {
    if (fLhsPatternExpr == null) {
      return ALL_SLOTS;
    }
    java.util.BitSet required = new java.util.BitSet();
    // [0]: an Alternatives or Except was found, [1]: a named pattern has no slot
    boolean[] state = new boolean[2];
    collectRequiredSlots(fLhsPatternExpr, patternMap, required, state);
    if (!state[0] || state[1]) {
      // without Alternatives or Except a complete match binds every slot; and a pattern whose
      // slot is not known keeps the strict test
      return ALL_SLOTS;
    }
    return required.stream().toArray();
  }

  /**
   * Collect the slots of the patterns outside of any <code>Alternatives</code> or
   * <code>Except</code>, also inside the pattern of a <code>name : pattern</code>. A slot is found
   * by the symbol of its pattern, an unnamed one by the pattern object.
   */
  private static void collectRequiredSlots(IExpr expr, IPatternMap patternMap,
      java.util.BitSet required, boolean[] state) {
    if (expr instanceof IPatternObject) {
      final ISymbol symbol = ((IPatternObject) expr).getSymbol();
      final int slot = patternMap.indexOf(symbol != null ? symbol : expr);
      if (slot >= 0) {
        required.set(slot);
      } else if (symbol != null) {
        state[1] = true;
      }
      if (expr instanceof org.matheclipse.core.expression.PatternNested) {
        collectRequiredSlots(
            ((org.matheclipse.core.expression.PatternNested) expr).getPatternExpr(), patternMap,
            required, state);
      }
      return;
    }
    if (!expr.isAST()) {
      return;
    }
    if (expr.isAlternatives() || expr.isExcept()) {
      state[0] = true;
      return;
    }
    final IAST ast = (IAST) expr;
    if (ast.isAST(S.Pattern, 3) && ast.arg1().isSymbol()) {
      // a pattern still written as Pattern(name, p)
      final int slot = patternMap.indexOf(ast.arg1());
      if (slot >= 0) {
        required.set(slot);
      } else {
        state[1] = true;
      }
      collectRequiredSlots(ast.arg2(), patternMap, required, state);
      return;
    }
    collectRequiredSlots(ast.head(), patternMap, required, state);
    for (IExpr arg : ast) {
      collectRequiredSlots(arg, patternMap, required, state);
    }
  }

  @Override
  public final IExpr eval(final IExpr leftHandSide, EvalEngine engine) {
    return replaceEvaled(leftHandSide, engine);
  }

  public IExpr replace(final IExpr leftHandSide, EvalEngine engine) {
    return replaceInternal(leftHandSide, engine, false, false);
  }

  /**
   * Like {@link #replace(IExpr, EvalEngine)}, but the rule must match <code>leftHandSide</code> as
   * a whole: a run of the arguments of a <code>Flat</code> or <code>Orderless</code> expression
   * isn't replaced, as in <code>Replace(a+b+c, a+b-&gt;x)</code>.
   */
  public IExpr replaceWhole(final IExpr leftHandSide, EvalEngine engine) {
    return replaceInternal(leftHandSide, engine, false, true);
  }

  public IExpr replaceEvaled(final IExpr leftHandSide, EvalEngine engine) {
    return replaceInternal(leftHandSide, engine, true, false);
  }

  private IExpr replaceInternal(final IExpr leftHandSide, EvalEngine engine, boolean evaluate,
      boolean wholeOnly) {
    // the conditions which failed are remembered for the whole replacement, the matches of its
    // sub-expressions on copies of this rule included
    final boolean outermost = engine.beginFailedConditions();
    try {
      return replaceInternalMatch(leftHandSide, engine, evaluate, wholeOnly);
    } finally {
      if (outermost) {
        engine.endFailedConditions();
      }
    }
  }

  private IExpr replaceInternalMatch(final IExpr leftHandSide, EvalEngine engine,
      boolean evaluate, boolean wholeOnly) {
    IPatternMap patternMap = null;

    // reset per-match state; this matcher instance may be reused for several expressions (for
    // example the PatternMatcherList instances in Functors are applied without copy()), and a
    // fReturnResult of a previous match would short-circuit replacePatternMatch()
    fReturnResult = F.NIL;

    if (isRuleWithoutPatterns()) {
      if (isSameLiteral(fLhsPatternExpr, leftHandSide)) {
        return replaceEqualMatch(leftHandSide, engine, evaluate);
      }
      if (wholeOnly) {
        return F.NIL;
      }
      if (!(fLhsPatternExpr.isOrderlessAST() && leftHandSide.isOrderlessAST())
          && !(fLhsPatternExpr.isFlatAST() && leftHandSide.isFlatAST())) {
        return F.NIL;
      }
      if (fLhsPatternExpr.size() == leftHandSide.size()) {
        return F.NIL;
      }
    } else {
      patternMap = createPatternMap();
      patternMap.initPattern();
      setLHSExprToMatch(leftHandSide);
      if (matchExpr(fLhsPatternExpr, leftHandSide, engine, new StackMatcher(engine))) {
        return replacePatternMatch(leftHandSide, patternMap, engine, evaluate);
      }
    }

    if (!wholeOnly && fLhsPatternExpr.isASTOrAssociation() && leftHandSide.isASTOrAssociation()) {
      IExpr lhs = fLhsPatternExpr;
      if (lhs.isAST(S.HoldPattern, 2)) {
        lhs = lhs.first();
      }
      IExpr condition = F.NIL;
      if (lhs.isCondition() && lhs.first().isFlatAST() && !lhs.first().isOrderlessAST()) {
        // HoldPattern(f(x_, y_) /; test) on a run of a Flat f: the test decides for each run
        condition = lhs.second();
        lhs = lhs.first();
      }
      if (lhs.isAST()) {
        return replaceSubExpressionOrderlessFlat((IAST) lhs, (IAST) leftHandSide,
            fRightHandSide, condition, engine);
      }
    }
    return F.NIL;
  }

  /**
   * A match which contains a pattern was found.
   *
   * <p>
   * Assumption <code>
   * matchExpr(fLhsPatternExpr, leftHandSide, engine, new StackMatcher(engine)) == true</code>.
   *
   * @param leftHandSide
   * @param patternMap
   * @param engine
   */
  public IExpr replacePatternMatch(final IExpr leftHandSide, IPatternMap patternMap,
      EvalEngine engine, boolean evaluate) {
    if (fReturnResult.isPresent()) {
      // a delayed up-value has its condition on the right-hand-side evaluated like a down-value
      if ((getFlags() & (IPatternMatcher.SET_DELAYED | IPatternMatcher.UPSET_DELAYED
          | IPatternMatcher.TAGSET_DELAYED)) != 0) {
        boolean oldEvalRHSMode = engine.isEvalRHSMode();
        try {
          engine.setEvalRHSMode(true);
          IExpr temp = fReturnResult.eval(engine);
          return temp;
        } catch (ConditionException cex) {
          return F.NIL;
        } finally {
          engine.setEvalRHSMode(oldEvalRHSMode);
        }
      }
      return fReturnResult;
    }

    boolean oldEvalRHSMode = engine.isEvalRHSMode();
    engine.pushOptionsStack();
    try {
      engine.setEvalRHSMode(true);
      if (fLhsPatternExpr != null) {
        engine.setOptionsPattern(optionsHead(), patternMap);
      }
      if (fRightHandSide == DUMMY_SUBSET_CASES) {
        fSubstitutedMatch = patternMap.substitutePatterns(fLhsPatternExpr, F.CEmptySequence);
      } else {
        fSubstitutedMatch = substituteRightHandSide(patternMap, F.CEmptySequence);
      }
      IExpr result = fSubstitutedMatch;
      if (evaluate) {
        if (engine.isTraceRewriteRules()) {
          return engine.addEvaluatedTraceStep(leftHandSide, result, traceHints());
        }
        return result.eval(engine);
      } else {
        return result;
      }
    } catch (final ConditionException e) {
      return F.NIL;
    } catch (final ReturnException e) {
      IExpr result = e.getValue();
      if (evaluate) {
        if (engine.isTraceRewriteRules()) {
          return engine.addEvaluatedTraceStep(leftHandSide, result, traceHints());
        }
        return result.eval(engine);
      }
      return result;
    } finally {
      engine.popOptionsStack();
      engine.setEvalRHSMode(oldEvalRHSMode);
    }
  }

  /**
   * The hints which identify the rule that is being applied, for the evaluation step listener.
   *
   * <p>
   * A rule of the Rubi integration rule set carries its rule number as its left-hand-side
   * priority, which makes the step nameable: <code>Rubi rule 1234</code>. Every other rule is a
   * plain rewrite, shown as its own left-hand-side pattern.
   *
   * @return <code>{headSymbol, "RuleKey", hintArg...}</code> as the varargs of
   *         {@link EvalEngine#addEvaluatedTraceStep(IExpr, IExpr, IExpr...)}
   */
  private IExpr[] traceHints() {
    final IExpr lhsPattern = fLhsPatternExpr != null ? fLhsPatternExpr : F.NIL;
    final int priority = getLHSPriority();
    if (priority != IPatternMap.DEFAULT_RULE_PRIORITY && lhsPattern.isAST(S.Integrate)) {
      // a rule of the Rubi rule set: the priority is the number the rule has there
      return new IExpr[] {S.Integrate, F.$str("RubiRule"), F.ZZ(priority),
          F.HoldForm(lhsPattern)};
    }
    final IExpr head = lhsPattern.isPresent() ? lhsPattern.topHead() : S.Null;
    return new IExpr[] {head, F.$str("RewriteRule"), F.HoldForm(lhsPattern),
        F.HoldForm(fRightHandSide)};
  }

  /**
   * A match which contains no pattern was found.
   *
   * <p>
   * Assumption <code>fLhsPatternExpr.equals(leftHandSide) == true</code>
   *
   * @param leftHandSide
   * @param engine
   * @param evaluate
   */
  private IExpr replaceEqualMatch(final IExpr leftHandSide, EvalEngine engine, boolean evaluate) {
    // the test of a delayed lhs :> rhs /; test decides also if lhs contains no pattern
    final boolean conditionalRHS =
        (fRightHandSide.isCondition() || fRightHandSide.isBlockModuleOrWithCondition())
            && (getFlags() & (IPatternMatcher.SET_DELAYED | IPatternMatcher.UPSET_DELAYED
                | IPatternMatcher.TAGSET_DELAYED)) != 0;
    if (!evaluate && !conditionalRHS) {
      return fRightHandSide;
    }
    final boolean evalRHSMode = engine.isEvalRHSMode();
    try {
      if (conditionalRHS) {
        engine.setEvalRHSMode(true);
        if (!evaluate) {
          if (fRightHandSide.isCondition()) {
            // only the test is evaluated, the body is returned as it is
            return engine.evalTrue(fRightHandSide.second()) ? fRightHandSide.first() : F.NIL;
          }
          return fRightHandSide.eval(engine);
        }
      }
      return evalEqualMatch(leftHandSide, fRightHandSide, engine);
    } catch (final ConditionException e) {
      return F.NIL;
    } catch (final ReturnException e) {
      return evalEqualMatch(leftHandSide, e.getValue(), engine);
    } finally {
      engine.setEvalRHSMode(evalRHSMode);
    }
  }

  private IExpr evalEqualMatch(final IExpr leftHandSide, IExpr result, EvalEngine engine) {
    if (engine.isTraceRewriteRules()) {
      return engine.addEvaluatedTraceStep(leftHandSide, result, traceHints());
    }
    return result.eval(engine);
  }

  @Override
  public final IExpr getRHS() {
    return IExpr.ofNullable(fRightHandSide);
  }

  public final IExpr getSubstitutedMatch() {
    return fSubstitutedMatch;
  }

  @Override
  public String toString() {
    if (fPatternMap == null) {
      return getAsAST().toString();
    }
    return fPatternMap.toString() + "\n" + getAsAST().toString();
  }

  @Override
  public void writeExternal(ObjectOutput objectOutput) throws IOException {
    writeRule(objectOutput, fRightHandSide);
  }

  @Override
  public void readExternal(ObjectInput objectInput) throws IOException, ClassNotFoundException {
    fRightHandSide = readRule(objectInput);
    if (fLhsPatternExpr != null) {
      // also restores fLHSPriority, which was formerly left at 0 - a deserialized rule would sort
      // in front of all other rules and compare wrongly in equivalentTo()
      initPriorityFromLhs();
      // restore the pattern hash pre-filter with the same rules as
      // RulesData#putDownRule(int, boolean, IExpr, IExpr, int)
      if (fLhsPatternExpr.isAST() && !RulesData.isComplicatedPatternRule(fLhsPatternExpr)
          && !fLhsPatternExpr.isCondition()) {
        fPatterHash = ((IAST) fLhsPatternExpr).patternHashCode();
      }
    }
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = super.hashCode();
    result = prime * result + ((fRightHandSide == null) ? 0 : fRightHandSide.hashCode());
    return result;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj)
      return true;
    if (!super.equals(obj))
      return false;
    PatternMatcherAndEvaluator other = (PatternMatcherAndEvaluator) obj;
    if (fRightHandSide == null) {
      return other.fRightHandSide == null;
    } else {
      return fRightHandSide.equals(other.fRightHandSide);
    }
  }
}
