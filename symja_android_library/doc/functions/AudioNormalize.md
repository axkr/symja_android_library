## AudioNormalize

```
AudioNormalize(audio)
```

> scales the samples of `audio` so that the largest absolute value of all channels is `1`; silence stays as it is.

### Examples

```
>> AudioData(AudioNormalize(Audio({{0.1,-0.4},{0.2,0.2}})))
{{0.25,-1.0},{0.5,0.5}}
```

### Related terms
[AudioAmplify](AudioAmplify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioNormalize](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L602)
