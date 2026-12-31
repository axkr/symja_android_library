## ArrayFilter

```
ArrayFilter(f, array, r)
```

> applies `f` to the block of radius `r` around every element of `array`. The block has the rank of `array`; at the edges the edge elements are repeated.

```
ArrayFilter(f, array, {r1, r2, ...})
```

> uses the radius `rk` along the axis `k`.

### Examples

```
>> ArrayFilter(Total, {3, 1, 4, 1, 5}, 1)
{7,8,6,10,11}

>> ArrayFilter(g, {p, q, r}, 1)
{g({p,p,q}),g({p,q,r}),g({q,r,r})}

>> ArrayFilter(Max, {{1, 7, 2}, {5, 3, 9}}, 1)
{{7,9,9},{7,9,9}}
```

### Related terms 
[MedianFilter](MedianFilter.md), [MeanFilter](MeanFilter.md), [ListConvolve](ListConvolve.md), [MovingMap](MovingMap.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ArrayFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L133)
