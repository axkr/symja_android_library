package org.matheclipse.audio.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.audio.expression.AudioSamples;
import org.matheclipse.audio.expression.Music;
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
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Audio objects, their properties and their editing: <code>Audio</code>, <code>AudioQ</code>,
 * <code>AudioData</code>, <code>AudioChannels</code>, <code>AudioLength</code>,
 * <code>AudioSampleRate</code>, <code>AudioType</code>, <code>Duration</code>,
 * <code>AudioJoin</code>, <code>AudioPad</code>, <code>AudioTrim</code>, <code>AudioReverse</code>,
 * <code>AudioAmplify</code>, <code>AudioNormalize</code> and <code>AudioPitchShift</code>.
 */
public class AudioFunctions {

  private static class Initializer {

    private static void init() {
      S.Audio.setEvaluator(new Audio());
      S.AudioQ.setEvaluator(new AudioQ());
      S.AudioData.setEvaluator(new AudioData());
      S.AudioChannels.setEvaluator(new AudioChannels());
      S.AudioChannelCombine.setEvaluator(new AudioChannelCombine());
      S.AudioChannelSeparate.setEvaluator(new AudioChannelSeparate());
      S.AudioLength.setEvaluator(new AudioLength());
      S.AudioSampleRate.setEvaluator(new AudioSampleRate());
      S.AudioType.setEvaluator(new AudioType());
      S.Duration.setEvaluator(new Duration());
      S.AudioJoin.setEvaluator(new AudioJoin());
      S.AudioPad.setEvaluator(new AudioPad());
      S.AudioTrim.setEvaluator(new AudioTrim());
      S.AudioReverse.setEvaluator(new AudioReverse());
      S.AudioAmplify.setEvaluator(new AudioAmplify());
      S.AudioNormalize.setEvaluator(new AudioNormalize());
      S.AudioPitchShift.setEvaluator(new AudioPitchShift());
    }
  }

