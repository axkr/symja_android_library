package org.matheclipse.core.builtin;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.IntPredicate;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;

/**
 * <code>SumConvergence(f, n)</code> - the condition for the parameters of <code>f</code> under
 * which <code>Sum(f, {n, n0, Infinity})</code> converges: <code>True</code>, <code>False</code>, or
 * for example <code>Re(p)&gt;1</code> for <code>1/n^p</code>. The call stays unevaluated if the
 * convergence isn't decided.
 *
 * <p>
 * <code>SumConvergence(f, {n, n0, Infinity})</code> - the condition for the sum which begins with
 * the integer <code>n0</code>: none of its terms may have a pole.
 *
 * <p>
 * <code>SumConvergence(f, {n1, n2, ...})</code> - the condition for the multiple sum.
 *
 * <p>
 * The options are <code>Assumptions</code>, <code>Direction -&gt; -1</code> for the sum to
 * <code>-Infinity</code>, and <code>Method</code> with one of the names <code>"RatioTest"</code>,
 * <code>"RootTest"</code>, <code>"RaabeTest"</code> and <code>"IntegralTest"</code>.
 *
 * <p>
 * {@link SeriesTermGrowth} decides the terms whose growth is known. For other ones the terms must
 * tend to <code>0</code>, and the ratio test or the comparison with <code>1/n</code> decides.
 */
final class SumConvergence extends AbstractFunctionOptionEvaluator {

  /**
   * Whether <code>f</code> is a sum of products and integer powers of <code>n</code>, numbers and
   * circular functions of <code>a*n+b</code> with rational numbers <code>a != 0</code> and
   * <code>b</code>.
   */
  private static boolean isTrigOfRationalMultiples(IExpr f, IExpr n) {
    if (f.isRational() || f.equals(n)) {
      return true;
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(x -> isTrigOfRationalMultiples(x, n));
    }
    if (f.isPower()) {
      return f.exponent().isInteger() && isTrigOfRationalMultiples(f.base(), n);
    }
    if (!f.isAST1() || !f.isTrigFunction()) {
      return false;
    }
    final IExpr[] linear = f.first().linear(n);
    return linear != null && linear[0].isRational() && linear[1].isRational()
        && !linear[1].isZero();
  }

  /**
   * Whether the terms stay away from 0 for infinitely many <code>n</code> if their limit over the
   * reals doesn't exist. This is unknown for <code>Csc(n)/n^20</code>: the limit over the reals
   * fails at the poles between the integers, and the size of the terms depends on how close the
   * integers come to them.
   */
  private static boolean isBoundedAwayFromPoles(IExpr f, IExpr n) {
    final boolean poles = !f.isFree(
        x -> x.isFunctionID(ID.Tan, ID.Cot, ID.Sec, ID.Csc)
            || x.isPower() && x.exponent().isNegative() && !x.base().isFree(
                y -> y.isAST1() && y.isTrigFunction(), true),
        true);
    return !poles || f.isFree(x -> x.isPower() && x.exponent().isNegative()
        && !F.subst(x.base(), y -> y.isAST1() && y.isTrigFunction() ? F.C1 : F.NIL).isFree(n),
        true);
  }

