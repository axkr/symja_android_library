package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.Apint;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;

/**
 * Significance arithmetic: how the error of an arbitrary-precision number carries through a
 * calculation.
 *
 * <p>
 * A number <code>x</code> of decimal precision <code>p</code> has the relative error
 * <code>10^-p</code> and the absolute error <code>|x|*10^-p</code>; its accuracy is
 * <code>p - Log10(|x|)</code>, the number of correct digits behind the decimal point. An exact
 * number has precision and accuracy <code>Infinity</code>.
 *
 * <ul>
 * <li>In a sum the absolute errors add: the accuracy of <code>x1+x2+...</code> is
 * <code>-Log10(10^-a1 + 10^-a2 + ...)</code>.
 * <li>In a product the relative errors add: the precision of <code>x1*x2*...</code> is
 * <code>-Log10(10^-p1 + 10^-p2 + ...)</code>.
 * <li>A function <code>f(x1, x2, ...)</code> multiplies the relative error of each argument by its
 * condition number <code>|xi*D(f,xi)/f|</code>.
 * </ul>
 *
 * The sums are formed with the exponents relative to the smallest one, so that very large
 * precisions or accuracies do not underflow.
 */
public final class ApfloatSignificance {

  private ApfloatSignificance() {}

  /**
   * <code>Log10(Abs(x))</code> of a nonzero number, also beyond the double range.
   *
   * @param x a number which is not zero
   * @return the decimal logarithm of the absolute value
   */
  public static double log10Abs(Apfloat x) {
    final long scale = x.scale();
    // the mantissa in [0.1, 1)
    final double mantissa = Math.abs(ApfloatMath.scale(x, -scale).doubleValue());
    return scale + Math.log10(mantissa);
  }

  /**
   * <code>-Log10(Sum(c[i]*10^-e[i]))</code>: the precision (or accuracy) of a result whose relative
   * (or absolute) errors are <code>c[i]*10^-e[i]</code>. An exponent <code>Infinity</code> or a
   * factor <code>0</code> is an error-free contribution.
   *
   * @param exponents the precisions or accuracies of the contributions
   * @param factors the factors of the contributions, or <code>null</code> for factors
   *        <code>1</code>
   * @return <code>Infinity</code> if no contribution has an error
   */
  public static double combine(double[] exponents, double[] factors) {
    double smallest = Double.POSITIVE_INFINITY;
    for (int i = 0; i < exponents.length; i++) {
      double e = exponents[i] - log10Factor(factors, i);
      if (e < smallest) {
        smallest = e;
      }
    }
    if (Double.isInfinite(smallest) || Double.isNaN(smallest)) {
      return smallest;
    }
    double sum = 0.0;
    for (int i = 0; i < exponents.length; i++) {
      double e = exponents[i] - log10Factor(factors, i);
      if (!Double.isInfinite(e) && !Double.isNaN(e)) {
        sum += Math.pow(10.0, smallest - e);
      }
    }
    return smallest - Math.log10(sum);
  }

  private static double log10Factor(double[] factors, int i) {
    if (factors == null) {
      return 0.0;
    }
    final double factor = Math.abs(factors[i]);
    return factor == 0.0 ? Double.NEGATIVE_INFINITY : Math.log10(factor);
  }

  /**
   * The accuracy of a sum from the accuracies of its terms.
   *
   * @param accuracies the accuracies of the terms, <code>Infinity</code> for an exact term
   */
  public static double sumAccuracy(double... accuracies) {
    return combine(accuracies, null);
  }

  /**
   * The precision of a product or quotient from the precisions of its factors.
   *
   * @param precisions the precisions of the factors, <code>Infinity</code> for an exact factor
   */
  public static double productPrecision(double... precisions) {
    return combine(precisions, null);
  }

  /**
   * The precision of a function value from the precisions of its arguments and the condition
   * numbers of the function in them.
   *
   * @param precisions the precisions of the arguments, <code>Infinity</code> for an exact argument
   * @param conditionNumbers <code>|xi*D(f,xi)/f|</code> for each argument
   */
  public static double functionPrecision(double[] precisions, double[] conditionNumbers) {
    return combine(precisions, conditionNumbers);
  }

