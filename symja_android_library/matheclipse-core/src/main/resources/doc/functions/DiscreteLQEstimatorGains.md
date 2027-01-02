## DiscreteLQEstimatorGains

```
DiscreteLQEstimatorGains(sys, {w, v}, period)
```

> gives the gains of the discrete-time estimator with the sampling period `period` for a continuous-time state-space model with the covariances `w` of the process noise and `v` of the measurement noise.

The noise of the sampled model is the process noise which reaches the states during a period and the mean of the measurement noise during this period. The first argument and the option `Method` are the same as for `LQEstimatorGains`.

See
* [Wikipedia - Kalman filter](https://en.wikipedia.org/wiki/Kalman_filter)

### Examples

```
>> DiscreteLQEstimatorGains(StateSpaceModel({{{-1}},{{1}},{{1}}}),{{{3}},{{1}}},0.5)
{{0.380439}}
```

### Related terms
[LQEstimatorGains](LQEstimatorGains.md), [DiscreteLQRegulatorGains](DiscreteLQRegulatorGains.md), [KalmanEstimator](KalmanEstimator.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteLQEstimatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LQDesign.java#L247)
