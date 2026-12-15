package org.matheclipse.core.reduce;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.polynomials.GroebnerBasisJAS;
import edu.jas.arith.Modular;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;

/**
 * The solutions of a system of polynomial equations and inequations with integer coefficients in
 * the residue class ring <code>Z/mZ</code>, without enumerating all <code>m^n</code> residue tuples.
 *
 * <p>
 * <b>A prime modulus.</b> Over the field <code>GF(p)</code> the lexicographic Groebner basis of the
 * equations contains a polynomial in the smallest variable alone, unless that variable is free on
 * the solution set. Each root of a polynomial of the basis in one variable is substituted, and the
 * rest of the system is solved for the other variables. A basis whose polynomials are each linear
 * in a different greatest variable with a constant coefficient describes the graph of a polynomial
 * map: the variables which aren't greatest in any polynomial are free, and the others are given by
 * them, <code>x == 4 + 1007*y + 1006*z</code> modulo <code>1009</code>. A free variable of a
 * non-linear basis is enumerated for a small prime only.
 *
 * <p>
 * <b>A composite modulus.</b> The solutions modulo every prime <code>p</code> of the modulus are
 * lifted to the prime power <code>p^k</code> digit by digit: a solution <code>s</code> modulo
 * <code>q</code> lifts to the solutions <code>s + q*t</code> modulo <code>q*p</code> with
 * <code>t</code> in <code>{0,...,p-1}^n</code>, and every solution modulo <code>q*p</code> is such
 * a lift. The solutions modulo the prime powers are combined by the Chinese remainder theorem. This
 * needs a finite set of solutions modulo each prime.
 *
 * <p>
 * Every point of a finite solution set is checked against the equations, denominators and
 * inequations, and a parametric solution is checked by substitution. A system out of these
 * bounds is declined, never answered with a part of its solutions.
 */
public final class ModularSystemSolver {

  /**
   * The solutions of a system: a list of rule lists, one per branch. In a finite solution set every
   * branch assigns a residue to every variable; otherwise a branch gives some variables by
   * polynomials in the others, which are free.
   */
  public static final class Solution {
    private final IAST branches;
    private final boolean finite;

    private Solution(IAST branches, boolean finite) {
      this.branches = branches;
      this.finite = finite;
    }

    /** The list of rule lists. */
    public IAST branches() {
      return branches;
    }

    /** Whether every branch assigns a residue to every variable. */
    public boolean isFinite() {
      return finite;
    }
  }

  /** The number of solutions of a finite solution set. */
  private static final int MAX_SOLUTIONS = 100_000;

  /** The number of candidates which are tested while lifting to the prime powers. */
  private static final long MAX_LIFTS = 2_000_000L;

  /** The largest prime for which a free variable of a non-linear basis is enumerated. */
  private static final int MAX_ENUMERATED_PRIME = 1024;

  /** The number of Groebner bases of one system. */
  private static final int MAX_BASES = 2_000;

  /** The time of one Groebner basis. */
  private static final long MAX_BASIS_MILLIS = 3000L;

  /** The time of the factorization of the modulus. */
  private static final long MAX_FACTORIZATION_MILLIS = 2000L;

  private final IAST variables;
  private final EvalEngine engine;
  private final IntegerPolynomial[] equations;
  private final IntegerPolynomial[] denominators;
  private final IntegerPolynomial[] nonzero;
  private int bases = 0;

  /** Whether free variables are enumerated instead of being kept as parameters. */
  private boolean finiteOnly = false;

  /**
   * Whether a parametric branch is written for {@link S#Reduce}: the first variables are solved
   * for, the free variables become the parameters <code>C(k)</code> and the inequations are kept.
   */
  private boolean reduceForm = false;

  private ModularSystemSolver(IAST variables, IntegerPolynomial[] equations,
      IntegerPolynomial[] denominators, IntegerPolynomial[] nonzero, EvalEngine engine) {
    this.variables = variables;
    this.equations = equations;
    this.denominators = denominators;
    this.nonzero = nonzero;
    this.engine = engine;
  }

