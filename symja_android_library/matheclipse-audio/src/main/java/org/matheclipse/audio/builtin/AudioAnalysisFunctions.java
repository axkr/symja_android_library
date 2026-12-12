package org.matheclipse.audio.builtin;

import java.util.Arrays;
import org.matheclipse.audio.expression.AudioSamples;
import org.matheclipse.audio.expression.SoundSynthesis;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Measurements and pictures of audio objects: <code>AudioMeasurements</code>,
 * <code>AudioLocalMeasurements</code>, <code>AudioIntervals</code> and <code>AudioPlot</code>.
 */
public class AudioAnalysisFunctions {

  private static class Initializer {

    private static void init() {
      S.AudioMeasurements.setEvaluator(new AudioMeasurements());
      S.AudioLocalMeasurements.setEvaluator(new AudioLocalMeasurements());
      S.AudioIntervals.setEvaluator(new AudioIntervals());
      S.AudioPlot.setEvaluator(new AudioPlot());
    }
  }

  /** The names of the measurements, in the order they are listed. */
  private static final String[] PROPERTIES = {"Max", "Min", "MaxAbs", "MinAbs", "MinMax", "Mean",
      "Median", "Total", "Power", "Energy", "RMSAmplitude", "StandardDeviation", "CrestFactor", "PeakToAveragePowerRatio", "ZeroCrossings",
      "ZeroCrossingRate", "TemporalCentroid", "Loudness", "Duration"};

  /** Samples whose absolute value is below this count as zero. */
  private static final double ZERO = 1.0e-10;

  /**
   * The measurement <code>name</code> of one channel of samples at the sample rate
   * <code>rate</code>.
   *
   * @return {@link F#NIL} if there is no such measurement
   */
  @AllowNIL
  static IExpr measure(String name, double[] x, int rate) {
    int n = x.length;
    switch (name) {
      case "Max":
        return F.num(Arrays.stream(x).max().getAsDouble());
      case "Min":
        return F.num(Arrays.stream(x).min().getAsDouble());
      case "MaxAbs":
        return F.num(Arrays.stream(x).map(Math::abs).max().getAsDouble());
      case "MinAbs":
        return F.num(Arrays.stream(x).map(Math::abs).min().getAsDouble());
      case "MinMax":
        return F.List(F.num(Arrays.stream(x).min().getAsDouble()),
            F.num(Arrays.stream(x).max().getAsDouble()));
      case "Mean":
        return F.num(mean(x));
      case "Median": {
        double[] sorted = x.clone();
        Arrays.sort(sorted);
        return F.num(n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0);
      }
      case "Total":
        return F.num(Arrays.stream(x).sum());
      case "Power":
        return F.num(energy(x) / n);
      case "Energy":
        return F.num(energy(x));
      case "RMSAmplitude":
        return F.num(Math.sqrt(energy(x) / n));
      case "StandardDeviation":
        return n < 2 ? F.NIL : F.num(Math.sqrt(variance(x)));
      case "CrestFactor": {
        // the largest sample, not the largest absolute value, over the root mean square
        double rms = Math.sqrt(energy(x) / n);
        return F.num(rms == 0.0 ? 0.0 : Arrays.stream(x).max().getAsDouble() / rms);
      }
      case "PeakToAveragePowerRatio": {
        double power = energy(x) / n;
        double peak = Arrays.stream(x).max().getAsDouble();
        return F.num(power == 0.0 ? 0.0 : peak * peak / power);
      }
      case "ZeroCrossings":
        return F.num(zeroCrossings(x));
      case "ZeroCrossingRate":
        return F.num(zeroCrossings(x) * rate / n);
      case "TemporalCentroid": {
        // the mean position in 0 ... 1 weighted by the squares of the samples
        double sum = 0.0;
        for (int i = 1; i < n; i++) {
          sum += (double) i / (n - 1) * x[i] * x[i];
        }
        double energy = energy(x);
        return F.num(energy == 0.0 ? 0.0 : sum / energy);
      }
      case "Loudness":
        // the power to the exponent 0.67 of Stevens' law
        return F.num(Math.pow(energy(x) / n, 0.67));
      case "Duration":
        return F.num((double) n / rate);
      default:
        return F.NIL;
    }
  }

