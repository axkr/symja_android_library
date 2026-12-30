## AudioData

```
AudioData(audio)
AudioData(audio, "type")
```

> gives the samples of `audio` as a list of channels, or as an audio object of that type stores them: the integers of `"SignedInteger8"`, `"SignedInteger16"` or `"SignedInteger32"`, the reals of `"Real32"` or `"Real64"`.

### Examples

```
>> AudioData(Audio({0.25,-0.75,1,-1}),"SignedInteger8")
{{32,-96,127,-128}}
```

### Related terms
[Audio](Audio.md), [AudioType](AudioType.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L181)
