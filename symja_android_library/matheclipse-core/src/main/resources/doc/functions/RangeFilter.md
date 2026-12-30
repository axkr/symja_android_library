## RangeFilter

```
RangeFilter(data, r)
```

> gives the difference of the largest and the smallest of the elements up to `r` places away, for every element of a vector or a matrix or for every pixel of an image.

```
RangeFilter(data, {r1, r2})
```

> uses `r1` rows and `r2` columns on each side.

### Examples

```
>> RangeFilter({1, 5, 2, 8, 3}, 1)
{4,4,6,6,5}
```

### Related terms
[EntropyFilter](EntropyFilter.md), [MaxFilter](MaxFilter.md), [MinFilter](MinFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of RangeFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L939)
