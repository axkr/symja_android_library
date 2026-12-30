## Confirm

```
Confirm(expr)
```

> returns the value of `expr`, unless it is `$Failed`, `$Aborted`, a `Failure(...)` or a `Missing(...)`. Then the `Failure("ConfirmationFailed", <|...|>)` object of the confirmation is thrown to the enclosing `Enclose`.

```
Confirm(expr, info)
```

> stores `info` as the `"Information"` of the failure and uses it as its message.

```
Confirm(expr, info, tag)
```

> throws the failure to the enclosing `Enclose(..., ..., tag)`.

Outside an `Enclose` with its tag a confirmation prints the message `Confirm::confirmnotag` and returns a `Failure("confirmnotag", <|...|>)` object without evaluating `expr`; the same holds for `ConfirmBy`, `ConfirmMatch`, `ConfirmAssert` and `ConfirmQuiet`.

### Examples

```
>> Enclose(Confirm(7)+1)
8

>> Enclose(Confirm(Missing("Gone"), "lookup failed"), "Information")
lookup failed
```

### Related terms 
[Enclose](Enclose.md), [ConfirmAssert](ConfirmAssert.md), [ConfirmBy](ConfirmBy.md), [ConfirmMatch](ConfirmMatch.md), [ConfirmQuiet](ConfirmQuiet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Confirm](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L496)