  /**
   * The number of sign changes between neighbouring samples; a sample of the absolute value below
   * {@link #ZERO} is zero, and a change through zero is no crossing.
   */
  private static int zeroCrossings(double[] x) {
    int count = 0;
    for (int i = 1; i < x.length; i++) {
      if ((x[i - 1] > ZERO && x[i] < -ZERO) || (x[i - 1] < -ZERO && x[i] > ZERO)) {
        count++;
      }
    }
    return count;
  }

  private static double mean(double[] x) {
    return Arrays.stream(x).sum() / x.length;
  }

  private static double energy(double[] x) {
    double sum = 0.0;
    for (double sample : x) {
      sum += sample * sample;
    }
    return sum;
  }

  private static double variance(double[] x) {
    double mean = mean(x);
    double sum = 0.0;
    for (double sample : x) {
      sum += (sample - mean) * (sample - mean);
    }
    return sum / (x.length - 1);
  }

  /**
   * The measurement of the mean of the channels.
   *
   * @return {@link F#NIL} if there is no such measurement
   */
  @AllowNIL
  private static IExpr measureChannels(String name, double[][] channels, int rate) {
    return measure(name, mixDown(channels), rate);
  }

  /** The mean of the channels. */
  private static double[] mixDown(double[][] channels) {
    if (channels.length == 1) {
      return channels[0];
    }
    double[] result = new double[channels[0].length];
    for (double[] channel : channels) {
      for (int i = 0; i < result.length; i++) {
        result[i] += channel[i];
      }
    }
    for (int i = 0; i < result.length; i++) {
      result[i] /= channels.length;
    }
    return result;
  }

  /**
   * <code>AudioMeasurements(audio, "prop")</code> - a measurement of the samples, of the mean of
   * the channels for several channels; <code>AudioMeasurements(audio, {props})</code> - the
   * association of the measurements:
   * <code>"Max"</code>, <code>"Min"</code>, <code>"MaxAbs"</code>, <code>"MinAbs"</code>,
   * <code>"MinMax"</code>, <code>"Mean"</code>, <code>"Median"</code>, <code>"Total"</code>,
   * <code>"Power"</code> (the mean square), <code>"Energy"</code> (the sum of squares),
   * <code>"RMSAmplitude"</code>, <code>"StandardDeviation"</code>, <code>"CrestFactor"</code> (the
   * largest sample over the root mean square), <code>"PeakToAveragePowerRatio"</code> (the square
   * of the largest sample over the power),
   * <code>"ZeroCrossings"</code> (the sign changes between neighbouring samples, a change through
   * zero is none), <code>"ZeroCrossingRate"</code> (per second), <code>"TemporalCentroid"</code>
   * (the mean position in <code>0 ... 1</code> weighted by the squares of the samples),
   * <code>"Loudness"</code> (the power to the exponent <code>0.67</code>) and
   * <code>"Duration"</code> (in seconds).
   */
  private static class AudioMeasurements extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = AudioFunctions.samples(ast, engine);
      if (samples == null) {
        return F.NIL;
      }
      IExpr spec = ast.arg2();
      if (spec.isList()) {
        IASTAppendable rules = F.ListAlloc(spec.argSize());
        for (IExpr p : (IAST) spec) {
          if (!isProperty(p)) {
            return Errors.printMessage(S.AudioMeasurements, "audiomprop", F.list(p), engine);
          }
          IExpr value = measureChannels(p.toString(), samples.channels, samples.sampleRate);
          rules.append(F.Rule(p, value.orElse(S.Indeterminate)));
        }
        return engine.evaluate(F.unaryAST1(S.Association, rules));
      }
      if (!isProperty(spec)) {
        return Errors.printMessage(S.AudioMeasurements, "audiomprop", F.list(spec), engine);
      }
      return measureChannels(spec.toString(), samples.channels, samples.sampleRate)
          .orElse(S.Indeterminate);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static boolean isProperty(IExpr p) {
    return p.isString() && Arrays.asList(PROPERTIES).contains(p.toString());
  }

  /** The length of the windows of the local measurements in seconds. */
  private static final double WINDOW = 0.025;

  /** The offset of successive windows in seconds. */
  private static final double OFFSET = 0.0125;

  /**
   * The windows of the samples: <code>[start, length]</code> in samples, 25 ms long and 12.5 ms
   * apart; a window which doesn't fit any more is left out.
   */
  private static int[][] windows(AudioSamples samples) {
    int length = Math.max(1, (int) Math.round(WINDOW * samples.sampleRate));
    int offset = Math.max(1, (int) Math.round(OFFSET * samples.sampleRate));
    int n = samples.length();
    if (n < length) {
      return new int[][] {{0, n}};
    }
    int count = (n - length) / offset + 1;
    int[][] result = new int[count][];
    for (int k = 0; k < count; k++) {
      result[k] = new int[] {k * offset, length};
    }
    return result;
  }

