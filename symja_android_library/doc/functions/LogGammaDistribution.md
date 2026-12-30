## LogGammaDistribution

```
LogGammaDistribution(alpha, beta, mu)
```

> returns the log-gamma distribution: the distribution of `mu - 1 + E^Y` for `Y` with the distribution `GammaDistribution(alpha, beta)`.

The support is `x >= mu`, where the distribution function is `GammaRegularized(alpha, 0, Log(1-mu+x)/beta)`. The mean is finite for `beta < 1`, the variance for `beta < 1/2`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Gamma distribution](https://en.wikipedia.org/wiki/Gamma_distribution)

### Examples

```
>> CDF(LogGammaDistribution(2, 1/3, 1), 2.0)
0.61507

>> N(Mean(LogGammaDistribution(2, 1/3, 1)))
2.25
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [GammaDistribution](GammaDistribution.md), [ExpGammaDistribution](ExpGammaDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LogGammaDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