  /** The functions whose condition numbers are known here. */
  public enum Function {
    /** <code>b^e</code> with the arguments <code>{b, e}</code> */
    POWER,
    /** <code>Exp(x)</code> */
    EXP,
    /** <code>Log(x)</code> */
    LOG,
    /** <code>Log(b, x)</code> with the arguments <code>{b, x}</code> */
    LOG_BASE,
    SIN, COS, TAN, COT, SEC, CSC, ARCSIN, ARCCOS, ARCTAN, ARCCOT, ARCSEC, ARCCSC, //
    SINH, COSH, TANH, COTH, SECH, CSCH, //
    ARCSINH, ARCCOSH, ARCTANH, ARCCOTH, ARCSECH, ARCCSCH
  }

  /**
   * Test if the function has poles: where not one digit of its value is known, the value is
   * <code>ComplexInfinity</code>, as <code>Tan(1.5707963`5)</code>.
   */
  public static boolean hasPoles(Function function) {
    switch (function) {
      case TAN:
      case COT:
      case SEC:
      case CSC:
      case COTH:
      case CSCH:
        return true;
      default:
        return false;
    }
  }

  /**
   * The bound of the absolute value of the function, which is also a bound of its error: the
   * accuracy of <code>Sin(1.`20*^30)</code> is <code>0</code>, not negative.
   *
   * @return <code>NaN</code> if the function is not bounded
   */
  public static double bound(Function function) {
    switch (function) {
      case SIN:
      case COS:
      case TANH:
      case SECH:
        return 1.0;
      default:
        return Double.NaN;
    }
  }

  /** The largest condition number passed on; beyond it no digit of the result is right anyway. */
  private static final double MAX_CONDITION = 1.0e300;

  /**
   * The condition numbers <code>|xi*D(f,xi)/f|</code> of a function at real arguments, from the
   * arguments and the value. The derivatives are written with the value where that is possible, so
   * that the digits a value near zero has are those of the value already calculated.
   *
   * @param function the function
   * @param args the arguments
   * @param value the value of the function, not zero
   * @return <code>null</code> if a condition number is not a finite number
   */
  public static double[] conditionNumbers(Function function, Apfloat[] args, Apfloat value) {
    if (value.signum() == 0) {
      return null;
    }
    final double x = args[0].doubleValue();
    switch (function) {
      // the functions whose condition numbers don't need the value: they are known beyond the
      // range of a double value too, as for Sinh(1000.`2)
      case POWER:
      case EXP:
      case SINH:
      case COSH:
      case SECH:
      case CSCH:
        return conditionNumbers(function, args, x, Double.NaN);
      case TANH:
      case COTH:
        if (Math.abs(x) >= 1.0) {
          return conditionNumbers(function, args, x, Double.NaN);
        }
        break;
      default:
        break;
    }
    final double f = value.doubleValue();
    if (!Double.isFinite(f) || f == 0.0) {
      return null;
    }
    return conditionNumbers(function, args, x, f);
  }

  /**
   * <code>Sqrt(Abs(1 - x^2))</code> as <code>Sqrt(Abs(1 - x))*Sqrt(Abs(1 + x))</code> from the
   * digits of <code>x</code>: in <code>double</code> <code>1 - x^2</code> is 0 within about 1e-16 of
   * +-1, which made the condition number of the inverse functions there infinite, and it overflows
   * for a large <code>x</code>.
   */
  private static double sqrtOneMinusSquare(Apfloat x) {
    Apint one = new Apint(1, x.radix());
    return Math.sqrt(Math.abs(one.subtract(x).doubleValue()))
        * Math.sqrt(Math.abs(one.add(x).doubleValue()));
  }

