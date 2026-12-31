## KalmanEstimator

```
KalmanEstimator(sys, {w, v})
```

> gives the model which estimates the states and outputs of `sys` from its known inputs and its outputs with the smallest variance. `w` is the covariance matrix of the noise in the inputs and `v` that of the measurement noise.

```
KalmanEstimator(sys, {w, v, h})
```

> `h` is the cross-covariance of both.

```
KalmanEstimator({sys, sensors, dinputs}, {w, v})
```

> measures only the outputs `sensors`; only the inputs `dinputs` are known.

For a discrete-time model the option `Method` is `"CurrentEstimator"` or `"PredictionEstimator"`, which doesn't use the present measurement.

See
* [Wikipedia - Kalman filter](https://en.wikipedia.org/wiki/Kalman_filter)

### Examples

```
>> KalmanEstimator(StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}}),{{{3}},{{1}}})
StateSpaceModel({{{-2}},{{1}},{{1},{1}},{{0},{0}}})

>> KalmanEstimator({StateSpaceModel({{{-1}},{{1,1}},{{1}},{{0,0}}}),All,{1}},{{{3}},{{1}}})
StateSpaceModel({{{-2}},{{1,1}},{{1},{1}},{{0,0},{0,0}}})
```

### Related terms
[EstimatorGains](EstimatorGains.md), [LQGRegulator](LQGRegulator.md), [RiccatiSolve](RiccatiSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of KalmanEstimator](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1557)
