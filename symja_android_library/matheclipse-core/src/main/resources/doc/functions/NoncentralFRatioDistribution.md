## NoncentralFRatioDistribution

```
NoncentralFRatioDistribution(n, m, lambda)
```

> returns the noncentral F-ratio distribution with `n` and `m` degrees of freedom and the noncentrality `lambda`.

The density is given through `Hypergeometric1F1`. The mean exists for `m > 2`, the variance for `m > 4`; `CDF` of an inexact number integrates the density numerically.

See
* [Wikipedia - Noncentral F-distribution](https://en.wikipedia.org/wiki/Noncentral_F-distribution)

### Examples

```
>> {Mean(NoncentralFRatioDistribution(3, 7, 2)), Variance(NoncentralFRatioDistribution(3, 7, 2))}
{7/3,392/45}
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `FRatioDistribution`, `NoncentralChiSquareDistribution`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NoncentralFRatioDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
