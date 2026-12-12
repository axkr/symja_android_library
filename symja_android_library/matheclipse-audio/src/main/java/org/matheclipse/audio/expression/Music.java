package org.matheclipse.audio.expression;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;

/**
 * The music objects: pitches, intervals, durations, notes, rests, chords, time signatures,
 * measures, voices and scores. A music object is <code>head(&lt;|key -&gt; value, ...|&gt;)</code>
 * with string keys; the functions here turn the other forms of the objects into that one, read
 * their parts and do their arithmetic.
 *
 * <p>
 * A pitch has two coordinates for its arithmetic: its position on the staff, <code>7*octave +
 * letter</code> with the letters <code>C = 0, ..., B = 6</code>, and its MIDI number, with middle C
 * (C4) at 60. A pitch without octave is in octave 4. An interval has the two differences: the
 * letter steps and the semitones.
 */
public final class Music {

  /** The heads of the music objects. */
  public static final IBuiltInSymbol[] HEADS = {S.MusicPitch, S.MusicNote, S.MusicChord,
      S.MusicRest, S.MusicDuration, S.MusicInterval, S.MusicKeySignature, S.MusicTimeSignature,
      S.MusicScale, S.MusicTempo, S.MusicMeasure, S.MusicVoice, S.MusicScore};

  private static final String[] LETTERS = {"C", "D", "E", "F", "G", "A", "B"};

  /** The semitones of the natural notes above C. */
  private static final int[] BASE = {0, 2, 4, 5, 7, 9, 11};

  /** The letter and the accidental of the sharp spelling of each pitch class. */
  private static final int[][] SHARP = {{0, 0}, {0, 1}, {1, 0}, {1, 1}, {2, 0}, {3, 0}, {3, 1},
      {4, 0}, {4, 1}, {5, 0}, {5, 1}, {6, 0}};

  public static final String SHARP_SIGN = "♯";
  public static final String FLAT_SIGN = "♭";

  private Music() {}

  public static boolean isMusicHead(IExpr head) {
    for (IBuiltInSymbol h : HEADS) {
      if (h == head) {
        return true;
      }
    }
    return false;
  }

  /** Whether <code>expr</code> is <code>head(&lt;|...|&gt;)</code>. */
  public static boolean isObject(IExpr expr, IBuiltInSymbol head) {
    return expr.isAST(head, 2) && expr.first().isAssociation();
  }

  /** The association of the music object <code>expr</code>, or <code>null</code>. */
  public static IAssociation association(IExpr expr) {
    return expr.isAST() && expr.argSize() == 1 && expr.first().isAssociation()
        ? (IAssociation) expr.first()
        : null;
  }

  /** The value of <code>key</code> in the association of <code>expr</code>, or <code>null</code>. */
  public static IExpr get(IExpr expr, String key) {
    IAssociation association = expr.isAssociation() ? (IAssociation) expr : association(expr);
    if (association == null) {
      return null;
    }
    IAST rule = association.getRule(key);
    return rule == null || rule.isNIL() ? null : rule.second();
  }

  /** <code>head(&lt;|key1 -&gt; value1, ...|&gt;)</code> of the keys and values. */
  public static IAST object(IBuiltInSymbol head, Object... keysAndValues) {
    return F.unaryAST1(head, association(keysAndValues));
  }

  public static IAssociation association(Object... keysAndValues) {
    IASTAppendable rules = F.ListAlloc(keysAndValues.length / 2);
    for (int i = 0; i < keysAndValues.length; i += 2) {
      rules.append(F.Rule(F.stringx((String) keysAndValues[i]), (IExpr) keysAndValues[i + 1]));
    }
    return F.assoc(rules);
  }

  private static IAST object(IBuiltInSymbol head, List<IExpr> rules) {
    IASTAppendable list = F.ListAlloc(rules.size());
    list.appendAll(rules);
    return F.unaryAST1(head, F.assoc(list));
  }

  // ---------------------------------------------------------------------------------------------
  // pitches

  /** A pitch: a spelled one (letter, accidental, maybe octave and MIDI number) or a MIDI number. */
  public static final class Pitch {
    /** <code>0 ... 6</code> for <code>C ... B</code>, <code>-1</code> for a pitch without spelling. */
    final int letter;
    final int accidental;
    /** The octave, <code>null</code> if none is given. */
    final Integer octave;
    /** The MIDI number, <code>null</code> if none is stored. */
    final Integer midi;

    Pitch(int letter, int accidental, Integer octave, Integer midi) {
      this.letter = letter;
      this.accidental = accidental;
      this.octave = octave;
      this.midi = midi;
    }

    public int midi() {
      if (midi != null) {
        return midi;
      }
      int o = octave == null ? 4 : octave;
      return (o + 1) * 12 + BASE[letter] + accidental;
    }

    /** The staff position <code>7*octave + letter</code>. */
    int position() {
      if (letter < 0) {
        int m = midi;
        int[] spelling = SHARP[Math.floorMod(m, 12)];
        return (Math.floorDiv(m, 12) - 1) * 7 + spelling[0];
      }
      int o;
      if (midi != null) {
        o = Math.floorDiv(midi - BASE[letter] - accidental, 12) - 1;
      } else {
        o = octave == null ? 4 : octave;
      }
      return o * 7 + letter;
    }

    /** The canonical pitch of a note: the spelling with the octave and name if one is given. */
    IAST noteForm() {
      if (letter < 0) {
        return object(S.MusicPitch, "MIDINumber", F.ZZ(midi));
      }
      List<IExpr> rules = new ArrayList<IExpr>();
      rules.add(F.Rule(F.stringx("Accidental"), F.ZZ(accidental)));
      if (octave != null) {
        rules.add(F.Rule(F.stringx("Octave"), F.ZZ(octave)));
      }
      rules.add(F.Rule(F.stringx("Key"), F.stringx(LETTERS[letter])));
      if (octave != null) {
        rules.add(F.Rule(F.stringx("Name"), F.stringx(spelledName(letter, accidental))));
      }
      return object(S.MusicPitch, rules);
    }
  }

  /** The name of a pitch: its spelling, the sharp one for a MIDI number, without octave. */
  public static String name(Pitch pitch) {
    if (pitch.letter < 0) {
      int[] spelling = SHARP[Math.floorMod(pitch.midi, 12)];
      return spelledName(spelling[0], spelling[1]);
    }
    return spelledName(pitch.letter, pitch.accidental);
  }

  /** The letter with <code>&#x266F;</code> or <code>&#x266D;</code> for each accidental. */
  static String spelledName(int letter, int accidental) {
    StringBuilder name = new StringBuilder(LETTERS[letter]);
    for (int i = 0; i < Math.abs(accidental); i++) {
      name.append(accidental > 0 ? SHARP_SIGN : FLAT_SIGN);
    }
    return name.toString();
  }

  /**
   * The letter, the accidental and the octave of a pitch name like <code>"C"</code>,
   * <code>"F#3"</code>, <code>"Bb"</code> or <code>"E&#x266D;5"</code>.
   *
   * @return <code>null</code> if <code>name</code> is none
   */
  static Pitch parsePitchName(String name) {
    if (name.isEmpty()) {
      return null;
    }
    int letter = "CDEFGAB".indexOf(Character.toUpperCase(name.charAt(0)));
    if (letter < 0) {
      return null;
    }
    int i = 1;
    int accidental = 0;
    while (i < name.length()) {
      char c = name.charAt(i);
      if (c == '#' || c == '♯') {
        accidental++;
      } else if (c == 'b' || c == '♭') {
        accidental--;
      } else {
        break;
      }
      i++;
    }
    Integer octave = null;
    if (i < name.length()) {
      try {
        octave = Integer.parseInt(name.substring(i));
      } catch (NumberFormatException nfe) {
        return null;
      }
    }
    return new Pitch(letter, accidental, octave, null);
  }

