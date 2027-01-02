## LQEstimatorGains

```
LQEstimatorGains(sys, {w, v})
```

> gives the gains `l` of the estimator whose errors have the smallest variance. `w` is the covariance of the process noise, which enters through the inputs, and `v` the covariance of the measurement noise.

```
LQEstimatorGains(sys, {w, v, h})
```

> uses also the covariance `h` of both.

```
LQEstimatorGains({sys, sensors, inputs}, ...)
```

> uses only the outputs with the numbers `sensors`. The inputs with the numbers `inputs` have no noise.

For a discrete-time model the gains correct the estimate by the present measurement. With `Method->"PredictionEstimator"` they are the gains of an estimate from the measurements before it. For a model with a descriptor matrix the gains belong to the equations `e.x' == a.x + b.u + l.(y - c.x - d.u)`.

See
* [Wikipedia - Kalman filter](https://en.wikipedia.org/wiki/Kalman_filter)

### Examples

```
>> LQEstimatorGains(StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}}),{{{3}},{{1}}})
{{1}}
```

### Related terms
[EstimatorGains](EstimatorGains.md), [KalmanEstimator](KalmanEstimator.md), [StateOutputEstimator](StateOutputEstimator.md), [DiscreteLQEstimatorGains](DiscreteLQEstimatorGains.md), [LQRegulatorGains](LQRegulatorGains.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LQEstimatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LQDesign.java#L247)
