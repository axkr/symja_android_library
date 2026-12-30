## MovingMap

```
MovingMap(f, list, w)
```

> applies `f` to the windows of `w+1` consecutive elements of `list`.

```
MovingMap(f, list, w, padding)
```

> gives one result per element, for the window which ends at the element. The window is padded on the left by `"Fixed"` (the first element repeated), `"Periodic"`, `"Reflected"` or a constant value; with `None` the first windows are shorter.

### Examples

```
>> MovingMap(Total, {2, 4, 6, 8}, 1)
{6,10,14}

>> MovingMap(g, {a, b, c, d}, 1, "Fixed")
{g({a,a}),g({a,b}),g({b,c}),g({c,d})}
```

The sums of two consecutive primes: [OEIS - A001043](https://oeis.org/A001043)

```
>> MovingMap(Total, Prime(Range(13)), 1)
{5,8,12,18,24,30,36,42,52,60,68,78}
```

### Related terms 
`MovingAverage`, [BlockMap](BlockMap.md), [Partition](Partition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MovingMap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L496)
