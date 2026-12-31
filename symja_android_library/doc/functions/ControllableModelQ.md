## ControllableModelQ

```
ControllableModelQ(sys)
```

> gives `True` if the inputs can move the states of the state-space model `sys` to any place, and `False` otherwise.

```
ControllableModelQ({sys, modes})
```

> tests only the modes of the given eigenvalues, or the `"Stable"` or `"Unstable"` ones.

For symbolic coefficients the result holds for general values of the symbols. An affine model is tested by the brackets of its vector fields.

See
* [Wikipedia - Controllability](https://en.wikipedia.org/wiki/Controllability)

### Examples

```
>> ControllableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{b2}},{{1,0}},{{0}}}))
True

>> ControllableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))
False

>> ControllableModelQ({StateSpaceModel({{{-2,0},{0,3}},{{0},{1}},{{1,0}},{{0}}}),"Unstable"})
True
```

### Related terms
[ObservableModelQ](ObservableModelQ.md), [StateFeedbackGains](StateFeedbackGains.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ControllableModelQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1109)
