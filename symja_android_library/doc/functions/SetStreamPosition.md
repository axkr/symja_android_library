## SetStreamPosition

```
SetStreamPosition(stream, n)
```

> continues reading the text stream `stream` after its first `n` characters and returns the new position. `SetStreamPosition(stream, Infinity)` moves to the end of the stream, and a negative `n` counts from the end. A position outside the stream gives the message `SetStreamPosition::stmrng` and leaves the position where it was.

### Examples

```
>> st = StringToStream("alpha beta gamma delta");

>> SetStreamPosition(st, 11)
11

>> Read(st, Word)
gamma

>> SetStreamPosition(st, -5)
17

>> Read(st, Word)
delta
```

### Related terms 
[StreamPosition](StreamPosition.md), [Read](Read.md), [Skip](Skip.md), [StringToStream](StringToStream.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SetStreamPosition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L2242)
