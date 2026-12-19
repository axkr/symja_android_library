package org.matheclipse.audio.expression;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The samples of a sound: <code>Sound(primitive)</code>, <code>Sound({primitives...})</code> and
 * <code>Sound(primitives, dur)</code>, whose primitives are <code>SampledSoundList</code>,
 * <code>SampledSoundFunction</code>, <code>SoundNote</code> and audio objects. The primitives of a
 * list play one after the other; primitives of different sample rates are resampled to the highest
 * one, the missing channels of primitives of fewer channels are silent. A sound of rests only is
 * no sound.
 */
public final class SoundSynthesis {

  /** The sample rate of sampled sounds without a rate. */
  public static final int SAMPLED_SAMPLE_RATE = 8000;

  /** The sample rate of synthesized notes. */
  public static final int NOTE_SAMPLE_RATE = 44100;

  /** The largest number of samples a sound may have. */
  private static final long MAX_SAMPLES = 50_000_000L;

  /**
   * The samples of a sound, an audio object, or a primitive of a sound.
   *
   * @return <code>null</code> if <code>expr</code> is none of them
   */
  public static AudioSamples of(IExpr expr, EvalEngine engine) {
    if (expr.isAST(S.Audio)) {
      return AudioSamples.of(expr);
    }
    if (expr.isAST(S.Sound) && expr.argSize() >= 1) {
      if (onlyRests(expr.first())) {
        return null;
      }
      AudioSamples samples = primitives(expr.first(), engine);
      if (samples == null) {
        return null;
      }
      if (expr.argSize() == 2) {
        double duration = expr.second().evalfNaN();
        if (!(duration > 0.0)) {
          return null;
        }
        return resample(samples, samples.sampleRate, duration);
      }
      return samples;
    }
    return primitives(expr, engine);
  }

  /** Whether the primitives of a sound are rests and nothing else. */
  private static boolean onlyRests(IExpr primitives) {
    if (primitives.isList()) {
      return ((IAST) primitives).forAll(p -> onlyRests(p));
    }
    if (!primitives.isAST(S.SoundNote)) {
      return false;
    }
    IExpr pitch = primitives.argSize() >= 1 ? primitives.first() : F.C0;
    if (pitch.isList()) {
      return ((IAST) pitch).forAll(p -> isRest(p));
    }
    return isRest(pitch);
  }

  private static boolean isRest(IExpr pitch) {
    return pitch == S.None || pitch.isString("Rest");
  }

  /** Whether a sound has a <code>SoundNote</code> among its primitives. */
  public static boolean hasNotes(IExpr sound) {
    if (sound.isAST(S.SoundNote)) {
      return true;
    }
    if (sound.isAST(S.Sound) && sound.argSize() >= 1) {
      return hasNotes(sound.first());
    }
    if (sound.isList()) {
      return ((IAST) sound).exists(p -> hasNotes(p));
    }
    return false;
  }

  /** The length of a rendered note sound: blocks of 64 samples and 2 more blocks of release. */
  public static AudioSamples renderedNotes(AudioSamples samples) {
    int n = samples.length();
    int length = 64 * ((n + 63) / 64 + 2);
    double[][] channels = new double[samples.channelCount()][];
    for (int c = 0; c < channels.length; c++) {
      channels[c] = java.util.Arrays.copyOf(samples.channels[c], length);
    }
    return samples.with(channels);
  }

  private static AudioSamples primitives(IExpr expr, EvalEngine engine) {
    if (expr.isList() && expr.argSize() > 0 && ((IAST) expr).forAll(x -> isTimedNote(x))) {
      return timedNotes((IAST) expr, engine);
    }
    List<AudioSamples> parts = new ArrayList<AudioSamples>();
    if (expr.isList()) {
      // the parts follow each other: stop before their lengths add up to more than a sound holds
      long total = 0;
      for (IExpr item : (IAST) expr) {
        AudioSamples part = primitive(item, engine);
        if (part == null) {
          return null;
        }
        total += part.length();
        if (total > MAX_SAMPLES) {
          return null;
        }
        parts.add(part);
      }
    } else {
      AudioSamples part = primitive(expr, engine);
      if (part == null) {
        return null;
      }
      parts.add(part);
    }
    return parts.isEmpty() ? null : join(parts);
  }

