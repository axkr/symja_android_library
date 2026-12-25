package org.matheclipse.core.builtin;

import java.util.function.IntFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The discrete Hadamard and Hilbert transforms and the filters of signals: the windowed-sinc
 * frequency filters <code>LowpassFilter</code>, <code>HighpassFilter</code>,
 * <code>BandpassFilter</code> and <code>BandstopFilter</code>, <code>WienerFilter</code> and
 * <code>GaborFilter</code>.
 */
public final class SignalFunctions {

  private SignalFunctions() {}

  /** The largest length of a transform. */
  private static final int MAX_LENGTH = 1 << 15;

  /** The largest number of products of kernel and data values of a filter, and of symbolic data. */
  private static final long MAX_PRODUCTS = 1L << 30;

  private static final long MAX_SYMBOLIC_PRODUCTS = 1L << 20;

  /** The largest estimated size of the result of a filter of exact data computed exactly. */
  private static final long MAX_EXACT_SIZE = 10_000L;

  /** The largest absolute value. */
  private static double largest(double[] values) {
    double largest = 0.0;
    for (double value : values) {
      largest = Math.max(largest, Math.abs(value));
    }
    return largest;
  }

  /** The numbers of a non-empty rectangular array of rank 1 or 2, or {@code null}. */
  private static IAST array(IExpr data) {
    data = data.normal(false);
    if (!data.isList() || data.argSize() == 0) {
      return null;
    }
    IAST list = (IAST) data;
    if (!list.arg1().isList()) {
      return list.exists(e -> e.isList()) ? null : list;
    }
    return list.isMatrix(false) != null && list.arg1().argSize() > 0 ? list : null;
  }

  /** The dimensions of a non-empty rectangular array of any rank, or {@code null}. */
  private static int[] arrayDimensions(IExpr data) {
    int rank = 0;
    for (IExpr x = data; x.isList(); x = x.first()) {
      if (x.argSize() == 0) {
        return null;
      }
      rank++;
    }
    int[] dims = new int[rank];
    IExpr x = data;
    for (int i = 0; i < rank; i++) {
      dims[i] = x.argSize();
      x = x.first();
    }
    return rank > 0 && isArray(data, dims, 0) ? dims : null;
  }

  private static boolean isArray(IExpr expr, int[] dims, int level) {
    if (level == dims.length) {
      return !expr.isList();
    }
    return expr.isList() && expr.argSize() == dims[level]
        && ((IAST) expr).forAll(x -> isArray(x, dims, level + 1));
  }

  /** Apply a transform of vectors along every level of an array, along the last one first. */
  private static @AllowNIL IAST separable(IAST array, java.util.function.Function<IAST, IAST> f,
      EvalEngine engine) {
    if (!array.arg1().isList()) {
      return f.apply(array);
    }
    IASTAppendable rows = F.ListAlloc(array.argSize());
    for (IExpr row : array) {
      IAST transformed = separable((IAST) row, f, engine);
      if (transformed.isNIL()) {
        return F.NIL;
      }
      rows.append(transformed);
      engine.checkTimeLimit();
    }
    return firstLevel(rows, f, engine);
  }

  /** Apply a transform of vectors along the first level of an array. */
  private static @AllowNIL IAST firstLevel(IAST array, java.util.function.Function<IAST, IAST> f,
      EvalEngine engine) {
    if (!array.arg1().isList()) {
      return f.apply(array);
    }
    IASTAppendable columns = F.ListAlloc(array.arg1().argSize());
    for (int j = 1; j <= array.arg1().argSize(); j++) {
      IASTAppendable column = F.ListAlloc(array.argSize());
      for (IExpr row : array) {
        column.append(((IAST) row).get(j));
      }
      IAST transformed = firstLevel(column, f, engine);
      if (transformed.isNIL()) {
        return F.NIL;
      }
      columns.append(transformed);
      engine.checkTimeLimit();
    }
    // transpose the transformed columns
    int height = columns.arg1().argSize();
    IASTAppendable result = F.ListAlloc(height);
    for (int i = 1; i <= height; i++) {
      IASTAppendable row = F.ListAlloc(columns.argSize());
      for (IExpr column : columns) {
        row.append(((IAST) column).get(i));
      }
      result.append(row);
    }
    return result;
  }

