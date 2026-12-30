package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Numerical solutions of equations with infinitely many complex solutions, which are families with
 * an integer <code>C(1)</code> like <code>2*Pi*C(1)</code> and <code>Pi+2*Pi*C(1)</code> for
 * <code>Sin(x)==0</code>: some members of the families, those nearest to the origin.
 */
final class SolutionFamilies {
  /** The number of solutions for <code>MaxRoots-&gt;Automatic</code>. */
  private static final int AUTOMATIC_ROOTS = 16;

  private static final int MAX_ROOTS = 1000;

  private static final int MILLIS = 2000;

  /** Two norms are the same if they agree in so many digits. */
  private static final double DIGITS = 1.0e10;

  private static final class Member {
    final IAST rules;
    final int index;
    final int family;
    double norm;
    final Complex first;

    Member(IAST rules, int index, int family) {
      this.rules = rules;
      this.index = index;
      this.family = family;
      for (IExpr rule : rules) {
        norm = Math.hypot(norm, rule.second().evalfc().norm());
      }
      this.first = rules.arg1().second().evalfc();
    }

    /** The norm without its last digits, so that conjugate or opposite solutions are neighbours. */
    double roundedNorm() {
      if (norm == 0.0) {
        return 0.0;
      }
      final double unit = Math.pow(10.0, Math.floor(Math.log10(norm))) / DIGITS;
      return Math.rint(norm / unit) * unit;
    }
  }

  private SolutionFamilies() {}

  /**
   * @param ast the call <code>NSolve(system, variables)</code> with the domain
   *        <code>Complexes</code> or without a domain
   * @param precision the number of digits or {@link SolveUtils#MACHINE_PRECISION_REQUESTED}
   * @return the solutions, as many as the option <code>MaxRoots</code> allows, the families for
   *         <code>MaxRoots-&gt;Infinity</code>, and {@link F#NIL} if the exact solutions are others
   */
  static @AllowNIL IExpr members(SolveOptions options, IAST ast, long precision,
      EvalEngine engine) {
    if (ast.argSize() != 2 && !(ast.argSize() == 3 && ast.arg3() == S.Complexes)) {
      return F.NIL;
    }
    final int maxRoots = options.maxRoots().isAutomatic() ? AUTOMATIC_ROOTS
        : NSolve.maxRoots(options);
    final IAST variables = ast.arg2().makeList();
    final IAST system =
        ast.arg1().isList() || ast.arg1().isAnd() ? (IAST) ast.arg1() : F.list(ast.arg1());
    if (maxRoots < 1 || variables.isEmpty() || system.argSize() != variables.argSize()
        || !variables.forAll(x -> x.isVariable() && !x.isBuiltInSymbol())
        || !system.forAll(x -> x.isEqual() && x.argSize() == 2)
        || !system.exists(equation -> isPeriodic(equation, variables))) {
      return F.NIL;
    }
    final IExpr solutions =
        TimeLimits.callOrNil(engine, () -> exactFamilies(system, variables, engine), MILLIS);
    if (solutions.isNIL()) {
      return F.NIL;
    }
    final boolean machine = precision == SolveUtils.MACHINE_PRECISION_REQUESTED;
    if (maxRoots > MAX_ROOTS) {
      return machine ? NSolve.withNumericCoefficients((IAST) solutions, engine) : F.NIL;
    }
    final List<Member> members = new ArrayList<Member>();
    boolean unbounded = true;
    for (int family = 1; family <= solutions.argSize(); family++) {
      unbounded &= appendMembers(system, ((IAST) ((IAST) solutions).get(family)), family, maxRoots,
          machine, precision, members, engine);
    }
    if (variables.isList1()) {
      appendOtherFactors(system, variables.arg1(), machine, precision, members, engine);
    }
    if (members.isEmpty()) {
      return F.NIL;
    }
    final Comparator<Member> byIndex = Comparator.<Member>comparingInt(m -> Math.abs(m.index))
        .thenComparingInt(m -> -m.index).thenComparingInt(m -> m.family);
    members.sort(unbounded //
        ? Comparator.<Member>comparingDouble(m -> m.roundedNorm())
            .thenComparingDouble(m -> -m.first.getRealPart())
            .thenComparingDouble(m -> -m.first.getImaginaryPart()).thenComparing(byIndex)
        : byIndex);
    final IASTAppendable result = F.ListAlloc(maxRoots);
    for (Member member : members) {
      // 2*Pi*C(1) and 2/3*Pi*C(1) have common members
      if (!result.exists(other -> NSolve.sameSolution((IAST) other, member.rules))) {
        result.append(member.rules);
        if (result.argSize() == maxRoots) {
          break;
        }
      }
    }
    return result;
  }