  private static AudioSamples primitive(IExpr expr, EvalEngine engine) {
    if (expr.isAST(S.Audio)) {
      return AudioSamples.of(expr);
    }
    if (expr.isAST(S.Sound)) {
      return of(expr, engine);
    }
    if (expr.isAST(S.SampledSoundList) && expr.argSize() >= 1) {
      int rate = expr.argSize() >= 2 ? expr.second().toIntDefault() : SAMPLED_SAMPLE_RATE;
      double[][] channels = AudioSamples.channels(expr.first(), 0);
      if (rate <= 0 || channels == null) {
        return null;
      }
      return new AudioSamples(channels, rate);
    }
    if (expr.isAST(S.SampledSoundFunction) && expr.argSize() >= 2) {
      long n = expr.second().toIntDefault();
      int rate = expr.argSize() >= 3 ? ((IAST) expr).arg3().toIntDefault() : SAMPLED_SAMPLE_RATE;
      if (n <= 0 || n > MAX_SAMPLES || rate <= 0) {
        return null;
      }
      IExpr f = expr.first();
      double[][] channels = null;
      for (int i = 0; i < n; i++) {
        if ((i & 0x3FF) == 0) {
          engine.checkTimeLimit();
        }
        IExpr value = engine.evaluate(F.unaryAST1(f, F.ZZ(i + 1)));
        if (channels == null) {
          channels = new double[value.isList() ? value.argSize() : 1][(int) n];
        }
        for (int c = 0; c < channels.length; c++) {
          double sample = (value.isList() ? value.getAt(c + 1) : value).evalfNaN();
          if (Double.isNaN(sample)) {
            return null;
          }
          channels[c][i] = sample;
        }
      }
      return new AudioSamples(channels, rate);
    }
    if (expr.isAST(S.SoundNote)) {
      return note((IAST) expr, engine);
    }
    if (expr.isAST() && Music.isMusicHead(expr.head())) {
      return music(expr, engine);
    }
    return null;
  }

  /** The samples of a music object: the samples of its sound of notes. */
  private static AudioSamples music(IExpr expr, EvalEngine engine) {
    IAST sound = Music.sound(expr, engine);
    return sound == null ? null : of(sound, engine);
  }

  /** Whether <code>expr</code> is <code>SoundNote(pitch, {start, end}, ...)</code>. */
  private static boolean isTimedNote(IExpr expr) {
    return expr.isAST(S.SoundNote) && expr.argSize() >= 2 && expr.second().isList2();
  }

  /**
   * The samples of notes <code>SoundNote(pitch, {start, end}, ...)</code> at their times in
   * seconds, sounding together where they overlap.
   */
  private static AudioSamples timedNotes(IAST notes, EvalEngine engine) {
    double end = 0.0;
    for (IExpr note : notes) {
      end = Math.max(end, note.second().second().evalfNaN());
    }
    long length = Math.round(end * NOTE_SAMPLE_RATE);
    if (!(end > 0.0) || length > MAX_SAMPLES) {
      return null;
    }
    double[][] channels = new double[2][(int) length];
    for (IExpr note : notes) {
      double start = note.second().first().evalfNaN();
      if (!(start >= 0.0)) {
        return null;
      }
      AudioSamples samples = note((IAST) note, engine);
      if (samples == null) {
        return null;
      }
      int offset = (int) Math.round(start * NOTE_SAMPLE_RATE);
      for (int c = 0; c < 2; c++) {
        double[] source = samples.channels[Math.min(c, samples.channelCount() - 1)];
        for (int i = 0; i < source.length && offset + i < length; i++) {
          channels[c][offset + i] += source[i];
        }
      }
    }
    return new AudioSamples(channels, NOTE_SAMPLE_RATE);
  }

