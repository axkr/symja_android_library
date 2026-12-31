## RegularlySampledQ

```
RegularlySampledQ(data)
```

> gives `True` if the times of every path of `data` are equally spaced. `data` is a series, a `TemporalData` object, a list of pairs `{t, x}` or a vector or a matrix of real values; the values of a vector and of each row of a matrix stand at the times `0, 1, 2, ...`. Other input gives `False` and the message `invldd`.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> {RegularlySampledQ({{1,a},{3,b},{5,c}}),RegularlySampledQ({{1,a},{2,b},{5,c}})}
{True,False}
```

### Related terms
[TimeSeriesResample](TimeSeriesResample.md), [TimeSeries](TimeSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of RegularlySampledQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L546)
