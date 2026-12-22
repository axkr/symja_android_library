package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The real solutions of a system of polynomial equations with rational coefficients, which has
 * finitely many solutions.
 *
 * <p>
 * The lexicographic Groebner basis of the system is triangular: some of its polynomials have the
 * first variable only, the next ones the first and the second variable, and so on. Its variables
 * are solved for in this order. A real root which isn't written with real radicals is a
 * <code>Root</code> object, the coefficient of the polynomials for the next variables. Complex
 * values are never needed, because every variable is real.
 */
final class RealPolynomialSystem {

  /** The time for the Groebner basis. */
  private static final long BASIS_MILLIS = 2_000L;

  /** The most solutions which are calculated. */
  private static final int MAX_SOLUTIONS = 200;

  /** The digits with which it is decided whether a number is zero. */
  private static final int ZERO_TEST_DIGITS = 50;

  private final IAST variables;

  private final IAST basis;

  private final EvalEngine engine;

  private RealPolynomialSystem(IAST variables, IAST basis, EvalEngine engine) {
    this.variables = variables;
    this.basis = basis;
    this.engine = engine;
  }

  /**
   * @param termsEqualZero the polynomials which have to be zero
   * @param variables the variables
   * @return the list <code>{{x->x1, y->y1}, ...}</code> of the real solutions, each one once, or
   *         {@link F#NIL} if the system isn't of this kind or a step isn't decided
   */
  static @AllowNIL IAST solve(IAST termsEqualZero, IAST variables, EvalEngine engine) {
    if (termsEqualZero.argSize() < variables.argSize() || !variables.forAll(x -> x.isSymbol())
        || !termsEqualZero.forAll(term -> Solve.isRationalPolynomial(term, variables))) {
      return F.NIL;
    }
    final IAST order = variables.reverse(F.ListAlloc(variables.argSize()));
    final IExpr basis =
        TimeLimits.evaluateOrNil(F.GroebnerBasis(termsEqualZero, order), BASIS_MILLIS);
    if (!basis.isList() || basis.isEmptyList()) {
      return F.NIL;
    }
    if (((IAST) basis).exists(p -> p.isNumber() && !p.isZero())) {
      // no solution, not even a complex one
      return F.CEmptyList;
    }
    return new RealPolynomialSystem(variables, (IAST) basis, engine).solve();
  }

  private @AllowNIL IAST solve() {
    List<IAST> solutions = new ArrayList<>();
    solutions.add(F.CEmptyList);
    for (int i = 1; i < variables.size(); i++) {
      final IExpr variable = variables.get(i);
      final IAST later = variables.subList(i + 1);
      final IAST polynomials = basis.select(
          p -> !p.isFree(variable, true) && later.forAll(v -> p.isFree(v, true)));
      if (polynomials.isEmpty()) {
        // infinitely many values
        return F.NIL;
      }
      final List<IAST> extended = new ArrayList<>();
      for (IAST solution : solutions) {
        engine.checkTimeLimit();
        final IAST values = valuesOfVariable(polynomials, variable, solution);
        if (values.isNIL()) {
          return F.NIL;
        }
        for (IExpr value : values) {
          extended.add(solution.appendClone(F.Rule(variable, value)));
        }
        if (extended.size() > MAX_SOLUTIONS) {
          return F.NIL;
        }
      }
      solutions = extended;
    }
    final IASTAppendable result = F.ListAlloc(solutions.size());
    solutions.forEach(solution -> result.append(solution));
    return result;
  }

