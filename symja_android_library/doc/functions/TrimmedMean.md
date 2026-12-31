## TrimmedMean

```
TrimmedMean(data, f)
```

> returns the mean of `data` without the `Floor(f*n)` smallest and largest of its `n` values.

`{f1, f2}` are the fractions removed at the lower and the upper end; `f` is `1/20` by default. A matrix is reduced column by column, an association by its values.

See
* [Wikipedia - Truncated mean](https://en.wikipedia.org/wiki/Truncated_mean)

### Examples

```
>> TrimmedMean({9, 2, 7, 40, 3, 5, -30, 4}, 1/4)
19/4

>> TrimmedMean({9, 2, 7, 40, 3, 5, -30, 4}, {1/8, 0})
10
```

### Related terms

[TrimmedVariance](TrimmedVariance.md), [WinsorizedMean](WinsorizedMean.md), [Mean](Mean.md), [Median](Median.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TrimmedMean](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L39)