  /**
   * The pitch of a specification: a name, a MIDI number, a frequency
   * <code>Quantity(f, "Hertz")</code>, a <code>SoundNote</code>, a note or a pitch object.
   *
   * @return <code>null</code> if <code>spec</code> is no pitch
   */
  public static Pitch pitch(IExpr spec) {
    if (spec.isString()) {
      return parsePitchName(spec.toString());
    }
    if (spec.isInteger()) {
      int midi = spec.toIntDefault();
      return midi == Integer.MIN_VALUE ? null : new Pitch(-1, 0, null, midi);
    }
    if (spec.isQuantity() || spec.isAST(S.Quantity, 3)) {
      IExpr unit = spec.second();
      double f = spec.first().evalfNaN();
      if (!(unit.isString("Hertz") || unit.isString("Hz")) || !(f > 0.0)) {
        return null;
      }
      return new Pitch(-1, 0, null,
          (int) Math.round(69.0 + 12.0 * Math.log(f / 440.0) / Math.log(2.0)));
    }
    if (spec.isAST(S.SoundNote) && spec.argSize() >= 1) {
      IExpr p = spec.first();
      if (p.isInteger()) {
        return new Pitch(-1, 0, null, p.toIntDefault() + 60);
      }
      if (p.isString()) {
        Pitch named = parsePitchName(p.toString());
        return named == null ? null : new Pitch(-1, 0, null, named.midi());
      }
      return null;
    }
    if (spec.isAST(S.MusicNote) && spec.argSize() >= 1) {
      IExpr p = get(spec, "Pitch");
      return pitch(p != null ? p : spec.first());
    }
    if (spec.isAST(S.MusicPitch, 2)) {
      return pitch(spec.first());
    }
    if (spec.isAssociation()) {
      IExpr key = get(spec, "Key");
      IExpr midi = get(spec, "MIDINumber");
      if (key == null) {
        return midi != null && midi.isInteger() ? new Pitch(-1, 0, null, midi.toIntDefault())
            : null;
      }
      if (!key.isString() || key.toString().isEmpty()) {
        return null;
      }
      int letter = "CDEFGAB".indexOf(Character.toUpperCase(key.toString().charAt(0)));
      IExpr accidental = get(spec, "Accidental");
      IExpr octave = get(spec, "Octave");
      if (letter < 0 || (accidental != null && !accidental.isInteger())
          || (octave != null && !octave.isInteger()) || (midi != null && !midi.isInteger())) {
        return null;
      }
      return new Pitch(letter, accidental == null ? 0 : accidental.toIntDefault(),
          octave == null ? null : octave.toIntDefault(),
          midi == null ? null : midi.toIntDefault());
    }
    return null;
  }

  /**
   * The canonical pitch object of a pitch specification in a note: a pitch object stays as it
   * is, a MIDI number keeps only its number.
   *
   * @return <code>null</code> if <code>spec</code> is no pitch
   */
  public static IAST notePitch(IExpr spec) {
    if (isObject(spec, S.MusicPitch)) {
      return (IAST) spec;
    }
    Pitch pitch = pitch(spec);
    return pitch == null ? null : pitch.noteForm();
  }

  /** The pitch of a chord tone: a pitch without octave is put in octave 4, without a name. */
  static IAST chordTone(IExpr spec) {
    IAST tone = notePitch(spec);
    if (tone == null) {
      return null;
    }
    IExpr key = get(tone, "Key");
    if (key != null && get(tone, "Octave") == null) {
      Pitch pitch = pitch(tone);
      return object(S.MusicPitch, "Accidental", F.ZZ(pitch.accidental), "Octave", F.C4, "Key",
          key);
    }
    return tone;
  }

  /** The pitch at the staff position and the MIDI number, spelled by the position. */
  static IAST positionPitch(int position, int midi) {
    int octave = Math.floorDiv(position, 7);
    int letter = Math.floorMod(position, 7);
    int accidental = midi - ((octave + 1) * 12 + BASE[letter]);
    return object(S.MusicPitch, "Accidental", F.ZZ(accidental), "Key", F.stringx(LETTERS[letter]),
        "MIDINumber", F.ZZ(midi));
  }

  /** The pitch of the MIDI number, spelled with a sharp for the black keys. */
  static IAST sharpPitch(int midi) {
    int[] spelling = SHARP[Math.floorMod(midi, 12)];
    return object(S.MusicPitch, "Accidental", F.ZZ(spelling[1]), "Key",
        F.stringx(LETTERS[spelling[0]]), "MIDINumber", F.ZZ(midi));
  }

  /** The frequency in Hertz of a MIDI number, with A4 = 69 at 440 Hertz. */
  public static double frequency(int midi) {
    return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
  }

  // ---------------------------------------------------------------------------------------------
  // intervals

  /** <code>{letter steps, semitones}</code> and the names of the simple intervals. */
  private static final Object[][] INTERVALS = {{0, 0, "Unison"}, {0, 1, "DiminishedUnison"},
      {1, 0, "DiminishedSecond"}, {1, 1, "MinorSecond"}, {1, 2, "MajorSecond"},
      {1, 3, "AugmentedSecond"}, {2, 2, "DiminishedThird"}, {2, 3, "MinorThird"},
      {2, 4, "MajorThird"}, {2, 5, "AugmentedThird"}, {3, 4, "DiminishedFourth"},
      {3, 5, "PerfectFourth"}, {3, 6, "AugmentedFourth"}, {4, 6, "DiminishedFifth"},
      {4, 7, "PerfectFifth"}, {4, 8, "AugmentedFifth"}, {5, 7, "DiminishedSixth"},
      {5, 8, "MinorSixth"}, {5, 9, "MajorSixth"}, {5, 10, "AugmentedSixth"},
      {6, 9, "DiminishedSeventh"}, {6, 10, "MinorSeventh"}, {6, 11, "MajorSeventh"},
      {6, 12, "AugmentedSeventh"}, {7, 11, "DiminishedOctave"}, {7, 12, "Octave"},
      {7, 13, "AugmentedOctave"}, {0, 0, "PerfectUnison"}, {3, 6, "Tritone"},
      {7, 12, "PerfectOctave"}, {8, 13, "MinorNinth"}, {8, 14, "MajorNinth"}};

  /** The simplest letter steps of each number of semitones in an octave. */
  private static final int[] SIMPLE_STEPS = {0, 1, 1, 2, 2, 3, 3, 4, 5, 5, 6, 6};

  /** <code>{steps, semitones}</code> of an interval name, or <code>null</code>. */
  public static int[] intervalAxes(String name) {
    int compound = 0;
    if (name.startsWith("Compound")) {
      name = name.substring(8);
      compound = 1;
    }
    for (Object[] interval : INTERVALS) {
      if (interval[2].equals(name)) {
        return new int[] {(Integer) interval[0] + 7 * compound,
            (Integer) interval[1] + 12 * compound};
      }
    }
    return null;
  }

  /** <code>{steps, semitones}</code> of a number of semitones, spelled the simplest way. */
  static int[] semitoneAxes(int semitones) {
    return new int[] {Math.floorDiv(semitones, 12) * 7 + SIMPLE_STEPS[Math.floorMod(semitones, 12)],
        semitones};
  }

