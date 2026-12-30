package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;

/**
 * The multiplicities of the numerical solutions of a system of polynomial equations, like the
 * double solution <code>x==1, y==0</code> of <code>x^2+y^2==1, x==1</code>.
 *
 * <p>
 * The polynomials modulo the equations are a vector space with one dimension for every solution,
 * counted with its multiplicity. A linear form <code>u</code> of the variables with different
 * values at the solutions acts on it by multiplication, and the multiplicity of a solution is the
 * one of the value of <code>u</code> as a root of the characteristic polynomial of this map.
 */
public final class SolutionMultiplicity {
  private static final int MAX_VARIABLES = 6;

  /** The largest number of solutions which are counted. */
  private static final int MAX_DIMENSION = 40;

  private static final int MILLIS = 3000;

  /** The largest determinant of the normalized gradients at a multiple solution. */
  private static final double SINGULAR = 1.0e-5;

  /** How far the approximations of one multiple solution are away from each other. */
  private static final double SAME_POINT = 1.0e-5;

  /** Numerators and denominators of coefficients up to this number of bits are exact numbers. */
  private static final int MAX_BITS = 80;

  /** The coefficients of the linear form. */
  private static final int[] FORM = {1, 7, 31, 101, 211, 499};

  private SolutionMultiplicity() {}

  /**
   * The solutions with as many copies of each one as its multiplicity.
   *
   * @param system the equations and other conditions, which select among the solutions
   * @param solutions lists of rules for the variables
   * @return the same <code>solutions</code> for other systems than as many polynomial equations
   *         with numbers as variables, or if there is no multiple solution
   */
  public static IAST withCopies(IExpr system, IAST variables, IAST solutions, EvalEngine engine) {
    final int n = variables.argSize();
    final IAST relations = system.isAnd() || system.isList() ? (IAST) system : F.list(system);
    if (n < 1 || n > MAX_VARIABLES || solutions.isEmpty() || n == 1 && relations.argSize() == 1
        || relations.count(x -> x.isEqual()) != n) {
      return solutions;
    }
    final IASTAppendable polynomials = F.ListAlloc(n);
    for (IExpr relation : relations) {
      if (relation.isEqual()) {
        if (relation.argSize() != 2) {
          return solutions;
        }
        final IExpr polynomial = engine.evaluate(F.ExpandAll(
            F.Rationalize(F.Subtract(relation.first(), relation.second()), F.C0)));
        if (!polynomial.isPolynomial(variables)
            || !hasRationalCoefficients(polynomial, variables)) {
          return solutions;
        }
        polynomials.append(polynomial);
      }
    }
    final List<Complex[]> points = new ArrayList<Complex[]>(solutions.argSize());
    for (IExpr solution : solutions) {
      final Complex[] point = new Complex[n];
      for (int i = 0; i < n; i++) {
        final IExpr value = F.subst(variables.get(i + 1), (IAST) solution);
        if (!value.isNumber()) {
          return solutions;
        }
        point[i] = value.evalfc();
      }
      points.add(point);
    }
    if (!isSingularAtOne(polynomials, variables, solutions, engine)) {
      return solutions;
    }
    final IExpr factors = TimeLimits.callOrNil(engine,
        () -> squareFreeFactors(polynomials, variables, engine), MILLIS);
    return factors.isPresent() ? withCopies(solutions, points, (IAST) factors, engine) : solutions;
  }

  private static boolean hasRationalCoefficients(IExpr expr, IAST variables) {
    if (expr.isRational()) {
      return ((IRational) expr).toBigNumerator().bitLength() <= MAX_BITS
          && ((IRational) expr).toBigDenominator().bitLength() <= MAX_BITS;
    }
    return variables.contains(expr) || expr.isPower() && variables.contains(expr.base())
        || (expr.isPlus() || expr.isTimes())
            && ((IAST) expr).forAll(x -> hasRationalCoefficients(x, variables));
  }

