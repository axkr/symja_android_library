## ControllabilityGramian

```
ControllabilityGramian(sys)
```

> gives the controllability Gramian of a stable state-space model: the solution `w` of `a.w + w.Transpose(a) == -b.Transpose(b)`, or of `a.w.Transpose(a) - w == -b.Transpose(b)` for a discrete-time model.

The model is controllable if the Gramian is regular; a small eigenvalue belongs to states which the inputs hardly reach. For a model with a descriptor matrix the result is the list of two Gramians for the slow and the fast part of the states. If the model is not asymptotically stable, a message is printed and the call stays unevaluated.

See
* [Wikipedia - Controllability Gramian](https://en.wikipedia.org/wiki/Controllability_Gramian)

### Examples

```
>> ControllabilityGramian(StateSpaceModel({{{-2,0},{0,-5}},{{1},{3}},{{1,1}}}))
{{1/4,3/7},{3/7,9/10}}

>> ControllabilityGramian(StateSpaceModel({{{1/2}},{{3}},{{1}}},SamplingPeriod->2))
{{12}}
```

### Related terms
[ObservabilityGramian](ObservabilityGramian.md), [ControllabilityMatrix](ControllabilityMatrix.md), [ControllableModelQ](ControllableModelQ.md), [InternallyBalancedDecomposition](InternallyBalancedDecomposition.md), [LyapunovSolve](LyapunovSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ControllabilityGramian](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L290)
