## WakebyDistribution

```
WakebyDistribution(alpha, beta, gamma, delta, mu)
```

> returns the Wakeby distribution, defined by its quantile `mu+alpha*(1-(1-p)^beta)/beta-gamma*(1-(1-p)^(-delta))/delta`.

`alpha > 0` and `gamma > 0`. `CDF` and `PDF` of a number are found by solving the quantile for the probability. The mean exists for `delta < 1`, the variance for `delta < 1/2`. `RandomVariate` samples through the quantile.

See
* [Wikipedia - Wakeby distribution](https://en.wikipedia.org/wiki/Wakeby_distribution)

### Examples

```
>> Mean(WakebyDistribution(2, 3, 1, 1/4, 0))
11/6

>> InverseCDF(WakebyDistribution(2, 3, 1, 1/4, 0), 0.6)
1.65373
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [TukeyLambdaDistribution](TukeyLambdaDistribution.md), `GeneralizedParetoDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WakebyDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L544)
