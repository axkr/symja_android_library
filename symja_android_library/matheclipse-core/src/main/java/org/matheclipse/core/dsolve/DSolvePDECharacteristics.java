package org.matheclipse.core.dsolve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * A linear partial differential equation of first order in <code>n</code> variables,
 * <code>a1*w_x1 + ... + an*w_xn == S(x1, ..., xn, w)</code> with coefficients free of
 * <code>w</code>, by its characteristics.
 *
 * <p>
 * With one variable <code>b</code> as the parameter of a characteristic, the others satisfy
 * <code>v_i'(b) == a_i/a_b</code>. The cascade applies when the variables can be ordered so that
 * each rate depends only on <code>b</code>, its own variable and the variables before it: the
 * solution <code>v_i == V_i(b, c1, ..., ci)</code> of each ordinary equation, with the earlier
 * ones inserted, gives the first integral <code>ci == phi_i</code>. Along a characteristic
 * <code>w</code> solves <code>w'(b) == S/a_b</code>, and its constant is an arbitrary function of
 * the <code>n-1</code> first integrals.
 *
 * <p>
 * A homogeneous equation whose characteristic system is coupled, like
 * <code>z*w_x - z*w_y + (y-x)*w_z == 0</code>, has no such order. Its first integrals may be
 * polynomials of a low degree, which are the solutions of a linear system for their coefficients:
 * <code>x+y</code> and <code>(x-y)^2+2*z^2</code> here. Every answer is checked by substitution.
 *
 * <p>
 * An equation <code>F(w_x1, ..., w_xn) == 0</code> which is nonlinear in the derivatives gets a
 * complete integral, linear in the variables.
 */
final class DSolvePDECharacteristics {

  private DSolvePDECharacteristics() {}

  /** The largest number of independent variables: every order of them is an attempt. */
  static final int MAX_VARIABLES = 5;

  /**
   * The largest total degree of a polynomial first integral in three variables, and in more: the
   * number of unknown coefficients grows with both.
   */
  private static final int MAX_INTEGRAL_DEGREE_3 = 3;

  private static final int MAX_INTEGRAL_DEGREE = 2;

  /**
   * How far the inert variables of each characteristic are renumbered, so that the integrals of
   * one characteristic and those which have it in their integrand don't share a variable.
   */
  private static final int INERT_OFFSET = 16;

