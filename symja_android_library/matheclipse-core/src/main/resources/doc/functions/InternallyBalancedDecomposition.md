## InternallyBalancedDecomposition

```
InternallyBalancedDecomposition(sys)
```

> gives the list `{p, bsys}` with the state-space model `bsys` for the states `z` with `x == p.z`, for which the controllability and the observability Gramian are the same diagonal matrix.

The elements of this matrix are the Hankel singular values of the model in descending order. States with a small value have little influence on the outputs. The model must be stable, controllable and observable, and its matrices must be numbers; the result has machine precision. For a model with a descriptor matrix the transformation is a list `{p, q}`.

See
* [Wikipedia - Balanced truncation](https://en.wikipedia.org/wiki/Balanced_truncation)

### Examples

```
>> {p,bal}=InternallyBalancedDecomposition(StateSpaceModel({{{-2,1},{0,-3}},{{0},{1}},{{1,0}},{{0}}}));Chop(ControllabilityGramian(bal)-ObservabilityGramian(bal))
{{0,0},{0,0}}
```

### Related terms
[ControllabilityGramian](ControllabilityGramian.md), [ObservabilityGramian](ObservabilityGramian.md), [MinimalStateSpaceModel](MinimalStateSpaceModel.md), [StateSpaceTransform](StateSpaceTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of InternallyBalancedDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L770)
