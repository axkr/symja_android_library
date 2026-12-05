package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The complex solutions of a system of polynomial equations with rational coefficients, which has
 * finitely many of them, by a lexicographic Groebner basis.
 *
 * <p>
 * With the first variable smallest the basis is triangular: its polynomials in the first variable
 * alone generate the polynomials of the system in it. Each irreducible factor of that polynomial is
 * added to the system, and the basis of the larger system is a triangular set when it has one
 * polynomial per variable, each with a constant leading coefficient in its variable. Then every
 * root of a polynomial extends the solution of the variables before it, and the solutions are
 * <code>x1 == root of the factor</code>, <code>x2 == root of p2(x1, x2)</code>, ... The roots of
 * the polynomials after the first are written by radicals in the variables before them, which needs
 * a degree of 2 at most.
 *
 * <p>
 * A basis of another shape, a polynomial system with infinitely many solutions, or with parameters,
 * is declined.
 */
public final class GroebnerTriangularSolver {

  /** The number of variables. */
  private static final int MAX_VARIABLES = 4;

  /** The time of one Groebner basis. */
  private static final long MAX_MILLIS = 3000L;

  /** The number of solution branches. */
  private static final int MAX_BRANCHES = 64;

  /** The degree of an irreducible factor whose roots are written as <code>Root</code> objects. */
  private static final int MAX_ROOT_DEGREE = 16;

  private final EvalEngine engine;
  private final IAST variables;
  private final IAST order;

  private GroebnerTriangularSolver(IAST variables, EvalEngine engine) {
    this.engine = engine;
    this.variables = variables;
    final int n = variables.argSize();
    // lexicographic with the first variable smallest
    this.order = F.mapRange(1, n + 1, i -> variables.get(n + 1 - i));
  }

  /**
   * Solve <code>polynomials == 0</code> under the conditions <code>nonzero != 0</code>.
   *
   * @param polynomials the left hand sides of the equations <code>p == 0</code>
   * @param nonzero the left hand sides of the inequations <code>q != 0</code>
   * @param variables the variables, the first one solved by a root of a polynomial in it
   * @return <code>False</code>, the disjunction of the solutions, or {@link F#NIL} if the system
   *         isn't of that kind
   */
  @AllowNIL
  public static IExpr reduce(IAST polynomials, IAST nonzero, IAST variables, EvalEngine engine) {
    final int n = variables.argSize();
    if (n < 2 || n > MAX_VARIABLES || polynomials.argSize() < n
        || !variables.forAll(x -> x.isVariable())) {
      return F.NIL;
    }
    for (IExpr p : polynomials) {
      if (!isRationalPolynomial(p, variables)) {
        return F.NIL;
      }
    }
    for (IExpr q : nonzero) {
      if (!isRationalPolynomial(q, variables)) {
        return F.NIL;
      }
    }
    return new GroebnerTriangularSolver(variables, engine).solve(polynomials, nonzero);
  }

  private static boolean isRationalPolynomial(IExpr p, IAST variables) {
    if (!p.isPolynomial(variables)) {
      return false;
    }
    for (IExpr symbol : new VariablesSet(p).getVarList()) {
      if (!variables.contains(symbol)) {
        return false;
      }
    }
    return p.isFree(x -> x.isNumber() && !x.isRational(), true);
  }

