package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatSignificance;
import org.matheclipse.external.apfloat.ApfloatSignificance.Function;

/**
 * The precision of a function value from the precision of its arguments: the relative error of each
 * argument times the condition number of the function in it, see {@link ApfloatSignificance}.
 * <code>Sqrt(1.5`20)</code> has the precision <code>20.301</code>, <code>Cos(1.5`20)</code> the
 * precision <code>18.6746</code>. Where the condition number doesn't exist, at a zero argument or
 * value and at the end of the domain, the error is how much the function changes within the error
 * of the argument. A function with poles is <code>ComplexInfinity</code> where not one digit of
 * its value is known, and the error of a bounded function is bounded too.
 *
 * <p>
 * Only a function value with an argument of a precision of its own is changed: a number written
 * with a precision, the result of <code>N(expr, p)</code> or of significance arithmetic. The
 * values which <code>N</code> calculates from exact numbers keep the working precision of
 * <code>N</code>.
 */
public final class SignificanceArithmetic {

  private SignificanceArithmetic() {}

  /**
   * The function value <code>result</code> of <code>ast</code> with the precision of significance
   * arithmetic.
   *
   * @param head the head of <code>ast</code>
   * @param ast the function with its arguments
   * @param result the value of the function
   * @return <code>result</code> with its precision, or <code>result</code> itself if it is not a
   *         real number of a function this knows
   */
  public static IExpr conditioned(final ISymbol head, final IAST ast, final IExpr result) {
    if (!(head instanceof IBuiltInSymbol)) {
      return result;
    }
    if (isValueOfExactNumbers(head, ast, result)) {
      return valueOfRounded(functionOf(((IBuiltInSymbol) head).ordinal(), ast.argSize()), ast,
          result);
    }
    final Function function = functionOf(((IBuiltInSymbol) head).ordinal(), ast.argSize());
    if (function == null) {
      return result;
    }
    final IExpr indeterminate = indeterminatePoint(function, ast);
    if (indeterminate.isPresent()) {
      return indeterminate;
    }
    if (!(result instanceof INumber)) {
      return result;
    }
    final int argSize = ast.argSize();
    final boolean sqrt = ((IBuiltInSymbol) head).ordinal() == ID.Sqrt;
    if (function == Function.LOG_BASE) {
      final IExpr special = logSpecialPoint(ast.arg1(), ast.arg2());
      if (special.isPresent()) {
        return special;
      }
    }
    if (ast.arg1() instanceof ApfloatNum
        && !Double.isNaN(((ApfloatNum) ast.arg1()).zeroAccuracy10())) {
      final double zeroAccuracy = ((ApfloatNum) ast.arg1()).zeroAccuracy10();
      if (function == Function.POWER) {
        return powerOfZero(zeroAccuracy, sqrt ? F.C1D2 : ast.arg2(), result);
      }
      return argSize == 1 ? ofZeroArgument(head, function, zeroAccuracy, result) : result;
    }
    if (ast.arg1() instanceof ApcomplexNum) {
      return valueAtComplex(function, ast, sqrt, result);
    }
    if (result instanceof ApcomplexNum) {
      return complexValueAtReal(function, ast, sqrt, (ApcomplexNum) result);
    }
    if (!(result instanceof ApfloatNum)) {
      return result;
    }
    final ApfloatNum value = (ApfloatNum) result;
    // the arguments: real numbers, at least one of them of a precision of its own
    final Apfloat[] args = new Apfloat[sqrt ? 2 : argSize];
    final double[] precisions = new double[args.length];
    boolean tracked = false;
    boolean extended = false;
    boolean zeroArgument = false;
    for (int i = 1; i <= argSize; i++) {
      final IExpr arg = ast.get(i);
      if (!(arg instanceof IReal)) {
        return result;
      }
      if (arg instanceof ApfloatNum) {
        final ApfloatNum number = (ApfloatNum) arg;
        final double zeroAccuracy = number.zeroAccuracy10();
        if (!Double.isNaN(zeroAccuracy)) {
          if (argSize == 1) {
            // a zero of a given accuracy has no relative error
            return result;
          }
          // the error of the value is how much the function changes within the accuracy, as
          // 2^(0``5); the precision of the zero is the negated accuracy
          zeroArgument = true;
          precisions[i - 1] = -zeroAccuracy;
          args[i - 1] = Apfloat.ZERO;
          continue;
        }
        tracked |= number.isSignificanceTracked();
        extended |= number.hasExtendedValue();
        precisions[i - 1] = number.significancePrecision();
        args[i - 1] = number.extendedValue();
      } else {
        // exact numbers, and machine numbers as the binary numbers they are
        precisions[i - 1] = Double.POSITIVE_INFINITY;
        args[i - 1] = ((IReal) arg).apfloatValue();
      }
    }
    if (zeroArgument) {
      if (sqrt) {
        return result;
      }
      final Apfloat error = ApfloatSignificance.changeWithinArguments(function, args, precisions);
      return error == null ? result : valueWithError(function, value.apfloatValue(), error);
    }
    if (!tracked) {
      return result;
    }
    if (sqrt) {
      // Sqrt(x) is x^(1/2)
      args[1] = new Apfloat("0.5");
      precisions[1] = Double.POSITIVE_INFINITY;
    }
    if (args.length == 1 && !value.isZero()) {
      // Sin and Cos next to a zero or an extremum
      final Apfloat[] withError = ApfloatSignificance.sinCosWithError(function, args[0],
          precisions[0], value.apfloatValue());
      if (withError != null) {
        return valueWithError(function, withError[0], withError[1]);
      }
    }
    final double[] conditionNumbers = value.isZero() ? null
        : ApfloatSignificance.conditionNumbers(function, args, value.apfloatValue());
    if (conditionNumbers == null) {
      // a zero value, or the end of the domain: how much the function changes within the error
      if (args.length > 1) {
        if (!value.isZero()) {
          return result;
        }
        final Apfloat error = ApfloatSignificance.changeWithinArguments(function, args, precisions);
        return error == null ? result : valueWithError(function, Apfloat.ZERO, error);
      }
      final Apfloat x = args[0];
      if (precisions[0] < 1.0) {
        final Apcomplex[] change = ApfloatSignificance.leadingChange(ApfloatSignificance.realFunction(function), x,
            precisions[0] - ApfloatSignificance.log10Abs(x));
        return change == null || change[0].imag().signum() != 0 ? result
            : valueWithError(function, change[0].real(), change[1].real());
      }
      final double accuracy = precisions[0] - ApfloatSignificance.log10Abs(x);
      final Apfloat delta = ApfloatMath.abs(x).multiply(
          ApfloatSignificance.tenToTheMinus(precisions[0], Math.max(x.precision(), 20L)));
      final Apfloat[] change = ApfloatSignificance.changeWithin(function, x, delta, accuracy);
      return change == null ? result : valueWithError(function, change[0], change[1]);
    }
    final double precision = ApfloatSignificance.functionPrecision(precisions, conditionNumbers);
    if (Double.isNaN(precision) || Double.isInfinite(precision)) {
      return result;
    }
    Apfloat apfloat = value.apfloatValue();
    if (precision <= 0.0 && ApfloatSignificance.hasPoles(function)
        && ApfloatSignificance.log10Abs(apfloat) >= 0.0) {
      // not one digit of a large value is known: the value may be next to a pole. A small value
      // is next to a zero, like Cot next to Pi/2.
      return F.CComplexInfinity;
    }
    if (precision <= 0.0) {
      // not one digit of the value is known; the error of a bounded function is bounded too
      double accuracy = precision - ApfloatSignificance.log10Abs(apfloat);
      final double bound = ApfloatSignificance.bound(function);
      if (!Double.isNaN(bound)) {
        accuracy = Math.max(accuracy, -Math.log10(bound));
      }
      return ApfloatNum.zero(accuracy);
    }
    final double bounded = EvalEngine.get().boundedPrecision(precision);
    final long digits = Math.round(Math.min(precision, bounded));
    if (apfloat.precision() < digits || extended) {
      // more digits than the arguments have, like the square root, or the digits of arguments
      // which are stored beyond their precision: calculated with enough of them
      final Apfloat precise = ApfloatSignificance.evaluate(function, args,
          Math.max(digits, ApfloatNum.MIN_STORED_DIGITS) + 3);
      if (precise != null) {
        apfloat = precise;
      } else if (apfloat.precision() < digits) {
        return result;
      }
    }
    return ApfloatNum.valueOf(apfloat, bounded);
  }

