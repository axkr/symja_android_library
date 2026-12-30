## SystemsModelParallelConnect

```
SystemsModelParallelConnect(sys1, sys2)
```

> gives both models `sys1` and `sys2` the same inputs and adds their outputs. Two transfer-function models give the transfer-function model `tf1 + tf2`; if one of them is a `StateSpaceModel` the result is a `StateSpaceModel` with the states of both models.

See
* [Wikipedia - Transfer function](https://en.wikipedia.org/wiki/Transfer_function)

### Examples

```
>> SystemsModelParallelConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))
TransferFunctionModel({{{10+9*s+3*s^2}},(4+s)*(3+2*s+s^2)},s)

>> SystemsModelParallelConnect(StateSpaceModel({{{-1}},{{1}},{{2}},{{0}}}), StateSpaceModel({{{-3}},{{1}},{{1}},{{1}}}))
StateSpaceModel({{{-1,0},{0,-3}},{{1},{1}},{{2,1}},{{1}}})
```

### Related terms
`TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md), [SystemsModelSeriesConnect](SystemsModelSeriesConnect.md), [SystemsModelFeedbackConnect](SystemsModelFeedbackConnect.md), [SystemsModelSimplify](SystemsModelSimplify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelParallelConnect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L2395)
