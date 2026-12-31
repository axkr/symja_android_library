## EstimatorGains

```
EstimatorGains(sys, {p1, p2, ...})
```

> gives the gains `l` for which the estimator `z' = a.z + b.u + l.(y - c.z - d.u)` of the states of the model `sys` has the poles `p1, p2, ...`.

```
EstimatorGains({sys, sensors}, {p1, p2, ...})
```

> uses only the outputs with the numbers `sensors`.

See
* [Wikipedia - State observer](https://en.wikipedia.org/wiki/State_observer)

### Examples

```
>> EstimatorGains(StateSpaceModel({{{1,2},{0,-1}},{{0},{1}},{{1,0}},{{0}}}),{-4,-5})
{{9},{6}}
```

### Related terms
[KalmanEstimator](KalmanEstimator.md), [EstimatorRegulator](EstimatorRegulator.md), [StateFeedbackGains](StateFeedbackGains.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EstimatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1528)