  /**
   * <code>SoundNote(pitch)</code>, <code>SoundNote(pitch, dur)</code>: a tone of the semitone
   * <code>pitch</code> above middle C (or the pitch named like <code>"C4"</code>,
   * <code>"F#3"</code>, <code>"Bb"</code>), a chord for a list of pitches, silence for
   * <code>None</code> or <code>"Rest"</code>; one second long by default, in two equal channels at
   * 44100 Hertz. The tone is a sine with two overtones under a short attack and a decay.
   */
  private static AudioSamples note(IAST note, EvalEngine engine) {
    double duration = 1.0;
    if (note.argSize() >= 2) {
      IExpr dur = note.arg2();
      if (dur.isList2()) {
        duration = dur.second().evalfNaN() - dur.first().evalfNaN();
      } else {
        duration = dur.evalfNaN();
      }
      if (!(duration >= 0.0) || duration > 3600.0) {
        return null;
      }
    }
    List<Double> semitones = new ArrayList<Double>();
    IExpr pitch = note.argSize() >= 1 ? note.arg1() : F.C0;
    if (pitch.isList()) {
      for (IExpr p : (IAST) pitch) {
        Double semitone = semitone(p);
        if (semitone == null) {
          return null;
        }
        if (!semitone.isNaN()) {
          semitones.add(semitone);
        }
      }
    } else {
      Double semitone = semitone(pitch);
      if (semitone == null) {
        return null;
      }
      if (!semitone.isNaN()) {
        semitones.add(semitone);
      }
    }
    long length = Math.round(duration * NOTE_SAMPLE_RATE);
    if (length > MAX_SAMPLES) {
      return null;
    }
    int n = (int) length;
    double[] samples = new double[n];
    double attack = 0.01 * NOTE_SAMPLE_RATE;
    for (double semitone : semitones) {
      double frequency = 440.0 * Math.pow(2.0, (semitone - 9.0) / 12.0);
      for (int i = 0; i < n; i++) {
        if ((i & 0xFFFF) == 0) {
          engine.checkTimeLimit();
        }
        double t = (double) i / NOTE_SAMPLE_RATE;
        double envelope = Math.min(1.0, i / attack) * Math.exp(-3.0 * t / Math.max(duration, 0.1));
        double phase = 2.0 * Math.PI * frequency * t;
        samples[i] += envelope
            * (Math.sin(phase) + 0.5 * Math.sin(2.0 * phase) + 0.25 * Math.sin(3.0 * phase))
            / (1.75 * semitones.size());
      }
    }
    return new AudioSamples(new double[][] {samples, samples.clone()}, NOTE_SAMPLE_RATE);
  }

  private static final String NOTE_NAMES = "C D EF G A B";

  /**
   * The semitones above middle C of a pitch: a number, or a name of a letter, accidentals
   * <code>#</code> or <code>b</code> and an octave (4 if none is given).
   *
   * @return <code>NaN</code> for a rest, <code>null</code> if <code>pitch</code> is no pitch
   */
  public static Double semitone(IExpr pitch) {
    if (pitch == S.None || pitch.isString("Rest")) {
      return Double.NaN;
    }
    if (pitch.isString()) {
      String name = pitch.toString();
      if (name.isEmpty()) {
        return null;
      }
      int letter = NOTE_NAMES.indexOf(Character.toUpperCase(name.charAt(0)));
      if (letter < 0 || name.charAt(0) == ' ') {
        return null;
      }
      int i = 1;
      int accidental = 0;
      while (i < name.length() && (name.charAt(i) == '#' || name.charAt(i) == 'b')) {
        accidental += name.charAt(i) == '#' ? 1 : -1;
        i++;
      }
      int octave = 4;
      if (i < name.length()) {
        try {
          octave = Integer.parseInt(name.substring(i));
        } catch (NumberFormatException nfe) {
          return null;
        }
      }
      return (double) (letter + accidental + 12 * (octave - 4));
    }
    double value = pitch.evalfNaN();
    return Double.isNaN(value) ? null : value;
  }

