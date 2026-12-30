## AudioReverse

```
AudioReverse(audio)
```

> gives `audio` played backwards.

### Examples

```
>> AudioData(AudioReverse(Audio({{0.1,0.2,0.3},{0.4,0.5,0.6}})))
{{0.3,0.2,0.1},{0.6,0.5,0.4}}
```

### Related terms
[Reverse](Reverse.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AudioReverse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L549)
