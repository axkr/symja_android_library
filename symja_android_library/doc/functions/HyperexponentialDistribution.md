## HyperexponentialDistribution

```
HyperexponentialDistribution({p1, p2, ...}, {lambda1, lambda2, ...})
```

> returns the hyperexponential distribution: an exponential distribution with the rate `lambda_i`, chosen with the probability `p_i`.

The `p_i` add up to `1` and the rates are positive. `InverseCDF` of a probability, and so `RandomVariate`, solve the distribution function numerically.

See
* [Wikipedia - Hyperexponential distribution](https://en.wikipedia.org/wiki/Hyperexponential_distribution)

### Examples

```
>> CDF(HyperexponentialDistribution({1/3, 2/3}, {1, 4}), x)
Piecewise({{1-2/(3*E^(4*x))-1/(3*E^x),x>=0}},0)

>> Mean(HyperexponentialDistribution({1/3, 2/3}, {1, 4}))
1/2
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [ExponentialDistribution](ExponentialDistribution.md), [HypoexponentialDistribution](HypoexponentialDistribution.md), [CoxianDistribution](CoxianDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HyperexponentialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
