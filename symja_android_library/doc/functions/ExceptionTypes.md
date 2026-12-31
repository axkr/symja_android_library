## ExceptionTypes

```
ExceptionTypes()
ExceptionTypes(type)
```

> the list of registered exception types. Symja has no way to register a type, so the list is empty.

`type` is a string, a symbol or a list of them. Other arguments give `Failure("ErrorHandlingError", <|"ErrorType" -> "InvalidFunctionArguments", ...|>)` without printing a message.

### Examples

```
>> ExceptionTypes()
{}
```

### Related terms
[Exception](Exception.md), [ExceptionQ](ExceptionQ.md), [ExceptionTypeRegisteredQ](ExceptionTypeRegisteredQ.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ExceptionTypes](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L374)
