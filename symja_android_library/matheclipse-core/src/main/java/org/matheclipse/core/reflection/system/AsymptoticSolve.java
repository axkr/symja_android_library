package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hipparchus.util.ArithmeticUtils;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * AsymptoticSolve(eqn, y -&gt; b, x -&gt; a)
 * </pre>
 *
 * <blockquote>
 * <p>
 * Computes asymptotic approximations of solutions <code>y(x)</code> of the equation
 * <code>eqn</code> passing through <code>{a, b}</code>.
 * </p>
 * </blockquote>
 */
public class AsymptoticSolve extends AbstractFunctionOptionEvaluator {

  /**
   * The time limit in milliseconds for the solutions of a polynomial equation which diverge at the
   * expansion point or start in a multiple root.
   */
  private static final long PUISEUX_SERIES_MILLIS = 10000L;

  /** The largest multiplicity of a root of an equation which isn't a polynomial one. */
  private static final int MAX_MULTIPLICITY = 6;

  public AsymptoticSolve() {}

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    return OptionArgs.underAssumptions(aboutParameters(options[0], ast, engine), engine,
        () -> overReals(compute(ast, argSize, options, engine), ast, argSize, options[1],
            engine));
  }

  /**
   * The solutions with real values near the expansion point for the domain <code>Reals</code>. A
   * finite point is approached from above, unless the option <code>Direction</code> says
   * otherwise. A solution with parameters is kept.
   */
  private static @AllowNIL IExpr overReals(IExpr solutions, IAST ast, int argSize,
      IExpr direction, EvalEngine engine) {
    if (argSize < 4 || ast.arg4() != S.Reals || !solutions.isListOfLists()) {
      return solutions;
    }
    final IExpr spec = ast.arg3();
    if (!spec.isRule() && !(spec.isList() && spec.argSize() >= 2 && spec.first().isSymbol())) {
      return solutions;
    }
    final IExpr x = spec.first();
    final IExpr x0 = spec.second();
    final boolean fromBelow =
        direction.isOne() || direction.isString() && direction.toString().equals("FromBelow");
    final IExpr point = x0.isInfinity() ? F.ZZ(1000)
        : x0.isNegativeInfinity() ? F.ZZ(-1000)
            : F.Plus(x0, F.QQ(fromBelow ? -1 : 1, 1000));
    return ((IAST) solutions).select(solution -> ((IAST) solution).forAll(
        rule -> !rule.isRule() || isRealOrOpen(F.subst(rule.second(), x, point), engine)));
  }

  private static boolean isRealOrOpen(IExpr expr, EvalEngine engine) {
    final IExpr value = engine.evalQuiet(F.N(expr));
    if (!value.isNumber() || value.isReal()) {
      return true;
    }
    final Complex z = value.evalfc();
    return Math.abs(z.getImaginary()) <= 1.0e-10 * z.norm();
  }

  /**
   * The assumptions without the ones about the variables of the equation, with the message
   * <code>avars</code> if there are such assumptions.
   */
  private static IExpr aboutParameters(IExpr assumptions, IAST ast, EvalEngine engine) {
    if (!assumptions.isAST() || ast.argSize() < 3) {
      return assumptions;
    }
    final Set<IExpr> variables = new LinkedHashSet<IExpr>();
    final IExpr spec = ast.arg3();
    if (spec.isRule() || (spec.isList() && spec.first().isSymbol())) {
      variables.add(spec.first());
    } else if (spec.isList()) {
      for (IExpr x : spec.first().isList() ? (IAST) spec.first() : (IAST) spec) {
        variables.add(x.isRule() ? x.first() : x);
      }
    }
    for (IExpr y : ast.arg2().makeList()) {
      variables.add(y.isRule() ? y.first() : y);
    }
    final IAST parts = OptionArgs.conjunction(assumptions, S.True).makeAST(S.And);
    final IAST kept = parts.removeIf(part -> !part.isFree(variables::contains, true));
    if (kept.argSize() == parts.argSize()) {
      return assumptions;
    }
    // Warning: assumptions that involve the variables `1` are ignored.
    Errors.printMessage(S.AsymptoticSolve, "avars",
        F.list(F.ListAlloc(variables)), engine);
    return kept.oneIdentity(S.True);
  }

  private @AllowNIL IExpr compute(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {

    // Parse equations
    IAST eqns = ast.arg1().makeList();

    // Parse target variables and optional base points (y -> b)
    IAST yList = basePointRules(ast.arg2().makeList(), eqns);
    IASTAppendable yVars = F.ListAlloc(yList.argSize());
    IASTAppendable yBases = F.ListAlloc(yList.argSize());

    for (int i = 1; i <= yList.argSize(); i++) {
      IExpr yItem = yList.get(i);
      if (yItem.isRule()) {
        yVars.append(yItem.first());
        yBases.append(yItem); // Store Rule(y, b)
      } else {
        yVars.append(yItem);
      }
    }

    // Parse domain specification (e.g. Reals)
    IExpr domain = S.Complexes;
    if (argSize >= 4 && ast.arg4().isSymbol()) {
      domain = ast.arg4();
    }

    // Parse expansion points and series order
    IASTAppendable xSpecs = F.ListAlloc();
    // the order for x->x0
    int order = 1;
    if (options != null && options.length > 5 && options[5].isInteger()) {
      order = options[5].toIntDefault();
    }

    IExpr arg3 = ast.arg3();
    if (!arg3.isRule() && (!arg3.isList() || (arg3.argSize() == 2 && arg3.first().isSymbol()))) {
      // The third argument to `1` should be a list of three elements or a rule.
      return Errors.printMessage(S.AsymptoticSolve, "arg3", F.list(S.AsymptoticSolve), engine);
    }
    if (arg3.isRule()) {
      xSpecs.append(F.List(arg3.first(), arg3.second(), F.ZZ(order)));
    } else if (arg3.isList()) {
      IAST list = (IAST) arg3;
      if (list.argSize() >= 2 && list.arg1().isList() && list.arg2().isList()) {
        // Format: {{x1, x2}, {a1, a2}, n}
        IAST xList = (IAST) list.arg1();
        IAST aList = (IAST) list.arg2();
        if (list.argSize() >= 3 && list.arg3().isInteger()) {
          order = list.arg3().toIntDefault();
        }
        for (int i = 1; i <= xList.argSize() && i <= aList.argSize(); i++) {
          xSpecs.append(F.List(xList.get(i), aList.get(i), F.ZZ(order)));
        }
      } else if (list.argSize() >= 2 && list.arg1().isSymbol()) {
        // Format: {x, a, n}
        if (list.argSize() >= 3 && list.arg3().isInteger()) {
          order = list.arg3().toIntDefault();
        }
        xSpecs.append(F.List(list.arg1(), list.arg2(), F.ZZ(order)));
      } else {
        // Format: {x1 -> a1, x2 -> a2}
        for (int i = 1; i <= list.argSize(); i++) {
          IExpr item = list.get(i);
          if (item.isRule()) {
            xSpecs.append(F.List(item.first(), item.second(), F.ZZ(order)));
          }
        }
      }
    }

    if (yVars.argSize() == 0 || xSpecs.argSize() == 0) {
      return F.NIL;
    }

    final IExpr direct = directSeries(ast, eqns, yVars, yBases, xSpecs, order, domain, engine);
    if (direct.isPresent()) {
      return direct;
    }

    // ==============================================================================
    // STRATEGY 1: EXACT SOLUTION -> SERIES EXPANSION
    // ==============================================================================
    final IExpr polynomialEquation = polynomialEquation(eqns, yVars, xSpecs, engine);
    final boolean polynomial = polynomialEquation.isPresent();
    // the exact solutions are nested radicals or Root objects without simple limits
    final boolean seriesOnly = polynomial && domain != S.Reals && engine
        .evaluate(F.Exponent(polynomialEquation.first(), yVars.arg1())).toIntDefault() > 2;
    IAST solveCall = domain == S.Reals ? F.SolveDistinct(eqns, yVars, domain)
        : F.SolveDistinct(eqns, yVars);
    IExpr solveRes = seriesOnly ? F.NIL : engine.evaluate(solveCall);

    // a branch whose limit can't be compared with the base point, like 2*Pi*C(1) or Sqrt(a^2), or
    // which has no series
    boolean undecidedBase = seriesOnly;
    // a branch with a series in nested radicals like Sqrt(x^3)/x^(3/2)
    boolean nestedRadicals = false;
    // a branch which diverges and has no series, like Sin(1/x)
    boolean withoutSeries = false;
    // a branch with a condition for real values which isn't decided at the expansion point
    boolean undefinedBranch = false;
    IAST exactSols = F.CEmptyList;
    if (solveRes.isList() && !solveRes.isAST(S.Solve)) {
      IASTAppendable finalSols = F.ListAlloc();
      // the branches which diverge follow the finite ones
      IASTAppendable divergentSols = F.ListAlloc();

      for (int b = 1; b <= ((IAST) solveRes).argSize(); b++) {
        IExpr branch = ((IAST) solveRes).get(b);

        if (branch.isList()) {
          IASTAppendable newBranch = F.ListAlloc();
          boolean validBranch = true;
          boolean divergentBranch = false;

          for (int r = 1; r <= ((IAST) branch).argSize(); r++) {
            IExpr rule = ((IAST) branch).get(r);

            if (rule.isRule()) {
              IExpr yVar = rule.first();
              IExpr ySol = rule.second();

              // Verify against expected base value (b) if it was supplied
              IExpr expectedB = F.NIL;
              for (int ybi = 1; ybi <= yBases.argSize(); ybi++) {
                if (((IAST) yBases.get(ybi)).first().equals(yVar)) {
                  expectedB = ((IAST) yBases.get(ybi)).second();
                  break;
                }
              }

              if (expectedB.isPresent() && !expectedB.isDirectedInfinity()) {
                // the branch of a periodic solution which goes through the base point
                ySol = periodicBranch(ySol, expectedB, xSpecs, engine);
              }

              // a branch with a pole or a branch point at a finite expansion point, like -1/x
              boolean diverges = expectedB.isPresent() && expectedB.isDirectedInfinity();

              // Compute the exact limit of the branch at the expansion points
              IExpr limitB = limitAt(ySol, xSpecs, F.NIL, engine);

              if (expectedB.isPresent()) {
                IExpr.COMPARE_TERNARY reachesBase = expectedB.isDirectedInfinity()
                    ? tendsToInfinity(ySol, limitB, expectedB, xSpecs, engine)
                    : isBasePoint(limitB, expectedB, engine);
                if (reachesBase != IExpr.COMPARE_TERNARY.TRUE) {
                  undecidedBase |= reachesBase == IExpr.COMPARE_TERNARY.UNDECIDABLE;
                  validBranch = false;
                  break;
                }
              } else {
                if (limitB.isDirectedInfinity() || limitB.isIndeterminate()) {
                  if (xSpecs.exists(spec -> spec.second().isDirectedInfinity())) {
                    // discard the branches which diverge at infinity
                    validBranch = false;
                    break;
                  }
                  diverges = true;
                }
                if (limitB.isNumericFunction() && !limitB.isFree(S.Root)
                    && !isFiniteNumber(limitB, engine)) {
                  // a root of a polynomial whose degree drops at the expansion point
                  undecidedBase = true;
                  validBranch = false;
                  break;
                }
              }

              // ----------------------------------------------------------------
              // Guard for expansion at Infinity / -Infinity:
              //
              // Sub-check 1 (FunctionSingularities):
              // Substitute t = 1/x into ySol and call FunctionSingularities(ySolT, t, Reals).
              // If the returned singularity condition evaluates to True at t=0 (i.e. x→∞),
              // the exact solution has a pole at infinity → reject.
              // Example: (x²+1)/(x-1) → under t=1/x becomes (1/t²+1)/(1/t-1) which has
              // a pole at t=0 → rejected (complementing the existing limit check).
              //
              // Sub-check 2 (Rationality):
              // Reject non-rational (transcendental) exact solutions at infinity.
              // Although Exp(1/x) has a finite limit of 1 at infinity, it is transcendental
              // in x and its infinite series is not a proper asymptotic polynomial expansion.
              // Example: Exp(1/x) → Together→Exp(1/x), PolynomialQ(Exp(1/x), x) = False → rejected.
              // ----------------------------------------------------------------
              for (int xi = 1; xi <= xSpecs.argSize() && validBranch; xi++) {
                IAST spec = (IAST) xSpecs.get(xi);
                IExpr xVarI = spec.arg1();
                IExpr x0I = spec.arg2();

                if (x0I.isInfinity() || x0I.isNegativeInfinity()) {
                  // Sub-check 1: FunctionSingularities via t = 1/x substitution
                  IExpr tVar = F.Dummy("t");
                  IExpr ySolT = engine.evaluate(F.subst(ySol, xVarI, F.Power(tVar, F.CN1)));
                  IExpr singCond =
                      engine.evaluate(F.ternaryAST3(S.FunctionSingularities, ySolT, tVar, S.Reals));
                  if (!singCond.isFalse()) {
                    IExpr singAtZero = engine.evaluate(F.subst(singCond, tVar, F.C0));
                    if (engine.evaluate(F.Simplify(singAtZero)).isTrue()) {
                      validBranch = false;
                      break;
                    }
                  }

                  // Sub-check 2: Reject non-rational (transcendental) exact solutions
                  if (validBranch) {
                    IExpr together = engine.evaluate(F.Together(ySol));
                    boolean isRational = engine
                        .evaluate(F.PolynomialQ(F.Numerator(together), xVarI)).isTrue()
                        && engine.evaluate(F.PolynomialQ(F.Denominator(together), xVarI)).isTrue();
                    if (!isRational) {
                      validBranch = false;
                    }
                  }
                }
              }

              if (!validBranch) {
                break;
              }

              // Compute Series sequentially over independent variables
              IExpr seriesSol = ySol;
              for (int xi = 1; xi <= xSpecs.argSize(); xi++) {
                IAST spec = (IAST) xSpecs.get(xi);
                seriesSol = engine.evaluate(F.Series(seriesSol, spec));
                // Abort if the series failed to evaluate
                if (seriesSol.isAST(S.Series)) {
                  undecidedBase |= !diverges;
                  withoutSeries |= diverges;
                  validBranch = false;
                  break;
                }
                seriesSol = engine.evaluate(seriesSol.normal(false));
              }

              if (seriesSol.equals(S.Undefined)) {
                undefinedBranch = true;
                validBranch = false;
              }
              if (!validBranch)
                break;

              if (!isExpanded(seriesSol, xSpecs)) {
                if (expectedB.isPresent() || (diverges && !polynomial)) {
                  undecidedBase |= !diverges;
                  withoutSeries |= diverges;
                  validBranch = false;
                  break;
                }
                // strategy 2 gives a simpler series
                nestedRadicals |= polynomial;
              }
              // the terms of the series, each of them simplified
              seriesSol = engine.evaluate(seriesSol.isPlus()
                  ? ((IAST) seriesSol).map(term -> F.Simplify(term))
                  : F.Simplify(seriesSol));
              if (diverges && xSpecs.argSize() == 1
                  && !xSpecs.first().second().isDirectedInfinity()) {
                seriesSol = relativeOrder(seriesSol, (IAST) xSpecs.first(), order, engine);
              }
              divergentBranch |= diverges;
              newBranch.append(F.Rule(yVar, seriesSol));
            }
          }

          if (validBranch && newBranch.argSize() > 0) {
            (divergentBranch ? divergentSols : finalSols).append(newBranch);
          }
        }
      }

      if (undefinedBranch && domain == S.Reals) {
        // a real solution may be written with complex radicals under a condition, as for a cubic
        // equation with three real roots: the caller selects the real ones of all solutions
        return xSpecs.argSize() == 1
            ? compute(ast.setAtCopy(4, S.Complexes), argSize, options, engine)
            : F.NIL;
      }
      finalSols.appendArgs(divergentSols);
      if (withoutSeries && !polynomial) {
        // the other branches aren't all of the solutions
        return F.NIL;
      }
      undecidedBase |= withoutSeries;

      // Explicitly return the finalSols (even if empty {}) since we comprehensively
      // mapped the exact solutions and filtered out invalid/divergent branches.
      // If a branch is open, strategy 2 starts from the given base point, unless another branch
      // goes through it, or from all base points.
      if ((!undecidedBase && !nestedRadicals)
          || (yBases.argSize() > 0 && finalSols.argSize() > 0 && !withoutSeries)) {
        return finalSols;
      }
      exactSols = finalSols;
    }

    // ==============================================================================
    // STRATEGY 2: ALGEBRAIC FALLBACK (Method of Undetermined Coefficients)
    // Invoked if Exact Solve fails (e.g. higher order quintic algebraic curves) or if the limits of
    // the exact solutions can't be compared with the base point.
    // Supported natively for the primary univariate case (1 unknown, 1 curve).
    // ==============================================================================
    if (eqns.argSize() == 1 && yVars.argSize() == 1 && xSpecs.argSize() == 1) {
      IExpr eq = polynomial ? polynomialEquation : eqns.arg1();
      IExpr yVar = yVars.arg1();
      IAST xSpec = (IAST) xSpecs.arg1();
      IExpr xVar = xSpec.arg1();
      IExpr x0 = xSpec.arg2();

      IASTAppendable possibleBases = F.ListAlloc();
      IExpr givenBase = F.NIL;
      for (int i = 1; i <= yBases.argSize(); i++) {
        if (((IAST) yBases.get(i)).first().equals(yVar)) {
          givenBase = ((IAST) yBases.get(i)).second();
          break;
        }
      }

      if (givenBase.isPresent()) {
        if (givenBase.isDirectedInfinity()) {
          if (!polynomial) {
            return F.NIL;
          }
          IAST divergent = divergentSeriesOrNil(eq, yVar, xVar, x0, order, engine);
          // the direction of the diverging solutions isn't determined
          return divergent.isEmptyList() || givenBase.isComplexInfinity() ? divergent : F.NIL;
        }
        possibleBases.append(givenBase);
      } else {
        // Formulate y bases by evaluating the target curve at local limit point x0
        IExpr eqAtX0;
        if (x0.isInfinity() || x0.isNegativeInfinity()) {
          eqAtX0 = engine.evaluate(F.Limit(eq, F.Rule(xVar, x0)));
        } else {
          eqAtX0 = engine.evaluate(F.subst(eq, xVar, x0));
        }

        IExpr rootSols = engine.evaluate(F.SolveDistinct(eqAtX0, F.List(yVar)));
        if (rootSols.isList() && !rootSols.isAST(S.Solve)) {
          for (int i = 1; i <= ((IAST) rootSols).argSize(); i++) {
            IExpr branch = ((IAST) rootSols).get(i);
            if (branch.isList() && ((IAST) branch).argSize() > 0) {
              IExpr rule = ((IAST) branch).arg1();
              if (rule.isRule()) {
                possibleBases.append(rule.second());
              }
            }
          }
        } else {
          return F.NIL; // Root formulation failed mathematically
        }
      }

      IASTAppendable finalAlgebraicSols = F.ListAlloc();

      for (int b = 1; b <= possibleBases.argSize(); b++) {
        IExpr baseB = possibleBases.get(b);

        IAST seriesList = powerSeries(eq, yVar, baseB, xVar, x0, order, engine);
        if (givenBase.isNIL() && seriesList.isEmptyList() && !x0.isDirectedInfinity()) {
          // the solutions through this point of the curve are missing
          return undecidedBase || exactSols.isEmptyList() ? F.NIL : exactSols;
        }
        for (IExpr series : seriesList) {
          finalAlgebraicSols.append(F.List(F.Rule(yVar, series)));
        }
      }
      if (givenBase.isNIL() && !x0.isDirectedInfinity()) {
        IAST divergent = divergentSeriesOrNil(eq, yVar, xVar, x0, order, engine);
        if (divergent.isNIL()) {
          return undecidedBase ? F.NIL : exactSols;
        }
        finalAlgebraicSols.appendArgs(divergent);
      }

      if (undecidedBase && givenBase.isPresent() && finalAlgebraicSols.argSize() == 0) {
        // no power series, but {x0, b} may be a point of the curve all the same
        IExpr eqAtBase = engine.evaluate(F.subst(F.subst(eq, yVar, givenBase), xVar, x0));
        IExpr difference =
            eqAtBase.isEqual() ? F.Subtract(eqAtBase.first(), eqAtBase.second()) : eqAtBase;
        if (eqAtBase.isTrue() || engine.evalTrue(F.PossibleZeroQ(difference))) {
          return F.NIL;
        }
      }
      return finalAlgebraicSols.argSize() < exactSols.argSize() ? exactSols : finalAlgebraicSols;
    }

    return exactSols.argSize() > 0 ? exactSols : F.NIL;
  }

  /**
   * The solutions which don't need the exact ones: a polynomial equation at infinity in
   * <code>t == 1/x</code>, and the solution through a simple root which is given as base point.
   */
  private @AllowNIL IExpr directSeries(IAST ast, IAST eqns, IAST yVars, IAST yBases, IAST xSpecs,
      int order, IExpr domain, EvalEngine engine) {
    if (eqns.argSize() != 1 || yVars.argSize() != 1 || xSpecs.argSize() != 1) {
      return F.NIL;
    }
    final IExpr yVar = yVars.arg1();
    final IExpr xVar = xSpecs.first().first();
    final IExpr x0 = xSpecs.first().second();
    if (x0.isInfinity() || x0.isNegativeInfinity()) {
      final ISymbol t = F.Dummy("t");
      final IExpr equation = polynomialEquation(
          F.List(F.subst(eqns.arg1(), xVar, F.Power(t, F.CN1))), yVars, F.List(F.List(t, F.C0)),
          engine);
      if (equation.isNIL()
          || engine.evaluate(F.Exponent(equation.first(), yVar)).toIntDefault() < 2) {
        return F.NIL;
      }
      final IASTAppendable finite = F.ast(S.AsymptoticSolve);
      finite.append(equation);
      finite.append(ast.arg2());
      finite.append(F.List(t, F.C0, F.ZZ(order)));
      if (domain != S.Complexes) {
        finite.append(domain);
      }
      if (x0.isNegativeInfinity()) {
        // 1/x is negative
        finite.append(F.Rule(S.Direction, F.stringx("FromBelow")));
      }
      final IExpr series = engine.evaluate(finite);
      return series.isList() ? engine.evaluate(F.subst(series, t, F.Power(xVar, F.CN1))) : F.NIL;
    }
    if (yBases.argSize() == 1 && !yBases.first().second().isNumericFunction(true)
        && !yBases.first().second().isDirectedInfinity()) {
      // the limits of the exact solutions contain roots of the parameters
      final IExpr[] simple = simpleRootSeries(eqns.arg1(), yVar, yBases.first().second(), xVar, x0,
          order, engine);
      if (simple != null) {
        final IASTAppendable sum = F.PlusAlloc(simple.length);
        for (int k = 0; k < simple.length; k++) {
          sum.append(F.Times(F.Simplify(simple[k]), F.Power(F.Subtract(xVar, x0), F.ZZ(k))));
        }
        return F.List(F.List(F.Rule(yVar, engine.evaluate(sum))));
      }
    }
    return F.NIL;
  }

  /**
   * The solutions of an equation with a multiple root <code>base</code> at the finite point
   * <code>x0</code> which isn't a polynomial one, such as <code>y*Sin(y) == x</code>: the ones of
   * its Taylor polynomial.
   */
  private static @AllowNIL IAST taylorRootSeries(IExpr eq, IExpr yVar, IExpr base, IExpr xVar,
      IExpr x0, int order, EvalEngine engine) {
    final IExpr y = F.Dummy("y");
    final IExpr lhs = F.subst(eq.isEqual() ? F.Subtract(eq.first(), eq.second()) : eq, yVar,
        F.Plus(base, y));
    IExpr derivative = lhs;
    int multiplicity = 0;
    while (multiplicity <= MAX_MULTIPLICITY && engine.evalTrue(
        F.PossibleZeroQ(engine.evalQuiet(F.subst(F.subst(derivative, y, F.C0), xVar, x0))))) {
      derivative = engine.evaluate(F.D(derivative, y));
      multiplicity++;
    }
    if (multiplicity < 2 || multiplicity > MAX_MULTIPLICITY) {
      return F.NIL;
    }
    // y is of the order (x-x0)^(1/multiplicity) at least for an equation which is linear in x
    IExpr polynomial = engine.evaluate(F.Normal(
        F.Series(lhs, F.List(y, F.C0, F.ZZ((long) multiplicity * (order + 1))))));
    if (!polynomial.isFree(S.Series)) {
      return F.NIL;
    }
    if (!engine.evalTrue(F.PolynomialQ(polynomial, xVar))) {
      polynomial = engine
          .evaluate(F.Normal(F.Series(polynomial, F.List(xVar, x0, F.ZZ(order + 1)))));
    }
    if (!polynomial.isFree(S.Series) || engine.evaluate(F.subst(engine.evaluate(F.D(polynomial, xVar)),
        F.List(F.Rule(y, F.C0), F.Rule(xVar, x0)))).isPossibleZero(true)) {
      return F.NIL;
    }
    return multipleRootSeries(F.Equal(F.subst(polynomial, y, F.Subtract(yVar, base)), F.C0), yVar,
        base, xVar, x0, order, engine);
  }

  /**
   * The solutions <code>y(x) == base + c1*z + c2*z^2 + ...</code> of <code>eq</code> up to
   * <code>z^order</code>, with <code>z == x-x0</code> or <code>z == 1/x</code> at infinity, by the
   * method of undetermined coefficients. If the equation doesn't determine all of these
   * coefficients up to <code>z^order</code>, as <code>Cos(y) == 1-x^2</code> at <code>{0, 0}</code>,
   * it's expanded to higher orders. The coefficients which stay free are named <code>C(1)</code>,
   * ...
   */
  private static IAST powerSeries(IExpr eq, IExpr yVar, IExpr base, IExpr xVar, IExpr x0, int order,
      EvalEngine engine) {
    final IExpr z = x0.isInfinity() ? F.Power(xVar, F.CN1) : F.Subtract(xVar, x0);
    if (!x0.isDirectedInfinity()) {
      IExpr[] simple = simpleRootSeries(eq, yVar, base, xVar, x0, order, engine);
      if (simple != null) {
        IASTAppendable sum = F.PlusAlloc(simple.length);
        for (int k = 0; k < simple.length; k++) {
          sum.append(F.Times(simple[k], F.Power(z, F.ZZ(k))));
        }
        return F.List(engine.evaluate(sum));
      }
      IExpr multiple = TimeLimits.callOrNil(engine,
          () -> multipleRootSeries(eq, yVar, base, xVar, x0, order, engine),
          MachineProfile.millis(PUISEUX_SERIES_MILLIS));
      if (multiple.isList()) {
        return (IAST) multiple;
      }
    }
    final IASTAppendable cVars = F.ListAlloc(F.allocAtMost(order));
    final IASTAppendable ansatz = F.PlusAlloc(F.allocAtMost(order + 1L));
    ansatz.append(base);
    for (int i = 1; i <= order; i++) {
      IExpr c = F.Dummy("c" + i);
      cVars.append(c);
      ansatz.append(F.Times(c, F.Power(z, F.ZZ(i))));
    }
    final IExpr result = engine.evaluate(ansatz);
    final int resultVars = cVars.argSize();
    IAST underdetermined = F.NIL;
    for (int terms = order; terms <= 2 * order; terms++) {
      engine.checkTimeLimit();
      if (terms > order) {
        IExpr c = F.Dummy("c" + terms);
        cVars.append(c);
        ansatz.append(F.Times(c, F.Power(z, F.ZZ(terms))));
      }
      IExpr solutions = coefficientSolutions(eq, yVar, engine.evaluate(ansatz), xVar, x0, terms,
          cVars, engine);
      if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
        break;
      }
      IASTAppendable series = F.ListAlloc(solutions.argSize());
      boolean determined = true;
      for (IExpr solution : (IAST) solutions) {
        IExpr y = engine.evaluate(F.subst(result, (IAST) solution));
        determined &= y.isFree(x -> cVars.contains(x), false);
        if (!series.contains(y)) {
          series.append(y);
        }
      }
      if (series.isEmpty()) {
        break;
      }
      if (determined) {
        return series;
      }
      if (underdetermined.isNIL()) {
        underdetermined = (IAST) solutions;
      }
    }
    if (underdetermined.isNIL()) {
      if (!x0.isDirectedInfinity()) {
        final IExpr multiple = TimeLimits.callOrNil(engine,
            () -> taylorRootSeries(eq, yVar, base, xVar, x0, order, engine),
            MachineProfile.millis(PUISEUX_SERIES_MILLIS));
        if (multiple.isList()) {
          return (IAST) multiple;
        }
      }
      return F.CEmptyList;
    }
    // Package any residual unspecified generic coefficients safely into canonical notation
    final IAST resultCoefficients = cVars.copyUntil(resultVars + 1);
    IASTAppendable series = F.ListAlloc(underdetermined.argSize());
    for (IExpr solution : underdetermined) {
      series.append(AsymptoticDSolveValue.canonicalConstants(result, (IAST) solution,
          resultCoefficients, engine));
    }
    return series;
  }

  /**
   * The equation <code>numerator == 0</code> of one polynomial equation in one unknown with one
   * finite expansion point, or {@link F#NIL} for other equations.
   */
  private static @AllowNIL IExpr polynomialEquation(IAST eqns, IAST yVars, IAST xSpecs,
      EvalEngine engine) {
    if (eqns.argSize() != 1 || yVars.argSize() != 1 || xSpecs.argSize() != 1
        || xSpecs.first().second().isDirectedInfinity()) {
      return F.NIL;
    }
    IExpr eq = eqns.arg1();
    IExpr lhs = eq.isEqual() ? F.Subtract(eq.first(), eq.second()) : eq;
    IExpr numerator = engine.evaluate(F.Numerator(F.Together(lhs)));
    return !numerator.isFree(yVars.arg1()) && engine
        .evalTrue(F.PolynomialQ(numerator, F.List(yVars.arg1(), xSpecs.first().first())))
            ? F.Equal(numerator, F.C0)
            : F.NIL;
  }

  /** {@link #divergentSeries} under a time limit. */
  private static @AllowNIL IAST divergentSeriesOrNil(IExpr eq, IExpr yVar, IExpr xVar, IExpr x0,
      int order, EvalEngine engine) {
    IExpr divergent = TimeLimits.callOrNil(engine,
        () -> divergentSeries(eq, yVar, xVar, x0, order, engine),
        MachineProfile.millis(PUISEUX_SERIES_MILLIS));
    return divergent.isList() ? (IAST) divergent : F.NIL;
  }

  /**
   * The terms of the diverging series whose power of <code>x-x0</code> is less than
   * <code>order</code> above the leading power, but at least the leading term. A series with
   * logarithms is returned unchanged.
   */
  private static IExpr relativeOrder(IExpr series, IAST xSpec, int order, EvalEngine engine) {
    if (!series.isPlus()) {
      return series;
    }
    final IAST sum = (IAST) series;
    final IExpr xVar = xSpec.arg1();
    final IExpr z = F.Subtract(xVar, xSpec.arg2());
    final IRational[] powers = new IRational[sum.size()];
    IRational leading = null;
    for (int i = 1; i < sum.size(); i++) {
      // z*f'(x)/f(x) == k for f(x) == c*z^k
      IExpr power = engine.evaluate(
          F.Simplify(F.Divide(F.Times(z, F.D(sum.get(i), xVar)), sum.get(i))));
      if (!power.isRational()) {
        return series;
      }
      powers[i] = (IRational) power;
      if (leading == null || powers[i].compareTo(leading) < 0) {
        leading = powers[i];
      }
    }
    final IRational last = leading.add(F.ZZ(order));
    final IASTAppendable result = F.PlusAlloc(sum.argSize());
    for (int i = 1; i < sum.size(); i++) {
      if (powers[i].compareTo(last) < 0 || powers[i].equals(leading)) {
        result.append(sum.get(i));
      }
    }
    return engine.evaluate(result);
  }

  /**
   * The solutions <code>y(x)</code> of a polynomial equation which diverge at the finite point
   * <code>x0</code>, as series in fractional powers of <code>t == x-x0</code>. They contain the
   * powers less than <code>order</code> above the leading one: <code>x*y^3+y^2 == 1</code> has the
   * solution <code>-1/x+...</code> at <code>x0 == 0</code>.
   *
   * @return the list of the solutions <code>{y -&gt; series}</code>, which is empty if the equation
   *         isn't a polynomial one, or {@link F#NIL} if the leading coefficients can't be determined
   */
  private static @AllowNIL IAST divergentSeries(IExpr eq, IExpr yVar, IExpr xVar, IExpr x0,
      int order, EvalEngine engine) {
    final IExpr[][] coefficients = polynomialCoefficients(eq, yVar, xVar, x0, engine);
    if (coefficients == null) {
      return F.CEmptyList;
    }
    final IASTAppendable series = F.ListAlloc();
    if (!appendPuiseuxSeries(series, F.C0, coefficients, coefficients.length - 1, 0, 1, F.NIL,
        F.Subtract(xVar, x0), order, engine)) {
      return F.NIL;
    }
    return series.map(y -> F.List(F.Rule(yVar, y)));
  }

  /**
   * The solutions <code>y(x)</code> of a polynomial equation with the multiple root
   * <code>base</code> at the finite point <code>x0</code>, as series in fractional powers of
   * <code>x-x0</code> up to <code>(x-x0)^order</code>.
   *
   * @return {@link F#NIL} if the equation isn't a polynomial one or if the coefficients can't be
   *         determined
   */
  private static @AllowNIL IAST multipleRootSeries(IExpr eq, IExpr yVar, IExpr base, IExpr xVar,
      IExpr x0, int order, EvalEngine engine) {
    IExpr[][] coefficients = polynomialCoefficients(eq, yVar, xVar, x0, engine);
    if (coefficients == null) {
      return F.NIL;
    }
    coefficients = shifted(coefficients, 0, 1, 0, base, engine);
    final int[] lowest = lowestPowers(coefficients);
    int multiplicity = 0;
    while (multiplicity < lowest.length && lowest[multiplicity] != 0) {
      multiplicity++;
    }
    if (multiplicity == lowest.length) {
      // the equation holds at x == x0 for all y
      return F.NIL;
    }
    final IASTAppendable series = F.ListAlloc();
    // the powers are multiples of 1/r for r <= degree: this includes order, but no larger one
    final long degree = coefficients.length - 1L;
    return appendPuiseuxSeries(series, base, coefficients, multiplicity, 0, 1,
        F.QQ(order * (degree + 1) + 1, degree + 1), F.Subtract(xVar, x0), order, engine) ? series
            : F.NIL;
  }

  /** The smallest <code>i</code> with a coefficient <code>[j][i] != 0</code> for each j. */
  private static int[] lowestPowers(IExpr[][] coefficients) {
    final int[] lowest = new int[coefficients.length];
    for (int j = 0; j < lowest.length; j++) {
      while (lowest[j] < coefficients[j].length && coefficients[j][lowest[j]].isZero()) {
        lowest[j]++;
      }
      if (lowest[j] == coefficients[j].length) {
        lowest[j] = Integer.MAX_VALUE;
      }
    }
    return lowest;
  }

  /**
   * The coefficients <code>[m][k]</code> of <code>u^m*s^k</code> in
   * <code>Sum(coefficients[j][i]*s^(q*i-p*j-minimum)*(w0+u)^j)</code>.
   */
  private static IExpr[][] shifted(IExpr[][] coefficients, int p, int q, int minimum, IExpr w0,
      EvalEngine engine) {
    final int degree = coefficients.length - 1;
    int size = 1;
    for (int j = 0; j <= degree; j++) {
      size = Math.max(size, q * (coefficients[j].length - 1) - p * j - minimum + 1);
    }
    final IExpr[][] result = new IExpr[degree + 1][size];
    for (int m = 0; m <= degree; m++) {
      for (int k = 0; k < size; k++) {
        engine.checkTimeLimit();
        IASTAppendable sum = F.PlusAlloc();
        for (int j = m; j <= degree; j++) {
          int i = k + p * j + minimum;
          if (i % q == 0 && i >= 0 && i / q < coefficients[j].length
              && !coefficients[j][i / q].isZero()) {
            sum.append(F.Times(F.Binomial(F.ZZ(j), F.ZZ(m)), coefficients[j][i / q],
                j == m ? F.C1 : F.Power(w0, F.ZZ(j - m))));
          }
        }
        IExpr value = sum.argSize() == 0 ? F.C0 : engine.evaluate(F.Simplify(sum));
        result[m][k] = !value.isZero() && engine.evalTrue(F.PossibleZeroQ(value)) ? F.C0 : value;
      }
    }
    return result;
  }

  /**
   * Append the solutions <code>y == prefix + z^(e/r)*u(s)</code> with <code>s == z^(1/r)</code>,
   * where <code>u</code> is a solution of
   * <code>Sum(coefficients[j][i]*s^i*u^j) == 0</code> and either diverges (without a
   * <code>end</code> power) or tends to <code>0</code>. The edges of the Newton polygon give the
   * leading powers <code>u == w*s^(-p/q)</code>. A simple root <code>w</code> determines the whole
   * series, the solutions of a multiple one differ in a later term.
   *
   * @param high the largest power of <code>u</code> at which an edge starts: the degree for the
   *        diverging solutions, the number of the solutions which tend to <code>0</code> otherwise
   * @param end the powers of <code>z</code> are less than this rational number; {@link F#NIL} for
   *        the diverging solutions, where they are less than <code>order</code> above the leading one
   * @return <code>false</code> if the leading coefficients of an edge can't be determined
   */
  private static boolean appendPuiseuxSeries(IASTAppendable result, IExpr prefix,
      IExpr[][] coefficients, int high, int e, int r, IExpr end, IExpr z, int order,
      EvalEngine engine) {
    final int[] lowest = lowestPowers(coefficients);
    while (high > 0) {
      // the edge with the largest slope which starts in high
      int low = -1;
      for (int j = high - 1; j >= 0; j--) {
        if (lowest[j] < Integer.MAX_VALUE && (low < 0 //
            || (long) (lowest[high] - lowest[j]) * (high - low) //
                >= (long) (lowest[high] - lowest[low]) * (high - j))) {
          low = j;
        }
      }
      if (low < 0) {
        // u == 0 is an exact solution
        if (end.isPresent()) {
          result.append(prefix);
        }
        return true;
      }
      if (end.isNIL() && lowest[high] <= lowest[low]) {
        // the other solutions are finite
        return true;
      }
      if (!appendEdgeSolutions(result, prefix, coefficients, lowest, low, high, e, r, end, z,
          order, engine)) {
        return false;
      }
      high = low;
    }
    return true;
  }

  /**
   * The coefficients <code>[j][i]</code> of <code>y^j*(x-x0)^i</code> in the numerator of the
   * equation, or <code>null</code> if it isn't a polynomial equation of a positive degree in
   * <code>y</code>.
   */
  private static IExpr[][] polynomialCoefficients(IExpr eq, IExpr yVar, IExpr xVar, IExpr x0,
      EvalEngine engine) {
    final IExpr t = F.Dummy("t");
    final IExpr y = F.Dummy("y");
    final IExpr lhs = eq.isEqual() ? F.Subtract(eq.first(), eq.second()) : eq;
    final IExpr polynomial = engine.evaluate(F.Expand(F.Numerator(
        F.Together(F.subst(F.subst(lhs, yVar, y), xVar, F.Plus(x0, t))))));
    if (!engine.evalTrue(F.PolynomialQ(polynomial, F.List(t, y)))) {
      return null;
    }
    final int degree = engine.evaluate(F.Exponent(polynomial, y)).toIntDefault(-1);
    if (degree < 1) {
      return null;
    }
    final IExpr[][] coefficients = new IExpr[degree + 1][];
    for (int j = 0; j <= degree; j++) {
      IExpr list = engine.evaluate(F.CoefficientList(F.Coefficient(polynomial, y, F.ZZ(j)), t));
      coefficients[j] = new IExpr[list.isList() ? list.argSize() : 0];
      for (int i = 0; i < coefficients[j].length; i++) {
        coefficients[j][i] = ((IAST) list).get(i + 1);
      }
    }
    return coefficients;
  }

  /**
   * The coefficients <code>w0, w1, ..., w(terms)</code> of the solution <code>w(s)</code> of the
   * equation <code>Sum(coefficients[j][i]*s^(q*i-p*j-minimum)*w^j) == 0</code>. The first one is
   * <code>w0</code>, a simple root of the equation at <code>s == 0</code>, and each of the others
   * solves a linear equation.
   *
   * @param slope the derivative of the equation at <code>w == w0, s == 0</code>
   */
  private static IExpr[] simpleRootSeries(IExpr[][] coefficients, int p, int q, int minimum,
      IExpr w0, IExpr slope, int terms, EvalEngine engine) {
    final IExpr[] series = new IExpr[terms + 1];
    Arrays.fill(series, F.C0);
    series[0] = w0;
    for (int k = 1; k <= terms; k++) {
      // the residual of the first k terms at s^k
      engine.checkTimeLimit();
      IExpr[] value = new IExpr[k + 1];
      Arrays.fill(value, F.C0);
      for (int j = coefficients.length - 1; j >= 0; j--) {
        value = truncatedProduct(value, series, k, engine);
        for (int i = 0; i < coefficients[j].length; i++) {
          int exponent = q * i - p * j - minimum;
          if (exponent <= k && !coefficients[j][i].isZero()) {
            value[exponent] = engine.evaluate(F.Plus(value[exponent], coefficients[j][i]));
          }
        }
      }
      series[k] = engine.evaluate(F.Simplify(F.Divide(F.Negate(value[k]), slope)));
    }
    return series;
  }

  /**
   * Append the solutions of {@link #appendPuiseuxSeries} which belong to the edge from
   * <code>low</code> to <code>high</code> of the Newton polygon.
   *
   * @return <code>false</code> if the leading coefficients can't be determined
   */
  private static boolean appendEdgeSolutions(IASTAppendable result, IExpr prefix,
      IExpr[][] coefficients, int[] lowest, int low, int high, int e, int r, IExpr end, IExpr z,
      int order, EvalEngine engine) {
    final int gcd = ArithmeticUtils.gcd(lowest[high] - lowest[low], high - low);
    final int p = (lowest[high] - lowest[low]) / gcd;
    final int q = (high - low) / gcd;
    // the solutions are prefix + z^(first/root)*(w0 + w1*s + w2*s^2 + ...) with s == z^(1/root)
    final int first = e * q - p;
    final int root = r * q;
    final int terms;
    if (end.isPresent()) {
      terms = engine.evaluate(F.Subtract(F.Ceiling(F.Times(F.ZZ(root), end)), F.ZZ(first + 1)))
          .toIntDefault();
      if (terms < 0) {
        // these solutions don't differ up to the last power
        for (int i = low; i < high; i++) {
          result.append(prefix);
        }
        return true;
      }
    } else {
      terms = Math.max(root * order - 1, 0);
    }
    final int minimum = q * lowest[high] - p * high;
    final IExpr w = F.Dummy("w");
    final IASTAppendable edge = F.PlusAlloc();
    for (int j = low; j <= high; j++) {
      if (lowest[j] < Integer.MAX_VALUE && q * lowest[j] - p * j == minimum) {
        edge.append(F.Times(coefficients[j][lowest[j]], F.Power(w, F.ZZ(j - low))));
      }
    }
    final IExpr roots = engine.evaluate(F.SolveDistinct(F.Equal(edge, F.C0), F.List(w)));
    if (!roots.isListOfLists()) {
      return false;
    }
    final IExpr[] derivatives = new IExpr[high - low + 1];
    derivatives[0] = edge;
    for (int i = 1; i < derivatives.length; i++) {
      derivatives[i] = engine.evaluate(F.D(derivatives[i - 1], w));
    }
    int solutions = 0;
    for (IExpr rule : (IAST) roots) {
      if (rule.argSize() != 1 || !rule.first().isRule()) {
        return false;
      }
      final IExpr w0 = rule.first().second();
      int multiplicity = 1;
      while (multiplicity < derivatives.length && engine
          .evalTrue(F.PossibleZeroQ(F.subst(derivatives[multiplicity], w, w0)))) {
        multiplicity++;
      }
      solutions += multiplicity;
      if (solutions > high - low) {
        return false;
      }
      if (multiplicity == 1) {
        final IExpr slope = engine.evaluate(
            F.Times(F.Power(w0, F.ZZ(low)), F.subst(derivatives[1], w, w0)));
        final IExpr[] series =
            simpleRootSeries(coefficients, p, q, minimum, w0, slope, terms, engine);
        final IASTAppendable sum = F.PlusAlloc(terms + 2);
        sum.append(prefix);
        for (int k = 0; k <= terms; k++) {
          sum.append(F.Times(series[k], F.Power(z, F.QQ(first + k, root))));
        }
        result.append(engine.evaluate(sum));
      } else {
        final IExpr sum = engine
            .evaluate(F.Plus(prefix, F.Times(w0, F.Power(z, F.QQ(first, root)))));
        if (!appendPuiseuxSeries(result, sum,
            shifted(coefficients, p, q, minimum, w0, engine), multiplicity, first, root,
            end.isPresent() ? end : F.QQ(first + Math.max(root * order, 1), root), z, order,
            engine)) {
          return false;
        }
      }
    }
    return solutions == high - low;
  }

  /** The product of two power series up to the power <code>order</code>. */
  private static IExpr[] truncatedProduct(IExpr[] a, IExpr[] b, int order, EvalEngine engine) {
    final IExpr[] product = new IExpr[order + 1];
    for (int k = 0; k <= order; k++) {
      IASTAppendable sum = F.PlusAlloc();
      for (int i = 0; i <= k; i++) {
        if (!a[i].isZero() && !b[k - i].isZero()) {
          sum.append(F.Times(a[i], b[k - i]));
        }
      }
      product[k] = sum.argSize() == 0 ? F.C0 : engine.evaluate(F.Expand(sum));
    }
    return product;
  }

  /**
   * The Taylor coefficients at <code>x0</code> of the solution <code>y(x)</code> of a polynomial
   * equation with the simple root <code>base</code> at <code>x0</code>, or <code>null</code> if it
   * isn't one.
   */
  private static IExpr[] simpleRootSeries(IExpr eq, IExpr yVar, IExpr base, IExpr xVar, IExpr x0,
      int order, EvalEngine engine) {
    final IExpr[][] coefficients = polynomialCoefficients(eq, yVar, xVar, x0, engine);
    if (coefficients == null) {
      return null;
    }
    final IASTAppendable value = F.PlusAlloc(coefficients.length);
    final IASTAppendable slope = F.PlusAlloc(coefficients.length);
    for (int j = 0; j < coefficients.length; j++) {
      if (coefficients[j].length > 0) {
        value.append(F.Times(coefficients[j][0], j == 0 ? F.C1 : F.Power(base, F.ZZ(j))));
        if (j > 0) {
          slope.append(F.Times(F.ZZ(j), coefficients[j][0],
              j == 1 ? F.C1 : F.Power(base, F.ZZ(j - 1))));
        }
      }
    }
    final IExpr derivative = engine.evaluate(F.Simplify(slope));
    if (engine.evalTrue(F.PossibleZeroQ(derivative))
        || !engine.evalTrue(F.PossibleZeroQ(value))) {
      return null;
    }
    return simpleRootSeries(coefficients, 0, 1, 0, base, derivative, order, engine);
  }

  /**
   * Solve for the coefficients <code>cVars</code> for which <code>eq</code> with
   * <code>y == ansatz</code> holds up to the power <code>order</code> of the expansion variable.
   */
  private static IExpr coefficientSolutions(IExpr eq, IExpr yVar, IExpr ansatz, IExpr xVar,
      IExpr x0, int order, IAST cVars, EvalEngine engine) {
    // Substitute into root equation
    IExpr subbed = engine.evaluate(F.subst(eq, yVar, ansatz));
    IExpr lhs = subbed.isEqual() ? F.Subtract(subbed.first(), subbed.second()) : subbed;

    // Force evaluate at local tangent mapped to zDummy -> 0
    IExpr zDummy = F.Dummy("z");
    IExpr zSub = engine.evaluate(F.subst(lhs, xVar,
        x0.isInfinity() ? F.Power(zDummy, F.CN1) : F.Plus(x0, zDummy)));

    IExpr seriesZ = engine.evaluate(F.Series(zSub, F.List(zDummy, F.C0, F.ZZ(order))));
    if (seriesZ.isAST(S.Series)) {
      zSub = engine.evaluate(F.Simplify(zSub));
      seriesZ = engine.evaluate(F.Series(zSub, F.List(zDummy, F.C0, F.ZZ(order))));
    }

    IExpr normalZ = engine.evaluate(seriesZ.normal(false));
    IExpr collectedZ = engine.evaluate(F.Collect(normalZ, zDummy));

    IASTAppendable algebraicConstraints = F.ListAlloc();
    for (int k = 0; k <= order; k++) {
      IExpr coeff = engine.evaluate(F.Coefficient(collectedZ, zDummy, F.ZZ(k)));
      if (!coeff.isZero()) {
        algebraicConstraints.append(F.Equal(coeff, F.C0));
      }
    }
    return engine.evaluate(F.SolveDistinct(algebraicConstraints, cVars));
  }

  /**
   * The limit of <code>ySol</code> at the expansion points, one variable after the other.
   *
   * @param direction the value of the option <code>Direction</code>, or {@link F#NIL} for the
   *        two-sided limit
   */
  private static IExpr limitAt(IExpr ySol, IAST xSpecs, IExpr direction, EvalEngine engine) {
    IExpr limit = ySol;
    for (int i = 1; i <= xSpecs.argSize(); i++) {
      IAST spec = (IAST) xSpecs.get(i);
      IExpr point = F.Rule(spec.arg1(), spec.arg2());
      limit = engine.evaluate(direction.isPresent()
          ? F.Limit(limit, point, F.Rule(S.Direction, direction))
          : F.Limit(limit, point));
    }
    return limit;
  }

  /**
   * The branch <code>f(x, n)</code> of a periodic solution
   * <code>ConditionalExpression(f(x, C(1)), C(1)&isin;Integers)</code> whose limit is
   * <code>base</code>. The limit has to be linear in the integer <code>n</code>.
   *
   * @return <code>ySol</code> if it isn't such a solution or if there is no such integer
   */
  private static IExpr periodicBranch(IExpr ySol, IExpr base, IAST xSpecs, EvalEngine engine) {
    if (!ySol.isConditionalExpression() || !ySol.second().isAST(S.Element, 3)
        || !ySol.second().second().equals(S.Integers)
        || !ySol.second().first().isAST(S.C, 2)) {
      return ySol;
    }
    final IExpr constant = ySol.second().first();
    final ISymbol n = F.Dummy("n");
    final IExpr solution = F.subst(ySol.first(), constant, n);
    IExpr[] linear = limitAt(solution, xSpecs, F.NIL, engine).linear(n);
    if (linear == null || linear[1].isZero()) {
      return ySol;
    }
    IExpr number =
        engine.evaluate(F.Simplify(F.Divide(F.Subtract(base, linear[0]), linear[1])));
    if (!number.isInteger()) {
      return ySol;
    }
    return engine.evaluate(F.subst(solution, n, number));
  }

  /**
   * Contains <code>series</code> no other functions of the variables than logarithms and powers with
   * constant exponents? The base of a power doesn't contain powers itself.
   */
  private static boolean isExpanded(IExpr series, IAST xSpecs) {
    return series.isFree(
        f -> f.isAST() && !f.isPlus() && !f.isTimes() && !f.isLog()
            && xSpecs.exists(spec -> !f.isFree(spec.first())
                && !(f.isPower() && f.exponent().isFree(spec.first())
                    && f.base().isFree(g -> g.isPower() && !g.isFree(spec.first()), false))),
        false);
  }

  /**
   * Does a branch with the limit <code>limit</code> go through the finite base point
   * <code>base</code>? This is undecidable if the difference depends on a parameter.
   */
  private static IExpr.COMPARE_TERNARY isBasePoint(IExpr limit, IExpr base, EvalEngine engine) {
    if (limit.isDirectedInfinity() || limit.isIndeterminate()) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }
    IExpr difference = engine.evaluate(F.Simplify(F.Subtract(limit, base)));
    if (difference.isZero()) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }
    if (!isFiniteNumber(difference, engine)) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    return engine.evalTrue(F.PossibleZeroQ(difference)) ? IExpr.COMPARE_TERNARY.TRUE
        : IExpr.COMPARE_TERNARY.FALSE;
  }

  /**
   * Does the branch <code>ySol</code> with the two-sided limit <code>limit</code> tend to the
   * infinite base point <code>base</code>? With <code>ComplexInfinity</code> it may diverge in any
   * direction, and in different ones on both sides of the expansion point.
   */
  private static IExpr.COMPARE_TERNARY tendsToInfinity(IExpr ySol, IExpr limit, IExpr base,
      IAST xSpecs, EvalEngine engine) {
    IExpr[] limits = base.isComplexInfinity() //
        && (limit.isIndeterminate() || !limit.isFree(S.Limit))
        ? new IExpr[] {limit, limitAt(ySol, xSpecs, F.stringx("FromAbove"), engine),
            limitAt(ySol, xSpecs, F.stringx("FromBelow"), engine)}
        : new IExpr[] {limit};
    IExpr.COMPARE_TERNARY result = IExpr.COMPARE_TERNARY.FALSE;
    for (IExpr l : limits) {
      // Infinity/a has the direction of the parameter a
      boolean parametric = l.isTimes() && ((IAST) l).exists(x -> x.isDirectedInfinity())
          || l.isAST(S.DirectedInfinity, 2) && !l.first().isNumericFunction();
      if (l.equals(base)
          || base.isComplexInfinity() && (parametric || l.isDirectedInfinity())) {
        return IExpr.COMPARE_TERNARY.TRUE;
      }
      if (parametric || !l.isFree(S.Limit)
          || l.isNumericFunction() && !isFiniteNumber(l, engine)) {
        result = IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
    }
    return result;
  }

  /**
   * Has <code>expr</code> no parameters and a numerical value? The limit of a <code>Root</code>
   * object whose leading coefficient vanishes has none.
   */
  private static boolean isFiniteNumber(IExpr expr, EvalEngine engine) {
    return expr.isNumericFunction() && engine.evalN(expr).isNumber();
  }

  /**
   * <code>{y, b}</code> and <code>{{y1, y2}, {b1, b2}}</code> as the lists
   * <code>{y -&gt; b}</code> and <code>{y1 -&gt; b1, y2 -&gt; b2}</code>. A list
   * <code>{y1, y2}</code> of two variables has no base points in a system of equations and is
   * returned unchanged, like every other list. One equation doesn't determine two variables: there
   * <code>b</code> is a base point even if it's a variable.
   */
  private static IAST basePointRules(IAST yList, IAST eqns) {
    if (!yList.isList2()) {
      return yList;
    }
    final IExpr y = yList.arg1();
    final IExpr b = yList.arg2();
    final boolean system = eqns.argSize() > 1 || eqns.exists(eqn -> eqn.isAnd());
    if (isUnknown(y) && !(system && isUnknown(b)) && !b.isRuleAST() && !b.isList()) {
      return F.List(F.Rule(y, b));
    }
    if (y.isList() && b.isList() && y.argSize() == b.argSize()
        && ((IAST) y).forAll(v -> isUnknown(v))) {
      IASTAppendable rules = F.ListAlloc(y.argSize());
      for (int i = 1; i <= y.argSize(); i++) {
        rules.append(F.Rule(((IAST) y).get(i), ((IAST) b).get(i)));
      }
      return rules;
    }
    return yList;
  }

  /** A variable <code>y</code> or a function <code>y(x)</code>. */
  private static boolean isUnknown(IExpr expr) {
    return expr.isVariable() || expr.isAST() && !expr.head().isBuiltInSymbol();
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_4;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {S.Assumptions, S.Direction, S.GenerateConditions, S.Method,
            S.PerformanceGoal, S.SeriesTermGoal}, //
        new IExpr[] {S.$Assumptions, S.Automatic, S.Automatic, S.Automatic, S.$PerformanceGoal,
            S.Automatic});
  }
}
