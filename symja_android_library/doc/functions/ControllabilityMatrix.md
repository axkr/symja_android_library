## ControllabilityMatrix

```
ControllabilityMatrix(ssm)
```

> gives the controllability matrix `{b, a.b, ..., a^(n-1).b}`, the blocks joined side by side, of a state-space model without descriptor matrix. Anything else prints the message `invss`. The model is controllable if the matrix has rank `n`.

### Examples

```
>> ControllabilityMatrix(StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{1,0}}}))
{{0,1},{1,-5}}

>> ControllabilityMatrix(StateSpaceModel({{{a,0},{0,b}},{{1},{1}},{{1,1}}}))
{{1,a},{1,b}}
```

### Related terms
[ObservabilityMatrix](ObservabilityMatrix.md), [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ControllabilityMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L851)
