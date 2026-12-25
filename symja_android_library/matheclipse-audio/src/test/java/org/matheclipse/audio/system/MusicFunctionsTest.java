package org.matheclipse.audio.system;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Music objects: pitches, intervals, durations, notes, chords, measures, voices and scores. */
public class MusicFunctionsTest extends AbstractTestCase {

  /** Like check(), with the output in one line: music objects are longer than an output line. */
  @Override
  public void check(String evalString, String expectedResult) {
    try {
      String result = (String) fScriptEngine.eval(evalString);
      assertEquals(expectedResult, result.replace("\n", ""));
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  @Test
  public void testMusicPitch() {
    check("MusicPitch(\"F#5\")", //
        "MusicPitch(<|Accidental->1,Octave->5,Key->F,Name->F♯|>)");
    // without octave the pitch has no name
    check("MusicPitch(\"Eb\")", //
        "MusicPitch(<|Accidental->-1,Key->E|>)");
    // a MIDI number, a frequency and a SoundNote have no spelling
    check("{MusicPitch(72), MusicPitch(Quantity(262,\"Hertz\")), MusicPitch(SoundNote(3))}", //
        "{MusicPitch(<|MIDINumber->72|>),MusicPitch(<|MIDINumber->60|>),MusicPitch(<|MIDINumber->63|>)}");
    check("MusicPitch(MusicNote(\"D2\",1/8))", //
        "MusicPitch(<|Accidental->0,Octave->2,Key->D,Name->D|>)");
    check("{MusicPitch(\"Ab3\")[\"MIDINumber\"], MusicPitch(57)[\"Frequency\"], "
        + "MusicPitch(\"Db5\")[\"Octave\"]}", //
        "{56,Quantity(220.0,\"Hertz\"),5}");
    // the name of a MIDI number is its sharp spelling
    check("{MusicPitch(\"Eb3\")[\"Name\"], MusicPitch(66)[\"Name\"], MusicPitch(66)[\"Key\"]}", //
        "{E\u266D,F\u266F,MusicPitch(<|MIDINumber->66|>)[Key]}");
    // enharmonic pitches are equal
    check("{MusicPitch(\"Gb\")==MusicPitch(\"F#\"), MusicPitch(\"G4\")==MusicPitch(\"G5\"), "
        + "MusicObjectQ(MusicPitch(\"Gb\")), MusicObjectQ(\"G\")}", //
        "{True,False,True,False}");
  }

  @Test
  public void testPitchArithmetic() {
    // the staff positions and the MIDI numbers add: D + F# - E is E
    check("MusicPitch(\"D\")+MusicPitch(\"F#\")-MusicPitch(\"E\")", //
        "MusicPitch(<|Accidental->0,Key->E,MIDINumber->64|>)");
    check("MusicPitch(\"Ab4\")-MusicPitch(\"C4\")", //
        "MusicInterval(<|Semitones->8,Name->MinorSixth,CompoundOctaves->0|>)");
    check("MusicPitch(\"D4\")-MusicPitch(\"B4\")", //
        "MusicInterval(<|Semitones->-9,Name->MajorSixth,CompoundOctaves->0|>)");
    check("MusicPitch(\"E6\")-MusicPitch(\"C4\")", //
        "MusicInterval(<|Semitones->28,Name->CompoundMajorThird,CompoundOctaves->2|>)");
    // a named interval spells by letters, semitones by the sharp spelling
    check("{MusicPitch(\"E\")+MusicInterval(\"MinorSixth\"), MusicPitch(\"D4\")+MusicInterval(4)}", //
        "{MusicPitch(<|Accidental->0,Key->C,MIDINumber->72|>),"
            + "MusicPitch(<|Accidental->1,Key->F,MIDINumber->66|>)}");
    // the sum of two pitches is no pitch
    check("MusicPitch(\"E\")+MusicPitch(\"E\")", //
        "2*MusicPitch(<|Accidental->0,Key->E|>)");
    check("{MusicInterval(7), MusicInterval(\"MajorSixth\"), MusicInterval(-5)}", //
        "{MusicInterval(<|Semitones->7|>),MusicInterval(<|Name->MajorSixth|>),"
            + "MusicInterval(<|Semitones->-5|>)}");
    check("{MusicInterval(\"MajorSixth\")[\"Semitones\"], MusicInterval(16)[\"Name\"]}", //
        "{Quantity(9,IndependentUnit(\"semitones\")),CompoundMajorThird}");
    check("{MusicPitch(\"E4\")-MusicInterval(\"MinorThird\"), MusicPitch(\"Fb4\")-MusicPitch(\"E4\")}", //
        "{MusicPitch(<|Accidental->1,Key->C,MIDINumber->61|>),"
            + "MusicInterval(<|Semitones->0,Name->DiminishedSecond,CompoundOctaves->0|>)}");
  }

  @Test
  public void testMusicNoteDuration() {
    check("MusicNote(\"Eb5\",1/8)", //
        "MusicNote(<|Pitch->MusicPitch(<|Accidental->-1,Octave->5,Key->E,Name->E♭|>),"
            + "Duration->MusicDuration(<|Duration->1/8|>)|>)");
    check("MusicNote(64,\"Quarter\")", //
        "MusicNote(<|Pitch->MusicPitch(<|MIDINumber->64|>),"
            + "Duration->MusicDuration(<|Duration->1/4,Name->Quarter|>)|>)");
    check("MusicNote(\"B\",3/4)[\"Duration\"]", //
        "MusicDuration(<|Duration->3/4|>)");
    // a note has no MIDI number of its own
    check("Head(MusicNote(\"B\",3/4)[\"MIDINumber\"])", //
        "MusicNote(<|Pitch->MusicPitch(<|Accidental->0,Key->B|>),"
            + "Duration->MusicDuration(<|Duration->3/4|>)|>)");
    check("{MusicRest(\"Eighth\"), MusicRest()}", //
        "{MusicRest(<|Duration->MusicDuration(<|Duration->1/8,Name->Eighth|>)|>),MusicRest(<||>)}");
    // durations add up in quarter beats
    check("{MusicDuration(\"Eighth\")+MusicDuration(3/8), "
        + "2*MusicDuration(1/8)-MusicDuration(\"Sixteenth\")}", //
        "{MusicDuration(<|Duration->1/2,BeatDuration->1/4|>),"
            + "MusicDuration(<|Duration->3/16,BeatDuration->1/4|>)}");
    check("MusicNote(\"G4\",1/4)+MusicInterval(\"PerfectFourth\")", //
        "MusicNote(<|Pitch->MusicPitch(<|Accidental->0,Key->C,MIDINumber->72|>),"
            + "Duration->MusicDuration(<|Duration->1/4|>)|>)");
  }

  @Test
  public void testMusicChord() {
    check("{MusicChord(\"DMinor\"), MusicChord(\"Eb maj7\"), MusicChord(\"A\")}", //
        "{MusicChord(<|Name->Minor,Root->MusicPitch(<|Key->D,Accidental->0|>)|>),"
            + "MusicChord(<|Name->Major Seventh,Root->MusicPitch(<|Key->E,Accidental->-1|>)|>),"
            + "MusicChord(<|Root->MusicPitch(<|Key->A,Accidental->0|>)|>)}");
    // a root and a number is a root in that octave
    check("MusicChord(\"D5\")", //
        "MusicChord(<|Root->MusicPitch(<|Key->D,Accidental->0,Octave->5,Name->D5|>)|>)");
    // tones in the octave of the root have no octave
    check("MusicChord(\"DMinor\")[\"PitchList\"]", //
        "{MusicPitch(<|Accidental->0,Key->D|>),MusicPitch(<|Accidental->0,Key->F|>),"
            + "MusicPitch(<|Accidental->0,Key->A|>)}");
    check("MusicChord(\"Ebmaj7\")[\"PitchList\"]", //
        "{MusicPitch(<|Accidental->-1,Octave->4,Key->E|>),MusicPitch(<|Accidental->0,Octave->4,Key->G|>),"
            + "MusicPitch(<|Accidental->-1,Octave->4,Key->B|>),MusicPitch(<|Accidental->0,Octave->5,Key->D|>)}");
    check("MusicChord(\"Gm\")[\"IntervalList\"]", //
        "{MusicInterval(<|Semitones->3,Name->MinorThird,CompoundOctaves->0|>),"
            + "MusicInterval(<|Semitones->4,Name->MajorThird,CompoundOctaves->0|>)}");
    check("{MusicChord(\"A\")[\"Name\"], MusicChord(\"Bm7b5\")[\"Name\"]}", //
        "{Major,Half Diminished Seventh}");
    check("MusicChord({\"D4\",\"F#\",69},\"Half\")", //
        "MusicChord(<|Duration->MusicDuration(<|Duration->1/2,Name->Half|>),"
            + "PitchList->{MusicPitch(<|Accidental->0,Octave->4,Key->D,Name->D|>),"
            + "MusicPitch(<|Accidental->1,Octave->4,Key->F|>),MusicPitch(<|MIDINumber->69|>)}|>)");
    check("{MusicChord(\"Q7\"), MusicChord(\"E12\")}", //
        "{MusicChord(Q7),MusicChord(E12)}");
    check("MusicChord({\"D4\",\"F#4\"})-MusicInterval(2)", //
        "MusicChord(<|PitchList->{MusicPitch(<|Accidental->0,Key->C,MIDINumber->60|>),"
            + "MusicPitch(<|Accidental->0,Key->E,MIDINumber->64|>)}|>)");
  }

  @Test
  public void testMusicMeasure() {
    check("MusicTimeSignature(3,4)", //
        "MusicTimeSignature(<|Numerator->3,Denominator->4|>)");
    check("{MusicTimeSignature({5,8}), MusicTimeSignature(\"7/8\"), MusicTimeSignature(3)}", //
        "{MusicTimeSignature(<|Numerator->5,Denominator->8|>),"
            + "MusicTimeSignature(<|Numerator->7,Denominator->8|>),"
            + "MusicTimeSignature(<|Numerator->3|>)}");
    // the last default note fills the measure
    check("MusicMeasure({\"G4\",\"A4\"},MusicTimeSignature(3,4))[\"NoteList\"][[All,1,\"Duration\"]]", //
        "{MusicDuration(<|BeatDuration->1/4,Beats->1|>),MusicDuration(<|BeatDuration->1/4,Beats->2|>)}");
    // a last note of a given duration is followed by a rest
    check("MusicMeasure({\"G4\",MusicNote(\"A4\",1/4)},MusicTimeSignature(3,4))[\"NoteList\"][[3]]", //
        "MusicRest(<|Duration->MusicDuration(<|Duration->1/4,BeatDuration->1/4,Beats->1|>)|>)");
    // 6/8 beats in dotted quarters
    check("MusicMeasure({MusicNote(\"D\",1/8),MusicChord({\"F\",\"A\"})},MusicTimeSignature(6,8))"
        + "[\"NoteList\"][[All,1,\"Duration\"]]", //
        "{MusicDuration(<|Duration->1/8,BeatDuration->3/8,Beats->1/3|>),"
            + "MusicDuration(<|BeatDuration->3/8,Beats->5/3|>)}");
    check("MusicMeasure({\"C\",\"D\",\"E\"},MusicTimeSignature(2,4))", //
        "MusicMeasure({C,D,E},MusicTimeSignature(<|Numerator->2,Denominator->4|>))");
    check("MusicMeasure({\"C\"})[\"TimeSignature\"]", //
        "MusicTimeSignature(<|Numerator->4,Denominator->4,BeatLength->1|>)");
    // loose notes of a voice fill measures of 4/4
    check("{Length(MusicVoice({\"E4\",\"D4\",\"C4\",\"D4\",\"E4\",\"E4\"})[\"MeasureList\"]), "
        + "MusicVoice(), MusicScore()}", //
        "{2,MusicVoice(<|MeasureList->{}|>),MusicScore(<|VoiceList->{}|>)}");
    check("Keys(First(MusicScore({MusicVoice({\"C5\"})},{MusicTempo->72})))", //
        "{VoiceList,TimeSignature,MusicTempo}");
    // the measures of a voice of pitches have a key signature, a tempo and an instrument
    check("Keys(First(MusicVoice({\"C5\",\"E5\"})[\"MeasureList\"][[1]]))", //
        "{NoteList,TimeSignature,KeySignature,MusicTempo,Instrument}");
    // a long note is tied over the barline
    check("MusicVoice({MusicNote(\"D\",1/4),MusicNote(\"F\",3/2)})[\"MeasureList\"]"
        + "[[All,1,\"NoteList\"]]", //
        "{{MusicNote(<|Pitch->MusicPitch(<|Accidental->0,Key->D|>),"
            + "Duration->MusicDuration(<|Duration->1/4,BeatDuration->1/4,Beats->1|>)|>),"
            + "MusicNote(<|Pitch->MusicPitch(<|Accidental->0,Key->F|>),TiedAfter->True,"
            + "Duration->MusicDuration(<|BeatDuration->1/4,Beats->3|>)|>)},"
            + "{MusicNote(<|Pitch->MusicPitch(<|Accidental->0,Key->F|>),TiedBefore->True,"
            + "Duration->MusicDuration(<|BeatDuration->1/4,Beats->3|>)|>),"
            + "MusicRest(<|Duration->MusicDuration(<|Duration->1/4,BeatDuration->1/4,Beats->1|>)|>)}}");
  }

  @Test
  public void testKeySignatureScale() {
    check("{MusicKeySignature(\"A\"), MusicKeySignature(\"Eb\"), MusicKeySignature(-3), "
        + "MusicKeySignature(\"F#Minor\")}", //
        "{MusicKeySignature(<|Fifths->3|>),MusicKeySignature(<|Fifths->-3|>),"
            + "MusicKeySignature(<|Fifths->-3|>),MusicKeySignature(<|Fifths->3|>)}");
    check("{MusicScale(\"Dorian\"), MusicScale(\"GMajor\")}", //
        "{MusicScale(<|Name->Dorian|>),"
            + "MusicScale(<|Name->Major,Tonic->MusicPitch(<|Key->G,Accidental->0|>)|>)}");
    // the F of G major is sharp
    check("MusicScale(\"GMajor\")[\"PitchList\"][[7]]", //
        "MusicPitch(<|Accidental->1,Octave->5,Key->F|>)");
    check("MusicScale(\"DHarmonicMinor\")[\"IntervalList\"][[All,1,\"Semitones\"]]", //
        "{2,1,2,2,1,3,1}");
  }

  @Test
  public void testMusicSoundAndPlot() {
    // a whole measure of 4/4 at 120 or 60 quarter notes per minute, less a tick
    check("{Duration(MusicVoice({\"C4\",\"D4\"})), "
        + "Duration(MusicScore({MusicVoice({\"C4\",\"D4\"})},MusicTempo->60)), "
        + "AudioChannels(MusicNote(\"A4\"))}", //
        "{Quantity(1.99896,\"Seconds\"),Quantity(3.99791,\"Seconds\"),2}");
    // a SoundNote for each note and chord, one tick of 1/480 quarter note shorter
    check("First(Sound(MusicVoice({MusicNote(\"G4\",1/2),MusicChord({\"C4\",\"E4\"},1/4)})))", //
        "{SoundNote(7,{0.0,0.998958},Piano,SoundVolume->1),"
            + "SoundNote({0,4},{1.0,1.49896},Piano,SoundVolume->1)}");
    check("First(MusicPlot(MusicVoice({MusicNote(\"E4\",1/4),MusicRest(1/4),"
        + "MusicChord({\"G4\",\"B4\"},1/2)})))", //
        "{{Directive(EdgeForm(RGBColor(0.24,0.6,0.8)),FaceForm(RGBColor(0.24,0.6,0.8,0.8))),"
            + "{Rectangle({0,63.6},{1/4,64.4},RoundingRadius->{0.2,0.1}),"
            + "{Opacity(0),Line({{1/4,67.5},{1/2,67.5}})},"
            + "Rectangle({1/2,66.6},{1,67.4},RoundingRadius->{0.2,0.1}),"
            + "Rectangle({1/2,70.6},{1,71.4},RoundingRadius->{0.2,0.1})}}}");
    check("{AspectRatio,PlotRange,AxesOrigin}/.Rest(List@@MusicPlot(MusicNote(\"D5\")))", //
        "{1/4,{Full,{70.5,77.5}},{Automatic,70.5}}");
    check("{Head(MusicPlot(MusicPitch(\"C4\"))), MusicScale(\"Minor\",\"A\")}", //
        "{MusicPlot,MusicScale(Minor,A)}");
  }
}
