## ExtremeValueDistribution

```
ExtremeValueDistribution(alpha, beta)
```

> returns the extreme value (Gumbel) distribution of the largest values with the location `alpha` and the scale `beta`.

`ExtremeValueDistribution()` is `ExtremeValueDistribution(0, 1)`. The distribution function is `E^(-E^(-(x-alpha)/beta))`. `GumbelDistribution` is the one of the smallest values. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Gumbel distribution](https://en.wikipedia.org/wiki/Gumbel_distribution)

### Examples

```
>> PDF(ExtremeValueDistribution(), x)
E^(-1/E^x-x)

>> {Mean(ExtremeValueDistribution(1, 2)), Median(ExtremeValueDistribution(1, 2))}
{1+2*EulerGamma,1-2*Log(Log(2))}

>> InverseCDF(ExtremeValueDistribution(1, 2), 1/3)
1-2*Log(Log(3))
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [GumbelDistribution](GumbelDistribution.md), `MaxStableDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ExtremeValueDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
