## WienerFilter

```
WienerFilter(data, r)
```

> reduces noise in a vector or matrix with the local means and variances of the elements up to `r` places away.

Each element `x` becomes `m + Max(0, v-noise)/v*(x-m)` with the local mean `m` and variance `v`. `WienerFilter(data, r, noise)` gives the noise power, by default the mean of the local variances. The ends of the data are repeated.

See
* [Wikipedia - Wiener filter](https://en.wikipedia.org/wiki/Wiener_filter)

### Examples

```
>> WienerFilter({1., 8., 2., 9.}, 1)
{3.19048,3.66667,6.33333,6.80952}
```

### Related terms

[MeanFilter](MeanFilter.md), [MedianFilter](MedianFilter.md), `GaussianFilter`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WienerFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L666)
