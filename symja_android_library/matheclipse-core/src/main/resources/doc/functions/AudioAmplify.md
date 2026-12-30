## AudioAmplify

```
AudioAmplify(audio, s)
```

> multiplies every sample of `audio` by `s`.

### Examples

```
>> AudioAmplify(Audio({0.2,-0.1},SampleRate->10),3)
Audio({0.6,-0.3},SampleRate->10)
```

### Related terms
[AudioNormalize](AudioNormalize.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioAmplify](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L570)
