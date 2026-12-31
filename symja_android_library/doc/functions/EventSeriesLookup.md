## EventSeriesLookup

```
EventSeriesLookup(series, t)
```

> gives the list of the pairs `{ti, xi}` of the series whose times are nearest to `t`.

See:
* [Wikipedia - Point process](https://en.wikipedia.org/wiki/Point_process)

### Examples

```
>> EventSeriesLookup(EventSeries({{1,a},{4,b},{8,c}}),6)
{{4,b},{8,c}}
```

### Related terms
[EventSeries](EventSeries.md), [TimeSeriesWindow](TimeSeriesWindow.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of EventSeriesLookup](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L646)
