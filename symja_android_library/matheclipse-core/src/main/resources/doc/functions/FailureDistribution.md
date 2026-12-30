## FailureDistribution

```
FailureDistribution(bexpr, {{x1, dist1}, {x2, dist2}, ...})
```

> returns the lifetime distribution of a system which fails when the Boolean expression `bexpr` becomes true, where `xi` is true once the component `i` with the lifetime distribution `disti` has failed.

`bexpr` describes a fault tree and has to be positive unate. The `CDF` of the system is the probability that `bexpr` is true, with the CDFs of the components as the probabilities of the variables. If all components start at the same time, the `CDF`, the `SurvivalFunction` and the `PDF` are single `Piecewise` expressions; components with different supports are combined with `PiecewiseExpand`. A component whose lifetime can be negative leaves the properties unevaluated. The moments of components with lifetimes `>= 0` are integrals of the survival function. `RandomVariate` takes the smallest over the minimal cut sets of the largest lifetime in the set.

See
* [Wikipedia - Fault tree analysis](https://en.wikipedia.org/wiki/Fault_tree_analysis)

### Examples

```
>> CDF(FailureDistribution(x && y, {{x, ExponentialDistribution(2)}, {y, ExponentialDistribution(3)}}), t)
Piecewise({{(1-1/E^(3*t))*(1-1/E^(2*t)),t>=0}},0)

>> Mean(FailureDistribution(x && y, {{x, ExponentialDistribution(2)}, {y, ExponentialDistribution(3)}}))
19/30
```

### Related terms

[ReliabilityDistribution](ReliabilityDistribution.md), [StandbyDistribution](StandbyDistribution.md), [CDF](CDF.md), [SurvivalFunction](SurvivalFunction.md), [Mean](Mean.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FailureDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SystemDistributions.java#L230)
