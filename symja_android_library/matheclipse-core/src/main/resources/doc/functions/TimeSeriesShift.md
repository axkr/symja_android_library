## TimeSeriesShift

```
TimeSeriesShift(series, dt)
```

> moves every time of the series by `dt`. Dates are moved by a time quantity.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesShift(TimeSeries({{2,9},{3,4},{6,10},{11,5}}),-2)["Path"]
{{0,9},{1,4},{4,10},{9,5}}
```

### Related terms
[TimeSeriesRescale](TimeSeriesRescale.md), [TimeSeries](TimeSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesShift](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L103)
