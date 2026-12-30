## CorrelationFunction

```
CorrelationFunction(data, h)
```

> gives the autocorrelation of the list `data` at the lag `h`.

```
CorrelationFunction(proc, h)
```

> gives the autocorrelation of a stationary process at the lag `h`.

```
CorrelationFunction(proc, s, t)
```

> gives the correlation of the values of the process at the times `s` and `t`.

It is the covariance divided by the variance. The lag specification `{hmax}` stands for the lags `0, 1, ..., hmax`.

See
* [Wikipedia - Autocorrelation](https://en.wikipedia.org/wiki/Autocorrelation)

### Examples

```
>> CorrelationFunction({1, 3, 2, 5, 4}, 2)
1/10

>> CorrelationFunction({1, 3, 2, 5, 4}, {2})
{1,0,1/10}

>> CorrelationFunction(ARProcess({1/3}, 1), h)
3^(-Abs(h))

>> CorrelationFunction(MAProcess({1/2}, 1), 1)
2/5

>> CorrelationFunction(WienerProcess(), 1, 4)
1/2
```

### Related terms
[PartialCorrelationFunction](PartialCorrelationFunction.md), `CovarianceFunction`, [Correlation](Correlation.md), `ARProcess`, `MAProcess`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of CorrelationFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StochasticProcesses.java#L155)
