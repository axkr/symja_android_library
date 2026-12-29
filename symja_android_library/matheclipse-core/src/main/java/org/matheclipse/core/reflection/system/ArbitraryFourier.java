package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.external.apfloat.ApfloatRounding;
import org.matheclipse.external.apfloat.ApfloatSignificance;

/**
 * The discrete Fourier transform of a rectangular array with arbitrary-precision numbers in the
 * least precision of its elements, see {@link AbstractFourier}.
 */
final class ArbitraryFourier {

  /** The guard digits of the arithmetic. */
  private static final long GUARD_DIGITS = 10L;

  /** The largest number of roots of unity which are tabulated. */
  private static final long MAX_ROOTS = 1L << 20;

  /** Longer sums than this are computed with a chirp transform instead of directly. */
  private static final int DIRECT_LIMIT = 128;

  private final EvalEngine engine;
  private final FixedPrecisionApcomplexHelper h;
  private final long digits;
  /** The chirps of the sums of one dimension by their length and step. */
  private final Map<Chirp.Key, Chirp> chirps = new HashMap<>();

  private ArbitraryFourier(long digits, EvalEngine engine) {
    this.digits = digits;
    this.h = new FixedPrecisionApcomplexHelper(digits);
    this.engine = engine;
  }

  /**
   * @param parameters the value <code>{a, b}</code> of the option <code>FourierParameters</code>
   * @param direction <code>1</code> for <code>Fourier</code>, <code>-1</code> for the inverse
   * @return {@link F#NIL} if the array has a machine number or no arbitrary-precision number, or
   *         the parameters aren't rational numbers
   */
  static @AllowNIL IExpr transform(IExpr array, IExpr parameters, int direction,
      EvalEngine engine) {
    if (!array.isNonEmptyList() || !parameters.isList2() || !parameters.first().isRational()
        || !parameters.second().isRational()) {
      return F.NIL;
    }
    final long precision = precision(array);
    if (precision <= 0L || precision == Long.MAX_VALUE
        || !S.ArrayQ.ofQ(engine, array, F.$b(), S.NumericQ)) {
      return F.NIL;
    }
    final IRational b = (IRational) parameters.second();
    final long numerator = b.numerator().toLongDefault();
    final long denominator = b.denominator().toLongDefault();
    if (numerator == Long.MIN_VALUE || denominator == Long.MIN_VALUE) {
      return F.NIL;
    }
    final IAST dimensions = (IAST) S.Dimensions.of(engine, array);
    final int[] lengths = new int[dimensions.argSize()];
    int size = 1;
    for (int i = 0; i < lengths.length; i++) {
      lengths[i] = dimensions.get(i + 1).toIntDefault();
      size *= lengths[i];
      if (denominator > MAX_ROOTS / lengths[i]) {
        return F.NIL;
      }
    }
    final int figures = engine.getSignificantFigures();
    try {
      return transform(array, lengths, size, parameters, direction, precision, engine);
    } finally {
      // N(expr, digits) leaves its digits as the number of figures to display
      engine.setSignificantFigures(figures);
    }
  }

