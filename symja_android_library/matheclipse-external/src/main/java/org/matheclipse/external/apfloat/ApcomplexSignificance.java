package org.matheclipse.external.apfloat;

import java.util.function.LongFunction;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.matheclipse.external.apfloat.ApfloatSignificance.Function;

/**
 * Significance arithmetic for complex numbers: the real and the imaginary part of a number have an
 * absolute error of their own, and an operation carries both of them, to first order, to the parts
 * of its result.
 *
 * <p>
 * The errors are given as decimal accuracies <code>a</code>, for the absolute error
 * <code>10^-a</code>; an exact part has the accuracy <code>Infinity</code>.
 */
public final class ApcomplexSignificance {

  private static final double LOG10_2 = Math.log10(2.0);

  /** The digits of a derivative, of which only the size is needed. */
  private static final long DERIVATIVE_DIGITS = 30L;

  /** A part of a derivative this many digits below the other one is a rounding error, and zero. */
  private static final double NEGLIGIBLE_DIGITS = 25.0;

  /** The decimal precision of a machine number. */
  private static final double MACHINE_DIGITS = 53.0 * LOG10_2;

  private ApcomplexSignificance() {}

  /** The error of a part is at most this many digits larger than the one of the whole number. */
  private static final double GUARD_DIGITS = 1.0;

  /**
   * The accuracies of the real and the imaginary part of a number.
   *
   * <p>
   * The errors of the parts are bounds, and a product adds the ones of both parts to each part:
   * after <code>n</code> multiplications by <code>3/5+4/5*I</code> they are <code>1.4^n</code>
   * times as large, although a multiplication only turns the number. The absolute error of the
   * number in the complex plane only adds up, so it is carried along as the accuracy
   * <code>norm</code>, and the error of a part isn't taken larger than it, with a digit to spare.
   *
   * @param norm the accuracy of the number in the complex plane, at least {@link #total()}
   */
  public record Accuracy(double re, double im, double norm) {

    /** Both parts are exact. */
    public static final Accuracy EXACT =
        new Accuracy(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

    public Accuracy {
      norm = Math.max(norm, quadrature(re, im));
      re = Math.max(re, norm - GUARD_DIGITS);
      im = Math.max(im, norm - GUARD_DIGITS);
    }

    public Accuracy(double re, double im) {
      this(re, im, Double.NEGATIVE_INFINITY);
    }

    private static double quadrature(double re, double im) {
      return 0.5 * ApfloatSignificance.sumAccuracy(2.0 * re, 2.0 * im);
    }

    /** A real number of the given accuracy. */
    public static Accuracy ofReal(double accuracy) {
      return new Accuracy(accuracy, Double.POSITIVE_INFINITY);
    }

    /**
     * The accuracies of the parts of <code>z</code>, if the number has the accuracy
     * <code>total</code>: the same one for both parts; a part which is zero is exact.
     */
    public static Accuracy shared(Apcomplex z, double total) {
      final boolean re = z.real().signum() != 0;
      final boolean im = z.imag().signum() != 0;
      if (re && im) {
        final double part = total + LOG10_2 / 2.0;
        return new Accuracy(part, part);
      }
      return im ? new Accuracy(Double.POSITIVE_INFINITY, total) : ofReal(total);
    }

    /** The accuracy of the number: the errors of the parts add in quadrature. */
    public double total() {
      return quadrature(re, im);
    }

    public boolean isExact() {
      return Double.isInfinite(re) && re > 0 && Double.isInfinite(im) && im > 0;
    }

    /** The lower accuracies of both. */
    public Accuracy min(Accuracy that) {
      return new Accuracy(Math.min(re, that.re), Math.min(im, that.im),
          Math.min(norm, that.norm));
    }

    /** The accuracies after a multiplication by <code>10^digits</code>. */
    private Accuracy scaled(double digits) {
      return new Accuracy(re - digits, im - digits, norm - digits);
    }
  }

  /**
   * A complex number <code>(re+im*I)*10^shift</code> of machine numbers, which only weigh the
   * errors, with the accuracies of <code>re+im*I</code>.
   */
  private static final class Estimate {
    final double re;
    final double im;
    final double shift;
    final Accuracy accuracy;

    private Estimate(double re, double im, double shift, Accuracy accuracy) {
      this.re = re;
      this.im = im;
      this.shift = shift;
      this.accuracy = accuracy;
    }

    static Estimate of(Apcomplex z, Accuracy accuracy) {
      if (z.real().signum() == 0 && z.imag().signum() == 0) {
        return new Estimate(0.0, 0.0, 0.0, accuracy);
      }
      final long scale = z.real().signum() == 0 ? z.imag().scale()
          : z.imag().signum() == 0 ? z.real().scale()
              : Math.max(z.real().scale(), z.imag().scale());
      return new Estimate(mantissa(z.real(), scale), mantissa(z.imag(), scale), scale,
          accuracy.scaled(-scale));
    }

