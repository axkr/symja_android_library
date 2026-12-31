## TimeSeries

```
TimeSeries({x1, x2, ...}, tspec)
TimeSeries({{t1, x1}, {t2, x2}, ...})
TimeSeries({x1, x2, ...})
```

> is the series of the values `xi` at the times of `tspec`: `{tmin}`, `{tmin, tmax}`, `{tmin, tmax, dt}` or `{{t1, t2, ...}}`. Values without times are at the times `0, 1, ...`, unless all of them are pairs `{ti, xi}`. The times are real numbers or dates. `ts[t]` interpolates linearly between the times and holds the first and the last value outside of them, `ts[{t1, t2, ...}]` gives the list of the values at these times; for dates `ts["Times"]` gives absolute times; `ts["property"]` gives properties like `"Path"`, `"Times"` and `"Values"`; `Mean(ts)` gives the mean of the values. The option `ValueDimensions` states the length of vector values.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeries({4,5,6},{0,1})["Path"]
{{0,4},{1/2,5},{1,6}}

>> TimeSeries({{2,9},{3,4},{6,10},{11,5}})[4]
6

>> TimeSeries({7,3,8})["Path"]
{{0,7},{1,3},{2,8}}
```

### Related terms
[EventSeries](EventSeries.md), [TimeSeriesResample](TimeSeriesResample.md), [ValueDimensions](ValueDimensions.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeries](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TimeSeries.java#L39)
