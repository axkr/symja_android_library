package org.matheclipse.core.integrate;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.integrate.DifferentialTower.Monomial;
import org.matheclipse.core.integrate.DifferentialTower.MonomialType;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Integration over a <b>primitive monomial</b> - the {@code Log} case of the transcendental Risch
 * algorithm.
 *
 * <p>
 * With {@code t = Log(u)} adjoined, {@code D(t) = D(u)/u} lies in the base field, and an integrand
 * that is rational in {@code t} splits by partial fractions in {@code t}. Each simple pole
 * contributes a logarithm of a <em>tower</em> element rather than of a base-field element: since
 *
 * <pre>
 * D(Log(t - a)) = (D(t) - D(a)) / (t - a)
 * </pre>
 *
 * a term {@code c/(t - a)} integrates to {@code lambda*Log(t - a)} exactly when
 * {@code lambda = c/(D(t) - D(a))} is a constant. That is the step no rewriting rule performs, and
 * it is what
 *
 * <pre>
 * Integrate((2 * Log(x) ^ 2 - Log(x) - x ^ 2) / (Log(x) ^ 3 - x ^ 2 * Log(x)), x)
 * </pre>
 *
 * needs: over {@code t = Log(x)} it is {@code 1/t + ((x-1)/(2*x))/(t-x) + ((x+1)/(2*x))/(t+x)},
 * whose last two terms give {@code -Log(x-Log(x))/2 + Log(x+Log(x))/2} by the test above, while
 * {@code 1/t} is left to the engine (which knows {@code Integrate(1/Log(x),x) == LogIntegral(x)}).
 *
 * <p>
 * Numerator terms that are not polynomial in {@code t} (an algebraic element such as
 * {@code Sqrt(x+Log(x))}) are split off first and handed back to <code>Integrate</code> on their
 * own - the point of the split is that the rational-in-{@code t} part then cancels against the
 * denominator instead of being ground over by the rules as one big fraction.
 *
 * <p>
 * Reference: Bronstein, <i>Symbolic Integration I</i>, ch. 5 (the primitive case). This implements
 * the partial-fraction/logarithmic-derivative part of it, not the full structure theorem.
 */
public class PrimitiveTowerIntegration {

  /** Generic points of the numeric diff-back check. */
  private static final double[] SAMPLE_POINTS = {1.3, 2.1, 3.7, 5.2};

  /** Recursion guard: the stage re-enters {@code Integrate} for the individual terms. */
  private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

  private PrimitiveTowerIntegration() {}

