## MusicTimeSignature

```
MusicTimeSignature(n, d)
```

> is the time signature of `n` beats of a `1/d` note. A compound time signature (`n` a multiple of 3 and `n >= 6` or `d >= 8`) beats in dotted notes.

### Examples

```
>> MusicTimeSignature(3,4)
MusicTimeSignature(<|Numerator->3,Denominator->4|>)
```

### Related terms
[MusicMeasure](MusicMeasure.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicTimeSignature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L319)
