package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import jakarta.annotation.Nullable;

/**
 * The integer solutions of a polynomial equation in several variables, whose polynomial is a
 * product of linear factors: <code>x^2-4*y^2 == 0</code> is a pair of lines, and each of them has
 * infinitely many integer points or none. Every factor gives one branch with its own parameters, so
 * the branches may overlap.
 *
 * <p>
 * All or nothing: a factor of another shape declines the whole equation, because a part of the
 * branches is a wrong answer.
 */
public final class LinearFactors {

  /** The limit in milliseconds for factoring the polynomial of the equation. */
  private static final long FACTOR_LIMIT = 2000L;

  private LinearFactors() {}

  /**
   * The linear factors of the polynomial of <code>equation</code>.
   *
   * @return <code>null</code> if the equation is linear or has a factor for which it isn't known
   *         that it has no integer solutions
   */
  @Nullable
  private static List<IExpr> factors(IExpr equation, IAST vars, EvalEngine engine) {
    if (vars.argSize() < 2 || Lowering.lower(equation) != null) {
      return null;
    }
    IExpr polynomial = IntegerEquation.integerPolynomial(equation, vars, engine);
    if (polynomial.isNIL()) {
      return null;
    }
    IExpr factorList = TimeLimits.evaluateOrNil(F.FactorList(polynomial),
        MachineProfile.millis(FACTOR_LIMIT));
    if (!factorList.isListOfLists()) {
      return null;
    }
    List<IExpr> factors = new ArrayList<IExpr>();
    for (IExpr pair : (IAST) factorList) {
      IExpr factor = pair.first();
      if (factor.isNumber()) {
        continue;
      }
      if (Lowering.lower(F.Equal(factor, F.C0)) != null) {
        factors.add(factor);
      } else if (!isNonlinearInteger(factor, engine)) {
        return null;
      }
      // an irreducible polynomial of a higher degree in one variable has no integer root
    }
    return factors;
  }

  /**
   * Test if <code>factor</code> is a polynomial of a degree above <code>1</code> in one variable
   * with integer coefficients. <code>x*Log(2)-Log(8)</code> is none and has the root
   * <code>3</code>.
   */
  private static boolean isNonlinearInteger(IExpr factor, EvalEngine engine) {
    IAST variables = variables(factor);
    if (variables.argSize() != 1) {
      return false;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(factor, variables.arg1()));
    return coefficients.isList() && coefficients.argSize() > 2
        && ((IAST) coefficients).forAll(IExpr::isInteger);
  }

  private static IAST variables(IExpr expr) {
    return new VariablesSet(expr).getVarList();
  }

  /**
   * The root of a linear factor in one variable.
   *
   * @return {@link F#NIL} if it isn't an integer
   */
  @AllowNIL
  private static IExpr integerRoot(IExpr factor, IExpr variable, EvalEngine engine) {
    IExpr root = engine.evaluate(F.Divide(F.Negate(F.subst(factor, variable, F.C0)),
        F.Coefficient(factor, variable, F.C1)));
    return root.isInteger() ? root : F.NIL;
  }

  /**
   * Reduce an equation, possibly with relations of the variables, over the integers.
   *
   * @return the disjunction of the branches, or {@link F#NIL} if the equation isn't a product of
   *         linear factors or a branch isn't decided
   */
  @AllowNIL
  public static IExpr reduce(IExpr condition, IAST vars, EvalEngine engine) {
    IExpr[] split = IntegerEquation.equationAndConditions(condition, vars);
    if (split == null) {
      return F.NIL;
    }
    List<IExpr> factors = factors(split[0], vars, engine);
    if (factors == null) {
      return F.NIL;
    }
    final IAST conditions = (IAST) split[1];
    Set<IExpr> branches = new LinkedHashSet<IExpr>();
    for (IExpr factor : factors) {
      engine.checkTimeLimit();
      IAST variables = variables(factor);
      IASTAppendable branch = F.AndAlloc(conditions.argSize() + 1);
      if (variables.argSize() == 1) {
        final IExpr variable = variables.arg1();
        final IExpr root = integerRoot(factor, variable, engine);
        if (root.isNIL()) {
          continue;
        }
        if (conditions.argSize() == 0) {
          // the other variables are free
          branches.add(F.Equal(variable, root));
          continue;
        }
        branch.append(F.Equal(variable, root));
        for (IExpr relation : conditions) {
          branch.append(engine.evaluate(F.subst(relation, variable, root)));
        }
        if (branch.exists(IExpr::isFalse)) {
          continue;
        }
      } else {
        branch.append(F.Equal(factor, F.C0));
        branch.appendArgs(conditions);
      }
      IExpr reduced =
          IntegerReduceEngine.reduce(branch.oneIdentity1(), vars, S.Integers, engine);
      if (reduced.isNIL()) {
        return F.NIL;
      }
      if (!reduced.isFalse()) {
        branches.add(reduced);
      }
    }
    if (branches.isEmpty()) {
      return S.False;
    }
    return sorted(branches).setAtCopy(0, S.Or).oneIdentity0();
  }

  /**
   * Solve an equation over the integers.
   *
   * @return the list of solutions, or {@link F#NIL} if the equation isn't a product of linear
   *         factors
   */
  @AllowNIL
  public static IAST solve(IExpr equation, IAST vars, EvalEngine engine) {
    List<IExpr> factors = factors(equation, vars, engine);
    if (factors == null) {
      return F.NIL;
    }
    Set<IExpr> solutions = new LinkedHashSet<IExpr>();
    for (IExpr factor : factors) {
      engine.checkTimeLimit();
      IAST variables = variables(factor);
      if (variables.argSize() == 1) {
        // the other variables are free
        IExpr root = integerRoot(factor, variables.arg1(), engine);
        if (root.isPresent()) {
          solutions.add(F.list(F.Rule(variables.arg1(), root)));
        }
        continue;
      }
      IntegerSolveResult line =
          IntegerReduceEngine.solve(F.list(F.Equal(factor, F.C0)), vars, S.Integers);
      if (line.is(IntegerSolveResult.Kind.INFEASIBLE)) {
        continue;
      }
      if (!line.is(IntegerSolveResult.Kind.PARAMETRIC)) {
        return F.NIL;
      }
      IExpr rules = engine.evaluate(
          Emitter.latticeSolveRules(line.family(), line.untouched(), IntegerDomain.INTEGERS));
      solutions.add(rules.first());
    }
    return sorted(solutions);
  }

  private static IASTAppendable sorted(Set<IExpr> branches) {
    IASTAppendable list = F.ListAlloc(branches.size());
    branches.forEach(list::append);
    EvalAttributes.sort(list);
    return list;
  }
}
