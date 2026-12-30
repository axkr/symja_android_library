## AudioJoin

```
AudioJoin(audio1, audio2, ...)
AudioJoin({audio1, audio2, ...})
```

> joins the audio objects one after the other, at the highest sample rate (the others are resampled by the Lanczos kernel `sinc(d)*sinc(d/3)` with weights of the sum 1) and with the most channels (the missing channels of the others are silent).

### Examples

```
>> AudioJoin(Audio({0.2,0.4},SampleRate->10),Audio({{0.6},{0.8}},SampleRate->10))
Audio({{0.2,0.4,0.6},{0.0,0.0,0.8}},SampleRate->10)
```

### Related terms
[AudioPad](AudioPad.md), [AudioTrim](AudioTrim.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioJoin](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L410)
