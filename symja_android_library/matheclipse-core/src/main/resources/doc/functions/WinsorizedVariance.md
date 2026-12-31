## WinsorizedVariance

```
WinsorizedVariance(data, f)
```

> returns the sample variance of `data` with the `Floor(f*n)` smallest and largest of its `n` values replaced by the nearest of the other values.

The arguments are those of `TrimmedMean`.

See
* [Wikipedia - Winsorizing](https://en.wikipedia.org/wiki/Winsorizing)

### Examples

```
>> WinsorizedVariance({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)
199/56
```

### Related terms

[WinsorizedMean](WinsorizedMean.md), [TrimmedVariance](TrimmedVariance.md), [Variance](Variance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WinsorizedVariance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L39)