  /**
   * The value of a function at a complex number. The sums, products and powers, the exponential
   * function and the logarithm carry the errors themselves.
   */
  private static IExpr valueAtComplex(final Function function, final IAST ast, final boolean sqrt,
      final IExpr result) {
    final ApcomplexNum z = (ApcomplexNum) ast.arg1();
    if (function == Function.POWER) {
      // the error of the base covers 0
      return !sqrt && ast.arg2().isNegative() && z.isSignificanceTracked() && z.precision10() <= 0.0
          ? F.CComplexInfinity
          : result;
    }
    if (ast.argSize() != 1 || isTracked(result)) {
      return result;
    }
    return z.unknownPhaseResult(function)
        .orElseGet(() -> z.functionResult(function, ((INumber) result).apcomplexValue()));
  }

  private static boolean isTracked(final IExpr number) {
    return number instanceof ApcomplexNum ? ((ApcomplexNum) number).isSignificanceTracked()
        : number instanceof ApfloatNum && ((ApfloatNum) number).isSignificanceTracked();
  }

  /**
   * The value <code>result</code> of a function of the values of exact numbers, which has the
   * rounding error of the calculation. If the arguments are rounded and the function multiplies
   * their errors, like <code>Sin(10^20/3)</code>, the value has the precision which is left.
   */
  private static IExpr valueOfRounded(final Function function, final IAST ast,
      final IExpr result) {
    if (result instanceof ApcomplexNum) {
      return ((ApcomplexNum) result).asRounded();
    }
    final ApfloatNum value = (ApfloatNum) result;
    if (function == null || value.isZero()) {
      return value.asRounded();
    }
    final int argSize = ast.argSize();
    final Apfloat[] args = new Apfloat[argSize];
    final double[] precisions = new double[argSize];
    double lowest = Double.POSITIVE_INFINITY;
    for (int i = 0; i < argSize; i++) {
      final IExpr arg = ast.get(i + 1);
      if (!(arg instanceof IReal)) {
        return value.asRounded();
      }
      args[i] = ((IReal) arg).apfloatValue();
      precisions[i] = arg instanceof ApfloatNum ? ((ApfloatNum) arg).roundingPrecision()
          : Double.POSITIVE_INFINITY;
      lowest = Math.min(lowest, precisions[i]);
    }
    if (Double.isInfinite(lowest) || ((IBuiltInSymbol) ast.topHead()).ordinal() == ID.Sqrt) {
      return value.asRounded();
    }
    final double[] conditionNumbers =
        ApfloatSignificance.conditionNumbers(function, args, value.apfloatValue());
    if (conditionNumbers == null) {
      return value.asRounded();
    }
    final double precision = ApfloatSignificance.functionPrecision(precisions, conditionNumbers);
    if (Double.isNaN(precision) || precision >= lowest - 1.0) {
      return value.asRounded();
    }
    return precision > 0.0 ? ApfloatNum.valueOf(value.apfloatValue(), precision)
        : ApfloatNum.zero(precision - ApfloatSignificance.log10Abs(value.apfloatValue()));
  }

