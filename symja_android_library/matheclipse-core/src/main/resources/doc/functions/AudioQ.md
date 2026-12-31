## AudioQ

```
AudioQ(expr)
```

> gives `True` if `expr` is a valid audio object, and `False` otherwise.

### Examples

```
>> {AudioQ(Audio({0.2,0.4})), AudioQ(Sound(SoundNote(2))), AudioQ(7)}
{True,False,False}
```

### Related terms
[Audio](Audio.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AudioQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L157)
