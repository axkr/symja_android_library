package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.CN1;
import static org.matheclipse.core.expression.F.Factorial;
import static org.matheclipse.core.expression.F.Negate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Times;
import java.math.BigInteger;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.apfloat.NumericComputationException;
import org.hipparchus.complex.Complex;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.external.apfloat.ApcomplexHypergeometricMath;
import org.matheclipse.external.apfloat.ApcomplexOrthogonalPolynomialMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.DMath;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.HypergeometricJS;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import org.matheclipse.external.apfloat.ApcomplexAppellMath;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.parser.client.ParserConfig;

public class HypergeometricFunctions {

  /** The largest degree of a terminating hypergeometric series which is written out. */
  private static final int MAX_TERMINATING_DEGREE = 500;

  /**
   * The largest degree of a terminating hypergeometric series with machine number arguments which
   * is summed exactly.
   */
  private static final int MAX_MACHINE_TERMINATING_DEGREE = 5000;

  /**
   * The double nearest to the rational number <code>r</code>, ties to even, rounded once also in
   * the subnormal range: the quotient is taken in units of the last place of the result, which is
   * <code>2^-1074</code> for a subnormal result, and the remainder decides the rounding.
   *
   * @param r a rational number
   * @return the nearest double, or an infinity if <code>|r|</code> is too large
   */
  static double roundToDouble(IRational r) {
    return roundToDouble(r.toBigNumerator(), r.toBigDenominator());
  }

  /**
   * The double nearest to <code>numerator/denominator</code>, see {@link #roundToDouble(IRational)}.
   *
   * @param numerator the numerator
   * @param denominator a positive denominator, not necessarily coprime to the numerator
   */
  static double roundToDouble(BigInteger numerator, BigInteger denominator) {
    if (numerator.signum() == 0) {
      return 0.0;
    }
    final boolean negative = numerator.signum() < 0;
    numerator = numerator.abs();
    // 2^e <= |r| < 2^(e+1)
    int e = numerator.bitLength() - denominator.bitLength();
    if ((e >= 0 ? numerator.compareTo(denominator.shiftLeft(e))
        : numerator.shiftLeft(-e).compareTo(denominator)) < 0) {
      e--;
    }
    if (e > Double.MAX_EXPONENT) {
      return negative ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
    }
    // the exponent of the last place: 52 bits below the leading one, at least the smallest
    // subnormal
    int ulp = Math.max(e - 52, -1074);
    BigInteger scaledNumerator = ulp >= 0 ? numerator : numerator.shiftLeft(-ulp);
    BigInteger scaledDenominator = ulp >= 0 ? denominator.shiftLeft(ulp) : denominator;
    BigInteger[] qr = scaledNumerator.divideAndRemainder(scaledDenominator);
    BigInteger quotient = qr[0];
    int half = qr[1].shiftLeft(1).compareTo(scaledDenominator);
    if (half > 0 || (half == 0 && quotient.testBit(0))) {
      quotient = quotient.add(BigInteger.ONE);
    }
    // the quotient is at most 2^53 and exact as a double, so the scaling is exact
    double d = Math.scalb(quotient.doubleValue(), ulp);
    return negative ? -d : d;
  }