  /**
   * Solve <code>numerators == 0</code> with <code>denominators != 0</code> and
   * <code>nonzero != 0</code> modulo <code>modulus</code>.
   *
   * @param numerators polynomials with integer coefficients in the variables
   * @param denominators polynomials with integer coefficients in the variables, which must not be
   *        <code>0</code> modulo <code>modulus</code> at a solution
   * @param nonzero the left hand sides of the inequations <code>q != 0</code>, polynomials with
   *        integer coefficients
   * @param variables the variables
   * @param modulus a modulus greater than <code>1</code>
   * @return <code>null</code> if the system isn't solved this way
   */
  public static Solution solve(IAST numerators, IAST denominators, IAST nonzero, IAST variables,
      IInteger modulus, EvalEngine engine) {
    return solve(numerators, denominators, nonzero, variables, modulus, false, engine);
  }

  /**
   * Solve <code>numerators == 0</code> with <code>denominators != 0</code> and
   * <code>nonzero != 0</code> modulo <code>modulus</code>.
   *
   * @param reduceForm if <code>true</code> a parametric branch solves for the first variables and
   *        assigns the parameters <code>C(1), C(2), ...</code> to the free variables, the last free
   *        variable first; the inequations of such a branch are kept as
   *        <code>q != 0</code> entries in front of its rules
   * @return <code>null</code> if the system isn't solved this way
   * @see #solve(IAST, IAST, IAST, IAST, IInteger, EvalEngine)
   */
  public static Solution solve(IAST numerators, IAST denominators, IAST nonzero, IAST variables,
      IInteger modulus, boolean reduceForm, EvalEngine engine) {
    if (variables.isEmpty() || !variables.forAll(x -> x.isVariable())
        || modulus.compareTo(F.C1) <= 0) {
      return null;
    }
    IntegerPolynomial[] equationPolynomials = IntegerPolynomial.of(numerators, variables, engine);
    IntegerPolynomial[] denominatorPolynomials =
        IntegerPolynomial.of(denominators, variables, engine);
    IntegerPolynomial[] nonzeroPolynomials = IntegerPolynomial.of(nonzero, variables, engine);
    if (equationPolynomials == null || denominatorPolynomials == null
        || nonzeroPolynomials == null) {
      return null;
    }
    ModularSystemSolver solver = new ModularSystemSolver(variables, equationPolynomials,
        denominatorPolynomials, nonzeroPolynomials, engine);
    solver.reduceForm = reduceForm;
    try {
      return solver.solve(numerators, modulus.toBigNumerator());
    } catch (ArithmeticException ae) {
      return null;
    }
  }

  private Solution solve(IAST numerators, BigInteger modulus) {
    if (modulus.isProbablePrime(32)) {
      List<IAST> branches = new ArrayList<IAST>();
      if (!solvePrime(numerators, variables, F.CEmptyList, modulus, branches)) {
        return null;
      }
      boolean finite = true;
      for (IAST branch : branches) {
        if (branch.argSize() != variables.argSize() || !branch.forAll(r -> r.second().isInteger())) {
          finite = false;
          break;
        }
      }
      if (finite) {
        return finiteSolution(points(branches), modulus);
      }
      Solution parametric = parametricSolution(branches, modulus);
      if (parametric != null || modulus.compareTo(BigInteger.valueOf(MAX_ENUMERATED_PRIME)) > 0) {
        return parametric;
      }
      // the inequations or denominators restrict the free variables: enumerate them
      finiteOnly = true;
      bases = 0;
      branches.clear();
      if (!solvePrime(numerators, variables, F.CEmptyList, modulus, branches)) {
        return null;
      }
      List<BigInteger[]> points = points(branches);
      return points == null ? null : finiteSolution(points, modulus);
    }
    IExpr factorization = TimeLimits.call(engine, () -> F.ZZ(modulus).factorInteger(),
        MachineProfile.millis(MAX_FACTORIZATION_MILLIS), () -> F.NIL);
    if (!factorization.isList()) {
      return null;
    }
    finiteOnly = true;
    List<BigInteger[]> combined = new ArrayList<BigInteger[]>();
    combined.add(new BigInteger[variables.argSize()]);
    Arrays.fill(combined.get(0), BigInteger.ZERO);
    BigInteger combinedModulus = BigInteger.ONE;
    for (IExpr factor : (IAST) factorization) {
      BigInteger p = ((IInteger) factor.first()).toBigNumerator();
      int k = factor.second().toIntDefault();
      if (k <= 0 || !p.isProbablePrime(32)) {
        // GF(p) needs a prime
        return null;
      }
      List<IAST> branches = new ArrayList<IAST>();
      if (!solvePrime(numerators, variables, F.CEmptyList, p, branches)) {
        return null;
      }
      List<BigInteger[]> points = points(branches);
      if (points == null) {
        // a free variable modulo p
        return null;
      }
      points = lift(points, p, k);
      if (points == null || (long) combined.size() * points.size() > MAX_SOLUTIONS) {
        return null;
      }
      BigInteger pk = p.pow(k);
      BigInteger inverse = combinedModulus.modInverse(pk);
      List<BigInteger[]> next = new ArrayList<BigInteger[]>(combined.size() * points.size());
      for (BigInteger[] a : combined) {
        for (BigInteger[] b : points) {
          BigInteger[] point = new BigInteger[a.length];
          for (int i = 0; i < a.length; i++) {
            point[i] = a[i].add(combinedModulus.multiply(b[i].subtract(a[i]).multiply(inverse).mod(pk)));
          }
          next.add(point);
        }
      }
      combined = next;
      combinedModulus = combinedModulus.multiply(pk);
    }
    return finiteSolution(combined, modulus);
  }

