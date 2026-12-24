package org.matheclipse.core.reduce;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.PolynomialsUtils;

/**
 * One step which makes a system over the integers smaller, for the systems which none of the other
 * methods reduces: an equation in one variable gives its values, an equation
 * <code>z == f(x,y)</code> eliminates <code>z</code>, a product which is zero is a case for each of
 * its factors, a polynomial <code>p(y)</code> which divides another one bounds <code>y</code>, and
 * the coefficients of an irrational constant have to be zero on their own. The smaller systems are
 * reduced by the caller.
 *
 * <p>
 * All or nothing: if one of the cases isn't reduced, the system isn't.
 */
public final class IntegerSystem {

  /** The limit in milliseconds for factoring a polynomial. */
  private static final long FACTOR_LIMIT = 2000L;

  /** The largest number of values of a bounded variable which are tried one after the other. */
  private static final int MAX_VALUES = 64;

  /** The largest bound of a variable whose values are tested for a division without remainder. */
  private static final int MAX_DIVISION_BOUND = 100000;

  private final IAST vars;
  private final ISymbol domain;
  private final BiFunction<IExpr, IAST, IExpr> reduce;
  private final EvalEngine engine;

  private IntegerSystem(IAST vars, ISymbol domain, BiFunction<IExpr, IAST, IExpr> reduce,
      EvalEngine engine) {
    this.vars = vars;
    this.domain = domain;
    this.reduce = reduce;
    this.engine = engine;
  }

  /**
   * Reduce a system over the {@link S#Integers} or {@link S#Primes}.
   *
   * @param reduce the reduction of a smaller system in the given variables, {@link F#NIL} if it
   *        isn't reduced
   * @return {@link F#NIL} if there is no such step, or one of the cases isn't reduced
   */
  public static @AllowNIL IExpr reduce(IExpr expr, IAST vars, ISymbol domain,
      BiFunction<IExpr, IAST, IExpr> reduce, EvalEngine engine) {
    engine.checkTimeLimit();
    final IntegerSystem system = new IntegerSystem(vars, domain, reduce, engine);
    if (expr.isOr()) {
      return system.cases((IAST) expr);
    }
    final IAST conditions = expr.isAnd() ? ((IAST) expr).setAtCopy(0, S.List) : F.list(expr);
    return system.reduceConditions(conditions);
  }

  /**
   * Replace the equations with irrational constants by those of their rational parts, see
   * {@link #rationalParts(IExpr, IAST, EvalEngine)}.
   *
   * @return {@link F#NIL} if there is no such equation in the conjunction
   */
  public static @AllowNIL IExpr withRationalParts(IExpr expr, IAST vars, EvalEngine engine) {
    final IAST conditions = expr.isAnd() ? (IAST) expr : F.list(expr);
    final IASTAppendable result = F.AndAlloc(conditions.argSize() + 4);
    boolean evaled = false;
    for (IExpr condition : conditions) {
      if (condition.isEqual() && condition.isAST2()
          && !condition.isFree(x -> x.isTranscendental() == COMPARE_TERNARY.TRUE
              || x == S.GoldenRatio || isRadical(x), false)) {
        final IExpr difference =
            engine.evaluate(F.Expand(F.Subtract(condition.first(), condition.second())));
        final IAST parts = rationalParts(difference, vars, engine);
        if (parts.isPresent()) {
          parts.forEach(part -> result.append(F.Equal(part, F.C0)));
          evaled = true;
          continue;
        }
      }
      result.append(condition);
    }
    return evaled ? engine.evaluate(result.oneIdentity1()) : F.NIL;
  }