  /**
   * <code>{steps, semitones}</code> of an interval: <code>MusicInterval(name)</code>,
   * <code>MusicInterval(semitones)</code> or the canonical object.
   *
   * @return <code>null</code> if <code>expr</code> is no interval
   */
  public static int[] intervalAxes(IExpr expr) {
    if (!expr.isAST(S.MusicInterval, 2)) {
      return null;
    }
    IExpr spec = expr.first();
    if (spec.isString()) {
      return intervalAxes(spec.toString());
    }
    if (spec.isInteger()) {
      return semitoneAxes(spec.toIntDefault());
    }
    if (spec.isAssociation()) {
      IExpr name = get(spec, "Name");
      IExpr compound = get(spec, "CompoundOctaves");
      int octaves = compound != null && compound.isInteger() ? compound.toIntDefault() : 0;
      if (compound == null && name != null && name.toString().startsWith("Compound")) {
        octaves = 1;
      }
      int[] axes;
      if (name != null && name.isString()) {
        String n = name.toString();
        axes = intervalAxes(n.startsWith("Compound") ? n.substring(8) : n);
      } else {
        IExpr semitones = get(spec, "Semitones");
        if (semitones == null || !semitones.isInteger()) {
          return null;
        }
        return semitoneAxes(semitones.toIntDefault());
      }
      if (axes == null) {
        return null;
      }
      IExpr semitones = get(spec, "Semitones");
      if (semitones != null && semitones.isInteger() && semitones.toIntDefault() < 0) {
        // a descending interval
        return new int[] {-(axes[0] + 7 * octaves), -(axes[1] + 12 * octaves)};
      }
      return new int[] {axes[0] + 7 * octaves, axes[1] + 12 * octaves};
    }
    return null;
  }

  /** Whether an interval has no letter steps of its own: a number of semitones. */
  static boolean isChromatic(IExpr interval) {
    IExpr spec = interval.first();
    return spec.isInteger() || (spec.isAssociation() && get(spec, "Name") == null);
  }

  /**
   * The canonical interval of the letter steps and the semitones: the name of the absolute
   * span, folded into <code>"Compound..."</code> and a number of octaves beyond an octave, and the
   * signed semitones.
   */
  public static IAST intervalObject(int steps, int semitones) {
    int d = Math.abs(steps);
    int s = Math.abs(semitones);
    int compound = d > 7 ? (d - 1) / 7 : 0;
    int dSimple = d - 7 * compound;
    int sSimple = s - 12 * compound;
    String base = simpleIntervalName(dSimple, sSimple);
    if (base == null) {
      base = simpleIntervalName(semitoneAxes(sSimple)[0], sSimple);
      if (base == null) {
        base = "Unison";
      }
    }
    return object(S.MusicInterval, "Semitones", F.ZZ(semitones), "Name",
        F.stringx(compound > 0 ? "Compound" + base : base), "CompoundOctaves", F.ZZ(compound));
  }

  private static String simpleIntervalName(int steps, int semitones) {
    for (int i = 0; i < 27; i++) {
      Object[] interval = INTERVALS[i];
      if ((Integer) interval[0] == steps && (Integer) interval[1] == semitones) {
        return (String) interval[2];
      }
    }
    return null;
  }

  /** The name of the simple interval of a number of semitones in a chord. */
  private static final String[] CHORD_INTERVAL_NAMES = {"PerfectUnison", "MinorSecond",
      "MajorSecond", "MinorThird", "MajorThird", "PerfectFourth", "Tritone", "PerfectFifth",
      "MinorSixth", "MajorSixth", "MinorSeventh", "MajorSeventh"};

  // ---------------------------------------------------------------------------------------------
  // durations

  private static final String[] DURATION_NAMES =
      {"Whole", "Half", "Quarter", "Eighth", "Sixteenth", "ThirtySecond", "SixtyFourth"};

  /** The value of a named duration, or <code>null</code>. */
  static IRational namedDuration(String name) {
    for (int i = 0; i < DURATION_NAMES.length; i++) {
      if (DURATION_NAMES[i].equals(name)) {
        return F.fraction(1, 1L << i);
      }
    }
    return null;
  }

  /**
   * The canonical duration object of a number, a name or a duration object.
   *
   * @return <code>null</code> if <code>spec</code> is no duration
   */
  public static IAST durationObject(IExpr spec) {
    if (spec.isRational() || spec.isReal()) {
      return object(S.MusicDuration, "Duration", spec);
    }
    if (spec.isString()) {
      IRational value = namedDuration(spec.toString());
      return value == null ? null
          : object(S.MusicDuration, "Duration", value, "Name", spec);
    }
    if (spec.isAST(S.MusicDuration, 2)) {
      return spec.first().isAssociation() ? (IAST) spec : durationObject(spec.first());
    }
    return null;
  }

  /** The value in whole notes of a duration object, or <code>null</code>. */
  static IExpr durationValue(IExpr duration) {
    if (!duration.isAST(S.MusicDuration, 2)) {
      return null;
    }
    IExpr spec = duration.first();
    if (spec.isAssociation()) {
      IExpr value = get(spec, "Duration");
      if (value != null) {
        return value;
      }
      IExpr beats = get(spec, "Beats");
      IExpr beat = get(spec, "BeatDuration");
      return beats != null && beat != null && beats.isRational() && beat.isRational()
          ? ((IRational) beats).multiply((IRational) beat)
          : null;
    }
    IAST object = durationObject(spec);
    return object == null ? null : get(object, "Duration");
  }

  // ---------------------------------------------------------------------------------------------
  // chords

  /** The semitones and the letter steps above the root of the tones of each chord quality. */
  private static final Object[][] QUALITIES = {{"Major", new int[] {0, 0, 4, 2, 7, 4}},
      {"Minor", new int[] {0, 0, 3, 2, 7, 4}}, {"Diminished", new int[] {0, 0, 3, 2, 6, 4}},
      {"Augmented", new int[] {0, 0, 4, 2, 8, 4}},
      {"SuspendedSecond", new int[] {0, 0, 2, 1, 7, 4}},
      {"SuspendedFourth", new int[] {0, 0, 5, 3, 7, 4}},
      {"Sixth", new int[] {0, 0, 4, 2, 7, 4, 9, 5}},
      {"MinorSixth", new int[] {0, 0, 3, 2, 7, 4, 9, 5}},
      {"MajorSeventh", new int[] {0, 0, 4, 2, 7, 4, 11, 6}},
      {"MinorSeventh", new int[] {0, 0, 3, 2, 7, 4, 10, 6}},
      {"DominantSeventh", new int[] {0, 0, 4, 2, 7, 4, 10, 6}},
      {"DiminishedSeventh", new int[] {0, 0, 3, 2, 6, 4, 9, 6}},
      {"HalfDiminishedSeventh", new int[] {0, 0, 3, 2, 6, 4, 10, 6}},
      {"MinorMajorSeventh", new int[] {0, 0, 3, 2, 7, 4, 11, 6}},
      {"AugmentedSeventh", new int[] {0, 0, 4, 2, 8, 4, 10, 6}},
      {"DominantNinth", new int[] {0, 0, 4, 2, 7, 4, 10, 6, 14, 8}},
      {"MajorNinth", new int[] {0, 0, 4, 2, 7, 4, 11, 6, 14, 8}},
      {"MinorNinth", new int[] {0, 0, 3, 2, 7, 4, 10, 6, 14, 8}}};

