## SystemsModelExtract

```
SystemsModelExtract(sys, inputs)
```

> gives the model which has only the inputs of `sys` with the numbers `inputs`.

```
SystemsModelExtract(sys, inputs, outputs)
```

> gives the model with these inputs and outputs.

```
SystemsModelExtract(sys, inputs, outputs, states)
```

> uses also only the states with the numbers `states` of a state-space model.

The numbers can be a list, `All` or `None`; negative numbers count from the end. `sys` may be a `StateSpaceModel`, `TransferFunctionModel`, `AffineStateSpaceModel` or `NonlinearStateSpaceModel`. The inputs and states of a nonlinear model which are left out keep their operating values.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> SystemsModelExtract(StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}},{{13,14},{15,16}}}),2,1)
StateSpaceModel({{{1,2},{3,4}},{{6},{8}},{{9,10}},{{14}}})
```

### Related terms
[SystemsModelDelete](SystemsModelDelete.md), [SystemsModelDimensions](SystemsModelDimensions.md), [SystemsModelOrder](SystemsModelOrder.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelExtract](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L890)
