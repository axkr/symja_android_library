## AudioType

```
AudioType(audio)
```

> gives the type of the samples of `audio`: `"Real32"`, `"Real64"`, `"SignedInteger8"`, `"SignedInteger16"` or `"SignedInteger32"`.

### Examples

```
>> AudioType(Audio({5,-5},"SignedInteger8"))
SignedInteger8
```

### Related terms
[AudioData](AudioData.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AudioType](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L252)
