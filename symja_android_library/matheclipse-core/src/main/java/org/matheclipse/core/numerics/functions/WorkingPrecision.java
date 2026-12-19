package org.matheclipse.core.numerics.functions;

import java.util.function.Function;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The bridge between the numbers of Symja and the arbitrary precision routines of
 * <code>org.matheclipse.external.apfloat</code>: the working precision of an evaluation, the
 * arguments as apfloat takes them, and the result as the kind of number the arguments arrived as.
 *
 * <p>
 * The routines work in apfloat at whatever precision they are given, so a machine number is
 * answered at machine precision and a 30 digit one with 30 digits - rather than every question
 * being answered in <code>double</code>, which is what the built-ins' numeric entry points would
 * otherwise do to a precision the user asked for.
 */
public final class WorkingPrecision {

  /**
   * The digits which a computation carries more than the result shows. A caller adds them to the
   * <code>digits</code> it gives {@link #apcomplex(IExpr, int)} and rounds them away with
   * {@link #round(Apcomplex, long)}; the <code>evaluate</code> routines of this class work at the
   * precision of the result instead.
   */
  public static final int GUARD_DIGITS = 10;

  /**
   * A routine that answers at the precision of its arguments, or declines with an
   * <code>ArithmeticException</code>.
   */
  @FunctionalInterface
  public interface Routine {
    /**
     * @param a the first argument, with <code>precision</code> digits
     * @param b the second argument, with <code>precision</code> digits
     * @param precision the working precision
     */
    Apcomplex apply(Apcomplex a, Apcomplex b, int precision);
  }

  private WorkingPrecision() {}

  /**
   * The digits of an apfloat computation: the precision of the engine, or machine precision plus
   * one digit.
   */
  public static int digits(boolean arbitrary, EvalEngine engine) {
    return arbitrary ? (int) engine.getNumericPrecision()
        : (int) ParserConfig.MACHINE_PRECISION + 1;
  }

  /**
   * The digits of an apfloat computation with the arguments <code>args</code>: like
   * {@link #digits(boolean, EvalEngine)}, but outside of an arbitrary precision evaluation the
   * lowest precision of the arbitrary precision arguments - a 45 digit argument is answered with 45
   * digits also where the engine works at machine precision, as in a function called by a numeric
   * search.
   */
  public static int digits(boolean arbitrary, EvalEngine engine, IExpr... args) {
    if (!arbitrary || engine.isArbitraryMode()) {
      return digits(arbitrary, engine);
    }
    long lowest = Long.MAX_VALUE;
    for (IExpr arg : args) {
      lowest = Math.min(lowest, argumentPrecision(arg));
    }
    if (lowest == Long.MAX_VALUE) {
      return digits(arbitrary, engine);
    }
    return (int) Math.max(lowest, ParserConfig.MACHINE_PRECISION + 1);
  }

  /**
   * The precision of an arbitrary precision number, or of the lowest one in a list;
   * <code>Long.MAX_VALUE</code> for other expressions.
   */
  private static long argumentPrecision(IExpr arg) {
    if (arg.isList()) {
      long lowest = Long.MAX_VALUE;
      for (IExpr element : (IAST) arg) {
        lowest = Math.min(lowest, argumentPrecision(element));
      }
      return lowest;
    }
    if (!arg.isArbitraryPrecisionNumber() || arg.isZero()) {
      return Long.MAX_VALUE;
    }
    try {
      long precision = arg instanceof IComplexNum ? ((IComplexNum) arg).precision()
          : arg instanceof INum ? ((INum) arg).precision() : Long.MAX_VALUE;
      return precision >= Integer.MAX_VALUE ? Long.MAX_VALUE : precision;
    } catch (RuntimeException rex) {
      return Long.MAX_VALUE;
    }
  }

