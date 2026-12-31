package org.matheclipse.core.builtin;

import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.polynomials.SparsePolynomials;
import org.matheclipse.core.annotation.AllowNIL;
import static java.lang.Math.addExact;
import static java.lang.Math.floorMod;
import static java.lang.Math.multiplyExact;
import static java.lang.Math.subtractExact;
import static org.matheclipse.core.expression.F.C0;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.Negate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Subtract;
import static org.matheclipse.core.expression.F.Times;
import java.math.BigInteger;
import org.hipparchus.fraction.BigFraction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.IntBinaryOperator;
import java.util.function.IntUnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.NumericComputationException;
import org.apfloat.internal.BackingStorageException;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.util.CombinatoricsUtils;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.PolynomialDegreeLimitExceeded;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractArg2;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractTrigArg1;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.eval.interfaces.INumeric;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.BigIntegerSym;
import org.matheclipse.core.expression.DMath;
import org.matheclipse.external.apfloat.ApcomplexZetaMath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.NumStr;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISeqBase;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numbertheory.LLL;
import org.matheclipse.core.numbertheory.GaussianInteger;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.numbertheory.PartitionNumbers;
import org.matheclipse.core.numbertheory.PrimeCount;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.core.polynomials.QuarticSolver;
import org.matheclipse.core.reduce.QuadraticDiophantine;
import org.matheclipse.core.sympy.ntheory.ResidueNTheory;
import org.matheclipse.core.sympy.series.Sequences;
import com.google.common.math.LongMath;
import com.google.common.util.concurrent.UncheckedExecutionException;
import edu.jas.arith.BigRational;
import edu.jas.arith.MachinePrime;
import edu.jas.arith.ModInteger;
import edu.jas.arith.ModIntegerRing;
import edu.jas.poly.ComplexRing;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.Monomial;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorFactory;
import io.github.mangara.diophantine.QuadraticSolver;
import io.github.mangara.diophantine.Utils;
import io.github.mangara.diophantine.XYPair;
import io.github.mangara.diophantine.quadratic.PellsSolver;

public final class NumberTheory {

  /**
   * How often a long running search checks for interruption. A test on every step would sit in the
   * innermost loop; every 16384 keeps it off the hot path and still reacts in a fraction of a
   * second.
   */
  private static final int INTERRUPT_CHECK_MASK = 0x3FFF;

  private static final long[] BELLB_25 = {1, 1, 2, 5, 15, 52, 203, 877, 4140, 21147, 115975, 678570,
      4213597, 27644437, 190899322L, 1382958545L, 10480142147L, 82864869804L, 682076806159L,
      5832742205057L, 51724158235372L, 474869816156751L, 4506715738447323L, 44152005855084346L,
      445958869294805289L, 4638590332229999353L};

  private static final long[] FACTORIAL2_34 = {1, 1, 2, 3, 8, 15, 48, 105, 384, 945, 3840, 10395,
      46080, 135135, 645120, 2027025, 10321920, 34459425, 185794560, 654729075, 3715891200L,
      13749310575L, 81749606400L, 316234143225L, 1961990553600L, 7905853580625L, 51011754393600L,
      213458046676875L, 1428329123020800L, 6190283353629375L, 42849873690624000L,
      191898783962510625L, 1371195958099968000L, 6332659870762850625L};

  /**
   *
   *
   * <pre>
   * BellB(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the Bell number function counts the number of different ways to partition a set that has
   * exactly <code>n</code> elements
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bell_number">Wikipedia - Bell number</a>
   * </ul>
   *
   * <pre>
   * &gt;&gt; BellB(15)
   * 1382958545
   * </pre>
   */
  private static class BellB extends AbstractFunctionEvaluator {

    /**
     * Generates the Bell number of the given index, where B(1) is 1. This is recursive.
     *
     * @param index an int number >= 0
     * @return
     */
    private static IExpr bellNumber(int index) {
      if (index < BELLB_25.length) {
        return AbstractIntegerSym.valueOf(BELLB_25[index]);
      }

      // Sum[StirlingS2[n, k], {k, 0, n}]
      return F.sum(k -> stirlingS2(index, k, k.toIntDefault()), 0, index);
    }

