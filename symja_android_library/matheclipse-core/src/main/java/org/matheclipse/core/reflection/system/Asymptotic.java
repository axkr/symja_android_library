package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * Asymptotic(expr, x -&gt; x0)
 * </pre>
 *
 * <blockquote>
 * <p>
 * gives an asymptotic approximation for expr near x0. Computes the leading term.
 * </p>
 * </blockquote> *
 * 
 * <pre>
 * Asymptotic(expr, {x, x0, n})
 * </pre>
 *
 * <blockquote>
 * <p>
 * gives an asymptotic approximation for expr near x0 to order n.
 * </p>
 * </blockquote>
 */
public class Asymptotic extends AbstractFunctionOptionEvaluator {

  public Asymptotic() {}

  /**
   * Determine the leading (lowest order) non-zero term of the series expansion of
   * <code>expr</code> for the variable <code>xVar</code> near <code>x0</code>.
   *
   * <p>
   * Delegates to the shared {@link LeadTerm} primitive, which normalizes the approach to
   * <code>t -&gt; 0+</code>, applies the structural leading-term rules and falls back to an
   * adaptive-order series expansion. This replaced a private expansion loop here that doubled the
   * order from 3 up to 24 - one of several such loops that had each been written separately.
   *
   * @return {@link F#NIL} if no leading term could be determined
   */
  private static IExpr leadingTerm(IExpr expr, IExpr xVar, IExpr x0, EvalEngine engine) {
    if (expr.isFree(xVar)) {
      return expr;
    }
    if (!(xVar instanceof ISymbol)) {
      return F.NIL;
    }
    LeadTerm.Normalized normalized = LeadTerm.normalize(expr, (ISymbol) xVar, x0, false);
    if (normalized == null) {
      return F.NIL;
    }
    // a finite point is approached from both sides
    Lead lead = x0.isDirectedInfinity()
        ? LeadTerm.leadTerm(normalized.expr(), normalized.t(), engine)
        : LeadTerm.twoSidedLeadTerm(normalized.expr(), normalized.t(), engine);
    if (lead == null) {
      return F.NIL;
    }
    IExpr result = normalized.backSubstitute(lead.toExpr(normalized.t(), engine), engine);
    return result.isPresent() && result.isFree(normalized.t()) ? result : F.NIL;
  }

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    return OptionArgs.underAssumptions(options[1], engine,
        () -> compute(ast, argSize, options, engine));
  }

  private @AllowNIL IExpr compute(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {
    IExpr expr = ast.arg1();
    IExpr spec = ast.arg2();

    IExpr xVar = F.NIL;
    IExpr x0 = F.NIL;
    int order = 3;
    boolean isLeadingTerm = false;

    // 1. Parse expansion point specification & determine if "Leading Term" is requested
    if (spec.isRule()) {
      xVar = spec.first();
      x0 = spec.second();
      isLeadingTerm = true;
    } else if (spec.isList()) {
      IAST list = (IAST) spec;
      if (list.argSize() >= 2) {
        xVar = list.arg1();
        x0 = list.arg2();
        if (list.argSize() >= 3 && list.arg3().isInteger()) {
          order = list.arg3().toIntDefault();
        } else {
          isLeadingTerm = true;
        }
      }
    } else if (spec.isSymbol()) {
      xVar = spec;
      x0 = S.Infinity;
      isLeadingTerm = true;
    }

    if (xVar.isNIL() || x0.isNIL()) {
      return F.NIL;
    }

    // 2. Parse SeriesTermGoal from options (index 7 based on setUp mapping).
    if (options != null && options.length > 7) {
      IExpr termGoal = options[7];
      if (termGoal.isInteger()) {
        order = termGoal.toIntDefault();
        isLeadingTerm = false;
      }
    }

    // 3. Thread over structural containers (List, Rule, RuleDelayed, Equal)
    // This intercepts evaluated outputs from Solve/DSolve and maps recursively,
    // avoiding erroneous calculus derivatives on structural heads.
    if (expr.isList()) {
      IAST list = (IAST) expr;
      IASTAppendable result = F.ListAlloc(list.argSize());
      for (int i = 1; i <= list.argSize(); i++) {
        result.append(engine.evaluate(ast.setAtCopy(1, list.get(i))));
      }
      return result;
    } else if (expr.isRule() || expr.isRuleDelayed()) {
      // Map Asymptotic strictly over the right-hand side of the rule
      return F.binaryAST2(expr.head(), expr.first(),
          engine.evaluate(ast.setAtCopy(1, expr.second())));
    } else if (expr.isAST(S.Equal)) {
      // Map Asymptotic over both sides of an equation
      return F.Equal(engine.evaluate(ast.setAtCopy(1, expr.first())),
          engine.evaluate(ast.setAtCopy(1, expr.second())));
    }

    // 4. Delegate to domain-specific asymptotic solvers via Ordinal Switch
    // Handles unevaluated equations (e.g., failed quintic algebraic curves)
    if (expr.isAST()) {
      IAST exprAST = (IAST) expr;

      switch (exprAST.validHeadID()) {
        case ID.DSolveValue:
          return engine.evaluate(F.AsymptoticDSolveValue(exprAST.arg1(), exprAST.arg2(), spec));
        case ID.RSolveValue:
          return engine.evaluate(F.AsymptoticRSolveValue(exprAST.arg1(), exprAST.arg2(), spec));
        case ID.Solve:
          if (exprAST.argSize() < 2) {
            // Solve(equations) without variables
            break;
          }
          return engine.evaluate(F.AsymptoticSolve(exprAST.arg1(), exprAST.arg2(), spec));
        case ID.Integrate:
          return engine.evaluate(F.AsymptoticIntegrate(exprAST.arg1(), exprAST.arg2(), spec));
      }
    }

    // 5. Leading term mode: return the lowest order non-zero term of the series expansion.
    // This covers Plus, Times and Power expressions, which the structural expansion in step 6
    // cannot handle because it is restricted to unary function applications.
    if (isLeadingTerm) {
      IExpr leadingTerm = leadingTerm(expr, xVar, x0, engine);
      if (leadingTerm.isPresent()) {
        return leadingTerm;
      }
    }

    if (expr.isAST()) {
      IAST exprAST = (IAST) expr;

      // 6. Structural Asymptotic Expansion using generalized BellY polynomials
      if (exprAST.argSize() == 1 && exprAST.arg1().has(xVar)) {
        IExpr fHead = exprAST.head();
        IExpr gExpr = exprAST.arg1();

        IExpr zDummy = F.Dummy("z");
        IExpr gMapped;
        if (x0.isInfinity() || x0.isNegativeInfinity()) {
          gMapped = engine.evaluate(F.subst(gExpr, xVar, F.Power(zDummy, F.CN1)));
        } else {
          gMapped = engine.evaluate(F.subst(gExpr, xVar, F.Plus(x0, zDummy)));
        }

        // 1/z has no limit at 0 from both sides
        IExpr gX0 = engine.evaluate(x0.isDirectedInfinity() ? F.Limit(gExpr, F.Rule(xVar, x0))
            : F.Limit(gMapped, F.Rule(zDummy, F.C0)));
        IExpr f0 = engine.evaluate(F.unaryAST1(fHead, gX0));

        // without a finite value of f and g at the point there are no Taylor coefficients
        boolean successfulFaaDiBruno =
            f0.isFreeOfInfinityOrIndeterminate();
        if (isLeadingTerm && successfulFaaDiBruno && !f0.isZero()) {
          return f0;
        }
        successfulFaaDiBruno &= gX0.isFreeOfInfinityOrIndeterminate();

        IASTAppendable seriesPlus = F.PlusAlloc();
        seriesPlus.append(f0);

        IExpr z = (x0.isInfinity() || x0.isNegativeInfinity()) ? F.Power(xVar, F.CN1)
            : F.Subtract(xVar, x0);

        int maxOrder = isLeadingTerm ? Math.max(order, 6) : order;

        for (int n = 1; successfulFaaDiBruno && n <= maxOrder; n++) {
          IASTAppendable termSum = F.PlusAlloc(n);

          for (int k = 1; k <= n; k++) {
            IASTAppendable mMatrix = F.ListAlloc(n - k + 1);
            for (int j = 1; j <= n - k + 1; j++) {
              IExpr gDeriv = engine.evaluate(F.D(gMapped, F.List(zDummy, F.ZZ(j))));
              IExpr gDerivZ0 = engine.evaluate(F.Limit(gDeriv, F.Rule(zDummy, F.C0)));
              mMatrix.append(gDerivZ0);
            }

            IExpr bellTerm = engine.evaluate(F.ternaryAST3(S.BellY, F.ZZ(n), F.ZZ(k), mMatrix));

            IExpr fDeriv = engine.evaluate(F.D(F.unaryAST1(fHead, xVar), F.List(xVar, F.ZZ(k))));
            IExpr fDerivX0 = engine.evaluate(F.subst(fDeriv, xVar, gX0));

            termSum.append(F.Times(fDerivX0, bellTerm));
          }

          IExpr coeff = engine.evaluate(termSum);

          if (coeff.isAST(S.Limit) || coeff.isAST(S.Derivative)
              || !coeff.isFreeOfInfinityOrIndeterminate()) {
            successfulFaaDiBruno = false;
            break;
          }

          IExpr factor = engine.evaluate(F.Divide(F.Power(z, F.ZZ(n)), F.Factorial(F.ZZ(n))));
          IExpr evalTerm = engine.evaluate(F.Times(coeff, factor));
          seriesPlus.append(evalTerm);

          if (isLeadingTerm && !evalTerm.isZero()) {
            return engine.evaluate(seriesPlus);
          }
        }

        if (successfulFaaDiBruno) {
          return engine.evaluate(seriesPlus);
        }
      }
    }

    // 7. Base Case Fallback: Standard Series Expansion
    final int maxOrder = isLeadingTerm ? Math.max(order, 6) : order;
    // for the leading term the first order with a non-zero sum
    for (int n = isLeadingTerm ? 0 : maxOrder; n <= maxOrder; n++) {
      IExpr seriesRes = engine.evaluate(F.Series(expr, F.List(xVar, x0, F.ZZ(n))));
      if (seriesRes.isPresent() && !seriesRes.isAST(S.Series)) {
        IExpr normal = engine.evaluate(seriesRes.normal(false));
        if (n == maxOrder || !normal.isZero() && normal.isFree(expr.head(), true)) {
          return normal;
        }
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
    setOptions(newSymbol,
        new IBuiltInSymbol[] {S.AccuracyGoal, S.Assumptions, S.GenerateConditions,
            S.GeneratedParameters, S.Method, S.PerformanceGoal, S.PrecisionGoal, S.SeriesTermGoal,
            S.WorkingPrecision},
        new IExpr[] {S.Automatic, S.$Assumptions, S.Automatic, S.None, S.Automatic,
            S.$PerformanceGoal, S.Automatic, S.Automatic, S.Automatic});
  }
}
