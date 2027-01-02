## TransferFunctionCancel

```
TransferFunctionCancel(tfm)
```

> cancels the common poles and zeros of each element of a transfer function model.

```
TransferFunctionCancel(tfm, crit)
```

> cancels only the poles for which `crit` gives `True`.

With the option `Tolerance->eps` a pole and a zero also cancel if their distance is not larger than `eps`.

See
* [Wikipedia - Transfer function](https://en.wikipedia.org/wiki/Transfer_function)

### Examples

```
>> TransferFunctionCancel(TransferFunctionModel({{{(s+2)*(s+5)}},{{(s+2)*(s+3)}}},s))
TransferFunctionModel({{{5+s}},3+s},s)

>> TransferFunctionCancel(TransferFunctionModel({{{(s+2)*(s-1)}},{{(s+2)*(s-1)*(s+3)}}},s),Re(#)<0&)
TransferFunctionModel({{{-1+s}},-3+2*s+s^2},s)

>> TransferFunctionCancel(TransferFunctionModel({{{s+2.001}},{{(s+2)*(s+3)}}},s),Tolerance->0.01)
TransferFunctionModel({{{1}},3+s},s)
```

### Related terms
[TransferFunctionExpand](TransferFunctionExpand.md), [TransferFunctionFactor](TransferFunctionFactor.md), [SystemsModelSimplify](SystemsModelSimplify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TransferFunctionCancel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TransferFunctionForms.java#L103)
