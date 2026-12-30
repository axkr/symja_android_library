## BilateralFilter

```
BilateralFilter(data, sigma, mu)
```

> smooths a vector, a matrix or an image, but not over edges: the weight of an element falls with its distance (standard deviation `sigma`) and with the difference of its value (standard deviation `mu`).

The difference of two pixels of an image is the Euclidean distance of their colors.

### Examples

```
>> BilateralFilter({1, 1, 1, 9, 9, 9}, 2, 0.1)
{1.0,1.0,1.0,9.0,9.0,9.0}
```

### Related terms
[MeanShiftFilter](MeanShiftFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BilateralFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1052)