  @AllowNIL
  private IAST basis(IAST polynomials) {
    IExpr basis = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.GroebnerBasis(polynomials, order)),
        MachineProfile.millis(MAX_MILLIS));
    return basis.isList() ? (IAST) basis : F.NIL;
  }

  /** The index of the last variable of the polynomial, or -1 for a constant. */
  private int level(IExpr p) {
    for (int k = variables.argSize(); k >= 1; k--) {
      if (!p.isFree(variables.get(k))) {
        return k - 1;
      }
    }
    return -1;
  }

  @AllowNIL
  private IExpr solve(IAST polynomials, IAST nonzero) {
    IAST basis = basis(polynomials);
    if (basis.isNIL()) {
      return F.NIL;
    }
    if (basis.exists(p -> p.isNumber() && !p.isZero())) {
      // the equations contradict each other
      return S.False;
    }
    IExpr univariate = F.NIL;
    for (IExpr p : basis) {
      if (level(p) == 0) {
        univariate = p;
      }
    }
    if (univariate.isNIL()) {
      // the first variable is free
      return F.NIL;
    }
    IExpr factors = engine.evaluate(F.FactorList(univariate));
    if (!factors.isList()) {
      return F.NIL;
    }
    Set<IExpr> branches = new LinkedHashSet<IExpr>();
    for (IExpr pair : (IAST) factors) {
      engine.checkTimeLimit();
      IExpr factor = pair.first();
      if (factor.isFree(variables.arg1())) {
        continue;
      }
      IASTAppendable extended = F.ListAlloc(basis.argSize() + 1);
      extended.appendArgs(basis);
      extended.append(factor);
      IAST triangular = basis(extended);
      if (triangular.isNIL()) {
        return F.NIL;
      }
      if (!addBranches(triangular, factor, nonzero, branches)) {
        return F.NIL;
      }
      if (branches.size() > MAX_BRANCHES) {
        return F.NIL;
      }
    }
    if (branches.isEmpty()) {
      return S.False;
    }
    IASTAppendable or = F.OrAlloc(branches.size());
    or.appendAll(new ArrayList<IExpr>(branches));
    return engine.evaluate(or.oneIdentity1());
  }

  /**
   * Add the solutions of a triangular basis whose first polynomial is the irreducible factor.
   *
   * @return <code>false</code> if the basis isn't a triangular set, or a condition isn't decided
   */
  private boolean addBranches(IAST triangular, IExpr factor, IAST nonzero, Set<IExpr> branches) {
    if (triangular.exists(p -> p.isNumber() && !p.isZero())) {
      // the factor has no common root with the other equations
      return true;
    }
    final int n = variables.argSize();
    IExpr[] levels = new IExpr[n];
    for (IExpr p : triangular) {
      int level = level(p);
      if (level < 0 || levels[level] != null) {
        return false;
      }
      levels[level] = p;
    }
    // the values of the first variable
    IExpr first = variables.arg1();
    List<IExpr> values = roots(factor, first);
    if (values == null) {
      return false;
    }
    // the values of the other variables, in the variables before them
    List<List<IExpr>> others = new ArrayList<List<IExpr>>(n);
    for (int k = 1; k < n; k++) {
      if (levels[k] == null) {
        return false;
      }
      List<IExpr> roots = roots(levels[k], variables.get(k + 1));
      if (roots == null) {
        return false;
      }
      others.add(roots);
    }
    for (IExpr value : values) {
      List<IExpr> partial = new ArrayList<IExpr>();
      partial.add(F.Equal(first, value));
      if (!extend(partial, 1, others, value, nonzero, branches)) {
        return false;
      }
    }
    return true;
  }

  /** Extend a partial solution by the roots of the variable at <code>k</code>. */
  private boolean extend(List<IExpr> partial, int k, List<List<IExpr>> others, IExpr firstValue,
      IAST nonzero, Set<IExpr> branches) {
    final int n = variables.argSize();
    if (k == n) {
      // the conditions, at the point of the branch
      IASTAppendable rules = F.ListAlloc(n);
      for (IExpr equation : partial) {
        IExpr value = equation.second();
        for (int i = rules.argSize(); i >= 1; i--) {
          value = F.subst(value, rules.get(i).first(), rules.get(i).second());
        }
        rules.append(F.Rule(equation.first(), engine.evaluate(value)));
      }
      for (IExpr q : nonzero) {
        IExpr value = engine.evaluate(F.subst(q, rules));
        int zero = isZero(value);
        if (zero < 0) {
          return false;
        }
        if (zero == 1) {
          return true;
        }
      }
      IASTAppendable and = F.AndAlloc(n);
      for (int i = 0; i < partial.size(); i++) {
        IExpr equation = partial.get(i);
        IExpr value = rules.get(i + 1).second();
        // a value in radicals is written out, one with a Root keeps the variables before it
        and.append(value.isFree(S.Root) ? F.Equal(equation.first(), value) : equation);
      }
      branches.add(engine.evaluate(and));
      return true;
    }
    for (IExpr root : others.get(k - 1)) {
      List<IExpr> next = new ArrayList<IExpr>(partial);
      next.add(F.Equal(variables.get(k + 1), root));
      if (!extend(next, k + 1, others, firstValue, nonzero, branches)) {
        return false;
      }
    }
    return true;
  }

  /** 1 if the algebraic number is zero, 0 if it isn't, -1 if that isn't decided. */
  private int isZero(IExpr value) {
    if (value.isNumber()) {
      return value.isZero() ? 1 : 0;
    }
    IExpr reduced = engine.evalQuiet(F.RootReduce(value));
    if (reduced.isNumber()) {
      return reduced.isZero() ? 1 : 0;
    }
    if (reduced.isAST(S.Root)) {
      // the root of an irreducible polynomial of degree 2 at least
      return 0;
    }
    return -1;
  }

  /**
   * The roots of a polynomial in its last variable: by radicals in the variables before it for the
   * degrees 1 and 2, as <code>Root</code> objects for a factor in the first variable alone.
   *
   * @return <code>null</code> if the leading coefficient isn't a constant, or the degree is too
   *         high
   */
  private List<IExpr> roots(IExpr polynomial, IExpr variable) {
    IExpr list = engine.evaluate(F.CoefficientList(polynomial, variable));
    if (!list.isList() || list.argSize() < 2) {
      return null;
    }
    IAST c = (IAST) list;
    int degree = c.argSize() - 1;
    IExpr lc = c.get(degree + 1);
    if (!lc.isNumber() || lc.isZero()) {
      return null;
    }
    List<IExpr> result = new ArrayList<IExpr>(degree);
    if (degree == 1) {
      result.add(engine.evaluate(F.Divide(F.Negate(c.arg1()), lc)));
      return result;
    }
    if (degree == 2) {
      IExpr center = engine.evaluate(F.Divide(F.Negate(c.arg2()), F.Times(F.C2, lc)));
      IExpr radical = engine.evaluate(F.Sqrt(F.Together(F.Divide(
          F.Subtract(F.Sqr(c.arg2()), F.Times(F.C4, c.arg1(), lc)), F.Times(F.C4, F.Sqr(lc))))));
      if (radical.isZero()) {
        result.add(center);
        return result;
      }
      result.add(engine.evaluate(F.Subtract(center, radical)));
      result.add(engine.evaluate(F.Plus(center, radical)));
      return result;
    }
    if (!polynomial.isFree(x -> variables.contains(x) && !x.equals(variable), true)
        || degree > MAX_ROOT_DEGREE) {
      return null;
    }
    IExpr function = F.Function(F.subst(polynomial, variable, F.Slot1));
    for (int i = 1; i <= degree; i++) {
      result.add(engine.evaluate(F.Root(function, F.ZZ(i))));
    }
    return result;
  }
}
