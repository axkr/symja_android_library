## WinsorizedMean

```
WinsorizedMean(data, f)
```

> returns the mean of `data` with the `Floor(f*n)` smallest and largest of its `n` values replaced by the nearest of the other values.

The arguments are those of `TrimmedMean`.

See
* [Wikipedia - Winsorized mean](https://en.wikipedia.org/wiki/Winsorized_mean)

### Examples

```
>> WinsorizedMean({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)
39/8
```

### Related terms

[WinsorizedVariance](WinsorizedVariance.md), [TrimmedMean](TrimmedMean.md), [Mean](Mean.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WinsorizedMean](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L39)
