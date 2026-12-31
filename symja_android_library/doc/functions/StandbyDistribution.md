## StandbyDistribution

```
StandbyDistribution(dist0, {dist1, dist2, ...})
```

> returns the lifetime distribution of a component with the lifetime distribution `dist0` which is replaced by the cold standby components with the distributions `dist1, dist2, ...` one after the other.

The lifetime is the sum of the lifetimes. With exponential lifetimes it is a `HypoexponentialDistribution`. The mean and the variance are the sums of those of the components, and `RandomVariate` adds up samples of the components. For components with lifetimes `>= 0` the `PDF` and `CDF` are convolutions, computed with `Integrate`. A third argument, the probability to switch to a standby component, is not evaluated.

See
* [Wikipedia - Redundancy (engineering)](https://en.wikipedia.org/wiki/Redundancy_(engineering))

### Examples

```
>> StandbyDistribution(ExponentialDistribution(2), {ExponentialDistribution(5)})
HypoexponentialDistribution({2,5})

>> Mean(StandbyDistribution(WeibullDistribution(2, 1), {ExponentialDistribution(5)}))
1/5+Sqrt(Pi)/2
```

### Related terms

[HypoexponentialDistribution](HypoexponentialDistribution.md), [ReliabilityDistribution](ReliabilityDistribution.md), [FailureDistribution](FailureDistribution.md), [Mean](Mean.md), [Variance](Variance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StandbyDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SystemDistributions.java#L677)
