package org.matheclipse.core.reflection.system;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.RulesData;

/**
 * Solve a differential equation numerically and return the solution itself, where {@link NDSolve}
 * returns rules for the dependent functions.
 *
 * <p>
 * <code>NDSolveValue({y'(x)==-y(x),y(0)==1}, y, {x,0,10})</code> gives the interpolating function
 * directly, which saves the caller the <code>y /. Part(solution, 1)</code> that <code>NDSolve
 * </code> requires. With more than one dependent function the solutions are returned as a list, in
 * the order they were asked for.
 *
 * <p>
 * The options are the ones {@link NDSolve} takes.
 *
 * @see <a href="https://en.wikipedia.org/wiki/Ordinary_differential_equation">Wikipedia:Ordinary
 *      differential equation</a>
 */
public class NDSolveValue extends AbstractFunctionOptionEvaluator {

  public NDSolveValue() {}

  @Override
  public IExpr evaluate(final IAST call, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    final IAST ast = NDSolve.withoutRegion(NDSolve.withSetOptions(call), engine);
    IExpr target = ast.arg2();
    IExpr range = ast.arg3();
    if (range.isList() && range.argSize() >= 2 && range.first().isSymbol()
        && !isFunctionTarget(target, range.first())) {
      // an expression of the solutions, like y(1) or y(x)^2 + y'(x): solved for the unknown
      // functions of the equations and evaluated with them
      IAST unknowns = unknownFunctions(ast.arg1(), range.first());
      if (unknowns.argSize() > 0) {
        IExpr solution = NDSolve.solve(ast.setAtCopy(2, unknowns), options, engine, true);
        if (solution.isListOfLists() && solution.argSize() >= 1) {
          if (solution.argSize() > 1) {
            NDSolve.warnSeveralSolutions(ast, engine);
          }
          return engine.evaluate(F.ReplaceAll(target, solution.first()));
        }
        return F.NIL;
      }
    }
    return NDSolve.solve(ast, options, engine, false);
  }

  /**
   * Test if <code>target</code> is what {@link NDSolve} solves for: a function symbol, a function
   * call of the independent variable <code>x</code>, or a list of these.
   */
  private static boolean isFunctionTarget(IExpr target, IExpr x) {
    if (target.isList()) {
      return ((IAST) target).forAll(t -> isFunctionTarget(t, x));
    }
    if (target.isSymbol()) {
      return true;
    }
    return target.isAST() && target.head().isSymbol() && target.argSize() >= 1
        && ((IAST) target).exists(a -> a.equals(x));
  }

  /** The function symbols <code>f</code> of the derivatives <code>f'</code> in the equations. */
  static IAST unknownFunctions(IExpr equations) {
    java.util.Set<IExpr> heads = new java.util.LinkedHashSet<IExpr>();
    equations.has(x -> {
      if (x.isAST() && x.head().isAST(S.Derivative) && x.argSize() == 1
          && x.first().isSymbol() && !x.first().isBuiltInSymbol()) {
        heads.add(x.first());
      }
      return false;
    }, true);
    return F.List(heads.toArray(new IExpr[0]));
  }

  /**
   * The function symbols <code>f</code> of the derivatives <code>f'</code> in the equations, and of
   * the functions <code>y(x)</code> of the independent variable <code>x</code> which are never
   * differentiated, like <code>y</code> in <code>y(x)*q'(x)+q(x)==0</code>. A symbol with a value
   * or with definitions, like <code>g</code> of <code>g(x_?NumberQ):=x^2</code>, is a known
   * function which stays unevaluated only for the symbolic <code>x</code>.
   */
  static IAST unknownFunctions(IExpr equations, IExpr x) {
    IAST differentiated = unknownFunctions(equations);
    if (differentiated.argSize() == 0) {
      return differentiated;
    }
    java.util.Set<IExpr> heads = new java.util.LinkedHashSet<IExpr>();
    differentiated.forEach(heads::add);
    equations.has(e -> {
      if (e.isAST1() && e.first().equals(x) && e.head().isSymbol()
          && !e.head().isBuiltInSymbol() && isUndefined((ISymbol) e.head())) {
        heads.add(e.head());
      }
      return false;
    }, true);
    return F.List(heads.toArray(new IExpr[0]));
  }

  /**
   * Whether <code>symbol</code> has neither a value nor definitions for its calls; a cleared symbol
   * keeps an empty table of rules.
   */
  private static boolean isUndefined(ISymbol symbol) {
    if (symbol.hasAssignedSymbolValue()) {
      return false;
    }
    final RulesData rules = symbol.getRulesData();
    return rules == null || !rules.hasDownRulesFor(symbol);
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, NDSolve.OPTION_NAMES, NDSolve.OPTION_DEFAULTS);
    NDSolve.putMessages(newSymbol);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // three arguments plus any trailing options
    return IFunctionEvaluator.ARGS_3_INFINITY;
  }
}