  /** The points of finite branches, or <code>null</code> if a branch has a free variable. */
  private List<BigInteger[]> points(List<IAST> branches) {
    List<BigInteger[]> points = new ArrayList<BigInteger[]>(branches.size());
    for (IAST branch : branches) {
      if (branch.argSize() != variables.argSize()) {
        return null;
      }
      BigInteger[] point = new BigInteger[variables.argSize()];
      for (IExpr rule : branch) {
        int index = variables.indexOf(rule.first()) - 1;
        if (index < 0 || !rule.second().isInteger()) {
          return null;
        }
        point[index] = ((IInteger) rule.second()).toBigNumerator();
      }
      points.add(point);
    }
    return points;
  }

  /**
   * The solutions modulo <code>p^k</code> which are congruent to the given solutions modulo
   * <code>p</code>.
   *
   * @return <code>null</code> if there are too many candidates
   */
  private List<BigInteger[]> lift(List<BigInteger[]> points, BigInteger p, int k) {
    if (points.isEmpty()) {
      // no solution modulo p, so none modulo p^k
      return points;
    }
    final int n = variables.argSize();
    BigInteger q = p;
    for (int j = 1; j < k; j++) {
      BigInteger qp = q.multiply(p);
      double candidates = points.size() * Math.pow(p.doubleValue(), n);
      if (candidates > MAX_LIFTS) {
        return null;
      }
      int base = p.intValueExact();
      List<BigInteger[]> lifted = new ArrayList<BigInteger[]>();
      int[] digits = new int[n];
      for (BigInteger[] s : points) {
        Arrays.fill(digits, 0);
        do {
          engine.checkTimeLimit();
          BigInteger[] candidate = new BigInteger[n];
          for (int i = 0; i < n; i++) {
            candidate[i] = s[i].add(q.multiply(BigInteger.valueOf(digits[i])));
          }
          if (isZero(equations, candidate, qp)) {
            lifted.add(candidate);
            if (lifted.size() > MAX_SOLUTIONS) {
              return null;
            }
          }
        } while (next(digits, base));
      }
      points = lifted;
      q = qp;
    }
    return points;
  }

  private static boolean next(int[] digits, int base) {
    for (int i = digits.length - 1; i >= 0; i--) {
      if (++digits[i] < base) {
        return true;
      }
      digits[i] = 0;
    }
    return false;
  }

  private static boolean isZero(IntegerPolynomial[] polynomials, BigInteger[] point,
      BigInteger modulus) {
    for (IntegerPolynomial polynomial : polynomials) {
      if (polynomial.valueModulo(point, modulus).signum() != 0) {
        return false;
      }
    }
    return true;
  }