  private static double[] conditionNumbers(Function function, Apfloat[] args, double x,
      double f) {
    double[] c;
    switch (function) {
      case POWER: {
        final double e = args[1].doubleValue();
        if (!Double.isFinite(e) || args[0].signum() == 0) {
          return null;
        }
        c = new double[] {Math.abs(e), Math.abs(e * lnAbs(args[0]))};
        break;
      }
      case EXP:
        c = new double[] {Math.abs(x)};
        break;
      case LOG:
        c = new double[] {1.0 / Math.abs(f)};
        break;
      case LOG_BASE: {
        // Log(b, x) = Log(x)/Log(b): the relative errors are divided by the logarithms
        if (args[0].signum() == 0 || args[1].signum() == 0) {
          return null;
        }
        c = new double[] {1.0 / Math.abs(lnAbs(args[0])), 1.0 / Math.abs(lnAbs(args[1]))};
        break;
      }
      case SIN:
      case COS:
        // |x*Cos(x)/Sin(x)| and |x*Sin(x)/Cos(x)|: the other function from the value
        c = new double[] {Math.abs(x) * Math.sqrt(Math.max(0.0, 1.0 - f * f)) / Math.abs(f)};
        break;
      case TAN:
      case COT:
        // |x/(Sin(x)*Cos(x))| = |x*(1/Tan(x)+Tan(x))|
        c = new double[] {Math.abs(x) * (1.0 / Math.abs(f) + Math.abs(f))};
        break;
      case SEC:
      case CSC:
        // |x*Tan(x)| = |x*Sec(x)|*Sqrt(1-1/Sec(x)^2), and |x*Cot(x)| from Csc(x) alike
        c = new double[] {Math.abs(x * f) * Math.sqrt(Math.max(0.0, 1.0 - 1.0 / f / f))};
        break;
      case ARCSIN:
      case ARCCOS:
      case ARCCOSH: {
        final double root = sqrtOneMinusSquare(args[0]);
        // ArcSin is Pi/2 at the end of the domain, as accurate as the argument
        c = new double[] {
            Math.abs(root == 0.0 && function == Function.ARCSIN ? x / f : x / (root * f))};
        break;
      }
      case ARCTAN:
      case ARCCOT:
        // x/(1+x^2) without an overflow of the square
        c = new double[] {
            Math.abs((Math.abs(x) <= 1.0 ? x / (1.0 + x * x) : 1.0 / (x + 1.0 / x)) / f)};
        break;
      case ARCSEC:
      case ARCCSC:
      case ARCSECH: {
        final double root = sqrtOneMinusSquare(args[0]);
        c = new double[] {
            Math.abs(root == 0.0 && function == Function.ARCCSC ? 1.0 / f : 1.0 / (root * f))};
        break;
      }
      case SINH:
      case CSCH:
        // |x*Cosh(x)/Sinh(x)| = |x*Coth(x)|, the same for 1/Sinh(x)
        c = new double[] {Math.abs(x / Math.tanh(x))};
        break;
      case COSH:
      case SECH:
        c = new double[] {Math.abs(x * Math.tanh(x))};
        break;
      case TANH:
      case COTH:
        if (Math.abs(x) < 1.0) {
          // as the quotient Sinh(x)/Cosh(x), the errors of both added
          c = new double[] {Math.abs(x * (f + 1.0 / f))};
        } else {
          // x*(1-Tanh(x)^2)/Tanh(x) without the cancellation
          c = new double[] {Math.abs(2.0 * x / Math.sinh(2.0 * x))};
        }
        break;
      case ARCSINH:
        c = new double[] {Math.abs(x / (Math.hypot(1.0, x) * f))};
        break;
      case ARCTANH:
      case ARCCOTH: {
        final double root = sqrtOneMinusSquare(args[0]);
        c = new double[] {Math.abs(x / root / (root * f))};
        break;
      }
      case ARCCSCH:
        c = new double[] {Math.abs(1.0 / (Math.hypot(1.0, x) * f))};
        break;
      default:
        return null;
    }
    for (int i = 0; i < c.length; i++) {
      if (Double.isNaN(c[i]) || (Double.isInfinite(c[i]) && isEndOfDomain(function))) {
        // the change of the function within the error decides there
        return null;
      }
      c[i] = Math.min(c[i], MAX_CONDITION);
    }
    return c;
  }

  /** Test if the function has a value, but no derivative, at an end of its real domain. */
  private static boolean isEndOfDomain(Function function) {
    switch (function) {
      case ARCCOS:
      case ARCSEC:
      case ARCCOSH:
      case ARCSECH:
        return true;
      default:
        return false;
    }
  }

  /** <code>Log(Abs(x))</code> of a nonzero number, also beyond the double range. */
  private static double lnAbs(Apfloat x) {
    return log10Abs(x) * Math.log(10.0);
  }

