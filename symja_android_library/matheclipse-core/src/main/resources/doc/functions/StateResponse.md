## StateResponse

```
StateResponse(sys, u, t)
```

> gives the states of the state-space model `sys` for the input `u`, a function of `t`, as functions of `t`. The states are `0` at the time `0`.

```
StateResponse(sys, u, {t, tmin, tmax})
```

> gives them for the times from `tmin` to `tmax`, if necessary as interpolating functions. The states are `0` at the time `tmin`.

```
StateResponse(sys, {u0, u1, ...})
```

> gives the lists of the states of a discrete-time model for the samples of the input.

```
StateResponse({sys, {x1, ...}}, ...)
```

> starts with the states `{x1, ...}`.

A model with several inputs has a list of functions; the inputs without a function are `0`. A single function is applied to one input after the other. The model may have a descriptor matrix or be nonlinear.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> StateResponse(StateSpaceModel({{{-2}},{{1}}}),1,t)
{1/2-1/(2*E^(2*t))}

>> StateResponse({StateSpaceModel({{{-2}},{{1}}}),{3}},0,t)
{3/E^(2*t)}

>> StateResponse(StateSpaceModel({{{a}},{{b}}},SamplingPeriod->1),{u0,u1,u2})
{{0,b*u0,a*b*u0+b*u1}}
```

### Related terms
[StateSpaceModel](StateSpaceModel.md), [NonlinearStateSpaceModel](NonlinearStateSpaceModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StateResponse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L992)
