## MusicNote

```
MusicNote(pitch)
MusicNote(pitch, dur)
```

> is a note of the pitch `pitch` (see `MusicPitch`) and the duration `dur` (see `MusicDuration`); in a measure a note without duration lasts a beat. `note["Pitch"]` and `note["Duration"]` read its parts.

### Examples

```
>> MusicNote("Eb5",1/8)
MusicNote(<|Pitch->MusicPitch(<|Accidental->-1,Octave->5,Key->E,Name->E♭|>),Duration->MusicDuration(<|Duration->1/8|>)|>)
```

### Related terms
[MusicPitch](MusicPitch.md), [MusicDuration](MusicDuration.md), [MusicMeasure](MusicMeasure.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicNote](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L222)
