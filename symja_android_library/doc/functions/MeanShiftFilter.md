## MeanShiftFilter

```
MeanShiftFilter(data, r, d)
```

> gives for every element the mean of the elements up to `r` places away whose value differs by at most `d`.

The difference of two pixels of an image is the Euclidean distance of their colors.

### Examples

```
>> MeanShiftFilter({1, 2, 9, 10, 11}, 1, 2)
{1.5,1.5,9.5,10.0,10.5}
```

### Related terms
[BilateralFilter](BilateralFilter.md), [MeanFilter](MeanFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MeanShiftFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1052)