    private static double mantissa(Apfloat x, long scale) {
      return x.signum() == 0 ? 0.0 : ApfloatMath.scale(x, -scale).doubleValue();
    }

    /** This number with a larger part between 1 and 10. */
    private Estimate normalized() {
      final double larger = Math.max(Math.abs(re), Math.abs(im));
      if (larger == 0.0 || (larger > 1.0e-50 && larger < 1.0e50)) {
        return this;
      }
      final int digits = (int) Math.floor(Math.log10(larger));
      final double factor = Math.pow(10.0, -digits);
      return new Estimate(re * factor, im * factor, shift + digits, accuracy.scaled(-digits));
    }

    /** The size of the real part, see {@link #weight(double, double)}. */
    private double weightRe() {
      return weight(log10(re), accuracy.re);
    }

    private double weightIm() {
      return weight(log10(im), accuracy.im);
    }

    /** The size of the number. */
    private double weightNorm() {
      return weight(log10(Math.hypot(re, im)), accuracy.norm);
    }

    Estimate multiply(Estimate that) {
      final double a = re;
      final double b = im;
      final double c = that.re;
      final double d = that.im;
      final Accuracy p = accuracy;
      final Accuracy q = that.accuracy;
      return new Estimate(a * c - b * d, a * d + b * c, shift + that.shift, new Accuracy( //
          sum(p.re - that.weightRe(), q.re - weightRe(), p.im - that.weightIm(),
              q.im - weightIm()),
          sum(p.re - that.weightIm(), q.im - weightRe(), p.im - that.weightRe(),
              q.re - weightIm()),
          sum(p.norm - that.weightNorm(), q.norm - weightNorm()))).normalized();
    }

    /** The square as <code>(a+b)*(a-b) + 2*a*b*I</code>. */
    Estimate square() {
      final double a = re;
      final double b = im;
      final double both = sum(accuracy.re, accuracy.im);
      return new Estimate((a + b) * (a - b), 2.0 * a * b, 2.0 * shift, new Accuracy( //
          sum(both - weight(log10(a - b), both), both - weight(log10(a + b), both)),
          sum(accuracy.re - weightIm(), accuracy.im - weightRe()) - LOG10_2,
          accuracy.norm - weightNorm() - LOG10_2)).normalized();
    }

    /** The accuracy of <code>a^2+b^2</code>. */
    private double normAccuracy() {
      return sum(accuracy.re - weightRe(), accuracy.im - weightIm()) - LOG10_2;
    }

    /** The reciprocal as <code>(a-b*I)/(a^2+b^2)</code>. */
    Estimate reciprocal() {
      final double a = re;
      final double b = im;
      if (b == 0.0 && Double.isInfinite(accuracy.im)) {
        // a real number: 1/a has the relative error of a
        return new Estimate(1.0 / a, 0.0, -shift, Accuracy.ofReal(accuracy.re + 2.0 * log10(a)))
            .normalized();
      }
      if (a == 0.0 && Double.isInfinite(accuracy.re)) {
        return new Estimate(0.0, -1.0 / b, -shift,
            new Accuracy(Double.POSITIVE_INFINITY, accuracy.im + 2.0 * log10(b))).normalized();
      }
      final double norm = a * a + b * b;
      final double lg = log10(norm);
      final double normAccuracy = normAccuracy();
      return new Estimate(a / norm, -b / norm, -shift, new Accuracy( //
          sum(accuracy.re + lg, normAccuracy - weightRe() + 2.0 * lg),
          sum(accuracy.im + lg, normAccuracy - weightIm() + 2.0 * lg), accuracy.norm + lg))
              .normalized();
    }

    /** A positive power by squaring and multiplying, from the leading bit of the exponent. */
    Estimate power(long n) {
      Estimate result = this;
      for (int bit = 62 - Long.numberOfLeadingZeros(n); bit >= 0; bit--) {
        result = result.square();
        if ((n >> bit & 1L) == 1L) {
          result = result.multiply(this);
        }
      }
      return result;
    }

    /**
     * The square root of <code>a+b*I</code> from <code>t = Sqrt((Abs(a)+Abs(z))/2)</code> and
     * <code>b/(2*t)</code>.
     */
    Estimate sqrt() {
      final double norm = re * re + im * im;
      final double abs = Math.sqrt(norm);
      final double absAccuracy = normAccuracy() + LOG10_2 + log10(abs);
      final double t = Math.sqrt((Math.abs(re) + abs) / 2.0);
      final double tAccuracy = sum(accuracy.re, absAccuracy) + 2.0 * LOG10_2 + log10(t);
      final double other = im / (2.0 * t);
      final double otherAccuracy = sum(accuracy.im + log10(2.0 * t),
          tAccuracy + log10(2.0 * t) + log10(t) - log10(im));
      final double wholeAccuracy = accuracy.norm + LOG10_2 + 0.5 * log10(abs);
      final boolean right = re >= 0.0;
      // the factor Sqrt(10^shift) of an odd shift is no change of the weights
      return new Estimate(right ? t : Math.abs(other), right ? other : Math.copySign(t, im),
          shift / 2.0, right ? new Accuracy(tAccuracy, otherAccuracy, wholeAccuracy)
              : new Accuracy(otherAccuracy, tAccuracy, wholeAccuracy));
    }