  /**
   * The number as apfloat takes it: a nonzero part with <code>digits</code> digits. A machine number
   * is the binary number it is, see {@link ApfloatNum#apfloatOf(double, long)}.
   */
  public static Apcomplex apcomplex(IExpr z, int digits) {
    if (z instanceof Num) {
      return ApfloatNum.apfloatOf(((Num) z).doubleValue(), digits);
    }
    if (z instanceof ComplexNum) {
      ComplexNum c = (ComplexNum) z;
      return new Apcomplex(ApfloatNum.apfloatOf(c.getRealPart(), digits),
          ApfloatNum.apfloatOf(c.getImaginaryPart(), digits));
    }
    Apcomplex value = ((INumber) z).apcomplexValue();
    return new Apcomplex(ApfloatNumbers.withPrecision(value.real(), digits), ApfloatNumbers.withPrecision(value.imag(), digits));
  }

  /**
   * The value rounded to <code>precision</code> digits, real if its imaginary part is zero. The
   * guard digits are rounded away here; cutting them off left the last digit one too small in
   * half of the cases.
   */
  public static IExpr round(Apcomplex value, long precision) {
    precision = Math.min(value.precision(), precision);
    Apfloat re = ApfloatNumbers.roundHalfEven(value.real(), precision);
    if (value.imag().signum() == 0) {
      return F.num(re);
    }
    return F.complexNum(new Apcomplex(re, ApfloatNumbers.roundHalfEven(value.imag(), precision)));
  }

  /**
   * The number of <code>value</code> at arbitrary precision or as a machine number: its real part
   * if <code>real</code> is set, otherwise the complex number.
   */
  public static IExpr toNumber(Apcomplex value, boolean real, boolean arbitrary) {
    if (real) {
      return arbitrary ? F.num(value.real()) : F.num(value.real().doubleValue());
    }
    return arbitrary ? F.complexNum(value)
        : F.complexNum(value.real().doubleValue(), value.imag().doubleValue());
  }

  /**
   * <code>routine(a, b)</code>, or {@link F#NIL} when it declines - which leaves the question to the
   * library routine it stands in front of.
   *
   * @param realResult whether real arguments give a real result, so that a vanishing imaginary part
   *        is rounding and not an answer
   */
  public static @AllowNIL IExpr evaluate(IInexactNumber a, IInexactNumber b, boolean realResult,
      Routine routine) {
    boolean machinePrecision = !a.isArbitraryPrecisionNumber()
        && !b.isArbitraryPrecisionNumber();
    FixedPrecisionApcomplexHelper h =
        machinePrecision ? EvalEngine.getApfloatDouble() : EvalEngine.getApfloat();
    final int precision = (int) h.precision();
    Apcomplex value;
    try {
      value = routine.apply(apcomplex(a, precision),
          apcomplex(b, precision), precision);
    } catch (ArithmeticException | ArgumentTypeException | ApfloatRuntimeException ex) {
      // the routine declines: its expansion doesn't reach the precision here
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
    if (realResult && a.isReal() && b.isReal()) {
      return machinePrecision ? F.num(value.real().doubleValue()) : F.num(value.real());
    }
    return machinePrecision
        ? F.complexNum(value.real().doubleValue(), value.imag().doubleValue())
        : F.complexNum(value);
  }

  /**
   * A routine of a list of numbers that answers at the given precision, or declines with an
   * <code>ArithmeticException</code>.
   */
  @FunctionalInterface
  public interface ArrayRoutine {
    /**
     * @param arguments the arguments, with <code>precision</code> digits (exact zeros stay exact)
     * @param precision the working precision
     */
    Apcomplex apply(Apcomplex[] arguments, int precision);
  }

  /**
   * <code>routine(arguments)</code> for a function of numbers which has no other evaluation: at
   * machine precision, or at the precision of the engine for arbitrary precision arguments and for
   * exact ones under <code>N(expr, precision)</code>.
   *
   * @param realResult whether real arguments give a real result
   * @return {@link F#NIL} if an argument is not a number, all are exact outside of a numeric
   *         evaluation, or the routine declines
   */
  public static @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine, boolean realResult,
      Function<Apcomplex[], Apcomplex> routine) {
    return evaluateOrOverflow(null, ast, engine, realResult, routine);
  }

