## SystemsModelSimplify

```
SystemsModelSimplify(sys)
```

> cancels the common factors of the numerators and denominators of a transfer-function model. A `StateSpaceModel` becomes the realization of its simplified transfer function, without the states that are not controllable or not observable.

See
* [Wikipedia - Minimal realization](https://en.wikipedia.org/wiki/Realization_(systems))

### Examples

```
>> SystemsModelSimplify(TransferFunctionModel((s+1)/((s+1)*(s+2)), s))
TransferFunctionModel({{{1}},2+s},s)

>> SystemsModelSimplify(StateSpaceModel({{{-1,0},{0,-2}},{{1},{0}},{{1,1}},{{0}}}))
StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}})
```

### Related terms
`TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md), [SystemsModelSeriesConnect](SystemsModelSeriesConnect.md), [SystemsModelParallelConnect](SystemsModelParallelConnect.md), [SystemsModelFeedbackConnect](SystemsModelFeedbackConnect.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelSimplify](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L2592)
