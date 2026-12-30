package org.matheclipse.core.builtin;

import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PiecewiseFold;
import org.matheclipse.core.eval.SimplifyUtil;
import org.matheclipse.core.eval.ZeroIdentity;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.reflection.system.TrigSimplifyFu;

public class SimplifyFunctions {
  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.FullSimplify.setEvaluator(new FullSimplify());
      S.Simplify.setEvaluator(new Simplify());
    }
  }

  /**
   *
   *
   * <pre>
   * Simplify(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * simplifies <code>expr</code>
   *
   * </blockquote>
   *
   * <pre>
   * Simplify(expr, option1, option2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * simplify <code>expr</code> with some additional options set
   *
   * </blockquote>
   *
   * <ul>
   * <li>Assumptions - use assumptions to simplify the expression
   * <li>ComplexFunction - use this function to determine the &ldquo;weight&rdquo; of an expression.
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Simplify(1/2*(2*x+2))
   * x+1
   *
   * &gt;&gt; Simplify(2*Sin(x)^2 + 2*Cos(x)^2)
   * 2
   *
   * &gt;&gt; Simplify(x)
   * x
   *
   * &gt;&gt; Simplify(f(x))
   * f(x)
   *
   * &gt;&gt; Simplify(a*x^2+b*x^2)
   * (a+b)*x^2
   * </pre>
   *
   * <p>
   * Simplify with an assumption:
   *
   * <pre>
   * &gt;&gt; Simplify(Sqrt(x^2), Assumptions -&gt; x&gt;0)
   * x
   * </pre>
   *
   * <p>
   * For <code>Assumptions</code> you can define the assumption directly as second argument:
   *
   * <pre>
   * &gt;&gt; Simplify(Sqrt(x^2), x&gt;0)
   * x
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt; Simplify(Abs(x), x&lt;0)
   * Abs(x)
   * </pre>
   *
   * <p>
   * With this &ldquo;complexity function&rdquo; the <code>Abs</code> expression gets a
   * &ldquo;heavier weight&rdquo;.
   *
   * <pre>
   * &gt;&gt; complexity(x_) := 2*Count(x, _Abs, {0, 10}) + LeafCount(x)
   *
   * &gt;&gt; Simplify(Abs(x), x&lt;0, ComplexityFunction-&gt;complexity)
   * -x
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="FullSimplify.md">FullSimplify</a>
   */
  static class Simplify extends AbstractFunctionEvaluator {

    /**
     * <code>Max(a,b)</code> and <code>Min(a,b)</code> of real <code>a</code>, <code>b</code> as
     * <code>(a+b+Abs(a-b))/2</code> and <code>(a+b-Abs(a-b))/2</code>.
     *
     * @return {@link F#NIL} if there is no such <code>Max</code> or <code>Min</code>
     */
    private static @AllowNIL IExpr maxMinAsAbs(IExpr expr, EvalEngine engine) {
      IExpr rewritten = F.subst(expr, e -> {
        if ((e.isAST(S.Max, 3) || e.isAST(S.Min, 3)) && e.first().isRealResult()
            && e.second().isRealResult()) {
          IExpr abs = F.Abs(F.Subtract(e.first(), e.second()));
          return F.Times(F.C1D2,
              F.Plus(e.first(), e.second(), e.isAST(S.Max) ? abs : F.Negate(abs)));
        }
        return F.NIL;
      });
      // expand only the parts with an Abs, a factor free of it stays as it is
      return rewritten.isPresent() ? engine.evaluate(F.Expand(rewritten, S.Abs)) : F.NIL;
    }

    /**
     * The remainder of the polynomial <code>expr</code> modulo the polynomial equations among the
     * <code>assumptions</code>, <code>x^3+x</code> is <code>4*x</code> for <code>x^2==3</code>, or
     * {@link F#NIL}.
     */
    private static @AllowNIL IExpr reduceByEquations(IExpr expr, IExpr assumptions, EvalEngine engine) {
      if (!expr.isAST()) {
        return F.NIL;
      }
      IASTAppendable polynomials = F.ListAlloc();
      collectEquations(assumptions, polynomials, engine);
      if (polynomials.isEmpty()) {
        return F.NIL;
      }
      IExpr variables = engine.evaluate(F.unaryAST1(S.Variables, polynomials));
      if (!variables.isList() || variables.isEmpty()
          || !((IAST) variables).forAll(x -> x.isSymbol())) {
        return F.NIL;
      }
      IAST variableList = (IAST) variables;
      if (!polynomials.forAll(p -> p.isPolynomial(variableList))
          || expr.isFree(x -> x.isSymbol() && variableList.contains(x), true)) {
        return F.NIL;
      }
      IExpr numerator = expr;
      IExpr denominator = F.C1;
      if (!expr.isPolynomial(variableList)) {
        IExpr together = engine.evaluate(F.Together(expr));
        numerator = engine.evaluate(F.Numerator(together));
        denominator = engine.evaluate(F.Denominator(together));
        if (!numerator.isPolynomial(variableList) || !denominator.isPolynomial(variableList)) {
          return F.NIL;
        }
      }
      IExpr basis = engine.evaluate(F.GroebnerBasis(polynomials, variableList));
      if (!basis.isList() || basis.isEmpty() || ((IAST) basis).exists(x -> x.isNumber())) {
        // no equations left, or inconsistent ones
        return F.NIL;
      }
      IExpr reducedNumerator = remainder(numerator, (IAST) basis, variableList, engine);
      IExpr reducedDenominator = remainder(denominator, (IAST) basis, variableList, engine);
      if (reducedNumerator.isNIL() || reducedDenominator.isNIL()
          || reducedDenominator.isZero()) {
        return F.NIL;
      }
      return engine.evaluate(F.Together(F.Divide(reducedNumerator, reducedDenominator)));
    }

    /** The remainder of the polynomial <code>p</code> modulo the Groebner <code>basis</code>. */
    private static @AllowNIL IExpr remainder(IExpr p, IAST basis, IAST variables, EvalEngine engine) {
      if (p.isNumber()) {
        return p;
      }
      IExpr reduce = engine.evaluate(F.ternaryAST3(S.PolynomialReduce, p, basis, variables));
      return reduce.isList2() ? reduce.second() : F.NIL;
    }

    /**
     * The negative number of a product goes into the odd power of a sum with values of functions, if
     * at least half of the terms of the sum are negative: <code>-a/(Cos(b)-Cos(c))^3</code> is
     * <code>a/(-Cos(b)+Cos(c))^3</code>. A polynomial gets its sign from <code>Together</code>.
     */
    private static @AllowNIL IExpr signIntoOddPower(IExpr expr) {
      if (!expr.isTimes() || !expr.first().isNegative()) {
        return F.NIL;
      }
      final IAST times = (IAST) expr;
      for (int i = 2; i < times.size(); i++) {
        final IExpr base = times.get(i).base();
        final IExpr exponent = times.get(i).exponent();
        if (base.isPlus() && exponent.isInteger() && exponent.isOdd()
            && Math.abs(exponent.toIntDefault(1)) >= 3
            && !base.isPolynomialShape(x -> x.isSymbol() || x.isNumber())) {
          final long negative =
              ((IAST) base).count(term -> term.isNegative() || term.first().isNegative());
          if (2 * negative >= base.argSize()) {
            final IExpr sum = ((IAST) base).map(term -> F.Negate(term), 1);
            return times.setAtCopy(1, times.first().negate()).setAtCopy(i, F.Power(sum, exponent));
          }
        }
      }
      return F.NIL;
    }

    /**
     * The integer factor of an exponent moved into an integer base, <code>3^(2*k)</code> is
     * <code>9^k</code> and <code>10^(3*x)</code> is <code>1000^x</code>, or into a base with a
     * positive integer factor, <code>(3*t)^(2*k)</code> is <code>9^k*t^(2*k)</code>; or
     * {@link F#NIL}.
     */
    private static @AllowNIL IExpr integerExponentIntoBase(IExpr expr, EvalEngine engine) {
      if (!expr.isAST()) {
        return F.NIL;
      }
      IExpr replaced = expr.replaceAll(x -> {
        if (x.isPower() && x.base().isInteger() && x.exponent().isTimes()
            && x.exponent().first().isInteger()) {
          IInteger base = (IInteger) x.base();
          IInteger factor = ((IInteger) x.exponent().first()).abs();
          int n = factor.toIntDefault();
          if (n >= 2 && n <= 64 && base.bitLength() * n <= 128 && !base.isMinusOne()
              && !base.isZero() && !base.isOne()) {
            IExpr rest = x.exponent().first().isNegative()
                ? F.Times(F.CN1, ((IAST) x.exponent()).rest().oneIdentity1())
                : ((IAST) x.exponent()).rest().oneIdentity1();
            if (base.isPositive() || rest.isIntegerResult()) {
              // (-3)^(2*x) is 9^x for an integer x only
              return F.Power(base.powerRational(n), rest);
            }
          }
        }
        if (x.isPower() && x.base().isTimes() && x.base().first().isInteger()
            && x.base().first().isPositive() && x.exponent().isTimes()
            && x.exponent().first().isInteger()) {
          // (3*t)^(2*k) is 9^k*t^(2*k): a positive factor of the base splits off
          IInteger factor = (IInteger) x.base().first();
          int n = x.exponent().first().toIntDefault();
          if (n >= 2 && n <= 64 && factor.bitLength() * n <= 128 && !factor.isOne()) {
            return F.Times(
                F.Power(factor.powerRational(n), ((IAST) x.exponent()).rest().oneIdentity1()),
                F.Power(((IAST) x.base()).rest().oneIdentity1(), x.exponent()));
          }
        }
        return F.NIL;
      });
      return replaced.isPresent() ? engine.evaluate(replaced) : F.NIL;
    }

    /**
     * Simplify with every subexpression that matches a pattern of the <code>ExcludedForms</code>
     * option replaced by a unique symbol, then put the subexpressions back. {@link F#NIL} if the
     * option isn't given.
     */
    private static @AllowNIL IExpr simplifyExcludedForms(IAST ast, EvalEngine engine) {
      int position = ast.indexOf(
          x -> (x.isRuleAST()) && x.first() == S.ExcludedForms);
      if (position <= 1) {
        return F.NIL;
      }
      IExpr forms = ast.get(position).second();
      IASTAppendable inner = ast.removeAtClone(position);
      IAST patterns = forms.isList() ? (IAST) forms : F.list(forms);
      if (patterns.isEmpty()) {
        return engine.evaluate(inner);
      }
      List<IPatternMatcher> matchers = new ArrayList<IPatternMatcher>();
      for (IExpr pattern : patterns) {
        matchers.add(engine.evalPatternMatcher(pattern));
      }
      Map<IExpr, IExpr> symbolOf = new HashMap<IExpr, IExpr>();
      Map<IExpr, IExpr> formOf = new HashMap<IExpr, IExpr>();
      IExpr replaced = ast.arg1().replaceAll(x -> {
        for (IPatternMatcher matcher : matchers) {
          if (matcher.test(x, engine)) {
            return symbolOf.computeIfAbsent(x, k -> {
              ISymbol dummy = F.Dummy();
              formOf.put(dummy, k);
              return dummy;
            });
          }
        }
        return F.NIL;
      });
      if (replaced.isNIL()) {
        return engine.evaluate(inner);
      }
      inner.set(1, replaced);
      IExpr simplified = engine.evaluate(inner);
      IExpr restored = simplified.replaceAll(x -> {
        IExpr form = formOf.get(x);
        return form == null ? F.NIL : form;
      });
      return restored.isPresent() ? engine.evaluate(restored) : simplified;
    }

    /** Append <code>lhs-rhs</code> of every equation of the assumptions to <code>result</code>. */
    private static void collectEquations(IExpr assumptions, IASTAppendable result,
        EvalEngine engine) {
      if (assumptions.isAnd() || assumptions.isList()) {
        ((IAST) assumptions).forEach(x -> collectEquations(x, result, engine));
      } else if (assumptions.isEqual() && assumptions.argSize() == 2) {
        IExpr difference =
            engine.evaluate(F.Expand(F.Subtract(assumptions.first(), assumptions.second())));
        if (!difference.isZero() && !difference.isNumber()) {
          result.append(difference);
        }
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // the sides of -3+2*x+x^2==0 are simplified as 2*x+x^2==3
      IExpr tidyInput = ast.argSize() >= 1 ? SolveUtils.tidyRelations(ast.arg1()) : F.NIL;
      IAST input = tidyInput.isPresent() && tidyInput != ast.arg1()
          ? ast.setAtCopy(1, tidyInput)
          : ast;
      IExpr result = simplifyEvaluate(input, engine);
      if (result.isNIL() && input != ast) {
        result = input.arg1();
      }
      if (result.isPresent()) {
        result = atWorkingPrecision(ast.arg1(), result, engine);
      }
      // 2*x==4 as x==2
      return SolveUtils.tidyResult(result, ast.arg1());
    }

    /**
     * Arbitrary-precision input is simplified at its working precision, the lowest precision of its
     * numbers: every arbitrary-precision number of the result gets that precision, rather than the
     * precision which the steps of the simplification left it, so that expanding
     * <code>3.`4*(1.`4-1.`4*t)^2</code> doesn't lose the digits of a coefficient. A number which
     * lost {@link #ROUNDING_LOSS} digits or more lost them by cancellation, like the coefficients of
     * <code>(1.00000000000000000001`25+x)^2-(1`25+x)^2</code>, and keeps its lower precision. All
     * arbitrary-precision numbers which the simplification computed end with the same precision, the
     * lowest of them. A number of the input which the simplification passed through unchanged, like
     * the elements of <code>{1.5`20, 2.0`10}</code>, keeps its own precision.
     *
     * @param input the expression which was simplified
     * @return the result, with its computed arbitrary-precision numbers at one precision; the result
     *         itself if the input has a machine number or no arbitrary-precision number
     */
    private static IExpr atWorkingPrecision(IExpr input, IExpr result, EvalEngine engine) {
      if (!input.has(IExpr::isArbitraryPrecisionNumber, true)
          || input.has(IExpr::isMachineNumber, true)
          || !result.has(IExpr::isArbitraryPrecisionNumber, true)) {
        return result;
      }
      final IExpr precision = engine.evaluate(F.unaryAST1(S.Precision, input));
      if (!precision.isReal() || !(precision.evalf() > 0.0)) {
        return result;
      }
      // the numbers of the input, by identity: a computed number of the same value is new
      final java.util.Set<IExpr> inputNumbers =
          java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<IExpr, Boolean>());
      input.has(x -> {
        if (x.isArbitraryPrecisionNumber()) {
          inputNumbers.add(x);
        }
        return false;
      }, true);
      final IExpr lifted = result
          .replaceAll(x -> withPrecision(x, precision, inputNumbers, engine)).orElse(result);
      // a number which lost digits by cancellation sets the precision of all computed numbers;
      // the numbers of the input have at least the working precision
      final IExpr lowest = engine.evaluate(F.unaryAST1(S.Precision, lifted));
      if (!lowest.isReal() || !(lowest.evalf() > 0.0)
          || lowest.evalf() >= precision.evalf()) {
        return lifted;
      }
      return lifted.replaceAll(x -> withPrecision(x, lowest, inputNumbers, engine))
          .orElse(lifted);
    }

    /**
     * The digits of precision which the arithmetic of a simplification loses by rounding: a product
     * of <code>k</code> numbers loses about <code>Log10(k)</code> digits.
     */
    private static final double ROUNDING_LOSS = 2.0;

    /**
     * An arbitrary-precision number with the precision <code>precision</code>, unless it lost
     * {@link #ROUNDING_LOSS} digits or more of it.
     *
     * @param inputNumbers the numbers of the input, which keep their precision
     * @return {@link F#NIL} if <code>x</code> is no arbitrary-precision number or keeps its
     *         precision
     */
    private static @AllowNIL IExpr withPrecision(IExpr x, IExpr precision,
        java.util.Set<IExpr> inputNumbers, EvalEngine engine) {
      if (!x.isArbitraryPrecisionNumber() || inputNumbers.contains(x)) {
        return F.NIL;
      }
      final double own = engine.evaluate(F.unaryAST1(S.Precision, x)).evalf();
      if (own <= precision.evalf() - ROUNDING_LOSS) {
        return F.NIL;
      }
      return engine.evaluate(F.binaryAST2(S.SetPrecision, x, precision));
    }

    private @AllowNIL IExpr simplifyEvaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAtom() && ast.isAST1()) {
        return arg1;
      }
      if (arg1.isAST()) {
        IAST list1 = (IAST) arg1;
        int headID = list1.headID();
        switch (headID) {
          case ID.List:
            return list1.mapThread(ast, 1);
          case ID.Rule:
            if (list1.size() == 3) {
              return F.Rule(ast.setAtClone(1, list1.arg1()), ast.setAtClone(1, list1.arg2()));
            }
            break;
        }
      }

      IExpr excluded = simplifyExcludedForms(ast, engine);
      if (excluded.isPresent()) {
        return excluded;
      }

      if (ast.isAST1()) {
        IExpr folded = PiecewiseFold.fold(arg1, true, engine);
        if (folded.isPresent()) {
          return folded;
        }
      }

      // Note: this should also cache FullSimplify calls
      final Object cacheKey = engine.cacheKey(ast);
      IExpr defaultResult = engine.getCacheForKey(cacheKey);
      if (defaultResult != null) {
        return defaultResult;
      }

      IExpr complexityFunctionHead = F.NIL;
      OptionArgs options = null;
      if (ast.argSize() > 1) {
        options = new OptionArgs(ast.topHead(), ast, ast.argSize(), engine);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        complexityFunctionHead = options.getOptionAutomatic(S.ComplexityFunction);
      }
      IExpr assumptionExpr = OptionArgs.determineAssumptions(ast, 2, options);
      AssumptionFunctions.checkWellFormed(ast.topHead(), assumptionExpr, engine);
      IExpr withFacts = AssumptionFunctions.replaceAssumedFacts(arg1, assumptionExpr);
      if (withFacts.isPresent()) {
        // an assumed fact like x or f(x) is True
        return engine.evaluate(ast.setAtCopy(1, engine.evaluate(withFacts)));
      }

      IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        Function<IExpr, Long> complexityFunction =
            SimplifyUtil.createComplexityFunction(complexityFunctionHead, engine);

        if (arg1.isAST() && arg1.isRelationalBinary() && assumptionExpr.isPresent()
            && assumptionExpr.isAST()) {
          // Abs(x)<1 is False for x>1
          final IAssumptions assumptions = Assumptions.getInstance(assumptionExpr);
          final IExpr decided = assumptions == null ? F.NIL
              : AssumptionFunctions.refineAssumptions(arg1, assumptions, engine);
          if (decided.isTrue() || decided.isFalse()) {
            engine.putCacheForKey(cacheKey, decided);
            return decided;
          }
        }
        if (arg1.isAST()) {
          IExpr relational = simplifyRelational((IAST) arg1, ast, complexityFunction, engine);
          if (relational.isPresent()) {
            engine.putCacheForKey(cacheKey, relational);
            return relational;
          }
        }

        long minCounter = complexityFunction.apply(arg1);
        defaultResult = arg1;
        long count = 0L;
        // the input, if the assumptions made it heavier
        IExpr unrefined = F.NIL;
        if (assumptionExpr.isPresent() && assumptionExpr.isAST()) {
          IAssumptions assumptions = Assumptions.getInstance(assumptionExpr);
          if (assumptions != null) {
            engine.setAssumptions(assumptions);
            arg1 = AssumptionFunctions.refineAssumptions(arg1, assumptions, engine);
            count = complexityFunction.apply(arg1);
            IExpr complementary = complementaryRoots(arg1);
            if (complementary.isPresent()) {
              arg1 = engine.evaluate(complementary);
              count = complexityFunction.apply(arg1);
            }
            IExpr halved = halfAngleRadicands(arg1, engine);
            if (halved.isPresent()) {
              // the root of a square can be taken with the assumptions
              IExpr candidate = AssumptionFunctions.refineAssumptions(halved, assumptions, engine);
              long candidateCount = complexityFunction.apply(candidate);
              if (candidateCount < count) {
                arg1 = candidate;
                count = candidateCount;
              }
            }
            IExpr withAbs = maxMinAsAbs(arg1, engine);
            if (withAbs.isPresent()) {
              long candidateCount = complexityFunction.apply(withAbs);
              if (candidateCount < count) {
                arg1 = withAbs;
                count = candidateCount;
              }
            }
            if (count <= minCounter) {
              minCounter = count;
              defaultResult = arg1;
            } else {
              unrefined = defaultResult;
            }
          }
          IExpr reduced = reduceByEquations(arg1, assumptionExpr, engine);
          if (reduced.isPresent()) {
            long reducedCount = complexityFunction.apply(reduced);
            if (reducedCount < minCounter) {
              arg1 = reduced;
              minCounter = reducedCount;
              defaultResult = reduced;
            }
          }
        }

        if (arg1.isPlus() && ZeroIdentity.isZero((IAST) arg1,
            assumptionExpr.isPresent() && assumptionExpr.isAST() ? assumptionExpr : F.NIL,
            isFullSimplifyMode(), engine)) {
          engine.putCacheForKey(cacheKey, F.C0);
          return F.C0;
        }

        // Apply initial standard substitutions
        IExpr temp = F.subst(arg1, F.list( //
            F.Rule(S.GoldenAngle, F.Times(F.Subtract(F.C3, F.CSqrt5), S.Pi)), //
            F.Rule(S.GoldenRatio, F.Times(F.C1D2, F.Plus(F.C1, F.CSqrt5))), //
            F.Rule(S.Degree, F.Divide(S.Pi, F.ZZ(180))) //
        ));

        if (temp.isPresent()) {
          arg1 = temp;
        }

        if (arg1.isDirectedInfinity() && ((IAST) arg1).isAST1()) {
          IExpr normalized =
              normalizeDirectedInfinity((IAST) arg1, complexityFunction, minCounter, engine);
          if (normalized.isPresent()) {
            engine.putCacheForKey(cacheKey, normalized);
            return normalized;
          }
        }

        // run the standard algebraic simplify steps first
        temp = SimplifyUtil.simplifyStep(arg1, defaultResult, complexityFunction, minCounter,
            isFullSimplifyMode() || isVariableFreeNumber(arg1), isFullSimplifyMode(), false,
            engine);

        if (isFullSimplifyMode()) {
          // the rewrites of FullSimplify can lead away from the form which Simplify finds
          IExpr simplified = SimplifyUtil.simplifyStep(arg1, defaultResult, complexityFunction,
              minCounter, isVariableFreeNumber(arg1), false, false, engine);
          if (simplified.isPresent() && complexityFunction.apply(simplified) < complexityFunction
              .apply(temp.orElse(defaultResult))) {
            temp = SimplifyUtil.simplifyStep(simplified, simplified, complexityFunction,
                complexityFunction.apply(simplified), true, true, false, engine);
          }
          // CatalanNumber(n) == Binomial(2*n,n)/(n+1), whose quotients cancel
          final IExpr binomials = arg1.replaceAll(x -> x.isAST(S.CatalanNumber, 2)
              && !x.first().isNumericFunction(true)
                  ? F.Divide(F.Binomial(F.Times(F.C2, x.first()), x.first()),
                      F.Plus(F.C1, x.first()))
                  : F.NIL);
          if (binomials.isPresent()) {
            final IExpr start = engine.evaluate(binomials);
            final IExpr shorter = SimplifyUtil.simplifyStep(start, start, complexityFunction,
                complexityFunction.apply(start), true, true, false, engine).orElse(start);
            // a rational function like 4-6/(2+n) for CatalanNumber(n+1)/CatalanNumber(n) may be a
            // little longer, but not for a complexity function of the user
            final long margin = complexityFunctionHead.isNIL() && shorter
                .isRationalFunctionShape(x -> x.isNumber() || x.isVariable()) ? 4L : 0L;
            if (complexityFunction.apply(shorter) < margin
                + complexityFunction.apply(temp.orElse(defaultResult))) {
              temp = shorter;
            }
          }
        }

        IExpr currentResult = temp.isPresent() ? temp : defaultResult;
        if (currentResult.isAST() && assumptionExpr.isPresent() && assumptionExpr.isAST()
            && engine.getAssumptions() != null) {
          // the transformations can leave a form which the assumptions reduce further
          IExpr refined = AssumptionFunctions.refineAssumptions(currentResult,
              engine.getAssumptions(), engine);
          long refinedCount = complexityFunction.apply(refined);
          if (refinedCount < complexityFunction.apply(currentResult)) {
            currentResult = refined;
            temp = refined;
            minCounter = Math.min(minCounter, refinedCount);
          }
        }
        if (currentResult.isPlus() && assumptionExpr.isPresent() && assumptionExpr.isAST()
            && (currentResult.equals(arg1)
                ? ZeroIdentity.isZeroOnInterval((IAST) currentResult,
                    assumptionExpr, engine)
                : ZeroIdentity.isZero((IAST) currentResult,
                    assumptionExpr, isFullSimplifyMode(), engine))) {
          // the simplified form is a sum which the assumptions show to be 0
          engine.putCacheForKey(cacheKey, F.C0);
          return F.C0;
        }

        // The Fu trigonometric search factors and expands the whole expression several times over,
        // which is prohibitive for a large one: 800ms for a third derivative of
        // E^Sin(x)*Log(1+x^2)/Cosh(x) before it ran into the AST size limit. Its wins are the
        // contractions of small sums, so it gets the same bound as the factorization step.
        if (currentResult.isAST()
            && currentResult.leafCount() < Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
          try {
            IExpr trigTemp =
                TrigSimplifyFu.simplify((IAST) currentResult, engine, complexityFunction);
            if (trigTemp.isPresent() && !trigTemp.equals(currentResult)) {
              long trigCount = complexityFunction.apply(trigTemp);
              if (trigCount < minCounter) {
                minCounter = trigCount;
                temp = trigTemp;
              }
            }
          } catch (LimitException le) {
            // the trigonometric candidate hit an evaluation limit; keep what the pipeline found
          }
        }

        IExpr best = temp.isPresent() ? temp : defaultResult;
        IExpr powers = integerExponentIntoBase(best, engine);
        if (powers.isPresent() && engine.getAssumptions() != null) {
          powers = AssumptionFunctions.refineAssumptions(powers, engine.getAssumptions(), engine);
        }
        if (powers.isPresent()
            && complexityFunction.apply(powers) <= complexityFunction.apply(best)) {
          temp = powers;
        }
        best = temp.orElse(defaultResult);
        IExpr signs = best.replaceAll(x -> signIntoOddPower(x));
        if (signs.isPresent()) {
          signs = engine.evaluate(signs);
          if (complexityFunction.apply(signs) < complexityFunction.apply(best)) {
            temp = signs;
          }
        }

        if (assumptionExpr.isPresent() && engine.getAssumptions() != null) {
          best = temp.orElse(defaultResult);
          IExpr negated = imaginaryRootAsNegativeRadicand(best);
          // With the assumptions the evaluation splits these forms again: Sqrt(1-x) is
          // I*Sqrt(-1+x) and Log(1-x) is I*Pi+Log(-1+x) for x>1.
          engine.setAssumptions(null);
          if (negated.isPresent()) {
            negated = engine.evaluate(negated);
            if (complexityFunction.apply(negated) < complexityFunction.apply(best)) {
              temp = negated;
              best = negated;
            }
          }
          if (unrefined.isPresent()) {
            IExpr candidate = SimplifyUtil.simplifyStep(unrefined, unrefined, complexityFunction,
                complexityFunction.apply(unrefined),
                isFullSimplifyMode() || isVariableFreeNumber(unrefined), isFullSimplifyMode(),
                false, engine);
            if (candidate.isPresent()
                && complexityFunction.apply(candidate) < complexityFunction.apply(best)) {
              temp = candidate;
            }
          }
        }

        if (temp.isPresent()) {
          engine.putCacheForKey(cacheKey, temp);
          return temp;
        }

      } catch (ArithmeticException e) {
        // Fall back gracefully
      } finally {
        engine.setAssumptions(oldAssumptions);
      }

      return F.NIL;
    }

    /**
     * Merge the bounds of each variable: <code>x&gt;1&amp;&amp;y&gt;0&amp;&amp;x&gt;2</code> is
     * <code>x&gt;2&amp;&amp;y&gt;0</code>, and <code>x^2&gt;4&amp;&amp;x&gt;0</code> is
     * <code>x&gt;2</code>.
     *
     * @param logic an <code>And</code> or <code>Or</code>
     * @return {@link F#NIL} if no variable has two bounds or the result isn't simpler
     */
    private static @AllowNIL IExpr simplifyBounds(IAST logic,
        Function<IExpr, Long> complexityFunction, EvalEngine engine) {
      final Map<IExpr, IASTAppendable> bounds = new LinkedHashMap<IExpr, IASTAppendable>();
      for (IExpr part : logic) {
        final IAST variables = new VariablesSet(part).getVarList();
        if (variables.argSize() == 1 && isBound(part, variables.arg1())) {
          bounds.computeIfAbsent(variables.arg1(), x -> F.ast(logic.head(), logic.argSize()))
              .append(part);
        }
      }
      final Map<IExpr, IExpr> merged = new HashMap<IExpr, IExpr>();
      for (Map.Entry<IExpr, IASTAppendable> entry : bounds.entrySet()) {
        final IAST parts = entry.getValue();
        final IExpr x = entry.getKey();
        // x^2<4 holds for x==I too, but not together with x>0
        if (parts.argSize() < 2 && !parts.arg1().isAnd() && !parts.arg1().isOr()
            || !parts.forAll(part -> isLinearBound(part, x))
            && !(logic.isAnd() && parts.exists(part -> isLinearBound(part, x)))) {
          continue;
        }
        final IExpr reduced =
            engine.evalQuiet(F.ternaryAST3(S.Reduce, parts, entry.getKey(), S.Reals));
        if (reduced.isFree(S.Reduce, true)
            && complexityFunction.apply(reduced) < complexityFunction.apply(parts)) {
          // the merged bound stands at the place of the first one
          merged.put(parts.arg1(), reduced);
          for (int i = 2; i <= parts.argSize(); i++) {
            merged.putIfAbsent(parts.get(i), F.NIL);
          }
        }
      }
      if (merged.isEmpty()) {
        return simplifyFunctionBounds(logic, engine);
      }
      final IASTAppendable result = F.ast(logic.head(), logic.argSize());
      for (IExpr part : logic) {
        final IExpr bound = merged.getOrDefault(part, part);
        if (bound.isPresent()) {
          result.append(bound);
        }
      }
      return engine.evaluate(result);
    }

    /**
     * Drop a bound of an expression which another one implies:
     * <code>f(x)&gt;1&amp;&amp;f(x)&gt;2</code> is <code>f(x)&gt;2</code>.
     *
     * @return {@link F#NIL} if there is no such bound
     */
    private static @AllowNIL IExpr simplifyFunctionBounds(IAST logic, EvalEngine engine) {
      final IASTAppendable result = F.ast(logic.head(), logic.argSize());
      for (IExpr part : logic) {
        IExpr bound = part;
        for (int i = 1; i < result.size() && bound.isPresent(); i++) {
          final IExpr stronger = strongerBound(result.get(i), part, engine);
          if (stronger.isPresent()) {
            final IExpr weaker = stronger == part ? result.get(i) : part;
            result.set(i, logic.isAnd() ? stronger : weaker);
            bound = F.NIL;
          }
        }
        if (bound.isPresent()) {
          result.append(bound);
        }
      }
      return result.argSize() == logic.argSize() ? F.NIL : result.oneIdentity0();
    }

    /**
     * The one of two bounds of the same expression in the same direction which implies the other.
     *
     * @return {@link F#NIL} for other relations
     */
    private static @AllowNIL IExpr strongerBound(IExpr a, IExpr b, EvalEngine engine) {
      if (!isOrder(a) || !isOrder(b) || !a.first().equals(b.first()) || a.first().isNumber()
          || !a.second().isRealResult() || !b.second().isRealResult()) {
        return F.NIL;
      }
      final boolean lower = a.isAST(S.Greater) || a.isAST(S.GreaterEqual);
      if (lower != (b.isAST(S.Greater) || b.isAST(S.GreaterEqual))) {
        return F.NIL;
      }
      final IExpr difference = engine.evaluate(F.Subtract(a.second(), b.second()));
      if (difference.isZero()) {
        return a.isAST(S.Greater) || a.isAST(S.Less) ? a : b;
      }
      return difference.isPositiveResult() ? (lower ? a : b)
          : difference.isNegativeResult() ? (lower ? b : a) : F.NIL;
    }

    /** The largest degree of a polynomial which is taken as a bound of its variable. */
    private static final int MAX_BOUND_DEGREE = 4;

    /** Whether <code>e</code> combines order relations of polynomials in <code>x</code>. */
    private static boolean isBound(IExpr e, IExpr x) {
      if (e.isAnd() || e.isOr()) {
        return ((IAST) e).forAll(part -> isBound(part, x));
      }
      return isOrder(e) && isBoundSide(e.first(), x) && isBoundSide(e.second(), x);
    }

    /** Whether <code>e</code> combines order relations of <code>x</code> and a real number. */
    private static boolean isLinearBound(IExpr e, IExpr x) {
      if (e.isAnd() || e.isOr()) {
        return ((IAST) e).forAll(part -> isLinearBound(part, x));
      }
      return isOrder(e) && (e.first().equals(x) && e.second().isRealResult()
          || e.second().equals(x) && e.first().isRealResult());
    }

    private static boolean isOrder(IExpr e) {
      return e.isAST(S.Greater, 3) || e.isAST(S.GreaterEqual, 3) || e.isAST(S.Less, 3)
          || e.isAST(S.LessEqual, 3);
    }

    private static boolean isBoundSide(IExpr e, IExpr x) {
      return e.equals(x) || e.isRealResult() || x.isSymbol()
          && e.isPolynomialOfMaxDegree((ISymbol) x, MAX_BOUND_DEGREE)
          && e.isFree(t -> t.isNumber() && !t.isRational(), true);
    }

    /**
     * Decide a relation by moving everything to the left-hand-side and testing <code>lhs-rhs</code>
     * against <code>0</code>. That is how an identity such as <code>x^2-y^2 == (x+y)*(x-y)</code>
     * is proved.
     *
     * <p>
     * The rewritten form is only used when it actually decides the relation, or when it is simpler
     * than what we started with. Returning it unconditionally — as this did before — turns
     * <code>Simplify(x==y)</code> into the heavier <code>x-y==0</code>.
     *
     * @param relation the relation to simplify
     * @param ast the surrounding <code>Simplify(...)</code> call, reused so that its options carry
     *        over to the subtraction
     * @param complexityFunction weighs the rewritten form against the original
     * @param engine the evaluation engine
     * @return the decided or simpler relation, or {@link F#NIL} to leave it to the normal pipeline
     */
    private static @AllowNIL IExpr simplifyRelational(IAST relation, IAST ast,
        Function<IExpr, Long> complexityFunction, EvalEngine engine) {
      switch (relation.headID()) {
        case ID.Equal:
        case ID.Unequal:
        case ID.Greater:
        case ID.GreaterEqual:
        case ID.Less:
        case ID.LessEqual:
          break;
        case ID.And:
        case ID.Or:
          return simplifyBounds(relation, complexityFunction, engine);
        default:
          return F.NIL;
      }
      if (relation.size() != 3) {
        return F.NIL;
      }
      IExpr cancelled = cancelConstantContent(relation, engine);
      if (cancelled.isPresent()) {
        cancelled = engine.evaluate(cancelled);
        // 3*x>2 evaluates to x>2/3 again, and 3*x==2 is tidied to x==2/3 at the next call
        if (!cancelled.equals(relation)
            && !SolveUtils.tidyRelations(cancelled).orElse(cancelled).equals(relation)) {
          return engine.evaluate(ast.setAtCopy(1, cancelled));
        }
      }
      if (relation.arg2().isZero()) {
        return F.NIL;
      }
      IExpr difference =
          engine.evaluate(ast.setAtClone(1, F.Subtract(relation.arg1(), relation.arg2())));
      IExpr rewritten = engine.evaluate(F.binaryAST2(relation.head(), difference, F.C0));
      if (rewritten.isTrue() || rewritten.isFalse()) {
        return rewritten;
      }
      return complexityFunction.apply(rewritten) < complexityFunction.apply(relation) //
          ? rewritten
          : F.NIL;
    }

    /**
     * Divide both sides of a relation by the positive constant content of <code>lhs-rhs</code>:
     * the greatest common divisor of its rational coefficients times the powers of positive
     * constants like <code>Pi</code> which every term has. <code>4*x+8 == 12*y</code> is
     * <code>2+x == 3*y</code>, <code>x/2 == y</code> is <code>x == 2*y</code> and
     * <code>Pi*x == Pi^2</code> is <code>x == Pi</code>.
     *
     * @return {@link F#NIL} if the content is <code>1</code>
     */
    private static @AllowNIL IExpr cancelConstantContent(IAST relation, EvalEngine engine) {
      IExpr difference = engine.evaluate(F.Expand(F.Subtract(relation.arg1(), relation.arg2())));
      if (difference.isZero() || difference.isNumber()) {
        return F.NIL;
      }
      IAST terms = difference.isPlus() ? (IAST) difference : F.list(difference);
      IRational rational = null;
      Map<IExpr, IInteger> constants = null;
      for (IExpr term : terms) {
        IRational coefficient = F.C1;
        Map<IExpr, IInteger> powers = new HashMap<IExpr, IInteger>();
        IAST factors = term.isTimes() ? (IAST) term : F.list(term);
        for (IExpr factor : factors) {
          if (factor.isRational()) {
            coefficient = coefficient.multiply((IRational) factor);
          } else if (factor.isInexactNumber()) {
            return F.NIL;
          } else {
            IExpr base = factor.isPower() ? factor.base() : factor;
            IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
            if (base.isSymbol() && base.isNumericFunction(true) && exponent.isInteger()
                && exponent.isPositive() && base.isPositiveResult()) {
              powers.put(base, (IInteger) exponent);
            }
          }
        }
        if (rational == null) {
          rational = coefficient.abs();
          constants = powers;
        } else {
          rational = F.QQ(rational.numerator().gcd(coefficient.numerator()),
              rational.denominator().lcm(coefficient.denominator()));
          constants.keySet().retainAll(powers.keySet());
          for (Map.Entry<IExpr, IInteger> entry : constants.entrySet()) {
            IInteger other = powers.get(entry.getKey());
            if (other.isLT(entry.getValue())) {
              entry.setValue(other);
            }
          }
        }
      }
      IASTAppendable content = F.TimesAlloc(1 + constants.size());
      content.append(rational);
      for (Map.Entry<IExpr, IInteger> entry : constants.entrySet()) {
        content.append(F.Power(entry.getKey(), entry.getValue()));
      }
      IExpr divisor = engine.evaluate(content.oneIdentity1());
      if (divisor.isOne() || divisor.isZero()) {
        return F.NIL;
      }
      IExpr lhs = divideTerms(relation.arg1(), divisor, engine);
      IExpr rhs = divideTerms(relation.arg2(), divisor, engine);
      IExpr reversed = reversedHead(relation.head());
      if (lhs.isNegativeSigned() && reversed.isPresent()) {
        if (rhs.isNegativeSigned()) {
          // -x == -2*y is x == 2*y and -x < -2*y is x > 2*y
          return F.binaryAST2(reversed, engine.evaluate(F.Negate(lhs)),
              engine.evaluate(F.Negate(rhs)));
        }
        // -x == 2*y is x+2*y == 0 and -x < 2*y is x+2*y > 0
        return F.binaryAST2(reversed, engine.evaluate(F.Subtract(rhs, lhs)), F.C0);
      }
      return F.binaryAST2(relation.head(), lhs, rhs);
    }

    /**
     * @return the head of the relation with its sides swapped, like <code>Greater</code> for
     *         <code>Less</code>, or {@link F#NIL}
     */
    private static @AllowNIL IExpr reversedHead(IExpr head) {
      if (head == S.Equal || head == S.Unequal) {
        return head;
      }
      if (head == S.Less) {
        return S.Greater;
      }
      if (head == S.Greater) {
        return S.Less;
      }
      if (head == S.LessEqual) {
        return S.GreaterEqual;
      }
      if (head == S.GreaterEqual) {
        return S.LessEqual;
      }
      return F.NIL;
    }

    /** Divide each term of a sum, or the expression itself, by <code>divisor</code>. */
    private static IExpr divideTerms(IExpr expr, IExpr divisor, EvalEngine engine) {
      if (expr.isPlus()) {
        return engine.evaluate(((IAST) expr).map(term -> F.Divide(term, divisor)));
      }
      return engine.evaluate(F.Divide(expr, divisor));
    }

    /**
     * <code>ArcCos(Sqrt(1-u^2))</code> is <code>ArcSin(u)</code> and <code>ArcSin(Sqrt(1-u^2))</code>
     * is <code>ArcCos(u)</code> for <code>0 &lt;= u &lt;= 1</code>; <code>ArcSec</code> and
     * <code>ArcCsc</code> of the reciprocal root and the functions in degrees likewise.
     *
     * @return {@link F#NIL} if there is no such inverse function or <code>u</code> isn't known to be
     *         in <code>[0, 1]</code>
     */
    private static @AllowNIL IExpr complementaryRoots(IExpr expr) {
      return expr.replaceAll(x -> {
        if (!x.isAST1() || !x.first().isPower()) {
          return F.NIL;
        }
        IExpr root = x.first();
        IExpr exponent = root.exponent();
        IExpr radicand = root.base();
        if (radicand.isPower() && radicand.exponent().isMinusOne() && exponent.equals(F.C1D2)) {
          // Sqrt(1/(1-u^2))
          radicand = radicand.base();
          exponent = F.CN1D2;
        }
        boolean reciprocal = exponent.equals(F.CN1D2);
        if (!reciprocal && !exponent.equals(F.C1D2)) {
          return F.NIL;
        }
        ISymbol complement = null;
        switch (x.headID()) {
          case ID.ArcCos:
            complement = reciprocal ? null : S.ArcSin;
            break;
          case ID.ArcSin:
            complement = reciprocal ? null : S.ArcCos;
            break;
          case ID.ArcSec:
            complement = reciprocal ? S.ArcSin : null;
            break;
          case ID.ArcCsc:
            complement = reciprocal ? S.ArcCos : null;
            break;
          case ID.ArcCosDegrees:
            complement = reciprocal ? null : S.ArcSinDegrees;
            break;
          case ID.ArcSinDegrees:
            complement = reciprocal ? null : S.ArcCosDegrees;
            break;
          case ID.ArcSecDegrees:
            complement = reciprocal ? S.ArcSinDegrees : null;
            break;
          case ID.ArcCscDegrees:
            complement = reciprocal ? S.ArcCosDegrees : null;
            break;
          default:
            break;
        }
        if (complement == null || !radicand.isPlus() || radicand.argSize() != 2
            || !radicand.first().isOne()) {
          return F.NIL;
        }
        // 1-u^2
        IExpr square = radicand.second();
        if (!square.isTimes() || square.argSize() != 2 || !square.first().isMinusOne()
            || !square.second().isPower() || !square.second().exponent().equals(F.C2)) {
          return F.NIL;
        }
        IExpr u = square.second().base();
        if (AbstractAssumptions.assumeNonNegative(u)
            && AbstractAssumptions.assumeLessEqual(u, F.C1)) {
          return F.unaryAST1(complement, u);
        }
        return F.NIL;
      });
    }

    /**
     * Write the radicands <code>a + a*Cos(u)</code> and <code>a - a*Cos(u)</code> of even roots as
     * <code>2*a*Cos(u/2)^2</code> and <code>2*a*Sin(u/2)^2</code>, and likewise
     * <code>a*Cosh(u) + a</code> and <code>a*Cosh(u) - a</code> as <code>2*a*Cosh(u/2)^2</code> and
     * <code>2*a*Sinh(u/2)^2</code>.
     *
     * @return {@link F#NIL} if there is no such radicand
     */
    private static @AllowNIL IExpr halfAngleRadicands(IExpr expr, EvalEngine engine) {
      return expr.replaceAll(x -> {
        if (x.isPower() && x.exponent().isFraction()
            && ((IFraction) x.exponent()).denominator().isEven() && x.base().isPlus()) {
          IExpr square = SimplifyUtil.halfAngleSquare((IAST) x.base(), engine);
          if (square.isPresent()) {
            return F.Power(square, x.exponent());
          }
        }
        return F.NIL;
      });
    }

    /**
     * Write <code>I*c*Sqrt(u)</code> as <code>c*Sqrt(-u)</code> for a <code>u</code> which is
     * nonnegative with the assumptions.
     *
     * @return the unevaluated product or {@link F#NIL}
     */
    private static @AllowNIL IExpr imaginaryRootAsNegativeRadicand(IExpr expr) {
      if (!expr.isTimes() || !expr.first().isComplex() || !expr.first().re().isZero()) {
        return F.NIL;
      }
      IAST times = (IAST) expr;
      int root = times.indexOf(x -> x.isSqrt() && x.base().isPlus()
          && (x.base().isNonNegativeResult()
              || AbstractAssumptions.assumeNonNegative(x.base())));
      if (root <= 0) {
        return F.NIL;
      }
      return times.setAtCopy(1, times.arg1().im()).setAtCopy(root,
          F.Sqrt(F.Expand(F.Negate(times.get(root).base()))));
    }

    /**
     * A variable-free expression is a number waiting to be recognized, and the rewrites that
     * recognize it — <code>FunctionExpand</code>, <code>TrigToExp</code>, <code>ExpToTrig</code>,
     * &hellip; — are the ones only <code>FullSimplify</code> runs. Plain <code>Simplify</code>
     * already got at them, but by accident and at a ruinous price: it offers <code>Apart</code> as
     * a rewrite candidate, and <code>Apart</code> of a variable-free product used to start a whole
     * nested <code>FullSimplify</code> — once per node and per fixpoint pass. Doing it here instead
     * is the same reach for a fraction of the work:
     * <code>Simplify(2*Cos(Pi/180*(60+3*Tan(Pi/180*(45-2*Sin(Pi/60))))))</code> went from 391ms to
     * 213ms.
     *
     * @param expr the expression to be simplified
     * @return <code>true</code> if <code>expr</code> is a variable-free number small enough to be
     *         worth the extra rewrites
     */
    private static boolean isVariableFreeNumber(IExpr expr) {
      return expr.leafCount() < Config.MAX_SIMPLIFY_APART_LEAFCOUNT && expr.isNumericFunction();
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          F.list(F.Rule(S.Assumptions, S.$Assumptions), //
              F.Rule(S.ComplexityFunction, S.Automatic), //
              F.Rule(S.ExcludedForms, F.CEmptyList)));
    }

    public boolean isFullSimplifyMode() {
      return false;
    }

    /**
     * Normalize the direction of a <code>DirectedInfinity[dir]</code> expression by rewriting it as
     * <code>DirectedInfinity[Sign[Factor[dir]]]</code>. <code>Factor</code> turns a symbolic
     * <code>Plus</code> direction into a product over which <code>Sign</code> distributes, e.g.
     * <code>DirectedInfinity((-I*3/2*y)/E + I*3/2*E*y)</code> becomes
     * <code>DirectedInfinity(I*Sign(y))</code>.
     *
     * @param directedInfinity a <code>DirectedInfinity[dir]</code> AST (must satisfy
     *        {@code isAST1()})
     * @param complexityFunction the &ldquo;weight&rdquo; function used to gate the rewrite
     * @param minCounter the complexity of the original expression
     * @param engine the evaluation engine
     * @return the simpler normalized <code>DirectedInfinity</code> or {@link F#NIL}
     */
    private static @AllowNIL IExpr normalizeDirectedInfinity(IAST directedInfinity,
        Function<IExpr, Long> complexityFunction, long minCounter, EvalEngine engine) {
      IExpr dir = directedInfinity.arg1();
      try {
        IExpr normalizedDir = engine.evaluate(F.Sign(F.Factor(dir)));
        if (normalizedDir.isPresent() && !normalizedDir.isAST(S.Sign)) {
          IExpr candidate = engine.evaluate(F.DirectedInfinity(normalizedDir));
          if (candidate.isDirectedInfinity() && complexityFunction.apply(candidate) < minCounter) {
            return candidate;
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return F.NIL;
    }

  }

  /**
   *
   *
   * <pre>
   * FullSimplify(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * works like <code>Simplify</code> but additionally tries some <code>FunctionExpand</code> rule
   * transformations to simplify <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * FullSimplify(expr, option1, option2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * full simplifies <code>expr</code> with some additional options set
   *
   * </blockquote>
   *
   * <ul>
   * <li>Assumptions - use assumptions to simplify the expression
   * <li>ComplexFunction - use this function to determine the &ldquo;weight&rdquo; of an expression.
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FullSimplify(Cos(n*ArcCos(x)) == ChebyshevT(n, x))
   * True
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="Simplify.md">Simplify</a>
   */
  private static class FullSimplify extends Simplify {

    @Override
    public boolean isFullSimplifyMode() {
      return true;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private SimplifyFunctions() {}
}