  private @AllowNIL IExpr reduceConditions(IAST conditions) {
    final int or = conditions.indexOf(IExpr::isOr);
    if (or > 0) {
      final IAST rest = conditions.removeAtCopy(or);
      return cases(((IAST) conditions.get(or)).map(x -> and(rest.appendClone(x)), 1));
    }
    final List<IExpr> polynomials = new ArrayList<IExpr>();
    for (IExpr condition : conditions) {
      polynomials.add(condition.isEqual() ? zeroForm(condition) : F.NIL);
    }
    for (IExpr polynomial : polynomials) {
      if (polynomial.isPresent() && primitivePolynomial(polynomial).isNumber()) {
        return S.False;
      }
    }
    IExpr result = valuesOfOneVariable(conditions, polynomials);
    if (result.isNIL()) {
      result = finiteSubsystem(conditions);
    }
    if (result.isNIL()) {
      result = divisibleCoefficient(conditions, polynomials);
    }
    if (result.isNIL() && domain == S.Integers) {
      result = eliminateVariable(conditions, polynomials);
    }
    if (result.isNIL()) {
      result = factors(conditions, polynomials);
    }
    if (result.isNIL()) {
      result = withoutTrueInequations(conditions);
    }
    if (result.isNIL()) {
      result = boundedVariable(conditions);
    }
    return result;
  }

  private static IExpr and(IAST conditions) {
    return conditions.isEmpty() ? S.True : conditions.setAtCopy(0, S.And).oneIdentity1();
  }

  /** <code>lhs - rhs</code> of an equation which contains a variable. */
  private @AllowNIL IExpr zeroForm(IExpr equation) {
    if (!equation.isAST2()) {
      return F.NIL;
    }
    final IExpr difference =
        engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
    return difference.isPolynomial(vars) && !isFreeOfVariables(difference) ? difference : F.NIL;
  }

  /**
   * The polynomial of an equation with integer coefficients, divided by the common divisor of the
   * coefficients of the variables. If this doesn't divide the constant term, like in
   * <code>2*x*y-4*z==3</code>, the equation has no solution.
   *
   * @return a number which isn't zero if there is no solution, {@link F#NIL} if the coefficients
   *         aren't rational
   */
  private @AllowNIL IExpr primitivePolynomial(IExpr polynomial) {
    if (!PolynomialsUtils.isRationalPolynomial(polynomial, vars)) {
      return F.NIL;
    }
    final IExpr integral =
        IntegerEquation.integerPolynomial(F.Equal(polynomial, F.C0), vars, engine);
    if (integral.isNIL()) {
      return F.NIL;
    }
    IExpr divisor = F.C0;
    IExpr constant = F.C0;
    for (IExpr term : integral.isPlus() ? (IAST) integral : F.list(integral)) {
      if (term.isInteger()) {
        constant = term;
      } else {
        final IExpr factor = term.isTimes() && term.first().isInteger() ? term.first() : F.C1;
        divisor = engine.evaluate(F.GCD(divisor, factor));
      }
    }
    if (divisor.isZero() || divisor.isOne()) {
      return integral;
    }
    return engine.evaluate(F.Mod(constant, divisor)).isZero()
        ? engine.evaluate(F.Expand(F.Divide(integral, divisor)))
        : F.C1;
  }

  /**
   * The relations which contain only some of the variables, if they have a few solutions: a case
   * for each of them.
   */
  private @AllowNIL IExpr finiteSubsystem(IAST conditions) {
    final Set<IExpr> tried = new TreeSet<IExpr>();
    for (IExpr equation : conditions) {
      final IAST variables = variablesOf(equation);
      if (!equation.isEqual() || variables.argSize() < 2
          || variables.argSize() == vars.argSize() || !tried.add(variables)) {
        continue;
      }
      final IAST own = conditions.select(c -> variablesOf(c).forAll(v -> variables.contains(v)));
      final IExpr solved = reduced(and(own), variables);
      if (solved.isFalse()) {
        return S.False;
      }
      final IAST points = solved.isOr() ? (IAST) solved : F.list(solved);
      if (solved.isNIL() || points.argSize() > MAX_VALUES || !points.forAll(point -> //
          point.isAnd() && point.argSize() == variables.argSize() && ((IAST) point).forAll(
              x -> x.isEqual() && x.second().isInteger() && variables.contains(x.first())))) {
        continue;
      }
      final IAST rest = conditions.select(c -> !variablesOf(c).forAll(v -> variables.contains(v)));
      final IAST others = vars.select(v -> !variables.contains(v));
      final Set<IExpr> branches = new LinkedHashSet<IExpr>();
      for (IExpr point : points) {
        engine.checkTimeLimit();
        IExpr system = and(rest);
        for (IExpr x : (IAST) point) {
          system = F.subst(system, x.first(), x.second());
        }
        Set<IExpr> solutions = new LinkedHashSet<IExpr>();
        final IExpr remaining = reduced(system, others);
        if (remaining.isNIL()) {
          return F.NIL;
        }
        addBranches(remaining, solutions);
        for (IExpr x : (IAST) point) {
          final Set<IExpr> extended = new LinkedHashSet<IExpr>();
          solutions.forEach(s -> addSolved(s, x.first(), x.second(), extended));
          solutions = extended;
        }
        branches.addAll(solutions);
      }
      return or(branches);
    }
    return F.NIL;
  }

