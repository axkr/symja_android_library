## VarianceGammaDistribution

```
VarianceGammaDistribution(lambda, alpha, beta, mu)
```

> returns the variance-gamma distribution with the shape `lambda`, the tail `alpha`, the skewness `beta` and the location `mu`.

`lambda > 0` and `alpha > Abs(beta)`. The density is given through `BesselK(lambda-1/2, alpha*Abs(x-mu))`; at `x == mu` it is finite for `lambda > 1/2` and `Infinity` otherwise.

See
* [Wikipedia - Variance-gamma distribution](https://en.wikipedia.org/wiki/Variance-gamma_distribution)

### Examples

```
>> {Mean(VarianceGammaDistribution(2, 3, 1, 1)), Variance(VarianceGammaDistribution(2, 3, 1, 1))}
{3/2,5/8}

>> PDF(VarianceGammaDistribution(2, 3, 1, 1), 1)
16/27
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [HyperbolicDistribution](HyperbolicDistribution.md), `LaplaceDistribution`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of VarianceGammaDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