  /** The samples of the window <code>[start, length]</code>, zero outside the samples. */
  private static double[][] window(AudioSamples samples, int[] w) {
    double[][] result = new double[samples.channelCount()][w[1]];
    int n = samples.length();
    for (int c = 0; c < result.length; c++) {
      int from = Math.max(0, w[0]);
      int to = Math.min(n, w[0] + w[1]);
      if (from < to) {
        System.arraycopy(samples.channels[c], from, result[c], from - w[0], to - from);
      }
    }
    return result;
  }

  /**
   * The windows of the local measurements: <code>[start, length, centre]</code> in samples. A
   * window has the length <code>L</code> of 2048 samples at 44100 Hertz scaled to the sample rate
   * and rounded up, at most the number of samples <code>n</code>; with <code>h = ceiling(L/2)</code>
   * the window <code>k = 0, 1, ...</code> starts at <code>(k-1)*h</code> and its time is
   * <code>k*h</code>, up to <code>k*h = n</code>.
   */
  private static int[][] localWindows(int n, int rate) {
    int length = (int) Math.min(n, (2048L * rate + 44099L) / 44100L);
    int hop = Math.max(1, (length + 1) / 2);
    int count = n / hop + 1;
    int[][] result = new int[count][];
    for (int k = 0; k < count; k++) {
      result[k] = new int[] {(k - 1) * hop, Math.max(1, length), k * hop};
    }
    return result;
  }

