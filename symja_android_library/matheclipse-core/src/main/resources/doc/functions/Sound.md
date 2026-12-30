## Sound

```
Sound(primitive)
Sound({primitives...})
Sound(primitives, dur)
```

> is a sound of the primitives `SampledSoundList`, `SampledSoundFunction`, `SoundNote` and audio objects, played one after the other; with `dur` the sound is stretched to `dur` seconds. `Audio` and the audio functions take a sound for its samples. `Sound(music)` is the sound of a music object: a `SoundNote(semitones, {start, end}, ...)` for each of its notes and chords; notes with `{start, end}` times sound at those times, together where they overlap.

### Examples

```
>> Duration(Sound({SoundNote(0,1),SoundNote(2,1)},4))
Quantity(4.0,"Seconds")
```

### Related terms
[SoundNote](SoundNote.md), [Audio](Audio.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Sound](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/SoundFunctions.java#L41)
