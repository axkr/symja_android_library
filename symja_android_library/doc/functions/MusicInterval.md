## MusicInterval

```
MusicInterval(name)
MusicInterval(n)
```

> is the interval of a name like `"MinorThird"`, `"PerfectFifth"` or `"Tritone"`, `MusicInterval(<|"Name" -> name|>)`, or of `n` semitones, `MusicInterval(<|"Semitones" -> n|>)`. The difference of two pitches is `MusicInterval(<|"Semitones" -> s, "Name" -> name, "CompoundOctaves" -> k|>)`. `interval["Name"]` and `interval["CompoundOctaves"]` give the name and the octaves of any interval, `interval["Semitones"]` of a named interval a quantity of semitones. A pitch, a note, a chord, a measure, a voice or a score plus an interval is transposed: by the letter steps of a named interval, with the sharp spelling for a number of semitones.

### Examples

```
>> MusicPitch("E")+MusicInterval("MinorSixth")
MusicPitch(<|Accidental->0,Key->C,MIDINumber->72|>)

>> MusicInterval(14)["Name"]
CompoundMajorSecond

>> MusicInterval("MajorSixth")["Semitones"]
Quantity(9,IndependentUnit("semitones"))
```

### Related terms
[MusicPitch](MusicPitch.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicInterval](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L171)
