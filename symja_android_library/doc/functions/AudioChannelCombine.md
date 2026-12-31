## AudioChannelCombine

```
AudioChannelCombine({audio1, audio2, ...})
```

> returns one audio object with the channels of all `audioi`, at the highest of their sample rates of the longest of their durations and of the most precise of their sample types.

### Examples

```
>> AudioChannelCombine({Audio({0.1, 0.2}, SampleRate -> 10), Audio({0.3, 0.4, 0.5}, SampleRate -> 10)})
Audio({{0.1,0.2,0.0},{0.3,0.4,0.5}},SampleRate->10)
```

### Related terms
[AudioChannelSeparate](AudioChannelSeparate.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioChannelCombine](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L327)
