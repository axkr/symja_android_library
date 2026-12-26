package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class AsymptoticIntegrate extends AbstractFunctionOptionEvaluator {

  /** The time for the exact integral and its series. */
  private static final long EXACT_INTEGRAL_MILLIS = 5000;

  public AsymptoticIntegrate() {}

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    return OptionArgs.underAssumptions(options[0], engine,
        () -> compute(ast, argSize, options, engine));
  }

  private @AllowNIL IExpr compute(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {

    IExpr integrand = ast.arg1();
    IExpr integrateSpec = ast.arg2();
    IExpr asympSpec = ast.arg3();

    // 1. Parse the asymptotic specification into variable, point, and order
    IExpr asympVar = F.NIL;
    IExpr asympPoint = F.NIL;

    // Default to 1 to compute the leading asymptotic term if no order is specified
    int order = 1;

    if (asympSpec.isRule()) {
      asympVar = asympSpec.first();
      asympPoint = asympSpec.second();
    } else if (asympSpec.isList() && ((IAST) asympSpec).argSize() >= 2) {
      IAST listSpec = (IAST) asympSpec;
      asympVar = listSpec.arg1();
      asympPoint = listSpec.arg2();
      if (listSpec.argSize() >= 3 && listSpec.arg3().isInteger()) {
        order = listSpec.arg3().toIntDefault();
      }
    } else if (asympSpec.isSymbol()) {
      asympVar = asympSpec;
      asympPoint = S.Infinity;
    }

    if (asympVar.isNIL() || asympPoint.isNIL()) {
      return F.NIL;
    }

    // Determine if the asymptotic variable bounds the integration domain
    boolean isDefiniteWithAsympBounds = false;
    if (integrateSpec.isList()) {
      IAST list = (IAST) integrateSpec;
      if (list.argSize() >= 2 && !list.arg2().isFree(asympVar)) {
        isDefiniteWithAsympBounds = true;
      }
      if (list.argSize() >= 3 && !list.arg3().isFree(asympVar)) {
        isDefiniteWithAsympBounds = true;
      }
    }

    // Indefinite integration strictly limits to 'order'.
    // Definite integration with an asymptotic bound mathematically increases the degree by 1.
    int exactResultOrder = order;
    if (isDefiniteWithAsympBounds) {
      // an integral of z^order at a finite point, but of x^(-order) at infinity
      exactResultOrder += asympPoint.isDirectedInfinity() ? -1 : 1;
    }

    final IExpr leading = AsymptoticExpansion.integral(integrand, integrateSpec, asympVar,
        asympPoint, order, engine);
    if (leading.isPresent()) {
      if (leading == S.Undefined) {
        // the integral doesn't converge
        return F.NIL;
      }
      return leading;
    }
    if (!integrateSpec.isList() && !integrateSpec.equals(asympVar)
        && !asympPoint.isDirectedInfinity()) {
      // the exact antiderivative may contain a constant which diverges, like E^(x*t)/x
      final IExpr variable = asympVar;
      final IExpr point = asympPoint;
      final int terms = order;
      final IExpr termByTerm = TimeLimits.callOrNil(engine,
          () -> termByTermIntegral(integrand, integrateSpec, variable, point, terms,
              F.List(variable, point, F.ZZ(terms)), engine),
          EXACT_INTEGRAL_MILLIS);
      if (termByTerm.isPresent()) {
        return termByTerm;
      }
    }

    IAST seriesSpec = F.List(asympVar, asympPoint, F.ZZ(exactResultOrder));

    // ==============================================================================
    // STRATEGY 1: EXACT SOLUTION -> SERIES EXPANSION
    // Try computing the exact integral first. The order is applied strictly to the
    // resulting expression based on the boundary rule above.
    // ==============================================================================
    // The exact integral may be too large to expand, like the one of ArcTan(3*x)*Sqrt(2+x); then
    // the strategy below takes over
    final IExpr variable = asympVar;
    final IExpr point = asympPoint;
    IExpr exactSeries = TimeLimits.callOrNil(engine, () -> {
      IExpr exactIntegral = engine.evaluate(F.Integrate(integrand, integrateSpec));
      IExpr condition = S.True;
      if (exactIntegral.isAST(S.ConditionalExpression, 3)) {
        // a condition which holds at the expansion point holds in a neighbourhood of it, like
        // x<-1||x>0 at Infinity; one free of the variable stays with the series
        condition = exactIntegral.second();
        exactIntegral = exactIntegral.first();
        if (!condition.isFree(variable)) {
          if (!engine.evalQuiet(F.subst(condition, variable, point)).isTrue()) {
            return F.NIL;
          }
          condition = S.True;
        }
      }
      if (exactIntegral.isPresent() && exactIntegral.isFreeAST(S.Integrate)) {
        IExpr seriesRes = engine.evaluate(F.Series(exactIntegral, seriesSpec));
        if (seriesRes.isPresent() && !seriesRes.isAST(S.Series)) {
          IExpr normal = engine.evaluate(seriesRes.normal(false));
          if (normal.isZero() && !exactIntegral.isZero() && point.isDirectedInfinity()) {
            // no term up to the order says nothing about the integral
            return F.NIL;
          }
          return condition.isTrue() ? normal
              : engine.evaluate(F.ConditionalExpression(normal, condition));
        }
      }
      return F.NIL;
    }, EXACT_INTEGRAL_MILLIS);
    if (exactSeries.isPresent()) {
      return exactSeries;
    }

    // ==============================================================================
    // STRATEGY 2: INTEGRAND EXPANSION (Term-by-term integration)
    // Invoked if Exact Integration fails. We compute the asymptotic expansion of
    // the integrand first, integrate, and then enforce the target order limit.
    // ==============================================================================
    return termByTermIntegral(integrand, integrateSpec, asympVar, asympPoint, order, seriesSpec,
        engine);
  }

  /**
   * The integral of the series of the <code>integrand</code> to the given <code>order</code>,
   * truncated by <code>seriesSpec</code>.
   *
   * @return {@link F#NIL} if the series or its integral isn't found
   */
  @AllowNIL
  private static IExpr termByTermIntegral(IExpr integrand, IExpr integrateSpec, IExpr asympVar,
      IExpr asympPoint, int order, IAST seriesSpec, EvalEngine engine) {
    IAST integrandSeriesSpec = F.List(asympVar, asympPoint, F.ZZ(order));
    IExpr expandedIntegrand = engine.evaluate(F.Series(integrand, integrandSeriesSpec));

    if (expandedIntegrand.isPresent() && !expandedIntegrand.isAST(S.Series)) {
      IExpr normalIntegrand = engine.evaluate(expandedIntegrand.normal(false));
      IExpr termByTermIntegral = engine.evaluate(F.Integrate(normalIntegrand, integrateSpec));

      if (termByTermIntegral.isPresent() && !termByTermIntegral.isAST(S.Integrate)) {
        // Truncate the term-by-term integral strictly to the calculated target order
        IExpr truncatedSeries = engine.evaluate(F.Series(termByTermIntegral, seriesSpec));
        if (truncatedSeries.isPresent() && !truncatedSeries.isAST(S.Series)) {
          return engine.evaluate(truncatedSeries.normal(false));
        }
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
    setOptions(newSymbol,
        new IBuiltInSymbol[] {S.Assumptions, S.GenerateConditions, S.Method, S.PerformanceGoal},
        new IExpr[] {S.$Assumptions, S.Automatic, S.Automatic, S.$PerformanceGoal});
  }
}
