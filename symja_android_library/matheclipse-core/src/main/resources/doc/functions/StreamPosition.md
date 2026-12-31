## StreamPosition

```
StreamPosition(stream)
```

> gives the number of characters which have been read from the input stream `stream`.

### Examples

```
>> s = StringToStream("alpha beta gamma"); Read(s, Word)
alpha

>> StreamPosition(s)
5

>> Read(s, Word); StreamPosition(s)
10
```

### Related terms
[Read](Read.md), [ReadList](ReadList.md), [StringToStream](StringToStream.md), [Skip](Skip.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StreamPosition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FileFunctions.java#L2211)
