## TimeSeriesInsert

```
TimeSeriesInsert(series, {t, x})
TimeSeriesInsert(series, {{t1, x1}, ...})
```

> inserts points into the series. A point replaces the value of its time.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesInsert(TimeSeries({{2,9},{3,4},{6,10},{11,5}}),{4,7})["Path"]
{{2,9},{3,4},{4,7},{6,10},{11,5}}
```

### Related terms
[TimeSeriesWindow](TimeSeriesWindow.md), [TimeSeries](TimeSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesInsert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L211)
