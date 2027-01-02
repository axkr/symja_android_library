## ObservableDecomposition

```
ObservableDecomposition(sys)
```

> gives the list `{p, osys}` with the part `osys` of a state-space model which can be seen in the outputs; `osys` is `StateSpaceTransform(sys, p)`.

For a model with a descriptor matrix the transformation is a list `{p, q}`. Nonlinear models and the method `"Distribution"` are not supported.

See
* [Wikipedia - Kalman decomposition](https://en.wikipedia.org/wiki/Kalman_decomposition)

### Examples

```
>> ObservableDecomposition(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{b2}},{{0,c2}},{{0}}}))
{{{0},{1}},StateSpaceModel({{{a2}},{{b2}},{{c2}},{{0}}})}
```

### Related terms
[ControllableDecomposition](ControllableDecomposition.md), [MinimalStateSpaceModel](MinimalStateSpaceModel.md), [ObservableModelQ](ObservableModelQ.md), [StateSpaceTransform](StateSpaceTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ObservableDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L679)