  /**
   * The value of a function at real arguments, calculated with <code>precision</code> digits: for
   * a result which has more digits than its arguments, like the square root.
   *
   * @return <code>null</code> if it cannot be calculated here
   */
  public static Apfloat evaluate(Function function, Apfloat[] args, long precision) {
    try {
      final Apfloat x = withPrecision(args[0], precision);
      switch (function) {
        case POWER: {
          final Apfloat e = withPrecision(args[1], precision);
          if (e.isInteger() && e.scale() <= 18) {
            return ApfloatMath.pow(x, e.longValue());
          }
          return ApfloatMath.pow(x, e);
        }
        case EXP:
          return ApfloatMath.exp(x);
        case LOG:
          return ApfloatMath.log(x);
        case LOG_BASE:
          return ApfloatMath.log(withPrecision(args[1], precision), x);
        case SIN:
          return ApfloatMath.sin(x);
        case COS:
          return ApfloatMath.cos(x);
        case TAN:
          return ApfloatMath.tan(x);
        case COT:
          return ApfloatMath.inverseRoot(ApfloatMath.tan(x), 1);
        case SEC:
          return ApfloatMath.inverseRoot(ApfloatMath.cos(x), 1);
        case CSC:
          return ApfloatMath.inverseRoot(ApfloatMath.sin(x), 1);
        case ARCSIN:
          return ApfloatMath.asin(x);
        case ARCCOS:
          return ApfloatMath.acos(x);
        case ARCTAN:
          return ApfloatMath.atan(x);
        case ARCCOT:
          return ApfloatMath.atan(ApfloatMath.inverseRoot(x, 1));
        case ARCSEC:
          return ApfloatMath.acos(ApfloatMath.inverseRoot(x, 1));
        case ARCCSC:
          return ApfloatMath.asin(ApfloatMath.inverseRoot(x, 1));
        case SINH:
          return ApfloatMath.sinh(x);
        case COSH:
          return ApfloatMath.cosh(x);
        case TANH:
          return tanh(x);
        case COTH:
          return ApfloatMath.inverseRoot(tanh(x), 1);
        case SECH:
          return ApfloatMath.inverseRoot(ApfloatMath.cosh(x), 1);
        case CSCH:
          return ApfloatMath.inverseRoot(ApfloatMath.sinh(x), 1);
        case ARCSINH:
          return ApfloatMath.asinh(x);
        case ARCCOSH:
          return ApfloatMath.acosh(x);
        case ARCTANH:
          return ApfloatMath.atanh(x);
        case ARCCOTH:
          return ApfloatMath.atanh(ApfloatMath.inverseRoot(x, 1));
        case ARCSECH:
          return ApfloatMath.acosh(ApfloatMath.inverseRoot(x, 1));
        case ARCCSCH:
          return ApfloatMath.asinh(ApfloatMath.inverseRoot(x, 1));
        default:
          return null;
      }
    } catch (ArithmeticException | IllegalArgumentException | ApfloatRuntimeException e) {
      // also a complete loss of the digits of a large argument
      return null;
    }
  }

  /**
   * <code>Tanh(x)</code> with enough digits for the distance to <code>1</code>, which are about
   * <code>0.87*x</code>; from 10^9 on, where these are too many, with the ones of <code>x</code>.
   */
  private static Apfloat tanh(Apfloat x) {
    return x.scale() > MAX_TANH_SCALE ? ApfloatTrigMath.tanh(x, x.precision())
        : ApfloatMath.tanh(x);
  }

  /** <code>Tanh(z)</code>, see {@link #tanh(Apfloat)}. */
  static Apcomplex tanh(Apcomplex z) {
    return z.real().scale() > MAX_TANH_SCALE ? ApcomplexTrigMath.tanh(z, z.precision())
        : ApcomplexMath.tanh(z);
  }

  /** The largest scale of an argument at which the library calculates <code>Tanh</code>. */
  private static final long MAX_TANH_SCALE = 9L;

