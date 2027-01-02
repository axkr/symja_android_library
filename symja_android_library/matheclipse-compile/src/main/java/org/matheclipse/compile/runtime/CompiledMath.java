package org.matheclipse.compile.runtime;

import org.hipparchus.complex.Complex;
import org.hipparchus.util.FastMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The functions of numbers which compiled code calls.
 *
 * <p>
 * A function which has no machine number as its value - <code>Log(0.)</code>, or
 * <code>Sqrt(-2.)</code> in a function of real numbers - throws an {@link ArithmeticException}. The
 * caller of the compiled code answers it by evaluating the uncompiled expression.
 */
public final class CompiledMath {

  /** <code>2^-46</code>: real numbers which differ in their last 7 bits are <code>Equal</code>. */
  private static final double EQUAL_TOLERANCE = 0x1p-46;

  /** <code>2^-52</code>: real numbers which differ in their last bit are <code>SameQ</code>. */
  private static final double SAME_TOLERANCE = 0x1p-52;

  private CompiledMath() {}

  // --- conversions and checks ---

  /** @throws ArithmeticException if <code>x</code> is infinite or not a number */
  public static double finite(double x) {
    if (x - x != 0.0) {
      throw new ArithmeticException("not a machine number");
    }
    return x;
  }

  /** @throws ArithmeticException if <code>z</code> is infinite or not a number */
  public static Complex finite(Complex z) {
    finite(z.getReal());
    finite(z.getImaginary());
    return z;
  }

  /**
   * The imaginary part of a number of the type real. A value like <code>Sqrt(-1.0)</code>, which is
   * not a number here, has another one.
   *
   * @throws ArithmeticException if <code>x</code> is infinite or not a number
   */
  public static long imaginaryPart(double x) {
    finite(x);
    return 0L;
  }

  public static Complex complex(double x) {
    return new Complex(x, 0.0);
  }

  private static long toLong(double x) {
    // -2^63 <= x < 2^63
    if (x >= -0x1p63 && x < 0x1p63) {
      return (long) x;
    }
    throw new ArithmeticException("integer overflow");
  }

  /**
   * The value of an argument of type <code>_Integer</code>.
   *
   * @throws ArgumentTypeException if it is not a machine-size integer
   */
  public static long integerArgument(IExpr arg, EvalEngine engine) {
    long value = arg.isInteger() ? arg.toLongDefault() : Config.INVALID_LONG;
    return F.isPresent(value) ? value : engine.evalInt(arg);
  }

  /**
   * The integer an expression evaluated to.
   *
   * @throws ArithmeticException if it is not a machine-size integer
   */
  public static long integerValue(IExpr value) {
    long result = value.isInteger() ? value.toLongDefault() : Config.INVALID_LONG;
    if (F.isNotPresent(result)) {
      throw new ArithmeticException("not a machine-size integer");
    }
    return result;
  }

  /** @throws ArithmeticException if the expression didn't evaluate to a real number */
  public static double realValue(IExpr value, EvalEngine engine) {
    try {
      return finite(engine.evalDouble(value));
    } catch (ArgumentTypeException atex) {
      throw new ArithmeticException("not a machine-size real number");
    }
  }

  /** @throws ArithmeticException if the expression didn't evaluate to a number */
  public static Complex complexValue(IExpr value, EvalEngine engine) {
    try {
      return finite(engine.evalComplex(value));
    } catch (ArgumentTypeException atex) {
      throw new ArithmeticException("not a machine-size complex number");
    }
  }

  /** @throws ArithmeticException if the expression didn't evaluate to a truth value */
  public static boolean booleanValue(IExpr value) {
    if (value.isTrue()) {
      return true;
    }
    if (value.isFalse()) {
      return false;
    }
    throw new ArithmeticException("neither True nor False");
  }

  /** The value of a conditional without a branch which applies. */
  public static boolean noValue() {
    throw new ArithmeticException("no condition is True");
  }

  // --- comparison ---

  /**
   * @throws ArithmeticException if a number is infinite or not a number: an overflow leaves nothing
   *         to compare
   */
  private static boolean near(double x, double y, double tolerance) {
    finite(x);
    finite(y);
    return x == y || Math.abs(x - y) <= Math.min(Math.abs(x), Math.abs(y)) * tolerance;
  }

