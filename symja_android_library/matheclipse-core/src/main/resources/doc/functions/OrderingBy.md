## OrderingBy

```
OrderingBy(list, f)
```

> gives the positions which sort `list` by the values of `f` on its elements.

```
OrderingBy(list, f, n)
```

> gives the first `n` positions, or the last `-n` ones for a negative `n`.

```
OrderingBy(list, f, n, p)
```

> sorts with the ordering function `p`.

```
OrderingBy(f)[list]
```

> is the operator form of `OrderingBy`.

### Examples

```
>> OrderingBy({4, -9, 2}, Abs)
{3,1,2}

>> OrderingBy({4, -9, 2}, Abs, All, Greater)
{2,1,3}
```

### Related terms 
[Ordering](Ordering.md), [SortBy](SortBy.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of OrderingBy](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L345)
