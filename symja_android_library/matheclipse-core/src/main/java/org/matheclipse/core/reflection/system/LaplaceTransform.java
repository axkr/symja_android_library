package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.integrate.IntegralRepresentations;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;

/**
 *
 *
 * <pre>
 * LaplaceTransform(f, s, t)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * returns the laplace transform.
 *
 * </blockquote>
 *
 * <p>
 * See:
 *
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Laplace_transform">Wikipedia - Laplace transform</a>
 * </ul>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; LaplaceTransform(t^2*Exp(2+3*t), t, s)
 * (-2*E^2)/(3-s)^3
 * </pre>
 */
public class LaplaceTransform extends AbstractFunctionEvaluator {

  /** The time budget of the transform's integral under <code>s &gt; 0</code>. */
  private static final long CONVERGENT_RETRY_MILLIS = 4_000L;

  /** The time budget of the integral which defines the transform. */
  private static final long DEFINITION_MILLIS = 8_000L;

  public LaplaceTransform() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    final IExpr result = transform(ast, engine);
    final IExpr assumptions = OptionArgs.assumptionsInForce(S.$Assumptions);
    if (result.isPresent() && assumptions.isAST()
        && !result.isFree(x -> x == S.Max || x == S.HeavisideTheta || x == S.UnitStep, true)) {
      // the position of a step or an impulse, decided by the assumptions
      return engine.evaluate(F.Refine(result, assumptions));
    }
    return result;
  }

  private @AllowNIL IExpr transform(final IAST ast, EvalEngine engine) {
    IExpr a1 = ast.arg1();
    IExpr t = ast.arg2();
    IExpr s = ast.arg3();
    if (t.equals(s)) {
      return F.NIL;
    }
    if (ast.argSize() > 3) {
      return withOptions(ast, engine);
    }
    if (a1.isList() || a1.isEqual()) {
      // a list and the two sides of an equation are transformed one by one:
      // LaplaceTransform(x'(t) == y(t), t, s) is s*LaplaceTransform(x(t),t,s)-x(0) ==
      // LaplaceTransform(y(t),t,s)
      return ((IAST) a1).mapThread(ast, 1);
    }
    if (t.isList() && s.isList() && t.argSize() == s.argSize() && t.argSize() > 0
        && ((IAST) s).forAll(x -> !x.isNumber())) {
      // LaplaceTransform(f, {t1, t2}, {s1, s2}) is the transform in one variable at a time; the
      // numerical transform is only defined for one variable, and would see the others as symbols
      IExpr result = a1;
      for (int i = 1; i <= t.argSize(); i++) {
        result = engine.evaluate(F.LaplaceTransform(result, t.getAt(i), s.getAt(i)));
        if (result.has(S.LaplaceTransform)) {
          return F.NIL;
        }
      }
      return result;
    }
    if (!t.isList() && !s.isList() && !t.equals(s)) {
      if (s instanceof INum && t.isSymbol()) {
        double sDouble = s.evalfNaN();
        final IAST cacheKey = F.List(S.LaplaceTransform, a1, t);
        Object value = engine.getObjectCache(cacheKey);
        final UnaryNumerical unaryNumerical;
        if (value instanceof UnaryNumerical) {
          unaryNumerical = (UnaryNumerical) value;
        } else {
          unaryNumerical = new UnaryNumerical(a1, (ISymbol) t, Double.NaN, engine);
          engine.putObjectCache(cacheKey, unaryNumerical);
        }
        return F.num(laplaceTransform(unaryNumerical, sDouble));
      }
      if (a1.isFree(t)) { // && a1.isAtom()) {
        return F.Divide(a1, s);
      }
      if (a1.equals(t) && a1.isFree(s)) {
        return F.Power(s, F.CN2);
      }
      if (t.isSymbol()) {
        IExpr convolution = laplaceTransformOfConvolution(a1, t, s, engine);
        if (convolution.isPresent()) {
          return convolution;
        }
        IExpr floor = laplaceTransformOfFloor(a1, t, s, engine);
        if (floor.isPresent()) {
          return floor;
        }
        IExpr geometric = laplaceTransformOfGeometricStaircase(a1, t, s, engine);
        if (geometric.isPresent()) {
          return geometric;
        }
        IExpr impulse = laplaceTransformOfDiracDeltaDerivative(a1, t, s, engine);
        if (impulse.isPresent()) {
          return impulse;
        }
        IExpr staircase = laplaceTransformOfStaircase(a1, t, s, engine);
        if (staircase.isPresent()) {
          return staircase;
        }
        IExpr scaled = laplaceTransformOfScaledArgument(a1, t, s, engine);
        if (scaled.isPresent()) {
          return scaled;
        }
        IExpr special = laplaceTransformOfSpecialFunction(a1, t, s, engine);
        if (special.isPresent()) {
          return special;
        }
        IExpr besselK =
            IntegralRepresentations.laplaceTransform(a1, (ISymbol) t, s, engine);
        if (besselK.isPresent()) {
          return besselK;
        }
        IExpr split = splitPhases(a1, t, engine);
        if (split.isPresent()) {
          IExpr transformed = engine.evaluate(F.LaplaceTransform(F.Expand(split), t, s));
          if (!transformed.has(S.LaplaceTransform)) {
            return overCommonDenominator(transformed, engine);
          }
        }
        IExpr stepped = laplaceTransformOfSteps(engine, a1, t, s);
        if (stepped.isPresent()) {
          return stepped;
        }
      }
      if (ast.arg1().isAST()) {
        IAST arg1 = (IAST) ast.arg1();

        if (arg1.isTimes()) {
          IExpr temp = laplaceTransformTimes(engine, t, s, arg1);
          if (temp.isPresent()) {
            return temp;
          }
        } else if (arg1.isPower() && arg1.base().equals(t)) {
          IExpr n = arg1.exponent();
          if (n.isFree(t) && !n.isMinusOne()) {
            return F.Divide(F.Gamma(F.Plus(F.C1, n)), F.Power(s, F.Plus(F.C1, n)));
          }
        } else if (arg1.isPower() && arg1.base().isTimes()) {
          // Handle (c*t)^n => c^n * t^n
          IAST baseTimes = (IAST) arg1.base();
          IASTAppendable constants = F.TimesAlloc(baseTimes.size());
          boolean foundT = false;
          for (int i = 1; i <= baseTimes.argSize(); i++) {
            IExpr factor = baseTimes.get(i);
            if (factor.equals(t)) {
              foundT = true;
            } else if (factor.isFree(t)) {
              constants.append(factor);
            } else {
              foundT = false;
              break;
            }
          }
          if (foundT && constants.argSize() > 0) {
            IExpr n = arg1.exponent();
            if (n.isFree(t) && !n.isMinusOne()) {
              IExpr c = constants.oneIdentity1();
              // (c*t)^n = c^n * Gamma(1+n) / s^(1+n)
              return F.Times(F.Power(c, n),
                  F.Divide(F.Gamma(F.Plus(F.C1, n)), F.Power(s, F.Plus(F.C1, n))));
            }
          }
        } else if (!arg1.isPlus() && !arg1.isExpanded()) {
          // Try expanding expressions like (Sin(t) + Cos(t))^2 into a Plus
          IExpr expanded = engine.evaluate(F.Expand(arg1));
          if (expanded.isPlus()) {
            return overCommonDenominator(
                engine.evaluate(expanded.mapThread(F.LaplaceTransform(F.Slot1, t, s), 1)), engine);
          }
        } else if (arg1.isPlus()) {
          // LaplaceTransform(a_+b_+c_,t_,s_) ->
          // LaplaceTransform(a,t,s)+LaplaceTransform(b,t,s)+LaplaceTransform(c,t,s)
          return overCommonDenominator(
              engine.evaluate(arg1.mapThread(F.LaplaceTransform(F.Slot1, t, s), 1)), engine);
        }
      }

      // Try TrigReduce to simplify trigonometric products
      IExpr trigReduced = engine.evaluate(F.TrigReduce(a1));
      if (!trigReduced.equals(a1)) {
        IExpr temp = engine.evaluate(F.LaplaceTransform(trigReduced, t, s));
        if (!temp.has(S.LaplaceTransform)) {
          return engine.evaluate(F.Together(temp));
        }
      }

      // Fallback: try symbolic integration definition L{f(t)} = Integrate(f(t)*E^(-s*t), {t, 0,
      // Infinity})
      if (a1.isAST() && t.isSymbol()) {
        final IAST definition =
            F.Integrate(F.Times(a1, F.Exp(F.Times(F.CN1, s, t))), F.list(t, F.C0, F.CInfinity));
        // a function with a step was already tried by the shift theorem
        final boolean withStep = !a1.isFree(x -> isStep(x, t), true);
        IExpr integral = org.matheclipse.core.integrate.IntegrateTimeBudget.runWithin(
            () -> engine.evaluate(definition), org.matheclipse.core.basic.MachineProfile
                .millis(withStep ? CONVERGENT_RETRY_MILLIS : DEFINITION_MILLIS));
        // the sign of a parameter in a step isn't known: a condition for it is no transform
        final boolean parametricCondition = withStep && integral.isPresent()
            && !integral.isFree(x -> x.isAST(S.ConditionalExpression, 3)
                && !new VariablesSet(x.second()).getVarList().forAll(v -> v.equals(s)), false);
        if (integral.isPresent() && !parametricCondition && !integral.has(S.Integrate)
            && !integral.has(S.LaplaceTransform)) {
          return integral;
        }
        if (s.isSymbol() && a1.isFree(
            h -> h == S.UnitStep || h == S.HeavisideTheta || h == S.Piecewise, true)) {
          // the transform where it converges: Abs(Cos(t))*E^(-s*t) needs Re(s) > 0. The steps
          // have their own rules, which leave a step at a symbolic point alone
          final IAST convergent =
              F.Integrate(F.Times(a1, F.Exp(F.Times(F.CN1, s, t))), F.list(t, F.C0, F.CInfinity),
                  F.Rule(S.Assumptions, F.Greater(s, F.C0)));
          integral = org.matheclipse.core.integrate.IntegrateTimeBudget.runWithin(
              () -> engine.evaluate(convergent),
              org.matheclipse.core.basic.MachineProfile.millis(CONVERGENT_RETRY_MILLIS));
          if (integral.isPresent() && !integral.has(S.Integrate)
              && !integral.has(S.LaplaceTransform) && !integral.has(S.ConditionalExpression)) {
            return integral;
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The transform of a convolution <code>Integrate(f(u)*g(t-u), {u, 0, t})</code>, which is the
   * product of the transforms of <code>f</code> and <code>g</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such integral
   */
  @AllowNIL
  private static IExpr laplaceTransformOfConvolution(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    if (!a1.isAST(S.Integrate, 3) || !a1.second().isList3()) {
      return F.NIL;
    }
    IAST range = (IAST) a1.second();
    IExpr u = range.arg1();
    if (!u.isSymbol() || u.equals(t) || u.equals(s) || !range.arg2().isZero()
        || !range.arg3().equals(t)) {
      return F.NIL;
    }
    IAST factors = a1.first().isTimes() ? (IAST) a1.first() : F.Times(a1.first());
    IASTAppendable fPart = F.TimesAlloc(factors.argSize());
    IASTAppendable gPart = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      (factor.isFree(t) ? fPart : gPart).append(factor);
    }
    // Integrate(f(u), {u, 0, t}) is the convolution with g == 1
    IExpr g = engine.evaluate(F.subst(gPart.oneIdentity1(), t, F.Plus(t, u)));
    if (!g.isFree(u)) {
      return F.NIL;
    }
    IExpr f = F.subst(fPart.oneIdentity1(), u, t);
    return engine.evaluate(F.Times(F.LaplaceTransform(f, t, s), F.LaplaceTransform(g, t, s)));
  }

  /**
   * The transform of the staircase <code>Floor(t)</code>, which is
   * <code>1/(s*(E^s-1))</code>, and of a function with the period <code>1</code> written with
   * <code>Floor(t)</code>, like the sawtooth <code>t-Floor(t)</code>. A periodic function
   * <code>f</code> has the transform <code>Integrate(f(t)*E^(-s*t), {t, 0, 1})/(1-E^(-s))</code>,
   * and on <code>0 &lt;= t &lt; 1</code> the value of <code>Floor(t)</code> is <code>0</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such function
   */
  @AllowNIL
  private static IExpr laplaceTransformOfFloor(IExpr a1, IExpr t, IExpr s, EvalEngine engine) {
    if (a1.isAST(S.Floor, 2)) {
      IExpr c = engine.evaluate(F.D(a1.first(), t));
      if (!c.isNumber() && c.isFree(t) && !c.isZero()
          && engine.evaluate(F.Expand(F.Subtract(a1.first(), F.Times(c, t)))).isZero()) {
        // Floor(c*t) is 1/(s*(E^(s/c)-1)) for a real c of either sign
        return F.Power(F.Times(s, F.Plus(F.CN1, F.Exp(F.Divide(s, c)))), F.CN1);
      }
    }
    final IExpr floor = F.Floor(t);
    if (!a1.has(floor::equals, true)) {
      return F.NIL;
    }
    if (a1.equals(floor)) {
      return F.Power(F.Times(s, F.Plus(F.CN1, F.Exp(s))), F.CN1);
    }
    IExpr shifted = engine.evaluate(F.subst(a1, t, F.Plus(t, F.C1)));
    IExpr difference = engine.evaluate(F.Expand(F.Subtract(shifted, a1)));
    if (!difference.isZero()) {
      difference = engine.evaluate(F.Simplify(difference));
      if (!difference.isZero()) {
        return F.NIL;
      }
    }
    IExpr onePeriod = engine.evaluate(F.subst(a1, floor, F.C0));
    if (onePeriod.has(S.Floor, true)) {
      return F.NIL;
    }
    IExpr integral = engine.evaluate(F.Integrate(F.Times(onePeriod, F.Exp(F.Times(F.CN1, s, t))),
        F.list(t, F.C0, F.C1)));
    if (integral.has(S.Integrate, true)) {
      return F.NIL;
    }
    return engine.evaluate(
        F.Together(F.Divide(integral, F.Subtract(F.C1, F.Exp(F.Negate(s))))));
  }

  /**
   * A sum of fractions with one and the same denominator as a single fraction, like
   * <code>(3*s+10)/(s^2+25)</code> for the transform of <code>3*Cos(5*t)+2*Sin(5*t)</code>.
   *
   * @param sum the transformed terms
   * @return <code>sum</code> if it isn't a sum or the denominators differ
   */
  private static IExpr overCommonDenominator(IExpr sum, EvalEngine engine) {
    if (!sum.isPlus()) {
      return sum;
    }
    IExpr denominator = null;
    IASTAppendable numerators = F.PlusAlloc(sum.argSize());
    for (IExpr term : (IAST) sum) {
      IExpr[] parts =
          org.matheclipse.core.eval.AlgebraUtil.fractionalParts(term, false).orElse(null);
      if (parts == null || parts[1].isOne()
          || (denominator != null && !parts[1].equals(denominator))) {
        return sum;
      }
      denominator = parts[1];
      numerators.append(parts[0]);
    }
    return engine.evaluate(F.Divide(numerators, denominator));
  }

  /**
   * <code>{c0, f}</code> for <code>c0*f</code> with a single factor <code>f</code> which depends on
   * <code>t</code>, or <code>null</code>.
   */
  private static IExpr[] constantAndFactor(IExpr a1, IExpr t) {
    if (!a1.isTimes()) {
      return new IExpr[] {F.C1, a1};
    }
    IAST times = (IAST) a1;
    int index = times.indexOf(x -> !x.isFree(t), 1);
    if (index < 0 || !times.removeAtCopy(index).isFree(t)) {
      return null;
    }
    return new IExpr[] {times.removeAtCopy(index).oneIdentity1(), times.get(index)};
  }

  /**
   * The transform of <code>c0*b^Floor(c*t)</code> for a real <code>c != 0</code>, the staircase
   * whose value is <code>b^k</code> on <code>k/c &lt;= t &lt; (k+1)/c</code> for <code>c &gt;
   * 0</code>: <code>c0*(E^(s/c)-1)/(s*(E^(s/c)-b))</code>, for <code>c &lt; 0</code> as well. An
   * exponent <code>e0+e1*Floor(c*t)</code> is the staircase of <code>b^e1</code> times
   * <code>b^e0</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such function
   */
  @AllowNIL
  private static IExpr laplaceTransformOfGeometricStaircase(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    IExpr[] split = constantAndFactor(a1, t);
    if (split == null) {
      return F.NIL;
    }
    IExpr constant = split[0];
    IExpr power = split[1];
    if (!power.isPower() || !power.base().isFree(t)) {
      return F.NIL;
    }
    IExpr exponent = power.exponent();
    IExpr floor = floorFactor(exponent, t);
    if (floor.isNIL()) {
      return F.NIL;
    }
    // exponent == e0 + e1*Floor(c*t)
    IExpr e0 = engine.evaluate(F.subst(exponent, floor, F.C0));
    IExpr e1 = engine.evaluate(F.Subtract(F.subst(exponent, floor, F.C1), e0));
    if (!e0.isFree(t) || !e1.isFree(t) || e1.isZero() || !engine
        .evaluate(F.Expand(F.Subtract(exponent, F.Plus(e0, F.Times(e1, floor))))).isZero()) {
      return F.NIL;
    }
    IExpr u = floor.first();
    IExpr c = engine.evaluate(F.D(u, t));
    if (!c.isFree(t) || !engine.evaluate(F.Expand(F.Subtract(u, F.Times(c, t)))).isZero()
        || !(c.isPositiveResult() || c.isNegativeResult())) {
      return F.NIL;
    }
    IExpr b = power.base();
    IExpr e = F.Exp(F.Divide(s, c));
    return engine.evaluate(F.Times(constant, F.Power(b, e0),
        F.Divide(F.Plus(F.CN1, e), F.Times(s, F.Subtract(e, F.Power(b, e1))))));
  }

  /**
   * The factor <code>Floor(u)</code> with <code>u</code> depending on <code>t</code> of
   * <code>Floor(u)</code>, <code>e1*Floor(u)</code> or a sum with such a term.
   *
   * @return {@link F#NIL} if there is no such factor
   */
  @AllowNIL
  private static IExpr floorFactor(IExpr exponent, IExpr t) {
    IExpr terms = exponent.isPlus() ? exponent : F.list(exponent);
    for (IExpr term : (IAST) terms) {
      if (term.isAST(S.Floor, 2) && !term.isFree(t)) {
        return term;
      }
      if (term.isTimes()) {
        for (IExpr factor : (IAST) term) {
          if (factor.isAST(S.Floor, 2) && !factor.isFree(t)) {
            return factor;
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The transform of <code>g(t)*Derivative(n)[DiracDelta](c*t-d)</code>, the <code>n</code>-th
   * derivative of an impulse at <code>p == d/c</code> times a smooth function <code>g</code>. With
   * <code>Derivative(n)[DiracDelta](c*t-d) == Derivative(n)[DiracDelta](t-p)/(Abs(c)*c^n)</code>
   * it is <code>(-1)^n*D(g(t)*E^(-s*t), {t, n})/(Abs(c)*c^n)</code> at <code>t == p</code>, for a
   * constant <code>g == c0</code> <code>c0*s^n*E^(-p*s)/(Abs(c)*c^n)</code>. This holds for
   * <code>p &gt;= 0</code>, where the integral from the origin takes all of an impulse at
   * <code>0</code>; for <code>p &lt; 0</code> the transform is <code>0</code>, for an unknown sign
   * of <code>p</code> it gets the factor <code>HeavisideTheta(p)</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such function
   */
  @AllowNIL
  private static IExpr laplaceTransformOfDiracDeltaDerivative(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    IExpr factor = F.C1;
    IExpr impulse = a1;
    if (a1.isTimes()) {
      int index = ((IAST) a1).indexOf(LaplaceTransform::isDiracDeltaDerivative);
      if (index < 0) {
        return F.NIL;
      }
      impulse = a1.getAt(index);
      factor = ((IAST) a1).removeAtCopy(index).oneIdentity1();
      if (!factor.isFree(t)
          && !factor.isFree(x -> x.isBuiltInSymbol() && NON_SMOOTH_HEADS.contains(x), true)) {
        return F.NIL;
      }
    }
    if (!isDiracDeltaDerivative(impulse)) {
      return F.NIL;
    }
    int n = impulse.head().head().first().toIntDefault();
    if (n < 1) {
      return F.NIL;
    }
    IExpr u = impulse.first();
    IExpr c = engine.evaluate(F.D(u, t));
    if (!c.isFree(t) || c.isZero()) {
      return F.NIL;
    }
    IExpr p = engine.evaluate(F.Divide(F.Negate(F.subst(u, t, F.C0)), c));
    if (!engine.evaluate(F.Expand(F.Subtract(u, F.Times(c, F.Subtract(t, p))))).isZero()) {
      return F.NIL;
    }
    if (p.isNegativeResult()) {
      return F.C0;
    }
    if (p.isNumericFunction(true) && !p.isRealResult()) {
      // an impulse off the real line
      return F.NIL;
    }
    IExpr value;
    if (factor.isFree(t)) {
      value = F.Times(factor, F.Power(s, F.ZZ(n)), F.Exp(F.Times(F.CN1, p, s)));
    } else {
      // (-1)^n*D(g(t)*E^(-s*t), {t, n}) at t == p
      IExpr derivative = engine.evaluate(
          F.D(F.Times(factor, F.Exp(F.Times(F.CN1, s, t))), F.list(t, F.ZZ(n))));
      if (derivative.has(S.D, true)) {
        return F.NIL;
      }
      // a factor with a pole, a root or a logarithm at the impulse has no transform here
      IExpr atImpulse = engine.evalQuiet(F.subst(derivative, t, p));
      if (!atImpulse.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true)) {
        return F.NIL;
      }
      value = engine.evaluate(F.Expand(F.Times(F.Power(F.CN1, F.ZZ(n)), atImpulse)));
    }
    IExpr sign = p.isNonNegativeResult() ? F.C1 : F.HeavisideTheta(p);
    return engine.evaluate(
        F.Times(value, sign, F.Power(F.Times(F.Abs(c), F.Power(c, F.ZZ(n))), F.CN1)));
  }

  /** The heads of functions with a jump or a kink, no smooth factor of an impulse derivative. */
  private static final java.util.Set<IExpr> NON_SMOOTH_HEADS =
      java.util.Set.<IExpr>of(S.DiracDelta, S.HeavisideTheta, S.UnitStep, S.Piecewise, S.Floor,
          S.Ceiling, S.Round, S.IntegerPart, S.FractionalPart, S.Sign, S.Abs, S.Derivative,
          S.Mod, S.Clip, S.UnitBox, S.UnitTriangle, S.SquareWave, S.TriangleWave, S.SawtoothWave);

  /** The options with their default values. */
  private static IAST defaultOptions() {
    return F.List(F.Rule(S.AccuracyGoal, F.CInfinity),
        F.RuleDelayed(S.Assumptions, S.$Assumptions), F.Rule(S.GenerateConditions, S.False),
        F.Rule(S.Method, S.Automatic), F.RuleDelayed(S.PerformanceGoal, S.$PerformanceGoal),
        F.Rule(S.PrecisionGoal, S.Automatic), F.Rule(S.PrincipalValue, S.False),
        F.Rule(S.WorkingPrecision, S.Automatic));
  }

  /**
   * <code>LaplaceTransform(f, t, s, options)</code>: the transform without the options, under the
   * <code>Assumptions</code>. The other options have no influence on a symbolic result.
   *
   * @return {@link F#NIL} if there is an argument which is no option, or no result
   */
  private static @AllowNIL IExpr withOptions(IAST ast, EvalEngine engine) {
    final IAST known = defaultOptions();
    IExpr assumptions = S.True;
    for (int i = ast.argSize(); i > 3; i--) {
      final IExpr option = ast.get(i);
      if (!option.isRuleAST() || !known.exists(rule -> rule.first().equals(option.first()))) {
        return option.isRuleAST()
            ? Errors.printUnknownOption(S.LaplaceTransform, option, ast, engine)
            : F.NIL;
      }
      if (option.first() == S.Assumptions) {
        assumptions = option.second();
      }
    }
    return FourierOptions.assuming(assumptions, ast.copyUntil(4), engine);
  }

  /** Whether <code>expr</code> is <code>Derivative(n)[DiracDelta](u)</code>. */
  private static boolean isDiracDeltaDerivative(IExpr expr) {
    return expr.isAST1() && expr.head().isAST1() && expr.head().first().equals(S.DiracDelta)
        && expr.head().head().isAST(S.Derivative, 2);
  }

  /**
   * The transform of a function which switches on or off at a point: a step, a product with a
   * step, or a <code>Piecewise</code> in <code>t</code>.
   *
   * <p>
   * These are the forcing terms of the Laplace chapter of every textbook on differential equations,
   * and the transform of each is elementary by the second shift theorem,
   * <code>L{f(t)*UnitStep(t-a)} == E^(-a*s)*L{f(t+a)}</code> for <code>a &gt;= 0</code>. A
   * <code>Piecewise</code> whose pieces hold on intervals of <code>t</code> is the same thing
   * written differently: a piece <code>v</code> on <code>lo &lt;= t &lt; hi</code> is
   * <code>v*(UnitStep(t-lo) - UnitStep(t-hi))</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is not of one of those shapes
   */
  private static IExpr laplaceTransformOfSteps(EvalEngine engine, IExpr a1, IExpr t, IExpr s) {
    if (a1.isFree(x -> isStep(x, t) || x.isAST(S.Piecewise), true)) {
      return F.NIL;
    }
    if (a1.isAST(S.Piecewise)) {
      IExpr steps = piecewiseAsSteps((IAST) a1, t, engine);
      if (steps.isNIL()) {
        return F.NIL;
      }
      IExpr transformed = engine.evaluate(F.LaplaceTransform(F.Expand(steps), t, s));
      return transformed.has(S.LaplaceTransform) ? F.NIL : transformed;
    }
    IExpr step;
    IExpr rest;
    if (isStep(a1, t)) {
      step = a1;
      rest = F.C1;
    } else if (a1.isTimes()) {
      IAST times = (IAST) a1;
      int index = times.indexOf(x -> isStep(x, t));
      if (index <= 0) {
        return F.NIL;
      }
      step = times.get(index);
      rest = times.removeAtCopy(index).oneIdentity1();
      if (!rest.isFree(x -> isStep(x, t), true)) {
        // A product of steps is a step too, but not one this reads off.
        return F.NIL;
      }
    } else {
      return F.NIL;
    }
    // The argument of the step is c*t - b; it switches on at a == b/c when c is positive, and off
    // there when c is negative.
    IExpr argument = step.first();
    IExpr c = engine.evaluate(F.Coefficient(argument, t, F.C1));
    IExpr b = engine.evaluate(F.Negate(F.Coefficient(argument, t, F.C0)));
    if (c.isZero() || !c.isFree(t) || !b.isFree(t)
        || !engine.evaluate(F.Subtract(argument, F.Subtract(F.Times(c, t), b))).isZero()) {
      return F.NIL;
    }
    IExpr a = engine.evaluate(F.Divide(b, c));
    if (c.isNegative()) {
      // UnitStep(a - t) is 1 - UnitStep(t - a) everywhere but at a, which the integral does not see.
      IExpr on = engine.evaluate(F.LaplaceTransform(rest, t, s));
      IExpr off = engine.evaluate(
          F.LaplaceTransform(F.Times(rest, F.UnitStep(F.Subtract(t, a))), t, s));
      if (on.has(S.LaplaceTransform) || off.has(S.LaplaceTransform)) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(on, off));
    }
    if (!c.isPositive()) {
      return F.NIL;
    }
    if (engine.evaluate(F.Refine(F.LessEqual(a, F.C0))).isTrue()) {
      // A step which is already on at t == 0 is 1 on the whole of the transform's range.
      IExpr transformed = engine.evaluate(F.LaplaceTransform(rest, t, s));
      return transformed.has(S.LaplaceTransform) ? F.NIL : transformed;
    }
    boolean positive = engine.evaluate(F.Refine(F.Greater(a, F.C0))).isTrue();
    if (!positive && (!a.isFree(s) || hasUnspecifiedFunction(rest, t))) {
      return F.NIL;
    }
    IExpr shifted = engine.evaluate(F.subst(rest, t, F.Plus(t, a)));
    IExpr transformed = engine.evaluate(F.LaplaceTransform(shifted, t, s));
    if (transformed.has(S.LaplaceTransform) && !hasUnspecifiedFunction(rest, t)) {
      return F.NIL;
    }
    IExpr delayed = engine.evaluate(F.Times(F.Exp(F.Times(F.CN1, a, s)), transformed));
    if (positive) {
      return delayed;
    }
    // The sign of where it switches on is not known: the two cases have different answers.
    IExpr on = engine.evaluate(F.LaplaceTransform(rest, t, s));
    if (on.has(S.LaplaceTransform) || on.has(S.ConditionalExpression)
        || delayed.has(S.ConditionalExpression)) {
      return F.NIL;
    }
    return F.Piecewise(F.list(F.list(on, F.LessEqual(a, F.C0))), delayed);
  }

  /**
   * <code>a1</code> with the constant part of the argument of every <code>Sin, Cos, Sinh,
   * Cosh</code> and <code>E^</code> in <code>t</code> split off by the addition theorems, or
   * {@link F#NIL} if there is none.
   *
   * <p>
   * The transforms are known for <code>Sin(b*t)</code> and <code>E^(b*t)</code>, but not for
   * <code>Sin(b*t + d)</code>, and the second shift theorem writes exactly such an argument:
   * <code>Sin(2*t)</code> on <code>0 &lt;= t &lt; Pi/2</code> needs the transform of
   * <code>Sin(2*(t + Pi/2))</code>, which is <code>-Sin(2*t)</code> once it is expanded.
   */
  private static IExpr splitPhases(IExpr a1, IExpr t, EvalEngine engine) {
    boolean[] changed = new boolean[1];
    IExpr result = F.subst(a1, x -> {
      boolean trig = x.isSin() || x.isCos() || x.isAST(S.Sinh, 2) || x.isAST(S.Cosh, 2);
      boolean exp = x.isExp();
      if ((!trig && !exp) || x.isFree(t)) {
        return F.NIL;
      }
      IExpr u = engine.evaluate(F.ExpandAll(exp ? x.exponent() : x.first()));
      if (!u.isPlus()) {
        return F.NIL;
      }
      IAST[] parts = ((IAST) u).filter(y -> y.isFree(t));
      IExpr d = parts[0].oneIdentity0();
      IExpr v = parts[1].oneIdentity0();
      if (d.isZero()) {
        return F.NIL;
      }
      changed[0] = true;
      if (exp) {
        return F.Times(F.Exp(d), F.Exp(v));
      }
      if (x.isSin()) {
        return F.Plus(F.Times(F.Sin(v), F.Cos(d)), F.Times(F.Cos(v), F.Sin(d)));
      }
      if (x.isCos()) {
        return F.Subtract(F.Times(F.Cos(v), F.Cos(d)), F.Times(F.Sin(v), F.Sin(d)));
      }
      if (x.isAST(S.Sinh, 2)) {
        return F.Plus(F.Times(F.Sinh(v), F.Cosh(d)), F.Times(F.Cosh(v), F.Sinh(d)));
      }
      return F.Plus(F.Times(F.Cosh(v), F.Cosh(d)), F.Times(F.Sinh(v), F.Sinh(d)));
    });
    return changed[0] ? engine.evaluate(result) : F.NIL;
  }

  /**
   * The transform of <code>DiracDelta(c*t)</code>, <code>BesselJ(n, a*t)</code> or
   * <code>BesselI(n, a*t)</code> for an order <code>n &gt; -1</code>, or {@link F#NIL}.
   *
   * <p>
   * The transform's integral starts at the origin and takes all of an impulse there:
   * <code>DiracDelta(t)</code> is <code>1</code>, where the integral reached from the definition
   * gave <code>HeavisideTheta(0)</code>.
   */
  private static IExpr laplaceTransformOfSpecialFunction(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    if (a1.isAST(S.DiracDelta, 2)) {
      IExpr c = engine.evaluate(F.D(a1.first(), t));
      if (c.isFree(t) && !c.isZero()
          && engine.evaluate(F.Subtract(a1.first(), F.Times(c, t))).isZero()) {
        return engine.evaluate(F.Divide(F.C1, F.Abs(c)));
      }
      return F.NIL;
    }
    boolean besselJ = a1.isAST(S.BesselJ, 3);
    if (!besselJ && !a1.isAST(S.BesselI, 3)) {
      return F.NIL;
    }
    IExpr n = a1.first();
    IExpr a = engine.evaluate(F.D(a1.second(), t));
    if (!n.isFree(t) || !a.isFree(t) || a.isZero()
        || !engine.evaluate(F.Subtract(a1.second(), F.Times(a, t))).isZero()
        || !engine.evaluate(F.Greater(n, F.CN1)).isTrue()) {
      return F.NIL;
    }
    IExpr root = besselJ ? F.Sqrt(F.Plus(F.Sqr(s), F.Sqr(a)))
        : F.Sqrt(F.Subtract(F.Sqr(s), F.Sqr(a)));
    IExpr difference = besselJ ? F.Subtract(root, s) : F.Subtract(s, root);
    return engine.evaluate(
        F.Divide(F.Power(difference, n), F.Times(F.Power(a, n), root)));
  }

  /** Whether <code>expr</code> is a unit step in <code>t</code>. */
  private static boolean isStep(IExpr expr, IExpr t) {
    return (expr.isAST(S.UnitStep, 2) || expr.isAST(S.HeavisideTheta, 2)) && !expr.isFree(t);
  }

  /**
   * <code>Piecewise</code> rewritten as a sum of steps, for pieces which hold on intervals of
   * <code>t</code> and a default of zero.
   *
   * @return {@link F#NIL} for any other <code>Piecewise</code>
   */
  private static IExpr piecewiseAsSteps(IAST piecewise, IExpr t, EvalEngine engine) {
    if (piecewise.argSize() < 1 || !piecewise.arg1().isList()) {
      return F.NIL;
    }
    IExpr otherwise = piecewise.argSize() >= 2 ? piecewise.arg2() : F.C0;
    if (!otherwise.isZero()) {
      return F.NIL;
    }
    IAST pieces = (IAST) piecewise.arg1();
    IASTAppendable sum = F.PlusAlloc(pieces.argSize());
    IExpr previousHi = F.CNInfinity;
    for (int i = 1; i <= pieces.argSize(); i++) {
      IExpr piece = pieces.get(i);
      if (!piece.isList() || ((IAST) piece).argSize() != 2) {
        return F.NIL;
      }
      IExpr value = ((IAST) piece).arg1();
      IExpr[] bounds = intervalOf(((IAST) piece).arg2(), t);
      if (bounds == null) {
        return F.NIL;
      }
      // The first piece whose condition holds is the one which applies, so pieces which overlap
      // would count twice here. Those are declined: the pieces have to follow one another.
      if (!engine.evaluate(F.GreaterEqual(bounds[0], previousHi)).isTrue()) {
        return F.NIL;
      }
      previousHi = bounds[1];
      IExpr on = F.UnitStep(F.Subtract(t, bounds[0]));
      IExpr window = bounds[1].isInfinity() ? on
          : F.Subtract(on, F.UnitStep(F.Subtract(t, bounds[1])));
      sum.append(F.Times(value, window));
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /**
   * The interval <code>{lo, hi}</code> a condition on <code>t</code> describes, with
   * <code>hi</code> possibly <code>Infinity</code>, or <code>null</code>. Whether an end is open
   * does not matter to an integral.
   */
  private static IExpr[] intervalOf(IExpr condition, IExpr t) {
    IExpr lo = F.CNInfinity;
    IExpr hi = F.CInfinity;
    IAST parts;
    if (condition.isAST(S.And)) {
      parts = (IAST) condition;
    } else {
      parts = F.List(condition);
    }
    for (int i = 1; i <= parts.argSize(); i++) {
      IExpr part = parts.get(i);
      if (part.isAST(S.Inequality) && ((IAST) part).argSize() == 5
          && ((IAST) part).arg3().equals(t)) {
        IAST inequality = (IAST) part;
        if (!isLess(inequality.arg2()) || !isLess(inequality.get(4))) {
          return null;
        }
        lo = inequality.arg1();
        hi = inequality.get(5);
      } else if (part.isAST3() && (isLess(part.head()) || isGreater(part.head()))
          && part.second().equals(t)) {
        // a chain: 0 <= t <= 1 is LessEqual(0, t, 1), and 1 > t > 0 is Greater(1, t, 0)
        IAST chain = (IAST) part;
        if (!chain.arg1().isFree(t) || !chain.arg3().isFree(t)) {
          return null;
        }
        boolean less = isLess(chain.head());
        lo = less ? chain.arg1() : chain.arg3();
        hi = less ? chain.arg3() : chain.arg1();
      } else if (part.isAST2() && (isLess(part.head()) || isGreater(part.head()))) {
        IExpr left = part.first();
        IExpr right = part.second();
        boolean less = isLess(part.head());
        if (left.equals(t) && right.isFree(t)) {
          if (less) {
            hi = right;
          } else {
            lo = right;
          }
        } else if (right.equals(t) && left.isFree(t)) {
          if (less) {
            lo = left;
          } else {
            hi = left;
          }
        } else {
          return null;
        }
      } else {
        return null;
      }
    }
    if (!lo.isFree(t) || !hi.isFree(t) || lo.isNegativeInfinity()) {
      return null;
    }
    return new IExpr[] {lo, hi};
  }

  private static boolean isLess(IExpr head) {
    return head == S.Less || head == S.LessEqual;
  }

  private static boolean isGreater(IExpr head) {
    return head == S.Greater || head == S.GreaterEqual;
  }

  private IExpr laplaceTransformTimes(EvalEngine engine, IExpr t, IExpr s, IAST arg1) {
    IAST timesAST = arg1;
    IASTAppendable result = F.TimesAlloc(timesAST.size());
    IASTAppendable rest = F.TimesAlloc(timesAST.size());
    arg1.filter(result, rest, x -> x.isFree(t));
    if (result.size() > 1) {
      return F.Times(result.oneIdentity1(), F.LaplaceTransform(rest, t, s));
    }
    int indexOfPower = timesAST.indexOf(//
        x -> x.equals(t)//
            || (x.isPower() //
                && x.base().equals(t)//
                && x.exponent().isInteger() //
                && x.exponent().isPositive()));
    if (indexOfPower > 0) {
      IExpr temp = timesAST.get(indexOfPower);
      IInteger n;
      if (temp.isPower()) {
        n = (IInteger) temp.exponent();
      } else {
        n = F.C1;
      }
      IASTMutable r = timesAST.removeAtCopy(indexOfPower);
      // LaplaceTransform(r_ * t_ ^n_, t_, s_Symbol) := (-1)^n * D(LaplaceTransform(r, t, s),
      // {s,n}) /; FreeQ({n,s}, t) && n>0
      // the transform at s+c, the exponential shift, is differentiated in s
      IExpr sVariable = shiftedVariable(s);
      if (sVariable.isPresent()) {
        temp = engine.evaluate(F.D(F.LaplaceTransform(r, t, s),
            n.isOne() ? sVariable : F.List(sVariable, n)));
        if (temp.isAST()) {
          IAST derivedLaplaceTransform = (IAST) temp;
          if (derivedLaplaceTransform
              .isFree(x -> x.isFunctionID(ID.D, ID.Derivative, ID.LaplaceTransform), true)
              || hasUnspecifiedFunction(r, t)) {
            return F.Times(F.Power(-1, n), derivedLaplaceTransform);
          }
        }
      }
    }
    // Division-by-t rule: L{f(t)/t} = Integrate(F(u), {u, s, Infinity})
    // Match t^(-1) or t^(-n) factor for negative integer exponent
    int indexOfNegPower = timesAST.indexOf(x -> (x.isPower() && x.base().equals(t)
        && x.exponent().isInteger() && x.exponent().isNegative()));
    if (indexOfNegPower > 0) {
      IExpr negPowFactor = timesAST.get(indexOfNegPower);
      IInteger negN = (IInteger) negPowFactor.exponent(); // e.g. -1, -2
      IInteger posN = negN.negate();
      IASTMutable remainder = timesAST.removeAtCopy(indexOfNegPower);
      // L{f(t)/t^n} = repeated integration: ∫_s^∞ ... ∫_s^∞ F(u) du (n times)
      // For n=1: Integrate(LaplaceTransform(remainder, t, u$), {u$, s, Infinity})
      if (posN.isOne()) {
        ISymbol u = F.Dummy("u");
        IExpr innerLT = engine.evaluate(F.LaplaceTransform(remainder, t, u));
        if (!innerLT.has(S.LaplaceTransform)) {
          IExpr temp = engine.evaluate(F.Integrate(innerLT, F.list(u, s, F.CInfinity)));
          if (!temp.has(S.Integrate)) {
            return temp;
          }
        } else if (hasUnspecifiedFunction(remainder, t)) {
          // the integral of the transform of an unspecified function stays
          return F.Integrate(innerLT, F.list(u, s, F.CInfinity));
        }
      }
    }
    return F.NIL;
  }

  /**
   * A symbol <code>sigma</code> of a transform variable <code>s == sigma + c</code> with
   * <code>c</code> free of <code>sigma</code>, as the exponential shift writes it. The transform
   * depends on <code>s</code> only, so the derivative in any such symbol is the derivative in
   * <code>s</code>; of several symbols the last one is taken.
   *
   * @return {@link F#NIL} if <code>s</code> has no such form
   */
  @AllowNIL
  private static IExpr shiftedVariable(IExpr s) {
    if (s.isSymbol()) {
      return s;
    }
    if (s.isPlus()) {
      IExpr symbol = F.NIL;
      for (IExpr term : (IAST) s) {
        if (term.isSymbol() && !term.isConstantAttribute()) {
          symbol = term;
        }
      }
      final IExpr sigma = symbol;
      if (sigma.isPresent()
          && ((IAST) s).forAll(term -> term == sigma || term.isFree(sigma))) {
        return sigma;
      }
    }
    return F.NIL;
  }

  /**
   * <code>true</code> if <code>expr</code> contains a call in <code>t</code> of a function without
   * definitions, or of a derivative of one: its transform stays, and the operational rules write
   * the transform of <code>expr</code> with it.
   */
  static boolean hasUnspecifiedFunction(IExpr expr, IExpr t) {
    return expr.has(x -> unspecifiedFunction(x, t).isPresent(), true);
  }

  /**
   * The function symbol <code>f</code> of a call <code>f(u)</code> or
   * <code>Derivative(n)[f](u)</code> with <code>t</code> in <code>u</code>, where <code>f</code>
   * has no definitions.
   *
   * @return {@link F#NIL} if <code>x</code> is no such call
   */
  @AllowNIL
  private static IExpr unspecifiedFunction(IExpr x, IExpr t) {
    if (!x.isAST() || x.isFree(t)) {
      return F.NIL;
    }
    IExpr head = x.head();
    if (head.isAST1() && head.head().isAST(S.Derivative)) {
      head = head.first();
    }
    if (head.isSymbol() && !head.isBuiltInSymbol()) {
      ISymbol symbol = (ISymbol) head;
      if (!symbol.hasAssignedSymbolValue() && symbol.getRulesData() == null) {
        return symbol;
      }
    }
    return F.NIL;
  }

  /**
   * The transform of a call <code>f(a*t)</code> (or of a derivative of <code>f</code>) of a
   * function <code>f</code> without definitions, with <code>a</code> free of <code>t</code>:
   * <code>LaplaceTransform(f(t), t, s/a)/a</code>.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such call
   */
  @AllowNIL
  private static IExpr laplaceTransformOfScaledArgument(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    if (!a1.isAST1() || unspecifiedFunction(a1, t).isNIL()) {
      return F.NIL;
    }
    IExpr argument = a1.first();
    IExpr a = engine.evaluate(F.Divide(argument, t));
    if (!a.isFree(t) || a.isOne() || a.isZero()
        || (a.isNumber() && !a.isPositive())) {
      return F.NIL;
    }
    // also for Derivative(n)[f](a*t), the derivative of f at a*t
    IAST call = ((IAST) a1).setAtCopy(1, t);
    return engine.evaluate(
        F.Divide(F.LaplaceTransform(call, t, F.Divide(s, a)), a));
  }

  /** The functions which the staircase method writes with <code>Floor</code>. */
  private static final java.util.Set<IExpr> STAIRCASE_HEADS = java.util.Set.of(S.Floor,
      S.Ceiling, S.Round, S.IntegerPart, S.FractionalPart, S.Mod, S.SawtoothWave, S.SquareWave,
      S.TriangleWave);

  /**
   * The transform of a function built with <code>Floor(c*t+d)</code> and the functions
   * of {@link #STAIRCASE_HEADS} written with it, where every <code>c &gt; 0</code> and
   * <code>d</code> is rational, and which is a polynomial in <code>t</code> and the floors
   * otherwise. With the common period <code>T</code> of the floors, <code>t == k*T + tau</code>
   * splits the integral into the pieces of one period, on which every floor is <code>c*T*k</code>
   * plus a constant, and the sums <code>Sum(k^m*z^k, {k, 0, Infinity})</code> with
   * <code>z == E^(-s*T)</code>. A periodic function is the case without powers of <code>k</code>,
   * a staircase like <code>Floor(t)</code> one with them.
   *
   * @return {@link F#NIL} if <code>a1</code> is no such function
   */
  @AllowNIL
  private static IExpr laplaceTransformOfStaircase(IExpr a1, IExpr t, IExpr s,
      EvalEngine engine) {
    if (!t.isSymbol() || a1.isFree(x -> x.isAST() && STAIRCASE_HEADS.contains(x.head()), true)) {
      return F.NIL;
    }
    IExpr floors = toFloors(a1, t, engine);
    if (floors.isNIL()) {
      return F.NIL;
    }
    IExpr scaled = laplaceTransformOfScaledStaircase(a1, floors, t, s, engine);
    if (scaled.isPresent()) {
      return scaled;
    }
    // the floors and their linear arguments {atom, c, d, sign}: the atom is
    // sign*Floor(c*t+d) with c > 0, a Ceiling(u) of negative slope is -Floor(-u)
    java.util.List<IExpr[]> floorTerms = new java.util.ArrayList<IExpr[]>();
    boolean[] valid = {true};
    F.subst(floors, x -> {
      if ((x.isAST(S.Floor, 2) || x.isAST(S.Ceiling, 2)) && !x.isFree(t)) {
        IExpr u = x.first();
        IExpr c = engine.evaluate(F.Coefficient(u, t, F.C1));
        IExpr d = engine.evaluate(F.Coefficient(u, t, F.C0));
        IExpr sign = F.C1;
        if (x.isAST(S.Ceiling, 2)) {
          c = engine.evaluate(F.Negate(c));
          d = engine.evaluate(F.Negate(d));
          sign = F.CN1;
        }
        if (!c.isRational() || !c.isPositive() || !d.isRational()
            || !engine.evaluate(F.Subtract(u, F.Times(sign, F.Plus(F.Times(c, t), d))))
                .isZero()) {
          valid[0] = false;
        } else if (floorTerms.stream().noneMatch(f -> f[0].equals(x))) {
          floorTerms.add(new IExpr[] {x, c, d, sign});
        }
        return x;
      }
      return F.NIL;
    });
    if (!valid[0] || floorTerms.isEmpty()) {
      return F.NIL;
    }
    // a polynomial in t and the floors
    IASTAppendable polynomialVariables = F.ListAlloc(floorTerms.size() + 1);
    polynomialVariables.append(t);
    IExpr withSymbols = floors;
    for (IExpr[] f : floorTerms) {
      ISymbol symbol = F.Dummy("f");
      withSymbols = F.subst(withSymbols, f[0], symbol);
      polynomialVariables.append(symbol);
    }
    if (!withSymbols.isPolynomial(polynomialVariables)) {
      return F.NIL;
    }
    // T with c*T an integer for every c
    org.matheclipse.core.interfaces.IInteger numeratorGCD = F.C0;
    org.matheclipse.core.interfaces.IInteger denominatorLCM = F.C1;
    for (IExpr[] f : floorTerms) {
      org.matheclipse.core.interfaces.IRational c = (org.matheclipse.core.interfaces.IRational) f[1];
      numeratorGCD = numeratorGCD.gcd(c.numerator());
      denominatorLCM = denominatorLCM.lcm(c.denominator());
    }
    final IExpr period = F.QQ(denominatorLCM, numeratorGCD);
    // the points in [0, T) where a floor jumps
    java.util.TreeSet<IExpr> cuts = new java.util.TreeSet<IExpr>();
    cuts.add(F.C0);
    cuts.add(period);
    for (IExpr[] f : floorTerms) {
      IExpr c = f[1];
      IExpr d = f[2];
      // tau == (m - d)/c for the integers m in (d, c*T + d)
      IExpr first = engine.evaluate(F.Floor(d));
      IExpr last = engine.evaluate(F.Plus(F.Times(c, period), d));
      for (IExpr m = engine.evaluate(F.Plus(first, F.C1)); engine.evaluate(F.Less(m, last))
          .isTrue(); m = engine.evaluate(F.Plus(m, F.C1))) {
        engine.checkTimeLimit();
        cuts.add(engine.evaluate(F.Divide(F.Subtract(m, d), c)));
        if (cuts.size() > 64) {
          return F.NIL;
        }
      }
    }
    final ISymbol k = F.Dummy("k");
    final ISymbol tau = F.Dummy("tau");
    // the integral over one period of the terms k^m
    java.util.Map<Integer, IASTAppendable> integrals = new java.util.TreeMap<Integer, IASTAppendable>();
    IExpr[] points = cuts.toArray(new IExpr[0]);
    for (int j = 0; j + 1 < points.length; j++) {
      IExpr lo = points[j];
      IExpr hi = points[j + 1];
      IExpr mid = engine.evaluate(F.Divide(F.Plus(lo, hi), F.C2));
      IExpr piece = floors;
      for (IExpr[] f : floorTerms) {
        IExpr value = engine.evaluate(F.Floor(F.Plus(F.Times(f[1], mid), f[2])));
        piece = F.subst(piece, f[0],
            F.Times(f[3], F.Plus(F.Times(f[1], period, k), value)));
      }
      piece = engine.evaluate(F.Expand(F.subst(piece, t, F.Plus(F.Times(k, period), tau))));
      IExpr coefficients = engine.evaluate(F.CoefficientList(piece, k));
      if (!coefficients.isList()) {
        return F.NIL;
      }
      for (int m = 1; m <= coefficients.argSize(); m++) {
        IExpr q = coefficients.get(m);
        if (q.isZero()) {
          continue;
        }
        IExpr integral = engine.evaluate(F.Integrate(
            F.Times(q, F.Exp(F.Times(F.CN1, s, tau))), F.list(tau, lo, hi)));
        if (integral.has(S.Integrate, true)) {
          return F.NIL;
        }
        integrals.computeIfAbsent(m - 1, key -> F.PlusAlloc(8)).append(integral);
      }
    }
    // Sum(k^m*z^k, {k,0,Infinity}) with z == E^(-s*T): (z*D(#, z))^m applied to 1/(1-z)
    final ISymbol z = F.Dummy("z");
    IExpr powerSum = F.Power(F.Subtract(F.C1, z), F.CN1);
    IASTAppendable result = F.PlusAlloc(integrals.size());
    int order = 0;
    for (java.util.Map.Entry<Integer, IASTAppendable> entry : integrals.entrySet()) {
      while (order < entry.getKey()) {
        powerSum = engine.evaluate(F.Together(F.Times(z, F.D(powerSum, z))));
        order++;
      }
      result.append(F.Times(entry.getValue().oneIdentity0(), powerSum));
    }
    IExpr transform = F.subst(result.oneIdentity0(), z, F.Exp(F.Times(F.CN1, s, period)));
    transform = engine.evaluate(F.Together(transform));
    // a rational function in w == E^(s/n): cancelled there
    org.matheclipse.core.interfaces.IInteger n = denominatorLCM;
    for (IExpr cut : points) {
      n = n.lcm(((org.matheclipse.core.interfaces.IRational) cut).denominator());
    }
    final IExpr nExpr = n;
    final ISymbol w = F.Dummy("w");
    IExpr inW = F.subst(transform, x -> {
      if (x.isPower() && x.base().isE()) {
        IExpr c = engine.evaluate(F.Divide(x.exponent(), s));
        if (c.isRational()) {
          return F.Power(w, engine.evaluate(F.Times(c, nExpr)));
        }
      }
      return F.NIL;
    });
    if (inW.has(x -> x.isPower() && x.base().isE() && !x.isFree(s), true)) {
      return transform;
    }
    IExpr cancelled = engine.evaluate(F.Cancel(F.Together(inW)));
    return engine.evaluate(F.subst(cancelled, w, F.Exp(F.Divide(s, nExpr))));
  }

  /**
   * The transform of a staircase function whose floors <code>Floor(c*t+d)</code> have slopes
   * <code>c</code> which are rational multiples of one irrational number <code>r &gt; 0</code>:
   * <code>LaplaceTransform(f(t/r), t, s/r)/r</code> with rational slopes.
   *
   * @return {@link F#NIL} if every slope is rational or the slopes have no such common factor
   */
  @AllowNIL
  private static IExpr laplaceTransformOfScaledStaircase(IExpr a1, IExpr floors, IExpr t,
      IExpr s, EvalEngine engine) {
    java.util.List<IExpr> slopes = floorSlopes(floors, t, engine);
    IExpr r = F.NIL;
    for (IExpr c : slopes) {
      if (!c.isRational()) {
        r = c;
        break;
      }
    }
    if (r.isNIL() || !r.isRealResult() || !engine.evaluate(F.Positive(r)).isTrue()) {
      return F.NIL;
    }
    final IExpr factor = r;
    if (!slopes.stream()
        .allMatch(c -> engine.evaluate(F.Divide(c, factor)).isRational())) {
      return F.NIL;
    }
    IExpr substituted = engine.evaluate(F.subst(a1, t, F.Divide(t, r)));
    return engine.evaluate(F.Divide(F.LaplaceTransform(substituted, t, F.Divide(s, r)), r));
  }

  /**
   * The slopes of the floors of <code>floors</code>, of a <code>Ceiling(u)</code> the slope of
   * <code>Floor(-u)</code>.
   */
  private static java.util.List<IExpr> floorSlopes(IExpr floors, IExpr t, EvalEngine engine) {
    java.util.List<IExpr> slopes = new java.util.ArrayList<IExpr>();
    F.subst(floors, x -> {
      if ((x.isAST(S.Floor, 2) || x.isAST(S.Ceiling, 2)) && !x.isFree(t)) {
        IExpr c = engine.evaluate(F.Coefficient(x.first(), t, F.C1));
        slopes.add(x.isAST(S.Ceiling, 2) ? engine.evaluate(F.Negate(c)) : c);
        return x;
      }
      return F.NIL;
    });
    return slopes;
  }

  /**
   * <code>expr</code> with the functions of {@link #STAIRCASE_HEADS} of a linear argument
   * <code>u == c*t + d</code> written with <code>Floor(c*t+d)</code>, <code>c &gt; 0</code>, or
   * with <code>Ceiling(c*t+d) == -Floor(-c*t-d)</code>, <code>c &lt; 0</code>; equal for
   * <code>t &gt; 0</code> but at the jumps, which the integral does not see.
   * <code>IntegerPart</code> and <code>FractionalPart</code> need <code>d &gt;= 0</code>, where they
   * agree with the floor.
   *
   * @return {@link F#NIL} if one of them has another argument
   */
  @AllowNIL
  private static IExpr toFloors(IExpr expr, IExpr t, EvalEngine engine) {
    boolean[] valid = {true};
    IExpr result = F.subst(expr, x -> {
      if (!valid[0] || !x.isAST() || x.isFree(t) || !STAIRCASE_HEADS.contains(x.head())) {
        return F.NIL;
      }
      IExpr u = x.first();
      if (x.isAST(S.Floor, 2) || x.isAST(S.Ceiling, 2)) {
        IExpr slope = engine.evaluate(F.Coefficient(u, t, F.C1));
        if (slope.isNegativeResult()) {
          // a Ceiling of negative slope is a floor -Floor(-u); Floor(u) == Ceiling(u)-1 but at the
          // jumps
          return x.isAST(S.Floor, 2) ? F.Subtract(F.Ceiling(u), F.C1) : F.NIL;
        }
        if (x.isAST(S.Floor, 2)) {
          return F.NIL;
        }
        return F.Plus(F.Floor(u), F.C1);
      }
      if (x.isAST(S.Mod, 3)) {
        IExpr m = x.second();
        if (!m.isRational() || !m.isPositive()) {
          valid[0] = false;
          return F.NIL;
        }
        // u - m*Floor(u/m)
        IExpr inner = toFloors(u, t, engine);
        if (inner.isNIL()) {
          valid[0] = false;
          return F.NIL;
        }
        return F.Subtract(inner, F.Times(m, F.Floor(F.Divide(inner, m))));
      }
      if (!x.isAST1()) {
        valid[0] = false;
        return F.NIL;
      }
      IExpr d = engine.evaluate(F.Coefficient(u, t, F.C0));
      int id = x.headID();
      if (!d.isRational()
          || (d.isNegative() && (id == ID.IntegerPart || id == ID.FractionalPart))) {
        valid[0] = false;
        return F.NIL;
      }
      switch (id) {
        case ID.Round:
          return F.Floor(F.Plus(u, F.C1D2));
        case ID.IntegerPart:
          return F.Floor(u);
        case ID.FractionalPart:
        case ID.SawtoothWave:
          return F.Subtract(u, F.Floor(u));
        case ID.SquareWave:
          // 1 on the first half of a period, -1 on the second
          return F.Plus(F.C1, F.Times(F.CN2, F.Floor(F.Times(F.C2, u))),
              F.Times(F.C4, F.Floor(u)));
        case ID.TriangleWave: {
          // f == u - Floor(u): 4*f, 2-4*f, 4*f-4 on the quarters 1, 2-3, 4 of a period
          IExpr f = F.Subtract(u, F.Floor(u));
          IExpr fromFirstQuarter = F.Subtract(F.Floor(F.Plus(u, F.C3D4)), F.Floor(u));
          IExpr fromLastQuarter = F.Subtract(F.Floor(F.Plus(u, F.C1D4)), F.Floor(u));
          return F.Plus(F.Times(F.C4, f),
              F.Times(F.Subtract(F.C2, F.Times(F.C8, f)), fromFirstQuarter),
              F.Times(F.Plus(F.ZZ(-6), F.Times(F.C8, f)), fromLastQuarter));
        }
        default:
          valid[0] = false;
          return F.NIL;
      }
    });
    return valid[0] ? engine.evaluate(result) : F.NIL;
  }

  /**
   * Laplace Transform.
   * 
   * @param function function to perform the Laplace transform to.
   * @param s Frequency at which to evaluate the transform.
   * @return {@code L{y(t} = Y(s)} evaluated at s.
   */
  private static double laplaceTransform(UnaryNumerical function, double s) {
    final int DefaultIntegralN = 5000;
    double du = 0.5 / DefaultIntegralN;
    double y = -function.valueLimit(0.0) / 2.0;
    double u = 0.0;
    double limit = 1.0 - Config.SPECIAL_FUNCTIONS_TOLERANCE;
    while (u < limit) {
      u += du;
      double powU = Math.pow(u, s - 1);
      y += (powU + powU) * function.valueLimit(-Math.log(u));
      u += du;
      powU = Math.pow(u, s - 1);
      y += powU * function.valueLimit(-Math.log(u));
    }
    return 2.0 * y * du / 3.0;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_INFINITY;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, defaultOptions());
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }
}
