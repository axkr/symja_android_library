## Enclose

```
Enclose(expr)
```

> evaluates `expr`. If a `Confirm`, `ConfirmBy`, `ConfirmMatch`, `ConfirmAssert` or `ConfirmQuiet` inside `expr` isn't satisfied, the evaluation stops and `Enclose` returns the `Failure("ConfirmationFailed", <|...|>)` object of that confirmation.

```
Enclose(expr, f)
```

> applies `f` to the failure object. A string `f` names a property of the failure, like `"Message"`, `"Expression"` or `"Tag"`.

```
Enclose(expr, f, tag)
```

> only handles confirmations which have the tag `tag`.

### Examples

```
>> Enclose(Confirm(7)+1)
8

>> Enclose(ConfirmBy(9, EvenQ), "Message")
EvenQ[9] did not return True.

>> Enclose(Enclose(Confirm($Failed, "i", t1), "Tag"), "Expression", t1)
$Failed
```

### Related terms 
[Confirm](Confirm.md), [ConfirmAssert](ConfirmAssert.md), [ConfirmBy](ConfirmBy.md), [ConfirmMatch](ConfirmMatch.md), [ConfirmQuiet](ConfirmQuiet.md), [Catch](Catch.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Enclose](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L441)
