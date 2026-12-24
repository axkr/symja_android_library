package org.matheclipse.core.expression;

import org.matheclipse.core.basic.Config;
import org.matheclipse.external.apfloat.ApcomplexExpIntegralMath;
import org.matheclipse.external.apfloat.ApcomplexParts;
import org.matheclipse.external.apfloat.ApcomplexSignificance;
import org.matheclipse.external.apfloat.ApcomplexSignificance.Accuracy;
import org.matheclipse.external.apfloat.HypergeometricUWorkaround;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.matheclipse.external.apfloat.ApfloatRounding;
import org.matheclipse.external.apfloat.ApfloatSignificance;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.NumericComputationException;
import org.apfloat.OverflowException;
import org.hipparchus.complex.Complex;
import org.matheclipse.external.apfloat.ApcomplexEllipticMath;
import org.matheclipse.external.apfloat.ApcomplexZetaMath;
import org.matheclipse.external.apfloat.ApcomplexTrigMath;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.external.apfloat.ApfloatExceptions;
import org.matheclipse.external.apfloat.ApfloatFunctions;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.external.apfloat.ApfloatTolerance;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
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
 * <code>IComplexNum</code> implementation which wraps a {@link Apcomplex} value to represent a
 * numeric complex floating-point number.
 */
public class ApcomplexNum implements IComplexNum {

  /** */
  private static final long serialVersionUID = -6033055105824482264L;

  /** The square root of -1. A number representing "0.0 + 1.0i" */
  public static final ApcomplexNum I = new ApcomplexNum(Apcomplex.I);

  /** A complex number representing "1.0 + 0.0i" */
  public static final ApcomplexNum ONE = new ApcomplexNum(Apcomplex.ONE);

  /** A complex number representing "-1.0 + 0.0i" */
  public static final ApcomplexNum MINUS_ONE = new ApcomplexNum(new Apfloat(-1));

  /** A complex number representing "0.0 + 0.0i" */
  public static final ApcomplexNum ZERO = new ApcomplexNum(Apcomplex.ZERO);

  public static ApcomplexNum valueOf(final Apcomplex value) {
    return new ApcomplexNum(value);
  }

  public static ApcomplexNum valueOf(final Apfloat real) {
    return new ApcomplexNum(real);
  }

  public static ApcomplexNum valueOf(final Apfloat real, final Apfloat imag) {
    return new ApcomplexNum(real, imag);
  }

  /**
   * A complex number with the absolute error <code>10^-accuracy10</code>, shared equally by the
   * parts; a part which is zero is exact.
   *
   * @param value the value
   * @param accuracy10 the decimal accuracy, <code>Infinity</code> for the value of an exact number,
   *        <code>NaN</code> for a number without a precision of its own
   */
  public static ApcomplexNum valueOf(final Apcomplex value, final double accuracy10) {
    if (Double.isNaN(accuracy10)) {
      return new ApcomplexNum(value);
    }
    if (Double.isInfinite(accuracy10) && accuracy10 > 0) {
      return exact(value);
    }
    return valueOf(value, Accuracy.shared(value, accuracy10));
  }

  /**
   * A complex number whose parts have absolute errors of their own: each part keeps the digits it
   * is known to, a part below its error is a zero of its accuracy, and a part of infinite accuracy
   * is exact.
   */
  static ApcomplexNum valueOf(final Apcomplex value, final Accuracy accuracy) {
    if (Double.isNaN(accuracy.re()) || Double.isNaN(accuracy.im())) {
      return new ApcomplexNum(value);
    }
    if (accuracy.isExact()) {
      return exact(value);
    }
    final ApcomplexNum result =
        new ApcomplexNum(ApcomplexSignificance.knownDigits(value, accuracy));
    result.fSignificance = TRACKED;
    result.fReAccuracy = accuracy.re();
    result.fImAccuracy = accuracy.im();
    result.fNormAccuracy = accuracy.norm();
    result.fExtended = ApcomplexSignificance.calculationDigits(value, accuracy);
    return result;
  }

  /** The value of an exact number in a numeric calculation: it adds no error. */
  public static ApcomplexNum exact(final Apcomplex value) {
    final ApcomplexNum result = new ApcomplexNum(value);
    result.fSignificance = EXACT;
    return result;
  }

  /**
   * The value of a machine number in a calculation with arbitrary precision: it adds no error, as
   * the binary number it is, but <code>N</code> doesn't give it more digits.
   */
  static ApcomplexNum machine(final double real, final double imaginary) {
    final ApcomplexNum result = valueOf(real, imaginary);
    result.fSignificance = MACHINE;
    return result;
  }

  /**
   * The machine number of <code>value</code>, or an arbitrary precision number of machine precision
   * if a part is beyond the double range.
   */
  public static INumber machineOrPromoted(final Apcomplex value) {
    final double re = ApfloatNumbers.nearestDouble(value.real());
    final double im = ApfloatNumbers.nearestDouble(value.imag());
    return Double.isInfinite(re) || Double.isInfinite(im)
        ? valueOf(ApfloatNumbers.precisionOfParts(value, ParserConfig.MACHINE_PRECISION))
        : F.complexNum(re, im);
  }

  /** Test if this is the value of a machine number, see {@link #MACHINE}. */
  public boolean isMachineValue() {
    return fSignificance == MACHINE;
  }

  /** Test if this is the value of an exact number, see {@link #EXACT}. */
  public boolean isExactValue() {
    return fSignificance == EXACT;
  }

  /** Test if the precision is the one of the digits, see {@link #UNTRACKED}. */
  public boolean isUntracked() {
    return fSignificance == UNTRACKED;
  }

  /** A real arbitrary-precision number as a complex number, with its error. */
  public static ApcomplexNum valueOf(final ApfloatNum real) {
    if (real.isSignificanceTracked()) {
      return valueOf(new Apcomplex(real.extendedValue()), real.significanceAccuracy());
    }
    if (real.isExactValue() || real.isMachineValue()) {
      final ApcomplexNum result = exact(new Apcomplex(real.apfloatValue()));
      result.fRounded = real.isRounded();
      return result;
    }
    return new ApcomplexNum(real.apfloatValue());
  }

  /**
   * A complex number of a real and an imaginary part, which keep their errors; an exact part has
   * none.
   */
  public static ApcomplexNum valueOf(final IReal re, final IReal im) {
    final Apcomplex value = new Apcomplex(re.apfloatValue(), im.apfloatValue());
    if (!isTracked(re) && !isTracked(im)) {
      return new ApcomplexNum(value);
    }
    return valueOf(new Apcomplex(extendedValue(re), extendedValue(im)),
        new Accuracy(partAccuracy(re), partAccuracy(im)));
  }

  private static Apfloat extendedValue(final IReal part) {
    return part instanceof ApfloatNum ? ((ApfloatNum) part).extendedValue() : part.apfloatValue();
  }

  private static double partAccuracy(final IReal part) {
    return part instanceof ApfloatNum ? ((ApfloatNum) part).significanceAccuracy()
        : Double.POSITIVE_INFINITY;
  }

  /** This value as the value of an exact or a machine number, see {@link #EXACT}. */
  public ApcomplexNum asExact() {
    return fSignificance == EXACT ? this : exact(fApcomplex);
  }

  /** This value as the rounded value of a function of exact numbers. */
  public ApcomplexNum asRounded() {
    final ApcomplexNum result = exact(fApcomplex);
    result.fRounded = true;
    return result;
  }

  /** Test if this number has an error of its own, see {@link #TRACKED}. */
  public boolean isSignificanceTracked() {
    return fSignificance == TRACKED;
  }

  /**
   * The decimal accuracy: <code>Infinity</code> for the value of an exact number; for a number
   * without a precision of its own the one of its digits.
   */
  public double accuracy10() {
    switch (fSignificance) {
      case TRACKED:
        return accuracy(this).total();
      case EXACT:
      case MACHINE:
        return Double.POSITIVE_INFINITY;
      default:
        final long precision = fApcomplex.precision();
        if (precision == Apcomplex.INFINITE || ApfloatNumbers.isZeroValue(fApcomplex)) {
          return Double.POSITIVE_INFINITY;
        }
        return precision - ApfloatSignificance.log10Abs(fApcomplex);
    }
  }

  /**
   * The decimal precision, a real number: the accuracy plus <code>Log10(Abs(z))</code>,
   * <code>0</code> for a zero.
   */
  public double precision10() {
    switch (fSignificance) {
      case TRACKED:
        return ApfloatNumbers.isZeroValue(fApcomplex) ? 0.0
            : accuracy10() + ApfloatSignificance.log10Abs(fApcomplex);
      case EXACT:
      case MACHINE:
        return Double.POSITIVE_INFINITY;
      default:
        final long precision = fApcomplex.precision();
        return precision == Apcomplex.INFINITE ? Double.POSITIVE_INFINITY : precision;
    }
  }

  /**
   * The result <code>value</code> of an operation on numbers without a tracked precision, with no
   * more digits than its arbitrary precision operands have: the engine computes with the largest
   * precision of its input, which a number of more digits elsewhere in the input can have raised,
   * and those extra digits of the result would be noise.
   *
   * @param operand the other operand or <code>null</code>
   */
  private static Apcomplex operandDigits(final Apcomplex value, final ApcomplexNum self,
      final Object operand) {
    long digits = self.fSignificance == UNTRACKED ? self.fApcomplex.precision() : Apcomplex.INFINITE;
    if (operand instanceof ApcomplexNum && ((ApcomplexNum) operand).fSignificance == UNTRACKED) {
      digits = Math.min(digits, ((ApcomplexNum) operand).fApcomplex.precision());
    } else if (operand instanceof ApfloatNum && !((ApfloatNum) operand).isSignificanceTracked()) {
      final long precision = ((ApfloatNum) operand).apfloatValue().precision();
      if (precision > 0) {
        digits = Math.min(digits, precision);
      }
    }
    if (digits <= 0 || digits == Apcomplex.INFINITE || value.precision() <= digits) {
      return value;
    }
    return value.precision(digits);
  }

  private static boolean isTracked(final Object operand) {
    if (operand instanceof ApcomplexNum) {
      return ((ApcomplexNum) operand).isSignificanceTracked();
    }
    return operand instanceof ApfloatNum && ((ApfloatNum) operand).isSignificanceTracked();
  }

  /**
   * The accuracies of the parts of an operand: exact numbers and machine numbers, which are taken
   * as the binary numbers they are, add no error.
   */
  private static Accuracy accuracy(final Object operand) {
    if (operand instanceof ApcomplexNum) {
      final ApcomplexNum z = (ApcomplexNum) operand;
      return z.fSignificance == TRACKED
          ? new Accuracy(z.fReAccuracy, z.fImAccuracy, z.fNormAccuracy)
          : Accuracy.shared(z.fApcomplex, z.accuracy10());
    }
    if (operand instanceof ApfloatNum) {
      return Accuracy.ofReal(((ApfloatNum) operand).significanceAccuracy());
    }
    return Accuracy.EXACT;
  }

  /**
   * The accuracies of the parts of this number, <code>Infinity</code> for an exact part.
   */
  public Accuracy accuracy() {
    return accuracy(this);
  }

  /**
   * Test if an operation with <code>operand</code> carries errors: one of the numbers has an error
   * of its own, and significance arithmetic isn't suspended.
   */
  private boolean carriesErrors(final Object operand) {
    return (isTracked(this) || isTracked(operand))
        && !EvalEngine.get().isSignificanceSuspended();
  }

  /** The value of an operand, or <code>null</code>. */
  private static Apcomplex operandValue(final Object operand) {
    if (operand instanceof ApcomplexNum) {
      return ((ApcomplexNum) operand).calculationValue();
    }
    if (operand instanceof INumber) {
      return ((INumber) operand).apcomplexValue();
    }
    if (operand instanceof Apcomplex) {
      return (Apcomplex) operand;
    }
    if (operand instanceof Double) {
      return new Apcomplex(new Apfloat(((Double) operand).doubleValue()));
    }
    return null;
  }

  /**
   * The result <code>value</code> of an operation without errors: the value of a machine number, if
   * one operand is one and the other one is exact.
   */
  private ApcomplexNum untrackedResult(final Apcomplex value, final Object operand) {
    final ApcomplexNum result = new ApcomplexNum(operandDigits(value, this, operand));
    final boolean machine = fSignificance == MACHINE || isMachineOperand(operand);
    if (machine && isExactOrMachine(this) && isExactOrMachine(operand)) {
      result.fSignificance = MACHINE;
    }
    return result;
  }

