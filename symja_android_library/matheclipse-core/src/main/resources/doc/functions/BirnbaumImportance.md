## BirnbaumImportance

```
BirnbaumImportance(system, t)
```

> gives a list with the importance of each component of a `ReliabilityDistribution` or `FailureDistribution` at the time `t`.

The importance is the probability that the system works if and only if the component works. It is the derivative of the reliability of the system with respect to the one of the component.

See
* [Wikipedia - Reliability engineering](https://en.wikipedia.org/wiki/Reliability_engineering)

### Examples

```
>> system = ReliabilityDistribution(p && (q || r), {{p, ExponentialDistribution(1)}, {q, ExponentialDistribution(2)}, {r, ExponentialDistribution(2)}});

>> BirnbaumImportance(system, 0.5)
{0.600424,0.3834,0.3834}
```

### Related terms 
[StructuralImportance](StructuralImportance.md), [ReliabilityDistribution](ReliabilityDistribution.md), [FailureDistribution](FailureDistribution.md), [SystemModelReliability](SystemModelReliability.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BirnbaumImportance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SystemDistributions.java#L873)