    /**
     * Generates the Bell polynomial of the given index <code>n</code>, where B(1) is 1. This is
     * recursive.
     *
     * @param n
     * @param z
     * @return
     */
    private static IExpr bellBPolynomial(int n, IExpr z) {
      if (n == 0) {
        return F.C1;
      }

      if (z.isZero()) {
        return F.C0;
      }
      if (n == 1) {
        return z;
      }

      return F.sum(k -> F.Times(stirlingS2(n, k, k.toIntDefault()), F.Power(z, k)), 0, n + 1);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.exactArguments(ast, engine);
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      try {
        IExpr arg1 = ast.arg1();
        if (arg1.isNegative()) {
          // Non-negative machine-sized integer expected at position `2` in `1`
          return Errors.printPositionMessage(S.BellB, "intnm", ast, 1, engine);
        }
        int n = arg1.toMachineInt();
        if (n < 0) {
          if (arg1.isNumber()) {
            // Non-negative machine-sized integer expected at position `2` in `1`
            return Errors.printPositionMessage(S.BellB, "intnm", ast, 1, engine);
          }
        }
        if (ast.isAST2()) {
          IExpr z = ast.arg2();
          if (n == 0) {
            return F.C1;
          }
          if (n == 1) {
            return z;
          }
          if (z.isOne()) {
            return F.BellB(arg1);
          }
          if (n > 1) {
            if (z.isZero()) {
              return F.C0;
            }
            if (n > Config.MAX_POLYNOMIAL_DEGREE) {
              PolynomialDegreeLimitExceeded.throwIt(n);
            }
            if (!z.isOne()) {
              // bell polynomials: Sum(StirlingS2(n, k)* z^k, {k, 0, n})
              return bellBPolynomial(n, z);
            }
          }
        } else {
          // bell numbers start here
          if (n == 0) {
            return F.C1;
          }
          if (n > 0) {
            return bellNumber(n);
          }
        }
      } catch (RuntimeException rex) {
        if (Config.SHOW_STACKTRACE) {
          rex.printStackTrace();
        }
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.BellB, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * BernoulliB(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the Bernoulli number of the first kind.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Bernoulli_number">Wikipedia - Bernoulli number</a>
   * </ul>
   */
  private static class BernoulliB extends AbstractFunctionEvaluator {

    /**
     * The digits to compute with for a precision: an exact number turned into an arbitrary
     * precision number has an infinite precision, and is computed with the precision of the engine.
     *
     * @param precision the precision of a number
     * @return the number of digits
     */
    private static long digitsOf(long precision) {
      if (precision == Apfloat.INFINITE) {
        return EvalEngine.get().getNumericPrecision();
      }
      return Math.max(1L, precision);
    }

    /**
     * The number <code>1</code> with the precision of an inexact number.
     *
     * @param n a machine or arbitrary precision number
     * @return <code>1.0</code> or <code>N(1, precision)</code>
     */
    private static IExpr oneOfPrecision(IExpr n) {
      if (n instanceof ApfloatNum) {
        return F.N(F.C1, digitsOf(((ApfloatNum) n).precision()));
      }
      if (n instanceof ApcomplexNum) {
        return F.N(F.C1, digitsOf(((ApcomplexNum) n).precision()));
      }
      return F.CD1;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      if (n.isNegative()) {
        // Non-negative machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(S.BernoulliB, "intnm", ast, 1, engine);
      }
      if (ast.isAST1()) {
        if (n.isZero()) {
          // an inexact zero gives 1 with the precision of the zero
          return n.isInexactNumber() ? oneOfPrecision(n) : F.C1;
        }
        // only in numeric mode: the exact evaluation of N(expr, precision) has the precision too,
        // and the Bernoulli polynomials and power sums it builds keep their exact coefficients
        if (engine.isNumericMode() && n.isPositive()) {
          long ln = n.toLongDefault();
          if (ln >= 0) {
            FixedPrecisionApfloatHelper h;
            // from Zeta(n): the rational number of the library takes seconds for n = 1000
            if (engine.isArbitraryMode()) {
              h = EvalEngine.getApfloat(engine);
              try {
                return F.num(ApcomplexZetaMath.bernoulli(ln, h.precision()));
              } catch (Exception ce) {
                Errors.rethrowsInterruptException(ce);
              }
            } else {
              h = EvalEngine.getApfloatDouble();
              try {
                return ApfloatNum.machineOrPromoted(ApcomplexZetaMath.bernoulli(ln, h.precision()));
              } catch (Exception ce) {
                Errors.rethrowsInterruptException(ce);
              }
            }

          }
          return F.NIL;
        }
        final int bn = n.toIntDefault();
        if (bn >= 0) {
          return AbstractFractionSym.bernoulliNumber(bn);
        }
        IExpr temp = engine.evaluate(F.Subtract(n, F.C3));
        if (temp.isIntegerResult() && temp.isPositiveResult() && temp.isEvenResult()) {
          // http://fungrim.org/entry/a98234/
          return F.C0;
        }
        return F.NIL;
      } else if (ast.isAST2()) {
        IExpr x = ast.arg2();
        if (n.isZero()) {
          // an inexact zero gives 1 with the precision of the zero
          return n.isInexactNumber() ? oneOfPrecision(n) : F.C1;
        }
        if ((engine.isNumericMode() || x.isInexactNumber()) && n.isPositive() && x.isNumber()) {
          INumber z = (INumber) x;
          long ln = n.toLongDefault();
          if (ln >= 0) {
            FixedPrecisionApfloatHelper h;
            if (engine.isArbitraryMode()) {
              h = EvalEngine.getApfloat(engine);
            } else {
              h = EvalEngine.getApfloatDouble();
            }
            if (z.isReal()) {
              IReal r = (IReal) z;
              try {
                if (engine.isArbitraryMode()) {
                  return F.num(h.bernoulliB(ln, r.apfloatValue()));
                } else {
                  return F.num(h.bernoulliB(ln, r.apfloatValue()).doubleValue());
                }
              } catch (ApfloatArithmeticException | BackingStorageException
                  | IllegalArgumentException | NumericComputationException ex) {
                return Errors.printMessage(S.BernoulliB, ex, engine);
              }
            }
            try {
              Apcomplex bernoulliB = h.bernoulliB(ln, z.apcomplexValue());
              if (engine.isArbitraryMode()) {
                return F.complexNum(bernoulliB);
              } else {
                return F.complexNum(bernoulliB.real().doubleValue(),
                    bernoulliB.imag().doubleValue());
              }
            } catch (ApfloatArithmeticException | BackingStorageException | IllegalArgumentException
                | NumericComputationException ex) {
              return Errors.printMessage(S.BernoulliB, ex, engine);
            }
          }
        }

        int xInt = x.toIntDefault();
        if (F.isPresent(xInt)) {
          if (xInt == 0) {
            // http://fungrim.org/entry/a1d2d7/
            return F.BernoulliB(n);
          }
          if (xInt == 1 && n.isIntegerResult()) {
            // http://fungrim.org/entry/829185/
            return F.Times(F.Power(-1, n), F.BernoulliB(n));
          }
        }
        if (n.isInteger() && n.isNonNegativeResult()) {
          if (x.isNumEqualRational(F.C1D2)) {
            // http://fungrim.org/entry/03ee0b/
            return F.Times(F.Subtract(F.Power(F.C2, F.Subtract(F.C1, n)), F.C1), F.BernoulliB(n));
          }
          final int bn = n.toIntDefault();
          if (bn >= 0) {
            int iterationLimit = engine.getIterationLimit();
            if (iterationLimit > 0 && iterationLimit < bn) {
              // the polynomial has bn+1 terms, each with a power of x
              IterationLimitExceeded.throwIt(bn, ast);
            }
            // http://fungrim.org/entry/555e10/
            return F.sum(
                k -> F.Times(F.Binomial(n, k), F.BernoulliB(F.Subtract(n, k)), F.Power(x, k)), 0,
                bn);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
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
   * Binomial(n, k)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the binomial coefficient of the 2 integers <code>n</code> and <code>k</code>
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Binomial_coefficient">Wikipedia - Binomial
   * coefficient</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; Binomial(4,2)
   * 6
   *
   * &gt;&gt; Binomial(5, 3)
   * 10
   * </pre>
   */
  private static class Binomial extends AbstractArg2 implements IntBinaryOperator {
    @Override
    public int applyAsInt(int n, int k) {
      if (n < 0 || k < 0 || k > n) {
        throw new ArithmeticException("Binomial out of domain");
      }
      try {
        return Math.toIntExact(org.hipparchus.util.CombinatoricsUtils.binomialCoefficient(n, k));
      } catch (MathIllegalArgumentException | ArithmeticException e) {
        throw new ArithmeticException("Binomial out of 32-bit int bounds");
      }
    }

    /**
     * <code>Binomial(n, k)</code> of two machine numbers whose value is beyond the double range: an
     * arbitrary precision number with the precision of <code>Exp</code> of its logarithm, as for
     * <code>Gamma(x)</code>. <code>Binomial(2400.0, 1200.0)</code> has the precision
     * <code>12.73</code>.
     *
     * @return {@link F#NIL} if the value is inside the double range or can't be computed
     */
    private static @AllowNIL IExpr promotedBinomial(double n, double k) {
      if (!Double.isFinite(n) || !Double.isFinite(k)) {
        return F.NIL;
      }
      try {
        FixedPrecisionApfloatHelper h = EvalEngine.getApfloatDouble();
        Apfloat value = h.binomial(new Apfloat(new java.math.BigDecimal(n)),
            new Apfloat(new java.math.BigDecimal(k)));
        IExpr result = ApfloatNum.machineOrPromotedByLog(value);
        return result instanceof Num ? F.NIL : result;
      } catch (org.apfloat.OverflowException oex) {
        // beyond the range of arbitrary precision numbers too
        return F.Overflow();
      } catch (RuntimeException rex) {
        // an apfloat OverflowException or a pole
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }

    @Override
    public @AllowNIL IExpr e2ApfloatArg(ApfloatNum a1, ApfloatNum a2) {
      FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
      try {
        return F.num(h.binomial(a1.apfloatValue(), a2.apfloatValue()));
      } catch (Exception ce) {
        Errors.rethrowsInterruptException(ce);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr e2ApcomplexArg(ApcomplexNum a1, ApcomplexNum a2) {
      FixedPrecisionApcomplexHelper h = EvalEngine.getApfloat();
      try {
        return F.complexNum(h.binomial(a1.apcomplexValue(), a2.apcomplexValue()));
      } catch (Exception ce) {
        Errors.rethrowsInterruptException(ce);
      }
      return F.NIL;
    }

    @Override
    public IExpr binaryOperator(IAST ast, final IExpr n, final IExpr k, EvalEngine engine) {
      if (k.isReal() && k.isNumIntValue() && k.isNegative() && isNoInteger(n)) {
        // a negative integer k and an n which is no integer: the pole of Gamma(k+1) in the
        // denominator gives the exact zero, also for inexact arguments
        return F.C0;
      }
      return super.binaryOperator(ast, n, k, engine);
    }

    /** Whether <code>n</code> is a number or a numeric constant expression which is no integer. */
    private static boolean isNoInteger(IExpr n) {
      if (n.isNumber()) {
        return !(n.isReal() && n.isNumIntValue());
      }
      if (n.isNumericFunction(true) && n.isRealResult()) {
        // only a value clearly away from every integer: an exact integer like Log(8)/Log(2) has a
        // machine value with a rounding error
        double value = n.evalf();
        return Double.isFinite(value)
            && Math.abs(value - Math.rint(value)) > 1.0e-8 * Math.max(1.0, Math.abs(value));
      }
      return false;
    }

    @Override
    public IExpr e2IntArg(final IInteger n, final IInteger k) {
      return AbstractIntegerSym.binomial(n, k);
    }

    /**
     * <code>true</code> if <code>n</code> is a numeric expression like <code>-Pi</code> or
     * <code>I</code> whose value is no integer.
     */
    private static boolean isNumericNonInteger(IExpr n, EvalEngine engine) {
      if (n.isNumber() || !n.isNumericFunction(true)) {
        return false;
      }
      IExpr value = engine.evalQuiet(F.N(n));
      if (!value.isInexactNumber()) {
        return false;
      }
      double re = ((INumber) value).reDoubleValue();
      double im = ((INumber) value).imDoubleValue();
      if (!Double.isFinite(re) || !Double.isFinite(im)) {
        return false;
      }
      return Math.abs(im) > 1.0e-10 || Math.abs(re - Math.rint(re)) > 1.0e-10;
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, IExpr n, IExpr k) {
      if (n.isInteger() && k.isInteger()) {
        // use e2IntArg() method
        return F.NIL;
      }
      if (n.isNumber() && !n.isReal() && k.isNumber() && k.isNegative() && k.isNumIntValue()) {
        // a non-real n and a negative integer k: the pole of Gamma(k+1) in the denominator gives
        // the exact zero, for inexact arguments too
        return F.C0;
      }
      return binomialExpr(n, k).eval(EvalEngine.get());
    }

    private static @AllowNIL IExpr binomialExpr(IExpr n, IExpr k) {
      if (k.isZero()) {
        // 1 for every n, as a real number of the precision of an inexact argument
        if (k.isInexactNumber()) {
          return ((INumber) k).one().re();
        }
        return n.isInexactNumber() ? ((INumber) n).one().re() : F.C1;
      }
      int ni = n.toIntDefault();
      if (F.isPresent(ni)) {
        int ki = k.toIntDefault();
        if (F.isPresent(ki)) {
          IInteger binomial = AbstractIntegerSym.binomial(F.ZZ(ni), F.ZZ(ki));
          if ((n instanceof Num || k instanceof Num) && binomial.bitLength() > 1000) {
            // a value of machine numbers beyond the double range has the precision of Exp of its
            // logarithm
            return ApfloatNum.machineOrPromotedByLog(new Apfloat(binomial.toBigNumerator(),
                org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION + 4));
          }
          return binomial;
        }
      }
      if (k.isOne()) {
        return n;
      }
      if (k.isMinusOne() && n.isNumericFunction(false)) {
        // not for a symbolic n, which can be a negative integer: Binomial(-1,-1) is 1
        return F.C0;
      }
      if (k.isInteger()) {
        if (n.isInfinity()) {
          if (k.isNegative()) {
            return F.C0;
          }
          int ki = k.toIntDefault();
          if (ki >= 1 && ki <= 5) {
            return F.CInfinity;
          }
        } else if (n.isNegativeInfinity()) {
          if (k.isNegative()) {
            return F.C0;
          }
          int ki = k.toIntDefault();
          if (ki >= 1 && ki <= 5) {
            if (ki % 2 == 0) {
              return F.CInfinity;
            }
            return F.CNInfinity;
          }
        }
        if (k.isOne()) {
          return n;
        }
        if (k.isZero()) {
          return F.C1;
        }
        if (n.isDirectedInfinity()) {
          return F.NIL;
        }
        IInteger ki = (IInteger) k;
        final int kInt = ki.toIntDefault();
        if (n instanceof Num && ki.isPositive() && (!F.isPresent(kInt) || kInt > 64)) {
          // no product of that many factors: Binomial(0.5, 10^20) was 0
          double machine = DMath.binomial(((Num) n).doubleValue(), ki.doubleValue());
          if (!Double.isNaN(machine)) {
            return F.num(machine);
          }
          IExpr promoted = promotedBinomial(((Num) n).doubleValue(), ki.doubleValue());
          if (promoted.isPresent()) {
            return promoted;
          }
        }
        if (F.isPresent(kInt) && kInt > 1 //
            && (n.isNumber() || kInt < 6)) {
          return binomialPolynomial(n, kInt);
        }
      }
      if (n.equals(k)) {
        if (n.isIndeterminate()) {
          return S.Indeterminate;
        }
        if (n.isDirectedInfinity()) {
          // Binomial(n, n) is 1 for every n, but no value at infinity follows from that
          return F.NIL;
        }
        return F.C1;
      }

      if (n instanceof Num && k instanceof Num) {
        // large arguments, for which a gamma function of the quotient leaves the range of a double
        double machine = DMath.binomial(((Num) n).doubleValue(), ((Num) k).doubleValue());
        if (!Double.isNaN(machine)) {
          return F.num(machine);
        }
        IExpr promoted = promotedBinomial(((Num) n).doubleValue(), ((Num) k).doubleValue());
        if (promoted.isPresent()) {
          return promoted;
        }
      }
      if (n.isNumber() && k.isNumber()) {
        return INumber.binomialNumeric((INumber) n, (INumber) k);
      }
      IExpr difference = F.eval(F.Subtract(n, F.C1));
      if (difference.equals(k)) {
        // n-1 == k
        return n;
      }
      difference = F.eval(F.Subtract(k, n));
      if (difference.isIntegerResult() && difference.isPositiveResult()
          && (n.isNonNegativeResult() || isNumericNonInteger(n, EvalEngine.get()))) {
        // k-n is a positive integer number; not for an n which can be a negative integer:
        // Binomial(k-1,k) is 1 for k=0
        return F.C0;
      }

      if (!n.isNumber() && !k.isNumber()) {
        int diff = F.eval(F.Subtract(n, k)).toIntDefault(-1);
        if (diff > 0 && diff <= 5) {
          IASTAppendable result = F.TimesAlloc(diff + 1);
          result.append(F.Power(AbstractIntegerSym.factorial(diff), -1));
          for (int i = 1; i <= diff; i++) {
            IAST temp = F.Plus(F.ZZ(i), k);
            result.append(temp);
          }
          return result;
        }
      }

      IExpr boole = F.eval(F.Greater(F.Times(F.C2, k), n));
      if (boole.isTrue()) {
        // case k*2 > n : Binomial[n, k] -> Binomial[n, n-k]
        return F.Binomial(n, F.Subtract(n, k));
      }

      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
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
   * CarmichaelLambda(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the Carmichael function of <code>n</code>
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Carmichael_function">Wikipedia - Carmichael
   * function</a>
   * </ul>
   *
   * <pre>
   * &gt;&gt; CarmichaelLambda(35)
   * 12
   * </pre>
   */
  private static class CarmichaelLambda extends AbstractTrigArg1 implements IntUnaryOperator {
    @Override
    public int applyAsInt(int arg) {
      if (arg == 0) {
        throw new ArithmeticException("CarmichaelLambda(0) is undefined");
      }
      return F.ZZ(arg).charmichaelLambda().toIntDefault();
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger()) {
        try {
          return ((IInteger) arg1).charmichaelLambda();
        } catch (ArithmeticException ae) {

        }
      } else {
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
        if (negExpr.isPresent()) {
          return F.CarmichaelLambda(negExpr);
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * CatalanNumber(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the catalan number for the integer argument <code>n</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Catalan_number">Wikipedia - Catalan number</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; CatalanNumber(4)
   * 14
   * </pre>
   */
  private static class CatalanNumber extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        // (2^(2*n)*Gamma(1/2+n))/(Sqrt(Pi)*Gamma(2+n))
        return F.Times(F.Power(F.C2, F.Times(F.C2, n)), F.Gamma(F.Plus(n, F.C1D2)),
            F.Power(F.Times(F.Sqrt(S.Pi), F.Gamma(F.Plus(n, F.C2))), F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      if (n.isInteger()) {
        return AbstractIntegerSym.catalanNumber((IInteger) n);
      } else if (n.isFraction()) {
        if (((IFraction) n).denominator().equals(F.C2)) {
          return functionExpand(ast, engine);
        }
      }

      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, final EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      try {
        if (arg1.isInexactNumber()) {
          return functionExpand(ast, engine);
        }
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.CatalanNumber, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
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
   * ChineseRemainder({a1, a2, a3,...}, {n1, n2, n3,...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the chinese remainder function.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Chinese_remainder_theorem">Wikipedia -
   * Chinese_remainder_theorem</a>
   * <li><a href="https://rosettacode.org/wiki/Chinese_remainder_theorem">Rosetta Code - Chinese
   * remainder theorem</a>
   * </ul>
   *
   * <pre>
   * &gt;&gt; ChineseRemainder({0,3,4},{3,4,5})
   * 39
   * </pre>
   */
  private static class ChineseRemainder extends AbstractFunctionEvaluator {

    /**
     * Merge the congruences <code>x == a[i] (mod n[i])</code>; the moduli need not be coprime.
     *
     * @return <code>{r, lcm}</code> with <code>0 &lt;= r &lt; lcm</code>, or <code>null</code> if
     *         the congruences are inconsistent
     */
    private static BigInteger[] chineseRemainders(final BigInteger[] n, final BigInteger[] a) {
      BigInteger r = a[0].mod(n[0]);
      BigInteger m = n[0];
      for (int i = 1; i < n.length; i++) {
        BigInteger ni = n[i];
        BigInteger ai = a[i].mod(ni);
        BigInteger g = m.gcd(ni);
        BigInteger difference = ai.subtract(r);
        if (difference.mod(g).signum() != 0) {
          return null;
        }
        BigInteger niReduced = ni.divide(g);
        // r + m*t == ai (mod ni) <=> (m/g)*t == (ai-r)/g (mod ni/g)
        BigInteger t = BigInteger.ZERO;
        if (!niReduced.equals(BigInteger.ONE)) {
          t = difference.divide(g).multiply(m.divide(g).modInverse(niReduced)).mod(niReduced);
        }
        r = r.add(m.multiply(t));
        m = m.multiply(niReduced);
        r = r.mod(m);
      }
      return new BigInteger[] {r, m};
    }

    /**
     * Calculate the chinese remainder of 2 integer lists. <code>ChineseRemainder(list1, list2,
     * d)</code> gives the smallest solution which is at least <code>d</code>.
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList() && ast.arg2().isList()) {
        for (int position = 1; position <= 2; position++) {
          IAST list = (IAST) ast.get(position);
          if (list.exists(x -> x.isNumber() && !x.isInteger())) {
            // The arguments to `1` must be two lists of integers of identical length, with the
            // second list only containing positive integers.
            return Errors.printMessage(S.ChineseRemainder, "pilist", F.list(S.ChineseRemainder),
                engine);
          }
        }
        BigInteger d = BigInteger.ZERO;
        if (ast.isAST3()) {
          if (!ast.arg3().isInteger()) {
            // Integer expected at position `2` in `1`.
            return ast.arg3().isNumber()
                ? Errors.printPositionMessage(S.ChineseRemainder, "int", ast, 3, engine)
                : F.NIL;
          }
          d = ((IInteger) ast.arg3()).toBigNumerator();
        }
        BigInteger[] a = Validate.checkListOfBigIntegers(ast, ast.arg1(), false, engine);
        if (a == null) {
          return F.NIL;
        }
        BigInteger[] n = Validate.checkListOfBigIntegers(ast, ast.arg2(), false, engine);
        if (n == null) {
          return F.NIL;
        }
        if (n.length == 0) {
          return F.NIL;
        }
        if (a.length != n.length) {
          // The arguments to `1` must be two lists of integers of identical length, with the
          // second list only containing positive integers.
          return Errors.printMessage(S.ChineseRemainder, "pilist", F.list(S.ChineseRemainder),
              engine);
        }
        for (BigInteger ni : n) {
          if (ni.signum() <= 0) {
            // The arguments to `1` must be two lists of integers of identical length, with the
            // second list only containing positive integers.
            return Errors.printMessage(S.ChineseRemainder, "pilist", F.list(S.ChineseRemainder),
                engine);
          }
        }
        BigInteger[] rm = chineseRemainders(n, a);
        if (rm == null) {
          return F.NIL;
        }
        // the smallest solution r + k*lcm which is at least d
        return F.ZZ(d.add(rm[0].subtract(d).mod(rm[1])));
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   *
   *
   * <pre>
   * Convergents({n1, n2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the list of convergents which represents the continued fraction list <code>
   * {n1, n2, ...}</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Continued_fraction">Wikipedia - Continued
   * fraction</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Convergents({2,3,4,5})
   * {2,7/3,30/13,157/68}
   * </pre>
   */
  private static final class Convergents extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = -1;
      if (ast.isAST2()) {
        n = ast.arg2().toIntDefault();
        if (n < 0) {
          return F.NIL;
        }
      }
      IExpr arg1 = ast.arg1();
      IAST list;
      if (arg1.isList()) {
        list = (IAST) arg1;
      } else if (arg1.isNumericFunction(true)) {
        IExpr cf = engine.evaluate(n >= 0 ? F.binaryAST2(S.ContinuedFraction, arg1, F.ZZ(n))
            : F.unaryAST1(S.ContinuedFraction, arg1));
        if (!cf.isList()) {
          return F.NIL;
        }
        list = (IAST) cf;
      } else {
        return F.NIL;
      }
      if (list.argSize() > 0 && list.last().isList()) {
        // a periodic continued fraction {a0, a1, ..., {b1, b2, ...}}
        if (n < 0) {
          if (arg1.isList()) {
            return F.NIL;
          }
          // a quadratic irrational: the convergents through the first period without its last
          // term, then the number itself
          IAST period = (IAST) list.last();
          IAST terms = expandPeriodic(list, list.argSize() - 1 + period.argSize() - 1);
          if (terms == null) {
            return F.NIL;
          }
          IExpr result = terms.isEmpty() ? F.CEmptyList : convergents(terms, engine);
          if (!result.isList()) {
            return F.NIL;
          }
          return ((IAST) result).appendClone(arg1);
        }
        list = expandPeriodic(list, n);
        if (list == null) {
          return F.NIL;
        }
      }
      if (n >= 0 && list.argSize() > n) {
        list = list.subList(1, n + 1);
      }
      if (n >= 0 && list.isEmpty()) {
        return F.CEmptyList;
      }
      return convergents(list, engine);
    }

    /** The first <code>n</code> terms of the periodic continued fraction <code>list</code>. */
    private static IAST expandPeriodic(IAST list, int n) {
      IAST period = (IAST) list.last();
      if (period.isEmpty() || period.exists(x -> x.isList())) {
        return null;
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 1; i < list.argSize() && result.argSize() < n; i++) {
        if (list.get(i).isList()) {
          return null;
        }
        result.append(list.get(i));
      }
      int j = 1;
      while (result.argSize() < n) {
        result.append(period.get(j));
        j = j == period.argSize() ? 1 : j + 1;
      }
      return result;
    }

    private static @AllowNIL IExpr convergents(IAST list, EvalEngine engine) {
      {
        if (list.exists(x -> x.isList())) {
          return F.NIL;
        }
        if (list.size() > 1 && list.forAll(x -> x.isInteger())) {
          // p(k) = a(k)*p(k-1) + p(k-2), q(k) = a(k)*q(k-1) + q(k-2)
          IASTAppendable resultList = F.ListAlloc(list.size());
          IInteger pPrevious = F.C1;
          IInteger qPrevious = F.C0;
          IInteger p = (IInteger) list.arg1();
          IInteger q = F.C1;
          resultList.append(p);
          for (int i = 2; i < list.size(); i++) {
            IInteger a = (IInteger) list.get(i);
            IInteger pNext = a.multiply(p).add(pPrevious);
            IInteger qNext = a.multiply(q).add(qPrevious);
            pPrevious = p;
            qPrevious = q;
            p = pNext;
            q = qNext;
            if (q.isZero()) {
              // a zero term makes the convergent before it a pole
              // Infinite expression `1` encountered.
              Errors.printMessage(S.Divide, "infy", F.list(F.Rational(p, F.C0)), engine);
              resultList.append(F.CComplexInfinity);
            } else {
              resultList.append(F.QQ(p, q).normalize());
            }
          }
          return resultList;
        }
        if (list.size() > 1) {
          // the same recurrence on unexpanded expressions; a fraction among the terms would leave
          // nested fractions, which are combined
          final boolean together =
              list.exists(x -> x.isNumber() && x.isExactNumber() && !x.isInteger());
          IASTAppendable resultList = F.ListAlloc(list.size());
          IExpr pPrevious = F.C1;
          IExpr qPrevious = F.C0;
          IExpr p = list.arg1();
          IExpr q = F.C1;
          resultList.append(p);
          for (int i = 2; i < list.size(); i++) {
            IExpr a = list.get(i);
            IExpr pNext = engine.evaluate(F.Plus(F.Times(a, p), pPrevious));
            IExpr qNext = engine.evaluate(F.Plus(F.Times(a, q), qPrevious));
            pPrevious = p;
            qPrevious = q;
            p = pNext;
            q = qNext;
            if (q.isZero() && !p.isZero()) {
              // Infinite expression `1` encountered.
              Errors.printMessage(S.Divide, "infy", F.list(F.Rational(p, F.C0)), engine);
              resultList.append(F.CComplexInfinity);
            } else if (together) {
              resultList.append(engine.evaluate(F.Together(F.Divide(p, q))));
            } else {
              resultList.append(engine.evaluate(F.Divide(p, q)));
            }
          }
          return resultList;
        } else if (list.size() == 1) {
          return F.CListC0;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NHOLDREST);
    }
  }


  /**
   *
   *
   * <pre>
   * ContinuedFraction(number)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the continued fraction representation of <code>number</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Continued_fraction">Wikipedia - Continued
   * fraction</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FromContinuedFraction({2,3,4,5})
   * 157/68
   *
   * &gt;&gt; ContinuedFraction(157/68)
   * {2,3,4,5}
   *
   * &gt;&gt; ContinuedFraction(45/16)
   * {2,1,4,3}
   * </pre>
   *
   * <p>
   * For square roots of non-negative integer arguments <code>ContinuedFraction</code> determines
   * the periodic part:
   *
   * <pre>
   * &gt;&gt; ContinuedFraction(Sqrt(13))
   * {3,{1,1,1,1,6}}
   *
   * &gt;&gt; ContinuedFraction(Sqrt(919))
   * {30,3,5,1,2,1,2,1,1,1,2,3,1,19,2,3,1,1,4,9,1,7,1,3,6,2,11,1,1,1,29,1,1,1,11,2,6,3,1,7,1,9,4,1,1,3,2,19,1,3,2,1,1,1,2,1,2,1,5,3,60}}
   * </pre>
   */
  private static final class ContinuedFraction extends AbstractEvaluator {

    /**
     * The continued fraction of the quadratic irrational <code>x = a + b*Sqrt(d)</code> with
     * rational <code>a</code>, <code>b != 0</code> and an integer <code>d &gt; 1</code> which is not
     * a square. The terms of a negative <code>x</code> are the negated terms of <code>-x</code>.
     *
     * <p>
     * <code>x</code> is written as <code>(p + Sqrt(dd)) / q</code> with integers, where
     * <code>q</code> divides <code>dd - p^2</code>. Every complete quotient has this form again and
     * its term is computed exactly from the integer square root of <code>dd</code>. The period
     * starts at the first pair <code>{p, q}</code> which repeats.
     *
     * @param maxTerms the number of terms, or {@link Integer#MAX_VALUE} for the periodic form
     *        <code>{a0, a1, ..., {period}}</code>
     */
    private static IAST continuedFractionQuadratic(IRational a, IRational b, BigInteger d,
        int maxTerms, EvalEngine engine) {
      BigInteger q = a.toBigDenominator().multiply(b.toBigDenominator())
          .divide(a.toBigDenominator().gcd(b.toBigDenominator()));
      BigInteger p = a.toBigNumerator().multiply(q.divide(a.toBigDenominator()));
      BigInteger s = b.toBigNumerator().multiply(q.divide(b.toBigDenominator()));
      // x == (p + s*Sqrt(d)) / q with q > 0
      final boolean negate = !isPositiveSurd(p, s, d);
      if (negate) {
        p = p.negate();
        s = s.negate();
      }
      BigInteger dd = s.multiply(s).multiply(d);
      if (s.signum() < 0) {
        // (p - |s|*Sqrt(d)) / q == (-p + Sqrt(dd)) / (-q)
        p = p.negate();
        q = q.negate();
      }
      if (dd.subtract(p.multiply(p)).remainder(q).signum() != 0) {
        BigInteger absQ = q.abs();
        p = p.multiply(absQ);
        dd = dd.multiply(q.multiply(q));
        q = q.multiply(absQ);
      }
      final BigInteger root = dd.sqrt();
      final boolean periodic = maxTerms == Integer.MAX_VALUE;
      IASTAppendable terms = F.ListAlloc(periodic ? 16 : maxTerms);
      Map<List<BigInteger>, Integer> seen = new HashMap<List<BigInteger>, Integer>();
      int periodStart = -1;
      while (true) {
        if (periodic) {
          Integer index = seen.putIfAbsent(java.util.Arrays.asList(p, q), terms.argSize());
          if (index != null) {
            periodStart = index;
            break;
          }
          if (terms.argSize() >= Config.MAX_AST_SIZE) {
            ASTElementLimitExceeded.throwIt(terms.argSize());
          }
        } else if (terms.argSize() >= maxTerms) {
          break;
        }
        engine.checkTimeLimit();
        // Floor((p + Sqrt(dd)) / q) for an irrational Sqrt(dd)
        BigInteger term = q.signum() > 0 ? floorDivide(p.add(root), q)
            : floorDivide(p.negate().subtract(root).subtract(BigInteger.ONE), q.negate());
        terms.append(F.ZZ(negate ? term.negate() : term));
        p = term.multiply(q).subtract(p);
        q = dd.subtract(p.multiply(p)).divide(q);
      }
      if (periodStart < 0) {
        return terms;
      }
      if (periodStart == 0) {
        // a purely periodic expansion is written with its first term in front of the period
        terms.append(terms.arg1());
        periodStart = 1;
      }
      IASTAppendable result = F.ListAlloc(periodStart + 1);
      result.appendAll(terms, 1, periodStart + 1);
      result.append(terms.subList(periodStart + 1));
      return result;
    }

    /** Test if <code>p + s*Sqrt(d)</code> is positive, for a <code>d</code> which is no square. */
    private static boolean isPositiveSurd(BigInteger p, BigInteger s, BigInteger d) {
      if (p.signum() >= 0 && s.signum() > 0) {
        return true;
      }
      if (p.signum() <= 0 && s.signum() < 0) {
        return false;
      }
      int compare = p.multiply(p).compareTo(s.multiply(s).multiply(d));
      return p.signum() > 0 ? compare > 0 : compare < 0;
    }

    /** <code>Floor(n / m)</code> for a positive <code>m</code>. */
    private static BigInteger floorDivide(BigInteger n, BigInteger m) {
      BigInteger[] quotientRemainder = n.divideAndRemainder(m);
      return quotientRemainder[1].signum() < 0 ? quotientRemainder[0].subtract(BigInteger.ONE)
          : quotientRemainder[0];
    }

    /**
     * The rationals <code>a, b</code> and the integer <code>d</code> of an <code>expr</code> which
     * is written <code>a + b*Sqrt(d)</code> with <code>b != 0</code> and <code>d &gt; 1</code> no
     * square, or <code>null</code>.
     */
    private static IExpr[] quadraticSurd(IExpr expr) {
      IExpr[] parts = new IExpr[] {F.C0, F.C0, null};
      if (!addQuadraticSurd(expr, F.C1, parts) || parts[1].isZero() || parts[2] == null) {
        return null;
      }
      return parts;
    }

    /**
     * Add <code>factor*expr</code> to <code>parts[0] + parts[1]*Sqrt(parts[2])</code>.
     *
     * @return <code>false</code> if <code>expr</code> is not of the form <code>a + b*Sqrt(d)</code>
     *         with the <code>d</code> of <code>parts[2]</code>
     */
    private static boolean addQuadraticSurd(IExpr expr, IRational factor, IExpr[] parts) {
      if (expr.isRational()) {
        parts[0] = ((IRational) parts[0]).add(factor.multiply((IRational) expr));
        return true;
      }
      if (expr.isPlus()) {
        for (IExpr summand : (IAST) expr) {
          if (!addQuadraticSurd(summand, factor, parts)) {
            return false;
          }
        }
        return true;
      }
      if (expr.isTimes2() && expr.first().isRational()) {
        return addQuadraticSurd(expr.second(), factor.multiply((IRational) expr.first()), parts);
      }
      if (expr.isPower() && expr.base().isRational() && expr.base().isPositive()
          && (expr.exponent().equals(F.C1D2) || expr.exponent().equals(F.CN1D2))) {
        // Sqrt(n/m) == Sqrt(n*m)/m and 1/Sqrt(n/m) == Sqrt(n*m)/n
        IRational radicand = (IRational) expr.base();
        IInteger n = radicand.numerator();
        IInteger m = radicand.denominator();
        IInteger d = n.multiply(m);
        IRational coefficient = factor.divideBy(expr.exponent().equals(F.C1D2) ? m : n);
        BigInteger dRoot = d.toBigNumerator().sqrt();
        if (dRoot.multiply(dRoot).equals(d.toBigNumerator())) {
          // Sqrt(4/9) and 1 are rational
          return false;
        }
        if (parts[2] == null) {
          parts[2] = d;
        } else if (!parts[2].equals(d)) {
          return false;
        }
        parts[1] = ((IRational) parts[1]).add(coefficient);
        return true;
      }
      if (expr.isPower() && expr.exponent().isMinusOne()) {
        // 1/(a + b*Sqrt(d)) == (a - b*Sqrt(d)) / (a^2 - b^2*d)
        IExpr[] inverse = quadraticSurd(expr.base());
        if (inverse == null || (parts[2] != null && !parts[2].equals(inverse[2]))) {
          return false;
        }
        IRational a = (IRational) inverse[0];
        IRational b = (IRational) inverse[1];
        IRational norm = a.multiply(a).subtract(b.multiply(b).multiply((IInteger) inverse[2]));
        parts[0] = ((IRational) parts[0]).add(factor.multiply(a).divideBy(norm));
        parts[1] = ((IRational) parts[1]).subtract(factor.multiply(b).divideBy(norm));
        parts[2] = inverse[2];
        return true;
      }
      return false;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST1() && arg1.isAST(S.N, 3) && arg1.second().isInteger()) {
        // an exact number given to a precision is evaluated with guard digits: the precision,
        // not the rounding of the last digit, limits the number of terms
        IExpr exact = engine.evaluate(arg1.first());
        long digits = arg1.second().toLongDefault();
        if (exact.isNumericFunction(true) && !exact.isInexactNumber() && !exact.isRational()
            && digits > org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION
            && digits < Config.MAX_PRECISION_APFLOAT - 20) {
          IExpr value = engine.evalN(exact, digits + 20);
          if (value instanceof ApfloatNum) {
            return apfloatToContinuedFraction(((ApfloatNum) value).apfloatValue(), digits);
          }
        }
      }
      IExpr evaluated = engine.evaluate(arg1);
      if (evaluated.isList()) {
        // the first argument is held, so it is threaded here when it evaluated to a list
        final IAST finalAST = ast;
        return F.mapList((IAST) evaluated, x -> finalAST.setAtCopy(1, x));
      }
      if (evaluated.equals(arg1)) {
        return evaluateArgument(ast, engine);
      }
      // an unevaluated result keeps the evaluated argument
      IAST evaluatedAST = ast.setAtCopy(1, evaluated);
      return evaluateArgument(evaluatedAST, engine).orElse(evaluatedAST);
    }

    /**
     * <code>ContinuedFraction(x)</code> or <code>ContinuedFraction(x, n)</code> for an evaluated
     * <code>x</code>.
     */
    private @AllowNIL IExpr evaluateArgument(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isComplex() || arg1.isComplexNumeric()) {
        // The value `1` is not a real number.
        return Errors.printMessage(S.ContinuedFraction, "realx", F.list(arg1), engine);
      }

      int maxNTerms = Integer.MAX_VALUE;
      if (ast.isAST2()) {
        if (ast.arg2().isNumber()) {
          maxNTerms = ast.arg2().toMachineInt();
          if (maxNTerms <= 0) {
            // Positive integer (less equal 2147483647) expected at position `2` in `1`.
            return Errors.printPositionMessage(S.ContinuedFraction, "intpm", ast, 2, engine);
          }
        } else {
          return F.NIL;
        }
      }

      IExpr[] surd = quadraticSurd(arg1);
      if (surd == null && !arg1.isRational() && isExactNumber(arg1)) {
        // GoldenRatio^2, a Root object or a nested radical of degree two is written a + b*Sqrt(d)
        IExpr reduced = quadraticNormalForm(arg1, engine);
        if (reduced.isRational()) {
          arg1 = reduced;
        } else if (reduced.isPresent()) {
          surd = quadraticSurd(reduced);
        }
      }
      if (surd != null) {
        return continuedFractionQuadratic((IRational) surd[0], (IRational) surd[1],
            ((IInteger) surd[2]).toBigNumerator(), maxNTerms, engine);
      }

      if (arg1 instanceof ApfloatNum && maxNTerms == Integer.MAX_VALUE) {
        Apfloat value = ((ApfloatNum) arg1).apfloatValue();
        // a number of infinite precision has no interval of uncertainty, it takes the general way
        if (value.precision() < Integer.MAX_VALUE) {
          return apfloatToContinuedFraction(value, value.precision());
        }
      }
      if (arg1 instanceof INum && maxNTerms == Integer.MAX_VALUE) {
        // arg1 = F.fraction(((INum) arg1).getRealPart());
        return realToContinuedFraction(((INum) arg1), maxNTerms, engine);
      } else if (!arg1.isRational() && arg1.isNumericFunction(true)) {

        final IExpr num;
        if (maxNTerms < Integer.MAX_VALUE) {
          // a term takes about one digit, more for numbers like E whose terms grow; the digits are
          // bounded by the precision a calculation may ask for, and only the terms which a less
          // precise value gives too are reliable
          long digits = Math.min(Config.MAX_PRECISION_APFLOAT, 30L + 2L * maxNTerms);
          IExpr value = engine.evalN(arg1, digits);
          IExpr check = engine.evalN(arg1,
              Math.max(org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION + 1, digits - 10));
          if (value instanceof ApfloatNum && check instanceof ApfloatNum) {
            return apfloatToContinuedFraction(((ApfloatNum) value).apfloatValue(),
                ((ApfloatNum) check).apfloatValue(), maxNTerms, engine);
          }
          num = value;
        } else {
          if (isExactNumber(arg1)) {
            if (radicalDegreeBound(arg1) > MAX_RADICAL_DEGREE) {
              // too many radicals to find out whether the number is a quadratic irrational
              return F.NIL;
            }
            // an exact irrational which is no quadratic irrational has infinitely many terms
            // without a period
            return Errors.printMessage(S.ContinuedFraction, "noterms", F.list(arg1), engine);
          }
          num = engine.evalN(arg1);
        }

        if (num instanceof INum) {
          return realToContinuedFraction(((INum) num), maxNTerms, engine);
        }
      }

      if (arg1.isRational()) {
        IRational rat = (IRational) arg1;
        BigInteger numerator = rat.toBigNumerator();
        BigInteger denominator = rat.toBigDenominator();
        boolean isNegative = rat.isNegative();
        if (isNegative) {
          numerator = numerator.negate();
        }
        return rationalToContinuedFraction(numerator, denominator, isNegative, maxNTerms);
      }

      return F.NIL;
    }

    /**
     * The terms of the continued fraction of <code>apfloat</code> which the less precise
     * <code>check</code> of the same number gives too.
     */
    private static IExpr apfloatToContinuedFraction(final Apfloat apfloat, final Apfloat check,
        int maxNTerms, EvalEngine engine) {
      Apint[] terms = ApfloatMath.continuedFraction(apfloat, maxNTerms);
      Apint[] checkTerms = ApfloatMath.continuedFraction(check, maxNTerms);
      int agree = 0;
      while (agree < terms.length && agree < checkTerms.length
          && terms[agree].equals(checkTerms[agree])) {
        agree++;
      }
      // the last common term may still be cut short in both
      int length = agree < terms.length ? Math.max(1, agree - 1) : agree;
      Apint[] continuedFraction = java.util.Arrays.copyOf(terms, length);
      if (length < maxNTerms) {
        // Warning: `1` terminated before `2` terms.
        Errors.printMessage(S.ContinuedFraction, "incompCF",
            F.list(S.ContinuedFraction, F.ZZ(maxNTerms)), engine);
      }
      IASTAppendable continuedFractionList = F.ListAlloc(maxNTerms + 1);
      for (int i = 0; i < length; i++) {
        continuedFractionList.append(F.ZZ(continuedFraction[i].toBigInteger()));
      }
      return continuedFractionList;
    }

    /**
     * The terms of the continued fraction which all numbers in the interval of uncertainty of an
     * arbitrary precision number share: a number of <code>precision</code> decimal digits stands
     * for the numbers which round to the same binary mantissa of
     * <code>Ceiling(precision*Log2(10))</code> bits, see {@link #intervalContinuedFraction(
     * BigFraction, BigFraction, boolean, EvalEngine)}.
     *
     * @param value the number, possibly with guard digits beyond <code>precision</code>
     * @param precision the number of significant decimal digits
     */
    private static IAST apfloatToContinuedFraction(Apfloat value, long precision) {
      boolean isNegative = value.signum() < 0;
      java.math.BigDecimal x = new java.math.BigDecimal(ApfloatMath.abs(value).toString(true));
      if (x.signum() == 0) {
        return F.list(F.C0);
      }
      BigInteger[] fraction = toFraction(x);
      BigFraction exact = new BigFraction(fraction[0], fraction[1]);
      // the binary mantissa: exact = m * 2^e with an integer m of `bits` bits
      int bits = (int) Math.ceil(precision * Math.log(10.0) / Math.log(2.0));
      int exponent = fraction[0].bitLength() - fraction[1].bitLength();
      // Floor(Log2(exact)): the bit lengths may give one more
      if ((exponent >= 0 ? fraction[0].compareTo(fraction[1].shiftLeft(exponent))
          : fraction[0].shiftLeft(-exponent).compareTo(fraction[1])) < 0) {
        exponent--;
      }
      int shift = bits - 1 - exponent;
      BigFraction scale = shift >= 0 ? new BigFraction(BigInteger.ONE.shiftLeft(shift))
          : new BigFraction(BigInteger.ONE, BigInteger.ONE.shiftLeft(-shift));
      BigFraction scaled = exact.multiply(scale);
      // round half up to the mantissa
      BigInteger mantissa = floor(scaled.add(new BigFraction(1, 2)));
      BigFraction center = new BigFraction(mantissa).divide(scale);
      BigFraction halfUlp = new BigFraction(1, 2).divide(scale);
      IAST terms = intervalContinuedFraction(center, halfUlp, isNegative, EvalEngine.get());
      if (terms.isPresent()) {
        return terms;
      }
      // an interval around an integer
      BigInteger integer = x.setScale(0, java.math.RoundingMode.HALF_EVEN).toBigInteger();
      return F.list(F.ZZ(isNegative ? integer.negate() : integer));
    }

    /** The numerator and denominator of a non-negative decimal number. */
    private static BigInteger[] toFraction(java.math.BigDecimal decimal) {
      if (decimal.scale() <= 0) {
        return new BigInteger[] {decimal.toBigIntegerExact(), BigInteger.ONE};
      }
      return new BigInteger[] {decimal.unscaledValue(), BigInteger.TEN.pow(decimal.scale())};
    }

    private static @AllowNIL IAST realToContinuedFraction(INum value, int precision,
        EvalEngine engine) {
      double doubleValue = value.getRealPart();
      if (Double.isInfinite(doubleValue)) {
        // an infinity has no continued fraction expansion to give.
        // BigFraction refuses it with "cannot convert infinite value", which used to escape.
        return F.CEmptyList;
      }
      if (Double.isNaN(doubleValue)) {
        return F.NIL;
      }
      if (precision == Integer.MAX_VALUE) {
        return machineContinuedFraction(doubleValue, engine);
      }
      if (value.isNumIntValue()) {
        // a large machine integer like 1.0*10^300 is beyond the int range
        return F.list(F.ZZ(new java.math.BigDecimal(Math.rint(doubleValue)).toBigInteger()));
      }
      // the binary value of the machine number is expanded up to its first convergent which rounds
      // to the same machine number: the terms after it depend on the rounding of the last bit
      return continuedFractionToTolerance(new java.math.BigDecimal(doubleValue),
          machineTolerance(doubleValue), precision, engine);
    }

    /**
     * The terms of the continued fraction which every real number that rounds to the machine number
     * <code>value</code> has, see {@link #intervalContinuedFraction(BigFraction, BigFraction,
     * boolean, EvalEngine)}.
     *
     * @return {@link F#NIL} if not even the integer part is certain, as for <code>1.0*10^300</code>
     */
    private static @AllowNIL IAST machineContinuedFraction(double value, EvalEngine engine) {
      return intervalContinuedFraction(new BigFraction(Math.abs(value)),
          new BigFraction(Math.ulp(value)).divide(2), value < 0.0, engine);
    }

    /**
     * The terms of the continued fraction which every real number in
     * <code>center +- halfWidth</code> has: the expansions of the ends of the interval agree in
     * them. Where the interval reaches over an integer, that integer is the last term if
     * <code>center</code> lies above it - <code>0.55</code> is <code>{0, 1, 1, 4, 2}</code> - but
     * not if it lies on it or below: <code>0.75</code> is <code>{0, 1}</code>.
     *
     * @param center the absolute value of the number
     * @param isNegative if <code>true</code> the terms are negated
     * @return {@link F#NIL} if not even the integer part is certain
     */
    private static @AllowNIL IAST intervalContinuedFraction(BigFraction center,
        BigFraction halfWidth, boolean isNegative, EvalEngine engine) {
      BigFraction low = center.subtract(halfWidth);
      BigFraction high = center.add(halfWidth);
      IASTAppendable terms = F.ListAlloc(24);
      while (true) {
        engine.checkTimeLimit();
        BigInteger lowTerm = floor(low);
        BigInteger highTerm = floor(high);
        if (!lowTerm.equals(highTerm)) {
          if (floor(center).equals(highTerm) && center.compareTo(new BigFraction(highTerm)) > 0) {
            terms.append(F.ZZ(isNegative ? highTerm.negate() : highTerm));
          }
          break;
        }
        terms.append(F.ZZ(isNegative ? lowTerm.negate() : lowTerm));
        BigFraction term = new BigFraction(lowTerm);
        low = low.subtract(term);
        high = high.subtract(term);
        center = center.subtract(term);
        if (low.signum() <= 0 || center.signum() == 0) {
          break;
        }
        BigFraction reciprocalOfLow = low.reciprocal();
        low = high.reciprocal();
        high = reciprocalOfLow;
        center = center.reciprocal();
      }
      return terms.argSize() == 0 ? F.NIL : terms;
    }

    /** <code>Floor(x)</code> of a fraction. */
    private static BigInteger floor(BigFraction x) {
      BigInteger[] quotientRemainder = x.getNumerator().divideAndRemainder(x.getDenominator());
      return quotientRemainder[1].signum() < 0 ? quotientRemainder[0].subtract(BigInteger.ONE)
          : quotientRemainder[0];
    }

    /** Half a unit in the last place of a machine number, as an exact decimal. */
    private static java.math.BigDecimal machineTolerance(double value) {
      return new java.math.BigDecimal(Math.ulp(value)).divide(java.math.BigDecimal.valueOf(2));
    }

    /**
     * The terms of the continued fraction of the exact decimal <code>x</code> up to the first
     * convergent <code>p/q</code> with <code>|x - p/q| &lt;= tolerance</code>, or to the end of the
     * expansion. The terms of a negative <code>x</code> are the negated terms of <code>-x</code>.
     *
     * @param maxTerms the largest number of terms
     */
    private static IAST continuedFractionToTolerance(java.math.BigDecimal x,
        java.math.BigDecimal tolerance, int maxTerms, EvalEngine engine) {
      final boolean isNegative = x.signum() < 0;
      BigInteger[] fraction = toFraction(x.abs());
      final BigInteger xNumerator = fraction[0];
      final BigInteger xDenominator = fraction[1];
      BigInteger[] toleranceFraction = toFraction(tolerance);
      // |x - p/q| <= tolerance is
      // |xNumerator*q - p*xDenominator| * toleranceDenominator <= scaledNumerator * q
      final BigInteger scaledNumerator = toleranceFraction[0].multiply(xDenominator);
      final BigInteger toleranceDenominator = toleranceFraction[1];
      BigInteger numerator = xNumerator;
      BigInteger denominator = xDenominator;
      // the convergents p(n-1)/q(n-1) and p(n-2)/q(n-2)
      BigInteger p1 = BigInteger.ONE;
      BigInteger q1 = BigInteger.ZERO;
      BigInteger p2 = BigInteger.ZERO;
      BigInteger q2 = BigInteger.ONE;
      IASTAppendable continuedFractionList = F.ListAlloc(10);
      while (continuedFractionList.argSize() < maxTerms) {
        engine.checkTimeLimit();
        BigInteger[] quotientRemainder = numerator.divideAndRemainder(denominator);
        BigInteger term = quotientRemainder[0];
        continuedFractionList.append(F.ZZ(isNegative ? term.negate() : term));
        if (quotientRemainder[1].signum() == 0) {
          break;
        }
        BigInteger p = term.multiply(p1).add(p2);
        BigInteger q = term.multiply(q1).add(q2);
        p2 = p1;
        q2 = q1;
        p1 = p;
        q1 = q;
        BigInteger error = xNumerator.multiply(q).subtract(p.multiply(xDenominator)).abs();
        if (error.multiply(toleranceDenominator).compareTo(scaledNumerator.multiply(q)) <= 0) {
          break;
        }
        numerator = denominator;
        denominator = quotientRemainder[1];
      }
      return continuedFractionList;
    }

    /** Test if <code>x</code> is a numeric expression without an inexact number in it. */
    private static boolean isExactNumber(IExpr x) {
      return x.isNumericFunction(true) && x.isFree(y -> y.isInexactNumber(), true);
    }

    /**
     * The largest product of the orders of the radicals of an algebraic number for which its
     * minimal polynomial is computed to see whether it is of degree two.
     */
    private static final int MAX_RADICAL_DEGREE = 8;

    /**
     * An algebraic number of degree at most two written as a rational or as
     * <code>a + b*Sqrt(d)</code>: the root of its minimal polynomial which has the value of
     * <code>x</code>.
     *
     * @return {@link F#NIL} if <code>x</code> is no real algebraic number of degree at most two, or
     *         if its minimal polynomial would take too long
     */
    @AllowNIL
    private static IExpr quadraticNormalForm(IExpr x, EvalEngine engine) {
      if (radicalDegreeBound(x) > MAX_RADICAL_DEGREE) {
        return F.NIL;
      }
      IRational[] coefficients =
          org.matheclipse.core.numbertheory.NumberFieldUtils.minimalPolynomialCoefficients(x,
              engine);
      if (coefficients == null) {
        return F.NIL;
      }
      if (coefficients.length == 2) {
        // x + c
        return coefficients[0].negate();
      }
      if (coefficients.length != 3) {
        return F.NIL;
      }
      // x^2 + b*x + c has the roots -b/2 +/- Sqrt(b^2/4 - c)
      IRational center = coefficients[1].multiply(F.CN1D2);
      IRational radicand = center.multiply(center).subtract(coefficients[0]);
      if (radicand.isNegative() || radicand.isZero()) {
        return F.NIL;
      }
      // the sign of x - center, from a value of x precise enough to tell the two roots apart
      double distance = Math.sqrt(radicand.doubleValue());
      double magnitude = Math.abs(center.doubleValue()) + distance;
      if (!(distance > 0.0) || !Double.isFinite(magnitude)) {
        return F.NIL;
      }
      long digits = org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION + 10L
          + Math.max(0L, (long) Math.ceil(Math.log10(magnitude / distance)));
      if (digits > Config.MAX_PRECISION_APFLOAT) {
        return F.NIL;
      }
      IExpr difference = engine.evalN(F.Subtract(x, center), digits);
      if (!difference.isReal() || difference.isZero()) {
        return F.NIL;
      }
      IExpr root = F.Sqrt(radicand);
      return engine.evaluate(
          F.Plus(center, ((IReal) difference).isNegative() ? F.Negate(root) : root));
    }

    /**
     * An upper bound of the degree of the algebraic number <code>expr</code>: the product over the
     * distinct radicands of the least common multiple of the orders of their radicals, with
     * <code>GoldenRatio</code> a square root and a <code>Root</code> object of the degree of its
     * polynomial. <code>Sqrt(2)</code> and <code>2^(1/4)</code> together count <code>4</code>, the
     * degree of the field they generate.
     */
    private static long radicalDegreeBound(IExpr expr) {
      java.util.Map<IExpr, Long> orders = new java.util.HashMap<IExpr, Long>();
      long bound = radicalOrders(expr, orders);
      for (long order : orders.values()) {
        bound = Math.min(Integer.MAX_VALUE, bound * order);
      }
      return bound;
    }

    /**
     * Collect the orders of the radicals in <code>expr</code> by radicand into <code>orders</code>
     * as least common multiples.
     *
     * @return the product of the degrees of the other algebraic parts: <code>GoldenRatio</code>
     *         and <code>Root</code> objects
     */
    private static long radicalOrders(IExpr expr, java.util.Map<IExpr, Long> orders) {
      if (expr == S.GoldenRatio) {
        // (1 + Sqrt(5))/2
        orders.merge(F.C5, 2L, org.hipparchus.util.ArithmeticUtils::lcm);
        return 1L;
      }
      if (!expr.isAST()) {
        return 1L;
      }
      if (expr.isAST(S.Root, 3, 4)) {
        if (!expr.first().isFunction()) {
          return 1L;
        }
        IExpr[] coefficients =
            org.matheclipse.core.reflection.system.Root.polynomialCoefficients(
                expr.first().first());
        return coefficients == null ? Integer.MAX_VALUE : Math.max(1, coefficients.length - 1);
      }
      if (expr.isPower() && expr.exponent().isRational() && !expr.exponent().isInteger()) {
        long order = ((IRational) expr.exponent()).denominator().toLongDefault();
        if (order <= 0 || order > MAX_RADICAL_DEGREE) {
          return Integer.MAX_VALUE;
        }
        orders.merge(expr.base(), order, org.hipparchus.util.ArithmeticUtils::lcm);
        return radicalOrders(expr.base(), orders);
      }
      long bound = 1L;
      for (IExpr arg : (IAST) expr) {
        bound = Math.min(Integer.MAX_VALUE, bound * radicalOrders(arg, orders));
      }
      return bound;
    }

    private static IAST rationalToContinuedFraction(BigInteger numerator, BigInteger denominator,
        boolean isNegative, int iterationLimit) {
      IASTAppendable continuedFractionList;
      if (denominator.equals(BigInteger.ONE)) {
        continuedFractionList = F.ListAlloc(1);
        continuedFractionList.append(isNegative ? F.ZZ(numerator.negate()) : F.ZZ(numerator));
      } else if (numerator.equals(BigInteger.ONE)) {
        continuedFractionList = F.ListAlloc(2);
        continuedFractionList.append(F.C0);
        continuedFractionList.append(isNegative ? F.ZZ(denominator.negate()) : F.ZZ(denominator));
      } else {
        continuedFractionList = F.ListAlloc(10);
        // a negative limit is no limit
        int steps = iterationLimit < 0 ? Integer.MAX_VALUE : iterationLimit;
        while (denominator.compareTo(BigInteger.ONE) > 0 && 0 < steps--) {
          BigInteger[] divideAndRemainder = numerator.divideAndRemainder(denominator);
          continuedFractionList.append(
              isNegative ? F.ZZ(divideAndRemainder[0].negate()) : F.ZZ(divideAndRemainder[0]));
          numerator = denominator;
          denominator = divideAndRemainder[1];
          if (denominator.equals(BigInteger.ONE)) {
            continuedFractionList.append(isNegative ? F.ZZ(numerator.negate()) : F.ZZ(numerator));
          }
        }
      }
      return continuedFractionList;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * CoprimeQ(x, y)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * tests whether <code>x</code> and <code>y</code> are coprime by computing their greatest common
   * divisor.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Coprime">Wikipedia - Coprime</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; CoprimeQ(7, 9)
   * True
   * &gt;&gt; CoprimeQ(-4, 9)
   * True
   * &gt;&gt; CoprimeQ(12, 15)
   * False
   * &gt;&gt; CoprimeQ(2, 3, 5)
   * True
   * &gt;&gt; CoprimeQ(2, 4, 5)
   * False
   * </pre>
   */
  private static class CoprimeQ extends AbstractFunctionOptionEvaluator {

    /**
     * The integers a and b are said to be <i>coprime</i> or <i>relatively prime</i> if they have no
     * common factor other than 1.
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Coprime">Wikipedia:Coprime</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, final IAST originalAST) {
      if (ast.exists(IExpr::isComplex) && originalAST
          .exists(x -> x.isRuleAST() && x.first() == S.GaussianIntegers && x.second().isFalse())) {
        // Inappropriate parameter: `1`.
        return Errors.printMessage(S.CoprimeQ, "par",
            F.list(F.Rule(S.GaussianIntegers, S.False)), engine);
      }
      // integers without a common integer factor have no common Gaussian factor
      final int size = argSize + 1;
      if (size < 2) {
        return S.False;
      }
      if (size == 2) {
        // a single number is coprime if its GCD is 1: a unit like 1, -1 or I
        IExpr arg1 = ast.arg1();
        if (arg1.isNumber()) {
          return F.booleSymbol(S.GCD.of(engine, arg1).isOne());
        }
        return S.False;
      }
      IExpr expr;
      for (int i = 1; i < size - 1; i++) {
        expr = ast.get(i);
        for (int j = i + 1; j < size; j++) {
          if (!S.GCD.of(engine, expr, ast.get(j)).isOne()) {
            return S.False;
          }
        }
      }
      return S.True;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, S.GaussianIntegers, S.False);
    }
  }


  private static class DedekindNumber extends AbstractTrigArg1 {

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger() && arg1.isNonNegativeResult()) {
        int n = arg1.toIntDefault();
        if (n >= 0) {
          if (n >= NumberTheory.DEDEKIND_7.length) {
            int restIndex = n - 7;
            if (restIndex >= NumberTheory.DEDEKIND_REST.length) {
              return F.NIL;
            }
            return NumberTheory.DEDEKIND_REST[restIndex];
          }
          return F.ZZ(NumberTheory.DEDEKIND_7[n]);
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * DiracDelta(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>DiracDelta</code> function returns <code>0</code> for all real numbers <code>x</code>
   * where <code>x != 0</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; DiracDelta(-42)
   * 0
   * </pre>
   *
   * <p>
   * <code>DiracDelta</code> doesn't evaluate for <code>0</code>:
   *
   * <pre>
   * &gt;&gt; DiracDelta(0)
   * DiracDelta(0)
   * </pre>
   */
  private static class DiracDelta extends AbstractFunctionEvaluator {

    public DiracDelta() {}

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 1) {
        IASTAppendable newArgs = F.ast(S.DiracDelta);
        IExpr globalMultiplier = F.C1;
        boolean changed = false;

        // Loop through all arguments for multivariate DiracDelta
        for (int i = 1; i <= ast.argSize(); i++) {
          IExpr arg = ast.get(i);

          // 1. DiracDelta(..., c, ...) -> 0 for non-zero REAL numbers
          if (arg.isNumber()) {
            IExpr im = engine.evaluate(F.Im(arg));
            if (im.isZero()) {
              if (!arg.isZero()) {
                return F.C0; // If any argument evaluates to 0, the entire product is 0
              }
            }
            newArgs.append(arg);
            continue;
          }
          if (arg.isNonZeroRealResult()) {
            return F.C0;
          }
          IExpr currentMultiplier = F.C1;
          IExpr newArg = arg;

          if (arg.isRealResult() && arg.isNonZeroComplexResult()) {
            // a real value which the assumptions keep away from 0
            return F.C0;
          }

          // 2. DiracDelta(a * x) -> 1/Abs(a) * DiracDelta(x)
          if (arg.isTimes()) {
            IAST times = (IAST) arg;
            IExpr coeff = times.arg1();
            if (coeff.isNumericFunction()) {
              IExpr im = engine.evaluate(F.Im(coeff));
              if (im.isZero()) { // Only apply to reals
                IExpr absA = engine.evaluate(F.Abs(coeff));
                IExpr rest = times.removeAtCopy(1);
                if (rest.isAST(S.Times, 2)) {
                  rest = ((IAST) rest).arg1();
                }
                currentMultiplier = F.Divide(F.C1, absA);
                newArg = rest;
              }
            }
          }
          // 3. DiracDelta(a * x + b) -> 1/Abs(a) * DiracDelta(x + b/a)
          else if (arg.isPlus() && ((IAST) arg).forAll(t -> rationalCoefficient(t) != null)) {
            // rational coefficients: the content c is taken out, DiracDelta(6*x+9*y) is
            // DiracDelta(2*x+3*y)/3, and a sum with more negative than positive terms is negated
            IAST plus = (IAST) arg;
            IRational content = F.C0;
            int negatives = 0;
            for (IExpr term : plus) {
              IRational coefficient = rationalCoefficient(term);
              content = content.gcd(coefficient.abs());
              if (coefficient.isNegative()) {
                negatives++;
              }
            }
            IRational divisor = F.C1;
            if (!content.isOne() && !content.isZero()) {
              divisor = rationalCoefficient(plus.last()).isNegative() ? content.negate() : content;
              currentMultiplier = content.inverse();
            } else if (2 * negatives > plus.argSize()) {
              divisor = F.CN1;
            }
            if (!divisor.isOne()) {
              newArg = engine.evaluate(F.Expand(F.Divide(plus, divisor)));
            }
          } else if (arg.isPlus()) {
            IAST plus = (IAST) arg;
            IExpr lastTerm = plus.last();

            if (lastTerm.isTimes()) {
              IExpr coeff = ((IAST) lastTerm).arg1();
              if (coeff.isNumericFunction() && !coeff.isOne()) {
                IExpr im = engine.evaluate(F.Im(coeff));
                if (im.isZero()) { // Only apply to reals
                  IExpr absA = engine.evaluate(F.Abs(coeff));
                  currentMultiplier = F.Divide(F.C1, absA);
                  newArg = engine.evaluate(F.Expand(F.Divide(plus, coeff)));
                }
              }
            }
          }

          // Accumulate scaling factors if this specific argument was modified
          if (!currentMultiplier.isOne() || newArg != arg) {
            changed = true;
            globalMultiplier = engine.evaluate(F.Times(globalMultiplier, currentMultiplier));
          }
          newArgs.append(newArg);
        }

        // If any argument was transformed, return the scaled AST
        if (changed) {
          if (globalMultiplier.isOne()) {
            return newArgs;
          }
          return engine.evaluate(F.Times(globalMultiplier, newArgs));
        }
      }
      return F.NIL;
    }

    /**
     * The rational coefficient of a term of a sum, <code>-2</code> of <code>-2*x</code>, or
     * <code>null</code> if it has another one.
     */
    private static IRational rationalCoefficient(IExpr term) {
      if (term.isRational()) {
        return (IRational) term;
      }
      if (term.isNumericFunction(true)) {
        // Pi or Sqrt(2): a constant term which isn't rational
        return null;
      }
      if (term.isTimes()) {
        IExpr first = term.first();
        if (first.isRational()) {
          return ((IAST) term).rest().exists(x -> x.isNumber()) ? null : (IRational) first;
        }
        return term.exists(x -> x.isNumber()) ? null : F.C1;
      }
      return term.isNumber() ? null : F.C1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS, Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * Divisible(n, m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>n</code> could be divide by <code>m</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Divisible(42,7)
   * True
   * </pre>
   */
  private static class Divisible extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      for (int i = 2; i < ast.size(); i++) {
        if (ast.get(i).isZero()) {
          // The argument `1` in `2` should be nonzero.
          return Errors.printMessage(S.Divisible, "divz", F.list(ast.get(i), ast), engine);
        }
      }
      if (ast.exists(x -> x.isDirectedInfinity() || x.isIndeterminate())) {
        // 2/Infinity is 0, but no integer is a multiple of Infinity
        return F.NIL;
      }
      if (ast.argSize() > 2) {
        // Divisible(n1, n2, n3, ...): each argument is divisible by the next one
        for (int i = 1; i < ast.argSize(); i++) {
          IExpr divisible = engine.evaluate(F.Divisible(ast.get(i), ast.get(i + 1)));
          if (divisible.isFalse()) {
            return S.False;
          }
          if (!divisible.isTrue()) {
            return F.NIL;
          }
        }
        return S.True;
      }
      IExpr result = engine.evaluate(F.Divide(ast.arg1(), ast.arg2()));
      if (result.isNumber()) {
        if (result.isComplex()) {
          IComplex comp = (IComplex) result;
          if (isRealDivisible(comp.re()).isTrue() && isRealDivisible(comp.im()).isTrue()) {
            return S.True;
          }
          return S.False;
        }
        if (result.isReal()) {
          return isRealDivisible((IReal) result);
        }
        return S.False;
      }
      if (result.isNumericFunction()) {
        try {
          Complex evalfc = result.evalfc();
          Num re = F.num(evalfc.getReal());
          Num im = F.num(evalfc.getImaginary());
          return (isRealDivisible(re).isTrue() && isRealDivisible(im).isTrue()) //
              ? S.True
              : S.False;
        } catch (ArgumentTypeException e) {
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }

    /**
     * Return S.True or S.False if result is divisible. Return <code>F.NIL</code>, if the result
     * could not be determined.
     *
     * @param result
     * @return
     */
    private @AllowNIL IExpr isRealDivisible(IReal result) {
      if (result.isInteger()) {
        return S.True;
      }
      if (result.isNumIntValue()) {
        // return S.True;
        try {
          result.toLong();
          return S.True;
        } catch (ArithmeticException ae) {
          return F.NIL;
        }
      }
      return S.False;
    }
  }


  private static class DivisorSum extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr head = ast.arg2();
      IExpr condition = F.NIL;
      if (arg1.isInteger()) {
        IInteger n = (IInteger) arg1;
        if (n.isPositive()) {
          IAST list = n.divisors();
          if (list.isList()) {
            if (ast.isAST3()) {
              condition = ast.arg3();
            }
            // Sum( head(divisor), list-of-divisors )
            IASTAppendable sum = F.PlusAlloc(list.size() + 1);
            INumber sumNumber = F.C0;
            sum.append(sumNumber);
            for (int i = 1; i < list.size(); i++) {
              IExpr divisor = list.get(i);
              // apply condition on divisor
              if (condition.isPresent() && !engine.evalTrue(condition, divisor)) {
                continue;
              }
              IExpr term = engine.evaluate(F.unaryAST1(head, divisor));
              if (term.isNumber()) {
                sumNumber = sumNumber.plus((INumber) term);
              } else {
                sum.append(term);
              }
            }
            if (sum.argSize() == 0) {
              return sumNumber;
            }
            sum.set(1, sumNumber);
            return sum;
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
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * DivisorSigma(k, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the sum of the <code>k</code>-th powers of the divisors of <code>n</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Divisor_function">Wikipedia - Divisor function</a>
   * </ul>
   *
   * <pre>
   * &gt;&gt; DivisorSigma(0,12)
   * 6
   *
   * &gt;&gt; DivisorSigma(1,12)
   * 28
   * </pre>
   */
  private static class DivisorSigma extends AbstractFunctionOptionEvaluator
      implements IntBinaryOperator {
    @Override
    public int applyAsInt(int k, int n) {
      if (n <= 0)
        throw new IllegalArgumentException("DivisorSigma n <= 0");
      IAST list = F.ZZ(n).divisors();
      if (list.isList()) {
        int size = list.size();
        if (k == 1) {
          IInteger sum = F.C0;
          for (int i = 1; i < size; i++) {
            sum = sum.add(((IInteger) list.get(i)));
          }
          return sum.toInt();
        }

        long kl = k;

        IInteger sum = F.C0;
        for (int i = 1; i < size; i++) {
          sum = sum.add(((IInteger) list.get(i)).powerRational(kl));
        }
        return sum.toInt();
      }
      throw new IllegalArgumentException("DivisorSigma undefined");
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      boolean gaussian = options[0].isTrue();
      if (arg2.isComplex() && originalAST
          .exists(x -> x.isRuleAST() && x.first() == S.GaussianIntegers && x.second().isFalse())) {
        // a Gaussian integer with GaussianIntegers->False
        // Inappropriate parameter: `1`.
        return Errors.printMessage(S.DivisorSigma, "par",
            F.list(F.Rule(S.GaussianIntegers, S.False)), engine);
      }
      if (gaussian || arg2.isComplex()) {
        // over the Gaussian integers: the divisors are the products of powers of the prime
        // factors, each prime in the first quadrant, so the sum is the product of the sums
        // 1+p^k+p^(2*k)+...+p^(e*k)
        IAST factors;
        if (arg2.isInteger() && !arg2.isZero()) {
          IInteger n = (IInteger) arg2;
          factors = GaussianInteger.factorize(n, n.toBigNumerator(), BigInteger.ZERO);
        } else if (GaussianInteger.isGaussianInteger(arg2)) {
          IComplex c = (IComplex) arg2;
          factors = GaussianInteger.factorize(c, ((IInteger) c.re()).toBigNumerator(),
              ((IInteger) c.im()).toBigNumerator());
        } else {
          return F.NIL;
        }
        IASTAppendable product = F.TimesAlloc(factors.argSize());
        for (IExpr factor : factors) {
          IExpr p = factor.first();
          if (p.isOne() || p.isMinusOne() || p.equals(F.CI) || p.equals(F.CNI)) {
            continue;
          }
          int e = factor.second().toIntDefault();
          if (e <= 0) {
            return F.NIL;
          }
          IASTAppendable sum = F.PlusAlloc(e + 1);
          for (int a = 0; a <= e; a++) {
            sum.append(F.Power(p, F.Times(F.ZZ(a), arg1)));
          }
          product.append(sum);
        }
        return engine.evaluate(F.Expand(product.oneIdentity1()));
      }
      if (arg1.isOne() && arg2.isOne()) {
        return F.C1;
      }
      if (arg2.isInteger() && arg2.isPositive()) {
        IInteger n = (IInteger) arg2;
        return divisorSigma(arg1, n);
      }
      if (arg2.isInteger() && arg2.isNegative()) {
        // -n has the same positive divisors as n
        return divisorSigma(arg1, ((IInteger) arg2).negate());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    private static @AllowNIL IExpr divisorSigma(IExpr arg1, IInteger n) {
      IAST list = n.divisors();
      if (list.isList()) {
        int size = list.size();
        if (arg1.isOne()) {
          IInteger sum = F.C0;
          for (int i = 1; i < size; i++) {
            sum = sum.add(((IInteger) list.get(i)));
          }
          return sum;
        }
        if (arg1.isInteger()) {
          // special formula if k is integer
          IInteger k = (IInteger) arg1;
          try {
            long kl = k.toLong();

            IInteger sum = F.C0;
            for (int i = 1; i < size; i++) {
              sum = sum.add(((IInteger) list.get(i)).powerRational(kl));
            }
            return sum;
          } catch (ArithmeticException ae) {
            //
          }
        }
        // general formula
        IASTAppendable sum = F.PlusAlloc(size);
        return sum.appendArgs(size, i -> F.Power(list.get(i), arg1));
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, S.GaussianIntegers, S.False);
    }
  }


  /**
   *
   *
   * <pre>
   * EulerE(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the euler number <code>En</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Euler_number">Wikipedia - Euler number</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; EulerE(6)
   * -61
   * </pre>
   */
  private static class EulerE extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        IExpr z = ast.arg2();
        if (z.isNumEqualRational(F.C1D2)) {
          // EulerE(n)/2^(n)
          return F.Times(F.EulerE(arg1), F.Power(F.C2, F.Negate(arg1)));
        }
        if (arg1.isMathematicalIntegerNonNegative()) {
          int nMax = arg1.toMachineInt();
          if (F.isPresent(nMax)) {
            try {
              IExpr n = arg1;
              // getEulerEEvenOdd() reads index k/2 for k in 0..nMax, so half the table answers
              // every term of the sum below - and each entry it does not need is an integer with
              // thousands of digits
              ArrayList<IInteger> eulerE = eulerEList(nMax / 2);
              // https://functions.wolfram.com/Polynomials/EulerE2/27/01/0001/
              // Sum((Binomial(n,k)*EulerE(k))/(2^k*(-1/2+z)^(k-n)),{k,0,n})
              return F.sum(k -> //
              F.Times(F.Power(F.Power(F.C2, k), F.CN1),
                  F.Power(F.Plus(F.CN1D2, z), F.Plus(F.Negate(k), n)), F.Binomial(n, k),
                  getEulerEEvenOdd(eulerE, k.toIntDefault())), //
                  0, nMax, 1, //
                  true);

            } catch (IllegalArgumentException iae) {
              return Errors.printMessage(S.EulerE, iae, engine);
            }
          }
        }
        return F.NIL;
      }
      if (arg1.isInteger()) {
        int n = arg1.toIntDefault(-1);
        if (n >= 0) {
          if ((n & 0x00000001) == 0x00000001) {
            return F.C0;
          }
          n /= 2;

          // The list of all Euler numbers as a vector, n=0,2,4,....
          ArrayList<IInteger> a = eulerEList(n);

          IInteger eulerE = eulerEGet(a, n);
          if (n > 0) {
            n -= 1;
            n %= 2;
            if (n == 0) {
              eulerE = eulerE.negate();
            }
          }
          return eulerE;
        }
      }
      return F.NIL;
    }

    /**
     * Get the Euler number.
     * 
     * @param eulerEList the list of all Euler numbers as a vector for the even integer indices
     *        <code>n=0,2,4,....</code>
     * @param n
     * @return the Euler number <code>E(n)</code>
     */
    private static IInteger getEulerEEvenOdd(ArrayList<IInteger> eulerEList, int n) {
      if ((n & 0x00000001) == 0x00000001) {
        return F.C0;
      }
      n /= 2;
      IInteger eulerE = eulerEList.get(n);
      if (n > 0) {
        n -= 1;
        n %= 2;
        if (n == 0) {
          eulerE = eulerE.negate();
        }
      }
      return eulerE;
    }

    private static ArrayList<IInteger> eulerEList(int n) {
      if (n > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(n);
      }
      ArrayList<IInteger> a = new ArrayList<IInteger>();
      a.add(F.C1);
      a.add(F.C1);
      a.add(F.C5);
      a.add(AbstractIntegerSym.valueOf(61));
      set(a, n);
      return a;
    }

    /**
     * Compute a coefficient in the internal table.
     *
     * @param a list of integers
     * @param n the zero-based index of the coefficient. n=0 for the E_0 term.
     */
    protected static void set(List<IInteger> a, final int n) {
      while (n >= a.size()) {
        if (Thread.currentThread().isInterrupted()) {
          // one row is O(n) products of integers with thousands of digits: without this the table
          // outlives the deadline that asked for it and the thread runs on after the caller has
          // its $Aborted
          throw TimeoutException.TIMED_OUT;
        }
        IInteger val = F.C0;
        boolean sigPos = true;
        int thisn = a.size();
        for (int i = thisn - 1; i > 0; i--) {
          IInteger f = a.get(i);
          f = f.multiply(AbstractIntegerSym.binomial(2 * thisn, 2 * i));
          val = sigPos ? val.add(f) : val.subtract(f);
          sigPos = !sigPos;
        }
        if (thisn % 2 == 0) {
          val = val.subtract(F.C1);
        } else {
          val = val.add(F.C1);
        }
        a.add(val);
      }
    }

    /**
     * The positive Euler number at the index provided.
     *
     * @param a list of integers
     * @param n the index, non-negative.
     * @return the E_0=1, E_1=1 , E_2=5, E_3=61 etc
     */
    public static IInteger eulerEGet(List<IInteger> a, int n) {
      return a.get(n);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * EulerPhi(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * compute Euler's totient function.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href= "http://en.wikipedia.org/wiki/Euler%27s_totient_function">Wikipedia - Euler's
   * totient function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; EulerPhi(10)
   * 4
   * </pre>
   */
  private static class EulerPhi extends AbstractTrigArg1 implements IntUnaryOperator {
    @Override
    public int applyAsInt(int arg) {
      if (arg == 0) {
        return 0; // Standard definition handling or throw an exception
      }
      return F.ZZ(arg).eulerPhi().toIntDefault();
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger()) {
        try {
          return ((IInteger) arg1).eulerPhi();
        } catch (ArithmeticException e) {
          // integer to large?
        }
      } else {
        if (arg1.isProbablePrimeResult()) {
          // fungrim "cb410e"
          return F.Plus(F.CN1, arg1);
        }
        if (arg1.isPower() && arg1.exponent().isIntegerResult()
            && arg1.base().isProbablePrimeResult()) {
          IExpr p = arg1.base();
          IExpr n = arg1.exponent();
          // Power(p, n) => p^n - p^(n - 1)
          return F.Subtract(arg1, F.Power(p, F.Subtract(n, F.C1)));
        }
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
        if (negExpr.isPresent()) {
          return F.EulerPhi(negExpr);
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * ExtendedGCD(n1, n2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the extended greatest common divisor of the given integers.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Extended_Euclidean_algorithm">Wikipedia: Extended
   * Euclidean algorithm</a>
   * <li><a href= "https://en.wikipedia.org/wiki/B%C3%A9zout%27s_identity">Wikipedia: Bézout's
   * identity</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ExtendedGCD(10, 15)
   * {5,{-1,1}}
   * </pre>
   *
   * <p>
   * <code>ExtendedGCD</code> works with any number of arguments:
   *
   * <pre>
   * &gt;&gt; ExtendedGCD(10, 15, 7)
   * {1,{-3,3,-2}}
   * </pre>
   *
   * <p>
   * Compute the greatest common divisor and check the result:
   *
   * <pre>
   * &gt;&gt; numbers = {10, 20, 14};
   *
   * &gt;&gt; {gcd, factors} = ExtendedGCD(Sequence @@ numbers)
   * {2,{3,0,-2}}
   *
   * &gt;&gt; Plus @@ (numbers * factors)
   * 2
   * </pre>
   */
  private static class ExtendedGCD extends AbstractFunctionEvaluator {

    /**
     * Returns the gcd of two positive numbers plus the bezout relations
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Extended_Euclidean_algorithm">Extended Euclidean
     * algorithm</a> and See
     * <a href="http://en.wikipedia.org/wiki/B%C3%A9zout%27s_identity">Bézout's identity</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the gcd of no numbers is 0, a combination of no numbers
        return F.list(F.C0, F.CEmptyList);
      }
      if (ast.isAST1()) {
        return ast.arg1().isInteger() ? signedExtendedGCD(ast, engine) : F.NIL;
      }
      if (ast.exists(GaussianInteger::isGaussianInteger)
          && ast.forAll(x -> x.isInteger() || GaussianInteger.isGaussianInteger(x))) {
        return gaussianExtendedGCD(ast);
      }
      if (ast.forAll(x -> x.isInteger()) && !ast.forAll(x -> x.isPositive())) {
        return signedExtendedGCD(ast, engine);
      }
      IExpr arg;
      BigInteger[] gcdArgs = new BigInteger[ast.argSize()];
      for (int i = 1; i < ast.size(); i++) {
        arg = ast.get(i);
        if (!arg.isInteger()) {
          return F.NIL;
        }
        if (!((IInteger) arg).isPositive()) {
          return F.NIL;
        }
        gcdArgs[i - 1] = ((IInteger) ast.get(i)).toBigNumerator();
      }
      // all arguments are positive integers now

      try {
        BigInteger[] bezoutCoefficients = new BigInteger[ast.argSize()];
        BigInteger gcd = extendedGCD(gcdArgs, bezoutCoefficients);
        IASTAppendable subList =
            F.mapRange(0, bezoutCoefficients.length, i -> F.ZZ(bezoutCoefficients[i]));
        return F.list(F.ZZ(gcd), subList);
      } catch (ArithmeticException ae) {
        Errors.printMessage(S.ExtendedGCD, ae, engine);
      }
      return F.NIL;
    }

    private static IInteger[] gaussianParts(IExpr x) {
      if (x.isInteger()) {
        return new IInteger[] {(IInteger) x, F.C0};
      }
      IComplex c = (IComplex) x;
      return new IInteger[] {(IInteger) c.re(), (IInteger) c.im()};
    }

    private static IExpr gaussianExpr(IInteger[] g) {
      return g[1].isZero() ? g[0] : F.CC(g[0], g[1]);
    }

    /**
     * The gcd of Gaussian integers and its Bezout coefficients, from the extended Euclidean
     * algorithm with the rounded quotient of <code>Mod</code>, folded over the arguments.
     */
    private static IExpr gaussianExtendedGCD(IAST ast) {
      IInteger[] g = gaussianParts(ast.arg1());
      java.util.List<IInteger[]> coefficients = new java.util.ArrayList<IInteger[]>();
      coefficients.add(new IInteger[] {F.C1, F.C0});
      for (int i = 2; i < ast.size(); i++) {
        IInteger[][] gst = GaussianInteger.extendedGcd(g, gaussianParts(ast.get(i)));
        for (int j = 0; j < coefficients.size(); j++) {
          IInteger[] c = coefficients.get(j);
          IInteger[] s = gst[1];
          coefficients.set(j, new IInteger[] {c[0].multiply(s[0]).subtract(c[1].multiply(s[1])),
              c[0].multiply(s[1]).add(c[1].multiply(s[0]))});
        }
        coefficients.add(gst[2]);
        g = gst[0];
      }
      IASTAppendable list = F.ListAlloc(coefficients.size());
      for (IInteger[] c : coefficients) {
        list.append(gaussianExpr(c));
      }
      return F.list(gaussianExpr(g), list);
    }

    /**
     * The extended gcd of integers which may be negative or zero: the one of their absolute values,
     * with the sign of an argument on its coefficient and <code>0</code> for a zero argument.
     */
    private static @AllowNIL IExpr signedExtendedGCD(IAST ast, EvalEngine engine) {
      final int n = ast.argSize();
      java.util.List<Integer> nonZero = new java.util.ArrayList<Integer>();
      for (int i = 1; i <= n; i++) {
        if (!ast.get(i).isZero()) {
          nonZero.add(i);
        }
      }
      IInteger[] coefficients = new IInteger[n];
      java.util.Arrays.fill(coefficients, F.C0);
      if (nonZero.isEmpty()) {
        return F.list(F.C0, F.List(coefficients));
      }
      BigInteger gcd;
      if (nonZero.size() == 1) {
        int i = nonZero.get(0);
        IInteger a = (IInteger) ast.get(i);
        coefficients[i - 1] = a.isNegative() ? F.CN1 : F.C1;
        return F.list(a.abs(), F.List(coefficients));
      }
      BigInteger[] args = new BigInteger[nonZero.size()];
      for (int k = 0; k < args.length; k++) {
        args[k] = ((IInteger) ast.get(nonZero.get(k))).toBigNumerator().abs();
      }
      BigInteger[] bezout = new BigInteger[args.length];
      try {
        gcd = extendedGCD(args, bezout);
      } catch (ArithmeticException ae) {
        return F.NIL;
      }
      for (int k = 0; k < args.length; k++) {
        int i = nonZero.get(k);
        IInteger c = F.ZZ(bezout[k]);
        coefficients[i - 1] = ((IInteger) ast.get(i)).isNegative() ? c.negate() : c;
      }
      return F.list(F.ZZ(gcd), F.List(coefficients));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    /**
     * Calculate the extended GCD
     *
     * @param gcdArgs an array of positive BigInteger numbers
     * @param bezoutsCoefficients returns the Bezout Coefficients
     * @return
     */
    public static BigInteger extendedGCD(final BigInteger[] gcdArgs,
        BigInteger[] bezoutsCoefficients) {
      BigInteger factor;
      BigInteger gcd = gcdArgs[0];
      Object[] stepResult = extendedGCD(gcdArgs[1], gcd);

      gcd = (BigInteger) stepResult[0];
      bezoutsCoefficients[0] = ((BigInteger[]) stepResult[1])[0];
      bezoutsCoefficients[1] = ((BigInteger[]) stepResult[1])[1];

      for (int i = 2; i < gcdArgs.length; i++) {
        stepResult = extendedGCD(gcdArgs[i], gcd);
        gcd = (BigInteger) stepResult[0];
        factor = ((BigInteger[]) stepResult[1])[0];
        for (int j = 0; j < i; j++) {
          bezoutsCoefficients[j] = bezoutsCoefficients[j].multiply(factor);
        }
        bezoutsCoefficients[i] = ((BigInteger[]) stepResult[1])[1];
      }
      return gcd;
    }

    /** Returns the gcd of two positive numbers plus the bezout relation */
    public static Object[] extendedGCD(BigInteger numberOne, BigInteger numberTwo)
        throws ArithmeticException {
      Object[] results = new Object[2];
      BigInteger dividend;
      BigInteger divisor;
      BigInteger quotient;
      BigInteger remainder;
      BigInteger xValue;
      BigInteger yValue;
      BigInteger tempValue;
      BigInteger lastxValue;
      BigInteger lastyValue;
      BigInteger gcd = BigInteger.ONE;
      BigInteger mValue = BigInteger.ONE;
      BigInteger nValue = BigInteger.ONE;
      boolean exchange;

      remainder = BigInteger.ONE;
      xValue = BigInteger.ZERO;
      lastxValue = BigInteger.ONE;
      yValue = BigInteger.ONE;
      lastyValue = BigInteger.ZERO;
      if ((!((numberOne.signum() == 0) || (numberTwo.signum() == 0)))//
          && (((numberOne.signum() > 0) && (numberTwo.signum() > 0)))) {
        if (numberOne.compareTo(numberTwo) == 1) {
          exchange = false;
          dividend = numberOne;
          divisor = numberTwo;
        } else {
          exchange = true;
          dividend = numberTwo;
          divisor = numberOne;
        }

        BigInteger[] divisionResult = null;
        while (remainder.signum() != 0) {
          divisionResult = dividend.divideAndRemainder(divisor);
          quotient = divisionResult[0];
          remainder = divisionResult[1];

          dividend = divisor;
          divisor = remainder;

          tempValue = xValue;
          xValue = lastxValue.subtract(quotient.multiply(xValue));
          lastxValue = tempValue;

          tempValue = yValue;
          yValue = lastyValue.subtract(quotient.multiply(yValue));
          lastyValue = tempValue;
        }

        gcd = dividend;
        if (exchange) {
          mValue = lastyValue;
          nValue = lastxValue;
        } else {
          mValue = lastxValue;
          nValue = lastyValue;
        }
      } else {
        throw new ArithmeticException("ExtendedGCD contains wrong arguments");
      }
      results[0] = gcd;
      BigInteger[] values = new BigInteger[2];
      values[0] = nValue;
      values[1] = mValue;
      results[1] = values;
      return results;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * Factorial(n)
   *
   * n!
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the factorial number of the integer <code>n</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Factorial(3)
   * 6
   *
   * &gt;&gt; 4!
   * 24
   *
   * &gt;&gt; 10.5!
   * 1.1899423083962249E7
   *
   * &gt;&gt; !a! //FullForm
   * "Not(Factorial(a))"
   * </pre>
   */
  private static class Factorial extends AbstractEvaluator
      implements IFunctionExpand, INumeric, IntUnaryOperator {
    @Override
    public int applyAsInt(int n) {
      if (n < 0 || n > 12) {
        throw new ArithmeticException("Factorial out of 32-bit int bounds");
      }
      int fact = 1;
      for (int i = 2; i <= n; i++)
        fact *= i;
      return fact;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        return z.factorial();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr z = ast.arg1();
        // Gamma(1+z)
        return F.Gamma(F.Plus(F.C1, z));
      }
      return F.NIL;
    }

    @Override
    public double evalReal(double[] stack, int top, int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Num.factorial(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isInteger()) {
        if (z.isNegative()) {
          return F.CComplexInfinity;
        }
        return ((IInteger) z).factorial();
      }
      if (z.isFraction()) {
        IFraction frac = (IFraction) z;
        if (z.equals(F.C1D2)) {
          return F.Times(F.C1D2, F.Sqrt(S.Pi));
        }
        if (z.equals(F.CN1D2)) {
          return F.Sqrt(S.Pi);
        }

        if (frac.denominator().equals(F.C2)) {
          return F.Gamma(frac.inc());
        }
      }
      if (z.isDirectedInfinity()) {
        if (z.isInfinity()) {
          return F.CInfinity;
        }
        if (z.isNegativeInfinity()) {
          return S.Indeterminate;
        }
        if (z.isDirectedInfinity(F.CI) || z.isDirectedInfinity(F.CNI)) {
          return F.C0;
        }
        if (z.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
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
   * <pre>
   * <code>FactorialPower(v, n)
   * </code>
   * </pre>
   * 
   * <p>
   * The <code>FactorialPower</code> implements the falling factorial. The falling factorial
   * (sometimes called the descending factorial, falling sequential product, or lower factorial) is
   * defined as the polynomial <code>v*(v-1)*(v-2)*...*(v-n+1)</code>.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Falling_and_rising_factorials">Wikipedia - Falling
   * and rising factorials</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; FactorialPower(v,4) // FunctionExpand 
   * (-3+v)*(-2+v)*(-1+v)*v
   * </code>
   * </pre>
   */
  private static class FactorialPower extends AbstractEvaluator implements IFunctionExpand {

    /**
     * The product <code>x*(x-h)*...*(x-(n-1)*h)</code> where it is zero, and the reciprocal product
     * <code>1/((x+h)*(x+2*h)*...*(x+k*h))</code> for <code>n == -k</code>.
     *
     * @param h the step, not zero
     * @return {@link F#NIL} for a product with <code>n &gt;= 0</code> which isn't zero
     */
    private static @AllowNIL IExpr steppedFactorialPower(IRational x, IInteger n, IRational h,
        EvalEngine engine) {
      final IRational steps = x.divideBy(h);
      final boolean wholeSteps = steps.denominator().isOne();
      if (!n.isNegative()) {
        // the factor x-j*h for j == x/h
        return wholeSteps && !steps.isNegative() && steps.isLT(n) ? F.C0 : F.NIL;
      }
      if (wholeSteps && steps.isNegative() && steps.isGE(n)) {
        return F.CComplexInfinity;
      }
      final int k = n.negate().toIntDefault();
      final int iterationLimit = engine.getIterationLimit();
      if (F.isNotPresent(k)) {
        return F.NIL;
      }
      if (iterationLimit >= 0 && iterationLimit <= k) {
        IterationLimitExceeded.throwIt(k, S.FactorialPower);
      }
      return F.productRational(i -> x.add(h.multiply(F.ZZ(i))), 1, k, 1).inverse();
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg2().isInteger() && ast.arg2().isNonNegativeResult()) {
        return factorialPower2(ast.arg1(), ast.arg2(), engine);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr v = ast.arg1();
      IExpr n = ast.arg2();
      if (ast.isAST2()) {
        if (v.isInteger() && n.isInteger() && v.isNonNegativeResult() && n.isNonNegativeResult()) {
          if (((IInteger) v).isLT((IInteger) n)) {
            return F.C0;
          }
          if (v.equals(n)) {
            if (v.isZero()) {
              return F.C1;
            }
          }
        }
      }
      if (ast.isAST3()) {
        if (ast.arg3().isOne()) {
          // a step of 1 is the falling factorial
          return F.FactorialPower(v, n);
        }
        if (ast.arg3().isZero() && n.isInteger() && n.isNegative()) {
          // a step of 0 repeats the same factor
          return F.Power(v, n);
        }
        if (n.isInteger() && v.isRational() && ast.arg3().isRational() && !ast.arg3().isZero()) {
          IExpr stepped =
              steppedFactorialPower((IRational) v, (IInteger) n, (IRational) ast.arg3(), engine);
          if (stepped.isPresent()) {
            return stepped;
          }
        }
      }
      int ni = n.toIntDefault();
      if (ni == 0 && n.isInexactNumber() && ast.isAST2()) {
        // an empty product of an inexact order
        return F.CD1;
      }
      if (ni >= 0) {
        if (Config.MAX_AST_SIZE < ni) {
          ASTElementLimitExceeded.throwIt(ni);
        }
        int iterationLimit = EvalEngine.get().getIterationLimit();
        if (iterationLimit >= 0 && iterationLimit <= ni) {
          IterationLimitExceeded.throwIt(ni, ast);
        }
      } else {
        // also the integer which a numeric evaluation has turned into an inexact number
        if (n.isInteger() || (n.isReal() && ((IReal) n).isNumIntValue())) {
          if (ast.isAST2() && F.isPresent(ni) && (v.isNumber() || ni == -1)) {
            // FactorialPower(x, -k) == 1/((x+1)*(x+2)*...*(x+k)); a symbolic x only for k == 1
            int k = -ni;
            int iterationLimit = engine.getIterationLimit();
            if (iterationLimit >= 0 && iterationLimit <= k) {
              IterationLimitExceeded.throwIt(k, ast);
            }
            final IExpr base = v;
            if (base.isRational() && n.isInteger()) {
              IRational product =
                  F.productRational(i -> ((IRational) base).add(F.ZZ(i)), 1, k, 1);
              return product.isZero() ? F.CComplexInfinity : product.inverse();
            }
            // an inexact order gives an inexact power
            return F.Power(F.product(i -> F.Plus(base, i), 1, k), n.isInteger() ? F.CN1 : F.CND1);
          }
          return F.NIL;
        }
      }

      if (ast.isAST2()) {
        return factorialPower2(v, n, engine);
        //
        // IExpr result = F.C1;
        //
        // // x*(x-1)*(x-(n-1))
        // if (engine.evalLess(n, F.C0)) {
        // return F.NIL;
        // } else if (n.isZero()) {
        // return F.C1;
        // } else if (n.isOne()) {
        // return v;
        // } else {
        // if (engine.isDoubleMode()) {
        // if (!v.isMathematicalIntegerNegative()) {
        // Complex cx = v.evalfc();
        // Complex cn = n.evalfc();
        // cx = cx.add(1.0);
        // cn = cx.subtract(cn);
        // if (!(cn.isMathematicalInteger() && cn.getReal() < 0.0)) {
        // // Gamma(1+x)/Gamma(1-n+x)
        // return F.Divide(F.Gamma(F.complexNum(cx)), F.Gamma(F.complexNum(cn)));
        // }
        // }
        // double real = Double.NaN;
        // try {
        // real = v.evalf();
        // } catch (ArgumentTypeException ate) {
        // Complex temp = v.evalfc();
        // if (temp == null) {
        // return F.NIL;
        // }
        // real = temp.getReal();
        // }
        // if (Double.isNaN(real)) {
        // return F.NIL;
        // }
        // long iterationLimit = EvalEngine.get().getIterationLimit();
        // long k = 0L;
        // double dN = n.evalf();
        // double i = real - dN + 1;
        // while (real >= i) {
        // result = result.multiply(v);
        // v = v.dec();
        // real--;
        // if (k++ > iterationLimit && iterationLimit > 0) {
        // IterationLimitExceeded.throwIt(k, S.FactorialPower);
        // }
        // }
        // return result;
        // } else if (v.isExactNumber() && n.isRational()) {
        // IRational real = (IRational) ((INumber) v).re();
        // IRational dN = (IRational) n;
        // IRational i = real.subtract(dN).inc();
        // while (real.isGE(i)) {
        // result = result.multiply(v);
        // v = v.dec();
        // real = real.dec();
        // }
        // return result;
        // }
        // }
        // return F.NIL;
      }

      if (ast.isAST3()) {
        IExpr result = F.C1;
        IExpr h = ast.arg3();
        if (h.isZero()) {
          return F.Power(v, n);
        }
        // x*(x-h)* (x-(n-1)*h)
        if (engine.evalTrue(F.Less(n, F.C0))) {
          return F.NIL;
        } else if (n.isZero()) {
          return F.C1;
        } else if (n.isOne()) {
          return v;
        } else {
          if (!engine.isDoubleMode() && v.isNumber() && n.isNumber() && h.isNumber()
              && (!n.isInteger() || v.isInexactNumber() || n.isInexactNumber()
                  || h.isInexactNumber())) {
            // a number of factors which is no integer or arbitrary precision numbers: h^n*Gamma(x/h+1)/Gamma(x/h+1-n)
            IExpr ratio = F.Divide(v, h);
            return F.Times(F.Power(h, n), F.Gamma(F.Plus(F.C1, ratio)),
                F.Power(F.Gamma(F.Plus(F.C1, ratio, F.Negate(n))), F.CN1));
          }
          if (engine.isDoubleMode()) {
            if (!v.isMathematicalIntegerNegative()) {
              Complex cx = v.evalfc();
              Complex cn = n.evalfc();
              Complex ch = h.evalfc();

              Complex cxDch = cx.divide(ch);
              Complex cxDchPlus1 = cxDch.add(1.0);
              Complex cxDchPlus1SubtractN = cxDchPlus1.subtract(cn);
              Complex factor = cx.pow(cn).divide(cxDch.pow(cn));
              if (!(cxDchPlus1.isMathematicalInteger() && cxDchPlus1.getReal() < 0.0)) {
                // (x^n*Gamma(1+x/h))/((x/h)^n*Gamma(1-n+x/h))
                if (factor.getImaginary() == 0.0 && cxDchPlus1.getImaginary() == 0.0
                    && cxDchPlus1SubtractN.getImaginary() == 0.0) {
                  // real numbers have a real value
                  return F.Divide(
                      F.Times(F.num(factor.getReal()), F.Gamma(F.num(cxDchPlus1.getReal()))),
                      F.Gamma(F.num(cxDchPlus1SubtractN.getReal())));
                }
                return F.Divide(F.Times(F.complexNum(factor), F.Gamma(F.complexNum(cxDchPlus1))),
                    F.Gamma(F.complexNum(cxDchPlus1SubtractN)));
              }
            }
            double real = v.evalfNaN();
            if (Double.isNaN(real)) {
              Complex temp = v.evalfc();
              if (temp == null) {
                return F.NIL;
              }
              real = temp.getReal();
            }
            if (Double.isNaN(real)) {
              return F.NIL;
            }
            double dN = n.evalfNaN();
            double doubleH = h.evalfNaN();
            if (Double.isNaN(dN) || Double.isNaN(doubleH)) {
              return F.NIL;
            }
            if (h.isZero()) {
              while (n.isPositive()) {// engine.evalTrue(F.Greater(n, F.C0))) {
                result = result.multiply(v);
                n = n.dec();
              }
              return result;
            } else if (h.isPositive()) {// engine.evalTrue(F.Greater(h, F.C0))) {
              long iterationLimit = EvalEngine.get().getIterationLimit();
              long k = 0L;
              double i = real - (dN - 1) * doubleH;
              while (real >= i) {
                result = result.multiply(v);
                v = v.minus(h);
                real -= doubleH;
                if (k++ > iterationLimit && iterationLimit > 0) {
                  IterationLimitExceeded.throwIt(k, S.FactorialPower);
                }
              }
              return result;
            } else {
              long iterationLimit = EvalEngine.get().getIterationLimit();
              long k = 0L;
              double i = real - (dN - 1) * doubleH;
              while (real <= i) {
                result = result.multiply(v);
                v = v.minus(h);
                real -= doubleH;
                if (k++ > iterationLimit && iterationLimit > 0) {
                  IterationLimitExceeded.throwIt(k, S.FactorialPower);
                }
              }
              return result;
            }

          } else if (v.isExactNumber() && n.isRational() && h.isRational()) {
            IRational real = (IRational) ((INumber) v).re();
            IRational dN = (IRational) n;
            IRational H = (IRational) h;
            if (H.isZero()) {
              while (dN.isGT(F.C0)) {
                result = result.multiply(v);
                dN = dN.dec();
              }
              return result;
            }
            if (H.isGT(F.C0)) {
              IRational i = real.subtract(dN.dec().multiply(H));
              while (real.isGE(i)) {
                result = result.multiply(v);
                v = v.minus(H);
                real = real.subtract(H);
              }
              return result;
            }
            IRational i = real.subtract(dN.dec().multiply(H));
            while (real.isLE(i)) {
              result = result.multiply(v);
              v = v.minus(H);
              real = real.subtract(H);
            }
            return result;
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
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  /**
   *
   *
   * <pre>
   * Factorial2(n)
   *
   * n!!
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the double factorial number of the integer <code>n</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "http://en.wikipedia.org/wiki/Factorial#Double_factorial">Wikipedia - Double
   * Factorial</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Factorial2(3)
   * 3
   * </pre>
   */
  private static class Factorial2 extends AbstractEvaluator implements IFunctionExpand {
    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        // 2^(n/2)*(2/Pi)^(1/4*(1-Cos(n*Pi)))*Gamma(1+n/2)
        // Cos(n*Pi) is large for a complex n, so the powers of 2 and Pi alone over- and underflow
        IExpr halfN = F.Times(F.C1D2, n);
        return F.Times(F.Power(F.C2, halfN),
            F.Power(F.Divide(F.C2, S.Pi),
                F.Times(F.C1D4, F.Subtract(F.C1, F.Cos(F.Times(n, S.Pi))))),
            F.Gamma(F.Plus(F.C1, halfN)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        // 2^(n/2+1/4*(1-Cos(n*Pi)))*Pi^(1/4*(-1+Cos(n*Pi)))*Gamma(1+n/2)
        IExpr cosNPi = F.Cos(F.Times(n, F.Pi));
        IExpr halfN = F.Times(F.C1D2, n);
        return F.Times(F.Power(F.C2, F.Plus(halfN, F.Times(F.C1D4, F.Subtract(F.C1, cosNPi)))),
            F.Power(F.Pi, F.Times(F.C1D4, F.Plus(F.CN1, cosNPi))), F.Gamma(F.Plus(F.C1, halfN)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      long n = arg1.toLongDefault();
      if (F.isPresent(n)) {
        // the product has a factor for every second number up to Abs(n)
        final long factors = Math.abs(n / 2);
        final int iterationLimit = engine.getIterationLimit();
        if (iterationLimit >= 0 && iterationLimit < factors) {
          IterationLimitExceeded.throwIt(factors, F.Factorial2(F.ZZ(n)));
        }
        return factorial2(n);
      }

      if (arg1.isInfinity()) {
        return F.CInfinity;
      }
      if (arg1.isNegativeInfinity()) {
        return S.Indeterminate;
      }
      if (arg1.isDirectedInfinity(F.CI) || arg1.isDirectedInfinity(F.CNI)) {
        return F.CComplexInfinity;
      }
      if (arg1.isComplexInfinity()) {
        return S.Indeterminate;
      }
      return F.NIL;
    }

    private static IExpr factorial2(long n) {
      if (n < 0) {
        if ((n & 1) == 0) {
          // n is even and negative => ComplexInfinity
          return F.CComplexInfinity;
        }
        // n is odd and negative
        if (n >= -35) {
          if (n == -1) {
            return F.C1;
          }
          long sign = (((-n + 1) % 4) == 0) ? -1 : 1;
          return F.QQ(sign, FACTORIAL2_34[(int) (-n - 2L)]);
        }
        BigInteger result = BigInteger.ONE;
        for (long i = -1; i > n; i -= 2) {
          result = result.multiply(BigInteger.valueOf(i));
        }
        return F.QQ(BigInteger.ONE, result);
      }
      if (n < 34) {
        return AbstractIntegerSym.valueOf(FACTORIAL2_34[(int) n]);
      }
      BigInteger result;
      final int start;
      if ((n & 1) == 0) { // is even
        start = 34;
        result = BigInteger.valueOf(FACTORIAL2_34[32]);
      } else {
        start = 35;
        result = BigInteger.valueOf(FACTORIAL2_34[33]);
      }
      // final int start = ((n & 1) == 0) ? 2 : 3;
      for (long i = start; i <= n; i += 2) {
        result = result.multiply(BigInteger.valueOf(i));
      }
      return F.ZZ(result);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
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
   * FactorInteger(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the factorization of <code>n</code> as a list of factors and exponents.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; FactorInteger(990)
   * {{2,1},{3,2},{5,1},{11,1}}
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt;&gt; FactorInteger(341550071728321)
   * {{10670053,1},{32010157,1}}
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt; factors = FactorInteger(2010)
   * {{2, 1}, {3, 1}, {5, 1}, {67, 1}}
   * </pre>
   *
   * <p>
   * To get back the original number:
   *
   * <pre>
   * &gt;&gt; Times @@ Power @@@ factors
   * 2010
   * </pre>
   *
   * <p>
   * <code>FactorInteger</code> factors rationals using negative exponents:
   *
   * <pre>
   * &gt;&gt; FactorInteger(2010 / 2011)
   * {{2, 1}, {3, 1}, {5, 1}, {67, 1}, {2011, -1}}
   * </pre>
   */
  public static class FactorInteger extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() >= 2 && ast.size() <= 4) {
        IExpr arg1 = ast.arg1();
        if (ast.size() == 2) {
          if (arg1.isRational()) {
            return ((IRational) arg1).factorInteger();
          }
          if (arg1.isComplex()) {
            // a Gaussian rational which isn't real is factored over the Gaussian integers
            return gaussianFactors(arg1);
          }
          return F.NIL;
        }
        if (!ast.arg2().isRuleAST()) {
          // FactorInteger(n, k)
          IExpr kSpec = ast.arg2();
          if (ast.size() > 3) {
            // FactorInteger(n, 1, options)
            if (kSpec.isOne() && ast.arg3().isRuleAST() && arg1.isNumber()) {
              return F.list(F.list(arg1, F.C1));
            }
            return F.NIL;
          }
          if (!arg1.isRational()) {
            return F.NIL;
          }
          if (kSpec == S.All || kSpec == S.Automatic || kSpec.isInfinity() || arg1.isZero()
              || arg1.isOne()) {
            return ((IRational) arg1).factorInteger();
          }
          int k = kSpec.toIntDefault();
          if (F.isNotPresent(k) && kSpec.isInteger() && kSpec.isPositive()) {
            // more factors than any number has
            k = Integer.MAX_VALUE;
          }
          if (k <= 0) {
            return F.NIL;
          }
          if (k == 1) {
            return F.list(F.list(arg1, F.C1));
          }
          return partialFactorization((IRational) arg1, k);
        }
        if (ast.size() == 3) {
          final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
          if (options.isUnknownOption()) {
            return F.NIL;
          }
          IExpr option = options.getOption(S.GaussianIntegers);
          if (arg1.isComplex()) {
            // a number which isn't real is factored over the Gaussian integers, whatever the
            // option says
            return gaussianFactors(arg1);
          }
          if (option.isTrue() && arg1.isRational()) {
            if (arg1.isOne() || arg1.isZero()) {
              // the factorizations of 0 and 1 are {{0, 1}} and {{1, 1}}, like over the integers
              return ((IRational) arg1).factorInteger();
            }
            if (arg1.isInteger()) {
              return GaussianInteger.factorize((IInteger) arg1,
                  ((IInteger) arg1).toBigNumerator(), BigInteger.ZERO);
            }
            return GaussianInteger.factorizeRational((IRational) arg1, F.C0);
          }
          if (option.isFalse() && arg1.isRational()) {
            return ((IRational) arg1).factorInteger();
          }
        }
      }
      return F.NIL;
    }


    /** The factors of a Gaussian rational number over the Gaussian integers. */
    private static IExpr gaussianFactors(IExpr arg1) {
      IComplex c = (IComplex) arg1;
      IRational real = c.getRealPart();
      IRational imaginary = c.getImaginaryPart();
      if (real.isInteger() && imaginary.isInteger()) {
        return GaussianInteger.factorize(c, ((IInteger) real).toBigNumerator(),
            ((IInteger) imaginary).toBigNumerator());
      }
      return GaussianInteger.factorizeRational(real, imaginary);
    }

    /** Primes below this bound are found by trial division; the rest form the cofactor. */
    private static final BigInteger TRIAL_BOUND = BigInteger.valueOf(65536);

    private static final int[] TRIAL_PRIMES = PrimeCount.primesUpTo(65535);

    /**
     * The factorization of <code>q</code> into at most <code>k</code> factors for the numerator and
     * for the denominator. The largest prime powers are kept; the smallest are multiplied into
     * one factor with exponent 1. A cofactor without prime factors below <code>2^16</code> stays
     * one factor unless there is room to split it: then prime factors are split off one by one, in
     * the order they are found and not necessarily the smallest first, without factoring the rest
     * completely. A rest which is a prime power is given as that prime with its exponent.
     */
    private static IExpr partialFactorization(IRational q, int k) {
      if (q.isZero() || q.isOne() || q.isMinusOne()) {
        return q.factorInteger();
      }
      // an entry is {numerator of the base, exponent, denominator of the base}
      List<BigInteger[]> entries = new ArrayList<BigInteger[]>();
      BigInteger[] merged = new BigInteger[2];
      int numeratorCount = partialFactors(q.toBigNumerator().abs(), k, false, entries, merged);
      partialFactors(q.toBigDenominator(), k, true, entries, merged);
      if (q.isNegative()) {
        if (merged[0] != null) {
          merged[0] = merged[0].negate();
        } else if (merged[1] != null) {
          merged[1] = merged[1].negate();
        } else if (numeratorCount == 0) {
          entries.add(new BigInteger[] {BigInteger.ONE.negate(), BigInteger.ONE, BigInteger.ONE});
        } else {
          // without a merged factor the sign goes into the largest numerator factor
          BigInteger[] largest = null;
          for (BigInteger[] e : entries) {
            if (e[1].signum() > 0 && (largest == null || e[0].compareTo(largest[0]) > 0)) {
              largest = e;
            }
          }
          largest[0] = largest[0].pow(largest[1].intValueExact()).negate();
          largest[1] = BigInteger.ONE;
        }
      }
      if (merged[0] != null) {
        entries.add(new BigInteger[] {merged[0], BigInteger.ONE, BigInteger.ONE});
      }
      if (merged[1] != null) {
        if (merged[1].signum() > 0) {
          entries.add(new BigInteger[] {merged[1], BigInteger.ONE.negate(), BigInteger.ONE});
        } else {
          // with the sign the merged denominator is the base -1/m with exponent 1
          entries.add(
              new BigInteger[] {BigInteger.ONE.negate(), BigInteger.ONE, merged[1].negate()});
        }
      }
      // sort by the value of the base
      entries.sort((x, y) -> x[0].multiply(y[2]).compareTo(y[0].multiply(x[2])));
      IASTAppendable result = F.ListAlloc(entries.size());
      for (BigInteger[] e : entries) {
        result.append(F.list(F.QQ(F.ZZ(e[0]), F.ZZ(e[2])), F.ZZ(e[1])));
      }
      return result;
    }

    /**
     * Appends the factors of <code>n &gt; 1</code> to <code>entries</code>; a product of merged
     * small factors goes to <code>merged[0]</code> (<code>merged[1]</code> for the denominator).
     * Only primes below <code>2^16</code> are divided out; prime factors of the cofactor are split
     * off only while there is room for the rest.
     *
     * @return the number of factors including the merged one
     */
    private static int partialFactors(BigInteger n, int k, boolean denominator,
        List<BigInteger[]> entries, BigInteger[] merged) {
      if (n.equals(BigInteger.ONE)) {
        return 0;
      }
      BigInteger sign = denominator ? BigInteger.ONE.negate() : BigInteger.ONE;
      List<BigInteger[]> small = new ArrayList<BigInteger[]>();
      BigInteger cofactor = trialDivision(n, sign, small);
      boolean hasCofactor = !cofactor.equals(BigInteger.ONE);
      int count = small.size() + (hasCofactor ? 1 : 0);
      if (count <= k) {
        entries.addAll(small);
        if (!hasCofactor) {
          return small.size();
        }
        int room = k - small.size();
        if (room == 1) {
          entries.add(new BigInteger[] {cofactor, sign, BigInteger.ONE});
          return count;
        }
        // split off one prime power after the other while there is room for the rest; the
        // rest isn't factored, so a hard cofactor doesn't block a small prime factor
        BigInteger rest = cofactor;
        int factors = small.size();
        while (room > 1 && !rest.equals(BigInteger.ONE)
            && !MachinePrime.isProbablePrime(rest, 32)) {
          BigInteger p = Primality.primeDivisor(rest);
          int e = 0;
          BigInteger[] qr = rest.divideAndRemainder(p);
          while (qr[1].signum() == 0) {
            rest = qr[0];
            e++;
            qr = rest.divideAndRemainder(p);
          }
          entries.add(new BigInteger[] {p, BigInteger.valueOf(e).multiply(sign), BigInteger.ONE});
          factors++;
          room--;
        }
        if (!rest.equals(BigInteger.ONE)) {
          // a rest which is a power of a prime gets that prime and its exponent
          BigInteger[] power = Primality.perfectPower(rest, 2);
          if (power[1].compareTo(BigInteger.ONE) > 0
              && MachinePrime.isProbablePrime(power[0], 32)) {
            entries.add(new BigInteger[] {power[0], power[1].multiply(sign), BigInteger.ONE});
          } else {
            entries.add(new BigInteger[] {rest, sign, BigInteger.ONE});
          }
          factors++;
        }
        return factors;
      }
      // k >= 2: keep the cofactor and the largest small prime powers; merge the smallest
      int keep = k - 1 - (hasCofactor ? 1 : 0);
      if (hasCofactor) {
        entries.add(new BigInteger[] {cofactor, sign, BigInteger.ONE});
      }
      BigInteger product = BigInteger.ONE;
      for (int i = 0; i < small.size(); i++) {
        BigInteger[] e = small.get(i);
        if (i >= small.size() - keep) {
          entries.add(e);
        } else {
          product = product.multiply(e[0].pow(e[1].abs().intValueExact()));
        }
      }
      merged[denominator ? 1 : 0] = product;
      return k;
    }

    /**
     * Divides the primes below <code>2^16</code> out of <code>n</code> and appends them as
     * <code>{p, sign*e, 1}</code> to <code>small</code>.
     *
     * @return the cofactor without prime factors below <code>2^16</code>
     */
    private static BigInteger trialDivision(BigInteger n, BigInteger sign,
        List<BigInteger[]> small) {
      BigInteger rest = n;
      for (int p : TRIAL_PRIMES) {
        if (rest.bitLength() < 64) {
          long r = rest.longValue();
          if ((long) p * p > r) {
            break;
          }
          int e = 0;
          while (r % p == 0) {
            r /= p;
            e++;
          }
          if (e > 0) {
            small.add(new BigInteger[] {BigInteger.valueOf(p),
                BigInteger.valueOf(e).multiply(sign), BigInteger.ONE});
            rest = BigInteger.valueOf(r);
          }
          continue;
        }
        BigInteger bp = BigInteger.valueOf(p);
        int e = 0;
        BigInteger[] qr = rest.divideAndRemainder(bp);
        while (qr[1].signum() == 0) {
          rest = qr[0];
          e++;
          qr = rest.divideAndRemainder(bp);
        }
        if (e > 0) {
          small.add(new BigInteger[] {bp, BigInteger.valueOf(e).multiply(sign), BigInteger.ONE});
        }
      }
      if (rest.compareTo(TRIAL_BOUND) < 0 && !rest.equals(BigInteger.ONE)) {
        // a prime below 2^16 is left
        small.add(new BigInteger[] {rest, sign, BigInteger.ONE});
        return BigInteger.ONE;
      }
      return rest;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, F.list(F.Rule(S.GaussianIntegers, S.False)));
    }
  }


  /**
   *
   *
   * <pre>
   * Fibonacci(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Fibonacci number of the integer <code>n</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Fibonacci(0)
   * 0
   *
   * &gt;&gt; Fibonacci(1)
   * 1
   *
   * &gt;&gt; Fibonacci(10)
   * 55
   *
   * &gt;&gt; Fibonacci(200)
   * 280571172992510140037611932413038677189525
   * </pre>
   */
  private static class Fibonacci extends AbstractFunctionEvaluator
      implements IFunctionExpand, IntUnaryOperator {
    @Override
    public int applyAsInt(int n) {
      // 46th Fibonacci is 1,836,311,903. 47th exceeds Integer.MAX_VALUE
      if (n < 0 || n > 46) {
        throw new ArithmeticException("Fibonacci out of 32-bit int bounds");
      }
      return AbstractIntegerSym.fibonacci(n).toIntDefault();
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        if (n.isPlus() && n.first().isInteger()) {
          IASTAppendable[] filter = ((IAST) n).filter(x -> x.isInteger());
          if (filter[0].argSize() > 0) {
            IExpr m = filter[0].oneIdentity0();
            n = filter[1].oneIdentity0();
            if (n.isIntegerResult()) {
              // Fibonacci(m_Integer+n_) := ((1/2)*Fibonacci(m)*LucasL(n) +
              // (1/2)*Fibonacci(n)*LucasL(m)) /; Element(n, Integers)
              return F.Plus(F.Times(F.C1D2, F.Fibonacci(m), F.LucasL(n)),
                  F.Times(F.C1D2, F.Fibonacci(n), F.LucasL(m)));
            }
          }
        }
        // ((1/2*(1+Sqrt(5)))^n-(2/(1+Sqrt(5)))^n*Cos(n*Pi))/Sqrt(5)
        IExpr v1 = F.Plus(F.C1, F.CSqrt5);
        return F.Times(F.C1DSqrt5,
            F.Plus(F.Times(F.Power(F.C1D2, n), F.Power(v1, n)), F.Times(F.CN1, F.Power(F.C2, n),
                F.Power(F.Power(v1, F.CN1), n), F.Cos(F.Times(n, F.Pi)))));
      }
      if (ast.isAST2() && !ast.arg1().isIntegerResult()) {
        final IExpr n = ast.arg1();
        final IExpr z = ast.arg2();
        // (((z+Sqrt(4+z^2))/2)^n-(2/(z+Sqrt(4+z^2)))^n*Cos(n*Pi))/Sqrt(4+z^2)
        final IExpr square = engine.evaluate(F.Plus(F.C4, F.Sqr(z)));
        if (square.isPossibleZero(true)) {
          // Fibonacci(n,2*I) is finite for an integer n
          return F.NIL;
        }
        final IExpr root = F.Sqrt(square);
        final IExpr v1 = F.Plus(z, root);
        return F.Times(F.Power(root, F.CN1),
            F.Subtract(F.Times(F.Power(F.C1D2, n), F.Power(v1, n)),
                F.Times(F.Power(F.C2, n), F.Power(v1, F.Negate(n)), F.Cos(F.Times(n, F.Pi)))));
      }
      return F.NIL;
    }

    /**
     * Fibonacci sequence. Algorithm in <code>O(log(n))</code> time.F See:
     * <a href= "https://www.rosettacode.org/wiki/Fibonacci_sequence#Iterative_28"> Roseatta code:
     * Fibonacci sequence.</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        int n = arg1.toIntDefault();
        if (n > Integer.MIN_VALUE) {
          if (ast.isAST2()) {
            if (ast.arg2().isSymbol() || ast.arg2().isNumber() || ast.arg2().isAST()) {
              return fibonacciPolynomialIterative(n, ast.arg2(), ast, engine);
            }
            return F.NIL;
          }
          return AbstractIntegerSym.fibonacci(n);
        }
        if (ast.isAST1()) {
          return indexOverflow(engine);
        }
      } else if (arg1.isInexactNumber()) {
        final IInexactNumber n = (IInexactNumber) arg1;
        if (ast.isAST2() && ast.arg2().isInexactNumber()) {
          final IInexactNumber x = (IInexactNumber) ast.arg2();
          return n.fibonacci(x);
          // INumber x = ((INumber) ast.arg2()).evaluatePrecision(engine);
          // return
          // // [$ ((x + Sqrt(4 + x^2))^n/2^n - (2^n*Cos(n*Pi))/(x + Sqrt(4 + x^2))^n)/Sqrt(4 + x^2)
          // $]
          // F.Times(F.Power(F.Plus(F.C4, F.Sqr(x)), F.CN1D2),
          // F.Plus(
          // F.Times(F.Power(F.Power(F.C2, n), F.CN1),
          // F.Power(F.Plus(x, F.Sqrt(F.Plus(F.C4, F.Sqr(x)))), n)),
          // F.Times(F.CN1, F.Power(F.C2, n),
          // F.Power(F.Power(F.Plus(x, F.Sqrt(F.Plus(F.C4, F.Sqr(x)))), n), F.CN1),
          // F.Cos(F.Times(n, S.Pi))))); // $$;
        }

        return
        // [$ ( GoldenRatio^n - Cos(Pi*n) * GoldenRatio^(-n) ) / Sqrt(5) $]
        F.Times(F.C1DSqrt5, F.Plus(F.Power(S.GoldenRatio, n),
            F.Times(F.CN1, F.Power(S.GoldenRatio, F.Negate(n)), F.Cos(F.Times(S.Pi, n))))); // $$;
      }
      return F.NIL;
    }

    /**
     * The result for an index beyond the machine integers: a number of more than a billion digits,
     * which can't be represented.
     */
    static IExpr indexOverflow(EvalEngine engine) {
      // Overflow occurred in computation.
      Errors.printMessage(S.General, "ovfl", F.CEmptyList, engine);
      return F.Overflow();
    }

    /**
     * Create Fibonacci polynomial with iteration.
     *
     * @param n an integer <code>n >= 0</code>
     * @param x the variable expression of the polynomial
     * @return
     */
    public IExpr fibonacciPolynomialIterative(int n, IExpr x, IAST ast, final EvalEngine engine) {
      int iArg = n;
      if (n < 0) {
        n *= (-1);
      }
      if (n > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(n);
      }
      IExpr previousFibonacci = F.C0;
      IExpr fibonacci = F.C1;
      if (n == 0) {
        return previousFibonacci;
      }
      if (n == 1) {
        return fibonacci;
      }

      int iterationLimit = engine.getIterationLimit();
      if (iterationLimit >= 0 && iterationLimit <= n) {
        IterationLimitExceeded.throwIt(n, ast);
      }
      for (int i = 1; i < n; i++) {
        IExpr temp = fibonacci;
        if (fibonacci.isPlus()) {
          fibonacci = fibonacci.mapThread(F.Times(x, F.Slot1), 2);
        } else {
          fibonacci = F.Times(x, fibonacci);
        }
        fibonacci = S.Expand.of(engine, F.Plus(fibonacci, previousFibonacci));
        previousFibonacci = temp;
      }
      if (iArg < 0 && ((iArg & 0x00000001) == 0x00000000)) {
        return F.Negate(fibonacci);
      }

      return fibonacci;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  private static class FindLinearRecurrence extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        // a recurrence of order l is fitted to 2*l terms, which every list allows; at least one
        // more term must confirm it
        int n = arg1.argSize();
        int order = (n - 1) / 2;
        if (ast.isAST2()) {
          // FindLinearRecurrence(list, maximumOrder)
          int maximumOrder = ast.arg2().toIntDefault();
          if (maximumOrder < 1) {
            return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 2, engine);
          }
          order = Math.min(order, maximumOrder);
        }
        if (order < 1) {
          return F.NIL;
        }
        ISeqBase seq = Sequences.sequence(arg1);
        IAST result = seq.find_linear_recurrence(n, F.ZZ(order), F.NIL);
        if (result.isPresent() && result.isEmpty()) {
          return F.NIL;
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   *
   *
   * <pre>
   * FrobeniusNumber({a1, ... ,aN})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Frobenius number of the nonnegative integers <code>{a1, ... ,aN}</code>
   *
   * </blockquote>
   *
   * <p>
   * The Frobenius problem, also known as the postage-stamp problem or the money-changing problem,
   * is an integer programming problem that seeks nonnegative integer solutions to <code>
   * x1*a1 + ... + xN*aN = M</code> where <code>ai</code> and <code>M</code> are positive integers.
   * In particular, the Frobenius number <code>FrobeniusNumber({a1, ... ,aN})</code>, is the largest
   * <code>M</code> so that this equation fails to have a solution.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Coin_problem">Wikipedia - Coin problem</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FrobeniusNumber({1000, 1476, 3764, 4864, 4871, 7773})
   * 47350
   * </pre>
   */
  private static class FrobeniusNumber extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      BigInteger[] array = Validate.checkListOfBigIntegers(ast, ast.arg1(), true, engine);
      if (array != null && array.length > 0) {
        if (array.length == 1) {
          return F.CInfinity;
        }
        BigInteger gcd = BigIntegerSym.gcd(array);
        if (!gcd.equals(BigInteger.ONE)) {
          return F.CInfinity;
        }
        BigInteger result = org.matheclipse.core.frobenius.FrobeniusNumber.frobeniusNumber(array);
        return F.ZZ(result);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * FromContinuedFraction({n1, n2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the number which represents the continued fraction list <code>{n1, n2, ...}</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FromContinuedFraction({2,3,4,5})
   * 157/68
   *
   * &gt;&gt; ContinuedFraction(157/68)
   * {2,3,4,5}
   * </pre>
   */
  private static final class FromContinuedFraction extends AbstractEvaluator {

    /**
     * Convert a list of numbers to a fraction. See
     * <a href="http://en.wikipedia.org/wiki/Continued_fraction">Continued fraction</a>
     *
     * @see org.matheclipse.core.reflection.system.ContinuedFraction
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        IAST list = (IAST) ast.arg1();
        if (list.size() > 1) {
          try {
            IExpr period = list.last();
            if (period.isNonEmptyList()) {
              if (!((IAST) period).forAll(x -> x.isInteger())) {
                // Unable to determine the appropriate root for the periodic continued fraction.
                return Errors.printMessage(S.FromContinuedFraction, "root", F.CEmptyList, engine);
              }
              IExpr solution = periodicRoot((IAST) period, engine);
              if (solution.isPresent()) {
                ISymbol x = F.Dummy();
                IASTMutable nonPeriodicPart = list.setAtCopy(list.argSize(), x);
                IExpr nonPeriodReduced = continuedFractionReduce(nonPeriodicPart, engine);
                if (nonPeriodReduced.isPresent()) {
                  return radSimplify(F.subst(nonPeriodReduced, arg -> arg.equals(x), solution),
                      engine);
                }
              }
              // Unable to determine the appropriate root for the periodic continued fraction.
              return Errors.printMessage(S.FromContinuedFraction, "root", F.CEmptyList, engine);
            }

            final IExpr value = continuedFractionReduce(list, engine);
            if (value.isComplexInfinity() && list.forAll(x -> x.isReal())) {
              // Infinite expression `1` encountered.
              Errors.printMessage(S.Divide, "infy", F.List(F.stringx("1/0")), engine);
            }
            return value;
          } catch (ArithmeticException aex) {
            // java.lang.ArithmeticException: Inverse root of zero
            // at org.apfloat.ApfloatMath.inverseRoot(ApfloatMath.java:280)
            Errors.printMessage(S.FromContinuedFraction, aex, engine);
          }
        }
      }
      return F.NIL;
    }

    /**
     * The value <code>y</code> of a purely periodic continued fraction. The period
     * <code>n1, n2, ...</code> gives <code>y == n1+1/(n2+1/(...+1/y)) == (a*y+b)/(c*y+d)</code>, a
     * quadratic equation with the exact coefficients of the product of the matrices
     * <code>{{n, 1}, {1, 0}}</code>.
     *
     * @param period a list of integers
     * @return the root with the positive square root if no integer is negative, and the one with the
     *         negative square root otherwise, or {@link F#NIL} if every number is a solution
     */
    private static @AllowNIL IExpr periodicRoot(IAST period, EvalEngine engine) {
      BigInteger a = BigInteger.ONE;
      BigInteger b = BigInteger.ZERO;
      BigInteger c = BigInteger.ZERO;
      BigInteger d = BigInteger.ONE;
      boolean nonNegative = true;
      for (IExpr element : period) {
        final BigInteger n = ((IInteger) element).toBigNumerator();
        nonNegative &= n.signum() >= 0;
        final BigInteger a1 = a.multiply(n).add(b);
        final BigInteger c1 = c.multiply(n).add(d);
        b = a;
        d = c;
        a = a1;
        c = c1;
      }
      // c*y^2 - p*y - b == 0
      BigInteger p = a.subtract(d);
      if (c.signum() == 0) {
        return p.signum() == 0 ? F.NIL : F.QQ(b.negate(), p);
      }
      // without the common factor the discriminant is the one of the value, and not of the period
      BigInteger gcd = c.gcd(p).gcd(b);
      if (c.signum() < 0) {
        gcd = gcd.negate();
      }
      c = c.divide(gcd);
      p = p.divide(gcd);
      b = b.divide(gcd);
      final BigInteger discriminant = p.multiply(p).add(c.multiply(b).shiftLeft(2));
      final IExpr sqrt = F.Sqrt(F.ZZ(discriminant));
      return engine.evaluate(F.Times(F.QQ(BigInteger.ONE, c.shiftLeft(1)),
          F.Plus(F.ZZ(p), nonNegative ? sqrt : F.Negate(sqrt))));
    }

    /**
     * Rationalize the denominator of the <code>expr</code> by removing square roots. This method
     * handles only very simple cases.
     *
     * <p>
     * <b>Note:</b> the expression returned from <code>radSimplify</code> must be used with caution
     * since if the denominator contains symbols, it will be possible to make substitutions that
     * violate the assumptions of the simplification process: that for a denominator matching
     * <code>a + b*sqrt(c), a != +/-b*sqrt(c)</code>.
     *
     * @param expr the expression which denominator should be rationalized
     * @param engine
     * @return
     */
    private static IExpr radSimplify(IExpr expr, EvalEngine engine) {
      expr = S.Together.of(engine, expr);
      IExpr numerator = S.Numerator.of(engine, expr);
      IExpr denominator = S.Expand.of(engine, F.Denominator(expr));
      if (!denominator.isFree(x -> x.isSqrt(), false)) {
        if (denominator.isPlus2()) {
          IASTMutable plus = ((IAST) denominator).setAtCopy(2, denominator.second().negate());
          IExpr squared = S.Expand.of(plus.times(denominator));
          IExpr newNumerator = S.Expand.of(plus.times(numerator));
          expr = F.Times(newNumerator, F.Power(squared, F.CN1));
        } else if (denominator.isTimes() || denominator.isSqrt()) {
          IAST timesAST = ((IAST) denominator);
          IExpr squared = timesAST.times(timesAST);
          expr = F.Times(numerator, timesAST, F.Power(squared, F.CN1));
        }
      }
      return S.Simplify.of(engine, expr);
    }

    /**
     * Reduce a continued fraction to a rational or quadratic irrational.
     *
     * <p>
     * Compute the rational or quadratic irrational number from its terminating or periodic
     * continued fraction expansion.
     *
     * @param continuedFractionList the list of integers
     * @param engine
     * @return
     */
    private static @AllowNIL IExpr continuedFractionReduce(IAST continuedFractionList, EvalEngine engine) {
      try {
        int size = continuedFractionList.argSize();
        if (continuedFractionList.forAll(x -> x.isReal())) {
          IExpr result = continuedFractionList.get(size--);
          for (int i = size; i >= 1; i--) {
            if (result.isZero() || !result.isNumber()) {
              // 1/0 is ComplexInfinity, and its reciprocal 0 again
              result = engine.evalQuiet(
                  F.Plus(continuedFractionList.get(i), F.Power(result, F.CN1)));
              continue;
            }
            result = continuedFractionList.get(i).plus(result.power(-1));
          }
          return result;
        }
        IExpr result = continuedFractionList.get(size--);
        for (int i = size; i >= 1; i--) {
          result = engine
              .evaluate(F.Together(F.Plus(continuedFractionList.get(i), F.Power(result, F.CN1))));
        }
        return result;
      } catch (ValidateException ve) {
        Errors.printMessage(S.FromContinuedFraction, ve, engine);
        return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static class GoldbachList extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int maxPairs = Integer.MAX_VALUE;
      if (ast.isAST2()) {
        maxPairs = ast.arg2().toMachineInt();
        if (maxPairs <= 0) {
          return F.NIL;
        }
      }
      if (ast.arg1().isInteger()) {
        IInteger n = (IInteger) ast.arg1();
        if (n.isOdd()) {
          return F.CEmptyList;
        }
        IInteger nHalf = n.div(F.C2);
        if (maxPairs == Integer.MAX_VALUE && F.isNotPresent(nHalf.toIntDefault())) {
          // Asked for every pair, the search runs the whole way to n/2 with a primality test per
          // odd number on the way, and the list it would build is longer than anything that could
          // hold it. Asked for a few, it stops at the first ones found, which is why the bound is
          // only checked here - GoldbachList(3325581707333960528, 1) answers at once.
          // Java int value greater equal `1` expected instead of `2`.
          return Errors.printMessage(S.GoldbachList, "intjava", F.list(F.C0, nHalf), engine);
        }
        IASTAppendable list = F.ListAlloc(7);
        long steps = 0;
        // the candidates are 2 (only 4 has the pair {2,2}) and then the odd numbers
        for (IInteger i = F.C2; nHalf.isGE(i); i = i.isEven() ? F.C3 : i.add(2)) {
          if ((++steps & INTERRUPT_CHECK_MASK) == 0 && Thread.currentThread().isInterrupted()) {
            // a search over a billion candidates outlives the deadline that started it, and the
            // thread would go on running after the caller already has its $Aborted
            throw TimeoutException.TIMED_OUT;
          }
          if (i.isProbablePrime()) {
            IInteger j = n.subtract(i);
            if (j.isProbablePrime()) {
              list.append(F.List(i, j));
              if (list.argSize() >= maxPairs) {
                break;
              }
            }
          }
        }
        return list;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  private static class Hyperfactorial extends AbstractEvaluator {

    /**
     * The largest magnitude of an integer-valued machine number whose hyperfactorial is a machine
     * number.
     */
    private static final int MACHINE_LIMIT = 23;

    /**
     * The largest magnitude of a negative integer-valued arbitrary precision number whose
     * hyperfactorial is computed as an exact product.
     */
    private static final int APFLOAT_LIMIT = 200;

    /**
     * The product <code>1^1*2^2*...*n^n</code> for <code>n &gt;= 0</code>. For negative
     * <code>n</code> it is continued by <code>(-1)^Floor(-n/2)*Hyperfactorial(-n-1)</code>.
     */
    private static IInteger hyperfactorial(int n, EvalEngine engine) {
      if (n < 0) {
        IInteger h = hyperfactorial(-n - 1, engine);
        return ((-n / 2) & 1) == 1 ? h.negate() : h;
      }
      // the product has about Sum(k*Log2(k), {k, 2, n}) bits
      double bits = 0.0;
      for (int k = 2; k <= n; k++) {
        bits += k * Math.log(k) / Math.log(2.0);
        if (bits > Config.MAX_BIT_LENGTH) {
          BigIntegerLimitExceeded.throwIt((long) bits);
        }
      }
      BigInteger result = BigInteger.ONE;
      for (int k = 2; k <= n; k++) {
        engine.checkTimeLimit();
        result = result.multiply(BigInteger.valueOf(k).pow(k));
      }
      return F.ZZ(result);
    }

    /** The digits added to the precision of an arbitrary precision argument while calculating. */
    private static final long GUARD_DIGITS = 10L;

    /**
     * <code>E^(z*LogGamma(z+1))/BarnesG(z+1)</code>. For an arbitrary precision <code>z</code> it
     * is calculated with more digits than <code>z</code> has, because the quotient loses digits,
     * and rounded to the precision of <code>z</code>.
     */
    private static IExpr numericHyperfactorial(INumber z, EvalEngine engine) {
      if (z.isMachineNumber()) {
        IExpr z1 = F.Plus(F.C1, z);
        return F.Divide(F.Exp(F.Times(z, F.LogGamma(z1))), F.BarnesG(z1));
      }
      final Apcomplex value = z.apcomplexValue();
      final long precision = value.precision();
      final long digits =
          Math.max(precision, Math.min(precision + GUARD_DIGITS, Config.MAX_PRECISION_APFLOAT));
      // the exact value of z: a number of the working precision would be rounded back to the
      // precision of the evaluation it occurs in
      IExpr re = exactValue(new java.math.BigDecimal(value.real().toString(true)));
      IExpr exact = z.isReal() ? re
          : F.Complex(re, exactValue(new java.math.BigDecimal(value.imag().toString(true))));
      IExpr z1 = F.Plus(F.C1, exact);
      IExpr result;
      final boolean numericMode = engine.isNumericMode();
      try {
        // in the numeric mode of the argument N keeps its precision
        engine.setNumericMode(false);
        result =
            engine.evalN(F.Divide(F.Exp(F.Times(exact, F.LogGamma(z1))), F.BarnesG(z1)), digits);
      } finally {
        engine.setNumericMode(numericMode);
      }
      if (!result.isNumber()) {
        return result;
      }
      Apcomplex rounded = ((INumber) result).apcomplexValue().precision(precision);
      return result.isReal() ? ApfloatNum.valueOf(rounded.real()) : ApcomplexNum.valueOf(rounded);
    }

    /** The rational number with the value of <code>decimal</code>. */
    private static IExpr exactValue(java.math.BigDecimal decimal) {
      if (decimal.scale() <= 0) {
        return F.ZZ(decimal.toBigIntegerExact());
      }
      return F.QQ(decimal.unscaledValue(), BigInteger.TEN.pow(decimal.scale()));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        int n = arg1.toIntDefault();
        return F.isPresent(n) ? hyperfactorial(n, engine) : F.NIL;
      }
      if (arg1.isMachineNumber() && arg1.isReal() && arg1.isNumIntValue()) {
        // the exact product, without the rounding of the Gamma function formula
        int n = arg1.toIntDefault();
        if (F.isPresent(n) && Math.abs(n) <= MACHINE_LIMIT) {
          double value = hyperfactorial(n, engine).doubleValue();
          if (Double.isFinite(value)) {
            return F.num(value);
          }
        }
      }
      if (arg1 instanceof ApfloatNum && arg1.isNumIntValue() && arg1.isNegative()) {
        // the Gamma function formula divides zero by zero at the negative integers
        int n = arg1.toIntDefault();
        if (F.isPresent(n) && n >= -APFLOAT_LIMIT) {
          long precision = ((ApfloatNum) arg1).apfloatValue().precision();
          return F.num(new Apfloat(hyperfactorial(n, engine).toBigNumerator(), precision));
        }
      }
      if (arg1.isInexactNumber()) {
        return numericHyperfactorial((INumber) arg1, engine);
      }
      if (arg1.isRationalValue(F.CN1D2)) {
        return F.Divide(F.Power(S.Glaisher, F.C3D2), //
            F.Times(F.Power(F.C2, F.QQ(1, 24)), F.Exp(F.QQ(1, 8))));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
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
   * JacobiSymbol(m, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculates the Jacobi symbol.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Jacobi_symbol">Wikipedia - Jacobi symbol</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; JacobiSymbol(1001, 9907)
   * -1
   * </pre>
   */
  private static class JacobiSymbol extends AbstractArg2
      implements java.util.function.IntBinaryOperator {
    @Override
    public int applyAsInt(int m, int n) {
      return e2IntArg(F.ZZ(m), F.ZZ(n)).toIntDefault();
    }

    @Override
    public IExpr e2IntArg(final IInteger i0, final IInteger i1) {
      if (i1.isNegative() && i1.isOdd()) {
        // (a/-n) == (a/-1)*(a/n) with (a/-1) == -1 for a negative a
        IExpr symbol = jacobiSymbol(i0, i1.negate());
        return i0.isNegative() && symbol.isPresent() ? symbol.negate() : symbol;
      }
      return jacobiSymbol(i0, i1);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  private static class KroneckerSymbol extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (!arg1.isIntegerResult()) {
        // the symbol is defined for integers only
        return F.NIL;
      }
      if (arg2.isZero()) {
        if (arg1.isNumber()) {
          if (arg1.abs().isOne()) {
            return F.C1;
          }
          return F.C0;
        }
        return F.NIL;
      }
      if (arg2.isOne()) {
        return F.C1;
      }
      if (arg2.isMinusOne()) {
        if (arg1.isNegativeResult()) {
          return F.CN1;
        } else if (arg1.isNonNegativeResult()) {
          return F.C1;
        }
        return F.NIL;
      }
      if (arg2.isNumEqualInteger(F.C2)) {
        if (arg1.isInteger()) {
          IInteger a = (IInteger) arg1;
          if (a.isEven()) {
            return F.C0;
          }
          IInteger mod = a.mod(F.C8);
          if (mod.isOne() || mod.isNumEqualInteger(F.C7)) {
            return F.C1;
          }
          return F.CN1;
        }
        return F.NIL;
      }
      if (arg1.isInteger() && arg2.isInteger()) {
        IInteger a = (IInteger) arg1;
        BigInteger n = ((IInteger) arg2).toBigNumerator();
        // the symbol is multiplicative in n == sign * 2^twos * odd
        boolean negate = n.signum() < 0 && a.isNegative();
        n = n.abs();
        int twos = n.getLowestSetBit();
        if (twos > 0) {
          if (a.isEven()) {
            return F.C0;
          }
          if ((twos & 1) == 1) {
            int mod8 = a.mod(F.C8).toIntDefault();
            negate ^= mod8 == 3 || mod8 == 5;
          }
          n = n.shiftRight(twos);
        }
        IExpr symbol = n.equals(BigInteger.ONE) ? F.C1 : jacobiSymbol(a, F.ZZ(n));
        return negate && symbol.isPresent() ? symbol.negate() : symbol;

      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class LinearRecurrence extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      IExpr arg3 = ast.arg3();
      for (int i = 1; i <= 2; i++) {
        IExpr arg = ast.get(i);
        if (!arg.isList() || isRagged((IAST) arg)) {
          // Rectangular array expected at position `1` in `2`.
          return Errors.printMessage(S.LinearRecurrence, "rectt", F.List(F.ZZ(i), ast), engine);
        }
      }
      if (arg1.isList() && arg2.isList()) {
        IAST list1 = (IAST) arg1;
        IAST list2 = (IAST) arg2;
        if (arg3.isInteger()) {
          int n = arg3.toIntDefault(-1);
          if (n <= 0) {
            // Positive integer expected at position `2` in `1`.
            return Errors.printPositionMessage(S.LinearRecurrence, "intp", ast, 3, engine);
          }
          return linearRecurrence(list1, list2, n, ast, engine);
        }
        if (arg3.isList1() && arg3.first().isReal()) {
          int n = arg3.first().toMachineInt();
          if (F.isPresent(n)) {
            if (n < 1) {
              return termsFromBefore(list1, list2, n, n, ast, engine);
            }
            IAST result = linearRecurrence(list1, list2, n, ast, engine);
            if (result.isPresent()) {
              // Wrap the single resulting element in a list
              return F.List(result.get(n));
            }
          }
          return F.NIL;
        }
        if (arg3.isList2() && arg3.first().isReal() && arg3.second().isReal()) {
          int nmin = arg3.first().toMachineInt();
          if (F.isPresent(nmin)) {
            int nmax = arg3.second().toMachineInt();
            if (F.isPresent(nmax)) {
              if (nmin < 1) {
                return nmin <= nmax ? termsFromBefore(list1, list2, nmin, nmax, ast, engine)
                    : F.NIL;
              }
              if (nmax < 0) {
                // Positive integer expected at position `2` in `1`.
                return Errors.printPositionMessage(S.LinearRecurrence, "intp", arg3, 2, engine);
              }
              IAST result = linearRecurrence(list1, list2, nmax, ast, engine);
              if (result.isPresent()) {
                return result.subList(nmin, nmax + 1);
              }
            }
          }
          return F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    /** Whether some elements of the list are lists and not all elements are lists of one length. */
    private static boolean isRagged(IAST list) {
      if (!list.exists(x -> x.isList())) {
        return false;
      }
      final int length = list.arg1().isList() ? list.arg1().argSize() : -1;
      return !list.forAll(x -> x.isList() && x.argSize() == length);
    }

    /**
     * The terms <code>nmin..nmax</code> with <code>nmin &lt; 1</code>: those before the initial
     * values solve the recurrence for its oldest term,
     * <code>a(n-k) = (a(n) - c1*a(n-1) - ... - c(k-1)*a(n-k+1)) / ck</code>, which needs a last
     * kernel coefficient which isn't zero.
     *
     * @return {@link F#NIL} if the terms can't be computed
     */
    private @AllowNIL IExpr termsFromBefore(IAST list1, IAST list2, int nmin, int nmax, IAST ast,
        EvalEngine engine) {
      final int k = list1.argSize();
      long size = (long) nmax - nmin + 1L;
      if (k == 0 || list1.last().isZero()) {
        return F.NIL;
      }
      if (list2.argSize() < k || !compatibleDimensions(list1, list2, engine)) {
        // The arguments `1` and `2` in `3` have incompatible dimensions.
        return Errors.printMessage(S.LinearRecurrence, "invd", F.List(list1, list2, ast), engine);
      }
      // a matrix entry acts by Dot: the oldest term is the inverse of the last one applied to the
      // rest
      IExpr last = list1.last();
      if (last.isList()) {
        last = engine.evalQuiet(F.Inverse(last));
        if (last.isMatrix(false) == null) {
          return F.NIL;
        }
      }
      if (Config.MAX_AST_SIZE < size || Config.MAX_AST_SIZE < 1L - (long) nmin) {
        ASTElementLimitExceeded.throwIt(Math.max(size, 1L - (long) nmin));
      }
      // window[i] is a(1 + i), the first k initial values: the terms in front of a(1) follow from
      // them
      IExpr[] before = new IExpr[1 - nmin];
      IExpr[] window = new IExpr[k];
      for (int i = 0; i < k; i++) {
        window[i] = list2.get(1 + i);
      }
      for (int i = before.length - 1; i >= 0; i--) {
        engine.checkTimeLimit();
        IASTAppendable rest = F.PlusAlloc(k);
        rest.append(window[k - 1]);
        for (int j = 1; j < k; j++) {
          final IExpr coefficient = list1.get(j);
          rest.append(F.Times(F.CN1, coefficient.isList() ?
              LinearAlgebraUtil.dotTogether(engine, coefficient, window[k - 1 - j])
              : F.Times(coefficient, window[k - 1 - j])));
        }
        IExpr older = engine.evaluate(F.Expand(
            last.isList() ? LinearAlgebraUtil.dotTogether(engine, last, rest) : F.Divide(rest,
                last)));
        System.arraycopy(window, 0, window, 1, k - 1);
        window[0] = older;
        before[i] = older;
      }
      IASTAppendable result = F.ListAlloc((int) size);
      for (int i = 0; i < before.length && nmin + i <= nmax; i++) {
        result.append(before[i]);
      }
      if (nmax >= 1) {
        IAST positive = linearRecurrence(list1, list2, nmax, ast, engine);
        if (positive.isNIL()) {
          return F.NIL;
        }
        result.appendArgs(positive);
      }
      return result;
    }

    private @AllowNIL IAST linearRecurrence(IAST list1, IAST list2, int n, IAST ast,
        EvalEngine engine) {
      if (n < 0) {
        return F.NIL;
      }
      int size1 = list1.size();
      int size2 = list2.size();
      if (size2 < size1 || !compatibleDimensions(list1, list2, engine)) {
        // The arguments `1` and `2` in `3` have incompatible dimensions.
        Errors.printMessage(S.LinearRecurrence, "invd", F.List(list1, list2, ast), engine);
        return F.NIL;
      }
      int counter = 0;
      if (Config.MAX_AST_SIZE < n) {
        ASTElementLimitExceeded.throwIt(n);
      }
      int loopCounter = n;
      if (size1 > 0) {
        loopCounter = n * size1;
      }

      int iterationLimit = engine.getIterationLimit();
      if (iterationLimit >= 0 && iterationLimit <= loopCounter) {
        IterationLimitExceeded.throwIt(loopCounter, ast);
      }
      IASTAppendable result = F.ListAlloc(n);
      // every initial value is a term; the recurrence continues from the last k of them
      boolean isNumber = true;
      for (int i = 1; i < list2.size(); i++) {
        IExpr x = list2.get(i);
        if (!x.isNumber()) {
          isNumber = false;
        }
        result.append(x);
        if (++counter == n) {
          return result;
        }
      }
      if (isNumber) {
        for (int i = 1; i < list1.size(); i++) {
          if (!list1.get(i).isNumber()) {
            isNumber = false;
          }
        }
      }

      if (isNumber) {
        while (counter < n) {
          int size = result.size();
          INumber num = F.C0;
          int k = size - 1;
          for (int i = 1; i < size1; i++) {
            num = (INumber) num.plus(list1.get(i).times(result.get(k--)));
          }
          result.append(num);
          counter++;
        }
      } else {
        long numberOfLeaves = n;
        while (counter < n) {
          int size = result.size();
          IASTAppendable plusAST = F.PlusAlloc(size1);
          int k = size - 1;
          for (int i = 1; i < size1; i++) {
            // a matrix kernel entry acts on the term by Dot
            IExpr coefficient = list1.get(i);
            plusAST.append(coefficient.isList() ? LinearAlgebraUtil.dotTogether(engine,
                coefficient, result.get(k--))
                : F.Times(coefficient, result.get(k--)));
          }
          IExpr temp = engine.evaluate(F.Expand(plusAST));
          numberOfLeaves += temp.leafCount();
          if (numberOfLeaves >= Config.MAX_AST_SIZE) {
            ASTElementLimitExceeded.throwIt(numberOfLeaves);
          }
          result.append(temp);
          counter++;
        }
      }
      return result;
    }

    /**
     * Test if every matrix entry of the kernel can act on the initial values by
     * <code>Dot</code>: its row length is the length of the initial values, and a scalar entry
     * scales any term.
     */
    private static boolean compatibleDimensions(IAST kernel, IAST initial, EvalEngine engine) {
      for (IExpr entry : kernel) {
        if (!entry.isList()) {
          continue;
        }
        for (IExpr term : initial) {
          IExpr product = engine.evalQuiet(F.Dot(entry, term));
          if (product.isAST(S.Dot) || !product.isList()) {
            return false;
          }
          if (term.isList() && !engine.evaluate(F.Dimensions(product))
              .equals(engine.evaluate(F.Dimensions(term)))) {
            return false;
          }
        }
      }
      return true;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static class LiouvilleLambda extends AbstractFunctionEvaluator
      implements IntUnaryOperator {

    /** The parity of the number of the Gaussian prime factors, the units don't count. */
    private static @AllowNIL IExpr gaussianLambda(IExpr n, EvalEngine engine) {
      if (n.isZero() || !n.isNumber() || !n.isExactNumber()) {
        return F.NIL;
      }
      IExpr factors =
          engine.evaluate(F.binaryAST2(S.FactorInteger, n, F.Rule(S.GaussianIntegers, S.True)));
      if (!factors.isList()) {
        return F.NIL;
      }
      long count = 0L;
      for (IExpr factor : (IAST) factors) {
        if (!engine.evaluate(F.Abs(factor.first())).isOne()) {
          count += factor.second().toLongDefault();
        }
      }
      return count % 2L == 0L ? F.C1 : F.CN1;
    }

    @Override
    public int applyAsInt(int arg) {
      if (arg <= 0) {
        throw new IllegalArgumentException("LiouvilleLambda undefined for n <= 0");
      }
      if (arg == 1)
        return 1;

      int omega = Config.PRIME_FACTORS.factorInteger(BigInteger.valueOf(arg)).values().stream()
          .mapToInt(Integer::intValue).sum();
      return (omega % 2 == 0) ? 1 : -1;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (arg1.isOne()) {
        return F.C1;
      }
      if (arg1.isComplex() && arg1.gaussianInteger().isPresent()) {
        // a Gaussian integer factors over the Gaussian integers without the option
        return gaussianLambda(arg1, engine);
      }
      if (ast.isAST2()) {
        if (!ast.arg2().isRuleAST() || ast.arg2().first() != S.GaussianIntegers) {
          return F.NIL;
        }
        if (ast.arg2().second().isTrue()) {
          return gaussianLambda(arg1, engine);
        }
      }
      if (arg1.isInteger() && arg1.isPositive()) {
        IExpr expr = S.FactorInteger.of(engine, arg1);
        if (expr.isList()) {
          IAST list = (IAST) expr;
          int result = 1;
          IInteger temp;
          for (int i = 1; i < list.size(); i++) {
            temp = (IInteger) list.get(i).second();
            if (temp.isOdd()) {
              if (result == -1) {
                result = 1;
              } else {
                result = -1;
              }
            }
          }
          if (result == -1) {
            return F.CN1;
          }
          return F.C1;
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * Lucas number. See: <a href= "https://en.wikipedia.org/wiki/Lucas_number">Wikipedia: Lucas
   * number</a>
   */
  private static class LucasL extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        if (!n.isIntegerResult()) {
          // (1/2*(1+Sqrt(5)))^n+(2/(1+Sqrt(5)))^n*Cos(n*Pi)
          IExpr v1 = F.Plus(F.C1, F.CSqrt5);
          return F.Plus(F.Times(F.Power(F.C1D2, n), F.Power(v1, n)),
              F.Times(F.Power(F.C2, n), F.Power(F.Power(v1, F.CN1), n), F.Cos(F.Times(n, F.Pi))));
        }
      } else if (ast.isAST2()) {
        IExpr n = ast.arg1();
        if (!n.isIntegerResult()) {
          IExpr z = ast.arg2();
          // (z/2+Sqrt(1+z^2/4))^n+Cos(n*Pi)/(z/2+Sqrt(1+z^2/4))^n
          IExpr v1 = F.Power(
              F.Plus(F.Times(F.C1D2, z), F.Sqrt(F.Plus(F.C1, F.Times(F.C1D4, F.Sqr(z))))), n);
          return F.Plus(v1, F.Times(F.Power(v1, F.CN1), F.Cos(F.Times(n, F.Pi))));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        int n = arg1.toIntDefault();
        if (n > Integer.MIN_VALUE) {
          if (ast.isAST2()) {
            return lucasLPolynomialIterative(n, ast.arg2(), ast, engine);
          }
          int iArg = n;
          if (n < 0) {
            n *= (-1);
          }
          // LucasL(n) = Fibonacci(n-1) + Fibonacci(n+1)
          IExpr lucalsL =
              AbstractIntegerSym.fibonacci(n - 1).add(AbstractIntegerSym.fibonacci(n + 1));
          if (iArg < 0 && ((iArg & 0x00000001) == 0x00000001)) {
            return F.Negate(lucalsL);
          }

          return lucalsL;
        }
        if (ast.isAST1()) {
          return Fibonacci.indexOverflow(engine);
        }
      } else if (arg1.isInexactNumber()) {
        INumber n = ((INumber) arg1).evaluatePrecision(engine);
        if (ast.isAST2() && ast.arg2().isInexactNumber()) {
          INumber x = ((INumber) ast.arg2()).evaluatePrecision(engine);
          return
          // [$ (x/2 + Sqrt(1 + x^2/4))^n + Cos(n*Pi)/(x/2 + Sqrt(1 + x^2/4))^n $]
          F.Plus(F.Power(F.Plus(F.Times(F.C1D2, x),
              F.Sqrt(F.Plus(F.C1, F.Times(F.C1D4, F.Sqr(x))))), n), F
                  .Times(
                      F.Power(F.Power(F.Plus(F.Times(F.C1D2, x),
                          F.Sqrt(F.Plus(F.C1, F.Times(F.C1D4, F.Sqr(x))))), n), F.CN1),
                      F.Cos(F.Times(n, S.Pi)))); // $$;
        }
        return
        // [$ GoldenRatio^n + Cos(Pi*n) * GoldenRatio^(-n) $]
        F.Plus(F.Power(S.GoldenRatio, n),
            F.Times(F.Cos(F.Times(S.Pi, n)), F.Power(S.GoldenRatio, F.Negate(n)))); // $$;
      }
      return F.NIL;
    }

    /**
     * Create LucasL polynomial with iteration. Performs much better than recursion.
     *
     * @param n an integer <code>n >= 0</code>
     * @param x the variable expression of the polynomial
     * @return
     */
    private static IExpr lucasLPolynomialIterative(int n, IExpr x, final IAST ast,
        final EvalEngine engine) {
      int iArg = n;
      if (n < 0) {
        n *= (-1);
      }
      if (n > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(n);
      }
      IExpr previousLucasL = F.C2;
      IExpr lucasL = x;
      if (n == 0) {
        return previousLucasL;
      }
      if (n == 1) {
        if (iArg < 0) {
          return F.Negate(lucasL);
        }
        return lucasL;
      }

      int iterationLimit = engine.getIterationLimit();
      if (iterationLimit >= 0 && iterationLimit <= n) {
        IterationLimitExceeded.throwIt(n, ast);
      }
      for (int i = 1; i < n; i++) {
        IExpr temp = lucasL;
        if (lucasL.isPlus()) {
          lucasL = lucasL.mapThread(F.Times(x, F.Slot1), 2);
        } else {
          lucasL = F.Times(x, lucasL);
        }
        lucasL = S.Expand.of(engine, F.Plus(lucasL, previousLucasL));
        previousLucasL = temp;
      }
      if (iArg < 0 && ((iArg & 0x00000001) == 0x00000001)) {
        return F.Negate(lucasL);
      }
      return lucasL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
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
   * MangoldtLambda(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the von Mangoldt function of <code>n</code>
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Von_Mangoldt_function">Wikipedia - Von Mangoldt
   * function</a>
   * </ul>
   *
   * <pre>
   * &gt;&gt; MangoldtLambda({1,2,3,4,5,6,7,8,9})
   * {0,Log(2),Log(3),Log(2),Log(5),0,Log(7),Log(2),Log(3)}
   * </pre>
   */
  private static class MangoldtLambda extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.arg1().isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (arg1.isInteger()) {
        if (arg1.isZero() || arg1.isOne() || arg1.isNegative()) {
          return F.C0;
        }
        IExpr expr = S.FactorInteger.of(engine, arg1);
        if (expr.isList()) {
          IAST list = (IAST) expr;
          if (list.size() == 2) {
            IInteger temp = (IInteger) list.arg1().first();
            return F.Log(temp);
          }
          return F.C0;
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   * <pre>
   * <code>MersennePrimeExponent(n)
   * </code>
   * </pre>
   * 
   * <p>
   * returns the <code>n</code>th mersenne prime exponent. <code>2^n - 1</code> must be a prime
   * number. Currently <code>0 &lt; n &lt;= 52</code> can be computed, otherwise the function
   * returns unevaluated.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Mersenne_prime">Wikipedia - Mersenne prime</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/List_of_perfect_numbers">Wikipedia - List of perfect
   * numbers</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Table(MersennePrimeExponent(i), {i,20})
   * {2,3,5,7,13,17,19,31,61,89,107,127,521,607,1279,2203,2281,3217,4253,4423}
   * </code>
   * </pre>
   * 
   * <h3>Implementation status</h3>
   * <ul>
   * <li>☑ - partially implemented</li>
   * </ul>
   */
  private static class MersennePrimeExponent extends AbstractTrigArg1 implements IntUnaryOperator {
    @Override
    public int applyAsInt(int n) {
      if (n <= 0 || n > NumberTheory.MPE_52.length) {
        throw new IllegalArgumentException("Out of domain");
      }
      return NumberTheory.MPE_52[n - 1];
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger() && arg1.isPositive()) {
        int n = arg1.toIntDefault();
        if (n > 0) {
          if (n > NumberTheory.MPE_52.length) {
            return F.NIL;
          }
          return F.ZZ(NumberTheory.MPE_52[n - 1]);
        }
      }
      if (arg1.isInteger() && !arg1.isPositive()) {
        // Parameter `1` at position `2` in `3` is expected to be a positive integer.
        return Errors.printMessage(S.MersennePrimeExponent, "pintprm",
            F.list(arg1, F.C1, F.unaryAST1(S.MersennePrimeExponent, arg1)), engine);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.READPROTECTED);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   * <pre>
   * <code>MersennePrimeExponentQ(n)
   * </code>
   * </pre>
   * 
   * <p>
   * returns <code>True</code> if <code>2^n - 1</code> is a prime number. Currently
   * <code>0 &lt;= n &lt;= 52</code> can be computed in reasonable time.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Mersenne_prime">Wikipedia - Mersenne prime</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/List_of_perfect_numbers">Wikipedia - List of perfect
   * numbers</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Select(Range(10000), MersennePrimeExponentQ)
   * {2,3,5,7,13,17,19,31,61,89,107,127,521,607,1279,2203,2281,3217,4253,4423,9689,9941}
   * </code>
   * </pre>
   * 
   * <h3>Implementation status</h3>
   * <ul>
   * <li>☑ - partially implemented</li>
   * </ul>
   */
  private static class MersennePrimeExponentQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isInteger() || arg1.isZero() || arg1.isOne() || arg1.isNegative()) {
        return S.False;
      }

      try {
        long n = ((IInteger) arg1).toLong();
        if (n <= MPE_52[MPE_52.length - 1]) {
          for (int i = 0; i < MPE_52.length; i++) {
            if (MPE_52[i] == n) {
              return S.True;
            }
          }
          return S.False;
        }
        if (n < Integer.MAX_VALUE) {
          // 2^n - 1
          BigInteger b2nm1 = BigInteger.ONE.shiftLeft((int) n).subtract(BigInteger.ONE);
          return F.booleSymbol(MachinePrime.isProbablePrime(b2nm1, 32));
        }
      } catch (ArithmeticException ae) {
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   * <pre>
   * <code>ModularInverse(k, n)
   * </code>
   * </pre>
   * 
   * <p>
   * returns the modular inverse <code>k^(-1) mod n</code>.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Modular_multiplicative_inverse">Wikipedia - Modular
   * multiplicative inverse</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; ModularInverse(3, 11)
   * 4
   * </code>
   * </pre>
   */
  private static class ModularInverse extends AbstractFunctionEvaluator
      implements java.util.function.IntBinaryOperator {
    @Override
    public int applyAsInt(int k, int n) {
      if (n == 0) {
        throw new ArithmeticException("ModularInverse modulo 0 is undefined");
      }
      try {
        BigInteger bn = BigInteger.valueOf(n);
        if (n < 0) {
          return BigInteger.valueOf(k).negate().modInverse(bn.negate()).negate().intValue();
        }
        return BigInteger.valueOf(k).modInverse(bn).intValue();
      } catch (ArithmeticException e) {
        throw new ArithmeticException("Not invertible");
      }
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isInteger() && arg2.isInteger()) {
        if (arg2.isZero()) {
          // Nonzero integer expected at position `1` in `2`.
          return Errors.printPositionMessage(S.ModularInverse, "intnz", ast, 2, engine);
        }
        java.math.BigInteger k = ((IInteger) arg1).toBigNumerator();
        java.math.BigInteger n = ((IInteger) arg2).toBigNumerator();
        try {
          if (arg2.isNegative()) {
            return F.ZZ(k.negate().modInverse(n.negate()).negate());
          }
          return F.ZZ(k.modInverse(n));
        } catch (ArithmeticException aex) {
          // `1` is not invertible modulo `2`.
          return Errors.printMessage(S.ModularInverse, "ninv", F.List(arg1, arg2), engine);
        }
      }
      if ((arg1.isComplex() || arg2.isComplex())
          && (arg1.isInteger() || arg1.gaussianInteger().isPresent())
          && (arg2.isInteger() || arg2.gaussianInteger().isPresent())) {
        // an integer is a Gaussian integer too
        return gaussianInverse(arg1, arg2, engine);
      }
      // The two arguments to `1` must be ordinary or Gaussian integers.
      return Errors.printMessage(S.ModularInverse, "minv", F.List(S.ModularInverse), engine);
    }


    /**
     * The inverse of the Gaussian integer <code>k</code> modulo the Gaussian integer <code>n</code>
     * from their extended GCD, reduced with {@link S#Mod}.
     */
    private static @AllowNIL IExpr gaussianInverse(IExpr k, IExpr n, EvalEngine engine) {
      if (n.isZero()) {
        // Nonzero integer expected at position `1` in `2`.
        IAST call = F.binaryAST2(S.ModularInverse, k, n);
        return Errors.printPositionMessage(S.ModularInverse, "intnz", call, 2, engine);
      }
      IExpr extendedGCD = S.ExtendedGCD.of(engine, k, n);
      if (extendedGCD.isList() && extendedGCD.argSize() == 2 && extendedGCD.second().isList()) {
        IExpr gcd = extendedGCD.first();
        if (!engine.evaluate(F.Abs(gcd)).isOne()) {
          // `1` is not invertible modulo `2`.
          return Errors.printMessage(S.ModularInverse, "ninv", F.List(k, n), engine);
        }
        IExpr s = extendedGCD.second().first();
        if (n.isInteger()) {
          // modulo an ordinary integer the real and the imaginary part are reduced separately
          IExpr inverse = engine.evaluate(F.Divide(s, gcd));
          return F.Plus(S.Mod.of(engine, F.Re(inverse), n),
              F.Times(F.CI, S.Mod.of(engine, F.Im(inverse), n)));
        }
        return S.Mod.of(engine, F.Divide(s, gcd), n);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {

    }
  }


  /**
   *
   *
   * <pre>
   * MoebiusMu(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the Möbius function.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/M%C3%B6bius_function">Wikipedia - Möbius function</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MoebiusMu(30)
   * -1
   * * &gt;&gt; MoebiusMu(3 + 4*I)
   * -1
   * </pre>
   */
  private static class MoebiusMu extends AbstractTrigArg1 implements IntUnaryOperator {
    @Override
    public int applyAsInt(int arg) {
      if (arg == 0) {
        throw new ArithmeticException("MoebiusMu(0) is undefined");
      }
      return F.ZZ(arg).moebiusMu().toIntDefault();
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger()) {
        try {
          return ((IInteger) arg1).moebiusMu();
        } catch (ArithmeticException e) {
          // integer to large?
        }
      } else if (arg1.isComplex()) {
        IComplex c = (IComplex) arg1;
        IRational real = c.getRealPart();
        IRational imaginary = c.getImaginaryPart();
        if (real.isInteger() && imaginary.isInteger()) {
          BigInteger re = ((IInteger) real).toBigNumerator();
          BigInteger im = ((IInteger) imaginary).toBigNumerator();

          IAST factors = GaussianInteger.factorize(c, re, im);
          int primeCount = 0;
          int argSize = factors.argSize();

          for (int i = 1; i <= argSize; i++) {
            IAST factorList = (IAST) factors.get(i);
            IExpr primeOrUnit = factorList.arg1();
            IExpr exponent = factorList.arg2();

            // Skip Gaussian units: 1, -1, I, -I
            if (primeOrUnit.equals(F.C1) || primeOrUnit.equals(F.CN1) || primeOrUnit.equals(F.CI)
                || primeOrUnit.equals(F.CNI)) {
              continue;
            }

            // MoebiusMu is 0 if it is divisible by a prime square
            if (!exponent.isOne()) {
              return F.C0;
            }
            primeCount++;
          }

          // (-1)^k where k is the number of distinct prime factors
          return (primeCount % 2 == 0) ? F.C1 : F.CN1;
        }
      } else {
        if (arg1.isProbablePrimeResult()) {
          return F.CN1;
        }
        // IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
        // if (negExpr.isPresent()) {
        // return F.MoebiusMu(negExpr);
        // }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * Multinomial(n1, n2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the multinomial coefficient <code>(n1+n2+...)!/(n1! n2! ...)</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Multinomial_coefficient">Wikipedia: Multinomial
   * coefficient</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Multinomial(2, 3, 4, 5)
   * 2522520
   *
   * &gt;&gt; Multinomial()
   * 1
   * </pre>
   *
   * <p>
   * <code>Multinomial(n-k, k)</code> is equivalent to <code>Binomial(n, k)</code>.
   *
   * <pre>
   * &gt;&gt; Multinomial(2, 3)
   * 10
   * </pre>
   */
  private static class Multinomial extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isAST(S.Multinomial, 1, Integer.MAX_VALUE - 1)) {
        int size = ast.size();
        int n = size - 1;
        IASTAppendable numerator = F.PlusAlloc(n + 1);
        numerator.append(F.C1);
        numerator.appendArgs(ast);
        IASTAppendable denominator = F.mapFunction(S.Times, ast, x -> F.Gamma(F.Plus(1, x)));
        return F.Divide(F.Gamma(numerator), denominator);
      }
      return F.NIL;
    }

    /**
     * @param ast
     * @return <code>F.NIL</code> if the ast arguments couldn't be converted to an IInteger
     */
    private static @AllowNIL IExpr multinomial(final IAST ast) {
      IInteger[] k = new IInteger[ast.argSize()];
      for (int i = 1; i < ast.size(); i++) {
        IExpr temp = ast.get(i);
        int value = temp.toIntDefault();
        if (F.isPresent(value)) {
          k[i - 1] = F.ZZ(value);
        } else {
          if (temp.isInteger()) {
            k[i - 1] = (IInteger) temp;
          }
          return F.NIL;
        }
      }
      IInteger multinomial = AbstractIntegerSym.multinomial(k);
      if (multinomial == null) {
        return F.NIL;
      }
      return multinomial;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() <= 2) {
        // (n) ==> 1
        return F.C1;
      }
      if (ast.isAST2()) {
        return F.Binomial(F.Plus(ast.arg1(), ast.arg2()), ast.arg2());
      }
      int position = ast.indexOf(x -> (!x.isInteger()));
      if (position < 0) {
        return multinomial(ast);
      }
      if (ast.exists(x -> x.isZero() && x.isInteger())) {
        // the factor 0! of the denominator is 1
        return ast.select(x -> !x.isZero() || !x.isInteger());
      }
      final int argSize = ast.argSize();
      if (position == argSize && !ast.last().isNumber()) {
        // recurrence: Multinomial(n1, n2, n3,..., ni, k) =>
        // Multinomial(n1+n2+n3+...+ni, k) * Multinomial(n1, n2, n3,..., ni)
        IAST reducedMultinomial = ast.removeFromEnd(argSize);
        IAST reducedPlus = reducedMultinomial.apply(S.Plus);
        IExpr multinomial = multinomial(reducedMultinomial);
        if (multinomial.isNIL()) {
          return F.Times(F.Multinomial(reducedPlus, ast.last()));
        }
        return F.Times(F.Multinomial(reducedPlus, ast.last()), multinomial);
      }
      if (engine.isNumericMode()) {
        position = ast.indexOf(x -> !x.isNumber());
        if (position < 0) {
          return functionExpand(ast, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS, Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  /**
   *
   *
   * <pre>
   * MultiplicativeOrder(a, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the multiplicative order <code>a</code> modulo <code>n</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Multiplicative_order">Wikipedia: Multiplicative
   * order</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The <a href="https://oeis.org/A023394">A023394 Prime factors of Fermat numbers</a> integer
   * sequence
   *
   * <pre>
   * &gt;&gt; Select(Prime(Range(500)), IntegerQ(Log(2, MultiplicativeOrder(2, # )))&amp;)
   * {3,5,17,257,641}
   * </pre>
   */
  private static class MultiplicativeOrder extends AbstractFunctionEvaluator
      implements IntBinaryOperator {
    @Override
    public int applyAsInt(int a, int n) {
      if (n <= 0)
        throw new IllegalArgumentException("n must be positive");
      BigInteger bigA = BigInteger.valueOf(a);
      BigInteger bigN = BigInteger.valueOf(n);
      if (!bigA.gcd(bigN).equals(BigInteger.ONE)) {
        throw new ArithmeticException("Not coprime");
      }
      return Primality.multiplicativeOrder(bigA, bigN).intValueExact();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger() && ast.arg2().isInteger()) {
        try {
          IInteger k = ast.getInt(1);
          IInteger n = ast.getInt(2);
          if (!n.isPositive()) {
            return F.NIL;
          }

          if (ast.isAST2()) {
            if (!k.gcd(n).isOne()) {
              // not coprime
              return F.NIL;
            }
            return F.ZZ(Primality.multiplicativeOrder(k.toBigNumerator(), n.toBigNumerator()));
          } else if (ast.isAST3()) {
            IExpr arg3 = ast.arg3();
            if (arg3.isInteger()) {
              arg3 = F.list(arg3);
            }
            if (arg3.isList() && arg3.argSize() > 0 && k.gcd(n).isOne()) {
              return smallestPowerIn(k.toBigNumerator(), n.toBigNumerator(), (IAST) arg3,
                  engine);
            }
          }
        } catch (ArithmeticException ae) {
          // fall through to return F.NIL
        }
      }
      return F.NIL;
    }

    /**
     * The smallest <code>m &gt;= 1</code> with <code>k^m</code> congruent to one of the
     * <code>residues</code> modulo <code>n</code>. Each residue is a discrete logarithm to the base
     * <code>k</code>, which is unique modulo the order of <code>k</code>.
     *
     * @return {@link F#NIL} if a residue is not an integer or no residue is a power of
     *         <code>k</code>
     */
    private static @AllowNIL IExpr smallestPowerIn(BigInteger k, BigInteger n, IAST residues,
        EvalEngine engine) {
      final BigInteger base = k.mod(n);
      final List<BigInteger> units = new ArrayList<>(residues.argSize());
      for (int i = 1; i < residues.size(); i++) {
        if (!residues.get(i).isInteger()) {
          return F.NIL;
        }
        final BigInteger target = ((IInteger) residues.get(i)).toBigNumerator().mod(n);
        if (target.gcd(n).equals(BigInteger.ONE)) {
          // only a unit is a power of k
          units.add(target);
        }
      }
      if (units.isEmpty()) {
        return F.NIL;
      }
      final BigInteger[] targets = units.toArray(new BigInteger[0]);
      final ResidueNTheory.DiscreteLogs logs = ResidueNTheory.discreteLogs(n, base, targets);
      BigInteger smallest = null;
      for (int i = 0; i < targets.length; i++) {
        final BigInteger log = logs.logs[i];
        if (log == null) {
          continue;
        }
        final BigInteger m = log.signum() == 0 ? logs.order : log;
        if (base.modPow(m, n).equals(targets[i])
            && (smallest == null || m.compareTo(smallest) < 0)) {
          smallest = m;
        }
      }
      engine.checkTimeLimit();
      return smallest == null ? F.NIL : F.ZZ(smallest);
    }

    @Override
    public int status() {
      // Upgraded to full support since 3-argument form is now implemented
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   *
   *
   * <pre>
   * NextPrime(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the next prime after <code>n</code>.
   *
   * </blockquote>
   *
   * <pre>
   * NextPrime(n, k)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the <code>k</code>th prime after <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; NextPrime(10000)
   * 10007
   * &gt;&gt; NextPrime(100, -5)
   * 73
   * &gt;&gt; NextPrime(10, -5)
   * -2
   * &gt;&gt; NextPrime(100, 5)
   * 113
   * &gt;&gt; NextPrime(5.5, 100)
   * 563
   * &gt;&gt; NextPrime(5, 10.5)
   * NextPrime(5, 10.5)
   * </pre>
   */
  private static class NextPrime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      // lists thread like an outer product: first over the start values, then over k
      if (arg1.isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (ast.isAST2() && ast.arg2().isList()) {
        return ast.arg2().mapThread(ast, 2);
      }
      int k = 1;
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (!arg2.isInteger()) {
          return F.NIL;
        }
        k = arg2.toIntDefault();
        if (F.isNotPresent(k)) {
          return F.NIL;
        }
      }
      if (!arg1.isReal()) {
        // a real numeric value like Pi or Sqrt(2) starts from its exact integer bound
        if (k == 0 || !arg1.isNumericFunction(true) || !arg1.isRealResult()) {
          return F.NIL;
        }
        arg1 = engine.evaluate(k > 0 ? F.Floor(arg1) : F.Ceiling(arg1));
        if (!arg1.isInteger()) {
          return F.NIL;
        }
      }
      IReal x = (IReal) arg1;
      if (k == 0) {
        // x itself if x is a prime or the negative of a prime
        if (x.isInteger()) {
          BigInteger n = ((IInteger) x).toBigNumerator().abs();
          if (n.compareTo(BigInteger.ONE) > 0 && MachinePrime.isProbablePrime(n, 100)) {
            return x;
          }
        }
        return F.NIL;
      }
      int iterationLimit = engine.getIterationLimit();
      if (iterationLimit >= 0 && iterationLimit <= Math.abs((long) k)) {
        IterationLimitExceeded.throwIt(Math.abs((long) k), ast);
      }
      // the primes and their negatives in ascending order: ..., -5, -3, -2, 2, 3, 5, ...
      BigInteger temp;
      if (k > 0) {
        temp = x.floorFraction().toBigNumerator();
        for (int i = 0; i < k; i++) {
          temp = signedPrimeAbove(temp);
          engine.checkTimeLimit();
        }
      } else {
        temp = x.ceilFraction().toBigNumerator();
        for (int i = 0; i > k; i--) {
          temp = signedPrimeBelow(temp);
          engine.checkTimeLimit();
        }
      }
      return F.ZZ(temp);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    /** The smallest prime or negative prime greater than <code>n</code>. */
    private static BigInteger signedPrimeAbove(BigInteger n) {
      if (n.compareTo(BigInteger.valueOf(-2)) >= 0) {
        // -2, -1, 0, 1, ... continue with the positive primes
        return n.signum() <= 0 ? BigInteger.TWO : n.nextProbablePrime();
      }
      // n <= -3: the negative of the largest prime below |n|
      return previousProbablePrime(n.negate()).negate();
    }

    /** The largest prime or negative prime less than <code>n</code>. */
    private static BigInteger signedPrimeBelow(BigInteger n) {
      if (n.compareTo(BigInteger.TWO) > 0) {
        return previousProbablePrime(n);
      }
      if (n.compareTo(BigInteger.valueOf(-2)) > 0) {
        // -1, 0, 1, 2
        return BigInteger.valueOf(-2);
      }
      return n.negate().nextProbablePrime().negate();
    }

    /**
     * The largest prime less than <code>n</code>.
     *
     * @param n a number <code>&gt; 2</code>
     */
    private static BigInteger previousProbablePrime(BigInteger n) {
      BigInteger temp = n.subtract(BigInteger.ONE);
      while (!MachinePrime.isProbablePrime(temp, 100)) {
        temp = temp.subtract(BigInteger.ONE);
      }
      return temp;
    }
  }


  /**
   *
   *
   * <pre>
   * PartitionsP(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the number of unrestricted partitions of the integer <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PartitionsP(50)
   * 204226
   *
   * &gt;&gt; PartitionsP(6)
   * 11
   *
   * &gt;&gt; IntegerPartitions(6)
   * {{6},{5,1},{4,2},{4,1,1},{3,3},{3,2,1},{3,1,1,1},{2,2,2},{2,2,1,1},{2,1,1,1,1},{1,1,1,1,1,1}}
   * </pre>
   */
  private static class PartitionsP extends AbstractFunctionEvaluator implements IntUnaryOperator {
    @Override
    public int applyAsInt(int n) {
      if (n < 0) {
        return 0;
      }
      // p(121) is the largest value in int range
      if (n > 121) {
        throw new ArithmeticException("PartitionsP out of 32-bit int bounds");
      }
      return PartitionNumbers.partitionsP(n).intValueExact();
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return partitionNumber(ast.arg1(), false);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /** The <code>exact</code> message of <code>PrimeNu</code> and <code>PrimeOmega</code>. */
  public static final String EXACT_MESSAGE = "Argument `1` in `2` is not an exact number.";

  /** The largest argument of <code>PartitionsP</code> and <code>PartitionsQ</code>. */
  private static final int MAX_PARTITIONS_ARGUMENT = 200_000;

  /**
   * <code>PartitionsP(n)</code> or (for <code>distinct</code>) <code>PartitionsQ(n)</code>.
   */
  private static @AllowNIL IExpr partitionNumber(IExpr arg1, boolean distinct) {
    if (arg1.isInteger()) {
      if (arg1.isNegative()) {
        // http://fungrim.org/entry/cd3013/
        return F.C0;
      }
      int n = arg1.toIntDefault();
      if (n >= 0 && n <= MAX_PARTITIONS_ARGUMENT) {
        return F.ZZ(
            distinct ? PartitionNumbers.partitionsQ(n) : PartitionNumbers.partitionsP(n));
      }
      return F.NIL;
    }
    if (arg1.isInfinity()) {
      return F.CInfinity;
    }
    return F.NIL;
  }


  /**
   *
   *
   * <pre>
   * PartitionsQ(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the number of partitions of the integer <code>n</code> into distinct parts
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PartitionsQ(50)
   * 3658
   *
   * &gt;&gt; PartitionsQ(6)
   * 4
   * </pre>
   */
  private static class PartitionsQ extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return partitionNumber(ast.arg1(), true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * <pre>
   * <code>PerfectNumber(n)
   * </code>
   * </pre>
   * 
   * <p>
   * returns the <code>n</code>th perfect number. In number theory, a perfect number is a positive
   * integer that is equal to the sum of its proper positive divisors, that is, the sum of its
   * positive divisors excluding the number itself.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Perfect_number">Wikipedia - Perfect number</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/List_of_perfect_numbers">Wikipedia - List of perfect
   * numbers</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Table(PerfectNumber(i), {i,5})
   * {6,28,496,8128,33550336}
   * </code>
   * </pre>
   */
  private static class PerfectNumber extends AbstractTrigArg1 {

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger() && arg1.isPositive()) {
        int n = arg1.toIntDefault();
        if (n >= 0) {
          if (n > NumberTheory.MPE_52.length) {
            return F.NIL;
          }
          if (n <= NumberTheory.PN_8.length) {
            return F.ZZ(NumberTheory.PN_8[n - 1]);
          }
          int p = NumberTheory.MPE_52[n - 1];
          if (p > Config.MAX_BIT_LENGTH) {
            BigIntegerLimitExceeded.throwIt(p);
          }
          // 2^p
          BigInteger b2p = BigInteger.ONE.shiftLeft(p);
          // 2^(p-1)
          BigInteger b2pm1 = b2p.shiftRight(1);
          return F.ZZ(b2p.subtract(BigInteger.ONE).multiply(b2pm1));
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * <pre>
   * <code>PerfectNumberQ(n)
   * </code>
   * </pre>
   * 
   * <p>
   * returns <code>True</code> if <code>n</code> is a perfect number. In number theory, a perfect
   * number is a positive integer that is equal to the sum of its proper positive divisors, that is,
   * the sum of its positive divisors excluding the number itself.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Perfect_number">Wikipedia - Perfect number</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/List_of_perfect_numbers">Wikipedia - List of perfect
   * numbers</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Select(Range(1000), PerfectNumberQ)
   * {6,28,496}
   * </code>
   * </pre>
   */
  private static class PerfectNumberQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isInteger() || arg1.isZero() || arg1.isOne() || arg1.isNegative()) {
        return S.False;
      }

      IInteger n = (IInteger) arg1;

      try {
        long value = n.toLong();
        if (value > 0 && value <= PN_8[PN_8.length - 1]) {
          for (int i = 0; i < PN_8.length; i++) {
            if (PN_8[i] == value) {
              return S.True;
            }
          }
          return S.False;
        }
      } catch (ArithmeticException ae) {
        return F.NIL;
      }

      IAST list = n.divisors();
      if (list.isList()) {
        IInteger sum = F.C0;
        int size = list.argSize();
        for (int i = 1; i < size; i++) {
          sum = sum.add((IInteger) list.get(i));
        }
        return F.booleSymbol(sum.equals(n));
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * Prime(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>n</code>th prime number.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Prime(1)
   * 2
   * &gt;&gt; Prime(167)
   * 991
   * </pre>
   */
  private static class Prime extends AbstractFunctionEvaluator implements IntUnaryOperator {
    @Override
    public int applyAsInt(int n) {
      if (n <= 0 || n > 103000000) {
        throw new IllegalArgumentException("Prime(" + n + ") is out of domain");
      }
      return (int) PrimeCount.nthPrime(n);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        IInteger n = (IInteger) arg1;
        if (!n.isPositive()) {
          // Positive integer argument expected in `1`.
          return Errors.printMessage(ast.topHead(), "intpp", F.list(ast), engine);
        }
        long nthPrime = n.toLongDefault();
        if (nthPrime == Config.INVALID_LONG || nthPrime > PrimeCount.MAX_INDEX) {
          // Maximum Prime limit `1` exceeded.
          return Errors.printMessage(ast.topHead(), "zzprime",
              F.list(F.ZZ(PrimeCount.MAX_INDEX)), engine);
        }
        try {
          long p = PrimeCount.nthPrime(nthPrime);
          if (p < 0) {
            // Maximum Prime limit `1` exceeded.
            return Errors.printMessage(ast.topHead(), "zzprime",
                F.list(F.ZZ(PrimeCount.MAX_INDEX)), engine);
          }
          return F.ZZ(p);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.Prime, rex, engine);
        }
      } else if (arg1.isNumber()) {
        // Positive integer argument expected in `1`.
        return Errors.printMessage(ast.topHead(), "intpp", F.list(ast), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      super.setUp(newSymbol);
    }
  }

  private static class PrimeOmega extends AbstractFunctionOptionEvaluator implements IntUnaryOperator {

    @Override
    public int applyAsInt(int arg) {
      if (arg == 0) {
        throw new ArithmeticException("PrimeOmega(0) is undefined");
      }
      if (arg == 1 || arg == -1) {
        return 0;
      }

      long absArg = Math.abs((long) arg);
      SortedMap<BigInteger, Integer> map =
          Config.PRIME_FACTORS.factorInteger(BigInteger.valueOf(absArg));

      int sum = 0;
      for (Integer exponent : map.values()) {
        sum += exponent;
      }
      return sum;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (arg1.isInexactNumber()) {
        // Argument `1` in `2` is not an exact number.
        // CPD-OFF PrimeOmega and PrimeNu preamble with several exits
        return Errors.printMessage(S.PrimeOmega, "exact", F.list(arg1, ast), engine);
      }
      if (!options[0].isTrue() && !options[0].isFalse()) {
        return F.NIL;
      }
      if (arg1.isZero()) {
        return F.NIL;
      }
      if (arg1.isOne() || arg1.isMinusOne()) {
        return F.C0;
      }
      // CPD-ON
      if (options[0].isTrue() || arg1.isComplex()) {
        IAST factors = F.NIL;
        if (arg1.isInteger()) {
          factors = GaussianInteger.factorize((IInteger) arg1,
              ((IInteger) arg1).toBigNumerator(), BigInteger.ZERO);
        } else if (arg1.isComplex()) {
          IComplex c = (IComplex) arg1;
          if (c.getRealPart().isInteger() && c.getImaginaryPart().isInteger()) {
            factors = GaussianInteger.factorize(c,
                ((IInteger) c.getRealPart()).toBigNumerator(),
                ((IInteger) c.getImaginaryPart()).toBigNumerator());
          }
        }
        if (!factors.isPresent()) {
          return F.NIL;
        }
        long sum = 0;
        for (int i = 1; i < factors.size(); i++) {
          IAST factor = (IAST) factors.get(i);
          IExpr base = factor.arg1();
          // skip the units 1, -1, I, -I
          if (base.isOne() || base.isMinusOne() || base.isImaginaryUnit()
              || base.isNegativeImaginaryUnit()) {
            continue;
          }
          sum += factor.arg2().toIntDefault();
        }
        return F.ZZ(sum);
      }
      if (arg1.isInteger()) {
        try {
          int argInt = arg1.toIntDefault();
          if (F.isPresent(argInt)) {
            return F.ZZ(applyAsInt(argInt));
          }
        } catch (ArithmeticException e) {
          // fallback if it exceeds int bounds
        }

        if (arg1.isNegative()) {
          arg1 = arg1.negate();
        }
        SortedMap<BigInteger, Integer> map =
            Config.PRIME_FACTORS.factorInteger(((IInteger) arg1).toBigNumerator());
        BigInteger sum = BigInteger.ZERO;
        for (Map.Entry<BigInteger, Integer> entry : map.entrySet()) {
          sum = sum.add(BigInteger.valueOf(entry.getValue()));
        }
        return F.ZZ(sum);
      } else {
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
        if (negExpr.isPresent()) {
          return F.PrimeOmega(negExpr);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "exact", F.stringx(EXACT_MESSAGE));
      setOptions(newSymbol, //
          new IBuiltInSymbol[] {S.GaussianIntegers}, //
          new IExpr[] {S.False});
    }
  }


  /**
   *
   *
   * <pre>
   * PrimePowerQ(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>n</code> is a power of a prime number.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PrimePowerQ(9)
   * True
   *
   * &gt;&gt; PrimePowerQ(52142)
   * False
   *
   * &gt;&gt; PrimePowerQ(-8)
   * True
   *
   * &gt;&gt; PrimePowerQ(371293)
   * True
   *
   * &gt;&gt; PrimePowerQ(1)
   * False
   * </pre>
   */
  private static class PrimePowerQ extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      IExpr gaussian = options[0];
      if (arg1.isInexactNumber()) {
        // Argument `1` in `2` is not an exact number.
        return Errors.printMessage(S.PrimePowerQ, "exact", F.list(arg1, ast.topHead()), engine);
      }
      if (arg1.isFraction() || (arg1.isComplex() && !GaussianInteger.isGaussianInteger(arg1))) {
        // a rational number is tested by its reciprocal, which has to be an integer
        IExpr reciprocal = engine.evaluate(F.Divide(F.C1, arg1));
        if (!reciprocal.isInteger() && !GaussianInteger.isGaussianInteger(reciprocal)) {
          return S.False;
        }
        arg1 = reciprocal;
      }
      if (arg1.isInteger()) {
        if (gaussian.isTrue()) {
          return F.booleSymbol(isGaussianPrimePower(arg1));
        }
        return F.booleSymbol(Primality.isPrimePower(((IInteger) arg1).toBigNumerator()));
      }
      if (GaussianInteger.isGaussianInteger(arg1)) {
        if (gaussian.isFalse()) {
          // Inappropriate parameter: `1`.
          return Errors.printMessage(S.PrimePowerQ, "par",
              F.list(F.Rule(S.GaussianIntegers, S.False)), engine);
        }
        return F.booleSymbol(isGaussianPrimePower(arg1));
      }
      return S.False;
    }

    /** A unit times a power of one Gaussian prime. */
    private static boolean isGaussianPrimePower(IExpr z) {
      IAST factors;
      if (z.isInteger()) {
        IInteger n = (IInteger) z;
        if (n.isZero()) {
          return false;
        }
        factors = GaussianInteger.factorize(n, n.toBigNumerator(), BigInteger.ZERO);
      } else {
        IComplex c = (IComplex) z;
        factors = GaussianInteger.factorize(c, ((IInteger) c.getRealPart()).toBigNumerator(),
            ((IInteger) c.getImaginaryPart()).toBigNumerator());
      }
      if (factors == null || factors.isNIL()) {
        return false;
      }
      int primes = 0;
      for (IExpr factor : factors) {
        IExpr p = factor.isList() ? factor.first() : factor;
        // the units 1, -1, I, -I aren't primes
        if (!(p.isOne() || p.isMinusOne() || p.equals(F.CI) || p.equals(F.CNI))) {
          primes++;
        }
      }
      return primes == 1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "exact", F.stringx(EXACT_MESSAGE));
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, S.GaussianIntegers, S.Automatic);
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class PrimitiveRoot extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        try {
          IInteger n = (IInteger) arg1;
          // n must be > 1
          if (!n.isPositive() || n.isOne()) {
            // Integer greater than `1` expected at position `2` in `3`
            return Errors.printMessage(S.PrimitiveRoot, "intg", F.list(F.C1, F.C1, ast), engine);
          }
          // Determine start of search (1-arg or 2-arg form)
          IInteger startValue = F.C1;
          if (ast.isAST2()) {
            IExpr arg2 = ast.arg2();
            if (!arg2.isInteger() || ((IInteger) arg2).isNegative()) {
              return F.NIL;
            }
            // the search starts with the second argument itself
            startValue = arg2.isZero() ? F.C1 : (IInteger) arg2;
          }
          BigInteger nBig = n.toBigNumerator();
          BigInteger phiBig = Primality.eulerPhi(nBig);
          BigInteger lambdaBig = Primality.charmichaelLambda(nBig);
          // n has primitive roots iff CarmichaelLambda(n) == EulerPhi(n)
          if (!lambdaBig.equals(phiBig)) {
            return F.NIL;
          }
          // Compute distinct prime factors of phi(n) once
          SortedMap<BigInteger, Integer> phiFactors = Config.PRIME_FACTORS.factorInteger(phiBig);
          BigInteger[] primeFactorsOfPhi = phiFactors.keySet().toArray(new BigInteger[0]);
          // Iterate candidates from startValue up to n-1
          IInteger m = startValue;
          int iterationLimit = engine.getIterationLimit();
          int loopCounter = 0;
          while (m.compareTo(n) < 0) {
            if (iterationLimit >= 0 && ++loopCounter > iterationLimit) {
              IterationLimitExceeded.throwIt(loopCounter, ast);
            }
            if (m.gcd(n).isOne()) {
              BigInteger mBig = m.toBigNumerator();
              boolean isPrimitiveRoot = true;
              for (BigInteger p : primeFactorsOfPhi) {
                BigInteger exp = phiBig.divide(p);
                if (mBig.modPow(exp, nBig).equals(BigInteger.ONE)) {
                  isPrimitiveRoot = false;
                  break;
                }
              }
              if (isPrimitiveRoot) {
                return m;
              }
            }
            m = m.add(F.C1);
          }
          return F.NIL;
        } catch (LimitException le) {
          throw le;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.PrimitiveRoot, rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * PrimitiveRootList(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the list of the primitive roots of <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PrimitiveRootList(37)
   * {2,5,13,15,17,18,19,20,22,24,32,35}
   *
   * &gt;&gt; PrimitiveRootList(127)
   * {3,6,7,12,14,23,29,39,43,45,46,48,53,55,56,57,58,65,67,78,83,85,86,91,92,93,96,97,101,106,109,110,112,114,116,118}
   * </pre>
   */
  private static class PrimitiveRootList extends AbstractTrigArg1 {

    @Override
    public boolean evalIsReal(IAST ast) {
      return false;
    }

    /**
     * See:
     * <a href= "http://exploringnumbertheory.wordpress.com/2013/09/09/finding-primitive-roots/">
     * Exploring Number Theory - Finding Primitive Roots</a>
     */
    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInteger()) {
        try {
          // the primitive roots of -n are those of n
          IInteger[] roots = ((IInteger) arg1).abs().primitiveRootList();
          if (roots != null) {
            return F.mapRange(0, roots.length, i -> roots[i]);
          }
        } catch (LimitException le) {
          throw le;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.PrimitiveRootList, rex, engine);
        }
      }
      return F.NIL;
    }


    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * <pre>
   * <code>QuadraticIrrationalQ(expr)
   * </code>
   * </pre>
   * 
   * <p>
   * returns <code>True</code>, if the <code>expr</code> is of the form
   * <code>(p + s * Sqrt(d)) / q</code> for integers <code>p,q,d,s</code>.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Quadratic_irrational_number">Wikipedia - Quadratic
   * irrational number</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/Periodic_continued_fraction">Wikipedia - Periodic
   * continued fraction</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; QuadraticIrrationalQ(5*Sqrt(11))
   * True
   * 
   * &gt;&gt; QuadraticIrrationalQ((7*Sqrt(2) + 1)/11)
   * True
   * 
   * &gt;&gt; QuadraticIrrationalQ(42)
   * False
   * </code>
   * </pre>
   * 
   * <h3>Related terms</h3>
   * <p>
   * <a href="ContinuedFraction.md">ContinuedFraction</a>
   * </p>
   */
  private static class QuadraticIrrationalQ extends AbstractFunctionEvaluator {
    /** The time for the minimal polynomial of a number whose height isn't known or is too large. */
    private static final long MINIMAL_POLYNOMIAL_MILLIS = 1000L;

    /** The digits which are computed beyond the ones which determine the polynomial. */
    private static final int GUARD_DIGITS = 30;

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      return F.booleSymbol(quadraticIrrational(x).isPresent() || isRootOfQuadratic(x, engine));
    }

    /**
     * Whether a real exact number, which isn't written with rational numbers and one square root, is
     * the root of an irreducible quadratic polynomial: <code>Sqrt(3+2*Sqrt(2))</code> is
     * <code>1+Sqrt(2)</code>.
     *
     * <p>
     * The coefficients of such a polynomial are bounded by <code>2*H^2</code> for the height
     * <code>H</code> of the number. So they are an integer relation between <code>x^2, x, 1</code>
     * with a known bound, which the reduction of a lattice finds from the digits of the number; if
     * the lattice has no vector so short, there is none.
     */
    private static boolean isRootOfQuadratic(IExpr x, EvalEngine engine) {
      if (x.isNumber()) {
        return false;
      }
      final double height = logHeight(x, engine);
      if (Double.isNaN(height)) {
        return false;
      }
      final double bits = Math.ceil(1.0 + 2.0 * height);
      // a root of the polynomial is not larger than 1+2*H^2
      final double maxDigits = (5.0 * bits + 104.0) * Math.log10(2.0) + GUARD_DIGITS;
      if (maxDigits > Config.MAX_PRECISION_APFLOAT) {
        return isQuadraticMinimalPolynomial(x, engine);
      }
      final int digits = (int) Math.ceil(maxDigits);
      final int coefficientBits = (int) bits;
      final int scaleBits = 3 * coefficientBits + 100;
      final Apfloat value = realValue(x, digits, engine);
      if (value == null || value.scale() > coefficientBits * Math.log10(2.0) + 2) {
        return false;
      }
      final Apfloat scale =
          new Apfloat(BigInteger.ONE.shiftLeft(scaleBits), Apfloat.INFINITE);
      final BigInteger[][] lattice = LLL.reduce(new BigInteger[][] { //
          {BigInteger.ONE, BigInteger.ZERO, BigInteger.ZERO,
              value.multiply(value).multiply(scale).truncate().toBigInteger()}, //
          {BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO,
              value.multiply(scale).truncate().toBigInteger()}, //
          {BigInteger.ZERO, BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE.shiftLeft(scaleBits)}});
      // the first vector is at most twice as long as the shortest one, which is shorter than 3 times
      // the bound of the coefficients
      final BigInteger bound = BigInteger.valueOf(6).shiftLeft(coefficientBits);
      for (BigInteger coefficient : lattice[0]) {
        if (coefficient.abs().compareTo(bound) > 0) {
          return false;
        }
      }
      final BigInteger a = lattice[0][0];
      final BigInteger b = lattice[0][1];
      final BigInteger discriminant =
          b.multiply(b).subtract(a.multiply(lattice[0][2]).shiftLeft(2));
      // a square is the discriminant of a rational number
      return a.signum() != 0 && discriminant.signum() > 0
          && discriminant.sqrtAndRemainder()[1].signum() != 0;
    }

    /**
     * An upper bound of the base 2 logarithm of the height of an algebraic number, which is written
     * with rational numbers, radicals, <code>Root</code> and <code>AlgebraicNumber</code>.
     *
     * @return {@link Double#NaN} if it isn't written so, infinity if there is no bound
     */
    private static double logHeight(IExpr x, EvalEngine engine) {
      if (x.isRational()) {
        final IRational q = (IRational) x;
        final BigInteger max =
            q.numerator().toBigNumerator().abs().max(q.denominator().toBigNumerator());
        final int shift = Math.max(0, max.bitLength() - 62);
        return shift + Math.log(max.shiftRight(shift).doubleValue() + (shift > 0 ? 1.0 : 0.0))
            / Math.log(2.0);
      }
      if (x instanceof IComplex) {
        final IComplex z = (IComplex) x;
        return 1.0 + logHeight(z.re(), engine) + logHeight(z.im(), engine);
      }
      if (x == S.GoldenRatio) {
        return 1.0;
      }
      if (x.isPlus() || x.isTimes()) {
        double sum = x.isPlus() ? log2(x.argSize()) : 0.0;
        for (IExpr arg : (IAST) x) {
          sum += logHeight(arg, engine);
        }
        return sum;
      }
      if (x.isPower() && x.exponent().isRational()) {
        return logHeight(x.base(), engine) * Math.abs(x.exponent().evalf());
      }
      if (x.isAST(S.Root) && x.isNumericFunction(true)) {
        return x.first().isFunction() ? logHeightOfRoot(x.first(), engine)
            : Double.POSITIVE_INFINITY;
      }
      if (x.isAST(S.AlgebraicNumber, 3) && x.second().isList()) {
        final IAST coefficients = (IAST) x.second();
        final double generator = logHeight(x.first(), engine);
        double sum = log2(coefficients.argSize());
        for (int i = 1; i < coefficients.size(); i++) {
          sum += logHeight(coefficients.get(i), engine) + (i - 1) * generator;
        }
        return sum;
      }
      return Double.NaN;
    }

    /** The height of a root is not larger than the Euclidean norm of the integer coefficients. */
    private static double logHeightOfRoot(IExpr function, EvalEngine engine) {
      final ISymbol t = F.Dummy("t");
      final IExpr coefficients =
          engine.evalQuiet(F.CoefficientList(F.unaryAST1(function, t), t));
      if (!coefficients.isList() || !((IAST) coefficients).forAll(IExpr::isInteger)) {
        return Double.POSITIVE_INFINITY;
      }
      int max = 0;
      for (IExpr coefficient : (IAST) coefficients) {
        max = Math.max(max, ((IInteger) coefficient).toBigNumerator().bitLength());
      }
      return max + log2(coefficients.argSize());
    }

    private static double log2(int n) {
      return Math.log(n) / Math.log(2.0);
    }

    /** @return <code>null</code> if the number isn't real, or its digits can't be computed */
    private static Apfloat realValue(IExpr x, int digits, EvalEngine engine) {
      final long maxPrecision = Math.min(4L * digits, Config.MAX_PRECISION_APFLOAT);
      long precision = digits;
      while (true) {
        final IExpr number = engine.evalQuiet(F.N(x, F.ZZ(precision)));
        if (!number.isNumber()) {
          return null;
        }
        final Apcomplex value = ((INumber) number).apcomplexValue();
        // the rounding errors of a real number, which is written with complex ones
        if (value.imag().signum() != 0 && value.imag().scale() > -digits / 2) {
          return null;
        }
        if (value.real().precision() - value.real().scale() >= digits - GUARD_DIGITS / 2) {
          return value.real();
        }
        if (precision >= maxPrecision) {
          return null;
        }
        precision = Math.min(2 * precision, maxPrecision);
      }
    }

    private static boolean isQuadraticMinimalPolynomial(IExpr x, EvalEngine engine) {
      if (!engine.evaluate(F.Im(x)).isPossibleZero(false)) {
        return false;
      }
      final ISymbol t = F.Dummy("t");
      final IExpr polynomial = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.binaryAST2(S.MinimalPolynomial, x, t)), MINIMAL_POLYNOMIAL_MILLIS);
      return polynomial.isPresent() && polynomial.isFree(S.MinimalPolynomial)
          && engine.evaluate(F.Exponent(polynomial, t)).equals(F.C2);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * <pre>
   * <code>RamseyNumber(r, s)
   * </code>
   * </pre>
   * 
   * <p>
   * returns the Ramsey number <code>R(r,s)</code>. Currently not all values are known for
   * <code>1 &lt;= r &lt;= 4</code>. The function returns unevaluated if the value is unknown.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Ramsey's_theorem">Wikipedia - Ramsey's
   * theorem</a></li>
   * <li><a href="https://oeis.org/A212954">OEIS - A212954</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Table(RamseyNumber(1,j), {j,1,20})
   * {1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1}
   * 
   * &gt;&gt; Table(RamseyNumber(2,j), {j,1,20})
   * {1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20}
   *         
   * &gt;&gt; Table(RamseyNumber(i,j), {i,1,5},{j,i,10})
   * {{1,1,1,1,1,1,1,1,1,1},{2,3,4,5,6,7,8,9,10},{6,9,14,18,23,28,36,RamseyNumber(3,10)},{18,25,RamseyNumber(4,6),RamseyNumber(4,7),RamseyNumber(4,8),RamseyNumber(4,9),RamseyNumber(4,10)}}
   * </code>
   * </pre>
   */
  private static class RamseyNumber extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int r = ast.arg1().toMachineInt();
      int s = ast.arg2().toMachineInt();
      if (r <= 0 || s <= 0) {
        return F.NIL;
      }
      if (r > s) {
        // symmetry across the diagonal: R(r, s) = R(s, r)
        return F.binary(S.RamseyNumber, ast.arg2(), ast.arg1());
      }
      // https://en.wikipedia.org/wiki/Ramsey%27s_theorem#Known_values)
      switch (r) {
        case 1:
          return F.C1;
        case 2:
          return F.ZZ(s);
        case 3:
          switch (s) {
            case 3:
              return F.C6;
            case 4:
              return F.C9;
            case 5:
              return F.ZZ(14);
            case 6:
              return F.ZZ(18);
            case 7:
              return F.ZZ(23);
            case 8:
              return F.ZZ(28);
            case 9:
              return F.ZZ(36);
          }
          break;
        case 4:
          switch (s) {
            case 4:
              return F.ZZ(18);
            case 5:
              return F.ZZ(25);
          }
          break;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * Rationalize(expression)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * convert numerical real or imaginary parts in (sub-)expressions into rational numbers.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Rationalize(6.75)
   * 27/4
   *
   * &gt;&gt; Rationalize(0.25+I*0.33333)
   * 1/4+I*33333/100000
   * </pre>
   */
  public static final class Rationalize extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    /**
     * The exact rational value of every inexact number in <code>expr</code>: unlike
     * <code>Rationalize(expr, 0)</code>, which takes the simplest number within the precision, the
     * number itself.
     */
    public static IExpr exact(IExpr expr) {
      return AbstractFractionSym.rationalize(expr, 0.0, false, true).orElse(expr);
    }

    /**
     * The relative distance within which a convergent of the continued fraction stands for a
     * machine number: five quarters of a unit of the 53rd binary digit.
     */
    private static final double MACHINE_TOLERANCE = 1.25 * Math.pow(2.0, -53);

    /**
     * The first convergent within the precision of an inexact real or complex number, or
     * {@link F#NIL} for any other expression.
     */
    private static @AllowNIL IExpr convergent(IExpr x) {
      x = withDigits(x);
      if (x instanceof INum && x.isMachineNumber()) {
        double value = ((INum) x).doubleValue();
        return Double.isFinite(value)
            ? convergentWithin(new org.hipparchus.fraction.BigFraction(value),
                new org.hipparchus.fraction.BigFraction(MACHINE_TOLERANCE))
            : F.NIL;
      }
      if (x instanceof ApfloatNum) {
        Apfloat value = ((ApfloatNum) x).apfloatValue();
        org.hipparchus.fraction.BigFraction exact = exactFraction(value);
        // five quarters of a unit of the last digit
        org.hipparchus.fraction.BigFraction tolerance = new org.hipparchus.fraction.BigFraction(
            java.math.BigInteger.valueOf(5),
            java.math.BigInteger.TEN.pow((int) Math.min(value.precision(), 100_000)).shiftLeft(2));
        return convergentWithin(exact, tolerance);
      }
      if (x.isInexactNumber() && x instanceof INumber && !x.isReal()) {
        IExpr re = convergent(((INumber) x).re());
        IExpr im = convergent(((INumber) x).im());
        return re.isPresent() && im.isPresent() ? F.Complex(re, im) : F.NIL;
      }
      return F.NIL;
    }

    /**
     * A literal with more digits than a machine number as an arbitrary precision number, any other
     * expression as it is.
     */
    private static IExpr withDigits(IExpr x) {
      return x instanceof NumStr && !x.isMachineNumber() ? ((NumStr) x).promoted() : x;
    }

    /** The exact value of the decimal digits of an arbitrary precision number. */
    private static org.hipparchus.fraction.BigFraction exactFraction(Apfloat value) {
      java.math.BigDecimal decimal = new java.math.BigDecimal(value.toString(true));
      return decimal.scale() <= 0
          ? new org.hipparchus.fraction.BigFraction(decimal.toBigIntegerExact())
          : new org.hipparchus.fraction.BigFraction(decimal.unscaledValue(),
              java.math.BigInteger.TEN.pow(decimal.scale()));
    }

    /**
     * The exact value of a real number, or <code>null</code> if it isn't a rational, machine or
     * arbitrary precision real number.
     */
    private static org.hipparchus.fraction.BigFraction exactFraction(IReal x) {
      if (x instanceof ApfloatNum) {
        return exactFraction(((ApfloatNum) x).apfloatValue());
      }
      if (x instanceof INum) {
        double value = ((INum) x).doubleValue();
        return Double.isFinite(value) ? new org.hipparchus.fraction.BigFraction(value) : null;
      }
      if (x instanceof IRational) {
        IRational q = (IRational) x;
        return new org.hipparchus.fraction.BigFraction(q.toBigNumerator(), q.toBigDenominator());
      }
      return null;
    }

    /**
     * Every inexact real number in <code>expr</code> replaced by the rational number
     * with the smallest denominator within <code>dx</code> of its exact value, so that no digit is
     * lost to a machine number.
     *
     * @return {@link F#NIL} if <code>expr</code> contains no finite inexact real number
     */
    private static @AllowNIL IExpr simplestWithin(IExpr expr, org.hipparchus.fraction.BigFraction dx) {
      java.util.function.Function<IExpr, IExpr> function = number -> {
        final IExpr x = withDigits(number);
        if (x instanceof IComplexNum) {
          final IExpr re = simplestWithin(((IComplexNum) x).re(), dx);
          final IExpr im = simplestWithin(((IComplexNum) x).im(), dx);
          return re.isPresent() && im.isPresent() ? F.Complex(re, im) : F.NIL;
        }
        if (x instanceof INum) {
          org.hipparchus.fraction.BigFraction value = exactFraction((INum) x);
          if (value == null) {
            return F.NIL;
          }
          return simplestNear(value, dx);
        }
        return F.NIL;
      };
      return expr.isAST() ? expr.replaceAll(function) : function.apply(expr);
    }

    /**
     * The rational number with the smallest denominator whose distance to <code>x</code> is less
     * than <code>dx</code>. Of the numbers with this denominator it is the next one towards
     * <code>0</code>, if that is near enough: <code>5.7</code> within <code>2</code> is
     * <code>5</code>.
     */
    private static IRational simplestNear(org.hipparchus.fraction.BigFraction x,
        org.hipparchus.fraction.BigFraction dx) {
      final org.hipparchus.fraction.BigFraction size = x.abs();
      // the ends of the open interval don't count
      final org.hipparchus.fraction.BigFraction inner = dx.multiply(OPEN_INTERVAL);
      final java.math.BigInteger k =
          simplestInInterval(size.subtract(inner), size.add(inner)).getDenominator();
      final org.hipparchus.fraction.BigFraction scaled = size.multiply(k);
      java.math.BigInteger h = scaled.getNumerator().divide(scaled.getDenominator());
      if (size.subtract(new org.hipparchus.fraction.BigFraction(h, k)).compareTo(inner) > 0) {
        h = h.add(java.math.BigInteger.ONE);
      }
      return F.QQ(x.getNumerator().signum() < 0 ? h.negate() : h, k);
    }

    /** Less than <code>1</code> by a few rounding errors of machine numbers. */
    private static final org.hipparchus.fraction.BigFraction OPEN_INTERVAL =
        new org.hipparchus.fraction.BigFraction(
            java.math.BigInteger.ONE.shiftLeft(52).subtract(java.math.BigInteger.ONE),
            java.math.BigInteger.ONE.shiftLeft(52));

    /**
     * The rational number with the smallest denominator in the closed interval
     * <code>[lo, hi]</code>, from the common start of the continued fractions of its ends.
     */
    private static org.hipparchus.fraction.BigFraction simplestInInterval(
        org.hipparchus.fraction.BigFraction lo, org.hipparchus.fraction.BigFraction hi) {
      if (lo.getNumerator().signum() <= 0 && hi.getNumerator().signum() >= 0) {
        return org.hipparchus.fraction.BigFraction.ZERO;
      }
      if (hi.getNumerator().signum() < 0) {
        return simplestInInterval(hi.negate(), lo.negate()).negate();
      }
      // 0 < lo <= hi
      java.util.List<java.math.BigInteger> terms = new java.util.ArrayList<>();
      while (true) {
        java.math.BigInteger floor = lo.getNumerator().divide(lo.getDenominator());
        org.hipparchus.fraction.BigFraction floorFraction =
            new org.hipparchus.fraction.BigFraction(floor);
        if (floorFraction.compareTo(lo) == 0) {
          terms.add(floor);
          break;
        }
        java.math.BigInteger next = floor.add(java.math.BigInteger.ONE);
        if (new org.hipparchus.fraction.BigFraction(next).compareTo(hi) <= 0) {
          terms.add(next);
          break;
        }
        // both ends lie in (floor, floor + 1)
        terms.add(floor);
        org.hipparchus.fraction.BigFraction newLo = hi.subtract(floorFraction).reciprocal();
        hi = lo.subtract(floorFraction).reciprocal();
        lo = newLo;
      }
      org.hipparchus.fraction.BigFraction result =
          new org.hipparchus.fraction.BigFraction(terms.get(terms.size() - 1));
      for (int i = terms.size() - 2; i >= 0; i--) {
        result = new org.hipparchus.fraction.BigFraction(terms.get(i)).add(result.reciprocal());
      }
      return result;
    }

    /**
     * The first convergent of the continued fraction of <code>x</code> within the relative
     * distance <code>relativeTolerance</code>: <code>0.1</code> is <code>1/10</code>.
     */
    private static IExpr convergentWithin(org.hipparchus.fraction.BigFraction x,
        org.hipparchus.fraction.BigFraction relativeTolerance) {
      if (x.getNumerator().signum() == 0) {
        return F.C0;
      }
      final org.hipparchus.fraction.BigFraction value = x.abs();
      final org.hipparchus.fraction.BigFraction tolerance = value.multiply(relativeTolerance);
      java.math.BigInteger h0 = java.math.BigInteger.ZERO;
      java.math.BigInteger h1 = java.math.BigInteger.ONE;
      java.math.BigInteger k0 = java.math.BigInteger.ONE;
      java.math.BigInteger k1 = java.math.BigInteger.ZERO;
      org.hipparchus.fraction.BigFraction rest = value;
      while (true) {
        java.math.BigInteger a = rest.getNumerator().divide(rest.getDenominator());
        java.math.BigInteger h2 = a.multiply(h1).add(h0);
        java.math.BigInteger k2 = a.multiply(k1).add(k0);
        h0 = h1;
        h1 = h2;
        k0 = k1;
        k1 = k2;
        org.hipparchus.fraction.BigFraction convergent = new org.hipparchus.fraction.BigFraction(h1, k1);
        org.hipparchus.fraction.BigFraction fractional =
            rest.subtract(new org.hipparchus.fraction.BigFraction(a));
        if (fractional.getNumerator().signum() == 0
            || convergent.subtract(value).abs().compareTo(tolerance) <= 0) {
          IExpr result = F.QQ(h1, k1);
          return x.getNumerator().signum() < 0 ? result.negate() : result;
        }
        rest = fractional.reciprocal();
      }
    }

    /** The relative uncertainty of a machine number: a unit of its 53rd binary digit. */
    private static final org.hipparchus.fraction.BigFraction MACHINE_UNCERTAINTY =
        new org.hipparchus.fraction.BigFraction(java.math.BigInteger.ONE,
            java.math.BigInteger.ONE.shiftLeft(53));

    /**
     * The fraction which an inexact number <code>x</code> stands for: <code>h/k</code> is taken
     * if <code>x</code> lies within <code>10^-4/k^2</code> of it, where the distance is at least
     * the uncertainty <code>|x|*10^-p</code> of a number of precision <code>p</code>. Of an
     * arbitrary precision number <code>h/k</code> is the first convergent within a unit of its
     * last digit, compared in exact arithmetic, so that no digit is lost to a machine number.
     * <code>N(22/7+10^-10,30)</code> is <code>220000000007/70000000000</code>,
     * <code>N(13/9+10^-12,30)</code> and <code>N(Pi)</code> stay as they are. A complex number
     * is a fraction if both of its parts are.
     *
     * @return <code>x</code> itself if there is no such fraction, {@link F#NIL} if
     *         <code>x</code> is no inexact number
     */
    private static @AllowNIL IExpr nearFraction(IExpr x) {
      final IExpr number = withDigits(x);
      if (number != x) {
        // a literal which is no fraction stays as it was written
        final IExpr fraction = nearFraction(number);
        return fraction.isRational() ? fraction : x;
      }
      if (x instanceof IComplexNum) {
        final IComplexNum z = (IComplexNum) x;
        final IExpr re = nearFraction(z.re());
        final IExpr im = nearFraction(z.im());
        return re.isRational() && im.isRational() ? F.Complex(re, im) : x;
      }
      if (x instanceof ApfloatNum || x instanceof INum) {
        try {
          return nearRealFraction((INum) x);
        } catch (BigIntegerLimitExceeded | java.util.NoSuchElementException ex) {
          // no fraction within reach
          return x;
        }
      }
      return F.NIL;
    }

    /** {@link #nearFraction(IExpr)} of a real number. */
    private static IExpr nearRealFraction(INum x) {
      if (x instanceof ApfloatNum) {
        Apfloat value = ((ApfloatNum) x).apfloatValue();
        if (value.signum() == 0 || (value.isInteger() && value.scale() > 15)) {
          return AbstractFractionSym.rationalize(x, Config.DOUBLE_EPSILON, true, true).orElse(x);
        }
        if (value.scale() < 4L - value.precision()) {
          // |x| < 10^(4-p): every fraction h/k != 0 near x has k >= 1/|x|, which misses
          // |x|*10^-p*k^2 < 10^-4
          return x;
        }
        org.hipparchus.fraction.BigFraction exact = exactFraction(value);
        long digits = Math.min(value.precision(), 100_000L);
        org.hipparchus.fraction.BigFraction relativeUnit = new org.hipparchus.fraction.BigFraction(
            java.math.BigInteger.ONE, java.math.BigInteger.TEN.pow((int) digits));
        long exponent = value.scale() - digits;
        org.hipparchus.fraction.BigFraction unit = exponent >= 0
            ? new org.hipparchus.fraction.BigFraction(java.math.BigInteger.TEN.pow((int) exponent))
            : new org.hipparchus.fraction.BigFraction(java.math.BigInteger.ONE,
                java.math.BigInteger.TEN.pow((int) -exponent));
        IExpr fraction = convergentWithin(exact, unit.divide(exact.abs()));
        return isNearFraction(exact, fraction, relativeUnit) ? fraction : x;
      }
      IExpr fraction =
          AbstractFractionSym.rationalize(x, Config.DOUBLE_EPSILON, true, true).orElse(x);
      if (fraction.isFraction()) {
        return isNearFraction(new org.hipparchus.fraction.BigFraction(x.doubleValue()), fraction,
            MACHINE_UNCERTAINTY) ? fraction : x;
      }
      return fraction;
    }

    /**
     * Test if <code>max(|x - h/k|, |x|*relativeUncertainty) * k^2 &lt; 10^-4</code> for the
     * rational number <code>fraction == h/k</code>.
     */
    private static boolean isNearFraction(org.hipparchus.fraction.BigFraction x, IExpr fraction,
        org.hipparchus.fraction.BigFraction relativeUncertainty) {
      if (!fraction.isRational()) {
        return false;
      }
      IRational q = (IRational) fraction;
      java.math.BigInteger k = q.toBigDenominator();
      org.hipparchus.fraction.BigFraction distance =
          x.subtract(new org.hipparchus.fraction.BigFraction(q.toBigNumerator(), k)).abs();
      org.hipparchus.fraction.BigFraction uncertainty = x.abs().multiply(relativeUncertainty);
      if (distance.compareTo(uncertainty) < 0) {
        distance = uncertainty;
      }
      return distance.multiply(k.multiply(k).multiply(java.math.BigInteger.valueOf(10_000L)))
          .compareTo(org.hipparchus.fraction.BigFraction.ONE) < 0;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1 instanceof INum) {
        arg1 = ((INum) arg1).numericValue();
      }
      double epsilon = Config.DOUBLE_EPSILON;
      boolean useConvergenceMethod = true;
      try {
        if (ast.isAST2()) {
          IReal epsilonExpr = ast.arg2().evalReal();
          if (epsilonExpr == null || epsilonExpr.isNegative()) {
            // Tolerance specification `1` must be a non-negative number.
            return Errors.printMessage(S.Rationalize, "tolnn", F.list(ast.arg2()), engine);
          }
          useConvergenceMethod = false;
          epsilon = epsilonExpr.doubleValue();
          if (arg1.isNumericFunction(true) && !arg1.isList() && !arg1.isExactNumber()) {
            // an exact numeric expression is approximated as a whole; inside a list or any other
            // expression only the inexact numbers are rationalized
            arg1 = engine.evalN(arg1);
          }
          if (epsilonExpr.isZero() || epsilonExpr.isPositive()) {
            IExpr converted = arg1;
            boolean changed = false;
            if (epsilonExpr.isPositive()) {
              // an arbitrary precision number is compared in exact arithmetic with an exact dx
              org.hipparchus.fraction.BigFraction dx = exactFraction(epsilonExpr);
              if (dx != null && dx.getNumerator().signum() > 0) {
                IExpr temp = simplestWithin(arg1, dx);
                if (temp.isPresent()) {
                  converted = temp;
                  changed = true;
                }
              }
            }
            if (epsilon == 0.0) {
              // a dx of zero or below the machine range: every remaining inexact number becomes
              // the simplest rational number it stands for
              IExpr temp = converted.isAST() ? converted.replaceAll(Rationalize::convergent)
                  : convergent(converted);
              if (temp.isPresent()) {
                converted = temp;
                changed = true;
              }
            } else if (changed) {
              // the machine numbers next to the arbitrary precision ones
              converted = AbstractFractionSym.rationalize(converted, epsilon, false, true)
                  .orElse(converted);
            }
            if (changed) {
              return engine.evaluate(converted);
            }
          }
        }
        if (useConvergenceMethod) {
          // each number on its own: one which is no fraction stays as it is
          IExpr converted = arg1.isAST() ? arg1.replaceAll(Rationalize::nearFraction)
              : nearFraction(arg1);
          return converted.isPresent() ? engine.evaluate(converted) : arg1;
        }
        // try to convert into a fractional number
        return AbstractFractionSym.rationalize(arg1, epsilon, useConvergenceMethod, true)
            .orElse(arg1);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // ex.printStackTrace();
        Errors.printMessage(S.Rationalize, rex, engine);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }


  /**
   *
   *
   * <pre>
   * SquareFreeQ(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>n</code> a square free integer number or a square free
   * univariate polynomial.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SquareFreeQ(9)
   * False
   *
   * &gt;&gt; SquareFreeQ(105)
   * True
   * </pre>
   */
  private static final class SquareFreeQ extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (ast.arg1().isList()) {
        // a list is neither a number nor a polynomial: SquareFreeQ({6, 0}) stays unevaluated
        return F.NIL;
      }
      IExpr modulus = options[0];
      IExpr gaussianIntegers = options[1];
      final VariablesSet eVar;
      boolean hasOption = ast.isAST2() ? true : false;
      if (argSize == 2) {
        eVar = new VariablesSet(ast.arg2());
        final VariablesSet exprVariables = new VariablesSet(ast.arg1());
        if (eVar.isSize(1) && exprVariables.size() > 1
            && exprVariables.contains(eVar.getVarList().arg1())) {
          return isSquarefreeIn(ast.arg1(), eVar.getVarList().arg1(), engine);
        }
        if (eVar.isSize(1) && ast.arg1().isFree(eVar.getVarList().arg1())
            && !ast.arg1().isZero()) {
          // no factor of a constant polynomial contains the variable
          return S.True;
        }
        if (eVar.size() != exprVariables.size()) {
          // `1`
          Errors.printMessage(S.SquareFreeQ, "error",
              F.List(F.stringx("Currently not supported: number of variables in expression (" //
                  + exprVariables.size() //
                  + ") unequals number of user variables (" //
                  + eVar.size() //
                  + ").")),
              engine);
          return F.NIL;
        }
        hasOption = false;
      } else {
        eVar = new VariablesSet(ast.arg1());
      }
      if (eVar.isSize(0)) {
        // no variable path
        IExpr arg1 = ast.arg1();
        if (arg1.isZero()) {
          return S.False;
        }
        if (arg1.isExactNumber()) {
          if (!modulus.isZero()) {
            // Inappropriate parameter: `1`.
            return Errors.printMessage(S.SquareFreeQ, "par", F.List(F.Rule(S.Modulus, modulus)),
                engine);
          }
          if (arg1.isInteger()) {
            if (gaussianIntegers.isTrue()) {
              // 2 == -I*(1+I)^2 is square free over the integers only
              return F.booleSymbol(
                  GaussianInteger.isSquareFree((IInteger) arg1, (IInteger) arg1, F.C0));
            }
            return F.booleSymbol(Primality.isSquareFree(((IInteger) arg1).toBigNumerator()));
          }
          if (arg1.isFraction()) {
            return F.booleSymbol(Primality.isSquareFree(((IFraction) arg1).toBigNumerator()) //
                && Primality.isSquareFree(((IFraction) arg1).toBigDenominator()));
          }
          if (arg1.isComplex()) {
            if (gaussianIntegers == S.False) {
              // Inappropriate parameter: `1`.
              return Errors.printMessage(S.SquareFreeQ, "par",
                  F.List(F.Rule(S.GaussianIntegers, S.False)), engine);
            }
            IRational re = ((IComplex) arg1).re();
            if (re.isInteger()) {
              IRational im = ((IComplex) arg1).im();
              if (im.isInteger()) {
                return F.booleSymbol(
                    GaussianInteger.isSquareFree((IComplex) arg1, (IInteger) re, (IInteger) im));
              }

            }
          }
          return S.False;
        }
        // if (arg1.isAtom()) {
        // return S.False;
        // }
        return F.False;
      }
      if (!eVar.isSize(1) && !hasOption) {
        // a multivariate polynomial is square-free if no non-constant factor of its square-free
        // factorization has a multiplicity above 1
        IAST factors = Algebra.squareFreeFactors(ast.arg1(), engine);
        if (factors.isPresent() && factors.forAll(factor -> factor.second().isPositive())) {
          return F.booleSymbol(factors
              .forAll(factor -> factor.first().isNumber() || factor.second().isOne()));
        }
      }
      if (!eVar.isSize(1)) {
        // `1` currently not supported in `2`.
        Errors.printMessage(S.SquareFreeQ, "unsupported", F.List(eVar.getVarList(), S.SquareFreeQ),
            engine);
        return F.NIL;
      }
      try {
        IExpr expr = F.evalExpandAll(ast.arg1(), engine);
        IAST varList = eVar.getVarList();

        if (hasOption) {
          return isSquarefreeWithOption(ast, expr, varList, options, engine);
        }
        if (SparsePolynomials.hasExponentOutOfRange(expr, varList)) {
          return isSquarefreeOfHighDegree(expr, varList.arg1(), engine);
        }
        return F.booleSymbol(isSquarefree(expr, varList));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // JAS may throw RuntimeExceptions
        Errors.printMessage(S.SquareFreeQ, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          new IBuiltInSymbol[] {S.Modulus, S.GaussianIntegers}, //
          new IExpr[] {F.C0, S.Automatic});
    }

    /**
     * Test if <code>expr</code> is square-free as a polynomial in <code>variable</code>, whose
     * coefficients are polynomials in the other variables: <code>x*y^2</code> is square-free in
     * <code>x</code>. That is the case if the greatest common divisor of the polynomial and its
     * derivative with respect to <code>variable</code> doesn't contain <code>variable</code>.
     *
     * @return {@link F#NIL} if <code>expr</code> is no polynomial in <code>variable</code>
     */
    private static @AllowNIL IExpr isSquarefreeIn(IExpr expr, IExpr variable, EvalEngine engine) {
      IExpr polynomial = F.evalExpandAll(expr, engine);
      if (polynomial.isZero() || !polynomial.isPolynomial(F.list(variable))) {
        return F.NIL;
      }
      IExpr derivative = engine.evaluate(F.D(polynomial, variable));
      IExpr gcd = engine.evaluate(F.PolynomialGCD(polynomial, derivative));
      if (!gcd.isFree(S.PolynomialGCD)) {
        return F.NIL;
      }
      return F.booleSymbol(gcd.isFree(variable));
    }

    /**
     * Test a polynomial with exponents beyond the range of an <code>int</code>. A multiple root
     * <code>0</code> is seen from the lowest power, and a binomial <code>a*x^n+b*x^m</code> has no
     * other multiple root.
     *
     * @return {@link F#NIL} if the polynomial has more than two terms and no multiple root
     *         <code>0</code>
     */
    private static @AllowNIL IExpr isSquarefreeOfHighDegree(IExpr expr, IExpr variable,
        EvalEngine engine) {
      IExpr lowest = engine.evaluate(F.Exponent(expr, variable, S.Min));
      if (!lowest.isInteger()) {
        return F.NIL;
      }
      if (((IInteger) lowest).isGT(F.C1)) {
        return S.False;
      }
      return expr.isPlus2() ? S.True : F.NIL;
    }

    private static boolean isSquarefree(IExpr expr, IAST varList) throws JASConversionException {
      JASConvert<BigRational> jas = new JASConvert<BigRational>(varList, BigRational.ZERO);
      GenPolynomial<BigRational> poly = jas.expr2JAS(expr, false);
      if (poly == null) {
        return false;
      }
      FactorAbstract<BigRational> factorAbstract = FactorFactory.getImplementation(BigRational.ONE);
      return factorAbstract.isSquarefree(poly);
    }

    private static IExpr isSquarefreeWithOption(final IAST lst, IExpr expr, IAST varList,
        IExpr[] options, final EvalEngine engine) throws JASConversionException {

      IExpr modulus = options[0];
      IExpr gaussianIntegers = options[1];
      if (modulus.isInteger() && !modulus.isZero()) {
        // found "Modulus" option => use ModIntegerRing
        ModIntegerRing modIntegerRing = JASConvert.option2ModIntegerRing((IInteger) modulus);
        JASConvert<ModInteger> jas = new JASConvert<ModInteger>(varList, modIntegerRing);
        GenPolynomial<ModInteger> poly = jas.expr2JAS(expr, false);
        if (poly == null) {
          return S.False;
        }
        FactorAbstract<ModInteger> factorAbstract = FactorFactory.getImplementation(modIntegerRing);
        return F.booleSymbol(factorAbstract.isSquarefree(poly));
      }
      if (gaussianIntegers == S.True) {
        // found "GaussianIntegers->True" option => factor over the Gaussian integers (complex
        // numbers with rational real and imaginary parts)
        ComplexRing<BigRational> complexRing = new ComplexRing<BigRational>(BigRational.ONE);
        JASConvert<edu.jas.poly.Complex<BigRational>> jas =
            new JASConvert<edu.jas.poly.Complex<BigRational>>(varList, complexRing);
        GenPolynomial<edu.jas.poly.Complex<BigRational>> poly = jas.expr2JAS(expr, false);
        if (poly == null) {
          return S.False;
        }
        FactorAbstract<edu.jas.poly.Complex<BigRational>> factorAbstract =
            FactorFactory.getImplementation(complexRing);
        return F.booleSymbol(factorAbstract.isSquarefree(poly));
      }
      // GaussianIntegers->Automatic or GaussianIntegers->False:
      // use the squarefree test over the rational numbers
      try {
        return F.booleSymbol(isSquarefree(expr, varList));
      } catch (JASConversionException jce) {
        if (gaussianIntegers == S.False) {
          // Inappropriate parameter: `1`.
          return Errors.printMessage(S.SquareFreeQ, "par",
              F.List(F.Rule(S.GaussianIntegers, S.False)), engine);
        }
      }
      return S.False;
    }

  }


  /**
   * <pre>
   * <code>SquaresR(k, intNumber)
   * </code>
   * </pre>
   * 
   * <p>
   * counts the numbers of the representation of <code>intNumber</code> as sum of <code>x^2</code>
   * terms which occur <code>k</code> times.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Sum_of_squares_function">Wikipedia - Sum of squares
   * function</a></li>
   * <li><a href="https://en.wikipedia.org/wiki/Sum_of_two_squares_theorem">Wikipedia - Sum of two
   * quares function</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; SquaresR(8, 30)
   * 395136
   * </code>
   * </pre>
   */

  private static class SquaresR extends AbstractFunctionEvaluator
      implements java.util.function.IntBinaryOperator {
    @Override
    public int applyAsInt(int d, int n) {
      if (d <= 0 || n < 0) {
        throw new IllegalArgumentException("SquaresR out of domain");
      }
      BigInteger r = squaresR(d, F.ZZ(n), EvalEngine.get());
      if (r == null || r.bitLength() > 31) {
        throw new IllegalArgumentException("SquaresR out of the int range");
      }
      return r.intValue();
    }

    /** <code>x^e + x^(e-1)*y + ... + x*y^(e-1) + y^e</code> */
    private static BigInteger powerSum(BigInteger x, BigInteger y, int e) {
      BigInteger sum = BigInteger.ONE;
      BigInteger power = BigInteger.ONE;
      for (int j = 1; j <= e; j++) {
        power = power.multiply(x);
        sum = sum.multiply(y).add(power);
      }
      return sum;
    }

    /**
     * The number of representations of <code>n</code> as a sum of 2, 4, 6 or 8 squares. The divisor
     * sums of Jacobi are multiplicative, so they are products over the prime powers of
     * <code>n</code>. See
     * <a href="https://en.wikipedia.org/wiki/Sum_of_squares_function">Wikipedia - Sum of squares
     * function</a>.
     *
     * @return <code>null</code> if <code>n</code> could not be factored
     */
    private static BigInteger evenSquaresR(int d, IInteger n) {
      if (n.isZero()) {
        // the sum of d zeros
        return BigInteger.ONE;
      }
      BigInteger r = BigInteger.ONE;
      BigInteger r6 = BigInteger.ONE;
      if (!n.isOne()) {
        IAST factorsList = n.factorInteger();
        if (!factorsList.isList()) {
          return null;
        }
        for (int i = 1; i < factorsList.size(); i++) {
          IAST primePower = (IAST) factorsList.get(i);
          BigInteger p = ((IInteger) primePower.arg1()).toBigNumerator();
          int e = primePower.arg2().toIntDefault();
          boolean isTwo = p.equals(BigInteger.TWO);
          // the character modulo 4
          BigInteger chi =
              isTwo ? BigInteger.ZERO : p.testBit(1) ? BigInteger.ONE.negate() : BigInteger.ONE;
          BigInteger factor;
          switch (d) {
            case 2:
              factor = powerSum(chi, BigInteger.ONE, e);
              break;
            case 4:
              // the divisors which are not a multiple of 4
              factor = isTwo ? BigInteger.valueOf(3) : powerSum(p, BigInteger.ONE, e);
              break;
            case 6: {
              BigInteger square = p.multiply(p);
              factor = powerSum(square, chi, e);
              r6 = r6.multiply(powerSum(square.multiply(chi), BigInteger.ONE, e));
              break;
            }
            default:
              factor = powerSum(p.pow(3), BigInteger.ONE, e);
              if (isTwo) {
                // the odd divisors of an even number count negative
                factor = factor.subtract(BigInteger.TWO);
              }
          }
          r = r.multiply(factor);
        }
      }
      switch (d) {
        case 2:
          return r.shiftLeft(2);
        case 4:
          return r.shiftLeft(3);
        case 6:
          return r.shiftLeft(4).subtract(r6.shiftLeft(2));
        default:
          return r.shiftLeft(4);
      }
    }

    /**
     * The number of representations of <code>n</code> as a sum of <code>d</code> squares, where
     * the order and the signs count.
     *
     * @param d a positive number
     * @return <code>null</code> if <code>n</code> is too large
     */
    private static BigInteger squaresR(int d, IInteger n, EvalEngine engine) {
      if (n.isNegative()) {
        return BigInteger.ZERO;
      }
      if (d == 1) {
        if (n.isZero()) {
          return BigInteger.ONE;
        }
        BigInteger[] root = n.toBigNumerator().sqrtAndRemainder();
        return root[1].signum() == 0 ? BigInteger.TWO : BigInteger.ZERO;
      }
      if (d <= 8 && (d & 1) == 0) {
        return evenSquaresR(d, n);
      }
      final int k = n.toIntDefault();
      if (k < 0) {
        return null;
      }
      if (d <= 9) {
        // the last square is i^2 or (-i)^2, the other d-1 have a closed form
        BigInteger sum = BigInteger.ZERO;
        for (long i = 0; i * i <= k; i++) {
          engine.checkTimeLimit();
          BigInteger r = evenSquaresR(d - 1, F.ZZ(k - i * i));
          if (r == null) {
            return null;
          }
          sum = sum.add(i == 0 ? r : r.shiftLeft(1));
        }
        return sum;
      }
      if (k >= Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(k);
      }
      // the coefficients of g = f^d for the theta series f = 1+2*q+2*q^4+2*q^9+..., from
      // f*g' = d*f'*g: m*g(m) = 2*Sum((d+1)*i^2-m)*g(m-i^2), {i, 1, Sqrt(m)})
      BigInteger[] g = new BigInteger[k + 1];
      g[0] = BigInteger.ONE;
      for (int m = 1; m <= k; m++) {
        engine.checkTimeLimit();
        BigInteger sum = BigInteger.ZERO;
        for (long i = 1; i * i <= m; i++) {
          long square = i * i;
          sum = sum.add(
              g[(int) (m - square)].multiply(BigInteger.valueOf((d + 1L) * square - m)));
        }
        g[m] = sum.shiftLeft(1).divide(BigInteger.valueOf(m));
      }
      return g[k];
    }

    /** {@inheritDoc} */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int d = ast.arg1().toMachineInt();
      if (d == 0 && ast.arg2().isInteger()) {
        // 0 is the only sum of no squares
        return ast.arg2().isZero() ? F.C1 : F.C0;
      }
      if (d <= 0) {
        // The value `1` in position `2` must be a non-negative machine sized integer
        return Errors.printPositionMessage(S.SquaresR, "pint", ast, 1, engine);
      }
      if (ast.arg2().isInteger()) {
        BigInteger r = squaresR(d, (IInteger) ast.arg2(), engine);
        if (r != null) {
          return F.ZZ(r);
        }
      }
      if (ast.arg2().isInteger()) {
        // The value `1` in position `2` must be a non-negative machine sized integer
        return Errors.printPositionMessage(S.SquaresR, "pint", ast, 2, engine);
      }
      if (ast.arg2().isNumber()) {
        // Integer expected at position `2` in `1`.
        return Errors.printMessage(S.SquaresR, "int", F.list(ast, F.C2), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * <pre>
   * <code>PowersRepresentations(intNumber, k, exponent)
   * </code>
   * </pre>
   * 
   * <p>
   * computes the representations of the <code>intNumber</code> as sum of <code>x^exponent</code>
   * terms which occur <code>k</code> times.
   * </p>
   * 
   * <p>
   * See
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Sum_of_squares_function">Wikipedia - Sum of squares
   * function</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; PowersRepresentations(8174, 6, 3)
   * {{0,0,4,10,13,17},{0,3,6,7,9,19},{0,7,10,12,12,15},{1,1,1,11,14,16},{1,3,5,12,13,16},{1,4,5,5,10,19},{1,5,6,10,10,18},{2,3,4,6,10,19},{3,3,3,4,13,18},{3,5,9,10,13,16},{4,5,6,13,13,15},{4,9,12,12,12,13},{5,9,9,13,13,13},{7,7,10,10,14,14}}
   * 
   * &gt;&gt; 2^3+3^3+4^3+6^3+10^3+19^3
   * 8174
   * </code>
   * </pre>
   */
  private static class PowersRepresentations extends AbstractFunctionEvaluator {

    /**
     * Compute <code>PowersRepresentations(n,k,p)</code> recursively and collect the resulting
     * integer lists in <code>resultList</code>.
     * 
     * @param resultList
     * @param intList
     * @param start
     * @param n the number which should be represented by the sum of powers
     *        <code>n1^k + n2^k + ...</code>
     * @param k the resulting number of integers in each intList
     * @param p the exponent
     */
    private static void powersRepresentationsRecursive(IASTAppendable resultList,
        IASTAppendable intList, long start, long n, int k, int p) {
      if (k == 0) {
        if (n == 0) {
          resultList.append(intList);
        }
        return;
      }
      if (n < 0) {
        return;
      }

      for (long i = start; i <= n; i++) {
        long checkedPow = LongMath.checkedPow(i, p);
        if (checkedPow > n) {
          return;
        }
        long n2 = n - checkedPow;
        IASTAppendable subList = intList.copyAppendable();
        subList.append(i);
        powersRepresentationsRecursive(resultList, subList, i, n2, k - 1, p);
      }

    }

    /**
     * The representations <code>n = a^2 + b^2</code> with <code>0 <= a <= b</code>, ordered by
     * <code>a</code>, from the factorization of <code>n</code>: a prime <code>p = 1 (mod 4)</code>
     * is <code>x^2 + y^2</code>, a prime <code>q = 3 (mod 4)</code> has an even exponent or there is
     * no representation. Each choice of how the exponent of <code>p</code> is shared between the
     * Gaussian prime <code>x + i*y</code> and its conjugate gives one product <code>a + i*b</code>.
     */
    private static IAST sumsOfTwoSquares(BigInteger n, EvalEngine engine) {
      if (n.signum() == 0) {
        return F.list(F.list(F.C0, F.C0));
      }
      SortedMap<BigInteger, Integer> factors = Config.PRIME_FACTORS.factorInteger(n);
      // the Gaussian products, each as {real part, imaginary part}
      List<BigInteger[]> products = new ArrayList<BigInteger[]>();
      products.add(new BigInteger[] {BigInteger.ONE, BigInteger.ZERO});
      final BigInteger four = BigInteger.valueOf(4);
      for (Map.Entry<BigInteger, Integer> entry : factors.entrySet()) {
        final BigInteger prime = entry.getKey();
        final int exponent = entry.getValue();
        final int residue = prime.mod(four).intValue();
        if (residue == 3) {
          if ((exponent & 1) != 0) {
            return F.CEmptyList;
          }
          BigInteger scale = prime.pow(exponent / 2);
          for (BigInteger[] z : products) {
            z[0] = z[0].multiply(scale);
            z[1] = z[1].multiply(scale);
          }
          continue;
        }
        BigInteger[] gaussianPrime = residue == 2 ? new BigInteger[] {BigInteger.ONE, BigInteger.ONE}
            : gaussianPrimeAbove(prime);
        // the powers of the Gaussian prime and of its conjugate
        BigInteger[][] powers = new BigInteger[exponent + 1][];
        BigInteger[][] conjugatePowers = new BigInteger[exponent + 1][];
        powers[0] = new BigInteger[] {BigInteger.ONE, BigInteger.ZERO};
        conjugatePowers[0] = powers[0];
        BigInteger[] conjugate = {gaussianPrime[0], gaussianPrime[1].negate()};
        for (int i = 1; i <= exponent; i++) {
          powers[i] = gaussianTimes(powers[i - 1], gaussianPrime);
          conjugatePowers[i] = gaussianTimes(conjugatePowers[i - 1], conjugate);
        }
        List<BigInteger[]> next = new ArrayList<BigInteger[]>();
        // 1+i and its conjugate are associates: one split is enough for the prime 2
        final int splits = residue == 2 ? 0 : exponent;
        for (BigInteger[] z : products) {
          for (int a = 0; a <= splits; a++) {
            engine.checkTimeLimit();
            BigInteger[] factor = residue == 2 ? powers[exponent]
                : gaussianTimes(powers[a], conjugatePowers[exponent - a]);
            next.add(gaussianTimes(z, factor));
          }
        }
        products = next;
      }
      java.util.TreeMap<BigInteger, BigInteger> pairs = new java.util.TreeMap<BigInteger, BigInteger>();
      for (BigInteger[] z : products) {
        BigInteger a = z[0].abs();
        BigInteger b = z[1].abs();
        if (a.compareTo(b) > 0) {
          BigInteger t = a;
          a = b;
          b = t;
        }
        pairs.put(a, b);
      }
      IASTAppendable result = F.ListAlloc(pairs.size());
      for (Map.Entry<BigInteger, BigInteger> pair : pairs.entrySet()) {
        result.append(F.list(F.ZZ(pair.getKey()), F.ZZ(pair.getValue())));
      }
      return result;
    }

    private static BigInteger[] gaussianTimes(BigInteger[] u, BigInteger[] v) {
      return new BigInteger[] {u[0].multiply(v[0]).subtract(u[1].multiply(v[1])),
          u[0].multiply(v[1]).add(u[1].multiply(v[0]))};
    }

    /**
     * The Gaussian prime <code>x + i*y</code> with <code>x^2 + y^2 = p</code> for a prime
     * <code>p = 1 (mod 4)</code>: a square root <code>r</code> of <code>-1</code> modulo
     * <code>p</code> is reduced with the Euclidean algorithm until the remainder is below
     * <code>Sqrt(p)</code>.
     */
    private static BigInteger[] gaussianPrimeAbove(BigInteger p) {
      final BigInteger pMinus1 = p.subtract(BigInteger.ONE);
      final BigInteger quarter = pMinus1.shiftRight(2);
      BigInteger r = null;
      for (BigInteger c = BigInteger.TWO;; c = c.add(BigInteger.ONE)) {
        // c is a quadratic non-residue if c^((p-1)/2) is -1
        BigInteger root = c.modPow(quarter, p);
        if (root.multiply(root).mod(p).equals(pMinus1)) {
          r = root;
          break;
        }
      }
      BigInteger a = p;
      BigInteger b = r;
      while (b.multiply(b).compareTo(p) > 0) {
        BigInteger t = a.mod(b);
        a = b;
        b = t;
      }
      BigInteger y = p.subtract(b.multiply(b)).sqrt();
      return new BigInteger[] {b, y};
    }

    /** {@inheritDoc} */
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger() && !ast.arg1().isNegative() && ast.arg2().equals(F.C2)
          && ast.arg3().equals(F.C2)) {
        // the sums of two squares are read from the factorization of n of any size
        return sumsOfTwoSquares(((IInteger) ast.arg1()).toBigNumerator(), engine);
      }

      long n = ast.arg1().toLongDefault();
      if (F.isNotPresent(n)) {
        // Machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(S.PowersRepresentations, "pint", ast, 1, engine);
      }
      int k = ast.arg2().toMachineInt();
      if (k < 0) {
        // The value `1` in position `2` must be a non-negative machine sized integer
        return Errors.printPositionMessage(S.PowersRepresentations, "pint", ast, 2, engine);
      }
      int p = ast.arg3().toMachineInt();
      if (p <= 0) {
        // The value `1` of argument `2` must be a positive integer
        return Errors.printMessage(S.PowersRepresentations, "ppnt", F.List(ast.arg3(), F.C3),
            engine);
      }
      if (k == 0) {
        return F.CEmptyList;
      }
      if (n < 0) {
        return F.CEmptyList;
      }


      try {
        IASTAppendable result = F.ListAlloc();
        powersRepresentationsRecursive(result, F.ListAlloc(k), 0, n, k, p);
        return result;
      } catch (ArithmeticException aex) {
        // from LongMath#checkedPow()
        return Errors.printMessage(S.PowersRepresentations, aex, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    // @Override
    // public void setUp(final ISymbol newSymbol) {
    // }
  }


  /**
   *
   *
   * <pre>
   * StirlingS1(n, k)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Stirling numbers of the first kind.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Stirling_numbers_of_the_first_kind">Wikipedia -
   * Stirling numbers of the first kind</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; StirlingS1(9, 6)
   * -4536
   * </pre>
   */
  private static class StirlingS1 extends AbstractFunctionEvaluator {

    /** Print the message <code>intnm</code> for the first negative integer. */
    static @AllowNIL IExpr negativeStirlingArgument(IAST ast, EvalEngine engine) {
      final int position = ast.indexOf(x -> x.isInteger() && x.isNegative());
      // Non-negative machine-sized integer expected at position `2` in `1`.
      return position < 0 ? F.NIL
          : Errors.printMessage(ast.topHead(), "intnm", F.List(ast, F.ZZ(position)), engine);
    }

    private static @AllowNIL IExpr stirlingS1(IInteger n, IInteger m) {
      IInteger nSubtract1 = n.subtract(F.C1);
      if (n.isPositive() && m.isOne()) {
        return Times(F.Power(-1, nSubtract1), F.Factorial(nSubtract1));
      }
      IInteger factorPlusMinus1;
      if (n.isPositive() && m.equals(F.C2)) {
        if (n.isOdd()) {
          factorPlusMinus1 = F.CN1;
        } else {
          factorPlusMinus1 = F.C1;
        }
        return Times(factorPlusMinus1, F.Factorial(nSubtract1), F.HarmonicNumber(nSubtract1));
      }

      IInteger nSubtractm = n.subtract(m);

      IInteger nTimes2Subtractm = n.add(n.subtract(m));

      int counter = nSubtractm.toIntDefault();
      if (counter > Integer.MIN_VALUE) {
        final EvalEngine engine = EvalEngine.get();
        int iterationLimit = engine.getIterationLimit();
        if (iterationLimit >= 0 && iterationLimit <= counter) {
          // too many terms for the exact sum; unevaluated
          return F.NIL;
        }
        // the integer terms are added pairwise
        return F.sumRational(i -> {
          IInteger value = F.ZZ(i);
          IInteger k = value.add(nSubtractm);
          IInteger term = AbstractIntegerSym.binomial(value.add(nSubtract1), k)
              .multiply(AbstractIntegerSym.binomial(nTimes2Subtractm, nSubtractm.subtract(value)))
              .multiply((IInteger) engine.evaluate(F.StirlingS2(k, value)));
          return value.isOdd() ? term.negate() : term;
        }, 0, counter, 1);
      }
      // Machine-sized integer expected at position `2` in `1`.
      throw new ArgumentTypeException("intm", F.list(F.ZZ(1), F.StirlingS1(n, m)));
    }

    /** {@inheritDoc} */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr m = ast.arg2();
      if (n.isNegativeResult() || m.isNegativeResult()) {
        return negativeStirlingArgument(ast, engine);
      }
      if (n.isZero() && m.isZero()) {
        return F.C1;
      }
      if (n.isZero() && m.isPositiveResult()) {
        return C0;
      }

      if (n.isInteger() && m.isInteger()) {
        if (n.equals(m)) {
          return F.C1;
        }
        return stirlingS1((IInteger) n, (IInteger) m);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * StirlingS2(n, k)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Stirling numbers of the second kind.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "http://en.wikipedia.org/wiki/Stirling_numbers_of_the_second_kind">Wikipedia -
   * Stirling numbers of the second kind</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; StirlingS2(10, 6)
   * 22827
   * </pre>
   */
  private static class StirlingS2 extends AbstractFunctionEvaluator implements IntBinaryOperator {
    @Override
    public int applyAsInt(int n, int k) {
      if (n < 0 || k < 0 || k > n)
        throw new ArithmeticException("Out of domain");
      return stirlingS2(n, F.ZZ(k), k).toInt(); // Throws ArithmeticException if > MAX_VALUE
    }

    /** {@inheritDoc} */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr nArg1 = ast.arg1();
        IExpr kArg2 = ast.arg2();
        if (nArg1.isNegativeResult() || kArg2.isNegativeResult()) {
          return StirlingS1.negativeStirlingArgument(ast, engine);
        }
        if (nArg1.isZero() && kArg2.isZero()) {
          return F.C1;
        }
        if (nArg1.isInteger() && kArg2.isInteger()) {
          IInteger ki = (IInteger) kArg2;
          if (ki.greaterThan(nArg1).isTrue()) {
            return C0;
          }
          if (ki.equals(nArg1)) {
            return C1;
          }
          if (ki.isZero()) {
            return C0;
          }
          if (ki.isOne()) {
            // {n,1}==1
            return C1;
          }
          if (ki.equals(C2)) {
            // {n,2}==2^(n-1)-1
            return Subtract(Power(C2, Subtract(nArg1, C1)), C1);
          }

          int n = Validate.checkNonNegativeIntType(ast, 1);
          int k = ki.toIntDefault(0);
          if (k != 0) {
            return stirlingS2(n, ki, k);
          }
        }
      } catch (MathRuntimeException mre) {
        Errors.printMessage(S.StirlingS2, mre, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }


    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * Subfactorial(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the subfactorial number of the integer <code>n</code>
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Derangement">Wikipedia - Derangement</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Subfactorial(12)
   * 176214841
   * </pre>
   */
  private static class Subfactorial extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      return functionExpand(n);
    }

    private static IExpr functionExpand(IExpr n) {
      // Gamma(1+n,-1)/E
      return F.Times(F.Exp(F.CN1), F.Gamma(F.Plus(F.C1, n), F.CN1));
    }

    /**
     * Iterative subfactorial algorithm based on the recurrence: <code>
     * Subfactorial(n) = n * Subfactorial(n-1) + (-1)^n</code> See
     * <a href="http://en.wikipedia.org/wiki/Derangement">Wikipedia - Derangement</a>
     *
     * <pre>
     * result = 1;
     * for (long i = 3; i &lt;= n; i++) {
     *   result = (result * i);
     *   if (i is ODD) {
     *     result = (result - 1);
     *   } else {
     *     result = (result + 1);
     *   }
     * }
     * </pre>
     *
     * @param n
     * @return
     */
    private static IInteger subFactorial(final long n) {
      if (0L <= n && n <= 2L) {
        return n != 1L ? F.C1 : F.C0;
      }
      IInteger result = F.C1;
      boolean isOdd = true;
      for (long i = 3; i <= n; i++) {
        result = AbstractIntegerSym.valueOf(i).multiply(result);
        if (isOdd) {
          // result = (result - 1)
          result = result.subtract(F.C1);
          isOdd = false;
        } else {
          // result = (result + 1)
          result = result.add(F.C1);
          isOdd = true;
        }
      }
      return result;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      return subfactorial(arg1, engine.isNumericMode()).eval(engine);
    }

    protected @AllowNIL IExpr subfactorial(IExpr arg1, boolean numericMode) {
      if (arg1.isInteger() && arg1.isPositive()) {
        try {
          long n = ((IInteger) arg1).toLong();
          return subFactorial(n);
        } catch (ArithmeticException ae) {
          Errors.printMessage(S.Subfactorial, ae, EvalEngine.get());
        }
        return F.NIL;
      }
      if (arg1.isZero()) {
        return F.C1;
      }
      if (numericMode && arg1.isNumericFunction()) {
        return functionExpand(arg1);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  /**
   * <code>RamanujanTau(n)</code> - the coefficient of <code>q^n</code> in
   * <code>q * Product((1 - q^k)^24, {k, 1, Infinity})</code>.
   *
   * <p>
   * The function is multiplicative and <code>tau(p^(k+1)) = tau(p)*tau(p^k) -
   * p^11*tau(p^(k-1))</code>; the values at primes come from Niebur's formula
   * <code>tau(n) = n^4*sigma(n) - 24*Sum(i^2*(35*i^2 - 52*i*n + 18*n^2)*sigma(i)*sigma(n-i), {i,
   * 1, n-1})</code>.
   */
  private static final class RamanujanTau extends AbstractFunctionEvaluator {
    /** The largest prime factor of an argument; the formula needs a table of this size. */
    private static final int MAX_PRIME = 20_000_000;

    private static final BigInteger TWENTY_FOUR = BigInteger.valueOf(24L);

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isInteger()) {
        return F.NIL;
      }
      IInteger n = (IInteger) ast.arg1();
      if (n.isZero() || n.isNegative()) {
        return F.C0;
      }
      if (n.isOne()) {
        return F.C1;
      }
      IAST factors = n.factorInteger();
      BigInteger tau = BigInteger.ONE;
      for (int i = 1; i < factors.size(); i++) {
        IAST factor = (IAST) factors.get(i);
        int p = factor.arg1().toIntDefault();
        if (F.isNotPresent(p) || p > MAX_PRIME) {
          return F.NIL;
        }
        tau = tau.multiply(primePowerTau(p, factor.arg2().toIntDefault(), engine));
      }
      return F.ZZ(tau);
    }

    private static BigInteger primePowerTau(int p, int k, EvalEngine engine) {
      BigInteger tauP = primeTau(p, engine);
      BigInteger p11 = BigInteger.valueOf(p).pow(11);
      BigInteger previous = BigInteger.ONE;
      BigInteger current = tauP;
      for (int i = 2; i <= k; i++) {
        BigInteger next = tauP.multiply(current).subtract(p11.multiply(previous));
        previous = current;
        current = next;
      }
      return current;
    }

    private static BigInteger primeTau(int n, EvalEngine engine) {
      int[] sigma = new int[n];
      for (int d = 1; d < n; d++) {
        if ((d & 0xFFFF) == 0) {
          engine.checkTimeLimit();
        }
        for (int m = d; m < n; m += d) {
          sigma[m] += d;
        }
      }
      BigInteger bigN = BigInteger.valueOf(n);
      BigInteger sum = BigInteger.ZERO;
      for (int i = 1; i < n; i++) {
        if ((i & 0xFFFF) == 0) {
          engine.checkTimeLimit();
        }
        BigInteger bigI = BigInteger.valueOf(i);
        BigInteger weight = bigI.multiply(bigI)
            .multiply(BigInteger.valueOf(35L).multiply(bigI).multiply(bigI)
                .subtract(BigInteger.valueOf(52L).multiply(bigI).multiply(bigN))
                .add(BigInteger.valueOf(18L).multiply(bigN).multiply(bigN)));
        sum = sum.add(weight.multiply(BigInteger.valueOf((long) sigma[i] * sigma[n - i])));
      }
      // the sum of the divisors of the prime n is n + 1
      return bigN.pow(4).multiply(bigN.add(BigInteger.ONE)).subtract(TWENTY_FOUR.multiply(sum));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.BellB.setEvaluator(new BellB());
      S.BernoulliB.setEvaluator(new BernoulliB());
      S.Binomial.setEvaluator(new Binomial());
      S.CarmichaelLambda.setEvaluator(new CarmichaelLambda());
      S.CatalanNumber.setEvaluator(new CatalanNumber());
      S.ChineseRemainder.setEvaluator(new ChineseRemainder());
      S.Convergents.setEvaluator(new Convergents());
      S.ContinuedFraction.setEvaluator(new ContinuedFraction());
      S.CoprimeQ.setEvaluator(new CoprimeQ());
      S.DedekindNumber.setEvaluator(new DedekindNumber());
      S.DiracDelta.setEvaluator(new DiracDelta());
      S.Divisible.setEvaluator(new Divisible());
      S.DivisorSum.setEvaluator(new DivisorSum());
      S.DivisorSigma.setEvaluator(new DivisorSigma());
      S.EulerE.setEvaluator(new EulerE());
      S.EulerPhi.setEvaluator(new EulerPhi());
      S.ExtendedGCD.setEvaluator(new ExtendedGCD());
      S.Factorial.setEvaluator(new Factorial());
      S.FactorialPower.setEvaluator(new FactorialPower());
      S.Factorial2.setEvaluator(new Factorial2());
      S.FactorInteger.setEvaluator(new FactorInteger());
      S.GoldbachList.setEvaluator(new GoldbachList());
      S.Fibonacci.setEvaluator(new Fibonacci());
      S.FindLinearRecurrence.setEvaluator(new FindLinearRecurrence());
      S.FrobeniusNumber.setEvaluator(new FrobeniusNumber());
      S.FromContinuedFraction.setEvaluator(new FromContinuedFraction());
      S.Hyperfactorial.setEvaluator(new Hyperfactorial());
      S.JacobiSymbol.setEvaluator(new JacobiSymbol());
      S.KroneckerSymbol.setEvaluator(new KroneckerSymbol());
      S.LinearRecurrence.setEvaluator(new LinearRecurrence());
      S.LiouvilleLambda.setEvaluator(new LiouvilleLambda());
      S.LucasL.setEvaluator(new LucasL());
      S.MangoldtLambda.setEvaluator(new MangoldtLambda());
      S.MersennePrimeExponent.setEvaluator(new MersennePrimeExponent());
      S.MersennePrimeExponentQ.setEvaluator(new MersennePrimeExponentQ());
      S.ModularInverse.setEvaluator(new ModularInverse());
      S.MoebiusMu.setEvaluator(new MoebiusMu());
      S.Multinomial.setEvaluator(new Multinomial());
      S.MultiplicativeOrder.setEvaluator(new MultiplicativeOrder());
      S.NextPrime.setEvaluator(new NextPrime());
      S.PartitionsP.setEvaluator(new PartitionsP());
      S.PartitionsQ.setEvaluator(new PartitionsQ());
      S.PerfectNumber.setEvaluator(new PerfectNumber());
      S.PerfectNumberQ.setEvaluator(new PerfectNumberQ());
      S.PowersRepresentations.setEvaluator(new PowersRepresentations());
      S.Prime.setEvaluator(new Prime());
      S.RamanujanTau.setEvaluator(new RamanujanTau());
      S.PrimeOmega.setEvaluator(new PrimeOmega());
      S.PrimePowerQ.setEvaluator(new PrimePowerQ());
      S.PrimitiveRoot.setEvaluator(new PrimitiveRoot());
      S.PrimitiveRootList.setEvaluator(new PrimitiveRootList());
      S.QuadraticIrrationalQ.setEvaluator(new QuadraticIrrationalQ());
      S.RamseyNumber.setEvaluator(new RamseyNumber());
      S.Rationalize.setEvaluator(new Rationalize());
      S.SquareFreeQ.setEvaluator(new SquareFreeQ());
      S.SquaresR.setEvaluator(new SquaresR());
      S.StirlingS1.setEvaluator(new StirlingS1());
      S.StirlingS2.setEvaluator(new StirlingS2());
      S.Subfactorial.setEvaluator(new Subfactorial());
    }

  }

  public static boolean check(IExpr n, IExpr k, IExpr delta, EvalEngine engine) {
    return engine.evalEqual(n, k.plus(delta));
  }

  /**
   * Returns the rising factorial <code>n*(n+1)*...*(n+k-1)</code>
   *
   * @param n
   * @param k
   */
  public static IInteger risingFactorial(int n, int k) {
    if (k == 0) {
      return F.C1;
    }
    IInteger result = AbstractIntegerSym.valueOf(n);
    for (int i = n + 1; i < n + k; i++) {
      result = result.multiply(i);
    }
    return result;
  }

  public static void initialize() {
    Initializer.init();
  }

  /**
   * Compute the binomial coefficient <code>n choose k</code> as a polynomial in n. Assumption:
   * <code>n &gt; k</code>.
   * 
   * @param n the expression <code>n</code> in the binomial coefficient <code>n choose k</code>
   * @param k the integer <code>k</code> in the binomial coefficient <code>n choose k</code>
   * @return the binomial polynomial <code>n*(n-1)*...*(n-k+1)/(k!)</code>
   */
  public static IAST binomialPolynomial(IExpr n, int k) {
    IASTAppendable result = F.TimesAlloc(k);
    IExpr temp;
    IExpr nTemp = n;
    for (int i = 1; i <= k; i++) {
      temp = F.Divide(nTemp, F.ZZ(i));
      result.append(temp);
      nTemp = nTemp.dec();
    }
    return result;
  }

  public static BigInteger divisorSigma(int exponent, int n) {
    IAST list = F.ZZ(n).divisors();
    if (list.isList()) {
      if (exponent == 1) {
        IInteger sum = F.C0;
        for (int i = 1; i < list.size(); i++) {
          sum = sum.add(((IInteger) list.get(i)));
        }
        return sum.toBigNumerator();
      }

      long kl = exponent;

      IInteger sum = F.C0;
      for (int i = 1; i < list.size(); i++) {
        sum = sum.add(((IInteger) list.get(i)).powerRational(kl));
      }
      return sum.toBigNumerator();
    }
    return null;
  }


  /**
   * Gives the <a href="https://en.wikipedia.org/wiki/Jacobi_symbol">Jacobi symbol</a>
   * <code>(n/m)</code> of two integers.
   * 
   * @param n
   * @param m
   * @return <code>(n/m)</code>
   */
  public static @AllowNIL IExpr jacobiSymbol(final IInteger n, final IInteger m) {
    try {
      return n.jacobiSymbol(m);
    } catch (ArithmeticException e) {
      // integer to large?
    }
    return F.NIL;
  }

  /**
   * Returns the Stirling number of the second kind, "{@code S(n,k)}", the number of ways of
   * partitioning an {@code n}-element set into {@code k} non-empty subsets.
   *
   * @param n the size of the set. Must be a value &gt; 0
   * @param k the number of non-empty subsets
   * @param ki the number of non-empty subsets as int value
   * @return {@code S2(nArg1,kArg2)} or throw <code>ArithmeticException</code> if <code>n</code>
   *         cannot be converted into a positive int number
   */
  public static IInteger stirlingS2(int n, IInteger k, final int ki) throws MathRuntimeException {
    if (ki > n || ki == 0) {
      return C0;
    }
    if (ki == 1) {
      // {n,1}==1
      return C1;
    }
    if (ki == 2) {
      // {n,2}==2^(n-1)-1
      return C2.powerRational(n - 1).subtract(C1);
    }
    if (n != 0 && n <= 25) { // S(26,9) = 11201516780955125625 is larger than Long.MAX_VALUE
      return F.ZZ(CombinatoricsUtils.stirlingS2(n, ki));
    }
    IInteger sum = F.C0;
    for (int i = 0; i < ki; i++) {
      IInteger bin = AbstractIntegerSym.binomial(ki, i);
      IInteger pow = F.ZZ(ki - i).powerRational(n);
      if ((i & 1) == 1) { // isOdd(i) ?
        sum = sum.add(bin.negate().multiply(pow));
      } else {
        sum = sum.add(bin.multiply(pow));
      }
    }
    return sum.div(AbstractIntegerSym.factorial(ki));
  }

  /**
   * The first 8 perfect numbers fitting into a Java long
   *
   * <p>
   * See
   * <a href= "https://en.wikipedia.org/wiki/List_of_perfect_numbers">List_of_perfect_numbers</a>
   */
  private static final long[] PN_8 =
      {6, 28, 496, 8128, 33550336L, 8589869056L, 137438691328L, 2305843008139952128L};

  /**
   * The first 51 mersenne prime exponents.
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Mersenne_prime">Mersenne prime</a>
   */
  private static final int[] MPE_52 = {2, 3, 5, 7, 13, 17, 19, 31, 61, 89, 107, 127, 521, 607, 1279,
      2203, 2281, 3217, 4253, 4423, 9689, 9941, 11213, 19937, 21701, 23209, 44497, 86243, 110503,
      132049, 216091, 756839, 859433, 1257787, 1398269, 2976221, 3021377, 6972593, 13466917,
      20996011, 24036583, 25964951, 30402457, 32582657, 37156667, 42643801, 43112609, 57885161,
      74207281, 77232917, 82589933, 136279841};

  /**
   * The first 7 Dedekind numbers.
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Dedekind_number">Dedekind number</a>
   */
  private static final int[] DEDEKIND_7 = {2, 3, 6, 20, 168, 7581, 7828354};

  /**
   * The 7th, 8th and 9th Dedekind number.
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Dedekind_number">Dedekind number</a>
   */
  private static final IInteger[] DEDEKIND_REST = {//
      F.ZZ("2414682040998", 10), //
      F.ZZ("56130437228687557907788", 10), //
      F.ZZ("286386577668298411128469151667598498812366", 10)};

  private NumberTheory() {}

  /**
   * Return a list <code>{p,q,d,s}</code>, with <code>p,q,d,s</code> integers, if the expression is
   * a sum, product or power of rational numbers and square roots which has the value
   * <code>(p + s * Sqrt(d)) / q</code> for a positive integer <code>d</code>, which isn't the square
   * of an integer.
   *
   * @param expr
   * @return {@link F#NIL} if <code>expr</code> is not quadratic irrational.
   */
  public static @AllowNIL IAST quadraticIrrational(final IExpr expr) {
    QuadraticNumber x = QuadraticNumber.of(expr);
    if (x == null || x.root.isZero()) {
      return F.NIL;
    }
    IInteger q = (IInteger) x.rational.denominator().lcm(x.root.denominator());
    return F.List(x.rational.multiply(q), q, x.radicand, x.root.multiply(q));
  }

  /**
   * A number <code>rational + root * Sqrt(radicand)</code>. The <code>radicand</code> is a positive
   * integer without square factors, or <code>1</code> for a rational number.
   */
  private static final class QuadraticNumber {
    /** The largest exponent of a power which is multiplied out. */
    private static final int MAX_EXPONENT = 64;

    private static final QuadraticNumber GOLDEN_RATIO =
        new QuadraticNumber(F.QQ(1, 2), F.QQ(1, 2), F.C5);

    final IRational rational;
    final IRational root;
    final IInteger radicand;

    private QuadraticNumber(IRational rational, IRational root, IInteger radicand) {
      this.rational = rational;
      this.root = root;
      this.radicand = root.isZero() ? F.C1 : radicand;
    }

    private static QuadraticNumber of(IRational x) {
      return new QuadraticNumber(x, F.C0, F.C1);
    }

    /** @return <code>null</code> if the expression isn't written as a number of a quadratic field */
    static QuadraticNumber of(IExpr expr) {
      if (expr.isRational()) {
        return of((IRational) expr);
      }
      if (expr == S.GoldenRatio) {
        return GOLDEN_RATIO;
      }
      if (expr.isPlus() || expr.isTimes()) {
        QuadraticNumber result = null;
        for (IExpr arg : (IAST) expr) {
          QuadraticNumber x = of(arg);
          if (x != null && result != null) {
            x = expr.isPlus() ? result.add(x) : result.multiply(x);
          }
          if (x == null) {
            return null;
          }
          result = x;
        }
        return result;
      }
      if (expr.isPower() && expr.exponent().isRational()) {
        IRational exponent = (IRational) expr.exponent();
        int numerator = exponent.numerator().toIntDefault();
        if (Math.abs((long) numerator) <= MAX_EXPONENT) {
          if (exponent.isInteger()) {
            QuadraticNumber base = of(expr.base());
            return base == null ? null : base.power(numerator);
          }
          if (exponent.denominator().isNumEqualInteger(F.C2) && expr.base().isRational()) {
            QuadraticNumber sqrt = sqrt((IRational) expr.base());
            return sqrt == null ? null : sqrt.power(numerator);
          }
        }
      }
      return null;
    }

    /** <code>Sqrt(n/d) == Sqrt(n*d)/d</code> for a positive rational number. */
    private static QuadraticNumber sqrt(IRational x) {
      if (!x.isPositive()) {
        return null;
      }
      IExpr sqrt = EvalEngine.get().evaluate(F.Sqrt(x.numerator().multiply(x.denominator())));
      IRational factor = x.denominator().inverse();
      if (sqrt.isTimes2() && sqrt.first().isInteger()) {
        factor = factor.multiply((IInteger) sqrt.first());
        sqrt = sqrt.second();
      }
      if (sqrt.isInteger()) {
        return of(factor.multiply((IInteger) sqrt));
      }
      return sqrt.isSqrt() && sqrt.first().isInteger()
          ? new QuadraticNumber(F.C0, factor, (IInteger) sqrt.first())
          : null;
    }

    /** The field of both numbers, or <code>null</code> if they lie in different ones. */
    private IInteger commonRadicand(QuadraticNumber y) {
      return radicand.equals(y.radicand) || y.radicand.isOne() ? radicand
          : radicand.isOne() ? y.radicand : null;
    }

    private QuadraticNumber add(QuadraticNumber y) {
      IInteger d = commonRadicand(y);
      return d == null ? null
          : new QuadraticNumber(rational.add(y.rational), root.add(y.root), d);
    }

    private QuadraticNumber multiply(QuadraticNumber y) {
      IInteger d = commonRadicand(y);
      if (d == null) {
        if (!rational.isZero() || !y.rational.isZero()) {
          return null;
        }
        // a*Sqrt(m) * b*Sqrt(n)
        QuadraticNumber sqrt = sqrt(radicand.multiply(y.radicand));
        return sqrt == null ? null : sqrt.multiply(of(root.multiply(y.root)));
      }
      return new QuadraticNumber(rational.multiply(y.rational).add(root.multiply(y.root).multiply(d)),
          rational.multiply(y.root).add(root.multiply(y.rational)), d);
    }

    private QuadraticNumber power(int n) {
      QuadraticNumber x = this;
      if (n < 0) {
        IRational norm = rational.multiply(rational)
            .subtract(root.multiply(root).multiply(radicand));
        if (norm.isZero()) {
          return null;
        }
        x = new QuadraticNumber(rational.divideBy(norm), root.divideBy(norm).negate(), radicand);
      }
      QuadraticNumber result = of(F.C1);
      for (int i = Math.abs(n); i > 0; i--) {
        result = result.multiply(x);
      }
      return result;
    }
  }

  public static IAST diophantinePolynomial(final IExpr expr, IAST varList,
      int maximumNumberOfResults) {
    VariablesSet varSet = new VariablesSet(varList);
    IASTMutable result = F.NIL;
    try {
      // try to generate a common expression polynomial
      JASConvert<edu.jas.arith.BigInteger> jas = new JASConvert<edu.jas.arith.BigInteger>(
          varSet.getVarList(), edu.jas.arith.BigInteger.ZERO);
      GenPolynomial<edu.jas.arith.BigInteger> ePoly = jas.expr2JAS(expr, false);
      if (ePoly == null) {
        return F.NIL;
      }
      result = diophantinePolynomial(ePoly, varList, maximumNumberOfResults);
      result = QuarticSolver.sortASTArguments(result);
      return result;
    } catch (JASConversionException e2) {
      if (Config.SHOW_STACKTRACE) {
        e2.printStackTrace();
      } ;
    }
    return result;
  }

  private static IASTAppendable diophantinePolynomial(
      GenPolynomial<edu.jas.arith.BigInteger> polynomial, IAST varList,
      int maximumNumberOfResults) {
    long varDegree = polynomial.degree(0);

    if (polynomial.isConstant()) {
      return F.ListAlloc(1);
    }
    // a*x^2 + b*x*y + c*y^2 + d*x + e*y + f = 0
    BigInteger a = BigInteger.ZERO;
    BigInteger b = BigInteger.ZERO;
    BigInteger c = BigInteger.ZERO;
    BigInteger d = BigInteger.ZERO;
    BigInteger e = BigInteger.ZERO;
    BigInteger f = BigInteger.ZERO;
    try {
      if (varDegree <= 2) {
        if (varList.argSize() == 1) {
          // x is only variable => b=0;c=0;e=0;
          for (Monomial<edu.jas.arith.BigInteger> monomial : polynomial) {
            edu.jas.arith.BigInteger coeff = monomial.coefficient();
            BigInteger zz = coeff.val;
            long xExp = monomial.exponent().getVal(0);
            if (xExp == 2) {
              a = zz;
            } else if (xExp == 1) {
              d = zz;
            } else if (xExp == 0) {
              f = zz;
            } else {
              throw new ArithmeticException(
                  "diophantinePolynomial::Unexpected exponent value: " + xExp);
            }
          }
        } else if (varList.argSize() == 2) {
          // x and y are both variables
          // a*x^2 + b*x*y + c*y^2 + d*x + e*y + f = 0
          for (Monomial<edu.jas.arith.BigInteger> monomial : polynomial) {
            edu.jas.arith.BigInteger coeff = monomial.coefficient();
            BigInteger zz = coeff.val;
            int xi = monomial.exponent().varIndex(0);
            int yi = monomial.exponent().varIndex(1);
            long xExp = monomial.exponent().getVal(xi);
            long yExp = monomial.exponent().getVal(yi);
            if (xExp == 2 && yExp == 0) {
              a = zz;
            } else if (xExp == 1 && yExp == 1) {
              b = zz;
            } else if (xExp == 0 && yExp == 2) {
              c = zz;
            } else if (xExp == 1 && yExp == 0) {
              d = zz;
            } else if (xExp == 0 && yExp == 1) {
              e = zz;
            } else if (xExp == 0 && yExp == 0) {
              f = zz;
            } else {
              throw new ArithmeticException(
                  "diophantinePolynomial::Unexpected exponent value: " + xExp);
            }
          }
        }
        Iterator<XYPair> diophantineSolver = null;
        IASTAppendable result = F.ListAlloc();
        if (varList.argSize() == 2 && QuadraticDiophantine.classify(a, b, c, d, e,
            f) == QuadraticDiophantine.Kind.FACTORABLE) {
          List<BigInteger[]> points =
              QuadraticDiophantine.finiteSolutions(a, b, c, d, e, f, Integer.MAX_VALUE);
          if (points == null) {
            return F.NIL;
          }
          for (int i = 0; i < points.size() && i < maximumNumberOfResults; i++) {
            result.append(F.List(F.Rule(varList.arg1(), F.ZZ(points.get(i)[0])),
                F.Rule(varList.arg2(), F.ZZ(points.get(i)[1]))));
          }
          return result;
        }
        if (maximumNumberOfResults == 1 && c.signum() < 0 && f.equals(BigInteger.valueOf(-4))
            && b.signum() == 0 && d.signum() == 0 && e.signum() == 0) {
          BigInteger cNegate = c.negate();
          if (!Utils.isSquare(cNegate)) {
            // use Pell's equation if -c is not a perfect square
            XYPair xyPair = PellsSolver.leastPositivePellsFourSolution(cNegate);
            result.append(F.List(F.Rule(varList.arg1(), F.ZZ(xyPair.x)),
                F.Rule(varList.arg2(), F.ZZ(xyPair.y))));
            return result;
          }
        }
        if (diophantineSolver == null) {
          diophantineSolver = QuadraticSolver.solve(a, b, c, d, e, f);
        }

        int n = 0;
        // the common point of a pair of lines is on both of them
        Set<XYPair> pairs = new HashSet<XYPair>();
        long duplicates = 0;
        while (diophantineSolver.hasNext() && n < maximumNumberOfResults && duplicates < 1000) {
          XYPair xyPair = diophantineSolver.next();
          if (!pairs.add(xyPair)) {
            duplicates++;
            continue;
          }
          n++;
          result.append(F.List(F.Rule(varList.arg1(), F.ZZ(xyPair.x)),
              F.Rule(varList.arg2(), F.ZZ(xyPair.y))));
        }
        return result;
      }
    } catch (ArithmeticException aex) {
      // the vendored solvers refuse a modulus which is too large to test residue by residue, and
      // convert some intermediate values through a machine integer
    }

    return F.NIL;
  }


  public static @AllowNIL IExpr factorialPower2(IExpr v, IExpr n, EvalEngine engine) {
    IExpr result = F.C1;
    if (n.isNumber() && !n.isInteger() && !(n.isReal() && ((IReal) n).isNumIntValue())) {
      // not a product of n factors: Gamma(1+x)/Gamma(1-n+x)
      return F.Divide(F.Gamma(F.Plus(F.C1, v)), F.Gamma(F.Plus(F.C1, F.Negate(n), v)));
    }
    // x*(x-1)*(x-(n-1))
    if (engine.evalLess(n, F.C0)) {
      return F.NIL;
    } else if (n.isZero()) {
      return F.C1;
    } else if (n.isOne()) {
      return v;
    } else {
      if (engine.isDoubleMode()) {
        if (!v.isMathematicalIntegerNegative()) {
          Complex cx = v.evalfc();
          Complex cn = n.evalfc();
          cx = cx.add(1.0);
          cn = cx.subtract(cn);
          if (!(cn.isMathematicalInteger() && cn.getReal() < 0.0)) {
            // Gamma(1+x)/Gamma(1-n+x)
            if (cx.getImaginary() == 0.0 && cn.getImaginary() == 0.0) {
              // real numbers have a real value
              return F.Divide(F.Gamma(F.num(cx.getReal())), F.Gamma(F.num(cn.getReal())));
            }
            return F.Divide(F.Gamma(F.complexNum(cx)), F.Gamma(F.complexNum(cn)));
          }
        }
        double real = v.evalfNaN();
        if (Double.isNaN(real)) {
          Complex temp = v.evalfc();
          if (temp == null) {
            return F.NIL;
          }
          real = temp.getReal();
        }
        if (Double.isNaN(real)) {
          return F.NIL;
        }
        long iterationLimit = EvalEngine.get().getIterationLimit();
        long k = 0L;
        double dN = n.evalfNaN();
        if (Double.isNaN(dN)) {
          return F.NIL;
        }
        double i = real - dN + 1;
        while (real >= i) {
          result = result.multiply(v);
          v = v.dec();
          real--;
          if (k++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(k, S.FactorialPower);
          }
        }
        return result;
      } else if (v.isInexactNumber()) {
        // an arbitrary precision number: the product of the n factors
        final int factors = n.toIntDefault();
        final long iterationLimit = engine.getIterationLimit();
        if (factors > 0 && (iterationLimit <= 0 || factors <= iterationLimit)) {
          for (int i = 0; i < factors; i++) {
            result = result.multiply(v);
            v = v.dec();
          }
          return result;
        }
      } else if (v.isExactNumber() && n.isRational()) {
        IRational real = (IRational) ((INumber) v).re();
        IRational dN = (IRational) n;
        IRational i = real.subtract(dN).inc();
        while (real.isGE(i)) {
          result = result.multiply(v);
          v = v.dec();
          real = real.dec();
        }
        return result;
      }
    }
    return F.NIL;
  }
}
