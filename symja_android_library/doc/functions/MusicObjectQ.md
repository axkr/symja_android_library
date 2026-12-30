## MusicObjectQ

```
MusicObjectQ(expr)
```

> gives `True` if `expr` is a music object: a pitch, interval, duration, note, rest, chord, key or time signature, scale, tempo, measure, voice or score.

### Examples

```
>> {MusicObjectQ(MusicChord("Cm")),MusicObjectQ("C4")}
{True,False}
```

### Related terms
[MusicNote](MusicNote.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MusicObjectQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L527)