  /**
   * Like {@link #evaluate(IAST, EvalEngine, boolean, Function)}, but a result beyond the range of
   * the exponent of an arbitrary precision number is <code>Overflow()</code> with a message of
   * <code>head</code>, for a routine whose only overflow is the one of its result.
   *
   * @param head the function which is evaluated, the head of the overflow message, or
   *        <code>null</code> if an overflow declines like any other failure of the routine
   * @param ast the arguments of the routine
   */
  public static @AllowNIL IExpr evaluateOrOverflow(ISymbol head, IAST ast, EvalEngine engine,
      boolean realResult,
      Function<Apcomplex[], Apcomplex> routine) {
    IExpr[] numbers = new IExpr[ast.argSize()];
    for (int i = 0; i < numbers.length; i++) {
      numbers[i] = ast.get(i + 1);
    }
    return evaluate(numbers, engine, realResult,
        (arguments, precision) -> routine.apply(arguments), head);
  }

  /**
   * <code>routine(numbers)</code> for a function of a list of numbers: at machine precision, or at
   * the precision of the engine for arbitrary precision numbers and for exact ones under
   * <code>N(expr, precision)</code>.
   *
   * @param numbers the arguments of the routine
   * @param realResult whether real arguments give a real result
   * @return {@link F#NIL} if an argument is not a number, all are exact outside of a numeric
   *         evaluation, or the routine declines
   */
  public static @AllowNIL IExpr evaluate(IExpr[] numbers, EvalEngine engine, boolean realResult,
      ArrayRoutine routine) {
    return evaluate(numbers, engine, realResult, routine, null);
  }

  /**
   * @param overflowHead the head of the message for an overflow which gives <code>Overflow()</code>,
   *        or <code>null</code> if an overflow declines like any other failure of the routine
   */
  private static @AllowNIL IExpr evaluate(IExpr[] numbers, EvalEngine engine, boolean realResult,
      ArrayRoutine routine, ISymbol overflowHead) {
    boolean arbitrary = false;
    boolean inexact = false;
    boolean real = true;
    for (IExpr arg : numbers) {
      if (!arg.isNumber()) {
        return F.NIL;
      }
      arbitrary |= arg.isArbitraryPrecisionNumber();
      inexact |= arg.isInexactNumber();
      real &= arg.isReal();
    }
    if (!inexact) {
      if (!engine.isNumericMode()) {
        return F.NIL;
      }
      arbitrary = engine.isArbitraryMode();
    }
    final int precision =
        arbitrary ? (int) engine.getNumericPrecision() : (int) ParserConfig.MACHINE_PRECISION + 1;
    Apcomplex[] arguments = new Apcomplex[numbers.length];
    for (int i = 0; i < arguments.length; i++) {
      arguments[i] = apcomplex(numbers[i], precision);
    }
    Apcomplex value;
    try {
      value = routine.apply(arguments, precision);
    } catch (org.apfloat.OverflowException oe) {
      if (overflowHead == null) {
        // an intermediate overflow: another method may still find the value
        return F.NIL;
      }
      // the result is beyond the range of the exponent of an arbitrary precision number
      Errors.printMessage(overflowHead, "ovfl", F.CEmptyList, engine);
      return F.Overflow();
    } catch (ArithmeticException | ArgumentTypeException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
    if (value.imag().signum() == 0 || (realResult && real)) {
      return arbitrary ? F.num(value.real()) : F.num(value.real().doubleValue());
    }
    return arbitrary ? F.complexNum(value)
        : F.complexNum(value.real().doubleValue(), value.imag().doubleValue());
  }
}
