## BeniniDistribution

```
BeniniDistribution(alpha, beta, sigma)
```

> returns the Benini distribution with the shapes `alpha` and `beta` and the scale `sigma`.

The support is `x >= sigma`, where the distribution function is `1-E^(-alpha*Log(x/sigma)-beta*Log(x/sigma)^2)`. The mean and the variance are given through `Erfc`; for `beta == 0` it is `ParetoDistribution(sigma, alpha)`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Benini distribution](https://en.wikipedia.org/wiki/Benini_distribution)

### Examples

```
>> CDF(BeniniDistribution(1, 2, 3), 4.0)
0.364412

>> N(Mean(BeniniDistribution(1, 2, 3)))
4.87997
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [ParetoDistribution](ParetoDistribution.md), [LogNormalDistribution](LogNormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BeniniDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
