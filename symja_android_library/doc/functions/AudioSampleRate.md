## AudioSampleRate

```
AudioSampleRate(audio)
```

> gives the sample rate of `audio` in Hertz.

### Examples

```
>> AudioSampleRate(Audio({0.1},SampleRate->22050))
Quantity(22050,"Hertz")
```

### Related terms
[AudioLength](AudioLength.md), [Duration](Duration.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioSampleRate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L238)
