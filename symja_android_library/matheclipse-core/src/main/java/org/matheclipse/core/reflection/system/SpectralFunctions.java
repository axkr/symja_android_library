package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.WorkingPrecision;

/**
 * The periodogram plot and the short-time Fourier transform of lists of numbers:
 * <code>Periodogram</code>, <code>ShortTimeFourier</code> with the
 * object <code>ShortTimeFourierData(frames, size, offset, window, sampleRate,
 * fourierParameters)</code>, its inverse <code>InverseShortTimeFourier</code>,
 * <code>Spectrogram</code> and <code>Cepstrogram</code>.
 */
public final class SpectralFunctions {

  /** The longest data, and the largest number of transformed elements. */
  private static final int MAX_LENGTH = 1_000_000;

  /** The intensity range of the plotted magnitudes in decibels. */
  private static final double DECIBEL_RANGE = 60.0;

  /** The positional arguments and the options of a call. */
  private static final class Arguments {
    final List<IExpr> positional = new ArrayList<>(4);
    /** the options which are passed on to a plot */
    final List<IExpr> plotOptions = new ArrayList<>(2);
    double sampleRate = Double.NaN;
    IExpr fourierParameters;
    /** whether an option has a value which cannot be used */
    boolean invalid;
    /** the function which takes the partitions, the owner of its messages */
    final ISymbol head;

    Arguments(IAST ast, EvalEngine engine) {
      head = (ISymbol) ast.head();
      for (int i = 1; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (i == 1 || !argument.isRuleAST()) {
          positional.add(argument);
        } else if (argument.first() == S.SampleRate) {
          if (argument.second() != S.Automatic) {
            IExpr rate = engine.evalN(argument.second());
            sampleRate = rate.isReal() && rate.evalf() > 0.0 ? rate.evalf() : Double.NaN;
            invalid |= Double.isNaN(sampleRate);
          }
        } else if (argument.first() == S.FourierParameters) {
          if (argument.second() != S.Automatic) {
            fourierParameters = argument.second();
            invalid |= !fourierParameters.isList2()
                || !engine.evalN(fourierParameters.first()).isReal()
                || !engine.evalN(fourierParameters.second()).isReal();
          }
        } else if (argument.first() != S.WorkingPrecision
            || (argument.second() != S.Automatic && argument.second() != S.MachinePrecision)) {
          plotOptions.add(argument);
        }
      }
    }

    /** The parameters of the transforms of a partitioned function. */
    IExpr transformParameters() {
      return fourierParameters != null ? fourierParameters : F.list(F.C1, F.CN1);
    }

    /** Whether a window is given. */
    boolean hasWindow() {
      return positional.size() > 3 && positional.get(3) != S.Automatic;
    }
  }

  /**
   * The real and imaginary parts of a list of numbers.
   *
   * @return <code>null</code> if <code>expr</code> is no such list
   */
  private static double[][] numbers(IExpr expr, EvalEngine engine) {
    if (!expr.isList() || expr.argSize() == 0 || expr.argSize() > MAX_LENGTH) {
      return null;
    }
    IAST list = (IAST) expr;
    double[][] result = new double[2][list.argSize()];
    for (int i = 0; i < list.argSize(); i++) {
      IExpr x = list.get(i + 1);
      if (!x.isNumber()) {
        if (!x.isNumericFunction()) {
          return null;
        }
        x = engine.evalN(x);
        if (!x.isNumber()) {
          return null;
        }
      }
      result[0][i] = ((INumber) x).reDoubleValue();
      result[1][i] = ((INumber) x).imDoubleValue();
      if (!Double.isFinite(result[0][i]) || !Double.isFinite(result[1][i])) {
        return null;
      }
    }
    return result;
  }

  /**
   * <code>Fourier(data, FourierParameters -> parameters)</code> as real and imaginary parts.
   *
   * @return <code>null</code> if there is no numeric result
   */
  private static double[][] fourier(double[] re, double[] im, IExpr parameters,
      EvalEngine engine) {
    return fourier(S.Fourier, re, im, parameters, engine);
  }

  /** The same for <code>head</code>, <code>Fourier</code> or <code>InverseFourier</code>. */
  private static double[][] fourier(ISymbol head, double[] re, double[] im, IExpr parameters,
      EvalEngine engine) {
    boolean real = true;
    for (double value : im) {
      real &= value == 0.0;
    }
    boolean isReal = real;
    IAST data =
        F.mapRange(0, re.length, i -> isReal ? F.num(re[i]) : F.complexNum(re[i], im[i]));
    if (re.length == 1) {
      return new double[][] {re.clone(), im.clone()};
    }
    IExpr result =
        engine.evaluate(F.binaryAST2(head, data, F.Rule(S.FourierParameters, parameters)));
    return result.isList() && result.argSize() == re.length ? numbers(result, engine) : null;
  }

