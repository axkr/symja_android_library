package org.matheclipse.core.builtin;

import java.math.BigInteger;
import java.util.Arrays;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.linalg.SymmetricEigenvalues;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.reflection.system.SpectralFunctions;

/**
 * Kernels of filters with a finite impulse response: <code>LeastSquaresFilterKernel</code>,
 * <code>EquirippleFilterKernel</code> and <code>FrequencySamplingFilterKernel</code>. A kernel is a
 * list of <code>n</code> values, which <code>ListConvolve</code> applies to data; the frequencies
 * are radians per sample between <code>0</code> and <code>Pi</code>.
 *
 * <p>
 * The value <code>k = 0..n-1</code> of a kernel belongs to the time <code>t = k - (n-1)/2</code>.
 */
public final class FilterKernels {

  /** The largest length of a kernel. */
  private static final int MAX_LENGTH = 1 << 13;

  /** The largest length of the kernels whose values take quadratic time each. */
  private static final int MAX_FIT_LENGTH = 1 << 11;

  private static class Initializer {
    private static void init() {
      S.LeastSquaresFilterKernel.setEvaluator(new LeastSquaresFilterKernel());
      S.EquirippleFilterKernel.setEvaluator(new EquirippleFilterKernel());
      S.FrequencySamplingFilterKernel.setEvaluator(new FrequencySamplingFilterKernel());
    }
  }

  /** The common part of the filter kernels: their messages and the precision of the values. */
  private abstract static class AbstractFilterKernel extends AbstractFunctionEvaluator {

    private static final IBuiltInSymbol[] OPTIONS = {S.WorkingPrecision};

    /** The name of an option of this function alone, or <code>null</code>. */
    private final String optionName;
    private final IExpr optionDefault;

    /** The least and the largest number of arguments without the options. */
    private final int[] positionalArguments;

    AbstractFilterKernel(int[] positionalArguments, String optionName, IExpr optionDefault) {
      this.positionalArguments = positionalArguments;
      this.optionName = optionName;
      this.optionDefault = optionDefault;
    }

    /**
     * @param argSize the number of arguments without the options
     * @param workingPrecision the value of the option <code>WorkingPrecision</code>
     * @param option the value of the other option of this function
     */
    abstract @AllowNIL IExpr kernel(IAST ast, int argSize, IExpr workingPrecision, IExpr option,
        EvalEngine engine);

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
      IExpr option = optionDefault;
      IASTAppendable call = ast.copyAppendable();
      for (int i = ast.argSize(); i > 1 && ast.get(i).isRuleAST(); i--) {
        if (optionName != null && ast.get(i).first().isString(optionName)) {
          option = ast.get(i).second();
          call.remove(i);
        }
      }
      final IExpr[] options = new IExpr[1];
      final int argSize = determineOptions(options, call, call.argSize(),
          positionalArguments, OPTIONS, engine);
      if (argSize == UNKNOWN_OPTION || argSize > positionalArguments[1]
          || !isWorkingPrecision(options[0])) {
        return F.NIL;
      }
      return kernel(call, argSize, options[0], option, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      final IAST workingPrecision = F.Rule(S.WorkingPrecision, S.MachinePrecision);
      setOptions(newSymbol, optionName == null ? F.list(workingPrecision)
          : F.list(F.Rule(F.stringx(optionName), optionDefault), workingPrecision));
      newSymbol.putMessage(IPatternMatcher.SET, "spec",
          F.stringx("`1` is not a valid filter specification."));
      newSymbol.putMessage(IPatternMatcher.SET, "conv", F.stringx(
          "The exchange of the extremal frequencies did not converge; "
              + "try another length or other band edges."));
      newSymbol.putMessage(IPatternMatcher.SET, "odd",
          F.stringx("A kernel for bands with transitions between them needs an odd length."));
      newSymbol.putMessage(IPatternMatcher.SET, "nyq",
          F.stringx("A kernel of an even length needs the amplitude 0 at the frequency Pi."));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // with the options
      return new int[] {positionalArguments[0], positionalArguments[1] + 2};
    }

    static @AllowNIL IExpr invalidSpecification(IAST ast, EvalEngine engine) {
      // `1` is not a valid filter specification.
      return Errors.printMessage(ast.topHead(), "spec", F.list(ast.arg1()), engine);
    }

    /** The length of the kernel or <code>-1</code>. */
    static int length(IExpr n, int maximum) {
      final int length = n.toIntDefault(-1);
      return length < 1 || length > maximum ? -1 : length;
    }

    /** The exact values as numbers of the <code>WorkingPrecision</code>. */
    static @AllowNIL IExpr values(IExpr[] exact, IExpr workingPrecision, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(exact.length);
      final long digits =
          workingPrecision.isInfinity() ? -1L : workingPrecision.toLongDefault(0L);
      for (IExpr value : exact) {
        engine.checkTimeLimit();
        IExpr number = engine.evaluate(value);
        if (digits == 0L) {
          number = engine.evalN(number);
        } else if (digits > 0L) {
          number = engine.evaluate(F.N(number, digits));
        }
        if (digits >= 0L && !number.isReal()) {
          return F.NIL;
        }
        result.append(number);
      }
      return result;
    }

