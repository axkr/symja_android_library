package org.matheclipse.core.eval;

import java.util.function.UnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The digits which a numeric evaluation loses.
 *
 * <p>
 * <code>N(expr, p)</code> calculates every operation with <code>p</code> digits and no more. The
 * difference of two numbers which agree in <code>k</code> digits has <code>p - k</code> of them
 * right, and a periodic function of an argument with <code>k</code> digits before its radix point
 * has as few. While an evaluation is tracked, these operations report what they lose here, and
 * <code>N</code> evaluates again with that many digits more - see
 * {@link org.matheclipse.core.reflection.system.N#evalN2(org.matheclipse.core.interfaces.IExpr, long, EvalEngine)}.
 *
 * <p>
 * Only a loss which an operation can see from its own operands is reported. A function which
 * multiplies the error of its argument for another reason has to carry its own working digits.
 */
public final class PrecisionLoss {

  /**
   * Lost digits below this number are not reported: the scale of a number is known to a digit
   * only, <code>1.5 - 0.6</code> already changes it by one.
   */
  public static final long THRESHOLD = 2;

  /**
   * The digits by which a function value has to be smaller than its argument for its loss to be
   * measured: one more than the guard digits <code>N</code> works with. The values of a Bessel
   * function of a large argument are all small.
   */
  private static final long SMALL_VALUE_DIGITS = 4;

  /** The digits <code>N</code> works with beyond the requested ones above machine precision. */
  public static final long GUARD_DIGITS = 3;

  /** The digits of the second value behind the ones in which its argument is changed. */
  private static final long SHIFTED_DIGITS = 8;

  /** The sum of two numbers is zero: every digit is lost. */
  public static final long TOTAL = Long.MAX_VALUE;

  private PrecisionLoss() {}

  /**
   * Start tracking in the engine.
   *
   * @return the state before, for {@link #stop(EvalEngine, long)}
   */
  public static long start(EvalEngine engine) {
    final long before = engine.fPrecisionLoss;
    engine.fPrecisionLoss = 0L;
    return before;
  }

  /** Forget the loss reported so far; tracking goes on. */
  public static void reset(EvalEngine engine) {
    engine.fPrecisionLoss = 0L;
    engine.fPrecisionLossSum = 0L;
    engine.fPartVanished = false;
    engine.fPeriodicLoss = 0L;
    engine.fPeriodicRounded = 0L;
  }

  /** The largest loss reported since the start or the last reset: digits, or {@link #TOTAL}. */
  public static long lost(EvalEngine engine) {
    return engine.fPrecisionLoss;
  }

  /**
   * The sum of the losses reported since the start or the last reset. The losses of operations of
   * which one uses the result of the other add up, in <code>Im(x)-Im(y)</code> for example, so
   * that a result can have lost more digits than {@link #lost(EvalEngine)}, but not more than
   * these.
   */
  public static long lostInAll(EvalEngine engine) {
    return engine.fPrecisionLossSum;
  }

  /** Set the sum of the losses back to the value before a nested evaluation. */
  public static void restoreLostInAll(EvalEngine engine, long sum) {
    engine.fPrecisionLossSum = sum;
  }

  /**
   * Whether a part of a complex number was taken which is zero since the start or the last reset:
   * the number is real or imaginary, or the part is too small for the digits of the number.
   */
  public static boolean isPartVanished(EvalEngine engine) {
    return engine.fPartVanished;
  }

  /** Set the state of {@link #isPartVanished(EvalEngine)} back after a nested evaluation. */
  public static void restorePartVanished(EvalEngine engine, boolean vanished) {
    engine.fPartVanished = vanished;
  }

  /**
   * The largest loss which a periodic function reported since the start or the last reset: the
   * digits before the radix point of its argument.
   */
  public static long periodicLost(EvalEngine engine) {
    return engine.fPeriodicLoss;
  }

  /**
   * The largest loss of a periodic function whose argument was rounded to an integer since the
   * start or the last reset. Two evaluations with different working digits may agree only because
   * both rounded the argument to the same integer: <code>10^90+1/3</code> with 30 or 60 digits is
   * <code>10^90</code>.
   */
  public static long periodicRounded(EvalEngine engine) {
    return engine.fPeriodicRounded;
  }

  /**
   * Set the periodic losses back to values which {@link #periodicLost(EvalEngine)} and
   * {@link #periodicRounded(EvalEngine)} returned before a nested evaluation, which resets them.
   */
  public static void restorePeriodic(EvalEngine engine, long lost, long rounded) {
    engine.fPeriodicLoss = lost;
    engine.fPeriodicRounded = rounded;
  }

  /** Set the tracking back to the state which {@link #start(EvalEngine)} returned. */
  public static void stop(EvalEngine engine, long before) {
    engine.fPrecisionLoss = before;
  }

  /**
   * Whether the evaluation in progress asked for its numeric value itself, with
   * {@link EvalEngine#evalN(org.matheclipse.core.interfaces.IExpr, long)}: the message about the
   * limit of the extra precision is not printed then.
   */
  public static boolean isLimitQuiet(EvalEngine engine) {
    return engine.fPrecisionLimitQuiet;
  }

  /**
   * Start tracking the digits which sums of machine numbers lose, see
   * {@link #machineSum(EvalEngine, IExpr, IExpr, IExpr)}.
   *
   * @return the state before, for {@link #stopMachine(EvalEngine, long)}
   */
  public static long startMachine(EvalEngine engine) {
    final long before = engine.fMachineLoss;
    engine.fMachineLoss = 0L;
    engine.fMachineLossSum = 0L;
    return before;
  }

  /**
   * The largest loss of a machine sum reported since {@link #startMachine(EvalEngine)}: digits, or
   * {@link #TOTAL}.
   */
  public static long machineLost(EvalEngine engine) {
    return engine.fMachineLoss;
  }

  /**
   * The sum of the losses reported since {@link #startMachine(EvalEngine)}, see
   * {@link #lostInAll(EvalEngine)}.
   */
  public static long machineLostInAll(EvalEngine engine) {
    return engine.fMachineLossSum;
  }

  /** Set the tracking of machine sums back to the state which startMachine() returned. */
  public static void stopMachine(EvalEngine engine, long before) {
    engine.fMachineLoss = before;
  }

  /**
   * Report the digits which a periodic function of a machine number loses, while
   * {@link #startMachine(EvalEngine)} tracks them: those before the radix point of an argument
   * which a double holds only rounded. An integer below 2^53 is exact.
   *
   * @param argument the real argument of a circular function
   */
  public static void periodicMachine(double argument) {
    final EvalEngine engine = EvalEngine.get();
    if (engine.fMachineLoss < 0L || !Double.isFinite(argument)) {
      return;
    }
    final double size = Math.abs(argument);
    if (size < 10.0 || (size < 0x1p53 && argument == Math.rint(argument))) {
      return;
    }
    final long digits = (long) Math.floor(Math.log10(size)) + 1L;
    if (digits >= THRESHOLD) {
      addMachineLoss(engine, digits);
    }
  }

  /**
   * Report the digits which a logarithm of a machine number loses near <code>1</code>, while
   * {@link #startMachine(EvalEngine)} tracks them: those which its value has after the radix
   * point, all of them for a value <code>0.0</code>, the logarithm of a rounded <code>1.0</code>.
   *
   * @param result the logarithm, or the absolute value of a complex logarithm
   * @return <code>result</code>
   */
  public static double machineLogarithm(double result) {
    final EvalEngine engine = EvalEngine.get();
    if (engine.fMachineLoss < 0L || !Double.isFinite(result)) {
      return result;
    }
    final long digits =
        result == 0.0 ? TOTAL : -(long) Math.floor(Math.log10(Math.abs(result)));
    if (digits >= THRESHOLD) {
      addMachineLoss(engine, digits);
    }
    return result;
  }

  /** The binary digits a machine sum has to lose before it is reported: two decimal digits. */
  private static final int MACHINE_THRESHOLD_BITS = 7;

  /**
   * Report the digits which the sum or difference of two machine numbers cancels, while
   * {@link #startMachine(EvalEngine)} tracks them. The loss is told from the binary exponents of the
   * operands and the result.
   *
   * @param a the first operand
   * @param b the second operand
   * @param result their sum
   */
  public static void machineSum(EvalEngine engine, IExpr a, IExpr b, IExpr result) {
    
    if (engine.fMachineLoss >= 0L && result instanceof Num) {
      reportMachine(engine, machineValue(a), machineValue(b), ((Num) result).doubleValue());
    }
  }

  /**
   * Report the digits which the sum of two machine numbers cancels, see
   * {@link #machineSum(EvalEngine, IExpr, IExpr, IExpr)}, for a caller without an engine at hand.
   */
  public static void machineSum(IExpr a, IExpr b, IExpr result) {
    if (result instanceof Num) {
      final double sum = ((Num) result).doubleValue();
      final double da = machineValue(a);
      final double db = machineValue(b);
      if (da != 0.0 && db != 0.0 && (sum == 0.0 || Math.max(Math.getExponent(da),
          Math.getExponent(db)) - Math.getExponent(sum) >= MACHINE_THRESHOLD_BITS)) {
        final EvalEngine engine = EvalEngine.get();
        if (engine.fMachineLoss >= 0L) {
          reportMachine(engine, da, db, sum);
        }
      }
    }
  }

  /**
   * The value of a machine number, or of a rational number which a machine sum converts to one;
   * <code>0.0</code> for anything else, which is not reported.
   */
  private static double machineValue(IExpr x) {
    if (x instanceof Num) {
      return ((Num) x).doubleValue();
    }
    if (x instanceof IRational) {
      final double d = ((IRational) x).doubleValue();
      return Double.isFinite(d) ? d : 0.0;
    }
    return 0.0;
  }

  private static void reportMachine(EvalEngine engine, double a, double b, double sum) {
    if (a == 0.0 || b == 0.0) {
      return;
    }
    long digits;
    if (sum == 0.0) {
      digits = TOTAL;
    } else {
      final int bits =
          Math.max(Math.getExponent(a), Math.getExponent(b)) - Math.getExponent(sum);
      if (bits < MACHINE_THRESHOLD_BITS) {
        return;
      }
      // log10(2) decimal digits per binary digit
      digits = (long) (bits * 0.30103);
    }
    addMachineLoss(engine, digits);
  }

  private static void addMachineLoss(EvalEngine engine, long digits) {
    if (digits > engine.fMachineLoss) {
      engine.fMachineLoss = digits;
    }
    final long sum = engine.fMachineLossSum + digits;
    engine.fMachineLossSum = sum < 0L ? TOTAL : sum;
  }

  /**
   * Report the digits which a function loses because its value is much smaller than its argument:
   * next to a zero of the function the error of the argument is a large part of the value. The loss
   * is measured, by a second value at an argument which is changed in its middle digits. A
   * function which is small for another reason, like <code>Erfc(30)</code>, reports only what the
   * error of its argument is multiplied with. A value <code>0</code> which the changed argument
   * doesn't have, like <code>Sin(x)</code> for <code>x</code> within <code>10^-40</code> of
   * <code>Pi</code>, has lost every digit.
   *
   * @param engine the engine which tracks the evaluation
   * @param ast the function with its numeric arguments
   * @param result the value of <code>ast</code>
   * @param function calculates the value for other arguments
   */
  public static void smallValue(EvalEngine engine, IAST ast, IExpr result,
      UnaryOperator<IExpr> function) {
    if (engine.fPrecisionLoss < 0L
        || !(result instanceof ApfloatNum || result instanceof ApcomplexNum)) {
      return;
    }
    final Apcomplex value = ((INumber) result).apcomplexValue();
    final boolean zero = value.isZero();
    if (!zero && value.scale() > 1L - SMALL_VALUE_DIGITS) {
      return;
    }
    long precision = Apcomplex.INFINITE;
    // the size of the largest argument, no larger than 1
    long scale = Long.MIN_VALUE;
    for (IExpr arg : ast) {
      if (isRounded(arg)) {
        final Apcomplex x = ((INumber) arg).apcomplexValue();
        precision = Math.min(precision, x.precision());
        scale = Math.max(scale, Math.min(1L, x.scale()));
      }
    }
    if (precision == Apcomplex.INFINITE || precision < 4L
        || (!zero && scale - value.scale() < SMALL_VALUE_DIGITS)) {
      // Sin(10^-20) is as small as its argument
      return;
    }
    final long shift = precision / 2L;
    // the changed digits and some behind them are enough for the second value
    final long digits = Math.min(precision, shift + SHIFTED_DIGITS);
    final Apfloat factor = Apfloat.ONE.precision(digits)
        .add(ApfloatMath.scale(new Apfloat(1L, digits), -shift));
    final IAST shifted = ast.map(arg -> isRounded(arg) ? times(arg, factor) : arg, 1);
    // the second value reports nothing itself
    final long before = engine.fPrecisionLoss;
    final long numericPrecision = engine.getNumericPrecision();
    engine.fPrecisionLoss = -1L;
    final IExpr other;
    try {
      if (digits < numericPrecision) {
        engine.setNumericPrecision(digits);
      }
      other = function.apply(shifted);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // the shifted argument is outside of the domain
      return;
    } finally {
      engine.fPrecisionLoss = before;
      engine.setNumericPrecision(numericPrecision);
    }
    if (!(other instanceof INumber) || !other.isInexactNumber()) {
      return;
    }
    final Apcomplex difference = ((INumber) other).apcomplexValue().subtract(value);
    if (difference.isZero()) {
      return;
    }
    if (zero) {
      // a value of 0 with this argument only: no digit of the value is left
      report(TOTAL);
    } else {
      final double lost = ApfloatAccuracy.log10AbsOfLeadingDigits(difference)
          - ApfloatAccuracy.log10AbsOfLeadingDigits(value) + shift;
      // the guard digits of N cover the first ones
      final long covered =
          numericPrecision > ParserConfig.MACHINE_PRECISION + GUARD_DIGITS ? GUARD_DIGITS : 1L;
      if (lost > covered) {
        report((long) Math.ceil(lost));
      }
    }
  }

  /** An arbitrary precision number which isn't an integer: the order of a function is exact. */
  private static boolean isRounded(IExpr arg) {
    return (arg instanceof ApfloatNum || arg instanceof ApcomplexNum) && !arg.isZero()
        && !arg.isNumIntValue();
  }

  private static IExpr times(IExpr arg, Apfloat factor) {
    return arg instanceof ApfloatNum
        ? ApfloatNum.valueOf(((ApfloatNum) arg).apfloatValue().multiply(factor))
        : ApcomplexNum.valueOf(((ApcomplexNum) arg).apcomplexValue().multiply(factor));
  }

  private static void report(long digits) {
    final EvalEngine engine = EvalEngine.get();
    if (engine.fPrecisionLoss >= 0L) {
      if (digits > engine.fPrecisionLoss) {
        engine.fPrecisionLoss = digits;
      }
      final long sum = engine.fPrecisionLossSum + digits;
      engine.fPrecisionLossSum = sum < 0L ? TOTAL : sum;
    }
  }

  /**
   * Report the digits which a sum or a difference cancels.
   *
   * @param a the first operand
   * @param b the second operand
   * @param result their sum or difference
   * @return <code>result</code>
   */
  public static Apfloat sum(Apfloat a, Apfloat b, Apfloat result) {
    if (a.signum() != 0 && b.signum() != 0) {
      if (result.signum() == 0) {
        report(TOTAL);
      } else {
        final long digits = Math.max(a.scale(), b.scale()) - result.scale();
        if (digits >= THRESHOLD) {
          report(digits);
        }
      }
    }
    return result;
  }

  /**
   * Report the digits which a sum or a difference of complex numbers cancels, in the size of the
   * numbers.
   *
   * @param a the first operand
   * @param b the second operand
   * @param result their sum or difference
   * @return <code>result</code>
   */
  public static Apcomplex sum(Apcomplex a, Apcomplex b, Apcomplex result) {
    if (!a.isZero() && !b.isZero()) {
      if (result.isZero()) {
        report(TOTAL);
      } else {
        final long digits = Math.max(a.scale(), b.scale()) - result.scale();
        if (digits >= THRESHOLD) {
          report(digits);
        }
      }
    }
    return result;
  }

  /**
   * Report the digits which a logarithm loses near <code>1</code>: those which its value has after
   * the radix point, <code>Log(1 + 10^-20)</code> keeps 20 digits fewer than its argument. A
   * value <code>0</code> is a logarithm of a rounded <code>1</code>, all digits are lost.
   *
   * @param result the logarithm
   * @return <code>result</code>
   */
  public static Apcomplex logarithm(Apcomplex result) {
    if (result.isZero()) {
      report(TOTAL);
    } else {
      final long scale = result.imag().signum() == 0 ? result.real().scale()
          : result.real().signum() == 0 ? result.imag().scale()
              : Math.max(result.real().scale(), result.imag().scale());
      final long digits = 1L - scale;
      if (digits >= THRESHOLD) {
        report(digits);
      }
    }
    return result;
  }

  /**
   * Report the digits which a logarithm of a real number loses near <code>1</code>, see
   * {@link #logarithm(Apcomplex)}.
   *
   * @param result the logarithm
   * @return <code>result</code>
   */
  public static Apfloat logarithm(Apfloat result) {
    logarithm((Apcomplex) result);
    return result;
  }

  /**
   * Report the digits which the real or imaginary part of a complex number, or its argument, has
   * less than the number. The parts of a calculated number have one error, in the size of the
   * number: the imaginary part of <code>(5+3*10^-13*I)^(1/3)</code> has 14 digits fewer than the
   * real part. A part which is zero is not a loss, see {@link #isPartVanished(EvalEngine)}.
   *
   * @param number the number
   * @param part the part, or the argument of the number, whose size is compared with <code>1</code>
   *        then
   * @param argument <code>part</code> is the argument of the number
   * @return <code>part</code>
   */
  public static IExpr part(EvalEngine engine, IExpr number, IExpr part, boolean argument) {
    if (engine.fPrecisionLoss >= 0L && number.isArbitraryPrecisionNumber()) {
      if (part.isZero()) {
        engine.fPartVanished = true;
      } else if (number instanceof ApcomplexNum && part instanceof ApfloatNum) {
        final Apfloat x = ((ApfloatNum) part).apfloatValue();
        final long digits =
            (argument ? 1L : ((ApcomplexNum) number).apcomplexValue().scale()) - x.scale();
        if (digits >= THRESHOLD) {
          report(digits);
        }
      }
    } else if (engine.fMachineLoss >= 0L && number instanceof ComplexNum && part instanceof Num) {
      final ComplexNum z = (ComplexNum) number;
      final double x = ((Num) part).doubleValue();
      if (x != 0.0) {
        final double size =
            argument ? 1.0 : Math.max(Math.abs(z.reDoubleValue()), Math.abs(z.imDoubleValue()));
        reportMachine(engine, size, size, x);
      }
    }
    return part;
  }

  /** The largest {@link #spreadOfNumbers(IExpr)} for which an evaluation gets more digits. */
  private static final long MAX_SPREAD = 1000L;

  /** The digits at the end of a number which can be wrong through rounding. */
  private static final long ROUNDED_DIGITS = 5L;

  /**
   * Whether the value of a numeric function, which is a real number in the digits of the engine,
   * has an imaginary part which is too small for these digits, as
   * <code>(7+2*10^-35*I)^(1/3)</code> has. The value of <code>Im(Sqrt(Pi+I))</code> or of
   * <code>z*Conjugate(z)</code> is a real number with any number of digits.
   *
   * <p>
   * The expression is evaluated once more, with as many digits more as the exact numbers in it
   * differ in size.
   */
  public static boolean isImaginaryPartLost(IExpr expr, EvalEngine engine) {
    final long spread = spreadOfNumbers(expr);
    if (spread > MAX_SPREAD) {
      // not decided: no real number for certain
      return true;
    }
    final boolean numericMode = engine.isNumericMode();
    final long precision = engine.getNumericPrecision();
    final int figures = engine.getSignificantFigures();
    final long digits = 2 * (precision + spread);
    // the losses of this evaluation aren't those of an enclosing N(expr, p), and its messages
    // were printed by the evaluation before
    final long loss = engine.fPrecisionLoss;
    final boolean quiet = engine.isQuietMode();
    IExpr value;
    engine.fPrecisionLoss = -1L;
    engine.setQuietMode(true);
    try {
      engine.setNumericMode(true, digits, figures);
      value = engine.evalNumericFunctionNIL(expr);
    } finally {
      engine.setNumericMode(numericMode, precision, figures);
      engine.setQuietMode(quiet);
      engine.fPrecisionLoss = loss;
    }
    if (!(value instanceof ApcomplexNum)) {
      return false;
    }
    final Apcomplex z = ((ApcomplexNum) value).apcomplexValue();
    // an imaginary part in the last digits is a rounding error
    return z.imag().signum() != 0 && (z.real().signum() == 0
        || z.real().scale() - z.imag().scale() < digits - ROUNDED_DIGITS);
  }

  /**
   * The decimal digits by which the exact numbers in an expression differ in size, together with
   * <code>1</code>: <code>40</code> for <code>(5+3*10^-40*I)^(1/3)</code>. A part of a complex
   * number which comes from a small number in the expression is smaller than the other part by
   * about as many digits.
   */
  public static long spreadOfNumbers(IExpr expr) {
    final long[] range = new long[2];
    addSize(expr, range);
    return range[1] - range[0];
  }

  /**
   * The decimal digits before the radix point which the exact numbers in an expression can give its
   * terms, and which its sums can cancel: <code>200</code> for
   * <code>10^100*(10^100*Pi-Floor(10^100*Pi))</code>. A difference of such terms needs as many digits
   * more, which aren't lost by the evaluation of its functions.
   */
  public static long digitsOfNumbers(IExpr expr) {
    if (expr instanceof IComplex) {
      return Math.max(digitsOfNumbers(((IComplex) expr).re()),
          digitsOfNumbers(((IComplex) expr).im()));
    }
    if (expr instanceof IRational) {
      final long[] range = new long[2];
      addSize(expr, range);
      return range[1];
    }
    if (!expr.isAST()) {
      return 0L;
    }
    final IAST ast = (IAST) expr;
    if (ast.isPower() && ast.exponent().isInteger()) {
      final long exponent = ast.exponent().toLongDefault();
      return exponent > 0L && exponent < 1_000_000L ? exponent * digitsOfNumbers(ast.base()) : 0L;
    }
    long digits = 0L;
    for (int i = 1; i < ast.size(); i++) {
      final long size = digitsOfNumbers(ast.get(i));
      digits = ast.isTimes() ? digits + size : Math.max(digits, size);
    }
    return digits;
  }

  private static void addSize(IExpr expr, long[] range) {
    if (expr.isAST()) {
      ((IAST) expr).forEach(x -> addSize(x, range));
    } else if (expr instanceof IComplex) {
      addSize(((IComplex) expr).re(), range);
      addSize(((IComplex) expr).im(), range);
    } else if (expr instanceof IRational && !expr.isZero()) {
      final IRational q = (IRational) expr;
      // log10(2) decimal digits per binary digit
      final long size = Math.round((q.toBigNumerator().bitLength()
          - (long) q.toBigDenominator().bitLength()) * 0.30103);
      range[0] = Math.min(range[0], size);
      range[1] = Math.max(range[1], size);
    }
  }

  /**
   * Report the digits which a periodic function loses: those which its argument has before the
   * radix point, <code>Sin(10^30+1/3)</code>.
   *
   * @param argument the real argument of a circular function, or the imaginary part of the
   *        argument of an exponential or hyperbolic function
   */
  public static void periodic(Apfloat argument) {
    if (argument.signum() != 0) {
      final long digits = argument.scale();
      if (digits >= THRESHOLD) {
        report(digits);
        final EvalEngine engine = EvalEngine.get();
        if (engine.fPrecisionLoss >= 0L) {
          if (digits > engine.fPeriodicLoss) {
            engine.fPeriodicLoss = digits;
          }
          // An exact integer keeps all its digits beyond the precision, 7^90 with 20 digits.
          // Fewer stored digits than before the radix point are a rounded argument.
          if (digits > engine.fPeriodicRounded
              && argument.precision(Apfloat.INFINITE).size() < digits) {
            engine.fPeriodicRounded = digits;
          }
        }
      }
    }
  }
}