  /**
   * The general solution as a list of one list with one rule, or {@link F#NIL}.
   *
   * @param equation the equation, or an expression which is meant to be zero
   * @param uFunc the unknown, either <code>w</code> or <code>w(x1,...,xn)</code>
   * @param vars the independent variables, 3 to {@link #MAX_VARIABLES} of them
   */
  static @AllowNIL IExpr solve(IExpr equation, IExpr uFunc, IAST vars, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    final int n = vars.argSize();
    if (n < 3 || n > MAX_VARIABLES) {
      return F.NIL;
    }
    for (IExpr v : vars) {
      if (!v.isSymbol()) {
        return F.NIL;
      }
    }
    final IExpr uApplied;
    if (uFunc.isAST()) {
      uApplied = uFunc;
    } else {
      IASTAppendable applied = F.ast(uFunc, n);
      applied.appendArgs(vars);
      uApplied = applied;
    }
    if (!uApplied.isAST() || uApplied.argSize() != n) {
      return F.NIL;
    }
    for (int i = 1; i <= n; i++) {
      if (!uApplied.getAt(i).equals(vars.get(i))) {
        return F.NIL;
      }
    }
    final int counter = engine.getConstantCounter();
    try {
      IExpr lhs = equation.isEqual()
          ? engine.evaluate(F.Subtract(equation.first(), equation.second()))
          : equation;
      lhs = engine.evaluate(F.ExpandAll(lhs));
      IExpr head = uApplied.head();
      IExpr[] coefficient = new IExpr[n + 1];
      IASTAppendable derivativeTerms = F.PlusAlloc(n);
      IExpr[] derivative = new IExpr[n + 1];
      for (int i = 1; i <= n; i++) {
        derivative[i] = engine.evaluate(F.D(uApplied, vars.get(i)));
      }
      boolean linear = true;
      for (int i = 1; i <= n && linear; i++) {
        coefficient[i] = engine.evaluate(F.Coefficient(lhs, derivative[i]));
        // a coefficient with the unknown or its derivatives
        linear = coefficient[i].isFree(head, true);
        derivativeTerms.append(F.Times(coefficient[i], derivative[i]));
      }
      IExpr rest = linear ? engine.evaluate(F.Expand(F.Subtract(lhs, derivativeTerms))) : F.NIL;
      if (!linear || !rest.isFree(
          x -> x.isAST() && x.head().isAST() && x.head().head().isAST(S.Derivative), true)) {
        // not linear in the derivatives
        IExpr complete = completeIntegral(lhs, uFunc, uApplied, vars, derivative, ctx);
        if (complete.isNIL()) {
          engine.setConstantCounter(counter);
        }
        return complete;
      }
      for (int[] order : orders(vars)) {
        engine.checkTimeLimit();
        if (coefficient[order[0]].isZero()) {
          continue;
        }
        engine.setConstantCounter(counter);
        IExpr body = byCharacteristics(lhs, rest, uApplied, vars, coefficient, order, engine);
        if (body.isPresent()) {
          return solution(uFunc, vars, body);
        }
      }
      if (rest.isZero()) {
        engine.setConstantCounter(counter);
        IExpr body = byPolynomialIntegrals(lhs, uApplied, vars, coefficient, engine);
        if (body.isPresent()) {
          return solution(uFunc, vars, body);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    engine.setConstantCounter(counter);
    return F.NIL;
  }

  private static IExpr solution(IExpr uFunc, IAST vars, IExpr body) {
    IExpr value = uFunc.isAST() ? body : F.Function(vars, body);
    return F.list(F.list(F.Rule(uFunc, value)));
  }

  /**
   * The orders of the variables which the cascade tries: each variable in turn as the parameter,
   * and the others in every order, starting from their canonical order. So the first integrals of
   * an equation which several orders solve follow the canonical order of the variables.
   */
  private static List<int[]> orders(IAST vars) {
    final int n = vars.argSize();
    Integer[] sorted = new Integer[n];
    for (int i = 0; i < n; i++) {
      sorted[i] = i + 1;
    }
    Arrays.sort(sorted, (i, j) -> vars.get(i).compareTo(vars.get(j)));
    List<int[]> result = new ArrayList<int[]>();
    for (int b = 1; b <= n; b++) {
      int[] others = new int[n - 1];
      int k = 0;
      for (int index : sorted) {
        if (index != b) {
          others[k++] = index;
        }
      }
      for (int[] p : permutations(n - 1)) {
        int[] order = new int[n];
        order[0] = b;
        for (int i = 0; i < n - 1; i++) {
          order[i + 1] = others[p[i] - 1];
        }
        result.add(order);
      }
    }
    return result;
  }

  /**
   * A complete integral of <code>F(w_x1, ..., w_xn) == 0</code>, an equation which is nonlinear in
   * the derivatives and has neither the variables nor <code>w</code>: every derivative is constant
   * along a characteristic, so <code>w == C(1)*x1 + ... + C(n-1)*x(n-1) + q*xn + C(n)</code> where
   * the equation determines <code>q</code>. The last derivative which the equation determines is
   * the one solved for, and each of its values gives a branch.
   *
   * @return the branches as a list of lists of one rule, or {@link F#NIL}
   */
  private static @AllowNIL IExpr completeIntegral(IExpr lhs, IExpr uFunc, IExpr uApplied,
      IAST vars, IExpr[] derivative, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    final int n = vars.argSize();
    ISymbol[] p = new ISymbol[n + 1];
    IASTAppendable toSymbols = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      p[i] = F.Dummy("pvP" + i);
      toSymbols.append(F.Rule(derivative[i], p[i]));
    }
    IExpr f = engine.evaluate(F.subst(lhs, toSymbols));
    if (!f.isFree(uApplied.head(), true) || vars.exists(v -> !f.isFree(v))) {
      return F.NIL;
    }
    boolean nonlinear = false;
    for (int i = 1; i <= n && !nonlinear; i++) {
      IExpr partial = engine.evaluate(F.D(f, p[i]));
      for (int j = 1; j <= n; j++) {
        if (!partial.isFree(p[j])) {
          nonlinear = true;
          break;
        }
      }
    }
    if (!nonlinear) {
      return F.NIL;
    }
    for (int solved = n; solved >= 1; solved--) {
      engine.checkTimeLimit();
      if (f.isFree(p[solved])) {
        continue;
      }
      final int counter = engine.getConstantCounter();
      IExpr[] c = new IExpr[n + 1];
      IExpr linear = F.C0;
      IExpr substituted = f;
      for (int i = 1, k = 1; i <= n; i++) {
        if (i != solved) {
          c[k] = F.C(engine.incConstantCounter());
          substituted = F.subst(substituted, p[i], c[k]);
          linear = F.Plus(linear, F.Times(c[k], vars.get(i)));
          k++;
        }
      }
      IExpr additive = F.C(engine.incConstantCounter());
      substituted = engine.evaluate(substituted);
      IAST values = DSolveUtil.extractSolveResults(
          engine.evalQuiet(F.SolveDistinct(F.Equal(substituted, F.C0), F.List(p[solved]))));
      IASTAppendable branches = F.ListAlloc(values.argSize());
      for (IExpr q : values) {
        boolean freeOfDerivatives = true;
        for (int j = 1; j <= n; j++) {
          freeOfDerivatives &= q.isFree(p[j]);
        }
        if (!freeOfDerivatives) {
          continue;
        }
        IExpr body = engine.evaluate(
            F.Expand(F.Plus(linear, F.Times(q, vars.get(solved)), additive)));
        if (solves(lhs, uApplied, vars, body, engine)) {
          branches.append(F.list(F.Rule(uFunc, uFunc.isAST() ? body : F.Function(vars, body))));
        }
      }
      if (branches.argSize() > 0) {
        // a family of constants rather than the general solution with an arbitrary function
        ctx.addMessage("nlpde", F.CEmptyList);
        return branches;
      }
      engine.setConstantCounter(counter);
    }
    return F.NIL;
  }

  /** The permutations of the indices <code>1, ..., n</code> in lexicographic order. */
  private static List<int[]> permutations(int n) {
    List<int[]> result = new ArrayList<int[]>();
    int[] p = new int[n];
    for (int i = 0; i < n; i++) {
      p[i] = i + 1;
    }
    while (true) {
      result.add(p.clone());
      int i = n - 2;
      while (i >= 0 && p[i] > p[i + 1]) {
        i--;
      }
      if (i < 0) {
        return result;
      }
      int j = n - 1;
      while (p[j] < p[i]) {
        j--;
      }
      int t = p[i];
      p[i] = p[j];
      p[j] = t;
      for (int l = i + 1, r = n - 1; l < r; l++, r--) {
        t = p[l];
        p[l] = p[r];
        p[r] = t;
      }
    }
  }

  private static @AllowNIL IExpr byCharacteristics(IExpr lhs, IExpr rest, IExpr uApplied,
      IAST vars, IExpr[] coefficient, int[] order, EvalEngine engine) {
    final int n = order.length;
    final IExpr b = vars.get(order[0]);
    ISymbol[] c = new ISymbol[n + 1];
    for (int i = 1; i <= n; i++) {
      c[i] = F.Dummy("pvC" + i);
    }
    // on[i]: the variable order[i] as a function of b on a characteristic, with the constants
    // c[1], ..., c[i]; phi[i]: the first integral which is c[i]
    IExpr[] on = new IExpr[n];
    IExpr[] phi = new IExpr[n];
    for (int i = 1; i < n; i++) {
      IExpr v = vars.get(order[i]);
      IExpr ratio =
          engine.evaluate(F.Simplify(F.Divide(coefficient[order[i]], coefficient[order[0]])));
      for (int j = i + 1; j < n; j++) {
        if (!ratio.isFree(vars.get(order[j]))) {
          return F.NIL;
        }
      }
      for (int j = 1; j < i; j++) {
        ratio = F.subst(ratio, vars.get(order[j]), on[j]);
      }
      ratio = engine.evaluate(ratio);
      on[i] = ratio.isZero() ? c[i] : alongCharacteristic(ratio, v, b, c[i], engine);
      if (on[i].isNIL()) {
        return F.NIL;
      }
      // its inert integrals go into the integrands of the later ones: their variables are kept
      // apart
      on[i] = DSolveODE.shiftInertVariables(on[i], INERT_OFFSET * i);
      phi[i] = ratio.isZero() ? v : solvedFor(F.Equal(v, on[i]), c[i], engine);
      if (phi[i].isNIL()) {
        return F.NIL;
      }
    }
    // the first integrals in the variables alone: phi[i] has the constants of the earlier ones
    IExpr[] integral = new IExpr[n];
    for (int i = 1; i < n; i++) {
      IExpr value = phi[i];
      for (int j = i - 1; j >= 1; j--) {
        value = F.subst(value, c[j], phi[j]);
      }
      integral[i] = engine.evaluate(F.Simplify(value));
      for (int j = 1; j < n; j++) {
        if (!integral[i].isFree(c[j])) {
          return F.NIL;
        }
      }
      if (integral[i].isFree(vars.get(order[i]))) {
        return F.NIL;
      }
    }
    IASTAppendable arbitrary = F.ast(F.C(engine.incConstantCounter()), n - 1);
    for (int i = 1; i < n; i++) {
      arbitrary.append(integral[i]);
    }
    IExpr body;
    if (rest.isZero()) {
      body = arbitrary;
    } else {
      // w on the characteristic: w'(b) == -rest/a_b
      ISymbol w = F.Dummy("pvW");
      IExpr wOfB = F.unaryAST1(w, b);
      IExpr rate = F.Divide(F.Negate(rest), coefficient[order[0]]);
      rate = F.subst(rate, uApplied, wOfB);
      for (int j = n - 1; j >= 1; j--) {
        rate = F.subst(rate, vars.get(order[j]), on[j]);
      }
      rate = engine.evaluate(rate);
      IExpr onW = generalSolution(F.Equal(F.D(wOfB, b), rate), wOfB, b, c[n], engine);
      if (onW.isNIL()) {
        return F.NIL;
      }
      body = F.subst(onW, c[n], arbitrary);
      for (int j = n - 1; j >= 1; j--) {
        body = F.subst(body, c[j], integral[j]);
      }
      body = engine.evaluate(F.Simplify(body));
      for (int j = 1; j <= n; j++) {
        if (!body.isFree(c[j])) {
          return F.NIL;
        }
      }
      if (!body.isFree(w, true)) {
        return F.NIL;
      }
    }
    body = DSolveODE.compactInertVariables(body);
    return solves(lhs, uApplied, vars, body, engine) ? body : F.NIL;
  }

  /**
   * The solution <code>C(k)(F1, ..., F(n-1))</code> of a homogeneous equation with
   * <code>n-1</code> functionally independent polynomial first integrals <code>Fi</code> of a
   * total degree up to {@link #MAX_INTEGRAL_DEGREE_3} or {@link #MAX_INTEGRAL_DEGREE}, or
   * {@link F#NIL}.
   */
  private static @AllowNIL IExpr byPolynomialIntegrals(IExpr lhs, IExpr uApplied, IAST vars,
      IExpr[] coefficient, EvalEngine engine) {
    final int n = vars.argSize();
    final int maxDegree = n == 3 ? MAX_INTEGRAL_DEGREE_3 : MAX_INTEGRAL_DEGREE;
    List<IExpr> integrals = new ArrayList<IExpr>();
    for (int degree = 1; degree <= maxDegree && integrals.size() < n - 1; degree++) {
      IAST candidates = polynomialIntegrals(coefficient, vars, degree, engine);
      if (candidates.isNIL()) {
        return F.NIL;
      }
      List<IExpr> accepted = new ArrayList<IExpr>();
      for (IExpr candidate : candidates) {
        engine.checkTimeLimit();
        if (integrals.size() + accepted.size() == n - 1) {
          break;
        }
        // keep a candidate which is functionally independent of the integrals so far
        List<IExpr> extended = new ArrayList<IExpr>(integrals);
        extended.addAll(accepted);
        extended.add(candidate);
        if (jacobianRank(extended, vars, engine) == extended.size()) {
          accepted.add(candidate);
        }
      }
      // the integrals of one degree in canonical order, whatever order the null space has
      accepted.sort((a, b) -> a.compareTo(b));
      integrals.addAll(accepted);
    }
    if (integrals.size() != n - 1) {
      return F.NIL;
    }
    IASTAppendable body = F.ast(F.C(engine.incConstantCounter()), n - 1);
    for (IExpr integral : integrals) {
      body.append(integral);
    }
    return solves(lhs, uApplied, vars, body, engine) ? body : F.NIL;
  }

  /**
   * A basis of the polynomials <code>F</code> without constant term of a total degree up to
   * <code>degree</code> with <code>a1*F_x1 + ... + an*F_xn == 0</code>.
   *
   * @return the list of the basis polynomials, or {@link F#NIL} if the coefficients aren't
   *         rational functions of the variables
   */
  private static @AllowNIL IAST polynomialIntegrals(IExpr[] coefficient, IAST vars, int degree,
      EvalEngine engine) {
    final int n = vars.argSize();
    // the monomials of total degree 1 to degree, and an unknown coefficient for each
    List<IExpr> monomials = new ArrayList<IExpr>();
    for (int d = 1; d <= degree; d++) {
      monomialsOfDegree(vars, 1, d, F.C1, monomials);
    }
    IASTAppendable unknowns = F.ListAlloc(monomials.size());
    IASTAppendable ansatz = F.PlusAlloc(monomials.size());
    for (int m = 0; m < monomials.size(); m++) {
      ISymbol k = F.Dummy("pvK" + (m + 1));
      unknowns.append(k);
      ansatz.append(F.Times(k, monomials.get(m)));
    }
    IASTAppendable field = F.PlusAlloc(n);
    for (int i = 1; i <= n; i++) {
      field.append(F.Times(coefficient[i], F.D(ansatz, vars.get(i))));
    }
    IExpr numerator =
        engine.evaluate(F.Expand(F.Numerator(F.Together(engine.evaluate(field)))));
    if (!numerator.isPolynomial(vars)) {
      return F.NIL;
    }
    // every coefficient of the numerator, a linear form in the unknowns, is zero
    IExpr rules = engine.evaluate(F.CoefficientRules(numerator, vars));
    if (!rules.isList()) {
      return F.NIL;
    }
    IASTAppendable matrix = F.ListAlloc(rules.argSize());
    for (IExpr rule : (IAST) rules) {
      if (!rule.isRule()) {
        return F.NIL;
      }
      IExpr form = engine.evaluate(F.Expand(rule.second()));
      IASTAppendable row = F.ListAlloc(unknowns.argSize());
      for (IExpr k : unknowns) {
        row.append(engine.evaluate(F.Coefficient(form, k)));
      }
      matrix.append(row);
    }
    IExpr nullSpace = matrix.argSize() == 0 ? F.NIL : engine.evaluate(F.NullSpace(matrix));
    if (!nullSpace.isList()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(nullSpace.argSize());
    for (IExpr vector : (IAST) nullSpace) {
      if (!vector.isList() || vector.argSize() != monomials.size()) {
        return F.NIL;
      }
      IASTAppendable polynomial = F.PlusAlloc(monomials.size());
      for (int m = 0; m < monomials.size(); m++) {
        polynomial.append(F.Times(vector.getAt(m + 1), monomials.get(m)));
      }
      // without a constant factor, as the integral is an argument of an arbitrary function
      IExpr integral = engine.evaluate(F.Together(polynomial));
      integral = engine.evaluate(F.Numerator(integral));
      IExpr content = engine.evaluate(F.binaryAST2(S.FactorTermsList, integral, vars));
      if (content.isList() && content.argSize() >= 2 && content.first().isNumber()
          && !content.first().isZero()) {
        integral = engine.evaluate(F.Expand(F.Divide(integral, content.first())));
      }
      final IExpr found = integral;
      if (vars.exists(v -> !found.isFree(v))) {
        result.append(found);
      }
    }
    return result;
  }

  /**
   * Append the monomials of total degree <code>degree</code> in the variables from index
   * <code>from</code> on, times <code>prefix</code>, to <code>result</code>.
   */
  private static void monomialsOfDegree(IAST vars, int from, int degree, IExpr prefix,
      List<IExpr> result) {
    if (degree == 0) {
      result.add(prefix);
      return;
    }
    for (int i = from; i <= vars.argSize(); i++) {
      monomialsOfDegree(vars, i, degree - 1,
          prefix.isOne() ? vars.get(i) : F.Times(prefix, vars.get(i)), result);
    }
  }

  /** The rank of the Jacobian matrix of the functions in the variables. */
  private static int jacobianRank(List<IExpr> functions, IAST vars, EvalEngine engine) {
    IASTAppendable jacobian = F.ListAlloc(functions.size());
    for (IExpr function : functions) {
      IASTAppendable row = F.ListAlloc(vars.argSize());
      for (IExpr v : vars) {
        row.append(F.D(function, v));
      }
      jacobian.append(row);
    }
    return engine.evaluate(F.MatrixRank(engine.evaluate(jacobian))).toIntDefault();
  }

  /**
   * The solution <code>v == V(b, c)</code> of <code>v'(b) == rate</code> with the constant
   * <code>c</code>, or {@link F#NIL} if there isn't exactly one.
   */
  private static @AllowNIL IExpr alongCharacteristic(IExpr rate, IExpr v, IExpr b, ISymbol c,
      EvalEngine engine) {
    ISymbol f = F.Dummy("pvF");
    IExpr fOfB = F.unaryAST1(f, b);
    return generalSolution(F.Equal(F.D(fOfB, b), F.subst(rate, v, fOfB)), fOfB, b, c, engine);
  }

  /** The general solution of an ordinary equation of first order, its constant named <code>c</code>. */
  private static @AllowNIL IExpr generalSolution(IExpr equation, IExpr fOfB, IExpr b, ISymbol c,
      EvalEngine engine) {
    final int counter = engine.getConstantCounter();
    IExpr solution;
    try {
      solution = engine.evalQuiet(F.DSolve(equation, fOfB, b));
    } finally {
      engine.setConstantCounter(counter);
    }
    if (!solution.isListOfLists() || solution.argSize() != 1 || solution.first().argSize() != 1
        || !solution.first().first().isRule()) {
      return F.NIL;
    }
    IExpr value = solution.first().first().second();
    // an integral without a closed form is kept inert; an unevaluated Integrate or Solve is no
    // solution
    if (!value.isFree(fOfB.head(), true) || !value.isFree(x -> x.isAST(S.Integrate), true)
        || !value.isFree(S.Solve, true) || !value.isFree(S.InverseFunction, true)
        || !value.isFree(x -> x.isInactiveFunction(S.Sum), true)) {
      return F.NIL;
    }
    IExpr[] constant = new IExpr[] {F.NIL};
    boolean[] several = new boolean[1];
    value.isFree(x -> {
      if (x.isAST(S.C, 2) && x.first().isInteger()) {
        if (constant[0].isPresent() && !constant[0].equals(x)) {
          several[0] = true;
        }
        constant[0] = x;
      }
      return false;
    }, true);
    if (several[0] || constant[0].isNIL()) {
      return F.NIL;
    }
    return F.subst(value, constant[0], c);
  }

  /** The one solution of <code>equation</code> for <code>c</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr solvedFor(IExpr equation, ISymbol c, EvalEngine engine) {
    IExpr solution = engine.evalQuiet(F.Solve(equation, c));
    if (!solution.isListOfLists() || solution.argSize() != 1 || solution.first().argSize() != 1
        || !solution.first().first().isRule()) {
      return F.NIL;
    }
    IExpr value = solution.first().first().second();
    return value.isFree(c) && value.isFree(S.ConditionalExpression, true) ? value : F.NIL;
  }

  /** Whether <code>body</code> with its arbitrary function solves the equation. */
  private static boolean solves(IExpr lhs, IExpr uApplied, IAST vars, IExpr body,
      EvalEngine engine) {
    IExpr residual = engine.evaluate(
        F.ReplaceAll(lhs, F.Rule(uApplied.head(), F.Function(vars, body))));
    if (residual.isZero()) {
      return true;
    }
    if (!residual.isFree(uApplied.head(), true)) {
      return false;
    }
    // over one denominator first: the residual of an exponential factor times the arbitrary
    // function has more than a thousand leaves, which the zero test doesn't look at
    if (engine.evalQuiet(F.Together(residual)).isZero()) {
      return true;
    }
    return engine.evalQuiet(F.PossibleZeroQ(residual)).isTrue();
  }
}
