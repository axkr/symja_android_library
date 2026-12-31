## SequenceFoldList

```
SequenceFoldList(f, {x1, ..., xn}, {a1, a2, ...})
```

> gives `{x1, ..., xn, y1, y2, ...}`, where each new value is `f` applied to the `n` values before it and the next element: `y1 = f(x1, ..., xn, a1)`.

### Examples

```
>> SequenceFoldList(Plus, {1, 1}, {0, 0, 0, 0})
{1,1,2,3,5,8}

>> SequenceFoldList(g, {s, t}, {a})
{s,t,g(s,t,a)}
```

The Pell numbers: [OEIS - A000129](https://oeis.org/A000129)

```
>> SequenceFoldList(#1 + 2*#2 &, {0, 1}, ConstantArray(0, 9))
{0,1,2,5,12,29,70,169,408,985,2378}
```

### Related terms 
[SequenceFold](SequenceFold.md), [FoldList](FoldList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SequenceFoldList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SequenceOperators.java#L230)
