## MusicDuration

```
MusicDuration(d)
```

> is a duration of `d` whole notes, or of the name `"Whole"`, `"Half"`, `"Quarter"`, `"Eighth"`, `"Sixteenth"`, `"ThirtySecond"` or `"SixtyFourth"`. Durations add up, counted in quarter beats.

### Examples

```
>> MusicDuration("Eighth")+MusicDuration(3/8)
MusicDuration(<|Duration->1/2,BeatDuration->1/4|>)
```

### Related terms
[MusicNote](MusicNote.md), [MusicRest](MusicRest.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicDuration](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L209)
