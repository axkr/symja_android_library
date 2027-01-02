## ObservabilityGramian

```
ObservabilityGramian(sys)
```

> gives the observability Gramian of a stable state-space model: the solution `w` of `Transpose(a).w + w.a == -Transpose(c).c`, or of `Transpose(a).w.a - w == -Transpose(c).c` for a discrete-time model.

The energy of the outputs for the initial state `x` without an input is `x.w.x`. For a model with a descriptor matrix the result is the list of two Gramians for the slow and the fast part of the states. If the model is not asymptotically stable, a message is printed and the call stays unevaluated.

See
* [Wikipedia - Observability Gramian](https://en.wikipedia.org/wiki/Observability_Gramian)

### Examples

```
>> ObservabilityGramian(StateSpaceModel({{{-2,0},{0,-5}},{{1},{3}},{{1,2}}}))
{{1/4,2/7},{2/7,2/5}}
```

### Related terms
[ControllabilityGramian](ControllabilityGramian.md), [ObservabilityMatrix](ObservabilityMatrix.md), [ObservableModelQ](ObservableModelQ.md), [InternallyBalancedDecomposition](InternallyBalancedDecomposition.md), [LyapunovSolve](LyapunovSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ObservabilityGramian](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L290)
