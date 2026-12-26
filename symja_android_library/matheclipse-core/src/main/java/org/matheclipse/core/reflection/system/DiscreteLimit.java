package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <p>
 * Implementation of the <code>DiscreteLimit</code> function.
 * </p>
 *
 * <p>
 * <code>DiscreteLimit(f, n -> Infinity)</code> gives the limit of the sequence <code>f</code> as
 * the <b>integer</b> variable <code>n</code> tends to infinity. <code>-Infinity</code> is allowed
 * as well; every other limit point is rejected with the <code>dlim</code> message, because a
 * sequence has no interesting limit at a finite point.
 * </p>
 *
 * <p>
 * The multivariate forms <code>DiscreteLimit(f, {k1 -> Infinity, ..., kn -> Infinity})</code> and
 * <code>DiscreteLimit(f, {k1, ..., kn} -> {Infinity, ..., Infinity})</code> are computed as
 * <i>iterated</i> limits in the given order (with a retry in the reverse order), which agrees with
 * the nested limit for separable sequences.
 * </p>
 *
 * <p>
 * The bulk of the work is delegated to {@link Limit}. Two rewrites are applied first that are only
 * valid because the limit variable runs through the integers, and that a continuous limit therefore
 * has to answer with <code>Indeterminate</code>:
 * </p>
 * <ul>
 * <li>integer-periodic trigonometric arguments collapse: <code>Sin(k*Pi*n) -> 0</code>,
 * <code>Cos(k*Pi*n) -> 1</code> for even <code>k</code> and <code>-> (-1)^n</code> for odd
 * <code>k</code>;</li>
 * <li>a product containing a bounded oscillating factor like <code>(-1)^n</code> tends to
 * <code>0</code> if the remaining factors do, and oscillates (<code>Indeterminate</code>)
 * otherwise.</li>
 * </ul>
 */
public class DiscreteLimit extends AbstractFunctionEvaluator {

  public DiscreteLimit() {}

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {
    if (ast.isAST3() && !ast.arg3().isRuleAST() && !ast.arg3().isListOfRules()) {
      // Options expected (instead of `1`) beyond position `2` in `3`.
      return Errors.printNonOption(S.DiscreteLimit, ast, 3, 2, engine);
    }
    List<IAST> limitSpecs = limitSpecifications(ast, engine);
    if (limitSpecs == null) {
      return F.NIL;
    }
    for (int i = 0; i < limitSpecs.size(); i++) {
      IExpr limitPoint = limitSpecs.get(i).arg2();
      if (!limitPoint.isInfinity() && !limitPoint.isNegativeInfinity()) {
        // The limit point `1` in `2` should be Infinity or -Infinity.
        return Errors.printMessage(S.DiscreteLimit, "dlim", F.List(limitPoint, ast), engine);
      }
    }

    IExpr result = iteratedLimit(ast.arg1(), limitSpecs, engine);
    if (result.isNIL() && limitSpecs.size() > 1) {
      // The iterated limit is computed one variable at a time, so a factor that only the *other*
      // variable resolves can block the first order. Separable sequences give the same answer in
      // either order, so a single reversed retry is cheap and never changes a resolved result.
      List<IAST> reversed = new ArrayList<IAST>(limitSpecs);
      java.util.Collections.reverse(reversed);
      result = iteratedLimit(ast.arg1(), reversed, engine);
    }
    return result;
  }

