## Play

```
Play(f, {t, tmin, tmax})
```

> gives the sound of the values of `f` at the times `tmin + k/r` for `k = 1, 2, ...` up to `tmax`, at the sample rate `r` (`SampleRate`, 8000 by default), scaled into `-1 ... 1` by `PlayRange` without clipping, by default each channel by its own range without its far outliers (see [PlayRange](PlayRange.md)). A list of functions gives a channel for each. The result is `Sound(SampledSoundList(data, r))`.

### Examples

```
>> AudioLength(Play(Sin(3*t),{t,0,0.25},SampleRate->2^9))
Quantity(128,"Samples")
```

### Related terms
[ListPlay](ListPlay.md), [PlayRange](PlayRange.md), [Sound](Sound.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Play](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/SoundFunctions.java#L215)
