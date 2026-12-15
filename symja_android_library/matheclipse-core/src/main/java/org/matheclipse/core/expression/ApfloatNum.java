package org.matheclipse.core.expression;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.external.apfloat.ApcomplexExpIntegralMath;
import org.matheclipse.external.apfloat.ApfloatRounding;
import org.matheclipse.external.apfloat.ApfloatSignificance;
import org.matheclipse.external.apfloat.HypergeometricUWorkaround;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.NumericComputationException;
import org.apfloat.OverflowException;
import org.matheclipse.external.apfloat.ApcomplexEllipticMath;
import org.matheclipse.external.apfloat.ApcomplexBesselMath;
import org.matheclipse.external.apfloat.ApcomplexBetaMath;
import org.matheclipse.external.apfloat.ApcomplexTrigMath;
import org.matheclipse.external.apfloat.ApfloatTrigMath;
import org.matheclipse.external.apfloat.ApcomplexZetaMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBigNumber;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.visit.IVisitor;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.IVisitorInt;
import org.matheclipse.core.visit.IVisitorLong;
import org.matheclipse.parser.client.ParserConfig;

/**
 * <code>INum</code> implementation which wraps a {@link Apfloat} value to represent a numeric
 * floating-point number.
 */
public class ApfloatNum implements INum {

  /** */
  private static final long serialVersionUID = 2500259920655377884L;

  public static final Apint MINUS_ONE = new Apint(-1);

  public static final Apint TWO = new Apint(2);

  public static Apfloat apfloatRint(Apfloat fApfloat) {
    if (fApfloat.scale() > 0) {
      return ApfloatMath.roundToPrecision(fApfloat, fApfloat.scale(), Config.ROUNDING_MODE);
    }
    if (ApfloatMath.abs(fApfloat).compareTo(new Apfloat("0.5")) <= 0) {
      return Apfloat.ZERO;
    }
    return ApfloatMath.copySign(Apfloat.ONE, fApfloat);
  }

  public static void checkHypergeometric2F1(Apfloat a, Apfloat b, Apfloat x)
      throws ArithmeticException {
    // With real a, b and c the result is real if z <= 1 except if it's a polynomial, in which case
    // it's always real (nb. additional checks might throw an exception later)
    if (x.compareTo(Apfloat.ONE) > 0 && maxNonPositiveInteger(a, b) == null) {
      throw new ApfloatArithmeticException("Result would be complex", "complex");
    }
  }

  public static String fullFormString(Apfloat apfloat) {
    return fullFormString(apfloat, null);
  }

