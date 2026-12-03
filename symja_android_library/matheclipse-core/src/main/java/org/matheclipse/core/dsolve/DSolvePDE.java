package org.matheclipse.core.dsolve;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The partial differential equation solvers of {@link DSolve}.
 */
final class DSolvePDE {

  private DSolvePDE() {}

  /** The symbol standing for u, its first derivatives and its second derivatives. */
  private static final int U = 0, P = 1, Q = 2, PP = 3, PQ = 4, QQ = 5;

  /**
   * The time budget of the families of functions which contain the data. They are tried before
   * the method which fits the conditions to a general solution, and a family which doesn't close
   * must not use up the time of that method.
   */
  private static final long FAMILIES_MILLIS = 20000;

  /**
   * The time budget of the characteristics in three or more variables: every order of the
   * variables is an attempt with ordinary differential equations of its own.
   */
  private static final long CHARACTERISTICS_MILLIS = 20000;

  /**
   * Solves a partial differential equation in two independent variables, or a first-order one in
   * three to {@link DSolvePDECharacteristics#MAX_VARIABLES} variables without conditions, which
   * {@link DSolvePDECharacteristics} solves.
   *
   * <p>
   * The order the methods are tried in carries meaning. An equation which is quasi-linear may also
   * be a Clairaut equation with a linear <code>f</code>, and it has to receive the general solution
   * with its arbitrary function rather than the two parameter complete integral, so the linear and
   * quasi-linear methods come first. Charpit's method comes after Clairaut's because Clairaut's
   * gives the same family in a much simpler form.
   *
   * @param equation the equation, or an expression which is meant to be zero
   * @param uFunc the unknown, either <code>u</code> or <code>u(x,y)</code>
   * @param xVars the independent variables
   */
  static IExpr solvePDE(IExpr equation, IExpr uFunc, IAST xVars, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (xVars.argSize() >= 3 && xVars.argSize() <= DSolvePDECharacteristics.MAX_VARIABLES) {
      IExpr general = TimeLimits.call(engine,
          () -> DSolvePDECharacteristics.solve(equation, uFunc, xVars, ctx),
          MachineProfile.millis(CHARACTERISTICS_MILLIS), () -> F.NIL);
      if (ctx.conditions.argSize() == 0 || general.isNIL()) {
        return general;
      }
      return cauchyProblem(equation, uFunc, xVars, general, ctx);
    }
    if (xVars.argSize() != 2) {
      return F.NIL;
    }
    IExpr x = xVars.arg1();
    IExpr y = xVars.arg2();
    if (!x.isSymbol() || !y.isSymbol()) {
      return F.NIL;
    }
    IExpr uApplied = uFunc.isAST() ? uFunc : F.binaryAST2(uFunc, x, y);

    IExpr lhs = equation;
    if (equation.isEqual()) {
      lhs = S.Subtract.of(engine, equation.first(), equation.second());
    }
    lhs = engine.evaluate(F.ExpandAll(lhs));

    int order = partialOrder(lhs, uApplied.head(), engine);
    IExpr body = F.NIL;
    // A method which declines has usually taken arbitrary constants out of the counter already, so
    // it is reset before the next one is tried and the answer starts at C(1).
    int counter = engine.getConstantCounter();
    // The problems whose answer is a formula in the data, which is written down rather than found
    // by fitting the conditions to a general solution afterwards.
    boolean conditionsUsed = false;
    if (ctx.conditions.argSize() > 0) {
      // a family of functions which contains the data, checked against equation and conditions
      final IExpr residual = lhs;
      body = TimeLimits.call(engine, () -> DSolvePDEFamilies.solve(residual, uApplied, x, y, ctx),
          MachineProfile.millis(FAMILIES_MILLIS), () -> F.NIL);
      if (body.isNIL()) {
        engine.setConstantCounter(counter);
        body = DSolvePDEInitialValue.solve(lhs, uApplied, x, y, ctx);
      }
      conditionsUsed = body.isPresent();
      if (body.isNIL()) {
        engine.setConstantCounter(counter);
      }
    }
    if (body.isNIL()) {
      if (order == 1) {
        body = pdeCharacteristics(lhs, uApplied, x, y, ctx);
        if (body.isNIL()) {
          engine.setConstantCounter(counter);
          body = pdeSingleDerivative(lhs, uApplied, x, y, ctx);
        }
        if (body.isNIL()) {
          engine.setConstantCounter(counter);
          body = pdeSingleDerivative(lhs, uApplied, y, x, ctx);
        }
        if (body.isNIL()) {
          engine.setConstantCounter(counter);
          body = pdeClairaut(lhs, uApplied, x, y, ctx);
        }
        if (body.isNIL()) {
          engine.setConstantCounter(counter);
          body = pdeCharpit(lhs, uApplied, x, y, ctx);
        }
      } else if (order == 2) {
        body = pdeSecondOrderConstant(lhs, uApplied, x, y, ctx);
      }
      if (body.isNIL() && order >= 2) {
        engine.setConstantCounter(counter);
        body = pdeSingleDerivative(lhs, uApplied, x, y, ctx);
        if (body.isNIL()) {
          engine.setConstantCounter(counter);
          body = pdeSingleDerivative(lhs, uApplied, y, x, ctx);
        }
      }
      if (body.isNIL() && order == 2 && ctx.conditions.argSize() == 0) {
        engine.setConstantCounter(counter);
        body = DSolvePDEFamilies.liouville(lhs, uApplied, x, y, ctx);
      }
    }
    if (body.isNIL()) {
      return F.NIL;
    }
    if (ctx.conditions.argSize() > 0 && !conditionsUsed) {
      // each branch of the general solution is fitted on its own, and one which then misses the
      // condition is no solution: -Sqrt(...) of u^2 == ... for the value u(x, 0) == 1
      IAST general = body.makeList();
      IASTAppendable fitted = F.ListAlloc(general.argSize());
      for (int i = 1; i <= general.argSize(); i++) {
        IExpr branch = applyPDEConditions(general.get(i), uApplied, F.List(x, y), ctx);
        if (branch.isPresent()) {
          fitted.append(branch);
        }
      }
      if (fitted.argSize() == 0) {
        return F.NIL;
      }
      body = fitted.argSize() == 1 ? fitted.arg1() : fitted;
    }
    // A complete integral may come in several branches, one per root of the equation for the
    // second derivative, and each of them is a solution in its own right.
    IAST branches = body.makeList();
    IASTAppendable result = F.ListAlloc(branches.argSize());
    for (int i = 1; i <= branches.argSize(); i++) {
      IExpr branch = branches.get(i);
      if (!conditionsUsed
          && !DSolveVerify.acceptPDE(F.list(lhs), uApplied, xVars, branch, engine)) {
        continue;
      }
      if (uFunc.isSymbol()) {
        result.append(F.List(F.Rule(uFunc, F.Function(F.List(x, y), branch))));
      } else {
        result.append(F.List(F.Rule(uFunc, branch)));
      }
    }
    return result.argSize() > 0 ? result : F.NIL;
  }

  /** Whether the head of <code>ast</code> is <code>Derivative(n1, n2, ...)(head)</code>. */
  private static boolean isDerivativeOf(IAST ast, IExpr head) {
    if (ast.head().isAST()) {
      IAST derivativeHead = (IAST) ast.head();
      return derivativeHead.head().isAST(S.Derivative) && derivativeHead.isAST1()
          && derivativeHead.arg1().equals(head);
    }
    return false;
  }