  /**
   * The window <code>w</code> as <code>n</code> weights: a list, or a function sampled on
   * <code>[-1/2, 1/2]</code>; <code>None</code> has the weights 1.
   *
   * @return <code>null</code> if there are no <code>n</code> real weights
   */
  public static double[] window(IExpr w, int n, EvalEngine engine) {
    double[] weights = new double[n];
    if (w == S.None) {
      Arrays.fill(weights, 1.0);
      return weights;
    }
    for (int i = 0; i < n; i++) {
      IExpr value;
      if (w.isList()) {
        if (w.argSize() != n) {
          return null;
        }
        value = ((IAST) w).get(i + 1);
      } else {
        double x = n == 1 ? 0.0 : i / (n - 1.0) - 0.5;
        value = F.unaryAST1(w, F.num(x));
      }
      value = engine.evalN(value);
      if (!value.isReal()) {
        return null;
      }
      weights[i] = value.evalf();
    }
    return weights;
  }

  /** The Hann window of the plots. */
  private static double[] hann(int n) {
    double[] weights = new double[n];
    for (int i = 0; i < n; i++) {
      weights[i] = n < 2 ? 1.0 : 0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / (n - 1));
    }
    return weights;
  }

  /**
   * The partitions of the data: their length <code>n</code> and their offset <code>d</code>, by
   * default <code>n</code> twice the largest power of two up to the square root of the length of
   * the data and <code>d</code> a third of <code>n</code>, rounded.
   *
   * @return <code>null</code> if the specification is not valid or the partitions are longer than
   *         the data
   */
  private static int[] partition(Arguments arguments, int length, EvalEngine engine) {
    int n = defaultPartitionLength(length);
    if (arguments.positional.size() > 1 && arguments.positional.get(1) != S.Automatic) {
      n = arguments.positional.get(1).toIntDefault();
    }
    int d = n > 0 ? defaultOffset(n) : 0;
    if (arguments.positional.size() > 2 && arguments.positional.get(2) != S.Automatic) {
      d = arguments.positional.get(2).toIntDefault();
    }
    if (n < 1 || d < 1 || n > MAX_LENGTH) {
      return null;
    }
    if (n > length) {
      // The partition size `1` should be smaller than or equal to the length of the input data.
      Errors.printMessage(arguments.head, "wlength2", F.list(F.ZZ(n)), engine);
      return null;
    }
    long frames = (length - 1L) / d + 1;
    return frames * n > 2L * MAX_LENGTH ? null : new int[] {n, d};
  }

  /** The default offset of partitions of the length <code>n</code>. */
  private static int defaultOffset(int n) {
    return (int) Math.max(1, Math.round(n / 3.0));
  }

  /**
   * The default length of the partitions of data of the length <code>length</code>: the power of
   * two next to twice the square root of <code>length</code>, on a logarithmic scale, not more than
   * <code>length</code>.
   */
  static int defaultPartitionLength(int length) {
    if (length <= 1) {
      return 1;
    }
    int exponent = (int) Math.rint(0.5 * Math.log(length) / Math.log(2.0) + 1.0);
    return Math.min(length, 1 << exponent);
  }

  /**
   * The transforms of the weighted partitions which start at the multiples of the offset. If
   * <code>overhang</code>, the partitions start at every multiple of the offset in the data and a
   * partition beyond the end of the data repeats its last element; otherwise only the partitions
   * which fit into the data are taken. A partition is never longer than the data.
   *
   * @return <code>null</code> if there is no numeric result
   */
  private static List<double[][]> transforms(double[][] data, int[] partition, double[] weights,
      IExpr parameters, boolean overhang, EvalEngine engine) {
    int n = partition[0];
    int d = partition[1];
    int length = data[0].length;
    int end = overhang ? length : length - n + 1;
    List<double[][]> result = new ArrayList<>();
    for (int start = 0; start < end; start += d) {
      engine.checkTimeLimit();
      double[] re = new double[n];
      double[] im = new double[n];
      for (int i = 0; i < n; i++) {
        int source = Math.min(start + i, length - 1);
        double weight = weights == null ? 1.0 : weights[i];
        re[i] = weight * data[0][source];
        im[i] = weight * data[1][source];
      }
      double[][] transform = fourier(re, im, parameters, engine);
      if (transform == null) {
        return null;
      }
      result.add(transform);
    }
    return result;
  }

  /** Evaluate the plot of <code>data</code> with the options of the call. */
  private static IExpr plot(ISymbol head, IExpr data, Arguments arguments, EvalEngine engine,
      IAST... defaults) {
    IASTAppendable plot = F.ast(head, 4 + arguments.plotOptions.size());
    plot.append(data);
    arguments.plotOptions.forEach(plot::append);
    for (IAST rule : defaults) {
      if (arguments.plotOptions.stream().noneMatch(o -> o.first() == rule.arg1())) {
        plot.append(rule);
      }
    }
    return engine.evaluate(plot);
  }

  /** The functions of a list of numbers which take a partition of the data. */
  private abstract static class AbstractSpectral extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments(ast, engine);
      if (arguments.positional.size() > 4 || arguments.invalid) {
        return F.NIL;
      }
      IExpr list = arguments.positional.get(0);
      double[][] data = numbers(list, engine);
      if (data == null || data[0].length < 2) {
        return Errors.printMessage((ISymbol) ast.head(), "wlist", F.list(list), engine);
      }
      return evaluate(arguments, data, engine);
    }

    @AllowNIL
    abstract IExpr evaluate(Arguments arguments, double[][] data, EvalEngine engine);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ShortTimeFourier(data, n, d, window)</code> - the transforms of the partitions of the
   * data as a <code>ShortTimeFourierData</code> object.
   */
  public static final class ShortTimeFourier extends AbstractSpectral {
    @Override
    @AllowNIL
    IExpr evaluate(Arguments arguments, double[][] data, EvalEngine engine) {
      int[] partition = partition(arguments, data[0].length, engine);
      if (partition == null || !arguments.plotOptions.isEmpty()) {
        return F.NIL;
      }
      IExpr window = S.Automatic;
      double[] weights = null;
      if (arguments.hasWindow()) {
        window = arguments.positional.get(3);
        weights = window(window, partition[0], engine);
        if (weights == null) {
          return F.NIL;
        }
      }
      IExpr parameters = arguments.transformParameters();
      List<double[][]> frames = transforms(data, partition, weights, parameters, true, engine);
      if (frames == null) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(frames.size());
      for (double[][] frame : frames) {
        result.append(
            F.mapRange(0, frame[0].length, k -> F.complexNum(frame[0][k], frame[1][k])));
      }
      IExpr rate =
          Double.isNaN(arguments.sampleRate) ? F.C1 : F.num(arguments.sampleRate);
      return F.function(S.ShortTimeFourierData, result, F.ZZ(partition[0]), F.ZZ(partition[1]),
          window, rate, parameters);
    }
  }

  /** <code>ShortTimeFourierData(...)("property")</code> */
  public static final class ShortTimeFourierData extends AbstractEvaluator {

    private static final String[] PROPERTIES = {"Data", "PartitionSize", "PartitionOffset",
        "SmoothingWindow", "PartitionPadding", "FourierParameters", "SampleRate", "DataType"};

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.ShortTimeFourierData, 7) || !ast.isAST1()
          || !ast.arg1().isString()) {
        return F.NIL;
      }
      IAST data = (IAST) ast.head();
      switch (ast.arg1().toString()) {
        case "Data":
          return data.arg1();
        case "PartitionSize":
        case "PartitionPadding":
          return data.arg2();
        case "PartitionOffset":
          return data.arg3();
        case "SmoothingWindow":
          return data.arg4();
        case "SampleRate":
          return data.arg5();
        case "FourierParameters":
          return data.get(6);
        case "DataType":
          return F.stringx("List");
        case "Properties":
          return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
        default:
          return F.NIL;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>InverseShortTimeFourier(stft, n, d, window)</code> - the signal whose weighted partitions
   * have the transforms <code>stft</code>, a <code>ShortTimeFourierData</code> object or the matrix
   * of the transforms.
   *
   * <p>
   * The inverse transforms <code>y</code> of the partitions are weighted with the window
   * <code>w</code> again and added where the partitions overlap. The sum is multiplied by
   * <code>Total(w)/Total(w^2)</code>, but not divided by the number of partitions which contain an
   * element: without a window and with half overlapping partitions an inner element is twice the one
   * of the data. The signal reaches to the end of the last partition.
   */
  public static final class InverseShortTimeFourier extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments(ast, engine);
      if (arguments.positional.size() > 4 || arguments.invalid
          || arguments.plotOptions.stream().anyMatch(o -> o.first() != S.MaxIterations)) {
        return F.NIL;
      }
      IExpr data = ast.arg1();
      IExpr parameters = arguments.transformParameters();
      IExpr window = S.None;
      int d = -1;
      if (data.isAST(S.ShortTimeFourierData, 7)) {
        IAST transform = (IAST) data;
        data = transform.arg1();
        d = transform.arg3().toIntDefault();
        if (transform.arg4() != S.Automatic) {
          window = transform.arg4();
        }
        if (arguments.fourierParameters == null) {
          parameters = transform.get(6);
        }
      }
      List<double[][]> frames = frames(data, engine);
      if (frames == null) {
        return F.NIL;
      }
      int n = frames.get(0)[0].length;
      if (arguments.positional.size() > 1 && arguments.positional.get(1) != S.Automatic
          && arguments.positional.get(1).toIntDefault() != n) {
        // The parameter `1` does not match the value `2` inferred from the input.
        return Errors.printMessage(S.InverseShortTimeFourier, "wsizei",
            F.list(arguments.positional.get(1), F.ZZ(n)), engine);
      }
      if (arguments.positional.size() > 2 && arguments.positional.get(2) != S.Automatic) {
        d = arguments.positional.get(2).toIntDefault();
        if (d < 1) {
          return F.NIL;
        }
      } else if (d < 1) {
        d = defaultOffset(n);
      }
      if (arguments.hasWindow()) {
        window = arguments.positional.get(3);
      }
      double[] weights = window(window, n, engine);
      if (weights == null || (frames.size() - 1L) * d + n > MAX_LENGTH) {
        return F.NIL;
      }
      return signal(frames, weights, d, parameters, engine);
    }

    /**
     * The rows of a matrix of numbers.
     *
     * @return <code>null</code> if <code>data</code> is no such matrix
     */
    private static List<double[][]> frames(IExpr data, EvalEngine engine) {
      if (!data.isList() || data.argSize() == 0) {
        return null;
      }
      List<double[][]> result = new ArrayList<>(data.argSize());
      for (IExpr row : (IAST) data) {
        double[][] frame = numbers(row, engine);
        if (frame == null || frame[0].length != data.first().argSize()) {
          return null;
        }
        result.add(frame);
      }
      return result;
    }

    @AllowNIL
    private static IExpr signal(List<double[][]> frames, double[] weights, int d,
        IExpr parameters, EvalEngine engine) {
      int n = weights.length;
      double[] re = new double[(frames.size() - 1) * d + n];
      double[] im = new double[re.length];
      double sum = 0.0;
      double squares = 0.0;
      for (double weight : weights) {
        sum += weight;
        squares += weight * weight;
      }
      double scale = squares == 0.0 ? 0.0 : sum / squares;
      for (int k = 0; k < frames.size(); k++) {
        engine.checkTimeLimit();
        double[][] frame = frames.get(k);
        double[][] part = fourier(S.InverseFourier, frame[0], frame[1], parameters, engine);
        if (part == null) {
          return F.NIL;
        }
        for (int i = 0; i < n; i++) {
          re[k * d + i] += scale * weights[i] * part[0][i];
          im[k * d + i] += scale * weights[i] * part[1][i];
        }
      }
      double maximum = 0.0;
      double imaginary = 0.0;
      for (int i = 0; i < re.length; i++) {
        maximum = Math.max(maximum, Math.abs(re[i]));
        imaginary = Math.max(imaginary, Math.abs(im[i]));
      }
      // the imaginary parts of a real signal are rounding errors
      boolean real = imaginary <= 1.0e-10 * maximum;
      return F.mapRange(0, re.length, i -> real ? F.num(re[i]) : F.complexNum(re[i], im[i]));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>Periodogram(data, n, d, window)</code> - the plot of the periodogram in decibels for the
   * frequencies up to half the sample rate.
   */
  public static final class Periodogram extends AbstractSpectral {
    @Override
    @AllowNIL
    IExpr evaluate(Arguments arguments, double[][] data, EvalEngine engine) {
      // the arguments of the array: the data, the partitions, the window and the parameters
      IASTAppendable array = F.ast(S.PeriodogramArray, 6);
      int positional = arguments.hasWindow() ? 4 : Math.min(arguments.positional.size(), 3);
      for (int i = 0; i < positional; i++) {
        array.append(arguments.positional.get(i));
      }
      if (arguments.fourierParameters != null) {
        array.append(F.Rule(S.FourierParameters, arguments.fourierParameters));
      }
      IExpr result = engine.evaluate(array);
      double[][] values = numbers(result, engine);
      if (values == null) {
        return F.NIL;
      }
      double[] powers = values[0];
      int n = powers.length;
      // without a sample rate the frequencies are counted in elements of the transform
      double step = Double.isNaN(arguments.sampleRate) ? 1.0 : arguments.sampleRate / n;
      IASTAppendable points = F.ListAlloc(n / 2 + 1);
      for (int k = 0; k <= n / 2; k++) {
        double decibel = 10.0 * Math.log10(Math.max(powers[k] / n, 1.0e-12));
        points.append(F.list(F.num(k * step), F.num(decibel)));
      }
      return plot(S.ListLinePlot, points, arguments, engine);
    }
  }

  /** The plots of a value for every partition of the data. */
  private abstract static class AbstractPartitionPlot extends AbstractSpectral {
    @Override
    @AllowNIL
    IExpr evaluate(Arguments arguments, double[][] data, EvalEngine engine) {
      int[] partition = partition(arguments, data[0].length, engine);
      if (partition == null) {
        return F.NIL;
      }
      double[] weights = arguments.hasWindow()
          ? window(arguments.positional.get(3), partition[0], engine)
          : hann(partition[0]);
      if (weights == null) {
        return F.NIL;
      }
      List<double[][]> frames =
          transforms(data, partition, weights, arguments.transformParameters(), overhang(),
              engine);
      if (frames == null) {
        return F.NIL;
      }
      // a column for every partition
      double[][] columns = new double[frames.size()][];
      for (int i = 0; i < columns.length; i++) {
        columns[i] = column(frames.get(i), engine);
        if (columns[i] == null) {
          return F.NIL;
        }
      }
      double[][] intensity = intensities(columns);
      int rows = intensity[0].length;
      IASTAppendable matrix = F.ListAlloc(rows);
      // the first row is drawn at the top
      for (int row = rows - 1; row >= 0; row--) {
        int index = row;
        matrix.append(F.mapRange(0, intensity.length, i -> F.num(intensity[i][index])));
      }
      return plot(S.ArrayPlot, matrix, arguments, engine,
          (IAST) F.Rule(S.AspectRatio, F.Power(S.GoldenRatio, F.CN1)),
          (IAST) F.Rule(S.Frame, S.True));
    }

    /**
     * The values of one partition, from the bottom to the top.
     *
     * @return <code>null</code> if there is no numeric result
     */
    abstract double[] column(double[][] transform, EvalEngine engine);

    /** Scale the values into <code>[0, 1]</code>. */
    abstract double[][] intensities(double[][] columns);

    /** <code>true</code> if the last partitions reach beyond the end of the data. */
    boolean overhang() {
      return true;
    }

    static double maximum(double[][] columns) {
      double result = 0.0;
      for (double[] column : columns) {
        for (double value : column) {
          result = Math.max(result, value);
        }
      }
      return result;
    }
  }

  /**
   * <code>Spectrogram(data, n, d, window)</code> - the plot of the magnitudes of the short-time
   * Fourier transform: the partitions from left to right, the frequencies from the bottom up.
   */
  public static final class Spectrogram extends AbstractPartitionPlot {
    @Override
    double[] column(double[][] transform, EvalEngine engine) {
      double[] result = new double[transform[0].length / 2 + 1];
      for (int k = 0; k < result.length; k++) {
        result[k] = Math.hypot(transform[0][k], transform[1][k]);
      }
      return result;
    }

    /** The magnitudes on a decibel scale below the largest one. */
    @Override
    double[][] intensities(double[][] columns) {
      double maximum = maximum(columns);
      for (double[] column : columns) {
        for (int k = 0; k < column.length; k++) {
          double decibel = maximum > 0.0 && column[k] > 0.0
              ? 20.0 * Math.log10(column[k] / maximum)
              : -DECIBEL_RANGE;
          column[k] = Math.max(0.0, Math.min(1.0, 1.0 + decibel / DECIBEL_RANGE));
        }
      }
      return columns;
    }
  }

  /**
   * <code>Cepstrogram(data, n, d, window)</code> - the plot of the power cepstrum of the
   * partitions: the magnitude of the inverse transform of the logarithm of the squared magnitudes,
   * without the quefrency zero.
   */
  public static final class Cepstrogram extends AbstractPartitionPlot {
    /** Only the partitions which fit into the data. */
    @Override
    boolean overhang() {
      return false;
    }

    @Override
    double[] column(double[][] transform, EvalEngine engine) {
      int n = transform[0].length;
      double[] logarithm = new double[n];
      for (int k = 0; k < n; k++) {
        logarithm[k] = Math.log(transform[0][k] * transform[0][k]
            + transform[1][k] * transform[1][k] + 1.0e-12);
      }
      double[][] cepstrum =
          fourier(logarithm, new double[n], F.list(F.C0, F.CN1), engine);
      if (cepstrum == null) {
        return null;
      }
      double[] result = new double[Math.max(1, n / 2)];
      for (int k = 0; k < result.length; k++) {
        result[k] = k + 1 < n ? Math.hypot(cepstrum[0][k + 1], cepstrum[1][k + 1]) : 0.0;
      }
      return result;
    }

    @Override
    double[][] intensities(double[][] columns) {
      double maximum = maximum(columns);
      if (maximum > 0.0) {
        for (double[] column : columns) {
          for (int k = 0; k < column.length; k++) {
            column[k] /= maximum;
          }
        }
      }
      return columns;
    }
  }

  /**
   * <code>CepstrumArray(data)</code> - the power cepstrum
   * <code>Abs(InverseFourier(Log(Abs(Fourier(data))^2)))^2</code> of an array of numbers;
   * <code>CepstrumArray(data, "Real")</code> - the real cepstrum
   * <code>Re(InverseFourier(Log(Abs(Fourier(data)))))</code>. <code>$MachineEpsilon</code> is
   * added to the argument of the logarithm. The option <code>FourierParameters</code> is
   * <code>{1, -1}</code> by default.
   */
  public static final class CepstrumArray extends AbstractFunctionOptionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      final IExpr type = argSize == 2 ? ast.arg2() : F.stringx("Power");
      final boolean real = type.isString("Real");
      final IExpr data = ast.arg1().normal(false);
      if (!(real || type.isString("Power")) || !data.isList() || data.argSize() == 0
          || !engine.evalTrue(F.ternaryAST3(S.ArrayQ, data, F.$b(),
              F.Function(F.NumericQ(F.Slot1))))) {
        return F.NIL;
      }
      final IAST parameters = F.Rule(S.FourierParameters, options[0]);
      final int digits = digits(data, engine);
      final IExpr numbers =
          digits == 0 ? engine.evalN(data) : engine.evaluate(F.N(data, F.ZZ(digits)));
      IExpr spectrum = engine.evaluate(F.Abs(F.Fourier(numbers, parameters)));
      if (!spectrum.isList()) {
        return F.NIL;
      }
      spectrum = withoutErrors((IAST) spectrum, digits, engine);
      final IExpr epsilon = digits == 0 ? F.num(Math.ulp(1.0))
          : engine.evaluate(F.N(F.QQ(1, 1L << 52), F.ZZ(digits)));
      final IExpr cepstrum = engine.evaluate(F.binaryAST2(S.InverseFourier,
          F.Log(F.Plus(real ? spectrum : F.Sqr(spectrum), epsilon)), parameters));
      return cepstrum.isList() ? engine.evaluate(real ? F.Re(cepstrum) : F.Sqr(F.Abs(cepstrum)))
          : F.NIL;
    }

    /**
     * The absolute values of the spectrum with zeros in place of those which are only the rounding
     * error of a zero.
     */
    private static IAST withoutErrors(IAST spectrum, int digits, EvalEngine engine) {
      final IAST values = (IAST) engine.evaluate(F.Flatten(spectrum));
      final double epsilon = digits == 0 ? Math.ulp(1.0) : Math.pow(10.0, -digits);
      final double error =
          engine.evaluate(F.unaryAST1(S.Max, values)).evalf() * values.argSize() * epsilon;
      return spectrum.mapLeaf(S.List, x -> x.evalf() <= error ? (digits == 0 ? F.CD0 : F.C0) : x);
    }

    /**
     * The precision of the engine or, if no number has machine precision, the least precision of the
     * inexact numbers; <code>0</code> for machine numbers.
     */
    private static int digits(IExpr data, EvalEngine engine) {
      final boolean arbitrary = engine.isArbitraryMode()
          || (data.has(x -> x.isInexactNumber(), false)
              && !data.has(x -> x.isMachineNumber(), false));
      return arbitrary ? WorkingPrecision.digits(true, engine, data) : 0;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.FourierParameters, F.list(F.C1, F.CN1));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private SpectralFunctions() {}
}
