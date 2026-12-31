## Skip

```
Skip(stream, type)
Skip(stream, type, n)
```

> reads one object (or `n` objects) of the type `type` from the stream and drops it. Returns `Null`, or `EndOfFile` if the stream ends first.

### Examples

```
>> st = StringToStream("alpha beta gamma delta");Skip(st, Word, 2);Read(st, Word)
gamma

>> Skip(st, Word, 3)
EndOfFile
```

### Related terms 
[Read](Read.md), [SetStreamPosition](SetStreamPosition.md), [StreamPosition](StreamPosition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Skip](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L2293)