  /**
   * Normalize the second argument of <code>DiscreteLimit</code> into a list of
   * <code>variable -> limitPoint</code> rules.
   *
   * @return <code>null</code> if the specification is not valid; the appropriate message has been
   *         printed in that case
   */
  private static List<IAST> limitSpecifications(final IAST ast, final EvalEngine engine) {
    IExpr arg2 = ast.arg2();
    List<IAST> result = new ArrayList<IAST>();
    if (arg2.isRuleAST()) {
      IExpr lhs = arg2.first();
      IExpr rhs = arg2.second();
      if (lhs.isList()) {
        // DiscreteLimit(f, {k1, ..., kn} -> {p1, ..., pn})
        IAST variables = (IAST) lhs;
        if (!rhs.isList() || ((IAST) rhs).size() != variables.size()) {
          // Limit specification `1` is not of the form x->x0.
          Errors.printMessage(S.DiscreteLimit, "lim", F.List(arg2), engine);
          return null;
        }
        IAST points = (IAST) rhs;
        for (int i = 1; i < variables.size(); i++) {
          if (!addSpecification(result, variables.get(i), points.get(i), arg2, engine)) {
            return null;
          }
        }
        return result;
      }
      if (!addSpecification(result, lhs, rhs, arg2, engine)) {
        return null;
      }
      return result;
    }
    if (arg2.isList()) {
      // DiscreteLimit(f, {k1 -> p1, ..., kn -> pn})
      IAST list = (IAST) arg2;
      if (list.argSize() == 0) {
        // Limit specification `1` is not of the form x->x0.
        Errors.printMessage(S.DiscreteLimit, "lim", F.List(arg2), engine);
        return null;
      }
      for (int i = 1; i < list.size(); i++) {
        IExpr rule = list.get(i);
        if (!rule.isRuleAST()) {
          // Limit specification `1` is not of the form x->x0.
          Errors.printMessage(S.DiscreteLimit, "lim", F.List(rule), engine);
          return null;
        }
        if (!addSpecification(result, rule.first(), rule.second(), rule, engine)) {
          return null;
        }
      }
      return result;
    }
    // Limit specification `1` is not of the form x->x0.
    Errors.printMessage(S.DiscreteLimit, "lim", F.List(arg2), engine);
    return null;
  }

  private static boolean addSpecification(List<IAST> specifications, IExpr variable, IExpr point,
      IExpr specification, EvalEngine engine) {
    if (!variable.isSymbol()) {
      // `1` is not a valid variable.
      Errors.printMessage(S.DiscreteLimit, "ivar", F.List(specification), engine);
      return false;
    }
    specifications.add(F.Rule(variable, point));
    return true;
  }

  /**
   * Compute the limits one variable after the other, in the given order.
   *
   * @return {@link F#NIL} if one of the steps couldn't be resolved
   */
  private static IExpr iteratedLimit(IExpr expr, List<IAST> limitSpecs, EvalEngine engine) {
    IExpr result = expr;
    for (int i = 0; i < limitSpecs.size(); i++) {
      ISymbol variable = (ISymbol) limitSpecs.get(i).arg1();
      IExpr limitPoint = limitSpecs.get(i).arg2();
      if (result.isFree(variable, true)) {
        continue;
      }
      IExpr step = singleLimit(result, variable, limitPoint, engine);
      if (step.isNIL()) {
        return F.NIL;
      }
      result = step;
    }
    return result;
  }

  /**
   * Compute <code>DiscreteLimit(expr, variable -> limitPoint)</code> for a single integer variable.
   *
   * @return {@link F#NIL} if the limit couldn't be determined
   */
  private static IExpr singleLimit(IExpr expr, ISymbol variable, IExpr limitPoint,
      EvalEngine engine) {
    IExpr sequence = rewriteIntegerPeriodic(expr, variable, engine).orElse(expr);

    IExpr oscillating = oscillatingLimit(sequence, variable, limitPoint, engine);
    if (oscillating.isPresent()) {
      return oscillating;
    }

    IExpr periodic = residueClassLimit(sequence, variable, limitPoint, engine);
    if (periodic.isPresent()) {
      return periodic;
    }

    IExpr result = engine.evaluate(F.Limit(sequence, F.Rule(variable, limitPoint)));
    if (result.isNIL() || !result.isFree(S.Limit, true)) {
      // an unevaluated Limit(...) in the result means "not resolved" - leave the whole
      // DiscreteLimit(...) unevaluated instead of adopting a half-answer
      return F.NIL;
    }
    if (result.isIndeterminate()
        && sequence.has(x -> trigPeriod(x, variable, engine).isPresent()
            || hasUndecidedPhase(x, variable, engine), false)) {
      // more residue classes than are tried, or another multiple of Pi: the sequence may be
      // constant on the integers
      return F.NIL;
    }
    return result;
  }