  /**
   * The value of a function at real arguments, which may be complex, as <code>ArcSin(2)</code> or
   * <code>Log(-1)</code>, calculated with <code>precision</code> digits.
   *
   * @return <code>null</code> if it cannot be calculated here
   */
  public static Apcomplex evaluateComplex(Function function, Apfloat[] args, long precision) {
    try {
      final Apfloat x = withPrecision(args[0], precision);
      switch (function) {
        case POWER:
          return ApcomplexMath.pow(x, withPrecision(args[1], precision));
        case LOG:
          return ApcomplexMath.log(x);
        case LOG_BASE:
          return ApcomplexMath.log(withPrecision(args[1], precision))
              .divide(ApcomplexMath.log(x));
        case ARCSIN:
          return ApcomplexMath.asin(x);
        case ARCCOS:
          return ApcomplexMath.acos(x);
        case ARCSEC:
          return ApcomplexMath.acos(ApfloatMath.inverseRoot(x, 1));
        case ARCCSC:
          return ApcomplexMath.asin(ApfloatMath.inverseRoot(x, 1));
        case ARCCOSH:
          return ApcomplexMath.acosh(x);
        case ARCTANH:
          return ApcomplexMath.atanh(x);
        case ARCCOTH:
          return ApcomplexMath.atanh(ApfloatMath.inverseRoot(x, 1));
        case ARCSECH:
          return ApcomplexMath.acosh(ApfloatMath.inverseRoot(x, 1));
        default:
          // real for every real argument
          return evaluate(function, args, precision);
      }
    } catch (ArithmeticException | IllegalArgumentException | ApfloatRuntimeException e) {
      return null;
    }
  }

  /**
   * A function of one real argument, calculated with a given number of digits, whose value may be
   * complex.
   */
  @FunctionalInterface
  public interface ArgumentFunction {
    /**
     * @param x the argument
     * @param precision the number of digits of the calculation
     * @return <code>null</code> if the function has no value at <code>x</code>
     */
    Apcomplex value(Apfloat x, long precision);
  }

  /** The steps of {@link #changeWithin(ArgumentFunction, Apfloat, Apfloat, double)}: 2^-40. */
  private static final long SHRINK_BITS = 40L;

  /**
   * The value of a function of one real argument <code>x</code>, and how much the function changes
   * within <code>delta</code> of <code>x</code>: the error of the value where the condition number
   * doesn't exist. For a zero argument, which has no relative error, <code>Sin(0``20)</code> is
   * <code>0``20</code> and <code>Cos(0``20)</code> is <code>1</code> with the precision
   * <code>40.301</code>, since the cosine changes by <code>(10^-20)^2/2</code> only. At an end of
   * the domain, <code>ArcCos(1.`20)</code> is <code>0``9.849</code>, since the arc cosine changes by
   * <code>Sqrt(2*10^-20)</code>.
   *
   * <p>
   * The change is the leading term <code>c*delta^p</code> of the function at <code>x</code>, also
   * where <code>delta</code> is not small: <code>Log(1.`3)</code> is <code>0``3</code>, not the
   * <code>0``3.0002</code> of <code>Log(1.001)</code>. The power <code>p</code> is read off the
   * changes within two much smaller steps.
   *
   * <p>
   * On each side the smaller change is taken: where the function is continuous they agree, and a
   * branch cut jumps on one side only. A side where the function has no real value, as above
   * <code>1</code> for the arc cosine, is left out, unless the value at <code>x</code> is complex
   * too.
   *
   * @param function a function of one argument
   * @param x the argument
   * @param delta the absolute error of the argument, not zero
   * @param digits the accuracy of the argument, which decides the working precision
   * @return <code>{value, change}</code>, or <code>null</code> if the function has no real value at
   *         <code>x</code> or on either side of it
   */
  public static Apfloat[] changeWithin(Function function, Apfloat x, Apfloat delta,
      double digits) {
    final Apcomplex[] change =
        changeWithin((t, precision) -> realValue(function, t, precision), x, delta, digits);
    if (change == null || change[0].imag().signum() != 0) {
      return null;
    }
    return new Apfloat[] {change[0].real(), change[1].real()};
  }

