## ResamplingMethod

```
ResamplingMethod -> m
```

> is a property of time series: how values between the given times are computed. A `TimeSeries` uses `{"Interpolation", InterpolationOrder -> 1}`, an `EventSeries` uses `None`.

`ResamplingMethod` has no evaluation of its own. It is part of the `TemporalData` object. `TimeSeries` doesn't take it as an option.

See
* [Wikipedia - Interpolation](https://en.wikipedia.org/wiki/Interpolation)

### Examples

```
>> TimeSeries({{0, 1}, {1, 4}, {3, 2}})[2]
3
```

### Related terms
[TimeSeries](TimeSeries.md), [EventSeries](EventSeries.md), `TemporalData`
