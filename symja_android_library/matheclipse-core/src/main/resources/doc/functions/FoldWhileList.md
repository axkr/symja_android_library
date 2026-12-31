## FoldWhileList

```
FoldWhileList(f, x, {a1, a2, ...}, test)
```

> gives the list `{x, f(x, a1), f(f(x, a1), a2), ...}` up to and including the first value for which `test` does not give `True`.

```
FoldWhileList(f, {x, a1, ...}, test)
```

> starts with the first element.

```
FoldWhileList(f, x, list, test, 1, n)
```

> makes `n` more steps after the test failed, or drops the last `-n` values for a negative `n`.

```
FoldWhileList(f, test)[list]
```

> is the operator form of `FoldWhileList`.

### Examples

```
>> FoldWhileList(Plus, 1, {2, 3, 4, 5, 6}, # < 8 &)
{1,3,6,10}

>> FoldWhileList(Plus, 0, {5, 5, 5, 5}, # < 12 &, 1, -1)
{0,5,10}
```

### Related terms 
`FoldWhile`, [FoldList](FoldList.md), [NestWhileList](NestWhileList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FoldWhileList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SequenceOperators.java#L166)
