## Duration

```
Duration(audio)
Duration(audio, unit)
```

> gives the duration of an audio object or a sound in seconds, or in the unit of time `unit`.

### Examples

```
>> Duration(Audio(ConstantArray(0.1,30),SampleRate->10),"Milliseconds")
Quantity(3000.0,"Milliseconds")
```

### Related terms
[AudioLength](AudioLength.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Duration](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/AudioFunctions.java#L278)
