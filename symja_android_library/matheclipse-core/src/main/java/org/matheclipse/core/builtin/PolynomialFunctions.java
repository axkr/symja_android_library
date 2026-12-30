package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.parser.client.ParserConfig;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apfloat;
import org.apfloat.Apcomplex;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.Num;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.PolynomialDegreeLimitExceeded;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTSeriesData;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.eval.util.KernelVariables;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.numerics.functions.LegendreFunctions;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.external.apfloat.ApcomplexAsymptoticMath;
import org.matheclipse.external.apfloat.ApcomplexOrthogonalPolynomialMath;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.polynomials.SparsePolynomials;
import org.matheclipse.core.polynomials.GroebnerBasisJAS;
import org.matheclipse.core.polynomials.PolynomialsUtils;
import org.matheclipse.core.polynomials.longexponent.ExprMonomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;
import org.matheclipse.core.polynomials.longexponent.ExprTermOrder;
import org.matheclipse.core.polynomials.symbolicexponent.ExpVectorSymbolic;
import org.matheclipse.core.polynomials.symbolicexponent.SymbolicPolynomial;
import org.matheclipse.core.polynomials.symbolicexponent.SymbolicPolynomialRing;
import edu.jas.application.GBAlgorithmBuilder;
import edu.jas.arith.BigRational;
import edu.jas.arith.MachinePrime;
import edu.jas.arith.Modular;
import edu.jas.gb.GroebnerBaseAbstract;
import edu.jas.poly.Complex;
import edu.jas.poly.ComplexRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.Monomial;
import edu.jas.poly.TermOrder;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisor;
import edu.jas.ufd.GreatestCommonDivisorAbstract;

public class PolynomialFunctions {

  /**
   *
   *
   * <pre>
   * ChebyshevT(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Chebyshev polynomial of the first kind <code>T_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Chebyshev_polynomials">Wikipedia - Chebyshev
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ChebyshevT(8, x)
   * 1-32*x^2+160*x^4-256*x^6+128*x^8
   * </pre>
   */
  /**
   * The value at an inexact number <code>z</code> of the polynomial of degree <code>n &gt;= 1</code>
   * with <code>p(0) = 1</code>, <code>p(1) = first*z</code> and the three-term recurrence
   * <code>p(k+1) = 2*z*p(k) - c(k)*p(k-1)</code>, with <code>c(k) = 1</code> (Chebyshev T and U) or
   * <code>c(k) = 2*k</code> (Hermite H). Faster than building the polynomial and evaluating it, and
   * free of the cancellation of its expanded form.
   */
  /**
   * The largest degree for which a polynomial function at inexact numbers is evaluated by its
   * recurrence: the recurrences are linear in the degree, a million steps in machine precision take
   * about a second.
   */
  static final double MAX_RECURRENCE_DEGREE = 1.0e7;

  /**
   * The degree of a polynomial function at inexact arguments: an inexact real with an integer
   * value, as the numeric evaluation makes of an integer degree, or <code>Integer.MIN_VALUE</code>.
   */
  /**
   * The work of a recurrence with arbitrary precision arguments, its degree times the digits of
   * the arguments, which is done without a time limit: about two seconds.
   */
  static final double MAX_ARBITRARY_RECURRENCE_WORK = 3.0e7;

  /** The degree which a recurrence with arbitrary precision arguments may always have. */
  static final double MAX_ARBITRARY_RECURRENCE_DEGREE = 1.0e5;

  /**
   * The degree <code>ast.arg1()</code> of a polynomial function at inexact arguments as
   * {@link #inexactIntegerDegree(IExpr)}. If an argument has arbitrary precision, the degree times
   * its digits is limited to {@link #MAX_ARBITRARY_RECURRENCE_WORK}, each step of the recurrence
   * costs that much more.
   */
  static int inexactIntegerDegree(IAST ast) {
    final int degree = inexactIntegerDegree(ast.arg1());
    if (degree == Integer.MIN_VALUE || Math.abs(degree) <= MAX_ARBITRARY_RECURRENCE_DEGREE) {
      return degree;
    }
    long digits = 0;
    for (IExpr arg : ast) {
      if (arg.isArbitraryPrecisionNumber()) {
        digits = Math.max(digits, ((INumber) arg).determinePrecision(true));
      }
    }
    if (digits > 0 && (double) Math.abs(degree) * digits > MAX_ARBITRARY_RECURRENCE_WORK) {
      return Integer.MIN_VALUE;
    }
    return degree;
  }

  static int inexactIntegerDegree(IExpr n) {
    if (n.isReal()) {
      double d = n.evalf();
      if (d == Math.rint(d) && Math.abs(d) <= MAX_RECURRENCE_DEGREE) {
        return (int) d;
      }
    }
    return Integer.MIN_VALUE;
  }

  /** The value of a function at a working precision. */
  @FunctionalInterface
  interface ApcomplexFunction {
    Apcomplex apply(long precision);
  }

