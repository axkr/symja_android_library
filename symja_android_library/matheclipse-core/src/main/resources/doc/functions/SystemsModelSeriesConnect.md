## SystemsModelSeriesConnect

```
SystemsModelSeriesConnect(sys1, sys2)
```

> connects the outputs of the model `sys1` to the inputs of the model `sys2`. Two transfer-function models give the transfer-function model `tf2 . tf1`; if one of them is a `StateSpaceModel` the result is a `StateSpaceModel`, with the states of `sys1` first. Models with different sampling periods are not connected.

See
* [Wikipedia - Transfer function](https://en.wikipedia.org/wiki/Transfer_function)

### Examples

```
>> SystemsModelSeriesConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))
TransferFunctionModel({{{2*(1+s)}},(4+s)*(3+2*s+s^2)},s)

>> SystemsModelSeriesConnect(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}}), TransferFunctionModel(1/(s+1), s))
StateSpaceModel({{{0,1,0},{-2,-3,0},{1,0,-1}},{{0},{1},{0}},{{0,0,1}},{{0}}})
```

### Related terms
`TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md), [SystemsModelParallelConnect](SystemsModelParallelConnect.md), [SystemsModelFeedbackConnect](SystemsModelFeedbackConnect.md), [SystemsModelSimplify](SystemsModelSimplify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelSeriesConnect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L2395)