  /**
   * The value of a function of one real argument, which may be complex, and how much it changes
   * within <code>delta</code> of <code>x</code>, see
   * {@link #changeWithin(Function, Apfloat, Apfloat, double)}. The change of a complex value is
   * the absolute value of the difference.
   *
   * @return <code>{value, change}</code>, or <code>null</code> if the function has no value at
   *         <code>x</code> or on either side of it
   */
  public static Apcomplex[] changeWithin(ArgumentFunction function, Apfloat x, Apfloat delta,
      double digits) {
    // enough digits for a change of second order within the small steps
    final long precision =
        (long) Math.ceil(2.0 * (Math.max(digits, 1.0) + SHRINK_BITS * Math.log10(2.0))) + 20L;
    final Apfloat argument = withPrecision(x, precision);
    Apcomplex value = function.value(argument, precision);
    if (value == null && argument.signum() == 0) {
      value = valueNextToZero(function, precision);
    }
    if (value == null) {
      return null;
    }
    final boolean complex = value.imag().signum() != 0;
    final Apfloat d = delta.precision(precision);
    final Apfloat whole = change(function, argument, value, d, precision, complex);
    if (whole == null || whole.signum() == 0) {
      return null;
    }
    final Apfloat two = new Apfloat(2, precision);
    final Apfloat step = d.multiply(ApfloatMath.pow(two, -SHRINK_BITS));
    final Apfloat small = change(function, argument, value, step, precision, complex);
    final Apfloat smaller =
        change(function, argument, value, step.divide(two), precision, complex);
    if (small == null || smaller == null || small.signum() == 0 || smaller.signum() == 0) {
      return new Apcomplex[] {value, whole};
    }
    double power = Math.log(small.divide(smaller).doubleValue()) / Math.log(2.0);
    final double twice = 2.0 * power;
    if (Math.abs(twice - Math.rint(twice)) < 0.01) {
      // a power like 1, 2 or 1/2 is taken as exact
      power = Math.rint(twice) / 2.0;
    }
    // the leading term at the size of delta
    final Apfloat factor = ApfloatMath.pow(two, new Apfloat(SHRINK_BITS * power, precision));
    return new Apcomplex[] {value, small.multiply(factor)};
  }

  /**
   * The value at <code>0</code>, which has infinite precision, to which a transcendental value like
   * <code>ArcCosh(0)</code> cannot be calculated: the value next to it, far within the digits of
   * the calculation. A function which is infinite at <code>0</code>, like <code>ArcSech</code>,
   * changes there by far more than the digits, and has no value.
   */
  private static Apcomplex valueNextToZero(ArgumentFunction function, long precision) {
    final Apfloat next = ApfloatMath.scale(new Apfloat(1L, precision), -2L * precision);
    final Apcomplex value = function.value(next, precision);
    final Apcomplex further = function.value(next.multiply(new Apfloat(10L, precision)), precision);
    if (value == null || further == null) {
      return null;
    }
    final Apfloat change = ApcomplexMath.abs(further.subtract(value));
    final Apfloat size = ApcomplexMath.abs(value);
    final double limit =
        -precision / 2.0 + (size.signum() == 0 ? 0.0 : Math.max(0.0, log10Abs(size)));
    return change.signum() == 0 || log10Abs(change) <= limit ? value : null;
  }

  /**
   * The smaller change of the two sides <code>x+step</code> and <code>x-step</code>, or
   * <code>null</code> if the function has no value on either side.
   *
   * @param complex <code>true</code> if a side with a complex value counts
   */
  private static Apfloat change(ArgumentFunction function, Apfloat x, Apcomplex value,
      Apfloat step, long precision, boolean complex) {
    Apfloat change = null;
    for (Apfloat side : new Apfloat[] {x.add(step), x.subtract(step)}) {
      final Apcomplex other = function.value(side, precision);
      if (other == null || (!complex && other.imag().signum() != 0)) {
        continue;
      }
      final Apfloat difference = ApcomplexMath.abs(other.subtract(value));
      if (change == null || difference.compareTo(change) < 0) {
        change = difference;
      }
    }
    return change;
  }

  /** A value of Sin or Cos this close to 0 or to +-1 has no condition number in double. */
  private static final double SIN_COS_DEGENERATE = 1.0e-6;

  /** The most digits {@link #sinCosWithError} calculates with. */
  private static final double MAX_SIN_COS_DIGITS = 5000.0;