  /** The written chord symbols of each quality. */
  private static final String[][] QUALITY_SYMBOLS = {
      {"Major", "M", "maj", "Maj", "major", "Major", "Ma", "ma", "Δ"},
      {"Minor", "m", "min", "Min", "mi", "Mi", "minor", "Minor"},
      {"Augmented", "aug", "Aug", "augmented", "Augmented", "Maug", "M#5", "M+5", "M♯5"},
      {"Diminished", "dim", "Dim", "diminished", "Diminished", "o", "O", "°", "mb5",
          "m♭5", "mo5"},
      {"SuspendedSecond", "sus2", "Sus2", "SuspendedSecond"},
      {"SuspendedFourth", "sus", "Sus", "sus4", "Sus4", "SuspendedFourth"},
      {"Sixth", "M6", "maj6", "add6", "Sixth"}, {"MinorSixth", "m6", "min6", "MinorSixth"},
      {"MajorSeventh", "M7", "maj7", "Maj7", "Ma7", "major7", "MajorSeventh", "Δ7",
          "MΔ7"},
      {"MinorSeventh", "m7", "min7", "Min7", "mi7", "minor7", "MinorSeventh"},
      {"DominantSeventh", "dom7", "Dom7", "dominant7", "Mm7", "DominantSeventh"},
      {"DiminishedSeventh", "dim7", "Dim7", "o7", "O7", "°7", "DiminishedSeventh"},
      {"HalfDiminishedSeventh", "m7b5", "m7♭5", "m7-5", "min7dim5", "ø", "ø7",
          "Ø", "Ø7", "HalfDiminishedSeventh"},
      {"MinorMajorSeventh", "mmaj7", "minmaj7", "m#7", "mΔ7", "MinorMajorSeventh"},
      {"AugmentedSeventh", "aug7", "Aug7", "7#5", "7+5", "7♯5", "AugmentedSeventh"},
      {"DominantNinth", "DominantNinth"},
      {"MajorNinth", "M9", "maj9", "Maj9", "major9", "Δ9", "MajorNinth"},
      {"MinorNinth", "m9", "min9", "minor9", "MinorNinth"}};

  private static String quality(String symbol) {
    for (String[] symbols : QUALITY_SYMBOLS) {
      for (int i = 1; i < symbols.length; i++) {
        if (symbols[i].equals(symbol)) {
          return symbols[0];
        }
      }
    }
    return null;
  }

  private static int[] qualityOffsets(String quality) {
    for (Object[] q : QUALITIES) {
      if (q[0].equals(quality)) {
        return (int[]) q[1];
      }
    }
    return null;
  }

