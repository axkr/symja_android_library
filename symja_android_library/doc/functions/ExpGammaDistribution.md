## ExpGammaDistribution

```
ExpGammaDistribution(kappa, theta, mu)
```

> returns the exp-gamma distribution: the distribution of `mu + theta*Log(G)` for `G` with the distribution `GammaDistribution(kappa, 1)`.

The distribution function is `GammaRegularized(kappa, 0, E^((x-mu)/theta))`; the mean is `mu + theta*PolyGamma(0, kappa)`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Gamma distribution](https://en.wikipedia.org/wiki/Gamma_distribution)

### Examples

```
>> CDF(ExpGammaDistribution(2, 1, 0), 0.5)
0.490662

>> N(Mean(ExpGammaDistribution(2, 1, 0)))
0.422784
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [GammaDistribution](GammaDistribution.md), [LogGammaDistribution](LogGammaDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ExpGammaDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