  /**
   * The parts one after the other, at the highest sample rate and with the most channels; the
   * missing channels of a part are silent.
   */
  public static AudioSamples join(List<AudioSamples> parts) {
    List<AudioSamples> resampled = sameRate(parts);
    int channelCount = 0;
    long length = 0;
    for (AudioSamples part : resampled) {
      channelCount = Math.max(channelCount, part.channelCount());
      length += part.length();
    }
    if (length == 0 || length > MAX_SAMPLES) {
      return null;
    }
    double[][] channels = new double[channelCount][(int) length];
    int offset = 0;
    for (AudioSamples part : resampled) {
      for (int c = 0; c < part.channelCount(); c++) {
        System.arraycopy(part.channels[c], 0, channels[c], offset, part.length());
      }
      offset += part.length();
    }
    return new AudioSamples(channels, resampled.get(0).sampleRate, parts.get(0).type);
  }

  /**
   * The channels of all parts, one after the other, at the highest sample rate and with silence
   * after the end of the shorter parts; of the most precise sample type.
   *
   * @return <code>null</code> if there are too many samples
   */
  public static AudioSamples combine(List<AudioSamples> parts) {
    List<AudioSamples> resampled = sameRate(parts);
    int channelCount = 0;
    int length = 0;
    String type = parts.get(0).type;
    for (AudioSamples part : resampled) {
      channelCount += part.channelCount();
      if (AudioSamples.precision(part.type) > AudioSamples.precision(type)) {
        type = part.type;
      }
      length = Math.max(length, part.length());
    }
    if (length == 0 || (long) length * channelCount > MAX_SAMPLES) {
      return null;
    }
    double[][] channels = new double[channelCount][];
    int offset = 0;
    for (AudioSamples part : resampled) {
      for (double[] channel : part.channels) {
        channels[offset++] = Arrays.copyOf(channel, length);
      }
    }
    return new AudioSamples(channels, resampled.get(0).sampleRate, type);
  }

  /** The parts at the highest of their sample rates. */
  private static List<AudioSamples> sameRate(List<AudioSamples> parts) {
    int rate = 0;
    for (AudioSamples part : parts) {
      rate = Math.max(rate, part.sampleRate);
    }
    List<AudioSamples> result = new ArrayList<AudioSamples>(parts.size());
    for (AudioSamples part : parts) {
      result.add(part.sampleRate == rate ? part : resample(part, rate, part.duration()));
    }
    return result;
  }

  /** The half width of the Lanczos kernel in samples. */
  private static final int LANCZOS = 3;

  private static double sinc(double x) {
    return x == 0.0 ? 1.0 : Math.sin(Math.PI * x) / (Math.PI * x);
  }

  /**
   * The samples resampled to the rate <code>rate</code> and the duration <code>duration</code> in
   * seconds by the Lanczos kernel <code>sinc(d)*sinc(d/3)</code>, its weights normalized to the sum
   * 1 at every sample. The centre of the new sample <code>j</code> is the position
   * <code>(j+1/2)*m/n-1/2</code> of the <code>m</code> old samples; the first and the last old
   * sample continue beyond the ends. For fewer new samples the kernel widens by
   * <code>m/n</code>.
   */
  public static AudioSamples resample(AudioSamples samples, int rate, double duration) {
    int n = Math.max(1, (int) Math.round(duration * rate));
    int m = samples.length();
    double step = (double) m / n;
    double scale = Math.max(1.0, step);
    double radius = LANCZOS * scale;
    double[][] channels = new double[samples.channelCount()][n];
    for (int c = 0; c < channels.length; c++) {
      double[] source = samples.channels[c];
      for (int j = 0; j < n; j++) {
        double position = (j + 0.5) * step - 0.5;
        int from = (int) Math.ceil(position - radius);
        int to = (int) Math.floor(position + radius);
        double sum = 0.0;
        double weights = 0.0;
        for (int i = from; i <= to; i++) {
          double d = (position - i) / scale;
          if (Math.abs(d) >= LANCZOS) {
            continue;
          }
          double w = sinc(d) * sinc(d / LANCZOS);
          sum += w * source[Math.max(0, Math.min(m - 1, i))];
          weights += w;
        }
        channels[c][j] = weights == 0.0 ? 0.0 : sum / weights;
      }
    }
    return new AudioSamples(channels, rate, samples.type);
  }

  private SoundSynthesis() {}
}
