## PartialCorrelationFunction

```
PartialCorrelationFunction(data, h)
```

> gives the partial autocorrelation of the list `data` at the lag `h`: the correlation of values `h` apart after the influence of the values between them is removed.

```
PartialCorrelationFunction(proc, h)
```

> gives the partial autocorrelation of a process.

The lag specification `{hmax}` stands for the lags `1, ..., hmax`. For an autoregressive process of order `p` the values at lags larger than `p` are `0`.

See
* [Wikipedia - Partial autocorrelation function](https://en.wikipedia.org/wiki/Partial_autocorrelation_function)

### Examples

```
>> PartialCorrelationFunction({1, 3, 2, 5, 4}, 2)
1/10

>> PartialCorrelationFunction(ARProcess({1/3}, 1), 1)
1/3

>> PartialCorrelationFunction(ARProcess({1/2, 1/4}, 1), {3})
{2/3,1/4,0}
```

### Related terms
[CorrelationFunction](CorrelationFunction.md), `CovarianceFunction`, `ARProcess`, `MAProcess`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of PartialCorrelationFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StochasticProcesses.java#L348)