  /**
   * The value of an orthogonal polynomial of an integer degree at number arguments with an inexact
   * one, from the recurrence relation in the degree of {@link ApcomplexOrthogonalPolynomialMath}:
   * the explicit sums of these polynomials cancel catastrophically for a large degree, and so do
   * their hypergeometric forms.
   *
   * @param ast the function call
   * @param function the value at the precision of the inexact arguments
   * @return a machine number if an argument is one, otherwise an arbitrary precision number of the
   *         lowest precision of the arguments; {@link F#NIL} if an argument isn't a number, all are
   *         exact or the recurrence isn't defined
   */
  static @AllowNIL IExpr recurrenceValue(IAST ast, ApcomplexFunction function) {
    boolean machine = false;
    boolean inexact = false;
    long precision = Long.MAX_VALUE;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (!arg.isNumber()) {
        return F.NIL;
      }
      if (arg.isInexactNumber()) {
        inexact = true;
        if (arg.isMachineNumber()) {
          machine = true;
        } else if (arg instanceof INum) {
          precision = Math.min(precision, ((INum) arg).precision());
        } else if (arg instanceof IComplexNum) {
          precision = Math.min(precision, ((IComplexNum) arg).precision());
        }
      }
    }
    if (!inexact) {
      return F.NIL;
    }
    final long workingPrecision = machine ? ParserConfig.MACHINE_PRECISION : precision;
    final Apcomplex value;
    try {
      value = function.apply(workingPrecision);
    } catch (ArithmeticException | ApfloatRuntimeException e) {
      return F.NIL;
    }
    if (value.imag().signum() == 0) {
      return machine ? ApfloatNum.machineOrPromoted(value.real())
          : ApfloatNum.valueOf(value.real().precision(workingPrecision));
    }
    return machine ? F.complexNum(value.real().doubleValue(), value.imag().doubleValue())
        : ApcomplexNum.valueOf(value.precision(workingPrecision));
  }

  /** The {@link Apcomplex} value of the number <code>z</code>. */
  static Apcomplex apcomplex(IExpr z) {
    return ((INumber) z).apcomplexValue();
  }

  /**
   * The recurrence of {@link #inexactRecurrence(int, IExpr, int, boolean)} with guard digits, for a
   * machine number whose value is beyond the double range.
   */
  private static IExpr guardedRecurrence(int n, INumber z, int first, boolean hermite) {
    org.apfloat.FixedPrecisionApcomplexHelper h = ApfloatAccuracy.guardedArithmetic(LaguerreL.GUARD_DIGITS);
    org.apfloat.Apcomplex twoZ = h.multiply(LaguerreL.guarded(z), new org.apfloat.Apfloat(2));
    org.apfloat.Apcomplex previous = org.apfloat.Apcomplex.ONE;
    org.apfloat.Apcomplex current = first == 1 ? LaguerreL.guarded(z) : twoZ;
    for (int k = 1; k < n; k++) {
      org.apfloat.Apcomplex next = h.subtract(h.multiply(twoZ, current),
          hermite ? h.multiply(previous, new org.apfloat.Apfloat(2L * k)) : previous);
      previous = current;
      current = next;
      if ((k & 255) == 0) {
        EvalEngine.get().checkTimeLimit();
      }
    }
    return LaguerreL.toMachinePrecision(current);
  }

  private static IExpr inexactRecurrence(int n, IExpr z, int first, boolean hermite) {
    final IExpr twoZ = z.times(F.C2);
    IExpr previous = F.C1;
    IExpr current = first == 1 ? z : twoZ;
    for (int k = 1; k < n; k++) {
      IExpr next = twoZ.times(current)
          .subtract(hermite ? previous.times(F.ZZ(2L * k)) : previous);
      if (LaguerreL.leftMachineRange(next) && z.isMachineNumber()) {
        // beyond the double range: the same recurrence with guard digits
        return guardedRecurrence(n, (INumber) z, first, hermite);
      }
      previous = current;
      current = next;
    }
    return current;
  }

  private static final class ChebyshevT extends AbstractFunctionEvaluator
      implements IFunctionExpand {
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
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();

      int degree = n.toIntDefault();
      if (F.isPresent(degree)) {
        if (degree < 0) {
          degree *= -1;
        }
        if (degree == 0) {
          return F.C1;
        }
        if (z.isInexactNumber()) {
          return inexactRecurrence(degree, z, 1, false);
        }
        if (degree > Config.MAX_POLYNOMIAL_DEGREE) {
          PolynomialDegreeLimitExceeded.throwIt(degree);
        }
        return PolynomialsUtils.createChebyshevPolynomial(degree, ast.arg2());
      }
      if (n.isNumEqualRational(F.C1D2) || n.isNumEqualRational(F.CN1D2)) {
        // (1/2, z) => Cos(ArcCos(z)/2)
        // (-1/2, z) => Cos(ArcCos(z)/2)
        return F.Cos(F.Times(F.C1D2, F.ArcCos(z)));
      }
      if (F.isExactZero(z)) {
        // Cos(Pi*n*(1/2))
        return F.Cos(F.Times(F.C1D2, S.Pi, n));
      }
      if (z.isOne()) {
        // Cos(n*ArcCos(1))
        return z;
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        // Cos(n*ArcCos(z))
        return F.Cos(F.Times(n, F.ArcCos(z)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        int degree = inexactIntegerDegree(ast);
        if (degree != Integer.MIN_VALUE && degree != 0) {
          return inexactRecurrence(Math.abs(degree), z, 1, false);
        }
        return n.chebyshevT(z);
        // (n, z) => Cos(n*ArcCos(z))
        // return F.Cos.of(engine, F.Times(n, F.ArcCos(z)));
      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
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
   * ChebyshevU(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Chebyshev polynomial of the second kind <code>U_n(x)</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Chebyshev_polynomials">Wikipedia - Chebyshev
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ChebyshevU(8, x)
   * 1-40*x^2+240*x^4-448*x^6+256*x^8
   * </pre>
   */
  private static final class ChebyshevU extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        if (n.isIntegerResult()) {
          return true;
        }
        IExpr z = ast.arg2();
        return z.greater(F.CN1).isTrue();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();

      int degree = n.toIntDefault();
      if (F.isPresent(degree)) {
        if (degree < 0) {
          if (degree == (-1)) {
            return F.C0;
          }
          if (degree == (-2)) {
            return F.CN1;
          }
          // ChebyshevU(-n, z) = -ChebyshevU(n-2, z)
          return F.Negate(F.ChebyshevU(F.ZZ(-degree - 2), z));
        }
        if (degree == 0) {
          return F.C1;
        }
        if (z.isZero() && z.isExactNumber()) {
          // the constant term; the sum below would contain 0^0
          return (degree & 1) == 1 ? F.C0 : ((degree & 2) == 2 ? F.CN1 : F.C1);
        }
        final IExpr zDoubled = F.C2.times(z);
        if (degree == 1) {
          return zDoubled;
        }
        if (z.isInexactNumber()) {
          return inexactRecurrence(degree, z, 2, false);
        }
        if (degree > Config.MAX_POLYNOMIAL_DEGREE) {
          PolynomialDegreeLimitExceeded.throwIt(degree);
        }

        // (n, z) => Sum(((-1)^k*(n - k)!*(2*z)^(n - 2*k))/(k!*(n - 2*k)!), {k, 0, Floor(n/2)})
        return F.sum(k -> F.Times(F.Power(-1, k), F.Power(zDoubled, F.Plus(F.Times(F.CN2, k), n)),
            F.Power(F.Times(F.Factorial(k), F.Factorial(F.Plus(F.Times(F.CN2, k), n))), -1),
            F.Factorial(F.Plus(F.Negate(k), n))), 0, degree / 2);
      }

      if (n.isNumEqualRational(F.CN1D2)) {
        // (-1/2, z) => 1/(Sqrt(2)* Sqrt(1 + z))
        return F.Times(F.C1DSqrt2, F.Power(F.Plus(F.C1, z), F.CN1D2));
      }
      if (n.isNumEqualRational(F.C1D2)) {
        final IExpr zDoubled = F.C2.times(z);
        // (1/2, z) => (1 + 2*z)/(Sqrt(2)* Sqrt(1 + z))
        return F.Times(F.C1DSqrt2, F.Plus(F.C1, zDoubled), F.Power(F.Plus(F.C1, z), F.CN1D2));
      }
      if (z.isZero()) {
        // Cos((Pi*n)/2)
        return F.Cos(F.Times(F.C1D2, n, S.Pi));
      }
      if (z.isOne()) {
        return F.Plus(F.C1, n);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        if (z.isCos()) {
          IExpr t = z.first();
          // Csc(t) * Sin((1 + n) * t)
          return F.Times(F.Csc(t), F.Sin(F.Times(F.Plus(F.C1, n), t)));
        }
        // Sin((1+n)*ArcCos(z))/(Sqrt(1-z)*Sqrt(1+z))
        return F.Times(
            F.Power(F.Times(F.Sqrt(F.Subtract(F.C1, z)), F.Sqrt(F.Plus(F.C1, z))), F.CN1),
            F.Sin(F.Times(F.Plus(F.C1, n), F.ArcCos(z))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        int degree = inexactIntegerDegree(ast);
        if (degree >= 1) {
          return inexactRecurrence(degree, z, 2, false);
        }
        return n.chebyshevU(z);
      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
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
   * Coefficient(polynomial, variable, exponent)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the coefficient of <code>variable^exponent</code> in <code>polynomial</code>.
   * 
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Coefficient">Wikipedia - Coefficient Coefficient</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; Coefficient(10(x^2)+2(y^2)+2*x, x, 2)
   * 10
   * </pre>
   */
  private static class Coefficient extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr cached = engine.getCache(ast);
      if (cached != null) {
        return cached;
      }
      IExpr modulusResult = evaluateModulus(ast, engine);
      if (modulusResult != null) {
        return modulusResult;
      }

      if (ast.arg1() instanceof ASTSeriesData) {
        // the powers of the variable are in the exponents of the series, not in its arguments
        return ast.setAtCopy(1, ((ASTSeriesData) ast.arg1()).normal(false));
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isNumber()) {
        if (ast.isAST3() && !ast.arg3().isRuleAST() && !ast.arg3().isNumber()) {
          // a power with a symbolic exponent isn't in the expression
          return F.C0;
        }
        // x^0 evaluates to 1, which is no variable, and I is a number too
        return Errors.printMessage(S.Coefficient, "ivar", F.list(arg2), engine);
      }
      // a symbolic kernel - a symbol, a function call like Sin(x), or a power of one like Sin(x)^2 -
      // is looked for as it is; a product or sum may hide in another term, and a number like
      // Sqrt(5) is only seen once the expression is expanded
      boolean kernel = !arg2.isNumericFunction(true) && !arg2.isTimes() && !arg2.isPlus()
          && !arg2.isList();
      if (arg2.isPower() && isVariableKernel(arg2.base()) && arg2.exponent().isRational()
          && !arg2.exponent().isZero()
          && (ast.isAST2() || (ast.isAST3() && ast.arg3().isRational()))) {
        // the coefficient of (x^m)^k is the coefficient of x^(m*k), also for a function call x
        IExpr k = ast.isAST3() ? ast.arg3() : F.C1;
        return F.Coefficient(ast.arg1(), arg2.base(), arg2.exponent().times(k));
      }
      if (kernel && arg2.isPower() && arg2.base().isNumericFunction(true)
          && (ast.isAST2() || (ast.isAST3() && ast.arg3().isRational()))) {
        // b^e with a number b: every b^(r*e) with a rational r is (b^e)^r
        IExpr result = numericBasePowerCoefficient(ast, (IAST) arg2, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      if (arg2.isTimes() && ast.isAST3() && ast.arg3().isInteger() && ast.arg3().isPositive()
          && !ast.arg3().isOne() && ((IAST) arg2).forAll(x -> x.isVariable()
              || x.isPowerInteger() && x.base().isVariable())) {
        // (x*y)^2 is the product x^2*y^2 in the expanded expression
        return F.Coefficient(ast.arg1(), F.Power(arg2, ast.arg3()));
      }
      if (arg2.isTimes2() && arg2.first().isNumber() && isVariableKernel(arg2.second())
          && ast.isAST3() && ast.arg3().isZero()) {
        // the terms without 2*x are the ones without x
        return ast.setAtCopy(2, arg2.second());
      }
      IExpr core = arg2.isPower() && !arg2.base().isNumericFunction(true) ? arg2.base() : arg2;
      if (kernel && ast.arg1().isFree(core, true)) {
        // the expression doesn't contain the variable at all. Don't expand it, because
        // Coefficient() only expands with respect to the given variable.
        if (ast.isAST3() && ast.arg3().isZero()) {
          return ast.arg1();
        }
        return F.C0;
      }
      if (kernel && !arg2.isSymbol() && !(arg2.isPower() && arg2.base().isSymbol())
          && ast.arg1().isPlus() && (ast.isAST2() || ast.arg3().isNumber())) {
        // the terms free of a function call, or of the base of a power of one, belong to its
        // power 0 as they are; the other powers of a variable are found once the sum is expanded
        IAST sum = (IAST) ast.arg1();
        IASTAppendable free = F.PlusAlloc(sum.argSize());
        IASTAppendable bound = F.PlusAlloc(sum.argSize());
        for (IExpr term : sum) {
          (term.isFree(core, true) ? free : bound).append(term);
        }
        if (free.argSize() > 0 && bound.argSize() > 0) {
          IExpr rest = ast.setAtCopy(1, bound.oneIdentity0());
          return ast.isAST3() && ast.arg3().isZero() ? F.Plus(free.oneIdentity0(), rest) : rest;
        }
      }
      if (ast.isAST3() && arg2.isVariable() && ast.arg3().isInteger()
          && !ast.arg3().isNegative() && hasPowerOfSum(ast.arg1(), arg2)) {
        // the coefficient of x^n in (1+x+x^2)^30 needs the power only up to the degree n in x
        long n = ast.arg3().toLongDefault();
        if (n != Long.MIN_VALUE) {
          IExpr truncated = SeriesFunctions.SeriesCoefficient
              .truncatedPolynomialCoefficient(ast.arg1(), arg2, n, engine);
          if (truncated.isPresent()) {
            if (isHiddenZero(truncated, engine)) {
              truncated = F.C0;
            }
            engine.putCache(ast, truncated);
            return truncated;
          }
        }
      }
      // list of variable expressions extracted from the second argument
      IASTAppendable listOfVariables = null;
      // array of corresponding exponents for the list of variables
      IExpr[] exponents = null;

      // if (arg2.isTimes()) {
      // // Times(x, y^a,...)
      // IAST arg2AST = (IAST) arg2;
      // VariablesSet eVar = new VariablesSet(arg2AST);
      // listOfVariables = eVar.getVarList();
      // exponents = new long[listOfVariables.argSize()];
      // for (int i = 0; i < exponents.length; i++) {
      // exponents[i] = 0L;
      // }
      // for (int i = 1; i < arg2AST.size(); i++) {
      // long value = 1L;
      // IExpr a1 = arg2AST.get(i);
      // if (a1.isPowerInteger()) {
      // a1 = arg2AST.get(i).base();
      // IInteger ii = (IInteger) arg2AST.get(i).exponent();
      // try {
      // value = ii.toLong();
      // } catch (ArithmeticException ae) {
      // return F.NIL;
      // }
      // }
      //
      // if (!setExponent(listOfVariables, a1, exponents, value)) {
      // return F.NIL;
      // }
      // }
      // } else {
      listOfVariables = F.ListAlloc();
      listOfVariables.append(arg2);
      exponents = new IExpr[1];
      exponents[0] = F.C1;
      // }

      try {
        IExpr n = F.C1;
        if (ast.isAST3()) {
          if (ast.arg3().isNegativeInfinity()) {
            return F.C0;
          }
          // n = Validate.checkLongType(ast.arg3());
          // the exponents of the expanded expression are expanded
          n = F.evalExpandAll(ast.arg3(), engine);
          for (int i = 0; i < exponents.length; i++) {
            exponents[i] = exponents[i].multiply(n);
          }
        }
        ExpVectorSymbolic expArr = new ExpVectorSymbolic(exponents);
        IExpr polynomial = withCancelledPowers(ast.arg1(), listOfVariables, engine);
        IExpr expr = (kernel ? expandInVariables(polynomial, F.list(core), engine)
            : F.evalExpandAll(polynomial, engine)).normal(false);
        IAST subst =
            Algebra.substituteVariablesInPolynomial(expr, listOfVariables, "§Coefficient", false);
        if (subst.isPresent()) {
          IAST variables = listOfVariables;
          expr = subst.arg1();
          listOfVariables = (IASTAppendable) subst.arg2();
          SymbolicPolynomialRing ring =
              new SymbolicPolynomialRing(ExprRingFactory.CONST, listOfVariables);
          SymbolicPolynomial poly = ring.create(expr, true, false, false);
          IExpr temp = poly.coefficient(expArr);
          // a kernel inside a coefficient, like f(x) in g(f(x)), was replaced by its dummy too
          IASTAppendable back = F.ListAlloc(variables.argSize());
          for (int i = 1; i < variables.size(); i++) {
            if (listOfVariables.get(i) != variables.get(i)) {
              back.append(F.Rule(listOfVariables.get(i), variables.get(i)));
            }
          }
          if (back.argSize() > 0) {
            temp = engine.evaluate(F.subst(temp, back));
          }
          if (isHiddenZero(temp, engine)) {
            temp = F.C0;
          }
          engine.putCache(ast, temp);
          return temp;
        }
        return F.NIL;
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException ae) {
        Errors.rethrowsInterruptException(ae);
        // LOGGER.debug("Coefficient.evaluate() failed", ae);
        return F.C0;
      }
    }

    /**
     * Test if <code>expr</code> has a power of a sum in <code>x</code> with an integer exponent
     * greater than <code>1</code>, whose expansion has many terms beyond a low degree in
     * <code>x</code>.
     */
    private static boolean hasPowerOfSum(IExpr expr, IExpr x) {
      return expr.has(y -> y.isPower() && y.base().isPlus() && y.exponent().isInteger()
          && ((IInteger) y.exponent()).isGT(F.C1) && !y.base().isFree(x), true);
    }

    /** A symbol or a function call like <code>f(x)</code>, which a power of can stand for. */
    private static boolean isVariableKernel(IExpr base) {
      if (base.isSymbol()) {
        return !base.isNumericFunction(true);
      }
      return base.isAST() && !base.isPlus() && !base.isTimes() && !base.isPower() && !base.isList()
          && !base.isNumericFunction(true);
    }

    /**
     * The coefficient of <code>b^e</code>, with a number <code>b</code>, in the expanded
     * expression with every <code>b^(r*e)</code> (<code>r</code> rational) written as a power of a
     * dummy variable; {@link F#NIL} if no such power occurs.
     */
    private static @AllowNIL IExpr numericBasePowerCoefficient(IAST ast, IAST kernelPower,
        EvalEngine engine) {
      final IExpr base = kernelPower.base();
      final IExpr exponent = kernelPower.exponent();
      final ISymbol dummy = F.Dummy("§CoefficientPower");
      final Predicate<IExpr> powerOfBase = x -> x.isPower() && x.base().equals(base);
      IExpr arg1 = ast.arg1();
      IExpr free = F.NIL;
      if (arg1.isPlus()) {
        // the terms without a power of b belong to the power 0 as they are, unexpanded
        IAST sum = (IAST) arg1;
        IASTAppendable freeTerms = F.PlusAlloc(sum.argSize());
        IASTAppendable bound = F.PlusAlloc(sum.argSize());
        for (IExpr term : sum) {
          (term.isFree(powerOfBase, true) ? freeTerms : bound).append(term);
        }
        if (freeTerms.argSize() > 0 && bound.argSize() > 0) {
          free = freeTerms.oneIdentity0();
          arg1 = bound.oneIdentity0();
        }
      }
      IExpr expanded = F.evalExpandAll(arg1, engine);
      IExpr replaced = expanded.replaceAll(x -> {
        if (x.isPower() && x.base().equals(base)) {
          IExpr ratio = engine.evaluate(F.Divide(x.exponent(), exponent));
          if (ratio.isRational()) {
            return F.Power(dummy, ratio);
          }
        }
        return F.NIL;
      });
      if (replaced.isNIL()) {
        return F.NIL;
      }
      IExpr result = engine.evaluate(ast.isAST3() ? F.Coefficient(replaced, dummy, ast.arg3())
          : F.Coefficient(replaced, dummy));
      result = engine.evaluate(F.subst(result, dummy, kernelPower));
      if (free.isPresent() && ast.isAST3() && ast.arg3().isZero()) {
        return engine.evaluate(F.Plus(free, result));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    // private boolean setExponent(IAST list, IExpr expr, long[] exponents, long value) {
    // for (int j = 1; j < list.size(); j++) {
    // if (list.get(j).equals(expr)) {
    // int ix = ExpVectorLong.indexVar(expr, list);
    // exponents[ix] = value;
    // return true;
    // }
    // }
    // return false;
    // }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static final class CoefficientArrays extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();

      // Handle lhs==rhs equations: treat as lhs-rhs
      // We process a list of polynomials (or a single one)
      boolean singlePoly = !arg1.isList();
      IAST polyList;
      if (singlePoly) {
        // Wrap single polynomial in a list for uniform processing
        if (arg1.isEqual()) {
          // lhs == rhs => lhs - rhs
          arg1 = engine.evaluate(F.Subtract(arg1.first(), arg1.second()));
        }
        polyList = F.list(arg1);
      } else {
        // Map over list elements, converting equations to lhs-rhs
        IASTAppendable converted = F.ListAlloc(((IAST) arg1).argSize());
        for (int i = 1; i < ((IAST) arg1).size(); i++) {
          IExpr p = ((IAST) arg1).get(i);
          if (p.isEqual()) {
            p = engine.evaluate(F.Subtract(p.first(), p.second()));
          }
          converted.append(p);
        }
        polyList = converted;
      }

      // Determine variable list
      IAST varList;
      if (argSize >= 2 && ast.arg2().isList()) {
        varList = (IAST) ast.arg2();
      } else if (argSize >= 2) {
        varList = F.list(ast.arg2());
      } else {
        // the variables of the polynomials lhs-rhs: an equation has none
        final IExpr variables = engine.evaluate(F.Variables(polyList));
        varList = variables.isList() ? (IAST) variables : F.List();
      }

      if (argSize >= 2) {
        // Only a list the caller passed is checked. The one derived from Variables() below holds
        // whatever the expression actually contains, which is by construction a variable.
        for (int i = 1; i < varList.size(); i++) {
          IExpr variable = varList.get(i);
          if (!variable.isVariable()) {
            // `1` is not a valid variable.
            return Errors.printMessage(S.CoefficientArrays, "ivar", F.List(variable), engine);
          }
        }
      }

      int numVars = varList.argSize();
      int numPolys = polyList.argSize();

      // Expand all polynomials
      IASTAppendable expandedPolys = F.ListAlloc(numPolys);
      int maxDegree = 0;
      for (int i = 1; i <= numPolys; i++) {
        // Expand, not ExpandAll: a variable like h(x/(1 + y)) has to stay as it is written
        IExpr expanded = F.evalExpand(polyList.get(i));
        expandedPolys.append(expanded);
        // Determine max total degree across all polys
        if (numVars > 0) {
          try {
            ExprPolynomialRing ring =
                new ExprPolynomialRing(varList, new ExprTermOrder(ExprTermOrder.IGRLEX));
            ExprPolynomial poly = ring.create(expanded, false, true, true);
            int deg = (int) poly.totalDegree();
            if (deg > maxDegree) {
              maxDegree = deg;
            }
          } catch (JASConversionException | ArithmeticException rex) {
            // ExprPolynomialRing#create answers an ArithmeticException rather than a
            // JASConversionException for an exponent it cannot use - a negative one as in
            // 1/$Aborted, or a rational one - and it means the same thing here: the argument is
            // not a polynomial.
            return Errors.printMessage(S.CoefficientArrays, "poly", F.List(ast.arg1()), engine);
          }
        }
      }

      // Build result list: {m0, m1, ..., m_maxDegree}
      // m0: constant terms (1D sparse array of length numPolys, or scalar if single poly)
      // mk (k>=1): k-rank sparse array of shape [numPolys, numVars, numVars, ..., numVars]
      // (numVars repeated k times), or [numVars,...] if single poly
      //
      // For a non-symmetric (default) layout:
      // mk[polyIndex, v1, v2, ..., vk] = coefficient of x_{v1}*x_{v2}*...*x_{vk}
      // where variables are assigned in the order given (only strictly ordered indices,
      // i.e. v1 <= v2 <= ... <= vk in the variable ordering).

      IASTAppendable result = F.ListAlloc(maxDegree + 1);

      // m0: constant terms
      {
        if (singlePoly) {
          // scalar constant term
          IExpr constTerm = getConstantTerm(expandedPolys.get(1), varList, engine);
          result.append(constTerm);
        } else {
          // 1-D sparse array of length numPolys
          IASTAppendable rules = F.ListAlloc(numPolys + 1);
          for (int i = 1; i <= numPolys; i++) {
            IExpr constTerm = getConstantTerm(expandedPolys.get(i), varList, engine);
            if (!constTerm.isZero()) {
              rules.append(F.Rule(F.list(F.ZZ(i)), constTerm));
            }
          }
          rules.append(F.Rule(F.list(F.$b()), F.C0));
          SparseArrayExpr m0 = SparseArrayExpr.newArrayRules(rules, new int[] {numPolys}, 0, F.C0);
          result.append(m0 != null ? m0 : F.sparseArray(rules));
        }
      }

      // mk for k = 1 .. maxDegree
      for (int k = 1; k <= maxDegree; k++) {
        // Dimension of mk:
        // if singlePoly: [numVars^k] (rank k)
        // else: [numPolys, numVars, numVars, ..., numVars] (rank k+1 but listed here as
        // outer poly dim plus k var dims)
        // We store it as a sparse array using 1-based integer keys.

        // Rules: {polyRow?, var1, var2, ..., vark} -> coeff
        IASTAppendable rules = F.ListAlloc(16);

        for (int pi = 1; pi <= numPolys; pi++) {
          IExpr poly = expandedPolys.get(pi);
          // Extract all monomials of total degree k
          try {
            ExprPolynomialRing ring =
                new ExprPolynomialRing(varList, new ExprTermOrder(ExprTermOrder.IGRLEX));
            ExprPolynomial exprPoly = ring.create(poly, false, true, true);

            for (ExprMonomial entry : exprPoly) {
              org.matheclipse.core.polynomials.longexponent.ExpVectorLong exp = entry.exponent();
              IExpr coeff = entry.coefficient();
              if (coeff.isZero()) {
                continue;
              }
              long totalDeg = exp.totalDeg();
              if (totalDeg != k) {
                continue;
              }
              // Build the variable index sequence for this monomial (1-based)
              // For non-symmetric: place the exponents in ascending order of variable index
              int[] varIndices = buildOrderedVarIndices(exp, numVars, k);
              if (varIndices == null) {
                continue;
              }
              // Build the rule key
              int[] key;
              if (singlePoly) {
                key = varIndices; // just the var positions, length k
              } else {
                key = new int[k + 1];
                key[0] = pi; // polynomial row (1-based)
                System.arraycopy(varIndices, 0, key, 1, k);
              }
              IASTAppendable keyList = F.ListAlloc(key.length);
              for (int idx : key) {
                keyList.append(F.ZZ(idx));
              }
              rules.append(F.Rule(keyList, coeff));
            }
          } catch (JASConversionException | ArithmeticException rex) {
            // ExprPolynomialRing#create answers an ArithmeticException rather than a
            // JASConversionException for an exponent it cannot use - a negative one as in
            // 1/$Aborted, or a rational one - and it means the same thing here: the argument is
            // not a polynomial.
            return Errors.printMessage(S.CoefficientArrays, "poly", F.List(ast.arg1()), engine);
          }
        }

        // Build the dimension array for this rank
        int[] dim;
        if (singlePoly) {
          dim = new int[k];
          java.util.Arrays.fill(dim, numVars);
        } else {
          dim = new int[k + 1];
          dim[0] = numPolys;
          java.util.Arrays.fill(dim, 1, k + 1, numVars);
        }

        // Add default rule
        IASTAppendable blankKey = F.ListAlloc(dim.length);
        for (int i = 0; i < dim.length; i++) {
          blankKey.append(F.$b());
        }
        rules.append(F.Rule(blankKey, F.C0));

        SparseArrayExpr mk = SparseArrayExpr.newArrayRules(rules, dim, 0, F.C0);
        result.append(mk != null ? mk : F.sparseArray(rules));
      }

      return result;
    }

    /**
     * Returns the constant term of {@code poly} with respect to {@code vars} (i.e. the value at all
     * variables = 0).
     */
    private static IExpr getConstantTerm(IExpr poly, IAST vars, EvalEngine engine) {
      try {
        ExprPolynomialRing ring =
            new ExprPolynomialRing(vars, new ExprTermOrder(ExprTermOrder.IGRLEX));
        ExprPolynomial exprPoly = ring.create(poly, false, true, true);
        IExpr coeff = exprPoly.constantCoefficient();
        return coeff != null ? coeff : F.C0;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      // Fallback: substitute all variables with 0
      IExpr result = poly;
      for (int i = 1; i < vars.size(); i++) {
        result = F.subst(result, vars.get(i), F.C0);
      }
      return engine.evaluate(result);
    }

    /**
     * Builds the 1-based variable index sequence for a monomial of total degree {@code k} in the
     * non-symmetric (default) layout.
     *
     * <p>
     * For a monomial {@code x_{i1}^{e1} * x_{i2}^{e2} * ...} with total degree k, the sequence is
     * the ordered list of variable positions (ascending), where each variable index is repeated
     * according to its exponent.
     *
     * <p>
     * Example: {@code x1^2 * x3} with vars = {x1, x2, x3} → [1, 1, 3]
     *
     * @param exp the exponent vector (length = numVars, stored in reverse JAS order)
     * @param numVars number of variables
     * @param k total degree
     * @return int[] of length k with 1-based variable indices in ascending order, or {@code null}
     *         if the total degree doesn't match
     */
    private static int[] buildOrderedVarIndices(
        org.matheclipse.core.polynomials.longexponent.ExpVectorLong exp, int numVars, int k) {
      int[] indices = new int[k];
      int pos = 0;
      // ExpVectorLong stores variables in reverse order: index (numVars-1-i) corresponds to
      // variable i+1 in 1-based numbering (standard JAS/ExprPolynomialRing convention)
      for (int i = 0; i < numVars; i++) {
        // The i-th variable (1-based: i+1) has exponent at position (numVars - 1 - i)
        long e = exp.getVal(numVars - 1 - i);
        for (long j = 0; j < e; j++) {
          if (pos >= k) {
            return null; // shouldn't happen if totalDeg == k
          }
          indices[pos++] = i + 1; // 1-based variable index
        }
      }
      return pos == k ? indices : null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Symmetric};
      IExpr[] optionValues = new IExpr[] {S.False};
      setOptions(newSymbol, optionKeys, optionValues);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   * <pre>
   * <code>CoefficientList(polynomial, variable)
   * </code>
   * </pre>
   * 
   * <p>
   * get the coefficient list of a <code>polynomial</code>.
   * </p>
   * 
   * <p>
   * See:
   * </p>
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Coefficient">Wikipedia - Coefficient</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; CoefficientList(a+b*x, x)
   * {a,b}
   * 
   * &gt;&gt; CoefficientList(a+b*x+c*x^2, x)
   * {a,b,c}
   * 
   * &gt;&gt; CoefficientList(a+c*x^2, x)
   * {a,0,c}
   * 
   * &gt;&gt; CoefficientList((x + y)^3, z)
   * {(x+y)^3}
   *         
   * &gt;&gt; CoefficientList(Series(2*x, {x, 0, 9}), x)
   * {0,2}
   * </code>
   * </pre>
   * <p>
   * In the next line <code>Coefficient</code> returns the coefficient of a particular term of a
   * polynomial. In this case <code>(-210*c^2 * x^2*y*z^2)</code> is a term of
   * <code>(c*x-2*y+z)^7</code> after it's expanded.
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; poly=(c*x-2*y+z)^7
   * (c*x-2*y+z)^7
   * 
   * &gt;&gt; Coefficient(poly, x^2*y*z^4)
   * -210*c^2
   * </code>
   * </pre>
   * <p>
   * <code>CoefficientList</code> gets the same information as a list of coefficients. In the line
   * below <code>Part(coeff, 3,2,5)</code> returns the coefficient of
   * <code>x^(3-1)*y^(2-1)*z^(5-1)</code>. In general if we say
   * <code>lst=CoefficientList(poly,{x1,x2,x3,...})</code> then
   * <code>Part(lst,  n1, n2, ,n3, ...)</code> will be the coefficient of
   * <code>x1^(n1-1)*x2^(n2-1)*x3^(n3-1)...</code>.
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; coeff=CoefficientList(poly,{x,y,z}); Part(coeff, 3,2,5)
   * -210*c^2
   * </code>
   * </pre>
   * <p>
   * The next line gives the coefficient of <code>x^5</code>. As expected there is more than one
   * term of poly with <code>x^5</code> as a factor.
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; Coefficient(poly, x^5)
   * 84*c^5*y^2-84*c^5*y*z+21*c^5*z^2
   * </code>
   * </pre>
   * <p>
   * We can get the same result as the previous example if we use the next line.
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; Coefficient(poly, x, 5)
   * 84*c^5*y^2-84*c^5*y*z+21*c^5*z^2
   * </code>
   * </pre>
   * <p>
   * One can't get the result above directly from CoefficientList. Instead pieces of the above
   * result are included in the result of <code>CoefficientList(poly,{x,y,z})</code>. The line below
   * can be used to get pieces of the result above. Specifically <code>coeff[[6]]</code> contains
   * all coefficients of x^5 (including those that are zero).
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; coeff[[6]]
   * {{0,0,21*c^5,0,0,0,0,0},{0,-84*c^5,0,0,0,0,0,0},{84*c^5,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0}}
   * </code>
   * </pre>
   * <ul>
   * <li><code>Part(coeff,6,1,3)</code> is <code>21*c^5</code> the coefficient of
   * <code>(x^(6 - 1) * y^(1 - 1) * z^(3 - 1)) = (x^5 * z^2)</code> in poly.</li>
   * <li><code>Part(coeff,6,2,2)</code> is <code>(-84*c^5)</code> the coefficient of
   * <code>(x^(6 - 1) * y^(2 - 1) * z^(2 - 1)) = (x^5 * y * z)</code> in poly.</li>
   * <li><code>Part(coeff,6,3,1)</code> is <code>(84*c^5)</code> the coeficient of
   * <code>(x^(6 - 1) * y^(3 - 1) * z^(1 - 1)) = (x^5 * y^2)</code> in poly.</li>
   * </ul>
   * <p>
   * All other coefficients under <code>coeff[[6]]</code> are zero which agrees with the result of
   * <code>Coefficient(poly, x^5)</code>.
   * </p>
   * 
   */
  private static class CoefficientList extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.arg1().isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (ast.argSize() == 3 && !ast.arg3().isRuleAST()) {
        // CoefficientList(poly, vars, dims) padded with zeros or truncated to the dimensions
        int[] dims = dimensions(ast, engine);
        if (dims == null) {
          return F.NIL;
        }
        IExpr coefficients = engine.evaluate(F.CoefficientList(arg1, ast.arg2()));
        if (!coefficients.isList()) {
          return F.NIL;
        }
        return fitDimensions(coefficients, dims, 0);
      }
      IExpr modulusResult = evaluateModulus(ast, engine);
      if (modulusResult != null) {
        return modulusResult;
      }
      IAST list = ast.arg2().makeList();
      final int number = list.indexOf(x -> x.isNumber() || x.isString());
      if (number > 0) {
        // `1` is not a valid variable.
        return Errors.printMessage(S.CoefficientList, "ivar", F.list(list.get(number)), engine);
      }
      if (arg1 instanceof ASTSeriesData && list.argSize() == 1) {
        ASTSeriesData series = (ASTSeriesData) arg1;
        if (series.expansionVariable().equals(list.arg1())) {
          return series.coefficientList();
        }
      }

      IExpr expr = arg1.normal(false);
      if (expr.isAST()) {
        expr = withCancelledPowers(expr, list, engine);
        if (hasPowerInDenominator(expr, list)
            && hasVariableDenominator(expandInVariables(expr, list, engine), list)) {
          // (1-x^2)/(1-x) is the polynomial 1+x
          final IExpr cancelled = engine.evaluate(F.Cancel(F.Together(expr)));
          if (!hasVariableDenominator(cancelled, list)) {
            expr = cancelled;
          }
        }
        IExpr coefficients =
            coefficientList(arg1, expandInVariables(expr, list, engine), list, engine);
        if (coefficients.isNIL() || !isHiddenZero(coefficients, engine)) {
          return coefficients;
        }
        // a coefficient cancels only after its expansion; the length of the list depends on it
        expr = F.evalExpandAll(expr, engine);
      }
      return coefficientList(arg1, expr, list, engine);
    }

    /**
     * The coefficient list of the expression <code>expr</code>, which is expanded in the variables
     * <code>list</code>.
     *
     * @param arg1 the original expression for the messages
     */
    private static @AllowNIL IExpr coefficientList(IExpr arg1, IExpr expr, IAST list,
        EvalEngine engine) {
      if (hasDegreeBeyondListSize(expr, list)) {
        // a coefficient list of degree 10^30 has no room in memory
        // Exponent is out of bounds for function `1`.
        return Errors.printMessage(S.CoefficientList, "lrgexp", F.List(S.CoefficientList),
            engine);
      }
      if (list.argSize() == 1) {
        // a+b*x^2+c*x^4 is a+b*y+c*y^2 in y == x^2, as for Coefficient()
        IExpr powers =
            Algebra.substitutePowersOfVariable(expr, list.arg1(), list, "§CoefficientList");
        if (powers.isPresent()) {
          return ASTSeriesData.coefficientList(powers.first(), F.list(powers.second()));
        }
      }
      if (hasVariableDenominator(expr, list)) {
        // a variable in a denominator: the expression is taken as a coefficient, as a radical or
        // another function of the variables is
        // `1` is not a polynomial.
        Errors.printMessage(S.CoefficientList, "poly", F.list(arg1), engine);
      }
      return ASTSeriesData.coefficientList(expr, list);
    }

    /**
     * The dimensions of <code>CoefficientList(poly, vars, dims)</code>: a non-negative integer
     * <code>n</code> for each variable, or one <code>{n1, n2, ...}</code> for each.
     *
     * @return <code>null</code> if <code>dims</code> doesn't give them; a message is printed
     */
    private static int[] dimensions(IAST ast, EvalEngine engine) {
      final IAST variables = ast.arg2().makeList();
      final IExpr spec = ast.arg3();
      final int count = variables.argSize();
      if (spec.isList() && spec.argSize() != count) {
        // `1` and `2` must have the same length.
        Errors.printMessage(S.CoefficientList, "idim", F.list(spec, ast.arg2()), engine);
        return null;
      }
      int[] dims = new int[count];
      long entries = 1L;
      for (int i = 0; i < count; i++) {
        IExpr dim = spec.isList() ? spec.getAt(i + 1) : spec;
        int n = dim.isInteger() ? dim.toIntDefault() : -1;
        if (n < 0) {
          // Padding `1` for `2` is not a non-negative machine integer.
          Errors.printMessage(S.CoefficientList, "pad1", F.list(dim, S.CoefficientList), engine);
          return null;
        }
        dims[i] = n;
        entries = n == 0 ? 0L : Math.min(entries * n, Integer.MAX_VALUE + 1L);
      }
      if (entries > Config.MAX_AST_SIZE) {
        // the padded array would have more entries than an expression may have
        ASTElementLimitExceeded.throwIt(entries);
      }
      return dims;
    }

    /**
     * The nested coefficient list <code>coefficients</code> from <code>level</code> on, padded with
     * zeros or truncated to the dimensions <code>dims</code>.
     */
    private static IExpr fitDimensions(IExpr coefficients, int[] dims, int level) {
      if (level == dims.length) {
        return coefficients;
      }
      final IAST list = coefficients.isList() ? (IAST) coefficients : F.CEmptyList;
      final boolean last = level + 1 == dims.length;
      IASTAppendable result = F.ListAlloc(dims[level]);
      for (int i = 1; i <= dims[level]; i++) {
        IExpr element = i < list.size() ? list.get(i) : (last ? F.C0 : F.CEmptyList);
        result.append(fitDimensions(element, dims, level + 1));
      }
      return result;
    }

    /**
     * Whether a term of the expanded <code>expr</code> has a factor <code>v^n</code> of one of the
     * <code>variables</code> with a positive integer exponent <code>n</code> whose coefficient list
     * would be longer than {@link Config#MAX_AST_SIZE} or than the memory can hold. A negative
     * power and a power inside the argument of another function, like <code>Sin(x^n)</code>, are
     * coefficients and don't lengthen the list.
     */
    private static boolean hasDegreeBeyondListSize(IExpr expr, IAST variables) {
      // each element of the list takes a reference and the coefficient arrays built on the way
      final long memoryLimit = Runtime.getRuntime().maxMemory() / 64L;
      final long limit = Math.min(Config.MAX_AST_SIZE, Math.min(Integer.MAX_VALUE - 8L, memoryLimit));
      return hasTermFactor(expr, factor -> {
        if (factor.isPower() && factor.exponent().isInteger()
            && variables.indexOf(factor.base()) > 0) {
          final IInteger exponent = (IInteger) factor.exponent();
          if (exponent.isPositive()) {
            final int n = exponent.toIntDefault();
            return F.isNotPresent(n) || n >= limit;
          }
        }
        return false;
      });
    }

    /**
     * Whether a factor of a term of <code>expr</code>, a sum of products, satisfies
     * <code>predicate</code>. The arguments of other functions are not searched.
     */
    private static boolean hasTermFactor(IExpr expr, java.util.function.Predicate<IExpr> predicate) {
      final IAST terms = expr.isPlus() ? (IAST) expr : F.list(expr);
      for (IExpr term : terms) {
        final IAST factors = term.isTimes() ? (IAST) term : F.list(term);
        if (factors.exists(predicate)) {
          return true;
        }
      }
      return false;
    }

    /** Whether <code>expr</code> has a negative power of a base of the variables anywhere. */
    private static boolean hasPowerInDenominator(IExpr expr, IAST variables) {
      return expr.has(x -> x.isPower() && x.exponent().isNegativeResult()
          && !x.base().isFree(v -> variables.indexOf(v) > 0, true), false);
    }

    /**
     * Whether a term of <code>expr</code> has a factor <code>b^(-n)</code> with a negative integer
     * exponent and a base <code>b</code> of the variables, like <code>1/(1+x)</code>. A
     * denominator inside the argument of another function, like <code>Sin(1/x)</code>, belongs to
     * that function, which is a coefficient as a whole.
     */
    private static boolean hasVariableDenominator(IExpr expr, IAST variables) {
      return hasTermFactor(expr, factor -> factor.isPower() && factor.exponent().isInteger()
          && factor.exponent().isNegativeResult()
          && !factor.base().isFree(v -> variables.indexOf(v) > 0, true));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /** The number of the expansions {@link #expandInVariables(IExpr, IAST, EvalEngine)} tries. */
  private static final int MAX_EXPANSIONS = 10;

  /**
   * Expand <code>expr</code> with respect to the <code>variables</code>. The parts which are free
   * of them keep their form: they are coefficients, like <code>(a+b)^2</code> in
   * <code>(a+b)^2*x</code>.
   *
   * <p>
   * For the variable <code>x^2</code> everything with an <code>x</code> is expanded, because
   * <code>(1+x)^2</code> has a term <code>x^2</code>, and for <code>E^(2*x)</code> every power of
   * <code>E</code> with an <code>x</code> in its exponent. The exponents of the powers of a variable
   * are expanded too: <code>x^(2*(n+1))</code> is <code>x^(2+2*n)</code>.
   */
  private static IExpr expandInVariables(IExpr expr, IAST variables, EvalEngine engine) {
    if (!expr.isAST()) {
      return expr;
    }
    if (variables.exists(v -> v.isTimes() || v.isPlus() || v.isNumericFunction(true))) {
      // a product or a number may appear in any part of the expanded expression
      return F.evalExpandAll(expr, engine);
    }
    final IASTAppendable kernels = F.ListAlloc(variables.argSize());
    final IASTAppendable exponentials = F.ListAlloc(variables.argSize());
    for (IExpr variable : variables) {
      if (!variable.isPower()) {
        kernels.append(variable);
      } else if (variable.base().isNumericFunction(true)) {
        exponentials.append(variable);
      } else {
        kernels.append(variable.base());
      }
    }
    final Predicate<IExpr> isExponential = x -> x.isPower() && exponentials.exists(
        v -> v.base().equals(x.base()) && haveCommonVariable(v.exponent(), x.exponent()));
    final Predicate<IExpr> isVariable = x -> kernels.indexOf(x) > 0 || isExponential.test(x);
    IExpr result = expr;
    for (int i = 0; i < MAX_EXPANSIONS && result.isAST(); i++) {
      engine.checkTimeLimit();
      IExpr expanded = engine.evaluate(
          AlgebraUtil.expandAll((IAST) result, isVariable, true, true, false, engine)
              .orElse(result));
      IExpr exponents = expandExponents(expanded,
          x -> x.isPower() && (kernels.indexOf(x.base()) > 0 || isExponential.test(x)), engine);
      if (exponents.isPresent()) {
        expanded = engine.evaluate(exponents);
      }
      if (expanded.equals(result)) {
        break;
      }
      result = expanded;
      if (result.isFree(x -> isProductWithSum(x, isVariable), false)) {
        break;
      }
    }
    return result;
  }

  /**
   * Expand the exponents of the powers in <code>expr</code> for which <code>isPower</code> is true.
   *
   * @return {@link F#NIL} if no exponent changes
   */
  private static @AllowNIL IExpr expandExponents(IExpr expr, Predicate<IExpr> isPower,
      EvalEngine engine) {
    return expr.replaceAll(x -> {
      if (isPower.test(x) && x.exponent().isAST()) {
        IExpr exponent = F.evalExpandAll(x.exponent(), engine);
        return exponent.equals(x.exponent()) ? F.NIL : F.Power(x.base(), exponent);
      }
      return F.NIL;
    });
  }

  /**
   * Test if <code>expr</code> is a product with a sum which contains a variable, like
   * <code>x*(a/x+b/x)</code>: one expansion of <code>(a+b)*x*(1+1/x)</code> leaves it.
   */
  private static boolean isProductWithSum(IExpr expr, Predicate<IExpr> isVariable) {
    return expr.isTimes()
        && ((IAST) expr).exists(factor -> factor.isPlus() && !factor.isFree(isVariable, true));
  }

  private static boolean haveCommonVariable(IExpr expr1, IExpr expr2) {
    IAST variables = new VariablesSet(expr1).getVarList();
    return !expr2.isFree(x -> variables.indexOf(x) > 0, true);
  }

  /**
   * Test if a coefficient, or one in a list of coefficients, is a sum which is <code>0</code> after
   * its expansion, like <code>(a+b)^2-a^2-2*a*b-b^2</code>.
   */
  private static boolean isHiddenZero(IExpr coefficient, EvalEngine engine) {
    if (coefficient.isList()) {
      return ((IAST) coefficient).exists(x -> isHiddenZero(x, engine));
    }
    return coefficient.isPlus() && F.evalExpandAll(coefficient, engine).isZero();
  }

  /**
   * Multiply the powers of a sum in the <code>variables</code> into a sibling sum with negative
   * powers of the same sum: <code>(1-x)^(5/2)*(3/(1-x)^(3/2)+x/(1-x)^(5/2))</code> is
   * <code>3*(1-x)+x</code>, a polynomial, but the powers would not cancel anymore once
   * <code>(1-x)^(5/2)</code> is multiplied out.
   *
   * @return <code>expr</code> if there are no such factors
   */
  private static IExpr withCancelledPowers(IExpr expr, IAST variables, EvalEngine engine) {
    if (expr.isPlus()) {
      final IAST mapped = ((IAST) expr).map(t -> withCancelledPowers(t, variables, engine), 1);
      return mapped.equals(expr) ? expr : engine.evaluate(mapped);
    }
    if (!expr.isTimes()) {
      return expr;
    }
    final IAST times = (IAST) expr;
    for (int i = 1; i < times.size(); i++) {
      final IExpr sum = times.get(i);
      if (!sum.isPlus()) {
        continue;
      }
      final int position = times.indexOf(factor -> {
        final IExpr base = factor.isPower() ? factor.base() : factor;
        return factor != sum && base.isPlus()
            && (!factor.isPower() || factor.exponent().isPositiveResult())
            && !base.isFree(v -> variables.indexOf(v) > 0, true)
            && ((IAST) sum).exists(term -> hasNegativePower(term, base));
      });
      if (position > 0) {
        final IExpr power = times.get(position);
        final IExpr product =
            engine.evaluate(((IAST) sum).map(term -> F.Times(power, term), 1));
        final IASTAppendable rest = F.TimesAlloc(times.argSize());
        for (int j = 1; j < times.size(); j++) {
          if (j != i && j != position) {
            rest.append(times.get(j));
          }
        }
        rest.append(product);
        // one factor less which can cancel
        return withCancelledPowers(engine.evaluate(rest.oneIdentity1()), variables, engine);
      }
    }
    return expr;
  }

  /** Whether <code>term</code> has a factor <code>base^e</code> with a negative <code>e</code>. */
  private static boolean hasNegativePower(IExpr term, IExpr base) {
    if (term.isTimes()) {
      return ((IAST) term).exists(factor -> hasNegativePower(factor, base));
    }
    return term.isPower() && term.base().equals(base) && term.exponent().isNegativeResult();
  }

  /**
   * Evaluate <code>Coefficient(...)</code> or <code>CoefficientList(...)</code> with a trailing
   * option <code>Modulus -&gt; m</code>: the coefficients of the polynomial with its coefficients
   * reduced modulo <code>m</code> into <code>{0, 1, ..., m-1}</code>, so that coefficients which
   * vanish modulo <code>m</code> disappear.
   *
   * @return <code>null</code> if the last argument is no {@link S#Modulus} option, {@link F#NIL}
   *         if the call stays unevaluated, the result otherwise
   */
  private static @AllowNIL IExpr evaluateModulus(final IAST ast, EvalEngine engine) {
    IExpr last = ast.last();
    if (!last.isRuleAST() || last.first() != S.Modulus) {
      return ast.argSize() > (ast.isAST(S.Coefficient) ? 3 : 2) ? F.NIL : null;
    }
    IExpr modulus = last.second();
    IAST withoutOption = ast.removeAtCopy(ast.argSize());
    if (modulus.isZero()) {
      return withoutOption;
    }
    if (!modulus.isInteger() || !modulus.isPositive()) {
      // The value of the option `1` should be a prime number or zero.
      return Errors.printOptionValue(ast.topHead(), "modp", S.Modulus, modulus, engine);
    }
    IExpr reduced = engine.evaluate(F.PolynomialMod(F.evalExpandAll(ast.arg1(), engine), modulus));
    if (!reduced.isFree(S.PolynomialMod)) {
      return F.NIL;
    }
    return withoutOption.setAtCopy(1, reduced);
  }

  /**
   * Get exponent vectors and coefficients of monomials of a polynomial expression.
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Monomial">Wikipedia - Monomial<a/>
   */
  /**
   * The term order a third argument of {@link S#CoefficientRules} or {@link S#MonomialList} asks
   * for, or <code>null</code> if it is not an order.
   *
   * <p>
   * WMA writes these as strings - <code>"DegreeLexicographic"</code> - and also takes the symbol of
   * the same name and a matrix of weight vectors, one row at a time, which is how an order outside
   * the named ones is given.
   */
  private static ExprTermOrder termOrderOf(IExpr orderSpec) {
    if (orderSpec.isString()) {
      IExpr named = F.symbol(orderSpec.toString());
      ExprTermOrder order = namedTermOrder(named);
      return order;
    }
    if (orderSpec.isSymbol()) {
      return namedTermOrder(orderSpec);
    }
    if (orderSpec.isListOfLists()) {
      IAST rows = (IAST) orderSpec;
      long[][] weights = new long[rows.argSize()][];
      for (int i = 1; i <= rows.argSize(); i++) {
        IAST row = (IAST) rows.get(i);
        long[] weight = new long[row.argSize()];
        for (int j = 1; j <= row.argSize(); j++) {
          int value = row.get(j).toIntDefault();
          if (F.isNotPresent(value)) {
            return null;
          }
          weight[j - 1] = value;
        }
        weights[i - 1] = weight;
      }
      return weights.length == 0 ? null : new ExprTermOrder(weights);
    }
    return null;
  }

  /** The order of that name, or <code>null</code>. */
  private static ExprTermOrder namedTermOrder(IExpr name) {
    TermOrder termOrder = JASIExpr.monomialOrder(name, null);
    return termOrder == null ? null : new ExprTermOrder(termOrder.getEvord());
  }

  /**
   * The variables of the polynomial <code>ast.arg1()</code>: all variables of the expression if
   * there is only one argument, otherwise the variables the second argument names.
   *
   * @param ast the function call
   * @param argSize the number of arguments without options
   * @param engine the evaluation engine
   * @return the list of variables or <code>F.NIL</code>
   */
  private static IAST polynomialVariableList(IAST ast, int argSize, EvalEngine engine) {
    if (argSize == 1) {
      // extract all variables from the polynomial expression
      return new VariablesSet(ast.arg1()).getVarList();
    }
    return variablesOf(ast.arg2(), ast.arg1(), ast, 2, engine);
  }

  /**
   * The variables a second argument names, with <code>All</code> standing for every symbol in the
   * expression - the coefficients then count as variables too, and every coefficient is 1.
   */
  private static IAST variablesOf(IExpr specification, IExpr expr, IAST ast, int position,
      EvalEngine engine) {
    if (specification == S.All) {
      return new VariablesSet(expr).getVarList();
    }
    return Validate.checkIsVariableOrVariableList(ast, position, ast.topHead(), engine);
  }

  private static class CoefficientRules extends AbstractFunctionEvaluator {
    /**
     * Get exponent vectors and coefficients of monomials of a polynomial expression.
     *
     * @param polynomial
     * @param variablesList
     * @param termOrder the JAS term ordering
     * @param option the &quot;Modulus&quot; option
     * @return the list of monomials of the univariate polynomial.
     */
    private static IAST coefficientRulesModulus(IExpr polynomial, IAST variablesList,
        final TermOrder termOrder, IExpr option) throws JASConversionException {
      try {
        if (!((IInteger) option).isPositive()) {
          return F.NIL;
        }
        return coefficientRules(JASModular.ofRing((IInteger) option, variablesList), polynomial);
      } catch (ArithmeticException ae) {
        Errors.printMessage(S.CoefficientRules, ae);
        // LOGGER.debug("CoefficientRules.coefficientRulesModulus() failed", ae);
      }
      return F.NIL;
    }

    private static <C extends GcdRingElem<C> & Modular> IAST coefficientRules(JASModular<C> jas,
        IExpr polynomial) throws JASConversionException {
      GenPolynomial<C> polyExpr = jas.expr2JAS(polynomial);
      IASTAppendable resultList = F.ListAlloc(polyExpr.length());
      for (Monomial<C> monomial : polyExpr) {
        ExpVector exp = monomial.exponent();
        int len = exp.length();
        IASTAppendable ruleList = F.ListAlloc(len);
        for (int i = 0; i < len; i++) {
          ruleList.append(exp.getVal(len - i - 1));
        }
        resultList.append(F.Rule(ruleList, F.ZZ(monomial.coefficient().getInteger().getVal())));
      }
      return resultList;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.arg1().isList()) {
        return arg1.mapThread(ast, 1);
      }
      if (arg1.isString()) {
        // `1` is not a valid variable.
        return Errors.printMessage(S.CoefficientRules, "ivar", F.list(arg1), engine);
      }
      final IExpr kernelVariables = ast.isAST1() //
          ? engine.evaluate(F.Variables(arg1))
          : ast.arg2().makeList();
      if (KernelVariables.hasKernel(kernelVariables)) {
        return KernelVariables.evaluate(
            ast.isAST1() ? F.CoefficientRules(arg1, kernelVariables) : ast,
            (IAST) kernelVariables, engine);
      }
      IExpr expr = F.evalExpandAll(ast.arg1(), engine);
      IAST symbolList = polynomialVariableList(ast, ast.argSize(), engine);
      if (symbolList.isNIL()) {
        return F.NIL;
      }
      TermOrder termOrder = TermOrderByName.Lexicographic;
      ExprTermOrder exprTermOrder = null;

      if (ast.size() > 3) {
        exprTermOrder = termOrderOf(ast.arg3());
        if (exprTermOrder == null) {
          final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
          if (options.isInvalidPosition()) {
            return F.NIL;
          }
          IExpr option = options.getOption(S.Modulus);
          if (option.isInteger()) {
            try {
              return coefficientRulesModulus(expr, symbolList, termOrder, option);
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              Errors.printMessage(S.CoefficientRules, rex, engine);
              // toInt() conversion failed
              // LOGGER.debug("CoefficientRules.evaluate() failed", rex);
            }
          }
          return F.NIL;
        }
      }
      if (exprTermOrder == null) {
        IExpr rules = SparsePolynomials
            .evaluateWithExponentRanks(F.CoefficientRules(expr, symbolList), expr, symbolList, engine);
        if (rules.isPresent()) {
          return rules;
        }
      }

      try {
        ExprPolynomialRing ring = new ExprPolynomialRing(symbolList,
            exprTermOrder == null ? new ExprTermOrder(termOrder.getEvord()) : exprTermOrder);
        ExprPolynomial poly = ring.create(expr, false, true, true);
        return poly.coefficientRules();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        if (SparsePolynomials.hasExponentOutOfRange(expr, symbolList)) {
          return F.NIL;
        }
        Errors.printMessage(S.CoefficientRules, rex, engine);
        // LOGGER.debug("CoefficientRules.evaluate() failed", rex);
      }
      // default mapping
      IASTAppendable ruleList = F.mapRange(1, symbolList.size(), i -> F.C0);
      return F.list(F.Rule(ruleList, expr));
    }

    /**
     * Get exponent vectors and coefficients of monomials of a polynomial expression.
     *
     * @param polynomial
     * @param variablesList
     * @param termOrder the JAS term ordering
     * @return the list of monomials of the univariate polynomial.
     */
    // public static IAST coefficientRules(IExpr polynomial, final List<IExpr> variablesList,
    // final TermOrder termOrder) throws JASConversionException {
    // JASIExpr jas = new JASIExpr(variablesList, ExprRingFactory.CONST, termOrder, false);
    // GenPolynomial<IExpr> polyExpr = jas.expr2IExprJAS(polynomial);
    // IASTAppendable resultList = F.ListAlloc(polyExpr.length());
    // for (Monomial<IExpr> monomial : polyExpr) {
    //
    // IExpr coeff = monomial.coefficient();
    // ExpVector exp = monomial.exponent();
    // int len = exp.length();
    // IASTAppendable ruleList = F.ListAlloc(len);
    // for (int i = 0; i < len; i++) {
    // ruleList.append(exp.getVal(len - i - 1));
    // }
    // resultList.append(F.Rule(ruleList, coeff));
    // }
    // return resultList;
    // }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Modulus, F.C0)));
    }
  }

  /**
   *
   *
   * <pre>
   * Cyclotomic(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Cyclotomic polynomial <code>C_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Cyclotomic_polynomial">Wikipedia - Cyclotomic
   * polynomial</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Cyclotomic(25,x)
   * 1+x^5+x^10+x^15+x^20
   * </pre>
   *
   * <p>
   * The case of the 105-th cyclotomic polynomial is interesting because 105 is the lowest integer
   * that is the product of three distinct odd prime numbers and this polynomial is the first one
   * that has a coefficient other than <code>1, 0</code> or <code>−1</code>:
   *
   * <pre>
   * &gt;&gt; Cyclotomic(105, x)
   * 1+x+x^2-x^5-x^6-2*x^7-x^8-x^9+x^12+x^13+x^14+x^15+x^16+x^17-x^20-x^22-x^24-x^26-x^28+x^31+x^32+x^33+x^34+x^35+x^36-x^39-x^40-2*x^41-x^42-x^43+x^46+x^47+x^48
   * </pre>
   */
  private static final class Cyclotomic extends AbstractFunctionEvaluator {

    /**
     * The coefficients of the <code>n</code>-th cyclotomic polynomial for <code>n &gt; 1</code>, the
     * product of <code>(1-x^d)^MoebiusMu(n/d)</code> over the divisors of <code>n</code> as a power
     * series up to the degree <code>EulerPhi(n)</code>. An overflow in an intermediate product
     * cancels, because the arithmetic is exact modulo <code>2^64</code>.
     */
    private static long[] coefficients(int n) {
      List<Integer> primes = new ArrayList<>();
      int rest = n;
      int degree = n;
      for (int p = 2; (long) p * p <= rest; p++) {
        if (rest % p == 0) {
          primes.add(p);
          while (rest % p == 0) {
            rest /= p;
          }
        }
      }
      if (rest > 1) {
        primes.add(rest);
      }
      for (int p : primes) {
        degree = degree / p * (p - 1);
      }
      long[] c = new long[degree + 1];
      c[0] = 1;
      // the divisors d with a squarefree n/d
      for (int subset = 0; subset < (1 << primes.size()); subset++) {
        int d = n;
        for (int i = 0; i < primes.size(); i++) {
          if ((subset & (1 << i)) != 0) {
            d /= primes.get(i);
          }
        }
        if ((Integer.bitCount(subset) & 1) == 0) {
          for (int i = degree; i >= d; i--) {
            c[i] -= c[i - d];
          }
        } else {
          for (int i = d; i <= degree; i++) {
            c[i] += c[i - d];
          }
        }
      }
      return c;
    }

    private static IExpr cyclotomic(int n, final IExpr x) {
      switch (n) {
        case 0:
          return F.C1;
        case 1:
          return F.Plus(F.CN1, x);
        case 2:
          return F.Plus(F.C1, x);
        case 3:
          return F.Plus(F.C1, x, F.Sqr(x));
      }
      // precondition n > 2
      if (x.isZero()) {
        return F.C1;
      }
      if (MachinePrime.isPrime(n)) {
        if (x.isRational()) {
          return F.sumRational(i -> ((IRational) x).powerRational(i), 0, n - 1);
        }
        return F.sum(i -> x.power(i), 0, n - 1);
      }
      if ((n & 0x00000001) == 0x00000000) {
        // n is even
        int nHalf = n / 2;
        if ((nHalf & 0x00000001) == 0x00000001) {
          // nHalf is odd
          if (MachinePrime.isPrime(nHalf)) {
            return F.sum(i -> x.negate().power(i), 0, nHalf - 1);
          }
          return cyclotomic(nHalf, x.negate());
        }
      }
      BigInteger bigN = BigInteger.valueOf(n);
      Object[] primePower = Primality.primePower(bigN);
      if (primePower != null) {
        int p = ((BigInteger) primePower[0]).intValue();
        int pPowerm = n / p;
        return cyclotomic(p, x.power(F.ZZ(pPowerm)));
      }
      if (!x.isRational()) {
        final long[] c = coefficients(n);
        IASTAppendable sum = F.PlusAlloc(c.length);
        for (int i = 0; i < c.length; i++) {
          if (c[i] != 0) {
            sum.append(i == 0 ? F.ZZ(c[i]) : F.Times(F.ZZ(c[i]), F.Power(x, F.ZZ(i))));
          }
        }
        return sum;
      }
      IInteger ni = F.ZZ(n);
      IAST divisorList = ni.divisors();
      // Product((1 - x^d)^MoebiusMu(n/d), {d, divisorList) // Together
      return F.Together(F.intIterator(S.Times, d -> F.Power(F.Plus(F.C1, F.Negate(F.Power(x, d))),
          F.MoebiusMu(F.Times(F.Power(d, -1), ni))), divisorList));
    }

    /**
     * The value of the <code>n</code>-th cyclotomic polynomial at 1 for <code>n &gt; 1</code>: the
     * prime <code>p</code> if <code>n</code> is a power of <code>p</code>, otherwise 1.
     */
    private static BigInteger atOne(int n) {
      if (MachinePrime.isPrime(n)) {
        return BigInteger.valueOf(n);
      }
      Object[] primePower = Primality.primePower(BigInteger.valueOf(n));
      return primePower != null ? (BigInteger) primePower[0] : BigInteger.ONE;
    }

    /**
     * The product of the different primes of <code>n</code>, or -1 if it is no machine integer.
     */
    private static int squarefreePart(BigInteger n, EvalEngine engine) {
      BigInteger rest = n;
      long part = 1L;
      // three different primes above 1291 have a product above 2^31
      for (int p = 2; p <= 1291; p = p == 2 ? 3 : p + 2) {
        BigInteger[] quotient = rest.divideAndRemainder(BigInteger.valueOf(p));
        if (quotient[1].signum() == 0) {
          part *= p;
          if (part > Integer.MAX_VALUE) {
            return -1;
          }
          while (quotient[1].signum() == 0) {
            rest = quotient[0];
            quotient = rest.divideAndRemainder(BigInteger.valueOf(p));
          }
        }
      }
      if (rest.equals(BigInteger.ONE)) {
        return (int) part;
      }
      // the rest is a power of one prime or a product of powers of two primes, each of them with at
      // most 31 bits
      final BigInteger cofactor = rest;
      final IExpr factors = TimeLimits.callOrNil(engine, () -> F.ZZ(cofactor).factorInteger(),
          FACTOR_MILLIS);
      if (factors.isNIL()) {
        return -1;
      }
      BigInteger product = BigInteger.valueOf(part);
      for (IExpr factor : (IAST) factors) {
        product = product.multiply(((IInteger) factor.first()).toBigNumerator());
      }
      return product.bitLength() <= 31 ? product.intValueExact() : -1;
    }

    /** The time to factor the large part of an index. */
    private static final long FACTOR_MILLIS = 1000L;

    /**
     * The value of the <code>n</code>-th cyclotomic polynomial at -1 for <code>n &gt; 2</code>. For
     * an even <code>n</code> it is the value of the <code>n/2</code>-th one at 1.
     */
    private static BigInteger atMinusOne(int n) {
      return (n & 1) == 0 ? atOne(n / 2) : BigInteger.ONE;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = ast.arg1().toIntDefault(-1);
      if (n < 0 && ast.arg1().isInteger() && ast.arg1().isPositive()) {
        // the polynomial of n is the one of the squarefree part r in x^(n/r)
        IInteger index = (IInteger) ast.arg1();
        int squarefree = squarefreePart(index.toBigNumerator(), engine);
        if (squarefree > 0) {
          return F.binaryAST2(S.Cyclotomic, F.ZZ(squarefree),
              F.Power(ast.arg2(), index.quotient(F.ZZ(squarefree))));
        }
      }
      if (n >= 0) {
        if (n / 100 > Config.MAX_POLYNOMIAL_DEGREE) {
          PolynomialDegreeLimitExceeded.throwIt(n);
        }
        IExpr x = ast.arg2();
        if (n > 3 && x.isRational() && (x.isOne() || x.isMinusOne())) {
          return F.ZZ(x.isOne() ? atOne(n) : atMinusOne(n));
        }
        return cyclotomic(n, x);
      }
      if (ast.arg1().isNumber()) {
        // Non-negative machine-sized integer expected at position `2` in `1`.
        Errors.printPositionMessage(ast.topHead(), "intnm", ast, 1, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * Discriminant(poly, var)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the discriminant of the polynomial <code>poly</code> with respect to the variable
   * <code>var</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Discriminant">Wikipedia - Discriminant</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Discriminant(a*x^2+b*x+c,x)
   * b^2-4*a*c
   * </pre>
   */
  private static class Discriminant extends AbstractFunctionOptionEvaluator {
    // b^2 - 4*a*c
    private static final IExpr QUADRATIC = F.Plus(F.Sqr(F.b), F.Times(F.CN4, F.a, F.c));

    // b^2*c^2 - 4*a*c^3 - 4*b^3*d + 18*a*b*c*d - 27*a^2*d^2
    private static final IExpr CUBIC = F.Plus(F.Times(F.Sqr(F.b), F.Sqr(F.c)),
        F.Times(F.CN4, F.a, F.Power(F.c, F.C3)), F.Times(F.CN4, F.Power(F.b, F.C3), F.d),
        F.Times(F.ZZ(18L), F.a, F.b, F.c, F.d), F.Times(F.ZZ(-27L), F.Sqr(F.a), F.Sqr(F.d)));

    // Page 405
    // http://books.google.com/books?id=-gGzjSnNnR0C&lpg=PA402&vq=quartic&hl=de&pg=PA405#v=snippet&q=quartic&f=false

    // b^2*c^2*d^2 - 4*a*c^3*d^2 - 4*b^3*d^3 + 18*a*b*c*d^3 - 27*a^2*d^4 -
    // 4*b^2*c^3*e + 16*a*c^4*e + 18*b^3*c*d*e - 80*a*b*c^2*d*e - 6*a*b^2*d^2*e +
    // 144*a^2*c*d^2*e - 27*b^4*e^2 + 144*a*b^2*c*e^2 - 128*a^2*c^2*e^2 -
    // 192*a^2*b*d*e^2 + 256*a^3*e^3
    private static final IExpr QUARTIC = F.Plus(F.Times(F.Sqr(F.b), F.Sqr(F.c), F.Sqr(F.d)),
        F.Times(F.CN4, F.a, F.Power(F.c, F.C3), F.Sqr(F.d)),
        F.Times(F.CN4, F.Power(F.b, F.C3), F.Power(F.d, F.C3)),
        F.Times(F.ZZ(18L), F.a, F.b, F.c, F.Power(F.d, F.C3)),
        F.Times(F.ZZ(-27L), F.Sqr(F.a), F.Power(F.d, F.C4)),
        F.Times(F.CN4, F.Sqr(F.b), F.Power(F.c, F.C3), F.e),
        F.Times(F.ZZ(16L), F.a, F.Power(F.c, F.C4), F.e),
        F.Times(F.ZZ(18L), F.Power(F.b, F.C3), F.c, F.d, F.e),
        F.Times(F.ZZ(-80L), F.a, F.b, F.Sqr(F.c), F.d, F.e),
        F.Times(F.CN6, F.a, F.Sqr(F.b), F.Sqr(F.d), F.e),
        F.Times(F.ZZ(144L), F.Sqr(F.a), F.c, F.Sqr(F.d), F.e),
        F.Times(F.ZZ(-27L), F.Power(F.b, F.C4), F.Sqr(F.e)),
        F.Times(F.ZZ(144L), F.a, F.Sqr(F.b), F.c, F.Sqr(F.e)),
        F.Times(F.ZZ(-128L), F.Sqr(F.a), F.Sqr(F.c), F.Sqr(F.e)),
        F.Times(F.ZZ(-192L), F.Sqr(F.a), F.b, F.d, F.Sqr(F.e)),
        F.Times(F.ZZ(256L), F.Power(F.a, F.C3), F.Power(F.e, F.C3)));

    // b^2*c^2*d^2*e^2 - 4*a*c^3*d^2*e^2 - 4*b^3*d^3*e^2 + 18*a*b*c*d^3*e^2 -
    // 27*a^2*d^4*e^2 - 4*b^2*c^3*e^3 + 16*a*c^4*e^3 + 18*b^3*c*d*e^3 -
    // 80*a*b*c^2*d*e^3 - 6*a*b^2*d^2*e^3 + 144*a^2*c*d^2*e^3 - 27*b^4*e^4 +
    // 144*a*b^2*c*e^4 - 128*a^2*c^2*e^4 - 192*a^2*b*d*e^4 + 256*a^3*e^5 -
    // 4*b^2*c^2*d^3*f + 16*a*c^3*d^3*f + 16*b^3*d^4*f - 72*a*b*c*d^4*f +
    // 108*a^2*d^5*f + 18*b^2*c^3*d*e*f - 72*a*c^4*d*e*f - 80*b^3*c*d^2*e*f +
    // 356*a*b*c^2*d^2*e*f + 24*a*b^2*d^3*e*f - 630*a^2*c*d^3*e*f -
    // 6*b^3*c^2*e^2*f + 24*a*b*c^3*e^2*f + 144*b^4*d*e^2*f -
    // 746*a*b^2*c*d*e^2*f + 560*a^2*c^2*d*e^2*f + 1020*a^2*b*d^2*e^2*f -
    // 36*a*b^3*e^3*f + 160*a^2*b*c*e^3*f - 1600*a^3*d*e^3*f - 27*b^2*c^4*f^2 +
    // 108*a*c^5*f^2 + 144*b^3*c^2*d*f^2 - 630*a*b*c^3*d*f^2 - 128*b^4*d^2*f^2 +
    // 560*a*b^2*c*d^2*f^2 + 825*a^2*c^2*d^2*f^2 - 900*a^2*b*d^3*f^2 -
    // 192*b^4*c*e*f^2 + 1020*a*b^2*c^2*e*f^2 - 900*a^2*c^3*e*f^2 +
    // 160*a*b^3*d*e*f^2 - 2050*a^2*b*c*d*e*f^2 + 2250*a^3*d^2*e*f^2 -
    // 50*a^2*b^2*e^2*f^2 + 2000*a^3*c*e^2*f^2 + 256*b^5*f^3 - 1600*a*b^3*c*f^3 +
    // 2250*a^2*b*c^2*f^3 + 2000*a^2*b^2*d*f^3 - 3750*a^3*c*d*f^3 -
    // 2500*a^3*b*e*f^3 + 3125*a^4*f^4
    private static final IExpr QUINTIC =
        F.Plus(F.Times(F.Sqr(F.b), F.Sqr(F.c), F.Sqr(F.d), F.Sqr(F.e)),
            F.Times(F.CN4, F.a, F.Power(F.c, F.C3), F.Sqr(F.d), F.Sqr(F.e)),
            F.Times(F.CN4, F.Power(F.b, F.C3), F.Power(F.d, F.C3), F.Sqr(F.e)),
            F.Times(F.ZZ(18L), F.a, F.b, F.c, F.Power(F.d, F.C3), F.Sqr(F.e)),
            F.Times(F.ZZ(-27L), F.Sqr(F.a), F.Power(F.d, F.C4), F.Sqr(F.e)),
            F.Times(F.CN4, F.Sqr(F.b), F.Power(F.c, F.C3), F.Power(F.e, F.C3)),
            F.Times(F.ZZ(16L), F.a, F.Power(F.c, F.C4), F.Power(F.e, F.C3)),
            F.Times(F.ZZ(18L), F.Power(F.b, F.C3), F.c, F.d, F.Power(F.e, F.C3)),
            F.Times(F.ZZ(-80L), F.a, F.b, F.Sqr(F.c), F.d, F.Power(F.e, F.C3)),
            F.Times(F.CN6, F.a, F.Sqr(F.b), F.Sqr(F.d), F.Power(F.e, F.C3)),
            F.Times(F.ZZ(144L), F.Sqr(F.a), F.c, F.Sqr(F.d), F.Power(F.e, F.C3)),
            F.Times(F.ZZ(-27L), F.Power(F.b, F.C4), F.Power(F.e, F.C4)),
            F.Times(F.ZZ(144L), F.a, F.Sqr(F.b), F.c, F.Power(F.e, F.C4)),
            F.Times(F.ZZ(-128L), F.Sqr(F.a), F.Sqr(F.c), F.Power(F.e, F.C4)),
            F.Times(F.ZZ(-192L), F.Sqr(F.a), F.b, F.d, F.Power(F.e, F.C4)),
            F.Times(F.ZZ(256L), F.Power(F.a, F.C3), F.Power(F.e, F.C5)),
            F.Times(F.CN4, F.Sqr(F.b), F.Sqr(F.c), F.Power(F.d, F.C3), F.f),
            F.Times(F.ZZ(16L), F.a, F.Power(F.c, F.C3), F.Power(F.d, F.C3), F.f),
            F.Times(F.ZZ(16L), F.Power(F.b, F.C3), F.Power(F.d, F.C4), F.f),
            F.Times(F.ZZ(-72L), F.a, F.b, F.c, F.Power(F.d, F.C4), F.f),
            F.Times(F.ZZ(108L), F.Sqr(F.a), F.Power(F.d, F.C5), F.f),
            F.Times(F.ZZ(18L), F.Sqr(F.b), F.Power(F.c, F.C3), F.d, F.e, F.f),
            F.Times(F.ZZ(-72L), F.a, F.Power(F.c, F.C4), F.d, F.e, F.f),
            F.Times(F.ZZ(-80L), F.Power(F.b, F.C3), F.c, F.Sqr(F.d), F.e, F.f),
            F.Times(F.ZZ(356L), F.a, F.b, F.Sqr(F.c), F.Sqr(F.d), F.e, F.f),
            F.Times(F.ZZ(24L), F.a, F.Sqr(F.b), F.Power(F.d, F.C3), F.e, F.f),
            F.Times(F.ZZ(-630L), F.Sqr(F.a), F.c, F.Power(F.d, F.C3), F.e, F.f),
            F.Times(F.CN6, F.Power(F.b, F.C3), F.Sqr(F.c), F.Sqr(F.e), F.f),
            F.Times(F.ZZ(24L), F.a, F.b, F.Power(F.c, F.C3), F.Sqr(F.e), F.f),
            F.Times(F.ZZ(144L), F.Power(F.b, F.C4), F.d, F.Sqr(F.e), F.f),
            F.Times(F.ZZ(-746L), F.a, F.Sqr(F.b), F.c, F.d, F.Sqr(F.e), F.f),
            F.Times(F.ZZ(560L), F.Sqr(F.a), F.Sqr(F.c), F.d, F.Sqr(F.e), F.f),
            F.Times(F.ZZ(1020L), F.Sqr(F.a), F.b, F.Sqr(F.d), F.Sqr(F.e), F.f),
            F.Times(F.ZZ(-36L), F.a, F.Power(F.b, F.C3), F.Power(F.e, F.C3), F.f),
            F.Times(F.ZZ(160L), F.Sqr(F.a), F.b, F.c, F.Power(F.e, F.C3), F.f),
            F.Times(F.ZZ(-1600L), F.Power(F.a, F.C3), F.d, F.Power(F.e, F.C3), F.f),
            F.Times(F.ZZ(-27L), F.Sqr(F.b), F.Power(F.c, F.C4), F.Sqr(F.f)),
            F.Times(F.ZZ(108L), F.a, F.Power(F.c, F.C5), F.Sqr(F.f)),
            F.Times(F.ZZ(144L), F.Power(F.b, F.C3), F.Sqr(F.c), F.d, F.Sqr(F.f)),
            F.Times(F.ZZ(-630L), F.a, F.b, F.Power(F.c, F.C3), F.d, F.Sqr(F.f)),
            F.Times(F.ZZ(-128L), F.Power(F.b, F.C4), F.Sqr(F.d), F.Sqr(F.f)),
            F.Times(F.ZZ(560L), F.a, F.Sqr(F.b), F.c, F.Sqr(F.d), F.Sqr(F.f)),
            F.Times(F.ZZ(825L), F.Sqr(F.a), F.Sqr(F.c), F.Sqr(F.d), F.Sqr(F.f)),
            F.Times(F.ZZ(-900L), F.Sqr(F.a), F.b, F.Power(F.d, F.C3), F.Sqr(F.f)),
            F.Times(F.ZZ(-192L), F.Power(F.b, F.C4), F.c, F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(1020L), F.a, F.Sqr(F.b), F.Sqr(F.c), F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(-900L), F.Sqr(F.a), F.Power(F.c, F.C3), F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(160L), F.a, F.Power(F.b, F.C3), F.d, F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(-2050L), F.Sqr(F.a), F.b, F.c, F.d, F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(2250L), F.Power(F.a, F.C3), F.Sqr(F.d), F.e, F.Sqr(F.f)),
            F.Times(F.ZZ(-50L), F.Sqr(F.a), F.Sqr(F.b), F.Sqr(F.e), F.Sqr(F.f)),
            F.Times(F.ZZ(2000L), F.Power(F.a, F.C3), F.c, F.Sqr(F.e), F.Sqr(F.f)),
            F.Times(F.ZZ(256L), F.Power(F.b, F.C5), F.Power(F.f, F.C3)),
            F.Times(F.ZZ(-1600L), F.a, F.Power(F.b, F.C3), F.c, F.Power(F.f, F.C3)),
            F.Times(F.ZZ(2250L), F.Sqr(F.a), F.b, F.Sqr(F.c), F.Power(F.f, F.C3)),
            F.Times(F.ZZ(2000L), F.Sqr(F.a), F.Sqr(F.b), F.d, F.Power(F.f, F.C3)),
            F.Times(F.ZZ(-3750L), F.Power(F.a, F.C3), F.c, F.d, F.Power(F.f, F.C3)),
            F.Times(F.ZZ(-2500L), F.Power(F.a, F.C3), F.b, F.e, F.Power(F.f, F.C3)),
            F.Times(F.ZZ(3125L), F.Power(F.a, F.C4), F.Power(F.f, F.C4)));

    private final ISymbol[] vars = {F.a, F.b, F.c, F.d, F.e, F.f};

    /** The time for testing if a symbolic discriminant is zero. */
    private static final long ZERO_MILLIS = 1000L;

    /** The time for the exact test if a polynomial discriminant is zero. */
    private static final long EXACT_ZERO_MILLIS = 10000L;

    /**
     * Test if a symbolic discriminant is zero, because its terms with composite coefficients cancel.
     * The exact value of a polynomial at one point of its parameters is enough to see that it isn't
     * zero; a polynomial which is zero there is computed in the ring of its parameters.
     */
    private static boolean isZeroDiscriminant(IExpr discriminant, EvalEngine engine) {
      final IAST parameters = new VariablesSet(discriminant).getVarList();
      if (parameters.argSize() > 0 && discriminant.isPolynomial(parameters)
          && discriminant.isFree(x -> x.isInexactNumber(), true)) {
        final IAST point =
            F.mapList(parameters, (parameter, i) -> F.Rule(parameter, F.ZZ(1009L + 97L * i * i)));
        final IExpr value = engine.evaluate(F.subst(discriminant, point));
        if (value.isNumber()) {
          return value.isZero() && TimeLimits.callOrNil(engine,
              () -> isZeroPolynomial(discriminant, parameters) ? F.C0 : F.NIL, EXACT_ZERO_MILLIS)
              .isZero();
        }
      }
      return TimeLimits.callOrNil(engine,
          () -> discriminant.isPossibleZero(true) ? engine.evaluate(F.ExpandAll(discriminant))
              : F.NIL,
          ZERO_MILLIS).isZero();
    }

    /** Test if a polynomial in the variables with exact numbers as coefficients is zero. */
    private static boolean isZeroPolynomial(IExpr polynomial, IAST variables) {
      try {
        final GenPolynomial<?> poly = polynomial.isFree(x -> x.isComplex(), true) //
            ? new JASConvert<BigRational>(variables, BigRational.ZERO).expr2JAS(polynomial, false)
            : new JASConvert<Complex<BigRational>>(variables,
                new ComplexRing<BigRational>(BigRational.ZERO)).expr2JAS(polynomial, false);
        return poly != null && poly.isZERO();
      } catch (JASConversionException jce) {
        return false;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg2 = ast.arg2();
      if (!arg2.isSymbol()) {
        return F.NIL;
      }
      IExpr modulus = options[0];
      IExpr expr = F.evalExpandAll(ast.arg1(), engine);
      try {
        IAST univariateVariables = F.list(arg2);
        ExprPolynomialRing ring = new ExprPolynomialRing(univariateVariables);
        ExprPolynomial poly = ring.create(expr);

        long n = poly.degree();
        IExpr result = F.NIL;
        if (n == 0L && !poly.isZERO()) {
          // c^(2*n-2) with n == 0
          result = F.Power(expr, F.CN2);
        } else if (n >= 2L && n <= 5L) {
          IAST coefficientList = poly.coefficientList();
          IASTAppendable rules = F.mapList(coefficientList, (arg, i) -> F.Rule(vars[i - 1], arg));
          switch ((int) n) {
            case 2:
              result = F.subst(QUADRATIC, rules);
              break;
            case 3:
              result = F.subst(CUBIC, rules);
              break;
            case 4:
              result = F.subst(QUARTIC, rules);
              break;
            case 5:
              result = F.subst(QUINTIC, rules);
              break;
          }
        } else {
          IExpr fN = poly.leadingBaseCoefficient(); // coefficient(n);
          ExprPolynomial polyDiff = poly.derivativeUnivariate();
          // see:
          // http://en.wikipedia.org/wiki/Discriminant#Discriminant_of_a_polynomial
          result = F.Divide(F.Times(F.Power(F.CN1, (n * (n - 1) / 2)),
              F.Resultant(poly.getExpr(), polyDiff.getExpr(), arg2)), fN);
        }
        if (result.isPresent()) {
          // "Modulus" option: reduce the discriminant's integer coefficients modulo the given
          // value. The default 0 means "no modular reduction". Note: for the general
          // (resultant-based) branch of a non-monic polynomial the result contains a division by
          // the leading coefficient, so modular reduction there is best-effort.
          if (modulus.isInteger() && !modulus.isZero()) {
            return engine.evaluate(F.PolynomialMod(result, modulus));
          }
          final IExpr discriminant = engine.evaluate(result);
          if (!discriminant.isNumber() && isZeroDiscriminant(discriminant, engine)) {
            // a multiple root
            return F.C0;
          }
          return discriminant;
        }
        return F.NIL;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Discriminant, rex, engine);
        // LOGGER.log(engine.getLogLevel(), "{}: polynomial expected at position 1 instead of {}",
        // ast.topHead(), ast.arg1());
        return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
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
   * Exponent(polynomial, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the maximum power with which <code>x</code> appears in the expanded form of <code>
   * polynomial</code>.
   *
   * </p>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Exponent(1+x^2+a*x^3, x)
   * 3
   * </pre>
   */
  private static class Exponent extends AbstractFunctionEvaluator {

    /**
     * Test if a term depends on <code>form</code> through exponentials only, like
     * <code>3^x</code>: it has no degree. Next to a power of <code>form</code> an exponential
     * counts as a coefficient: <code>3^x*x^2</code> has the degree <code>2</code>.
     */
    private static boolean hasNoDegree(IExpr term, IExpr form) {
      if (term.isTimes()) {
        boolean exponential = false;
        for (IExpr factor : (IAST) term) {
          if (factor.isExponentialIn(form)) {
            exponential = true;
          } else if (!factor.isFree(form)) {
            return false;
          }
        }
        return exponential;
      }
      return term.isExponentialIn(form);
    }

    /**
     * The highest or lowest exponent of the variable <code>x</code> in a product, power or sum of
     * polynomials in <code>x</code>, computed from its parts without expanding it.
     *
     * @param extremum <code>Max</code> for the degree or <code>Min</code> for the lowest exponent
     * @return <code>null</code> if a part has no non-negative integer exponent, for example the zero
     *         polynomial, or if the extremal terms of a sum may cancel
     */
    private static IInteger structuralDegree(IExpr expr, IExpr x, IExpr extremum,
        EvalEngine engine) {
      if (expr.equals(x)) {
        return F.C1;
      }
      if (expr.isFree(x)) {
        return expr.isZero() ? null : F.C0;
      }
      if (expr.isTimes()) {
        IInteger degree = F.C0;
        for (IExpr factor : (IAST) expr) {
          IInteger factorDegree = structuralDegree(factor, x, extremum, engine);
          if (factorDegree == null) {
            return null;
          }
          degree = degree.add(factorDegree);
        }
        return degree;
      }
      if (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isPositive()) {
        IInteger baseDegree = structuralDegree(expr.base(), x, extremum, engine);
        return baseDegree == null ? null : baseDegree.multiply((IInteger) expr.exponent());
      }
      if (expr.isPlus() && hasUnexpandedPower(expr, x)) {
        IInteger degree = null;
        boolean unique = false;
        for (IExpr term : (IAST) expr) {
          IInteger termDegree = structuralDegree(term, x, extremum, engine);
          if (termDegree == null) {
            return null;
          }
          final int compared = degree == null ? 1
              : extremum == S.Min ? degree.compareTo(termDegree) : termDegree.compareTo(degree);
          if (compared > 0) {
            degree = termDegree;
            unique = true;
          } else if (compared == 0) {
            unique = false;
          }
        }
        return unique ? degree : null;
      }
      IExpr degree = engine.evaluate(F.Exponent(expr, x, extremum));
      return degree.isInteger() && !degree.isNegative() ? (IInteger) degree : null;
    }

    /**
     * Test if <code>expr</code> has a power of a sum in <code>x</code> whose exponent is too large
     * to be expanded.
     */
    private static boolean hasUnexpandedPower(IExpr expr, IExpr x) {
      return hasPowerOfSum(expr, x, Config.MAX_POLYNOMIAL_DEGREE);
    }

    /** Test if a sum in <code>x</code> has an integer exponent above <code>limit</code>. */
    private static boolean hasPowerOfSum(IExpr expr, IExpr x, int limit) {
      return expr.has(t -> t.isPower() && t.base().isPlus() && t.exponent().isInteger()
          && t.exponent().isPositive() && !t.base().isFree(x)
          && ((IInteger) t.exponent()).isGT(F.ZZ(limit)), false);
    }

    private static IExpr powerExponent(IAST powerAST, final IExpr form,
        final IPatternMatcher matcher, IExpr extremum, EvalEngine engine) {
      if (matcher.test(powerAST.base(), engine)) {
        return powerAST.exponent();
      }
      if (isPowerOfPolynomial(powerAST, form, extremum)) {
        // Sqrt(1+x^2) grows like x and has this single exponent
        return engine.evaluate(
            F.Times(F.Exponent(powerAST.base(), form, S.Max), powerAST.exponent()));
      }
      if (matcher.isRuleWithoutPatterns() && form.isPower() && form.base().equals(powerAST.base())
          && form.exponent().isRational()) {
        return form.exponent().reciprocal().times(powerAST.exponent());
      }
      return F.C0;
    }

    /**
     * Whether <code>expr</code> is a power of a sum, whose largest exponent decides the exponent
     * of the power. A denominator has no exponent.
     */
    private static boolean isPowerOfPolynomial(IExpr expr, IExpr form, IExpr extremum) {
      return (extremum == S.Max || extremum == S.Min || extremum == S.List) && form.isVariable()
          && isPowerOfSum(expr, form) && !expr.exponent().isNegativeResult()
          && expr.base().isPolynomial(F.list(form));
    }

    private static boolean isPowerOfSum(IExpr expr, IExpr form) {
      return expr.isPower() && expr.base().isPlus() && expr.exponent().isFree(form)
          && !expr.base().isFree(form);
    }


    private static void timesExponent(IAST timesAST, IExpr form, final IPatternMatcher matcher,
        IExpr extremum, Set<IExpr> collector, EvalEngine engine) {
      if (timesAST.exists(x -> isPowerOfPolynomial(x, form, extremum))) {
        // the exponents of x*Sqrt(1+x^2) add up
        final IASTAppendable sum = F.PlusAlloc(timesAST.argSize());
        for (IExpr factor : timesAST) {
          if (factor.isPower()) {
            sum.append(powerExponent((IAST) factor, form, matcher, extremum, engine));
          } else if (matcher.test(factor, engine)) {
            sum.append(F.C1);
          }
        }
        collector.add(engine.evaluate(sum));
        return;
      }
      boolean evaled = false;
      IExpr argi;
      for (int i = 1; i <= timesAST.argSize(); i++) {
        argi = timesAST.get(i);
        if (argi.isPower()) {
          IExpr pEx = powerExponent((IAST) argi, form, matcher, extremum, engine);
          if (!pEx.isZero()) {
            collector.add(pEx);
            evaled = true;
            break;
          }
        } else if (argi.isSymbol()) {
          if (matcher.test(argi, engine)) {
            collector.add(F.C1);
            evaled = true;
            break;
          }
        }
      }
      if (!evaled) {
        collector.add(F.C0);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr cached = engine.getCache(ast);
      if (cached != null) {
        return cached;
      }

      IExpr form = engine.evalPattern(ast.arg2());
      if (form.isList()) {
        return form.mapThread(ast, 2);
      }

      IExpr sym = S.Max;
      if (ast.isAST3()) {
        final IExpr arg3 = engine.evaluate(ast.arg3());
        sym = arg3;
      }
      final boolean unexpandedPower =
          form.isVariable() && hasUnexpandedPower(ast.arg1(), form);
      if (form.isVariable() && (unexpandedPower ? sym == S.Max || sym == S.Min
          : sym == S.Max && (ast.arg1().isTimes() || ast.arg1().isPower()))
          && ast.arg1().isPolynomial(F.list(form))) {
        // the degree of a product is the sum of the degrees of its factors, the product isn't
        // expanded
        IInteger degree = structuralDegree(ast.arg1(), form, sym, engine);
        if (degree != null) {
          return degree;
        }
      }
      if (unexpandedPower && hasPowerOfSum(ast.arg1(), form, Integer.MAX_VALUE)) {
        // the exponents of the expanded form can't be read off
        return F.NIL;
      }
      Set<IExpr> collector = new TreeSet<IExpr>();

      // Prevent eager expansion of the polynomial to preserve grouped structural forms
      IExpr expr = withCancelledPowers(ast.arg1(), F.list(form), engine);
      IAST subst = Algebra.substituteVariablesInPolynomial(expr, F.list(form), "§Exponent", false);

      if (subst.isPresent()) {
        // Expand the substituted polynomial to safely resolve the exponents
        expr = F.evalExpandAll(subst.arg1(), engine).normal(false);
        form = subst.arg2().first();
        final IExpr variable = form;

        if (form.isSymbol()) {
          final IExpr symbol = form;
          if (expr.isPlus() ? ((IAST) expr).exists(term -> hasNoDegree(term, symbol))
              : hasNoDegree(expr, symbol)) {
            return F.NIL;
          }
        }
        if (expr.isZero()) {
          // zero has no terms: the head gets no exponents, Max() is -Infinity
          return sym == S.Max ? F.CNInfinity : F.headAST0(sym);
        } else if (expr.isAST()) {
          IAST arg1 = (IAST) expr;
          if (form.isVariable() && (arg1.isPlus() ? arg1 : F.Plus(arg1))
              .exists(x -> isPowerOfSum(x, variable) && x.exponent().isNegativeResult())) {
            return F.NIL;
          }
          final IPatternMatcher matcher = engine.evalPatternMatcher(form);
          if (arg1.isPower()) {
            IExpr pEx = powerExponent(arg1, form, matcher, sym, engine);
            collector.add(pEx);
          } else if (arg1.isPlus()) {
            for (int i = 1; i <= arg1.argSize(); i++) {
              if (arg1.get(i).isAtom()) {
                if (arg1.get(i).isSymbol()) {
                  if (matcher.test(arg1.get(i), engine)) {
                    collector.add(F.C1);
                  } else {
                    collector.add(F.C0);
                  }
                } else {
                  collector.add(F.C0);
                }
              } else if (arg1.get(i).isPower()) {
                IExpr pEx = powerExponent((IAST) arg1.get(i), form, matcher, sym, engine);
                collector.add(pEx);
              } else if (arg1.get(i).isTimes()) {
                timesExponent((IAST) arg1.get(i), form, matcher, sym, collector, engine);
              } else {
                collector.add(F.C0);
              }
            }
          } else if (arg1.isTimes()) {
            timesExponent(arg1, form, matcher, sym, collector, engine);
          }

        } else if (expr.isSymbol()) {
          final IPatternMatcher matcher = engine.evalPatternMatcher(form);
          if (matcher.test(expr)) {
            collector.add(F.C1);
          } else {
            collector.add(F.C0);
          }
        } else {
          collector.add(F.C0);
        }

        if (collector.size() == 0) {
          collector.add(F.C0);
        }
        IASTAppendable result = F.ast(sym, collector);
        engine.putCache(ast, result);
        return result;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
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
   * <code>FromCoefficientRules(list-of-rules, list-of-variables)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * build the polynomial the rules <code>{exponent-vector -&gt; coefficient, ...}</code> describe,
   * which is the inverse of {@link S#CoefficientRules}.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; FromCoefficientRules({{2,0}-&gt;1, {1,1}-&gt;3, {0,0}-&gt;-5}, {x,y})
   * -5+x^2+3*x*y
   *
   * &gt;&gt; FromCoefficientRules(CoefficientRules(x^3-2*x*y+7, {x,y}), {x,y})
   * 7+x^3-2*x*y
   * </code>
   * </pre>
   */
  private static class FromCoefficientRules extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      IAST rules = (IAST) ast.arg1();
      if (rules.argSize() > 0 && !rules.arg1().isRuleAST()) {
        // a list of rule lists is the shape CoefficientRules answers a list of polynomials with
        if (!rules.forAll(x -> x.isList())) {
          return F.NIL;
        }
        return rules.mapThread(ast, 1);
      }
      IAST variables = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
      if (variables.argSize() == 0 || !variables.forAll(x -> x.isVariable())) {
        return F.NIL;
      }

      IASTAppendable sum = F.PlusAlloc(rules.argSize());
      for (int i = 1; i <= rules.argSize(); i++) {
        IExpr rule = rules.get(i);
        if (!rule.isRuleAST() || !rule.first().isList()
            || ((IAST) rule.first()).argSize() != variables.argSize()) {
          // the exponent vectors have one entry for each variable
          return F.NIL;
        }
        IAST exponents = (IAST) rule.first();
        IASTAppendable monomial = F.TimesAlloc(variables.argSize() + 1);
        monomial.append(rule.second());
        for (int v = 1; v <= variables.argSize(); v++) {
          IExpr exponent = exponents.get(v);
          if (!exponent.isZero()) {
            monomial.append(F.Power(variables.get(v), exponent));
          }
        }
        sum.append(monomial.oneIdentity1());
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   *
   *
   * <pre>
   * GroebnerBasis({polynomial-list},{variable-list})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Gröbner basis for the <code>polynomial-list</code> and <code>variable-list</code>.
   *
   * </p>
   *
   * <pre>
   * GroebnerBasis({polynomial-list},{variable-list}, Modulus-&gt;p)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Gröbner basis computed in <code>GF(p)[variable-list]</code> for a prime
   * <code>p</code>. <code>Modulus-&gt;0</code> is the default and computes over the rational
   * numbers.
   *
   * </p>
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Gröbner_basis">Wikipedia - Gröbner basis</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; GroebnerBasis({x*y-2*y, 2*y^2-x^2}, {y, x})
   * {-2*x^2+x^3,-2*y+x*y,-x^2+2*y^2}
   *
   * &gt;&gt; GroebnerBasis({x*y-2*y, 2*y^2-x^2}, {x, y})
   * {-2*y+y^3,-2*y+x*y,x^2-2*y^2}
   * </pre>
   *
   * <p>
   * Over <code>GF(2)</code> this ideal is the whole ring, although it is a proper ideal over the
   * rational numbers:
   *
   * <pre>
   * &gt;&gt; GroebnerBasis({x^2+y^2-1, x-y}, {x, y}, Modulus-&gt;2)
   * {1}
   *
   * &gt;&gt; GroebnerBasis({x^2+y^2-1, x-y}, {x, y})
   * {-1+2*y^2,x-y}
   * </pre>
   */
  private static final class GroebnerBasis extends AbstractFunctionOptionEvaluator {

    /**
     * Compute the Groebner basis for a list of polynomials.
     *
     * <p>
     * See
     *
     * <ul>
     * <li><a href="https://en.wikipedia.org/wiki/Gr%C3%B6bner_basis">EN-Wikipedia: Gröbner
     * basis</a>
     * <li><a href="https://de.wikipedia.org/wiki/Gr%C3%B6bnerbasis">DE-Wikipedia: Gröbner basis</a>
     * </ul>
     */
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {

      if (argSize >= 2) {

        if (!ast.arg1().isList()) {
          return F.NIL;
        }
        // the reduced basis doesn't depend on the method which computes it
        IExpr method = options[3];
        if (method != S.Automatic && !(method.isString()
            && java.util.Set.of("Buchberger", "GroebnerWalk").contains(method.toString()))) {
          // The value of the option Method -> `1` should be Automatic, "Buchberger" or
          // "GroebnerWalk".
          return Errors.printOptionValue(S.GroebnerBasis, "gmeth2", S.Method, method, engine);
        }
        // a single variable needs no list of its own
        IAST vars = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
        if (vars.size() <= 1) {
          return F.NIL;
        }
        if (!vars.forAll(x -> x.isSymbol())) {
          return kernelVariables(ast, argSize, options, engine);
        }
        // equations are the polynomials of their difference
        IASTAppendable polys = F.ListAlloc(ast.arg1().argSize());
        for (int i = 1; i <= ((IAST) ast.arg1()).argSize(); i++) {
          IExpr poly = ((IAST) ast.arg1()).get(i);
          polys.append(poly.isEqual() ? F.Subtract(poly.first(), poly.second()) : poly);
        }
        if (polys.argSize() == 0) {
          // the ideal generated by nothing is the zero ideal, whose basis is empty
          return F.CEmptyList;
        }

        TermOrder termOrder = GroebnerBasisJAS.termOrder(options[0], TermOrderByName.Lexicographic);
        if (termOrder == null) {
          return F.NIL;
        }

        if (options[2] == S.Integers) {
          // Z is not a field, so the basis is the strong one, which carries the extra generators
          // whose leading coefficients are not units
          return GroebnerBasisJAS.integerBasis(polys, vars, termOrder);
        }

        IExpr eliminated = argSize >= 3 ? ast.arg3() : F.NIL;
        IAST elimVars = F.NIL;
        if (eliminated.isPresent()) {
          elimVars = eliminated.isList() ? (IAST) eliminated : F.list(eliminated);
          if (elimVars.size() <= 1 || !elimVars.forAll(x -> x.isSymbol())) {
            return F.NIL;
          }
        }

        if (options[2] != S.RationalFunctions) {
          IExpr parametric = parametersAsVariables(ast, argSize, options, engine, polys, vars,
              elimVars.isPresent() ? elimVars : F.CEmptyList);
          if (parametric != null) {
            return parametric;
          }
        }
        java.util.Comparator<IInteger[]> monomialOrder = monomialOrder(termOrder.getEvord());
        if (monomialOrder != null && elimVars.isNIL()) {
          IExpr linear = linearSubstitution(ast, argSize, options, engine, polys, vars,
              termOrder.getEvord() == TermOrderByName.Lexicographic.getEvord(), monomialOrder);
          if (linear != null) {
            return linear;
          }
        }
        if (termOrder.getEvord() == TermOrderByName.Lexicographic.getEvord()) {
          IExpr substituted = powerSubstitution(ast, argSize, options, engine, polys, vars,
              elimVars.isPresent() ? elimVars : F.CEmptyList);
          if (substituted != null) {
            return substituted;
          }
        }

        // a function of the variables, like Sin(y), is a coefficient of the polynomial, as a
        // parameter is: it is computed with as a symbol of its own
        IASTAppendable allVariables = F.ListAlloc(vars.argSize() + 2);
        allVariables.appendArgs(vars);
        if (elimVars.isPresent()) {
          allVariables.appendArgs(elimVars);
        }
        java.util.Map<IExpr, IExpr> kernels = new java.util.HashMap<IExpr, IExpr>();
        IASTAppendable generalized = F.ListAlloc(polys.argSize());
        for (IExpr poly : polys) {
          IExpr polynomial = coefficientKernels(F.evalExpandAll(poly), allVariables, kernels);
          if (polynomial.isNIL()) {
            // a variable under a root or in a denominator: no polynomial
            return F.NIL;
          }
          generalized.append(polynomial);
        }
        if (!kernels.isEmpty()) {
          final IAST eliminatedVariables = elimVars;
          if (eliminatedVariables.isPresent() && !kernels.keySet().stream()
              .allMatch(k -> eliminatedVariables.forAll(v -> k.isFree(v, true)))) {
            // a function of an eliminated variable as a coefficient would keep that variable in
            // the elimination ideal, and lose its relation to the others
            return F.NIL;
          }
          IASTMutable call = ast.copy();
          call.set(1, generalized);
          IExpr basis = evaluate(call, argSize, options, engine, call);
          if (basis.isNIL()) {
            return F.NIL;
          }
          java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
          kernels.forEach((kernel, symbol) -> back.put(symbol, kernel));
          return engine.evaluate(F.subst(basis, back));
        }

        IExpr modulus = options[1];
        if (!modulus.isZero()) {
          // Modulus->0 is the documented way of asking for the rational computation
          if (!modulus.isInteger() || ((IInteger) modulus).abs().isOne()) {
            // The value of the option `1` should be a prime number or zero.
            return Errors.printOptionValue(S.GroebnerBasis, "modp", S.Modulus, modulus, engine);
          }
          // a negative modulus stands for its absolute value. Z/nZ for a composite n is no field,
          // but the basis is computed as long as every leading coefficient on the way is a unit.
          IInteger m = ((IInteger) modulus).abs();
          IExpr noInverse = denominatorDivisibleBy(polys, m);
          if (noInverse.isPresent()) {
            // `1` is not valid modulo `2`.
            return Errors.printMessage(S.GroebnerBasis, "nmod", F.list(noInverse, m), engine);
          }
          if (elimVars.isPresent()) {
            return GroebnerBasisJAS.modularEliminationBasis(polys, vars, elimVars, termOrder, m);
          }
          return GroebnerBasisJAS.modularBasis(polys, vars, termOrder, m);
        }

        if (elimVars.isPresent()) {
          return GroebnerBasisJAS.eliminationBasis(polys, vars, elimVars, termOrder);
        }

        return GroebnerBasisJAS.basis(polys, vars, termOrder);
      }
      return F.NIL;
    }

    /**
     * With a coefficient domain other than <code>RationalFunctions</code> the symbols which are
     * not variables are variables too, ranked below the given ones, so that the basis holds the
     * relations among them: <code>GroebnerBasis({a^3-y, y-1}, {y})</code> is
     * <code>{-1+a^3,-1+y}</code>. A part free of the variables which is no polynomial in such
     * symbols, like <code>Sqrt(a)</code> or <code>Sin(a)</code>, is a variable of its own, ranked
     * between them; a power <code>b^(p/q)</code> brings its relation <code>s^q==b^p</code> along.
     *
     * @return <code>null</code> if there are no such symbols or parts, else the basis, or
     *         {@link F#NIL} if there is none
     */
    private IExpr parametersAsVariables(IAST ast, int argSize, IExpr[] options,
        EvalEngine engine, IAST polys, IAST vars, IAST elimVars) {
      IASTAppendable allVariables = F.ListAlloc(vars.argSize() + elimVars.argSize());
      allVariables.appendArgs(vars);
      allVariables.appendArgs(elimVars);
      java.util.Map<IExpr, ISymbol> kernels = new java.util.LinkedHashMap<IExpr, ISymbol>();
      IASTAppendable generators = F.ListAlloc(polys.argSize());
      IASTAppendable relations = F.ListAlloc();
      for (IExpr poly : polys) {
        generators.append(
            parameterKernels(F.evalExpandAll(poly), allVariables, kernels, relations, engine));
      }
      generators.appendArgs(relations);
      java.util.Set<IExpr> dummies = new java.util.HashSet<IExpr>(kernels.values());
      IAST symbols = new VariablesSet(generators).getVarList();
      IASTAppendable parameters = F.ListAlloc(symbols.argSize());
      for (IExpr symbol : symbols) {
        if (allVariables.indexOf(symbol) <= 0 && !dummies.contains(symbol)) {
          parameters.append(symbol);
        }
      }
      if (kernels.isEmpty() && parameters.argSize() == 0) {
        return null;
      }
      IASTAppendable newVariables =
          F.ListAlloc(vars.argSize() + kernels.size() + parameters.argSize());
      newVariables.appendArgs(vars);
      appendRankedParameters(newVariables, kernels, parameters);
      IASTMutable call = ast.copy();
      call.set(1, generators);
      call.set(2, newVariables);
      IExpr basis = evaluate(call, argSize, options, engine, call);
      if (basis.isNIL() || kernels.isEmpty()) {
        return basis;
      }
      java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
      kernels.forEach((kernel, symbol) -> back.put(symbol, kernel));
      IExpr result = engine.evaluate(F.subst(basis, back));
      if (result.isList()) {
        // a relation like s^2-b of s=Sqrt(b) is 0 once s is replaced by its value
        return ((IAST) result).select(x -> !x.isZero());
      }
      return result;
    }

    /**
     * Append the parameters and the symbols of the parts free of the variables in their ranking:
     * the parameters in their order, each one below the parts which contain it, so that
     * <code>Sqrt(a)</code> comes just above <code>a</code>. A part which contains several parameters
     * belongs to the first of them.
     */
    private static void appendRankedParameters(IASTAppendable newVariables,
        java.util.Map<IExpr, ISymbol> kernels, IAST parameters) {
      java.util.TreeMap<IExpr, java.util.List<ISymbol>> groups =
          new java.util.TreeMap<IExpr, java.util.List<ISymbol>>();
      java.util.List<ISymbol> ungrouped = new java.util.ArrayList<ISymbol>();
      kernels.forEach((kernel, symbol) -> {
        IAST symbols = new VariablesSet(kernel).getVarList();
        if (symbols.argSize() == 0) {
          ungrouped.add(symbol);
        } else {
          groups.computeIfAbsent(symbols.arg1(), k -> new java.util.ArrayList<ISymbol>())
              .add(symbol);
        }
      });
      for (IExpr parameter : parameters) {
        groups.computeIfAbsent(parameter, k -> new java.util.ArrayList<ISymbol>());
      }
      ungrouped.forEach(newVariables::append);
      java.util.Set<IExpr> parameterSet = new java.util.HashSet<IExpr>();
      parameters.forEach(parameterSet::add);
      groups.forEach((base, members) -> {
        members.forEach(newVariables::append);
        if (parameterSet.contains(base)) {
          newVariables.append(base);
        }
      });
    }

    /**
     * The expression with every part free of the variables which is no polynomial in symbols,
     * <code>Sqrt(a)</code>, <code>1/a</code> or <code>Sin(a)</code>, replaced by a symbol of its
     * own; for a rational power <code>b^(p/q)</code> its relation to <code>b</code> is added to
     * <code>relations</code>. Parts with a variable stay as they are.
     */
    private static IExpr parameterKernels(IExpr expr, IAST variables,
        java.util.Map<IExpr, ISymbol> kernels, IASTAppendable relations, EvalEngine engine) {
      if (expr.isNumber() || expr.isSymbol()) {
        return expr;
      }
      if (expr.isPlus() || expr.isTimes()) {
        IASTAppendable result = ((IAST) expr).copyHead();
        for (IExpr arg : (IAST) expr) {
          result.append(parameterKernels(arg, variables, kernels, relations, engine));
        }
        return result;
      }
      boolean free = variables.forAll(v -> expr.isFree(v, true));
      if (!free || expr.isNumericFunction(true)) {
        // a function of a variable is left to the kernels of the variables, a number stays
        if (expr.isPower() && expr.exponent().isInteger() && !expr.exponent().isNegative()) {
          return F.Power(parameterKernels(expr.base(), variables, kernels, relations, engine),
              expr.exponent());
        }
        return expr;
      }
      if (expr.isPower()) {
        IExpr exponent = expr.exponent();
        if (exponent.isInteger() && !exponent.isNegative()) {
          return F.Power(parameterKernels(expr.base(), variables, kernels, relations, engine),
              exponent);
        }
        if (exponent.isRational()) {
          ISymbol kernel = kernels.get(expr);
          if (kernel == null) {
            kernel = F.Dummy();
            kernels.put(expr, kernel);
            // s = b^(p/q) satisfies s^q == b^p, or s^q*b^(-p) == 1 for a negative p
            IExpr base = parameterKernels(expr.base(), variables, kernels, relations, engine);
            IInteger p = ((IRational) exponent).numerator();
            IInteger q = ((IRational) exponent).denominator();
            relations.append(p.isNegative()
                ? F.Subtract(F.Times(F.Power(kernel, q), F.Power(base, p.negate())), F.C1)
                : F.Subtract(F.Power(kernel, q), F.Power(base, p)));
          }
          return kernel;
        }
      }
      return kernels.computeIfAbsent(expr, kernel -> F.Dummy());
    }

    /**
     * The orders a {@link #linearSubstitution} is done in, as comparators of exponent vectors.
     *
     * @return <code>null</code> for another order
     */
    private static java.util.Comparator<IInteger[]> monomialOrder(int evord) {
      if (evord == TermOrderByName.Lexicographic.getEvord()) {
        return GroebnerBasis::compareLex;
      }
      if (evord == TermOrderByName.DegreeLexicographic.getEvord()) {
        return (a, b) -> {
          int c = totalDegree(a).compareTo(totalDegree(b));
          return c != 0 ? c : compareLex(a, b);
        };
      }
      if (evord == TermOrderByName.DegreeReverseLexicographic.getEvord()) {
        return (a, b) -> {
          int c = totalDegree(a).compareTo(totalDegree(b));
          for (int i = a.length - 1; c == 0 && i >= 0; i--) {
            // the smaller exponent of the last variable is the larger monomial
            c = b[i].compareTo(a[i]);
          }
          return c;
        };
      }
      return null;
    }

    private static IInteger totalDegree(IInteger[] exponents) {
      IInteger sum = F.C0;
      for (IInteger exponent : exponents) {
        sum = sum.add(exponent);
      }
      return sum;
    }

    /**
     * A generator <code>c*x+h</code> with a unit <code>c</code> and a polynomial <code>h</code> in
     * the variables ranked below <code>x</code> in the lexicographic order, or a number
     * <code>h</code> in the graded orders, lets <code>x</code> be replaced by <code>-h/c</code> in
     * the other generators. Their basis <code>B</code>, together with <code>c*x+h</code>, is the
     * basis when no term of <code>h</code> is divisible by a leading monomial of <code>B</code>:
     * the leading monomial <code>x</code> is coprime to those of <code>B</code>. This is done when
     * an exponent is above <code>2^16</code>, where reducing by <code>c*x+h</code> one degree at a
     * time takes too long, as in <code>{x^(2^62)*y^(2^62)-1, x-y}</code>. A value
     * <code>-h/c</code> which is no monomial with the coefficient 1 or -1, like <code>2*y</code> or
     * <code>y+1</code>, is substituted only into a degree of at most 256; with a degree of
     * <code>x</code> beyond the <code>int</code> range the call stays unevaluated. With a modulus a
     * number <code>-h/c</code> is substituted into every degree, its powers taken modulo the
     * modulus.
     *
     * @param lex whether the order is the lexicographic one
     * @param monomialOrder the order of the exponent vectors
     * @return <code>null</code> if this doesn't apply, else the basis, or {@link F#NIL} if there
     *         is none
     */
    @AllowNIL
    private IExpr linearSubstitution(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST polys, IAST vars, boolean lex, java.util.Comparator<IInteger[]> monomialOrder) {
      IASTAppendable expanded = F.ListAlloc(polys.argSize());
      boolean large = false;
      for (IExpr poly : polys) {
        IExpr p = F.evalExpandAll(poly);
        if (!p.isPolynomial(vars)) {
          return null;
        }
        large |= hasLargeExponent(p);
        expanded.append(p);
      }
      if (!large) {
        return null;
      }
      boolean modular = !options[1].isZero();
      final IInteger modulus = modular && options[1].isInteger() ? ((IInteger) options[1]).abs()
          : null;
      if (modular && modulus == null) {
        return null;
      }
      for (int i = 1; i <= vars.argSize(); i++) {
        final IExpr x = vars.get(i);
        final int rank = i;
        for (int j = 1; j <= expanded.argSize(); j++) {
          IExpr g = expanded.get(j);
          IRational c = F.C0;
          IASTAppendable rest = F.PlusAlloc(4);
          for (IExpr term : g.isPlus() ? (IAST) g : F.list(g)) {
            if (term.equals(x)) {
              c = c.add(F.C1);
            } else if (term.isTimes() && term.argSize() == 2 && term.first().isRational()
                && term.second().equals(x)) {
              c = c.add((IRational) term.first());
            } else {
              rest.append(term);
            }
          }
          if (c.isZero() || (modular && !c.isOne() && !c.isMinusOne())) {
            continue;
          }
          IExpr h = rest.oneIdentity0();
          boolean lower = true;
          // in a graded order x leads c*x+h for a number h only
          for (int k = 1; k <= (lex ? i : vars.argSize()); k++) {
            lower &= h.isFree(vars.get(k), true);
          }
          final int index = j;
          if (!lower || !expanded.exists((p, k) -> k != index && !p.isFree(x, true))) {
            continue;
          }
          IExpr value = engine.evaluate(F.Times(F.Negate(h), c.inverse()));
          // with a modulus the powers of a number are taken modulo it
          final boolean powerMod = modulus != null && value.isRational();
          if (powerMod && ((IRational) value).denominator().mod(modulus).isZero()) {
            continue;
          }
          if (!isUnitMonomial(value) && !powerMod
              && !expanded.forAll((p, k) -> k == index || degreeAtMost(p, vars, rank, 256))) {
            // the power of a sum, or of a coefficient like 2, would grow with the degree of x
            if (!expanded.forAll(
                (p, k) -> k == index || degreeAtMost(p, vars, rank, Integer.MAX_VALUE))) {
              // a reduction by c*x+h would take one step for each degree of x as well
              return F.NIL;
            }
            continue;
          }
          IASTAppendable others = F.ListAlloc(expanded.argSize());
          for (int k = 1; k <= expanded.argSize(); k++) {
            if (k != j) {
              IExpr p = expanded.get(k);
              IExpr q = F.evalExpandAll(p.replaceAll(e -> {
                if (e.equals(x)) {
                  return value;
                }
                if (powerMod && e.isPower() && e.base().equals(x) && e.exponent().isInteger()
                    && e.exponent().isPositive()) {
                  IRational r = (IRational) value;
                  return F.Times(F.PowerMod(r.numerator(), e.exponent(), modulus),
                      F.PowerMod(r.denominator(), e.exponent().negate(), modulus));
                }
                return F.NIL;
              }).orElse(p));
              if (!q.isZero()) {
                others.append(q);
              }
            }
          }
          IExpr basis = F.CEmptyList;
          if (others.argSize() > 0) {
            IASTMutable call = ast.copy();
            call.set(1, others);
            basis = evaluate(call, argSize, options, engine, call);
          }
          if (!basis.isList()) {
            return basis.isNIL() ? F.NIL : null;
          }
          if (basis.argSize() == 1 && basis.first().isOne()) {
            return basis;
          }
          java.util.List<IInteger[]> leads = new java.util.ArrayList<IInteger[]>();
          for (IExpr b : (IAST) basis) {
            IInteger[] lead = leadExponents(b, vars, monomialOrder);
            if (lead == null) {
              return null;
            }
            leads.add(lead);
          }
          for (IExpr term : h.isPlus() ? (IAST) h : F.list(h)) {
            IInteger[] exponents = monomialExponents(term, vars);
            if (exponents == null || leads.stream().anyMatch(l -> divides(l, exponents))) {
              // h isn't reduced: left to the computation of the whole basis
              return null;
            }
          }
          IASTMutable call = ast.copy();
          call.set(1, F.list(g));
          IExpr generator = evaluate(call, argSize, options, engine, call);
          if (!generator.isList()) {
            return F.NIL;
          }
          java.util.List<IExpr> elements = new java.util.ArrayList<IExpr>();
          for (IExpr element : (IAST) basis) {
            elements.add(element);
          }
          for (IExpr element : (IAST) generator) {
            elements.add(element);
          }
          java.util.Map<IExpr, IInteger[]> leadOf = new java.util.HashMap<IExpr, IInteger[]>();
          for (IExpr element : elements) {
            IInteger[] lead = leadExponents(element, vars, monomialOrder);
            if (lead == null) {
              return null;
            }
            leadOf.put(element, lead);
          }
          elements.sort((a, b) -> monomialOrder.compare(leadOf.get(a), leadOf.get(b)));
          return F.List(elements.toArray(new IExpr[0]));
        }
      }
      return null;
    }

    /** Whether <code>value</code> is <code>0</code>, or a monomial with the coefficient 1 or -1. */
    private static boolean isUnitMonomial(IExpr value) {
      if (value.isPlus()) {
        return false;
      }
      if (value.isNumber()) {
        return value.isZero() || value.isOne() || value.isMinusOne();
      }
      for (IExpr factor : value.isTimes() ? (IAST) value : F.list(value)) {
        if (factor.isNumber() ? !factor.isOne() && !factor.isMinusOne()
            : factor.isPlus() || (factor.isPower() && factor.base().isPlus())) {
          // a coefficient like 2 or 1+a, whose power would be computed
          return false;
        }
      }
      return true;
    }

    /** Whether the degree of the polynomial in the variable <code>vars[i]</code> is at most n. */
    private static boolean degreeAtMost(IExpr poly, IAST vars, int i, int n) {
      IInteger bound = F.ZZ(n);
      for (IExpr term : poly.isPlus() ? (IAST) poly : F.list(poly)) {
        IInteger[] exponents = monomialExponents(term, vars);
        if (exponents == null || exponents[i - 1].isGT(bound)) {
          return false;
        }
      }
      return true;
    }

    /** Whether an integer exponent is above <code>2^16</code>. */
    private static boolean hasLargeExponent(IExpr expr) {
      if (expr.isPower() && expr.exponent().isInteger()
          && ((IInteger) expr.exponent()).bitLength() > 16) {
        return true;
      }
      return expr.isAST() && ((IAST) expr).exists(arg -> hasLargeExponent(arg));
    }

    /**
     * The exponents of the variables in the monomial <code>term</code>, whose other factors are
     * coefficients free of them, or <code>null</code> if it is no such monomial.
     */
    private static IInteger[] monomialExponents(IExpr term, IAST vars) {
      IInteger[] exponents = new IInteger[vars.argSize()];
      java.util.Arrays.fill(exponents, F.C0);
      for (IExpr factor : term.isTimes() ? (IAST) term : F.list(term)) {
        IExpr base = factor;
        IInteger n = F.C1;
        if (factor.isPower() && factor.exponent().isInteger()
            && factor.exponent().isPositive()) {
          base = factor.base();
          n = (IInteger) factor.exponent();
        }
        int i = vars.indexOf(base);
        if (i > 0) {
          exponents[i - 1] = exponents[i - 1].add(n);
        } else if (!vars.forAll(v -> factor.isFree(v, true))) {
          return null;
        }
      }
      return exponents;
    }

    /** The exponents of the leading monomial in the order, or <code>null</code>. */
    private static IInteger[] leadExponents(IExpr poly, IAST vars,
        java.util.Comparator<IInteger[]> monomialOrder) {
      IInteger[] lead = null;
      for (IExpr term : poly.isPlus() ? (IAST) poly : F.list(poly)) {
        IInteger[] exponents = monomialExponents(term, vars);
        if (exponents == null) {
          return null;
        }
        if (lead == null || monomialOrder.compare(exponents, lead) > 0) {
          lead = exponents;
        }
      }
      return lead;
    }

    private static int compareLex(IInteger[] a, IInteger[] b) {
      for (int i = 0; i < a.length; i++) {
        int c = a[i].compareTo(b[i]);
        if (c != 0) {
          return c;
        }
      }
      return 0;
    }

    private static boolean divides(IInteger[] divisor, IInteger[] exponents) {
      for (int i = 0; i < divisor.length; i++) {
        if (divisor[i].isGT(exponents[i])) {
          return false;
        }
      }
      return true;
    }

    /**
     * In the lexicographic order a symbol whose exponents have the greatest common divisor
     * <code>g&gt;1</code> may be replaced by a symbol <code>t</code> standing for its power
     * <code>g</code>: the monomials keep their order. This is done when an exponent doesn't fit a
     * <code>long</code>, as in <code>{a^(10^30)-y, a^(2*10^30)-1}</code>.
     *
     * @return <code>null</code> if no exponent is that large or no symbol can be replaced, else the
     *         basis, or {@link F#NIL} if there is none
     */
    private IExpr powerSubstitution(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST polys, IAST vars, IAST elimVars) {
      java.util.Map<IExpr, IInteger> divisors = new java.util.HashMap<IExpr, IInteger>();
      java.util.Set<IExpr> large = new java.util.HashSet<IExpr>();
      IASTAppendable expanded = F.ListAlloc(polys.argSize());
      for (IExpr poly : polys) {
        IExpr p = F.evalExpandAll(poly);
        expanded.append(p);
        exponentDivisors(p, divisors, large);
      }
      if (large.isEmpty()) {
        return null;
      }
      java.util.Map<IExpr, IExpr> toPowers = new java.util.HashMap<IExpr, IExpr>();
      java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
      for (IExpr symbol : large) {
        IInteger g = divisors.get(symbol);
        if (g == null || g.isOne() || (vars.indexOf(symbol) <= 0 && elimVars.indexOf(symbol) <= 0)) {
          continue;
        }
        ISymbol t = F.Dummy();
        toPowers.put(symbol, t);
        back.put(t, F.Power(symbol, g));
      }
      if (toPowers.isEmpty()) {
        return null;
      }
      IASTAppendable generators = F.ListAlloc(expanded.argSize());
      for (IExpr p : expanded) {
        generators.append(replacePowers(p, toPowers, divisors));
      }
      IASTMutable call = ast.copy();
      call.set(1, generators);
      call.set(2, vars.map(v -> toPowers.getOrDefault(v, v), 1));
      if (argSize >= 3 && elimVars.argSize() > 0) {
        call.set(3, elimVars.map(v -> toPowers.getOrDefault(v, v), 1));
      }
      IExpr basis = evaluate(call, argSize, options, engine, call);
      if (basis.isNIL()) {
        return basis;
      }
      return engine.evaluate(F.subst(basis, back));
    }

    /**
     * Collect, for every symbol of the expanded polynomial, the greatest common divisor of its
     * exponents, and the symbols with an exponent beyond the <code>long</code> range.
     */
    private static void exponentDivisors(IExpr expr, java.util.Map<IExpr, IInteger> divisors,
        java.util.Set<IExpr> large) {
      if (expr.isSymbol()) {
        divisors.put(expr, F.C1);
      } else if (expr.isPower() && expr.base().isSymbol() && expr.exponent().isInteger()
          && expr.exponent().isPositive()) {
        IInteger n = (IInteger) expr.exponent();
        divisors.merge(expr.base(), n, (a, b) -> a.gcd(b));
        if (n.toLongDefault() == Config.INVALID_LONG) {
          large.add(expr.base());
        }
      } else if (expr.isAST()) {
        for (IExpr arg : (IAST) expr) {
          exponentDivisors(arg, divisors, large);
        }
      }
    }

    private static IExpr replacePowers(IExpr expr, java.util.Map<IExpr, IExpr> toPowers,
        java.util.Map<IExpr, IInteger> divisors) {
      if (expr.isSymbol()) {
        // the divisor of a symbol which occurs to the first power is 1: it isn't replaced
        return expr;
      }
      if (expr.isPower() && expr.base().isSymbol() && toPowers.containsKey(expr.base())
          && expr.exponent().isInteger()) {
        IInteger g = divisors.get(expr.base());
        return F.Power(toPowers.get(expr.base()), ((IInteger) expr.exponent()).div(g));
      }
      if (expr.isAST()) {
        return ((IAST) expr).map(arg -> replacePowers(arg, toPowers, divisors), 1);
      }
      return expr;
    }

    /**
     * The first rational coefficient whose denominator has no inverse modulo <code>m</code>, or
     * {@link F#NIL} if there is none. Such a coefficient has no value in <code>Z/mZ</code>, so the
     * ideal has no basis there.
     */
    @AllowNIL
    private static IExpr denominatorDivisibleBy(IAST polys, IInteger m) {
      return JASModular.fractionWithoutInverse(polys, m);
    }

    /**
     * The polynomial with every function of the variables in it, like <code>Sin(y)</code>,
     * replaced by a symbol of its own, which <code>kernels</code> remembers.
     *
     * @return {@link F#NIL} if a variable is under a root or in a denominator, where the
     *         expression is no polynomial in it
     */
    @AllowNIL
    private static IExpr coefficientKernels(IExpr expr, IAST variables,
        java.util.Map<IExpr, IExpr> kernels) {
      if (variables.indexOf(expr) > 0 || variables.forAll(v -> expr.isFree(v, true))) {
        return expr;
      }
      if (expr.isPlus() || expr.isTimes()) {
        IASTAppendable result = ((IAST) expr).copyHead();
        for (IExpr arg : (IAST) expr) {
          IExpr part = coefficientKernels(arg, variables, kernels);
          if (part.isNIL()) {
            return F.NIL;
          }
          result.append(part);
        }
        return result;
      }
      if (expr.isPower()) {
        if (variables.forAll(v -> expr.base().isFree(v, true))) {
          // E^x or 2^x: a function of the variables in the exponent
          return kernels.computeIfAbsent(expr, kernel -> F.Dummy());
        }
        if (!expr.exponent().isInteger() || expr.exponent().isNegative()) {
          return F.NIL;
        }
        IExpr base = coefficientKernels(expr.base(), variables, kernels);
        return base.isNIL() ? F.NIL : F.Power(base, expr.exponent());
      }
      if (expr.isAST()) {
        return kernels.computeIfAbsent(expr, kernel -> F.Dummy());
      }
      return F.NIL;
    }

    /**
     * A basis in indeterminates which are not symbols - <code>{f(x), g(y)}</code> - computed in
     * fresh symbols standing for them, and given back in the indeterminates again. The polynomial
     * code only knows symbols as variables; <code>PolynomialReduce</code> accepts such kernels, and
     * the two should agree on what an indeterminate is.
     */
    private @AllowNIL IExpr kernelVariables(IAST ast, int argSize, IExpr[] options, EvalEngine engine) {
      IAST vars = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
      IAST eliminated =
          argSize >= 3 ? (ast.arg3().isList() ? (IAST) ast.arg3() : F.list(ast.arg3()))
              : F.CEmptyList;
      java.util.Map<IExpr, IExpr> toSymbols = new java.util.HashMap<IExpr, IExpr>();
      java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
      for (IAST list : new IAST[] {vars, eliminated}) {
        for (int i = 1; i < list.size(); i++) {
          IExpr variable = list.get(i);
          if (variable.isSymbol() || toSymbols.containsKey(variable)) {
            continue;
          }
          if (!variable.isAST() || !variable.isVariable() || variable.isNumericFunction()) {
            return F.NIL;
          }
          ISymbol dummy = F.Dummy();
          toSymbols.put(variable, dummy);
          back.put(dummy, variable);
        }
      }
      IASTMutable call = ast.copy();
      for (int i = 1; i <= argSize; i++) {
        call.set(i, F.subst(ast.get(i), toSymbols));
      }
      if (!call.arg2().isList() ? !call.arg2().isSymbol()
          : !((IAST) call.arg2()).forAll(x -> x.isSymbol())) {
        // a kernel nested inside another, f(g(x)) beside g(x), cannot be renamed on its own
        return F.NIL;
      }
      IExpr basis = evaluate(call, argSize, options, engine, call);
      if (basis.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.subst(basis, back));
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      IBuiltInSymbol[] optionKeys =
          new IBuiltInSymbol[] {S.MonomialOrder, S.Modulus, S.CoefficientDomain, S.Method};
      IExpr[] optionValues =
          new IExpr[] {S.Lexicographic, F.C0, S.Automatic, S.Automatic};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <pre>
   * HermiteH(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Hermite polynomial <code>H_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Hermite_polynomials">Wikipedia - Hermite
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; HermiteH(8, x)
   * 1680-13440*x^2+13440*x^4-3584*x^6+256*x^8
   *
   * &gt;&gt; HermiteH(3, 1 + I)
   * -28+I*4
   * </pre>
   */
  private static final class HermiteH extends AbstractFunctionEvaluator implements IFunctionExpand {

    private static IExpr hermiteHZero(IExpr n) {
      // https://functions.wolfram.com/Polynomials/HermiteH/03/01/01/0001/
      // (2^n * Sqrt(Pi))/Gamma((1 - n)/2)
      return F.Times(F.Power(F.C2, n), F.CSqrtPi,
          F.Power(F.Gamma(F.Times(F.C1D2, F.Subtract(F.C1, n))), F.CN1));
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 2) && ast.arg1().isRealResult() && ast.arg2().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr z = ast.arg2();
      if (z.isZero()) {
        if (n.isInteger() && n.isPositive() && ((IInteger) n).isOdd()) {
          // an odd polynomial
          return F.C0;
        }
        if (n.isInteger() && ((IInteger) n).isEven() && n.isPositive()
            && ((IInteger) n).bitLength() > 20) {
          // (-1)^(n/2)*n!/(n/2)! has millions of digits
          return F.NIL;
        }
        return hermiteHZero(n);
      }
      int degree = n.toIntDefault();
      if (degree >= 1 && z.isInexactNumber()) {
        return inexactRecurrence(degree, z, 2, true);
      }
      if (degree >= 0) {
        return PolynomialsUtils.createHermitePolynomial(degree, z);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      int ni = n.toIntDefault();
      if (F.isPresent(ni) && ni < 0) {
        IExpr z = ast.arg2();

        // HypergeometricU(a,b,z):
        // https://functions.wolfram.com/HypergeometricFunctions/HypergeometricU/26/01/01/
        IRational a = F.QQ(-ni, 2);
        IRational b = F.C1D2;
        // take the branch for z>=0
        ISymbol zDummy = F.Dummy("z$", F.GreaterEqual(F.Slot1, F.C0));
        IExpr x = zDummy.sqr();
        // Hypergeometric1F1(a,b,x)/(Gamma(1+a-b)*Gamma(b))
        IExpr term1 =
            F.Times(F.Power(F.Times(F.Gamma(F.Plus(F.C1, a, F.Negate(b))), F.Gamma(b)), F.CN1),
                F.Hypergeometric1F1(a, b, x));

        // x^(1-b)*Hypergeometric1F1(1+a-b,2-b,x)/(Gamma(a)*Gamma(2-b))
        IExpr term2 = F.Times(F.Power(x, F.Subtract(F.C1, b)),
            F.Power(F.Times(F.Gamma(a), F.Gamma(F.Subtract(F.C2, b))), F.CN1),
            F.Hypergeometric1F1(F.Plus(F.C1, a, F.Negate(b)), F.Subtract(F.C2, b), x));

        // Pi/Sin(Pi*b)*(term1-term2)
        IExpr hyperGeometricU =
            F.Times(F.Pi, F.Power(F.Sin(F.Times(F.Pi, b)), F.CN1), F.Subtract(term1, term2));

        // HermiteH(n,z): https://functions.wolfram.com/Polynomials/HermiteH/26/01/04/0001/
        // 2^n*u
        IExpr result =
            engine.evaluate(F.FunctionExpand(F.Times(F.Power(F.C2, n), hyperGeometricU)));

        // back substitution zDummy->z
        result = F.subst(result, zDummy, z);
        return result;
      }
      return F.NIL;
    }

    /**
     * Smallest argument answered by the large argument expansion. Below it the library routine is
     * quick, above it its confluent hypergeometric series has to carry <code>E^(z^2)</code> in its
     * working precision: 350 ms at 10, seconds at 100, and never at 1009. The two overlap, and
     * {@link ApcomplexAsymptoticMath#hermiteH} declines anything its own error estimate cannot answer for.
     */
    private static final double MIN_ASYMPTOTIC_HERMITEH_ARGUMENT = 5.0;

    /**
     * <code>HermiteH(nu, z)</code> for an argument large enough that the series the library routine
     * uses is not the way to reach it, or {@link F#NIL} to leave it to that routine.
     */
    private static @AllowNIL IExpr hermiteHLargeArgument(IInexactNumber n, IInexactNumber z) {
      double argument = z.isReal() ? z.evalf() : z.evalfc().norm();
      if (!Double.isFinite(argument) || argument < MIN_ASYMPTOTIC_HERMITEH_ARGUMENT) {
        return F.NIL;
      }
      return WorkingPrecision.evaluate(n, z, true,
          (nu, x, precision) -> ApcomplexAsymptoticMath.hermiteH(nu, x));
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.isAST2()) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber z = (IInexactNumber) ast.arg2();
        IExpr largeArgument = hermiteHLargeArgument(n, z);
        if (largeArgument.isPresent()) {
          return largeArgument;
        }
        int degree = inexactIntegerDegree(ast);
        if (degree >= 1) {
          return inexactRecurrence(degree, z, 2, true);
        }
        return n.hermiteH(z);
        // if (z.isZero()) {
        // IExpr hermiteH = hermiteHZero(n);
        // return engine.evaluate(hermiteH);
        // }
        // // https://functions.wolfram.com/Polynomials/HermiteH/26/01/02/0001/
        // //
        // 2^n*Sqrt(Pi)*((-2*z*Hypergeometric1F1(1/2*(1-n),3/2,z^2))/Gamma((-1)*1/2*n)+Hypergeometric1F1((-1)*1/2*n,1/2,z^2)/Gamma(1/2*(1-n)))
        // IExpr v1 = F.Times(F.C1D2, F.Subtract(F.C1, n));
        // IExpr v2 = F.Times(F.CN1, F.C1D2, n);
        // IExpr v3 = F.Sqr(z);
        // IAST hermiteH = F.Times(F.Power(F.C2, n), F.CSqrtPi,
        // F.Plus(
        // F.Times(F.CN2, z, F.Power(F.Gamma(v2), F.CN1),
        // F.Hypergeometric1F1(v1, F.QQ(3L, 2L), v3)),
        // F.Times(F.Power(F.Gamma(v1), F.CN1), F.Hypergeometric1F1(v2, F.C1D2, v3))));
        // return engine.evaluate(hermiteH);
      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION, Attribute.LISTABLE);
      super.setUp(newSymbol);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.ChebyshevT.setEvaluator(new ChebyshevT());
      S.ChebyshevU.setEvaluator(new ChebyshevU());
      S.Coefficient.setEvaluator(new Coefficient());
      S.CoefficientArrays.setEvaluator(new CoefficientArrays());
      S.CoefficientList.setEvaluator(new CoefficientList());
      S.CoefficientRules.setEvaluator(new CoefficientRules());
      S.Cyclotomic.setEvaluator(new Cyclotomic());
      S.Discriminant.setEvaluator(new Discriminant());
      S.Exponent.setEvaluator(new Exponent());
      S.FromCoefficientRules.setEvaluator(new FromCoefficientRules());
      S.GroebnerBasis.setEvaluator(new GroebnerBasis());
      S.HermiteH.setEvaluator(new HermiteH());
      S.JacobiP.setEvaluator(new JacobiP());
      S.LaguerreL.setEvaluator(new LaguerreL());
      S.LegendreP.setEvaluator(new LegendreP());
      S.LegendreQ.setEvaluator(new LegendreQ());
      S.MonomialList.setEvaluator(new MonomialList());
      S.Resultant.setEvaluator(new Resultant());
      S.Subresultants.setEvaluator(new Subresultants());
      S.SphericalHarmonicY.setEvaluator(new SphericalHarmonicY());
      S.ZernikeR.setEvaluator(new ZernikeR());
    }
  }

  private static final class JacobiP extends AbstractFunctionEvaluator {

    /** The recurrence relation of an integer degree <code>n &gt;= 0</code>, or <code>null</code>. */
    private static ApcomplexFunction recurrence(IAST ast) {
      final int n = inexactIntegerDegree(ast);
      if (ast.argSize() != 4 || n < 0) {
        return null;
      }
      return precision -> ApcomplexOrthogonalPolynomialMath.jacobiP(n, apcomplex(ast.arg2()),
          apcomplex(ast.arg3()), apcomplex(ast.arg4()), precision);
    }


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      // }
      IExpr n = ast.arg1();
      IExpr a = ast.arg2();
      IExpr b = ast.arg3();
      IExpr z = ast.arg4();
      if (n.isZero()) {
        return F.C1;
      }
      if (a.isZero() && b.isZero()) {
        return F.LegendreP(n, z);
      }
      if (n.isFraction() && ast.isFree(x -> x.isInexactNumber(), false)) {
        IExpr m = engine.evaluate(F.Plus(n, a, b, F.C1));
        if (m.isInteger() && !m.isPositive() && !(a.isInteger() && a.isNegative())) {
          // the hypergeometric series ends: Binomial(n+a,n)*Hypergeometric2F1(-n,m,a+1,(1-z)/2)
          return F.Together(
              F.Times(F.Binomial(F.Plus(n, a), n), F.Hypergeometric2F1(n.negate(), m,
                  F.Plus(a, F.C1), F.Times(F.C1D2, F.Subtract(F.C1, z)))));
        }
      }
      // the parity holds only for an integer degree, a symbolic one may stand for 1/2
      IExpr negZ = n.isIntegerResult()
          ? AbstractFunctionEvaluator.getNormalizedNegativeExpression(z)
          : F.NIL;
      if (negZ.isPresent()) {
        // (-1)^n*JacobiP(n,b,a,z)
        return F.Times(F.Power(-1, n), F.JacobiP(n, b, a, negZ));
      }
      if (n.isInteger()) {
        return jacobiPSum((INumber) n, a, b, z, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    private IExpr jacobiP(int ni, IExpr a, IExpr b, IExpr z, final EvalEngine engine) {
      // https://functions.wolfram.com/Polynomials/JacobiP/03/01/04/0008/
      // Sum((Binomial(a+n,k)*Binomial(b+n,-k+n)*(z+1)^k)/(-1+z)^(k-n),{k,0,n})/2^n
      IInteger n = F.ZZ(ni);
      IExpr sum = F.sum(
          k -> F.Times(F.Binomial(F.Plus(a, n), k), F.Binomial(F.Plus(b, n), F.Plus(k.negate(), n)),
              F.Power(F.Plus(z, F.C1), k), F.Power(F.Plus(F.CN1, z), F.Subtract(n, k))), //
          0, ni);
      IAST jacobiP = F.Times(F.Power(F.Power(F.C2, n), F.CN1), sum);
      return engine.evaluate(jacobiP);
    }

    private @AllowNIL IExpr jacobiPSum(INumber n, IExpr a, IExpr b, IExpr z, final EvalEngine engine) {
      // https://functions.wolfram.com/Polynomials/JacobiP/03/01/04/0008/
      // Sum((Binomial(a+n,k)*Binomial(b+n,-k+n)*(z+1)^k)/(-1+z)^(k-n),{k,0,n})/2^n
      int ni = n.toIntDefault();
      if (ni >= 0) {
        if (z.isZero()) {
          // https://functions.wolfram.com/Polynomials/JacobiP/03/01/01/0001/
          // Gamma(1+a+n)/(2^n*Gamma(1+a)*n!)*Hypergeometric2F1(-b-n,-n,1+a,-1)
          IExpr v2 = F.Negate(n);
          IExpr v1 = F.Plus(F.C1, a);
          return F.Times(F.Power(F.C2, v2), F.Power(F.Factorial(n), F.CN1),
              F.Power(F.Gamma(v1), F.CN1), F.Gamma(F.Plus(n, v1)),
              F.Hypergeometric2F1(v2, F.Plus(F.Negate(b), v2), v1, F.CN1));
        }
        if (z.isOne()) {
          // https://functions.wolfram.com/Polynomials/JacobiP/03/01/01/0002/
          // Gamma(a+n+1)/(n!*Gamma(a+1))
          return F.Times(F.Power(F.Times(F.Factorial(n), F.Gamma(F.Plus(a, F.C1))), F.CN1),
              F.Gamma(F.Plus(a, n, F.C1)));
        }
        if (z.isMinusOne()) {
          // https://functions.wolfram.com/Polynomials/JacobiP/03/01/01/0003/
          // Gamma(-b)/(Gamma(-b-n)*n!)
          IExpr v1 = F.Negate(b);
          return F.Times(F.Power(F.Factorial(n), F.CN1), F.Gamma(v1),
              F.Power(F.Gamma(F.Plus(F.Negate(n), v1)), F.CN1));
        }
        return jacobiP(ni, a, b, z, engine);
      }
      if (F.isPresent(ni) && a.isInteger() && a.isPositive()) {
        if (ni == -1) {
          return jacobiP(ni, a, b, z, engine);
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
      if (ast.argSize() == 4) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber a = (IInexactNumber) ast.arg2();
        IInexactNumber b = (IInexactNumber) ast.arg3();
        IInexactNumber z = (IInexactNumber) ast.arg4();
        if (n.isMathematicalIntegerNonNegative()) {
          return jacobiPSum(n, a, b, z, engine);
        }
        return n.jacobiP(a, b, z);
        // INumber aNegate = a.negate();
        // if (!aNegate.isMathematicalIntegerNonNegative()) {
        // // https://functions.wolfram.com/Polynomials/JacobiP/26/01/02/0001/
        // // Gamma(a+n+1)/(Gamma(n+1)*Gamma(a+1))*Hypergeometric2F1(-n,a+b+n+1,a+1,1/2*(1-z))
        // IExpr v1 = F.Plus(a, F.C1);
        // IAST jacobiP = F.Times(F.Power(F.Gamma(F.Plus(F.C1, n)), F.CN1),
        // F.Power(F.Gamma(v1), F.CN1), F.Gamma(F.Plus(n, v1)), F.Hypergeometric2F1(F.Negate(n),
        // F.Plus(b, n, v1), v1, F.Times(F.C1D2, F.Subtract(F.C1, z))));
        // return engine.evaluate(jacobiP);
        // }

      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION, Attribute.LISTABLE);
      super.setUp(newSymbol);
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
   * LaguerreL(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Laguerre polynomial <code>L_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Laguerre_polynomials">Wikipedia - Laguerre
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LaguerreL(8, x)
   * 1-8*x+14*x^2-28/3*x^3+35/12*x^4-7/15*x^5+7/180*x^6-x^7/630+x^8/40320
   * </pre>
   */
  /** From this degree on a polynomial is not evaluated in the precision of its arguments. */
  private static final int EXACT_ARGUMENTS_DEGREE = 16;

  /**
   * A polynomial function of an integer degree at inexact numbers: the value of
   * {@link #exactArguments(IAST, EvalEngine)}, which is correctly rounded and whose precision
   * accounts for the digits which the polynomial cancels, and from the degree
   * {@link #EXACT_ARGUMENTS_DEGREE} on the value from the recurrence relation in the degree where
   * that would need more than the largest precision.
   *
   * @param recurrence the value at a precision, or <code>null</code> if the degree, the order or
   *        the type has no recurrence relation
   */
  static IExpr numericArguments(IAST ast, EvalEngine engine, ApcomplexFunction recurrence) {
    IExpr value = exactArguments(ast, engine);
    if (value.isPresent() || recurrence == null
        || Math.abs(inexactIntegerDegree(ast)) < EXACT_ARGUMENTS_DEGREE) {
      // a small degree: the explicit sum in the precision of the arguments
      return value;
    }
    return recurrenceValue(ast, recurrence);
  }

  /**
   * A function which is a polynomial of the integer degree <code>ast.arg1()</code>, at inexact
   * numbers. The terms of such a polynomial are larger than its value - by a factor which grows
   * exponentially with the degree - so that the sum of them in the precision of the arguments has
   * no correct digit left. It is evaluated for the rational numbers which the arguments are, and
   * that result is rounded.
   *
   * @return {@link F#NIL} for a small degree, for exact arguments and where the exact evaluation
   *         gives no number
   */
  static @AllowNIL IExpr exactArguments(IAST ast, EvalEngine engine) {
    IExpr n = ast.arg1();
    if (!n.isNumIntValue()) {
      return F.NIL;
    }
    final int degree = Math.abs(n.toIntDefault());
    if (degree < EXACT_ARGUMENTS_DEGREE || degree > Config.MAX_POLYNOMIAL_DEGREE) {
      return F.NIL;
    }
    boolean inexact = false;
    long precision = -1;
    IASTMutable exact = ast.copy();
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (!arg.isNumber()) {
        return F.NIL;
      }
      if (arg.isInexactNumber()) {
        inexact = true;
        if (arg.isArbitraryPrecisionNumber()) {
          precision = Math.max(precision, ((INumber) arg).determinePrecision(true));
        }
        exact.set(i, exactNumber((INumber) arg));
      }
    }
    if (!inexact) {
      return F.NIL;
    }
    final long digits = precision < 0 ? ParserConfig.MACHINE_PRECISION + 1 : precision;
    if (digits + degree + 20 > Config.MAX_PRECISION_APFLOAT) {
      // the rounding below can't have the digits the polynomial cancels
      return F.NIL;
    }
    try {
      IExpr value = engine.evaluateNonNumeric(exact);
      if (value.isAST(ast.head())) {
        return F.NIL;
      }
      // a result with radicals or logarithms is a polynomial in them again
      // outside of the numeric mode of the caller, which fixes the precision of a nested N()
      value = engine.evaluateNonNumeric(F.N(value, F.ZZ(digits + degree + 20)));
      if (!value.isNumber()) {
        return F.NIL;
      }
      Apcomplex z = ((INumber) value).apcomplexValue();
      if (precision < 0) {
        return WorkingPrecision.toNumber(z, z.imag().signum() == 0, false);
      }
      return WorkingPrecision.round(z, digits);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }

  /** The rational number, or the Gaussian rational one, which an inexact number is. */
  private static IExpr exactNumber(INumber x) {
    if (x instanceof Num) {
      return F.fractionExact(((Num) x).doubleValue(), false);
    }
    if (x instanceof ComplexNum) {
      return F.CC((IRational) F.fractionExact(x.reDoubleValue(), false),
          (IRational) F.fractionExact(x.imDoubleValue(), false));
    }
    Apcomplex z = x.apcomplexValue();
    IRational re = exactNumber(z.real());
    return z.imag().signum() == 0 ? re : F.CC(re, exactNumber(z.imag()));
  }

  private static IRational exactNumber(Apfloat x) {
    java.math.BigDecimal decimal = new java.math.BigDecimal(x.toString());
    java.math.BigInteger unscaled = decimal.unscaledValue();
    return decimal.scale() >= 0
        ? F.QQ(F.ZZ(unscaled), F.ZZ(java.math.BigInteger.TEN.pow(decimal.scale())))
        : F.ZZ(unscaled.multiply(java.math.BigInteger.TEN.pow(-decimal.scale())));
  }

  /**
   * <code>polynomial</code> with inexact coefficients of the precision of the inexact numbers in
   * the arguments of <code>call</code>.
   */
  static IExpr inexactCoefficients(IExpr polynomial, IAST call, EvalEngine engine) {
    // a machine number among the arguments decides
    final long precision = call.has(x -> x instanceof Num || x instanceof ComplexNum, false) ? 0L
        : call.determinePrecision(true);
    return precision > org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION
        ? engine.evalN(polynomial, precision)
        : engine.evalN(polynomial);
  }

  private static final class LaguerreL extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    /**
     * Create a Laguerre polynomial of <code>degree >= 0</code> with variable <code>z
     * </code>.
     *
     * @param nonNegativeDegree the <code>degree >= 0</code> of the Laguerre polynomial
     * @param z the variable of the Laguerre polynomial
     * @return the Laguerre polynomial <code>L_n(z)</code>
     */
    private static IAST laguerreL(int nonNegativeDegree, IExpr z) {
      return PolynomialsUtils.createLaguerrePolynomial(nonNegativeDegree, z);
    }

    /**
     * The Laguerre polynomial of the argument <code>z</code>. If the arguments of
     * <code>ast</code> have an inexact number, the common denominator of the coefficients is
     * multiplied into them: <code>10.0-25.0*x+...</code>, not <code>(60.0-150.0*x+...)/6</code>.
     * The powers of <code>z</code> aren't expanded: the large coefficients of the expanded powers
     * of a sum like <code>x-30.0</code> would cancel.
     *
     * @param polynomial the polynomial of an argument
     */
    private static @AllowNIL IExpr inexactExpanded(IAST ast, IExpr z,
        java.util.function.Function<IExpr, IExpr> polynomial, EvalEngine engine) {
      if (z.isDirectedInfinity() || !ast.has(x -> x.isInexactNumber(), false)) {
        return polynomial.apply(z);
      }
      ISymbol variable = F.Dummy("z");
      IExpr result = polynomial.apply(variable);
      return result.isPresent()
          ? engine.evaluate(F.subst(
              inexactCoefficients(engine.evaluate(F.Expand(result)), ast, engine), variable, z))
          : F.NIL;
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 2) && ast.arg1().isRealResult() && ast.arg2().isRealResult();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      int degree = n.toIntDefault();
      if (degree >= 0) {
        if (degree > Config.MAX_POLYNOMIAL_DEGREE) {
          PolynomialDegreeLimitExceeded.throwIt(degree);
        }
        if (ast.isAST3()) {
          IExpr l = ast.arg2();
          IExpr z = ast.arg3();
          if (l.isNumber() && z.isNumber()) {
            return inexactIfAny(ast, laguerreLRecurrence(degree, (INumber) l, (INumber) z),
                engine);
          }
          return inexactExpanded(ast, z, x -> generalizedLaguerreL(degree, l, x, engine), engine);
        }
        if (degree == 0) {
          return F.C1;
        }
        if (degree > 0) {
          IExpr z = ast.arg2();
          if (z.isNumber()) {
            // the expanded polynomial cancels for an inexact argument
            return inexactIfAny(ast, laguerreLRecurrence(degree, F.C0, (INumber) z), engine);
          }
          return inexactExpanded(ast, z, x -> laguerreL(degree, x), engine);
        }
      } else if (F.isPresent(degree)) {
        // degree < 0
        if (ast.isAST2()) {
          // E^z*LaguerreL(-degree - 1, -z);
          IExpr z = ast.arg2();
          return F.Times(F.Exp(z), laguerreL(-degree - 1, z.negate()));
        }
      } else if (ast.isAST2() && ast.arg2().isZero()) {
        // LaguerreL(n, 0) == 1 for every n
        return F.C1;
      } else if (ast.isAST2() && n.equals(F.C1D2)) {
        IExpr z = ast.arg2();
        if (z.isNumber() && z.isNegativeResult()) {
          // LaguerreL(1/2, -x) == ((1 + x)*BesselI(0, x/2) + x*BesselI(1, x/2))/E^(x/2)
          IExpr x = z.negate();
          IExpr half = F.Times(F.C1D2, x);
          return F.Divide(F.Plus(F.Times(F.Plus(F.C1, x), F.BesselI(F.C0, half)),
              F.Times(x, F.BesselI(F.C1, half))), F.Exp(half));
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        if (n.isNumEqualRational(F.CN1D2)) {
          // E^(z/2)*BesselI(0,z/2)
          IExpr v1 = F.Times(F.C1D2, z);
          return F.Times(F.Exp(v1), F.BesselI(F.C0, v1));
        }
      }
      return F.NIL;
    }

    /** An inexact argument makes the value inexact, also where the arithmetic came out exact. */
    private static IExpr inexactIfAny(IAST ast, IExpr value, EvalEngine engine) {
      if (ast.exists(x -> x.isInexactNumber())) {
        // 3 - 3.0 is an exact 0 in a product, which can leave the whole value exact
        IExpr evaluated = engine.evaluate(value);
        if (evaluated.isExactNumber()) {
          return engine.evalN(evaluated);
        }
        return evaluated;
      }
      return value;
    }

    /**
     * <code>LaguerreL(n, l, z)</code> for an integer <code>n &gt;= 0</code> as
     * <code>1/n!</code> times the expanded polynomial
     * <code>Sum((-1)^k*n!/(k!*(n-k)!)*(l+k+1)*...*(l+n)*z^k, {k,0,n})</code>, which has integer
     * coefficients.
     */
    private static @AllowNIL IExpr generalizedLaguerreL(int n, IExpr l, IExpr z, EvalEngine engine) {
      if (n >= 1 && (z.isInfinity() || z.isNegativeInfinity())) {
        // the leading term (-z)^n/n! decides
        return z.isNegativeInfinity() || (n & 1) == 0 ? F.CInfinity : F.CNInfinity;
      }
      if (n > 64) {
        // the polynomial in two symbols, or with huge coefficients, is not useful any more
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(n + 1);
      IInteger nFactorial = F.ZZ(n).factorial();
      for (int k = 0; k <= n; k++) {
        IASTAppendable term = F.TimesAlloc(n - k + 2);
        // n!/(k!*(n-k)!) * (-1)^k
        IInteger coefficient = nFactorial
            .div(F.ZZ(k).factorial().multiply(F.ZZ(n - k).factorial()));
        term.append((k & 1) == 1 ? coefficient.negate() : coefficient);
        for (int j = 1; j <= n - k; j++) {
          term.append(F.Plus(l, F.ZZ(k + j)));
        }
        term.append(F.Power(z, F.ZZ(k)));
        sum.append(term);
      }
      IExpr polynomial = engine.evaluate(F.Expand(sum));
      return n < 2 ? polynomial : F.Times(F.QQ(F.C1, nFactorial), polynomial);
    }

    /**
     * Test if <code>value</code>, a step of a recurrence with machine numbers, is no finite machine
     * number: an overflow, or a number promoted beyond the double range.
     */
    static boolean leftMachineRange(IExpr value) {
      return !value.isDoubleNumber() || value.isNonFiniteDoubleNumber();
    }

    /** The digits beyond machine precision a recurrence beyond the double range runs with. */
    private static final long GUARD_DIGITS = 20;

    /**
     * The exact value of a machine number (the binary number it is), or of an exact number, for
     * {@link ApfloatAccuracy#guardedArithmetic(long)}.
     */
    static org.apfloat.Apcomplex guarded(INumber number) {
      if (number instanceof org.matheclipse.core.expression.Num) {
        return new org.apfloat.Apfloat(new java.math.BigDecimal(
            ((org.matheclipse.core.expression.Num) number).doubleValue()));
      }
      if (number instanceof org.matheclipse.core.expression.ComplexNum) {
        org.hipparchus.complex.Complex c =
            ((org.matheclipse.core.expression.ComplexNum) number).complexValue();
        return new org.apfloat.Apcomplex(new org.apfloat.Apfloat(new java.math.BigDecimal(c.getReal())),
            new org.apfloat.Apfloat(new java.math.BigDecimal(c.getImaginary())));
      }
      if (number instanceof org.matheclipse.core.interfaces.IRational) {
        return guardedRational((org.matheclipse.core.interfaces.IRational) number);
      }
      if (number instanceof org.matheclipse.core.interfaces.IComplex) {
        org.matheclipse.core.interfaces.IComplex c =
            (org.matheclipse.core.interfaces.IComplex) number;
        return new org.apfloat.Apcomplex(guardedRational(c.re()), guardedRational(c.im()));
      }
      return number.apcomplexValue();
    }

    /** An exact rational number with the digits of {@link ApfloatAccuracy#guardedArithmetic(long)}. */
    private static org.apfloat.Apfloat guardedRational(
        org.matheclipse.core.interfaces.IRational number) {
      final long precision =
          org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION + GUARD_DIGITS;
      org.apfloat.Apfloat numerator = new org.apfloat.Apfloat(number.toBigNumerator(), precision);
      return numerator.divide(new org.apfloat.Apfloat(number.toBigDenominator(), precision));
    }

    /** A value calculated with guard digits as a number of machine precision. */
    static IExpr toMachinePrecision(org.apfloat.Apcomplex value) {
      final long precision = org.matheclipse.parser.client.ParserConfig.MACHINE_PRECISION;
      if (value.imag().signum() == 0) {
        return org.matheclipse.core.expression.ApfloatNum.machineOrPromoted(value.real());
      }
      return F.complexNum(value.real().precision(precision), value.imag().precision(precision));
    }

    /**
     * <code>LaguerreL(degree, l, z)</code> with guard digits, for machine numbers whose value is
     * beyond the double range.
     */
    private static IExpr guardedLaguerreL(int degree, INumber l, INumber z) {
      org.apfloat.FixedPrecisionApcomplexHelper h = ApfloatAccuracy.guardedArithmetic(LaguerreL.GUARD_DIGITS);
      org.apfloat.Apcomplex a = guarded(l);
      org.apfloat.Apcomplex x = guarded(z);
      org.apfloat.Apcomplex aMinusX = h.subtract(a, x);
      org.apfloat.Apcomplex previous = org.apfloat.Apcomplex.ONE;
      org.apfloat.Apcomplex current = h.add(org.apfloat.Apcomplex.ONE, aMinusX);
      for (int k = 2; k <= degree; k++) {
        org.apfloat.Apcomplex next = h.divide(
            h.subtract(h.multiply(h.add(aMinusX, new org.apfloat.Apfloat(2L * k - 1)), current),
                h.multiply(h.add(a, new org.apfloat.Apfloat(k - 1L)), previous)),
            new org.apfloat.Apfloat(k));
        previous = current;
        current = next;
        if ((k & 255) == 0) {
          EvalEngine.get().checkTimeLimit();
        }
      }
      return toMachinePrecision(current);
    }

    /**
     * <code>LaguerreL(degree, l, z)</code> for numbers, with the recurrence relation in the degree:
     * <code>k*L(k) == (2*k-1+l-z)*L(k-1) - (k-1+l)*L(k-2)</code>
     */
    private static IExpr laguerreLRecurrence(int degree, INumber l, INumber z) {
      IExpr previous = F.C1;
      if (degree == 0) {
        return previous;
      }
      IExpr current = F.C1.plus(l).subtract(z);
      IExpr lMinusZ = l.subtract(z);
      for (int k = 2; k <= degree; k++) {
        IExpr next = lMinusZ.plus(F.ZZ(2 * k - 1)).times(current)
            .subtract(l.plus(F.ZZ(k - 1)).times(previous)).divide(F.ZZ(k));
        if (leftMachineRange(next) && (l.isMachineNumber() || z.isMachineNumber())) {
          // beyond the double range: the same recurrence with guard digits
          return guardedLaguerreL(degree, l, z);
        }
        previous = current;
        current = next;
      }
      return current;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.isAST2() || ast.isAST3()) {
        final IInexactNumber n = (IInexactNumber) ast.arg1();
        final IInexactNumber l;
        final IInexactNumber z;
        IExpr temp = F.NIL;
        if (ast.isAST2()) {
          l = F.CD0;
          z = (IInexactNumber) ast.arg2();
          int degree = n.isNumIntValue() ? n.toIntDefault() : -1;
          if (degree >= 0 && degree <= Config.MAX_POLYNOMIAL_DEGREE) {
            return inexactIfAny(ast, laguerreLRecurrence(degree, F.C0, z), engine);
          }
          temp = n.laguerreL(z);
        } else {
          l = (IInexactNumber) ast.arg2();
          z = (IInexactNumber) ast.arg3();
          int degree = n.isNumIntValue() ? n.toIntDefault() : -1;
          if (degree >= 0 && degree <= Config.MAX_POLYNOMIAL_DEGREE) {
            // the hypergeometric series of a polynomial of high degree cancels
            return inexactIfAny(ast, laguerreLRecurrence(degree, l, z), engine);
          }
          temp = n.laguerreL(l, z);
        }
        if (temp.isPresent()) {
          return temp;
        }
        if (l.isZero()) {
          // https://en.wikipedia.org/wiki/Laguerre_polynomials
          // evaluating E^z/n! * D(z^n/E^z,{z,n})
          // gives (E^z*Piecewise({{(n!*Hypergeometric1F1(-n,1,z))/E^z,n>=1}},z^n/E^z))/n!
          IExpr expZ = z.exp();
          return F
              .Times(
                  expZ, F.Power(F.Factorial(n), F.CN1), F
                      .Piecewise(
                          F.list(F.list(
                              F.Times(F.Power(expZ, F.CN1), F.Factorial(n),
                                  F.Hypergeometric1F1(n.negate(), F.C1, z)),
                              F.GreaterEqual(n, F.C1))),
                          F.Times(F.Power(expZ, F.CN1), F.Power(z, n))));

        }
        // https://en.wikipedia.org/wiki/Laguerre_polynomials#Physicist_Scaling_Convention
        // (Gamma(l+n+1)*Hypergeometric1F1(-n,l+1,z))/(Gamma(l+1)*n!)
        INumber nNumber = n;
        IExpr v1 = l.plus(F.C1);
        return F.Times(F.Power(F.Factorial(n), F.CN1), F.Power(F.Gamma(v1), F.CN1),
            F.Gamma(F.Plus(n, v1)), F.Hypergeometric1F1(nNumber.negate(), v1, z));

      }

      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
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
   * LegendreP(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Legendre polynomial <code>P_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Legendre_polynomials">Wikipedia - Legendre
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LegendreP(4, x)
   * 3/8-15/4*x^2+35/8*x^4
   * </pre>
   */
  private static final class LegendreP extends AbstractFunctionEvaluator
      implements IFunctionExpand {

    /**
     * The recurrence relation of an integer degree and order, and of the type 1, 2 or 3, or
     * <code>null</code>.
     */
    private static ApcomplexFunction recurrence(IAST ast) {
      final int n = inexactIntegerDegree(ast);
      if (n == Integer.MIN_VALUE) {
        return null;
      }
      if (ast.argSize() == 2) {
        return precision -> ApcomplexOrthogonalPolynomialMath.legendreP(n, apcomplex(ast.arg2()),
            precision);
      }
      final int m = inexactIntegerDegree(ast.arg2());
      final int type = ast.argSize() == 4 ? inexactIntegerDegree(ast.arg3()) : 1;
      if (m == Integer.MIN_VALUE || type < 1 || type > 3) {
        return null;
      }
      return precision -> ApcomplexOrthogonalPolynomialMath.legendreP(n, m, type,
          apcomplex(ast.last()), precision);
    }

    private static @AllowNIL IExpr legendreP(IExpr n, final IExpr m, IExpr z, int type, EvalEngine engine) {
      int ni = n.toIntDefault();
      if (F.isPresent(ni)) {
        int mi = m.toIntDefault();
        if (F.isPresent(mi)) {
          int miAbs = mi < 0 ? -mi : mi;
          ni = ni < 0 ? -ni - 1 : ni;
          if (miAbs > ni) {
            return mi > 0 ? F.C0 : legendreBeyondDegree(ni, miAbs, z, type, engine);
          }

          ISymbol dummyZ = F.Dummy("$z");
          IExpr legendreP = legendreP(ni, dummyZ);
          // (-1)^miAbs*(1-z^2)^(miAbs/2)*D(legendreP,{z,miAbs})
          IExpr mAbs = F.ZZ(miAbs);
          IExpr typeFactor = getTypeFactor(type, miAbs, dummyZ, engine);
          IExpr diff = engine.evaluate(F.D(legendreP, F.list(dummyZ, mAbs)));
          IExpr resultForPositiveM = engine.evaluate(F.Times(F.Power(-1, mAbs), typeFactor, diff));

          resultForPositiveM = F.subst(resultForPositiveM, dummyZ, z);
          // apply the identity for negative m if necessary
          if (mi < 0) {
            // (-1)^mAbs*(-mAbs+ni)!/(ni+mAbs)!*resultForPositiveM
            IExpr nEff = F.ZZ(ni);
            return F.Times(F.Power(-1, mAbs), F.Power(F.Factorial(F.Plus(nEff, mAbs)), F.CN1),
                F.Factorial(F.Plus(F.Negate(mAbs), nEff)), resultForPositiveM);
          }
          return resultForPositiveM;
        }
      }
      return F.NIL;
    }

    /**
     * <code>LegendreP(n, -k, z)</code> for an order <code>-k</code> with <code>k &gt; n</code>, where
     * the identity with <code>LegendreP(n, k, z) == 0</code> doesn't apply:
     * <code>1/k! * ((1-z)/(1+z))^(k/2) * Hypergeometric2F1(-n, n+1, 1+k, (1-z)/2)</code>, with
     * <code>((z-1)/(z+1))^(k/2)</code> for type 3. The hypergeometric series ends after
     * <code>n+1</code> terms.
     */
    private static IExpr legendreBeyondDegree(int n, int k, IExpr z, int type, EvalEngine engine) {
      if (n > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(n);
      }
      IExpr w = F.Times(F.C1D2, F.Subtract(F.C1, z));
      IASTAppendable series = F.PlusAlloc(n + 1);
      IRational coefficient = F.C1;
      for (int j = 0; j <= n; j++) {
        series.append(F.Times(coefficient, F.Power(w, F.ZZ(j))));
        // (-n+j)*(n+1+j)/((1+k+j)*(j+1))
        coefficient = coefficient.multiply(F.QQ((long) (j - n) * (n + 1 + j), //
            (long) (1 + k + j) * (j + 1)));
      }
      // integer coefficients: the common denominator joins 1/k!
      IExpr polynomial = engine.evaluate(F.Together(F.Expand(series)));
      IRational kHalf = F.QQ(k, 2);
      IExpr numerator = type == 3 ? F.Plus(F.CN1, z) : F.Subtract(F.C1, z);
      return F.Times(F.Power(F.Factorial(F.ZZ(k)), F.CN1), F.Power(numerator, kHalf),
          F.Power(F.Plus(F.C1, z), kHalf.negate()), polynomial);
    }

    private static IExpr legendreP(int n, IExpr z) {
      if (n > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(n);
      }
      return PolynomialsUtils.createLegendrePolynomial(n, z);
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        if (n.isIntegerResult() && z.isRealResult()) {
          return true;
        }
        if (z.greater(F.CN1).isTrue() && n.isRealResult()) {
          return true;
        // CPD-OFF numeric dispatch and argument checks per polynomial function
        }
      } else if (ast.argSize() == 3) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        if (n.isRealResult() && m.isRealResult()) {
          IExpr z = ast.arg3();
          if (z.greater(F.CN1).isTrue() && z.less(F.C1).isTrue()) {
          // CPD-ON
            return true;
          }
          // TODO add more conditions
        }
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      IExpr arg1 = ast.arg1();
      int argSize = ast.argSize();
      if (argSize == 2) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        if (z.isOne()) {
          // LegendreP(x_, 1) = 1
          return F.C1;
        }

        if (n.isRationalValue(F.CN1D2) && !isExactlyOne(z.negate())) {
          // LegendreP(-(1/2), z_) := (2*EllipticK(1/2*(1-z)))/Pi
          return F.Times(F.C2, F.Power(F.Pi, F.CN1),
              F.EllipticK(F.Times(F.C1D2, F.Subtract(F.C1, z))));
        }
        if (z.isZero() && !engine.isNumericMode() && n.isNumericFunction()) {
          // Sqrt(Pi)/(Gamma(1/2-n/2)*Gamma(1+n/2))
          return F.Times(F.CSqrtPi, F.Power(F.Times(F.Gamma(F.Plus(F.C1D2, F.Times(F.CN1D2, n))),
              F.Gamma(F.Plus(F.C1, F.Times(F.C1D2, n)))), F.CN1));

        }
      } else {
        if (argSize == 4 && isWrongLegendreType(ast.arg3())) {
          // Legendre type `1` is expected to be 1, 2, 3.
          return Errors.printMessage(S.LegendreP, "ltype", F.List(ast.arg3()), engine);
        }
        // LegendreP(x_, 0, z_) = LegendreP(x, z)
        if (ast.arg2().isZero()) {
          return F.LegendreP(ast.arg1(), ast.last());
        }
      }
      IExpr endPoint = legendrePEndPoint(ast);
      if (endPoint.isPresent()) {
        return endPoint;
      }
      int degree = arg1.toIntDefault();
      final IExpr arg2 = ast.arg2();
      if (F.isPresent(degree)) {
        degree = degree < 0 ? -degree - 1 : degree;
        if (argSize == 4) {
          IExpr arg3 = ast.arg3();
          IExpr z = ast.arg4();
          return legendreP4(arg1, arg2, arg3, z, engine);
        }
        if (argSize == 2) {
          return legendreP(degree, arg2);
        }
        if (argSize == 3) {
          IExpr arg3 = ast.arg3();
          return legendreP(arg1, arg2, arg3, 1, engine);
        }
      }
      return F.NIL;
    }

    private @AllowNIL IExpr legendreP4(IExpr arg1, final IExpr arg2, IExpr arg3, IExpr z, EvalEngine engine) {
      if (arg3.isOne()) {
        return legendreP(arg1, arg2, z, 1, engine);
      }
      if (arg3.isNumEqualInteger(F.C2)) {
        return legendreP(arg1, arg2, z, 2, engine);
      }
      if (arg3.isNumEqualInteger(F.C3)) {
        return legendreP(arg1, arg2, z, 3, engine);
      }
      return F.NIL;
    }

    /**
     * The value at the singular points <code>z == 1</code> and <code>z == -1</code> for a real
     * number as the order, and at <code>-1</code> as the degree, too.
     *
     * @return {@link F#NIL} at another point, and for an integer degree with an integer order, whose
     *         function is a polynomial or an algebraic function
     */
    private static @AllowNIL IExpr legendrePEndPoint(IAST ast) {
      final IExpr z = ast.last();
      final boolean isOne = isExactlyOne(z);
      if (!isOne && !isExactlyOne(z.negate())) {
        return F.NIL;
      }
      final IExpr n = ast.arg1();
      final IExpr m = ast.argSize() == 2 ? F.C0 : ast.arg2();
      final boolean isInexact = n.isInexactNumber() || m.isInexactNumber() || z.isInexactNumber();
      final IExpr zero = isInexact ? F.CD0 : F.C0;
      if (m.isZero()) {
        if (isOne) {
          return isInexact ? F.CD1 : F.C1;
        }
        if (!n.isNumericFunction()) {
          return F.NIL;
        }
        final IReal degree = n.evalReal();
        // P(n,z) is about Sin(n*Pi)/Pi*Log((1+z)/2)
        if (degree == null) {
          return F.DirectedInfinity(F.Negate(F.Sin(F.Times(n, S.Pi))));
        }
        if (isWholeNumber(degree)) {
          return F.NIL;
        }
        final double turns = degree.evalf();
        final boolean isNegative = Math.floorMod((long) Math.floor(turns), 2L) != 0;
        return isNegative ? F.CInfinity : F.CNInfinity;
      }
      if (!n.isNumber() || !m.isReal()) {
        return F.NIL;
      }
      final IReal order = (IReal) m;
      final IReal degree = n.evalReal();
      final boolean isIntegerDegree = degree != null && isWholeNumber(degree);
      final boolean isIntegerOrder = isWholeNumber(order);
      if (isIntegerDegree && isIntegerOrder && !isInexact) {
        return F.NIL;
      }
      if (isOne) {
        // ((1+z)/(1-z))^(m/2)/Gamma(1-m)
        return order.isNegative() || isIntegerOrder ? zero : F.CComplexInfinity;
      }
      if (degree == null) {
        return F.NIL;
      }
      if (order.isPositive()) {
        return isIntegerDegree ? zero : F.CComplexInfinity;
      }
      // Gamma(-m)/(Gamma(-m-n)*Gamma(1-m+n))*(2/(1+z))^(-m/2)
      final double p = -order.evalf() - degree.evalf();
      final double q = 1.0 - order.evalf() + degree.evalf();
      return isPoleOfGamma(p) || isPoleOfGamma(q) ? zero : F.CComplexInfinity;
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.argSize() == 4 //
          && (ast.arg3().isNumEqualInteger(F.C2) || ast.arg3().isNumEqualInteger(F.C3))) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        IExpr z = ast.arg4();
        final boolean isType3 = ast.arg3().isNumEqualInteger(F.C3);
        // 1-z for the type 2, z-1 for the type 3
        final IExpr base = isType3 ? F.Plus(F.CN1, z) : F.Subtract(F.C1, z);
        if (m.isInteger() && m.isPositive()) {
          // 1/Gamma(1-m) is zero and the function has a pole: their product is
          // ((1-z)/2)^m*Pochhammer(-n,m)*Pochhammer(1+n,m)/m!
          // *Hypergeometric2F1(m-n,1+m+n,1+m,(1-z)/2)
          final int order = m.toIntDefault();
          if (order < 0 || order > Config.MAX_POLYNOMIAL_DEGREE) {
            return F.NIL;
          }
          IASTAppendable product = F.TimesAlloc(2 * order + 4);
          for (int k = 0; k < order; k++) {
            product.append(F.Subtract(n, F.ZZ(k)));
            product.append(F.Plus(F.ZZ(k + 1), n));
          }
          final IExpr half = F.QQ(order, 2);
          product.append(F.QQ(F.ZZ(isType3 || (order & 1) == 0 ? 1 : -1),
              AbstractIntegerSym.factorial(order).multiply(F.C2.powerRational(order).numerator())));
          product.append(F.Power(base, half));
          product.append(F.Power(F.Plus(F.C1, z), half));
          product.append(F.Hypergeometric2F1(F.Subtract(m, n), F.Plus(F.C1, m, n),
              F.Plus(F.C1, m), F.Times(F.C1D2, F.Subtract(F.C1, z))));
          return product;
        }
        // ((1+z)^(m/2)*Hypergeometric2F1(-n,1+n,1-m,1/2*(1-z)))/(base^(m/2)*Gamma(1-m))
        IExpr v3 = F.Subtract(F.C1, z);
        IExpr v2 = F.Times(F.C1D2, m);
        IExpr v1 = F.Subtract(F.C1, m);
        return F.Times(F.Power(base, F.Times(F.CN1D2, m)), F.Power(F.Plus(F.C1, z), v2),
            F.Power(F.Gamma(v1), F.CN1),
            F.Hypergeometric2F1(F.Negate(n), F.Plus(F.C1, n), v1, F.Times(F.C1D2, v3)));

      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      return legendreNumeric(ast, false);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION, Attribute.LISTABLE);
      super.setUp(newSymbol);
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
   * LegendreQ(n, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Legendre functions of the second kind <code>Q_n(x)</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Legendre_polynomials">Wikipedia - Legendre
   * polynomials</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Expand(LegendreQ(4,z))
   * 55/24*z-35/8*z^3-3/16*Log(1-z)+15/8*z^2*Log(1-z)-35/16*z^4*Log(1-z)+3/16*Log(1+z)-15/8*z^2*Log(1+z)+35/16*z^4*Log(1+z)
   * </pre>
   */
  static final class LegendreQ extends AbstractFunctionEvaluator implements IFunctionExpand {

    /**
     * The recurrence relation of <code>LegendreQ(n, z)</code> for an integer degree
     * <code>n &gt;= 0</code> and a real <code>-1 &lt; z &lt; 1</code>, where it is stable, or
     * <code>null</code>.
     */
    private static ApcomplexFunction recurrence(IAST ast) {
      final int n = inexactIntegerDegree(ast);
      if (ast.argSize() != 2 || n < 0 || !ast.arg2().isReal()) {
        return null;
      }
      double z = ast.arg2().evalf();
      if (!(Math.abs(z) < 1.0)) {
        return null;
      }
      return precision -> ApcomplexOrthogonalPolynomialMath.legendreQ(n, 2, apcomplex(ast.arg2()),
          precision);
    }

    /**
     * @param n a Legendre degree, whatever numeric type it arrived as
     * @return {@code true} if it is an even integer
     */
    private static boolean isEvenLegendreDegree(IInexactNumber n) {
      if (!n.isReal()) {
        return false;
      }
      double degree = n.evalf();
      return degree == Math.rint(degree) && degree % 2.0 == 0.0;
    }

    /** Is <code>n</code> an odd multiple of <code>1/2</code>, exact or inexact? */
    private static boolean isHalfInteger(IExpr n) {
      if (n.isFraction()) {
        return ((IFraction) n).denominator().equals(F.C2);
      }
      if (n.isReal() && n.isInexactNumber()) {
        double twice = 2.0 * n.evalf();
        return twice == Math.rint(twice) && Math.abs(twice % 2.0) == 1.0;
      }
      return false;
    }

    /**
     * <code>LegendreQ(n, m, type, z)</code> for an integer degree and order in terms of
     * <code>Log(1+z)</code>.
     */
    private static @AllowNIL IExpr legendreQ(IExpr n, final IExpr m, IExpr z, int type,
        EvalEngine engine) {
      final int ni = n.toIntDefault();
      final int mi = m.toIntDefault();
      if (F.isNotPresent(ni) || F.isNotPresent(mi)) {
        return F.NIL;
      }
      final int degree = ni < 0 ? -ni - 1 : ni;
      final int order = Math.abs(mi);
      if (ni + mi < 0) {
        // Gamma(1+n+m) has a pole
        return F.CComplexInfinity;
      }
      if (Math.max(degree, order) > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(Math.max(degree, order));
      }
      if (ni < 0) {
        if (type == 3) {
          return F.NIL;
        }
        // Q(-n-1,m,z) = Q(n,m,z) + (-1)^n*(n+m)!*(m-n-1)!*P(n,-m,z) for m > n
        IExpr factor = F.Times(F.ZZ((degree & 1) == 0 ? 1 : -1), F.Factorial(F.ZZ(degree + order)),
            F.Factorial(F.ZZ(order - degree - 1)));
        return F.Plus(associatedLegendreQ(degree, order, z, type, engine),
            F.Times(factor, F.LegendreP(F.ZZ(degree), F.ZZ(-order), z)));
      }
      if (mi == 0) {
        return legendreQ(ni, z, type);
      }
      IExpr legendreQ = associatedLegendreQ(degree, order, z, type, engine);
      if (mi > 0) {
        return legendreQ;
      }
      // (n-|m|)!/(n+|m|)!, with the sign (-1)^m for the types 1 and 2
      IInteger sign = F.ZZ(type != 3 && (order & 1) == 1 ? -1 : 1);
      return F.Times(F.QQ(sign.multiply(AbstractIntegerSym.factorial(degree - order)),
          AbstractIntegerSym.factorial(degree + order)), legendreQ);
    }

    /**
     * <code>Q(n,m,z)</code> for <code>n &gt;= 0</code> and <code>m &gt; 0</code>: with
     * <code>Q(n,z) = P*L - W</code>, <code>L' = 1/(1-z^2)</code> the derivative
     * <code>D(Q(n,z),{z,m})</code> is <code>D(P,{z,m})*L + R/(1-z^2)^m</code> with a polynomial
     * <code>R</code>. The types 1 and 2 have the factor <code>(-1)^m*(1-z^2)^(m/2)</code> and the
     * type 3 has the factor <code>(z^2-1)^(m/2)</code>.
     */
    private static IExpr associatedLegendreQ(int n, int m, IExpr z, int type, EvalEngine engine) {
      // (k+1)*P(k+1) = (2*k+1)*z*P(k) - k*P(k-1), and the same for W
      BigFraction[] p0 = new BigFraction[] {BigFraction.ONE};
      BigFraction[] w0 = new BigFraction[0];
      BigFraction[] p = p0;
      BigFraction[] w = w0;
      for (int k = 0; k < n; k++) {
        BigFraction[] p1 = k == 0 ? new BigFraction[] {BigFraction.ZERO, BigFraction.ONE}
            : legendreStep(p, p0, k);
        BigFraction[] w1 = k == 0 ? new BigFraction[] {BigFraction.ONE} : legendreStep(w, w0, k);
        p0 = p;
        w0 = w;
        p = p1;
        w = w1;
      }
      // R(0) = -W, R(j+1) = D(P,{z,j})*(1-z^2)^j + R(j)'*(1-z^2) + 2*j*z*R(j)
      BigFraction[] r = add(new BigFraction[0], w, BigFraction.MINUS_ONE, 0);
      BigFraction[] power = new BigFraction[] {BigFraction.ONE};
      for (int j = 0; j < m; j++) {
        engine.checkTimeLimit();
        BigFraction[] next = multiply(p, power);
        BigFraction[] derivative = derivative(r);
        next = add(next, derivative, BigFraction.ONE, 0);
        next = add(next, derivative, BigFraction.MINUS_ONE, 2);
        next = add(next, r, new BigFraction(2 * j), 1);
        r = next;
        p = derivative(p);
        power = add(power, power, BigFraction.MINUS_ONE, 2);
      }
      final IExpr sign = F.ZZ((m & 1) == 0 ? 1 : -1);
      final IRational half = F.QQ(m, 2);
      final IExpr factor;
      final IExpr reciprocal;
      if (type == 1) {
        IExpr square = F.Subtract(F.C1, F.Sqr(z));
        factor = F.Power(square, half);
        reciprocal = F.Power(square, half.negate());
      } else {
        IExpr plus = F.Plus(F.C1, z);
        IExpr minus = type == 3 ? F.Plus(F.CN1, z) : F.Subtract(F.C1, z);
        factor = F.Times(F.Power(minus, half), F.Power(plus, half));
        reciprocal = F.Times(F.Power(minus, half.negate()), F.Power(plus, half.negate()));
      }
      IExpr rational = F.Times(sign, polynomial(r, z), reciprocal);
      if (p.length == 0) {
        return rational;
      }
      IExpr log = F.Subtract(F.Log(F.Plus(F.C1, z)),
          F.Log(type == 3 ? F.Plus(F.CN1, z) : F.Subtract(F.C1, z)));
      return F.Plus(rational,
          F.Times(type == 3 ? F.C1 : sign, F.C1D2, factor, polynomial(p, z), log));
    }

    /** <code>((2*k+1)*z*p - k*p0)/(k+1)</code> */
    private static BigFraction[] legendreStep(BigFraction[] p, BigFraction[] p0, int k) {
      BigFraction[] result = add(new BigFraction[0], p, new BigFraction(2 * k + 1, k + 1), 1);
      return add(result, p0, new BigFraction(-k, k + 1), 0);
    }

    /** <code>a + factor*z^shift*b</code>, without leading zeros. */
    private static BigFraction[] add(BigFraction[] a, BigFraction[] b, BigFraction factor,
        int shift) {
      BigFraction[] sum = new BigFraction[Math.max(a.length, b.length == 0 ? 0 : b.length + shift)];
      Arrays.fill(sum, BigFraction.ZERO);
      System.arraycopy(a, 0, sum, 0, a.length);
      for (int i = 0; i < b.length; i++) {
        sum[i + shift] = sum[i + shift].add(b[i].multiply(factor));
      }
      int length = sum.length;
      while (length > 0 && sum[length - 1].isZero()) {
        length--;
      }
      return length == sum.length ? sum : Arrays.copyOf(sum, length);
    }

    private static BigFraction[] multiply(BigFraction[] a, BigFraction[] b) {
      BigFraction[] product = new BigFraction[0];
      for (int i = 0; i < b.length; i++) {
        if (!b[i].isZero()) {
          product = add(product, a, b[i], i);
        }
      }
      return product;
    }

    private static BigFraction[] derivative(BigFraction[] a) {
      if (a.length <= 1) {
        return new BigFraction[0];
      }
      BigFraction[] result = new BigFraction[a.length - 1];
      for (int i = 1; i < a.length; i++) {
        result[i - 1] = a[i].multiply(i);
      }
      return result;
    }

    /** The polynomial at <code>z</code> with its rational content in front. */
    private static IExpr polynomial(BigFraction[] p, IExpr z) {
      BigInteger gcd = BigInteger.ZERO;
      BigInteger lcm = BigInteger.ONE;
      for (BigFraction c : p) {
        gcd = gcd.gcd(c.getNumerator());
        lcm = lcm.multiply(c.getDenominator()).divide(lcm.gcd(c.getDenominator()));
      }
      BigFraction content = new BigFraction(gcd.signum() == 0 ? BigInteger.ONE : gcd, lcm);
      IASTAppendable sum = F.PlusAlloc(p.length);
      for (int i = 0; i < p.length; i++) {
        if (!p[i].isZero()) {
          IExpr coefficient = F.QQ(p[i].divide(content));
          sum.append(i == 0 ? coefficient : F.Times(coefficient, F.Power(z, F.ZZ(i))));
        }
      }
      return F.Times(F.QQ(content), sum.oneIdentity0());
    }

    /**
     * Legendre function of the 2nd kind for integer n and m==0 (Christoffels 2nd formula für m==0)
     */
    private static IExpr legendreQ(int ni, IExpr z) {
      // Default to Type 2 if not specified to preserve backward compatibility for 2-arg calls
      return legendreQ(ni, z, 2);
    }

    private static IExpr legendreQ(int ni, IExpr z, int type) {
      IExpr logTerm;
      if (type == 3) {
        // Type 3: Log(z+1) - Log(z-1)
        logTerm = F.Subtract(F.Log(F.Plus(F.C1, z)), F.Log(F.Plus(F.CN1, z)));
      } else {
        // Type 2: Log(1+z) - Log(1-z)
        logTerm = F.Subtract(F.Log(F.Plus(F.C1, z)), F.Log(F.Subtract(F.C1, z)));
      }

      if (ni == 0) {
        return F.Times(F.C1D2, logTerm);
      }

      // 1/2*(-Log(1-z)+Log(1+z))*LegendreP(n,z)-Sum((-1-4*k+2*n)/((2*k+1)*(-k+n))*LegendreP(-
      // 1-2*k+n,z),{k,0,Floor(1/2*(-1+n))})
      IInteger n = F.ZZ(ni);
      int sumNi = (ni - 1) / 2;
      // polynomial w_{n-1}(z)
      IExpr w = F.sum(k -> F.Times(F.Plus(F.CN1, F.Times(F.CN4, k), F.Times(F.C2, n)),
          F.Power(F.Times(F.Plus(F.Times(F.C2, k), F.C1), F.Plus(F.Negate(k), n)), F.CN1),
          F.LegendreP(F.Plus(F.CN1, F.Times(F.CN2, k), n), z)), 0, sumNi);
      return F.Subtract(F.Times(F.C1D2, logTerm, F.LegendreP(n, z)), w);
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 2) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        if (z.greater(F.CN1).isTrue() && z.less(F.C1).isTrue()) {
          if (n.isNonNegative()) {
            return true;
          }
          if (n.isReal() && !n.isInteger()) {
            return true;
          }
        // CPD-OFF numeric dispatch and argument checks per polynomial function
        }
      } else if (ast.argSize() == 3) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        if (n.isRealResult() && m.isRealResult()) {
          IExpr z = ast.arg3();
          if (z.greater(F.CN1).isTrue() && z.less(F.C1).isTrue()) {
          // CPD-ON
            IExpr temp = m.plus(n);
            if (temp.isNonNegative()) {
              return true;
            }
            if (temp.isReal() && !temp.isInteger()) {
              return true;
            }
          }
          // TODO add more conditions
        }
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      int argSize = ast.argSize();
      IExpr n = ast.arg1();
      final int degree = n.toIntDefault();
      if (F.isPresent(degree) && Math.abs(degree) > Config.MAX_POLYNOMIAL_DEGREE) {
        PolynomialDegreeLimitExceeded.throwIt(degree);
      }
      if (argSize > 2 && !(argSize == 4 && isWrongLegendreType(ast.arg3()))
          && isPoleOfLegendreQ(n, ast.arg2())) {
        return F.CComplexInfinity;
      }

      if (argSize == 2) {
        IExpr z = ast.arg2();
        if (isExactlyOne(z)) {
          // LegendreQ(x_, 1) = ComplexInfinity,
          return F.CComplexInfinity;
        }
        if (isExactlyOne(z.negate())) {
          if (isHalfInteger(n)) {
            // Q(n,-z) = -Cos(n*Pi)*Q(n,z) - Pi/2*Sin(n*Pi)*P(n,z): the logarithmic singularity of
            // Q(n,z) at z == 1 drops out for Cos(n*Pi) == 0
            return F.Times(F.CNPiHalf, F.Sin(F.Times(n, S.Pi)));
          }
          // LegendreQ(x_, -1) = ComplexInfinity,
          return F.CComplexInfinity;
        }
        int ni = n.toIntDefault();
        if (ni >= 0) {
          return legendreQ(ni, z);
        } else if (F.isPresent(ni)) {
          // LegendreQ(x_Integer, z_) := ComplexInfinity /; x<0,
          return F.CComplexInfinity;
        }
      } else if (argSize == 3) {
        IExpr m = ast.arg2();
        IExpr z = ast.arg3();

        if (m.isZero()) {
          // LegendreQ(x_, 0, z_) = LegendreQ(x, z)
          return F.LegendreQ(n, z);
        }
        IExpr endPoint = legendreQEndPoint(n, m, z);
        if (endPoint.isPresent()) {
          return endPoint;
        }
        return legendreQInteger(ast, n, m, z, 1, engine);
      }
      if (argSize == 4) {
        IExpr m = ast.arg2();
        IExpr arg3 = ast.arg3();
        IExpr z = ast.arg4();
        return legendreQ4(ast, n, m, arg3, z, engine);
      }
      return F.NIL;
    }

    private @AllowNIL IExpr legendreQ4(IAST ast, IExpr n, IExpr m, IExpr arg3, IExpr z,
        EvalEngine engine) {
      if (arg3.isOne()) {
        // the type of the form with three arguments
        return F.ternaryAST3(S.LegendreQ, n, m, z);
      }
      if (isWrongLegendreType(arg3)) {
        // Legendre type `1` is expected to be 1, 2, 3.
        return Errors.printMessage(S.LegendreQ, "ltype", F.List(arg3), engine);
      }
      IExpr endPoint = arg3.isNumber() ? legendreQEndPoint(n, m, z) : F.NIL;
      if (endPoint.isPresent()) {
        return endPoint;
      }
      if (m.isZero()) {
        if (arg3.isNumEqualInteger(F.C2)) {
          return F.LegendreQ(n, z);
        }
        if (arg3.isNumEqualInteger(F.C3)) {
          return legendreQInteger(ast, n, m, z, 3, engine);
        }
      }
      // FunctionExpand gives the closed form of an integer order
      return F.NIL;
    }

    /** Has the factor <code>Gamma(1+n+m)</code> a pole at the numbers <code>n</code> and m? */
    private static boolean isPoleOfLegendreQ(IExpr n, IExpr m) {
      return n.isReal() && m.isReal() && isPoleOfGamma(n.evalf() + m.evalf() + 1.0);
    }

    /** The closed form, which is not evaluated at inexact numbers: its terms may cancel. */
    private static @AllowNIL IExpr legendreQInteger(IAST ast, IExpr n, IExpr m, IExpr z, int type,
        EvalEngine engine) {
      if (ast.forAll(x -> x.isNumber()) && ast.exists(x -> x.isInexactNumber())) {
        return F.NIL;
      }
      return legendreQ(n, m, z, type, engine);
    }

    /**
     * The value at the singular points <code>z == 1</code> and <code>z == -1</code> for a real
     * number as the degree and an order which is not zero.
     *
     * @return {@link F#NIL} at another point, or for a negative order which isn't an integer
     */
    private static @AllowNIL IExpr legendreQEndPoint(IExpr n, IExpr m, IExpr z) {
      final boolean isOne = isExactlyOne(z);
      if (!isOne && !isExactlyOne(z.negate())) {
        return F.NIL;
      }
      if (!n.isReal() || !m.isReal() || m.isNegative() && !isWholeNumber((IReal) m)) {
        return F.NIL;
      }
      final IReal degree = (IReal) n;
      final IReal order = (IReal) m;
      final boolean isInexact = n.isInexactNumber() || m.isInexactNumber() || z.isInexactNumber();
      // the coefficient of the pole is Cos(m*Pi) at 1 and Cos(n*Pi) at -1
      return isHalfInteger(isOne ? order : degree) ? (isInexact ? F.CD0 : F.C0)
          : F.CComplexInfinity;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      if (argSize == 2 && ast.arg2().isZero()) {
        IExpr l = ast.arg1();
        // (-Pi^(3/2)*Tan(1/2*l*Pi))/(l*Gamma(1/2-l/2)*Gamma(l/2))
        return F.Times(
            F.CN1, F.Power(F.Pi, F.QQ(3L, 2L)), F.Power(F.Times(l,
                F.Gamma(F.Plus(F.C1D2, F.Times(F.CN1D2, l))), F.Gamma(F.Times(F.C1D2, l))), F.CN1),
            F.Tan(F.Times(F.C1D2, l, F.Pi)));
      }

      if (argSize == 3) {
        IExpr l = ast.arg1();
        IExpr m = ast.arg2();

        // The analytical expansion uses Csc(m*Pi) and Cot(m*Pi), which are ComplexInfinity for
        // integer m.
        if (m.isInteger()) {
          return F.NIL;
        }

        IExpr z = ast.arg3();
        // (-Pi*Csc(m*Pi)*Gamma(1+l+m)*LegendreP(l,-m,z))/(2*Gamma(1+l-m))+1/2*Pi*Cot(m*Pi)*LegendreP(l,m,z)
        return F.Plus(
            F.Times(F.CN1, F.Pi, F.Csc(F.Times(m, F.Pi)),
                F.Power(F.Times(F.C2, F.Gamma(F.Plus(F.C1, l, F.Negate(m)))), F.CN1),
                F.Gamma(F.Plus(F.C1, l, m)), F.LegendreP(l, F.Negate(m), z)),
            F.Times(F.C1D2, F.Pi, F.Cot(F.Times(m, F.Pi)), F.LegendreP(l, m, z)));
      }

      if (argSize == 4) {
        IExpr l = ast.arg1();
        IExpr m = ast.arg2();
        IExpr t = ast.arg3();
        IExpr z = ast.arg4();
        if (t.isNumEqualInteger(F.C2) || t.isNumEqualInteger(F.C3)) {
          // CPD-OFF numeric dispatch and argument checks per polynomial function
          return legendreQ(l, m, z, t.isNumEqualInteger(F.C2) ? 2 : 3, engine);
        }
        // The analytical expansion uses Csc(m*Pi), which is ComplexInfinity for integer m.
        // if (m.isInteger()) {
        // return F.NIL;
        // }
        //
        // IExpr t = ast.arg3();
        // IExpr z = ast.arg4();
        //
        // if (t.isNumEqualInteger(F.C3)) {
        // // 1/2 * E^(I*m*Pi) * Pi * Csc(m*Pi) * (LegendreP(l, m, 3, z) - (Gamma(1+l+m) *
        // // LegendreP(l, -m, 3, z)) / Gamma(1+l-m))
        // return F.Times(F.C1D2, F.Exp(F.Times(F.CI, m, F.Pi)), F.Pi, F.Csc(F.Times(m, F.Pi)),
        // F.Subtract(F.LegendreP(l, m, F.C3, z),
        // F.Times(F.Gamma(F.Plus(F.C1, l, m)),
        // F.Power(F.Gamma(F.Plus(F.C1, l, F.Negate(m))), F.CN1),
        // F.LegendreP(l, F.Negate(m), F.C3, z))));
        // }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }
      if (ast.last().isZero() && isEvenLegendreDegree((IInexactNumber) ast.arg1())
          && (ast.isAST2() || ast.arg2().isZero())) {
        // Q(n, 0) is zero for an even n. The arbitrary precision routine does not converge at
        // exactly this point for an even degree, although either side of it is fine:
        // Q(2, +/-10^-7) is -/+2*10^-7.
        return F.CD0;
      }
      return legendreNumeric(ast, true);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION, Attribute.LISTABLE);
      super.setUp(newSymbol);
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
   * MonomialList(polynomial, list - of - variables)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the list of monomials of a <code>polynomial</code> expression, with respect to the
   * <code>list-of-variables</code>.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Monomial">Wikipedia - Monomial</a><br>
   * </ul>
   */
  private static final class MonomialList extends AbstractFunctionOptionEvaluator {
    /**
     * Get the monomial list of a univariate polynomial with coefficients reduced by a modulo value.
     *
     * @param polynomial a polynomial expression
     * @param variablesList list of variables
     * @param termOrder the JAS term ordering
     * @param option the &quot;Modulus&quot; option
     * @return the list of monomials of the univariate polynomial.
     */
    private static IAST monomialListModulus(IExpr polynomial, IAST variablesList,
        final TermOrder termOrder, IExpr option) throws JASConversionException {
      try {
        if (!((IInteger) option).isPositive()) {
          return F.NIL;
        }
        return JASModular.ofRing((IInteger) option, variablesList).monomialList(polynomial);
      } catch (ArithmeticException ae) {
        // toInt() conversion failed
        Errors.printMessage(S.MonomialList, ae);
        // LOGGER.debug("MonomialList.monomialListModulus() failed", ae);
      }
      return F.NIL;
    }

    /**
     * Get the list of monomials of a polynomial expression.
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Monomial">Wikipedia - Monomial<a/>
     */

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr expr = F.evalExpandAll(ast.arg1(), engine);
      IAST symbolList = polynomialVariableList(ast, argSize, engine);
      if (symbolList.isNIL()) {
        return F.NIL;
      }
      TermOrder termOrder = TermOrderByName.Lexicographic;
      ExprTermOrder exprTermOrder = null;

      if (argSize == 3) {
        // a string, the symbol of the same name, or a matrix of weight vectors
        exprTermOrder = termOrderOf(ast.arg3());
        if (exprTermOrder == null) {
          return F.NIL;
        }
      }

      if (exprTermOrder == null && options[0].isZero()) {
        IExpr monomials = SparsePolynomials.evaluateWithExponentRanks(
            F.binaryAST2(S.MonomialList, expr, symbolList), expr, symbolList, engine);
        if (monomials.isPresent()) {
          return monomials;
        }
      }

      try {
        IExpr option = options[0];// options.getOption(S.Modulus);
        if (option.isInteger() && !option.isZero()) {
          return monomialListModulus(expr, symbolList, termOrder, option);
        }
        ExprPolynomialRing ring = new ExprPolynomialRing(symbolList,
            exprTermOrder == null ? new ExprTermOrder(termOrder.getEvord()) : exprTermOrder);
        ExprPolynomial poly = ring.create(expr, false, true, true);
        return poly.monomialList();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        if (SparsePolynomials.hasExponentOutOfRange(expr, symbolList)) {
          return F.NIL;
        }
        Errors.printMessage(S.MonomialList, rex, engine);
      }
      // default mapping
      return F.list(expr);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <pre>
   * Resultant(polynomial1, polynomial2, var)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the resultant of the polynomials <code>polynomial1</code> and <code>polynomial2
   * </code> with respect to the variable <code>var</code>.
   *
   * </p>
   *
   * </blockquote>
   *
   * <pre>
   * Resultant(polynomial1, polynomial2, var, Modulus -&gt; prime)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the resultant of the polynomials <code>polynomial1</code> and <code>polynomial2
   * </code> with respect to the variable <code>var</code> modulus the <code>prime</code> integer.
   *
   * </p>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Resultant">Wikipedia - Resultant</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Resultant((x-y)^2-2 , y^3-5, y)
   * 17-60*x+12*x^2-10*x^3-6*x^4+x^6
   *
   * &gt;&gt; Resultant(x^2 + 1, x + 1, x, Modulus -&gt; 5)
   * 2
   * </pre>
   */
  private static class Resultant extends AbstractFunctionOptionEvaluator {

    /**
     * The resultant of two polynomials with integer coefficients in <code>x</code> and at least one
     * other variable. The subresultants stay polynomials in the other variables, while they grow
     * without bound over a ring of symbolic coefficients.
     *
     * @return {@link F#NIL} if the coefficients aren't integer polynomials in variables
     */
    private static @AllowNIL IExpr integerResultant(IExpr a, IExpr b, IExpr x) {
      VariablesSet symbols = new VariablesSet(a);
      symbols.addVarList(b);
      IAST symbolList = symbols.getVarList();
      if (symbolList.argSize() < 2 || !symbolList.forAll(y -> y.isSymbol())) {
        return F.NIL;
      }
      // the main variable of the recursive polynomials is the last one
      IASTAppendable vars = F.ListAlloc(symbolList.size() + 1);
      symbolList.forEach(y -> {
        if (!y.equals(x)) {
          vars.append(y);
        }
      });
      vars.append(x);
      try {
        JASConvert<edu.jas.arith.BigInteger> jas =
            new JASConvert<edu.jas.arith.BigInteger>(vars, edu.jas.arith.BigInteger.ZERO);
        GenPolynomial<edu.jas.arith.BigInteger> p1 = jas.expr2JAS(a, false);
        GenPolynomial<edu.jas.arith.BigInteger> p2 = p1 == null ? null : jas.expr2JAS(b, false);
        if (p2 == null) {
          return F.NIL;
        }
        IExpr resultant = jas.integerPoly2Expr(
            GCDFactory.getImplementation(edu.jas.arith.BigInteger.ZERO).resultant(p1, p2));
        return resultant.isFree(x) ? resultant : F.NIL;
      } catch (ClassCastException | JASConversionException e) {
        return F.NIL;
      }
    }

    /** Use JAS to compute the resultant. */
    private static IExpr jasResultant(IExpr a, IExpr b, IExpr x, EvalEngine engine) {
      IExpr integerResultant = integerResultant(a, b, x);
      if (integerResultant.isPresent()) {
        return integerResultant;
      }
      VariablesSet eVar = new VariablesSet();
      eVar.addVarList(x);

      try {
        JASConvert<edu.jas.arith.BigInteger> jas = new JASConvert<edu.jas.arith.BigInteger>(
            eVar.getVarList(), edu.jas.arith.BigInteger.ZERO);
        GenPolynomial<edu.jas.arith.BigInteger> p1 = jas.expr2JAS(a, false);
        if (p1 == null) {
          return resultantExpr(a, b, eVar);
        }
        GenPolynomial<edu.jas.arith.BigInteger> p2 = jas.expr2JAS(b, false);
        if (p2 == null) {
          return resultantExpr(a, b, eVar);
        }
        GreatestCommonDivisorAbstract<edu.jas.arith.BigInteger> factory =
            GCDFactory.getImplementation(edu.jas.arith.BigInteger.ZERO);
        p1 = factory.resultant(p1, p2);
        return jas.integerPoly2Expr(p1);
      } catch (ClassCastException | JASConversionException e) {
        return resultantExpr(a, b, eVar);
      }
    }

    private static @AllowNIL IExpr resultantExpr(IExpr a, IExpr b, VariablesSet eVar) {
      try {
        if (eVar.size() == 0) {
          return F.NIL;
        }
        IAST vars = eVar.getVarList();
        ExprPolynomialRing ring = new ExprPolynomialRing(vars);
        ExprPolynomial pol1 = ring.create(a);
        ExprPolynomial pol2 = ring.create(b);
        JASIExpr jas = new JASIExpr(vars.asArgsList(), true);
        GenPolynomial<IExpr> p1 = jas.expr2IExprJAS(pol1);
        GenPolynomial<IExpr> p2 = jas.expr2IExprJAS(pol2);

        GreatestCommonDivisor<IExpr> factory = GCDFactory.getImplementation(ExprRingFactory.CONST);
        p1 = factory.resultant(p1, p2);
        // The subresultant algorithm divides by the coefficients it accumulated on the way, and
        // over a ring of symbolic coefficients those divisions stay unevaluated - `Cancel`
        // reduces the quotient back to the polynomial the resultant always is.
        return EvalEngine.get().evaluate(F.Cancel(F.Together(jas.exprPoly2Expr(p1))));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Resultant, rex);
        // LOGGER.debug("Resultant.jasResultant() failed", rex);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      // TODO allow multinomials
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isZero() || arg2.isZero()) {
        return F.C0;
      }
      IExpr arg3 = Validate.checkIsVariable(ast, 3, engine);
      IExpr modulus = options[0];
      if (modulus.isInteger() && JASModular.isModpMessage(S.Resultant, modulus)) {
        return F.NIL;
      }
      if (arg3.isPresent() && modulus.isInteger()) {
        modulus = ((IInteger) modulus).abs();
        IExpr x = arg3;
        IExpr a = F.evalExpandAll(arg1, engine);
        IExpr b = F.evalExpandAll(arg2, engine);
        if (!polynomialArguments(ast, a, b, x, engine)) {
          return F.NIL;
        }
        try {
          IExpr resultant = resultant(a, b, x, engine);
          if (resultant.isPresent()) {
            if (modulus.isZero()) {
              return resultant;
            }
            // The resultant is the determinant of the Sylvester matrix, so it is a polynomial in
            // the coefficients of `a` and `b`. Reducing that polynomial modulo `p` gives the same
            // value as evaluating the determinant over `Z/pZ`.
            return Algebra.expandModReduce(engine.evaluate(resultant), (IInteger) modulus, engine);
          }
        } catch (RuntimeException ex) {
          Errors.rethrowsInterruptException(ex);
          // Polynomial expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "polynomial", ast, 2, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    private @AllowNIL IExpr resultant(IExpr a, IExpr b, IExpr x, EvalEngine engine) {
      IExpr aExp = S.Exponent.ofNIL(engine, a, x);
      IExpr bExp = S.Exponent.ofNIL(engine, b, x);
      if (aExp.isPresent() && bExp.isPresent()) {
        if (S.Less.ofQ(engine, aExp, bExp)) {
          IExpr resultant = resultant(b, a, x, engine);
          if (resultant.isNIL()) {
            return F.NIL;
          }
          // Resultant(a,b) == (-1)^(Exponent(a,x)*Exponent(b,x)) * Resultant(b,a), so exchanging
          // the arguments changes the sign if both degrees are odd
          IExpr abExp = aExp.times(bExp);
          return engine.evaluate(F.Times(F.Power(F.CN1, abExp), resultant));
        }

        if (b.isFree(x)) {
          return engine.evaluate(F.Power(b, aExp));
        }
        IExpr r = jasResultant(a, b, x, engine);
        if (r.isPresent()) {
          return r;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }

    // public static IExpr resultant(IAST result, IAST resultListDiff) {
    // // create sylvester matrix
    // IAST sylvester = F.list();
    // IAST row = F.list();
    // IAST srow;
    // final int n = resultListDiff.size() - 2;
    // final int m = result.size() - 2;
    // final int n2 = m + n;
    //
    // for (int i = result.argSize(); i > 0; i--) {
    // row.add(result.get(i));
    // }
    // for (int i = 0; i < n; i++) {
    // // for each row
    // srow = F.list();
    // int j = 0;
    // while (j < n2) {
    // if (j < i) {
    // srow.add(F.C0);
    // j++;
    // } else if (i == j) {
    // for (int j2 = 1; j2 < row.size(); j2++) {
    // srow.add(row.get(j2));
    // j++;
    // }
    // } else {
    // srow.add(F.C0);
    // j++;
    // }
    // }
    // sylvester.add(srow);
    // }
    //
    // row = F.list();
    // for (int i = resultListDiff.argSize(); i > 0; i--) {
    // row.add(resultListDiff.get(i));
    // }
    // for (int i = n; i < n2; i++) {
    // // for each row
    // srow = F.list();
    // int j = 0;
    // int k = n;
    // while (j < n2) {
    // if (k < i) {
    // srow.add(F.C0);
    // j++;
    // k++;
    // } else if (i == k) {
    // for (int j2 = 1; j2 < row.size(); j2++) {
    // srow.add(row.get(j2));
    // j++;
    // k++;
    // }
    // } else {
    // srow.add(F.C0);
    // j++;
    // k++;
    // }
    // }
    // sylvester.add(srow);
    // }
    //
    // if (sylvester.isAST0()) {
    // return null;
    // }
    // return F.eval(F.Det(sylvester));
    // }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * Test if <code>a</code> and <code>b</code>, the expanded first two arguments of
   * <code>ast</code>, are polynomials in <code>x</code>. Otherwise print the message
   * <code>polynomial</code> for the first one which is none.
   */
  private static boolean polynomialArguments(IAST ast, IExpr a, IExpr b, IExpr x,
      EvalEngine engine) {
    ExprPolynomialRing ring = new ExprPolynomialRing(F.list(x));
    int position = 1;
    try {
      // create() throws ArithmeticException or ClassCastException for a non-polynomial
      ring.create(a);
      position = 2;
      ring.create(b);
      return true;
    } catch (RuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      // Polynomial expected at position `1` in `2`.
      Errors.printPositionMessage(ast.topHead(), "polynomial", ast, position, engine);
      return false;
    }
  }

  private static class Subresultants extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      IExpr x = Validate.checkIsVariable(ast, 3, engine);
      if (x.isNIL()) {
        return F.NIL;
      }
      IExpr a = F.evalExpandAll(arg1, engine);
      IExpr b = F.evalExpandAll(arg2, engine);
      if (!polynomialArguments(ast, a, b, x, engine)) {
        return F.NIL;
      }
      IExpr modulus = options[0];
      IExpr result = subresultantList(a, b, x, modulus, engine);
      return result;
    }

    /**
     * Compute the list of principal subresultant coefficients of <code>a</code> and <code>b</code>
     * with respect to the variable <code>x</code>. The returned list has the length
     * <code>Min(Exponent(a,x), Exponent(b,x)) + 1</code> and starts with the resultant of
     * <code>a</code> and <code>b</code>.
     *
     * @param a a polynomial in <code>x</code>
     * @param b a polynomial in <code>x</code>
     * @param x the variable
     * @param modulus the &quot;Modulus&quot; option value (<code>0</code> means no modular
     *        reduction)
     * @param engine the evaluation engine
     * @return the list of principal subresultant coefficients or {@link F#NIL}
     */
    private static @AllowNIL IExpr subresultantList(IExpr a, IExpr b, IExpr x, IExpr modulus,
        EvalEngine engine) {
      IExpr clA = engine.evaluate(F.CoefficientList(a, x));
      IExpr clB = engine.evaluate(F.CoefficientList(b, x));
      if (!clA.isList() || !clB.isList()) {
        return F.NIL;
      }
      final boolean useMod = modulus.isInteger() && !modulus.isZero();
      if (useMod) {
        // reduce the coefficients before the degrees are read off: modulo 5 the polynomial
        // 5*x^2+5 is the zero polynomial and 2*x^2-1 has degree 0 modulo 2
        clA = polynomialModList((IAST) clA, modulus, engine);
        clB = polynomialModList((IAST) clB, modulus, engine);
      }
      // coefficient lists are ordered: constant term first ... leading coefficient last
      int m = degree((IAST) clA);
      int n = degree((IAST) clB);
      if (m < 0 || n < 0) {
        // a zero polynomial has no subresultants
        return F.CEmptyList;
      }
      // The polynomials are kept in the order they were given. Exchanging them would negate every
      // coefficient whose index j makes `(m-j)*(n-j)` odd - among them the resultant itself, for
      // which `Resultant(a,b) == (-1)^(m*n)*Resultant(b,a)`.
      IAST acList = (IAST) clA;
      IAST bcList = (IAST) clB;
      // ac[i] = coefficient of x^i in the first polynomial
      IExpr[] ac = new IExpr[m + 1];
      for (int i = 0; i <= m; i++) {
        ac[i] = acList.get(i + 1);
      }
      IExpr[] bc = new IExpr[n + 1];
      for (int i = 0; i <= n; i++) {
        bc[i] = bcList.get(i + 1);
      }

      final int min = m < n ? m : n;
      final int N = m + n;
      // build the Sylvester matrix of the two polynomials (columns: x^(N-1) ... x^0)
      IExpr[][] sylvester = null;
      if (N > 0) {
        sylvester = new IExpr[N][N];
        for (int r = 0; r < N; r++) {
          for (int c = 0; c < N; c++) {
            sylvester[r][c] = F.C0;
          }
        }
        // n shifted rows of the first polynomial (leading coefficient first)
        for (int r = 0; r < n; r++) {
          for (int k = 0; k <= m; k++) {
            sylvester[r][r + k] = ac[m - k];
          }
        }
        // m shifted rows of the second polynomial
        for (int r = 0; r < m; r++) {
          for (int k = 0; k <= n; k++) {
            sylvester[n + r][r + k] = bc[n - k];
          }
        }
      }

      IASTAppendable result = F.ListAlloc(min + 1);
      for (int j = 0; j <= min; j++) {
        int size = N - 2 * j;
        if (size <= 0) {
          // 0x0 determinant by convention
          result.append(useMod ? engine.evaluate(F.PolynomialMod(F.C1, modulus)) : F.C1);
          continue;
        }
        // rows: the top (n-j) shift-rows of the first polynomial and the top (m-j) shift-rows of
        // the second polynomial; columns: the leftmost (highest degree) columns 0 ... size-1
        IASTAppendable matrix = F.ListAlloc(size);
        for (int r = 0; r < n - j; r++) {
          IASTAppendable row = F.ListAlloc(size);
          for (int c = 0; c < size; c++) {
            row.append(sylvester[r][c]);
          }
          matrix.append(row);
        }
        for (int r = 0; r < m - j; r++) {
          IASTAppendable row = F.ListAlloc(size);
          for (int c = 0; c < size; c++) {
            row.append(sylvester[n + r][c]);
          }
          matrix.append(row);
        }
        // the fraction-free determinant returns an already simplified polynomial; Expand
        // normalizes it
        IExpr det = engine.evaluate(F.Expand(F.Det(matrix)));
        if (useMod) {
          det = engine.evaluate(F.PolynomialMod(det, modulus));
          det = signedSwapRepresentative(det, m, n, j, modulus, engine);
        }
        result.append(det);
      }
      return result;
    }

    /**
     * If the first polynomial has the lower degree, the subresultants are reported for the swapped
     * argument pair - reduced to <code>0...modulus-1</code> - multiplied by the transposition sign
     * <code>(-1)^((m-j)*(n-j))</code>, and the sign isn't reduced again. A coefficient
     * <code>v</code> which gets a negative sign is therefore printed as <code>v-modulus</code>,
     * e.g. <code>Subresultants(x+1, x^3+2, x, Modulus->7)</code> gives <code>{-6,1}</code> where
     * <code>-6</code> is the residue <code>1</code>.
     *
     * @param det the coefficient already reduced to <code>0...modulus-1</code>
     * @param m the degree of the first polynomial
     * @param n the degree of the second polynomial
     * @param j the index of the principal subresultant coefficient
     */
    private static IExpr signedSwapRepresentative(IExpr det, int m, int n, int j, IExpr modulus,
        EvalEngine engine) {
      if (m >= n || !det.isInteger() || det.isZero()) {
        return det;
      }
      if ((((long) (m - j)) * (n - j)) % 2L == 0L) {
        return det;
      }
      return engine.evaluate(F.Subtract(det, modulus));
    }

    /**
     * Reduce every coefficient of <code>coefficientList</code> modulo <code>modulus</code>.
     */
    private static IAST polynomialModList(IAST coefficientList, IExpr modulus, EvalEngine engine) {
      return coefficientList.mapThread(F.PolynomialMod(F.Slot1, modulus), 1)
          .mapThread(engine::evaluate);
    }

    /**
     * The degree of the polynomial given by <code>coefficientList</code>, i.e. the index of the
     * last coefficient which isn't zero. The list is ordered: constant term first ... leading
     * coefficient last.
     *
     * @return <code>-1</code> if all coefficients are zero
     */
    private static int degree(IAST coefficientList) {
      for (int i = coefficientList.argSize(); i >= 1; i--) {
        if (!coefficientList.get(i).isZero()) {
          return i - 1;
        }
      }
      return -1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  private static final class SphericalHarmonicY extends AbstractFunctionEvaluator {

    /** The recurrence relation of an integer degree and order, or <code>null</code>. */
    private static ApcomplexFunction recurrence(IAST ast) {
      final int l = inexactIntegerDegree(ast);
      final int m = inexactIntegerDegree(ast.arg2());
      if (ast.argSize() != 4 || l == Integer.MIN_VALUE || m == Integer.MIN_VALUE) {
        return null;
      }
      return precision -> ApcomplexOrthogonalPolynomialMath.sphericalHarmonicY(l, m,
          apcomplex(ast.arg3()), apcomplex(ast.arg4()), precision);
    }

    /** Highest degree summed over; 5000 already takes five seconds. */
    private static final int MAX_SPHERICAL_DEGREE = 5000;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr exactArguments = PolynomialFunctions.numericArguments(ast, engine, recurrence(ast));
      if (exactArguments.isPresent()) {
        return exactArguments;
      }

      IExpr l = ast.arg1();
      IExpr m = ast.arg2();
      IExpr t = ast.arg3();
      IExpr p = ast.arg4();

      if (l.isReal() && Math.abs(l.evalf()) > MAX_SPHERICAL_DEGREE) {
        // The sum below runs over the degree and reaches LegendreP with it, which at a degree this
        // large asks apfloat for numbers big enough that it wants to page them to disk. A degree of
        // 5000 already takes five seconds and 20000 does not return.
        return F.NIL;
      }

      IExpr temp = integerArgsSphericalHarmonicY(l, m, t, p, engine);
      if (temp.isPresent()) {
        return temp;
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }

    /**
     * Check if <code>l</code> and <code>m</code> are mathematical integers and call {@link S#Sum}
     * formula for evaluation.
     * 
     * @param l
     * @param m
     * @param t
     * @param p
     * @return
     */
    private @AllowNIL IExpr integerArgsSphericalHarmonicY(IExpr l, IExpr m, IExpr t, IExpr p,
        EvalEngine engine) {
      if (l.isMathematicalIntegerNegative()) {
        l = l.negate().subtract(F.C1);
      }

      final IExpr ll = l;
      final boolean conjugate;
      if (m.isMathematicalIntegerNegative()) {
        m = m.negate();
        if (m.greater(ll).isTrue()) {
          return F.C0;
        }
        conjugate = true;
      } else {
        conjugate = false;
      }
      if (ll.isMathematicalIntegerNonNegative() && m.isMathematicalIntegerNonNegative()) {
        int n = ll.toIntDefault();
        if (n >= 0) {
          n /= 2;
          if (m.lessEqual(ll).isTrue()) {
            // ((-1)^m/2^(1-l)*E^(I*p*m)*Sqrt(((2*l+1)*(l-m)!)/(l+m)!)*(Sin(t)^2)^(m/2)*Sum(((-
            // 1)^k*Gamma(-k+l+1/2))/(Cos(t)^(2*k-l)*2^(2*k)*k!*Gamma(-2*k+l-m+1)),{k,0,Floor(l/
            // 2)}))/(Pi*Cos(t)^m)
            IExpr plusSubexpr = ll.plus(m.negate()).plus(F.C1);
            IExpr cosT = F.Cos(t);
            IExpr sum = F.sum(
                k -> F.Times(F.Power(cosT, F.Plus(F.Times(F.CN2, k), ll)), F.Power(-1, k),
                    F.Gamma(F.Plus(k.negate(), ll, F.C1D2)),
                    F.Power(F.Times(F.Power(F.C2, F.Times(F.C2, k)), F.Factorial(k),
                        F.Gamma(F.Plus(F.Times(F.CN2, k), plusSubexpr))), F.CN1)), //
                0, n);
            IAST exp = conjugate ? F.Exp(F.Times(F.CNI, p, m)) : F.Exp(F.Times(F.CI, p, m));
            // Y(l,-m) == (-1)^m*Conjugate(Y(l,m)): the phase (-1)^m of Y(l,m) cancels
            IExpr condonShortlyPhase = conjugate ? F.C1 : engine.evaluate(F.Power(-1, m));
            IAST sphericalHarmonicY = F.Times(condonShortlyPhase, F.Power(F.C2, F.Plus(F.CN1, ll)),
                exp, F.Power(F.Times(F.Pi, F.Power(cosT, m)), F.CN1),
                F.Sqrt(F.Times(F.Plus(F.Times(F.C2, ll), F.C1), F.Factorial(F.Subtract(ll, m)),
                    F.Power(F.Factorial(F.Plus(ll, m)), F.CN1))),
                F.Power(F.Sin(t), m), //
                sum);
            return engine.evaluate(sphericalHarmonicY);
          }
          if (m.greater(ll).isTrue()) {
            // no harmonic has an order above its degree
            return F.C0;
          }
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
      if (ast.argSize() == 4) {
        IInexactNumber l = (IInexactNumber) ast.arg1();
        IInexactNumber m = (IInexactNumber) ast.arg2();
        IInexactNumber t = (IInexactNumber) ast.arg3();
        IInexactNumber p = (IInexactNumber) ast.arg4();
        if (l.isReal() && Math.abs(l.evalf()) > MAX_SPHERICAL_DEGREE) {
          // The same bound as in evaluate() above. In numeric mode this method is what runs, so a
          // guard placed only there never sees a call like SphericalHarmonicY(20000, 1, 0.5, 0.5).
          return F.NIL;
        }
        IExpr temp = integerArgsSphericalHarmonicY(l, m, t, p, engine);
        if (temp.isPresent()) {
          return temp;
        }
        if (m.isZero()) {
          // (Sqrt(1+2*l)*LegendreP(l,Cos(t)))/(2*Sqrt(Pi))
          return F.Times(F.Sqrt(F.Plus(F.C1, F.Times(F.C2, l))),
              F.Power(F.Times(F.C2, F.CSqrtPi), F.CN1), F.LegendreP(l, F.Cos(t)));
        }
        if (m.isOne()) {
          // (-E^(I*p)*l*(1+l)*Sqrt(1+2*l)*Sqrt(Gamma(l))*Hypergeometric2F1(1-l,2+l,2,Sin(t/2)^2)*Sin(t))/(4*Sqrt(Pi)*Sqrt(Gamma(2+l)))
          INumber v1 = F.C2.plus(l);
          INumber v2 = F.C1.subtract(l);
          IAST hypergeometric2f1 =
              F.Hypergeometric2F1(v2, v1, F.C2, F.Sqr(F.Sin(F.Times(F.C1D2, t))));
          IAST sphericalHarmonicY = F.Times(F.C1D4, F.Exp(F.Times(F.CI, p)), F.CN1.subtract(l), l,
              F.Sqrt(F.Plus(F.C1, F.Times(F.C2, l))), F.Power(F.Pi, F.CN1D2), F.Sqrt(F.Gamma(l)),
              F.Power(F.Gamma(v1), F.CN1D2), hypergeometric2f1, F.Sin(t));
          return engine.evaluate(sphericalHarmonicY);
        }

        // (E^(I*m*p)*Sqrt(1+2*l)*Sqrt(Gamma(1+l-m))*Hypergeometric2F1(-l,1+l,1-m,Sin(t/2)^2)*Sin(t)^m)/((1-Cos(t))^m*2*Sqrt(Pi)*Gamma(1-m)*Sqrt(Gamma(1+l+m)))
        INumber v1 = F.C1.subtract(m);
        INumber v2 = m.negate();
        IAST hypergeometric2f1 =
            F.Hypergeometric2F1(l.negate(), F.C1.plus(l), v1, F.Sqr(F.Sin(F.Times(F.C1D2, t))));
        IAST sphericalHarmonicY =
            F.Times(F.C1D2, F.Exp(F.Times(F.CI, m, p)), F.Sqrt(F.Plus(F.C1, F.Times(F.C2, l))),
                F.Power(F.Pi, F.CN1D2), F.Power(F.Subtract(F.C1, F.Cos(t)), v2),
                F.Power(F.Gamma(F.Plus(F.C1, l, m)), F.CN1D2), F.Power(F.Gamma(v1), F.CN1),
                F.Sqrt(F.Gamma(F.Plus(l, v1))), hypergeometric2f1, F.Power(F.Sin(t), m));
        return engine.evaluate(sphericalHarmonicY);

      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.NUMERICFUNCTION, Attribute.LISTABLE);
      super.setUp(newSymbol);
    }
  }


  private static final class ZernikeR extends AbstractFunctionEvaluator implements IFunctionExpand {

    private static IExpr functionExpand(IExpr n, IExpr m, IExpr r) {
      // r^m*Cos(1/2*(-m+n)*Pi)*JacobiP(1/2*(-m+n),m,0,1-2*r^2)
      return F.Times(F.Power(r, m), F.Cos(F.Times(F.C1D2, F.Plus(F.Negate(m), n), F.Pi)),
          F.JacobiP(F.Times(F.C1D2, F.Plus(F.Negate(m), n)), m, F.C0,
              F.Plus(F.C1, F.Times(F.CN2, F.Sqr(r)))));
    }

    /**
     * The <code>Cos(1/2*(-m+n)*Pi)*JacobiP(1/2*(-m+n),m,0,1-2*r^2)</code> part of
     * {@link #functionExpand(IExpr, IExpr, IExpr)} expanded into a polynomial in <code>r</code>.
     *
     * <p>
     * The <code>r^m</code> prefactor is left out here, so that the result of <code>ZernikeR</code>
     * is returned in the form <code>r^m*(...)</code>.
     *
     * @param n
     * @param m
     * @param r
     */
    private static IExpr radialPolynomial(IExpr n, IExpr m, IExpr r) {
      IExpr degree = F.Times(F.C1D2, F.Plus(F.Negate(m), n));
      return F.evalExpand(F.Times(F.Cos(F.Times(degree, F.Pi)),
          F.JacobiP(degree, m, F.C0, F.Plus(F.C1, F.Times(F.CN2, F.Sqr(r))))));
    }

    /**
     * The value from the recurrence relation of the Jacobi polynomial for integers
     * <code>0 &lt;= m &lt;= n</code> and an inexact number <code>r</code>, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr recurrenceValue(IAST ast) {
      final int n = inexactIntegerDegree(ast);
      final int m = inexactIntegerDegree(ast.arg2());
      if (m < 0 || m > n) {
        return F.NIL;
      }
      return PolynomialFunctions.recurrenceValue(ast,
          precision -> ApcomplexOrthogonalPolynomialMath.zernikeR(n, m, apcomplex(ast.arg3()),
              precision));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr m = ast.arg2();
      IExpr r = ast.arg3();

      IExpr value = recurrenceValue(ast);
      if (value.isPresent()) {
        return value;
      }
      if (n.isInteger() && m.isInteger()) {
        IExpr polynomial = radialPolynomial(n, m, r);
        if (!polynomial.isFree(S.JacobiP, true)) {
          // JacobiP() isn't defined for a degree 1/2*(-m+n) <= -2
          return F.NIL;
        }
        return engine.evaluate(F.Times(F.Power(r, m), polynomial));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 3) {
        IExpr n = ast.arg1();
        IExpr m = ast.arg2();
        IExpr r = ast.arg3();
        return functionExpand(n, m, r);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 3) {
        IExpr value = recurrenceValue(ast);
        if (value.isPresent()) {
          return value;
        }
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber m = (IInexactNumber) ast.arg2();
        IInexactNumber r = (IInexactNumber) ast.arg3();
        return functionExpand(n, m, r);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

  }

  /**
   * Get the type factor for the associated Legendre polynomial.
   *
   * @param type the type (1, 2, or 3)
   * @param m the absolute value of m
   * @param z the variable
   * @param engine the evaluation engine
   * @return the type factor
   */
  /** Is this a number which isn't the type 1, 2 or 3 of a Legendre function? */
  private static boolean isWrongLegendreType(IExpr type) {
    return type.isNumber() && !type.isNumEqualInteger(F.C1) && !type.isNumEqualInteger(F.C2)
        && !type.isNumEqualInteger(F.C3);
  }

  /** Is this the number one without a tolerance? */
  private static boolean isExactlyOne(IExpr z) {
    return z.isExactNumber() ? z.isOne()
        : z instanceof INumber
            && ((INumber) z).apcomplexValue().equals(ApcomplexNum.ONE.apcomplexValue());
  }

  private static boolean isWholeNumber(IReal x) {
    final double d = x.evalf();
    return x.isInteger() || d == Math.rint(d) && x.isNumIntValue();
  }

  private static boolean isPoleOfGamma(double x) {
    return x < 0.5 && Math.abs(x - Math.rint(x)) < 1.0e-13 * Math.max(1.0, Math.abs(x));
  }

  /**
   * <code>LegendreP</code> or <code>LegendreQ</code> with two to four inexact arguments.
   *
   * @param secondKind is it <code>LegendreQ</code>?
   * @return {@link F#NIL} if the function has no finite value
   */
  private static @AllowNIL IExpr legendreNumeric(IAST ast, boolean secondKind) {
    if (!ast.forAll(x -> x.isNumber())) {
      return F.NIL;
    }
    final INumber n = (INumber) ast.arg1();
    final IExpr m = ast.argSize() == 2 ? F.C0 : ast.arg2();
    final int type = ast.argSize() == 4 ? inexactIntegerDegree(ast.arg3()) : 1;
    if (type < 1 || type > 3) {
      return F.NIL;
    }
    if (secondKind && n.isReal() && m.isReal()) {
      final double degree = n.evalf();
      final double order = m.evalf();
      if (isPoleOfGamma(degree + order + 1.0)) {
        return F.CComplexInfinity;
      }
    }
    return secondKind ? LegendreFunctions.legendreQ(n, m, type, ast.last())
        : LegendreFunctions.legendreP(n, m, type, ast.last());
  }

  /**
   * Get the type factor for the associated Legendre polynomial.
   *
   * @param type the type (1, 2, or 3)
   * @param m the absolute value of m
   * @param z the variable
   * @param engine the evaluation engine
   * @return the type factor
   */
  private static IExpr getTypeFactor(int type, int m, ISymbol z, EvalEngine engine) {
    IAST oneMinusSqrZ = F.Subtract(F.C1, F.Sqr(z));
    IAST onePlusZ = F.Plus(F.C1, z);
    IRational mHalf = F.QQ(m, 2);
    IRational mimusMHalf = F.QQ(-m, 2);
    IAST oneSubtractZ = F.Subtract(F.C1, z);
    IExpr typeFactor;
    switch (type) {
      case 2:
        typeFactor = engine.evaluate( //
            F.Times(F.Power(onePlusZ, mHalf), F.Power(oneSubtractZ, mHalf))//
        );
        break;
      case 3:
        IAST minusOnePlusZ = F.Plus(F.CN1, z);
        // Type 3 incorporates (1-z)^m to match the branch cut definition
        typeFactor = engine.evaluate( //
            F.Times(F.Power(oneSubtractZ, F.ZZ(m)), //
                F.Power(onePlusZ, mHalf), //
                F.Power(minusOnePlusZ, mimusMHalf))//
        );
        break;
      default:
        typeFactor = engine.evaluate( //
            F.Power(oneMinusSqrZ, mHalf) //
        );
    }
    return typeFactor;
  }

  public static void initialize() {
    Initializer.init();
  }

  /**
   * Used in <code>Solve()</code> function to reduce the polynomial list of equations.
   *
   * @param listOfPolynomials a list of polynomials
   * @param listOfVariables a list of variable symbols
   * @return <code>F.NIL</code> if <code>stopUnevaluatedOnPolynomialConversionError==true</code> and
   *         one of the polynomials in <code>listOfPolynomials</code> are not convertible to JAS
   *         polynomials
   */
  public static IASTAppendable solveGroebnerBasis(IAST listOfPolynomials, IAST listOfVariables) {
    // List<IExpr> varList = new ArrayList<IExpr>(listOfVariables.argSize());
    // for (int i = 1; i < listOfVariables.size(); i++) {
    // // if (!listOfVariables.get(i).isSymbol() ) {
    // // return F.NIL;
    // // }
    // varList.add(listOfVariables.get(i));
    // }

    List<GenPolynomial<BigRational>> polyList =
        new ArrayList<GenPolynomial<BigRational>>(listOfPolynomials.argSize());
    TermOrder termOrder = TermOrderByName.IGRLEX;
    JASConvert<BigRational> jas =
        new JASConvert<BigRational>(listOfVariables, BigRational.ZERO, termOrder);
    IASTAppendable rest = F.ListAlloc(8);
    for (int i = 1; i < listOfPolynomials.size(); i++) {
      IExpr expr = F.evalExpandAll(listOfPolynomials.get(i));
      try {
        GenPolynomial<BigRational> poly = jas.expr2JAS(expr, false);
        if (poly == null) {
          rest.append(expr);
        } else {
          polyList.add(poly);
        }
      } catch (JASConversionException e) {
        rest.append(expr);
      }
    }

    if (polyList.size() == 0) {
      return F.NIL;
    }
    GroebnerBaseAbstract<BigRational> engine =
        GBAlgorithmBuilder.<BigRational>polynomialRing(jas.getPolynomialRingFactory())
            .fractionFree().syzygyPairlist().build();
    List<GenPolynomial<BigRational>> opl = engine.GB(polyList);
    IASTAppendable resultList = F.ListAlloc(opl.size() + rest.size());
    // convert rational to integer coefficients and add
    // polynomial to result list
    for (GenPolynomial<BigRational> p : opl) {
      resultList.append(
          jas.integerPoly2Expr((GenPolynomial<edu.jas.arith.BigInteger>) jas.factorTerms(p)[2]));
    }
    resultList.appendArgs(rest);
    return resultList;
  }

  private PolynomialFunctions() {}
}
