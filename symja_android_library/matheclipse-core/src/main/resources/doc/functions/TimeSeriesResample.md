## TimeSeriesResample

```
TimeSeriesResample(series)
TimeSeriesResample(series, dt)
TimeSeriesResample(series, {tmin, tmax, dt})
TimeSeriesResample(series, {{t1, t2, ...}})
TimeSeriesResample(series, weekday)
```

> gives the series at other times, by default equally spaced with the smallest step between its times. A time series is interpolated linearly and keeps the value of its first or last time outside of them; an event series has `Missing("NotAvailable")` at times without an event. A week day like `Monday` selects the dates of that day.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesResample(TimeSeries({{2,9},{3,4},{6,10},{11,5}}),3)["Path"]
{{2,9},{5,8},{8,8},{11,5}}
```

### Related terms
[TimeSeries](TimeSeries.md), [RegularlySampledQ](RegularlySampledQ.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesResample](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L331)
