## SystemsModelOrder

```
SystemsModelOrder(sys)
```

> gives the number of states of the state-space model `sys` which have a derivative. For a descriptor model `{a, b, c, d, e}` this is the rank of `e`.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> SystemsModelOrder(StateSpaceModel({{{1,2},{3,4}},{{0},{1}},{{1,0}},{{0}}}))
2

>> SystemsModelOrder(StateSpaceModel({{{a,b},{c,d}},{{0},{1}},{{1,0}},{{0}},{{1,0},{0,0}}}))
1
```

### Related terms
[SystemsModelDimensions](SystemsModelDimensions.md), [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SystemsModelOrder](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1040)
