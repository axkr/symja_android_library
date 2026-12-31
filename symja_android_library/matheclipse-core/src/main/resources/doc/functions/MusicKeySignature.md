## MusicKeySignature

```
MusicKeySignature(n)
MusicKeySignature(key)
```

> is the key signature of `n` sharps (`n > 0`) or flats (`n < 0`), or of a key like `"D"`, `"Bb Major"` or `"F#Minor"`: `MusicKeySignature(<|"Fifths" -> n|>)`.

### Examples

```
>> MusicKeySignature("Eb")
MusicKeySignature(<|Fifths->-3|>)
```

### Related terms
[MusicTimeSignature](MusicTimeSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MusicKeySignature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-audio/src/main/java/org/matheclipse/audio/builtin/MusicFunctions.java#L514)
