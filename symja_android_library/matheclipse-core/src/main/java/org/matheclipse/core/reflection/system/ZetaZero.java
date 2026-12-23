package org.matheclipse.core.reflection.system;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatZetaZeroSearch;

public class ZetaZero extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    final IExpr arg1 = ast.arg1();
    final int index = arg1.isInteger() ? arg1.toIntDefault() : 0;
    if (index == 0 || index == Integer.MIN_VALUE) {
      if (arg1.isNumber()) {
        // ZetaZero(0) and ZetaZero(3.0) - Nonzero integer expected at position `1` in `2`.
        return Errors.printPositionMessage(S.ZetaZero, "intnz", ast, 1, engine);
      }
      return F.NIL;
    }
    // ZetaZero(-k) is the conjugate of the k-th zero
    final boolean conjugate = index < 0;
    final int k = Math.abs(index);
    if (conjugate && ast.isAST2()) {
      return F.NIL;
    }

    final boolean arbitrary = engine.isArbitraryMode();
    final boolean doubleMode = engine.isDoubleMode();
    if (!arbitrary && !doubleMode) {
      // keep symbolic if not evaluated numerically (e.g. via N(...))
      return F.NIL;
    }

    try {
      final long precision =
          (arbitrary ? EvalEngine.getApfloat() : EvalEngine.getApfloatDouble()).precision();

      Apfloat imaginaryPart;
      if (ast.isAST2()) {
        final double tMinDouble = ast.arg2().evalfNaN();
        if (Double.isNaN(tMinDouble) || Double.isInfinite(tMinDouble)) {
          return F.NIL;
        }
        imaginaryPart = ApfloatZetaZeroSearch.imaginaryPartAbove(k, tMinDouble, precision);
      } else {
        imaginaryPart = ApfloatZetaZeroSearch.imaginaryPart(k, precision);
      }
      if (conjugate) {
        imaginaryPart = imaginaryPart.negate();
      }
      if (arbitrary) {
        final Apfloat half = new Apfloat("0.5", precision);
        return F.complexNum(new Apcomplex(half, imaginaryPart.precision(precision)));
      }
      return F.complexNum(0.5, imaginaryPart.doubleValue());
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.ZetaZero, rex, engine);
    }
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NHOLDFIRST, Attribute.NUMERICFUNCTION);
  }
}