  private static @AllowNIL IExpr transform(IExpr array, int[] lengths, int size,
      IExpr parameters, int direction, long precision, EvalEngine engine) {
    final IRational b = (IRational) parameters.second();
    final long numerator = b.numerator().toLongDefault();
    final long denominator = b.denominator().toLongDefault();
    final long digits = precision + GUARD_DIGITS;
    final ArbitraryFourier fourier = new ArbitraryFourier(digits, engine);
    Apcomplex[] values = new Apcomplex[size];
    if (fourier.read(array, values, 0) != size) {
      return F.NIL;
    }
    int stride = size;
    for (int length : lengths) {
      stride /= length;
      fourier.transformDimension(values, length, stride, direction * numerator, denominator);
    }
    // n^(-(1 - d*a)/2)
    final IExpr exponent =
        F.C1.subtract(parameters.first().times(F.ZZ(direction))).times(F.CN1D2);
    final Apfloat scale = ApfloatMath.pow(new Apfloat(size, digits),
        ((INumber) engine.evalN(exponent, digits)).apcomplexValue().real().precision(digits));
    Apfloat largest = Apfloat.ZERO;
    for (int i = 0; i < size; i++) {
      values[i] = fourier.h.multiply(values[i], scale);
      largest = ApfloatMath.max(largest, ApcomplexMath.abs(values[i]));
    }
    // a part below the precision of the largest number is a rounding error
    final Apfloat noise = largest.multiply(ApfloatMath.scale(new Apfloat(1L, digits), -precision));
    boolean real = true;
    for (int i = 0; i < size; i++) {
      values[i] = ApfloatRounding.chop(values[i], noise);
      real &= values[i].imag().signum() == 0;
    }
    // the accuracy of the largest number is the one of a zero
    final double zeroAccuracy =
        largest.signum() == 0 ? precision : precision - ApfloatSignificance.log10Abs(largest);
    return toList(values, lengths, 0, new int[1], precision, real, zeroAccuracy);
  }

  /**
   * @return <code>-1</code> if there is a machine number or a symbol,
   *         <code>Long.MAX_VALUE</code> if all numbers are exact
   */
  private static long precision(IExpr expr) {
    if (expr.isList()) {
      long precision = Long.MAX_VALUE;
      for (IExpr element : (IAST) expr) {
        precision = Math.min(precision, precision(element));
      }
      return precision;
    }
    if (expr instanceof ApfloatNum || expr instanceof ApcomplexNum) {
      return ((INumber) expr).apcomplexValue().precision();
    }
    return expr.isNumericFunction(true) && expr.isFree(IExpr::isInexactNumber, true)
        ? Long.MAX_VALUE
        : -1L;
  }

  /** Append the numbers of an array to <code>values</code> and return their new number. */
  private int read(IExpr expr, Apcomplex[] values, int position) {
    if (expr.isList()) {
      for (IExpr element : (IAST) expr) {
        position = read(element, values, position);
        if (position < 0) {
          return -1;
        }
      }
      return position;
    }
    final IExpr number = expr instanceof ApfloatNum || expr instanceof ApcomplexNum ? expr
        : engine.evalN(expr, digits);
    if (!(number instanceof INumber) || position >= values.length) {
      return -1;
    }
    values[position] = ((INumber) number).apcomplexValue().precision(digits);
    return position + 1;
  }

  private static IAST toList(Apcomplex[] values, int[] lengths, int level, int[] position,
      long precision, boolean real, double zeroAccuracy) {
    final IASTAppendable list = F.ListAlloc(lengths[level]);
    for (int i = 0; i < lengths[level]; i++) {
      if (level + 1 < lengths.length) {
        list.append(toList(values, lengths, level + 1, position, precision, real,
            zeroAccuracy));
      } else {
        final Apcomplex z = values[position[0]++].precision(precision);
        list.append(z.real().signum() == 0 && z.imag().signum() == 0
            ? ApfloatNum.zero(zeroAccuracy)
            : real ? F.num(z.real()) : F.complexNum(z));
      }
    }
    return list;
  }

  /** Transform the dimension of the given length, whose elements are <code>stride</code> apart. */
  private void transformDimension(Apcomplex[] values, int length, int stride, long numerator,
      long denominator) {
    if (length == 1) {
      return;
    }
    // Exp(2*Pi*I*b*r*s/n) is the root of unity r*s*numerator of the order n*denominator
    final int order = (int) (length * denominator);
    final Apcomplex[] roots = rootsOfUnity(order);
    final long step = Math.floorMod(numerator, (long) order);
    chirps.clear();
    final Apcomplex[] line = new Apcomplex[length];
    for (int block = 0; block < values.length; block += length * stride) {
      for (int offset = 0; offset < stride; offset++) {
        for (int i = 0; i < length; i++) {
          line[i] = values[block + offset + i * stride];
        }
        final Apcomplex[] result = denominator == 1L ? fast(line, 0, 1, length, step, roots)
            : sum(line, 0, 1, length, step, roots);
        for (int i = 0; i < length; i++) {
          values[block + offset + i * stride] = result[i];
        }
      }
    }
  }