    /** The accuracies of the parts of the number itself. */
    Accuracy result() {
      return accuracy.scaled(shift);
    }
  }

  /** The accuracy of a sum of errors given by their accuracies. */
  private static double sum(double... accuracies) {
    return ApfloatSignificance.sumAccuracy(accuracies);
  }

  /** <code>Log10(Abs(x))</code>; the term of an error with the weight <code>0</code> vanishes. */
  private static double log10(double x) {
    return x == 0.0 ? Double.NEGATIVE_INFINITY : Math.log10(Math.abs(x));
  }

  private static double log10(Apfloat x) {
    return x.signum() == 0 ? Double.NEGATIVE_INFINITY : ApfloatSignificance.log10Abs(x);
  }

  /**
   * The size of a number of the given accuracy as the weight of an error: a number below its own
   * error is a zero, which can be as large as that error.
   *
   * @param log10 <code>Log10(Abs(x))</code>
   */
  private static double weight(double log10, double accuracy) {
    return Math.max(log10, -accuracy);
  }

  /** The accuracies of <code>z+w</code> and <code>z-w</code>. */
  public static Accuracy sum(Accuracy z, Accuracy w) {
    return new Accuracy(sum(z.re, w.re), sum(z.im, w.im), sum(z.norm, w.norm));
  }

  /** The accuracies of <code>z*w</code>. */
  public static Accuracy product(Apcomplex z, Accuracy accuracyZ, Apcomplex w,
      Accuracy accuracyW) {
    return Estimate.of(z, accuracyZ).multiply(Estimate.of(w, accuracyW)).result();
  }

  /** The accuracies of <code>z/w</code>, the product with the reciprocal of <code>w</code>. */
  public static Accuracy quotient(Apcomplex z, Accuracy accuracyZ, Apcomplex w,
      Accuracy accuracyW) {
    return Estimate.of(z, accuracyZ).multiply(Estimate.of(w, accuracyW).reciprocal()).result();
  }

  /** The phase of a larger power is beyond the digits of the machine numbers of an estimate. */
  private static final long MAX_ESTIMATED_POWER = 1L << 40;

  /** The accuracies of <code>z^n</code> for an integer <code>n</code> other than zero. */
  public static Accuracy integerPower(Apcomplex z, Accuracy accuracy, long n) {
    if (Math.abs(n) > MAX_ESTIMATED_POWER) {
      final double size = ApfloatSignificance.log10Abs(z);
      final double norm = accuracy.norm + size - log10((double) n) - n * size;
      return new Accuracy(norm, norm);
    }
    final Estimate power = Estimate.of(z, accuracy).power(Math.abs(n));
    return (n < 0 ? power.reciprocal() : power).result();
  }

  /**
   * The accuracies of <code>z^(twice/2)</code> for an odd <code>twice</code>: an integer power
   * times the square root.
   */
  public static Accuracy halfIntegerPower(Apcomplex z, Accuracy accuracy, long twice) {
    final Estimate base = Estimate.of(z, accuracy);
    final long n = Math.abs(twice);
    Estimate power = base.sqrt();
    if (n > 1) {
      power = base.power(n / 2).multiply(power);
    }
    return (twice < 0 ? power.reciprocal() : power).result();
  }

  /**
   * The accuracies of <code>value = z^e</code>: for an exact integer or half-integer
   * <code>e</code> of the products, for another exact real <code>e</code> from the derivative
   * <code>e*z^e/z</code>, and else as <code>Exp(e*Log(z))</code>.
   */
  public static Accuracy power(Apcomplex z, Accuracy accuracyZ, Apcomplex e, Accuracy accuracyE,
      Apcomplex value) {
    if (accuracyE.isExact() && e.imag().signum() == 0) {
      final Apfloat twice = e.real().multiply(new Apfloat(2L));
      if (twice.isInteger() && twice.scale() <= 18) {
        final long n = twice.longValue();
        return (n & 1L) == 0L ? integerPower(z, accuracyZ, n / 2)
            : halfIntegerPower(z, accuracyZ, n);
      }
      // the second derivative e*(e-1)*z^e/z^2
      final Apcomplex slope = value.multiply(e).divide(z);
      return derivative(slope, log10Abs(slope.multiply(e.subtract(new Apfloat(1L))).divide(z)),
          accuracyZ);
    }
    final Apcomplex logarithm = ApcomplexMath.log(digits(z));
    // Exp(w) of w = e*Log(z) is its own second derivative
    return derivative(value, log10Abs(value),
        product(e, accuracyE, logarithm, logarithm(z, accuracyZ)));
  }

