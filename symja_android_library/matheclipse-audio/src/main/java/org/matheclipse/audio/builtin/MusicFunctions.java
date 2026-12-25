package org.matheclipse.audio.builtin;

import java.util.List;
import org.matheclipse.audio.expression.Music;
import org.matheclipse.audio.expression.Music.Pitch;
import org.matheclipse.audio.expression.Music.Timeline;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IObjectArithmetic;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The music objects <code>MusicPitch</code>, <code>MusicInterval</code>,
 * <code>MusicDuration</code>, <code>MusicNote</code>, <code>MusicRest</code>,
 * <code>MusicChord</code>, <code>MusicTimeSignature</code>, <code>MusicMeasure</code>,
 * <code>MusicVoice</code>, <code>MusicScore</code>, <code>MusicScale</code>, the test
 * <code>MusicObjectQ</code> and the piano roll <code>MusicPlot</code>. Every object evaluates to
 * <code>head(&lt;|...|&gt;)</code>; <code>obj("key")</code> reads a part of it.
 */
public class MusicFunctions {

  private static class Initializer {

    private static void init() {
      S.MusicPitch.setEvaluator(new MusicPitch());
      S.MusicInterval.setEvaluator(new MusicInterval());
      S.MusicDuration.setEvaluator(new MusicDuration());
      S.MusicNote.setEvaluator(new MusicNote());
      S.MusicRest.setEvaluator(new MusicRest());
      S.MusicChord.setEvaluator(new MusicChord());
      S.MusicTimeSignature.setEvaluator(new MusicTimeSignature());
      S.MusicMeasure.setEvaluator(new MusicMeasure());
      S.MusicVoice.setEvaluator(new MusicVoice());
      S.MusicScore.setEvaluator(new MusicScore());
      S.MusicScale.setEvaluator(new MusicScale());
      S.MusicKeySignature.setEvaluator(new MusicKeySignature());
      S.MusicObjectQ.setEvaluator(new MusicObjectQ());
      S.MusicPlot.setEvaluator(new MusicPlot());
    }
  }

