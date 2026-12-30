## StateFeedbackGains

```
StateFeedbackGains(sys, {p1, p2, ...})
```

> gives the gains `k` for which the state-space model `sys` with the feedback `u = -k.x` has the poles `p1, p2, ...`.

The third argument is a property or a list of properties, such as `"ClosedLoopSystem"`, `"ClosedLoopPoles"`, `"ControllerModel"` or `"FeedbackGains"`; `"Data"` gives an object with all of them.

Instead of a model an association can be given, with the keys `"InputModel"`, `"FeedbackInputs"` for the numbers of the inputs which are used, and `"TrackedOutputs"` for the numbers of the outputs which follow reference signals. The gains then have additional columns for the integrals of the tracking errors.

The option `Method` is `Automatic`, `"Ackermann"` or `"KNVD"`. With several inputs the gains aren't unique.

See
* [Wikipedia - Full state feedback](https://en.wikipedia.org/wiki/Full_state_feedback)

### Examples

```
>> StateFeedbackGains(StateSpaceModel({{{0,1},{-2,-1}},{{0},{1}}}),{-3,-5})
{{13,7}}

>> StateFeedbackGains(StateSpaceModel({{{0,1},{-2,-1}},{{0},{1}}}),{-3,-5},"ClosedLoopSystem")
StateSpaceModel({{{0,1},{-15,-8}},{{0},{1}},{{1,0},{0,1}},{{0},{0}}})

>> StateFeedbackGains(<|"InputModel"->StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{4,0}},{{0}}}),"TrackedOutputs"->1|>,{-1,-2,-3})
{{9,3,-3/2}}
```

### Related terms
[LQRegulatorGains](LQRegulatorGains.md), [EstimatorGains](EstimatorGains.md), [EstimatorRegulator](EstimatorRegulator.md), [SystemsModelStateFeedbackConnect](SystemsModelStateFeedbackConnect.md), [SystemsModelControllerData](SystemsModelControllerData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StateFeedbackGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1392)