  /** An evaluator of a function whose first argument is an audio object or a sound. */
  private abstract static class AudioEvaluator extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = samples(ast, engine);
      if (samples == null) {
        return F.NIL;
      }
      return evaluate(samples, ast, engine);
    }

    /** The result for the samples of the first argument, {@link F#NIL} if there is none. */
    @AllowNIL
    abstract IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine);

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * The samples of the first argument of <code>ast</code>, an audio object or a sound.
   *
   * @return <code>null</code> after the message <code>audio</code> if the argument is neither
   */
  static AudioSamples samples(IAST ast, EvalEngine engine) {
    AudioSamples samples = SoundSynthesis.of(ast.arg1(), engine);
    if (samples == null) {
      Errors.printMessage(ast.topHead(), "audio", F.list(ast.arg1()), engine);
    }
    return samples;
  }

  /**
   * A time in seconds: a number, or a quantity of time. <code>Quantity(n, "Samples")</code> counts
   * samples of the rate <code>rate</code>.
   *
   * @return <code>NaN</code> if <code>time</code> is no time
   */
  static double seconds(IExpr time, int rate, EvalEngine engine) {
    if (time.isQuantity()) {
      IExpr unit = time.second();
      if (unit.isString("Samples")) {
        double samples = time.first().evalfNaN();
        return samples / rate;
      }
      IExpr magnitude = engine.evaluate(F.QuantityMagnitude(
          F.binaryAST2(S.UnitConvert, time, F.stringx("Seconds"))));
      return magnitude.evalfNaN();
    }
    return time.evalfNaN();
  }

  /**
   * <code>Audio(data)</code>, <code>Audio(data, "type")</code>, <code>Audio(data, SampleRate -> r)
   * </code> - an audio object of the samples <code>data</code>, a list of samples for one channel
   * or a list of channels; <code>Audio(snd)</code> - the audio object of a sound, which for a sound
   * of notes is filled with silence to whole blocks of 64 samples and two more blocks. The samples of
   * the type <code>"Real32"</code> (the default) or <code>"Real64"</code> are reals in
   * <code>-1 ... 1</code>, those of <code>"SignedInteger8"</code>, <code>"SignedInteger16"</code>
   * and <code>"SignedInteger32"</code> the integers of the type. The sample rate is 44100 by
   * default; <code>Audio(audio)</code> is <code>audio</code>. An audio object evaluates to the
   * normal form <code>Audio(data, SampleRate -> r)</code>,
   * with the type behind the data if it is not <code>"Real32"</code>.
   */
  private static class Audio extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      AudioSamples samples;
      if (arg1.isAST(S.Audio) && ast.argSize() == 1) {
        // an audio object is its own audio object
        samples = AudioSamples.of(arg1);
      } else if (arg1.isAST(S.Sound) || arg1.isAST(S.SampledSoundList)
          || arg1.isAST(S.SampledSoundFunction) || arg1.isAST(S.SoundNote)
          || (arg1.isAST() && Music.isMusicHead(arg1.head()))) {
        samples = SoundSynthesis.of(arg1, engine);
        if (samples != null && SoundSynthesis.hasNotes(arg1)) {
          samples = SoundSynthesis.renderedNotes(samples);
        }
      } else {
        samples = AudioSamples.of(ast);
      }
      if (samples == null) {
        return Errors.printMessage(S.Audio, "audioin", F.list(arg1), engine);
      }
      IAST normal = samples.toAudio();
      return normal.equals(ast) ? F.NIL : normal;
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

  /** <code>AudioQ(expr)</code> - whether <code>expr</code> is a valid audio object. */
  private static class AudioQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(AudioSamples.of(ast.arg1()) != null);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }
  }

  /**
   * <code>AudioData(audio)</code> - the samples as a list of channels;
   * <code>AudioData(audio, "type")</code> - the samples as an audio object of that type stores
   * them: the integers of <code>"SignedInteger8"</code>, <code>"SignedInteger16"</code> or
   * <code>"SignedInteger32"</code>, the reals of <code>"Real32"</code> or <code>"Real64"</code>.
   */
  private static class AudioData extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      if (ast.argSize() == 1 || ast.arg2() == S.Automatic) {
        return samples.toChannelList();
      }
      if (!ast.arg2().isString() || !AudioSamples.isType(ast.arg2().toString())) {
        return F.NIL;
      }
      int bits = AudioSamples.bits(ast.arg2().toString());
      if (bits == 0) {
        return samples.toChannelList();
      }
      IASTAppendable data = F.ListAlloc(samples.channelCount());
      for (double[] channel : samples.channels) {
        data.append(
            F.mapRange(0, channel.length, i -> F.ZZ(AudioSamples.toInteger(channel[i], bits))));
      }
      return data;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** <code>AudioChannels(audio)</code> - the number of channels. */
  private static class AudioChannels extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      return F.ZZ(samples.channelCount());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>AudioLength(audio)</code> - the number of samples of a channel, in samples. */
  private static class AudioLength extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      return F.Quantity(F.ZZ(samples.length()), F.stringx("Samples"));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>AudioSampleRate(audio)</code> - the sample rate in Hertz. */
  private static class AudioSampleRate extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      return F.Quantity(F.ZZ(samples.sampleRate), F.stringx("Hertz"));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>AudioType(audio)</code> - the type of the samples. */
  private static class AudioType extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = AudioSamples.of(ast.arg1());
      if (samples == null) {
        return Errors.printMessage(S.AudioType, "audio", F.list(ast.arg1()), engine);
      }
      return F.stringx(samples.type);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }
  }

  /**
   * <code>Duration(audio)</code> - the duration of an audio object or a sound in seconds;
   * <code>Duration(audio, unit)</code> - in the unit of time <code>unit</code>.
   */
  private static class Duration extends AudioEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      AudioSamples samples = SoundSynthesis.of(ast.arg1(), engine);
      if (samples == null) {
        return Errors.printMessage(S.Duration, "durinv", F.list(ast.arg1()), engine);
      }
      return evaluate(samples, ast, engine);
    }

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      IExpr duration = F.Quantity(F.num(samples.duration()), F.stringx("Seconds"));
      if (ast.argSize() == 2) {
        return F.binaryAST2(S.UnitConvert, duration, ast.arg2());
      }
      return duration;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * The samples of the audio objects and sounds in <code>items</code>.
   *
   * @return <code>null</code> after the message <code>audio</code> if one of them is neither
   */
  private static List<AudioSamples> parts(IAST items, ISymbol head, EvalEngine engine) {
    List<AudioSamples> parts = new ArrayList<AudioSamples>(items.argSize());
    for (IExpr item : items) {
      AudioSamples part = SoundSynthesis.of(item, engine);
      if (part == null) {
        Errors.printMessage(head, "audio", F.list(item), engine);
        return null;
      }
      parts.add(part);
    }
    return parts;
  }

  /**
   * <code>AudioChannelCombine({audio1, audio2, ...})</code> - one audio object with the channels of
   * all the audio objects, at the highest sample rate (others are resampled) and of the longest
   * duration (others end with silence).
   */
  private static class AudioChannelCombine extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      List<AudioSamples> parts = parts((IAST) ast.arg1(), S.AudioChannelCombine, engine);
      if (parts == null || parts.isEmpty()) {
        return F.NIL;
      }
      AudioSamples combined = SoundSynthesis.combine(parts);
      return combined == null ? F.NIL : combined.toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>AudioChannelSeparate(audio)</code>, <code>AudioChannelSeparate(audio, All)</code> - the
   * list of the channels as audio objects with one channel;
   * <code>AudioChannelSeparate(audio, n)</code> - the channel <code>n</code>;
   * <code>AudioChannelSeparate(audio, {n1, n2, ...})</code> - the list of these channels.
   */
  private static class AudioChannelSeparate extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      IExpr spec = ast.argSize() == 2 ? ast.arg2() : S.All;
      if (spec == S.All) {
        return F.mapRange(0, samples.channelCount(), c -> channel(samples, c));
      }
      if (!spec.isList()) {
        int n = channelNumber(samples, spec);
        return n < 0 ? noChannel(samples, spec, engine) : channel(samples, n);
      }
      IASTAppendable result = F.ListAlloc(spec.argSize());
      for (IExpr element : (IAST) spec) {
        int n = channelNumber(samples, element);
        if (n < 0) {
          return noChannel(samples, spec, engine);
        }
        result.append(channel(samples, n));
      }
      return result;
    }

    /** The offset of the channel <code>spec</code>, <code>-1</code> if there is none. */
    private static int channelNumber(AudioSamples samples, IExpr spec) {
      int n = spec.isInteger() ? spec.toIntDefault() : -1;
      return n >= 1 && n <= samples.channelCount() ? n - 1 : -1;
    }

    private static @AllowNIL IExpr noChannel(AudioSamples samples, IExpr spec, EvalEngine engine) {
      // The channel specification should be a machine-sized integer between 1 and `1`, a list of
      // such numbers or All instead of `2`.
      return Errors.printMessage(S.AudioChannelSeparate, "achn",
          F.list(F.ZZ(samples.channelCount()), spec), engine);
    }

    private static IExpr channel(AudioSamples samples, int c) {
      return samples.with(new double[][] {samples.channels[c]}).toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>AudioJoin(audio1, audio2, ...)</code>, <code>AudioJoin({audio1, audio2, ...})</code> -
   * the audio objects one after the other, at the highest sample rate (others are interpolated
   * linearly) and with the most channels (the missing channels of others are silent).
   */
  private static class AudioJoin extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST items = ast.argSize() == 1 && ast.arg1().isList() ? (IAST) ast.arg1() : ast;
      List<AudioSamples> parts = parts(items, S.AudioJoin, engine);
      if (parts == null || parts.isEmpty()) {
        return F.NIL;
      }
      AudioSamples joined = SoundSynthesis.join(parts);
      return joined == null ? F.NIL : joined.toAudio();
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
   * <code>AudioPad(audio, t)</code> - the audio object with <code>t</code> seconds of silence at
   * the end; <code>AudioPad(audio, {t1, t2})</code> - at the start and at the end;
   * <code>AudioPad(audio, t, val)</code> - padded with the sample <code>val</code>. A time may be a
   * quantity, <code>Quantity(n, "Samples")</code> counts samples.
   */
  private static class AudioPad extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      IExpr spec = ast.arg2();
      double before = 0.0;
      double after;
      if (spec.isList2()) {
        before = seconds(spec.first(), samples.sampleRate, engine);
        after = seconds(spec.second(), samples.sampleRate, engine);
      } else {
        after = seconds(spec, samples.sampleRate, engine);
      }
      double value = ast.argSize() == 3 ? ast.arg3().evalfNaN() : 0.0;
      if (!(before >= 0.0) || !(after >= 0.0) || Double.isNaN(value)) {
        return F.NIL;
      }
      long head = Math.round(before * samples.sampleRate);
      long tail = Math.round(after * samples.sampleRate);
      long length = head + samples.length() + tail;
      if (length > 50_000_000L) {
        return F.NIL;
      }
      double[][] channels = new double[samples.channelCount()][(int) length];
      for (int c = 0; c < channels.length; c++) {
        java.util.Arrays.fill(channels[c], value);
        System.arraycopy(samples.channels[c], 0, channels[c], (int) head, samples.length());
      }
      return samples.with(channels).toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>AudioTrim(audio)</code> - the audio object without the silence at its start and end,
   * the samples whose absolute values are below <code>10^-3</code> in every channel;
   * <code>AudioTrim(audio, t)</code> - the first <code>t</code> seconds;
   * <code>AudioTrim(audio, {t1, t2})</code> - the part from <code>t1</code> to <code>t2</code>
   * seconds, clipped to the duration. A time may be a quantity. A part without samples gives the
   * message <code>audiotrime</code>.
   */
  private static class AudioTrim extends AudioEvaluator {

    /** Samples whose absolute value is below this are silence. */
    private static final double SILENCE = 1.0e-3;

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      int n = samples.length();
      int start;
      int end;
      if (ast.argSize() == 1) {
        start = 0;
        while (start < n && silent(samples, start)) {
          start++;
        }
        end = n;
        while (end > start && silent(samples, end - 1)) {
          end--;
        }
        if (start >= end) {
          return F.NIL;
        }
      } else {
        IExpr spec = ast.arg2();
        double t1 = 0.0;
        double t2;
        if (spec.isList2()) {
          t1 = seconds(spec.first(), samples.sampleRate, engine);
          t2 = seconds(spec.second(), samples.sampleRate, engine);
        } else {
          t2 = seconds(spec, samples.sampleRate, engine);
        }
        if (Double.isNaN(t1) || Double.isNaN(t2)) {
          return F.NIL;
        }
        start = (int) Math.max(0, Math.min(n, Math.round(t1 * samples.sampleRate)));
        end = (int) Math.max(0, Math.min(n, Math.round(t2 * samples.sampleRate)));
        if (start >= end) {
          return Errors.printMessage(S.AudioTrim, "audiotrime", F.list(spec), engine);
        }
      }
      double[][] channels = new double[samples.channelCount()][];
      for (int c = 0; c < channels.length; c++) {
        channels[c] = java.util.Arrays.copyOfRange(samples.channels[c], start, end);
      }
      return samples.with(channels).toAudio();
    }

    private static boolean silent(AudioSamples samples, int i) {
      for (double[] channel : samples.channels) {
        if (Math.abs(channel[i]) >= SILENCE) {
          return false;
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** <code>AudioReverse(audio)</code> - the audio object played backwards. */
  private static class AudioReverse extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      int n = samples.length();
      double[][] channels = new double[samples.channelCount()][n];
      for (int c = 0; c < channels.length; c++) {
        for (int i = 0; i < n; i++) {
          channels[c][i] = samples.channels[c][n - 1 - i];
        }
      }
      return samples.with(channels).toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>AudioAmplify(audio, s)</code> - every sample multiplied by <code>s</code>. */
  private static class AudioAmplify extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      double factor = ast.arg2().evalfNaN();
      if (Double.isNaN(factor)) {
        return F.NIL;
      }
      return samples.with(scaled(samples.channels, factor)).toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static double[][] scaled(double[][] channels, double factor) {
    double[][] result = new double[channels.length][];
    for (int c = 0; c < channels.length; c++) {
      result[c] = new double[channels[c].length];
      for (int i = 0; i < channels[c].length; i++) {
        result[c][i] = channels[c][i] * factor;
      }
    }
    return result;
  }

  /**
   * <code>AudioNormalize(audio)</code> - the samples scaled so that the largest absolute value of
   * all channels is <code>1</code>; silence stays as it is.
   */
  private static class AudioNormalize extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      double max = 0.0;
      for (double[] channel : samples.channels) {
        for (double sample : channel) {
          max = Math.max(max, Math.abs(sample));
        }
      }
      if (max == 0.0) {
        return samples.toAudio();
      }
      return samples.with(scaled(samples.channels, 1.0 / max)).toAudio();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>AudioPitchShift(audio, r)</code> - the audio object with every frequency multiplied by
   * <code>r</code>, or shifted by <code>Quantity(n, "Semitones")</code>, <code>"Cents"</code> or
   * <code>"Octaves"</code>, at the same duration: the samples stretched in time by <code>r</code>
   * by overlap-adding Hann windowed frames, then resampled to the original length.
   */
  private static class AudioPitchShift extends AudioEvaluator {

    @Override
    IExpr evaluate(AudioSamples samples, IAST ast, EvalEngine engine) {
      double ratio = ratio(ast.arg2());
      if (!(ratio > 0.0) || ratio > 64.0 || ratio < 1.0 / 64.0) {
        return F.NIL;
      }
      int n = samples.length();
      double[][] channels = new double[samples.channelCount()][];
      for (int c = 0; c < channels.length; c++) {
        engine.checkTimeLimit();
        double[] stretched = stretch(samples.channels[c], ratio);
        channels[c] = new double[n];
        // reading the stretched samples faster by the ratio raises every frequency
        for (int i = 0; i < n; i++) {
          double position = i * ratio;
          int left = (int) Math.floor(position);
          double fraction = position - left;
          double a = left < stretched.length ? stretched[left] : 0.0;
          double b = left + 1 < stretched.length ? stretched[left + 1] : 0.0;
          channels[c][i] = a + fraction * (b - a);
        }
      }
      return samples.with(channels).toAudio();
    }

    /** The frequency ratio of a number or of a quantity of semitones, cents or octaves. */
    private static double ratio(IExpr spec) {
      if (spec.isQuantity()) {
        double amount = spec.first().evalfNaN();
        IExpr unit = spec.second();
        if (unit.isString("Semitones")) {
          return Math.pow(2.0, amount / 12.0);
        }
        if (unit.isString("Cents")) {
          return Math.pow(2.0, amount / 1200.0);
        }
        if (unit.isString("Octaves")) {
          return Math.pow(2.0, amount);
        }
        return Double.NaN;
      }
      return spec.evalfNaN();
    }

    /** The samples stretched in time by <code>ratio</code>, keeping their frequencies. */
    private static double[] stretch(double[] samples, double ratio) {
      int n = samples.length;
      int frame = 1024;
      while (frame > 16 && frame > n) {
        frame /= 2;
      }
      int synthesisHop = frame / 4;
      double analysisHop = synthesisHop / ratio;
      int length = (int) Math.ceil(n * ratio) + frame;
      double[] result = new double[length];
      double[] weight = new double[length];
      double[] window = new double[frame];
      for (int k = 0; k < frame; k++) {
        window[k] = 0.5 - 0.5 * Math.cos(2.0 * Math.PI * k / frame);
      }
      for (int m = 0;; m++) {
        int from = (int) Math.round(m * analysisHop);
        int to = m * synthesisHop;
        if (from >= n || to >= length) {
          break;
        }
        for (int k = 0; k < frame && to + k < length; k++) {
          double sample = from + k < n ? samples[from + k] : 0.0;
          result[to + k] += window[k] * sample;
          weight[to + k] += window[k];
        }
      }
      for (int i = 0; i < length; i++) {
        if (weight[i] > 1.0e-9) {
          result[i] /= weight[i];
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private AudioFunctions() {}
}