  // ---------------------------------------------------------------- transforms

  /**
   * <code>DiscreteHadamardTransform(data)</code>: the Walsh-Hadamard transform in sequency order,
   * scaled by <code>1/Sqrt(n)</code>, of the data padded with zeros to a length <code>n</code>
   * which is a power of 2.
   */
  private static final class DiscreteHadamardTransform extends AbstractFunctionEvaluator {

    /** The rows in the natural order instead of the sequency order. */
    private static IAST transform(IAST vector, boolean natural, EvalEngine engine) {
      int bits = 0;
      while ((1 << bits) < vector.argSize()) {
        bits++;
      }
      int n = 1 << bits;
      IExpr[] values = new IExpr[n];
      boolean numeric = vector.exists(e -> e.isInexactNumber());
      double[] d = numeric ? ClosedFormDistributions.doubles(vector) : null;
      for (int i = 0; i < n; i++) {
        values[i] = i < vector.argSize() ? vector.get(i + 1) : F.C0;
      }
      if (d != null) {
        double[] x = new double[n];
        System.arraycopy(d, 0, x, 0, d.length);
        butterflies(x, engine);
        IASTAppendable result = F.ListAlloc(n);
        for (int s = 0; s < n; s++) {
          result.append(F.num(x[natural ? s : sequency(s, bits)] / Math.sqrt(n)));
        }
        return result;
      }
      for (int half = 1; half < n; half *= 2) {
        for (int start = 0; start < n; start += 2 * half) {
          for (int i = start; i < start + half; i++) {
            IExpr a = values[i];
            IExpr b = values[i + half];
            values[i] = engine.evaluate(F.Plus(a, b));
            values[i + half] = engine.evaluate(F.Subtract(a, b));
          }
          engine.checkTimeLimit();
        }
      }
      IExpr scale = engine.evaluate(F.Power(F.ZZ(n), F.CN1D2));
      IASTAppendable result = F.ListAlloc(n);
      for (int s = 0; s < n; s++) {
        result.append(engine.evaluate(F.Times(scale, values[natural ? s : sequency(s, bits)])));
      }
      return result;
    }

    private static void butterflies(double[] x, EvalEngine engine) {
      for (int half = 1; half < x.length; half *= 2) {
        for (int start = 0; start < x.length; start += 2 * half) {
          for (int i = start; i < start + half; i++) {
            double a = x[i];
            double b = x[i + half];
            x[i] = a + b;
            x[i + half] = a - b;
          }
        }
        engine.checkTimeLimit();
      }
    }