  /**
   * The accuracies of the value of an analytic function with the derivative <code>a+b*I</code>:
   * the error <code>Abs(a)*ex+Abs(b)*ey</code> of the real part, and
   * <code>Abs(b)*ex+Abs(a)*ey</code> of the imaginary part.
   */
  public static Accuracy derivative(Apcomplex derivative, Accuracy accuracy) {
    return derivative(derivative, Double.NEGATIVE_INFINITY, accuracy);
  }

  /**
   * The accuracies of the value of an analytic function with the derivative <code>a+b*I</code> and
   * a second derivative of the size <code>10^log10Second</code>, see
   * {@link #derivative(Apcomplex, Accuracy)}. The second order error
   * <code>Abs(D(f,{z,2}))*h^2/2</code> of the error <code>h</code> of the whole number bounds the
   * error of both parts from below: a part whose first order error vanishes is not exact, as the imaginary part
   * <code>Sin(Pi*w)</code> of <code>(-1)^w</code> at <code>w=0.5`20</code>.
   */
  public static Accuracy derivative(Apcomplex derivative, double log10Second, Accuracy accuracy) {
    final Accuracy first = derivativeFirstOrder(derivative, accuracy);
    if (Double.isInfinite(log10Second) || Double.isNaN(log10Second)
        || Double.isInfinite(accuracy.norm)) {
      return first;
    }
    // the larger of both orders, as for the real functions
    final double second = 2.0 * accuracy.norm - log10Second + LOG10_2;
    return new Accuracy(Math.min(first.re, second), Math.min(first.im, second),
        Math.min(first.norm, second));
  }

  private static Accuracy derivativeFirstOrder(Apcomplex derivative, Accuracy accuracy) {
    double a = log10(derivative.real());
    double b = log10(derivative.imag());
    if (a < b - NEGLIGIBLE_DIGITS) {
      a = Double.NEGATIVE_INFINITY;
    } else if (b < a - NEGLIGIBLE_DIGITS) {
      b = Double.NEGATIVE_INFINITY;
    }
    return new Accuracy(sum(accuracy.re - a, accuracy.im - b),
        sum(accuracy.re - b, accuracy.im - a),
        accuracy.norm - ApfloatSignificance.log10Abs(derivative));
  }

  /** The accuracies of <code>Log(z)</code>: the relative error of <code>z</code>, shared equally. */
  public static Accuracy logarithm(Apcomplex z, Accuracy accuracy) {
    if (z.imag().signum() == 0 && Double.isInfinite(accuracy.im)) {
      final Accuracy real = Accuracy.ofReal(accuracy.re + log10(z.real()));
      return z.real().signum() < 0 ? constantPart(real) : real;
    }
    final double part =
        accuracy.total() + ApfloatSignificance.log10Abs(z) + LOG10_2 / 2.0;
    return new Accuracy(part, part, accuracy.norm + ApfloatSignificance.log10Abs(z));
  }

  /**
   * The accuracies of a value of which one part doesn't depend on the argument, like
   * <code>Pi</code> in <code>Log(-2.5`20)</code>: that part is calculated to the digits of a
   * machine number more than the other one.
   */
  private static Accuracy constantPart(Accuracy accuracy) {
    final double digits = MACHINE_DIGITS + LOG10_2;
    return new Accuracy(Math.min(accuracy.re, accuracy.im + digits),
        Math.min(accuracy.im, accuracy.re + digits), accuracy.norm);
  }

  /** The most digits which {@link #withDigits} adds to a calculation. */
  private static final double MAX_ADDED_DIGITS = 2000.0;

  /** The digits which {@link #withDigits} calculates beyond the needed ones, at first. */
  private static final long EVALUATION_GUARD_DIGITS = 10L;

  /** A function value with the accuracies of its parts. */
  public record Value(Apcomplex value, Accuracy accuracy) {
  }

