## MusicChord

```
MusicChord(name)
MusicChord({pitches})
MusicChord(spec, dur)
```

> is a chord of a root and a quality like `"GMajor"`, `"Cm7"`, `"Eb maj7"` or `"Bm7b5"` (a root alone is a major triad, a root and a number a root in that octave), or of a list of pitches. `chord["PitchList"]` gives its pitches, spelled by the letter steps above the root, and `chord["IntervalList"]` the intervals between them. A name which isn't a chord gives the message `args`.

### Examples

```
>> MusicChord("Ebmaj7")["PitchList"]
{MusicPitch(<|Accidental->-1,Octave->4,Key->E|>),MusicPitch(<|Accidental->0,Octave->4,Key->G|>),MusicPitch(<|Accidental->-1,Octave->4,Key->B|>),MusicPitch(<|Accidental->0,Octave->5,Key->D|>)}

>> MusicChord("Gm")["IntervalList"]
{MusicInterval(<|Semitones->3,Name->MinorThird,CompoundOctaves->0|>),MusicInterval(<|Semitones->4,Name->MajorThird,CompoundOctaves->0|>)}
```

### Related terms
[MusicNote](MusicNote.md), [MusicPitch](MusicPitch.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicChord](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L265)
