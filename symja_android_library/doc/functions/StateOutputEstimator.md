## StateOutputEstimator

```
StateOutputEstimator(sys, l)
```

> gives the model which estimates the states and the outputs of the state-space model `sys` with the gains `l`. Its inputs are the inputs and the outputs of `sys`.

```
StateOutputEstimator({sys, sensors, inputs}, l)
```

> uses only the outputs with the numbers `sensors` and the inputs with the numbers `inputs`.

For a discrete-time model the gains correct the estimate by the present measurement; with `Method->"PredictionEstimator"` the estimate uses only the measurements before it. A continuous-time model may be nonlinear. For a model with a descriptor matrix the gains belong to the equations `e.x' == a.x + b.u + l.(y - c.x - d.u)`.

See
* [Wikipedia - State observer](https://en.wikipedia.org/wiki/State_observer)

### Examples

```
>> StateOutputEstimator(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{l}})
StateSpaceModel({{{a-c*l}},{{b-d*l,l}},{{1},{c}},{{0,0},{d,0}}})
```

### Related terms
[EstimatorGains](EstimatorGains.md), [LQEstimatorGains](LQEstimatorGains.md), [KalmanEstimator](KalmanEstimator.md), [EstimatorRegulator](EstimatorRegulator.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StateOutputEstimator](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LQDesign.java#L336)