  private boolean isFreeOfVariables(IExpr expr) {
    return vars.forAll(v -> expr.isFree(v, true));
  }

  private IAST variablesOf(IExpr expr) {
    return vars.select(v -> !expr.isFree(v, true));
  }

  /** The reduction of a smaller system, which may already be decided. */
  private @AllowNIL IExpr reduced(IExpr system, IAST variables) {
    final IExpr evaluated = engine.evaluate(system);
    if (evaluated.isTrue() || evaluated.isFalse()) {
      return evaluated;
    }
    if (variables.isEmpty() || vars.forAll(v -> evaluated.isFree(v, true))) {
      // the statement isn't decided
      return F.NIL;
    }
    final IExpr result = reduce.apply(evaluated, variables);
    return result.isPresent() && result.isFree(S.Reduce) ? result : F.NIL;
  }

  private @AllowNIL IExpr cases(IAST alternatives) {
    final Set<IExpr> branches = new LinkedHashSet<IExpr>();
    for (IExpr alternative : alternatives) {
      final IExpr result = reduced(alternative, vars);
      if (result.isNIL() || result.isTrue()) {
        return result;
      }
      addBranches(result, branches);
    }
    return or(branches);
  }

  private static void addBranches(IExpr result, Set<IExpr> branches) {
    if (result.isOr()) {
      ((IAST) result).forEach(branches::add);
    } else if (!result.isFalse()) {
      branches.add(result);
    }
  }

  /** The disjunction of the branches, without those which are a special case of another one. */
  private static IExpr or(Set<IExpr> branches) {
    final List<Set<IExpr>> parts = new ArrayList<Set<IExpr>>();
    for (IExpr branch : branches) {
      final Set<IExpr> relations = new TreeSet<IExpr>();
      if (branch.isAnd()) {
        ((IAST) branch).forEach(relations::add);
      } else {
        relations.add(branch);
      }
      parts.add(relations);
    }
    final IASTAppendable result = F.OrAlloc(branches.size());
    int i = 0;
    for (IExpr branch : branches) {
      boolean special = false;
      for (int k = 0; k < parts.size() && !special; k++) {
        special = k != i && parts.get(i).size() > parts.get(k).size()
            && parts.get(i).containsAll(parts.get(k));
      }
      if (!special) {
        result.append(branch);
      }
      i++;
    }
    EvalAttributes.sort(result);
    return result.isEmpty() ? S.False : result.oneIdentity0();
  }

