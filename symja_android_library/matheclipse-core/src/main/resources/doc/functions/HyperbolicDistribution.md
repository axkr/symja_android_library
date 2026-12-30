## HyperbolicDistribution

```
HyperbolicDistribution(alpha, beta, delta, mu)
```

> returns the hyperbolic distribution with the shape `alpha`, the skewness `beta`, the scale `delta` and the location `mu`.

`alpha > Abs(beta)` and `delta > 0`. The density is given through `BesselK(1, delta*Sqrt(alpha^2-beta^2))`, and so are the mean and the variance; `CDF` of an inexact number integrates the density numerically.

See
* [Wikipedia - Hyperbolic distribution](https://en.wikipedia.org/wiki/Hyperbolic_distribution)

### Examples

```
>> N(Mean(HyperbolicDistribution(3, 1, 2, 1)))
1.90169

>> NIntegrate(PDF(HyperbolicDistribution(3, 1, 2, 1), x), {x, -Infinity, Infinity})
1.0
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [VarianceGammaDistribution](VarianceGammaDistribution.md), [NormalDistribution](NormalDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HyperbolicDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
