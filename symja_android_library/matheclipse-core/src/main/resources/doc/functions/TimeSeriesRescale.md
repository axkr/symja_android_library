## TimeSeriesRescale

```
TimeSeriesRescale(series, {tmin, tmax})
```

> maps the times of the series linearly onto the interval from `tmin` to `tmax`.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeriesRescale(TimeSeries({{2,9},{3,4},{6,10},{11,5}}),{0,1})["Times"]
{0,1/9,4/9,1}
```

### Related terms
[TimeSeriesShift](TimeSeriesShift.md), [Rescale](Rescale.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TimeSeriesRescale](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L271)
