## AudioLength

```
AudioLength(audio)
```

> gives the number of samples of a channel of `audio`, as a quantity of `"Samples"`.

### Examples

```
>> AudioLength(Audio({0.1,0.2,0.3,0.4}))
Quantity(4,"Samples")
```

### Related terms
[Duration](Duration.md), [AudioSampleRate](AudioSampleRate.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioLength](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L224)
