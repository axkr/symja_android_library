package org.matheclipse.core.reflection.system;

import java.util.function.Supplier;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.DataPrecision;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.Solve.SolveData;

/**
 *
 *
 * <pre>
 * SolveValues(equations, vars)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * attempts to solve <code>equations</code> for the variables <code>vars</code> and returns the
 * values of the variables instead of a list of rules.
 *
 * </blockquote>
 *
 * <pre>
 * SolveValues(equations, vars, domain)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * attempts to solve <code>equations</code> for the variables <code>vars</code> in the given
 * <code>domain</code>.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; SolveValues(x^2==1, x)
 * {-1,1}
 *
 * &gt;&gt; SolveValues({x+y==2, x-y==0}, {x,y})
 * {{1,1}}
 * </pre>
 *
 * <h3>Related terms</h3>
 *
 * <p>
 * <a href="NSolveValues.md">NSolveValues</a>, <a href="Solve.md">Solve</a>
 */
public class SolveValues extends AbstractFunctionOptionEvaluator {
  public SolveValues() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    boolean isNumericArgument = !ast.arg1().isFree(x -> x.isInexactNumber(), false);
    if (argSize > 0 && argSize < ast.argSize()) {
      ast = ast.copyUntil(argSize + 1);
    }
    // the shape of the result is determined by the variables argument the user wrote down, before
    // Solve turns a single variable into a list of variables
    IExpr variables = ast.arg2();
    SolveOptions solveOptions = SolveOptions.of(SolveOptions.SOLVE_KEYS, options);
    final IAST call = ast;
    if (solveOptions.modulus().isZero()
        && (argSize == 2 || argSize == 3 && (ast.arg3() == S.Reals || ast.arg3() == S.Complexes))) {
      final IExpr everywhere = Solve.solveWithoutEquations(ast.arg1(), variables.makeList(),
          argSize == 3 && ast.arg3() == S.Reals, engine);
      if (everywhere.isPresent()) {
        return Solve.solutionValues(everywhere, variables);
      }
    }
    if (Solve.isEveryRootWanted(solveOptions)) {
      final IExpr factors = DataPrecision.solveFactors(ast.arg1(), variables, engine,
          equation -> engine.evaluate(originalAST.setAtCopy(0, S.Solve).setAtCopy(1, equation)));
      if (factors.isPresent()) {
        return Solve.solutionValues(factors, variables);
      }
    }
    if (Solve.isEveryRootWanted(solveOptions) && Solve.analyticProblem(call, engine) != null) {
      // a transcendental equation in a bounded interval or region
      final IExpr zeros = engine.evalQuiet(originalAST.setAtCopy(0, S.Solve));
      if (zeros.isListOfLists() || zeros.isEmptyList()) {
        return Solve.solutionValues(zeros, variables);
      }
    }
    final Supplier<IExpr> evaluation = () -> Solve.withRootMultiplicities(call,
        new SolveData(solveOptions).of(call, isNumericArgument, engine), solveOptions, engine);
    final IExpr variable = variables.isList1() ? variables.first() : variables;
    final boolean reals = argSize == 3 && ast.arg3() == S.Reals;
    if (variable.isVariable() && Solve.isAllRootsWanted(solveOptions)
        && (argSize == 2 || reals || argSize == 3 && ast.arg3() == S.Complexes)) {
      final IExpr real =
          Solve.realLambertSolutions(ast.arg1(), variable, reals, evaluation, engine);
      if (real.isPresent()) {
        return Solve.solutionValues(real, variables);
      }
    }
    final IExpr solutions = DataPrecision.solve(ast.arg1(), variables, engine, evaluation);
    return Solve.solutionValues(solutions, variables);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, SolveOptions.SOLVE_KEYS, SolveOptions.SOLVE_DEFAULTS);
  }
}