  /** <code>"MinorSeventh"</code> as <code>"Minor Seventh"</code>. */
  private static String spaced(String quality) {
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < quality.length(); i++) {
      char c = quality.charAt(i);
      if (i > 0 && Character.isUpperCase(c)) {
        result.append(' ');
      }
      result.append(c);
    }
    return result.toString();
  }

  /**
   * The canonical chord of a chord name like <code>"GMajor"</code>, <code>"F#m7"</code> or
   * <code>"C"</code>: its root and quality. A root followed by a number is a root in that octave
   * (<code>0 ... 9</code>).
   *
   * @return <code>null</code> if <code>name</code> is no chord name
   */
  public static IAST namedChord(String name) {
    if (name.isEmpty()) {
      return null;
    }
    int letter = "CDEFGAB".indexOf(Character.toUpperCase(name.charAt(0)));
    if (letter < 0) {
      return null;
    }
    int i = 1;
    int accidental = 0;
    while (i < name.length()) {
      char c = name.charAt(i);
      if (c == '#' || c == '♯') {
        accidental++;
      } else if (c == 'b' || c == '♭') {
        accidental--;
      } else {
        break;
      }
      i++;
    }
    String rest = name.substring(i);
    IExpr key = F.stringx(LETTERS[letter]);
    String unsigned = rest.startsWith("+") || rest.startsWith("-") ? rest.substring(1) : rest;
    if (!rest.isEmpty() && unsigned.chars().allMatch(Character::isDigit)) {
      if (unsigned.isEmpty()) {
        // a sign alone: the root
        return object(S.MusicChord, "Root",
            object(S.MusicPitch, "Key", key, "Accidental", F.ZZ(accidental)));
      }
      if (rest.startsWith("-")) {
        return null;
      }
      int octave = Integer.parseInt(unsigned);
      if (octave > 9) {
        return null;
      }
      return object(S.MusicChord, "Root",
          object(S.MusicPitch, "Key", key, "Accidental", F.ZZ(accidental), "Octave",
              F.ZZ(octave), "Name", F.stringx(spelledName(letter, accidental) + unsigned)));
    }
    IAST root = object(S.MusicPitch, "Key", key, "Accidental", F.ZZ(accidental));
    if (rest.trim().isEmpty()) {
      return object(S.MusicChord, "Root", root);
    }
    String quality = quality(rest.trim());
    if (quality == null) {
      return null;
    }
    return object(S.MusicChord, "Name", F.stringx(spaced(quality)), "Root", root);
  }

  /**
   * The pitches of a chord: its pitch list, or the tones of its quality (a major triad if it has
   * none) above its root, spelled by the letter steps. The tones are in the octave of the root
   * (4 if it has none) and above; they show their octave if they reach the next octave or if the
   * chord has no quality.
   *
   * @return <code>null</code> if the chord has no such pitches
   */
  public static IAST chordTones(IExpr chord) {
    IExpr list = get(chord, "PitchList");
    if (list != null) {
      return list.isList() ? (IAST) list : null;
    }
    IExpr name = get(chord, "Name");
    IExpr rootExpr = get(chord, "Root");
    if (rootExpr == null || (name != null && !name.isString())) {
      return null;
    }
    int[] offsets = qualityOffsets(name == null ? "Major" : name.toString().replace(" ", ""));
    Pitch root = pitch(rootExpr);
    if (offsets == null || root == null || root.letter < 0) {
      return null;
    }
    int rootOctave = root.octave == null ? 4 : root.octave;
    int rootMidi = (rootOctave + 1) * 12 + BASE[root.letter] + root.accidental;
    boolean crosses = false;
    for (int k = 0; k < offsets.length; k += 2) {
      crosses |= root.letter + offsets[k + 1] >= 7;
    }
    boolean showOctave = name == null || crosses;
    IASTAppendable tones = F.ListAlloc(offsets.length / 2);
    for (int k = 0; k < offsets.length; k += 2) {
      int position = root.letter + offsets[k + 1];
      int letter = position % 7;
      int octave = rootOctave + position / 7;
      int accidental = rootMidi + offsets[k] - ((octave + 1) * 12 + BASE[letter]);
      if (showOctave) {
        tones.append(object(S.MusicPitch, "Accidental", F.ZZ(accidental), "Octave", F.ZZ(octave),
            "Key", F.stringx(LETTERS[letter])));
      } else {
        tones.append(object(S.MusicPitch, "Accidental", F.ZZ(accidental), "Key",
            F.stringx(LETTERS[letter])));
      }
    }
    return tones;
  }

  /** The intervals between successive tones of a chord, or <code>null</code>. */
  public static IAST chordIntervals(IExpr chord) {
    IAST tones = chordTones(chord);
    if (tones == null) {
      return null;
    }
    IASTAppendable result = F.ListAlloc(tones.argSize());
    for (int i = 2; i < tones.size(); i++) {
      Pitch a = pitch(tones.get(i - 1));
      Pitch b = pitch(tones.get(i));
      if (a == null || b == null) {
        return null;
      }
      int distance = b.midi() - a.midi();
      int compound = Math.floorDiv(distance, 12);
      int simple = distance - 12 * compound;
      result.append(object(S.MusicInterval, "Semitones", F.ZZ(simple), "Name",
          F.stringx(CHORD_INTERVAL_NAMES[simple]), "CompoundOctaves", F.ZZ(compound)));
    }
    return result;
  }

  /** The MIDI numbers a note or a chord sounds; none for a rest; <code>null</code> otherwise. */
  static int[] midiNumbers(IExpr event) {
    if (isObject(event, S.MusicNote)) {
      Pitch pitch = pitch(get(event, "Pitch"));
      return pitch == null ? null : new int[] {pitch.midi()};
    }
    if (isObject(event, S.MusicChord)) {
      IAST tones = chordTones(event);
      if (tones == null) {
        return null;
      }
      int[] result = new int[tones.argSize()];
      for (int i = 0; i < result.length; i++) {
        Pitch pitch = pitch(tones.get(i + 1));
        if (pitch == null) {
          return null;
        }
        result[i] = pitch.midi();
      }
      return result;
    }
    if (isObject(event, S.MusicRest)) {
      return new int[0];
    }
    return null;
  }

  // ---------------------------------------------------------------------------------------------
  // key signatures and scales

  /** The fifths of the major keys of the natural letters <code>C ... B</code>. */
  private static final int[] LETTER_FIFTHS = {0, 2, 4, -1, 1, 3, 5};

  /** <code>{letter, accidental, length}</code> of the root at the start of a name, or null. */
  private static int[] root(String name) {
    if (name.isEmpty()) {
      return null;
    }
    int letter = "CDEFGAB".indexOf(Character.toUpperCase(name.charAt(0)));
    if (letter < 0) {
      return null;
    }
    int i = 1;
    int accidental = 0;
    while (i < name.length()) {
      char c = name.charAt(i);
      if (c == '#' || c == '\u266F') {
        accidental++;
      } else if (c == 'b' || c == '\u266D') {
        accidental--;
      } else {
        break;
      }
      i++;
    }
    return new int[] {letter, accidental, i};
  }

  /**
   * The canonical key signature of a number of fifths (sharps positive, flats negative) or of a
   * key like <code>"D"</code>, <code>"Bb Major"</code> or <code>"F#Minor"</code>.
   *
   * @return <code>null</code> if <code>spec</code> is none
   */
  public static IAST keySignature(IExpr spec) {
    if (spec.isInteger()) {
      return object(S.MusicKeySignature, "Fifths", spec);
    }
    if (!spec.isString()) {
      return null;
    }
    String name = spec.toString();
    int[] root = root(name);
    if (root == null) {
      return null;
    }
    String mode = name.substring(root[2]).trim();
    int fifths = LETTER_FIFTHS[root[0]] + 7 * root[1];
    if (mode.equals("Minor") || mode.equals("m") || mode.equals("min")) {
      fifths -= 3;
    } else if (!(mode.isEmpty() || mode.equals("Major") || mode.equals("M")
        || mode.equals("maj"))) {
      return null;
    }
    return object(S.MusicKeySignature, "Fifths", F.ZZ(fifths));
  }

  /** The semitones between the successive tones of each scale. */
  private static final Object[][] SCALES = {{"Major", new int[] {2, 2, 1, 2, 2, 2, 1}},
      {"Minor", new int[] {2, 1, 2, 2, 1, 2, 2}},
      {"NaturalMinor", new int[] {2, 1, 2, 2, 1, 2, 2}},
      {"HarmonicMinor", new int[] {2, 1, 2, 2, 1, 3, 1}},
      {"MelodicMinor", new int[] {2, 1, 2, 2, 2, 2, 1}},
      {"Ionian", new int[] {2, 2, 1, 2, 2, 2, 1}}, {"Dorian", new int[] {2, 1, 2, 2, 2, 1, 2}},
      {"Phrygian", new int[] {1, 2, 2, 2, 1, 2, 2}}, {"Lydian", new int[] {2, 2, 2, 1, 2, 2, 1}},
      {"Mixolydian", new int[] {2, 2, 1, 2, 2, 1, 2}},
      {"Aeolian", new int[] {2, 1, 2, 2, 1, 2, 2}}, {"Locrian", new int[] {1, 2, 2, 1, 2, 2, 2}}};

  private static int[] scaleSteps(String name) {
    String compact = name.replace(" ", "");
    for (Object[] scale : SCALES) {
      if (scale[0].equals(compact)) {
        return (int[]) scale[1];
      }
    }
    return null;
  }

  /**
   * The canonical scale of a name like <code>"Major"</code> or of a tonic and a name like
   * <code>"CMajor"</code> or <code>"F# Dorian"</code>.
   *
   * @return <code>null</code> if <code>name</code> is none
   */
  public static IAST scale(String name) {
    if (scaleSteps(name) != null) {
      return object(S.MusicScale, "Name", F.stringx(spaced(name.replace(" ", ""))));
    }
    int[] root = root(name);
    if (root == null) {
      return null;
    }
    String quality = name.substring(root[2]).trim();
    if (scaleSteps(quality) == null) {
      return null;
    }
    return object(S.MusicScale, "Name", F.stringx(spaced(quality.replace(" ", ""))), "Tonic",
        object(S.MusicPitch, "Key", F.stringx(LETTERS[root[0]]), "Accidental", F.ZZ(root[1])));
  }

  /**
   * The pitches of a scale from its tonic (C if it has none) in octave 4 to the octave above,
   * spelled by successive letters, each with its octave.
   *
   * @return <code>null</code> if the scale has no such pitches
   */
  public static IAST scaleTones(IExpr scale) {
    IExpr name = get(scale, "Name");
    if (name == null || !name.isString()) {
      return null;
    }
    int[] steps = scaleSteps(name.toString());
    IExpr tonicExpr = get(scale, "Tonic");
    Pitch tonic = tonicExpr == null ? new Pitch(0, 0, 4, null) : pitch(tonicExpr);
    if (steps == null || tonic == null || tonic.letter < 0) {
      return null;
    }
    int octave = tonic.octave == null ? 4 : tonic.octave;
    int midi = (octave + 1) * 12 + BASE[tonic.letter] + tonic.accidental;
    IASTAppendable tones = F.ListAlloc(steps.length + 1);
    for (int k = 0; k <= steps.length; k++) {
      int position = tonic.letter + k;
      int letter = position % 7;
      int o = octave + position / 7;
      tones.append(object(S.MusicPitch, "Accidental",
          F.ZZ(midi - ((o + 1) * 12 + BASE[letter])), "Octave", F.ZZ(o), "Key",
          F.stringx(LETTERS[letter])));
      if (k < steps.length) {
        midi += steps[k];
      }
    }
    return tones;
  }

  /** The intervals between the successive tones of a scale, or <code>null</code>. */
  public static IAST scaleIntervals(IExpr scale) {
    IAST tones = scaleTones(scale);
    if (tones == null) {
      return null;
    }
    IASTAppendable result = F.ListAlloc(tones.argSize());
    for (int i = 2; i < tones.size(); i++) {
      Pitch a = pitch(tones.get(i - 1));
      Pitch b = pitch(tones.get(i));
      result.append(intervalObject(b.position() - a.position(), b.midi() - a.midi()));
    }
    return result;
  }

  // ---------------------------------------------------------------------------------------------
  // measures, voices and scores

  /** The common time of a measure without time signature. */
  public static IAST defaultTimeSignature() {
    return object(S.MusicTimeSignature, "Numerator", F.C4, "Denominator", F.C4, "BeatLength",
        F.C1);
  }

  /** <code>{numerator, denominator}</code> of a time signature object, or <code>null</code>. */
  static int[] timeSignature(IExpr ts) {
    if (!isObject(ts, S.MusicTimeSignature)) {
      return null;
    }
    IExpr n = get(ts, "Numerator");
    IExpr d = get(ts, "Denominator");
    if (n == null || d == null || !n.isInteger() || !d.isInteger() || d.toIntDefault() <= 0
        || n.toIntDefault() <= 0) {
      return null;
    }
    return new int[] {n.toIntDefault(), d.toIntDefault()};
  }

  /** An event of a measure: a note, a chord or a rest, with its duration if one is given. */
  private static final class Event {
    final IBuiltInSymbol head;
    /** The pitch of a note; the association of a chord without its duration. */
    final IExpr content;
    /** The duration in whole notes, <code>null</code> for a default event of one beat. */
    final IRational explicit;
    /**
     * The beats of the part of an event tied over a barline, <code>null</code> for a whole event.
     */
    final IRational tiedBeats;
    final boolean tiedBefore;
    final boolean tiedAfter;

    Event(IBuiltInSymbol head, IExpr content, IRational explicit) {
      this(head, content, explicit, null, false, false);
    }

    Event(IBuiltInSymbol head, IExpr content, IRational explicit, IRational tiedBeats,
        boolean tiedBefore, boolean tiedAfter) {
      this.head = head;
      this.content = content;
      this.explicit = explicit;
      this.tiedBeats = tiedBeats;
      this.tiedBefore = tiedBefore;
      this.tiedAfter = tiedAfter;
    }

    /** The part of this event of <code>beats</code> beats, tied as given. */
    Event part(IRational beats, boolean before, boolean after) {
      // a rest is not tied
      boolean tie = head != S.MusicRest;
      return new Event(head, content, head == S.MusicRest ? null : explicit, beats,
          tie && before, tie && after);
    }
  }

  /** The event of a note, a chord, a rest or a pitch, or <code>null</code>. */
  private static Event event(IExpr expr) {
    IAssociation association = association(expr);
    if (association != null && (expr.head() == S.MusicNote || expr.head() == S.MusicRest
        || expr.head() == S.MusicChord)) {
      IExpr duration = get(expr, "Duration");
      IRational explicit = null;
      if (duration != null) {
        IExpr value = durationValue(duration);
        if (value == null || !value.isRational()) {
          return null;
        }
        explicit = (IRational) value;
      }
      if (expr.head() == S.MusicNote) {
        IExpr pitch = get(expr, "Pitch");
        return pitch == null ? null : new Event(S.MusicNote, pitch, explicit);
      }
      if (expr.head() == S.MusicRest) {
        return new Event(S.MusicRest, null, explicit);
      }
      IASTAppendable rules = F.ListAlloc(association.argSize());
      for (int i = 1; i < association.size(); i++) {
        IAST rule = association.getRule(i);
        if (!rule.first().isString("Duration")) {
          rules.append(rule);
        }
      }
      return new Event(S.MusicChord, rules, explicit);
    }
    IAST pitch = notePitch(expr);
    return pitch == null ? null : new Event(S.MusicNote, pitch, null);
  }

  private static IAST annotatedDuration(Event event, IRational beat, IRational beats) {
    return event.explicit == null || event.tiedBeats != null
        ? object(S.MusicDuration, "BeatDuration", beat, "Beats", beats)
        : object(S.MusicDuration, "Duration", event.explicit, "BeatDuration", beat, "Beats",
            beats);
  }

  private static IAST annotate(Event event, IRational beat, IRational beats) {
    IAST duration = annotatedDuration(event, beat, beats);
    if (event.head == S.MusicRest) {
      return object(S.MusicRest, "Duration", duration);
    }
    IASTAppendable rules = F.ListAlloc();
    if (event.head == S.MusicNote) {
      rules.append(F.Rule(F.stringx("Pitch"), event.content));
    } else {
      rules.appendArgs((IAST) event.content);
    }
    if (event.tiedBefore) {
      rules.append(F.Rule(F.stringx("TiedBefore"), S.True));
    }
    if (event.tiedAfter) {
      rules.append(F.Rule(F.stringx("TiedAfter"), S.True));
    }
    rules.append(F.Rule(F.stringx("Duration"), duration));
    return F.unaryAST1(event.head, F.assoc(rules));
  }

  /** <code>{beat duration, beats per measure}</code> of a time signature. */
  private static IRational[] meter(int[] ts) {
    boolean compound = ts[0] % 3 == 0 && (ts[0] >= 6 || ts[1] >= 8);
    return compound ? new IRational[] {F.fraction(3, ts[1]), F.fraction(ts[0], 3)}
        : new IRational[] {F.fraction(1, ts[1]), F.ZZ(ts[0])};
  }

  private static IRational nominalBeats(Event event, IRational beat) {
    if (event.tiedBeats != null) {
      return event.tiedBeats;
    }
    return event.explicit == null ? F.C1 : event.explicit.divideBy(beat);
  }

  /**
   * The canonical measure of the events in the time signature <code>ts</code>: every event with
   * its beats, a default event one beat; a last default event lasts to the end of the measure, a
   * last event with a duration is followed by a rest to the end.
   *
   * @param defaulted whether the time signature is the default one
   * @return {@link F#NIL} after the message <code>measdur</code> if the events don't fit,
   *         <code>null</code> if they are no events
   */
  @AllowNIL
  public static IExpr measure(IAST events, IAST ts, boolean defaulted, EvalEngine engine) {
    List<Event> list = new ArrayList<Event>();
    for (IExpr e : events) {
      Event event = event(e);
      if (event == null) {
        return null;
      }
      list.add(event);
    }
    return measure(list, ts, defaulted, null, engine);
  }

  @AllowNIL
  private static IExpr measure(List<Event> list, IAST ts, boolean defaulted, Object[] extraKeys,
      EvalEngine engine) {
    int[] signature = timeSignature(ts);
    if (signature == null) {
      return null;
    }
    IRational[] meter = meter(signature);
    IRational beat = meter[0];
    IRational capacity = meter[1];
    if (list.isEmpty()) {
      IAST rest = object(S.MusicRest, "Duration",
          object(S.MusicDuration, "Beats", capacity, "BeatDuration", beat));
      return object(S.MusicMeasure, "NoteList", F.List(rest), "TimeSignature",
          defaulted ? F.unaryAST1(S.MusicTimeSignature, F.assoc()) : ts);
    }
    IRational total = F.C0;
    IRational[] nominal = new IRational[list.size()];
    for (int i = 0; i < nominal.length; i++) {
      nominal[i] = nominalBeats(list.get(i), beat);
      total = total.add(nominal[i]);
    }
    if (total.subtract(capacity).isPositive()) {
      Errors.printMessage(S.MusicMeasure, "measdur", F.list(total, capacity), engine);
      return F.NIL;
    }
    IRational deficit = capacity.subtract(total);
    int last = list.size() - 1;
    boolean elastic = list.get(last).explicit == null && list.get(last).tiedBeats == null;
    IASTAppendable noteList = F.ListAlloc(list.size() + 1);
    for (int i = 0; i < list.size(); i++) {
      IRational beats = i == last && elastic ? nominal[i].add(deficit) : nominal[i];
      noteList.append(annotate(list.get(i), beat, beats));
    }
    if (!deficit.isZero() && !elastic) {
      noteList.append(annotate(new Event(S.MusicRest, null, deficit.multiply(beat)), beat,
          deficit));
    }
    if (extraKeys == null) {
      return object(S.MusicMeasure, "NoteList", noteList, "TimeSignature", ts);
    }
    Object[] keys = new Object[4 + extraKeys.length];
    keys[0] = "NoteList";
    keys[1] = noteList;
    keys[2] = "TimeSignature";
    keys[3] = ts;
    System.arraycopy(extraKeys, 0, keys, 4, extraKeys.length);
    return object(S.MusicMeasure, keys);
  }

  /**
   * The measures of the loose events of a voice in 4/4: the events fill the measures one after
   * the other; an event with a duration which doesn't fit into the rest of a measure is tied over
   * the barline (<code>"TiedAfter"</code>, <code>"TiedBefore"</code>). The measures of a voice of
   * pitches have a key signature, a tempo and an instrument.
   *
   * @return <code>null</code> if they are no events
   */
  public static IAST voiceMeasures(IAST items, EvalEngine engine) {
    IAST ts = defaultTimeSignature();
    IRational[] meter = meter(new int[] {4, 4});
    IRational capacity = meter[1];
    Object[] extraKeys = null;
    if (items.exists(x -> !(x.isAST() && isMusicHead(x.head())) || x.isAST(S.MusicPitch))) {
      extraKeys = new Object[] {"KeySignature", F.unaryAST1(S.MusicKeySignature, F.assoc()),
          "MusicTempo", F.ZZ(120), "Instrument", F.stringx("Piano")};
    }
    List<List<Event>> measures = new ArrayList<List<Event>>();
    List<Event> current = new ArrayList<Event>();
    IRational used = F.C0;
    for (IExpr item : items) {
      Event event = event(item);
      if (event == null) {
        return null;
      }
      IRational beats = nominalBeats(event, meter[0]);
      IRational free = capacity.subtract(used);
      if (!beats.subtract(free).isPositive()) {
        current.add(event);
        used = used.add(beats);
      } else if (event.explicit == null) {
        // a default event starts the next measure
        measures.add(current);
        current = new ArrayList<Event>();
        current.add(event);
        used = beats;
      } else {
        // tied over the barlines
        boolean before = false;
        IRational rest = beats;
        if (free.isPositive()) {
          current.add(event.part(free, false, true));
          rest = rest.subtract(free);
          before = true;
        }
        measures.add(current);
        current = new ArrayList<Event>();
        while (rest.subtract(capacity).isPositive()) {
          current.add(event.part(capacity, before, true));
          measures.add(current);
          current = new ArrayList<Event>();
          rest = rest.subtract(capacity);
          before = true;
        }
        current.add(event.part(rest, before, false));
        used = rest;
      }
      if (used.equals(capacity)) {
        measures.add(current);
        current = new ArrayList<Event>();
        used = F.C0;
      }
    }
    if (!current.isEmpty() || measures.isEmpty()) {
      measures.add(current);
    }
    IASTAppendable result = F.ListAlloc(measures.size());
    for (List<Event> events : measures) {
      IExpr measure = measure(events, ts, true, extraKeys, engine);
      if (measure == null || measure.isNIL()) {
        return null;
      }
      result.append(measure);
    }
    return result;
  }

  /**
   * The timeline of a voice: for each event <code>{onset, length, midi numbers}</code> in whole
   * notes, and the ends of the measures.
   *
   * @return <code>null</code> if <code>voice</code> is no voice of canonical measures
   */
  static Timeline timeline(IExpr voice) {
    IAST measures;
    if (isObject(voice, S.MusicMeasure)) {
      measures = F.List(voice);
    } else if (isObject(voice, S.MusicVoice)) {
      IExpr list = get(voice, "MeasureList");
      if (list == null || !list.isList()) {
        return null;
      }
      measures = (IAST) list;
    } else {
      return null;
    }
    Timeline timeline = new Timeline();
    double onset = 0.0;
    for (IExpr measure : measures) {
      IExpr notes = get(measure, "NoteList");
      if (notes == null || !notes.isList()) {
        return null;
      }
      if (timeline.timeSignature == null) {
        timeline.timeSignature = timeSignature(get(measure, "TimeSignature"));
      }
      for (IExpr event : (IAST) notes) {
        int[] midis = midiNumbers(event);
        IExpr duration = get(event, "Duration");
        IExpr value = duration == null ? null : durationValue(duration);
        if (midis == null || value == null) {
          return null;
        }
        double length = value.evalf();
        timeline.events.add(new double[] {onset, length});
        timeline.midis.add(midis);
        onset += length;
      }
      timeline.barlines.add(onset);
    }
    return timeline;
  }

  /** The events of a voice in time. */
  public static final class Timeline {
    /** <code>{onset, length}</code> in whole notes. */
    public final List<double[]> events = new ArrayList<double[]>();
    public final List<int[]> midis = new ArrayList<int[]>();
    public final List<Double> barlines = new ArrayList<Double>();
    int[] timeSignature;

    public double length() {
      if (events.isEmpty()) {
        return 0.0;
      }
      double[] last = events.get(events.size() - 1);
      return last[0] + last[1];
    }
  }

  /**
   * The voices of a music object for plots and sounds: the voices of a score, a voice, a measure,
   * or a note or a chord in a measure of its own.
   *
   * @return <code>null</code> if it has none
   */
  public static List<Timeline> timelines(IExpr expr, EvalEngine engine) {
    List<Timeline> result = new ArrayList<Timeline>();
    if (isObject(expr, S.MusicScore)) {
      IExpr voices = get(expr, "VoiceList");
      if (voices == null || !voices.isList()) {
        return null;
      }
      for (IExpr voice : (IAST) voices) {
        Timeline timeline = timeline(voice);
        if (timeline == null) {
          return null;
        }
        result.add(timeline);
      }
    } else if (isObject(expr, S.MusicNote) || isObject(expr, S.MusicChord)) {
      IExpr measure = measure(F.List(expr), defaultTimeSignature(), true, engine);
      if (measure == null || measure.isNIL()) {
        return null;
      }
      Timeline timeline = timeline(measure);
      if (timeline == null) {
        return null;
      }
      result.add(timeline);
    } else {
      Timeline timeline = timeline(expr);
      if (timeline == null) {
        return null;
      }
      result.add(timeline);
    }
    for (Timeline timeline : result) {
      for (int[] midis : timeline.midis) {
        if (midis.length > 0) {
          return result;
        }
      }
    }
    return null;
  }

  /**
   * The sound of a music object: a <code>SoundNote(semitones, {start, end}, "Piano",
   * "SoundVolume" -&gt; 1)</code> for each note or chord of its voices, the times in seconds at
   * its tempo (120 quarter notes per minute by default), every note one tick of 1/480 of a quarter
   * note shorter.
   *
   * @return <code>null</code> if it has no notes
   */
  public static IAST sound(IExpr expr, EvalEngine engine) {
    List<Timeline> voices = timelines(expr, engine);
    if (voices == null) {
      return null;
    }
    double tempo = 120.0;
    IExpr t = get(expr, "MusicTempo");
    if (t != null) {
      double value = (t.isQuantity() ? t.first() : t).evalfNaN();
      if (value > 0.0) {
        tempo = value;
      }
    }
    double whole = 4.0 * 60.0 / tempo;
    double tick = 60.0 / tempo / 480.0;
    IASTAppendable notes = F.ListAlloc();
    for (Timeline voice : voices) {
      for (int i = 0; i < voice.events.size(); i++) {
        int[] midis = voice.midis.get(i);
        if (midis.length == 0) {
          continue;
        }
        IExpr pitch;
        if (midis.length == 1) {
          pitch = F.ZZ(midis[0] - 60);
        } else {
          IASTAppendable chord = F.ListAlloc(midis.length);
          for (int m : midis) {
            chord.append(F.ZZ(m - 60));
          }
          pitch = chord;
        }
        double[] event = voice.events.get(i);
        double start = event[0] * whole;
        double end = (event[0] + event[1]) * whole - tick;
        notes.append(F.quaternary(S.SoundNote, pitch, F.List(F.num(start), F.num(end)),
            F.stringx("Piano"), F.Rule(F.stringx("SoundVolume"), F.C1)));
      }
    }
    return F.unaryAST1(S.Sound, notes);
  }

  // ---------------------------------------------------------------------------------------------
  // arithmetic

  /** A summand: an integer coefficient and a music object. */
  private static final class Term {
    final int coefficient;
    final IExpr object;

    Term(int coefficient, IExpr object) {
      this.coefficient = coefficient;
      this.object = object;
    }
  }

  /** <code>k * object</code> with an integer <code>k</code>, or <code>null</code>. */
  private static Term term(IExpr summand) {
    if (summand.isTimes() && summand.argSize() == 2 && summand.first().isInteger()
        && isMusicHead(summand.second().head())) {
      int k = summand.first().toIntDefault();
      return k == Integer.MIN_VALUE ? null : new Term(k, summand.second());
    }
    return isMusicHead(summand.head()) ? new Term(1, summand) : null;
  }

  private static boolean isPitchListChord(IExpr expr) {
    return expr.isAST(S.MusicChord) && expr.argSize() >= 1
        && (expr.first().isList() || get(expr, "PitchList") != null);
  }

  private static boolean isContainer(IExpr expr) {
    IExpr head = expr.head();
    return head == S.MusicNote || head == S.MusicRest || head == S.MusicMeasure
        || head == S.MusicVoice || head == S.MusicScore || head == S.MusicChord;
  }

  /**
   * The value of a sum of music objects: durations add; <code>pitch - pitch</code> is the
   * interval between them and <code>pitch + interval</code> the transposed pitch; a note, a
   * chord, a measure, a voice or a score plus intervals has all its pitches transposed. An
   * interval of a number of semitones spells the transposed pitches by their MIDI numbers, a
   * named one by its letter steps.
   *
   * @return {@link F#NIL} if the sum is none of these
   */
  @AllowNIL
  public static IExpr plus(IAST sum, EvalEngine engine) {
    // durations, with any coefficients
    if (sum.forAll(x -> durationTerm(x) != null)) {
      IASTAppendable total = F.PlusAlloc(sum.argSize());
      for (IExpr x : sum) {
        total.append(durationTerm(x));
      }
      return object(S.MusicDuration, "Duration", engine.evaluate(total), "BeatDuration",
          F.C1D4);
    }
    List<Term> terms = new ArrayList<Term>();
    for (IExpr x : sum) {
      Term t = term(x);
      if (t == null) {
        return F.NIL;
      }
      terms.add(t);
    }
    int[] span = {0, 0};
    int intervals = 0;
    boolean chromatic = false;
    IExpr container = null;
    int positive = 0;
    int negative = 0;
    int[] total = {0, 0};
    for (Term t : terms) {
      IExpr object = t.object;
      if (object.head() == S.MusicInterval) {
        int[] axes = intervalAxes(object);
        if (axes == null) {
          return F.NIL;
        }
        span[0] += t.coefficient * axes[0];
        span[1] += t.coefficient * axes[1];
        intervals++;
        chromatic |= isChromatic(object);
      } else if (object.head() == S.MusicPitch) {
        Pitch pitch = pitch(object);
        if (pitch == null || (t.coefficient != 1 && t.coefficient != -1)) {
          return F.NIL;
        }
        if (t.coefficient == 1) {
          positive++;
        } else {
          negative++;
        }
        total[0] += t.coefficient * pitch.position();
        total[1] += t.coefficient * pitch.midi();
      } else if (isContainer(object) && t.coefficient == 1 && container == null) {
        container = object;
      } else {
        return F.NIL;
      }
    }
    if (container != null) {
      if (positive + negative > 0 || intervals == 0) {
        return F.NIL;
      }
      return transpose(container, span, chromatic);
    }
    if (positive + negative == 0 || terms.size() < 2 || (negative == 0 && intervals == 0)) {
      return F.NIL;
    }
    int position = total[0] + span[0];
    int midi = total[1] + span[1];
    if (positive == negative) {
      return intervalObject(position, midi);
    }
    if (positive - negative == 1) {
      return chromatic ? sharpPitch(midi) : positionPitch(position, midi);
    }
    return F.NIL;
  }

  /** <code>coefficient * value</code> of a summand which is a duration, or <code>null</code>. */
  private static IExpr durationTerm(IExpr x) {
    if (x.isAST(S.MusicDuration, 2)) {
      return durationValue(x);
    }
    if (x.isTimes()) {
      IExpr duration = null;
      IASTAppendable factors = F.TimesAlloc(x.argSize());
      for (IExpr factor : (IAST) x) {
        if (factor.isAST(S.MusicDuration, 2)) {
          if (duration != null) {
            return null;
          }
          duration = durationValue(factor);
          if (duration == null) {
            return null;
          }
          factors.append(duration);
        } else {
          factors.append(factor);
        }
      }
      return duration == null ? null : factors;
    }
    return null;
  }

  /** Every pitch of <code>expr</code> transposed by the interval <code>{steps, semitones}</code>. */
  private static IExpr transpose(IExpr expr, int[] span, boolean chromatic) {
    if (isPitchListChord(expr) && expr.first().isList()) {
      IAST chord = namedOrListChord(expr.first());
      if (chord == null) {
        return F.NIL;
      }
      expr = chord;
    }
    return expr.replaceAll(x -> {
      if (x.isAST(S.MusicPitch, 2)) {
        Pitch pitch = pitch(x);
        if (pitch == null) {
          return x;
        }
        int midi = pitch.midi() + span[1];
        return chromatic ? sharpPitch(midi) : positionPitch(pitch.position() + span[0], midi);
      }
      return F.NIL;
    }).orElse(expr);
  }

  /** The canonical chord of a chord name or a list of pitches, or <code>null</code>. */
  public static IAST namedOrListChord(IExpr spec) {
    if (spec.isString()) {
      return namedChord(spec.toString());
    }
    if (spec.isList()) {
      IASTAppendable tones = F.ListAlloc(spec.argSize());
      for (IExpr tone : (IAST) spec) {
        IAST t = chordTone(tone);
        if (t == null) {
          return null;
        }
        tones.append(t);
      }
      return object(S.MusicChord, "PitchList", tones);
    }
    return null;
  }

  /**
   * <code>Equal</code> of two pitches: whether they have the same MIDI number.
   *
   * @return {@link F#NIL} unless both are pitches
   */
  @AllowNIL
  public static IExpr equal(IExpr a, IExpr b) {
    if (!a.isAST(S.MusicPitch, 2) || !b.isAST(S.MusicPitch, 2)) {
      return F.NIL;
    }
    Pitch p = pitch(a);
    Pitch q = pitch(b);
    if (p == null || q == null) {
      return F.NIL;
    }
    return F.booleSymbol(p.midi() == q.midi());
  }
}