  private static boolean isMachineOperand(final Object operand) {
    return operand instanceof Double || operand instanceof Num || operand instanceof ComplexNum
        || (operand instanceof ApfloatNum && ((ApfloatNum) operand).isMachineValue())
        || (operand instanceof ApcomplexNum && ((ApcomplexNum) operand).isMachineValue());
  }

  private static boolean isExactOrMachine(final Object operand) {
    return isMachineOperand(operand)
        || (operand instanceof INumber && ((INumber) operand).isExactNumber())
        || (operand instanceof ApfloatNum && ((ApfloatNum) operand).isExactValue())
        || (operand instanceof ApcomplexNum && ((ApcomplexNum) operand).fSignificance == EXACT);
  }

  /**
   * The sum <code>value</code> of this number and <code>operand</code>: the absolute errors of the
   * parts add.
   */
  private ApcomplexNum sumResult(final Apcomplex value, final Object operand) {
    final Accuracy rounding =
        ApcomplexSignificance.sum(roundingAccuracy(this), roundingAccuracy(operand));
    if (!carriesErrors(operand)) {
      if (ApfloatNumbers.isZeroValue(value) && !ApfloatNumbers.isZeroValue(fApcomplex)) {
        // the operands cancel: a zero to the accuracy of the operands, not an exact zero
        final double accuracy = Math.min(accuracy10(), accuracy(operand).total());
        if (Double.isFinite(accuracy)) {
          return valueOf(value, accuracy);
        }
      }
      return cancelsRounded(value, rounding, operand) ? valueOf(value, rounding)
          : untrackedResult(value, operand);
    }
    final Accuracy accuracy = ApcomplexSignificance.sum(accuracy(this), accuracy(operand));
    // the rounding error of a function value of exact numbers counts if it is the larger one
    final boolean rounded = fRounded
        || (operand instanceof ApcomplexNum && ((ApcomplexNum) operand).fRounded)
        || (operand instanceof ApfloatNum && ((ApfloatNum) operand).isRounded());
    return valueOf(value, rounded && rounding.total() < accuracy.total() - ApfloatNum.ROUNDING_DIGITS
        ? ApcomplexSignificance.sum(accuracy, rounding)
        : accuracy);
  }

  /**
   * The accuracies of the rounded parts of the value of an exact number, see
   * {@link ApfloatNum#roundingAccuracy()}.
   */
  private static Accuracy roundingAccuracy(final Object operand) {
    if (operand instanceof ApfloatNum) {
      return Accuracy.ofReal(((ApfloatNum) operand).roundingAccuracy());
    }
    if (operand instanceof ApcomplexNum && ((ApcomplexNum) operand).fSignificance == EXACT) {
      final ApcomplexNum z = (ApcomplexNum) operand;
      return new Accuracy(ApfloatAccuracy.roundingAccuracy(z.fApcomplex.real(), z.fRounded),
          ApfloatAccuracy.roundingAccuracy(z.fApcomplex.imag(), z.fRounded));
    }
    return Accuracy.EXACT;
  }

  /**
   * Test if the sum <code>value</code> of the values of exact numbers has clearly fewer digits than
   * its terms, which have the accuracies <code>rounding</code>: the rounding errors of the terms
   * are no longer small against it.
   */
  private boolean cancelsRounded(final Apcomplex value, final Accuracy rounding,
      final Object operand) {
    if (rounding.isExact() || !isExactOrMachine(this) || !isExactOrMachine(operand)
        || EvalEngine.get().isSignificanceSuspended()) {
      return false;
    }
    final long digits = Math.min(fApcomplex.precision(), operandValue(operand).precision());
    return ApfloatNumbers.isZeroValue(value) || rounding.total()
        + ApfloatSignificance.log10Abs(value) < digits - ApfloatNum.ROUNDING_DIGITS;
  }

  /** The product <code>value</code> of this number and <code>operand</code>. */
  private ApcomplexNum productResult(final Apcomplex value, final Object operand) {
    final Apcomplex that = operandValue(operand);
    if (that == null || !carriesErrors(operand)) {
      return untrackedResult(value, operand);
    }
    return valueOf(value,
        ApcomplexSignificance.product(calculationValue(), accuracy(this), that, accuracy(operand)));
  }

  /** The quotient <code>value</code> of this number by <code>operand</code>. */
  private ApcomplexNum quotientResult(final Apcomplex value, final Object operand) {
    final Apcomplex that = operandValue(operand);
    if (that == null || !carriesErrors(operand)) {
      return untrackedResult(value, operand);
    }
    return valueOf(value,
        ApcomplexSignificance.quotient(calculationValue(), accuracy(this), that,
            accuracy(operand)));
  }

  /** The value of <code>operation</code>, a sign flip or a conjugate, with the errors of this. */
  private ApcomplexNum sameSignificance(final UnaryOperator<Apcomplex> operation) {
    final ApcomplexNum result = new ApcomplexNum(operation.apply(fApcomplex));
    result.fSignificance = fSignificance;
    result.fRounded = fRounded;
    result.fReAccuracy = fReAccuracy;
    result.fImAccuracy = fImAccuracy;
    result.fNormAccuracy = fNormAccuracy;
    if (fExtended != null) {
      result.fExtended = operation.apply(fExtended);
    }
    return result;
  }

  /** The power <code>value</code> of this number to an exact integer. */
  private ApcomplexNum integerPowerResult(final Apcomplex value, final long n) {
    if (n == 0 || ApfloatNumbers.isZeroValue(fApcomplex) || !carriesErrors(null)) {
      return untrackedResult(value, null);
    }
    return valueOf(value,
        ApcomplexSignificance.integerPower(calculationValue(), accuracy(this), n));
  }

  /**
   * The value of a periodic function at this number, if its error covers the phase of the
   * function: a zero of the size which the value can have, <code>0``0</code> for
   * <code>Exp(10^30*1.`20*I)</code>, <code>ComplexInfinity</code> if it can be next to a pole, or
   * <code>Indeterminate</code> if the size can be beyond the range of a number.
   *
   * @return {@link F#NIL} if the function isn't periodic, or digits of its phase are known
   */
  public @AllowNIL IExpr unknownPhaseResult(final ApfloatSignificance.Function function) {
    if (fSignificance != TRACKED || !carriesErrors(null)) {
      return F.NIL;
    }
    final ApcomplexSignificance.Value value =
        ApcomplexSignificance.unknownPhaseValue(function, fApcomplex, accuracy(this));
    if (value == null) {
      return F.NIL;
    }
    final double accuracy = value.accuracy().re();
    if (accuracy == Double.NEGATIVE_INFINITY && function != ApfloatSignificance.Function.EXP) {
      return F.CComplexInfinity;
    }
    if (accuracy < Long.MIN_VALUE) {
      final double smallest =
          fApcomplex.real().doubleValue() - Math.pow(10.0, -accuracy(this).re());
      if (smallest * Math.log10(Math.E) > Long.MAX_VALUE) {
        throw new OverflowException("Overflow");
      }
      return S.Indeterminate;
    }
    return valueOf(value.value(),
        value.accuracy().min(new Accuracy(h().precision(), h().precision())));
  }

  /**
   * The value <code>value</code> of a function at this number, with the errors which the errors of
   * this number make in it.
   */
  public ApcomplexNum functionResult(final ApfloatSignificance.Function function,
      final Apcomplex value) {
    if (!carriesErrors(null) || ApfloatNumbers.isZeroValue(fApcomplex)) {
      return valueOf(value);
    }
    final Accuracy accuracy =
        ApcomplexSignificance.functionValue(function, fApcomplex, accuracy(this), value);
    if (accuracy == null) {
      return valueOf(value);
    }
    if (fApcomplex.imag().signum() == 0 && Double.isInfinite(fImAccuracy)) {
      return valueOf(ApcomplexSignificance.withConstantDigits(value, accuracy), accuracy);
    }
    return valueWithDigits(value, accuracy,
        digits -> ApcomplexSignificance.evaluate(function, fApcomplex, digits));
  }

  /** See {@link ApcomplexSignificance#withDigits}. */
  private ApcomplexNum valueWithDigits(final Apcomplex value, final Accuracy accuracy,
      final LongFunction<Apcomplex> evaluate) {
    // the engine can calculate with more digits than the value was calculated with
    final ApcomplexSignificance.Value exact = ApcomplexSignificance.withDigits(value, accuracy,
        Math.min(h().precision(), value.precision()), evaluate);
    return valueOf(exact.value(), exact.accuracy());
  }

  /**
   * This number as a result of <code>N(expr, precision)</code>: both parts get the same accuracy,
   * which gives the number that precision, or keep their own if that is lower. An exact part which
   * is zero stays exact.
   *
   * @param precision the requested decimal precision
   */
  public ApcomplexNum withRequestedPrecision(final double precision) {
    if (fSignificance == MACHINE || ApfloatNumbers.isZeroValue(fApcomplex)
        || precision10() < (fSignificance == UNTRACKED ? Math.round(precision) : precision)) {
      // fewer digits than asked for: they are not made up
      return this;
    }
    return withMaximumPrecision(precision);
  }

  /**
   * This number with a precision of at most <code>precision</code>, see
   * {@link #withRequestedPrecision(double)}.
   */
  public ApcomplexNum withMaximumPrecision(final double precision) {
    if (ApfloatNumbers.isZeroValue(fApcomplex)) {
      return this;
    }
    final double total =
        Math.min(precision, precision10()) - ApfloatSignificance.log10Abs(fApcomplex);
    Accuracy accuracy = Accuracy.shared(fApcomplex, total);
    if (fSignificance == TRACKED) {
      accuracy = accuracy.min(accuracy(this));
    }
    return valueOf(calculationValue(), accuracy);
  }

  /**
   * A part of this number as a real number, known to its accuracy: a part below its error is a
   * zero of that accuracy, and an exact integer is one again, like the <code>3</code> in
   * <code>7.`18+3*I</code>.
   */
  private IReal knownRealPart(final Apfloat part, final double accuracy10) {
    if (part.signum() == 0 && fSignificance != MACHINE && Double.isInfinite(accuracy10)) {
      return F.C0;
    }
    if (fSignificance == TRACKED && Double.isInfinite(accuracy10) && !fRounded && part.isInteger()
        && part.scale() <= part.precision()) {
      return F.ZZ(part.truncate().toBigInteger());
    }
    if (fSignificance == EXACT || (fSignificance == TRACKED && Double.isInfinite(accuracy10))) {
      return ApfloatNum.exact(part);
    }
    if (fSignificance == MACHINE) {
      return ApfloatNum.valueOf(ApfloatNumbers.nearestDouble(part));
    }
    if (fSignificance != TRACKED) {
      return F.num(part);
    }
    if (part.signum() == 0) {
      return ApfloatNum.zero(accuracy10);
    }
    final double precision = accuracy10 + ApfloatSignificance.log10Abs(part);
    return precision <= 0.0 ? ApfloatNum.zero(accuracy10) : ApfloatNum.valueOf(part, precision);
  }

  /**
   * Create a <code>ApcomplexNum</code> complex number from the real and imaginary <code>BigInteger
   * </code> parts.
   *
   * @param realNumerator the real numbers numerator part
   * @param realDenominator the real numbers denominator part
   * @param imagNumerator the imaginary numbers numerator part
   * @param imagDenominator the imaginary numbers denominator part
   * @return a new <code>ApcomplexNum</code> complex number object
   */
  public static ApcomplexNum valueOf(final BigInteger realNumerator,
      final BigInteger realDenominator, final BigInteger imagNumerator,
      final BigInteger imagDenominator) {
    FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    long prec = h.precision();
    Apfloat real = h.divide(ApfloatNumbers.apfloatOf(realNumerator, prec),
        ApfloatNumbers.apfloatOf(realDenominator, prec));
    Apfloat imag = h.divide(ApfloatNumbers.apfloatOf(imagNumerator, prec),
        ApfloatNumbers.apfloatOf(imagDenominator, prec));
    return new ApcomplexNum(real, imag);
  }

  public static ApcomplexNum valueOf(final Complex c, long precision) {
    return valueOf(new Apcomplex(new Apfloat(new BigDecimal(c.getReal()), precision),
        new Apfloat(new BigDecimal(c.getImaginary()), precision)));
  }

  /** A complex number representing "NaN + NaNi" */
  // public static final ApfloatComplexNum NaN = valueOf(Double.NaN,
  // Double.NaN);


