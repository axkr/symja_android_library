## AudioPad

```
AudioPad(audio, t)
AudioPad(audio, {t1, t2})
AudioPad(audio, t, val)
```

> pads `audio` with `t` seconds of silence at the end, or `t1` seconds at the start and `t2` at the end, or with the sample `val`. A time may be a quantity; `Quantity(n, "Samples")` counts samples.

### Examples

```
>> AudioData(AudioPad(Audio({0.5},SampleRate->4),{0.25,0.5},-0.1))
{{-0.1,0.5,-0.1,-0.1}}
```

### Related terms
[AudioTrim](AudioTrim.md), [AudioJoin](AudioJoin.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioPad](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L440)
