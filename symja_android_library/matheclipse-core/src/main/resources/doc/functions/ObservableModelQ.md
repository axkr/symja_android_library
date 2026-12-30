## ObservableModelQ

```
ObservableModelQ(sys)
```

> gives `True` if the states of the state-space model `sys` can be found from its outputs, and `False` otherwise.

```
ObservableModelQ({sys, modes})
```

> tests only the modes of the given eigenvalues, or the `"Stable"` or `"Unstable"` ones.

See
* [Wikipedia - Observability](https://en.wikipedia.org/wiki/Observability)

### Examples

```
>> ObservableModelQ(StateSpaceModel({{{a1,1},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))
True

>> ObservableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))
False
```

### Related terms
[ControllableModelQ](ControllableModelQ.md), [EstimatorGains](EstimatorGains.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ObservableModelQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1109)
