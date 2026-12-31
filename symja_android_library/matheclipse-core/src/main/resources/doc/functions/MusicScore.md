## MusicScore

```
MusicScore({voices})
MusicScore({voices}, MusicTempo -> t)
```

> is a score of voices which sound together, at `t` quarter notes per minute (120 by default). `Sound(music)` gives a `SoundNote(semitones, {start, end}, "Piano", "SoundVolume" -> 1)` for each note and chord, one tick of 1/480 quarter note shorter; `Audio`, `Duration` and the other audio functions take a music object for this sound.

### Examples

```
>> Duration(MusicScore({MusicVoice({"C4","D4"})},MusicTempo->60))
Quantity(3.99791,"Seconds")
```

### Related terms
[MusicVoice](MusicVoice.md), [MusicPlot](MusicPlot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicScore](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L410)
