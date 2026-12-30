## EventSeries

```
EventSeries({x1, x2, ...}, tspec)
EventSeries({{t1, x1}, {t2, x2}, ...})
EventSeries({x1, x2, ...})
```

> is the series of events with the values `xi` at their times. It takes the arguments of `TimeSeries`, but has no values between its times.

See:
* [Wikipedia - Point process](https://en.wikipedia.org/wiki/Point_process)

### Examples

```
>> es=EventSeries({{1,a},{4,b}});{es[4],es[2]}
{b,Missing(NotAvailable)}
```

### Related terms
[TimeSeries](TimeSeries.md), [EventSeriesQ](EventSeriesQ.md), [EventSeriesLookup](EventSeriesLookup.md), [EventSeriesAccumulate](EventSeriesAccumulate.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of EventSeries](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/EventSeries.java#L15)
