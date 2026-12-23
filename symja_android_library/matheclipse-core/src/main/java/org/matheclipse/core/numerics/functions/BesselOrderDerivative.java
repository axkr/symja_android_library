package org.matheclipse.core.numerics.functions;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.external.apfloat.ApcomplexBesselOrderMath;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The derivative of a Bessel function with respect to its order,
 * <code>Derivative(1, 0)[f][nu, z]</code> for <code>f = BesselJ, BesselI, BesselY, BesselK</code>
 * at numbers: from the power series
 * <code>d/dnu ((z/2)^nu Sum(s^k (z^2/4)^k/(k! Gamma(k+nu+1)))) = Log(z/2) f - (z/2)^nu Sum(s^k (z^2/4)^k PolyGamma(k+nu+1)/(k! Gamma(k+nu+1)))</code>,
 * <code>s = -1</code> for <code>BesselJ</code> and <code>1</code> for <code>BesselI</code>.
 * <code>BesselY</code> and <code>BesselK</code> of a non-integer order are the derivatives of
 * their connection formulas with the functions of the orders <code>nu</code> and
 * <code>-nu</code>.
 */
public final class BesselOrderDerivative {

  /** The digits of the series which are added to those of a machine result. */
  private static final long MACHINE_DIGITS = 30L;

  private BesselOrderDerivative() {}

  /**
   * <code>Derivative(1, 0)[function][nu, z]</code> for numbers <code>nu</code> and
   * <code>z</code>, one of them inexact.
   *
   * @return {@link F#NIL} if the derivative isn't computed here
   */
  public static IExpr derivative(IExpr function, IExpr nu, IExpr z, EvalEngine engine) {
    if (!(function == S.BesselJ || function == S.BesselI || function == S.BesselY
        || function == S.BesselK)) {
      return F.NIL;
    }
    if (!nu.isNumber() || !z.isNumber() || !(nu.isInexactNumber() || z.isInexactNumber())) {
      return F.NIL;
    }
    boolean machine = isMachine(nu) || isMachine(z);
    long digits = machine ? ParserConfig.MACHINE_PRECISION
        : Math.min(precisionOf(nu), precisionOf(z));
    if ((function == S.BesselY || function == S.BesselK) && isNonNegativeInteger(nu)) {
      return integerOrder(function, ((INumber) nu).apcomplexValue().real().intValue(), z, machine,
          digits, engine);
    }
    long work = machine ? MACHINE_DIGITS : digits + 10L;
    Apcomplex order = ((INumber) nu).apcomplexValue();
    Apcomplex argument = ((INumber) z).apcomplexValue();
    if (argument.real().signum() == 0 && argument.imag().signum() == 0) {
      return F.NIL;
    }
    // the terms grow like Exp(|z|) before they decrease: guard digits for the cancellation
    long extra = (long) Math.ceil(ApcomplexMath.abs(argument).doubleValue() / Math.log(10.0)) + 5L;
    if ((function == S.BesselY || function == S.BesselK) && order.imag().signum() == 0) {
      // the connection formulas divide by Sin(nu Pi)^2: next to an integer order they cancel
      // twice the digits of the distance to it
      Apfloat re = order.real();
      Apfloat distance = ApfloatMath.abs(re.subtract(new Apfloat(Math.rint(re.doubleValue()))));
      if (distance.signum() != 0 && distance.scale() < 0) {
        extra += 2L * (-distance.scale()) + 5L;
      }
    }
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(work + extra);
    order = h.valueOf(order);
    argument = h.valueOf(argument);
    Apcomplex value;
    try {
      if (function == S.BesselJ || function == S.BesselI) {
        value = ApcomplexBesselOrderMath.firstKind(order, argument, function == S.BesselJ, h,
            engine::checkTimeLimit);
      } else {
        value = ApcomplexBesselOrderMath.secondKind(order, argument, function == S.BesselY, h,
            engine::checkTimeLimit);
      }
    } catch (ArithmeticException ae) {
      return F.NIL;
    }
    if (value == null) {
      return F.NIL;
    }
    if (machine) {
      double re = value.real().doubleValue();
      double im = value.imag().doubleValue();
      return im == 0.0 ? F.num(re) : F.complexNum(re, im);
    }
    value = value.precision(digits);
    return value.imag().signum() == 0 ? F.num(value.real()) : F.complexNum(value);
  }

  /** The largest integer order whose derivative is the finite sum of the integer order. */
  private static final int MAX_INTEGER_ORDER = 1000;

  private static boolean isNonNegativeInteger(IExpr nu) {
    if (!nu.isReal()) {
      return false;
    }
    Apfloat value = ((INumber) nu).apcomplexValue().real();
    return value.signum() >= 0 && value.isInteger()
        && value.compareTo(new Apfloat(MAX_INTEGER_ORDER)) <= 0;
  }

  /**
   * The order derivative at an integer order <code>n &gt;= 0</code>:
   * <code>-Pi/2 J_n(z) + n!/2 (z/2)^-n Sum((z/2)^k Y_k(z)/(k! (n-k)), {k, 0, n-1})</code> for
   * <code>BesselY</code>,
   * <code>n!/2 (z/2)^-n Sum((z/2)^k K_k(z)/(k! (n-k)), {k, 0, n-1})</code> for <code>BesselK</code>.
   */
  private static IExpr integerOrder(IExpr function, int n, IExpr z, boolean machine, long digits,
      EvalEngine engine) {
    IExpr half = F.Times(F.C1D2, z);
    org.matheclipse.core.interfaces.IASTAppendable sum = F.PlusAlloc(n + 1);
    for (int k = 0; k < n; k++) {
      sum.append(F.Times(F.Power(half, F.ZZ(k)), F.binaryAST2(function, F.ZZ(k), z),
          F.Power(F.Times(F.Factorial(F.ZZ(k)), F.ZZ(n - k)), F.CN1)));
    }
    IExpr finite = F.Times(F.C1D2, F.Factorial(F.ZZ(n)), F.Power(half, F.ZZ(-n)), sum.oneIdentity0());
    IExpr derivative = function == S.BesselY
        ? F.Plus(F.Times(F.CN1D2, S.Pi, F.BesselJ(F.ZZ(n), z)), finite)
        : finite;
    IExpr value = machine ? engine.evalN(derivative) : engine.evalN(derivative, digits);
    return value.isNumber() ? value : F.NIL;
  }

  /** A finite <code>double</code> based number. */
  private static boolean isMachine(IExpr x) {
    return x.isInexactNumber() && x.isDoubleNumber();
  }

  private static long precisionOf(IExpr x) {
    if (!x.isInexactNumber()) {
      return Long.MAX_VALUE;
    }
    return ((INumber) x).apcomplexValue().precision();
  }
}
