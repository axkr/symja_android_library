## EntropyFilter

```
EntropyFilter(data, r)
```

> gives the entropy of the elements up to `r` places away, for every element of a vector or a matrix or for every pixel of an image.

### Examples

```
>> EntropyFilter({1, 2, 1, 3}, 1)
{Log(2),2/3*Log(3/2)+Log(3)/3,Log(3),Log(2)}
```

### Related terms
[Entropy](Entropy.md), [RangeFilter](RangeFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EntropyFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L939)
