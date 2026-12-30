## MusicRest

```
MusicRest()
MusicRest(dur)
```

> is a rest of the duration `dur`.

### Examples

```
>> MusicRest("Eighth")
MusicRest(<|Duration->MusicDuration(<|Duration->1/8,Name->Eighth|>)|>)
```

### Related terms
[MusicNote](MusicNote.md), [MusicMeasure](MusicMeasure.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicRest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L243)