  /** Whether an equation for one of the variables only has a periodic function of it. */
  private static boolean isPeriodic(IExpr equation, IAST variables) {
    final IAST inEquation = variables.select(x -> !equation.isFree(x, true));
    if (inEquation.argSize() != 1) {
      return false;
    }
    final IExpr x = inEquation.arg1();
    return !equation.isFree(f -> isPeriodicFunction(f, x), false);
  }

  private static boolean isPeriodicFunction(IExpr f, IExpr x) {
    return !f.isFree(x, true)
        && (f.isTrigFunction() || f.isHyperbolicFunction()
            || f.isPower() && f.base().isFree(x, true));
  }

  /** @return {@link F#NIL} if the solutions aren't numbers and families with one integer */
  private static @AllowNIL IExpr exactFamilies(IAST system, IAST variables, EvalEngine engine) {
    final IExpr exact = engine.evaluate(F.Rationalize(system, F.C0));
    IExpr solutions = engine.evalQuiet(F.binaryAST2(S.Solve, exact, variables));
    if (variables.isList1() && solutions.isFree(S.C, true)) {
      // the principal solutions of Sin(x)^2==3/4 are only some of them
      final IExpr x = variables.arg1();
      if (F.subst(exact, f -> isPeriodicFunction(f, x) ? F.C1 : F.NIL).isFree(x, true)) {
        solutions = Solve.rulesOf(engine.evalQuiet(F.Reduce(exact.first(), x)), x);
      }
    }
    if (!solutions.isListOfLists() || solutions.isFree(S.C, true)
        || !((IAST) solutions).forAll(solution -> solution.argSize() == variables.argSize()
            && ((IAST) solution).forAll(rule -> rule.isRule()
                && F.subst(rule.second(), F.C(1), F.C1).isFree(e -> e == S.C, true)
                && variables.forAll(x -> rule.second().isFree(x, true))))) {
      return F.NIL;
    }
    return ((IAST) solutions).map(rules -> NSolve.inVariableOrder((IAST) rules, variables), 1);
  }

  /**
   * Append the members of one family with the smallest indexes, or with the ones next to the
   * smallest value of a family <code>a+b*C(1)</code>.
   *
   * @return <code>false</code> if the values don't grow with the index, like <code>1/C(1)</code>
   */
  private static boolean appendMembers(IAST system, IAST family, int number, int maxRoots,
      boolean machine, long precision, List<Member> members, EvalEngine engine) {
    if (family.isFree(S.C, true)) {
      final Member member = member(system, family, 0, number, machine, precision, engine);
      if (member != null) {
        members.add(member);
      }
      return true;
    }
    final int center = center(family, engine);
    double inside = Double.POSITIVE_INFINITY;
    double outside = Double.POSITIVE_INFINITY;
    for (int i = -maxRoots; i <= maxRoots; i++) {
      engine.checkTimeLimit();
      final Member member = member(system, family, center + i, number, machine, precision, engine);
      if (member != null) {
        members.add(member);
        if (Math.abs(i) <= 1) {
          inside = Math.min(inside, member.norm);
        } else if (Math.abs(i) == maxRoots) {
          outside = Math.min(outside, member.norm);
        }
      }
    }
    return outside >= inside || Double.isInfinite(outside) || maxRoots == 1;
  }

