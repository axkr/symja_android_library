## MusicPitch

```
MusicPitch(spec)
```

> gives the pitch of a name like `"C#4"` or `"Eb"` (a pitch without octave is in octave 4), of a MIDI number (middle C is 60), of a frequency `Quantity(f, "Hertz")` (A4 is 440 Hertz), of a `SoundNote` or of a note. A pitch evaluates to `MusicPitch(<|...|>)`; `pitch["MIDINumber"]`, `pitch["Frequency"]`, `pitch["Octave"]` and `pitch["Name"]` give its MIDI number, frequency, octave and name (the sharp spelling for a MIDI number). The difference of two pitches is the interval between them, a pitch plus an interval the transposed pitch; enharmonic pitches are equal.

### Examples

```
>> MusicPitch("F#5")
MusicPitch(<|Accidental->1,Octave->5,Key->F,Name->F♯|>)

>> MusicPitch("Ab4")-MusicPitch("C4")
MusicInterval(<|Semitones->8,Name->MinorSixth,CompoundOctaves->0|>)

>> MusicPitch("Gb")==MusicPitch("F#")
True
```

### Related terms
[MusicInterval](MusicInterval.md), [MusicNote](MusicNote.md), [MusicChord](MusicChord.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicPitch](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L119)
