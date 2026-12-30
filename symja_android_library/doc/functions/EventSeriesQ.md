## EventSeriesQ

```
EventSeriesQ(expr)
```

> gives `True` if `expr` is an event series.

See:
* [Wikipedia - Point process](https://en.wikipedia.org/wiki/Point_process)

### Examples

```
>> {EventSeriesQ(EventSeries({{1,a}})),EventSeriesQ(TimeSeries({{1,a}}))}
{True,False}
```

### Related terms
[EventSeries](EventSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of EventSeriesQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L629)
