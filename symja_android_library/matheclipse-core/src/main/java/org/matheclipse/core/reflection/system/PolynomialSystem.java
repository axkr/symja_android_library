package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.polynomials.PolynomialsUtils;
import org.matheclipse.core.reduce.IntegerDomain;
import org.matheclipse.core.reduce.IntegerSystem;

/**
 * The solutions of a system of polynomial equations with rational coefficients, which has finitely
 * many solutions.
 *
 * <p>
 * The lexicographic Groebner basis of the system is triangular: some of its polynomials have the
 * first variable only, the next ones the first and the second variable, and so on. The variables
 * are solved for in this order. A real root which isn't written with real radicals is a
 * <code>Root</code> object, if the variable is a real one. It is the coefficient of the
 * polynomials for the next variables then, so complex values aren't needed for a system in real
 * variables.
 */
final class PolynomialSystem {

  /** The time for the Groebner basis. */
  private static final long BASIS_MILLIS = 2_000L;

  /** The time for the values of the variables. */
  private static final long VALUES_MILLIS = 10_000L;

  /** The most solutions which are calculated. */
  private static final int MAX_SOLUTIONS = 200;

  /** The digits with which it is decided whether a number is zero. */
  private static final int ZERO_TEST_DIGITS = 50;

  /** The variables in the order in which they are solved for. */
  private final IAST variables;

  /** The variables which have real values only. */
  private final IAST realVariables;

  private final IAST basis;

  private final EvalEngine engine;

  private PolynomialSystem(IAST variables, IAST realVariables, IAST basis, EvalEngine engine) {
    this.variables = variables;
    this.realVariables = realVariables;
    this.basis = basis;
    this.engine = engine;
  }

  /** Polynomials with rational coefficients, at least as many as there are variables. */
  private static boolean isSupported(IAST termsEqualZero, IAST variables) {
    return termsEqualZero.argSize() >= variables.argSize() && variables.forAll(x -> x.isSymbol())
        && termsEqualZero.forAll(term -> PolynomialsUtils.isRationalPolynomial(term, variables));
  }

  /**
   * @param termsEqualZero the polynomials which have to be zero
   * @param variables the variables
   * @param realVariables those of the variables which have real values only
   * @return the list <code>{{x->x1, y->y1}, ...}</code> of the solutions, each one once, or
   *         {@link F#NIL} if the system isn't of this kind or a step isn't decided
   */
  static @AllowNIL IAST solve(IAST termsEqualZero, IAST variables, IAST realVariables,
      EvalEngine engine) {
    if (!isSupported(termsEqualZero, variables)) {
      return F.NIL;
    }
    final IAST order = solvingOrder(termsEqualZero, variables, realVariables);
    final IAST basis = triangularBasis(termsEqualZero, order);
    if (basis.isNIL()) {
      return F.NIL;
    }
    if (isInconsistent(basis)) {
      return F.CEmptyList;
    }
    final IExpr solutions = TimeLimits.callOrNil(engine,
        () -> new PolynomialSystem(order, realVariables, basis, engine).solve(), VALUES_MILLIS);
    return solutions.isPresent() ? inOrderOf(variables, (IAST) solutions) : F.NIL;
  }

