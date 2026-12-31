## GaborFilter

```
GaborFilter(data, r, k)
```

> convolves a vector or a matrix with `GaborMatrix(r, k)`.

`GaborFilter(data, r, k, phi)` passes the phase `phi`. The ends of the data are repeated. Symbolic data are convolved symbolically. The wave vector `k` has one component for a vector and two for a matrix.

See
* [Wikipedia - Gabor filter](https://en.wikipedia.org/wiki/Gabor_filter)

### Examples

```
>> GaborFilter({0, 1, 0, 0, 2, 0}, 1, {1})
{0.057546,0.786986,0.057546,0.115092,1.57397,0.115092}
```

### Related terms

`GaborMatrix`, `GaussianFilter`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GaborFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L757)