  /** An equation in one variable: a case for each of its integer roots. */
  private @AllowNIL IExpr valuesOfOneVariable(IAST conditions, List<IExpr> polynomials) {
    if (vars.argSize() == 1 && conditions.argSize() == 1) {
      return F.NIL;
    }
    for (int i = 0; i < polynomials.size(); i++) {
      final IExpr polynomial = polynomials.get(i);
      if (polynomial.isNIL()) {
        continue;
      }
      final IAST variables = variablesOf(polynomial);
      if (variables.argSize() == 1) {
        final List<IInteger> roots =
            PolynomialsUtils.integerRoots(polynomial, variables.arg1(), engine);
        if (roots != null) {
          return substituteValues(variables.arg1(), new LinkedHashSet<IExpr>(roots),
              conditions.removeAtCopy(i + 1));
        }
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr substituteValues(IExpr variable, Set<IExpr> values, IAST conditions) {
    final IAST others = vars.select(v -> !v.equals(variable));
    final Set<IExpr> branches = new LinkedHashSet<IExpr>();
    for (IExpr value : values) {
      engine.checkTimeLimit();
      if (domain == S.Primes && !engine.evaluate(F.PrimeQ(value)).isTrue()) {
        continue;
      }
      final IExpr rest = reduced(F.subst(and(conditions), variable, value), others);
      if (rest.isNIL()) {
        return F.NIL;
      }
      addSolved(rest, variable, value, branches);
    }
    return or(branches);
  }

  /** Append <code>variable == value</code> to each branch, with the values of the branch. */
  private void addSolved(IExpr rest, IExpr variable, IExpr value, Set<IExpr> branches) {
    if (rest.isFalse()) {
      return;
    }
    for (IExpr branch : rest.isOr() ? (IAST) rest : F.list(rest)) {
      final IAST relations =
          branch.isTrue() ? F.CEmptyList : branch.isAnd() ? (IAST) branch : F.list(branch);
      IExpr solved = value;
      for (int pass = 0; pass < vars.argSize() && !solved.isNumber(); pass++) {
        for (IExpr relation : relations) {
          if (relation.isEqual() && vars.contains(relation.first())) {
            solved = F.subst(solved, relation.first(), relation.second());
          }
        }
      }
      final IExpr solvedValue = engine.evaluate(F.Expand(solved));
      final IASTAppendable result = F.AndAlloc(relations.argSize() + 1);
      // the variables in their order, after the conditions of the parameters
      relations.forEach(relation -> {
        if (!relation.isEqual() || !vars.contains(relation.first())) {
          result.append(relation);
        }
      });
      for (IExpr v : vars) {
        if (v.equals(variable)) {
          result.append(F.Equal(variable, solvedValue));
        }
        relations.forEach(relation -> {
          if (relation.isEqual() && relation.first().equals(v)) {
            result.append(relation);
          }
        });
      }
      branches.add(result.oneIdentity1());
    }
  }

  /**
   * An equation which is linear in a variable with a constant coefficient, like
   * <code>z == x*y-1</code>, eliminates the variable. For a coefficient other than <code>1</code>
   * the value has to be an integer.
   */
  private @AllowNIL IExpr eliminateVariable(IAST conditions, List<IExpr> polynomials) {
    int position = -1;
    IExpr eliminated = null;
    IExpr solution = null;
    IInteger denominator = null;
    int bestCost = Integer.MAX_VALUE;
    for (int i = 0; i < polynomials.size(); i++) {
      final IExpr polynomial = polynomials.get(i);
      if (polynomial.isNIL() || variablesOf(polynomial).argSize() < 2) {
        continue;
      }
      final IExpr integral = primitivePolynomial(polynomial);
      if (integral.isNIL()) {
        continue;
      }
      for (IExpr variable : variablesOf(integral)) {
        final IExpr coefficient = engine.evaluate(F.Coefficient(integral, variable, F.C1));
        if (!coefficient.isInteger() || coefficient.isZero()) {
          continue;
        }
        final IExpr rest = engine
            .evaluate(F.Expand(F.Subtract(integral, F.Times(coefficient, variable))));
        if (!rest.isFree(variable, true)) {
          continue;
        }
        final IInteger divisor = ((IInteger) coefficient).abs();
        final int degree = totalDegree(rest);
        final int cost = 4 * degree + (divisor.isOne() ? 0 : 2);
        if (degree > 0 && cost < bestCost) {
          bestCost = cost;
          position = i;
          eliminated = variable;
          denominator = divisor;
          solution = ((IInteger) coefficient).isNegative() ? rest
              : engine.evaluate(F.Expand(F.Negate(rest)));
        }
      }
    }
    if (eliminated == null || (conditions.argSize() == 1 && !denominator.isOne())) {
      return F.NIL;
    }
    final IExpr variable = eliminated;
    final IExpr value = engine.evaluate(F.Expand(F.Divide(solution, denominator)));
    final IASTAppendable system = F.ListAlloc(conditions.argSize());
    if (!denominator.isOne()) {
      system.append(F.Equal(F.Mod(solution, denominator), F.C0));
    }
    for (IExpr condition : conditions.removeAtCopy(position + 1)) {
      final IExpr replaced = F.subst(condition, variable, value);
      if (!condition.isFree(variable, true) && replaced.isAST2()
          && replaced.isComparatorFunction()) {
        // integer coefficients again
        final IInteger power = (IInteger) denominator.pow(Math.max(1,
            engine.evaluate(F.Exponent(condition.first(), variable)).toIntDefault(1)));
        system.append(F.binaryAST2(replaced.head(),
            F.Expand(F.Times(power, F.Subtract(replaced.first(), replaced.second()))), F.C0));
      } else {
        system.append(replaced);
      }
    }
    final IExpr rest = reduced(and(system), vars.select(v -> !v.equals(variable)));
    if (rest.isNIL()) {
      return F.NIL;
    }
    final Set<IExpr> branches = new LinkedHashSet<IExpr>();
    addSolved(rest, variable, value, branches);
    return or(branches);
  }

  /**
   * An equation <code>p(y)*x+q(y) == 0</code>: the integer <code>p(y)</code> divides
   * <code>q(y)</code> and so the remainder <code>r(y)</code> of <code>c*q(y)</code> by
   * <code>p(y)</code>, which has a lower degree. This holds for finitely many <code>y</code> only,
   * because <code>|p(y)| &lt;= |r(y)|</code> or one of them is zero:
   * <code>(1-y^2)*x+20*y-7 == 0</code> has solutions for <code>y == 0</code> and
   * <code>y == 2</code> only.
   */
  private @AllowNIL IExpr divisibleCoefficient(IAST conditions, List<IExpr> polynomials) {
    for (int i = 0; i < polynomials.size(); i++) {
      if (polynomials.get(i).isNIL() || variablesOf(polynomials.get(i)).argSize() != 2) {
        continue;
      }
      final IExpr polynomial = primitivePolynomial(polynomials.get(i));
      final IAST variables = variablesOf(polynomials.get(i));
      if (polynomial.isNIL()) {
        continue;
      }
      for (int k = 1; k <= 2; k++) {
        final IExpr x = variables.get(k);
        final IExpr y = variables.get(3 - k);
        final IExpr linear = engine.evaluate(F.CoefficientList(polynomial, x));
        if (!linear.isList2()) {
          continue;
        }
        final BigInteger[] q = coefficients(linear.first(), y);
        final BigInteger[] p = coefficients(linear.second(), y);
        if (p == null || q == null || p.length < 2) {
          continue;
        }
        final Set<IExpr> values = divisorValues(p, q);
        if (values != null) {
          return substituteValues(y, values, conditions);
        }
      }
    }
    return F.NIL;
  }

  /** @return <code>null</code> if one of the coefficients isn't an integer */
  private BigInteger[] coefficients(IExpr polynomial, IExpr y) {
    final IExpr list = engine.evaluate(F.CoefficientList(polynomial, y));
    if (!list.isList() || !((IAST) list).forAll(IExpr::isInteger)) {
      return null;
    }
    return ((IAST) list).stream().map(x -> ((IInteger) x).toBigNumerator())
        .toArray(BigInteger[]::new);
  }

  /**
   * The integers <code>y</code> for which <code>p(y)</code> is zero or divides <code>q(y)</code>.
   *
   * @param p the coefficients of a polynomial which isn't constant, the lowest degree first
   * @return <code>null</code> if these are infinitely many or too many to test
   */
  private Set<IExpr> divisorValues(BigInteger[] p, BigInteger[] q) {
    final BigInteger lead = p[p.length - 1];
    BigInteger[] r = q.clone();
    int degree = r.length - 1;
    while (degree >= p.length - 1) {
      final BigInteger factor = r[degree];
      for (int i = 0; i <= degree; i++) {
        r[i] = r[i].multiply(lead);
      }
      for (int i = 0; i < p.length; i++) {
        final int k = degree - p.length + 1 + i;
        r[k] = r[k].subtract(factor.multiply(p[i]));
      }
      degree--;
    }
    while (degree >= 0 && r[degree].signum() == 0) {
      degree--;
    }
    if (degree < 0) {
      return null;
    }
    // beyond the largest root of p^2-r^2 the remainder is smaller than p and not zero beyond its
    // own largest root
    final BigInteger[] difference = new BigInteger[2 * p.length - 1];
    java.util.Arrays.fill(difference, BigInteger.ZERO);
    for (int i = 0; i < p.length; i++) {
      for (int k = 0; k < p.length; k++) {
        difference[i + k] = difference[i + k].add(p[i].multiply(p[k]));
      }
    }
    for (int i = 0; i <= degree; i++) {
      for (int k = 0; k <= degree; k++) {
        difference[i + k] = difference[i + k].subtract(r[i].multiply(r[k]));
      }
    }
    final double bound = Math.max(Math.max(rootBound(p, p.length - 1), rootBound(r, degree)),
        rootBound(difference, difference.length - 1));
    if (!(bound < MAX_DIVISION_BOUND)) {
      return null;
    }
    final int last = (int) Math.ceil(bound) + 1;
    final Set<IExpr> values = new LinkedHashSet<IExpr>();
    for (int y = -last; y <= last; y++) {
      final BigInteger value = BigInteger.valueOf(y);
      final BigInteger divisor = valueAt(p, value);
      if (divisor.signum() == 0 || valueAt(q, value).mod(divisor.abs()).signum() == 0) {
        values.add(F.ZZ(y));
        if (values.size() > MAX_VALUES) {
          return null;
        }
      }
    }
    return values;
  }

  private static BigInteger valueAt(BigInteger[] coefficients, BigInteger y) {
    BigInteger value = BigInteger.ZERO;
    for (int i = coefficients.length - 1; i >= 0; i--) {
      value = value.multiply(y).add(coefficients[i]);
    }
    return value;
  }

  /**
   * An upper bound for the absolute values of the roots of a polynomial, twice the maximum of
   * <code>|a(n-k)/a(n)|^(1/k)</code>.
   */
  private static double rootBound(BigInteger[] coefficients, int degree) {
    final double lead = Math.abs(coefficients[degree].doubleValue());
    double bound = 0.0;
    for (int k = 1; k <= degree; k++) {
      final double ratio = Math.abs(coefficients[degree - k].doubleValue()) / lead;
      bound = Math.max(bound, Math.pow(ratio, 1.0 / k));
    }
    return 2.0 * bound * (1.0 + 1.0e-9);
  }

  private int totalDegree(IExpr polynomial) {
    int degree = 0;
    for (IExpr v : vars) {
      if (!polynomial.isFree(v, true)) {
        degree += Math.max(1, engine.evaluate(F.Exponent(polynomial, v)).toIntDefault(1));
      }
    }
    return degree;
  }

  /** A product which is zero: a case for each of its factors. */
  private @AllowNIL IExpr factors(IAST conditions, List<IExpr> polynomials) {
    for (int i = 0; i < polynomials.size(); i++) {
      final IExpr polynomial = polynomials.get(i);
      if (polynomial.isNIL()) {
        continue;
      }
      final IExpr factorList = TimeLimits.evaluateOrNil(F.FactorList(polynomial), FACTOR_LIMIT);
      if (!factorList.isListOfLists()) {
        continue;
      }
      final IASTAppendable factors = F.ListAlloc(factorList.argSize());
      int powers = 0;
      for (IExpr pair : (IAST) factorList) {
        if (!isFreeOfVariables(pair.first())) {
          factors.append(pair.first());
          powers += pair.second().toIntDefault(1);
        }
      }
      if (powers > 1) {
        final IAST rest = conditions.removeAtCopy(i + 1);
        return cases(factors.map(f -> and(rest.appendClone(F.Equal(f, F.C0))), 1));
      }
    }
    return F.NIL;
  }

  /** An inequation <code>f != g</code> always holds if <code>f == g</code> has no solution. */
  private @AllowNIL IExpr withoutTrueInequations(IAST conditions) {
    for (int i = 1; i < conditions.size(); i++) {
      final IExpr condition = conditions.get(i);
      if (condition.isAST(S.Unequal, 3)) {
        final IAST variables = variablesOf(condition);
        if (!variables.isEmpty()
            && reduced(F.Equal(condition.first(), condition.second()), variables).isFalse()) {
          final IAST rest = conditions.removeAtCopy(i);
          return rest.isEmpty()
              ? F.Element(vars.isList1() ? vars.arg1() : vars.setAtCopy(0, S.Alternatives), domain)
              : reduced(and(rest), vars);
        }
      }
    }
    return F.NIL;
  }

  /** A variable with a few values, because of the relations which contain no other variable. */
  private @AllowNIL IExpr boundedVariable(IAST conditions) {
    if (vars.argSize() == 1) {
      return F.NIL;
    }
    for (IExpr variable : vars) {
      final IAST own = conditions.select(c -> variablesOf(c).equals(F.list(variable)));
      if (own.isEmpty()) {
        continue;
      }
      final IExpr values = reduced(and(own), F.list(variable));
      if (values.isFalse()) {
        return S.False;
      }
      final IAST alternatives = values.isOr() ? (IAST) values : F.list(values);
      if (values.isNIL() || alternatives.argSize() > MAX_VALUES || !alternatives.forAll(
          x -> x.isEqual() && x.first().equals(variable) && x.second().isInteger())) {
        continue;
      }
      final Set<IExpr> integers = new LinkedHashSet<IExpr>();
      alternatives.forEach(x -> integers.add(x.second()));
      return substituteValues(variable, integers,
          conditions.select(c -> !variablesOf(c).equals(F.list(variable))));
    }
    return F.NIL;
  }

  /**
   * The solved form of a reduction over the {@link S#Integers} as lists of rules. A variable for
   * which the reduction gives no value, but which is in a relation or in the value of another
   * variable, becomes a parameter <code>C(k)</code>: <code>x &gt;= 3</code> is
   * <code>x -&gt; ConditionalExpression(C(1), C(1)∈Integers &amp;&amp; C(1) &gt;= 3)</code>.
   *
   * @return {@link F#NIL} if <code>reduced</code> isn't a solved form
   */
  public static @AllowNIL IAST toRules(IExpr reduced, IAST vars, EvalEngine engine) {
    if (reduced.isFalse()) {
      return F.CEmptyList;
    }
    if (reduced.isTrue()) {
      return F.NIL;
    }
    final IASTAppendable solutions = F.ListAlloc();
    for (IExpr branch : reduced.isOr() ? (IAST) reduced : F.list(reduced)) {
      final IAST relations = branch.isAnd() ? (IAST) branch : F.list(branch);
      final java.util.Map<IExpr, IExpr> values = new java.util.HashMap<IExpr, IExpr>();
      final IASTAppendable conditions = F.AndAlloc(relations.argSize() + 1);
      for (IExpr relation : relations) {
        if (relation.isEqual() && relation.isAST2() && vars.contains(relation.first())) {
          if (values.put(relation.first(), relation.second()) != null) {
            return F.NIL;
          }
        } else if (!relation.isAST(S.Element, 3)) {
          conditions.append(relation);
        } else if (relation.second() != S.Integers) {
          return F.NIL;
        }
      }
      // the parameters: those of the reduction, and the variables without a value
      final Set<IExpr> parameters = new TreeSet<IExpr>();
      branch.isFree(x -> {
        if (x.isAST(S.C, 2)) {
          parameters.add(x);
        }
        return false;
      }, false);
      int next = 1;
      for (IExpr parameter : parameters) {
        next = Math.max(next, parameter.first().toIntDefault(0) + 1);
      }
      final IASTAppendable toParameters = F.ListAlloc();
      // v∈Integers alone is no condition
      final IAST constraints = relations.select(relation -> !relation.isAST(S.Element, 3));
      for (IExpr v : vars) {
        if (!values.containsKey(v) && !constraints.isFree(v, true)) {
          final IExpr parameter = F.C(next++);
          parameters.add(parameter);
          values.put(v, parameter);
          toParameters.append(F.Rule(v, parameter));
        }
      }
      if (values.values().stream().anyMatch(
          x -> vars.exists(v -> values.containsKey(v) && toParameters.forAll(
              rule -> !rule.first().equals(v)) && !x.isFree(v, true)))) {
        // a value which contains another solved variable
        return F.NIL;
      }
      IExpr condition = S.True;
      if (!parameters.isEmpty()) {
        final IASTAppendable alternatives = F.ast(S.Alternatives, parameters.size());
        parameters.forEach(alternatives::append);
        conditions.append(1, F.Element(alternatives.oneIdentity1(), S.Integers));
      }
      if (!conditions.isEmpty()) {
        condition = conditions.oneIdentity1().replaceAll(toParameters)
            .orElse(conditions.oneIdentity1());
      }
      final IASTAppendable rules = F.ListAlloc(vars.argSize());
      for (IExpr v : vars) {
        final IExpr value = values.get(v);
        if (value != null) {
          final IExpr replaced = value.replaceAll(toParameters).orElse(value);
          rules.append(F.Rule(v,
              condition.isTrue() ? replaced : F.ConditionalExpression(replaced, condition)));
        }
      }
      if (rules.isEmpty()) {
        return F.NIL;
      }
      solutions.append(engine.evaluate(rules));
    }
    EvalAttributes.sort(solutions);
    return solutions;
  }

  /**
   * The polynomials with rational coefficients which are zero for the same rational values of the
   * variables as <code>term</code>: <code>term</code> itself, or its coefficients with respect to
   * irrational constants whose powers are linearly independent over the rational numbers.
   * <code>x^3-E*x+1</code> is zero if <code>x^3+1</code> and <code>x</code> are zero, because
   * <code>E</code> is transcendental, also over the algebraic numbers. The products of the powers
   * with exponents between <code>0</code> and <code>1</code> of square-free numbers without a
   * common factor, like <code>2^(1/3)*Sqrt(15)</code>, are independent (Besicovitch). Whether two
   * transcendental constants, like <code>E</code> and <code>Pi</code>, are independent isn't
   * known.
   *
   * @return {@link F#NIL} if <code>term</code> isn't of this kind
   */
  public static @AllowNIL IAST rationalParts(IExpr term, IAST variables, EvalEngine engine) {
    if (PolynomialsUtils.isRationalPolynomial(term, variables)) {
      return F.list(term);
    }
    final IExpr expr = term.isFree(S.GoldenRatio, true) ? term
        : engine.evaluate(
            F.Expand(F.subst(term, S.GoldenRatio, F.Times(F.C1D2, F.Plus(F.C1, F.CSqrt5)))));
    final Set<IExpr> constants = new TreeSet<IExpr>();
    final Set<IExpr> bases = new TreeSet<IExpr>();
    expr.isFree(x -> {
      if (x.isSymbol() && x.isTranscendental() == COMPARE_TERNARY.TRUE) {
        constants.add(x);
      } else if (isRadical(x)) {
        bases.add(x.base());
      }
      return false;
    }, false);
    if (constants.size() > 1 || constants.size() + bases.size() == 0) {
      return F.NIL;
    }
    IExpr product = F.C1;
    for (IExpr base : bases) {
      if (!engine.evaluate(F.unaryAST1(S.SquareFreeQ, base)).isTrue()
          || !engine.evaluate(F.GCD(product, base)).isOne()) {
        return F.NIL;
      }
      product = engine.evaluate(F.Times(product, base));
    }
    // each different power is a symbol of its own: base^(-2/3) is base^(1/3)/base
    final java.util.Map<IExpr, IExpr> symbols = new java.util.HashMap<IExpr, IExpr>();
    IExpr polynomial = F.subst(expr, x -> {
      if (isRadical(x)) {
        final IInteger floor = ((IRational) x.exponent()).floor();
        final IExpr power = F.Power(x.base(), engine.evaluate(F.Subtract(x.exponent(), floor)));
        return F.Times(F.Power(x.base(), floor),
            symbols.computeIfAbsent(power, p -> F.Dummy("c" + symbols.size())));
      }
      return F.NIL;
    });
    final IASTAppendable unknowns = F.ListAlloc(symbols.size() + 1);
    symbols.values().forEach(unknowns::append);
    if (!constants.isEmpty()) {
      final IExpr constant = constants.iterator().next();
      final IExpr c = F.Dummy("c");
      polynomial = F.subst(polynomial, constant, c);
      unknowns.append(c);
    }
    polynomial = engine.evaluate(F.Expand(polynomial));
    final IAST all = variables.copyAppendable();
    ((IASTAppendable) all).appendArgs(unknowns);
    if (!PolynomialsUtils.isRationalPolynomial(polynomial, all)) {
      return F.NIL;
    }
    final IExpr coefficients = engine.evaluate(F.CoefficientRules(polynomial, unknowns));
    if (!coefficients.isList()) {
      return F.NIL;
    }
    return ((IAST) coefficients).select(x -> x.isRuleAST() && !x.second().isZero())
        .map(rule -> rule.second(), 1);
  }

  private static boolean isRadical(IExpr x) {
    return x.isPower() && x.exponent().isFraction() && x.base().isInteger()
        && x.base().isPositive();
  }
}
