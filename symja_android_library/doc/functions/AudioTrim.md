## AudioTrim

```
AudioTrim(audio)
AudioTrim(audio, t)
AudioTrim(audio, {t1, t2})
```

> removes the silence at the start and the end of `audio` - the samples whose absolute values are below `10^-3` in every channel -, or keeps the first `t` seconds, or the part from `t1` to `t2` seconds, clipped to the duration. A part without samples gives a message.

### Examples

```
>> AudioTrim(Audio({0.,0.0007,0.4,-0.3,0.,0.}))
Audio({0.4,-0.3},SampleRate->44100)

>> AudioTrim(Audio({0.1,0.2,0.3,0.4,0.5},SampleRate->5),{-0.6,0.4})
Audio({0.1,0.2},SampleRate->5)
```

### Related terms
[AudioPad](AudioPad.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioTrim](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L485)
