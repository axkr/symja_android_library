## SystemsModelDelete

```
SystemsModelDelete(sys, inputs)
```

> gives the model without the inputs of `sys` with the numbers `inputs`.

```
SystemsModelDelete(sys, inputs, outputs)
```

> gives the model without these inputs and outputs.

```
SystemsModelDelete(sys, inputs, outputs, states)
```

> leaves out also the states with the numbers `states` of a state-space model.

The numbers can be a list, `All` or `None`; negative numbers count from the end. `sys` may be a `StateSpaceModel`, `TransferFunctionModel`, `AffineStateSpaceModel` or `NonlinearStateSpaceModel`. The inputs and states of a nonlinear model which are left out keep their operating values.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> SystemsModelDelete(StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}},{{13,14},{15,16}}}),1)
StateSpaceModel({{{1,2},{3,4}},{{6},{8}},{{9,10},{11,12}},{{14},{16}}})

>> SystemsModelDelete(StateSpaceModel({{{1,2},{3,4}},{{5,6},{7,8}},{{9,10},{11,12}},{{13,14},{15,16}}}),None,None,1)
StateSpaceModel({{{4}},{{7,8}},{{10},{12}},{{13,14},{15,16}}})
```

### Related terms
[SystemsModelExtract](SystemsModelExtract.md), [SystemsModelDimensions](SystemsModelDimensions.md), [SystemsModelOrder](SystemsModelOrder.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelDelete](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L890)
