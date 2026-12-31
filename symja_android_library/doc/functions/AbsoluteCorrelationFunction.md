## AbsoluteCorrelationFunction

```
AbsoluteCorrelationFunction(data, h)
```

> returns `Sum(x(t)*x(t+h), {t, 1, n-h})/n`, the mean of the products of the values `h` apart, without subtracting the mean.

`{hmax}` gives the lags `0, ..., hmax` and `{hmin, hmax}` a range of lags. `AbsoluteCorrelationFunction(proc, t1, t2)` returns the expectation of `x(t1)*x(t2)` of a `WienerProcess`, `PoissonProcess`, `BinomialProcess`, `BernoulliProcess`, `OrnsteinUhlenbeckProcess`, `GeometricBrownianMotionProcess`, `BrownianBridgeProcess` or `WhiteNoiseProcess`.

See
* [Wikipedia - Autocorrelation](https://en.wikipedia.org/wiki/Autocorrelation)

### Examples

```
>> AbsoluteCorrelationFunction({2, 0, 1, 3}, {0, 3})
{7/2,3/4,1/2,3/2}

>> AbsoluteCorrelationFunction(PoissonProcess(l), s, t)
l^2*s*t+l*Min(s,t)
```

### Related terms

[CorrelationFunction](CorrelationFunction.md), `CovarianceFunction`, [PartialCorrelationFunction](PartialCorrelationFunction.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of AbsoluteCorrelationFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StochasticProcesses.java#L179)
