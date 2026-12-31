## CoxianDistribution

```
CoxianDistribution({alpha1, ..., alpha_(m-1)}, {lambda1, ..., lambda_m})
```

> returns the Coxian distribution of the time through up to `m` phases with the rates `lambda_i`, where after phase `i` the next one follows with the probability `alpha_i`.

It is a phase-type distribution; the density and the distribution function are given through `MatrixExp`. `InverseCDF` of a probability, and so `RandomVariate`, solve the distribution function numerically.

See
* [Wikipedia - Phase-type distribution](https://en.wikipedia.org/wiki/Phase-type_distribution)

### Examples

```
>> {Mean(CoxianDistribution({1/2}, {2, 3})), Variance(CoxianDistribution({1/2}, {2, 3}))}
{2/3,1/3}
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [HyperexponentialDistribution](HyperexponentialDistribution.md), [ExponentialDistribution](ExponentialDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CoxianDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