  /** The points which solve the system modulo <code>modulus</code>, in ascending order. */
  private Solution finiteSolution(List<BigInteger[]> points, BigInteger modulus) {
    List<BigInteger[]> solutions = new ArrayList<BigInteger[]>(points.size());
    for (BigInteger[] point : points) {
      if (!isZero(equations, point, modulus)) {
        // a point which isn't a solution is a defect of the method: decline
        return null;
      }
      if (isSolution(point, modulus)) {
        solutions.add(point);
      }
    }
    solutions.sort(LEXICOGRAPHIC);
    IASTAppendable result = F.ListAlloc(solutions.size());
    BigInteger[] previous = null;
    for (BigInteger[] point : solutions) {
      if (previous != null && LEXICOGRAPHIC.compare(previous, point) == 0) {
        continue;
      }
      previous = point;
      result.append(F.mapRange(1, variables.size(),
          i -> F.Rule(variables.get(i), F.ZZ(point[i - 1]))));
    }
    return new Solution(result, true);
  }

  /** Whether no denominator and no inequation is <code>0</code> at the point. */
  private boolean isSolution(BigInteger[] point, BigInteger modulus) {
    for (IntegerPolynomial denominator : denominators) {
      if (denominator.valueModulo(point, modulus).signum() == 0) {
        return false;
      }
    }
    for (IntegerPolynomial q : nonzero) {
      if (q.valueModulo(point, modulus).signum() == 0) {
        return false;
      }
    }
    return true;
  }

  private static final Comparator<BigInteger[]> LEXICOGRAPHIC = (a, b) -> {
    for (int i = 0; i < a.length; i++) {
      int c = a[i].compareTo(b[i]);
      if (c != 0) {
        return c;
      }
    }
    return 0;
  };

  /**
   * A solution set with free variables modulo a prime. Each branch is checked by substituting it
   * into the equations.
   */
  private Solution parametricSolution(List<IAST> branches, BigInteger p) {
    List<IntegerPolynomial> restrictions = new ArrayList<IntegerPolynomial>();
    restrictions.addAll(Arrays.asList(nonzero));
    for (IntegerPolynomial denominator : denominators) {
      if (!denominator.isOne()) {
        restrictions.add(denominator);
      }
    }
    if (!restrictions.isEmpty() && !reduceForm) {
      // the condition on the free variables can't be written as rules
      return null;
    }
    IInteger modulus = F.ZZ(p);
    IASTAppendable result = F.ListAlloc(branches.size());
    for (IAST branch : branches) {
      for (int i = 1; i < equations.length + 1; i++) {
        IExpr value = engine
            .evaluate(F.PolynomialMod(F.Expand(F.subst(equations[i - 1].expr, branch)), modulus));
        if (!value.isZero()) {
          return null;
        }
      }
      if (!reduceForm) {
        result.append(branch);
        continue;
      }
      IAST parametric = reduceFormBranch(branch, restrictions, p);
      if (parametric == null) {
        return null;
      }
      if (parametric.isPresent()) {
        result.append(parametric);
      }
    }
    return new Solution(result, result.isEmpty());
  }

  /**
   * The branch in the {@link S#Reduce} form: the inequations which aren't decided by the branch,
   * followed by one rule per variable, where the free variables are the parameters
   * <code>C(k)</code>.
   *
   * @param restrictions the polynomials which must not vanish
   * @return {@link F#NIL} if the branch has no solution, <code>null</code> if it isn't decided
   *         whether the inequations hold somewhere on the branch
   */
  @AllowNIL
  private IAST reduceFormBranch(IAST branch, List<IntegerPolynomial> restrictions, BigInteger p) {
    IInteger modulus = F.ZZ(p);
    IASTAppendable free = F.ListAlloc(variables.argSize());
    for (IExpr variable : variables) {
      if (!branch.exists(rule -> rule.first().equals(variable))) {
        free.append(variable);
      }
    }
    // a non-zero polynomial whose degree in every variable is below p doesn't vanish everywhere
    // on GF(p)^n, and the product of the inequations has the sum of their degrees
    long[] degrees = new long[free.argSize()];
    IASTAppendable result = F.ListAlloc(restrictions.size() + variables.argSize());
    for (IntegerPolynomial restriction : restrictions) {
      IExpr value =
          engine.evaluate(F.PolynomialMod(F.Expand(F.subst(restriction.expr, branch)), modulus));
      if (value.isInteger()) {
        if (value.isZero()) {
          return F.NIL;
        }
        continue;
      }
      for (int j = 0; j < degrees.length; j++) {
        int degree = engine.evaluate(F.Exponent(value, free.get(j + 1))).toIntDefault();
        if (degree < 0) {
          return null;
        }
        degrees[j] += degree;
        if (degrees[j] >= p.longValue() && p.bitLength() < 63) {
          return null;
        }
      }
      IAST condition = F.Unequal(restriction.expr, F.C0);
      if (!result.contains(condition)) {
        result.append(condition);
      }
    }
    IASTAppendable parameters = F.ListAlloc(free.argSize());
    for (int j = free.argSize(); j >= 1; j--) {
      parameters.append(F.Rule(free.get(j), F.C(free.argSize() + 1 - j)));
    }
    for (IExpr variable : variables) {
      IExpr value = variable;
      for (IExpr rule : branch) {
        if (rule.first().equals(variable)) {
          value = rule.second();
        }
      }
      result.append(F.Rule(variable, engine.evaluate(F.subst(value, parameters))));
    }
    return result;
  }

