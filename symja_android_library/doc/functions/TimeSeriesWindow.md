## TimeSeriesWindow

```
TimeSeriesWindow(series, {tmin, tmax})
```

> gives the part of the series from `tmin` to `tmax`, both included. `Automatic` or an infinity leave a side open. `All` gives a `Failure` and the message `bdtmn` on the left side, `bdtmx` on the right side.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesWindow(TimeSeries({{2,9},{3,4},{6,10},{11,5}}),{3,6})["Path"]
{{3,4},{6,10}}
```

### Related terms
[TimeSeriesInsert](TimeSeriesInsert.md), [TimeSeries](TimeSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L128)