  /**
   * The roots of unity <code>Exp(2*Pi*I*k/order)</code>, each as the product of two tabulated ones:
   * an exponential function takes much longer than a product.
   */
  private final class RootTable {
    private final int size;
    private final Apcomplex[] low;
    private final Apcomplex[] high;

    RootTable(long order) {
      size = (int) Math.ceil(Math.sqrt(order));
      final Apfloat angle =
          ApfloatMath.pi(digits).multiply(new Apfloat(2L)).divide(new Apfloat(order, digits));
      low = powers(angle);
      high = powers(angle.multiply(new Apfloat(size)));
    }

    private Apcomplex[] powers(Apfloat angle) {
      final Apcomplex[] result = new Apcomplex[size + 1];
      result[0] = Apcomplex.ONE;
      // k is the sum of its highest bit and a smaller number
      for (int k = 1; k <= size; k++) {
        final int bit = Integer.highestOneBit(k);
        result[k] = k == bit
            ? ApcomplexMath.exp(new Apcomplex(Apfloat.ZERO, angle.multiply(new Apfloat(k))))
            : h.multiply(result[bit], result[k - bit]);
      }
      return result;
    }

    /** The root for <code>0&lt;=k&lt;order</code>. */
    Apcomplex root(long k) {
      return h.multiply(high[(int) (k / size)], low[(int) (k % size)]);
    }
  }