  /**
   * Add the solutions of <code>polynomials == 0</code> modulo the prime <code>p</code> in the
   * <code>remaining</code> variables to <code>out</code>, each extended by the rules of
   * <code>assigned</code>.
   *
   * @return <code>false</code> if the system isn't solved
   */
  private boolean solvePrime(IAST polynomials, IAST remaining, IAST assigned, BigInteger p,
      List<IAST> out) {
    engine.checkTimeLimit();
    IInteger modulus = F.ZZ(p);
    IASTAppendable rest = F.ListAlloc(polynomials.argSize());
    for (IExpr polynomial : polynomials) {
      IExpr reduced = engine.evaluate(F.PolynomialMod(F.Expand(polynomial), modulus));
      if (reduced.isInteger()) {
        if (!reduced.isZero()) {
          // a contradiction
          return true;
        }
        continue;
      }
      rest.append(reduced);
    }
    if (rest.isEmpty()) {
      // the remaining variables are free
      if (finiteOnly && !remaining.isEmpty()) {
        return enumerate(F.CEmptyList, remaining, assigned, p, out);
      }
      out.add(sortedRules(assigned));
      return out.size() <= MAX_SOLUTIONS;
    }
    if (++bases > MAX_BASES) {
      return false;
    }
    // lexicographic with the first remaining variable smallest, or greatest in the Reduce form
    final int n = remaining.argSize();
    IAST order = reduceForm ? remaining : F.mapRange(1, n + 1, i -> remaining.get(n + 1 - i));
    IExpr basisExpr = TimeLimits.callOrNil(engine,
        () -> GroebnerBasisJAS.modularBasis(rest, order, TermOrderByName.Lexicographic, modulus),
        MachineProfile.millis(MAX_BASIS_MILLIS));
    if (!basisExpr.isList()) {
      return false;
    }
    IAST basis = (IAST) basisExpr;
    for (IExpr g : basis) {
      if (g.isInteger()) {
        if (!g.isZero() && !((IInteger) g).toBigNumerator().mod(p).equals(BigInteger.ZERO)) {
          return true;
        }
      }
    }
    // a polynomial in one variable gives the values of that variable
    for (IExpr g : basis) {
      IAST occurring = new VariablesSet(g).getVarList();
      if (occurring.isAST1() && remaining.contains(occurring.arg1())) {
        IExpr variable = occurring.arg1();
        List<BigInteger> roots = SolveUtils.primeModularRoots(g, variable, p);
        if (roots == null) {
          return false;
        }
        IAST others = remaining.filter(F.ListAlloc(remaining.argSize()), x -> !x.equals(variable));
        for (BigInteger root : roots) {
          IInteger value = F.ZZ(root);
          IAST substituted = F.mapList(basis, b -> F.subst(b, variable, value));
          IASTAppendable rules = assigned.copyAppendable();
          rules.append(F.Rule(variable, value));
          if (!solvePrime(substituted, others, rules, p, out) || out.size() > MAX_SOLUTIONS) {
            return false;
          }
        }
        return true;
      }
    }
    if (!finiteOnly && addParametric(basis, order, assigned, p, out)) {
      return true;
    }
    if (!finiteOnly && reduceForm && n > 1) {
      // the basis may be linear in the last variables only, as x^2+y for {x,y}
      if (++bases > MAX_BASES) {
        return false;
      }
      IAST reversed = F.mapRange(1, n + 1, i -> remaining.get(n + 1 - i));
      IExpr reversedBasis = TimeLimits.callOrNil(engine,
          () -> GroebnerBasisJAS.modularBasis(rest, reversed, TermOrderByName.Lexicographic,
              modulus),
          MachineProfile.millis(MAX_BASIS_MILLIS));
      if (reversedBasis.isList()
          && addParametric((IAST) reversedBasis, reversed, assigned, p, out)) {
        return true;
      }
    }
    // a polynomial which factors: the solutions are the union of those of its factors
    for (int i = 1; i < basis.size(); i++) {
      IExpr g = basis.get(i);
      List<IExpr> factors = new ArrayList<IExpr>();
      Factorization split = factorize(g, remaining, p, factors);
      if (split == Factorization.UNKNOWN) {
        return false;
      }
      if (split == Factorization.SPLIT) {
        for (IExpr factor : factors) {
          IASTAppendable system = basis.copyAppendable();
          system.set(i, factor);
          if (!solvePrime(system, remaining, assigned, p, out) || out.size() > MAX_SOLUTIONS) {
            return false;
          }
        }
        return true;
      }
    }
    return enumerate(basis, remaining, assigned, p, out);
  }

