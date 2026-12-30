## EventSeriesAccumulate

```
EventSeriesAccumulate(series)
```

> gives the time series of the number of events up to each time.

See:
* [Wikipedia - Point process](https://en.wikipedia.org/wiki/Point_process)

### Examples

```
>> Normal(EventSeriesAccumulate(EventSeries({{3,a},{4,b},{9,c}})))
{{3,1},{4,2},{9,3}}
```

### Related terms
[EventSeries](EventSeries.md), [Accumulate](Accumulate.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of EventSeriesAccumulate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L682)
