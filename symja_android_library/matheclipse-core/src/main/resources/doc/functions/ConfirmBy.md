## ConfirmBy

```
ConfirmBy(expr, f)
```

> returns the value of `expr` if `f(expr)` gives `True`. Otherwise the failure of the confirmation is thrown to the enclosing `Enclose`.

```
ConfirmBy(expr, f, info)
ConfirmBy(expr, f, info, tag)
```

> stores `info` in the failure and throws it to the enclosing `Enclose(..., ..., tag)`.

### Examples

```
>> Enclose(ConfirmBy(12, EvenQ)/4)
3

>> Enclose(ConfirmBy(9, EvenQ), "Message")
EvenQ[9] did not return True.
```

### Related terms 
[Enclose](Enclose.md), [Confirm](Confirm.md), [ConfirmMatch](ConfirmMatch.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConfirmBy](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L496)
