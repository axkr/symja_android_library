## ConfirmAssert

```
ConfirmAssert(test)
```

> returns `True` if `test` evaluates to `True`. Otherwise the failure of the confirmation, which holds the unevaluated test as `"HeldTest"`, is thrown to the enclosing `Enclose`.

```
ConfirmAssert(test, info)
ConfirmAssert(test, info, tag)
```

> stores `info` in the failure and throws it to the enclosing `Enclose(..., ..., tag)`.

### Examples

```
>> Enclose(ConfirmAssert(5>2); ok)
ok

>> Enclose(ConfirmAssert(1>3), #("Tag")&)
ConfirmationFailed
```

### Related terms 
[Enclose](Enclose.md), [Confirm](Confirm.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConfirmAssert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L496)
