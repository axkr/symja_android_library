## StableDistribution

```
StableDistribution(alpha, beta, mu, sigma)
```

> returns the stable distribution with the index `alpha`, the skewness `beta`, the location `mu` and the scale `sigma`.

`0 < alpha <= 2`, `-1 <= beta <= 1` and `sigma > 0`. For `alpha == 1, beta == 0` it is `CauchyDistribution(mu, sigma)`, for `alpha == 2` it is `NormalDistribution(mu, Sqrt(2)*sigma)` and for `alpha == 1/2, beta == 1` it is `LevyDistribution(mu, sigma)`; other parameters have no closed forms and `PDF` and `CDF` stay unevaluated. The mean is `mu` for `alpha > 1`; the variance is `2*sigma^2` for `alpha == 2` and `Indeterminate` otherwise. `StableDistribution(1, alpha, beta, mu, sigma)` is the same distribution, in the form of type 1.

See
* [Wikipedia - Stable distribution](https://en.wikipedia.org/wiki/Stable_distribution)

### Examples

```
>> PDF(StableDistribution(1, 0, 2, 3), x)
1/(3*Pi*(1+(2-x)^2/9))

>> {Mean(StableDistribution(3/2, 1/2, 1, 2)), Variance(StableDistribution(3/2, 1/2, 1, 2))}
{1,Indeterminate}
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [CauchyDistribution](CauchyDistribution.md), [NormalDistribution](NormalDistribution.md), [LevyDistribution](LevyDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StableDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L613)
