package org.matheclipse.core.reflection.system;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * DSolveValue(eqns, expr, x)
 * </pre>
 * 
 */
public class DSolveValue extends AbstractFunctionEvaluator {

  public DSolveValue() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    return solveValue(S.DSolve, ast, engine);
  }

  /**
   * <code>DSolveValue(eqns, expr, x)</code> or <code>RSolveValue(eqns, expr, n)</code>: solve
   * <code>eqns</code> for the unknown functions occurring in <code>expr</code> with
   * <code>solver</code> and substitute the solutions into <code>expr</code>.
   *
   * @param solver {@link S#DSolve} or {@link S#RSolve}
   * @return the value, a list of values for several solutions, or {@link F#NIL}
   */
  static IExpr solveValue(IBuiltInSymbol solver, final IAST ast, EvalEngine engine) {
    if (ast.argSize() == 1) {
      return solveValueOfInferredUnknowns(solver, ast.arg1(), engine);
    }
    if (ast.argSize() != 3 && ast.argSize() != 4) {
      return F.NIL;
    }

    IExpr eqns = ast.arg1();
    IExpr expr = ast.arg2();
    IExpr xVar = DSolve.rangeVariables(ast, ast.argSize());
    if (xVar.isNIL()) {
      return F.NIL;
    }

    // Intelligently extract dependent variables from the target expression
    IExpr dependentVars = expr;
    java.util.Set<IExpr> vars = new java.util.LinkedHashSet<>();

    expr.accept(new org.matheclipse.core.visit.VisitorExpr() {
      @Override
      public IExpr visitAST(IAST node) {
        // Find any 1-argument function that depends on xVar
        if (node.argSize() == 1 && !node.isFree(xVar)) {
          IExpr head = node.head();
          ISymbol targetSymbol = null;

          IAST[] derivativeAST1 = node.isDerivativeAST1();
          // Case 1: Standard function, e.g., y(x)
          if (derivativeAST1 == null && head.isSymbol()) {
            targetSymbol = (ISymbol) head;
          } else if (derivativeAST1 != null && head.argSize() == 1 && head.first().isSymbol()) {
            // Case 2: Derivative form, e.g., Derivative(1)[y][x]
            targetSymbol = (ISymbol) head.first();
          }

          // If a valid non-builtin symbol was found, add it to our variables list
          if (targetSymbol != null && !targetSymbol.isBuiltInSymbol()) {
            // Add the bare symbol (e.g., 'y') to force DSolve to output a Function rule
            vars.add(targetSymbol);
          }
        }
        return super.visitAST(node);
      }
    });

    if (vars.isEmpty() && !expr.isSymbol()
        && !(expr.isList() && ((IAST) expr).forAll(e -> e.isSymbol()))) {
      // y(2) or y'(0)+1: the unknown functions of the equations which occur in the expression
      addUnknownsOfEquations(eqns, expr, xVar, vars);
      if (vars.isEmpty()) {
        // an expression without an unknown function is its own value if there is a solution
        addUnknownsOfEquations(eqns, F.NIL, xVar, vars);
      }
    }

    if (!vars.isEmpty()) {
      if (vars.size() == 1) {
        dependentVars = vars.iterator().next();
      } else {
        IASTAppendable list = F.ListAlloc(vars.size());
        for (IExpr v : vars) {
          list.append(v);
        }
        dependentVars = list;
      }
    }

    // Delegate to the core DSolve or RSolve function
    IAST dsolveAST = F.ternaryAST3(solver, eqns, dependentVars, xVar);
    IExpr dsolveResult = engine.evaluate(dsolveAST);

    // Map the generated Rules back onto the requested expression
    if (dsolveResult.isList()) {
      IAST resultList = (IAST) dsolveResult;

      // If no solution found, return the empty list {}
      if (resultList.isEmptyList()) {
        return resultList;
      }

      IASTAppendable values = F.ListAlloc(resultList.argSize());

      for (int i = 1; i <= resultList.argSize(); i++) {
        IExpr rules = resultList.get(i);
        if (rules.isList()) {
          // Ensure pure functions are fully evaluated into their expressions
          IExpr val = engine.evaluate(F.subst(expr, (IAST) rules));
          values.append(val);
        } else {
          return F.NIL;
        }
      }

      // If there is only one unique solution branch, strip the outer list
      if (values.argSize() == 1) {
        return values.arg1();
      }
      return values;
    }

    return F.NIL;
  }

  /**
   * Collect the symbols <code>y</code> which occur in <code>expr</code> and, as <code>y(x)</code> or
   * a derivative of it, in the equations; all such symbols of the equations if <code>expr</code> is
   * {@link F#NIL}.
   */
  private static void addUnknownsOfEquations(IExpr eqns, IExpr expr, IExpr xVar,
      java.util.Set<IExpr> vars) {
    eqns.isFree(node -> {
      if (node.isAST1() && !node.first().isFree(xVar)) {
        IAST[] derivative = ((IAST) node).isDerivativeAST1();
        IExpr unknown = derivative == null ? node.head()
            : node.head().argSize() == 1 ? node.head().first() : F.NIL;
        if (unknown.isPresent() && unknown.isSymbol() && !unknown.isBuiltInSymbol()
            && (expr.isNIL() || !expr.isFree(unknown, true))) {
          vars.add(unknown);
        }
      }
      return false;
    }, false);
  }

  /**
   * <code>DSolveValue(eqns)</code>: the solver determines the unknown functions and the variable
   * itself, and the value is the right-hand side of each solution rule.
   *
   * @return the value, a list of values for several unknowns or solutions, or {@link F#NIL}
   */
  private static IExpr solveValueOfInferredUnknowns(IBuiltInSymbol solver, IExpr eqns,
      EvalEngine engine) {
    IExpr solution = engine.evaluate(F.unaryAST1(solver, eqns));
    if (!solution.isListOfLists()) {
      return F.NIL;
    }
    IAST solutionList = (IAST) solution;
    IASTAppendable values = F.ListAlloc(solutionList.argSize());
    for (int i = 1; i <= solutionList.argSize(); i++) {
      IAST rules = (IAST) solutionList.get(i);
      if (!rules.isListOfRules(false)) {
        return F.NIL;
      }
      IAST rightHandSides = rules.map(r -> r.second());
      values.append(rightHandSides.argSize() == 1 ? rightHandSides.arg1() : rightHandSides);
    }
    return values.argSize() == 1 ? values.arg1() : values;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_4;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
  }
}