  /** The largest <code>c</code> of the logarithmic closed form of <code>2F1(1, b, c, z)</code>. */
  private static final int MAX_LOGARITHMIC_C = 100;

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AppellF1.setEvaluator(new AppellF1());
      S.CosIntegral.setEvaluator(new CosIntegral());
      S.CoshIntegral.setEvaluator(new CoshIntegral());
      S.ExpIntegralE.setEvaluator(new ExpIntegralE());
      S.ExpIntegralEi.setEvaluator(new ExpIntegralEi());
      S.FresnelC.setEvaluator(new FresnelC());
      S.FresnelS.setEvaluator(new FresnelS());
      S.GegenbauerC.setEvaluator(new GegenbauerC());
      S.Hypergeometric0F1.setEvaluator(new Hypergeometric0F1());
      S.Hypergeometric0F1Regularized.setEvaluator(new Hypergeometric0F1Regularized());
      S.Hypergeometric1F1.setEvaluator(new Hypergeometric1F1());
      S.Hypergeometric1F1Regularized.setEvaluator(new Hypergeometric1F1Regularized());
      S.Hypergeometric2F1.setEvaluator(new Hypergeometric2F1());
      S.Hypergeometric2F1Regularized.setEvaluator(new Hypergeometric2F1Regularized());
      S.HypergeometricPFQ.setEvaluator(new HypergeometricPFQ());
      S.HypergeometricU.setEvaluator(new HypergeometricU());
      S.LogIntegral.setEvaluator(new LogIntegral());
      S.SinIntegral.setEvaluator(new SinIntegral());
      S.SinhIntegral.setEvaluator(new SinhIntegral());
      S.WhittakerM.setEvaluator(new WhittakerM());
      S.WhittakerW.setEvaluator(new WhittakerW());
    }
  }

  private static class AppellF1 extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b1 = ast.arg2();
      IExpr b2 = ast.arg3();
      IExpr c = ast.arg4();
      IExpr z1 = ast.arg5();
      IExpr z2 = ast.get(6);
      return appellF1(a, b1, b2, c, z1, z2).eval(engine);
    }

    private static @AllowNIL IExpr appellF1(IExpr a, IExpr b1, IExpr b2, IExpr c, IExpr z1, IExpr z2) {
      // // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/04/03/02/0001/
      // if (b1.compareTo(b2) > 0) {
      // // MMA doesn't swap args
      // // permutation symmetry
      // return F.AppellF1(a, b2, b1, c, z1, z2);
      // }
      // if (z1.compareTo(z2) > 0) {
      // // MMA doesn't swap args
      // // permutation symmetry
      // return F.AppellF1(a, b1, b2, c, z2, z1);
      // }
      if (a.isZero()) {
        return F.Plus(F.C1, a);
      }
      if (z1.isZero() || b1.isZero()) {
        if (z2.isZero()) {
          return F.C1;
        }
        return F.Hypergeometric2F1(a, b2, c, z2);
      }
      if (z2.isZero() || b2.isZero()) {
        // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/03/03/0001/
        return F.Hypergeometric2F1(a, b1, c, z1);
      }
      if (z2.isOne()) {
        // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/03/04/
        return F.Times(F.Hypergeometric2F1(a, b1, F.Subtract(c, b2), z1),
            F.Hypergeometric2F1(a, b2, c, F.C1));
      }
      if (z1.isOne()) {
        // the same with the arguments exchanged
        return F.Times(F.Hypergeometric2F1(a, b2, F.Subtract(c, b1), z2),
            F.Hypergeometric2F1(a, b1, c, F.C1));
      }

      // avoid isPossibleZero for Rubi evaluation
      if (z1.subtract(z2).isZero()) {
        // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/03/05/0001/
        // Hypergeometric2F1(a, b1 + b2, c, z1)
        return F.Hypergeometric2F1(a, F.Plus(b1, b2), c, z1);
      }
      if (b1.subtract(b2).isZero() && z1.plus(z2).isZero()) {
        // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/03/05/0002/
        // HypergeometricPFQ({1/2+a/2,a/2,b1},{1/2+c/2,c/2},z1^2)
        return F.HypergeometricPFQ(F.list(F.Plus(F.C1D2, F.Divide(a, F.C2)), F.Divide(a, F.C2), b1), //
            F.list(F.Plus(F.C1D2, F.Divide(c, F.C2)), F.Divide(c, F.C2)), F.Sqr(z1));
      }
      if (b1.plus(b2).subtract(c).isZero()) {
        // https://functions.wolfram.com/HypergeometricFunctions/AppellF1/03/06/01/0001/
        // Hypergeometric2F1(a, b1, b1 + b2, (z1 - z2)/(1 - z2)) / (1 - z2)^a
        return F.Times( //
            F.Hypergeometric2F1(a, //
                b1, F.Plus(b1, b2), F.Divide(F.Subtract(z1, z2), F.Subtract(F.C1, z2))),
            F.Power(F.Subtract(F.C1, z2), F.Negate(a)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() != 6 || !ast.forAll(x -> x.isInexactNumber())) {
        return F.NIL;
      }
      IExpr result =
          appellF1(ast.arg1(), ast.arg2(), ast.arg3(), ast.arg4(), ast.arg5(), ast.get(6));
      if (result.isPresent()) {
        return engine.evaluate(result);
      }
      final boolean arbitraryMode = engine.isArbitraryMode();
      final long precision =
          arbitraryMode ? engine.getNumericPrecision() : ParserConfig.MACHINE_PRECISION;
      // additional digits for the evaluation, which are rounded away in the result
      final int digits = (int) precision + WorkingPrecision.GUARD_DIGITS;
      Apcomplex a = WorkingPrecision.apcomplex(ast.arg1(), digits);
      Apcomplex b1 = WorkingPrecision.apcomplex(ast.arg2(), digits);
      Apcomplex b2 = WorkingPrecision.apcomplex(ast.arg3(), digits);
      Apcomplex c = WorkingPrecision.apcomplex(ast.arg4(), digits);
      Apcomplex x = WorkingPrecision.apcomplex(ast.arg5(), digits);
      Apcomplex y = WorkingPrecision.apcomplex(ast.get(6), digits);
      Apcomplex value;
      try {
        // the series, its transformations and the arguments which are covered:
        // org.matheclipse.external.apfloat.ApcomplexAppellMath
        value = ApcomplexAppellMath.appellF1(a, b1, b2, c, x, y);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        // a branch cut, a pole, arguments for which there is no series, or a failure of apfloat
        Errors.rethrowsInterruptException(ex);
        try {
          // the Euler integral covers the branch cuts and large arguments if Re(c) > Re(a) > 0
          value = ApcomplexAppellMath.appellF1EulerIntegral(a, b1, b2, c, x, y, precision,
              !arbitraryMode);
        } catch (ArithmeticException | ApfloatRuntimeException integralException) {
          // the integral doesn't exist for these parameters or doesn't converge
          Errors.rethrowsInterruptException(integralException);
          return F.NIL;
        }
      }
      if (arbitraryMode) {
        return WorkingPrecision.round(value, precision);
      }
      double re = value.real().doubleValue();
      double im = value.imag().doubleValue();
      return im == 0.0 ? F.num(re) : F.complexNum(re, im);
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_6_6;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class CosIntegral extends AbstractFunctionEvaluator { // implements INumeric,
                                                                       // DoubleUnaryOperator {
    // CPD-OFF per-function evaluator boilerplate
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr x = ast.arg1();
        return x.isNonNegativeResult();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr temp = basicRewrite(z);
      if (temp.isPresent()) {
        return temp;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr z) {
      if (F.isExactZero(z)) {
        return F.CNInfinity;
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.C0;
        }
        if (z.isNegativeInfinity()) {
          return F.Times(F.CI, S.Pi);
        }
        if (z.isDirectedInfinity(F.CI) || z.isDirectedInfinity(F.CNI)) {
          return F.CInfinity;
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.cosIntegral();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class CoshIntegral extends AbstractFunctionEvaluator {

    // CPD-OFF per-function evaluator boilerplate
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr x = ast.arg1();
        return x.isNonNegativeResult();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr temp = basicRewrite(z);
      if (temp.isPresent()) {
        return temp;
      }
      // if (engine.isDoubleMode()) {
      // try {
      // double zDouble = Double.NaN;
      // try {
      // zDouble = z.evalf();
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(zDouble)) {
      // Complex zc = z.evalfc();
      // return F.complexNum(GammaJS.coshIntegral(zc));
      // } else {
      // if (F.isZero(zDouble)) {
      // return F.CNInfinity;
      // }
      // return F.complexNum(GammaJS.coshIntegral(new Complex(zDouble)));
      // }
      //
      // } catch (ThrowException te) {
      // LOGGER.debug("CoshIntegral.evaluate() failed", te);
      // return te.getValue();
      // } catch (ValidateException ve) {
      // return Errors.printMessage(ast.topHead(), ve, engine);
      // } catch (RuntimeException rex) {
      // LOGGER.log(engine.getLogLevel(), ast.topHead(), rex);
      // }
      // }
      return F.NIL;
    }
    // CPD-ON

    private static @AllowNIL IExpr basicRewrite(IExpr z) {
      if (F.isExactZero(z)) {
        return F.CNInfinity;
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.CInfinity;
        }
        if (z.isNegativeInfinity()) {
          return F.CInfinity;
        }
        if (z.isDirectedInfinity(F.CI)) {
          return F.Times(F.CPiHalf, F.CI);
        }
        if (z.isDirectedInfinity(F.CNI)) {
          return F.Times(F.CNPiHalf, F.CI);
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.coshIntegral();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class ExpIntegralE extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr x = ast.arg1();
        IExpr y = ast.arg2();
        if (x.isRealResult()) {
          if (y.isNonNegativeResult()) {
            if (y.isPositiveResult()) {
              // y>0
              return true;
            }
            if (x.greater(F.C1).isTrue()) {
              // y>=0 && x>1
              return true;
            }
          }
          if ((x.isNegative() || x.isZero()) && x.isIntegerResult() && y.isReal() && !y.isZero()) {
            return true;
          }
        }
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr v = ast.arg1();
        IExpr z = ast.arg2();
        if (v.isFraction() && ((IFraction) v).times(F.C2).isInteger()) {
          IExpr ni = ((IFraction) v).subtract(F.C1D2);
          int n = ni.toIntDefault();
          if (F.isPresent(n)) {
            IRational halfSubN = F.C1D2.subtract(n);
            if (n >= 0) {
              // https://functions.wolfram.com/GammaBetaErf/ExpIntegralE/03/01/02/0004/
              // ((-1)^n*Sqrt(Pi))/(z^(1/2-n)*Pochhammer(1/2,n))*Erfc(Sqrt(z))-Sum(z^k/Pochhammer(
              // 1/2-n,k+1),{k,0,-1+n})/E^z
              IExpr sum = engine.evaluate(F.sum(k -> {
                return F.Times(F.Power(z, k),
                    F.Power(F.Pochhammer(halfSubN, F.Plus(k, F.C1)), F.CN1));
              }, 0, n - 1));
              return F.Plus(
                  F.Times(F.Power(F.CN1, n), F.CSqrtPi, F.Power(z, F.Plus(F.CN1D2, ni)),
                      F.Power(F.Pochhammer(F.C1D2, ni), F.CN1), F.Erfc(F.Sqrt(z))),
                  F.Times(F.CN1, F.Power(F.Exp(z), F.CN1), sum));
            }
            // https://functions.wolfram.com/GammaBetaErf/ExpIntegralE/03/01/02/0014/
            // (1-Erf(Sqrt(z))*Gamma(1/2-n)+Sum(z^(1/2+k)/Pochhammer(1/2-n,1+k+n),{k,0,-1-n})/E^z-Sum(z^(1/2+k)/Pochhammer(1/2-n,1+k+n),{k,-n,-1})/E^z)/z^(1/2-n)
            IExpr sum1 =
                engine
                    .evaluate(F.sum(
                        k -> F.Times(F.Power(z, F.Plus(F.C1D2, k)),
                            F.Power(F.Pochhammer(halfSubN, F.Plus(F.C1, k, ni)), F.CN1)),
                        0, -1 - n));
            IExpr sum2 =
                engine
                    .evaluate(
                        F.sum(
                            k -> F.Times(F.Power(z, F.Plus(F.C1D2, k)),
                                F.Power(F.Pochhammer(halfSubN, F.Plus(F.C1, k, ni)), F.CN1)),
                            -n, -1));
            return F.Times(F.Power(z, F.Plus(F.CN1D2, ni)),
                F.Plus(F.Times(F.Subtract(F.C1, F.Erf(F.Sqrt(z))), F.Gamma(halfSubN)),
                    F.Times(F.Power(F.Exp(z), F.CN1), sum1),
                    F.Times(F.CN1, F.Power(F.Exp(z), F.CN1), sum2)));
          }
          return F.NIL;
        }
        if (v.isOne()) {
          // https://functions.wolfram.com/GammaBetaErf/ExpIntegralE/03/01/02/0007/
          return expIntegralE1Expanded(z);
        }
        if (v.isMinusOne()) {
          // https://functions.wolfram.com/GammaBetaErf/ExpIntegralE/03/01/02/0011/
          // (z+z^2)/(E^z*z^3)
          return F.Times(F.Plus(z, F.Sqr(z)), F.Power(F.Times(F.Exp(z), F.Power(z, F.C3)), F.CN1));
        }
        // Gamma(1-v,z)/z^(1-v)
        return F.Times(F.Power(z, F.Plus(F.CN1, v)), F.Gamma(F.Subtract(F.C1, v), z));
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      return basicRewrite(n, z);
    }

    private static @AllowNIL IExpr basicRewrite(IExpr n, IExpr z) {
      if (n.isZero()) {
        // 1/(E^z*z)
        return F.Power(F.Times(z, F.Power(S.E, z)), -1);
      }
      if (F.isExactZero(z)) {
        IExpr nRe = n.re();
        if (nRe.greaterThan(F.C1).isTrue()) {
          // 1/(n-1)
          return F.Power(F.Plus(n, F.CN1), -1);
        }
        if (nRe.lessThan(F.C1).isTrue() || n.isOne()) {
          return F.CComplexInfinity;
        }
        if (n.isNumber() && nRe.isOne()) {
          // z^(n-1) turns around 0
          return S.Indeterminate;
        }
      }
      // if (engine.isDoubleMode()) {
      // try {
      // double nDouble = Double.NaN;
      // double zDouble = Double.NaN;
      // try {
      // nDouble = n.evalf();
      // zDouble = z.evalf();
      // return F.complexNum(GammaJS.expIntegralE(new Complex(nDouble), new Complex(zDouble)));
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(nDouble) || Double.isNaN(zDouble)) {
      // Complex nc = n.evalfc();
      // Complex zc = z.evalfc();
      // return F.complexNum(GammaJS.expIntegralE(nc, zc));
      // }
      //
      // } catch (ThrowException te) {
      // LOGGER.debug("ExpIntegralE.evaluate() failed", te);
      // return te.getValue();
      // } catch (ValidateException ve) {
      // return Errors.printMessage(ast.topHead(), ve, engine);
      // } catch (RuntimeException rex) {
      // LOGGER.log(engine.getLogLevel(), ast.topHead(), rex);
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        IExpr temp = basicRewrite(n, z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        if (n.isOne() && ApfloatNumbers.isZeroValue(z.apcomplexValue())) {
          return F.CComplexInfinity;
        }
        return n.expIntegralE(z);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class ExpIntegralEi extends AbstractFunctionEvaluator { // implements INumeric,

    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 1 && ast.arg1().isRealResult();
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      return basicRewrite(z);
    }

    private static @AllowNIL IExpr basicRewrite(IExpr z) {
      if (F.isExactZero(z)) {
        return F.CNInfinity;
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.CInfinity;
        }
        if (z.isNegativeInfinity()) {
          return F.C0;
        }
        if (z.isDirectedInfinity(F.CI)) {
          return F.Times(F.CI, S.Pi);
        }
        if (z.isDirectedInfinity(F.CNI)) {
          // CPD-OFF special-value tables and numeric dispatch per function
          return F.Times(F.CNI, S.Pi);
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.expIntegralEi();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class FresnelC extends AbstractFunctionEvaluator {
    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 1 && ast.arg1().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        if (F.isExactZero(arg1)) {
          return F.C0;
        }
        if (engine.isNumericMode()) {
          return arg1.fresnelC();
        }
      }
      if (arg1.isDirectedInfinity()) {
        if (arg1.isInfinity()) {
          return F.C1D2;
        }
        if (arg1.isNegativeInfinity()) {
          return F.CN1D2;
        }
        if (arg1.equals(F.CIInfinity)) {
          return F.Divide(F.CI, F.C2);
          // CPD-ON
        }
        if (arg1.equals(F.CNIInfinity)) {
          return F.Divide(F.CNI, F.C2);
        }
        if (arg1.equals(F.CComplexInfinity)) {
          return S.Indeterminate;
        }
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Negate(F.FresnelC(negExpr));
      }
      IExpr restExpr = AbstractFunctionEvaluator.extractImaginaryUnit(arg1);
      if (restExpr.isPresent()) {
        return F.Times(F.CI, F.FresnelC(restExpr));
      // CPD-OFF special-value tables and numeric dispatch per function
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class FresnelS extends AbstractFunctionEvaluator {
    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 1 && ast.arg1().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        if (F.isExactZero(arg1)) {
          return F.C0;
        }
        if (engine.isNumericMode()) {
          return arg1.fresnelS();
        }
      }
      if (arg1.isDirectedInfinity()) {
        if (arg1.isInfinity()) {
          return F.C1D2;
        }
        if (arg1.isNegativeInfinity()) {
          return F.CN1D2;
        }
        if (arg1.equals(F.CIInfinity)) {
        // CPD-ON
          return F.Divide(F.CNI, F.C2);
        }
        if (arg1.equals(F.CNIInfinity)) {
          return F.Divide(F.CI, F.C2);
        }
        if (arg1.equals(F.CComplexInfinity)) {
          return S.Indeterminate;
        }
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Negate(F.FresnelS(negExpr));
      }
      IExpr restExpr = AbstractFunctionEvaluator.extractImaginaryUnit(arg1);
      if (restExpr.isPresent()) {
        return F.Times(F.CNI, F.FresnelS(restExpr));
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static final class GegenbauerC extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    /**
     * The recurrence relation of <code>GegenbauerC(n, l, z)</code> for an integer degree
     * <code>n &gt;= 0</code> and <code>l != 0</code>, and of
     * <code>GegenbauerC(n, z) == 2/n*ChebyshevT(n, z)</code> for <code>n &gt;= 1</code>, or
     * <code>null</code>.
     */
    private static PolynomialFunctions.ApcomplexFunction recurrence(IAST ast) {
      final int n = PolynomialFunctions.inexactIntegerDegree(ast);
      if (ast.argSize() == 2 && n >= 1) {
        return precision -> ApcomplexOrthogonalPolynomialMath
            .chebyshevT(n, PolynomialFunctions.apcomplex(ast.arg2()), precision)
            .multiply(new Aprational(new Apint(2), new Apint(n)));
      }
      if (ast.argSize() != 3 || n < 0 || ast.arg2().isZero()) {
        return null;
      }
      return precision -> ApcomplexOrthogonalPolynomialMath.gegenbauerC(n,
          PolynomialFunctions.apcomplex(ast.arg2()), PolynomialFunctions.apcomplex(ast.arg3()),
          precision);
    }


    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        if (n.isIntegerResult()) {
          return true;
        }
        IExpr z = ast.arg2();
        return z.greaterEqual(F.CN1).isTrue();
      }
      if (ast.argSize() == 3) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        if (n.isIntegerResult() && m.isIntegerResult()) {
          return true;
        }
        if (n.isRealResult() && m.isRealResult()) {
          IExpr z = ast.arg3();
          if (z.greater(F.CN1).isTrue()) {
            IExpr temp = F.Plus(F.Times(F.C2, m), n).eval();
            if (temp.isReal() && !temp.isInteger()) {
              // n+2*m is not an integer
              return true;
            }
            if (temp.isPositiveResult()) {
              // n+2*m > 0
              return true;
            }
            return true;
          }
        }
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        // (2*Cos(n*ArcCos(z)))/n
        return F.Times(F.C2, F.Power(n, F.CN1), F.Cos(F.Times(n, F.ArcCos(z))));
      }
      if (ast.isAST3()) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        if (ast.arg3().isZero()) {
          // GegenbauerC(n, m, 0)
          // https://functions.wolfram.com/HypergeometricFunctions/GegenbauerC3General/03/01/01/0001/
          // (2^n*Sqrt(Pi)*Gamma(m+n/2))/(Gamma(m)*Gamma(1/2-n/2)*Gamma(1+n))
          F.Times(F.Power(F.C2, n), F.CSqrtPi, F.Gamma(F.Plus(m, F.Times(F.C1D2, n))),
              F.Power(F.Times(F.Gamma(m), F.Gamma(F.Plus(F.C1D2, F.Times(F.CN1D2, n))),
                  F.Gamma(F.Plus(F.C1, n))), F.CN1));
        }
        if (ast.arg3().isOne()) {
          // GegenbauerC(n, m, 1)
          // https://functions.wolfram.com/HypergeometricFunctions/GegenbauerC3General/03/01/01/0002/
          // Gamma(2*m+n)/(Gamma(2*m)*Gamma(1+n))
          return F.Times(
              F.Power(F.Times(F.Gamma(F.Times(F.C2, m)), F.Gamma(F.Plus(F.C1, n))), F.CN1),
              F.Gamma(F.Plus(F.Times(F.C2, m), n)));
        }
        if (ast.arg3().isMinusOne()) {
          // GegenbauerC(n, m, -1)
          // https://functions.wolfram.com/HypergeometricFunctions/GegenbauerC3General/03/01/01/0003/
          // (Cos((m+n)*Pi)*Gamma(2*m+n)*Sec(m*Pi))/(Gamma(2*m)*Gamma(1+n))
          return F.Times(F.Cos(F.Times(F.Plus(m, n), F.Pi)),
              F.Power(F.Times(F.Gamma(F.Times(F.C2, m)), F.Gamma(F.Plus(F.C1, n))), F.CN1),
              F.Gamma(F.Plus(F.Times(F.C2, m), n)), F.Sec(F.Times(m, F.Pi)));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      IExpr n = ast.arg1();

      if (ast.size() == 4) {
        // GegenbauerC(n, l, z)
        IExpr l = ast.arg2();
        IExpr z = ast.arg3();
        if (n.isInteger() && n.isNegative() && l.isFraction() && l.isNegative()) {
          final IExpr l2 = engine.evaluate(F.Times(F.C2, l));
          if (l2.isInteger()) {
            // l = -1/2, -3/2, ...: the poles of Gamma(2*l), n! and the hypergeometric function
            // cancel; the limit for the degree n is the polynomial of the degree -n-2*l
            return F.GegenbauerC(F.Negate(F.Plus(n, l2)), l, z);
          }
        }
        if (l.isNumber() && n.isInteger() && !n.isNegative() && !(n.isZero() && l.isZero())) {
          // the values of the polynomial, without the poles of the Gamma functions below
          if (z.isZero()) {
            if (((IInteger) n).isOdd()) {
              return F.C0;
            }
            // (-1)^(n/2)*Pochhammer(l,n/2)/(n/2)!
            final IExpr half = F.Times(F.C1D2, n);
            return F.Times(F.Power(F.CN1, half), F.Pochhammer(l, half),
                F.Power(F.Factorial(half), F.CN1));
          }
          if (z.isOne() || z.isMinusOne()) {
            // z^n*Pochhammer(2*l,n)/n!
            return F.Times(F.Power(z, n), F.Pochhammer(F.Times(F.C2, l), n),
                F.Power(F.Factorial(n), F.CN1));
          }
        }
        if (l.isNumber() && n.isNumber()) {
          if (z.isZero()) {
            // https://functions.wolfram.com/Polynomials/GegenbauerC3/03/01/01/0001/
            // (2^n*Sqrt(Pi)*Gamma(n/2+l))/(Gamma(1/2*(1-n))*Gamma(n+1)*Gamma(l))
            return F.Times(F.Power(F.C2, n), F.CSqrtPi,
                F.Power(F.Times(F.Gamma(F.Times(F.C1D2, F.Subtract(F.C1, n))),
                    F.Gamma(F.Plus(n, F.C1)), F.Gamma(l)), F.CN1),
                F.Gamma(F.Plus(F.Times(F.C1D2, n), l)));
          }
          if (z.isOne()) {
            // https://functions.wolfram.com/Polynomials/GegenbauerC3/03/01/01/0002/
            // Gamma(2*l+n)/(Gamma(2*l)*Gamma(1+n))
            IExpr v1 = F.Times(F.C2, l);
            return F.Times(F.Power(F.Gamma(F.Plus(F.C1, n)), F.CN1), F.Power(F.Gamma(v1), F.CN1),
                F.Gamma(F.Plus(n, v1)));
          }
          if (z.isMinusOne()) {
            if (((INumber) l).re().isLT(F.C1D2)) {
              // https://functions.wolfram.com/Polynomials/GegenbauerC3/03/01/01/0003/
              // (Cos[Pi*(l+n)]*Gamma[2*l+n]*Sec[Pi*l])/(Gamma[2*l]*Gamma[1+n])
              IExpr v1 = F.Times(F.C2, l);
              return F.Times(F.Cos(F.Times(F.Plus(l, n), F.Pi)),
                  F.Power(F.Gamma(F.Plus(F.C1, n)), F.CN1), F.Power(F.Gamma(v1), F.CN1),
                  F.Gamma(F.Plus(n, v1)), F.Sec(F.Times(l, F.Pi)));
            } else if (((INumber) l).re().isGT(F.C1D2)) {
              // https://functions.wolfram.com/Polynomials/GegenbauerC3/03/01/01/0004/
              return F.CComplexInfinity;
            }
          }
        }

        if (l.isInteger() && l.isNegative() && n.isNumber() && !((INumber) n).isNumIntValue()) {
          // Gamma(2*l+n)/(Gamma(2*l)*n!) with the pole of Gamma(2*l) only
          return n.isInexactNumber() || z.isInexactNumber() ? F.CD0 : F.C0;
        }
        if (n.isInteger() && n.isNegative() && l.isNumber() && !l.isZero()) {
          // Gamma(2*l+n)/(Gamma(2*l)*n!) with the pole of n!: it stays finite only if 2*l+n is
          // another pole and 2*l isn't. For l = -1/2, -3/2, ... the hypergeometric function has a
          // pole too, and the value isn't 0
          final IExpr l2 = engine.evaluate(F.Times(F.C2, l));
          final IExpr lower = engine.evaluate(F.Plus(l, F.C1D2));
          if (!(lower.isNumIntValue() && !lower.isPositive()) && !(l2.isNumIntValue() && l2.isPositive()
              && !engine.evaluate(F.Plus(l2, n)).isPositive())) {
            return l.isInexactNumber() ? F.CD0 : F.C0;
          }
        }
        if (l.isInexactNumber() && !z.isNumber() && n.toIntDefault() > 0
            && (l.isNumEqualRational(F.C1D2) || l.toIntDefault() > 0)) {
          // the inexact parameter makes the coefficients of the polynomial inexact
          ISymbol variable = F.Dummy("z");
          IExpr exact = l.isNumEqualRational(F.C1D2) ? F.C1D2 : F.ZZ(l.toIntDefault());
          IExpr polynomial =
              engine.evaluate(F.Expand(F.Together(F.GegenbauerC(n, exact, variable))));
          return F.subst(PolynomialFunctions.inexactCoefficients(polynomial, F.List(l), engine),
              variable, z);
        }
        if (l.isNumEqualRational(F.C1D2)) {
          return F.LegendreP(n, z);
        }

        int lInt = l.toIntDefault();
        if (lInt >= 0) {
          switch (lInt) {
            case 0:
              return F.C0;
            case 1:
              return F.ChebyshevU(n, z);
            case 2:
              // ((-2 - n)*ChebyshevU(n, z) + z*(1 + n)*ChebyshevU(1 + n, z))/(2*(-1 + z^2))
              return F.Times(F.C1D2, F.Power(F.Plus(F.CN1, F.Sqr(z)), -1),
                  F.Plus(F.Times(F.Plus(F.CN2, F.Negate(n)), F.ChebyshevU(n, z)),
                      F.Times(F.Plus(F.C1, n), z, F.ChebyshevU(F.Plus(F.C1, n), z))));
          }
        }
        if (n.isZero()) {
          return F.C1;
        }
        int nInt = n.toIntDefault();
        if (nInt > PolynomialFunctions.MAX_ARBITRARY_RECURRENCE_DEGREE
            && (l.isInexactNumber() || z.isInexactNumber())) {
          // beyond the recurrence: a sum of that many terms
          return F.NIL;
        }
        if (nInt > 0) {
          // Sum(((-1)^k*Pochhammer(l, n - k)*(2*z)^(n - 2*k))/(k!*(n - 2*k)!), {k, 0, Floor(n/2)})
          return F.sum(k -> F.Times(F.Power(-1, k),
              F.Power(F.Times(F.C2, z), F.Plus(F.Times(F.CN2, k), n)), F.Power(F.Factorial(k), -1),
              F.Power(F.Factorial(F.Plus(F.Times(F.CN2, k), n)), -1),
              F.Pochhammer(l, F.Plus(F.Negate(k), n))), 0, nInt / 2);
        }
        return F.NIL;
      }
      // GegenbauerC(n, z)
      IExpr z = ast.arg2();
      int nInt = n.toIntDefault();
      if (F.isPresent(nInt)) {
        if (nInt == 0) {
          Errors.printMessage(S.GegenbauerC, "infy", F.List(F.Divide(F.C1, F.C0)), engine);
          return F.CComplexInfinity;
        }
        if (nInt == 1) {
          // 2*z
          return F.Times(F.C2, z);
        }
        if (nInt == 2) {
          // 2*z^2 - 1
          return F.Plus(F.CN1, F.Times(F.C2, F.Sqr(z)));
        }
        if (nInt > 2) {
          // (2^n/n)*z^n + Sum(((-1)^k*(n - k - 1)!*(2*z)^(n - 2*k))/(k! * (n -
          // 2*k)!), {k, 1, Floor(n/2)})
          int floorND2 = nInt / 2;
          return Plus(Times(Power(C2, n), Power(n, -1), Power(z, n)),
              F.sum(k -> Times(Power(CN1, k), Power(Times(C2, z), Plus(Times(F.CN2, k), n)),
                  Power(Times(Factorial(k), Factorial(Plus(Times(F.CN2, k), n))), -1),
                  Factorial(Plus(CN1, Negate(k), n))), 1, floorND2));
        }
      }

      int zInt = z.toIntDefault();
      if (F.isPresent(zInt)) {
        if (zInt == 0) {
          // 2 * (1/v) * Cos(1/2*Pi*v)
          return F.Times(F.C2, F.Power(n, F.CN1), F.Cos(F.Times(C1D2, S.Pi, n)));
        }
        if (zInt == 1) {
          // 2 / v
          return F.Divide(F.C2, n);
        }
        if (zInt == -1) {
          // (2/v)*Cos(Pi*v)
          return F.Times(F.C2, F.Power(n, F.CN1), F.Cos(F.Times(S.Pi, n)));
        }
      }

      if (n.equals(F.C1D2)) {
        // 4*Sqrt((1+z)/2)
        return F.Times(F.C4, F.Sqrt(F.Times(F.C1D2, F.Plus(F.C1, z))));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(n);
      if (negExpr.isPresent()) {
        return F.GegenbauerC(negExpr, z).negate();
      }
      if (n.isInteger() && n.isPositive()) {
        negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
        if (negExpr.isPresent()) {
          // CPD-OFF special-value tables and numeric dispatch per function
          return F.Times(F.Power(-1, n), F.GegenbauerC(n, negExpr));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      if (ast.arg1().isNumIntValue()
          && Math.abs(ast.arg1().evalf()) > PolynomialFunctions.MAX_RECURRENCE_DEGREE) {
        // beyond the recurrence the closed form in machine numbers has no correct digit
        return F.NIL;
      }
      if (ast.isAST2() || ast.isAST3()) {
        final IInexactNumber n = (IInexactNumber) ast.arg1();
        final IInexactNumber z;
        IExpr temp = F.NIL;
        if (ast.isAST2()) {
          z = (IInexactNumber) ast.arg2();
          temp = n.gegenbauerC(z);
        } else {
          final IInexactNumber l = (IInexactNumber) ast.arg2();
          z = (IInexactNumber) ast.arg3();
          temp = n.gegenbauerC(l, z);
        }
        if (temp.isPresent()) {
          return temp;
        }
      }
      // if (ast.argSize() == 2) {
      // IInexactNumber n = (IInexactNumber) ast.arg1();
      // if (n.isZero()) {
      // Errors.printMessage(S.GegenbauerC, "infy", F.List(F.Divide(F.C1, F.C0)), engine);
      // return F.CComplexInfinity;
      // }
      // IInexactNumber z = (IInexactNumber) ast.arg2();
      // CPD-ON
      // // (2*Cos(n*ArcCos(z)))/n
      // IInexactNumber cos = n.times(z.acos()).cos();
      // return cos.plus(cos).times(n.reciprocal());
      // }
      // if (ast.argSize() == 3) {
      // IInexactNumber n = (IInexactNumber) ast.arg1();
      // if (n.isZero()) {
      // return F.C1;
      // }
      // IInexactNumber l = (IInexactNumber) ast.arg2();
      // IInexactNumber z = (IInexactNumber) ast.arg3();
      // // https://functions.wolfram.com/HypergeometricFunctions/GegenbauerC3General/26/04/01/0001/
      // // Pochhammer(2*l,n)/Pochhammer(l+1/2,n)*JacobiP(n,-1/2+l,-1/2+l,z)
      // INumber v1 = l.plus(F.CN1D2);
      // IAST gegenbauerC = F.Times(F.JacobiP(n, v1, v1, z),
      // F.Power(F.Pochhammer(F.Plus(F.C1D2, l), n), F.CN1), F.Pochhammer(F.Times(F.C2, l), n));
      // return engine.evaluate(gegenbauerC);
      // }

      return F.NIL;
    }

    // (2*Cos(n*ArcCos(x)))/n
    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class Hypergeometric0F1 extends AbstractFunctionEvaluator
      implements IFunctionExpand {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr x = ast.arg1();
        IExpr y = ast.arg1();
        if (y.isRealResult()) {
          return x.isPositiveResult() || (x.isReal() && !x.isInteger());
        }

      }
      return false;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr a = ast.arg1();
        IExpr z = ast.arg2();
        // z^(1/2*(1-a))*BesselI(-1+a,2*Sqrt(z))*Gamma(a), with s^(1-a) for z^(1/2*(1-a)) and any
        // square root s of z
        IExpr root = squaresTakenOut(z);
        if (root.isPresent()) {
          return F.Times(F.Power(root, F.Subtract(F.C1, a)),
              F.BesselI(F.Plus(F.CN1, a), F.Times(F.C2, root)), F.Gamma(a));
        }
        return F.Times(F.Power(z, F.Times(F.C1D2, F.Subtract(F.C1, a))),
            F.BesselI(F.Plus(F.CN1, a), F.Times(F.C2, F.Sqrt(z))), F.Gamma(a));
      }
      return F.NIL;
    }

    // Hypergeometric0F1(a_,z_) := z^(1/2-a/2)*BesselI(-1+a,2*Sqrt(z))*Gamma(a),
    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr b = ast.arg1();
      IExpr z = ast.arg2();
      return hyperGeometric0F1Symbolic(b, z, engine);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber b = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        if (b instanceof Num && z instanceof Num) {
          double bDouble = ((Num) b).doubleValue();
          double zDouble = ((Num) z).doubleValue();
          if (bDouble >= 1.0 && Math.abs(zDouble) <= bDouble) {
            // the term k+1 is the term k times z/((b+k)*(k+1)), at most 1/(k+1) of it
            double term = 1.0;
            double sum = 1.0;
            for (int k = 0; k < 100 && Math.abs(term) > 1.0e-17 * Math.abs(sum); k++) {
              term *= zDouble / ((bDouble + k) * (k + 1.0));
              sum += term;
            }
            return F.num(sum);
          }
        }
        if (b instanceof Num && z instanceof Num && ((Num) z).doubleValue() > 1.0e12) {
          double bDouble = ((Num) b).doubleValue();
          double zDouble = ((Num) z).doubleValue();
          if (bDouble > 0.0 && bDouble <= Math.sqrt(Math.sqrt(zDouble))) {
            // for z much larger than b^2 the value is
            // Gamma(b)*z^(1/4-b/2)*E^(2*Sqrt(z))/(2*Sqrt(Pi)): beyond the exponent range of
            // every number
            double logValue = 2.0 * Math.sqrt(zDouble) + (0.25 - 0.5 * bDouble) * Math.log(zDouble)
                + org.hipparchus.special.Gamma.logGamma(bDouble) - Math.log(2.0 * Math.sqrt(Math.PI));
            IExpr growth = engine.evaluate(F.Exp(F.num(logValue)));
            if (growth.isAST(S.Overflow)) {
              return growth;
            }
          }
        }
        if (b instanceof Num && z instanceof Num) {
          // a large negative argument: the closed forms below take the sine of the rounded
          // square root, which has no digit of the phase from -10^30 on
          double oscillating = DMath.hypergeometric0F1OfLargeNegative(((Num) b).doubleValue(),
              ((Num) z).doubleValue());
          if (!Double.isNaN(oscillating)) {
            return F.num(oscillating);
          }
          // the series with its error bound (or arbitrary precision where it cancels) before the
          // Bessel closed form, whose value next to a zero is only accurate relative to the
          // amplitude; for a large argument the closed form, which is fast
          if (Math.abs(((Num) z).doubleValue()) <= 64.0) {
            try {
              IExpr res = b.hypergeometric0F1(z);
              if (res.isReal()) {
                return res;
              }
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              // the closed form
            }
          }
        }
        IExpr result = hyperGeometric0F1Symbolic(b, z, engine).eval(engine);
        if (result.isPresent()) {
          if (result instanceof Num && b instanceof Num && z instanceof Num) {
            double value = ((Num) result).doubleValue();
            double refined = DMath.hypergeometric0F1NextToZero(((Num) b).doubleValue(),
                ((Num) z).doubleValue(), value);
            return refined == value ? result : F.num(refined);
          }
          return result;
        }
        try {
          IExpr res = b.hypergeometric0F1(z);
          if (res.isNumber()) {
            return res;
          }
        } catch (ValidateException ve) {
          return Errors.printMessage(ast.topHead(), ve, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.Hypergeometric0F1, rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class Hypergeometric0F1Regularized extends AbstractFunctionEvaluator
      implements IFunctionExpand {
    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 2 && ast.arg1().isRealResult() && ast.arg2().isRealResult();
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr b = ast.arg1();
        IExpr z = ast.arg2();
        // z^(1/2*(1-b))*BesselI(-1+b,2*Sqrt(z)), with s^(1-b) for z^(1/2*(1-b)) and any square
        // root s of z
        IExpr root = squaresTakenOut(z);
        if (root.isPresent()) {
          return F.Times(F.Power(root, F.Subtract(F.C1, b)),
              F.BesselI(F.Plus(F.CN1, b), F.Times(F.C2, root)));
        }
        return F.Times(F.Power(z, F.Times(F.C1D2, F.Subtract(F.C1, b))),
            F.BesselI(F.Plus(F.CN1, b), F.Times(F.C2, F.Sqrt(z))));
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr b = ast.arg1();
      IExpr z = ast.arg2();
      if (b.isInteger() && !b.isPositive() && !z.isZero()) {
        // the terms before z^(1-b) vanish: Hypergeometric0F1Regularized(-n, z) ==
        // z^(n+1)*Hypergeometric0F1Regularized(n+2, z)
        IInteger n = ((IInteger) b).negate();
        return F.Times(F.Power(z, n.inc()), F.Hypergeometric0F1Regularized(n.add(F.C2), z));
      }
      return basicRewrite(b, z);
    }

    private @AllowNIL IExpr basicRewrite(IExpr b, IExpr z) {
      if (z.isZero()) {
        // 1/Gamma(b)
        return F.Power(F.Gamma(b), F.CN1);
      }
      if (b.equals(F.C1D2)) {
        if (z.isNegativeSigned()) {
          // Cos(2*Sqrt(-z))/Sqrt(Pi)
          return F.Divide(F.Cos(F.Times(F.C2, squareRoot(z.negate()))), F.Sqrt(F.Pi));
        }
        // Cosh(2*Sqrt(z))/Sqrt(Pi)
        return F.Divide(F.Cosh(F.Times(F.C2, squareRoot(z))), F.Sqrt(F.Pi));
      }
      if (b.equals(F.C3D2)) {
        if (z.isNegativeSigned()) {
          // Sin(2*Sqrt(-z))/(Sqrt(Pi)*Sqrt(-z))
          IExpr root = squareRoot(z.negate());
          return F.Divide(F.Sin(F.Times(F.C2, root)), F.Times(F.Sqrt(F.Pi), root));
        }
        // Sinh(2*Sqrt(z))/(Sqrt(Pi)*Sqrt(z))
        IExpr root = squareRoot(z);
        return F.Divide(F.Sinh(F.Times(F.C2, root)), F.Times(F.Sqrt(F.Pi), root));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        IExpr result = basicRewrite(a, z).eval(engine);
        if (result.isPresent()) {
          return result;
        }
        try {
          return a.hypergeometric0F1Regularized(z);
        } catch (ArithmeticException | NumericComputationException e) {
          // java.lang.ArithmeticException: Gamma of zero
          Errors.printMessage(S.Hypergeometric0F1, e, engine);
        }
        // // z^(1/2*(1-a))*BesselI(-1+a,2*Sqrt(z))
        // return F.Times(F.Power(z, F.Times(F.C1D2, F.Subtract(F.C1, a))),
        // F.BesselI(F.Plus(F.CN1, a), F.Times(F.C2, F.Sqrt(z))));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   * The expansion <code>-ExpIntegralEi(-z)+1/2*(-Log(-1/z)+Log(-z))-Log(z)</code> of
   * <code>ExpIntegralE(1, z)</code> (equal to <code>Gamma(0, z)</code>).
   */
  static IAST expIntegralE1Expanded(IExpr z) {
    return F.Plus(F.Negate(F.ExpIntegralEi(F.Negate(z))),
        F.Times(F.C1D2,
            F.Plus(F.Negate(F.Log(F.Negate(F.Power(z, F.CN1)))), F.Log(F.Negate(z)))),
        F.Negate(F.Log(z)));
  }

  /**
   * Test if <code>Hypergeometric1F1(a, b, z)</code> or its regularized form is real: real
   * <code>a</code> and <code>z</code>, and <code>b</code> positive or a non-integer real.
   */
  private static boolean isReal1F1(IAST ast) {
    if (ast.argSize() == 3) {
      IExpr y = ast.arg2();
      if (ast.arg1().isRealResult() && ast.arg3().isRealResult()) {
        return y.isPositiveResult() || (y.isReal() && !y.isInteger());
      }
    }
    return false;
  }

  private static class Hypergeometric1F1 extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public boolean evalIsReal(IAST ast) {
      return isReal1F1(ast);
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        IExpr a = ast.arg1();
        IExpr b = ast.arg2();
        IExpr z = ast.arg3();
        if (b.isOne() && !a.isInteger()) {
          // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/03/01/02/0010/
          // LaguerreL(-a,z)
          return F.LaguerreL(a.negate(), z);
        }
        if (a.equals(b.times(F.C1D2))) {
          // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/03/01/02/0018/
          // (E^(z/2)*z^(1/2-a)*BesselI(1/2*(-1+b),z/2)*Gamma(1/2+a))/4^(1/2-a)/; a==b/2,
          IExpr v1 = F.C1D2.times(z);
          return F.Times(F.Power(F.C4, F.Plus(F.CN1D2, a)), F.Exp(v1),
              F.Power(z, F.Subtract(F.C1D2, a)), F.BesselI(F.Times(F.C1D2, F.Plus(F.CN1, b)), v1),
              F.Gamma(F.Plus(F.C1D2, a)));

        }
        return hypergeometric1F1Symbolic(a, b, z, engine, true);
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr z = ast.arg3();
      if (a.equals(F.C1) && b.equals(F.C1D2)) {
        // 1+E^z*Sqrt(Pi)*Sqrt(z)*Erf(Sqrt(z))
        return F.Plus(F.C1, F.Times(F.Exp(z), F.CSqrtPi, F.Sqrt(z), F.Erf(F.Sqrt(z))));
      }
      if (a.isInteger() && a.isNegative() && !isPoleBeforeEnd(a, b, engine)) {
        return polynomial1F1(a, b, z);
      }
      if (a.equals(F.C1D2) && b.equals(F.C3D2) && !z.isZero()) {
        if (z.isNegativeSigned()) {
          // Sqrt(Pi)*Erf(Sqrt(w))/(2*Sqrt(w)) for z == -w: Erfi(x)/x and Erf(y)/y are the same
          // even function, with x^2 == -y^2
          IExpr w = z.negate();
          return F.Times(F.CSqrtPi, F.Power(F.Times(F.C2, F.Sqrt(w)), F.CN1), F.Erf(F.Sqrt(w)));
        }
        // Sqrt(Pi)*Erfi(Sqrt(z))/(2*Sqrt(z))
        return F.Times(F.CSqrtPi, F.Power(F.Times(F.C2, F.Sqrt(z)), F.CN1), F.Erfi(F.Sqrt(z)));
      }
      return hypergeometric1F1Symbolic(a, b, z, engine, false);
    }

    /**
     * Whether <code>b</code> is known to be an integer <code>a &lt; b &lt;= 0</code>: the series
     * reaches the zero of <code>Pochhammer(b, k)</code> before it ends.
     */
    private static boolean isPoleBeforeEnd(IExpr a, IExpr b, EvalEngine engine) {
      return engine.evalTrue(
          F.And(F.Element(b, S.Integers), F.LessEqual(b, F.C0), F.Greater(b, a)));
    }

    /**
     * The series ends for a negative integer <code>a</code>:
     * <code>Sum(Pochhammer(a,k)/Pochhammer(b,k)*z^k/k!, {k,0,-a})</code>. See
     * <a href="https://fungrim.org/entry/dec042/">Fungrim dec042</a>.
     */
    private static IExpr polynomial1F1(IExpr a, IExpr b, IExpr z) {
      return F.Sum(
          F.Times(F.FactorialPower(a, F.k, F.CN1),
              F.Power(F.FunctionExpand(F.FactorialPower(b, F.k, F.CN1)), F.CN1),
              F.Power(z, F.k), F.Power(F.Factorial(F.k), F.CN1)),
          F.list(F.k, F.C0, a.negate()));
    }

    /**
     * Whether <code>Gamma(a, 0)</code> is not the ordinary <code>Gamma(a)</code>.
     *
     * <p>
     * The integral for the incomplete gamma converges at zero only where the real part of
     * <code>a</code> is positive, so an identity written with <code>Gamma(a, 0)</code> says
     * <code>ComplexInfinity</code> for any other number: <code>Hypergeometric1F1(-1/2, 1/2, z)</code>
     * came back as <code>ComplexInfinity</code> for a function whose value at <code>z == 2</code> is
     * <code>-2.069</code>. A symbolic <code>a</code> is left to the identity, which is the one
     * Mathematica gives.
     */
    private static boolean gammaAtZeroDiverges(IExpr a) {
      return a.isNumber() && !a.re().isPositiveResult();
    }

    /**
     * Whether both parameters are numbers, in which case the identities written with
     * <code>(-z)^a</code> and <code>Gamma(v,-z)</code> are not used.
     *
     * <p>
     * Those identities name a branch, and they are how a function which is entire gets written in
     * terms of objects which are not. While a parameter is symbolic they are the ordinary
     * principal-branch convention and the form is the one Mathematica gives, so they are kept. Once
     * both parameters are numbers there is nothing left to gain from them and two ways to lose:
     * with a numeric argument as well the branch is settled and can be the wrong one --
     * <code>Hypergeometric1F1(-3/2, 1/2, 2)</code> came back as <code>25.713 + 3.760*I</code> for a
     * function whose value there is <code>-2.660</code> -- and with a symbolic argument the answer
     * carries <code>(-x^2)^(3/2)</code> and <code>Sqrt(x^2)</code> where the series would have
     * carried nothing, which is correct but unusable, and which Mathematica does not do either.
     * What is left instead is the unevaluated function, which the numeric evaluation sums as the
     * series when a value is wanted.
     */
    private static boolean mayNameBranch(IExpr a, IExpr b, IExpr z, boolean functionExpand) {
      if (!a.isNumber() || !b.isNumber()) {
        return true;
      }
      // FunctionExpand is the request to name a branch, so it is answered -- except where the
      // argument is a number too and the branch would be settled wrongly rather than named.
      return functionExpand && !z.isNumber();
    }

    private static @AllowNIL IExpr hypergeometric1F1Symbolic(IExpr a, IExpr b, IExpr z, EvalEngine engine,
        boolean functionExpand) {
      int ai = a.toIntDefault();
      int bi = b.toIntDefault();
      if (!(b.isInteger() && !b.isPositive()) && !z.isZero()
          && (z.isRational() || z.isVariable() || isExactNumericNonNumber(z))
          && ((a.isRational() && b.isRational())
              || (functionExpand && !a.isNumber() && !b.isNumber()))) {
        IExpr m = engine.evaluate(F.Subtract(a, b));
        int mi = m.toIntDefault();
        if (m.isInteger() && mi > 0 && mi <= 40) {
          // a-b a positive integer m: Kummer's transformation E^z*Hypergeometric1F1(b-a, b, -z)
          // ends with the term of z^m
          IExpr term = F.C1;
          IASTAppendable polynomial = F.PlusAlloc(mi + 1);
          polynomial.append(F.C1);
          for (int k = 0; k < mi; k++) {
            // the coefficient of (-z)^(k+1)
            term = engine.evaluate(F.Times(term, F.ZZ(k - mi),
                F.Power(F.Times(F.Plus(b, F.ZZ(k)), F.ZZ(k + 1)), F.CN1)));
            polynomial.append(F.Times(term, F.Power(F.Negate(z), F.ZZ(k + 1))));
          }
          if (a.isRational()) {
            return F.Times(F.Exp(z), engine.evaluate(polynomial));
          }
          return F.Times(F.Exp(z), engine.evaluate(F.Together(polynomial)));
        }
      }
      if (ai > 0 && bi > ai && bi <= 40 && !z.isZero()
          && (z.isRational() || z.isVariable() || isExactNumericNonNumber(z))) {
        // integers 1 <= a < b: a polynomial in z and E^z over a power of z
        IExpr closedForm = engine.evaluate(F.Together(elementary1F1(ai, bi, z)));
        IExpr factored = engine.evaluate(F.Factor(closedForm));
        return factored.leafCount() <= closedForm.leafCount() ? factored : closedForm;
      }
      IExpr result = Hypergeometric1F1.basicRewrite(a, b, z, functionExpand);
      if (result.isPresent()) {
        return result;
      }

      if (ai > 0) {
        if (z.isVariable() && !b.isOne() && mayNameBranch(a, b, z, functionExpand)) {
          IInteger n = F.ZZ(ai);
          // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/03/01/03/0007/
          // (-1+b)/(-1+n)!*D(E^z/z^(b-n)*(Gamma(-1+b)-Gamma(-1+b,z)),{z,-1+n})
          return F.Times(F.Plus(F.CN1, b), F.Power(F.Factorial(F.Plus(F.CN1, n)), F.CN1),
              F.D(F.Times(F.Power(z, F.Plus(F.Negate(b), n)), F.Exp(z),
                  F.Subtract(F.Gamma(F.Plus(F.CN1, b)), F.Gamma(F.Plus(F.CN1, b), z))),
                  F.list(z, F.Plus(F.CN1, n))));
        }

        if (ai >= 2 && ai < Integer.MAX_VALUE / 2 && b.isInteger() && z.isInteger()) {
          int recursionLimit = engine.getRecursionLimit();
          if (recursionLimit > 0 && ai <= recursionLimit) {
            // too large, use recursive evaluation
            return hypergeometric1F1Recursive(ai, b, z);
          } else {
            RecursionLimitExceeded.throwIt(ai, F.Hypergeometric1F1(a, b, z));
          }
        }
      }

      if (b.isOne()) {
        if (a.isNumEqualRational(F.C1D2)) {
          // LaguerreL(-1/2,z) //FunctionExpand
          IExpr zTimesHalf = z.times(F.C1D2);
          return F.Times(F.Exp(zTimesHalf), F.BesselI(F.C0, zTimesHalf));
        }
        if (ai < 0 && F.isPresent(ai)) {
          // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/03/01/02/0010/
          // LaguerreL(-a,z)
          return F.LaguerreL(F.ZZ(ai), z);
        }

      } else if (a.isNumEqualInteger(F.C2) && mayNameBranch(a, b, z, functionExpand)) {
        // (-1 + b)*(1 + (2 - b)*E^z*z^(1 - b)* (Gamma(-1 + b) - Gamma(-1 + b, z)) + E^z*z^(2 -
        // b)*(Gamma(-1 + b) - Gamma(-1 + b, z)))
        return F.Times(F.Plus(F.CN1, b),
            F.Plus(F.C1,
                // CPD-OFF special-value tables and numeric dispatch per function
                F.Times(F.Plus(F.C2, F.Negate(b)), F.Power(S.E, z),
                    F.Power(z, F.Plus(F.C1, F.Negate(b))),
                    F.Plus(F.Gamma(F.Plus(F.CN1, b)), F.Negate(F.Gamma(F.Plus(F.CN1, b), z)))),
                    // CPD-ON
                F.Times(F.Power(S.E, z), F.Power(z, F.Plus(F.C2, F.Negate(b))),
                    F.Plus(F.Gamma(F.Plus(F.CN1, b)), F.Negate(F.Gamma(F.Plus(F.CN1, b), z))))));
      }
      IExpr n = b.subtract(a);
      if (n.isInteger()) {
        final int ni = n.toIntDefault();
        if (ni > 0 && mayNameBranch(a, b, z, functionExpand)) {
          // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/03/01/02/0006/
          // Sum((Binomial(-1+n,k)*(Gamma(a+k)-Gamma(a+k,-z)))/z^k,{k,0,n})/((-z)^a*Beta(a,n))
          IInteger nMinus1 = F.ZZ(ni - 1);
          IExpr sum =
              F.sum(
                  k -> F.Times(F.Power(F.Power(z, k), F.CN1), F.Binomial(nMinus1, k),
                      F.Subtract(F.Gamma(F.Plus(a, k)), F.Gamma(F.Plus(a, k), F.Negate(z)))),
                  0, ni);
          return F.Times(F.Power(F.Times(F.Power(F.Negate(z), a), F.Beta(a, n)), F.CN1), sum);
        }
      }
      return F.NIL;
    }

    /**
     * Test for an exact numeric expression which is not a number, like <code>Pi</code> or
     * <code>Sqrt(2)</code>.
     */
    private static boolean isExactNumericNonNumber(IExpr z) {
      return !z.isNumber() && z.isNumericFunction(true) && z.isFree(x -> x.isInexactNumber(), false);
    }

    /**
     * <code>Hypergeometric1F1(a, b, z)</code> for integers <code>0 &lt;= a &lt; b</code>:
     * <code>1F1(1, b, z) == (b-1)!/z^(b-1)*(E^z - Sum(z^k/k!, {k, 0, b-2}))</code>, and upwards in
     * <code>a</code> with
     * <code>a*1F1(a+1) == (b-a)*1F1(a-1) + (2*a-b+z)*1F1(a)</code>.
     */
    private static IExpr elementary1F1(int a, int b, IExpr z) {
      IExpr previous = F.C1;
      IASTAppendable partial = F.PlusAlloc(b);
      for (int k = 0; k <= b - 2; k++) {
        partial.append(F.Times(F.Power(z, F.ZZ(k)), F.Power(F.Factorial(F.ZZ(k)), F.CN1)));
      }
      IExpr current = F.Times(F.Factorial(F.ZZ(b - 1)), F.Power(z, F.ZZ(1 - b)),
          F.Subtract(F.Exp(z), partial));
      for (int k = 1; k < a; k++) {
        IExpr next = F.Times(F.QQ(1, k), F.Plus(F.Times(F.ZZ(b - k), previous),
            F.Times(F.Plus(F.ZZ(2 * k - b), z), current)));
        previous = current;
        current = next;
      }
      return current;
    }

    /** The largest <code>Abs(b)</code> in {@link #halfInteger1F1}. */
    private static final int MAX_HALF_INTEGER = 20;

    /**
     * <code>Hypergeometric1F1(1, b, z)</code> for a half-integer <code>b</code> and an exact real
     * number <code>z</code> in terms of <code>Erf(Sqrt(z))</code>, or of
     * <code>Erfi(Sqrt(-z))</code> for <code>z &lt; 0</code>, where the incomplete Gamma function is
     * complex: with <code>z*1F1(1,b+1,z) == b*(1F1(1,b,z)-1)</code> from
     * <code>1F1(1,3/2,z) == E^z*Sqrt(Pi)*Erf(Sqrt(z))/(2*Sqrt(z))</code>.
     *
     * @return {@link F#NIL} for other arguments
     */
    private static @AllowNIL IExpr halfInteger1F1(IExpr b, IExpr z) {
      if (!b.isFraction() || !((IRational) b).denominator().equals(F.C2) || z.isZero()
          || !z.isNumericFunction(true) || !z.isRealResult()
          || !z.isFree(x -> x.isInexactNumber(), false)) {
        return F.NIL;
      }
      final int n = ((IRational) b).subtract(F.C3D2).toIntDefault();
      final boolean isNegative = z.isNegativeResult();
      if (F.isNotPresent(n) || Math.abs(n) > MAX_HALF_INTEGER
          || !isNegative && !z.isPositiveResult()) {
        return F.NIL;
      }
      final IExpr root = F.Sqrt(isNegative ? F.Negate(z) : z);
      IExpr result = F.Times(F.C1D2, F.Exp(z), F.Sqrt(S.Pi),
          isNegative ? F.Erfi(root) : F.Erf(root), F.Power(root, F.CN1));
      for (int k = 0; k < n; k++) {
        result = F.Times(F.QQ(2 * k + 3, 2), F.Power(z, F.CN1), F.Subtract(result, F.C1));
      }
      for (int k = -1; k >= n; k--) {
        result = F.Plus(F.C1, F.Times(F.QQ(2, 2 * k + 3), z, result));
      }
      return n == 0 ? result : F.Expand(result);
    }

    private static IExpr hypergeometric1F1Recursive(int a, IExpr b, IExpr z) {
      if (a == 0) {
        // Hypergeometric1F1(0,b,z) = 1
        return F.C1;
      }
      if (a == 1) {
        if (b.isOne()) {
          // Hypergeometric1F1(1,1,z) = E^z
          return F.Exp(z);
        }
        final IExpr byErf = halfInteger1F1(b, z);
        if (byErf.isPresent()) {
          return byErf;
        }
        // (-1+b)*E^n*n^(1-b)*(Gamma(-1+b)-Gamma(-1+b,n))
        return F.Times(F.Plus(F.CN1, b), F.Exp(z), F.Power(z, F.Subtract(F.C1, b)),
            F.Subtract(F.Gamma(F.Plus(F.CN1, b)), F.Gamma(F.Plus(F.CN1, b), z)));
      }
      // recursion Formula
      // https://functions.wolfram.com/HypergeometricFunctions/Hypergeometric1F1/17/01/01/0002/
      IInteger v2 = F.ZZ(a - 1);
      IRational v1 = F.QQ(F.C1, v2);
      return F.Plus(F.Times(F.Plus(F.C1, F.ZZ(-a), b), v1, hypergeometric1F1Recursive(a - 2, b, z)),
          F.Times(v1, F.Plus(F.CN2, F.ZZ(2 * a), F.Negate(b), z),
              hypergeometric1F1Recursive(a - 1, b, z)));
    }

    /** Test for an exact or inexact real number which is a non-positive integer. */
    private static boolean isNonPositiveIntegerValued(IExpr x) {
      if (x.isInteger()) {
        return !x.isPositive();
      }
      if (x.isReal() && x.isInexactNumber()) {
        double d = x.evalf();
        return d <= 0.0 && d == Math.rint(d);
      }
      return false;
    }

    /**
     * <code>Hypergeometric1F1(a, b, z)</code> for a non-positive integer <code>b</code>, where the
     * terms of the series have a pole from the index <code>-b+1</code> on. A non-positive integer
     * <code>a &gt;= b</code> ends the series before the pole, any other number <code>a</code> gives
     * <code>ComplexInfinity</code>, and a symbolic <code>a</code> leaves the function unevaluated.
     */
    private static @AllowNIL IExpr atLowerParameterPole(IExpr a, IExpr b, IExpr z) {
      if (z.isZero()) {
        return b.isZero() ? S.Indeterminate : F.C1;
      }
      if (isNonPositiveIntegerValued(a) && a.greaterEqual(b).isTrue()) {
        final int m = -(int) Math.round(a.evalf());
        if (m <= MAX_TERMINATING_DEGREE) {
          // the coefficients take the precision of the parameters: Hypergeometric1F1(-1.,-1.,z)
          // is 1.+1.*z
          IExpr coefficient = a.isInexactNumber() ? a.divide(a)
              : b.isInexactNumber() ? b.divide(b) : F.C1;
          IASTAppendable sum = F.PlusAlloc(m + 1);
          sum.append(coefficient);
          for (int k = 0; k < m; k++) {
            coefficient = coefficient.times(a.plus(F.ZZ(k)))
                .divide(b.plus(F.ZZ(k)).times(F.ZZ(k + 1)));
            sum.append(F.Times(coefficient, F.Power(z, F.ZZ(k + 1))));
          }
          return sum.oneIdentity0();
        }
        return F.NIL;
      }
      if (a.isNumericFunction(true)) {
        return F.CComplexInfinity;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr a, IExpr b, IExpr z, boolean functionExpand) {
      if (a.isZero()) {
        return F.C1;
      }
      if (isNonPositiveIntegerValued(b)) {
        return atLowerParameterPole(a, b, z);
      }
      if (z.isZero()) {
        return F.C1;
      }

      if (a.equals(b.dec()) && !gammaAtZeroDiverges(a)
            && mayNameBranch(a, b, z, functionExpand)) {
        // Hypergeometric1F1(a,a+1,z)
        // (a*Gamma(a,0,-z))/(-z)^a
        IExpr v1 = z.negate();
        return F.Times(a, F.Power(v1, F.Negate(a)), F.Subtract(F.Gamma(a, F.C0), F.Gamma(a, v1)));
      }
      if (a.equals(b.inc()) && !a.isOne() && !isNonPositiveIntegerValued(b)) {
        // Hypergeometric1F1(a,a-1,z); for a non-positive integer b the series is a polynomial
        // which ends before its pole
        // (E^z * (-1 + a + z)) / (-1 + a)
        return F.Times(F.Power(S.E, z), F.Divide(F.Plus(F.CN1, a, z), F.Plus(a, F.CN1)));
      }

      if (a.equals(b)) {
        // E^z
        return F.Power(S.E, z);
      }
      if (a.isOne() && !b.isOne()) {
        final IExpr byErf = halfInteger1F1(b, z);
        if (byErf.isPresent()) {
          return byErf;
        }
        // (-1 + b)*E^z*z^(1 - b)*(Gamma(-1 + b) - Gamma(-1 + b, z))
        // CPD-OFF special-value tables and numeric dispatch per function
        return F.Times(F.Plus(F.CN1, b), F.Power(S.E, z), F.Power(z, F.Plus(F.C1, F.Negate(b))),
            F.Plus(F.Gamma(F.Plus(F.CN1, b)), F.Negate(F.Gamma(F.Plus(F.CN1, b), z))));
      }
      // CPD-ON
      if (a.isMinusOne()) {
        // 1 - z/b
        // CPD-OFF special-value tables and numeric dispatch per function
        return F.Subtract(F.C1, F.Divide(z, b));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 3) {
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber b = (IInexactNumber) ast.arg2();
        IInexactNumber z = (IInexactNumber) ast.arg3();
        IExpr result = basicRewrite(a, b, z, false).eval(engine);
        // CPD-ON
        if (result.isPresent()) {
          return result;
        }
        try {
          result = a.hypergeometric1F1(b, z);
          if (result.isNumber()) {
            return result;
          }
        } catch (ArithmeticException e) {
          // CPD-OFF special-value tables and numeric dispatch per function
          Errors.printMessage(S.Hypergeometric1F1, e, engine);
          if (Num.isDivisionByZero(e)) {
            return F.ComplexInfinity;
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }


  private static class Hypergeometric1F1Regularized extends AbstractFunctionEvaluator
  // CPD-ON
      implements IFunctionExpand {

    @Override
    public boolean evalIsReal(IAST ast) {
      return isReal1F1(ast);
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        IExpr a = ast.arg1();
        IExpr b = ast.arg2();
        IExpr z = ast.arg3();
        if (b.isInteger() && !b.isPositive()) {
          // 1/Gamma(b) is 0 at the poles, but the regularized function is not
          return F.NIL;
        }
        // Hypergeometric1F1(a,b,z)/Gamma(b)
        return F.Times(F.Power(F.Gamma(b), F.CN1), F.Hypergeometric1F1(a, b, z));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr z = ast.arg3();
      IExpr result = basicRewrite(a, b, z);
      if (result.isPresent()) {
        return result;
      }
      if (b.isInteger() && !b.isPositive()) {
        // the terms before z^(1-b) vanish: Hypergeometric1F1Regularized(a, -n, z) ==
        // Pochhammer(a, n+1)*z^(n+1)*Hypergeometric1F1Regularized(a+n+1, n+2, z)
        IInteger n = ((IInteger) b).negate();
        return F.Times(F.Pochhammer(a, n.inc()), F.Power(z, n.inc()),
            F.Hypergeometric1F1Regularized(a.plus(n.inc()), n.add(F.C2), z));
      }
      if (b.isRational() && !(b.isInteger() && !b.isPositive()) && !engine.isNumericMode()) {
        // Hypergeometric1F1(a,b,z)/Gamma(b), where Hypergeometric1F1 has a closed form
        IExpr hypergeometric1F1 = engine.evaluate(F.Hypergeometric1F1(a, b, z));
        if (hypergeometric1F1.isFree(x -> x.isAST(S.Hypergeometric1F1)
            || x.isAST(S.Hypergeometric1F1Regularized) || x.isAST(S.HypergeometricPFQ), true)) {
          return F.Times(F.Power(F.Gamma(b), F.CN1), hypergeometric1F1);
        }
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr a, IExpr b, IExpr z) {
      if (z.isZero() || a.isZero()) {
        // 1/Gamma(b)
        return F.Power(F.Gamma(b), F.CN1);
      }
      if (a.equals(b)) {
        // E^z/Gamma(a)
        // CPD-OFF special-value tables and numeric dispatch per function
        return F.Times(F.Exp(z), F.Power(F.Gamma(a), F.CN1));
      }
      // if (engine.isNumericMode()) {
      // // Hypergeometric1F1(a,b,z)/Gamma(b)
      // return F.Times(F.Power(F.Gamma(b), F.CN1), F.Hypergeometric1F1(a, b, z));
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 3) {
      // CPD-ON
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber b = (IInexactNumber) ast.arg2();
        IInexactNumber z = (IInexactNumber) ast.arg3();
        IExpr result = basicRewrite(a, b, z).eval(engine);
        if (result.isPresent()) {
          return result;
        }
        try {
          return a.hypergeometric1F1Regularized(b, z);
        } catch (ArithmeticException | NumericComputationException e) {
          // java.lang.ArithmeticException: Gamma of zero
          // CPD-OFF special-value tables and numeric dispatch per function
          Errors.printMessage(S.Hypergeometric1F1Regularized, e, engine);
          if (Num.isDivisionByZero(e)) {
            return F.ComplexInfinity;
          }

        }
        // // Hypergeometric1F1(a,b,z)/Gamma(b)
        // return F.Times(F.Power(F.Gamma(b), F.CN1), F.Hypergeometric1F1(a, b, z));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }
  // CPD-ON


  private static class Hypergeometric2F1 extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      IExpr z = ast.arg4();
      return hypergeometric2F1Symbolic(a, b, c, z, engine);
    }

    /**
     * Gamma product formulas, see {@link Hypergeometric2F1GammaProducts}.
     */
    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.argSize() != 4) {
        return F.NIL;
      }
      return Hypergeometric2F1GammaProducts.functionExpand(ast.arg1(), ast.arg2(), ast.arg3(),
          ast.arg4(), engine);
    }

    private static @AllowNIL IExpr hypergeometric2F1Symbolic(IExpr a, IExpr b, IExpr c, IExpr z,
        EvalEngine engine) {
      IExpr machine = inexactTerminating(a, b, c, z, engine);
      if (machine.isPresent()) {
        return machine;
      }
      IExpr temp = Hypergeometric2F1.basicRewrite(a, b, c, z, engine);
      if (temp.isPresent()) {
        return temp;
      }

      if (F.C1.equals(a.subtract(c))) {
        // Hypergeometric2F1(a_, b_, c_, z_) := (-c + c*z - b*z)/((1 - z)^b*(c*(-1 + z)))
        // /; 1==a-c,
        // (-c-b*z+c*z)/((1-z)^b*c*(-1+z))
        return F.Times(
            F.Power(F.Times(F.Power(F.Subtract(F.C1, z), b), c, F.Plus(F.CN1, z)), F.CN1),
            F.Plus(F.Negate(c), F.Times(F.CN1, b, z), F.Times(c, z)));
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr a, IExpr b, IExpr c, IExpr z, EvalEngine engine) {
      // https://dlmf.nist.gov/15.4
      if (a.isZero() || b.isZero() || z.isZero()) {
        return F.C1;
      }
      if (a.compareTo(b) > 0) {
        // permutation symmetry
        return F.Hypergeometric2F1(b, a, c, z);
      }
      if (z.isOne() && a.isRational() && b.isRational() && c.isRational() && a.isPositive()
          && b.isPositive() && c.isPositive()
          && ((IRational) c).subtract((IRational) a).subtract((IRational) b).isZero()) {
        // positive terms of the order 1/n: the series diverges logarithmically
        return F.CInfinity;
      }
      if (z.isOne() && isPositiveInteger(a) && isPositiveInteger(b) && isPositiveInteger(c)) {
        // the series at 1 diverges for c <= a+b: logarithmically to Infinity for c == a+b, with a
        // pole of the Euler transform for c < a+b
        final IInteger excess = ((IInteger) c).subtract((IInteger) a).subtract((IInteger) b);
        if (excess.isZero()) {
          return F.CInfinity;
        }
        if (excess.isNegative()) {
          return F.CComplexInfinity;
        }
      }
      if (c.isInteger() && !c.isPositive()) {
        IExpr terminating = terminatingBeforePole(a, b, (IInteger) c, z);
        if (terminating.isPresent()) {
          return terminating;
        }
        if ((a.isNumber() || b.isNumber()) && !z.isZero() && !endsBeforePole(a, b, (IInteger) c)) {
          // the term of z^(1-c) has the denominator Pochhammer(c, 1-c) == 0 and, for a symbolic
          // other parameter, a numerator which isn't 0
          return F.CComplexInfinity;
        }
      }
      if (c.isInexactNumber() && isSeriesPole(c, F.List(a, b), z)) {
        return F.CComplexInfinity;
      }

      // Evaluation for Hypergeometric2F1(1, 1, n, z) where n > 0
      if (a.isOne() && b.isOne() && c.isInteger()) {
        int n = c.toIntDefault();
        if (F.isPresent(n)) {
          if (n == 1) {
            // Hypergeometric2F1(1, 1, 1, z) = 1 / (1 - z)
            return F.Power(F.Subtract(F.C1, z), F.CN1);
          } else if (n >= 2) {
            // Factor: (n - 1) * z / (-1 + z)^2
            IExpr factor = F.Times(F.ZZ(n - 1), z, F.Power(F.Plus(F.CN1, z), F.CN2));

            IASTAppendable plus = F.PlusAlloc(n - 1);

            // fraction = (-1 + z) / z
            IExpr fraction = F.Times(F.Plus(F.CN1, z), F.Power(z, F.CN1));

            // Summation: k=1 to n-2
            for (int k = 1; k <= n - 2; k++) {
              // (1 / k) * ((-1 + z) / z)^(n - k)
              plus.append(F.Times(F.QQ(1, k), F.Power(fraction, F.ZZ(n - k))));
            }

            // Log term: - ((-1 + z) / z)^n * Log(1 - z)
            IExpr logTerm = F.Times(F.CN1, F.Power(fraction, F.ZZ(n)), F.Log(F.Subtract(F.C1, z)));
            plus.append(logTerm);

            // Safely unwrap if the Plus AST only has 1 argument (i.e. n=2)
            IExpr plusResult = plus.argSize() == 1 ? plus.arg1() : plus;

            return F.Times(factor, plusResult);
          }
        }
      } else if (a.isOne() && b.isOne() && c.isFraction() && c.isPositive()) {
        // Evaluation for Hypergeometric2F1(1, 1, m + 1/2, z)

        IFraction cFrac = (IFraction) c;
        if (cFrac.denominator().equals(F.C2)) {
          int m = cFrac.subtract(F.C1D2).toIntDefault();
          if (F.isPresent(m) && m >= 1) {
            // Factor: (2*m - 1) * (-1 + z)^(m - 1) * z^(-m)
            IExpr factor = F.Times(F.ZZ(2 * m - 1), F.Power(F.Plus(F.CN1, z), F.ZZ(m - 1)),
                F.Power(z, F.ZZ(-m)));

            IASTAppendable plus = F.PlusAlloc(m);

            // fraction = z / (-1 + z)
            IExpr fraction = F.Times(z, F.Power(F.Plus(F.CN1, z), F.CN1));

            // Summation: k=1 to m-1
            for (int k = 1; k <= m - 1; k++) {
              plus.append(F.Times(F.QQ(1, 2 * k - 1), F.Power(fraction, F.ZZ(k))));
            }

            // ArcSin term: (Sqrt(z) * ArcSin(Sqrt(z))) / Sqrt(1 - z)
            IExpr arcSinTerm =
                F.Times(F.Sqrt(z), F.ArcSin(F.Sqrt(z)), F.Power(F.Subtract(F.C1, z), F.CN1D2));
            plus.append(arcSinTerm);

            // Safely unwrap if the Plus AST only has 1 argument (i.e. m=1)
            IExpr plusResult = plus.argSize() == 1 ? plus.arg1() : plus;

            return F.Times(factor, plusResult);
          }
        }
      }

      if (z.isOne() && a.isNumber() && b.isNumber() && c.isNumber()
          && !(a.isInteger() && !a.isPositive()) && !(b.isInteger() && !b.isPositive())) {
        IExpr excess = engine.evaluate(F.Re(F.Subtract(c, F.Plus(a, b))));
        if (excess.isReal() && (!excess.isPositive() || excess.isZero())) {
          // the series at 1 has a sum only for Re(c-a-b) > 0; what machine numbers leave of
          // c-a-b = 0 is zero within the tolerance
          if (excess.isZero() && a.isReal() && b.isReal() && c.isReal()) {
            // the terms are Gamma(c)/(Gamma(a)*Gamma(b))/n from some n on: the series diverges
            // logarithmically in the direction of that factor
            IExpr direction = engine
                .evaluate(F.Sign(F.Times(F.Gamma(c), F.Power(F.Times(F.Gamma(a), F.Gamma(b)), F.CN1))));
            if (direction.isOne()) {
              return F.CInfinity;
            }
            if (direction.isMinusOne()) {
              return F.CNInfinity;
            }
          }
          return F.CComplexInfinity;
        }
      }
      if (a.isInteger()) {
        if (a.isNegative() && z.isOne()) {
          IInteger n = (IInteger) a.negate();
          // https://dlmf.nist.gov/15.4 - 24
          // Pochhammer(c-b, n) / Pochhammer(c, n)
          return F.Divide(F.Expand(F.Pochhammer(F.Subtract(c, b), n)), F.Pochhammer(c, n));
        }
        // if (a.isOne() && c.isNumEqualInteger(F.C2)) {
        // return
        // // [$ ((1-z)^(1-b)-1)/((-1 + b)*z) $]
        // F.Times(F.Plus(F.CN1, F.Power(F.Subtract(F.C1, z), F.Subtract(F.C1, b))),
        // F.Power(F.Times(F.Plus(F.CN1, b), z), F.CN1)); // $$;
        // }
      }

      if (c.isRationalValue(F.C1D2)) {
        if (a.negate().equals(b)) {
          // Hypergeometric2F1(a_, b_, 1/2, z_) := Cos(2*b*ArcSin(Sqrt(z)))
          // /; -a==b,
          // Cos(2*b*ArcSin(Sqrt(z)))
          return F.Cos(F.Times(F.C2, b, F.ArcSin(F.Sqrt(z))));
        }
        if (F.C1.equals(a.plus(b))) {
          // Hypergeometric2F1(a_, b_, 1/2, z_) :=
          // Cos((-1+2*(1-a))*ArcSin(Sqrt(z)))/Sqrt(1-z)
          // /; 1==a+b,
          return hypergeometric2F1ABHalfZ(b, z);
        }
      }
      if (c.equals(F.C3D2) && a.isNumber() && b.isNumber() && F.C1.equals(a.plus(b))
          && !b.equals(F.C1D2) && !b.isInteger()) {
        // for integers the series ends: a polynomial
        // https://dlmf.nist.gov/15.4.E16
        // Hypergeometric2F1(1-b, b, 3/2, z) = Sin((2*b-1)*ArcSin(Sqrt(z)))/((2*b-1)*Sqrt(z))
        final IExpr m = engine.evaluate(F.Subtract(F.Times(F.C2, b), F.C1));
        return F.Times(F.Power(F.Times(m, F.Sqrt(z)), F.CN1),
            F.Sin(F.Times(m, F.ArcSin(F.Sqrt(z)))));
      }
      if (z.isMinusOne()) {
        if (a.isOne() && c.equals(b.inc())) {
          // Hypergeometric2F1(1,b_,c_,-1) := (1/2)*b*(PolyGamma(0,1/2+b/2)-PolyGamma(0,b/2))
          // /; b+1==c,
          IExpr v1 = F.C1D2.times(b);
          return F.Times(v1,
              F.Subtract(F.PolyGamma(F.C0, F.Plus(F.C1D2, v1)), F.PolyGamma(F.C0, v1)));
        }
        if (c.equals(a.subtract(b).inc())) {
          // Hypergeometric2F1(a_,b_, c_, -1) :=
          // (Sqrt(Pi)*Gamma(1+a-b))/(2^a*Gamma(1/2+a/2)*Gamma(1+a/2-b))
          // /; a-b+1==c,
          IExpr v2 = b.negate();
          IExpr v1 = F.C1D2.times(a);
          return F.Times(F.Power(F.C2, F.Negate(a)), F.CSqrtPi,
              F.Power(F.Gamma(F.Plus(F.C1D2, v1)), F.CN1), F.Gamma(F.Plus(F.C1, a, v2)),
              F.Power(F.Gamma(F.Plus(F.C1, v1, v2)), F.CN1));
        }
      }
      if (z.equals(F.C1D2)) {
        if (c.equals(engine.evaluate(F.Plus(F.Times(F.C1D2, a), F.Times(F.C1D2, b), F.C1D2)))) {
          // Hypergeometric2F1(a_,b_,c_,1/2) :=
          // (Sqrt(Pi)*Gamma(1/2+a/2+b/2))/(Gamma(1/2+a/2)*Gamma(1/2+b/2))
          // /; c==1/2*a+1/2*b+1/2,
          // (Sqrt(Pi)*Gamma(1/2+a/2+b/2))/(Gamma(1/2+a/2)*Gamma(1/2+b/2))
          IExpr v2 = F.C1D2.times(b);
          IExpr v1 = F.C1D2.times(a);
          return F.Times(F.CSqrtPi, F.Power(F.Gamma(F.Plus(F.C1D2, v1)), F.CN1),
              F.Power(F.Gamma(F.Plus(F.C1D2, v2)), F.CN1), F.Gamma(F.Plus(F.C1D2, v1, v2)));
        }
      }
      if (a.equals(c)) {
        return
        // [$ (1 - z)^(-b) $]
        F.Power(F.Subtract(F.C1, z), F.Negate(b)); // $$;
      }
      if (b.equals(c)) {
        return
        // [$ (1 - z)^(-a) $]
        F.Power(F.Subtract(F.C1, z), F.Negate(a)); // $$;
      }

      if (a.equals(b.plus(F.C1D2))//
          && c.equals(b.times(F.C2))) {
        // Hypergeometric2F1(b+1/2, b, 2*b, z) :=
        // (1+Sqrt(1-z))^(1-2*b)/(2^(1-2*b)*Sqrt(1-z))
        return F.Times(F.Power(F.C2, F.Plus(F.CN1, F.Times(F.C2, b))),
            F.Power(F.Plus(F.C1, F.Sqrt(F.Subtract(F.C1, z))), F.Plus(F.C1, F.Times(F.CN2, b))),
            F.Power(F.Subtract(F.C1, z), F.CN1D2));
      }

      // a or b is a negative integer -m: the series ends with the term of z^m, also for symbolic
      // or fractional values of the other parameters; a non-positive integer c was handled above
      int mi = terminatingDegree(a, b);
      if (mi > 0 && !(c.isInteger() && !c.isPositive())
          && (mi <= MAX_TERMINATING_DEGREE || (c.isInteger() && c.isPositive()))) {
        if (a.isRational() && b.isRational() && c.isRational() && !z.isInexactNumber()) {
          return hypergeometricPolynomial(a, b, c, z, mi);
        }
        // https://en.wikipedia.org/wiki/Hypergeometric_function#The_hypergeometric_series
        final IExpr other = a.isInteger() && a.toIntDefault() == -mi ? b : a;
        IInteger m = F.ZZ(mi);
        return combinedPolynomial(F.sum(n -> F.Times(F.Power(-1, n), F.Binomial(m, n),
            F.Pochhammer(other, n), F.Power(F.Pochhammer(c, n), F.CN1), F.Power(z, n)), 0, mi),
            mi, engine);
      }
      IExpr result = eulerTerminating(a, b, c, z);
      if (result.isPresent()) {
        return result;
      }
      if (a.isOne() && b.isInteger() && c.isInteger() && !z.isInexactNumber()) {
        int bi = b.toIntDefault();
        int ci = c.toIntDefault();
        if (bi > 1 && ci > bi && ci <= MAX_LOGARITHMIC_C) {
          return logarithmic1BC(bi, ci, z);
        }
      }
      return F.NIL;
    }

    /**
     * Up to this degree a terminating series with symbolic parameters is written over one
     * denominator; the multiplied out numerator of a longer series is much larger than the sum.
     */
    private static final int MAX_COMBINED_DEGREE = 6;

    /** Time budget in milliseconds for writing a terminating series over one denominator. */
    private static final long COMBINED_MILLIS = 500L;

    /**
     * A terminating series of degree <code>degree</code> over one denominator with its factors,
     * like <code>(t - s*z)/t</code>. A series with inexact numbers, a longer series, or one whose
     * combined form is much larger, stays a sum.
     */
    private static IExpr combinedPolynomial(IExpr sum, int degree, EvalEngine engine) {
      final IExpr polynomial = engine.evaluate(sum);
      if (degree > MAX_COMBINED_DEGREE || polynomial.isInexactNumber()
          || polynomial.has(IExpr::isInexactNumber, true)) {
        return polynomial;
      }
      IExpr combined = TimeLimits.callOrNil(engine, () -> {
        IExpr together = engine.evaluate(F.Together(polynomial));
        IExpr denominator = engine.evaluate(F.Denominator(together));
        if (denominator.isNumber()) {
          return together;
        }
        return engine.evaluate(F.Times(engine.evaluate(F.Numerator(together)),
            F.Power(engine.evaluate(F.Factor(denominator)), F.CN1)));
      }, MachineProfile.millis(COMBINED_MILLIS));
      if (combined.isNIL() || combined.leafCount() > 3L * polynomial.leafCount()) {
        return polynomial;
      }
      return combined;
    }

    /**
     * Test if <code>a</code> or <code>b</code> is an integer <code>t</code>, or an inexact number
     * with an integer value, with <code>c &lt;= t &lt;= 0</code>: the series ends before the pole
     * of its terms at <code>Pochhammer(c, 1-c)</code>.
     */
    private static boolean endsBeforePole(IExpr a, IExpr b, IInteger c) {
      for (IExpr x : new IExpr[] {a, b}) {
        if (x.isReal() && ((IReal) x).isNumIntValue() && !((IReal) x).isPositive()
            && !((IReal) x).isLT(c)) {
          return true;
        }
      }
      return false;
    }

    /**
     * The degree <code>m</code> of the terminating series if <code>a</code> or <code>b</code> is a
     * negative integer <code>-m</code>, the smaller one if both are.
     *
     * @return <code>0</code> if neither is a negative integer
     */
    private static int terminatingDegree(IExpr a, IExpr b) {
      int degree = 0;
      for (IExpr x : new IExpr[] {a, b}) {
        if (x.isInteger() && x.isNegative()) {
          int m = -x.toIntDefault();
          if (m > 0 && (degree == 0 || m < degree)) {
            degree = m;
          }
        }
      }
      return degree;
    }

    private static boolean isPositiveInteger(IExpr x) {
      return x.isInteger() && x.isPositive();
    }

    /**
     * The polynomial <code>Hypergeometric2F1(a, b, c, z)</code> for a non-positive integer
     * <code>c</code>, if <code>a</code> or <code>b</code> is an integer <code>t</code> with
     * <code>c &lt;= t &lt;= 0</code>, so that the series ends before the pole of its terms.
     *
     * @return {@link F#NIL} if the series doesn't end before the pole
     */
    private static @AllowNIL IExpr terminatingBeforePole(IExpr a, IExpr b, IInteger c, IExpr z) {
      int t = Integer.MIN_VALUE;
      for (IExpr x : new IExpr[] {a, b}) {
        if (x.isInteger() && !x.isPositive() && !((IInteger) x).isLT(c)) {
          t = Math.max(t, x.toIntDefault());
        }
      }
      if (t == Integer.MIN_VALUE || -t > MAX_TERMINATING_DEGREE) {
        return F.NIL;
      }
      if (!a.isRational() || !b.isRational()) {
        // a symbolic or inexact parameter: the terms up to z^(-t), whose Pochhammer(c, k) are
        // not 0
        final int m = -t;
        return combinedPolynomial(F.sum(k -> F.Times(F.Pochhammer(a, k), F.Pochhammer(b, k),
            F.Power(F.Times(F.Pochhammer(c, k), F.Factorial(k)), F.CN1), F.Power(z, k)), 0, m),
            m, EvalEngine.get());
      }
      return hypergeometricPolynomial(a, b, c, z, -t);
    }

    /**
     * <code>Sum(Pochhammer(a,k)*Pochhammer(b,k)/(Pochhammer(c,k)*k!)*z^k, {k, 0, m})</code> for
     * rational parameters, with the common denominator of its coefficients taken out:
     * <code>1-z/3</code> is written <code>(3-z)/3</code>.
     */
    private static IExpr hypergeometricPolynomial(IExpr a, IExpr b, IExpr c, IExpr z, int m) {
      IRational coefficient = F.C1;
      IRational[] coefficients = new IRational[m + 1];
      coefficients[0] = coefficient;
      IInteger denominator = F.C1;
      for (int k = 0; k < m; k++) {
        IInteger kk = F.ZZ(k);
        coefficient = coefficient.multiply(((IRational) a).add(kk))
            .multiply(((IRational) b).add(kk))
            .divideBy(((IRational) c).add(kk).multiply(F.ZZ(k + 1)));
        coefficients[k + 1] = coefficient;
        denominator = denominator.lcm(coefficient.denominator());
      }
      IASTAppendable sum = F.PlusAlloc(m + 1);
      for (int k = 0; k <= m; k++) {
        if (!coefficients[k].isZero()) {
          sum.append(F.Times(coefficients[k].multiply(denominator), F.Power(z, F.ZZ(k))));
        }
      }
      return F.Times(denominator.inverse(), sum.oneIdentity0());
    }

    /**
     * Euler's transformation
     * <code>2F1(a,b,c,z) == (1-z)^(c-a-b)*2F1(c-a,c-b,c,z)</code> for rational parameters, where
     * <code>c-a</code> or <code>c-b</code> is a non-positive integer and the transformed series
     * ends: <code>Hypergeometric2F1(3,3,1,z) == (1+4*z+z^2)/(1-z)^5</code>.
     *
     * @return {@link F#NIL} if the transformed series doesn't end
     */
    private static @AllowNIL IExpr eulerTerminating(IExpr a, IExpr b, IExpr c, IExpr z) {
      if (!a.isRational() || !b.isRational() || !c.isRational() || z.isInexactNumber()
          || isNonPositiveInteger(a) || isNonPositiveInteger(b) || isNonPositiveInteger(c)) {
        return F.NIL;
      }
      IRational ca = ((IRational) c).subtract((IRational) a);
      IRational cb = ((IRational) c).subtract((IRational) b);
      int m = Integer.MAX_VALUE;
      for (IRational x : new IRational[] {ca, cb}) {
        if (isNonPositiveInteger(x)) {
          m = Math.min(m, -x.toIntDefault());
        }
      }
      if (m > MAX_TERMINATING_DEGREE) {
        return F.NIL;
      }
      return F.Times(hypergeometricPolynomial(ca, cb, c, z, m),
          F.Power(F.Subtract(F.C1, z), ca.subtract((IRational) b)));
    }

    private static boolean isNonPositiveInteger(IExpr x) {
      return x.isInteger() && !x.isPositive();
    }

    /**
     * A terminating series <code>Hypergeometric2F1(a, b, c, z)</code> with inexact numbers among
     * its real or complex arguments: every inexact number is taken at its exact binary or decimal
     * value, the polynomial is summed exactly and only the sum is rounded, to doubles if all
     * inexact arguments are machine numbers, else to the working precision. With rounded terms the
     * sum loses all its digits when the terms are much larger than the sum:
     * <code>Hypergeometric2F1(-120, 1.25, 2.75, 0.5+0.5*I)</code> gave <code>-59.6-744.0*I</code>
     * for <code>0.00388-0.00574*I</code>, and <code>Hypergeometric2F1(-2, 3, 4, 0.7)</code> gave
     * <code>0.244</code> for the double nearest to <code>0.24400000000000002</code>.
     *
     * @return {@link F#NIL} if an argument is not a number of this kind, no argument is inexact, the
     *         series has more than {@link #MAX_MACHINE_TERMINATING_DEGREE} terms or doesn't end
     *         before a pole of its terms
     */
    private static @AllowNIL IExpr inexactTerminating(IExpr a, IExpr b, IExpr c, IExpr z,
        EvalEngine engine) {
      final IExpr[] args = {a, b, c, z};
      // the argument i is (re[i] + I*im[i])/den[i] with integers
      final BigInteger[] re = new BigInteger[4];
      final BigInteger[] im = new BigInteger[4];
      final BigInteger[] den = new BigInteger[4];
      boolean inexact = false;
      boolean arbitrary = false;
      boolean complex = false;
      for (int i = 0; i < 4; i++) {
        final IExpr x = args[i];
        final BigFraction xRe;
        final BigFraction xIm;
        if (x.isComplex() || x.isComplexNumeric()) {
          xRe = exactReal(((INumber) x).re());
          xIm = exactReal(((INumber) x).im());
          complex = true;
        } else {
          xRe = exactReal(x);
          xIm = BigFraction.ZERO;
        }
        if (xRe == null || xIm == null) {
          return F.NIL;
        }
        inexact |= x.isInexactNumber();
        arbitrary |= x instanceof ApfloatNum || x instanceof ApcomplexNum;
        den[i] = lcm(xRe.getDenominator(), xIm.getDenominator());
        re[i] = xRe.getNumerator().multiply(den[i].divide(xRe.getDenominator()));
        im[i] = xIm.getNumerator().multiply(den[i].divide(xIm.getDenominator()));
      }
      if (!inexact || (re[3].signum() == 0 && im[3].signum() == 0)) {
        return F.NIL;
      }
      // the series ends with the term of z^m for the larger non-positive integer of a and b
      int m = -1;
      for (int i = 0; i < 2; i++) {
        if (im[i].signum() == 0 && den[i].equals(BigInteger.ONE) && re[i].signum() <= 0
            && re[i].bitLength() < 31) {
          final int degree = -re[i].intValue();
          m = m < 0 ? degree : Math.min(m, degree);
        }
      }
      if (m <= 0 || m > MAX_MACHINE_TERMINATING_DEGREE) {
        return F.NIL;
      }
      if (arbitrary) {
        return arbitraryTerminating(re, im, den, m, complex, engine);
      }
      final BigInteger abzd = den[0].multiply(den[1]).multiply(den[3]);
      // Horner's scheme from the last term: v(m) == 1, v(k) == 1 + p(k)*z/q(k)*v(k+1) with the
      // Gaussian integers p(k) == (a+k)*(b+k)*den(a)*den(b)*den(c) and
      // q(k) == (c+k)*(k+1)*den(a)*den(b)*den(c); v(k) == n/d with Gaussian integers n and d
      BigInteger[] n = {BigInteger.ONE, BigInteger.ZERO};
      BigInteger[] d = {BigInteger.ONE, BigInteger.ZERO};
      final BigInteger[] zz = {re[3], im[3]};
      for (int k = m - 1; k >= 0; k--) {
        if ((k & 63) == 0) {
          engine.checkTimeLimit();
        }
        final BigInteger kk = BigInteger.valueOf(k);
        final BigInteger[] cTerm = {re[2].add(kk.multiply(den[2])), im[2]};
        if (cTerm[0].signum() == 0 && cTerm[1].signum() == 0) {
          return F.NIL;
        }
        final BigInteger[] p = gaussianTimes(
            gaussianTimes(new BigInteger[] {re[0].add(kk.multiply(den[0])), im[0]},
                new BigInteger[] {re[1].add(kk.multiply(den[1])), im[1]}),
            new BigInteger[] {den[2], BigInteger.ZERO});
        final BigInteger qFactor = BigInteger.valueOf(k + 1L).multiply(abzd);
        final BigInteger[] q = {cTerm[0].multiply(qFactor), cTerm[1].multiply(qFactor)};
        final BigInteger[] qd = gaussianTimes(q, d);
        final BigInteger[] pzn = gaussianTimes(gaussianTimes(p, zz), n);
        n = new BigInteger[] {qd[0].add(pzn[0]), qd[1].add(pzn[1])};
        d = qd;
      }
      // n/d == n*Conjugate(d)/|d|^2
      final BigInteger[] numerator = gaussianTimes(n, new BigInteger[] {d[0], d[1].negate()});
      final BigInteger norm = d[0].multiply(d[0]).add(d[1].multiply(d[1]));
      final double real = HypergeometricFunctions.roundToDouble(numerator[0], norm);
      if (!complex) {
        return F.num(real);
      }
      return F.complexNum(real, HypergeometricFunctions.roundToDouble(numerator[1], norm));
    }

    /**
     * The terminating series of {@link #inexactTerminating} with arbitrary precision arguments.
     *
     * @return {@link F#NIL} if a pole of the terms comes before the end or the cancellation needs
     *         too many digits
     */
    private static @AllowNIL IExpr arbitraryTerminating(BigInteger[] re, BigInteger[] im,
        BigInteger[] den, int m, boolean complex, EvalEngine engine) {
      Apcomplex sum = ApcomplexHypergeometricMath.terminating2F1(re, im, den, m,
          EvalEngine.getApfloat().precision(), engine::checkTimeLimit);
      if (sum == null) {
        return F.NIL;
      }
      return complex ? F.complexNum(sum) : F.num(sum.real());
    }

    /** The product of the Gaussian integers <code>x[0]+I*x[1]</code> and <code>y[0]+I*y[1]</code>. */
    private static BigInteger[] gaussianTimes(BigInteger[] x, BigInteger[] y) {
      if (x[1].signum() == 0 && y[1].signum() == 0) {
        return new BigInteger[] {x[0].multiply(y[0]), BigInteger.ZERO};
      }
      return new BigInteger[] {x[0].multiply(y[0]).subtract(x[1].multiply(y[1])),
          x[0].multiply(y[1]).add(x[1].multiply(y[0]))};
    }

    private static BigInteger lcm(BigInteger x, BigInteger y) {
      return x.divide(x.gcd(y)).multiply(y);
    }

    /**
     * The exact value of a rational, machine or arbitrary precision real number, or
     * <code>null</code>.
     */
    private static BigFraction exactReal(IExpr x) {
      if (x instanceof ApfloatNum) {
        java.math.BigDecimal decimal =
            new java.math.BigDecimal(((ApfloatNum) x).apfloatValue().toString(true));
        return decimal.scale() <= 0 ? new BigFraction(decimal.toBigIntegerExact())
            : new BigFraction(decimal.unscaledValue(), BigInteger.TEN.pow(decimal.scale()));
      }
      if (x instanceof Num) {
        double d = ((Num) x).doubleValue();
        return Double.isFinite(d) ? new BigFraction(d) : null;
      }
      if (x.isRational()) {
        return new BigFraction(((IRational) x).toBigNumerator(),
            ((IRational) x).toBigDenominator());
      }
      return null;
    }

    /**
     * <code>Hypergeometric2F1(1, b, c, z)</code> for integers <code>1 &lt; b &lt; c</code>, from
     * the integral
     * <code>Gamma(c)/(Gamma(b)*Gamma(c-b))*Integrate(t^(b-1)*(1-t)^(c-b-1)/(1-z*t), {t,0,1})</code>.
     * With <code>p(t) == t^(b-1)*(1-t)^(c-b-1)</code> and <code>w == 1/z</code> the integrand is
     * <code>(p(t)-p(w))/(1-z*t) + p(w)/(1-z*t)</code>, a polynomial in <code>t</code> plus a term
     * which integrates to <code>-p(w)*Log(1-z)/z</code>. The rational content is taken out with the
     * sign which makes the coefficient of the logarithm positive.
     */
    private static IExpr logarithmic1BC(int b, int c, IExpr z) {
      // the result times z^(c-1)/Gamma-quotient: sum(poly[e]*z^e) + Log(1-z)*sum(log[e]*z^e)
      final IRational[] poly = new IRational[c];
      final IRational[] log = new IRational[c];
      java.util.Arrays.fill(poly, F.C0);
      java.util.Arrays.fill(log, F.C0);
      for (int j = b - 1; j <= c - 2; j++) {
        // the coefficient of t^j in p(t)
        IInteger pj = AbstractIntegerSym.binomial(c - b - 1, j - b + 1);
        if (((j - b + 1) & 1) == 1) {
          pj = pj.negate();
        }
        log[c - 2 - j] = log[c - 2 - j].subtract(pj);
        for (int i = 0; i < j; i++) {
          int e = c - 1 - j + i;
          poly[e] = poly[e].subtract(pj.divideBy(F.ZZ(i + 1)));
        }
      }
      final IInteger gammaQuotient = F.ZZ(c - 1).factorial()
          .div(F.ZZ(b - 1).factorial().multiply(F.ZZ(c - b - 1).factorial()));
      if (z.isRational()) {
        IRational zr = (IRational) z;
        IRational polyValue = F.C0;
        IRational logValue = F.C0;
        for (int e = c - 1; e >= 0; e--) {
          polyValue = polyValue.multiply(zr).add(poly[e]);
          logValue = logValue.multiply(zr).add(log[e]);
        }
        IRational scale = gammaQuotient.divideBy(zr.powerRational(c - 1));
        polyValue = polyValue.multiply(scale);
        logValue = logValue.multiply(scale);
        IRational oneMinusZ = F.C1.subtract(zr);
        IExpr logarithm = F.Log(oneMinusZ);
        if (oneMinusZ.isPositive() && oneMinusZ.isLT(F.C1)) {
          // Log(2/3) is written -Log(3/2); a negative 1-z keeps its principal logarithm
          logarithm = F.Log(oneMinusZ.inverse());
          logValue = logValue.negate();
        }
        IRational content = rationalContent(new IRational[] {polyValue, logValue}, logValue);
        return F.Times(content, F.Plus(polyValue.divideBy(content),
            F.Times(logValue.divideBy(content), logarithm)));
      }
      IRational[] all = new IRational[2 * c];
      for (int e = 0; e < c; e++) {
        poly[e] = poly[e].multiply(gammaQuotient);
        log[e] = log[e].multiply(gammaQuotient);
        all[e] = poly[e];
        all[c + e] = log[e];
      }
      IRational leadingLog = F.C0;
      for (int e = c - 1; e >= 0 && leadingLog.isZero(); e--) {
        leadingLog = log[e];
      }
      IRational content = rationalContent(all, leadingLog);
      IASTAppendable polySum = F.PlusAlloc(c);
      IASTAppendable logSum = F.PlusAlloc(c);
      for (int e = 0; e < c; e++) {
        if (!poly[e].isZero()) {
          polySum.append(F.Times(poly[e].divideBy(content), F.Power(z, F.ZZ(e))));
        }
        if (!log[e].isZero()) {
          logSum.append(F.Times(log[e].divideBy(content), F.Power(z, F.ZZ(e))));
        }
      }
      return F.Times(content, F.Plus(polySum.oneIdentity0(),
          F.Times(logSum.oneIdentity0(), F.Log(F.Subtract(F.C1, z)))),
          F.Power(z, F.ZZ(1 - c)));
    }

    /**
     * The positive rational <code>g</code> for which the numbers divided by <code>g</code> are
     * coprime integers, with the sign of <code>sign</code>.
     */
    private static IRational rationalContent(IRational[] numbers, IRational sign) {
      IInteger numerator = F.C0;
      IInteger denominator = F.C1;
      for (IRational x : numbers) {
        if (!x.isZero()) {
          numerator = numerator.gcd(x.numerator());
          denominator = denominator.lcm(x.denominator());
        }
      }
      if (numerator.isZero()) {
        return F.C1;
      }
      IRational content = F.QQ(numerator, denominator);
      return sign.isNegative() ? content.negate() : content;
    }

    private static IExpr hypergeometric2F1ABHalfZ(IExpr a, IExpr z) {
      // Hypergeometric2F1(a_, b_, 1/2, z_) :=
      // Cos((-1+2*(1-a))*ArcSin(Sqrt(z)))/Sqrt(1-z)
      // /; 1==a+b,
      return F.Times(F.Power(F.Subtract(F.C1, z), F.CN1D2),
          F.Cos(F.Times(F.Plus(F.CN1, F.Times(F.C2, F.Subtract(F.C1, a))), F.ArcSin(F.Sqrt(z)))));
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 4) {
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber b = (IInexactNumber) ast.arg2();
        IInexactNumber c = (IInexactNumber) ast.arg3();
        IInexactNumber z = (IInexactNumber) ast.arg4();
        IExpr result = inexactTerminating(a, b, c, z, engine);
        if (result.isPresent()) {
          return result;
        }
        result = basicRewrite(a, b, c, z, engine).eval(engine);
        if (result.isPresent()) {
          return result;
        }
        try {
          result = a.hypergeometric2F1(b, c, z);
          if (result.isNumber()) {
            return result;
          }
        } catch (ValidateException ve) {
          return Errors.printMessage(ast.topHead(), ve, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class Hypergeometric2F1Regularized extends AbstractFunctionEvaluator
 {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      IExpr z = ast.arg4();
      IExpr result = basicRewrite(a, b, c, z);
      if (result.isPresent()) {
        return result;
      }
      if (c.isInteger() && !c.isPositive()) {
        // the terms before z^(1-c) vanish: Hypergeometric2F1Regularized(a, b, -n, z) ==
        // Pochhammer(a, n+1)*Pochhammer(b, n+1)*z^(n+1)*
        // Hypergeometric2F1Regularized(a+n+1, b+n+1, n+2, z)
        IInteger n1 = ((IInteger) c).negate().inc();
        return F.Times(F.Pochhammer(a, n1), F.Pochhammer(b, n1), F.Power(z, n1),
            F.Hypergeometric2F1Regularized(a.plus(n1), b.plus(n1), n1.inc(), z));
      }
      if (c.isRational() && !(c.isInteger() && !c.isPositive()) && !engine.isNumericMode()) {
        // Hypergeometric2F1(a,b,c,z)/Gamma(c), where Hypergeometric2F1 has a closed form
        IExpr hypergeometric2F1 = engine.evaluate(F.Hypergeometric2F1(a, b, c, z));
        if (hypergeometric2F1.isFree(x -> x.isAST(S.Hypergeometric2F1)
            || x.isAST(S.Hypergeometric2F1Regularized) || x.isAST(S.HypergeometricPFQ), true)) {
          return F.Times(F.Power(F.Gamma(c), F.CN1), hypergeometric2F1);
        }
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr a, IExpr b, IExpr c, IExpr z) {
      if (a.isZero() || b.isZero() || z.isZero()) {
        if (!c.isPossibleZero(true, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          // 1/Gamma(c)
          return F.Power(F.Gamma(c), F.CN1);
        }
      }
      if (a.compareTo(b) > 0) {
        // permutation symmetry
        return F.Hypergeometric2F1Regularized(b, a, c, z);
      }

      if (c.isZero() && a.equals(b)) {
        // Hypergeometric2F1Regularized(a_, a_, 0, z_) := a^2*z*Hypergeometric2F1(1 + a, 1 + a, 2,
        // z)
        return F.Times(F.Sqr(a), z, F.Hypergeometric2F1(F.Plus(F.C1, a), F.Plus(F.C1, a), F.C2, z));
      }
      // if (engine.isNumericMode()) {
      // // TODO regularize Hypergeometric2F1 for negative integer values of the third parameter
      // if (a.isNumber() //
      // && b.isNumber() //
      // && (c.isNumber() //
      // && (!((INumber) c).fractionalPart().isZero() || c.isNonNegativeResult()))//
      // && z.isNumber()) {
      // return F.Divide(F.Hypergeometric2F1(a, b, c, z), F.Gamma(c));
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 4) {
        IInexactNumber a = (IInexactNumber) ast.arg1();
        IInexactNumber b = (IInexactNumber) ast.arg2();
        IInexactNumber c = (IInexactNumber) ast.arg3();
        IInexactNumber z = (IInexactNumber) ast.arg4();
        IExpr temp = basicRewrite(a, b, c, z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        try {
          return a.hypergeometric2F1Regularized(b, c, z);
        } catch (ArithmeticException e) {
          Errors.printMessage(S.Hypergeometric2F1, e, engine);
          if (Num.isDivisionByZero(e)) {
            return F.ComplexInfinity;
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class HypergeometricPFQ extends AbstractFunctionEvaluator
      implements IFunctionExpand {
    /**
     * Largest <code>Abs(z)</code> for which
     * <code>HypergeometricPFQ({1,...,1},{2,...,2},z)</code> is summed term by term.
     */
    private static final double MAX_ONES_TWOS_ABS_Z = 10000.0;

    /**
     * Rewrite <code>HypergeometricPFQ({a1,a2},{},z)</code> with <code>HypergeometricU</code>, see
     * {@link #hypergeometric2F0(IExpr, IExpr, IExpr)}. Otherwise cancel the upper and lower
     * parameters which are equal over one common denominator, such as <code>(2+2*v)/2</code> and
     * <code>1+v</code>, and expand what remains.
     */
    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.argSize() != 3 || !ast.arg1().isList() || !ast.arg2().isList()) {
        return F.NIL;
      }
      IAST a = (IAST) ast.arg1();
      IAST b = (IAST) ast.arg2();
      if (a.isList2() && b.isEmpty()) {
        return hypergeometric2F0(a.arg1(), a.arg2(), ast.arg3());
      }
      if (a.isEmpty() || b.isEmpty()) {
        return F.NIL;
      }
      IExpr[] lower = new IExpr[b.argSize()];
      for (int j = 0; j < lower.length; j++) {
        lower[j] = overOneDenominator(b.get(j + 1), engine);
      }
      boolean[] cancelled = new boolean[lower.length];
      IASTAppendable upper = F.ListAlloc(a.argSize());
      boolean changed = false;
      for (IExpr ai : a) {
        IExpr together = overOneDenominator(ai, engine);
        int index = -1;
        // an upper parameter -n ends the series before a lower parameter -n makes it undefined
        for (int j = 0; j < lower.length
            && !(together.isZero() || together.isMathematicalIntegerNegative()); j++) {
          if (!cancelled[j] && lower[j].equals(together)) {
            index = j;
            break;
          }
        }
        if (index >= 0) {
          cancelled[index] = true;
          changed = true;
        } else {
          upper.append(ai);
        }
      }
      if (!changed) {
        return F.NIL;
      }
      IASTAppendable remaining = F.ListAlloc(lower.length);
      for (int j = 0; j < lower.length; j++) {
        if (!cancelled[j]) {
          remaining.append(b.get(j + 1));
        }
      }
      return F.FunctionExpand(F.HypergeometricPFQ(upper, remaining, ast.arg3()));
    }

    /** <code>Together(p)</code>, which leaves a number or a symbol as it is. */
    private static IExpr overOneDenominator(IExpr p, EvalEngine engine) {
      return p.isAtom() ? p : engine.evaluate(F.Together(p));
    }


    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr z = ast.arg3();
      if (z.isList()) {
        // thread elementwise over list in arg3
        return z.mapThread(ast.setAtCopy(3, F.Slot1), 3);
      }
      return hypergeometricPFQ(engine, a, b, z).eval(engine);
    }

    /**
     * <code>HypergeometricPFQ({1}, {3/2,c}, z) ==
     * Sqrt(Pi)/2*z^(1/4-c/2)*Gamma(c)*StruveL(c-3/2, 2*Sqrt(z))</code>, and with <code>1/2</code>
     * instead of <code>3/2</code> <code>1 + Sqrt(Pi)*z^(3/4-c/2)*Gamma(c)*StruveL(c-1/2,
     * 2*Sqrt(z))</code>. An argument <code>-w</code> which is written with a minus sign gives the
     * same formulas in <code>w</code> with <code>StruveH</code>, and <code>1 - ...</code>, without
     * the root of a negative argument.
     */
    private static @AllowNIL IExpr struveFunction(IAST a, IAST b, IExpr z) {
      if (a.argSize() != 1 || !a.arg1().isOne() || b.argSize() != 2
          || z.isInexactNumber()) {
        return F.NIL;
      }
      final int index = b.arg1().equals(F.C3D2) || b.arg1().equals(F.C1D2) ? 1
          : b.arg2().equals(F.C3D2) || b.arg2().equals(F.C1D2) ? 2 : 0;
      if (index == 0) {
        return F.NIL;
      }
      final IExpr negated = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      final IExpr w = negated.orElse(z);
      final IBuiltInSymbol head = negated.isPresent() ? S.StruveH : S.StruveL;
      final IExpr c = b.get(3 - index);
      // z^(-n-1)*StruveH(n, z) is an even function of z, so that each root of w can be taken
      final IExpr r = evenRoot(w);
      final IExpr base = r.orElse(w);
      final IExpr scale = r.isPresent() ? F.C1 : F.C1D2;
      final IExpr root = F.Times(F.C2, F.Power(base, scale));
      if (b.get(index).equals(F.C3D2)) {
        return F.Times(F.C1D2, F.Sqrt(S.Pi),
            F.Power(base, F.Times(scale, F.Subtract(F.C1D2, c))), F.Gamma(c),
            F.binaryAST2(head, F.Subtract(c, F.C3D2), root));
      }
      return F.Plus(F.C1,
          F.Times(negated.isPresent() ? F.CN1 : F.C1, F.Sqrt(S.Pi),
              F.Power(base, F.Times(scale, F.Subtract(F.C3D2, c))), F.Gamma(c),
              F.binaryAST2(head, F.Subtract(c, F.C1D2), root)));
    }

    /**
     * <code>c*x</code> for <code>c^2*x^2</code>.
     *
     * @return {@link F#NIL} if <code>w</code> isn't a positive number times even powers
     */
    private static @AllowNIL IExpr evenRoot(IExpr w) {
      final IAST factors = w.isTimes() ? (IAST) w : F.Times(w);
      if (!factors.forAll(x -> x.isEvenIntegerPower() || x.isPositive())
          || !factors.exists(x -> x.isEvenIntegerPower())) {
        return F.NIL;
      }
      return factors.map(x -> x.isEvenIntegerPower() && !x.isNumber()
          ? F.Power(x.base(), F.QQ((IInteger) x.exponent(), F.C2))
          : F.Sqrt(x));
    }

    /**
     * The function without an upper and a lower parameter which are equal. A nonpositive integer
     * stays: as an upper parameter it ends the series, as a lower one it is a pole.
     */
    private static @AllowNIL IExpr commonParameter(IAST a, IAST b, IExpr z) {
      for (int i = 1; i < a.size(); i++) {
        final IExpr parameter = a.get(i);
        if (parameter.isZero() || parameter.isMathematicalIntegerNegative()
            || parameter.isInexactNumber()) {
          continue;
        }
        final int j = b.indexOf(parameter);
        if (j > 0) {
          return F.HypergeometricPFQ(a.splice(i), b.splice(j), z);
        }
      }
      return F.NIL;
    }

    /** The elementary functions with sorted parameters at an exact argument. */
    private static @AllowNIL IExpr elementaryPFQ(IAST a, IAST b, IExpr z) {
      if (z.isInexactNumber() || b.argSize() != 2) {
        return F.NIL;
      }
      if (a.argSize() == 3 && a.forAll(x -> x.isOne()) && b.arg1().equals(F.C3D2)
          && b.arg2().equals(F.C2)) {
        // ArcSin(Sqrt(z))^2/z
        return F.Divide(F.Sqr(F.ArcSin(F.Sqrt(z))), z);
      }
      if (a.isEmpty() && b.arg1().equals(F.C1D3) && b.arg2().equals(F.QQ(2, 3))) {
        // every third term of the exponential series, with t = 3*z^(1/3):
        // (E^t + 2*E^(-t/2)*Cos(Sqrt(3)/2*t))/3
        // the value is the same for each of the three cube roots, so that (y^3)^(1/3) is y and a
        // negative number has a real root
        final IExpr t = z.isNegativeResult() || z.isTimes() && z.first().isNegative()
            ? F.Times(F.CN3, F.PowerExpand(F.Power(F.Negate(z), F.C1D3)))
            : F.Times(F.C3, F.PowerExpand(F.Power(z, F.C1D3)));
        return F.Times(F.C1D3, F.Plus(F.Exp(t), F.Times(F.C2, F.Exp(F.Times(F.CN1D2, t)),
            F.Cos(F.Times(F.C1D2, F.CSqrt3, t)))));
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr hypergeometricPFQ(EvalEngine engine, IExpr a, IExpr b, IExpr z) {

      if (a.isList() && b.isList()) {
        if (z.isZero()) {
          return F.C1;
        }
        IExpr struve = struveFunction((IAST) a.normal(false), (IAST) b.normal(false), z);
        if (struve.isPresent()) {
          return struve;
        }
      }

      if (a.isList() && b.isList()) {
        for (IExpr lower : (IAST) b.normal(false)) {
          if (lower.isInexactNumber() && isSeriesPole(lower, (IAST) a.normal(false), z)) {
            return F.CComplexInfinity;
          }
        }
      }

      IAST aVector = F.NIL;
      IAST bVector = F.NIL;
      int aLength = a.isVector();
      int bLength = b.isVector();
      if (aLength > 0) {
        aVector = (IAST) a.normal(false);
        if (!aVector.hasFlag(Flag.IS_SORTED)) {
          IASTMutable aResult = aVector.copy();
          if (EvalAttributes.sortWithFlags(aResult)) {
            return F.HypergeometricPFQ(aResult, b, z);
          }
          aVector.addFlag(Flag.IS_SORTED);
        }
        a = aVector;
      } else if (aLength == 0) {
        aVector = F.CEmptyList;
      }
      if (bLength > 0) {
        if (aVector.isPresent() && aLength > 0 && aVector.exists(x -> x.isZero())) {
          // https://functions.wolfram.com/HypergeometricFunctions/HypergeometricPFQ/03/01/03/0001/
          return F.C1;
        }
        bVector = (IAST) b.normal(false);
        if (!bVector.hasFlag(Flag.IS_SORTED)) {
          IASTMutable bResult = bVector.copy();
          if (EvalAttributes.sortWithFlags(bResult)) {
            return F.HypergeometricPFQ(a, bResult, z);
          }
          bVector.addFlag(Flag.IS_SORTED);
        }
        b = bVector;
      } else if (bLength == 0) {
        bVector = F.CEmptyList;
      }

      if (aVector.isPresent() && bVector.isPresent()) {
        IExpr elementary = commonParameter(aVector, bVector, z);
        if (elementary.isNIL()) {
          elementary = elementaryPFQ(aVector, bVector, z);
        }
        if (elementary.isPresent()) {
          return elementary;
        }
      }

      final boolean divergent = aVector.isPresent() && bVector.isPresent()
          && aVector.argSize() > bVector.argSize() + 1;
      if (divergent && aVector.exists(x -> x.isZero())) {
        return F.C1;
      }
      if (aVector.argSize() > 0) {
        // the series with the upper parameters {-7/2,-2} ends with the term of z^2
        final int n = lastTermExponent(aVector);
        if (n < 0) {
          if (z.isInexactNumber() || a.isInexactVector() > 0 || b.isInexactVector() > 0) {
            // the terms of the polynomial alternate: summed with the digits which they cancel
            IExpr series = seriesHypergeometricPFQ(aVector, bVector, z, engine);
            if (series.isPresent()) {
              return series;
            }
          }
          return hypergeometricPFQNegativeN(aVector, bVector, z, n, engine);
        }
      }
      if (aVector.argSize() > 0 && bVector.argSize() > 0) {
        if (b.isList1()) {
          if (a.isList1()) {
            return engine.evaluateNIL(F.Hypergeometric1F1(a.first(), b.first(), z));
          }
          if (a.isList2()) {
            // there are rules in Hypergeometric2F1Rules.m - don't use direct call
            return engine.evaluateNIL(F.Hypergeometric2F1(a.first(), a.second(), b.first(), z));
          }
        }
        if (aVector.equals(bVector)) {
          // HypergeometricPFQ({b___},{b___},z_) := E^(z),
          return F.Exp(z);
        }
      } else if (aVector.argSize() == 0) {
        if (bVector.argSize() == 0) {
          return F.Exp(z);
        }
        if (bVector.argSize() == 1) {
          // there are no rules for Hypergeometric0F1 - use direct call
          return hyperGeometric0F1Symbolic(b.first(), z, engine);
        }
      }
      if (divergent && z.isReal() && z.isPositive() && aVector.forAll(x -> x.isPositive())
          && bVector.forAll(x -> x.isPositive())) {
        // a divergent series of positive terms
        return F.CComplexInfinity;
      }
      if (divergent && z.isNumber() && aVector.forAll(x -> x.isNumber())
          && bVector.forAll(x -> x.isNumber()) && (z.isInexactNumber() || a.isInexactVector() > 0
              || b.isInexactVector() > 0 || engine.isNumericMode())) {
        // the series diverges for every z!=0: the value is the function which it is the asymptotic
        // expansion of
        if (z.im().isZero() && z.re().isPositive()) {
          // on the cut z>0 the function has no value
          return F.CComplexInfinity;
        }
        if (bVector.exists(x -> x.isZero() || x.isMathematicalIntegerNegative())) {
          return F.CComplexInfinity;
        }
        if (aVector.argSize() == 2 && bVector.argSize() == 0) {
          IExpr a1 = aVector.arg1();
          IExpr a2 = aVector.arg2();
          IExpr value;
          if (z.re().isPositive() && z.im().isNegative()
              && engine.evaluate(F.Power(z, F.CN1)).im().isZero()) {
            // below the cut, with an imaginary part which 1/z rounds away: the conjugate of the
            // value on the cut for the conjugated parameters
            value = engine.evaluate(hypergeometric2F0(a1.conjugate(), a2.conjugate(), z.re()));
            if (value.isNumber()) {
              value = value.conjugate();
            }
          } else {
            value = engine.evaluate(hypergeometric2F0(a1, a2, z));
          }
          // no number for a parameter out of the range of HypergeometricU: the series has none
          // either
          return value.isNumber() ? value : F.NIL;
        }
        IExpr value = divergentSeries(aVector, bVector, z, engine);
        if (value.isNumber()) {
          return value;
        }
        // otherwise the sum up to the smallest term, where it reaches the precision
      }
      // numeric mode isn't set here

      if (a.argSize() > 0 && b.argSize() == a.argSize() - 1) {
        if (a.forAll(x -> x.isOne()) && b.forAll(x -> x.isNumEqualInteger(F.C2))) {
          return F.Divide(F.PolyLog(F.ZZ(b.argSize()), z), z);
        }
      }

      if (z.isInexactNumber() || a.isInexactVector() > 0 || b.isInexactVector() > 0) {
        return numericHypergeometricPFQ(a, b, z, engine);
      }
      if (engine.isNumericMode() && z.isNumber()) {
        // N() of exact arguments
        return seriesHypergeometricPFQ(a, b, z, engine);
      }
      return F.NIL;
    }

    /**
     * <code>HypergeometricPFQ({a1,a2},{},z)</code> as
     * <code>(-1/z)^a1*HypergeometricU(a1,1+a1-a2,-1/z)</code>.
     *
     * <p>
     * Unless it ends, the series of <sub>2</sub>F<sub>0</sub> diverges for every <code>z!=0</code>;
     * it is the asymptotic expansion of this function, which is how mpmath's <code>hyp2f0</code>
     * defines <sub>2</sub>F<sub>0</sub>.
     *
     * @see <a href="https://mpmath.org/doc/current/functions/hypergeometric.html#hyp2f0">mpmath -
     *      hyp2f0</a>
     */
    private static IExpr hypergeometric2F0(IExpr a1, IExpr a2, IExpr z) {
      IExpr minusInverseZ = F.Negate(F.Power(z, F.CN1));
      return F.Times(F.Power(minusInverseZ, a1),
          F.HypergeometricU(a1, F.Plus(F.C1, a1, F.Negate(a2)), minusInverseZ));
    }

    /**
     * <code>HypergeometricPFQ({a1,...,ap},{b1,...,bq},z)</code> for <code>p&gt;q+1</code> as
     *
     * <pre>
     * Gamma(b1)*...*Gamma(bq)/(Gamma(a1)*...*Gamma(ap))*MeijerG({{1-a1,...,1-ap},{}},{{0},{1-b1,...,1-bq}},-z)
     * </pre>
     *
     * <p>
     * which the divergent series is the asymptotic expansion of. The cut <code>z&gt;0</code> is
     * left to the caller.
     *
     * @return a number, or an expression which isn't one if there is no value
     */
    private static IExpr divergentSeries(IAST aVector, IAST bVector, IExpr z, EvalEngine engine) {
      IASTAppendable upper = F.ListAlloc(aVector.argSize());
      IASTAppendable lower = F.ListAlloc(bVector.argSize());
      IASTAppendable factor = F.TimesAlloc(aVector.argSize() + bVector.argSize() + 1);
      for (IExpr ai : aVector) {
        upper.append(F.Subtract(F.C1, ai));
        factor.append(F.Power(F.Gamma(ai), F.CN1));
      }
      for (IExpr bi : bVector) {
        lower.append(F.Subtract(F.C1, bi));
        factor.append(F.Gamma(bi));
      }
      factor.append(
          F.MeijerG(F.list(upper, F.CEmptyList), F.list(F.list(F.C0), lower), z.negate()));
      return engine.evaluate(factor);
    }

    /**
     * The exponent <code>-n</code> of the last term of the series: the non-positive integer upper
     * parameter which is next to <code>0</code>.
     *
     * @return <code>0</code> if the series doesn't end
     */
    private static int lastTermExponent(IAST aVector) {
      int last = 0;
      for (IExpr ai : aVector) {
        if (ai.isMathematicalIntegerNegative()) {
          int n = ai.toIntDefault();
          if (F.isPresent(n) && n < 0 && (last == 0 || n > last)) {
            last = n;
          }
        }
      }
      return last;
    }

    /**
     * HypergeometricPFQ for negative integer n.
     * <p>
     * See <a href=
     * "https://functions.wolfram.com/HypergeometricFunctions/HypergeometricPFQ/02/0002/">functions.wolfram.com
     * - HypergeometricPFQ</a>
     * 
     * @param aVector
     * @param bVector
     * @param z
     * @param n
     * @param engine
     * 
     * @return
     */
    private static IExpr hypergeometricPFQNegativeN(IAST aVector, IAST bVector, IExpr z, int n,
        EvalEngine engine) {
      n = -n;
      // Sum(Product(Pochhammer(Subscript(a,j),k),{j,1,p})*z^k/(Product(Pochhammer(Subscript(b,j),k),{j,
      // 1,q})*k!),{k,0,n}), every term from the one before
      IASTAppendable sum = F.PlusAlloc(n + 1);
      IExpr term = F.C1;
      sum.append(term);
      for (int k = 0; k < n; k++) {
        IASTAppendable factor = F.TimesAlloc(aVector.argSize() + bVector.argSize() + 2);
        factor.append(term);
        factor.append(z);
        factor.append(F.QQ(1, k + 1L));
        for (int i = 1; i <= aVector.argSize(); i++) {
          factor.append(F.Plus(aVector.get(i), F.ZZ(k)));
        }
        for (int i = 1; i <= bVector.argSize(); i++) {
          IExpr denominator = engine.evaluate(F.Plus(bVector.get(i), F.ZZ(k)));
          if (denominator.isZero()) {
            // a non-positive integer of the lower parameters before the series ends
            return F.CComplexInfinity;
          }
          factor.append(F.Power(denominator, F.CN1));
        }
        term = engine.evaluate(factor);
        if (term.isZero()) {
          break;
        }
        sum.append(term);
      }
      return engine.evaluate(sum);
    }

    /**
     * Numerically evaluate <code>HypergeometricPFQ({1,...,1},{2,...,2},z)</code> for <code>p</code>
     * ones and <code>p</code> twos, which is the entire function
     * <code>Sum(z^k/((k+1)^p*k!), {k,0,Infinity})</code>.
     *
     * <p>
     * Because the function is entire the <code>Abs(z)<=1</code> restriction of the generic
     * {@link HypergeometricJS#hypergeometricPFQ(double[], double[], double)} doesn't apply here.
     * For <code>z</code> far below <code>0</code> the summands grow to about <code>E^Abs(z)</code>
     * before they cancel, so the sum is accumulated with about <code>Abs(z)/Log(10)</code> guard
     * digits.
     *
     * @param p the number of <code>1</code> parameters, which equals the number of <code>2</code>
     *        parameters
     * @param z the argument of the hypergeometric function
     * @return {@link F#NIL} if no numerical result can be calculated
     */
    private static @AllowNIL IExpr onesTwosPFQ(int p, INumber z, EvalEngine engine) {
      Apcomplex zc = z.apcomplexValue();
      double absZ = ApcomplexMath.abs(zc).doubleValue();
      if (!Double.isFinite(absZ)) {
        return F.NIL;
      }
      if (absZ > MAX_ONES_TWOS_ABS_Z) {
        // beyond this the term-by-term summation would need thousands of guard digits, an
        // asymptotic expansion would be needed instead
        return F.NIL;
      }
      final long targetPrecision =
          engine.isArbitraryMode() ? engine.getNumericPrecision() : ParserConfig.MACHINE_PRECISION;
      Apcomplex sum;
      try {
        sum = ApcomplexHypergeometricMath.hypergeometricOnesTwos(p,
            ApfloatNumbers.precisionOfParts(zc, targetPrecision));
      } catch (ArithmeticException ae) {
        // cannot happen for a converging summand sequence - don't return a truncated sum
        return F.NIL;
      }

      boolean realResult = zc.imag().signum() == 0;
      if (engine.isArbitraryMode()) {
        return realResult ? F.num(sum.real().precision(targetPrecision))
            : F.complexNum(sum.precision(targetPrecision));
      }
      return realResult ? F.num(sum.real().doubleValue())
          : F.complexNum(sum.real().doubleValue(), sum.imag().doubleValue());
    }

    /**
     * The function from its series - in <code>z</code>, or in <code>1/z</code> for
     * <code>p == q+1</code> - summed with the digits which its terms cancel, at machine precision or
     * the precision of the engine; {@link F#NIL} where that gives no result, as next to the unit
     * circle for <code>p == q+1</code>.
     */
    private static @AllowNIL IExpr seriesHypergeometricPFQ(IExpr a, IExpr b, IExpr c, EvalEngine engine) {
      if (!c.isNumber() || !a.isList() || !b.isList() || !((IAST) a).forAll(x -> x.isNumber())
          || !((IAST) b).forAll(x -> x.isNumber())) {
        return F.NIL;
      }
      final boolean arbitrary = engine.isArbitraryMode() || c.isArbitraryPrecisionNumber()
          || ((IAST) a).exists(x -> x.isArbitraryPrecisionNumber())
          || ((IAST) b).exists(x -> x.isArbitraryPrecisionNumber());
      final int digits = WorkingPrecision.digits(arbitrary, engine, a, b, c);
      try {
        IAST aList = (IAST) a;
        IAST bList = (IAST) b;
        Apcomplex[] upper = new Apcomplex[aList.argSize()];
        Apcomplex[] lower = new Apcomplex[bList.argSize()];
        boolean real = c.isReal();
        for (int i = 0; i < upper.length; i++) {
          upper[i] = WorkingPrecision.apcomplex(aList.get(i + 1), digits);
        }
        for (int i = 0; i < lower.length; i++) {
          lower[i] = WorkingPrecision.apcomplex(bList.get(i + 1), digits);
        }
        real &= isClosedUnderConjugation(aList) && isClosedUnderConjugation(bList);
        Apcomplex z = WorkingPrecision.apcomplex(c, digits);
        Apcomplex value = ApcomplexHypergeometricMath.hypergeometricPFQ(upper, lower, z);
        // real off the cut from 1 along the real axis
        real &= upper.length <= lower.length || z.real().compareTo(Apfloat.ONE) < 0
            || value.imag().signum() == 0;
        return WorkingPrecision.toNumber(value, real, arbitrary);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return F.NIL;
      }
    }

    /**
     * Whether the numbers are real or come in conjugate pairs. The coefficients of the series are
     * real for such parameters.
     */
    private static boolean isClosedUnderConjugation(IAST parameters) {
      final java.util.List<IExpr> unpaired = new java.util.ArrayList<>();
      for (IExpr parameter : parameters) {
        if (!parameter.isReal() && !unpaired.remove(parameter.conjugate())) {
          unpaired.add(parameter);
        }
      }
      return unpaired.isEmpty();
    }

    private static @AllowNIL IExpr numericHypergeometricPFQ(IExpr a, IExpr b, IExpr c, EvalEngine engine) {
      try {
        if (c.isNumber() && a.isList() && b.isList() && a.argSize() > 0
            && b.argSize() == a.argSize() && a.forAll(x -> x.isOne())
            && b.forAll(x -> x.isNumEqualInteger(F.C2))) {
          IExpr result = onesTwosPFQ(a.argSize(), (INumber) c, engine);
          if (result.isPresent()) {
            return result;
          }
        }
        IExpr series = seriesHypergeometricPFQ(a, b, c, engine);
        if (series.isPresent()) {
          return series;
        }
        double A[] = a.toDoubleVector();
        double B[] = b.toDoubleVector();
        double cDouble = c.evalfNaN();
        if (A == null || B == null || Double.isNaN(cDouble)) {
          Complex AC[] = a.toComplexVector();
          Complex BC[] = b.toComplexVector();
          if (AC != null && BC != null) {
            return F.complexNum(
                HypergeometricJS.hypergeometricPFQ(AC, BC, c.evalfc(), Config.DOUBLE_TOLERANCE));
          }
        } else {
          return F.num(HypergeometricJS.hypergeometricPFQ(A, B, cDouble));
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(S.HypergeometricPFQ, ve, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.HypergeometricPFQ, rex, engine);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class HypergeometricU extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        IExpr a = ast.arg1();
        IExpr b = ast.arg2();
        IExpr z = ast.arg3();
        if (a.isFraction() && b.isFraction()) {
          IFraction af = (IFraction) a;
          IFraction bf = (IFraction) b;
          if (af.denominator().equals(F.C2) && bf.denominator().equals(F.C2)) {
            IRational nr = af.subtract(F.C1D2);
            IRational mr = bf.subtract(F.C1D2);

            final int ni = nr.toIntDefault();
            final int mi = mr.toIntDefault();
            if (F.isPresent(ni) && F.isPresent(mi)) {
              return functionExpandHalfHalfZ(ni, mi, z);
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * Fixed z and <code>a=ni+1/2, b=mi+1/2</code>.
     * <p>
     * See <a href=
     * "https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/04/07/0005/">HypergeometricFunctions/HypergeometricU/03/01/04/07/0005/</a>
     * 
     * @param ni
     * @param mi
     * @param z
     * @return
     */
    private static IExpr functionExpandHalfHalfZ(final int ni, final int mi, IExpr z) {
      IInteger n = F.ZZ(ni);
      IInteger m = F.ZZ(mi);
      // https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/04/07/0005/
      // (-1)^(m+n)*Gamma(1/2-n)*E^z*LaguerreL(-m+n,-1/2+m,-z)+(z^(1/2-m)*2^(2*n)/(-1)^(1-m)*m!)/(2*n)!*(Sqrt(Pi)/Sqrt(z)*E^z*Erf(Sqrt(z))*Sum((k+n)!/k!*LaguerreL(-k+m,1/2+k-m,z)*LaguerreL(k+n,-1/2-k,-z),{k,0,m})+Sum((k+n)!/k!*LaguerreL(-k+m,1/2+k-m,z)*Sum(LaguerreL(k+n-p,-1/2-k+p,-z)/p*LaguerreL(-1+p,1/2-p,z),{p,1,k+n}),{k,0,m}))
      // CPD-OFF special-value tables and numeric dispatch per function
      IExpr sum1 = F.sum(k -> F.Times(F.Power(F.Factorial(k), F.CN1), F.Factorial(F.Plus(k, n)),
          F.LaguerreL(F.Plus(F.Negate(k), m), F.Plus(F.C1D2, k, F.Negate(m)), z),
          // CPD-ON
          F.LaguerreL(F.Plus(k, n), F.Subtract(F.CN1D2, k), F.Negate(z))), 0, mi);
      IExpr sum2 = F.sum(k -> {
        IExpr nestdSumP = F.sum(
            p -> F.Times(F.Power(p, F.CN1),
                F.LaguerreL(F.Plus(k, n, F.Negate(p)), F.Plus(F.CN1D2, F.Negate(k), p),
                    F.Negate(z)),
                F.LaguerreL(F.Plus(F.CN1, p), F.Subtract(F.C1D2, p), z)),
            1, k.toIntDefault() + ni);
        // CPD-OFF special-value tables and numeric dispatch per function
        return F.Times(F.Power(F.Factorial(k), F.CN1), F.Factorial(F.Plus(k, n)),
            F.LaguerreL(F.Plus(F.Negate(k), m), F.Plus(F.C1D2, k, F.Negate(m)), z), nestdSumP);
            // CPD-ON
      }, 0, mi);
      return F.Plus(
          F.Times(F.Power(-1, F.Plus(m, n)), F.Gamma(F.Subtract(F.C1D2, n)), F.Exp(z),
              F.LaguerreL(F.Plus(F.Negate(m), n), F.Plus(F.CN1D2, m), F.Negate(z))),
          F.Times(F.Power(z, F.Subtract(F.C1D2, m)), F.Power(-1, F.Plus(F.CN1, m)),
              F.Power(F.C2, F.Times(F.C2, n)), F.Factorial(m),
              F.Power(F.Factorial(F.Times(F.C2, n)), F.CN1),
              F.Plus(F.Times(F.CSqrtPi, F.Power(z, F.CN1D2), F.Exp(z), F.Erf(F.Sqrt(z)), sum1),
                  sum2)));
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr z = ast.arg3();
      if (a.equals(F.C1) && !engine.evalTrue(F.PossibleZeroQ(z))) {
        // E^z*z^(1-b)*Gamma(-1+b,z)
        return F.Times(F.Exp(z), F.Power(z, F.Subtract(F.C1, b)),
            F.Gamma(F.Plus(F.CN1, b), z));
      }
      if (a.equals(F.C1D2) && b.equals(F.C1)) {
        // (E^(z/2)*BesselK(0,z/2))/Sqrt(Pi)
        final IExpr half = F.Times(F.C1D2, z);
        return F.Times(F.Exp(half), F.BesselK(F.C0, half), F.C1DSqrtPi);
      }
      if (b.isReal() && Math.abs(b.evalf()) > MAX_HYPERGEOMETRICU_PARAMETER) {
        // The arbitrary precision routine works through the second parameter: 10^5 takes under two
        // seconds, 10^6 does not return, and the 2147483648*Sqrt(2) the fuzzer found never did.
        return F.NIL;
      }
      return hypergeometricU(a, b, z, engine).eval(engine);
    }

    /**
     * <code>HypergeometricU(-n, b, z)</code>, the polynomial
     * <code>(-1)^n*Pochhammer(b,n)*Hypergeometric1F1(-n,b,z)</code> for every <code>b</code>:
     * <code>(-1)^n*Sum(Binomial(n,k)*Pochhammer(b+k,n-k)*(-z)^k, {k,0,n})</code>. Its value at
     * <code>z==0</code> is <code>(-1)^n*Pochhammer(b,n)</code>, where the forms with negative
     * powers of <code>z</code> are undefined.
     *
     * @return {@link F#NIL} if the degree <code>n</code> is too large
     */
    private static @AllowNIL IExpr negativeIntegerA(int n, IExpr b, IExpr z) {
      if (n <= 0 || n > Config.MAX_POLYNOMIAL_DEGREE) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(n + 1);
      sum.append(F.Pochhammer(b, F.ZZ(n)));
      for (int k = 1; k <= n; k++) {
        sum.append(F.Times(F.Binomial(F.ZZ(n), F.ZZ(k)), F.Pochhammer(F.Plus(b, F.ZZ(k)),
            F.ZZ(n - k)), F.Power(F.Negate(z), F.ZZ(k))));
      }
      return F.Expand((n & 1) == 1 ? F.Negate(sum) : sum);
    }

    /** Highest second parameter handed to the arbitrary precision routine. */
    private static final int MAX_HYPERGEOMETRICU_PARAMETER = 200000;

    private static @AllowNIL IExpr hypergeometricU(IExpr a, IExpr b, IExpr z, EvalEngine engine) {
      if (a.isZero()) {
        return F.C1;
      }
      // also -2.0 with a machine number argument; a nonzero inexact z with a numeric b goes to the
      // numeric routine, the alternating sum of the polynomial cancels most of its digits
      if (z.isZero() && a.isInteger() && a.isNegative() && !b.isNegativeResult()) {
        // the constant term (-1)^n*Pochhammer(b,n) of the polynomial for a == -n, without the
        // other terms
        IInteger n = ((IInteger) a).negate();
        IExpr value = F.Times(F.Power(F.CN1, n), F.Pochhammer(b, n));
        return z.isInexactNumber() ? F.N(value) : value;
      }
      if (a.isMathematicalIntegerNegative() && F.isPresent(a.toIntDefault())
          && !(z.isInexactNumber() && !z.isZero() && b.isNumber())) {
        IExpr polynomial = negativeIntegerA(-a.toIntDefault(), b, z);
        if (polynomial.isPresent()) {
          return polynomial;
        }
      }
      if (z.isZero()) {
        // https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/01/
        IExpr bRe = b.re();
        if (b.isOne()) {
          // the logarithmic term -Log(z)/Gamma(a) dominates and diverges in the direction of
          // 1/Gamma(a); a nonpositive integer a is the polynomial above. The exact U(1,1,0) is
          // E^z*Gamma(0,z) at 0.
          if (!a.isNumber() || a.isMathematicalIntegerNegative() || a.isZero()) {
            // a symbolic a may be a nonpositive integer, with a finite value
            return F.NIL;
          }
          if (!(a.isOne() && z.isExactNumber())) {
            IExpr direction = engine.evaluate(F.Sign(F.Gamma(a)));
            if (direction.isOne()) {
              return F.CInfinity;
            }
            if (direction.isMinusOne()) {
              return F.CNInfinity;
            }
          }
          return F.CComplexInfinity;
        }
        if (bRe.greaterThan(F.C1).isTrue()) {
          return F.CComplexInfinity;
        }
        if (bRe.lessThan(F.C1).isTrue()) {
          // Gamma(1-b) / Gamma(a-b+1)
          return F.Divide(F.Gamma(F.Subtract(F.C1, b)), F.Gamma(F.Plus(a, F.Negate(b), F.C1)));
        }
      }
      if (a.equals(b)) {
        if (z.isInexactNumber() && a.isNumber() && !engine.isArbitraryMode()) {
          // E^z overflows and Gamma(1-a,z) underflows for a large machine number z
          IExpr res = a.hypergeometricU(b, z);
          if (res.isNumber()) {
            return res;
          }
        }
        // b==a ==> E^z*Gamma(1-a,z)
        return F.Times(F.Exp(z), F.Gamma(F.Subtract(F.C1, a), z));
      }
      try {
        {
          IExpr difference = engine.evaluate(F.Subtract(b, a));
          if (difference.isInteger()) {
            if (difference.isOne()) {
              // b==a+1 ==> z^(-a)
              return F.Power(z, a.negate());
            }
            int nInt = difference.toIntDefault();
            if (nInt > 0) {
              int nMinus1 = nInt - 1;
              // Sum((Binomial(-1+n, -1-k+n)*Pochhammer(a, k))/z^k, {k, 0, n-1}) / z^a
              return F.Times(F.Power(z, a.negate()), //
                  F.intSum( //
                      k -> F.Times(F.Binomial(nMinus1, nMinus1 - k), F.Pochhammer(a, F.ZZ(k)),
                          F.Power(z, -k)), //
                      0, nMinus1));
            }
          }
        }
        if (engine.isArbitraryMode() || engine.isDoubleMode()) {
          try {
            IExpr res = a.hypergeometricU(b, z);
            if (res.isNumber()) {
              return res;
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(S.HypergeometricU, ve, engine);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            Errors.printMessage(S.HypergeometricU, rex, engine);
          }

          // double aDouble = Double.NaN;
          // double bDouble = Double.NaN;
          // double zDouble = Double.NaN;
          // try {
          // aDouble = a.evalf();
          // bDouble = b.evalf();
          // zDouble = z.evalf();
          // return F.complexNum(HypergeometricJS.hypergeometricU(new Complex(aDouble),
          // new Complex(bDouble), new Complex(zDouble)));
          // } catch (ValidateException ve) {
          // Errors.printMessage(ast.topHead(), ve, engine);
          // }
          // Complex ac = a.evalfc();
          // Complex bc = b.evalfc();
          // Complex zc = z.evalfc();
          // return F.complexNum(HypergeometricJS.hypergeometricU(ac, bc, zc));
        }
        if (a.isInteger()) {
          if (!b.isNumber() || !z.isNumber()) {
            IInteger ni = (IInteger) a;
            int n = ni.toIntDefault();
            if (F.isPresent(n)) {
              if (n > 0) {
                return hypergeometzricUPositiveAFixedBZ(ni, b, z, n, engine);
              } else {
                // n is negative here
                return hypergeometzricUNegativeAFixedBZ(ni, b, z, engine);
              }
            }
          }
        }
      } catch (ThrowException te) {
        // LOGGER.debug("HypergeometricU.evaluate() failed", te);
        return te.getValue();
      } catch (ValidateException ve) {
        return Errors.printMessage(S.HypergeometricU, ve, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.HypergeometricU, rex, engine);
      }
      return F.NIL;
    }

    /**
     * <code>HypergeometricU(n, b, z)</code> for positive integer n.
     * <p>
     * See: <a href=
     * "https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/03/0011/">functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/03/0011/</a>
     * 
     * @param ni
     * @param b
     * @param z
     * @param n
     * @param engine
     * @return
     */
    private static IExpr hypergeometzricUPositiveAFixedBZ(IInteger ni, IExpr b, IExpr z, int n,
        EvalEngine engine) {
      if (b.isInteger() && engine.evaluate(F.Pochhammer(F.Subtract(F.C2, b), F.ZZ(n - 1)))
          .isZero()) {
        // an integer 2 <= b <= n, where the formula below divides by 0: the Kummer transformation
        // U(a,b,z) == z^(1-b)*U(a-b+1,2-b,z) gives a second parameter 2-b <= 0, for which it holds
        return F.Times(F.Power(z, F.Subtract(F.C1, b)),
            F.HypergeometricU(F.Plus(ni, F.Negate(b), F.C1), F.Subtract(F.C2, b), z));
      }
      // (Gamma(-1+b,z)*z^(1-b)*E^z*LaguerreL(-1+n,1-b,-z)-Sum(LaguerreL(-1-k+n,-b+k+1,-z)/k*LaguerreL(-
      // 1+k,-1+b-k,z),{k,1,-1+n}))/Pochhammer(2-b,-1+n)
      IExpr sum = engine.evaluate(F.sum(
          k -> F.Times(F.Power(k, F.CN1),
              F.LaguerreL(F.Plus(F.CN1, F.Negate(k), ni), F.Plus(F.Negate(b), k, F.C1),
                  F.Negate(z)),
              F.LaguerreL(F.Plus(F.CN1, k), F.Plus(F.CN1, b, F.Negate(k)), z)),
          1, n - 1));
      return F
          .Times(F.Power(F.Pochhammer(F.Subtract(F.C2, b), F.Plus(F.CN1, ni)), F.CN1),
              F.Subtract(F.Times(F.Gamma(F.Plus(F.CN1, b), z), F.Power(z, F.Subtract(F.C1, b)),
                  F.Exp(z), F.LaguerreL(F.Plus(F.CN1, ni), F.Subtract(F.C1, b), F.Negate(z))),
                  sum));
    }

    /**
     * <code>HypergeometricU(n, b, z)</code> for negative integer n.
     * <p>
     * See: <a href=
     * "https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/03/0006/">functions.wolfram.com/HypergeometricFunctions/HypergeometricU/03/01/03/0006/</a>
     * 
     * @param nNeg negative integer
     * @param b
     * @param z
     * @param engine
     * @return
     */
    private static IExpr hypergeometzricUNegativeAFixedBZ(IInteger nNeg, IExpr b, IExpr z,
        EvalEngine engine) {
      IInteger n = nNeg.negate();
      // (-1)^n*n!*LaguerreL(n,-1+b,z)
      return F.evalExpandAll(
          F.Times(F.Power(-1, n), F.Factorial(n), F.LaguerreL(n, F.Plus(F.CN1, b), z)));
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class LogIntegral extends AbstractFunctionEvaluator { // implements INumeric,
    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 1) && ast.arg1().isNonNegativeResult();
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      return basicRewrite(z);
    }

    private static @AllowNIL IExpr basicRewrite(IExpr arg1) {
      if (F.isExactZero(arg1)) {
        return F.C0;
      }
      if (arg1.isOne()) {
        return F.CNInfinity;
      }
      if (arg1.isDirectedInfinity()) {
        if (arg1.isInfinity()) {
          return F.CInfinity;
        }
        if (arg1.isComplexInfinity()) {
          return F.CComplexInfinity;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.logIntegral();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class SinIntegral extends AbstractFunctionEvaluator { // implements INumeric,
                                                                       // DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 1 && ast.arg1().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr temp = basicRewrite(z);
      if (temp.isPresent()) {
        return temp;
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return Negate(F.SinIntegral(negExpr));
      }
      if (z.isTimes() && z.first().isComplex() && z.first().re().isZero()) {
        // I * SinhIntegral(-I*arg1)
        return F.Times(S.I, F.SinhIntegral(F.Times(F.CNI, z)));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(z);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.SinhIntegral(imPart));
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr z) {
      if (F.isExactZero(z)) {
        return F.C0;
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.CPiHalf;
        }
        if (z.isNegativeInfinity()) {
          return F.CNPiHalf;
        }
        if (z.isDirectedInfinity(F.CI)) {
          return z;
        // CPD-OFF special-value tables and numeric dispatch per function
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.sinIntegral();
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class SinhIntegral extends AbstractFunctionEvaluator {

    @Override
    public boolean evalIsReal(IAST ast) {
      return ast.argSize() == 1 && ast.arg1().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr temp = basicRewrite(z);
      if (temp.isPresent()) {
        return temp;
      }
      // if (engine.isDoubleMode()) {
      // try {
      // double zDouble = Double.NaN;
      // try {
      // zDouble = z.evalf();
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(zDouble)) {
      // Complex zc = z.evalfc();
      // return F.complexNum(GammaJS.sinhIntegral(zc));
      //
      // } else {
      // if (F.isZero(zDouble)) {
      // return F.C0;
      // }
      // return F.complexNum(GammaJS.sinhIntegral(new Complex(zDouble)));
      // }
      //
      // } catch (ThrowException te) {
      // LOGGER.debug("SinhIntegral.evaluate() failed", te);
      // return te.getValue();
      // } catch (ValidateException ve) {
      // return Errors.printMessage(ast.topHead(), ve, engine);
      // } catch (RuntimeException rex) {
      // LOGGER.log(engine.getLogLevel(), ast.topHead(), rex);
      // return F.NIL;
      // }
      // }
      if (z.isTimes() && z.first().isComplex() && z.first().re().isZero()) {
        // I * SinIntegral(-I*arg1)
        return F.Times(S.I, F.SinIntegral(F.Times(F.CNI, z)));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return Negate(F.SinhIntegral(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(z);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.SinIntegral(imPart));
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr basicRewrite(IExpr z) {
      if (F.isExactZero(z)) {
        return F.C0;
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.CInfinity;
        }
        if (z.isNegativeInfinity()) {
          return F.CNInfinity;
        }
        if (z.isDirectedInfinity(F.CI)) {
          // CPD-OFF special-value tables and numeric dispatch per function
          return F.Times(F.CI, F.CPiHalf);
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        IExpr temp = basicRewrite(z).eval(engine);
        if (temp.isPresent()) {
          return temp;
        }
        return z.sinhIntegral();
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class WhittakerM extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        IInexactNumber k = (IInexactNumber) ast.arg1();
        IInexactNumber m = (IInexactNumber) ast.arg2();
        IInexactNumber z = (IInexactNumber) ast.arg3();
        if (isPole(k, m, engine)) {
          return F.CComplexInfinity;
        }
        if (z.isZero()) {
          // as for the exact 0: z^(1/2+m) decides
          IExpr re = m.re();
          if (re.isReal() && ((IReal) re).isGT(F.CN1D2)) {
            return F.CD0;
          }
          if (re.isReal() && ((IReal) re).isLT(F.CN1D2)) {
            return F.CComplexInfinity;
          }
          return F.NIL;
        }
        // (z^(1/2+m)*Hypergeometric1F1(1/2-k+m,1+2*m,z))/E^(z/2)
        IExpr hypergeometric1f1 = engine.evaluateNIL(
            F.Hypergeometric1F1(F.Plus(F.C1D2, F.Negate(k), m), F.Plus(F.C1, F.Times(F.C2, m)), z));
        if (hypergeometric1f1.isNumber()) {
          IInexactNumber exp = z.times(F.CN1D2).exp();
          return F.Times(exp, F.Power(z, F.Plus(F.C1D2, m)), hypergeometric1f1).eval(engine);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr k = ast.arg1();
      IExpr m = ast.arg2();
      if (ast.arg3().isExactNumber() && ast.arg3().isZero()) {
        // z^(1/2+m) decides
        final IExpr re = F.Re(m);
        if (engine.evalTrue(F.Greater(re, F.CN1D2))) {
          return F.C0;
        }
        if (engine.evalTrue(F.Less(re, F.CN1D2))) {
          return F.CComplexInfinity;
        }
      }
      if (isPole(k, m, engine)) {
        return F.CComplexInfinity;
      }

      //
      // if (engine.isNumericMode()) {
      // if (k.isNumber() && m.isNumber() && z.isNumber()) {
      // // (z^(1/2+m)*Hypergeometric1F1(1/2-k+m,1+2*m,z))/E^(z/2)
      // return F.Times(F.Power(F.Exp(F.Times(F.C1D2, z)), F.CN1), F.Power(z, F.Plus(F.C1D2, m)),
      // F.Hypergeometric1F1(F.Plus(F.C1D2, F.Negate(k), m), F.Plus(F.C1, F.Times(F.C2, m)),
      // z));
      // }
      // }
      return F.NIL;
    }

    /**
     * <code>WhittakerM(k, m, z) = E^(-z/2)*z^(m+1/2)*Hypergeometric1F1(1/2+m-k, 1+2*m, z)</code>
     * is undefined where <code>1+2*m</code> is a non-positive integer, unless the series ends
     * before its pole: <code>1/2+m-k</code> a non-positive integer <code>&gt;= 1+2*m</code>
     * (https://functions.wolfram.com/HypergeometricFunctions/WhittakerM/03/01/02/0001/ for
     * <code>m == -1/2</code>).
     */
    private static boolean isPole(IExpr k, IExpr m, EvalEngine engine) {
      if (!m.isNumber()) {
        return false;
      }
      IExpr b = engine.evaluate(F.Plus(F.C1, F.Times(F.C2, m)));
      if (b.isZero()) {
        // m == -1/2
        return true;
      }
      if (!b.isMathematicalIntegerNegative()) {
        return false;
      }
      IExpr a = engine.evaluate(F.Plus(F.C1D2, m, F.Negate(k)));
      boolean ends = a.isMathematicalIntegerNegative() && a.isReal() && b.isReal()
          && !((IReal) a).isLT((IReal) b);
      return !ends;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static class WhittakerW extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        IInexactNumber k = (IInexactNumber) ast.arg1();
        IInexactNumber m = (IInexactNumber) ast.arg2();
        IInexactNumber z = (IInexactNumber) ast.arg3();
        if (!z.isZero()) {
          // (z^(1/2+m)*HypergeometricU(1/2-k+m,1+2*m,z))/E^(z/2)
          IExpr hypergeometricU = engine.evaluateNIL(
              F.HypergeometricU(F.Plus(F.C1D2, F.Negate(k), m), F.Plus(F.C1, F.Times(F.C2, m)), z));
          if (hypergeometricU.isPresent()) {
            IInexactNumber exp = z.times(F.CN1D2).exp();
            return F.Times(exp, F.Power(z, F.Plus(F.C1D2, m)), hypergeometricU).eval(engine);
          }

        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.arg3().isZero()) {
        if (ast.arg3().isExactNumber()
            && engine.evalTrue(F.Less(F.CN1D2, F.Re(ast.arg2()), F.C1D2))) {
          return F.C0;
        }
        return atZero(ast.arg1(), ast.arg2(), engine);
      }
      // IExpr k = ast.arg1();
      // IExpr m = ast.arg2();
      // IExpr z = ast.arg3();
      // if (engine.isNumericMode()) {
      // if (k.isNumber() && m.isNumber() && z.isNumber() && !z.isZero()) {
      // // (z^(1/2+m)*HypergeometricU(1/2-k+m,1+2*m,z))/E^(z/2)
      // return F.Times(F.Power(F.Exp(F.Times(F.C1D2, z)), F.CN1), F.Power(z, F.Plus(F.C1D2, m)),
      // F.HypergeometricU(F.Plus(F.C1D2, F.Negate(k), m), F.Plus(F.C1, F.Times(F.C2, m)), z));
      // }
      // }
      return F.NIL;
    }

    /**
     * <code>WhittakerW(k, m, 0)</code> for a real <code>m</code> with <code>|m| &gt;= 1/2</code>
     * (the value is <code>0</code> for <code>|Re(m)| &lt; 1/2</code>). Near <code>0</code>,
     * <code>WhittakerW(k, m, z) ~ Gamma(2*m)/Gamma(1/2+m-k)*z^(1/2-m)</code> for
     * <code>m &gt; 0</code>, and the function is even in <code>m</code>: <code>1/Gamma(1-k)</code>
     * for <code>|m| == 1/2</code>, <code>0</code> if <code>1/2+|m|-k</code> is a non-positive
     * integer (a polynomial times <code>z^(1/2+|m|)</code>), else <code>ComplexInfinity</code> for a
     * numeric <code>k</code>.
     */
    private static @AllowNIL IExpr atZero(IExpr k, IExpr m, EvalEngine engine) {
      if (!m.isReal()) {
        return F.NIL;
      }
      IReal absM = ((IReal) m).abs();
      if (absM.isLT(F.C1D2)) {
        return F.NIL;
      }
      if (absM.isNumEqualRational(F.C1D2)) {
        return F.Power(F.Gamma(F.Subtract(F.C1, k)), F.CN1);
      }
      if (!k.isNumber()) {
        return F.NIL;
      }
      IExpr a = engine.evaluate(F.Plus(F.C1D2, absM, F.Negate(k)));
      if (a.isZero() || a.isMathematicalIntegerNegative()) {
        return F.C0;
      }
      return F.CComplexInfinity;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }

  /**
   * A square root <code>s</code> of <code>z</code>, <code>s^2 == z</code>, with the squares in
   * <code>z</code> taken out: <code>x</code> for <code>x^2</code>, <code>x/2</code> for
   * <code>x^2/4</code>. The closed forms of <code>0F1</code> are even functions of the square root
   * of their argument, so every square root serves them.
   */
  private static IExpr squareRoot(IExpr z) {
    return squaresTakenOut(z).orElseGet(() -> F.Sqrt(z));
  }

  /** {@link #squareRoot(IExpr)}, or {@link F#NIL} if there is no square in <code>z</code>. */
  private static @AllowNIL IExpr squaresTakenOut(IExpr z) {
    if (z.isEvenIntegerPower()) {
      return F.Power(z.base(), ((IInteger) z.exponent()).shiftRight(1));
    }
    if (z.isTimes()) {
      IASTAppendable roots = F.TimesAlloc(z.argSize() + 1);
      IASTAppendable rest = F.TimesAlloc(z.argSize());
      boolean square = false;
      for (int i = 1; i < z.size(); i++) {
        IExpr factor = z.get(i);
        if (factor.isEvenIntegerPower()) {
          roots.append(F.Power(factor.base(), ((IInteger) factor.exponent()).shiftRight(1)));
          square = true;
        } else if (factor.isRational() && factor.isPositive()) {
          roots.append(F.Sqrt(factor));
        } else {
          rest.append(factor);
        }
      }
      if (square) {
        if (rest.argSize() > 0) {
          roots.append(F.Sqrt(rest.oneIdentity1()));
        }
        return roots.oneIdentity1();
      }
    }
    return F.NIL;
  }

  /**
   * Whether the lower parameter <code>lower</code> is a non-positive integer at which the series of
   * numeric parameters and argument has a pole. A series which ends by an upper parameter is not
   * decided here.
   */
  private static boolean isSeriesPole(IExpr lower, IAST upper, IExpr z) {
    if (!lower.isReal() || !lower.isNumIntValue() || ((IReal) lower).isPositive() || !z.isNumber()
        || z.isZero()) {
      return false;
    }
    return upper.forAll(
        u -> u.isNumber() && !(u.isReal() && u.isNumIntValue() && !((IReal) u).isPositive()));
  }

  public static @AllowNIL IExpr hyperGeometric0F1Symbolic(IExpr b, IExpr z, EvalEngine engine) {
    if (b.isInexactNumber() && isSeriesPole(b, F.CEmptyList, z)) {
      return F.CComplexInfinity;
    }
    if (z.isZero()) {
      return F.C1;
    }
    if (z.isInfinity()) {
      return F.CComplexInfinity;
    }
    if (b.isRationalValue(F.C1D2)) {
      if (z.isNegativeSigned()) {
        // Hypergeometric0F1(1/2,z_) := Cos(2*Sqrt(-z))
        IExpr zNegate = z.negate();
        return F.Cos(F.Times(F.C2, squareRoot(zNegate)));
      }
      // Hypergeometric0F1(1/2,z_) := Cosh(2*Sqrt(z))
      return F.Cosh(F.Times(F.C2, squareRoot(z)));
    }
    if (b.isRationalValue(F.C3D2)) {
      if (z.isNegativeSigned()) {
        // Hypergeometric0F1(3/2,z_) := Sin(2*Sqrt(-z))/(2*Sqrt(-z))
        IExpr v1 = engine.evaluate(F.Times(F.C2, squareRoot(z.negate())));
        return F.Times(F.Power(v1, F.CN1), F.Sin(v1));
      }
      // Hypergeometric0F1(3/2,z_):= Sinh(2*Sqrt(z))/(2*Sqrt(z))
      IExpr v1 = engine.evaluate(F.Times(F.C2, squareRoot(z)));
      return F.Times(F.Power(v1, F.CN1), F.Sinh(v1));
    }
    return F.NIL;
  }

  public static void initialize() {
    Initializer.init();
  }

  private HypergeometricFunctions() {}
}