  /** Whether the expression differentiates the given function, i.e. is an equation and not a condition. */
  static boolean differentiates(IExpr expr, IExpr head) {
    if (!expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    if (isDerivativeOf(ast, head)) {
      return true;
    }
    for (int i = 0; i < ast.size(); i++) {
      if (differentiates(ast.get(i), head)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Determines the arbitrary function of a general solution from a condition which prescribes the
   * values of the unknown along a curve, in two variables, or on a hypersurface, in more: the
   * arguments of the unknown in the condition depend on all variables but one, which are the
   * parameters of the data, as in <code>u(x, 0) == f(x)</code>, <code>u(x, x^2) == f(x)</code> or
   * <code>u(x, y, 0) == f(x, y)</code>.
   *
   * <p>
   * Writing the general solution as <code>S(v, C(1)(g1(v), ..., gm(v)))</code>, the arguments
   * <code>gi</code> on the data are functions of the parameters. Solving <code>gi == si</code> for
   * the parameters expresses the data in terms of the arguments, and the condition then gives the
   * value of the arbitrary function there. Every branch of that inversion and every root of the
   * condition is a candidate: one which the condition holds for, after putting it back in, is
   * taken; then one which holds for the principal branch of the roots; and in two variables the
   * first one which the condition doesn't refute at sample points, else the one which meets the data
   * at the most of them, on a part of the curve.
   *
   * @return the solution with the arbitrary function determined, or {@link F#NIL} if the condition
   *         is not of that shape or does not determine it
   */
  @AllowNIL
  static IExpr applyPDEConditions(IExpr body, IExpr uApplied, IAST vars, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (ctx.conditions.argSize() != 1) {
      return F.NIL;
    }
    final int n = vars.argSize();
    IExpr head = uApplied.head();
    IExpr condition = ctx.conditions.arg1();
    IExpr value = F.NIL;
    IExpr applied = F.NIL;
    if (condition.isEqual() && condition.first().isAST(head, n + 1)) {
      applied = condition.first();
      value = condition.second();
    } else if (condition.isEqual() && condition.second().isAST(head, n + 1)) {
      applied = condition.second();
      value = condition.first();
    }
    if (applied.isNIL() || !value.isFree(head, true)) {
      return F.NIL;
    }
    // the parameters of the data: the variables its arguments depend on
    IASTAppendable parameters = F.ListAlloc(n);
    for (IExpr v : vars) {
      if (!applied.isFree(v)) {
        parameters.append(v);
      }
    }
    if (parameters.argSize() != n - 1) {
      return F.NIL;
    }
    for (IExpr v : vars) {
      if (!parameters.contains(v) && !value.isFree(v)) {
        return F.NIL;
      }
    }

    // The one arbitrary function of the general solution, and the arguments it is applied to.
    IExpr arbitrary = findArbitraryFunction(body);
    if (arbitrary.isNIL() || ((IAST) arbitrary).argSize() != n - 1) {
      return F.NIL;
    }
    IExpr constant = arbitrary.head();
    IExpr unknown = F.Dummy("w");
    IExpr withUnknown = F.subst(body, arbitrary, unknown);
    if (!withUnknown.isFree(constant, true)) {
      return F.NIL;
    }
    IASTAppendable onData = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      onData.append(F.Rule(vars.get(i), ((IAST) applied).get(i)));
    }
    // gi == si on the data
    IASTAppendable s = F.ListAlloc(n - 1);
    IASTAppendable equations = F.ListAlloc(n - 1);
    for (int i = 1; i < n; i++) {
      IExpr si = F.Dummy("s" + i);
      s.append(si);
      IExpr argument = engine.evaluate(F.ReplaceAll(arbitrary.getAt(i), onData));
      if (!parameters.exists(p -> !argument.isFree(p))) {
        // the data lie on a characteristic
        return F.NIL;
      }
      equations.append(F.Equal(argument, si));
    }
    IExpr inversion = engine.evalQuiet(F.Solve(equations, parameters));
    if (!inversion.isListOfLists() || inversion.argSize() == 0) {
      return F.NIL;
    }
    // the value of the arbitrary function at the data, in the parameters
    IExpr residual = engine.evaluate(F.Subtract(F.ReplaceAll(withUnknown, onData), value));
    IAST roots = DSolveUtil
        .extractSolveResults(engine.evalQuiet(F.SolveDistinct(F.Equal(residual, F.C0), F.List(unknown))));
    IExpr notRefuted = F.NIL;
    IExpr principal = F.NIL;
    // the branch which vanishes at the most sample points, at least two
    IExpr partly = F.NIL;
    int partlyZeros = 1;
    for (IExpr root : roots) {
      root = DSolveUtil.stripConditionalExpression(root);
      if (root.isNIL() || !root.isFree(unknown, true)) {
        continue;
      }
      for (IExpr branch : (IAST) inversion) {
        engine.checkTimeLimit();
        IExpr rules = DSolveUtil.stripConditionalExpression(branch);
        if (rules.isNIL() || !rules.isList() || ((IAST) rules).exists(
            r -> !r.isRule() || parameters.exists(p -> !r.second().isFree(p)))) {
          continue;
        }
        IExpr valueAt = engine.evaluate(F.ReplaceAll(root, rules));
        if (parameters.exists(p -> !valueAt.isFree(p))) {
          continue;
        }
        IExpr determined = engine.evaluate(F.subst(body, constant, F.Function(s, valueAt)));
        IExpr missed = engine.evaluate(F.Subtract(F.ReplaceAll(determined, onData), value));
        if (isZeroResidual(missed, engine)) {
          return engine.evaluate(F.Simplify(determined));
        }
        if (principal.isNIL() && isZeroResidual(
            engine.evaluate(F.PowerExpand(factorRadicands(missed, engine))), engine)) {
          principal = determined;
        }
        // Solve answers formally: the value which a squared equation gives the arbitrary function
        // may belong to the other branch of the root
        if (notRefuted.isNIL() && n == 2) {
          IExpr pinned = DSolveVerify.pinUnknownFunctions(missed, F.CEmptyList, engine);
          if (!DSolveVerify.refutesCondition(pinned, engine)) {
            notRefuted = determined;
          } else {
            // the branch of an inverse which meets the data on a part of the curve only, as a
            // root of a cubic does between its turning points
            int zeros = DSolveVerify.vanishingSamples(pinned, engine);
            if (zeros > partlyZeros) {
              partly = determined;
              partlyZeros = zeros;
            }
          }
        }
      }
    }
    IExpr determined =
        principal.isPresent() ? principal : notRefuted.isPresent() ? notRefuted : partly;
    return determined.isPresent() ? engine.evaluate(F.Simplify(determined)) : F.NIL;
  }

  /**
   * The general solution in three or more variables fitted to data on a hypersurface by
   * {@link #applyPDEConditions}, each branch on its own and checked against the equation.
   *
   * @param general the general solution, a list of lists of one rule
   */
  @AllowNIL
  private static IExpr cauchyProblem(IExpr equation, IExpr uFunc, IAST xVars, IExpr general,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (!general.isListOfLists()) {
      return F.NIL;
    }
    IExpr uApplied = uFunc;
    if (!uFunc.isAST()) {
      IASTAppendable applied = F.ast(uFunc, xVars.argSize());
      applied.appendArgs(xVars);
      uApplied = applied;
    }
    IExpr lhs = equation.isEqual()
        ? engine.evaluate(F.Subtract(equation.first(), equation.second()))
        : equation;
    IASTAppendable result = F.ListAlloc(general.argSize());
    for (IExpr branch : (IAST) general) {
      if (branch.argSize() != 1 || !branch.first().isRule()) {
        continue;
      }
      IExpr body = engine.evaluate(F.ReplaceAll(uApplied, branch.first()));
      IExpr fitted = applyPDEConditions(body, uApplied, xVars, ctx);
      if (fitted.isNIL()
          || !DSolveVerify.acceptPDE(F.list(lhs), uApplied, xVars, fitted, engine)) {
        continue;
      }
      result.append(
          F.list(F.Rule(uFunc, uFunc.isAST() ? fitted : F.Function(xVars, fitted))));
    }
    return result.argSize() > 0 ? result : F.NIL;
  }

  /**
   * <code>expr</code> with the bases of its fractional powers factored, so that the principal
   * branch of <code>Sqrt(4 - 8*x + 4*x^2)</code> is seen to be <code>2*(x - 1)</code>.
   */
  private static IExpr factorRadicands(IExpr expr, EvalEngine engine) {
    IExpr factored = expr.replaceAll(e -> {
      if (e.isPower() && e.exponent().isFraction() && e.base().isPlus()) {
        IExpr base = engine.evaluate(F.Factor(e.base()));
        return base.equals(e.base()) ? F.NIL : F.Power(base, e.exponent());
      }
      return F.NIL;
    });
    return factored.isPresent() ? engine.evaluate(factored) : expr;
  }

  /** The time budget of the simplification which shows that a residual of the data is zero. */
  private static final long RESIDUAL_MILLIS = 5000;

  /**
   * Whether the residual of a condition is zero, as written or after simplification. A test at
   * sample points is not enough: the branch of a root which meets the data on a part of the curve
   * only is zero at some of them.
   */
  private static boolean isZeroResidual(IExpr residual, EvalEngine engine) {
    if (residual.isZero()) {
      return true;
    }
    if (!residual.isFree(x -> x.isAST(S.C, 2), true)) {
      return false;
    }
    if (engine.evalQuiet(F.Together(residual)).isZero()) {
      return true;
    }
    IExpr simplified = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Simplify(residual)), MachineProfile.millis(RESIDUAL_MILLIS));
    return simplified.isPresent() && simplified.isZero();
  }

  /** The first arbitrary function <code>C(k)(...)</code> of a general solution. */
  private static IExpr findArbitraryFunction(IExpr expr) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    if (ast.argSize() >= 1 && ast.head().isAST(S.C, 2)) {
      return ast;
    }
    for (int i = 0; i < ast.size(); i++) {
      IExpr found = findArbitraryFunction(ast.get(i));
      if (found.isPresent()) {
        return found;
      }
    }
    return F.NIL;
  }

  /** The highest total order in which the unknown is differentiated. */
  private static int partialOrder(IExpr expr, IExpr head, EvalEngine engine) {
    if (!expr.isAST()) {
      return -1;
    }
    IAST ast = (IAST) expr;
    if (isDerivativeOf(ast, head)) {
      IAST derivative = (IAST) ((IAST) ast.head()).head();
      int total = 0;
      for (int i = 1; i <= derivative.argSize(); i++) {
        int part = derivative.get(i).toIntDefault();
        if (!F.isPresent(part)) {
          return -1;
        }
        total += part;
      }
      return total;
    }
    if (ast.head().equals(head)) {
      return 0;
    }
    int max = -1;
    for (int i = 0; i < ast.size(); i++) {
      int found = partialOrder(ast.get(i), head, engine);
      if (found > max) {
        max = found;
      }
    }
    return max;
  }

  /**
   * The equation with <code>u</code> and its derivatives replaced by plain symbols, so that it can
   * be differentiated with respect to them and solved for them as an algebraic expression.
   *
   * @param symbols filled with the symbols standing for u, u_x, u_y, u_xx, u_xy and u_yy
   */
  private static IExpr toAlgebraic(IExpr lhs, IExpr uApplied, IExpr x, IExpr y, IExpr[] symbols,
      EvalEngine engine) {
    symbols[U] = F.Dummy("pdeU");
    symbols[P] = F.Dummy("pdeP");
    symbols[Q] = F.Dummy("pdeQ");
    symbols[PP] = F.Dummy("pdePP");
    symbols[PQ] = F.Dummy("pdePQ");
    symbols[QQ] = F.Dummy("pdeQQ");
    IExpr result = lhs;
    // Highest order first, so that replacing a lower one cannot destroy a higher one.
    result = F.subst(result, engine.evaluate(F.D(uApplied, F.List(x, F.C2))), symbols[PP]);
    result = F.subst(result, engine.evaluate(F.D(uApplied, F.List(x, F.C1), F.List(y, F.C1))), symbols[PQ]);
    result = F.subst(result, engine.evaluate(F.D(uApplied, F.List(y, F.C2))), symbols[QQ]);
    result = F.subst(result, engine.evaluate(F.D(uApplied, x)), symbols[P]);
    result = F.subst(result, engine.evaluate(F.D(uApplied, y)), symbols[Q]);
    result = F.subst(result, uApplied, symbols[U]);
    result = engine.evaluate(F.ExpandAll(result));
    return result.isFree(uApplied.head(), true) ? result : F.NIL;
  }

  /**
   * Solves an equation in which only one of the two first derivatives occurs, by treating the other
   * variable as a parameter and solving the resulting ordinary differential equation.
   *
   * <p>
   * The constants of that integration are constant along the characteristic only, so they become
   * arbitrary functions of the parameter: <code>D(u(x,y),x) == 1</code> has the general solution
   * <code>x + C(1)(y)</code>, not <code>x + C(1)</code>.
   *
   * @param solveVar the variable which is differentiated
   * @param paramVar the variable which is held fixed
   */
  private static IExpr pdeSingleDerivative(IExpr lhs, IExpr uApplied, IExpr solveVar,
      IExpr paramVar, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    final IExpr head = uApplied.head();
    final int position = solveVar.equals(uApplied.first()) ? 1 : 2;
    IExpr wDummy = F.Dummy("w");
    IAST w = F.unaryAST1(wDummy, solveVar);
    IExpr converted = engine.evaluate(F.subst(lhs, e -> {
      if (e.equals(uApplied)) {
        return w;
      }
      if (e.isAST2() && isDerivativeOf((IAST) e, head) && e.first().equals(uApplied.first())
          && e.second().equals(uApplied.second())) {
        IAST derivative = (IAST) ((IAST) e.head()).head();
        if (derivative.isAST2() && derivative.get(3 - position).isZero()) {
          return F.D(w, F.List(solveVar, derivative.get(position)));
        }
      }
      return F.NIL;
    }));
    if (!converted.isFree(head, true)) {
      return F.NIL;
    }
    IExpr constant = ctx.nextConstant();
    IExpr solved = DSolveODE.solveSingleODE(F.Equal(converted, F.C0), solveVar, F.List(w), constant,
        ctx);
    if (solved.isNIL()) {
      solved = DSolveODE.odeSolve(engine, F.Equal(converted, F.C0), solveVar, w, constant);
    }
    if (solved.isNIL()) {
      // an integral without a closed form, inert, with the other variable as a parameter
      solved =
          DSolveODE.solveWithInertIntegrals(F.Equal(converted, F.C0), solveVar, w, constant, ctx);
    }
    if (solved.isNIL()) {
      return F.NIL;
    }
    IExpr body = solved.isList() ? ((IAST) solved).arg1() : solved;
    if (body.isRule()) {
      body = ((IAST) body).second();
    }
    IASTAppendable constants = F.ListAlloc();
    DSolveEngine.constantsOf(body, constants);
    if (constants.isEmpty()) {
      return F.NIL;
    }
    IASTAppendable rules = F.ListAlloc(constants.argSize());
    for (IExpr c : constants) {
      rules.append(F.Rule(c, F.unaryAST1(c, paramVar)));
    }
    return engine.evaluate(F.subst(body, rules));
  }

  /**
   * The complete integral of a Clairaut equation <code>u == x*u_x + y*u_y + f(u_x,u_y)</code>,
   * which is <code>C(1)*x + C(2)*y + f(C(1),C(2))</code>.
   */
  private static IExpr pdeClairaut(IExpr lhs, IExpr uApplied, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr[] symbols = new IExpr[6];
    IExpr algebraic = toAlgebraic(lhs, uApplied, x, y, symbols, engine);
    if (algebraic.isNIL() || !isNonlinearInDerivatives(algebraic, symbols, engine)) {
      return F.NIL;
    }
    IExpr clairautPart = F.Plus(F.Negate(symbols[U]), F.Times(x, symbols[P]),
        F.Times(y, symbols[Q]));
    for (int sign = 0; sign < 2; sign++) {
      IExpr rest = engine.evaluate(F.ExpandAll(sign == 0 //
          ? F.Plus(algebraic, clairautPart)
          : F.Subtract(algebraic, clairautPart)));
      if (rest.isFree(x) && rest.isFree(y) && rest.isFree(symbols[U], true)) {
        IExpr c1 = ctx.nextConstant();
        IExpr c2 = ctx.nextConstant();
        IExpr f = engine.evaluate(
            F.subst(rest, F.List(F.Rule(symbols[P], c1), F.Rule(symbols[Q], c2))));
        // For sign 0 the equation reads u == x*u_x + y*u_y - rest, for sign 1 it reads
        // u == x*u_x + y*u_y + rest.
        IExpr body = F.Plus(F.Times(c1, x), F.Times(c2, y), sign == 0 ? F.Negate(f) : f);
        ctx.addMessage("nlpde", F.CEmptyList);
        return engine.evaluate(F.Expand(body));
      }
    }
    return F.NIL;
  }

  /**
   * A complete integral of a nonlinear first-order equation by Charpit's method, for the three
   * standard forms in which the auxiliary system has an immediate first integral.
   *
   * <p>
   * A complete integral is a family with two parameters rather than the general solution with its
   * arbitrary function, which is why a message is shown alongside it.
   */
  private static IExpr pdeCharpit(IExpr lhs, IExpr uApplied, IExpr x, IExpr y, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr[] symbols = new IExpr[6];
    IExpr f = toAlgebraic(lhs, uApplied, x, y, symbols, engine);
    if (f.isNIL() || !isNonlinearInDerivatives(f, symbols, engine)) {
      return F.NIL;
    }
    boolean freeOfX = f.isFree(x);
    boolean freeOfY = f.isFree(y);
    boolean freeOfU = f.isFree(symbols[U], true);

    IExpr body = F.NIL;
    if (freeOfX && freeOfY && freeOfU) {
      body = charpitDerivativesOnly(f, symbols, x, y, ctx);
    } else if (freeOfX && freeOfY) {
      body = charpitWithoutVariables(f, symbols, x, y, ctx);
    } else if (freeOfU) {
      body = charpitSeparable(f, symbols, x, y, ctx);
    }
    if (body.isPresent()) {
      ctx.addMessage("nlpde", F.CEmptyList);
    }
    return body;
  }

  /**
   * Charpit for <code>F(u_x,u_y) == 0</code>. Both derivatives are constant along a characteristic,
   * so <code>u_x == C(1)</code> and <code>u_y</code> is whatever the equation makes of it.
   */
  private static IExpr charpitDerivativesOnly(IExpr f, IExpr[] symbols, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr c1 = ctx.nextConstant();
    IExpr c2 = ctx.nextConstant();
    IExpr substituted = engine.evaluate(F.subst(f, symbols[P], c1));
    IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(substituted, F.C0), F.List(symbols[Q])));
    IAST values = DSolveUtil.extractSolveResults(solutions);
    IASTAppendable branches = F.ListAlloc(values.argSize());
    for (int i = 1; i <= values.argSize(); i++) {
      IExpr q = values.get(i);
      if (!q.isFree(symbols[Q], true) || !q.isFree(symbols[P], true)) {
        continue;
      }
      branches.append(engine.evaluate(F.Expand(F.Plus(F.Times(c1, x), F.Times(q, y), c2))));
    }
    if (branches.argSize() == 0) {
      return F.NIL;
    }
    return branches.argSize() == 1 ? branches.arg1() : branches;
  }

  /**
   * Charpit for <code>F(u,u_x,u_y) == 0</code>. Charpit's equations reduce to
   * <code>du_x/u_x == du_y/u_y</code>, so <code>u_y == C(1)*u_x</code>, and the equation becomes a
   * quadrature in <code>u</code>.
   */
  private static IExpr charpitWithoutVariables(IExpr f, IExpr[] symbols, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr c1 = ctx.nextConstant();
    IExpr c2 = ctx.nextConstant();
    IExpr substituted = engine.evaluate(F.subst(f, symbols[Q], F.Times(c1, symbols[P])));
    IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(substituted, F.C0), F.List(symbols[P])));
    IAST values = DSolveUtil.extractSolveResults(solutions);
    for (int i = 1; i <= values.argSize(); i++) {
      IExpr p = values.get(i);
      if (p.isZero() || !p.isFree(symbols[P], true) || !p.isFree(symbols[Q], true)) {
        continue;
      }
      IExpr integral = ctx.integrate(F.Divide(F.C1, p), symbols[U]);
      if (integral.isNIL()) {
        continue;
      }
      // Integrate(1/P, u) == x + C(1)*y + C(2) is the complete integral in implicit form.
      IExpr relation = F.Equal(integral, F.Plus(x, F.Times(c1, y), c2));
      IExpr explicit = engine.evaluate(F.SolveDistinct(relation, F.List(symbols[U])));
      IAST explicitValues = DSolveUtil.extractSolveResults(explicit);
      if (explicitValues.argSize() > 0 && explicitValues.arg1().isFree(symbols[U], true)) {
        return explicitValues.arg1();
      }
    }
    return F.NIL;
  }

  /**
   * Charpit for a separable <code>f(x,u_x) == g(y,u_y)</code>, recognized by the four mixed second
   * derivatives across the two groups vanishing. Each side equals a constant, which leaves one
   * quadrature per variable.
   */
  private static IExpr charpitSeparable(IExpr f, IExpr[] symbols, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr[] first = new IExpr[] {x, symbols[P]};
    IExpr[] second = new IExpr[] {y, symbols[Q]};
    for (IExpr a : first) {
      for (IExpr b : second) {
        if (!engine.evaluate(F.D(F.D(f, a), b)).isZero()) {
          return F.NIL;
        }
      }
    }
    IAST toZeroSecond = F.List(F.Rule(y, F.C0), F.Rule(symbols[Q], F.C0));
    IAST toZeroFirst = F.List(F.Rule(x, F.C0), F.Rule(symbols[P], F.C0));
    IExpr fPart = engine.evaluate(F.subst(f, toZeroSecond));
    IExpr gPart = engine.evaluate(F.subst(f, toZeroFirst));
    // Subtracting the value at the reference point keeps fPart + gPart == reference equivalent to
    // the equation itself when it has a constant term.
    IExpr reference = engine.evaluate(F.subst(gPart, toZeroSecond));

    IExpr c1 = ctx.nextConstant();
    IExpr c2 = ctx.nextConstant();
    IExpr pSolutions = engine.evaluate(F.SolveDistinct(F.Equal(fPart, c1), F.List(symbols[P])));
    IExpr qSolutions = engine
        .evaluate(F.SolveDistinct(F.Equal(gPart, F.Subtract(reference, c1)), F.List(symbols[Q])));
    IAST pValues = DSolveUtil.extractSolveResults(pSolutions);
    IAST qValues = DSolveUtil.extractSolveResults(qSolutions);
    if (pValues.argSize() == 0 || qValues.argSize() == 0) {
      return F.NIL;
    }
    IExpr qIntegral = ctx.integrate(qValues.arg1(), y);
    if (qIntegral.isNIL() || !qIntegral.isFree(symbols[Q], true)) {
      return F.NIL;
    }
    IASTAppendable branches = F.ListAlloc(pValues.argSize());
    for (int i = 1; i <= pValues.argSize(); i++) {
      IExpr pIntegral = ctx.integrate(pValues.get(i), x);
      if (pIntegral.isNIL() || !pIntegral.isFree(symbols[P], true)) {
        continue;
      }
      branches.append(engine.evaluate(F.Plus(pIntegral, qIntegral, c2)));
    }
    if (branches.argSize() == 0) {
      return F.NIL;
    }
    return branches.argSize() == 1 ? branches.arg1() : branches;
  }

  /** Whether the equation contains a derivative of the unknown other than in the first power. */
  private static boolean isNonlinearInDerivatives(IExpr f, IExpr[] symbols, EvalEngine engine) {
    IExpr dp = engine.evaluate(F.D(f, symbols[P]));
    IExpr dq = engine.evaluate(F.D(f, symbols[Q]));
    return !dp.isFree(symbols[P], true) || !dp.isFree(symbols[Q], true)
        || !dq.isFree(symbols[P], true) || !dq.isFree(symbols[Q], true);
  }

  /**
   * The general solution of a homogeneous linear second-order equation with constant coefficients.
   *
   * <p>
   * Substituting <code>u == f(lambda*x + y)</code> into the principal part turns it into
   * <code>a*lambda^2 + b*lambda + c == 0</code>, so each root contributes an arbitrary function of
   * <code>lambda*x + y</code>. A repeated root contributes <code>x</code> times the second one, as
   * a repeated root of a characteristic polynomial does for an ordinary equation. Lower order terms
   * are carried by an exponential factor, and only when the operator factors.
   */
  private static IExpr pdeSecondOrderConstant(IExpr lhs, IExpr uApplied, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr[] symbols = new IExpr[6];
    IExpr f = toAlgebraic(lhs, uApplied, x, y, symbols, engine);
    if (f.isNIL()) {
      return F.NIL;
    }
    IExpr[] coefficients = new IExpr[6];
    IExpr rest = f;
    for (int i = 0; i < 6; i++) {
      coefficients[i] = engine.evaluate(F.Coefficient(rest, symbols[i]));
      rest = engine.evaluate(F.ExpandAll(F.Subtract(rest, F.Times(coefficients[i], symbols[i]))));
    }
    // Constant coefficients, no forcing, and nothing left which is not accounted for.
    if (!rest.isZero()) {
      return F.NIL;
    }
    for (int i = 0; i < 6; i++) {
      if (!coefficients[i].isFree(x) || !coefficients[i].isFree(y)) {
        return F.NIL;
      }
      for (int j = 0; j < 6; j++) {
        if (!coefficients[i].isFree(symbols[j], true)) {
          return F.NIL;
        }
      }
    }
    IExpr a = coefficients[PP];
    IExpr b = coefficients[PQ];
    IExpr c = coefficients[QQ];
    IExpr d = coefficients[P];
    IExpr e = coefficients[Q];
    IExpr g = coefficients[U];

    if (a.isZero() && c.isZero()) {
      return pdeMixedSecondOrder(b, d, e, g, x, y, ctx);
    }
    if (a.isZero()) {
      // Swapping the variables turns the missing leading coefficient into the other one.
      return pdeSecondOrderRoots(c, b, a, e, d, g, y, x, ctx);
    }
    return pdeSecondOrderRoots(a, b, c, d, e, g, x, y, ctx);
  }

  /** The factored solution of an equation whose principal part is the mixed derivative alone. */
  private static IExpr pdeMixedSecondOrder(IExpr b, IExpr d, IExpr e, IExpr g, IExpr x, IExpr y,
      DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    if (b.isZero()) {
      return F.NIL;
    }
    // b*(D_x + e/b)(D_y + d/b) u == 0 holds exactly when g == d*e/b.
    if (!DSolveODE.isVanishing(engine.evaluate(F.Subtract(g, F.Divide(F.Times(d, e), b))), engine)) {
      return F.NIL;
    }
    IExpr c1 = ctx.nextConstant();
    IExpr c2 = ctx.nextConstant();
    IExpr first = F.Times(F.Exp(F.Times(F.Negate(F.Divide(e, b)), x)), F.unaryAST1(c1, y));
    IExpr second = F.Times(F.Exp(F.Times(F.Negate(F.Divide(d, b)), y)), F.unaryAST1(c2, x));
    return engine.evaluate(F.Plus(first, second));
  }

  /** The solution built from the roots of the principal part. */
  private static IExpr pdeSecondOrderRoots(IExpr a, IExpr b, IExpr c, IExpr d, IExpr e, IExpr g,
      IExpr v1, IExpr v2, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr lambda = F.Dummy("lambda");
    IExpr characteristic = F.Plus(F.Times(a, F.Sqr(lambda)), F.Times(b, lambda), c);
    IExpr solved = engine.evaluate(F.RootsDistinct(F.Equal(characteristic, F.C0), lambda));
    IAST equations = solved.isOr() ? (IAST) solved : F.Or(solved);
    IASTAppendable roots = F.ListAlloc(2);
    for (int i = 1; i <= equations.argSize(); i++) {
      IExpr equation = equations.get(i);
      if (!equation.isEqual() || !equation.first().equals(lambda)
          || !equation.second().isFree(S.Root, true)) {
        return F.NIL;
      }
      roots.append(equation.second());
    }
    IExpr c1 = ctx.nextConstant();
    IExpr c2 = ctx.nextConstant();
    if (roots.argSize() == 2) {
      IExpr l1 = roots.arg1();
      IExpr l2 = roots.arg2();
      IExpr m1 = engine.evaluate(F.Simplify(F.Divide(F.Negate(F.Plus(e, F.Times(l1, d))),
          F.Times(a, F.Subtract(l2, l1)))));
      IExpr m2 = engine.evaluate(F.Simplify(F.Subtract(F.Divide(d, a), m1)));
      if (!DSolveODE.isVanishing(
          engine.evaluate(F.Subtract(F.Times(m1, m2), F.Divide(g, a))), engine)) {
        return F.NIL;
      }
      return engine.evaluate(F.Plus(dampedTerm(c1, m1, l1, v1, v2), dampedTerm(c2, m2, l2, v1, v2)));
    }
    if (roots.argSize() == 1) {
      IExpr l = roots.arg1();
      if (!DSolveODE.isVanishing(engine.evaluate(F.Plus(e, F.Times(l, d))), engine)) {
        return F.NIL;
      }
      IExpr m = F.Dummy("m");
      IExpr inner = F.Plus(F.Sqr(m), F.Times(F.Negate(F.Divide(d, a)), m), F.Divide(g, a));
      IExpr innerSolved = engine.evaluate(F.RootsDistinct(F.Equal(inner, F.C0), m));
      IAST innerEquations = innerSolved.isOr() ? (IAST) innerSolved : F.Or(innerSolved);
      if (innerEquations.argSize() != 1 || !innerEquations.arg1().isEqual()) {
        return F.NIL;
      }
      IExpr mValue = innerEquations.arg1().second();
      if (!mValue.isFree(S.Root, true)) {
        return F.NIL;
      }
      IExpr argument = engine.evaluate(F.Plus(F.Times(l, v1), v2));
      IExpr factor = engine.evaluate(F.Exp(F.Times(F.Negate(mValue), v1)));
      return engine.evaluate(F.Times(factor,
          F.Plus(F.unaryAST1(c1, argument), F.Times(v1, F.unaryAST1(c2, argument)))));
    }
    return F.NIL;
  }

  /** One factor of the solution: the kernel of a single first-order operator. */
  private static IExpr dampedTerm(IExpr constant, IExpr m, IExpr lambda, IExpr v1, IExpr v2) {
    IExpr argument = F.Plus(F.Times(lambda, v1), v2);
    if (m.isZero()) {
      return F.unaryAST1(constant, argument);
    }
    return F.Times(F.Exp(F.Times(F.Negate(m), v1)), F.unaryAST1(constant, argument));
  }

  /**
   * Solves a first-order linear or quasi-linear equation by the method of characteristics.
   *
   * @return the solution as an expression in the independent variables, or {@link F#NIL}
   */
  private static IExpr pdeCharacteristics(IExpr lhs, IExpr uApplied, IExpr x, IExpr y,
      DSolveContext ctx) {
    return pdeCharacteristics(lhs, uApplied, x, y, ctx, false);
  }

  /**
   * @param exchanged the characteristic is asked for as a function of the other variable, and is
   *        only of use with a single branch
   */
  private static IExpr pdeCharacteristics(IExpr lhs, IExpr uApplied, IExpr x, IExpr y,
      DSolveContext ctx, boolean exchanged) {
    EvalEngine engine = ctx.engine;
    IExpr ux = engine.evaluate(F.D(uApplied, x));
    IExpr uy = engine.evaluate(F.D(uApplied, y));

    IExpr A = engine.evaluate(F.Coefficient(lhs, ux));
    IExpr B = engine.evaluate(F.Coefficient(lhs, uy));

    if (A.isZero() || B.isZero()) {
      return F.NIL;
    }

    // expanded: (2+Cos(y)^3)*u_y cancels 2*u_y + Cos(y)^3*u_y only so
    IExpr rest =
        engine.evaluate(F.Expand(F.Subtract(lhs, F.Plus(F.Times(A, ux), F.Times(B, uy)))));

    if (!A.isFree(ux) || !A.isFree(uy) || !B.isFree(ux) || !B.isFree(uy)) {
      return F.NIL;
    }
    if (!rest.isFree(e -> e.isAST() && isDerivativeOf((IAST) e, uApplied.head()), true)) {
      // not quasi-linear: the derivatives occur in another way as well, as in u_x^2 + u_y^2
      return F.NIL;
    }

    // Check if the characteristic equation dy/dx = B/A depends on u
    // If B/A perfectly cancels u (as in quasi-linear fractional equations), we can decouple it.
    IExpr ratioAB = engine.evaluate(F.Simplify(F.Divide(B, A)));
    if (!ratioAB.isFree(uApplied)) {
      return F.NIL;
    }

    IExpr yDummy = F.Dummy("y");
    IAST yFuncX = F.unaryAST1(yDummy, x);
    IExpr yPrimeX = F.D(yFuncX, x);

    // Formulate normalized characteristic equation: y'(x) - B/A = 0
    IExpr ratio_sub = engine.evaluate(F.subst(ratioAB, y, yFuncX));
    IExpr charEq = F.Equal(F.Subtract(yPrimeX, ratio_sub), F.C0);
    IExpr C_1 = F.C(engine.incConstantCounter());

    // set if the characteristic is the first of several branches: the answer written with it is
    // then checked at values of every sign
    boolean firstOfSeveralBranches = false;
    if (!exchanged) {
      // A characteristic whose first integral is a quadrature without a closed form has no
      // explicit form either, and the methods for ordinary equations may take long to find that.
      IExpr invariant = singleCombinationInvariant(ratioAB, x, y, true, engine);
      if (invariant.isNIL()) {
        invariant = separableInvariant(ratioAB, x, y, true, engine);
      }
      if (invariant.isPresent()) {
        IExpr along = alongInvariant(uApplied, x, y, A, B, rest, invariant, C_1, ctx);
        if (along.isPresent()) {
          return along;
        }
        // u can't be found along the first integral; the explicit characteristic may still do
      }
    }
    IExpr charSolList = DSolveODE.solveSingleODE(charEq, x, F.List(yFuncX), C_1, ctx);
    if (charSolList.isNIL()) {
      charSolList = DSolveODE.odeSolve(engine, charEq, x, yFuncX, C_1);
    }
    if (charSolList.isNIL() && !exchanged) {
      // y(x) with an integral which has no closed form, inert
      charSolList = DSolveODE.solveWithInertIntegrals(charEq, x, yFuncX, C_1, ctx);
    }
    if ((charSolList.isNIL() || charSolList.isAST(S.Solve)) && !exchanged) {
      // no explicit characteristic: a first integral g(x,y) of it, constant along every one
      IExpr invariant = characteristicInvariant(ratioAB, charEq, x, y, yFuncX, C_1, engine);
      if (invariant.isPresent()) {
        return alongInvariant(uApplied, x, y, A, B, rest, invariant, C_1, ctx);
      }
      return F.NIL;
    }

    if (charSolList.isPresent()) {
      if (charSolList.isList() && charSolList.argSize() > 1) {
        // The characteristic y(x) has several branches, as -Sqrt(2*x/3+C) and its negative for
        // y' == 1/(3*y), and what is written with one of them holds on a part of the plane only:
        // E^(-Sqrt(y^2)) is E^y for y < 0. The characteristic x(y) may have a single branch.
        if (exchanged) {
          return F.NIL;
        }
        final int counter = engine.getConstantCounter();
        engine.setConstantCounter(counter - 1);
        IExpr single = pdeCharacteristics(lhs, uApplied, y, x, ctx, true);
        if (single.isPresent()) {
          return single;
        }
        engine.setConstantCounter(counter);
        firstOfSeveralBranches = true;
      }
      IExpr yxExpr = branchValue(charSolList.isList() ? ((IAST) charSolList).arg1() : charSolList);
      // the inert integrals of the characteristic go into the integrand of the ones along it
      yxExpr = DSolveODE.shiftInertVariables(yxExpr, INERT_OFFSET);

      // Solve for the characteristic constant: C_1 = g(x,y)
      IExpr eqForC1 = F.Equal(y, yxExpr);
      IExpr c1Sol = engine.evaluate(F.SolveDistinct(eqForC1, F.List(C_1)));
      IAST c1Results = DSolveUtil.extractSolveResults(c1Sol);
      if (c1Results.argSize() > 0) {
        IExpr g_xy = c1Results.arg1();

        // Prepare dummy variables for the 1D characteristic ODE
        IExpr uDummy = F.Dummy("u");
        IAST uFuncX = F.unaryAST1(uDummy, x);
        IExpr uPrimeX = F.D(uFuncX, x);

        // Formulate the ODE for u: du/dx = -rest / A
        IExpr uRatio = engine.evaluate(F.Simplify(F.Divide(F.Negate(rest), A)));

        // Substitute u(x,y) -> u(x) BEFORE substituting y -> y(x).
        // This securely maps factors like `u` generated by Simplify into the 1D curve function.
        IExpr uRatio_u = F.subst(uRatio, uApplied, uFuncX);

        // Transform along the characteristic curve y -> y(x)
        IExpr uRatio_sub = engine.evaluate(F.subst(uRatio_u, y, yxExpr));

        IExpr uEq = F.Equal(F.Subtract(uPrimeX, uRatio_sub), F.C0);
        try {
          IExpr C_2 = F.C(engine.incConstantCounter());

          IExpr uSolList = solveAlong(uEq, x, uFuncX, C_2, ctx);

          if (uSolList.isPresent()) {
            // every branch of the solution along the characteristic is a solution: both roots of
            // u^2 == ...
            IAST uBranches = uSolList.isList() ? (IAST) uSolList : F.List(uSolList);
            IASTAppendable solutions = F.ListAlloc(uBranches.argSize());
            for (int i = 1; i <= uBranches.argSize(); i++) {
              IExpr u_sol_x = branchValue(uBranches.get(i));

              // Substitute the curve definitions back to form the generalized arbitrary function
              IExpr final_u = engine.evaluate(F.subst(u_sol_x, C_1, g_xy));

              IExpr arbFunc = F.unaryAST1(C_1, g_xy);
              final_u = engine.evaluate(F.subst(final_u, C_2, arbFunc));
              final_u = DSolveODE.compactInertVariables(final_u);
              if (firstOfSeveralBranches
                  && !holdsForEverySign(lhs, uApplied, x, y, final_u, engine)) {
                continue;
              }
              if (!solutions.contains(final_u)) {
                solutions.append(final_u);
              }
            }
            if (solutions.argSize() > 0) {
              return solutions.argSize() == 1 ? solutions.arg1() : solutions;
            }
          }
        } finally {
          engine.decConstantCounter();
        }
      }
    }

    return F.NIL;
  }

  /**
   * Whether <code>body</code> solves the equation for values of the variables of every sign: the
   * zero test of the residual, which samples real points of each sign combination and complex
   * ones. The check of an answer at positive points accepts one which holds on a half plane.
   */
  private static boolean holdsForEverySign(IExpr lhs, IExpr uApplied, IExpr x, IExpr y,
      IExpr body, EvalEngine engine) {
    IExpr residual = engine.evaluate(
        F.ReplaceAll(lhs, F.Rule(uApplied.head(), F.Function(F.List(x, y), body))));
    return residual.isZero() || (residual.isFree(uApplied.head(), true)
        && engine.evalQuiet(F.PossibleZeroQ(residual)).isTrue());
  }

  /**
   * How far the inert variables of an expression are renumbered before it goes into the integrand
   * of another inert integral; {@link DSolveODE#compactInertVariables} numbers them from 1 again
   * once the answer is complete.
   */
  private static final int INERT_OFFSET = 16;

  /**
   * The solution of the ordinary equation along a characteristic, with integrals which have no
   * closed form left inert if nothing answers it without them.
   */
  private static IExpr solveAlong(IExpr equation, IExpr t, IAST uOfT, IExpr constant,
      DSolveContext ctx) {
    IExpr solution = DSolveODE.solveSingleODE(equation, t, F.List(uOfT), constant, ctx);
    if (solution.isNIL()) {
      solution = DSolveODE.odeSolve(ctx.engine, equation, t, uOfT, constant);
    }
    if (solution.isNIL()) {
      solution = DSolveODE.solveWithInertIntegrals(equation, t, uOfT, constant, ctx);
    }
    return solution;
  }

  /**
   * A first integral <code>g(x,y)</code> of the characteristic equation <code>y' == ratio</code>,
   * for a characteristic which is not found explicitly: an exact or separable one by
   * {@link DSolveODE#implicitSolution}, which shows its first integral is one, or a quadrature of
   * {@link #singleCombinationInvariant} or {@link #separableInvariant}.
   *
   * @return {@link F#NIL} if no first integral is found
   */
  private static IExpr characteristicInvariant(IExpr ratio, IExpr charEq, IExpr x, IExpr y,
      IAST yFuncX, IExpr C_1, EvalEngine engine) {
    IExpr relation = DSolveODE.implicitSolution(charEq, x, yFuncX, C_1, F.CEmptyList, engine);
    if (relation.isEqual() && relation.second().equals(C_1)) {
      IExpr g = engine.evaluate(F.subst(relation.first(), yFuncX, y));
      if (g.isFree(C_1) && g.isFree(yFuncX.head(), true)) {
        return g;
      }
    }
    IExpr g = singleCombinationInvariant(ratio, x, y, false, engine);
    if (g.isPresent()) {
      return g;
    }
    return separableInvariant(ratio, x, y, false, engine);
  }

  /**
   * The integral of <code>integrand</code> in <code>k</code> up to <code>upper</code>: its closed
   * form, or inert with the variable <code>K(index)</code>.
   *
   * @param inert set when the integral is inert
   */
  private static IExpr closedOrInert(IExpr integrand, IExpr k, IExpr upper, int index,
      boolean[] inert, EvalEngine engine) {
    IExpr closed = DSolveContext.integrate(integrand, k, engine);
    if (DSolveContext.isUsable(closed)) {
      return engine.evaluate(F.subst(closed, k, upper));
    }
    inert[0] = true;
    return DSolveODE.inertIntegral(integrand, k, upper, index);
  }

  /**
   * The first integral of <code>y' == h(q*x + y)</code> for a constant <code>q</code>: along a
   * characteristic <code>s == q*x + y</code> has <code>s' == q + h(s)</code>, so
   * <code>Integrate(1/(q + h(K)), {K, 1, s}) - x</code> is constant. The slope is of this kind when
   * the quotient of its two partial derivatives is a constant; <code>q == 0</code> is an
   * autonomous characteristic equation.
   *
   * @param inertOnly whether only a first integral with an inert integral is wanted
   */
  @AllowNIL
  private static IExpr singleCombinationInvariant(IExpr ratio, IExpr x, IExpr y,
      boolean inertOnly, EvalEngine engine) {
    IExpr slopeY = engine.evaluate(F.D(ratio, y));
    if (slopeY.isZero()) {
      return F.NIL;
    }
    IExpr q = engine.evaluate(F.Together(F.Divide(F.D(ratio, x), slopeY)));
    if (!q.isFree(x) || !q.isFree(y)) {
      return F.NIL;
    }
    IExpr s = engine.evaluate(F.Plus(F.Times(q, x), y));
    IExpr k = F.Dummy("k");
    // f(a*x + b*(k - a*x/b)) is f(b*k): the arguments are expanded
    IExpr h = engine
        .evaluate(F.Together(F.ExpandAll(F.subst(ratio, y, F.Subtract(k, F.Times(q, x))))));
    if (!h.isFree(x)) {
      return F.NIL;
    }
    IExpr speed = engine.evaluate(F.Together(F.Plus(q, h)));
    if (speed.isZero()) {
      return F.NIL;
    }
    boolean[] inert = new boolean[1];
    IExpr integral = closedOrInert(F.Power(speed, F.CN1), k, s, 2, inert, engine);
    if (inertOnly && !inert[0]) {
      return F.NIL;
    }
    return engine.evaluate(F.Subtract(integral, x));
  }

  /**
   * The first integral <code>Integrate(1/Y(K), {K, 1, y}) - Integrate(X(K), {K, 1, x})</code> of
   * the separable <code>y' == X(x)*Y(y)</code>.
   *
   * @param inertOnly whether only a first integral with an inert integral is wanted
   */
  @AllowNIL
  private static IExpr separableInvariant(IExpr ratio, IExpr x, IExpr y, boolean inertOnly,
      EvalEngine engine) {
    IExpr slope = engine.evaluate(F.Factor(F.Together(ratio)));
    IASTAppendable xPart = F.TimesAlloc(4);
    IASTAppendable yPart = F.TimesAlloc(4);
    IAST factors = slope.isTimes() ? (IAST) slope : F.Times(slope);
    for (IExpr factor : factors) {
      boolean hasX = !factor.isFree(x);
      boolean hasY = !factor.isFree(y);
      if (hasX && hasY) {
        return F.NIL;
      }
      (hasY ? yPart : xPart).append(factor);
    }
    IExpr xFactor = engine.evaluate(xPart.oneIdentity1());
    IExpr yFactor = engine.evaluate(yPart.oneIdentity1());
    if (yFactor.isFree(y) || xFactor.isFree(x)) {
      return F.NIL;
    }
    IExpr k = F.Dummy("k");
    boolean[] inert = new boolean[1];
    IExpr yIntegral = closedOrInert(engine.evaluate(F.Power(F.subst(yFactor, y, k), F.CN1)), k,
        y, 2, inert, engine);
    IExpr xIntegral = closedOrInert(F.subst(xFactor, x, k), k, x, 3, inert, engine);
    if (inertOnly && !inert[0]) {
      return F.NIL;
    }
    return engine.evaluate(F.Subtract(yIntegral, xIntegral));
  }

  /**
   * The solution of the equation <code>A*u_x + B*u_y + rest == 0</code> on the characteristics
   * <code>g(x,y) == C(1)</code> which are known as a first integral only. Without
   * <code>rest</code> it is <code>C(1)(g)</code>. Otherwise <code>u</code> is solved along a
   * characteristic as a function of <code>x</code>, if <code>-rest/A</code> is free of
   * <code>y</code>, or of <code>y</code>, if <code>-rest/B</code> is free of <code>x</code>: the
   * point of the characteristic is not needed then.
   */
  @AllowNIL
  private static IExpr alongInvariant(IExpr uApplied, IExpr x, IExpr y, IExpr A,
      IExpr B, IExpr rest, IExpr invariant, IExpr C_1, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    IExpr g = DSolveODE.shiftInertVariables(invariant, INERT_OFFSET);
    if (rest.isZero()) {
      return DSolveODE.compactInertVariables(F.unaryAST1(C_1, g));
    }
    for (int pass = 0; pass < 2; pass++) {
      IExpr t = pass == 0 ? x : y;
      IExpr other = pass == 0 ? y : x;
      IExpr rate = engine.evaluate(F.Simplify(F.Divide(F.Negate(rest), pass == 0 ? A : B)));
      IAST uOfT = F.unaryAST1(F.Dummy("u"), t);
      IExpr rateOfT = F.subst(rate, uApplied, uOfT);
      if (!rateOfT.isFree(other) || !rateOfT.isFree(uApplied.head(), true)) {
        continue;
      }
      IExpr uEq = F.Equal(F.Subtract(F.D(uOfT, t), rateOfT), F.C0);
      IExpr C_2 = F.C(engine.incConstantCounter());
      try {
        IExpr solution = solveAlong(uEq, t, uOfT, C_2, ctx);
        if (solution.isNIL()) {
          continue;
        }
        IAST branches = solution.isList() ? (IAST) solution : F.List(solution);
        IASTAppendable solutions = F.ListAlloc(branches.argSize());
        for (int i = 1; i <= branches.argSize(); i++) {
          IExpr value = branchValue(branches.get(i));
          if (!value.isFree(uOfT.head(), true) || !value.isFree(S.Solve, true)) {
            continue;
          }
          IExpr body = engine.evaluate(F.subst(value, C_2, F.unaryAST1(C_1, g)));
          body = DSolveODE.compactInertVariables(body);
          if (!solutions.contains(body)) {
            solutions.append(body);
          }
        }
        if (solutions.argSize() > 0) {
          return solutions.argSize() == 1 ? solutions.arg1() : solutions;
        }
      } finally {
        engine.decConstantCounter();
      }
    }
    return F.NIL;
  }

  /** The value of one branch of a solution: of a rule, of a list with one rule, or the branch. */
  private static IExpr branchValue(IExpr branch) {
    if (branch.isList1() && branch.first().isRule()) {
      return branch.first().second();
    }
    return branch.isRule() ? branch.second() : branch;
  }

  /**
   * Solves a system of decoupled first-order Partial Differential Equations by solving each
   * equation independently using the Method of Characteristics. Each equation must involve exactly
   * one unknown function from the target list.
   *
   * @param equations the list of PDE equations
   * @param funcList the list of unknown functions (e.g., {@code {u(x,y), v(x,y)}} or
   *        {@code {u, v}})
   * @param xVars the list of independent variables (e.g., {@code {x, y}})
   * @param engine the evaluation engine
   * @return the combined solution list, or {@code F.NIL} if the system cannot be solved
   */
  static IExpr solveSystemPDE(IAST equations, IAST funcList, IAST xVars, DSolveContext ctx) {
    EvalEngine engine = ctx.engine;
    int numEqs = equations.argSize();
    int numFuncs = funcList.argSize();
    if (numEqs != numFuncs || numEqs == 0) {
      return F.NIL;
    }

    // Collect function heads for identifying which equation involves which function
    IExpr[] funcHeads = new IExpr[numFuncs];
    for (int i = 0; i < numFuncs; i++) {
      IExpr f = funcList.get(i + 1);
      funcHeads[i] = f.isAST() ? f.head() : f;
    }

    // Strategy: Decoupled system — each equation involves exactly one unknown function.
    // For each function, find the unique equation that involves only that function.
    IAST[] funcSolutions = new IAST[numFuncs];
    boolean[] eqUsed = new boolean[numEqs];

    int savedCounter = engine.getConstantCounter();
    try {
      for (int fi = 0; fi < numFuncs; fi++) {
        int matchedEq = -1;

        for (int ei = 0; ei < numEqs; ei++) {
          if (eqUsed[ei]) {
            continue;
          }
          IExpr eq = equations.get(ei + 1);

          // Check that this equation involves funcHeads[fi]
          if (eq.isFree(funcHeads[fi])) {
            continue;
          }

          // Check that this equation does NOT involve any other unknown function
          boolean involvesOther = false;
          for (int fj = 0; fj < numFuncs; fj++) {
            if (fj != fi && !eq.isFree(funcHeads[fj])) {
              involvesOther = true;
              break;
            }
          }

          if (!involvesOther) {
            matchedEq = ei;
            break;
          }
        }

        if (matchedEq == -1) {
          return F.NIL; // No decoupled equation found for this function
        }

        eqUsed[matchedEq] = true;
        IExpr equation = equations.get(matchedEq + 1);
        IExpr func = funcList.get(fi + 1);

        IExpr pdeResult = solvePDE(equation, func, xVars, ctx);
        if (!pdeResult.isPresent()) {
          return F.NIL;
        }

        // the rule of every branch {{func -> solution1}, {func -> solution2}, ...}
        if (!pdeResult.isList() || pdeResult.argSize() == 0) {
          return F.NIL;
        }
        IASTAppendable branchRules = F.ListAlloc(pdeResult.argSize());
        for (IExpr branch : (IAST) pdeResult) {
          if (!branch.isList() || branch.argSize() == 0) {
            return F.NIL;
          }
          branchRules.append(branch.first());
        }
        funcSolutions[fi] = branchRules;

        // Advance the counter permanently so the next PDE uses a different C(n)
        // engine.incConstantCounter();
      }

      // Build combined result {{u(x,y) -> ..., v(x,y) -> ...}, ...}: every combination of the
      // branches of the functions is a solution of the system
      IASTAppendable combined = F.ListAlloc();
      combined.append(F.CEmptyList);
      for (int fi = 0; fi < numFuncs; fi++) {
        IASTAppendable next = F.ListAlloc(combined.argSize() * funcSolutions[fi].argSize());
        for (IExpr partial : combined) {
          for (IExpr rule : (IAST) funcSolutions[fi]) {
            next.append(((IAST) partial).appendClone(rule));
          }
        }
        combined = next;
      }
      return combined;
    } finally {
      engine.setConstantCounter(savedCounter);
    }
  }
}
