package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.external.apfloat.ApcomplexPolynomialMath;
import org.matheclipse.external.apfloat.ApcomplexThetaMath;
import org.matheclipse.external.apfloat.ApcomplexWeierstrassMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apfloat;
import java.util.function.Supplier;
import org.apfloat.Apcomplex;
import org.apfloat.ApfloatArithmeticException;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.Object2Expr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.expression.CMath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.EllipticFunctionsJS;
import org.matheclipse.core.numerics.functions.EllipticIntegralsJS;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import org.matheclipse.external.apfloat.ApcomplexEllipticMath;
import org.matheclipse.external.apfloat.ApfloatFunctions;

public class EllipticIntegrals {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.CarlsonRC.setEvaluator(new CarlsonRC());
      S.CarlsonRD.setEvaluator(new CarlsonRD());
      S.CarlsonRF.setEvaluator(new CarlsonRF());
      S.CarlsonRG.setEvaluator(new CarlsonRG());
      S.CarlsonRJ.setEvaluator(new CarlsonRJ());

      S.EllipticE.setEvaluator(new EllipticE());
      S.EllipticExp.setEvaluator(new EllipticExp());
      S.EllipticF.setEvaluator(new EllipticF());
      S.EllipticK.setEvaluator(new EllipticK());
      S.EllipticLog.setEvaluator(new EllipticLog());
      S.EllipticPi.setEvaluator(new EllipticPi());
      S.EllipticTheta.setEvaluator(new EllipticTheta());
      S.EllipticThetaPrime.setEvaluator(new EllipticThetaPrime());

      S.SiegelTheta.setEvaluator(new org.matheclipse.core.reflection.system.SiegelTheta());

      S.InverseWeierstrassP.setEvaluator(new InverseWeierstrassP());
      S.InverseJacobiCD.setEvaluator(new InverseJacobiCD());
      S.InverseJacobiCN.setEvaluator(new InverseJacobiCN());
      S.InverseJacobiDN.setEvaluator(new InverseJacobiDN());
      S.InverseJacobiSC.setEvaluator(new InverseJacobiSC());
      S.InverseJacobiSD.setEvaluator(new InverseJacobiSD());
      S.InverseJacobiSN.setEvaluator(new InverseJacobiSN());
      S.InverseJacobiCS.setEvaluator(new InverseJacobiReciprocal("CS"));
      S.InverseJacobiDC.setEvaluator(new InverseJacobiReciprocal("DC"));
      S.InverseJacobiDS.setEvaluator(new InverseJacobiReciprocal("DS"));
      S.InverseJacobiNC.setEvaluator(new InverseJacobiReciprocal("NC"));
      S.InverseJacobiND.setEvaluator(new InverseJacobiReciprocal("ND"));
      S.InverseJacobiNS.setEvaluator(new InverseJacobiReciprocal("NS"));
      S.JacobiAmplitude.setEvaluator(new JacobiAmplitude());
      S.JacobiCD.setEvaluator(new JacobiCD());
      S.JacobiCN.setEvaluator(new JacobiCN());
      S.JacobiDN.setEvaluator(new JacobiDN());
      S.JacobiSC.setEvaluator(new JacobiSC());
      S.JacobiSD.setEvaluator(new JacobiSD());
      S.JacobiSN.setEvaluator(new JacobiSN());
      S.JacobiCS.setEvaluator(new JacobiReciprocal("CS"));
      S.JacobiDC.setEvaluator(new JacobiReciprocal("DC"));
      S.JacobiDS.setEvaluator(new JacobiReciprocal("DS"));
      S.JacobiNC.setEvaluator(new JacobiReciprocal("NC"));
      S.JacobiND.setEvaluator(new JacobiReciprocal("ND"));
      S.JacobiNS.setEvaluator(new JacobiReciprocal("NS"));
      S.JacobiZeta.setEvaluator(new JacobiZeta());

      S.KleinInvariantJ.setEvaluator(new KleinInvariantJ());
      S.DedekindEta.setEvaluator(new NumericFunction1(ApcomplexThetaMath::dedekindEta, false));
      S.EllipticNomeQ.setEvaluator(new EllipticNomeQ());
      S.ModularLambda.setEvaluator(new NumericFunction1(ApcomplexThetaMath::modularLambda, false));
      S.RiemannSiegelZ.setEvaluator(new RiemannSiegelZ());

      S.WeierstrassHalfPeriods.setEvaluator(new WeierstrassHalfPeriods());
      S.WeierstrassInvariants.setEvaluator(new WeierstrassInvariants());
      S.WeierstrassP.setEvaluator(new WeierstrassP(false));
      S.WeierstrassPPrime.setEvaluator(new WeierstrassP(true));
      S.WeierstrassSigma.setEvaluator(new WeierstrassQuasiPeriodic(true));
      S.WeierstrassZeta.setEvaluator(new WeierstrassQuasiPeriodic(false));
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CarlsonRC(x, y)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Carlson RC function..
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carlson_symmetric_form">Wikipedia - Carlson
   * symmetric form</a>
   * </ul>
   */
  /**
   * The arguments of a Carlson symmetric integral in the current arbitrary precision and the guard
   * digits of {@link ArbitraryPrecision}; the value is rounded back by {@link #carlson}.
   *
   * @return <code>null</code> if an argument isn't a number
   */
  private static IExpr[] arbitraryArguments(EvalEngine engine, IExpr... args) {
    IExpr[] result = new IExpr[args.length];
    for (int i = 0; i < args.length; i++) {
      result[i] = engine.evalN(args[i],
          engine.getNumericPrecision() + ArbitraryPrecision.GUARD_DIGITS);
      if (!result[i].isNumber()) {
        return null;
      }
    }
    return result;
  }

  /**
   * The number of arguments which are zero. A machine number counts only if it is 0.0:
   * <code>isZero()</code> of a machine number has a tolerance.
   */
  private static int zeros(IExpr... args) {
    int count = 0;
    for (IExpr x : args) {
      if (x.isDoubleNumber()) {
        INumber number = (INumber) x;
        if (number.reDoubleValue() == 0.0 && number.imDoubleValue() == 0.0) {
          count++;
        }
      } else if (x.isZero()) {
        count++;
      }
    }
    return count;
  }

  /** A Carlson integral of three machine numbers. */
  @FunctionalInterface
  private interface DoubleCarlson {
    double apply(double x, double y, double z);
  }

  /** A Carlson integral of three complex machine numbers. */
  @FunctionalInterface
  private interface ComplexCarlson {
    Complex apply(Complex x, Complex y, Complex z);
  }

  /**
   * A Carlson integral in machine precision: with real arguments if all of them are real, and with
   * complex arguments otherwise or if a negative argument puts the real value on the branch cut.
   */
  private static IExpr carlsonDouble(IExpr x, IExpr y, IExpr z, DoubleCarlson real,
      ComplexCarlson complex) {
    double xd = x.evalfNaN();
    double yd = y.evalfNaN();
    double zd = z.evalfNaN();
    if (Double.isNaN(xd) || Double.isNaN(yd) || Double.isNaN(zd)) {
      return F.complexNum(complex.apply(x.evalfc(), y.evalfc(), z.evalfc()));
    }
    double value = real.apply(xd, yd, zd);
    if (Double.isNaN(value)) {
      // a negative argument is on the branch cut: the complex value of the integral
      return F.complexNum(complex.apply(new Complex(xd), new Complex(yd), new Complex(zd)));
    }
    return F.num(value);
  }