  /**
   * The limit of a sequence with <code>Mod(a*n+b, m)</code> or a trigonometric function of
   * <code>r*Pi*n^k+g(n)</code> with a rational <code>r</code>: on every residue class of
   * <code>n</code> the first is constant, and <code>r*Pi*n^k</code> can be replaced by a constant
   * in the second. The sign of a power like <code>(-1)^n</code> is constant, too. The sequence has
   * a limit if all classes have the same.
   *
   * @return {@link F#NIL} if there is no such function or a limit isn't found
   */
  private static @AllowNIL IExpr residueClassLimit(IExpr sequence, ISymbol variable,
      IExpr limitPoint, EvalEngine engine) {
    final IInteger[] period = {F.C1};
    final boolean[] isTrigonometric = {false};
    sequence.has(x -> {
      if (isModOfLinear(x, variable, engine)) {
        period[0] = period[0].lcm(((IInteger) x.second()).abs());
      } else {
        final IExpr trigPeriod = trigPeriod(x, variable, engine);
        if (trigPeriod.isPresent()) {
          isTrigonometric[0] = true;
          period[0] = period[0].lcm((IInteger) trigPeriod);
        }
      }
      return false;
    }, false);
    final Set<IExpr> negativePowers = new HashSet<>();
    sequence.has(x -> {
      if (isNegativePower(x, variable, engine)) {
        negativePowers.add(x);
      }
      return false;
    }, false);
    final boolean isPowersOnly = period[0].isOne() && !isTrigonometric[0];
    if (isPowersOnly && negativePowers.size() < 2) {
      // the signs of two powers may cancel, as in (-3)^n*(-1)^n
      return F.NIL;
    }
    if (!negativePowers.isEmpty()) {
      period[0] = period[0].lcm(F.C2);
    }
    final int classes = period[0].toIntDefault();
    // two classes with different limits decide, also if there are too many to try all
    final boolean isAll = classes >= 1 && classes <= MAX_RESIDUE_CLASSES;
    IExpr result = F.NIL;
    for (int r = 0; r < (isAll ? classes : MAX_RESIDUE_CLASSES); r++) {
      final IExpr residue = F.ZZ(r);
      IExpr onClass = engine.evaluate(F.subst(sequence, x -> {
        if (isModOfLinear(x, variable, engine)) {
          return F.subst(x, variable, residue);
        }
        if (isNegativePower(x, variable, engine)) {
          return F.Times(F.Power(F.CN1, F.subst(x.exponent(), variable, residue)),
              F.Power(x.base().negate(), x.exponent()));
        }
        return trigPeriod(x, variable, engine).isPresent()
            ? ((IAST) x).setAtCopy(1, onResidueClass(x.first(), variable, residue, engine))
            : F.NIL;
      }));
      IExpr limit = engine.evaluate(F.Limit(onClass, F.Rule(variable, limitPoint)));
      if (!limit.isFree(S.Limit, true) || limit.isIndeterminate()
          && onClass.has(x -> hasUndecidedPhase(x, variable, engine), false)) {
        return F.NIL;
      }
      if (result.isPresent() && !Limit.isSameLimit(result, limit, engine)) {
        // infinities with symbolic directions may be the same; powers with alternating signs which
        // grow, like (-3)^n, have the limit ComplexInfinity
        return hasUnknownDirection(result) || hasUnknownDirection(limit)
            || isPowersOnly && result.isDirectedInfinity() && limit.isDirectedInfinity() ? F.NIL
                : S.Indeterminate;
      }
      result = limit;
    }
    return isAll ? result : F.NIL;
  }

  /** Whether the limit is an infinity with a symbol in its direction, like <code>a*Infinity</code>. */
  private static boolean hasUnknownDirection(IExpr limit) {
    return !limit.isFree(x -> x.isDirectedInfinity(), false)
        && !limit.isFree(x -> x.isVariable(), false);
  }

  private static final int MAX_RESIDUE_CLASSES = 60;

  /**
   * A <code>p</code> for which the terms <code>r*Pi*n^k</code> in the argument of the trigonometric
   * function <code>expr</code>, with a rational <code>r</code>, grow by a multiple of
   * <code>2*Pi</code> from <code>n</code> to <code>n+p</code>.
   *
   * @return {@link F#NIL} if <code>expr</code> has no such term
   */
  private static @AllowNIL IExpr trigPeriod(IExpr expr, ISymbol variable, EvalEngine engine) {
    if (!expr.isAST1() || !expr.isTrigFunction() || expr.first().isFree(variable, true)) {
      return F.NIL;
    }
    IInteger period = F.C1;
    boolean found = false;
    for (IExpr term : terms(expr.first(), engine)) {
      final IExpr slope = piSlope(term, variable, engine);
      if (slope.isPresent()) {
        found = true;
        // a*n^k modulo the denominator only depends on n modulo the denominator
        period = period.lcm(((IRational) slope).divideBy(F.C2).denominator());
      }
    }
    return found ? period : F.NIL;
  }