  /**
   * The real values of the variable for which all polynomials are zero, once the values of the
   * earlier variables are put in.
   *
   * @return {@link F#NIL} if they aren't found
   */
  private @AllowNIL IAST valuesOfVariable(IAST polynomials, IExpr variable, IAST solution) {
    final List<List<IExpr>> equations = new ArrayList<>();
    for (IExpr polynomial : polynomials) {
      final IExpr list = engine.evaluate(F.CoefficientList(polynomial, variable));
      if (!list.isList()) {
        return F.NIL;
      }
      final List<IExpr> coefficients = new ArrayList<>();
      int size = 0;
      for (IExpr coefficient : (IAST) list) {
        final IExpr value = solution.isEmpty() ? coefficient
            : engine.evaluate(F.Expand(F.subst(coefficient, solution)));
        final int zero = zeroTest(value);
        if (zero < 0) {
          return F.NIL;
        }
        coefficients.add(zero > 0 ? F.C0 : value);
        if (zero == 0) {
          size = coefficients.size();
        }
      }
      if (size == 1) {
        // a number which isn't zero has to be zero
        return F.CEmptyList;
      }
      if (size > 1) {
        equations.add(coefficients.subList(0, size));
      }
    }
    if (equations.isEmpty()) {
      return F.NIL;
    }
    equations.sort((a, b) -> Integer.compare(a.size(), b.size()));
    final IAST roots = realRoots(equations.get(0), variable);
    if (roots.isNIL()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(roots.argSize());
    for (IExpr root : roots) {
      boolean common = true;
      for (int i = 1; i < equations.size() && common; i++) {
        final int zero = zeroTest(F.subst(polynomial(equations.get(i), variable), variable, root));
        if (zero < 0) {
          return F.NIL;
        }
        common = zero > 0;
      }
      if (common) {
        result.append(root);
      }
    }
    return result;
  }

  /** The different real roots, {@link F#NIL} if it isn't decided which roots are real. */
  private @AllowNIL IAST realRoots(List<IExpr> coefficients, IExpr variable) {
    if (coefficients.size() == 2) {
      return F.list(engine.evaluate(
          F.Expand(F.Divide(F.Negate(coefficients.get(0)), coefficients.get(1)))));
    }
    final IExpr polynomial = engine.evaluate(polynomial(coefficients, variable));
    final boolean rational = coefficients.stream().allMatch(IExpr::isRational);
    final IAST exact;
    if (rational) {
      exact = RootsFunctions.realRootsExact(polynomial, variable, engine);
    } else {
      final double[] real = RootsFunctions.provedRealRoots(polynomial, variable, engine);
      exact = real == null ? F.NIL
          : RootsFunctions.realRootObjects(polynomial, variable, real.length);
    }
    if (exact.isNIL() || exact.isEmpty()) {
      return exact;
    }
    // the same roots in radicals
    final IExpr solved =
        engine.evalQuiet(F.SolveDistinct(F.Equal(polynomial, F.C0), variable, S.Reals));
    if (solved.isListOfLists() && solved.argSize() == exact.argSize()
        && ((IAST) solved).forAll(
            rules -> rules.isList1() && rules.first().isRuleAST()
                && rules.first().second().isRealResult())) {
      return ((IAST) solved).map(rules -> rules.first().second(), 1);
    }
    return exact;
  }

  private static IExpr polynomial(List<IExpr> coefficients, IExpr variable) {
    final IASTAppendable sum = F.PlusAlloc(coefficients.size());
    for (int i = 0; i < coefficients.size(); i++) {
      sum.append(F.Times(coefficients.get(i), F.Power(variable, F.ZZ(i))));
    }
    return sum;
  }

  /** <code>1</code> if a number is zero, <code>0</code> if not, <code>-1</code> if undecided. */
  private int zeroTest(IExpr expr) {
    if (expr.isRational()) {
      return expr.isZero() ? 1 : 0;
    }
    final IExpr value = CompareUtil.evalPrecise(expr, ZERO_TEST_DIGITS, engine);
    if (!value.isNumber()) {
      return -1;
    }
    final Complex z = value.evalfc();
    final double size = z.norm();
    return size < 1.0e-30 ? 1 : size > 1.0e-20 ? 0 : -1;
  }
}
