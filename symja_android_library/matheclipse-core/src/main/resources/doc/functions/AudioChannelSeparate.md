## AudioChannelSeparate

```
AudioChannelSeparate(audio)
```

> returns the list of the channels of `audio` as audio objects with one channel.

```
AudioChannelSeparate(audio, n)
```

> returns the channel `n`; a list `{n1, n2, ...}` gives the list of these channels.

### Examples

```
>> AudioChannelSeparate(Audio({{0.1, 0.2}, {0.3, 0.4}}, SampleRate -> 10), 2)
Audio({0.3,0.4},SampleRate->10)
```

### Related terms
[AudioChannelCombine](AudioChannelCombine.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioChannelSeparate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L359)
