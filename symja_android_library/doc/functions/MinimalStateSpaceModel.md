## MinimalStateSpaceModel

```
MinimalStateSpaceModel(sys)
```

> gives a state-space model with the same transfer function as `sys`, whose states are controllable and observable.

Nonlinear models are not supported.

See
* [Wikipedia - Minimal realization](https://en.wikipedia.org/wiki/Minimal_realization)

### Examples

```
>> MinimalStateSpaceModel(StateSpaceModel({{{-1,0,0},{0,-2,0},{0,0,-3}},{{1},{1},{0}},{{1,0,1}},{{5}}}))
StateSpaceModel({{{-1}},{{1}},{{1}},{{5}}})
```

### Related terms
[ControllableDecomposition](ControllableDecomposition.md), [ObservableDecomposition](ObservableDecomposition.md), [ControllableModelQ](ControllableModelQ.md), [ObservableModelQ](ObservableModelQ.md), [SystemsModelOrder](SystemsModelOrder.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MinimalStateSpaceModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L714)
