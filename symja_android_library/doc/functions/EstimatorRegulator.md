## EstimatorRegulator

```
EstimatorRegulator(sys, {l, k})
```

> gives the regulator which estimates the states of the model `sys` with the gains `l` and feeds them back with the gains `k`. Its inputs are the inputs and the measured outputs of `sys`.

The third argument is a property or a list of properties, such as `"ClosedLoopSystem"`, `"ClosedLoopPoles"`, `"ControllerModel"` or `"FeedbackGains"`; `"Data"` gives an object with all of them.

Instead of a model an association can be given, with the keys `"InputModel"`, `"FeedbackInputs"` for the numbers of the inputs which are used, and `"TrackedOutputs"` for the numbers of the outputs which follow reference signals. The gains then have additional columns for the integrals of the tracking errors. `"MeasuredOutputs"` and `"ExogenousInputs"` are the numbers of the measured outputs and of the known inputs which aren't used for the feedback.

`l` and `k` can also be the results of `EstimatorGains` and `StateFeedbackGains` or their data objects.

See
* [Wikipedia - Separation principle](https://en.wikipedia.org/wiki/Separation_principle)

### Examples

```
>> EstimatorRegulator(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{{l}},{{k}}})
StateSpaceModel({{{a-c*l}},{{b-d*l,l}},{{k}},{{0,0}}})

>> EstimatorRegulator(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{{l}},{{k}}},"ClosedLoopSystem")
StateSpaceModel({{{a,-b*k},{c*l,a-b*k-c*l}},{{b},{b}},{{c,-d*k}},{{d}}})
```

### Related terms
[EstimatorGains](EstimatorGains.md), [StateFeedbackGains](StateFeedbackGains.md), [LQGRegulator](LQGRegulator.md), [SystemsModelControllerData](SystemsModelControllerData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EstimatorRegulator](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1604)
