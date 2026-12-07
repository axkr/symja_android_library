package org.matheclipse.audio.builtin;

import org.matheclipse.audio.expression.Music;
import org.matheclipse.audio.expression.SoundSynthesis;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.AutomaticPlotRange;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Sounds: <code>Play</code>, <code>ListPlay</code>, <code>EmitSound</code>,
 * <code>AudioCapture</code> and <code>WebAudioSearch</code>. <code>Sound</code>,
 * <code>SampledSoundList</code>, <code>SampledSoundFunction</code> and <code>SoundNote</code>
 * stay as they are; <code>Audio</code> and the audio functions turn them into samples.
 */
public class SoundFunctions {

  private static class Initializer {

    private static void init() {
      S.Sound.setEvaluator(new Sound());
      S.Play.setEvaluator(new Play());
      S.ListPlay.setEvaluator(new ListPlay());
      S.EmitSound.setEvaluator(new EmitSound());
      S.AudioCapture.setEvaluator(new Failed());
      S.WebAudioSearch.setEvaluator(new Failed());
    }
  }

  /**
   * <code>Sound(music)</code> - the sound of a music object: a <code>SoundNote</code> for each of
   * its notes and chords at its time in seconds. Other sounds stay as they are.
   */
  private static class Sound extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.arg1().isAST() && Music.isMusicHead(ast.arg1().head())) {
        IAST sound = Music.sound(ast.arg1(), engine);
        return sound == null ? F.NIL : sound;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** The default options of <code>Play</code> and <code>ListPlay</code>. */
  private static IAST playOptions() {
    return F.List(new IExpr[] {F.Rule(S.Epilog, F.CEmptyList), F.Rule(S.PlayRange, S.Automatic),
        F.Rule(S.Prolog, F.CEmptyList),
        F.Rule(S.SampleRate, F.ZZ(SoundSynthesis.SAMPLED_SAMPLE_RATE))});
  }

  /** The largest number of samples <code>Play</code> computes. */
  private static final long MAX_SAMPLES = 10_000_000L;

  /**
   * The options <code>SampleRate</code> and <code>PlayRange</code> from position
   * <code>from</code> on: <code>{rate, playRange}</code>. <code>Epilog</code> and
   * <code>Prolog</code> are accepted and do nothing. An invalid play range prints
   * <code>playr</code>.
   *
   * @return <code>null</code> if there is anything else, an invalid rate or an invalid play range
   */
  private static Object[] options(IAST ast, int from, EvalEngine engine) {
    int rate = SoundSynthesis.SAMPLED_SAMPLE_RATE;
    IExpr playRange = S.Automatic;
    for (int i = from; i < ast.size(); i++) {
      // the options of Play are held
      IExpr option = engine.evaluate(ast.get(i));
      if (!option.isRuleAST()) {
        return null;
      }
      if (option.first() == S.SampleRate) {
        rate = option.second().toIntDefault();
        if (rate <= 0) {
          return null;
        }
      } else if (option.first() == S.PlayRange) {
        playRange = option.second();
        if (!isPlayRange(playRange)) {
          // The value of PlayRange -> `1` is not a list of two machine-sized real numbers.
          Errors.printMessage(ast.topHead(), "playr", F.list(playRange), engine);
          return null;
        }
      } else if (option.first() == S.Epilog || option.first() == S.Prolog) {
        // nothing runs before or after a sound in a session without a sound device
      } else {
        return null;
      }
    }
    return new Object[] {rate, playRange};
  }

  /** <code>Automatic</code>, <code>All</code> or a list of two real numbers. */
  private static boolean isPlayRange(IExpr playRange) {
    if (playRange == S.Automatic || playRange == S.All) {
      return true;
    }
    return playRange.isList2() && Double.isFinite(playRange.first().evalfNaN())
        && Double.isFinite(playRange.second().evalfNaN());
  }

  /** How far the automatic play range reaches past the body of the samples, in body spans. */
  private static final double PLAY_RANGE_REACH = 1.5;

  /**
   * How much farther than {@link #PLAY_RANGE_REACH} the samples of a side have to run before it is
   * cut, in body spans.
   */
  private static final double PLAY_RANGE_OUTRUN = 1.0;

  /**
   * The samples scaled so that the play range <code>{lo, hi}</code> becomes <code>-1 ... 1</code>,
   * its middle <code>0</code>; with <code>clip</code> clipped to <code>-1 ... 0.99999</code>. The range
   * <code>All</code> is that of the samples of each channel. <code>Automatic</code> leaves the far
   * outliers of each channel out, so that a single spike does not push the rest of the signal
   * towards silence: the body of the samples lies between their quantiles <code>0.175</code> and
   * <code>0.825</code>, and a side that runs farther than {@link #PLAY_RANGE_REACH} plus
   * {@link #PLAY_RANGE_OUTRUN} body spans past it is cut {@link #PLAY_RANGE_REACH} spans past it
   * (see {@link AutomaticPlotRange}). A range of no width is widened by
   * <code>1</code> on both sides; a channel whose samples are all equal becomes <code>0</code>.
   *
   * @return <code>null</code> if the play range is invalid
   */
  private static double[][] scale(double[][] channels, IExpr playRange, boolean clip) {
    double lo = Double.NaN;
    double hi = Double.NaN;
    boolean automatic = playRange == S.Automatic || playRange == S.All;
    boolean trim = playRange == S.Automatic;
    if (!automatic) {
      if (!playRange.isList2()) {
        return null;
      }
      lo = playRange.first().evalfNaN();
      hi = playRange.second().evalfNaN();
      if (Double.isNaN(lo) || Double.isNaN(hi)) {
        return null;
      }
      if (lo == hi) {
        lo -= 1.0;
        hi += 1.0;
      }
    }
    double[][] result = new double[channels.length][];
    for (int c = 0; c < channels.length; c++) {
      double[] channel = channels[c];
      result[c] = new double[channel.length];
      if (automatic) {
        lo = Double.POSITIVE_INFINITY;
        hi = Double.NEGATIVE_INFINITY;
        for (double v : channel) {
          lo = Math.min(lo, v);
          hi = Math.max(hi, v);
        }
        if (lo == hi) {
          continue;
        }
        if (trim) {
          double[] body =
              AutomaticPlotRange.narrow(channel, null, lo, hi, PLAY_RANGE_REACH,
                  PLAY_RANGE_OUTRUN);
          if (body != null) {
            lo = body[0];
            hi = body[1];
          }
        }
      }
      double middle = (lo + hi) / 2.0;
      double half = (hi - lo) / 2.0;
      for (int i = 0; i < channel.length; i++) {
        double v = (channel[i] - middle) / half;
        result[c][i] = clip ? Math.max(-1.0, Math.min(0.99999, v)) : v;
      }
    }
    return result;
  }

  /**
   * <code>Sound(SampledSoundList(data, rate))</code> of the channels; <code>data</code> is the
   * list of samples of a single channel, the list of the channels of several.
   */
  private static IExpr sound(double[][] channels, int rate) {
    IASTAppendable data = F.ListAlloc(channels.length);
    for (double[] channel : channels) {
      data.append(F.mapRange(0, channel.length, i -> F.num(channel[i])));
    }
    IExpr samples = channels.length == 1 ? data.arg1() : data;
    return F.unaryAST1(S.Sound, F.binaryAST2(S.SampledSoundList, samples, F.ZZ(rate)));
  }

  /**
   * <code>Play(f, {t, tmin, tmax})</code> - the sound of the values of <code>f</code> at the
   * times <code>tmin + k/r</code> for <code>k = 1, 2, ...</code> up to <code>tmax</code>, at the
   * sample rate <code>r</code> (<code>SampleRate</code>, 8000 by default), scaled into
   * <code>-1 ... 1</code> by <code>PlayRange</code> without clipping, by default each channel by its
   * own range without its far outliers; a list of functions gives a channel for each. The result is <code>Sound(SampledSoundList(data, r))</code>.
   */
  private static class Play extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr iterator = ast.arg2();
      if (!iterator.isList() || iterator.argSize() != 3 || !iterator.first().isSymbol()) {
        return F.NIL;
      }
      Object[] options = options(ast, 3, engine);
      double tmin = iterator.second().evalfNaN();
      double tmax = iterator.last().evalfNaN();
      if (options == null || Double.isNaN(tmin) || Double.isNaN(tmax) || !(tmax > tmin)) {
        return F.NIL;
      }
      int rate = (Integer) options[0];
      long n = Math.round((tmax - tmin) * rate);
      if (n <= 0 || n > MAX_SAMPLES) {
        return F.NIL;
      }
      ISymbol t = (ISymbol) iterator.first();
      IExpr f = ast.arg1();
      IExpr function = F.Function(F.List(t), f);
      double[][] channels = null;
      for (int k = 1; k <= n; k++) {
        if ((k & 0x3FF) == 0) {
          engine.checkTimeLimit();
        }
        IExpr value =
            engine.evalN(F.unaryAST1(function, F.num(tmin + (double) k / rate)));
        if (channels == null) {
          channels = new double[value.isList() ? value.argSize() : 1][(int) n];
        }
        for (int c = 0; c < channels.length; c++) {
          double sample = (value.isList() ? value.getAt(c + 1) : value).evalfNaN();
          if (Double.isNaN(sample)) {
            return F.NIL;
          }
          channels[c][k - 1] = sample;
        }
      }
      double[][] scaled = scale(channels, (IExpr) options[1], false);
      return scaled == null ? F.NIL : sound(scaled, rate);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.HOLDALL);
      setOptions(newSymbol, playOptions());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ListPlay(data)</code> - the sound of the samples <code>data</code>, a list of samples or
   * a list of channels, at the sample rate <code>SampleRate</code> (8000 by default), scaled into
   * <code>-1 ... 1</code> by <code>PlayRange</code> and clipped, by default each channel by its own
   * range without its far outliers. The result is
   * <code>Sound(SampledSoundList(data, r))</code>.
   */
  private static class ListPlay extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      double[][] channels = org.matheclipse.audio.expression.AudioSamples.channels(ast.arg1(), 0);
      Object[] options = options(ast, 2, engine);
      if (channels == null || options == null) {
        return F.NIL;
      }
      double[][] scaled = scale(channels, (IExpr) options[1], true);
      return scaled == null ? F.NIL : sound(scaled, (Integer) options[0]);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, playOptions());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>EmitSound(snd)</code> - <code>Null</code>; a session without a sound device plays
   * nothing.
   */
  private static class EmitSound extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return S.Null;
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

  /** <code>AudioCapture(...)</code>, <code>WebAudioSearch(...)</code> - <code>$Failed</code>. */
  private static class Failed extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return S.$Failed;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.NO_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private SoundFunctions() {}
}