  /**
   * An evaluator of a music object: <code>head(&lt;|...|&gt;)</code> stays as it is, another
   * form is made canonical, <code>obj("key")</code> reads a part; sums and comparisons of music
   * objects are those of {@link Music}.
   */
  private abstract static class MusicEvaluator extends AbstractEvaluator
      implements IObjectArithmetic {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST()) {
        // obj("key")
        IExpr object = ast.head();
        if (!ast.isAST1() || !ast.arg1().isString() || Music.association(object) == null) {
          return F.NIL;
        }
        String key = ast.arg1().toString();
        IExpr stored = Music.get(object, key);
        if (stored != null) {
          return stored;
        }
        IExpr value = property(object, key, engine);
        if (value.isNIL()) {
          return Errors.printMessage(object.topHead(), "invprp", F.list(ast.arg1()), engine);
        }
        return value;
      }
      if (ast.argSize() == 1 && ast.arg1().isAssociation()) {
        return F.NIL;
      }
      return canonical(ast, engine);
    }

    /** The canonical form of <code>ast</code>, {@link F#NIL} if there is none. */
    @AllowNIL
    abstract IExpr canonical(IAST ast, EvalEngine engine);

    /** A part of a canonical object which isn't stored, {@link F#NIL} if there is none. */
    @AllowNIL
    IExpr property(IExpr object, String key, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_0_INFINITY;
    }

    @Override
    public @AllowNIL IExpr plus(IAST sum, EvalEngine engine) {
      return Music.plus(sum, engine);
    }

    @Override
    public @AllowNIL IExpr equal(IExpr a, IExpr b, EvalEngine engine) {
      return Music.equal(a, b);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>MusicPitch(spec)</code> - the pitch of a name like <code>"C#4"</code> (without octave: in
   * octave 4), a MIDI number, a frequency <code>Quantity(f, "Hertz")</code>, a
   * <code>SoundNote</code> or a note. <code>pitch("MIDINumber")</code> and
   * <code>pitch("Frequency")</code> give its MIDI number and frequency.
   */
  private static class MusicPitch extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (spec.isAST(S.MusicNote) && spec.argSize() >= 1) {
        IExpr pitch = Music.get(spec, "Pitch");
        return pitch != null ? pitch : F.NIL;
      }
      if (spec.isAST(S.MusicPitch, 2)) {
        return spec;
      }
      Pitch pitch = Music.pitch(spec);
      if (pitch == null) {
        return F.NIL;
      }
      if (spec.isString()) {
        return Music.notePitch(spec);
      }
      return Music.object(S.MusicPitch, "MIDINumber", F.ZZ(pitch.midi()));
    }

    @Override
    IExpr property(IExpr object, String key, EvalEngine engine) {
      Pitch pitch = Music.pitch(object);
      if (pitch == null) {
        return F.NIL;
      }
      switch (key) {
        case "MIDINumber":
          return F.ZZ(pitch.midi());
        case "Frequency":
          return F.Quantity(F.num(Music.frequency(pitch.midi())), F.stringx("Hertz"));
        case "Octave":
          return F.ZZ(Math.floorDiv(pitch.midi(), 12) - 1);
        case "Name":
          return F.stringx(Music.name(pitch));
        default:
          return F.NIL;
      }
    }
  }

  /**
   * <code>MusicInterval(name)</code>, <code>MusicInterval(semitones)</code> - an interval of a name
   * like <code>"MinorThird"</code> or of a number of semitones. The difference of two pitches is
   * the interval with its semitones, name and compound octaves; <code>interval("Semitones")</code>
   * of a named interval is a quantity of semitones.
   */
  private static class MusicInterval extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (spec.isInteger()) {
        return Music.object(S.MusicInterval, "Semitones", spec);
      }
      if (spec.isString() && Music.intervalAxes(spec.toString()) != null) {
        return Music.object(S.MusicInterval, "Name", spec);
      }
      return F.NIL;
    }

    @Override
    IExpr property(IExpr object, String key, EvalEngine engine) {
      int[] axes = Music.intervalAxes(object);
      if (axes == null) {
        return F.NIL;
      }
      if (key.equals("Semitones")) {
        return F.Quantity(F.ZZ(axes[1]),
            F.unaryAST1(S.IndependentUnit, F.stringx("semitones")));
      }
      IExpr value = Music.get(Music.intervalObject(axes[0], axes[1]), key);
      return value == null ? F.NIL : value;
    }
  }

  /**
   * <code>MusicDuration(d)</code> - a duration of <code>d</code> whole notes, or of the name
   * <code>"Whole"</code>, <code>"Half"</code>, <code>"Quarter"</code>, <code>"Eighth"</code>,
   * <code>"Sixteenth"</code>, <code>"ThirtySecond"</code> or <code>"SixtyFourth"</code>. Durations
   * add up, counted in quarter beats.
   */
  private static class MusicDuration extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IAST duration = Music.durationObject(ast.arg1());
      return duration == null ? F.NIL : duration;
    }
  }

  /** <code>MusicNote(pitch)</code>, <code>MusicNote(pitch, dur)</code> - a note. */
  private static class MusicNote extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      IAST pitch = Music.notePitch(ast.arg1());
      if (pitch == null) {
        return F.NIL;
      }
      if (ast.argSize() == 1) {
        return Music.object(S.MusicNote, "Pitch", pitch);
      }
      IAST duration = Music.durationObject(ast.arg2());
      return duration == null ? F.NIL
          : Music.object(S.MusicNote, "Pitch", pitch, "Duration", duration);
    }
  }

  /** <code>MusicRest()</code>, <code>MusicRest(dur)</code> - a rest. */
  private static class MusicRest extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0) {
        return F.unaryAST1(S.MusicRest, F.assoc());
      }
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IAST duration = Music.durationObject(ast.arg1());
      return duration == null ? F.NIL : Music.object(S.MusicRest, "Duration", duration);
    }
  }

  /**
   * <code>MusicChord(name)</code>, <code>MusicChord({pitches})</code>,
   * <code>MusicChord(spec, dur)</code> - a chord of a root and a quality like
   * <code>"GMajor"</code>, <code>"Cm7"</code> or <code>"F# Minor"</code>, or of a list of
   * pitches. <code>chord("PitchList")</code> and <code>chord("IntervalList")</code> give its
   * pitches and the intervals between them.
   */
  private static class MusicChord extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      IAST chord = Music.namedOrListChord(ast.arg1());
      if (chord == null) {
        if (ast.arg1().isString()) {
          return Errors.printMessage(S.MusicChord, "args", F.list(S.MusicChord), engine);
        }
        return F.NIL;
      }
      if (ast.argSize() == 1) {
        return chord;
      }
      IAST duration = Music.durationObject(ast.arg2());
      if (duration == null) {
        return F.NIL;
      }
      IAST association = (IAST) chord.arg1();
      IASTAppendable rules = F.ListAlloc(association.argSize() + 1);
      rules.append(F.Rule(F.stringx("Duration"), duration));
      for (int i = 1; i < association.size(); i++) {
        rules.append(((org.matheclipse.core.interfaces.IAssociation) association).getRule(i));
      }
      return F.unaryAST1(S.MusicChord, F.assoc(rules));
    }

    @Override
    IExpr property(IExpr object, String key, EvalEngine engine) {
      switch (key) {
        case "PitchList": {
          IAST tones = Music.chordTones(object);
          return tones == null ? F.NIL : tones;
        }
        case "IntervalList": {
          IAST intervals = Music.chordIntervals(object);
          return intervals == null ? F.NIL : intervals;
        }
        case "Name":
          // a chord of a root alone is a major triad
          return Music.get(object, "Root") != null ? F.stringx("Major") : F.NIL;
        default:
          return F.NIL;
      }
    }
  }

  /**
   * <code>MusicTimeSignature(n, d)</code>, <code>MusicTimeSignature({n, d})</code> or
   * <code>MusicTimeSignature("n/d")</code> - <code>n</code> beats of a <code>1/d</code> note.
   */
  private static class MusicTimeSignature extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      IExpr numerator = F.NIL;
      IExpr denominator = F.NIL;
      if (ast.isAST2()) {
        numerator = ast.arg1();
        denominator = ast.arg2();
      } else if (ast.isAST1() && ast.arg1().isInteger()) {
        // a number of beats without a note value
        return ast.arg1().isPositive()
            ? Music.object(S.MusicTimeSignature, "Numerator", ast.arg1())
            : F.NIL;
      } else if (ast.isAST1() && ast.arg1().isList2()) {
        numerator = ast.arg1().first();
        denominator = ast.arg1().second();
      } else if (ast.isAST1() && ast.arg1().isString()
          && ast.arg1().toString().matches("[1-9][0-9]{0,8}/[1-9][0-9]{0,8}")) {
        final String[] parts = ast.arg1().toString().split("/");
        numerator = F.ZZ(Integer.parseInt(parts[0]));
        denominator = F.ZZ(Integer.parseInt(parts[1]));
      }
      if (!numerator.isInteger() || !denominator.isInteger()) {
        return F.NIL;
      }
      return Music.object(S.MusicTimeSignature, "Numerator", numerator, "Denominator",
          denominator);
    }
  }

  /**
   * <code>MusicMeasure({events})</code>, <code>MusicMeasure({events}, ts)</code> - a measure of
   * notes, chords and rests in the time signature <code>ts</code> (4/4 by default). A default
   * event lasts a beat, the last one to the end of the measure; a last event of a given duration
   * is followed by a rest. Events which don't fit give the message <code>measdur</code>.
   */
  private static class MusicMeasure extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() > 2 || (ast.argSize() >= 1 && !ast.arg1().isList())) {
        return F.NIL;
      }
      IAST events = ast.argSize() == 0 ? F.CEmptyList : (IAST) ast.arg1();
      boolean defaulted = ast.argSize() < 2;
      IExpr ts = defaulted ? Music.defaultTimeSignature() : ast.arg2();
      if (!ts.isAST()) {
        return F.NIL;
      }
      IExpr measure = Music.measure(events, (IAST) ts, defaulted, engine);
      return measure == null ? F.NIL : measure;
    }
  }

  /**
   * <code>MusicVoice({measures})</code>, <code>MusicVoice({events})</code> - a voice of measures;
   * loose events fill measures in 4/4. Its time signature is that of its first measure.
   */
  private static class MusicVoice extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0 || (ast.isAST1() && ast.arg1().isEmptyList())) {
        return Music.object(S.MusicVoice, "MeasureList", F.CEmptyList);
      }
      if (!ast.isAST1() || !ast.arg1().isList()) {
        return F.NIL;
      }
      IAST items = (IAST) ast.arg1();
      IAST measures;
      if (items.forAll(x -> Music.isObject(x, S.MusicMeasure))) {
        measures = items;
      } else if (items.exists(x -> x.isAST(S.MusicMeasure))) {
        return F.NIL;
      } else {
        measures = Music.voiceMeasures(items, engine);
        if (measures == null) {
          return F.NIL;
        }
      }
      IExpr ts = Music.get(measures.arg1(), "TimeSignature");
      return Music.object(S.MusicVoice, "MeasureList", measures, "TimeSignature", ts);
    }
  }

  /**
   * <code>MusicScore({voices})</code>, <code>MusicScore({voices}, MusicTempo -&gt; t)</code> - a
   * score of voices which sound together, at <code>t</code> quarter notes per minute (120 by
   * default).
   */
  private static class MusicScore extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0) {
        return Music.object(S.MusicScore, "VoiceList", F.CEmptyList);
      }
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      IAST voices = (IAST) ast.arg1();
      IASTAppendable rules = F.ListAlloc();
      rules.append(F.Rule(F.stringx("VoiceList"), voices));
      if (voices.argSize() > 0) {
        if (!voices.forAll(x -> Music.isObject(x, S.MusicVoice))) {
          return F.NIL;
        }
        IExpr ts = Music.get(voices.arg1(), "TimeSignature");
        if (ts != null) {
          rules.append(F.Rule(F.stringx("TimeSignature"), ts));
        }
      }
      IASTAppendable options = F.ListAlloc();
      for (int i = 2; i < ast.size(); i++) {
        if (!collectOptions(ast.get(i), options)) {
          return F.NIL;
        }
      }
      for (IExpr option : options) {
        IExpr name = option.first();
        if (!name.toString().equals("MusicTempo")) {
          return Errors.printMessage(S.MusicScore, "optx", F.list(name, ast), engine);
        }
        IExpr key = F.stringx(name.toString());
        int position = -1;
        for (int j = 1; j < rules.size(); j++) {
          if (rules.get(j).first().equals(key)) {
            position = j;
          }
        }
        if (position > 0) {
          rules.set(position, F.Rule(key, option.second()));
        } else {
          rules.append(F.Rule(key, option.second()));
        }
      }
      return F.unaryAST1(S.MusicScore, F.assoc(rules));
    }

    private static boolean collectOptions(IExpr option, IASTAppendable options) {
      if (option.isList()) {
        for (IExpr o : (IAST) option) {
          if (!collectOptions(o, options)) {
            return false;
          }
        }
        return true;
      }
      if (option.isRuleAST() && (option.first().isSymbol() || option.first().isString())) {
        options.append(option);
        return true;
      }
      return false;
    }
  }

  /**
   * <code>MusicScale(name)</code> - a scale of a name like <code>"Major"</code>,
   * <code>"HarmonicMinor"</code> or <code>"Dorian"</code>, or of a tonic and a name like
   * <code>"CMajor"</code>. <code>scale["PitchList"]</code> gives its pitches from the tonic (in
   * octave 4) to the octave above, <code>scale["IntervalList"]</code> the steps. A second argument
   * must be an association of properties, otherwise the message <code>passc</code> is given.
   */
  private static class MusicScale extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 2 && !ast.arg2().isAssociation()) {
        return Errors.printMessage(S.MusicScale, "passc", F.list(ast.arg2()), engine);
      }
      if (ast.isAST1() && ast.arg1().isString()) {
        IAST scale = Music.scale(ast.arg1().toString());
        return scale == null ? F.NIL : scale;
      }
      return F.NIL;
    }

    @Override
    IExpr property(IExpr object, String key, EvalEngine engine) {
      IAST value = null;
      if (key.equals("PitchList")) {
        value = Music.scaleTones(object);
      } else if (key.equals("IntervalList")) {
        value = Music.scaleIntervals(object);
      }
      return value == null ? F.NIL : value;
    }
  }

  /**
   * <code>MusicKeySignature(n)</code>, <code>MusicKeySignature(key)</code> - the key signature of
   * <code>n</code> sharps (<code>n &gt; 0</code>) or flats (<code>n &lt; 0</code>), or of a key like
   * <code>"D"</code> or <code>"F#Minor"</code>.
   */
  private static class MusicKeySignature extends MusicEvaluator {

    @Override
    IExpr canonical(IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IAST key = Music.keySignature(ast.arg1());
      return key == null ? F.NIL : key;
    }
  }

  /** <code>MusicObjectQ(expr)</code> - whether <code>expr</code> is a music object. */
  private static class MusicObjectQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      return F.booleSymbol(x.isAST() && Music.isMusicHead(x.head()));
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

  /** The colors of successive voices. */
  private static final double[][] VOICE_COLORS = {{0.24, 0.6, 0.8}, {0.95, 0.627, 0.1425},
      {0.455, 0.7, 0.21}, {0.922526, 0.385626, 0.209179}, {0.578, 0.51, 0.85},
      {0.772079, 0.431554, 0.102387}, {0.4, 0.64, 1.0}, {1.0, 0.75, 0.0}};

  /** Half the height of a note bar in semitones. */
  private static final double BAR = 0.4;

  /**
   * <code>MusicPlot(obj)</code> - the piano roll of a note, a chord, a measure, a voice or a score:
   * a rounded bar from the start to the end of each tone in whole notes at the height of its MIDI
   * number, in a color for each voice. Options are passed on to <code>Graphics</code>.
   */
  private static class MusicPlot extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr object = ast.arg1();
      List<Timeline> voices = Music.timelines(object, engine);
      if (voices == null) {
        if (object.isAST() && Music.isMusicHead(object.head())) {
          return Errors.printMessage(S.MusicPlot, "music", F.list(object), engine);
        }
        return F.NIL;
      }
      int lo = Integer.MAX_VALUE;
      int hi = Integer.MIN_VALUE;
      double length = 0.0;
      List<Double> measureLines = null;
      for (Timeline voice : voices) {
        for (int[] midis : voice.midis) {
          for (int m : midis) {
            lo = Math.min(lo, m);
            hi = Math.max(hi, m);
          }
        }
        length = Math.max(length, voice.length());
        if (measureLines == null || voice.barlines.size() > measureLines.size()) {
          measureLines = voice.barlines;
        }
      }
      IASTAppendable content = F.ListAlloc(voices.size());
      for (int v = voices.size() - 1; v >= 0; v--) {
        content.append(voicePrimitives(voices.get(v), VOICE_COLORS[v % VOICE_COLORS.length]));
      }
      double originY;
      IExpr yRange;
      double tickLo;
      double tickHi;
      if (hi - lo < 7) {
        double c = (lo + hi) / 2.0;
        originY = c - 3.5;
        yRange = F.List(F.num(c - 3.5), F.num(c + 3.5));
        tickLo = c - 3.5;
        tickHi = c + 3.5;
      } else {
        double yMin = lo - BAR;
        double yMax = hi + BAR;
        originY = yMin - (yMax - yMin) / 11.0 + length / 50.0;
        yRange = S.Full;
        tickLo = originY;
        tickHi = yMax + 1.0;
      }
      IASTAppendable lines = F.ListAlloc();
      lines.append(F.C0);
      for (double x : measureLines) {
        if (x > 0.0) {
          lines.append(exact(x));
        }
      }
      IASTAppendable graphics = F.ast(S.Graphics);
      graphics.append(content);
      for (int i = 2; i < ast.size(); i++) {
        graphics.append(ast.get(i));
      }
      graphics.append(F.Rule(S.AxesOrigin, F.List(S.Automatic, F.num(originY))));
      graphics.append(F.Rule(S.AspectRatio, F.C1D4));
      graphics.append(F.Rule(S.Axes, S.True));
      graphics.append(F.Rule(S.GridLines, F.List(lines, S.None)));
      graphics.append(F.Rule(S.PlotRange, F.List(S.Full, yRange)));
      graphics.append(
          F.Rule(S.Ticks, F.List(timeTicks(lines), pitchTicks(tickLo, tickHi))));
      return graphics;
    }

    private static IExpr exact(double x) {
      return F.fractionExact(x, true);
    }

    private static IAST voicePrimitives(Timeline voice, double[] color) {
      int lo = Integer.MAX_VALUE;
      int hi = Integer.MIN_VALUE;
      for (int[] midis : voice.midis) {
        for (int m : midis) {
          lo = Math.min(lo, m);
          hi = Math.max(hi, m);
        }
      }
      double restY = lo <= hi ? (lo + hi) / 2.0 : 60.0;
      IASTAppendable primitives = F.ListAlloc();
      for (int i = 0; i < voice.events.size(); i++) {
        double[] event = voice.events.get(i);
        IExpr x0 = exact(event[0]);
        IExpr x1 = exact(event[0] + event[1]);
        int[] midis = voice.midis.get(i);
        if (midis.length == 0) {
          primitives.append(F.List(F.unaryAST1(S.Opacity, F.C0),
              F.unaryAST1(S.Line, F.List(F.List(x0, F.num(restY)), F.List(x1, F.num(restY))))));
          continue;
        }
        for (int m : midis) {
          primitives.append(F.ternaryAST3(S.Rectangle, F.List(x0, F.num(m - BAR)),
              F.List(x1, F.num(m + BAR)),
              F.Rule(S.RoundingRadius, F.List(F.num(0.2), F.num(0.1)))));
        }
      }
      IExpr rgb = F.RGBColor(color[0], color[1], color[2]);
      IExpr face = F.RGBColor(F.num(color[0]), F.num(color[1]), F.num(color[2]), F.num(0.8));
      return F.List(F.binaryAST2(S.Directive, F.unaryAST1(S.EdgeForm, rgb),
          F.unaryAST1(S.FaceForm, face)), primitives);
    }

    /** The measure numbers at the measure lines and quarter-note ticks between them. */
    private static IAST timeTicks(IAST lines) {
      IASTAppendable ticks = F.ListAlloc();
      int measures = lines.argSize() - 1;
      for (int i = 1; i <= lines.argSize(); i++) {
        ticks.append(F.List(lines.get(i), F.ZZ(i), F.List(F.num(0.01), F.C0)));
        if (i < lines.argSize() && measures <= 6) {
          double start = lines.get(i).evalf();
          double end = lines.get(i + 1).evalf();
          for (double x = start + 0.25; x <= end - 0.25 + 1.0e-9; x += 0.25) {
            ticks.append(F.List(exact(x), F.stringx(""), F.List(F.num(0.005), F.C0)));
          }
        }
      }
      return ticks;
    }

    /** Every C and G in the range, labeled with its name and octave. */
    private static IAST pitchTicks(double lo, double hi) {
      IASTAppendable ticks = F.ListAlloc();
      for (int m = (int) Math.ceil(lo); m <= hi; m++) {
        int pc = Math.floorMod(m, 12);
        if (pc == 0 || pc == 7) {
          ticks.append(F.List(F.ZZ(m),
              F.stringx((pc == 0 ? "C" : "G") + (Math.floorDiv(m, 12) - 1))));
        }
      }
      return ticks;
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

  private MusicFunctions() {}
}
