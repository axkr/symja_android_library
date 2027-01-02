## TransferFunctionFactor

```
TransferFunctionFactor(tfm)
```

> factors the numerators and denominators of a transfer function model.

See
* [Wikipedia - Transfer function](https://en.wikipedia.org/wiki/Transfer_function)

### Examples

```
>> TransferFunctionFactor(TransferFunctionModel((s^2+7*s+10)/(s^2+3*s),s))
TransferFunctionModel({{{(2+s)*(5+s)}},s*(3+s)},s)
```

### Related terms
[TransferFunctionExpand](TransferFunctionExpand.md), [TransferFunctionCancel](TransferFunctionCancel.md), [Factor](Factor.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TransferFunctionFactor](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TransferFunctionForms.java#L72)
