## NoncentralStudentTDistribution

```
NoncentralStudentTDistribution(nu, delta)
```

> returns the noncentral Student t distribution with `nu` degrees of freedom and the noncentrality `delta`.

The density is given through `Hypergeometric1F1`; `delta == 0` gives `StudentTDistribution(nu)`. The mean exists for `nu > 1`, the variance for `nu > 2`; `CDF` of an inexact number integrates the density numerically.

See
* [Wikipedia - Noncentral t-distribution](https://en.wikipedia.org/wiki/Noncentral_t-distribution)

### Examples

```
>> N(Mean(NoncentralStudentTDistribution(5, 1)))
1.18942
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [StudentTDistribution](StudentTDistribution.md), `NoncentralChiSquareDistribution`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NoncentralStudentTDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
