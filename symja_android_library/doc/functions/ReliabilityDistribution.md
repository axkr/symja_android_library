## ReliabilityDistribution

```
ReliabilityDistribution(bexpr, {{x1, dist1}, {x2, dist2}, ...})
```

> returns the lifetime distribution of a system which works as long as the Boolean expression `bexpr` is true, where `xi` is true while the component `i` with the lifetime distribution `disti` works.

The components fail independently. `bexpr` has to be positive unate: built from `And` and `Or` without negations. The survival function of the system is the probability that `bexpr` is true, with the survival functions of the components as the probabilities of the variables: a product for `And`, the complement of the product of the complements for `Or`. An expression with a repeated variable is minimized and expanded at its most frequent variable. The `PDF` follows by the chain rule. A component whose lifetime can be negative leaves the properties unevaluated. The `Median` of a system with the survival function `E^(-c*t)` is `Log(2)/c`. For components with lifetimes `>= 0` the mean and the variance come from the integrals of `t^k*SurvivalFunction(t)`. `RandomVariate` samples the components: the lifetime of the system is the largest over its minimal path sets of the smallest lifetime in the set.

See
* [Wikipedia - Reliability block diagram](https://en.wikipedia.org/wiki/Reliability_block_diagram)

### Examples

```
>> SurvivalFunction(ReliabilityDistribution(a && b, {{a, ExponentialDistribution(2)}, {b, ExponentialDistribution(3)}}), t)
Piecewise({{1,t<0}},1/(E^(2*t)*E^(3*t)))

>> Mean(ReliabilityDistribution(a || b, {{a, ExponentialDistribution(2)}, {b, ExponentialDistribution(3)}}))
19/30

>> Mean(ReliabilityDistribution((a && b) || (a && c) || (b && c), {{a, ExponentialDistribution(1)}, {b, ExponentialDistribution(1)}, {c, ExponentialDistribution(1)}}))
5/6
```

### Related terms

[FailureDistribution](FailureDistribution.md), [StandbyDistribution](StandbyDistribution.md), [SurvivalFunction](SurvivalFunction.md), `HazardFunction`, [Mean](Mean.md), [RandomVariate](RandomVariate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ReliabilityDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SystemDistributions.java#L230)