  /**
   * Test if <code>result</code> is the value of a numeric function of the values of exact numbers,
   * which next to a number of a precision of its own adds no error: <code>Sqrt(7)</code> in
   * <code>2.5`30*Sqrt(7)</code>, as a fraction or <code>Pi</code> there.
   */
  private static boolean isValueOfExactNumbers(final ISymbol head, final IAST ast,
      final IExpr result) {
    if (result instanceof ApfloatNum) {
      final ApfloatNum number = (ApfloatNum) result;
      if (number.isSignificanceTracked() || number.isExactValue() || number.isMachineValue()) {
        return false;
      }
    } else if (!(result instanceof ApcomplexNum) || !((ApcomplexNum) result).isUntracked()) {
      return false;
    }
    if (!head.hasNumericFunctionAttribute() || EvalEngine.get().isSignificanceSuspended()) {
      return false;
    }
    boolean converted = false;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if ((arg instanceof ApfloatNum && ((ApfloatNum) arg).isExactValue())
          || (arg instanceof ApcomplexNum && ((ApcomplexNum) arg).isExactValue())) {
        converted = true;
      } else if (!arg.isExactNumber()) {
        return false;
      }
    }
    return converted;
  }

  /**
   * A complex value of a function at real arguments, one of them of a precision of its own, as
   * <code>ArcSin(2.`20)</code>, <code>Log(-1.`20)</code> or <code>(-8.`20)^(1/3)</code>: the errors
   * of its parts are the ones which the error of that argument makes in them.
   */
  private static IExpr complexValueAtReal(final Function function, final IAST ast,
      final boolean sqrt, final ApcomplexNum result) {
    if (function == Function.POWER) {
      if (!sqrt) {
        return result.isSignificanceTracked() ? result
            : ast.arg1() instanceof IReal && ast.arg2() instanceof INumber
                ? ((IReal) ast.arg1()).apcomplexNumValue().powerResult(result.apcomplexValue(),
                    ast.arg2())
                : result;
      }
      return ((IReal) ast.arg1()).apcomplexNumValue().powerResult(result.apcomplexValue(), F.C1D2);
    }
    if (function == Function.LOG_BASE) {
      // Log(b, x) = Log(x)/Log(b)
      final IExpr logBase = logarithm(ast.arg1());
      final IExpr logX = logarithm(ast.arg2());
      return logBase instanceof ApcomplexNum && logX instanceof ApcomplexNum
          ? ((ApcomplexNum) logX).divide((ApcomplexNum) logBase)
          : result;
    }
    if (ast.argSize() != 1 || !(ast.arg1() instanceof ApfloatNum)) {
      return result;
    }
    final ApfloatNum x = (ApfloatNum) ast.arg1();
    final ApcomplexNum value =
        x.apcomplexNumValue().functionResult(function, result.apcomplexValue());
    return value.isSignificanceTracked() || !x.isSignificanceTracked() || x.precision10() < 1.0
        ? value
        : complexValueAtEndOfDomain(function, x, value);
  }

  /**
   * A complex value where the function has no derivative, as <code>ArcCosh(-1.`20)</code>: its
   * error is how much the function changes within the error of the argument.
   */
  private static IExpr complexValueAtEndOfDomain(final Function function, final ApfloatNum number,
      final ApcomplexNum value) {
    final Apfloat x = number.extendedValue();
    final double precision = number.precision10();
    final Apfloat delta = ApfloatMath.abs(x)
        .multiply(ApfloatSignificance.tenToTheMinus(precision, Math.max(x.precision(), 20L)));
    final Apcomplex[] change = ApfloatSignificance.changeWithin(
        (t, digits) -> ApfloatSignificance.evaluateComplex(function, new Apfloat[] {t}, digits), x,
        delta, precision - ApfloatSignificance.log10Abs(x));
    return change == null ? value
        : ApcomplexNum.valueOf(value.apcomplexValue(),
            -ApfloatSignificance.log10Abs(change[1].real()));
  }

  private static IExpr logarithm(final IExpr x) {
    return x instanceof INumber && !x.isZero() ? ((INumber) x).apcomplexNumValue().log() : x;
  }

  /**
   * The special points of <code>Log(b, x)</code> with an inexact argument: an inexact zero gives
   * <code>Indeterminate</code>, a base which is <code>1</code> or whose error covers
   * <code>1</code> gives <code>ComplexInfinity</code>, or <code>Indeterminate</code> if
   * <code>x</code> is or covers <code>1</code> too, and an exact <code>x=1</code> with any other
   * base gives the exact <code>0</code>.
   *
   * @return {@link F#NIL} if the arguments are no special point, or no argument is an
   *         arbitrary-precision number
   */
  public static @AllowNIL IExpr logSpecialPoint(final IExpr base, final IExpr x) {
    if (!(base instanceof ApfloatNum) && !(x instanceof ApfloatNum)) {
      return F.NIL;
    }
    if (isInexactZero(base) || isInexactZero(x)) {
      return S.Indeterminate;
    }
    if (isOrCoversOne(base)) {
      return isOrCoversOne(x) ? S.Indeterminate : F.CComplexInfinity;
    }
    if (x.isOne() && (x.isExactNumber() || ((ApfloatNum) x).isExactValue())) {
      return F.C0;
    }
    return F.NIL;
  }

  private static boolean isInexactZero(final IExpr number) {
    return number instanceof ApfloatNum && number.isZero()
        && !((ApfloatNum) number).isExactValue();
  }

  /** Test if <code>number</code> is <code>1</code>, or a number whose error covers <code>1</code>. */
  private static boolean isOrCoversOne(final IExpr number) {
    return number.isOne() || coversPoint(number, Apfloat.ONE);
  }

  /**
   * Test if the error of a number of a precision of its own covers <code>point</code>: the
   * distance to it is not more than the error <code>|x|*10^-p</code>, or the accuracy of a zero.
   */
  private static boolean coversPoint(final IExpr number, final Apfloat point) {
    if (!(number instanceof ApfloatNum) || !((ApfloatNum) number).isSignificanceTracked()) {
      return false;
    }
    final ApfloatNum real = (ApfloatNum) number;
    final double zeroAccuracy = real.zeroAccuracy10();
    if (!Double.isNaN(zeroAccuracy)) {
      return point.signum() == 0 || ApfloatSignificance.log10Abs(point) <= -zeroAccuracy;
    }
    final Apfloat value = real.extendedValue();
    final Apfloat distance = ApfloatMath.abs(value.subtract(point));
    if (distance.signum() == 0) {
      return true;
    }
    return ApfloatSignificance.log10Abs(distance) <= ApfloatSignificance.log10Abs(value)
        - real.precision10();
  }

  /**
   * <code>Indeterminate</code> where the error of the argument covers a point at which the function
   * has no value, the pole of <code>ArcTanh</code> and <code>ArcCoth</code> at <code>1</code> and
   * <code>-1</code>: <code>ArcTanh(1.`20)</code>. An exact argument keeps its value,
   * <code>ArcTanh(1)</code> is <code>Infinity</code>.
   *
   * @return {@link F#NIL} if the argument covers no such point
   */
  private static @AllowNIL IExpr indeterminatePoint(final Function function, final IAST ast) {
    if ((function == Function.ARCTANH || function == Function.ARCCOTH) && ast.isAST1()
        && (coversPoint(ast.arg1(), Apfloat.ONE)
            || coversPoint(ast.arg1(), new Apfloat(-1L)))) {
      return S.Indeterminate;
    }
    return F.NIL;
  }

  /**
   * The value of a function at a zero of the accuracy <code>accuracy</code>, which has no relative
   * error: the error of the value is how much the function changes within the error of the zero.
   */
  private static IExpr ofZeroArgument(final ISymbol head, final Function function,
      final double accuracy, final IExpr result) {
    if (accuracy < 1.0) {
      return ofLowAccuracyZero(function, accuracy, result);
    }
    final Apfloat delta = ApfloatSignificance.tenToTheMinus(accuracy, 20L);
    final Apfloat[] change =
        ApfloatSignificance.changeWithin(function, Apfloat.ZERO, delta, accuracy);
    if (change != null) {
      return valueWithError(function, change[0], change[1]);
    }
    // a complex value, as ArcCosh(0``20)
    final Apcomplex[] complexChange = ApfloatSignificance.changeWithin(
        (t, digits) -> ApfloatSignificance.evaluateComplex(function, new Apfloat[] {t}, digits),
        Apfloat.ZERO, delta, accuracy);
    if (complexChange == null || complexChange[0].imag().signum() == 0) {
      return result;
    }
    // the value on the branch of the function itself: its value at the exact 0
    final IExpr value = EvalEngine.get().evalN(F.unaryAST1(head, F.C0),
        (long) Math.ceil(Math.max(accuracy, 1.0)) + 10L);
    if (!(value instanceof INumber) || value.isReal()) {
      return result;
    }
    return ApcomplexNum.valueOf(((INumber) value).apcomplexValue(),
        -ApfloatSignificance.log10Abs(complexChange[1].real()));
  }

  /**
   * The value of a real function at a zero of an accuracy below <code>1</code>, whose error
   * <code>10^-accuracy</code> is too wide to calculate the function within, see
   * {@link ApfloatSignificance#leadingChange(ApfloatSignificance.ArgumentFunction, Apfloat, double)}.
   * <code>Exp(0``0.5)</code> is <code>1`0.5</code>, <code>Exp(0``-3)</code> is <code>0``-3</code>.
   */
  private static IExpr ofLowAccuracyZero(final Function function, final double accuracy,
      final IExpr result) {
    final Apcomplex[] change = ApfloatSignificance.leadingChange(ApfloatSignificance.realFunction(function), Apfloat.ZERO, accuracy);
    if (change == null || change[0].imag().signum() != 0) {
      return result;
    }
    return valueWithError(function, change[0].real(), change[1].real());
  }

  /**
   * The value of a function at a special point which the function itself cannot calculate:
   * <code>Indeterminate</code> where the error of the argument covers a pole,
   * <code>ArcTanh(1.`20)</code>, and the value at a zero of a given accuracy, which has no digits
   * to calculate with, <code>ArcCosh(0``20)</code>.
   *
   * @param head the head of <code>ast</code>
   * @param ast the function with its arguments
   * @return {@link F#NIL} if <code>ast</code> is no such function at such a point
   */
  public static @AllowNIL IExpr unevaluatedAtSpecialPoint(final ISymbol head, final IAST ast) {
    if (!(head instanceof IBuiltInSymbol) || !ast.isAST1() || !(ast.arg1() instanceof ApfloatNum)) {
      return F.NIL;
    }
    final Function function = functionOf(((IBuiltInSymbol) head).ordinal(), 1);
    if (function == null || function == Function.POWER) {
      return F.NIL;
    }
    final IExpr indeterminate = indeterminatePoint(function, ast);
    if (indeterminate.isPresent()) {
      return indeterminate;
    }
    final double zeroAccuracy = ((ApfloatNum) ast.arg1()).zeroAccuracy10();
    if (Double.isNaN(zeroAccuracy)) {
      return F.NIL;
    }
    return ofZeroArgument(head, function, zeroAccuracy, F.NIL);
  }

  /**
   * A zero of the accuracy <code>accuracy</code> to the exact positive power <code>exponent</code>:
   * its absolute value is below <code>10^-accuracy</code>, so the power is below
   * <code>10^(-accuracy*exponent)</code>. <code>Sqrt(0``20)</code> is <code>0``10</code>.
   */
  private static IExpr powerOfZero(final double accuracy, final IExpr exponent,
      final IExpr result) {
    final boolean exact = exponent.isRational()
        || (exponent instanceof ApfloatNum && ((ApfloatNum) exponent).isExactValue());
    if (!exact || !exponent.isPositive()) {
      return result;
    }
    return ApfloatNum.zero(accuracy * exponent.evalf());
  }

  /** <code>value</code> with the absolute error <code>error</code>. */
  private static IExpr valueWithError(final Function function, final Apfloat value,
      final Apfloat error) {
    double accuracy = -ApfloatSignificance.log10Abs(error);
    final double bound = ApfloatSignificance.bound(function);
    if (!Double.isNaN(bound)) {
      accuracy = Math.max(accuracy, -Math.log10(bound));
    }
    if (value.signum() == 0) {
      return ApfloatNum.zero(accuracy);
    }
    final double precision = ApfloatSignificance.log10Abs(value) + accuracy;
    if (precision <= 0.0) {
      if (ApfloatSignificance.hasPoles(function) && ApfloatSignificance.log10Abs(value) >= 0.0) {
        return F.CComplexInfinity;
      }
      return ApfloatNum.zero(accuracy);
    }
    return ApfloatNum.valueOf(value, EvalEngine.get().boundedPrecision(precision));
  }

  /**
   * The precision of a numeric function which has no condition numbers here, like
   * <code>LaguerreL</code>: its own arithmetic would add the errors of every intermediate result,
   * which overstates the error of the value by far. It is calculated as before significance
   * arithmetic, and the value gets the lowest precision of the arguments.
   *
   * @param head the head of <code>ast</code>
   * @param ast the function with its arguments
   * @return the lowest precision of the arguments of a precision of their own, <code>NaN</code> if
   *         the function is not such a function or no argument has a precision of its own
   */
  public static double opaquePrecision(final ISymbol head, final IAST ast) {
    if (!(head instanceof IBuiltInSymbol) || !head.hasNumericFunctionAttribute()) {
      return Double.NaN;
    }
    final int id = ((IBuiltInSymbol) head).ordinal();
    if (tracksErrors(id) || functionOf(id, ast.argSize()) != null) {
      return Double.NaN;
    }
    double precision = Double.NaN;
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      final double p = arg instanceof ApfloatNum && ((ApfloatNum) arg).isSignificanceTracked()
          ? ((ApfloatNum) arg).precision10()
          : arg instanceof ApcomplexNum && ((ApcomplexNum) arg).isSignificanceTracked()
              ? ((ApcomplexNum) arg).precision10()
              : Double.NaN;
      if (!Double.isNaN(p)) {
        precision = Double.isNaN(precision) ? p : Math.min(precision, p);
      }
    }
    return precision;
  }

  /**
   * Test for the functions whose own arithmetic tracks the errors: the fractional part keeps the
   * accuracy of the argument, not its precision, and the parts of a complex number have the
   * precision they have in it.
   */
  private static boolean tracksErrors(final int id) {
    switch (id) {
      case ID.Plus:
      case ID.Times:
      case ID.FractionalPart:
      case ID.Re:
      case ID.Im:
      case ID.Abs:
      case ID.Arg:
      case ID.Conjugate:
        return true;
      default:
        return false;
    }
  }

  /**
   * The numbers of <code>result</code> with the precision <code>precision</code>, or with their own
   * if that is lower, see {@link #opaquePrecision(ISymbol, IAST)}.
   */
  public static IExpr withPrecision(final IExpr result, final double precision) {
    return mapNumbers(result, x -> numberWithPrecision(x, precision));
  }

  /**
   * The numbers of <code>result</code> replaced by <code>numberFunction</code>, which returns
   * {@link F#NIL} for everything else.
   */
  public static IExpr mapNumbers(final IExpr result,
      final java.util.function.Function<IExpr, IExpr> numberFunction) {
    final IExpr number = numberFunction.apply(result);
    if (number.isPresent()) {
      return number;
    }
    return result.isAST() ? result.replaceAll(numberFunction).orElse(result) : result;
  }

  private static @AllowNIL IExpr numberWithPrecision(final IExpr x, final double precision) {
    if (x instanceof ApfloatNum) {
      return ((ApfloatNum) x).withMaximumPrecision(precision);
    }
    return x instanceof ApcomplexNum ? ((ApcomplexNum) x).withMaximumPrecision(precision) : F.NIL;
  }

  /** The function of a built-in symbol with <code>argSize</code> arguments, or <code>null</code>. */
  private static Function functionOf(final int id, final int argSize) {
    if (argSize == 1) {
      switch (id) {
        case ID.Sqrt:
          return Function.POWER;
        case ID.Exp:
          return Function.EXP;
        case ID.Log:
          return Function.LOG;
        case ID.Sin:
          return Function.SIN;
        case ID.Cos:
          return Function.COS;
        case ID.Tan:
          return Function.TAN;
        case ID.Cot:
          return Function.COT;
        case ID.Sec:
          return Function.SEC;
        case ID.Csc:
          return Function.CSC;
        case ID.ArcSin:
          return Function.ARCSIN;
        case ID.ArcCos:
          return Function.ARCCOS;
        case ID.ArcTan:
          return Function.ARCTAN;
        case ID.ArcCot:
          return Function.ARCCOT;
        case ID.ArcSec:
          return Function.ARCSEC;
        case ID.ArcCsc:
          return Function.ARCCSC;
        case ID.Sinh:
          return Function.SINH;
        case ID.Cosh:
          return Function.COSH;
        case ID.Tanh:
          return Function.TANH;
        case ID.Coth:
          return Function.COTH;
        case ID.Sech:
          return Function.SECH;
        case ID.Csch:
          return Function.CSCH;
        case ID.ArcSinh:
          return Function.ARCSINH;
        case ID.ArcCosh:
          return Function.ARCCOSH;
        case ID.ArcTanh:
          return Function.ARCTANH;
        case ID.ArcCoth:
          return Function.ARCCOTH;
        case ID.ArcSech:
          return Function.ARCSECH;
        case ID.ArcCsch:
          return Function.ARCCSCH;
        default:
          return null;
      }
    }
    if (argSize == 2) {
      switch (id) {
        case ID.Power:
          return Function.POWER;
        case ID.Log:
          return Function.LOG_BASE;
        default:
          return null;
      }
    }
    return null;
  }
}
