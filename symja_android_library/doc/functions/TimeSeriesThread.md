## TimeSeriesThread

```
TimeSeriesThread(f, {series1, series2, ...})
```

> applies `f` to the list of the values of the series at every time of one of them. Time series are interpolated between their times and hold their first and last values outside of them; an event series without an event has the value `Missing("NotAvailable")`.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesThread(Total,{TimeSeries({{0,1},{4,9}}),TimeSeries({{1,10},{3,20},{5,40}})})["Path"]
{{0,11},{1,13},{3,27},{4,39},{5,49}}
```

### Related terms
[TimeSeries](TimeSeries.md), [TimeSeriesMap](TimeSeriesMap.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesThread](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L484)