  /**
   * The value of <code>Sin(x)</code>, <code>Cos(x)</code>, <code>Csc(x)</code> or
   * <code>Sec(x)</code> next to a zero or an extremum (only an extremum for the reciprocals), with the
   * error which the relative error <code>10^-precision</code> of <code>x</code> makes in it. Next to
   * a zero the value has fewer correct digits than <code>x</code>, next to an extremum the first
   * order error <code>Abs(D(f,x))*delta</code> vanishes. Value and derivative are calculated with
   * the digits the second order error <code>delta^2/2</code> needs, and the error is the larger of
   * both orders: <code>Cos(3.1415926535897932385`20)</code> has precision <code>39.3</code>, and
   * <code>Sin(3.1415926535897932385`20)</code> is a zero of accuracy <code>19.5</code>.
   *
   * @param function {@link Function#SIN}, {@link Function#COS}, {@link Function#CSC} or
   *        {@link Function#SEC}
   * @param x the argument, not zero
   * @param precision the precision of <code>x</code>
   * @param value the value calculated with the digits of <code>x</code>
   * @return <code>{value, error}</code>, or <code>null</code> if the value is neither next to a zero
   *         nor next to an extremum, or needs too many digits
   */
  public static Apfloat[] sinCosWithError(Function function, Apfloat x, double precision,
      Apfloat value) {
    final boolean reciprocal = function == Function.CSC || function == Function.SEC;
    if ((function != Function.SIN && function != Function.COS && !reciprocal) || x.signum() == 0
        || !Double.isFinite(precision) || precision < 1.0 || value.signum() == 0) {
      return null;
    }
    final boolean sine = function == Function.SIN || function == Function.CSC;
    // the value of Sin or Cos
    final double f = reciprocal ? 1.0 / Math.abs(value.doubleValue())
        : Math.abs(value.doubleValue());
    if (f < 1.0 - SIN_COS_DEGENERATE && (reciprocal || f > SIN_COS_DEGENERATE)) {
      return null;
    }
    final double size = log10Abs(x);
    final double accuracy = precision - size;
    final double digits = Math.max(size, 0.0) + 2.0 * Math.max(accuracy, 1.0) + 15.0;
    if (digits > MAX_SIN_COS_DIGITS) {
      return null;
    }
    final long working = (long) Math.ceil(digits);
    final Apfloat argument = x.precision(working);
    final Apfloat base = sine ? ApfloatMath.sin(argument) : ApfloatMath.cos(argument);
    Apfloat slope = sine ? ApfloatMath.cos(argument) : ApfloatMath.sin(argument);
    final Apfloat delta = ApfloatMath.abs(x).precision(working)
        .multiply(tenToTheMinus(precision, working));
    Apfloat second = delta.multiply(delta).divide(new Apfloat(2L, working));
    Apfloat exact = base;
    if (reciprocal) {
      // D(1/f) = -D(f)/f^2, and D(1/f,{x,2}) = 1/f at an extremum of f
      exact = new Apfloat(1L, working).divide(base);
      slope = slope.divide(base.multiply(base));
      second = second.divide(ApfloatMath.abs(base));
    }
    final Apfloat first = ApfloatMath.abs(slope).multiply(delta);
    return new Apfloat[] {exact, first.compareTo(second) >= 0 ? first : second};
  }

  /**
   * The value of a function of one argument, or <code>null</code> if it isn't a real number: the
   * functions of {@link #evaluate(Function, Apfloat[], long)} throw for a complex value.
   */
  private static Apfloat realValue(Function function, Apfloat x, long precision) {
    return evaluate(function, new Apfloat[] {x}, precision);
  }

  /** <code>x</code> with <code>precision</code> digits; a zero keeps its infinite precision. */
  private static Apfloat withPrecision(Apfloat x, long precision) {
    return x.signum() == 0 ? x : x.precision(precision);
  }

  /**
   * <code>10^-exponent</code> for a real exponent, also beyond the range of a double value.
   *
   * @param exponent a finite number
   * @param precision the precision of the result
   */
  public static Apfloat tenToTheMinus(double exponent, long precision) {
    final double whole = Math.floor(exponent);
    final Apfloat fraction = new Apfloat(Math.pow(10.0, whole - exponent), precision);
    return ApfloatMath.scale(fraction, -(long) whole);
  }

  /**
   * The largest <code>Log10(Abs(x))</code> at which the leading term of the change is read off
   * within small absolute steps.
   */
  private static final double MAX_LEADING_DIGITS = 1000.0;