    static boolean isWorkingPrecision(IExpr option) {
      return option == S.MachinePrecision || option == S.Automatic || option.isInfinity()
          || option.toLongDefault(0L) > 0L;
    }

    static IAST numbers(double[] values) {
      return F.mapRange(0, values.length, i -> F.num(values[i]));
    }

    /** The finite real values of a list, or <code>null</code>. */
    static double[] doubles(IExpr list) {
      if (!list.isList() || list.argSize() == 0) {
        return null;
      }
      double[] values = new double[list.argSize()];
      for (int i = 0; i < values.length; i++) {
        final IExpr x = list.getAt(i + 1);
        values[i] = x.isList() ? Double.NaN : x.evalfNaN();
        if (!Double.isFinite(values[i])) {
          return null;
        }
      }
      return values;
    }

    /** Whether the frequencies ascend between <code>0</code> and <code>Pi</code>. */
    static boolean isAscending(double[] frequencies) {
      double last = 0.0;
      for (double w : frequencies) {
        if (!(w >= last)) {
          return false;
        }
        last = w;
      }
      return last <= Math.PI * (1.0 + 1.0e-15);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * The bands <code>{{w1, w2}, {w3, w4}, ...}</code> with their amplitudes
   * <code>{a1, a2, ...}</code>, where a pair <code>{a, b}</code> is an amplitude which changes from
   * one end of the band to the other, and optional weights.
   */
  private static final class Bands {
    /** the edges of the bands, two for each */
    final double[] edges;
    /** the amplitudes at the edges */
    final double[] amplitudes;
    final double[] weights;

    private Bands(int count) {
      edges = new double[2 * count];
      amplitudes = new double[2 * count];
      weights = new double[count];
      Arrays.fill(weights, 1.0);
    }

    int count() {
      return weights.length;
    }

    /** @return <code>null</code> if <code>spec</code> doesn't have this form */
    static Bands of(IExpr spec, boolean linearAmplitudes) {
      if (!(spec.isList2() || spec.isList3()) || !spec.first().isList()
          || !spec.second().isList() || spec.first().argSize() == 0
          || spec.first().argSize() != spec.second().argSize()) {
        return null;
      }
      final int count = spec.first().argSize();
      final Bands bands = new Bands(count);
      for (int i = 0; i < count; i++) {
        final IExpr band = spec.first().getAt(i + 1);
        final IExpr amplitude = spec.second().getAt(i + 1);
        final double[] ends = AbstractFilterKernel.doubles(band);
        double[] values = AbstractFilterKernel.doubles(F.list(amplitude));
        if (values == null && linearAmplitudes && amplitude.isList2()) {
          values = AbstractFilterKernel.doubles(amplitude);
        }
        if (ends == null || ends.length != 2 || values == null || !(ends[0] < ends[1])) {
          return null;
        }
        bands.edges[2 * i] = ends[0];
        bands.edges[2 * i + 1] = Math.min(ends[1], ends[1] > Math.PI * (1.0 + 1.0e-15)
            ? Double.POSITIVE_INFINITY : Math.PI);
        bands.amplitudes[2 * i] = values[0];
        bands.amplitudes[2 * i + 1] = values[values.length - 1];
      }
      if (!AbstractFilterKernel.isAscending(bands.edges)) {
        return null;
      }
      if (spec.isList3()) {
        final double[] weights = AbstractFilterKernel.doubles(spec.getAt(3));
        if (weights == null || weights.length != count
            || Arrays.stream(weights).anyMatch(w -> !(w > 0.0))) {
          return null;
        }
        System.arraycopy(weights, 0, bands.weights, 0, count);
      }
      return bands;
    }
  }

  /**
   * <code>LeastSquaresFilterKernel({"type", spec}, n)</code> - the <code>n</code> values of the
   * impulse response with the least mean squared error of the frequency response, which are the
   * values of the ideal impulse response. The types with their specifications are
   * <code>"Lowpass"</code> and <code>"Highpass"</code> with the cutoff <code>wc</code>,
   * <code>"Bandpass"</code> and <code>"Bandstop"</code> with <code>{w1, w2}</code> or the center
   * and the quality factor <code>{{w, q}}</code>, <code>"Multiband"</code> with <code>{w1, ..},
   * {a1, a2, ..}</code>, where <code>a1</code> is the amplitude up to <code>w1</code> and the last
   * one the amplitude up to <code>Pi</code>, and <code>"Differentiator"</code> and
   * <code>"Hilbert"</code> with the cutoff <code>wc</code>. <code>LeastSquaresFilterKernel({{w1,
   * ..}, {a1, a2, ..}}, n)</code> is the type <code>"Multiband"</code>.
   *
   * <p>
   * <code>LeastSquaresFilterKernel({{{w1, w2}, {w3, w4}, ..}, {a1, a2, ..}, {c1, c2, ..}},
   * n)</code> takes the error with the weights <code>c1, c2, ..</code> in the bands only, not in
   * the transitions between them.
   */
  private static final class LeastSquaresFilterKernel extends AbstractFilterKernel {
    LeastSquaresFilterKernel() {
      super(ARGS_2_2, null, F.NIL);
    }

    @Override
    @AllowNIL
    IExpr kernel(IAST ast, int argSize, IExpr workingPrecision, IExpr option, EvalEngine engine) {
      final IExpr spec = ast.arg1();
      final int n = length(ast.arg2(), MAX_LENGTH);
      if (!spec.isList() || n < 0) {
        return F.NIL;
      }
      if (spec.isEmptyList() || spec.first().isEmptyList()) {
        return invalidSpecification(ast, engine);
      }
      final IExpr first = spec.first();
      if (first.isList() && first.first().isList()) {
        final Bands bands = Bands.of(spec, true);
        if (bands == null) {
          return invalidSpecification(ast, engine);
        }
        if (n % 2 == 0) {
          // A kernel for bands with transitions between them needs an odd length.
          return Errors.printMessage(S.LeastSquaresFilterKernel, "odd", F.CEmptyList, engine);
        }
        if (n > MAX_FIT_LENGTH
            || (workingPrecision != S.MachinePrecision && workingPrecision != S.Automatic)) {
          return F.NIL;
        }
        final double[] kernel = fit(bands, n, engine);
        return kernel == null ? F.NIL : numbers(kernel);
      }
      String type = "Multiband";
      IExpr value = spec;
      if (first.isString()) {
        type = first.toString();
        if (type.equals("Multiband") && spec.isList3()) {
          value = ((IAST) spec).rest();
        } else if (spec.isList2()) {
          value = spec.second();
        } else {
          return invalidSpecification(ast, engine);
        }
      }
      final IExpr[] exact = new IExpr[n];
      if (type.equals("Differentiator") || type.equals("Hilbert")) {
        if (!isFrequencies(F.list(value), workingPrecision)) {
          return invalidSpecification(ast, engine);
        }
        for (int k = 0; k < n; k++) {
          exact[k] = antisymmetric(type.equals("Hilbert"), value, F.QQ(2L * k - (n - 1), 2));
        }
      } else {
        final IAST steps = steps(type, value);
        if (steps.isNIL() || !isFrequencies(steps.arg1(), workingPrecision)) {
          return invalidSpecification(ast, engine);
        }
        for (int k = 0; k < n; k++) {
          exact[k] = steps((IAST) steps.arg1(), (IAST) steps.arg2(), F.QQ(2L * k - (n - 1), 2));
        }
      }
      return values(exact, workingPrecision, engine);
    }

    /** Symbolic frequencies are possible for exact values only. */
    private static boolean isFrequencies(IExpr list, IExpr workingPrecision) {
      final double[] frequencies = doubles(list);
      return frequencies != null ? isAscending(frequencies) && frequencies[0] >= 0.0
          : workingPrecision.isInfinity()
              && ((IAST) list).forAll(x -> !x.isList() && !x.isString());
    }

    /** The specification as the type <code>"Multiband"</code>, or {@link F#NIL}. */
    private static @AllowNIL IAST steps(String type, IExpr value) {
      switch (type) {
        case "Lowpass":
          return value.isList() ? F.NIL : F.list(F.list(value), F.list(F.C1, F.C0));
        case "Highpass":
          return value.isList() ? F.NIL : F.list(F.list(value), F.list(F.C0, F.C1));
        case "Bandpass":
        case "Bandstop": {
          IExpr edges = value;
          if (value.isList1() && value.first().isList2()) {
            // w1*w2 == w^2 and w2-w1 == w/q
            final IExpr w = value.first().first();
            final IExpr half = F.Power(F.Times(F.C2, value.first().second()), F.CN1);
            final IExpr root = F.Sqrt(F.Plus(F.C1, F.Sqr(half)));
            edges = F.eval(F.list(F.Times(w, F.Subtract(root, half)),
                F.Times(w, F.Plus(root, half))));
          }
          if (!edges.isList2()) {
            return F.NIL;
          }
          return F.list(edges, type.equals("Bandpass") ? F.list(F.C0, F.C1, F.C0)
              : F.list(F.C1, F.C0, F.C1));
        }
        case "Multiband":
          return value.isList2() && value.first().isList() && value.first().argSize() > 0
              && value.second().isList()
              && value.second().argSize() == value.first().argSize() + 1 ? (IAST) value : F.NIL;
        default:
          return F.NIL;
      }
    }

    /** The impulse response of the piecewise constant amplitudes. */
    private static IExpr steps(IAST frequencies, IAST amplitudes, IExpr t) {
      IASTAppendable sum = F.PlusAlloc(frequencies.argSize() + 1);
      for (int i = 1; i <= amplitudes.argSize(); i++) {
        final IExpr w = i <= frequencies.argSize() ? frequencies.get(i) : S.Pi;
        final IExpr step = i < amplitudes.argSize()
            ? F.Subtract(amplitudes.get(i), amplitudes.get(i + 1)) : amplitudes.get(i);
        sum.append(F.Times(step, t.isZero() ? w : F.Divide(F.Sin(F.Times(w, t)), t)));
      }
      return F.Divide(sum, S.Pi);
    }

    /**
     * The impulse response of the Hilbert transform, <code>-I*Sign(w)</code>, or of the derivative,
     * <code>I*w</code>, for frequencies up to <code>wc</code>.
     */
    private static IExpr antisymmetric(boolean hilbert, IExpr wc, IExpr t) {
      if (t.isZero()) {
        return F.C0;
      }
      final IExpr angle = F.Times(wc, t);
      return hilbert ? F.Divide(F.Subtract(F.C1, F.Cos(angle)), F.Times(S.Pi, t))
          : F.Divide(F.Subtract(F.Times(angle, F.Cos(angle)), F.Sin(angle)),
              F.Times(S.Pi, F.Sqr(t)));
    }

    /** <code>Integrate(Cos(k*w), {w, a, b})</code> */
    private static double cosine(double k, double a, double b) {
      return k == 0.0 ? b - a : (Math.sin(k * b) - Math.sin(k * a)) / k;
    }

    /** <code>Integrate((w-a)*Cos(k*w), {w, a, b})</code> */
    private static double ramp(double k, double a, double b) {
      return k == 0.0 ? 0.5 * (b - a) * (b - a)
          : (b - a) * Math.sin(k * b) / k + (Math.cos(k * b) - Math.cos(k * a)) / (k * k);
    }

    /**
     * The coefficients <code>c(k)</code> of <code>Sum(c(k)*Cos(k*w))</code> with the least weighted
     * squared error in the bands, by the normal equations.
     */
    private static double[] fit(Bands bands, int n, EvalEngine engine) {
      final int m = (n - 1) / 2;
      final double[] products = new double[n];
      final double[] right = new double[m + 1];
      for (int i = 0; i < bands.count(); i++) {
        final double a = bands.edges[2 * i];
        final double b = bands.edges[2 * i + 1];
        final double weight = bands.weights[i];
        final double amplitude = bands.amplitudes[2 * i];
        final double slope = (bands.amplitudes[2 * i + 1] - amplitude) / (b - a);
        for (int k = 0; k < n; k++) {
          products[k] += 0.5 * weight * cosine(k, a, b);
          if (k <= m) {
            right[k] += weight * (amplitude * cosine(k, a, b) + slope * ramp(k, a, b));
          }
        }
      }
      final double[][] matrix = new double[m + 1][m + 1];
      for (int i = 0; i <= m; i++) {
        for (int j = 0; j <= m; j++) {
          matrix[i][j] = products[Math.abs(i - j)] + products[i + j];
        }
      }
      final double[] c = solve(matrix, right, engine);
      if (c == null) {
        return null;
      }
      final double[] kernel = new double[n];
      for (int k = 0; k <= m; k++) {
        kernel[m - k] = kernel[m + k] = k == 0 ? c[0] : 0.5 * c[k];
      }
      return kernel;
    }

    /** The solution of least norm of the symmetric system, which may be nearly singular. */
    private static double[] solve(double[][] matrix, double[] right, EvalEngine engine) {
      final SymmetricEigenvalues eigen = SymmetricEigenvalues.of(matrix, engine);
      return eigen == null ? null : eigen.solve(right);
    }
  }

  /**
   * <code>EquirippleFilterKernel({{{w1, w2}, {w3, w4}, ..}, {a1, a2, ..}}, n)</code> - the
   * <code>n</code> values of the impulse response with the least maximal error in the bands, by the
   * exchange of the extremal frequencies of Parks and McClellan; a third list gives the weights of
   * the errors. <code>EquirippleFilterKernel({"type", bands, amplitudes, weights}, n)</code> has one of
   * the types <code>"Multiband"</code>, <code>"Differentiator"</code>, where the response is the
   * amplitude times <code>w/(2*Pi)</code> and the weights of the bands with an amplitude other than
   * <code>0</code> are divided by it, and <code>"Hilbert"</code>.
   */
  private static final class EquirippleFilterKernel extends AbstractFilterKernel {
    EquirippleFilterKernel() {
      super(ARGS_2_2, "GridDensity", F.ZZ(16));
    }

    @Override
    @AllowNIL
    IExpr kernel(IAST ast, int argSize, IExpr workingPrecision, IExpr option, EvalEngine engine) {
      IExpr spec = ast.arg1();
      final int n = length(ast.arg2(), MAX_FIT_LENGTH);
      final int density = option.toIntDefault(-1);
      if (!spec.isList() || n < 3 || density < 1 || density > 1024
          || (workingPrecision != S.MachinePrecision && workingPrecision != S.Automatic)) {
        return F.NIL;
      }
      String type = "Multiband";
      if (spec.argSize() > 0 && spec.first().isString()) {
        type = spec.first().toString();
        spec = ((IAST) spec).rest();
      }
      final boolean known =
          type.equals("Multiband") || type.equals("Differentiator") || type.equals("Hilbert");
      final Bands bands = known ? Bands.of(spec, false) : null;
      if (bands == null) {
        return invalidSpecification(ast, engine);
      }
      final double[] kernel = new Exchange(bands, type, n, density).kernel(engine);
      if (kernel == null) {
        // The exchange of the extremal frequencies did not converge; ...
        return Errors.printMessage(S.EquirippleFilterKernel, "conv", F.CEmptyList, engine);
      }
      return numbers(kernel);
    }
  }

  /**
   * The exchange algorithm for <code>A(w) = q(w)*Sum(c(k)*Cos(k*w), {k, 0, r-1})</code>, where
   * <code>q(w)</code> is <code>1</code>, <code>Cos(w/2)</code>, <code>Sin(w)</code> or
   * <code>Sin(w/2)</code> for a symmetric kernel of odd or even length and an antisymmetric one of
   * odd or even length.
   */
  private static final class Exchange {
    /** The largest number of exchanges. */
    private static final int MAX_STEPS = 100;

    private final int n;
    private final boolean symmetric;
    /** the number of cosines */
    private final int r;
    /** the frequencies of the grid with the wanted values and weights of the sum of cosines */
    private double[] grid;
    private double[] wanted;
    private double[] weight;
    /** whether the point begins or ends a band */
    private boolean[] begins;
    private int size = 0;
    /** the cosines of the extremal frequencies, the weights of the interpolation and its values */
    private final double[] x;
    private final double[] coefficient;
    private final double[] y;

    Exchange(Bands bands, String type, int n, int density) {
      this.n = n;
      this.symmetric = type.equals("Multiband");
      this.r = symmetric ? (n + 1) / 2 : n / 2;
      this.x = new double[r + 1];
      this.coefficient = new double[r + 1];
      this.y = new double[r + 1];
      final double step = Math.PI / (density * (double) r);
      int capacity = 0;
      for (int i = 0; i < bands.count(); i++) {
        capacity += (int) ((bands.edges[2 * i + 1] - bands.edges[2 * i]) / step) + 3;
      }
      grid = new double[capacity];
      wanted = new double[capacity];
      weight = new double[capacity];
      begins = new boolean[capacity + 1];
      for (int i = 0; i < bands.count(); i++) {
        double a = bands.edges[2 * i];
        double b = bands.edges[2 * i + 1];
        // the factor vanishes at an end of the frequencies
        if (!symmetric) {
          a = Math.max(a, step);
        }
        if (symmetric == (n % 2 == 0)) {
          b = Math.min(b, Math.PI - step);
        }
        if (!(a < b)) {
          continue;
        }
        final int count = Math.max(1, (int) Math.rint((b - a) / step));
        begins[size] = true;
        for (int j = 0; j <= count; j++) {
          final double w = j == count ? b : a + j * (b - a) / count;
          final double q = factor(w);
          double value = bands.amplitudes[2 * i];
          double c = bands.weights[i];
          if (type.equals("Differentiator") && value != 0.0) {
            final double f = w / (2.0 * Math.PI);
            value *= f;
            c /= f;
          }
          grid[size] = w;
          wanted[size] = value / q;
          weight[size] = c * q;
          size++;
        }
      }
      begins[size] = true;
    }

    private double factor(double w) {
      if (n % 2 == 0) {
        return symmetric ? Math.cos(0.5 * w) : Math.sin(0.5 * w);
      }
      return symmetric ? 1.0 : Math.sin(w);
    }

    /** @return <code>null</code> if the exchange fails */
    double[] kernel(EvalEngine engine) {
      if (size < r + 1) {
        return null;
      }
      int[] extremal = new int[r + 1];
      for (int i = 0; i <= r; i++) {
        extremal[i] = (int) ((long) i * (size - 1) / r);
      }
      double[] error = new double[size];
      for (int step = 0; step < MAX_STEPS; step++) {
        engine.checkTimeLimit();
        final double deviation = Math.abs(interpolate(extremal));
        double maximum = 0.0;
        for (int i = 0; i < size; i++) {
          error[i] = weight[i] * (wanted[i] - value(Math.cos(grid[i])));
          maximum = Math.max(maximum, Math.abs(error[i]));
        }
        if (!Double.isFinite(maximum) || !Double.isFinite(deviation)) {
          return null;
        }
        if (maximum - deviation <= 1.0e-10 * maximum + 1.0e-14) {
          return values();
        }
        final int[] next = extrema(error);
        if (next == null) {
          return null;
        }
        if (Arrays.equals(next, extremal)) {
          // no better set on this grid but for rounding errors
          return maximum - deviation <= 1.0e-4 * maximum ? values() : null;
        }
        extremal = next;
      }
      return null;
    }

    /**
     * The polynomial in <code>Cos(w)</code> whose weighted errors at the extremal frequencies have
     * the same size and alternating signs.
     *
     * @return this error
     */
    private double interpolate(int[] extremal) {
      final double[] logarithm = new double[r + 1];
      final double[] signs = new double[r + 1];
      double least = Double.POSITIVE_INFINITY;
      for (int i = 0; i <= r; i++) {
        x[i] = Math.cos(grid[extremal[i]]);
      }
      for (int i = 0; i <= r; i++) {
        double sum = 0.0;
        double s = 1.0;
        for (int j = 0; j <= r; j++) {
          if (j != i) {
            final double d = 2.0 * (x[i] - x[j]);
            sum += Math.log(Math.abs(d));
            s = d < 0.0 ? -s : s;
          }
        }
        logarithm[i] = sum;
        signs[i] = s;
        least = Math.min(least, sum);
      }
      double numerator = 0.0;
      double denominator = 0.0;
      for (int i = 0; i <= r; i++) {
        coefficient[i] = signs[i] * Math.exp(least - logarithm[i]);
        numerator += coefficient[i] * wanted[extremal[i]];
        denominator += (i % 2 == 0 ? coefficient[i] : -coefficient[i]) / weight[extremal[i]];
      }
      final double deviation = numerator / denominator;
      for (int i = 0; i <= r; i++) {
        y[i] = wanted[extremal[i]]
            - (i % 2 == 0 ? deviation : -deviation) / weight[extremal[i]];
      }
      return deviation;
    }

    /** The value of the interpolating polynomial. */
    private double value(double c) {
      double numerator = 0.0;
      double denominator = 0.0;
      for (int i = 0; i <= r; i++) {
        final double d = c - x[i];
        if (Math.abs(d) < 1.0e-15) {
          return y[i];
        }
        final double q = coefficient[i] / d;
        numerator += q * y[i];
        denominator += q;
      }
      return numerator / denominator;
    }

    /**
     * The points of <code>r + 1</code> extrema with alternating signs and large absolute values.
     *
     * @return <code>null</code> if there are fewer
     */
    private int[] extrema(double[] error) {
      final int[] found = new int[size];
      int count = 0;
      for (int i = 0; i < size; i++) {
        final double e = Math.abs(error[i]);
        final boolean left =
            begins[i] || error[i] * error[i - 1] <= 0.0 || e >= Math.abs(error[i - 1]);
        final boolean right =
            begins[i + 1] || error[i] * error[i + 1] <= 0.0 || e > Math.abs(error[i + 1]);
        if (!left || !right || e == 0.0) {
          continue;
        }
        if (count > 0 && error[found[count - 1]] * error[i] > 0.0) {
          // the larger one of two with the same sign
          if (e > Math.abs(error[found[count - 1]])) {
            found[count - 1] = i;
          }
        } else {
          found[count++] = i;
        }
      }
      while (count > r + 1) {
        if (count == r + 2) {
          // the smaller one of the ends
          if (Math.abs(error[found[0]]) < Math.abs(error[found[count - 1]])) {
            System.arraycopy(found, 1, found, 0, count - 1);
          }
          count--;
        } else {
          // two neighbors, or else the signs don't alternate
          int remove = 0;
          double least = Double.POSITIVE_INFINITY;
          for (int i = 0; i + 1 < count; i++) {
            final double larger =
                Math.max(Math.abs(error[found[i]]), Math.abs(error[found[i + 1]]));
            if (larger < least) {
              least = larger;
              remove = i;
            }
          }
          System.arraycopy(found, remove + 2, found, remove, count - remove - 2);
          count -= 2;
        }
      }
      return count < r + 1 ? null : Arrays.copyOf(found, count);
    }

    /** The kernel from the values of <code>A(w)</code> at the multiples of <code>2*Pi/n</code>. */
    private double[] values() {
      final int m = n / 2;
      final double[] amplitude = new double[m + 1];
      for (int k = 0; k <= m; k++) {
        final double w = 2.0 * Math.PI * k / n;
        amplitude[k] = factor(w) * value(Math.cos(w));
      }
      return samples(amplitude, n, symmetric, symmetric ? 1.0 : -1.0, 0);
    }
  }

  /**
   * The kernel of the length <code>n</code> with the frequency response <code>a(j)</code> or
   * <code>-I*a(j)</code> at the frequencies <code>Pi*(2*j+first)/n</code> for
   * <code>j = 0, 1, ..</code>
   */
  private static double[] samples(double[] a, int n, boolean symmetric, double sign, int first) {
    final double[] kernel = new double[n];
    for (int k = 0; k < n; k++) {
      double sum = 0.0;
      for (int j = 0; j < a.length; j++) {
        final int index = 2 * j + first;
        if (index > n) {
          break;
        }
        // (index*(2*k-n+1)) mod (4*n) is exact
        final double angle = Math.PI * (double) ((long) index * (2 * k - n + 1) % (4L * n))
            / (2.0 * n);
        sum += (index == 0 || index == n ? 1.0 : 2.0) * a[j]
            * (symmetric ? Math.cos(angle) : Math.sin(angle));
      }
      kernel[k] = sign * sum / n;
    }
    return kernel;
  }

  /**
   * <code>FrequencySamplingFilterKernel({a1, .., ak}, m)</code> - the kernel whose frequency
   * response has the amplitudes <code>a1, .., ak</code> at multiples of <code>2*Pi/n</code> or, with
   * the option <code>"Shifted"->True</code>, at the odd multiples of <code>Pi/n</code>. The types
   * <code>m</code> are: <code>1</code> (default) symmetric with the length <code>n = 2*k-1</code>,
   * <code>2</code> symmetric with <code>n = 2*k</code>, <code>3</code> antisymmetric with
   * <code>n = 2*k+1</code> and <code>4</code> antisymmetric with <code>n = 2*k</code>. The multiples
   * begin with <code>0</code> for a symmetric kernel and with <code>1</code> for an antisymmetric
   * one, whose response at the frequency <code>0</code> always vanishes.
   *
   * <p>
   * <code>FrequencySamplingFilterKernel({{w1, .., wk}, {a1, .., ak}}, n, window)</code> - the
   * kernel of the length <code>n</code> for the linearly interpolated amplitudes, multiplied by the
   * window, as machine numbers only.
   */
  private static final class FrequencySamplingFilterKernel extends AbstractFilterKernel {
    /** The number of the digits for a cancellation in the sums. */
    private static final long GUARD_DIGITS = 20L;

    FrequencySamplingFilterKernel() {
      super(ARGS_1_3, "Shifted", S.False);
    }

    @Override
    @AllowNIL
    IExpr kernel(IAST ast, int argSize, IExpr workingPrecision, IExpr option, EvalEngine engine) {
      final IExpr spec = ast.arg1();
      if (!spec.isList() || spec.argSize() == 0
          || !(option.isTrue() || option.isFalse())) {
        return F.NIL;
      }
      if (spec.first().isList()) {
        return argSize < 2
            || (workingPrecision != S.MachinePrecision && workingPrecision != S.Automatic) ? F.NIL
            : interpolated(ast, argSize == 3 ? ast.arg3() : S.HammingWindow, engine);
      }
      final int type = argSize == 1 ? 1 : ast.arg2().toIntDefault(-1);
      if (argSize == 3 || type < 1 || type > 4) {
        return F.NIL;
      }
      final IAST amplitudes = (IAST) spec;
      final boolean symmetric = type <= 2;
      final int n = 2 * amplitudes.argSize() + (type == 1 ? -1 : type == 3 ? 1 : 0);
      if (n > MAX_LENGTH) {
        return F.NIL;
      }
      // the first frequency as a multiple of Pi/n
      final int first = option.isTrue() ? 1 : symmetric ? 0 : 2;
      final double[] a = doubles(spec);
      if (a == null && !workingPrecision.isInfinity()) {
        return invalidSpecification(ast, engine);
      }
      if (workingPrecision == S.MachinePrecision || workingPrecision == S.Automatic) {
        return numbers(samples(a, n, symmetric, symmetric ? 1.0 : -1.0, first));
      }
      if (!workingPrecision.isInfinity()) {
        if (spec.has(x -> x.isMachineNumber(), false)) {
          // the amplitudes don't have more digits
          return numbers(samples(a, n, symmetric, symmetric ? 1.0 : -1.0, first));
        }
        long digits = workingPrecision.toLongDefault(0L);
        if (spec.has(x -> x.isInexactNumber(), false)) {
          final double precision = engine.evaluate(F.unaryAST1(S.Precision, spec)).evalfNaN();
          if (precision >= 1.0) {
            digits = Math.min(digits, (long) Math.ceil(precision));
          }
        }
        return digitSamples(amplitudes, n, symmetric, first, digits, engine);
      }
      final IASTAppendable result = F.ListAlloc(n);
      for (int k = 0; k < n; k++) {
        engine.checkTimeLimit();
        IASTAppendable sum = F.PlusAlloc(amplitudes.argSize());
        for (int j = 0; j < amplitudes.argSize(); j++) {
          final int index = 2 * j + first;
          final IExpr angle = F.Times(F.QQ((long) index * (2 * k - n + 1), 2L * n), S.Pi);
          sum.append(F.Times(index == 0 || index == n ? F.C1 : F.C2, amplitudes.get(j + 1),
              symmetric ? F.Cos(angle) : F.Sin(F.Negate(angle))));
        }
        result.append(engine.evaluate(F.Divide(sum, F.ZZ(n))));
      }
      return result;
    }

    /**
     * The kernel of {@link FilterKernels#samples(double[], int, boolean, double, int)} with the
     * given number of digits. The sums are taken in integers, which are the multiples of a power of
     * <code>1/2</code>; a value which vanishes up to the rounding errors is <code>0</code>.
     */
    private static @AllowNIL IExpr digitSamples(IAST amplitudes, int n, boolean symmetric, int first,
        long digits, EvalEngine engine) {
      final long precision = digits + GUARD_DIGITS;
      // the recursion for the cosines loses as many bits as n^2 has
      final int bits = (int) Math.ceil(precision / Math.log10(2.0))
          + 2 * Integer.SIZE - 2 * Integer.numberOfLeadingZeros(n) + 8;
      final long working = (long) Math.ceil(bits * Math.log10(2.0)) + 5L;
      final Apfloat[] numbers = new Apfloat[amplitudes.argSize()];
      Apfloat largest = Apfloat.ZERO;
      for (int j = 0; j < numbers.length; j++) {
        engine.checkTimeLimit();
        final IExpr number = engine.evaluate(F.N(amplitudes.get(j + 1), F.ZZ(working)));
        if (!number.isReal()) {
          return F.NIL;
        }
        numbers[j] = ((IReal) number).apfloatValue().precision(working);
        final Apfloat size = ApfloatMath.abs(numbers[j]);
        if (size.compareTo(largest) > 0) {
          largest = size;
        }
      }
      if (largest.signum() == 0) {
        return F.constantArray(F.C0, n);
      }
      final Apfloat unit = ApfloatMath.pow(new Apfloat(2L, working), (long) bits);
      final BigInteger[] a = new BigInteger[numbers.length];
      for (int j = 0; j < a.length; j++) {
        a[j] = numbers[j].divide(largest).multiply(unit).truncate().toBigInteger();
      }
      final BigInteger[] cosines = cosines(n, bits, unit, working, engine);
      final Apfloat scale =
          largest.divide(unit.multiply(unit).multiply(new Apfloat((long) n, working)));
      final IExpr[] result = new IExpr[n];
      for (int k = 0; 2 * k < n; k++) {
        engine.checkTimeLimit();
        BigInteger sum = BigInteger.ZERO;
        for (int j = 0; j < a.length; j++) {
          final int index = 2 * j + first;
          // the angle in multiples of Pi/(2*n); Sin(x) is Cos(Pi/2-x)
          final long angle = (long) index * (2 * k - n + 1);
          final BigInteger term =
              a[j].multiply(cosine(cosines, n, symmetric ? angle : n + angle));
          sum = sum.add(index == 0 || index == n ? term : term.shiftLeft(1));
        }
        // how many of the digits are left after a cancellation
        final double left = precision - (2.0 * bits - sum.bitLength()) * Math.log10(2.0);
        final long valid = Math.min(digits, (long) left);
        result[k] = sum.signum() == 0 || valid < 1L ? F.C0
            : F.num(new Apfloat(sum, working).multiply(scale).precision(valid));
        result[n - 1 - k] = symmetric ? result[k] : F.eval(F.Negate(result[k]));
      }
      return F.mapRange(0, n, k -> result[k]);
    }

    /** <code>Cos(Pi*j/(2*n))</code> for <code>j = 0, .., n</code> as multiples of the unit. */
    private static BigInteger[] cosines(int n, int bits, Apfloat unit, long precision,
        EvalEngine engine) {
      final BigInteger[] cosines = new BigInteger[n + 1];
      final Apfloat angle =
          ApfloatMath.pi(precision).divide(new Apfloat(2L * n, precision));
      cosines[0] = BigInteger.ONE.shiftLeft(bits);
      cosines[1] = ApfloatMath.cos(angle).multiply(unit).truncate().toBigInteger();
      for (int j = 2; j <= n; j++) {
        engine.checkTimeLimit();
        cosines[j] =
            cosines[1].multiply(cosines[j - 1]).shiftRight(bits - 1).subtract(cosines[j - 2]);
      }
      cosines[n] = BigInteger.ZERO;
      return cosines;
    }

    /** <code>Cos(Pi*m/(2*n))</code> from the values of the first quarter. */
    private static BigInteger cosine(BigInteger[] cosines, int n, long m) {
      int index = (int) Math.floorMod(m, 4L * n);
      if (index > 2 * n) {
        index = 4 * n - index;
      }
      return index > n ? cosines[2 * n - index].negate() : cosines[index];
    }

    private static @AllowNIL IExpr interpolated(IAST ast, IExpr window, EvalEngine engine) {
      final IExpr spec = ast.arg1();
      final int n = length(ast.arg2(), MAX_FIT_LENGTH);
      if (n < 3) {
        return F.NIL;
      }
      final double[] w = spec.isList2() ? doubles(spec.first()) : null;
      final double[] a = spec.isList2() ? doubles(spec.second()) : null;
      if (w == null || a == null || w.length != a.length || w.length < 2 || !isAscending(w)
          || w[0] != 0.0 || Math.abs(w[w.length - 1] - Math.PI) > 1.0e-12 || w[1] == 0.0) {
        return invalidSpecification(ast, engine);
      }
      if (n % 2 == 0 && a[a.length - 1] != 0.0) {
        // A kernel of an even length needs the amplitude 0 at the frequency Pi.
        return Errors.printMessage(S.FrequencySamplingFilterKernel, "nyq", F.CEmptyList, engine);
      }
      final double[] weights = SpectralFunctions.window(window, n, engine);
      if (weights == null) {
        return F.NIL;
      }
      // the samples of the amplitude between 0 and Pi
      int m = 1;
      while (m < n) {
        m *= 2;
      }
      final double[] amplitude = new double[m + 1];
      int segment = 1;
      for (int i = 0; i <= m; i++) {
        final double x = Math.PI * i / m;
        while (segment < w.length - 1 && w[segment] < x) {
          segment++;
        }
        final double width = w[segment] - w[segment - 1];
        final double q = width > 0.0 ? Math.min(1.0, (x - w[segment - 1]) / width) : 1.0;
        amplitude[i] = a[segment - 1] + q * (a[segment] - a[segment - 1]);
      }
      final double[] kernel = new double[n];
      for (int k = 0; k < n; k++) {
        engine.checkTimeLimit();
        double sum = 0.0;
        for (int i = 0; i <= m; i++) {
          final double angle =
              Math.PI * (double) ((long) i * (2 * k - n + 1) % (4L * m)) / (2.0 * m);
          sum += (i == 0 || i == m ? 1.0 : 2.0) * amplitude[i] * Math.cos(angle);
        }
        kernel[k] = weights[k] * sum / (2.0 * m);
      }
      return numbers(kernel);
    }
  }

  static void initialize() {
    Initializer.init();
  }

  private FilterKernels() {}
}
