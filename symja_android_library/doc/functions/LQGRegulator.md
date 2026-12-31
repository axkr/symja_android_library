## LQGRegulator

```
LQGRegulator(sys, {w, v}, {q, r})
```

> gives the regulator which consists of the estimator for the covariance matrices `w` and `v` of the process noise and the measurement noise and of the optimal feedback for the weights `q` and `r`. The process noise acts on the inputs of `sys` which aren't feedback inputs.

The third argument is a property or a list of properties, such as `"ClosedLoopSystem"`, `"ClosedLoopPoles"`, `"ControllerModel"` or `"FeedbackGains"`; `"Data"` gives an object with all of them.

Instead of a model an association can be given, with the keys `"InputModel"`, `"FeedbackInputs"` for the numbers of the inputs which are used, and `"TrackedOutputs"` for the numbers of the outputs which follow reference signals. The gains then have additional columns for the integrals of the tracking errors.

See
* [Wikipedia - Linear–quadratic–Gaussian control](https://en.wikipedia.org/wiki/Linear%E2%80%93quadratic%E2%80%93Gaussian_control)

### Examples

```
>> LQGRegulator(<|"InputModel"->StateSpaceModel({{{0,1},{1,-0.5}},{{0,1},{1,0}},{{1,0}},{{0,0}}}),"FeedbackInputs"->1|>,{{{4}},{{1}}},{{{1,0},{0,1}},{{1}}},"FeedbackGains")
{{2.41421,1.96545}}
```

### Related terms
[LQRegulatorGains](LQRegulatorGains.md), [KalmanEstimator](KalmanEstimator.md), [EstimatorRegulator](EstimatorRegulator.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LQGRegulator](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1604)