  /**
   * An {@link Apfloat} for a machine double, refusing one that cannot be represented.
   *
   * <p>
   * Apfloat has no representation for an infinity or a NaN and answers a
   * {@link NumberFormatException} for either, which none of the arithmetic below expects: it
   * escapes the built-in that asked for the operation instead of being reported. A Symja exception
   * is turned into a message and an unevaluated result by
   * {@code EvalEngine#evalASTBuiltinFunction}. This mirrors {@code DMath#apfloatOf(double)}.
   *
   * @param value the machine double to convert
   * @return the value as an arbitrary precision number
   */
  private static Apfloat apfloatOf(final double value) {
    if (!Double.isFinite(value)) {
      throw new SymjaMathException(
          "cannot convert " + value + " into an arbitrary precision number");
    }
    return new Apfloat(value);
  }

  public static ApcomplexNum valueOf(final double real) {
    return valueOf(EvalEngine.getApfloat().valueOf(new Apcomplex(apfloatOf(real))));
  }

  public static ApcomplexNum valueOf(final double real, final double imaginary) {
    return valueOf(
        EvalEngine.getApfloat().valueOf(new Apcomplex(apfloatOf(real), apfloatOf(imaginary))));
  }


  public static ApcomplexNum valueOf(final String realPart, final String imaginaryPart,
      long precision) {
    return new ApcomplexNum(realPart, imaginaryPart, precision);
  }

  Apcomplex fApcomplex;

  /** The precision is the one of {@link #fApcomplex}, as before significance arithmetic. */
  private static final byte UNTRACKED = 0;

  /**
   * The parts have the absolute errors <code>10^-fReAccuracy</code> and
   * <code>10^-fImAccuracy</code>: a complex number of numbers of a precision of their own, or a
   * result of significance arithmetic. No part shows more digits than it is known to.
   */
  private static final byte TRACKED = 1;

  /** The value of an exact number, or of a machine number, in a numeric calculation: no error. */
  private static final byte EXACT = 2;

  /**
   * A machine number, or a result of machine numbers and exact numbers: it adds no error, but
   * <code>N</code> doesn't give it more digits.
   */
  private static final byte MACHINE = 3;

  /**
   * What the accuracies mean, see {@link #UNTRACKED}, {@link #TRACKED}, {@link #EXACT} and
   * {@link #MACHINE}. The default <code>0</code> keeps numbers serialized before significance arithmetic as they were.
   */
  private byte fSignificance = UNTRACKED;

  /** The decimal accuracy of the real part of a {@link #TRACKED} number. */
  private double fReAccuracy;

  /** The decimal accuracy of the imaginary part of a {@link #TRACKED} number. */
  private double fImAccuracy;

  /** The decimal accuracy of a {@link #TRACKED} number as a whole, see {@link Accuracy#norm()}. */
  private double fNormAccuracy;

  /**
   * The value of a {@link #TRACKED} number with the digits the number is known to as a whole, if
   * they are more than the known digits of the parts; else <code>null</code>.
   */
  private Apcomplex fExtended;

  /** An {@link #EXACT} value which was calculated and rounded, see {@link #asRounded()}. */
  private boolean fRounded;

  /** The value for sums, products and powers, see {@link #fExtended}. */
  private Apcomplex calculationValue() {
    return fExtended != null ? fExtended : fApcomplex;
  }

  /**
   * The helper for calculations with this number: the engine's while a precision is set, else one
   * of this number's precision - see {@link EvalEngine#getApfloat(long)}.
   */
  private FixedPrecisionApfloatHelper h() {
    if (fApcomplex == null) {
      // while the number is constructed
      return EvalEngine.getApfloat();
    }
    return EvalEngine.getApfloat(fApcomplex.precision());
  }

  /** The helper for calculations with {@link #calculationValue()}. */
  private FixedPrecisionApfloatHelper calculationHelper() {
    return EvalEngine.getApfloat(calculationValue().precision());
  }

  /**
   * The helper for an operation with <code>operand</code>. A number with a precision of its own is
   * calculated with all its digits, also if the engine works with fewer: in
   * <code>{1.5,2*x}</code> the product keeps the 30 digits of <code>x</code>.
   */
  private FixedPrecisionApfloatHelper calculationHelper(final Object operand) {
    long digits = Apfloat.INFINITE;
    if (isTracked(this)) {
      digits = calculationValue().precision();
    }
    if (isTracked(operand)) {
      digits = Math.min(digits, operandValue(operand).precision());
    }
    return EvalEngine.widened(calculationHelper(), digits);
  }

  /** The value of an operand; an exact number is converted with the digits of the helper. */
  private static Apcomplex operandValue(final Object operand, final FixedPrecisionApfloatHelper h) {
    return (operand instanceof IRational || operand instanceof IComplex)
        && h.precision() > EvalEngine.getApfloat().precision()
            ? ApfloatNum.exactValue((INumber) operand, h)
            : operandValue(operand);
  }

  private ApcomplexNum(Apcomplex complex) {
    fApcomplex = complex;
  }

  private ApcomplexNum(Apfloat real) {
    fApcomplex = new Apcomplex(real);
  }

  private ApcomplexNum(Apfloat real, Apfloat imag) {
    fApcomplex = new Apcomplex(real, imag);
  }

  private ApcomplexNum(final String realPart, String imaginaryPart, long precision) {
    fApcomplex =
        new Apcomplex(new Apfloat(realPart, precision), new Apfloat(imaginaryPart, precision));
  }

  @Override
  public INumber abs() {
    final Apfloat abs = calculationHelper(null).abs(calculationValue());
    if (fSignificance == TRACKED) {
      if (abs.signum() == 0) {
        return ApfloatNum.zero(accuracy10());
      }
      final double accuracy =
          ApcomplexSignificance.absAccuracy(calculationValue(), accuracy(this));
      final double precision = accuracy + ApfloatSignificance.log10Abs(abs);
      return precision <= 0.0 ? ApfloatNum.zero(accuracy) : ApfloatNum.valueOf(abs, precision);
    }
    return ApfloatNum.valueOf(abs);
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

  /** {@inheritDoc} */
  @Override
  public long accept(IVisitorLong visitor) {
    return visitor.visit(this);
  }

  @Override
  public ApcomplexNum acos() {
    return valueOf(h().acos(fApcomplex));
  }

  @Override
  public ApcomplexNum acosh() {
    return valueOf(h().acosh(fApcomplex));
  }

  /**
   * The sum with a number; the digits which cancel are reported to {@link PrecisionLoss}.
   *
   * <p>
   * The four operations are done with the real and the imaginary parts, each with the digits of
   * the precision. The complex operations of the helper give both parts of a number one accuracy
   * and cut the smaller part off at it: <code>Exp(1000)+I</code> had no imaginary part.
   */
  private Apcomplex sumWith(final Object operand) {
    final FixedPrecisionApfloatHelper h = calculationHelper(operand);
    final Apcomplex that = operandValue(operand, h);
    final Apcomplex value = calculationValue();
    return PrecisionLoss.sum(value, that, new Apcomplex(h.add(value.real(), that.real()),
        h.add(value.imag(), that.imag())));
  }

  /** The difference to a number; the digits which cancel are reported. */
  private Apcomplex difference(final Object operand) {
    final FixedPrecisionApfloatHelper h = calculationHelper(operand);
    final Apcomplex that = operandValue(operand, h);
    final Apcomplex value = calculationValue();
    return PrecisionLoss.sum(value, that, new Apcomplex(h.subtract(value.real(), that.real()),
        h.subtract(value.imag(), that.imag())));
  }

  /** The product with a number, by parts - see {@link #sumWith(Object)}. */
  private Apcomplex product(final Object operand) {
    final FixedPrecisionApfloatHelper h = calculationHelper(operand);
    return ApcomplexParts.product(calculationValue(), operandValue(operand, h), h);
  }

  /** The quotient by a number, by parts - see {@link #sumWith(Object)}. */
  private Apcomplex quotient(final Object operand) {
    final FixedPrecisionApfloatHelper h = calculationHelper(operand);
    return ApcomplexParts.quotient(calculationValue(), operandValue(operand, h), h);
  }

  public ApcomplexNum add(final ApcomplexNum that) {
    return sumResult(sumWith(that), that);
  }

  @Override
  public ApcomplexNum add(double value) {
    // add, not divide: this was a copy of divide(double) below, so (6+8i).add(2.0) answered 3+4i
    // instead of 8+8i. IExpr#add(double) is defined as plus(F.num(that)).
    return sumResult(sumWith(new Apcomplex(apfloatOf(value))), Double.valueOf(value));
  }

  @Override
  public IComplexNum add(final IComplexNum val) {
    return sumResult(sumWith(val), val);
  }

  @Override
  public IExpr agm(IExpr arg2) {
    if (arg2 instanceof INumber) {
      return valueOf(h().agm(fApcomplex, ((INumber) arg2).apcomplexValue()));
    }
    return IComplexNum.super.agm(arg2);
  }

  @Override
  public IExpr airyAi() {
    try {
      return valueOf(h().airyAi(fApcomplex));
    } catch (LossOfPrecisionException lope) {
      // no digit of the phase of a large argument is left
      return F.NIL;
    }
  }

  @Override
  public IExpr airyAiPrime() {
    try {
      return valueOf(h().airyAiPrime(fApcomplex));
    } catch (LossOfPrecisionException lope) {
      // no digit of the phase of a large argument is left
      return F.NIL;
    }
  }

  @Override
  public IExpr airyBi() {
    try {
      return valueOf(h().airyBi(fApcomplex));
    } catch (LossOfPrecisionException lope) {
      // no digit of the phase of a large argument is left
      return F.NIL;
    }
  }

  @Override
  public IExpr airyBiPrime() {
    try {
      return valueOf(h().airyBiPrime(fApcomplex));
    } catch (LossOfPrecisionException lope) {
      // no digit of the phase of a large argument is left
      return F.NIL;
    }
  }

  @Override
  public IExpr angerJ(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().angerJ(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.angerJ(arg2);
  }

  @Override
  public ApcomplexNum apcomplexNumValue() {
    return this;
  }

  @Override
  public Apcomplex apcomplexValue() {
    return fApcomplex;
  }

  @Override
  public ApcomplexNum asin() {
    return valueOf(h().asin(fApcomplex));
  }

  @Override
  public ApcomplexNum asinh() {
    return valueOf(h().asinh(fApcomplex));
  }

  @Override
  public ApcomplexNum atan() {
    return valueOf(h().atan(fApcomplex));
  }

  @Override
  public IExpr atan2(IExpr value) {
    try {
      if (value instanceof ApcomplexNum) {
        Apcomplex th = fApcomplex;
        Apcomplex x = ((ApcomplexNum) value).fApcomplex;

        // compute r = sqrt(x^2+y^2)
        FixedPrecisionApfloatHelper h = h();
        final Apcomplex r = h.sqrt(h.add(h.multiply(x, x), h.multiply(th, th)));

        if (x.real().compareTo(Apfloat.ZERO) >= 0) {
          // compute atan2(y, x) = 2 atan(y / (r + x))
          return valueOf(h.multiply(h.atan(h.divide(th, h.add(r, x))), new Apfloat(2)));
        } else {
          // compute atan2(y, x) = +/- pi - 2 atan(y / (r - x))
          return valueOf(
              h.add(h.multiply(h.atan(h.divide(th, h.subtract(r, x))), new Apfloat(-2)), h.pi()));
        }
      }
      return IComplexNum.super.atan2(value);
    } catch (ArithmeticException aex) {
      // Indeterminate expression `1` encountered.
      Errors.printMessage(S.ArcTan, "indet", F.list(F.ArcTan(value, this)), EvalEngine.get());
      return S.Indeterminate;
    }
  }

  @Override
  public ApcomplexNum atanh() {
    return valueOf(h().atanh(fApcomplex));
  }

  // public static Apcomplex fresnelC(Apcomplex z, FixedPrecisionApfloatHelper apfloat) {
  // // Complex m1 = HypergeometricJS.hypergeometric1F1(new Complex(0.5), new Complex(1.5),
  // // new Complex(0, Math.PI / 2).multiply(x.multiply(x)));
  // // Complex m2 = HypergeometricJS.hypergeometric1F1(new Complex(0.5), new Complex(1.5),
  // // new Complex(0, -Math.PI / 2).multiply(x.multiply(x)));
  // //
  // // return mul(0.5, x, m1.add(m2));
  // // z*z
  // Apcomplex sqr = apfloat.multiply(z, z);
  // // Math.PI / 2
  // Apfloat piHalf = apfloat.divide(apfloat.pi(), new Apint(2));
  // // 1/2
  // Aprational oneHalf = new Aprational(Apint.ONE, new Apint(2));
  // // 3/2
  // Aprational threeHalf = new Aprational(new Apint(3), new Apint(2));
  // Apcomplex m1 = apfloat.hypergeometric1F1(oneHalf, threeHalf,
  // new Apcomplex(Apfloat.ZERO, piHalf).multiply(sqr));
  // Apcomplex m2 = apfloat.hypergeometric1F1(oneHalf, threeHalf,
  // new Apcomplex(Apfloat.ZERO, piHalf.negate()).multiply(sqr));
  //
  // return apfloat.multiply(oneHalf, z).multiply(apfloat.add(m1, m2));
  // }

  @Override
  public IExpr besselI(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        if (!arg2.isZero()) {
          return ApfloatNum.guardedBesselFirstKind(apcomplexValue(),
              ((INumber) arg2).apcomplexValue(), h().precision(), true);
        }
        Apcomplex besselI =
            h().besselI(apcomplexValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(besselI);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselI, are);
      }
    }
    return IComplexNum.super.besselI(arg2);
  }

