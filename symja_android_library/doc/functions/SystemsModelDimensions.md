## SystemsModelDimensions

```
SystemsModelDimensions(sys)
```

> gives the list `{m, p}` of the numbers of inputs and outputs of the model `sys`.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> SystemsModelDimensions(TransferFunctionModel({{1/s,1/(s+1),2}},s))
{3,1}

>> SystemsModelDimensions(NonlinearStateSpaceModel({{x*u-v},{x,x^2,1}},{x},{u,v}))
{2,3}
```

### Related terms
[SystemsModelOrder](SystemsModelOrder.md), [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SystemsModelDimensions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1072)