  /**
   * The InputForm of a number with the precision mark <code>precisionMark</code>, or the precision
   * of the value if it is <code>null</code>.
   */
  private static String fullFormString(Apfloat apfloat, String precisionMark) {
    // the last digit rounded with the digits stored beyond the precision, not cut off
    apfloat = ApfloatRounding.roundToPrecision(apfloat);
    String str = apfloat.toString();
    String precision =
        precisionMark != null ? precisionMark : Long.toString(apfloat.precision());
    if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      int indx = str.indexOf("e");
      if (indx > 0) {
        str = str.substring(0, indx) + "`" + precision + "*^" + str.substring(indx + 1);
      } else {
        str = str + "`" + precision;
      }
    }
    return str;
  }

  /**
   * The <code>n</code>-th root <code>base^(1/n)</code> of an exact number <code>base</code> whose
   * machine value is out of the double range, computed with Apfloat values.
   *
   * @param powerAST2 "binary {@link S#Power} function"
   * @param engine the {@link EvalEngine} to use for evaluation
   * @return <code>F.NIL</code> if <code>powerAST2</code> isn't such a root
   */
  public static @AllowNIL IExpr intPowerFractionNumeric(IAST powerAST2, EvalEngine engine) {
    final IExpr base = powerAST2.base();
    final IExpr exponent = powerAST2.exponent();
    if ((base instanceof IBigNumber) && exponent.isFraction()) {
      final int nthRoot = ((IFraction) exponent).toIntRoot();
      if (F.isPresent(nthRoot)) {
        long oldPrecision = engine.getNumericPrecision();
        try {
          engine.setNumericPrecision(ParserConfig.MACHINE_PRECISION * 2);
          if (base.isRational()) {
            IRational ratBase = (IRational) base;
            final double fNum = base.evalfNaN();
            if (!Double.isFinite(fNum) || fNum <= Double.MIN_VALUE || fNum >= Double.MAX_VALUE) {
              if (ratBase.isPositive()) {
                // out of the double range the root is an arbitrary precision number of machine
                // precision, like every other machine overflow
                return machineOrPromoted(ratBase.apfloatNumValue().rootN(nthRoot).apfloatValue());
              } else if (ratBase.isNegative()) {
                ApcomplexNum apcomplex = ratBase.apcomplexNumValue();
                return F.complexNum(apcomplex.rootN(nthRoot).evalfc());
              }
            }
          } else if (base.isComplex()) {
            final IComplex cmpBase = (IComplex) base;
            org.hipparchus.complex.Complex fComplex = base.evalfc();
            if (!fComplex.isFinite()) {
              ApcomplexNum apcomplex = cmpBase.apcomplexNumValue();
              return F.complexNum(apcomplex.rootN(nthRoot).evalfc());
            }
          }
        } finally {
          engine.setNumericPrecision(oldPrecision);
        }
      }
    }
    return F.NIL;
  }

  private static Apfloat maxNonPositiveInteger(Apcomplex... a) {
    return Arrays.stream(a).filter(Apcomplex::isInteger).map(Apcomplex::real)
        .filter(x -> x.signum() <= 0).reduce(ApfloatMath::max).orElse(null);
  }

  /**
   * <code>radians * (180 / Pi)</code>
   *
   * @param radians
   * @param h
   * @return
   */
  static Apfloat toDegrees(Apfloat radians, FixedPrecisionApfloatHelper h) {
    return h.divide(h.multiply(radians, new Apfloat(180)), h.pi());
  }

  /**
   * <code>degrees * (Pi / 180)</code>
   *
   * @param degrees
   * @param h
   * @return
   */
  static Apfloat toRadians(Apfloat degrees, FixedPrecisionApfloatHelper h) {
    return h.divide(h.multiply(degrees, h.pi()), new Apfloat(180));
  }

  public static ApfloatNum valueOf(final Apfloat value) {
    return new ApfloatNum(value);
  }

  /**
   * A machine precision result which may lie outside the double range: the machine number of
   * <code>value</code>, or the arbitrary precision number of machine precision if
   * <code>value</code> is too large for a double or too small to be one which isn't zero.
   */
  public static INum machineOrPromoted(final Apfloat value) {
    final double d = nearestDouble(value);
    if (Double.isInfinite(d) || (d == 0.0 && value.signum() != 0)) {
      return valueOf(value.precision(ParserConfig.MACHINE_PRECISION));
    }
    return F.num(d);
  }

  /**
   * A result of machine numbers which may lie outside the double range and whose relative error is
   * the absolute error of its logarithm, like <code>Exp(x)</code> of a machine number
   * <code>x</code>: the machine number of <code>value</code>, or an arbitrary precision number with
   * the precision of a machine number less <code>Log10(Abs(Log(value)))</code> digits.
   * <code>Gamma(250.0)</code> has the precision <code>12.9</code>.
   *
   * @return <code>Overflow()</code> if not one bit of the value is left
   */
  public static IExpr machineOrPromotedByLog(final Apfloat value) {
    final INum result = machineOrPromoted(value);
    if (!(result instanceof ApfloatNum)) {
      return result;
    }
    return promotedByLog(value, ApfloatMath.log(ApfloatMath.abs(value)).doubleValue());
  }

  /**
   * The arbitrary precision number of a machine precision <code>value</code> beyond the double
   * range, whose logarithm <code>logValue</code> carries the error of a machine number: the
   * relative error of the value is the absolute error of the logarithm.
   *
   * @param value a number beyond the double range
   * @param logValue <code>Log(Abs(value))</code>
   * @return <code>Overflow()</code> if not one bit of the value is left
   */
  public static IExpr promotedByLog(final Apfloat value, final double logValue) {
    final double bits = MACHINE_BITS - Math.log(Math.abs(logValue)) / Math.log(2.0);
    if (!(bits > 0.0)) {
      return F.Overflow();
    }
    return valueOf(value.precision(ParserConfig.MACHINE_PRECISION),
        Math.min(bitsToDigits(bits), ParserConfig.MACHINE_PRECISION_DOUBLE));
  }

  /**
   * The quotient of two integers as an arbitrary precision number of machine precision: the
   * machine precision value of a rational number beyond the double range.
   */
  public static ApfloatNum promoted(final BigInteger numerator, final BigInteger denominator) {
    final long precision = ParserConfig.MACHINE_PRECISION;
    Apfloat n = apfloatOf(numerator, precision);
    return valueOf(denominator.equals(BigInteger.ONE) ? n
        : n.divide(apfloatOf(denominator, precision)));
  }

  /**
   * The literal <code>mantissa*^exponent</code> as an arbitrary precision number of machine
   * precision: a literal like <code>1.*^400</code>, which is beyond the double range.
   *
   * @param precision the precision of the literal, at least the machine precision
   */
  public static ApfloatNum promotedLiteral(final String mantissa, final long exponent,
      final long precision) {
    Apfloat value = new Apfloat(mantissa, Math.max(precision, ParserConfig.MACHINE_PRECISION));
    value = exponent == 0 ? value : ApfloatMath.scale(value, exponent);
    if (precision <= ParserConfig.MACHINE_PRECISION) {
      // the digits of a machine number: the precision is the one of a machine number, the real
      // number log10(2^53)
      return valueOf(value, ParserConfig.MACHINE_PRECISION_DOUBLE);
    }
    return valueOf(value);
  }

  public static ApfloatNum valueOf(final BigInteger numerator) {
    // the value of an exact integer
    ApfloatNum result = new ApfloatNum(numerator);
    result.fSignificance = EXACT;
    return result;
  }

  /** From this many bits beyond the precision on, an integer is cut before it is converted. */
  private static final int LONG_INTEGER_BITS = 4096;

  /**
   * An integer as an arbitrary precision number of the given precision. A very long integer is cut
   * to that precision first: apfloat would build all its digits, and beyond its memory limit ask
   * for file storage, which is disabled - <code>N(3^(10^6), 20)</code>.
   *
   * @param value the integer
   * @param precision the precision of the result
   */
  public static Apfloat apfloatOf(final BigInteger value, final long precision) {
    if (precision == Apfloat.INFINITE || precision > Integer.MAX_VALUE / 8) {
      return new Apfloat(value, precision);
    }
    final long bits = value.bitLength();
    if (bits <= Math.ceil(precision * 3.3219280948873626) + LONG_INTEGER_BITS) {
      return new Apfloat(value, precision);
    }
    // The leading decimal digits, some more than the precision, are the quotient by a power of
    // ten: cutting bits instead would turn 10^(10^6)+1 into 9.99...
    final long digits = (long) (bits * 0.30102999566398120);
    final int drop = (int) (digits - precision - 20);
    Apfloat leading = new Apfloat(value.divide(BigInteger.TEN.pow(drop)), precision);
    return ApfloatMath.scale(leading, drop);
  }

  public static ApfloatNum valueOf(final BigInteger numerator, final BigInteger denominator) {
    FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    Apfloat n = apfloatOf(numerator, h.precision());
    Apfloat d = apfloatOf(denominator, h.precision());
    // the value of an exact fraction
    return exact(h.divide(n, d));
  }

  /**
   * Create a new instance.
   *
   * @param value
   * @return
   */

  /** See {@link NumberUtil#apfloatOf(double)}. */
  private static Apfloat apfloatOf(final double value) {
    return NumberUtil.apfloatOf(value);
  }

  /**
   * A machine double as the binary number it is, with <code>digits</code> digits.
   *
   * @see NumberUtil#apfloatOf(double, long)
   */
  public static Apfloat apfloatOf(final double value, final long digits) {
    return NumberUtil.apfloatOf(value, digits);
  }

  public static ApfloatNum valueOf(final double value) {
    if (!Double.isFinite(value)) {
      // Apfloat has no representation for an infinity or a NaN, and answers a NumberFormatException
      // which none of the paths reaching here expect - arithmetic between an ApfloatNum and a
      // machine Num mostly, as in ApfloatNum#times. Raising it as a Symja exception instead means
      // EvalEngine#evalASTBuiltinFunction turns it into a message and an unevaluated result, the
      // same treatment Num#apfloatValue() already gets.
      throw new SymjaMathException(
          "cannot convert " + value + " into an arbitrary precision number");
    }
    // a machine number is taken as the binary number it is
    return machine(apfloatOf(value));
  }

  public static ApfloatNum valueOf(final String value, long precision) {
    return new ApfloatNum(value, precision);
  }

  Apfloat fApfloat;

  /** The precision is the one of {@link #fApfloat}, as before significance arithmetic. */
  private static final byte UNTRACKED = 0;

  /** The decimal precision is {@link #fDigits}, a real number. */
  private static final byte TRACKED = 1;

  /**
   * The value of an exact number (an integer, a fraction, a constant, a machine number taken as the
   * binary number it is), converted for a numeric calculation: it adds no error.
   */
  private static final byte EXACT = 2;

  /** A zero whose accuracy is {@link #fDigits}: a sum whose digits all cancelled. */
  private static final byte ZERO_ACCURACY = 3;

  /**
   * A machine number, or a result of machine numbers and exact numbers: it adds no error, as the
   * binary number it is, but <code>N</code> doesn't give it more digits.
   */
  private static final byte MACHINE = 4;

  /**
   * What {@link #fDigits} means, see {@link #UNTRACKED}, {@link #TRACKED}, {@link #EXACT} and
   * {@link #ZERO_ACCURACY}. The default <code>0</code> keeps numbers serialized before significance
   * arithmetic as they were.
   */
  private byte fSignificance = UNTRACKED;

  /** The decimal precision of a {@link #TRACKED} number, the accuracy of a {@link #ZERO_ACCURACY}. */
  private double fDigits;

  /**
   * The least number of digits a {@link #TRACKED} number keeps of its value, also if its precision
   * is lower: about 64 bits. <code>1.5`20 - 1.4`2</code> is calculated with <code>1.4</code>, not
   * with the value rounded to two digits, and <code>Accuracy(3.1416`2)</code> is the one of
   * <code>3.1416</code>.
   */
  public static final long MIN_STORED_DIGITS = 20L;

  /**
   * The value with up to {@link #MIN_STORED_DIGITS} digits, if the precision has fewer: the
   * calculations use it, while the output and every test of the value see {@link #fApfloat}, the
   * value rounded to the precision. <code>null</code> if the value has no more digits.
   */
  private Apfloat fExtended;

  /**
   * An arbitrary-precision number of the decimal precision <code>precision10</code>, a real
   * number: <code>1.5`20.3</code> has the precision <code>20.3</code>. The value keeps the digits it
   * has; only its precision mark is set, to the nearest integer, which is the number of digits shown.
   *
   * @param value a number which is not zero
   * @param precision10 the decimal precision, <code>Infinity</code> for the value of an exact number
   */
  public static ApfloatNum valueOf(final Apfloat value, final double precision10) {
    if (Double.isInfinite(precision10) && precision10 > 0) {
      return exact(value);
    }
    // the digits shown: 30.04 shows 30, 20.6 shows 21
    final long digits = Math.max(1L, Math.round(precision10));
    ApfloatNum result = new ApfloatNum(value.precision(digits));
    result.fSignificance = TRACKED;
    result.fDigits = precision10;
    final long stored = value.precision();
    if (digits < MIN_STORED_DIGITS && stored > digits) {
      result.fExtended = value.precision(Math.min(stored, MIN_STORED_DIGITS));
    }
    return result;
  }

  /**
   * A zero of the given accuracy: <code>0``20</code>, the difference of two equal numbers which are
   * known to 20 digits behind the decimal point.
   *
   * @param accuracy10 the decimal accuracy
   */
  public static ApfloatNum zero(final double accuracy10) {
    if (Double.isInfinite(accuracy10) && accuracy10 > 0) {
      return exact(Apfloat.ZERO);
    }
    ApfloatNum result = new ApfloatNum(Apfloat.ZERO);
    result.fSignificance = ZERO_ACCURACY;
    result.fDigits = accuracy10;
    return result;
  }

  /** The value of a machine number, or of a result of machine and exact numbers. */
  private static ApfloatNum machine(final Apfloat value) {
    ApfloatNum result = new ApfloatNum(value.precision() > ParserConfig.MACHINE_PRECISION
        ? value.precision(ParserConfig.MACHINE_PRECISION)
        : value);
    result.fSignificance = MACHINE;
    return result;
  }

  /** The number of bits of a machine number. */
  public static final int MACHINE_BITS = 53;

  /** <code>Log2(10)</code>, the bits of one decimal digit. */
  private static final double LOG2_10 = 3.321928094887362;

  /** The decimal precision of the given number of bits: 53 bits are 15.954589770191005 digits. */
  public static double bitsToDigits(double bits) {
    return bits / LOG2_10;
  }

  /** Test if <code>operand</code> is a machine number or the value of one. */
  private static boolean isMachine(final Object operand) {
    return operand instanceof Num || operand instanceof Double
        || (operand instanceof ApfloatNum && ((ApfloatNum) operand).fSignificance == MACHINE);
  }

  /**
   * The value of an exact number for a numeric calculation; it adds no error to the results of the
   * calculation.
   */
  public static ApfloatNum exact(final Apfloat value) {
    ApfloatNum result = new ApfloatNum(value);
    result.fSignificance = EXACT;
    return result;
  }

  /**
   * The decimal precision, a real number: the precision of a number of a given precision and of
   * the results of significance arithmetic, <code>0</code> for a zero of a given accuracy, else the
   * precision of the arbitrary-precision value.
   *
   * @return <code>Infinity</code> for a value without a precision limit
   */
  public double precision10() {
    switch (fSignificance) {
      case TRACKED:
        return fDigits;
      case ZERO_ACCURACY:
        return 0.0;
      default:
        final long precision = fApfloat.precision();
        return precision == Apfloat.INFINITE ? Double.POSITIVE_INFINITY : precision;
    }
  }

  /**
   * The decimal accuracy of a zero of a given accuracy.
   *
   * @return <code>NaN</code> if this is not such a zero
   */
  public double zeroAccuracy10() {
    return fSignificance == ZERO_ACCURACY ? fDigits : Double.NaN;
  }

  /**
   * The value for calculations: with the digits stored beyond the precision of a number of a low
   * precision, see {@link #MIN_STORED_DIGITS}.
   */
  public Apfloat extendedValue() {
    return fExtended != null ? fExtended : fApfloat;
  }

  /**
   * The output form of a zero of a given accuracy: the exponent is the one of the first digit
   * which isn't known, <code>-Floor(accuracy)</code>, so <code>0``20.5</code> is
   * <code>0.0*10^-20</code>, and <code>0``-5</code> is <code>0.0*10^5</code>.
   *
   * @return <code>null</code> if this number is not a zero of a given accuracy
   */
  public String zeroAccuracyOutputString() {
    if (fSignificance != ZERO_ACCURACY) {
      return null;
    }
    final long exponent = (long) -Math.floor(fDigits);
    if (exponent == 0L) {
      return "0.0";
    }
    return "0.0*10^" + exponent;
  }

  /**
   * Test if this is the value of an exact number in a numeric calculation, see
   * {@link #exact(Apfloat)}: the exact zero times a number of a precision of its own is the exact
   * zero.
   */
  public boolean isExactValue() {
    return fSignificance == EXACT;
  }

  /**
   * Test if this is the value of a machine number, or of a result of machine and exact numbers:
   * the exact zero times it is the machine zero.
   */
  public boolean isMachineValue() {
    return fSignificance == MACHINE;
  }

  /** Test if the value has digits stored beyond its precision, see {@link #extendedValue()}. */
  public boolean hasExtendedValue() {
    return fExtended != null;
  }

  /** The value of an operand for calculations, see {@link #extendedValue()}. */
  private static Apfloat extendedValue(final IReal operand) {
    return operand instanceof ApfloatNum ? ((ApfloatNum) operand).extendedValue()
        : operand.apfloatValue();
  }

  /** Test if this number has a precision or accuracy of its own, see {@link #precision10()}. */
  public boolean isSignificanceTracked() {
    return fSignificance == TRACKED || fSignificance == ZERO_ACCURACY;
  }

  /**
   * The precision of this number as the argument of a calculation: <code>Infinity</code> for the
   * value of an exact number, see {@link #exact(Apfloat)}.
   */
  public double significancePrecision() {
    return errorPrecision();
  }

  /**
   * The accuracy of this number as the argument of a calculation: <code>Infinity</code> for the
   * value of an exact or a machine number, the accuracy of a zero of a given accuracy.
   */
  public double significanceAccuracy() {
    return errorAccuracy();
  }

  /** The precision for the error of a calculation: <code>Infinity</code> for an exact value. */
  private double errorPrecision() {
    switch (fSignificance) {
      case TRACKED:
        return fDigits;
      case EXACT:
      case MACHINE:
        return Double.POSITIVE_INFINITY;
      case ZERO_ACCURACY:
        return 0.0;
      default:
        final long precision = fApfloat.precision();
        return precision == Apfloat.INFINITE ? Double.POSITIVE_INFINITY : precision;
    }
  }

  /** The accuracy for the error of a calculation: <code>Infinity</code> for an exact value. */
  private double errorAccuracy() {
    if (fSignificance == ZERO_ACCURACY) {
      return fDigits;
    }
    if (fApfloat.signum() == 0) {
      return Double.POSITIVE_INFINITY;
    }
    return errorPrecision() - ApfloatSignificance.log10Abs(extendedValue());
  }

  /**
   * The accuracy of an operand for the error of a calculation: exact numbers and machine numbers,
   * which are taken as the binary numbers they are, add no error.
   */
  private static double errorAccuracy(final Object operand) {
    return operand instanceof ApfloatNum ? ((ApfloatNum) operand).errorAccuracy()
        : Double.POSITIVE_INFINITY;
  }

  /** The precision of an operand for the error of a calculation, see {@link #errorAccuracy(Object)}. */
  private static double errorPrecision(final Object operand) {
    return operand instanceof ApfloatNum ? ((ApfloatNum) operand).errorPrecision()
        : Double.POSITIVE_INFINITY;
  }

  /**
   * The sum <code>value</code> of terms with the given accuracies: the absolute errors add.
   */
  private static ApfloatNum sumResult(final Apfloat value, final double accuracy1,
      final double accuracy2, final boolean machine) {
    final EvalEngine engine = EvalEngine.get();
    if (engine.isSignificanceSuspended()) {
      return valueOf(value);
    }
    final double accuracy = ApfloatSignificance.sumAccuracy(accuracy1, accuracy2);
    if (Double.isInfinite(accuracy) || Double.isNaN(accuracy)) {
      return machine ? machine(value) : exact(value);
    }
    if (value.signum() == 0) {
      return zero(accuracy);
    }
    final double precision = accuracy + ApfloatSignificance.log10Abs(value);
    if (precision <= 0.0) {
      // not one digit of the sum is known
      return zero(accuracy);
    }
    return valueOf(value, engine.boundedPrecision(precision));
  }

  /**
   * The product or quotient <code>value</code> of this number and <code>operand</code>: the
   * relative errors add. A zero of a given accuracy keeps an accuracy.
   */
  private ApfloatNum productResult(final Apfloat value, final Object operand) {
    final EvalEngine engine = EvalEngine.get();
    if (engine.isSignificanceSuspended()) {
      return valueOf(value);
    }
    final boolean thisZero = fSignificance == ZERO_ACCURACY;
    final boolean thatZero =
        operand instanceof ApfloatNum && ((ApfloatNum) operand).fSignificance == ZERO_ACCURACY;
    if (thisZero || thatZero) {
      if (thisZero && thatZero) {
        return zero(fDigits + ((ApfloatNum) operand).fDigits);
      }
      final Apfloat factor = thisZero ? operandValue(operand) : fApfloat;
      final double accuracy = thisZero ? fDigits : ((ApfloatNum) operand).fDigits;
      if (factor == null || factor.signum() == 0) {
        return exact(Apfloat.ZERO);
      }
      return zero(accuracy - ApfloatSignificance.log10Abs(factor));
    }
    final double precision =
        ApfloatSignificance.productPrecision(errorPrecision(), errorPrecision(operand));
    if (Double.isInfinite(precision) || Double.isNaN(precision)) {
      return fSignificance == MACHINE || isMachine(operand) ? machine(value) : exact(value);
    }
    if (value.signum() == 0) {
      return exact(value);
    }
    if (precision <= 0.0) {
      return zero(precision - ApfloatSignificance.log10Abs(value));
    }
    return valueOf(value, engine.boundedPrecision(precision));
  }

  /** The value of a real operand, or <code>null</code>. */
  private static Apfloat operandValue(final Object operand) {
    if (operand instanceof IReal) {
      return ((IReal) operand).apfloatValue();
    }
    if (operand instanceof Apfloat) {
      return (Apfloat) operand;
    }
    if (operand instanceof Double) {
      return apfloatOf(((Double) operand).doubleValue());
    }
    return null;
  }

  /**
   * This number as a result of <code>N(expr, precision)</code>: of the requested precision, or of
   * its own if that is lower, see {@link #precision10()}.
   *
   * @param precision the requested decimal precision
   */
  public ApfloatNum withRequestedPrecision(final double precision) {
    if (fSignificance == ZERO_ACCURACY || fSignificance == MACHINE || fApfloat.signum() == 0) {
      return this;
    }
    if (fSignificance == TRACKED && fDigits <= precision) {
      return this;
    }
    if (fSignificance == UNTRACKED && fApfloat.precision() < Math.round(precision)) {
      // fewer digits than asked for: they are not made up
      return this;
    }
    return valueOf(extendedValue(), precision);
  }

  /**
   * This number as a result of <code>N(expr, 0)</code>: a zero whose accuracy is
   * <code>-Log10(Abs(x))</code>, the place of the first digit of the number, which isn't known. A
   * machine number keeps its value.
   */
  public ApfloatNum withZeroPrecision() {
    if (fSignificance == ZERO_ACCURACY || fSignificance == MACHINE || fApfloat.signum() == 0) {
      return this;
    }
    return zero(-roundedLog10Abs(extendedValue()));
  }

  /**
   * <code>Log10(Abs(x))</code> of a nonzero number rounded once to a double: taken from the stored
   * digits with guard digits, not from the logarithm of <code>x</code> already rounded to a machine
   * number, which can be an ulp off.
   *
   * @param x a nonzero number
   */
  public static double roundedLog10Abs(final Apfloat x) {
    // more digits than MAX_LOG_DIGITS change the double only for a number within 10^-90 of 1
    final long precision = x.precision() == Apfloat.INFINITE ? ZERO_PRECISION_LOG_DIGITS
        : Math.min(Math.max(x.precision(), ZERO_PRECISION_LOG_DIGITS), MAX_LOG_DIGITS);
    final Apfloat value = ApfloatMath.abs(x).precision(precision);
    // the integer part of the logarithm needs digits of its own beyond the ones of the fraction
    final long digits =
        precision + Math.max(1L, (long) Math.ceil(Math.log10(Math.abs(value.scale()) + 1.0)));
    return nearestDouble(ApfloatMath.log(value.precision(digits), new Apfloat(10, digits)));
  }

  /** The working digits of {@link #roundedLog10Abs(Apfloat)}. */
  private static final long ZERO_PRECISION_LOG_DIGITS = 30;

  /** The most digits of the argument {@link #roundedLog10Abs(Apfloat)} works with. */
  private static final long MAX_LOG_DIGITS = 110;

  /**
   * This number with a precision of at most <code>precision</code>: the value of a numeric function
   * without condition numbers, whose arguments have that precision.
   *
   * @param precision the decimal precision
   */
  public ApfloatNum withMaximumPrecision(final double precision) {
    if (fSignificance == ZERO_ACCURACY || fApfloat.signum() == 0) {
      return this;
    }
    if (fSignificance == TRACKED && fDigits <= precision) {
      return this;
    }
    final long digits = extendedValue().precision();
    return valueOf(extendedValue(),
        digits == Apfloat.INFINITE ? precision : Math.min(precision, digits));
  }

  /** This value as the value of an exact number, see {@link #EXACT}. */
  public ApfloatNum asExact() {
    if (fSignificance == EXACT) {
      return this;
    }
    return exact(fApfloat);
  }

  /**
   * <code>value</code> with the significance of this number: a sign flip, an absolute value.
   *
   * @param value the new value
   * @param extendedOf the same operation for the digits stored beyond the precision
   */
  private ApfloatNum sameSignificance(final Apfloat value,
      final UnaryOperator<Apfloat> extendedOf) {
    ApfloatNum result = new ApfloatNum(value);
    result.fSignificance = fSignificance;
    result.fDigits = fDigits;
    if (fExtended != null) {
      result.fExtended = extendedOf.apply(fExtended);
    }
    return result;
  }

  /**
   * The helper for calculations with this number: the engine's while a precision is set, else one
   * of this number's precision - see {@link EvalEngine#getApfloat(long)}.
   */
  private FixedPrecisionApfloatHelper h() {
    if (fApfloat == null) {
      // while the number is constructed
      return EvalEngine.getApfloat();
    }
    return EvalEngine.getApfloat(fApfloat.precision());
  }

  private ApfloatNum(final Apfloat value) {
    fApfloat = value;
  }

  private ApfloatNum(final BigInteger value) {
    fApfloat = apfloatOf(value, h().precision());
  }

  private ApfloatNum(final String value, long precision) {
    fApfloat = new Apfloat(value, precision);
  }

  /** {@inheritDoc} */
  @Override
  public ApfloatNum abs() {
    // CPD-OFF numeric special-function dispatch per number type
    return sameSignificance(h().abs(fApfloat), ApfloatMath::abs);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr accept(IVisitor visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public boolean accept(IVisitorBoolean visitor) {
    return visitor.visit(this);
  }

  /** {@inheritDoc} */
  @Override
  public int accept(IVisitorInt visitor) {
    return visitor.visit(this);
  }

  @Override
  public long accept(IVisitorLong visitor) {
    return visitor.visit(this);
  }

  @Override
  public IInexactNumber acos() {
    if (fApfloat.compareTo(Apfloat.ONE) == 1 //
    // CPD-ON
        || fApfloat.compareTo(new Apint(-1)) == -1) {
      return F.complexNum(ApcomplexMath.acos(new Apcomplex(fApfloat)));
    }
    return valueOf(inverseCircular(fApfloat, true, h()));
  }

  /**
   * ArcSin or ArcCos of a number between -1 and 1. Next to 1 and -1 the functions behave like the
   * square root of the distance to them, and apfloat calculates them from that distance with the
   * digits which the number has left of it: <code>1-10^-30</code> at 48 digits gave 20. The
   * digits which the distance starts later than the number are added to the working precision,
   * with the argument as the exact number it reads.
   *
   * @param arcCos <code>true</code> for ArcCos, <code>false</code> for ArcSin
   */
  public static Apfloat inverseCircular(Apfloat x, boolean arcCos, FixedPrecisionApfloatHelper h) {
    final long precision = x.precision();
    if (x.signum() != 0 && precision != Apfloat.INFINITE) {
      final Apfloat distance = Apfloat.ONE.subtract(ApfloatMath.abs(x));
      if (distance.signum() > 0 && distance.scale() < 0) {
        final long working = precision - distance.scale() + 3;
        final Apfloat extended = x.precision(working);
        return (arcCos ? ApfloatMath.acos(extended) : ApfloatMath.asin(extended))
            .precision(precision);
      }
    }
    return arcCos ? h.acos(x) : h.asin(x);
  }

  @Override
  public ApfloatNum acosh() {
    return valueOf(h().acosh(fApfloat));
  }

  /** The sum with a real number; the digits which cancel are reported to {@link PrecisionLoss}. */
  private Apfloat sum(Apfloat that, boolean widen) {
    final Apfloat value = sumOperand(this);
    return PrecisionLoss.sum(value, that, sumHelper(value, that, widen).add(value, that));
  }

  /** The difference to a real number; the digits which cancel are reported. */
  private Apfloat difference(Apfloat that, boolean widen) {
    final Apfloat value = sumOperand(this);
    return PrecisionLoss.sum(value, that, sumHelper(value, that, widen).subtract(value, that));
  }

  /**
   * The helper for the sum of <code>value</code> and <code>that</code>: with enough digits to
   * reach from the leading digit of the larger term down to the last stored digit of the terms, so
   * that <code>N(1/2,30) + 2^200</code> keeps the digits of <code>1/2</code> and the difference to
   * <code>2^200</code> is <code>0.5</code> again. Only a sum whose precision is tracked gets more
   * digits: its result is rounded to the digits which are known.
   */
  private FixedPrecisionApfloatHelper sumHelper(final Apfloat value, final Apfloat that,
      final boolean widen) {
    if (!widen || value.signum() == 0 || that.signum() == 0
        || EvalEngine.get().isSignificanceSuspended()) {
      return h();
    }
    long lastDigit = Long.MAX_VALUE;
    // the digits of an exact term cost no more than the term itself
    long limit = Config.MAX_PRECISION_APFLOAT;
    for (Apfloat term : new Apfloat[] {value, that}) {
      if (term.precision() == Apfloat.INFINITE) {
        limit += term.size();
      } else {
        lastDigit = Math.min(lastDigit, term.scale() - term.precision());
      }
    }
    if (lastDigit == Long.MAX_VALUE) {
      return h();
    }
    final long digits = Math.max(value.scale(), that.scale()) + 1 - lastDigit;
    final FixedPrecisionApfloatHelper helper = h();
    if (digits <= helper.precision() || digits > limit) {
      return helper;
    }
    return new FixedPrecisionApfloatHelper(digits);
  }

  /**
   * Test if a sum with <code>operand</code> is calculated with the digits of both terms, see
   * {@link #sumHelper(Apfloat, Apfloat, boolean)}: not for a machine number, and only if one of the
   * terms has a tracked precision.
   */
  private boolean widensSum(final boolean machine, final Object operand) {
    return !machine && (isSignificanceTracked() || (operand instanceof ApfloatNum
        && ((ApfloatNum) operand).isSignificanceTracked()));
  }

  /**
   * The value of a term of a sum: an exact integer, which a numeric evaluation stores with the
   * precision of the engine, with all its digits.
   */
  private static Apfloat sumOperand(final IReal operand) {
    if (operand instanceof ApfloatNum) {
      final ApfloatNum number = (ApfloatNum) operand;
      final Apfloat value = number.extendedValue();
      if (number.fSignificance == EXACT && value.precision() != Apfloat.INFINITE
          && value.isInteger()) {
        return value.precision(Apfloat.INFINITE);
      }
      return value;
    }
    return operand.apfloatValue();
  }

  /** The difference to a complex number; the digits which cancel are reported. */
  private Apcomplex difference(Apcomplex that) {
    return PrecisionLoss.sum(fApfloat, that, h().subtract(fApfloat, that));
  }

  @Override
  public IExpr add(double value) {
    return sumResult(sum(apfloatOf(value), false), errorAccuracy(), Double.POSITIVE_INFINITY, true);
  }

  @Override
  public INum add(final INum value) {
    final boolean machine = fSignificance == MACHINE || isMachine(value);
    return sumResult(sum(sumOperand(value), widensSum(machine, value)), errorAccuracy(),
        errorAccuracy(value), machine);
  }

  @Override
  public IReal add(IReal value) {
    // Bypass INum's default, which narrows the operand to a machine double.
    return (IReal) plus((INumber) value);
  }

  @Override
  public IExpr agm(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().agm(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      return F.complexNum(h().agm(fApfloat, ((INumber) arg2).apcomplexValue()));
    }
    return INum.super.agm(arg2);
  }

  /**
   * An Airy function of this number. The functions of a negative argument oscillate with the phase
   * <code>2/3*Abs(x)^(3/2)</code>, whose digits in front of the decimal point are no digits of the
   * result: the argument is taken with as many more.
   *
   * @return {@link F#NIL} if no digit of the value is left
   */
  private IExpr airy(UnaryOperator<Apfloat> function, UnaryOperator<Apfloat> helperFunction) {
    try {
      if (fApfloat.signum() >= 0 || fApfloat.scale() <= 0) {
        return valueOf(helperFunction.apply(fApfloat));
      }
      final long precision = fApfloat.precision();
      // the library takes twice the digits of the phase, which has 3/2 of those of the argument
      final long phaseDigits = 3 * fApfloat.scale() + 10;
      Apfloat value = function.apply(fApfloat.precision(precision + phaseDigits));
      return valueOf(value.precision() > precision ? value.precision(precision) : value);
    } catch (LossOfPrecisionException lope) {
      return F.NIL;
    }
  }

  @Override
  public IExpr airyAi() {
    return airy(ApfloatMath::airyAi, x -> h().airyAi(x));
  }

  @Override
  public IExpr airyAiPrime() {
    return airy(ApfloatMath::airyAiPrime, x -> h().airyAiPrime(x));
  }

  @Override
  public IExpr airyBi() {
    return airy(ApfloatMath::airyBi, x -> h().airyBi(x));
  }

  @Override
  public IExpr airyBiPrime() {
    return airy(ApfloatMath::airyBiPrime, x -> h().airyBiPrime(x));
  }

  @Override
  public IExpr angerJ(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().angerJ(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().angerJ(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.angerJ(arg2);
  }

  @Override
  public ApcomplexNum apcomplexNumValue() {
    // with the error of this number
    return ApcomplexNum.valueOf(this);
  }

  // private static Apfloat erf(Apfloat x, FixedPrecisionApfloatHelper h) {
  // Apint two = new Apint(2);
  // // 1/2
  // Aprational oneHalf = new Aprational(Apint.ONE, new Apint(2));
  // // 3/2
  // Aprational threeHalf = new Aprational(new Apint(3), new Apint(2));
  // Apfloat erf = h.hypergeometric1F1(oneHalf, threeHalf, h.multiply(x, x).negate()).multiply(two)
  // .multiply(x).divide(h.sqrt(h.pi()));
  // return erf;
  // }

  @Override
  public Apcomplex apcomplexValue() {
    return new Apcomplex(fApfloat);
  }

  @Override
  public ApfloatNum apfloatNumValue() {
    return this;
  }

  @Override
  public Apfloat apfloatValue() {
    return fApfloat;
  }

  @Override
  public IInexactNumber asin() {
    if (fApfloat.compareTo(Apfloat.ONE) == 1 //
        || fApfloat.compareTo(new Apint(-1)) == -1) {
      return F.complexNum(ApcomplexMath.asin(new Apcomplex(fApfloat)));
    }
    return valueOf(inverseCircular(fApfloat, false, h()));
  }

  @Override
  public ApfloatNum asinh() {
    return valueOf(h().asinh(fApfloat));
  }

  @Override
  public ApfloatNum atan() {
    return valueOf(h().atan(fApfloat));
  }

  @Override
  public ApfloatNum atanh() {
    return valueOf(h().atanh(fApfloat));
  }

  @Override
  public IExpr besselI(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (!arg2.isZero()) {
        try {
          return guardedBesselFirstKind(apfloatValue(), ((INumber) arg2).apcomplexValue(),
              h().precision(), true);
        } catch (LossOfPrecisionException lope) {
          // no digit is left with the guard digits: the library alone gives a wrong number then,
          // -1.5*10^849 for BesselI(3001/2, 1200) with 30 digits
          return F.NIL;
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // the library routines below
        }
      }
      if (arg2 instanceof IReal) {
        try {
          Apfloat besselI = h().besselI(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.num(besselI);
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      try {
        Apcomplex besselI = h().besselI(apfloatValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(besselI);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselI, are);
      }
    }
    return INum.super.besselI(arg2);
  }

  @Override
  public IExpr besselJ(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (!arg2.isZero()) {
        try {
          return guardedBesselFirstKind(apfloatValue(), ((INumber) arg2).apcomplexValue(),
              h().precision(), false);
        } catch (LossOfPrecisionException lope) {
          // no digit is left with the guard digits: the library alone gives a wrong number then,
          // -1.5*10^849 for BesselI(3001/2, 1200) with 30 digits
          return F.NIL;
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // the library routines below
        }
      }
      if (arg2 instanceof IReal) {
        try {
          Apfloat besselJ = h().besselJ(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.num(besselJ);
        } catch (LossOfPrecisionException lopex) {
          if ("lossOfPrecision".equals(lopex.getLocalizationKey())) {
            return F.NIL;
          }
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // result would be complex exception
        }
      }
      try {
        Apcomplex besselJ = h().besselJ(apfloatValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(besselJ);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselJ, are);
      }
    }
    return INum.super.besselJ(arg2);
  }

  @Override
  public IExpr besselK(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return guardedBessel(apfloatValue(), ((INumber) arg2).apcomplexValue(), h().precision(),
            false);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselK, are);
      }
    }
    return INum.super.besselK(arg2);
  }

  /**
   * <code>BesselJ(nu, z)</code> or <code>BesselI(nu, z)</code> with the digits which the series
   * cancels where the order and the argument are large - see {@link ApcomplexBesselMath}.
   *
   * @return a real number if the imaginary part of the value is zero
   */
  static IExpr guardedBesselFirstKind(Apcomplex nu, Apcomplex z, long precision,
      boolean modified) {
    nu = ApcomplexNum.precisionOfParts(nu, precision);
    z = ApcomplexNum.precisionOfParts(z, precision);
    Apcomplex value =
        modified ? ApcomplexBesselMath.besselI(nu, z) : ApcomplexBesselMath.besselJ(nu, z);
    return value.imag().signum() == 0 ? F.num(value.real()) : F.complexNum(value);
  }

  /** <code>Pochhammer(a, n)</code> of numbers which are padded to the precision. */
  static Apcomplex pochhammer(Apcomplex a, Apcomplex n, long precision) {
    a = ApcomplexNum.precisionOfParts(a, precision);
    n = ApcomplexNum.precisionOfParts(n, precision);
    return ApcomplexBetaMath.pochhammer(a, n);
  }

  /**
   * <code>BesselY(nu, z)</code> or <code>BesselK(nu, z)</code> with the digits which the difference
   * of the two Bessel functions behind them cancels, and at an integer order - see
   * {@link ApcomplexBesselMath}.
   *
   * @param precision the precision of the arguments, which are padded to it
   * @return a real number if the imaginary part of the value is zero
   */
  static IExpr guardedBessel(Apcomplex nu, Apcomplex z, long precision, boolean besselY) {
    nu = ApcomplexNum.precisionOfParts(nu, precision);
    z = ApcomplexNum.precisionOfParts(z, precision);
    Apcomplex value =
        besselY ? ApcomplexBesselMath.besselY(nu, z) : ApcomplexBesselMath.besselK(nu, z);
    return value.imag().signum() == 0 ? F.num(value.real()) : F.complexNum(value);
  }

  @Override
  public IExpr besselY(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return guardedBessel(apfloatValue(), ((INumber) arg2).apcomplexValue(), h().precision(),
            true);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselY, are);
      }
    }
    return INum.super.besselY(arg2);
  }

  @Override
  public IExpr beta(IExpr b) {
    if (b instanceof IReal) {
      try {
        return valueOf(h().beta(fApfloat, ((IReal) b).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (b instanceof INumber) {
      try {
        return F.complexNum(h().beta(fApfloat, ((INumber) b).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // java.lang.ArithmeticException: Beta is infinite
      }
    }
    return INum.super.beta(b);
  }

  @Override
  public IExpr beta(IExpr a, IExpr b) {
    if (a instanceof IReal && b instanceof IReal) {
      Apfloat af = ((IReal) a).apfloatValue();
      Apfloat bf = ((IReal) b).apfloatValue();
      if (!(fApfloat.signum() == 0 && af.signum() < 0 && !af.isInteger()
          || fApfloat.signum() < 0 && !af.isInteger())) {
        try {
          return valueOf(h().beta(fApfloat, af, bf));
        } catch (ArithmeticException | NumericComputationException e) {
          if (Num.isDivisionByZeroAny(e)) {
            return F.ComplexInfinity;
          }
        }
      }
    }
    if (a instanceof INumber && b instanceof INumber) {
      try {
        return F.complexNum(
            h().beta(fApfloat, ((INumber) a).apcomplexValue(), ((INumber) b).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException aex) {
        if (Num.isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.beta(a, b);
  }

  @Override
  public IExpr beta(IExpr x2, IExpr a, IExpr b) {
    if (x2 instanceof IReal && a instanceof IReal && b instanceof IReal) {
      Apfloat x2f = ((IReal) x2).apfloatValue();
      Apfloat af = ((IReal) a).apfloatValue();
      Apfloat bf = ((IReal) b).apfloatValue();
      if (!((fApfloat.signum() == 0 || x2f.signum() == 0) && af.signum() < 0 && !af.isInteger()
          || (fApfloat.signum() < 0 || x2f.signum() < 0) && !af.isInteger())) {
        try {
          return valueOf(h().beta(fApfloat, x2f, af, bf));
        } catch (ArithmeticException | NumericComputationException e) {
          // try as computation with complex numbers
        }
      }
    }
    if (x2 instanceof INumber && a instanceof INumber && b instanceof INumber) {
      try {
        return F.complexNum(h().beta(fApfloat, ((INumber) x2).apcomplexValue(),
            ((INumber) a).apcomplexValue(), ((INumber) b).apcomplexValue()));
      } catch (NumericComputationException aex) {
      } catch (ArithmeticException aex) {
        if (Num.isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.beta(x2, a, b);
  }

  @Override
  public ApfloatNum cbrt() {
    return valueOf(h().cbrt(fApfloat));
  }

  @Override
  public IExpr ceil() {
    return valueOf(h().ceil(fApfloat));
  }

  /** {@inheritDoc} */
  @Override
  public IInteger ceilFraction() {
    return F.ZZ(ApfloatMath.ceil(fApfloat).toBigInteger());
  }

  @Override
  public IExpr chebyshevT(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat chebyshevT = h().chebyshevT(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.complexNum(chebyshevT);
        } catch (ArithmeticException | ApfloatRuntimeException are) {
          // java.lang.ArithmeticException: Result would be complex
        }
      }
      try {
        Apcomplex chebyshevT = h().chebyshevT(apfloatValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(chebyshevT);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevT, are);
      }
    }
    return INum.super.chebyshevT(arg2);
  }

  @Override
  public IExpr chebyshevU(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat chebyshevU = h().chebyshevU(apfloatValue(), ((IReal) arg2).apfloatValue());
          return F.complexNum(chebyshevU);
        } catch (ArithmeticException | ApfloatRuntimeException are) {

        }
      }
      try {
        Apcomplex chebyshevU = h().chebyshevU(apfloatValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(chebyshevU);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevU, are);
      }
    }
    return INum.super.chebyshevU(arg2);
  }

  /** {@inheritDoc} */
  @Override
  public int compareAbsValueToOne() {
    return h().abs(fApfloat).compareTo(Apfloat.ONE);
  }

  /**
   * The double nearest to <code>value</code>. {@link Apfloat#doubleValue()} drops the digits beyond
   * the double, so that the exact <code>1*10^50</code> would become
   * <code>9.999999999999999*10^49</code>.
   */
  public static double nearestDouble(final Apfloat value) {
    if (value.signum() == 0) {
      return 0.0;
    }
    // a number of a lower precision keeps more digits than it shows: they decide too
    return Double.parseDouble(value.precision(MACHINE_ROUNDING_DIGITS).toString(false));
  }

  /** The decimal digits from which a machine number is rounded. */
  static final long MACHINE_ROUNDING_DIGITS = 30;

  /** <code>value</code> with {@link #MACHINE_ROUNDING_DIGITS} digits, its digits taken as exact. */
  static Apfloat wide(final Apfloat value) {
    return value.signum() == 0 ? value : value.precision(MACHINE_ROUNDING_DIGITS);
  }

  /** The machine number <code>d</code> with {@link #MACHINE_ROUNDING_DIGITS} digits. */
  static Apfloat wide(final double d) {
    return wide(apfloatOf(d, MACHINE_ROUNDING_DIGITS));
  }

  /**
   * Test if the double <code>d</code> nearest to <code>value</code> is a machine number of it: a
   * normal double, or a zero of a zero.
   */
  public static boolean isMachineValue(final double d, final Apfloat value) {
    return Double.isFinite(d)
        && (d == 0.0 ? value.signum() == 0 : Math.abs(d) >= Double.MIN_NORMAL);
  }

  /**
   * The result of an operation of this number with a machine number: the lower precision governs,
   * so it is a machine number (<code>N[Pi,20]*2.</code>), or an arbitrary precision number of
   * machine precision if it lies beyond the double range (<code>N[10^400,20]*2.</code>).
   */
  public static IInexactNumber machineResult(INum result) {
    return machineResult(result, result::apfloatValue);
  }

  /**
   * See {@link #machineResult(INum)}: the machine number is rounded from <code>wide</code>, the
   * value of a product with {@link #MACHINE_ROUNDING_DIGITS} digits, not from the result cut to
   * machine precision. Not for sums: the digits of an arbitrary precision number are cut, not
   * exact, and a sum which cancels them would get a wrong sign.
   */
  public static IInexactNumber machineResult(INum result, Supplier<Apfloat> wide) {
    if (EvalEngine.get().isArbitraryMode()) {
      return result;
    }
    final Apfloat exact = wide.get();
    final double d = nearestDouble(exact);
    if (isMachineValue(d, exact)) {
      return Num.valueOf(d);
    }
    // beyond the double range: the arbitrary precision number of the 53 bits of a machine number,
    // also if the other operand has a lower precision of its own, like the power 2.^2000
    final Apfloat value = result.apfloatValue();
    return value.signum() == 0 ? result
        : valueOf(value.precision(Math.min(value.precision(), ParserConfig.MACHINE_PRECISION)),
            bitsToDigits(MACHINE_BITS));
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(final IExpr expr) {

    if (expr.isNumber()) {
      if (expr.isReal()) {
        return RealNumberComparison.order(this, (IReal) expr);
      }
      int c = this.compareTo(((INumber) expr).re());
      if (c != 0) {
        return c;
      }

    }
    return IExpr.compareHierarchy(this, expr);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr complexArg() {
    try {
      return F.num(h().arg(fApfloat));
    } catch (ArithmeticException | NumericComputationException ex) {
      // Indeterminate expression `1` encountered.
      Errors.printMessage(S.Arg, "indet", F.list(F.Arg(this)), EvalEngine.get());
      return S.Indeterminate;
    }
  }

  @Override
  public ComplexNum complexNumValue() {
    return ComplexNum.valueOf(fApfloat.doubleValue());
  }

  /** {@inheritDoc} */
  @Override
  public int complexSign() {
    return fApfloat.signum();
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public IExpr copySign(double d) {
    return valueOf(h().copySign(fApfloat, apfloatOf(d)));
  }

  @Override
  public ApfloatNum cos() {
    PrecisionLoss.periodic(fApfloat);
    return valueOf(h().cos(fApfloat));
  }

  @Override
  public ApfloatNum cosh() {
    return valueOf(h().cosh(fApfloat));
  }

  @Override
  public IExpr coshIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApfloat)) {
      Apcomplex value = ApcomplexExpIntegralMath.coshIntegralSeries(fApfloat, h().precision());
      return isNonNegativeResult() ? valueOf(value.real()) : F.complexNum(value);
    }
    try {
      if (isNonNegativeResult()) {
        return valueOf(h().coshIntegral(fApfloat));
      }
    } catch (ArithmeticException aex) {
      // java.lang.ArithmeticException: Result would be complex
    }
    Apcomplex coshIntegral = h().coshIntegral(apcomplexValue());
    return F.complexNum(coshIntegral);
  }

  @Override
  public IExpr cosIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApfloat)) {
      Apcomplex value = ApcomplexExpIntegralMath.cosIntegralSeries(fApfloat, h().precision());
      return isNonNegativeResult() ? valueOf(value.real()) : F.complexNum(value);
    }
    try {
      if (isNonNegativeResult()) {
        return valueOf(h().cosIntegral(fApfloat));
      }
    } catch (ArithmeticException aex) {
      // java.lang.ArithmeticException: Result would be complex
    }
    Apcomplex cosIntegral = h().cosIntegral(apcomplexValue());
    return F.complexNum(cosIntegral);
  }

  // public Apfloat apfloatValue() {
  // return fApfloat;
  // }

  @Override
  public IInexactNumber dawsonF() {
    try {
      return valueOf(
          org.matheclipse.external.apfloat.ApfloatDawsonMath.dawsonF(fApfloat));
    } catch (ApfloatArithmeticException aae) {
      //
    }
    Apcomplex dawsonF = h().dawsonF(apcomplexValue());
    return F.complexNum(dawsonF);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr dec() {
    return add(F.CND1);
  }

  /** {@inheritDoc} */
  @Override
  public long determinePrecision(boolean postParserProcessing) {
    if (fSignificance == TRACKED || fSignificance == ZERO_ACCURACY) {
      // a precision of its own, also a low one: the calculation stays one of arbitrary-precision
      // numbers, and the exact numbers of it don't become machine numbers
      return Math.max(precision(), ParserConfig.MACHINE_PRECISION + 1L);
    }
    return precision();
  }

  @Override
  public IExpr digamma() {
    try {
      return valueOf(h().digamma(fApfloat));
    } catch (ArithmeticException | NumericComputationException aex) {
    }
    return INum.super.digamma();
  }

  @Override
  public ApfloatNum divide(double value) {
    return productResult(h().divide(extendedValue(), apfloatOf(value)), Double.valueOf(value));
  }

  @Override
  public IExpr divide(final IExpr that) {
    if (that instanceof ApfloatNum) {
      return divide((ApfloatNum) that);
    }
    if (that instanceof Num) {
      return divide(((Num) that).getRealPart());
    }
    if (that instanceof ApcomplexNum) {
      return ApcomplexNum.valueOf(this).divide((ApcomplexNum) that);
    }
    if (that instanceof ComplexNum) {
      // a machine number adds no error
      return ApcomplexNum.valueOf(this)
          .divide(ApcomplexNum.valueOf(((ComplexNum) that).apcomplexValue()).asExact());
    }
    return INum.super.divide(that);
  }

  @Override
  public INum divide(final INum value) {
    return productResult(h().divide(extendedValue(), extendedValue(value)), value);
  }

  @Override
  public IReal divideBy(IReal that) {
    return productResult(h().divide(extendedValue(), extendedValue(that)), that);
  }

  /** @return */
  @Override
  public double doubleValue() {
    return fApfloat.doubleValue();
  }

  @Override
  public IExpr ellipticE() {
    try {
      return valueOf(h().ellipticE(fApfloat));
    } catch (ArithmeticException aex) {
      // java.lang.ArithmeticException: Result would be complex
    }
    return F.complexNum(h().ellipticE(apcomplexValue()));
  }

  @Override
  public IExpr ellipticK() {
    try {
      return valueOf(h().ellipticK(fApfloat));
    } catch (ArithmeticException aex) {
      // java.lang.ArithmeticException: Result would be complex
    }
    return F.complexNum(ApcomplexEllipticMath.ellipticK(apcomplexValue()));
  }

  @Override
  public boolean equals(final Object arg0) {
    if (this == arg0) {
      return true;
    }
    if (arg0 instanceof ApfloatNum) {
      return fApfloat.equals(((ApfloatNum) arg0).fApfloat);
    }
    return false;
  }

  @Override
  public boolean equalsInt(final int i) {
    try {
      return fApfloat.intValueExact() == i;
    } catch (RuntimeException rex) {
      // ArithmeticException
      Errors.rethrowsInterruptException(rex);
    }
    return false;
  }

  @Override
  public IExpr erf() {
    return valueOf(h().erf(fApfloat));
    // FixedPrecisionApfloatHelper h = h();
    // try {
    // Apfloat erf = erf(fApfloat, h);
    // return F.num(erf);
    // } catch (Exception ce) {
    // //
    // }
    // return F.NIL;
  }

  @Override
  public IExpr erfc() {
    try {
      final Apfloat erfc = h().erfc(fApfloat);
      if (erfc.signum() == 0 && fApfloat.signum() > 0) {
        // Erfc(x) ~ E^(-x^2)/(x*Sqrt(Pi)) is below the range of numbers, not zero
        // Underflow occurred in computation.
        Errors.printMessage(S.General, "unfl", F.CEmptyList, EvalEngine.get());
        return F.Underflow();
      }
      return valueOf(erfc);
    } catch (OverflowException of) {
      // the exponent of E^(-x^2) is beyond the range: tiny for a positive x
      if (fApfloat.signum() > 0) {
        // Underflow occurred in computation.
        Errors.printMessage(S.General, "unfl", F.CEmptyList, EvalEngine.get());
        return F.Underflow();
      }
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException e) {
      e.printStackTrace();
    }
    // FixedPrecisionApfloatHelper h = h();
    // try {
    // Apfloat c = erf(fApfloat, h);
    // return F.num(h.subtract(Apcomplex.ONE, c));
    // } catch (Exception ce) {
    // //
    // }
    return INum.super.erfc();
  }

  @Override
  public IExpr erfi() {
    return valueOf(h().erfi(fApfloat));
  }

  @Override
  public INumber evalNumber() {
    return this;
  }

  @Override
  public IReal evalReal() {
    return this;
  }

  @Override
  public IExpr evaluate(EvalEngine engine) {
    final long precision = fApfloat.precision();
    if (fSignificance == TRACKED || fSignificance == ZERO_ACCURACY) {
      // a number of a precision of its own is lowered to the precision N(expr, p) asked for only,
      // never to a precision the engine has for the numeric evaluation of its surroundings
      final long requested = engine.getRequestedPrecision();
      if (fSignificance == TRACKED && requested > 0 && fDigits > requested
          && engine.isNumericMode()) {
        return valueOf(extendedValue(), requested);
      }
      return F.NIL;
    }
    if (precision != Apfloat.INFINITE && engine.getNumericPrecision() < precision
        && engine.isNumericMode()) {
      // Only when the conversion actually lowers the precision. It does not always reach the
      // engine's: converting a 30 digit value here answers one of 255 digits, so the test above
      // stays true for ever and evalLoop() is told the expression changed on every pass. That is
      // an endless loop rather than a wrong answer - UnitStep(-0.8`30 + 1.2`30*I) never returned.
      ApfloatNum reduced = valueOf(h().valueOf(fApfloat));
      if (reduced.fApfloat.precision() < precision) {
        if (fSignificance == TRACKED) {
          // a number is only lowered to the engine's precision, never raised
          return valueOf(reduced.fApfloat,
              Math.min(fDigits, reduced.fApfloat.precision()));
        }
        reduced.fSignificance =
            fSignificance == EXACT || fSignificance == MACHINE ? fSignificance : UNTRACKED;
        return reduced;
      }
    }
    return F.NIL;
  }

  @Override
  public ApfloatNum exp() {
    return valueOf(h().exp(fApfloat));
  }

  @Override
  public IExpr expIntegralE(IExpr z) {
    if (z instanceof IReal && ((IReal) z).isPositive()) {
      // real only for z>0; a z<0 is on the cut
      try {
        return valueOf(
            ApcomplexExpIntegralMath.expIntegralE(h(), fApfloat, ((IReal) z).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (z instanceof INumber) {
      try {
        return F.complexNum(ApcomplexExpIntegralMath.expIntegralE(h(), fApfloat,
            ((INumber) z).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        return Errors.printMessage(S.ExpIntegralE, e);
      }
    }
    return INum.super.expIntegralE(z);
  }

  @Override
  public IExpr expIntegralEi() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApfloat)) {
      // real on the whole real line
      return valueOf(
          ApcomplexExpIntegralMath.expIntegralEiSeries(fApfloat, h().precision()).real());
    }
    try {
      return valueOf(h().expIntegralEi(fApfloat));
    } catch (ArithmeticException | NumericComputationException e) {
      return Errors.printMessage(S.ExpIntegralEi, e);
    }
  }

  @Override
  public IExpr expm1() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.subtract(h.exp(fApfloat), Apfloat.ONE));
  }

  @Override
  public IExpr factorial() {
    try {
      FixedPrecisionApfloatHelper h = h();
      return valueOf(gammaOfLarge(h.add(fApfloat, Apfloat.ONE), h));
    } catch (ArithmeticException | NumericComputationException e) {
      // try as computation with complex numbers
    }
    try {
      return F.complexNum(h().gamma(apcomplexValue().add(Apfloat.ONE)));
    } catch (ApfloatArithmeticException aaex) {
      if ("gamma.ofZero".equals(aaex.getLocalizationKey())) {
        return F.ComplexInfinity;
      }
      if ("gamma.ofNegativeInteger".equals(aaex.getLocalizationKey())) {
        return F.ComplexInfinity;
      }
    }
    return INum.super.factorial();
  }

  @Override
  public IExpr fibonacci(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().fibonacci(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().fibonacci(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.fibonacci(arg2);
  }

  @Override
  public IExpr floor() {
    return valueOf(h().floor(fApfloat));
  }

  /** {@inheritDoc} */
  @Override
  public IInteger floorFraction() {
    return F.ZZ(ApfloatMath.floor(fApfloat).toBigInteger());
  }

  /** {@inheritDoc} */
  @Override
  public IReal fractionalPart() {
    final Apfloat fraction = fApfloat.frac();
    switch (fSignificance) {
      case MACHINE:
        // a large machine number outside of the double range has no fractional digits, a small one
        // is its own fraction
        return fraction.signum() == 0 || ApfloatSignificance.log10Abs(fraction) > -300.0
            ? F.num(fraction.doubleValue())
            : machine(fraction);
      case TRACKED:
      case ZERO_ACCURACY:
        // the integer part is exact: the fraction has the accuracy of this number
        return sumResult(fraction, errorAccuracy(), Double.POSITIVE_INFINITY, false);
      case UNTRACKED:
        if (fraction.signum() == 0 && fApfloat.signum() != 0
            && fApfloat.precision() != Apfloat.INFINITE) {
          // all known digits belong to the integer part
          return zero(fApfloat.precision() - ApfloatSignificance.log10Abs(fApfloat));
        }
        return F.num(fraction);
      default:
        return F.num(fraction);
    }
  }

  @Override
  public IExpr fresnelC() {
    return valueOf(h().fresnelC(fApfloat));
  }

  @Override
  public IExpr fresnelS() {
    return valueOf(h().fresnelS(fApfloat));
  }

  /** {@inheritDoc} */
  @Override
  public String fullFormString() {
    if (fSignificance == ZERO_ACCURACY) {
      return "0``" + digitsString(fDigits);
    }
    if (fSignificance == TRACKED) {
      return fullFormString(fApfloat, digitsString(fDigits));
    }
    return fullFormString(fApfloat);
  }

  /**
   * A precision or accuracy as it is written after a number: an integer as an integer,
   * <code>20.3</code> and <code>5.19597</code> with up to 6 digits.
   */
  private static String digitsString(double digits) {
    if (digits == ParserConfig.MACHINE_PRECISION_DOUBLE) {
      // the machine precision with all its digits, so that it is read back unchanged
      return Double.toString(digits);
    }
    final double rounded = Math.rint(digits);
    if (Math.abs(digits - rounded) < 1.0e-9) {
      return Long.toString((long) rounded);
    }
    return new BigDecimal(digits).round(new MathContext(6, RoundingMode.HALF_EVEN))
        .stripTrailingZeros().toPlainString();
  }

  /**
   * Gamma of a real number. The relative error of a large argument is multiplied by about
   * <code>x*Log(x)</code>: the digits which the argument has before its radix point are added to
   * the working precision, with the argument as the exact number it reads -
   * <code>N(Gamma(10^6), 30)</code> had 24 digits.
   */
  static Apfloat gammaOfLarge(Apfloat x, FixedPrecisionApfloatHelper h) {
    final long scale = x.scale();
    final long precision = h.precision();
    if (scale <= 1 || precision >= Apfloat.INFINITE - scale - 5) {
      return h.gamma(x);
    }
    return ApfloatMath.gamma(x.precision(precision + scale + 5)).precision(precision);
  }

  @Override
  public IExpr gamma() {
    // the pole at zero itself, not a number below the tolerance of isZero()
    if (fApfloat.signum() == 0 || isMathematicalIntegerNegative()) {
      return F.CComplexInfinity;
    }
    try {
      // CPD-OFF numeric special-function dispatch per number type
      return valueOf(gammaOfLarge(fApfloat, h()));
    } catch (OverflowException of) {
      // Gamma(x) = Pi/(Sin(Pi*x)*Gamma(1-x)): a negative x whose Gamma(1-x) overflows underflows
      return fApfloat.signum() > 0 ? F.Overflow() : F.Underflow();
    } catch (ArithmeticException | NumericComputationException are) {
      return Errors.printMessage(S.Gamma, are, EvalEngine.get());
    }
    // return INum.super.gamma();
  }

  @Override
  public IExpr gamma(IExpr x) {
    if (isZero() && x.isZero()) {
      return F.CInfinity;
    }
    if (x instanceof IReal) {
      if (!(x.isNegative() && !(isMathematicalIntegerNonNegative() && !isZero()))) {
      // CPD-ON
        try {
          return valueOf(h().gamma(fApfloat, ((IReal) x).apfloatValue()));
        } catch (ArithmeticException | NumericComputationException e) {
          // try as computation with complex numbers
        }
      }
    }
    if (x instanceof INumber) {
      try {
        return F.complexNum(Num.incompleteGamma(new Apcomplex(fApfloat),
            ((INumber) x).apcomplexValue(), h()));
      } catch (OverflowException oe) {
        // an intermediate value beyond the exponent range: no value, no message
        return F.NIL;
      } catch (ArithmeticException | NumericComputationException are) {
        // try as computation with complex numbers
        // java.lang.ArithmeticException: Upper gamma with first argument real part nonpositive and
        // second argment zero
        return Errors.printMessage(S.Gamma, are, EvalEngine.get());
      }
    // CPD-OFF numeric special-function dispatch per number type
    }
    return INum.super.gamma(x);
  }

  @Override
  public IExpr gamma(IExpr x0, IExpr x1) {
    if (isZero()) {
      if (x0.isZero()) {
        return F.CComplexInfinity;
      }
      if (x1.isZero()) {
        return F.CNInfinity;
      }
    }
    if (x0 instanceof IReal && x1 instanceof IReal) {
      try {
      // CPD-ON
        return valueOf(
            h().gamma(fApfloat, ((IReal) x0).apfloatValue(), ((IReal) x1).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (x0 instanceof INumber && x1 instanceof INumber) {
      try {
        return F.complexNum(
            h().gamma(fApfloat, ((INumber) x0).apcomplexValue(), ((INumber) x1).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException are) {
        return Errors.printMessage(S.Gamma, are, EvalEngine.get());
      }
    }
    return INum.super.gamma(x0, x1);
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().gegenbauerC(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().gegenbauerC(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.gegenbauerC(arg2);
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(h().gegenbauerC(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().gegenbauerC(fApfloat, ((INumber) arg2).apcomplexValue(),
            ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.gegenbauerC(arg2, arg3);
  }

  @Override
  public IExpr getAddendum() {
    return isFinite() ? valueOf(fApfloat.subtract(fApfloat.real())) : zero();
  }

  @Override
  public ApfloatNum getPi() {
    return valueOf(h().pi());
  }

  @Deprecated
  @Override
  public double getReal() {
    return fApfloat.doubleValue();
  }

  @Override
  public double getRealPart() {
    double temp = fApfloat.doubleValue();
    if (temp == (-0.0)) {
      temp = 0.0;
    }
    return temp;
  }

  @Override
  public IExpr harmonicNumber() {
    Apfloat harmonicNumber = h().harmonicNumber(apfloatValue());
    return F.num(harmonicNumber);
  }

  @Override
  public IExpr harmonicNumber(IExpr r) {
    if (r instanceof INumber) {
      if (r instanceof IReal) {
        if (this.isGE(F.C1) || r.isInteger()) {
          try {
            Apfloat harmonicNumber = h().harmonicNumber(fApfloat, ((IReal) r).apfloatValue());
            return F.num(harmonicNumber);
          } catch (ArithmeticException | NumericComputationException e) {
            // try as computation with complex numbers
          }
        }
      }
      try {
        Apcomplex harmonicNumber = h().harmonicNumber(fApfloat, ((INumber) r).apcomplexValue());
        return F.complexNum(harmonicNumber);
      } catch (ArithmeticException | NumericComputationException e) {
      }
    }
    return INum.super.harmonicNumber(r);
  }

  @Override
  public final int hashCode() {
    return fApfloat.hashCode();
  }

  @Override
  public ISymbol head() {
    return S.Real;
  }

  @Override
  public IExpr hermiteH(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (arg2 instanceof IReal) {
        try {
          Apfloat hermiteH = h().hermiteH(fApfloat, ((IReal) arg2).apfloatValue());
          return F.num(hermiteH);
        } catch (ArithmeticException | NumericComputationException are) {

        }
      }
      try {
        Apcomplex hermiteH = h().hermiteH(fApfloat, ((INumber) arg2).apcomplexValue());
        return F.complexNum(hermiteH);
      } catch (ArithmeticException | NumericComputationException are) {

      }
    }
    return INum.super.hermiteH(arg2);
  }


  @Override
  public boolean isArbitraryPrecisionNumber() {
    return true;
  }

  @Override
  public int hierarchy() {
    return DOUBLEID;
  }

  @Override
  public IExpr hypergeometric0F1(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().hypergeometric0F1(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      return F.complexNum(h().hypergeometric0F1(fApfloat, ((INumber) arg2).apcomplexValue()));
    }
    return INum.super.hypergeometric0F1(arg2);
  }

  @Override
  public IExpr hypergeometric0F1Regularized(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().hypergeometric0F1Regularized(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      return F.complexNum(
          h().hypergeometric0F1Regularized(fApfloat, ((INumber) arg2).apcomplexValue()));
    }
    return INum.super.hypergeometric0F1Regularized(arg2);
  }

  @Override
  public IExpr hypergeometric1F1(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(h().hypergeometric1F1(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().hypergeometric1F1(fApfloat, ((INumber) arg2).apcomplexValue(),
            ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | ApfloatRuntimeException e) {
        return Errors.printMessage(S.Hypergeometric1F1, e);
      }
    }
    return INum.super.hypergeometric1F1(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric1F1Regularized(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(h().hypergeometric1F1Regularized(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      return F.complexNum(h().hypergeometric1F1Regularized(fApfloat,
          ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
    }
    return INum.super.hypergeometric1F1Regularized(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric2F1(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        // CPD-OFF numeric special-function dispatch per number type
        return valueOf(h().hypergeometric2F1(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue(), ((IReal) arg4).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return F.complexNum(h().hypergeometric2F1(fApfloat, ((INumber) arg2).apcomplexValue(),
        // CPD-ON
            ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException aex) {
        if (Num.isDivisionByZeroAny(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return INum.super.hypergeometric2F1(arg2, arg3, arg4);
  }

  @Override
  public IExpr hypergeometric2F1Regularized(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        // CPD-OFF numeric special-function dispatch per number type
        return valueOf(h().hypergeometric2F1Regularized(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue(), ((IReal) arg4).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return F.complexNum(
        // CPD-ON
            h().hypergeometric2F1Regularized(fApfloat, ((INumber) arg2).apcomplexValue(),
                ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue()));
      } catch (NumericComputationException ex) {
        // org.apfloat.OverflowException: Apfloat disk file storage is disabled
      }
    }
    return INum.super.hypergeometric2F1Regularized(arg2, arg3, arg4);
  }

  @Override
  public IExpr hypergeometricU(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(h().hypergeometricU(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      Apcomplex u = HypergeometricUWorkaround.hypergeometricU(h(), fApfloat,
          ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue());
      return u.imag().signum() == 0 && arg2.isReal() && arg3.isReal() ? valueOf(u.real())
          : F.complexNum(u);
    }
    return INum.super.hypergeometricU(arg2, arg3);
  }

  /** {@inheritDoc} */
  @Override
  public IReal im() {
    return F.CD0;
  }

  @Override
  public double imDoubleValue() {
    return 0.0;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr inc() {
    return add(F.CD1);
  }

  /** {@inheritDoc} */
  @Override
  public IInteger integerPart() {
    return isNegative() ? ceilFraction() : floorFraction();
  }

  /** @return */
  @Override
  public int intValue() {
    return fApfloat.intValue();
  }

  @Override
  public ApfloatNum inverse() {
    if (isOne()) {
      return this;
    }
    // the relative error of 1/x is the one of x
    return sameSignificance(h().inverseRoot(fApfloat, 1), x -> ApfloatMath.inverseRoot(x, 1));
  }

  @Override
  public IExpr inverseErf() {
    if (MINUS_ONE.compareTo(fApfloat) == -1 && fApfloat.compareTo(Apint.ONE) == -1) {
      return valueOf(h().inverseErf(fApfloat));
    }
    return INum.super.inverseErf();
  }

  @Override
  public IExpr inverseErfc() {
    if (Apint.ZERO.compareTo(fApfloat) == -1 && fApfloat.compareTo(TWO) == -1) {
      // 0.0 < fApfloat && fApfloat < 2.0
      return valueOf(h().inverseErfc(fApfloat));
    }
    return INum.super.inverseErfc();
  }

  /** {@inheritDoc} */
  @Override
  public boolean isE() {
    return fApfloat.compareTo(h().exp(Apfloat.ONE)) == 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isMathematicalIntegerNegative() {
    return (fApfloat.isInteger() && fApfloat.signum() < 0);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isMathematicalIntegerNonNegative() {
    return (fApfloat.isInteger() && fApfloat.signum() >= 0);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isMinusOne() {
    return fApfloat.compareTo(ApfloatNum.MINUS_ONE) == 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNegative() {
    return fApfloat.signum() == -1;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNonNegative() {
    return fApfloat.signum() >= 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumEqualInteger(IInteger ii) throws ArithmeticException {
    return fApfloat.truncate().equals(new Apint(ii.toBigNumerator()))
        && fApfloat.frac().equals(Apfloat.ZERO);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumEqualRational(IRational value) throws ArithmeticException {
    long precision = fApfloat.precision();
    return fApfloat.equals(new Apfloat(value.toBigNumerator(), precision)
        .divide(new Apfloat(value.toBigDenominator(), precision)));
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNumIntValue() {
    return fApfloat.frac().equals(Apfloat.ZERO);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isOne() {
    return fApfloat.compareTo(Apfloat.ONE) == 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPi() {
    return fApfloat.compareTo(h().pi()) == 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPositive() {
    return fApfloat.signum() > 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isRationalValue(IRational value) {
    return fApfloat.compareTo(value.apfloatNumValue().fApfloat) == 0;
  }

  @Override
  public boolean isSame(IExpr expression, double epsilon) {
    if (expression instanceof ApfloatNum) {
      return fApfloat.compareTo(((ApfloatNum) expression).fApfloat) == 0;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isZero() {
    return fApfloat.signum() == 0;
  }

  @Override
  public boolean isFuzzyZero() {
    return F.isZero(fApfloat);
  }

  @Override
  public boolean isZero(double tolerance) {
    return F.isZero(fApfloat, tolerance);
  }

  @Override
  public IExpr jacobiP(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof IReal && arg3 instanceof IReal && arg4 instanceof IReal) {
      try {
        // CPD-OFF numeric special-function dispatch per number type
        return valueOf(h().jacobiP(fApfloat, ((IReal) arg2).apfloatValue(),
            ((IReal) arg3).apfloatValue(), ((IReal) arg4).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return F.complexNum(h().jacobiP(fApfloat, ((INumber) arg2).apcomplexValue(),
        // CPD-ON
            ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue()));
      } catch (OverflowException of) {
        return F.Overflow();
      } catch (ArithmeticException | NumericComputationException e) {
        //
      }
    }
    return INum.super.jacobiP(arg2, arg3, arg4);
  }

  @Override
  public IExpr laguerreL(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().laguerreL(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().laguerreL(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.laguerreL(arg2);
  }

  @Override
  public IExpr laguerreL(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(
            h().laguerreL(fApfloat, ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().laguerreL(fApfloat, ((INumber) arg2).apcomplexValue(),
            ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.laguerreL(arg2, arg3);
  }

  @Override
  public long leafCountSimplify() {
    return 2;
  }

  @Override
  public IExpr legendreP(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().legendreP(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().legendreP(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreP(arg2);
  }

  @Override
  public IExpr legendreP(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(
            h().legendreP(fApfloat, ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().legendreP(fApfloat, ((INumber) arg2).apcomplexValue(),
            ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreP(arg2, arg3);
  }

  @Override
  public IExpr legendreQ(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().legendreQ(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().legendreQ(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreQ(arg2);
  }

  @Override
  public IExpr legendreQ(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof IReal && arg3 instanceof IReal) {
      try {
        return valueOf(
            h().legendreQ(fApfloat, ((IReal) arg2).apfloatValue(), ((IReal) arg3).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().legendreQ(fApfloat, ((INumber) arg2).apcomplexValue(),
            ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.legendreQ(arg2, arg3);
  }

  @Override
  public IInexactNumber barnesG() {
    try {
      return valueOf(h().barnesG(fApfloat));
    } catch (ApfloatArithmeticException aae) {
      //
    }
    Apcomplex barnesG = h().barnesG(apcomplexValue());
    return F.complexNum(barnesG);
  }

  @Override
  public IInexactNumber logBarnesG() {
    try {
      return valueOf(h().logBarnesG(fApfloat));
    } catch (ApfloatArithmeticException aae) {
      //
    }
    Apcomplex logBarnesG = h().logBarnesG(apcomplexValue());
    return F.complexNum(logBarnesG);
  }

  @Override
  public IInexactNumber log() {
    if (isNegative()) {
      return ApcomplexNum.valueOf(PrecisionLoss.logarithm(h().log(apcomplexValue())));
    }
    return valueOf(PrecisionLoss.logarithm(h().log(fApfloat)));
  }

  @Override
  public IExpr log(final IExpr base) {
    if (base instanceof INumber) {
      if (base.isZero()) {
        return S.Indeterminate;
      }
      try {
        if (base instanceof IReal) {
          if (isNegative()) {
            return ApcomplexNum
                .valueOf(h().log(apcomplexValue(), ((INumber) base).apcomplexValue()));
          }
          return valueOf(h().log(fApfloat, ((IReal) base).apfloatValue()));
        }
        return ApcomplexNum.valueOf(h().log(apcomplexValue(), ((INumber) base).apcomplexValue()));
      } catch (ApfloatArithmeticException aex) {
        if (aex.getLocalizationKey().equals("divide.byZero")) {
          // log(x,0) is undefined
          return F.CComplexInfinity;
        }
      }
    }
    return INum.super.log(base);
  }

  @Override
  public ApfloatNum log10() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.log(fApfloat, new Apfloat(10)));
  }

  @Override
  public ApfloatNum log1p() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.log(h.add(fApfloat, Apfloat.ONE)));
  }

  @Override
  public IExpr logGamma() {
    if (isPositive()) {
      try {
        return valueOf(h().logGamma(fApfloat));
      } catch (ArithmeticException | NumericComputationException ex) {
      }
    }
    try {
      Apcomplex logGamma = h().logGamma(apcomplexValue());
      return F.complexNum(logGamma);
    } catch (ApfloatArithmeticException aaex) {
      String localizationKey = aaex.getLocalizationKey();
      if ("logGamma.ofZero".equals(localizationKey)) {
        return F.CInfinity;
      }
      if ("logGamma.ofNegativeInteger".equals(localizationKey)) {
        return F.CInfinity;
      }
      aaex.printStackTrace();
    }
    return INum.super.logGamma();
  }

  @Override
  public IExpr logIntegral() {
    try {
      if (isNonNegativeResult()) {
        return valueOf(h().logIntegral(fApfloat));
      }
    } catch (ArithmeticException | NumericComputationException ex) {
      // java.lang.ArithmeticException: Result would be complex
    }
    Apcomplex logIntegral = h().logIntegral(apcomplexValue());
    return F.complexNum(logIntegral);
  }

  @Override
  public IExpr logisticSigmoid() {
    try {
      return valueOf(h().logisticSigmoid(fApfloat));
    } catch (NumericComputationException ex) {
    }
    Apcomplex logisticSigmoid = h().logisticSigmoid(apcomplexValue());
    return F.complexNum(logisticSigmoid);
  }

  /** @return */
  public long longValue() {
    return fApfloat.longValue();
  }

  @Override
  public ApfloatNum multiply(double value) {
    return productResult(h().multiply(extendedValue(), apfloatOf(value)), Double.valueOf(value));
  }

  @Override
  public IExpr multiply(int value) {
    return productResult(h().multiply(extendedValue(), apfloatOf(value)), new Apint(value));
  }

  @Override
  public INum multiply(final INum value) {
    return productResult(h().multiply(extendedValue(), extendedValue(value)), value);
  }

  @Override
  public IReal multiply(IReal value) {
    // Use the same arbitrary-precision path regardless of the operand's static type.
    return (IReal) times((INumber) value);
  }

  /** @return */
  @Override
  public ApfloatNum negate() {
    // Not through h(): that helper works at Config.MAX_PRECISION_APFLOAT - 1,
    // so it raised the precision of a sign flip from 30 to 255. Negation cannot gain or lose
    // significant digits, and Apfloat#negate() keeps the ones it has. Reparsing a printed number
    // depended on this: -3.1415`30 came back as -3.1415`255.
    return sameSignificance(fApfloat.negate(), Apfloat::negate);
  }

  @Override
  public ApfloatNum newInstance(double d) {
    return valueOf(d);
  }

  @Override
  public Num numValue() {
    return Num.valueOf(doubleValue());
  }

  @Override
  public INum numericValue() {
    return this;
  }

  @Override
  public ApfloatNum one() {
    return valueOf(Apfloat.ONE);
  }

  /** @return */
  @Override
  public ApfloatNum opposite() {
    return sameSignificance(h().negate(fApfloat), Apfloat::negate);
  }

  @Override
  public IExpr plus(final IExpr that) {
    if (that instanceof INumber) {
      return plus((INumber) that);
    }
    return INum.super.plus(that);
  }

  @Override
  public IInexactNumber plus(final IInexactNumber that) {
    if (that instanceof INum) {
      if (that instanceof ApfloatNum) {
        return add((ApfloatNum) that);
      }
      return machineResult(add(ApfloatNum.valueOf(((Num) that).getRealPart())));
    }
    if (that instanceof IComplexNum) {
      if (that instanceof ApcomplexNum) {
        return ApcomplexNum.valueOf(this).add((ApcomplexNum) that);
      }
      ComplexNum cn = (ComplexNum) that;
      return ApcomplexNum.machineResult(ApcomplexNum.valueOf(this)
          .add(ApcomplexNum.valueOf(cn.getRealPart(), cn.getImaginaryPart()).asExact()));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public INumber plus(final INumber that) {
    if (that instanceof IInexactNumber) {
      return plus((IInexactNumber) that);
    }
    if (that instanceof IReal) {
      // an exact number adds no error
      return sumResult(sum(extendedValue((IReal) that), isSignificanceTracked()), errorAccuracy(),
          Double.POSITIVE_INFINITY, fSignificance == MACHINE);
    }
    if (that instanceof ComplexSym) {
      if (isSignificanceTracked()) {
        // an exact number adds no error
        return ApcomplexNum.valueOf(this).plus(that);
      }
      final Apcomplex complex = that.apcomplexValue();
      return F.complexNum(PrecisionLoss.sum(fApfloat, complex, fApfloat.add(complex)));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public IExpr pochhammer(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (ApcomplexNum.isPochhammerPole(apfloatValue(), ((INumber) arg2).apcomplexValue())) {
        return F.CComplexInfinity;
      }
      // with the digits which a large first argument takes from the gamma functions
      Apcomplex pochhammer = pochhammer(apfloatValue(), ((INumber) arg2).apcomplexValue(),
          h().precision());
      return pochhammer.imag().signum() == 0 ? F.num(pochhammer.real()) : F.complexNum(pochhammer);
    }
    return INum.super.pochhammer(arg2);
  }

  @Override
  public IExpr polyGamma(long n) {
    try {
      Apfloat polygamma = h().polygamma(n, fApfloat);
      return F.num(polygamma);
    } catch (ArithmeticException | NumericComputationException aex) {
      if (Num.hasApfloatKey(aex, "polygamma.ofNonpositiveInteger")) {
        return F.ComplexInfinity;
      }
    }
    try {
      Apcomplex polygamma = h().polygamma(n, apcomplexValue());
      return F.complexNum(polygamma);
    } catch (ArithmeticException | NumericComputationException aex) {
      if (Num.hasApfloatKey(aex, "polygamma.ofNonpositiveInteger")) {
        return F.ComplexInfinity;
      }
    }
    return INum.super.polyGamma(n);
  }

  @Override
  public IExpr polyLog(IExpr arg2) {
    if (arg2 instanceof INumber) {
      if (fApfloat.isInteger() && fApfloat.signum() > 0 && fApfloat.scale() < 10) {
        // the power series for |z| <= 3/4
        Apcomplex z =
            ApcomplexNum.precisionOfParts(((INumber) arg2).apcomplexValue(), h().precision());
        Apcomplex series = ApcomplexZetaMath.polylogOfSmallArgument(fApfloat.longValue(), z);
        if (series != null) {
          return arg2 instanceof IReal ? valueOf(series.real()) : F.complexNum(series);
        }
        // the inversion formula for |z| >= 4/3; real below -4/3, below the cut above 4/3
        Apcomplex inversion = ApcomplexZetaMath.polylogOfLargeArgument(fApfloat.longValue(), z);
        if (inversion != null) {
          if (arg2 instanceof IReal) {
            return ((IReal) arg2).isNegative() ? valueOf(inversion.real())
                : F.complexNum(inversion.real(), polyLogImaginaryPartOnCut(z.real()));
          }
          return F.complexNum(inversion);
        }
      }
      if (arg2 instanceof IReal && ((IReal) arg2).isLE(F.C1)) {
        try {
          return valueOf(h().polylog(fApfloat, ((IReal) arg2).apfloatValue()));
        } catch (ArithmeticException | NumericComputationException e) {
          // java.lang.ArithmeticException: Result would be complex
        }
      }

      try {
        Apcomplex value = h().polylog(fApfloat, ((INumber) arg2).apcomplexValue());
        if (arg2 instanceof IReal && !((IReal) arg2).isLE(F.C1)) {
          // the imaginary part may lie far below the precision of the real part near z == 1
          Apfloat imaginary = polyLogImaginaryPartOnCut(((IReal) arg2).apfloatValue());
          return imaginary.signum() == 0 ? valueOf(value.real())
              : F.complexNum(value.real(), imaginary);
        }
        return F.complexNum(value);
      } catch (LossOfPrecisionException lope) {
        // Complete loss of precision
      } catch (InfiniteExpansionException iee) {
        // Cannot calculate power to infinite precision
      } catch (ArithmeticException | NumericComputationException ex) {
      }
    }
    return INum.super.polyLog(arg2);
  }

  /**
   * The imaginary part <code>-Pi*Log(x)^(s-1)/Gamma(s)</code> of <code>PolyLog(s, x)</code> of
   * this real order <code>s</code> below the branch cut <code>x &gt; 1</code>.
   *
   * @param x a real number greater than <code>1</code>
   * @return the imaginary part, <code>0</code> for an order <code>0, -1, -2, ...</code>
   */
  private Apfloat polyLogImaginaryPartOnCut(Apfloat x) {
    if (fApfloat.signum() <= 0 && fApfloat.isInteger()) {
      return Apfloat.ZERO;
    }
    FixedPrecisionApfloatHelper h = h();
    Apfloat logPower = h.pow(h.log(x), h.subtract(fApfloat, Apfloat.ONE));
    return h.negate(h.divide(h.multiply(h.pi(), logPower), h.gamma(fApfloat)));
  }

  @Override
  public ApfloatNum pow(double value) {
    return valueOf(h().pow(fApfloat, apfloatOf(value)));
  }

  @Override
  public ApfloatNum pow(int n) {
    if (n == (-1)) {
      return inverse();
    }
    return valueOf(h().pow(fApfloat, n));
  }

  @Override
  public INum pow(final INum value) {
    return valueOf(pow(fApfloat, value.apfloatValue(), h()));
  }

  /**
   * A power with a real exponent. An integer exponent - which arrives as an inexact number from
   * <code>N(10^6, 30)</code> - is a product, not <code>Exp(n*Log(x))</code>, whose last digit is
   * cut: <code>N(10, 30)^6</code> was <code>999999.999...</code>.
   */
  private static Apfloat pow(Apfloat base, Apfloat exponent, FixedPrecisionApfloatHelper h) {
    if (exponent.scale() <= 18 && exponent.isInteger()) {
      final long n = exponent.longValue();
      final long precision = h.precision();
      if (Math.abs(n) < 1000 || base.precision() == Apfloat.INFINITE) {
        return h.pow(base, n);
      }
      // the relative error of the base is multiplied by n: digits for that, with the base as the
      // exact number it reads
      return ApfloatMath.pow(base.precision(precision + exponent.scale() + 3), n)
          .precision(precision);
    }
    return h.pow(base, exponent);
  }

  /** Whether this number is Euler's number <code>E</code> to its precision. */
  private boolean isEulerE() {
    return isEulerE(fApfloat);
  }

  /** Whether <code>x</code> is Euler's number <code>E</code> to its precision. */
  public static boolean isEulerE(Apfloat x) {
    final long precision = x.precision();
    if (precision == Apfloat.INFINITE || x.compareTo(new Apfloat(2)) <= 0
        || x.compareTo(new Apfloat(3)) >= 0) {
      return false;
    }
    return x.equals(ApfloatMath.exp(new Apfloat(1, precision)));
  }

  @Override
  public IExpr power(final IExpr that) {
    if (that instanceof IComplexNum) {
      final Apcomplex exponent = ((IComplexNum) that).apcomplexValue();
      if (exponent.imag().scale() > 1 && isEulerE()) {
        // E^z as one exponential: Exp(z*Log(e)) multiplies the rounding of Log(e) by a large
        // imaginary part of z
        return ApcomplexNum.valueOf(exponent).exp();
      }
      ApcomplexNum.periodicPower(fApfloat, ((IComplexNum) that).apcomplexValue());
      return F.complexNum(h().pow(fApfloat, ((IComplexNum) that).apcomplexValue()));
    }
    if (that instanceof INum) {
      final Apfloat exponent = ((INum) that).apfloatValue();
      if (fApfloat.compareTo(Apfloat.ZERO) < 0 && !(exponent.scale() <= 18 && exponent.isInteger())) {
        return F.complexNum(h().pow(fApfloat, ((INum) that).apcomplexValue()));
      }
      ApfloatNum result = valueOf(pow(fApfloat, exponent, h()));
      // a machine exponent makes a machine number, as in Plus and Times
      return that instanceof Num && precision() > ParserConfig.MACHINE_PRECISION
          ? machineResult(result)
          : result;
    }
    return INum.super.power(that);
  }

  @Override
  public ApfloatNum power(long n) {
    if (n == (-1L)) {
      return inverse();
    }
    return valueOf(h().pow(fApfloat, n));
  }

  @Override
  public long precision() throws NumericComputationException {
    if (fSignificance == ZERO_ACCURACY) {
      // a zero has no digits, its accuracy is the precision to calculate with
      return Math.max(1L, (long) Math.ceil(fDigits));
    }
    return fApfloat.precision();
  }

  /** {@inheritDoc} */
  @Override
  public IReal re() {
    return this;
  }

  @Override
  public ApfloatNum reciprocal() {
    return sameSignificance(h().inverseRoot(fApfloat, 1), x -> ApfloatMath.inverseRoot(x, 1));
  }

  @Override
  public double reDoubleValue() {
    return doubleValue();
  }

  @Override
  public ApfloatNum remainder(double value) {
    return valueOf(h().mod(fApfloat, apfloatOf(value)));
  }

  @Override
  public ApfloatNum rint() {
    return valueOf(apfloatRint(fApfloat));
  }

  @Override
  public ApfloatNum rootN(int n) {
    return valueOf(h().root(fApfloat, n));
  }

  @Override
  public IReal roundClosest(IReal multiple) {
    throw new ArithmeticException("Apfloat: Round closest not implemented");
    // final long precision = precision();
    // Apfloat factor = multiple.apfloatNumValue(precision).fApfloat;
    // return F.num(h().round(fApfloat.divide(factor), precision,
    // RoundingMode.HALF_EVEN).multiply(factor));
  }

  @Override
  public IInteger roundExpr() {
    BigInteger round = NumberUtil.round(fApfloat, Config.ROUNDING_MODE);
    return F.ZZ(round);
  }

  @Override
  public ApfloatNum scalb(int n) {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.multiply(fApfloat, h.pow(new Apfloat(2), n)));
  }

  @Override
  public ApfloatNum sign() {
    if (isNaN() || isZero()) {
      return this;
    }
    return valueOf(h().abs(fApfloat));
  }

  @Override
  public ApfloatNum sin() {
    PrecisionLoss.periodic(fApfloat);
    return valueOf(h().sin(fApfloat));
  }

  @Override
  public ApfloatNum sinc() {
    return valueOf(h().sinc(fApfloat));
  }

  @Override
  public ApfloatNum sinh() {
    // the digits which exp(x)-exp(-x) cancels for a small x are calculated in addition
    return valueOf(ApfloatTrigMath.sinh(fApfloat, h().precision()));
  }

  @Override
  public IExpr sinhIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApfloat)) {
      return valueOf(
          ApcomplexExpIntegralMath.sinhIntegralSeries(fApfloat, h().precision()).real());
    }
    return valueOf(h().sinhIntegral(fApfloat));
  }

  @Override
  public IExpr sinIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApfloat)) {
      return valueOf(
          ApcomplexExpIntegralMath.sinIntegralSeries(fApfloat, h().precision()).real());
    }
    return valueOf(h().sinIntegral(fApfloat));
  }

  @Override
  public IExpr sqr() {
    return this.multiply(this);
  }

  @Override
  public IExpr sqrt() {
    if (isNegative()) {
      return F.complexNum(h().sqrt(apcomplexValue()));
    }
    return valueOf(h().sqrt(fApfloat));
  }

  @Override
  public IExpr struveH(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().struveH(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().struveH(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.struveH(arg2);
  }

  @Override
  public IExpr struveL(IExpr arg2) {
    if (arg2 instanceof IReal) {
      try {
        return valueOf(h().struveL(fApfloat, ((IReal) arg2).apfloatValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(h().struveL(fApfloat, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return INum.super.struveL(arg2);
  }

  @Override
  public ApfloatNum subtract(double value) {
    return sumResult(difference(apfloatOf(value), false), errorAccuracy(), Double.POSITIVE_INFINITY,
        true);
  }

  @Override
  public IExpr subtract(final IExpr that) {
    if (that instanceof ApfloatNum) {
      return subtract((ApfloatNum) that);
    }
    if (that instanceof Num) {
      return subtract(((Num) that).getRealPart());
    }
    if (that instanceof ApcomplexNum) {
      if (isSignificanceTracked() || ((ApcomplexNum) that).isSignificanceTracked()) {
        return ApcomplexNum.valueOf(this).subtract((ApcomplexNum) that);
      }
      return F.complexNum(difference(((ApcomplexNum) that).apcomplexValue()));
    }
    if (that instanceof ComplexNum) {
      return F.complexNum(difference(((ComplexNum) that).apcomplexValue()));
    }
    return INum.super.subtract(that);
  }

  @Override
  public INum subtract(final INum value) {
    final boolean machine = fSignificance == MACHINE || isMachine(value);
    return sumResult(difference(sumOperand(value), widensSum(machine, value)), errorAccuracy(),
        errorAccuracy(value), machine);
  }

  @Override
  public IReal subtractFrom(IReal that) {
    final boolean machine = fSignificance == MACHINE || isMachine(that);
    return sumResult(difference(sumOperand(that), widensSum(machine, that)), errorAccuracy(),
        errorAccuracy(that), machine);
  }

  /**
   * A reciprocal trigonometric or hyperbolic function, or the inverse of one: the real value, the
   * complex one where the function of a real argument is not real, and <code>ComplexInfinity
   * </code> at a pole.
   */
  /**
   * <code>2*sign*E^(-Abs(x))</code>, the value of <code>Sech(x)</code> or <code>Csch(x)</code> if
   * <code>E^(-2*Abs(x))</code> is below the last digit of <code>x</code>; an
   * <code>Underflow()</code> if the library cannot represent it.
   *
   * @return {@link F#NIL} for an argument of ordinary size
   */
  @AllowNIL
  private IExpr reciprocalHyperbolicTail(int sign) {
    final long precision = fApfloat.precision();
    if (fApfloat.scale() <= 18 && (precision == Apfloat.INFINITE
        || Math.abs(fApfloat.doubleValue()) <= (precision + 5) * 1.1513 + 1.0)) {
      return F.NIL;
    }
    if (fApfloat.scale() > 18) {
      return F.Underflow();
    }
    try {
      return valueOf(ApfloatMath.exp(ApfloatMath.abs(fApfloat).negate())
          .multiply(new Apfloat(2 * sign, precision)));
    } catch (ArithmeticException ae) {
      return F.Underflow();
    }
  }

  private static IExpr reciprocalTrig(UnaryOperator<Apfloat> real,
      UnaryOperator<Apcomplex> complex, Apfloat x) {
    try {
      return F.num(real.apply(x));
    } catch (ArithmeticException ae) {
      // the result would be complex, or a pole
      return ApcomplexNum.reciprocalTrig(complex, x);
    }
  }

  @Override
  public IExpr cot() {
    PrecisionLoss.periodic(fApfloat);
    return reciprocalTrig(ApfloatTrigMath::cot, ApcomplexTrigMath::cot, fApfloat);
  }

  @Override
  public IExpr sec() {
    PrecisionLoss.periodic(fApfloat);
    return reciprocalTrig(ApfloatTrigMath::sec, ApcomplexTrigMath::sec, fApfloat);
  }

  @Override
  public IExpr csc() {
    PrecisionLoss.periodic(fApfloat);
    return reciprocalTrig(ApfloatTrigMath::csc, ApcomplexTrigMath::csc, fApfloat);
  }

  @Override
  public IExpr coth() {
    return reciprocalTrig(ApfloatTrigMath::coth, ApcomplexTrigMath::coth, fApfloat);
  }

  @Override
  public IExpr sech() {
    final IExpr tail = reciprocalHyperbolicTail(1);
    if (tail.isPresent()) {
      return tail;
    }
    return reciprocalTrig(ApfloatTrigMath::sech, ApcomplexTrigMath::sech, fApfloat);
  }

  @Override
  public IExpr csch() {
    final IExpr tail = reciprocalHyperbolicTail(fApfloat.signum());
    if (tail.isPresent()) {
      return tail;
    }
    return reciprocalTrig(ApfloatTrigMath::csch, ApcomplexTrigMath::csch, fApfloat);
  }

  @Override
  public IExpr acot() {
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.acot(x, precision),
        z -> ApcomplexTrigMath.acot(z, precision), fApfloat);
  }

  @Override
  public IExpr asec() {
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.asec(x, precision),
        z -> ApcomplexTrigMath.asec(z, precision), fApfloat);
  }

  @Override
  public IExpr acsc() {
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.acsc(x, precision),
        z -> ApcomplexTrigMath.acsc(z, precision), fApfloat);
  }

  @Override
  public IExpr acoth() {
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.acoth(x, precision),
        z -> ApcomplexTrigMath.acoth(z, precision), fApfloat);
  }

  @Override
  public IExpr asech() {
    if (fApfloat.signum() == 0) {
      // an inexact zero has no direction
      return S.Indeterminate;
    }
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.asech(x, precision),
        z -> ApcomplexTrigMath.asech(z, precision), fApfloat);
  }

  @Override
  public IExpr acsch() {
    final long precision = ApcomplexNum.zeroPrecision(fApfloat);
    return reciprocalTrig(x -> ApfloatTrigMath.acsch(x, precision),
        z -> ApcomplexTrigMath.acsch(z, precision), fApfloat);
  }

  @Override
  public ApfloatNum tan() {
    PrecisionLoss.periodic(fApfloat);
    return valueOf(h().tan(fApfloat));
  }

  @Override
  public ApfloatNum tanh() {
    return valueOf(ApfloatTrigMath.tanh(fApfloat, h().precision()));
  }

  @Override
  public IExpr times(final IExpr that) {
    if (that instanceof INumber) {
      return times((INumber) that);
    }
    return INum.super.times(that);
  }

  @Override
  public IInexactNumber times(final IInexactNumber that) {
    if (that instanceof INum) {
      if (that instanceof ApfloatNum) {
        return multiply((ApfloatNum) that);
      }
      final double d = ((Num) that).getRealPart();
      return machineResult(multiply(ApfloatNum.valueOf(d)), () -> wide(fApfloat).multiply(wide(d)));
    }
    if (that instanceof IComplexNum) {
      if (that instanceof ApcomplexNum) {
        return ApcomplexNum.valueOf(this).multiply((ApcomplexNum) that);
      }
      ComplexNum cn = (ComplexNum) that;
      return ApcomplexNum.machineResult(
          ApcomplexNum.valueOf(this)
              .multiply(ApcomplexNum.valueOf(cn.getRealPart(), cn.getImaginaryPart()).asExact()),
          () -> new Apcomplex(wide(fApfloat)).multiply(ApcomplexNum.wide(cn)));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public IInexactNumber times(final INumber that) {
    if (that instanceof IInexactNumber) {
      return times((IInexactNumber) that);
    }
    if (that instanceof IReal) {
      return productResult(h().multiply(extendedValue(), extendedValue((IReal) that)), that);
    }
    if (that instanceof ComplexSym) {
      if (isSignificanceTracked()) {
        // an exact number adds no error
        return ApcomplexNum.valueOf(this).times(that);
      }
      return F.complexNum(fApfloat.multiply(that.apcomplexValue()));
    }
    throw new java.lang.ArithmeticException();
  }

  @Override
  public ApfloatNum toDegrees() {
    FixedPrecisionApfloatHelper h = h();
    // radians * (180 / Pi)
    return valueOf(toDegrees(fApfloat, h));
  }

  /** {@inheritDoc} */
  @Override
  public int toInt() throws ArithmeticException {
    return fApfloat.intValueExact();
  }

  /** {@inheritDoc} */
  @Override
  public int toIntDefault(int defaultValue) {
    try {
      return fApfloat.intValueExact();
    } catch (RuntimeException rex) {
      // ArithmeticException
      Errors.rethrowsInterruptException(rex);
    }
    return defaultValue;
  }

  /** {@inheritDoc} */
  @Override
  public long toLong() throws ArithmeticException {
    return fApfloat.longValueExact();
  }

  /** {@inheritDoc} */
  @Override
  public long toLongDefault(long defaultValue) {
    try {
      return fApfloat.longValueExact();
    } catch (RuntimeException rex) {
      // ArithmeticException
      Errors.rethrowsInterruptException(rex);
    }
    return defaultValue;
  }

  @Override
  public ApfloatNum toRadians() {
    FixedPrecisionApfloatHelper h = h();
    // degrees * (Pi / 180)
    return valueOf(toRadians(fApfloat, h));
  }

  /** {@inheritDoc} */
  @Override
  public String toString() {
    if (fSignificance == ZERO_ACCURACY) {
      return "0``" + digitsString(fDigits);
    }
    Apfloat rounded = ApfloatRounding.roundToPrecision(fApfloat);
    String str = rounded.toString();
    if (ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      return str.replace("e", "E");
    }
    String precision =
        fSignificance == TRACKED ? digitsString(fDigits) : Long.toString(rounded.precision());
    int index = str.indexOf('e');
    if (index > 0) {
      String exponentStr = str.substring(index + 1);
      String result = str.substring(0, index);
      return result + "`" + precision + "*10^" + exponentStr;
    }
    return str + "`" + precision;
  }

  @Override
  public ApfloatNum ulp() {
    return valueOf(h().ulp(Apfloat.ONE));
  }

  @Override
  public ApfloatNum zero() {
    return valueOf(Apfloat.ZERO);
  }
}
