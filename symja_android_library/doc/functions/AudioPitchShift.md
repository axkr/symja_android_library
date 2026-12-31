## AudioPitchShift

```
AudioPitchShift(audio, r)
```

> multiplies every frequency of `audio` by `r`, or shifts it by `Quantity(n, "Semitones")`, `"Cents"` or `"Octaves"`, keeping the duration: the samples are stretched in time by overlap-adding Hann windowed frames, then resampled to the original length.

### Examples

```
>> Duration(AudioPitchShift(Audio(Table(Sin(k/3.),{k,500}),SampleRate->1000),Quantity(3,"Semitones")))
Quantity(0.5,"Seconds")
```

### Related terms
[AudioMeasurements](AudioMeasurements.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioPitchShift](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L630)