  /** The time for the limit of the term and for the limit of the ratio of two terms. */
  private static final long LIMIT_MILLIS = 3000L;

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    if (argSize != 2) {
      return F.NIL;
    }
    if (ast.arg1().isList()) {
      return ast.arg1().mapThread(originalAST, 1);
    }
    final IExpr direction = options[1];
    if (!direction.isOne() && !direction.isMinusOne()) {
      return F.NIL;
    }
    final SeriesTermGrowth.Test test = SeriesTermGrowth.Test.of(options[2]);
    if (test == null && !options[2].isAutomatic()) {
      return F.NIL;
    }
    final IAST range = ast.arg2().makeList();
    if (range.isList3() && range.arg1().isVariable() && range.arg2().isNegativeInfinity()
        && range.arg3().isInteger()) {
      // {n, -Infinity, n1} with the terms of the negative index
      final IExpr n = range.arg1();
      return engine.evaluate(originalAST.setAtCopy(1, F.subst(ast.arg1(), n, F.Negate(n)))
          .setAtCopy(2, F.list(n, ((IInteger) range.arg3()).negate(), F.CInfinity)));
    }
    // {n, n0, Infinity}
    final boolean isRange = range.isList3() && range.arg1().isVariable()
        && range.arg2().isInteger() && range.arg3().isInfinity();
    if (isRange && !direction.isOne()) {
      return F.NIL;
    }
    final boolean isBilateral = range.isList3() && range.arg1().isVariable()
        && range.arg2().isNegativeInfinity() && range.arg3().isInfinity();
    if (isBilateral && (!direction.isOne() || test != null)) {
      return F.NIL;
    }
    final IAST variables = isRange || isBilateral ? F.list(range.arg1()) : range;
    if (!isRange && !isBilateral) {
      if (!ast.arg2().isList() && !ast.arg2().isVariable()) {
        // `1` is not a valid variable.
        return Errors.printMessage(S.SumConvergence, "ivar", F.list(ast.arg2()), engine);
      }
      if (variables.isEmpty() || !variables.forAll(x -> x.isVariable())) {
        return F.NIL;
      }
    }
    if (variables.argSize() > 1 && test != null) {
      return F.NIL;
    }
    final IExpr f = direction.isOne() ? ast.arg1()
        : engine.evaluate(F.subst(ast.arg1(), x -> variables.contains(x) ? F.Negate(x) : F.NIL));
    final IExpr assumptions = OptionArgs.determineAssumptions(options[0]);
    return OptionArgs.withOptionAsGlobal(options[0],
        () -> IAssumptions.with(assumptions, engine, () -> {
          IExpr condition = variables.argSize() == 1
              ? convergence(f, (ISymbol) variables.arg1(), test, engine)
              : multipleSum(f, variables, engine);
          if (isBilateral && condition.isPresent() && !condition.isFalse()) {
            // the terms with a negative index are a series of their own
            final ISymbol n = (ISymbol) range.arg1();
            final IExpr negative =
                convergence(engine.evaluate(F.subst(f, n, F.Negate(n))), n, null, engine);
            if (!negative.equals(condition)) {
              condition =
                  negative.isNIL() ? negative : engine.evaluate(F.And(condition, negative));
            }
          }
          if ((isRange || isBilateral) && condition.isPresent() && !condition.isFalse()) {
            final IExpr isFinite = hasFiniteTerms(f, (ISymbol) range.arg1(),
                isRange ? (IInteger) range.arg2() : null, engine);
            condition = isFinite.isNIL() ? isFinite : engine.evaluate(F.And(condition, isFinite));
          }
          return underAssumptions(condition, assumptions, engine);
        }));
  }

  /**
   * The condition under which no term <code>f</code> with <code>n&gt;=start</code> has a pole:
   * <code>-a∉Integers||a&gt;-1</code> for <code>1/(n+a)</code> and <code>n&gt;=1</code>.
   *
   * @param start <code>null</code> for all integers
   * @return {@link F#NIL} if the poles of <code>f</code> aren't known
   */
  private static @AllowNIL IExpr hasFiniteTerms(IExpr f, ISymbol n, IInteger start,
      EvalEngine engine) {
    final Set<IExpr> divisors = new LinkedHashSet<IExpr>();
    if (!collectDivisors(f, n, start, divisors, engine)) {
      return F.NIL;
    }
    final IASTAppendable conditions = F.ast(S.And, divisors.size());
    for (IExpr divisor : factorized(divisors, n, engine)) {
      final IExpr[] line = divisor.linear(n);
      if (line != null && line[1].isRational() && !line[0].isNumericFunction(true)) {
        final IExpr root = engine.evaluate(F.Expand(F.Divide(line[0], F.Negate(line[1]))));
        final IExpr isNoIndex = F.NotElement(root, S.Integers);
        conditions.append(start == null ? isNoIndex : F.Or(isNoIndex, F.Less(root, start)));
        continue;
      }
      if (line == null && !divisor.isFree(x -> x.isVariable() && !x.equals(n), false)
          && engine.evalQuiet(F.Refine(F.Greater(divisor, F.C0),
              F.And(S.$Assumptions, F.Element(n, S.Integers)))).isTrue()) {
        // (n-a)^2+1 for a real a
        continue;
      }
      if (!divisor.isPolynomial(F.list(n))
          || !((IAST) engine.evaluate(F.CoefficientList(divisor, n))).forAll(IExpr::isRational)) {
        return F.NIL;
      }
      final IExpr roots = TimeLimits
          .evaluateOrNil(F.Solve(F.Equal(divisor, F.C0), n, S.Integers), LIMIT_MILLIS);
      if (!roots.isList() || !((IAST) roots).forAll(x -> x.isListOfRules() && x.argSize() == 1)) {
        return F.NIL;
      }
      for (IExpr solution : (IAST) roots) {
        final IExpr root = solution.first().second();
        if (!root.isInteger()) {
          return F.NIL;
        }
        if (start == null || ((IInteger) root).compareTo(start) >= 0) {
          final IExpr value = engine.evalQuiet(F.subst(f, n, root));
          return value.isSpecialsFree() ? F.NIL : S.False;
        }
      }
    }
    return engine.evaluate(conditions);
  }

  /** The divisors with the factors of the polynomials which have a parameter: n^2-a^2. */
  private static Set<IExpr> factorized(Set<IExpr> divisors, ISymbol n, EvalEngine engine) {
    final Set<IExpr> result = new LinkedHashSet<IExpr>();
    for (IExpr divisor : divisors) {
      if (divisor.isPolynomial(F.list(n)) && divisor.linear(n) == null
          && !divisor.isFree(x -> x.isVariable() && !x.equals(n), false)) {
        final IExpr product = TimeLimits.evaluateOrNil(F.Factor(divisor), LIMIT_MILLIS);
        if (product.isTimes() || product.isPower()) {
          for (IExpr factor : product.isTimes() ? (IAST) product : F.Times(product)) {
            final IExpr base = factor.isPower() ? factor.base() : factor;
            if (!base.isFree(n)) {
              result.add(base);
            }
          }
          continue;
        }
      }
      result.add(divisor);
    }
    return result;
  }

  /**
   * Collect the functions of <code>n</code> whose zeros may be poles of <code>f</code>.
   *
   * @return <code>false</code> if <code>f</code> has a function whose poles aren't known
   */
  private static boolean collectDivisors(IExpr f, ISymbol n, IInteger start, Set<IExpr> divisors,
      EvalEngine engine) {
    if (f.isFree(n) || f.equals(n)) {
      return true;
    }
    if (f.isPower()) {
      final IExpr base = f.base();
      final IExpr exponent = f.exponent();
      if (exponent.isInteger() && exponent.isNegative() && base.isAST1()
          && base.isFunctionID(ID.Factorial, ID.Gamma)) {
        // 1/Gamma(x) is 0 at the poles of Gamma(x)
        return collectDivisors(base.first(), n, start, divisors, engine);
      }
      if (!collectDivisors(base, n, start, divisors, engine)
          || !collectDivisors(exponent, n, start, divisors, engine)) {
        return false;
      }
      if (base.isFree(n)) {
        return !base.isZero();
      }
      if (exponent.isFree(n) && exponent.isNonNegativeResult()) {
        return true;
      }
      if (base.isAST1() && base.isFunctionID(ID.Factorial, ID.Gamma, ID.Cosh)) {
        // these have no zeros
        return true;
      }
      // Log(p) is 0 where p is 1
      divisors.add(base.isLog() ? engine.evaluate(F.Expand(F.Subtract(base.first(), F.C1))) : base);
      return true;
    }
    if (f.isLog()) {
      divisors.add(f.first());
      return collectDivisors(f.first(), n, start, divisors, engine);
    }
    if (f.isFunctionID(ID.Factorial, ID.Gamma) && f.isAST1()) {
      final IExpr[] line = f.first().linear(n);
      return start != null && line != null && line[0].isRational() && line[1].isPositive()
          && engine.evalTrue(F.Greater(F.subst(f.first(), n, start),
              f.isFunctionID(ID.Gamma) ? F.C0 : F.CN1));
    }
    if (f.isPlus() || f.isTimes() || f.isAST1() && f.isFunctionID(ID.Sin, ID.Cos, ID.Sinh, ID.Cosh,
        ID.Tanh, ID.ArcTan, ID.Abs, ID.Erf)) {
      return ((IAST) f).forAll(x -> collectDivisors(x, n, start, divisors, engine));
    }
    return false;
  }

  /** The time to solve the condition for a real parameter. */
  private static final long REDUCE_MILLIS = 1000L;

  /** The condition simplified under the assumptions for its parameters. */
  private static @AllowNIL IExpr underAssumptions(IExpr condition, IExpr assumptions,
      EvalEngine engine) {
    if (condition.isNIL() || condition.isTrue() || condition.isFalse() || !assumptions.isAST()) {
      return condition;
    }
    final IExpr refined = engine.evaluate(F.Refine(condition, assumptions));
    final IAST parameters = new VariablesSet(refined).getVarList();
    if (parameters.argSize() != 1 || refined.isFree(x -> x.isAbs() || x.isAnd() || x.isOr(), true)
        || !engine.evalTrue(F.Element(parameters.arg1(), S.Reals))) {
      return refined;
    }
    // Abs(x)<=3&&x!=3 for a real x
    final IExpr reduced = TimeLimits
        .evaluateOrNil(F.Reduce(F.And(refined, assumptions), parameters, S.Reals), REDUCE_MILLIS);
    return reduced.isPresent() && reduced.isFreeAST(S.Reduce)
        && reduced.isFree(x -> x.isAST1() && x.first().equals(parameters.arg1()), false)
        ? engine.evaluate(F.Refine(reduced, assumptions))
        : refined;
  }

  private static @AllowNIL IExpr convergence(IExpr term, ISymbol n, SeriesTermGrowth.Test test,
      EvalEngine engine) {
    final IExpr f = withoutSteps(term, n, engine).orElse(term);
    if (test != null) {
      final IExpr tested = SeriesTermGrowth.convergence(f, n, test, engine);
      return tested.isNIL() && test == SeriesTermGrowth.Test.INTEGRAL
          ? logarithmicTest(f, n, engine)
          : tested;
    }
    if (f.isZero()) {
      return S.True;
    }
    IExpr decided = SeriesTermGrowth.convergence(f, n, engine);
    if (decided.isPresent()) {
      return decided;
    }
    decided = logarithmicTest(f, n, engine);
    if (decided.isPresent()) {
      return decided;
    }
    if (f.has(IExpr::isTrigFunction, true)) {
      final IExpr atIntegers =
          TimeLimits.evaluateOrNil(F.Refine(f, F.Element(n, S.Integers)), LIMIT_MILLIS);
      if (atIntegers.isNumber()) {
        // Sin(n*Pi) is 0 and Cos(2*n*Pi) is 1 at every integer
        return F.booleSymbol(atIntegers.isZero());
      }
    }
    IExpr rule = F.Rule(n, F.CInfinity);
    IExpr termLimit =
        TimeLimits.callOrNil(engine, () -> AsymptoticComparisonFunctions.limit(f, rule, F.NIL, engine), LIMIT_MILLIS);
    if (termLimit.isPresent() && AsymptoticComparisonFunctions.isDetermined(termLimit) && !termLimit.isZero()) {
      return S.False;
    }
    if (termLimit.isIndeterminate() && isTrigOfRationalMultiples(f, n)
        && isBoundedAwayFromPoles(f, n)) {
      final IExpr reduced = TimeLimits.evaluateOrNil(F.TrigReduce(f), LIMIT_MILLIS);
      if (reduced.isPresent()) {
        final IExpr reducedLimit = reduced.equals(f) ? termLimit
            : TimeLimits.callOrNil(engine, () -> AsymptoticComparisonFunctions.limit(reduced, rule, F.NIL, engine),
                LIMIT_MILLIS);
        if (reducedLimit.isIndeterminate()) {
          // the angles are dense in the circle, the terms at the integers don't tend to 0 either
          return S.False;
        }
        if (reducedLimit.isPresent()) {
          // the oscillating parts cancel, like in Sin(n)*Cos(n)-Sin(2*n)/2+1/n^2
          final IExpr converges = engine.evaluate(F.binaryAST2(S.SumConvergence, reduced, n));
          if (converges.isTrue() || converges.isFalse()) {
            return converges;
          }
        }
      }
    }
    IExpr quotient = F.Times(F.subst(f, n, F.Plus(n, F.C1)), F.Power(f, F.CN1));
    IExpr ratio = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(
            F.Limit(F.Abs(F.Simplify(F.FunctionExpand(quotient))), rule)),
        LIMIT_MILLIS);
    if (ratio.isReal()) {
      double r = ratio.evalf();
      if (r < 1.0) {
        return S.True;
      }
      if (r > 1.0) {
        return S.False;
      }
    } else if (ratio.isInfinity()) {
      return S.False;
    }
    // n*f tends to a number other than 0 or to an infinity: the terms have the same sign from
    // some n on and aren't smaller than c/n
    IExpr multiple = TimeLimits.callOrNil(engine,
        () -> AsymptoticComparisonFunctions.limit(F.Times(n, f), rule, F.NIL, engine), LIMIT_MILLIS);
    if (multiple.isInfinity() || multiple.isNegativeInfinity() || multiple.isPresent()
        && multiple.isNumericFunction() && multiple.isSpecialsFree()
        && engine.evalQuiet(F.PossibleZeroQ(multiple)).isFalse()) {
      return S.False;
    }
    return F.NIL;
  }


  /** The most logarithms <code>Log(Log(...))</code> in {@link #logarithmicTest}. */
  private static final int MAX_LOGARITHMS = 5;

  /**
   * Compare the logarithm of a positive term with the ones of
   * <code>1/n, 1/(n*Log(n)), 1/(n*Log(n)*Log(Log(n))),...</code>: the series converges, if the
   * limit of <code>Log(f)/Log(n)</code> is smaller than <code>-1</code>, and it diverges, if it is
   * greater. If it is <code>-1</code>, <code>Log(n*f)/Log(Log(n))</code> decides, and so on.
   *
   * @return {@link F#NIL} if <code>f</code> has a parameter or isn't known to be positive
   */
  private static @AllowNIL IExpr logarithmicTest(IExpr f, ISymbol n, EvalEngine engine) {
    if (!f.isFree(x -> x.isVariable() && !x.equals(n), false)) {
      return F.NIL;
    }
    IExpr logarithm = logarithm(f, n, engine);
    if (logarithm.isNIL()) {
      return F.NIL;
    }
    IExpr scale = n;
    for (int i = 0; i < MAX_LOGARITHMS; i++) {
      scale = F.Log(scale);
      final IExpr limit = limitAtInfinity(F.Divide(logarithm, scale), n, engine);
      if (limit.isNegativeInfinity()) {
        return S.True;
      }
      if (limit.isInfinity()) {
        return S.False;
      }
      if (!limit.isNumericFunction(true) || !limit.isRealResult()) {
        return F.NIL;
      }
      final IExpr difference = engine.evaluate(F.Plus(limit, F.C1));
      if (!difference.isZero()) {
        return difference.isNegativeResult() ? S.True
            : difference.isPositiveResult() ? S.False : F.NIL;
      }
      logarithm = engine.evaluate(F.Expand(F.Plus(logarithm, scale)));
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr limitAtInfinity(IExpr f, ISymbol n, EvalEngine engine) {
    return TimeLimits.callOrNil(engine, () -> AsymptoticComparisonFunctions
        .limit(engine.evaluate(F.Expand(f)), F.Rule(n, F.CInfinity), F.NIL, engine), LIMIT_MILLIS);
  }

  /**
   * The logarithm of <code>f</code> up to a bounded summand.
   *
   * @return {@link F#NIL} if <code>f</code> isn't known to be positive for large <code>n</code>
   */
  private static @AllowNIL IExpr logarithm(IExpr f, ISymbol n, EvalEngine engine) {
    if (f.isFree(n)) {
      return f.isPositiveResult() ? F.C0 : F.NIL;
    }
    if (f.equals(n)) {
      return F.Log(n);
    }
    if (f.isTimes()) {
      final IASTAppendable sum = F.PlusAlloc(f.argSize());
      for (IExpr factor : (IAST) f) {
        final IExpr x = logarithm(factor, n, engine);
        if (x.isNIL()) {
          return F.NIL;
        }
        sum.append(x);
      }
      return sum;
    }
    if (f.isPower()) {
      final IExpr exponent = f.exponent();
      if (!isExpLogFunction(exponent, n)) {
        return F.NIL;
      }
      if (f.base().isFree(n) || !exponent.isFree(n)) {
        // the constant factors of the base count here
        return hasPositiveValues(f.base(), n, engine) ? F.Times(exponent, F.Log(f.base())) : F.NIL;
      }
      final IExpr x = logarithm(f.base(), n, engine);
      return x.isNIL() ? x : F.Times(exponent, x);
    }
    if (f.isAST(S.Floor, 2) || f.isAST(S.Ceiling, 2) || f.isAST(S.Round, 2)) {
      return isExpLogFunction(f.first(), n)
          && limitAtInfinity(f.first(), n, engine).isInfinity() ? F.Log(f.first()) : F.NIL;
    }
    return hasPositiveValues(f, n, engine) ? F.Log(f) : F.NIL;
  }

  /** Is <code>f</code> positive for all large <code>n</code>? */
  private static boolean hasPositiveValues(IExpr f, ISymbol n, EvalEngine engine) {
    if (f.isFree(n)) {
      return f.isPositiveResult();
    }
    if (f.equals(n)) {
      return true;
    }
    if (f.isTimes()) {
      return ((IAST) f).forAll(x -> hasPositiveValues(x, n, engine));
    }
    if (f.isPower()) {
      return hasPositiveValues(f.base(), n, engine) && isExpLogFunction(f.exponent(), n);
    }
    if (f.isSin() || f.isCos()) {
      return isExpLogFunction(f.first(), n) && limitAtInfinity(f.first(), n, engine).isZero()
          && (f.isCos() || hasPositiveValues(f.first(), n, engine));
    }
    if (!isExpLogFunction(f, n)) {
      return false;
    }
    final IExpr limit = limitAtInfinity(f, n, engine);
    return limit.isInfinity() || limit.isNumericFunction(true) && limit.isPositiveResult();
  }

  /**
   * Is <code>f</code> a real function made of <code>n</code>, real numbers, sums, products, powers
   * and logarithms? It has one sign for all large <code>n</code>.
   */
  private static boolean isExpLogFunction(IExpr f, ISymbol n) {
    if (f.isFree(n)) {
      return f.isNumericFunction(true) && f.isRealResult();
    }
    if (f.equals(n)) {
      return true;
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(x -> isExpLogFunction(x, n));
    }
    if (f.isPower()) {
      return isExpLogFunction(f.exponent(), n)
          && (f.base().isPositiveResult() || f.base().equals(n) || isIteratedLogarithm(f.base(), n)
              || f.exponent().isInteger() && isExpLogFunction(f.base(), n));
    }
    return isIteratedLogarithm(f, n);
  }

  private static boolean isIteratedLogarithm(IExpr f, ISymbol n) {
    return f.isLog() && (f.first().equals(n) || isIteratedLogarithm(f.first(), n));
  }

  /**
   * The condition for a sum over several variables: the conjunction of the conditions for the
   * factors, if each of them depends on one variable only, or the one for a power of a polynomial.
   */
  private static @AllowNIL IExpr multipleSum(IExpr term, IAST variables, EvalEngine engine) {
    // x^(n+m) is x^n*x^m
    final IExpr f = F.subst(term, x -> x.isPower() && x.exponent().isPlus()
        && variables.forAll(y -> x.base().isFree(y)) ? splitPower(x) : F.NIL);
    final IASTAppendable[] factors = new IASTAppendable[variables.size()];
    for (int i = 0; i < factors.length; i++) {
      factors[i] = F.TimesAlloc(4);
    }
    for (IExpr factor : f.isTimes() ? (IAST) f : F.Times(f)) {
      int index = 0;
      for (int i = 1; i < variables.size(); i++) {
        if (!factor.isFree(variables.get(i))) {
          if (index > 0) {
            return coupledSum(f, variables, engine);
          }
          index = i;
        }
      }
      factors[index].append(factor);
    }
    final IASTAppendable conditions = F.ast(S.And, variables.argSize());
    for (int i = 1; i < variables.size(); i++) {
      // the constant factor belongs to each of them: 0*n*m converges
      final IExpr part = F.Times(factors[0].oneIdentity1(), factors[i].oneIdentity1());
      final IExpr condition =
          convergence(engine.evaluate(part), (ISymbol) variables.get(i), null, engine);
      if (condition.isNIL()) {
        return F.NIL;
      }
      if (!conditions.contains(condition)) {
        conditions.append(condition);
      }
    }
    return engine.evaluate(conditions);
  }

  /** <code>b^x*b^y</code> for <code>b^(x+y)</code>. */
  private static IExpr splitPower(IExpr power) {
    final IAST sum = (IAST) power.exponent();
    // not evaluated: the powers of the same base would be joined
    return sum.map(S.Times, x -> F.Power(power.base(), x));
  }

  /**
   * The condition for <code>c/q^s</code> with a sum <code>q</code> of positive multiples of
   * products of powers of all variables, which contains <code>x1^a1+x2^a2+...</code>: compared with
   * the integral, the series converges for <code>Re(s)&gt;1/a1+1/a2+...</code>, if no other product
   * grows faster than that sum does.
   */
  private static @AllowNIL IExpr coupledSum(IExpr f, IAST variables, EvalEngine engine) {
    IExpr power = F.NIL;
    for (IExpr factor : f.isTimes() ? (IAST) f : F.Times(f)) {
      if (variables.exists(x -> !factor.isFree(x))) {
        if (power.isPresent()) {
          return F.NIL;
        }
        power = factor;
      } else if (!factor.isNumericFunction(true)) {
        return F.NIL;
      }
    }
    final IExpr exponent = power.isPower() ? power.exponent() : F.NIL;
    if (exponent.isNIL() || variables.exists(x -> !exponent.isFree(x))) {
      return F.NIL;
    }
    final IExpr q = engine.evaluate(F.Expand(power.base()));
    if (!q.isPlus()) {
      return F.NIL;
    }
    final IExpr[] degrees = new IExpr[variables.size()];
    for (int pass = 0; pass < 2; pass++) {
      for (IExpr term : (IAST) q) {
        IExpr coefficient = term;
        IExpr weight = F.C0;
        int count = 0;
        int last = 0;
        IExpr lastDegree = F.C0;
        for (int i = 1; i < variables.size(); i++) {
          final IExpr x = variables.get(i);
          final IExpr degree = engine.evaluate(F.Divide(F.Times(x, F.D(term, x)), term));
          if (degree.isZero()) {
            continue;
          }
          if (variables.exists(y -> !degree.isFree(y)) || !degree.isPositiveResult()) {
            return F.NIL;
          }
          coefficient = engine.evaluate(F.Divide(coefficient, F.Power(x, degree)));
          count++;
          last = i;
          lastDegree = degree;
          if (pass == 1) {
            weight = F.Plus(weight, F.Divide(degree, degrees[i]));
          }
        }
        if (!coefficient.isPositive()) {
          return F.NIL;
        }
        if (pass == 1) {
          if (count > 1 && !engine.evalTrue(F.LessEqual(weight, F.C1))) {
            return F.NIL;
          }
        } else if (count == 1) {
          if (degrees[last] != null && !lastDegree.isReal()) {
            return F.NIL;
          }
          if (degrees[last] == null || engine.evalTrue(F.Greater(lastDegree, degrees[last]))) {
            degrees[last] = lastDegree;
          }
        }
      }
      for (int i = 1; i < degrees.length; i++) {
        if (degrees[i] == null) {
          return F.NIL;
        }
      }
    }
    IExpr dimension = F.C0;
    for (int i = 1; i < degrees.length; i++) {
      dimension = F.Plus(dimension, F.Power(degrees[i], F.CN1));
    }
    return engine.evaluate(F.Greater(F.Re(F.Negate(exponent)), dimension));
  }

  /**
   * The term with the values which its step functions have for large <code>n</code>:
   * <code>Boole(n&lt;5)</code> is <code>0</code>.
   *
   * @return {@link F#NIL} if such a value isn't known
   */
  private static @AllowNIL IExpr withoutSteps(IExpr f, ISymbol n, EvalEngine engine) {
    if (f.isFree(x -> isStep(x, n), false)) {
      return f;
    }
    final boolean[] isUnknown = new boolean[1];
    final IExpr result = F.subst(f, x -> {
      if (!isStep(x, n)) {
        return F.NIL;
      }
      final IExpr value = valueForLarge((IAST) x, n, engine);
      isUnknown[0] |= value.isNIL();
      return value;
    });
    return isUnknown[0] ? F.NIL : withoutSteps(engine.evaluate(result), n, engine);
  }

  private static boolean isStep(IExpr x, ISymbol n) {
    if (x.isAbs()) {
      return !x.isFree(n) && x.first().isPolynomial(F.list(n));
    }
    return x.isAST() && !x.isFree(n) && x.head().isBuiltInSymbol()
        && x.isFunctionID(ID.Boole, ID.UnitStep, ID.HeavisideTheta, ID.Piecewise, ID.Max, ID.Min,
            ID.Sign, ID.KroneckerDelta, ID.DiscreteDelta);
  }

  private static @AllowNIL IExpr valueForLarge(IAST step, ISymbol n, EvalEngine engine) {
    switch (((IBuiltInSymbol) step.head()).ordinal()) {
      case ID.Boole:
        return step.isAST1() ? booleForLarge(step.arg1(), n, engine) : F.NIL;
      case ID.UnitStep:
      case ID.HeavisideTheta:
        boolean isUnknown = false;
        for (IExpr x : step) {
          final int sign = signForLarge(x, n, engine);
          if (sign == UNKNOWN || sign == 0 && step.isFunctionID(ID.HeavisideTheta)) {
            isUnknown = true;
          } else if (sign < 0) {
            return F.C0;
          }
        }
        return isUnknown ? F.NIL : F.C1;
      case ID.Abs: {
        final int sign = signForLarge(step.arg1(), n, engine);
        return sign == UNKNOWN ? F.NIL : F.Times(F.ZZ(sign), step.arg1());
      }
      case ID.Sign: {
        final int sign = step.isAST1() ? signForLarge(step.arg1(), n, engine) : UNKNOWN;
        return sign == UNKNOWN ? F.NIL : F.ZZ(sign);
      }
      case ID.KroneckerDelta:
      case ID.DiscreteDelta: {
        // KroneckerDelta(x) is KroneckerDelta(x,0)
        final IExpr first =
            step.isFunctionID(ID.KroneckerDelta) && step.argSize() > 1 ? step.arg1() : F.C0;
        for (IExpr x : step) {
          final int sign = signForLarge(F.Subtract(x, first), n, engine);
          if (sign == UNKNOWN || sign != 0) {
            return sign == UNKNOWN ? F.NIL : F.C0;
          }
        }
        return F.C1;
      }
      case ID.Max:
      case ID.Min: {
        IExpr extreme = step.arg1();
        for (int i = 2; i < step.size(); i++) {
          final int sign = signForLarge(F.Subtract(step.get(i), extreme), n, engine);
          if (sign == UNKNOWN) {
            return F.NIL;
          }
          if (step.isFunctionID(ID.Max) ? sign > 0 : sign < 0) {
            extreme = step.get(i);
          }
        }
        return extreme;
      }
      default:
        if (!step.arg1().isListOfLists()) {
          return F.NIL;
        }
        for (IExpr row : (IAST) step.arg1()) {
          final IExpr holds = row.isList2() ? booleForLarge(row.second(), n, engine) : F.NIL;
          if (holds.isNIL() || holds.isOne()) {
            return holds.isNIL() ? F.NIL : row.first();
          }
        }
        return step.isAST2() ? step.arg2() : F.C0;
    }
  }

  /** <code>1</code> or <code>0</code> for a condition which holds or not for large <code>n</code>. */
  private static @AllowNIL IExpr booleForLarge(IExpr condition, ISymbol n, EvalEngine engine) {
    if (condition.isTrue() || condition.isFalse()) {
      return condition.isTrue() ? F.C1 : F.C0;
    }
    if (condition.isNot()) {
      final IExpr value = booleForLarge(condition.first(), n, engine);
      return value.isNIL() ? value : F.C1.subtract(value);
    }
    if (condition.isAnd() || condition.isOr()) {
      final IExpr decisive = condition.isAnd() ? F.C0 : F.C1;
      boolean isUnknown = false;
      for (IExpr x : (IAST) condition) {
        final IExpr value = booleForLarge(x, n, engine);
        if (value.equals(decisive)) {
          return decisive;
        }
        isUnknown |= value.isNIL();
      }
      return isUnknown ? F.NIL : F.C1.subtract(decisive);
    }
    if (!condition.isAST() || !condition.head().isBuiltInSymbol()) {
      return F.NIL;
    }
    final IntPredicate holds;
    switch (((IBuiltInSymbol) condition.head()).ordinal()) {
      case ID.Less:
        holds = x -> x < 0;
        break;
      case ID.LessEqual:
        holds = x -> x <= 0;
        break;
      case ID.Greater:
        holds = x -> x > 0;
        break;
      case ID.GreaterEqual:
        holds = x -> x >= 0;
        break;
      case ID.Equal:
        holds = x -> x == 0;
        break;
      case ID.Unequal:
        holds = x -> x != 0;
        break;
      default:
        return F.NIL;
    }
    if (condition.argSize() < 2 || condition.argSize() > 2 && condition.isFunctionID(ID.Unequal)) {
      return F.NIL;
    }
    final IAST relation = (IAST) condition;
    boolean isUnknown = false;
    for (int i = 2; i < relation.size(); i++) {
      final int sign = signForLarge(F.Subtract(relation.get(i - 1), relation.get(i)), n, engine);
      if (sign == UNKNOWN) {
        isUnknown = true;
      } else if (!holds.test(sign)) {
        return F.C0;
      }
    }
    return isUnknown ? F.NIL : F.C1;
  }

  private static final int UNKNOWN = Integer.MIN_VALUE;

  /** The sign which <code>x</code> has for all large <code>n</code>, or {@link #UNKNOWN}. */
  private static int signForLarge(IExpr x, ISymbol n, EvalEngine engine) {
    final IExpr value = engine.evalQuiet(F.Together(x));
    if (value.isZero()) {
      return 0;
    }
    final IExpr coefficient;
    if (value.isFree(n)) {
      coefficient = value;
    } else if (value.isPolynomial(F.list(n))) {
      coefficient = engine.evaluate(F.Coefficient(value, n, F.Exponent(value, n)));
    } else {
      final Lead lead = TimeLimits.call(engine, () -> {
        final ISymbol t = F.Dummy("t");
        final Lead term = LeadTerm
            .leadTerm(engine.evaluate(F.subst(value, n, F.Power(t, F.CN1))), t, engine);
        return term == null || term.coefficientHasLogx() || !term.coefficient().isFree(t) ? null
            : term;
      }, LIMIT_MILLIS, () -> null);
      if (lead == null) {
        return UNKNOWN;
      }
      coefficient = lead.coefficient();
    }
    return coefficient.isPositiveResult() ? 1 : coefficient.isNegativeResult() ? -1 : UNKNOWN;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, new IBuiltInSymbol[] {S.Assumptions, S.Direction, S.Method},
        new IExpr[] {S.$Assumptions, F.C1, S.Automatic});
  }
}
