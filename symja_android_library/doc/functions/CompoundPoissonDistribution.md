## CompoundPoissonDistribution

```
CompoundPoissonDistribution(lambda, dist)
```

> returns the compound Poisson distribution of the sum of a Poisson distributed number, with the mean `lambda`, of independent values with the distribution `dist`.

The mean is `lambda*Mean(dist)` and the variance `lambda*(Variance(dist)+Mean(dist)^2)`. For a discrete `dist` on the non-negative integers `PDF` and `CDF` of an integer follow from Panjer's recursion. With geometric values the sum is a `PolyaAeppliDistribution`, which gives the `PDF` of a symbol. `RandomVariate` adds up a Poisson number of values of `dist`.

See
* [Wikipedia - Compound Poisson distribution](https://en.wikipedia.org/wiki/Compound_Poisson_distribution)

### Examples

```
>> PDF(CompoundPoissonDistribution(2, BernoulliDistribution(1/3)), 1)
2/(3*E^(2/3))

>> {Mean(CompoundPoissonDistribution(2, GeometricDistribution(1/2))), Variance(CompoundPoissonDistribution(2, GeometricDistribution(1/2)))}
{2,6}
```

### Related terms

[Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [PoissonDistribution](PoissonDistribution.md), [PolyaAeppliDistribution](PolyaAeppliDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CompoundPoissonDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L2436)