  /**
   * The value <code>value</code>, which was calculated with <code>digits</code> digits, with the
   * digits its accuracies stand for. The digits are the ones of the larger part, and the smaller
   * one has fewer correct digits: the imaginary part of <code>Cos(10^(-8)+10^(-7)*I)</code>
   * is the difference of two exponentials next to <code>1</code>. The value is calculated again
   * with more digits, until two calculations show that the digits which are known are right.
   *
   * @param evaluate calculates the value with a number of digits
   */
  public static Value withDigits(Apcomplex value, Accuracy accuracy, long digits,
      LongFunction<Apcomplex> evaluate) {
    if (value.real().signum() == 0 && value.imag().signum() == 0) {
      return new Value(value, accuracy);
    }
    final double size = ApfloatSignificance.log10Abs(value);
    final double needed = Math.max(Double.isInfinite(accuracy.re) ? 0.0 : accuracy.re + size,
        Double.isInfinite(accuracy.im) ? 0.0 : accuracy.im + size);
    Apcomplex previous = value;
    long previousDigits = digits;
    long added = EVALUATION_GUARD_DIGITS;
    while (Math.max(needed, digits) + added <= digits + MAX_ADDED_DIGITS) {
      final long nextDigits = (long) Math.ceil(Math.max(needed, digits)) + added;
      final Apcomplex next;
      try {
        next = evaluate.apply(nextDigits);
      } catch (ArithmeticException | IllegalArgumentException | ApfloatRuntimeException e) {
        break;
      }
      if (next == null) {
        break;
      }
      final long gained = nextDigits - previousDigits;
      if (isKnown(previous.real(), next.real(), accuracy.re, gained)
          && isKnown(previous.imag(), next.imag(), accuracy.im, gained)) {
        final double rounding = size - nextDigits + ROUNDING_DIGITS;
        return new Value(new Apcomplex(withoutRounding(next.real(), accuracy.re, rounding),
            withoutRounding(next.imag(), accuracy.im, rounding)), accuracy);
      }
      previous = next;
      previousDigits = nextDigits;
      added *= 3L;
    }
    // the digits of the last calculation
    return new Value(previous,
        accuracy.min(new Accuracy(previousDigits - size, previousDigits - size)));
  }

  /** The last digits of a calculation, which can be wrong. */
  private static final double ROUNDING_DIGITS = 5.0;

  /** A part without an error, of which a calculation only has rounding errors, is zero. */
  private static Apfloat withoutRounding(Apfloat part, double accuracy, double log10Rounding) {
    return Double.isInfinite(accuracy) && log10(part) < log10Rounding ? Apfloat.ZERO : part;
  }

  /**
   * Test if <code>next</code>, a part which was calculated with <code>gained</code> digits more
   * than <code>previous</code>, is right to the accuracy <code>accuracy</code>: the difference is
   * the error of <code>previous</code>, and the one of <code>next</code> is smaller by the digits
   * gained. If no digit of <code>previous</code> is right, this says nothing about
   * <code>next</code>.
   */
  private static boolean isKnown(Apfloat previous, Apfloat next, double accuracy, long gained) {
    if (Double.isInfinite(accuracy) && accuracy > 0) {
      return true;
    }
    final Apfloat difference = next.subtract(previous);
    if (difference.signum() == 0) {
      return true;
    }
    final double error = ApfloatSignificance.log10Abs(difference);
    if (error <= -accuracy) {
      return true;
    }
    return error < log10(next) - 1.0 && error - gained <= -accuracy - 2.0;
  }

  /**
   * The parts of <code>z</code> with the digits they are known to: a part below its error is
   * <code>0</code>, and a part of infinite accuracy keeps all its digits.
   */
  public static Apcomplex knownDigits(Apcomplex z, Accuracy accuracy) {
    return new Apcomplex(knownDigits(z.real(), accuracy.re), knownDigits(z.imag(), accuracy.im));
  }

  private static Apfloat knownDigits(Apfloat part, double accuracy) {
    return Double.isInfinite(accuracy) ? part : ApfloatAccuracy.knownPart(part, accuracy);
  }

  /**
   * The parts of <code>z</code> with the digits the number is known to as a whole, and two more: a
   * chain of products of numbers rounded to the digits of {@link #knownDigits(Apcomplex, Accuracy)}
   * adds up errors which its accuracy doesn't know of.
   *
   * @return <code>null</code> if these are the digits of the known parts
   */
  public static Apcomplex calculationDigits(Apcomplex z, Accuracy accuracy) {
    final Apfloat re = calculationDigits(z.real(), accuracy.re, accuracy.norm);
    final Apfloat im = calculationDigits(z.imag(), accuracy.im, accuracy.norm);
    final Apcomplex known = knownDigits(z, accuracy);
    return known.real().equals(re) && known.imag().equals(im) ? null : new Apcomplex(re, im);
  }

  private static Apfloat calculationDigits(Apfloat part, double accuracy, double norm) {
    if (part.signum() == 0 || Double.isInfinite(accuracy)) {
      return part;
    }
    final Apfloat known =
        ApfloatAccuracy.knownPart(part, Math.max(accuracy, norm) + 2.0);
    return known.signum() != 0 && known.precision() > part.precision() ? part : known;
  }

  /** The stored digits of <code>z</code> as a number of <code>digits</code> digits. */
  public static Apcomplex extended(Apcomplex z, long digits) {
    return new Apcomplex(extended(z.real(), digits), extended(z.imag(), digits));
  }

  private static Apfloat extended(Apfloat x, long digits) {
    return x.signum() == 0 ? x : x.precision(digits);
  }