  /** Whether the gradients of the polynomials are linearly dependent at one of the solutions. */
  private static boolean isSingularAtOne(IAST polynomials, IAST variables, IAST solutions,
      EvalEngine engine) {
    final IAST jacobian = F.mapList(polynomials,
        f -> F.mapList(variables, x -> engine.evaluate(F.D(f, x))));
    for (IExpr solution : solutions) {
      double size = 1.0;
      final IExpr matrix = engine.evalN(F.subst(jacobian, (IAST) solution));
      for (IExpr row : (IAST) matrix) {
        double norm = 0.0;
        for (IExpr entry : (IAST) row) {
          norm = Math.hypot(norm, entry.evalfc().norm());
        }
        size *= norm;
      }
      final double det = engine.evalN(F.Det(matrix)).evalfc().norm();
      if (!(det > SINGULAR * size) || size < SINGULAR) {
        return true;
      }
    }
    return false;
  }

  /**
   * The square free factors <code>{{g1,m1},{g2,m2},...}</code> of the characteristic polynomial of
   * the linear form, as polynomials of the first variable.
   *
   * @return {@link F#NIL} for infinitely many or too many solutions
   */
  private static @AllowNIL IExpr squareFreeFactors(IAST polynomials, IAST variables,
      EvalEngine engine) {
    final IExpr order = F.Rule(S.MonomialOrder, S.DegreeReverseLexicographic);
    final IExpr basis =
        engine.evalQuiet(F.ast(new IExpr[] {polynomials, variables, order}, S.GroebnerBasis));
    if (!basis.isNonEmptyList()) {
      return F.NIL;
    }
    final int n = variables.argSize();
    final List<int[]> leading = new ArrayList<int[]>();
    for (IExpr g : (IAST) basis) {
      final IExpr rules = engine
          .evalQuiet(F.ternaryAST3(S.CoefficientRules, g, variables, S.DegreeReverseLexicographic));
      if (!rules.isNonEmptyList()) {
        return F.NIL;
      }
      leading.add(exponents(rules.first().first()));
    }
    for (int i = 0; i < n; i++) {
      final int variable = i;
      if (leading.stream().noneMatch(e -> degree(e) == e[variable])) {
        // infinitely many solutions
        return F.NIL;
      }
    }
    final List<int[]> monomials = new ArrayList<int[]>();
    monomials.add(new int[n]);
    if (leading.stream().anyMatch(e -> degree(e) == 0)) {
      return F.NIL;
    }
    for (int next = 0; next < monomials.size(); next++) {
      for (int i = 0; i < n; i++) {
        final int[] product = monomials.get(next).clone();
        product[i]++;
        if (leading.stream().noneMatch(e -> divides(e, product))
            && indexOf(monomials, product) < 0) {
          monomials.add(product);
          if (monomials.size() > MAX_DIMENSION) {
            return F.NIL;
          }
        }
      }
    }
    final int dimension = monomials.size();
    final IASTAppendable form = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      form.append(F.Times(F.ZZ(FORM[i]), variables.get(i + 1)));
    }
    final IASTAppendable matrix = F.ListAlloc(dimension);
    for (int[] monomial : monomials) {
      engine.checkTimeLimit();
      final IASTAppendable product = F.TimesAlloc(n + 1);
      product.append(form);
      for (int i = 0; i < n; i++) {
        product.append(F.Power(variables.get(i + 1), F.ZZ(monomial[i])));
      }
      final IExpr reduced = engine.evalQuiet(F.ast(
          new IExpr[] {F.Expand(product), basis, variables, order}, S.PolynomialReduce));
      if (!reduced.isList2()) {
        return F.NIL;
      }
      final IExpr[] row = new IExpr[dimension];
      java.util.Arrays.fill(row, F.C0);
      if (!reduced.second().isZero()) {
        final IExpr rules =
            engine.evalQuiet(F.binaryAST2(S.CoefficientRules, reduced.second(), variables));
        if (!rules.isNonEmptyList()) {
          return F.NIL;
        }
        for (IExpr rule : (IAST) rules) {
          final int column = indexOf(monomials, exponents(rule.first()));
          if (column < 0) {
            return F.NIL;
          }
          row[column] = rule.second();
        }
      }
      matrix.append(F.List(row));
    }
    final IExpr factors = engine.evalQuiet(F.FactorSquareFreeList(
        F.binaryAST2(S.CharacteristicPolynomial, matrix, variables.arg1())));
    return factors.isListOfLists() ? F.list(factors, variables.arg1()) : F.NIL;
  }

  private static int[] exponents(IExpr list) {
    final int[] result = new int[list.argSize()];
    for (int i = 0; i < result.length; i++) {
      result[i] = ((IAST) list).get(i + 1).toIntDefault();
    }
    return result;
  }

  private static int degree(int[] exponents) {
    int sum = 0;
    for (int e : exponents) {
      sum += e;
    }
    return sum;
  }

  private static boolean divides(int[] a, int[] b) {
    for (int i = 0; i < a.length; i++) {
      if (a[i] > b[i]) {
        return false;
      }
    }
    return true;
  }

  private static int indexOf(List<int[]> monomials, int[] monomial) {
    for (int i = 0; i < monomials.size(); i++) {
      if (java.util.Arrays.equals(monomials.get(i), monomial)) {
        return i;
      }
    }
    return -1;
  }

  private static IAST withCopies(IAST solutions, List<Complex[]> points, IAST factorsAndVariable,
      EvalEngine engine) {
    final IAST factors = (IAST) factorsAndVariable.arg1();
    final IExpr u = factorsAndVariable.arg2();
    final int size = points.size();
    final boolean[] counted = new boolean[size];
    final IASTAppendable result = F.ListAlloc(size + 4);
    for (int i = 0; i < size; i++) {
      if (counted[i]) {
        continue;
      }
      // the approximations of a double solution may differ in half of their digits
      int copies = 0;
      final Complex value = form(points.get(i));
      for (int j = i; j < size; j++) {
        if (!counted[j] && distance(points.get(i), points.get(j)) < SAME_POINT) {
          counted[j] = true;
          copies++;
          result.append(solutions.get(j + 1));
        } else if (value.subtract(form(points.get(j))).norm() < SAME_POINT
            * Math.max(1.0, value.norm())) {
          // the linear form doesn't distinguish the solutions
          return solutions;
        }
      }
      double best = Double.POSITIVE_INFINITY;
      int multiplicity = 0;
      for (IExpr factor : factors) {
        if (!factor.first().isFree(u, true)) {
          final double residual = residual(factor.first(), u, value, engine);
          if (residual < best) {
            best = residual;
            multiplicity = factor.second().toIntDefault();
          }
        }
      }
      if (!(best < SAME_POINT)) {
        return solutions;
      }
      for (; copies < multiplicity; copies++) {
        result.append(solutions.get(i + 1));
      }
    }
    return result.argSize() > size ? result : solutions;
  }

  private static Complex form(Complex[] point) {
    Complex sum = Complex.ZERO;
    for (int i = 0; i < point.length; i++) {
      sum = sum.add(point[i].multiply(FORM[i]));
    }
    return sum;
  }

  private static double distance(Complex[] a, Complex[] b) {
    double max = 0.0;
    for (int i = 0; i < a.length; i++) {
      max = Math.max(max, a[i].subtract(b[i]).norm() / Math.max(1.0, a[i].norm()));
    }
    return max;
  }

  /** The value of the polynomial in relation to the sum of its terms for a value of at least 1. */
  private static double residual(IExpr polynomial, IExpr u, Complex value, EvalEngine engine) {
    final IAST coefficients = (IAST) engine.evaluate(F.CoefficientList(polynomial, u));
    Complex sum = Complex.ZERO;
    double scale = 0.0;
    for (int i = coefficients.argSize(); i > 0; i--) {
      final double c = coefficients.get(i).evalf();
      sum = sum.multiply(value).add(c);
      scale = scale * Math.max(1.0, value.norm()) + Math.abs(c);
    }
    return sum.norm() / scale;
  }
}
