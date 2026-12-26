package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Implements the PowerRange function.
 * 
 */
public class PowerRange extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr start;
    IExpr limit;
    IExpr ratio;

    if (ast.isAST1()) {
      start = F.C1;
      limit = ast.arg1();
      ratio = F.C10;
    } else if (ast.isAST2()) {
      start = ast.arg1();
      limit = ast.arg2();
      ratio = F.C10;
    } else if (ast.isAST3()) {
      start = ast.arg1();
      limit = ast.arg2();
      ratio = ast.arg3();
    } else {
      return F.NIL;
    }
    if (start.isNumericFunction(true) && limit.isNumericFunction(true)
        && ratio.isNumericFunction(true)) {
      return evaluateNumeric(start, limit, ratio, ast, engine);
    }
    return evaluateSymbolic(start, limit, ratio, ast, engine);
  }

  /** The absolute value of a numeric expression as a <code>double</code>. */
  private static double magnitude(IExpr x, EvalEngine engine) {
    if (x.isNumber()) {
      return x.abs().evalf();
    }
    return engine.evalDouble(F.Abs(x));
  }

  /**
   * The terms <code>start*ratio^k</code> for <code>k=0,1,2,...</code>. With <code>|ratio|&gt;1</code>
   * the terms grow and are listed while their absolute value is at most <code>|limit|</code>;
   * with <code>|ratio|&lt;1</code> they shrink and are listed while their absolute value is at
   * least <code>|limit|</code>.
   */
  private static @AllowNIL IExpr evaluateNumeric(IExpr start, IExpr limit, IExpr ratio, IAST ast,
      EvalEngine engine) {
    final double absLimit = magnitude(limit, engine);
    final double absRatio = magnitude(ratio, engine);
    if (Double.isNaN(absLimit) || Double.isNaN(absRatio)) {
      return F.NIL;
    }

    // an exact ratio is compared with 1 exactly: 1+1/10^17 grows although its double is 1.0
    final IExpr exactAbsRatio =
        ratio.isNumber() && ratio.isExactNumber() ? engine.evaluate(F.Abs(ratio)) : F.NIL;
    final boolean unitRatio = exactAbsRatio.isPresent() ? exactAbsRatio.isOne() : absRatio == 1.0;
    if (unitRatio || ratio.isZero()) {
      // the terms repeat or stay 0 and never pass the limit
      // Factor cannot be `1`.
      return Errors.printMessage(S.PowerRange, "factor", F.List(ratio), engine);
    }
    if (ratio.isInexactNumber() && !start.isInexactNumber()) {
      // an inexact ratio makes every term inexact, the first one too
      start = engine.evaluate(F.Times(start, ratio.divide(ratio)));
    }

    final boolean growing = exactAbsRatio.isPresent()
        ? engine.evaluate(F.Greater(exactAbsRatio, F.C1)).isTrue()
        : absRatio > 1.0;
    if (!growing && absLimit == 0.0) {
      // the terms never reach 0
      // Range specification in `1` does not have appropriate bounds.
      return Errors.printMessage(S.PowerRange, "range", F.List(ast), engine);
    }
    if (start.isZero()) {
      // every term is 0
      // Range specification in `1` does not have appropriate bounds.
      return Errors.printMessage(S.PowerRange, "range", F.List(ast), engine);
    }
    IASTAppendable result = F.ListAlloc();
    IExpr current = start;
    final boolean numbers = start.isNumber() && ratio.isNumber();
    final int maxIterations = engine.getIterationLimit();
    int count = 0;
    double previousMagnitude = Double.NaN;
    while (true) {
      int cmp;
      if (current.isRational() && limit.isRational()) {
        // exact terms near the limit compare exactly
        cmp = ((IRational) current).abs().compareTo(((IRational) limit).abs());
      } else {
        double absCurrent = magnitude(current, engine);
        if (Double.isNaN(absCurrent)) {
          return F.NIL;
        }
        if (!Double.isFinite(absCurrent)) {
          // the machine terms overflow before they pass the limit
          // Overflow occurred in computation.
          return Errors.printMessage(S.PowerRange, "ovfl", F.CEmptyList, engine);
        }
        if (absCurrent == previousMagnitude) {
          // the machine magnitudes stop changing, so they can't decide when the terms pass the
          // limit
          return F.NIL;
        }
        previousMagnitude = absCurrent;
        cmp = Double.compare(absCurrent, absLimit);
      }
      if (growing ? cmp > 0 : cmp < 0) {
        break;
      }
      result.append(current);
      current = numbers ? current.times(ratio) : engine.evaluate(F.Times(current, ratio));
      count++;
      if (maxIterations > 0 && count >= maxIterations) {
        IterationLimitExceeded.throwIt(count, ast);
      }
      engine.checkTimeLimit();
    }
    return result;
  }

  /** The most terms of a symbolic range, if there is no iteration limit. */
  private static final int MAX_TERMS = 10_000_000;

  /**
   * Logic for symbolic inputs. Solves for n in: start * ratio^n = limit
   */
  private static IExpr evaluateSymbolic(IExpr start, IExpr limit, IExpr ratio, IAST ast,
      EvalEngine engine) {
    // Edge case: start == limit -> {start}
    if (start.equals(limit)) {
      return F.List(start);
    }

    // Calculate quotient q = limit / start
    // We evaluate immediately to simplify fractions (e.g. y*x^2 / (y/x^2) -> x^4)
    IExpr q = engine.evaluate(F.Divide(limit, start));

    // Calculate Exponent n = Log[ratio, q]
    // We construct the Log AST.
    IExpr logExpr = F.Log(ratio, q);

    // Simplify the Logarithm to find the number of steps.
    // We use PowerExpand because standard Log simplification is conservative about branches.
    // PowerExpand allows Log(x^n) -> n*Log(x), which is needed here.
    // Ex: Log(Sqrt(x), x^10) -> Log(x^(1/2), x^10) -> 20
    IExpr nExpr = engine.evaluate(F.PowerExpand(logExpr));

    // Fallback: If PowerExpand didn't finish it (e.g. complex arithmetic), try Simplify.
    if (!nExpr.isInteger()) {
      nExpr = engine.evaluate(F.Simplify(nExpr));
    }

    // Generate list if n is a valid Integer
    if (nExpr.isInteger()) {
      int n = nExpr.toIntDefault();

      // Ensure n is non-negative and fits in memory limits
      final int iterationLimit = engine.getIterationLimit();
      if (n >= 0 && n < (iterationLimit < 0 ? Math.min(MAX_TERMS, Config.MAX_AST_SIZE)
          : iterationLimit)) {
        IASTAppendable result = F.ListAlloc(n + 1);
        IExpr current = start;

        // Iteratively multiply to preserve structural cancellations
        for (int i = 0; i <= n; i++) {
          engine.checkTimeLimit();
          result.append(current);
          if (i < n) {
            current = engine.evaluate(F.Times(current, ratio));
          }
        }
        return result;
      }
    } else {
      // Range specification in `1` does not have appropriate bounds.
      return Errors.printMessage(S.PowerRange, "range", F.List(ast));
    }

    // If we couldn't determine an integer number of steps, return NIL (unevaluated).
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_3;
  }
  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.putMessage(IPatternMatcher.SET, "factor", F.stringx("Factor cannot be `1`."));
    super.setUp(newSymbol);
  }

}