  public static boolean equal(double x, double y) {
    return near(x, y, EQUAL_TOLERANCE);
  }

  public static boolean equal(Complex x, Complex y) {
    return equal(x.getReal(), y.getReal()) && equal(x.getImaginary(), y.getImaginary());
  }

  public static boolean less(double x, double y) {
    return !equal(x, y) && x < y;
  }

  public static boolean lessEqual(double x, double y) {
    return equal(x, y) || x < y;
  }

  public static boolean same(double x, double y) {
    return near(x, y, SAME_TOLERANCE);
  }

  public static boolean same(Complex x, Complex y) {
    return same(x.getReal(), y.getReal()) && same(x.getImaginary(), y.getImaginary());
  }

  // --- arithmetic ---

  public static double divide(double x, double y) {
    return finite(x / y);
  }

  public static Complex divide(Complex x, Complex y) {
    return finite(x.divide(y));
  }

  /** <code>base^exponent</code>, computed exactly. */
  public static long power(long base, long exponent) {
    return power(base, exponent, true);
  }

  /** <code>base^exponent</code> modulo <code>2^64</code>. */
  public static long powerUnchecked(long base, long exponent) {
    return power(base, exponent, false);
  }

  private static long power(long base, long exponent, boolean checked) {
    if (exponent < 0 || (exponent == 0 && base == 0)) {
      throw new ArithmeticException("not an integer power");
    }
    if (base == 0 || base == 1) {
      return exponent == 0 ? 1 : base;
    }
    if (base == -1) {
      return (exponent & 1) == 0 ? 1 : -1;
    }
    long result = 1;
    while (true) {
      if ((exponent & 1) != 0) {
        result = checked ? Math.multiplyExact(result, base) : result * base;
      }
      exponent >>= 1;
      if (exponent == 0) {
        return result;
      }
      base = checked ? Math.multiplyExact(base, base) : base * base;
    }
  }

  public static double power(double base, long exponent) {
    return power(base, (double) exponent);
  }

  public static double power(double base, double exponent) {
    if (base == 0.0 && !(exponent > 0.0)) {
      // 0^0 is indeterminate, a negative power is infinite
      throw new ArithmeticException("power of zero");
    }
    return finite(Math.pow(base, exponent));
  }

  public static Complex power(Complex base, long exponent) {
    if (exponent < 0) {
      return finite(power(base, -exponent).reciprocal());
    }
    if (exponent == 0 && base.isZero()) {
      throw new ArithmeticException("power of zero");
    }
    Complex result = Complex.ONE;
    while (exponent != 0) {
      if ((exponent & 1) != 0) {
        result = result.multiply(base);
      }
      exponent >>= 1;
      if (exponent != 0) {
        base = base.multiply(base);
      }
    }
    return result;
  }

  public static Complex power(Complex base, Complex exponent) {
    if (base.isZero()) {
      if (exponent.getReal() > 0.0) {
        return Complex.ZERO;
      }
      throw new ArithmeticException("power of zero");
    }
    return finite(base.pow(exponent));
  }

  public static double sqrt(double x) {
    return finite(Math.sqrt(x));
  }

  public static double reciprocalSqrt(double x) {
    return finite(1.0 / Math.sqrt(x));
  }

  public static double log(double x) {
    return finite(Math.log(x));
  }

  public static double log2(double x) {
    if (x > 0.0 && x < Double.POSITIVE_INFINITY) {
      int exponent = Math.getExponent(x);
      if (exponent >= Double.MIN_EXPONENT && x == Math.scalb(1.0, exponent)) {
        return exponent;
      }
    }
    return log(x) / 0.6931471805599453;
  }

  public static double log10(double x) {
    return finite(Math.log10(x));
  }

  public static double log1p(double x) {
    return finite(Math.log1p(x));
  }

  public static Complex log(Complex z) {
    return finite(z.log());
  }

  // --- rounding ---

  public static long floor(double x) {
    return toLong(Math.floor(x));
  }

  public static long ceiling(double x) {
    return toLong(Math.ceil(x));
  }

  public static long round(double x) {
    return toLong(Math.rint(x));
  }

  public static long integerPart(double x) {
    return toLong(x < 0.0 ? Math.ceil(x) : Math.floor(x));
  }

  public static double fractionalPart(double x) {
    return x < 0.0 ? x - Math.ceil(x) : x - Math.floor(x);
  }

