package org.matheclipse.core.reflection.system;

import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IReal;

/**
 * Conditions of a system which no solver uses to find a solution, but which select among the
 * solutions of the equations: a membership <code>x&notin;Reals</code>, a comparison of two unknowns
 * <code>x&gt;y</code>, or the comparison of an unknown whose values depend on parameters. The
 * equations are solved without them, and they are decided at every solution.
 */
final class SolveConditions {

  private SolveConditions() {}

  /** The time limit to simplify a condition on the parameters. */
  private static final long REDUCE_MILLIS = 2000L;

  /** How far a numerical root may be away from an integer or the real axis. */
  private static final double TOLERANCE = 1.0e-9;

  /**
   * Solve the equations without the conditions which only select among their solutions.
   *
   * @param ast the call without its options
   * @param withOptions the call with its options
   * @param maxRoots the value of the option <code>MaxRoots</code>, or a number which isn't positive
   * @return the solutions with undecided conditions attached to their values, or {@link F#NIL} if
   *         there is no such condition or the equations aren't solved without it
   */
  static @AllowNIL IExpr solve(IAST ast, IAST withOptions, int maxRoots, EvalEngine engine) {
    if (ast.argSize() < 2 || !(ast.arg1().isAnd() || ast.arg1().isList())) {
      return F.NIL;
    }
    final IExpr domain = ast.argSize() >= 3 ? ast.arg3() : F.NIL;
    final IAST variables = ast.arg2().makeList();
    if (domain == S.Booleans || variables.isEmpty()
        || !variables.forAll(x -> x.isVariable() && !Solve.isDomain(x))) {
      return F.NIL;
    }
    final IAST system = (IAST) ast.arg1();
    final IAST equations = system.select(x -> x.isEqual());
    if (equations.isEmpty()) {
      return F.NIL;
    }
    final boolean parameters = new VariablesSet(equations).getVarList()
        .exists(x -> !variables.contains(x));
    final boolean domainOfAll =
        domain.isNIL() && Solve.domainOfAllVariables(system, variables).isPresent();
    // the residues are compared where the equations are solved
    final boolean modular = isModular(withOptions);
    final IASTAppendable kept = F.ast(S.And, system.argSize());
    final IASTAppendable conditions = F.ast(S.And);
    boolean memberships = false;
    for (IExpr part : system) {
      if (isMembership(part)) {
        if (!part.first().isFree(x -> variables.contains(x), true)
            && !(part.isAST(S.Element) && (domainOfAll || part.second().equals(domain)))) {
          memberships = true;
          conditions.append(part);
          continue;
        }
      } else if (!modular && isComparison(part)) {
        final long unknowns = variables.count(x -> !part.isFree(x, true));
        if (unknowns >= 2 || (unknowns == 1 && parameters)) {
          conditions.append(part);
          continue;
        }
      }
      kept.append(part);
    }
    if (conditions.isEmpty() || (!memberships && equations.argSize() < variables.argSize())) {
      return F.NIL;
    }
    final IAST call = withOptions.setAtCopy(1, kept.oneIdentity(S.True))
        .removeIf(x -> x.isRuleAST() && x.first() == S.MaxRoots);
    // without a membership the system is solved in another way if this one fails
    final IExpr solutions = memberships ? engine.evaluate(call) : engine.evalQuiet(call);
    if (!solutions.isList() || !(solutions.isEmptyList() || solutions.isListOfLists())) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : (IAST) solutions) {
      final IAST rules = (IAST) solution;
      if (!rules.isListOfRules(false) || rules.isEmpty()) {
        return F.NIL;
      }
      final IAST values = rules.map(rule -> F.Rule(rule.first(),
          rule.second().isConditionalExpression() ? rule.second().first() : rule.second()));
      if (!memberships && values.exists(
          rule -> !rule.second().isFree(x -> variables.contains(x) || x.isAST(S.C, 2), true))) {
        return F.NIL;
      }
      final IExpr condition =
          conditionAt(conditions, values, domain == S.Reals, engine);
      if (condition.isTrue()) {
        result.append(rules);
      } else if (!condition.isFalse()) {
        final IAST conditional =
            withCondition(rules, condition, equations, values, conditions, domainOfAll
                ? Solve.domainOfAllVariables(system, variables)
                : domain, engine);
        if (conditional.isPresent()) {
          result.append(conditional);
        }
      }
    }
    return maxRoots > 0 && result.argSize() > maxRoots ? result.subList(1, maxRoots + 1) : result;
  }

  private static boolean isModular(IAST withOptions) {
    return withOptions.exists(
        x -> x.isRuleAST() && x.first() == S.Modulus && !x.second().isZero());
  }

  static boolean isMembership(IExpr expr) {
    return expr.isAST(S.Element, 3) || expr.isAST(S.NotElement, 3);
  }

  private static boolean isComparison(IExpr expr) {
    return isOrdering(expr) || expr.isAST(S.Unequal, 3);
  }

  static boolean isOrdering(IExpr expr) {
    return expr.isAST(S.Less) || expr.isAST(S.LessEqual) || expr.isAST(S.Greater)
        || expr.isAST(S.GreaterEqual) || expr.isAST(S.Inequality);
  }

  /** The conjunction of the conditions at a solution, without the ones which hold. */
  private static IExpr conditionAt(IAST conditions, IAST values, boolean realParameters,
      EvalEngine engine) {
    final IASTAppendable undecided = F.ast(S.And);
    for (IExpr condition : conditions) {
      IExpr decided = decide(F.subst(condition, values), engine);
      if (isOrdering(decided) && isFalseForEveryParameter(decided, realParameters, engine)) {
        decided = S.False;
      }
      if (decided.isFalse()) {
        return S.False;
      }
      if (!decided.isTrue()) {
        undecided.append(decided);
      }
    }
    return undecided.oneIdentity(S.True);
  }

  /**
   * Decide a membership or a comparison of numbers which the evaluation leaves as it is or decides
   * by the type of a number: the root <code>2.0</code> is an integer, <code>I&gt;2</code> doesn't
   * hold.
   */
  static IExpr decide(IExpr condition, EvalEngine engine) {
    if (isMembership(condition)) {
      final IExpr value = engine.evaluate(condition.first());
      if (value.isInexactNumber()) {
        final Complex number = value.evalfc();
        final double scale = Math.max(1.0, number.norm());
        final boolean isReal = Math.abs(number.getImaginary()) <= TOLERANCE * scale;
        final IExpr domain = condition.second();
        if (domain == S.Reals || !isReal) {
          return F.booleSymbol(domain != S.Complexes && isReal == condition.isAST(S.Element)
              || domain == S.Complexes && condition.isAST(S.Element));
        }
        final double real = number.getReal();
        final double rounded = Math.rint(real);
        final boolean isInteger = Math.abs(real - rounded) <= TOLERANCE * scale;
        if (domain == S.Integers || domain == S.Primes || (domain == S.Rationals && isInteger)) {
          final boolean member = isInteger && (domain != S.Primes
              || engine.evalTrue(F.PrimeQ(F.ZZ((long) rounded))));
          return F.booleSymbol(member == condition.isAST(S.Element));
        }
      }
      final IExpr decided = engine.evalQuiet(condition);
      if (isMembership(decided) && decided.second() == S.Reals
          && decided.first().isNumericFunction(true)) {
        final Complex number = numericValue(decided.first(), engine);
        if (number != null && Math.abs(number.getImaginary()) > TOLERANCE * number.norm()) {
          return F.booleSymbol(decided.isAST(S.NotElement));
        }
      }
      return decided;
    }
    final IExpr decided = engine.evalQuiet(condition);
    if (isOrdering(decided) && ((IAST) decided).exists(side -> isNonreal(side, engine))) {
      return S.False;
    }
    return decided;
  }

  /**
   * Whether an ordering between numbers and monomials <code>c*a^r</code> in the only parameter
   * <code>a</code> doesn't hold for any value of <code>a</code>, like
   * <code>(-1)^(2/3)*a^(1/3)&gt;0</code>. The argument of <code>a^r</code> lies between
   * <code>-Pi*r</code> and <code>Pi*r</code>, so <code>I*a&gt;0</code> holds for <code>a=-I</code>,
   * unless the parameter is real.
   */
  private static boolean isFalseForEveryParameter(IExpr ordering, boolean realParameter,
      EvalEngine engine) {
    final IAST parameters = new VariablesSet(ordering).getVarList();
    if (!parameters.isList1()) {
      return false;
    }
    final IExpr a = parameters.arg1();
    final IAST sides =
        ((IAST) ordering).select(x -> !x.isBuiltInSymbol() && !x.isFree(a, true));
    if (sides.exists(side -> exponentOfMonomial(side, a) == null)) {
      return false;
    }
    if (realParameter && sides.exists(side -> !hasValueOfSign(side, a, true, true, engine)
        && !hasValueOfSign(side, a, false, true, engine))) {
      // 2*I*a is real only for the single value a==0
      return true;
    }
    if (sides.forAll(side -> exponentOfMonomial(side, a).isPositive())
        && !decide(F.subst(ordering, a, F.C0), engine).isFalse()) {
      return false;
    }
    for (IExpr side : sides) {
      final boolean positive = hasValueOfSign(side, a, true, realParameter, engine);
      final boolean negative = hasValueOfSign(side, a, false, realParameter, engine);
      if (!positive && !negative) {
        return true;
      }
      if (ordering.argSize() == 2
          && (ordering.first().isZero() || ordering.second().isZero())) {
        // only the sign of the monomial matters
        return (!positive || decide(F.subst(ordering, side, F.C1), engine).isFalse())
            && (!negative || decide(F.subst(ordering, side, F.CN1), engine).isFalse());
      }
    }
    return false;
  }

  /** The exponent <code>r</code> of <code>c*a^r</code> or <code>null</code>. */
  private static IReal exponentOfMonomial(IExpr value, IExpr a) {
    IReal exponent = null;
    for (IExpr x : value.isTimes() ? (IAST) value : F.Times(value)) {
      if (x.isNumericFunction(true)) {
        continue;
      }
      final IExpr r = x.equals(a) ? F.C1 : x.isPower() && x.base().equals(a) ? x.exponent() : F.NIL;
      if (exponent != null || !r.isReal()) {
        return null;
      }
      exponent = (IReal) r;
    }
    return exponent;
  }

  /**
   * Whether the monomial <code>c*a^r</code> may have a positive (or negative) value for a
   * parameter <code>a!=0</code>.
   */
  private static boolean hasValueOfSign(IExpr monomial, IExpr a, boolean positive,
      boolean realParameter, EvalEngine engine) {
    final Complex c = numericValue(F.subst(monomial, a, F.C1), engine);
    if (c == null) {
      return true;
    }
    final double r = exponentOfMonomial(monomial, a).evalf();
    final double target = positive ? 0.0 : Math.PI;
    // a^r has the argument r*t with -Pi < t <= Pi
    if (realParameter) {
      return isSameAngle(c.getArgument(), target)
          || isSameAngle(c.getArgument() + r * Math.PI, target);
    }
    if (Math.abs(r) >= 1.0) {
      return true;
    }
    final double distance =
        Math.abs(Math.IEEEremainder(target - c.getArgument(), 2.0 * Math.PI));
    return distance <= Math.abs(r) * Math.PI + TOLERANCE;
  }

  private static boolean isSameAngle(double angle1, double angle2) {
    return Math.abs(Math.IEEEremainder(angle1 - angle2, 2.0 * Math.PI)) <= 1.0e-10;
  }

  private static boolean isNonreal(IExpr value, EvalEngine engine) {
    if (value.isBuiltInSymbol() || !value.isNumericFunction(true)) {
      return false;
    }
    final Complex number = numericValue(value, engine);
    return number != null && Math.abs(number.getImaginary()) > TOLERANCE * number.norm();
  }

  /** @return <code>null</code> if the value is no finite number */
  private static Complex numericValue(IExpr value, EvalEngine engine) {
    final IExpr number = engine.evalQuiet(F.N(value));
    if (!number.isNumber()) {
      return null;
    }
    final Complex complex = number.evalfc();
    return complex.isFinite() ? complex : null;
  }

  /**
   * The solution with the condition on its parameters attached to every value.
   *
   * @param equations the equations of the system
   * @param values the values of the solution without their conditions
   * @param conditions the conditions of the system
   * @param domain the domain of the variables, or {@link F#NIL}
   * @return {@link F#NIL} if the condition never holds
   */
  private static @AllowNIL IAST withCondition(IAST rules, IExpr condition, IAST equations,
      IAST values, IAST conditions, IExpr domain, EvalEngine engine) {
    IExpr joined = condition;
    for (IExpr rule : rules) {
      if (rule.second().isConditionalExpression()) {
        joined = F.And(rule.second().second(), joined);
      }
    }
    joined = engine.evalQuiet(F.And(rootEquationsAt(equations, values, engine), joined));
    joined = simplifiedCondition(joined, equations, conditions, domain, engine);
    if (joined.isFalse()) {
      return F.NIL;
    }
    final IExpr attached = joined;
    return attached.isTrue() ? values : values.map(S.List,
        rule -> F.Rule(rule.first(), F.ConditionalExpression(rule.second(), attached)));
  }

  /**
   * The equations with a root or an absolute value of an unknown at a solution, as far as they are
   * undecided there. Such an equation holds only for some of the parameters: <code>a^2</code> is a
   * solution of <code>Sqrt(x)==a</code> if <code>Sqrt(a^2)==a</code>.
   */
  private static IExpr rootEquationsAt(IAST equations, IAST values, EvalEngine engine) {
    final IASTAppendable undecided = F.ast(S.And);
    for (IExpr equation : equations) {
      if (!equation.isFree(x -> isRootOrAbs(x)
          && values.exists(rule -> !x.isFree(rule.first(), true)), true)) {
        final IExpr atValues = engine.evalQuiet(F.subst(equation, values));
        if (!atValues.isTrue()) {
          undecided.append(atValues);
        }
      }
    }
    return undecided.oneIdentity(S.True);
  }

  private static boolean isRootOrAbs(IExpr x) {
    return x.isAbs() || (x.isPower() && x.exponent().isFraction());
  }

  /**
   * The condition on the parameters in a shorter form, <code>a&gt;0</code> for
   * <code>Sqrt(a)&gt;0</code>. A parameter is a complex number, if the condition or the equations
   * don't hold for real numbers only.
   */
  private static IExpr simplifiedCondition(IExpr condition, IAST equations, IAST conditions,
      IExpr domain, EvalEngine engine) {
    final IAST parameters = new VariablesSet(condition).getVarList();
    if (parameters.isEmpty()
        || !condition.isFree(x -> isMembership(x) || x.isAST(S.C, 2), true)) {
      return condition;
    }
    if (parameters.argSize() > 1) {
      final IExpr simplified = TimeLimits.evaluateOrNil(F.Simplify(condition), REDUCE_MILLIS);
      return simplified.isPresent() && simplified.leafCount() < condition.leafCount() ? simplified
          : condition;
    }
    final IExpr parameter = parameters.arg1();
    final IAST parts = condition.isAnd() ? (IAST) condition : F.And(condition);
    final IAST nested = parts.select(x -> x.isEqual() && hasNestedRoots(x, parameter));
    if (!nested.isEmpty() && nested.argSize() < parts.argSize()) {
      // Reduce would only spend its time with such an equation
      final IExpr rest =
          simplifiedCondition(parts.removeIf(x -> nested.contains(x)).oneIdentity(S.True),
              equations, conditions, domain, engine);
      return engine.evalQuiet(F.And(rest, nested.oneIdentity(S.True)));
    }
    if (condition.isFree(x -> x.isComplex() || x.isComplexNumeric(), false)
        && (domain == S.Reals || domain == S.Integers || domain == S.Rationals
            || domain == S.Primes || isRealParameter(parameter, condition, equations, conditions,
                engine))) {
      final IExpr reduced = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Reduce(
              engine.evaluate(F.Refine(condition, F.Element(parameter, S.Reals))), parameter,
              S.Reals)),
          REDUCE_MILLIS);
      return reduced.isPresent() && reduced.isFree(S.Reduce, true) ? reduced : condition;
    }
    final IExpr possible = withoutNegativeRoots(condition, engine);
    if (!isUnequalOnly(possible)) {
      return possible;
    }
    final IExpr reduced = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Reduce(possible, parameter)), REDUCE_MILLIS);
    return reduced.isPresent() && (reduced.isTrue() || reduced.isFalse() || isUnequalOnly(reduced))
        ? withoutNegativeRoots(reduced, engine)
        : possible;
  }

  /** Whether the expression has a root of an expression with another root of the parameter. */
  private static boolean hasNestedRoots(IExpr expr, IExpr parameter) {
    return !expr.isFree(x -> isRootOrAbs(x) && !x.first()
        .isFree(y -> isRootOrAbs(y) && !y.isFree(parameter, true), true), true);
  }

  /** Whether the expression is a conjunction of relations <code>x!=y</code>. */
  private static boolean isUnequalOnly(IExpr expr) {
    return expr.isAST(S.Unequal, 3)
        || (expr.isAnd() && ((IAST) expr).forAll(x -> x.isAST(S.Unequal, 3)));
  }

  /** The principal root <code>Sqrt(u)</code> is no negative number. */
  private static IExpr withoutNegativeRoots(IExpr condition, EvalEngine engine) {
    return engine.evalQuiet(F.subst(condition,
        x -> x.isAST(S.Unequal, 3) && ((isPrincipalRoot(x.first()) && x.second().isNegativeResult())
            || (isPrincipalRoot(x.second()) && x.first().isNegativeResult())) ? S.True : F.NIL));
  }

  private static boolean isPrincipalRoot(IExpr x) {
    return x.isPower() && x.exponent().isFraction()
        && ((IFraction) x.exponent()).numerator().isOne();
  }

  /**
   * Whether the condition or an equation holds only for a real parameter: both sides of an order
   * relation are real, and so is <code>a</code> in <code>Abs(x)==a</code>.
   */
  private static boolean isRealParameter(IExpr parameter, IExpr condition, IAST equations,
      IAST conditions, EvalEngine engine) {
    final IAST relations = condition.isAnd() ? (IAST) condition : F.And(condition);
    if (relations.exists(relation -> isOrdering(relation)
        && (((IAST) relation).exists(side -> isRealOnlyFor(side, parameter, S.True, engine))
            || isSquareAbove(relation, parameter, engine)))) {
      return true;
    }
    final IAST orderings = conditions.select(x -> isOrdering(x));
    final IExpr assumption = orderings.isEmpty() ? S.True : orderings.oneIdentity(S.True);
    return equations.exists(equation -> equation.isAST2() //
        && ((isRealUnder(equation.first(), assumption, engine)
            && isRealOnlyFor(equation.second(), parameter, assumption, engine))
            || (isRealUnder(equation.second(), assumption, engine)
                && isRealOnlyFor(equation.first(), parameter, assumption, engine))));
  }

  /** Whether the relation is <code>u^2&gt;c</code> for a number <code>c</code> not below 0. */
  private static boolean isSquareAbove(IExpr relation, IExpr parameter, EvalEngine engine) {
    final boolean greater = relation.isAST(S.Greater, 3) || relation.isAST(S.GreaterEqual, 3);
    if (!greater && !relation.isAST(S.Less, 3) && !relation.isAST(S.LessEqual, 3)) {
      return false;
    }
    final IExpr square = greater ? relation.first() : relation.second();
    final IExpr bound = greater ? relation.second() : relation.first();
    return square.isPower() && square.exponent().isNumEqualInteger(F.C2)
        && (bound.isZero() || bound.isPositiveResult())
        && isRealOnlyFor(square.base(), parameter, S.True, engine);
  }

  /**
   * Whether a real value of <code>expr</code> needs a real <code>parameter</code>, as for
   * <code>2*a+1</code> and <code>Sqrt(a)</code>, but not for <code>a^2</code>.
   */
  private static boolean isRealOnlyFor(IExpr expr, IExpr parameter, IExpr assumption,
      EvalEngine engine) {
    if (expr.equals(parameter)) {
      return true;
    }
    if (expr.isFree(parameter, true)) {
      return false;
    }
    if (expr.isPlus() || expr.isTimes()) {
      final IAST dependent = ((IAST) expr).select(x -> !x.isFree(parameter, true));
      final IAST rest = ((IAST) expr).select(x -> x.isFree(parameter, true));
      return dependent.argSize() == 1 && !rest.exists(IExpr::isZero)
          && rest.forAll(x -> isRealUnder(x, assumption, engine))
          && isRealOnlyFor(dependent.arg1(), parameter, assumption, engine);
    }
    if (expr.isPower() && (expr.exponent().isMinusOne() || isPrincipalRoot(expr))
        || expr.isLog()) {
      return isRealOnlyFor(expr.first(), parameter, assumption, engine);
    }
    return false;
  }

  private static boolean isRealUnder(IExpr expr, IExpr assumption, EvalEngine engine) {
    return expr.isReal() || expr.isAbs() || engine
        .evalQuiet(F.Refine(F.Element(expr, S.Reals), assumption)).isTrue();
  }
}
