## TimeSeriesMap

```
TimeSeriesMap(f, series)
```

> applies `f` to every value of the series and keeps its times.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> Normal(TimeSeriesMap(f,TimeSeries({{1,a},{2,b}})))
{{1,f(a)},{2,f(b)}}
```

### Related terms
[TimeSeries](TimeSeries.md), [TimeSeriesThread](TimeSeriesThread.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesMap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L89)