  public static double floor(double x, double a) {
    return Math.floor(divide(x, a)) * a;
  }

  public static double ceiling(double x, double a) {
    return Math.ceil(divide(x, a)) * a;
  }

  public static double round(double x, double a) {
    return Math.rint(divide(x, a)) * a;
  }

  public static long floor(long x, long a) {
    return Math.multiplyExact(Math.floorDiv(x, a), a);
  }

  public static long ceiling(long x, long a) {
    return Math.multiplyExact(Math.ceilDiv(x, a), a);
  }

  /** The multiple of <code>a</code> next to <code>x</code>, the even one of two. */
  public static long round(long x, long a) {
    long q = Math.floorDiv(x, a);
    long twice = Math.multiplyExact(2L, Math.floorMod(x, a));
    if (Math.abs(twice) > Math.abs(a) || (Math.abs(twice) == Math.abs(a) && (q & 1) != 0)) {
      q++;
    }
    return Math.multiplyExact(q, a);
  }

  /**
   * The exact remainder of two real numbers, with the sign of <code>m</code>:
   * <code>mod(1.0, 0.1)</code> is next to <code>0.1</code>, since the <code>double</code> 0.1 is a
   * bit greater than 1/10.
   */
  public static double mod(double x, double m) {
    if (m == 0.0) {
      throw new ArithmeticException("division by zero");
    }
    double remainder = x % m;
    return remainder != 0.0 && (remainder < 0.0) != (m < 0.0) ? remainder + m : remainder;
  }

  public static double mod(double x, double m, double offset) {
    return offset + mod(x - offset, m);
  }

  public static long mod(long x, long m, long offset) {
    return Math.addExact(offset, Math.floorMod(Math.subtractExact(x, offset), m));
  }

  public static long quotient(double x, double m) {
    return floor(divide(x, m));
  }

  // --- sign and step functions ---

  public static long sign(double x) {
    return finite(x) > 0.0 ? 1L : x < 0.0 ? -1L : 0L;
  }

  public static Complex sign(Complex z) {
    return z.isZero() ? Complex.ZERO : z.divide(z.norm());
  }

  public static double chop(double x, double delta) {
    return Math.abs(x) < delta ? 0.0 : x;
  }

  public static Complex chop(Complex z, double delta) {
    return new Complex(chop(z.getReal(), delta), chop(z.getImaginary(), delta));
  }

  public static double clip(double x, double min, double max) {
    return x < min ? min : x > max ? max : x;
  }

  public static long clip(long x, long min, long max) {
    return x < min ? min : x > max ? max : x;
  }

  public static long squareWave(double x) {
    return finite(x) - Math.floor(x) < 0.5 ? 1L : -1L;
  }

  // --- trigonometric and hyperbolic functions ---

  public static double cot(double x) {
    return divide(Math.cos(x), Math.sin(x));
  }

  public static double sec(double x) {
    return divide(1.0, Math.cos(x));
  }

  public static double csc(double x) {
    return divide(1.0, Math.sin(x));
  }

  public static double coth(double x) {
    return divide(1.0, Math.tanh(x));
  }

  public static double sech(double x) {
    return 1.0 / Math.cosh(x);
  }

  public static double csch(double x) {
    return divide(1.0, Math.sinh(x));
  }

  public static double arcSin(double x) {
    return finite(Math.asin(x));
  }

  public static double arcCos(double x) {
    return finite(Math.acos(x));
  }

  /** <code>ArcTan(x, y)</code>, the argument of <code>x+I*y</code>. */
  public static double arcTan(double x, double y) {
    if (x == 0.0 && y == 0.0) {
      throw new ArithmeticException("ArcTan(0, 0)");
    }
    return Math.atan2(y, x);
  }

  /** <code>ArcTan(1/x)</code>, between <code>-Pi/2</code> and <code>Pi/2</code>. */
  public static double arcCot(double x) {
    return x == 0.0 ? 0.5 * Math.PI : Math.atan(1.0 / x);
  }

  public static double arcSec(double x) {
    return arcCos(divide(1.0, x));
  }

  public static double arcCsc(double x) {
    return arcSin(divide(1.0, x));
  }

  public static double arcCosh(double x) {
    return finite(FastMath.acosh(x));
  }

