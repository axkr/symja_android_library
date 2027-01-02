## ControllableDecomposition

```
ControllableDecomposition(sys)
```

> gives the list `{p, csys}` with the part `csys` of a state-space model which the inputs reach. Its states `z` are given by `x == p.z`, and `csys` is `StateSpaceTransform(sys, p)`.

For a model with a descriptor matrix the transformation is a list `{p, q}`. Nonlinear models and the method `"Distribution"` are not supported.

See
* [Wikipedia - Kalman decomposition](https://en.wikipedia.org/wiki/Kalman_decomposition)

### Examples

```
>> ControllableDecomposition(StateSpaceModel({{{-1,1,0},{1,-1,0},{0,0,-3}},{{1},{1},{0}},{{1,2,1}},{{5}}}))
{{{1},{1},{0}},StateSpaceModel({{{0}},{{1}},{{3}},{{5}}})}
```

### Related terms
[ObservableDecomposition](ObservableDecomposition.md), [MinimalStateSpaceModel](MinimalStateSpaceModel.md), [ControllableModelQ](ControllableModelQ.md), [StateSpaceTransform](StateSpaceTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ControllableDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L679)