  /**
   * The value of an elementary function, calculated with <code>digits</code> digits.
   *
   * @return <code>null</code> for another function
   */
  public static Apcomplex evaluate(Function function, Apcomplex number, long digits) {
    // the digits in front of the decimal point are none of the phase of a periodic function
    final Apcomplex z =
        extended(number, digits + Math.min(1000L, Math.max(0L, number.scale())));
    switch (function) {
      case EXP:
        return ApcomplexMath.exp(z);
      case LOG:
        return ApcomplexMath.log(z);
      case SIN:
        return ApcomplexMath.sin(z);
      case COS:
        return ApcomplexMath.cos(z);
      case TAN:
        return ApcomplexMath.tan(z);
      case COT:
        return inverse(ApcomplexMath.tan(z));
      case SEC:
        return inverse(ApcomplexMath.cos(z));
      case CSC:
        return inverse(ApcomplexMath.sin(z));
      case SINH:
        return ApcomplexMath.sinh(z);
      case COSH:
        return ApcomplexMath.cosh(z);
      case TANH:
        return ApcomplexMath.tanh(z);
      case COTH:
        return inverse(ApcomplexMath.tanh(z));
      case SECH:
        return inverse(ApcomplexMath.cosh(z));
      case CSCH:
        return inverse(ApcomplexMath.sinh(z));
      case ARCSIN:
        return ApcomplexMath.asin(z);
      case ARCCOS:
        return ApcomplexMath.acos(z);
      case ARCTAN:
        return ApcomplexMath.atan(z);
      case ARCCOT:
        return ApcomplexMath.atan(inverse(z));
      case ARCSEC:
        return ApcomplexMath.acos(inverse(z));
      case ARCCSC:
        return ApcomplexMath.asin(inverse(z));
      case ARCSINH:
        return ApcomplexMath.asinh(z);
      case ARCCOSH:
        return ApcomplexMath.acosh(z);
      case ARCTANH:
        return ApcomplexMath.atanh(z);
      case ARCCOTH:
        return ApcomplexMath.atanh(inverse(z));
      case ARCSECH:
        return ApcomplexMath.acosh(inverse(z));
      case ARCCSCH:
        return ApcomplexMath.asinh(inverse(z));
      default:
        return null;
    }
  }

  private static Apcomplex inverse(Apcomplex z) {
    return ApcomplexMath.inverseRoot(z, 1);
  }

  /**
   * A function value of which a part has the accuracy of {@link #constantPart(Accuracy)}: that part
   * is a multiple of <code>Pi/2</code>, which <code>value</code> has only to the digits of the
   * calculation.
   */
  public static Apcomplex withConstantDigits(Apcomplex value, Accuracy accuracy) {
    final Apfloat re = constantDigits(value.real(), accuracy.re, accuracy.im);
    final Apfloat im = constantDigits(value.imag(), accuracy.im, accuracy.re);
    return re == value.real() && im == value.imag() ? value : new Apcomplex(re, im);
  }

  private static Apfloat constantDigits(Apfloat part, double accuracy, double accuracyOfOther) {
    if (part.signum() == 0 || Double.isInfinite(accuracy)
        || Math.abs(accuracy - accuracyOfOther - MACHINE_DIGITS - LOG10_2) > 1.0e-9) {
      return part;
    }
    final double quarters = part.doubleValue() / (Math.PI / 2.0);
    final long n = Math.round(quarters);
    if (n == 0 || Math.abs(quarters - n) > 1.0e-10) {
      return part;
    }
    final long digits = (long) Math.ceil(accuracy + ApfloatSignificance.log10Abs(part)) + 5L;
    return digits <= 0 ? part
        : ApfloatMath.pi(digits).multiply(new Apfloat(n)).divide(new Apfloat(2L));
  }

  /**
   * The accuracies of the value <code>value</code> of an elementary function at <code>z</code>.
   *
   * @return <code>null</code> if the function has no finite derivative at <code>z</code>
   */
  public static Accuracy functionValue(Function function, Apcomplex z, Accuracy accuracy,
      Apcomplex value) {
    if (function == Function.LOG) {
      return logarithm(z, accuracy);
    }
    final Apcomplex derivative;
    try {
      derivative = derivative(function, digits(z), digits(value));
    } catch (ArithmeticException | IllegalArgumentException | ApfloatRuntimeException e) {
      return null;
    }
    if (derivative == null || (derivative.real().signum() == 0 && derivative.imag().signum() == 0)) {
      return null;
    }
    final Accuracy result = derivative(derivative, log10Second(function, value), accuracy);
    if (Double.isNaN(result.re) || Double.isNaN(result.im)) {
      return null;
    }
    final Accuracy withConstant = constantPart(result);
    // a part which is zero and doesn't change with the argument is exact
    return new Accuracy(value.real().signum() == 0 ? result.re : withConstant.re,
        value.imag().signum() == 0 ? result.im : withConstant.im, result.norm);
  }