  /** The <code>argument</code> with <code>r*Pi*residue^k</code> for its terms <code>r*Pi*n^k</code>. */
  private static IExpr onResidueClass(IExpr argument, ISymbol variable, IExpr residue,
      EvalEngine engine) {
    return terms(argument, engine).map(S.Plus, term -> piSlope(term, variable, engine).isPresent()
        ? F.subst(term, variable, residue)
        : term);
  }

  private static IAST terms(IExpr argument, EvalEngine engine) {
    final IExpr expanded = engine.evaluate(F.Expand(argument));
    return expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
  }

  /**
   * The rational <code>r</code> of a <code>term == r*Pi*n^k</code> with an integer
   * <code>k &gt; 0</code>, or {@link F#NIL}.
   */
  private static @AllowNIL IExpr piSlope(IExpr term, ISymbol variable, EvalEngine engine) {
    if (term.isFree(S.Pi, true) || term.isFree(variable, true)) {
      return F.NIL;
    }
    final IExpr degree = degree(term, variable, engine);
    if (!degree.isInteger() || !degree.isPositive()) {
      return F.NIL;
    }
    final IExpr slope =
        engine.evaluate(F.Divide(term, F.Times(S.Pi, F.Power(variable, degree))));
    return slope.isRational() && !slope.isZero() ? slope : F.NIL;
  }

  /** The rational <code>k</code> of a <code>term == c*n^k</code>; another expression otherwise. */
  private static IExpr degree(IExpr term, ISymbol variable, EvalEngine engine) {
    return engine.evalQuiet(F.Divide(F.Times(variable, F.D(term, variable)), term));
  }

  /**
   * Whether <code>expr</code> is a trigonometric function whose argument has a multiple of
   * <code>Pi</code> which isn't a power of <code>n</code>, like <code>Pi*n!</code> or
   * <code>Pi*Sqrt(n^2+n)</code>. Its limit for a real <code>n</code> says nothing about the
   * integers.
   */
  private static boolean hasUndecidedPhase(IExpr expr, ISymbol variable, EvalEngine engine) {
    return expr.isAST1() && expr.isTrigFunction() && !expr.first().isFree(variable, true)
        && !expr.first().isFree(S.Pi, true) && terms(expr.first(), engine)
            .exists(term -> !term.isFree(S.Pi, true) && !term.isFree(variable, true)
                && !degree(term, variable, engine).isRational());
  }

  /** Whether <code>expr</code> is <code>c^(a*n+b)</code> with integers and a negative number c. */
  private static boolean isNegativePower(IExpr expr, ISymbol variable, EvalEngine engine) {
    return expr.isPower() && expr.base().isNegative() && !expr.exponent().isFree(variable, true)
        && engine.evaluate(F.D(expr.exponent(), variable)).isInteger()
        && engine.evaluate(F.subst(expr.exponent(), variable, F.C0)).isInteger();
  }

  /** Whether <code>expr</code> is <code>Mod(a*n+b, m)</code> with integers and a positive m. */
  private static boolean isModOfLinear(IExpr expr, ISymbol variable, EvalEngine engine) {
    if (!expr.isAST(S.Mod, 3) || !expr.second().isInteger() || !expr.second().isPositive()
        || expr.first().isFree(variable, true)) {
      return false;
    }
    return engine.evaluate(F.D(expr.first(), variable)).isInteger()
        && engine.evaluate(F.subst(expr.first(), variable, F.C0)).isInteger();
  }

  /**
   * Collapse trigonometric functions whose argument is an integer multiple of <code>Pi</code> times
   * the limit variable, and powers of roots of unity with a constant value. Only valid because the limit variable runs through the integers.
   *
   * @return {@link F#NIL} if nothing was rewritten
   */
  private static IExpr rewriteIntegerPeriodic(IExpr expr, ISymbol variable, EvalEngine engine) {
    return expr.replaceAll(x -> {
      if (x.isPower() && x.base().isNumber() && !x.exponent().isFree(variable, true)) {
        return constantPower(x, variable, engine);
      }
      if (!x.isAST1() || !x.isFunctionID(ID.Sin, ID.Cos, ID.Tan)) {
        return F.NIL;
      }
      IExpr argument = x.first();
      if (argument.isFree(variable, true)) {
        return F.NIL;
      }
      // argument == factor * Pi * variable exactly, if the quotient is an integer
      IExpr factor = engine.evaluate(F.Divide(argument, F.Times(S.Pi, variable)));
      if (!factor.isInteger()) {
        return F.NIL;
      }
      switch (((org.matheclipse.core.interfaces.IBuiltInSymbol) x.head()).ordinal()) {
        case ID.Sin:
        case ID.Tan:
          return F.C0;
        case ID.Cos:
          // Cos(k*Pi*n) == ((-1)^k)^n
          return ((IInteger) factor).isEven() ? F.C1 : F.Power(F.CN1, variable);
        default:
          return F.NIL;
      }
    });
  }

