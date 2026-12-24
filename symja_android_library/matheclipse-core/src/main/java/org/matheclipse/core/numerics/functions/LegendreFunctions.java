package org.matheclipse.core.numerics.functions;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.NumericComputationException;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.external.apfloat.ApcomplexLegendreMath;
import org.matheclipse.external.apfloat.ApfloatNumbers;

/**
 * <code>LegendreP(n, m, type, z)</code> and <code>LegendreQ(n, m, type, z)</code> for inexact
 * numbers of any degree and order, in machine or in arbitrary precision.
 */
public final class LegendreFunctions {

  private LegendreFunctions() {}

  /** The kernels of {@link ApcomplexLegendreMath}. */
  @FunctionalInterface
  private interface Kernel {
    Apcomplex apply(Apcomplex n, Apcomplex m, int type, Apcomplex z, long precision);
  }

  /**
   * <code>LegendreP(n, m, type, z)</code>.
   *
   * @return {@link F#NIL} if an argument is no number or the function has no finite value
   */
  public static @AllowNIL IExpr legendreP(INumber n, IExpr m, int type, IExpr z) {
    return evaluate(ApcomplexLegendreMath::legendreP, n, m, type, z);
  }

  /**
   * <code>LegendreQ(n, m, type, z)</code>.
   *
   * @return {@link F#NIL} if an argument is no number or the function has no finite value
   */
  public static @AllowNIL IExpr legendreQ(INumber n, IExpr m, int type, IExpr z) {
    return evaluate(ApcomplexLegendreMath::legendreQ, n, m, type, z);
  }

  /** The binary value of a machine number: next to 1 or -1 the function depends on all its bits. */
  private static Apcomplex exactValue(INumber x) {
    if (x.isMachineNumber()) {
      final double re = x.reDoubleValue();
      final double im = x.imDoubleValue();
      if (Double.isFinite(re) && Double.isFinite(im)) {
        return new Apcomplex(ApfloatNumbers.exactBinaryValue(re),
            ApfloatNumbers.exactBinaryValue(im));
      }
    }
    return x.apcomplexValue();
  }

  private static @AllowNIL IExpr evaluate(Kernel kernel, INumber n, IExpr m, int type, IExpr z) {
    if (!(m instanceof INumber) || !(z instanceof INumber)) {
      return F.NIL;
    }
    final Apcomplex degree = n.apcomplexValue();
    final Apcomplex order = ((INumber) m).apcomplexValue();
    final Apcomplex argument = exactValue((INumber) z);
    boolean machine = n.isMachineNumber() || m.isMachineNumber() || z.isMachineNumber();
    long precision = Math.min(degree.precision(), Math.min(order.precision(), argument.precision()));
    if (precision == Apfloat.INFINITE) {
      machine = true;
    }
    if (machine) {
      precision = EvalEngine.getApfloatDouble().precision();
    }
    try {
      final Apcomplex value = kernel.apply(degree, order, type, argument, precision);
      final boolean isReal = value.imag().signum() == 0 && n instanceof IReal && m instanceof IReal
          && z instanceof IReal;
      if (machine) {
        return isReal ? F.num(value.real().doubleValue()) : ComplexNum.machine(value);
      }
      return isReal ? F.num(value.real()) : F.complexNum(value);
    } catch (ArithmeticException | NumericComputationException e) {
      if (Config.SHOW_STACKTRACE) {
        e.printStackTrace();
      }
      return F.NIL;
    }
  }
}
