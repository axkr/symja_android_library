## StructuralImportance

```
StructuralImportance(system)
```

> gives a list with the structural importance of each component of a `ReliabilityDistribution` or `FailureDistribution`.

The importance is the part of the states of the other components in which the system works if and only if the component works. It does not depend on the distributions.

### Examples

```
>> system = ReliabilityDistribution(p && (q || r), {{p, ExponentialDistribution(1)}, {q, ExponentialDistribution(2)}, {r, ExponentialDistribution(2)}});

>> StructuralImportance(system)
{3/4,1/4,1/4}
```

### Related terms 
[BirnbaumImportance](BirnbaumImportance.md), [ReliabilityDistribution](ReliabilityDistribution.md), [FailureDistribution](FailureDistribution.md), [SystemModelReliability](SystemModelReliability.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StructuralImportance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SystemDistributions.java#L873)