  /**
   * A power <code>base^(a*n+b)</code> with <code>base^a == 1</code> is the constant
   * <code>base^b</code> for all integers <code>n</code>, like <code>(-1)^(2*n)</code>.
   */
  private static @AllowNIL IExpr constantPower(IExpr power, ISymbol variable, EvalEngine engine) {
    final IExpr slope = engine.evaluate(F.D(power.exponent(), variable));
    if (!slope.isInteger() || !engine.evaluate(F.Power(power.base(), slope)).isOne()) {
      return F.NIL;
    }
    return engine
        .evaluate(F.Power(power.base(), F.subst(power.exponent(), variable, F.C0)));
  }

  /**
   * Handle a product with a bounded oscillating factor such as <code>(-1)^n</code> or
   * <code>Cos(n)</code>: the product tends to <code>0</code> if the remaining factors do, and
   * oscillates otherwise.
   *
   * @return {@link F#NIL} if the sequence has no bounded oscillating factor, or if the remaining
   *         factors couldn't be resolved
   */
  private static IExpr oscillatingLimit(IExpr sequence, ISymbol variable, IExpr limitPoint,
      EvalEngine engine) {
    if (!sequence.isTimes()) {
      return isBoundedOscillating(sequence, variable, engine) ? S.Indeterminate : F.NIL;
    }
    IAST times = (IAST) sequence;
    IASTAppendable rest = F.TimesAlloc(times.argSize());
    boolean oscillating = false;
    for (int i = 1; i < times.size(); i++) {
      IExpr factor = times.get(i);
      if (isBoundedOscillating(factor, variable, engine)) {
        oscillating = true;
      } else {
        rest.append(factor);
      }
    }
    if (!oscillating) {
      return F.NIL;
    }
    IExpr restLimit = engine.evaluate(F.Limit(rest, F.Rule(variable, limitPoint)));
    if (restLimit.isNIL() || !restLimit.isFree(S.Limit, true)
        || restLimit.isIndeterminate()
            && rest.has(x -> trigPeriod(x, variable, engine).isPresent()
                || hasUndecidedPhase(x, variable, engine), false)) {
      // (-1)^n*Cos(Pi*n^2) is constant on the integers
      return F.NIL;
    }
    // bounded * 0 -> 0; bounded * anything else keeps oscillating
    return restLimit.isZero() ? F.C0 : S.Indeterminate;
  }

  /**
   * Test if <code>expr</code> is bounded and oscillating in the limit variable: a power with a unit
   * modulus number base like <code>(-1)^n</code>, or a sine/cosine, in both cases with an exponent
   * resp. argument that is linear in the limit variable.
   */
  private static boolean isBoundedOscillating(IExpr expr, ISymbol variable, EvalEngine engine) {
    if (expr.isFree(variable, true)) {
      return false;
    }
    if (expr.isPower()) {
      IExpr base = expr.base();
      if (!base.isNumber() || base.isZero() || !base.isFree(variable, true)) {
        return false;
      }
      if (!engine.evaluate(F.Abs(base)).isOne()) {
        return false;
      }
      return isLinear(expr.exponent(), variable, engine);
    }
    if (expr.isAST1() && expr.isFunctionID(ID.Sin, ID.Cos)) {
      return isLinear(expr.first(), variable, engine);
    }
    return false;
  }

  /**
   * Test if <code>expr</code> is a linear function of <code>variable</code> with a real rational
   * slope, i.e. if its derivative is a rational number.
   */
  private static boolean isLinear(IExpr expr, ISymbol variable, EvalEngine engine) {
    if (expr.isFree(variable, true)) {
      return false;
    }
    IExpr derivative = engine.evaluate(F.D(expr, variable));
    return derivative.isRational() && !derivative.isZero();
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // the optional third argument holds options like Method; the sequence is always handled by
    // the rewrites above and Limit
    return ARGS_2_3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.NHOLDALL);
    super.setUp(newSymbol);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
