## TrimmedVariance

```
TrimmedVariance(data, f)
```

> returns the sample variance of `data` without the `Floor(f*n)` smallest and largest of its `n` values.

The arguments are those of `TrimmedMean`.

See
* [Wikipedia - Trimmed estimator](https://en.wikipedia.org/wiki/Trimmed_estimator)

### Examples

```
>> TrimmedVariance({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)
35/12
```

### Related terms

[TrimmedMean](TrimmedMean.md), [WinsorizedVariance](WinsorizedVariance.md), [Variance](Variance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TrimmedVariance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L39)
