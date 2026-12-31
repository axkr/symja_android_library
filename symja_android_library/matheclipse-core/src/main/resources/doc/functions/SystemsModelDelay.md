## SystemsModelDelay

```
SystemsModelDelay(tau)
```

> represents a time delay `tau`, as `E^(-tau*s)` does in a transfer-function model, where it stays as written. The value `tfm(x)` of a delayed model and the realization `StateSpaceModel(tfm)` show a delay as `SystemsModelDelay(tau)`. `SystemsModelDelay(0)` is `1`.

### Examples

```
>> TransferFunctionModel(SystemsModelDelay(3)/(s+1), s)
TransferFunctionModel({{{SystemsModelDelay(3)}},1+s},s)

>> TransferFunctionModel(E^(-2*s)/(s+1), s)[1]
{{SystemsModelDelay(2)/2}}
```

### Related terms
`TransferFunctionModel`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SystemsModelDelay](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L835)