  /**
   * Solve the system for every residue of the smallest remaining variable, for a small prime.
   *
   * @return <code>false</code> if the prime is too large or the system isn't solved
   */
  private boolean enumerate(IAST polynomials, IAST remaining, IAST assigned, BigInteger p,
      List<IAST> out) {
    if (p.compareTo(BigInteger.valueOf(MAX_ENUMERATED_PRIME)) > 0) {
      return false;
    }
    IExpr variable = remaining.arg1();
    IAST others = remaining.rest();
    for (int r = 0; r < p.intValue(); r++) {
      IInteger value = F.ZZ(r);
      IAST substituted = F.mapList(polynomials, b -> F.subst(b, variable, value));
      IASTAppendable rules = assigned.copyAppendable();
      rules.append(F.Rule(variable, value));
      if (!solvePrime(substituted, others, rules, p, out) || out.size() > MAX_SOLUTIONS) {
        return false;
      }
    }
    return true;
  }

  /**
   * Add the branch of a basis whose polynomials are linear in pairwise different greatest
   * variables with a constant coefficient, and free of the greatest variables of the others.
   *
   * @param order the remaining variables, the greatest first
   *
   * @return <code>false</code> if the basis isn't of that shape
   */
  private boolean addParametric(IAST basis, IAST order, IAST assigned, BigInteger p,
      List<IAST> out) {
    IInteger modulus = F.ZZ(p);
    IASTAppendable rules = assigned.copyAppendable();
    List<IExpr> leading = new ArrayList<IExpr>();
    for (IExpr g : basis) {
      IExpr greatest = F.NIL;
      for (IExpr variable : order) {
        if (!g.isFree(variable)) {
          greatest = variable;
          break;
        }
      }
      if (greatest.isNIL() || leading.contains(greatest)) {
        return false;
      }
      IExpr exponent = engine.evaluate(F.Exponent(g, greatest));
      IExpr coefficient = engine.evaluate(F.Coefficient(g, greatest, F.C1));
      if (!exponent.isOne() || !coefficient.isInteger()) {
        return false;
      }
      BigInteger c = ((IInteger) coefficient).toBigNumerator().mod(p);
      if (c.signum() == 0) {
        return false;
      }
      leading.add(greatest);
      IExpr rest = engine.evaluate(F.Expand(F.Subtract(g, F.Times(coefficient, greatest))));
      IExpr value = engine.evaluate(
          F.PolynomialMod(F.Times(F.ZZ(c.modInverse(p).negate()), rest), modulus));
      rules.append(F.Rule(greatest, value));
    }
    for (IExpr rule : rules) {
      for (IExpr variable : leading) {
        if (!rule.second().isFree(variable)) {
          return false;
        }
      }
    }
    out.add(sortedRules(rules));
    return out.size() <= MAX_SOLUTIONS;
  }

  /** What {@link #factorize} found out about a polynomial. */
  private enum Factorization {
    /** More than one factor or a repeated factor. */
    SPLIT,
    /** Irreducible. */
    IRREDUCIBLE,
    /** The polynomial couldn't be factored. */
    UNKNOWN
  }