  /**
   * Integrate {@code f} over a primitive (logarithmic) monomial.
   *
   * @return the antiderivative or {@link F#NIL}
   */
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_PRIMITIVE_TOWER || !x.isSymbol()) {
      return F.NIL;
    }
    int depth = DEPTH.get();
    if (depth >= 2) {
      return F.NIL;
    }
    DEPTH.set(depth + 1);
    try {
      IExpr result = integrateTower(integrand, x, engine);
      if (result.isPresent()) {
        return result;
      }
      return normalizeDependentLogs(integrand, x, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      DEPTH.set(depth);
    }
  }

  /**
   * The structure-theorem step for rationally <em>dependent</em> logarithms. Two {@code Log}
   * monomials such as {@code Log(x)} and {@code Log(x^2) = 2*Log(x)} are not algebraically
   * independent, so the tower must not treat them as separate transcendentals -
   * {@code 1/(Log(x)+Log(x^2))} is {@code 1/(3*Log(x))}, whose integral is
   * {@code LogIntegral(x)/3}.
   *
   * <p>
   * The relations are exposed by {@code PowerExpand} ({@code Log(u^n) -> n*Log(u)},
   * {@code Log(u*v) -> Log(u)+Log(v)}). They hold up to a term which is constant between the branch
   * cuts only: {@code Log(x^2)-2*Log(x)} is 0 for positive and {@code -2*I*Pi} for negative
   * {@code x}. So every such logarithm is replaced by its expansion plus a parameter {@code k}, and
   * the difference is put back for {@code k} in the antiderivative, which then holds on all sides
   * of the cuts. Fires only when the tower genuinely has several monomials that the expansion
   * collapses to fewer, so it cannot disturb an integrand whose logs are already independent.
   */
  private static @AllowNIL IExpr normalizeDependentLogs(IExpr integrand, IExpr x,
      EvalEngine engine) {
    DifferentialTower tower = DifferentialTower.build(integrand, x, engine);
    if (tower.monomials().size() < 2) {
      return F.NIL;
    }
    // the parameters with the differences Log(u)-expansion they stand for, and Log(u)->expansion
    final IASTAppendable differences = F.ListAlloc();
    final IASTAppendable expansions = F.ListAlloc();
    final IExpr replaced = F.subst(integrand, log -> {
      if (!log.isLog() || log.isFree(x)) {
        return F.NIL;
      }
      final IExpr expansion = dependentPart(engine.evaluate(F.PowerExpand(log)), x);
      if (expansion.equals(log)) {
        return F.NIL;
      }
      final IExpr difference = F.Subtract(log, expansion);
      final int index = differences.indexOf(rule -> rule.second().equals(difference));
      if (index > 0) {
        return F.Plus(expansion, differences.get(index).first());
      }
      final ISymbol k = F.Dummy("k");
      differences.append(F.Rule(k, difference));
      expansions.append(F.Rule(log, expansion));
      return F.Plus(expansion, k);
    });
    if (differences.isEmpty()) {
      return F.NIL;
    }
    final IExpr normalized = engine.evaluate(replaced);
    DifferentialTower normalizedTower = DifferentialTower.build(normalized, x, engine);
    if (normalizedTower.monomials().size() >= tower.monomials().size()) {
      return F.NIL; // the logs were independent - nothing collapsed
    }
    if (differences.argSize() == 1) {
      final IExpr shifted = integrateShifted(integrand, expansions.first().first(),
          expansions.first().second(), differences.first().first(), x, engine);
      if (shifted.isPresent()) {
        final IExpr antiderivative = withDifferences(shifted, differences, engine);
        if (isAntiderivative(antiderivative, integrand, x, engine)) {
          return antiderivative;
        }
      }
    }
    final IExpr result = integrateByEngine(normalized, x, engine);
    if (result.isNIL()) {
      return F.NIL;
    }
    final IAST zeros = differences.map(rule -> F.Rule(rule.first(), F.C0), 1);
    if (!isFinite(engine.evalQuiet(F.subst(result, zeros)))) {
      // an antiderivative like Log(x)/k has no value where the difference k is 0: if that is the
      // whole real line, the integral is the one without the parameter
      if (!differences.forAll(rule -> isZeroOnTheReals(rule.second(), x, engine))) {
        return F.NIL;
      }
      final IExpr collapsed =
          integrateByEngine(engine.evaluate(F.subst(normalized, zeros)), x, engine);
      return AntiderivativeCheck.verifyWithNumericFallback(collapsed, integrand, x, SAMPLE_POINTS,
          engine) ? collapsed : F.NIL;
    }
    final IExpr antiderivative = withDifferences(result, differences, engine);
    return isAntiderivative(antiderivative, integrand, x, engine) ? antiderivative : F.NIL;
  }

  /** The antiderivative with the differences put back for the parameters. */
  private static IExpr withDifferences(IExpr result, IAST differences, EvalEngine engine) {
    final IExpr direct = engine.evaluate(F.subst(result, differences));
    final IExpr expanded = engine.evaluate(F.Expand(direct));
    return expanded.leafCount() < direct.leafCount() ? expanded : direct;
  }

  /** The check by differentiation on the real line and on both sides of the branch cuts. */
  private static boolean isAntiderivative(IExpr antiderivative, IExpr integrand, IExpr x,
      EvalEngine engine) {
    return AntiderivativeCheck.verifyWithNumericFallback(antiderivative, integrand, x,
        SAMPLE_POINTS, engine)
        && !AntiderivativeCheck.contradictedOffTheRealLine(antiderivative, integrand, x, engine);
  }

  /**
   * The integral for a logarithm <code>Log(u)==c*Log(v)+r+k</code> which is under a root or in a
   * denominator, while <code>Log(v)</code> is not, as in <code>Sqrt(Log(x*E^x))*Log(x)</code>.
   * <code>Log(v)+k/c</code> has the same derivative as <code>Log(v)</code>. With it as the
   * logarithm the parameter <code>k</code> occurs in the coefficients of a polynomial only:
   * <code>Sqrt(x+Log(x))*(Log(x)-k)</code> is integrated, and <code>Log(x)</code> in the result
   * stands for <code>Log(x*E^x)-x</code>. The caller has to check the result: it is wrong if the
   * integration made use of <code>E^Log(x)==x</code>, as for <code>Erfi(Sqrt(Log(x)))</code>.
   *
   * @param compound <code>Log(u)</code>
   * @param expansion <code>c*Log(v)+r</code>
   * @param k the parameter for <code>compound-expansion</code>
   */
  private static @AllowNIL IExpr integrateShifted(IExpr integrand, IExpr compound,
      IExpr expansion, IExpr k, IExpr x, EvalEngine engine) {
    final IAST terms = expansion.isPlus() ? (IAST) expansion : F.Plus(expansion);
    final IAST logarithmic = terms.select(term -> !term.isFree(e -> e.isLog(), false));
    if (logarithmic.argSize() != 1) {
      return F.NIL;
    }
    final IExpr term = logarithmic.arg1();
    final IExpr log = term.isTimes() ? ((IAST) term).select(e -> e.isLog()).oneIdentity1() : term;
    if (!log.isLog() || integrand.isFree(log)) {
      return F.NIL;
    }
    final IExpr factor = engine.evaluate(F.Divide(term, log));
    final ISymbol simple = F.Dummy("s");
    final ISymbol other = F.Dummy("c");
    final IExpr f = F.subst(F.subst(integrand, compound, other), log, simple);
    if (!factor.isFree(x) || !factor.isFree(e -> e.isLog(), false)
        || !engine.evalTrue(F.PolynomialQ(f, simple))
        || engine.evalTrue(F.PolynomialQ(f, other))) {
      return F.NIL;
    }
    final IExpr polynomial = engine.evaluate(F.subst(
        F.subst(f, simple, F.Subtract(log, F.Divide(k, factor))), other, expansion));
    final IExpr integral = integrateCoefficients(polynomial, k, x, engine);
    final IExpr rest = engine.evaluate(F.Subtract(expansion, term));
    return integral.isPresent()
        ? engine.evaluate(F.subst(integral, log, F.Divide(F.Subtract(compound, rest), factor)))
        : F.NIL;
  }

  /** The integral of a polynomial in the parameter <code>k</code>, coefficient by coefficient. */
  private static @AllowNIL IExpr integrateCoefficients(IExpr polynomial, IExpr k, IExpr x,
      EvalEngine engine) {
    final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, k));
    if (!coefficients.isList()) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(coefficients.argSize());
    for (int i = 1; i <= coefficients.argSize(); i++) {
      final IExpr coefficient = ((IAST) coefficients).get(i);
      final IExpr integral =
          coefficient.isZero() ? F.C0 : integrateByEngine(coefficient, x, engine);
      if (integral.isNIL()) {
        return F.NIL;
      }
      sum.append(F.Times(integral, F.Power(k, F.ZZ(i - 1))));
    }
    return engine.evaluate(sum);
  }

  private static boolean isFinite(IExpr expr) {
    return expr.isSpecialsFree() && expr.isFreeOfInfinityOrIndeterminate();
  }

  /** Whether <code>difference</code> is 0 at sample points on both sides of 0. */
  private static boolean isZeroOnTheReals(IExpr difference, IExpr x, EvalEngine engine) {
    for (double point : SAMPLE_POINTS) {
      if (!isZeroAt(difference, x, point, engine) || !isZeroAt(difference, x, -point, engine)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isZeroAt(IExpr difference, IExpr x, double point, EvalEngine engine) {
    return engine.evalQuiet(F.N(F.Abs(F.subst(difference, x, F.num(point)))))
        .evalfNaN() < 1.0e-10;
  }

  /**
   * The integrand of an integral from <code>lower</code> to <code>upper</code> with one logarithm
   * in place of several dependent ones: between positive limits <code>Log(x^2)</code> is
   * <code>2*Log(x)</code>, and <code>1/(x*Log(x)*Log(x^2))</code> has a simpler antiderivative than
   * for all <code>x</code>. A logarithm is expanded if the arguments of the logarithms in its
   * expansion are proved to be positive on the whole range.
   *
   * @param conditions gets the conditions <code>limit&gt;0</code> for limits with a parameter whose
   *        sign isn't known, or <code>null</code> if a logarithm which needs one isn't expanded
   * @return <code>integrand</code> itself if it has less than two logarithms of <code>x</code> or
   *         if none is expanded
   */
  public static IExpr withDependentLogs(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      IASTAppendable conditions, EvalEngine engine) {
    final IAST limits = F.List(lower, upper);
    final IExpr collapsed = replaceLogs(integrand, x, engine, log -> {
      final IExpr expansion = engine.evaluate(F.PowerExpand(log));
      if (expansion.equals(log)) {
        return F.NIL;
      }
      final Set<IExpr> arguments = new LinkedHashSet<>();
      expansion.has(e -> e.isLog() && arguments.add(e.first()) && false, false);
      final IASTAppendable open = F.ListAlloc();
      for (IExpr argument : arguments) {
        if (!isPositiveBetween(argument, x, limits, open, engine)) {
          return F.NIL;
        }
      }
      if (!open.isEmpty()) {
        if (conditions == null) {
          return F.NIL;
        }
        open.forEach(condition -> {
          if (!conditions.contains(condition)) {
            conditions.append(condition);
          }
        });
      }
      return expansion;
    });
    return collapsed == integrand ? integrand : engine.evaluate(collapsed);
  }

  /**
   * The integrand of an integral from <code>lower</code> to <code>upper</code> with
   * <code>Log(-f)+I*Pi</code> in place of <code>Log(f)</code> for functions <code>f</code> which
   * are proved to be negative on the whole range.
   *
   * @return <code>integrand</code> itself if it has less than two logarithms of <code>x</code> or
   *         if none is replaced
   */
  public static IExpr withPositiveArguments(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    final IAST limits = F.List(lower, upper);
    return replaceLogs(integrand, x, engine, log -> {
      final IExpr opposite = engine.evaluate(F.Negate(log.first()));
      final IASTAppendable open = F.ListAlloc();
      return isPositiveBetween(opposite, x, limits, open, engine) && open.isEmpty()
          ? F.Plus(F.Log(opposite), F.Times(F.CI, S.Pi))
          : F.NIL;
    });
  }

  /**
   * Replace the logarithms of <code>x</code> in <code>integrand</code> which consist of real powers
   * and products, if there are two or more different logarithms of <code>x</code>.
   *
   * @param replacement gives {@link F#NIL} for a logarithm which is kept
   * @return <code>integrand</code> itself if none is replaced
   */
  private static IExpr replaceLogs(IExpr integrand, IExpr x, EvalEngine engine,
      Function<IExpr, IExpr> replacement) {
    final Set<IExpr> logs = new HashSet<>();
    integrand.has(e -> e.isLog() && !e.isFree(x) && logs.add(e) && false, false);
    if (logs.size() < 2) {
      return integrand;
    }
    return F.subst(integrand, log -> logs.contains(log) && isRealPowerProduct(log, x, engine)
        ? replacement.apply(log)
        : F.NIL);
  }

  /**
   * Whether <code>log</code> consists of real numbers, <code>x</code> and real parameters in sums,
   * products, powers and logarithms: with positive arguments of the logarithms in its expansion
   * <code>PowerExpand</code> doesn't change its value then.
   */
  private static boolean isRealPowerProduct(IExpr log, IExpr x, EvalEngine engine) {
    if (log.isAST()) {
      return (log.isLog() || log.isPlus() || log.isTimes() || log.isPower())
          && ((IAST) log).forAll(arg -> isRealPowerProduct(arg, x, engine));
    }
    return log.isReal() || log.equals(x) || log.isRealConstant()
        || log.isVariable() && engine.evalTrue(F.Element(log, S.Reals));
  }

  private static final int POSITIVE_MILLIS = 500;

  /**
   * Whether <code>f</code> is positive for all <code>x</code> between the <code>limits</code>, in
   * either order. For a function linear in <code>x</code> the values at the limits decide.
   *
   * @param open gets the condition for a limit where the sign depends on a parameter
   */
  private static boolean isPositiveBetween(IExpr f, IExpr x, IAST limits, IASTAppendable open,
      EvalEngine engine) {
    if (f.isFree(x)) {
      return isTrue(F.Greater(f, F.C0), engine);
    }
    if (f.isLog()) {
      return isPositiveBetween(engine.evaluate(F.Subtract(f.first(), F.C1)), x, limits, open,
          engine);
    }
    final IExpr slope = engine.evaluate(F.D(f, x));
    if (slope.isFree(x)) {
      for (IExpr limit : limits) {
        if (limit.isInfinity() || limit.isNegativeInfinity()) {
          if (!isTrue(limit.isInfinity() ? F.Greater(slope, F.C0) : F.Less(slope, F.C0),
              engine)) {
            return false;
          }
          continue;
        }
        final IExpr value = engine.evaluate(F.subst(f, x, limit));
        if (isTrue(F.GreaterEqual(value, F.C0), engine)) {
          continue;
        }
        if (limit.isNumericFunction(true) || isTrue(F.LessEqual(value, F.C0), engine)) {
          return false;
        }
        open.append(engine.evaluate(F.Greater(value, F.C0)));
      }
      return true;
    }
    if (!limits.forAll(limit -> limit.isRealResult() || limit.isInfinity()
        || limit.isNegativeInfinity()) || !f.isNumericFunction(x)) {
      return false;
    }
    final IExpr zeroOrLess = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Reduce(F.And(F.LessEqual(f, F.C0),
            F.Less(F.Min(limits.arg1(), limits.arg2()), x),
            F.Less(x, F.Max(limits.arg1(), limits.arg2()))), x, S.Reals)),
        POSITIVE_MILLIS);
    return zeroOrLess.isFalse();
  }

  /** Whether the assumptions in force prove <code>condition</code>. */
  private static boolean isTrue(IExpr condition, EvalEngine engine) {
    return engine.evalQuiet(F.Refine(condition)).isTrue();
  }

  /** The terms of <code>sum</code> which depend on <code>x</code>. */
  private static IExpr dependentPart(IExpr sum, IExpr x) {
    return sum.isPlus() ? ((IAST) sum).select(term -> !term.isFree(x)).oneIdentity0() : sum;
  }

  private static IExpr integrateTower(IExpr integrand, IExpr x, EvalEngine engine) {
    DifferentialTower tower = DifferentialTower.build(integrand, x, engine);
    List<Monomial> monomials = tower.monomials();
    if (monomials.size() != 1 || monomials.get(0).type != MonomialType.PRIMITIVE) {
      // one Log monomial only - a taller tower needs the recursive algorithm
      return F.NIL;
    }
    final Monomial monomial = monomials.get(0);
    final ISymbol t = monomial.symbol;
    IExpr towerForm = tower.towerForm();
    if (towerForm.isFree(t, true)) {
      return F.NIL;
    }

    IExpr together = engine.evaluate(F.Together(towerForm));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    // Only the shape the rules have nothing for: the monomial and x mixed in a denominator of
    // degree >= 2. Anything flatter is left to them, so no ordinary Log integral changes form.
    if (!engine.evaluate(F.PolynomialQ(denominator, t)).isTrue() || denominator.isFree(x, true)) {
      return F.NIL;
    }
    int denominatorDegree = engine.evaluate(F.Exponent(denominator, t)).toIntDefault();
    if (denominatorDegree < 2) {
      return F.NIL;
    }

    // separate the numerator terms that are polynomial in t from the rest (algebraic elements)
    IAST numeratorTerms = numerator.isPlus() ? (IAST) numerator : F.Plus(numerator);
    IASTAppendable rationalTerms = F.PlusAlloc(numeratorTerms.size());
    IASTAppendable otherTerms = F.PlusAlloc(numeratorTerms.size());
    for (int i = 1; i < numeratorTerms.size(); i++) {
      IExpr term = numeratorTerms.get(i);
      if (engine.evaluate(F.PolynomialQ(term, t)).isTrue()) {
        rationalTerms.append(term);
      } else {
        otherTerms.append(term);
      }
    }

    IASTAppendable result = F.PlusAlloc(4);
    if (rationalTerms.argSize() > 0) {
      IExpr integrated = integrateRational(rationalTerms.oneIdentity0(), denominator, t, monomial,
          tower, x, engine);
      if (integrated.isNIL()) {
        return F.NIL;
      }
      result.append(integrated);
    }
    if (otherTerms.argSize() > 0) {
      // again no Cancel: it would expand (1+x)*Sqrt(u) into two fractions, and the algebraic
      // factor has to stay one power for the engine to recognize Sqrt(u)/u^2 as u^(-3/2)
      IExpr otherPart =
          engine.evaluate(F.Together(F.Divide(otherTerms.oneIdentity0(), denominator)));
      IExpr expression = tower.toExpression(otherPart);
      IExpr integrated = integrateByEngine(engine.evaluate(F.Simplify(expression)), x, engine);
      if (integrated.isNIL()) {
        integrated = integrateByEngine(expression, x, engine);
      }
      if (integrated.isNIL()) {
        return F.NIL;
      }
      result.append(integrated);
    }

    IExpr antiderivative = engine.evaluate(result);
    return AntiderivativeCheck.verifyWithNumericFallback(antiderivative, integrand, x,
        SAMPLE_POINTS, engine) ? antiderivative : F.NIL;
  }

  /**
   * Integrate the part that is rational in the monomial: partial fractions in {@code t}, then every
   * term either by the logarithmic-derivative test or by handing it back to the engine.
   */
  private static IExpr integrateRational(IExpr numerator, IExpr denominator, ISymbol t,
      Monomial monomial, DifferentialTower tower, IExpr x, EvalEngine engine) {
    // Keep this one fraction: Cancel() would distribute over the numerator's terms and Apart would
    // then decompose each piece on its own. And hand Apart an expanded numerator and denominator -
    // it only splits over the factorization it is given, and a partly factored denominator
    // (t*(t^2-x^2)) stops one step short of the simple poles the logarithmic test needs.
    IExpr fraction = engine.evaluate(F.Together(F.Divide(numerator, denominator)));
    IExpr expanded = engine
        .evaluate(F.Divide(F.Expand(F.Numerator(fraction)), F.Expand(F.Denominator(fraction))));
    IExpr apart = engine.evaluate(F.Apart(expanded, t));
    IAST terms = apart.isPlus() ? (IAST) apart : F.Plus(apart);
    IASTAppendable sum = F.PlusAlloc(terms.size());
    for (int i = 1; i < terms.size(); i++) {
      IExpr term = terms.get(i);
      if (term.isFree(t, true)) {
        IExpr integrated = integrateByEngine(tower.toExpression(term), x, engine);
        if (integrated.isNIL()) {
          return F.NIL;
        }
        sum.append(integrated);
        continue;
      }
      // A repeated pole in the monomial - a denominator (a*t+b)^k with k >= 2 - is not a simple
      // pole and Apart leaves it as one term. Hermite reduction peels off its rational part and
      // leaves an order-1 remainder that the logarithmic test or the engine can finish.
      IExpr[] hermite = hermiteReduceLinear(term, t, monomial, tower, x, engine);
      IExpr toIntegrate = term;
      if (hermite != null) {
        // back-substitute t -> Log(u) so the rational part is in the same variable as the rest
        sum.append(tower.toExpression(hermite[0]));
        if (hermite[1].isZero()) {
          continue;
        }
        toIntegrate = hermite[1]; // the order-1 remainder, still in the monomial t
      }
      IExpr integrated = integrateTerm(toIntegrate, t, monomial, tower, x, engine);
      if (integrated.isNIL()) {
        return F.NIL;
      }
      sum.append(integrated);
    }
    return engine.evaluate(sum);
  }

  /**
   * Hermite reduction of one partial-fraction term over a <em>repeated linear</em> factor of the
   * monomial - a denominator {@code (t - r)^k} (up to a factor free of {@code t}) with {@code k >=
   * 2}. Returns {@code null} when the term is not of that shape (its denominator is squarefree in
   * {@code t}, or its repeated factor is not linear).
   *
   * <p>
   * The step is the primitive-case analogue of ordinary Hermite reduction (Bronstein, <i>Symbolic
   * Integration I</i>, ch. 5.3). Writing the derivation as {@code D}, and using that for a
   * primitive monomial {@code D(t - r) = D(t) - D(r)} lies in the base field (free of {@code t}),
   *
   * <pre>
   * D(B / (t - r) ^ (m - 1)) = D(B) / (t - r) ^ (m - 1) - (m - 1) * B * D(t - r) / (t - r) ^ m
   * </pre>
   *
   * so a pole {@code P/(t-r)^m} is lowered by choosing the constant (in {@code t}) {@code B =
   * -P(r)/((m-1)*D(t-r))} and carrying {@code (Q - D(B))/(t-r)^(m-1)} forward, where
   * {@code Q = (P +
   * (m-1)*B*D(t-r))/(t-r)}. Iterating down to {@code m = 1} yields the rational part
   * {@code sum B_i/(t-r)^i} and an order-1 remainder. Restricting to a linear factor keeps "mod
   * {@code (t-r)}" a plain evaluation at {@code t = r}, so no polynomial arithmetic over the base
   * field is needed.
   *
   * @return {@code {D(g) rational part, order-1 remainder over t-r}}, or {@code null} if not
   *         applicable
   */
  private static IExpr[] hermiteReduceLinear(IExpr term, ISymbol t, Monomial monomial,
      DifferentialTower tower, IExpr x, EvalEngine engine) {
    // the multiplied out denominator: the reduction is only meant for a denominator which is
    // recognized as the power of one linear factor in that form
    IExpr together = engine.evaluate(AlgebraUtil.togetherExpr(term, engine));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!engine.evaluate(F.PolynomialQ(denominator, t)).isTrue()) {
      return null;
    }
    int degree = engine.evaluate(F.Exponent(denominator, t)).toIntDefault();
    if (degree < 2) {
      return null;
    }
    // the denominator must be (up to a t-free factor) a power of a single linear factor t - r
    IExpr radical = engine.evaluate(
        F.Cancel(F.Divide(denominator, F.PolynomialGCD(denominator, F.D(denominator, t)))));
    if (engine.evaluate(F.Exponent(radical, t)).toIntDefault() != 1) {
      return null; // repeated factor is not linear
    }
    IExpr c1 = engine.evaluate(F.Coefficient(radical, t, F.C1));
    IExpr c0 = engine.evaluate(F.Coefficient(radical, t, F.C0));
    if (c1.isZero() || !c1.isFree(t, true) || !c0.isFree(t, true)) {
      return null;
    }
    IExpr root = engine.evaluate(F.Divide(F.Negate(c0), c1)); // r with radical == c1*(t - r)
    int multiplicity = degree; // denominator == c1^degree * (t - r)^degree (single linear factor)

    // pull the whole denominator onto (t - r)^multiplicity: P0 = numerator / (denominator/(t-r)^k)
    IExpr linearPower = engine.evaluate(F.Power(F.Subtract(t, root), F.ZZ(multiplicity)));
    IExpr constantFactor = engine.evaluate(F.Cancel(F.Divide(denominator, linearPower)));
    if (!constantFactor.isFree(t, true)) {
      return null;
    }
    IExpr pm = engine.evaluate(F.Cancel(F.Divide(numerator, constantFactor)));
    // D(t - r) = D(t) - D(r), free of t for a primitive monomial; over one denominator, because
    // D(b) of every coefficient b below contains it: the derivative of
    // Log(e*((a+b*x)^n1/(c+d*x)^n1)^n) as D gives it swells into thousands of terms there
    IExpr dv = engine.evaluate(F.Together(F.Subtract(monomial.derivative, F.D(root, x))));
    if (dv.isZero()) {
      return null;
    }

    IASTAppendable rationalPart = F.PlusAlloc(multiplicity);
    IExpr linear = F.Subtract(t, root);
    for (int m = multiplicity; m >= 2; m--) {
      IExpr pmAtRoot = engine.evaluate(F.ReplaceAll(pm, F.Rule(t, root)));
      IExpr b = engine.evaluate(F.Divide(F.Negate(pmAtRoot), F.Times(F.ZZ(m - 1), dv)));
      if (!b.isFree(t, true)) {
        return null;
      }
      rationalPart.append(F.Divide(b, F.Power(linear, F.ZZ(m - 1))));
      IExpr shifted = engine.evaluate(F.ExpandAll(F.Plus(pm, F.Times(F.ZZ(m - 1), b, dv))));
      IExpr quotient = engine.evaluate(F.Cancel(F.Divide(shifted, linear)));
      if (!engine.evaluate(F.PolynomialQ(quotient, t)).isTrue()) {
        return null; // exact division failed - not the expected shape
      }
      // D(b) for b free of t is the ordinary derivative in x
      pm = engine.evaluate(F.ExpandAll(F.Subtract(quotient, F.D(b, x))));
    }
    IExpr remainder = pm.isZero() ? F.C0 : engine.evaluate(F.Divide(pm, linear));
    return new IExpr[] {engine.evaluate(rationalPart), remainder};
  }

  /** One partial-fraction term: the logarithmic-derivative test first, else back to the engine. */
  private static IExpr integrateTerm(IExpr term, ISymbol t, Monomial monomial,
      DifferentialTower tower, IExpr x, EvalEngine engine) {
    IExpr logarithm = integrateSimplePole(term, t, monomial, x, engine);
    if (logarithm.isPresent()) {
      return logarithm;
    }
    return integrateByEngine(tower.toExpression(term), x, engine);
  }

  /**
   * The primitive-case logarithm: {@code c/(t-a)} integrates to {@code lambda*Log(t-a)} if
   * {@code lambda = c/(D(t)-D(a))} is free of {@code x}. Returns {@link F#NIL} otherwise.
   */
  private static IExpr integrateSimplePole(IExpr term, ISymbol t, Monomial monomial, IExpr x,
      EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(term));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!engine.evaluate(F.PolynomialQ(denominator, t)).isTrue()
        || engine.evaluate(F.Exponent(denominator, t)).toIntDefault() != 1) {
      return F.NIL;
    }
    IExpr leading = engine.evaluate(F.Coefficient(denominator, t, F.C1));
    if (leading.isZero() || !leading.isFree(t, true)) {
      return F.NIL;
    }
    // denominator == leading*(t - a)
    IExpr a = engine.evaluate(F.Divide(F.Negate(F.Coefficient(denominator, t, F.C0)), leading));
    IExpr c = engine.evaluate(F.Divide(F.Numerator(together), leading));
    if (!a.isFree(t, true) || !c.isFree(t, true)) {
      return F.NIL;
    }
    IExpr derivative = engine.evaluate(F.Subtract(monomial.derivative, F.D(a, x)));
    if (derivative.isZero()) {
      return F.NIL;
    }
    IExpr lambda = engine.evaluate(F.Cancel(F.Together(F.Divide(c, derivative))));
    if (!lambda.isFree(x, true) || !lambda.isFree(t, true)) {
      return F.NIL;
    }
    IExpr argument = engine.evaluate(F.Subtract(monomial.original, a));
    return engine.evaluate(F.Times(lambda, F.Log(argument)));
  }

  /**
   * Hand a single term back to {@code Integrate}; {@link F#NIL} unless it comes back in closed
   * form.
   */
  private static IExpr integrateByEngine(IExpr expr, IExpr x, EvalEngine engine) {
    IExpr integrated;
    try {
      integrated = engine.evaluateNIL(F.Integrate(expr, x));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    if (integrated.isNIL() || !integrated.isFreeAST(S.Integrate) || !integrated.isSpecialsFree()) {
      return F.NIL;
    }
    return integrated;
  }

}
