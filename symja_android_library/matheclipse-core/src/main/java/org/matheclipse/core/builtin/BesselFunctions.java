package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.external.apfloat.ApcomplexBesselMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apcomplex;
import static org.matheclipse.core.expression.F.BesselY;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.CI;
import static org.matheclipse.core.expression.F.CN1D2;
import static org.matheclipse.core.expression.F.CPiHalf;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Sqrt;
import static org.matheclipse.core.expression.F.Times;
import java.math.RoundingMode;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.OverflowException;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.numerics.functions.BesselJY;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApcomplexAsymptoticMath;
import org.matheclipse.external.apfloat.ApfloatAiryMath;
import org.matheclipse.external.apfloat.ApcomplexWeberMath;
import org.matheclipse.core.numerics.functions.BesselJS;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import com.google.common.math.IntMath;
import com.google.common.math.DoubleMath;

public class BesselFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AngerJ.setEvaluator(new AngerJ());
      S.AiryAi.setEvaluator(new AiryAi());
      S.AiryAiPrime.setEvaluator(new AiryAiPrime());
      S.AiryBi.setEvaluator(new AiryBi());
      S.AiryBiPrime.setEvaluator(new AiryBiPrime());
      S.BesselI.setEvaluator(new BesselI());
      S.BesselJ.setEvaluator(new BesselJ());
      S.BesselJZero.setEvaluator(new BesselJZero());
      S.BesselK.setEvaluator(new BesselK());
      S.BesselY.setEvaluator(new BesselY());
      S.BesselYZero.setEvaluator(new BesselYZero());
      S.HankelH1.setEvaluator(new HankelH1());
      S.HankelH2.setEvaluator(new HankelH2());
      S.KelvinBei.setEvaluator(new Kelvin(Kelvin.BEI));
      S.KelvinBer.setEvaluator(new Kelvin(Kelvin.BER));
      S.KelvinKei.setEvaluator(new Kelvin(Kelvin.KEI));
      S.KelvinKer.setEvaluator(new Kelvin(Kelvin.KER));
      S.AiryAiZero.setEvaluator(new AiryZero(false));
      S.AiryBiZero.setEvaluator(new AiryZero(true));
      S.SphericalBesselJ.setEvaluator(new SphericalBesselJ());
      S.SphericalBesselY.setEvaluator(new SphericalBesselY());
      S.SphericalHankelH1.setEvaluator(new SphericalHankelH1());
      S.SphericalHankelH2.setEvaluator(new SphericalHankelH2());
      S.WeberE.setEvaluator(new WeberE());
    }
  }

  private static final class AngerJ extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 2) {
        IExpr a = ast.arg1();
        IExpr b = ast.arg2();
        if (ast.isAST3()) {
          IExpr c = ast.arg3();
          return functionExpand3(a, b, c);
        }
        if (ast.isAST2()) {
          return functionExpand2(a, b);
        }
      }
      return F.NIL;
    }

    private static IExpr functionExpand2(IExpr a, IExpr b) {
      // (2*Cos(1/2*a*Pi)*HypergeometricPFQ({1},{1-a/2,1+a/2},(-1)*1/4*b^2)*Sin(1/2*a*Pi))/(a*Pi)+(-2*b*Cos(1/2*a*Pi)*HypergeometricPFQ({1},{3/2-a/2,3/2+a/2},(-1)*1/4*b^2)*Sin(1/2*a*Pi))/((-1+a)*(1+a)*Pi)
      IExpr v6 = F.list(F.C1);
      IExpr v5 = F.Times(F.C1D2, a);
      IExpr v4 = F.Times(F.CN1D2, a);
      IExpr v3 = F.Sin(F.Times(F.Pi, v5));
      IExpr v2 = F.Cos(F.Times(F.Pi, v5));
      IExpr v1 = F.Times(F.CN1, F.C1D4, F.Sqr(b));
      return F.Plus(
          F.Times(F.C2, F.Power(a, F.CN1), F.Power(F.Pi, F.CN1), v2, v3,
              F.HypergeometricPFQ(v6, F.list(F.Plus(F.C1, v4), F.Plus(F.C1, v5)), v1)),
          F.Times(F.CN2, F.Power(F.Plus(F.CN1, a), F.CN1), F.Power(F.Plus(F.C1, a), F.CN1), b,
              F.Power(F.Pi, F.CN1), v2, v3, F.HypergeometricPFQ(v6,
                  F.list(F.Plus(F.QQ(3L, 2L), v4), F.Plus(F.QQ(3L, 2L), v5)), v1)));
    }

    private static IExpr functionExpand3(IExpr a, IExpr b, IExpr c) {
      // (Cos(1/2*a*Pi)*Gamma(1+b)*HypergeometricPFQ({1/2+b/2,1+b/2},{1/2,1-a/2+b/2,1+a/2+b/2},(-1)*1/4*c^2))/(Gamma(1-a/2+b/2)*Gamma(1+a/2+b/2))+(c*Gamma(2+b)*HypergeometricPFQ({1+b/2,3/2+b/2},{3/2,3/2-a/2+b/2,3/2+a/2+b/2},(-1)*1/4*c^2)*Sin(1/2*a*Pi))/(2*Gamma(3/2-a/2+b/2)*Gamma(3/2+a/2+b/2))
      IExpr v8 = F.Sqr(c);
      IExpr v7 = F.Times(F.C1D2, b);
      IExpr v6 = F.Times(F.C1D2, a, F.Pi);
      IExpr v5 = F.Plus(F.C1, v7);
      IExpr v4 = F.Plus(F.C1, F.Times(F.CN1D2, a));
      IExpr v3 = F.Plus(F.C1, F.Times(F.C1D2, a), v7);
      IExpr v2 = F.Plus(F.QQ(3L, 2L), F.Times(F.C1D2, a), v7);
      IExpr v1 = F.Plus(F.QQ(3L, 2L), F.Times(F.CN1D2, a), v7);
      return F.Plus(
          F.Times(F.Cos(v6), F.Gamma(F.Plus(F.C1, b)), F.Power(F.Gamma(v3), F.CN1),
              F.Power(F.Gamma(F.Plus(v4, v7)), F.CN1),
              F.HypergeometricPFQ(F.list(v5, F.Plus(F.C1D2, v7)),
                  F.list(F.C1D2, v3, F.Plus(v4, v7)), F.Times(F.CN1D4, v8))),
          F.Times(F.C1D2, c, F.Gamma(F.Plus(F.C2, b)), F.Power(F.Gamma(v1), F.CN1),
              F.Power(F.Gamma(v2), F.CN1), F.HypergeometricPFQ(F.list(v5, F.Plus(F.QQ(3L, 2L), v7)),
                  F.list(F.QQ(3L, 2L), v1, v2), F.Times(F.CN1D4, v8)),
              F.Sin(v6)));
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        IExpr largeOrder = angerJLargeOrder(n, z);
        if (largeOrder.isPresent()) {
          return largeOrder;
        }
        IExpr largeArgument = angerWeberLargeArgument(n, z, false);
        if (largeArgument.isPresent()) {
          return largeArgument;
        }
        if (z.isReal() && Math.abs(z.evalf()) > MAX_ANGERJ_ARGUMENT) {
          // The cost is driven by the second argument, not the order: AngerJ(0.0, -1000) takes
          // under a second, AngerJ(0.0, -5000) does not return, and AngerJ(0.0, -2147483648) -
          // the one the fuzzer found - never did.
          return F.NIL;
        }
        return n.angerJ(z);
      }
      return F.NIL;
    }

    /** Largest second argument handed to the arbitrary precision routine. */
    private static final int MAX_ANGERJ_ARGUMENT = 1000;

    /** Smallest size of an argument for which the large argument expansion is asked. */
    private static final double MIN_ASYMPTOTIC_ARGUMENT = 30.0;

    /**
     * <code>AngerJ(nu, z)</code> or <code>WeberE(nu, z)</code> from the expansion for a large
     * argument, or {@link F#NIL} where it doesn't reach the precision. The expansion is for the
     * right half plane; the left one is its reflection <code>AngerJ(nu,-z) == AngerJ(-nu,z)</code>
     * and <code>WeberE(nu,-z) == -WeberE(-nu,z)</code>.
     */
    static @AllowNIL IExpr angerWeberLargeArgument(IInexactNumber n, IInexactNumber z, boolean weber) {
      double size = z.isReal() ? Math.abs(z.evalf()) : z.evalfc().norm();
      if (!(size >= MIN_ASYMPTOTIC_ARGUMENT) || Double.isInfinite(size)) {
        return F.NIL;
      }
      return WorkingPrecision.evaluate(n, z, true, (nu, argument, precision) -> {
        int side = argument.real().signum();
        if (side == 0) {
          throw new ArithmeticException("on the imaginary axis");
        }
        if (side > 0) {
          return weber ? ApcomplexAsymptoticMath.weberELargeArgument(nu, argument)
              : ApcomplexAsymptoticMath.angerJLargeArgument(nu, argument);
        }
        return weber
            ? ApcomplexAsymptoticMath.weberELargeArgument(nu.negate(), argument.negate()).negate()
            : ApcomplexAsymptoticMath.angerJLargeArgument(nu.negate(), argument.negate());
      });
    }

    /**
     * Smallest order answered by the endpoint expansion. The arbitrary precision routine is still
     * quick here - 11 ms at 1000, against 156 ms at 100000 and 1.4 s at 1000000 - so the two
     * overlap rather than meet, and {@link ApcomplexAsymptoticMath#angerJ} is asked only where its series is far
     * into its asymptotic regime.
     */
    private static final double MIN_ASYMPTOTIC_ANGERJ_ORDER = 1000.0;

    /**
     * <code>AngerJ(nu, z)</code> for an order far above the argument, where the cost of the
     * arbitrary precision routine grows with the order and this does not, or {@link F#NIL} to leave
     * it to that routine.
     */
    private static @AllowNIL IExpr angerJLargeOrder(IInexactNumber n, IInexactNumber z) {
      if (!n.isReal()) {
        return F.NIL;
      }
      double order = n.evalf();
      if (!Double.isFinite(order) || Math.abs(order) < MIN_ASYMPTOTIC_ANGERJ_ORDER) {
        return F.NIL;
      }
      if (n instanceof ApfloatNum ? ((ApfloatNum) n).apfloatValue().isInteger()
          : order == Math.rint(order)) {
        // at an integer order the function is the Bessel function, which the expansion in 1/nu
        // doesn't see: all of its terms vanish there
        IExpr besselJ = EvalEngine.get().evaluate(F.BesselJ(n, z));
        return besselJ.isNumber() ? besselJ : F.NIL;
      }
      return WorkingPrecision.evaluate(n, z, true, (nu, argument,
          precision) -> ApcomplexAsymptoticMath.angerJ(orderWithGuardDigits((IReal) n, precision),
              argument));
    }

    /**
     * The order with the digits which its reduction modulo 2 takes away: 1000.3 mod 2 is 0.3 with
     * three digits fewer than it started with, and <code>E^(I*Pi*nu)</code> needs the working
     * precision after that. A double is an exact binary value and can supply them; an order that
     * arrived as an Apfloat cannot say more than it was given.
     */
    private static Apfloat orderWithGuardDigits(IReal nu, int precision) {
      if (nu instanceof ApfloatNum) {
        return ((ApfloatNum) nu).apfloatValue();
      }
      double order = nu.doubleValue();
      long magnitude = (long) Math.max(0.0, Math.log10(Math.abs(order))) + 1;
      return new Apfloat(new java.math.BigDecimal(order), precision + magnitude + 5);
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr n = ast.arg1();

      if (ast.isAST2()) {
        // https://dlmf.nist.gov/11.10#vii
        final IExpr z = ast.arg2();
        return angerJ2(n, z, engine.isNumericMode()).eval(engine);
      }
      IExpr m = ast.arg2();
      IExpr z = ast.arg3();
      return angerJ3(n, m, z, engine.isNumericMode()).eval(engine);
    }

    private static @AllowNIL IExpr angerJ3(final IExpr n, IExpr m, IExpr z, boolean numericMode) {
      if (numericMode) {
        if (n.isNumber() && m.isNumber() && z.isNumber()) {
          return functionExpand3(n, m, z);
        }
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr angerJ2(final IExpr n, final IExpr z, boolean numericMode) {
      if (z.isZero()) {
        // Sinc(n*Pi)
        return F.Sinc(F.Times(n, F.Pi));
      }
      int ni = n.toIntDefault();
      if (F.isPresent(ni)) {
        if (ni >= 0) {
          return F.BesselJ(n, z);
        } else {
          if ((ni & 0x1) == 0x1) {
            return F.Negate(F.BesselJ(F.ZZ(-ni), z));
          }
          return F.BesselJ(F.ZZ(-ni), z);
        }
      }

      if (numericMode) {
        if (n.isNumber() && z.isNumber()) {
          return functionExpand2(n, z);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }

  }

  /**
   * Report <code>General::munfl</code> for a subnormal or zero machine value of
   * <code>AiryAi</code> or <code>AiryAiPrime</code> at a positive argument, where both decay like
   * <code>Exp(-2/3*x^(3/2))</code> and are never zero.
   */
  private static IExpr checkAiryUnderflow(IAST ast, IExpr result, EvalEngine engine) {
    if (result instanceof Num && ast.arg1() instanceof Num) {
      double x = ((Num) ast.arg1()).doubleValue();
      if (x > 0.0 && Double.isFinite(x)) {
        engine.machineUnderflow().check(((Num) result).doubleValue(), ast);
      }
    }
    return result;
  }

  private static final class AiryAi extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (F.isExactZero(z)) {
        // 1/(3^(2/3)*Gamma(2/3))
        return F.Divide(F.Power(F.C3, F.CN2D3), F.Gamma(F.C2D3));
      }
      // if (engine.isDoubleMode() && z.isNumber()) {
      // if (!z.isComplexNumeric()) {
      // try {
      // Complex airyAi = BesselJS.airyAi(z.evalf());
      // if (F.isZero(airyAi.getImaginary())) {
      // return F.num(airyAi.getReal());
      // }
      // return F.complexNum(airyAi);
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryAi, rex, engine);
      // }
      // }
      //
      // try {
      // return F.complexNum(BesselJS.airyAi(z.evalfc()));
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryAi, rex, engine);
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        return checkAiryUnderflow(ast, ast.arg1().airyAi(), engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class AiryAiPrime extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isZero()) {
        // -(1/(3^(1/3)*Gamma(1/3)))
        return F.Times(F.CN1, F.Power(F.C3, F.CN1D3), F.Power(F.Gamma(F.C1D3), F.CN1));
      }
      // if (engine.isDoubleMode() && z.isNumber()) {
      // if (!z.isComplexNumeric()) {
      // try {
      // Complex airyAiPrime = BesselJS.airyAiPrime(z.evalf());
      // if (F.isZero(airyAiPrime.getImaginary())) {
      // return F.num(airyAiPrime.getReal());
      // }
      // return F.complexNum(airyAiPrime);
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryAiPrime, rex, engine);
      // }
      // }
      //
      // try {
      // return F.complexNum(BesselJS.airyAiPrime(z.evalfc()));
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryAiPrime, rex, engine);
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        return checkAiryUnderflow(ast, ast.arg1().airyAiPrime(), engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class AiryBi extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isZero()) {
        // 1/(3^(1/6)*Gamma(2/3))
        return F.Divide(F.Power(F.C3, F.CN1D6), F.Gamma(F.C2D3));
      }
      // if (engine.isDoubleMode() && z.isNumber()) {
      //
      // if (!z.isComplexNumeric()) {
      // try {
      // Complex airyBi = BesselJS.airyBi(z.evalf());
      // if (F.isZero(airyBi.getImaginary())) {
      // return F.num(airyBi.getReal());
      // }
      // return F.complexNum(airyBi);
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryBi, rex, engine);
      // }
      // }
      //
      // try {
      // return F.complexNum(BesselJS.airyBi(z.evalfc()));
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryBi, rex, engine);
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        return ast.arg1().airyBi();
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }

  }

  private static final class AiryBiPrime extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isZero()) {
        // 3^(1/6)/Gamma(1/3)
        return F.Divide(F.Power(F.C3, F.C1D6), F.Gamma(F.C1D3));
      }
      // if (engine.isDoubleMode() && z.isNumber()) {
      // if (!z.isComplexNumeric()) {
      // try {
      // Complex airyBiPrime = BesselJS.airyBiPrime(z.evalf());
      // if (F.isZero(airyBiPrime.getImaginary())) {
      // return F.num(airyBiPrime.getReal());
      // }
      // return F.complexNum(airyBiPrime);
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryBiPrime, rex, engine);
      // }
      // }
      //
      // try {
      // return F.complexNum(BesselJS.airyBiPrime(z.evalfc()));
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.AiryBiPrime, rex, engine);
      // }
      // }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        return ast.arg1().airyBiPrime();
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>BesselJ(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Bessel function of the first kind.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bessel_function">Wikipedia - Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BesselJ(1, 3.6)
   * 0.0954655
   * </code>
   * </pre>
   */
  /**
   * Highest order {@link BesselY} expands. The work there rises linearly with the order - a million
   * takes seconds - so 2147483647 would take hours.
   *
   * <p>
   * There is no companion bound for a non-integer order, although one is badly needed:
   * BesselY(10.5, x) takes thirteen seconds and BesselY(20.5, x) never returns, and the same holds
   * for BesselJ. A half-integer order is rewritten by the generated rules in BesselJRules /
   * BesselYRules, which run in evalDownRule() before any evaluator, so a test placed here is never
   * reached. Bounding those needs a change to the rule definitions.
   */
  private static final int MAX_INTEGER_BESSEL_ORDER = 1000000;

  private static final class BesselJ extends AbstractFunctionEvaluator {

    /**
     * Precondition <code> n - 1/2 </code> is an integer number.
     *
     * @param n
     * @param z
     * @return
     */
    // private IExpr besselJHalf(IExpr n, IExpr z) {
    // // (1/Sqrt(z))*Sqrt(2/Pi)*(Cos((1/2)*Pi*(n - 1/2) - z)*Sum(((-1)^j*(2*j + Abs(n) + 1/2)! *
    // // (2*z)^(-2*j -
    // // 1))/
    // // ((2*j + 1)! * (-2*j + Abs(n) - 3/2)!), {j, 0, Floor((1/4)*(2*Abs(n) - 3))}) -
    // // Sin((1/2)*Pi*(n - 1/2) -
    // // z)*Sum(((-1)^j*(2*j + Abs(n) - 1/2)!)/ ((2*j)!*(-2*j + Abs(n) - 1/2)!*(2*z)^(2*j)), {j, 0,
    // // Floor((1/4)*(2*Abs(n) - 1))}))
    // ISymbol j = F.Dummy("j");
    // return F
    // .Times(
    // F.CSqrt2, F.Power(S.Pi, F.CN1D2), F.Power(z, F.CN1D2), F
    // .Plus(
    // F.Times(
    // F.Cos(F.Plus(F.Times(F.C1D2, F.Plus(F.CN1D2, n), S.Pi),
    // F.Negate(z))),
    // F.Sum(F.Times(F.Power(-1, j),
    // F.Power(F.Times(F.C2, z), F.Plus(F.CN1, F.Times(F.CN2, j))),
    // F.Factorial(F.Plus(F.Times(F.C2, j), F.Abs(n), F.C1D2)),
    // F.Power(
    // F.Times(F.Factorial(F.Plus(F.Times(F.C2, j), F.C1)),
    // F.Factorial(
    // F.Plus(F.QQ(-3L, 2L), F.Times(F.CN2, j), F.Abs(n)))),
    // -1)),
    // F.list(j, F.C0,
    // F.Floor(
    // F.Times(F.C1D4, F.Plus(F.CN3, F.Times(F.C2, F.Abs(n)))))))),
    // F.Times(F.CN1,
    // F.Sin(F.Plus(F.Times(F.C1D2, F.Plus(F.CN1D2, n), S.Pi),
    // F.Negate(z))),
    // F.Sum(F.Times(F.Power(-1, j),
    // F.Power(F.Times(F.Factorial(F.Times(F.C2, j)),
    // F.Factorial(F.Plus(F.CN1D2, F.Times(F.CN2, j), F.Abs(n))),
    // F.Power(F.Times(F.C2, z), F.Times(F.C2, j))), -1),
    // F.Factorial(F.Plus(F.CN1D2, F.Times(F.C2, j), F.Abs(n)))),
    // F.list(j, F.C0, F.Floor(
    // F.Times(F.C1D4, F.Plus(F.CN1, F.Times(F.C2, F.Abs(n))))))))));
    // }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      return besselJ(n, z, engine.isNumericMode()).eval(engine);
    }

    /**
     * <code>-z</code> for an exact number <code>z</code> with a negative sign, such as
     * <code>-2</code> or <code>-1+I</code>, a product with a negative leading factor, such as
     * <code>-x</code>, or a sum with a negative leading term, such as <code>-1+x^2</code>;
     * otherwise <code>F.NIL</code>.
     */
    private static @AllowNIL IExpr negatedArgument(IExpr z) {
      if (z.isNumber()) {
        return z.isInexactNumber() ? F.NIL
            : AbstractFunctionEvaluator.getNormalizedNegativeExpression(z, false);
      }
      if (z.isTimes() || z.isPlus()) {
        return AbstractFunctionEvaluator.getNormalizedNegativeExpression(z, true);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr besselJ(IExpr n, IExpr z, boolean numericMode) {
      if (F.isExactZero(z)) {
        if (n.isZero()) {
          // (0, 0)
          return F.C1;
        }
        if (n.isMathematicalIntegerNegative() || n.isMathematicalIntegerNonNegative()) {
          return F.C0;
        }

        // Every integer order has been answered above, so the orders which reach here are not
        // integers. Returning unevaluated for them - as a test of toIntDefault() used to - hid
        // BesselJ(-1/4, 0) == ComplexInfinity, and Limit then read t^(1/4)*BesselJ(-1/4, t) at
        // t == 0 as 0*BesselJ(-1/4, 0) == 0 instead of 2^(1/4)/Gamma(3/4).
        IExpr a = n.re();
        if (a.isPositive()) {
          // Re(arg1) > 0
          return F.C0;
        } else if (a.isNegative()) {
          // Re(arg1) < 0 && !a.isInteger()
          return F.CComplexInfinity;
        } else if (a.isZero() && !n.isZero()) {
          return S.Indeterminate;
        }
      }
      // if (n.isReal()) {
      // IExpr in = engine.evaluate(((IReal) n).add(F.CN1D2));
      // if (in.isNumIntValue()) {
      // if (z.isInfinity() || z.isNegativeInfinity()) {
      // return F.C0;
      // }
      // return besselJHalf(n, z);
      // }
      // }

      if (n.isInteger()) {
        if (n.isNegative()) {
          // (-n,z) => (-1)^n*BesselJ(n,z)
          return F.Times(F.Power(-1, n), F.BesselJ(n.negate(), z));
        }
        IExpr negZ = negatedArgument(z);
        if (negZ.isPresent()) {
          // J(n, -z) == (-1)^n*J(n, z) for an integer order
          return F.Times(F.Power(-1, n), F.BesselJ(n, negZ));
        }
      }

      // if (engine.isDoubleMode() && n.isNumber() && z.isNumber()) {
      // try {
      // double nDouble = Double.NaN;
      // double zDouble = Double.NaN;
      // try {
      // nDouble = n.evalf();
      // zDouble = z.evalf();
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || zDouble < 0.0) {
      // Complex nc = n.evalfc();
      // Complex zc = z.evalfc();
      // return F.complexNum(BesselJS.besselJ(nc, zc));
      // } else {
      // return F.num(BesselJS.besselJDouble(nDouble, zDouble));
      // }
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.BesselJ, rex, engine);
      // }
      // }
      if (n.isNumber() && z.isNumber()) {
        if (numericMode) {
          try {
            IExpr res = n.besselJ(z);
            if (res.isNumber()) {
              return res;
            }
          } catch (LossOfPrecisionException lpe) {
            // Complete loss of accurate digits (apfloat).
            return Errors.printMessage(S.BesselJ, "zzapfloatcld", F.List());
          } catch (org.apfloat.OverflowException ofe) {
            // Overflow occurred in computation.
            return Errors.printMessage(S.BesselJ, "ovfl", F.List());
          } catch (ValidateException ve) {
            return Errors.printMessage(S.BesselJ, ve);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.BesselJ, rex);
          }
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
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>BesselJZero(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the <code>k</code>th zero of the <code>BesselJ(n,z)</code> function.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bessel_function">Wikipedia - Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BesselJZero(1.3, 3)
   * 10.61381
   * </code>
   * </pre>
   */
  private static final class BesselJZero extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      IExpr arbitrary = besselZeroArbitrary(n, z, false, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      return besselJZero(n, z, engine.isDoubleMode()).eval(engine);
    }

    private @AllowNIL IExpr besselJZero(IExpr n, IExpr z, boolean doubleMode) {
      final int k = z.toIntDefault();

      if (k > 0 && doubleMode) {
        try {
          // numeric mode evaluation
          if (n.isReal()) {
            return F.num(BesselJS.besselJZero(n.evalfNaN(), k));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // org.hipparchus.exception.MathIllegalArgumentException:
          // interval does not bracket a root
          return Errors.printMessage(S.BesselJZero, rex);
        }
      }


      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>BesselI(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * modified Bessel function of the first kind.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bessel_function">Wikipedia - Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BesselI(1, 3.6)
   * 6.79271
   * </code>
   * </pre>
   */
  private static final class BesselI extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      return besselI(n, z, engine.isNumericMode()).eval(engine);
    }


    private static @AllowNIL IExpr besselI(IExpr n, IExpr z, boolean numericMode) {
      // final int order = n.toIntDefault();
      if (F.isExactZero(z)) {
        if (n.isZero()) {
          return F.C1;
        }
        if (n.isInteger()) {
          return F.C0;
        }
        IExpr re = n.re();
        if (re.isPositiveResult()) {
          return F.C0;
        }
        if (re.isNegativeResult() && n.isNumber() && !n.isInteger()) {
          return F.CComplexInfinity;
        }
        if (re.isZero() && n.isNumber() && !n.isZero()) {
          return S.Indeterminate;
        }
      }
      if (n.isNumber() && //
          (z.isDirectedInfinity(F.CI) || z.isDirectedInfinity(F.CNI))) {
        return F.C0;
      }
      if (n.isInteger()) {
        if (n.isNegative()) {
          // I(-n, z) == I(n, z) for an integer order
          return F.BesselI(n.negate(), z);
        }
        IExpr negZ = BesselJ.negatedArgument(z);
        if (negZ.isPresent()) {
          // I(n, -z) == (-1)^n*I(n, z) for an integer order
          return F.Times(F.Power(-1, n), F.BesselI(n, negZ));
        }
      }
      if (n.isNumber() && z.isNumber()) {
        // if (engine.isDoubleMode()) {
        // try {
        // double nDouble = Double.NaN;
        // double zDouble = Double.NaN;
        // try {
        // nDouble = n.evalf();
        // zDouble = z.evalf();
        // } catch (ValidateException ve) {
        // }
        // if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || zDouble < 0.0) {
        // Complex nc = n.evalfc();
        // Complex zc = z.evalfc();
        // return F.complexNum(BesselJS.besselI(nc, zc));
        // } else {
        // return F.num(BesselJS.besselIDouble(nDouble, zDouble));
        // }
        //
        // } catch (RuntimeException rex) {
        // return Errors.printMessage(S.BesselI, rex, engine);
        // }
        // }
        if (numericMode) {
          try {
            IExpr res = n.besselI(z);
            if (res.isNumber()) {
              return res;
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(S.BesselI, ve);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.BesselI, rex);
          }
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
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>BesselK(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * modified Bessel function of the second kind.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bessel_function">Wikipedia - Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BesselK(1, 3.6)
   * 0.019795
   * </code>
   * </pre>
   */
  private static final class BesselK extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      return ast.isAST2() ? besselKHalfInteger(ast.arg1(), ast.arg2(), true) : F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      return besselK(engine, n, z).eval(engine);
    }


    /** The largest <code>m</code> for which <code>K(m+1/2, z)</code> is written out. */
    private static final int MAX_HALF_INTEGER_TERMS = 40;

    /**
     * <code>K(m+1/2, z) == K(-m-1/2, z)</code> for <code>0 <= m <= 40</code> and a symbolic
     * <code>z</code> in closed form:
     * <code>Sqrt(Pi/2)*Sum((m+k)!/(k!*(m-k)!*(2*z)^k), {k,0,m})/(E^z*Sqrt(z))</code>. A machine
     * order gives a machine coefficient; an exact number <code>z</code> keeps the function if not
     * <code>expandNumber</code> is set.
     */
    private static @AllowNIL IExpr besselKHalfInteger(IExpr n, IExpr z, boolean expandNumber) {
      int m;
      boolean machineOrder = false;
      if (n.isRational() && !n.isInteger()) {
        IRational order = ((IRational) n).abs();
        if (!order.denominator().equals(F.C2)) {
          return F.NIL;
        }
        m = order.numerator().toIntDefault() / 2;
      } else if (n instanceof INum) {
        double order = Math.abs(((INum) n).doubleValue()) - 0.5;
        if (!DoubleMath.isMathematicalInteger(order) || order < 0) {
          return F.NIL;
        }
        m = (int) order;
        machineOrder = true;
      } else {
        return F.NIL;
      }
      if (m < 0 || m > MAX_HALF_INTEGER_TERMS || z.isPossibleZero(true)
          || !z.isFree(S.DirectedInfinity)
          || (!expandNumber && z.isNumericFunction(true) && !z.isInexactNumber())) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(m + 1);
      for (int k = 0; k <= m; k++) {
        // (m+k)!/(k!*(m-k)!*2^k)
        java.math.BigInteger c = factorial(m + k)
            .divide(factorial(k).multiply(factorial(m - k)).shiftLeft(k));
        sum.append(F.Times(F.ZZ(c), F.Power(z, F.ZZ(-k))));
      }
      IExpr coefficient = machineOrder ? F.num(Math.sqrt(Math.PI / 2.0)) : F.Sqrt(F.CPiHalf);
      return F.Times(coefficient, sum, F.Power(F.Exp(z), F.CN1), F.Power(z, F.CN1D2));
    }

    private static java.math.BigInteger factorial(int k) {
      java.math.BigInteger result = java.math.BigInteger.ONE;
      for (int i = 2; i <= k; i++) {
        result = result.multiply(java.math.BigInteger.valueOf(i));
      }
      return result;
    }

    private static @AllowNIL IExpr besselK(EvalEngine engine, IExpr n, IExpr z) {
      // final int order = n.toIntDefault();
      if (F.isExactZero(z)) {
        if (n.isZero()) {
          return F.CInfinity;
        }
        IExpr re = n.re();
        if (re.isZero() && n.isNumber() && !n.isZero()) {
          return S.Indeterminate;
        }
        if (re.isNumber() && !re.isZero()) {
          return F.CComplexInfinity;
        }
      }
      if (n.isNumber() && //
          (z.isDirectedInfinity(F.CI) || z.isDirectedInfinity(F.CNI))) {
        return F.C0;
      }
      if (n.isInteger() && n.isNegative()) {
        // K(-n, z) == K(n, z); other negative orders are kept
        return F.BesselK(n.negate(), z);
      }
      IExpr halfInteger = besselKHalfInteger(n, z, false);
      if (halfInteger.isPresent()) {
        return halfInteger;
      }
      // if (engine.isDoubleMode() && n.isNumber() && z.isNumber()) {
      // try {
      // double nDouble = Double.NaN;
      // double zDouble = Double.NaN;
      // try {
      // nDouble = n.evalf();
      // zDouble = z.evalf();
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || zDouble < 0.0) {
      // Complex nc = n.evalfc();
      // Complex zc = z.evalfc();
      // return F.complexNum(BesselJS.besselK(nc, zc));
      // } else {
      // return F.num(BesselJS.besselKDouble(nDouble, zDouble));
      // }
      //
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.BesselK, rex, engine);
      // }
      // }
      if (n.isNumber() && z.isNumber()) {
        if (engine.isDoubleMode() || engine.isArbitraryMode()) {
          try {
            IExpr res = n.besselK(z);
            if (res.isNumber()) {
              return res;
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(S.BesselK, ve, engine);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.BesselK, rex, engine);
          }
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
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>BesselY(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Bessel function of the second kind.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bessel_function">Wikipedia - Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BesselY(1, 3.6)
   * 0.415392
   * </code>
   * </pre>
   */
  private static final class BesselY extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (n.isReal() && Math.abs(n.evalf()) > MAX_INTEGER_BESSEL_ORDER) {
        // Unlike BesselJ, the work here rises with the order even when it is an integer - linearly,
        // so a million takes seconds and 2147483647 would take hours.
        return F.NIL;
      }
      return besselY(n, z, engine.isNumericMode()).eval(engine);
    }


    private static @AllowNIL IExpr besselY(IExpr n, IExpr z, boolean numericMode) {
      // final int order = n.toIntDefault();

      if (F.isExactZero(z)) {
        if (n.isZero()) {
          return F.CNInfinity;
        }
        IExpr re = n.re();
        if (re.isZero() && n.isNumber() && !n.isZero()) {
          return S.Indeterminate;
        }
        if (re.isNumber() && !re.isZero()) {
          return F.CComplexInfinity;
        }
      }
      if (n.isNumber() && //
          (z.isInfinity() || z.isNegativeInfinity())) {
        return F.C0;
      }
      if (n.isInteger() && n.isNegative()) {
        // Y(-n, z) == (-1)^n*Y(n, z) for an integer order
        return F.Times(F.Power(F.CN1, n), F.BesselY(n.negate(), z));
      }
      // if (engine.isDoubleMode() && n.isNumber() && z.isNumber()) {
      // try {
      // double nDouble = Double.NaN;
      // double zDouble = Double.NaN;
      // try {
      // nDouble = n.evalf();
      // zDouble = z.evalf();
      // } catch (ValidateException ve) {
      // }
      // if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || zDouble < 0.0) {
      // Complex nc = n.evalfc();
      // Complex zc = z.evalfc();
      // return F.complexNum(BesselJS.besselY(nc, zc));
      // } else {
      // return F.num(BesselJS.besselYDouble(nDouble, zDouble));
      // }
      //
      // } catch (RuntimeException rex) {
      // return Errors.printMessage(S.BesselY, rex, engine);
      // }
      // }
      if (n.isNumber() && z.isNumber()) {
        if (numericMode) {
          try {
            IExpr res = n.besselY(z);
            if (res.isNumber()) {
              return res;
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(S.BesselY, ve);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.BesselY, rex);
          }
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
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class BesselYZero extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      IExpr arbitrary = besselZeroArbitrary(n, z, true, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      return besselYZero(n, z, engine.isDoubleMode()).eval(engine);
    }

    private @AllowNIL IExpr besselYZero(IExpr n, IExpr z, boolean doubleMode) {
      final int k = z.toIntDefault();

      if (k > 0 && doubleMode && n.isNumber()) {
        try {
          // numeric mode evaluation
          if (n.isReal()) {
            return F.num(BesselJS.besselYZero(n.evalfNaN(), k));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // org.hipparchus.exception.MathIllegalArgumentException: interval does not bracket a root
          return Errors.printMessage(S.BesselYZero, rex);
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
    }
  }

  /**
   * <code>HankelH1(n, z)</code> in the upper half plane, or <code>HankelH2(n, z)</code> in the lower
   * one, from <code>BesselK</code> of the argument turned into the right half plane. The function
   * decays there with the imaginary part of <code>z</code>, while <code>BesselJ</code> and
   * <code>BesselY</code> grow with it and their sum cancels: it was <code>0</code> for
   * <code>HankelH1(7.0, 9.8+23.0*I)</code>, which is <code>10^-11</code>.
   *
   * @return {@link F#NIL} if the numbers are not inexact, the argument is not in that half plane,
   *         or <code>BesselK</code> gives no number
   * @see <a href="https://dlmf.nist.gov/10.27#E8">DLMF 10.27.8</a>
   */
  private static @AllowNIL IExpr hankelOfBesselK(IExpr n, IExpr z, boolean second, EvalEngine engine) {
    if (!n.isInexactNumber() || !z.isInexactNumber() || z.isReal()) {
      return F.NIL;
    }
    final double im = ((INumber) z).imDoubleValue();
    if (second ? !(im < 0.0) : !(im > 0.0)) {
      return F.NIL;
    }
    final IExpr unit = second ? F.CI : F.CNI;
    IExpr besselK = n.besselK(engine.evaluate(F.Times(unit, z)));
    if (!besselK.isNumber()) {
      return F.NIL;
    }
    // HankelH1(n,z) = -2*I/Pi*E^(-I*Pi*n/2)*BesselK(n,-I*z)
    // HankelH2(n,z) = 2*I/Pi*E^(I*Pi*n/2)*BesselK(n,I*z)
    return engine.evaluate(F.Times(F.C2, unit, F.Power(S.Pi, F.CN1),
        F.Exp(F.Times(unit, F.C1D2, S.Pi, n)), besselK));
  }

  /**
   * <code>(-1)^n * hankel(n, z)</code> for <code>hankel(-n, z)</code> with a positive integer
   * <code>n</code> and an exact or symbolic <code>z</code>.
   *
   * @return {@link F#NIL} if the order isn't a negative integer or <code>z</code> is an inexact
   *         number
   */
  private static @AllowNIL IExpr negativeOrderReflection(IBuiltInSymbol hankel, IExpr n,
      IExpr z) {
    if (n.isInteger() && n.isNegative() && !z.isInexactNumber()) {
      IInteger order = ((IInteger) n).negate();
      IExpr reflected = F.binaryAST2(hankel, order, z);
      return order.isOdd() ? F.Negate(reflected) : reflected;
    }
    return F.NIL;
  }

  private static final class HankelH1 extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      // BesselJ(n,z)+I*BesselY(n,z)
      return F.Plus(F.BesselJ(n, z), F.Times(F.CI, F.BesselY(n, z)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();

      if (z.isZero()) {
        return F.CComplexInfinity;
      }
      IExpr reflected = negativeOrderReflection(S.HankelH1, n, z);
      if (reflected.isPresent()) {
        return reflected;
      }
      if (n.isNumber() && z.isNumber()) {
        // if (engine.isDoubleMode()) {
        // try {
        // double nDouble = Double.NaN;
        // double zDouble = Double.NaN;
        // try {
        // nDouble = n.evalf();
        // zDouble = z.evalf();
        // } catch (ValidateException ve) {
        // }
        // if (Double.isNaN(nDouble) || Double.isNaN(zDouble)) {
        // Complex nc = n.evalfc();
        // Complex zc = z.evalfc();
        // return F.complexNum(BesselJS.hankelH1(nc, zc));
        // } else {
        // Complex hankelH1 = BesselJS.hankelH1(nDouble, zDouble);
        // if (F.isZero(hankelH1.getImaginary())) {
        // return F.num(hankelH1.getReal());
        // }
        // return F.complexNum(hankelH1);
        // }
        //
        // } catch (RuntimeException rex) {
        // return Errors.printMessage(S.HankelH1, rex, engine);
        // }
        // } else if (engine.isArbitraryMode()) {

        // if (n.isNumber() && z.isNumber()) {
        try {
          IExpr decaying = hankelOfBesselK(n, z, false, engine);
          if (decaying.isPresent()) {
            return decaying;
          }
          IExpr besselJ = n.besselJ(z);
          IExpr besselY = n.besselY(z);
          if (besselJ.isNumber() && besselY.isNumber()) {
            // BesselJ(n,z)+I*BesselY(n,z)
            return besselJ.plus(F.CI.multiply(besselY));
          }
        } catch (LossOfPrecisionException lpe) {
          // Complete loss of accurate digits (apfloat).
          return Errors.printMessage(S.HankelH1, "zzapfloatcld", F.List());
        } catch (OverflowException ofe) {
          // Overflow occurred in apfloat computation.
          return Errors.printMessage(S.HankelH1, "ovfl", F.List());
        }
        // }
        // }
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
    }
  }

  /**
   * @return <code>true</code> if <code>expr</code> is a machine number that apfloat cannot be
   *         handed, which is to say an infinity or a {@code NaN} in either of its parts
   */
  private static boolean isNonFiniteNumber(IExpr expr) {
    if (expr instanceof INum) {
      return !Double.isFinite(((INum) expr).doubleValue());
    }
    if (expr instanceof IComplexNum) {
      IComplexNum number = (IComplexNum) expr;
      return !Double.isFinite(number.getRealPart()) || !Double.isFinite(number.getImaginaryPart());
    }
    return false;
  }

  private static final class HankelH2 extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      // BesselJ(n,z) - I*BesselY(n,z)
      return F.Plus(F.BesselJ(n, z), F.Times(F.CNI, F.BesselY(n, z)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        return F.CComplexInfinity;
      }
      IExpr reflected = negativeOrderReflection(S.HankelH2, n, z);
      if (reflected.isPresent()) {
        return reflected;
      }
      if (isNonFiniteNumber(n) || isNonFiniteNumber(z)) {
        // apfloat has no representation for these and answers a NumberFormatException from its
        // constructor, which is not one of the failures caught below. WMA leaves
        // HankelH2[2, Infinity] unevaluated.
        return F.NIL;
      }
      if (n.isNumber() && z.isNumber()) {
        // if (engine.isDoubleMode()) {
        // try {
        // double nDouble = Double.NaN;
        // double zDouble = Double.NaN;
        // try {
        // nDouble = n.evalf();
        // zDouble = z.evalf();
        // } catch (ValidateException ve) {
        // }
        // if (Double.isNaN(nDouble) || Double.isNaN(zDouble)) {
        // Complex nc = n.evalfc();
        // Complex zc = z.evalfc();
        // return F.complexNum(BesselJS.hankelH2(nc, zc));
        // } else {
        // Complex hankelH2 = BesselJS.hankelH2(nDouble, zDouble);
        // if (F.isZero(hankelH2.getImaginary())) {
        // return F.num(hankelH2.getReal());
        // }
        // return F.complexNum(hankelH2);
        // }
        //
        // } catch (RuntimeException rex) {
        // return Errors.printMessage(S.HankelH2, rex, engine);
        // }
        // } else if (engine.isArbitraryMode()) {
        // return F.Plus(F.BesselJ(n, z), F.Times(F.CNI, F.BesselY(n, z)));
        // }
        try {
          IExpr decaying = hankelOfBesselK(n, z, true, engine);
          if (decaying.isPresent()) {
            return decaying;
          }
          IExpr besselJ = n.besselJ(z);
          IExpr besselY = n.besselY(z);
          if (besselJ.isNumber() && besselY.isNumber()) {
            // BesselJ(n,z)-I*BesselY(n,z)
            return besselJ.plus(F.CNI.multiply(besselY));
          }
        } catch (LossOfPrecisionException lpe) {
          // Complete loss of accurate digits (apfloat).
          return Errors.printMessage(S.HankelH2, "zzapfloatcld", F.List());
        } catch (org.apfloat.OverflowException ofe) {
          // Overflow occurred in computation.
          return Errors.printMessage(S.HankelH2, "ovfl", F.List());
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
    }
  }

  /**
   *
   *
   * <pre>
   * <code>SphericalBesselJ(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * spherical Bessel function <code>J(n, x)</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href=
   * "https://en.wikipedia.org/wiki/Bessel_function#Spherical_Bessel_functions">Wikipedia - Bessel
   * function - Spherical Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; SphericalBesselJ(2.5,-5)
   * I*0.204488
   * </code>
   * </pre>
   */
  private static final class SphericalBesselJ extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      int ni = n.toIntDefault();
      switch (ni) {
        case 0:
          // Sin(z)/z
          return F.Times(F.Power(z, F.CN1), F.Sin(z));
        case 1:
          // -Cos(z)/z+Sin(z)/z^2
          return F.Plus(F.Times(F.CN1, F.Power(z, F.CN1), F.Cos(z)),
              F.Times(F.Power(z, F.CN2), F.Sin(z)));
        case 2:
          // ((-1)*3*Cos(z))/z^2+((3-z^2)*Sin(z))/z^3
          return F.Plus(F.Times(F.CN1, F.C3, F.Power(z, F.CN2), F.Cos(z)),
              F.Times(F.Power(z, F.CN3), F.Subtract(F.C3, F.Sqr(z)), F.Sin(z)));
      }
      return sphericalViaBessel(S.BesselJ, n, z);

    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        // SphericalBesselJ(n,z) behaves like z^n for z -> 0
        if (n.isZero()) {
          // (0, 0)
          return F.C1;
        }
        if (n.isMathematicalIntegerNonNegative()) {
          return F.C0;
        }
        if (n.isMathematicalIntegerNegative()) {
          return F.CComplexInfinity;
        }
        IExpr re = n.re();
        if (re.isPositive()) {
          // Re(arg1) > 0
          return F.C0;
        }
        if (re.isNegative()) {
          // Re(arg1) < 0
          return F.CComplexInfinity;
        }
        if (re.isZero() && n.isNumber()) {
          // Re(arg1) == 0 && arg1 != 0
          return S.Indeterminate;
        }
        return F.NIL;
      }
      IExpr spherical = sphericalBessel(n, z, false, engine);
      if (spherical.isPresent()) {
        return spherical;
      }
      if (engine.isDoubleMode() && n.isNumber() && z.isNumber()) {
        try {
          double nDouble = n.evalfNaN();
          double zDouble = z.evalfNaN();

          if (Double.isNaN(nDouble) || Double.isNaN(zDouble)) {
            Complex nc = n.evalfc();
            Complex zc = z.evalfc();
            return F.complexNum(BesselJS.sphericalBesselJ(nc, zc));
          } else {
            return F.complexNum(BesselJS.sphericalBesselJ(nDouble, zDouble));
          }

        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.SphericalBesselJ, rex, engine);
        }
      }
      // if (n.isReal() && z.isReal()) {
      // try {
      // return F.complexNum(BesselJS.sphericalBesselJ(n.evalDouble(), z.evalDouble()));
      // } catch (NegativeArraySizeException nae) {
      // return engine
      // .printMessage("SphericalBesselJ: " + ast.toString() + " caused
      // NegativeArraySizeException");
      // } catch (RuntimeException rte) {
      // return engine.printMessage("SphericalBesselJ: " + rte.getMessage());
      // }
      // }
      // if (n.isNumeric() && z.isNumeric()) {
      // try {
      // return F.complexNum(BesselJS.sphericalBesselJ(n.evalComplex(), z.evalComplex()));
      // } catch (NegativeArraySizeException nae) {
      // return engine
      // .printMessage("SphericalBesselJ: " + ast.toString() + " caused
      // NegativeArraySizeException");
      // } catch (RuntimeException rte) {
      // return engine.printMessage("SphericalBesselJ: " + rte.getMessage());
      // }
      // }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class SphericalHankelH1 extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr a = ast.arg1();
        int ai = a.toIntDefault();
        IExpr b = ast.arg2();
        switch (ai) {
          case 0:
            // ((-1)*I*E^(I*b))/b
            return F.Times(F.CN1, F.CI, F.Power(b, F.CN1), F.Exp(F.Times(F.CI, b)));
          case 1:
            // ((-I-b)*E^(I*b))/b^2
            return F.Times(F.Power(b, F.CN2), F.Subtract(F.CNI, b), F.Exp(F.Times(F.CI, b)));
          case -1:
            // E^(I*b)/b
            return F.Times(F.Power(b, F.CN1), F.Exp(F.Times(F.CI, b)));
          case 2:
            // (I*(-3+3*I*b+b^2)*E^(I*b))/b^3
            return F.Times(F.CI, F.Power(b, F.CN3), F.Plus(F.CN3, F.Times(F.C3, F.CI, b), F.Sqr(b)),
                F.Exp(F.Times(F.CI, b)));
          case 3:
            // (((-15)*I-15*b+6*I*b^2+b^3)*E^(I*b))/b^4
            return F.Times(F.Power(b, F.CN4), F.Plus(F.Times(F.ZZ(-15L), F.CI),
                F.Times(F.ZZ(-15L), b), F.Times(F.C6, F.CI, F.Sqr(b)), F.Power(b, F.C3)),
                F.Exp(F.Times(F.CI, b)));
        }
        // SphericalHankelH1(a_,b_):=(Sqrt(Pi/2)*BesselJ(1/2*(1+2*a),b))/Sqrt(b)+(I*Sqrt(Pi/2)*BesselY(1/2*(1+2*a),b))/Sqrt(b)
        return F.Plus(
            F.Times(F.Power(b, F.CN1D2), F.Sqrt(F.CPiHalf),
                F.BesselJ(F.Times(C1D2, F.Plus(F.C1, F.Times(C2, a))), b)),
            Times(CI, Power(b, CN1D2), Sqrt(CPiHalf),
                // CPD-OFF per-function evaluator boilerplate
                BesselY(Times(C1D2, Plus(C1, Times(C2, a))), b)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        return F.CComplexInfinity;
      }
      if (engine.isNumericMode() && n.isNumber() && z.isNumber()) {
        try {
          // Complex nc = n.evalComplex();
          // Complex zc = z.evalComplex();
          // return FunctionExpand.callMatcher(F.FunctionExpand(ast), ast, engine);
          return functionExpand(ast, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.SphericalHankelH1, rex, engine);
          // CPD-ON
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
    }
  }

  private static final class SphericalHankelH2 extends AbstractFunctionEvaluator
      implements IFunctionExpand {
    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr a = ast.arg1();
        int ai = a.toIntDefault();
        IExpr b = ast.arg2();
        switch (ai) {
          case 0:
            // I/(E^(I*b)*b)
            return F.Times(F.CI, F.Power(F.Times(F.Exp(F.Times(F.CI, b)), b), F.CN1));
          case 1:
            // (I-b)/(E^(I*b)*b^2)
            return F.Times(F.Subtract(F.CI, b),
                F.Power(F.Times(F.Exp(F.Times(F.CI, b)), F.Sqr(b)), F.CN1));
          case -1:
            // 1/(E^(I*b)*b)
            return F.Power(F.Times(F.Exp(F.Times(F.CI, b)), b), F.CN1);
          case 2:
            // ((-1)*I*(-3+(-3)*I*b+b^2))/(E^(I*b)*b^3)
            return F.Times(F.CN1, F.CI, F.Plus(F.CN3, F.Times(F.CN3, F.CI, b), F.Sqr(b)),
                F.Power(F.Times(F.Exp(F.Times(F.CI, b)), F.Power(b, F.C3)), F.CN1));
          case 3:
            // (15*I-15*b+(-6)*I*b^2+b^3)/(E^(I*b)*b^4)
            return F.Times(
                F.Plus(F.Times(F.ZZ(15L), F.CI), F.Times(F.ZZ(-15L), b),
                    F.Times(F.CN6, F.CI, F.Sqr(b)), F.Power(b, F.C3)),
                F.Power(F.Times(F.Exp(F.Times(F.CI, b)), F.Power(b, F.C4)), F.CN1));
        }
        // SphericalHankelH2(a_,b_):=(Sqrt(Pi/2)*BesselJ(1/2*(1+2*a),b))/Sqrt(b)+(-I*Sqrt(Pi/2)*BesselY(1/2*(1+2*a),b))/Sqrt(b)
        return F.Plus(
            F.Times(Power(b, CN1D2), F.Sqrt(CPiHalf),
                F.BesselJ(F.Times(F.C1D2, F.Plus(F.C1, F.Times(F.C2, a))), b)),
            F.Times(F.CNI, F.Power(b, F.CN1D2), F.Sqrt(F.CPiHalf),
                // CPD-OFF per-function evaluator boilerplate
                F.BesselY(F.Times(F.C1D2, F.Plus(F.C1, F.Times(C2, a))), b)));

      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        return F.CComplexInfinity;
      }
      if (engine.isNumericMode() && n.isNumber() && z.isNumber()) {
        try {
          return functionExpand(ast, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.SphericalHankelH2, rex, engine);
        }
      }
      // CPD-ON
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>SphericalBesselY(n, z)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * spherical Bessel function <code>Y(n, x)</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href=
   * "https://en.wikipedia.org/wiki/Bessel_function#Spherical_Bessel_functions">Wikipedia - Bessel
   * function - Spherical Bessel function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   */
  private static final class SphericalBesselY extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      return sphericalViaBessel(S.BesselY, ast.arg1(), ast.arg2());

    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        return F.CComplexInfinity;
      }
      IExpr spherical = sphericalBessel(n, z, true, engine);
      if (spherical.isPresent()) {
        return spherical;
      }
      if (engine.isDoubleMode() && n.isNumber() && z.isNumber()) {
        try {
          double nDouble = n.evalfNaN();
          double zDouble = z.evalfNaN();

          if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || zDouble < 0.0) {
            Complex nc = n.evalfc();
            Complex zc = z.evalfc();
            return F.complexNum(BesselJS.sphericalBesselY(nc, zc));
          } else {
            return F.complexNum(BesselJS.sphericalBesselY(nDouble, zDouble));
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.SphericalBesselY, rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * <code>AiryAiZero(k)</code> and <code>AiryBiZero(k)</code> - the <code>k</code>-th zero of the
   * Airy functions on the negative real axis.
   */
  private static final class AiryZero extends AbstractFunctionEvaluator {
    private final boolean bi;

    AiryZero(boolean bi) {
      this.bi = bi;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr k = ast.arg1();
      if (k.isNumber() && !(k.isInteger() && k.isPositive())) {
        if (k.isInexactNumber() && k.isReal() && k.isPositive() && ((IReal) k).isNumIntValue()) {
          return numericZero(((IReal) k).toIntDefault(), engine);
        }
        // Positive integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
      }
      return F.NIL;
    }

    private @AllowNIL IExpr numericZero(int k, EvalEngine engine) {
      if (k <= 0) {
        return F.NIL;
      }
      try {
        if (engine.isArbitraryMode()) {
          long precision = engine.getNumericPrecision();
          return F.num(bi ? ApfloatAiryMath.airyBiZero(k, precision)
              : ApfloatAiryMath.airyAiZero(k, precision));
        }
        return F.num((bi ? ApfloatAiryMath.airyBiZero(k, 20) : ApfloatAiryMath.airyAiZero(k, 20))
            .doubleValue());
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(bi ? S.AiryBiZero : S.AiryAiZero, rex);
      }
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.isAST1() && ast.arg1().isReal() && ((IReal) ast.arg1()).isNumIntValue()) {
        return numericZero(ast.arg1().toIntDefault(), engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION,
          Attribute.READPROTECTED);
    }
  }

  /**
   * The Kelvin functions <code>KelvinBer(n, z), KelvinBei(n, z), KelvinKer(n, z), KelvinKei(n, z)
   * </code>.
   *
   * <p>
   * See
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Kelvin_functions">Wikipedia - Kelvin functions</a>
   * <li><a href="https://dlmf.nist.gov/10.61">DLMF - 10.61 Kelvin functions</a>
   * </ul>
   */
  static final class Kelvin extends AbstractFunctionEvaluator implements IFunctionExpand {
    static final int BER = 0;
    static final int BEI = 1;
    static final int KER = 2;
    static final int KEI = 3;

    private final int kind;

    Kelvin(int kind) {
      this.kind = kind;
    }

    /**
     * The entire function <code>BesselJ(n,w)/(w/2)^n</code> multiplied by the phase factor for
     * <code>w = z*E^(sign*3/4*Pi*I)</code>.
     */
    private static IExpr berTerm(IExpr n, IExpr z, int sign) {
      IExpr w = F.Times(z, F.Power(S.E, F.Times(F.QQ(3 * sign, 4), F.CI, S.Pi)));
      return F.Times(F.Power(S.E, F.Times(F.QQ(3 * sign, 4), F.CI, S.Pi, n)), F.BesselJ(n, w),
          F.Power(F.Times(F.C1D2, w), F.Negate(n)));
    }

    /**
     * <code>BesselI(v, z*E^(sign*1/4*Pi*I))</code> with the power written as
     * <code>(z/2)^v * E^(sign*1/4*Pi*I*v)</code>.
     */
    private static IExpr besselIz(IExpr v, IExpr z, int sign) {
      IExpr w = F.Times(z, F.Power(S.E, F.Times(F.QQ(sign, 4), F.CI, S.Pi)));
      return F.Times(F.Power(F.Times(F.C1D2, z), v),
          F.Power(S.E, F.Times(F.QQ(sign, 4), F.CI, S.Pi, v)), F.BesselI(v, w),
          F.Power(F.Times(F.C1D2, w), F.Negate(v)));
    }

    /**
     * <code>ker(n,z)+I*kei(n,z) == E^(-n*Pi*I/2) * BesselK(n, z*E^(1/4*Pi*I))</code>, where
     * <code>BesselK</code> is continued analytically from the positive real axis of <code>z</code>.
     *
     * @param sign <code>1</code> for the term above, <code>-1</code> for the conjugated term
     */
    private static IExpr kerTerm(IExpr n, IExpr z, int sign) {
      IExpr phase = F.Power(S.E, F.Times(F.QQ(-sign, 2), F.CI, S.Pi, n));
      final boolean integer =
          n.isMathematicalIntegerNonNegative() || n.isMathematicalIntegerNegative();
      // for a non-integer order too where the rotated argument stays on the principal sheet: the
      // difference of the two BesselI below cancels the digits of their size against BesselK
      boolean principalSheet = false;
      if (!integer && n.isNumber() && z.isInexactNumber()) {
        final double theta = z.evalfc().getArgument() + sign * Math.PI / 4.0;
        principalSheet = theta > -Math.PI && theta <= Math.PI;
      }
      if (integer || principalSheet) {
        IExpr w = F.Times(z, F.Power(S.E, F.Times(F.QQ(sign, 4), F.CI, S.Pi)));
        IExpr besselK = F.BesselK(n, w);
        if (integer && z.isNumber()) {
          // BesselK(n, w*E^(2*m*Pi*I)) == BesselK(n,w) - 2*m*Pi*I*(-1)^n*BesselI(n,w)
          final double theta = z.evalfc().getArgument() + sign * Math.PI / 4.0;
          int m = 0;
          if (theta > Math.PI) {
            m = 1;
          } else if (theta <= -Math.PI) {
            m = -1;
          }
          if (m != 0) {
            besselK = F.Plus(besselK,
                F.Times(F.ZZ(-2 * m), S.Pi, F.CI, F.Power(F.CN1, n), F.BesselI(n, w)));
          }
        }
        return F.Times(phase, besselK);
      }
      // Pi/2*(BesselI(-n,w)-BesselI(n,w))/Sin(n*Pi)
      return F.Times(phase, F.C1D2, S.Pi, F.Power(F.Sin(F.Times(n, S.Pi)), F.CN1),
          F.Subtract(besselIz(F.Negate(n), z, sign), besselIz(n, z, sign)));
    }

    private IExpr expand(IExpr n, IExpr z) {
      switch (kind) {
        case BER:
          // (z/2)^n * Sum(Cos((3/4*n+k/2)*Pi)/(k!*Gamma(n+k+1))*(z^2/4)^k, {k,0,Infinity})
          return F.Times(F.C1D2, F.Power(F.Times(F.C1D2, z), n),
              F.Plus(berTerm(n, z, 1), berTerm(n, z, -1)));
        case BEI:
          return F.Times(F.CNI, F.C1D2, F.Power(F.Times(F.C1D2, z), n),
              F.Subtract(berTerm(n, z, 1), berTerm(n, z, -1)));
        case KER:
          return F.Times(F.C1D2, F.Plus(kerTerm(n, z, 1), kerTerm(n, z, -1)));
        default:
          return F.Times(F.CNI, F.C1D2, F.Subtract(kerTerm(n, z, 1), kerTerm(n, z, -1)));
      }
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (kind == KER || kind == KEI) {
        // the formula with BesselI functions is only valid for a non-integer order
        if (ast.isAST1() || !ast.arg1().isNumber() || ast.arg1().isInteger()) {
          return F.NIL;
        }
      }
      if (ast.isAST1()) {
        return expand(F.C0, ast.arg1());
      }
      return expand(ast.arg1(), ast.arg2());
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.isAST1() ? F.C0 : ast.arg1();
      IExpr z = ast.isAST1() ? ast.arg1() : ast.arg2();
      if (kind == KER && z.isZero() && n.isNumber() && n.isNumIntValue() && !n.isZero()) {
        // ker(n, z) has a pole of order |n| at 0; ker(-n, z) == (-1)^n*ker(n, z)
        return S.ComplexInfinity;
      }
      if (z.isZero() && n.isNumber() && n.isNumIntValue()) {
        // an inexact zero or order gives the inexact value: KelvinBer(0, 0.0) is 1.0
        final boolean inexact = z.isInexactNumber() || n.isInexactNumber();
        if (kind == KER || kind == KEI) {
          if (kind == KEI && n.isZero()) {
            return inexact ? engine.evalN(F.Times(F.CN1D4, S.Pi)) : F.Times(F.CN1D4, S.Pi);
          }
          return F.NIL;
        }
        // ber(0,0)==1, all other ber(n,0), bei(n,0) are zero for integer n
        if (kind == BER && n.isZero()) {
          return inexact ? F.CD1 : F.C1;
        }
        return inexact ? F.CD0 : F.C0;
      }
      // KelvinBer(0, z) of a symbolic z stays unevaluated
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      IExpr n = ast.isAST1() ? F.C0 : ast.arg1();
      IExpr z = ast.isAST1() ? ast.arg1() : ast.arg2();
      if (!n.isNumber() || !z.isNumber()) {
        return F.NIL;
      }
      if (z.isZero()) {
        return F.NIL;
      }
      final boolean real =
          n.isReal() && z.isReal() && (z.isPositive() || (kind != KER && kind != KEI
              && (n.isMathematicalIntegerNonNegative() || n.isMathematicalIntegerNegative())));
      try {
        IExpr result = engine.evaluate(expand(n, z));
        if (result.isNumber()) {
          return real ? result.re() : result;
        }
      } catch (LossOfPrecisionException lpe) {
        // Complete loss of accurate digits (apfloat).
        return Errors.printMessage(ast.topHead(), "zzapfloatcld", F.List());
      } catch (OverflowException ofe) {
        // Overflow occurred in apfloat computation.
        return Errors.printMessage(ast.topHead(), "ovfl", F.List());
      }
      return F.NIL;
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
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class WeberE extends AbstractFunctionEvaluator implements IFunctionExpand {
    /**
     * Largest size of an argument handed to the arbitrary precision routine, whose cost grows with
     * the argument: half a second at 1000.
     */
    private static final double MAX_WEBERE_ARGUMENT = 1000.0;

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        IExpr largeArgument = AngerJ.angerWeberLargeArgument(n, z, true);
        if (largeArgument.isPresent()) {
          return largeArgument;
        }
        if (!z.isZero() && z.abs().evalf() <= MAX_WEBERE_ARGUMENT) {
          IExpr value = WorkingPrecision.evaluate(n, z, true,
              (nu, argument, precision) -> ApcomplexWeberMath.weberE(nu, argument));
          if (value.isPresent()) {
            return value;
          }
        }
        IExpr result = weber2(n, z, true);
        if (result.isPresent()) {
          return engine.evaluate(result);
        }
        return weber2Numeric(n, z, engine.isNumericMode()).eval(engine);
      }
      if (ast.argSize() == 3) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber m = (IInexactNumber) ast.arg2();
        IInexactNumber z = (IInexactNumber) ast.arg3();
        return weber3Numeric(n, m, z, engine.isNumericMode()).eval(engine);
      }
      return F.NIL;
    }

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      if (ast.isAST3()) {
        IExpr c = ast.arg3();
        return functionExpand3(a, b, c);
      }
      return functionExpand2(a, b);

    }

    private static IExpr functionExpand3(IExpr a, IExpr b, IExpr c) {
      // (-c*Cos(1/2*a*Pi)*Gamma(2+b)*HypergeometricPFQ({1+b/2,3/2+b/2},{3/2,3/2-a/2+b/2,
      // 3/2+a/2+b/2},(-1)*1/4*c^2))/(2*Gamma(3/2-a/2+b/2)*Gamma(3/2+a/2+b/2))+(Gamma(1+b)*HypergeometricPFQ({
      // 1/2+b/2,1+b/2},{1/2,1-a/2+b/2,1+a/2+b/2},(-1)*1/4*c^2)*Sin(1/2*a*Pi))/(Gamma(1-a/
      // 2+b/2)*Gamma(1+a/2+b/2))
      return F.Plus(
          F.Times(F.CN1, c, F.Cos(F.Times(F.C1D2, a, F.Pi)),
              F.Power(F.Times(F.C2,
                  F.Gamma(F.Plus(F.QQ(3L, 2L), F.Times(F.CN1D2, a), F.Times(F.C1D2, b))),
                  F.Gamma(F.Plus(F.QQ(3L, 2L), F.Times(F.C1D2, a), F.Times(F.C1D2, b)))), F.CN1),
              F.Gamma(F.Plus(F.C2, b)),
              F.HypergeometricPFQ(
                  F.list(F.Plus(F.C1, F.Times(F.C1D2, b)),
                      F.Plus(F.QQ(3L, 2L), F.Times(F.C1D2, b))),
                  F.list(F.QQ(3L, 2L),
                      F.Plus(F.QQ(3L, 2L), F.Times(F.CN1D2, a), F.Times(F.C1D2, b)),
                      F.Plus(F.QQ(3L, 2L), F.Times(F.C1D2, a), F.Times(F.C1D2, b))),
                  F.Times(F.CN1, F.C1D4, F.Sqr(c)))),
          F.Times(
              F.Power(F.Times(F.Gamma(F.Plus(F.C1, F.Times(F.CN1D2, a), F.Times(F.C1D2, b))),
                  F.Gamma(F.Plus(F.C1, F.Times(F.C1D2, a), F.Times(F.C1D2, b)))), F.CN1),
              F.Gamma(F.Plus(F.C1, b)),
              F.HypergeometricPFQ(
                  F.list(F.Plus(F.C1D2, F.Times(F.C1D2, b)), F.Plus(F.C1, F.Times(F.C1D2, b))),
                  F.list(F.C1D2, F.Plus(F.C1, F.Times(F.CN1D2, a), F.Times(F.C1D2, b)),
                      F.Plus(F.C1, F.Times(F.C1D2, a), F.Times(F.C1D2, b))),
                  F.Times(F.CN1, F.C1D4, F.Sqr(c))),
              F.Sin(F.Times(F.C1D2, a, F.Pi))));
    }

    private static IExpr functionExpand2(IExpr a, IExpr b) {
      // (2*b*Cos(1/2*a*Pi)^2*HypergeometricPFQ({1},{3/2-a/2,3/2+a/2},(-1)*1/4*b^2))/((-1+a)*(
      // 1+a)*Pi)+(2*HypergeometricPFQ({1},{1-a/2,1+a/2},(-1)*1/4*b^2)*Sin(1/2*a*Pi)^2)/(a*Pi)
      return F.Plus(
          F.Times(F.C2, b, F.Power(F.Times(F.Plus(F.CN1, a), F.Plus(F.C1, a), F.Pi), F.CN1),
              F.Sqr(F.Cos(F.Times(F.C1D2, a, F.Pi))),
              F.HypergeometricPFQ(F.list(F.C1),
                  F.list(F.Plus(F.QQ(3L, 2L), F.Times(F.CN1D2, a)),
                      F.Plus(F.QQ(3L, 2L), F.Times(F.C1D2, a))),
                  F.Times(F.CN1, F.C1D4, F.Sqr(b)))),
          F.Times(F.C2, F.Power(F.Times(a, F.Pi), F.CN1),
              F.HypergeometricPFQ(F.list(F.C1),
                  F.list(F.Plus(F.C1, F.Times(F.CN1D2, a)), F.Plus(F.C1, F.Times(F.C1D2, a))),
                  F.Times(F.CN1, F.C1D4, F.Sqr(b))),
              F.Sqr(F.Sin(F.Times(F.C1D2, a, F.Pi)))));
    }

    // WeberE(a_,b_) :=
    // (2*b*Cos((a*Pi)/2)^2*HypergeometricPFQ({1},{3/2-a/2,3/2+a/2},-(b^2/4)))/((-1+a)*(1+a)*Pi)+(2*HypergeometricPFQ({1},{1-a/2,1+a/2},-(b^2/4))*Sin((a*Pi)/2)^2)/(a*Pi),
    // WeberE(a_,b_,c_) :=
    // -((c*Cos((a*Pi)/2)*Gamma(2+b)*HypergeometricPFQ({1+b/2,3/2+b/2},{3/2,3/2-a/2+b/2,3/2+a/2+b/2},-(c^2/4)))/(2*Gamma(3/2-a/2+b/2)*Gamma(3/2+a/2+b/2)))+(Gamma(1+b)*HypergeometricPFQ({1/2+b/2,1+b/2},{1/2,1-a/2+b/2,1+a/2+b/2},-(c^2/4))*Sin((a*Pi)/2))/(Gamma(1-a/2+b/2)*Gamma(1+a/2+b/2)),
    //
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr n = ast.arg1();

      if (ast.isAST2()) {
        // https://dlmf.nist.gov/11.10#vii
        final IExpr z = ast.arg2();
        return weber2(n, z, engine.isNumericMode()).eval(engine);
      }
      IExpr m = ast.arg2();
      IExpr z = ast.arg3();
      return weber3Numeric(n, m, z, engine.isNumericMode()).eval(engine);
    }

    private static @AllowNIL IExpr weber2Numeric(final IExpr n, final IExpr z, boolean numericMode) {
      if (numericMode) {
        if (n.isNumber() && z.isNumber()) {
          try {
            return functionExpand2(n, z);
            // return FunctionExpand.callMatcher(F.FunctionExpand(ast), ast, engine);

          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.WeberE, rex);
          }
        }
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr weber3Numeric(final IExpr n, IExpr m, IExpr z, boolean numericMode) {
      if (numericMode) {
        if (n.isNumber() && m.isNumber() && z.isNumber()) {
          try {
            return functionExpand3(n, m, z);
            // return FunctionExpand.callMatcher(F.FunctionExpand(ast), ast, engine);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.WeberE, rex);
          }
        }
      }

      return F.NIL;
    }

    private static @AllowNIL IExpr weber2(final IExpr n, final IExpr z, boolean numericMode) {
      if (n.isZero()) {
        if (z.isZero()) {
          return F.C0;
        }
        return F.Negate(F.StruveH(n, z));
      }
      if (z.isZero()) {
        // 1/2*n*Pi*Sinc(1/2*n*Pi)^2
        return F.Times(F.C1D2, n, F.Pi, F.Sqr(F.Sinc(F.Times(F.C1D2, n, F.Pi))));
      }

      int ni = n.toIntDefault();
      // not for an exact number z: N() of the difference below would lose the digits which the
      // two terms cancel, and the function itself is evaluated to the precision asked for
      if (F.isPresent(ni) && !z.isExactNumber()) {
        // https://dlmf.nist.gov/11.10#vi
        if (ni > 0) {
          // -StruveH(n,z)+Sum(Gamma(k+1/2)/((z/2)^(1+2*k-n)*Gamma(-k+n+1/2)),{k,0,Floor(1/2*(-1+n))})/Pi
          int maxK = (ni - 1) / 2;
          IExpr halfZ = F.C1D2.times(z);
          IExpr sum = F.sum(k -> {
            return F.Times(F.Gamma(F.Plus(k, F.C1D2)),
                F.Power(halfZ, F.Plus(F.CN1, F.Times(F.CN2, k), n)),
                F.Power(F.Gamma(F.Plus(F.Negate(k), n, F.C1D2)), F.CN1));
          }, 0, maxK);
          return F.Plus(F.Negate(F.StruveH(n, z)), F.Times(F.Power(F.Pi, F.CN1), sum));
        }
        if (ni < 0) {
          IExpr npos = F.ZZ(-ni);
          // -StruveH(n,z)+(-1)^(npos+1)/Pi*Sum(((z/2)^(n+2*k+1)*Gamma(-1/2-k+npos))/Gamma(k+3/2),{k,0,Ceiling(1/2*(-3+npos))})
          int maxK = IntMath.divide(-ni - 3, 2, RoundingMode.CEILING);
          IExpr sum = F.sum(
              k -> F.Times(F.Times(F.Power(F.Times(F.C1D2, z), F.Plus(n, F.Times(F.C2, k), F.C1)),
                  F.Power(F.Gamma(F.Plus(k, F.QQ(3L, 2L))), F.CN1),
                  F.Gamma(F.Plus(F.CN1D2, F.Negate(k), npos)))),
              0, maxK);
          return F.Plus(F.Negate(F.StruveH(n, z)),
              F.Times(F.Power(-1, F.Plus(npos, F.C1)), F.Power(F.Pi, F.CN1), sum));
        }
      }

      // if (numericMode) {
      // if (n.isNumber() && z.isNumber()) {
      // try {
      // return functionExpand2(n, z);
      // // return FunctionExpand.callMatcher(F.FunctionExpand(ast), ast, engine);
      //
      // } catch (RuntimeException rex) {
      // Errors.rethrowsInterruptException(rex);
      // return Errors.printMessage(S.WeberE, rex);
      // }
      // }
      // }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }

  }

  /**
   * <code>(Sqrt(Pi/2)*bessel(1/2*(1+2*n),z))/Sqrt(z)</code>, the spherical Bessel function of the
   * first or second kind written through <code>BesselJ</code> or <code>BesselY</code>.
   */
  private static IExpr sphericalViaBessel(IBuiltInSymbol bessel, IExpr n, IExpr z) {
    return F.Times(F.Sqrt(F.CPiHalf), F.Power(z, F.CN1D2),
        F.binaryAST2(bessel, F.Times(F.C1D2, F.Plus(F.C1, F.Times(F.C2, n))), z));
  }

  /**
   * <code>SphericalBesselJ(n, z)</code> or <code>SphericalBesselY(n, z)</code> for numbers in
   * numeric mode, from the Bessel function of the order <code>n+1/2</code> at machine precision or
   * the precision of the engine; {@link F#NIL} otherwise, or where that fails.
   */
  private static @AllowNIL IExpr sphericalBessel(IExpr n, IExpr z, boolean secondKind, EvalEngine engine) {
    if (!n.isNumber() || !z.isNumber() || z.isZero()
        || !(n.isInexactNumber() || z.isInexactNumber() || engine.isNumericMode())) {
      return F.NIL;
    }
    final boolean arbitrary = n.isArbitraryPrecisionNumber()
        || z.isArbitraryPrecisionNumber()
        || (engine.isArbitraryMode() && !n.isInexactNumber() && !z.isInexactNumber());
    if (n instanceof Num && z instanceof Num) {
      // a large machine argument: the expansion which keeps the phase
      final double x = ((Num) z).doubleValue();
      double[] hankel = BesselJY.hankel(((Num) n).doubleValue() + 0.5, x);
      if (hankel != null) {
        return F.num(Math.sqrt(Math.PI / 2.0 / x) * hankel[secondKind ? 1 : 0]);
      }
    }
    final int digits = WorkingPrecision.digits(arbitrary, engine);
    try {
      Apcomplex order = WorkingPrecision.apcomplex(n, digits);
      Apcomplex argument = WorkingPrecision.apcomplex(z, digits);
      Apcomplex value = secondKind ? ApcomplexBesselMath.sphericalBesselY(order, argument)
          : ApcomplexBesselMath.sphericalBesselJ(order, argument);
      boolean real = value.imag().signum() == 0 || (n.isReal() && z.isReal()
          && (z.isPositive() || ((IReal) n).isNumIntValue())
          && value.imag().scale() < value.real().scale() - digits + 4);
      return WorkingPrecision.toNumber(value, real, arbitrary);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }

  /**
   * The <code>k</code>-th zero of <code>BesselJ(n, x)</code> or <code>BesselY(n, x)</code> at the
   * precision of the engine: the machine precision zero, refined with Newton's method; or
   * {@link F#NIL}.
   */
  private static @AllowNIL IExpr besselZeroArbitrary(IExpr n, IExpr z, boolean secondKind,
      EvalEngine engine) {
    final int k = z.toIntDefault();
    if (k <= 0 || !engine.isArbitraryMode() || !n.isReal()) {
      return F.NIL;
    }
    try {
      double order = n.evalfNaN();
      double seed =
          secondKind ? BesselJS.besselYZero(order, k) : BesselJS.besselJZero(order, k);
      if (!Double.isFinite(seed)) {
        return F.NIL;
      }
      final int digits = (int) engine.getNumericPrecision();
      Apfloat nu = WorkingPrecision.apcomplex(n, digits + 20).real();
      return F.num(ApcomplexBesselMath.besselZero(nu, new Apfloat(seed), secondKind, digits));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private BesselFunctions() {}
}