  private Apcomplex[] rootsOfUnity(int order) {
    final Apcomplex[] roots = new Apcomplex[order];
    final RootTable table = new RootTable(order);
    roots[0] = Apcomplex.ONE;
    for (int k = 1; 2 * k <= order; k++) {
      if ((k & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      if (2 * k == order) {
        roots[k] = new Apcomplex(new Apfloat(-1L));
      } else if (4L * k == order) {
        roots[k] = Apcomplex.I;
        roots[order - k] = Apcomplex.I.negate();
      } else {
        roots[k] = table.root(k);
        roots[order - k] = roots[k].conj();
      }
    }
    return roots;
  }

  /**
   * <code>Sum(x[start+r*stride]*roots[r*s*step], {r, 0, n-1})</code> for <code>0&lt;=s&lt;n</code>.
   */
  private Apcomplex[] sum(Apcomplex[] x, int start, int stride, int n, long step,
      Apcomplex[] roots) {
    return n <= DIRECT_LIMIT ? direct(x, start, stride, n, step, roots)
        : chirpTransform(x, start, stride, n, step, roots.length);
  }

  /**
   * The numbers which the sums of the length <code>n</code> with the root of unity
   * <code>w=Exp(2*Pi*I*step/order)</code> have in common.
   *
   * @param factors <code>w^(k^2/2)</code> for <code>0&lt;=k&lt;n</code>
   * @param transformed the transform of the conjugate factors, continued periodically
   * @param roots the roots of unity of the length of this transform, a power of two
   */
  private record Chirp(Apcomplex[] factors, Apcomplex[] transformed, Apcomplex[] roots) {

    private record Key(int n, long step) {
    }
  }

  private Chirp chirp(int n, long step, int order) {
    int length = 1;
    while (length < 2 * n - 1) {
      length *= 2;
    }
    final Apcomplex[] factors = new Apcomplex[n];
    final long period = 2L * order;
    final RootTable table = new RootTable(period);
    // step*k^2 modulo the period, from the difference step*(2*k+1) of two of them
    long index = 0L;
    long difference = step % period;
    for (int k = 0; k < n; k++) {
      if ((k & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      factors[k] = table.root(index);
      index = (index + difference) % period;
      difference = (difference + 2L * step) % period;
    }
    final Apcomplex[] conjugates = new Apcomplex[length];
    Arrays.fill(conjugates, Apcomplex.ZERO);
    for (int k = 0; k < n; k++) {
      conjugates[k] = factors[k].conj();
      conjugates[(length - k) % length] = conjugates[k];
    }
    final Apcomplex[] roots = rootsOfUnity(length);
    return new Chirp(factors, fast(conjugates, 0, 1, length, 1L, roots), roots);
  }

  /**
   * The sums of {@link #direct} as a convolution, because
   * <code>r*s==(r^2+s^2-(s-r)^2)/2</code>.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Chirp_Z-transform">Wikipedia - Chirp
   * Z-transform</a>
   */
  private Apcomplex[] chirpTransform(Apcomplex[] x, int start, int stride, int n, long step,
      int order) {
    final Chirp.Key key = new Chirp.Key(n, step);
    Chirp chirp = chirps.get(key);
    if (chirp == null) {
      chirp = chirp(n, step, order);
      chirps.put(key, chirp);
    }
    final int length = chirp.roots().length;
    final Apcomplex[] product = new Apcomplex[length];
    Arrays.fill(product, Apcomplex.ZERO);
    for (int r = 0; r < n; r++) {
      product[r] = h.multiply(x[start + r * stride], chirp.factors()[r]);
    }
    final Apcomplex[] transformed = fast(product, 0, 1, length, 1L, chirp.roots());
    for (int k = 0; k < length; k++) {
      transformed[k] = h.multiply(transformed[k], chirp.transformed()[k]);
    }
    final Apcomplex[] back = fast(transformed, 0, 1, length, length - 1L, chirp.roots());
    final Apfloat scale = new Apfloat(1L, digits).divide(new Apfloat(length, digits));
    final Apcomplex[] result = new Apcomplex[n];
    for (int s = 0; s < n; s++) {
      result[s] = h.multiply(h.multiply(back[s], chirp.factors()[s]), scale);
    }
    return result;
  }

  /**
   * <code>Sum(x[start+r*stride]*roots[r*s*step], {r, 0, n-1})</code> for <code>0&lt;=s&lt;n</code>.
   */
  private Apcomplex[] direct(Apcomplex[] x, int start, int stride, int n, long step,
      Apcomplex[] roots) {
    final Apcomplex[] result = new Apcomplex[n];
    for (int s = 0; s < n; s++) {
      engine.checkTimeLimit();
      final long delta = step * s % roots.length;
      long index = 0L;
      Apcomplex sum = Apcomplex.ZERO;
      for (int r = 0; r < n; r++) {
        sum = h.add(sum, h.multiply(x[start + r * stride], roots[(int) index]));
        index = (index + delta) % roots.length;
      }
      result[s] = sum;
    }
    return result;
  }

  /** The sum of {@link #direct}, split by the prime factors of <code>n</code>. */
  private Apcomplex[] fast(Apcomplex[] x, int start, int stride, int n, long step,
      Apcomplex[] roots) {
    int p = 2;
    while (p * p <= n && n % p != 0) {
      p++;
    }
    if (n % p != 0 || p == n) {
      return sum(x, start, stride, n, step, roots);
    }
    final int m = n / p;
    final Apcomplex[][] parts = new Apcomplex[p][];
    for (int t = 0; t < p; t++) {
      parts[t] = fast(x, start + t * stride, stride * p, m, step * p % roots.length, roots);
    }
    engine.checkTimeLimit();
    final Apcomplex[] result = new Apcomplex[n];
    for (int s = 0; s < n; s++) {
      final long delta = step * s % roots.length;
      long index = 0L;
      Apcomplex sum = Apcomplex.ZERO;
      for (int t = 0; t < p; t++) {
        sum = h.add(sum, h.multiply(parts[t][s % m], roots[(int) index]));
        index = (index + delta) % roots.length;
      }
      result[s] = sum;
    }
    return result;
  }
}