  @Override
  public IExpr besselJ(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        if (!arg2.isZero()) {
          return ApfloatNum.guardedBesselFirstKind(apcomplexValue(),
              ((INumber) arg2).apcomplexValue(), h().precision(), false);
        }
        Apcomplex besselJ =
            h().besselJ(apcomplexValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(besselJ);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselJ, are);
      }
    }
    return IComplexNum.super.besselJ(arg2);
  }

  @Override
  public IExpr besselK(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return ApfloatNum.guardedBessel(apcomplexValue(), ((INumber) arg2).apcomplexValue(),
            h().precision(), false);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselK, are);
      }
    }
    return IComplexNum.super.besselK(arg2);
  }

  @Override
  public IExpr besselY(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return ApfloatNum.guardedBessel(apcomplexValue(), ((INumber) arg2).apcomplexValue(),
            h().precision(), true);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.BesselY, are);
      }
    }
    return IComplexNum.super.besselY(arg2);
  }

  // public static Apcomplex fresnelS(Apcomplex z, FixedPrecisionApfloatHelper apfloat) {
  // // Complex m1 = HypergeometricJS.hypergeometric1F1(new Complex(0.5), new Complex(1.5),
  // // new Complex(0, Math.PI / 2).multiply(x.multiply(x)));
  // // Complex m2 = HypergeometricJS.hypergeometric1F1(new Complex(0.5), new Complex(1.5),
  // // new Complex(0, -Math.PI / 2).multiply(x.multiply(x)));
  // //
  // // return mul(new Complex(0, -0.5), x, sub(m1, m2));
  //
  // // z*z
  // Apcomplex sqr = apfloat.multiply(z, z);
  // // Math.PI / 2
  // Apfloat piHalf = apfloat.divide(apfloat.pi(), new Apint(2));
  // // 1/2
  // Aprational oneHalf = new Aprational(Apint.ONE, new Apint(2));
  // // -1/2
  // Aprational minusOneHalf = new Aprational(new Apint(-1), new Apint(2));
  // // 3/2
  // Aprational threeHalf = new Aprational(new Apint(3), new Apint(2));
  // Apcomplex m1 = apfloat.hypergeometric1F1(oneHalf, threeHalf,
  // new Apcomplex(Apfloat.ZERO, piHalf).multiply(sqr));
  // Apcomplex m2 = apfloat.hypergeometric1F1(oneHalf, threeHalf,
  // new Apcomplex(Apfloat.ZERO, piHalf.negate()).multiply(sqr));
  //
  // return apfloat.multiply(new Apcomplex(Apfloat.ZERO, minusOneHalf), z)
  // .multiply(apfloat.subtract(m1, m2));
  // }

  @Override
  public IExpr beta(IExpr b) {
    if (b instanceof INumber) {
      try {
        return valueOf(h().beta(fApcomplex, ((INumber) b).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // java.lang.ArithmeticException: Beta is infinite
      }
    }
    return IComplexNum.super.beta(b);
  }

  @Override
  public IExpr beta(IExpr a, IExpr b) {
    if (a instanceof INumber && b instanceof INumber) {
      try {
        return valueOf(h().beta(fApcomplex, ((INumber) a).apcomplexValue(),
            ((INumber) b).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException aex) {
        if (ApfloatExceptions.isDivisionByZero(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return IComplexNum.super.beta(a, b);
  }

  @Override
  public IExpr beta(IExpr x2, IExpr a, IExpr b) {
    if (x2 instanceof INumber && a instanceof INumber && b instanceof INumber) {
      try {
        return valueOf(h().beta(fApcomplex, ((INumber) x2).apcomplexValue(),
            ((INumber) a).apcomplexValue(), ((INumber) b).apcomplexValue()));
      } catch (NumericComputationException e) {
        //
      } catch (ArithmeticException aex) {
        if (ApfloatExceptions.isDivisionByZero(aex)) {
          return F.ComplexInfinity;
        }
      }
    }
    return IComplexNum.super.beta(x2, a, b);
  }

  @Override
  public ApcomplexNum cbrt() {
    return valueOf(h().cbrt(fApcomplex));
  }

  @Override
  public ApcomplexNum ceil() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.ceil(fApcomplex.real()), //
        h.ceil(fApcomplex.imag()));
  }

  @Override
  public INumber ceilFraction() throws ArithmeticException {
    return F.CC(F.ZZ(ApfloatMath.ceil(fApcomplex.real()).toBigInteger()),
        F.ZZ(ApfloatMath.ceil(fApcomplex.imag()).toBigInteger()));
  }

  @Override
  public IExpr chebyshevT(IExpr arg2) {
    if (arg2 instanceof INumber) {
      // if (arg2 instanceof IReal) {
      // try {
      // Apcomplex chebyshevT =
      // h().chebyshevT(apcomplexValue(), ((IReal) arg2).apfloatValue());
      // return F.complexNum(chebyshevT);
      // } catch (NumericComputationException are) {
      //
      // }
      // }
      try {
        Apcomplex chebyshevT =
            h().chebyshevT(apcomplexValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(chebyshevT);
      } catch (ArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevT, are);
      }
    }
    return IComplexNum.super.chebyshevT(arg2);
  }

  @Override
  public IExpr chebyshevU(IExpr arg2) {
    if (arg2 instanceof INumber) {
      // if (arg2 instanceof IReal) {
      // Apcomplex chebyshevU =
      // h().chebyshevU(apcomplexValue(), ((IReal) arg2).apfloatValue());
      // return F.complexNum(chebyshevU);
      // }
      try {
        Apcomplex chebyshevU =
            h().chebyshevU(apcomplexValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(chebyshevU);
      } catch (ApfloatArithmeticException | ApfloatRuntimeException are) {
        return Errors.printMessage(S.ChebyshevU, are);
      }
    }
    return IComplexNum.super.chebyshevU(arg2);
  }

  /** {@inheritDoc} */
  @Override
  public int compareAbsValueToOne() {
    double temp = dabs();
    return Double.compare(temp, 1.0);
  }

  public int compareTo(final Apcomplex that) {
    // https://github.com/mtommila/apfloat/issues/27
    int result = fApcomplex.real().compareTo(that.real());
    if (result == 0) {
      result = ApfloatMath.abs(fApcomplex.imag()).compareTo(ApfloatMath.abs(that.imag()));
    }
    if (result == 0) {
      result = Integer.compare(fApcomplex.imag().signum(), that.imag().signum());
    }
    return result;
  }

  /**
   * Compares this expression with the specified expression for order. Returns a negative integer,
   * zero, or a positive integer as this expression is canonical less than, equal to, or greater
   * than the specified expression.
   */
  @Override
  public int compareTo(final IExpr expr) {
    if (expr.isNumber()) {
      if (expr instanceof ApcomplexNum) {
        return compareTo(((ApcomplexNum) expr).fApcomplex);
      }
      try {
        return compareTo(((INumber) expr).apcomplexValue());
      } catch (NumberFormatException | SymjaMathException ex) {
        // see ApfloatNum#compareTo(IExpr): a non-finite value cannot be converted, and a throw
        // during Orderless sorting escapes the evaluation instead of the built-in. The real part
        // decides, then the sign of this imaginary part, which mirrors what Num#compareTo answers
        // for the same pair in the other direction.
        int c = Double.compare(reDoubleValue(), ((INumber) expr).reDoubleValue());
        if (c != 0) {
          return c;
        }
        double imaginary = imDoubleValue();
        return imaginary > 0.0 ? 1 : imaginary < 0.0 ? -1 : 0;
      }
    }
    return IExpr.compareHierarchy(this, expr);
  }

  @Override
  public IExpr complexArg() {
    try {
      if (carriesErrors(null)) {
        final double accuracy =
            ApcomplexSignificance.argAccuracy(fApcomplex, accuracy(this));
        if (accuracy <= 0.0) {
          // the number can have every direction
          throw new ArithmeticException("Arg");
        }
        if (Double.isFinite(accuracy)) {
          return argWithAccuracy(accuracy);
        }
      }
      return F.num(h().arg(fApcomplex));
    } catch (ArithmeticException | NumericComputationException ex) {
      // Indeterminate expression `1` encountered.
      Errors.printMessage(S.Arg, "indet", F.list(F.Arg(this)), EvalEngine.get());
      return S.Indeterminate;
    }
  }

  private ApfloatNum argWithAccuracy(final double accuracy) {
    final double estimated = accuracy + ApcomplexSignificance.log10Arg(fApcomplex);
    if (estimated <= -1.0) {
      return ApfloatNum.zero(accuracy);
    }
    // next to an axis the argument has more digits than the number
    final long digits = (long) Math.min(Math.ceil(estimated) + 5.0,
        (double) h().precision() + Config.MAX_PRECISION_APFLOAT);
    final Apfloat arg = ApcomplexSignificance.arg(fApcomplex, digits);
    final double precision = accuracy + ApfloatSignificance.log10Abs(arg);
    return precision <= 0.0 ? ApfloatNum.zero(accuracy)
        : ApfloatNum.valueOf(arg, Math.min(precision, digits));
  }

  @Override
  public ComplexNum complexNumValue() {
    return ComplexNum.valueOf(fApcomplex.real().doubleValue(), fApcomplex.imag().doubleValue());
  }

  @Override
  public int complexSign() {
    final int signum = fApcomplex.real().signum();
    return (signum == 0) ? fApcomplex.imag().signum() : signum;
  }

  /** @return */
  @Override
  public IComplexNum conjugate() {
    return sameSignificance(Apcomplex::conj);
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public IExpr copySign(double d) {
    FixedPrecisionApfloatHelper h = h();
    Apfloat sign = apfloatOf(d);
    return valueOf(h.copySign(fApcomplex.real(), sign), //
        h.copySign(fApcomplex.imag(), sign));
  }

  @Override
  public ApcomplexNum cos() {
    PrecisionLoss.periodic(fApcomplex.real());
    return overflowing(() -> h().cos(fApcomplex), fApcomplex.imag());
  }

  @Override
  public ApcomplexNum cosh() {
    PrecisionLoss.periodic(fApcomplex.imag());
    return overflowing(() -> h().cosh(fApcomplex), fApcomplex.real());
  }

  // private static Apcomplex erf(Apcomplex x, FixedPrecisionApfloatHelper h) {
  // Apint two = new Apint(2);
  // Aprational oneHalf = new Aprational(Apint.ONE, new Apint(2));
  // // 3/2
  // Aprational threeHalf = new Aprational(new Apint(3), new Apint(2));
  // Apcomplex erf = h.hypergeometric1F1(oneHalf, threeHalf, h.multiply(x,
  // x).negate()).multiply(two)
  // .multiply(x).divide(h.sqrt(h.pi()));
  // return erf;
  // }

  @Override
  public IExpr coshIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApcomplex)) {
      return valueOf(ApcomplexExpIntegralMath.coshIntegralSeries(fApcomplex, h().precision()));
    }
    return valueOf(h().coshIntegral(fApcomplex));
  }

  @Override
  public IExpr cosIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApcomplex)) {
      return valueOf(ApcomplexExpIntegralMath.cosIntegralSeries(fApcomplex, h().precision()));
    }
    return valueOf(h().cosIntegral(fApcomplex));
  }

  /** {@inheritDoc} */
  @Override
  public double dabs() {
    // if (isNaN()) {
    // return Double.NaN;
    // }
    //
    // if (isInfinite()) {
    // return Double.POSITIVE_INFINITY;
    // }

    if (Math.abs(reDoubleValue()) < Math.abs(imDoubleValue())) {
      if (fApcomplex.imag().signum() == 0) {
        // if (imDoubleValue() == 0.0) {
        return Math.abs(reDoubleValue());
      }
      Apfloat d = h().divide(fApcomplex.real(), fApcomplex.imag());
      final double q = d.doubleValue();
      return (Math.abs(imDoubleValue()) * Math.sqrt(1 + q * q));
    } else {
      if (fApcomplex.real().signum() == 0) {
        // if (reDoubleValue() == 0.0) {
        return Math.abs(imDoubleValue());
      }
      Apfloat d = h().divide(fApcomplex.imag(), fApcomplex.real());
      final double q = d.doubleValue();
      return (Math.abs(reDoubleValue()) * Math.sqrt(1 + q * q));
    }

  }

  @Override
  public ApcomplexNum dawsonF() {
    return valueOf(h().dawsonF(fApcomplex));
  }

  /** {@inheritDoc} */
  @Override
  public IExpr dec() {
    return add(MINUS_ONE);
  }

  /** {@inheritDoc} */
  @Override
  public long determinePrecision(boolean postParserProcessing) {
    return precision();
  }

  @Override
  public IExpr digamma() {
    try {
      return valueOf(h().digamma(fApcomplex));
    } catch (ArithmeticException | NumericComputationException aex) {
    }
    return IComplexNum.super.digamma();
  }

  public ApcomplexNum divide(final ApcomplexNum that) throws ArithmeticException {
    return quotientResult(quotient(that), that);
  }

  @Override
  public ApcomplexNum divide(double value) {
    return quotientResult(quotient(apfloatOf(value)), Double.valueOf(value));
  }

  @Override
  public IComplexNum divide(final IComplexNum val) {
    return quotientResult(quotient(val), val);
  }

  @Override
  public IExpr divide(final IExpr that) {
    if (that.isZero()) {
      // Infinite expression `1` encountered.
      Errors.printMessage(S.Power, "infy", F.list(F.Divide(this, that)), EvalEngine.get());
      return F.CComplexInfinity;
    }
    if (that instanceof IComplexNum || that instanceof INum) {
      return quotientResult(quotient(that), that);
    }
    return IComplexNum.super.divide(that);
  }

  @Override
  public IExpr ellipticE() {
    return valueOf(h().ellipticE(fApcomplex));
  }

  @Override
  public IExpr ellipticK() {
    return valueOf(ApcomplexEllipticMath.ellipticK(fApcomplex));
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof ApcomplexNum) {
      return fApcomplex.equals(((ApcomplexNum) obj).fApcomplex);
    }
    return false;
  }

  @Override
  public boolean equalsInt(int i) {
    return false;
  }

  @Override
  public IExpr erf() {
    return valueOf(h().erf(fApcomplex));
    // FixedPrecisionApfloatHelper h = h();
    // try {
    // Apcomplex erf = erf(fApcomplex, h);
    // return F.complexNum(erf);
    // } catch (Exception ce) {
    // //
    // }
    // return F.NIL;
  }

  @Override
  public IExpr erfc() {
    try {
      return valueOf(h().erfc(fApcomplex));
    } catch (OverflowException of) {
      // return Underflow? https://github.com/mtommila/apfloat/issues/38
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException e) {
      if (Config.SHOW_STACKTRACE) {
        e.printStackTrace();
      }
    }
    return IComplexNum.super.erfc();
  }

  @Override
  public IExpr erfi() {
    return valueOf(h().erfi(fApcomplex));
  }

  @Override
  public INumber evalNumber() {
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(EvalEngine engine) {
    if (fSignificance == TRACKED) {
      // lowered to the precision N(expr, p) asked for only, see ApfloatNum#evaluate(EvalEngine)
      final long requested = engine.getRequestedPrecision();
      if (requested > 0 && engine.isNumericMode() && !ApfloatNumbers.isZeroValue(fApcomplex)
          && precision10() > requested) {
        ApcomplexNum lowered = withMaximumPrecision(requested);
        // The parts are rounded to their known digits, and Log10(Abs(z)) of the rounded value can
        // differ from the old one in the last bits, so the lowered number may again measure a
        // little more than the request. Returning it would be a change on every pass of
        // evalLoop(), an endless loop: only a number which really got less precise is new.
        if (lowered.precision10() < precision10()) {
          return lowered;
        }
      }
      if (fApcomplex.imag().signum() == 0) {
        // the real number has the error of the imaginary part too, which gets lost
        return knownRealPart(fApcomplex.real(), Math.min(fReAccuracy, fImAccuracy));
      }
      return F.NIL;
    }
    if (fSignificance == MACHINE) {
      return fApcomplex.imag().signum() == 0 ? re() : F.NIL;
    }
    if (fSignificance == EXACT && fApcomplex.imag().signum() == 0) {
      return ApfloatNum.exact(fApcomplex.real());
    }
    final long precision = fApcomplex.precision();
    if (precision != Apcomplex.INFINITE && engine.getNumericPrecision() < precision
        && engine.isNumericMode()) {
      // Only when the conversion actually lowers the precision. It does not always reach the
      // engine's: converting a 30 digit value here answers one of 255 digits, so the test above
      // stays true for ever and evalLoop() is told the expression changed on every pass. That is
      // an endless loop rather than a wrong answer - UnitStep(-0.8`30 + 1.2`30*I) never returned.
      ApcomplexNum reduced = valueOf(h().valueOf(fApcomplex));
      if (reduced.fApcomplex.precision() < precision) {
        reduced.fSignificance = fSignificance;
        return reduced;
      }
    }
    if (fApcomplex.imag().signum() == 0) {
      return ApfloatNum.valueOf(fApcomplex.real());
    }
    return F.NIL;
  }

  @Override
  public ApcomplexNum exp() {
    final IExpr unknownPhase = unknownPhaseResult(ApfloatSignificance.Function.EXP);
    if (unknownPhase instanceof ApcomplexNum) {
      return (ApcomplexNum) unknownPhase;
    }
    if (unknownPhase.isPresent()) {
      throw new OverflowException("Overflow");
    }
    PrecisionLoss.periodic(fApcomplex.imag());
    final org.apfloat.FixedPrecisionApcomplexHelper h = h();
    final Apfloat im = fApcomplex.imag();
    if (im.scale() > 1) {
      // E^re*(Cos(im)+I*Sin(im)): the digits of a large imaginary part in front of the decimal
      // point are no digits of the phase, so the reduction gets as many more
      final long precision = h.precision();
      final Apfloat phase = im.precision(precision + im.scale() + 5);
      final Apfloat magnitude =
          ApfloatMath.exp(fApcomplex.real().precision(precision + 5));
      return functionResult(ApfloatSignificance.Function.EXP, new Apcomplex(
          magnitude.multiply(ApfloatMath.cos(phase)).precision(precision),
          magnitude.multiply(ApfloatMath.sin(phase)).precision(precision)));
    }
    return functionResult(ApfloatSignificance.Function.EXP, h.exp(fApcomplex));
  }

  @Override
  public IExpr expIntegralE(IExpr z) {
    if (z instanceof INumber) {
      try {
        return valueOf(ApcomplexExpIntegralMath.expIntegralE(h(), fApcomplex,
            ((INumber) z).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        return Errors.printMessage(S.ExpIntegralE, e);
      }
    }
    return IComplexNum.super.expIntegralE(z);
  }

  @Override
  public IExpr expIntegralEi() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApcomplex)) {
      return valueOf(ApcomplexExpIntegralMath.expIntegralEiSeries(fApcomplex, h().precision()));
    }
    try {
      return valueOf(h().expIntegralEi(fApcomplex));
    } catch (ArithmeticException | NumericComputationException e) {
      return Errors.printMessage(S.ExpIntegralEi, e);
    }
  }

  /** {@inheritDoc} */
  @Override
  public ApcomplexNum expm1() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.subtract(h.exp(fApcomplex), Apfloat.ONE));
  }

  @Override
  public IExpr factorial() {
    try {
      FixedPrecisionApfloatHelper h = h();
      return valueOf(h.gamma(h.add(fApcomplex, Apfloat.ONE)));
    } catch (ApfloatArithmeticException aaex) {
      if ("gamma.ofZero".equals(aaex.getLocalizationKey())) {
        return F.ComplexInfinity;
      }
      if ("gamma.ofNegativeInteger".equals(aaex.getLocalizationKey())) {
        return F.ComplexInfinity;
      }
    } catch (ArithmeticException | NumericComputationException e) {
      // try as computation with complex numbers
    }
    return IComplexNum.super.factorial();
  }

  @Override
  public IExpr fibonacci(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().fibonacci(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.fibonacci(arg2);
  }

  @Override
  public IExpr floor() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.floor(fApcomplex.real()), //
        h.floor(fApcomplex.imag()));
  }

  @Override
  public INumber floorFraction() throws ArithmeticException {
    return F.CC(F.ZZ(ApfloatMath.floor(fApcomplex.real()).toBigInteger()),
        F.ZZ(ApfloatMath.floor(fApcomplex.imag()).toBigInteger()));
  }

  /** {@inheritDoc} */
  @Override
  public INumber fractionalPart() {
    if (fSignificance == TRACKED) {
      // the integer parts are exact: each fraction has the accuracy of its part
      final IReal re = re().fractionalPart();
      final IReal im = im().fractionalPart();
      if (im.isZero() && !(im instanceof ApfloatNum)) {
        return re;
      }
      return valueOf(re, im);
    }
    return F.complexNum(fApcomplex.real().frac(), fApcomplex.imag().frac());
  }

  @Override
  public IExpr fresnelC() {
    return valueOf(h().fresnelC(fApcomplex));
    // return valueOf(fresnelC(fApcomplex, h()));
  }

  @Override
  public IExpr fresnelS() {
    return valueOf(h().fresnelS(fApcomplex));
    // return valueOf(fresnelS(fApcomplex, h()));
  }

  /** {@inheritDoc} */
  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder("Complex");
    buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
    final long precision = fApcomplex.precision();
    final IReal re = fSignificance == TRACKED ? re() : null;
    final IReal im = fSignificance == TRACKED ? im() : null;
    // the last digits rounded with the digits stored beyond the precision, not cut off
    Apcomplex rounded = ApfloatRounding.roundToPrecision(fApcomplex);
    buf.append(re instanceof IInteger ? re.toString() : fullFormPart(rounded.real(), precision));
    buf.append(',');
    buf.append(im instanceof IInteger ? im.toString() : fullFormPart(rounded.imag(), precision));
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      buf.append(')');
    } else {
      buf.append(']');
    }
    return buf.toString();
  }

  /** A part of {@link #fullFormString()}: the digits with the precision mark <code>`precision</code>. */
  private static String fullFormPart(Apfloat part, long precision) {
    String str = part.toString();
    if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      int indx = str.indexOf("e");
      if (indx > 0) {
        return str.substring(0, indx) + "`" + precision + "*^" + str.substring(indx + 1);
      }
      return str + "`" + precision;
    }
    return str;
  }

  @Override
  public IExpr gamma() {
    if (fApcomplex.isZero() || isMathematicalIntegerNegative()) {
      return F.CComplexInfinity;
    }
    try {
      // CPD-OFF numeric special-function dispatch per number type
      return valueOf(h().gamma(fApcomplex));
    } catch (OverflowException of) {
      return F.Overflow();
    } catch (ArithmeticException | NumericComputationException are) {
      return Errors.printMessage(S.Gamma, are, EvalEngine.get());
    }
    // return IComplexNum.super.gamma();
  }

  @Override
  public IExpr gamma(IExpr x) {
    if (isZero() && x.isZero()) {
      return F.CInfinity;
    }
    // if (x instanceof IReal) {
    // try {
    // return valueOf(h().gamma(fApcomplex, ((IReal) x).apfloatValue()));
    // } catch (ArithmeticException | NumericComputationException e) {
    // // try as computation with complex numbers
    // }
    // }
    if (x instanceof INumber) {
      try {
      // CPD-ON
        return F
            // CPD-OFF numeric special-function dispatch per number type
            .complexNum(ApfloatFunctions.incompleteGamma(fApcomplex, ((INumber) x).apcomplexValue(), h()));
      } catch (ArithmeticException | NumericComputationException are) {
        // Upper gamma with first argument real part non-positive and second argment zero
        return Errors.printMessage(S.Gamma, are, EvalEngine.get());
      }
    }
    return IComplexNum.super.gamma(x);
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
    // if (x0 instanceof IReal && x1 instanceof IReal) {
    // try {
    // return valueOf(h().gamma(fApcomplex, ((IReal) x0).apfloatValue(),
    // ((IReal) x1).apfloatValue()));
    // } catch (ArithmeticException | NumericComputationException e) {
    // // try as computation with complex numbers
    // }
    // }
    if (x0 instanceof INumber && x1 instanceof INumber) {
      try {
      // CPD-ON
        return F.complexNum(h().gamma(fApcomplex,
            ((INumber) x0).apcomplexValue(), ((INumber) x1).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException are) {
        return Errors.printMessage(S.Gamma, are, EvalEngine.get());
      }

    }
    return IComplexNum.super.gamma(x0, x1);
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().gegenbauerC(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.gegenbauerC(arg2);
  }

  @Override
  public IExpr gegenbauerC(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().gegenbauerC(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.gegenbauerC(arg2, arg3);
  }

  @Override
  public IExpr getAddendum() {
    return valueOf(Apfloat.ZERO, fApcomplex.imag());
  }

  public Complex getCMComplex() {
    return new Complex(fApcomplex.real().doubleValue(), fApcomplex.imag().doubleValue());
  }

  public Apcomplex getComplex() {
    return fApcomplex;
  }

  /** @return */
  @Override
  public double getImaginaryPart() {
    double temp = fApcomplex.imag().doubleValue();
    if (temp == (-0.0)) {
      temp = 0.0;
    }
    return temp;
  }

  @Override
  public IExpr getPi() {
    return valueOf(h().pi());
  }

  @Deprecated
  @Override
  public double getReal() {
    return fApcomplex.real().doubleValue();
  }

  /** @return */
  @Override
  public double getRealPart() {
    double temp = fApcomplex.real().doubleValue();
    if (temp == (-0.0)) {
      temp = 0.0;
    }
    return temp;
  }

  @Override
  public IExpr harmonicNumber() {
    Apcomplex harmonicNumber = h().harmonicNumber(fApcomplex);
    return valueOf(harmonicNumber);
  }

  @Override
  public IExpr harmonicNumber(IExpr r) {
    if (r instanceof INumber) {
      try {
        FixedPrecisionApfloatHelper h = h();
        Apcomplex harmonicNumber = h.harmonicNumber(fApcomplex, ((INumber) r).apcomplexValue());
        return valueOf(harmonicNumber);
      } catch (ArithmeticException | NumericComputationException aex) {

      }
    }
    return IComplexNum.super.harmonicNumber(r);
  }

  @Override
  public final int hashCode() {
    return fApcomplex.hashCode();
  }

  @Override
  public ISymbol head() {
    return S.Complex;
  }

  @Override
  public IExpr hermiteH(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        Apcomplex hermiteH =
            h().hermiteH(apcomplexValue(), ((INumber) arg2).apcomplexValue());
        return F.complexNum(hermiteH);
      } catch (ArithmeticException | NumericComputationException are) {

      }
    }
    return IComplexNum.super.hermiteH(arg2);
  }

  @Override
  public boolean isArbitraryPrecisionNumber() {
    return true;
  }

  @Override
  public int hierarchy() {
    return DOUBLECOMPLEXID;
  }

  @Override
  public IExpr hypergeometric0F1(IExpr arg2) {
    if (arg2 instanceof INumber) {
      return valueOf(
          h().hypergeometric0F1(fApcomplex, ((INumber) arg2).apcomplexValue()));
    }
    return IComplexNum.super.hypergeometric0F1(arg2);
  }

  @Override
  public IExpr hypergeometric0F1Regularized(IExpr arg2) {
    if (arg2 instanceof INumber) {
      return valueOf(h().hypergeometric0F1Regularized(fApcomplex,
          ((INumber) arg2).apcomplexValue()));
    }
    return IComplexNum.super.hypergeometric0F1Regularized(arg2);
  }

  @Override
  public IExpr hypergeometric1F1(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return valueOf(h().hypergeometric1F1(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | ApfloatRuntimeException e) {
        return Errors.printMessage(S.Hypergeometric1F1, e);
      }

    }
    return IComplexNum.super.hypergeometric1F1(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric1F1Regularized(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      return valueOf(h().hypergeometric1F1Regularized(fApcomplex,
          ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
    }
    return IComplexNum.super.hypergeometric1F1Regularized(arg2, arg3);
  }

  @Override
  public IExpr hypergeometric2F1(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return valueOf(
            h().hypergeometric2F1(fApcomplex, ((INumber) arg2).apcomplexValue(),
                ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.hypergeometric2F1(arg2, arg3, arg4);
  }

  @Override
  public IExpr hypergeometric2F1Regularized(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return valueOf(h().hypergeometric2F1Regularized(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue(),
            ((INumber) arg4).apcomplexValue()));
      } catch (NumericComputationException ex) {
        // org.apfloat.OverflowException: Apfloat disk file storage is disabled
      }
    }
    return IComplexNum.super.hypergeometric2F1Regularized(arg2, arg3, arg4);
  }

  @Override
  public IExpr hypergeometricU(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      return valueOf(HypergeometricUWorkaround.hypergeometricU(h(), fApcomplex,
          ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
    }
    return IComplexNum.super.hypergeometricU(arg2, arg3);
  }

  /** {@inheritDoc} */
  @Override
  public IReal im() {
    return knownRealPart(fApcomplex.imag(), fImAccuracy);
  }

  @Override
  public double imDoubleValue() {
    return fApcomplex.imag().doubleValue();
  }

  /** {@inheritDoc} */
  @Override
  public IExpr inc() {
    return add(ONE);
  }

  /** {@inheritDoc} */
  @Override
  public IComplex integerPart() {
    // isNegative() ? ceilFraction() : floorFraction();
    Apfloat re = fApcomplex.real();
    Apfloat im = fApcomplex.imag();
    IInteger reInt;
    IInteger imInt;
    if (re.signum() == -1) {
      // ceilFraction
      reInt = F.ZZ(ApfloatMath.ceil(re).toBigInteger());
    } else {
      // floorFraction
      reInt = F.ZZ(ApfloatMath.floor(re).toBigInteger());
    }
    if (im.signum() == -1) {
      // ceilFraction
      imInt = F.ZZ(ApfloatMath.ceil(im).toBigInteger());
    } else {
      // floorFraction
      imInt = F.ZZ(ApfloatMath.floor(im).toBigInteger());
    }
    return F.CC(reInt, imInt);
  }

  @Override
  public INumber inverse() {
    if (isOne()) {
      return this;
    }
    return integerPowerResult(calculationHelper(null).inverseRoot(calculationValue(), 1), -1L);
  }

  @Override
  public boolean isMathematicalIntegerNegative() {
    return fApcomplex.real().isInteger() && fApcomplex.real().compareTo(Apfloat.ZERO) < 0
        && fApcomplex.imag().isZero();
  }

  @Override
  public boolean isMathematicalIntegerNonNegative() {
    return fApcomplex.real().isInteger() && fApcomplex.real().compareTo(Apfloat.ZERO) >= 0
        && fApcomplex.imag().isZero();
  }

  @Override
  public boolean isMinusOne() {
    return fApcomplex.imag().isZero() && fApcomplex.real().compareTo(ApfloatNum.MINUS_ONE) == 0;
  }

  @Override
  public boolean isOne() {
    return fApcomplex.imag().isZero() && fApcomplex.real().compareTo(Apfloat.ONE) == 0;
  }

  @Override
  public boolean isSame(IExpr expression, double epsilon) {
    if (expression instanceof ApcomplexNum) {
      return fApcomplex.equals(((ApcomplexNum) expression).fApcomplex);
    }
    return false;
  }

  @Override
  public boolean isZero() {
    return fApcomplex.isZero();
  }

  @Override
  public boolean isFuzzyZero() {
    return ApfloatTolerance.isZero(fApcomplex);
  }

  @Override
  public boolean isZero(double tolerance) {
    return ApfloatTolerance.isZero(fApcomplex, tolerance);
  }

  @Override
  public IExpr jacobiP(IExpr arg2, IExpr arg3, IExpr arg4) {
    if (arg2 instanceof INumber && arg3 instanceof INumber && arg4 instanceof INumber) {
      try {
        return valueOf(
            h().jacobiP(fApcomplex, ((INumber) arg2).apcomplexValue(),
                ((INumber) arg3).apcomplexValue(), ((INumber) arg4).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.jacobiP(arg2, arg3, arg4);
  }

  @Override
  public IExpr laguerreL(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().laguerreL(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.laguerreL(arg2);
  }

  @Override
  public IExpr laguerreL(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().laguerreL(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.laguerreL(arg2, arg3);
  }

  @Override
  public long leafCountSimplify() {
    return 5;
  }

  @Override
  public IExpr legendreP(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().legendreP(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.legendreP(arg2);
  }

  @Override
  public IExpr legendreP(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().legendreP(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.legendreP(arg2, arg3);
  }

  @Override
  public IExpr legendreQ(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().legendreQ(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.legendreQ(arg2);
  }

  @Override
  public IExpr legendreQ(IExpr arg2, IExpr arg3) {
    if (arg2 instanceof INumber && arg3 instanceof INumber) {
      try {
        return F.complexNum(h().legendreQ(fApcomplex,
            ((INumber) arg2).apcomplexValue(), ((INumber) arg3).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.legendreQ(arg2, arg3);
  }

  @Override
  public ApcomplexNum log() {
    return functionResult(ApfloatSignificance.Function.LOG,
        PrecisionLoss.logarithm(h().log(fApcomplex)));
  }

  @Override
  public ApcomplexNum barnesG() {
    return valueOf(h().barnesG(fApcomplex));
  }

  @Override
  public ApcomplexNum logBarnesG() {
    return valueOf(h().logBarnesG(fApcomplex));
  }

  @Override
  public IExpr log(final IExpr base) {
    if (base instanceof INumber) {
      if (base.isZero()) {
        return S.Indeterminate;
      }
      try {
        return valueOf(h().log(fApcomplex, ((INumber) base).apcomplexValue()));
      } catch (ApfloatArithmeticException aex) {
        if (aex.getLocalizationKey().equals("divide.byZero")) {
          // log(x,0) is undefined
          return F.CComplexInfinity;
        }
      }
      // return ApcomplexNum.valueOf(
      // h().log(apcomplexValue(), ((INumber) base).apcomplexValue()));
    }
    return IComplexNum.super.log(base);
  }

  @Override
  public ApcomplexNum log10() {
    return valueOf(h().log(fApcomplex, new Apfloat(10)));
  }

  @Override
  public ApcomplexNum log1p() {
    return valueOf(h().log(fApcomplex.add(Apfloat.ONE)));
  }

  @Override
  public IExpr logGamma() {
    try {
      Apcomplex logGamma = h().logGamma(fApcomplex);
      return F.complexNum(logGamma);
    } catch (ApfloatArithmeticException aaex) {
      IExpr pole = NumberUtil.logGammaAtPole(aaex);
      if (pole.isPresent()) {
        return pole;
      }
    }
    return IComplexNum.super.logGamma();
  }

  @Override
  public IExpr logIntegral() {
    return valueOf(h().logIntegral(fApcomplex));
  }

  @Override
  public IExpr logisticSigmoid() {
    return valueOf(h().logisticSigmoid(fApcomplex));
  }

  /**
   * @param that
   * @return
   */
  public ApcomplexNum multiply(final ApcomplexNum that) {
    return productResult(product(that), that);
  }

  @Override
  public ApcomplexNum multiply(double value) {
    return productResult(product(apfloatOf(value)), Double.valueOf(value));
  }

  @Override
  public IComplexNum multiply(final IComplexNum val) {
    return productResult(product(val), val);
  }

  @Override
  public IExpr multiply(final IExpr that) {
    if (that instanceof IComplexNum || that instanceof INum) {
      return productResult(product(that), that);
    }
    return IComplexNum.super.multiply(that);
  }

  @Override
  public ApcomplexNum multiply(int value) {
    return productResult(product(apfloatOf(value)), F.ZZ(value));
  }

  /** @return */
  @Override
  public ApcomplexNum negate() {
    return sameSignificance(Apcomplex::negate);
  }

  @Override
  public ApcomplexNum newInstance(double d) {
    return valueOf(d);
  }

  @Override
  public IComplexNum one() {
    return ONE;
  }

  /** @return */
  @Override
  public INumber opposite() {
    return sameSignificance(Apcomplex::negate);
  }

  /**
   * @param that
   * @return
   */
  @Override
  public IExpr plus(final IExpr that) {
    if (that instanceof INumber) {
      return plus((INumber) that);
    }
    return IComplexNum.super.plus(that);
  }

  @Override
  public IInexactNumber plus(final IInexactNumber that) {
    return isMachine(that) ? machineResult(sumResult(sumWith(that), that))
        : sumResult(sumWith(that), that);
  }

  @Override
  public INumber plus(final INumber that) {
    return isMachine(that) ? machineResult(sumResult(sumWith(that), that))
        : sumResult(sumWith(that), that);
  }

  /**
   * <code>PolyLog(nu, z)</code> for a complex order with an integer real part, or {@link F#NIL}.
   *
   * @param precision the precision of the arguments, which are padded to it
   */
  static IExpr polyLogImaginaryOrder(Apcomplex nu, Apcomplex z, long precision) {
    if (!nu.real().isInteger() || nu.imag().signum() == 0) {
      return F.NIL;
    }
    try {
      Apcomplex polylog = ApcomplexZetaMath.polylog(
          new Apcomplex(nu.real().truncate(), nu.imag().precision(precision)),
          ApfloatNumbers.precisionOfParts(z, precision));
      return F.complexNum(polylog);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      return F.NIL;
    }
  }

  @Override
  public IExpr pochhammer(IExpr arg2) {
    if (arg2 instanceof INumber) {
      Apcomplex n = ((INumber) arg2).apcomplexValue();
      if (ApfloatFunctions.isPochhammerPole(apcomplexValue(), n)) {
        return F.CComplexInfinity;
      }
      Apcomplex pochhammer = ApfloatFunctions.pochhammer(apcomplexValue(), n, h().precision());
      return F.complexNum(pochhammer);
    }
    return IComplexNum.super.pochhammer(arg2);
  }

  @Override
  public IExpr polyGamma(long n) {
    try {
      Apcomplex polygamma = h().polygamma(n, fApcomplex);
      return F.complexNum(polygamma);
    } catch (ArithmeticException | NumericComputationException aex) {
      if (ApfloatExceptions.hasKey(aex, "polygamma.ofNonpositiveInteger")) {
        return F.ComplexInfinity;
      }
    }
    return IComplexNum.super.polyGamma(n);
  }

  @Override
  public IExpr polyLog(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return valueOf(
            h().polylog(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (LossOfPrecisionException lope) {
        // Complete loss of precision
      } catch (InfiniteExpansionException iee) {
        // a complex order with an integer real part
        IExpr polylog =
            polyLogImaginaryOrder(fApcomplex, ((INumber) arg2).apcomplexValue(), h().precision());
        if (polylog.isPresent()) {
          return polylog;
        }
      } catch (ArithmeticException | NumericComputationException ex) {
      }
    }
    return IComplexNum.super.polyLog(arg2);
  }

  @Override
  public IExpr pow(double value) {
    return valueOf(h().pow(fApcomplex, apfloatOf(value)));
  }

  /**
   * A power with a complex exponent is <code>Exp(exponent*Log(base))</code>, and periodic in the
   * imaginary part of that product: its size is reported to {@link PrecisionLoss} as the size of
   * the exponent, <code>E^(I*10^30)</code>.
   */
  static void periodicPower(Apcomplex base, Apcomplex exponent) {
    if (exponent.imag().signum() != 0 || base.imag().signum() != 0
        || base.real().signum() < 0) {
      PrecisionLoss.periodic(exponent.imag().signum() != 0 ? exponent.imag() : exponent.real());
    }
  }

  /**
   * <code>fApcomplex^exponent</code>. An exponent with an integer value is applied by repeated
   * multiplication: <code>Exp(exponent*Log(base))</code> leaves an imaginary part of rounding noise
   * above the accuracy of the result, <code>(0+u*I)^2</code> is not real then.
   *
   * @param periodic report the size of the exponent to {@link PrecisionLoss}, see
   *        {@link #periodicPower(Apcomplex, Apcomplex)}
   */
  private Apcomplex powValue(final Apcomplex exponent, boolean periodic) {
    if (exponent.imag().signum() == 0 && exponent.real().isInteger()
        && exponent.real().scale() <= 18) {
      return calculationHelper(null).pow(calculationValue(), exponent.real().longValue());
    }
    if (periodic) {
      periodicPower(fApcomplex, exponent);
    }
    return calculationHelper(null).pow(calculationValue(), exponent);
  }

  @Override
  public IComplexNum pow(final IComplexNum val) {
    final Apcomplex value = powValue(val.apcomplexValue(), true);
    return powerResult(value, val);
  }

  @Override
  public IExpr pow(int n) {
    if (n == (-1)) {
      return inverse();
    }
    return integerPowerResult(calculationHelper(null).pow(calculationValue(), n), n);
  }

  @Override
  public IExpr power(final IExpr that) {
    if (that instanceof IComplexNum) {
      return powerResult(powValue(((IComplexNum) that).apcomplexValue(), true), that);
    }
    if (that instanceof INum) {
      return powerResult(powValue(((INum) that).apcomplexValue(), false), that);
    }
    return IComplexNum.super.power(that);
  }

  /** The power <code>value</code> of this number to <code>exponent</code>, with its errors. */
  public ApcomplexNum powerResult(final Apcomplex value, final IExpr exponent) {
    final Apcomplex e = ((INumber) exponent).apcomplexValue();
    if (!carriesErrors(exponent) || ApfloatNumbers.isZeroValue(e)
        || ApfloatNumbers.isZeroValue(fApcomplex) || ApfloatNumbers.isZeroValue(value)) {
      return valueOf(operandDigits(value, this, exponent));
    }
    final Accuracy accuracy =
        ApcomplexSignificance.power(calculationValue(), accuracy(this), e, accuracy(exponent),
            value);
    return e.isInteger() ? valueOf(value, accuracy)
        : valueWithDigits(value, accuracy,
            digits -> ApcomplexMath.pow(
                ApcomplexSignificance.extended(calculationValue(), digits),
                ApcomplexSignificance.extended(e, digits)));
  }

  @Override
  public long precision() throws NumericComputationException {
    return fApcomplex.precision();
  }

  /** {@inheritDoc} */
  @Override
  public IReal re() {
    return knownRealPart(fApcomplex.real(), fReAccuracy);
  }

  @Override
  public ApcomplexNum reciprocal() {
    return integerPowerResult(calculationHelper(null).inverseRoot(calculationValue(), 1), -1L);
  }

  @Override
  public double reDoubleValue() {
    return fApcomplex.real().doubleValue();
  }

  @Override
  public IExpr remainder(double value) {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.mod(fApcomplex.real(), apfloatOf(value)), //
        h.mod(fApcomplex.imag(), apfloatOf(value)));
  }

  @Override
  public IExpr rint() {
    return valueOf( //
        ApfloatNum.apfloatRint(fApcomplex.real()), //
        ApfloatNum.apfloatRint(fApcomplex.imag()));
  }

  @Override
  public IExpr rootN(int n) {
    return valueOf(h().root(fApcomplex, n));
  }

  /** {@inheritDoc} */
  @Override
  public INumber roundExpr() {
    return F.CC(F.ZZ(ApfloatNumbers.roundToBigInteger(fApcomplex.real(), Config.ROUNDING_MODE)),
        F.ZZ(ApfloatNumbers.roundToBigInteger(fApcomplex.imag(), Config.ROUNDING_MODE)));
  }

  @Override
  public IExpr scalb(int n) {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.multiply(fApcomplex, h.pow(new Apfloat(2), n)));
  }

  @Override
  public IExpr sign() {
    if (isNaN() || isZero()) {
      return this;
    }
    if (carriesErrors(null)) {
      final IReal re = re();
      if (re instanceof IInteger && re.isZero()) {
        // an imaginary number of an exact zero real part: exactly I or -I, as 1 for a real one
        return fApcomplex.imag().signum() < 0 ? F.CNI : F.CI;
      }
      final INumber abs = abs();
      return abs.isZero() ? valueOf(Apcomplex.ZERO, new Accuracy(0.0, 0.0)) : divide(abs);
    }
    FixedPrecisionApfloatHelper h = h();
    return valueOf(h.divide(fApcomplex, h.abs(fApcomplex)));
  }

  @Override
  public ApcomplexNum sin() {
    PrecisionLoss.periodic(fApcomplex.real());
    return overflowing(() -> h().sin(fApcomplex), fApcomplex.imag());
  }

  @Override
  public ApcomplexNum sinc() {
    return valueOf(h().sinc(fApcomplex));
  }

  @Override
  public ApcomplexNum sinh() {
    PrecisionLoss.periodic(fApcomplex.imag());
    // the digits which exp(z)-exp(-z) cancels for a small z are calculated in addition
    return valueOf(ApcomplexTrigMath.sinh(fApcomplex, h().precision()));
  }

  @Override
  public IExpr sinhIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApcomplex)) {
      return valueOf(ApcomplexExpIntegralMath.sinhIntegralSeries(fApcomplex, h().precision()));
    }
    return valueOf(h().sinhIntegral(fApcomplex));
  }

  @Override
  public IExpr sinIntegral() {
    if (ApcomplexExpIntegralMath.isSeriesArgument(fApcomplex)) {
      return valueOf(ApcomplexExpIntegralMath.sinIntegralSeries(fApcomplex, h().precision()));
    }
    return valueOf(h().sinIntegral(fApcomplex));
  }

  @Override
  public IExpr sqr() {
    return this.multiply(this);
  }

  @Override
  public IExpr sqrt() {
    final Apcomplex value = calculationHelper(null).sqrt(calculationValue());
    return carriesErrors(null) && !ApfloatNumbers.isZeroValue(fApcomplex)
        ? valueWithDigits(value,
            ApcomplexSignificance.halfIntegerPower(calculationValue(), accuracy(this), 1L),
            digits -> ApcomplexMath
                .sqrt(ApcomplexSignificance.extended(calculationValue(), digits)))
        : valueOf(value);
  }

  @Override
  public IExpr struveH(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().struveH(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.angerJ(arg2);
  }

  @Override
  public IExpr struveL(IExpr arg2) {
    if (arg2 instanceof INumber) {
      try {
        return F.complexNum(
            h().struveL(fApcomplex, ((INumber) arg2).apcomplexValue()));
      } catch (ArithmeticException | NumericComputationException e) {
        // try as computation with complex numbers
      }
    }
    return IComplexNum.super.angerJ(arg2);
  }

  /**
   * @param that
   * @return
   */
  public Apcomplex subtract(final Apcomplex that) {
    return difference(that);
  }

  public ApcomplexNum subtract(final ApcomplexNum that) {
    return sumResult(difference(that), that);
  }

  @Override
  public IExpr subtract(double value) {
    return sumResult(difference(apfloatOf(value)), Double.valueOf(value));
  }

  @Override
  public IComplexNum subtract(final IComplexNum val) {
    return sumResult(difference(val), val);
  }

  @Override
  public IExpr subtract(final IExpr that) {
    if (that instanceof IComplexNum || that instanceof INum) {
      return sumResult(difference(that), that);
    }
    return IComplexNum.super.subtract(that);
  }

  /**
   * A reciprocal trigonometric or hyperbolic function, or the inverse of one, with <code>
   * ComplexInfinity</code> at a pole.
   */
  static IExpr reciprocalTrig(UnaryOperator<Apcomplex> complex, Apcomplex z) {
    try {
      return F.complexNum(complex.apply(z));
    } catch (ArithmeticException ae) {
      return F.CComplexInfinity;
    }
  }

  /**
   * A zero has infinite precision, and a result like Pi/2 can only be computed to the precision
   * of the engine.
   */
  static long zeroPrecision(Apcomplex z) {
    long precision = z.precision();
    if (precision == Apfloat.INFINITE) {
      // without a precision of the engine the digits of the input are not known
      return Math.max(EvalEngine.get().getNumericPrecision(), ParserConfig.MACHINE_PRECISION);
    }
    return precision;
  }

  /**
   * The sign of <code>part</code> if it is so large that <code>E^(-2*Abs(part))</code> is below
   * the last digit of the precision: there <code>Tan</code> is <code>I*Sign(Im(z))</code>,
   * <code>Sec</code> is <code>0</code> and so on, while their quotients of exponentials overflow.
   *
   * @return <code>-1</code> or <code>1</code>, or <code>0</code> for a part of ordinary size
   */
  private int largePart(Apfloat part) {
    if (part.signum() == 0) {
      return 0;
    }
    final long precision = partPrecision();
    // E^(-2*y) < 10^-(precision+5) for y > (precision+5)*Log(10)/2
    final double limit = (precision + 5) * 1.1513 + 1.0;
    if (part.scale() > 18 || Math.abs(part.doubleValue()) > limit) {
      return part.signum();
    }
    return 0;
  }

  /** The precision of the parts: the one of the engine, at most the one of this number. */
  private long partPrecision() {
    final long precision = Math.min(h().precision(), fApcomplex.precision());
    return precision == Apfloat.INFINITE ? zeroPrecision(fApcomplex) : precision;
  }

  /** <code>re + I*im</code> with the precision of this number. */
  private ApcomplexNum exactParts(int re, int im) {
    final long precision = partPrecision();
    return valueOf(new Apcomplex(new Apfloat(re, precision), new Apfloat(im, precision)));
  }

  /**
   * <code>(re + I*im)*E^(factor*z)</code>, the reciprocal of a circular or hyperbolic function whose
   * argument has a large part: one of its two exponentials is below the last digit. A magnitude the
   * library cannot represent is an <code>Underflow()</code>.
   */
  private IExpr dominantExponential(Apcomplex factor, int re, int im) {
    final long precision = partPrecision();
    final Apcomplex exponent = factor.multiply(fApcomplex);
    if (exponent.real().scale() > 18) {
      return F.Underflow();
    }
    try {
      final Apcomplex value =
          valueOf(exponent.precision(fApcomplex.precision())).exp().apcomplexValue();
      return valueOf(value
          .multiply(new Apcomplex(new Apfloat(re, precision), new Apfloat(im, precision))));
    } catch (ArithmeticException ae) {
      return F.Underflow();
    }
  }

  /**
   * A sine or cosine of a huge imaginary part, or a hyperbolic one of a huge real part, whose
   * exponential the library cannot represent: an overflow, not a division by zero.
   */
  private ApcomplexNum overflowing(java.util.function.Supplier<Apcomplex> function,
      Apfloat part) {
    try {
      return valueOf(function.get());
    } catch (ArithmeticException ae) {
      if (largePart(part) != 0) {
        throw new org.apfloat.OverflowException("Overflow");
      }
      throw ae;
    }
  }

  @Override
  public IExpr cot() {
    final int large = largePart(fApcomplex.imag());
    if (large != 0) {
      return exactParts(0, -large);
    }
    PrecisionLoss.periodic(fApcomplex.real());
    Apcomplex nearZero = nearPoleQuotient(fApcomplex.real(), fApcomplex.imag(), true, true);
    if (nearZero != null) {
      return valueOf(nearZero);
    }
    return reciprocalTrig(ApcomplexTrigMath::cot, fApcomplex);
  }

  @Override
  public IExpr sec() {
    final int large = largePart(fApcomplex.imag());
    if (large != 0) {
      // 1/Cos(z) = 2*E^(I*s*z)/(1+E^(2*I*s*z)) with s = Sign(Im(z))
      return dominantExponential(new Apcomplex(Apfloat.ZERO, new Apfloat(large)), 2, 0);
    }
    PrecisionLoss.periodic(fApcomplex.real());
    return reciprocalTrig(ApcomplexTrigMath::sec, fApcomplex);
  }

  @Override
  public IExpr csc() {
    final int large = largePart(fApcomplex.imag());
    if (large != 0) {
      // 1/Sin(z) = -2*I*s*E^(I*s*z)/(1-E^(2*I*s*z)) with s = Sign(Im(z))
      return dominantExponential(new Apcomplex(Apfloat.ZERO, new Apfloat(large)), 0, -2 * large);
    }
    PrecisionLoss.periodic(fApcomplex.real());
    return reciprocalTrig(ApcomplexTrigMath::csc, fApcomplex);
  }

  @Override
  public IExpr coth() {
    final int large = largePart(fApcomplex.real());
    if (large != 0) {
      return exactParts(large, 0);
    }
    PrecisionLoss.periodic(fApcomplex.imag());
    Apcomplex nearZero = nearPoleQuotient(fApcomplex.real(), fApcomplex.imag(), false, true);
    if (nearZero != null) {
      return valueOf(nearZero);
    }
    return reciprocalTrig(ApcomplexTrigMath::coth, fApcomplex);
  }

  @Override
  public IExpr sech() {
    final int large = largePart(fApcomplex.real());
    if (large != 0) {
      // 1/Cosh(z) = 2*E^(-s*z)/(1+E^(-2*s*z)) with s = Sign(Re(z))
      return dominantExponential(new Apcomplex(new Apfloat(-large)), 2, 0);
    }
    PrecisionLoss.periodic(fApcomplex.imag());
    return reciprocalTrig(ApcomplexTrigMath::sech, fApcomplex);
  }

  @Override
  public IExpr csch() {
    final int large = largePart(fApcomplex.real());
    if (large != 0) {
      // 1/Sinh(z) = 2*s*E^(-s*z)/(1-E^(-2*s*z)) with s = Sign(Re(z))
      return dominantExponential(new Apcomplex(new Apfloat(-large)), 2 * large, 0);
    }
    PrecisionLoss.periodic(fApcomplex.imag());
    return reciprocalTrig(ApcomplexTrigMath::csch, fApcomplex);
  }

  @Override
  public IExpr acot() {
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.acot(z, precision), fApcomplex);
  }

  @Override
  public IExpr asec() {
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.asec(z, precision), fApcomplex);
  }

  @Override
  public IExpr acsc() {
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.acsc(z, precision), fApcomplex);
  }

  @Override
  public IExpr acoth() {
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.acoth(z, precision), fApcomplex);
  }

  @Override
  public IExpr asech() {
    if (fApcomplex.isZero()) {
      // an inexact zero has no direction
      return S.Indeterminate;
    }
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.asech(z, precision), fApcomplex);
  }

  @Override
  public IExpr acsch() {
    final long precision = zeroPrecision(fApcomplex);
    return reciprocalTrig(z -> ApcomplexTrigMath.acsch(z, precision), fApcomplex);
  }

  @Override
  public ApcomplexNum tan() {
    final int large = largePart(fApcomplex.imag());
    if (large != 0) {
      return exactParts(0, large);
    }
    PrecisionLoss.periodic(fApcomplex.real());
    Apcomplex nearPole = nearPoleQuotient(fApcomplex.real(), fApcomplex.imag(), true, false);
    if (nearPole != null) {
      return valueOf(nearPole);
    }
    return valueOf(h().tan(fApcomplex));
  }

  @Override
  public ApcomplexNum tanh() {
    final int large = largePart(fApcomplex.real());
    if (large != 0) {
      return exactParts(large, 0);
    }
    PrecisionLoss.periodic(fApcomplex.imag());
    Apcomplex nearPole = nearPoleQuotient(fApcomplex.real(), fApcomplex.imag(), false, false);
    if (nearPole != null) {
      return valueOf(nearPole);
    }
    return valueOf(ApcomplexTrigMath.tanh(fApcomplex, h().precision()));
  }

  /**
   * <code>Tan(a+I*b) == (Sin(2*a) + I*Sinh(2*b))/(2*(Cos(a)^2 + Sinh(b)^2))</code>,
   * <code>Cot(a+I*b) == (Sin(2*a) - I*Sinh(2*b))/(2*(Sin(a)^2 + Sinh(b)^2))</code> and the
   * hyperbolic counterparts with <code>a</code> and <code>b</code> exchanged in the roles of the
   * circular and hyperbolic functions. Next to a pole or a zero the usual denominator
   * <code>Cos(2*a) + Cosh(2*b)</code> cancels to <code>0</code>, the sum of squares doesn't.
   *
   * @param circular <code>Tan</code> or <code>Cot</code>, else <code>Tanh</code> or
   *        <code>Coth</code>
   * @param cotangent <code>Cot</code> or <code>Coth</code>
   * @return <code>null</code> if the argument isn't next to a pole or a zero
   */
  private Apcomplex nearPoleQuotient(Apfloat a, Apfloat b, boolean circular, boolean cotangent) {
    FixedPrecisionApfloatHelper h = h();
    // the arguments of the circular and of the hyperbolic functions
    Apfloat c = circular ? a : b;
    Apfloat y = circular ? b : a;
    Apfloat circularPart = cotangent ? h.sin(c) : h.cos(c);
    Apfloat hyperbolicPart = h.sinh(y);
    Apfloat d = h.add(h.multiply(circularPart, circularPart), h.multiply(hyperbolicPart, hyperbolicPart));
    if (d.signum() == 0 || d.compareTo(new Apfloat("1e-6")) >= 0) {
      return null;
    }
    Apfloat two = new Apfloat(2);
    Apfloat denominator = h.multiply(two, d);
    Apfloat circularNumerator = h.divide(h.sin(h.multiply(two, c)), denominator);
    Apfloat hyperbolicNumerator = h.divide(h.sinh(h.multiply(two, y)), denominator);
    if (cotangent) {
      // the part with the function which isn't periodic in the real direction changes its sign
      if (circular) {
        hyperbolicNumerator = hyperbolicNumerator.negate();
      } else {
        circularNumerator = circularNumerator.negate();
      }
    }
    return circular ? new Apcomplex(circularNumerator, hyperbolicNumerator)
        : new Apcomplex(hyperbolicNumerator, circularNumerator);
  }

  /**
   * @param that
   * @return
   */
  @Override
  public IExpr times(final IExpr that) {
    if (that instanceof INumber) {
      return times((INumber) that);
    }
    return IComplexNum.super.times(that);
  }

  @Override
  public IInexactNumber times(final IInexactNumber that) {
    return isMachine(that)
        ? machineResult(productResult(product(that), that),
            () -> ApfloatNumbers.wide(fApcomplex).multiply(wide(that)))
        : productResult(product(that), that);
  }

  @Override
  public IInexactNumber times(final INumber that) {
    return isMachine(that)
        ? machineResult(productResult(product(that), that),
            () -> ApfloatNumbers.wide(fApcomplex).multiply(wide(that)))
        : productResult(product(that), that);
  }

  private static boolean isMachine(final INumber operand) {
    return operand.isDoubleNumber();
  }

  /** A machine number with {@link ApfloatNumbers#MACHINE_ROUNDING_DIGITS} digits. */
  static Apcomplex wide(final INumber machine) {
    return machine instanceof ComplexNum
        ? new Apcomplex(ApfloatNum.wide(((ComplexNum) machine).getRealPart()),
            ApfloatNum.wide(((ComplexNum) machine).getImaginaryPart()))
        : new Apcomplex(ApfloatNum.wide(((Num) machine).getRealPart()));
  }

  /**
   * The result of an operation with a machine number: a machine complex number if both parts are
   * in the double range, like <code>(3.0*10^200+4.0*10^200*I)^2/1.0*10^300</code>; else the
   * arbitrary precision number.
   */
  public static IInexactNumber machineResult(final ApcomplexNum result) {
    return machineResult(result, () -> result.fApcomplex);
  }

  /**
   * See {@link #machineResult(ApcomplexNum)}: rounded from <code>wide</code>, the value of a
   * product with {@link ApfloatNumbers#MACHINE_ROUNDING_DIGITS} digits.
   */
  public static IInexactNumber machineResult(final ApcomplexNum result,
      final Supplier<Apcomplex> wide) {
    if (EvalEngine.get().isArbitraryMode()) {
      return result;
    }
    final Apcomplex value = wide.get();
    final Apfloat re = value.real();
    final Apfloat im = value.imag();
    final double dre = ApfloatNumbers.nearestDouble(re);
    final double dim = ApfloatNumbers.nearestDouble(im);
    if (ApfloatNumbers.isMachineValue(dre, re) && ApfloatNumbers.isMachineValue(dim, im)) {
      return ComplexNum.valueOf(dre, dim);
    }
    return result;
  }

  @Override
  public IExpr toDegrees() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(ApfloatFunctions.toDegrees(fApcomplex.real(), h),
        ApfloatFunctions.toDegrees(fApcomplex.imag(), h));
  }

  @Override
  public IAST toPolarCoordinates() {
    return F.list(abs(), complexArg());
  }

  @Override
  public IExpr toRadians() {
    FixedPrecisionApfloatHelper h = h();
    return valueOf(ApfloatFunctions.toRadians(fApcomplex.real(), h),
        ApfloatFunctions.toRadians(fApcomplex.imag(), h));
  }

  @Override
  public String toString() {
    try {
      StringBuilder sb = new StringBuilder();
      OutputFormFactory.get().convertApcomplex(sb, this, Integer.MIN_VALUE,
          OutputFormFactory.NO_PLUS_CALL);
      return sb.toString();
    } catch (Exception e1) {
      Errors.rethrowsInterruptException(e1);
      // fall back to simple output format
    }

    String str = fApcomplex.toString();
    if (ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      return str.replace("e", "E");
    }
    int index = str.indexOf('e');
    if (index > 0) {
      String exponentStr1 = str.substring(++index);
      str = str.replace("e", "*10^");
      int index2 = exponentStr1.indexOf('e');
      if (index2 > 0) {
        str = str.replace("e", "*10^");
      }
    }
    return str;
  }

  @Override
  public IExpr ulp() {
    return valueOf(h().ulp(Apfloat.ONE));
  }

  @Override
  public IComplexNum zero() {
    return ZERO;
  }
}