  private static class CarlsonRC extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr a = ast.arg1();
        IExpr b = ast.arg2();
        if (a.isReal() && b.isReal()) {
          // https://en.wikipedia.org/wiki/Carlson_symmetric_form#Special_cases
          IReal x = (IReal) a;
          IReal y = (IReal) b;
          if (x.isLT(y)) {
            if (x.divide(y).isPositive()) {
              // ArcCos( Sqrt(x/y) ) / Sqrt(y-x)
              return F.Times(F.ArcCos(F.Sqrt(F.Divide(x, y))), F.Power(F.Subtract(y, x), F.CN1D2));
            }
          } else if (x.isGT(y)) {
            if (x.divide(y).isPositive()) {
              // ArcCosh( Sqrt(x/y) ) / Sqrt(x-y)
              return F.Times(F.ArcCosh(F.Sqrt(F.Divide(x, y))), F.Power(F.Subtract(x, y), F.CN1D2));
            }
          }
        }
      }

      return F.NIL;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      IExpr y = ast.arg2();
      return carlsonRC(engine, x, y).eval(engine);
    }

    private static @AllowNIL IExpr carlsonRC(EvalEngine engine, IExpr x, IExpr y) {
      if (x.equals(y)) {
        final IExpr reCondition = S.LessEqual.of(engine, F.Re(x), F.C0);
        final IExpr imCondition = S.Equal.of(engine, F.Im(x), F.C0);
        if (reCondition.isTrue() && imCondition.isTrue()) {
          return F.CComplexInfinity;
        }
        if (reCondition.isFalse() || imCondition.isFalse()) {
          // 1 / Sqrt(x)
          return F.Power.of(engine, x, F.CN1D2);
        }
        return F.Piecewise(F.list(
            F.list(F.CComplexInfinity, F.And(F.LessEqual(F.Re(x), F.C0), F.Equal(F.Im(x), F.C0)))),
            F.Power(x, F.CN1D2));
      }
      if (y.isZero()) {
        return F.CComplexInfinity;
      }
      if (x.isDirectedInfinity() != y.isDirectedInfinity()) {
        return F.C0;
      }

      if (engine.isNumericMode()) {
        if (engine.isArbitraryMode()) {
          IExpr[] args = arbitraryArguments(engine, x, y);
          return args == null ? F.NIL
              : carlson(S.CarlsonRC, engine, () -> ArbitraryPrecision.rC(args[0], args[1],
                  ArbitraryPrecision.digits(engine)));
        }
        double xd = x.evalfNaN();
        double yd = y.evalfNaN();
        if (Double.isNaN(xd) || Double.isNaN(yd)) {
          Complex xc = x.evalfc();
          Complex yc = y.evalfc();
          return F.complexNum(EllipticIntegralsJS.carlsonRC(xc, yc));
        } else {
          double value = EllipticIntegralsJS.carlsonRC(xd, yd);
          if (Double.isNaN(value)) {
            // a negative argument is on the branch cut: the complex value of the integral
            return F.complexNum(EllipticIntegralsJS.carlsonRC(new Complex(xd), new Complex(yd)));
          }
          return F.num(value);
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
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CarlsonRD(x, y, z)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Carlson RD function.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carlson_symmetric_form">Wikipedia - Carlson
   * symmetric form</a>
   * </ul>
   */
  private static class CarlsonRD extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      IExpr y = ast.arg2();
      IExpr z = ast.arg3();
      return carlsonRD(x, y, z, engine).eval(engine);
    }

    private static @AllowNIL IExpr carlsonRD(IExpr x, IExpr y, IExpr z, EvalEngine engine) {
      if (zeros(z) == 1 || zeros(x, y) == 2) {
        // the integral diverges at its lower limit
        return F.CComplexInfinity;
      }
      if (x.equals(y) && y.equals(z)) {
        // x^(-3/2)
        return F.Power(x, F.CN3D2);
      }
      if (!engine.isNumericMode() && !(x.isNumber() && y.isNumber() && z.isNumber())) {
        // RD is symmetric in its first two arguments
        if (y.equals(z)) {
          return carlsonRDEqualLast(x, z);
        }
        if (x.equals(z)) {
          return carlsonRDEqualLast(y, z);
        }
      }
      if (engine.isArbitraryMode()) {
        IExpr[] args = arbitraryArguments(engine, x, y, z);
        return args == null ? F.NIL
            : carlson(S.CarlsonRD, engine,
                () -> ArbitraryPrecision.rD(args[0], args[1], args[2],
                    ArbitraryPrecision.digits(engine)));
      }
      if (engine.isDoubleMode()) {
        return carlsonDouble(x, y, z, EllipticIntegralsJS::carlsonRD,
            EllipticIntegralsJS::carlsonRD);
      }
      return F.NIL;
    }

    /**
     * <code>CarlsonRD(x, z, z)</code> with <code>CarlsonRF(x, z, z) == CarlsonRC(x, z)</code>:
     * <code>Piecewise({{z^(-3/2), x == z}}, 3*(Sqrt(x)/z - CarlsonRF(x, z, z))/(2*(x - z)))</code>.
     */
    private static IExpr carlsonRDEqualLast(IExpr x, IExpr z) {
      return F.Piecewise(F.list(F.list(F.Power(z, F.CN3D2), F.Equal(x, z))),
          F.Times(F.C3D2, F.Power(F.Subtract(x, z), F.CN1),
              F.Subtract(F.Divide(F.Sqrt(x), z), F.CarlsonRF(x, z, z))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CarlsonRF(x, y, z)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Carlson RF function.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carlson_symmetric_form">Wikipedia - Carlson
   * symmetric form</a>
   * </ul>
   */
  private static class CarlsonRF extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      IExpr y = ast.arg2();
      IExpr z = ast.arg3();
      return carlsonRF(x, y, z, engine).eval(engine);
    }

    private static @AllowNIL IExpr carlsonRF(IExpr x, IExpr y, IExpr z, EvalEngine engine) {
      if (x.equals(y) && x.equals(z)) {
        // 1 / Sqrt(x)
        return F.Power(x, F.CN1D2);
      }
      if (zeros(x, y, z) >= 2) {
        // the integral diverges at its lower limit
        return F.CComplexInfinity;
      }
      if (engine.isArbitraryMode()) {
        IExpr[] args = arbitraryArguments(engine, x, y, z);
        return args == null ? F.NIL
            : carlson(S.CarlsonRF, engine,
                () -> ArbitraryPrecision.rF(args[0], args[1], args[2],
                    ArbitraryPrecision.digits(engine)));
      }
      if (engine.isDoubleMode()) {
        return carlsonDouble(x, y, z, EllipticIntegralsJS::carlsonRF,
            EllipticIntegralsJS::carlsonRF);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CarlsonRG(x, y, z)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Carlson RG function.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carlson_symmetric_form">Wikipedia - Carlson
   * symmetric form</a>
   * </ul>
   */
  private static class CarlsonRG extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      IExpr y = ast.arg2();
      IExpr z = ast.arg3();
      return carlsonRG(x, y, z, engine).eval();
    }

    private static @AllowNIL IExpr carlsonRG(IExpr x, IExpr y, IExpr z, EvalEngine engine) {
      if (x.equals(y)) {
        if (x.equals(z)) {
          // Sqrt(x)
          return F.Sqrt(x);
        }
        if (x.isZero()) {
          // CarlsonRG(0,0,z) == Sqrt(z)/2, where the form below would be 0*ComplexInfinity
          return F.Times(F.C1D2, F.Sqrt(z));
        }
        // (1/2) * (Sqrt(z) + x*CarlsonRF(x,x,z))
        return F.Times(F.C1D2, F.Plus(F.Sqrt(z), F.Times(x, F.CarlsonRF(x, x, z))));
      }
      if (zeros(x, y, z) == 2) {
        // CarlsonRG(0,0,z) == Sqrt(z)/2 in every order of the arguments
        return F.Times(F.C1D2, F.Sqrt(zeros(x) == 0 ? x : zeros(y) == 0 ? y : z));
      }
      if (engine.isArbitraryMode()) {
        IExpr[] args = arbitraryArguments(engine, x, y, z);
        return args == null ? F.NIL
            : carlson(S.CarlsonRG, engine,
                () -> ArbitraryPrecision.rG(args[0], args[1], args[2],
                    ArbitraryPrecision.digits(engine)));
      }
      if (engine.isDoubleMode()) {
        try {
          return carlsonDouble(x, y, z, EllipticIntegralsJS::carlsonRG,
              EllipticIntegralsJS::carlsonRG);
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.CarlsonRG, rex);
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
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CarlsonRJ(x, y, z, p)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Carlson RJ function.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carlson_symmetric_form">Wikipedia - Carlson
   * symmetric form</a>
   * </ul>
   */
  private static class CarlsonRJ extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      IExpr y = ast.arg2();
      IExpr z = ast.arg3();
      IExpr p = ast.arg4();
      IExpr value = carlsonRJ(x, y, z, p, engine).eval(engine);
      if (value.isNumber() && !value.isReal() && p.isReal() && p.isNegative() && x.isReal()
          && y.isReal() && z.isReal() && !x.isNegative() && !y.isNegative() && !z.isNegative()) {
        // a pole on the path of integration: the Cauchy principal value is the real part of the
        // value which the integral is continued to
        return ((INumber) value).re();
      }
      return value;
    }

    private static @AllowNIL IExpr carlsonRJ(IExpr x, IExpr y, IExpr z, IExpr p, EvalEngine engine) {
      if (zeros(p) == 1 || zeros(x, y, z) >= 2) {
        // the integral diverges at its lower limit
        return F.CComplexInfinity;
      }
      if (engine.isArbitraryMode()) {
        IExpr[] args = arbitraryArguments(engine, x, y, z, p);
        return args == null ? F.NIL
            : carlson(S.CarlsonRJ, engine,
                () -> ArbitraryPrecision.rJ(args[0], args[1], args[2], args[3],
                    ArbitraryPrecision.digits(engine)));
      }
      if (engine.isDoubleMode()) {
        try {
          double xd = x.evalfNaN();
          double yd = y.evalfNaN();
          double zd = z.evalfNaN();
          double pd = p.evalfNaN();
          if (Double.isNaN(xd) || Double.isNaN(yd) || Double.isNaN(zd) || Double.isNaN(pd)) {
            Complex xc = x.evalfc();
            Complex yc = y.evalfc();
            Complex zc = z.evalfc();
            Complex pc = p.evalfc();
            return F.complexNum(EllipticIntegralsJS.carlsonRJ(xc, yc, zc, pc));
          } else {
            double value = EllipticIntegralsJS.carlsonRJ(xd, yd, zd, pd);
            if (Double.isNaN(value)) {
              // a negative argument is on the branch cut: the complex value of the integral
              return F.complexNum(EllipticIntegralsJS.carlsonRJ(new Complex(xd), new Complex(yd), new Complex(zd), new Complex(pd)));
            }
            return F.num(value);
          }
        } catch (ValidateException ve) {
          throw ve; // NOPMD
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.CarlsonRJ, rex);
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
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class EllipticE extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (ast.isAST2()) {
        return ellipticE2(z, ast, engine).eval(engine);
      }

      return ellipticE3(z).eval(engine);
    }

    private static @AllowNIL IExpr ellipticE3(IExpr z) {
      if (z.isZero()) {
        // Pi/2
        return F.CPiHalf;
      }
      if (z.isOne()) {
        return z;
      }
      if (z.isNumEqualRational(F.C1D2)) {
        // (Pi^2 + 2 Gamma(3/4)^4)/(4*Sqrt(Pi)*Gamma(3/4)^2)
        // CPD-OFF closed-form special values per function
        return F.Times(F.C1D4, F.Power(S.Pi, F.CN1D2), F.Power(F.Gamma(F.QQ(3L, 4L)), -2),
            F.Plus(F.Sqr(S.Pi), F.Times(F.C2, F.Power(F.Gamma(F.QQ(3L, 4L)), 4))));
      }
      if (z.isMinusOne()) {
      // CPD-ON
        // (Pi^2+2*Gamma(3/4)^4)/(2*Sqrt(2)*Sqrt(Pi)*Gamma(3/4)^2)
        // CPD-OFF closed-form special values per function
        return F.Times(F.C1D2, F.C1DSqrt2, F.Power(S.Pi, F.CN1D2),
            F.Power(F.Gamma(F.QQ(3L, 4L)), -2),
            F.Plus(F.Sqr(S.Pi), F.Times(F.C2, F.Power(F.Gamma(F.QQ(3L, 4L)), 4))));
      }
      // CPD-ON

      if (z.isInfinity() || z.isNegativeInfinity() || z.isComplexInfinity()) {
        return F.CComplexInfinity;
      }
      if (z.isInterval()) {
        return IntervalSym.ellipticE((IAST) z);
      }
      if (z.isIntervalData()) {
        return IntervalDataSym.ellipticE((IAST) z);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr ellipticE2(IExpr z, IAST ast, EvalEngine engine) {
      IExpr m = ast.arg2();
      if (m.isZero()) {
        return z;
      }
      if (z.isZero()) {
        return z;
      }
      if (m.isOne()) {
        // Abs(Re(z)) <= Pi/2
        if (engine.evalLessEqual(F.Abs(F.Re(z)), F.CPiHalf)) {
          return F.Sin(z);
        }
      }
      if (m.isInfinity() || m.isNegativeInfinity()) {
        return F.CComplexInfinity;
      }
      if (z.equals(F.CPiHalf)) {
        // EllipticE(Pi/2, m) = EllipticE(m)
        return F.EllipticE(m);
      // CPD-OFF closed-form special values per function
      }
      // CPD-ON
      IRational halfTurns = z == S.Pi ? F.C2
          : z.isTimes() && z.argSize() == 2 && z.second() == S.Pi && z.first().isRational()
              ? ((IRational) z.first()).multiply(F.C2).normalize()
              : null;
      if (halfTurns != null && halfTurns.isInteger()) {
        // EllipticE(k*Pi/2, m) = k*EllipticE(m) /; IntegerQ(k)
        return F.Times(halfTurns, F.EllipticE(m));
      }
      // CPD-OFF closed-form special values per function

      if (engine.isDoubleMode() && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            Complex zc = z.evalfc();
            Complex mc = m.evalfc();
            // CPD-ON
            return F.complexNum(EllipticIntegralsJS.ellipticE(zc, mc));
          } else {
            if (mDouble > 1.0) {
              // beyond m == 1 the integrand has a branch point inside the interval: the
              // arbitrary precision routine follows it, at machine precision
              try {
                final int digits = (int) ParserConfig.MACHINE_PRECISION + 1;
                Apcomplex value =
                    ApcomplexEllipticMath.ellipticE(WorkingPrecision.apcomplex(z, digits),
                        WorkingPrecision.apcomplex(m, digits));
                final double sin = Math.sin(zDouble);
                if (Math.abs(zDouble) < Math.PI / 2.0 && mDouble * sin * sin < 1.0) {
                  // the integrand is real up to z
                  return F.num(value.real().doubleValue());
                }
                return F.complexNum(value.real().doubleValue(), value.imag().doubleValue());
              } catch (ArithmeticException | ApfloatRuntimeException ex) {
                Errors.rethrowsInterruptException(ex);
              }
            }
            return machineValue(EllipticIntegralsJS.ellipticE(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.EllipticE, rex);
          return F.NIL;
        }
      }
      if (engine.isArbitraryMode() && z.isNumber() && m.isNumber()) {
        return arbitraryPrecision(S.EllipticE, engine,
            () -> ArbitraryPrecision.ellipticE(z, m, engine));
      }

      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        // EllipticE(-z,m) = -EllipticE(z,m)
        return F.Negate(F.EllipticE(negExpr, m));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        try {
          return z.ellipticE();
        } catch (ApfloatArithmeticException aae) {
          // a number which is not exactly one, but was rounded to it: the computation goes through
          // EllipticK, which is infinite there, where EllipticE itself is continuous with the
          // value 1
          return F.num(new org.apfloat.Apfloat(1L, engine.getNumericPrecision()));
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class EllipticExp extends AbstractFunctionEvaluator implements IFunctionExpand {

    /**
     * The Weierstrass invariants <code>{g2,g3}</code> of the curve
     * <code>y^2 == x^3+a*x^2+b*x</code>, which is brought into the form
     * <code>Y^2 == 4*X^3-g2*X-g3</code> by <code>X == x+a/3</code> and <code>Y == 2*y</code>.
     *
     * @param a
     * @param b
     */
    private static IAST invariants(IExpr a, IExpr b) {
      return F.list(//
          // g2 == 4/3*(a^2-3*b)
          F.Times(F.QQ(4, 3), F.Subtract(F.Sqr(a), F.Times(F.C3, b))), //
          // g3 == 4/27*(9*a*b-2*a^3)
          F.Times(F.QQ(4, 27), F.Subtract(F.Times(F.C9, a, b), F.Times(F.C2, F.Power(a, F.C3)))));
    }

    /**
     * The point <code>{x,y}</code> of the curve <code>y^2 == x^3+a*x^2+b*x</code> expressed by the
     * Weierstrass functions of its invariants:
     * <code>{-a/3+WeierstrassP(u,{g2,g3}), WeierstrassPPrime(u,{g2,g3})/2}</code>.
     *
     * @param u
     * @param a
     * @param invariants the <code>{g2,g3}</code> of {@link #invariants(IExpr, IExpr)}
     */
    private static IAST weierstrassForm(IExpr u, IExpr a, IAST invariants) {
      return F.list(//
          F.Subtract(F.binaryAST2(S.WeierstrassP, u, invariants), F.Divide(a, F.C3)), //
          F.Divide(F.binaryAST2(S.WeierstrassPPrime, u, invariants), F.C2));
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.arg2().isList2()) {
        IExpr u = ast.arg1();
        IAST list = (IAST) ast.arg2();
        IExpr a = list.arg1();
        IExpr invariants = engine.evaluate(invariants(a, list.arg2()));
        if (invariants.isList2()) {
          IAST inv = (IAST) invariants;
          IAST parameters = weierstrassJacobiParameters(inv.arg1(), inv.arg2());
          if (parameters.isPresent()) {
            // FunctionExpand() only descends one level into the returned expression, so expand the
            // Weierstrass functions here instead of leaving them to a second FunctionExpand() call
            return F.list(//
                F.Subtract(weierstrassPJacobi(u, parameters), F.Divide(a, F.C3)), //
                F.Divide(weierstrassPPrimeJacobi(u, parameters), F.C2));
          }
          return weierstrassForm(u, a, inv);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr u = ast.arg1();
      if (!ast.arg2().isList2()) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg2();
      IExpr a = list.arg1();
      IExpr b = list.arg2();
      if (u.isZero()) {
        // the point at infinity of the curve y^2 == x^3+a*x^2+b*x
        return F.list(F.CComplexInfinity, F.CComplexInfinity);
      }
      IExpr temp = engine.evaluate(weierstrassForm(u, a, invariants(a, b)));
      if (temp.isList2() && isConcrete(temp)) {
        IAST point = (IAST) temp;
        return F.list(//
            F.chopExpr(point.arg1(), Config.DEFAULT_CHOP_DELTA), //
            F.chopExpr(point.arg2(), Config.DEFAULT_CHOP_DELTA));
      }
      return F.NIL;
    }

    /**
     * <code>true</code> if the Weierstrass functions of
     * {@link #weierstrassForm(IExpr, IExpr, IAST)} were reduced to a value. Returning the unreduced
     * form would replace <code>EllipticExp</code> by two special functions which are no simpler,
     * and returning <code>Indeterminate</code> would hide that no value is known.
     *
     * @param expr the evaluated result of {@link #weierstrassForm(IExpr, IExpr, IAST)}
     */
    private static boolean isConcrete(IExpr expr) {
      return expr.isFree(S.WeierstrassP, true) //
          && expr.isFree(S.WeierstrassPPrime, true) //
          && expr.isFree(S.Indeterminate, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }
  }

  private static class EllipticF extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();

      return ellipticF(z, m, engine).eval(engine);
    }

    private static @AllowNIL IExpr ellipticF(IExpr z, IExpr m, EvalEngine engine) {
      if (z.isZero() || m.isInfinity() || m.isNegativeInfinity()) {
        return F.C0;
      }
      if (m.isZero()) {
        return z;
      }
      if (z.equals(F.CPiHalf)) {
        // EllipticF(Pi/2, m) = EllipticK(m)
        return F.EllipticK(m);
      }
      if (z.isTimes() && z.second() == S.Pi && z.first().isRational()) {
        IRational k = ((IRational) z.first()).multiply(F.C2).normalize();
        if (k.isInteger()) {
          // EllipticF(k*Pi/2, m) = k*EllipticK(m) /; IntegerQ(k)
          return F.Times(k, F.EllipticK(m));
        }
      }
      if (m.isOne()) {
        // Abs(Re(z)) <= Pi/2
        IExpr temp = engine.evaluate(F.Abs(F.Re(z)));
        if (temp.lessEqual(F.CPiHalf).isTrue()) {
          // Log(Sec(z) + Tan(z))
          return F.Log(F.Plus(F.Sec(z), F.Tan(z)));
        }
        if (temp.greater(F.CPiHalf).isTrue()) {
          // if (S.Greater.ofQ(engine, temp, F.CPiHalf)) {
          return F.CComplexInfinity;
        }
      // CPD-OFF closed-form special values per function
      }

      if (engine.isDoubleMode() && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            Complex zc = z.evalfc();
            Complex mc = m.evalfc();
            // CPD-ON
            Complex ellipticF = EllipticIntegralsJS.ellipticF(zc, mc);
            if (F.isZero(ellipticF.getImaginary())) {
              return F.num(ellipticF.getReal());
            }
            return F.complexNum(ellipticF);
          } else {
            return machineValue(EllipticIntegralsJS.ellipticF(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.EllipticF, rex);
        }
      }
      if (engine.isArbitraryMode() && z.isNumber() && m.isNumber()) {
        return arbitraryPrecision(S.EllipticF, engine,
            () -> ArbitraryPrecision.ellipticF(z, m, engine));
      }

      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        // EllipticF(-z,m) = -EllipticF(z,m)
        return F.Negate(F.EllipticF(negExpr, m));
      }

      // test EllipticF(zz+k*Pi,m)
      IAST parts = AbstractFunctionEvaluator.getPeriodicParts(z, S.Pi);
      if (parts.isPresent()) {
        IExpr k = parts.arg2();
        if (k.isInteger()) {
          // EllipticF(zz,m)+2*k*EllipticK(m)
          IExpr zz = parts.arg1();
          return F.Plus(F.EllipticF(zz, m), F.Times(F.C2, k, F.EllipticK(m)));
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


  /**
   * The incomplete elliptic integrals in arbitrary precision, from their Carlson symmetric forms.
   * {@link EllipticIntegralsJS} evaluates the same forms in machine precision.
   *
   * <p>
   * The arguments are taken with {@link #GUARD_DIGITS} more digits and the result is rounded to the
   * requested precision at the end. The integrals themselves are those of
   * {@link ApcomplexEllipticMath}, which reduces the amplitude to the principal strip, changes the
   * parameter where the Carlson terms would cancel, and works with guard digits of its own.
   */
  private static final class ArbitraryPrecision {

    static final int GUARD_DIGITS = WorkingPrecision.GUARD_DIGITS;

    private ArbitraryPrecision() {}

    /** the precision of the evaluation, the requested one and the guard digits */
    static int digits(EvalEngine engine) {
      return (int) engine.getNumericPrecision() + GUARD_DIGITS;
    }

    /** <code>expr</code> with the guard digits */
    private static IExpr n(IExpr expr, EvalEngine engine) {
      return engine.evalN(expr, engine.getNumericPrecision() + GUARD_DIGITS);
    }

    /**
     * The number with the guard digits, as apfloat takes it, or <code>null</code> if the expression
     * is not a number.
     */
    private static Apcomplex apcomplex(IExpr expr, EvalEngine engine) {
      IExpr value = n(expr, engine);
      return value instanceof INumber ? ((INumber) value).apcomplexValue() : null;
    }

    /** The value rounded to the requested precision, real if its imaginary part is zero. */
    private static IExpr result(Apcomplex value, EvalEngine engine) {
      return WorkingPrecision.round(value, engine.getNumericPrecision());
    }

    /**
     * One of the integrals of {@link ApcomplexEllipticMath}, which reports a pole of the integral
     * with an exception: <code>EllipticF(2, 1)</code>, or an amplitude past <code>Pi/2</code> at
     * <code>m == 1</code>.
     */
    private static IExpr evaluate(Supplier<Apcomplex> integral, EvalEngine engine) {
      try {
        return result(integral.get(), engine);
      } catch (ApfloatArithmeticException aae) {
        return F.CComplexInfinity;
      }
    }

    /**
     * One of Carlson's symmetric integrals of {@link ApcomplexEllipticMath}, whose duplication
     * algorithms run until the truncation error is below the requested precision. (The generic
     * field versions of hipparchus' <code>CarlsonEllipticIntegral</code> stop after 16 duplication
     * steps, which bounds their accuracy to about 45 digits and loses the last digits at lower
     * precisions too.) An integral which diverges is reported by apfloat with an exception.
     *
     * @param digits the number of digits of the arguments, {@link #GUARD_DIGITS} more than the
     *        result shows
     */
    private static IExpr carlson(Supplier<Apcomplex> integral, int digits) {
      Apcomplex value;
      try {
        value = integral.get();
      } catch (ApfloatArithmeticException aae) {
        return F.CComplexInfinity;
      }
      return WorkingPrecision.round(value, Math.max(digits - GUARD_DIGITS, 1));
    }

    /** <code>CarlsonRF(x,y,z)</code> */
    static IExpr rF(IExpr x, IExpr y, IExpr z, int digits) {
      return carlson(() -> ApcomplexEllipticMath.carlsonRF(WorkingPrecision.apcomplex(x, digits),
          WorkingPrecision.apcomplex(y, digits), WorkingPrecision.apcomplex(z, digits)), digits);
    }

    /**
     * <code>CarlsonRC(x,y) == CarlsonRF(x,y,y)</code>, the Cauchy principal value for a negative
     * real <code>y</code>
     */
    static IExpr rC(IExpr x, IExpr y, int digits) {
      return carlson(() -> ApcomplexEllipticMath.carlsonRC(WorkingPrecision.apcomplex(x, digits),
          WorkingPrecision.apcomplex(y, digits)), digits);
    }

    /** <code>CarlsonRD(x,y,z) == CarlsonRJ(x,y,z,z)</code> */
    static IExpr rD(IExpr x, IExpr y, IExpr z, int digits) {
      return carlson(() -> ApcomplexEllipticMath.carlsonRD(WorkingPrecision.apcomplex(x, digits),
          WorkingPrecision.apcomplex(y, digits), WorkingPrecision.apcomplex(z, digits)), digits);
    }

    /** <code>CarlsonRJ(x,y,z,p)</code> */
    static IExpr rJ(IExpr x, IExpr y, IExpr z, IExpr p, int digits) {
      return carlson(() -> ApcomplexEllipticMath.carlsonRJ(WorkingPrecision.apcomplex(x, digits),
          WorkingPrecision.apcomplex(y, digits), WorkingPrecision.apcomplex(z, digits),
          WorkingPrecision.apcomplex(p, digits)), digits);
    }

    /** <code>CarlsonRG(x,y,z)</code> */
    static IExpr rG(IExpr x, IExpr y, IExpr z, int digits) {
      return carlson(() -> ApcomplexEllipticMath.carlsonRG(WorkingPrecision.apcomplex(x, digits),
          WorkingPrecision.apcomplex(y, digits), WorkingPrecision.apcomplex(z, digits)), digits);
    }

    static @AllowNIL IExpr ellipticF(IExpr phi, IExpr m, EvalEngine engine) {
      Apcomplex phiValue = apcomplex(phi, engine);
      Apcomplex mValue = apcomplex(m, engine);
      if (phiValue == null || mValue == null) {
        return F.NIL;
      }
      return evaluate(() -> ApcomplexEllipticMath.ellipticF(phiValue, mValue), engine);
    }

    static @AllowNIL IExpr ellipticE(IExpr phi, IExpr m, EvalEngine engine) {
      Apcomplex phiValue = apcomplex(phi, engine);
      Apcomplex mValue = apcomplex(m, engine);
      if (phiValue == null || mValue == null) {
        return F.NIL;
      }
      return evaluate(() -> ApcomplexEllipticMath.ellipticE(phiValue, mValue), engine);
    }

    static @AllowNIL IExpr ellipticPi(IExpr nParameter, IExpr phi, IExpr m, EvalEngine engine) {
      Apcomplex nValue = apcomplex(nParameter, engine);
      Apcomplex phiValue = apcomplex(phi, engine);
      Apcomplex mValue = apcomplex(m, engine);
      if (nValue == null || phiValue == null || mValue == null) {
        return F.NIL;
      }
      return evaluate(() -> ApcomplexEllipticMath.ellipticPi(nValue, phiValue, mValue), engine);
    }

    /** the complete integral <code>EllipticPi(n,m)</code> */
    static @AllowNIL IExpr ellipticPi(IExpr nParameter, IExpr m, EvalEngine engine) {
      Apcomplex nValue = apcomplex(nParameter, engine);
      Apcomplex mValue = apcomplex(m, engine);
      if (nValue == null || mValue == null) {
        return F.NIL;
      }
      return evaluate(() -> ApcomplexEllipticMath.ellipticPi(nValue, mValue), engine);
    }
  }

  /**
   * A Carlson symmetric integral of {@link #arbitraryArguments}, rounded to the requested precision.
   */
  private static @AllowNIL IExpr carlson(ISymbol symbol, EvalEngine engine, Supplier<IExpr> evaluation) {
    IExpr value = arbitraryPrecision(symbol, engine, evaluation);
    return value.isPresent() ? engine.evalN(value, engine.getNumericPrecision()) : F.NIL;
  }

  /**
   * Evaluate one of the arbitrary precision forms, printing a message instead of throwing if the
   * evaluation fails.
   */
  private static @AllowNIL IExpr arbitraryPrecision(ISymbol symbol, EvalEngine engine,
      Supplier<IExpr> evaluation) {
    try {
      return evaluation.get();
    } catch (ValidateException ve) {
      throw ve;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(symbol, rex);
      return F.NIL;
    }
  }

  /**
   * <code>EllipticPi(n,phi,m)</code> with a real characteristic <code>n &gt; 1</code> has a pole on
   * the path of integration. For real <code>phi</code> and <code>m*Sin(phi)^2 &lt;= 1</code> the
   * rest of the integrand is real, so the Cauchy principal value is the real part of the complex
   * value the Carlson form continues to.
   *
   * @param value the complex value of <code>EllipticPi(n,phi,m)</code>
   * @param phi the amplitude or <code>Pi/2</code> for the complete integral
   */
  private static IExpr ellipticPiPrincipalValue(IExpr value, IExpr n, IExpr phi, IExpr m,
      EvalEngine engine) {
    if (value.isNumber() && n.isReal() && phi.isReal() && m.isReal()
        && ((IReal) n).isGT(F.C1)) {
      IExpr bound = engine.evaluate(F.Times(m, F.Sqr(F.Sin(phi))));
      if (bound.isReal() && !((IReal) bound).isGT(F.C1)) {
        return value.re();
      }
    }
    return value;
  }

  /**
   * The real part of a complex number whose imaginary part is 0, the number itself otherwise:
   * <code>(I*a)^2</code> leaves <code>-a^2-0.0*I</code>, and that zero must not choose a side of a
   * branch cut where a real argument gets the principal value.
   */
  /**
   * The machine number for the value of a function which is real at real arguments, computed in
   * complex numbers: its imaginary part of rounding noise is dropped. A larger imaginary part
   * shows a failure of the routine, and the complex value is kept so that it stays visible.
   */
  private static IExpr realMachineValue(Complex value) {
    double re = value.getReal();
    if (Math.abs(value.getImaginary()) <= 1.0e-10 * Math.max(Math.abs(re), 1.0)) {
      return F.num(re);
    }
    return F.complexNum(value);
  }

  /** A machine number, real if the imaginary part is <code>0</code>. */
  private static IExpr machineNumber(Apcomplex w) {
    if (w.imag().signum() == 0) {
      return F.num(w.real().doubleValue());
    }
    return F.complexNum(w.real().doubleValue(), w.imag().doubleValue());
  }

  private static IExpr realIfZeroImaginary(IExpr x) {
    if (x instanceof ComplexNum) {
      if (((ComplexNum) x).getImaginaryPart() == 0.0) {
        return x.re();
      }
    } else if (x instanceof ApcomplexNum) {
      if (((ApcomplexNum) x).apcomplexValue().imag().signum() == 0) {
        return x.re();
      }
    }
    return x;
  }

  private static class EllipticK extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr m = ast.arg1();
      return ellipticK(m).eval(engine);
    }

    private static @AllowNIL IExpr ellipticK(IExpr m) {
      if (m.isInfinity() || m.isNegativeInfinity() || m.isDirectedInfinity(F.CI)
          || m.isDirectedInfinity(F.CNI)) {
        return F.C0;
      }
      if (m.isZero()) {
        return F.CPiHalf;
      }
      if (m.isOne()) {
        return F.CComplexInfinity;
      }
      if (m.isMinusOne()) {
        // Gamma(1/4)^2/(4*Sqrt(2*Pi))
        return F.Times(F.C1D4, F.C1DSqrt2, F.Power(S.Pi, F.CN1D2), F.Sqr(F.Gamma(F.C1D4)));
      }
      if (m.isNumEqualRational(F.C1D2)) {
        // (8 Pi^(3/2))/Gamma(-(1/4))^2
        return F.Times(F.C8, F.Power(S.Pi, F.QQ(3L, 2L)), F.Power(F.Gamma(F.CN1D4), -2));
      }
      if (m.isInterval()) {
        return IntervalSym.ellipticK((IAST) m);
      }
      if (m.isIntervalData()) {
        return IntervalDataSym.ellipticK((IAST) m);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.isAST1()) {
        IInexactNumber m = (IInexactNumber) ast.arg1();
        IExpr temp = ellipticK(m);
        if (temp.isPresent()) {
          return temp.eval(engine);
        }
        try {
          return m.ellipticK();
        } catch (ApfloatArithmeticException aae) {
          // The pole at m == 1, for a number which is not exactly one but was rounded to it:
          // N(EllipticK(1-10^-30), 20). The exception used to leave the evaluation as it was.
          return F.CComplexInfinity;
        }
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

  private static class EllipticLog extends AbstractFunctionEvaluator implements IFunctionExpand {

    /**
     * The elliptic logarithm of the point <code>{x,y}</code> of the curve
     * <code>y^2 == x^3+a*x^2+b*x</code> as the Carlson symmetric form
     * <code>-CarlsonRF(x, x-r1, x-r2)</code>, where <code>r1,r2</code> are the roots of
     * <code>t^2+a*t+b</code>. The sign is the one of the principal square root
     * <code>y == Sqrt(x^3+a*x^2+b*x)</code>.
     *
     * @param x the <code>x</code> coordinate of the point
     * @param a
     * @param b
     */
    private static IExpr carlsonForm(IExpr x, IExpr a, IExpr b) {
      // d == Sqrt(a^2-4*b)
      IExpr d = F.Sqrt(F.Subtract(F.Sqr(a), F.Times(F.C4, b)));
      return F.Negate(F.CarlsonRF(x, //
          // x-r1 == x+(a+d)/2
          F.Plus(x, F.Times(F.C1D2, F.Plus(a, d))), //
          // x-r2 == x+(a-d)/2
          F.Plus(x, F.Times(F.C1D2, F.Subtract(a, d)))));
    }

    /**
     * The sign of the square root <code>Sqrt(x^3+a*x^2+b*x)</code> which is selected by the
     * <code>y</code> coordinate of the point <code>{x,y}</code>.
     *
     * @return <code>1</code> for the principal square root, <code>-1</code> for its negation and
     *         <code>0</code> if <code>{x,y}</code> isn't recognized as a point of the curve
     *         <code>y^2 == x^3+a*x^2+b*x</code>
     */
    private static int principalSqrtSign(IExpr x, IExpr y, IExpr a, IExpr b, EvalEngine engine) {
      // Sqrt(x^3+a*x^2+b*x)
      IExpr sqrt =
          engine.evaluate(F.Sqrt(F.Plus(F.Power(x, F.C3), F.Times(a, F.Sqr(x)), F.Times(b, x))));
      if (sqrt.isZero()) {
        // {x,y} is a point of order 2, both signs give the same half period
        return y.isZero() ? 1 : 0;
      }
      int sign = compare(y, sqrt, engine);
      if (sign == 0) {
        // FunctionExpand() rewrites the y coordinate before it calls
        // functionExpand(IAST, EvalEngine), so compare the same normal form of both square roots
        sign = compare(F.FunctionExpand(y), F.FunctionExpand(sqrt), engine);
      }
      return sign;
    }

    /**
     * Compare the <code>y</code> coordinate of a point with the principal square root
     * <code>Sqrt(x^3+a*x^2+b*x)</code>.
     *
     * @return <code>1</code> if both are equal, <code>-1</code> if they are negatives of each other
     *         and <code>0</code> if that can't be decided
     */
    private static int compare(IExpr y, IExpr sqrt, EvalEngine engine) {
      // compare the quotient, because the coordinates of a point can be large
      IExpr quotient = engine.evaluate(F.Divide(y, sqrt));
      if (isZero(F.Subtract(quotient, F.C1), engine)) {
        return 1;
      }
      if (isZero(F.Plus(quotient, F.C1), engine)) {
        return -1;
      }
      return 0;
    }

    private static boolean isZero(IExpr expr, EvalEngine engine) {
      return F.chopExpr(engine.evaluate(expr), Config.DEFAULT_CHOP_DELTA).isZero();
    }

    /**
     * Evaluate {@link #carlsonForm(IExpr, IExpr, IExpr)} numerically. The <code>CarlsonRF</code>
     * evaluator itself is restricted to {@link EvalEngine#isDoubleMode()}, but like for
     * <code>EllipticExp</code> the numeric mode isn't necessarily set here.
     *
     * @return {@link F#NIL} if the arguments of the Carlson symmetric form aren't inexact numbers
     */
    private static @AllowNIL IExpr numericCarlsonForm(IExpr x, IExpr a, IExpr b, EvalEngine engine) {
      // d == Sqrt(a^2-4*b)
      IExpr d = engine.evaluate(F.Sqrt(F.Subtract(F.Sqr(a), F.Times(F.C4, b))));
      IExpr y = engine.evaluate(F.Plus(x, F.Times(F.C1D2, F.Plus(a, d))));
      IExpr z = engine.evaluate(F.Plus(x, F.Times(F.C1D2, F.Subtract(a, d))));
      if (x.isNumber() && y.isNumber() && z.isNumber() //
          && (engine.isDoubleMode() || x.isInexactNumber() || y.isInexactNumber()
              || z.isInexactNumber())) {
        try {
          return F.complexNum(
              EllipticIntegralsJS.carlsonRF(x.evalfc(), y.evalfc(), z.evalfc()).negate());
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.EllipticLog, rex);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList2() && ast.arg2().isList2()) {
        IAST point = (IAST) ast.arg1();
        IAST list = (IAST) ast.arg2();
        int sign = principalSqrtSign(point.arg1(), point.arg2(), list.arg1(), list.arg2(), engine);
        if (sign != 0) {
          IExpr carlsonForm = carlsonForm(point.arg1(), list.arg1(), list.arg2());
          return sign < 0 ? carlsonForm.negate() : carlsonForm;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList2() || !ast.arg2().isList2()) {
        return F.NIL;
      }
      IAST point = (IAST) ast.arg1();
      IExpr x = point.arg1();
      IExpr y = point.arg2();
      IAST list = (IAST) ast.arg2();
      IExpr a = list.arg1();
      IExpr b = list.arg2();
      if (x.isComplexInfinity() && y.isComplexInfinity()) {
        // the point at infinity is the neutral element of the group law of the curve
        // y^2 == x^3+a*x^2+b*x
        return F.C0;
      }
      if (a.isZero() && b.isZero()) {
        if (x.isZero() && y.isZero()) {
          // the singular point of the curve y^2 == x^3
          return F.NIL;
        }
        IExpr onCurve = engine.evaluate(F.Subtract(F.Sqr(y), F.Power(x, F.C3)));
        if (onCurve.isNumber() && !isZero(onCurve, engine)) {
          // {x,y} isn't a point of the curve y^2 == x^3
          return F.NIL;
        }
        // invert the rational parameterization EllipticExp(u,{0,0}) == {1/u^2,-1/u^3}
        return F.Divide(F.Negate(x), y);
      }
      int sign = principalSqrtSign(x, y, a, b, engine);
      if (sign == 0) {
        return F.NIL;
      }
      IExpr logarithm = numericCarlsonForm(x, a, b, engine);
      if (logarithm.isPresent()) {
        return F.chopExpr(sign < 0 ? logarithm.negate() : logarithm, Config.DEFAULT_CHOP_DELTA);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }
  }

  /**
   *
   *
   * <pre>
   * EllipticPi(n, m)
   * </pre>
   *
   * <p>
   * or
   *
   * <pre>
   * EllipticPi(n, m, z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the complete elliptic integral of the third kind.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href=
   * "https://en.wikipedia.org/wiki/Elliptic_integral#Complete_elliptic_integral_of_the_third_kind">Wikipedia
   * - Elliptic integral - Complete elliptic integral of the third kind</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; EllipticPi(n,Pi/2,x)
   * EllipticPi(n,x)
   * </pre>
   */
  private static class EllipticPi extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr n = realIfZeroImaginary(ast.arg1());

      if (ast.isAST3()) {
        IExpr z = realIfZeroImaginary(ast.arg2());
        IExpr m = realIfZeroImaginary(ast.arg3());
        return ellipticPi3(n, z, m, engine).eval(engine);
      }
      IExpr m = realIfZeroImaginary(ast.arg2());
      return ellipticPi2(n, m, engine).eval(engine);
    }

    private static @AllowNIL IExpr ellipticPi2(IExpr n, IExpr m, EvalEngine engine) {
      final boolean doubleMode = engine.isDoubleMode();
      if (n.isZero()) {
        return F.EllipticK(m);
      }
      if (n.isOne()) {
        return F.CComplexInfinity;
      }
      if (n.isDirectedInfinity() || m.isDirectedInfinity()) {
        // the integrand vanishes as 1/n and as 1/Sqrt(m)
        return F.C0;
      }
      if (m.isZero()) {
        // Pi/(2*Sqrt(1-n))
        return F.Times(F.C1D2, F.Power(F.Plus(F.C1, F.Negate(n)), F.CN1D2), S.Pi);
      }
      if (m.isOne()) {
        // -(Infinity/Sign(n-1))
        return F.Times(F.oo, F.Power(F.Sign(F.Plus(F.C1, F.Negate(n))), -1));
      }
      if (n.equals(m)) {
        // EllipticE(n)/(1 - n)
        return F.Times(F.Power(F.Plus(F.C1, F.Negate(n)), -1), F.EllipticE(n));
      }

      if ((doubleMode || engine.isArbitraryMode()) && n.isReal() && ((IReal) n).isGT(F.C1)
          && m.isNumber() && !m.isReal()) {
        // a real characteristic above 1 puts a pole on the path of integration: the Cauchy
        // principal value, EllipticK(m) - EllipticPi(m/n, m), also for a complex parameter
        return F.Subtract(F.EllipticK(m), F.EllipticPi(F.Divide(m, n), m));
      }
      if (doubleMode) {
        try {
          double nDouble = n.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(nDouble) || Double.isNaN(mDouble)) {
            Complex nc = n.evalfc();
            Complex mc = m.evalfc();
            return machineValue(EllipticIntegralsJS.ellipticPi(nc, new Complex(Math.PI / 2.0), mc));
          } else {
            return ellipticPiPrincipalValue(
                machineValue(EllipticIntegralsJS.ellipticPi(nDouble, Math.PI / 2.0, mDouble)), n,
                F.num(Math.PI / 2.0), m, engine);
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.EllipticPi, rex);
          return F.NIL;
        }
      }
      if (engine.isArbitraryMode() && n.isNumber() && m.isNumber()) {
        final IExpr piHalf = engine.evalN(F.CPiHalf, engine.getNumericPrecision());
        return arbitraryPrecision(S.EllipticPi, engine, () -> ellipticPiPrincipalValue(
            ArbitraryPrecision.ellipticPi(n, m, engine), n, piHalf, m, engine));
      }

      // if (n.isReal() && m.isReal()) {
      // try {
      // return F.complexNum(EllipticIntegralsJS.ellipticPi(n.evalDouble(), Math.PI / 2,
      // m.evalDouble()));
      // } catch (RuntimeException rte) {
      // return engine.printMessage("EllipticPi: " + rte.getMessage());
      // }
      // } else if (n.isNumeric() && m.isNumeric()) {
      // try {
      // return F.complexNum(EllipticIntegralsJS.ellipticPi(n.evalComplex(), new Complex(Math.PI /
      // 2.0),
      // m.evalComplex()));
      // } catch (RuntimeException rte) {
      // return engine.printMessage("EllipticPi: " + rte.getMessage());
      // }
      // }
      return F.NIL;
    }

    /**
     * <code>EllipticPi(n, z, m)</code> for <code>n == 1</code> and <code>n == m</code> by elliptic
     * integrals of the first and second kind, for exact real <code>z</code> between
     * <code>-Pi/2</code> and <code>Pi/2</code> and no singularity of the integrand before
     * <code>z</code>.
     */
    private static @AllowNIL IExpr ellipticPiSpecial(IExpr n, IExpr z, IExpr m, EvalEngine engine) {
      if (!(n.isOne() || n.equals(m)) || !m.isRational() || !z.isNumericFunction(true)
          || !z.isRealResult() || !engine.evaluate(F.Less(F.Abs(z), F.CPiHalf)).isTrue()) {
        return F.NIL;
      }
      final IExpr sin = F.Sin(z);
      final IExpr radicand = F.Subtract(F.C1, F.Times(m, F.Sqr(sin)));
      if (!engine.evaluate(F.Greater(radicand, F.C0)).isTrue()) {
        return F.NIL;
      }
      final IExpr sqrt = F.Sqrt(radicand);
      if (!n.isOne()) {
        // (EllipticE(z,n) - n*Cos(z)*Sin(z)/Sqrt(1-n*Sin(z)^2))/(1-n)
        return F.Divide(F.Subtract(F.EllipticE(z, n), F.Divide(F.Times(n, F.Cos(z), sin), sqrt)),
            F.Subtract(F.C1, n));
      }
      if (m.isOne()) {
        // 1/2*(Log(Sec(z)*(1+Sin(z))) + Sec(z)*Tan(z))
        return F.Times(F.C1D2, F.Plus(F.Log(F.Times(F.Sec(z), F.Plus(F.C1, sin))),
            F.Times(F.Sec(z), F.Tan(z))));
      }
      if (m.isZero()) {
        return F.Tan(z);
      }
      // EllipticF(z,m) + (Sqrt(1-m*Sin(z)^2)*Tan(z) - EllipticE(z,m))/(1-m)
      return F.Plus(F.EllipticF(z, m), F.Divide(
          F.Subtract(F.Times(sqrt, F.Tan(z)), F.EllipticE(z, m)), F.Subtract(F.C1, m)));
    }

    private static @AllowNIL IExpr ellipticPi3(IExpr n, IExpr z, final IExpr m, EvalEngine engine) {
      if (engine.isDoubleMode() && z.isNumber() && n.isNumber() && m.isNumber()) {
        try {
          double nDouble = n.evalfNaN();
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(nDouble) || Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            Complex nc = n.evalfc();
            Complex zc = z.evalfc();
            Complex mc = m.evalfc();
            Complex ellipticPi = EllipticIntegralsJS.ellipticPi(nc, zc, mc);
            if (F.isZero(ellipticPi.getImaginary())) {
              return F.num(ellipticPi.getReal());
            }
            return F.complexNum(ellipticPi);
          } else {
            Complex ellipticPi = EllipticIntegralsJS.ellipticPi(nDouble, zDouble, mDouble);
            if (ellipticPi.isInfinite()) {
              return F.CComplexInfinity;
            }
            return ellipticPiPrincipalValue(machineValue(ellipticPi), n, z, m, engine);
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.EllipticPi, rex);
          return F.NIL;
        }
      }
      if (engine.isArbitraryMode() && z.isNumber() && n.isNumber() && m.isNumber()) {
        return arbitraryPrecision(S.EllipticPi, engine,
            () -> ellipticPiPrincipalValue(ArbitraryPrecision.ellipticPi(n, z, m, engine), n,
                engine.evalN(z, engine.getNumericPrecision()), m, engine));
      }
      if (n.isOne() && z.isRealResult() && !m.isOne()) {
        // the integrand 1/(Cos(t)^2*Sqrt(1-m*Sin(t)^2)) has a pole at Pi/2 which is not integrable
        IExpr beyond = engine.evaluate(F.GreaterEqual(F.Abs(z), F.CPiHalf));
        if (beyond.isTrue()) {
          return F.CComplexInfinity;
        }
      }
      if (z.equals(F.CPiHalf)) {
        if (n.isZero()) {
          // EllipticPi(0,Pi/2,z) = EllipticK(z)
          return F.EllipticK(m);
        }
        if (n.equals(m)) {
          // EllipticPi(n,Pi/2,n) = EllipticE(n)/(1-n)
          return F.Times(F.Power(F.Plus(F.C1, F.Negate(n)), -1), F.EllipticE(n));
        }
        return F.EllipticPi(n, m);
      }
      if (n.isZero()) {
        return F.EllipticF(z, m);
      }
      IExpr elementary = ellipticPiSpecial(n, z, m, engine);
      if (elementary.isPresent()) {
        return elementary;
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        // EllipticPi(n,-z,m) = -EllipticPi(n,z,m)
        return F.Negate(F.EllipticPi(n, negExpr, m));
      }
      return F.NIL;
    }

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

  /** Whether the numbers <code>z</code> and <code>q</code> ask for arbitrary precision. */
  private static boolean isArbitraryTheta(IExpr z, IExpr q, EvalEngine engine) {
    return z.isArbitraryPrecisionNumber() || q.isArbitraryPrecisionNumber()
        || (engine.isArbitraryMode() && !z.isInexactNumber() && !q.isInexactNumber());
  }

  /**
   * <code>EllipticThetaPrime(a, z, q)</code> is the derivative of <code>EllipticTheta(a, z, q)</code>
   * with respect to <code>z</code>, and <code>EllipticThetaPrime(a, q)</code> its value at
   * <code>z=0</code>.
   */
  private static class EllipticThetaPrime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      int a = ast.arg1().toIntDefault();
      IExpr z = ast.isAST3() ? ast.arg2() : F.C0;
      IExpr q = ast.last();
      if (a < 1 || a > 4 || !z.isNumber() || !q.isNumber()
          || !(z.isInexactNumber() || q.isInexactNumber() || engine.isNumericMode())) {
        return F.NIL;
      }
      if (q.isZero()) {
        return F.C0;
      }
      final boolean arbitrary = isArbitraryTheta(z, q, engine);
      final int digits = WorkingPrecision.digits(arbitrary, engine);
      try {
        Apcomplex value = ApcomplexThetaMath.ellipticThetaPrime(a,
            WorkingPrecision.apcomplex(z, digits), WorkingPrecision.apcomplex(q, digits));
        return WorkingPrecision.toNumber(value, value.imag().signum() == 0, arbitrary);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static class EllipticTheta extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      int a = n.toIntDefault();
      if (ast.isAST3()) {
        IExpr x = ast.arg2();
        IExpr m = ast.arg3();
        IExpr series = thetaSeries(a, x, m, engine);
        if (series.isPresent()) {
          return series;
        }
        return ellipticTheta3(a, x, m, engine).eval(engine);
      }

      IExpr m = ast.arg2();
      IExpr series = thetaSeries(a, F.C0, m, engine);
      if (series.isPresent()) {
        return series;
      }
      return ellipticTheta2(a, m, engine.isDoubleMode()).eval(engine);
    }

    /**
     * The theta function of numbers in numeric mode from its series, summed with the digits which
     * it cancels for a nome next to the unit circle, at machine precision or the precision of the
     * engine; {@link F#NIL} otherwise, or where that fails.
     */
    private static @AllowNIL IExpr thetaSeries(int a, IExpr z, IExpr q, EvalEngine engine) {
      if (a < 1 || a > 4 || !z.isNumber() || !q.isNumber() || q.isZero()
          || !(z.isInexactNumber() || q.isInexactNumber() || engine.isNumericMode())) {
        return F.NIL;
      }
      final boolean arbitrary = isArbitraryTheta(z, q, engine);
      final int digits = WorkingPrecision.digits(arbitrary, engine, z, q);
      try {
        Apcomplex argument = WorkingPrecision.apcomplex(z, digits);
        Apcomplex value = ApcomplexThetaMath.ellipticTheta(a, argument,
            WorkingPrecision.apcomplex(q, digits));
        return WorkingPrecision.toNumber(value, value.imag().signum() == 0, arbitrary);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return F.NIL;
      }
    }

    private static @AllowNIL IExpr ellipticTheta2(int a, IExpr m, boolean doubleMode) {
      if (a >= 1 && a <= 4) {
        if (m.isZero()) {
          switch (a) {
            case 1:
            case 2:
              return F.C0;
            case 3:
            case 4:
              return F.C1;
          }
        }
        if (doubleMode && m.isNumber()) {
          if (m.isReal()) {
            try {
              return F.complexNum(EllipticFunctionsJS.jacobiTheta(a, 0.0, m.evalfNaN()));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              Errors.printMessage(S.EllipticTheta, rex);
            }
          } else if (m.isInexactNumber()) {
            try {
              return F.complexNum(EllipticFunctionsJS.jacobiTheta(a,
                  org.hipparchus.complex.Complex.ZERO, m.evalfc()));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              Errors.printMessage(S.EllipticTheta, rex);
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * <code>EllipticTheta(1, k*Pi, q)</code> is <code>0</code> for an integer <code>k</code> and a
     * nome inside the unit disk; for a symbolic nome only <code>EllipticTheta(1, 0, q)</code> is
     * known to be <code>0</code>. A number outside the unit disk leaves it unevaluated.
     */
    private static @AllowNIL IExpr theta1AtPiMultiple(IExpr x, IExpr q, EvalEngine engine) {
      IExpr k = x.isZero() ? F.C0 : engine.evaluate(F.Times(x, F.Power(S.Pi, F.CN1)));
      if (!k.isInteger()) {
        return F.NIL;
      }
      if (q.isNumber()) {
        return engine.evalTrue(F.Less(F.Abs(q), F.C1)) ? F.C0 : F.NIL;
      }
      if (x.isZero() && !q.isNumericFunction(true)) {
        return F.C0;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr ellipticTheta3(int a, IExpr x, IExpr m, EvalEngine engine) {
      if (a >= 1 && a <= 4) {
        if (m.isZero()) {
          switch (a) {
            case 1:
            case 2:
              return F.C0;
            case 3:
            case 4:
              return F.C1;
          }
        } else if (a == 1) {
          IExpr zero = theta1AtPiMultiple(x, m, engine);
          if (zero.isPresent()) {
            return zero;
          }
        }
        if (engine.isDoubleMode() && x.isNumber() && m.isNumber()) {
          if (x.isReal() && m.isReal()) {
            try {
              return F.complexNum(EllipticFunctionsJS.jacobiTheta(a, x.evalfNaN(), m.evalfNaN()));
            } catch (ValidateException ve) {
              throw ve;
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              Errors.printMessage(S.EllipticTheta, rex);
            }
          } else if (x.isInexactNumber() && m.isInexactNumber()) {
            try {
              return F.complexNum(EllipticFunctionsJS.jacobiTheta(a, x.evalfc(), m.evalfc()));
            } catch (ValidateException ve) {
              throw ve;
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              Errors.printMessage(S.EllipticTheta, rex);
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NHOLDFIRST, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   * <code>InverseWeierstrassP(u, {g2, g3})</code> - so far only the value at infinity of the
   * degenerate case <code>g2 == g3 == 0</code>, where <code>WeierstrassP(z) == 1/z^2</code> never
   * takes the value <code>0</code>.
   */
  private static class InverseWeierstrassP extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr u = ast.arg1();
      IExpr invariants = ast.arg2();
      if (u.isZero() && invariants.isList2() && invariants.first().isZero()
          && invariants.second().isZero()) {
        return F.CComplexInfinity;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  // private static class InverseWeierstrassP extends AbstractFunctionEvaluator {
  //
  // @Override
  // public IExpr evaluate(IAST ast, EvalEngine engine) {
  // IExpr u = ast.arg1();
  // if (ast.arg2().isVector() == 2) {
  // IAST list = (IAST) ast.arg2();
  // IExpr g2 = list.arg1();
  // IExpr g3 = list.arg2();
  // if (u.isNumeric() && g2.isNumeric() && g3.isNumeric()) {
  // try {
  // return F.complexNum(
  // EllipticFunctionsJS.inverseWeierstrassP(u.evalComplex(), g2.evalComplex(), g3.evalComplex()));
  // } catch (RuntimeException rte) {
  // return engine.printMessage("InverseWeierstrassP: " + rte.getMessage());
  // }
  // }
  // }
  //
  // return F.NIL;
  // }
  //
  // @Override
  // public int[] expectedArgSize() {
  // return IOFunctions.ARGS_2_2;
  // }
  //
  // @Override
  // public void setUp(final ISymbol newSymbol) {
  // newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
  // super.setUp(newSymbol);
  // }
  // }


  private static class InverseJacobiCD extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiCD(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiCD(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.ArcCos(z);
      }
      if (z.isZero()) {
        return F.EllipticK(m);
      }
      if (z.isOne()) {
        return F.C0;
      }
      if (m.isInfinity() || m.isNegativeInfinity()) {
        return F.C0;
      }
      return inverseJacobiNumeric("CD", z, m, engine);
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

  private static class InverseJacobiCN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiCN(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiCN(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.ArcCos(z);
      }
      if (m.isOne()) {
        return F.ArcSech(z);
      }
      if (z.isMinusOne()) {
        return F.Times(F.C2, F.EllipticK(m));
      }
      if (z.isZero()) {
        return F.EllipticK(m);
      }
      if (z.isOne()) {
        return F.C0;
      }
      if (m.isInfinity() || m.isNegativeInfinity()) {
        return F.C0;
      }
      return inverseJacobiNumeric("CN", z, m, engine);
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

  private static class InverseJacobiDN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiDN(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiDN(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isOne()) {
        return F.ArcSech(z);
      }
      if (z.isOne()) {
        return F.C0;
      }
      if (m.isInfinity() || m.isNegativeInfinity()) {
        return F.C0;
      }
      return inverseJacobiNumeric("DN", z, m, engine);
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

  private static class InverseJacobiSC extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiSC(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiSC(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.ArcTan(z);
      }
      if (m.isOne()) {
        return F.ArcSinh(z);
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (z.isImaginaryUnit()) {
        return F.Times(F.CI, F.EllipticK(F.Subtract(F.C1, m)));
      }
      if (z.isNegativeImaginaryUnit()) {
        return F.Times(F.CNI, F.EllipticK(F.Subtract(F.C1, m)));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return F.Negate(F.InverseJacobiSC(negExpr, m));
      }
      return inverseJacobiNumeric("SC", z, m, engine);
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

  private static class InverseJacobiSD extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiSD(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiSD(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.ArcSin(z);
      }
      if (m.isOne()) {
        return F.ArcSinh(z);
      }
      if (z.isZero() || z.isInfinity() || z.isNegativeInfinity()) {
        return F.C0;
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return F.Negate(F.InverseJacobiSD(negExpr, m));
      }
      return inverseJacobiNumeric("SD", z, m, engine);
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

  private static class InverseJacobiSN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return inverseJacobiSN(z, m, engine).eval(engine);
    }

    private static IExpr inverseJacobiSN(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.ArcSin(z);
      }
      if (m.isOne()) {
        return F.ArcTanh(z);
      }
      if (z.isMinusOne()) {
        return F.Negate(F.EllipticK(m));
      }
      if (z.isZero() || z.isInfinity() || z.isNegativeInfinity() || m.isInfinity()) {
        // sn(u|m) oscillates ever faster for m -> Infinity
        return F.C0;
      }
      if (z.isOne()) {
        return F.EllipticK(m);
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return F.Negate(F.InverseJacobiSN(negExpr, m));
      }
      return inverseJacobiNumeric("SN", z, m, engine);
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
   *
   *
   * <pre>
   * <code>JacobiAmplitude(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the amplitude <code>am(x, m)</code> for Jacobian elliptic function.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.16">NIST - Jacobi’s Amplitude (am) Function</a>
   * </ul>
   */
  private static class JacobiAmplitude extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      if (isArbitrary(z, m, engine) && !m.isOne()) {
        final int digits = (int) engine.getNumericPrecision();
        try {
          if (z.isReal() && m.isReal()) {
            return F.num(ApcomplexThetaMath.jacobiAmplitude(
                WorkingPrecision.apcomplex(z, digits).real(),
                WorkingPrecision.apcomplex(m, digits).real()));
          }
          return WorkingPrecision.round(ApcomplexThetaMath.jacobiAmplitude(
              WorkingPrecision.apcomplex(z, digits), WorkingPrecision.apcomplex(m, digits)),
              digits);
        } catch (ArithmeticException | ApfloatRuntimeException ex) {
          Errors.rethrowsInterruptException(ex);
          return F.NIL;
        }
      }
      return jacobiAmplitude(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiAmplitude(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        return z;
      }
      if (m.isOne()) {
        // return F.Plus(F.CNPiHalf, F.Times(2, F.ArcTan(F.Power(S.E, z))));
        return F.Gudermannian(z);
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (F.EllipticK(m).equals(z)) {
        return F.CPiHalf;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          if (z.isReal() && m.isReal()) {
            // real for a real argument and parameter
            return realMachineValue(
                EllipticFunctionsJS.jacobiAmplitude(z.evalfNaN(), m.evalfNaN()));
          }
          return F.complexNum(EllipticFunctionsJS.jacobiAmplitude(z.evalfc(), m.evalfc()));
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.JacobiAmplitude, rex);
        }
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
      if (negExpr.isPresent()) {
        return F.Negate(F.JacobiAmplitude(negExpr, m));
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
   *
   *
   * <pre>
   * <code>JacobiCD(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>cd(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiCD(10.0,1/3)
   * -0.945268
   * </code>
   * </pre>
   */
  /**
   * A function of one number which has no symbolic evaluation: its value at machine precision or
   * at the precision of the engine by one routine.
   */
  private static final class EllipticNomeQ extends NumericFunction1 {
    EllipticNomeQ() {
      super(ApcomplexThetaMath::ellipticNomeQ, true);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final IExpr m = ast.arg1();
      if (m.isZero() || m.isOne()) {
        // the nome vanishes with the parameter, and is 1 for the parameter 1
        return m;
      }
      if (m.equals(F.C1D2)) {
        return F.Exp(F.Negate(S.Pi));
      }
      if (m.isMinusOne() && !m.isInexactNumber()) {
        // EllipticNomeQ(m/(m-1)) == -EllipticNomeQ(m)
        return F.Negate(F.Exp(F.Negate(S.Pi)));
      }
      if (m.isRational() && F.C1.lessThan(m).isTrue() && !engine.isNumericMode()) {
        // E^(-Pi*EllipticK(1-m)/EllipticK(m))
        return F.Exp(F.Times(F.CN1, F.Pi, F.EllipticK(F.Subtract(F.C1, m)),
            F.Power(F.EllipticK(m), F.CN1)));
      }
      return super.evaluate(ast, engine);
    }
  }

  private static class NumericFunction1 extends AbstractFunctionEvaluator {
    private final java.util.function.BiFunction<Apcomplex, Integer, Apcomplex> function;
    private final boolean realResult;

    /** @param realResult whether a real argument gives a real result */
    NumericFunction1(java.util.function.UnaryOperator<Apcomplex> function, boolean realResult) {
      this((z, digits) -> function.apply(z), realResult);
    }

    /**
     * @param function a function of the argument and the digits of the result, for a function with
     *        an inexact value at the exact <code>0</code>
     * @param realResult whether a real argument gives a real result
     */
    NumericFunction1(java.util.function.BiFunction<Apcomplex, Integer, Apcomplex> function,
        boolean realResult) {
      this.function = function;
      this.realResult = realResult;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (!z.isNumber()) {
        return F.NIL;
      }
      final boolean arbitrary = z.isArbitraryPrecisionNumber()
          || (engine.isArbitraryMode() && !z.isInexactNumber());
      if (!arbitrary && !z.isInexactNumber() && !engine.isDoubleMode()) {
        return F.NIL;
      }
      final int digits = WorkingPrecision.digits(arbitrary, engine);
      try {
        Apcomplex value = function.apply(WorkingPrecision.apcomplex(z, digits), digits);
        final boolean real = value.imag().signum() == 0 || (realResult && z.isReal());
        return WorkingPrecision.toNumber(value, real, arbitrary);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return F.NIL;
      }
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

  /** The Riemann-Siegel function <code>Exp(I*RiemannSiegelTheta(t))*Zeta(1/2+I*t)</code>. */
  private static final class RiemannSiegelZ extends NumericFunction1 {
    RiemannSiegelZ() {
      super((t, digits) -> ApfloatFunctions.riemannSiegelZ(t, digits), true);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr t = ast.arg1();
      if (t.isExactNumber() && t.isZero()) {
        // RiemannSiegelTheta(0) == 0
        return F.Zeta(F.C1D2);
      }
      return super.evaluate(ast, engine);
    }
  }

  /**
   * The machine number of an integral of real machine numbers: real if the imaginary part is
   * zero, so that <code>EllipticF(0.33, 0.2)</code> has no <code>0.0*I</code>.
   */
  private static IExpr machineValue(Complex value) {
    return value.getImaginary() == 0.0 ? F.num(value.getReal()) : F.complexNum(value);
  }

  /** Whether two numbers are evaluated numerically: one is inexact or the engine is numeric. */
  private static boolean numericPair(IExpr a, IExpr b, EvalEngine engine) {
    return (a.isInexactNumber() || b.isInexactNumber() || engine.isNumericMode()) && a.isNumber()
        && b.isNumber();
  }

  /** Whether two numbers are evaluated with the precision of the engine. */
  private static boolean isArbitrary(IExpr z, IExpr m, EvalEngine engine) {
    if (!z.isNumber() || !m.isNumber()) {
      return false;
    }
    return z.isArbitraryPrecisionNumber() || m.isArbitraryPrecisionNumber()
        || (engine.isArbitraryMode() && !z.isInexactNumber() && !m.isInexactNumber());
  }

  /**
   * An inverse Jacobi elliptic function of numbers, from the symmetric integral of the first kind:
   * at machine precision and at the precision of the engine by the same routine, so that both
   * take the same value on the branch cuts - the limit from the side which the inverse
   * trigonometric and hyperbolic functions take, which these functions are for <code>m == 0</code>
   * and <code>m == 1</code>.
   *
   * @param kind the two letters of the function: the numerator and the denominator among
   *        <code>S, C, D, N</code>
   * @return {@link F#NIL} if the arguments are not inexact numbers, or the integral diverges
   */
  private static @AllowNIL IExpr inverseJacobiNumeric(String kind, IExpr z, IExpr m, EvalEngine engine) {
    if (!z.isNumber() || !m.isNumber() || z.isZero() || m.isZero() || m.isOne()) {
      return F.NIL;
    }
    final boolean arbitrary = isArbitrary(z, m, engine);
    if (!arbitrary && !engine.isDoubleMode()) {
      return F.NIL;
    }
    final int digits = WorkingPrecision.digits(arbitrary, engine);
    try {
      Apcomplex value = ApcomplexThetaMath.inverseJacobi(Character.toLowerCase(kind.charAt(0)),
          Character.toLowerCase(kind.charAt(1)), WorkingPrecision.apcomplex(z, digits),
          WorkingPrecision.apcomplex(m, digits));
      return WorkingPrecision.toNumber(value, value.imag().signum() == 0, arbitrary);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }

  /**
   * <code>JacobiCS, JacobiDC, JacobiDS, JacobiNC, JacobiND, JacobiNS</code>: the reciprocals of
   * <code>JacobiSC, JacobiCD, JacobiSD, JacobiCN, JacobiDN, JacobiSN</code>.
   */
  private static class JacobiReciprocal extends AbstractFunctionEvaluator {
    /** The two letters of the function: the numerator and the denominator. */
    private final String kind;

    JacobiReciprocal(String kind) {
      this.kind = kind;
    }

    /** The function with the two letters exchanged. */
    private IAST reciprocal(IExpr z, IExpr m) {
      switch (kind) {
        case "CS":
          return F.JacobiSC(z, m);
        case "DC":
          return F.JacobiCD(z, m);
        case "DS":
          return F.JacobiSD(z, m);
        case "NC":
          return F.JacobiCN(z, m);
        case "ND":
          return F.JacobiDN(z, m);
        default:
          return F.JacobiSN(z, m);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary(kind, z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity(kind, ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      if (z.isZero()) {
        // sn(0) == 0, cn(0) == dn(0) == 1
        return kind.charAt(1) == 'S' ? F.CComplexInfinity : F.C1;
      }
      if (m.isZero()) {
        // sn == Sin, cn == Cos, dn == 1
        switch (kind) {
          case "CS":
            return F.Cot(z);
          case "DS":
          case "NS":
            return F.Csc(z);
          case "ND":
            return F.C1;
          default:
            return F.Sec(z);
        }
      }
      if (m.isOne()) {
        // sn == Tanh, cn == dn == Sech
        switch (kind) {
          case "CS":
          case "DS":
            return F.Csch(z);
          case "NS":
            return F.Coth(z);
          case "DC":
            return F.C1;
          default:
            return F.Cosh(z);
        }
      }
      if (engine.isDoubleMode() && z.isNumber() && m.isNumber()) {
        IExpr value = engine.evaluate(reciprocal(z, m));
        if (value.isNumber()) {
          return value.isZero() ? F.CComplexInfinity : value.inverse();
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

  /**
   * <code>InverseJacobiCS, InverseJacobiDC, InverseJacobiDS, InverseJacobiNC, InverseJacobiND,
   * InverseJacobiNS</code>: the inverse of a reciprocal function at <code>z</code> is the inverse of
   * the function itself at <code>1/z</code>, as <code>ArcCsc(z)</code> is
   * <code>ArcSin(1/z)</code>.
   */
  private static class InverseJacobiReciprocal extends AbstractFunctionEvaluator {
    /** The two letters of the function: the numerator and the denominator. */
    private final String kind;

    InverseJacobiReciprocal(String kind) {
      this.kind = kind;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      if (m.isInfinity() && kind.equals("NC")) {
        // cn(u|m) oscillates ever faster for m -> Infinity
        return F.C0;
      }
      if (m.isZero()) {
        // sn == Sin, cn == Cos; nd == 1 has no inverse
        switch (kind) {
          case "CS":
            return F.ArcCot(z);
          case "DS":
          case "NS":
            return F.ArcCsc(z);
          case "DC":
          case "NC":
            return F.ArcSec(z);
          default:
            return F.NIL;
        }
      }
      if (m.isOne()) {
        // sn == Tanh, cn == dn == Sech; dc == 1 has no inverse
        switch (kind) {
          case "CS":
          case "DS":
            return F.ArcCsch(z);
          case "NS":
            return F.ArcCoth(z);
          case "NC":
          case "ND":
            return F.ArcCosh(z);
          default:
            return F.NIL;
        }
      }
      if (kind.charAt(1) == 'S') {
        if (kind.equals("NS")) {
          // sn(K) == 1
          if (z.isOne()) {
            return F.EllipticK(m);
          }
          if (z.isMinusOne()) {
            return F.Negate(F.EllipticK(m));
          }
        }
        // an odd function, as the function which it inverts is
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
        if (negExpr.isPresent()) {
          return F.Negate(F.binaryAST2(ast.head(), negExpr, m));
        }
      } else if (z.isOne()) {
        // cn(0) == dn(0) == 1
        return F.C0;
      }
      return inverseJacobiNumeric(kind, z, m, engine);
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
   * A Jacobi elliptic function of arbitrary precision numbers, as a quotient of theta functions;
   * {@link F#NIL} for machine numbers, which have their own routines, or where the series fails.
   *
   * @param kind the two letters of the function: the numerator and the denominator among
   *        <code>S, C, D, N</code>
   */
  /**
   * The function at <code>-z</code>, negated for an odd function, if <code>z</code> has a negative
   * sign such as <code>-x</code> or <code>-1+x^2</code>; otherwise {@link F#NIL}. The functions
   * with exactly one <code>s</code> in their name are odd in <code>z</code>, the others even.
   */
  private static @AllowNIL IExpr jacobiParity(String kind, IAST ast, IExpr z) {
    if (z.isInexactNumber()) {
      return F.NIL;
    }
    IExpr negZ = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
    if (negZ.isPresent()) {
      IAST flipped = ast.setAtCopy(1, negZ);
      boolean odd = (kind.charAt(0) == 'S') != (kind.charAt(1) == 'S');
      return odd ? F.Negate(flipped) : flipped;
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr jacobiArbitrary(String kind, IExpr z, IExpr m, EvalEngine engine) {
    if (!z.isNumber() || !m.isNumber() || z.isZero() || m.isZero() || m.isOne()) {
      return F.NIL;
    }
    if (!isArbitrary(z, m, engine)) {
      return F.NIL;
    }
    final int digits = (int) engine.getNumericPrecision();
    try {
      Apcomplex[] functions =
          ApcomplexThetaMath.jacobi(WorkingPrecision.apcomplex(z, digits),
              WorkingPrecision.apcomplex(m, digits));
      Apcomplex value = ApfloatFunctions.jacobiPart(kind.charAt(0), functions)
          .divide(ApfloatFunctions.jacobiPart(kind.charAt(1), functions));
      // real for a real argument and a real parameter
      if (value.imag().signum() == 0 || (z.isReal() && m.isReal())) {
        return F.num(value.real());
      }
      return F.complexNum(value);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }

  private static class JacobiCD extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary("CD", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("CD", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiCD(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiCD(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        return F.Cos(z);
      }
      if (m.isOne() || z.isZero()) {
        return F.C1;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiCD(z.evalfc(), m.evalfc()));
          } else {
            return F.num(EllipticFunctionsJS.jacobiCD(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiCD, rex);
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

  /**
   *
   *
   * <pre>
   * <code>JacobiCN(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>cn(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiCN(10.0,1/3)
   * -0.92107
   * </code>
   * </pre>
   */
  private static class JacobiCN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary("CN", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("CN", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiCN(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiCN(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        return F.Cos(z);
      // CPD-OFF closed-form special values per function
      }
      if (m.isOne()) {
        return F.Sech(z);
      }
      if (z.isZero()) {
        return F.C1;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiCN(z.evalfc(), m.evalfc()));
            // CPD-ON
          } else {
            return F.num(EllipticFunctionsJS.jacobiCN(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiCN, rex);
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

  /**
   *
   *
   * <pre>
   * <code>JacobiDN(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>dn(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiDN(10.0,1/3)
   * 0.974401
   * </code>
   * </pre>
   */
  private static class JacobiDN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary("DN", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("DN", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiDN(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiDN(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        return F.C1;
      // CPD-OFF closed-form special values per function
      }
      if (m.isOne()) {
        return F.Sech(z);
      }
      if (z.isZero()) {
        return F.C1;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiDN(z.evalfc(), m.evalfc()));
            // CPD-ON
          } else {
            return F.num(EllipticFunctionsJS.jacobiDN(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiDN, rex);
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

  /**
   *
   *
   * <pre>
   * <code>JacobiSC(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>sc(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiSC(10.0,1/3)
   * -0.422766
   * </code>
   * </pre>
   */
  private static class JacobiSC extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr quarterPeriod = atHalfOfPeriod(z, m, engine);
      if (quarterPeriod.isPresent()) {
        return quarterPeriod;
      }
      IExpr arbitrary = jacobiArbitrary("SC", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("SC", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiSC(z, m, engine.isDoubleMode()).eval(engine);
    }

    /**
     * The values at <code>EllipticK(m)/2</code> and <code>I*EllipticK(1-m)/2</code>, the halves of
     * the quarter periods.
     */
    private static @AllowNIL IExpr atHalfOfPeriod(IExpr z, IExpr m, EvalEngine engine) {
      if (!z.isTimes() || z.argSize() != 2 || !z.second().isAST(S.EllipticK, 2)) {
        return F.NIL;
      }
      final IExpr parameter = z.second().first();
      if (z.first().equals(F.C1D2)) {
        // 1/(1-m)^(1/4)
        return parameter.equals(m) ? F.Power(F.Subtract(F.C1, m), F.CN1D4) : F.NIL;
      }
      if (z.first().equals(F.CID2) && parameter.isPlus() && parameter.first().equals(F.C1)
          && engine.evalTrue(F.Equal(F.Subtract(F.C1, parameter), m))) {
        // I/Sqrt(1+Sqrt(m))
        return F.Times(F.CI, F.Power(F.Plus(F.C1, F.Sqrt(m)), F.CN1D2));
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr jacobiSC(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        // CPD-OFF closed-form special values per function
        return F.Tan(z);
      }
      if (m.isOne()) {
        return F.Sinh(z);
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiSC(z.evalfc(), m.evalfc()));
            // CPD-ON
          } else {
            return F.num(EllipticFunctionsJS.jacobiSC(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiSC, rex);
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

  /**
   *
   *
   * <pre>
   * <code>JacobiSD(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>sd(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiSD(10.0,1/3)
   * 0.399627
   * </code>
   * </pre>
   */
  private static class JacobiSD extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary("SD", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("SD", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiSD(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiSD(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        // CPD-OFF closed-form special values per function
        return F.Sin(z);
      }
      if (m.isOne()) {
        return F.Sinh(z);
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiSD(z.evalfc(), m.evalfc()));
            // CPD-ON
          } else {
            return F.num(EllipticFunctionsJS.jacobiSD(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiSD, rex);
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

  /**
   *
   *
   * <pre>
   * <code>JacobiSN(x, m)
   * </code>
   * </pre>
   *
   * <p>
   * returns the Jacobian elliptic function <code>sn(x, m)</code>.
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Jacobi_elliptic_functions">Wikipedia - Jacobi
   * elliptic functions</a>
   * <li><a href="https://dlmf.nist.gov/22.5">NIST - Jacobian elliptic functions</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; JacobiSN(10.0,1/3)
   * 0.389397
   * </code>
   * </pre>
   */
  private static class JacobiSN extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      IExpr arbitrary = jacobiArbitrary("SN", z, m, engine);
      if (arbitrary.isPresent()) {
        return arbitrary;
      }
      IExpr flipped = jacobiParity("SN", ast, z);
      if (flipped.isPresent()) {
        return flipped;
      }
      return jacobiSN(z, m, engine.isDoubleMode()).eval(engine);
    }

    private static @AllowNIL IExpr jacobiSN(IExpr z, IExpr m, boolean doubleMode) {
      if (m.isZero()) {
        return F.Sin(z);
      }
      if (m.isOne()) {
        return F.Tanh(z);
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (doubleMode && z.isNumber() && m.isNumber()) {
        try {
          double zDouble = z.evalfNaN();
          double mDouble = m.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(mDouble)) {
            return F.complexNum(EllipticFunctionsJS.jacobiSN(z.evalfc(), m.evalfc()));
          } else {
            return F.num(EllipticFunctionsJS.jacobiSN(zDouble, mDouble));
          }
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.JacobiSN, rex);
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

  private static class JacobiZeta extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      IExpr m = ast.arg2();
      return jacobiZeta(z, m, engine).eval(engine);
    }

    private static @AllowNIL IExpr jacobiZeta(IExpr z, IExpr m, EvalEngine engine) {
      if (m.isZero()) {
        return F.C0;
      }
      if (z.isZero()) {
        return F.C0;
      }
      if (z.equals(F.CPiHalf)) {
        return F.C0;
      }
      if (m.isOne()) {
        // Abs(Re(z)) <= Pi/2
        if (engine.evalLessEqual(F.Abs(F.Re(z)), F.CPiHalf)) {
          return F.Sin(z);
        }
      }
      if (m.isInfinity() || m.isNegativeInfinity()) {
        return F.CComplexInfinity;
      }
      if (z.isNumber() && m.isNumber() && (engine.isNumericMode() || z.isInexactNumber()
          || m.isInexactNumber())) {
        // EllipticE(z,m)-EllipticE(m)/EllipticK(m)*EllipticF(z,m)
        IExpr value = engine.evaluate(F.Subtract(F.EllipticE(z, m),
            F.Times(F.EllipticE(m), F.Power(F.EllipticK(m), F.CN1), F.EllipticF(z, m))));
        if (value.isNumber()) {
          return value;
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

  private static class KleinInvariantJ extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr t = ast.arg1();
      return kleinInvariantJ(t, engine.isNumericMode()).eval(engine);
    }

    private static @AllowNIL IExpr kleinInvariantJ(IExpr t, boolean numericMode) {
      IExpr im = t.im();

      if (im.isZero()) {
        return F.NIL;
      }
      if (im.isOne()) {
        IExpr re = t.re();
        if (re.isInteger()) {
          // KleinInvariantJ(re+I) = 1 and re is Integer
          return F.C1;
        }
        int r = re.toIntDefault();
        if (F.isPresent(r)) {
          // KleinInvariantJ(re+I) = 1 and re is Integer
          return F.C1;
        }
      }
      if (numericMode && t.isNumber()) {
        // through the fundamental domain, at machine precision or the precision of the engine
        EvalEngine engine = EvalEngine.get();
        final boolean arbitrary = t.isArbitraryPrecisionNumber()
            || (engine.isArbitraryMode() && !t.isInexactNumber());
        final int digits = WorkingPrecision.digits(arbitrary, engine);
        try {
          Apcomplex value =
              ApcomplexThetaMath.kleinInvariantJ(WorkingPrecision.apcomplex(t, digits));
          // real on the imaginary axis and on the lines Re(t) == k/2
          boolean real = value.imag().signum() == 0
              || value.imag().scale() < value.real().scale() - digits + 3;
          return WorkingPrecision.toNumber(value, real, arbitrary);
        } catch (ArithmeticException | ApfloatRuntimeException ex) {
          Errors.rethrowsInterruptException(ex);
          if (arbitrary) {
            return F.NIL;
          }
        }
        try {
          double tDouble = t.evalfNaN();
          if (Double.isNaN(tDouble)) {
            Complex tComplex = t.evalfc();
            return F.complexNum(EllipticIntegralsJS.kleinJ(tComplex));
          } else {
            return F.complexNum(EllipticIntegralsJS.kleinJ(tDouble));
          }
        } catch (ArithmeticException ae) {
          // unevaluated
          return F.NIL;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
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

  private static class WeierstrassHalfPeriods extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.arg1().isList2()) {
        IAST list = (IAST) ast.arg1();
        IExpr g2 = list.arg1();
        IExpr g3 = list.arg2();
        return weierstrassHalfPeriods(g2, g3, engine).eval(engine);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr weierstrassHalfPeriods(IExpr g2, IExpr g3, EvalEngine engine) {
      if (numericPair(g2, g3, engine)) {
        try {
          final boolean arbitrary = isArbitrary(g2, g3, engine);
          if (arbitrary
              || (realIfZeroImaginary(g2).isReal() && realIfZeroImaginary(g3).isReal())) {
            // real invariants give a real and a purely imaginary half period, or a conjugate
            // pair; the double routine leaves parts of rounding noise there
            final int digits =
                arbitrary ? (int) engine.getNumericPrecision() : (int) ParserConfig.MACHINE_PRECISION;
            Apcomplex[] e = weierstrassRoots(g2, g3, digits);
            if (e != null) {
              // the pair of the lattice whose quotient is in the fundamental domain
              Apcomplex[] w = ApcomplexWeierstrassMath.weierstrassHalfPeriods(e[0], e[1], e[2]);
              w = ApcomplexWeierstrassMath.normalizedHalfPeriods(w[0], w[1]);
              if (!arbitrary) {
                return F.list(machineNumber(w[0]), machineNumber(w[1]));
              }
              return F.list(WorkingPrecision.round(w[0], digits),
                  WorkingPrecision.round(w[1], digits));
            }
            if (arbitrary) {
              return F.NIL;
            }
          }
          org.hipparchus.complex.Complex[] w =
              EllipticFunctionsJS.weierstrassHalfPeriods(g2.evalfc(), g3.evalfc());
          // the same choice of the pair, from the double values with their 17 digits
          Apcomplex[] normalized = ApcomplexWeierstrassMath.normalizedHalfPeriods(
              CMath.apcomplex(w[0], ParserConfig.MACHINE_PRECISION + 1),
              CMath.apcomplex(w[1], ParserConfig.MACHINE_PRECISION + 1));
          return Object2Expr.convertComplex(false,
              new org.hipparchus.complex.Complex[] {CMath.toComplex(normalized[0]),
                  CMath.toComplex(normalized[1])});
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.WeierstrassHalfPeriods, rex);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class WeierstrassInvariants extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.arg1().isList2()) {
        IAST list = (IAST) ast.arg1();
        IExpr g2 = list.arg1();
        IExpr g3 = list.arg2();
        return weierstrassInvariants(g2, g3, engine).eval(engine);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr weierstrassInvariants(IExpr g2, IExpr g3, EvalEngine engine) {
      if (numericPair(g2, g3, engine)) {
        try {
          if (isArbitrary(g2, g3, engine)) {
            final int digits = (int) engine.getNumericPrecision();
            final int working = digits + WorkingPrecision.GUARD_DIGITS;
            Apcomplex[] g = ApcomplexWeierstrassMath.weierstrassInvariants(
                WorkingPrecision.apcomplex(g2, working),
                WorkingPrecision.apcomplex(g3, working));
            return F.list(WorkingPrecision.round(g[0], digits),
                WorkingPrecision.round(g[1], digits));
          }
          org.hipparchus.complex.Complex[] invariants =
              EllipticFunctionsJS.weierstrassInvariants(g2.evalfc(), g3.evalfc());
          return Object2Expr.convertComplex(false, invariants);
        } catch (ValidateException ve) {
          throw ve;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.WeierstrassInvariants, rex);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   * The parameters <code>{e3, e1-e3, (e2-e3)/(e1-e3)}</code> which express the Weierstrass
   * functions of the invariants <code>{g2,g3}</code> by Jacobi elliptic functions, where
   * <code>e1,e2,e3</code> are the roots of <code>4*t^3-g2*t-g3</code>. They are returned in this
   * reduced form, because the differences of the roots simplify much further than the roots
   * themselves. Available for the two families of invariants whose cubic factors:
   *
   * <ul>
   * <li><code>g3 == 0</code> - the lemniscatic case
   * <code>4*t^3-g2*t == 4*t*(t-Sqrt(g2)/2)*(t+Sqrt(g2)/2)</code>, with the roots
   * <code>{Sqrt(g2)/2, 0, -Sqrt(g2)/2}</code>
   * <li><code>g2 == 0</code> - the equianharmonic case, where the roots are the cube roots
   * <code>c*{1, (-1+I*Sqrt(3))/2, (-1-I*Sqrt(3))/2}</code> of <code>c^3 == g3/4</code>
   * </ul>
   *
   * <p>
   * For all other invariants the roots are the general solutions of a cubic equation, which are too
   * unwieldy to expand into; this method returns {@link F#NIL} for them.
   *
   * @param g2 the first Weierstrass invariant
   * @param g3 the second Weierstrass invariant
   * @return <code>F.NIL</code> if the roots of <code>4*t^3-g2*t-g3</code> aren't available in
   *         closed form
   */
  /**
   * The three roots of <code>4*t^3-g2*t-g3</code> with the precision of the engine, in the order
   * of the machine precision routine; <code>null</code> if two of them are too near to each other.
   */
  private static Apcomplex[] weierstrassRoots(IExpr g2, IExpr g3, int digits) {
    Complex[] roots = EllipticFunctionsJS.weierstrassRoots(g2.evalfc(), g3.evalfc());
    final long precision = digits + WorkingPrecision.GUARD_DIGITS;
    Apcomplex[] coefficients =
        {WorkingPrecision.apcomplex(g3, (int) precision + 20).negate(),
            WorkingPrecision.apcomplex(g2, (int) precision + 20).negate(), Apcomplex.ZERO,
            new Apfloat(4)};
    Apcomplex[] result = new Apcomplex[3];
    for (int i = 0; i < 3; i++) {
      double separation = Math.min(roots[i].subtract(roots[(i + 1) % 3]).norm(),
          roots[i].subtract(roots[(i + 2) % 3]).norm());
      if (!(separation > 1.0e-6 * (1.0 + roots[i].norm()))) {
        return null;
      }
      result[i] = ApcomplexPolynomialMath.root(coefficients,
          new Apcomplex(new Apfloat(roots[i].getReal(), precision),
              new Apfloat(roots[i].getImaginary(), precision)),
          separation, precision);
    }
    return result;
  }

  /**
   * <code>WeierstrassP</code> or its derivative for arbitrary precision numbers; {@link F#NIL}
   * if the roots of the cubic are not separated.
   */
  private static @AllowNIL IExpr weierstrassArbitrary(IExpr u, IExpr g2, IExpr g3, boolean derivative,
      EvalEngine engine) {
    final int digits = WorkingPrecision.digits(true, engine, u, g2, g3);
    try {
      Apcomplex[] e = weierstrassRoots(g2, g3, digits);
      if (e == null) {
        return F.NIL;
      }
      Apcomplex z = WorkingPrecision.apcomplex(u,
          digits + WorkingPrecision.GUARD_DIGITS);
      Apcomplex value = derivative ? ApcomplexWeierstrassMath.weierstrassPPrime(z, e[0], e[1], e[2])
          : ApcomplexWeierstrassMath.weierstrassP(z, e[0], e[1], e[2]);
      if (u.isReal() && g2.isReal() && g3.isReal()) {
        // real on the real axis for real invariants
        return WorkingPrecision.round(new Apcomplex(value.real()), digits);
      }
      return WorkingPrecision.round(value, digits);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }


  private static IAST weierstrassJacobiParameters(IExpr g2, IExpr g3) {
    if (g2.isZero() && g3.isZero()) {
      // all three roots are 0 - WeierstrassP() and WeierstrassPPrime() are rational functions of z
      // here and are already rewritten in their evaluate() step
      return F.NIL;
    }
    if (g3.isZero()) {
      IExpr sqrtG2 = F.Sqrt(g2);
      return F.list(F.Times(F.CN1D2, sqrtG2), sqrtG2, F.C1D2);
    }
    if (g2.isZero()) {
      IExpr c = F.Power(F.Times(F.C1D4, g3), F.C1D3);
      return F.list(//
          // e3 == (-1-I*Sqrt(3))/2*c
          F.Times(F.C1D2, F.Plus(F.CN1, F.Times(F.CNI, F.CSqrt3)), c), //
          // e1-e3 == (3+I*Sqrt(3))/2*c
          F.Times(F.C1D2, F.Plus(F.C3, F.Times(F.CI, F.CSqrt3)), c), //
          // (e2-e3)/(e1-e3) == (1+I*Sqrt(3))/2
          F.Times(F.C1D2, F.Plus(F.C1, F.Times(F.CI, F.CSqrt3))));
    }
    return F.NIL;
  }

  /**
   * Whittaker &amp; Watson, Section 22.351:
   * <code>WeierstrassP(z,{g2,g3}) == e3+(e1-e3)/JacobiSN(Sqrt(e1-e3)*z,m)^2</code>.
   *
   * @param z
   * @param parameters the <code>{e3, e1-e3, m}</code> of
   *        {@link #weierstrassJacobiParameters(IExpr, IExpr)}
   */
  private static IExpr weierstrassPJacobi(IExpr z, IAST parameters) {
    IExpr e3 = parameters.arg1();
    IExpr e13 = parameters.arg2();
    IExpr m = parameters.arg3();
    return F.Plus(e3, F.Times(e13, F.Power(F.JacobiSN(F.Times(F.Sqrt(e13), z), m), F.CN2)));
  }

  /**
   * The derivative of {@link #weierstrassPJacobi(IExpr, IAST)}:
   * <code>WeierstrassPPrime(z,{g2,g3}) ==
   * -2*(e1-e3)^(3/2)*JacobiCN(w,m)*JacobiDN(w,m)/JacobiSN(w,m)^3</code> with
   * <code>w == Sqrt(e1-e3)*z</code>.
   *
   * @param z
   * @param parameters the <code>{e3, e1-e3, m}</code> of
   *        {@link #weierstrassJacobiParameters(IExpr, IExpr)}
   */
  private static IExpr weierstrassPPrimeJacobi(IExpr z, IAST parameters) {
    IExpr e13 = parameters.arg2();
    IExpr m = parameters.arg3();
    IExpr w = F.Times(F.Sqrt(e13), z);
    return F.Times(F.CN2, F.Power(e13, F.C3D2), F.JacobiCN(w, m), F.JacobiDN(w, m),
        F.Power(F.JacobiSN(w, m), F.CN3));
  }

  /** <code>WeierstrassP(u, {g2, g3})</code> and its derivative <code>WeierstrassPPrime</code> */
  private static class WeierstrassP extends AbstractFunctionEvaluator implements IFunctionExpand {

    /** <code>true</code> for <code>WeierstrassPPrime</code> */
    private final boolean derivative;

    WeierstrassP(boolean derivative) {
      this.derivative = derivative;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.arg2().isList2()) {
        IAST list = (IAST) ast.arg2();
        IAST parameters = weierstrassJacobiParameters(list.arg1(), list.arg2());
        if (parameters.isPresent()) {
          return derivative ? weierstrassPPrimeJacobi(ast.arg1(), parameters)
              : weierstrassPJacobi(ast.arg1(), parameters);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr u = ast.arg1();
      if (u.isList()) {
        // thread over a list of arguments
        return ((IAST) u).mapThread(ast, 1);
      }
      if (u.isZero()) {
        return F.CComplexInfinity;
      }
      if (ast.arg2().isList2()) {
        IAST list = (IAST) ast.arg2();
        IExpr g2 = list.arg1();
        IExpr g3 = list.arg2();
        if (engine.isArbitraryMode() && u.isNumericFunction(true) && g2.isNumericFunction(true)
            && g3.isNumericFunction(true)) {
          // a constant such as Pi among the arguments of N(..., digits)
          u = u.isNumber() ? u : engine.evalN(u);
          g2 = g2.isNumber() ? g2 : engine.evalN(g2);
          g3 = g3.isNumber() ? g3 : engine.evalN(g3);
        }
        if (u.isNumber() && g2.isNumber() && g3.isNumber() && (u.isArbitraryPrecisionNumber() || g2.isArbitraryPrecisionNumber()
            || g3.isArbitraryPrecisionNumber() || (engine.isArbitraryMode() && !u.isInexactNumber()))) {
          return weierstrassArbitrary(u, g2, g3, derivative, engine);
        }
        return (derivative ? weierstrassPPrime(u, g2, g3) : weierstrassP(u, g2, g3)).eval(engine);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr weierstrassP(IExpr u, IExpr g2, IExpr g3) {
      if (g2.isZero() && g3.isZero()) {
        return F.Power(u, F.CN2);
      }
      if (g2.isNumEqualInteger(F.C3) && g3.isOne()) {
        // 1 + (3/2) Cot(Sqrt(3/2)*u)^2
        return F.Plus(F.C1, F.Times(F.C3D2, F.Sqr(F.Cot(F.Times(F.Sqrt(F.C3D2), u)))));
      }
      // numeric mode isn't set here
      if (isMachineInput(u, g2, g3)) {
        try {
          return machineValue(EllipticFunctionsJS.weierstrassP(reducedArgument(u, g2, g3),
              g2.evalfc(), g3.evalfc()), u, g2, g3);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.WeierstrassP, rex);
        }
      }
      return F.NIL;
    }

    /**
     * The machine number for a value of the machine precision routine. It is real on the real axis
     * for real invariants, as the arbitrary precision value is: the routine computes in complex
     * numbers and leaves an imaginary part of rounding noise there.
     */
    private static IExpr machineValue(Complex value, IExpr u, IExpr g2, IExpr g3) {
      if (isRealValue(u) && isRealValue(g2) && isRealValue(g3)) {
        return realMachineValue(value);
      }
      return F.complexNum(value);
    }

    /** A real number, or a complex number whose imaginary part is <code>0</code>. */
    private static boolean isRealValue(IExpr x) {
      return x.isReal() || realIfZeroImaginary(x).isReal()
          || (!x.isNumber() && x.isRealResult());
    }

    /**
     * Whether the machine precision routine applies: numeric arguments of which at least one is a
     * machine number, e.g. <code>WeierstrassP(1/2, {2.0, 3})</code> or
     * <code>WeierstrassP(0.5, {2, Pi})</code>.
     */
    /** The number of periods from which an argument is reduced with more precise periods. */
    private static final int REDUCTION_MULTIPLES = 4;

    private static boolean isMachineInput(IExpr u, IExpr g2, IExpr g3) {
      if (u.isArbitraryPrecisionNumber() || g2.isArbitraryPrecisionNumber() || g3.isArbitraryPrecisionNumber()
          || EvalEngine.get().isArbitraryMode()) {
        // N(..., digits) numericizes a constant such as Pi first, then the arbitrary route applies
        return false;
      }
      return (u.isInexactNumber() || g2.isInexactNumber() || g3.isInexactNumber())
          && u.isNumericFunction(true) && g2.isNumericFunction(true)
          && g3.isNumericFunction(true);
    }

    /**
     * The argument of the machine precision routine: <code>u</code> reduced by the periods of the
     * lattice to a point next to the origin, when it is several periods away. The periods are
     * calculated with the digits which the multiples of them need; the routine would lose them by
     * reducing with its double periods.
     */
    private static Complex reducedArgument(IExpr u, IExpr g2, IExpr g3) {
      Complex uc = u.evalfc();
      Complex[] w = EllipticFunctionsJS.weierstrassHalfPeriods(g2.evalfc(), g3.evalfc());
      long[] n = latticeMultiples(uc, w[0], w[1]);
      if (n == null || Math.abs(n[0]) + Math.abs(n[1]) < REDUCTION_MULTIPLES) {
        // the routine keeps its accuracy for an argument within a few periods
        return uc;
      }
      int digits = (int) ParserConfig.MACHINE_PRECISION + 4
          + (int) Math.ceil(Math.log10(Math.abs(n[0]) + Math.abs(n[1]) + 1.0));
      try {
        Apcomplex[] e = weierstrassRoots(g2, g3, digits);
        if (e == null) {
          return uc;
        }
        Apcomplex[] wa = ApcomplexWeierstrassMath.weierstrassHalfPeriods(e[0], e[1], e[2]);
        n = latticeMultiples(uc, CMath.toComplex(wa[0]), CMath.toComplex(wa[1]));
        if (n == null) {
          return uc;
        }
        long precision = digits + WorkingPrecision.GUARD_DIGITS;
        Apcomplex z = WorkingPrecision.apcomplex(u, (int) precision);
        Apfloat two = new Apfloat(2, precision);
        z = z.subtract(wa[0].multiply(two.multiply(new Apfloat(n[0], precision))))
            .subtract(wa[1].multiply(two.multiply(new Apfloat(n[1], precision))));
        return CMath.toComplex(z);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return uc;
      }
    }

    /**
     * The integers <code>n1, n2</code> next to the real <code>a, b</code> of
     * <code>u == 2*a*w1+2*b*w3</code>; <code>null</code> if the half periods are parallel.
     */
    private static long[] latticeMultiples(Complex u, Complex w1, Complex w3) {
      double det = w1.getReal() * w3.getImaginary() - w3.getReal() * w1.getImaginary();
      if (!(Math.abs(det) > 0.0) || !Double.isFinite(det)) {
        return null;
      }
      double a = (u.getReal() * w3.getImaginary() - w3.getReal() * u.getImaginary()) / (2.0 * det);
      double b = (w1.getReal() * u.getImaginary() - u.getReal() * w1.getImaginary()) / (2.0 * det);
      if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a) > 1.0e12
          || Math.abs(b) > 1.0e12) {
        return null;
      }
      return new long[] {Math.round(a), Math.round(b)};
    }

    private static @AllowNIL IExpr weierstrassPPrime(IExpr u, IExpr g2, IExpr g3) {
      if (g2.isZero() && g3.isZero()) {
        return F.Times(F.CN2, F.Power(u, F.CN3));
      }
      if (g2.isNumEqualInteger(F.C3) && g3.isOne()) {
        // -3 * Sqrt(3/2) * Cot(Sqrt(3/2)*u) * Csc(Sqrt(3/2)*u)^2
        return F.Times(F.CN3, F.Sqrt(F.C3D2), F.Cot(F.Times(F.Sqrt(F.C3D2), u)),
            F.Sqr(F.Csc(F.Times(F.Sqrt(F.C3D2), u))));
      }
      // numeric mode isn't set here
      if (isMachineInput(u, g2, g3)) {
        try {
          return machineValue(EllipticFunctionsJS.weierstrassPPrime(reducedArgument(u, g2, g3),
              g2.evalfc(), g3.evalfc()), u, g2, g3);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.WeierstrassPPrime, rex);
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
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   * <code>WeierstrassZeta(u, {g2, g3})</code> and <code>WeierstrassSigma(u, {g2, g3})</code>: the
   * functions with the derivative <code>-WeierstrassP</code> and with the logarithmic derivative
   * <code>WeierstrassZeta</code>. One arbitrary precision routine gives the values at machine
   * precision too.
   */
  private static class WeierstrassQuasiPeriodic extends AbstractFunctionEvaluator {
    private final boolean sigma;

    WeierstrassQuasiPeriodic(boolean sigma) {
      this.sigma = sigma;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr u = ast.arg1();
      if (u.isList()) {
        // thread over a list of arguments
        return ((IAST) u).mapThread(ast, 1);
      }
      if (!ast.arg2().isList2()) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg2();
      IExpr g2 = list.arg1();
      IExpr g3 = list.arg2();
      if (u.isZero()) {
        return sigma ? F.C0 : F.CComplexInfinity;
      }
      if (g2.isExactNumber() && g3.isExactNumber()) {
        if (g2.isZero() && g3.isZero()) {
          // WeierstrassP is 1/u^2
          return sigma ? u : F.Power(u, F.CN1);
        }
        if (!g2.isZero() && engine.evaluate(F.Subtract(F.Power(g2, F.C3), F.Times(F.ZZ(27), F.Sqr(g3))))
            .isZero()) {
          // Two equal roots, g2 = 12*a^2 and g3 = 8*a^3: WeierstrassP is -a+3*a*Csc(s*u)^2 with
          // s = Sqrt(3*a)
          IExpr a0 = engine.evaluate(F.Times(F.C3D2, g3, F.Power(g2, F.CN1)));
          IExpr s0 = engine.evaluate(F.Sqrt(F.Times(F.C3, a0)));
          if (sigma) {
            // E^(a*u^2/2)*Sin(s*u)/s
            return F.Times(F.Exp(F.Times(F.C1D2, a0, F.Sqr(u))), F.Sin(F.Times(s0, u)),
                F.Power(s0, F.CN1));
          }
          // a*u+s*Cot(s*u)
          return F.Plus(F.Times(a0, u), F.Times(s0, F.Cot(F.Times(s0, u))));
        }
      }
      if (!u.isNumber() || !g2.isNumber() || !g3.isNumber()) {
        return F.NIL;
      }
      final boolean arbitrary = u.isArbitraryPrecisionNumber() || g2.isArbitraryPrecisionNumber() || g3.isArbitraryPrecisionNumber()
          || (engine.isArbitraryMode() && !u.isInexactNumber() && !g2.isInexactNumber()
              && !g3.isInexactNumber());
      if (!arbitrary && !engine.isDoubleMode() && !u.isInexactNumber() && !g2.isInexactNumber()
          && !g3.isInexactNumber()) {
        return F.NIL;
      }
      final int digits = WorkingPrecision.digits(arbitrary, engine);
      try {
        Apcomplex[] e = weierstrassRoots(g2, g3, digits);
        if (e == null) {
          return F.NIL;
        }
        Apcomplex z =
            WorkingPrecision.apcomplex(u, digits + WorkingPrecision.GUARD_DIGITS);
        Apcomplex value = sigma ? ApcomplexWeierstrassMath.weierstrassSigma(z, e[0], e[1], e[2])
            : ApcomplexWeierstrassMath.weierstrassZeta(z, e[0], e[1], e[2]);
        if (u.isReal() && g2.isReal() && g3.isReal()) {
          // real on the real axis for real invariants
          value = new Apcomplex(value.real());
        }
        if (arbitrary) {
          return WorkingPrecision.round(value, digits);
        }
        return WorkingPrecision.toNumber(value, value.imag().signum() == 0, false);
      } catch (ArithmeticException | ApfloatRuntimeException ex) {
        Errors.rethrowsInterruptException(ex);
        return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private EllipticIntegrals() {}
}