  /**
   * The distinct irreducible factors of a polynomial over <code>GF(p)</code>.
   *
   * @param factors the list the factors are added to
   */
  private static Factorization factorize(IExpr polynomial, IAST variables, BigInteger p,
      List<IExpr> factors) {
    try {
      return factorize(JASModular.of(F.ZZ(p), variables, TermOrderByName.INVLEX), polynomial,
          factors);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Factorization.UNKNOWN;
    }
  }

  private static <C extends GcdRingElem<C> & Modular> Factorization factorize(JASModular<C> jas,
      IExpr polynomial, List<IExpr> factors) throws JASConversionException {
    SortedMap<GenPolynomial<C>, Long> map = jas.factors(jas.expr2JAS(polynomial), false);
    boolean repeated = false;
    for (Map.Entry<GenPolynomial<C>, Long> entry : map.entrySet()) {
      if (!entry.getKey().isConstant()) {
        factors.add(jas.poly2Expr(entry.getKey()));
        repeated |= entry.getValue() > 1L;
      }
    }
    return factors.size() > 1 || repeated ? Factorization.SPLIT : Factorization.IRREDUCIBLE;
  }

  /** The rules in the order of the variables. */
  private IAST sortedRules(IAST rules) {
    IASTAppendable sorted = F.ListAlloc(rules.argSize());
    for (IExpr variable : variables) {
      for (IExpr rule : rules) {
        if (rule.first().equals(variable)) {
          sorted.append(rule);
        }
      }
    }
    return sorted;
  }

  /** A polynomial with integer coefficients, evaluated at integer points modulo a modulus. */
  private static final class IntegerPolynomial {
    final IExpr expr;
    final BigInteger[] coefficients;
    final int[][] exponents;

    private IntegerPolynomial(IExpr expr, BigInteger[] coefficients, int[][] exponents) {
      this.expr = expr;
      this.coefficients = coefficients;
      this.exponents = exponents;
    }

    boolean isOne() {
      return expr.isOne();
    }

    /** The polynomials of the list, or <code>null</code> if one has a non-integer coefficient. */
    static IntegerPolynomial[] of(IAST list, IAST variables, EvalEngine engine) {
      IntegerPolynomial[] result = new IntegerPolynomial[list.argSize()];
      for (int i = 1; i < list.size(); i++) {
        result[i - 1] = of(list.get(i), variables, engine);
        if (result[i - 1] == null) {
          return null;
        }
      }
      return result;
    }

    /** The polynomial, or <code>null</code> if it has a non-integer coefficient. */
    private static IntegerPolynomial of(IExpr expr, IAST variables, EvalEngine engine) {
      IExpr expanded = engine.evaluate(F.Expand(expr));
      if (!expanded.isPolynomial(variables)) {
        return null;
      }
      for (IExpr symbol : new VariablesSet(expanded).getVarList()) {
        if (!variables.contains(symbol)) {
          return null;
        }
      }
      IExpr rulesExpr = engine.evaluate(F.CoefficientRules(expanded, variables));
      if (!rulesExpr.isList()) {
        return null;
      }
      IAST rules = (IAST) rulesExpr;
      BigInteger[] coefficients = new BigInteger[rules.argSize()];
      int[][] exponents = new int[rules.argSize()][];
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (!rule.isRule() || !rule.second().isInteger() || !rule.first().isList()
            || rule.first().argSize() != variables.argSize()) {
          return null;
        }
        coefficients[i - 1] = ((IInteger) rule.second()).toBigNumerator();
        int[] e = new int[variables.argSize()];
        for (int j = 0; j < e.length; j++) {
          e[j] = rule.first().getAt(j + 1).toIntDefault();
          if (e[j] < 0) {
            return null;
          }
        }
        exponents[i - 1] = e;
      }
      return new IntegerPolynomial(expanded, coefficients, exponents);
    }

    BigInteger valueModulo(BigInteger[] point, BigInteger modulus) {
      BigInteger sum = BigInteger.ZERO;
      for (int t = 0; t < coefficients.length; t++) {
        BigInteger term = coefficients[t].mod(modulus);
        for (int j = 0; j < point.length && term.signum() != 0; j++) {
          if (exponents[t][j] > 0) {
            term = term.multiply(point[j].modPow(BigInteger.valueOf(exponents[t][j]), modulus))
                .mod(modulus);
          }
        }
        sum = sum.add(term);
      }
      return sum.mod(modulus);
    }
  }
}
