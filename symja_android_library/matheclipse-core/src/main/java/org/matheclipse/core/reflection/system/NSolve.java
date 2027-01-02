package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.solvers.AllowedSolution;
import org.hipparchus.analysis.solvers.BracketingNthOrderBrentSolver;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathRuntimeException;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.polynomials.SparsePolynomials;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reduce.SparseRealRoots;
import org.matheclipse.core.reflection.system.Solve.SolveData;
import org.matheclipse.core.eval.util.IntervalRoots;
import org.matheclipse.core.eval.util.RealSystemRoots;
import org.matheclipse.core.eval.util.DataPrecision;
import org.matheclipse.core.eval.util.SolutionMultiplicity;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.reduce.AnalyticZeros;
import org.matheclipse.external.apfloat.ApcomplexPolynomialRoots;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.external.apfloat.ApfloatPolynomials;

/** Try to solve a set of equations (i.e. <code>Equal[...]</code> expressions) numerically. */
public class NSolve extends AbstractFunctionOptionEvaluator {
  private static final long FAMILIES_MILLIS = 5000L;

  public NSolve() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    final IAST withVariables = Solve.withCallVariables(ast, argSize);
    if (withVariables.isPresent()) {
      return withVariables;
    }
    return solveWithOptions(ast, argSize, options, engine);
  }

  /** True for <code>MachinePrecision</code> or a positive real number of digits. */
  private static boolean isPrecisionSpecification(IExpr expr) {
    return expr == S.MachinePrecision || (expr.isReal() && expr.isPositive());
  }

  /**
   * Solve the equations of an <code>NSolve(...)</code> / <code>NSolveValues(...)</code> call
   * numerically with the working precision of its options or of its fourth argument.
   *
   * @param ast the call with its options
   * @param argSize the number of arguments without options
   * @param options the option values of the call
   * @param engine the evaluation engine
   * @return the list of solution lists or {@link F#NIL}
   */
  static IExpr solveWithOptions(IAST ast, int argSize, final IExpr[] options,
      final EvalEngine engine) {
    final boolean isDomain = argSize == 3 && (ast.arg3() == S.Reals || ast.arg3() == S.Complexes);
    if (argSize == 2 && !isPrecisionSpecification(ast.arg2()) || isDomain
        || argSize == 3 && isPrecisionSpecification(ast.arg3())) {
      final IExpr everywhere = Solve.solveWithoutEquations(ast.arg1(), ast.arg2().makeList(),
          isDomain && ast.arg3() == S.Reals, engine);
      if (everywhere.isPresent()) {
        return everywhere;
      }
    }
    final IExpr solutions = solutions(ast, argSize, options, engine);
    if (!solutions.isListOfLists() || argSize < 2) {
      return solutions;
    }
    final IAST repeated = SolutionMultiplicity.withCopies(ast.arg1(), ast.arg2().makeList(),
        (IAST) solutions, engine);
    final int maxRoots = maxRoots(SolveOptions.of(SolveOptions.NSOLVE_KEYS, options));
    return repeated != solutions && maxRoots > 0 && repeated.argSize() > maxRoots
        ? repeated.subList(1, maxRoots + 1)
        : repeated;
  }

  private static IExpr solutions(IAST ast, int argSize, final IExpr[] options,
      final EvalEngine engine) {
    if (argSize == 2 && isPrecisionSpecification(ast.arg2())) {
      // NSolve(eqns, p) solves for all variables of the equations
      IASTAppendable withVariables = ast.copyAppendable();
      withVariables.set(2, VariablesSet.getAlgebraicVariables(ast.arg1(), false));
      withVariables.append(3, ast.arg2());
      ast = withVariables;
      argSize = 3;
    }
    if (argSize == 3 && isPrecisionSpecification(ast.arg3())) {
      // NSolve(eqns, vars, p) is NSolve(eqns, vars, Complexes, p)
      IASTAppendable withDomain = ast.copyAppendable();
      withDomain.set(3, S.Complexes);
      withDomain.append(4, ast.arg3());
      ast = withDomain;
      argSize = 4;
    }
    ast = Solve.withRegionConditions(ast, engine);
    final IAST withOptions = ast;
    if (argSize > 0 && argSize < ast.argSize()) {
      ast = ast.copyUntil(argSize + 1);
    }
    if (Solve.hasDisjunction(ast.arg1()) && !ast.arg1().isOr()) {
      // every branch of the disjunctive normal form is solved on its own
      IExpr disjunction = Solve.solveDisjunction(ast, withOptions, engine);
      if (disjunction.isPresent()) {
        return disjunction;
      }
    }
    if (argSize >= 2 && isMachineCall(ast, options)
        && !ast.arg1().isFree(x -> SolveConditions.isOrdering(x) || x.isAST(S.Unequal, 3),
            true)) {
      // the conditions restrict the search: the equations alone may have infinitely many solutions
      final IExpr complete =
          completeRealSolutions(SolveOptions.of(SolveOptions.NSOLVE_KEYS, options), ast, engine);
      if (complete.isPresent() && complete != S.$Failed) {
        return complete;
      }
    }
    if (argSize >= 2) {
      IExpr selected =
          SolveConditions.solve(ast, withOptions, Solve.maxRootsOf(withOptions), engine);
      if (selected.isPresent()) {
        return selected;
      }
    }
    SolveOptions solveOptions = SolveOptions.of(SolveOptions.NSOLVE_KEYS, options);
    long precision = SolveUtils.workingPrecision(ast, solveOptions.workingPrecision(), engine);
    if (precision == SolveUtils.INVALID_PRECISION) {
      return F.NIL;
    }
    final IExpr region = solutionsInRegion(solveOptions,
        ast.size() == 5 ? ast.copyUntil(4) : ast, precision, engine);
    if (region == S.$Failed) {
      // The system cannot be solved with the methods available to NSolve.
      return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
    }
    if (region.isPresent()) {
      // the machine number next to a solution of Gamma(z)==3 may be a pole
      return region;
    }
    if (ast.size() < 5 && ast.argSize() >= 2 && (solveOptions.workingPrecision().isNIL()
        || solveOptions.workingPrecision().isAutomatic())
        && DataPrecision.isRefinable(ast.arg1(), ast.arg2())) {
      // without a working precision the numbers of the equations determine the digits: the roots of
      // the equations with machine numbers are refined
      final IExpr equations = ast.arg1();
      final IExpr variables = ast.arg2();
      final IAST machineCall = ast.setAtCopy(1, DataPrecision.toMachineNumbers(equations));
      final IExpr solutions = DataPrecision.withMachineNumbers(equations, engine,
          () -> solveNumeric(solveOptions, machineCall, precision, engine));
      return Solve.dropSingularSolutions(equations,
          DataPrecision.refineSolutions(equations, variables, solutions, engine), engine);
    }
    if (ast.size() == 5) {
      // the working precision was given as the fourth argument
      ast = ast.copyUntil(4);
    }
    // a numerical solution at which an equation has no value, removable singularity or not, is no
    // solution
    return Solve.dropSingularSolutions(ast.arg1(),
        solveNumeric(solveOptions, ast, precision, engine), engine);
  }

  /**
   * Solve the equations numerically, if requested with a working precision beyond machine
   * precision.
   *
   * <p>
   * A machine number carries about 16 significant digits, so a higher working precision cannot be
   * served by the numerical polynomial solver: the equations are solved exactly and the exact
   * solutions - <code>Sqrt(2)</code>, or an inert <code>Root</code> object for a polynomial which
   * has no closed radical form - are then evaluated to the requested number of digits. Equations
   * which have no exact solution fall back to the machine precision solution.
   *
   * @param options the option values of the <code>NSolve(...)</code> /
   *        <code>NSolveValues(...)</code> call
   * @param ast the <code>NSolve(...)</code> / <code>NSolveValues(...)</code> ast without the
   *        working precision argument
   * @param precision the number of significant digits or {@link Solve#MACHINE_PRECISION_REQUESTED}
   * @param engine the evaluation engine
   * @return the list of solution lists
   */
  static IExpr solveNumeric(SolveOptions options, IAST ast, long precision, EvalEngine engine) {
    IExpr inverted = firstRootOfInterpolatingFunction(ast, engine);
    if (inverted.isPresent()) {
      return inverted;
    }
    final IExpr families = SolutionFamilies.members(options, ast, precision, engine);
    if (families.isPresent()) {
      return families;
    }
    IExpr repeatedRoots = solveSquareFreeFactors(options, ast, precision, engine);
    if (repeatedRoots.isPresent()) {
      return repeatedRoots;
    }
    if (precision == SolveUtils.MACHINE_PRECISION_REQUESTED) {
      final IExpr zeros = besselFamilies(ast, engine);
      if (zeros.isPresent()) {
        return zeros;
      }
      IExpr periodicRoots = realRootsOfExactSolution(options, ast, true, engine);
      if (periodicRoots.isPresent()) {
        return periodicRoots;
      }
      IExpr trigonometric = solveTrigonometricSystem(ast, engine);
      if (trigonometric == S.$Failed) {
        final IExpr roots = completeRealSolutions(options, ast, engine);
        if (roots.isPresent() && roots != S.$Failed) {
          return roots;
        }
        final IExpr realFamilies = numericFamilies(ast, engine);
        if (realFamilies.isPresent()) {
          return realFamilies;
        }
        // The system cannot be solved with the methods available to NSolve.
        return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
      }
      if (trigonometric.isPresent()) {
        final IExpr realFamilies =
            ast.arg2().makeList().argSize() > 1 ? numericFamilies(ast, engine) : F.NIL;
        return realFamilies.orElse(trigonometric);
      }
      IExpr complete = completeRealSolutions(options, ast, engine);
      if (complete == S.$Failed) {
        final IExpr realFamilies = numericFamilies(ast, engine);
        if (realFamilies.isPresent()) {
          return realFamilies;
        }
        // The system cannot be solved with the methods available to NSolve.
        return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
      }
      if (complete.isPresent()) {
        return complete;
      }
      IExpr bounded = rootsInBoundedInterval(ast, engine);
      if (bounded.isPresent()) {
        return bounded;
      }
      IExpr exact = realRootsOfExactSolution(options, ast, false, engine);
      if (exact.isPresent()) {
        return exact;
      }
      IExpr sparse = realRootsOfSparsePolynomial(options, ast, engine);
      if (sparse.isPresent()) {
        return sparse;
      }
      final IExpr withoutDomain = solveWithoutDomain(options, ast, engine);
      if (withoutDomain == S.$Failed) {
        // The system cannot be solved with the methods available to NSolve.
        return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
      }
      if (withoutDomain.isPresent()) {
        return withoutDomain;
      }
      final IAST call = ast;
      return withRootsOnRealLine(options, call, () -> solveByElimination(options, call, engine),
          engine);
    }
    final IExpr polynomialRoots = precisePolynomialRoots(options, ast, precision, engine);
    if (polynomialRoots.isPresent()) {
      return polynomialRoots;
    }
    IExpr complete = completeRealSolutions(options, ast, engine);
    if (complete.isNIL()) {
      complete = solveWithoutDomain(options, ast, engine);
    }
    if (complete.isPresent() && complete != S.$Failed) {
      return DataPrecision.refineSolutions(ast.arg1(), ast.arg2(), complete, precision, engine);
    }
    if (org.matheclipse.core.eval.interfaces.AbstractMatrix1Expr
        .hasArbitraryPrecisionNumber(ast.arg1())) {
      // arbitrary-precision coefficients would send the exact solver to machine arithmetic: solve
      // with their exact values and evaluate the solutions to the working precision. A machine
      // number would become a fraction with a denominator of 2^52, which only slows the solver
      ast = ast.setAtCopy(1, S.SetPrecision.of(engine, ast.arg1(), F.CInfinity));
    }
    IExpr result = new SolveData(options).of(ast, false, true, engine);
    if (result.isNIL()) {
      result = new SolveData(options).of(ast, true, true, engine);
    }
    if (result.isNIL()) {
      // the sign changes of the equation with machine numbers, then Newton steps
      return DataPrecision.refineSolutions(ast.arg1(), ast.arg2(),
          withRootsOnRealLine(options, ast, () -> F.NIL, engine), precision, engine);
    }
    if (!result.isFree(x -> x instanceof Num || x instanceof ComplexNum, true)
        && ast.argSize() >= 2 && ast.arg1().isFree(IExpr::isInexactNumber, true)) {
      // a root which only a search with machine numbers has found
      result = DataPrecision.refineSolutions(ast.arg1(), ast.arg2(), result, precision, engine);
    }
    return Solve.sortNumericSolutions(Solve.withNumericValues(result,
        value -> engine.evaluate(F.N(value, precision))));
  }

  /** The numerical solutions by {@link SolveData}, or by a search for a system with radicals. */
  private static IExpr solveByElimination(SolveOptions options, IAST ast, EvalEngine engine) {
    SolveData solveData = new SolveData(options);
    IAST radicalSystem = realRadicalSystem(ast, engine);
    IExpr result;
    if (radicalSystem.isPresent()) {
      // the elimination often fails on such a system: its message only if the search fails too
      boolean quiet = engine.isQuietMode();
      engine.setQuietMode(true);
      try {
        result = solveData.of(ast, true, true, engine);
      } finally {
        engine.setQuietMode(quiet);
      }
      if (!result.isListOfLists()) {
        IExpr roots = multiStartRealRoots(radicalSystem, (IAST) ast.arg2(), engine);
        if (roots.isPresent()) {
          return roots;
        }
        if (result.isNIL()) {
          // The system cannot be solved with the methods available to NSolve.
          return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
        }
      }
    } else {
      result = solveData.of(ast, true, true, engine);
      IExpr accurate = accurateExactPolynomialRoots(options, ast, result, engine);
      if (accurate.isPresent()) {
        return accurate;
      }
    }
    if (!solveData.isCompleteSolutions()) {
      result = Solve.withRationalizedSolutions(ast, result, true, false, engine);
    }
    result = Solve.withRationalizedParameters(ast, result, engine);
    result = Solve.dropSolutionsWithLargeResiduals(ast, result, engine);
    if (result.isEmptyList() && ast.argSize() >= 2
        && SparsePolynomials.hasExponentOutOfRange(ast.arg1(), ast.arg2().makeList())
        && !isProvedEmpty(ast, engine)) {
      // no roots were found for a degree which is too large for the root finders
      return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
    }
    return distinctSolutions(result,
        ast.argSize() >= 2 ? ast.arg2().makeList() : F.CEmptyList);
  }

  private static final int WITHOUT_DOMAIN_MILLIS = 3000;

  /**
   * The solutions of transcendental equations without a domain: all real ones, by a complete
   * search, and the solutions which aren't real from the inverse functions, which give some of them
   * only.
   *
   * @return {@link F#NIL} for other equations or if there is no complete list of the real
   *         solutions, and {@link S#$Failed} if there are infinitely many real solutions which
   *         aren't families with an integer parameter
   */
  private static @AllowNIL IExpr solveWithoutDomain(SolveOptions options, IAST ast,
      EvalEngine engine) {
    if (ast.argSize() != 2 && !(ast.argSize() == 3 && ast.arg3() == S.Complexes)) {
      return F.NIL;
    }
    final IExpr real = completeRealSolutions(options, ast, true, engine);
    if (real.isNIL()) {
      return F.NIL;
    }
    if (real == S.$Failed) {
      final IExpr families = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.binaryAST2(S.Solve,
              engine.evaluate(F.Rationalize(ast.arg1(), F.C0)), ast.arg2())),
          WITHOUT_DOMAIN_MILLIS);
      return families.isFree(S.C, true) ? S.$Failed : F.NIL;
    }
    final IExpr others = TimeLimits.callOrNil(engine,
        () -> engine.withQuietMode(() -> solveByElimination(options, ast, engine)),
        WITHOUT_DOMAIN_MILLIS);
    if (!others.isListOfLists() && !others.isEmptyList()) {
      // without a real solution there may be solutions which aren't real
      return real.isEmptyList() ? S.$Failed : real;
    }
    if (!others.isFree(S.C, true)) {
      // families with an integer parameter contain the real solutions
      return others;
    }
    return withComplexSolutions(ast, (IAST) real, (IAST) others);
  }

  /** The solutions <code>real</code> and the ones of <code>others</code> which aren't real. */
  private static IAST withComplexSolutions(IAST ast, IAST real, IAST others) {
    final int variables = ast.arg2().makeList().argSize();
    final IASTAppendable result = real.copyAppendable();
    for (IExpr other : others) {
      // 2.3219+I*0.0 is the real solution 2.3219
      final IAST solution = withoutImaginaryNoise((IAST) other);
      if (solution.argSize() == variables
          && solution.forAll(rule -> rule.isRule() && rule.second().isNumber())
          && (solution.exists(rule -> !rule.second().isReal())
              || !isRealAt(ast.arg1(), solution))) {
        result.append(solution);
      }
    }
    return result;
  }

  /**
   * The solutions of a transcendental equation in one variable with inexact numbers, for which the
   * methods of <code>Solve</code> find some of the real solutions only: a search from a few start
   * points gives two of the seven real solutions of <code>Cos(x)==0.1*x</code>.
   *
   * @param ast the call without options
   * @param general the solutions of the general methods
   * @return {@link F#NIL} if the equation is another one or its real solutions can't be determined
   *         completely, and {@link S#$Failed} if there are infinitely many of them, which the
   *         general methods don't write as families with an integer parameter
   */
  static @AllowNIL IExpr solveInexact(SolveOptions options, IAST ast, Supplier<IExpr> general,
      EvalEngine engine) {
    final IExpr system = ast.arg1();
    if (system.isFree(IExpr::isInexactNumber, true) || ast.arg2().makeList().argSize() != 1) {
      return F.NIL;
    }
    if (DataPrecision.isRefinable(system, ast.arg2())) {
      final IAST machineCall = ast.setAtCopy(1, DataPrecision.toMachineNumbers(system));
      final IExpr solutions = DataPrecision.withMachineNumbers(system, engine,
          () -> solveInexactMachine(options, machineCall, general, engine));
      return solutions == S.$Failed ? inexactFamilies(ast, engine)
          : solutions.isListOfLists()
              ? DataPrecision.refineSolutions(system, ast.arg2(), solutions, engine)
              : solutions;
    }
    final IExpr solutions = solveInexactMachine(options, ast, general, engine);
    return solutions == S.$Failed ? inexactFamilies(ast, engine) : solutions;
  }

  /**
   * The families with an integer parameter of an equation with inexact numbers, from the exact
   * equation: <code>Sin(x)^2==0.25</code> has the solutions of <code>Sin(x)^2==1/4</code>.
   *
   * @return {@link S#$Failed} if the exact equation has no such solutions
   */
  private static IExpr inexactFamilies(IAST ast, EvalEngine engine) {
    final IExpr exact = engine.evaluate(F.Rationalize(ast.arg1(), F.C0));
    if (!exact.isFree(IExpr::isInexactNumber, true)) {
      return S.$Failed;
    }
    final IExpr variable = ast.arg2().makeList().arg1();
    IExpr families = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(ast.setAtCopy(0, S.Solve).setAtCopy(1, exact)), FAMILIES_MILLIS);
    if (!isFamilies(families)) {
      // the general methods may give the principal values only
      final IExpr system = exact.isList() ? ((IAST) exact).apply(S.And) : exact;
      families = Solve.rulesOf(TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.ternaryAST3(S.Reduce, system, variable,
              ast.argSize() == 3 ? ast.arg3() : S.Complexes)),
          FAMILIES_MILLIS), variable);
    }
    if (!isFamilies(families)) {
      return S.$Failed;
    }
    final IAST rules = (IAST) families;
    return DataPrecision.with(ast.arg1(), engine, () -> withNumericCoefficients(rules, engine));
  }

  /** Whether one of the <code>solutions</code> is the real number of <code>root</code>. */
  private static boolean containsRoot(IAST solutions, IExpr root) {
    final double value = root.first().second().evalfNaN();
    return solutions.exists(solution -> solution.isList1() && solution.first().isRule()
        && solution.first().second().isReal()
        && Math.abs(solution.first().second().evalfNaN() - value) <= 1.0e-12
            * Math.max(1.0, Math.abs(value)));
  }

  /** Whether the solutions of one variable are complete, with an integer parameter. */
  private static boolean isFamilies(IExpr solutions) {
    return solutions.isListOfLists() && !solutions.isFree(S.C, true)
        && ((IAST) solutions).forAll(s -> s.isList1() && s.first().isRule());
  }

  /** {@link #solveInexact} for an equation with machine numbers. */
  private static @AllowNIL IExpr solveInexactMachine(SolveOptions options, IAST ast,
      Supplier<IExpr> general, EvalEngine engine) {
    final boolean reals = ast.isAST3() && ast.arg3() == S.Reals;
    final IExpr real = completeRealSolutions(options, ast, !reals, engine);
    if (real.isNIL()) {
      final IExpr bounded = rootsInBoundedInterval(ast, engine);
      return bounded.isPresent() ? bounded
          : withRootsOnRealLine(options, ast, () -> F.NIL, engine);
    }
    if (reals && real != S.$Failed) {
      return real;
    }
    final IExpr others = engine.withQuietMode(general);
    if (others.isListOfLists() && !others.isFree(S.C, true)) {
      return others;
    }
    if (real == S.$Failed) {
      return real;
    }
    if (others.isListOfLists() && ((IAST) real).forAll(root -> containsRoot((IAST) others, root))) {
      // no real solution is missing: Log(9)/Log(4.0) isn't rounded by a search
      return others;
    }
    final boolean isList = others.isListOfLists() || others.isEmptyList();
    if (!real.isEmptyList()) {
      // The set of solutions may not be complete: only the real solutions are proved.
      Errors.printMessage(S.Solve, "incs", F.CEmptyList, engine);
    }
    return isList ? withComplexSolutions(ast, (IAST) real, (IAST) others)
        : real.isEmptyList() ? F.NIL : real;
  }

  /**
   * All real solutions of the transcendental equation <code>f==0</code> with
   * <code>lower&lt;=x&lt;=upper</code>.
   *
   * @param lower a finite bound
   * @param upper a finite bound
   * @return the list of the solutions <code>{x-&gt;root}</code>, or {@link F#NIL} if the equation
   *         is algebraic or can't be evaluated numerically
   */
  static @AllowNIL IExpr rootsBetween(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    final IExpr equation = F.Equal(f, F.C0);
    final boolean refinable = DataPrecision.isRefinable(equation, x);
    final IAST ast = F.ternaryAST3(S.NSolve,
        F.List(refinable ? DataPrecision.toMachineNumbers(equation) : equation,
            F.LessEqual(lower, x), F.LessEqual(x, upper)),
        x, S.Reals);
    final IExpr roots = DataPrecision.withMachineNumbers(equation, engine, () -> {
      final IExpr all = completeRealSolutions(
          SolveOptions.of(SolveOptions.NSOLVE_KEYS, SolveOptions.NSOLVE_DEFAULTS), ast, engine);
      return all.isPresent() && all != S.$Failed ? all : rootsInBoundedInterval(ast, engine);
    });
    return refinable ? DataPrecision.refineSolutions(equation, x, roots, engine) : roots;
  }

  /** Whether every part of the equations is real for the solution. */
  private static boolean isRealAt(IExpr system, IAST solution) {
    return (system.isList() || system.isAnd() ? (IAST) system : F.list(system))
        .forAll(equation -> equation.argSize() != 2 //
            || Double.isFinite(F.subst(equation.first(), solution).evalfNaN())
                && Double.isFinite(F.subst(equation.second(), solution).evalfNaN()));
  }

  private static final int EXACT_SOLUTION_MILLIS = 5000;

  /**
   * The real solutions of an exact transcendental equation in one variable from its exact
   * solutions. The numerical solver inverts a function by its principal inverse only, which gives
   * one of the two real solutions of <code>Cosh(x)==2</code>.
   *
   * @param periodic <code>true</code> for an equation with a circular function: its solutions are
   *        families <code>x0+T*C(1)</code> for all integers <code>C(1)</code>
   * @return {@link F#NIL} if the equation is another one or isn't solved exactly by finitely many
   *         real numbers
   */
  private static @AllowNIL IExpr realRootsOfExactSolution(SolveOptions options, IAST ast,
      boolean periodic, EvalEngine engine) {
    if (ast.argSize() != 3 || ast.arg3() != S.Reals || !periodic
        && !(options.maxRoots().isInfinity() || options.maxRoots().isAutomatic())) {
      return F.NIL;
    }
    IAST variables = ast.arg2().makeList();
    if (variables.argSize() != 1 || !variables.arg1().isVariable()) {
      return F.NIL;
    }
    IExpr x = variables.arg1();
    IExpr system =
        periodic ? engine.evaluate(F.Rationalize(ast.arg1(), F.C0)) : ast.arg1();
    IExpr equation = system.isList() || system.isAnd() ? system.first() : system;
    if (!equation.isEqual() || equation.argSize() != 2 || !system.isFree(IExpr::isInexactNumber, false)
        || (isAlgebraic(equation.first(), x) && isAlgebraic(equation.second(), x))) {
      return F.NIL;
    }
    if (periodic && equation.isFree(f -> f.isAST1()
        && f.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc) && !f.isFree(x, true),
        false)) {
      return F.NIL;
    }
    IExpr solutions =
        TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Solve(system, variables, S.Reals)),
            EXACT_SOLUTION_MILLIS);
    if (!solutions.isListOfLists() || solutions.isEmptyList()) {
      return F.NIL;
    }
    for (IExpr solution : (IAST) solutions) {
      if (!solution.isList1() || !solution.first().isRule()
          || !(solution.first().second().isRealResult()
              || (periodic && isPeriodicFamily(solution.first().second())))) {
        return F.NIL;
      }
    }
    if (periodic && ((IAST) solutions).forAll(s -> !isPeriodicFamily(s.first().second()))) {
      return F.NIL;
    }
    return Solve.sortNumericSolutions(
        Solve.withNumericValues(solutions, value -> engine.evaluate(F.N(value))));
  }

  /** A value for every integer <code>C(1)</code>. */
  private static boolean isPeriodicFamily(IExpr value) {
    return value.isAST(S.ConditionalExpression, 3)
        && value.second().equals(F.Element(F.C(1), S.Integers))
        && F.subst(value.first(), F.C(1), F.C1).isRealResult();
  }

  /**
   * The real roots of one polynomial equation with a few terms and a degree of at least
   * {@link RootsFunctions#SPARSE_DEGREE}, such as <code>x^100000+x==2</code>. They are isolated
   * term by term, whatever the degree.
   *
   * @return {@link F#NIL} if the equation is another one or a root seems to be multiple, or for an
   *         invalid value of the option <code>MaxRoots</code>
   */
  private static @AllowNIL IExpr realRootsOfSparsePolynomial(SolveOptions options,
      IAST ast, EvalEngine engine) {
    if (ast.argSize() != 3 || ast.arg3() != S.Reals) {
      return F.NIL;
    }
    final int maxRoots = maxRoots(options);
    if (maxRoots < 1) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    final IExpr equation = ast.arg1().isList1() ? ast.arg1().first() : ast.arg1();
    if (!variables.isList1() || !variables.arg1().isVariable() || !equation.isEqual()
        || equation.argSize() != 2) {
      return F.NIL;
    }
    final IExpr x = variables.arg1();
    final IExpr difference = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    if (!difference.isPlus() || !((IAST) difference).forAll(term -> !term.isPlus())) {
      return F.NIL;
    }
    final SparseRealRoots.Terms terms = SparseRealRoots.ofLargeDegree(difference, x);
    if (terms == null || terms.size() < 3 || terms.degree() < RootsFunctions.SPARSE_DEGREE
        || terms.zeroMultiplicity() > 1) {
      return F.NIL;
    }
    final List<Apfloat> nonzero = SparseRealRoots.nonzeroRealRoots(terms);
    if (nonzero == null) {
      return F.NIL;
    }
    final TreeSet<Double> roots = new TreeSet<Double>();
    nonzero.forEach(root -> roots.add(root.doubleValue()));
    if (terms.zeroMultiplicity() == 1) {
      roots.add(0.0);
    }
    final IASTAppendable result = F.ListAlloc(roots.size());
    roots.stream().limit(maxRoots)
        .forEach(root -> result.append(F.list(F.Rule(x, F.num(root.doubleValue())))));
    return result;
  }

  /** Whether the solutions are machine numbers. */
  private static boolean isMachineCall(IAST ast, IExpr[] options) {
    final IExpr precision =
        SolveOptions.of(SolveOptions.NSOLVE_KEYS, options).workingPrecision();
    return (precision.isNIL() || precision.isAutomatic() || precision == S.MachinePrecision)
        && !DataPrecision.isRefinable(ast.arg1(), ast.arg2());
  }

  private static final int MAX_INTERVAL_VARIABLES = 4;

  /**
   * Infinitely many real solutions which are families <code>a+b*C(1)</code> with a condition on the
   * integer <code>C(1)</code>: the numbers <code>a</code> and <code>b</code> are evaluated.
   *
   * @return {@link F#NIL} if the exact solutions aren't of this kind
   */
  private static @AllowNIL IExpr numericFamilies(IAST ast, EvalEngine engine) {
    if (!ast.isAST3() || ast.arg3() != S.Reals || !ast.isFree(IExpr::isInexactNumber, true)) {
      return F.NIL;
    }
    final IExpr solutions = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.ternaryAST3(S.Solve, ast.arg1(), ast.arg2(), S.Reals)), FAMILIES_MILLIS);
    if (!solutions.isListOfLists() || solutions.isFree(S.C, true)
        || !((IAST) solutions).forAll(s -> s.isNonEmptyList()
            && s.argSize() == ast.arg2().makeList().argSize()
            && ((IAST) s).forAll(rule -> rule.isRule()))) {
      return F.NIL;
    }
    return withNumericCoefficients((IAST) solutions, engine);
  }

  /**
   * The real solutions of <code>c*BesselJ(n, a*x+b)==0</code> with an integer <code>n</code>: the
   * positive zeros <code>BesselJZero(n,k)</code>, the opposite numbers, and <code>0</code> if
   * <code>n</code> isn't <code>0</code>.
   */
  private static @AllowNIL IExpr besselFamilies(IAST ast, EvalEngine engine) {
    if (!ast.isAST3() || ast.arg3() != S.Reals) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    final IAST system = ast.arg1().makeList();
    if (variables.argSize() != 1 || system.argSize() != 1 || !system.arg1().isAST(S.Equal, 3)) {
      return F.NIL;
    }
    final IExpr x = variables.arg1();
    final IExpr f =
        engine.evaluate(F.Subtract(system.arg1().first(), system.arg1().second()));
    final IAST factors = (f.isTimes() ? (IAST) f : F.Times(f)).select(y -> !y.isFree(x));
    if (factors.argSize() != 1 || !factors.arg1().isAST(S.BesselJ, 3)) {
      return F.NIL;
    }
    final IExpr order = factors.arg1().first();
    final IExpr argument = factors.arg1().second();
    final IExpr slope = engine.evaluate(F.D(argument, x));
    final IExpr shift = engine.evaluate(F.subst(argument, x, F.C0));
    if (!order.isInteger() || !slope.isFree(x) || !slope.isRealResult() || !shift.isRealResult()
        || slope.isPossibleZero(true)) {
      return F.NIL;
    }
    final IExpr zero = F.binaryAST2(S.BesselJZero, order.abs(), F.C(1));
    final IExpr condition =
        F.And(F.Element(F.C(1), S.Integers), F.GreaterEqual(F.C(1), F.C1));
    final IASTAppendable result = F.ListAlloc(3);
    // the order stays an exact number
    final ISymbol z = F.Dummy("z");
    for (IExpr argumentAtZero : new IExpr[] {z.negate(), z}) {
      final IExpr root = engine.evalN(
          engine.evaluate(F.Expand(F.Divide(F.Subtract(argumentAtZero, shift), slope))));
      result.append(
          F.list(F.Rule(x, F.ConditionalExpression(F.subst(root, z, zero), condition))));
    }
    if (!order.isZero()) {
      result.append(F.list(F.Rule(x, engine.evalN(F.Divide(shift.negate(), slope)))));
    }
    return result;
  }

  /** The bounds of the parts of the real line in {@link #withRootsOnRealLine}. */
  private static final int[] SEARCH_BOUNDS = {10, 30, 100, 300, 1000};

  /** The largest number of roots in the search; more are usually infinitely many. */
  private static final int MAX_SEARCH_ROOTS = 100;

  private static final long SEARCH_MILLIS = 3000L;

  /**
   * The real solutions of one transcendental equation with a function like <code>AiryAi</code>, for
   * which {@link IntervalRoots} has no bounds. The general methods find one solution from their
   * start points, so the sign changes in larger and larger parts of the real line are searched,
   * too.
   *
   * @param general the solutions of the general methods
   * @return the solutions of <code>general</code>, if the search gives no further one, or if the
   *         number of solutions grows with each part
   */
  private static @AllowNIL IExpr withRootsOnRealLine(SolveOptions options, IAST ast,
      Supplier<IExpr> general, EvalEngine engine) {
    if (!ast.isAST3() || ast.arg3() != S.Reals || ast.arg2().makeList().argSize() != 1
        || !(options.maxRoots().isInfinity() || options.maxRoots().isAutomatic())
        || !ast.arg1().isFree(NSolve::isPiecewiseConstant, true)) {
      return general.get();
    }
    final IExpr x = ast.arg2().makeList().arg1();
    final IAST system = ast.arg1().isAnd() ? (IAST) ast.arg1() : ast.arg1().makeList();
    if (isNearIdentity(system, x)) {
      // no interval without a root is found
      return general.get();
    }
    final IExpr searched = TimeLimits.callOrNil(engine, () -> engine.withQuietMode(() -> {
      final boolean onlyPositive = !isRealForNegativeNumbers(system, x);
      IExpr last = F.NIL;
      for (int bound : SEARCH_BOUNDS) {
        final IASTAppendable part = F.ListAlloc();
        part.appendArgs(system);
        part.append(F.LessEqual(onlyPositive ? F.C0 : F.ZZ(-bound), x));
        part.append(F.LessEqual(x, F.ZZ(bound)));
        final IExpr roots = rootsInBoundedInterval(ast.setAtCopy(1, part), engine);
        if (!roots.isList() || roots.argSize() > MAX_SEARCH_ROOTS) {
          return F.NIL;
        }
        if (bound > SEARCH_BOUNDS[1] && roots.argSize() == last.argSize()) {
          return roots;
        }
        last = roots;
      }
      return F.NIL;
    }), SEARCH_MILLIS);
    if (searched.isNIL() || searched.argSize() == 0) {
      return general.get();
    }
    final IExpr others = engine.withQuietMode(general);
    if (others.isListOfLists() && (!((IAST) others).forAll(s -> s.isList1() && s.first().isRule()
        && s.first().second().isReal() && ((IAST) searched).exists(root -> isNear(root, s)))
        || others.argSize() >= searched.argSize())) {
      return others;
    }
    // The set of solutions may not be complete: a bounded part of the real line was searched.
    Errors.printMessage(S.Solve, "incr", F.CEmptyList, engine);
    return searched;
  }

  /**
   * Whether the sides of every equation have the same value at a few points, as in
   * <code>2.25*Cos(x)^2+2.25*Sin(x)^2==2.25</code>.
   */
  private static boolean isNearIdentity(IAST system, IExpr x) {
    for (double point : new double[] {0.3, -1.7, 2.9, 4.6}) {
      final IAST solution = F.list(F.Rule(x, F.num(point)));
      if (!system.forAll(equation -> equation.isEqual() && equation.argSize() == 2
          && isSameValue(F.subst(equation.first(), solution).evalfNaN(),
              F.subst(equation.second(), solution).evalfNaN()))) {
        return false;
      }
    }
    return true;
  }

  /** Whether two numbers differ by rounding errors only. */
  private static boolean isSameValue(double a, double b) {
    return Math.abs(a - b) <= 1.0e-13 * Math.max(1.0, Math.abs(a));
  }

  /** Whether the sides of the equations have a real value at one of a few negative numbers. */
  private static boolean isRealForNegativeNumbers(IAST system, IExpr x) {
    for (double point : new double[] {-0.3, -1.7, -4.1, -8.9}) {
      if (isRealAt(system.select(term -> term.isEqual()), F.list(F.Rule(x, F.num(point))))) {
        return true;
      }
    }
    return false;
  }

  /** Whether two solutions of one variable are the same root, one from a less accurate search. */
  private static boolean isNear(IExpr first, IExpr second) {
    final double a = first.first().second().evalfNaN();
    final double b = second.first().second().evalfNaN();
    return Math.abs(a - b) <= 1.0e-6 * Math.max(1.0, Math.abs(b));
  }

  /** A function which is constant, and may be zero, in whole intervals. */
  private static boolean isPiecewiseConstant(IExpr expr) {
    return expr.isAST(S.Piecewise) || expr.isFunctionID(ID.Floor, ID.Ceiling, ID.Round,
        ID.IntegerPart, ID.UnitStep, ID.HeavisideTheta, ID.Sign, ID.Boole, ID.Max, ID.Min, ID.Ramp,
        ID.Clip, ID.If, ID.Which, ID.UnitBox, ID.UnitTriangle);
  }

  /** The families <code>a+b*C(1)</code> with machine numbers <code>a</code> and <code>b</code>. */
  static IAST withNumericCoefficients(IAST solutions, EvalEngine engine) {
    return solutions.map(solution -> ((IAST) solution).map(rule -> {
      final IExpr value = rule.second();
      final boolean conditional = value.isAST(S.ConditionalExpression, 3);
      final Map<IExpr, IExpr> integers = new LinkedHashMap<IExpr, IExpr>();
      final IExpr function = F.subst(conditional ? value.first() : value,
          e -> e.isAST(S.C, 2) ? integers.computeIfAbsent(e, c -> F.Dummy("c")) : F.NIL);
      IExpr numeric = engine.evalN(engine.evaluate(F.Expand(function)));
      for (Map.Entry<IExpr, IExpr> c : integers.entrySet()) {
        numeric = F.subst(numeric, c.getValue(), c.getKey());
      }
      return F.Rule(rule.first(),
          conditional ? F.ConditionalExpression(numeric, value.second()) : numeric);
    }, 1), 1);
  }

  /**
   * All real solutions of as many transcendental equations as variables, like
   * <code>NSolve(Sin(x)==x/10, x, Reals)</code>, by {@link IntervalRoots}.
   *
   * @return {@link F#NIL} for other systems or if a solution isn't proved, and {@link S#$Failed}
   *         if there are too many solutions for a list
   */
  private static @AllowNIL IExpr completeRealSolutions(SolveOptions options, IAST ast,
      EvalEngine engine) {
    return completeRealSolutions(options, ast, false, engine);
  }

  /** @param realPart search the real solutions of a system without the domain {@link S#Reals} */
  private static @AllowNIL IExpr completeRealSolutions(SolveOptions options, IAST ast,
      boolean realPart, EvalEngine engine) {
    if (ast.argSize() < 2 || ast.argSize() > 3
        || (ast.argSize() == 3 && ast.arg3() != S.Reals && !realPart)
        || !(options.maxRoots().isInfinity() || options.maxRoots().isAutomatic())) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    if (variables.isEmpty() || variables.argSize() > MAX_INTERVAL_VARIABLES
        || !variables.forAll(v -> v.isVariable() && !v.isBuiltInSymbol())) {
      return F.NIL;
    }
    final IExpr system = ast.arg1();
    final IASTAppendable functions = F.ListAlloc(variables.argSize());
    final IASTAppendable conditions = F.ListAlloc();
    // the expressions which aren't zero at a solution
    final IASTAppendable denominators = F.ListAlloc();
    for (IExpr term : system.isList() || system.isAnd() ? (IAST) system : F.list(system)) {
      if (term.isAST(S.Equal, 3)) {
        functions.append(engine.evaluate(F.Subtract(term.first(), term.second())));
      } else if (term.isAST(S.Unequal, 3)) {
        denominators.append(engine.evaluate(F.Subtract(term.first(), term.second())));
      } else if (SolveConditions.isOrdering(term)) {
        final IAST chain = (IAST) term;
        if (chain.isAST(S.Inequality)) {
          for (int i = 1; i + 2 < chain.size(); i += 2) {
            conditions.append(F.binaryAST2(chain.get(i + 1), chain.get(i), chain.get(i + 2)));
          }
        } else {
          for (int i = 1; i + 1 < chain.size(); i++) {
            conditions.append(F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1)));
          }
        }
      } else {
        return F.NIL;
      }
    }
    if (functions.argSize() != variables.argSize()
        || functions.forAll(f -> variables.forAll(v -> isAlgebraic(f, v)))
        || !realPart && ast.argSize() == 2 && !variables
            .forAll(v -> conditions.exists(c -> c.first().equals(v) || c.second().equals(v)))) {
      return F.NIL;
    }
    // a zero of the numerator isn't hidden by a pole
    final IAST numerators = functions.map(f -> numerator(f, variables, denominators, engine), 1);
    final boolean onlyReals = realPart || ast.argSize() > 2;
    List<double[]> roots = null;
    if (onlyReals && variables.argSize() > 1) {
      roots = TimeLimits.call(engine,
          () -> RealSystemRoots.solve(numerators, conditions, variables, engine), INTERVAL_MILLIS,
          () -> null);
    }
    if (roots == null) {
      roots = TimeLimits.call(engine,
          () -> IntervalRoots.solve(numerators, conditions, variables, onlyReals, engine),
          INTERVAL_MILLIS, () -> null);
    }
    if (roots == null) {
      return F.NIL;
    }
    if (roots == IntervalRoots.TOO_MANY) {
      return S.$Failed;
    }
    final IASTAppendable result = F.ListAlloc(roots.size());
    for (double[] root : roots) {
      final IASTAppendable solution = F.ListAlloc(root.length);
      for (int i = 0; i < root.length; i++) {
        solution.append(F.Rule(variables.get(i + 1), F.num(root[i])));
      }
      if (denominators.forAll(d -> !isZeroNear(d, variables, root))) {
        result.append(solution);
      }
    }
    return result;
  }

  /**
   * Whether the function is zero at the point up to the rounding error of the point:
   * <code>Sin(x)</code> isn't less than <code>10^(-13)</code> at the machine number next to
   * <code>1000*Pi</code>.
   */
  private static boolean isZeroNear(IExpr function, IAST variables, double[] point) {
    final double value = valueAt(function, variables, point);
    if (Math.abs(value) < 1.0e-13) {
      return true;
    }
    // the change of the function within the error of the point
    double change = 0.0;
    for (int i = 0; i < point.length; i++) {
      final double error = POINT_ERROR * Math.abs(point[i]);
      double largest = 0.0;
      for (int sign = -1; sign <= 1; sign += 2) {
        final double[] moved = point.clone();
        moved[i] += sign * error;
        final double difference = Math.abs(valueAt(function, variables, moved) - value);
        if (difference > largest) {
          largest = difference;
        }
      }
      change += largest;
    }
    return Math.abs(value) <= change;
  }

  private static double valueAt(IExpr function, IAST variables, double[] point) {
    return F.subst(function, e -> {
      final int position = variables.indexOf(e);
      return position > 0 ? F.num(point[position - 1]) : F.NIL;
    }).evalfNaN();
  }

  /** The relative error of a solution which is found in machine numbers. */
  private static final double POINT_ERROR = 1.0e-14;

  /**
   * The numerator of a function in which <code>Tan, Cot, Sec, Csc</code> are written with
   * <code>Sin</code> and <code>Cos</code>.
   *
   * @param denominators receives the denominator if it depends on the variables
   */
  private static IExpr numerator(IExpr f, IAST variables, IASTAppendable denominators,
      EvalEngine engine) {
    final java.util.Map<IExpr, IExpr> circular = new java.util.LinkedHashMap<IExpr, IExpr>();
    final java.util.function.Function<IExpr, IExpr> symbol =
        g -> circular.computeIfAbsent(g, x -> F.Dummy(EvalEngine.uniqueName("circular$")));
    final IExpr rational = F.subst(f, g -> {
      if (!g.isAST1()) {
        return F.NIL;
      }
      final IExpr sin = F.Sin(g.first());
      final IExpr cos = F.Cos(g.first());
      switch (((IAST) g).headID()) {
        case ID.Sin:
        case ID.Cos:
          return symbol.apply(g);
        case ID.Tan:
          return F.Divide(symbol.apply(sin), symbol.apply(cos));
        case ID.Cot:
          return F.Divide(symbol.apply(cos), symbol.apply(sin));
        case ID.Sec:
          return F.Power(symbol.apply(cos), F.CN1);
        case ID.Csc:
          return F.Power(symbol.apply(sin), F.CN1);
        default:
          return F.NIL;
      }
    });
    if (rational.isFree(g -> g.isPower() && g.exponent().isInteger() && g.exponent().isNegative()
        && !g.base().isNumericFunction(true), false)) {
      return f;
    }
    final IExpr fraction = engine.evalQuiet(F.Together(rational));
    IExpr numerator = engine.evalQuiet(F.Numerator(fraction));
    IExpr denominator = engine.evalQuiet(F.Denominator(fraction));
    for (java.util.Map.Entry<IExpr, IExpr> entry : circular.entrySet()) {
      numerator = F.subst(numerator, entry.getValue(), entry.getKey());
      denominator = F.subst(denominator, entry.getValue(), entry.getKey());
    }
    if (denominator.isFree(x -> variables.contains(x), true)) {
      return f;
    }
    denominators.append(denominator);
    return numerator;
  }

  private static final int INTERVAL_MILLIS = 4000;

  /**
   * Test if a call with an exponent beyond the range of an <code>int</code>, for which no solution
   * was found, has none: if one of the equations has no real root over {@link S#Reals}, or if the
   * other equations determine all variables, whose values the solver has tested then.
   */
  private static boolean isProvedEmpty(IAST ast, EvalEngine engine) {
    final IAST variables = ast.arg2().makeList();
    final IExpr system = ast.arg1();
    final IAST equations = system.isList() || system.isAnd() ? (IAST) system : F.list(system);
    if (ast.argSize() == 3 && ast.arg3() == S.Reals && variables.isList1()
        && equations.exists(eq -> hasNoRealRoot(eq, variables.arg1(), engine))) {
      return true;
    }
    final IAST others =
        equations.removeIf(eq -> SparsePolynomials.hasExponentOutOfRange(eq, variables));
    if (others.isEmpty()) {
      return false;
    }
    final IExpr solutions = engine.evalQuiet(ast.setAtCopy(1, others.setAtCopy(0, S.List)));
    return solutions.isEmptyList() || (solutions.isListOfLists()
        && ((IAST) solutions).forAll(solution -> solution.argSize() == variables.argSize()
            && ((IAST) solution).forAll(rule -> rule.isRuleAST() && rule.second().isNumber())));
  }

  /** Test if a polynomial equation with a few terms and rational coefficients has no real root. */
  private static boolean hasNoRealRoot(IExpr equation, IExpr x, EvalEngine engine) {
    if (!equation.isEqual() || equation.argSize() != 2 || !x.isVariable()) {
      return false;
    }
    final IExpr difference = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    final SparseRealRoots.Terms terms = SparseRealRoots.ofLargeDegree(difference, x);
    if (terms != null) {
      final List<Apfloat> nonzero = SparseRealRoots.nonzeroRealRoots(terms);
      return nonzero != null && nonzero.isEmpty() && terms.zeroMultiplicity() == 0;
    }
    if (!difference.isPlus() || !difference.first().isRational()) {
      return false;
    }
    // even powers with the sign of the constant
    final boolean negative = difference.first().isNegative();
    return ((IAST) difference).forAll(term -> {
      final boolean scaled = term.isTimes2() && term.first().isRational();
      final IExpr power = scaled ? term.second() : term;
      return term.isRational() ? term.isNegative() == negative
          : power.isPower() && power.base().equals(x) && power.exponent().isEvenResult()
              && power.exponent().isPositive()
              && (scaled && term.first().isNegative()) == negative;
    });
  }

  /**
   * A system in which unknowns occur only as <code>Cos(v)</code> and
   * <code>Sin(v)</code> is polynomial in these cosines and sines. Each pair is solved for as two
   * unknowns with <code>c^2+s^2==1</code>, and every solution is mapped back to the principal angle
   * of <code>v</code>, so that the result lists all solutions modulo <code>2*Pi</code>.
   *
   * @return the solutions; {@link S#$Failed} if two or more angles have a continuum of solutions,
   *         which no list of single points describes; or {@link F#NIL} if the system isn't of this
   *         kind or its solutions aren't finitely many numbers
   */
  private static @AllowNIL IExpr solveTrigonometricSystem(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2 || ast.argSize() > 3 || (ast.argSize() == 3 && ast.arg3() != S.Reals)) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    if (variables.argSize() < 1 || !variables.forAll(x -> x.isSymbol())) {
      return F.NIL;
    }
    IExpr system = ast.arg1().isEqual() ? F.list(ast.arg1()) : ast.arg1();
    if (!system.isList() && !system.isAnd()) {
      return F.NIL;
    }
    if (!((IAST) system).forAll(x -> x.isEqual() && x.argSize() == 2)) {
      return F.NIL;
    }
    IAST equations = (IAST) system;
    final int n = variables.argSize();
    final IExpr[] cos = new IExpr[n];
    final IExpr[] sin = new IExpr[n];
    IASTAppendable rules = F.ListAlloc();
    IASTAppendable unknowns = F.ListAlloc();
    IASTAppendable polynomials = F.ListAlloc();
    int angles = 0;
    for (int i = 0; i < n; i++) {
      final IExpr v = variables.get(i + 1);
      final IExpr cosV = F.Cos(v);
      final IExpr sinV = F.Sin(v);
      if (equations.has(x -> x.equals(cosV) || x.equals(sinV), false)) {
        angles++;
        cos[i] = F.Dummy("NSolve$c" + i);
        sin[i] = F.Dummy("NSolve$s" + i);
        rules.append(F.Rule(cosV, cos[i]));
        rules.append(F.Rule(sinV, sin[i]));
        unknowns.append(cos[i]);
        unknowns.append(sin[i]);
        polynomials.append(F.Equal(F.Plus(F.Sqr(cos[i]), F.Sqr(sin[i])), F.C1));
      } else {
        unknowns.append(v);
      }
    }
    if (angles < 1) {
      return F.NIL;
    }
    for (IExpr equation : equations) {
      IExpr substituted = F.subst(equation, rules);
      // an angle which occurs outside of its cosine and sine leaves a transcendental equation
      for (int i = 0; i < n; i++) {
        if (cos[i] != null && !substituted.isFree(variables.get(i + 1))) {
          return F.NIL;
        }
      }
      IExpr difference = engine.evaluate(F.Subtract(substituted.first(), substituted.second()));
      if (!difference.isPolynomial(unknowns)) {
        return F.NIL;
      }
      polynomials.append(substituted);
    }
    IAST call = ast.argSize() == 3 ? F.ternaryAST3(S.NSolve, polynomials, unknowns, S.Reals)
        : F.binaryAST2(S.NSolve, polynomials, unknowns);
    IExpr solutions = engine.evalQuiet(call);
    if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
      return F.NIL;
    }
    if (angles > 1 && ((IAST) solutions)
        .exists(solution -> hasFreeAngle((IAST) solution, cos, sin))) {
      return S.$Failed;
    }
    IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : (IAST) solutions) {
      if (solution.argSize() != unknowns.argSize()
          || !((IAST) solution).forAll(r -> r.isRuleAST() && r.second().isNumber())) {
        // a family of solutions isn't a finite list of angles
        return F.NIL;
      }
      IASTAppendable mapped = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        final IExpr v = variables.get(i + 1);
        if (cos[i] == null) {
          mapped.append(F.Rule(v, v.replaceAll((IAST) solution).orElse(v)));
          continue;
        }
        IExpr c = cos[i].replaceAll((IAST) solution).orElse(cos[i]);
        IExpr s = sin[i].replaceAll((IAST) solution).orElse(sin[i]);
        mapped.append(F.Rule(v, angle((INumber) c, (INumber) s)));
      }
      if (!result.exists(other -> sameSolution((IAST) other, mapped))) {
        result.append(mapped);
      }
    }
    return Solve.sortNumericSolutions(result);
  }

  /** Whether the solution leaves the cosine or the sine of an angle undetermined. */
  private static boolean hasFreeAngle(IAST solution, IExpr[] cos, IExpr[] sin) {
    for (int i = 0; i < cos.length; i++) {
      final IExpr c = cos[i];
      final IExpr s = sin[i];
      if (c != null && (!solution.exists(r -> r.isRuleAST() && r.first().equals(c))
          || !solution.exists(r -> r.isRuleAST() && r.first().equals(s)))) {
        return true;
      }
    }
    return false;
  }

  /** The principal angle with the cosine <code>c</code> and the sine <code>s</code>. */
  private static IExpr angle(INumber c, INumber s) {
    final double cRe = c.reDoubleValue();
    final double cIm = c.imDoubleValue();
    final double sRe = s.reDoubleValue();
    final double sIm = s.imDoubleValue();
    if (Math.abs(cIm) <= NOISE * Math.max(1.0, Math.abs(cRe))
        && Math.abs(sIm) <= NOISE * Math.max(1.0, Math.abs(sRe))) {
      // a sine which is zero up to rounding errors mustn't decide between Pi and -Pi
      final double sine = Math.abs(sRe) <= NOISE ? 0.0 : sRe;
      return F.num(Math.atan2(sine, cRe));
    }
    // E^(I*x) = c+I*s and E^(-I*x) = c-I*s have the product 1: the logarithm of the one of the
    // larger modulus loses no digits by cancellation
    final double plusRe = cRe - sIm;
    final double plusIm = cIm + sRe;
    final double minusRe = cRe + sIm;
    final double minusIm = cIm - sRe;
    final double plus = Math.hypot(plusRe, plusIm);
    final double minus = Math.hypot(minusRe, minusIm);
    double re = plus >= minus ? Math.atan2(plusIm, plusRe) : -Math.atan2(minusIm, minusRe);
    final double im = plus >= minus ? -Math.log(plus) : Math.log(minus);
    if (re <= NOISE - Math.PI) {
      // the real part of the principal angle lies in (-Pi, Pi]
      re = Math.PI;
    }
    // adding 0.0 turns -0.0 into 0.0
    return F.complexNum(re + 0.0, im);
  }

  /**
   * The list <code>{equation, variable}</code> of a call for one equation and one symbol.
   *
   * @return {@link F#NIL} for any other call
   */
  private static IAST equationAndVariable(IAST ast) {
    if (ast.argSize() != 2) {
      return F.NIL;
    }
    final IExpr variable = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    final IExpr equation = ast.arg1().isList1() ? ast.arg1().first() : ast.arg1();
    return variable.isSymbol() ? F.list(equation, variable) : F.NIL;
  }

  /**
   * An equation with an interpolating function of the variable is inverted numerically. Newton's
   * method is started from the fixed {@link #INVERSE_START_VALUES} in turn, and the first root it
   * converges to inside the domain of the function is the result - which isn't necessarily the
   * first root there. If it converges to none of them, the result is the first root in the domain,
   * else a root of the extrapolated outer polynomial pieces: the first one Newton's method
   * converged to, or the nearest one to the left or else to the right of the domain. Without any
   * root, an equation <code>f(x) == c</code> is solved by <code>InverseFunction(f, 1, 1)(c)</code>.
   * It is reported as the use of an inverse function.
   *
   * @param ast the <code>Solve(...)</code> or <code>NSolve(...)</code> call
   * @return {@link F#NIL} if the call isn't of this kind or the function has no real domain
   */
  static IExpr firstRootOfInterpolatingFunction(IAST ast, EvalEngine engine) {
    final IAST equationAndVariable = equationAndVariable(ast);
    if (equationAndVariable.isNIL() || !equationAndVariable.first().isEqual()
        || equationAndVariable.first().argSize() != 2) {
      return F.NIL;
    }
    final IExpr equation = equationAndVariable.first();
    final IExpr variable = equationAndVariable.second();
    final IExpr[] interpolation = {F.NIL};
    IExpr f = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    f.has(x -> {
      if (x.isAST1() && x.head() instanceof InterpolatingFunctionExpr
          && x.first().equals(variable)) {
        interpolation[0] = x.head();
      }
      return interpolation[0].isPresent();
    }, false);
    if (interpolation[0].isNIL()) {
      return F.NIL;
    }
    IExpr domain = engine.evaluate(F.unaryAST1(interpolation[0], F.$str("Domain")));
    if (!domain.isList1() || !domain.first().isList2()) {
      return F.NIL;
    }
    final double lower = domain.first().first().evalfNaN();
    final double upper = domain.first().second().evalfNaN();
    if (!(lower < upper)) {
      return F.NIL;
    }
    UnaryNumerical function = new UnaryNumerical(f, (ISymbol) variable, Double.NaN, engine);
    Errors.printIfunMessage(ast.topHead());
    double root = Double.NaN;
    double extrapolatedRoot = Double.NaN;
    for (double start : INVERSE_START_VALUES) {
      final double newtonRoot = newtonRoot(f, (ISymbol) variable, function, start, engine);
      if (lower <= newtonRoot && newtonRoot <= upper) {
        root = newtonRoot;
        break;
      }
      if (Double.isNaN(extrapolatedRoot)) {
        extrapolatedRoot = newtonRoot;
      }
    }
    if (Double.isNaN(root)) {
      TreeSet<Double> roots = new TreeSet<Double>();
      rootsInInterval(function, lower, upper, true, true, INTERVAL_SAMPLES, roots);
      if (!roots.isEmpty()) {
        root = roots.first().doubleValue();
      } else if (!Double.isNaN(extrapolatedRoot)) {
        root = extrapolatedRoot;
      } else {
        root = rootBesideDomain(function, lower, upper, engine);
      }
    }
    if (Double.isNaN(root)) {
      // without a root the solution is left as the inverse function at the right-hand side
      IExpr inverse = inverseAtRightHandSide(equation, variable, interpolation[0]);
      return inverse.isPresent() ? F.list(F.list(F.Rule(variable, inverse))) : F.CEmptyList;
    }
    return F.list(F.list(F.Rule(variable, F.num(root))));
  }

  /**
   * <code>InverseFunction(f, 1, 1)(c)</code> for an equation <code>f(x) == c</code> or
   * <code>c == f(x)</code> whose other side <code>c</code> is free of <code>x</code>.
   *
   * @return {@link F#NIL} if the equation isn't of this form
   */
  private static IExpr inverseAtRightHandSide(IExpr equation, IExpr variable,
      IExpr interpolation) {
    IExpr call = F.unaryAST1(interpolation, variable);
    IExpr value;
    if (equation.first().equals(call) && equation.second().isFree(variable)) {
      value = equation.second();
    } else if (equation.second().equals(call) && equation.first().isFree(variable)) {
      value = equation.first();
    } else {
      return F.NIL;
    }
    return F.unaryAST1(F.ternaryAST3(S.InverseFunction, interpolation, F.C1, F.C1), value);
  }

  /**
   * The start values of Newton's method which inverts an interpolating function numerically, tried
   * in this order. They are fixed numbers independent of the domain of the function.
   */
  private static final double[] INVERSE_START_VALUES = {0.365626, -0.523097};

  /** The largest residual of a converged root, relative to the size of the function values. */
  private static final double INVERSE_RESIDUAL_TOLERANCE = 1.0e-8;

  /**
   * The root which <code>FindRoot</code> converges to from <code>start</code>.
   *
   * @param f the function <code>lhs - rhs</code> of the equation
   * @param function <code>f</code> as a numerical function of <code>variable</code>
   * @return <code>NaN</code> if the iteration fails or stops at a point which isn't a root
   */
  private static double newtonRoot(IExpr f, ISymbol variable, UnaryNumerical function,
      double start, EvalEngine engine) {
    IExpr result = FindRoot.rootsOnly(
        () -> engine.evalQuiet(F.FindRoot(F.Equal(f, F.C0), F.list(variable, F.num(start)))));
    if (!result.isList1() || !result.first().isRuleAST() || !result.first().first().equals(variable)
        || !result.first().second().isReal()) {
      return Double.NaN;
    }
    final double root = result.first().second().evalf();
    final double residual = function.value(root);
    final double scale = 1.0 + Math.abs(function.value(start));
    return Double.isFinite(root) && Math.abs(residual) <= INVERSE_RESIDUAL_TOLERANCE * scale ? root
        : Double.NaN;
  }

  /** How many widths of the domain {@link #rootBesideDomain} looks beside the domain. */
  private static final int MAX_EXTRAPOLATED_WIDTHS = 64;

  /**
   * The nearest root of the extrapolated <code>function</code> beside the domain: the search range
   * is doubled until the left or the right of the domain has a root, the left one first.
   *
   * @return <code>NaN</code> if there is no root in the largest range
   */
  private static double rootBesideDomain(UnaryNumerical function, double lower, double upper,
      EvalEngine engine) {
    final double width = upper - lower;
    final boolean quiet = engine.isQuietMode();
    engine.setQuietMode(true);
    try {
      for (int widths = 1; widths <= MAX_EXTRAPOLATED_WIDTHS; widths *= 2) {
        TreeSet<Double> roots = new TreeSet<Double>();
        rootsInInterval(function, lower - widths * width, lower, false, false, INTERVAL_SAMPLES,
            roots);
        if (!roots.isEmpty()) {
          return roots.last().doubleValue();
        }
        rootsInInterval(function, upper, upper + widths * width, false, false, INTERVAL_SAMPLES,
            roots);
        if (!roots.isEmpty()) {
          return roots.first().doubleValue();
        }
      }
    } finally {
      engine.setQuietMode(quiet);
    }
    return Double.NaN;
  }

  /**
   * The polynomial <code>lhs - rhs</code> of a call for one equation in one symbol, with exact
   * real coefficients, and the symbol.
   *
   * @return <code>{polynomial, variable}</code>, or {@link F#NIL} if the call isn't of this kind or
   *         asks for a number of roots
   */
  private static @AllowNIL IAST exactPolynomial(SolveOptions options, IAST ast,
      EvalEngine engine) {
    final IAST equationAndVariable = equationAndVariable(ast);
    if (equationAndVariable.isNIL()
        || !(options.maxRoots().isInfinity() || options.maxRoots().isAutomatic())) {
      return F.NIL;
    }
    final IExpr equation = equationAndVariable.first();
    final IExpr variable = equationAndVariable.second();
    final IExpr polynomial = equation.isEqual() && equation.argSize() == 2
        ? engine.evaluate(F.Subtract(equation.first(), equation.second()))
        : equation;
    if (polynomial.isFree(variable) || !polynomial.isPolynomial(F.list(variable))
        || !polynomial.isPolynomialOfMaxDegree(variable, Short.MAX_VALUE)
        || !new VariablesSet(polynomial).getVarList().equals(F.list(variable))
        || polynomial.has(x -> x.isInexactNumber() || x.isComplex(), false)) {
      return F.NIL;
    }
    return F.list(polynomial, variable);
  }

  /**
   * A polynomial in one variable with rational coefficients and a repeated factor: the factors of
   * its square free decomposition are solved on their own, because a numerical root finder gets a
   * root of a higher multiplicity only up to some digits, and every root is repeated by the
   * exponent of its factor.
   *
   * @return the sorted solutions, or {@link F#NIL} if the equations aren't of this kind
   */
  private static IExpr solveSquareFreeFactors(SolveOptions options, IAST ast, long precision,
      EvalEngine engine) {
    final IAST polynomialAndVariable = exactPolynomial(options, ast, engine);
    if (polynomialAndVariable.isNIL()) {
      return F.NIL;
    }
    final IExpr polynomial = polynomialAndVariable.first();
    final IExpr variable = polynomialAndVariable.second();
    IExpr factors = engine.evalQuiet(F.FactorSquareFreeList(polynomial));
    if (!factors.isListOfLists()
        || ((IAST) factors).forAll(factor -> factor.isList2() && factor.second().isOne())) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc();
    for (IExpr factor : (IAST) factors) {
      final int multiplicity = factor.second().toIntDefault();
      if (!factor.isList2() || multiplicity <= 0) {
        return F.NIL;
      }
      if (factor.first().isFree(variable)) {
        continue;
      }
      IExpr roots = solveNumeric(options, F.binaryAST2(S.NSolve, F.Equal(factor.first(), F.C0),
          ast.arg2()), precision, engine);
      if (!roots.isListOfLists()) {
        return F.NIL;
      }
      for (IExpr root : (IAST) roots) {
        for (int i = 0; i < multiplicity; i++) {
          result.append(root);
        }
      }
    }
    return Solve.sortNumericSolutions(result);
  }

  /** The working precision of the check and of the refinement of the roots of an exact polynomial. */
  private static final long ROOT_PRECISION = 60;

  /** The largest relative Newton step of a machine root which counts as accurate. */
  private static final double ROOT_TOLERANCE = 1.0e-13;

  /** The time limit of the refinement of the roots of an exact polynomial in milliseconds. */
  private static final long REFINEMENT_MILLIS = 5000;

  /**
   * A polynomial in one variable with rational coefficients can be ill-conditioned, like
   * <code>Product(x-k, {k,1,20})</code> expanded: its machine roots are then off in many digits,
   * and a perturbation of a coefficient below machine precision is lost entirely. Each machine root
   * is checked by a Newton step with the coefficients in {@link #ROOT_PRECISION} digits; if one of
   * them is off, all roots are found again by the simultaneous iteration of Aberth and Ehrlich in
   * that precision, started next to the machine roots, and rounded to machine numbers.
   *
   * @param machineRoots the solutions of the machine root finder
   * @return the refined solutions, or {@link F#NIL} if the equation isn't of this kind, all machine
   *         roots are accurate or the iteration doesn't converge
   */
  private static @AllowNIL IExpr accurateExactPolynomialRoots(SolveOptions options, IAST ast,
      IExpr machineRoots, EvalEngine engine) {
    if (!machineRoots.isListOfLists()) {
      return F.NIL;
    }
    final IAST polynomialAndVariable = exactPolynomial(options, ast, engine);
    if (polynomialAndVariable.isNIL()) {
      return F.NIL;
    }
    final IExpr polynomial = polynomialAndVariable.first();
    final IExpr variable = polynomialAndVariable.second();
    final IAST coefficients;
    final IASTAppendable machineValues = F.ListAlloc(machineRoots.argSize());
    try {
      coefficients = new org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing(
          F.list(variable)).create(polynomial).coefficientList();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    for (int i = 1; i < machineRoots.size(); i++) {
      IExpr solution = machineRoots.get(i);
      if (!solution.isList1() || !solution.first().isRuleAST()
          || !solution.first().second().isNumber()) {
        return F.NIL;
      }
      machineValues.append(solution.first().second());
    }
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(ROOT_PRECISION);
    Apcomplex[] roots = refinedRoots(coefficients, machineValues, new boolean[1], engine);
    if (roots == null) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(roots.length);
    for (int i = 0; i < roots.length; i++) {
      final double re = roots[i].real().doubleValue();
      final double im = roots[i].imag().doubleValue();
      final boolean isReal = ApfloatPolynomials.isRealRoot(roots, i, h);
      final IExpr value;
      if (Double.isInfinite(re) || Double.isInfinite(im)) {
        // beyond the range of the machine numbers
        value = isReal ? F.num(roots[i].real().precision(16)) : F.complexNum(roots[i].precision(16));
      } else {
        value = isReal ? F.num(re) : F.complexNum(re, im);
      }
      result.append(F.list(F.Rule(variable, value)));
    }
    // the machine roots may be in the wrong order
    return Solve.sortNumericSolutions(result);
  }

  /**
   * The machine roots <code>machineValues</code> of the square free polynomial with the rational
   * coefficients <code>coefficients</code> (of <code>x^0, x^1, ...</code>), refined if one of
   * them is off, see {@link #refinedRoots(IAST, IAST, boolean[], EvalEngine)}.
   *
   * @return {@link F#NIL} if the machine roots are accurate or can't be refined
   */
  public static @AllowNIL IAST refinedRootValues(IAST coefficients, IAST machineValues,
      EvalEngine engine) {
    Apcomplex[] roots = refinedRoots(coefficients, machineValues, new boolean[1], engine);
    if (roots == null) {
      return F.NIL;
    }
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(ROOT_PRECISION);
    IASTAppendable result = F.ListAlloc(roots.length);
    for (int i = 0; i < roots.length; i++) {
      final double re = roots[i].real().doubleValue();
      final double im = roots[i].imag().doubleValue();
      result.append(
          ApfloatPolynomials.isRealRoot(roots, i, h) ? F.num(re) : F.complexNum(re, im));
    }
    return result;
  }

  /**
   * The roots of the polynomial with the rational coefficients <code>coefficients</code> (of
   * <code>x^0, x^1, ...</code>), found again in {@link #ROOT_PRECISION} digits if one of the
   * machine roots <code>machineValues</code> is off, see
   * {@link #accurateExactPolynomialRoots(SolveOptions, IAST, IExpr, EvalEngine)}. The polynomial
   * must be square free.
   *
   * @param fromStart receives at index 0 whether the roots belong to the machine roots of the same
   *        index
   * @return <code>null</code> if the machine roots are accurate, the coefficients aren't rational or
   *         the iteration doesn't converge
   */
  public static Apcomplex[] refinedRoots(IAST coefficients, IAST machineValues,
      boolean[] fromStart, EvalEngine engine) {
    return refinedRoots(coefficients, machineValues, 0L, fromStart, engine);
  }

  /**
   * @param digits the digits which the roots must have, or <code>0</code> for machine numbers
   */
  private static Apcomplex[] refinedRoots(IAST coefficients, IAST machineValues, long digits,
      boolean[] fromStart, EvalEngine engine) {
    final Apcomplex[] a;
    Apcomplex[] z;
    try {
      final int degree = coefficients.argSize() - 1;
      if (degree < 2) {
        return null;
      }
      a = new Apcomplex[degree + 1];
      for (int i = 1; i < coefficients.size(); i++) {
        // the exact rational coefficients, rounded to the working precision without the engine,
        // whose numeric precision would leak into the rest of the evaluation
        IExpr coefficient = coefficients.get(i);
        if (!coefficient.isRational()) {
          return null;
        }
        IRational q = (IRational) coefficient;
        a[i - 1] = new Apfloat(q.numerator().toBigNumerator(), ROOT_PRECISION)
            .divide(new Apfloat(q.denominator().toBigNumerator(), ROOT_PRECISION));
      }
      if (ApfloatNumbers.isZeroValue(a[degree])) {
        return null;
      }
      // fewer machine roots than the degree lost some: the iteration starts on a circle instead
      z = machineValues.argSize() == degree ? new Apcomplex[degree] : null;
      for (int i = 0; z != null && i < degree; i++) {
        IExpr value = machineValues.get(i + 1);
        if (!value.isNumber()) {
          return null;
        }
        INumber root = (INumber) value;
        if (!Double.isFinite(root.reDoubleValue()) || !Double.isFinite(root.imDoubleValue())) {
          // beyond the range of the machine numbers
          z = null;
          break;
        }
        z[i] = new Apcomplex(new Apfloat(root.reDoubleValue(), ROOT_PRECISION),
            new Apfloat(root.imDoubleValue(), ROOT_PRECISION));
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(ROOT_PRECISION);
    boolean accurate = z != null && digits == 0L;
    for (int i = 0; accurate && i < z.length; i++) {
      final Apcomplex root = z[i];
      Apcomplex[] value = ApfloatPolynomials.valueWithDerivative(a, root, h);
      if (ApfloatNumbers.isZeroValue(value[0])) {
        continue;
      }
      if (ApfloatNumbers.isZeroValue(value[1]) || !(h.abs(h.divide(value[0], value[1]))
          .doubleValue() <= ROOT_TOLERANCE * Math.max(1.0, h.abs(root).doubleValue()))) {
        accurate = false;
        break;
      }
    }
    if (accurate) {
      return null;
    }
    // a polynomial of a high degree whose condition is far beyond the working precision doesn't
    // converge: the machine roots are kept
    final long lost = z == null ? 0L : ApcomplexPolynomialRoots.conditionDigits(a, z, h);
    final long precision = Math.max(ROOT_PRECISION, 2L * Math.max(lost, digits) + 20L);
    // roots which lose more digits than a machine number has are no approximations
    final Apcomplex[] start = 2L * lost + 20L > ROOT_PRECISION ? null : z;
    final FixedPrecisionApfloatHelper helper;
    if (precision > ROOT_PRECISION) {
      helper = new FixedPrecisionApfloatHelper(precision);
      for (int i = 0; i < a.length; i++) {
        final IRational q = (IRational) coefficients.get(i + 1);
        a[i] = new Apfloat(q.numerator().toBigNumerator(), precision)
            .divide(new Apfloat(q.denominator().toBigNumerator(), precision));
      }
    } else {
      helper = h;
    }
    return TimeLimits.call(engine,
        () -> ApcomplexPolynomialRoots.roots(a, start, helper, fromStart, engine::checkTimeLimit),
        digits > 0L ? 4 * REFINEMENT_MILLIS : REFINEMENT_MILLIS, () -> null);
  }

  /**
   * From this degree on the roots of a square free polynomial with rational coefficients are
   * iterated in the working precision, instead of evaluating an exact solution with
   * <code>Root</code> objects.
   */
  private static final int MIN_PRECISE_DEGREE = 20;

  /** The roots of a square free polynomial with rational coefficients to a working precision. */
  private static @AllowNIL IExpr precisePolynomialRoots(SolveOptions options, IAST ast,
      long precision, EvalEngine engine) {
    if (precision > MAX_PRECISE_DIGITS || (ast.argSize() == 3 && ast.arg3() != S.Reals
        && ast.arg3() != S.Complexes)) {
      return F.NIL;
    }
    final IAST polynomialAndVariable = exactPolynomial(options, ast, engine);
    if (polynomialAndVariable.isNIL()) {
      return F.NIL;
    }
    final IExpr variable = polynomialAndVariable.second();
    final IAST coefficients;
    final IAST machineValues;
    try {
      coefficients = new org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing(
          F.list(variable)).create(polynomialAndVariable.first()).coefficientList();
      if (coefficients.argSize() <= MIN_PRECISE_DEGREE || !coefficients.forAll(IExpr::isRational)
          || !variable.isSymbol()) {
        return F.NIL;
      }
      machineValues = RootsFunctions.allNumericRoots(polynomialAndVariable.first(),
          (org.matheclipse.core.interfaces.ISymbol) variable, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    final Apcomplex[] roots = refinedRoots(coefficients, machineValues.orElse(F.CEmptyList),
        precision, new boolean[1], engine);
    if (roots == null) {
      return F.NIL;
    }
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(precision);
    final IASTAppendable result = F.ListAlloc(roots.length);
    for (int i = 0; i < roots.length; i++) {
      if (ApfloatPolynomials.isRealRoot(roots, i, h)) {
        result.append(F.list(F.Rule(variable, F.num(roots[i].real().precision(precision)))));
      } else if (ast.argSize() < 3 || ast.arg3() != S.Reals) {
        result.append(F.list(F.Rule(variable, F.complexNum(roots[i].precision(precision)))));
      }
    }
    return Solve.sortNumericSolutions(result);
  }

  private static final long MAX_PRECISE_DIGITS = 1000L;

  /** The number of start points per variable of {@link #multiStartRealRoots}. */
  private static final int[] GRID_POINTS = {0, 0, 16, 8};

  /**
   * A system of as many equations as variables, two or three of them, whose functions are built
   * from the variables and real numbers by sums, products and powers with rational exponents, one
   * of them a radical.
   *
   * @return the functions <code>lhs - rhs</code> of the equations, or {@link F#NIL} if the system
   *         isn't of this kind
   */
  private static IAST realRadicalSystem(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2 || ast.argSize() > 3 || (ast.argSize() == 3 && ast.arg3() != S.Reals)
        || !ast.arg2().isList()) {
      return F.NIL;
    }
    final IAST variables = (IAST) ast.arg2();
    final int n = variables.argSize();
    if (n < 2 || n >= GRID_POINTS.length || !variables.forAll(x -> x.isSymbol())) {
      return F.NIL;
    }
    IExpr system = ast.arg1();
    if (!system.isList() || system.argSize() != n) {
      return F.NIL;
    }
    IASTAppendable functions = F.ListAlloc(n);
    boolean[] radical = new boolean[1];
    for (IExpr equation : (IAST) system) {
      if (!equation.isEqual()) {
        return F.NIL;
      }
      IExpr function = engine.evaluate(F.Subtract(equation.first(), equation.second()));
      if (!isRadicalExpression(function, variables, radical)) {
        return F.NIL;
      }
      functions.append(function);
    }
    return radical[0] ? functions : F.NIL;
  }

  /**
   * Whether the expression is built from the variables and real numbers by sums, products and
   * powers with rational exponents; <code>radical[0]</code> is set if a variable is under a
   * radical.
   */
  private static boolean isRadicalExpression(IExpr expr, IAST variables, boolean[] radical) {
    if (expr.isReal()) {
      return true;
    }
    if (expr.isSymbol()) {
      return variables.contains(expr);
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(x -> isRadicalExpression(x, variables, radical));
    }
    if (expr.isPower() && expr.exponent().isRational()) {
      if (!expr.exponent().isInteger() && !expr.base().isFree(x -> variables.contains(x), true)) {
        radical[0] = true;
      }
      return isRadicalExpression(expr.base(), variables, radical);
    }
    return false;
  }

  /**
   * The real roots of a system of radical equations by Newton's method from the points of a grid
   * in a box, which is twice as large as the largest number of the system. Each root found is
   * refined until the residuals vanish to machine precision, and the distinct ones are the
   * solutions. The search is a completion for the systems the elimination doesn't solve; a root
   * outside the box may be missed.
   *
   * @param functions the functions of the equations <code>f == 0</code>
   * @return the solutions or {@link F#NIL} if no root is found
   */
  private static IExpr multiStartRealRoots(IAST functions, IAST variables, EvalEngine engine) {
    final int n = variables.argSize();
    final org.matheclipse.core.generic.MultiVariateNumerical[] f =
        new org.matheclipse.core.generic.MultiVariateNumerical[n];
    final org.matheclipse.core.generic.MultiVariateNumerical[][] jacobian =
        new org.matheclipse.core.generic.MultiVariateNumerical[n][n];
    double[] largest = {1.0};
    for (int i = 0; i < n; i++) {
      IExpr function = functions.get(i + 1);
      function.isFree(x -> {
        if (x.isReal()) {
          largest[0] = Math.max(largest[0], Math.abs(x.evalf()));
        }
        return false;
      }, false);
      f[i] = new org.matheclipse.core.generic.MultiVariateNumerical(function, variables);
      for (int j = 0; j < n; j++) {
        jacobian[i][j] = new org.matheclipse.core.generic.MultiVariateNumerical(
            engine.evaluate(F.D(function, variables.get(j + 1))), variables);
      }
    }
    final double box = 2.0 * largest[0];
    final int grid = GRID_POINTS[n];
    java.util.List<double[]> roots = new java.util.ArrayList<double[]>();
    int[] index = new int[n];
    for (int start = 0; start < Math.pow(grid, n); start++) {
      engine.checkTimeLimit();
      double[] x = new double[n];
      for (int k = 0, rest = start; k < n; k++, rest /= grid) {
        index[k] = rest % grid;
        // the points of the grid are off the symmetry planes of the system
        x[k] = -box + (2 * box) * (index[k] + 0.5) / grid + 1.0e-3 * box * (k + 1) / grid;
      }
      double[] root = newton(f, jacobian, x, box);
      if (root == null) {
        continue;
      }
      boolean known = false;
      for (double[] other : roots) {
        double distance = 0.0;
        for (int k = 0; k < n; k++) {
          distance = Math.max(distance, Math.abs(other[k] - root[k]));
        }
        known |= distance <= 1.0e-7 * Math.max(1.0, box);
      }
      if (!known) {
        roots.add(root);
      }
    }
    if (roots.isEmpty()) {
      return F.NIL;
    }
    roots.sort((a, b) -> {
      for (int k = 0; k < n; k++) {
        int c = Double.compare(a[k], b[k]);
        if (c != 0) {
          return c;
        }
      }
      return 0;
    });
    IASTAppendable solutions = F.ListAlloc(roots.size());
    for (double[] root : roots) {
      solutions.append(F.mapRange(1, n + 1, k -> F.Rule(variables.get(k),
          F.num(Math.abs(root[k - 1]) < 1.0e-12 * box ? 0.0 : root[k - 1]))));
    }
    return solutions;
  }

  /**
   * Newton's method with halved steps where the residuals don't decrease.
   *
   * @return the root, or <code>null</code> if the iteration doesn't converge to a point where the
   *         residuals vanish
   */
  private static double[] newton(org.matheclipse.core.generic.MultiVariateNumerical[] f,
      org.matheclipse.core.generic.MultiVariateNumerical[][] jacobian, double[] x, double box) {
    final int n = x.length;
    double[] value = values(f, x);
    double norm = norm(value);
    for (int iteration = 0; iteration < 100; iteration++) {
      if (!Double.isFinite(norm)) {
        return null;
      }
      double[][] matrix = new double[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          matrix[i][j] = jacobian[i][j].value(x);
        }
      }
      double[] step;
      try {
        step = new org.hipparchus.linear.LUDecomposition(
            new org.hipparchus.linear.Array2DRowRealMatrix(matrix, false)).getSolver()
                .solve(new org.hipparchus.linear.ArrayRealVector(value, false)).toArray();
      } catch (MathRuntimeException mre) {
        return null;
      }
      double factor = 1.0;
      double[] next = new double[n];
      double nextNorm = Double.NaN;
      for (int halvings = 0; halvings < 30; halvings++) {
        for (int k = 0; k < n; k++) {
          next[k] = x[k] - factor * step[k];
        }
        nextNorm = norm(values(f, next));
        if (nextNorm < norm || nextNorm == 0.0) {
          break;
        }
        factor *= 0.5;
      }
      if (!(nextNorm < norm || nextNorm == 0.0)) {
        // no step decreases the residuals: a root if they vanish to machine precision
        return norm <= 1.0e-10 ? x : null;
      }
      double stepSize = 0.0;
      double size = 1.0;
      for (int k = 0; k < n; k++) {
        stepSize = Math.max(stepSize, Math.abs(next[k] - x[k]));
        size = Math.max(size, Math.abs(next[k]));
      }
      x = next.clone();
      value = values(f, x);
      norm = nextNorm;
      if (size > 10.0 * box) {
        return null;
      }
      if (stepSize <= 1.0e-14 * size && norm <= 1.0e-10) {
        return x;
      }
    }
    return norm <= 1.0e-10 ? x : null;
  }

  private static double[] values(org.matheclipse.core.generic.MultiVariateNumerical[] f,
      double[] x) {
    double[] result = new double[f.length];
    for (int i = 0; i < f.length; i++) {
      result[i] = f[i].value(x);
    }
    return result;
  }

  private static double norm(double[] values) {
    double sum = 0.0;
    for (double v : values) {
      sum += v * v;
    }
    return Math.sqrt(sum);
  }

  /** The first number of equidistant samples of the sign change search in a bounded interval. */
  private static final int INTERVAL_SAMPLES = 2000;

  /**
   * The most samples of the search in one interval: the samples are doubled until two searches
   * agree on the number of roots, and without agreement up to this number the system is left to
   * the other methods.
   */
  private static final int MAX_INTERVAL_SAMPLES = INTERVAL_SAMPLES << 7;

  /**
   * All solutions of a transcendental equation in a bounded region of the complex plane, as in
   * <code>NSolve(E^z==2*z&amp;&amp;Abs(z)&lt;9, z)</code>, see {@link AnalyticZeros}; the
   * first ones for the option <code>MaxRoots</code>.
   *
   * @return {@link F#NIL} if the system isn't such an equation and {@link S#$Failed} if its
   *         solutions can't be isolated
   */
  private static @AllowNIL IExpr solutionsInRegion(SolveOptions options, IAST ast,
      long precision, EvalEngine engine) {
    final int maxRoots = maxRoots(options);
    final AnalyticZeros problem = maxRoots < 1 ? null : Solve.analyticProblem(ast, engine);
    if (problem == null || problem.isReal() || problem.isPoint()) {
      return F.NIL;
    }
    final IExpr x = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    if (precision == SolveUtils.MACHINE_PRECISION_REQUESTED) {
      final IAST roots = problem
          .numericSolutions(() -> Solve.solutionsOfEquation(problem, x, engine));
      return roots.isNIL() ? S.$Failed
          : nearestRoots(roots, maxRoots).map(z -> F.list(F.Rule(x, z)));
    }
    final IAST roots =
        problem.preciseSolutions(Solve.solutionsOfEquation(problem, x, engine), precision);
    return roots.isNIL() ? S.$Failed
        : nearestRoots(roots, maxRoots).map(z -> F.list(F.Rule(x, z)));
  }

  /** The relative rounding error of the absolute values of a conjugate pair. */
  private static final double SAME_NORM = 1.0e-12;

  /**
   * The <code>maxRoots</code> roots nearest to the origin, in the order of <code>roots</code>. Of
   * two roots with the same absolute value the one with the larger imaginary part, then the one
   * with the larger real part is preferred.
   */
  private static IAST nearestRoots(IAST roots, int maxRoots) {
    if (roots.argSize() <= maxRoots) {
      return roots;
    }
    final Complex[] z = new Complex[roots.size()];
    final Integer[] positions = new Integer[roots.argSize()];
    for (int i = 1; i < z.length; i++) {
      z[i] = roots.get(i).evalfc();
      positions[i - 1] = i;
    }
    Arrays.sort(positions, Comparator.comparingDouble(i -> z[i].norm()));
    int start = 0;
    for (int i = 1; i <= positions.length; i++) {
      if (i == positions.length || z[positions[i]].norm()
          - z[positions[i - 1]].norm() > SAME_NORM * z[positions[i]].norm()) {
        Arrays.sort(positions, start, i,
            Comparator.<Integer>comparingDouble(k -> -z[k].getImaginary())
                .thenComparingDouble(k -> -z[k].getReal()));
        start = i;
      }
    }
    final IASTAppendable result = F.ListAlloc(maxRoots);
    Arrays.stream(positions, 0, maxRoots).sorted().forEach(i -> result.append(roots.get(i)));
    return result;
  }

  /** The value of the option <code>MaxRoots</code>, less than 1 for an invalid one. */
  static int maxRoots(SolveOptions options) {
    final IExpr maxRoots = options.maxRoots();
    return maxRoots.isInfinity() || maxRoots.isAutomatic() ? Integer.MAX_VALUE
        : maxRoots.toIntDefault();
  }

  /** The relative size of a function value which counts as zero at a refined root. */
  private static final double ZERO = 1.0e-12;

  /**
   * All real roots of one transcendental equation in one variable whose inequalities restrict the
   * variable to a bounded real interval (or a union of bounded intervals), as in
   * <code>NSolve({Cos(x)==0.3, 0&lt;x&lt;8}, x)</code>. The general solution of such an equation is
   * an infinite family, so the interval is searched numerically instead: the sign changes between
   * equidistant samples are refined by a bracketing root finder, and at a sample whose absolute
   * value is a local minimum the zero of the derivative is a candidate for a root of even
   * multiplicity. Without a variable list the variable is the only variable of the system.
   *
   * @return the solutions sorted ascending, <code>{}</code> if the interval contains no root, or
   *         {@link F#NIL} if the system isn't of this kind
   */
  private static IExpr rootsInBoundedInterval(IAST ast, EvalEngine engine) {
    if (ast.argSize() > 3 || (ast.argSize() == 3 && ast.arg3() != S.Reals)) {
      return F.NIL;
    }
    IExpr system = ast.arg1();
    if (!system.isList() && !system.isAnd()) {
      return F.NIL;
    }
    IExpr equation = F.NIL;
    IASTAppendable conditions = F.ast(S.And, system.argSize());
    for (IExpr term : (IAST) system) {
      if (term.isEqual()) {
        if (equation.isPresent()) {
          return F.NIL;
        }
        equation = term;
      } else {
        conditions.append(term);
      }
    }
    if (equation.isNIL() || conditions.argSize() == 0) {
      return F.NIL;
    }
    IAST variables = ast.argSize() >= 2 ? ast.arg2().makeList()
        : new VariablesSet(system).getVarList().removeIf(v -> v.isBuiltInSymbol());
    if (variables.argSize() != 1 || !variables.arg1().isVariable()
        || variables.arg1().isBuiltInSymbol()) {
      return F.NIL;
    }
    ISymbol x = (ISymbol) variables.arg1();
    IExpr f = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    if (!f.isNumericFunction(x) || f.isFree(x) || isAlgebraic(f, x)) {
      return F.NIL;
    }
    IAST intervalData = IntervalDataSym.toIntervalData(conditions, x, engine, false);
    if (intervalData.isNIL() || !intervalData.isAST(S.IntervalData)) {
      return F.NIL;
    }
    double[][] pieces = new double[intervalData.argSize()][];
    for (int i = 1; i < intervalData.size(); i++) {
      IExpr piece = intervalData.get(i);
      if (!piece.isList4()) {
        return F.NIL;
      }
      double lower = piece.first().evalfNaN();
      double upper = piece.last().evalfNaN();
      if (!Double.isFinite(lower) || !Double.isFinite(upper) || lower > upper) {
        return F.NIL;
      }
      pieces[i - 1] = new double[] {lower, upper, piece.second() == S.LessEqual ? 1.0 : 0.0,
          piece.get(3) == S.LessEqual ? 1.0 : 0.0};
    }
    UnaryNumerical function = new UnaryNumerical(f, x, Double.NaN, engine);
    TreeSet<Double> roots = new TreeSet<Double>();
    for (double[] piece : pieces) {
      // a root pair closer than the sample distance is missed, so the samples are doubled until
      // the number of roots doesn't change
      TreeSet<Double> previousRoots = null;
      for (int samples = INTERVAL_SAMPLES;; samples *= 2) {
        TreeSet<Double> pieceRoots = new TreeSet<Double>();
        rootsInInterval(function, piece[0], piece[1], piece[2] != 0.0, piece[3] != 0.0, samples,
            pieceRoots);
        if (previousRoots != null
            && distinctRoots(previousRoots) == distinctRoots(pieceRoots)) {
          roots.addAll(pieceRoots);
          break;
        }
        if (samples >= MAX_INTERVAL_SAMPLES) {
          return F.NIL;
        }
        previousRoots = pieceRoots;
      }
    }
    IASTAppendable result = F.ListAlloc(roots.size());
    double previous = Double.NaN;
    for (Double root : roots) {
      double r = root.doubleValue();
      if (!isSameRoot(r, previous)) {
        result.append(F.list(F.Rule(x, F.num(r))));
      }
      previous = r;
    }
    return result;
  }

  private static boolean isSameRoot(double r, double previous) {
    return Math.abs(r - previous) <= SAME * Math.max(1.0, Math.abs(r));
  }

  /** The number of roots which are not the same as the root before them. */
  private static int distinctRoots(TreeSet<Double> roots) {
    int count = 0;
    double previous = Double.NaN;
    for (Double root : roots) {
      if (!isSameRoot(root.doubleValue(), previous)) {
        count++;
      }
      previous = root.doubleValue();
    }
    return count;
  }

  /**
   * Test if every subexpression which contains <code>x</code> is a sum, a product or a power with
   * an exponent free of <code>x</code>. The algebraic equations are left to the exact solvers.
   */
  private static boolean isAlgebraic(IExpr expr, IExpr x) {
    if (expr.isFree(x)) {
      return true;
    }
    if (expr.equals(x)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(arg -> isAlgebraic(arg, x));
    }
    if (expr.isPower()) {
      return expr.exponent().isFree(x) && isAlgebraic(expr.base(), x);
    }
    return false;
  }

  /**
   * Add the roots of <code>function</code> in the interval from <code>lower</code> to
   * <code>upper</code>.
   */
  private static void rootsInInterval(UnaryNumerical function, double lower, double upper,
      boolean lowerClosed, boolean upperClosed, int samples, Set<Double> roots) {
    double width = (upper - lower) / samples;
    double[] xs = new double[samples + 1];
    double[] ys = new double[samples + 1];
    for (int k = 0; k <= samples; k++) {
      xs[k] = k == samples ? upper : lower + k * width;
      ys[k] = function.value(xs[k]);
    }
    UnivariateFunction derivative = null;
    for (int k = 0; k <= samples; k++) {
      double y = ys[k];
      if (Double.isNaN(y)) {
        continue;
      }
      if (y == 0.0 || (Double.isFinite(y) && (k == 0 || k == samples)
          && Math.abs(y) <= ZERO * Math.max(1.0, Math.abs(ys[k == 0 ? 1 : samples - 1])))) {
        // a root at a closed end, like Sin(x)==0 at x==2*Pi, needn't be a sign change
        addRoot(xs[k], lower, upper, lowerClosed, upperClosed, roots);
      } else if (k < samples && y * ys[k + 1] < 0.0) {
        double root = refinedRoot(function, xs[k], xs[k + 1]);
        double value = Double.isNaN(root) ? Double.NaN : Math.abs(function.value(root));
        double next = Math.abs(ys[k + 1]);
        // a pole or a jump of the function is a sign change, too
        if (value < 1.0e-3 * Math.min(Math.abs(y), next)
            || value <= ZERO * Math.max(1.0, Math.max(Math.abs(y), next))) {
          addRoot(root, lower, upper, lowerClosed, upperClosed, roots);
        }
      } else if (k > 0 && k < samples && y * ys[k - 1] > 0.0 && y * ys[k + 1] > 0.0
          && Math.abs(y) < Math.abs(ys[k - 1]) && Math.abs(y) < Math.abs(ys[k + 1])) {
        // a local minimum of the absolute value: at the extremum, where the derivative changes
        // its sign, the function touches zero at a root of even multiplicity, or crosses zero
        // twice between the samples
        if (derivative == null) {
          derivative = function.derivative();
        }
        if (derivative.value(xs[k - 1]) * derivative.value(xs[k + 1]) < 0.0) {
          double extremum = refinedRoot(derivative, xs[k - 1], xs[k + 1]);
          if (Double.isNaN(extremum)) {
            continue;
          }
          double value = function.value(extremum);
          if (Math.abs(value) <= ZERO
              * Math.max(1.0, Math.max(Math.abs(ys[k - 1]), Math.abs(ys[k + 1])))) {
            addRoot(extremum, lower, upper, lowerClosed, upperClosed, roots);
          } else if (value * y < 0.0) {
            for (double root : new double[] {refinedRoot(function, xs[k - 1], extremum),
                refinedRoot(function, extremum, xs[k + 1])}) {
              if (!Double.isNaN(root)) {
                addRoot(root, lower, upper, lowerClosed, upperClosed, roots);
              }
            }
          }
        }
      }
    }
  }

  /** The root of <code>function</code> between <code>a</code> and <code>b</code>, or NaN. */
  private static double refinedRoot(UnivariateFunction function, double a, double b) {
    try {
      return new BracketingNthOrderBrentSolver(1.0e-15, 1.0e-15, 0.0, 5).solve(1000, function, a,
          b, AllowedSolution.ANY_SIDE);
    } catch (MathRuntimeException mre) {
      return Double.NaN;
    }
  }

  private static void addRoot(double root, double lower, double upper, boolean lowerClosed,
      boolean upperClosed, Set<Double> roots) {
    if ((root > lower || (lowerClosed && root == lower))
        && (root < upper || (upperClosed && root == upper))) {
      roots.add(root);
    }
  }

  /**
   * The solutions of several variables without the copies which the branches of exact radicals
   * leave behind once their values are machine numbers: an imaginary part which is only rounding
   * noise is dropped, and solutions which agree to working precision are merged. The solutions of
   * one variable keep their multiplicities.
   */
  private static IExpr distinctSolutions(IExpr result, IAST variables) {
    if (!result.isListOfLists() || ((IAST) result).exists(s -> s.argSize() < 2)) {
      return result;
    }
    IAST list = (IAST) result;
    IASTAppendable distinct = F.ListAlloc(list.argSize());
    for (IExpr solution : list) {
      IAST cleaned = inVariableOrder(withoutImaginaryNoise((IAST) solution), variables);
      if (!distinct.exists(other -> sameSolution((IAST) other, cleaned))) {
        distinct.append(cleaned);
      }
    }
    return distinct;
  }

  /** The rules of the solution in the order of the variables they are for. */
  static IAST inVariableOrder(IAST solution, IAST variables) {
    if (variables.argSize() != solution.argSize()) {
      return solution;
    }
    IASTAppendable ordered = F.ListAlloc(solution.argSize());
    for (IExpr variable : variables) {
      IExpr rule = F.NIL;
      for (IExpr r : solution) {
        if (r.isRuleAST() && r.first().equals(variable)) {
          rule = r;
          break;
        }
      }
      if (rule.isNIL()) {
        return solution;
      }
      ordered.append(rule);
    }
    return ordered;
  }

  /** The solution with real values, if all its imaginary parts are rounding noise. */
  static IAST withoutImaginaryNoise(IAST solution) {
    IASTMutable real = solution.copy();
    for (int i = 1; i < solution.size(); i++) {
      IExpr rule = solution.get(i);
      if (!rule.isRuleAST() || !rule.second().isNumber() || !rule.second().isInexactNumber()) {
        return solution;
      }
      INumber value = (INumber) rule.second();
      double re = value.reDoubleValue();
      double im = value.imDoubleValue();
      if (Math.abs(im) > NOISE * Math.max(1.0, Math.abs(re))) {
        return solution;
      }
      real.set(i, F.Rule(rule.first(), F.num(re)));
    }
    return real;
  }

  static boolean sameSolution(IAST a, IAST b) {
    if (a.argSize() != b.argSize()) {
      return false;
    }
    for (int i = 1; i < a.size(); i++) {
      IExpr ruleA = a.get(i);
      IExpr ruleB = b.get(i);
      if (!ruleA.isRuleAST() || !ruleB.isRuleAST() || !ruleA.first().equals(ruleB.first())
          || !ruleA.second().isNumber() || !ruleB.second().isNumber()) {
        return ruleA.equals(ruleB) && ruleA.isRuleAST();
      }
      INumber x = (INumber) ruleA.second();
      INumber y = (INumber) ruleB.second();
      double distance = Math.hypot(x.reDoubleValue() - y.reDoubleValue(),
          x.imDoubleValue() - y.imDoubleValue());
      double size = Math.max(1.0, Math.max(Math.hypot(x.reDoubleValue(), x.imDoubleValue()),
          Math.hypot(y.reDoubleValue(), y.imDoubleValue())));
      if (!(distance <= SAME * size)) {
        return false;
      }
    }
    return true;
  }

  /** The relative size below which an imaginary part is rounding noise. */
  private static final double NOISE = 1.0e-12;

  /**
   * The relative distance below which two solutions are the same: a few hundred units of the last
   * digit, the rounding error of the branches of exact radicals evaluated with machine numbers.
   */
  private static final double SAME = 1.0e-13;

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_4;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, SolveOptions.NSOLVE_KEYS, SolveOptions.NSOLVE_DEFAULTS);
  }
}
