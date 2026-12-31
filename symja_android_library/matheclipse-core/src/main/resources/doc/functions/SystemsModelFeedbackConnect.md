## SystemsModelFeedbackConnect

```
SystemsModelFeedbackConnect(sys1, sys2)
```

> feeds the outputs of `sys1` back through `sys2` and subtracts them from the inputs of `sys1` (negative feedback). For transfer-function models the result is `Inverse(1 + tf1 . tf2) . tf1`.

```
SystemsModelFeedbackConnect(sys)
```

> connects the outputs of `sys` back to its inputs (unity feedback).

See
* [Wikipedia - Negative feedback](https://en.wikipedia.org/wiki/Negative_feedback)

### Examples

```
>> SystemsModelFeedbackConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))
TransferFunctionModel({{{4+5*s+s^2}},14+13*s+6*s^2+s^3},s)

>> SystemsModelFeedbackConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s))
TransferFunctionModel({{{1+s}},4+3*s+s^2},s)

>> SystemsModelFeedbackConnect(StateSpaceModel({{{-1}},{{1}},{{2}},{{0}}}), StateSpaceModel({{{-3}},{{1}},{{1}},{{1}}}))
StateSpaceModel({{{-3,-1},{2,-3}},{{1},{0}},{{2,0}},{{0}}})
```

### Related terms
`TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md), [SystemsModelSeriesConnect](SystemsModelSeriesConnect.md), [SystemsModelParallelConnect](SystemsModelParallelConnect.md), [SystemsModelSimplify](SystemsModelSimplify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelFeedbackConnect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L2395)