  /**
   * <code>AudioLocalMeasurements(audio, "prop")</code> - the measurement of
   * <code>AudioMeasurements</code> in windows of about 46 ms, half a window apart and filled with
   * zeros beyond the samples, as a time series over the times <code>0, h, 2*h, ...</code> up to the
   * end; <code>AudioLocalMeasurements(audio, {props})</code> - the association of the time series;
   * <code>AudioLocalMeasurements(audio, props, "List")</code>, <code>"Association"</code>,
   * <code>"RuleList"</code> - the time series in that form.
   */
  private static class AudioLocalMeasurements extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = AudioFunctions.samples(ast, engine);
      if (samples == null) {
        return F.NIL;
      }
      String format = "Automatic";
      if (ast.argSize() == 3 && ast.arg3() != S.Automatic) {
        IExpr arg3 = ast.arg3();
        if (!arg3.isString("List") && !arg3.isString("Association")
            && !arg3.isString("RuleList")) {
          return Errors.printMessage(S.AudioLocalMeasurements, "audiofmt", F.list(arg3), engine);
        }
        format = arg3.toString();
      }
      IExpr spec = ast.arg2();
      IAST properties = spec.isList() ? (IAST) spec : F.List(spec);
      for (IExpr p : properties) {
        if (!isProperty(p)) {
          return Errors.printMessage(S.AudioLocalMeasurements, "audiomprop", F.list(p), engine);
        }
      }
      IASTAppendable series = F.ListAlloc(properties.argSize());
      IASTAppendable rules = F.ListAlloc(properties.argSize());
      for (IExpr p : properties) {
        IExpr value = local(samples, p.toString(), engine);
        series.append(value);
        rules.append(F.Rule(p, value));
      }
      switch (format) {
        case "List":
          return series;
        case "RuleList":
          return rules;
        case "Association":
          return engine.evaluate(F.unaryAST1(S.Association, rules));
        default:
          return spec.isList() ? engine.evaluate(F.unaryAST1(S.Association, rules))
              : series.arg1();
      }
    }

    private static IExpr local(AudioSamples samples, String property, EvalEngine engine) {
      int[][] windows = localWindows(samples.length(), samples.sampleRate);
      IASTAppendable pairs = F.ListAlloc(windows.length);
      for (int[] w : windows) {
        engine.checkTimeLimit();
        IExpr value = measureChannels(property, window(samples, w), samples.sampleRate);
        pairs.append(
            F.List(F.num((double) w[2] / samples.sampleRate), value.orElse(S.Indeterminate)));
      }
      return F.unaryAST1(S.TimeSeries, pairs);
    }
    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>AudioIntervals(audio)</code>, <code>AudioIntervals(audio, "Audible")</code> - the
   * intervals in seconds where the audio is audible: the joined windows of 25 ms, 12.5 ms apart,
   * whose root mean square amplitude is at least <code>10^-4</code> in a channel;
   * <code>AudioIntervals(audio, crit)</code> - the joined windows for which <code>crit</code>
   * applied to the association of the measurements of the window is <code>True</code>.
   */
  private static class AudioIntervals extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = AudioFunctions.samples(ast, engine);
      if (samples == null) {
        return F.NIL;
      }
      boolean audible = ast.argSize() == 1 || ast.arg2().isString("Audible");
      if (!audible && ast.arg2().isString()) {
        return Errors.printMessage(S.AudioIntervals, "audiotest", F.list(ast.arg2()), engine);
      }
      int[][] windows = windows(samples);
      IASTAppendable intervals = F.ListAlloc();
      int start = -1;
      int end = -1;
      for (int[] w : windows) {
        engine.checkTimeLimit();
        double[][] channels = window(samples, w);
        boolean selected;
        if (audible) {
          selected = false;
          for (double[] channel : channels) {
            selected |= Math.sqrt(energy(channel) / channel.length) >= 1.0e-4;
          }
        } else {
          IASTAppendable rules = F.ListAlloc(PROPERTIES.length);
          for (String name : PROPERTIES) {
            IExpr value = measureChannels(name, channels, samples.sampleRate);
            if (value.isPresent()) {
              rules.append(F.Rule(F.stringx(name), value));
            }
          }
          IExpr association = engine.evaluate(F.unaryAST1(S.Association, rules));
          selected = engine.evaluate(F.unaryAST1(ast.arg2(), association)).isTrue();
        }
        if (selected) {
          if (start >= 0 && w[0] <= end) {
            end = Math.max(end, w[0] + w[1]);
          } else {
            if (start >= 0) {
              intervals.append(interval(start, end, samples.sampleRate));
            }
            start = w[0];
            end = w[0] + w[1];
          }
        }
      }
      if (start >= 0) {
        intervals.append(interval(start, end, samples.sampleRate));
      }
      return intervals;
    }

    private static IExpr interval(int start, int end, int rate) {
      return F.List(F.num((double) start / rate), F.num((double) end / rate));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** The most points of a channel <code>AudioPlot</code> draws. */
  private static final int MAX_POINTS = 4000;

  /**
   * <code>AudioPlot(audio)</code>, <code>AudioPlot({audio1, ...})</code> - the waveform of every
   * channel over the time in seconds, drawn by <code>ListLinePlot</code>. A long channel is drawn
   * by the smallest and the largest sample of each of 2000 stretches.
   */
  private static class AudioPlot extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST items = ast.arg1().isList() ? (IAST) ast.arg1() : F.List(ast.arg1());
      IASTAppendable curves = F.ListAlloc();
      for (IExpr item : items) {
        AudioSamples samples = SoundSynthesis.of(item, engine);
        if (samples == null) {
          return Errors.printMessage(S.AudioPlot, "audio", F.list(item), engine);
        }
        for (double[] channel : samples.channels) {
          curves.append(curve(channel, samples.sampleRate));
        }
      }
      IASTAppendable plot = F.ast(S.ListLinePlot);
      plot.append(curves);
      for (int i = 2; i < ast.size(); i++) {
        plot.append(ast.get(i));
      }
      return engine.evaluate(plot);
    }

    private static IAST curve(double[] channel, int rate) {
      int n = channel.length;
      if (n <= MAX_POINTS) {
        return F.mapRange(0, n, i -> F.List(F.num((double) i / rate), F.num(channel[i])));
      }
      int stretches = MAX_POINTS / 2;
      IASTAppendable points = F.ListAlloc(MAX_POINTS);
      for (int k = 0; k < stretches; k++) {
        int from = (int) ((long) k * n / stretches);
        int to = (int) ((long) (k + 1) * n / stretches);
        int low = from;
        int high = from;
        for (int i = from; i < to; i++) {
          if (channel[i] < channel[low]) {
            low = i;
          }
          if (channel[i] > channel[high]) {
            high = i;
          }
        }
        int first = Math.min(low, high);
        int second = Math.max(low, high);
        points.append(F.List(F.num((double) first / rate), F.num(channel[first])));
        if (second != first) {
          points.append(F.List(F.num((double) second / rate), F.num(channel[second])));
        }
      }
      return points;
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

  public static void initialize() {
    Initializer.init();
  }

  private AudioAnalysisFunctions() {}
}