  public static double arcTanh(double x) {
    return finite(FastMath.atanh(x));
  }

  public static double arcCoth(double x) {
    return arcTanh(divide(1.0, x));
  }

  public static double arcSech(double x) {
    return arcCosh(divide(1.0, x));
  }

  public static double arcCsch(double x) {
    return FastMath.asinh(divide(1.0, x));
  }

  public static Complex arcCot(Complex z) {
    return z.isZero() ? complex(0.5 * Math.PI) : z.reciprocal().atan();
  }

  public static double sinc(double x) {
    return x == 0.0 ? 1.0 : Math.sin(x) / x;
  }

  public static Complex sinc(Complex z) {
    return z.isZero() ? Complex.ONE : z.sin().divide(z);
  }

  public static double haversine(double x) {
    double s = Math.sin(0.5 * x);
    return s * s;
  }

  public static double inverseHaversine(double x) {
    return 2.0 * arcSin(sqrt(x));
  }

  public static double gudermannian(double x) {
    return 2.0 * Math.atan(Math.tanh(0.5 * x));
  }

  public static double inverseGudermannian(double x) {
    return 2.0 * arcTanh(Math.tan(0.5 * x));
  }

  public static double logisticSigmoid(double x) {
    return 1.0 / (1.0 + Math.exp(-x));
  }

  // --- integer functions ---

  public static long fibonacci(long n) {
    return lucasSequence(n, 0L, 1L, (n & 1) == 0);
  }

  public static long lucasL(long n) {
    return lucasSequence(n, 2L, 1L, (n & 1) != 0);
  }

  private static long lucasSequence(long n, long a, long b, boolean negateForNegative) {
    long k = Math.absExact(n);
    if (k > 92) {
      throw new ArithmeticException("integer overflow");
    }
    for (long i = 0; i < k; i++) {
      long c = i + 1 == k ? 0L : Math.addExact(a, b);
      a = b;
      b = c;
    }
    return n < 0 && negateForNegative ? -a : a;
  }

  public static long shiftLeft(long n, long k) {
    if (k < 0) {
      return shiftRight(n, Math.negateExact(k));
    }
    if (n == 0) {
      return 0L;
    }
    if (k > 62 || (n << k) >> k != n) {
      throw new ArithmeticException("integer overflow");
    }
    return n << k;
  }

  public static long shiftRight(long n, long k) {
    if (k < 0) {
      return shiftLeft(n, Math.negateExact(k));
    }
    return n >> Math.min(k, 63L);
  }

  // --- iterators ---

  /** The number of steps of <code>{i, min, max, step}</code>. */
  public static int count(long min, long max, long step) {
    if (step == 0) {
      throw new ArithmeticException("step zero");
    }
    long count = Math.addExact(Math.floorDiv(Math.subtractExact(max, min), step), 1L);
    return count <= 0 ? 0 : Math.toIntExact(count);
  }

  public static int count(double min, double max, double step) {
    double steps = divide(max - min, step);
    double floor = Math.floor(steps);
    // a last step which is missed by a rounding error only is taken
    double ceiling = floor + 1.0;
    if (ceiling - steps < ceiling * 0x1p-50) {
      floor = ceiling;
    }
    return floor < 0.0 ? 0 : Math.toIntExact(toLong(floor + 1.0));
  }

  /** The number of repetitions of <code>{n}</code>. */
  public static int count(long n) {
    return n <= 0 ? 0 : Math.toIntExact(n);
  }

  // --- random numbers ---

  public static double randomReal(double min, double max, EvalEngine engine) {
    if (min == max) {
      return min;
    }
    if (max == 0.0) {
      return -randomReal(0.0, -min, engine);
    }
    double origin = Math.min(min, max);
    double bound = Math.max(min, max);
    double r = engine.getRandom().nextDouble() * (bound - origin) + origin;
    return r >= bound ? Math.nextDown(bound) : r;
  }

  public static long randomInteger(long min, long max, EvalEngine engine) {
    long origin = Math.min(min, max);
    long range = Math.addExact(Math.subtractExact(Math.max(min, max), origin), 1L);
    if (range <= Integer.MAX_VALUE) {
      return origin + engine.getRandom().nextInt((int) range);
    }
    return origin + (long) (engine.getRandom().nextDouble() * range);
  }
}
