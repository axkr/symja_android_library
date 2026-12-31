## ValueDimensions

```
ValueDimensions -> n
```

> is an option of `TimeSeries` and `EventSeries` which states that the values are vectors of length `n`, or scalars for `n == 1`. It is also a property of these objects.

`ValueDimensions` has no evaluation of its own.

See:
* [Wikipedia - Time series](https://en.wikipedia.org/wiki/Time_series)

### Examples

```
>> TimeSeries({{1,2},{3,4}},{0},ValueDimensions->2)["ValueDimensions"]
2
```

### Related terms
[TimeSeries](TimeSeries.md), [EventSeries](EventSeries.md)
