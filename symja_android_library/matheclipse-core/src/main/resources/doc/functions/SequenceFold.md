## SequenceFold

```
SequenceFold(f, {x1, ..., xn}, {a1, a2, ...})
```

> gives the last value of `SequenceFoldList(f, {x1, ..., xn}, {a1, a2, ...})`.

### Examples

```
>> SequenceFold(Plus, {1, 1}, {0, 0, 0, 0})
8
```

### Related terms 
[SequenceFoldList](SequenceFoldList.md), [Fold](Fold.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SequenceFold](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SequenceOperators.java#L230)