  /**
   * Append the solutions of the factors of a product which have no exact solutions, like
   * <code>Cos(x)-x</code> in <code>(Cos(x)-x)*Sin(x)==0</code>.
   */
  private static void appendOtherFactors(IAST system, IExpr x, boolean machine, long precision,
      List<Member> members, EvalEngine engine) {
    final IExpr difference =
        engine.evaluate(F.Subtract(system.arg1().first(), system.arg1().second()));
    if (!difference.isTimes()) {
      return;
    }
    for (IExpr factor : (IAST) difference) {
      if (factor.isFree(x, true) || !engine
          .evalQuiet(F.Solve(F.Equal(F.Rationalize(factor, F.C0), F.C0), x)).isAST(S.Solve)) {
        continue;
      }
      final IExpr equation = F.Equal(factor, F.C0);
      final IExpr solutions = engine.evalQuiet(machine ? F.binaryAST2(S.NSolve, equation, x)
          : F.ternaryAST3(S.NSolve, equation, x, F.Rule(S.WorkingPrecision, F.ZZ(precision))));
      if (solutions.isListOfLists()) {
        for (IExpr rules : (IAST) solutions) {
          if (rules.isList1() && rules.first().isRule() && rules.first().second().isNumber()
              && isDefined(system, (IAST) rules, engine)) {
            members.add(new Member((IAST) rules, 0, 0));
          }
        }
      }
    }
  }

  /** Whether both sides of the equations have values, unlike <code>Sin(x)/x</code> for 0. */
  private static boolean isDefined(IAST system, IAST rules, EvalEngine engine) {
    return system.forAll(equation -> ((IAST) equation).forAll(side -> {
      final IExpr value = engine.evalQuiet(F.subst(side, rules));
      return value.isFree(e -> e.isIndeterminate() || e.isDirectedInfinity(), false);
    }));
  }

  /** The index <code>c</code> with the smallest value of a family <code>a+b*C(1)</code>, or 0. */
  private static int center(IAST family, EvalEngine engine) {
    for (IExpr rule : family) {
      final IExpr value =
          rule.second().isConditionalExpression() ? rule.second().first() : rule.second();
      final Complex[] at = new Complex[3];
      for (int c = 0; c < at.length; c++) {
        final IExpr number = engine.evalQuiet(F.N(F.subst(value, F.C(1), F.ZZ(c))));
        if (!number.isNumber()) {
          return 0;
        }
        at[c] = number.evalfc();
      }
      final Complex b = at[1].subtract(at[0]);
      if (b.norm() > 0.0
          && at[2].subtract(at[1]).subtract(b).norm() < 1.0e-9 * Math.max(1.0, at[2].norm())) {
        final double c = -at[0].divide(b).getRealPart();
        return Math.abs(c) < 1.0e8 ? (int) Math.rint(c) : 0;
      }
    }
    return 0;
  }

  /** @return <code>null</code> if there is no solution for the index */
  private static Member member(IAST system, IAST family, int index, int number, boolean machine,
      long precision, EvalEngine engine) {
    final IASTAppendable exactRules = F.ListAlloc(family.argSize());
    final IASTAppendable rules = F.ListAlloc(family.argSize());
    for (IExpr rule : family) {
      IExpr value = F.subst(rule.second(), F.C(1), F.ZZ(index));
      if (value.isConditionalExpression()) {
        if (!engine.evalQuiet(value.second()).isTrue()) {
          return null;
        }
        value = value.first();
      }
      final IExpr exact = value;
      value = engine.evalQuiet(machine ? F.N(exact) : F.N(exact, F.ZZ(precision)));
      if (!value.isNumber() || !Double.isFinite(value.evalfc().norm())) {
        return null;
      }
      exactRules.append(F.Rule(rule.first(), exact));
      rules.append(F.Rule(rule.first(), value));
    }
    if (!isDefined(system, exactRules, engine)) {
      return null;
    }
    return new Member(machine ? NSolve.withoutImaginaryNoise(rules) : rules, index, number);
  }
}