  /**
   * How much a function of several arguments changes within the errors of its arguments: the
   * change within the error of each argument of a precision of its own, the other arguments held
   * fixed, added up. <code>Log(2, 1.`20)</code> is <code>0``19.84</code>, since <code>Log(2, x)</code>
   * changes by <code>10^-20/Log(2)</code> at <code>x=1</code>, and <code>Log(b, 1)</code> not at all.
   *
   * @return <code>null</code> if no argument changes the function
   */
  public static Apfloat changeWithinArguments(final Function function, final Apfloat[] args,
      final double[] precisions) {
    Apfloat total = null;
    for (int k = 0; k < args.length; k++) {
      if (Double.isInfinite(precisions[k])) {
        continue;
      }
      final int position = k;
      final ArgumentFunction partial = (t, precision) -> {
        final Apfloat[] values = new Apfloat[args.length];
        for (int i = 0; i < values.length; i++) {
          values[i] = i == position ? t : args[i];
        }
        return evaluate(function, values, precision);
      };
      final Apfloat x = args[k];
      // the precision of a zero of a given accuracy is the negated accuracy
      final double accuracy = x.signum() == 0 ? -precisions[k]
          : precisions[k] - log10Abs(x);
      final Apcomplex[] change = leadingChange(partial, x, accuracy);
      if (change == null) {
        // the function doesn't change with this argument, like x^0 with x
        continue;
      }
      final Apfloat size = ApcomplexMath.abs(change[1]);
      total = total == null ? size : total.add(size);
    }
    return total == null || total.signum() == 0 ? null : total;
  }

  /**
   * The value of a function at <code>x</code> and how much it changes within the error
   * <code>10^-accuracy</code> of <code>x</code>: the leading term <code>c*delta^p</code>. Below
   * the accuracy <code>1</code> the error is too wide to calculate the function within; the
   * leading term is read off at two small errors and taken to the error of <code>x</code>.
   *
   * @return <code>{value, change}</code>, or <code>null</code> if the change cannot be calculated
   */
  public static Apcomplex[] leadingChange(final ArgumentFunction function,
      final Apfloat x, final double accuracy) {
    if (accuracy >= 1.0) {
      return changeWithin(function, x,
          tenToTheMinus(accuracy, 20L), accuracy);
    }
    final double size = x.signum() == 0 ? 0.0 : Math.max(0.0, log10Abs(x));
    if (size > MAX_LEADING_DIGITS) {
      // the small steps next to a huge argument would need as many digits as the argument has
      return null;
    }
    final double reference = 20.0 + size;
    final Apcomplex[] near = changeWithin(function, x,
        tenToTheMinus(reference, 20L), reference);
    final Apcomplex[] nearer = changeWithin(function, x,
        tenToTheMinus(reference + 1.0, 20L), reference + 1.0);
    if (near == null || nearer == null || ApcomplexMath.abs(near[1]).signum() == 0
        || ApcomplexMath.abs(nearer[1]).signum() == 0) {
      return null;
    }
    final double nearLog10 = log10Abs(ApcomplexMath.abs(near[1]));
    double power = nearLog10 - log10Abs(ApcomplexMath.abs(nearer[1]));
    final double twice = 2.0 * power;
    if (Math.abs(twice - Math.rint(twice)) < 0.01) {
      // a power like 1, 2 or 1/2 is taken as exact
      power = Math.rint(twice) / 2.0;
    }
    if (!(power > 0.0)) {
      return null;
    }
    final double errorLog10 = nearLog10 + power * (reference - accuracy);
    return new Apcomplex[] {near[0], tenToTheMinus(-errorLog10, 20L)};
  }

  /** The real values of a function of one argument. */
  public static ArgumentFunction realFunction(final Function function) {
    return (t, precision) -> evaluate(function, new Apfloat[] {t}, precision);
  }

  /** <code>Log10(Abs(z))</code> of a nonzero number. */
  public static double log10Abs(final Apcomplex z) {
    if (z.imag().signum() == 0) {
      return log10Abs(z.real());
    }
    if (z.real().signum() == 0) {
      return log10Abs(z.imag());
    }
    final double re = log10Abs(z.real());
    final double im = log10Abs(z.imag());
    final double larger = Math.max(re, im);
    // Log10(Sqrt(re^2+im^2)) relative to the larger part, also beyond the double range
    return larger + 0.5 * Math.log10(
        Math.pow(10.0, 2.0 * (re - larger)) + Math.pow(10.0, 2.0 * (im - larger)));
  }
}