    /** The row of the natural order with <code>s</code> sign changes. */
    private static int sequency(int s, int bits) {
      int gray = s ^ (s >> 1);
      int row = 0;
      for (int b = 0; b < bits; b++) {
        if ((gray & (1 << b)) != 0) {
          row |= 1 << (bits - 1 - b);
        }
      }
      return row;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean natural = false;
      if (ast.isAST2()) {
        IExpr option = ast.arg2();
        if (!option.isRuleAST() || option.first() != S.Method) {
          return F.NIL;
        }
        natural = option.second().isString("BitComplement");
        if (!natural && !option.second().isString("Sequency") && option.second() != S.Automatic) {
          return F.NIL;
        }
      }
      IAST data = array(ast.arg1());
      if (data == null || !data.forAllLeaves(e -> e.isNumericFunction())) {
        // `1` is `2`.
        return Errors.printMessage(ast.topHead(), "data",
            F.list(ast.arg1(), F.stringx("not a numerical array")), engine);
      }
      if (data.argSize() > MAX_LENGTH
          || (data.arg1().isList() && data.arg1().argSize() > MAX_LENGTH)) {
        return F.NIL;
      }
      final boolean order = natural;
      return separable(data, v -> transform(v, order, engine), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>DiscreteHilbertTransform(data)</code>: the periodic Hilbert transform of real data, which
   * multiplies the discrete Fourier transform by <code>-I</code> at the positive and by
   * <code>I</code> at the negative frequencies.
   */
  private static final class DiscreteHilbertTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST data = array(ast.arg1());
      // the rounding noise of values which cancel is taken relative to the data
      double largest = data == null ? Double.NaN : largestValue(data);
      if (Double.isNaN(largest)) {
        // `1` is `2`.
        return Errors.printMessage(ast.topHead(), "data",
            F.list(ast.arg1(), F.stringx("empty or not a real valued numerical array")), engine);
      }
      if (data.argSize() > MAX_LENGTH
          || (data.arg1().isList() && data.arg1().argSize() > MAX_LENGTH)) {
        return F.NIL;
      }
      return separable(data, v -> transform(v, 1.0e-10 * largest, engine), engine);
    }

    /** The largest absolute value of an array of real numbers, otherwise NaN. */
    private static double largestValue(IAST data) {
      if (!data.arg1().isList()) {
        double[] values = ClosedFormDistributions.doubles(data);
        return values == null ? Double.NaN : largest(values);
      }
      double result = 0.0;
      for (IExpr row : data) {
        double[] values = ClosedFormDistributions.doubles(row);
        if (values == null) {
          return Double.NaN;
        }
        result = Math.max(result, largest(values));
      }
      return result;
    }

    private static @AllowNIL IAST transform(IAST vector, double noise, EvalEngine engine) {
      double[] u = ClosedFormDistributions.doubles(vector);
      if (u == null) {
        return F.NIL;
      }
      int n = u.length;
      // the response to a unit impulse
      double[] kernel = new double[n];
      for (int m = 0; m < n; m++) {
        double sum = 0.0;
        for (int k = 1; 2 * k < n; k++) {
          sum += Math.sin(2.0 * Math.PI * (((long) k * m) % n) / n);
        }
        kernel[m] = 2.0 * sum / n;
        if ((m & 0xFF) == 0) {
          engine.checkTimeLimit();
        }
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int r = 0; r < n; r++) {
        double sum = 0.0;
        for (int s = 0; s < n; s++) {
          sum += u[s] * kernel[(r - s + n) % n];
        }
        result.append(Math.abs(sum) <= noise ? F.C0 : F.num(sum));
        if ((r & 0xFF) == 0) {
          engine.checkTimeLimit();
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // ---------------------------------------------------------------- frequency filters

  /**
   * The finite impulse response filters <code>LowpassFilter(data, w, n)</code>,
   * <code>HighpassFilter</code>, <code>BandpassFilter(data, {w1, w2}, n)</code> and
   * <code>BandstopFilter</code> with cutoff frequencies in radians per sample (divided by the
   * option <code>SampleRate</code>). The kernel of the length <code>n</code> is the ideal response
   * times a window, by default the exact Hamming window; the lowpass kernel is normalized to the sum
   * 1. A fourth argument is the window, a function which is sampled from <code>-1/2</code> to
   * <code>1/2</code> or the list of its <code>n</code> values.
   *
   * <p>
   * The default length <code>2*h + 1</code> follows from the distance of the cutoff frequencies from
   * <code>0</code>, <code>Pi</code> and each other, but isn't more than the length of the data, for a
   * matrix the number of its rows. The ends of the data are repeated unless the option
   * <code>Padding</code> says otherwise.
   */
  private static final class FrequencyFilter extends AbstractFunctionOptionEvaluator {
    /** Whether frequencies inside of the band <code>{w1, w2}</code> are given. */
    private final boolean band;
    /** Whether the filter removes the frequencies of the ideal lowpass or band. */
    private final boolean inverted;

    FrequencyFilter(boolean band, boolean inverted) {
      this.band = band;
      this.inverted = inverted;
    }

    private static boolean isExact(IExpr expr) {
      return !expr.isInexactNumber()
          && (!expr.isAST() || ((IAST) expr).forAll(e -> isExact(e)));
    }

    /**
     * The precision of the arguments if they contain numbers of an arbitrary precision and no
     * machine numbers, otherwise <code>0</code>.
     */
    private static long precision(IExpr arguments, EvalEngine engine) {
      if (arguments.has(x -> x.isMachineNumber(), false)
          || !arguments.has(x -> x.isInexactNumber(), false)) {
        return 0L;
      }
      double precision = engine.evaluate(F.unaryAST1(S.Precision, arguments)).evalfNaN();
      return precision > 0.0 && Double.isFinite(precision) ? (long) Math.ceil(precision) : 0L;
    }

    private static IExpr cutoff(IExpr frequency, double value, IExpr rate) {
      return value >= Math.PI ? S.Pi : EvalEngine.get().evaluate(F.Divide(frequency, rate));
    }

    /**
     * The length of the kernel which resolves the narrowest distance <code>d</code> of the cutoffs
     * from <code>0</code>, <code>Pi</code> and each other: <code>2*h + 1</code> with the even or
     * rounded down half length <code>h</code> next to <code>Pi/d</code>.
     */
    private int defaultLength(double low, double high, int length) {
      double distance = band ? Math.min(Math.min(low, Math.PI - high), high - low)
          : Math.min(high, Math.PI - high);
      if (!band && !inverted && high >= Math.PI) {
        // nothing is removed
        return 1;
      }
      double ratio = Math.PI / distance;
      if (!(distance > 0.0) || ratio > length) {
        return length;
      }
      double half = Math.rint(ratio);
      if (half % 2.0 != 0.0 && ratio >= half) {
        half++;
      }
      return (int) Math.min(length, 2.0 * Math.max(1.0, half) + 1.0);
    }

    /**
     * The values of a window, a function or a list of <code>n</code> values, at the <code>n</code>
     * points from <code>-1/2</code> to <code>1/2</code>.
     *
     * @return <code>null</code> if these aren't numbers
     */
    private static IExpr[] windowValues(IExpr window, int n, EvalEngine engine) {
      if (window.isList() && window.argSize() != n) {
        return null;
      }
      IExpr[] values = new IExpr[n];
      for (int j = 0; j < n; j++) {
        values[j] = window.isList() ? window.getAt(j + 1)
            : engine.evaluate(F.unaryAST1(window,
                n <= 1 ? F.C0 : F.QQ(2L * j - (n - 1), 2L * (n - 1))));
        if (!Double.isFinite(values[j].evalfNaN())) {
          return null;
        }
        engine.checkTimeLimit();
      }
      return values;
    }

    /** The exact Hamming window at the position <code>j</code> of <code>n</code>. */
    private static IExpr hamming(int n, int j) {
      return n <= 1 ? F.C1
          : F.Subtract(F.QQ(25, 46),
              F.Times(F.QQ(21, 46), F.Cos(F.Times(F.QQ(2L * j, n - 1), S.Pi))));
    }

    /**
     * The kernel of exact numbers or, for a <code>precision</code> greater than <code>0</code>, with
     * some digits more than it, see {@link #kernel(int, double, double, IExpr[])}.
     */
    private IExpr[] exactKernel(int n, IExpr low, IExpr high, IExpr[] windowValues,
        long precision, EvalEngine engine) {
      IExpr[] kernel = new IExpr[n];
      IASTAppendable sum = F.PlusAlloc(n);
      for (int j = 0; j < n; j++) {
        IExpr t = F.QQ(2L * j - (n - 1), 2);
        IExpr window = windowValues == null ? hamming(n, j) : windowValues[j];
        IExpr ideal = 2 * j == n - 1 ? F.Divide(F.Subtract(high, low), S.Pi)
            : F.Divide(F.Subtract(F.Sin(F.Times(high, t)), F.Sin(F.Times(low, t))),
                F.Times(S.Pi, t));
        if (inverted) {
          // the response of all frequencies, which is no unit impulse between two samples
          IExpr all = 2 * j == n - 1 ? F.C1
              : F.Divide(F.Sin(F.Times(S.Pi, t)), F.Times(S.Pi, t));
          ideal = F.Subtract(all, ideal);
        }
        IExpr value = F.Times(window, ideal);
        kernel[j] = engine.evaluate(precision > 0L ? F.N(value, precision + 5L) : value);
        sum.append(kernel[j]);
        engine.checkTimeLimit();
      }
      if (!band && !inverted) {
        IExpr total = engine.evaluate(sum.oneIdentity0());
        if (!total.isZero()) {
          for (int j = 0; j < n; j++) {
            kernel[j] = engine.evaluate(F.Divide(kernel[j], total));
          }
        }
      }
      return kernel;
    }

    private double[] kernel(int n, double low, double high, IExpr[] windowValues) {
      double[] kernel = new double[n];
      double sum = 0.0;
      for (int j = 0; j < n; j++) {
        double t = j - (n - 1) / 2.0;
        double window = windowValues != null ? windowValues[j].evalfNaN() : n <= 1 ? 1.0
            : 25.0 / 46.0 - 21.0 / 46.0 * Math.cos(2.0 * Math.PI * j / (n - 1.0));
        double ideal = t == 0.0 ? (high - low) / Math.PI
            : (Math.sin(high * t) - Math.sin(low * t)) / (Math.PI * t);
        if (inverted) {
          // Sin(Pi*t) is 0 at the integers and 1 or -1 halfway between them
          double all = t == 0.0 ? 1.0
              : (n & 1) == 1 ? 0.0
                  : (Math.floorMod((long) Math.floor(t), 2L) == 0 ? 1.0 : -1.0) / (Math.PI * t);
          ideal = all - ideal;
        }
        kernel[j] = window * ideal;
        sum += kernel[j];
      }
      if (!band && !inverted && Math.abs(sum) > 1.0e-15) {
        for (int j = 0; j < n; j++) {
          kernel[j] /= sum;
        }
      }
      return kernel;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      final IExpr rateExpr = options[1] == S.Automatic ? F.C1 : options[1];
      final double rate = rateExpr.evalfNaN();
      final SamplePadding padding = SamplePadding.of(options[0]);
      int order = 0;
      if (argSize >= 3 && ast.arg3() != S.Automatic) {
        order = ast.arg3().toIntDefault(0);
        if (order <= 0) {
          return F.NIL;
        }
      }
      if (padding == null) {
        return F.NIL;
      }
      IExpr frequencies = ast.arg2();
      if (band != frequencies.isList2()) {
        return F.NIL;
      }
      double low = band ? frequencies.first().evalfNaN() / rate : 0.0;
      double high = (band ? frequencies.second() : frequencies).evalfNaN() / rate;
      final IExpr input = ast.arg1().normal(false);
      final int[] dims = arrayDimensions(input);
      if (dims == null || !(rate > 0.0) || !Double.isFinite(low) || !Double.isFinite(high)) {
        return F.NIL;
      }
      if (low < 0.0 || high < 0.0) {
        // `1` should be a non-negative real number or a vector of such numbers.
        return Errors.printMessage(ast.topHead(), "freq", F.list(frequencies), engine);
      }
      // a cutoff above Pi, the highest frequency of samples, is Pi
      IExpr exactLow = band ? cutoff(frequencies.first(), low, rateExpr) : F.C0;
      IExpr exactHigh = cutoff(band ? frequencies.second() : frequencies, high, rateExpr);
      final double lowCut = Math.min(low, Math.PI);
      final double highCut = Math.min(high, Math.PI);
      final IAST data = (IAST) input;
      final int levels = dims.length;
      // the default kernel isn't longer than any level of the data
      final int shortest = java.util.Arrays.stream(dims).min().getAsInt();
      final int n = order > 0 ? order : defaultLength(lowCut, highCut, shortest);
      IExpr[] window = null;
      if (argSize >= 4 && ast.arg4() != S.Automatic) {
        if (n > MAX_PRODUCTS) {
          return F.NIL;
        }
        if (ast.arg4().isList() && ast.arg4().argSize() != n) {
          // The window size `1` and filter length `2` do not match.
          return Errors.printMessage(ast.topHead(), "winsize",
              F.list(F.ZZ(ast.arg4().argSize()), F.ZZ(n)), engine);
        }
        window = windowValues(ast.arg4(), n, engine);
        if (window == null) {
          return F.NIL;
        }
      }
      if (padding.isNone() && n > shortest) {
        // no output is inside of the data
        return withoutElements(dims, 0, n);
      }
      boolean exact = isExact(frequencies) && isExact(rateExpr) && isExact(data)
          && isExact(padding.constant())
          && (window == null || java.util.Arrays.stream(window).allMatch(w -> isExact(w)));
      long values = 1L;
      for (int dim : dims) {
        values *= dim;
      }
      // an exact coefficient of the normalized lowpass kernel contains the sum of all of them
      double width = (double) n * (!band && !inverted ? n + 1.0 : 1.0);
      // a pass along the next level multiplies the sums of the last one
      final double size = values * Math.pow(width, levels);
      final long precision = exact || (double) values * n > MAX_EXACT_SIZE ? 0L
          : precision(F.List(data, frequencies, rateExpr, padding.constant().orElse(F.C0),
              window == null ? F.CEmptyList : F.List(window)), engine);
      if ((exact && size <= MAX_EXACT_SIZE) || precision > 0L) {
        IExpr[] kernel = exactKernel(n, exactLow, exactHigh, window, precision, engine);
        double[] none = null;
        return separable(data, vector -> convolve(vector, n, j -> kernel[j], none, padding, engine),
            engine);
      }
      boolean numeric = isNumeric(data);
      double products = (double) values * n * (numeric ? levels : Math.pow(n, levels - 1.0));
      if (products > (numeric ? MAX_PRODUCTS : MAX_SYMBOLIC_PRODUCTS)) {
        // A filter of length `1` is too long for `2` values.
        return Errors.printMessage(ast.topHead(), "filterlen",
            F.list(F.ZZ(n), F.ZZ(values)), engine);
      }
      double[] kernel = kernel(n, lowCut, highCut, window);
      return separable(data,
          vector -> convolve(vector, n, j -> F.num(kernel[j]), kernel, padding, engine), engine);
    }

    /** Whether all values of an array are real numbers. */
    private static boolean isNumeric(IAST data) {
      if (!data.arg1().isList()) {
        return ClosedFormDistributions.doubles(data) != null;
      }
      return data.forAll(row -> isNumeric((IAST) row));
    }

    /**
     * The array of the sums of <code>n</code> elements inside of an array which is shorter than
     * <code>n</code> in one of its levels.
     */
    private static IAST withoutElements(int[] dims, int level, int n) {
      final int length = Math.max(0, dims[level] - n + 1);
      IASTAppendable result = F.ListAlloc(length);
      for (int i = 0; i < length; i++) {
        result.append(withoutElements(dims, level + 1, n));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.Padding, S.SampleRate},
          new IExpr[] {S.Automatic, S.Automatic});
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * The sums <code>Sum(kernel(j)*data(m+j-Floor(n/2)))</code> with the values of
   * <code>padding</code> beyond the ends of the data, in machine numbers for real data and
   * symbolically otherwise.
   */
  private static IAST convolve(IAST data, int n, IntFunction<IExpr> coefficient, double[] kernel,
      SamplePadding padding, EvalEngine engine) {
    int length = data.argSize();
    // without padding only the sums inside of the data
    int first = padding.isNone() ? n / 2 : 0;
    int last = padding.isNone() ? length - n + n / 2 : length - 1;
    double constant = padding.constant().isPresent() ? padding.constant().evalfNaN() : 0.0;
    // without a kernel of machine numbers the sums are exact or symbolic
    double[] values = kernel == null || Double.isNaN(constant) ? null
        : ClosedFormDistributions.doubles(data);
    IASTAppendable result = F.ListAlloc(length);
    for (int m = first; m <= last; m++) {
      if (values != null) {
        double sum = 0.0;
        for (int j = 0; j < n; j++) {
          int index = padding.index(m + j - n / 2, length);
          sum += kernel[j] * (index < 0 ? constant : values[index]);
        }
        result.append(F.num(sum));
      } else {
        IASTAppendable sum = F.PlusAlloc(n);
        for (int j = 0; j < n; j++) {
          sum.append(F.Times(coefficient.apply(j), padding.value(data, m + j - n / 2)));
        }
        result.append(engine.evaluate(sum.oneIdentity0()));
      }
      engine.checkTimeLimit();
    }
    return result;
  }

  // ---------------------------------------------------------------- local filters

  /**
   * <code>WienerFilter(data, r, noise)</code>: each element <code>x</code> becomes
   * <code>m + Max(0, v - noise)/v*(x - m)</code> with the mean <code>m</code> and the variance
   * <code>v</code> of the elements up to <code>r</code> places away; <code>noise</code> is the mean
   * of the local variances by default.
   */
  private static final class WienerFilter extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean automaticNoise = ast.argSize() < 3 || ast.arg3() == S.Automatic;
      if (!automaticNoise
          && !(ast.arg3().isNumericFunction(true) && ast.arg3().evalfNaN() >= 0.0)) {
        // an exact constant like Sqrt(2) is a noise level too
        // Expecting a non-negative real number or Automatic instead of `1`.
        return Errors.printMessage(S.WienerFilter, "nsinv", F.list(ast.arg3()), engine);
      }
      IAST data = array(ast.arg1());
      int radius = ast.arg2().toIntDefault(-1);
      if (data == null || radius < 0) {
        return F.NIL;
      }
      boolean matrix = data.arg1().isList();
      double[][] rows = new double[matrix ? data.argSize() : 1][];
      for (int i = 0; i < rows.length; i++) {
        rows[i] = ClosedFormDistributions.doubles(matrix ? data.get(i + 1) : data);
        if (rows[i] == null) {
          return F.NIL;
        }
      }
      int height = rows.length;
      int width = rows[0].length;
      int rowRadius = matrix ? radius : 0;
      int columnRadius = radius;
      if ((double) height * width * (2.0 * rowRadius + 1) * (2.0 * columnRadius + 1)
          > MAX_PRODUCTS) {
        // A filter of length `1` is too long for `2` values.
        return Errors.printMessage(ast.topHead(), "filterlen",
            F.list(F.ZZ(2L * radius + 1), F.ZZ((long) height * width)), engine);
      }
      double[][] means = new double[height][width];
      double[][] variances = new double[height][width];
      double total = 0.0;
      for (int y = 0; y < height; y++) {
        engine.checkTimeLimit();
        for (int x = 0; x < width; x++) {
          double sum = 0.0;
          double squares = 0.0;
          int count = 0;
          // differences to the element itself, so that a large offset of the data does not cancel
          double reference = rows[y][x];
          // the ends of the data are repeated
          for (int i = y - rowRadius; i <= y + rowRadius; i++) {
            for (int j = x - columnRadius; j <= x + columnRadius; j++) {
              double value = rows[Math.min(Math.max(i, 0), height - 1)][Math.min(Math.max(j, 0),
                  width - 1)] - reference;
              sum += value;
              squares += value * value;
              count++;
            }
          }
          engine.checkTimeLimit();
          double mean = sum / count;
          means[y][x] = reference + mean;
          variances[y][x] = Math.max(0.0, squares / count - mean * mean);
          total += variances[y][x];
        }
      }
      double noise =
          automaticNoise ? total / ((double) height * width) : ast.arg3().evalfNaN();
      if (!(noise >= 0.0)) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(height);
      for (int y = 0; y < height; y++) {
        double[] filtered = new double[width];
        for (int x = 0; x < width; x++) {
          double v = variances[y][x];
          filtered[x] = v > 0.0
              ? means[y][x] + Math.max(v - noise, 0.0) / v * (rows[y][x] - means[y][x])
              : means[y][x];
        }
        result.append(ClosedFormDistributions.reals(filtered));
      }
      return matrix ? result : result.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>GaborFilter(data, r, k, phi)</code>: the convolution of a vector or a matrix with
   * <code>GaborMatrix(r, k, phi)</code>, the ends of the data repeated.
   */
  private static final class GaborFilter extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST data = array(ast.arg1());
      if (data == null) {
        return F.NIL;
      }
      boolean matrix = data.arg1().isList();
      if (!ast.arg3().isList() || ast.arg3().argSize() != (matrix ? 2 : 1)) {
        return F.NIL;
      }
      IExpr kernel = engine.evaluate(ast.isAST3()
          ? F.binaryAST2(S.GaborMatrix, ast.arg2(), ast.arg3())
          : F.ternaryAST3(S.GaborMatrix, ast.arg2(), ast.arg3(), ast.arg4()));
      if (!kernel.isList() || kernel.argSize() % 2 == 0) {
        return F.NIL;
      }
      int side = kernel.argSize();
      double[][] k = new double[matrix ? side : 1][];
      for (int i = 0; i < k.length; i++) {
        k[i] = ClosedFormDistributions.doubles(matrix ? ((IAST) kernel).get(i + 1) : kernel);
        if (k[i] == null) {
          return F.NIL;
        }
      }
      int height = matrix ? data.argSize() : 1;
      int width = matrix ? data.arg1().argSize() : data.argSize();
      double[][] rows = new double[height][];
      for (int i = 0; i < height; i++) {
        rows[i] = ClosedFormDistributions.doubles(matrix ? data.get(i + 1) : data);
        if (rows[i] == null) {
          return symbolic(data, k, matrix, engine);
        }
      }
      double scale = 0.0;
      for (double[] row : rows) {
        scale = Math.max(scale, largest(row));
      }
      if ((double) height * width * k.length * k[0].length > MAX_PRODUCTS) {
        // A filter of length `1` is too long for `2` values.
        return Errors.printMessage(ast.topHead(), "filterlen",
            F.list(F.ZZ(side), F.ZZ((long) height * width)), engine);
      }
      int vertical = matrix ? side / 2 : 0;
      int horizontal = k[0].length / 2;
      IASTAppendable result = F.ListAlloc(height);
      for (int y = 0; y < height; y++) {
        double[] filtered = new double[width];
        for (int x = 0; x < width; x++) {
          double sum = 0.0;
          for (int i = 0; i < k.length; i++) {
            int row = Math.min(Math.max(y - (i - vertical), 0), height - 1);
            for (int j = 0; j < k[i].length; j++) {
              sum += k[i][j] * rows[row][Math.min(Math.max(x - (j - horizontal), 0), width - 1)];
            }
          }
          // rounding noise of values which cancel
          filtered[x] = Math.abs(sum) <= 1.0e-15 * scale ? 0.0 : sum;
          engine.checkTimeLimit();
        }
        result.append(ClosedFormDistributions.reals(filtered));
      }
      return matrix ? result : result.arg1();
    }

    /** The convolution of symbolic data with the kernel. */
    private static @AllowNIL IExpr symbolic(IAST data, double[][] k, boolean matrix,
        EvalEngine engine) {
      int height = matrix ? data.argSize() : 1;
      int width = matrix ? data.arg1().argSize() : data.argSize();
      if ((long) height * width * k.length * k[0].length > MAX_SYMBOLIC_PRODUCTS) {
        return F.NIL;
      }
      int vertical = matrix ? k.length / 2 : 0;
      int horizontal = k[0].length / 2;
      IASTAppendable result = F.ListAlloc(height);
      for (int y = 0; y < height; y++) {
        IASTAppendable filtered = F.ListAlloc(width);
        for (int x = 0; x < width; x++) {
          IASTAppendable sum = F.PlusAlloc(k.length * k[0].length);
          for (int i = 0; i < k.length; i++) {
            int row = Math.min(Math.max(y - (i - vertical), 0), height - 1);
            IAST values = matrix ? (IAST) data.get(row + 1) : data;
            for (int j = 0; j < k[i].length; j++) {
              int column = Math.min(Math.max(x - (j - horizontal), 0), width - 1);
              sum.append(F.Times(F.num(k[i][j]), values.get(column + 1)));
            }
          }
          filtered.append(engine.evaluate(sum));
          engine.checkTimeLimit();
        }
        result.append(filtered);
      }
      return matrix ? result : result.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class Initializer {
    private static void init() {
      S.DiscreteHadamardTransform.setEvaluator(new DiscreteHadamardTransform());
      S.DiscreteHilbertTransform.setEvaluator(new DiscreteHilbertTransform());
      S.LowpassFilter.setEvaluator(new FrequencyFilter(false, false));
      S.HighpassFilter.setEvaluator(new FrequencyFilter(false, true));
      S.BandpassFilter.setEvaluator(new FrequencyFilter(true, false));
      S.BandstopFilter.setEvaluator(new FrequencyFilter(true, true));
      S.WienerFilter.setEvaluator(new WienerFilter());
      S.GaborFilter.setEvaluator(new GaborFilter());
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