  /**
   * <code>Log10</code> of the size of the second derivative of the functions which are their own
   * second derivative up to the sign, at the value <code>value</code>; <code>-Infinity</code> for
   * the other functions.
   */
  private static double log10Second(Function function, Apcomplex value) {
    switch (function) {
      case EXP:
      case SIN:
      case COS:
      case SINH:
      case COSH:
        return log10Abs(value);
      default:
        return Double.NEGATIVE_INFINITY;
    }
  }

  /** <code>Log10(Abs(z))</code>, <code>-Infinity</code> for <code>0</code>. */
  private static double log10Abs(Apcomplex z) {
    return z.real().signum() == 0 && z.imag().signum() == 0 ? Double.NEGATIVE_INFINITY
        : ApfloatSignificance.log10Abs(z);
  }

  private static Apcomplex digits(Apcomplex z) {
    return new Apcomplex(digits(z.real()), digits(z.imag()));
  }

  private static Apfloat digits(Apfloat x) {
    if (x.signum() == 0) {
      return x;
    }
    final long precision = x.precision() == Apfloat.INFINITE ? x.size() : x.precision();
    return x.precision(Math.max(DERIVATIVE_DIGITS, precision));
  }

  /** The derivative at <code>z</code>, where the function has the value <code>f</code>. */
  private static Apcomplex derivative(Function function, Apcomplex z, Apcomplex f) {
    final Apcomplex one = new Apcomplex(new Apfloat(1L, DERIVATIVE_DIGITS));
    switch (function) {
      case EXP:
        return f;
      case SIN:
        return ApcomplexMath.cos(z);
      case COS:
        return ApcomplexMath.sin(z).negate();
      case TAN: {
        // not 1+f^2, which is 0 for a value next to I
        final Apcomplex cos = ApcomplexMath.cos(z);
        return one.divide(cos.multiply(cos));
      }
      case COT: {
        final Apcomplex sin = ApcomplexMath.sin(z);
        return one.divide(sin.multiply(sin)).negate();
      }
      case SEC:
        return f.multiply(ApcomplexMath.tan(z));
      case CSC:
        return f.divide(ApcomplexMath.tan(z)).negate();
      case SINH:
        return ApcomplexMath.cosh(z);
      case COSH:
        return ApcomplexMath.sinh(z);
      case TANH: {
        // not 1-f^2, which is 0 for a value next to 1
        final Apcomplex cosh = ApcomplexMath.cosh(z);
        return one.divide(cosh.multiply(cosh));
      }
      case COTH: {
        final Apcomplex sinh = ApcomplexMath.sinh(z);
        return one.divide(sinh.multiply(sinh)).negate();
      }
      case SECH:
        return f.multiply(ApcomplexMath.tanh(z)).negate();
      case CSCH:
        return f.divide(ApcomplexMath.tanh(z)).negate();
      case ARCSIN:
        return reciprocalSqrt(oneMinusSquare(one, z));
      case ARCCOS:
        return reciprocalSqrt(oneMinusSquare(one, z)).negate();
      case ARCTAN:
        return one.divide(one.add(z.multiply(z)));
      case ARCCOT:
        return one.divide(one.add(z.multiply(z))).negate();
      case ARCSEC:
      case ARCCSC:
        // the parts only weigh the errors, so the sign is left out
        return reciprocalSqrt(oneMinusSquare(one, one.divide(z))).divide(z.multiply(z));
      case ARCSINH:
        return reciprocalSqrt(one.add(z.multiply(z)));
      case ARCCOSH:
        return reciprocalSqrt(one.subtract(z).negate())
            .multiply(reciprocalSqrt(one.add(z)));
      case ARCTANH:
      case ARCCOTH:
        return one.divide(oneMinusSquare(one, z));
      case ARCSECH:
        return reciprocalSqrt(oneMinusSquare(one, z)).divide(z);
      case ARCCSCH:
        return reciprocalSqrt(one.add(one.divide(z.multiply(z)))).divide(z.multiply(z));
      default:
        return null;
    }
  }

  /** <code>1-z^2</code> as <code>(1-z)*(1+z)</code>, with the digits of a number next to 1. */
  private static Apcomplex oneMinusSquare(Apcomplex one, Apcomplex z) {
    return one.subtract(z).multiply(one.add(z));
  }

  private static Apcomplex reciprocalSqrt(Apcomplex z) {
    return ApcomplexMath.inverseRoot(z, 2);
  }

  /** The accuracy of <code>Abs(z)</code>, whose error isn't larger than the one of <code>z</code>. */
  public static double absAccuracy(Apcomplex z, Accuracy accuracy) {
    return Math.max(accuracy.norm, sum(accuracy.re - weight(log10(z.real()), accuracy.re),
        accuracy.im - weight(log10(z.imag()), accuracy.im)) + ApfloatSignificance.log10Abs(z));
  }

