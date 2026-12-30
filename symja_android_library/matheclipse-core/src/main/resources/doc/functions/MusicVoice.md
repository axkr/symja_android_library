## MusicVoice

```
MusicVoice({measures})
MusicVoice({events})
```

> is a voice of measures; loose events fill measures of 4/4 one after the other, and an event with a duration which doesn't fit into the rest of a measure is tied over the barline (`"TiedAfter"`, `"TiedBefore"`). The measures of a voice of pitches also have a key signature, a tempo and an instrument. The voice has the time signature of its first measure.

### Examples

```
>> Length(MusicVoice({"E4","D4","C4","D4","E4","E4"})["MeasureList"])
2
```

### Related terms
[MusicMeasure](MusicMeasure.md), [MusicScore](MusicScore.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicVoice](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L378)