  /**
   * The solutions of a system whose Groebner basis is a polynomial for one variable and an
   * expression in this variable for each of the others, if the polynomial has an irreducible
   * factor whose roots in radicals are large: a cubic or quartic with more than two terms, or a
   * higher degree. The roots of such a factor are {@link S#Root} objects, and the other variables
   * are polynomials of them.
   *
   * @param realVariables those of the variables which have real values only
   * @return {@link F#NIL} if the system isn't of this kind
   */
  static @AllowNIL IAST solveWithRootObjects(IAST termsEqualZero, IAST variables,
      IAST realVariables, EvalEngine engine) {
    if (!isSupported(termsEqualZero, variables)) {
      return F.NIL;
    }
    final IAST order = solvingOrder(termsEqualZero, variables, realVariables);
    final IAST basis = triangularBasis(termsEqualZero, order);
    if (basis.argSize() != variables.argSize()) {
      return F.NIL;
    }
    final IExpr first = order.arg1();
    final IAST withOwnEquation = variables.select(v -> termsEqualZero.exists(
        term -> !term.isFree(v, true)
            && variables.forAll(other -> other.equals(v) || term.isFree(other, true))));
    final boolean ownEquation = withOwnEquation.contains(first);
    if (!ownEquation && !withOwnEquation.isEmpty()) {
      // the roots of this equation can be simpler than those of the eliminant
      return F.NIL;
    }
    IExpr eliminant = F.NIL;
    final IASTAppendable values = F.ListAlloc(order.argSize());
    for (int i = 1; i < order.size(); i++) {
      final IExpr variable = order.get(i);
      final IAST others = order.select(v -> !v.equals(variable) && !v.equals(first));
      final IExpr polynomial = basis
          .findFirst(p -> !p.isFree(variable, true) && others.forAll(v -> p.isFree(v, true))
              && (variable.equals(first) || p.isPolynomialOfMaxDegree(variable, 1)) ? p : F.NIL);
      if (polynomial.isNIL()) {
        return F.NIL;
      }
      if (i == 1) {
        eliminant = polynomial;
        continue;
      }
      final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, variable));
      if (!coefficients.isList2() || !coefficients.second().isRational()) {
        return F.NIL;
      }
      values.append(F.Rule(variable, engine
          .evaluate(F.Expand(F.Divide(F.Negate(coefficients.first()), coefficients.second())))));
    }
    final IExpr factors = engine.evaluate(F.FactorList(eliminant));
    if (!factors.isListOfLists()) {
      return F.NIL;
    }
    boolean large = false;
    for (IExpr factor : (IAST) factors) {
      final int degree = engine.evaluate(F.Exponent(factor.first(), first)).toIntDefault();
      final boolean fewTerms = factor.first().isPlus() && (factor.first().argSize() == 2
          || (degree == 4 && isBiquadratic(factor.first(), first, engine)));
      large |= degree > (ownEquation ? 3 : 2) && !fewTerms;
    }
    if (!large) {
      return F.NIL;
    }
    final boolean real = realVariables.contains(first);
    if (!real && !realVariables.isEmpty()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(16);
    for (IExpr factor : (IAST) factors) {
      final IExpr polynomial = factor.first();
      if (polynomial.isFree(first, true)) {
        continue;
      }
      final int degree = engine.evaluate(F.Exponent(polynomial, first)).toIntDefault();
      final IAST roots;
      if (degree <= 2 || polynomial.argSize() == 2) {
        roots = new PolynomialSystem(order, realVariables, basis, engine)
            .rootsOf(polynomial, first, real);
      } else {
        int count = degree;
        if (real) {
          final IAST realRoots = RootsFunctions.realRootsExact(polynomial, first, engine);
          if (realRoots.isNIL()) {
            return F.NIL;
          }
          count = realRoots.argSize();
        }
        roots = RootsFunctions.realRootObjects(polynomial, first, count);
      }
      if (roots.isNIL()) {
        return F.NIL;
      }
      final IAST remainders = values.map(rule -> F.Rule(rule.first(),
          engine.evaluate(F.PolynomialRemainder(rule.second(), polynomial, first))), 1);
      for (IExpr root : roots) {
        final IASTAppendable solution = F.ListAlloc(order.argSize());
        solution.append(F.Rule(first, root));
        for (IExpr rule : remainders) {
          solution.append(F.Rule(rule.first(),
              engine.evaluate(F.Expand(F.subst(rule.second(), first, root)))));
        }
        result.append(solution);
      }
    }
    return inOrderOf(variables, result);
  }

  private static boolean isBiquadratic(IExpr polynomial, IExpr variable, EvalEngine engine) {
    return engine.evaluate(F.Coefficient(polynomial, variable, F.C1)).isZero()
        && engine.evaluate(F.Coefficient(polynomial, variable, F.C3)).isZero();
  }

  private @AllowNIL IAST rootsOf(IExpr polynomial, IExpr variable, boolean real) {
    final IExpr list = engine.evaluate(F.CoefficientList(polynomial, variable));
    if (!list.isList()) {
      return F.NIL;
    }
    final List<IExpr> coefficients = new ArrayList<>();
    ((IAST) list).forEach(coefficient -> coefficients.add(coefficient));
    return real ? realRoots(coefficients, variable) : complexRoots(coefficients, variable, false);
  }

  /** The largest number of solutions for which {@link #hasMoreSolutions} counts them. */
  private static final int MAX_COUNTED_SOLUTIONS = 1000;

  /**
   * Test if a system of polynomials with rational coefficients has infinitely many complex
   * solutions.
   *
   * @return <code>false</code> also if the Groebner basis takes too long
   */
  static boolean hasInfinitelyManySolutions(IAST termsEqualZero, IAST variables,
      EvalEngine engine) {
    final int[] bound = new int[variables.argSize()];
    if (leadingMonomials(termsEqualZero, variables, bound, engine) == null) {
      return false;
    }
    for (int degree : bound) {
      if (degree == 0) {
        return true;
      }
    }
    return false;
  }

  /**
   * The exponents of the leading monomials of the Groebner basis, the last variable first.
   *
   * @param bound the smallest exponent <code>n</code> for which <code>variable^n</code> is a
   *        leading monomial, <code>0</code> if there is none
   * @return <code>null</code> if the system has no solution or the basis takes too long
   */
  private static List<int[]> leadingMonomials(IAST termsEqualZero, IAST order, int[] bound,
      EvalEngine engine) {
    final IAST basis = triangularBasis(termsEqualZero, order);
    if (basis.isNIL() || isInconsistent(basis)) {
      return null;
    }
    final IAST descending = order.reverse(F.ListAlloc(order.argSize()));
    final int size = descending.argSize();
    final List<int[]> leading = new ArrayList<>();
    for (IExpr polynomial : basis) {
      final IExpr rules = engine.evaluate(F.CoefficientRules(polynomial, descending));
      if (!rules.isListOfRules(false) || rules.isEmptyList()) {
        return null;
      }
      final int[] exponents = rules.first().first().toIntVector();
      if (exponents == null || exponents.length != size) {
        return null;
      }
      leading.add(exponents);
      int nonZero = -1;
      for (int i = 0; i < size; i++) {
        if (exponents[i] != 0) {
          nonZero = nonZero == -1 ? i : size;
        }
      }
      if (nonZero >= 0 && nonZero < size) {
        final int degree = exponents[nonZero];
        bound[nonZero] = bound[nonZero] == 0 ? degree : Math.min(bound[nonZero], degree);
      }
    }
    return leading;
  }

  /**
   * Test if a system of polynomials with rational coefficients can have more than
   * <code>count</code> complex solutions. Their number, counted with multiplicities, is the number
   * of the monomials which are divisible by no leading monomial of a Groebner basis.
   *
   * @return <code>false</code> if the system isn't of this kind, has infinitely many solutions, or
   *         the Groebner basis takes too long
   */
  static boolean hasMoreSolutions(IAST termsEqualZero, IAST variables, int count,
      EvalEngine engine) {
    if (termsEqualZero.argSize() < variables.argSize() || !variables.forAll(x -> x.isSymbol())
        || !termsEqualZero.forAll(term -> PolynomialsUtils.isRationalPolynomial(term, variables))) {
      return false;
    }
    final IAST order = solvingOrder(termsEqualZero, variables, F.CEmptyList);
    final int size = order.argSize();
    final int[] bound = new int[size];
    final List<int[]> leading = leadingMonomials(termsEqualZero, order, bound, engine);
    if (leading == null) {
      return false;
    }
    long box = 1;
    for (int degree : bound) {
      box *= degree;
      if (box == 0 || box > 100L * MAX_COUNTED_SOLUTIONS) {
        return false;
      }
    }
    int solutions = 0;
    final int[] monomial = new int[size];
    for (long k = 0; k < box && solutions <= count; k++) {
      long rest = k;
      for (int i = 0; i < size; i++) {
        monomial[i] = (int) (rest % bound[i]);
        rest /= bound[i];
      }
      boolean reducible = false;
      for (int[] exponents : leading) {
        boolean divides = true;
        for (int i = 0; i < size && divides; i++) {
          divides = exponents[i] <= monomial[i];
        }
        if (divides) {
          reducible = true;
          break;
        }
      }
      if (!reducible) {
        solutions++;
      }
    }
    return solutions > count && solutions <= MAX_COUNTED_SOLUTIONS;
  }

  /**
   * The integer or prime solutions of a system. The polynomial equations determine finitely many
   * values of the variables, which the other conditions filter. Each value is an integer root of a
   * polynomial with rational coefficients, so the solutions are complete and an empty list proves
   * that there are none.
   *
   * @param conditions the equations and the other conditions
   * @param variables the variables
   * @param domain the domain of the variables
   * @return the list <code>{{x->x1, y->y1}, ...}</code> of the solutions in canonical order, or
   *         {@link F#NIL} if the polynomial equations don't determine the variables or a condition
   *         isn't decided
   */
  static @AllowNIL IAST solveIntegers(IAST conditions, IAST variables, IntegerDomain domain,
      EvalEngine engine) {
    if (!variables.forAll(x -> x.isSymbol())) {
      return F.NIL;
    }
    final IASTAppendable termsEqualZero = F.ListAlloc(conditions.argSize());
    final IASTAppendable filters = F.ast(S.And, conditions.argSize());
    for (IExpr condition : conditions) {
      final IExpr term = condition.isEqual() && condition.isAST2()
          ? engine.evaluate(F.Subtract(condition.first(), condition.second()))
          : F.NIL;
      final IAST terms =
          term.isPresent() ? IntegerSystem.rationalParts(term, variables, engine) : F.NIL;
      if (terms.isPresent()) {
        termsEqualZero.appendArgs(terms);
      } else {
        filters.append(condition);
      }
    }
    if (termsEqualZero.isEmpty()) {
      return F.NIL;
    }
    final IAST order = solvingOrder(termsEqualZero, variables, variables);
    final IAST basis = triangularBasis(termsEqualZero, order);
    if (basis.isNIL()) {
      return F.NIL;
    }
    if (isInconsistent(basis)) {
      return F.CEmptyList;
    }
    final IAST solutions = integerValues(basis, order, domain, engine);
    if (solutions.isNIL()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : inOrderOf(variables, solutions)) {
      final IExpr allowed = engine.evalQuiet(F.subst(filters, (IAST) solution));
      if (allowed.isTrue()) {
        result.append(solution);
      } else if (!allowed.isFalse()) {
        return F.NIL;
      }
    }
    EvalAttributes.sort(result);
    return result;
  }

  /** The values of the variables one after the other, {@link F#NIL} if one has infinitely many. */
  private static @AllowNIL IAST integerValues(IAST basis, IAST variables, IntegerDomain domain,
      EvalEngine engine) {
    List<IAST> solutions = new ArrayList<>();
    solutions.add(F.CEmptyList);
    // without a value for the earlier variables there is no solution, whatever the others are
    for (int i = 1; i < variables.size() && !solutions.isEmpty(); i++) {
      final IExpr variable = variables.get(i);
      final IAST later = variables.subList(i + 1);
      final IAST polynomials = basis.select(
          p -> !p.isFree(variable, true) && later.forAll(v -> p.isFree(v, true)));
      final List<IAST> extended = new ArrayList<>();
      for (IAST solution : solutions) {
        engine.checkTimeLimit();
        Set<IInteger> values = null;
        for (IExpr polynomial : polynomials) {
          final IExpr value = engine.evaluate(F.Expand(F.subst(polynomial, solution)));
          if (value.isZero()) {
            continue;
          }
          if (value.isNumber()) {
            values = Collections.emptySet();
            break;
          }
          final List<IInteger> roots = PolynomialsUtils.integerRoots(value, variable, engine);
          if (roots == null) {
            return F.NIL;
          }
          if (values == null) {
            values = new TreeSet<>(roots);
          } else {
            values.retainAll(roots);
          }
        }
        if (values == null) {
          return F.NIL;
        }
        for (IInteger value : values) {
          if (domain.accepts(value.toBigNumerator())) {
            extended.add(solution.appendClone(F.Rule(variable, value)));
          }
        }
      }
      solutions = extended;
    }
    final IASTAppendable result = F.ListAlloc(solutions.size());
    solutions.forEach(solution -> result.append(solution));
    return result;
  }

  /**
   * The lexicographic Groebner basis, whose polynomials have the first variable only, then the
   * first two and so on.
   *
   * @return {@link F#NIL} if it takes too long
   */
  private static @AllowNIL IAST triangularBasis(IAST termsEqualZero, IAST order) {
    final IExpr basis = TimeLimits.evaluateOrNil(
        F.GroebnerBasis(termsEqualZero, order.reverse(F.ListAlloc(order.argSize()))),
        BASIS_MILLIS);
    return basis.isList() && !basis.isEmptyList() ? (IAST) basis : F.NIL;
  }

  /** Whether the system with this basis has no solution, not even a complex one. */
  private static boolean isInconsistent(IAST basis) {
    return basis.exists(p -> p.isNumber() && !p.isZero());
  }

  /** The rules of each solution in the order of the variables of the statement. */
  private static IAST inOrderOf(IAST variables, IAST solutions) {
    return solutions.map(solution -> variables.map(
        v -> ((IAST) solution).findFirst(rule -> rule.first().equals(v) ? rule : F.NIL), 1), 1);
  }

  /**
   * The real variables first, so that the values of the other ones, which can be written with
   * roots of complex numbers, aren't needed for them. Then the variables which have an equation of
   * their own: <code>x^3-2</code> gives simpler values than the equation of <code>y==x^2+x</code>,
   * which is <code>y^3-6*y-6</code>.
   */
  static IAST solvingOrder(IAST termsEqualZero, IAST variables, IAST realVariables) {
    final List<IExpr> order = new ArrayList<>();
    variables.forEach(v -> order.add(v));
    order.sort(Comparator.comparingInt(v -> {
      final boolean ownEquation = termsEqualZero.exists(term -> !term.isFree(v, true)
          && variables.forAll(other -> other.equals(v) || term.isFree(other, true)));
      return (realVariables.contains(v) ? 0 : 2) + (ownEquation ? 0 : 1);
    }));
    return F.mapRange(0, order.size(), i -> order.get(i));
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
   * The values of the variable for which all polynomials are zero, once the values of the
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
    final List<IExpr> first = equations.get(0);
    final boolean real = realVariables.contains(variable);
    final IAST roots = real && first.stream().allMatch(IExpr::isRealResult) //
        ? realRoots(first, variable)
        : complexRoots(first, variable, real);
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

  /**
   * The different roots.
   *
   * @param realOnly only the roots whose value is real
   * @return {@link F#NIL} if not all roots are found
   */
  private @AllowNIL IAST complexRoots(List<IExpr> coefficients, IExpr variable,
      boolean realOnly) {
    final IASTAppendable roots = F.ListAlloc(coefficients.size());
    if (coefficients.size() == 2) {
      roots.append(engine.evaluate(
          F.Expand(F.Divide(F.Negate(coefficients.get(0)), coefficients.get(1)))));
    } else {
      final IExpr polynomial = polynomial(coefficients, variable);
      final IExpr solved = engine.evalQuiet(F.Solve(F.Equal(polynomial, F.C0), variable));
      if (!solved.isListOfLists()) {
        return F.NIL;
      }
      int count = 0;
      for (IExpr rules : (IAST) solved) {
        engine.checkTimeLimit();
        if (!rules.isList1() || !rules.first().isRuleAST()) {
          return F.NIL;
        }
        final IExpr root = rules.first().second();
        int known = 0;
        for (int i = 1; i < roots.size() && known == 0; i++) {
          known = zeroTest(F.Subtract(root, roots.get(i)));
        }
        if (known < 0) {
          return F.NIL;
        }
        if (known == 0) {
          final int multiplicity = multiplicity(coefficients, root);
          if (multiplicity <= 0) {
            return F.NIL;
          }
          count += multiplicity;
          roots.append(root);
        }
      }
      if (count != coefficients.size() - 1) {
        // a root is missing
        return F.NIL;
      }
    }
    if (!realOnly) {
      return roots;
    }
    final IASTAppendable result = F.ListAlloc(roots.argSize());
    for (IExpr root : roots) {
      final int zero = root.isRealResult() ? 1 : zeroTest(F.Im(root));
      if (zero < 0) {
        return F.NIL;
      }
      if (zero > 0) {
        result.append(root);
      }
    }
    return result;
  }

  /** The multiplicity of a root, <code>-1</code> if undecided and <code>0</code> if it is none. */
  private int multiplicity(List<IExpr> coefficients, IExpr root) {
    // the exact root: rounded values lose their digits where they cancel
    List<IExpr> derivative = coefficients;
    int multiplicity = 0;
    while (derivative.size() > 1) {
      final int zero = zeroTest(polynomial(derivative, root));
      if (zero < 0) {
        return -1;
      }
      if (zero == 0) {
        return multiplicity;
      }
      multiplicity++;
      final List<IExpr> next = new ArrayList<>(derivative.size() - 1);
      for (int i = 1; i < derivative.size(); i++) {
        next.add(F.Times(F.ZZ(i), derivative.get(i)));
      }
      derivative = next;
    }
    return multiplicity;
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