  /**
   * The accuracy of <code>Arg(z)</code>, not a positive one if the error of <code>z</code> covers
   * <code>0</code>.
   */
  public static double argAccuracy(Apcomplex z, Accuracy accuracy) {
    final double size = ApfloatSignificance.log10Abs(z);
    return Math.max(accuracy.norm + size, sum(accuracy.re - weight(log10(z.imag()), accuracy.im),
        accuracy.im - weight(log10(z.real()), accuracy.re)) + 2.0 * size);
  }

  /**
   * The estimated <code>Log10(Abs(Arg(z)))</code>: next to the positive real axis the argument is as
   * small as the quotient of the parts.
   */
  public static double log10Arg(Apcomplex z) {
    return z.real().signum() > 0 ? Math.min(0.0, log10(z.imag()) - log10(z.real())) : 0.0;
  }

  /** <code>Arg(z)</code> with <code>digits</code> digits. */
  public static Apfloat arg(Apcomplex z, long digits) {
    final double size = log10Arg(z);
    if (Double.isInfinite(size)) {
      return Apfloat.ZERO;
    }
    if (-2.0 * size > digits + GUARD_DIGITS) {
      // ArcTan(x) is x up to a relative error of x^2/3
      final Apcomplex w = extended(z, digits);
      return w.imag().divide(w.real());
    }
    // the calculated argument has a fixed number of decimal places
    return ApcomplexMath.arg(extended(z, digits + (long) Math.ceil(-size) + 2L));
  }

  /**
   * The value of a circular or hyperbolic function (also the exponential function) at a number
   * without a digit of its phase, the part of the argument in which the function is periodic: the
   * middle of the values it can have, with their distance from it as the error. These are the ones
   * of <code>Abs(Sin(x+I*y))&lt;=Cosh(y)</code>, <code>Abs(1/Sin(x+I*y))&lt;=1/Sinh(Abs(y))</code>
   * and <code>Abs(Tan(x+I*y)-I*Sign(y))&lt;=2*q/(1-q)</code> with <code>q=E^(-2*Abs(y))</code>.
   *
   * @return <code>null</code> if the function isn't periodic or digits of the phase are known. The
   *         accuracy is <code>-Infinity</code> if the function has a pole within the error.
   */
  public static Value unknownPhaseValue(Function function, Apcomplex z, Accuracy accuracy) {
    final boolean circular;
    switch (function) {
      case SIN:
      case COS:
      case TAN:
      case COT:
      case SEC:
      case CSC:
        circular = true;
        break;
      case EXP:
      case SINH:
      case COSH:
      case TANH:
      case COTH:
      case SECH:
      case CSCH:
        circular = false;
        break;
      default:
        return null;
    }
    if ((circular ? accuracy.re : accuracy.im) > 0.0) {
      return null;
    }
    final double y = (circular ? z.imag() : z.real()).doubleValue();
    final double error = Math.pow(10.0, -(circular ? accuracy.im : accuracy.re));
    final double largest = Math.abs(y) + error;
    final double smallest = Math.abs(y) - error;
    switch (function) {
      case EXP:
        return phaseless(Apcomplex.ZERO, (y + error) * LOG10_E);
      case SIN:
      case COS:
      case SINH:
      case COSH:
        // Log(Cosh(x)) = x+Log((1+E^(-2*x))/2)
        return phaseless(Apcomplex.ZERO,
            (largest + Math.log1p(Math.exp(-2.0 * largest)) - Math.log(2.0)) * LOG10_E);
      case SEC:
      case CSC:
      case SECH:
      case CSCH:
        return phaseless(Apcomplex.ZERO, smallest <= 0.0 ? Double.POSITIVE_INFINITY
            : (Math.log(2.0) - smallest - Math.log(-Math.expm1(-2.0 * smallest))) * LOG10_E);
      default:
        break;
    }
    final double distance = smallest <= 0.0 ? Double.POSITIVE_INFINITY
        : (Math.log(2.0) - 2.0 * smallest - Math.log(-Math.expm1(-2.0 * smallest))) * LOG10_E;
    if (distance >= 0.0) {
      return phaseless(Apcomplex.ZERO,
          smallest <= 0.0 ? distance : -Math.log10(Math.tanh(smallest)));
    }
    final Apfloat one = new Apfloat(function == Function.COT ? -Math.signum(y) : Math.signum(y));
    return phaseless(circular ? new Apcomplex(Apfloat.ZERO, one) : one, distance);
  }

  private static final double LOG10_E = Math.log10(Math.E);

  private static Value phaseless(Apcomplex middle, double log10Error) {
    return new Value(middle, new Accuracy(-log10Error, -log10Error, -log10Error));
  }
}
