## ConfirmQuiet

```
ConfirmQuiet(expr)
```

> evaluates `expr` without printing messages. If a message was generated, the failure of the confirmation is thrown to the enclosing `Enclose`; otherwise the value of `expr` is returned.

```
ConfirmQuiet(expr, info)
ConfirmQuiet(expr, info, tag)
```

> stores `info` in the failure and throws it to the enclosing `Enclose(..., ..., tag)`.

### Examples

```
>> Enclose(ConfirmQuiet(2+3))
5

>> Enclose(ConfirmQuiet(1/0); never, "ConfirmationType")
ConfirmQuiet
```

### Related terms 
[Enclose](Enclose.md), [Confirm](Confirm.md), [Quiet](Quiet.md), [Check](Check.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConfirmQuiet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L496)
