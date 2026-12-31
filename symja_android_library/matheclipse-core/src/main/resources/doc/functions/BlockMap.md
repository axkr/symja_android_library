## BlockMap

```
BlockMap(f, list, n)
```

> applies `f` to the blocks of `n` elements of `list`; an incomplete last block is dropped.

```
BlockMap(f, list, n, d)
```

> uses blocks with offset `d`. It is `Map(f, Partition(list, n, d))`.

### Examples

```
>> BlockMap(Total, Range(9), {3})
{6,15,24}

>> BlockMap(g, {1, 2, 3, 4, 5}, 3, 1)
{g({1,2,3}),g({2,3,4}),g({3,4,5})}
```

### Related terms 
[Partition](Partition.md), [MovingMap](MovingMap.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BlockMap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L385)
