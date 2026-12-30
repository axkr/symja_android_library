## ArrayResample

```
ArrayResample(array, n)
```

> resamples every axis of `array` to `n` points by linear interpolation. The first and the last element of each axis are kept.

```
ArrayResample(array, {n1, n2, ...})
```

> resamples the axis `k` to `nk` points.

### Examples

```
>> ArrayResample({0, 3, 9}, 4)
{0,2,5,9}

>> ArrayResample({{1, 2}, {3, 4}}, {3, 3})
{{1,3/2,2},{2,5/2,3},{3,7/2,4}}
```

### Related terms 
[Downsample](Downsample.md), [ListInterpolation](ListInterpolation.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ArrayResample](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L246)
