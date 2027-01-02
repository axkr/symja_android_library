## TransferFunctionExpand

```
TransferFunctionExpand(tfm)
```

> expands the numerators and denominators of a transfer function model.

See
* [Wikipedia - Transfer function](https://en.wikipedia.org/wiki/Transfer_function)

### Examples

```
>> TransferFunctionExpand(TransferFunctionModel((s+2)*(s+5)/(s*(s+3)),s))
TransferFunctionModel({{{10+7*s+s^2}},3*s+s^2},s)
```

### Related terms
[TransferFunctionFactor](TransferFunctionFactor.md), [TransferFunctionCancel](TransferFunctionCancel.md), [Expand](Expand.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TransferFunctionExpand](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TransferFunctionForms.java#L72)
