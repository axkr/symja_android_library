## ConfirmMatch

```
ConfirmMatch(expr, form)
```

> returns the value of `expr` if it matches the pattern `form`. Otherwise the failure of the confirmation is thrown to the enclosing `Enclose`.

```
ConfirmMatch(expr, form, info)
ConfirmMatch(expr, form, info, tag)
```

> stores `info` in the failure and throws it to the enclosing `Enclose(..., ..., tag)`.

### Examples

```
>> Enclose(ConfirmMatch({3,u}, {_Integer, _Symbol}))
{3,u}

>> Enclose(ConfirmMatch(v, _Integer), "Pattern")
_Integer
```

### Related terms 
[Enclose](Enclose.md), [Confirm](Confirm.md), [ConfirmBy](ConfirmBy.md), [MatchQ](MatchQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConfirmMatch](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L496)
