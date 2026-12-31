## ObservabilityMatrix

```
ObservabilityMatrix(ssm)
```

> gives the observability matrix `{c, c.a, ..., c.a^(n-1)}`, the blocks stacked, of a state-space model without descriptor matrix. Anything else prints the message `invss`. The model is observable if the matrix has rank `n`.

### Examples

```
>> ObservabilityMatrix(StateSpaceModel({{{1,1,0},{0,1,0},{0,0,2}},{{0,1},{1,0},{0,1}},{{1,0,0},{0,0,1}}}))
{{1,0,0},{0,0,1},{1,1,0},{0,0,2},{1,2,0},{0,0,4}}
```

### Related terms
[ControllabilityMatrix](ControllabilityMatrix.md), [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ObservabilityMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L851)
