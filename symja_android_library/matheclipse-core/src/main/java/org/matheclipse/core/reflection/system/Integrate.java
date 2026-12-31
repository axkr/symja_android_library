package org.matheclipse.core.reflection.system;

import static org.matheclipse.core.expression.F.Divide;
import static org.matheclipse.core.expression.F.Integrate;
import static org.matheclipse.core.expression.F.Log;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Times;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.apfloat.ApfloatInterruptedException;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.AssumptionFunctions;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.PowerTimesFunction;
import org.matheclipse.core.integrate.AntiderivativeCheck;
import org.matheclipse.core.integrate.BesselAngleIntegration;
import org.matheclipse.core.integrate.ChebyshevIntegration;
import org.matheclipse.core.integrate.DerivativeDivides;
import org.matheclipse.core.integrate.DefiniteIntegralFormulas;
import org.matheclipse.core.integrate.DiffUnderIntegral;
import org.matheclipse.core.integrate.ExponentialPolyLogIntegration;
import org.matheclipse.core.integrate.GlasserIntegration;
import org.matheclipse.core.integrate.HolonomicIntegration;
import org.matheclipse.core.integrate.IntegralTable;
import org.matheclipse.core.integrate.IntegrateTimeBudget;
import org.matheclipse.core.integrate.LaurentSubstitution;
import org.matheclipse.core.integrate.LogarithmicSubstitution;
import org.matheclipse.core.integrate.MeijerAntiderivative;
import org.matheclipse.core.integrate.NestedRootEuler;
import org.matheclipse.core.integrate.PerfectPowerRadical;
import org.matheclipse.core.integrate.PiecewiseIntegration;
import org.matheclipse.core.integrate.HighDegreeRational;
import org.matheclipse.core.integrate.PolynomialRadicalSubstitution;
import org.matheclipse.core.integrate.PrimitiveTowerIntegration;
import org.matheclipse.core.integrate.ProductPowerIntegration;
import org.matheclipse.core.integrate.QuadraticRadicalIntegration;
import org.matheclipse.core.integrate.QuadraticRadicalPolynomial;
import org.matheclipse.core.integrate.RadicalCoefficients;
import org.matheclipse.core.integrate.RadicalDerivative;
import org.matheclipse.core.integrate.RadicalSubstitution;
import org.matheclipse.core.integrate.ParametricRationalIntegration;
import org.matheclipse.core.integrate.RationalIntegration;
import org.matheclipse.core.integrate.ResidueIntegration;
import org.matheclipse.core.integrate.RischNorman;
import org.matheclipse.core.integrate.RootParametrization;
import org.matheclipse.core.integrate.SquareRootLogIntegration;
import org.matheclipse.core.integrate.SurdRadical;
import org.matheclipse.core.integrate.SurdRationalization;
import org.matheclipse.core.integrate.TranscendentalRisch;
import org.matheclipse.core.integrate.WeierstrassIntegration;
import org.matheclipse.core.integrate.rubi.UtilityFunctionCtors;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.expression.data.GridInterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.patternmatching.Matcher;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.core.reflection.system.rules.IntegratePowerTimesFunctionRules;
import com.google.common.cache.CacheBuilder;
import edu.jas.kern.PreemptingException;

/**
 * 
 *
 * <pre>
 * Integrate(f, x)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * integrates <code>f</code> with respect to <code>x</code>. The result does not contain the
 * additive integration constant.
 *
 * </blockquote>
 *
 * <pre>
 * Integrate(f, {x,a,b})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * computes the definite integral of <code>f</code> with respect to <code>x</code> from <code>a
 * </code> to <code>b</code>.
 *
 * </blockquote>
 *
 * <p>
 * See: <a href="https://en.wikipedia.org/wiki/Integral">Wikipedia: Integral</a>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; Integrate(x^2, x)
 * x^3/3
 *
 * &gt;&gt; Integrate(Tan(x) ^ 5, x)
 * -Log(Cos(x))-Tan(x)^2/2+Tan(x)^4/4
 * </pre>
 */
public class Integrate extends AbstractFunctionOptionEvaluator {


  private static final CountDownLatch COUNT_DOWN_LATCH = new CountDownLatch(1);

  /**
   * Define rules for functions of the form <code>Integrate(x^n * unaryFunction(m*x), x)</code>.
   */
  private static Matcher POWER_TIMES_FUNCTION_MATCHER;

  private static Matcher initPowerTimesFunction() {
    Matcher MATCHER = new Matcher();
    MATCHER.caseOfRules(IntegratePowerTimesFunctionRules.RULES);
    return MATCHER;
  }

  /**
   * Try to integrate functions of the form <code>x^n * f(m*x)</code>.
   */
  private static final PowerTimesFunction POWER_TIMES_FUNCTION = new PowerTimesFunction(
      org.matheclipse.core.reflection.system.Integrate::integrateXPowNTimesFMTimesX);

  /**
   * Causes the current thread to wait until the initializer thread (see {@link #setUp(ISymbol)})
   * has loaded the Integrate() rules.
   */
  @Override
  public final void await() throws InterruptedException {
    COUNT_DOWN_LATCH.await();
  }

  public static class IntegrateInitializer implements Runnable {
    @Override
    public void run() {
      // compareAndSet: exactly one thread performs the rule loading, even when several threads
      // call evaluate() concurrently (the Config.JAS_NO_THREADS path runs this inline)
      if (INTEGRATE_RULES_READ.compareAndSet(false, true)) {
        try {
          initializeRules();
        } finally {
          // always release the waiting evaluation threads - a latch stranded by an exception
          // during rule loading would block every further Integrate evaluation forever
          COUNT_DOWN_LATCH.countDown();
        }
      }
    }

    private static void initializeRules() {
      final EvalEngine engine = EvalEngine.get();
      // The rules below are attached to symbols of the System` and Rubi` context, which only
      // package mode allows to change. Config.JAS_NO_THREADS runs this initializer inline, on the
      // thread which evaluates the first Integrate(), so the engine has to be left as it was.
      final boolean packageMode = engine.isPackageMode();
      engine.setPackageMode(true);
      try {
        EvalEngine.withDeferredEpoch(() -> loadRules(engine));
      } finally {
        engine.setPackageMode(packageMode);
      }
    }

    private static void loadRules(final EvalEngine engine) {
      ContextPath path = engine.getContextPath();
      try {
        engine.getContextPath().add(org.matheclipse.core.expression.Context.RUBI);

        UtilityFunctionCtors.getUtilityFunctionsRuleASTRubi45();
        getRuleASTStatic();

        ISymbol[] rubiSymbols = {S.Derivative, S.D};
        for (int i = 0; i < rubiSymbols.length; i++) {
          INT_RUBI_FUNCTIONS.add(rubiSymbols[i]);
        }
      } finally {
        engine.setContextPath(path);
      }

      F.ISet(F.$s("§simplifyflag"), S.False);

      F.ISet(F.$s("§$timelimit"),
          F.ZZ(MachineProfile.seconds((long) Config.INTEGRATE_RUBI_RULE_TIMELIMIT_SECONDS)));
      F.ISet(F.$s("§$showsteps"), S.False);
      UtilityFunctionCtors.ReapList.setAttributes(Attribute.HOLDFIRST);
      F.ISet(F.$s("§$trigfunctions"), F.List(S.Sin, S.Cos, S.Tan, S.Cot, S.Sec, S.Csc));
      F.ISet(F.$s("§$hyperbolicfunctions"), F.List(S.Sinh, S.Cosh, S.Tanh, S.Coth, S.Sech, S.Csch));
      F.ISet(F.$s("§$inversetrigfunctions"),
          F.List(S.ArcSin, S.ArcCos, S.ArcTan, S.ArcCot, S.ArcSec, S.ArcCsc));
      F.ISet(F.$s("§$inversehyperbolicfunctions"),
          F.List(S.ArcSinh, S.ArcCosh, S.ArcTanh, S.ArcCoth, S.ArcSech, S.ArcCsch));
      F.ISet(F.$s("§$calculusfunctions"), F.List(S.D, S.Sum, S.Product, S.Integrate,
          F.$rubi("Unintegrable"), F.$rubi("CannotIntegrate"), F.$rubi("Dif"), F.$rubi("Subst")));
      F.ISet(F.$s("§$stopfunctions"), F.List(S.Hold, S.HoldForm, S.Defer, S.Pattern, S.If,
          S.Integrate, UtilityFunctionCtors.Unintegrable, F.$rubi("CannotIntegrate")));
      F.ISet(F.$s("§$heldfunctions"), F.List(S.Hold, S.HoldForm, S.Defer, S.Pattern));

      F.ISet(UtilityFunctionCtors.IntegerPowerQ, //
          F.Function(F.And(F.SameQ(F.Head(F.Slot1), S.Power), F.IntegerQ(F.Part(F.Slot1, F.C2)))));

      F.ISet(UtilityFunctionCtors.FractionalPowerQ, //
          F.Function(F.And(F.SameQ(F.Head(F.Slot1), S.Power),
              F.SameQ(F.Head(F.Part(F.Slot1, F.C2)), S.Rational))));

      POWER_TIMES_FUNCTION_MATCHER = initPowerTimesFunction();
    }

    private static void getRuleASTStatic() {
      // Only sizes[0] is read, as the initial capacity of the equal-rules HashMap; a 0 leaves that
      // map unallocated. It is not a rule count and does not have to grow with a new Rubi release.
      INTEGRATE_RULES_DATA = S.Integrate.createRulesData(new int[] {0});
      UtilityFunctionCtors.getRuleASTRubi45();
      // the rules were appended in the order of the rule files: a rule with plain patterns is
      // tried before an earlier one which only makes some of them optional
      INTEGRATE_RULES_DATA.orderBeforeOptionalVariants();
    }
  }

  public static RulesData INTEGRATE_RULES_DATA;

  /** Constructor for the singleton */
  public static final Integrate CONST = new Integrate();

  public static final Set<ISymbol> INT_RUBI_FUNCTIONS = new HashSet<ISymbol>();

  public static final AtomicBoolean INTEGRATE_RULES_READ = new AtomicBoolean(false);

  public Integrate() {}

  /** Nesting depth of {@link #evaluate}: 1 is the integral the user asked for. */
  private static final ThreadLocal<Integer> EVAL_DEPTH = ThreadLocal.withInitial(() -> 0);

  /**
   * Set while the Rubi rules are matching, so a sub-integral a rule asked for can be told apart
   * from one a native stage asked for. Only the former must refuse a bare {@code RootSum}: the
   * native stages build their own answers out of one. {@code evaluate} consumes it on entry, so it
   * marks only the immediately requested integral and not the whole subtree beneath a rule - a
   * native stage running under a rule still gets its own RootSum answers.
   */
  private static final ThreadLocal<Boolean> IN_RUBI_RULES =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * The integrands which {@link #integrateExponentialTimesTrig} rewrites at the moment, so that an
   * integrand written back into the same form isn't rewritten again.
   */
  private static final ThreadLocal<java.util.Set<IExpr>> EXPONENTIAL_TIMES_TRIG =
      ThreadLocal.withInitial(java.util.HashSet::new);

  /**
   * Integrals already known to answer a Rubi rule with nothing but a {@code RootSum}, so the next
   * rule that asks for the same one is refused immediately. Without this the deferral is ruinous:
   * the native cascade recomputes the whole RootSum for every rule that retries the sub-integral
   * and the answer is thrown away each time - measured at 1864s on a test that takes 18s otherwise.
   * Only the rule-facing decision is cached, never a value, and it is cleared at depth 0.
   */
  private static final ThreadLocal<java.util.Set<IExpr>> DEFERRED_ROOTSUM =
      ThreadLocal.withInitial(java.util.HashSet::new);

  /**
   * The indefinite integrals being evaluated further up this thread's stack. The native stages and
   * the rules rewrite an integrand and re-enter {@code Integrate}, and some rewrites lead back to
   * where they started: {@code Tan(Sqrt(1+x^2))} is written with exponentials, a rule asks for
   * {@code Integrate(Tan(Sqrt(1+x^2)),x)} again, and so on until the recursion limit. The same
   * integral inside its own evaluation can only loop, so it is declined.
   */
  /**
   * The integrals whose remembered answer of the rules still has integrals in it. Such an answer
   * depends on the budget it was computed under - inside a rule the sub-integrals run with what is
   * left of the outer budget - so it is remembered only until the top-level integration ends, and
   * forgotten before {@link #finishPartialAnswer} asks again. Remembering it for good made every
   * later request get the same partial answer back: after
   * <code>Integrate(ArcTan(x+Sqrt(1-x^2)), x)</code>,
   * <code>Integrate(x^2*Sqrt(1-x^2)/(1-x^2+x^4), x)</code> came back with an integral in it. Not
   * remembering it at all is no option: the rules then compute the same partial sub-integrals over
   * and over.
   */
  /**
   * The pairs <code>{integrand, x}</code> {@link LaurentSubstitution} and
   * {@link SquareRootLogIntegration} have no answer for,
   * forgotten when the outermost integral ends.
   */
  private static final ThreadLocal<java.util.Set<IExpr>> SQUARE_ROOT_LOG_DECLINED =
      ThreadLocal.withInitial(java.util.HashSet::new);

  private static final ThreadLocal<java.util.Set<IExpr>> PARTIAL_RUBI_ANSWERS =
      ThreadLocal.withInitial(java.util.HashSet::new);

  private static final ThreadLocal<java.util.Set<IExpr>> IN_PROGRESS =
      ThreadLocal.withInitial(java.util.HashSet::new);

  /**
   * Set while a watchdog for the Rubi rules is running on this thread, see
   * {@link #integrateByRubiRulesWithBudget}.
   */
  private static final ThreadLocal<Boolean> RUBI_BUDGET_ARMED =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  @Override
  public IExpr evaluate(IAST holdallAST, final int argSize, final IExpr[] option,
      final EvalEngine engine, IAST originalAST) {
    final int depth = EVAL_DEPTH.get();
    // Consume the flag: it means "a Rubi rule asked for THIS integral", so it must not stay set for
    // the native stages below, which reach this same method for their own sub-integrals and do
    // legitimately build answers out of a RootSum. Rubi sets it again around its own rule match.
    final boolean calledFromRubiRule = IN_RUBI_RULES.get();
    EVAL_DEPTH.set(depth + 1);
    IN_RUBI_RULES.set(Boolean.FALSE);
    try {
      if (calledFromRubiRule && DEFERRED_ROOTSUM.get().contains(holdallAST)) {
        return F.NIL;
      }
      if (depth == 0 && isContradictory(holdallAST, option[0], engine)) {
        return F.NIL;
      }
      IExpr result = evaluateIntegrate(holdallAST, argSize, option, engine, originalAST);
      if (argSize == 2 && result.isConditionalExpression()) {
        result = forBothSigns((IAST) result, holdallAST, option[0], engine).orElse(result);
      }
      if (result.isPresent() && option.length > 3 && option[3].isFalse()) {
        // GenerateConditions->False
        result = result.replaceAll(
            e -> e.isAST(S.ConditionalExpression, 3) && e.isFreeAST(S.Integrate) ? e.first()
                : F.NIL)
            .orElse(result);
      }
      if (result.isPresent() && !result.isFree(S.$Aborted, true)
          && holdallAST.isFree(S.$Aborted, true)) {
        // a step which ran out of time answered $Aborted: that is no integral, and a definite
        // integral took $Aborted-$Aborted for 0
        return F.NIL;
      }
      if (depth > 0) {
        // A sub-integral a Rubi rule asked for must not come back as a bare RootSum: it is a
        // construct the rules have never seen. Handing one back corrupts the answer - SubstAux's
        // fallback for an unknown head is Map(Function(SubstAux(#1,x,v,flag)),
        // u), which wraps each of RootSum's pure-function arguments in a SECOND function whose #1
        // captures the RootSum's own #1 (the root); the substitution is dropped and the integral
        // silently collapses to 0. Defer instead, exactly as RationalIntegration's
        // RootSumMode.DEFER already does pre-Rubi, and let the native post-Rubi stages answer the
        // outer integral, which they can. Gated on IN_RUBI_RULES, not on depth alone: the native
        // stages reach this same path for their own sub-integrals and legitimately build answers
        // out of a RootSum, so blocking those would lose the very answers this is protecting. A
        // Plus is left alone: there the RootSum is one term of an answer the rules did build.
        if (calledFromRubiRule && result.isPresent() && !result.isPlus()
            && !result.isFree(F.RootSum)) {
          DEFERRED_ROOTSUM.get().add(holdallAST);
          return F.NIL;
        }
        return result;
      }
      if (result.isNIL()) {
        return result;
      }
      // Only for the integral the user asked for, and only once it is complete: the rules split an
      // integral by linearity and hand the same transcendental back with coefficients written over
      // different radical extensions, which Plus cannot add. Collect them and denest the sums.
      IExpr x = holdallAST.arg2().isList() ? holdallAST.arg2().first() : holdallAST.arg2();
      result = RadicalCoefficients.collect(result, x, engine).orElse(result);
      if (argSize == 2 && option.length > 4 && option[4].isPresent() && option[4] != S.None
          && holdallAST.arg2().isVariable() && !result.isAST(S.Integrate)) {
        // GeneratedParameters->C: the constant of integration, also next to 3*Integrate(x^2, x),
        // which is evaluated without the option
        result = F.Plus(result, F.unaryAST1(option[4], F.C1));
      }
      if (containsRubiInternals(result) || hasRubiSymbolOutsideFunctions(result)) {
        // Rubi's own symbols escaped into the answer, which happens when a rule deactivated part
        // of the integrand and the sub-integral it produced stayed unevaluated: the inert trig
        // markers survive as §sin/§cos, and a substitution rule leaves Rubi`subst[Integrate[..]].
        // Neither is an antiderivative the caller can use or feed back in, and both are strictly
        // less useful than the unevaluated integral, so hand that back instead.
        return F.NIL;
      }
      return distributeNumberFactors(result, engine);
    } finally {
      IN_RUBI_RULES.set(calledFromRubiRule);
      if (depth == 0) {
        // don't leave a boxed 0 behind in pooled threads
        EVAL_DEPTH.remove();
        IN_RUBI_RULES.remove();
        DEFERRED_ROOTSUM.remove();
        SQUARE_ROOT_LOG_DECLINED.remove();
        IN_PROGRESS.remove();
        forgetPartialAnswers(engine);
        PARTIAL_RUBI_ANSWERS.remove();
      } else {
        EVAL_DEPTH.set(depth);
      }
    }
  }

  /**
   * Whether the assumptions of the option contradict each other, or are <code>False</code>. An
   * integral under such assumptions stays unevaluated, after a message.
   */
  private static boolean isContradictory(IAST integral, IExpr assumptionOption,
      EvalEngine engine) {
    if (integral.isFree(rule -> rule.isRuleAST() && rule.first() == S.Assumptions, true)) {
      return false;
    }
    if (assumptionOption.isFalse()) {
      // Warning: one or more assumptions evaluated to False.
      Errors.printMessage(S.Integrate, "fas", F.CEmptyList, engine);
      return true;
    }
    return assumptionOption.isAST()
        && (assumptionOption.isAnd() || engine.evalQuiet(assumptionOption).isFalse())
        && Assumptions.getInstance(assumptionOption, S.Integrate, engine) == null;
  }

  /** Integrate every element of a sparse array over the same range. */
  private static SparseArrayExpr integrateElements(SparseArrayExpr array, IAST originalAST,
      IExpr range, EvalEngine engine) {
    return array.map(element -> {
      IASTMutable integral = originalAST.copy();
      integral.set(1, element);
      integral.set(2, range);
      return engine.evaluate(integral);
    });
  }

  /**
   * An integral inside of the integrals over the ranges at the positions
   * <code>2,...,position-1</code>. If it stays unevaluated or has a condition, it is tried once more
   * with these ranges as assumptions about their variables: the inner integral of
   * <code>Integrate(E^(-x*y), {x,1,2}, {y,0,Infinity})</code> converges, because <code>x</code> is
   * positive.
   */
  private static @AllowNIL IExpr integrateInside(IAST integral, IAST ranges, int position,
      EvalEngine engine) {
    final IExpr value = engine.evaluateNIL(integral);
    if (position <= 2 || (value.isPresent()
        && value.isFree(x -> x.isAST(S.Integrate) || x.isConditionalExpression(), true))) {
      return value;
    }
    final IASTAppendable assumptions = F.ast(S.And);
    for (int i = 2; i < position; i++) {
      final IExpr range = engine.evalQuiet(ranges.get(i));
      if (range.isList3() && range.first().isVariable()
          && !integral.arg1().isFree(range.first(), true)) {
        appendRange(range.first(), range.second(), ((IAST) range).arg3(), assumptions, engine);
      }
    }
    if (assumptions.isEmpty()) {
      return value;
    }
    final IExpr inRange = IAssumptions.withExtended(assumptions.oneIdentity(S.True), engine,
        () -> engine.evaluateNIL(integral));
    if (inRange.isNIL() || !inRange.isFreeAST(S.Integrate)) {
      return value;
    }
    if (inRange.isFree(IExpr::isConditionalExpression, true)) {
      return inRange;
    }
    if (inRange.isConditionalExpression()
        && inRange.first().isFree(IExpr::isConditionalExpression, true)) {
      // a condition on the parameters alone holds for the outer integrals too
      final IExpr condition =
          IAssumptions.withExtended(assumptions.oneIdentity(S.True), engine, () -> {
            IExpr c = withoutPositiveFactors(inRange.second(), engine);
            for (int i = position - 1; i >= 2 && c.isPresent(); i--) {
              c = onWholeRange(c, engine.evalQuiet(ranges.get(i)), engine);
            }
            return c;
          });
      if (condition.isPresent()) {
        return F.ConditionalExpression(inRange.first(), condition);
      }
    }
    return value;
  }

  /**
   * A relation <code>c*u>0</code> (or with <code><, >=, <=</code>) with a factor <code>c</code>
   * which is positive under the assumptions in force as <code>u>0</code>. In a conjunction every
   * relation is rewritten.
   */
  private static IExpr withoutPositiveFactors(IExpr condition, EvalEngine engine) {
    if (condition.isAnd()) {
      return engine.evaluate(((IAST) condition).map(c -> withoutPositiveFactors(c, engine)));
    }
    if (!condition.isAST2() || !condition.second().isZero() || !condition.first().isTimes()
        || !(condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual)
            || condition.isAST(S.Less) || condition.isAST(S.LessEqual))) {
      return condition;
    }
    final IAST rest = ((IAST) condition.first())
        .removeIf(factor -> holds(F.Greater(factor, F.C0), engine));
    return rest.argSize() == condition.first().argSize() ? condition
        : engine.evaluate(((IAST) condition).setAtCopy(1, rest.oneIdentity1()));
  }

  /**
   * The condition under which <code>condition</code> holds for every value of the variable of
   * <code>range</code>. A relation which is linear in the variable, such as <code>x+Re(c)>0</code>,
   * holds on the whole range if it holds at that end where it is weakest.
   *
   * @return {@link F#NIL} if the condition depends on the variable in another way
   */
  private static @AllowNIL IExpr onWholeRange(IExpr condition, IExpr range, EvalEngine engine) {
    final IExpr x = range.isList() ? range.first() : range;
    if (condition.isFree(x, true)) {
      return condition;
    }
    if (condition.isAnd()) {
      final IASTAppendable result = F.ast(S.And, condition.argSize());
      for (IExpr part : (IAST) condition) {
        final IExpr c = onWholeRange(part, range, engine);
        if (c.isNIL()) {
          return F.NIL;
        }
        result.append(c);
      }
      return engine.evaluate(result);
    }
    final boolean greater =
        condition.isAST(S.Greater, 3) || condition.isAST(S.GreaterEqual, 3);
    if (!range.isList3() || !x.isVariable()
        || !(greater || condition.isAST(S.Less, 3) || condition.isAST(S.LessEqual, 3))) {
      return F.NIL;
    }
    final IExpr[] linear =
        engine.evaluate(F.Subtract(condition.first(), condition.second())).linear(x);
    if (linear == null || !linear[0].isFree(x, true) || !linear[1].isReal()) {
      return F.NIL;
    }
    final IExpr from = range.second();
    final IExpr to = ((IAST) range).arg3();
    final boolean ascending = holds(F.LessEqual(from, to), engine);
    if (!ascending && !holds(F.GreaterEqual(from, to), engine)) {
      return F.NIL;
    }
    final boolean atLowerEnd = linear[1].isPositive() == greater;
    final IExpr end = atLowerEnd == ascending ? from : to;
    return end.isDirectedInfinity() ? F.NIL : engine.evaluate(F.subst(condition, x, end));
  }

  /** The conjunction of two conditions, without the one which follows from the other. */
  private static IExpr bothConditions(IExpr first, IExpr second, EvalEngine engine) {
    if (follows(second, first, engine)) {
      return first;
    }
    if (follows(first, second, engine)) {
      return second;
    }
    return F.And(first, second);
  }

  /** Whether <code>condition</code> is known to hold if <code>assumption</code> does. */
  private static boolean follows(IExpr condition, IExpr assumption, EvalEngine engine) {
    if (IAssumptions.withExtended(assumption, engine, () -> holds(condition, engine))) {
      return true;
    }
    if (condition.isOr()) {
      // u∉Reals||c holds if c holds for every real u
      final int index = ((IAST) condition)
          .indexOf(c -> c.isAST(S.NotElement, 3) && c.second() == S.Reals && c.first().isVariable());
      if (index > 0) {
        final IExpr u = condition.getAt(index).first();
        final IExpr real = engine.evaluate(F.subst(assumption, F.Re(u), u));
        return follows(((IAST) condition).removeAtCopy(index).oneIdentity(S.False),
            F.And(F.Element(u, S.Reals), real), engine);
      }
    }
    return false;
  }

  /**
   * Append the condition that <code>x</code> lies between <code>a</code> and <code>b</code>, as far
   * as the order of the limits is known.
   */
  private static void appendRange(IExpr x, IExpr a, IExpr b, IASTAppendable assumptions,
      EvalEngine engine) {
    if (a.equals(b)) {
      // no number lies between equal limits, also not between two equal infinities
      return;
    }
    final boolean finite = !a.isDirectedInfinity() && !b.isDirectedInfinity();
    if (a.isInfinity() || b.isNegativeInfinity() || (finite && holds(F.Greater(F.Subtract(a, b), F.C0), engine))) {
      appendRange(x, b, a, assumptions, engine);
      return;
    }
    if (finite && !holds(F.Less(F.Subtract(a, b), F.C0), engine)) {
      // between two positive limits x is positive, in either order of them
      if (holds(F.Greater(a, F.C0), engine) && holds(F.Greater(b, F.C0), engine)) {
        assumptions.append(F.Greater(x, F.C0));
      } else if (holds(F.Less(a, F.C0), engine) && holds(F.Less(b, F.C0), engine)) {
        assumptions.append(F.Less(x, F.C0));
      }
      return;
    }
    if (!a.isNegativeInfinity()) {
      assumptions.append(F.Greater(x, a));
      if (!a.isNumericFunction(true) && holds(F.GreaterEqual(a, F.C0), engine)) {
        assumptions.append(F.Greater(x, F.C0));
      }
    }
    if (!b.isInfinity()) {
      assumptions.append(F.Less(x, b));
      if (!b.isNumericFunction(true) && holds(F.LessEqual(b, F.C0), engine)) {
        assumptions.append(F.Less(x, F.C0));
      }
    }
  }

  /** Whether a relation of two limits holds, for symbolic limits under the assumptions in force. */
  private static boolean holds(IExpr relation, EvalEngine engine) {
    final IExpr value = engine.evalQuiet(relation);
    return value.isTrue() || (!value.isFalse() && engine.getAssumptions() != null
        && engine.evalQuiet(F.Refine(value)).isTrue());
  }

  /** A real number, also a symbolic one like <code>Sqrt(2)</code>, or a real infinity. */
  private static boolean isRealLimit(IExpr limit) {
    return limit.isInfinity() || limit.isNegativeInfinity()
        || (limit.isNumericFunction(true) && limit.isRealResult());
  }

  /**
   * A sum whose terms <code>c*(u+v+...)</code> with a number <code>c</code> cancel against each
   * other once <code>c</code> is distributed: the rules integrate the pieces of a sum separately,
   * and <code>(2*s+L)/3+(-2*s-L)/3</code> came back from the derivative of
   * <code>Log(x)*Sqrt(1+x^3)</code>.
   *
   * @return the distributed sum if it is smaller, <code>result</code> otherwise
   */
  private static IExpr distributeNumberFactors(IExpr result, EvalEngine engine) {
    if (result.isTimes() && result.first().isComplex() && result.isFree(S.Integrate, true)) {
      return distributeComplexFactor((IAST) result, engine);
    }
    if (!result.isPlus() || !result.isFree(S.Integrate, true)) {
      return result;
    }
    boolean distributed = false;
    IASTAppendable sum = F.PlusAlloc(result.argSize() + 8);
    for (IExpr term : (IAST) result) {
      if (term.isTimes() && term.argSize() == 2 && term.first().isNumber()
          && term.second().isPlus()) {
        for (IExpr part : (IAST) term.second()) {
          sum.append(F.Times(term.first(), part));
        }
        distributed = true;
      } else {
        sum.append(term);
      }
    }
    if (!distributed) {
      return result;
    }
    IExpr value = engine.evaluate(sum);
    return value.leafCount() < result.leafCount() ? value : result;
  }

  /**
   * A product <code>c*(u+v+...)*...</code> with a complex number <code>c</code> whose terms are all
   * real once <code>c</code> is distributed: the rules for powers of <code>Csch(x)</code> integrate
   * a power of <code>I*Csch(x)</code> and leave <code>-I*(I*u-I*v)</code> for <code>u-v</code>.
   *
   * @return <code>product</code> if a complex number is left
   */
  private static IExpr distributeComplexFactor(IAST product, EvalEngine engine) {
    final int position = product.indexOf(x -> x.isPlus());
    if (position < 0) {
      return product;
    }
    final IExpr factor = product.arg1();
    final IExpr sum =
        engine.evaluate(((IAST) product.get(position)).map(x -> F.Times(factor, x), 1));
    final IExpr value =
        engine.evaluate(product.setAtCopy(position, sum).setAtCopy(1, F.C1));
    return value.isFree(x -> x.isComplex(), true) ? value : product;
  }

  /**
   * Whether the unevaluated integrand calls an interpolating function, given directly or as the
   * value of a user symbol.
   */
  private static boolean hasInterpolatingFunction(IExpr integrand, EvalEngine engine) {
    return !integrand.isFree(part -> {
      if (!part.isAST()) {
        return false;
      }
      IExpr head = part.head();
      if (head instanceof InterpolatingFunctionExpr
          || head instanceof GridInterpolatingFunctionExpr) {
        return true;
      }
      if (head.isSymbol() && !head.isBuiltInSymbol() && ((ISymbol) head).hasAssignedSymbolValue()) {
        IExpr value = ((ISymbol) head).assignedValue();
        return value instanceof InterpolatingFunctionExpr
            || value instanceof GridInterpolatingFunctionExpr;
      }
      return false;
    }, true);
  }

  /**
   * Does <code>expr</code> still carry a symbol which only exists inside the Rubi rule set?
   *
   * <p>
   * Two kinds leak into a result when a rule rewrote the integrand but the sub-integral it produced
   * stayed unevaluated: the inert trigonometric markers, whose names start with <code>§</code> and
   * which {@code ActivateTrig} would normally turn back into {@code Sin}/{@code Cos}, and the
   * substitution wrapper, which exists under both spellings - <code>Rubi`subst</code>, the internal
   * helper, and <code>Rubi`Subst</code>, the rule-level function. A successful substitution
   * evaluates away; one that survives is wrapping an integral the rules could not finish.
   *
   * <p>
   * Only those two. The rest of the <code>Rubi`</code> context is <em>not</em> a leak: a
   * {@code RootSum} answer legitimately carries {@code Rubi`simphelp},
   * {@code Rubi`normalizesumfactors} and {@code Rubi`substaux} inside its pure-function body, where
   * they still evaluate - rejecting those cost three passing Charlwood tests (4, 47 and 50). Note
   * {@code substaux} is deliberately not matched: the test is equality, not a prefix.
   * {@code Unintegrable} and {@code CannotIntegrate} are in the context too, but they are mapped
   * back to an unevaluated {@code Integrate()} before this runs, so they never reach here.
   */
  /**
   * Whether a result of the rules is an antiderivative with nothing left to integrate. One which is
   * not is remembered only until the top-level integration ends, see {@link #PARTIAL_RUBI_ANSWERS}.
   */
  private static boolean isCompleteAntiderivative(IExpr result) {
    return result.isFree(part -> part.isAST(S.Integrate)
        || part.isAST(UtilityFunctionCtors.Unintegrable) || part.isAST(F.$rubi("CannotIntegrate")),
        true) && !containsRubiInternals(result);
  }

  /**
   * Finish an answer of the rules which still has integrals in it, at the top level only: each
   * leftover <code>Integrate(g, x)</code> is asked for again through the whole cascade, with a
   * budget of its own, and the answer is kept only if every leftover was integrated and the
   * assembled antiderivative differentiates back to the integrand.
   *
   * <p>
   * The rules integrate by parts and hand the pieces back to <code>Integrate</code> with what is
   * left of their own budget. <code>Integrate(ArcTan(x+Sqrt(1-x^2)), x)</code> left
   * <code>Integrate(x/(1+x*Sqrt(1-x^2)), x)</code> and
   * <code>Integrate(x^2/(x-x^3+Sqrt(1-x^2)), x)</code>, which the surd stage integrates on their
   * own in a few seconds. The partial answers remembered on the way are forgotten first, or the
   * second attempt would get them back.
   *
   * @return the finished antiderivative, or {@link F#NIL}
   */
  private static IExpr finishPartialAnswer(IExpr partial, IAST fx, IExpr x, EvalEngine engine) {
    if (EVAL_DEPTH.get() != 1 || !x.isSymbol()) {
      return F.NIL;
    }
    java.util.Set<IExpr> leftovers = new java.util.LinkedHashSet<>();
    collectLeftovers(partial, x, leftovers);
    if (leftovers.isEmpty() || leftovers.contains(fx)) {
      return F.NIL;
    }
    forgetPartialAnswers(engine);
    IASTAppendable rules = F.ListAlloc(leftovers.size());
    for (IExpr g : leftovers) {
      long budget = rubiBudgetMillis(engine);
      IExpr integrated = IntegrateTimeBudget.runWithin(() -> engine.evaluate(F.Integrate(g, x)),
          budget > 0 ? budget : 0);
      if (integrated.isNIL() || !integrated.isFree(S.Integrate, true)
          || !isFiniteAntiderivative(integrated) || containsRubiInternals(integrated)) {
        return F.NIL;
      }
      rules.append(F.Rule(F.Integrate(g, x), integrated));
    }
    IExpr finished = engine.evaluate(F.subst(partial, rules));
    if (!finished.isFree(S.Integrate, true) || AntiderivativeCheck.differentiatesBack(finished, fx,
        x, 2, engine) != AntiderivativeCheck.Verdict.AGREES) {
      return F.NIL;
    }
    return finished;
  }

  private static void collectLeftovers(IExpr expr, IExpr x, java.util.Set<IExpr> leftovers) {
    if (expr.isAST(S.Integrate, 3) && expr.second().equals(x)) {
      leftovers.add(expr.first());
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectLeftovers(arg, x, leftovers);
      }
    }
  }

  /** Forget the partial answers of the rules remembered during this top-level integration. */
  private static void forgetPartialAnswers(EvalEngine engine) {
    java.util.Set<IExpr> partial = PARTIAL_RUBI_ANSWERS.get();
    if (engine.rubiASTCache != null) {
      for (IExpr ast : partial) {
        engine.rubiASTCache.invalidate(ast);
      }
    }
    partial.clear();
  }

  private static boolean containsRubiInternals(IExpr expr) {
    return !expr.isFree(part -> {
      if (!part.isSymbol()) {
        return false;
      }
      ISymbol symbol = (ISymbol) part;
      // the inert markers are plain symbols, not Rubi context ones, so the prefix is the only test
      return symbol.getSymbolName().startsWith("§") || (symbol.getContext() == Context.RUBI
          && symbol.getSymbolName().equalsIgnoreCase("subst"));
    }, true) || hasHeldRubiFunctions(expr);
  }

  /**
   * Whether a symbol of the <code>Rubi`</code> context appears outside the body of a pure function:
   * an unevaluated utility function, like the <code>If(...,Rubi`ExpandToSum(...),...)</code> a
   * normalization leaves in the parameter lists of <code>HypergeometricPFQ</code>, where a
   * comparison of a list with a number has no truth value.
   */
  private static boolean hasRubiSymbolOutsideFunctions(IExpr expr) {
    if (expr.isSymbol()) {
      return ((ISymbol) expr).getContext() == Context.RUBI;
    }
    if (!expr.isAST() || expr.isFunction()) {
      return false;
    }
    final IAST ast = (IAST) expr;
    for (int i = 0; i < ast.size(); i++) {
      if (hasRubiSymbolOutsideFunctions(ast.get(i))) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether a pure function in <code>expr</code>, as the second argument of a <code>RootSum</code>,
   * still calls Rubi's functions: they run only when the function is applied to the roots, with
   * the variable of integration as an argument, so the result is no function of the variable:
   * <code>Rubi`SubstAux(#1,x,Cos(x),False)&amp;</code> at <code>x == 1/3</code> substitutes
   * <code>Cos(1/3)</code> for <code>1/3</code>.
   */
  private static boolean hasHeldRubiFunctions(IExpr expr) {
    return expr.has(part -> part.isFunction() && hasRubiSymbol(part), true);
  }

  private static boolean hasRubiSymbol(IExpr expr) {
    return expr.has(y -> y.isSymbol() && ((ISymbol) y).getContext() == Context.RUBI, true);
  }

  /**
   * The pure functions <code>body&amp;</code> with calls of Rubi's functions in their bodies, which
   * a substitution mapped into the function of a <code>RootSum</code>, evaluated for a symbol in
   * place of <code>#1</code>.
   *
   * @return {@link F#NIL} if there is no such function
   */
  private static IExpr evaluateHeldRubiFunctions(IExpr expr, EvalEngine engine) {
    if (!hasHeldRubiFunctions(expr)) {
      return F.NIL;
    }
    return F.subst(expr, part -> {
      if (part.isFunction() && part.argSize() == 1 && hasRubiSymbol(part)) {
        ISymbol root = F.Dummy("root");
        IExpr value = engine.evalQuiet(ownSlotReplaced(part.first(), root));
        if (!hasRubiSymbol(value) && value.isFree(S.Slot, true)) {
          return F.Function(F.subst(value, root, F.Slot1));
        }
      }
      return F.NIL;
    });
  }

  /** <code>body</code> with <code>#1</code> replaced, but not in the pure functions inside. */
  private static IExpr ownSlotReplaced(IExpr body, IExpr replacement) {
    if (body.equals(F.Slot1)) {
      return replacement;
    }
    if (!body.isAST() || body.isFunction()) {
      return body;
    }
    IAST ast = (IAST) body;
    IASTMutable result = ast.copy();
    boolean changed = false;
    for (int i = 0; i < ast.size(); i++) {
      IExpr arg = ownSlotReplaced(ast.get(i), replacement);
      if (arg != ast.get(i)) {
        result.set(i, arg);
        changed = true;
      }
    }
    return changed ? result : body;
  }

  private static IExpr integrationVariable(IExpr range) {
    return range.isList() && range.argSize() > 0 ? range.first() : range;
  }

  /**
   * The integral of an integrand with inexact numbers: the exact integral of the integrand with
   * rational numbers in their place, with inexact numbers of the same precision.
   *
   * @param exactIntegrand the rationalized integrand
   * @return {@link F#NIL} if the integral can't be evaluated
   */
  private static @AllowNIL IExpr integrateInexact(IAST integral, IExpr exactIntegrand,
      EvalEngine engine) {
    if (integral.arg1().isList()) {
      // each component keeps its own kind of numbers
      return ((IAST) integral.arg1()).map(x -> engine.evaluate(integral.setAtCopy(1, x)));
    }
    if (integral.arg1().isPlus() && integral.forAll(x -> !x.isList(), 2)) {
      final IExpr sum = integrateExactSummands(integral, engine);
      if (sum.isPresent()) {
        return sum;
      }
    }
    final IExpr exact = engine.evaluate(integral.setAtCopy(1, exactIntegrand));
    if (!exact.isPresent() || exact.isAST(S.Integrate)
        || (integral.arg2().isList() && !exact.isFreeAST(S.Integrate))) {
      return F.NIL;
    }
    final long[] precision = new long[] {Long.MAX_VALUE};
    integral.arg1().isFree(x -> {
      if (x.isInexactNumber()) {
        precision[0] = Math.min(precision[0], precision(x));
      }
      return false;
    }, true);

    final Map<IExpr, IExpr> given = new HashMap<IExpr, IExpr>();
    collectGiven(engine.evalQuiet(integral.arg1()), given, engine);
    for (int i = 2; i < integral.size(); i++) {
      // the limits of the integral
      collectGiven(integral.get(i), given, engine);
    }
    final IExpr result = engine.evaluate(inexact(exact, given,
        Math.max(precision[0], ParserConfig.MACHINE_PRECISION), engine));
    if (result.isTimes() && result.argSize() == 2 && result.first().isInexactNumber()
        && result.second().isPlus()) {
      // 0.5*(-5.0*u+5.0*v) is -2.5*u+2.5*v
      return ((IAST) result.second()).map(x -> F.Times(result.first(), x));
    }
    return result;
  }

  /**
   * The integrand between real limits, where the variable is real: <code>Re(x)</code> is
   * <code>x</code>, <code>Im(x)</code> is <code>0</code>, <code>Conjugate(x)</code> is
   * <code>x</code> and <code>Re(c*x)</code> is <code>x*Re(c)</code>.
   *
   * @return {@link F#NIL} if the limits aren't real or the integrand has no such function
   */
  private static @AllowNIL IExpr onRealInterval(IExpr integrand, IAST range, EvalEngine engine) {
    final IExpr x = range.arg1();
    if (!isRealOrInfinite(range.arg2()) || !isRealOrInfinite(range.arg3())
        || !integrand.has(e -> isPartOfComplex(e, x), false)) {
      return F.NIL;
    }
    IExpr real = engine.evaluate(F.subst(integrand,
        e -> isPartOfComplex(e, x) && !e.isAST(S.Arg, 2) && !e.isAbs()
            ? partOfPolynomial(e.head(), e.first(), x)
            : F.NIL));
    if (hasPartOfComplexNumber(real, x)
        && new VariablesSet(real).getVarList().equals(F.list(x))) {
      final IExpr expanded = engine.evalQuiet(F.ComplexExpand(real));
      if (!hasPartOfComplexNumber(expanded, x)) {
        real = expanded;
      }
    }
    return real.equals(integrand) ? F.NIL : real;
  }

  /**
   * <code>head(p)</code> for the head {@link S#Re}, {@link S#Im} or {@link S#Conjugate} and a sum of
   * terms <code>c*x^n</code> of a real <code>x</code>.
   *
   * @return {@link F#NIL} for another <code>p</code>
   */
  private static @AllowNIL IExpr partOfPolynomial(IExpr head, IExpr p, IExpr x) {
    final IASTAppendable result = F.PlusAlloc(p.isPlus() ? p.argSize() : 1);
    for (IExpr term : p.isPlus() ? (IAST) p : F.unaryAST1(S.Plus, p)) {
      final IAST[] factors = (term.isTimes() ? (IAST) term : F.unaryAST1(S.Times, term)).filter(
          factor -> factor.equals(x) || factor.isPowerInteger() && factor.base().equals(x));
      final IExpr coefficient = factors[1].oneIdentity1();
      if (!coefficient.isFree(x)) {
        return F.NIL;
      }
      result.append(F.Times(factors[0].oneIdentity1(), F.unaryAST1(head, coefficient)));
    }
    return result;
  }

  private static boolean hasPartOfComplexNumber(IExpr expr, IExpr x) {
    return expr.has(e -> isPartOfComplex(e, x) && !e.isFree(z -> z.isComplex(), false), false);
  }

  private static boolean isRealOrInfinite(IExpr limit) {
    return limit.isRealResult() || limit.isInfinity() || limit.isNegativeInfinity();
  }

  private static boolean isPartOfComplex(IExpr e, IExpr x) {
    return (e.isAST(S.Re, 2) || e.isAST(S.Im, 2) || e.isAST(S.Conjugate, 2) || e.isAST(S.Arg, 2)
        || e.isAbs()) && !e.isFree(x);
  }

  /**
   * The indefinite integral of a sum with exact and inexact summands: the exact ones have an exact
   * integral, <code>x+0.1*Cos(y)</code> gives <code>x^2/2+0.1*x*Cos(y)</code>.
   *
   * @return {@link F#NIL} if all summands are inexact, or if one of the two parts can't be
   *         integrated on its own
   */
  private static @AllowNIL IExpr integrateExactSummands(IAST integral, EvalEngine engine) {
    final IAST sum = (IAST) integral.arg1();
    final IASTAppendable exact = F.PlusAlloc(sum.argSize());
    final IASTAppendable inexact = F.PlusAlloc(sum.argSize());
    for (IExpr summand : sum) {
      (summand.isFree(IExpr::isInexactNumber, true) ? exact : inexact).append(summand);
    }
    if (exact.argSize() == 0 || inexact.argSize() == 0) {
      return F.NIL;
    }
    final IExpr exactIntegral = engine.evaluate(integral.setAtCopy(1, exact.oneIdentity0()));
    if (!exactIntegral.isFreeAST(S.Integrate)) {
      return F.NIL;
    }
    final IExpr inexactIntegral = engine.evaluate(integral.setAtCopy(1, inexact.oneIdentity0()));
    return inexactIntegral.isFreeAST(S.Integrate) ? F.Plus(exactIntegral, inexactIntegral) : F.NIL;
  }

  /** The precision of an inexact number. */
  private static long precision(IExpr x) {
    return x instanceof INum ? ((INum) x).precision()
        : x instanceof IComplexNum ? ((IComplexNum) x).precision()
            : ParserConfig.MACHINE_PRECISION;
  }

  /**
   * The exact integral <code>x</code> with inexact coefficients. The functions of the integrand,
   * like <code>c(1)</code> or <code>Sin(Pi*x)</code>, and their arguments stay as they were given,
   * and so do integer arguments like the <code>0</code> in <code>BesselJ(0,x)</code> and
   * unevaluated integrals.
   *
   * @param given the parts of the integrand which {@link #collectGiven} found
   * @param precision the precision of the inexact numbers
   */
  private static IExpr inexact(IExpr x, Map<IExpr, IExpr> given, long precision,
      EvalEngine engine) {
    if (x.isNumericFunction(true)) {
      return inexactValue(x, precision, engine);
    }
    final IExpr part = given.get(x);
    if (part != null && !x.isPlus() && !x.isTimes()) {
      return part;
    }
    if (!x.isAST() || x.isAST(S.Integrate) || x.isFunction()) {
      return x;
    }
    final IAST ast = (IAST) x;
    if (x.isAST(S.RootSum)) {
      return precision > ParserConfig.MACHINE_PRECISION ? F.N(x, F.ZZ(precision)) : F.N(x);
    }
    if (x.isPlus()) {
      // the sum of all the numeric terms, which can cancel each other
      final IAST numbers = ast.select(term -> term.isNumericFunction(true));
      final IASTAppendable sum = F.PlusAlloc(ast.argSize());
      if (numbers.argSize() > 0) {
        sum.append(inexactValue(numbers.oneIdentity0(), precision, engine));
      }
      for (IExpr term : ast) {
        if (!term.isNumericFunction(true)) {
          sum.append(inexact(term, given, precision, engine));
        }
      }
      return sum;
    }
    if (x.isTimes()) {
      return ast.map(factor -> inexact(factor, given, precision, engine), 1);
    }
    if (x.isPower()) {
      final IExpr exponent = x.exponent();
      return F.Power(x.base().equals(S.E) ? S.E : inexact(x.base(), given, precision, engine),
          exponent.isRational() ? exponent
              : inexactArgument(exponent, given, precision, engine));
    }
    if (x.isAST(S.ConditionalExpression, 3)) {
      return F.ConditionalExpression(inexact(x.first(), given, precision, engine),
          inexactArgument(x.second(), given, precision, engine));
    }
    if (x.isAST(S.Piecewise) && x.first().isListOfLists()) {
      final IASTMutable piecewise = ast.copy();
      piecewise.set(1, ((IAST) x.first()).map(piece -> piece.isList2()
          ? F.List(inexact(piece.first(), given, precision, engine),
              inexactArgument(piece.second(), given, precision, engine))
          : piece, 1));
      if (ast.argSize() > 1) {
        piecewise.set(2, inexact(ast.arg2(), given, precision, engine));
      }
      return piecewise;
    }
    return ast.map(arg -> inexactArgument(arg, given, precision, engine), 1);
  }

  /** The argument of a function in {@link #inexact}: integers and given numbers stay exact. */
  private static IExpr inexactArgument(IExpr x, Map<IExpr, IExpr> given, long precision,
      EvalEngine engine) {
    if (x.isInteger()) {
      return x;
    }
    final IExpr argument = given.get(x);
    if (argument != null) {
      return argument;
    }
    return x.isList() ? ((IAST) x).map(arg -> inexactArgument(arg, given, precision, engine), 1)
        : inexact(x, given, precision, engine);
  }

  /**
   * The value of a numeric expression. The terms of an exact sum like <code>a+b*E</code> can be
   * much greater than the sum, so that it is calculated with more digits than a machine number has.
   */
  private static IExpr inexactValue(IExpr x, long precision, EvalEngine engine) {
    if (precision > ParserConfig.MACHINE_PRECISION) {
      return engine.evalN(x, precision);
    }
    if (!x.isFree(S.Plus, true) && x.isFree(IExpr::isInexactNumber, true)) {
      final int significantFigures = engine.getSignificantFigures();
      final IExpr value = engine.evalN(x, CANCELLATION_DIGITS);
      // the digits of this step are not the digits of the output
      engine.setSignificantFigures(significantFigures);
      if (value instanceof ApfloatNum) {
        final double number = ((ApfloatNum) value).doubleValue();
        if (Double.isFinite(number) && (number != 0.0 || value.isZero())) {
          return F.num(number);
        }
      } else if (value instanceof ApcomplexNum) {
        final Complex number = ((ApcomplexNum) value).evalfc();
        if (number.isFinite()) {
          return F.complexNum(number);
        }
      }
    }
    return engine.evalN(x);
  }

  /** The digits for an exact sum whose value is rounded to a machine number. */
  private static final long CANCELLATION_DIGITS = 30;

  /**
   * Collect the functions of an integrand which depend on a symbol, and their exact arguments and
   * the exact exponents. A function with an inexact number is found by its form with rational
   * numbers, which is the one in the exact integral.
   */
  private static void collectGiven(IExpr x, Map<IExpr, IExpr> given, EvalEngine engine) {
    if (!x.isAST()) {
      return;
    }
    final IAST ast = (IAST) x;
    final boolean exact = x.isFree(IExpr::isInexactNumber, true);
    if (x.isPower()) {
      if (!x.exponent().isNumericFunction(true)
          && x.exponent().isFree(IExpr::isInexactNumber, true)) {
        given.put(x.exponent(), x.exponent());
      }
      if (exact && !x.exponent().isNumericFunction(true)) {
        given.put(x, x);
      }
    } else if (!x.isPlus() && !x.isTimes() && !x.isList() && !x.isNumericFunction(true)) {
      if (exact) {
        given.put(x, x);
      } else {
        final IExpr rational = AbstractFractionSym.rationalize(x, false);
        if (rational.isPresent()) {
          given.put(engine.evalQuiet(rational), x);
        }
      }
      for (IExpr arg : ast) {
        if (!arg.isSymbol() && arg.isFree(IExpr::isInexactNumber, true)) {
          given.put(arg, arg);
        }
      }
    }
    for (IExpr arg : ast) {
      collectGiven(arg, given, engine);
    }
  }

  /**
   * Whether something is assumed about the variable of the <code>range {x, a, b}</code> which
   * doesn't follow from the range. Such an assumption is about another <code>x</code>, outside of
   * the integral: <code>Assuming(x&gt;0, Integrate(Abs(x), {x,-1,1}))</code> is <code>1</code>.
   */
  private static boolean isAssumedOutside(IAST range, IExpr assumptions,
      IAssumptions engineAssumptions, EvalEngine engine) {
    final IExpr x = range.arg1();
    if (!x.isVariable()) {
      return false;
    }
    if (EVAL_DEPTH.get() == 1 && engineAssumptions != null && !engineAssumptions.isFree(x)) {
      return true;
    }
    if (!assumptions.isAST() || assumptions.isFree(x)) {
      return false;
    }
    final IExpr refine = F.ternaryAST3(S.Refine, assumptions,
        F.And(F.Less(range.arg2(), x), F.Less(x, range.arg3())), F.Rule(S.Assumptions, S.True));
    final IExpr inRange =
        IAssumptions.with((IAssumptions) null, engine, () -> engine.evalQuiet(refine));
    return !inRange.isFree(x);
  }

  /**
   * An integral with the condition <code>a&gt;0</code> about a real parameter <code>a</code>, which
   * is assumed to be nonzero but may be negative. If the integrand is an even or odd function of
   * <code>a</code>, the value for <code>Abs(a)</code> gives the integral for both signs:
   * <code>1/(x^2+a^2)</code> over the real numbers is <code>Pi/Abs(a)</code>.
   *
   * @return {@link F#NIL} if there is no such parameter
   */
  private static @AllowNIL IExpr forBothSigns(IAST conditional, IAST integral,
      IExpr assumptionOption, EvalEngine engine) {
    final IExpr assumptions = OptionArgs.assumptionsInForce(assumptionOption);
    if (!assumptions.isAST() || !integral.arg2().isList3()) {
      return F.NIL;
    }
    final IExpr condition = conditional.arg2();
    return IAssumptions.withExtended(assumptions, engine, () -> {
      for (IExpr a : new VariablesSet(condition).getVarList()) {
        if (!a.isSymbol() || !integral.arg2().isFree(a) || !a.isRealResult()
            || !engine.evalQuiet(F.Refine(F.Unequal(a, F.C0), assumptions)).isTrue()) {
          continue;
        }
        final IExpr abs = F.Abs(a);
        if (!engine.evalQuiet(F.Refine(F.subst(condition, a, abs), assumptions)).isTrue()) {
          continue;
        }
        final IExpr f = engine.evaluate(integral.arg1());
        final IExpr mirrored = engine.evaluate(F.subst(f, a, F.Negate(a)));
        final IExpr value = F.subst(conditional.arg1(), a, abs);
        if (engine.evalQuiet(F.Together(F.Subtract(f, mirrored))).isZero()) {
          return engine.evaluate(value);
        }
        if (engine.evalQuiet(F.Together(F.Plus(f, mirrored))).isZero()) {
          return engine.evaluate(F.Times(F.Sign(a), value));
        }
      }
      return F.NIL;
    });
  }

  /** The integral over the <code>range {x, a, b}</code> with a new symbol for <code>x</code>. */
  private static @AllowNIL IExpr withNewVariable(IAST originalAST, IAST range,
      EvalEngine engine) {
    final IExpr x = range.arg1();
    final IExpr integrand = IAssumptions.with((IAssumptions) null, engine,
        () -> engine.evaluate(originalAST.arg1()));
    final ISymbol dummy = F.Dummy("t");
    final IASTMutable integral = originalAST.copy();
    integral.set(1, F.subst(integrand, x, dummy));
    integral.set(2, range.setAtCopy(1, dummy));
    final IExpr value = engine.evaluate(integral);
    return value.isFree(dummy) ? value : F.NIL;
  }

  /**
   * The definite integral of a function with dependent logarithms for positive values of a limit
   * with a parameter: <code>1/(x*Log(x)*Log(x^2))</code> from <code>2</code> to <code>b</code> for
   * <code>b&gt;0</code>.
   */
  private static @AllowNIL IExpr withPositiveLimits(IAST integral, IExpr integrand, IAST range,
      EvalEngine engine) {
    final IASTAppendable conditions = F.ast(S.And);
    PrimitiveTowerIntegration.withDependentLogs(integrand, range.arg1(), range.arg2(),
        range.arg3(), conditions, engine);
    if (conditions.isEmpty()) {
      return F.NIL;
    }
    final IExpr condition = conditions.oneIdentity0();
    final IExpr value = IAssumptions.withExtended(condition, engine,
        () -> engine.evaluate(integral.setAtCopy(1, integrand).setAtCopy(2, range)));
    if (!value.isFreeAST(S.Integrate)) {
      return F.NIL;
    }
    if (value.isConditionalExpression()) {
      // b>0 follows from b>1
      final IExpr open = IAssumptions.withExtended(value.second(), engine,
          () -> conditions.select(c -> !engine.evalQuiet(F.Refine(c)).isTrue()));
      return F.ConditionalExpression(value.first(), F.And(open, value.second()));
    }
    return F.ConditionalExpression(value, condition);
  }

  /**
   * The integral of a function with several logarithms over a range of negative numbers by
   * <code>x == -u</code>: with <code>Log(-u) == Log(u)+I*Pi</code> for <code>u&gt;0</code> the
   * function <code>1/(x*Log(x)*Log(x^4))</code> has one logarithm <code>Log(u)</code>.
   */
  private static @AllowNIL IExpr overNegativeRange(IAST integral, IExpr integrand, IAST range,
      EvalEngine engine) {
    final IExpr lower = range.arg2();
    final IExpr upper = range.arg3();
    if (!lower.isNumericFunction(true) || !upper.isNumericFunction(true)
        || !engine.evalTrue(F.And(F.LessEqual(lower, F.C0), F.LessEqual(upper, F.C0)))) {
      return F.NIL;
    }
    final ISymbol u = F.Dummy("u");
    final IExpr from = engine.evaluate(F.Negate(lower));
    final IExpr to = engine.evaluate(F.Negate(upper));
    final IExpr reflected =
        engine.evaluate(F.Negate(F.subst(integrand, range.arg1(), F.Negate(u))));
    final IExpr positive =
        PrimitiveTowerIntegration.withPositiveArguments(reflected, u, from, to, engine);
    if (positive == reflected) {
      return F.NIL;
    }
    final IExpr value = engine.evalQuiet(
        integral.setAtCopy(1, positive).setAtCopy(2, F.List(u, from, to)));
    return value.isFreeAST(S.Integrate) && value.isFree(u) ? value : F.NIL;
  }

  private IExpr evaluateIntegrate(IAST holdallAST, final int argSize, final IExpr[] option,
      final EvalEngine engine, IAST originalAST) {
    if (Config.JAS_NO_THREADS) {
      // Android changed: call static initializer in evaluate() method.
      new IntegrateInitializer().run();
    } else {
      // see #setUp() method
    }
    try {
      // wait for initializer run is completed, no matter how many threads call evaluate() method
      await();
    } catch (InterruptedException ignored) {
    }

    final IAssumptions oldAssumptions = engine.getAssumptions();
    final boolean oldNumericMode = engine.isNumericMode();
    IAST inProgressKey = null;
    try {
      IExpr assumptionOption = option[0];
      // The option adds to the assumptions which are in force: the ones of an enclosing Assuming()
      // or of $Assumptions, and the ones of the engine.
      IExpr assumptionExpr = OptionArgs.assumptionsInForce(assumptionOption);
      engine.setAssumptions(IAssumptions.extend(oldAssumptions, assumptionExpr));
      final String forcedMethod = parseIntegrateMethod(option);

      boolean evaled = false;
      IExpr result;
      if (argSize < 2) {
        return F.NIL;
      }
      if (engine.isNumericMode()) {
        IExpr arg2 = engine.evaluate(holdallAST.arg2());
        if (arg2.isList3()) {
          IAST xList = (IAST) arg2;
          if (argSize == 2 && engine.isArbitraryMode()
              && N.isDefiniteSum(holdallAST.setAtCopy(2, xList))) {
            // N(Integrate(f(x), {x, a, b}), 30): a machine number has no such digits. N() calls
            // NIntegrate() once with the working precision for the integral which stays here
            return F.NIL;
          }
          IASTAppendable copy = holdallAST.apply(S.NIntegrate);
          copy.set(2, xList);
          IExpr temp = engine.evaluate(copy);
          if (temp.isFreeAST(S.NIntegrate)) {
            return temp;
          }
          if (temp.isAST(S.NIntegrate)
              && !(xList.arg2().isNumericFunction(true) && xList.arg3().isNumericFunction(true))) {
            // a limit which isn't a number (NIntegrate reported it): the numeric integral stays,
            // it evaluates once the limits are numbers
            return temp;
          }
          // NIntegrate left the integral unevaluated (and already reported why); the limits
          // themselves are a valid {x,a,b} list here, so an "ilim" message would be misleading.
          return F.NIL;
        }
        return F.NIL;
      }
      engine.setNumericMode(false);

      if (argSize == 2) {
        // The limits are evaluated before the integrand is looked at: an integral which stays
        // unevaluated shows them evaluated, as Integrate(g(k), {k, 0*a+y, b}) its limit y, and
        // equal limits are seen as equal.
        IExpr limits = engine.evaluateNIL(holdallAST.arg2());
        if (limits.isList3()) {
          // not evaluated here, where the assumptions of the option are in force
          return holdallAST.setAtCopy(2, limits);
        }
        if (holdallAST.arg2().isList3()
            && isAssumedOutside((IAST) holdallAST.arg2(), assumptionExpr, oldAssumptions, engine)) {
          return withNewVariable(originalAST, (IAST) holdallAST.arg2(), engine);
        }
      }

      final IExpr arg1Holdall = holdallAST.arg1();
      if (argSize == 2 && hasInterpolatingFunction(arg1Holdall, engine)) {
        // an interpolating function stands for numeric data, its definite integral is numeric
        IExpr arg2 = engine.evaluate(holdallAST.arg2());
        if (arg2.isList3() && arg2.second().isNumericFunction(true)
            && arg2.getAt(3).isNumericFunction(true)) {
          if (!arg2.isInexactNumber() && arg2.isFree(IExpr::isInexactNumber, true)) {
            // the interpolation of exact data is a piecewise polynomial with exact coefficients,
            // whose integral between exact limits is exact
            IExpr integrand = engine.evalQuiet(arg1Holdall);
            if (!hasInterpolatingFunction(integrand, engine)
                && integrand.isFree(e -> e instanceof InterpolatingFunctionExpr
                    || e instanceof GridInterpolatingFunctionExpr || e.isInexactNumber(), true)) {
              IExpr exact = engine.evalQuiet(F.Integrate(integrand, arg2));
              if (exact.isFreeAST(S.Integrate)) {
                return exact;
              }
            }
          }
          IExpr temp = engine.evaluate(F.NIntegrate(arg1Holdall, arg2));
          if (temp.isFreeAST(S.NIntegrate)) {
            return temp;
          }
        }
      }
      if (argSize == 2 && (arg1Holdall.isFree(IExpr::isInexactNumber, true)
          || !arg1Holdall.isFreeAST(S.SparseArray))) {
        // The integrand is evaluated before the methods are tried, as the limits above: an
        // integral which stays unevaluated shows its evaluated integrand, and the methods run once,
        // on the evaluated integral. An inexact integrand is rationalized first, below.
        final IExpr integrand = engine.evaluateNIL(arg1Holdall);
        if (integrand.isPresent()) {
          return holdallAST.setAtCopy(1, integrand);
        }
      }
      if (argSize == 2 && arg1Holdall.isSparseArray()) {
        // each element is rationalized on its own, and gives an inexact integral
        final IExpr range = engine.evaluate(holdallAST.arg2());
        if (range.isVariable() || range.isList3()) {
          return integrateElements((SparseArrayExpr) arg1Holdall, originalAST, range, engine);
        }
      }
      final IExpr a1 = AbstractFractionSym.rationalize(arg1Holdall, false).orElse(arg1Holdall);
      if (a1 != arg1Holdall && a1.isFree(IExpr::isInexactNumber, true)
          && !NIntegrate.isIndexedVariable(integrationVariable(holdallAST.arg2()))) {
        return integrateInexact(holdallAST, a1, engine);
      }
      IExpr arg1 = engine.evaluateNIL(a1);
      if (arg1.isPresent()) {
        evaled = true;
      } else {
        arg1 = a1;
      }
      if (arg1.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (argSize > 2) {
        // reduce arguments by folding Integrate[fxy, x, y] to
        // Integrate[Integrate[fxy, y], x] ...
        // The options hold for each of the integrals; the assumptions are in force already.
        final IAST options = holdallAST.removeFromStart(argSize + 1)
            .removeIf(rule -> rule.isRuleAST() && rule.first() == S.Assumptions);
        final IAST ranges = holdallAST.copyUntil(argSize + 1);
        final IExpr overCondition =
            IntegrateRegions.integrateBoole(arg1, ranges, options, engine);
        if (overCondition.isPresent()) {
          return overCondition;
        }
        final int[] position = {argSize};
        return ranges.foldRight((x, y) -> {
          IASTAppendable integral = F.ast(S.Integrate, options.argSize() + 2);
          integral.append(x);
          integral.append(y);
          integral.appendArgs(options);
          return integrateInside(integral, ranges, position[0]--, engine);
        }, arg1, 2);
      }

      if (arg1.isAST(S.ConditionalExpression, 3)) {
        // a condition free of the variable holds for the integral
        IExpr range = holdallAST.arg2();
        IExpr x = range.isList() && range.argSize() > 0 ? range.first() : range;
        IExpr condition = arg1.second();
        if (x.isSymbol() && condition.isFree(x)) {
          IExpr value = engine.evaluate(holdallAST.setAtCopy(1, arg1.first()));
          if (!value.isFreeAST(S.Integrate)) {
            return F.NIL;
          }
          if (value.isAST(S.ConditionalExpression, 3)) {
            return F.ConditionalExpression(value.first(),
                bothConditions(condition, value.second(), engine));
          }
          return F.ConditionalExpression(value, condition);
        }
      }
      holdallAST = holdallAST.copyUntil(argSize + 1);
      IExpr arg2 = engine.evaluateNIL(holdallAST.arg2());
      if (arg2.isPresent()) {
        evaled = true;
      } else {
        arg2 = holdallAST.arg2();
      }
      IExpr indexed = arg2.isList() && arg2.argSize() > 0 ? arg2.first() : arg2;
      if (NIntegrate.isIndexedVariable(indexed)) {
        // an indexed variable such as K(1) is integrated as a new symbol, in the integrand as
        // given: the rationalized one has K(1) in place of K(1.0). An integrand which evaluates
        // further is evaluated first, then integrated once in the next evaluation step.
        IExpr given = engine.evaluateNIL(arg1Holdall);
        if (given.isPresent() || arg2 != holdallAST.arg2()) {
          IASTMutable evaluated = originalAST.copy();
          evaluated.set(1, given.orElse(arg1Holdall));
          evaluated.set(2, arg2);
          return evaluated;
        }
        ISymbol dummy = F.Dummy("t");
        IASTMutable inSymbol = originalAST.copy();
        inSymbol.set(1, F.subst(arg1Holdall, indexed, dummy));
        inSymbol.set(2, F.subst(arg2, indexed, dummy));
        IExpr symbolic = engine.evaluate(inSymbol);
        return symbolic.isFreeAST(S.Integrate) ? F.subst(symbolic, dummy, indexed) : F.NIL;
      }
      if (indexed.isSymbol()
          && arg1.has(s -> s.isAST(S.Sinc, 2) && !s.first().isFree(indexed), true)) {
        // Sinc(u) is Sin(u)/u: its removable singularity at u == 0 doesn't change an integral
        IExpr sinOverU = arg1.replaceAll(s -> s.isAST(S.Sinc, 2) && !s.first().isFree(indexed)
            ? F.Times(F.Sin(s.first()), F.Power(s.first(), F.CN1))
            : F.NIL);
        if (sinOverU.isPresent()) {
          // the call keeps the options like PrincipalValue
          IASTMutable call = originalAST.copy();
          call.set(1, sinOverU);
          call.set(2, arg2);
          IExpr value = engine.evaluate(call);
          if (value.isFreeAST(S.Integrate)) {
            return value;
          }
        }
      }
      if (NIntegrateRegions.isRegionSpec(arg2)) {
        return IntegrateRegions.integrate(originalAST, arg1, (IAST) arg2, engine);
      }
      if (arg2.isList() && arg2.argSize() > 3 && arg2.first().isVariable()) {
        // {x, a, b, ..., c}: the integral along the path through the points is the sum of the
        // integrals over its segments; it stays unevaluated if one of them does
        IAST xList = (IAST) arg2;
        IASTAppendable sum = F.PlusAlloc(xList.argSize() - 2);
        for (int i = 2; i < xList.argSize(); i++) {
          IASTMutable segment = originalAST.copy();
          segment.set(1, arg1);
          segment.set(2, F.list(xList.arg1(), xList.get(i), xList.get(i + 1)));
          IExpr value = engine.evaluate(segment);
          if (!value.isFreeAST(S.Integrate)) {
            return F.NIL;
          }
          sum.append(value);
        }
        return engine.evaluate(sum);
      }
      if (arg1.isSparseArray() && (arg2.isVariable() || arg2.isList3())) {
        return integrateElements((SparseArrayExpr) arg1, originalAST, arg2, engine);
      }
      if (arg1 instanceof ASTSeriesData && arg2.isList3()
          && ((ASTSeriesData) arg1).expansionVariable().equals(arg2.first())) {
        // a definite integral of a series over its variable: the integral of its polynomial part
        IASTMutable integral = originalAST.copy();
        integral.set(1, ((ASTSeriesData) arg1).normal(false));
        integral.set(2, arg2);
        return engine.evaluate(integral);
      }
      if (arg1 instanceof ASTSeriesData && arg2.isList3() && arg2.first().isVariable()) {
        // a definite integral of a series over another variable: integrate each coefficient
        IExpr integral =
            integrateSeriesCoefficients((ASTSeriesData) arg1, (IAST) arg2, engine);
        if (integral.isPresent()) {
          return integral;
        }
      }
      if (arg2.isList()) {
        IAST xList = (IAST) arg2;
        if (xList.isList3()) {
          if (xList.arg2().isIndeterminate() || xList.arg3().isIndeterminate()) {
            return S.Indeterminate;
          }
          if (xList.arg2().isComplexInfinity() || xList.arg3().isComplexInfinity()) {
            // no direction to go to infinity
            return F.NIL;
          }
          if (xList.arg2().equals(xList.arg3())
              && (!xList.arg2().isDirectedInfinity() || !arg1.isFree(xList.arg1(), true)
                  || arg1.isZero())
              && !arg1.isDirectedInfinity() && !arg1.isIndeterminate()) {
            // an interval of no width, whatever the integrand is; over {x, Infinity, Infinity} only
            // an integrand in x, a constant one is c*(Infinity-Infinity)
            return F.C0;
          }
          if (xList.arg2().equals(xList.arg3()) && xList.arg2().isDirectedInfinity()) {
            // a constant over {x, Infinity, Infinity} - the message names the whole constant
            // Integral of `1` does not converge on `2`.
            return Errors.printMessage(S.Integrate, "idiv", F.List(arg1, xList), engine);
          }
          // Integrate(Derivative(n)[f][x], {x,a,b}) for an unknown function f stays unevaluated,
          // the fundamental theorem of calculus value f(b)-f(a) needs f' to be integrable on [a,b],
          // which cannot be assumed for an arbitrary f. (The indefinite
          // Integrate(Derivative(n)[f][x], x) still evaluates to the antiderivative.) Sin'(x) and
          // other known derivatives resolve to Cos(x) etc. before reaching here, so they are
          // unaffected.
          IAST[] derivative = arg1.isDerivative();
          if (derivative != null && derivative[2] != null && derivative[2].isAST1()
              && derivative[2].first().equals(xList.arg1()) //
              && derivative[1].isAST1() && derivative[1].first().isSymbol()
              && derivative[1].first() != S.DiracDelta) {
            return F.NIL;
          }
          final IExpr onRealAxis = onRealInterval(arg1, xList, engine);
          if (onRealAxis.isPresent()) {
            final IExpr value = engine.evalQuiet(F.Integrate(onRealAxis, xList));
            return value.isFreeAST(S.Integrate) ? value : F.NIL;
          }
          final IExpr onPositiveAxis = DefiniteIntegralFormulas.onPositiveInterval(arg1,
              xList.arg1(), xList.arg2(), xList.arg3(), engine);
          if (onPositiveAxis.isPresent()) {
            final IExpr value = engine.evalQuiet(F.Integrate(onPositiveAxis, xList));
            if (value.isFreeAST(S.Integrate)) {
              return value;
            }
          }
          if (isInertTransform(arg1, xList.arg1())) {
            // an integral transform which stayed unevaluated is an unknown function of its
            // variable, like f(x)
            return F.NIL;
          }
          if (!(option.length > 2 && option[2].isTrue()) && DefiniteIntegralFormulas
              .isDivergent(arg1, xList.arg1(), xList.arg2(), xList.arg3(), engine)) {
            // Integral of `1` does not converge on `2`.
            return Errors.printMessage(S.Integrate, "idiv", F.List(arg1, xList), engine);
          }
          // Integrate(c, {x,a,b}) for an infinite constant c is c*(b-a). The generic route cannot
          // do this because the antiderivative c*x is not "specials free". Only a finite width
          // gives a determinate value: a degenerate range is Infinity*0 == Indeterminate, while an
          // unbounded one is left unevaluated rather than asserting Infinity*Infinity.
          if (arg1.isDirectedInfinity() && arg1.isFree(xList.arg1(), true)) {
            IExpr width = engine.evaluate(F.Subtract(xList.arg3(), xList.arg2()));
            if (width.isReal()) {
              return engine.evaluate(F.Times(arg1, width));
            }
          }
          // Integrate(f(x)*DiracDelta(c1*x+c0), {x,a,b}) - the sifting property. Handled before the
          // generic antiderivative route, which would evaluate HeavisideTheta at both limits and
          // report a root sitting on the lower limit as 1-HeavisideTheta(0) instead of
          // HeavisideTheta(0).
          IExpr sifted =
              integrateDiracDelta(arg1, xList.arg1(), xList.arg2(), xList.arg3(), engine);
          if (sifted.isPresent()) {
            return sifted;
          }
          // Integrate(x^(s-1)/(E^(c*x)+z), {x,0,Infinity}) - the Fermi-Dirac and Bose-Einstein
          // integrals, an exact shape like the one above.
          IExpr fermiDirac =
              integrateFermiDirac(arg1, xList.arg1(), xList.arg2(), xList.arg3(), engine);
          if (fermiDirac.isPresent()) {
            return fermiDirac;
          }
          if (forcedMethod == null) {
            // Integrate(x^a*Log(x)^k/(1-x^m), {x,0,1}) - a Hurwitz zeta value
            IExpr logPower = integrateLogPowerGeometric(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (logPower.isPresent()) {
              return logPower;
            }
          }
          if ("MeijerConvolution".equals(forcedMethod)) {
            // the product of two Meijer G-functions over {x,0,Infinity} and nothing else
            return xList.arg2().isZero() && xList.arg3().isInfinity()
                ? ResidueIntegration.integrateByMeijerConvolution(arg1, xList.arg1(),
                    assumptionExpr.isAST() ? assumptionExpr : F.NIL, engine)
                : F.NIL;
          }
          if (forcedMethod == null) {
            // Integrate(E^(-s*x)*Abs(Sin(x)), {x,0,Infinity}) - one period of a periodic factor
            IExpr periodic = periodicTimesDecay(arg1, xList.arg1(), xList.arg2(), xList.arg3(),
                engine);
            if (periodic.isPresent()) {
              return periodic;
            }
            // Integrate(Cos(k*Cos(x)), {x,0,Pi}) - Bessel's integrals over quarter periods
            IExpr angle = BesselAngleIntegration.integrate(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (angle.isPresent()) {
              return angle;
            }
          }
          IAST realParameters = F.CEmptyList;
          if (forcedMethod == null && isRealLimit(xList.arg2()) && isRealLimit(xList.arg3())) {
            // Sqrt((x-1)^2*(x+3)) is Abs(x-1)*Sqrt(x+3) between real limits
            IASTAppendable parameters = F.ListAlloc();
            IExpr realForm = PerfectPowerRadical.realForm(arg1, xList.arg1(), parameters, engine);
            if (realForm.isPresent()) {
              IAST undecided = parameters.removeIf(p -> engine.evalTrue(F.Element(p, S.Reals)));
              IExpr value = engine.evalQuiet(F.Integrate(realForm, xList));
              if (value.isFreeAST(S.Integrate) && value.isSpecialsFree()) {
                return undecided.isEmpty() ? value : withRealCondition(value, undecided, engine);
              }
              realParameters = undecided;
            }
          }
          if (forcedMethod == null) {
            // Integrate(Abs(x)*Cos(3*x), {x,-Pi,Pi}) - split the interval at the numeric break
            // points of Piecewise, UnitStep, HeavisideTheta, Abs, Sign, Max, Min and integrate the
            // active branches piece by piece
            IExpr pieces = PiecewiseIntegration.integrate(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (pieces == PiecewiseIntegration.DIVERGENT) {
              // Integral of `1` does not converge on `2`.
              return Errors.printMessage(S.Integrate, "idiv", F.List(arg1, xList), engine);
            }
            if (pieces.isPresent()) {
              return pieces;
            }
            // Integrate(F(x-1/x), {x,-Infinity,Infinity}) is Integrate(F(y), {y,-Infinity,Infinity})
            IExpr glasser = GlasserIntegration.integrate(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (glasser.isPresent()) {
              return glasser;
            }
          }
          // Integrate(f(x), {x,a,b}) by differentiating under the integral sign. Before the
          // antiderivative is attempted, not after: these are exact shapes, recognized or declined
          // in a millisecond, and none of them has an antiderivative for the Rubi rules to spend
          // their budget looking for. A forced Method -> "DiffUnderInt" stops here either way.
          boolean forcedDiffUnderInt =
              forcedMethod != null && DiffUnderIntegral.isMethodName(forcedMethod);
          if (forcedDiffUnderInt || forcedMethod == null) {
            IExpr byShape =
                DiffUnderIntegral.integrate(arg1, xList.arg1(), xList.arg2(), xList.arg3(), engine);
            if (byShape.isPresent()) {
              return byShape;
            }
            if (forcedDiffUnderInt) {
              // Asked for by name, so the general loop is tried here rather than in its usual
              // place below, and nothing else is.
              return byParameter(arg1, xList, engine);
            }
          }
          if (forcedMethod == null && !(option.length > 2 && option[2].isTrue())) {
            // Integrate(1/Sqrt(1-x^6), {x,0,1}) - values of the beta function
            IExpr formula = DefiniteIntegralFormulas.integrate(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (formula.isPresent()) {
              return formula;
            }
          }
          if (forcedMethod == null) {
            // The residue theorem, for the forms whose antiderivative does not exist in closed
            // form or has no limits which are found: a recognized form is answered at once, and
            // not after the search for an antiderivative has used its time.
            final boolean principalValue = option.length > 2 && option[2].isTrue();
            IExpr byResidues = ResidueIntegration.integrate(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), assumptionExpr.isAST() ? assumptionExpr : F.NIL, principalValue,
                engine);
            if (byResidues.isPresent()) {
              return byResidues;
            }
            if (principalValue) {
              IExpr mellin = mellinPrincipalValue(arg1, xList.arg1(), xList.arg2(), xList.arg3(),
                  assumptionExpr.isAST() ? assumptionExpr : F.True, engine);
              if (mellin.isPresent()) {
                return mellin;
              }
              IExpr byAntiderivative = principalValueByAntiderivative(arg1, xList,
                  assumptionExpr.isAST() ? assumptionExpr : S.True, engine);
              if (byAntiderivative.isPresent()) {
                return byAntiderivative;
              }
              if (xList.arg2().isNegativeInfinity() && xList.arg3().isInfinity()
                  && engine.evaluate(F.Subtract(arg1,
                      F.subst(arg1, xList.arg1(), F.Negate(xList.arg1())))).isZero()) {
                // an even function: its poles x == p and x == -p are passed alike
                final IASTAppendable halfLine = F.ast(S.Integrate, 4);
                halfLine.append(arg1);
                halfLine.append(F.List(xList.arg1(), F.C0, F.CInfinity));
                halfLine.append(F.Rule(S.PrincipalValue, S.True));
                if (assumptionExpr.isAST()) {
                  halfLine.append(F.Rule(S.Assumptions, assumptionExpr));
                }
                final IExpr half = engine.evalQuiet(halfLine);
                if (half.isFreeAST(S.Integrate) && half.isSpecialsFree()) {
                  return engine.evaluate(F.Times(F.C2, half));
                }
              }
              // A principal value which was not found. Where the integral exists without the
              // option it is the principal value; a "does not converge" of the integral itself is
              // no answer to the question which was asked. The ordinary integral of a function
              // with a pole on the path can search for a long time, so it gets a time budget.
              final IAST withoutOption =
                  holdallAST.removeIf(arg -> arg.isRuleAST() && arg.first() == S.PrincipalValue);
              IExpr ordinary;
              try {
                ordinary = IntegrateTimeBudget.runWithin(
                    () -> ResidueIntegration.withoutResidues(() -> engine.evalQuiet(withoutOption)),
                    MachineProfile.seconds(PRINCIPAL_VALUE_FALLBACK_SECONDS) * 1000L);
              } catch (RuntimeException rex) {
                Errors.rethrowsInterruptException(rex);
                return F.NIL;
              }
              return ordinary.isPresent() && ordinary.isFree(S.Integrate) ? ordinary : F.NIL;
            }
          }
          if (forcedMethod == null) {
            // Integrate(Cos(x)/(1+E^x), {x,-Pi/2,Pi/2}) - averaged with its reflection
            IExpr reflected = integrateByReflection(arg1, xList, engine);
            if (reflected.isPresent()) {
              return reflected;
            }
            IExpr reduced = integrateByTrigReduction(arg1, xList, engine);
            if (reduced.isPresent()) {
              return reduced;
            }
            // Integrate(1/(1+Tan(x)^Pi), {x,0,Pi/2}) - closed forms without an antiderivative
            IExpr formula = DefiniteIntegralFormulas.integrateOther(arg1, xList.arg1(),
                xList.arg2(), xList.arg3(), engine);
            if (formula.isPresent()) {
              return formula;
            }
          }
          IExpr sophomore = sophomoresDream(arg1, xList, engine);
          if (sophomore.isPresent()) {
            return sophomore;
          }
          final IExpr variable = xList.arg1();
          if (arg1.has(b -> b.isAST(S.Boole, 2) && !b.first().isFree(variable), true)) {
            // Boole(c) is the piecewise function 1 where c holds and 0 elsewhere
            IExpr piecewise = arg1.replaceAll(b -> b.isAST(S.Boole, 2)
                && !b.first().isFree(variable)
                    ? F.Piecewise(F.list(F.list(F.C1, b.first())), F.C0)
                    : F.NIL);
            // a Boole factor free of the variable stays a constant factor
            if (piecewise.isPresent()
                && piecewise.isFree(b -> b.isAST(S.Boole) && !b.isFree(variable), true)) {
              IExpr value = engine.evaluate(holdallAST.setAtCopy(1, piecewise));
              if (value.isFree(S.Integrate)) {
                return value;
              }
            }
          }
          if (!(option.length > 2 && option[2].isTrue())
              && hasNonIntegrablePole(arg1, xList, engine)) {
            // Integral of `1` does not converge on `2`.
            return Errors.printMessage(S.Integrate, "idiv", F.List(arg1, xList), engine);
          }
          final boolean isLogPower =
              forcedMethod == null && LogarithmicSubstitution.hasSymbolicPower(arg1, variable);
          if (isLogPower) {
            // Integrate(x^a*Log(x)^k, {x,0,1})
            IExpr byLogarithm = LogarithmicSubstitution.integrate(arg1, variable, xList.arg2(),
                xList.arg3(), engine);
            if (byLogarithm.isPresent()) {
              return byLogarithm;
            }
          }
          if (forcedMethod == null) {
            // Integrate(Sqrt(s^2-x^2), {x,0,s}) for every s, by x == s*u on {u,0,1}
            IExpr rescaled = rescaledBoundIntegral(arg1, xList, engine);
            if (rescaled.isPresent()) {
              return rescaled;
            }
          }
          if (RootParametrization.hasRoot(arg1, variable)) {
            // an antiderivative jumps with the root, and the poles of the integrand show only as
            // a function of the root
            return RootParametrization.definite(arg1, variable, xList.arg2(), xList.arg3(), engine);
          }
          // Integrate(f(x), {x,a,b})
          IAST copy = holdallAST.setAtCopy(2, xList.arg1());
          final IExpr collapsed = PrimitiveTowerIntegration.withDependentLogs(arg1, variable,
              xList.arg2(), xList.arg3(), null, engine);
          if (collapsed != arg1) {
            copy = copy.setAtCopy(1, collapsed);
          }
          IExpr temp = engine.evaluate(copy);
          if (!temp.isFreeAST(S.Integrate)) {
            final IExpr conditional = withPositiveLimits(holdallAST, arg1, xList, engine);
            if (conditional.isPresent()) {
              return conditional;
            }
            final IExpr reflected = overNegativeRange(holdallAST, arg1, xList, engine);
            if (reflected.isPresent()) {
              return reflected;
            }
          }
          // a Boole factor free of the variable is a constant factor of the antiderivative
          boolean antiderivative = temp.isFreeAST(h -> h == S.Integrate) //
              && temp.isFree(e -> e.isAST(S.Boole) && !e.isFree(variable), true) //
              && temp.isSpecialsFree();
          if (antiderivative && hasPiecewiseCondition(temp, xList.arg1())) {
            // the antiderivative of each piece jumps where the condition changes: its values at
            // the limits don't give the integral
            return F.NIL;
          }
          if (antiderivative && !differentiatesBackInside(temp, arg1, xList, engine)) {
            // a wrong antiderivative gives a wrong value: the other methods are tried
            antiderivative = false;
          }
          if (antiderivative) {
            IExpr value = definiteIntegral(temp, arg1, xList, holdallAST, engine);
            if (value.isPresent()
                && losesSpecialInteger(temp, value, variable, assumptionExpr, engine)) {
              // the value for a real parameter shows the special ones: Sin(2*Pi*n)/n for n==0
              final IExpr function = temp;
              final IExpr integrand = arg1;
              final IAST integral = (IAST) F.subst(holdallAST, S.Integers, S.Reals);
              final IExpr overReals = IAssumptions.with(
                  IAssumptions.extend(null, F.subst(assumptionExpr, S.Integers, S.Reals)), engine,
                  () -> definiteIntegral(function, integrand, xList, integral, engine));
              if (overReals.isPresent() && (!realParameters.isEmpty()
                  || DefiniteIntegralFormulas.alongComplexPath(overReals, arg1, variable,
                      xList.arg2(), xList.arg3(), engine).isPresent())) {
                // not evaluated here, where the integers would give 0 again
                return overReals;
              }
            }
            if (value.isPresent()) {
              // the antiderivative may jump at a zero between the limits, like x==a of
              // Sqrt((x-a)^2*(x-b)^2): its values at the limits don't give the integral then
              if (realParameters.isEmpty()) {
                final IExpr alongPath = DefiniteIntegralFormulas.alongComplexPath(value, arg1,
                    variable, xList.arg2(), xList.arg3(), engine);
                return alongPath.isPresent()
                    ? exponentialForm(engine.evaluate(alongPath), arg1, engine)
                    : F.NIL;
              }
              // checked at real values of the parameters only
              return disagreesWithQuadrature(arg1, variable, xList.arg2(), xList.arg3(), value,
                  samplesAroundZeros(realParameters, xList.arg2(), xList.arg3()), true, engine)
                      ? F.NIL
                      : withRealCondition(value, realParameters, engine);
            }
          }
          if (forcedMethod == null) {
            // Integrate(BesselJ(0,Log(x))/x^2, {x,1,Infinity}) by x == E^t
            IExpr byLogarithm = isLogPower ? F.NIL
                : LogarithmicSubstitution.integrate(arg1, variable, xList.arg2(), xList.arg3(),
                    engine);
            if (byLogarithm.isPresent()) {
              return byLogarithm;
            }
            // Newton-Leibniz got nowhere - either there is no antiderivative to be had or it
            // could not be evaluated at the limits - so try differentiating under the integral
            // sign by a parameter the integrand already carries. Here and not above: this one has
            // no shape to recognize and costs two integrals per parameter, which an integral that
            // Newton-Leibniz can do must not pay for.
            IExpr byParameter = byParameter(arg1, xList, engine);
            if (byParameter.isPresent()) {
              return byParameter;
            }
            IExpr even = DefiniteIntegralFormulas.integrateEven(arg1, xList.arg1(), xList.arg2(),
                xList.arg3(), engine);
            if (even.isPresent()) {
              return even;
            }
          }
          // An antiderivative was found but would not evaluate at the limits. That is not a region
          // problem, so it stays unevaluated, as it did before there was anything to try here.
          if (!arg1.isFree(S.Boole, true)) {
            final IExpr overRegion = integrateBooleTimesFxRegion(arg1, xList, false, engine);
            if (overRegion.isPresent()) {
              return overRegion;
            }
          }
          if (forcedMethod == null && !assumptionExpr.isAST()) {
            // the value for real parameters
            IExpr conditional = withRealParameters(arg1, xList, engine);
            if (conditional.isPresent()) {
              return conditional;
            }
          }
          return antiderivative ? F.NIL : integrateBooleTimesFxRegion(arg1, xList, false, engine);
        }
        // Invalid integration variable or limit(s) in `1`.
        return Errors.printMessage(S.Integrate, "ilim", F.List(F.HoldForm(arg2)), engine);
      }
      if (arg1.isList() && arg2.isVariable()) {
        return mapIntegrate((IAST) arg1, arg2);
      }

      final IASTAppendable ast = holdallAST.setAtClone(1, arg1);
      ast.set(2, arg2);
      final IExpr x = ast.arg2();
      if (!x.isVariable()) {
        // Invalid integration variable or limit(s) in `1`.
        final IExpr spec = x.isAST(S.Element, 3) && x.first().isAlternatives()
            ? ((IAST) x).setAtCopy(1, ((IAST) x.first()).setAtCopy(0, S.List))
            : x;
        return Errors.printMessage(ast.topHead(), "ilim", F.list(F.HoldForm(spec)), engine);
      }
      if (arg1.isNumber()) {
        // Integrate[x_?NumberQ,y_Symbol] -> x*y
        return Times(arg1, x);
      }
      if (arg1 instanceof ASTSeriesData) {
        ASTSeriesData series = ((ASTSeriesData) arg1);
        final ASTSeriesData temp = series.integrate(x);
        if (temp != null) {
          return temp;
        }
        return F.NIL;
      }
      if (arg1.isFree(x, true)) {
        // Integrate[x_,y_Symbol] -> x*y /; FreeQ[x,y]
        return Times(arg1, x);
      }
      if (arg1.equals(x)) {
        // Integrate[x_,x_Symbol] -> x^2 / 2
        return Times(F.C1D2, Power(arg1, F.C2));
      }
      IExpr zetaOfZero = zetaOfZeroAsPolynomial(arg1, x);
      if (zetaOfZero.isPresent()) {
        IExpr value = engine.evaluate(holdallAST.setAtCopy(1, zetaOfZero));
        // without an antiderivative the integral keeps the integrand as it was given
        return value.isAST(S.Integrate) ? F.NIL : value;
      }
      IExpr partial = integratePartialDerivative(arg1, x);
      if (partial.isPresent()) {
        return partial;
      }
      IExpr product = integrateDerivativeOfProduct(arg1, x, engine);
      if (product.isPresent()) {
        return product;
      }
      if (arg1.isAST()) {
        final IAST fx = (IAST) arg1;
        if (fx.topHead().equals(x)) {
          // issue #91
          return F.NIL;
        }
        if (engine.getAssumptions() == null) {
          // under assumptions the same integral may be asked for with different ones
          IAST key = F.list(fx, x);
          if (!IN_PROGRESS.get().add(key)) {
            // The same integral further up: unevaluated, but with its evaluated integrand. NIL
            // keeps the integrand as it was held, and a rule's
            // Integrate(Rubi`ExpandToSum(u,x)^p*Rubi`ExpandToSum(v,x)^1,x) came back as the answer.
            return evaled ? ast : F.NIL;
          }
          inProgressKey = key;
        }
        if (forcedMethod != null) {
          // Integrate[f, x, Method -> "..."] forces a single native stage, bypassing the Automatic
          // cascade and the Rubi rules (used mainly by the per-method test suites). A stage that
          // does
          // not apply returns F.NIL, leaving the integral unevaluated.
          return integrateBySingleMethod(forcedMethod, fx, x, engine);
        }
        if (PiecewiseIntegration.hasSwitch(fx, x)) {
          // a continuous antiderivative of Piecewise, If, Max, Clip functions
          IExpr pieces = PiecewiseIntegration.antiderivative(fx, x, engine);
          if (pieces.isPresent()) {
            return pieces;
          }
        }
        int[] dim = fx.isPiecewise();
        if (dim != null) {
          return integratePiecewise(dim, fx, ast);
        }
        result = integrateAbs(fx, x);
        if (result.isPresent()) {
          if (result == S.Undefined) {
            return F.NIL;
          }
          return result;
        }
        result = integrateSqrtOfLinearQuotient(fx, x, engine);
        if (result.isPresent()) {
          return result;
        }
        result = integrateStep(fx, x, engine);
        if (result.isPresent()) {
          return result;
        }
        result = integrateDiracDeltaIndefinite(fx, x, engine);
        if (result.isPresent()) {
          return result;
        }
        result = integrateStruveH(fx, x, engine);
        if (result.isPresent()) {
          return result;
        }

        if (fx.argSize() > 0 || fx.isBuiltInFunction()) {
          IExpr temp = POWER_TIMES_FUNCTION.xPowNTimesFmx(fx, x, engine);
          if (temp.isPresent()) {
            return temp;
          }
        }
        IExpr temp = integrateTimesPower(fx, x);
        if (temp.isPresent()) {
          return temp;
        }
        // ====================================================================
        // Exponential Integral Engine: Integrates b * e^(kx) / x^m forms natively
        // ====================================================================
        IExpr tempExp = integrateExpIntegral(fx, x, engine);
        if (tempExp.isPresent()) {
          return tempExp;
        }
        if (Config.INTEGRATE_ALGORITHMS) {
          // Fast, mostly correct-by-construction algorithm cascade, tried before the Rubi rules.
          // Each
          // stage self-gates on a Config.INTEGRATE_ALGORITHM_* kill-switch (default on). A ported
          // stage takes part in this Automatic cascade only when it is *also* wired in here; stages
          // that are unit-tested but not yet trusted to change production output forms are left
          // un-wired (still reachable via the Method -> option and their direct tests).

          // Stage: a polynomial of large degree over the square root of a quadratic, reduced to
          // Q(x)*Sqrt(R) and one integral of 1/Sqrt(R) in steps linear in the degree
          result = quietStage(engine, fx, x, "reducing a polynomial over the root of a quadratic",
              () -> QuadraticRadicalPolynomial.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }

          // Stage: an algebraic function Root(p(#,x)&, k) of x with p linear in x, by the
          // substitution of the root
          result = quietStage(engine, fx, x, "substituting for the root",
              () -> RootParametrization.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Stage: a sum of rational functions times powers of one radical, whose antiderivative is
          // such a sum. The rules integrate the terms one by one, which have none in general.
          result = quietStage(engine, fx, x, "a derivative of a function of the radical",
              () -> RadicalDerivative.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }

          // Stage: x^m/(a+b*x^n) of a large degree n, whose denominator isn't worth factoring
          result = quietStage(engine, fx, x, "writing a binomial of a high degree as a 2F1",
              () -> HighDegreeRational.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }

          // Stage: native rational function integration
          // (Hermite/Horowitz-Ostrogradsky reduction + Lazard-Rioboo-Trager logarithmic part).
          // RootSumMode.DEFER: when the antiderivative is essentially a bare RootSum, defer the
          // integrand to the Rubi rules (which often have a far simpler closed form) and re-emit
          // the RootSum only as a post-Rubi fallback (see below). Closed-form results, including a
          // mixed Log(..)+RootSum(..), are still produced here.
          // the stage narrates its own pipeline, so a step naming the method would only repeat it
          result = quietStage(engine, fx, x, null, () -> RationalIntegration.integrate(fx, x,
              engine, RationalIntegration.RootSumMode.DEFER));
          if (result.isPresent()) {
            return result;
          }
          // Stage: a rational function with parameters, algebraic or complex coefficients, whose
          // denominator has a factor without roots in plain radicals: the rules search for one
          // until their time is up
          result = quietStage(engine, fx, x, "summing over the roots of the denominator",
              () -> ParametricRationalIntegration.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Stage: substitution t = (a+b*x)^(1/n) for radicals of a linear function
          result = quietStage(engine, fx, x, "substituting for the radical of a linear function",
              () -> RadicalSubstitution.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Stage: substitution t = p(x)^(1/n) for a polynomial p whose derivative is a factor of
          // the integrand. The rules split the derivative into terms without an antiderivative.
          result = quietStage(engine, fx, x, "substituting for the radical of a polynomial",
              () -> PolynomialRadicalSubstitution.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Stage: a rational function times the root of a polynomial, whose integral becomes one of
          // a rational function or of the root of a quadratic for a Laurent polynomial as the new
          // variable. The rules have elliptic integrals or no answer for these. The stage gives
          // up in milliseconds if there is no such variable; an answer with parameters may take
          // seconds.
          //
          // Stage: a rational function times the root of a polynomial of degree >= 3 with poles
          // outside its roots, whose logarithmic part is Log((u+v*y)/(u-v*y)) with y the root. The
          // rules have no answer for these and search until the deadline; the stage answers or
          // gives up in milliseconds, and only when there is such a logarithm. The rules ask for
          // the same few pieces of an integrand they can't answer hundreds of times, so a piece
          // the stage declined is declined at once until the outermost integral ends.
          final IAST declinedKey = F.list(fx, x);
          if (!SQUARE_ROOT_LOG_DECLINED.get().contains(declinedKey)) {
            result = quietStage(engine, fx, x, "substituting a Laurent polynomial",
                () -> IntegrateTimeBudget.runWithin(
                    () -> LaurentSubstitution.integrate(fx, x, true, engine),
                    MachineProfile.millis(LAURENT_SUBSTITUTION_TIMELIMIT_MILLIS)));
            if (result.isPresent()) {
              return result;
            }
            result = quietStage(engine, fx, x, "a logarithm over the square root of a polynomial",
                () -> IntegrateTimeBudget.runWithin(
                    () -> SquareRootLogIntegration.integrate(fx, x, engine),
                    MachineProfile.millis(SQUARE_ROOT_LOG_TIMELIMIT_MILLIS)));
            if (result.isPresent()) {
              return result;
            }
            SQUARE_ROOT_LOG_DECLINED.get().add(declinedKey);
          }
          // Stage: a denominator with a sum of a polynomial and the square root of a quadratic. The
          // rules rationalize such a denominator as well, or search for seconds without an answer.
          if (QuadraticRadicalIntegration.hasRootInDenominatorSum(fx, x)) {
            result = quietStage(engine, fx, x, "partial fractions over the root of a quadratic",
                () -> QuadraticRadicalIntegration.integrate(fx, x, engine));
            if (result.isPresent()) {
              return result;
            }
          }
          // Stage: Chebyshev binomial differentials x^m (a+b*x^n)^p (correct-by-construction).
          result = quietStage(engine, fx, x, "the Chebyshev method for binomial differentials",
              () -> ChebyshevIntegration.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Stage: product of >= 2 polynomial powers with a compatible polynomial cofactor,
          // Integrate(S*prod(P_i^m_i)) = poly*prod(P_i^(m_i+1)) via a perfect-derivative ansatz.
          // Rubi leaves these unevaluated (its linearity split over the cofactor S produces
          // unresolved pieces), and its own 40s grind on them would otherwise exhaust the test
          // timeout, so this runs before the rules. Restricted to >= 2 power factors to avoid the
          // single-power integrals Rubi already renders canonically. Diff-back self-verified.
          result = quietStage(engine, fx, x, "expanding a product of polynomial powers",
              () -> ProductPowerIntegration.integrate(fx, x, engine, 2));
          if (result.isPresent()) {
            return result;
          }
          // Stage: products and quotients of Bessel and Airy functions, by an ansatz in the
          // differential module of the kernels or by the Wronskian of a pair of solutions. The
          // rules have no answer for these and some of them search until the deadline. A single
          // kernel times a power of x is left to the rules first, which are written for it.
          if (HolonomicIntegration.hasKernel(fx, x)
              && HolonomicIntegration.isProductOfKernels(fx, x)) {
            result = quietStage(engine, fx, x, "a holonomic ansatz",
                () -> IntegrateTimeBudget.runWithin(
                    () -> HolonomicIntegration.integrate(fx, x, engine),
                    MachineProfile.millis(HOLONOMIC_TIMELIMIT_MILLIS)));
            if (result.isPresent()) {
              return result;
            }
          }
        }
        if (Config.INTEGRATE_ALGORITHMS) {
          // Primitive (Log) monomial with x mixed into a denominator of degree >= 2 in it: the
          // rules have nothing for this shape and grind until the deadline, while partial
          // fractions in the monomial plus the logarithmic-derivative test settle it. The stage
          // gates on that shape itself and diff-back verifies.
          result = quietStage(engine, fx, x, "integrating over the primitive tower",
              () -> PrimitiveTowerIntegration.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
        }
        if (Config.INTEGRATE_ALGORITHMS && DerivativeDivides.hasExponentialTower(fx, x)) {
          // An exponential tower like E^(1-x*E^(x^2)) has no Rubi rule, and the rules grind on it
          // until the evaluation deadline - so the derivative-divides heuristic, which does solve
          // these by substituting the inner function, runs before them instead of after. Only for
          // this shape, so no integral the rules can render more canonically is intercepted; the
          // stage diff-back verifies its result as always.
          result =
              quietStage(engine, fx, x, "recognising that the derivative divides the integrand",
                  () -> DerivativeDivides.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
        }
        if (!fx.isFree(S.HypergeometricPFQ, true)) {
          result = hypergeometricPower(fx, x, engine);
          if (result.isPresent()) {
            return result;
          }
        }
        if (Config.INTEGRATE_ALGORITHMS && RischNorman.isMixedTangentTower(fx, x)) {
          // A tangent beside an exponential, a logarithm or a second tangent: the conditions of
          // the rules simplify ever larger expressions for these until the deadline, while the
          // parallel integration answers or gives up in a fraction of a second.
          result = parallelIntegrationOfWhole(fx, x, engine);
          if (result.isPresent()) {
            return result;
          }
        }
        if (Config.INTEGRATE_ALGORITHMS && RischNorman.isRadicalTangentTower(fx, x)) {
          // A root of a polynomial beside a tangent, like the derivative of Sqrt(x)*Tan(x)*Tanh(x):
          // the rules split it into terms which aren't elementary on their own. The radical tower
          // stage after the rules has the larger budget for what this one leaves.
          result = quietStage(engine, fx, x, "parallel integration over a radical tower",
              () -> IntegrateTimeBudget.runWithin(() -> RischNorman.integrate(fx, x, engine),
                  MachineProfile.millis(Config.INTEGRATE_RISCH_NORMAN_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
        }
        // A polynomial which is a perfect power is handed to the rules already written as one.
        // Their own rule for this (2007) builds the candidate root as Rt(a0,n) + Rt(an,n)*x, which
        // only ever has a *positive* middle term, so it recognizes (1+x)^2 in 1+2*x+x^2 but not
        // (1-x)^2 in 1-2*x+x^2. When it misses, the next rule which matches (2698) rewrites the
        // integrand to itself and is applied again, forever, and the endless-iteration guard turns
        // that into an unevaluated - or, inside a larger integral, a partly evaluated - answer.
        IExpr normalized = normalizePerfectPowerBase(fx, x, engine);
        // the rules integrate many pieces of the integrand on their way, each through Integrate:
        // the radical tower stage is tried on the whole integrand afterwards, not on every piece
        final boolean[] rubiTimedOut = new boolean[1];
        result = RischNorman.withoutRadicalTower(() -> normalized.isPresent() //
            ? integrateByRubiRulesWithBudget((IAST) normalized, x, ast.setAtCopy(1, normalized),
                engine, rubiTimedOut)
            : integrateByRubiRulesWithBudget(fx, x, ast, engine, rubiTimedOut));
        if (result.isPresent() && hasComplexNumber(result)) {
          // a polynomial over the root of a quadratic, which the rules wrote with complex numbers:
          // integrated monomial by monomial it is real. It goes on as the result of the rules.
          IExpr termwise = polynomialOverRootTermwise(fx, x, engine);
          if (termwise.isPresent()) {
            result = termwise;
          }
        }
        if (result.isPresent()) {
          final boolean[] substitutedMarker = new boolean[1];
          IExpr rubiResult = F.subst(result, f -> {
            if (f.isAST(UtilityFunctionCtors.Unintegrable, 3)) {
              return F.Integrate(f.first(), f.second());
            } else if (f.isAST(F.$rubi("CannotIntegrate"), 3)) {
              return F.Integrate(f.first(), f.second());
            } else if (f.isAST(F.$rubi("Integral"), 3)) {
              // the marker of an integral without a rule; with another second argument than a
              // variable a substitution went into it: Integral(x*Tanh(x),Sqrt(x)) isn't an
              // antiderivative of Sqrt(x)*Tanh(x)
              if (f.second().isVariable()) {
                return F.Integrate(f.first(), f.second());
              }
              substitutedMarker[0] = true;
            }
            return F.NIL;
          });
          if (substitutedMarker[0]) {
            rubiResult = ast;
          }
          IExpr evaluatedRootSum = evaluateHeldRubiFunctions(rubiResult, engine);
          if (evaluatedRootSum.isPresent()) {
            rubiResult = engine.evaluate(evaluatedRootSum);
          }
          // Rubi reports "no rule for this integrand" as Unintegrable[] or CannotIntegrate[], which
          // the substitution above maps back to the unevaluated Integrate(). That isn't an
          // antiderivative, so it must not end the cascade here: the native fallback stages below
          // can still solve the integral, for example with a RootSum() antiderivative.
          //
          // A result still carrying a Rubi-internal head is not an antiderivative either. It means
          // a rule gave up part-way - typically SubstAux deferring a substitution it cannot perform
          // (see the RootSum note on $heldfunctions above) - and leaves a Rubi`Subst in the answer.
          // The depth-0 guard would reject it, but only after this return has already ended the
          // cascade, so the integral would come back unevaluated even though a native stage below
          // can solve it. Treat it as "no answer" here instead.
          // A result carrying a Rubi-internal head AND an unevaluated Integrate is a rule that gave
          // up part-way: SubstAux could not perform the substitution (see the RootSum note on
          // evaluate) and left Rubi`Subst wrapping the sub-integral. That is not an antiderivative,
          // and returning it here would end the cascade before the native stages below - which can
          // solve these - ever run; the depth-0 guard would then reject it and the caller would get
          // the integral back unevaluated. Both conditions are required: internals alone are not a
          // dead end, because RadicalCoefficients.collect at depth 0 evaluates many of them away,
          // and bailing out on those cost testIntegrateRationalizeSurdDenominator its answer.
          boolean unfinishedSubstitution =
              (containsRubiInternals(rubiResult) && !rubiResult.isFree(S.Integrate, true))
                  || hasHeldRubiFunctions(rubiResult);
          // A finite integrand has no infinite antiderivative: the generic rule for
          // E^(I*k*x)*Sec(a*x) divides by a - k, which is zero when the two frequencies agree, and
          // answered ComplexInfinity. Leave it to the stages below, which write the exponential as
          // Cos and Sin.
          // a constant isn't the antiderivative of an integrand with x in it: an Indeterminate
          // inside a rule's substitution was dropped to 0
          boolean constantAnswer = rubiResult.isFree(x, true) && !fx.isFree(x, true)
              && !engine.evalTrue(F.PossibleZeroQ(fx));
          if (!unfinishedSubstitution && !constantAnswer && rubiResult.isFree(S.Integrate, true)
              && !rubiResult.equals(ast) && hasRadicalOf(fx, x) && isElementary(rubiResult)
              && AntiderivativeCheck.contradicts(rubiResult, fx, x, engine)) {
            // the rules' elementary answer for an algebraic integrand doesn't differentiate back:
            // its partial fractions are integrated one by one, or the stages below are asked
            IExpr termwise = integratePartialFractions(fx, x, engine);
            if (termwise.isPresent()) {
              return termwise;
            }
            rubiResult = ast;
          }
          if (!rubiResult.equals(ast) && !unfinishedSubstitution && !constantAnswer
              && isFiniteAntiderivative(rubiResult)) {
            if (!rubiResult.isFree(S.Integrate, true)) {
              // the rules integrated a sum term by term and left terms which are not elementary on
              // their own, like Log(x)/Sqrt(1+x^2) in the derivative of Log(x)*ArcSinh(x) or
              // x*E^x/(1+E^x)^2 in the one of x*E^x/(1+E^x): the parallel integration takes the
              // integrand as a whole - over Log and Exp alone first, its ansatz is small, while
              // integrating each leftover again costs a budget per leftover
              IExpr combined = combineUnevaluatedIntegrals(rubiResult, fx, x, engine);
              if (combined.isFree(S.Integrate, true)) {
                return combined;
              }
              if (fx.isRationalFunctionShape(part -> part.isFree(x, true) || part.equals(x))) {
                // the rules only wrote the integrand in another form, like its denominator
                // expanded: the RootSum deferred before the rules answers it
                IExpr rational = quietStage(engine, fx, x, null, () -> RationalIntegration
                    .integrate(fx, x, engine, RationalIntegration.RootSumMode.EMIT));
                if (rational.isPresent()) {
                  return rational;
                }
              }
              final boolean transcendental = RischNorman.isTranscendentalTower(fx, x);
              if (transcendental) {
                IExpr whole = parallelIntegrationOfWhole(fx, x, engine);
                if (whole.isPresent()) {
                  return whole;
                }
                // E^(2*x)*(1+2*x)/(2*x+Log(x)) is E^u*u'/u for u=2*x+Log(x), an integral with no
                // elementary pieces: the derivative of the whole divides it
                whole = derivativeDividesWhole(fx, x, engine);
                if (whole.isPresent()) {
                  return whole;
                }
              }
              IExpr finished = finishPartialAnswer(rubiResult, fx, x, engine);
              if (finished.isPresent()) {
                return finished;
              }
              if (!transcendental) {
                IExpr whole = parallelIntegrationOfWhole(fx, x, engine);
                if (whole.isPresent()) {
                  return whole;
                }
              }
            }
            return rubiResult;
          }
        }

        result = rubiTimedOut[0] ? integrateSplitWithin(fx, x, engine)
            : callRestIntegrate(fx, x, engine);
        if (result.isPresent()) {
          return result;
        }

        // Post-Rubi heuristic fallbacks: broad stages that would otherwise intercept simple
        // integrals
        // Rubi renders in a more canonical form, so they run only for integrands Rubi leaves
        // unevaluated. Each self-verifies (D(result) == integrand). The deterministic, form-safe
        // stages (rational, radical, Chebyshev) run before Rubi (above).
        if (Config.INTEGRATE_ALGORITHMS) {
          // RootSum fallback for rational functions whose denominator has an irreducible factor of
          // degree >= 5, deferred from the pre-Rubi rational stage (RootSumMode.DEFER above). Runs
          // only now that Rubi left the integral unevaluated, so Rubi's simpler closed form (when
          // it
          // has one) always wins. Correct-by-construction (Trager), reuses the full general logic.
          // the stage narrates its own pipeline, so a step naming the method would only repeat it
          result = quietStage(engine, fx, x, null, () -> RationalIntegration.integrate(fx, x,
              engine, RationalIntegration.RootSumMode.EMIT));
          if (result.isPresent()) {
            return result;
          }
          // K*(a+b*Log(u))^n with K and u algebraic, like x*Sqrt(3+x)*Log(2+x): by parts, if the
          // antiderivative of K is algebraic. The rules have this step for a few forms of K only.
          result = quietStage(engine, fx, x, "integration by parts of a logarithm",
              () -> IntegrateTimeBudget.runWithin(() -> logarithmByParts(fx, x, engine),
                  MachineProfile.millis(LOGARITHM_BY_PARTS_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // Parallel integration over a tower of Log, Exp or Tan kernels, with at most one radical
          // in it, such as the derivative of Log(x)*Log(x+Sqrt(x^2+1)) or of
          // Log(1+E^(2*x))+Log(1+x): a class the rules measurably leave unanswered.
          result = parallelIntegrationOfWhole(fx, x, engine);
          if (result.isPresent()) {
            return result;
          }
          // A root over Sqrt(quadratic), like Sqrt(2*x^2+x*Sqrt(4*x^2+3)): an Euler substitution
          // rationalizes the conic and leaves a root the rules can integrate.
          result = quietStage(engine, fx, x, "rationalising the conic under a root",
              () -> IntegrateTimeBudget.runWithin(
                  () -> RischNorman
                      .withoutRadicalTower(() -> NestedRootEuler.integrate(fx, x, engine)),
                  MachineProfile.millis(NESTED_ROOT_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // A rational function of x and the square root of a quadratic always has an elementary
          // antiderivative, also where the rules have none.
          result = quietStage(engine, fx, x, "partial fractions over the root of a quadratic",
              () -> RischNorman.withoutRadicalTower(
                  () -> QuadraticRadicalIntegration.integrate(fx, x, engine)));
          if (result.isPresent()) {
            return result;
          }
          // The root of a perfect power, like ((1+x^2)^3)^(1/3), is a function without the root
          // times a factor which is constant between its jumps.
          result = quietStage(engine, fx, x, "taking a perfect power out of a root",
              () -> IntegrateTimeBudget.runWithin(
                  () -> RischNorman
                      .withoutRadicalTower(() -> PerfectPowerRadical.integrate(fx, x, engine)),
                  MachineProfile.millis(PERFECT_POWER_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // Conjugate rationalization of a denominator containing a single square root, e.g.
          // x^2/(x^2+Sqrt(1-x^2)) -> x^2*(x^2-Sqrt(1-x^2))/(x^4+x^2-1). Post-Rubi because it only
          // rewrites the integrand and re-enters Integrate: whenever Rubi has an answer for the
          // original form, that (more canonical) form wins.
          result = quietStage(engine, fx, x, "rationalising the surd", () -> RischNorman
              .withoutRadicalTower(() -> SurdRationalization.integrate(fx, x, engine)));
          if (result.isPresent()) {
            return result;
          }
          // a real root Surd(u, n) is the radical u^(1/n) for the integration algorithms: both
          // satisfy y^n == u, so the radical form is integrated and written back in Surd
          result = quietStage(engine, fx, x, "integrating the real root as a radical",
              () -> SurdRadical.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // An exponential times a trigonometric function of the same frequency, written with
          // Cos and Sin: E^(-I*a*x)*Sec(a*x) is 1 - I*Tan(a*x), whose integral is elementary,
          // while the rules read it as the degenerate case of two different frequencies.
          result = quietStage(engine, fx, x, "writing the exponential as Cos and Sin",
              () -> integrateExponentialTimesTrig(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Cosh(3*x)*Sin(2*x): the rules have no product of a hyperbolic and a trigonometric
          // function, but one of an exponential and a trigonometric function
          result = quietStage(engine, fx, x, "writing the hyperbolic function as exponentials",
              () -> integrateHyperbolicTimesTrig(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // a polynomial times a rational function of exponentials of commensurable arguments,
          // like x*Sin(x)/(Cos(x)+Sin(x)): partial fractions in E^(b*x) and the polylogarithm
          // ladder of x^n/(E^(b*x)-r)
          result = quietStage(engine, fx, x, "partial fractions in an exponential",
              () -> IntegrateTimeBudget.runWithin(
                  () -> ExponentialPolyLogIntegration.integrate(fx, x, engine),
                  MachineProfile.millis(POLYLOG_LADDER_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // E^(c+d*x)*Erf(a+b*x): by parts to a shifted Gaussian
          result = quietStage(engine, fx, x, "an exponential times an error function",
              () -> IntegralTable.exponentialTimesErrorFunction(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // K*S with S = Erf, Erfc, Erfi, ExpIntegralEi or LogIntegral and an elementary
          // antiderivative V of K: by parts, S*V - Integrate(V*S'), with S' elementary
          result = quietStage(engine, fx, x, "integration by parts of a special function",
              () -> IntegrateTimeBudget.runWithin(() -> specialFunctionByParts(fx, x, engine),
                  MachineProfile.millis(SPECIAL_BY_PARTS_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // a single Bessel or Airy function times a power of x, which the rules did not answer
          if (HolonomicIntegration.hasKernel(fx, x)
              && !HolonomicIntegration.isProductOfKernels(fx, x)) {
            result = quietStage(engine, fx, x, "a holonomic ansatz",
                () -> IntegrateTimeBudget.runWithin(
                    () -> HolonomicIntegration.integrate(fx, x, engine),
                    MachineProfile.millis(HOLONOMIC_TIMELIMIT_MILLIS)));
            if (result.isPresent()) {
              return result;
            }
          }
          // a symbolic power of x times a Bessel function, through the integral of a Meijer G
          result = quietStage(engine, fx, x, "integrating a Meijer G-function",
              () -> IntegrateTimeBudget.runWithin(
                  () -> MeijerAntiderivative.integrate(fx, x, engine),
                  MachineProfile.millis(MEIJER_ANTIDERIVATIVE_TIMELIMIT_MILLIS)));
          if (result.isPresent()) {
            return result;
          }
          // Weierstrass t=Tan(x/2) substitution for rational trigonometric integrands.
          // result = WeierstrassIntegration.integrate(fx, x, engine);
          // if (result.isPresent()) {
          // return result;
          // }
          // Derivative-divides (Geddes) u-substitution heuristic.
          result =
              quietStage(engine, fx, x, "recognising that the derivative divides the integrand",
                  () -> DerivativeDivides.integrate(fx, x, engine));
          if (result.isPresent()) {
            return result;
          }
          // Risch-Norman ("parallel Risch" / pmint) heuristic for transcendental integrands.
          // result = RischNorman.integrate(fx, x, engine);
          // if (result.isPresent()) {
          // return result;
          // }
          // Transcendental Risch (RDE / differential-tower based) recogniser.
          // result = TranscendentalRisch.integrate(fx, x, engine);
          // if (result.isPresent()) {
          // return result;
          // }
        }

      }
      return evaled ? ast : F.NIL;
    } finally {
      if (inProgressKey != null) {
        IN_PROGRESS.get().remove(inProgressKey);
      }
      engine.setAssumptions(oldAssumptions);
      engine.setNumericMode(oldNumericMode);
    }
  }

  /**
   * Whether <code>antiderivative</code> is a function rather than an infinity: an indefinite
   * integral of a finite integrand never is one.
   */
  private static boolean isFiniteAntiderivative(IExpr antiderivative) {
    return antiderivative.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate()
        || x == S.ComplexInfinity || x == S.Infinity, true);
  }

  /**
   * The integral of an exponential times a trigonometric or hyperbolic function, both of a linear
   * argument, with the exponential written as <code>Cos</code> and <code>Sin</code>, or
   * {@link F#NIL}.
   *
   * <p>
   * The rules integrate <code>E^(I*k*x)*Sec(a*x)</code> through a hypergeometric function over
   * <code>a - k</code>, which is the wrong form when the two frequencies agree: there the integrand
   * is <code>1 - I*Tan(a*x)</code> and the integral elementary. Expanding the exponential first
   * leaves a sum of such terms.
   */
  private static IExpr integrateExponentialTimesTrig(IAST fx, IExpr x, EvalEngine engine) {
    if (!fx.isTimes() || fx.isFree(y -> y.isExp() && !y.exponent().isFree(x), true)) {
      return F.NIL;
    }
    if (fx.isFree(y -> y.isTrigFunction() || y.isHyperbolicFunction(), true)
        || hasTranscendentalArgument(fx, x)) {
      return F.NIL;
    }
    IExpr expanded = engine.evaluate(F.Expand(F.ExpToTrig(fx)));
    if (expanded.equals(fx) || !expanded.isFree(y -> y.isExp(), true)) {
      return F.NIL;
    }
    // E^(-s*x)*Floor(x)*Sin(x): the stage for hyperbolic times trigonometric functions writes the
    // exponential back, and the integrand returns here
    final java.util.Set<IExpr> active = EXPONENTIAL_TIMES_TRIG.get();
    if (!active.add(fx)) {
      return F.NIL;
    }
    try {
      IExpr result = engine.evaluate(F.Integrate(expanded, x));
      if (result.isFree(S.Integrate, true) && isFiniteAntiderivative(result)) {
        return result;
      }
      return F.NIL;
    } finally {
      active.remove(fx);
    }
  }

  /**
   * The derivative-divides stage on the whole integrand of a partial answer, at the top level, for
   * an exponential next to a logarithm, whose product the evaluation splits, and within a quarter of
   * the budget of the rules, which ran out before.
   */
  private static IExpr derivativeDividesWhole(IAST fx, IExpr x, EvalEngine engine) {
    if (EVAL_DEPTH.get() != 1 || fx.isFree(y -> y.isExp() && !y.exponent().isFree(x), true)
        || fx.isFree(y -> y.isLog() && !y.isFree(x), true)) {
      return F.NIL;
    }
    final long budget = rubiBudgetMillis(engine);
    return quietStage(engine, fx, x, "recognising that the derivative divides the integrand",
        () -> IntegrateTimeBudget.runWithin(() -> DerivativeDivides.integrate(fx, x, engine),
            budget > 0 ? Math.max(1, budget / 4) : budget));
  }

  /**
   * Has <code>fx</code> a trigonometric or hyperbolic function of a trigonometric, hyperbolic or
   * exponential function of <code>x</code>? Written as exponentials, <code>Cosh(Tan(x))</code>
   * becomes a tower of exponentials, on which the other stages grind; <code>Sinh(Log(x))</code> or
   * <code>Sin(1/x)</code> do not.
   */
  private static boolean hasTranscendentalArgument(IExpr fx, IExpr x) {
    return !fx.isFree(y -> (y.isTrigFunction() || y.isHyperbolicFunction()) && y.isAST1()
        && !y.first().isFree(z -> (z.isTrigFunction() || z.isHyperbolicFunction() || z.isExp())
            && !z.isFree(x, true), true),
        true);
  }

  /**
   * The integral of a product of hyperbolic and trigonometric functions of <code>x</code>, or
   * {@link F#NIL}. The hyperbolic functions are written as exponentials, the expanded sum is
   * integrated term by term and every real exponential <code>E^u</code> of the result is written
   * back as <code>Cosh(u)+Sinh(u)</code>.
   */
  private static IExpr integrateHyperbolicTimesTrig(IAST fx, IExpr x, EvalEngine engine) {
    if (!fx.isTimes() || !fx.isFree(y -> y.isExp() && !y.exponent().isFree(x), true)) {
      return F.NIL;
    }
    if (fx.isFree(y -> y.isHyperbolicFunction() && !y.isFree(x), true)
        || fx.isFree(y -> y.isTrigFunction() && !y.isFree(x), true)
        || hasTranscendentalArgument(fx, x)) {
      return F.NIL;
    }
    IExpr exponentials = fx.replaceAll(y -> y.isHyperbolicFunction() && !y.isFree(x)
        ? engine.evaluate(F.TrigToExp(y))
        : F.NIL);
    if (exponentials.isNIL()) {
      return F.NIL;
    }
    IExpr expanded = engine.evaluate(F.Expand(exponentials));
    if (!expanded.isFree(y -> y.isHyperbolicFunction() && !y.isFree(x), true)) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(F.Integrate(expanded, x));
    if (!result.isFree(S.Integrate, true) || !isFiniteAntiderivative(result)) {
      return F.NIL;
    }
    IExpr hyperbolic = result.replaceAll(y -> y.isExp() && !y.exponent().isFree(x)
        && y.exponent().isFree(z -> z.isComplex() || z.isComplexNumeric(), true)
            ? F.Plus(F.Cosh(y.exponent()), F.Sinh(y.exponent()))
            : F.NIL);
    if (hyperbolic.isNIL()) {
      return result;
    }
    IExpr antiderivative = engine.evaluate(F.Expand(hyperbolic));
    // over a common denominator only if one has parameters: (a*Sin(x)*Sinh(a*x)-...)/(1+a^2)
    return antiderivative.isFree(
        y -> y.isPower() && y.exponent().isNegative() && !y.base().isNumber(), true)
            ? antiderivative
            : engine.evaluate(F.Together(antiderivative));
  }

  /**
   * Runs one stage of the native integration cascade with messages suppressed.
   *
   * <p>
   * The cascade is a speculative search: a stage rewrites the integrand, evaluates the rewritten
   * form - often by re-entering {@link S#Integrate} - and returns {@link F#NIL} when that leads
   * nowhere, in which case the next stage or the Rubi rules take over. Messages emitted while such
   * an attempt is being explored describe an intermediate expression the caller never sees, so
   * printing them only produces noise.
   *
   * <p>
   * For example {@code Probability(x>1, Distributed(x, ExponentialDistribution(2/3)))} integrates
   * {@code Boole(x>1)*Piecewise({{2/(3*E^(2*x/3)),x>=0}},0)}. The derivative-divides stage
   * substitutes a dummy for the exponential and re-enters {@code Integrate}, whose Rubi utility
   * function {@code TrigSimplifyRecur} maps itself over the arguments of the {@code Piecewise} -
   * briefly making its first argument a function call instead of a list of pairs. That printed
   * about a dozen "not a list of pairs" messages per call, while the returned probability was
   * correct all along.
   *
   * <p>
   * <b>Note:</b> this deliberately hides genuine messages from these stages too. That is the right
   * trade for an attempt whose result is either discarded or verified by differentiating it back,
   * but it means a stage must never rely on a message to report a real problem. An explicitly
   * requested stage ({@code Integrate[f, x, Method -> "..."]}) is not run through here and stays
   * verbose.
   *
   * @param engine the evaluation engine, whose quiet mode is restored before returning
   * @param stage the stage to run
   * @see EvalEngine#withQuietMode(Supplier)
   */
  private static IExpr quietStage(final EvalEngine engine, final Supplier<IExpr> stage) {
    return engine.withQuietMode(stage);
  }

  /**
   * Parallel integration of the integrand as a whole: over a tower with one radical in it (the
   * larger budget) or over a tower of <code>Log, Exp, Tan</code> kernels alone, whose ansatz is
   * smaller.
   *
   * @return {@link F#NIL} if the integrand is no such tower or the stage has no answer in time
   */
  private static IExpr parallelIntegrationOfWhole(final IExpr fx, final IExpr x,
      final EvalEngine engine) {
    final long millis;
    final String step;
    if (RischNorman.isRadicalTower(fx, x)) {
      millis = Config.INTEGRATE_RISCH_NORMAN_RADICAL_TIMELIMIT_MILLIS;
      step = "parallel integration over a radical tower";
    } else if (EVAL_DEPTH.get() == 1 && RischNorman.isTranscendentalTower(fx, x)) {
      // only for the integral the user asked for: the rules and the stages hand many pieces of
      // it back to Integrate, and the ansatz of each would cost its budget once more
      millis = 2L * Config.INTEGRATE_RISCH_NORMAN_TIMELIMIT_MILLIS;
      step = "parallel integration over a tower of functions";
    } else {
      return F.NIL;
    }
    return quietStage(engine, fx, x, step,
        () -> IntegrateTimeBudget.runWithin(() -> RischNorman.integrate(fx, x, engine),
            MachineProfile.millis(millis)));
  }

  /**
   * Run one stage of the native algorithm cascade and, if it answered, say in the derivation which
   * method it was.
   *
   * <p>
   * These stages answer whole integrals in one go - a rational function is integrated by Hermite
   * reduction, not by a chain of rewrite rules - so there are no smaller steps to show. Naming the
   * method is what can honestly be said about them, and it is better than a derivation with nothing
   * in it at all.
   *
   * @param method how the algorithm is named in the sentence, for example "the rational function
   *        algorithm", or <code>null</code> for a stage which narrates itself
   */
  private static IExpr quietStage(final EvalEngine engine, final IExpr fx, final IExpr x,
      final String method, final Supplier<IExpr> stage) {
    IExpr result = engine.withQuietMode(stage);
    if (result.isPresent() && method != null && engine.isTraceLevel(StepLevel.RULE)) {
      engine.addTraceStep(F.Integrate(fx, x), result,
          F.List(S.Integrate, F.$str("Method"), F.$str(method)));
    }
    return result;
  }

  /**
   * Parse the {@code Method} option (option[1]) of {@code Integrate[f, x, Method -> "..."]} into a
   * canonical native-stage name, or {@code null} for {@code Automatic} (i.e. the normal cascade).
   */
  private static String parseIntegrateMethod(final IExpr[] option) {
    if (option.length < 2) {
      return null;
    }
    final IExpr methodOption = option[1];
    if (methodOption == null || methodOption == S.Automatic || methodOption.isList()) {
      return null;
    }
    String name = methodOption.toString();
    if (name.length() > 1 && name.charAt(0) == '"' && name.charAt(name.length() - 1) == '"') {
      name = name.substring(1, name.length() - 1);
    }
    return name;
  }

  /**
   * Force a single native integration stage selected by the {@code Method} option value. Used by
   * the {@code Integrate[f, x, Method -> "..."]} form and the per-method test suites. Returns the
   * stage's antiderivative, or {@link F#NIL} if the named stage does not apply or is unknown (the
   * caller then leaves the integral unevaluated rather than falling through to the Rubi rules).
   *
   * @param method canonical method name (never {@code "Automatic"})
   */
  private static IExpr integrateBySingleMethod(String method, IAST fx, IExpr x, EvalEngine engine) {
    switch (method) {
      case "Rational":
      case "BronsteinRational":
        return RationalIntegration.integrate(fx, x, engine);
      case "Table":
      case "CRCTable":
        return IntegralTable.integrate(fx, x, engine);
      case "RadicalSubstitution":
      case "LinearRadicals":
        return RadicalSubstitution.integrate(fx, x, engine);
      case "PolynomialRadicals":
        return PolynomialRadicalSubstitution.integrate(fx, x, engine);
      case "PerfectPowerRadicals":
        return PerfectPowerRadical.integrate(fx, x, engine);
      case "QuadraticRadicals":
        return QuadraticRadicalIntegration.integrate(fx, x, engine);
      case "QuadraticRadicalPolynomial":
        return QuadraticRadicalPolynomial.integrate(fx, x, engine);
      case "Chebyshev":
      case "Chebychev":
        return ChebyshevIntegration.integrate(fx, x, engine);
      case "DerivativeDivides":
        return DerivativeDivides.integrate(fx, x, engine);
      case "RischNorman":
        return RischNorman.integrate(fx, x, engine);
      case "Weierstrass":
      case "Jeffrey":
        return WeierstrassIntegration.integrate(fx, x, engine);
      case "RischTranscendental":
        return TranscendentalRisch.integrate(fx, x, engine);
      case "PrimitiveTower":
      case "RischPrimitive":
        return PrimitiveTowerIntegration.integrate(fx, x, engine);
      case "SurdRationalization":
      case "ConjugateRationalization":
        return SurdRationalization.integrate(fx, x, engine);
      case "LaurentPolynomialReduction":
        return LaurentSubstitution.integrate(fx, x, false, engine);
      case "RadicalDerivative":
        return RadicalDerivative.integrate(fx, x, engine);
      case "RootParametrization":
        return RootParametrization.integrate(fx, x, engine);
      case "SurdRadical":
        return SurdRadical.integrate(fx, x, engine);
      case "ProductPower":
      case "ProductOfPowers":
        return ProductPowerIntegration.integrate(fx, x, engine);
      case "Holonomic":
        return HolonomicIntegration.integrate(fx, x, engine);
      case "PolyLogLadder":
        return ExponentialPolyLogIntegration.integrate(fx, x, engine);
      case "Roach":
      case "MeijerG":
        return MeijerAntiderivative.integrate(fx, x, engine);
      default:
        // Unknown or not-yet-ported method name: leave the integral unevaluated.
        return F.NIL;
    }
  }

  // ====================================================================================
  // Natively integrates b * e^(kx) / x^m terms into ExpIntegralEi functions via recurrence
  // ====================================================================================
  private static IExpr integrateExpIntegral(IAST function, final IExpr xVar, EvalEngine engine) {
    IASTAppendable bTimes = F.TimesAlloc();
    IExpr n = F.C0;
    IExpr k = F.C0;

    IAST factors = function.isTimes() ? function : F.Times(function);

    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr arg = factors.get(i);
      if (arg.isFree(xVar)) {
        bTimes.append(arg);
      } else if (arg.equals(xVar)) {
        n = engine.evaluate(F.Plus(n, F.C1));
      } else if (arg.isPower() && arg.first().equals(xVar) && arg.second().isFree(xVar)) {
        n = engine.evaluate(F.Plus(n, arg.second()));
      } else if (arg.isExp()) {
        IExpr expArg = arg.second();
        IExpr kCoeff = engine.evaluate(F.Coefficient(expArg, xVar));
        IExpr rem = engine.evaluate(F.ExpandAll(F.Subtract(expArg, F.Times(kCoeff, xVar))));
        if (rem.isZero()) {
          k = engine.evaluate(F.Plus(k, kCoeff));
        } else if (rem.isFree(xVar)) {
          k = engine.evaluate(F.Plus(k, kCoeff));
          bTimes.append(F.Power(S.E, rem));
        } else {
          return F.NIL;
        }
      } else {
        return F.NIL;
      }
    }

    int nInt = n.toMachineInt();
    if (F.isNotPresent(nInt) || nInt >= 0) {
      return F.NIL;
    }
    if (k.isZero()) {
      return F.NIL;
    }

    IExpr b = bTimes.argSize() == 0 ? F.C1
        : (bTimes.argSize() == 1 ? bTimes.arg1() : engine.evaluate(bTimes));
    int m = -nInt;

    if (m == 1) {
      return engine.evaluate(F.Times(b, F.ExpIntegralEi(F.Times(k, xVar))));
    } else {
      // Loop to apply integration by parts:
      // Integral(E^(kx)/x^m) = -E^(kx)/((m-1) x^(m-1)) + k/(m-1) Integral(E^(kx)/x^(m-1))
      IASTAppendable plus = F.PlusAlloc(m);
      IExpr currentCoeff = b;

      for (int i = m; i > 1; i--) {
        IExpr termCoeff = engine.evaluate(F.Divide(currentCoeff, F.ZZ(1 - i)));
        IExpr term = F.Times(termCoeff, F.Exp(F.Times(k, xVar)), F.Power(xVar, F.ZZ(1 - i)));
        plus.append(term);

        currentCoeff = engine.evaluate(F.Divide(F.Times(currentCoeff, k), F.ZZ(i - 1)));
      }

      plus.append(F.Times(currentCoeff, F.ExpIntegralEi(F.Times(k, xVar))));
      return engine.evaluate(plus);
    }
  }

  /**
   * Integrates the given <code>function</code>, by analyzing, if its a multiplication with a
   * {@link S#Boole}. Example: <code>Integrate(Boole(condition)*f(x), {x,-Infinity,Infinity})</code>
   * 
   * @param function the function to integrate which will be analyzed for {@link S#Boole} function
   * @param xList the integration variable and the limits of integration, e.g. <code>{x,
   *        -Infinity,Infinity}</code>
   * @param useNIntegrate use {@link S#NIntegrate} instead of {@link S#Integrate}
   * @param engine the evaluation engine
   * @return the integrated function or {@link F#NIL} if no {@link S#Boole} function was found
   */
  public static IExpr integrateBooleTimesFxRegion(IExpr function, IAST xList, boolean useNIntegrate,
      final EvalEngine engine) {
    if (function.isAST(S.Boole, 2)) {
      // 1 * Boole(condition)
      function = F.Times(F.C1, function);
    }
    if (function.isTimes() //
        && xList.arg2().isNegativeInfinity() && xList.arg3().isInfinity()) {
      int index = function.indexOf(b -> b.isAST(S.Boole, 2));
      if (index > 0) {
        // Integrate(Boole(condition)*f(x), {x,-Infinity,Infinity})
        IExpr condition = ((IAST) function).get(index).first();
        IExpr x = xList.arg1();
        IExpr interval = IntervalDataSym.toIntervalData(condition, x, engine, false);

        if (interval.isIntervalData()) {
          if (interval.argSize() == 0) {
            return F.C0;
          }
          IExpr fx = ((IAST) function).removeAtCopy(index).oneIdentity1();
          IAST intervalData = (IAST) interval;
          IASTAppendable result = F.PlusAlloc(intervalData.argSize());
          for (int i = 1; i < intervalData.size(); i++) {
            IExpr arg = intervalData.get(i);
            if (!arg.isList4()) {
              return F.NIL;
            }
            IAST intervalList = withoutReality((IAST) arg);
            final IExpr integratedInterval;
            if (useNIntegrate) {
              integratedInterval = engine
                  .evaluate(F.NIntegrate(fx, F.List(x, intervalList.arg1(), intervalList.arg4()),
                      F.Rule(S.Method, "LegendreGauss")));
            } else {
              integratedInterval = engine
                  .evaluate(F.Integrate(fx, F.List(x, intervalList.arg1(), intervalList.arg4())));
            }
            if (integratedInterval.isSpecialsFree()) {
              result.append(
                  withinBounds(integratedInterval, intervalList.arg1(), intervalList.arg4(), engine));
            } else {
              return F.NIL;
            }
          }
          return result;
        }
      }
    }
    return F.NIL;
  }

  /** The interval with bounds which don't state that their parameters are real. */
  private static IAST withoutReality(IAST interval) {
    return interval.map(bound -> bound.isAST(S.ConditionalExpression, 3)
        && bound.second().isAST(S.Element, 3) && bound.second().second().equals(S.Reals)
            ? bound.first()
            : bound);
  }

  /**
   * The integral over <code>lower<=x<=upper</code>, which is <code>0</code> for parameters with
   * <code>lower>upper</code>.
   */
  private static IExpr withinBounds(IExpr integral, IExpr lower, IExpr upper, EvalEngine engine) {
    // the integral is 0 for equal bounds
    final IExpr ordered = engine.evaluate(F.Less(lower, upper));
    if (ordered.isTrue() || ordered.isFalse()) {
      return ordered.isTrue() ? integral : F.C0;
    }
    final IAST parameters = new VariablesSet(ordered).getVarList();
    final IExpr condition = parameters.argSize() == 1
        ? engine.evalQuiet(F.Reduce(ordered, parameters.arg1(), S.Reals))
        : ordered;
    return F.Piecewise(
        F.List(F.List(integral, condition.isFree(S.Reduce) ? condition : ordered)), F.C0);
  }

  /**
   * A rational function whose numerator and denominator with integer coefficients have a common
   * factor, divided through by it: <code>2*x/(-2+2*x)</code> is <code>x/(-1+x)</code>, whose
   * integral has no constant factor left over its terms, and <code>-x/(x-2*x^2)</code> is
   * <code>1/(-1+2*x)</code> - a negative constant numerator left over goes into the denominator.
   *
   * @return {@link F#NIL} if numerator and denominator have no common factor
   */
  private static IExpr withoutCommonFactor(final IAST function, final IExpr x,
      final EvalEngine engine) {
    final IExpr numerator = engine.evaluate(F.Numerator(function));
    final IExpr denominator = engine.evaluate(F.Denominator(function));
    if (!denominator.isPlus() || !numerator.isPolynomial(x) || !denominator.isPolynomial(x)
        || !hasIntegerCoefficients(numerator, x, engine)
        || !hasIntegerCoefficients(denominator, x, engine)) {
      return F.NIL;
    }
    final IExpr gcd = engine.evaluate(F.PolynomialGCD(numerator, denominator));
    if (gcd.isOne() || gcd.isMinusOne() || !gcd.isPolynomial(x)) {
      return F.NIL;
    }
    IExpr reducedNumerator =
        engine.evaluate(F.Expand(F.PolynomialQuotient(numerator, gcd, x)));
    IExpr reducedDenominator =
        engine.evaluate(F.Expand(F.PolynomialQuotient(denominator, gcd, x)));
    if (!gcd.isFree(x) && reducedNumerator.isNumber() && reducedNumerator.isNegative()) {
      reducedNumerator = reducedNumerator.negate();
      reducedDenominator = engine.evaluate(F.Expand(F.Negate(reducedDenominator)));
    }
    return engine.evaluate(F.Divide(reducedNumerator, reducedDenominator));
  }

  /**
   * A quick look at the factors before {@link #withoutCommonFactor}: numbers, polynomials in
   * <code>x</code> and integer powers of them, at least one of them with a negative exponent.
   */
  private static boolean isRationalProduct(final IAST product, final IExpr x) {
    boolean quotient = false;
    for (IExpr factor : product) {
      if (factor.isNumber()) {
        continue;
      }
      if (factor.isPower() && factor.exponent().isInteger()) {
        if (factor.exponent().isNegative()) {
          quotient = true;
        }
        factor = factor.base();
      }
      if (!factor.isPolynomial(x)) {
        return false;
      }
    }
    return quotient;
  }

  private static boolean hasIntegerCoefficients(final IExpr polynomial, final IExpr x,
      final EvalEngine engine) {
    final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, x));
    return coefficients.isList() && ((IAST) coefficients).forAll(c -> c.isInteger());
  }

  /**
   * <code>c/(a*x+b)</code> with rational numbers <code>a, b, c</code>: <code>c/a*Log(a*x+b)</code>
   * with the denominator as it is written, <code>1/(5-10*x)</code> gives
   * <code>-1/10*Log(5-10*x)</code>.
   *
   * @return {@link F#NIL} if the integrand is not of this form
   */
  private static IExpr integrateReciprocalLinear(final IAST function, final IExpr x,
      final EvalEngine engine) {
    IExpr c = F.C1;
    IExpr reciprocal = function;
    if (function.isTimes()) {
      if (!function.isAST2() || !function.arg1().isRational()) {
        return F.NIL;
      }
      c = function.arg1();
      reciprocal = function.arg2();
    }
    if (!reciprocal.isPower() || !reciprocal.exponent().isMinusOne()
        || !reciprocal.base().isPlus()) {
      return F.NIL;
    }
    final IExpr linear = reciprocal.base();
    if (!linear.isPolynomial(x)) {
      return F.NIL;
    }
    final IExpr coefficients = engine.evaluate(F.CoefficientList(linear, x));
    if (!coefficients.isList() || coefficients.argSize() != 2
        || !((IAST) coefficients).forAll(e -> e.isRational()) || coefficients.first().isZero()) {
      return F.NIL;
    }
    final IRational a = (IRational) coefficients.second();
    // the argument keeps its sign: a negated argument, as for -1/(5+3*x), would put a complex
    // constant into the results built from the integral, like solutions of differential equations
    return step(engine, function, x, F.Times(F.Divide(c, a), F.Log(linear)), "LinearDenominator",
        linear);
  }

  private static IExpr integrateTimesPower(final IAST function, final IExpr x) {
    final EvalEngine engine = EvalEngine.get();
    if (function.isTimes() && isRationalProduct(function, x)) {
      final IExpr reduced = withoutCommonFactor(function, x, engine);
      if (reduced.isPresent() && !reduced.equals(function)) {
        // Integrate(g*p/(g*q), x) -> Integrate(p/q, x)
        return step(engine, function, x, Integrate(reduced, x), "SharedContent", reduced);
      }
    }
    if (function.isTimes() || function.isPower()) {
      final IExpr logarithm = integrateReciprocalLinear(function, x, engine);
      if (logarithm.isPresent()) {
        return logarithm;
      }
    }
    if (function.isTimes()) {
      IAST[] temp = function.filter(arg -> arg.isFree(x));
      IExpr free = temp[0].oneIdentity1();
      if (!free.isOne()) {
        IExpr rest = temp[1].oneIdentity1();
        // Integrate(free_ * rest_,x_) -> free*Integrate(rest, x) /; FreeQ(free,x)
        return step(engine, function, x, Times(free, Integrate(rest, x)), "ConstantFactor", free);
      }
    }
    if (function.isPower()) {
      // base ^ exponent
      IExpr base = function.base();
      IExpr exponent = function.exponent();
      if (base.equals(x) && exponent.isFree(x)) {
        if (exponent.isMinusOne()) {
          // Integrate[ 1 / x_ , x_] -> Log[x]
          return step(engine, function, x, Log(x), "ReciprocalRule", x);
        }
        // Integrate[ x_ ^n_ , x_ ] -> x^(n+1)/(n+1) /; FreeQ[n, x]
        IExpr temp = Plus(F.C1, exponent);
        return step(engine, function, x, Divide(Power(x, temp), temp), "PowerRule", x, exponent);
      }
      if (exponent.equals(x) && base.isFree(x)) {
        if (base.isE()) {
          // E^x
          return step(engine, function, x, function, "ExponentialERule", x);
        }
        // a^x / Log(a)
        return step(engine, function, x, F.Divide(function, F.Log(base)), "ExponentialRule", base,
            x);
      }
    }
    return F.NIL;
  }

  /**
   * Announce one of the integration steps this class takes itself, and rewrite as before.
   *
   * <p>
   * These are the rules which answer the easy integrals before the Rubi rule set is ever asked -
   * the linearity of the integral, a constant factor moved out of it, the power rule. Without this
   * a derivation of <code>Integrate(3*x^2+2*x, x)</code> would have nothing at all to show, since
   * no Rubi rule fires.
   *
   * <p>
   * Nothing is built and nothing changes unless a derivation is being collected: with no listener
   * the rewritten expression is handed back untouched, exactly as the call sites did before.
   *
   * @param integrand what is being integrated
   * @param x the variable it is integrated over
   * @param rewritten what the rule rewrites the integral to
   * @param ruleKey names the sentence which explains the rule, in <code>i18n/en.json</code>
   * @param hints the further parts of that sentence
   */
  private static IExpr step(EvalEngine engine, IExpr integrand, IExpr x, IExpr rewritten,
      String ruleKey, IExpr... hints) {
    if (!engine.isTraceLevel(StepLevel.RULE)) {
      return rewritten;
    }
    IExpr[] listOfHints = new IExpr[hints.length + 2];
    listOfHints[0] = S.Integrate;
    listOfHints[1] = F.$str(ruleKey);
    System.arraycopy(hints, 0, listOfHints, 2, hints.length);
    return engine.addEvaluatedTraceStep(F.Integrate(integrand, x), rewritten, listOfHints);
  }

  /**
   * Try to integrate functions of the form <code>x^n * naryFunction(m*x)</code>.
   * 
   * @param naryFunction
   * @param x
   * @param n
   * @param m
   * @param p
   * 
   * @return {@link F#NIL} if no rule was found
   */
  private static IExpr integrateXPowNTimesFMTimesX(IAST naryFunction, final IExpr x, IExpr n,
      IExpr m, IExpr p) {
    int headID = naryFunction.headID();
    if (headID > ID.UNKNOWN) {
      final IAST list;
      if (p.isOne()) {
        if (n.isZero()) {
          list = F.f1(naryFunction.head(), x, m);
        } else {
          list = F.f2(naryFunction.head(), x, n, m);
        }
      } else {
        list = F.f3(naryFunction.head(), x, n, m, p);
      }
      if (naryFunction.argSize() > 1) {
        IASTAppendable appendableList = list.copyAppendable();
        appendableList.set(0, S.f4);
        appendableList.appendArgs(naryFunction.rest());
        return POWER_TIMES_FUNCTION_MATCHER.apply(appendableList);
      }
      return POWER_TIMES_FUNCTION_MATCHER.apply(list);
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(f(x), {x,a,b}) == Integrate(f(x)+f(a+b-x), {x,a,b})/2</code> for an integrand
   * with a factor <code>1/(c+E^h(x))</code>, <code>c &gt; 0</code>, whose exponential drops out of
   * <code>f(x)+f(a+b-x)</code>: <code>1/(1+E^x)+1/(1+E^(-x))</code> is <code>1</code>. The other
   * factors and <code>h</code> are sums and products of powers, sines and cosines, so that
   * <code>f</code> is bounded on the interval.
   *
   * @return {@link F#NIL} if the integrand is not of this form
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr integrateByReflection(IExpr f, IAST xList, EvalEngine engine) {
    final IExpr x = xList.arg1();
    final IExpr a = xList.arg2();
    final IExpr b = xList.arg3();
    if (a.isDirectedInfinity() || b.isDirectedInfinity() || !a.isRealResult() || !b.isRealResult()
        || !a.isFree(x) || !b.isFree(x)) {
      // on an infinite interval a bounded integrand need not be integrable
      return F.NIL;
    }
    boolean denominator = false;
    boolean singular = false;
    IASTAppendable others = F.TimesAlloc(f.isTimes() ? f.argSize() : 1);
    for (IExpr factor : f.isTimes() ? (IAST) f : F.List(f)) {
      if (isExponentialDenominator(factor, x)) {
        denominator = true;
        continue;
      }
      if (isSingularExponentialDenominator(factor, x)) {
        if (singular) {
          return F.NIL;
        }
        denominator = true;
        singular = true;
        continue;
      }
      if (!isBoundedFactor(factor, x)) {
        return F.NIL;
      }
      others.append(factor);
    }
    if (!denominator) {
      return F.NIL;
    }
    if (singular && !engine
        .evaluate(F.subst(others.oneIdentity1(), x, F.C0)).isZero()) {
      // 1/(1-E^(k*x)) has a pole at 0, which the other factors have to cancel
      return F.NIL;
    }
    IExpr reflected = F.subst(f, x, F.Subtract(F.Plus(a, b), x));
    IExpr sum = TimeLimits.callOrNil(engine,
        () -> engine.evaluate(F.Together(F.Plus(f, reflected))), MachineProfile.millis(2000L));
    if (sum.isNIL() || !sum.isFree(e -> e.isPower() && e.base().isE() && !e.exponent().isFree(x),
        true) || !isBoundedFactor(sum, x)) {
      return F.NIL;
    }
    IExpr value = engine.evaluate(F.Integrate(F.Times(F.C1D2, sum), F.List(x, a, b)));
    return value.isFree(S.Integrate) ? value : F.NIL;
  }

  /**
   * <code>Integrate(Cos(x)^2/(1+x^2), {x,0,Infinity})</code>: a power of a sine or cosine over a
   * denominator without real zeros, which grows at least like <code>x^2</code>, is the sum of the
   * integrals of the multiple angles.
   *
   * @return {@link F#NIL} if the integrand is not of this form
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr integrateByTrigReduction(IExpr f, IAST xList, EvalEngine engine) {
    final IExpr x = xList.arg1();
    if (!xList.arg3().isInfinity() || !(xList.arg2().isZero() || xList.arg2().isNegativeInfinity())
        || !f.isTimes()) {
      return F.NIL;
    }
    boolean trigPower = false;
    boolean denominator = false;
    for (IExpr factor : (IAST) f) {
      if (factor.isFree(x)) {
        continue;
      }
      if (factor.isPower() && (factor.base().isSin() || factor.base().isCos())
          && factor.exponent().toIntDefault() >= 2 && isLinearThroughOrigin(factor.base().first(), x)) {
        trigPower = true;
      } else if (!denominator && factor.isPower() && factor.exponent().isMinusOne()
          && isPositiveEvenPolynomial(factor.base(), x)) {
        denominator = true;
      } else {
        return F.NIL;
      }
    }
    if (!trigPower || !denominator) {
      return F.NIL;
    }
    IExpr reduced = engine.evaluate(F.unaryAST1(S.TrigReduce, f));
    if (reduced.equals(f) || reduced.has(e -> e.isPower() && (e.base().isSin() || e.base().isCos()),
        true)) {
      return F.NIL;
    }
    IExpr value = engine.evaluate(F.Integrate(reduced, xList));
    if (!value.isFree(S.Integrate)) {
      return F.NIL;
    }
    if (value.has(e -> e.isAST(S.Cosh, 2) || e.isAST(S.Sinh, 2), true)) {
      value = engine.evaluate(F.Expand(F.unaryAST1(S.TrigToExp, value)));
    }
    return value;
  }

  private static boolean isLinearThroughOrigin(IExpr u, IExpr x) {
    return u.equals(x) || (u.isTimes() && u.argSize() == 2 && u.first().isRational()
        && u.second().equals(x));
  }

  /** <code>c + a*x^2 + b*x^4 + ...</code> with positive numbers, a constant and a power of x. */
  private static boolean isPositiveEvenPolynomial(IExpr p, IExpr x) {
    if (!p.isPlus()) {
      return false;
    }
    boolean constant = false;
    for (IExpr term : (IAST) p) {
      if (term.isRational() && ((IRational) term).isPositive()) {
        constant = true;
        continue;
      }
      IExpr power = term;
      if (term.isTimes() && term.argSize() == 2 && term.first().isRational()
          && ((IRational) term.first()).isPositive()) {
        power = term.second();
      }
      if (!(power.isPower() && power.base().equals(x) && power.exponent().toIntDefault() >= 2
          && power.exponent().toIntDefault() % 2 == 0)) {
        return false;
      }
    }
    return constant;
  }

  /** <code>1/(1-E^(k*x))</code> with a number <code>k</code>, which has its pole at 0 only. */
  private static boolean isSingularExponentialDenominator(IExpr factor, IExpr x) {
    if (!factor.isPower() || !factor.exponent().isMinusOne()) {
      return false;
    }
    IExpr base = factor.base();
    if (!base.isPlus2() || !base.first().isOne() || !base.second().isTimes()
        || base.second().argSize() != 2 || !base.second().first().isMinusOne()) {
      return false;
    }
    IExpr exponential = base.second().second();
    if (!exponential.isPower() || !exponential.base().isE()) {
      return false;
    }
    IExpr h = exponential.exponent();
    return h.equals(x) || (h.isTimes() && h.argSize() == 2 && h.first().isRational()
        && h.second().equals(x));
  }

  /** <code>1/(c+E^h)^n</code> with a positive number <code>c</code> and a real <code>h</code>. */
  private static boolean isExponentialDenominator(IExpr factor, IExpr x) {
    if (!factor.isPower() || !factor.exponent().isInteger() || !factor.exponent().isNegative()) {
      return false;
    }
    IExpr base = factor.base();
    if (!base.isPlus2() || !base.first().isRational() || !base.first().isPositive()) {
      return false;
    }
    IExpr exponential = base.second();
    return exponential.isPower() && exponential.base().isE() && !exponential.exponent().isFree(x)
        && isBoundedFactor(exponential.exponent(), x);
  }

  /** Sums and products of numbers, symbols, non-negative integer powers, sines and cosines. */
  private static boolean isBoundedFactor(IExpr expr, IExpr x) {
    if (expr.isFree(x)) {
      return expr.isFree(e -> e.isComplex() || e == S.I || e.isDirectedInfinity(), true);
    }
    if (expr.equals(x)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(e -> isBoundedFactor(e, x));
    }
    if (expr.isPower()) {
      if (expr.base().isE()) {
        return isBoundedFactor(expr.exponent(), x);
      }
      return expr.exponent().isInteger() && expr.exponent().isPositive()
          && isBoundedFactor(expr.base(), x);
    }
    return (expr.isAST(S.Sin, 2) || expr.isAST(S.Cos, 2) || expr.isAST(S.Sinh, 2)
        || expr.isAST(S.Cosh, 2)) && isBoundedFactor(expr.first(), x);
  }

  /** Whether <code>expr</code> has a <code>Piecewise</code> with a condition depending on x. */
  private static boolean hasPiecewiseCondition(IExpr expr, IExpr x) {
    return expr.has(e -> e.isAST(S.Piecewise) && e.first().isList()
        && !((IAST) e.first()).forAll(row -> row.isList2() && row.second().isFree(x, true)), true);
  }

  private static IExpr integratePiecewise(int[] dim, final IAST piecewiseFunction,
      final IAST integrateFunction) {
    IAST list = (IAST) piecewiseFunction.arg1();
    if (list.size() > 1) {
      IASTAppendable listOfPiecewiseIntegrateFunctions = F.mapList(list, t -> {
        IASTMutable integrate = integrateFunction.setAtCopy(1, t.first());
        return F.list(integrate, t.second());
      });
      IASTMutable piecewise = piecewiseFunction.setAtCopy(1, listOfPiecewiseIntegrateFunctions);
      if (piecewiseFunction.size() > 2) {
        IASTMutable integrate = integrateFunction.setAtCopy(1, piecewiseFunction.arg2());
        piecewise.set(2, integrate);
      }
      return piecewise;
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(Sqrt((c+d*x)/(a+b*x)), x)</code> in the radical of the integrand:
   * <code>(a+b*x)*Sqrt(r)/b-(a*d-b*c)/(b^(3/2)*Sqrt(d))*ArcTanh(Sqrt(b)*Sqrt(r)/Sqrt(d))</code>
   * with <code>r == (c+d*x)/(a+b*x)</code>, and the <code>ArcTan</code> form of it where
   * <code>b*d &lt; 0</code>.
   * <p>
   * The rules split the root into the roots of numerator and denominator, and for
   * <code>b*c-a*d &lt; 0</code> they did it with the negated numerator:
   * <code>Sqrt((2+3*x)/(1+x))</code> came back with <code>Sqrt(-2-3*x)</code> and an
   * <code>ArcSin</code> of it - right, but in square roots of negative numbers where the integrand
   * is real, and not to be simplified back to the integrand after differentiation.
   *
   * @return {@link F#NIL} if the integrand is not of this form
   */
  /** The time for the ordinary integral when a principal value was asked for. */
  private static final long PRINCIPAL_VALUE_FALLBACK_SECONDS = 4L;

  /** The time for the holonomic ansatz of a product of Bessel or Airy functions. */
  private static final long HOLONOMIC_TIMELIMIT_MILLIS = 8000L;

  /**
   * The time for the substitution of a Laurent polynomial. It takes milliseconds, apart from an
   * answer with parameters and the first call, which may load the rules for a rational integral. The
   * rules need much longer for these integrands.
   */
  private static final long LAURENT_SUBSTITUTION_TIMELIMIT_MILLIS = 10000L;

  /** The time for the logarithms over the square root of a polynomial. */
  private static final long SQUARE_ROOT_LOG_TIMELIMIT_MILLIS = 3000L;

  /**
   * Replace every <code>Zeta(0, u)</code> with a <code>u</code> which depends on <code>x</code> by
   * its value <code>1/2-u</code>. The derivative <code>-s*Zeta(s+1, u)*u'</code> which the
   * integration rules use has no value at <code>s == 0</code>, the pole of <code>Zeta(1, u)</code>.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @return <code>F.NIL</code> if there is no such <code>Zeta(0, u)</code>
   */
  @AllowNIL
  private static IExpr zetaOfZeroAsPolynomial(IExpr integrand, IExpr x) {
    return integrand.replaceAll(z -> z.isAST(S.Zeta, 3) && z.first().isZero()
        && !z.second().isFree(x, true) ? F.Subtract(F.C1D2, z.second()) : F.NIL);
  }

  /**
   * <code>Integrate(c0*x^m*HypergeometricPFQ(a, b, c*x^k), x)</code> for a rational
   * <code>m != -1</code> and a rational <code>k &gt; 0</code>: the series integrated term by term
   * is <code>c0*x^(m+1)/(m+1)*HypergeometricPFQ(Append(a, (m+1)/k), Append(b, (m+1)/k+1),
   * c*x^k)</code>.
   *
   * @return the antiderivative or {@link F#NIL} if <code>fx</code> has not this shape
   */
  private static IExpr hypergeometricPower(IExpr fx, IExpr x, EvalEngine engine) {
    IExpr pfq = F.NIL;
    IExpr m = F.C0;
    final IASTAppendable constant = F.TimesAlloc(2);
    for (IExpr factor : fx.isTimes() ? (IAST) fx : F.list(fx)) {
      if (factor.isAST(S.HypergeometricPFQ, 4) && pfq.isNIL()) {
        pfq = factor;
      } else if (factor.equals(x)) {
        m = F.C1;
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isRational()) {
        m = factor.exponent();
      } else if (factor.isFree(x, true)) {
        constant.append(factor);
      } else {
        return F.NIL;
      }
    }
    if (pfq.isNIL() || m.isMinusOne() || !pfq.first().isList() || !pfq.second().isList()
        || !pfq.first().isFree(x, true) || !pfq.second().isFree(x, true)) {
      return F.NIL;
    }
    // the argument c*x^k
    final IExpr z = ((IAST) pfq).arg3();
    IExpr k = F.NIL;
    for (IExpr factor : z.isTimes() ? (IAST) z : F.list(z)) {
      if (factor.equals(x)) {
        k = k.isNIL() ? F.C1 : F.NIL;
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isRational()
          && factor.exponent().isPositive()) {
        k = k.isNIL() ? factor.exponent() : F.NIL;
      } else if (!factor.isFree(x, true)) {
        return F.NIL;
      }
    }
    if (k.isNIL()) {
      return F.NIL;
    }
    final IExpr m1 = m.inc();
    final IExpr s = engine.evaluate(F.Divide(m1, k));
    if (s.isInteger() && !s.isPositive()) {
      // the series has a term x^(-1): its integral is a logarithm
      return F.NIL;
    }
    final IAST a = ((IAST) pfq.first()).appendClone(s);
    final IAST b = ((IAST) pfq.second()).appendClone(engine.evaluate(F.Plus(s, F.C1)));
    return engine.evaluate(F.Times(constant.oneIdentity1(), F.Power(x, m1), F.Power(m1, F.CN1),
        F.HypergeometricPFQ(a, b, z)));
  }

  /** The time the two integrals of {@link #specialFunctionByParts} may take together. */
  private static final long SPECIAL_BY_PARTS_TIMELIMIT_MILLIS = 6000L;

  /** Whether <code>e</code> is a special function whose derivative is elementary. */
  private static boolean isPrimitiveSpecialFunction(IExpr e, IExpr x) {
    return (e.isAST(S.Erf, 2) || e.isAST(S.Erfc, 2) || e.isAST(S.Erfi, 2)
        || e.isAST(S.ExpIntegralEi, 2) || e.isAST(S.LogIntegral, 2)) && !e.first().isFree(x, true);
  }

  /**
   * <code>Integrate(K*S, x)</code> for a factor <code>S</code> which is <code>Erf, Erfc, Erfi,
   * ExpIntegralEi</code> or <code>LogIntegral</code> of an argument with <code>x</code>, and a
   * rest <code>K</code> without such functions whose antiderivative <code>V</code> is elementary:
   * <code>S*V - Integrate(V*D(S, x), x)</code>, where <code>D(S, x)</code> is elementary. For
   * <code>Log(x)*LogIntegral(x)</code> or <code>x*E^x*Erf(x)</code>.
   *
   * @return the antiderivative, or {@link F#NIL} if <code>fx</code> has not this shape or one of
   *         the two integrals is not found
   */
  private static IExpr specialFunctionByParts(IExpr fx, IExpr x, EvalEngine engine) {
    if (!fx.isTimes()) {
      return F.NIL;
    }
    IExpr special = F.NIL;
    final IASTAppendable rest = F.TimesAlloc(fx.argSize());
    for (IExpr factor : (IAST) fx) {
      if (special.isNIL() && isPrimitiveSpecialFunction(factor, x)) {
        special = factor;
      } else {
        rest.append(factor);
      }
    }
    if (special.isNIL()) {
      return F.NIL;
    }
    final IExpr k = rest.oneIdentity1();
    if (!k.isFree(e -> isPrimitiveSpecialFunction(e, x), true)) {
      return F.NIL;
    }
    final IExpr v = engine.evaluate(F.Integrate(k, x));
    if (!v.isFree(S.Integrate, true) || !v.isFree(e -> isPrimitiveSpecialFunction(e, x), true)
        || !v.isFree(e -> e.isAST(S.PolyLog) || e.isAST(S.RootSum), true)) {
      return F.NIL;
    }
    final IExpr product = engine.evaluate(F.Times(v, F.D(special, x)));
    IExpr w = engine.evaluate(F.Integrate(product, x));
    if (!w.isFree(S.Integrate, true) && !product.isFree(e -> e.isTrigFunction(), true)) {
      // Cos(x)*E^x/x: exponentials of complex multiples of x, whose integrals are Ei
      w = engine.evaluate(F.Integrate(engine.evaluate(F.Expand(F.TrigToExp(product))), x));
    }
    if (!w.isFree(S.Integrate, true)) {
      return F.NIL;
    }
    // the terms of a small W combine: ExpIntegralEi(2*Log(x))*(1-Log(x))+ExpIntegralEi(2*Log(x))*Log(x)
    final IExpr wTerms = w.leafCount() < 200 ? engine.evaluate(F.Expand(w)) : w;
    return engine.evaluate(F.Subtract(F.Times(special, v), wTerms));
  }

  /** The time the two integrals of {@link #logarithmByParts} may take together. */
  private static final long LOGARITHM_BY_PARTS_TIMELIMIT_MILLIS = 5000L;

  /**
   * <code>Integrate(K*L^n, x)</code> for <code>L = a+b*Log(u)</code> with a positive integer
   * <code>n</code>, where <code>K</code> and <code>u</code> are algebraic functions of
   * <code>x</code> and the antiderivative <code>V</code> of <code>K</code> is algebraic, too:
   * <code>V*L^n - Integrate(V*D(L^n, x), x)</code>. The integral left has the power
   * <code>n-1</code> of the logarithm, so it is algebraic for <code>n == 1</code>. For
   * <code>x*Sqrt(3+x)*Log(2+x)</code> or <code>x*Log(2+x^2)/Sqrt(3+x)</code>.
   *
   * @return the antiderivative, or {@link F#NIL} if <code>fx</code> has not this shape or one of
   *         the two integrals is not found
   */
  private static @AllowNIL IExpr logarithmByParts(IExpr fx, IExpr x, EvalEngine engine) {
    if (!fx.isTimes()) {
      return F.NIL;
    }
    IExpr logarithm = F.NIL;
    final IASTAppendable rest = F.TimesAlloc(fx.argSize());
    for (IExpr factor : (IAST) fx) {
      if (isAlgebraicFunction(factor, x)) {
        rest.append(factor);
      } else if (logarithm.isNIL() && isPowerOfLinearLogarithm(factor, x)) {
        logarithm = factor;
      } else {
        return F.NIL;
      }
    }
    if (logarithm.isNIL()) {
      return F.NIL;
    }
    final IExpr v = engine.evaluate(F.Integrate(rest.oneIdentity1(), x));
    if (!isAlgebraicFunction(v, x)) {
      return F.NIL;
    }
    final IExpr derivative = engine.evaluate(F.D(logarithm, x));
    final IExpr w;
    if (logarithm.isLog() || !v.isPlus()) {
      w = engine.evaluate(F.Integrate(engine.evaluate(F.Together(F.Times(v, derivative))), x));
    } else {
      // (3+x)^(3/2)*Log(2+x)/(2+x) has a rule, the terms of V over one denominator have none
      w = engine.evaluate(
          ((IAST) v).mapThread(term -> F.Integrate(F.Times(term, derivative), x)));
    }
    if (!w.isFree(S.Integrate, true) || !isFiniteAntiderivative(w) || containsRubiInternals(w)) {
      return F.NIL;
    }
    final IExpr result = engine.evaluate(F.Subtract(F.Times(v, logarithm), w));
    return AntiderivativeCheck.contradicts(result, fx, x, engine) ? F.NIL : result;
  }

  /** Whether <code>f</code> is <code>(a+b*Log(u))^n</code>, see {@link #logarithmByParts}. */
  private static boolean isPowerOfLinearLogarithm(IExpr f, IExpr x) {
    if (f.isPower()) {
      return f.exponent().isInteger() && f.exponent().isPositive()
          && isPowerOfLinearLogarithm(f.base(), x);
    }
    if (f.isPlus() || f.isTimes()) {
      // exactly one argument holds x
      IExpr dependent = F.NIL;
      for (IExpr arg : (IAST) f) {
        if (!arg.isFree(x, true)) {
          if (dependent.isPresent()) {
            return false;
          }
          dependent = arg;
        }
      }
      return dependent.isPresent() && !dependent.isPower()
          && isPowerOfLinearLogarithm(dependent, x);
    }
    return f.isLog() && isAlgebraicFunction(f.first(), x);
  }

  /**
   * Whether <code>f</code> is built from <code>x</code> and expressions free of <code>x</code> by
   * sums, products and powers with rational exponents.
   */
  private static boolean isAlgebraicFunction(IExpr f, IExpr x) {
    if (f.isFree(x, true) || f.equals(x)) {
      return true;
    }
    if (f.isPower()) {
      return f.exponent().isRational() && isAlgebraicFunction(f.base(), x);
    }
    return (f.isPlus() || f.isTimes())
        && ((IAST) f).forAll(arg -> isAlgebraicFunction(arg, x));
  }

  /** The time of the Meijer G antiderivative stage. */
  private static final long MEIJER_ANTIDERIVATIVE_TIMELIMIT_MILLIS = 5000L;

  /** The time for the partial fractions in an exponential and their polylogarithm ladder. */
  private static final long POLYLOG_LADDER_TIMELIMIT_MILLIS = 8000L;

  /** The time for the Euler substitution of a conic under a root and the integral it leaves. */
  private static final long NESTED_ROOT_TIMELIMIT_MILLIS = 10000L;

  /** Time limit for an integral with the root of a perfect power written without the power. */
  private static final long PERFECT_POWER_TIMELIMIT_MILLIS = 10_000L;

  /**
   * The Cauchy principal value of <code>Integrate(f, {x, a, b})</code> from an antiderivative
   * <code>F</code> and the real poles <code>p</code> of <code>f</code> inside of
   * <code>(a, b)</code>:
   *
   * <pre>
   * F(b) - F(a) + Sum(Limit(F(p - e) - F(p + e), e -&gt; 0, Direction -&gt; "FromAbove"))
   * </pre>
   *
   * The values at the limits of integration are limits too, so that infinite limits are allowed.
   * Over the whole line it is the limit of the integrals from <code>-r</code> to <code>r</code>.
   * The position of a symbolic pole is decided with the assumptions.
   *
   * @return {@link F#NIL} if there is no pole inside of a range which isn't the whole line, a pole
   *         is at a limit of integration, its position isn't known, or one of the limits does not
   *         exist
   */
  private static IExpr principalValueByAntiderivative(IExpr f, IAST xList, IExpr assumptions,
      EvalEngine engine) {
    final IExpr x = xList.arg1();
    final IExpr lower = xList.arg2();
    final IExpr upper = xList.arg3();
    if (!x.isSymbol()) {
      return F.NIL;
    }
    try {
      IAST poles = realPolesInside(f, x, lower, upper, assumptions, engine);
      final boolean wholeLine = lower.isNegativeInfinity() && upper.isInfinity();
      if (poles.isNIL() || (poles.argSize() == 0 && !wholeLine)) {
        return F.NIL;
      }
      IExpr antiderivative = IntegrateTimeBudget.runWithin(
          () -> engine.evalQuiet(F.Integrate(f, x)),
          MachineProfile.seconds(PRINCIPAL_VALUE_FALLBACK_SECONDS) * 1000L);
      if (antiderivative.isNIL() || !antiderivative.isFree(S.Integrate, true)) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(poles.argSize() + 2);
      IExpr atUpper = engine.evalQuiet(F.Limit(antiderivative, F.Rule(x, upper),
          F.Rule(S.Direction, F.stringx("FromBelow"))));
      IExpr atLower = engine.evalQuiet(F.Limit(antiderivative, F.Rule(x, lower),
          F.Rule(S.Direction, F.stringx("FromAbove"))));
      if (isFiniteLimit(atUpper) && isFiniteLimit(atLower)) {
        sum.append(atUpper);
        sum.append(F.Negate(atLower));
      } else if (wholeLine) {
        ISymbol r = F.Dummy("r");
        IExpr symmetric = engine.evalQuiet(F.Limit(
            F.Subtract(F.subst(antiderivative, x, r), F.subst(antiderivative, x, F.Negate(r))),
            F.Rule(r, F.CInfinity)));
        if (symmetric.isInfinity() || symmetric.isNegativeInfinity()) {
          // Integral of `1` does not converge on `2`.
          return Errors.printMessage(S.Integrate, "idiv", F.List(f, F.List(lower, upper)), engine);
        }
        if (!isFiniteLimit(symmetric)) {
          return F.NIL;
        }
        sum.append(symmetric);
      } else {
        return F.NIL;
      }
      ISymbol e = F.Dummy("e");
      for (IExpr p : poles) {
        // LogIntegral(1+u) is EulerGamma + Log(Abs(u)) + u/2 - u^2/24 + O(u^3)
        final IExpr nearPole = F.subst(antiderivative, y -> {
          if (y.isAST(S.LogIntegral, 2) && engine.evaluate(F.subst(y.first(), x, p)).isOne()) {
            IExpr u = F.Subtract(y.first(), F.C1);
            return F.Plus(S.EulerGamma, F.Times(F.C1D2, F.Log(F.Sqr(u))), F.Times(F.C1D2, u),
                F.Times(F.QQ(-1, 24), F.Sqr(u)));
          }
          return F.NIL;
        });
        IExpr jump = engine.evalQuiet(F.Subtract(F.subst(nearPole, x, F.Subtract(p, e)),
            F.subst(nearPole, x, F.Plus(p, e))));
        IExpr limit = engine.evalQuiet(
            F.Limit(jump, F.Rule(e, F.C0), F.Rule(S.Direction, F.stringx("FromAbove"))));
        if (!isFiniteLimit(limit)) {
          return F.NIL;
        }
        sum.append(limit);
      }
      IExpr realParts = engine.evaluate(F.Refine(F.subst(engine.evaluate(sum),
          y -> onBranchCut(y, assumptions, engine)), assumptions));
      IExpr value = engine.evaluate(F.Simplify(realParts, assumptions));
      if (!isFiniteLimit(value)) {
        return F.NIL;
      }
      if (f.isFree(y -> y.isComplex() || y.isComplexNumeric() || y == S.I, true)
          && !value.isFree(y -> y.isComplex() || y.isComplexNumeric() || y == S.I, true)
          && !engine.evaluate(F.Refine(F.Im(value), assumptions)).isZero()) {
        // a real integrand has a real principal value: a branch of the antiderivative was missed
        return F.NIL;
      }
      return value;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * <code>Log(u)</code> and <code>CosIntegral(u)</code> for a negative <code>u</code> and
   * <code>ArcTanh(u)</code> for <code>Abs(u) &gt; 1</code>, written as a real function and a
   * multiple of <code>I*Pi</code>. In a principal value the imaginary parts cancel out.
   *
   * @return {@link F#NIL} for another function or if the place of <code>u</code> isn't known
   */
  private static @AllowNIL IExpr onBranchCut(IExpr function, IExpr assumptions,
      EvalEngine engine) {
    if (!function.isAST1()) {
      return F.NIL;
    }
    final IExpr u = function.first();
    switch (function.headID()) {
      case ID.Log:
      case ID.CosIntegral:
        if (isAssumed(F.Less(u, F.C0), assumptions, engine)) {
          return F.Plus(F.unaryAST1(function.head(), engine.evaluate(F.Expand(F.Negate(u)))),
              F.Times(F.CI, S.Pi));
        }
        return F.NIL;
      case ID.ArcTanh:
        final IExpr reciprocal = engine.evaluate(F.Divide(F.C1, u));
        final int sign = isAssumed(F.Less(F.C0, reciprocal), assumptions, engine)
            && isAssumed(F.Less(reciprocal, F.C1), assumptions, engine)
                ? 1
                : isAssumed(F.Less(reciprocal, F.C0), assumptions, engine)
                    && isAssumed(F.Less(F.CN1, reciprocal), assumptions, engine) ? -1 : 0;
        if (sign == 0) {
          return F.NIL;
        }
        return F.Plus(F.ArcTanh(reciprocal), F.Times(F.ZZ(-sign), F.C1D2, F.CI, S.Pi));
      default:
        return F.NIL;
    }
  }

  private static boolean isAssumed(IExpr condition, IExpr assumptions, EvalEngine engine) {
    return engine.evaluate(F.Refine(condition, assumptions)).isTrue();
  }

  /** <code>Cos(u)</code> for <code>Tan(u), Sec(u)</code>, <code>Sin(u)</code> for <code>Cot(u), Csc(u)</code>. */
  private static void collectTrigPoleFactors(IExpr expr, IExpr x, IASTAppendable factors) {
    if (!expr.isAST() || expr.isFree(x)) {
      return;
    }
    if (expr.isAST1()) {
      IExpr u = expr.first();
      IExpr factor = F.NIL;
      switch (expr.headID()) {
        case ID.Tan:
        case ID.Sec:
          factor = F.Cos(u);
          break;
        case ID.Cot:
        case ID.Csc:
          factor = F.Sin(u);
          break;
        default:
          break;
      }
      if (factor.isPresent() && !factors.contains(factor)) {
        factors.append(factor);
      }
    }
    for (IExpr arg : (IAST) expr) {
      collectTrigPoleFactors(arg, x, factors);
    }
  }

  private static boolean isFiniteLimit(IExpr value) {
    // a Limit which ran out of time answers $Aborted
    return value.isPresent() && value.isFree(S.Limit, true) && value.isFree(S.$Aborted, true)
        && value.isIndeterminateFree() && value.isFree(S.Derivative, true)
        && value.isFree(y -> y.isDirectedInfinity() || y.isConditionalExpression(), true);
  }

  /**
   * The real poles of <code>f</code> strictly inside of <code>(lower, upper)</code>: the zeros of
   * the denominator, with <code>Tan, Cot, Sec, Csc</code> written by <code>Sin</code> and
   * <code>Cos</code>.
   *
   * @return {@link F#NIL} if the poles can't be determined, a pole is at a limit of integration
   *         or the position of a pole isn't decided
   */
  private static IAST realPolesInside(IExpr f, IExpr x, IExpr lower, IExpr upper,
      IExpr assumptions, EvalEngine engine) {
    IExpr sinCos = F.subst(f, y -> {
      if (y.isAST1() && !y.isFree(x)) {
        IExpr u = y.first();
        switch (y.headID()) {
          case ID.Tan:
            return F.Divide(F.Sin(u), F.Cos(u));
          case ID.Cot:
            return F.Divide(F.Cos(u), F.Sin(u));
          case ID.Sec:
            return F.Power(F.Cos(u), F.CN1);
          case ID.Csc:
            return F.Power(F.Sin(u), F.CN1);
          default:
            break;
        }
      }
      return F.NIL;
    });
    // the zeros of Cos(u) and Sin(u) of the reciprocal trigonometric functions are collected
    // separately: Sin(u)/Cos(u) evaluates back to Tan(u), which has no denominator
    IASTAppendable zeroFactors = F.TimesAlloc(4);
    collectTrigPoleFactors(f, x, zeroFactors);
    IExpr denominator = engine.evaluate(F.Times(
        engine.evaluate(F.Denominator(engine.evaluate(F.Together(sinCos)))), zeroFactors));
    if (denominator.isFree(x)) {
      return F.CEmptyList;
    }
    // the place of a symbolic pole is compared with the limits below, with the assumptions
    final boolean numericLimits = lower.isNumericFunction(true) && upper.isNumericFunction(true)
        && F.subst(denominator, x, F.C1D2).isNumericFunction(true);
    IASTAppendable constraints = F.ListAlloc();
    constraints.append(F.Equal(denominator, F.C0));
    if (numericLimits) {
      // the solutions of trigonometric equations come in families, which are cut off here
      if (!lower.isNegativeInfinity()) {
        constraints.append(F.Less(lower, x));
      }
      if (!upper.isInfinity()) {
        constraints.append(F.Less(x, upper));
      }
    }
    // without the domain Reals: a symbolic zero like x == a is real by the assumptions, which
    // the real solver does not see
    IExpr solved = numericLimits ? engine.evalQuiet(F.SolveDistinct(constraints, x, S.Reals))
        : engine.evalQuiet(F.SolveDistinct(constraints, x));
    if (!solved.isList() && numericLimits) {
      solved = engine.evalQuiet(F.Solve(constraints, x, S.Reals));
    }
    if (!solved.isList()) {
      return F.NIL;
    }
    IASTAppendable poles = F.ListAlloc();
    for (IExpr solution : (IAST) solved) {
      if (!solution.isList() || ((IAST) solution).argSize() != 1
          || !solution.first().isRuleAST()) {
        return F.NIL;
      }
      IExpr p = solution.first().second();
      if (!p.isFree(x) || p.has(y -> y.isAST(S.C, 2), true) || !p.isFree(S.ConditionalExpression)) {
        return F.NIL;
      }
      if (!p.isRealResult()
          && !engine.evaluate(F.Refine(F.Element(p, S.Reals), assumptions)).isTrue()) {
        if (p.isNumericFunction(true) && !engine.evaluate(F.Im(p)).isZero()) {
          // a complex pole is not on the path
          continue;
        }
        return F.NIL;
      }
      // a pole at a limit of integration has no principal value
      if (engine.evalTrue(F.Equal(p, lower)) || engine.evalTrue(F.Equal(p, upper))) {
        return F.NIL;
      }
      IExpr below = engine.evaluate(F.Refine(F.Less(lower, p), assumptions));
      IExpr above = engine.evaluate(F.Refine(F.Less(p, upper), assumptions));
      if (below.isFalse() || above.isFalse()) {
        continue;
      }
      if (!below.isTrue() || !above.isTrue()) {
        return F.NIL;
      }
      if (!poles.contains(p)) {
        poles.append(p);
      }
    }
    return poles;
  }

  /**
   * <code>Integrate(g(x)*UnitStep(p*x+q), x)</code> for a number <code>p</code>: with an
   * antiderivative <code>G</code> of <code>g</code> and the break point <code>x0 = -q/p</code> this
   * is <code>UnitStep(p*x+q)*(G(x)-G(x0))</code>, which is continuous at the break point. The same
   * holds for <code>HeavisideTheta</code>.
   *
   * @return {@link F#NIL} if the integrand is not of this form or <code>g</code> has no
   *         antiderivative
   */
  private static IExpr integrateStep(IAST fx, IExpr x, EvalEngine engine) {
    IExpr step = F.NIL;
    IExpr g = F.C1;
    if (isLinearStep(fx, x)) {
      step = fx;
    } else if (fx.isTimes()) {
      int index = -1;
      for (int i = 1; i < fx.size(); i++) {
        IExpr factor = fx.get(i);
        if (isLinearStep(factor, x)) {
          if (index > 0) {
            return F.NIL;
          }
          index = i;
        } else if (factor.has(e -> e.isAST(S.UnitStep) || e.isAST(S.HeavisideTheta), true)) {
          return F.NIL;
        }
      }
      if (index < 0) {
        return F.NIL;
      }
      step = fx.get(index);
      g = fx.removeAtCopy(index).oneIdentity1();
    }
    if (step.isNIL()) {
      return F.NIL;
    }
    IExpr u = step.first();
    IExpr slope = engine.evaluate(F.D(u, x));
    IExpr breakPoint = engine.evaluate(F.Divide(F.Negate(F.subst(u, x, F.C0)), slope));
    IExpr antiderivative = g.isOne() ? x : engine.evaluate(F.Integrate(g, x));
    if (!antiderivative.isFree(S.Integrate, true)) {
      return F.NIL;
    }
    IExpr atBreakPoint = engine.evaluate(F.subst(antiderivative, x, breakPoint));
    if (!atBreakPoint.isFreeOfInfinityOrIndeterminate()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(step, F.Subtract(antiderivative, atBreakPoint)));
  }

  /** <code>UnitStep(p*x+q)</code> or <code>HeavisideTheta(p*x+q)</code> with a number p != 0. */
  private static boolean isLinearStep(IExpr expr, IExpr x) {
    if ((expr.isAST(S.UnitStep, 2) || expr.isAST(S.HeavisideTheta, 2)) && !expr.isFree(x)) {
      IExpr u = expr.first();
      if (u.isPolynomial(x)) {
        IExpr slope = EvalEngine.get().evaluate(F.D(u, x));
        return slope.isNumber() && !slope.isZero() && slope.isReal();
      }
    }
    return false;
  }

  /**
   * <code>Integrate(StruveH(1, a*x), x) == 2*x/Pi - StruveH(0, a*x)/a</code> and
   * <code>Integrate(StruveH(0, a*x), x) ==
   * a*x^2*HypergeometricPFQ({1,1}, {3/2,3/2,2}, -a^2*x^2/4)/Pi</code>.
   */
  private static IExpr integrateStruveH(IAST fx, IExpr x, EvalEngine engine) {
    if (!fx.isAST(S.StruveH, 3) || !fx.arg2().isPolynomialOfMaxDegree(x, 1)) {
      return F.NIL;
    }
    IExpr a = engine.evaluate(F.Coefficient(fx.arg2(), x, F.C1));
    if (a.isZero() || !a.isFree(x) || !engine.evaluate(F.Coefficient(fx.arg2(), x, F.C0)).isZero()) {
      return F.NIL;
    }
    if (fx.arg1().isOne()) {
      return engine.evaluate(F.Subtract(F.Times(F.C2, x, F.Power(S.Pi, F.CN1)),
          F.Divide(F.StruveH(F.C0, fx.arg2()), a)));
    }
    if (fx.arg1().isZero()) {
      return engine.evaluate(F.Times(a, F.Sqr(x), F.Power(S.Pi, F.CN1),
          F.HypergeometricPFQ(F.List(F.C1, F.C1), F.List(F.QQ(3, 2), F.QQ(3, 2), F.C2),
              F.Times(F.CN1D4, F.Sqr(a), F.Sqr(x)))));
    }
    return F.NIL;
  }

  /** Whether a complex number is written somewhere in <code>expr</code>. */
  private static boolean hasComplexNumber(IExpr expr) {
    return !expr.isFree(e -> e.isComplex() || e.isComplexNumeric(), false);
  }

  /**
   * <code>(1+x)^2/Sqrt(4+x^2)</code>: a polynomial, written as a power or a product of sums, over
   * the root of a quadratic. The polynomial is expanded and its monomials are integrated one by
   * one, which gives a real antiderivative where the rules factor the quadratic over the complex
   * numbers for the unexpanded product. Only used where the rules gave such an answer: their
   * antiderivative of the product is the shorter one wherever it is real.
   *
   * @return {@link F#NIL} if <code>fx</code> has not this form, or a monomial is not integrated
   */
  private static IExpr polynomialOverRootTermwise(IAST fx, IExpr x, EvalEngine engine) {
    if (!fx.isTimes() || hasComplexNumber(fx)) {
      return F.NIL;
    }
    IExpr root = F.NIL;
    IASTAppendable polynomial = F.TimesAlloc(fx.argSize());
    boolean powerOfSum = false;
    int sums = 0;
    for (int i = 1; i <= fx.argSize(); i++) {
      IExpr factor = fx.get(i);
      if (factor.isPower() && factor.exponent().isFraction() && factor.exponent().isNegative()
          && ((org.matheclipse.core.interfaces.IFraction) factor.exponent()).denominator()
              .equals(F.C2)
          && factor.base().isPolynomialOfMaxDegree(x, 2) && !factor.base().isFree(x)) {
        if (root.isPresent()) {
          return F.NIL;
        }
        root = factor;
      } else {
        if (!factor.isFree(x)) {
          if (factor.isPlus()) {
            sums++;
          } else if (factor.isPower() && factor.base().isPlus()) {
            powerOfSum = true;
          }
        }
        polynomial.append(factor);
      }
    }
    if (root.isNIL() || (!powerOfSum && sums < 2)) {
      // a monomial or one sum over the root is left to the rules, which spread a sum out
      return F.NIL;
    }
    IExpr expanded = engine.evaluate(F.Expand(polynomial.oneIdentity1()));
    if (!expanded.isPlus() || !expanded.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    final IExpr radical = root;
    IExpr termwise = engine.evaluate(((IAST) expanded).map(S.Plus,
        term -> F.Integrate(F.Times(term, radical), x)));
    return termwise.isFree(S.Integrate, true) && !hasComplexNumber(termwise) ? termwise : F.NIL;
  }

  private static IExpr integrateSqrtOfLinearQuotient(IAST fx, IExpr x, EvalEngine engine) {
    if (!fx.isSqrt() || !fx.base().isTimes()) {
      return F.NIL;
    }
    final IExpr quotient = fx.base();
    IExpr numerator = engine.evaluate(F.Numerator(quotient));
    IExpr denominator = engine.evaluate(F.Denominator(quotient));
    if (!numerator.isPolynomialOfMaxDegree(x, 1) || !denominator.isPolynomialOfMaxDegree(x, 1)) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Coefficient(numerator, x, F.C0));
    IExpr d = engine.evaluate(F.Coefficient(numerator, x, F.C1));
    IExpr a = engine.evaluate(F.Coefficient(denominator, x, F.C0));
    IExpr b = engine.evaluate(F.Coefficient(denominator, x, F.C1));
    if (b.isZero() || d.isZero() || !a.isFree(x) || !b.isFree(x) || !c.isFree(x) || !d.isFree(x)) {
      return F.NIL;
    }
    if (b.isNegativeResult()) {
      // the same quotient with a positive b
      a = a.negate();
      b = b.negate();
      c = c.negate();
      d = d.negate();
    }
    IExpr k = engine.evaluate(F.Expand(F.Subtract(F.Times(a, d), F.Times(b, c))));
    if (k.isZero()) {
      return F.NIL;
    }
    IExpr first = F.Times(F.Plus(a, F.Times(b, x)), fx, F.Power(b, F.CN1));
    IExpr second;
    if (d.isNegativeResult()) {
      // ArcTanh(z/(I*s))/(I*s) == -ArcTan(z/s)/s
      IExpr s2 = d.negate();
      second = F.Times(k, F.Power(b, F.CN3D2), F.Power(s2, F.CN1D2),
          F.ArcTan(F.Times(F.Sqrt(F.Divide(b, s2)), fx)));
    } else if (b.isRational() && d.isRational()) {
      second = F.Times(F.CN1, k, F.Power(b, F.CN3D2), F.Power(d, F.CN1D2),
          F.ArcTanh(F.Times(F.Sqrt(F.Divide(b, d)), fx)));
    } else {
      second = F.Times(F.CN1, k, F.Power(b, F.CN3D2), F.Power(d, F.CN1D2),
          F.ArcTanh(F.Times(F.Sqrt(b), F.Power(d, F.CN1D2), fx)));
    }
    return engine.evaluate(F.Plus(first, second));
  }

  /**
   * Integrate forms of <code>Abs()</code> or <code>Abs()^n</code> with <code>n</code> integer.
   *
   * <p>
   * Every returned antiderivative is real and continuous through the roots of the
   * <code>Abs()</code> argument (the integrand is locally integrable there), so the results stay
   * valid for definite integration by the fundamental theorem of calculus.
   *
   * @param function the integrand
   * @param x the integration variable, assumed to be an element of the reals
   * @return the antiderivative, {@link S#Undefined} as a marker that ends the integration cascade
   *         (the integral is then left unevaluated), or {@link F#NIL} if this method does not apply
   */
  private static IExpr integrateAbs(IAST function, final IExpr x) {
    if (function.isAST1() && function.first().equals(x)) {
      IExpr head = function.head();
      if (head == S.RealAbs) {
        return F.Times(F.C1D2, x, F.RealAbs(x));
      } else if (head == S.RealSign) {
        return F.RealAbs(x);
      }
    }

    if (x.isRealResult()) {
      if (function.isAbs()) {
        // Abs(l0 + l1 * x^exp)
        IExpr[] lin = function.arg1().linearPower(x);
        if (lin != null && !lin[1].isZero() && lin[0].isRealResult() && lin[1].isRealResult()
            && lin[2].isInteger()) {
          IExpr l0 = lin[0];
          IExpr l1 = lin[1];
          IInteger exp = (IInteger) lin[2];
          if (exp.isOne()) {
            // u*Abs(u)/(2*l1) with u = l0+l1*x is the antiderivative of Abs(u) which is
            // continuous through the root of u
            IExpr u = F.Plus(l0, F.Times(l1, x));
            return F.Divide(F.Times(u, F.Abs(u)), F.Times(F.C2, l1));
          }
          if (exp.isEven()) {
            // x^exp >= 0 everywhere (x != 0 for negative exp), so l0 + l1*x^exp is sign-definite
            // exactly when l0 and l1 have the same sign - only then may Abs() be dropped
            IInteger expP1 = exp.inc();
            IExpr dropped =
                F.Plus(F.Times(l0, x), F.Times(F.Power(expP1, F.CN1), l1, F.Power(x, expP1)));
            if (l0.isNonNegativeResult() && l1.isNonNegativeResult()) {
              return dropped;
            }
            if (l0.isNonPositiveResult() && l1.isNonPositiveResult()) {
              return F.Negate(dropped);
            }
          } else if (exp.isMinusOne()) {
            IExpr temp = integrateAbsLinearOverX(l0, l1, x);
            if (temp.isPresent()) {
              return temp;
            }
          }
        }
      } else if (function.isPower() && function.base().isAbs() && function.exponent().isInteger()) {
        // Abs(l0 + l1 * x) ^ exp
        IAST abs = (IAST) function.base();
        IExpr[] lin = abs.arg1().linear(x);
        if (lin != null && !lin[1].isZero() && lin[0].isRealResult() && lin[1].isRealResult()) {
          IExpr l0 = lin[0];
          IExpr l1 = lin[1];
          IInteger exp = (IInteger) function.exponent();
          IInteger expP1 = exp.inc();
          IExpr u = F.Plus(l0, F.Times(l1, x));
          if (exp.isMinusOne()) {
            // Sign(u)*Log(Abs(u))/l1 - the root of u is a non-integrable singularity, the
            // antiderivative is valid on each side of it
            return F.Divide(F.Times(F.Sign(u), F.Log(F.Abs(u))), l1);
          }
          if (exp.isEven()) {
            // Abs(u)^exp == u^exp for even integer exponents
            return F.Divide(F.Power(u, expP1), F.Times(expP1, l1));
          }
          // odd exp != -1: u^exp*Abs(u)/((exp+1)*l1) == Abs(u)^exp*u/((exp+1)*l1), continuous
          // through the root of u for positive exp
          return F.Divide(F.Times(F.Power(u, exp), F.Abs(u)), F.Times(expP1, l1));
        }
      }
    }
    if (function.isAbs() || (function.isPower() && function.base().isAbs())) {
      return S.Undefined;
    }
    return F.NIL;
  }

  /**
   * Antiderivative of <code>Abs(l0 + l1/x)</code> for real <code>x</code>, currently only when
   * <code>l0</code> and <code>l1</code> are both positive or both negative (otherwise
   * {@link F#NIL}).
   *
   * <p>
   * With <code>p0 = Abs(l0), p1 = Abs(l1)</code> the integrand equals <code>Abs(p0 + p1/x)</code>,
   * which changes sign at its root <code>r = -p1/p0 &lt; 0</code> and has a non-integrable pole at
   * <code>x = 0</code>. With the primitive <code>P(x) = p0*x + p1*Log(Abs(x))</code> of
   * <code>p0 + p1/x</code>, the antiderivative is <code>P</code> outside of <code>(r, 0)</code> and
   * <code>2*P(r) - P</code> inside - real, and continuous at <code>r</code>.
   */
  private static IExpr integrateAbsLinearOverX(IExpr l0, IExpr l1, IExpr x) {
    final IExpr p0, p1;
    if (l0.isPositiveResult() && l1.isPositiveResult()) {
      p0 = l0;
      p1 = l1;
    } else if (l0.isNegativeResult() && l1.isNegativeResult()) {
      p0 = l0.negate();
      p1 = l1.negate();
    } else {
      return F.NIL;
    }
    IExpr root = F.Divide(F.Negate(p1), p0);
    IExpr primitive = F.Plus(F.Times(p0, x), F.Times(p1, F.Log(F.Abs(x))));
    // 2*P(r) with P(r) = -p1 + p1*Log(p1/p0)
    IExpr constant = F.Times(F.C2, p1, F.Plus(F.CN1, F.Log(F.Divide(p1, p0))));
    return F.Piecewise(F.list(F.list( //
        F.Subtract(constant, primitive), //
        F.And(F.Less(root, x), F.LessEqual(x, F.C0)))), //
        primitive);
  }

  /**
   * Recursively collects potential branch points by finding arguments of Log() and Power()
   * (fractional) that depend on the integration variable x.
   *
   * @param expr The expression to scan.
   * @param x The integration variable.
   */
  private static IAST collectBranchPoints(IExpr expr, IExpr x, EvalEngine engine) {
    if (expr.isFree(x, true)) {
      return F.NIL;
    }
    if (expr.isAST()) {
      IExpr result = engine.evaluate(F.binaryAST2(S.FunctionSingularities, expr, x));
      if (result.isOr()) {
        // Several conditions are reported as one Or. Solve cannot handle the disjunction as a
        // constraint, so hand it the branches one by one - otherwise an antiderivative like
        // Cot(x)*Sqrt(Sin(x)^2), whose singularities come back as Sin(x)==0||Sin(x)^2==0, is not
        // split at all and Newton-Leibniz runs across the jump.
        return ((IAST) result).setAtCopy(0, S.List);
      }
      result = result.makeList();
      if (result.isList()) {
        return (IAST) result;
      }
    }
    return F.NIL;
  }

  /**
   * <code>Integrate(c*x^a*Log(x)^k/(1 - x^m), {x, 0, 1})</code> and the same over
   * <code>1 + x^m</code>, for a positive integer <code>k</code>, <code>a &gt; -1</code> and
   * <code>m &gt; 0</code>.
   *
   * <p>
   * The geometric series of the denominator integrates term by term with
   * <code>Integrate(x^b*Log(x)^k, {x, 0, 1}) == (-1)^k*k!/(b+1)^(k+1)</code>, which sums to
   * <code>(-1)^k*k!*m^(-k-1)*Zeta(k+1, (a+1)/m)</code>, and over <code>1 + x^m</code> to the
   * alternating sum <code>(-1)^k*k!*(2*m)^(-k-1)*(Zeta(k+1, (a+1)/(2*m)) - Zeta(k+1,
   * (a+1+m)/(2*m)))</code>.
   *
   * @return {@link F#NIL} if the integrand is not of that shape or a condition cannot be decided
   */
  private static IExpr integrateLogPowerGeometric(IExpr integrand, IExpr x, IExpr lower,
      IExpr upper, EvalEngine engine) {
    if (!lower.isZero() || !upper.isOne() || !x.isSymbol()) {
      return F.NIL;
    }
    IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr c = F.C1;
    IExpr a = F.C0;
    int k = 0;
    IExpr denominator = F.NIL;
    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isFree(x)) {
        c = F.Times(c, factor);
      } else if (factor.equals(x)) {
        a = F.Plus(a, F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x)) {
        a = F.Plus(a, factor.exponent());
      } else if (factor.isLog() && factor.first().equals(x) && k == 0) {
        k = 1;
      } else if (factor.isPower() && factor.base().isLog() && factor.base().first().equals(x)
          && factor.exponent().isInteger() && factor.exponent().isPositive() && k == 0) {
        k = factor.exponent().toIntDefault();
      } else if (factor.isPower() && factor.exponent().isMinusOne() && factor.base().isPlus()
          && denominator.isNIL()) {
        denominator = factor.base();
      } else {
        return F.NIL;
      }
    }
    if (k <= 0 || denominator.isNIL() || k > 100) {
      return F.NIL;
    }
    // the denominator is p + q*x^m
    IExpr p = engine.evaluate(F.Coefficient(denominator, x, F.C0));
    IExpr[] monomial = monomial(engine.evaluate(F.Subtract(denominator, p)), x);
    if (monomial == null || p.isZero() || !p.isFree(x)) {
      return F.NIL;
    }
    IExpr q = engine.evaluate(monomial[0]);
    IExpr m = monomial[1];
    IExpr ratio = engine.evaluate(F.Divide(q, p));
    boolean alternating;
    if (ratio.isMinusOne()) {
      alternating = false;
    } else if (ratio.isOne()) {
      alternating = true;
    } else {
      return F.NIL;
    }
    a = engine.evaluate(a);
    if (!engine.evaluate(F.Greater(a, F.CN1)).isTrue()
        || !engine.evaluate(F.Greater(m, F.C0)).isTrue()) {
      return F.NIL;
    }
    IInteger kInteger = F.ZZ(k);
    IExpr s = F.ZZ(k + 1L);
    IExpr sign = (k & 1) == 0 ? F.C1 : F.CN1;
    IExpr factor = F.Times(c, F.Power(p, F.CN1), sign, F.Factorial(kInteger));
    IExpr b = F.Plus(a, F.C1);
    IExpr result;
    if (!alternating) {
      result = F.Times(factor, F.Power(m, F.Negate(s)),
          hurwitzZeta(s, engine.evaluate(F.Divide(b, m)), engine));
    } else {
      IExpr twoM = F.Times(F.C2, m);
      IExpr q1 = engine.evaluate(F.Divide(b, twoM));
      IExpr q2 = engine.evaluate(F.Divide(F.Plus(b, m), twoM));
      IExpr difference = q1.equals(F.C1D4) && q2.equals(F.QQ(3, 4))
          // Zeta(s, 1/4) - Zeta(s, 3/4) == 4^s*DirichletBeta(s)
          ? F.Times(F.Power(F.C4, s), F.unaryAST1(S.DirichletBeta, s))
          : F.Subtract(hurwitzZeta(s, q1, engine), hurwitzZeta(s, q2, engine));
      result = F.Times(factor, F.Power(twoM, F.Negate(s)), difference);
    }
    result = engine.evaluate(result);
    // the zeta values at rational points in (0, 1] in Pi, Catalan, Zeta(3), ...
    IExpr expanded = engine.evaluate(F.Expand(F.FunctionExpand(result)));
    return expanded.isFree(S.PolyGamma) ? expanded : result;
  }

  /**
   * The principal value of <code>Integrate(c*x^(s-1)/(p + q*x^m), {x, 0, Infinity})</code> with a
   * pole at <code>x == r^(1/m)</code>, <code>r == -p/q &gt; 0</code>, for <code>0 &lt; s &lt;
   * m</code>: <code>-c/q*Pi/m*r^(s/m-1)*Cot(Pi*s/m)</code>. It is the Mellin transform of
   * <code>1/(1-x)</code>, <code>Pi*Cot(Pi*s)</code>, after <code>x -&gt; (r*x)^(1/m)</code>.
   *
   * @return {@link F#NIL} if the integrand is not of that shape or a condition cannot be decided
   */
  private static IExpr mellinPrincipalValue(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      IExpr assumptions, EvalEngine engine) {
    if (!lower.isZero() || !upper.isInfinity() || !x.isSymbol()) {
      return F.NIL;
    }
    IExpr[] parts = powerOverSum(integrand, x);
    if (parts == null || ((IAST) parts[2]).argSize() != 2) {
      return F.NIL;
    }
    IExpr c = parts[0];
    IExpr exponent = parts[1];
    IExpr denominator = parts[2];
    IExpr p = ((IAST) denominator).arg1();
    IExpr term = ((IAST) denominator).arg2();
    if (!p.isFree(x)) {
      IExpr swap = p;
      p = term;
      term = swap;
    }
    if (!p.isFree(x)) {
      return F.NIL;
    }
    IExpr[] monomial = monomial(term, x);
    if (monomial == null) {
      return F.NIL;
    }
    IExpr q = engine.evaluate(monomial[0]);
    IExpr m = monomial[1];
    IExpr r = engine.evaluate(F.Negate(F.Divide(p, q)));
    IExpr s = engine.evaluate(F.Plus(exponent, F.C1));
    // the pole lies on the half line, and the integral converges at 0 and at Infinity
    IExpr conditions =
        engine.evaluate(F.Refine(F.And(F.Greater(r, F.C0), F.Greater(m, F.C0),
            F.Greater(s, F.C0), F.Less(s, m)), assumptions));
    if (!conditions.isTrue()) {
      return F.NIL;
    }
    IExpr value = F.Times(F.CN1, c, F.Power(q, F.CN1), S.Pi, F.Power(m, F.CN1),
        F.Power(r, F.Subtract(F.Divide(s, m), F.C1)), F.Cot(F.Times(S.Pi, F.Divide(s, m))));
    return engine.evaluate(F.Simplify(value, assumptions));
  }

  /**
   * Split <code>c*x^e/s</code> with <code>c</code> and <code>e</code> free of <code>x</code> and a
   * sum <code>s</code>.
   *
   * @return <code>{c, e, s}</code>, or <code>null</code> if the integrand is not of that shape
   */
  private static IExpr[] powerOverSum(IExpr integrand, IExpr x) {
    IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr c = F.C1;
    IExpr exponent = F.C0;
    IExpr denominator = F.NIL;
    for (IExpr factor : factors) {
      if (factor.isFree(x)) {
        c = F.Times(c, factor);
      } else if (factor.equals(x)) {
        exponent = F.Plus(exponent, F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x)) {
        exponent = F.Plus(exponent, factor.exponent());
      } else if (factor.isPower() && factor.exponent().isMinusOne() && factor.base().isPlus()
          && denominator.isNIL()) {
        denominator = factor.base();
      } else {
        return null;
      }
    }
    return denominator.isNIL() ? null : new IExpr[] {c, exponent, denominator};
  }

  /**
   * Split a monomial <code>q*x^m</code> with <code>q</code> and <code>m</code> free of
   * <code>x</code>.
   *
   * @return <code>{q, m}</code>, or <code>null</code> if <code>term</code> is not a monomial in
   *         <code>x</code>
   */
  private static IExpr[] monomial(IExpr term, IExpr x) {
    IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    IExpr q = F.C1;
    IExpr m = F.NIL;
    for (IExpr part : factors) {
      if (part.isFree(x)) {
        q = F.Times(q, part);
      } else if (m.isNIL() && part.equals(x)) {
        m = F.C1;
      } else if (m.isNIL() && part.isPower() && part.base().equals(x)
          && part.exponent().isFree(x)) {
        m = part.exponent();
      } else {
        return null;
      }
    }
    return m.isNIL() ? null : new IExpr[] {q, m};
  }

  /**
   * <code>Zeta(s, q)</code> with a rational <code>q &gt; 1</code> shifted into <code>(0, 1]</code>:
   * <code>Zeta(s, q+n) == Zeta(s, q) - Sum((q+j)^(-s), {j, 0, n-1})</code>.
   */
  private static IExpr hurwitzZeta(IExpr s, IExpr q, EvalEngine engine) {
    if (q.isRational() && ((IRational) q).isGT(F.C1)) {
      IRational r = (IRational) q;
      IInteger n = r.ceil().subtract(F.C1);
      if (n.isPositive() && n.isLT(F.ZZ(1000))) {
        IRational base = r.subtract(n);
        IASTAppendable sum = F.PlusAlloc(n.toIntDefault());
        for (int j = 0; j < n.toIntDefault(); j++) {
          sum.append(F.Power(base.add(F.ZZ(j)), F.Negate(s)));
        }
        return F.Subtract(F.Zeta(s, base), sum);
      }
    }
    return F.Zeta(s, q);
  }

  /**
   * <code>Integrate(k*x^(s-1)/(E^(c*x) + z), {x, 0, Infinity})</code>, the Fermi-Dirac and
   * Bose-Einstein integrals.
   *
   * <p>
   * The value is <code>-k*Gamma(s)*PolyLog(s, -z)/(z*c^s)</code>. The denominator has no zero on
   * the half line exactly when <code>z &gt;= -1</code>, and then the integral converges at infinity
   * for every <code>s</code> and at the origin for <code>s &gt; 0</code>, or <code>s &gt; 1</code>
   * when <code>z == -1</code>, where the denominator vanishes there too; that is the Bose-Einstein
   * case, and the value is <code>k*Gamma(s)*Zeta(s)/c^s</code>. For <code>z &gt; 1</code>, the
   * degenerate Fermi gas, the geometric series behind the formula diverges while the integral does
   * not, and the formula still holds by analytic continuation.
   *
   * <p>
   * The general route cannot answer these: the antiderivative of <code>x/(E^x + 1)</code> is
   * <code>x^2/2 - x*Log(1 + E^x) - PolyLog(2, -E^x)</code>, three terms which each diverge at
   * infinity while their sum does not, and the limit there is not one it can take.
   *
   * @return {@link F#NIL} if the integrand is not of that shape or a condition cannot be decided
   */
  private static IExpr integrateFermiDirac(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!lower.isZero() || !upper.isInfinity() || !x.isSymbol()) {
      return F.NIL;
    }
    IExpr[] split = powerOverSum(integrand, x);
    if (split == null) {
      return F.NIL;
    }
    IExpr k = split[0];
    IExpr exponent = split[1];
    IExpr denominator = split[2];
    // The denominator is a*E^(c*x) + b, with a, b and c free of x.
    IAST terms = (IAST) denominator;
    IExpr a = F.NIL;
    IExpr c = F.NIL;
    IASTAppendable constant = F.PlusAlloc(terms.argSize());
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      if (term.isFree(x)) {
        constant.append(term);
        continue;
      }
      if (a.isPresent()) {
        return F.NIL;
      }
      IAST parts = term.isTimes() ? (IAST) term : F.Times(term);
      IExpr coefficient = F.C1;
      IExpr power = F.NIL;
      for (int j = 1; j <= parts.argSize(); j++) {
        IExpr part = parts.get(j);
        if (part.isFree(x)) {
          coefficient = F.Times(coefficient, part);
        } else if (part.isExp() && power.isNIL()) {
          power = part.exponent();
        } else {
          return F.NIL;
        }
      }
      if (power.isNIL()) {
        return F.NIL;
      }
      IExpr rate = engine.evaluate(F.Coefficient(power, x, F.C1));
      IExpr offset = engine.evaluate(F.Coefficient(power, x, F.C0));
      if (!rate.isFree(x)
          || !engine.evaluate(F.Subtract(power, F.Plus(F.Times(rate, x), offset))).isZero()) {
        return F.NIL;
      }
      // a*E^(rate*x + offset) is (a*E^offset)*E^(rate*x)
      a = engine.evaluate(F.Times(coefficient, F.Exp(offset)));
      c = rate;
    }
    if (a.isNIL() || a.isZero()) {
      return F.NIL;
    }
    IExpr z = engine.evaluate(F.Divide(constant.oneIdentity0(), a));
    IExpr s = engine.evaluate(F.Plus(exponent, F.C1));
    k = engine.evaluate(F.Divide(k, a));
    if (z.isZero() || !engine.evaluate(F.Greater(c, F.C0)).isTrue()) {
      return F.NIL;
    }
    boolean bose = engine.evaluate(F.Equal(z, F.CN1)).isTrue();
    if (bose) {
      if (!engine.evaluate(F.Greater(s, F.C1)).isTrue()) {
        return F.NIL;
      }
    } else if (!engine.evaluate(F.Greater(z, F.CN1)).isTrue()
        || !engine.evaluate(F.Greater(s, F.C0)).isTrue()) {
      // Below -1 the denominator has a zero at x == Log(-z) on the half line and the integral
      // diverges there; a condition which cannot be decided is not assumed either way.
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.CN1, k, F.Gamma(s), F.PolyLog(s, F.Negate(z)),
        F.Power(F.Times(z, F.Power(c, s)), F.CN1)));
  }

  /**
   * Sifting property of {@link S#DiracDelta} for a definite integral
   * <code>Integrate(f(x)*DiracDelta(c1*x+c0), {x, lower, upper})</code>.
   *
   * <p>
   * With <code>r = -c0/c1</code> the single root of the delta argument, the integral is
   * <code>f(r)/Abs(c1)</code> if <code>r</code> lies strictly inside the integration range,
   * <code>0</code> if it lies outside, and <code>f(r)/Abs(c1)*HeavisideTheta(0)</code> if it
   * coincides with one of the limits - only "half" of the spike is then covered and
   * <code>HeavisideTheta(0)</code> is deliberately left unevaluated. Over the whole real line the
   * spike is always covered, but a symbolic root must additionally be real, which is reported as a
   * {@link S#ConditionalExpression}.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Dirac_delta_function">Wikipedia - Dirac delta
   * function</a>
   *
   * @param integrand the (already evaluated) integrand
   * @param x the integration variable
   * @param lower the lower limit of integration
   * @param upper the upper limit of integration
   * @param engine the evaluation engine
   * @return the value of the definite integral or {@link F#NIL} if this shape does not apply
   */

  private static IExpr integrateDiracDelta(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    IExpr[] sifting = siftingPoint(integrand, x, engine);
    if (sifting == null) {
      return integrateGeneralDelta(integrand, x, lower, upper, engine);
    }
    IExpr root = sifting[0];
    IExpr value = sifting[1];
    // reversed limits would need a sign flip; leave those to the generic route
    if (!engine.evaluate(F.Less(lower, upper)).isTrue()) {
      return F.NIL;
    }
    if (lower.isNegativeInfinity() && upper.isInfinity()) {
      return root.isRealResult() ? value : F.ConditionalExpression(value, F.Element(root, S.Reals));
    }
    if (engine.evaluate(F.Equal(root, lower)).isTrue()
        || engine.evaluate(F.Equal(root, upper)).isTrue()) {
      return engine.evaluate(F.Times(value, F.HeavisideTheta(F.C0)));
    }
    IExpr aboveLower = engine.evaluate(F.Less(lower, root));
    IExpr belowUpper = engine.evaluate(F.Less(root, upper));
    if (aboveLower.isTrue() && belowUpper.isTrue()) {
      return value;
    }
    if (aboveLower.isFalse() || belowUpper.isFalse()) {
      return F.C0;
    }
    return F.NIL;
  }

  /** The largest degree of the polynomial <code>h</code> in <code>DiracDelta(h(x))</code>. */
  private static final int MAX_DELTA_DEGREE = 8;

  /**
   * <code>Integrate(f(x)*DiracDelta(h(x)), {x, lower, upper})</code> for a polynomial <code>h</code>
   * with numeric coefficients is the sum of <code>f(r)/Abs(h'(r))</code> over the real roots
   * <code>r</code> between the limits, and
   * <code>Integrate(f(x)*Derivative(n)[DiracDelta][c1*x+c0], {x, lower, upper})</code> is
   * <code>(-1/c1)^n*Derivative(n)[f][r]/Abs(c1)</code> for a root <code>r = -c0/c1</code> between
   * the limits.
   *
   * @return {@link F#NIL} for another integrand, a multiple root, or a root on a limit
   */
  private static @AllowNIL IExpr integrateGeneralDelta(IExpr integrand, IExpr x, IExpr lower,
      IExpr upper, EvalEngine engine) {
    if (integrand.isFree(S.DiracDelta, true) || !x.isVariable()
        || !engine.evaluate(F.Less(lower, upper)).isTrue()) {
      return F.NIL;
    }
    if (integrand.isPlus()) {
      // term by term; the terms without a delta together
      final IASTAppendable sum = F.PlusAlloc(integrand.argSize());
      final IASTAppendable smooth = F.PlusAlloc(integrand.argSize());
      for (IExpr term : (IAST) integrand) {
        if (term.isFree(S.DiracDelta, true)) {
          smooth.append(term);
        } else {
          final IExpr value = integrateDiracDelta(term, x, lower, upper, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          sum.append(value);
        }
      }
      if (!smooth.isEmpty()) {
        final IExpr rest =
            engine.evaluate(F.Integrate(smooth.oneIdentity0(), F.list(x, lower, upper)));
        if (!rest.isFree(S.Integrate, true)) {
          return F.NIL;
        }
        sum.append(rest);
      }
      return engine.evaluate(sum);
    }
    final IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr argument = F.NIL;
    int order = 0;
    final IASTAppendable cofactor = F.TimesAlloc(factors.size());
    for (IExpr factor : factors) {
      if (factor.isFree(S.DiracDelta, true)) {
        cofactor.append(factor);
        continue;
      }
      if (argument.isPresent()) {
        return F.NIL;
      }
      final IAST[] derivative = factor.isDerivativeAST1();
      if (factor.isAST(S.DiracDelta, 2)) {
        argument = factor.first();
      } else if (derivative != null && derivative[2] != null
          && derivative[1].first() == S.DiracDelta) {
        argument = derivative[2].first();
        order = derivative[0].first().toIntDefault(-1);
      }
      if (argument.isNIL() || order < 0) {
        return F.NIL;
      }
    }
    if (!engine.evaluate(F.PolynomialQ(argument, x)).isTrue()) {
      return F.NIL;
    }
    final int degree = engine.evaluate(F.Exponent(argument, x)).toIntDefault(-1);
    final IExpr slope = engine.evaluate(F.D(argument, x));
    final IExpr numeric = F.subst(argument, x, F.C1);
    if (degree < 1 || degree > MAX_DELTA_DEGREE || (order > 0 && degree > 1)
        || !numeric.isNumericFunction()) {
      return F.NIL;
    }
    final IExpr roots = engine.evalQuiet(F.Solve(F.Equal(argument, F.C0), F.list(x), S.Reals));
    if (!roots.isList()) {
      return F.NIL;
    }
    final IExpr function =
        order == 0 ? cofactor : engine.evaluate(F.D(cofactor.oneIdentity1(), F.list(x, F.ZZ(order))));
    final IASTAppendable sum = F.PlusAlloc(roots.argSize());
    for (IExpr solution : (IAST) roots) {
      if (!solution.isList1() || !solution.first().isRuleAST()
          || !solution.first().second().isRealResult()) {
        return F.NIL;
      }
      final IExpr root = solution.first().second();
      final IExpr slopeAtRoot = engine.evaluate(F.subst(slope, x, root));
      if (engine.evaluate(F.PossibleZeroQ(slopeAtRoot)).isTrue()) {
        return F.NIL;
      }
      final IExpr inside = engine.evaluate(F.Less(lower, root, upper));
      if (inside.isTrue()) {
        sum.append(F.Times(F.Power(F.Divide(F.CN1, slopeAtRoot), F.ZZ(order)),
            F.Power(F.Abs(slopeAtRoot), F.CN1), F.subst(function, x, root)));
      } else if (!inside.isFalse() || engine.evaluate(F.Equal(root, lower)).isTrue()
          || engine.evaluate(F.Equal(root, upper)).isTrue()) {
        return F.NIL;
      }
    }
    final IExpr result = engine.evaluate(sum);
    return result.isFree(x, true) && !result.isIndeterminate() ? result : F.NIL;
  }

  /**
   * <code>Integrate(f(x)*DiracDelta(c1*x+c0), x)</code> is
   * <code>f(r)/Abs(c1)*HeavisideTheta(x-r)</code> with the root <code>r = -c0/c1</code>.
   *
   * @return {@link F#NIL} if the integrand is not of this form
   */
  private static IExpr integrateDiracDeltaIndefinite(IExpr integrand, IExpr x,
      EvalEngine engine) {
    IExpr[] sifting = siftingPoint(integrand, x, engine);
    // the spike lies on the real line only for a real root, and a numeric slope tells on which
    // side of it the step is
    if (sifting == null || !sifting[2].isReal()
        || (sifting[0].isNumericFunction() && !sifting[0].isRealResult())) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(sifting[1], F.HeavisideTheta(F.Subtract(x, sifting[0]))));
  }

  /**
   * The root <code>r</code>, the value <code>f(r)/Abs(c1)</code> and the slope <code>c1</code> of
   * an integrand <code>f(x)*DiracDelta(c1*x+c0)</code> with one delta factor linear in
   * <code>x</code>.
   *
   * @return <code>null</code> if the integrand is not of this form
   */
  private static IExpr[] siftingPoint(IExpr integrand, IExpr x, EvalEngine engine) {
    if (integrand.isFreeAST(S.DiracDelta) || !x.isVariable()) {
      return null;
    }
    IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr deltaArgument = F.NIL;
    IASTAppendable cofactor = F.TimesAlloc(factors.size());
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (deltaArgument.isNIL() && factor.isAST(S.DiracDelta, 2)) {
        deltaArgument = factor.first();
      } else {
        cofactor.append(factor);
      }
    }
    // a second delta in the same variable would be a product of distributions - not defined here
    if (deltaArgument.isNIL() || !cofactor.isFreeAST(S.DiracDelta)) {
      return null;
    }
    // the delta argument must be linear in x; DiracDelta itself already normalises Abs(c1) to 1
    if (!engine.evaluate(F.PolynomialQ(deltaArgument, x)).isTrue()
        || engine.evaluate(F.Exponent(deltaArgument, x)).toIntDefault(-1) != 1) {
      return null;
    }
    IExpr slope = engine.evaluate(F.Coefficient(deltaArgument, x, F.C1));
    if (slope.isZero()) {
      return null;
    }
    IExpr constant = engine.evaluate(F.Coefficient(deltaArgument, x, F.C0));
    IExpr root = engine.evaluate(F.Divide(constant.negate(), slope));
    IExpr value = engine.evaluate(F.Divide(F.ReplaceAll(cofactor, F.Rule(x, root)), F.Abs(slope)));
    if (!value.isFree(x, true)) {
      return null;
    }
    return new IExpr[] {root, value, slope};
  }

  /**
   * <code>Integrate(E^(l*x)*g(x), {x, a, Infinity})</code> with a real <code>a</code>,
   * <code>Re(l) &lt; 0</code> and a factor <code>g</code> with <code>Abs</code> or
   * <code>Sign</code> of sines and cosines of one frequency <code>c*x</code>: <code>g</code> has
   * the period <code>T == 2*Pi/c</code> (or <code>T/2</code>), and the integral is the one over
   * <code>{x, a, a+T}</code> divided by <code>1-E^(l*T)</code>. Splitting the infinite interval at
   * the zeros of the sine never ends.
   *
   * @return {@link F#NIL} if the integral isn't of this kind
   */
  private static IExpr periodicTimesDecay(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!lower.isRealResult() || !lower.isFree(x, true) || !upper.isInfinity() || !x.isSymbol()
        || integrand.isFree(e -> e.isAST(S.Abs, 2) || e.isAST(S.Sign, 2), true)) {
      return F.NIL;
    }
    IAST factors = integrand.isTimes() ? (IAST) integrand : F.Times(integrand);
    IExpr decay = F.C0;
    IASTAppendable rest = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().equals(S.E) && !factor.exponent().isFree(x, true)) {
        IExpr[] linear = factor.exponent().linear(x);
        if (linear == null) {
          return F.NIL;
        }
        decay = F.Plus(decay, linear[1]);
        rest.append(F.Exp(linear[0]));
      } else {
        rest.append(factor);
      }
    }
    final IExpr lambda = engine.evaluate(decay);
    if (lambda.isZero() || !engine.evalTrue(F.Less(F.Re(lambda), F.C0))) {
      return F.NIL;
    }
    final IExpr g = rest.oneIdentity1();
    // the frequency: every Sin/Cos argument is c*x with the same Abs(c)
    IExpr[] frequency = {F.NIL};
    boolean[] periodic = {true};
    // has() visits every subexpression when the predicate never holds
    g.has(e -> {
      if ((e.isSin() || e.isCos()) && !e.first().isFree(x, true)) {
        IExpr[] linear = e.first().linear(x);
        IExpr c = linear == null ? F.NIL : engine.evaluate(F.Abs(linear[1]));
        if (c.isNIL() || !linear[0].isZero() || !c.isFree(x, true)
            || (frequency[0].isPresent() && !frequency[0].equals(c))) {
          periodic[0] = false;
        } else {
          frequency[0] = c;
        }
      }
      return false;
    }, true);
    if (!periodic[0] || frequency[0].isNIL()) {
      return F.NIL;
    }
    // x only inside of the Sin and Cos arguments
    IExpr withoutTrig = F.subst(g, e -> (e.isSin() || e.isCos()) ? F.C1 : F.NIL);
    if (!withoutTrig.isFree(x, true)) {
      return F.NIL;
    }
    IExpr period = engine.evaluate(F.Divide(F.C2Pi, frequency[0]));
    IExpr half = engine.evaluate(F.Divide(period, F.C2));
    IExpr shifted = engine.evaluate(F.Subtract(F.subst(g, x, F.Plus(x, half)), g));
    if (shifted.isZero() || engine.evalTrue(F.PossibleZeroQ(shifted))) {
      period = half;
    }
    IExpr onePeriod =
        engine.evalQuiet(F.Integrate(integrand, F.List(x, lower, F.Plus(lower, period))));
    if (!onePeriod.isFreeAST(S.Integrate) || !onePeriod.isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr value = engine.evaluate(
        F.Divide(onePeriod, F.Subtract(F.C1, F.Exp(F.Times(lambda, period)))));
    IExpr simplified = TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Simplify(value)),
        MachineProfile.millis(PERIODIC_SIMPLIFY_MILLIS));
    return simplified.isPresent() && simplified.leafCount() < value.leafCount() ? simplified
        : value;
  }

  /** The time budget of the simplification in {@link #periodicTimesDecay}. */
  private static final long PERIODIC_SIMPLIFY_MILLIS = 1_000L;

  /**
   * Whether the limit of an antiderivative has an infinity inside of a sum next to another
   * infinity: the infinite parts of the terms didn't cancel, and the limit isn't decided.
   */
  private static boolean isUnsettledInfinity(IExpr limit) {
    if (!limit.isPlus()) {
      return false;
    }
    int infiniteTerms = 0;
    for (IExpr term : (IAST) limit) {
      if (!term.isFreeOfInfinityOrIndeterminate()
          && ++infiniteTerms > 1) {
        return true;
      }
    }
    return false;
  }

  /** The largest number of parameters {@link #withRealParameters} assumes to be real. */
  private static final int MAX_REAL_PARAMETERS = 3;

  /** The time budget of the integral with real parameters in {@link #withRealParameters}. */
  private static final long REAL_PARAMETERS_MILLIS = 4_000L;

  /**
   * <code>Integrate(f, {x, a, b})</code> without assumptions, whose integrand has parameters: the
   * integral with the parameters assumed real, as a <code>ConditionalExpression</code>.
   * <code>Cos(c*x)/(x^2+1)</code> on the real line converges for every real <code>c</code> only.
   *
   * @return {@link F#NIL} if there are no parameters or no value for real ones
   */
  private static IExpr withRealParameters(IExpr integrand, IAST xList, EvalEngine engine) {
    if (engine.getAssumptions() != null) {
      return F.NIL;
    }
    IAST parameters = integrandParameters(integrand, xList.arg1());
    if (parameters.argSize() == 0 || parameters.argSize() > MAX_REAL_PARAMETERS
        || parameters.exists(p -> !xList.arg2().isFree(p, true) || !xList.arg3().isFree(p, true))) {
      return F.NIL;
    }
    final IExpr convergence = DefiniteIntegralFormulas.convergenceAtZero(integrand, xList.arg1(),
        xList.arg2(), xList.arg3(), engine);
    if (convergence.isPresent() && parameters.argSize() == 1) {
      // x^p*g(x) over {0, b}: a real p isn't enough
      final IExpr value = IntegrateTimeBudget.runWithin(
          () -> engine.evalQuiet(
              F.Integrate(integrand, xList, F.Rule(S.Assumptions, convergence))),
          MachineProfile.millis(REAL_PARAMETERS_MILLIS));
      return value.isPresent() && value.isFreeAST(S.Integrate) && value.isSpecialsFree()
          && !value.isConditionalExpression()
              ? F.ConditionalExpression(value, onRealPart(value, convergence, engine))
              : F.NIL;
    }
    IExpr condition = realCondition(parameters);
    final IExpr realIntegral = F.Integrate(integrand, xList, F.Rule(S.Assumptions, condition));
    IExpr value = IntegrateTimeBudget.runWithin(() -> engine.evalQuiet(realIntegral),
        MachineProfile.millis(REAL_PARAMETERS_MILLIS));
    if (value.isPresent() && value.isFreeAST(S.Integrate) && value.isSpecialsFree()
        && !value.isIndeterminate()) {
      // the parameters in the comparisons of Boole are real anyway
      return parameters.forAll(p -> isCompared(p, integrand)) ? value
          : withRealCondition(value, parameters, engine);
    }
    return F.NIL;
  }

  /**
   * The condition <code>Re(p) &gt; -1</code> for <code>p &gt; -1</code>: a value which is an
   * analytic function of the parameter holds for complex numbers too.
   */
  private static IExpr onRealPart(IExpr value, IExpr condition, EvalEngine engine) {
    if (!condition.isAST2() || !value.isFree(e -> e.isAbs() || e.isAST(S.Sign) || e.isAST(S.Re)
        || e.isAST(S.Im) || e.isAST(S.Conjugate) || e.isAST(S.Arg) || e.isAST(S.UnitStep)
        || e.isAST(S.HeavisideTheta) || e.isAST(S.Piecewise) || e.isAST(S.Floor)
        || e.isAST(S.Max) || e.isAST(S.Min), true)) {
      return condition;
    }
    return engine.evaluate(((IAST) condition).setAtCopy(1, F.Re(condition.first())));
  }

  /** Whether the parameter occurs in a comparison in the condition of a <code>Boole</code>. */
  private static boolean isCompared(IExpr parameter, IExpr integrand) {
    return integrand.has(boole -> boole.isAST(S.Boole, 2)
        && boole.first().has(x -> x.isAST() && !x.isFree(parameter, true)
            && (x.isAST(S.Less) || x.isAST(S.LessEqual) || x.isAST(S.Greater)
                || x.isAST(S.GreaterEqual) || x.isAST(S.Inequality)),
            true),
        true);
  }

  /** <code>Element(p, Reals)</code> for one or <code>Element({p,q}, Reals)</code> for more. */
  private static IExpr realCondition(IAST parameters) {
    return parameters.argSize() == 1 ? F.Element(parameters.arg1(), S.Reals)
        : F.Element(parameters, S.Reals);
  }

  /** The value as a <code>ConditionalExpression</code> for real parameters. */
  private static IExpr withRealCondition(IExpr value, IAST parameters, EvalEngine engine) {
    IExpr condition = realCondition(parameters);
    if (value.isConditionalExpression()) {
      // one condition: both have to hold
      return engine.evaluate(
          F.ConditionalExpression(value.first(),
              bothConditions(condition, value.second(), engine)));
    }
    return F.ConditionalExpression(value, condition);
  }

  /**
   * <code>Integrate(f(x), {x, 0, s})</code> or <code>Integrate(f(x), {x, -s, s})</code> where the
   * bound <code>s</code> is the only parameter of <code>f</code> and occurs in a radical or a
   * logarithm, as <code>Sqrt(s^2-x^2)</code>. With <code>x == s*u</code> the integral is
   * <code>s*Integrate(f(s*u), {u, 0, 1})</code> (or over <code>{u, -1, 1}</code>), the straight
   * path from <code>0</code> to <code>s</code>, so the value holds for every <code>s</code>. A
   * radicand or a logarithm's argument <code>p(s)*q(u)</code> with a polynomial <code>q(u)</code>
   * which is positive inside the interval is split into <code>p(s)^a*q(u)^a</code> or
   * <code>Log(p(s))+Log(q(u))</code>, which holds on the principal branch. It is used only if every
   * term of the result is a factor in <code>s</code> times a factor in <code>u</code> whose
   * integral evaluates.
   *
   * @return {@link F#NIL} if the integral isn't of this form
   */
  private static @AllowNIL IExpr rescaledBoundIntegral(IExpr integrand, IAST xList,
      EvalEngine engine) {
    if (engine.getAssumptions() != null || !xList.isAST3() || !xList.arg1().isSymbol()) {
      return F.NIL;
    }
    final IExpr x = xList.arg1();
    final IExpr s = xList.arg3();
    if (!s.isSymbol() || s.equals(x) || !(s instanceof ISymbol) || ((ISymbol) s).isBuiltInSymbol()) {
      return F.NIL;
    }
    final IExpr uLower;
    if (xList.arg2().isZero()) {
      uLower = F.C0;
    } else if (engine.evaluate(F.Plus(xList.arg2(), s)).isZero()) {
      uLower = F.CN1;
    } else {
      return F.NIL;
    }
    IAST parameters = integrandParameters(integrand, x);
    if (parameters.argSize() != 1 || !parameters.arg1().equals(s)
        || !integrand.has(e -> isSplitCandidate(e, s, x), true)) {
      return F.NIL;
    }
    final ISymbol u = F.Dummy("u");
    IExpr scaled = engine.evalQuiet(F.Times(s, F.subst(integrand, x, F.Times(s, u))));
    boolean[] failed = new boolean[1];
    IExpr split = scaled.replaceAll(e -> {
      if (failed[0] || !isSplitCandidate(e, s, u)) {
        return F.NIL;
      }
      IExpr argument = e.isLog() ? e.first() : e.base();
      IExpr[] parts = separatedFactors(argument, s, u, uLower, engine);
      if (parts == null) {
        failed[0] = true;
        return F.NIL;
      }
      if (e.isLog()) {
        return F.Plus(F.Log(parts[0]), F.Log(parts[1]));
      }
      return F.Times(F.Power(parts[0], e.exponent()), F.Power(parts[1], e.exponent()));
    });
    if (failed[0] || split.isNIL()) {
      return F.NIL;
    }
    IExpr expanded = engine.evalQuiet(F.Expand(split));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.list(expanded);
    IASTAppendable result = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      engine.checkTimeLimit();
      IAST factors = term.isTimes() ? (IAST) term : F.list(term);
      IASTAppendable sPart = F.TimesAlloc(factors.argSize());
      IASTAppendable uPart = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (factor.isFree(u, true)) {
          sPart.append(factor);
        } else if (factor.isFree(s, true)) {
          uPart.append(factor);
        } else {
          return F.NIL;
        }
      }
      IExpr value = engine.evalQuiet(F.Integrate(uPart.oneIdentity1(), F.list(u, uLower, F.C1)));
      if (!value.isFree(S.Integrate, true) || value.isConditionalExpression()
          || !value.isFree(u, true) || !value.isSpecialsFree() || value.isIndeterminate()
          || value.isDirectedInfinity()) {
        return F.NIL;
      }
      result.append(F.Times(sPart.oneIdentity1(), value));
    }
    return engine.evaluate(result.oneIdentity0());
  }

  /**
   * Whether <code>e</code> is a power with a non-integer exponent or a logarithm whose argument
   * depends on both <code>s</code> and <code>x</code>.
   */
  private static boolean isSplitCandidate(IExpr e, IExpr s, IExpr x) {
    IExpr argument;
    if (e.isLog()) {
      argument = e.first();
    } else if (e.isPower() && !e.exponent().isInteger() && e.exponent().isFree(s, true)
        && e.exponent().isFree(x, true)) {
      argument = e.base();
    } else {
      return false;
    }
    return !argument.isFree(s, true) && !argument.isFree(x, true);
  }

  /**
   * <code>{p(s), q(u)}</code> with <code>argument == p(s)*q(u)</code>, where <code>q</code> is a
   * polynomial which is positive on the open interval <code>(uLower, 1)</code>.
   *
   * @return <code>null</code> if there are no such factors
   */
  private static IExpr[] separatedFactors(IExpr argument, IExpr s, IExpr u, IExpr uLower,
      EvalEngine engine) {
    if (!argument.isPolynomial(F.list(s, u))) {
      return null;
    }
    IExpr factored = engine.evalQuiet(F.Factor(argument));
    IAST factors = factored.isTimes() ? (IAST) factored : F.list(factored);
    IASTAppendable sPart = F.TimesAlloc(factors.argSize());
    IASTAppendable uPart = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      if (factor.isNumber()) {
        uPart.append(factor);
      } else if (factor.isFree(u, true)) {
        sPart.append(factor);
      } else if (factor.isFree(s, true)) {
        uPart.append(factor);
      } else {
        return null;
      }
    }
    IExpr q = engine.evaluate(F.Expand(uPart.oneIdentity1()));
    if (!q.isPolynomial(F.list(u)) || q.isFree(u, true)) {
      return null;
    }
    // no zero and no negative value inside the interval
    IExpr notPositive = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(
        F.Reduce(F.And(F.LessEqual(q, F.C0), F.Less(uLower, u), F.Less(u, F.C1)), u, S.Reals)),
        REDUCE_CONDITION_MILLIS);
    if (!notPositive.isFalse()) {
      return null;
    }
    return new IExpr[] {engine.evaluate(sPart.oneIdentity1()), q};
  }

  /** The symbols of <code>integrand</code> other than <code>x</code> and the constants. */
  private static IAST integrandParameters(IExpr integrand, IExpr x) {
    IAST variables = new VariablesSet(integrand).getVarList();
    IASTAppendable parameters = F.ListAlloc(variables.argSize());
    for (IExpr v : variables) {
      if (!v.equals(x)) {
        parameters.append(v);
      }
    }
    return parameters;
  }

  /**
   * The integral doesn't converge: the message <code>Integrate::idiv</code>, unless the limit of the
   * antiderivative which said so has a parameter of the integrand in it and there are no
   * assumptions: its values may decide the convergence.
   *
   * @param limit the value of the antiderivative at the bound which isn't finite
   */
  private static IExpr divergence(IAST originalAST, IExpr limit, IExpr x, EvalEngine engine) {
    if (engine.getAssumptions() == null && integrandParameters(originalAST.arg1(), x)
        .exists(p -> !limit.isFree(p, true))) {
      return F.NIL;
    }
    // Integral of `1` does not converge on `2`.
    return Errors.printMessage(S.Integrate, "idiv",
        F.List(originalAST.arg1(), originalAST.arg2()), engine);
  }

  /**
   * The antiderivative with <code>Log(1-g/#1)</code> for each <code>Log(g-#1)</code> in a
   * <code>RootSum</code>, where <code>g = p^(1/n)</code> has a negative radicand <code>p</code> in
   * the interval. Both have the same derivative. <code>g</code> runs on the ray with the argument
   * <code>Pi/n</code> there, on which <code>g-r</code> crosses the branch cut of the logarithm for
   * roots <code>r</code> next to it, but <code>1-g/r</code> only for a root on the ray itself, a
   * pole of the integrand.
   */
  private static IExpr continuousRootSums(IExpr antiderivative, IExpr x, IExpr lower,
      IExpr upper, EvalEngine engine) {
    if (!x.isSymbol() || antiderivative.isFree(S.RootSum)) {
      return antiderivative;
    }
    IExpr result = F.subst(antiderivative, sum -> {
      if (!sum.isAST(S.RootSum, 3) || !sum.first().isFree(x, true) || !sum.second().isFunction()
          || engine.evalQuiet(F.unaryAST1(sum.first(), F.C0)).isZero()) {
        return F.NIL;
      }
      IExpr form = F.subst(sum.second(), e -> {
        if (!e.isLog() || !e.first().isPlus2()) {
          return F.NIL;
        }
        IAST argument = (IAST) e.first();
        IExpr minusSlot = F.Times(F.CN1, F.Slot1);
        int position = argument.arg1().equals(minusSlot) ? 2 : argument.arg2().equals(minusSlot) ? 1 : 0;
        IExpr g = position == 0 ? F.NIL : argument.get(position);
        return g.isPresent() && g.isPower() && g.exponent().isFraction()
            && isNegativeInside(g.base(), x, lower, upper, engine)
                ? F.Log(F.Subtract(F.C1, F.Divide(g, F.Slot1)))
                : F.NIL;
      });
      return form.isPresent() ? F.RootSum(sum.first(), form) : F.NIL;
    });
    return result.isPresent() && !result.equals(antiderivative) ? engine.evaluate(result)
        : antiderivative;
  }

  /** Whether the polynomial <code>p</code> is negative at a bound or has a zero between them. */
  private static boolean isNegativeInside(IExpr p, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!p.isPolynomial(F.list(x))) {
      return false;
    }
    for (IExpr bound : new IExpr[] {lower, upper}) {
      IExpr value = engine.evalQuiet(F.subst(p, x, bound));
      if (value.isNegativeInfinity() || value.isNegativeResult()) {
        return true;
      }
    }
    double a = lower.isNegativeInfinity() ? Double.NEGATIVE_INFINITY : lower.evalfNaN();
    double b = upper.isInfinity() ? Double.POSITIVE_INFINITY : upper.evalfNaN();
    if (p.linear(x) != null || !(a < b)) {
      return false;
    }
    IAST zeros = RootsFunctions.numericRoots(p, F.list(x), engine);
    return zeros.isPresent()
        && zeros.exists(zero -> zero.isReal() && zero.evalf() > a && zero.evalf() < b);
  }

  /**
   * An antiderivative with <code>ArcTan(v/Sqrt(p))</code> for a <code>p</code> which is negative
   * under the assumptions, written with <code>s = Sqrt(-p)</code> as
   * <code>-I*ArcTanh(s/v)</code> where <code>v^2 &gt; s^2</code> on the whole interval: a real
   * function up to the factor, which is continuous there, while the argument of the arcustangent
   * runs along its branch cut. The two differ by a constant, see {@link #hasConstantFactor}.
   */
  private static IExpr realArcTans(IExpr function, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    final IAssumptions assumptions = engine.getAssumptions();
    if (assumptions == null || function.isFree(S.ArcTan, true)) {
      return function;
    }
    final IExpr inside = F.And(lower.isNegativeInfinity() ? S.True : F.Greater(x, lower),
        upper.isInfinity() ? S.True : F.Less(x, upper));
    final IExpr result = function.replaceAll(e -> {
      if (!e.isAST(S.ArcTan, 2) || e.isFree(x) || !hasConstantFactor(function, e, x, engine)) {
        return F.NIL;
      }
      final IExpr u = e.first();
      final IAST factors = u.isTimes() ? (IAST) u : F.Times(u);
      final int root = factors.indexOf(factor -> factor.isPower()
          && factor.exponent().equals(F.CN1D2) && factor.isFree(x)
          && isRefinedTrue(F.Less(factor.base(), F.C0), engine));
      if (root < 0) {
        return F.NIL;
      }
      final IExpr p = factors.get(root).base();
      final IExpr v = factors.removeAtCopy(root).oneIdentity1();
      final IExpr outside = F.Greater(F.Plus(F.Sqr(v), p), F.C0);
      final boolean isOutside = IAssumptions
          .withExtended(engine.evaluate(inside), engine,
              () -> isRefinedTrue(F.ExpandAll(outside), engine) ? S.True : S.False)
          .isTrue();
      return isOutside ? F.Times(F.CNI, F.ArcTanh(F.Divide(F.Sqrt(F.Negate(p)), v))) : F.NIL;
    });
    if (result.isNIL()) {
      return function;
    }
    // 1/Sqrt(p) == -I/Sqrt(-p)
    return engine.evalQuiet(result.replaceAll(e -> e.isPower() && e.isFree(x)
        && e.exponent().equals(F.CN1D2) && isRefinedTrue(F.Less(e.base(), F.C0), engine)
            ? F.Times(F.CNI, F.Power(F.Negate(e.base()), F.CN1D2))
            : F.NIL).orElse(result));
  }

  /**
   * Whether <code>function</code> is linear in <code>call</code> with a factor which is free of
   * <code>x</code>. Only then it stays an antiderivative of the same integrand if a constant is
   * added to the call: <code>x*(ExpIntegralEi(x)+c)</code> has another derivative.
   */
  private static boolean hasConstantFactor(IExpr function, IExpr call, IExpr x,
      EvalEngine engine) {
    final ISymbol t = F.Dummy("t");
    final IExpr factor = engine.evalQuiet(F.D(F.subst(function, call, t), t));
    return factor.isFree(t) && (factor.isFree(x)
        || engine.evalQuiet(F.D(factor, x)).isPossibleZero(false));
  }

  /**
   * An antiderivative on an unbounded interval with <code>ExpIntegralEi(c*x+d)</code>, where
   * <code>c*x</code> tends to <code>-Infinity</code> and <code>d</code> needn't be real, written
   * with <code>-ExpIntegralE(1,-c*x-d)</code>: the function <code>ExpIntegralEi</code> tends to
   * <code>I*Pi*Sign(Im(d))</code>, this one to <code>0</code>. Its cut <code>-c*x-d &lt; 0</code>
   * is met for a real <code>d</code> only, where the pole lies on the interval. The two differ by a
   * constant, see {@link #hasConstantFactor}.
   */
  private static IExpr decayingExpIntegrals(IExpr function, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (upper.isInfinity() == lower.isNegativeInfinity() || function.isFree(S.ExpIntegralEi)) {
      return function;
    }
    final IExpr result = function.replaceAll(e -> {
      if (!e.isAST(S.ExpIntegralEi, 2) || e.isFree(x) || !e.first().isPolynomial(F.list(x))) {
        return F.NIL;
      }
      final IExpr u = engine.evaluate(F.Expand(e.first()));
      final IExpr c = engine.evaluate(F.Coefficient(u, x, F.C1));
      final IExpr d = engine.evaluate(F.Expand(F.Subtract(u, F.Times(c, x))));
      if (!d.isFree(x) || d.isNumericFunction(true) || isProvedReal(d, engine)
          || !hasConstantFactor(function, e, x, engine)) {
        return F.NIL;
      }
      final boolean decays = isRefinedTrue(
          upper.isInfinity() ? F.Less(c, F.C0) : F.Greater(c, F.C0), engine);
      return decays ? F.Negate(F.ExpIntegralE(F.C1, F.Negate(u))) : F.NIL;
    });
    return result.isPresent() ? engine.evalQuiet(result) : function;
  }

  /**
   * Given a continuous <code>function</code> of a real variable <code>x</code> and an interval
   * <code>[lower, upper]</code> of the real line, calculate the definite integral
   * <code>F(upper)-F(lower)</code>.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Integral">Wikipedia - Integral</a>
   * <p>
   * <b>Note:</b>: the method does not strictly check whether the domain of integration is
   * continuous.
   * 
   * @param function a function of <code>x</code>
   * @param integrand the integrand <code>function</code> is an antiderivative of
   * @param xValueList a list of the form <code>{x, lower, upper}</code> with <code>3</code>
   *        arguments
   * @param engine the evaluation engine
   * @return
   */
  private static IExpr definiteIntegral(IExpr antiderivative, IExpr integrand, IAST xValueList,
      IAST originalAST, EvalEngine engine) {
    IExpr x = xValueList.arg1();
    IExpr lower = xValueList.arg2();
    IExpr upper = xValueList.arg3();
    final IExpr function = decayingExpIntegrals(realArcTans(
        continuousRootSums(antiderivative, x, lower, upper, engine), x, lower, upper, engine), x,
        lower, upper, engine);
    if (isNumericOrInfinite(lower) && isNumericOrInfinite(upper)
        && engine.evalQuiet(F.Less(upper, lower)).isTrue()) {
      // the singular points are searched between the limits in increasing order
      IExpr swapped =
          definiteIntegral(function, integrand, F.List(x, upper, lower), originalAST, engine);
      return swapped.isPresent() ? engine.evaluate(F.Negate(swapped)) : F.NIL;
    }
    // a pole between symbolic limits: the value holds where it is outside of them
    IASTAppendable poleConditions = F.ListAlloc();
    // the poles of a sum over the roots of the denominator show in no logarithm or power of x
    final IExpr rootSumPoles = rootSumPoleCondition(function, integrand, x, lower, upper, engine);
    if (rootSumPoles.isNIL() || rootSumPoles.isFalse()) {
      return F.NIL;
    }

    // Branch points / poles of the antiderivative (Log arguments, fractional or negative powers,
    // ...). A polynomial antiderivative has none - skip the FunctionSingularities/Solve round
    // trip, which would otherwise run for every simple definite integral.
    IAST potentialSingularityEquations =
        function.isPolynomial(F.list(x)) ? F.NIL : collectBranchPoints(function, x, engine);
    // Poles of the integrand. The antiderivative's own singularities are not always known:
    // -ArcTanh(Cos(x)) for 1/Sin(x) and ExpIntegralEi(x) for E^x/x report none, and
    // Newton-Leibniz across the pole then gives a principal value instead of divergence
    if (!integrand.isPolynomial(F.list(x))) {
      IAST integrandEquations = collectBranchPoints(integrand, x, engine);
      if (integrandEquations.isPresent()) {
        if (potentialSingularityEquations.isPresent()) {
          IASTAppendable merged = potentialSingularityEquations.copyAppendable();
          for (IExpr eq : integrandEquations) {
            if (!merged.contains(eq)) {
              merged.append(eq);
            }
          }
          potentialSingularityEquations = merged;
        } else {
          potentialSingularityEquations = integrandEquations;
        }
      }
    }

    // Solve and Split
    if (potentialSingularityEquations.isPresent()) {
      IASTAppendable singularities = F.ListAlloc();
      // the denominator of the integrand, computed when a pole equation needs it
      final IExpr[] denominator = new IExpr[1];
      // Solve eq for x
      for (IExpr eq : potentialSingularityEquations) {
        // Solve({eq, x >= lower, x <= upper}, x) - quiet, its messages (InverseFunction::ifun for
        // Sin(x)==0) are about a search the caller never sees
        // the bounds lower <= x <= upper would hide a pole on the other side of a symbolic limit:
        // Integrate(1/x^3, {x, 2, d}) for d < 0 or Integrate(Tan(x), {x, 0, d}) for d < -Pi/2
        // a nonreal coefficient with a parameter: the bounds can't be compared with such a root
        final boolean isComplexPole = hasComplexNumber(eq) && isPolynomialEquation(eq, x)
            && !eq.isFree(v -> v.isVariable() && !v.equals(x), false);
        IExpr solved = isComplexPole || !isNumericOrInfinite(lower) || !isNumericOrInfinite(upper)
            ? F.NIL
                : engine.evalQuiet(F.SolveDistinct(
                    F.List(eq, F.GreaterEqual(x, lower), F.LessEqual(x, upper)), x));
        if (!solved.isList() || (solved.isEmptyList() && !isPolynomialEquation(eq, x))) {
          // E^x == 2 isn't solved together with the bounds; the points inside are picked below.
          // A polynomial equation is, and an empty list says that it has no root between them
          solved = isComplexPole ? rootsOf(eq, x, F.CEmptyList, engine)
              : engine.evalQuiet(F.Solve(eq, x, S.Reals));
        }
        if (solved.isList() && !solved.isFree(S.C, true)) {
          if (!isNumericOrInfinite(lower) && !isNumericOrInfinite(upper)
              && hasPoleFamily((IAST) solved, function, x, engine)) {
            // a periodic family of poles and no numeric limit to say which members are near: any
            // of them may lie between the limits
            return F.NIL;
          }
          solved = membersOfFamilies((IAST) solved, x, lower, upper, engine);
        }
        if (solved.isList() && isNumericOrInfinite(lower) && isNumericOrInfinite(upper)
            && isPolynomialEquation(eq, x)
            // a parameter besides x; the heads are not tested, Equal is no constant
            && !eq.isFree(v -> v.isVariable() && !v.equals(x), false)
            && (engine.getAssumptions() != null
                || isPoleOf(eq, integrandDenominator(integrand, denominator, engine), x, engine))
            && hasUndecidedPoint(rootsOf(eq, x, (IAST) solved, engine), x, lower, upper,
                engine)) {
          // a root like Sqrt(1-a), which is real for some values of the parameters
          final IExpr condition = isComplexPole
              ? nonRealCondition(rootsOf(eq, x, (IAST) solved, engine), x, engine)
              : withNonRealRoots(noRootBetween(eq, x, lower, upper, engine), eq, x, engine);
          if (condition.isNIL() || condition.isFalse()) {
            return F.NIL;
          }
          if (!condition.isTrue() && !poleConditions.contains(condition)) {
            poleConditions.append(condition);
          }
        }
        if (solved.isList() && isPolynomialEquation(eq, x)) {
          solved = rootObjectSolutions((IAST) solved, eq, x, engine);
        }
        if (solved.isList()) {
          singularities.appendArgs((IAST) solved);
        }
      }

      if (!singularities.isEmpty()) {
        for (IExpr solution : singularities) {
          if (solution.isList()) {
            // Extract value from Rule: {{x->val}, ...}
            IExpr singularPoint = F.NIL;
            for (IExpr rule : (IAST) solution) {
              if (rule.isRule() && rule.first().equals(x)) {
                singularPoint = rule.second();
                break;
              }
            }

            if (singularPoint.isPresent() && !isNonRealConstant(singularPoint)
                && isProvedReal(singularPoint, engine)) {
              // Check if lower < singularPoint < upper
              if (engine
                  .evalTrue(F.And(F.Less(lower, singularPoint), F.Less(singularPoint, upper)))) {
                // Singularity/Branch point found strictly inside. Split.
                final IExpr convergence =
                    convergenceAtZeroOf(integrand, x, singularPoint, engine);
                if (convergence.isFalse()) {
                  // Integral of `1` does not converge on `2`.
                  return Errors.printMessage(S.Integrate, "idiv",
                      F.List(originalAST.arg1(), originalAST.arg2()), engine);
                }
                IExpr left = definiteIntegral(function, integrand, F.List(x, lower, singularPoint),
                    originalAST, engine);
                if (left.isNIL()) {
                  return F.NIL;
                }
                IExpr right = definiteIntegral(function, integrand, F.List(x, singularPoint, upper),
                    originalAST, engine);
                if (right.isNIL()) {
                  return F.NIL;
                }
                return convergence.isTrue() ? F.Plus(left, right)
                    : withPoleConditions(engine.evaluate(F.Plus(left, right)),
                        F.list(convergence), engine);
              }
              if (singularPoint.isRealResult() && singularPoint.isNumericFunction()
                  && !(isNumericOrInfinite(lower) && isNumericOrInfinite(upper))
                  // a pole at a limit is decided by the limit of the antiderivative there
                  && !S.PossibleZeroQ.ofQ(engine, F.Subtract(singularPoint, lower))
                  && !S.PossibleZeroQ.ofQ(engine, F.Subtract(singularPoint, upper))) {
                IExpr atPole =
                    engine.evalQuiet(F.Limit(function, F.Rule(x, singularPoint)));
                IAST outside = F.Or(
                    F.And(F.Less(singularPoint, lower), F.Less(singularPoint, upper)),
                    F.And(F.Greater(singularPoint, lower), F.Greater(singularPoint, upper)));
                if ((atPole.isIndeterminate() || atPole.isDirectedInfinity())
                    && !poleConditions.contains(outside)) {
                  // a pole of the function and of the integrand is found twice
                  poleConditions.append(outside);
                }
              }
            }
          }
        }
      }
    }


    if (!rootSumPoles.isTrue() && !poleConditions.contains(rootSumPoles)) {
      poleConditions.append(rootSumPoles);
    }

    IExpr growth = S.True;
    if (upper.isInfinity()) {
      growth = LogarithmicSubstitution.growthCondition(integrand, x, engine);
      if (growth.isFalse()) {
        return F.NIL;
      }
      if (!growth.isTrue() && !poleConditions.contains(growth)) {
        poleConditions.append(growth);
      }
    }

    // Standard Newton-Leibniz
    IExpr diff = engine.evaluate(F.Subtract(upper, lower));
    if (S.PossibleZeroQ.ofQ(engine, diff)) {
      return F.C0;
    }
    IExpr lowerDirection, upperDirection;
    if (diff.isNegativeResult()) {
      lowerDirection = F.Rule(F.Direction, F.C1);
      upperDirection = F.Rule(F.Direction, F.CN1);
    } else {
      lowerDirection = F.Rule(F.Direction, F.CN1);
      upperDirection = F.Rule(F.Direction, F.C1);
    }
    // quiet: an Infinity-Infinity inside of the limit is no message of the integral
    IExpr lowerLimit = limitTermwise(function, x, lower, lowerDirection, engine)
        .orElseGet(() -> engine.evalQuiet(F.Limit(function, F.Rule(x, lower), lowerDirection)));
    if (lowerLimit.isIndeterminate()) {
      // The limit of the antiderivative was not found, which says nothing about the integral:
      // Log(x)/(x^2+a^2) converges on {x,0,Infinity}, and was said not to.
      return F.NIL;
    }
    if (!lowerLimit.isFreeAST(S.Limit) || isUnsettledInfinity(lowerLimit)) {
      // the limit stayed unevaluated - neither convergence nor divergence can be decided, so
      // don't assemble a result containing raw Limit() calls; leave the integral unevaluated.
      // First: the Infinity of its rule x->Infinity is no divergence. Infinities which didn't
      // cancel, Infinity-I*Infinity/c+..., say nothing either.
      return F.NIL;
    }
    if (!lowerLimit.isSpecialsFree() || lowerLimit.isInterval() || lowerLimit.isIntervalData()) {
      return divergence(originalAST, lowerLimit, x, engine);
    }
    // quiet: an Infinity-Infinity inside of the limit is no message of the integral
    IExpr upperLimit = limitTermwise(function, x, upper, upperDirection, engine)
        .orElseGet(() -> engine.evalQuiet(F.Limit(function, F.Rule(x, upper), upperDirection)));
    if (!growth.isTrue() && !upperLimit.isFreeAST(S.Limit)) {
      // Cosh(w*x)/E^(3*x) has a limit under the condition of the integral only
      upperLimit = IAssumptions.withExtended(growth, engine,
          () -> engine.evalQuiet(F.Limit(function, F.Rule(x, upper), upperDirection)));
    }
    if (upperLimit.isIndeterminate()) {
      // The limit of the antiderivative was not found, which says nothing about the integral:
      // Log(x)/(x^2+a^2) converges on {x,0,Infinity}, and was said not to.
      return F.NIL;
    }
    if (!upperLimit.isFreeAST(S.Limit) || isUnsettledInfinity(upperLimit)) {
      return F.NIL;
    }
    if (!upperLimit.isSpecialsFree() || upperLimit.isInterval() || upperLimit.isIntervalData()) {
      return divergence(originalAST, upperLimit, x, engine);
    }
    lowerLimit = withEvaluatedRootSums(lowerLimit, engine);
    upperLimit = withEvaluatedRootSums(upperLimit, engine);
    // Gamma(k,0) is Gamma(k) for Re(k)>0; otherwise the integral doesn't converge
    lowerLimit = withoutValuesAtZero(lowerLimit, poleConditions, engine);
    if (lowerLimit.isNIL()) {
      // Integral of `1` does not converge on `2`.
      return Errors.printMessage(S.Integrate, "idiv",
          F.List(originalAST.arg1(), originalAST.arg2()), engine);
    }
    upperLimit = withoutValuesAtZero(upperLimit, poleConditions, engine);
    if (upperLimit.isNIL()) {
      // Integral of `1` does not converge on `2`.
      return Errors.printMessage(S.Integrate, "idiv",
          F.List(originalAST.arg1(), originalAST.arg2()), engine);
    }
    // a complex argument of Log or ExpIntegralEi crossing the negative real axis inside the
    // interval: the antiderivative jumps there, the integral doesn't
    final IExpr jumps = branchCutJumps(function, x, lower, upper, engine);
    final boolean isUndecided = jumps.isNIL();
    if (!isUndecided && !jumps.isZero()) {
      upperLimit = engine.evaluate(F.Subtract(upperLimit, jumps));
    }

    if (upperLimit.isAST() && lowerLimit.isAST()) {
      IExpr bDenominator = engine.evaluate(F.Denominator(upperLimit));
      IExpr aDenominator = engine.evaluate(F.Denominator(lowerLimit));
      if (bDenominator.equals(aDenominator)) {
        IExpr quotient = engine.evaluate(F.Divide(
            F.Subtract(F.Numerator(upperLimit), F.Numerator(lowerLimit)), bDenominator));
        if (contradictsQuadrature(function, integrand, x, lower, upper, quotient, isUndecided,
            engine)) {
          return F.NIL;
        }
        if (upperLimit.isNumericFunction() && lowerLimit.isNumericFunction()) {
          return withPoleConditions(realForm(quotient, integrand, engine), poleConditions,
              engine);
        }
        if (quotient.leafCount() < 200) {
          // a common factor of the parameters: (b-a)*Pi/(a*b*(b-a)*(a+b)) is undefined at a==b
          IExpr cancelled = engine.evalQuiet(F.Cancel(quotient));
          if (cancelled.isPresent() && cancelled.isFree(S.Cancel)
              && cancelled.leafCount() < quotient.leafCount()) {
            quotient = cancelled;
          }
        }
        return withPoleConditions(
            onRealPartOfExponents(quotient, integrand, x, engine), poleConditions, engine);
      }
    }
    IExpr difference = engine.evaluate(F.Subtract(upperLimit, lowerLimit));
    // distribute constant factors over sums
    // 2*(2-2*Log(2)+Log(2)^2) -> 4-4*Log(2)+2*Log(2)^2
    for (int i = 0; i < 3; i++) {
      IExpr expanded = F.expand(difference, false, true, true);
      if (expanded.equals(difference)) {
        break;
      }
      difference = engine.evaluate(expanded);
    }
    if (contradictsQuadrature(function, integrand, x, lower, upper, difference, isUndecided,
        engine)) {
      return F.NIL;
    }
    return withPoleConditions(
        onRealPartOfExponents(realForm(difference, integrand, engine), integrand, x, engine),
        poleConditions, engine);
  }

  /**
   * The limit with the summands of its <code>RootSum</code> parts evaluated, which the pure function
   * holds: <code>Log(0-#1)</code> is <code>Log(-#1)</code>.
   */
  private static IExpr withEvaluatedRootSums(IExpr limit, EvalEngine engine) {
    if (limit.isFree(S.RootSum)) {
      return limit;
    }
    final IExpr evaluated = limit.replaceAll(e -> e.isAST(S.RootSum, 3) && e.second().isAST(S.Function, 2)
        ? ((IAST) e).setAtCopy(2, F.Function(engine.evalQuiet(e.second().first())))
        : F.NIL);
    return evaluated.isPresent() ? engine.evaluate(evaluated) : limit;
  }

  /** The largest order of a zero in {@link #convergenceAtZeroOf}. */
  private static final int MAX_ZERO_ORDER = 4;

  /**
   * The condition under which the integrand with symbolic powers of functions which are zero at a
   * point inside of the interval is integrable there: <code>Re(k) &gt; -1</code> for
   * <code>(Log(2)-x)^k*E^(-x)</code> at <code>Log(2)</code>. The limits of an antiderivative at
   * the point don't show it, if they are taken for one sign of <code>k</code>.
   *
   * @return <code>True</code> if no condition is needed or known
   */
  private static IExpr convergenceAtZeroOf(IExpr integrand, IExpr x, IExpr point,
      EvalEngine engine) {
    final IASTAppendable conditions = F.ast(S.And);
    for (IExpr term : integrand.isPlus() ? (IAST) integrand : F.Plus(integrand)) {
      final IASTAppendable exponent = F.PlusAlloc(4);
      boolean isSymbolic = false;
      for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
        final boolean isPower = factor.isPower() && factor.exponent().isFree(x);
        final int order = orderOfZero(isPower ? factor.base() : factor, x, point, engine);
        if (order > 0) {
          final IExpr k = isPower ? factor.exponent() : F.C1;
          isSymbolic |= !k.isNumericFunction(true);
          exponent.append(F.Times(F.ZZ(order), k));
        }
      }
      if (isSymbolic) {
        final IExpr condition =
            engine.evaluate(F.Refine(F.Greater(F.Re(F.Expand(exponent)), F.CN1)));
        if (!conditions.contains(condition)) {
          conditions.append(condition);
        }
      }
    }
    return conditions.isEmpty() ? S.True : engine.evaluate(conditions);
  }

  /** The order of the zero of <code>g</code> at <code>point</code>, or <code>0</code>. */
  private static int orderOfZero(IExpr g, IExpr x, IExpr point, EvalEngine engine) {
    if (g.isFree(x)) {
      return 0;
    }
    IExpr derivative = g;
    for (int order = 0; order <= MAX_ZERO_ORDER; order++) {
      final IExpr value = engine.evalQuiet(F.subst(derivative, x, point));
      if (!value.isSpecialsFree()) {
        return 0;
      }
      if (!value.isZero() && !engine.evalTrue(F.PossibleZeroQ(value))) {
        return order;
      }
      derivative = engine.evalQuiet(F.D(derivative, x));
    }
    return 0;
  }

  /**
   * The limit of an antiderivative with <code>Gamma(a,0)</code> as <code>Gamma(a)</code> and
   * <code>ExpIntegralE(n,0)</code> as <code>1/(n-1)</code>, which are finite for
   * <code>Re(a) &gt; 0</code> and <code>Re(n) &gt; 1</code>.
   *
   * @param conditions the conditions which the assumptions don't decide are appended
   * @return {@link F#NIL} if a condition doesn't hold
   */
  private static @AllowNIL IExpr withoutValuesAtZero(IExpr limit, IASTAppendable conditions,
      EvalEngine engine) {
    if (limit.isFree(e -> isValueAtZero(e), true)) {
      return limit;
    }
    final boolean[] diverges = new boolean[1];
    final IExpr finite = limit.replaceAll(e -> {
      if (!isValueAtZero(e)) {
        return F.NIL;
      }
      final IExpr a = e.isAST(S.Gamma, 3) ? e.first() : F.Plus(F.CN1, e.first());
      final IExpr condition = engine.evaluate(F.Refine(F.Greater(F.Re(a), F.C0)));
      if (condition.isFalse()) {
        diverges[0] = true;
      } else if (!condition.isTrue() && !conditions.contains(condition)) {
        conditions.append(condition);
      }
      return e.isAST(S.Gamma, 3) ? F.Gamma(a) : F.Power(a, F.CN1);
    });
    return diverges[0] ? F.NIL : engine.evaluate(finite);
  }

  private static boolean isValueAtZero(IExpr e) {
    return (e.isAST(S.Gamma, 3) || e.isAST(S.ExpIntegralE, 3)) && e.second().isZero();
  }

  /**
   * A value with <code>Cosh(c)</code> and <code>Sinh(c)</code> of constants, which come from the
   * exponential integral of a complex argument, in terms of <code>E^c</code> if it is shorter:
   * <code>Pi/E^2</code> for <code>Pi*Cosh(2)-Pi*Sinh(2)</code>.
   */
  private static IExpr exponentialForm(IExpr value, IExpr integrand, EvalEngine engine) {
    if (value.isFree(S.Cosh) || value.isFree(S.Sinh) || !value.isNumericFunction(true)
        || !integrand.isFree(S.Cosh) || !integrand.isFree(S.Sinh)) {
      return value;
    }
    final IExpr exponentials = engine.evaluate(F.Expand(F.TrigToExp(value)));
    return exponentials.leafCount() < value.leafCount() ? exponentials : value;
  }

  /**
   * Whether the point is real for all values of its parameters: <code>-Sqrt(1-a)</code> isn't for
   * <code>a&gt;0</code>, but the comparisons <code>-Infinity&lt;-Sqrt(1-a)&lt;Infinity</code> are
   * decided as <code>True</code>.
   */
  private static boolean isProvedReal(IExpr point, EvalEngine engine) {
    if (point.isNumericFunction(true)) {
      return point.isRealResult();
    }
    return engine.evalQuiet(F.Refine(F.Element(point, S.Reals))).isTrue();
  }

  /**
   * Whether the point has a nonzero imaginary part for all values of its parameters, like
   * <code>I*a</code> for <code>a&lt;0</code> and <code>-I-a</code> for a real <code>a</code>.
   */
  private static boolean isProvedNonReal(IExpr point, EvalEngine engine) {
    if (point.isAST(S.ConditionalExpression, 3)) {
      return isProvedNonReal(point.first(), engine);
    }
    if (engine.getAssumptions() == null || !hasComplexNumber(point)) {
      return false;
    }
    for (IExpr parameter : new VariablesSet(point).getArrayList()) {
      final ISymbol real = AbstractAssumptions.assumeReal(parameter);
      if (!parameter.isRealResult() && (real == null || !real.isTrue())) {
        return false;
      }
    }
    final IExpr im = engine.evalQuiet(F.ComplexExpand(F.Im(point)));
    if (!im.isFree(S.Im, true) || !im.isFree(S.Re, true) || !im.isFree(S.Arg, true)) {
      return false;
    }
    final IExpr numerator = engine.evalQuiet(F.Numerator(F.Together(im)));
    return numerator.isNumericFunction(true) ? !numerator.isPossibleZero(false)
        : isRefinedTrue(F.Greater(im, F.C0), engine) || isRefinedTrue(F.Less(im, F.C0), engine);
  }

  /** Whether the relation follows from the assumptions which are in force. */
  private static boolean isRefinedTrue(IExpr relation, EvalEngine engine) {
    return AssumptionFunctions.refineAssumptions(relation, engine.getAssumptions(), engine)
        .isTrue();
  }

  /** Whether the relation holds between numbers, or follows from the assumptions. */
  private static boolean isProvedTrue(IExpr relation, EvalEngine engine) {
    return engine.evalTrue(relation)
        || (engine.getAssumptions() != null && isRefinedTrue(relation, engine));
  }

  /**
   * The condition that a rational integrand, whose antiderivative has a <code>RootSum</code>, has
   * no pole between the limits. Poles over the rational numbers between numeric limits are found by
   * {@link #hasNonIntegrablePole(IExpr, IAST, EvalEngine)}. Everything else is examined here: the
   * numerical roots if the denominator has no parameters, else the condition on the parameters, and
   * for a symbolic limit the condition on the limits.
   *
   * @return {@link S#True} if there is no such pole or the integral isn't of this kind,
   *         {@link F#NIL} if a pole lies between the limits or the condition isn't found
   */
  private static @AllowNIL IExpr rootSumPoleCondition(IExpr function, IExpr integrand, IExpr x,
      IExpr lower, IExpr upper, EvalEngine engine) {
    if (function.isFree(S.RootSum)
        || !integrand.isRationalFunctionShape(part -> part.isFree(x, true) || part.equals(x))) {
      return S.True;
    }
    final boolean numericLimits = isNumericOrInfinite(lower) && isNumericOrInfinite(upper);
    final IExpr denominator =
        engine.evalQuiet(F.Expand(F.Denominator(F.Together(integrand)), x));
    final IExpr coefficients = engine.evalQuiet(F.CoefficientList(denominator, x));
    if (!coefficients.isList()
        || (numericLimits && ((IAST) coefficients).forAll(IExpr::isRational))) {
      return S.True;
    }
    final IAST parameters = parametersOf(denominator, x);
    if (parameters.isNIL()) {
      return F.NIL;
    }
    if (parameters.isEmpty() && numericLimits) {
      return hasRootNearInterval(denominator, x, lower, upper, engine) ? F.NIL : S.True;
    }
    IASTAppendable conditions = F.ast(S.And, 2);
    for (IExpr polynomial : rootSumPolynomials(function, x, engine)) {
      IExpr eq = F.Equal(polynomial, F.C0);
      if (!isPoleOf(eq, denominator, x, engine)) {
        // a sum over the residues, not over the poles
        eq = F.Equal(denominator, F.C0);
      }
      IExpr condition = parameters.isEmpty() //
          ? realRootsOutside(eq.first(), x, lower, upper, engine)
          : withNonRealRoots(noRootBetween(eq, x, lower, upper, engine), eq, x, engine);
      if (condition.isNIL() || condition.isFalse()) {
        return F.NIL;
      }
      if (!conditions.contains(condition)) {
        conditions.append(condition);
      }
    }
    return engine.evaluate(conditions.oneIdentity1());
  }

  /**
   * The condition that every real root of a polynomial with numeric coefficients lies on the same
   * side of both limits.
   *
   * @return {@link F#NIL} if the real roots aren't found
   */
  private static @AllowNIL IExpr realRootsOutside(IExpr polynomial, IExpr x, IExpr lower,
      IExpr upper, EvalEngine engine) {
    IExpr coefficients = engine.evalQuiet(F.CoefficientList(polynomial, x));
    if (!coefficients.isList()) {
      return F.NIL;
    }
    if (!((IAST) coefficients).forAll(IExpr::isRealResult)) {
      return hasRootNearInterval(polynomial, x, F.CNInfinity, F.CInfinity, engine) ? F.NIL
          : S.True;
    }
    final int degree = coefficients.argSize() - 1;
    IASTAppendable conditions = F.ast(S.And, degree);
    for (int k = 1; k <= degree; k++) {
      // the real roots come first, in ascending order
      IExpr root = engine.evalQuiet(rootObject(polynomial, x, k));
      IExpr value = engine.evalQuiet(F.N(root));
      if (!value.isNumber()) {
        return F.NIL;
      }
      if (!value.isReal()) {
        break;
      }
      conditions.append(F.Or(F.And(F.Less(root, lower), F.Less(root, upper)),
          F.And(F.Greater(root, lower), F.Greater(root, upper))));
    }
    return engine.evaluate(conditions.oneIdentity1());
  }

  /** <code>Root(polynomial, k)</code> for a polynomial in <code>x</code> without slots. */
  private static IExpr rootObject(IExpr polynomial, IExpr x, int k) {
    return F.ternaryAST3(S.Root, F.Function(F.subst(polynomial, x, F.Slot1)), F.ZZ(k), F.C0);
  }

  /** The polynomials of all <code>RootSum</code> parts of <code>function</code> at <code>x</code>. */
  private static java.util.Set<IExpr> rootSumPolynomials(IExpr function, IExpr x,
      EvalEngine engine) {
    java.util.Set<IExpr> polynomials = new java.util.LinkedHashSet<>();
    function.has(e -> {
      if (e.isAST(S.RootSum, 3)) {
        polynomials.add(engine.evalQuiet(F.unaryAST1(e.first(), x)));
      }
      return false;
    }, true);
    return polynomials;
  }

  /**
   * Whether a polynomial with numeric coefficients has a root in the closed interval, or one so
   * near to it that its numerical value doesn't tell, or no roots are found.
   */
  private static boolean hasRootNearInterval(IExpr polynomial, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    final double a = lower.isNegativeInfinity() ? Double.NEGATIVE_INFINITY : lower.evalfNaN();
    final double b = upper.isInfinity() ? Double.POSITIVE_INFINITY : upper.evalfNaN();
    if (Double.isNaN(a) || Double.isNaN(b)) {
      return true;
    }
    IExpr roots = engine.evalQuiet(F.binaryAST2(S.NSolve, F.Equal(polynomial, F.C0), x));
    if (!roots.isList() || roots.argSize() == 0) {
      return true;
    }
    for (IExpr solution : (IAST) roots) {
      IExpr root = valueOf(solution, x);
      if (!root.isNumber()) {
        return true;
      }
      final Complex z = root.evalfc();
      // a double root has only half of the digits
      final double margin = 1.0e-7 * (1.0 + z.norm());
      if (Math.abs(z.getImaginary()) <= margin && z.getReal() >= a - margin
          && z.getReal() <= b + margin) {
        return true;
      }
    }
    return false;
  }

  /** The roots of the equation: those found between the bounds, or else all of them. */
  private static IAST rootsOf(IExpr eq, IExpr x, IAST solved, EvalEngine engine) {
    if (!solved.isEmpty()) {
      return solved;
    }
    IExpr all = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Solve(eq, x)),
        MachineProfile.millis(REDUCE_CONDITION_MILLIS));
    return all.isList() ? (IAST) all : solved;
  }

  /**
   * Whether a root of a pole equation depends on parameters such that neither its position inside
   * or outside of the interval nor that it isn't real is proved: <code>Sqrt(1-a)</code> for
   * <code>a&gt;0</code>.
   */
  private static boolean hasUndecidedPoint(IAST solved, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    for (IExpr solution : solved) {
      IExpr point = valueOf(solution, x);
      if (point.isNIL() || point.isNumericFunction(true) || isNonRealConstant(point)) {
        continue;
      }
      if (engine.evalQuiet(F.Refine(F.Element(point, S.Reals))).isFalse()
          || isProvedNonReal(point, engine)) {
        continue;
      }
      if (isProvedReal(point, engine) && (engine.evalTrue(F.And(F.Less(lower, point),
          F.Less(point, upper)))
          || engine.evalTrue(F.Or(F.LessEqual(point, lower), F.GreaterEqual(point, upper))))) {
        continue;
      }
      return true;
    }
    return false;
  }

  /**
   * Whether the polynomial equation <code>eq</code> in <code>x</code> gives poles of the
   * integrand: its polynomial divides the denominator. A branch point of the antiderivative, like
   * the zero of <code>a*x+2</code> in <code>Sqrt((a*x+2)^2)</code>, is none.
   */
  private static boolean isPoleOf(IExpr eq, IExpr denominator, IExpr x, EvalEngine engine) {
    if (!eq.isEqual()) {
      return false;
    }
    IExpr polynomial = engine.evaluate(F.Subtract(eq.first(), eq.second()));
    // without other factors, like the E^x of E^(-x)/(x+a)
    final IExpr factors = denominator.isTimes()
        ? ((IAST) denominator).select(factor -> factor.isPolynomial(F.list(x))).oneIdentity1()
        : denominator;
    if (polynomial.isFree(x) || !polynomial.isPolynomial(F.list(x))
        || !factors.isPolynomial(F.list(x))) {
      return false;
    }
    return engine.evalQuiet(F.PolynomialRemainder(factors, polynomial, x)).isZero();
  }

  /** The denominator of the integrand, computed once and kept in <code>cache[0]</code>. */
  private static IExpr integrandDenominator(IExpr integrand, IExpr[] cache, EvalEngine engine) {
    if (cache[0] == null) {
      cache[0] = engine.evaluate(F.Denominator(F.Together(integrand)));
    }
    return cache[0];
  }

  /**
   * The condition that no root of the pole equation lies between the limits also for values of
   * the parameters which are not real: <code>condition</code> is found over the reals. For
   * <code>x==a</code> it holds for <code>a&notin;Reals</code>, for <code>x==a^2</code> not, as
   * <code>a==I</code> gives the real root <code>-1</code>.
   *
   * @param condition the condition for real parameters
   * @return {@link F#NIL} if <code>condition</code> is {@link F#NIL}
   */
  private static @AllowNIL IExpr withNonRealRoots(IExpr condition, IExpr eq, IExpr x,
      EvalEngine engine) {
    if (condition.isNIL() || condition.isFalse()) {
      return condition;
    }
    IAST parameters = parametersOf(eq, x);
    if (parameters.isNIL() || parameters.isEmpty()
        || parameters.forAll(p -> engine.evalTrue(F.Element(p, S.Reals)))) {
      return condition;
    }
    // all roots: those between the limits may leave out the ones which are real for other values
    IAST roots = rootsOf(eq, x, F.CEmptyList, engine);
    if (roots.isEmpty()) {
      return condition;
    }
    IExpr realParameters = realCondition(parameters);
    IASTAppendable nonReal = F.ast(S.And, roots.argSize());
    boolean cubicFormula = false;
    for (IExpr solution : roots) {
      IExpr point = valueOf(solution, x);
      if (point.isNIL()) {
        return condition;
      }
      cubicFormula |= point.has(e -> isNestedCubeRoot(e), true);
      nonReal.append(F.NotElement(point, S.Reals));
    }
    if (cubicFormula) {
      // three real roots of a cubic are sums of complex numbers in this formula, whose numerical
      // value keeps an imaginary part. A Root object is real exactly if the root is
      IExpr polynomial = engine.evaluate(F.Expand(F.Subtract(eq.first(), eq.second()), x));
      IExpr degree = engine.evaluate(F.Exponent(polynomial, x));
      if (!polynomial.isFree(e -> e.isAST(S.Slot), true) || degree.toIntDefault() < 3) {
        return F.And(realParameters, condition);
      }
      nonReal = F.ast(S.And, degree.toIntDefault());
      for (int k = 1; k <= degree.toIntDefault(); k++) {
        nonReal.append(F.NotElement(rootObject(polynomial, x, k), S.Reals));
      }
    }
    if (parameters.argSize() == 1 && roots.argSize() == 1) {
      // a root c*p+d with real numbers c!=0 and d is real exactly for a real p
      IExpr p = parameters.arg1();
      IExpr root = valueOf(roots.arg1(), x);
      IExpr c = engine.evaluate(F.D(root, p));
      IExpr d = engine.evaluate(F.Subtract(root, F.Times(c, p)));
      if (c.isRealResult() && !c.isZero() && d.isRealResult()) {
        return F.Or(F.NotElement(p, S.Reals), condition);
      }
    }
    return F.Or(nonReal.oneIdentity1(), F.And(realParameters, condition));
  }

  /**
   * The condition that no root is real, for real parameters: <code>c != 0</code> for the root
   * <code>2*I*c</code>.
   *
   * @return {@link F#NIL} if a parameter isn't real or a root has another form
   */
  private static @AllowNIL IExpr nonRealCondition(IAST roots, IExpr x, EvalEngine engine) {
    final IASTAppendable conditions = F.ast(S.And, roots.argSize());
    for (IExpr solution : roots) {
      final IExpr point = valueOf(solution, x);
      if (point.isNIL()) {
        return F.NIL;
      }
      if (isNonRealConstant(point) || isProvedNonReal(point, engine)) {
        continue;
      }
      final IAST parameters = new VariablesSet(point).getVarList();
      if (!hasComplexNumber(point) || !point.isPolynomial(parameters)
          || !parameters.forAll(p -> engine.evalTrue(F.Element(p, S.Reals)))) {
        return F.NIL;
      }
      final IExpr im = engine.evalQuiet(F.ComplexExpand(F.Im(point)));
      if (!im.isPolynomial(parameters) || im.isZero()) {
        return F.NIL;
      }
      final IExpr nonZero = engine.evalQuiet(F.Reduce(F.Unequal(im, F.C0), parameters, S.Reals));
      conditions.append(nonZero.isFreeAST(S.Reduce) ? nonZero : F.Unequal(im, F.C0));
    }
    return engine.evaluate(conditions);
  }

  /**
   * Whether the antiderivative has a denominator like <code>n</code> or <code>m-n</code> which is
   * zero for integers the assumptions allow, and the value of the integral doesn't show it any
   * more: <code>Sin(n*x)/n</code> gives <code>0</code> on <code>{x, 0, 2*Pi}</code>, which is wrong
   * for <code>n == 0</code>.
   */
  private static boolean losesSpecialInteger(IExpr antiderivative, IExpr value, IExpr x,
      IExpr assumptions, EvalEngine engine) {
    if (!assumptions.isAST() || assumptions.isFree(S.Integers, true)) {
      return false;
    }
    final IAST integers = new VariablesSet(antiderivative).getVarList()
        .select(v -> !v.equals(x) && engine.getAssumptions() != null
            && engine.getAssumptions().isInteger(v));
    if (integers.isEmpty()) {
      return false;
    }
    final java.util.Set<IExpr> denominators = new java.util.LinkedHashSet<IExpr>();
    antiderivative.has(e -> {
      if (e.isPower() && e.exponent().isNegative() && e.isFree(x)
          && e.base().isPolynomial(integers) && !e.base().isFree(v -> integers.contains(v), true)) {
        final IExpr factored = engine.evalQuiet(F.Factor(e.base()));
        for (IExpr factor : factored.isTimes() ? (IAST) factored : F.Times(factored)) {
          denominators.add(factor.isPower() ? factor.base() : factor);
        }
      }
      return false;
    }, true);
    final IExpr plain = value.isConditionalExpression() ? value.first() : value;
    final IExpr shown = engine.evalQuiet(F.Denominator(F.Together(plain)));
    for (IExpr denominator : denominators) {
      if (denominator.isFree(v -> integers.contains(v), true)
          || engine.evalQuiet(F.PolynomialGCD(shown, denominator)).equals(denominator)) {
        continue;
      }
      // the assumptions which are in force would be dropped from the statement as true
      final IExpr special = IAssumptions.with((IAssumptions) null, engine,
          () -> TimeLimits.evaluateOrNil(
              F.Quiet(
                  F.Reduce(F.And(F.Equal(denominator, F.C0), assumptions), integers, S.Integers)),
              REDUCE_CONDITION_MILLIS));
      if (!special.isFalse()) {
        return true;
      }
    }
    return false;
  }

  /** Whether <code>e</code> is a root of an index other than 2, 4, 8... with a root inside. */
  private static boolean isNestedCubeRoot(IExpr e) {
    if (!e.isPower() || !e.exponent().isFraction()) {
      return false;
    }
    final int index = ((IFraction) e.exponent()).denominator().toIntDefault();
    return (index & (index - 1)) != 0
        && e.base().has(b -> b.isPower() && b.exponent().isFraction(), true);
  }

  /**
   * The condition on the parameters, and on the symbols in the bounds, under which the polynomial
   * equation <code>eq</code> in <code>x</code> has no real root between the bounds, refined by the
   * assumptions.
   *
   * @return {@link F#NIL} if it isn't found in time
   */
  private static @AllowNIL IExpr noRootBetween(IExpr eq, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    IAST parameters = parametersOf(eq, x);
    if (parameters.isNIL() || parameters.isEmpty()) {
      return F.NIL;
    }
    // a pole at a finite bound makes the integral diverge too
    IExpr inside = F.And(eq, F.LessEqual(lower, x), F.LessEqual(x, upper));
    IAST variables = parameters;
    if (!isNumericOrInfinite(lower) || !isNumericOrInfinite(upper)) {
      IASTAppendable all = parameters.copyAppendable();
      for (IExpr v : new VariablesSet(F.List(lower, upper)).getVarList()) {
        if (!all.contains(v)) {
          all.append(v);
        }
      }
      variables = all;
      if (!lower.isDirectedInfinity() && !upper.isDirectedInfinity()) {
        // the order of the bounds isn't known
        inside = F.And(eq, F.Or(F.And(F.LessEqual(lower, x), F.LessEqual(x, upper)),
            F.And(F.LessEqual(upper, x), F.LessEqual(x, lower))));
      }
    }
    if (lower.isNegativeInfinity() && upper.isInfinity()) {
      inside = eq;
    } else if (lower.isNegativeInfinity()) {
      inside = F.And(eq, F.LessEqual(x, upper));
    } else if (upper.isInfinity()) {
      inside = F.And(eq, F.LessEqual(lower, x));
    }
    IExpr reduced = TimeLimits.evaluateOrNil(
        F.Quiet(F.Reduce(F.Not(F.Exists(x, inside)), variables, S.Reals)),
        MachineProfile.millis(2000));
    if (!reduced.isPresent() || !reduced.isFree(S.Reduce, true)) {
      return F.NIL;
    }
    return engine.evalQuiet(F.Refine(reduced));
  }

  /**
   * A numeric constant with a nonzero imaginary part, like <code>-I</code> or
   * <code>(-1)^(1/4)</code>: no point of a real interval.
   */
  private static boolean isNonRealConstant(IExpr point) {
    if (!point.isNumericFunction(true) || point.isRealResult()) {
      return false;
    }
    try {
      Complex c = point.evalfc();
      return Math.abs(c.getImaginary()) > 1.0e-12 * (1.0 + c.norm());
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /** Test if a limit of integration is a number or an infinity, free of parameters. */
  private static boolean isNumericOrInfinite(IExpr limit) {
    return limit.isNumericFunction() || limit.isInfinity() || limit.isNegativeInfinity();
  }

  /**
   * A value under conditions <code>p &gt; c</code> or <code>p &lt; c</code> on the exponents
   * <code>p</code> of powers in the integrand, which come from the limits at the ends of the
   * interval, with the conditions on <code>Re(p)</code>.
   */
  private static IExpr onRealPartOfExponents(IExpr value, IExpr integrand, IExpr x,
      EvalEngine engine) {
    if (!value.isAST(S.ConditionalExpression, 3)) {
      return value;
    }
    final VariablesSet parameters = new VariablesSet();
    integrand.has(e -> {
      if (e.isPower() && !e.base().isFree(x) && e.exponent().isFree(x)) {
        parameters.addVarList(e.exponent());
      }
      return false;
    }, true);
    if (parameters.isEmpty()) {
      return value;
    }
    final IExpr condition = value.second();
    final IAST parts = condition.isAnd() ? (IAST) condition : F.And(condition);
    final IExpr onRealPart = parts.map(part -> {
      final boolean isBound = (part.isAST(S.Greater, 3) || part.isAST(S.Less, 3))
          && part.second().isReal() && !part.first().isNumber();
      if (!isBound) {
        return part;
      }
      final VariablesSet variables = new VariablesSet(part.first());
      return variables.getVarList().forAll(parameters::contains)
          ? F.Refine(onRealPart(value.first(), part, engine))
          : part;
    });
    return engine.evaluate(F.ConditionalExpression(value.first(), onRealPart));
  }

  /** The time in milliseconds after which the simplification of a pole condition is given up. */
  private static final long REDUCE_CONDITION_MILLIS = 2000L;

  /**
   * The value of a definite integral, valid where none of the poles lies between the limits.
   *
   * @return {@link F#NIL} if a pole lies between the limits for every value of the parameters
   */
  private static @AllowNIL IExpr withPoleConditions(IExpr integral, IAST poleConditions,
      EvalEngine engine) {
    if (integral.isNIL()) {
      return integral;
    }
    final IExpr value = withSettledSigns(integral, engine);
    if (poleConditions.isEmpty()) {
      return value;
    }
    if (value.isAST(S.ConditionalExpression, 3)) {
      // the conditions of the value and of the poles are reduced together
      IASTAppendable all = poleConditions.copyAppendable();
      for (IExpr part : value.second().isAnd() ? (IAST) value.second() : F.And(value.second())) {
        if (!all.contains(part)) {
          all.append(part);
        }
      }
      return withPoleConditions(value.first(), all, engine);
    }
    IExpr condition = withSettledSigns(engine.evaluate(F.And(poleConditions.toArray(1))), engine);
    // a condition on a real or imaginary part is one for a complex parameter
    IAST variables = condition.isFree(e -> e == S.Re || e == S.Im, true)
        ? new VariablesSet(condition).getVarList()
        : F.CEmptyList;
    if (variables.argSize() == 1 && condition.isAnd()) {
      // one condition per pole: Sin(d)>-2 is True, but not as a part of a conjunction
      final IExpr variable = variables.arg1();
      IASTAppendable parts = F.ast(S.And, condition.argSize());
      for (IExpr part : (IAST) condition) {
        IExpr reduced = TimeLimits.callOrNil(engine,
            () -> engine.evalQuiet(F.Reduce(part, variable, S.Reals)), REDUCE_CONDITION_MILLIS);
        parts.append(reduced.isTrue() || reduced.isFalse() ? reduced : part);
      }
      condition = engine.evaluate(parts);
    }
    if (variables.argSize() == 1 && !condition.isTrue() && !condition.isFalse()) {
      // one condition per pole: 1<d && -1<d is d>1. Only a simpler form is taken, so a Reduce
      // which takes long is given up
      final IExpr variable = variables.arg1();
      final IExpr unreduced = condition;
      IExpr reduced = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Reduce(unreduced, variable, S.Reals)), REDUCE_CONDITION_MILLIS);
      if (reduced.isTrue() || reduced.isFalse() || (reduced.isPresent()
          && !reduced.isAST(S.Reduce) && reduced.leafCount() < condition.leafCount())) {
        condition = reduced;
      }
    }
    if (condition.isTrue()) {
      return value;
    }
    if (condition.isFalse()) {
      // a pole lies between the limits for every value of the parameters
      return F.NIL;
    }
    // the value only matters where the condition holds: Sqrt(-1/(2-c)) is 1/Sqrt(-2+c) for c>2
    final IExpr cond = condition;
    IExpr refined = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Simplify(value, cond)), REDUCE_CONDITION_MILLIS);
    if (refined.isPresent() && refined.isFree(S.Simplify)
        && refined.leafCount() <= value.leafCount()) {
      return F.ConditionalExpression(refined, condition);
    }
    return F.ConditionalExpression(value, condition);
  }

  /**
   * The value or condition with each <code>Sign(p)</code> which the assumptions decide as a number,
   * and without the condition that a reciprocal isn't zero.
   */
  private static IExpr withSettledSigns(IExpr expr, EvalEngine engine) {
    if (expr.isFree(S.Sign) && expr.isFree(S.Unequal)) {
      return expr;
    }
    final boolean hasAssumptions = engine.getAssumptions() != null;
    final IExpr settled = expr.replaceAll(e -> {
      if (e.isAST(S.Unequal, 3)) {
        return e.second().isZero() && e.first().isPower()
            && e.first().exponent().isNegativeResult() ? S.True : F.NIL;
      }
      if (!hasAssumptions || !e.isAST(S.Sign, 2)) {
        return F.NIL;
      }
      return isRefinedTrue(F.Greater(e.first(), F.C0), engine) ? F.C1
          : isRefinedTrue(F.Less(e.first(), F.C0), engine) ? F.CN1 : F.NIL;
    });
    return settled.isPresent() ? engine.evaluate(settled) : expr;
  }

  /** The leaf count from which a root of a polynomial is replaced by its Root object. */
  private static final int ROOT_OBJECT_LEAF_COUNT = 40;

  /**
   * The solutions <code>{x->v}</code> of the polynomial equation <code>eq</code> with rational
   * coefficients with each large radical expression <code>v</code>, like a root of a quartic by
   * Ferrari's formulas, replaced by the equal <code>Root(p, k)</code>: the limits of an
   * antiderivative at a nested radical take long, at a Root object they don't.
   */
  private static IAST rootObjectSolutions(IAST solutions, IExpr eq, IExpr x, EvalEngine engine) {
    if (!(x instanceof ISymbol)) {
      return solutions;
    }
    IExpr polynomial = engine.evaluate(F.Expand(F.Subtract(eq.first(), eq.second())));
    if (!polynomial.isPolynomial(F.list(x))) {
      return solutions;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, x));
    if (!coefficients.isList() || coefficients.argSize() < 4
        || !((IAST) coefficients).forAll(IExpr::isRational)) {
      return solutions;
    }
    int degree = coefficients.argSize() - 1;
    IExpr function = F.Function(F.subst(polynomial, x, F.Slot1));
    IASTMutable result = solutions.copy();
    for (int i = 1; i < solutions.size(); i++) {
      IExpr solution = solutions.get(i);
      if (!solution.isList() || solution.argSize() != 1 || !solution.first().isRule()
          || !solution.first().first().equals(x)) {
        continue;
      }
      IExpr value = solution.first().second();
      if (value.leafCount() < ROOT_OBJECT_LEAF_COUNT || !value.isNumericFunction(true)) {
        continue;
      }
      IExpr numeric = engine.evalQuiet(F.N(value));
      if (!numeric.isNumber()) {
        continue;
      }
      IExpr match = F.NIL;
      for (int k = 1; k <= degree; k++) {
        IExpr root = engine.evaluate(F.binaryAST2(S.Root, function, F.ZZ(k)));
        IExpr distance = engine.evalQuiet(F.N(F.Abs(F.Subtract(root, numeric))));
        if (distance.isReal() && ((IReal) distance).isLT(F.num(1.0e-8))) {
          if (match.isPresent()) {
            // two roots too close to tell apart
            match = F.NIL;
            break;
          }
          match = root;
        }
      }
      if (match.isPresent()) {
        result.set(i, F.list(F.Rule(x, match)));
      }
    }
    return result;
  }

  /** Whether <code>eq</code> is an equation of two polynomials in <code>x</code>. */
  private static boolean isPolynomialEquation(IExpr eq, IExpr x) {
    IAST variables = F.list(x);
    return eq.isEqual() && eq.first().isPolynomial(variables)
        && eq.second().isPolynomial(variables);
  }

  /**
   * Whether a family <code>a + p*C(1)</code> of the solutions is a family of poles of the
   * antiderivative <code>function</code>: its limit at the member <code>a</code> isn't finite, or
   * isn't known.
   */
  private static boolean hasPoleFamily(IAST solved, IExpr function, IExpr x, EvalEngine engine) {
    IExpr constant = F.unaryAST1(S.C, F.$b());
    for (IExpr solution : solved) {
      if (solution.isFree(S.C, true)) {
        continue;
      }
      IExpr member = valueOf(engine.evaluate(F.ReplaceAll(solution, F.Rule(constant, F.C0))), x);
      if (member.isNIL() || !member.isFree(S.C, true)) {
        return true;
      }
      IExpr atMember = engine.evalQuiet(F.Limit(function, F.Rule(x, member)));
      if (!atMember.isFree(S.Limit, true) || atMember.isIndeterminate()
          || atMember.isDirectedInfinity() || !atMember.isSpecialsFree()) {
        return true;
      }
    }
    return false;
  }

  /** The largest index of a member of a family which {@link #membersOfFamilies} picks. */
  private static final double MAX_FAMILY_INDEX = 1.0e6;

  /**
   * The solutions of an equation with each family <code>a + p*C(1)</code> replaced by members of
   * it. For a real period <code>p</code> and two numeric limits these are the two members above
   * the lower limit, as <code>5*Pi/4</code> of <code>Pi/4 + Pi*C(1)</code> for the lower limit 2:
   * the integral is split at a point inside, and each part is searched again. With one symbolic
   * limit the other one may lie on either side of the numeric one: the two members next to it on
   * each side are taken. Every family contributes its member at <code>C(1) == 0</code> as well,
   * which is the only real one of a family with a complex period.
   */
  private static IAST membersOfFamilies(IAST solved, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    IExpr constant = F.unaryAST1(S.C, F.$b());
    IASTAppendable result = F.ListAlloc(solved.argSize() + 2);
    double from = realValue(lower, engine);
    double to = realValue(upper, engine);
    for (IExpr solution : solved) {
      if (solution.isFree(S.C, true)) {
        result.append(solution);
        continue;
      }
      IExpr atZero = engine.evaluate(F.ReplaceAll(solution, F.Rule(constant, F.C0)));
      result.append(atZero);
      IExpr atOne = engine.evaluate(F.ReplaceAll(solution, F.Rule(constant, F.C1)));
      double a = realValue(valueOf(atZero, x), engine);
      double period = realValue(valueOf(atOne, x), engine) - a;
      if (Double.isNaN(period) || period == 0.0 || (Double.isNaN(from) && Double.isNaN(to))) {
        continue;
      }
      long sign = period > 0.0 ? 1L : -1L;
      if (Double.isNaN(from) || Double.isNaN(to)) {
        // the other limit is symbolic and may lie on either side of the numeric one: the two
        // members next to it on each side, the first of them may be the bound itself
        double bound = Double.isNaN(from) ? to : from;
        double below = Math.floor((bound - a) / Math.abs(period));
        if (Math.abs(below) > MAX_FAMILY_INDEX) {
          continue;
        }
        for (int i = -1; i <= 2; i++) {
          long k = sign * ((long) below + i);
          if (k != 0L) {
            result.append(engine.evaluate(F.ReplaceAll(solution, F.Rule(constant, F.ZZ(k)))));
          }
        }
        continue;
      }
      // the member above the lower bound and its neighbour inside: the first of them may be the
      // bound itself
      double index = Math.floor((from - a) / Math.abs(period)) + 1.0;
      if (Math.abs(index) > MAX_FAMILY_INDEX) {
        continue;
      }
      for (int i = 0; i < 2; i++) {
        long k = sign * ((long) index + i);
        if (k != 0L) {
          result.append(engine.evaluate(F.ReplaceAll(solution, F.Rule(constant, F.ZZ(k)))));
        }
      }
    }
    return result;
  }

  /** The value which the rules of <code>solution</code> give <code>x</code>, or {@link F#NIL}. */
  private static IExpr valueOf(IExpr solution, IExpr x) {
    return solution.isList() ? ((IAST) solution).ruleValue(x) : F.NIL;
  }

  /** The finite real value of <code>expr</code>, or NaN. */
  private static double realValue(IExpr expr, EvalEngine engine) {
    if (expr.isNIL()) {
      return Double.NaN;
    }
    IExpr value = engine.evalQuiet(F.N(expr));
    if (!value.isReal()) {
      return Double.NaN;
    }
    double d = value.evalf();
    return Double.isInfinite(d) ? Double.NaN : d;
  }

  /**
   * <code>Integrate(x^(c*x), {x, 0, 1})</code> as the series
   * <code>Sum((-c)^(n-1)/n^n, {n, 1, Infinity})</code>: <code>E^(c*x*Log(x))</code> expanded,
   * with <code>Integrate(x^k*Log(x)^k, {x, 0, 1}) == (-1)^k*k!/(k+1)^(k+1)</code>.
   *
   * @return {@link F#NIL} if the integral isn't of this kind
   */
  private static IExpr sophomoresDream(IExpr integrand, IAST xList, EvalEngine engine) {
    IExpr x = xList.arg1();
    if (!x.isSymbol() || !xList.arg2().isZero() || !xList.arg3().isOne()
        || !integrand.isPower() || !integrand.base().equals(x)) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Divide(integrand.exponent(), x));
    if (!c.isFree(x) || c.isZero() || !c.isNumericFunction(true)) {
      return F.NIL;
    }
    // an index of its own: a value of the symbol n would be put into the summand
    ISymbol n = F.Dummy("n");
    IExpr term = engine.evaluate(F.Times(F.Power(F.Negate(c), F.Subtract(n, F.C1)),
        F.Power(n, F.Negate(n))));
    return F.Sum(term, F.List(n, F.C1, F.CInfinity));
  }

  /** The relative positions of the sample points of {@link #differentiatesBackInside}. */
  private static final double[] INSIDE_POINTS = {0.23, 0.51, 0.79};

  /** The time for the derivative of a sum over roots in {@link #differentiatesBackInside}. */
  private static final long ROOT_SUM_DERIVATIVE_MILLIS = 1500L;

  /** The largest antiderivative which {@link #differentiatesBackInside} checks. */
  private static final int MAX_CHECKED_ANTIDERIVATIVE_LEAFCOUNT = 600;

  /**
   * Test that the antiderivative <code>function</code> differentiates back to the integrand at
   * three points inside numeric bounds, for an integrand without parameters. A disagreement at
   * machine precision is checked again with 30 digits.
   *
   * @return <code>false</code> only if a sample point disagrees
   */
  private static boolean differentiatesBackInside(IExpr function, IExpr integrand, IAST xList,
      EvalEngine engine) {
    final IExpr x = xList.arg1();
    final IExpr lower = xList.arg2();
    final IExpr upper = xList.arg3();
    if (!x.isSymbol() || !isNumericBound(lower) || !isNumericBound(upper)
        || function.leafCount() > MAX_CHECKED_ANTIDERIVATIVE_LEAFCOUNT) {
      // a large antiderivative costs more to differentiate and evaluate than the check is worth
      return true;
    }
    for (IExpr variable : new VariablesSet(F.List(integrand, function)).getArrayList()) {
      if (!variable.equals(x)) {
        // parameters: no sample values
        return true;
      }
    }
    // N(expr, 30) sets the significant figures of the output, which are the caller's
    final int significantFigures = engine.getSignificantFigures();
    try {
      double a = lower.isNegativeInfinity() ? Double.NEGATIVE_INFINITY : lower.evalf();
      double b = upper.isInfinity() ? Double.POSITIVE_INFINITY : upper.evalf();
      if (Double.isNaN(a) || Double.isNaN(b) || !(a < b)) {
        return true;
      }
      // the derivative of a RootSum is the rational function it sums up to, which takes long over
      // coefficients like E without a normal form
      IExpr derivative = function.isFree(S.RootSum) //
          ? engine.evalQuiet(F.D(function, x))
          : TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.D(function, x)),
              MachineProfile.millis(ROOT_SUM_DERIVATIVE_MILLIS));
      if (derivative.isNIL()) {
        return true;
      }
      for (double t : INSIDE_POINTS) {
        double p;
        if (Double.isInfinite(a) && Double.isInfinite(b)) {
          p = (t - 0.5) * 6.0;
        } else if (Double.isInfinite(b)) {
          p = a + t / (1.0 - t);
        } else if (Double.isInfinite(a)) {
          p = b - t / (1.0 - t);
        } else {
          p = a + t * (b - a);
        }
        IExpr point = F.num(p);
        // the exact point is evaluated before N(..., 30): evaluated inside of it, the rational
        // becomes the machine number again, and a sum which cancels to 10^-5 from terms of 10^14
        // disagrees at 30 digits too
        if (!agreesAt(derivative, integrand, x, point, false, engine) && !agreesAt(derivative,
            integrand, x, engine.evaluate(F.Rationalize(point, F.C0)), true, engine)) {
          return false;
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
    return true;
  }

  /**
   * Compare the derivative and the integrand at a point; a value which isn't a finite number
   * agrees.
   */
  private static boolean agreesAt(IExpr derivative, IExpr integrand, IExpr x, IExpr point,
      boolean digits30, EvalEngine engine) {
    IExpr f = engine.evalQuiet(
        digits30 ? F.N(F.subst(integrand, x, point), F.ZZ(30)) : F.N(F.subst(integrand, x, point)));
    IExpr d = engine.evalQuiet(digits30 ? F.N(F.subst(derivative, x, point), F.ZZ(30))
        : F.N(F.subst(derivative, x, point)));
    if (!f.isNumber() || !d.isNumber()) {
      return true;
    }
    double scale = engine.evalQuiet(F.Abs(f)).evalfNaN();
    double deviation = engine.evalQuiet(F.Abs(F.Subtract(d, f))).evalfNaN();
    if (Double.isNaN(scale) || Double.isInfinite(scale) || Double.isNaN(deviation)) {
      return true;
    }
    return deviation <= 1.0e-6 * (1.0 + scale);
  }

  /**
   * The sum of the jumps <code>F(p+0) - F(p-0)</code> of the antiderivative <code>F</code> at the
   * points <code>lower &lt; p &lt; upper</code> where the complex argument <code>u</code> of a
   * <code>Log(u)</code>, <code>ExpIntegralEi(u)</code> or <code>u^q</code> with a non-integer real
   * <code>q</code> crosses the negative real axis: the first two jump by <code>2*Pi*I</code> from
   * below to above the cut, the power by <code>(-u)^q*2*I*Sin(Pi*q)</code>. A bound on the cut is
   * no jump: the
   * one-sided limit there gives the value on the side of the interval. <code>F</code> has to be
   * linear in that
   * function; <code>E^(I*x)/(1+x^2)</code> has <code>E*ExpIntegralEi(-1+I*x)*I/2</code>, which
   * jumps at <code>x == 0</code>.
   *
   * @return <code>0</code> if no such argument crosses the cut inside, {@link F#NIL} if it isn't
   *         decided whether one does
   */
  private static @AllowNIL IExpr branchCutJumps(IExpr function, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || !hasComplexNumber(function)) {
      return F.C0;
    }
    java.util.Set<IExpr> cutFunctions = new java.util.LinkedHashSet<>();
    function.has(e -> {
      if ((e.isLog() || e.isAST(S.ExpIntegralEi, 2)) && !e.first().isFree(x)
          && e.first().isPolynomial(F.list(x)) && hasComplexNumber(e.first())) {
        cutFunctions.add(e);
      } else if (e.isPower() && e.exponent().isReal() && !e.exponent().isInteger()
          && !e.base().isFree(x) && e.base().isPolynomial(F.list(x))
          && hasComplexNumber(e.base())) {
        cutFunctions.add(e);
      } else if (e.isAST1()
          && e.isFunctionID(ID.ArcSin, ID.ArcCos, ID.ArcTan, ID.ArcSinh, ID.ArcTanh)
          && !e.first().isFree(x) && e.first().isPolynomial(F.list(x))
          && hasComplexNumber(e.first())) {
        cutFunctions.add(e);
      }
      return false;
    }, true);
    if (cutFunctions.isEmpty()) {
      return F.C0;
    }
    try {
      IASTAppendable sum = F.PlusAlloc(4);
      for (IExpr cutFunction : cutFunctions) {
        final boolean isInverse = cutFunction.isFunctionID(ID.ArcSin, ID.ArcCos, ID.ArcTan,
            ID.ArcSinh, ID.ArcTanh);
        IExpr u = cutFunction.isPower() ? cutFunction.base() : cutFunction.first();
        if (cutFunction.isFunctionID(ID.ArcTan, ID.ArcSinh)) {
          // the cuts on the imaginary axis
          u = engine.evaluate(F.Expand(F.Times(F.CI, u)));
        }
        IExpr im = engine.evaluate(F.ComplexExpand(F.Im(u)));
        IExpr re = engine.evaluate(F.ComplexExpand(F.Re(u)));
        if (im.isZero() || !im.isPolynomial(F.list(x)) || !re.isPolynomial(F.list(x))) {
          continue;
        }
        IExpr solved = engine.evalQuiet(F.Solve(F.Equal(im, F.C0), x, S.Reals));
        if (!solved.isList()) {
          return F.NIL;
        }
        for (IExpr solution : (IAST) solved) {
          IExpr p = solution.isList1() && solution.first().isRule() ? solution.first().second()
              : F.NIL;
          if (p.isNIL() || !isProvedReal(p, engine)) {
            return F.NIL;
          }
          boolean atUpper = engine.evalTrue(F.Equal(p, upper));
          boolean atLower = engine.evalTrue(F.Equal(p, lower));
          if (!atUpper && !atLower
              && !isProvedTrue(F.And(F.Less(lower, p), F.Less(p, upper)), engine)) {
            if (isProvedTrue(F.Or(F.Less(p, lower), F.Greater(p, upper)), engine)) {
              continue;
            }
            return F.NIL;
          }
          IExpr reAtP = engine.evaluate(F.subst(re, x, p));
          if (isInverse) {
            // the cuts are Abs(re) > 1
            reAtP = engine.evaluate(F.Subtract(F.C1, F.Abs(reAtP)));
          }
          if (!isProvedTrue(F.Less(reAtP, F.C0), engine)) {
            if (reAtP.isZero() || !isProvedTrue(F.Greater(reAtP, F.C0), engine)) {
              // the branch point itself or an unknown side
              return F.NIL;
            }
            continue;
          }
          IExpr derivative = engine.evaluate(F.D(im, x));
          IExpr slope = engine.evaluate(F.subst(derivative, x, p));
          int direction = isProvedTrue(F.Greater(slope, F.C0), engine) ? 1
              : isProvedTrue(F.Less(slope, F.C0), engine) ? -1 : 0;
          if (direction == 0) {
            // touches the cut without crossing it, or unknown
            return F.NIL;
          }
          ISymbol t = F.Dummy("t");
          IExpr withT = F.subst(function, cutFunction, t);
          IExpr coefficient = engine.evaluate(F.D(withT, t));
          if (!coefficient.isFree(t)) {
            return F.NIL;
          }
          IExpr coefficientAtP = engine.evaluate(F.subst(coefficient, x, p));
          if (!coefficientAtP.isFree(x) || !coefficientAtP.isSpecialsFree()) {
            return F.NIL;
          }
          if (atUpper || atLower) {
            // no jump inside: the one-sided limit at the bound takes the value on its side of the
            // cut
            continue;
          }
          if (isInverse) {
            final IExpr jump = engine.evalQuiet(F.Subtract(
                F.Limit(cutFunction, F.Rule(x, p), F.Rule(S.Direction, F.CN1)),
                F.Limit(cutFunction, F.Rule(x, p), F.Rule(S.Direction, F.C1))));
            if (!jump.isFree(S.Limit, true) || !jump.isSpecialsFree()) {
              return F.NIL;
            }
            sum.append(F.Times(coefficientAtP, jump));
          } else if (cutFunction.isPower()) {
            // (-u)^q*(E^(I*Pi*q)-E^(-I*Pi*q)) from below to above the cut
            IExpr q = cutFunction.exponent();
            sum.append(F.Times(F.ZZ(direction), F.C2, F.CI, F.Sin(F.Times(S.Pi, q)),
                F.Power(F.Negate(reAtP), q), coefficientAtP));
          } else {
            sum.append(F.Times(F.ZZ(direction), F.C2, S.Pi, F.CI, coefficientAtP));
          }
        }
      }
      return sum.argSize() == 0 ? F.C0 : engine.evaluate(sum);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * A constant value of the integral of a real integrand in real form, like
   * <code>-Pi^2*Log(2)/2</code> for <code>I*Pi^3/4-Pi^2*Log(2*I)/2</code>: the antiderivative
   * with complex exponentials gives the imaginary parts which cancel.
   */
  private static IExpr realForm(IExpr value, IExpr integrand, EvalEngine engine) {
    if (!value.isNumericFunction() || !hasComplexNumber(value) || hasComplexNumber(integrand)
        || value.leafCount() > 400) {
      return value;
    }
    // ComplexExpand of the logarithms of a large value can take long: the value stays then
    IExpr expanded = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.ComplexExpand(value)),
        MachineProfile.millis(REAL_FORM_MILLIS));
    if (expanded.isNIL() || hasComplexNumber(expanded) || !expanded.isFree(S.Re) || !expanded.isFree(S.Im)
        || !expanded.isFree(S.Arg) || !expanded.isFree(S.ComplexExpand)) {
      return value;
    }
    IExpr a = engine.evalQuiet(F.N(value));
    IExpr b = engine.evalQuiet(F.N(expanded));
    if (!a.isNumber() || !b.isNumber()) {
      return value;
    }
    double d = engine.evalQuiet(F.Abs(F.Subtract(a, b))).evalfNaN();
    double scale = engine.evalQuiet(F.Abs(a)).evalfNaN();
    return d <= 1e-10 * (1.0 + scale) ? expanded : value;
  }

  /**
   * Whether <code>integrand = p(x)/q(x)</code>, with a polynomial <code>q</code> with real numeric
   * coefficients and no other symbol than <code>x</code>, has a pole of an order <code>m &gt;= 1</code>
   * in the closed interval of the numeric bounds of <code>xList</code>: a real root <code>r</code>
   * of <code>q</code> at which <code>p</code> is continuous and clearly nonzero, see
   * {@link #isContinuousNonzeroAt(IExpr, IExpr, IExpr, EvalEngine)}. Then
   * <code>|integrand| ~ c/|x-r|^m</code> next to <code>r</code>, and the integral diverges, whatever
   * an antiderivative would say. A root next to a bound counts only if the denominator is exactly
   * zero at that bound, and a root over other than rational coefficients only if the denominator
   * changes its sign there, as its numerical value may belong to two complex roots next to it.
   */
  private static boolean hasNonIntegrablePole(IExpr integrand, IAST xList, EvalEngine engine) {
    IExpr x = xList.arg1();
    if (!x.isSymbol() || !xList.isAST3() || integrand.isFree(x)
        || !integrand.isFree(v -> v.isSymbol() && !v.equals(x) && !v.isBuiltInSymbol(), true)) {
      return false;
    }
    double lower = engine.evalQuiet(F.N(xList.arg2())).evalfNaN();
    double upper = engine.evalQuiet(F.N(xList.arg3())).evalfNaN();
    if (lower > upper) {
      return hasNonIntegrablePole(integrand, F.List(x, xList.arg3(), xList.arg2()), engine);
    }
    if (Double.isNaN(lower) || Double.isNaN(upper) || lower == upper) {
      return false;
    }
    IExpr together = engine.evalQuiet(F.Together(integrand));
    IExpr denominator = engine.evalQuiet(F.Denominator(together));
    if (!denominator.isPolynomial(F.list(x)) || denominator.isFree(x)) {
      return false;
    }
    IExpr coefficients = engine.evalQuiet(F.CoefficientList(denominator, x));
    if (!coefficients.isList() || !((IAST) coefficients)
        .forAll(c -> c.isRational() || (c.isNumericFunction(true) && c.isRealResult()))) {
      return false;
    }
    final boolean rational = ((IAST) coefficients).forAll(IExpr::isRational);
    IExpr numerator = engine.evalQuiet(F.Numerator(together));
    IExpr roots =
        engine.evalQuiet(F.ternaryAST3(S.NSolve, F.Equal(denominator, F.C0), x, S.Reals));
    if (!roots.isList()) {
      return false;
    }
    double scale = 0.0;
    if (Double.isFinite(lower)) {
      scale = Math.abs(lower);
    }
    if (Double.isFinite(upper)) {
      scale = Math.max(scale, Math.abs(upper));
    }
    double margin = 1.0e-9 * (1.0 + scale);
    for (IExpr solution : (IAST) roots) {
      if (!solution.isList() || solution.argSize() != 1 || !solution.first().isRule()) {
        continue;
      }
      IExpr r = solution.first().second();
      double root = r.evalfNaN();
      if (Double.isNaN(root) || root < lower - margin || root > upper + margin) {
        continue;
      }
      boolean nearLower = Math.abs(root - lower) <= margin;
      boolean nearUpper = Math.abs(root - upper) <= margin;
      if (nearLower || nearUpper) {
        // next to a bound the root counts only if it is that bound: which side it is on isn't
        // certain otherwise
        if (!(nearLower && engine.evalQuiet(F.subst(denominator, x, xList.arg2())).isZero())
            && !(nearUpper && engine.evalQuiet(F.subst(denominator, x, xList.arg3())).isZero())) {
          continue;
        }
      } else if (root < lower + margin || root > upper - margin) {
        continue;
      } else if (!rational && !changesSignAt(denominator, x, root, engine)) {
        continue;
      }
      if (isContinuousNonzeroAt(numerator, x, r, engine)) {
        return true;
      }
    }
    return false;
  }

  /** Whether the polynomial has values of different signs closely on both sides of a point. */
  private static boolean changesSignAt(IExpr polynomial, IExpr x, double point,
      EvalEngine engine) {
    final double distance = 1.0e-9 * (1.0 + Math.abs(point));
    // N(expr, 30) sets the significant figures of the output, which are the caller's
    final int significantFigures = engine.getSignificantFigures();
    try {
      IExpr[] values = new IExpr[2];
      for (int i = 0; i < 2; i++) {
        IExpr p = engine.evaluate(
            F.Rationalize(F.num(i == 0 ? point - distance : point + distance), F.C0));
        values[i] = engine.evalQuiet(F.N(F.subst(polynomial, x, p), F.ZZ(30)));
        if (!values[i].isReal() || values[i].isZero()) {
          return false;
        }
      }
      return values[0].isNegative() != values[1].isNegative();
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
  }

  /** The smallest magnitude of a value which {@link #isContinuousNonzeroAt} calls nonzero. */
  private static final double CLEARLY_NONZERO = 1.0e-6;

  /**
   * Whether <code>f</code> is continuous at the numeric point <code>x = r</code> and clearly
   * nonzero there. Sums, products and integer powers keep the continuity of their parts; any other
   * function, like a fractional power, <code>Abs</code> or <code>Log</code>, is taken as continuous
   * only where each of its arguments with <code>x</code> is clearly nonzero. <code>((x^2-2)*(x+1))^(1/3)</code>
   * vanishes at <code>Sqrt(2)</code> like <code>|x-Sqrt(2)|^(1/3)</code>: its rounded value isn't
   * small, but its base is, so it doesn't count.
   */
  private static boolean isContinuousNonzeroAt(IExpr f, IExpr x, IExpr r, EvalEngine engine) {
    return isClearlyNonzeroAt(f, x, r, engine) && argumentsNonzeroAt(f, x, r, engine);
  }

  private static boolean argumentsNonzeroAt(IExpr f, IExpr x, IExpr r, EvalEngine engine) {
    if (!f.isAST() || f.isFree(x)) {
      return true;
    }
    IAST ast = (IAST) f;
    boolean continuousHead =
        ast.isPlus() || ast.isTimes() || (ast.isPower() && ast.exponent().isInteger());
    for (IExpr arg : ast) {
      if (arg.isFree(x)) {
        continue;
      }
      if (!continuousHead && !isClearlyNonzeroAt(arg, x, r, engine)) {
        return false;
      }
      if (!argumentsNonzeroAt(arg, x, r, engine)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isClearlyNonzeroAt(IExpr f, IExpr x, IExpr r, EvalEngine engine) {
    double magnitude = engine.evalQuiet(F.N(F.Abs(F.subst(f, x, r)))).evalfNaN();
    return Double.isFinite(magnitude) && magnitude > CLEARLY_NONZERO;
  }

  /** The time budget of the real form of a value in {@link #realForm}. */
  private static final long REAL_FORM_MILLIS = 2000;

  /** The time budget of the limit of one term in {@link #limitTermwise}. */
  private static final long TERMWISE_LIMIT_MILLIS = 2000;

  /**
   * The limit of a sum with polylogarithms term by term: the terms with a finite limit apart,
   * the others together. <code>x^2*Log(1-E^(2*I*x))/2 - x^2*Log(Sin(x))/2</code> has a limit at
   * <code>Pi</code> which the limit of the whole antiderivative of <code>x*Log(Sin(x))</code>,
   * with its <code>PolyLog(3,E^(2*I*x))</code>, does not find in the time of the integral.
   *
   * @return {@link F#NIL} if <code>function</code> is no such sum or no term has a finite limit
   */
  private static IExpr limitTermwise(IExpr function, IExpr x, IExpr point, IExpr direction,
      EvalEngine engine) {
    if (!function.isPlus() || function.isFree(S.PolyLog)) {
      return F.NIL;
    }
    final IAST parameters = parametersOf(function, x);
    final boolean isParametric = parameters.isNIL() || !parameters.isEmpty();
    IASTAppendable finite = F.PlusAlloc(function.argSize());
    IASTAppendable rest = F.PlusAlloc(function.argSize());
    for (IExpr term : (IAST) function) {
      // a term which diverges on its own can take Limit long to decide, and only a finite one is
      // used here: the rest goes into the limit of the sum
      IExpr value = IntegrateTimeBudget.runWithin(
          () -> engine.evalQuiet(F.Limit(term, F.Rule(x, point), direction)),
          MachineProfile.millis(TERMWISE_LIMIT_MILLIS));
      if (value.isSpecialsFree() && value.isFreeAST(S.Limit) && value.isFree(x)
          && !value.isInterval() && !value.isIntervalData()) {
        finite.append(value);
      } else if (isParametric && value.isAST(S.Limit) && !term.isFree(S.PolyLog)) {
        // for PolyLog(2,(1-I*b*x)/(1+b)) at Infinity no limit is known, and the sum with several
        // of them takes long without being found either
        return value;
      } else {
        rest.append(term);
      }
    }
    if (finite.argSize() == 0) {
      return isParametric ? limitWithin(function, x, point, direction, engine) : F.NIL;
    }
    if (rest.argSize() > 0) {
      final IExpr divergent = rest.oneIdentity0();
      final IExpr restLimit =
          isParametric ? limitWithin(divergent, x, point, direction, engine)
              : engine.evalQuiet(F.Limit(divergent, F.Rule(x, point), direction));
      if (isParametric && !restLimit.isFreeAST(S.Limit)) {
        return restLimit;
      }
      if (!restLimit.isSpecialsFree()) {
        // the divergent terms may cancel in the whole function, not in a part of it: ArcTan(2*x)
        // times the Log terms of Log(4+9*x^2)/(1+4*x^2)^2 - the limit of the function decides,
        // also a divergence
        return engine.evalQuiet(F.Limit(function, F.Rule(x, point), direction));
      }
      finite.append(restLimit);
    }
    return engine.evaluate(finite.oneIdentity0());
  }

  /**
   * The limit of <code>function</code>, or the unevaluated <code>Limit</code> if it isn't found
   * within {@link #TERMWISE_LIMIT_MILLIS}.
   */
  private static IExpr limitWithin(IExpr function, IExpr x, IExpr point, IExpr direction,
      EvalEngine engine) {
    final IAST limit = F.Limit(function, F.Rule(x, point), direction);
    final IExpr value = IntegrateTimeBudget.runWithin(() -> engine.evalQuiet(limit),
        MachineProfile.millis(TERMWISE_LIMIT_MILLIS));
    return value.orElse(limit);
  }

  /**
   * Set while {@link #contradictsQuadrature} evaluates <code>NIntegrate</code>, whose symbolic
   * fallback integrates again and must not start another check.
   */
  private static final ThreadLocal<Boolean> IN_QUADRATURE_CHECK =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Whether the value of Newton-Leibniz disagrees with the numerical integral. An antiderivative
   * with branch cuts, like the <code>PolyLog</code> and <code>Log</code> terms of
   * <code>ArcTan(z)^2/(25-6*z^2+z^4)</code>, may jump between the bounds while its derivative is
   * right everywhere else: the difference of its limits is then off by a constant. Parameters are
   * replaced by sample values inside the intervals the assumptions give them; an integral with any
   * other parameter is not checked.
   *
   * @param isUndecided it isn't known whether the antiderivative jumps between the limits: a value
   *        with parameters has to agree with the quadrature then
   * @return <code>true</code> if the quadrature gives a clearly different number
   */
  private static boolean contradictsQuadrature(IExpr function, IExpr integrand, IExpr x,
      IExpr lower, IExpr upper, IExpr value, boolean isUndecided, EvalEngine engine) {
    if (IN_QUADRATURE_CHECK.get()) {
      return false;
    }
    IAST parameters = parametersOf(F.List(integrand, lower, upper), x);
    // a pole may cross the path for a complex parameter, which the antiderivative doesn't show
    if (parameters.isNIL() || !mayJump(function, x)
        && !parameters.exists(p -> isAssumedComplex(p, engine.getAssumptions()))) {
      return false;
    }
    IAST[] samples = sampleRules(parameters, engine);
    final boolean needsAgreement = isUndecided && !parameters.isEmpty();
    return samples == null ? needsAgreement
        : disagreesWithQuadrature(integrand, x, lower, upper, value, samples, needsAgreement,
            engine);
  }

  /**
   * The value of {@link DiffUnderIntegral#general}, which starts from a known integral at one value
   * of a parameter. The integral over the parameter needn't be the same function between that value
   * and the ones the assumptions allow: for <code>ArcSin(c+I*x)</code> with <code>c&lt;-1</code>
   * the known value at <code>c==0</code> lies on the other side of the branch point, and for
   * <code>1/(x-I*c)</code> the one at <code>c==1</code> holds for <code>c&gt;0</code> only, as the
   * pole crosses the path at <code>c==0</code>. A value which the quadrature contradicts at the
   * sample values is dropped.
   */
  private static @AllowNIL IExpr byParameter(IExpr integrand, IAST xList, EvalEngine engine) {
    final IExpr x = xList.arg1();
    final IExpr lower = xList.arg2();
    final IExpr upper = xList.arg3();
    final IExpr result = DiffUnderIntegral.general(integrand, x, lower, upper, engine);
    if (result.isNIL() || IN_QUADRATURE_CHECK.get()) {
      return result;
    }
    final IAST parameters = parametersOf(F.List(integrand, lower, upper), x);
    final IAST[] samples = parameters.isNIL() ? null : sampleRules(parameters, engine);
    return samples != null
        && disagreesWithQuadrature(integrand, x, lower, upper, result, samples, false, engine)
            ? F.NIL
            : result;
  }

  /**
   * Whether the value disagrees with the numerical integral for a list of rules with sample values
   * of the parameters.
   *
   * @param needsAgreement if <code>true</code> a sample without a value or a reference is skipped,
   *        and a value which no sample confirms counts as a disagreement; else such a sample ends
   *        the check
   */
  private static boolean disagreesWithQuadrature(IExpr integrand, IExpr x, IExpr lower,
      IExpr upper, IExpr value, IAST[] samples, boolean needsAgreement, EvalEngine engine) {
    boolean checked = false;
    for (IAST rules : samples) {
      IExpr a = rules.isEmpty() ? lower : F.subst(lower, rules);
      IExpr b = rules.isEmpty() ? upper : F.subst(upper, rules);
      if (!isNumericBound(engine.evaluate(a)) || !isNumericBound(engine.evaluate(b))) {
        if (needsAgreement) {
          continue;
        }
        return false;
      }
      IExpr numeric = engine.evalQuiet(F.N(rules.isEmpty() ? value : F.subst(value, rules)));
      if (!numeric.isNumber()) {
        if (needsAgreement || numeric == S.Undefined) {
          // Undefined: the condition of the value excludes the sample
          continue;
        }
        return false;
      }
      IExpr f = rules.isEmpty() ? integrand : F.subst(integrand, rules);
      // a quadrature which reports a problem, like the slow convergence of an oscillating
      // integrand, is no reference
      IExpr reference;
      IN_QUADRATURE_CHECK.set(Boolean.TRUE);
      try {
        reference = TimeLimits.evaluateOrNil(
            F.Quiet(F.binaryAST2(S.Check, F.NIntegrate(f, F.List(x, a, b)), S.$Failed)),
            MachineProfile.millis(3000));
      } finally {
        IN_QUADRATURE_CHECK.remove();
      }
      if (!reference.isNumber()) {
        if (needsAgreement) {
          continue;
        }
        return false;
      }
      checked = true;
      Complex r = ((INumber) reference).evalfc();
      if (differsFrom(numeric, r)) {
        // terms like Cosh(112/3) which cancel to 10^-4 leave no digit at machine precision: the
        // value with 30 digits decides; one which takes too long counts as a disagreement
        IExpr exact = rules.isEmpty() ? value : F.subst(value, rules);
        IExpr precise = TimeLimits.evaluateOrNil(
            F.Quiet(F.N(exact, F.ZZ(QUADRATURE_CHECK_DIGITS))), MachineProfile.millis(3000));
        if (!precise.isNumber() || differsFrom(precise, r)) {
          return true;
        }
      }
    }
    return needsAgreement && !checked;
  }

  /**
   * Sample values for the parameters of an integrand with a factor <code>Abs(g)</code>: a zero of
   * <code>g</code> like <code>x-p</code> or <code>p*x+1</code> lies between the limits for some of
   * them and outside for others.
   */
  private static IAST[] samplesAroundZeros(IAST parameters, IExpr lower, IExpr upper) {
    double a = lower.isNegativeInfinity() ? Double.NEGATIVE_INFINITY : lower.evalf();
    double b = upper.isInfinity() ? Double.POSITIVE_INFINITY : upper.evalf();
    if (Double.isInfinite(a)) {
      a = Double.isInfinite(b) ? -2.0 : b - 4.0;
    }
    if (Double.isInfinite(b)) {
      b = a + 4.0;
    }
    final double inner = a + 0.37 * (b - a);
    final double[] points = {inner, a + 0.81 * (b - a), inner == 0.0 ? 1.0 : -1.0 / inner, 1.9, -0.6};
    IAST[] samples = new IAST[points.length];
    for (int i = 0; i < points.length; i++) {
      IASTAppendable rules = F.ListAlloc(parameters.argSize());
      for (int k = 1; k <= parameters.argSize(); k++) {
        rules.append(F.Rule(parameters.get(k), F.num(points[(i + k - 1) % points.length])));
      }
      samples[i] = rules;
    }
    return samples;
  }

  /** The digits of the value which a disagreement at machine precision is checked with. */
  private static final int QUADRATURE_CHECK_DIGITS = 30;

  /** Whether the number differs clearly from the numerical integral <code>reference</code>. */
  private static boolean differsFrom(IExpr number, Complex reference) {
    Complex v = ((INumber) number).evalfc();
    return v.subtract(reference).norm() > 1.0e-5 * (1.0 + reference.norm());
  }

  /**
   * The variables of <code>expr</code> other than <code>x</code>, or {@link F#NIL} if there is a
   * symbol without a value which is not a variable either.
   */
  private static IAST parametersOf(IExpr expr, IExpr x) {
    IASTAppendable parameters = F.ListAlloc();
    boolean[] unknown = {false};
    expr.has(v -> {
      if (v.isSymbol() && !v.equals(x) && !v.isConstantAttribute()) {
        if (!v.isVariable()) {
          unknown[0] = true;
        } else if (!parameters.contains(v)) {
          parameters.append(v);
        }
      }
      return false;
    }, false);
    return unknown[0] ? F.NIL : parameters;
  }

  /**
   * Two sets of sample values for the parameters, which lie in the intervals the assumptions give
   * them: <code>7/3+k</code> and <code>3/7+k</code> above a lower bound for the <code>k</code>-th
   * one (or below an upper bound), and two inner points of a bounded interval. A sign alone is the
   * interval above or below <code>0</code>. A parameter without assumptions gets a positive value
   * in the first set and a negative one in the second: a value for all parameters must hold on both
   * sides of <code>0</code>. No parameters give one empty set, and a parameter with an assumed real
   * or imaginary part {@link #COMPLEX_SAMPLES} sets, near the real and near the imaginary axis.
   *
   * @return <code>null</code> if a parameter has assumptions but no such interval, or it is an
   *         integer
   */
  private static IAST[] sampleRules(IAST parameters, EvalEngine engine) {
    if (parameters.isEmpty()) {
      return new IAST[] {F.CEmptyList};
    }
    IAssumptions assumptions = engine.getAssumptions();
    if (parameters.exists(p -> isAssumedComplex(p, assumptions))) {
      return complexSampleRules(parameters, engine);
    }
    IASTAppendable first = F.ListAlloc(parameters.argSize());
    IASTAppendable second = F.ListAlloc(parameters.argSize());
    for (int k = 1; k <= parameters.argSize(); k++) {
      IExpr p = parameters.get(k);
      if (assumptions != null && assumptions.isInteger(p)) {
        return null;
      }
      IExpr lower;
      IExpr upper;
      IAST data = assumptions == null ? F.NIL : assumptions.intervalData(p);
      if (data.isPresent() && data.argSize() == 1 && data.arg1().isAST(S.List, 5)) {
        lower = data.arg1().first();
        upper = ((IAST) data.arg1()).arg4();
      } else if (assumptions != null && assumptions.isPositive(p)) {
        lower = F.C0;
        upper = F.CInfinity;
      } else if (assumptions != null && assumptions.isNegative(p)) {
        lower = F.CNInfinity;
        upper = F.C0;
      } else if (assumptions == null || (!assumptions.hasRelations()
          && !assumptions.isNonNegative(p) && !assumptions.isNonPositive(p))) {
        first.append(F.Rule(p, F.QQ(7 + 3 * (k - 1), 3)));
        second.append(F.Rule(p, F.QQ(-3 - 7 * (k - 1), 7)));
        continue;
      } else {
        return null;
      }
      if (lower.isNegativeInfinity() && upper.isInfinity()) {
        // real, and nothing else is known
        first.append(F.Rule(p, F.QQ(7 + 3 * (k - 1), 3)));
        second.append(F.Rule(p, F.QQ(-3 - 7 * (k - 1), 7)));
        continue;
      }
      IExpr[] samples = intervalSamples(lower, upper, k - 1, engine);
      if (samples == null) {
        return null;
      }
      first.append(F.Rule(p, samples[0]));
      second.append(F.Rule(p, samples[1]));
    }
    return new IAST[] {first, second};
  }

  /** The number of the sets of sample values with a complex parameter. */
  private static final int COMPLEX_SAMPLES = 4;

  /** The distances of the sample values from the bound of a half-line. */
  private static final IExpr[] BOUND_DISTANCES = {F.QQ(3, 7), F.QQ(7, 3), F.C5, F.QQ(1, 5)};

  /** The sample values on the whole real line. */
  private static final IExpr[] LINE_VALUES = {F.QQ(7, 3), F.QQ(-3, 7), F.QQ(1, 5), F.CN5};

  /** The places of the sample values in a bounded interval. */
  private static final IExpr[] INNER_PLACES =
      {F.QQ(3, 7), F.QQ(7, 10), F.QQ(1, 10), F.QQ(9, 10)};

  /** Whether the assumptions give bounds for the real or imaginary part of <code>p</code>. */
  private static boolean isAssumedComplex(IExpr p, IAssumptions assumptions) {
    return assumptions != null && (assumedBounds(F.Re(p), assumptions) != null
        || assumedBounds(F.Im(p), assumptions) != null);
  }

  /** The bounds the assumptions give for <code>p</code>, or <code>null</code>. */
  private static IExpr[] assumedBounds(IExpr p, IAssumptions assumptions) {
    final IAST data = assumptions.intervalData(p);
    if (data.isPresent() && data.argSize() == 1 && data.arg1().isAST(S.List, 5)) {
      return new IExpr[] {data.arg1().first(), ((IAST) data.arg1()).arg4()};
    }
    return assumptions.isPositive(p) ? new IExpr[] {F.C0, F.CInfinity}
        : assumptions.isNegative(p) ? new IExpr[] {F.CNInfinity, F.C0} : null;
  }

  /**
   * The sets of sample values if a parameter has an assumed real or imaginary part, see
   * {@link #sampleRules}.
   *
   * @return <code>null</code> if a bound isn't numeric
   */
  private static IAST[] complexSampleRules(IAST parameters, EvalEngine engine) {
    final IAssumptions assumptions = engine.getAssumptions();
    final IASTAppendable[] sets = new IASTAppendable[COMPLEX_SAMPLES];
    for (int j = 0; j < sets.length; j++) {
      sets[j] = F.ListAlloc(parameters.argSize());
    }
    for (int k = 1; k <= parameters.argSize(); k++) {
      final IExpr p = parameters.get(k);
      if (!isAssumedComplex(p, assumptions)) {
        final IAST[] real = sampleRules(F.list(p), engine);
        if (real == null) {
          return null;
        }
        for (int j = 0; j < sets.length; j++) {
          sets[j].append(real[j % real.length].arg1());
        }
        continue;
      }
      final IExpr[] re = assumedBounds(F.Re(p), assumptions);
      final IExpr[] im = assumedBounds(F.Im(p), assumptions);
      for (int j = 0; j < sets.length; j++) {
        // the other order for the imaginary part, if both have a bound
        final IExpr x = boundedSample(re, (j + k - 1) % COMPLEX_SAMPLES, engine);
        final IExpr y = boundedSample(im,
            (re != null && im != null ? COMPLEX_SAMPLES - 1 - j : j) % COMPLEX_SAMPLES, engine);
        if (x.isNIL() || y.isNIL()) {
          return null;
        }
        sets[j].append(F.Rule(p, engine.evaluate(F.Plus(x, F.Times(F.CI, y)))));
      }
    }
    return sets;
  }

  /**
   * The <code>j</code>-th sample value between the bounds.
   *
   * @param bounds <code>null</code> for the whole real line
   * @return {@link F#NIL} if a bound isn't numeric
   */
  private static @AllowNIL IExpr boundedSample(IExpr[] bounds, int j, EvalEngine engine) {
    final boolean below = bounds == null || bounds[0].isNegativeInfinity();
    final boolean above = bounds == null || bounds[1].isInfinity();
    if (below && above) {
      return LINE_VALUES[j];
    }
    if (!below && !isNumericBound(bounds[0]) || !above && !isNumericBound(bounds[1])) {
      return F.NIL;
    }
    return engine.evaluate(above ? F.Plus(bounds[0], BOUND_DISTANCES[j])
        : below ? F.Subtract(bounds[1], BOUND_DISTANCES[j])
            : F.Plus(bounds[0], F.Times(INNER_PLACES[j], F.Subtract(bounds[1], bounds[0]))));
  }

  /**
   * Two points inside the interval from <code>lower</code> to <code>upper</code>, shifted by
   * <code>k</code> so that different parameters get different values.
   *
   * @return <code>null</code> if a bound isn't numeric or the interval is the whole real line
   */
  private static IExpr[] intervalSamples(IExpr lower, IExpr upper, int k, EvalEngine engine) {
    boolean below = lower.isNegativeInfinity();
    boolean above = upper.isInfinity();
    if ((below && above) || (!below && !isNumericBound(lower))
        || (!above && !isNumericBound(upper))) {
      return null;
    }
    if (above) {
      return new IExpr[] {engine.evaluate(F.Plus(lower, F.QQ(7 + 3 * k, 3))),
          engine.evaluate(F.Plus(lower, F.QQ(3 + 7 * k, 7)))};
    }
    if (below) {
      return new IExpr[] {engine.evaluate(F.Subtract(upper, F.QQ(7 + 3 * k, 3))),
          engine.evaluate(F.Subtract(upper, F.QQ(3 + 7 * k, 7)))};
    }
    IExpr width = F.Subtract(upper, lower);
    return new IExpr[] {engine.evaluate(F.Plus(lower, F.Times(F.QQ(3 + k, 7 + 2 * k), width))),
        engine.evaluate(F.Plus(lower, F.Times(F.QQ(7 + k, 10 + 2 * k), width)))};
  }

  /** A real number, or plus or minus Infinity. */
  private static boolean isNumericBound(IExpr bound) {
    return bound.isInfinity() || bound.isNegativeInfinity()
        || (bound.isRealResult() && bound.isNumericFunction(true));
  }

  /**
   * Whether the antiderivative <code>function</code> may jump between real bounds although it has
   * no branch point there: it has complex constants, or a function with a branch cut of an
   * argument which isn't a polynomial in <code>x</code>. The branch points of a polynomial argument
   * are its roots, at which the interval is already split.
   */
  private static boolean mayJump(IExpr function, IExpr x) {
    if (hasComplexNumber(function)) {
      return true;
    }
    return function.has(e -> {
      IExpr argument;
      if (e.isPower() && !e.exponent().isInteger()) {
        argument = e.base();
      } else if (e.isFunctionID(ID.Log, ID.PolyLog, ID.ArcTan, ID.ArcCot, ID.ArcTanh, ID.ArcCoth,
          ID.ArcSin, ID.ArcCos, ID.ExpIntegralEi, ID.LogIntegral, ID.ProductLog)) {
        argument = e.last();
      } else {
        return false;
      }
      return !argument.isFree(x) && !argument.isPolynomial(x);
    }, true);
  }

  /**
   * The sum of the integrals of the terms of an expanded sum, with the integrals which stay
   * unevaluated taken together once more. The terms of an expansion need not be integrable one by
   * one where their sum is: <code>E^u/(u+E^u*u)+E^(2*u)/(u+E^u*u)</code> is
   * <code>E^u/u</code>.
   *
   * <p>
   * Only a sum of the integrands which <code>Together</code> makes smaller and a single term is
   * integrated, so that the expansion of the combined integrand can't split it into the same
   * terms again; it must differ from the whole integrand, which is being integrated already; and
   * only a result free of <code>Integrate</code> is taken.
   *
   * @param sum the evaluated sum of the integrals of the terms
   * @param fx the whole integrand
   */
  private static IExpr combineUnevaluatedIntegrals(IExpr sum, IExpr fx, IExpr x,
      EvalEngine engine) {
    if (!sum.isPlus() || EVAL_DEPTH.get() != 1) {
      // as for the leftovers of a partial answer: only the integral asked for, not the inner
      // integrals of the stages
      return sum;
    }
    IASTAppendable rest = F.PlusAlloc(sum.argSize());
    IASTAppendable integrands = F.PlusAlloc(sum.argSize());
    for (IExpr term : (IAST) sum) {
      IExpr integrand = unevaluatedIntegrand(term, x);
      if (integrand.isPresent()) {
        integrands.append(integrand);
      } else {
        rest.append(term);
      }
    }
    if (integrands.argSize() < 2) {
      return sum;
    }
    IExpr combined = engine.evaluate(F.Together(integrands));
    if (combined.leafCount() >= integrands.leafCount()
        || F.expand(combined, false, false, false).isPlus() || combined.equals(fx)
        || combined.equals(engine.evaluate(F.Together(fx)))) {
      return sum;
    }
    // the budget and the checks of the leftovers of a partial answer, see finishPartialAnswer()
    long budget = rubiBudgetMillis(engine);
    IExpr integral = IntegrateTimeBudget.runWithin(
        () -> engine.evaluate(F.Integrate(combined, x)), budget > 0 ? budget : 0);
    if (integral.isNIL() || !integral.isFree(S.Integrate, true)
        || !isFiniteAntiderivative(integral) || containsRubiInternals(integral)) {
      return sum;
    }
    IExpr result = engine.evaluate(F.Plus(rest.oneIdentity0(), integral));
    // taking the terms together is exact; a parameter leaves the check without sample points,
    // so only a disagreeing point rejects the result
    if (AntiderivativeCheck.differentiatesBack(result, fx, x, 2,
        engine) == AntiderivativeCheck.Verdict.DISAGREES) {
      return sum;
    }
    return result;
  }

  /** The heads of an elementary antiderivative. */
  private static final java.util.Set<ISymbol> ELEMENTARY_HEADS = java.util.Set.of(S.Plus, S.Times,
      S.Power, S.Log, S.Sin, S.Cos, S.Tan, S.Cot, S.Sec, S.Csc, S.ArcSin, S.ArcCos, S.ArcTan,
      S.ArcCot, S.ArcSec, S.ArcCsc, S.Sinh, S.Cosh, S.Tanh, S.Coth, S.Sech, S.Csch, S.ArcSinh,
      S.ArcCosh, S.ArcTanh, S.ArcCoth, S.ArcSech, S.ArcCsch, S.Abs, S.Sqrt, S.Exp);

  /**
   * Whether every function in <code>result</code> is elementary. The numerical values of special
   * functions like <code>AppellF1</code> outside of the region of their series are not reliable
   * enough to reject an antiderivative.
   */
  private static boolean isElementary(IExpr result) {
    return result.isFree(f -> f.isAST() && !(f.head() instanceof ISymbol
        && ELEMENTARY_HEADS.contains((ISymbol) f.head())), false);
  }

  /** Whether a power of a base with <code>x</code> in it has a non-integer exponent. */
  private static boolean hasRadicalOf(IExpr fx, IExpr x) {
    return fx.has(p -> p.isPower() && !p.exponent().isInteger() && !p.base().isFree(x, true),
        true);
  }

  /**
   * The integral of the partial fractions of the integrand in <code>x</code>, where the factors
   * which are no polynomials in <code>x</code> are constants of the decomposition. Every fraction
   * is integrated on its own; one which has no antiderivative stays unevaluated.
   *
   * @return {@link F#NIL} if the integrand has no partial fractions
   */
  private static @AllowNIL IExpr integratePartialFractions(IAST fx, IExpr x,
      EvalEngine engine) {
    IExpr fractions = engine.evalQuiet(F.Apart(fx, x));
    if (!fractions.isPlus() || fractions.equals(fx)) {
      return F.NIL;
    }
    IExpr integral = engine.evaluate(F.Integrate(fractions, x));
    return integral.isAST(S.Integrate, 3) && integral.first().equals(fractions) ? F.NIL
        : integral;
  }

  /**
   * The integrand of <code>Integrate(f, x)</code> or of <code>c*Integrate(f, x)</code> with a
   * factor <code>c</code> free of <code>x</code>, as <code>c*f</code>.
   *
   * @return <code>F.NIL</code> for another term
   */
  private static @AllowNIL IExpr unevaluatedIntegrand(IExpr term, IExpr x) {
    if (term.isAST(S.Integrate, 3) && term.second().equals(x)) {
      return term.first();
    }
    if (term.isTimes()) {
      IAST times = (IAST) term;
      int position = -1;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isAST(S.Integrate, 3) && factor.second().equals(x)) {
          if (position > 0) {
            return F.NIL;
          }
          position = i;
        } else if (!factor.isFree(x)) {
          return F.NIL;
        }
      }
      if (position > 0) {
        return times.setAtCopy(position, times.get(position).first());
      }
    }
    return F.NIL;
  }

  private static IExpr callRestIntegrate(IAST arg1, final IExpr x, final EvalEngine engine) {
    IExpr fxExpanded = F.expand(arg1, false, false, false);
    if (fxExpanded.isAST()) {
      if (fxExpanded.isPlus()) {
        // the integral of a sum is the sum of the integrals
        return step(engine, fxExpanded, x, mapIntegrate((IAST) fxExpanded, x), "Linearity");
      }

      final IAST arg1AST = (IAST) fxExpanded;
      if (arg1AST.isTimes()) {
        // Integrate[a_*y_,x_Symbol] -> a*Integrate[y,x] /; FreeQ[a,x]
        IASTAppendable filterCollector = F.TimesAlloc(arg1AST.size());
        IASTAppendable restCollector = F.TimesAlloc(arg1AST.size());
        arg1AST.filter(filterCollector, restCollector, input -> input.isFree(x, true));
        if (filterCollector.size() > 1) {
          IExpr constantFactor = filterCollector.oneIdentity1();
          if (restCollector.size() > 1) {
            filterCollector.append(F.Integrate(restCollector.oneIdentity0(), x));
          }
          return step(engine, arg1AST, x, filterCollector, "ConstantFactor", constantFactor);
        }
      }

      if (arg1AST.size() >= 3 && arg1AST.isFree(S.Integrate) && arg1AST.isPlusTimesPower()) {
        if (!arg1AST.hasFlag(Flag.IS_DECOMPOSED_PARTIAL_FRACTION) && x.isSymbol()) {
          Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, true);
          if (parts.isPresent()) {
            IExpr temp = AlgebraUtil.partsApart(parts.get(), x, engine);
            if (temp.isPresent() && !temp.equals(arg1) && temp.isPlus()) {
              return step(engine, arg1, x, mapIntegrate((IAST) temp, x), "PartialFractions", temp);
            }
          }
        }
      }
    }
    if (arg1.isTrigFunction() || arg1.isHyperbolicFunction()) {
      // https://github.com/RuleBasedIntegration/Rubi/issues/12
      return F.Integrate(F.TrigToExp(arg1).eval(engine), x)//
          .eval(engine);
    }
    return F.NIL;
  }

  /**
   * The antiderivative of a partial derivative <code>Derivative(n1,...,nm)[f][a1,...,am]</code> in
   * <code>x</code>, where exactly one argument <code>aj</code> is <code>x</code> with an order
   * <code>nj &gt; 0</code> and the other arguments and <code>f</code> are free of <code>x</code>:
   * the same derivative with the order <code>nj - 1</code>.
   *
   * @return {@link F#NIL} if <code>expr</code> is no such derivative
   */
  private static @AllowNIL IExpr integratePartialDerivative(IExpr expr, IExpr x) {
    final IAST[] derivative = expr.isDerivative();
    if (derivative == null || derivative[2] == null) {
      return F.NIL;
    }
    final IAST orders = derivative[0];
    final IAST function = derivative[1];
    final IAST call = derivative[2];
    if (!function.isAST1() || !function.first().isFree(x, true)
        || orders.argSize() != call.argSize()) {
      return F.NIL;
    }
    int position = -1;
    for (int i = 1; i < call.size(); i++) {
      final IExpr arg = call.get(i);
      if (arg.equals(x)) {
        if (position > 0) {
          return F.NIL;
        }
        position = i;
      } else if (!arg.isFree(x, true)) {
        return F.NIL;
      }
    }
    if (position < 0 || !orders.get(position).isInteger()
        || !((IInteger) orders.get(position)).isPositive()) {
      return F.NIL;
    }
    final IASTMutable lowered = orders.copy();
    lowered.set(position, orders.get(position).dec());
    return call.apply(F.unaryAST1(lowered, function.first()));
  }

  /**
   * The definite integral over <code>{y, a, b}</code> of a series in a variable other than
   * <code>y</code>, coefficient by coefficient.
   *
   * @return {@link F#NIL} if the series depends on <code>y</code> through its variable, its point
   *         or the limits, or if a coefficient can't be integrated
   */
  @AllowNIL
  private static IExpr integrateSeriesCoefficients(ASTSeriesData series, IAST yList,
      EvalEngine engine) {
    IExpr y = yList.arg1();
    IExpr x = series.expansionVariable();
    if (x.equals(y) || !x.isFree(y) || !series.expansionPoint().isFree(y)
        || !yList.arg2().isFree(x) || !yList.arg3().isFree(x)) {
      return F.NIL;
    }
    int truncate = series.truncateOrder();
    ASTSeriesData result = new ASTSeriesData(x, series.expansionPoint(), truncate, truncate,
        series.puiseuxDenominator());
    for (int k = series.minExponent(); k < series.exponentBound(); k++) {
      IExpr c = series.coefficient(k);
      if (!c.isZero()) {
        IExpr integral = engine.evaluate(F.Integrate(c, yList));
        if (!integral.isFreeAST(S.Integrate)) {
          return F.NIL;
        }
        result.setCoeff(k, integral);
      }
    }
    return result;
  }

  /** The integral transforms whose unevaluated form is an unknown function of their variable. */
  private static final java.util.Set<IExpr> INERT_TRANSFORMS = java.util.Set.of(
      S.LaplaceTransform, S.InverseLaplaceTransform, S.FourierTransform,
      S.InverseFourierTransform, S.FourierSinTransform, S.FourierCosTransform, S.ZTransform,
      S.InverseZTransform, S.MellinTransform, S.InverseMellinTransform);

  /**
   * <code>true</code> if <code>integrand</code> is an unevaluated integral transform with
   * <code>x</code> in its arguments, or such a transform times factors free of <code>x</code>.
   */
  private static boolean isInertTransform(IExpr integrand, IExpr x) {
    IExpr transform = integrand;
    if (integrand.isTimes()) {
      transform = F.NIL;
      for (IExpr factor : (IAST) integrand) {
        if (!factor.isFree(x)) {
          if (transform.isPresent()) {
            return false;
          }
          transform = factor;
        }
      }
    }
    return transform.isAST() && INERT_TRANSFORMS.contains(transform.head())
        && !transform.isFree(x);
  }

  /**
   * The antiderivative of a sum which is the derivative of a product with an undefined function,
   * <code>g'(x)*k(x) + g(x)*k'(x)</code> is the derivative of <code>g(x)*k(x)</code>. A candidate
   * replaces one derivative factor of a term by its antiderivative; a candidate, or the sum of all
   * of them, whose derivative is the integrand is the result.
   *
   * @return {@link F#NIL} if no candidate fits
   */
  private static @AllowNIL IExpr integrateDerivativeOfProduct(IExpr integrand, IExpr x,
      EvalEngine engine) {
    if (!integrand.isPlus() || integrand.argSize() > 8) {
      return F.NIL;
    }
    final java.util.Set<IExpr> candidates = new java.util.LinkedHashSet<IExpr>();
    for (IExpr term : (IAST) integrand) {
      final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      for (int i = 1; i < factors.size(); i++) {
        final IExpr factor = factors.get(i);
        final IAST[] derivative = factor.isDerivative();
        if (derivative == null || derivative[2] == null || !derivative[1].isAST1()
            || !derivative[1].first().isSymbol() || derivative[1].first().isBuiltInSymbol()) {
          continue;
        }
        final IExpr antiderivative = integratePartialDerivative(factor, x);
        if (antiderivative.isPresent()) {
          candidates.add(engine.evaluate(factors.setAtCopy(i, antiderivative).oneIdentity1()));
        }
      }
    }
    if (candidates.isEmpty() || candidates.size() > 8) {
      return F.NIL;
    }
    final java.util.List<IExpr> tries = new java.util.ArrayList<IExpr>(candidates);
    if (candidates.size() > 1) {
      tries.add(F.Plus(candidates.toArray(new IExpr[0])));
    }
    for (IExpr candidate : tries) {
      engine.checkTimeLimit();
      final IExpr difference =
          engine.evaluate(F.Expand(F.Subtract(F.D(candidate, x), integrand)));
      if (difference.isZero()) {
        return engine.evaluate(candidate);
      }
    }
    return F.NIL;
  }

  /**
   * Map <code>Integrate</code> on <code>ast</code>. Examples:
   *
   * <ul>
   * <li><code>Integrate[{a_, b_,...},x_] -> {Integrate[a,x], Integrate[b,x], ...}</code> or
   * <li><code>Integrate[a_+b_+...,x_] -> Integrate[a,x]+Integrate[b,x]+...</code>
   * </ul>
   *
   * @param ast a <code>List(...)</code> or <code>Plus(...)</code> ast
   * @param x the integration variable
   * @return
   */
  private static IExpr mapIntegrate(IAST ast, final IExpr x) {
    return ast.mapThread(F.Integrate(F.Slot1, x), 1);
  }


  /**
   * Run the Rubi rules under a time budget, see {@link Config#INTEGRATE_RUBI_TIMELIMIT_MILLIS}.
   *
   * <p>
   * Without it a set of rules that cannot finish an integral keeps grinding until the caller's
   * deadline, and the native stages behind them - which may well have an answer - never run at all
   * ({@code Integrate(1/(1+x^5),x)} and the exponential towers are the examples). The budget turns
   * "aborted after 60s" into "the rules gave up after their share, the other stages tried too".
   *
   * <p>
   * The engine enforces time limits through the interrupt flag of the evaluating thread (its
   * evaluation loop throws {@link TimeoutException} when it sees one), so a watchdog that
   * interrupts <em>this</em> thread reuses exactly that mechanism and nothing has to move to
   * another thread - which matters because {@link EvalEngine} is thread-local. Only an interrupt
   * this method raised itself is swallowed; one from the outside stays an abort.
   */
  /** How big a base is still worth factoring to see whether it is a perfect power. */
  private static final int MAX_PERFECT_POWER_LEAF_COUNT = 60;

  /**
   * The integrand with a polynomial base which is a perfect power written as that power.
   *
   * <p>
   * <code>u*(1-2*x+x^2)^p</code> becomes <code>u*(1-x)^(2*p)</code>. Only an integer <code>p</code>
   * qualifies: for a fractional one the two are different functions, since
   * <code>((1-x)^2)^(1/2)</code> is <code>Abs(1-x)</code> rather than <code>1-x</code>.
   *
   * @return {@link F#NIL} if nothing in the integrand is of that shape
   */
  private static IExpr normalizePerfectPowerBase(IAST fx, IExpr x, EvalEngine engine) {
    if (!x.isSymbol()) {
      return F.NIL;
    }
    if (fx.isPower()) {
      IExpr rewritten = perfectPower(fx, x, engine);
      return rewritten.isPresent() && rewritten.isAST() ? rewritten : F.NIL;
    }
    if (!fx.isTimes()) {
      return F.NIL;
    }
    IASTAppendable product = F.NIL;
    for (int i = 1; i <= fx.argSize(); i++) {
      IExpr rewritten = perfectPower(fx.get(i), x, engine);
      if (rewritten.isPresent()) {
        if (product.isNIL()) {
          product = fx.copyAppendable();
        }
        product.set(i, rewritten);
      }
    }
    if (product.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(product);
    return result.isAST() ? result : F.NIL;
  }

  /**
   * One factor of the integrand, written as a power of the root of its base.
   *
   * <p>
   * Only a quadratic is looked at, and only through its discriminant, so that no factorization is
   * needed: <code>a + b*x + c*x^2</code> with <code>b^2 == 4*a*c</code> is
   * <code>c*(x + b/(2*c))^2</code> whatever the coefficients are made of. Factoring would not do
   * here anyway - it leaves <code>Sqrt(3)*x^2 - 6*(1+Sqrt(3))*x + 6*(3+2*Sqrt(3))</code> alone, and
   * that is one of the squares this has to see.
   */
  private static IExpr perfectPower(IExpr factor, IExpr x, EvalEngine engine) {
    if (!factor.isPower() || !factor.exponent().isInteger() || factor.exponent().isZero()) {
      return F.NIL;
    }
    IExpr base = factor.base();
    if (!base.isPlus() || base.leafCount() > MAX_PERFECT_POWER_LEAF_COUNT
        || !engine.evaluate(F.PolynomialQ(base, x)).isTrue()
        || engine.evaluate(F.Exponent(base, x)).toIntDefault() != 2) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Coefficient(base, x, F.C2));
    IExpr b = engine.evaluate(F.Coefficient(base, x, F.C1));
    IExpr a = engine.evaluate(F.Coefficient(base, x, F.C0));
    if (c.isZero() || b.isZero()) {
      // A missing middle term is the case the rules already read correctly.
      return F.NIL;
    }
    IExpr discriminant = engine.evaluate(F.Simplify(F.Subtract(F.Sqr(b), F.Times(F.C4, a, c))));
    if (!discriminant.isZero()) {
      return F.NIL;
    }
    IExpr root = engine.evaluate(F.Plus(x, F.Divide(b, F.Times(F.C2, c))));
    // The discriminant was simplified to reach zero, so what it implies is checked rather than
    // taken: a wrong root here would silently change the integrand.
    IExpr residual = engine.evaluate(F.Simplify(F.Subtract(F.Times(c, F.Sqr(root)), base)));
    if (!residual.isZero()) {
      return F.NIL;
    }
    IExpr exponent = factor.exponent();
    return engine.evaluate(F.Times(F.Power(c, exponent), F.Power(root, F.Times(F.C2, exponent))));
  }

  /**
   * Run the Rubi rules under the budget of {@link #rubiBudgetMillis(EvalEngine)}.
   *
   * <p>
   * A watchdog is armed whenever none is running for this thread. An {@code Integrate} which the
   * rules themselves ask for is covered by the one its caller armed, and a second watchdog would
   * interrupt the same thread a second time for a budget which is not its own.
   *
   * <p>
   * The nesting depth does not tell the two apart. A definite integral asks for its antiderivative
   * one level down without ever running the rules itself, and the stages behind the rules - the
   * rewrite with {@code TrigToExp} in {@link #callRestIntegrate}, the exponential and the surd
   * stage - ask for a rewritten integral after the budget of their own level has ended. Arming only
   * at depth 1 left the rules of all of these without any limit:
   * <code>Integrate(Sin(Cos(Tan(x))), {x,1,3})</code> did not return (issue #1528).
   */
  private static IExpr integrateByRubiRulesWithBudget(IAST arg1, IExpr x, IAST ast,
      EvalEngine engine, boolean[] timedOut) {
    if (RUBI_BUDGET_ARMED.get()) {
      return integrateByRubiRules(arg1, x, ast, engine);
    }
    RUBI_BUDGET_ARMED.set(Boolean.TRUE);
    try {
      final long budget = rubiBudgetMillis(engine);
      if (budget <= 0) {
        return integrateByRubiRules(arg1, x, ast, engine);
      }
      return TimeLimits.call(() -> integrateByRubiRules(arg1, x, ast, engine), budget, () -> {
        timedOut[0] = true;
        return F.NIL;
      });
    } finally {
      RUBI_BUDGET_ARMED.remove();
    }
  }

  /**
   * {@link #callRestIntegrate} for an integrand on which the Rubi rules ran out of their budget.
   * The integrals it splits the integrand into are integrated here, all of them within one half of
   * the Rubi budget, and not handed back unevaluated.
   *
   * <p>
   * Handed back, every piece is evaluated afterwards as an integral of its own, with a whole Rubi
   * budget of its own. A piece which holds the part the rules could not finish runs out of that
   * budget once more: <code>Integrate(Sqrt(x)*(a+b*ArcTan(c*x^2))^2, x)</code> took two budgets,
   * one for the whole integrand and one for the term with <code>b^2</code>, and every further
   * hard term took another one.
   *
   * <p>
   * The pieces are integrated from the smallest to the largest, each within an equal share of the
   * time left, so the time an easy piece doesn't use goes to the ones after it. A piece is
   * integrated at the depth it would have been evaluated at when handed back. One which doesn't
   * finish in its share stays an unevaluated integral, marked as evaluated, so that it is not tried
   * once more.
   *
   * @return {@link F#NIL} if the integrand isn't split
   */
  private static @AllowNIL IExpr integrateSplitWithin(IAST fx, IExpr x, EvalEngine engine) {
    final long shared = rubiBudgetMillis(engine) / 2;
    if (shared <= 0) {
      return callRestIntegrate(fx, x, engine);
    }
    final long deadline = EvalEngine.deadlineClockMillis() + shared;
    final IExpr split =
        IntegrateTimeBudget.runWithin(() -> callRestIntegrate(fx, x, engine), shared);
    if (split.isNIL()) {
      return F.NIL;
    }
    // the integrals of the split which were never evaluated
    java.util.Set<IExpr> pieces = new java.util.LinkedHashSet<>();
    collectUnevaluatedIntegrals(split, x, pieces);
    if (pieces.isEmpty()) {
      return split;
    }
    java.util.List<IExpr> ordered = new java.util.ArrayList<>(pieces);
    ordered.sort(java.util.Comparator.comparingLong(IExpr::leafCount));
    java.util.Map<IExpr, IExpr> integrals = new java.util.HashMap<>();
    final int depth = EVAL_DEPTH.get();
    for (int i = 0; i < ordered.size(); i++) {
      final IExpr g = engine.evaluate(ordered.get(i).first());
      final long share = (deadline - EvalEngine.deadlineClockMillis()) / (ordered.size() - i);
      IExpr integral = F.NIL;
      if (share > 0) {
        EVAL_DEPTH.set(depth - 1);
        try {
          integral = IntegrateTimeBudget.runWithin(() -> engine.evaluate(F.Integrate(g, x)), share);
        } finally {
          EVAL_DEPTH.set(depth);
        }
      }
      if (integral.isNIL()) {
        integral = F.Integrate(g, x);
      }
      integrals.put(ordered.get(i), integral);
    }
    IExpr result = F.subst(split, part -> {
      IExpr integral = integrals.get(part);
      return integral != null ? integral : F.NIL;
    });
    // stamped last: the stamp of an integral given up inside a piece went stale while the pieces
    // after it were integrated
    stampIntegrals(result, x, engine);
    return result;
  }

  /** Mark every integral <code>Integrate(g, x)</code> in <code>expr</code> as evaluated. */
  private static void stampIntegrals(IExpr expr, IExpr x, EvalEngine engine) {
    if (expr.isAST(S.Integrate, 3) && expr.second().equals(x)) {
      engine.stampConstructedFixedPoint((IAST) expr);
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        stampIntegrals(arg, x, engine);
      }
    }
  }

  /** The integrals <code>Integrate(g, x)</code> in <code>expr</code> never evaluated so far. */
  private static void collectUnevaluatedIntegrals(IExpr expr, IExpr x,
      java.util.Set<IExpr> integrals) {
    if (expr.isAST(S.Integrate, 3) && expr.second().equals(x)) {
      if (((IAST) expr).getEvalEpoch() == 0L) {
        integrals.add(expr);
      }
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectUnevaluatedIntegrals(arg, x, integrals);
      }
    }
  }

  /** The Rubi budget for this evaluation, or {@code <= 0} to run the rules unbounded. */
  private static long rubiBudgetMillis(EvalEngine engine) {
    long budgetMillis = MachineProfile.millis(Config.INTEGRATE_RUBI_TIMELIMIT_MILLIS);
    if (budgetMillis <= 0) {
      return 0;
    }
    double remainingSeconds = engine.getRemainingSeconds();
    if (remainingSeconds >= 0.0) {
      // leave the native stages a slice of whatever time the caller granted
      long share = (long) (remainingSeconds * 1000.0 * Config.INTEGRATE_RUBI_TIMELIMIT_SHARE);
      budgetMillis = Math.min(budgetMillis, share);
    }
    return budgetMillis;
  }

  /**
   * Does the variable occur inside an argument which a head of <code>integrand</code> holds?
   *
   * <p>
   * The rules cannot integrate such an integrand, but they rewrite it before they find that out.
   * Their utility function {@code TrigSimplifyRecur} maps itself over every subexpression, and
   * under a held head, for example the {@code HoldAll} {@code Piecewise}, those calls are never
   * evaluated. So {@code E^t*Piecewise({{2,0<=t<=1}},0)} came back as the unevaluated integral of
   * {@code E^t*Piecewise({{2,0<=t<=1}},Rubi`trigsimplifyrecur(0))}. The rewritten integral carries
   * a Rubi symbol, so it bypasses the rules too and is returned as it stands. An inert operation
   * {@code Inactive(f)[...]} holds its arguments the same way: the integral of
   * {@code f(x)*E^(3*Inactive(Integrate)[f(K(1)),{K(1),1,x}])} came back with
   * {@code Rubi`trigsimplifyrecur(f(K(1)))} inside the inert integral.
   */
  private static boolean holdsTheVariable(IAST integrand, IExpr x) {
    return !integrand.isFree(part -> part.isAST() && !part.isFree(x) && (isHoldAllHead(part.head())
        // an inert operation Inactive(f)[...], such as an integral whose limit is the variable
        || part.head().isAST(S.Inactive, 2)), true);
  }

  private static boolean isHoldAllHead(IExpr head) {
    return head.isSymbol() && (((ISymbol) head).getAttributes() & ISymbol.HOLDALL) != 0;
  }

  private static IExpr integrateByRubiRules(IAST arg1, IExpr x, IAST ast, EvalEngine engine) {
    if (holdsTheVariable(arg1, x)) {
      return F.NIL;
    }
    if (arg1.isFreeAST(s -> s.isSymbol() && ((ISymbol) s).isContext(Context.RUBI))) {
      int limit = engine.getRecursionLimit();
      boolean quietMode = engine.isQuietMode();
      if (arg1.isNumericFunctionAST() || INT_RUBI_FUNCTIONS.contains(arg1.topHead())
          || arg1.topHead().getSymbolName().startsWith("§")) {

        // Persistent per-engine LRU memo for Rubi results. Entry semantics:
        // - F.NIL: in-progress sentinel - the same integral is already being matched further up
        // the call stack (breaks rule-recursion cycles),
        // - the input `ast` itself: the rules matched nothing for this integral,
        // - anything else: the rule result.
        // Rubi answers depend on the active assumptions, so while assumptions are set the memo
        // is neither trusted nor written - only the cycle sentinel is used (and removed again in
        // the finally block below, because it is left as F.NIL on that path).
        final boolean assumptionsActive = engine.getAssumptions() != null;
        if (engine.rubiASTCache == null) {
          engine.rubiASTCache =
              CacheBuilder.newBuilder().maximumSize(Config.INTEGRATE_RUBI_CACHE_SIZE).build();
        }
        IExpr cached = engine.rubiASTCache.getIfPresent(ast);
        if (cached != null) {
          if (cached.isNIL()) {
            return callRestIntegrate(arg1, x, engine);
          }
          if (!assumptionsActive) {
            if (cached.equals(ast)) {
              return F.NIL;
            }
            return cached;
          }
        }
        try {
          try {
            engine.setQuietMode(true);
            // the depth the rules may use is counted from the depth of this call: an integral
            // inside another function gets the same rules depth as one at the top level
            int rulesLimit =
                engine.getRecursionCounter() + Config.INTEGRATE_RUBI_RULES_RECURSION_LIMIT;
            if (limit <= 0 || limit > rulesLimit) {
              engine.setRecursionLimit(rulesLimit);
            }

            engine.rubiASTCache.put(ast, F.NIL);
            final boolean outerInRubi = IN_RUBI_RULES.get();
            IExpr temp;
            try {
              IN_RUBI_RULES.set(Boolean.TRUE);
              temp = S.Integrate.evalDownRule(engine, ast);
            } finally {
              IN_RUBI_RULES.set(outerInRubi);
            }
            if (temp.isPresent()) {
              if (temp.equals(ast)) {
                if (!assumptionsActive) {
                  engine.rubiASTCache.put(ast, ast);
                }
                return F.NIL;
              }
              if (!assumptionsActive && temp.isAST()) {
                engine.rubiASTCache.put(ast, temp);
                if (!isCompleteAntiderivative(temp)) {
                  PARTIAL_RUBI_ANSWERS.get().add(ast);
                }
              }
              return temp;
            }
            if (!assumptionsActive) {
              // remember that the rules have no match for this integral
              engine.rubiASTCache.put(ast, ast);
            }
          } catch (RecursionLimitExceeded rle) {
            engine.setRecursionLimit(limit);
            return F.NIL;
          } catch (ApfloatInterruptedException | PreemptingException | AbortException ex) {
            // a user Abort[] (or an engine abort) must terminate the whole evaluation instead
            // of being treated as "the rules failed, try the next integration stage"
            throw ex;
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            engine.setRecursionLimit(limit);
            return Errors.printMessage(S.Integrate, rex, engine);
          }

        } catch (final FailedException fe) {
          // Rubi utility functions use FailedException as internal control flow, treat as "no
          // result from the rules"
        } finally {
          engine.setRecursionLimit(limit);
          IExpr sentinel = engine.rubiASTCache.getIfPresent(ast);
          if (sentinel != null && sentinel.isNIL()) {
            // an exception/assumption path left the in-progress sentinel behind: this attempt
            // is retryable (budget, recursion limit, assumptions), don't memoize it as failure
            engine.rubiASTCache.invalidate(ast);
          }
          engine.setQuietMode(quietMode);
        }
      }
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
  }

  @Override
  public int ruleOptionPosition() {
    // a rule is no integration variable: an unknown option is reported as one
    return 3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
    setOptions(newSymbol,
        new IBuiltInSymbol[] {S.Assumptions, S.Method, S.PrincipalValue, S.GenerateConditions,
            S.GeneratedParameters},
        new IExpr[] {S.$Assumptions, S.Automatic, S.False, S.Automatic, S.None});
    super.setUp(newSymbol);

    if (!Config.JAS_NO_THREADS) {
      final Thread initThread;
      if (Config.THREAD_FACTORY != null) {
        initThread = Config.THREAD_FACTORY.newThread(new IntegrateInitializer());
      } else {
        initThread = new Thread(new IntegrateInitializer(), "IntegrateInitializer");
      }
      initThread.start();
    } else {
      // see #evaluate() method
    }
  }
}
