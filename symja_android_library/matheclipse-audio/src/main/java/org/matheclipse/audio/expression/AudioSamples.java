package org.matheclipse.audio.expression;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The samples of an audio object: one array of machine reals in <code>-1 ... 1</code> per channel,
 * the sample rate in Hertz and the sample type.
 *
 * <p>
 * The normal form of an audio object is <code>Audio(data, SampleRate -> r)</code> for samples of
 * the type <code>"Real32"</code>, and <code>Audio(data, "type", SampleRate -> r)</code> for the
 * other types. <code>data</code> is a list of samples for one channel and a list of channels for
 * several; the samples of an integer type are the integers of that type, those of a real type the
 * reals themselves.
 */
public final class AudioSamples {

  public static final String REAL32 = "Real32";
  public static final String REAL64 = "Real64";
  public static final String SIGNED_INTEGER8 = "SignedInteger8";
  public static final String SIGNED_INTEGER16 = "SignedInteger16";
  public static final String SIGNED_INTEGER32 = "SignedInteger32";

  /** The sample rate of an audio object which doesn't give one. */
  public static final int DEFAULT_SAMPLE_RATE = 44100;

  /** <code>[channel][sample]</code> */
  public final double[][] channels;
  public final int sampleRate;
  public final String type;

  public AudioSamples(double[][] channels, int sampleRate, String type) {
    this.channels = channels;
    this.sampleRate = sampleRate;
    this.type = type;
  }

  public AudioSamples(double[][] channels, int sampleRate) {
    this(channels, sampleRate, REAL32);
  }

  public int length() {
    return channels[0].length;
  }

  public int channelCount() {
    return channels.length;
  }

  /** The duration in seconds. */
  public double duration() {
    return (double) length() / sampleRate;
  }

  /** Samples of the same rate and type. */
  public AudioSamples with(double[][] newChannels) {
    return new AudioSamples(newChannels, sampleRate, type);
  }

  /** Whether <code>type</code> is the name of an audio sample type. */
  public static boolean isType(String type) {
    return REAL32.equals(type) || REAL64.equals(type) || bits(type) > 0;
  }

  /** The bits of an integer sample type, <code>0</code> for a real one. */
  public static int bits(String type) {
    if (SIGNED_INTEGER8.equals(type)) {
      return 8;
    }
    if (SIGNED_INTEGER16.equals(type)) {
      return 16;
    }
    if (SIGNED_INTEGER32.equals(type)) {
      return 32;
    }
    return 0;
  }

  /** The number of Hertz of a sample rate, which may be a quantity. */
  private static IExpr hertz(IExpr rate) {
    return rate.isQuantity()
        ? EvalEngine.get().evaluate(F.QuantityMagnitude(rate, F.stringx("Hertz")))
        : rate;
  }

  /** The order of the sample types: a real type is more precise than every integer type. */
  static int precision(String type) {
    int bits = bits(type);
    return bits > 0 ? bits : REAL32.equals(type) ? 100 : 200;
  }

  /**
   * The integer of an integer type for a sample: a positive sample scaled by the largest positive
   * integer, a negative one by <code>2^(bits-1)</code>, rounded half to even and clipped to the
   * range of the type. This inverts {@link #fromInteger(double, int)}.
   */
  public static long toInteger(double sample, int bits) {
    double scale = Math.pow(2.0, bits - 1);
    double value = Math.rint(sample >= 0 ? sample * (scale - 1.0) : sample * scale);
    return (long) Math.max(-scale, Math.min(scale - 1.0, value));
  }

  /**
   * The sample of an integer of an integer type: divided by the largest positive integer for
   * positive values and by <code>2^(bits-1)</code> for negative ones.
   */
  public static double fromInteger(double value, int bits) {
    double scale = Math.pow(2.0, bits - 1);
    double integer = Math.rint(value);
    return integer >= 0 ? integer / (scale - 1.0) : integer / scale;
  }

  /**
   * The samples of an audio object, or <code>null</code> if <code>expr</code> is none. A sound is
   * not an audio object here; {@link SoundSynthesis} turns one into samples.
   */
  public static AudioSamples of(IExpr expr) {
    if (!expr.isAST(S.Audio) || expr.argSize() < 1) {
      return null;
    }
    IAST audio = (IAST) expr;
    IExpr data = audio.arg1();
    String type = REAL32;
    int sampleRate = DEFAULT_SAMPLE_RATE;
    for (int i = 2; i < audio.size(); i++) {
      IExpr arg = audio.get(i);
      if (arg.isString() && i == 2) {
        type = arg.toString();
        if (!isType(type)) {
          return null;
        }
      } else if (arg.isRuleAST()) {
        if (arg.first() == S.SampleRate) {
          int rate = hertz(arg.second()).toIntDefault();
          if (rate <= 0) {
            return null;
          }
          sampleRate = rate;
        }
      } else {
        return null;
      }
    }
    if (data.head() == S.NumericArray) {
      data = EvalEngine.get().evaluate(F.unaryAST1(S.Normal, data));
    }
    double[][] channels = channels(data, bits(type));
    return channels == null ? null : new AudioSamples(channels, sampleRate, type);
  }

  /**
   * The channels of a list of samples or of a list of channels.
   *
   * @param bits the bits of the integer type the samples are given in, <code>0</code> for reals
   * @return <code>null</code> if <code>data</code> is neither
   */
  public static double[][] channels(IExpr data, int bits) {
    if (!data.isList() || data.argSize() == 0) {
      return null;
    }
    IAST list = (IAST) data;
    if (list.arg1().isList()) {
      int length = list.arg1().argSize();
      if (length == 0) {
        return null;
      }
      double[][] result = new double[list.argSize()][];
      for (int c = 0; c < result.length; c++) {
        IExpr channel = list.get(c + 1);
        if (!channel.isList() || channel.argSize() != length) {
          return null;
        }
        result[c] = samples((IAST) channel, bits);
        if (result[c] == null) {
          return null;
        }
      }
      return result;
    }
    double[] samples = samples(list, bits);
    return samples == null ? null : new double[][] {samples};
  }

  private static double[] samples(IAST list, int bits) {
    double[] result = new double[list.argSize()];
    for (int i = 0; i < result.length; i++) {
      double value = list.get(i + 1).evalfNaN();
      if (Double.isNaN(value)) {
        return null;
      }
      result[i] = bits > 0 ? fromInteger(value, bits) : value;
    }
    return result;
  }

  /** The normal form of the audio object of these samples. */
  public IAST toAudio() {
    int bits = bits(type);
    IASTAppendable data = F.ListAlloc(channels.length);
    for (double[] channel : channels) {
      data.append(F.mapRange(0, channel.length,
          i -> bits > 0 ? F.ZZ(toInteger(channel[i], bits)) : F.num(channel[i])));
    }
    IExpr samples = channels.length == 1 ? data.arg1() : data;
    IExpr rate = F.Rule(S.SampleRate, F.ZZ(sampleRate));
    if (REAL32.equals(type)) {
      return F.binaryAST2(S.Audio, samples, rate);
    }
    return F.ternaryAST3(S.Audio, samples, F.stringx(type), rate);
  }

  /** The samples as a list of channels. */
  public IAST toChannelList() {
    IASTAppendable data = F.ListAlloc(channels.length);
    for (double[] channel : channels) {
      data.append(F.mapRange(0, channel.length, i -> F.num(channel[i])));
    }
    return data;
  }
}
