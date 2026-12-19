package org.matheclipse.core.reflection.system;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PiecewiseFold;
import org.matheclipse.core.eval.PiecewiseUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.visit.VisitorExpr;

public final class PiecewiseExpand extends AbstractFunctionOptionEvaluator {
  /** The most rounds of folding and expanding. */
  private static final int MAX_ROUNDS = 8;

  private static class PiecewiseExpandVisitor extends VisitorExpr {
    private final IBuiltInSymbol domain;

    public PiecewiseExpandVisitor(IBuiltInSymbol domain) {
      super();
      this.domain = domain;
    }

    @Override
    public IExpr visit(IASTMutable ast) {
      IExpr expr = visitAST(ast).orElse(ast);
      if (expr.isAST()) {
        // Retrieve expansions via the central PiecewiseUtil ordinal switch logic
        IExpr expansion = PiecewiseUtil.piecewiseExpand((IAST) expr, domain);
        if (expansion.isPresent()) {
          return expansion;
        }
        // keep the expanded arguments, like the Piecewise of Min in f(Min(x,1))
        return expr == ast ? F.NIL : expr;
      }
      return F.NIL;
    }
  }

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    // the conditions as solved relations, x==2 instead of 2*x==4
    return SolveUtils.tidyResult(expand(ast, argSize, options, engine), ast.arg1());
  }

  @AllowNIL
  private IExpr expand(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isAST()) {
      IBuiltInSymbol domain = S.Complexes;
      IAssumptions assumptions = null;

      if (argSize == 2) {
        IExpr arg2 = ast.arg2();
        if (arg2 == S.Reals || arg2 == S.Complexes) {
          domain = ((IBuiltInSymbol) arg2);
        } else {
          assumptions = Assumptions.getInstance(arg2);
        }
      } else if (argSize == 3) {
        IExpr arg2 = ast.arg2();
        IExpr arg3 = ast.arg3();
        if (arg3 == S.Reals || arg3 == S.Complexes) {
          domain = ((IBuiltInSymbol) arg3);
        }
        assumptions = Assumptions.getInstance(arg2);
      }

      PiecewiseExpandVisitor visitor = new PiecewiseExpandVisitor(domain);
      IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        if (assumptions != null) {
          engine.setAssumptions(assumptions);
        }
        // the fold keeps functions like Min in the values of the folded Piecewise and the
        // expansion leaves nested Piecewise: alternate both until nothing changes
        IExpr result = arg1;
        for (int i = 0; i < MAX_ROUNDS; i++) {
          engine.checkTimeLimit();
          IExpr next = PiecewiseFold.fold(result, false, engine);
          if (next.isNIL()) {
            next = result.accept(visitor).evaluateOrElse(engine, result);
          } else {
            next = next.accept(visitor).evaluateOrElse(engine, next);
          }
          if (next.equals(result)) {
            break;
          }
          result = next;
        }
        return result;
      } finally {
        engine.setAssumptions(oldAssumptions);
      }
    }
    return arg1;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Assumptions, S.Method};
    IExpr[] optionValues = new IExpr[] {S.$Assumptions, S.Automatic};
    setOptions(newSymbol, optionKeys, optionValues);
  }
}
